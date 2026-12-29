package app.superbook.notes.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

object WallpaperImages {
    const val MAX_SIDE = 2048
    const val JPEG_QUALITY = 88

    fun prepare(bytes: ByteArray): ByteArray {
        require(bytes.isNotEmpty()) { "无法读取图片" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法读取图片" }
        var sample = 1
        while (bounds.outWidth / sample > MAX_SIDE || bounds.outHeight / sample > MAX_SIDE) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: error("无法读取图片")
        require(decoded.width > 0 && decoded.height > 0) { "无法读取图片" }
        val scaled = scaleDown(decoded)
        return try {
            val out = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) { "无法保存背景图" }
            out.toByteArray().also { require(it.isNotEmpty()) { "无法保存背景图" } }
        } finally {
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
        }
    }

    private fun scaleDown(source: Bitmap): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= MAX_SIDE) return source
        val scale = MAX_SIDE.toFloat() / longest.toFloat()
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, width, height, true)
    }
}
