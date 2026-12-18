package ir.ashganharam.app

import ir.ashganharam.app.core.IraqArea
import ir.ashganharam.app.core.abuse.Abuse
import ir.ashganharam.app.core.i18n.AppLang
import ir.ashganharam.app.core.i18n.I18n
import ir.ashganharam.app.core.i18n.LangChoice
import ir.ashganharam.app.core.routing.Directions
import ir.ashganharam.app.core.routing.NavProgress
import ir.ashganharam.app.core.routing.StepType
import ir.ashganharam.app.core.search.SearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IraqLogicTest {
    // ---------------------------------------------------------------- in / out of Iraq
    @Test fun karbalaNajafBaghdadBasraAreInside() {
        assertEquals(IraqArea.Where.INSIDE, IraqArea.classify(32.6168, 44.0341))
        assertEquals(IraqArea.Where.INSIDE, IraqArea.classify(31.9958, 44.3146))
        assertEquals(IraqArea.Where.INSIDE, IraqArea.classify(33.3152, 44.3661))
        assertEquals(IraqArea.Where.INSIDE, IraqArea.classify(30.5085, 47.7804))
    }

    @Test fun iranKuwaitSyriaAreOutside() {
        assertEquals(IraqArea.Where.OUTSIDE, IraqArea.classify(35.6892, 51.3890))   // Tehran
        assertEquals(IraqArea.Where.OUTSIDE, IraqArea.classify(36.2605, 59.6168))   // Mashhad
        assertEquals(IraqArea.Where.OUTSIDE, IraqArea.classify(29.3759, 47.9774))   // Kuwait City
        assertEquals(IraqArea.Where.OUTSIDE, IraqArea.classify(33.5138, 36.2765))   // Damascus
        assertEquals(IraqArea.Where.OUTSIDE, IraqArea.classify(31.3183, 48.6706))   // Ahvaz (Iran, inside the bounding box)
    }

    @Test fun borderCrossingsAreNearBorder() {
        // Mehran / Zurbatiyah crossing and Shalamcheh: within 2 km of the border.
        assertEquals(IraqArea.Where.NEAR_BORDER, IraqArea.classify(33.1110, 46.0850, 50.0))
        assertEquals(IraqArea.Where.NEAR_BORDER, IraqArea.classify(30.4983, 48.0280, 50.0))
    }

    // ---------------------------------------------------------------- directions + follow-me
    private fun lshape(): List<DoubleArray> = listOf(
        doubleArrayOf(32.6000, 44.0000), doubleArrayOf(32.6010, 44.0000), doubleArrayOf(32.6020, 44.0000),  // north 222 m
        doubleArrayOf(32.6020, 44.0012), doubleArrayOf(32.6020, 44.0024),                                   // then east 225 m
    )

    @Test fun lShapeIsDepartThenRightThenArrive() {
        val s = Directions.steps(lshape())
        assertEquals(listOf(StepType.DEPART, StepType.RIGHT, StepType.ARRIVE), s.map { it.type })
        assertTrue(s[0].distanceM in 200.0..240.0)
        assertTrue(s[1].distanceM in 200.0..240.0)
    }

    @Test fun turnClassification() {
        assertEquals(StepType.CONTINUE, Directions.classify(10.0))
        assertEquals(StepType.SLIGHT_LEFT, Directions.classify(-45.0))
        assertEquals(StepType.RIGHT, Directions.classify(90.0))
        assertEquals(StepType.SHARP_LEFT, Directions.classify(-150.0))
        assertEquals(StepType.U_TURN, Directions.classify(178.0))
        assertEquals(-170.0, Directions.norm(190.0), 1e-9)
    }

    @Test fun followMeProgressAndOffRoute() {
        val pts = lshape(); val steps = Directions.steps(pts)
        val p = NavProgress.of(pts, steps, 32.6005, 44.0000)          // on the first leg
        assertFalse(p.offRoute)
        assertTrue("remaining ${p.remainingM}", p.remainingM in 350.0..420.0)
        assertTrue(p.toNextStepM in 140.0..190.0)
        val off = NavProgress.of(pts, steps, 32.6005, 44.0020)        // ~190 m east of the first leg
        assertTrue(off.offRoute)
        assertTrue(NavProgress.of(pts, steps, 32.6020, 44.0024).arrived)
    }

    // ---------------------------------------------------------------- search
    private fun idx() = SearchIndex.load(
        """
        religious	3261640	4403240	مرقد الإمام الحسين|Imam Husayn Shrine
        religious	3261720	4403580	مرقد العباس|Al-Abbas Shrine
        medical	3260000	4402000	مستشفى الحسين التعليمي|Al-Husayn Teaching Hospital
        city	3331520	4436610	بغداد|Baghdad
        street	3262000	4404000	شارع الجمهورية
        """.trimIndent().byteInputStream(),
        listOf(SearchIndex.Companion.Extra("holy", 31.9958, 44.3146, listOf("حرم امیرالمؤمنین (ع)", "مرقد أمير المؤمنين", "Imam Ali Shrine"))),
    )

    @Test fun persianQueryFindsArabicNames() {
        val i = idx()
        assertEquals("مرقد الإمام الحسين", i.search("حرم امام حسین").first().name)       // حرم → مرقد, ی/ي, ه/ة
        assertEquals("مستشفى الحسين التعليمي", i.search("بیمارستان حسین").first().name)   // بیمارستان → مستشفی
        assertEquals("بغداد", i.search("baghdad").first().name)
        assertEquals("شارع الجمهورية", i.search("خیابان جمهوریه").first().name)
        assertEquals("holy", i.search("امیرالمومنین").first().kind)
        assertTrue(i.search("xyzqq").isEmpty())
    }

    @Test fun normalizationUnifiesLettersAndDigits() {
        assertEquals(SearchIndex.normalize("كربلاء"), SearchIndex.normalize("کربلاء"))
        assertEquals("عمود 1200", SearchIndex.normalize("عمود ۱۲۰۰"))
        assertEquals(SearchIndex.normalize("الحسين"), SearchIndex.normalize("الحسین"))
    }

    @Test fun realIndexLoadsAndFindsKarbala() {
        val f = File("src/main/assets/search/search-index.tsv")
        val i = f.inputStream().use { SearchIndex.load(it) }
        assertTrue(i.size > 100_000)
        assertTrue(i.search("کربلا").isNotEmpty())
    }

    // ---------------------------------------------------------------- report / block
    private fun r(k: String, reason: Abuse.Reason = Abuse.Reason.FAKE) = Abuse.Report(k, Abuse.TargetType.MAWKIB, "mawkib-123456", reason, 1L)

    @Test fun threeDistinctReportersHideBehindWarning() {
        val v = Abuse.verdict(Abuse.TargetType.MAWKIB, "mawkib-123456", "owner", listOf(r("a"), r("a"), r("b")), emptySet())
        assertEquals(Abuse.Visibility.REPORTED, v.visibility)
        assertEquals(2, v.distinctReporters)
        val v3 = Abuse.verdict(Abuse.TargetType.MAWKIB, "mawkib-123456", "owner", listOf(r("a"), r("b"), r("c", Abuse.Reason.SPAM)), emptySet())
        assertEquals(Abuse.Visibility.HIDDEN_WARNING, v3.visibility)
        assertEquals(Abuse.Reason.FAKE, v3.topReason)
    }

    @Test fun authorReportsDoNotCountAndBlockWins() {
        val v = Abuse.verdict(Abuse.TargetType.MAWKIB, "mawkib-123456", "owner", listOf(r("owner"), r("a"), r("b")), emptySet())
        assertEquals(2, v.distinctReporters)
        assertEquals(Abuse.Visibility.BLOCKED, Abuse.verdict(Abuse.TargetType.MAWKIB, "mawkib-123456", "owner", emptyList(), setOf("owner")).visibility)
        assertFalse(Abuse.valid("nope", "mawkib-123456", 0, 0))
        assertFalse(Abuse.valid("mawkib", "short", 0, 0))
        assertFalse(Abuse.valid("mawkib", "mawkib-123456", 3_600_000, 0))  // from the future
    }

    // ---------------------------------------------------------------- language
    @Test fun languageResolution() {
        assertEquals(AppLang.AR, I18n.resolve(LangChoice.SYSTEM, listOf("ar-IQ", "en")))
        assertEquals(AppLang.EN, I18n.resolve(LangChoice.SYSTEM, listOf("de-DE", "en-US")))
        assertEquals(AppLang.FA, I18n.resolve(LangChoice.SYSTEM, listOf("de-DE", "tr")))
        assertEquals(AppLang.FA, I18n.resolve(LangChoice.FA, listOf("en")))
        assertEquals("۱۲", I18n.digits("12", AppLang.FA))
        assertEquals("١٢", I18n.digits("12", AppLang.AR))
    }
}
