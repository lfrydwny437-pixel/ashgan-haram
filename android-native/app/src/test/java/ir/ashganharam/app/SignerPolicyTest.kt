package ir.ashganharam.app

import ir.ashganharam.app.core.update.SignerPolicy
import ir.ashganharam.app.core.update.SignerPolicy.Result
import ir.ashganharam.app.core.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Test

class SignerPolicyTest {
    private val debug = SignerPolicy.DEBUG_CERT_SHA256
    private val rel = SignerPolicy.RELEASE_CERT_SHA256
    private val other = "a".repeat(64)

    @Test fun sameDebugKeyUpdates() = assertEquals(Result.OK, SignerPolicy.check(setOf(debug), setOf(debug), debug, emptyList()))

    @Test fun rotatedApkOnAndroid9PlusUpdatesDebugInstall() {
        // Android 9+: signingCertificateHistory of a v3-rotated APK = debug → release
        assertEquals(Result.OK, SignerPolicy.check(setOf(debug), setOf(debug, rel), debug, listOf(debug, rel)))
    }

    @Test fun rotatedApkOnAndroid5to8SeesOnlyOldKey() {
        // Android 5–8 read the v1/v2 signature, which stays on the old key
        assertEquals(Result.OK, SignerPolicy.check(setOf(debug), setOf(debug), debug, listOf(debug, rel)))
    }

    @Test fun afterRotationLaterBuildsStillUpdate() {
        assertEquals(Result.OK, SignerPolicy.check(setOf(debug, rel), setOf(debug, rel), debug, listOf(debug, rel)))
    }

    @Test fun plainNewKeyWithoutLineageNeedsReinstall() {
        assertEquals(Result.SIGNER_CHANGED, SignerPolicy.check(setOf(debug), setOf(rel), rel, emptyList()))
    }

    @Test fun foreignSignerRejected() {
        assertEquals(Result.SIGNER_CHANGED, SignerPolicy.check(setOf(debug), setOf(other), null, emptyList()))
        assertEquals(Result.SIGNER_CHANGED, SignerPolicy.check(setOf(debug), emptySet(), null, emptyList()))
    }

    @Test fun announcedSignerMustBeInFile() {
        assertEquals(Result.NOT_ANNOUNCED, SignerPolicy.check(setOf(debug), setOf(debug), other, emptyList()))
        assertEquals(Result.OK, SignerPolicy.check(setOf(debug), setOf(debug), other, listOf(debug)))
    }

    @Test fun manifestParsesLineage() {
        val j = """{"packageName":"ir.ashganharam.app","versionCode":5,"apkUrl":"https://x/a.apk","sha256":"${"b".repeat(64)}",
            "signerSha256":"$debug","signerLineage":["${debug.uppercase()}","$rel","not-hex"]}"""
        val m = UpdateManifest.parse(j)!!
        assertEquals(listOf(debug, rel), m.signerLineage)
        assertEquals(emptyList<String>(), UpdateManifest.parse(j.replace("\"signerLineage\"", "\"x\""))!!.signerLineage)
    }
}
