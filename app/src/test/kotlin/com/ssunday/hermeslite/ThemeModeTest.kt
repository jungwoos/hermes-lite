package com.ssunday.hermeslite

import com.ssunday.hermeslite.ui.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {
    @Test fun everyModeRoundTripsThroughItsKey() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromKey(it.key)) }
    }
    @Test fun missingOrUnknownFallsBackToSystem() {
        assertEquals(ThemeMode.System, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.System, ThemeMode.fromKey("sepia"))
    }
}
