package com.ssunday.hermeslite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedChatTest {
    @Test fun roundTrips() {
        val c = SavedChat("default", "abc", "내 봇", true)
        assertEquals(c, SavedChat.decode(c.encode()))
    }
    @Test fun nullNameSurvives() {
        val c = SavedChat("p", "id", null, false)
        assertEquals(c, SavedChat.decode(c.encode()))
    }
    @Test fun damagedOrMissingIsNull() {
        assertNull(SavedChat.decode(null))
        assertNull(SavedChat.decode("junk"))
        assertNull(SavedChat.decode(SavedChat("", "id", null, false).encode()))
    }
    @Test fun noRestoreWhenAlreadyOpen() {
        val raw = SavedChat("p", "id", null, false).encode()
        assertNull(chatToRestore(raw, alreadyOpen = true))
        assertEquals("id", chatToRestore(raw, alreadyOpen = false)?.storedId)
    }
}
