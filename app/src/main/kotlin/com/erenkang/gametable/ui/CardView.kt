package com.erenkang.gametable.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.erenkang.gametable.core.uno.Card
import com.erenkang.gametable.core.uno.CardColor
import com.erenkang.gametable.core.uno.CardKind
import com.erenkang.gametable.ui.theme.CardBlue
import com.erenkang.gametable.ui.theme.CardGreen
import com.erenkang.gametable.ui.theme.CardRed
import com.erenkang.gametable.ui.theme.CardYellow

fun CardColor.toComposeColor(): Color = when (this) {
    CardColor.RED -> CardRed
    CardColor.YELLOW -> CardYellow
    CardColor.GREEN -> CardGreen
    CardColor.BLUE -> CardBlue
}

private val Ink = Color(0xFF141414)
private val Paper = Color(0xFFF7F4EC)

/**
 * Draws a classic-looking UNO card: a coloured rounded rectangle with a tilted
 * white oval and the value/symbol, entirely in Compose (no image assets).
 */
@Composable
fun UnoCardView(
    card: Card?,
    modifier: Modifier = Modifier,
    faceUp: Boolean = true,
) {
    BoxWithConstraints(modifier) {
        val w = maxWidth
        val unit = w.value // dp value used to scale text
        Canvas(Modifier.fillMaxSize()) {
            val faceColor = when {
                card == null || !faceUp -> Ink
                card.isWild -> Ink
                else -> card.color?.toComposeColor() ?: Ink
            }
            drawCard(faceColor)
            if (card != null && faceUp) {
                drawFace(card)
            } else {
                drawBackLogo()
            }
        }
        if (card != null && faceUp) {
            CornerAndCenterText(card, unit)
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "UNO",
                    style = TextStyle(
                        color = Color(0xFFF2C14E),
                        fontWeight = FontWeight.Black,
                        fontSize = (unit * 0.20f).coerceIn(10f, 26f).sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CornerAndCenterText(card: Card, unit: Float) {
    val label = card.centerLabel()
    if (label != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = TextStyle(
                    color = card.color?.toComposeColor() ?: Ink,
                    fontWeight = FontWeight.Black,
                    fontSize = (unit * 0.42f).coerceIn(14f, 60f).sp,
                ),
            )
        }
    }
    val corner = card.cornerLabel()
    if (corner != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
            Text(
                corner,
                modifier = Modifier,
                style = TextStyle(
                    color = Paper,
                    fontWeight = FontWeight.Black,
                    fontSize = (unit * 0.20f).coerceIn(8f, 24f).sp,
                ),
            )
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            Text(
                corner,
                style = TextStyle(
                    color = Paper,
                    fontWeight = FontWeight.Black,
                    fontSize = (unit * 0.20f).coerceIn(8f, 24f).sp,
                ),
            )
        }
    }
}

private fun DrawScope.drawCard(faceColor: Color) {
    val r = size.minDimension * 0.12f
    val border = size.minDimension * 0.06f
    // white outer border
    drawRoundRectCompat(Paper, Offset.Zero, size, r)
    // coloured face inset
    drawRoundRectCompat(
        faceColor,
        Offset(border, border),
        Size(size.width - border * 2, size.height - border * 2),
        r * 0.8f,
    )
}

private fun DrawScope.drawFace(card: Card) {
    // tilted white oval
    val cx = size.width / 2
    val cy = size.height / 2
    rotate(degrees = -20f, pivot = Offset(cx, cy)) {
        val ovalW = size.width * 0.78f
        val ovalH = size.height * 0.95f
        drawOval(
            color = Paper,
            topLeft = Offset(cx - ovalW / 2, cy - ovalH / 2),
            size = Size(ovalW, ovalH),
        )
    }
    when (card.kind) {
        CardKind.WILD, CardKind.WILD_DRAW_FOUR -> drawWildQuadrants()
        CardKind.SKIP -> drawSkip(card.color!!.toComposeColor())
        CardKind.REVERSE -> drawReverse(card.color!!.toComposeColor())
        else -> {} // number / draw-two labels handled by Text overlay
    }
}

private fun DrawScope.drawWildQuadrants() {
    val cx = size.width / 2
    val cy = size.height / 2
    rotate(degrees = -20f, pivot = Offset(cx, cy)) {
        val ovalW = size.width * 0.62f
        val ovalH = size.height * 0.78f
        val left = cx - ovalW / 2
        val top = cy - ovalH / 2
        // four colour wedges
        val colors = listOf(CardRed, CardYellow, CardGreen, CardBlue)
        val startAngles = listOf(180f, 270f, 90f, 0f)
        colors.forEachIndexed { i, c ->
            drawArc(
                color = c,
                startAngle = startAngles[i],
                sweepAngle = 90f,
                useCenter = true,
                topLeft = Offset(left, top),
                size = Size(ovalW, ovalH),
            )
        }
    }
}

private fun DrawScope.drawSkip(color: Color) {
    val cx = size.width / 2
    val cy = size.height / 2
    val radius = size.minDimension * 0.22f
    val stroke = size.minDimension * 0.07f
    drawCircle(color = color, radius = radius, center = Offset(cx, cy), style = Stroke(stroke))
    val d = radius * 0.72f
    drawLine(
        color = color,
        start = Offset(cx - d, cy - d),
        end = Offset(cx + d, cy + d),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawReverse(color: Color) {
    val cx = size.width / 2
    val cy = size.height / 2
    val len = size.minDimension * 0.30f
    val stroke = size.minDimension * 0.07f
    // top arrow pointing left
    drawLine(color, Offset(cx - len / 2, cy - len * 0.35f), Offset(cx + len / 2, cy - len * 0.35f), stroke, StrokeCap.Round)
    arrowHead(color, Offset(cx - len / 2, cy - len * 0.35f), left = true, stroke)
    // bottom arrow pointing right
    drawLine(color, Offset(cx - len / 2, cy + len * 0.35f), Offset(cx + len / 2, cy + len * 0.35f), stroke, StrokeCap.Round)
    arrowHead(color, Offset(cx + len / 2, cy + len * 0.35f), left = false, stroke)
}

private fun DrawScope.arrowHead(color: Color, tip: Offset, left: Boolean, stroke: Float) {
    val s = size.minDimension * 0.09f
    val dir = if (left) 1f else -1f
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x + dir * s, tip.y - s)
        moveTo(tip.x, tip.y)
        lineTo(tip.x + dir * s, tip.y + s)
    }
    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawBackLogo() {
    val cx = size.width / 2
    val cy = size.height / 2
    rotate(degrees = -20f, pivot = Offset(cx, cy)) {
        val ovalW = size.width * 0.7f
        val ovalH = size.height * 0.88f
        drawOval(
            color = CardRed,
            topLeft = Offset(cx - ovalW / 2, cy - ovalH / 2),
            size = Size(ovalW, ovalH),
        )
    }
}

private fun DrawScope.drawRoundRectCompat(color: Color, topLeft: Offset, sz: Size, radius: Float) {
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = sz,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
    )
}

private fun Card.centerLabel(): String? = when (kind) {
    CardKind.NUMBER -> number?.toString()
    CardKind.DRAW_TWO -> "+2"
    CardKind.WILD_DRAW_FOUR -> "+4"
    else -> null
}

private fun Card.cornerLabel(): String? = when (kind) {
    CardKind.NUMBER -> number?.toString()
    CardKind.DRAW_TWO -> "+2"
    CardKind.WILD_DRAW_FOUR -> "+4"
    CardKind.SKIP -> "S"
    CardKind.REVERSE -> "R"
    CardKind.WILD -> "W"
}
