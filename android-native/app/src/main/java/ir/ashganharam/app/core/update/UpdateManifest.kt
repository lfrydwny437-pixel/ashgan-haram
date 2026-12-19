package ir.ashganharam.app.core.update

import org.json.JSONObject

/**
 * update.json published by CI on the stable `latest` release of the public repository:
 * {"schema":2,"packageName":"ir.ashganharam.app","versionCode":81200,"versionName":"1.3.81200","minSdk":21,
 *  "apkUrl":"https://…/ashgan-haram-universal.apk","sha256":"<64 hex>","sizeBytes":123,   ← universal APK (v1.2 readers use these)
 *  "signerSha256":"<64 hex>","changelogFa":"…","changelog":{"fa":"…","ar":"…","en":"…"},
 *  "apks":[{"abi":"arm64-v8a","url":"https://…/ashgan-haram-arm64-v8a.apk","sha256":"…","sizeBytes":…}, …]}
 */
data class UpdateManifest(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val signerSha256: String?,
    val changelogFa: String,
    val changelog: Map<String, String> = emptyMap(),
    val minSdk: Int = 21,
    val apks: List<AbiApk> = emptyList(),
    /** v3 key rotation: every certificate of the signing lineage, oldest first (shared debug key → private key). */
    val signerLineage: List<String> = emptyList(),
) {
    data class AbiApk(val abi: String, val url: String, val sha256: String, val sizeBytes: Long)

    /** The file this phone should download: the split for its best supported ABI, else the universal APK. */
    fun pick(supportedAbis: List<String>): AbiApk = ApkSelector.pick(this, supportedAbis)

    /** Changelog in the UI language (fa / ar / en), falling back to Persian. */
    fun changelogFor(lang: String): String = changelog[lang]?.takeIf { it.isNotBlank() } ?: changelogFa

    companion object {
        private val HEX64 = Regex("^[0-9a-fA-F]{64}$")
        private val ABIS = setOf("armeabi-v7a", "arm64-v8a")  // x86/x86_64 not published; those phones get universal
        const val UNIVERSAL = "universal"

        /** Strict parse; null when anything required is missing or unsafe (e.g. a non-https URL). */
        fun parse(json: String): UpdateManifest? = runCatching {
            val o = JSONObject(json)
            val cl = o.optJSONObject("changelog")
            val logs = buildMap {
                if (cl != null) for (l in listOf("fa", "ar", "en")) cl.optString(l).takeIf { it.isNotBlank() }?.let { put(l, it.take(800)) }
            }
            val arr = o.optJSONArray("apks")
            val apks = buildList {
                if (arr != null) for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    val abi = a.optString("abi"); val url = a.optString("url"); val sha = a.optString("sha256")
                    if (abi in ABIS && url.startsWith("https://") && HEX64.matches(sha)) add(AbiApk(abi, url, sha.lowercase(), a.optLong("sizeBytes", -1)))
                }
            }
            val m = UpdateManifest(
                o.getString("packageName"), o.getLong("versionCode"), o.optString("versionName").take(40),
                o.getString("apkUrl"), o.getString("sha256"), o.optLong("sizeBytes", -1),
                o.optString("signerSha256").takeIf { HEX64.matches(it) }, o.optString("changelogFa").take(800),
                logs, o.optInt("minSdk", 21), apks,
                o.optJSONArray("signerLineage")?.let { la -> (0 until la.length()).map { la.optString(it) }.filter { HEX64.matches(it) }.map { it.lowercase() }.take(4) }.orEmpty(),
            )
            if (m.versionCode <= 0 || !m.apkUrl.startsWith("https://") || !HEX64.matches(m.sha256)) return null
            m
        }.getOrNull()
    }
}

object ApkSelector {
    /** First ABI the phone supports (Build.SUPPORTED_ABIS order = preference) that has a split; else universal. */
    fun pick(m: UpdateManifest, supportedAbis: List<String>): UpdateManifest.AbiApk {
        for (abi in supportedAbis) m.apks.firstOrNull { it.abi == abi }?.let { return it }
        return UpdateManifest.AbiApk(UpdateManifest.UNIVERSAL, m.apkUrl, m.sha256.lowercase(), m.sizeBytes)
    }
}

/**
 * Which signatures an update may carry. Pure logic (unit-tested, SignerPolicyTest).
 *
 * Since v1.5 release builds can be signed with APK Signature Scheme v3 key rotation: v1/v2 signatures still use the
 * old shared debug key (Android 5–8 see only that one) and the v3 block carries the private key plus the lineage
 * debug → private (Android 9+ see the whole history). So an update is accepted when it shares any certificate with
 * the installed app, and when the certificate the manifest announces (or any of its lineage) is in the file.
 */
object SignerPolicy {
    /** Shared public debug key (debug-shared.keystore) used for every build up to the first private-key build. */
    const val DEBUG_CERT_SHA256 = "6f9ee283b6713f099d8023c6f18422e1d2dfb45201310979173f52906c88cf86"
    /** Private ASMAN STUDIO release key (CN=Ashgan Haram). Its keystore is never in the repository. */
    const val RELEASE_CERT_SHA256 = "77e2e1fdee4a05f43d3306f436f80be7c8ef5e4aecb08a2066ef0b4f7ab3cc96"
    val KNOWN = setOf(DEBUG_CERT_SHA256, RELEASE_CERT_SHA256)

    enum class Result { OK, SIGNER_CHANGED, NOT_ANNOUNCED }

    fun check(installed: Set<String>, incoming: Set<String>, announced: String?, lineage: List<String>): Result {
        val inc = incoming.map { it.lowercase() }.toSet(); val ins = installed.map { it.lowercase() }.toSet()
        if (inc.isEmpty() || ins.intersect(inc).isEmpty()) return Result.SIGNER_CHANGED
        val expected = (listOfNotNull(announced?.lowercase()) + lineage.map { it.lowercase() }).toSet()
        if (expected.isNotEmpty() && expected.intersect(inc).isEmpty()) return Result.NOT_ANNOUNCED
        return Result.OK
    }
}
