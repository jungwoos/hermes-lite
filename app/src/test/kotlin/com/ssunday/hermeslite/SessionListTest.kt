package com.ssunday.hermeslite

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionListTest {
    private fun bots(s: String) = parseBots(Json.parseToJsonElement(s))
    private fun sessions(s: String) = parseSessions(Json.parseToJsonElement(s), "p")
    private fun row(id: String, at: Double, profile: String) = SessionRow(id, "", "", at, profile)

    @Test fun blankDisplayNameFallsBackToName() =
        assertEquals("a", bots("""{"profiles":[{"name":"a","display_name":"  "}]}""").single().label)

    @Test fun missingCanonicalSessionHasNoChat() {
        val b = bots("""{"profiles":[{"name":"a","canonical_session":null}]}""").single()
        assertNull(b.chatId)
        assertEquals("", b.preview)
    }

    @Test fun canonicalWithOnlyResolvedId() =
        assertEquals("r", bots("""{"profiles":[{"name":"a","canonical_session":{"resolved_id":"r"}}]}""").single().chatId)

    @Test fun canonicalWithOnlyId() =
        assertEquals("i", bots("""{"profiles":[{"name":"a","canonical_session":{"id":"i"}}]}""").single().chatId)

    @Test fun resolvedIdWinsOverId() =
        assertEquals("r", bots("""{"profiles":[{"name":"a","canonical_session":{"id":"i","resolved_id":"r"}}]}""").single().chatId)

    @Test fun cronAndKanbanSessionsAreLeftOut() {
        val rows = sessions("""{"sessions":[{"id":"1","source":"cron"},{"id":"2","source":"kanban"},{"id":"3","source":"cli","resolved_id":"3r"},{"title":"no id"}]}""")
        assertEquals(listOf("3r"), rows.map { it.id })
    }

    @Test fun mergeTakesAllWhenEveryProfileSucceeds() {
        val out = mergeSessions(listOf(row("old", 9.0, "a")), mapOf("a" to listOf(row("a1", 1.0, "a")), "b" to listOf(row("b1", 2.0, "b"))))
        assertEquals(listOf("b1", "a1"), out.map { it.id })
    }

    @Test fun mergeKeepsPreviousRowsOfFailedProfile() {
        val prev = listOf(row("a-old", 5.0, "a"), row("b-old", 6.0, "b"))
        val out = mergeSessions(prev, mapOf("a" to null, "b" to listOf(row("b-new", 1.0, "b"))))
        assertEquals(listOf("a-old", "b-new"), out.map { it.id })
    }

    @Test fun mergeKeepsPreviousListWhenAllFail() {
        val prev = listOf(row("x", 5.0, "a"), row("y", 3.0, "b"))
        assertEquals(prev, mergeSessions(prev, mapOf("a" to null, "b" to null)))
    }

    @Test fun mergeSortsNewestFirst() {
        val out = mergeSessions(emptyList(), mapOf("a" to listOf(row("1", 1.0, "a"), row("3", 3.0, "a")), "b" to listOf(row("2", 2.0, "b"))))
        assertEquals(listOf("3", "2", "1"), out.map { it.id })
    }
}
