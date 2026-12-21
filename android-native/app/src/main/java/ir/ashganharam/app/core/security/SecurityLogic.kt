package ir.ashganharam.app.core.security

/**
 * Roadmap §2.55–2.60 (v1.18): pure rules for sunlight contrast, app lock, panic PIN, crash log and border-safe mode.
 * Unit-tested (V118Test).
 */

/** §2.55 sunlight high-contrast with hysteresis, so it does not flicker at the threshold. */
object Sunlight {
    const val ON_LUX = 15_000f
    const val OFF_LUX = 5_000f
    enum class Mode(val wire: String) { OFF("off"), ON("on"), AUTO("auto"); companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } ?: OFF } }
    fun next(current: Boolean, lux: Float): Boolean = when {
        lux >= ON_LUX -> true
        lux <= OFF_LUX -> false
        else -> current
    }
    fun effective(mode: Mode, autoState: Boolean) = when (mode) { Mode.ON -> true; Mode.OFF -> false; Mode.AUTO -> autoState }
}

/** §2.56 when to ask for the PIN again, and the wait after wrong tries. */
object AppLockPolicy {
    val TIMEOUTS_S = listOf(0, 30, 120, 600)
    /** Lock when the app was in the background at least [timeoutS] seconds ([timeoutS] = 0: every time). */
    fun shouldLock(enabled: Boolean, backgroundSinceMs: Long?, now: Long, timeoutS: Int): Boolean =
        enabled && backgroundSinceMs != null && now - backgroundSinceMs >= timeoutS * 1000L
    /** After 5 wrong tries: 30 s, doubling, at most 15 min. */
    fun waitMs(wrongTries: Int): Long = if (wrongTries < 5) 0 else (30_000L shl (wrongTries - 5).coerceAtMost(5)).coerceAtMost(15 * 60_000L)
}

/** §2.57 the panic PIN must differ from the unlock PIN (otherwise unlocking would wipe). */
object PanicPin {
    fun acceptable(panic: String, unlock: String?) = SecurePin.valid(panic) && panic != unlock
}

/** PIN of 4–8 digits; stored only as a salted PBKDF2 hash. */
object SecurePin {
    fun valid(pin: String) = pin.length in 4..8 && pin.all { it in '0'..'9' }
    fun hash(pin: String, salt: ByteArray, iterations: Int = 20_000): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    }
    fun matches(pin: String, salt: ByteArray, expected: ByteArray) = java.security.MessageDigest.isEqual(hash(pin, salt), expected)
}

/** §2.59 offline crash reports: text format, file names, and how many are kept. No personal data is written. */
object CrashFormat {
    const val KEEP = 10
    const val MAX_CHARS = 24_000
    fun fileName(atMs: Long) = "crash-$atMs.txt"
    fun timeOf(name: String): Long? = Regex("^crash-(\\d{10,15})\\.txt$").find(name)?.groupValues?.get(1)?.toLongOrNull()
    /** Names to delete so that at most [KEEP] newest remain. */
    fun toDelete(names: List<String>): List<String> = names.filter { timeOf(it) != null }.sortedByDescending { timeOf(it) }.drop(KEEP)
    fun report(atIso: String, versionName: String, versionCode: Int, sdk: Int, device: String, thread: String, stack: String): String =
        ("Ashgan Haram crash report\ntime: $atIso\napp: $versionName ($versionCode)\nandroid: API $sdk\ndevice: $device\nthread: $thread\n\n$stack").take(MAX_CHARS)
}

/** §2.60 border-safe mode: which sections are hidden until the user unlocks again. */
object BorderSafe {
    /** Route names (Route.toString() prefixes) that hold sensitive content. */
    val SENSITIVE = listOf("Docs", "WomenHealth", "PrivateChats", "PrivateChat(", "Journal", "Expenses", "PhoneIds", "CaravanChat(", "Drafts", "Requests", "MedicalEdit", "BackupR", "MyCaravanR", "ParkingR")
    fun hidden(on: Boolean, routeName: String) = on && SENSITIVE.any { s -> if (s.endsWith("(")) routeName.startsWith(s) else routeName == s }
}
