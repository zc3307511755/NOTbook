package app.superbook.notes.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import app.superbook.notes.AppContainer
import app.superbook.notes.data.crypto.UnlockSession
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.prefs.SettingsStore
import app.superbook.notes.data.repo.NotesRepository
import app.superbook.notes.domain.Limits
import app.superbook.notes.domain.ShareIntake
import app.superbook.notes.domain.ShareStreamKind
import app.superbook.notes.domain.ShareStreamRef
import app.superbook.notes.domain.IncomingShare
import app.superbook.notes.domain.model.AttachmentKind
import app.superbook.notes.domain.model.NoteBlock
import app.superbook.notes.domain.model.NoteDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ShareImporter {
    suspend fun importFromIntent(
        context: Context,
        container: AppContainer,
        intent: Intent,
        notebookUuid: String? = null,
    ): NoteEntity = importFromIntent(
        context = context,
        repo = container.repo,
        files = container.files,
        settings = container.settings,
        session = container.session,
        intent = intent,
        notebookUuid = notebookUuid,
    )

    suspend fun importFromIntent(
        context: Context,
        repo: NotesRepository,
        files: AttachmentStore,
        settings: SettingsStore,
        session: UnlockSession,
        intent: Intent,
        notebookUuid: String? = null,
    ): NoteEntity = withContext(Dispatchers.IO) {
        val incoming = readIncoming(context, intent)
        importIncoming(context, repo, files, settings, session, incoming, notebookUuid)
    }

    suspend fun importIncoming(
        context: Context,
        container: AppContainer,
        incoming: IncomingShare,
        notebookUuid: String? = null,
    ): NoteEntity = importIncoming(
        context,
        container.repo,
        container.files,
        container.settings,
        container.session,
        incoming,
        notebookUuid,
    )

    suspend fun importIncoming(
        context: Context,
        repo: NotesRepository,
        files: AttachmentStore,
        settings: SettingsStore,
        session: UnlockSession,
        incoming: IncomingShare,
        notebookUuid: String? = null,
    ): NoteEntity = withContext(Dispatchers.IO) {
        val lockEnabled = settings.lockEnabled()
        ShareIntake.refuseIfAppLocked(lockEnabled, session.appUnlocked)?.let { error(it) }
        if (notebookUuid != null) {
            val notebook = repo.getNotebook(notebookUuid)
            ShareIntake.refuseIfNotebookLocked(
                encrypted = notebook?.encrypted == true,
                unlocked = notebook != null && session.isNotebookUnlocked(notebook.uuid),
            )?.let { error(it) }
        }

        val texts = mutableListOf<Pair<String, Boolean>>()
        val images = mutableListOf<PreparedImage>()
        val combined = ShareIntake.combineText(incoming.subject, incoming.text)
        if (combined.isNotBlank()) {
            val markdown = incoming.mimeType.orEmpty().contains("markdown")
            texts += combined to markdown
        }
        incoming.streams.forEach { stream ->
            val kind = ShareIntake.classify(stream.mimeType ?: incoming.mimeType, stream.displayName)
            when (kind) {
                ShareStreamKind.IMAGE -> images += readImage(files, stream)
                ShareStreamKind.MARKDOWN -> texts += readText(files, stream, markdown = true) to true
                ShareStreamKind.PLAIN_TEXT -> texts += readText(files, stream, markdown = false) to false
                ShareStreamKind.UNSUPPORTED -> error(ShareIntake.UNSUPPORTED)
            }
        }
        if (texts.isEmpty() && images.isEmpty()) error(ShareIntake.EMPTY)
        if (images.size > Limits.MAX_ATTACHMENTS) error("附件不能超过 ${Limits.MAX_ATTACHMENTS} 个")

        val document = buildDocument(texts)
        var created: NoteEntity? = null
        try {
            val note = repo.createNote(notebookUuid = notebookUuid, document = document)
            created = note
            val blocks = document.blocks.toMutableList()
            images.forEach { image ->
                val attachment = repo.addAttachment(
                    note.uuid,
                    AttachmentKind.IMAGE,
                    image.ext,
                    image.mime,
                    image.bytes,
                )
                blocks += NoteBlock.Attachment(attachmentId = attachment.uuid, kind = AttachmentKind.IMAGE)
            }
            if (images.isNotEmpty()) {
                repo.saveNote(note.uuid, NoteDocument(blocks), notebookUuid, note.paperId)
            }
            repo.getNote(note.uuid) ?: note
        } catch (t: Throwable) {
            created?.uuid?.let { id ->
                runCatching { repo.permanentlyDelete(id) }
            }
            throw t
        }
    }

    fun readIncoming(context: Context, intent: Intent): IncomingShare {
        val streams = mutableListOf<ShareStreamRef>()
        val single = extraStream(intent)
        if (single != null) streams += describe(context, single, intent.type)
        extraStreamList(intent).forEach { uri ->
            if (streams.none { it.uri == uri.toString() }) {
                streams += describe(context, uri, intent.type)
            }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri ?: continue
                if (streams.none { it.uri == uri.toString() }) {
                    streams += describe(context, uri, intent.type)
                }
            }
        }
        return IncomingShare(
            action = intent.action.orEmpty(),
            mimeType = intent.type,
            text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
            subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
            streams = streams,
        )
    }

    private fun extraStream(intent: Intent): Uri? {
        return if (android.os.Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    private fun extraStreamList(intent: Intent): List<Uri> {
        val list = if (android.os.Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
        return list.orEmpty()
    }

    private fun describe(context: Context, uri: Uri, fallbackMime: String?): ShareStreamRef {
        val mime = context.contentResolver.getType(uri) ?: fallbackMime
        val name = displayName(context, uri) ?: uri.lastPathSegment
        return ShareStreamRef(uri = uri.toString(), mimeType = mime, displayName = name)
    }

    private fun displayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun readImage(files: AttachmentStore, stream: ShareStreamRef): PreparedImage {
        val uri = Uri.parse(stream.uri)
        val length = files.lengthOf(uri)
        if (length > Limits.MAX_IMAGE_BYTES) error(ShareIntake.TOO_LARGE_IMAGE)
        val bytes = runCatching { files.readUriCapped(uri, Limits.MAX_IMAGE_BYTES) }
            .getOrElse { throw IllegalStateException(ShareIntake.UNREADABLE) }
        if (bytes.isEmpty()) error(ShareIntake.UNREADABLE)
        val mime = stream.mimeType?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.contains("gif") -> "gif"
            else -> "jpg"
        }
        return PreparedImage(bytes, ext, mime)
    }

    private fun readText(
        files: AttachmentStore,
        stream: ShareStreamRef,
        markdown: Boolean,
    ): String {
        val uri = Uri.parse(stream.uri)
        val limit = ShareIntake.fileLimitBytes(if (markdown) ShareStreamKind.MARKDOWN else ShareStreamKind.PLAIN_TEXT)
        val length = files.lengthOf(uri)
        if (length > limit) error(ShareIntake.tooLargeMessage(ShareStreamKind.PLAIN_TEXT))
        val bytes = runCatching { files.readUriCapped(uri, limit) }
            .getOrElse {
                val message = it.message.orEmpty()
                if (message.contains("超过") || message.contains("过大")) throw it
                throw IllegalStateException(ShareIntake.UNREADABLE)
            }
        if (bytes.isEmpty()) error(ShareIntake.UNREADABLE)
        return bytes.toString(Charsets.UTF_8)
    }

    private fun buildDocument(texts: List<Pair<String, Boolean>>): NoteDocument {
        if (texts.isEmpty()) return NoteDocument.empty()
        val blocks = mutableListOf<NoteBlock>()
        texts.forEach { (text, markdown) ->
            blocks += ShareIntake.documentFromText(text, markdown).blocks
        }
        val doc = NoteDocument(blocks.ifEmpty { listOf(NoteBlock.Paragraph()) })
        require(doc.charCount() <= Limits.MAX_NOTE_CHARS) { ShareIntake.TEXT_TOO_LONG }
        return doc
    }

    private data class PreparedImage(val bytes: ByteArray, val ext: String, val mime: String)
}
