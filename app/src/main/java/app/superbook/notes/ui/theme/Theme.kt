package app.superbook.notes.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF1B2430)
val Sand = Color(0xFFF4EFE6)
val Paper = Color(0xFFFBF7F0)
val Copper = Color(0xFFC46B3A)
val Teal = Color(0xFF2F6F6A)
val Mist = Color(0xFF4A5562)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    secondary = Copper,
    onSecondary = Color.White,
    background = Sand,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE7E0D4),
    onSurfaceVariant = Mist,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FB8B3),
    onPrimary = Color(0xFF10201F),
    secondary = Color(0xFFE09A72),
    onSecondary = Color(0xFF2A160C),
    background = Color(0xFF141A22),
    onBackground = Color(0xFFEDE6DA),
    surface = Color(0xFF1C2430),
    onSurface = Color(0xFFEDE6DA),
    surfaceVariant = Color(0xFF2A3340),
    onSurfaceVariant = Color(0xFFC5BDB0),
)

@Composable
fun SuperbookTheme(darkMode: String, content: @Composable () -> Unit) {
    val dark = when (darkMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}

object Papers {
    val all = listOf(
        "sand" to "暖沙",
        "ink" to "墨线",
        "mist" to "青雾",
        "plain" to "素白",
        "night" to "夜纸",
    )

    fun background(id: String, dark: Boolean): Color = when (id) {
        "ink" -> if (dark) Color(0xFF1A222C) else Color(0xFFF7F1E6)
        "mist" -> if (dark) Color(0xFF172426) else Color(0xFFE7F0EE)
        "plain" -> if (dark) Color(0xFF1C2430) else Color(0xFFFFFCF7)
        "night" -> Color(0xFF161C24)
        else -> if (dark) Color(0xFF1B211C) else Color(0xFFFBF7F0)
    }
}
