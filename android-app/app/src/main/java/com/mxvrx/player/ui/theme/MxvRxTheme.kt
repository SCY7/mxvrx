package com.mxvrx.player.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mxvrx.player.core.AppThemeId

private fun paletteDark(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    bg: Color,
    surface: Color,
    surfaceVariant: Color,
    onBg: Color = Color(0xFFF5F4FC),
    amoled: Boolean = false
): ColorScheme {
    val realBg = if (amoled) Color.Black else bg
    val realSurface = if (amoled) Color(0xFF0A0A0D) else surface
    val realVar = if (amoled) Color(0xFF17171F) else surfaceVariant
    return darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF140D24),
        primaryContainer = primary.copy(alpha = 0.24f),
        onPrimaryContainer = primary,
        secondary = secondary,
        onSecondary = Color(0xFF101018),
        secondaryContainer = secondary.copy(alpha = 0.20f),
        onSecondaryContainer = secondary,
        tertiary = tertiary,
        background = realBg,
        onBackground = onBg,
        surface = realSurface,
        onSurface = onBg,
        surfaceVariant = realVar,
        onSurfaceVariant = onBg.copy(alpha = 0.78f),
        surfaceContainerLowest = realBg,
        surfaceContainerLow = realSurface,
        surfaceContainer = realVar,
        surfaceContainerHigh = realVar.copy(alpha = 0.94f),
        outline = onBg.copy(alpha = 0.18f)
    )
}

private fun paletteLight(
    primary: Color,
    secondary: Color,
    tertiary: Color = Color(0xFF0284C7),
    bg: Color = Color(0xFFF6F5FB),
    surface: Color = Color(0xFFFFFFFF),
    surfaceVariant: Color = Color(0xFFECEAF5),
    onBg: Color = Color(0xFF171422)
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primary.copy(alpha = 0.14f),
    onPrimaryContainer = primary,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = secondary.copy(alpha = 0.14f),
    onSecondaryContainer = secondary,
    tertiary = tertiary,
    background = bg,
    onBackground = onBg,
    surface = surface,
    onSurface = onBg,
    surfaceVariant = surfaceVariant,
    onSurfaceVariant = onBg.copy(alpha = 0.72f),
    surfaceContainerLowest = surface,
    surfaceContainerLow = bg,
    surfaceContainer = surfaceVariant,
    surfaceContainerHigh = surfaceVariant.copy(alpha = 0.88f),
    outline = onBg.copy(alpha = 0.14f)
)

private val MxvRxTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
)

@Composable
fun MxvRxTheme(
    themeId: AppThemeId = AppThemeId.PURPLE,
    darkTheme: Boolean = true,
    amoledDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme: ColorScheme = if (themeId == AppThemeId.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val base = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        if (darkTheme && amoledDark) base.copy(background = Color.Black, surface = Color(0xFF0A0A0D)) else base
    } else if (!darkTheme) {
        when (themeId) {
            AppThemeId.CATPPUCCIN -> paletteLight(Color(0xFF8839EF), Color(0xFF1E66F5), Color(0xFFD20F39), bg = Color(0xFFEFF1F5), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE6E9EF), onBg = Color(0xFF4C4F69))
            AppThemeId.NORD -> paletteLight(Color(0xFF3E6D96), Color(0xFF5E81AC), Color(0xFF5D8A66), bg = Color(0xFFECEFF4), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE5E9F0), onBg = Color(0xFF2E3440))
            AppThemeId.TOKYO_NIGHT -> paletteLight(Color(0xFF34548A), Color(0xFF5A4A78), Color(0xFF0F4B6E), bg = Color(0xFFD5D6DB), surface = Color(0xFFF3F4F8), surfaceVariant = Color(0xFFE1E2E7), onBg = Color(0xFF282B36))
            AppThemeId.ROSE_PINE -> paletteLight(Color(0xFFB4637A), Color(0xFF907AA9), Color(0xFF286983), bg = Color(0xFFFAF4ED), surface = Color(0xFFFFFAF3), surfaceVariant = Color(0xFFF2E9E1), onBg = Color(0xFF575279))
            AppThemeId.GRUVBOX -> paletteLight(Color(0xFFB57614), Color(0xFF79740E), Color(0xFFAF3A03), bg = Color(0xFFFBF1C7), surface = Color(0xFFFFFBE6), surfaceVariant = Color(0xFFEBDBB2), onBg = Color(0xFF3C3836))
            AppThemeId.DRACULA -> paletteLight(Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFF0891B2), bg = Color(0xFFF8F7FC), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFEEEBF7), onBg = Color(0xFF1F1D2E))
            else -> paletteLight(Color(0xFF6D28D9), Color(0xFF7C3AED))
        }
    } else {
        when (themeId) {
            AppThemeId.PURPLE, AppThemeId.DYNAMIC -> paletteDark(
                primary = Color(0xFFA78BFA),
                secondary = Color(0xFF7C3AED),
                tertiary = Color(0xFF38BDF8),
                bg = Color(0xFF0F0D16),
                surface = Color(0xFF171422),
                surfaceVariant = Color(0xFF221E32),
                amoled = amoledDark
            )
            AppThemeId.CATPPUCCIN -> paletteDark(
                primary = Color(0xFFCBA6F7),
                secondary = Color(0xFF89B4FA),
                tertiary = Color(0xFFF38BA8),
                bg = Color(0xFF1E1E2E),
                surface = Color(0xFF181825),
                surfaceVariant = Color(0xFF313244),
                onBg = Color(0xFFCDD6F4),
                amoled = amoledDark
            )
            AppThemeId.NORD -> paletteDark(
                primary = Color(0xFF88C0D0),
                secondary = Color(0xFF81A1C1),
                tertiary = Color(0xFFA3BE8C),
                bg = Color(0xFF242933),
                surface = Color(0xFF2E3440),
                surfaceVariant = Color(0xFF3B4252),
                onBg = Color(0xFFECEFF4),
                amoled = amoledDark
            )
            AppThemeId.TOKYO_NIGHT -> paletteDark(
                primary = Color(0xFF7AA2F7),
                secondary = Color(0xFFBB9AF7),
                tertiary = Color(0xFF7DCFFF),
                bg = Color(0xFF1A1B26),
                surface = Color(0xFF1F2335),
                surfaceVariant = Color(0xFF292E42),
                onBg = Color(0xFFC0CAF5),
                amoled = amoledDark
            )
            AppThemeId.ROSE_PINE -> paletteDark(
                primary = Color(0xFFEBBCBA),
                secondary = Color(0xFFC4A7E7),
                tertiary = Color(0xFF9CCFD8),
                bg = Color(0xFF191724),
                surface = Color(0xFF1F1D2E),
                surfaceVariant = Color(0xFF26233A),
                onBg = Color(0xFFE0DEF4),
                amoled = amoledDark
            )
            AppThemeId.GRUVBOX -> paletteDark(
                primary = Color(0xFFFABD2F),
                secondary = Color(0xFFB8BB26),
                tertiary = Color(0xFFFE8019),
                bg = Color(0xFF1D2021),
                surface = Color(0xFF282828),
                surfaceVariant = Color(0xFF3C3836),
                onBg = Color(0xFFEBDBB2),
                amoled = amoledDark
            )
            AppThemeId.DRACULA -> paletteDark(
                primary = Color(0xFFBD93F9),
                secondary = Color(0xFFFF79C6),
                tertiary = Color(0xFF8BE9FD),
                bg = Color(0xFF21222C),
                surface = Color(0xFF282A36),
                surfaceVariant = Color(0xFF383A4E),
                onBg = Color(0xFFF8F8F2),
                amoled = amoledDark
            )
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = MxvRxTypography
    ) {
        // Ensures LocalContentColor NEVER falls back to Color.Black on dark/transparent Liquid Glass containers!
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
            Surface(
                color = scheme.background,
                contentColor = scheme.onBackground,
                content = content
            )
        }
    }
}
