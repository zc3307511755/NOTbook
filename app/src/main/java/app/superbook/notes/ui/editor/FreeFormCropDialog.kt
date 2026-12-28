package app.superbook.notes.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.superbook.notes.domain.CropHandle
import app.superbook.notes.domain.CropMath
import app.superbook.notes.domain.CropRect
import kotlin.math.abs
import kotlin.math.min

@Composable
fun FreeFormCropDialog(
    bytes: ByteArray,
    onDismiss: () -> Unit,
    onCropped: (Bitmap) -> Unit,
    onUseOriginal: () -> Unit,
) {
    val src = remember(bytes) { decodeBitmap(bytes) }
    var crop by remember { mutableStateOf(CropMath.defaultRect()) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var active by remember { mutableStateOf(CropHandle.MOVE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("裁剪图片") },
        text = {
            Column {
                Text("拖动边框或四角自由选择区域。")
                if (src != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .padding(top = 8.dp)
                            .background(Color.Black)
                            .onSizeChanged { boxSize = it }
                            .pointerInput(src, boxSize) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        active = hitHandle(crop, offset, boxSize, src.width, src.height)
                                    },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        val mapped = viewToImageNorm(change.position, boxSize, src.width, src.height)
                                        crop = if (active == CropHandle.MOVE) {
                                            val prev = viewToImageNorm(change.position - drag, boxSize, src.width, src.height)
                                            CropMath.move(crop, mapped.first - prev.first, mapped.second - prev.second)
                                        } else {
                                            CropMath.resize(crop, active, mapped.first, mapped.second)
                                        }
                                    },
                                )
                            },
                    ) {
                        Image(
                            bitmap = src.asImageBitmap(),
                            contentDescription = "待裁剪图片",
                            modifier = Modifier.fillMaxWidth().height(280.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Canvas(Modifier.fillMaxWidth().height(280.dp)) {
                            val fitted = fittedImageRect(size, src.width, src.height)
                            val left = fitted.left + crop.left * fitted.width
                            val top = fitted.top + crop.top * fitted.height
                            val right = fitted.left + crop.right * fitted.width
                            val bottom = fitted.top + crop.bottom * fitted.height
                            drawRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset.Zero, size = Size(size.width, top))
                            drawRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset(0f, bottom), size = Size(size.width, size.height - bottom))
                            drawRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset(0f, top), size = Size(left, bottom - top))
                            drawRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset(right, top), size = Size(size.width - right, bottom - top))
                            drawRect(
                                Color.White,
                                topLeft = Offset(left, top),
                                size = Size(right - left, bottom - top),
                                style = Stroke(width = 3f),
                            )
                            val handles = listOf(
                                Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom),
                                Offset((left + right) / 2, top), Offset((left + right) / 2, bottom),
                                Offset(left, (top + bottom) / 2), Offset(right, (top + bottom) / 2),
                            )
                            handles.forEach { drawCircle(Color.White, radius = 10f, center = it) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (src == null) {
                    onUseOriginal()
                } else {
                    val px = CropMath.toPixels(crop, src.width, src.height)
                    onCropped(Bitmap.createBitmap(src, px[0], px[1], px[2], px[3]))
                }
            }) { Text("裁剪") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onUseOriginal) { Text("原图") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private fun fittedImageRect(view: Size, imageW: Int, imageH: Int): Rect {
    val scale = min(view.width / imageW, view.height / imageH)
    val w = imageW * scale
    val h = imageH * scale
    val left = (view.width - w) / 2f
    val top = (view.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

private fun viewToImageNorm(offset: Offset, box: IntSize, imageW: Int, imageH: Int): Pair<Float, Float> {
    val fitted = fittedImageRect(Size(box.width.toFloat(), box.height.toFloat()), imageW, imageH)
    val x = ((offset.x - fitted.left) / fitted.width).coerceIn(0f, 1f)
    val y = ((offset.y - fitted.top) / fitted.height).coerceIn(0f, 1f)
    return x to y
}

private fun hitHandle(crop: CropRect, offset: Offset, box: IntSize, imageW: Int, imageH: Int): CropHandle {
    val fitted = fittedImageRect(Size(box.width.toFloat(), box.height.toFloat()), imageW, imageH)
    val left = fitted.left + crop.left * fitted.width
    val top = fitted.top + crop.top * fitted.height
    val right = fitted.left + crop.right * fitted.width
    val bottom = fitted.top + crop.bottom * fitted.height
    val points = listOf(
        CropHandle.TOP_LEFT to Offset(left, top),
        CropHandle.TOP_RIGHT to Offset(right, top),
        CropHandle.BOTTOM_LEFT to Offset(left, bottom),
        CropHandle.BOTTOM_RIGHT to Offset(right, bottom),
        CropHandle.TOP to Offset((left + right) / 2, top),
        CropHandle.BOTTOM to Offset((left + right) / 2, bottom),
        CropHandle.LEFT to Offset(left, (top + bottom) / 2),
        CropHandle.RIGHT to Offset(right, (top + bottom) / 2),
    )
    val hit = points.minByOrNull { abs(it.second.x - offset.x) + abs(it.second.y - offset.y) }
    return if (hit != null && abs(hit.second.x - offset.x) < 36f && abs(hit.second.y - offset.y) < 36f) {
        hit.first
    } else {
        CropHandle.MOVE
    }
}
