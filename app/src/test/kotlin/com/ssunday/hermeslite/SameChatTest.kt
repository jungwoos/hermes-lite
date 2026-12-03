package com.ssunday.hermeslite

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameChatTest {
    @Test fun sameGenerationApplies() = assertTrue(sameChat(3, 3))
    @Test fun otherGenerationIsIgnored() = assertFalse(sameChat(3, 4))
}
