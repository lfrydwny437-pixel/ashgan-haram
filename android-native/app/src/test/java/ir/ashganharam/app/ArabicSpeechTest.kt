package ir.ashganharam.app

import ir.ashganharam.app.core.tts.SpeechLogic
import org.junit.Assert.*
import org.junit.Test

/** v1.19: Arabic TTS locale fallback, missing-voice detection, queue before init, text cleaning. */
class ArabicSpeechTest {
    @Test fun prefersIraqiThenFallsBack() {
        assertEquals(SpeechLogic.Pick("ar-IQ", SpeechLogic.Status.READY), SpeechLogic.pick { SpeechLogic.LANG_COUNTRY_AVAILABLE })
        val onlyGeneric = SpeechLogic.pick { if (it == "ar") SpeechLogic.LANG_AVAILABLE else SpeechLogic.LANG_NOT_SUPPORTED }
        assertEquals(SpeechLogic.Pick("ar", SpeechLogic.Status.READY), onlyGeneric)
        val samsung = SpeechLogic.pick { if (it == "ar-AE") SpeechLogic.LANG_COUNTRY_VAR_AVAILABLE else SpeechLogic.LANG_NOT_SUPPORTED }
        assertEquals("ar-AE", samsung.tag)
    }

    @Test fun missingDataIsReportedNotHidden() {
        val p = SpeechLogic.pick { if (it == "ar-SA") SpeechLogic.LANG_MISSING_DATA else SpeechLogic.LANG_NOT_SUPPORTED }
        assertEquals(SpeechLogic.Status.MISSING_DATA, p.status)
        assertEquals("ar-SA", p.tag)
        // a ready locale later in the chain wins over missing data earlier
        val q = SpeechLogic.pick { when (it) { "ar-IQ" -> SpeechLogic.LANG_MISSING_DATA; "ar" -> SpeechLogic.LANG_AVAILABLE; else -> SpeechLogic.LANG_NOT_SUPPORTED } }
        assertEquals(SpeechLogic.Status.READY, q.status)
        assertEquals(SpeechLogic.Status.NOT_SUPPORTED, SpeechLogic.pick { SpeechLogic.LANG_NOT_SUPPORTED }.status)
        assertEquals("engine throwing = not supported", SpeechLogic.Status.NOT_SUPPORTED, SpeechLogic.pick { throw IllegalStateException() }.status)
    }

    @Test fun setLanguageResult() {
        assertTrue(SpeechLogic.usable(SpeechLogic.LANG_AVAILABLE))
        assertFalse(SpeechLogic.usable(SpeechLogic.LANG_MISSING_DATA))
    }

    @Test fun queueBeforeInitKeepsLatestAndCaps() {
        val q = SpeechLogic.PendingQueue(cap = 2)
        q.add("a"); q.add("b"); q.add("a"); q.add("c")
        assertEquals(listOf("a", "c"), q.drain())
        assertEquals(0, q.size())
    }

    @Test fun cleanKeepsHarakatAndDropsTatweel() {
        val s = SpeechLogic.clean("  أُرِيدُ\u0640\u0640 طَبِيبَة\u0007 ")
        assertEquals("أُرِيدُ طَبِيبَة", s)
        assertEquals(3900, SpeechLogic.clean("ب".repeat(5000)).length)
        assertTrue(SpeechLogic.isArabic("وين الحمّام؟"))
        assertFalse(SpeechLogic.isArabic("Where is"))
    }
}
