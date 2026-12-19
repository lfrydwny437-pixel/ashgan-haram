package ir.ashganharam.app.core.mesh2

/**
 * Manufacturer screens that let a background app keep running (roadmap §3.11). Aggressive battery managers of these
 * brands are the biggest cause of a dead mesh. Pure mapping, unit-tested; the UI tries each component in order and
 * falls back to the app's own settings page.
 */
object OemAutostart {
    data class Target(val pkg: String, val cls: String)
    data class Guide(val brandFa: String, val steps: List<String>, val targets: List<Target>)

    fun brandKey(manufacturer: String): String = when (manufacturer.lowercase().trim()) {
        "xiaomi", "redmi", "poco" -> "xiaomi"
        "huawei", "honor" -> "huawei"
        "oppo", "realme", "oneplus" -> "oppo"
        "vivo", "iqoo" -> "vivo"
        "samsung" -> "samsung"
        "asus" -> "asus"
        "letv", "leeco" -> "letv"
        "meizu" -> "meizu"
        "tecno", "infinix", "itel" -> "transsion"
        else -> "other"
    }

    fun guide(manufacturer: String): Guide = when (brandKey(manufacturer)) {
        "xiaomi" -> Guide("شیائومی / ردمی / پوکو", listOf(
            "در صفحهٔ «اجرای خودکار» (Autostart)، «عاشقان حرم» را روشن کنید.",
            "تنظیمات ← برنامه‌ها ← عاشقان حرم ← صرفه‌جویی باتری ← «بدون محدودیت».",
            "در فهرست برنامه‌های اخیر، کارت برنامه را پایین بکشید تا قفل شود."),
            listOf(Target("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                Target("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")))
        "huawei" -> Guide("هواوی / آنر", listOf(
            "در «راه‌اندازی برنامه» (App launch)، عاشقان حرم را روی «مدیریت دستی» بگذارید و هر سه گزینه را روشن کنید.",
            "باتری ← «برنامه‌های محافظت‌شده»: عاشقان حرم را روشن کنید (نسخه‌های قدیمی‌تر)."),
            listOf(Target("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                Target("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
                Target("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity")))
        "oppo" -> Guide("اوپو / ریلمی / وان‌پلاس", listOf(
            "در «مدیریت شروع خودکار»، عاشقان حرم را روشن کنید.",
            "تنظیمات ← باتری ← عاشقان حرم ← «اجازهٔ فعالیت در پس‌زمینه»."),
            listOf(Target("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                Target("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                Target("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                Target("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")))
        "vivo" -> Guide("ویوو / iQOO", listOf(
            "در «مدیریت برنامه‌های پس‌زمینه»، عاشقان حرم را مجاز کنید.",
            "«مصرف بالای باتری در پس‌زمینه» را برای عاشقان حرم روشن کنید."),
            listOf(Target("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                Target("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                Target("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")))
        "samsung" -> Guide("سامسونگ", listOf(
            "تنظیمات ← نگهداری دستگاه ← باتری ← محدودیت‌های پس‌زمینه: عاشقان حرم نباید در «برنامه‌های خوابیده» یا «خواب عمیق» باشد.",
            "آن را به «برنامه‌هایی که هرگز نمی‌خوابند» اضافه کنید."),
            listOf(Target("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
                Target("com.samsung.android.sm", "com.samsung.android.sm.battery.ui.BatteryActivity")))
        "asus" -> Guide("ایسوس", listOf("در «Mobile Manager» ← «Auto-start manager»، عاشقان حرم را مجاز کنید."),
            listOf(Target("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
                Target("com.asus.mobilemanager", "com.asus.mobilemanager.entry.FunctionActivity")))
        "letv" -> Guide("LeEco", listOf("در «مدیریت شروع خودکار»، عاشقان حرم را مجاز کنید."),
            listOf(Target("com.letv.android.letvsafe", "com.letv.android.letvsafe.AutobootManageActivity")))
        "meizu" -> Guide("میزو", listOf("در «Security» ← «Permissions» ← «Background management»، عاشقان حرم را مجاز کنید."),
            listOf(Target("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity")))
        "transsion" -> Guide("تکنو / اینفینیکس / آیتل", listOf("در «Phone Master» ← «Auto-start management»، عاشقان حرم را روشن کنید."),
            listOf(Target("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity")))
        else -> Guide("سایر گوشی‌ها", listOf("تنظیمات ← برنامه‌ها ← عاشقان حرم ← باتری ← «بدون محدودیت»."), emptyList())
    }
}
