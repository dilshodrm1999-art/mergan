package uz.mergan.textile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Teal = Color(0xFF0E7C66)
private val TealDark = Color(0xFF0A5C4C)
private val Amber = Color(0xFFFFC300)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    secondary = Amber,
    onSecondary = Color(0xFF1B1B1B),
    background = Color(0xFFF7F8F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFE9EDEB)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF53C2A8),
    onPrimary = Color(0xFF00382C),
    secondary = Amber,
    background = Color(0xFF111513),
    surface = Color(0xFF1A201E)
)

@Composable
fun MerganTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
