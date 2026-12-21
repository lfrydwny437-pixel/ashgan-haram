package ir.ashganharam.app

import ir.ashganharam.app.core.caravan.DeliveryStage
import ir.ashganharam.app.core.contacts.Messaging
import ir.ashganharam.app.core.media.MediaFiles
import ir.ashganharam.app.core.media.MediaKind
import ir.ashganharam.app.core.media.MediaMeta
import ir.ashganharam.app.core.media.MediaPolicy
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** v1.20 messenger: delivery states, read receipts, profile fields, contact QR, media tabs, file rules. */
class MessagingTest {
    private val key = "K".repeat(60) + "_-z9"

    @Test fun deliveryStates() {
        assertEquals(Messaging.Stage.SENT, Messaging.stage(DeliveryStage.QUEUED, false))
        assertEquals(Messaging.Stage.RELAYED, Messaging.stage(DeliveryStage.SENT_TO_NETWORK, false))
        assertEquals(Messaging.Stage.DELIVERED, Messaging.stage(DeliveryStage.DELIVERED, false))
        assertEquals(Messaging.Stage.READ, Messaging.stage(DeliveryStage.SENT_TO_NETWORK, true))
    }

    @Test fun readReceipts() {
        val r = listOf("B" to listOf("m1", "m2"), "C" to listOf("m3"))
        assertEquals(setOf("m1", "m2"), Messaging.readIds(r, "B"))
        assertEquals(listOf("m3", "m4"), Messaging.unreadToReport(listOf("m1", "m3", "m4", "m3"), setOf("m1")))
        assertEquals(100, Messaging.unreadToReport((1..300).map { "x$it" }, emptySet()).size)
    }

    @Test fun profileFields() {
        assertEquals("ali_92", Messaging.cleanUsername("  @Ali_92!! "))
        assertTrue(Messaging.validUsername("ali")); assertFalse(Messaging.validUsername("al")); assertFalse(Messaging.validUsername("علی"))
        assertEquals("ع ف".split(" ").joinToString("") { it }, Messaging.initials("علی فریدونی"))
        assertEquals("Z", Messaging.initials("zahra")); assertEquals("?", Messaging.initials("  "))
        assertEquals(140, Messaging.cleanBio("x".repeat(500)).length)
        assertEquals(Messaging.Seen.NEARBY_NOW, Messaging.seen(0, null, true).first)
        assertEquals(Messaging.Seen.NEVER, Messaging.seen(0, null, false).first)
        assertEquals(Messaging.Seen.MINUTES to 5L, Messaging.seen(5 * 60_000L + 1, 1L, false))
        assertEquals(Messaging.Seen.HOURS to 3L, Messaging.seen(3 * 3_600_000L + 5, 1L, false))
        assertEquals(Messaging.Seen.DAYS, Messaging.seen(5 * 86_400_000L, 1L, false).first)
    }

    @Test fun contactQrRoundTripAndValidation() {
        val c = Messaging.Card(key, "A".repeat(43) + "=", "مریم", "maryam_k", "خادم موکب")
        val p = Messaging.parseCard(Messaging.encodeCard(c))!!
        assertEquals(c, p)
        assertFalse("no phone numbers in the card", Messaging.encodeCard(c).contains("\"p\""))
        assertNull(Messaging.parseCard("ashgan:bag:{}"))
        assertNull(Messaging.parseCard(Messaging.PREFIX + "{\"k\":\"short\"}"))
        val bad = Messaging.parseCard(Messaging.PREFIX + JSONObject().put("k", key).put("u", "X!").put("x", "not base64 ***").toString())!!
        assertNull(bad.username); assertNull(bad.xpub)
    }

    private fun meta(kind: MediaKind, mime: String, name: String? = null) = MediaMeta("a".repeat(32), kind, mime, 2000, 1, "b".repeat(64), fileName = name)

    @Test fun mediaTabsAndLinks() {
        val metas = mapOf("p" to meta(MediaKind.PHOTO, "image/webp"), "v" to meta(MediaKind.VOICE, "audio/mp4"),
            "f" to meta(MediaKind.FILE, "application/pdf", "ticket.pdf"), "m" to meta(MediaKind.FILE, "audio/mpeg", "nohe.mp3"))
        val texts = mapOf("t" to "see https://example.org/a. and www.test.ir")
        val tabs = Messaging.tabs(listOf(Triple("p", 1L, true), Triple("v", 2L, false), Triple("f", 3L, true), Triple("m", 4L, false), Triple("t", 5L, true)), { metas[it] }, { texts[it] ?: "" })
        assertEquals(1, tabs[Messaging.Tab.MEDIA]!!.size); assertEquals(1, tabs[Messaging.Tab.VOICE]!!.size)
        assertEquals(1, tabs[Messaging.Tab.FILES]!!.size); assertEquals(1, tabs[Messaging.Tab.MUSIC]!!.size)
        assertEquals(listOf("https://example.org/a", "www.test.ir"), tabs[Messaging.Tab.LINKS]!!.map { it.link })
        assertEquals("1.0 KB", Messaging.sizeLabel(1024)); assertEquals("20 KB", Messaging.sizeLabel(20 * 1024))
    }

    @Test fun fileRules() {
        assertEquals("report.pdf", MediaFiles.cleanName("/sdcard/Download/report.pdf"))
        assertEquals("evil.exe", MediaFiles.cleanName("..\\\\..\\\\evil.exe"))
        assertEquals("fdp.txt", MediaFiles.cleanName("\u202Efdp.txt"))
        assertTrue(MediaFiles.validMime("application/pdf")); assertFalse(MediaFiles.validMime("application/vnd.android.package-archive")); assertFalse(MediaFiles.validMime("text"))
        assertEquals(".pdf", MediaFiles.extension(meta(MediaKind.FILE, "application/pdf", "a.PDF")))
        assertEquals(".bin", MediaFiles.extension(meta(MediaKind.FILE, "application/x", "noext")))
        assertTrue(MediaPolicy.MAX_FILE_BYTES <= 32 * 12 * 1024)
        // a FILE meta survives the strict parser; a file without name or with an apk mime does not
        val ok = meta(MediaKind.FILE, "application/pdf", "a.pdf").copy(chunks = 1)
        assertNotNull(MediaMeta.parse(ok.toJson()))
        assertNull(MediaMeta.parse(ok.copy(mime = "application/vnd.android.package-archive").toJson()))
        assertNull(MediaMeta.parse(ok.toJson().apply { remove("fn") }))
        assertTrue(MediaFiles.isMusic(meta(MediaKind.FILE, "audio/mpeg", "x.mp3")))
    }
}
