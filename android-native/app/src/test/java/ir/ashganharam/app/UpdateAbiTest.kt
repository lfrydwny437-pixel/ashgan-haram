package ir.ashganharam.app

import ir.ashganharam.app.core.update.ApkSelector
import ir.ashganharam.app.core.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class UpdateAbiTest {
    private val u = "a".repeat(64); private val a64 = "b".repeat(64); private val a32 = "c".repeat(64); private val x86 = "d".repeat(64)
    private val json = """{"schema":2,"packageName":"ir.ashganharam.app","versionCode":81200,"versionName":"1.3.81200","minSdk":21,
        "apkUrl":"https://example.org/ashgan-haram-universal.apk","sha256":"$u","sizeBytes":230000000,"signerSha256":"${"e".repeat(64)}",
        "changelogFa":"فارسی","changelog":{"fa":"فارسی","ar":"عربي","en":"English"},
        "apks":[{"abi":"arm64-v8a","url":"https://example.org/a64.apk","sha256":"$a64","sizeBytes":205000000},
                {"abi":"armeabi-v7a","url":"https://example.org/a32.apk","sha256":"$a32","sizeBytes":204000000},
                {"abi":"x86_64","url":"https://example.org/x64.apk","sha256":"$x86","sizeBytes":206000000},
                {"abi":"mips","url":"https://example.org/m.apk","sha256":"$x86"},
                {"abi":"x86","url":"http://insecure/x86.apk","sha256":"$x86"}]}"""

    @Test fun parsesSplitsAndDropsUnsafeOrUnknownOnes() {
        val m = UpdateManifest.parse(json)
        assertNotNull(m)
        assertEquals(2, m!!.apks.size)   // x86_64 is no longer an accepted split; mips unknown; http rejected
        assertEquals(21, m.minSdk)
    }
    @Test fun pickPrefersFirstSupportedAbi() {
        val m = UpdateManifest.parse(json)!!
        assertEquals("arm64-v8a", ApkSelector.pick(m, listOf("arm64-v8a", "armeabi-v7a", "armeabi")).abi)
        assertEquals(a64, ApkSelector.pick(m, listOf("arm64-v8a", "armeabi-v7a")).sha256)
        assertEquals("armeabi-v7a", ApkSelector.pick(m, listOf("armeabi-v7a", "armeabi")).abi)   // 32-bit phone
        assertEquals("arm64-v8a", m.pick(listOf("x86_64", "x86", "arm64-v8a")).abi)   // x86 splits ignored
    }
    @Test fun fallsBackToUniversal() {
        val m = UpdateManifest.parse(json)!!
        val p = ApkSelector.pick(m, listOf("x86"))   // no x86 split is accepted
        assertEquals(UpdateManifest.UNIVERSAL, p.abi); assertEquals(u, p.sha256); assertEquals("https://example.org/ashgan-haram-universal.apk", p.url)
        assertEquals(UpdateManifest.UNIVERSAL, ApkSelector.pick(m, emptyList()).abi)
    }
    @Test fun v12StyleManifestStillWorks() {
        val m = UpdateManifest.parse("""{"packageName":"ir.ashganharam.app","versionCode":800,"apkUrl":"https://x/a.apk","sha256":"$u","changelogFa":"x"}""")!!
        assertEquals(0, m.apks.size); assertEquals(UpdateManifest.UNIVERSAL, m.pick(listOf("arm64-v8a")).abi); assertEquals(21, m.minSdk)
    }
    @Test fun changelogByLanguage() {
        val m = UpdateManifest.parse(json)!!
        assertEquals("عربي", m.changelogFor("ar")); assertEquals("English", m.changelogFor("en")); assertEquals("فارسی", m.changelogFor("tr"))
    }
}
