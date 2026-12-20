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
                Target("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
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
            listOf(Target("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.usage.CheckableAppListActivity"),
                Target("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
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

/**
 * v1.13 background-persistence checklist (owner request). Every item the app can grant itself is requested with the
 * system's own one-tap dialog; autostart cannot be read or set by any app, so it is confirmed by the user after the
 * flow lands on the exact maker page. Pure, unit-tested.
 */
object Persistence {
    enum class Item { SERVICE, NOTIFICATIONS, BATTERY, EXACT_ALARMS, BG_RESTRICTION, AUTOSTART }
    data class Status(val item: Item, val needed: Boolean, val done: Boolean)

    fun checklist(
        sdk: Int, manufacturer: String, serviceOn: Boolean, notificationsOk: Boolean, ignoringBattery: Boolean,
        exactAlarmsOk: Boolean, backgroundRestricted: Boolean, autostartConfirmed: Boolean,
    ): List<Status> = listOf(
        Status(Item.SERVICE, true, serviceOn),
        Status(Item.NOTIFICATIONS, sdk >= 33, sdk < 33 || notificationsOk),
        Status(Item.BATTERY, sdk >= 23, sdk < 23 || ignoringBattery),
        Status(Item.EXACT_ALARMS, sdk >= 31, sdk < 31 || exactAlarmsOk),
        Status(Item.BG_RESTRICTION, sdk >= 28, sdk < 28 || !backgroundRestricted),
        Status(Item.AUTOSTART, OemAutostart.brandKey(manufacturer) != "other", OemAutostart.brandKey(manufacturer) == "other" || autostartConfirmed),
    ).filter { it.needed }

    fun complete(l: List<Status>) = l.all { it.done }
    /** The next item to ask for, in the order the guided flow walks through them. */
    fun next(l: List<Status>) = l.firstOrNull { !it.done }?.item

    /** One-line hint shown (as a toast) on top of the maker's page. */
    fun hintFa(manufacturer: String) = when (OemAutostart.brandKey(manufacturer)) {
        "xiaomi" -> "در فهرست، کلید «عاشقان حرم» را روشن کنید."
        "huawei" -> "«عاشقان حرم» را روی مدیریت دستی بگذارید و هر سه کلید را روشن کنید."
        "oppo" -> "کلید «عاشقان حرم» را روشن کنید."
        "vivo" -> "«عاشقان حرم» را مجاز کنید."
        "samsung" -> "«عاشقان حرم» را از برنامه‌های خوابیده بیرون بیاورید."
        else -> "«عاشقان حرم» را روشن یا مجاز کنید."
    }
}
