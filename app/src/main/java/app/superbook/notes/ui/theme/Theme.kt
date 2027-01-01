package app.superbook.notes.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF000000)
val WarmBackground = Color(0xFFF2F2F7)
val SystemGroupedBackground = WarmBackground
val SystemBackground = Color(0xFFFFFFFF)
val AccentBlue = Ink
val SecondaryLabel = Color(0xFF8E8E93)
val Separator = Color(0xFFC6C6C8)
val FrostedFill = Color(0xF2FFFFFF)

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    secondary = Color(0xFF3A3A3C),
    onSecondary = Color.White,
    background = SystemGroupedBackground,
    onBackground = Ink,
    surface = SystemBackground,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = SecondaryLabel,
    outline = Separator,
    outlineVariant = Color(0xFFE5E5EA),
    primaryContainer = Color(0xFFE5E5EA),
    onPrimaryContainer = Ink,
    secondaryContainer = Color(0xFFE5E5EA),
    onSecondaryContainer = Ink,
    tertiaryContainer = Color(0xFFE5E5EA),
    onTertiaryContainer = Ink,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    secondary = Color(0xFFD1D1D6),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFAEAEB2),
    outline = Color(0xFF38383A),
    outlineVariant = Color(0xFF2C2C2E),
    primaryContainer = Color(0xFF2C2C2E),
    onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color.White,
    tertiaryContainer = Color(0xFF2C2C2E),
    onTertiaryContainer = Color.White,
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
        typography = SuperbookTypography,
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
        "rose" to "浅玫瑰",
        "sky" to "晴空",
        "leaf" to "竹青",
    )

    fun background(id: String, dark: Boolean): Color = when (id) {
        "ink" -> if (dark) Color(0xFF1A1A1C) else Color(0xFFF7F7F5)
        "mist" -> if (dark) Color(0xFF141A1C) else Color(0xFFEEF4F3)
        "plain" -> if (dark) Color(0xFF1C1C1E) else Color(0xFFFFFEFE)
        "night" -> Color(0xFF121214)
        "rose" -> if (dark) Color(0xFF1C1416) else Color(0xFFFBF1F2)
        "sky" -> if (dark) Color(0xFF12161C) else Color(0xFFEFF5FB)
        "leaf" -> if (dark) Color(0xFF121814) else Color(0xFFF1F7F1)
        else -> if (dark) Color(0xFF1A1814) else Color(0xFFFAF8F4)
    }
}
