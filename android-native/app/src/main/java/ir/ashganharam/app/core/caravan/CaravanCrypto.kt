package ir.ashganharam.app.core.caravan

import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.X25519
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encryption for caravan (group) messages. Standard, audited building blocks only:
 *  - X25519 key agreement (Google Tink, pure Java, works on Android 7+),
 *  - HKDF-SHA256 (Tink),
 *  - AES-256-GCM (platform javax.crypto).
 *
 * Group key: 32 random bytes per epoch, created by the caravan leader.
 * Joining: the member proves knowledge of the join code (HMAC), the leader wraps the group key to the
 * member's X25519 public key: ephemeral X25519 → HKDF(shared, salt = ephPub‖memberPub) → AES-GCM.
 * Messages: AES-GCM(groupKey[epoch], plaintext, aad = "ahk-msg-v1|groupId|epoch|messageId").
 * Relays only ever see ciphertext. Removing a member rotates to a new epoch key that the removed
 * member never receives.
 */
object CaravanCrypto {
    private val rng = SecureRandom()
    const val KEY_LEN = 32
    private const val NONCE_LEN = 12
    private const val TAG_BITS = 128

    fun randomBytes(n: Int) = ByteArray(n).also { rng.nextBytes(it) }
    fun newGroupKey(): ByteArray = randomBytes(KEY_LEN)

    data class X25519KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)

    fun newX25519(): X25519KeyPair {
        val priv = X25519.generatePrivateKey()
        return X25519KeyPair(priv, X25519.publicFromPrivate(priv))
    }

    fun publicFromPrivate(priv: ByteArray): ByteArray = X25519.publicFromPrivate(priv)

    // ---------- AES-GCM ----------
    /** Returns nonce ‖ ciphertext ‖ tag. */
    fun seal(key: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == KEY_LEN)
        val nonce = randomBytes(NONCE_LEN)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        c.updateAAD(aad)
        return nonce + c.doFinal(plaintext)
    }

    /** Null when the key is wrong or anything was tampered with. */
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? = runCatching {
        require(key.size == KEY_LEN && sealed.size > NONCE_LEN + TAG_BITS / 8)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, sealed, 0, NONCE_LEN))
        c.updateAAD(aad)
        c.doFinal(sealed, NONCE_LEN, sealed.size - NONCE_LEN)
    }.getOrNull()

    fun messageAad(groupId: String, epoch: Int, messageId: String) = "ahk-msg-v1|$groupId|$epoch|$messageId".toByteArray()

    // ---------- key wrapping to one member ----------
    /** ephPub(32) ‖ AES-GCM(kek, payload). */
    fun wrapTo(recipientPub: ByteArray, payload: ByteArray, context: String): ByteArray {
        val eph = newX25519()
        val shared = X25519.computeSharedSecret(eph.privateKey, recipientPub)
        val kek = Hkdf.computeHkdf("HMACSHA256", shared, eph.publicKey + recipientPub, "ahk-wrap-v1|$context".toByteArray(), KEY_LEN)
        return eph.publicKey + seal(kek, payload, "ahk-wrap-v1|$context".toByteArray())
    }

    fun unwrap(myPriv: ByteArray, wrapped: ByteArray, context: String): ByteArray? = runCatching {
        val ephPub = wrapped.copyOfRange(0, 32)
        val myPub = X25519.publicFromPrivate(myPriv)
        val shared = X25519.computeSharedSecret(myPriv, ephPub)
        val kek = Hkdf.computeHkdf("HMACSHA256", shared, ephPub + myPub, "ahk-wrap-v1|$context".toByteArray(), KEY_LEN)
        open(kek, wrapped.copyOfRange(32, wrapped.size), "ahk-wrap-v1|$context".toByteArray())
    }.getOrNull()

    // ---------- join code ----------
    private const val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789" // no I, L, O, 0, 1

    /** 10 characters ≈ 49 bits, shown as XXXXX-XXXXX. */
    fun newJoinCode(): String {
        val sb = StringBuilder()
        repeat(10) { sb.append(CODE_ALPHABET[rng.nextInt(CODE_ALPHABET.length)]) }
        return sb.substring(0, 5) + "-" + sb.substring(5)
    }

    fun normalizeCode(code: String): String = code.uppercase().filter { it in CODE_ALPHABET }

    /** Public lookup tag for a join request. Relays learn nothing usable about the code itself. */
    fun codeTag(code: String): String = sha256Hex("ahk-join-tag-v1|" + normalizeCode(code)).take(32)

    private fun codeKey(code: String) = Hkdf.computeHkdf("HMACSHA256", normalizeCode(code).toByteArray(), "ahk-join".toByteArray(), "ahk-join-mac-v1".toByteArray(), KEY_LEN)

    /** Proof that the requester knows the code, bound to its keys. */
    fun joinProof(code: String, memberPub: ByteArray, memberSignKeyId: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(codeKey(code), "HmacSHA256"))
        mac.update(memberPub); mac.update(memberSignKeyId.toByteArray())
        return mac.doFinal()
    }

    fun verifyJoinProof(code: String, memberPub: ByteArray, memberSignKeyId: String, proof: ByteArray): Boolean =
        MessageDigest.isEqual(joinProof(code, memberPub, memberSignKeyId), proof)

    fun sha256Hex(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
