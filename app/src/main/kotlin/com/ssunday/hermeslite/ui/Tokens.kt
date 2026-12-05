package com.ssunday.hermeslite.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ssunday.hermeslite.R

// The shared design system ("v5 tokens", first drawn for 대치맘). Names match the Figma variables
// so a value can be traced both ways. Text styles and motion are defined here first; Figma has none yet.

@Immutable
class Palette(
    val textPrimary: Color, val textSecondary: Color, val textOnAction: Color,
    val actionPrimary: Color, val statusUrgent: Color, val markHighlight: Color,
    val surfaceBase: Color, val surfaceMuted: Color, val borderSubtle: Color, val borderControl: Color,
    /** Figma `child/1..4`: one calm hue per person; here, per bot. */
    val accents: List<Color>,
    val shadowAmbient: Color, val shadowSpot: Color,
)

val LightPalette = Palette(
    textPrimary = Color(0xFF1F2328), textSecondary = Color(0xFF5A5F67), textOnAction = Color(0xFFFFFFFF),
    actionPrimary = Color(0xFF1F2328), statusUrgent = Color(0xFFC43C3C), markHighlight = Color(0xFFFFE45C),
    surfaceBase = Color(0xFFFFFFFF), surfaceMuted = Color(0xFFF2F1EE), borderSubtle = Color(0xFFE9E6DF), borderControl = Color(0xFF848689),
    accents = listOf(Color(0xFF3B6FE0), Color(0xFF24835F), Color(0xFF9A3BBB), Color(0xFFA8571A)),
    shadowAmbient = Color.Black.copy(alpha = 0.10f), shadowSpot = Color.Black.copy(alpha = 0.16f))

val DarkPalette = Palette(
    textPrimary = Color(0xFFECEDEF), textSecondary = Color(0xFFA1A6AE), textOnAction = Color(0xFF141518),
    actionPrimary = Color(0xFFECEDEF), statusUrgent = Color(0xFFFF7B73), markHighlight = Color(0xFF6B5A00),
    surfaceBase = Color(0xFF141518), surfaceMuted = Color(0xFF232529), borderSubtle = Color(0xFF303338), borderControl = Color(0xFF5A5E66),
    accents = listOf(Color(0xFF7FA3F5), Color(0xFF5DC79A), Color(0xFFC98BE0), Color(0xFFE39A5E)),
    shadowAmbient = Color.Black.copy(alpha = 0.10f), shadowSpot = Color.Black.copy(alpha = 0.16f))

val LocalPalette = staticCompositionLocalOf { LightPalette }

object Space {
    val s2 = 2.dp; val s4 = 4.dp; val s6 = 6.dp; val s8 = 8.dp; val s12 = 12.dp
    val s11 = 11.dp; val s16 = 16.dp; val s20 = 20.dp; val s24 = 24.dp; val s32 = 32.dp; val s40 = 40.dp; val screenInset = 20.dp
}

/** Fixed measures of the Company screen: breakpoint, columns, org chart strokes (dp values; dashes are on/off lengths). */
object Dim {
    val expandMin = 600.dp; val listWidth = 300.dp; val tableCol = 56.dp
    val badgeInset = 56.dp; val badgeLift = 10.dp; val hairline = 1.dp
    const val lineThin = 1.5f; const val lineLink = 2f
    const val bandDashOn = 6f; const val bandDashOff = 4f; const val linkDashOn = 5f; const val linkDashOff = 4f
}

/** Opacities for tinted fills. */
/** [chip] is the accent tint behind avatars and chips; [clear] is the transparent end of a fade. */
object Alpha { const val chip = 0.14f; const val clear = 0f }

/** Minimum touch target (accessibility). */
object Touch { val min = 48.dp }

object Radius { val dot = 3.dp; val xs = 4.dp; val sm = 10.dp; val md = 14.dp; val lg = 20.dp; val composer = 24.dp; val pill = 28.dp }

/** Shadow depth of floating bars and buttons. */
object Elevation { val floating = 12.dp }

/** Control, icon, indicator, bar and max-width measures. Values are the ones the screens used before they were named. */
object Size {
    val control = 40.dp; val controlLg = 44.dp; val avatarRing = 52.dp; val buttonMin = 52.dp
    val iconXs = 14.dp; val iconSm = 16.dp; val icon = 20.dp; val iconLg = 22.dp
    val spinnerSm = 18.dp; val spinner = 24.dp; val dot = 7.dp
    val stroke = 2.dp; val strokeThin = 1.5.dp
    val bar = 64.dp; val nav = 56.dp; val navPadH = 11.dp; val railNav = 212.dp; val topFade = 72.dp; val listTopInset = 96.dp
    val rail = 72.dp; val listNarrow = 264.dp; val listWide = 300.dp; val wideBreakpoint = 800.dp; val labelBreakpoint = 340.dp
    val reading = 680.dp; val bubbleMax = 300.dp; val attachmentMax = 240.dp; val chipMax = 160.dp
    val askCodeMax = 132.dp; val formMax = 420.dp; val settingsMax = 600.dp
}

/** Durations in ms. Quick: a control changing state. Standard: something entering. Slow: a screen. */
object Motion { const val quick = 150; const val standard = 250; const val slow = 400 }

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold))

/** Sizes are the Figma `type/…` variables; weight, line height and tracking are set here. */
object Type {
    val display = TextStyle(fontFamily = Pretendard, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp)
    val headline = TextStyle(fontFamily = Pretendard, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp)
    val title = TextStyle(fontFamily = Pretendard, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val body = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
    val bodyStrong = TextStyle(fontFamily = Pretendard, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp)
    val label = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
    val labelStrong = TextStyle(fontFamily = Pretendard, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val small = TextStyle(fontFamily = Pretendard, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val caption = TextStyle(fontFamily = Pretendard, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
}

/**
 * The highlighter stroke: the lower 42% of the text's height at 85% opacity, as the Figma token
 * describes it. [fraction] draws it part-way from the start, for the "working" sweep.
 */
fun Modifier.highlighter(color: Color, fraction: Float = 1f) = drawBehind {
    val height = size.height * 0.42f
    drawRect(color.copy(alpha = 0.85f), Offset(0f, size.height - height), GeoSize(size.width * fraction, height))
}

@Composable
fun Wordmark(style: TextStyle = Type.display) {
    Row {
        Text("Hermes ", style = style)
        Text("Lite", Modifier.highlighter(LocalPalette.current.markHighlight).padding(horizontal = Space.s2), style = style)
    }
}

/** Theme chosen in Settings. [System] follows the device. Stored by [key]. */
enum class ThemeMode(val key: String) {
    System("system"), Light("light"), Dark("dark");

    companion object {
        /** Unknown or missing values fall back to [System]. */
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: System
    }
}

@Composable
fun HermesTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Light -> false; ThemeMode.Dark -> true }
    // Status and navigation bar icons follow the chosen theme, not the device's.
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
    val p = if (dark) DarkPalette else LightPalette
    // Material components read the same tokens through their own slots.
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.actionPrimary, onPrimary = p.textOnAction, secondary = p.actionPrimary, onSecondary = p.textOnAction,
        background = p.surfaceBase, onBackground = p.textPrimary, surface = p.surfaceBase, onSurface = p.textPrimary,
        surfaceVariant = p.surfaceMuted, onSurfaceVariant = p.textSecondary,
        surfaceContainerLowest = p.surfaceBase, surfaceContainerLow = p.surfaceBase, surfaceContainer = p.surfaceMuted,
        surfaceContainerHigh = p.surfaceMuted, surfaceContainerHighest = p.surfaceMuted, surfaceTint = Color.Transparent,
        outline = p.borderControl, outlineVariant = p.borderSubtle, error = p.statusUrgent, onError = p.textOnAction)
    // The Markdown renderer maps headings onto display/headline slots, so those stay on the scale too.
    val typography = Typography(
        displayLarge = Type.display, displayMedium = Type.headline, displaySmall = Type.title,
        headlineLarge = Type.headline, headlineMedium = Type.bodyStrong, headlineSmall = Type.bodyStrong,
        titleLarge = Type.title, titleMedium = Type.bodyStrong, titleSmall = Type.labelStrong,
        bodyLarge = Type.body, bodyMedium = Type.label, bodySmall = Type.caption,
        labelLarge = Type.labelStrong, labelMedium = Type.caption, labelSmall = Type.caption)
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
