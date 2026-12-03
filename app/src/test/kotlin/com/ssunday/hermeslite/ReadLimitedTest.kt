package com.ssunday.hermeslite

import java.io.ByteArrayInputStream
import org.junit.Test
import org.junit.Assert.assertEquals

class ReadLimitedTest {
    private val max = 8 * 1024 * 1024
    private fun size(n: Int) = ByteArrayInputStream(ByteArray(n)).readUpTo(max + 1).size

    @Test fun empty() = assertEquals(0, size(0))
    @Test fun small() = assertEquals(1000, size(1000))
    @Test fun exactlyMax() = assertEquals(max, size(max))
    @Test fun overMaxIsDetectable() = assertEquals(max + 1, size(max + 1))
    @Test fun capsAtLimitPlusOne() = assertEquals(max + 1, size(max + 5000))
}
