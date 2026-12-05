package com.ssunday.hermeslite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloseOnLeaveTest {
    @Test fun idleAttachedChat() = assertEquals("s1", closeOnLeave("s1", isBot = false, running = false, asking = false))
    @Test fun turnRunning() = assertNull(closeOnLeave("s1", isBot = false, running = true, asking = false))
    @Test fun askPending() = assertNull(closeOnLeave("s1", isBot = false, running = false, asking = true))
    @Test fun botChat() = assertNull(closeOnLeave("s1", isBot = true, running = false, asking = false))
    @Test fun noSession() = assertNull(closeOnLeave(null, isBot = false, running = false, asking = false))
}
