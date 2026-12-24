package ca.huprinsystems.penbridge.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val Blue = Color(0xFF3D7EFF)
private val BlueDark = Color(0xFF2A5BD7)
private val Teal = Color(0xFF28C7B7)

private val DarkColors = darkColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = Teal,
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EAF2),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EAF2),
    surfaceVariant = Color(0xFF232A33),
    onSurfaceVariant = Color(0xFFAEB7C2),
)

private val LightColors = lightColorScheme(
    primary = BlueDark,
    onPrimary = Color.White,
    secondary = Teal,
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF131720),
    surface = Color.White,
    onSurface = Color(0xFF131720),
)

private val AppTypography = Typography()

@Composable
fun PenBridgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content
    )
}
