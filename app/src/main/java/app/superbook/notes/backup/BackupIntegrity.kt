package app.superbook.notes.backup

import java.security.MessageDigest
import java.util.Base64

enum class BackupCheckStatus {
    OK,
    CORRUPT,
    WRONG_PASSWORD,
    MISSING_ATTACHMENT,
    UNSUPPORTED_VERSION,
    INCOMPATIBLE,
    CHECKSUM_MISMATCH,
}

data class BackupCheckResult(
    val status: BackupCheckStatus,
    val message: String,
    val payload: BackupPayload? = null,
    val files: Map<String, ByteArray> = emptyMap(),
    val header: BackupHeader? = null,
) {
    val ok: Boolean get() = status == BackupCheckStatus.OK
}

object BackupIntegrity {
    const val SUPPORTED_VERSION = 1

    fun sha256B64(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return Base64.getEncoder().encodeToString(digest)
    }

    fun inspectHeader(blob: ByteArray): BackupCheckResult {
        return try {
            val header = BackupCodec.peekHeader(blob)
            if (header.magic != BackupCodec.MAGIC) {
                BackupCheckResult(BackupCheckStatus.CORRUPT, "不是 Superbook 备份文件")
            } else if (header.version > SUPPORTED_VERSION) {
                BackupCheckResult(BackupCheckStatus.UNSUPPORTED_VERSION, "备份格式版本不受支持", header = header)
            } else {
                BackupCheckResult(BackupCheckStatus.OK, "备份头有效", header = header)
            }
        } catch (e: Exception) {
            BackupCheckResult(BackupCheckStatus.CORRUPT, e.message ?: "备份文件损坏")
        }
    }

    fun verify(password: CharArray, blob: ByteArray): BackupCheckResult {
        val headerCheck = inspectHeader(blob)
        if (!headerCheck.ok) return headerCheck
        val decoded = try {
            BackupCodec.decode(password, blob)
        } catch (e: IllegalArgumentException) {
            val message = e.message.orEmpty()
            val status = when {
                message.contains("密码") -> BackupCheckStatus.WRONG_PASSWORD
                message.contains("版本") -> BackupCheckStatus.UNSUPPORTED_VERSION
                else -> BackupCheckStatus.CORRUPT
            }
            return BackupCheckResult(status, message.ifBlank { "密码不正确或备份已损坏" }, header = headerCheck.header)
        } catch (_: Exception) {
            return BackupCheckResult(BackupCheckStatus.WRONG_PASSWORD, "密码不正确或备份已损坏", header = headerCheck.header)
        }
        val (payload, files) = decoded
        return verifyPayload(payload, files, headerCheck.header)
    }

    fun verifyPayload(
        payload: BackupPayload,
        files: Map<String, ByteArray>,
        header: BackupHeader? = null,
    ): BackupCheckResult {
        if (payload.notes.size < 0 || payload.notebooks.size < 0) {
            return BackupCheckResult(BackupCheckStatus.INCOMPATIBLE, "备份数据结构不兼容", payload, files, header)
        }
        payload.attachments.forEach { att ->
            val bytes = files[att.zipEntry]
                ?: return BackupCheckResult(
                    BackupCheckStatus.MISSING_ATTACHMENT,
                    "备份缺少附件：${att.relativePath}",
                    payload,
                    files,
                    header,
                )
            val expected = att.sha256B64
            if (!expected.isNullOrBlank() && expected != sha256B64(bytes)) {
                return BackupCheckResult(
                    BackupCheckStatus.CHECKSUM_MISMATCH,
                    "附件校验失败：${att.relativePath}",
                    payload,
                    files,
                    header,
                )
            }
        }
        payload.notes.forEach { note ->
            val key = note.backgroundPath ?: return@forEach
            if (key.startsWith("note-bg/") && files[key] == null && files["note-bg/${note.uuid}"] == null) {
                return BackupCheckResult(BackupCheckStatus.MISSING_ATTACHMENT, "备份缺少笔记背景", payload, files, header)
            }
        }
        payload.countdowns.forEach { item ->
            val key = item.backgroundPath ?: return@forEach
            if (key.startsWith("countdown/") && files[key] == null && files["countdown/${item.uuid}.jpg"] == null) {
                return BackupCheckResult(
                    BackupCheckStatus.MISSING_ATTACHMENT,
                    "备份缺少倒数日背景：${item.title}",
                    payload,
                    files,
                    header,
                )
            }
        }
        val expectedAttachments = payload.attachments.size
        val presentAttachments = payload.attachments.count { files[it.zipEntry] != null }
        if (presentAttachments != expectedAttachments) {
            return BackupCheckResult(
                BackupCheckStatus.MISSING_ATTACHMENT,
                "备份附件数量与文件不一致",
                payload,
                files,
                header,
            )
        }
        return BackupCheckResult(BackupCheckStatus.OK, "备份完整，可以恢复", payload, files, header)
    }
}
