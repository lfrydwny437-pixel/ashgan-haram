package ir.ashganharam.app.core.update

import org.json.JSONObject

/**
 * update.json published by CI next to the APK:
 * {"packageName":"ir.ashganharam.app","versionCode":231,"versionName":"1.1.231-preview",
 *  "apkUrl":"https://…/ashgan-haram-231.apk","sha256":"<64 hex>","sizeBytes":123,
 *  "signerSha256":"<64 hex, optional>","changelogFa":"…","minSdk":24}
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
) {
    companion object {
        private val HEX64 = Regex("^[0-9a-fA-F]{64}$")

        /** Strict parse; null when anything required is missing or unsafe (e.g. a non-https URL). */
        fun parse(json: String): UpdateManifest? = runCatching {
            val o = JSONObject(json)
            val m = UpdateManifest(
                o.getString("packageName"), o.getLong("versionCode"), o.optString("versionName").take(40),
                o.getString("apkUrl"), o.getString("sha256"), o.optLong("sizeBytes", -1),
                o.optString("signerSha256").takeIf { HEX64.matches(it) }, o.optString("changelogFa").take(600),
            )
            if (m.versionCode <= 0 || !m.apkUrl.startsWith("https://") || !HEX64.matches(m.sha256)) return null
            m
        }.getOrNull()
    }
}
