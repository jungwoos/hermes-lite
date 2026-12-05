package com.ssunday.hermeslite.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins WCAG contrast of the palettes: text 4.5:1, non-text control borders 3:1. */
class ContrastTest {
    private val palettes = listOf("light" to LightPalette, "dark" to DarkPalette)

    private fun ratio(a: Color, b: Color): Float {
        val hi = maxOf(a.luminance(), b.luminance()); val lo = minOf(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    /** Collects every pair below [min] so one run lists all failures. */
    private fun assertAll(min: Float, pairs: (String, Palette) -> List<Triple<String, Color, Color>>) {
        val failures = palettes.flatMap { (n, p) -> pairs(n, p) }
            .filter { (_, fg, bg) -> ratio(fg, bg) < min }
            .map { (name, fg, bg) -> "$name ${"%.2f".format(ratio(fg, bg))} < $min" }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun accentsOnChipTint() = assertAll(4.5f) { n, p ->
        p.accents.mapIndexed { i, a -> Triple("$n accents[$i] on chip", a, a.copy(alpha = Alpha.chip).compositeOver(p.surfaceBase)) }
    }

    @Test fun textOnSurfaces() = assertAll(4.5f) { n, p ->
        listOf("textPrimary" to p.textPrimary, "textSecondary" to p.textSecondary, "statusUrgent" to p.statusUrgent).flatMap { (t, c) ->
            listOf(Triple("$n $t on surfaceBase", c, p.surfaceBase), Triple("$n $t on surfaceMuted", c, p.surfaceMuted))
        }
    }

    @Test fun borderControlOnSurfaces() = assertAll(3.0f) { n, p ->
        listOf(Triple("$n borderControl on surfaceBase", p.borderControl, p.surfaceBase),
            Triple("$n borderControl on surfaceMuted", p.borderControl, p.surfaceMuted))
    }
}
