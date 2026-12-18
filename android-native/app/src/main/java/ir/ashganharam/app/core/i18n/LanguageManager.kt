package ir.ashganharam.app.core.i18n

import android.content.Context
import android.content.res.Resources
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import ir.ashganharam.app.core.AppSettings

/**
 * Per-app language (Android 13+ system "App languages" page included) through AppCompat. The AppCompat locale list
 * is the source of truth; our own setting mirrors it so the choice is known before the first activity exists.
 */
object LanguageManager {
    fun systemTags(): List<String> {
        // ConfigurationCompat: LocaleList on Android 7+, the single Configuration.locale on Android 5–6.
        val ll = androidx.core.os.ConfigurationCompat.getLocales(Resources.getSystem().configuration)
        return (0 until ll.size()).mapNotNull { ll[it]?.toLanguageTag() }
    }

    fun currentChoice(settings: AppSettings): LangChoice {
        val app = AppCompatDelegate.getApplicationLocales()
        if (!app.isEmpty) return LangChoice.of(AppLang.ofTag(app[0]?.language)?.tag)
        return LangChoice.of(settings.langChoice.value)
    }

    /** Recomputes I18n.lang (call before any UI is built). */
    fun apply(settings: AppSettings) {
        I18n.lang = I18n.resolve(currentChoice(settings), systemTags())
    }

    /** Persists and applies a new choice; AppCompat recreates the activity with the new locale and direction. */
    fun set(c: Context, settings: AppSettings, choice: LangChoice) {
        settings.setLangChoice(choice.key)
        I18n.lang = I18n.resolve(choice, systemTags())
        AppCompatDelegate.setApplicationLocales(
            if (choice == LangChoice.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(choice.key)
        )
    }
}
