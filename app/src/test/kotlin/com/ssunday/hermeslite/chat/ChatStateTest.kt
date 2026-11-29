package com.ssunday.hermeslite.chat

import com.ssunday.hermeslite.net.parseFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatStateTest {
    private fun event(type: String, payload: String) =
        parseFrame("""{"jsonrpc":"2.0","method":"event","params":{"type":"$type","session_id":"s","payload":$payload}}""")!!

    private fun ChatState.feed(vararg frames: Pair<String, String>) =
        frames.fold(this) { s, (type, payload) -> s.reduce(event(type, payload)) }

    @Test fun streamedReplyIsNotRepeatedByComplete() {
        val s = ChatState(listOf(UserMsg("hi"))).feed(
            "message.start" to "{}",
            "message.delta" to """{"text":"Hel"}""",
            "message.delta" to """{"text":"lo"}""",
            "message.delta" to """{"text":null}""",
            "message.complete" to """{"text":"Hello","status":"complete"}""")
        assertEquals(listOf(UserMsg("hi"), AssistantMsg("Hello")), s.items)
        assertFalse(s.running)
    }

    @Test fun nonStreamedReplyComesFromComplete() {
        val s = ChatState(listOf(UserMsg("ping"))).feed("message.start" to "{}", "message.complete" to """{"text":"pong"}""")
        assertEquals(AssistantMsg("pong"), s.items.last())
    }

    @Test fun toolCallSplitsTheReplyAndCompletes() {
        val s = ChatState().feed(
            "message.delta" to """{"text":"Looking."}""",
            "tool.start" to """{"tool_id":"c1","name":"terminal","preview":"ls"}""",
            "tool.complete" to """{"tool_id":"c1","name":"terminal","summary":"3 files"}""",
            "message.delta" to """{"text":"Done."}""")
        assertEquals(listOf(AssistantMsg("Looking."), ToolCall("c1", "terminal", "3 files", done = true), AssistantMsg("Done.")), s.items)
    }

    @Test fun reasoningIsKeptApartFromSpinnerText() {
        val s = ChatState().feed("thinking.delta" to """{"text":"..."}""", "reasoning.delta" to """{"text":"a"}""", "reasoning.delta" to """{"text":"b"}""")
        assertEquals(listOf<Item>(Thinking("ab")), s.items)
    }

    @Test fun approvalIsAskedThenWithdrawn() {
        val asked = ChatState().reduce(parseFrame(
            """{"jsonrpc":"2.0","id":"r1","method":"approval","params":{"session_id":"s","request_id":"q","command":"rm -rf x","description":"delete","choices":["once","deny"]}}""")!!)
        assertEquals(Approval("r1", "rm -rf x", "delete", listOf("once", "deny")), asked.ask)
        assertTrue(asked.feed("request.cancel" to """{"id":"other","method":"approval","reason":"timeout"}""").ask != null)
        assertNull(asked.feed("request.cancel" to """{"id":"r1","method":"approval","reason":"timeout"}""").ask)
    }

    @Test fun clarifyCarriesQuestions() {
        val s = ChatState().reduce(parseFrame(
            """{"jsonrpc":"2.0","id":"r2","method":"clarify","params":{"session_id":"s","questions":[{"qid":"a","question":"Which?","choices":["x","y"]}]}}""")!!)
        assertEquals(Clarify("r2", listOf(Question("a", "Which?", listOf("x", "y")))), s.ask)
    }

    @Test fun interruptAndErrorEndTheTurn() {
        val stopped = ChatState(running = true).feed("message.complete" to """{"text":"","status":"interrupted"}""")
        assertEquals(listOf<Item>(Stopped), stopped.items); assertFalse(stopped.running)
        val failed = ChatState(running = true).feed("error" to """{"message":"boom"}""")
        assertEquals(listOf<Item>(Notice("boom")), failed.items); assertFalse(failed.running)
    }
}
