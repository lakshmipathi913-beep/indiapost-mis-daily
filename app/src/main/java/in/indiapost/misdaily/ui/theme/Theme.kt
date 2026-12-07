package `in`.indiapost.misdaily.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IndiaPostRed = Color(0xFFB02A26)
val IndiaPostDarkRed = Color(0xFF7A1010)
val IndiaPostGold = Color(0xFFF5B301)
val IndiaPostCream = Color(0xFFFFF8EE)
val SlateSurface = Color(0xFFF8FAFC)

private val LightColors = lightColorScheme(
    primary = IndiaPostRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD6),
    onPrimaryContainer = Color(0xFF410002),
    secondary = IndiaPostGold,
    onSecondary = Color(0xFF231900),
    secondaryContainer = Color(0xFFFFEEB8),
    onSecondaryContainer = Color(0xFF261A00),
    background = SlateSurface,
    surface = Color.White
)

@Composable
fun IndiaPostTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
