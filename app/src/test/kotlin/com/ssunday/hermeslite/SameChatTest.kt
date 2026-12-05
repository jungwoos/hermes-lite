package com.ssunday.hermeslite

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameChatTest {
    @Test fun sameGenerationApplies() = assertTrue(sameChat(3, 3))
    @Test fun otherGenerationIsIgnored() = assertFalse(sameChat(3, 4))
    @Test fun resumeStartedBeforeAnotherChatOpenedIsDropped() {
        val resumed = 5
        val openedAfterReconnect = resumed + 1
        assertFalse(sameChat(resumed, openedAfterReconnect))
    }
}
