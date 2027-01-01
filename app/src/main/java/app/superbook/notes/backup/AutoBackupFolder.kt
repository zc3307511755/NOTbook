package app.superbook.notes.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.superbook.notes.domain.BackupFileStamp
import app.superbook.notes.domain.BackupRetention
import app.superbook.notes.domain.Limits
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AutoBackupWriteResult(
    val ok: Boolean,
    val message: String,
    val fileName: String? = null,
)

object AutoBackupFolder {
    fun writeVerified(
        context: Context,
        treeUri: Uri,
        blob: ByteArray,
        password: CharArray,
        now: Long = System.currentTimeMillis(),
    ): AutoBackupWriteResult {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return AutoBackupWriteResult(false, "无法打开备份文件夹")
        if (!tree.canWrite()) return AutoBackupWriteResult(false, "备份文件夹不可写")
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date(now))
        val finalName = "${BackupRetention.PREFIX}$stamp${BackupRetention.SUFFIX}"
        val tempName = "$finalName${BackupRetention.TEMP_SUFFIX}"
        tree.findFile(tempName)?.delete()
        val temp = tree.createFile("application/octet-stream", tempName)
            ?: return AutoBackupWriteResult(false, "无法在所选文件夹创建临时备份")
        return try {
            context.contentResolver.openOutputStream(temp.uri, "w")?.use { out ->
                out.write(blob)
                out.flush()
            } ?: error("无法写入临时备份")
            val written = readCapped(context, temp.uri)
            val checked = BackupIntegrity.verify(password, written)
            if (!checked.ok) {
                temp.delete()
                return AutoBackupWriteResult(false, checked.message.ifBlank { "新备份校验失败，已保留旧备份" })
            }
            tree.findFile(finalName)?.delete()
            val renamed = temp.renameTo(finalName)
            val finalFile = if (renamed) {
                tree.findFile(finalName) ?: temp
            } else {
                val created = tree.createFile("application/octet-stream", finalName)
                    ?: error("无法保存新备份")
                context.contentResolver.openOutputStream(created.uri, "w")?.use { out ->
                    out.write(written)
                    out.flush()
                } ?: error("无法写入新备份")
                temp.delete()
                created
            }
            val verifiedBytes = readCapped(context, finalFile.uri)
            val verified = BackupIntegrity.verify(password, verifiedBytes)
            if (!verified.ok) {
                finalFile.delete()
                return AutoBackupWriteResult(false, "新备份写入后校验失败，已保留旧备份")
            }
            prune(context, tree, password)
            AutoBackupWriteResult(true, "自动备份已保存", finalName)
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            AutoBackupWriteResult(false, t.message ?: "自动备份失败，已保留旧备份")
        }
    }

    fun prune(context: Context, tree: DocumentFile, password: CharArray) {
        val stamps = tree.listFiles().mapNotNull { file ->
            val name = file.name ?: return@mapNotNull null
            if (BackupRetention.isTempName(name)) {
                file.delete()
                return@mapNotNull null
            }
            if (!BackupRetention.isAutoBackupName(name)) return@mapNotNull null
            val verified = runCatching {
                BackupIntegrity.verify(password, readCapped(context, file.uri)).ok
            }.getOrDefault(false)
            BackupFileStamp(name, file.lastModified(), verified)
        }
        val newestVerified = stamps.any { it.verified }
        BackupRetention.filesToDelete(stamps, newBackupVerified = newestVerified).forEach { name ->
            tree.findFile(name)?.delete()
        }
    }

    private fun readCapped(context: Context, uri: Uri): ByteArray {
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "无法读取备份文件" }
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                require(total <= Limits.MAX_BACKUP_BYTES) { "备份文件过大" }
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }
}
