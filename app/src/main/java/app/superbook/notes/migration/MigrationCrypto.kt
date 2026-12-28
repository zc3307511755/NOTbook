package app.superbook.notes.migration

import app.superbook.notes.data.crypto.CryptoEngine
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * LAN session crypto: ECDH P-256 + SHA-256 KDF, then AES-GCM for every payload.
 * The password never travels, and the backup bytes are encrypted on the wire.
 */
object MigrationCrypto {
    fun generateKeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"))
        return gen.generateKeyPair()
    }

    fun encodePublic(key: PublicKey): String = Base64.getEncoder().encodeToString(key.encoded)

    fun decodePublic(b64: String): PublicKey {
        val bytes = Base64.getDecoder().decode(b64)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    fun deriveSessionKey(privateKey: PrivateKey, peerPublic: PublicKey, pin: String): SecretKey {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey)
        agreement.doPhase(peerPublic, true)
        val shared = agreement.generateSecret()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(shared)
        digest.update(pin.encodeToByteArray())
        digest.update("superbook-lan-v1".encodeToByteArray())
        return SecretKeySpec(digest.digest(), "AES")
    }

    fun fingerprint(publicKey: PublicKey): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(publicKey.encoded)
        return hash.take(4).joinToString("") { "%02X".format(it) }
    }

    fun encrypt(plain: ByteArray, key: SecretKey): ByteArray = CryptoEngine.encrypt(plain, key)

    fun decrypt(blob: ByteArray, key: SecretKey): ByteArray = CryptoEngine.decrypt(blob, key)
}

@kotlinx.serialization.Serializable
data class MigrationOffer(
    val v: Int = 1,
    val host: String,
    val port: Int,
    val pub: String,
    val pin: String,
    val name: String = "Superbook",
)
