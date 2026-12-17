package ir.ashganharam.app

import ir.ashganharam.app.core.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateManifestTest {
    private val sha = "a".repeat(64)
    @Test fun parsesValid() {
        val m = UpdateManifest.parse("""{"packageName":"ir.ashganharam.app","versionCode":231,"versionName":"1.1.231-preview","apkUrl":"https://example.org/a.apk","sha256":"$sha","sizeBytes":10,"changelogFa":"رفع اشکال"}""")!!
        assertEquals(231L, m.versionCode); assertEquals("رفع اشکال", m.changelogFa); assertNull(m.signerSha256)
    }
    @Test fun rejectsHttpAndBadHash() {
        assertNull(UpdateManifest.parse("""{"packageName":"p","versionCode":2,"apkUrl":"http://x/a.apk","sha256":"$sha"}"""))
        assertNull(UpdateManifest.parse("""{"packageName":"p","versionCode":2,"apkUrl":"https://x/a.apk","sha256":"abc"}"""))
        assertNull(UpdateManifest.parse("not json"))
    }
}
