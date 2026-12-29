package com.example.mahjong.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mahjong.game.TileSuit
import com.example.mahjong.game.TileType
import com.example.mahjong.ui.theme.IvoryTileBevel
import com.example.mahjong.ui.theme.IvoryTileFace
import com.example.mahjong.ui.theme.MahjongBlue
import com.example.mahjong.ui.theme.MahjongGreen
import com.example.mahjong.ui.theme.MahjongInk
import com.example.mahjong.ui.theme.MahjongRed
import com.example.mahjong.ui.theme.TileBackGreen
import com.example.mahjong.ui.theme.TileBackRim

@Composable
fun MahjongTileView(
    tile: TileType?,
    width: Dp = 36.dp,
    height: Dp = 50.dp,
    selected: Boolean = false,
    highlighted: Boolean = false,
    showCornerIndex: Boolean = false,
    faceDown: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val liftOffset = if (selected) (-10).dp else 0.dp
    Box(
        modifier = modifier
            .offset(y = liftOffset)
            .size(width, height)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val corner = CornerRadius(w * 0.14f, w * 0.14f)

            // Drop shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(w * 0.05f, h * 0.07f),
                size = Size(w * 0.94f, h * 0.94f),
                cornerRadius = corner
            )

            if (faceDown || tile == null) {
                drawRoundRect(
                    color = TileBackRim,
                    topLeft = Offset(0f, h * 0.04f),
                    size = Size(w * 0.94f, h * 0.93f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = TileBackGreen,
                    topLeft = Offset.Zero,
                    size = Size(w * 0.94f, h * 0.89f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.25f),
                    topLeft = Offset(w * 0.08f, h * 0.07f),
                    size = Size(w * 0.78f, h * 0.75f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    style = Stroke(width = 1.2f)
                )
                return@Canvas
            }

            // 3D bottom bevel
            drawRoundRect(
                color = IvoryTileBevel,
                topLeft = Offset(0f, h * 0.05f),
                size = Size(w * 0.95f, h * 0.93f),
                cornerRadius = corner
            )

            // Ivory face
            drawRoundRect(
                color = IvoryTileFace,
                topLeft = Offset.Zero,
                size = Size(w * 0.95f, h * 0.89f),
                cornerRadius = corner
            )

            // Border or glowing highlight
            if (highlighted) {
                drawRoundRect(
                    color = Color(0xFFFFD54F),
                    topLeft = Offset(-2f, -2f),
                    size = Size(w * 0.95f + 4f, h * 0.89f + 4f),
                    cornerRadius = corner,
                    style = Stroke(width = 3.5f)
                )
            } else if (selected) {
                drawRoundRect(
                    color = Color(0xFF00E5FF),
                    topLeft = Offset(-1.5f, -1.5f),
                    size = Size(w * 0.95f + 3f, h * 0.89f + 3f),
                    cornerRadius = corner,
                    style = Stroke(width = 3f)
                )
            } else {
                drawRoundRect(
                    color = Color(0xFFBDB096),
                    topLeft = Offset.Zero,
                    size = Size(w * 0.95f, h * 0.89f),
                    cornerRadius = corner,
                    style = Stroke(width = 1f)
                )
            }

            // Draw tile artwork inside face area
            val faceW = w * 0.95f
            val faceH = h * 0.89f
            drawTileArtwork(tile, faceW, faceH)

            if (showCornerIndex) {
                drawCornerBadge(tile.shortLabel, faceW, faceH)
            }
        }
    }
}

private fun DrawScope.drawTileArtwork(tile: TileType, w: Float, h: Float) {
    when (tile.suit) {
        TileSuit.WAN -> drawWanTile(tile.rank, w, h)
        TileSuit.DOT -> drawDotTile(tile.rank, w, h)
        TileSuit.BAM -> drawBamTile(tile.rank, w, h)
        TileSuit.WIND -> drawWindTile(tile, w, h)
        TileSuit.DRAGON -> drawDragonTile(tile, w, h)
    }
}

private fun DrawScope.drawWanTile(rank: Int, w: Float, h: Float) {
    val numerals = arrayOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    drawCenteredText(
        text = numerals[rank],
        cx = w / 2f,
        cy = h * 0.34f,
        textSize = h * 0.42f,
        color = MahjongInk,
        bold = true
    )
    drawCenteredText(
        text = "萬",
        cx = w / 2f,
        cy = h * 0.75f,
        textSize = h * 0.40f,
        color = MahjongRed,
        bold = true
    )
}

private fun DrawScope.drawWindTile(tile: TileType, w: Float, h: Float) {
    val ch = when (tile) {
        TileType.WIND_EAST -> "東"
        TileType.WIND_SOUTH -> "南"
        TileType.WIND_WEST -> "西"
        TileType.WIND_NORTH -> "北"
        else -> ""
    }
    drawCenteredText(
        text = ch,
        cx = w / 2f,
        cy = h * 0.54f,
        textSize = h * 0.62f,
        color = MahjongBlue,
        bold = true
    )
}

private fun DrawScope.drawDragonTile(tile: TileType, w: Float, h: Float) {
    when (tile) {
        TileType.DRAGON_RED -> drawCenteredText("中", w / 2f, h * 0.54f, h * 0.64f, MahjongRed, true)
        TileType.DRAGON_GREEN -> drawCenteredText("發", w / 2f, h * 0.54f, h * 0.62f, MahjongGreen, true)
        TileType.DRAGON_WHITE -> {
            drawRoundRect(
                color = MahjongBlue,
                topLeft = Offset(w * 0.16f, h * 0.13f),
                size = Size(w * 0.68f, h * 0.74f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = Stroke(width = w * 0.095f)
            )
        }
        else -> Unit
    }
}

private fun DrawScope.drawDotTile(rank: Int, w: Float, h: Float) {
    val positions: List<Pair<Float, Float>> = when (rank) {
        1 -> listOf(0.5f to 0.5f)
        2 -> listOf(0.5f to 0.3f, 0.5f to 0.7f)
        3 -> listOf(0.28f to 0.25f, 0.5f to 0.5f, 0.72f to 0.75f)
        4 -> listOf(0.32f to 0.3f, 0.68f to 0.3f, 0.32f to 0.7f, 0.68f to 0.7f)
        5 -> listOf(0.28f to 0.26f, 0.72f to 0.26f, 0.5f to 0.5f, 0.28f to 0.74f, 0.72f to 0.74f)
        6 -> listOf(0.32f to 0.24f, 0.68f to 0.24f, 0.32f to 0.5f, 0.68f to 0.5f, 0.32f to 0.76f, 0.68f to 0.76f)
        7 -> listOf(0.26f to 0.22f, 0.5f to 0.3f, 0.74f to 0.38f, 0.32f to 0.6f, 0.68f to 0.6f, 0.32f to 0.8f, 0.68f to 0.8f)
        8 -> listOf(0.32f to 0.2f, 0.68f to 0.2f, 0.32f to 0.4f, 0.68f to 0.4f, 0.32f to 0.6f, 0.68f to 0.6f, 0.32f to 0.8f, 0.68f to 0.8f)
        else -> listOf(
            0.25f to 0.24f, 0.5f to 0.24f, 0.75f to 0.24f,
            0.25f to 0.5f, 0.5f to 0.5f, 0.75f to 0.5f,
            0.25f to 0.76f, 0.5f to 0.76f, 0.75f to 0.76f
        )
    }
    val r = when (rank) {
        1 -> w * 0.32f
        2, 3, 4 -> w * 0.16f
        else -> w * 0.118f
    }
    positions.forEachIndexed { idx, (px, py) ->
        val c = when {
            rank == 1 -> MahjongRed
            idx % 3 == 0 -> MahjongBlue
            idx % 3 == 1 -> MahjongGreen
            else -> MahjongRed
        }
        val center = Offset(w * px, h * py)
        drawCircle(color = c, radius = r, center = center)
        drawCircle(color = IvoryTileFace, radius = r * 0.38f, center = center)
    }
}

private fun DrawScope.drawBamTile(rank: Int, w: Float, h: Float) {
    if (rank == 1) {
        // Stylized 1-bamboo emblem
        drawCircle(color = MahjongGreen, radius = w * 0.27f, center = Offset(w * 0.5f, h * 0.52f))
        drawCircle(color = MahjongRed, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.52f))
        drawLine(
            color = MahjongGreen,
            start = Offset(w * 0.5f, h * 0.14f),
            end = Offset(w * 0.5f, h * 0.88f),
            strokeWidth = w * 0.125f
        )
        return
    }
    val cols = if (rank <= 4) 2 else 3
    val rows = (rank + cols - 1) / cols
    val stickW = w * 0.145f
    val stickH = (h * 0.76f) / rows
    var drawn = 0
    for (row in 0 until rows) {
        for (col in 0 until cols) {
            if (drawn >= rank) break
            val x = w * (0.22f + col * (0.56f / (cols - 1).coerceAtLeast(1)))
            val yTop = h * 0.12f + row * stickH + stickH * 0.10f
            val yBot = yTop + stickH * 0.76f
            val color = if (drawn % 4 == 0 && rank >= 5) MahjongRed else MahjongGreen
            drawLine(
                color = color,
                start = Offset(x, yTop),
                end = Offset(x, yBot),
                strokeWidth = stickW
            )
            drawn++
        }
    }
}

private fun DrawScope.drawCenteredText(
    text: String,
    cx: Float,
    cy: Float,
    textSize: Float,
    color: Color,
    bold: Boolean
) {
    val paint = Paint().apply {
        isAntiAlias = true
        this.textSize = textSize
        this.color = color.toArgb()
        textAlign = Paint.Align.CENTER
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    val fontMetrics = paint.fontMetrics
    val baseline = cy - (fontMetrics.ascent + fontMetrics.descent) / 2f
    drawContext.canvas.nativeCanvas.drawText(text, cx, baseline, paint)
}

private fun DrawScope.drawCornerBadge(label: String, w: Float, h: Float) {
    val paint = Paint().apply {
        isAntiAlias = true
        textSize = h * 0.18f
        color = Color(0xFF444444).toArgb()
        textAlign = Paint.Align.LEFT
        typeface = Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(label, w * 0.08f, h * 0.2f, paint)
}
