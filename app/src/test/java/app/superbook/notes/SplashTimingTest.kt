package app.superbook.notes

import app.superbook.notes.ui.splash.SPLASH_MS
import org.junit.Assert.assertEquals
import org.junit.Test

class SplashTimingTest {
    @Test
    fun defaultSplashLastsAboutTwoSeconds() {
        assertEquals(2000L, SPLASH_MS)
    }
}
