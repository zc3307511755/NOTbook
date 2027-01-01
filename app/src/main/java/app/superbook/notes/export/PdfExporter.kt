package app.superbook.notes.export

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.PdfExportDecision
import app.superbook.notes.domain.PdfExportKind
import app.superbook.notes.domain.PdfExportPlan
import app.superbook.notes.domain.model.NoteDocument
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfExporter {
    suspend fun previewText(container: AppContainer, noteIds: List<String>): String {
        val lines = mutableListOf<String>()
        lines += PdfExportDecision.PRIVACY_NOTICE
        lines += PdfExportDecision.CONFIRM_HINT
        noteIds.forEach { id ->
            val note = container.repo.getNote(id) ?: return@forEach
            val doc = runCatching { container.repo.decodeDocument(note) }.getOrDefault(NoteDocument.empty())
            val plan = PdfExportPlan.forDocument(doc)
            lines += ""
            lines += container.repo.displayTitle(note)
            plan.items.drop(1).take(12).forEach { item ->
                lines += when (item.kind) {
                    PdfExportKind.TODO -> (if (item.checked) "☑ " else "☐ ") + item.text
                    PdfExportKind.LIST -> "• " + item.text
                    PdfExportKind.DIVIDER -> "────────"
                    else -> item.text
                }
            }
        }
        return lines.joinToString("\n")
    }

    suspend fun writeNotes(container: AppContainer, noteIds: List<String>, dest: File): File {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1B2430.toInt()
            textSize = 12f
        }
        val heading = Paint(body).apply {
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
        }
        val footer = Paint(body).apply { textSize = 9f; color = 0xFF5C6B7A.toInt() }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin + 12f

        fun newPage() {
            canvas.drawText("Superbook  ·  ${dateFmt.format(Date())}  ·  $pageNumber", margin, pageHeight - 24f, footer)
            pdf.finishPage(page)
            pageNumber += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = margin + 12f
        }

        fun ensure(space: Float) {
            if (y + space > pageHeight - 48f) newPage()
        }

        fun drawWrapped(text: String, paint: Paint, extra: Float = 16f) {
            val maxWidth = pageWidth - margin * 2
            var start = 0
            val content = text.ifBlank { " " }
            while (start < content.length) {
                ensure(extra + 4f)
                val count = paint.breakText(content, start, content.length, true, maxWidth, null).coerceAtLeast(1)
                canvas.drawText(content.substring(start, start + count), margin, y, paint)
                y += extra
                start += count
            }
        }

        canvas.drawText(PdfExportDecision.PRIVACY_NOTICE, margin, y, footer)
        y += 22f

        noteIds.forEachIndexed { index, id ->
            val note = container.repo.requireOpenNote(id)
            val doc = container.repo.decodeDocument(note)
            val plan = PdfExportPlan.forDocument(doc)
            if (index > 0) y += 12f
            plan.items.forEach { item ->
                when (item.kind) {
                    PdfExportKind.TEXT -> {
                        val paint = styledPaint(if (item.heading) heading else body, item)
                        drawWrapped(item.text, paint, if (item.heading) 22f else 16f)
                    }
                    PdfExportKind.TODO -> drawWrapped(
                        (if (item.checked) "☑ " else "☐ ") + item.text,
                        styledPaint(body, item, extraStrike = item.checked),
                    )
                    PdfExportKind.LIST -> drawWrapped("• " + item.text, styledPaint(body, item))
                    PdfExportKind.ATTACHMENT_LIST -> drawWrapped(item.text, body)
                    PdfExportKind.DIVIDER -> {
                        ensure(18f)
                        canvas.drawLine(margin, y, pageWidth - margin, y, body)
                        y += 18f
                    }
                    PdfExportKind.IMAGE, PdfExportKind.SIGNATURE -> {
                        val bitmap = loadBitmap(container, note.uuid, note.notebookUuid, item.attachmentId)
                        if (bitmap == null) {
                            drawWrapped(item.text, body)
                        } else {
                            val maxW = (pageWidth - margin * 2).toInt()
                            val scale = minOf(1f, maxW.toFloat() / bitmap.width, 280f / bitmap.height)
                            val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
                            val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
                            ensure(h + 12f)
                            val scaled = if (scale >= 0.999f) bitmap else Bitmap.createScaledBitmap(bitmap, w, h, true)
                            canvas.drawBitmap(scaled, margin, y, null)
                            y += h + 12f
                        }
                    }
                }
            }
        }
        canvas.drawText("Superbook  ·  ${dateFmt.format(Date())}  ·  $pageNumber", margin, pageHeight - 24f, footer)
        pdf.finishPage(page)
        dest.parentFile?.mkdirs()
        dest.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return dest
    }

    private fun styledPaint(
        base: Paint,
        item: app.superbook.notes.domain.PdfExportItem,
        extraStrike: Boolean = false,
    ): Paint = Paint(base).apply {
        typeface = when {
            item.bold && item.italic -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
            item.bold -> Typeface.DEFAULT_BOLD
            item.italic -> Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            else -> Typeface.DEFAULT
        }
        isUnderlineText = item.underline
        isStrikeThruText = item.strikethrough || extraStrike
    }

    private suspend fun loadBitmap(
        container: AppContainer,
        noteId: String,
        notebookUuid: String?,
        attachmentId: String?,
    ): Bitmap? {
        if (attachmentId.isNullOrBlank()) return null
        val att = container.repo.attachmentsFor(noteId).firstOrNull { it.uuid == attachmentId }
            ?: container.repo.findAttachment(attachmentId)
            ?: return null
        val key = notebookUuid?.let { container.session.notebookKey(it) }
        val file = runCatching {
            container.files.readableFile(att.relativePath, if (att.encrypted) key else null, att.uuid)
        }.getOrNull() ?: return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }
}
