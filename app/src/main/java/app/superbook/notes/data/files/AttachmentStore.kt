package app.superbook.notes.data.files

import android.content.Context
import android.net.Uri
import app.superbook.notes.data.crypto.CryptoEngine
import java.io.File
import java.io.InputStream
import javax.crypto.SecretKey

class AttachmentStore(private val context: Context) {
    val root: File = File(context.filesDir, "attachments").apply { mkdirs() }
    val papers: File = File(context.filesDir, "papers").apply { mkdirs() }
    val signatures: File = File(context.filesDir, "signatures").apply { mkdirs() }
    val countdownBg: File = File(context.filesDir, "countdown").apply { mkdirs() }
    val shareDir: File = File(context.cacheDir, "share").apply { mkdirs() }
    val backupDir: File = File(context.filesDir, "backups").apply { mkdirs() }
    val migrationDir: File = File(context.cacheDir, "migration").apply { mkdirs() }

    fun fileFor(relativePath: String): File = File(root, relativePath)

    fun importStream(
        noteUuid: String,
        attachmentId: String,
        ext: String,
        input: InputStream,
        encryptKey: SecretKey?,
    ): Pair<String, Long> {
        val dir = File(root, noteUuid).apply { mkdirs() }
        val name = if (encryptKey != null) "$attachmentId.$ext.sbx" else "$attachmentId.$ext"
        val outFile = File(dir, name)
        val plain = input.readBytes()
        val bytes = if (encryptKey != null) CryptoEngine.encrypt(plain, encryptKey) else plain
        outFile.writeBytes(bytes)
        return "${noteUuid}/$name" to plain.size.toLong()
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
        if (decryptKey == null || !relativePath.endsWith(".sbx")) return src
        val cache = File(context.cacheDir, "plain/$cacheName").apply { parentFile?.mkdirs() }
        cache.writeBytes(CryptoEngine.decrypt(src.readBytes(), decryptKey))
        return cache
    }

    fun delete(relativePath: String) {
        fileFor(relativePath).delete()
    }

    fun deleteNoteDir(noteUuid: String) {
        File(root, noteUuid).deleteRecursively()
    }

    fun copyAllTo(target: File) {
        target.mkdirs()
        root.copyRecursively(target, overwrite = true)
    }
}
