package app.superbook.notes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

val LocalAppWallpaper = compositionLocalOf<File?> { null }

@Composable
fun appScreenBackground(): Color {
    return if (LocalAppWallpaper.current != null) Color.Transparent else MaterialTheme.colorScheme.background
}

@Composable
fun AppWallpaperLayer(photo: File?, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val dark = background.luminance() < 0.5f
    val context = LocalContext.current
    Box(modifier.fillMaxSize().background(background)) {
        if (photo != null && photo.exists()) {
            val stamp = photo.lastModified()
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(photo)
                    .memoryCacheKey("${photo.absolutePath}-$stamp")
                    .diskCacheKey("${photo.absolutePath}-$stamp")
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(background.copy(alpha = if (dark) 0.80f else 0.76f)),
            )
        }
    }
}
