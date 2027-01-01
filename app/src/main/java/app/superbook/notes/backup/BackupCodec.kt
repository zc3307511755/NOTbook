package app.superbook.notes.backup

import app.superbook.notes.data.crypto.CryptoEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Encrypted Superbook backup. The on-disk artifact is a single AES-GCM blob;
 * attachments never sit in plaintext inside the backup file.
 *
 * Layout:
 *   magic "SBK1" (4 bytes)
 *   header length (4 bytes big endian)
 *   header JSON
 *   AES-GCM(iv || ciphertext) of a zip archive
 */
object BackupCodec {
    const val MAGIC = "SBK1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(
        password: CharArray,
        payload: BackupPayload,
        files: Map<String, ByteArray>,
        createdAt: Long = System.currentTimeMillis(),
    ): ByteArray {
        val zip = zip(payload, files)
        val salt = CryptoEngine.newSalt()
        val key = CryptoEngine.deriveKey(password, salt)
        val cipher = CryptoEngine.encrypt(zip, key)
        val header = BackupHeader(
            iterations = CryptoEngine.PBKDF2_ITERATIONS,
            saltB64 = Base64.getEncoder().encodeToString(salt),
            createdAt = createdAt,
        )
        val headerBytes = json.encodeToString(header).encodeToByteArray()
        val out = ByteArrayOutputStream()
        out.write(MAGIC.encodeToByteArray())
        out.write(intBytes(headerBytes.size))
        out.write(headerBytes)
        out.write(cipher)
        return out.toByteArray()
    }

    fun decode(password: CharArray, blob: ByteArray): Pair<BackupPayload, Map<String, ByteArray>> {
        require(blob.size > 8) { "备份文件损坏" }
        require(blob.size <= app.superbook.notes.domain.Limits.MAX_BACKUP_BYTES) { "备份文件过大" }
        val magic = blob.copyOfRange(0, 4).decodeToString()
        require(magic == MAGIC) { "不是 Superbook 备份文件" }
        val headerLen = readInt(blob, 4)
        require(headerLen in 1..64_000) { "备份头无效" }
        require(blob.size >= 8 + headerLen) { "备份文件损坏" }
        val headerJson = blob.copyOfRange(8, 8 + headerLen).decodeToString()
        val header = json.decodeFromString<BackupHeader>(headerJson)
        require(header.version <= BackupIntegrity.SUPPORTED_VERSION) { "备份格式版本不受支持" }
        val salt = Base64.getDecoder().decode(header.saltB64)
        val key = CryptoEngine.deriveKey(password, salt, header.iterations)
        val zipBytes = try {
            CryptoEngine.decrypt(blob.copyOfRange(8 + headerLen, blob.size), key)
        } catch (e: Exception) {
            throw IllegalArgumentException("密码不正确或备份已损坏", e)
        }
        return unzip(zipBytes)
    }

    fun peekHeader(blob: ByteArray): BackupHeader {
        require(blob.size > 8) { "备份文件损坏" }
        val magic = blob.copyOfRange(0, 4).decodeToString()
        require(magic == MAGIC) { "不是 Superbook 备份文件" }
        val headerLen = readInt(blob, 4)
        require(headerLen in 1..64_000 && blob.size >= 8 + headerLen) { "备份头无效" }
        val headerJson = blob.copyOfRange(8, 8 + headerLen).decodeToString()
        return json.decodeFromString(headerJson)
    }

    fun looksEncrypted(blob: ByteArray): Boolean {
        if (blob.size < 8) return false
        return blob.copyOfRange(0, 4).decodeToString() == MAGIC
    }

    fun attachmentsAreCiphertext(blob: ByteArray): Boolean = looksEncrypted(blob)

    private fun zip(payload: BackupPayload, files: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("payload.json"))
            zip.write(json.encodeToString(payload).encodeToByteArray())
            zip.closeEntry()
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry("files/$name"))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun unzip(bytes: ByteArray): Pair<BackupPayload, Map<String, ByteArray>> {
        var payload: BackupPayload? = null
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val data = zip.readBytes()
                require(data.size <= app.superbook.notes.domain.Limits.MAX_BACKUP_BYTES) { "备份内容过大" }
                if (entry.name == "payload.json") {
                    payload = json.decodeFromString(data.decodeToString())
                } else if (entry.name.startsWith("files/")) {
                    files[entry.name.removePrefix("files/")] = data
                }
                zip.closeEntry()
            }
        }
        return requireNotNull(payload) { "备份缺少数据" } to files
    }

    private fun intBytes(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte(),
    )

    private fun readInt(blob: ByteArray, offset: Int): Int {
        return ((blob[offset].toInt() and 0xff) shl 24) or
            ((blob[offset + 1].toInt() and 0xff) shl 16) or
            ((blob[offset + 2].toInt() and 0xff) shl 8) or
            (blob[offset + 3].toInt() and 0xff)
    }

    fun writeTo(file: File, blob: ByteArray) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(blob)
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }
}
