package ir.ashganharam.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

data class Profile(val name: String, val avatar: ImageBitmap?, val thumbB64: String?)

/**
 * The user's display name and photo, stored only on this phone. The photo is kept as a 256 px circle
 * (for the profile screen) and a ~1–2 KB 64 px thumbnail that rides along with mesh messages and SOS.
 */
class ProfileStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("ashgan_profile", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "profile").apply { mkdirs() }
    private val avatarFile = File(dir, "avatar.webp")
    private val _profile = MutableStateFlow(load())
    val profile: StateFlow<Profile> = _profile

    val name: String get() = _profile.value.name
    val thumbB64: String? get() = _profile.value.thumbB64

    private fun load(): Profile {
        val bmp = if (avatarFile.exists()) BitmapFactory.decodeFile(avatarFile.absolutePath)?.asImageBitmap() else null
        return Profile(prefs.getString("name", "").orEmpty(), bmp, prefs.getString("thumb", null))
    }

    fun setName(n: String) {
        val clean = n.replace(Regex("[\\p{Cntrl}]"), "").trim().take(40)
        prefs.edit().putString("name", clean).apply()
        _profile.value = _profile.value.copy(name = clean)
    }

    /** [square] is an already square-cropped bitmap. */
    suspend fun setPhoto(square: Bitmap) = withContext(Dispatchers.Default) {
        val big = ImageUtils.circle(Bitmap.createScaledBitmap(square, 256, 256, true))
        avatarFile.writeBytes(ImageUtils.webpUnder(big, 40_000, 85))
        val thumb = ImageUtils.circle(Bitmap.createScaledBitmap(square, 64, 64, true))
        val tb64 = ImageUtils.b64(ImageUtils.webpUnder(thumb, 2_500, 70))
        prefs.edit().putString("thumb", tb64).apply()
        _profile.value = _profile.value.copy(avatar = big.asImageBitmap(), thumbB64 = tb64)
    }

    fun clearPhoto() {
        avatarFile.delete()
        prefs.edit().remove("thumb").apply()
        _profile.value = _profile.value.copy(avatar = null, thumbB64 = null)
    }
}
