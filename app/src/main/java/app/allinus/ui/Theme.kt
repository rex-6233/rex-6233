package app.allinus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = lightColorScheme(
    primary = Color(0xFF1B4D3E),
    onPrimary = Color.White,
    secondary = Color(0xFFC4A46A),
    background = Color(0xFFF7F4EE),
    surface = Color(0xFFFFFCF7),
)

@Composable
fun AllInUsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
}
