package ir.ashganharam.app

import ir.ashganharam.app.core.health.Medication
import ir.ashganharam.app.core.mesh2.OemAutostart
import ir.ashganharam.app.core.mesh2.Persistence
import ir.ashganharam.app.core.pilgrim.MedCard
import ir.ashganharam.app.core.share.ApkFile
import ir.ashganharam.app.core.share.ShareProtocol
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** v1.13: phone-to-phone update fix, background-persistence checklist, medication card, tent card removal. */
class V113Test {
    private val sha = "a".repeat(64)
    private fun head(vc: Long, size: Long = 197_000_000, signer: String = "s1") =
        JSONObject().put("vc", vc).put("vn", "1.13.$vc").put("size", size).put("sha", sha).put("signer", signer).put("fid", 42L)

    @Test fun shareDecidesFromHeaderBeforeTheFileIsSent() {
        val free = 2_000_000_000L
        assertEquals(ShareProtocol.Decision.ACCEPT, ShareProtocol.decide(head(2000), 1900, setOf("s1"), free))
        assertEquals(ShareProtocol.Decision.NOT_NEWER, ShareProtocol.decide(head(1900), 1900, setOf("s1"), free))
        assertEquals(ShareProtocol.Decision.NOT_NEWER, ShareProtocol.decide(head(1800), 1900, setOf("s1"), free))
        assertEquals(ShareProtocol.Decision.OTHER_SIGNER, ShareProtocol.decide(head(2000, signer = "zz"), 1900, setOf("s1"), free))
        // v3 rotation: installed lineage contains several digests; any match is fine
        assertEquals(ShareProtocol.Decision.ACCEPT, ShareProtocol.decide(head(2000, signer = "s2"), 1900, setOf("s1", "s2"), free))
        assertEquals(ShareProtocol.Decision.NO_SPACE, ShareProtocol.decide(head(2000), 1900, setOf("s1"), 300_000_000L))
        assertEquals(ShareProtocol.Decision.BAD_HEADER, ShareProtocol.decide(null, 1900, setOf("s1"), free))
        assertEquals(ShareProtocol.Decision.BAD_HEADER, ShareProtocol.decide(JSONObject().put("vc", 2000), 1900, setOf("s1"), free))
    }

    @Test fun shareSpaceNeedsTwoCopiesPlusMargin() {
        assertEquals(200L * 2 + 20L * 1024 * 1024, ShareProtocol.spaceNeeded(200))
        assertTrue(ShareProtocol.spaceNeeded(197_000_000) > 394_000_000)
    }

    @Test fun filePayloadPairsWithHeaderInEitherOrder() {
        // header first
        val a = ShareProtocol.Pairing<String>()
        assertNull(a.header(7)); assertEquals("f", a.file(7, "f")); assertEquals("f", a.get())
        // file first (the bug: the file arrived before the header and was dropped)
        val b = ShareProtocol.Pairing<String>()
        assertNull(b.file(7, "f")); assertEquals("f", b.header(7)); assertEquals("f", b.get())
        // unrelated payload is not taken
        val c = ShareProtocol.Pairing<String>()
        c.file(8, "x"); c.header(7); assertNull(c.get())
        c.clear(); assertNull(c.expected); assertNull(c.get())
    }

    @Test fun shareFileNameIsVersionedAndSafe() {
        assertEquals("ashgan-haram-1.13.2000.apk", ApkFile.name("1.13.2000"))
        assertEquals("ashgan-haram-app.apk", ApkFile.name(null))
        assertEquals("ashgan-haram-1.0_beta.apk", ApkFile.name("1.0 beta"))
    }

    @Test fun persistenceChecklistByAndroidVersion() {
        val old = Persistence.checklist(21, "samsung", false, false, false, false, false, false)
        assertEquals(listOf(Persistence.Item.SERVICE, Persistence.Item.AUTOSTART), old.map { it.item })
        val p8 = Persistence.checklist(26, "Google", true, false, false, false, false, false)
        assertEquals(listOf(Persistence.Item.SERVICE, Persistence.Item.BATTERY), p8.map { it.item })
        assertEquals(Persistence.Item.BATTERY, Persistence.next(p8))
        val a14 = Persistence.checklist(34, "Xiaomi", true, true, true, true, false, false)
        assertEquals(6, a14.size); assertFalse(Persistence.complete(a14)); assertEquals(Persistence.Item.AUTOSTART, Persistence.next(a14))
        val all = Persistence.checklist(34, "Xiaomi", true, true, true, true, false, true)
        assertTrue(Persistence.complete(all)); assertNull(Persistence.next(all))
        val restricted = Persistence.checklist(30, "Google", true, true, true, true, true, true)
        assertEquals(Persistence.Item.BG_RESTRICTION, Persistence.next(restricted))
    }

    @Test fun autostartTargetsCoverMajorBrands() {
        assertEquals("com.miui.securitycenter", OemAutostart.guide("Xiaomi").targets.first().pkg)
        assertEquals("com.miui.permcenter.autostart.AutoStartManagementActivity", OemAutostart.guide("POCO").targets.first().cls)
        listOf("samsung", "huawei", "oppo", "realme", "OnePlus", "vivo").forEach { assertTrue(it, OemAutostart.guide(it).targets.isNotEmpty()) }
        assertTrue(Persistence.hintFa("Redmi").contains("عاشقان حرم"))
    }

    @Test fun medicationKeepsGenericAndBoxPhotoAndOldDataStillLoads() {
        val m = Medication("id1", "Panadol", "500mg", listOf("08:00", "20:00"), generic = "Paracetamol", boxDoc = "doc9")
        val back = Medication.listFrom(Medication.listToJson(listOf(m))).single()
        assertEquals("Paracetamol", back.generic); assertEquals("doc9", back.boxDoc); assertEquals(2, back.perDay)
        val legacy = Medication.listFrom("""[{"id":"x","n":"A","d":"","t":["08:00"],"loc":true,"z":"Asia/Tehran"}]""").single()
        assertEquals("", legacy.generic); assertNull(legacy.boxDoc)
        assertEquals(2 * (14 + 3), MedCard.pillsNeeded(back.perDay, 14))
        assertTrue(MedCard.banned("استامینوفن کدئین")); assertTrue(MedCard.banned("Codeine phosphate")); assertFalse(MedCard.banned(back.generic))
        assertTrue(MedCard.arabicCard(back.generic, back.name, back.dose).startsWith("أحتاج هذا الدواء: Paracetamol"))
    }

    private fun src(rel: String) = listOf("src/main/java/ir/ashganharam/app/$rel", "app/src/main/java/ir/ashganharam/app/$rel").map(::File).first { it.exists() }.readText()

    @Test fun tentCardRemovedFromWalkScreenOthersKept() {
        val w = src("ui/screens/WalkScreens.kt")
        assertFalse(w.contains("برگرد به خیمه")); assertFalse(w.contains("setHome")); assertFalse(w.contains("جای تازه"))
        listOf("گام‌شمار", "هشدار جدا شدن از کاروان", "رادار گرم و سرد", "حضور و غیاب با یک لمس").forEach { assertTrue(it, w.contains(it)) }
        assertFalse(src("core/walk/WalkStore.kt").contains("fun setHome"))
    }

    @Test fun companionsIsTabAndServicesOnHome() {
        val root = src("ui/AppRoot.kt")
        assertTrue(root.contains("listOf<Route>(Route.Home, Route.MapR(), Route.Companions, Route.Quran, Route.Profile)"))
        val home = src("ui/screens/HomeScreen.kt")
        val i = home.indexOf("Route.CalendarR)"); val j = home.indexOf("Route.Border)"); val k = home.indexOf("Route.Services)"); val q = home.indexOf("Route.Quran)")
        assertTrue(i in 0 until j && j < k && k < q)
        assertFalse(home.contains("Route.Companions),"))
        assertFalse(home.contains("tent") && home.contains("Route.Tent"))
    }

    /** QA: every route string a notification opens is handled by the in-app router (or is "sos"/"fall"/"prayer", handled elsewhere). */
    @Test fun everyNotificationRouteIsHandled() {
        val root = listOf("src/main/java/ir/ashganharam/app", "app/src/main/java/ir/ashganharam/app").map(::File).first { it.isDirectory }
        val used = root.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            Regex("""EXTRA_ROUTE,\s*"([a-z]+)""").findAll(f.readText()).map { it.groupValues[1] }
        }.toSet() + "border"
        val router = src("ui/screens/EmergencyScreen.kt") + src("ui/AppRoot.kt") + src("MainActivity.kt") + src("ui/screens/SafetyScreens.kt") + src("ui/screens/PrayerScreens.kt")
        val unhandled = used.filter { r -> !router.contains("\"$r\"") && !router.contains("\"$r:\"") }
        assertTrue("unhandled: $unhandled", unhandled.isEmpty())
    }
}
