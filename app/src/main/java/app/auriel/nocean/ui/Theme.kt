@file:OptIn(ExperimentalTextApi::class)

package app.auriel.nocean.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.State
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.auriel.nocean.R
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

// ---- Type ------------------------------------------------------------------------------------

private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Inter = FontFamily(
    variable(R.font.inter, 300),
    variable(R.font.inter, 400),
    variable(R.font.inter, 500),
    variable(R.font.inter, 600),
    variable(R.font.inter, 700),
)

/** Geist Mono: an open monospace in the spirit of Apple's SF Mono. */
val Mono = FontFamily(
    variable(R.font.geist_mono, 400),
    variable(R.font.geist_mono, 500),
)

private val baseType = Typography()

private fun TextStyle.inter(tracking: Double = 0.0) =
    copy(fontFamily = Inter, letterSpacing = if (tracking == 0.0) letterSpacing else tracking.sp)

private val NoceanTypography = Typography(
    displayLarge = baseType.displayLarge.inter(-1.0),
    displayMedium = baseType.displayMedium.inter(-0.8),
    displaySmall = baseType.displaySmall.inter(-0.6),
    headlineLarge = baseType.headlineLarge.inter(-0.6).copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = baseType.headlineMedium.inter(-0.4).copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = baseType.headlineSmall.inter(-0.3).copy(fontWeight = FontWeight.SemiBold),
    titleLarge = baseType.titleLarge.inter(-0.2).copy(fontWeight = FontWeight.SemiBold),
    titleMedium = baseType.titleMedium.inter(-0.1).copy(fontWeight = FontWeight.SemiBold),
    titleSmall = baseType.titleSmall.inter(),
    bodyLarge = baseType.bodyLarge.inter(),
    bodyMedium = baseType.bodyMedium.inter(),
    bodySmall = baseType.bodySmall.inter(),
    labelLarge = baseType.labelLarge.inter().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = baseType.labelMedium.inter(),
    labelSmall = baseType.labelSmall.inter(),
)

val MonoSmall = TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 0.2.sp)

// ---- Color -----------------------------------------------------------------------------------
// Palette from PeppertinoCSS (red primary, amber→coral gradient, zinc neutrals)
// plus IBM Carbon blue as the secondary accent.

object Pepper {
    val Red = Color(0xFFE90111)        // --pp-primary      hsl(356 99% 46%)
    val RedLight = Color(0xFFFF4D59)   // --pp-primary-light
    val RedDark = Color(0xFFA8000B)    // --pp-primary-dark
    val Orange = Color(0xFFF77F00)     // --pp-accent
    val Amber = Color(0xFFFFCF67)      // --pp-gradient-start
    val Coral = Color(0xFFEA5853)      // --pp-gradient-end
    val CarbonBlue60 = Color(0xFF0F62FE)
    val CarbonBlue40 = Color(0xFF78A9FF)
    val Success = Color(0xFF22C55E)    // --pp-success hsl(142 71% 45%)
    val AmberDark = Color(0xFFB45309)  // readable gold on the light surface

    // Zinc neutral scale
    val N50 = Color(0xFFFAFAFA)
    val N100 = Color(0xFFF4F4F5)
    val N200 = Color(0xFFE4E4E7)
    val N400 = Color(0xFFA1A1AA)
    val N500 = Color(0xFF71717A)
    val N700 = Color(0xFF3F3F46)
    val N800 = Color(0xFF27272A)
    val N900 = Color(0xFF18181B)
    val N950 = Color(0xFF09090B)
}

private fun scheme(dark: Boolean, primary: Color, secondary: Color, tertiary: Color) =
    if (dark) darkColorScheme(
        primary = primary,
        onPrimary = Color.White,
        secondary = secondary,
        onSecondary = Pepper.N950,
        tertiary = tertiary,
        background = Pepper.N950,
        surface = Pepper.N900,
        surfaceContainerHigh = Pepper.N800,
        onBackground = Pepper.N50,
        onSurface = Pepper.N50,
        onSurfaceVariant = Pepper.N400,
        outline = Pepper.N700,
        error = Pepper.RedLight,
    ) else lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        secondary = secondary,
        onSecondary = Color.White,
        tertiary = tertiary,
        background = Pepper.N50,
        surface = Color.White,
        surfaceContainerHigh = Color.White,
        onBackground = Pepper.N900,
        onSurface = Pepper.N900,
        onSurfaceVariant = Pepper.N500,
        outline = Pepper.N200,
        error = Pepper.RedDark,
    )

@Immutable
data class GlassColors(
    val dark: Boolean,
    val base: Color,
    val tint: Color,
    val cardTint: Color,
    /** Slightly stronger card fill, so a pinned note reads as lifted off the backdrop. */
    val pinnedCardTint: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val blobs: List<Color>,
    val blobAlpha: Float,
    /** Positive-action color (share), taken from each theme's own palette. */
    val success: Color,
    /** Gold used for "there is more to read here" affordances, so they invite a tap. */
    val hint: Color,
)

private fun glassFor(dark: Boolean, blobs: List<Color>, success: Color, hint: Color) =
    if (dark) GlassColors(
        dark = true,
        base = Pepper.N950,
        tint = Pepper.N900.copy(alpha = 0.72f),          // rgb(24 24 27 / .8)
        cardTint = Color.White.copy(alpha = 0.045f),
        pinnedCardTint = Color.White.copy(alpha = 0.11f),
        borderTop = Color.White.copy(alpha = 0.14f),
        borderBottom = Color.White.copy(alpha = 0.04f),  // --pp-glass-border (dark)
        blobs = blobs,
        blobAlpha = 0.34f,
        success = success,
        hint = hint,
    ) else GlassColors(
        dark = false,
        base = Pepper.N50,
        tint = Color.White.copy(alpha = 0.65f),          // --pp-bg-header
        cardTint = Color.White.copy(alpha = 0.55f),
        pinnedCardTint = Color.White.copy(alpha = 0.80f),
        borderTop = Color.White.copy(alpha = 0.90f),
        borderBottom = Color.White.copy(alpha = 0.30f),  // --pp-glass-border
        blobs = blobs,
        blobAlpha = 0.45f,
        success = success,
        hint = hint,
    )

/**
 * Selectable app themes. Ocean and Pepper follow the system light/dark setting; Cherry is always
 * light and Tokyo Night is always dark, because both are single-mode palettes.
 */
enum class AppTheme(val label: String, val forceLight: Boolean = false, val forceDark: Boolean = false) {
    OCEAN("Ocean"), PEPPER("Pepper"), CHERRY("Cherry", forceLight = true), TOKYO("Tokyo Night", forceDark = true);

    /** True when this theme supports both modes, and so respects the manual light/dark choice. */
    val followsMode: Boolean get() = !forceLight && !forceDark

    /** The light/dark mode this theme actually renders in. */
    fun resolveDark(systemDark: Boolean, mode: ThemeMode) = when {
        forceDark -> true
        forceLight -> false
        else -> mode.isDark(systemDark)
    }

    fun colors(dark: Boolean) = when (this) {
        CHERRY -> CherryColors
        TOKYO -> TokyoColors
        OCEAN -> scheme(dark, Carbon.Blue60, if (dark) Carbon.Cyan40 else Carbon.Cyan60, Carbon.Purple60)
        PEPPER -> scheme(dark, if (dark) Pepper.RedLight else Pepper.Red, if (dark) Carbon.Blue40 else Carbon.Blue60, Pepper.Orange)
    }

    fun glass(dark: Boolean) = when (this) {
        CHERRY -> CherryGlass
        TOKYO -> TokyoGlass
        OCEAN -> glassFor(
            dark,
            if (dark) listOf(Carbon.Blue70, Carbon.Cyan70, Carbon.Purple70) else listOf(Carbon.Blue30, Carbon.Cyan30, Carbon.Purple30),
            if (dark) Carbon.Green40 else Carbon.Green50,
            if (dark) Carbon.Yellow30 else Carbon.Yellow50,
        )
        PEPPER -> glassFor(
            dark,
            if (dark) listOf(Pepper.RedDark, Pepper.Coral, Pepper.Orange) else listOf(Pepper.Amber, Pepper.Coral, Pepper.RedLight),
            Pepper.Success,
            if (dark) Pepper.Amber else Pepper.AmberDark,
        )
    }
}

/** Tokyo Night (the "night" variant of enkia/tokyo-night-vscode-theme). */
object Tokyo {
    val BgDark = Color(0xFF16161E)     // editor gutter / darkest chrome
    val Bg = Color(0xFF1A1B26)         // editor background
    val BgHighlight = Color(0xFF292E42)
    val TerminalBlack = Color(0xFF414868)
    val Fg = Color(0xFFC0CAF5)
    val FgDark = Color(0xFFA9B1D6)
    val Comment = Color(0xFF565F89)
    val Blue = Color(0xFF7AA2F7)
    val Cyan = Color(0xFF7DCFFF)
    val Teal = Color(0xFF2AC3DE)
    val Magenta = Color(0xFFBB9AF7)
    val Purple = Color(0xFF9D7CD8)
    val Orange = Color(0xFFFF9E64)
    val Yellow = Color(0xFFE0AF68)
    val Green = Color(0xFF9ECE6A)
    val Red = Color(0xFFF7768E)
}

private val TokyoColors = darkColorScheme(
    primary = Tokyo.Blue,
    onPrimary = Tokyo.BgDark,
    secondary = Tokyo.Magenta,
    onSecondary = Tokyo.BgDark,
    tertiary = Tokyo.Teal,
    background = Tokyo.Bg,
    surface = Color(0xFF1F2335),
    surfaceContainerHigh = Tokyo.BgHighlight,
    onBackground = Tokyo.Fg,
    onSurface = Tokyo.Fg,
    onSurfaceVariant = Tokyo.Comment,
    outline = Tokyo.TerminalBlack,
    error = Tokyo.Red,
)

private val TokyoGlass = GlassColors(
    dark = true,
    base = Tokyo.Bg,
    tint = Color(0xFF1F2335).copy(alpha = 0.74f),
    cardTint = Tokyo.Fg.copy(alpha = 0.05f),
    pinnedCardTint = Tokyo.BgHighlight.copy(alpha = 0.85f),
    borderTop = Tokyo.Blue.copy(alpha = 0.18f),
    borderBottom = Tokyo.Fg.copy(alpha = 0.04f),
    // Kept faint: Tokyo Night's appeal is the flat deep-navy ground, so the aurora only hints at it.
    blobs = listOf(Tokyo.Purple, Tokyo.Blue, Tokyo.Teal),
    blobAlpha = 0.17f,
    success = Tokyo.Green,
    hint = Tokyo.Yellow,
)

/** Solarized Light, with pink standing in for Solarized's yellow. */
object Solarized {
    val Base03 = Color(0xFF002B36)
    val Base02 = Color(0xFF073642)
    val Base01 = Color(0xFF586E75)
    val Base00 = Color(0xFF657B83)
    val Base1 = Color(0xFF93A1A1)
    val Base2 = Color(0xFFEEE8D5)
    val Base3 = Color(0xFFFDF6E3)
    val Yellow = Color(0xFFB58900)      // Solarized's own yellow, kept for accents
    val Pink = Color(0xFFE8367E)        // solid pink (replaces yellow #B58900)
    val PastelPink = Color(0xFFF9A8CB)
    val HotPink = Color(0xFFFF7EB6)
    val Blush = Color(0xFFFFE4EF)
    val Orange = Color(0xFFCB4B16)
    val Red = Color(0xFFDC322F)
    val Magenta = Color(0xFFD33682)
    val Violet = Color(0xFF6C71C4)
    val Blue = Color(0xFF268BD2)
    val Cyan = Color(0xFF2AA198)
    val Green = Color(0xFF859900)
}

private val CherryColors = lightColorScheme(
    primary = Solarized.Pink,
    onPrimary = Color.White,
    secondary = Solarized.Blue,
    onSecondary = Color.White,
    tertiary = Solarized.Cyan,
    background = Solarized.Base3,
    surface = Solarized.Blush,
    surfaceContainerHigh = Color(0xFFFFF1F6),
    onBackground = Solarized.Base02,
    onSurface = Solarized.Base02,
    onSurfaceVariant = Solarized.Base00,
    outline = Solarized.Base1.copy(alpha = 0.5f),
    error = Solarized.Red,
)

private val CherryGlass = GlassColors(
    dark = false,
    base = Solarized.Base3,
    tint = Solarized.Blush.copy(alpha = 0.62f),
    cardTint = Solarized.Blush.copy(alpha = 0.50f),
    pinnedCardTint = Solarized.Blush.copy(alpha = 0.82f),
    borderTop = Color.White.copy(alpha = 0.90f),
    borderBottom = Solarized.PastelPink.copy(alpha = 0.45f),
    blobs = listOf(Solarized.HotPink, Solarized.PastelPink, Solarized.Magenta),
    blobAlpha = 0.55f,
    success = Solarized.Green,
    hint = Solarized.Yellow,
)

/** IBM Carbon color tokens used by the Ocean theme. */
object Carbon {
    val Blue30 = Color(0xFFA6C8FF)
    val Blue40 = Color(0xFF78A9FF)
    val Blue60 = Color(0xFF0F62FE)
    val Blue70 = Color(0xFF0043CE)
    val Cyan30 = Color(0xFF82CFFF)
    val Cyan40 = Color(0xFF33B1FF)
    val Cyan60 = Color(0xFF0072C3)
    val Cyan70 = Color(0xFF00539A)
    val Purple30 = Color(0xFFD4BBFF)
    val Purple60 = Color(0xFF8A3FFC)
    val Purple70 = Color(0xFF6929C4)
    val Green40 = Color(0xFF42BE65)
    val Green50 = Color(0xFF24A148)
    val Yellow30 = Color(0xFFFDDC69)
    val Yellow50 = Color(0xFFB28600)
}

val LocalGlass = staticCompositionLocalOf { AppTheme.OCEAN.glass(false) }

/** One shared clock so every screen's backdrop stays in sync during transitions. */
val LocalAuroraPhase = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/** Manual light/dark override, applied to the themes that support both modes. */
enum class ThemeMode(val label: String) {
    SYSTEM("Auto"), LIGHT("Light"), DARK("Dark");

    fun isDark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun byName(name: String?) = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

class ThemeController(
    val current: AppTheme,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val select: (AppTheme) -> Unit = {},
    val selectMode: (ThemeMode) -> Unit = {},
)

val LocalThemeController = staticCompositionLocalOf { ThemeController(AppTheme.OCEAN) }

@Composable
fun NoceanTheme(
    theme: AppTheme,
    mode: ThemeMode,
    onThemeChange: (AppTheme) -> Unit,
    onModeChange: (ThemeMode) -> Unit,
    content: @Composable () -> Unit,
) {
    val dark = theme.resolveDark(isSystemInDarkTheme(), mode)

    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, dark) {
        val transparent = android.graphics.Color.TRANSPARENT
        activity?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
            navigationBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
        )
    }

    // The backdrop drifts very slowly, so ~15 fps is visually identical to 60 fps while cutting
    // redraws (and the glass blur that re-runs on every redraw) by 4x. The frame clock pauses in
    // the background, so this costs nothing when the app isn't visible.
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) {
            delay(66)
            withFrameMillis { now ->
                val t = ((now - start) % 44_000L) / 22_000f
                phase.floatValue = if (t <= 1f) t else 2f - t
            }
        }
    }
    val target = theme.colors(dark)
    val targetGlass = theme.glass(dark)
    val spec = tween<Color>(550)
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val secondary by animateColorAsState(target.secondary, spec, label = "secondary")
    val blob0 by animateColorAsState(targetGlass.blobs[0], spec, label = "b0")
    val blob1 by animateColorAsState(targetGlass.blobs[1], spec, label = "b1")
    val blob2 by animateColorAsState(targetGlass.blobs[2], spec, label = "b2")
    val colors = target.copy(primary = primary, secondary = secondary)
    val glass = targetGlass.copy(blobs = listOf(blob0, blob1, blob2))

    CompositionLocalProvider(
        LocalGlass provides glass,
        LocalAuroraPhase provides phase,
        LocalThemeController provides ThemeController(theme, mode, onThemeChange, onModeChange),
    ) {
        MaterialTheme(colorScheme = colors, typography = NoceanTypography) {
            CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
        }
    }
}

// ---- Glass -----------------------------------------------------------------------------------

/** Soft drifting color fields that give the frosted surfaces something to refract. */
@Composable
fun Aurora(modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    val phase = LocalAuroraPhase.current
    Canvas(modifier.fillMaxSize().background(glass.base)) {
        val p = phase.value
        val w = size.width
        val h = size.height
        blob(Offset(w * (0.10f + 0.25f * p), h * (0.10f + 0.10f * p)), w * 0.95f, glass.blobs[0], glass.blobAlpha)
        blob(Offset(w * (0.95f - 0.30f * p), h * (0.50f - 0.12f * p)), w * 0.85f, glass.blobs[1], glass.blobAlpha)
        blob(Offset(w * (0.25f + 0.35f * p), h * (0.95f - 0.08f * p)), w * 0.90f, glass.blobs[2], glass.blobAlpha)
    }
}

private fun DrawScope.blob(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), center, radius),
        radius = radius,
        center = center,
    )
}

/** Frosted glass: real backdrop blur on Android 12+, translucent tint on Android 10–11. */
@Composable
fun Modifier.glass(state: HazeState?, shape: Shape, tint: Color = LocalGlass.current.tint): Modifier {
    val glass = LocalGlass.current
    val surface = if (state != null) {
        Modifier.hazeEffect(
            state = state,
            style = HazeStyle(
                backgroundColor = glass.base,
                tint = HazeTint(tint),
                blurRadius = 26.dp,
                noiseFactor = 0.05f,
                fallbackTint = HazeTint(tint.copy(alpha = (tint.alpha + 0.35f).coerceAtMost(0.92f))),
            ),
        )
    } else {
        Modifier.background(tint)
    }
    return this
        .clip(shape)
        .then(surface)
        .border(1.dp, Brush.verticalGradient(listOf(glass.borderTop, glass.borderBottom)), shape)
}
