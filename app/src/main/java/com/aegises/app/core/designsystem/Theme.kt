package com.aegises.app.core.designsystem

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Graphite & Navy Dark Theme tokens (from Stitch DESIGN.md)
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF89D3D1),
    onPrimary = Color(0xFF003736),
    primaryContainer = Color(0xFF2B7A78),
    onPrimaryContainer = Color(0xFFBEFFFC),
    secondary = Color(0xFFB1CADE),
    onSecondary = Color(0xFF1A3343),
    secondaryContainer = Color(0xFF31495B),
    onSecondaryContainer = Color(0xFF9FB8CD),
    tertiary = Color(0xFFFFB694),
    onTertiary = Color(0xFF522309),
    tertiaryContainer = Color(0xFF9E5F41),
    onTertiaryContainer = Color(0xFFFFF0EB),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690004),
    errorContainer = Color(0xFF930009),
    onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF0E141D),
    onBackground = Color(0xFFDDE2F0),
    surface = Color(0xFF0E141D),
    onSurface = Color(0xFFDDE2F0),
    surfaceDim = Color(0xFF0E141D),
    surfaceBright = Color(0xFF333944),
    surfaceContainerLowest = Color(0xFF080E18),
    surfaceContainerLow = Color(0xFF161C26),
    surfaceContainer = Color(0xFF1A202A),
    surfaceContainerHigh = Color(0xFF242A34),
    surfaceContainerHighest = Color(0xFF2F3540),
    surfaceVariant = Color(0xFF3F4948),
    onSurfaceVariant = Color(0xFFBEC9C7),
    outline = Color(0xFF889392),
    outlineVariant = Color(0xFF3F4948),
    inverseSurface = Color(0xFFDDE2F0),
    inverseOnSurface = Color(0xFF2B313B),
    inversePrimary = Color(0xFF126967),
    scrim = Color(0xFF000000),
)

// Matching Light Theme tokens (from Stitch DESIGN.md)
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF00615F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF2B7A78),
    onPrimaryContainer = Color(0xFFBEFFFC),
    secondary = Color(0xFF496173),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE6FB),
    onSecondaryContainer = Color(0xFF4F6779),
    tertiary = Color(0xFF81472B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF9E5F41),
    onTertiaryContainer = Color(0xFFFFF0EB),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF930009),
    background = Color(0xFFF9F9FF),
    onBackground = Color(0xFF161C26),
    surface = Color(0xFFF9F9FF),
    onSurface = Color(0xFF161C26),
    surfaceDim = Color(0xFFD5DAE8),
    surfaceBright = Color(0xFFF9F9FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F3FF),
    surfaceContainer = Color(0xFFE8EEFC),
    surfaceContainerHigh = Color(0xFFE3E8F6),
    surfaceContainerHighest = Color(0xFFDDE2F0),
    surfaceVariant = Color(0xFFDAE5E3),
    onSurfaceVariant = Color(0xFF3F4948),
    outline = Color(0xFF6F7978),
    outlineVariant = Color(0xFFBEC9C7),
    inverseSurface = Color(0xFF2B313B),
    inverseOnSurface = Color(0xFFEBF1FF),
    inversePrimary = Color(0xFF89D3D1),
    scrim = Color(0xFF000000),
)

@Immutable
data class AegisesExtendedColors(
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val verified: Color,
    val onVerified: Color,
    val verifiedContainer: Color,
    val onVerifiedContainer: Color,
)

private val DarkExtendedColors = AegisesExtendedColors(
    warning = Color(0xFFFFB77D),
    onWarning = Color(0xFF4D2600),
    warningContainer = Color(0xFF6E3900),
    onWarningContainer = Color(0xFFFFDCC3),
    verified = Color(0xFF79DB8D),
    onVerified = Color(0xFF003916),
    verifiedContainer = Color(0xFF005323),
    onVerifiedContainer = Color(0xFF95F8A7),
)

private val LightExtendedColors = AegisesExtendedColors(
    warning = Color(0xFF904D00),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFFDCC3),
    onWarningContainer = Color(0xFF2F1500),
    verified = Color(0xFF006D30),
    onVerified = Color(0xFFFFFFFF),
    verifiedContainer = Color(0xFF95F8A7),
    onVerifiedContainer = Color(0xFF00210A),
)

val LocalAegisesColors = staticCompositionLocalOf { DarkExtendedColors }

enum class AppThemeMode { SYSTEM, DARK, LIGHT }

object AegisesTheme {
    val extendedColors: AegisesExtendedColors
        @Composable get() = LocalAegisesColors.current
}

@Composable
fun AegisesTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalAegisesColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AegisesTypography,
            shapes = AegisesShapes,
            content = content,
        )
    }
}
