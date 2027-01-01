package app.superbook.notes.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.superbook.notes.R

@Composable
fun SuperbookMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    ink: Color = Color.Black,
    onInk: Color = Color.White,
) {
    Image(
        painter = painterResource(R.drawable.superbook_mark),
        contentDescription = null,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
        colorFilter = if (ink == Color.Black) null else ColorFilter.tint(ink),
    )
}

@Composable
fun IconTimeline(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.08f
        drawCircle(tint, s * 0.34f, center = Offset(s * 0.52f, s * 0.54f), style = Stroke(width = stroke))
        drawLine(tint, Offset(s * 0.52f, s * 0.54f), Offset(s * 0.52f, s * 0.36f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.52f, s * 0.54f), Offset(s * 0.66f, s * 0.60f), strokeWidth = stroke, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(s * 0.22f, s * 0.30f)
            cubicTo(s * 0.18f, s * 0.46f, s * 0.22f, s * 0.62f, s * 0.34f, s * 0.70f)
        }
        drawPath(arrow, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawLine(tint, Offset(s * 0.16f, s * 0.28f), Offset(s * 0.30f, s * 0.22f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.16f, s * 0.28f), Offset(s * 0.28f, s * 0.38f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
fun IconBack(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(22.dp)) {
        val s = size.minDimension
        val stroke = s * 0.10f
        drawLine(tint, Offset(s * 0.62f, s * 0.22f), Offset(s * 0.32f, s * 0.50f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.32f, s * 0.50f), Offset(s * 0.62f, s * 0.78f), strokeWidth = stroke, cap = StrokeCap.Round)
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
        drawRoundRect(
            tint,
            topLeft = Offset(s * 0.16f, s * 0.22f),
            size = Size(s * 0.68f, s * 0.62f),
            cornerRadius = CornerRadius(s * 0.08f),
            style = Stroke(width = stroke),
        )
        drawLine(tint, Offset(s * 0.16f, s * 0.40f), Offset(s * 0.84f, s * 0.40f), strokeWidth = stroke)
        drawLine(tint, Offset(s * 0.34f, s * 0.14f), Offset(s * 0.34f, s * 0.30f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.66f, s * 0.14f), Offset(s * 0.66f, s * 0.30f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawCircle(tint, s * 0.05f, center = Offset(s * 0.38f, s * 0.56f))
        drawCircle(tint, s * 0.05f, center = Offset(s * 0.54f, s * 0.56f))
        drawCircle(tint, s * 0.05f, center = Offset(s * 0.70f, s * 0.56f))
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
        val cx = s * 0.5f
        val cy = s * 0.5f
        drawCircle(tint, s * 0.16f, center = Offset(cx, cy), style = Stroke(width = stroke))
        repeat(8) { i ->
            val angle = Math.toRadians((i * 45).toDouble())
            val inner = s * 0.26f
            val outer = s * 0.42f
            drawLine(
                tint,
                Offset(cx + (kotlin.math.cos(angle) * inner).toFloat(), cy + (kotlin.math.sin(angle) * inner).toFloat()),
                Offset(cx + (kotlin.math.cos(angle) * outer).toFloat(), cy + (kotlin.math.sin(angle) * outer).toFloat()),
                strokeWidth = stroke * 1.4f,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun IconRecent(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val stroke = s * 0.08f
        drawCircle(tint, s * 0.32f, center = Offset(s * 0.50f, s * 0.52f), style = Stroke(width = stroke))
        drawLine(tint, Offset(s * 0.50f, s * 0.52f), Offset(s * 0.50f, s * 0.34f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.50f, s * 0.52f), Offset(s * 0.64f, s * 0.52f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.22f, s * 0.22f), Offset(s * 0.34f, s * 0.22f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(s * 0.22f, s * 0.22f), Offset(s * 0.22f, s * 0.34f), strokeWidth = stroke, cap = StrokeCap.Round)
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