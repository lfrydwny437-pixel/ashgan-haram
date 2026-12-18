package ir.ashganharam.app.core.dm

import ir.ashganharam.app.core.caravan.CaravanCrypto

/**
 * Private 1:1 messages, end-to-end encrypted. Same audited building blocks as caravans (CaravanCrypto):
 * a fresh ephemeral X25519 key per message → HKDF-SHA256 → AES-256-GCM, sealed to the recipient's X25519 public key.
 *
 * The context (bound as AES-GCM associated data and HKDF info) names the sender's signing key, the recipient's signing
 * key and the message id, so a relay cannot re-address a ciphertext to someone else, replay it under another id, or
 * claim another sender (the envelope signature already binds the sender; this binds the plaintext to it as well).
 * Relays only see: ciphertext, sender signing key, recipient signing key, time. Every message uses a new ephemeral
 * key, so compromising one message key reveals nothing about the others.
 *
 * Photos/voice: the message carries a random per-file key (inside the encrypted part); the file's chunks are sealed
 * with it (MediaCrypto) under the pseudo-group id "dm-<mediaId>".
 */
object DmCrypto {
    fun context(senderKey: String, recipientKey: String, messageId: String) = "ahk-dm-v1|$senderKey|$recipientKey|$messageId"

    fun seal(recipientXPub: ByteArray, senderKey: String, recipientKey: String, messageId: String, plaintext: ByteArray): ByteArray {
        require(recipientXPub.size == 32)
        return CaravanCrypto.wrapTo(recipientXPub, plaintext, context(senderKey, recipientKey, messageId))
    }

    fun open(myXPriv: ByteArray, senderKey: String, myKey: String, messageId: String, sealed: ByteArray): ByteArray? =
        if (sealed.size < 32 + 12 + 16) null else CaravanCrypto.unwrap(myXPriv, sealed, context(senderKey, myKey, messageId))

    fun newMediaKey(): ByteArray = CaravanCrypto.newGroupKey()
    fun mediaGroup(mediaId: String) = "dm-$mediaId"

    /** One conversation per peer: its id is the peer's signing key. */
    fun validKeyId(k: String?) = k != null && k.length in 16..128 && Regex("^[A-Za-z0-9_-]+$").matches(k)
    fun validXPub(b: ByteArray?) = b != null && b.size == 32
}
