package app.superbook.notes.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.ui.theme.Papers
import java.io.File

object ShareNote {
    suspend fun share(context: Context, container: AppContainer, noteId: String) {
        val note = runCatching { container.repo.requireOpenNote(noteId) }.getOrNull() ?: return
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
        val blocks = mutableListOf<ShareBlock>()
        blocks += ShareBlock.Text(doc.titleFromFirstLine(), title = true, bold = true)
        ShareLayout.bodyBlocks(doc).forEach { block ->
            when (block) {
                is NoteBlock.Todo -> {
                    val styled = styledPaint(paint, block.bold, block.italic, block.underline, block.strikethrough || block.checked)
                    wrap(styled, (if (block.checked) "☑ " else "☐ ") + block.text, width - 128)
                        .forEach {
                            blocks += ShareBlock.Text(
                                it,
                                title = false,
                                bold = block.bold,
                                italic = block.italic,
                                underline = block.underline,
                                strikethrough = block.strikethrough || block.checked,
                            )
                        }
                }
                is NoteBlock.Bullet -> {
                    val styled = styledPaint(paint, block.bold, block.italic, block.underline, block.strikethrough)
                    wrap(styled, "• " + block.text, width - 128)
                        .forEach {
                            blocks += ShareBlock.Text(
                                it,
                                title = false,
                                bold = block.bold,
                                italic = block.italic,
                                underline = block.underline,
                                strikethrough = block.strikethrough,
                            )
                        }
                }
                is NoteBlock.Paragraph -> {
                    val styled = styledPaint(paint, block.bold || block.heading, block.italic, block.underline, block.strikethrough)
                    block.text.lines().forEach { line ->
                        wrap(styled, line, width - 128).forEach {
                            blocks += ShareBlock.Text(
                                it,
                                title = false,
                                bold = block.bold || block.heading,
                                italic = block.italic,
                                underline = block.underline,
                                strikethrough = block.strikethrough,
                            )
                        }
                    }
                }
                is NoteBlock.Quote -> {
                    val styled = styledPaint(paint, block.bold, italic = true, block.underline, block.strikethrough)
                    block.text.lines().forEach { line ->
                        wrap(styled, line, width - 128).forEach {
                            blocks += ShareBlock.Text(
                                it,
                                title = false,
                                bold = block.bold,
                                italic = true,
                                underline = block.underline,
                                strikethrough = block.strikethrough,
                            )
                        }
                    }
                }
                is NoteBlock.Divider -> blocks += ShareBlock.Rule
                is NoteBlock.Attachment -> {
                    val image = if (block.kind == AttachmentKind.IMAGE || block.kind == AttachmentKind.SIGNATURE) {
                        loadImage(container, noteId, note.notebookUuid, block.attachmentId)
                    } else {
                        null
                    }
                    if (image != null) blocks += ShareBlock.Image(image) else {
                        wrap(paint, block.plainText(), width - 128).forEach { blocks += ShareBlock.Text(it, title = false) }
                    }
                }
                else -> block.plainText().lines().forEach { line ->
                    wrap(paint, line, width - 128).forEach { blocks += ShareBlock.Text(it, title = false) }
                }
            }
        }
        if (settings.useCustomSignature) {
            val signature = loadSignature(container, settings.signaturePath)
            if (signature != null) blocks += ShareBlock.Image(signature) else blocks += ShareBlock.Text("—— 签名", title = false)
        }
        var height = 180
        blocks.forEach { block ->
            height += when (block) {
                is ShareBlock.Text -> if (block.title) 80 else 64
                is ShareBlock.Image -> block.bitmap.height + 32
                ShareBlock.Rule -> 36
            }
        }
        height = height.coerceAtLeast(800)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paper = Papers.background(note.paperId, dark = false)
        canvas.drawColor(android.graphics.Color.rgb((paper.red * 255).toInt(), (paper.green * 255).toInt(), (paper.blue * 255).toInt()))
        var y = 100f
        blocks.forEach { block ->
            when (block) {
                is ShareBlock.Text -> {
                    val drawPaint = if (block.title) {
                        titlePaint
                    } else {
                        styledPaint(paint, block.bold, block.italic, block.underline, block.strikethrough)
                    }
                    canvas.drawText(block.text, 64f, y, drawPaint)
                    y += if (block.title) 80f else 64f
                }
                is ShareBlock.Image -> {
                    canvas.drawBitmap(block.bitmap, 64f, y - 36f, null)
                    y += block.bitmap.height + 32f
                }
                ShareBlock.Rule -> {
                    val line = Paint(paint).apply { strokeWidth = 3f }
                    canvas.drawLine(64f, y - 18f, width - 64f, y - 18f, line)
                    y += 36f
                }
            }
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

    private fun loadSignature(container: AppContainer, signaturePath: String?): Bitmap? {
        val file = listOfNotNull(
            signaturePath?.let { File(it) },
            File(container.files.signatures, "custom.png"),
        ).firstOrNull { it.isFile && it.length() > 0L } ?: return null
        val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val maxWidth = 420
        val maxHeight = 180
        val widthScale = if (decoded.width > maxWidth) maxWidth.toFloat() / decoded.width else 1f
        val heightScale = if (decoded.height * widthScale > maxHeight) maxHeight.toFloat() / decoded.height else widthScale
        val scale = minOf(widthScale, heightScale)
        if (scale >= 0.999f) return decoded
        val width = (decoded.width * scale).toInt().coerceAtLeast(1)
        val height = (decoded.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(decoded, width, height, true)
    }

    private suspend fun loadImage(
        container: AppContainer,
        noteId: String,
        notebookUuid: String?,
        attachmentId: String,
    ): Bitmap? {
        val att = container.repo.attachmentsFor(noteId).firstOrNull { it.uuid == attachmentId }
            ?: container.repo.findAttachment(attachmentId)
            ?: return null
        val key = notebookUuid?.let { container.session.notebookKey(it) }
        val file = runCatching {
            container.files.readableFile(att.relativePath, if (att.encrypted) key else null, att.uuid)
        }.getOrNull() ?: return null
        val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        val maxWidth = 1080 - 128
        val maxHeight = 1600
        val widthScale = if (decoded.width > maxWidth) maxWidth.toFloat() / decoded.width else 1f
        val heightScale = if (decoded.height * widthScale > maxHeight) maxHeight.toFloat() / decoded.height else widthScale
        val scale = minOf(widthScale, heightScale)
        if (scale >= 0.999f) return decoded
        val width = (decoded.width * scale).toInt().coerceAtLeast(1)
        val height = (decoded.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(decoded, width, height, true)
    }

    private fun styledPaint(
        base: Paint,
        bold: Boolean,
        italic: Boolean,
        underline: Boolean,
        strikethrough: Boolean,
    ): Paint = Paint(base).apply {
        typeface = when {
            bold && italic -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            bold -> Typeface.DEFAULT_BOLD
            italic -> Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            else -> Typeface.DEFAULT
        }
        isUnderlineText = underline
        isStrikeThruText = strikethrough
    }

    private fun wrap(paint: Paint, text: String, maxWidth: Int): List<String> {
        if (text.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val count = paint.breakText(text, start, text.length, true, maxWidth.toFloat(), null)
            if (count <= 0) break
            lines += text.substring(start, start + count)
            start += count
        }
        return lines.ifEmpty { listOf(text) }
    }

    private sealed class ShareBlock {
        data class Text(
            val text: String,
            val title: Boolean,
            val bold: Boolean = false,
            val italic: Boolean = false,
            val underline: Boolean = false,
            val strikethrough: Boolean = false,
        ) : ShareBlock()
        data class Image(val bitmap: Bitmap) : ShareBlock()
        data object Rule : ShareBlock()
    }
}
