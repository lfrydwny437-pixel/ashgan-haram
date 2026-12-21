package ir.ashganharam.app.core.tts

/**
 * v1.19 Arabic speech: pure rules (unit-tested in ArabicSpeechTest). The Android side is ArabicTts (ui/screens).
 *
 * Why audio was silent before: (1) targetSdk 35 hides TTS engines unless the manifest declares the
 * TTS_SERVICE <queries> entry, so TextToSpeech never bound; (2) the init callback read `tts` before the constructor
 * had returned (some engines call onInit synchronously) and decided "no Arabic"; (3) only Locale("ar") was tried and
 * LANG_MISSING_DATA was treated as "unavailable"; (4) the speak button was simply hidden — a silent failure.
 */
object SpeechLogic {
    /** Engines name Arabic differently (Google: ar / ar-XA, Samsung: ar-AE, others ar-SA or ar-EG). Iraqi first. */
    val ARABIC_CHAIN = listOf("ar-IQ", "ar-SA", "ar-AE", "ar-EG", "ar-XA", "ar")

    /** TextToSpeech.isLanguageAvailable results. */
    const val LANG_COUNTRY_VAR_AVAILABLE = 2
    const val LANG_COUNTRY_AVAILABLE = 1
    const val LANG_AVAILABLE = 0
    const val LANG_MISSING_DATA = -1
    const val LANG_NOT_SUPPORTED = -2

    enum class Status { INITIALIZING, READY, MISSING_DATA, NOT_SUPPORTED, NO_ENGINE, ERROR }

    data class Pick(val tag: String?, val status: Status)

    /**
     * First locale of the chain the engine can speak now. When none is ready but one only lacks its voice data,
     * the answer is MISSING_DATA (the user can install it); otherwise NOT_SUPPORTED.
     */
    fun pick(availability: (String) -> Int): Pick {
        var missing: String? = null
        for (tag in ARABIC_CHAIN) {
            val r = runCatching { availability(tag) }.getOrDefault(LANG_NOT_SUPPORTED)
            if (r >= LANG_AVAILABLE) return Pick(tag, Status.READY)
            if (r == LANG_MISSING_DATA && missing == null) missing = tag
        }
        return if (missing != null) Pick(missing, Status.MISSING_DATA) else Pick(null, Status.NOT_SUPPORTED)
    }

    /** setLanguage's result: a negative value means the voice cannot actually be used. */
    fun usable(setLanguageResult: Int) = setLanguageResult >= LANG_AVAILABLE

    /** Text sent to the engine: control characters removed, tatweel removed, length capped (engines reject > 4000). */
    fun clean(text: String, max: Int = 3900): String = text.replace(Regex("[\\p{Cntrl}&&[^\\n]]"), " ").replace("\u0640", "").trim().take(max)

    /**
     * Requests made before the engine was ready are queued (latest wins for the same text, at most [cap]) and spoken
     * once it is; nothing is dropped silently.
     */
    class PendingQueue(private val cap: Int = 3) {
        private val q = ArrayDeque<String>()
        @Synchronized fun add(text: String) { q.remove(text); q.addLast(text); while (q.size > cap) q.removeFirst() }
        @Synchronized fun drain(): List<String> = q.toList().also { q.clear() }
        @Synchronized fun size() = q.size
    }

    /** True when the string contains Arabic letters or harakat (used to force RTL and the Arabic font). */
    fun isArabic(s: String) = s.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' || it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }
}
