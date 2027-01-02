package app.superbook.notes.backup

import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.data.db.AttachmentEntity
import app.superbook.notes.data.db.CountdownEntity
import app.superbook.notes.data.db.NoteEntity
import app.superbook.notes.data.db.NoteTagEntity
import app.superbook.notes.data.db.NotebookEntity
import app.superbook.notes.data.db.ReminderEntity
import app.superbook.notes.data.db.RestoreTxnEntity
import app.superbook.notes.data.db.TagEntity
import app.superbook.notes.data.db.TemplateEntity
import app.superbook.notes.data.files.AttachmentStore
import app.superbook.notes.data.repo.NotesRepository
import java.io.File
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKey

class BackupService(
    private val repo: NotesRepository,
    private val files: AttachmentStore,
    private val dbRestore: suspend (RestoreTxnEntity) -> Unit,
    private val dbRestoreGet: suspend (String) -> RestoreTxnEntity?,
    private val inTransaction: suspend (suspend () -> RestoreResult) -> RestoreResult = { it() },
) {
    suspend fun createBackup(password: CharArray, dest: File): File {
        val notes = repo.allNotes()
        val notebooks = repo.allNotebooks()
        val attachments = repo.allAttachments()
        val reminders = repo.allReminders()
        val countdowns = repo.allCountdowns()
        val fileMap = mutableMapOf<String, ByteArray>()
        val backupAttachments = attachments.map { att ->
            val file = files.fileFor(att.relativePath)
            if (!file.exists()) error("附件缺失，备份已停止：${att.relativePath}")
            val bytes = file.readBytes()
            if (att.sizeBytes > 0 && bytes.isEmpty()) error("附件是空的，备份已停止：${att.relativePath}")
            val entry = att.relativePath
            fileMap[entry] = bytes
            BackupAttachment(
                uuid = att.uuid,
                noteUuid = att.noteUuid,
                kind = att.kind,
                relativePath = att.relativePath,
                mimeType = att.mimeType,
                sizeBytes = att.sizeBytes,
                createdAt = att.createdAt,
                encrypted = att.encrypted,
                zipEntry = entry,
                sha256B64 = BackupIntegrity.sha256B64(bytes),
            )
        }
        val backupCountdowns = countdowns.map { item ->
            val path = item.backgroundPath
            if (path.isNullOrBlank()) {
                item.toBackup()
            } else {
                val file = File(path)
                if (!file.exists()) error("倒数日背景缺失，备份已停止：${item.title}")
                val entry = "countdown/${item.uuid}.jpg"
                fileMap[entry] = file.readBytes()
                item.toBackup().copy(backgroundPath = entry)
            }
        }
        val signature = File(files.signatures, "custom.png")
        if (signature.exists() && signature.length() > 0) {
            fileMap["signature/custom.png"] = signature.readBytes()
        }
        val backupNotes = notes.map { note ->
            val path = note.backgroundPath
            if (path.isNullOrBlank()) {
                note.toBackup()
            } else {
                val file = File(path)
                if (!file.exists()) error("笔记背景缺失，备份已停止：${note.uuid}")
                val entry = "note-bg/${note.uuid}"
                fileMap[entry] = file.readBytes()
                note.toBackup().copy(backgroundPath = entry)
            }
        }
        val payload = BackupPayload(
            notes = backupNotes,
            notebooks = notebooks.map { it.toBackup() },
            attachments = backupAttachments,
            reminders = reminders.map { it.toBackup() },
            countdowns = backupCountdowns,
            tags = repo.allTags().map { it.toBackup() },
            noteTags = repo.allNoteTags().map { BackupNoteTag(it.noteUuid, it.tagUuid) },
            templates = repo.allTemplates().map { it.toBackup() },
            history = repo.allHistory().map { it.toBackup() },
        )
        val blob = BackupCodec.encode(password, payload, fileMap)
        require(blob.size <= app.superbook.notes.domain.Limits.MAX_BACKUP_BYTES) { "备份超过 200 MB，无法保存" }
        BackupCodec.writeTo(dest, blob)
        return dest
    }

    fun verify(password: CharArray, blob: ByteArray): BackupCheckResult = BackupIntegrity.verify(password, blob)

    fun preview(password: CharArray, blob: ByteArray, localNotes: List<NoteEntity>): BackupPreview {
        val checked = BackupIntegrity.verify(password, blob)
        require(checked.ok) { checked.message }
        val payload = checked.payload ?: error("备份缺少数据")
        val filesMap = checked.files
        val localById = localNotes.associateBy { it.uuid }
        val notebookNames = payload.notebooks.associate { it.uuid to it.name }
        val conflicts = payload.notes.mapNotNull { remote ->
            val local = localById[remote.uuid] ?: return@mapNotNull null
            if (remote.deletedAt != null && local.deletedAt == null) return@mapNotNull null
            if (local.updatedAt == remote.updatedAt && local.revision == remote.revision) return@mapNotNull null
            BackupConflict(
                uuid = remote.uuid,
                title = if (remote.encrypted) "加密笔记" else remote.title,
                localUpdatedAt = local.updatedAt,
                backupUpdatedAt = remote.updatedAt,
                encrypted = remote.encrypted,
                notebookUuid = remote.notebookUuid,
                notebookName = remote.notebookUuid?.let { notebookNames[it] },
            )
        }
        return BackupPreview(
            createdAt = BackupCodec.peekHeader(blob).createdAt,
            noteCount = payload.notes.size,
            notebookCount = payload.notebooks.size,
            attachmentCount = payload.attachments.size,
            reminderCount = payload.reminders.size,
            countdownCount = payload.countdowns.size,
            conflicts = conflicts,
        ).also { filesMap.size }
    }

    suspend fun restore(
        password: CharArray,
        blob: ByteArray,
        choices: Map<String, ConflictChoice>,
        restoreId: String = UUID.randomUUID().toString(),
        notebookPasswords: Map<String, CharArray> = emptyMap(),
        defaultChoice: ConflictChoice = ConflictChoice.KEEP_LOCAL,
        preserveExistingAuxiliary: Boolean = false,
    ): RestoreResult {
        val existing = dbRestoreGet(restoreId)
        if (existing?.state == "COMMITTED") return RestoreResult()
        val checked = BackupIntegrity.verify(password, blob)
        require(checked.ok) { checked.message }
        val payload = checked.payload ?: error("备份缺少数据")
        val fileMap = checked.files
        preflight(payload, fileMap)
        val snapshot = snapshotLocalFiles()
        val preferBackup = defaultChoice == ConflictChoice.OVERWRITE
        return try {
            restoreVerified(payload, fileMap, choices, restoreId, notebookPasswords, defaultChoice, preserveExistingAuxiliary, preferBackup)
        } catch (t: Throwable) {
            restoreSnapshot(snapshot)
            throw t
        } finally {
            snapshot.deleteRecursively()
        }
    }

    private suspend fun restoreVerified(
        payload: BackupPayload,
        fileMap: Map<String, ByteArray>,
        choices: Map<String, ConflictChoice>,
        restoreId: String,
        notebookPasswords: Map<String, CharArray>,
        defaultChoice: ConflictChoice,
        preserveExistingAuxiliary: Boolean,
        preferBackup: Boolean,
    ): RestoreResult {
        return inTransaction {
            payload.notebooks.forEach { remote ->
                val local = repo.getNotebook(remote.uuid)
                if (preserveExistingAuxiliary && local != null) return@forEach
                if (!preferBackup && local != null && local.updatedAt > remote.updatedAt) return@forEach
                if (local != null && local.encrypted && remote.encrypted) {
                    val localWrapped = local.wrappedDek?.let { Base64.getEncoder().encodeToString(it) }
                    if (localWrapped != remote.wrappedDekB64) return@forEach
                }
                repo.upsertNotebookEntity(remote.toEntity())
            }
            val localNotes = repo.allNotes().associateBy { it.uuid }
            val copyIds = mutableMapOf<String, String>()
            val skippedNotes = mutableSetOf<String>()
            var skippedEncrypted = 0
            var skippedTrashedBackup = 0
            payload.notes.forEach { remote ->
                val local = localNotes[remote.uuid]
                val choice = choiceFor(remote.uuid, local != null, choices, defaultChoice)
                when {
                    local == null -> {
                        if (!encryptedNoteReadable(remote, payload)) {
                            skippedNotes += remote.uuid
                            skippedEncrypted++
                            return@forEach
                        }
                        repo.upsertNoteEntity(remote.toEntity().copy(backgroundPath = restoreNoteBackground(remote, fileMap)))
                    }
                    remote.deletedAt != null && local.deletedAt == null -> {
                        skippedNotes += remote.uuid
                        skippedTrashedBackup++
                    }
                    choice == ConflictChoice.KEEP_LOCAL -> Unit
                    choice == ConflictChoice.IMPORT_COPY -> copyIds[remote.uuid] = importCopy(remote, payload, fileMap, notebookPasswords)
                    else -> {
                        if (!encryptedNoteReadable(remote, payload)) {
                            skippedNotes += remote.uuid
                            skippedEncrypted++
                            return@forEach
                        }
                        repo.upsertNoteEntity(
                            remote.toEntity().copy(backgroundPath = restoreNoteBackground(remote, fileMap, local.backgroundPath)),
                        )
                    }
                }
            }
            val occupiedPaths = repo.allAttachments().associate { it.relativePath to it }.toMutableMap()
            payload.attachments.forEach { att ->
                val localNote = localNotes[att.noteUuid]
                val choice = choiceFor(att.noteUuid, localNote != null, choices, defaultChoice)
                if (choice == ConflictChoice.KEEP_LOCAL || choice == ConflictChoice.IMPORT_COPY || att.noteUuid in skippedNotes) return@forEach
                val bytes = fileMap[att.zipEntry] ?: error("备份缺少附件：${att.relativePath}")
                require(files.isSafeRelativePath(att.relativePath)) { "备份附件路径无效" }
                val path = restoreAttachmentPath(att, occupiedPaths)
                files.fileFor(path).apply { parentFile?.mkdirs() }.writeBytes(bytes)
                val entity = att.toEntity().copy(relativePath = path)
                repo.upsertAttachmentEntity(entity)
                occupiedPaths[path] = entity
            }
            payload.notes.forEach { remote ->
                val local = localNotes[remote.uuid]
                val choice = choiceFor(remote.uuid, local != null, choices, defaultChoice)
                if (remote.uuid in skippedNotes) return@forEach
                if (local != null && choice != ConflictChoice.OVERWRITE) return@forEach
                if (local == null && choice != ConflictChoice.OVERWRITE) return@forEach
                val keep = payload.attachments.filter { it.noteUuid == remote.uuid }.map { it.uuid }.toSet()
                repo.pruneUnusedAttachments(remote.uuid, keep)
            }
            payload.reminders.forEach { remote ->
                val noteId = remote.noteUuid
                if (noteId == null) {
                    if (remote.type == app.superbook.notes.data.repo.ReminderTypes.COUNTDOWN) {
                        val countdownId = app.superbook.notes.domain.CountdownReminderMath.countdownUuid(remote.uuid)
                        val countdownPresent = countdownId != null && (
                            repo.getCountdown(countdownId) != null || payload.countdowns.any { it.uuid == countdownId }
                        )
                        if (!countdownPresent) return@forEach
                        val local = repo.reminderByUuid(remote.uuid)
                        if (preserveExistingAuxiliary && local != null) return@forEach
                        if (!preferBackup && local != null && local.updatedAt > remote.updatedAt) return@forEach
                        repo.upsertReminder(remote.toEntity())
                        return@forEach
                    }
                    val daily = repo.dailyReminder()
                    if (preserveExistingAuxiliary && daily != null) return@forEach
                    if (!preferBackup && daily != null && daily.updatedAt > remote.updatedAt) return@forEach
                    if (daily != null && daily.uuid != remote.uuid) repo.deleteReminder(daily.uuid)
                    repo.upsertReminder(remote.toEntity())
                    return@forEach
                }
                val localNote = localNotes[noteId]
                if (noteId in skippedNotes) return@forEach
                val choice = choiceFor(noteId, localNote != null, choices, defaultChoice)
                when (choice) {
                    ConflictChoice.KEEP_LOCAL -> Unit
                    ConflictChoice.IMPORT_COPY -> {
                        val copyId = copyIds[noteId] ?: return@forEach
                        repo.upsertReminder(
                            remote.toEntity().copy(
                                uuid = UUID.randomUUID().toString(),
                                noteUuid = copyId,
                                requestCode = app.superbook.notes.domain.ReminderMath.requestCodeForNote(copyId),
                            )
                        )
                    }
                    ConflictChoice.OVERWRITE -> {
                        val existingReminder = repo.reminderFor(noteId)
                        if (existingReminder != null && existingReminder.uuid != remote.uuid) repo.deleteReminder(existingReminder.uuid)
                        repo.upsertReminder(remote.toEntity())
                    }
                }
            }
            payload.countdowns.forEach { remote ->
                val local = repo.getCountdown(remote.uuid)
                if (preserveExistingAuxiliary && local != null) return@forEach
                if (!preferBackup && local != null && local.updatedAt > remote.updatedAt) return@forEach
                val restored = remote.toEntity().copy(backgroundPath = restoreCountdownBackground(remote, fileMap))
                repo.upsertCountdown(restored)
            }
            payload.tags.forEach { remote ->
                val local = repo.getTag(remote.uuid)
                if (preserveExistingAuxiliary && local != null) return@forEach
                if (!preferBackup && local != null && local.updatedAt > remote.updatedAt) return@forEach
                repo.upsertTagEntity(remote.toEntity())
            }
            payload.templates.forEach { remote ->
                val local = repo.getTemplate(remote.uuid)
                if (preserveExistingAuxiliary && local != null) return@forEach
                if (!preferBackup && local != null && local.updatedAt > remote.updatedAt) return@forEach
                repo.upsertTemplateEntity(remote.toEntity().copy(pinnedAt = local?.pinnedAt))
            }
            payload.noteTags.forEach { remote ->
                if (remote.noteUuid in skippedNotes) return@forEach
                val localNote = localNotes[remote.noteUuid]
                val choice = choiceFor(remote.noteUuid, localNote != null, choices, defaultChoice)
                if (localNote != null && choice == ConflictChoice.KEEP_LOCAL) return@forEach
                val noteId = if (choice == ConflictChoice.IMPORT_COPY) copyIds[remote.noteUuid] ?: return@forEach else remote.noteUuid
                if (repo.getNote(noteId) == null) return@forEach
                if (repo.getTag(remote.tagUuid) == null) return@forEach
                repo.upsertNoteTag(NoteTagEntity(noteId, remote.tagUuid))
            }
            val historyByNote = payload.history.groupBy { it.noteUuid }
            payload.notes.forEach { remote ->
                if (remote.uuid in skippedNotes) return@forEach
                val local = localNotes[remote.uuid]
                val choice = choiceFor(remote.uuid, local != null, choices, defaultChoice)
                if (local != null && choice == ConflictChoice.KEEP_LOCAL) return@forEach
                val noteId = if (choice == ConflictChoice.IMPORT_COPY) copyIds[remote.uuid] ?: return@forEach else remote.uuid
                if (repo.getNote(noteId) == null) return@forEach
                val restored = historyByNote[remote.uuid].orEmpty().map { item ->
                    item.toEntity().copy(
                        uuid = if (choice == ConflictChoice.IMPORT_COPY) UUID.randomUUID().toString() else item.uuid,
                        noteUuid = noteId,
                    )
                }
                repo.replaceHistoryForNote(noteId, restored)
            }
            fileMap["signature/custom.png"]?.let { bytes ->
                val signature = File(files.signatures, "custom.png")
                if (preferBackup || !signature.exists() || signature.length() == 0L) {
                    signature.writeBytes(bytes)
                }
            }
            dbRestore(RestoreTxnEntity(restoreId, "COMMITTED", System.currentTimeMillis()))
            repo.notifyDataChanged()
            RestoreResult(skippedEncrypted, skippedTrashedBackup)
        }
    }

    private fun snapshotLocalFiles(): File {
        val dir = File(files.backupDir, "restore-rollback-${UUID.randomUUID()}")
        dir.mkdirs()
        copyDir(files.root, File(dir, "attachments"))
        copyDir(files.noteBackgrounds, File(dir, "note-backgrounds"))
        copyDir(files.countdownBg, File(dir, "countdown"))
        copyDir(files.signatures, File(dir, "signatures"))
        return dir
    }

    private fun restoreSnapshot(snapshot: File) {
        replaceDir(File(snapshot, "attachments"), files.root)
        replaceDir(File(snapshot, "note-backgrounds"), files.noteBackgrounds)
        replaceDir(File(snapshot, "countdown"), files.countdownBg)
        replaceDir(File(snapshot, "signatures"), files.signatures)
    }

    private fun copyDir(from: File, to: File) {
        to.mkdirs()
        if (from.exists()) from.copyRecursively(to, overwrite = true)
    }

    private fun replaceDir(from: File, to: File) {
        to.deleteRecursively()
        to.mkdirs()
        if (from.exists()) from.copyRecursively(to, overwrite = true)
    }

    private fun choiceFor(
        noteUuid: String,
        localExists: Boolean,
        choices: Map<String, ConflictChoice>,
        defaultChoice: ConflictChoice,
    ): ConflictChoice {
        choices[noteUuid]?.let { return it }
        if (!localExists) return ConflictChoice.OVERWRITE
        return defaultChoice
    }

    private fun preflight(payload: BackupPayload, fileMap: Map<String, ByteArray>) {
        payload.attachments.forEach { att ->
            require(files.isSafeRelativePath(att.relativePath)) { "备份附件路径无效" }
            if (fileMap[att.zipEntry] == null) error("备份缺少附件：${att.relativePath}")
        }
        payload.countdowns.forEach { remote ->
            val key = remote.backgroundPath ?: return@forEach
            if (key.startsWith("countdown/") && fileMap[key] == null && fileMap["countdown/${remote.uuid}.jpg"] == null) {
                error("备份缺少倒数日背景：${remote.title}")
            }
        }
        payload.notes.forEach { remote ->
            val key = remote.backgroundPath ?: return@forEach
            if (key.startsWith("note-bg/") && fileMap[key] == null && fileMap["note-bg/${remote.uuid}"] == null) {
                error("备份缺少笔记背景")
            }
        }
    }

    private suspend fun importCopy(
        remote: BackupNote,
        payload: BackupPayload,
        fileMap: Map<String, ByteArray>,
        notebookPasswords: Map<String, CharArray>,
    ): String {
        val copyId = UUID.randomUUID().toString()
        val idMap = linkedMapOf<String, String>()
        payload.attachments.filter { it.noteUuid == remote.uuid }.forEach { att ->
            val bytes = fileMap[att.zipEntry] ?: return@forEach
            val newAttId = UUID.randomUUID().toString()
            idMap[att.uuid] = newAttId
            require(files.isSafeRelativePath(att.relativePath)) { "备份附件路径无效" }
            val newPath = "$copyId/${newAttId}-${att.relativePath.substringAfterLast('/')}"
            files.fileFor(newPath).apply { parentFile?.mkdirs() }.writeBytes(bytes)
            repo.upsertAttachmentEntity(
                att.toEntity().copy(uuid = newAttId, noteUuid = copyId, relativePath = newPath)
            )
        }
        if (!remote.encrypted) {
            repo.upsertNoteEntity(
                remote.toEntity().copy(
                    uuid = copyId,
                    title = remote.title + "（导入）",
                    bodyJson = rewriteAttachmentIds(remote.bodyJson, idMap),
                    backgroundPath = copyNoteBackground(remote, copyId, fileMap, encrypted = false),
                )
            )
            return copyId
        }
        val notebook = remote.notebookUuid?.let { repo.getNotebook(it) }
        val key = notebookKey(notebook, remote.notebookUuid?.let { notebookPasswords[it] })
            ?: error("导入加密笔记的副本需要先解锁笔记本，或填写笔记本密码")
        val plainBody = CryptoEngine.decrypt(Base64.getDecoder().decode(remote.bodyJson), key).decodeToString()
        val plainTitle = runCatching {
            CryptoEngine.decrypt(Base64.getDecoder().decode(remote.title), key).decodeToString()
        }.getOrElse { "加密笔记" }
        val body = Base64.getEncoder().encodeToString(
            CryptoEngine.encrypt(rewriteAttachmentIds(plainBody, idMap).encodeToByteArray(), key)
        )
        val title = Base64.getEncoder().encodeToString(
            CryptoEngine.encrypt("$plainTitle（导入）".encodeToByteArray(), key)
        )
        repo.upsertNoteEntity(
            remote.toEntity().copy(
                uuid = copyId,
                title = title,
                bodyJson = body,
                backgroundPath = copyNoteBackground(remote, copyId, fileMap, encrypted = true, key = key),
            )
        )
        return copyId
    }

    private fun restoreNoteBackground(
        remote: BackupNote,
        fileMap: Map<String, ByteArray>,
        previousPath: String? = null,
    ): String? {
        val key = remote.backgroundPath
        val bytes = when {
            key.isNullOrBlank() -> null
            else -> fileMap[key] ?: fileMap["note-bg/${remote.uuid}"]
        }
        if (bytes != null) {
            previousPath?.let { files.deleteNoteBackground(remote.uuid, it) }
            val dest = files.noteBackgroundFile(remote.uuid, remote.encrypted)
            dest.writeBytes(bytes)
            return dest.absolutePath
        }
        if (key.isNullOrBlank()) {
            previousPath?.let { files.deleteNoteBackground(remote.uuid, it) }
            return null
        }
        return key.takeIf { File(it).exists() } ?: previousPath
    }

    private fun copyNoteBackground(
        remote: BackupNote,
        copyId: String,
        fileMap: Map<String, ByteArray>,
        encrypted: Boolean,
        key: SecretKey? = null,
    ): String? {
        val entry = remote.backgroundPath ?: return null
        val bytes = fileMap[entry] ?: fileMap["note-bg/${remote.uuid}"] ?: return null
        val plain = if (remote.encrypted) {
            CryptoEngine.decrypt(bytes, key ?: error("导入加密笔记的副本需要先解锁笔记本，或填写笔记本密码"))
        } else {
            bytes
        }
        return files.writeNoteBackground(copyId, plain, if (encrypted) key else null)
    }

    private fun restoreAttachmentPath(
        att: BackupAttachment,
        occupied: Map<String, AttachmentEntity>,
    ): String {
        val prefix = "${att.noteUuid}/"
        val preferred = if (att.relativePath.startsWith(prefix) && files.isSafeRelativePath(att.relativePath)) {
            att.relativePath
        } else {
            val name = att.relativePath.substringAfterLast('/').ifBlank { att.uuid }
            "$prefix${att.uuid}-$name"
        }
        val owner = occupied[preferred]
        if (owner == null || owner.uuid == att.uuid || owner.noteUuid == att.noteUuid) return preferred
        val name = preferred.substringAfterLast('/')
        return "$prefix${att.uuid}-$name"
    }

    private fun restoreCountdownBackground(remote: BackupCountdown, fileMap: Map<String, ByteArray>): String? {
        val key = remote.backgroundPath ?: return null
        val bytes = fileMap[key] ?: fileMap["countdown/${remote.uuid}.jpg"]
        if (bytes != null) {
            val dest = File(files.countdownBg, "${remote.uuid}.jpg")
            dest.writeBytes(bytes)
            return dest.absolutePath
        }
        return key.takeIf { File(it).exists() }
    }

    private suspend fun encryptedNoteReadable(remote: BackupNote, payload: BackupPayload): Boolean {
        if (!remote.encrypted) return true
        val notebookId = remote.notebookUuid ?: return false
        val local = repo.getNotebook(notebookId) ?: return true
        val backup = payload.notebooks.firstOrNull { it.uuid == notebookId } ?: return false
        val localWrapped = local.wrappedDek?.let { Base64.getEncoder().encodeToString(it) }
        return localWrapped == backup.wrappedDekB64
    }

    private fun notebookKey(notebook: NotebookEntity?, password: CharArray?): SecretKey? {
        if (notebook == null) return null
        repo.session.notebookKey(notebook.uuid)?.let { return it }
        val salt = notebook.kdfSalt ?: return null
        val wrapped = notebook.wrappedDek ?: return null
        if (password == null || password.isEmpty()) return null
        return try {
            val kek = CryptoEngine.deriveKey(password, salt, notebook.kdfIterations)
            CryptoEngine.unwrapKey(wrapped, kek)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportPlainPayloadForMigration(password: CharArray): ByteArray {
        val tmp = File(files.migrationDir, "payload.sbk")
        try {
            createBackup(password, tmp)
            return tmp.readBytes()
        } finally {
            tmp.delete()
        }
    }
}

internal fun rewriteAttachmentIds(body: String, idMap: Map<String, String>): String {
    var out = body
    idMap.entries.sortedByDescending { it.key.length }.forEach { (old, newId) ->
        out = out.replace(old, newId)
    }
    return out
}

private fun NoteEntity.toBackup() = BackupNote(uuid, title, bodyJson, notebookUuid, createdAt, updatedAt, pinnedAt, deletedAt, paperId, charCount, attachmentCount, encrypted, revision, deviceId, backgroundPath, favoritedAt, archivedAt)
private fun NotebookEntity.toBackup() = BackupNotebook(
    uuid, name, sortOrder, createdAt, updatedAt, deletedAt, encrypted,
    kdfSalt?.let { Base64.getEncoder().encodeToString(it) },
    wrappedDek?.let { Base64.getEncoder().encodeToString(it) },
    kdfIterations, revision,
    recoverySalt?.let { Base64.getEncoder().encodeToString(it) },
    recoveryWrappedDek?.let { Base64.getEncoder().encodeToString(it) },
    recoveryKdfIterations,
    pinnedAt,
    color,
)
private fun ReminderEntity.toBackup() = BackupReminder(uuid, noteUuid, type, eventAt, leadTimeMinutes, repeatRule, enabled, requestCode, updatedAt)
private fun CountdownEntity.toBackup() = BackupCountdown(uuid, title, eventAt, countDown, repeatYearly, backgroundPath, createdAt, updatedAt, pinned)
private fun BackupNote.toEntity() = NoteEntity(uuid, title, bodyJson, notebookUuid, createdAt, updatedAt, pinnedAt, deletedAt, paperId, charCount, attachmentCount, encrypted, revision, deviceId, dirty = true, backgroundPath = backgroundPath, favoritedAt = favoritedAt, archivedAt = archivedAt)
private fun TagEntity.toBackup() = BackupTag(uuid, name, nameKey, createdAt, updatedAt, color)
private fun BackupTag.toEntity() = TagEntity(uuid, name, nameKey, createdAt, updatedAt, color)
private fun TemplateEntity.toBackup() = BackupTemplate(uuid, name, bodyJson, builtIn, sortOrder, createdAt, updatedAt)
private fun BackupTemplate.toEntity() = TemplateEntity(uuid, name, bodyJson, builtIn, sortOrder, createdAt, updatedAt)
private fun BackupNotebook.toEntity() = NotebookEntity(
    uuid, name, sortOrder, createdAt, updatedAt, deletedAt, encrypted,
    kdfSaltB64?.let { Base64.getDecoder().decode(it) },
    wrappedDekB64?.let { Base64.getDecoder().decode(it) },
    kdfIterations, revision, dirty = true,
    recoverySalt = recoverySaltB64?.let { Base64.getDecoder().decode(it) },
    recoveryWrappedDek = recoveryWrappedDekB64?.let { Base64.getDecoder().decode(it) },
    recoveryKdfIterations = recoveryKdfIterations,
    pinnedAt = pinnedAt,
    color = color,
)
private fun BackupAttachment.toEntity() = AttachmentEntity(uuid, noteUuid, kind, relativePath, mimeType, sizeBytes, createdAt, encrypted)
private fun BackupReminder.toEntity() = ReminderEntity(uuid, noteUuid, type, eventAt, leadTimeMinutes, repeatRule, enabled, requestCode, updatedAt)
private fun BackupCountdown.toEntity() = CountdownEntity(uuid, title, eventAt, countDown, repeatYearly, backgroundPath, createdAt, updatedAt, pinned)
private fun app.superbook.notes.data.db.NoteHistoryEntity.toBackup() = BackupNoteHistory(uuid, noteUuid, title, bodyJson, savedAt, encrypted)
private fun BackupNoteHistory.toEntity() = app.superbook.notes.data.db.NoteHistoryEntity(uuid, noteUuid, title, bodyJson, savedAt, encrypted)
