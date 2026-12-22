package com.mateof.kanal.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mateof.kanal.data.prefs.AppTheme
import com.mateof.kanal.ui.LocalLayoutMode
import com.mateof.kanal.ui.currentLayoutMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class KanalPalette(
    val background: Color,
    val backgroundElevated: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val outline: Color,
    val accent: Color,
    val accentDim: Color,
    val onAccent: Color,
    val secondary: Color,
    val glow: Color
)

val AppTheme.palette: KanalPalette
    get() = when (this) {
        AppTheme.OCEAN -> KanalPalette(
            background = Color(0xFF07090F),
            backgroundElevated = Color(0xFF0C111C),
            surface = Color(0xFF141A28),
            surfaceVariant = Color(0xFF1D2538),
            outline = Color(0xFF2C3549),
            accent = Color(0xFF35E0C8),
            accentDim = Color(0xFF1E8C7E),
            onAccent = Color(0xFF06231F),
            secondary = Color(0xFF7C6BFF),
            glow = Color(0xFF111C2E)
        )
        AppTheme.CINEMA -> KanalPalette(
            background = Color(0xFF0B0907),
            backgroundElevated = Color(0xFF14110D),
            surface = Color(0xFF1E1913),
            surfaceVariant = Color(0xFF2B241B),
            outline = Color(0xFF3F3527),
            accent = Color(0xFFFFC145),
            accentDim = Color(0xFF9C7322),
            onAccent = Color(0xFF2A1C00),
            secondary = Color(0xFFFF7A59),
            glow = Color(0xFF2A1E10)
        )
        AppTheme.AURORA -> KanalPalette(
            background = Color(0xFF0A0812),
            backgroundElevated = Color(0xFF120E1E),
            surface = Color(0xFF1B1530),
            surfaceVariant = Color(0xFF271F44),
            outline = Color(0xFF3B305E),
            accent = Color(0xFFB9A2FF),
            accentDim = Color(0xFF6A4FC4),
            onAccent = Color(0xFF1C0F3D),
            secondary = Color(0xFFFF6FB5),
            glow = Color(0xFF221640)
        )
        AppTheme.FOREST -> KanalPalette(
            background = Color(0xFF070B09),
            backgroundElevated = Color(0xFF0D1410),
            surface = Color(0xFF141E18),
            surfaceVariant = Color(0xFF1D2B22),
            outline = Color(0xFF2C3E32),
            accent = Color(0xFF7EE787),
            accentDim = Color(0xFF3D8A47),
            onAccent = Color(0xFF07240C),
            secondary = Color(0xFF4FC3F7),
            glow = Color(0xFF10251A)
        )
        AppTheme.SUNSET -> KanalPalette(
            background = Color(0xFF0D0809),
            backgroundElevated = Color(0xFF170E10),
            surface = Color(0xFF221518),
            surfaceVariant = Color(0xFF301D21),
            outline = Color(0xFF472B31),
            accent = Color(0xFFFF8A73),
            accentDim = Color(0xFFB04E3D),
            onAccent = Color(0xFF2E0B05),
            secondary = Color(0xFFFFC145),
            glow = Color(0xFF2B1216)
        )
        AppTheme.OLED -> KanalPalette(
            background = Color(0xFF000000),
            backgroundElevated = Color(0xFF07080B),
            surface = Color(0xFF101218),
            surfaceVariant = Color(0xFF1A1D26),
            outline = Color(0xFF282C38),
            accent = Color(0xFF35E0C8),
            accentDim = Color(0xFF1E8C7E),
            onAccent = Color(0xFF06231F),
            secondary = Color(0xFF7C6BFF),
            glow = Color(0xFF000000)
        )
    }

/**
 * A 10-foot palette: near-black backgrounds so the panel does not glow in a
 * dark room, one bright accent that means "this has focus", and a violet
 * secondary reserved for progress and "on air" markers.
 */
object KanalColors {
    var palette by mutableStateOf(AppTheme.OCEAN.palette)

    val Background get() = palette.background
    val BackgroundElevated get() = palette.backgroundElevated
    val Surface get() = palette.surface
    val SurfaceVariant get() = palette.surfaceVariant
    val Outline get() = palette.outline

    val Accent get() = palette.accent
    val AccentDim get() = palette.accentDim
    val OnAccent get() = palette.onAccent
    val Secondary get() = palette.secondary
    val Live = Color(0xFFFF5470)

    val OnBackground = Color(0xFFEDF1F8)
    val OnSurfaceMuted = Color(0xFF95A0B5)
    val OnSurfaceFaint = Color(0xFF5D6880)

    val Error = Color(0xFFFF6B6B)
    val Warning = Color(0xFFFFB84D)
    val Scrim = Color(0xCC05070C)
}

object KanalMotion {
    var reduced by mutableStateOf(false)
}

private fun colorSchemeOf(p: KanalPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentDim,
    onPrimaryContainer = Color(0xFFF2FFFC),
    secondary = p.secondary,
    onSecondary = Color.White,
    secondaryContainer = p.surfaceVariant,
    onSecondaryContainer = Color(0xFFE4E0FF),
    background = p.background,
    onBackground = KanalColors.OnBackground,
    surface = p.surface,
    onSurface = KanalColors.OnBackground,
    surfaceVariant = p.surfaceVariant,
    onSurfaceVariant = KanalColors.OnSurfaceMuted,
    outline = p.outline,
    outlineVariant = p.surfaceVariant,
    error = KanalColors.Error,
    onError = Color.White,
    scrim = KanalColors.Scrim
)

/** Text is a step larger than the phone defaults: it is read from the sofa. */
private val KanalTypography = Typography(
    displayLarge = TextStyle(fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.Bold),
    displayMedium = TextStyle(fontSize = 42.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold),
    displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold),
    headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 23.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

/** Subtle glow so a full-screen dark background is not a flat void. */
val AppBackgroundBrush: Brush
    get() = Brush.linearGradient(
        0f to KanalColors.palette.glow,
        0.45f to KanalColors.Background,
        1f to KanalColors.Background.copy(red = KanalColors.Background.red * 0.7f, green = KanalColors.Background.green * 0.7f, blue = KanalColors.Background.blue * 0.7f)
    )

@Composable
fun KanalTheme(content: @Composable () -> Unit) {
    val palette = KanalColors.palette
    val scheme = remember(palette) { colorSchemeOf(palette) }
    MaterialTheme(colorScheme = scheme, typography = KanalTypography) {
        CompositionLocalProvider(LocalLayoutMode provides currentLayoutMode()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AppBackgroundBrush)
            ) {
                content()
            }
        }
    }
}

/** Standard 10-foot overscan padding. */
object Spacing {
    val screenHorizontal = 48.dp
    val screenVertical = 28.dp
    val section = 26.dp
    val item = 14.dp
}
