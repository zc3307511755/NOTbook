package app.superbook.notes

import app.superbook.notes.domain.CropHandle
import app.superbook.notes.domain.CropMath
import app.superbook.notes.domain.CropRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMathTest {
    @Test
    fun freeFormResizeIsNotForcedSquare() {
        val start = CropRect(0.1f, 0.1f, 0.9f, 0.9f)
        val resized = CropMath.resize(start, CropHandle.RIGHT, 0.55f, 0.5f)
        assertEquals(0.55f, resized.right, 0.001f)
        assertEquals(0.1f, resized.top, 0.001f)
        assertEquals(0.9f, resized.bottom, 0.001f)
        assertTrue(resized.width() != resized.height())
    }

    @Test
    fun mapsNormalizedRectToPixels() {
        val px = CropMath.toPixels(CropRect(0.25f, 0.1f, 0.75f, 0.6f), 200, 100)
        assertEquals(50, px[0])
        assertEquals(10, px[1])
        assertEquals(100, px[2])
        assertEquals(50, px[3])
    }
}
