package ir.ashganharam.app.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Seals small secrets (caravan keys, the X25519 private key, join codes) with an AES-GCM key in Android Keystore.
 * Android 5.0–5.1 (API 21–22) have no Keystore AES keys: there the key is a random AES-256 key kept in the app's
 * private storage (sandboxed, not hardware-backed). Same sealed format on every version.
 */
object LocalVault {
    private const val ALIAS = "ashgan_local_vault_v1"
    @Volatile private var appContext: android.content.Context? = null
    fun init(c: android.content.Context) { appContext = c.applicationContext }

    private fun legacyKey(): SecretKey {
        val p = (appContext ?: error("LocalVault.init not called")).getSharedPreferences("ashgan_vault_legacy", android.content.Context.MODE_PRIVATE)
        val k = p.getString("k", null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: ByteArray(32).also {
            java.security.SecureRandom().nextBytes(it); p.edit().putString("k", Base64.encodeToString(it, Base64.NO_WRAP)).commit()
        }
        return javax.crypto.spec.SecretKeySpec(k, "AES")
    }

    private fun key(): SecretKey = if (android.os.Build.VERSION.SDK_INT < 23) legacyKey() else keystoreKey()

    @androidx.annotation.RequiresApi(23)
    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return kg.generateKey()
    }

    fun seal(plain: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        if (android.os.Build.VERSION.SDK_INT < 23) {
            val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
            c.init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, iv))
        } else c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(plain), Base64.NO_WRAP)
    }

    fun open(sealed: String): ByteArray? = runCatching {
        val b = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
        c.doFinal(b, 12, b.size - 12)
    }.getOrNull()
}
