package app.superbook.notes.export

import app.superbook.notes.AppContainer
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.AllNotesMarkdownImport
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.MarkdownCodec
import app.superbook.notes.domain.MarkdownZipImportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipFile

object MarkdownZipImporter {
    suspend fun importZip(container: AppContainer, zipFile: File): MarkdownZipImportResult =
        importZip(
            repo = container.repo,
            settings = container.settings,
            session = container.session,
            zipFile = zipFile,
        )

    suspend fun importZip(
        repo: NotesRepository,
        settings: SettingsStore,
        session: UnlockSession,
        zipFile: File,
    ): MarkdownZipImportResult = withContext(Dispatchers.IO) {
        AllNotesMarkdownImport.refuseIfAppLocked(settings.lockEnabled(), session.appUnlocked)?.let { error(it) }
        if (!zipFile.isFile || zipFile.length() <= 0L) error(AllNotesMarkdownImport.UNREADABLE_ZIP)
        if (zipFile.length() > Limits.MAX_MARKDOWN_ZIP_BYTES) error(AllNotesMarkdownImport.TOO_LARGE_ZIP)
        val zip = try {
            ZipFile(zipFile)
        } catch (_: Exception) {
            error(AllNotesMarkdownImport.UNREADABLE_ZIP)
        }
        zip.use { archive ->
            val entries = try {
                archive.entries().toList()
            } catch (_: Exception) {
                error(AllNotesMarkdownImport.UNREADABLE_ZIP)
            }
            var uncompressed = 0L
            val pending = mutableListOf<PendingMarkdown>()
            var skipped = 0
            entries.forEach { entry ->
                if (entry.isDirectory) return@forEach
                val path = AllNotesMarkdownImport.normalizePath(entry.name)
                if (path == null || AllNotesMarkdownImport.isIgnoredPath(entry.name)) {
                    skipped++
                    return@forEach
                }
                if (!AllNotesMarkdownImport.isMarkdownName(path)) {
                    skipped++
                    return@forEach
                }
                val declared = entry.size
                if (declared > Limits.MAX_NOTE_CHARS.toLong() * 4) {
                    skipped++
                    return@forEach
                }
                val bytes = try {
                    archive.getInputStream(entry).use { input ->
                        readCapped(input, Limits.MAX_NOTE_CHARS.toLong() * 4)
                    }
                } catch (_: Exception) {
                    skipped++
                    return@forEach
                }
                if (bytes == null) {
                    skipped++
                    return@forEach
                }
                uncompressed += bytes.size
                if (uncompressed > Limits.MAX_MARKDOWN_ZIP_UNCOMPRESSED_BYTES) {
                    error(AllNotesMarkdownImport.TOO_LARGE_ZIP)
                }
                val text = decodeUtf8(bytes)
                if (text == null) {
                    skipped++
                    return@forEach
                }
                val doc = runCatching { MarkdownCodec.importAsNewDocument(text) }.getOrNull()
                if (doc == null || doc.charCount() > Limits.MAX_NOTE_CHARS) {
                    skipped++
                    return@forEach
                }
                pending += PendingMarkdown(
                    folder = AllNotesMarkdownImport.folderName(path),
                    document = doc,
                )
            }
            if (pending.isEmpty()) {
                return@use MarkdownZipImportResult(
                    imported = 0,
                    skipped = skipped,
                    redirectedLocked = 0,
                    createdNotebooks = 0,
                )
            }
            repo.inTransaction {
                val notebooksByName = repo.allNotebooks()
                    .filter { it.deletedAt == null }
                    .groupBy { it.name }
                    .mapValues { it.value.first() }
                    .toMutableMap()
                var imported = 0
                var redirectedLocked = 0
                var createdNotebooks = 0
                pending.forEach { item ->
                    val folder = item.folder
                    val notebookUuid = if (folder == null) {
                        null
                    } else {
                        val existing = notebooksByName[folder]
                        when {
                            existing == null -> {
                                val created = repo.createNotebook(folder)
                                notebooksByName[folder] = created
                                createdNotebooks++
                                created.uuid
                            }
                            existing.encrypted && !session.isNotebookUnlocked(existing.uuid) -> {
                                redirectedLocked++
                                null
                            }
                            else -> existing.uuid
                        }
                    }
                    repo.createNote(notebookUuid = notebookUuid, document = item.document)
                    imported++
                }
                MarkdownZipImportResult(
                    imported = imported,
                    skipped = skipped,
                    redirectedLocked = redirectedLocked,
                    createdNotebooks = createdNotebooks,
                )
            }
        }
    }

    private data class PendingMarkdown(
        val folder: String?,
        val document: app.superbook.notes.domain.model.NoteDocument,
    )

    private fun decodeUtf8(bytes: ByteArray): String? = runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()

    private fun readCapped(input: java.io.InputStream, maxBytes: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
