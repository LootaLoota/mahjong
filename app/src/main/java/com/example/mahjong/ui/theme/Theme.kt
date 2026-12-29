package com.example.mahjong.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val FeltGreenCenter = Color(0xFF1F6B43)
val FeltGreenEdge = Color(0xFF103B24)
val IvoryTileFace = Color(0xFFFFFBF0)
val IvoryTileBevel = Color(0xFFD6C9AE)
val TileBackGreen = Color(0xFF1B7A4B)
val TileBackRim = Color(0xFF0E4D2D)

val MahjongRed = Color(0xFFC62828)
val MahjongGreen = Color(0xFF1B7A3E)
val MahjongBlue = Color(0xFF1565C0)
val MahjongInk = Color(0xFF1C1C1C)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6E43),
    onPrimary = Color.White,
    secondary = Color(0xFFD4A017),
    onSecondary = Color(0xFF1C1C1C),
    background = Color(0xFF103B24),
    onBackground = Color.White,
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF1C1C1C),
    surfaceVariant = Color(0xFFE7EFEA),
    onSurfaceVariant = Color(0xFF2B4235)
)

@Composable
fun MahjongTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content
    )
}
