package app.calcounter.ui.theme

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.calcounter.R
import app.calcounter.data.settings.EnergyUnit
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.ThemeMode
import app.calcounter.data.settings.ViewStyle

// Speckled enamelware: a cobalt panel on top, white plates on a pale worktop. Dark mode is the same kitchen at midnight.
private val Light = lightColorScheme(
    primary = Color(0xFF1C3FAA), onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE6FB), onPrimaryContainer = Color(0xFF0E2672),
    secondary = Color(0xFF45506E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDFE6FB), onSecondaryContainer = Color(0xFF0E2672),
    tertiary = Color(0xFFA8324C), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFBE3E7), onTertiaryContainer = Color(0xFF5C1022),
    background = Color(0xFFEDF1FA), onBackground = Color(0xFF10172B),
    surface = Color.White, onSurface = Color(0xFF10172B), onSurfaceVariant = Color(0xFF505A75),
    surfaceTint = Color(0xFF1C3FAA),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F8FC), surfaceContainer = Color(0xFFF1F4FA),
    surfaceContainerHigh = Color(0xFFE6EBF6), surfaceContainerHighest = Color(0xFFDCE3F2),
    outline = Color(0xFF727C99), outlineVariant = Color(0xFFDCE2EE),
    inverseSurface = Color(0xFF182242), inverseOnSurface = Color.White, inversePrimary = Color(0xFFB6C6FF),
    error = Color(0xFFB3261E), onError = Color.White, errorContainer = Color(0xFFFBE4E2), onErrorContainer = Color(0xFF6B120D),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9DB4FF), onPrimary = Color(0xFF0A1C55),
    primaryContainer = Color(0xFF26397A), onPrimaryContainer = Color(0xFFDDE5FF),
    secondary = Color(0xFFB4BEDA), onSecondary = Color(0xFF1B2440),
    secondaryContainer = Color(0xFF26397A), onSecondaryContainer = Color(0xFFDDE5FF),
    tertiary = Color(0xFFF2A0B0), onTertiary = Color(0xFF4D0D1D),
    tertiaryContainer = Color(0xFF5E2030), onTertiaryContainer = Color(0xFFFBDDE3),
    background = Color(0xFF0A0F1D), onBackground = Color(0xFFE9EDF8),
    surface = Color(0xFF151E35), onSurface = Color(0xFFE9EDF8), onSurfaceVariant = Color(0xFFA9B3CC),
    surfaceTint = Color(0xFF9DB4FF),
    surfaceContainerLowest = Color(0xFF080D1A), surfaceContainerLow = Color(0xFF19233D), surfaceContainer = Color(0xFF1D2845),
    surfaceContainerHigh = Color(0xFF24304F), surfaceContainerHighest = Color(0xFF2E3B5E),
    outline = Color(0xFF7F8BAA), outlineVariant = Color(0xFF2A3554),
    inverseSurface = Color(0xFFE9EDF8), inverseOnSurface = Color(0xFF10172B), inversePrimary = Color(0xFF1C3FAA),
    error = Color(0xFFFFB4AB), onError = Color(0xFF5F1410), errorContainer = Color(0xFF5B1B17), onErrorContainer = Color(0xFFFFDAD5),
)

/** Macro colours, checked for colour-blind separation on each surface. They are always shown next to a label. */
@Immutable
data class MacroColours(val protein: Color, val carbs: Color, val fat: Color)

private val LightMacros = MacroColours(protein = Color(0xFFC2415B), carbs = Color(0xFFC98500), fat = Color(0xFF1F8A70))
private val DarkMacros = MacroColours(protein = Color(0xFFD9566F), carbs = Color(0xFFC98500), fat = Color(0xFF2A9A80))
private val PanelMacros = MacroColours(protein = Color(0xFFFF9DB0), carbs = Color(0xFFFFC861), fat = Color(0xFF7FE0C0))

/**
 * What the two views differ in. Screens are written once: in the minimal view the panel takes the colour of the page,
 * cards lose their surface, and [app.calcounter.ui.components] leaves out drawings and extras.
 */
@Immutable
data class Look(
    val isMinimal: Boolean,
    val isDark: Boolean,
    /** The enamel panel behind each screen's title. */
    val panel: Color,
    val onPanel: Color,
    val onPanelMuted: Color,
    /** The unfilled part of a bar on the panel. */
    val panelTrack: Color,
    /** The filled part, and what goes past the goal. */
    val panelFill: Color,
    val panelOver: Color,
    val panelMacros: MacroColours,
) {
    /** The system's clock and battery sit on the panel. */
    val hasLightStatusIcons: Boolean get() = panel.luminance() < 0.4f

    companion object {
        internal fun full(colours: ColorScheme, dark: Boolean, wallpaper: Boolean) = Look(
            isMinimal = false, isDark = dark,
            panel = when { wallpaper && dark -> colours.primaryContainer; wallpaper -> colours.primary; dark -> Color(0xFF18338F); else -> Color(0xFF1C3FAA) },
            onPanel = if (wallpaper && dark) colours.onPrimaryContainer else if (wallpaper) colours.onPrimary else Color.White,
            onPanelMuted = if (wallpaper && dark) colours.onPrimaryContainer.copy(alpha = 0.8f) else if (wallpaper) colours.onPrimary.copy(alpha = 0.82f) else Color(0xFFCBD6FB),
            panelTrack = Color.Black.copy(alpha = 0.26f), panelFill = Color.White, panelOver = Color(0xFFFF9B8F), panelMacros = PanelMacros,
        )

        internal fun minimal(colours: ColorScheme, dark: Boolean) = Look(
            isMinimal = true, isDark = dark, panel = colours.background, onPanel = colours.onSurface, onPanelMuted = colours.onSurfaceVariant,
            panelTrack = colours.surfaceContainerHigh, panelFill = colours.primary, panelOver = colours.error, panelMacros = if (dark) DarkMacros else LightMacros,
        )
    }
}

/** One plain page: no worktop, no cards. True black at night, so the screen's pixels are off. */
private fun ColorScheme.flat(dark: Boolean): ColorScheme {
    val page = if (dark) Color.Black else Color.White
    return copy(background = page, surface = page, surfaceContainerLowest = page)
}

val LocalLook = staticCompositionLocalOf { Look.full(Light, dark = false, wallpaper = false) }
val LocalMacroColours = staticCompositionLocalOf { LightMacros }
val LocalEnergyUnit = staticCompositionLocalOf { EnergyUnit.Kcal }

@OptIn(ExperimentalTextApi::class)
private fun archivo(weight: Int, width: Float) = Font(
    R.font.archivo,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

private val Archivo = FontFamily(archivo(400, 100f), archivo(500, 100f), archivo(600, 100f), archivo(700, 100f))

/** The wide cut, used only for figures so that a weight reads like a scale's display. */
private val ArchivoWide = FontFamily(archivo(500, 118f), archivo(600, 118f))

/** Styles for numbers. Digits share one width so values don't shift as they change. */
object Figures {
    private fun figure(size: Int, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
        fontFamily = ArchivoWide, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.08).sp,
        letterSpacing = (-0.02).em, fontFeatureSettings = "tnum",
    )

    val Hero = figure(76)
    val Display = figure(64)
    val Large = figure(44)
    val Medium = figure(26)
    val Small = figure(17)
    val Tiny = figure(14, FontWeight.Medium)
}

private fun text(size: Double, line: Double, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) =
    TextStyle(fontFamily = Archivo, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.em)

private val Type = Typography(
    displayLarge = text(48.0, 52.0, FontWeight.SemiBold, -0.02),
    displayMedium = text(40.0, 44.0, FontWeight.SemiBold, -0.02),
    displaySmall = text(34.0, 38.0, FontWeight.SemiBold, -0.015),
    headlineLarge = text(30.0, 35.0, FontWeight.SemiBold, -0.015),
    headlineMedium = text(26.0, 31.0, FontWeight.SemiBold, -0.012),
    headlineSmall = text(23.0, 28.0, FontWeight.SemiBold, -0.01),
    titleLarge = text(20.0, 25.0, FontWeight.SemiBold, -0.005),
    titleMedium = text(17.0, 22.0, FontWeight.SemiBold),
    titleSmall = text(15.0, 20.0, FontWeight.SemiBold),
    bodyLarge = text(16.5, 23.0),
    bodyMedium = text(14.5, 20.0),
    bodySmall = text(13.0, 18.0),
    labelLarge = text(15.0, 20.0, FontWeight.SemiBold),
    labelMedium = text(13.0, 17.0, FontWeight.Medium),
    labelSmall = text(12.0, 16.0, FontWeight.Medium),
)

private val Corners = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** CalCounter's own colours, for places outside the theme such as the widget. */
internal fun appColours(view: ViewStyle, dark: Boolean): Pair<ColorScheme, Look> = (if (dark) Dark else Light).dressed(view, dark, wallpaper = false)

private fun ColorScheme.dressed(view: ViewStyle, dark: Boolean, wallpaper: Boolean): Pair<ColorScheme, Look> =
    if (view == ViewStyle.Minimal) flat(dark).let { it to Look.minimal(it, dark) } else this to Look.full(this, dark, wallpaper)

@Composable
fun CalCounterTheme(
    mode: ThemeMode = ThemeMode.System,
    wallpaperColours: Boolean = false,
    energyUnit: EnergyUnit = EnergyUnit.Kcal,
    view: ViewStyle = ViewStyle.Full,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val (colours, look) = when {
        wallpaperColours && dark -> dynamicDarkColorScheme(context).dressed(view, dark = true, wallpaper = true)
        // Android's own light scheme puts the page and the cards in nearly the same colour.
        wallpaperColours -> dynamicLightColorScheme(context).let { it.copy(background = it.surfaceContainer, surface = it.surfaceContainerLowest) }.dressed(view, dark = false, wallpaper = true)
        else -> appColours(view, dark)
    }
    SystemIcons(look)
    CompositionLocalProvider(
        LocalMacroColours provides if (dark) DarkMacros else LightMacros,
        LocalEnergyUnit provides energyUnit,
        LocalLook provides look,
    ) {
        MaterialTheme(colorScheme = colours, typography = Type, shapes = Corners) {
            CompositionLocalProvider(LocalContentColor provides colours.onBackground, content = content)
        }
    }
}

/** Keeps the clock and the navigation handle readable on what this theme draws behind them. */
@Composable
private fun SystemIcons(look: Look) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window, look.hasLightStatusIcons, look.isDark) {
        val icons = WindowCompat.getInsetsController(window, view)
        val lightStatus = icons.isAppearanceLightStatusBars
        val lightNavigation = icons.isAppearanceLightNavigationBars
        icons.isAppearanceLightStatusBars = !look.hasLightStatusIcons
        icons.isAppearanceLightNavigationBars = !look.isDark
        onDispose {
            icons.isAppearanceLightStatusBars = lightStatus
            icons.isAppearanceLightNavigationBars = lightNavigation
        }
    }
}
