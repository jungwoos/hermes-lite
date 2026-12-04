package com.ssunday.hermeslite.chat

import com.ssunday.hermeslite.net.Frame
import com.ssunday.hermeslite.net.parseFrame
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replays hand-written jsonl fixtures (frame shapes from hermes-agent 0.23.5, source named in each file). */
class FixtureReplayTest {
    private fun lines(name: String) = javaClass.getResource("/fixtures/$name.jsonl")!!.readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }

    private fun replay(name: String, from: ChatState = ChatState()) =
        lines(name).fold(from) { s, l -> s.reduce(parseFrame(l)!!) }

    @Test fun turnShowsReplyOnceAndTitle() {
        val s = replay("turn", ChatState(listOf(UserMsg("hi"))))
        assertEquals(listOf(UserMsg("hi"), AssistantMsg("Hello")), s.items) // already_streamed + response_reused
        assertEquals("Greeting", s.title)
        assertFalse(s.running)
    }

    @Test fun approvalWithoutChoicesGetsDefaults() {
        val ask = replay("approval").ask as Approval
        assertEquals(listOf("once", "session", "always", "deny"), ask.choices)
        assertEquals("rm -rf x", ask.command)
    }

    @Test fun clarifyWithoutQuestionsIsEmptyAndCancelWithdrawsIt() {
        val asked = parseFrame(lines("clarify")[0])!!
        assertEquals(Clarify("r2", emptyList()), ChatState().reduce(asked).ask)
        assertNull(replay("clarify").ask)
    }

    @Test fun stopAndErrorOnComplete() {
        val s = replay("stop", ChatState(running = true))
        assertEquals(listOf(AssistantMsg("Working"), Stopped, Notice("stopped by user")), s.items)
        assertFalse(s.running)
    }

    @Test fun interimNotStreamedIsShown() {
        val f = parseFrame("""{"jsonrpc":"2.0","method":"event","params":{"type":"message.interim","session_id":"s1","payload":{"text":"hm","already_streamed":false}}}""")!!
        assertEquals(listOf<Item>(AssistantMsg("hm")), ChatState().reduce(f).items)
    }

    @Test fun snapshotBecomesScreenState() {
        val snap = Json.parseToJsonElement(lines("snapshot").single()) as JsonObject
        val s = fromSnapshot(snap)
        assertEquals(listOf(UserMsg("hi"), AssistantMsg("hello"), UserMsg("list files"), AssistantMsg("Looking")), s.items)
        assertTrue(s.running)
        assertEquals(Approval("r1", "ls", "list", listOf("once", "session", "always", "deny")), s.ask)
        val cached = fromSnapshot(snap, listOf<Item>(Notice("old")) to false)
        assertEquals(Notice("old"), cached.items.first())
        assertEquals(3, cached.items.size)
    }

    @Test fun midTurnSnapshotShowsMyMessageOnce() {
        val snap = Json.parseToJsonElement(lines("snapshot-midturn").single()) as JsonObject
        val s = fromSnapshot(snap)
        assertEquals(1, s.items.count { it is UserMsg })
        assertEquals(listOf<Item>(UserMsg("hi @file:a.txt"), AssistantMsg("Looking")), s.items)
    }

    @Test fun routingKeepsOtherSessionsAlone() {
        val ours = parseFrame(lines("approval")[0])!!
        val unknown = Frame.ServerRequest("r1", "other", (ours as Frame.ServerRequest).params)
        assertEquals(Route.Refuse("r1"), route(unknown, "s1"))
        assertEquals(Route.Ignore, route(unknown, "s2"))
        assertEquals(Route.Reduce, route(ours, "s1"))
        assertEquals(Route.Ignore, route(ours, "s2"))
        assertEquals(Route.Ignore, route(ours, null))
        assertEquals(Route.Ignore, route(Frame.Reply("1", null, null), "s1"))
        assertEquals(Route.Reduce, route(parseFrame(lines("turn")[1])!!, "s1"))
        assertEquals(Route.Ignore, route(parseFrame(lines("turn")[1])!!, "s2"))
    }
}
