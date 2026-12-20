package ir.ashganharam.app

import ir.ashganharam.app.core.feedback.Feedback
import ir.ashganharam.app.core.i18n.AppLang
import ir.ashganharam.app.core.i18n.I18n
import ir.ashganharam.app.core.i18n.LangChoice
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.URLDecoder

/** v1.14: Iraq outreach & feedback. */
class V114Test {
    private val env = Feedback.Env("1.14.2100", 34, "Xiaomi 23129RN51X", "ar")
    private fun item(text: String = "الخريطة ممتازة\nلكن البحث بطيء", stars: Int = 4, shot: String? = null) =
        Feedback.Item("abc", 1_700_000_000_000, stars, "map", text, shot)

    @Test fun persianIsTheDefaultOnEveryPhoneAndArabicStaysAnOption() {
        // Owner 2026-12-20: no automatic switch by device locale; Persian unless the user picks another language.
        assertEquals(LangChoice.FA, LangChoice.of(null)); assertEquals(LangChoice.FA, LangChoice.of("garbage"))
        assertEquals(AppLang.FA, I18n.resolve(LangChoice.of(null), listOf("ar-IQ")))
        assertEquals(AppLang.AR, I18n.resolve(LangChoice.AR, listOf("fa-IR")))
        assertEquals(AppLang.EN, I18n.resolve(LangChoice.EN, listOf("ar-IQ")))
        val settings = listOf("src/main/java/ir/ashganharam/app/core/AppSettings.kt", "app/src/main/java/ir/ashganharam/app/core/AppSettings.kt").map(::File).first { it.exists() }.readText()
        assertTrue(settings.contains("prefs.getString(\"lang_choice\", \"fa\")"))
    }

    @Test fun issueUrlIsPrefilledAndDecodable() {
        val u = Feedback.issueUrl(item(), env)
        assertTrue(u.startsWith("https://github.com/lfrydwny437-pixel/ashgan-haram/issues/new?labels=feedback&title="))
        val body = URLDecoder.decode(u.substringAfter("&body="), "UTF-8")
        assertTrue(body.contains("**Rating:** 4/5")); assertTrue(body.contains("الخريطة ممتازة")); assertTrue(body.contains("1.14.2100"))
        val title = URLDecoder.decode(u.substringAfter("&title=").substringBefore("&body="), "UTF-8")
        assertEquals("[feedback/map] ★★★★ الخريطة ممتازة", title)
        assertFalse(u.contains(" "))
    }

    @Test fun longFeedbackIsShortenedUnderTheUrlLimit() {
        val u = Feedback.issueUrl(item("ب".repeat(4000)), env)
        assertTrue(u.length <= Feedback.MAX_URL)
        assertTrue(URLDecoder.decode(u.substringAfter("&body="), "UTF-8").endsWith("…"))
    }

    @Test fun screenshotNoteOnlyWhenAttached() {
        assertFalse(Feedback.body(item(), env).contains("screenshot"))
        assertTrue(Feedback.body(item(shot = "s.jpg"), env).contains("screenshot"))
    }

    @Test fun validationAndJsonRoundTrip() {
        assertFalse(Feedback.valid(0, "map", "x")); assertTrue(Feedback.valid(3, "map", "")); assertFalse(Feedback.valid(3, "nope", "x"))
        assertFalse(Feedback.valid(5, "bug", "x".repeat(4001)))
        val i = item(shot = "s.jpg").copy(sentAtMs = 5)
        assertEquals(i, Feedback.Item.from(i.toJson())); assertFalse(i.queued); assertTrue(item().queued)
    }

    @Test fun gentlePromptOnlyAfterThreeDaysAndOnce() {
        val day = 24L * 3600_000
        assertFalse(Feedback.shouldPrompt(1000, 1000 + 2 * day, false))
        assertTrue(Feedback.shouldPrompt(1000, 1000 + 3 * day, false))
        assertFalse(Feedback.shouldPrompt(1000, 1000 + 9 * day, true))
        assertFalse(Feedback.shouldPrompt(0, 9 * day, false))
    }

    @Test fun outreachDocsExistAndAreDrafts() {
        val dir = listOf("../docs/outreach", "../../docs/outreach", "docs/outreach").map(::File).first { it.isDirectory }
        listOf("README_AR.md", "social_posts_ar.md", "feedback_form_ar.md", "flyer_A5_ar.pdf").forEach { assertTrue(it, File(dir, it).exists()) }
        assertTrue(File(dir, "social_posts_ar.md").readText().contains("موافقة"))
        assertTrue(File(dir, "flyer_A5_ar.pdf").readBytes().take(4).toByteArray().decodeToString() == "%PDF")
    }

    private fun mainFile(rel: String) = listOf("src/main/$rel", "app/src/main/$rel").map(::File).first { it.exists() }.readText()

    @Test fun watchdogRestartsOnlyWhenWantedStoppedAndUnlocked() {
        assertTrue(ir.ashganharam.app.service.Persist.shouldRestart(wanted = true, running = false, userUnlocked = true))
        assertFalse(ir.ashganharam.app.service.Persist.shouldRestart(true, true, true))
        assertFalse(ir.ashganharam.app.service.Persist.shouldRestart(false, false, true))   // user turned it off
        assertFalse(ir.ashganharam.app.service.Persist.shouldRestart(true, false, false))   // direct boot, still locked
        assertEquals(15L * 60 * 1000, ir.ashganharam.app.service.Persist.PERIOD_MS)
    }

    @Test fun autostartHintOnlyWhenKnownOffAndOnlyOnce() {
        val a = ir.ashganharam.app.service.AutostartState
        assertTrue(a.shouldOfferOnce(false, false))
        assertFalse(a.shouldOfferOnce(false, true))   // never nag again
        assertFalse(a.shouldOfferOnce(true, false))
        assertFalse(a.shouldOfferOnce(null, false))   // unknown maker state: never faked
    }

    @Test fun manifestAndServiceWiring() {
        val m = mainFile("AndroidManifest.xml")
        listOf("BOOT_COMPLETED", "LOCKED_BOOT_COMPLETED", "MY_PACKAGE_REPLACED", "android.intent.action.QUICKBOOT_POWERON", ".service.WatchdogReceiver",
            "android:foregroundServiceType=\"connectedDevice|location\"", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "SCHEDULE_EXACT_ALARM").forEach { assertTrue(it, m.contains(it)) }
        assertTrue(Regex("BootReceiver\"[^>]*directBootAware=\"true\"").containsMatchIn(m))
        val svc = mainFile("java/ir/ashganharam/app/service/MeshForegroundService.kt")
        assertTrue(svc.contains("return START_STICKY")); assertTrue(svc.contains("override fun onTaskRemoved"))
        val keys = mainFile("java/ir/ashganharam/app/core/SettingKeys.kt")
        assertTrue(keys.contains("default true since v1.14"))
        val src = File(listOf("src/main/java", "app/src/main/java").first { File(it).isDirectory }).walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        assertFalse("background service must default to on everywhere", src.contains("Keys.BG_SERVICE, false"))
        // First run: no explanation screen before the system dialog.
        val root = mainFile("java/ir/ashganharam/app/ui/AppRoot.kt")
        assertFalse(root.contains("nav.go(Route.OemGuide)"))
        assertTrue(mainFile("java/ir/ashganharam/app/ui/screens/FirstRunPersistence.kt").contains("batteryOptimizationIntent"))
    }
}
