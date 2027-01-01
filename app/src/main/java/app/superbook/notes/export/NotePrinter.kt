package app.superbook.notes.export

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import app.superbook.notes.AppContainer
import app.superbook.notes.domain.NotePrintPlan
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object NotePrinter {
    fun printingAvailable(context: Context): Boolean =
        context.getSystemService(Context.PRINT_SERVICE) is PrintManager

    suspend fun printNote(context: Context, container: AppContainer, noteId: String) {
        NotePrintPlan.unavailableMessage(printingAvailable(context))?.let { error(it) }
        val note = container.repo.requireOpenNote(noteId)
        if (container.repo.isNoteLocked(note)) error(NotePrintPlan.LOCKED)
        val title = container.repo.displayTitle(note).ifBlank { "Superbook" }
        val tmp = File(container.files.exportDir, "print-$noteId.pdf")
        PdfExporter.writeNotes(container, listOf(noteId), tmp)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error(NotePrintPlan.UNAVAILABLE)
        val jobName = "Superbook · $title"
        printManager.print(jobName, PdfFilePrintAdapter(tmp, jobName), PrintAttributes.Builder().build())
    }
}

private class PdfFilePrintAdapter(
    private val pdf: File,
    private val jobName: String,
) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onLayoutCancelled()
            return
        }
        if (!pdf.isFile || pdf.length() <= 0L) {
            callback?.onLayoutFailed(NotePrintPlan.FAILED)
            return
        }
        val info = PrintDocumentInfo.Builder(jobName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
            .build()
        callback?.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onWriteCancelled()
            return
        }
        if (destination == null) {
            callback?.onWriteFailed(NotePrintPlan.FAILED)
            return
        }
        try {
            FileInputStream(pdf).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    input.copyTo(output)
                }
            }
            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (t: Throwable) {
            callback?.onWriteFailed(t.message ?: NotePrintPlan.FAILED)
        }
    }
}
