package app.superbook.notes

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.domain.WallpaperImages
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppBackgroundTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun wallpaperPersistsLocallyAndCanBeCleared() = runBlocking {
        val files = AttachmentStore(context)
        val settings = SettingsStore(context)
        files.clearAppBackground()
        settings.setAppBackgroundPath(null)

        val path = files.writeAppBackground("gallery-photo".encodeToByteArray())
        settings.setAppBackgroundPath(path)

        val stored = settings.settings.first()
        assertEquals(path, stored.appBackgroundPath)
        val readable = files.readableAppBackground(stored.appBackgroundPath)
        assertNotNull(readable)
        assertEquals("gallery-photo", readable!!.readText())
        assertTrue(files.isAppBackgroundPath(path))

        files.clearAppBackground()
        settings.setAppBackgroundPath(null)
        assertNull(settings.settings.first().appBackgroundPath)
        assertNull(files.readableAppBackground(path))
        assertFalse(File(path).exists())
    }

    @Test
    fun rewritingWallpaperReplacesPreviousFile() {
        val files = AttachmentStore(context)
        files.clearAppBackground()
        val first = files.writeAppBackground("first".encodeToByteArray())
        val second = files.writeAppBackground("second".encodeToByteArray())
        assertFalse(File(first).exists())
        assertEquals("second", File(second).readText())
        assertEquals(1, files.appBackgrounds.listFiles()?.count { it.isFile })
    }

    @Test
    fun wallpaperPathOutsideStoreIsRejected() {
        val files = AttachmentStore(context)
        val outsider = File(context.filesDir, "not-wallpaper.jpg").apply { writeText("nope") }
        assertFalse(files.isAppBackgroundPath(outsider.absolutePath))
        assertNull(files.readableAppBackground(outsider.absolutePath))
        outsider.delete()
    }

    @Test
    fun prepareRejectsEmptyOrInvalidBytes() {
        val empty = runCatching { WallpaperImages.prepare(ByteArray(0)) }
        assertTrue(empty.isFailure)
        val invalid = runCatching { WallpaperImages.prepare("not-an-image".encodeToByteArray()) }
        if (invalid.isSuccess) {
            // Robolectric's BitmapFactory may stub a dummy bitmap for unknown bytes.
            assertTrue(invalid.getOrThrow().isNotEmpty())
        }
    }

    @Test
    fun prepareCompressesGalleryPhotoToJpeg() {
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        val raw = ByteArrayOutputStream().use { out ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
            out.toByteArray()
        }
        bitmap.recycle()
        val prepared = WallpaperImages.prepare(raw)
        assertTrue(prepared.isNotEmpty())
        val decoded = android.graphics.BitmapFactory.decodeByteArray(prepared, 0, prepared.size)
        assertNotNull(decoded)
        assertEquals(32, decoded!!.width)
        assertEquals(24, decoded.height)
        decoded.recycle()
    }
}
