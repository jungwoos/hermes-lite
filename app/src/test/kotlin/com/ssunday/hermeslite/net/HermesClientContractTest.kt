package com.ssunday.hermeslite.net

import com.ssunday.hermeslite.isFatal
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** HermesClient against a fake dashboard on loopback: sign-in, socket and call contract. */
class HermesClientContractTest {
    private val server = MockWebServer()
    private val seen = CopyOnWriteArrayList<RecordedRequest>()
    private var statusBody = """{"auth_required":true}"""
    private var ticketBody = """{"ticket":"tk1"}"""
    private var loginCode = 200
    private var redirectStatus = false
    private var socketHandler: (WebSocket, String) -> Unit = { _, _ -> }
    private var onSocketOpen: (WebSocket) -> Unit = { it.send(READY) }
    private val clients = mutableListOf<HermesClient>()

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                val path = request.url.encodedPath
                return when {
                    path == "/api/status" && redirectStatus -> MockResponse.Builder().code(302)
                        .addHeader("Location", "http://localhost:${server.port}/elsewhere").build()
                    path == "/api/status" -> MockResponse.Builder().body(statusBody).build()
                    path == "/auth/password-login" ->
                        MockResponse.Builder().code(loginCode).addHeader("Set-Cookie", "sid=abc; Path=/").body("{}").build()
                    path == "/api/auth/ws-ticket" -> MockResponse.Builder().body(ticketBody).build()
                    path == "/api/ws" -> MockResponse.Builder().webSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) = onSocketOpen(webSocket)
                        override fun onMessage(webSocket: WebSocket, text: String) = socketHandler(webSocket, text)
                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
                    }).build()
                    path == "/redirect" -> MockResponse.Builder().code(302)
                        .addHeader("Location", "http://localhost:${server.port}/elsewhere").build()
                    path == "/api/sessions/s1/messages" -> MockResponse.Builder().body("{}").build()
                    path == "/api/plugins/company/overview" -> MockResponse.Builder().code(loginCode).body("{}").build()
                    else -> MockResponse.Builder().body("{}").build()
                }
            }
        }
        server.start()
    }

    @After fun stop() { clients.forEach { it.close() }; server.close() }

    private fun client() = HermesClient("http://127.0.0.1:${server.port}").also { clients += it }
    private fun paths() = seen.map { it.url.encodedPath }
    private fun replyTo(ws: WebSocket, text: String, result: String) {
        val id = Json.parseToJsonElement(text).jsonObject["id"].str()
        ws.send("""{"jsonrpc":"2.0","id":"$id","result":$result}""")
    }
    /** Answers every call except those named in [skip]. */
    private fun answerAll(skip: String? = null) {
        socketHandler = { ws, text ->
            if (Json.parseToJsonElement(text).jsonObject["method"].str() != skip) replyTo(ws, text, """{"ok":true}""")
        }
    }
    private fun failure(block: suspend () -> Unit): Exception = try {
        runBlocking { withTimeout(10_000) { block() } }; fail("expected an exception"); error("unreachable")
    } catch (e: Exception) { e }

    @Test fun nonHermesAddressNeverGetsThePassword() {
        statusBody = """{"hello":"world"}"""
        val e = failure { client().signInIfHermes("u", "secret-pass") }
        assertEquals(-1, (e as HermesException).code)
        assertTrue(isFatal(e))
        assertFalse(paths().contains("/auth/password-login"))
        assertTrue(seen.none { it.body?.utf8()?.contains("secret-pass") == true })
    }

    @Test fun loginBodyHasProviderUserAndPassword() = runBlocking {
        client().signInIfHermes("alice", "pw1")
        val login = seen.single { it.url.encodedPath == "/auth/password-login" }
        assertEquals("POST", login.method)
        val body = Json.parseToJsonElement(login.body!!.utf8()).jsonObject
        assertEquals("basic", body["provider"].str())
        assertEquals("alice", body["username"].str())
        assertEquals("pw1", body["password"].str())
    }

    @Test fun ticketRidesInSocketProtocolHeader() = runBlocking {
        answerAll()
        client().connect()
        val ws = seen.single { it.url.encodedPath == "/api/ws" }
        assertEquals("hermes-gateway-v1, hermes-gateway-ticket.tk1", ws.headers["Sec-WebSocket-Protocol"])
    }

    @Test fun missingTicketIsHermesException0() {
        ticketBody = "{}"
        val e = failure { client().connect() }
        assertEquals(0, (e as HermesException).code)
        assertFalse(paths().contains("/api/ws"))
    }

    @Test fun callReturnsResultAfterReady() = runBlocking {
        socketHandler = { ws, text ->
            val m = Json.parseToJsonElement(text).jsonObject["method"].str()
            replyTo(ws, text, if (m == "ping") """{"pong":1}""" else "{}")
        }
        val c = client()
        c.connect()
        assertEquals("1", c.call("ping").jsonObject["pong"].str())
    }

    @Test fun rpcErrorCodeBecomesExceptionCode() {
        socketHandler = { ws, text ->
            val m = Json.parseToJsonElement(text).jsonObject["method"].str()
            val id = Json.parseToJsonElement(text).jsonObject["id"].str()
            if (m == "boom") ws.send("""{"jsonrpc":"2.0","id":"$id","error":{"code":-32602,"message":"bad"}}""")
            else replyTo(ws, text, "{}")
        }
        val c = client()
        val e = failure { c.connect(); c.call("boom") }
        assertEquals(-32602, (e as HermesException).code)
        assertEquals("bad", e.message)
    }

    @Test fun rest401IsFatalAnd503IsNot() {
        loginCode = 401
        val e401 = failure { client().signInIfHermes("u", "p") } as HermesException
        assertEquals(401, e401.code); assertTrue(isFatal(e401))
        loginCode = 503
        val e503 = failure { client().signInIfHermes("u", "p") } as HermesException
        assertEquals(503, e503.code); assertFalse(isFatal(e503))
    }

    @Test fun serverClosingSocketFailsPendingCallAtOnce() {
        socketHandler = { ws, text ->
            if (Json.parseToJsonElement(text).jsonObject["method"].str() == "hang") ws.close(1001, "bye")
            else replyTo(ws, text, "{}")
        }
        val c = client()
        val start = System.nanoTime()
        val e = failure { c.connect(); c.call("hang") }
        val secs = (System.nanoTime() - start) / 1_000_000_000
        assertTrue(e is HermesException)
        assertTrue("took ${secs}s", secs < 10)
    }

    @Test fun cookieOnlyGoesToTheSignedInHost() = runBlocking {
        val c = client()
        c.signInIfHermes("u", "p")
        c.status()
        assertEquals("sid=abc", seen.last { it.url.encodedPath == "/api/status" }.headers["Cookie"])
        // Status now redirects to another host name (localhost vs 127.0.0.1); the cookie must stay behind.
        redirectStatus = true
        seen.clear()
        c.status()
        assertNull(seen.single { it.url.encodedPath == "/elsewhere" }.headers["Cookie"])
    }

    @Test fun messagesSendsQueryParameters() = runBlocking {
        client().messages("s1", "default", 20, 50)
        val q = seen.single { it.url.encodedPath == "/api/sessions/s1/messages" }.url
        assertEquals("default", q.queryParameter("profile"))
        assertEquals("latest", q.queryParameter("order"))
        assertEquals("50", q.queryParameter("limit"))
        assertEquals("20", q.queryParameter("offset"))
        assertEquals("true", q.queryParameter("include_compacted"))
        assertEquals("false", q.queryParameter("inline_images"))
    }

    private companion object {
        const val READY = """{"jsonrpc":"2.0","method":"event","params":{"type":"gateway.ready","payload":{}}}"""
    }
}
