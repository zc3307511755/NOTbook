package app.superbook.notes.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.model.NoteBlock
import java.io.File

object ShareNote {
    suspend fun share(context: Context, container: AppContainer, noteId: String) {
        val note = container.repo.getNote(noteId) ?: return
        val doc = container.repo.decodeDocument(note)
        val settings = container.settings.current()
        val width = 1080
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1B2430.toInt()
            textSize = 42f
        }
        val titlePaint = Paint(paint).apply {
            textSize = 56f
            typeface = Typeface.DEFAULT_BOLD
        }
        val lines = mutableListOf<Pair<String, Boolean>>()
        lines += doc.titleFromFirstLine() to true
        doc.blocks.forEach { block ->
            when (block) {
                is NoteBlock.Todo -> lines += ((if (block.checked) "☑ " else "☐ ") + block.text) to false
                is NoteBlock.Bullet -> lines += ("• " + block.text) to false
                else -> block.plainText().lines().forEach { lines += it to false }
            }
        }
        if (settings.useCustomSignature) lines += "—— 签名" to false
        val height = (180 + lines.size * 64).coerceAtLeast(800)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFFFBF7F0.toInt())
        var y = 100f
        lines.forEach { (text, title) ->
            canvas.drawText(text.take(28), 64f, y, if (title) titlePaint else paint)
            y += if (title) 80f else 64f
        }
        canvas.drawText("Superbook", 64f, height - 48f, Paint(paint).apply { textSize = 28f; color = 0xFF2F6F6A.toInt() })
        val file = File(container.files.shareDir, "note-$noteId.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享笔记长图"))
    }
}
