package ir.ashganharam.app

import android.content.Context
import android.os.Build
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.perf.Tier
import java.util.zip.ZipFile

/** App + phone facts for Settings → About, diagnostics and support (like "v1.3.0 (arm64-v8a) • Samsung A12 • Android 11"). */
object DeviceInfo {
    fun model(): String {
        val man = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty().trim()
        return if (model.startsWith(man, ignoreCase = true)) model else "$man $model".trim()
    }

    fun androidVersion(): String = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
    fun androidShort(): String = "Android " + Build.VERSION.RELEASE

    /** ABIs the phone supports, best first. */
    fun deviceAbis(): List<String> = Build.SUPPORTED_ABIS.orEmpty().toList()

    @Volatile private var cachedApk: Pair<String, Boolean>? = null

    /** (ABI the app's native code runs as, whether this install is the universal APK). */
    fun appAbi(c: Context): Pair<String, Boolean> {
        cachedApk?.let { return it }
        val dir = c.applicationInfo.nativeLibraryDir.orEmpty().substringAfterLast('/')
        val abi = when (dir) {
            "arm64" -> "arm64-v8a"; "arm" -> "armeabi-v7a"; "x86_64" -> "x86_64"; "x86" -> "x86"
            else -> deviceAbis().firstOrNull() ?: "?"
        }
        val universal = runCatching {
            ZipFile(c.applicationInfo.sourceDir).use { z ->
                z.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") }
                    .map { it.removePrefix("lib/").substringBefore('/') }.toSet().size > 1
            }
        }.getOrDefault(false)
        return (abi to universal).also { cachedApk = it }
    }

    fun tierLabel(t: Tier): String = when (t) {
        Tier.HIGH -> tr("بالا", "عالٍ", "High")
        Tier.MEDIUM -> tr("متوسط", "متوسط", "Medium")
        Tier.LIGHT -> tr("سبک", "خفيف", "Light")
    }

    /** One line, like the reference: "v1.3.812 (arm64-v8a) • Samsung SM-A125F • Android 11 • حالت: سبک". */
    fun summary(c: Context, tier: Tier): String {
        val (abi, universal) = appAbi(c)
        return "v" + BuildConfig.VERSION_NAME + " (" + abi + (if (universal) ", universal" else "") + ") • " + model() + " • " +
            androidShort() + " • " + tr("حالت: ", "الوضع: ", "Mode: ") + tierLabel(tier)
    }

    /** Multi-line block for "copy" and the diagnostics report. */
    fun details(c: Context, app: AshganApplication): String = buildString {
        val (abi, universal) = appAbi(c)
        val p = app.perf
        appendLine("Ashgan Haram v" + BuildConfig.VERSION_NAME + " (versionCode " + BuildConfig.VERSION_CODE + ", " + BuildConfig.BUILD_TYPE + ")")
        appendLine("channel: " + BuildConfig.CHANNEL)
        appendLine("apk: " + abi + (if (universal) " (universal)" else " (split)") + " • device ABIs: " + deviceAbis().joinToString())
        appendLine("device: " + model() + " (" + Build.DEVICE + ") • " + androidVersion())
        appendLine("tier: " + p.tier.wire + " (detected " + p.detected.wire + ", choice " + p.choice + ")")
        appendLine("ram: " + p.specs.totalRamMb + " MB • cores: " + p.specs.cpuCores + " • max cpu: " + p.specs.maxCpuMhz + " MHz • " +
            "lowRam: " + p.specs.isLowRamDevice + " • perfClass: " + p.specs.performanceClass + " • " + p.specs.refreshRateHz.toInt() + " Hz • GLES " + p.specs.glEs)
    }
}
