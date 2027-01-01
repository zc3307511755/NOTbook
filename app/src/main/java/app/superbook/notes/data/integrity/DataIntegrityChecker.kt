package app.superbook.notes.data.integrity

import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.DataIntegrity
import app.superbook.notes.domain.IntegrityReport
import java.io.File

class DataIntegrityChecker(
    private val repo: NotesRepository,
    private val files: AttachmentStore,
) {
    suspend fun scan(): IntegrityReport {
        val attachments = repo.allAttachments()
        val referenced = attachments.map { it.relativePath }
        val existing = listRelativeFiles(files.root)
        val notes = repo.allNotes()
        val countdowns = repo.allCountdowns()
        val referencedBackgrounds = buildList {
            notes.mapNotNull { it.backgroundPath }.forEach { add(it) }
            countdowns.mapNotNull { it.backgroundPath }.forEach { add(it) }
        }
        val existingBackgrounds = referencedBackgrounds.filter { File(it).isFile }
        return DataIntegrity.evaluate(referenced, existing, referencedBackgrounds, existingBackgrounds)
    }

    private fun listRelativeFiles(root: File): List<String> {
        if (!root.exists()) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()
    }
}
