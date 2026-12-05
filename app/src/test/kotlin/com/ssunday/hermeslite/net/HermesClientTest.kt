package com.ssunday.hermeslite.net

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class HermesClientTest {
    @Test fun parsesEvent() {
        val f = parseFrame("""{"jsonrpc":"2.0","method":"event","params":{"type":"message.delta","session_id":"s1","payload":{"text":"hi"}}}""")
        assertEquals(Frame.Event("message.delta", "s1", buildJsonObject { put("text", "hi") }), f)
    }

    @Test fun parsesReplyAndError() {
        val ok = parseFrame("""{"jsonrpc":"2.0","id":"3","result":{"session_id":"s1"}}""") as Frame.Reply
        assertEquals("3", ok.id); assertEquals("s1", ok.result!!.jsonObject["session_id"].str()); assertNull(ok.error)
        val bad = parseFrame("""{"jsonrpc":"2.0","id":4,"error":{"code":-32601,"message":"nope"}}""") as Frame.Reply
        assertEquals("4", bad.id); assertEquals("nope", bad.error!!["message"].str())
    }

    @Test fun declinesNotShownReadsCapability() {
        assertTrue(declinesNotShown(buildJsonObject { put("declines_not_shown", true) }))
        assertEquals(false, declinesNotShown(buildJsonObject { put("server_requests", true) }))
        assertEquals(false, declinesNotShown(kotlinx.serialization.json.JsonNull))
    }

    @Test fun parsesServerRequest() {
        val f = parseFrame("""{"jsonrpc":"2.0","id":"r1","method":"approval.request","params":{"session_id":"s1"}}""")
        assertTrue(f is Frame.ServerRequest && f.method == "approval.request")
    }

    @Test fun ignoresJunk() {
        assertNull(parseFrame("not json")); assertNull(parseFrame("[]")); assertNull(parseFrame("""{"method":"event","params":{}}"""))
    }

    /**
     * Runs one real turn. Skipped unless HERMES_URL, HERMES_USER and HERMES_PASS are set.
     * It creates a session on that server and spends one short model reply.
     */
    @Test fun liveTurnStreamsAReply() = runBlocking {
        val url = System.getenv("HERMES_URL"); val user = System.getenv("HERMES_USER"); val pass = System.getenv("HERMES_PASS")
        assumeTrue("set HERMES_URL, HERMES_USER, HERMES_PASS to run", !url.isNullOrEmpty() && !user.isNullOrEmpty() && !pass.isNullOrEmpty())
        val client = HermesClient(url!!)
        try {
            println("status: Hermes ${client.status()["version"].str()}")
            client.signIn(user!!, pass!!)
            client.connect()
            val profile = System.getenv("HERMES_PROFILE") ?: "default"
            val sid = client.call("session.create", buildJsonObject { put("profile", profile) }).jsonObject["session_id"].str()!!
            client.call("prompt.submit", buildJsonObject { put("session_id", sid); put("text", "Reply with exactly: pong") })
            val seen = mutableListOf<String>()
            val deltas = StringBuilder()
            var final: String? = null
            withTimeout(120_000) {
                for (frame in client.frames) {
                    if (frame !is Frame.Event || frame.sessionId != sid) continue
                    seen += frame.type
                    if (frame.type == "message.delta") deltas.append(frame.payload["text"].str().orEmpty())
                    if (frame.type == "error") error("turn failed: ${frame.payload}")
                    if (frame.type == "message.complete") { final = frame.payload["text"].str(); break }
                }
            }
            println("events: ${seen.groupingBy { it }.eachCount()}")
            println("streamed: $deltas")
            println("final: $final")
            assertTrue("no reply text arrived", deltas.isNotBlank() || !final.isNullOrBlank())
        } finally {
            client.close()
        }
    }
}
