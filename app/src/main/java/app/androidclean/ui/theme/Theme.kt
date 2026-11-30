package app.androidclean.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(
    primary = Color(0xFF0B6E4F), onPrimary = Color.White,
    primaryContainer = Color(0xFFB8F5D8), onPrimaryContainer = Color(0xFF002115),
    secondary = Color(0xFF4C6358), secondaryContainer = Color(0xFFCEE9DA),
    tertiary = Color(0xFF3D6373), tertiaryContainer = Color(0xFFC1E8FB),
    background = Color(0xFFF7F9FC), surface = Color(0xFFF7F9FC),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF8CD8B5), onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF00513A), onPrimaryContainer = Color(0xFFB8F5D8),
    secondary = Color(0xFFB3CCBF), secondaryContainer = Color(0xFF354B40),
    tertiary = Color(0xFFA5CCDF), tertiaryContainer = Color(0xFF244C5B),
)

/** Status colours that stay readable in light and dark themes. */
@Immutable
data class StatusColors(
    val safe: Color, val safeBg: Color,
    val warn: Color, val warnBg: Color,
    val danger: Color, val dangerBg: Color,
    val info: Color, val infoBg: Color,
)

val LocalStatus = staticCompositionLocalOf {
    StatusColors(Color.Green, Color.Green, Color.Yellow, Color.Yellow, Color.Red, Color.Red, Color.Blue, Color.Blue)
}

private fun status(dark: Boolean) = if (dark) StatusColors(
    safe = Color(0xFF7EDBA8), safeBg = Color(0xFF113A27),
    warn = Color(0xFFF2C46B), warnBg = Color(0xFF3D2E0B),
    danger = Color(0xFFFFB4AB), dangerBg = Color(0xFF4A1512),
    info = Color(0xFF9ECAFF), infoBg = Color(0xFF0F3152),
) else StatusColors(
    safe = Color(0xFF136C3E), safeBg = Color(0xFFD5F5E1),
    warn = Color(0xFF7A5300), warnBg = Color(0xFFFFEBC2),
    danger = Color(0xFFB3261E), dangerBg = Color(0xFFFFDAD6),
    info = Color(0xFF0B5CAD), infoBg = Color(0xFFD7E8FF),
)

@Composable
fun AndroidCleanTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme: ColorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalStatus provides status(dark)) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp),
            ),
            content = content,
        )
    }
}
