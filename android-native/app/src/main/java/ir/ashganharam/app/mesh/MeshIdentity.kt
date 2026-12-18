package ir.ashganharam.app.mesh

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec

/**
 * Device identity for signing mesh envelopes: an EC P-256 key held in the Android Keystore
 * (standard platform crypto, no custom cryptography). The senderKeyId is the base64url SPKI of
 * the public key, so any receiver can verify the origin signature without a key server.
 */
object MeshIdentity {
    private const val ALIAS = "ashgan_mesh_identity_v1"
    private const val SIG_ALG = "SHA256withECDSA"

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Volatile private var appContext: android.content.Context? = null
    fun init(c: android.content.Context) { appContext = c.applicationContext }

    /** Android 5.0–5.1: KeyGenParameterSpec does not exist; a software P-256 key in app-private storage is used. */
    private val legacyPair: java.security.KeyPair by lazy {
        val p = (appContext ?: error("MeshIdentity.init not called")).getSharedPreferences("ashgan_identity_legacy", android.content.Context.MODE_PRIVATE)
        val kf = KeyFactory.getInstance("EC")
        val priv = p.getString("priv", null); val pub = p.getString("pub", null)
        if (priv != null && pub != null) runCatching {
            return@lazy java.security.KeyPair(
                kf.generatePublic(X509EncodedKeySpec(Base64.decode(pub, Base64.NO_WRAP))),
                kf.generatePrivate(java.security.spec.PKCS8EncodedKeySpec(Base64.decode(priv, Base64.NO_WRAP))))
        }
        val kpg = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        kpg.generateKeyPair().also { kp ->
            p.edit().putString("priv", Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP))
                .putString("pub", Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)).commit()
        }
    }
    @androidx.annotation.RequiresApi(23)
    private fun ensureKey() {
        val ks = keyStore()
        if (ks.containsAlias(ALIAS)) return
        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
        kpg.initialize(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
        )
        kpg.generateKeyPair()
    }

    private fun privateKey(): PrivateKey {
        if (android.os.Build.VERSION.SDK_INT < 23) return legacyPair.private
        ensureKey(); return keyStore().getKey(ALIAS, null) as PrivateKey
    }
    private fun publicKey(): PublicKey {
        if (android.os.Build.VERSION.SDK_INT < 23) return legacyPair.public
        ensureKey(); return keyStore().getCertificate(ALIAS).publicKey
    }

    val senderKeyId: String by lazy { b64url(publicKey().encoded) }

    /** Short human fingerprint for display and the Nearby endpoint name. */
    val fingerprint: String by lazy { sha256Hex(publicKey().encoded).take(8).uppercase() }

    fun sign(data: ByteArray): String = Signature.getInstance(SIG_ALG).run {
        initSign(privateKey()); update(data); Base64.encodeToString(sign(), Base64.NO_WRAP)
    }

    fun verify(senderKeyId: String, data: ByteArray, signatureB64: String): Boolean = runCatching {
        val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(senderKeyId, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
        Signature.getInstance(SIG_ALG).run { initVerify(pub); update(data); verify(Base64.decode(signatureB64, Base64.NO_WRAP)) }
    }.getOrDefault(false)

    fun fingerprintOf(senderKeyId: String): String = runCatching {
        sha256Hex(Base64.decode(senderKeyId, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)).take(8).uppercase()
    }.getOrDefault("????????")

    fun b64url(b: ByteArray): String = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    fun sha256Hex(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
