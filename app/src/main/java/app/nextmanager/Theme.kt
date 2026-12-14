package app.nextmanager

import android.graphics.Color.TRANSPARENT
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Success colors, missing from the Material 3 scheme. */
data class StatusColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
)

private val LightStatus = StatusColors(Color(0xFF1B6D35), Color(0xFFB7F1C4), Color(0xFF00210B))
private val DarkStatus = StatusColors(Color(0xFF8CD79E), Color(0xFF0B5228), Color(0xFFA8F4B9))
val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/** Chart series colors; dark values are their own steps, checked for contrast and color-blind separation. */
data class ChartColors(val total: Color, val blocked: Color)

private val LightChart = ChartColors(Color(0xFF2A5BC0), Color(0xFFBA1A1A))
private val DarkChart = ChartColors(Color(0xFF5B86E5), Color(0xFFE8604F))
val LocalChartColors = staticCompositionLocalOf { LightChart }

// Tonal palette generated around the brand blue #1E63E9.
private val LightScheme = lightColorScheme(
    primary = Color(0xFF2A5BC0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E2FF),
    onPrimaryContainer = Color(0xFF001945),
    secondary = Color(0xFF565E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131C2B),
    tertiary = Color(0xFF006A60),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF9EF2E4),
    onTertiaryContainer = Color(0xFF00201C),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F8FF),
    onBackground = Color(0xFF1A1B20),
    surface = Color(0xFFF7F8FF),
    onSurface = Color(0xFF1A1B20),
    surfaceVariant = Color(0xFFE1E2EC),
    onSurfaceVariant = Color(0xFF44474F),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEEF0FA),
    surfaceContainerHigh = Color(0xFFE8EAF5),
    surfaceContainerHighest = Color(0xFFE2E4EF),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFB0C6FF),
    onPrimary = Color(0xFF002D6F),
    primaryContainer = Color(0xFF1A4396),
    onPrimaryContainer = Color(0xFFD9E2FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283041),
    secondaryContainer = Color(0xFF3E4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFF82D5C8),
    onTertiary = Color(0xFF003731),
    tertiaryContainer = Color(0xFF005048),
    onTertiaryContainer = Color(0xFF9EF2E4),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF121520),
    onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF121520),
    onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    outline = Color(0xFF8F9099),
    outlineVariant = Color(0xFF3A3E4A),
    surfaceContainerLowest = Color(0xFF0D1019),
    surfaceContainerLow = Color(0xFF1A1E2B),
    surfaceContainer = Color(0xFF1E2230),
    surfaceContainerHigh = Color(0xFF262B3A),
    surfaceContainerHighest = Color(0xFF313646),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** mode: 0 = system, 1 = light, 2 = dark. dynamic: wallpaper colors (Android 12+). */
@Composable
fun AppTheme(mode: Int, dynamic: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkScheme
        else -> LightScheme
    }
    // Status/navigation bar icons follow the app theme, not the system one.
    DisposableEffect(dark) {
        val style = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
        (ctx as? ComponentActivity)?.enableEdgeToEdge(style, style)
        onDispose {}
    }
    CompositionLocalProvider(
        LocalStatusColors provides if (dark) DarkStatus else LightStatus,
        LocalChartColors provides if (dark) DarkChart else LightChart,
    ) {
        MaterialTheme(colorScheme = scheme, shapes = AppShapes, content = content)
    }
}
