package app.superbook.notes.data.files

import android.content.Context
import android.net.Uri
import app.superbook.notes.data.crypto.CryptoEngine
import app.superbook.notes.domain.Limits
import java.io.File
import java.io.InputStream
import javax.crypto.SecretKey

class AttachmentStore(private val context: Context) {
    val root: File = File(context.filesDir, "attachments").apply { mkdirs() }
    val papers: File = File(context.filesDir, "papers").apply { mkdirs() }
    val signatures: File = File(context.filesDir, "signatures").apply { mkdirs() }
    val countdownBg: File = File(context.filesDir, "countdown").apply { mkdirs() }
    val noteBackgrounds: File = File(context.filesDir, "note-backgrounds").apply { mkdirs() }
    val appBackgrounds: File = File(context.filesDir, "app-background").apply { mkdirs() }
    val shareDir: File = File(context.cacheDir, "share").apply { mkdirs() }
    val exportDir: File = File(context.cacheDir, "export").apply { mkdirs() }
    val backupDir: File = File(context.filesDir, "backups").apply { mkdirs() }
    val migrationDir: File = File(context.cacheDir, "migration").apply { mkdirs() }

    fun fileFor(relativePath: String): File {
        require(isSafeRelativePath(relativePath)) { "附件路径无效" }
        val file = File(root, relativePath)
        val rootPath = root.canonicalFile
        val target = file.canonicalFile
        require(target.path == rootPath.path || target.path.startsWith(rootPath.path + File.separator)) { "附件路径无效" }
        return file
    }

    fun isSafeRelativePath(relativePath: String): Boolean {
        if (relativePath.isBlank() || relativePath.startsWith("/") || relativePath.contains('\\')) return false
        return relativePath.split('/').none { it.isBlank() || it == "." || it == ".." }
    }

    fun lengthOf(uri: Uri): Long {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length >= 0) return afd.length
            }
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                if (pfd.statSize >= 0) return pfd.statSize
            }
            -1L
        }.getOrDefault(-1L)
    }

    fun importStream(
        noteUuid: String,
        attachmentId: String,
        ext: String,
        input: InputStream,
        encryptKey: SecretKey?,
        maxBytes: Long = Limits.LARGE_VIDEO_BYTES,
    ): Pair<String, Long> {
        val dir = File(root, noteUuid).apply { mkdirs() }
        val name = if (encryptKey != null) "$attachmentId.$ext.sbx" else "$attachmentId.$ext"
        val outFile = File(dir, name)
        try {
            if (encryptKey == null) {
                var total = 0L
                outFile.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) error(tooLarge(maxBytes))
                        output.write(buf, 0, n)
                    }
                }
                return "$noteUuid/$name" to total
            }
            val plain = readCapped(input, maxBytes)
            outFile.writeBytes(CryptoEngine.encrypt(plain, encryptKey))
            return "$noteUuid/$name" to plain.size.toLong()
        } catch (t: Throwable) {
            outFile.delete()
            throw t
        }
    }

    fun readUriCapped(uri: Uri, maxBytes: Long): ByteArray {
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取文件" }
            return readCapped(input, maxBytes)
        }
    }

    fun importUri(noteUuid: String, attachmentId: String, ext: String, uri: Uri, encryptKey: SecretKey?): Pair<String, Long> {
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取附件" }
            return importStream(noteUuid, attachmentId, ext, input, encryptKey)
        }
    }

    fun readBytes(relativePath: String, decryptKey: SecretKey?): ByteArray {
        val raw = fileFor(relativePath).readBytes()
        return if (decryptKey != null && relativePath.endsWith(".sbx")) {
            CryptoEngine.decrypt(raw, decryptKey)
        } else raw
    }

    fun readableFile(relativePath: String, decryptKey: SecretKey?, cacheName: String): File {
        val src = fileFor(relativePath)
        if (!src.isFile) error("附件文件缺失")
        if (!relativePath.endsWith(".sbx")) return src
        val key = decryptKey ?: error("请先解锁笔记本")
        val cache = File(context.cacheDir, "plain/$cacheName").apply { parentFile?.mkdirs() }
        cache.writeBytes(CryptoEngine.decrypt(src.readBytes(), key))
        return cache
    }

    fun clearSensitiveCache() {
        File(context.cacheDir, "plain").deleteRecursively()
        shareDir.listFiles()?.forEach { it.delete() }
    }

    fun delete(relativePath: String) {
        fileFor(relativePath).delete()
    }

    private fun readCapped(input: InputStream, maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) error(tooLarge(maxBytes))
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun tooLarge(maxBytes: Long) = "附件不能超过 ${maxBytes / (1024 * 1024)} MB"

    fun deleteNoteDir(noteUuid: String) {
        File(root, noteUuid).deleteRecursively()
    }

    fun noteBackgroundFile(noteUuid: String, encrypted: Boolean): File {
        val name = if (encrypted) "$noteUuid.jpg.sbx" else "$noteUuid.jpg"
        return File(noteBackgrounds, name)
    }

    fun writeNoteBackground(noteUuid: String, bytes: ByteArray, encryptKey: SecretKey?): String {
        val encrypted = encryptKey != null
        val dest = noteBackgroundFile(noteUuid, encrypted)
        val tmp = File(noteBackgrounds, dest.name + ".tmp")
        tmp.writeBytes(if (encryptKey != null) CryptoEngine.encrypt(bytes, encryptKey) else bytes)
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        noteBackgroundFile(noteUuid, !encrypted).delete()
        return dest.absolutePath
    }

    fun readNoteBackground(path: String, decryptKey: SecretKey?): ByteArray {
        val file = File(path)
        val raw = file.readBytes()
        return if (path.endsWith(".sbx")) {
            CryptoEngine.decrypt(raw, decryptKey ?: error("请先解锁笔记本"))
        } else {
            raw
        }
    }

    fun readableNoteBackground(path: String, decryptKey: SecretKey?, cacheName: String): File {
        val src = File(path)
        if (!path.endsWith(".sbx")) return src
        val key = decryptKey ?: error("请先解锁笔记本")
        val cache = File(context.cacheDir, "plain/$cacheName").apply { parentFile?.mkdirs() }
        cache.writeBytes(CryptoEngine.decrypt(src.readBytes(), key))
        return cache
    }

    fun deleteNoteBackground(noteUuid: String, path: String?) {
        path?.let { stored ->
            val file = File(stored)
            if (file.absolutePath.startsWith(noteBackgrounds.absolutePath)) file.delete()
        }
        noteBackgroundFile(noteUuid, true).delete()
        noteBackgroundFile(noteUuid, false).delete()
    }

    fun isAppBackgroundPath(path: String): Boolean {
        val rootPath = appBackgrounds.canonicalFile.path
        val target = File(path).canonicalFile.path
        return target == rootPath || target.startsWith(rootPath + File.separator)
    }

    fun writeAppBackground(bytes: ByteArray): String {
        require(bytes.isNotEmpty()) { "无法读取图片" }
        val dest = File(appBackgrounds, "wallpaper-${java.util.UUID.randomUUID()}.jpg")
        val tmp = File(appBackgrounds, dest.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        appBackgrounds.listFiles()?.forEach { file ->
            if (file.absolutePath != dest.absolutePath) file.delete()
        }
        return dest.absolutePath
    }

    fun readableAppBackground(path: String?): File? {
        if (path.isNullOrBlank() || !isAppBackgroundPath(path)) return null
        val file = File(path)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun clearAppBackground() {
        appBackgrounds.listFiles()?.forEach { it.delete() }
    }

    fun copyAllTo(target: File) {
        target.mkdirs()
        root.copyRecursively(target, overwrite = true)
    }
}
