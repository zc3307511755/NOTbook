package app.superbook.notes.domain

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun normalized(): CropRect {
        val l = minOf(left, right).coerceIn(0f, 1f)
        val t = minOf(top, bottom).coerceIn(0f, 1f)
        val r = maxOf(left, right).coerceIn(0f, 1f)
        val b = maxOf(top, bottom).coerceIn(0f, 1f)
        return CropRect(l, t, r, b)
    }

    fun width(): Float = (right - left).coerceAtLeast(0f)
    fun height(): Float = (bottom - top).coerceAtLeast(0f)
}

object CropMath {
    fun defaultRect(): CropRect = CropRect(0.08f, 0.08f, 0.92f, 0.92f)

    fun move(rect: CropRect, dx: Float, dy: Float): CropRect {
        val w = rect.width()
        val h = rect.height()
        val left = (rect.left + dx).coerceIn(0f, 1f - w)
        val top = (rect.top + dy).coerceIn(0f, 1f - h)
        return CropRect(left, top, left + w, top + h)
    }

    fun resize(rect: CropRect, handle: CropHandle, x: Float, y: Float, minSize: Float = 0.08f): CropRect {
        var left = rect.left
        var top = rect.top
        var right = rect.right
        var bottom = rect.bottom
        val nx = x.coerceIn(0f, 1f)
        val ny = y.coerceIn(0f, 1f)
        when (handle) {
            CropHandle.LEFT -> left = nx.coerceAtMost(right - minSize)
            CropHandle.RIGHT -> right = nx.coerceAtLeast(left + minSize)
            CropHandle.TOP -> top = ny.coerceAtMost(bottom - minSize)
            CropHandle.BOTTOM -> bottom = ny.coerceAtLeast(top + minSize)
            CropHandle.TOP_LEFT -> {
                left = nx.coerceAtMost(right - minSize)
                top = ny.coerceAtMost(bottom - minSize)
            }
            CropHandle.TOP_RIGHT -> {
                right = nx.coerceAtLeast(left + minSize)
                top = ny.coerceAtMost(bottom - minSize)
            }
            CropHandle.BOTTOM_LEFT -> {
                left = nx.coerceAtMost(right - minSize)
                bottom = ny.coerceAtLeast(top + minSize)
            }
            CropHandle.BOTTOM_RIGHT -> {
                right = nx.coerceAtLeast(left + minSize)
                bottom = ny.coerceAtLeast(top + minSize)
            }
            CropHandle.MOVE -> Unit
        }
        return CropRect(left, top, right, bottom).normalized()
    }

    fun toPixels(rect: CropRect, imageWidth: Int, imageHeight: Int): IntArray {
        val n = rect.normalized()
        val left = (n.left * imageWidth).toInt().coerceIn(0, imageWidth - 1)
        val top = (n.top * imageHeight).toInt().coerceIn(0, imageHeight - 1)
        val right = (n.right * imageWidth).toInt().coerceIn(left + 1, imageWidth)
        val bottom = (n.bottom * imageHeight).toInt().coerceIn(top + 1, imageHeight)
        return intArrayOf(left, top, right - left, bottom - top)
    }
}

enum class CropHandle { MOVE, LEFT, RIGHT, TOP, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }
