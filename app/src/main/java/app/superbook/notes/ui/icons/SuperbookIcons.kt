package app.superbook.notes.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun SuperbookMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    ink: Color = Color.Black,
    onInk: Color = Color.White,
) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.18f
        val bookW = w - pad * 2
        val bookH = h - pad * 2
        val left = pad
        val top = pad
        drawRoundRect(
            color = ink,
            topLeft = Offset(left, top),
            size = Size(bookW, bookH),
            cornerRadius = CornerRadius(bookW * 0.12f, bookH * 0.12f),
        )
        val spineW = bookW * 0.22f
        drawRoundRect(
            color = onInk.copy(alpha = 0.12f),
            topLeft = Offset(left, top),
            size = Size(spineW, bookH),
            cornerRadius = CornerRadius(bookW * 0.12f, bookH * 0.12f),
        )
        val lineX = left + spineW + bookW * 0.12f
        val lineW = bookW * 0.52f
        val stroke = bookH * 0.045f
        repeat(3) { i ->
            val y = top + bookH * (0.35f + i * 0.15f)
            drawLine(onInk, Offset(lineX, y), Offset(lineX + lineW * (1f - i * 0.12f), y), strokeWidth = stroke)
        }
        val sPath = Path().apply {
            moveTo(left + bookW * 0.38f, top + bookH * 0.52f)
            cubicTo(
                left + bookW * 0.72f, top + bookH * 0.38f,
                left + bookW * 0.78f, top + bookH * 0.72f,
                left + bookW * 0.48f, top + bookH * 0.78f,
            )
        }
        drawPath(sPath, onInk, style = Stroke(width = stroke * 1.4f, cap = StrokeCap.Round))
    }
}

@Composable
fun IconTimeline(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.09f
        drawLine(tint, Offset(s * 0.22f, s * 0.28f), Offset(s * 0.78f, s * 0.28f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.22f, s * 0.5f), Offset(s * 0.62f, s * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.22f, s * 0.72f), Offset(s * 0.7f, s * 0.72f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawCircle(tint, s * 0.055f, Offset(s * 0.16f, s * 0.28f))
        drawCircle(tint, s * 0.055f, Offset(s * 0.16f, s * 0.5f))
        drawCircle(tint, s * 0.055f, Offset(s * 0.16f, s * 0.72f))
    }
}

@Composable
fun IconNotebook(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val pad = s * 0.18f
        drawRoundRect(
            tint,
            topLeft = Offset(pad, pad * 0.8f),
            size = Size(s - pad * 2, s - pad * 1.4f),
            cornerRadius = CornerRadius(s * 0.08f),
            style = Stroke(width = s * 0.08f),
        )
        drawLine(tint, Offset(pad + s * 0.22f, pad), Offset(pad + s * 0.22f, s - pad * 0.6f), strokeWidth = s * 0.07f)
    }
}

@Composable
fun IconCountdown(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.08f
        drawCircle(tint, s * 0.46f, center = Offset(s * 0.5f, s * 0.52f), style = Stroke(width = stroke))
        drawLine(tint, Offset(s * 0.5f, s * 0.52f), Offset(s * 0.5f, s * 0.32f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.5f, s * 0.52f), Offset(s * 0.64f, s * 0.58f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun IconSearch(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.09f
        drawCircle(tint, s * 0.28f, center = Offset(s * 0.42f, s * 0.42f), style = Stroke(width = stroke))
        drawLine(tint, Offset(s * 0.62f, s * 0.62f), Offset(s * 0.78f, s * 0.78f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun IconSettings(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.08f
        drawCircle(tint, s * 0.22f, center = Offset(s * 0.5f, s * 0.5f), style = Stroke(width = stroke))
        repeat(6) { i ->
            val angle = Math.toRadians((i * 60).toDouble())
            val cx = s * 0.5f + (kotlin.math.cos(angle) * s * 0.32f).toFloat()
            val cy = s * 0.5f + (kotlin.math.sin(angle) * s * 0.32f).toFloat()
            drawCircle(tint, s * 0.06f, center = Offset(cx, cy))
        }
    }
}

@Composable
fun IconCompose(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.1f
        drawLine(tint, Offset(s * 0.5f, s * 0.22f), Offset(s * 0.5f, s * 0.78f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.22f, s * 0.5f), Offset(s * 0.78f, s * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}