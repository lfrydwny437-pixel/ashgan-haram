package ir.ashganharam.app

import ir.ashganharam.app.core.Emoji3D
import ir.ashganharam.app.core.care.*
import ir.ashganharam.app.core.mesh2.Prio
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** v1.15: no plain emoji left + pilgrim problems N8–N13. */
class V115Test {
    private val root = listOf("src/main/java/ir/ashganharam/app", "app/src/main/java/ir/ashganharam/app").map(::File).first { it.isDirectory }
    private val pictographic = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{26FF}\\x{2705}\\x{2744}\\x{274C}\\x{2B50}\\x{FE0F}]")

    @Test fun noPlainEmojiInAppStrings() {
        // Code comments may mention emoji; strings shown to the user may not. Emoji3D itself maps legacy emoji; Feedback's GitHub title keeps ★.
        val offenders = root.walkTopDown().filter { it.extension == "kt" && it.name != "Emoji3D.kt" && it.name != "Feedback.kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l -> val t = l.trim(); if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) null else if (pictographic.containsMatchIn(l)) "${f.name}:${i + 1}" else null }
        }.toList()
        assertTrue("plain emoji left: $offenders", offenders.isEmpty())
    }

    @Test fun legacyEmojiBecomesA3dIcon() {
        val (icon, rest) = Emoji3D.split("📍 محل قرار کاروان: موکب")
        assertEquals(R.drawable.ic3d_round_pushpin, icon); assertEquals("محل قرار کاروان: موکب", rest)
        assertEquals(R.drawable.ic3d_warning, Emoji3D.split("⚠️ از محل قرار دور شدم").first)
        assertEquals(R.drawable.ic3d_people_hugging, Emoji3D.split("👨‍👩‍👧 خانواده").first)
        assertNull(Emoji3D.split("سلام").first)
        assertEquals("داغ ", Emoji3D.strip("داغ 🔥"))
        assertFalse(Emoji3D.hasEmoji(Emoji3D.strip("✅ رسیدم ❄️")))
    }

    @Test fun cycleAveragesAndPrediction() {
        val l = listOf(Cycle.Entry(100, 105), Cycle.Entry(128, 132), Cycle.Entry(157, 162))
        assertEquals(29, Cycle.averageCycle(l)); assertEquals(6, Cycle.averageLength(l))
        assertEquals(186L, Cycle.nextStart(l))
        assertTrue(Cycle.overlapsTrip(l, 180, 190)); assertFalse(Cycle.overlapsTrip(l, 200, 210))
        assertNull(Cycle.nextStart(listOf(Cycle.Entry(100, null))))
        assertEquals(l, Cycle.listFrom(Cycle.listToJson(l.reversed())))
        // implausible gaps (missed months) are ignored
        assertEquals(28, Cycle.averageCycle(listOf(Cycle.Entry(0, 4), Cycle.Entry(28, 32), Cycle.Entry(120, 124))))
    }

    @Test fun sectionPinIsHashedAndChecked() {
        assertTrue(SectionPin.valid("1234")); assertFalse(SectionPin.valid("12a4")); assertFalse(SectionPin.valid("123"))
        val salt = ByteArray(16) { it.toByte() }
        val h = SectionPin.hash("2580", salt, 1000)
        assertTrue(java.security.MessageDigest.isEqual(h, SectionPin.hash("2580", salt, 1000)))
        assertFalse(java.security.MessageDigest.isEqual(h, SectionPin.hash("2581", salt, 1000)))
    }

    @Test fun pictureBoardHasSixGroupsAndEnoughCards() {
        assertTrue(AacCards.all.size in 40..60)
        Aac.Group.entries.forEach { g -> assertTrue("$g", AacCards.of(g).size >= 6) }
        assertEquals(AacCards.all.size, AacCards.all.map { it.id }.toSet().size)
        assertTrue(AacCards.all.all { it.fa.isNotBlank() && it.ar.isNotBlank() && it.en.isNotBlank() })
    }

    @Test fun foodTimerAndOrsFollowSources() {
        assertEquals(1_000L + 3_600_000L, FoodSafety.dueAt(1_000L))
        assertEquals(30L, FoodSafety.minutesLeft(0, 30 * 60_000L))
        assertEquals(50 to 100, FoodSafety.orsPerStool(FoodSafety.Age.UNDER2))
        assertEquals(100 to 200, FoodSafety.orsPerStool(FoodSafety.Age.TWO_TO_TEN))
        assertEquals(2000, FoodSafety.orsPerDayMl(FoodSafety.Age.OVER10))
        assertEquals(150..300, FoodSafety.orsSoFarMl(FoodSafety.Age.UNDER2, 3))
        assertEquals(2, FoodSafety.sachetsPerDay(FoodSafety.Age.OVER10)); assertEquals(1, FoodSafety.sachetsPerDay(FoodSafety.Age.UNDER2))
    }

    @Test fun coolWalkOnlyWalksBetweenMaghribAndSunrise() {
        val h = 3_600_000L
        val now = 0L
        val nights = (0 until 3).map { d -> (d * 24 + 18) * h to (d * 24 + 29) * h }   // maghrib 18:00, sunrise 05:00
        val p = CoolWalk.plan(70.8, 3.5, now, 4 * 24 * h, nights, maxHoursPerNight = 7.0)
        assertTrue(p.feasible); assertEquals(70.8, p.totalKm, 0.01)
        p.legs.forEachIndexed { i, l ->
            assertTrue(l.startMs >= (i * 24 + 17) * h)                 // not before maghrib − 1 h
            assertTrue(l.endMs <= (i * 24 + 30) * h)                   // not after sunrise + 1 h
            assertTrue(l.km <= 7.0 * 3.5 + 0.01)
        }
        val short = CoolWalk.plan(200.0, 3.0, now, 2 * 24 * h, nights.take(2))
        assertFalse(short.feasible); assertTrue(short.shortKm > 0)
        assertEquals(70.75, CoolWalk.kmBetweenPoles(1, 1416), 0.001)
    }

    @Test fun accessAndAssistPayloadsAreValidated() {
        assertTrue(AccessPoint.valid(JSONObject().put("ty", "wc_lend").put("lat", 32.5).put("lon", 44.1)))
        assertFalse(AccessPoint.valid(JSONObject().put("ty", "spam").put("lat", 32.5).put("lon", 44.1)))
        assertFalse(AccessPoint.valid(JSONObject().put("ty", "women").put("lat", 51.5).put("lon", -0.1)))
        assertTrue(Assist.valid(JSONObject().put("k", "push").put("note", "عمود ۸۲۰")))
        assertFalse(Assist.valid(JSONObject().put("k", "push").put("note", "x".repeat(201))))
        assertTrue(Assist.actValid(JSONObject().put("act", "claim").put("aid", "a".repeat(20))))
        // only the requester closes; the latest other signer that claimed is the helper
        val s = Assist.state("req", listOf(Triple("v1", "claim", 1L), Triple("v2", "claim", 2L), Triple("v1", "close", 3L)))
        assertFalse(s.closed); assertEquals("v2", s.helper)
        assertTrue(Assist.state("req", listOf(Triple("req", "close", 5L))).closed)
        assertTrue(Assist.shouldNotify(true, 2_500.0)); assertFalse(Assist.shouldNotify(true, 4_000.0)); assertFalse(Assist.shouldNotify(false, 10.0))
        assertEquals(Prio.P2, Prio.of("assist")); assertEquals(Prio.P2, Prio.of("assist-act")); assertEquals(Prio.P3, Prio.of("access"))
    }

    @Test fun imeiCheckDigit() {
        assertTrue(DeviceIds.imeiValid("490154203237518"))
        assertFalse(DeviceIds.imeiValid("490154203237519")); assertFalse(DeviceIds.imeiValid("49015420323751"))
    }

    @Test fun stolenPhoneFlowIsWired() {
        val svc = File(root, "mesh/CaravanService.kt").readText()
        assertTrue(svc.contains("suspend fun markStolen") && svc.contains("removeMember(gid, memberKey)") && svc.contains("\"stlr\""))
        val ui = File(root, "ui/screens/CaravanScreens.kt").readText()
        assertTrue(ui.contains("app.caravan.markStolen(") && ui.contains("app.caravan.reportStolen("))
        val mesh = File(root, "mesh/MeshManager.kt").readText()
        assertTrue(mesh.contains("ACCESS -> ir.ashganharam.app.core.care.AccessPoint.valid(p)") && mesh.contains("ASSIST_ACT -> ir.ashganharam.app.core.care.Assist.actValid(p)"))
    }
}
