package com.ssunday.hermeslite.net

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** One frame from the dashboard's gateway socket (JSON-RPC 2.0). */
sealed interface Frame {
    /** A server push: `message.delta`, `tool.start`, `message.complete`, ... */
    data class Event(val type: String, val sessionId: String?, val payload: JsonObject) : Frame
    /** The answer to one of our calls. */
    data class Reply(val id: String, val result: JsonElement?, val error: JsonObject?) : Frame
    /** The server asking us something (approval, question) and waiting for an answer. */
    data class ServerRequest(val id: String, val method: String, val params: JsonObject) : Frame
}

class HermesException(val code: Int, message: String) : Exception(message)

private val EMPTY = JsonObject(emptyMap())

fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

fun declinesNotShown(result: JsonElement?): Boolean =
    (result as? JsonObject)?.get("declines_not_shown").str() == "true"

fun parseFrame(text: String): Frame? {
    val o = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
    val id = o["id"].str()
    val method = o["method"].str()
    val params = o["params"] as? JsonObject ?: EMPTY
    return when {
        method == "event" -> Frame.Event(
            params["type"].str() ?: return null, params["session_id"].str(), params["payload"] as? JsonObject ?: EMPTY)
        id != null && method != null -> Frame.ServerRequest(id, method, params)
        id != null -> Frame.Reply(id, o["result"], o["error"] as? JsonObject)
        else -> null
    }
}

/**
 * Talks to a Hermes dashboard (`hermes dashboard`, default port 9119): password sign-in over REST,
 * then one WebSocket for calls and streamed events. Contract ported from Hermex (MIT) and checked
 * against hermes-agent 0.23.5.
 */
class HermesClient(baseUrl: String) {
    private val base: HttpUrl = baseUrl.trimEnd('/').toHttpUrl()
    private val cookies = ConcurrentHashMap<String, Cookie>()
    private val http = OkHttpClient.Builder()
        // One server per client, so every stored cookie belongs to this host.
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                cookies.forEach { this@HermesClient.cookies[it.name] = it }
            }
            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                if (url.host == base.host) cookies.values.toList() else emptyList()
        })
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val pending = ConcurrentHashMap<String, CompletableDeferred<Frame.Reply>>()
    private val nextId = AtomicInteger()
    private var socket: WebSocket? = null

    /** Payload of the socket's first frame; tells what the host supports. */
    var ready: JsonObject = EMPTY
        private set

    /** Events and server requests, in arrival order. Single consumer. */
    val frames = Channel<Frame>(Channel.UNLIMITED)

    /** Public, unauthenticated. Tells a Hermes dashboard apart from anything else at the address. */
    suspend fun status(): JsonObject = rest("GET", "api/status")

    /** One page of a stored session's rows, oldest first; [offset] counts rows back from the newest. */
    suspend fun messages(storedId: String, profile: String, offset: Int, limit: Int): JsonObject = rest(
        "GET", "api/sessions/$storedId/messages", query = mapOf(
            "profile" to profile, "order" to "latest", "limit" to limit.toString(), "offset" to offset.toString(),
            "include_compacted" to "true", "inline_images" to "false"))

    suspend fun signIn(username: String, password: String) {
        rest("POST", "auth/password-login", buildJsonObject {
            put("provider", "basic"); put("username", username); put("password", password)
        })
    }

    /** Opens the gateway socket and waits for `gateway.ready`. Call after [signIn]. */
    suspend fun connect() {
        val ticket = rest("POST", "api/auth/ws-ticket", EMPTY)["ticket"].str()
            ?: throw HermesException(0, "server gave no socket ticket")
        val ready = CompletableDeferred<Unit>()
        val request = Request.Builder().url(base.newBuilder().addPathSegments("api/ws").build())
            .header("Sec-WebSocket-Protocol", "hermes-gateway-v1, hermes-gateway-ticket.$ticket").build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                when (val frame = parseFrame(text) ?: return) {
                    is Frame.Reply -> pending.remove(frame.id)?.complete(frame)
                    is Frame.Event ->
                        if (frame.type == "gateway.ready") { this@HermesClient.ready = frame.payload; ready.complete(Unit) }
                        else frames.trySend(frame)
                    is Frame.ServerRequest -> frames.trySend(frame)
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = fail(t)
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
                fail(HermesException(code, "socket closed: $reason"))
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) =
                fail(HermesException(code, "socket closed: $reason"))
            private fun fail(t: Throwable) {
                ready.completeExceptionally(t)
                pending.values.forEach { it.completeExceptionally(t) }
                pending.clear()
                frames.close(t)
            }
        })
        withTimeout(15_000) { ready.await() }
        // Older hosts don't know this call; they just never send server requests.
        declines = try { declinesNotShown(call("client.capabilities", buildJsonObject { put("server_requests", true) })) } catch (_: HermesException) { false }
    }

    /** True once the server said it understands 4404 "not shown" answers. */
    @Volatile var declines: Boolean = false
        private set

    suspend fun call(method: String, params: JsonObject = EMPTY): JsonElement {
        val ws = socket ?: throw HermesException(0, "not connected")
        val id = nextId.incrementAndGet().toString()
        val reply = CompletableDeferred<Frame.Reply>()
        pending[id] = reply
        val frame = buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("method", method); put("params", params) }
        try {
            if (!ws.send(frame.toString())) throw HermesException(0, "socket is closed")
            val r = withTimeout(60_000) { reply.await() }
            r.error?.let { throw HermesException((it["code"] as? JsonPrimitive)?.intOrNull ?: 0, it["message"].str() ?: method) }
            return r.result ?: JsonNull
        } finally {
            pending.remove(id)
        }
    }

    /** Answers a [Frame.ServerRequest]. Sent once; the caller never retries an answer. */
    fun respond(requestId: String, result: JsonObject): Boolean =
        socket?.send(buildJsonObject { put("jsonrpc", "2.0"); put("id", requestId); put("result", result) }.toString()) == true

    /** Tells the host this client shows no card for the request, so it does not wait on us. */
    fun refuse(requestId: String) {
        socket?.send(buildJsonObject {
            put("jsonrpc", "2.0"); put("id", requestId)
            put("error", buildJsonObject { put("code", -32601); put("message", "unsupported") })
        }.toString())
    }

    /** Answers a window-only request with 4404 so the host knows this client shows no window. */
    fun decline(requestId: String) {
        socket?.send(buildJsonObject {
            put("jsonrpc", "2.0"); put("id", requestId)
            put("error", buildJsonObject { put("code", 4404); put("message", "not shown in Hermes Lite") })
        }.toString())
    }

    fun close() {
        socket?.close(1000, null)
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
    }

    /** [CompanyResult.Unavailable] when the server has no company plugin (404, error, or not the expected JSON); [CompanyResult.SessionExpired] on 401. */
    suspend fun companyOverview(): CompanyResult {
        val (code, text) = try { send("GET", "api/plugins/company/overview") } catch (_: java.io.IOException) { return CompanyResult.Failed }
        return companyOverviewResult(code, text)
    }

    /** Markdown explaining one approval item. */
    suspend fun companyDetail(project: String, item: String): DetailResult {
        val (code, text) = try { send("GET", "api/plugins/company/detail", query = mapOf("project" to project, "item" to item)) } catch (_: java.io.IOException) { return DetailResult.Unavailable }
        return companyDetailResult(code, text)
    }

    /** [kind] is "approve" or "done" (the attention item's `action`). */
    suspend fun companyApprove(project: String, item: String, kind: String, note: String = ""): ApproveResult {
        val body = buildJsonObject { put("project", project); put("item", item); put("kind", kind); put("note", note) }
        val (code, text) = send("POST", "api/plugins/company/approve", body)
        return approveResult(code, text)
    }

    private suspend fun rest(method: String, path: String, body: JsonObject? = null, query: Map<String, String> = emptyMap()): JsonObject {
        val (code, text) = send(method, path, body, query)
        if (code !in 200..299) throw HermesException(code, "$method /$path failed ($code)")
        return runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: EMPTY
    }

    private suspend fun send(method: String, path: String, body: JsonObject? = null, query: Map<String, String> = emptyMap()): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(base.newBuilder().addPathSegments(path).apply { query.forEach { (k, v) -> addQueryParameter(k, v) } }.build())
                .method(method, body?.toString()?.toRequestBody("application/json".toMediaType())).build()
            http.newCall(request).execute().use { response -> response.code to response.body.string() }
        }
}
