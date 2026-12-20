package ir.ashganharam.app.core.security

import android.content.Context
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom

/**
 * Roadmap §2.55–2.60 (v1.18) state: app-lock PIN and biometric switch, panic PIN, border-safe flag, contrast mode.
 * PINs are kept only as salted PBKDF2 hashes in this app's private storage.
 */
class SecurityStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("security", Context.MODE_PRIVATE)

    private val _locked = MutableStateFlow(false)
    /** True while the lock screen must cover the app. */
    val locked: StateFlow<Boolean> = _locked
    private val _borderSafe = MutableStateFlow(prefs.getBoolean("border_safe", false))
    val borderSafe: StateFlow<Boolean> = _borderSafe
    private val _contrast = MutableStateFlow(Sunlight.Mode.of(prefs.getString("contrast", "off")))
    val contrast: StateFlow<Sunlight.Mode> = _contrast
    private val _lockOn = MutableStateFlow(hasPin("lock"))
    val lockOn: StateFlow<Boolean> = _lockOn

    var backgroundSinceMs: Long? = null
    val timeoutS: Int get() = prefs.getInt("timeout", 30)
    fun setTimeout(s: Int) { prefs.edit().putInt("timeout", s).apply() }
    val biometric: Boolean get() = prefs.getBoolean("bio", false)
    fun setBiometric(on: Boolean) { prefs.edit().putBoolean("bio", on).apply() }
    fun biometricAvailable(): Boolean = Build.VERSION.SDK_INT >= 28 &&
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT)

    fun hasPin(which: String) = prefs.contains("${which}_h")
    private fun setPin(which: String, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("${which}_s", b64(salt)).putString("${which}_h", b64(SecurePin.hash(pin, salt))).apply()
    }
    private fun check(which: String, pin: String): Boolean {
        val s = prefs.getString("${which}_s", null) ?: return false
        val h = prefs.getString("${which}_h", null) ?: return false
        return runCatching { SecurePin.matches(pin, unb64(s), unb64(h)) }.getOrDefault(false)
    }

    fun setLockPin(pin: String) { setPin("lock", pin); _lockOn.value = true }
    fun removeLock() { prefs.edit().remove("lock_s").remove("lock_h").putBoolean("bio", false).apply(); _lockOn.value = false; _locked.value = false; setBorderSafe(false) }
    fun setPanicPin(pin: String) = setPin("panic", pin)
    fun removePanic() { prefs.edit().remove("panic_s").remove("panic_h").apply() }
    fun panicOk(pin: String, unlockPin: String?) = PanicPin.acceptable(pin, unlockPin) && !(hasPin("lock") && check("lock", pin))

    enum class Result { OK, WRONG, WAIT, PANIC }
    /** Checks a PIN typed on the lock screen: unlock PIN, panic PIN (wipe), or wrong (with backoff). */
    fun tryUnlock(pin: String, now: Long = System.currentTimeMillis()): Result {
        if (now < prefs.getLong("wait_until", 0)) return Result.WAIT
        if (hasPin("panic") && check("panic", pin)) return Result.PANIC
        if (check("lock", pin)) { prefs.edit().putInt("wrong", 0).putLong("wait_until", 0).apply(); _locked.value = false; return Result.OK }
        val w = prefs.getInt("wrong", 0) + 1
        prefs.edit().putInt("wrong", w).putLong("wait_until", now + AppLockPolicy.waitMs(w)).apply()
        return Result.WRONG
    }
    fun waitLeftMs(now: Long = System.currentTimeMillis()) = (prefs.getLong("wait_until", 0) - now).coerceAtLeast(0)
    fun verifyLock(pin: String) = check("lock", pin)
    fun isPanicPin(pin: String) = hasPin("panic") && check("panic", pin)
    fun unlockedByBiometric() { prefs.edit().putInt("wrong", 0).apply(); _locked.value = false }

    fun lockNow() { if (_lockOn.value) _locked.value = true }
    fun onForeground(now: Long = System.currentTimeMillis()) {
        if (AppLockPolicy.shouldLock(_lockOn.value, backgroundSinceMs, now, timeoutS)) _locked.value = true
        backgroundSinceMs = null
    }
    /** Called once at process start: a locked app opens locked. */
    fun onColdStart() { if (_lockOn.value) _locked.value = true }

    fun setBorderSafe(on: Boolean) { prefs.edit().putBoolean("border_safe", on).apply(); _borderSafe.value = on }
    fun setContrast(m: Sunlight.Mode) { prefs.edit().putString("contrast", m.wire).apply(); _contrast.value = m }

    /**
     * §2.57 panic wipe: removes every database, preference file, private file and Android Keystore key of this app,
     * so keys, messages, caravans, documents and notes are gone; then the process ends. The map and texts inside the APK stay.
     */
    fun wipeEverything() {
        runCatching { ir.ashganharam.app.service.MeshForegroundService.stop(context) }
        context.databaseList().forEach { runCatching { context.deleteDatabase(it) } }
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        prefsDir.listFiles()?.forEach { f -> runCatching { context.getSharedPreferences(f.name.removeSuffix(".xml"), Context.MODE_PRIVATE).edit().clear().commit(); f.delete() } }
        listOfNotNull(context.filesDir, context.cacheDir, context.noBackupFilesDir, context.getExternalFilesDir(null)).forEach { d -> d.listFiles()?.forEach { runCatching { it.deleteRecursively() } } }
        runCatching { val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }; ks.aliases().toList().forEach { runCatching { ks.deleteEntry(it) } } }
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}

/** §2.59 writes a crash report file before the default handler ends the app; nothing leaves the phone by itself. */
object CrashLog {
    fun dir(c: Context) = File(c.filesDir, "crash").apply { mkdirs() }

    fun install(c: Context) {
        val app = c.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val now = System.currentTimeMillis()
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", java.util.Locale.US).format(java.util.Date(now))
                File(dir(app), CrashFormat.fileName(now)).writeText(CrashFormat.report(iso, ir.ashganharam.app.BuildConfig.VERSION_NAME, ir.ashganharam.app.BuildConfig.VERSION_CODE,
                    Build.VERSION.SDK_INT, Build.MANUFACTURER + " " + Build.MODEL, t.name, sw.toString()))
                CrashFormat.toDelete(dir(app).list()?.toList() ?: emptyList()).forEach { File(dir(app), it).delete() }
            }
            prev?.uncaughtException(t, e)
        }
    }

    fun list(c: Context): List<File> = (dir(c).listFiles()?.toList() ?: emptyList()).filter { CrashFormat.timeOf(it.name) != null }.sortedByDescending { CrashFormat.timeOf(it.name) }
    fun clear(c: Context) { dir(c).listFiles()?.forEach { it.delete() } }
}
