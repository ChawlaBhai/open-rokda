package dev.openrokda.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.openrokda.R

val Green = Color(0xFF4CC764)
val GreenDeep = Color(0xFF2FA24B)
val Lavender = Color(0xFFA79BFF)
val Amber = Color(0xFFFFAD00)
val Ink = Color(0xFF0A0A0B)
val Red = Color(0xFFE5484D)

@Immutable
class Rc(
    val dark: Boolean, val bg: Color, val onBg: Color, val muted: Color, val chip: Color,
    val sheet: Color, val onSheet: Color, val sheetMuted: Color, val line: Color,
)

val DarkRc = Rc(true, Color(0xFF0A0A0B), Color.White, Color(0xFF8E8E96), Color(0xFF1C1C1F),
    Color(0xFFF6F6F2), Ink, Color(0xFF7A7A82), Color(0xFFE6E6E0))
val LightRc = Rc(false, Color(0xFFF1F1EC), Ink, Color(0xFF6E6E76), Color.White,
    Color.White, Ink, Color(0xFF7A7A82), Color(0xFFEAEAE4))

val LocalRc = staticCompositionLocalOf { DarkRc }
val rc: Rc @Composable @ReadOnlyComposable get() = LocalRc.current

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun jk(w: Int) = Font(R.font.jakarta, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Jakarta = FontFamily(jk(400), jk(500), jk(600), jk(700), jk(800))

private fun Typography.withFont(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f, letterSpacing = 0.sp), displayMedium = displayMedium.copy(fontFamily = f, letterSpacing = 0.sp), displaySmall = displaySmall.copy(fontFamily = f, letterSpacing = 0.sp),
    headlineLarge = headlineLarge.copy(fontFamily = f, letterSpacing = 0.sp), headlineMedium = headlineMedium.copy(fontFamily = f, letterSpacing = 0.sp), headlineSmall = headlineSmall.copy(fontFamily = f, letterSpacing = 0.sp),
    titleLarge = titleLarge.copy(fontFamily = f, letterSpacing = 0.sp), titleMedium = titleMedium.copy(fontFamily = f, letterSpacing = 0.sp), titleSmall = titleSmall.copy(fontFamily = f, letterSpacing = 0.sp),
    bodyLarge = bodyLarge.copy(fontFamily = f, letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(fontFamily = f, letterSpacing = 0.sp), bodySmall = bodySmall.copy(fontFamily = f, letterSpacing = 0.sp),
    labelLarge = labelLarge.copy(fontFamily = f, letterSpacing = 0.sp), labelMedium = labelMedium.copy(fontFamily = f, letterSpacing = 0.sp), labelSmall = labelSmall.copy(fontFamily = f, letterSpacing = 0.sp),
)

/** mode: 0 system, 1 light, 2 dark */
@Composable
fun RokdaTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val r = if (dark) DarkRc else LightRc
    // the clock and battery follow this app's look, not the phone's, or they are black on black
    val w = (LocalContext.current as? ComponentActivity)?.window
    SideEffect { w?.let { WindowCompat.getInsetsController(it, it.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } } }
    val scheme = if (dark) darkColorScheme(primary = Green, onPrimary = Ink, background = r.bg, surface = r.bg, onSurface = r.onBg, secondary = Lavender)
    else lightColorScheme(primary = Green, onPrimary = Ink, background = r.bg, surface = r.sheet, onSurface = r.onBg, secondary = Lavender)
    CompositionLocalProvider(LocalRc provides r) {
        MaterialTheme(colorScheme = scheme, typography = Typography().withFont(Jakarta), content = content)
    }
}

val Num = TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold)
