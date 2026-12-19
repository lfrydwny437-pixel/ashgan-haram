package ir.ashganharam.app.core.backup

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Feature 38: password-protected backup file. PBKDF2 (HMAC-SHA1, available from API 21) → AES-256-GCM.
 *   file = "ASHBK1" · iterations(4) · salt(16) · iv(12) · ciphertext+tag
 * Pure, unit-tested (BackupTest).
 */
object BackupCrypto {
    private val MAGIC = "ASHBK1".toByteArray()
    const val ITERATIONS = 120_000
    const val MIN_PASSWORD = 6

    private fun key(password: CharArray, salt: ByteArray, iter: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(password, salt, iter, 256)).encoded

    fun encrypt(plain: ByteArray, password: String, iterations: Int = ITERATIONS): ByteArray {
        require(password.length >= MIN_PASSWORD)
        val rnd = SecureRandom(); val salt = ByteArray(16).also { rnd.nextBytes(it) }; val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key(password.toCharArray(), salt, iterations), "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        val ct = c.doFinal(plain)
        return MAGIC + byteArrayOf((iterations ushr 24).toByte(), (iterations ushr 16).toByte(), (iterations ushr 8).toByte(), iterations.toByte()) + salt + iv + ct
    }

    /** Null when the password is wrong or the file is not an Ashgan backup. */
    fun decrypt(file: ByteArray, password: String): ByteArray? = runCatching {
        if (file.size < 6 + 4 + 16 + 12 + 16 || !file.copyOfRange(0, 6).contentEquals(MAGIC)) return null
        val iter = ((file[6].toInt() and 0xff) shl 24) or ((file[7].toInt() and 0xff) shl 16) or ((file[8].toInt() and 0xff) shl 8) or (file[9].toInt() and 0xff)
        if (iter !in 1000..10_000_000) return null
        val salt = file.copyOfRange(10, 26); val iv = file.copyOfRange(26, 38)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key(password.toCharArray(), salt, iter), "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        c.doFinal(file, 38, file.size - 38)
    }.getOrNull()
}
