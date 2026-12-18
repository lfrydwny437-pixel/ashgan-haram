package ir.ashganharam.app.core.i18n

import java.util.Locale

/**
 * App languages. Persian is the default and the fallback. Quran, adhkar and ziyarat texts are never translated:
 * they are shown in their original Arabic whatever the UI language is.
 */
enum class AppLang(val tag: String, val rtl: Boolean, val nativeName: String) {
    FA("fa", true, "فارسی"),
    AR("ar", true, "العربية"),
    EN("en", false, "English");

    companion object {
        fun ofTag(tag: String?): AppLang? = entries.firstOrNull { it.tag == tag?.lowercase()?.substringBefore('-')?.substringBefore('_') }
    }
}

/** What the user picked in Settings: follow the phone, or one fixed language. */
enum class LangChoice(val key: String) {
    SYSTEM("system"), FA("fa"), AR("ar"), EN("en");
    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: SYSTEM }
}

object I18n {
    /**
     * The language the UI uses: an explicit choice wins; otherwise the phone's language when it is one we support
     * (Persian, Arabic, English); anything else falls back to Persian.
     */
    fun resolve(choice: LangChoice, systemLanguageTags: List<String>): AppLang = when (choice) {
        LangChoice.FA -> AppLang.FA
        LangChoice.AR -> AppLang.AR
        LangChoice.EN -> AppLang.EN
        LangChoice.SYSTEM -> systemLanguageTags.firstNotNullOfOrNull { AppLang.ofTag(it) } ?: AppLang.FA
    }

    @Volatile var lang: AppLang = AppLang.FA

    val locale: Locale get() = Locale.forLanguageTag(lang.tag)

    /** Digits in the script of the current language (Persian ۰-۹, Arabic-Indic ٠-٩, Latin 0-9). */
    fun digits(s: String, l: AppLang = lang): String = when (l) {
        AppLang.EN -> s
        AppLang.FA -> buildString { s.forEach { c -> append(if (c in '0'..'9') ('۰' + (c - '0')) else c) } }
        AppLang.AR -> buildString { s.forEach { c -> append(if (c in '0'..'9') ('٠' + (c - '0')) else c) } }
    }
}

/** One UI string in the three languages. Arguments are evaluated eagerly (they are plain literals/templates). */
fun tr(fa: String, ar: String, en: String): String = when (I18n.lang) {
    AppLang.FA -> fa
    AppLang.AR -> ar
    AppLang.EN -> en
}
