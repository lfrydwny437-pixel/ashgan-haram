package ir.ashganharam.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.BuildConfigInfo
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Bootstrap
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.core.i18n.LangChoice
import ir.ashganharam.app.core.i18n.LanguageManager
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.perf.PerfMonitor
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.service.MeshForegroundService
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.delay
import java.io.File

// ------------------------------------------------------------------ building blocks

/** A rounded black section with a gold title, like iOS grouped settings. */
@Composable
fun SettingsGroup(title: String, index: Int = 0, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().enterStagger(index)) {
        Text(title, color = Ash.Gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 6.dp, top = 4.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(22.dp))
                .animateContentSize(),
            content = content,
        )
    }
}

@Composable
private fun RowIcon(icon: Int?) {
    if (icon != null) Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Ash.Elevated), contentAlignment = Alignment.Center) { Icon3D(icon, 26.dp) }
    else Spacer(Modifier.width(4.dp))
}

@Composable
fun SettingsRow(title: String, subtitle: String? = null, icon: Int? = null, value: String? = null, titleColor: Color = Ash.Cream, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick, RoundedCornerShape(18.dp)) else Modifier).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        }
        if (value != null) Text(value, color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
        if (onClick != null) Text(" ‹", color = Ash.Muted, fontSize = 20.sp)
    }
}

@Composable
fun SettingsSwitch(title: String, subtitle: String?, checked: Boolean, icon: Int? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable({ onChange(!checked) }, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Gold, checkedThumbColor = Ash.Bg, uncheckedTrackColor = Ash.Elevated))
    }
}

@Composable
private fun Divider() { Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(Ash.Border.copy(alpha = 0.6f))) }

@Composable
private fun FlagSwitch(app: AshganApplication, key: String, default: Boolean, title: String, subtitle: String?, icon: Int? = null, onChanged: (Boolean) -> Unit = {}) {
    val v by app.settings.flag(key, default).collectAsState()
    SettingsSwitch(title, subtitle, v, icon) { app.settings.setFlag(key, it); onChanged(it) }
}

fun langLabel(c: LangChoice) = when (c) {
    LangChoice.SYSTEM -> tr("زبان گوشی", "لغة الهاتف", "Phone language")
    LangChoice.FA -> tr("فارسی", "فارسی", "فارسی"); LangChoice.AR -> tr("العربية", "العربية", "العربية"); LangChoice.EN -> "English"
}

/** Shares a text file through the system share sheet (no network; the user picks where it goes). */
fun shareTextFile(c: Context, name: String, text: String) {
    val dir = File(c.cacheDir, "exports").apply { mkdirs() }
    val f = File(dir, name).apply { writeText(text) }
    val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { c.startActivity(Intent.createChooser(i, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ------------------------------------------------------------------ profile tab = profile + settings

@Composable
fun ProfileScreen(app: AshganApplication, nav: Navigator) {
    val context = LocalContext.current
    val scale by app.settings.textScale.collectAsState()
    val reduce by app.settings.reduceMotion.collectAsState()
    val p by app.profile.profile.collectAsState()
    val bg by app.settings.flag(Keys.BG_SERVICE, true).collectAsState()
    val blocked by app.settings.blocked.collectAsState()
    var langOpen by remember { mutableStateOf(false) }
    var batteryOk by remember { mutableStateOf(MeshForegroundService.ignoringBatteryOptimizations(context)) }
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { batteryOk = MeshForegroundService.ignoringBatteryOptimizations(context) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val pack = remember { Bootstrap.packInfo(context) }
    val choice = remember { LanguageManager.currentChoice(app.settings) }
    var tapCount by remember { mutableStateOf(0) }

    ScreenScaffold(tr("پروفایل و تنظیمات", "الملف الشخصي والإعدادات", "Profile & settings"), null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Profile header
            Row(
                Modifier.fillMaxWidth().enterStagger(0).clip(RoundedCornerShape(26.dp))
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Ash.Elevated, Ash.Surface)))
                    .border(1.dp, Ash.Gold.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
                    .pressable({ nav.go(Route.ProfileEdit) }, RoundedCornerShape(26.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(p.thumbB64, p.name.ifBlank { tr("زائر", "زائر", "Pilgrim") }, 64.dp, bitmap = p.avatar, ring = Ash.Gold)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name.ifBlank { tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprint.take(4) }, color = Ash.Cream, style = MaterialTheme.typography.titleLarge)
                    Text(tr("بدون حساب و ثبت‌نام؛ همه‌چیز روی همین گوشی است", "دون حساب أو تسجيل؛ كل شيء على هذا الهاتف", "No account, no sign-up; everything stays on this phone"),
                        color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    Text(tr("شناسهٔ گوشی: ", "معرّف الهاتف: ", "Phone ID: ") + MeshIdentity.fingerprint, color = Ash.Muted.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                }
                Text(tr("ویرایش", "تعديل", "Edit"), color = Ash.Bg, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Ash.Gold).padding(horizontal = 14.dp, vertical = 7.dp))
            }

            SettingsGroup(tr("حریم خصوصی و امنیت", "الخصوصية والأمان", "Privacy & security"), 1) {
                SettingsRow(tr("قفل برنامه، پاک‌سازی اضطراری، حالت امن مرز", "قفل التطبيق، المسح الطارئ، الوضع الآمن للحدود", "App lock, emergency wipe, border-safe mode"),
                    tr("PIN یا اثر انگشت، کنتراست آفتاب، گزارش خطا", "رمز أو بصمة، تباين الشمس، تقارير الأعطال", "PIN or fingerprint, sunlight contrast, crash reports"), R.drawable.ic3d_locked) { nav.go(Route.SecurityR) }
                Divider()
                FlagSwitch(app, Keys.SHARE_NAME, true, tr("ارسال نام من", "إرسال اسمي", "Send my name"),
                    tr("همراه پیام‌های عمومی، SOS و موکب", "مع الرسائل العامة وSOS والمواكب", "With public messages, SOS and mawkibs"), R.drawable.ic3d_busts_in_silhouette)
                Divider()
                FlagSwitch(app, Keys.SHARE_PHOTO, true, tr("ارسال عکس کوچک پروفایل", "إرسال صورة الملف المصغّرة", "Send my small profile photo"), null, R.drawable.ic3d_star)
                Divider()
                FlagSwitch(app, Keys.SOS_LOCATION, true, tr("موقعیت GPS در درخواست کمک", "موقع GPS في طلب المساعدة", "GPS position in help requests"),
                    tr("پیش‌فرض فرم SOS؛ هر بار قابل تغییر است", "الإعداد الافتراضي لنموذج SOS", "Default of the SOS form; you can change it each time"), R.drawable.ic3d_police_car_light)
                Divider()
                SettingsRow(tr("فهرست مسدودشده‌ها", "قائمة المحظورين", "Blocked list"), tr("فقط روی گوشی شما پنهان می‌شوند", "يُخفَون على هاتفك فقط", "Hidden on your phone only"),
                    R.drawable.ic3d_bookmark, Geo.faDigits("${blocked.size}")) { nav.go(Route.BlockList) }
                Divider()
                FlagSwitch(app, Keys.CARAVAN_AUTO_LOCATION, true, tr("موقعیت به کاروان هنگام SOS", "إرسال الموقع للقافلة عند SOS", "Location to my caravan on SOS"), null, R.drawable.ic3d_compass)
            }

            SettingsGroup(tr("اعلان‌ها", "الإشعارات", "Notifications"), 2) {
                FlagSwitch(app, Keys.NOTIF_SOS, true, tr("درخواست‌های کمک نزدیک", "طلبات المساعدة القريبة", "Nearby help requests"), tr("اعلان فوری و لرزش", "إشعار فوري واهتزاز", "Urgent notification and vibration"), R.drawable.ic3d_police_car_light) {
                    if (it && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                Divider()
                FlagSwitch(app, Keys.NOTIF_CARAVAN, true, tr("پیام‌های کاروان", "رسائل القافلة", "Caravan messages"), null, R.drawable.ic3d_speech_balloon) {
                    if (it && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                Divider()
                FlagSwitch(app, Keys.NOTIF_MAWKIB, false, tr("موکب‌های تازه در نزدیکی", "مواكب جديدة قريبة", "New mawkibs nearby"), null, R.drawable.ic3d_tent)
                Divider()
                FlagSwitch(app, Keys.NOTIF_DM, true, tr("پیام‌های خصوصی", "الرسائل الخاصة", "Private messages"), null, R.drawable.ic3d_locked_with_key) {
                    if (it && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                Divider()
                FlagSwitch(app, Keys.NOTIF_LOSTFOUND, false, tr("آگهی‌های تازهٔ گمشده/پیداشده", "إعلانات المفقودات الجديدة", "New lost & found posts"), null, R.drawable.ic3d_magnifying_glass)
                Divider()
                FlagSwitch(app, Keys.NOTIF_VIBRATE, true, tr("لرزش", "اهتزاز", "Vibration"), null, null)
                Divider()
                FlagSwitch(app, Keys.NOTIF_SOUND, true, tr("صدا", "صوت", "Sound"), null, null)
            }

            SettingsGroup(tr("شبکهٔ آفلاین و سرویس پس‌زمینه", "الشبكة دون إنترنت وخدمة الخلفية", "Offline network & background service"), 3) {
                SettingsRow(tr("شبکهٔ آفلاین و همراهان", "الشبكة دون إنترنت والرفاق", "Offline network & companions"), tr("روشن/خاموش، گوشی‌های نزدیک", "تشغيل/إيقاف، الهواتف القريبة", "On/off, nearby phones"),
                    R.drawable.ic3d_satellite_antenna) { nav.go(Route.Companions) }
                Divider()
                SettingsSwitch(tr("کار در پس‌زمینه", "العمل في الخلفية", "Run in the background"),
                    tr("SOS، رله و کاروان حتی وقتی برنامه بسته است (اعلان دائمی)", "SOS والترحيل والقافلة حتى مع إغلاق التطبيق (إشعار دائم)", "SOS, relaying and caravan even with the app closed (ongoing notification)"),
                    bg, R.drawable.ic3d_antenna_bars) { on ->
                    app.settings.setFlag(Keys.BG_SERVICE, on)
                    if (on) {
                        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        MeshForegroundService.start(context); ir.ashganharam.app.service.Persist.ensure(context)
                    } else { ir.ashganharam.app.service.Persist.cancel(context); MeshForegroundService.stop(context) }
                }
                Divider()
                LowPowerRows(app)
                Divider()
                FlagSwitch(app, Keys.RELAY_STATION, false, tr("حالت ایستگاه رله", "وضع محطة الترحيل", "Relay-station mode"),
                    tr("برای گوشی وصل به پاوربانک یا ثابت در موکب: همیشه توان کامل، حافظهٔ بیشتر و ۵ اتصال", "لهاتف موصول بشاحن أو ثابت في موكب: قوة كاملة وذاكرة أكبر و٥ اتصالات", "For a phone on a power bank or parked at a mawkib: full power, more storage, 5 links"),
                    R.drawable.ic3d_tent) { app.mesh.powerChanged() }
                Divider()
                SettingsRow(tr("سلامت شبکه", "صحة الشبكة", "Network health"), tr("اتصال‌ها، صف اولویت، پرش‌ها، خادم شبکه", "الاتصالات والطابور والقفزات وخادم الشبكة", "Links, priority queue, hops, network servant"),
                    R.drawable.ic3d_antenna_bars) { nav.go(Route.MeshHealth) }
                Divider()
                SettingsRow(tr("پیشرفته: ماندگاری در پس‌زمینه (راهنمای دستی)", "متقدّم: البقاء في الخلفية (دليل يدوي)", "Advanced: background survival (manual guide)"), tr("شیائومی، هواوی، اوپو، ویوو، سامسونگ و...", "شاومي، هواوي، أوبو، فيفو، سامسونج...", "Xiaomi, Huawei, Oppo, Vivo, Samsung…"),
                    R.drawable.ic3d_gear) { nav.go(Route.OemGuide) }
                AnimatedVisibility(bg && !batteryOk) {
                    Column {
                        Divider()
                        SettingsRow(tr("اجازهٔ کار بدون محدودیت باتری", "السماح بالعمل دون قيود البطارية", "Allow running without battery limits"),
                            tr("بعضی گوشی‌ها سرویس را بعد از چند دقیقه می‌بندند؛ این اجازه از آن جلوگیری می‌کند.", "بعض الهواتف توقف الخدمة بعد دقائق؛ هذا الإذن يمنع ذلك.", "Some phones kill the service after a few minutes; this prevents it."),
                            R.drawable.ic3d_information, titleColor = Ash.GoldLight) { runCatching { batteryLauncher.launch(MeshForegroundService.batteryOptimizationIntent(context)) } }
                    }
                }
            }

            SettingsGroup(tr("ظاهر", "المظهر", "Appearance"), 4) {
                val amoled by app.settings.flag(Keys.THEME_AMOLED, false).collectAsState()
                SettingsSwitch(tr("مشکی خالص (AMOLED)", "أسود خالص (AMOLED)", "Pure black (AMOLED)"), tr("کم‌مصرف‌تر روی صفحه‌های OLED", "أقل استهلاكًا على شاشات OLED", "Saves power on OLED screens"), amoled, R.drawable.ic3d_star) {
                    app.settings.setFlag(Keys.THEME_AMOLED, it)
                }
                Divider()
                SettingsSwitch(tr("کاهش حرکت و انیمیشن", "تقليل الحركة", "Reduce motion"), tr("بدون اسلاید خودکار، زوم و جابه‌جایی‌ها", "دون تمرير تلقائي أو تكبير أو انتقالات", "No auto-slide, zoom or transitions"), reduce, R.drawable.ic3d_compass) {
                    app.settings.setReduceMotion(it)
                }
                Divider()
                GraphicsModeRow(app)
                Divider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("اندازهٔ متن", "حجم الخط", "Text size"), color = Ash.Cream, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(Geo.faDigits("${(scale * 100).toInt()}") + tr("٪", "٪", "%"), color = Ash.GoldLight)
                    }
                    Slider(scale, { app.settings.setTextScale(it) }, valueRange = 0.85f..1.4f, steps = 10,
                        colors = SliderDefaults.colors(thumbColor = Ash.Gold, activeTrackColor = Ash.Gold, inactiveTrackColor = Ash.Elevated))
                }
            }

            SettingsGroup(tr("زبان", "اللغة", "Language"), 5) {
                SettingsRow(tr("زبان برنامه", "لغة التطبيق", "App language"), tr("قرآن و ادعیه همیشه عربی می‌مانند", "القرآن والأدعية تبقى بالعربية", "Quran and supplications stay in Arabic"),
                    R.drawable.ic3d_speech_balloon, langLabel(choice)) { langOpen = !langOpen }
                AnimatedVisibility(langOpen) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LangChoice.entries.forEach { c ->
                            val sel = c == choice
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (sel) Ash.Gold.copy(alpha = 0.2f) else Ash.Elevated)
                                    .border(1.dp, if (sel) Ash.Gold else Ash.Border, RoundedCornerShape(14.dp))
                                    .pressable({ langOpen = false; if (!sel) LanguageManager.set(context, app.settings, c) }, RoundedCornerShape(14.dp)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(langLabel(c), color = Ash.Cream, modifier = Modifier.weight(1f))
                                if (sel) Text("✓", color = Ash.GoldLight)
                            }
                        }
                    }
                }
            }

            SettingsGroup(tr("نقشه", "الخريطة", "Map"), 6) {
                SettingsRow(tr("بستهٔ نقشهٔ سراسر عراق", "حزمة خريطة العراق كاملة", "All-Iraq map pack"),
                    if (pack.first) tr("نصب‌شده • آفلاین", "مثبّتة • دون إنترنت", "Installed • offline") else tr("هنوز آماده نشده", "لم تُجهَّز بعد", "Not prepared yet"),
                    R.drawable.ic3d_world_map, if (pack.first) Geo.faDigits("${pack.second / (1024 * 1024)}") + " MB" else "—")
                Divider()
                FlagSwitch(app, Keys.ROUTE_AVOID, true, tr("مسیریابی با پرهیز از خطر و ازدحام", "مسارات تتجنب المخاطر والازدحام", "Routes avoid hazards & crowds"), tr("از گزارش‌های خطر مسیر و نقشهٔ ازدحام روی شبکه", "من بلاغات المخاطر وخريطة الازدحام على الشبكة", "Uses route-hazard reports and the crowd map from the network"), R.drawable.ic3d_warning)
                FlagSwitch(app, Keys.LAYER_CORRIDORS, true, tr("لایهٔ مسیرهای اربعین و عمودها", "طبقة طرق الأربعين والأعمدة", "Arbaeen routes & poles layer"), null, R.drawable.ic3d_compass)
                Divider()
                FlagSwitch(app, Keys.LAYER_SERVICES, true, tr("نقاط خدمات (OSM)", "نقاط الخدمات (OSM)", "Service points (OSM)"), null, R.drawable.ic3d_open_hands)
                Divider()
                FlagSwitch(app, Keys.LAYER_MAWKIBS, true, tr("موکب‌ها", "المواكب", "Mawkibs"), null, R.drawable.ic3d_tent)
            }

            SettingsGroup(tr("کاروان و اشتراک", "القافلة والمشاركة", "Caravan & sharing"), 7) {
                SettingsRow(tr("مسیر و پیدا کردن هم", "الطريق والعثور على بعضنا", "Walking & finding each other"), tr("عمود من، گام‌شمار، رادار، حضور و غیاب", "عمودي، الخطى، الرادار، التفقّد", "My pole, steps, radar, roll call"), R.drawable.ic3d_footprints) { nav.go(Route.Walk) }
                Divider()
                SettingsRow(tr("سلامت، انرژی و سفر", "الصحة والطاقة والسفر", "Health, energy & travel"), tr("آب، کمک‌های اولیه، دارو، مدارک، خرج، تسبیح", "ماء، إسعافات، دواء، وثائق، مصاريف، مسبحة", "Water, first aid, meds, documents, expenses, tasbih"), R.drawable.ic3d_medical_symbol) { nav.go(Route.Health) }
                Divider()
                SettingsRow(tr("ایمنی فردی", "السلامة الشخصية", "Personal safety"), tr("کارت گم شده‌ام، پزشکی، آژیر، زمین خوردن", "بطاقة تائه، طبي، إنذار، سقوط", "Lost card, medical, siren, falls"), R.drawable.ic3d_shield) { nav.go(Route.Safety) }
                Divider()
                SettingsRow(tr("کاروان‌ها", "القوافل", "Caravans"), null, R.drawable.ic3d_busts_in_silhouette) { nav.go(Route.Caravans) }
                Divider()
                SettingsRow(tr("پیام‌های خصوصی", "الرسائل الخاصة", "Private messages"), tr("رمزنگاری سرتاسری", "تشفير طرفي", "End-to-end encrypted"), R.drawable.ic3d_locked_with_key) { nav.go(Route.PrivateChats) }
                Divider()
                SettingsRow(tr("اشیای گمشده و پیداشده", "المفقودات والموجودات", "Lost & found"), null, R.drawable.ic3d_magnifying_glass) { nav.go(Route.LostFound) }
                Divider()
                SettingsRow(tr("عبارات عربی", "عبارات عربية", "Arabic phrases"), null, R.drawable.ic3d_speaking_head) { nav.go(Route.Phrases) }
                Divider()
                SettingsRow(tr("دینار عراق و تبدیل", "الدينار والتحويل", "Dinar & converter"), null, R.drawable.ic3d_money_bag) { nav.go(Route.Currency) }
                Divider()
                SettingsRow(tr("پیوستن با اسکن QR", "الانضمام بمسح QR", "Join by scanning a QR"), tr("بدون اینترنت", "دون إنترنت", "Works offline"), R.drawable.ic3d_compass) { nav.go(Route.QrScan) }
                Divider()
                SettingsRow(tr("فرستادن برنامه به گوشی دیگر", "شارك التطبيق", "Share the app"), tr("QR صفحهٔ دانلود، یا گوشی‌به‌گوشی بدون اینترنت", "رمز QR لصفحة التنزيل، أو من هاتف لهاتف دون إنترنت", "Download-page QR, or phone to phone offline"), R.drawable.ic3d_open_hands) { nav.go(Route.ShareApp) }
                Divider()
                SettingsRow(tr("نظر شما", "رأيك", "Your feedback"), tr("امتیاز، پیشنهاد یا اشکال؛ بدون سرور", "تقييم أو اقتراح أو خلل؛ دون خادم", "Rating, idea or bug; no server"), R.drawable.ic3d_speech_balloon) { nav.go(Route.FeedbackR) }
                Divider()
                SettingsRow(tr("موکب‌ها (ثبت موکب من)", "المواكب (تسجيل موكبي)", "Mawkibs (register mine)"), null, R.drawable.ic3d_tent) { nav.go(Route.Mawkibs) }
                Divider()
                SettingsRow(tr("ذخیره‌ها", "المحفوظات", "Saved places"), null, R.drawable.ic3d_star) { nav.go(Route.Saved) }
                Divider()
                SettingsRow(tr("ضروریات سفر", "مستلزمات السفر", "Travel essentials"), null, R.drawable.ic3d_backpack) { nav.go(Route.Essentials) }
            }

            SettingsGroup(tr("به‌روزرسانی", "التحديثات", "Updates"), 8) {
                Box(Modifier.padding(8.dp)) { UpdateCard() }
            }

            SettingsGroup(tr("پشتیبانی و دربارهٔ برنامه", "الدعم وحول التطبيق", "Support & about"), 9) {
                SettingsRow(tr("گزارش مشکل", "الإبلاغ عن مشكلة", "Report a problem"), tr("یک فایل متنی می‌سازد که خودتان می‌فرستید", "يُنشئ ملفًا نصيًا ترسله بنفسك", "Creates a text file you send yourself"), R.drawable.ic3d_information) { nav.go(Route.ReportProblem) }
                Divider()
                SettingsRow(tr("عیب‌یابی و کارایی", "التشخيص والأداء", "Diagnostics & performance"), tr("FPS، لگ، حافظه", "الإطارات، التقطّع، الذاكرة", "FPS, jank, memory"), R.drawable.ic3d_antenna_bars) { nav.go(Route.Diagnostics) }
                Divider()
                SettingsRow(tr("مجوزها و منابع", "التراخيص والمصادر", "Licences & sources"), null, R.drawable.ic3d_bookmark) { nav.go(Route.Licenses) }
                Divider()
                SettingsRow(tr("دربارهٔ ما", "من نحن", "About us"), "ASMAN STUDIO", R.drawable.ic3d_mosque) { nav.go(Route.About) }
            }

            // Version + device line (like other apps' settings footer); tap copies it for support, 7 taps open diagnostics.
            val perfNow = LocalPerf.current
            val summary = remember(perfNow.tier) { ir.ashganharam.app.DeviceInfo.summary(context, perfNow.tier) }
            var copied by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().pressable({
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                runCatching { cm.setPrimaryClip(android.content.ClipData.newPlainText("Ashgan Haram", ir.ashganharam.app.DeviceInfo.details(context, app))) }
                copied = true
                tapCount++; if (tapCount >= 7) { app.settings.setFlag(Keys.DIAGNOSTICS, true); nav.go(Route.Diagnostics); tapCount = 0 }
            }, RoundedCornerShape(8.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(summary, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                Text("versionCode " + ir.ashganharam.app.BuildConfig.VERSION_CODE + " • " + tr("کانال ", "القناة ", "channel ") + ir.ashganharam.app.BuildConfig.CHANNEL +
                    (if (copied) tr(" • کپی شد ✓", " • نُسخ ✓", " • copied ✓") else ""), color = Ash.Muted.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Low-power mesh: manual switch, automatic below 20 % battery, and the live state (SOS always overrides). */
@Composable
private fun LowPowerRows(app: AshganApplication) {
    val manual by app.settings.flag(Keys.LOW_POWER_MESH, false).collectAsState()
    val auto by app.settings.flag(Keys.LOW_POWER_AUTO, true).collectAsState()
    val mode by app.mesh.power.collectAsState()
    val bat by app.mesh.battery.collectAsState()
    SettingsSwitch(tr("حالت کم‌مصرف شبکه", "وضع توفير الطاقة للشبكة", "Low-power network mode"),
        tr("جست‌وجوی گوشی‌های تازه با فاصله؛ اتصال‌های موجود می‌مانند. SOS همیشه با توان کامل.", "البحث عن الهواتف الجديدة على فترات؛ تبقى الاتصالات القائمة. SOS دائمًا بكامل القوة.", "Looks for new phones in bursts; existing connections stay. SOS always at full power."),
        manual, R.drawable.ic3d_low_battery) { app.settings.setFlag(Keys.LOW_POWER_MESH, it); app.mesh.powerChanged() }
    Divider()
    SettingsSwitch(tr("خودکار زیر ۲۰٪ باتری", "تلقائي تحت ٢٠٪ بطارية", "Automatic below 20 % battery"), tr("تا ۲۵٪ باقی می‌ماند؛ هنگام شارژ خاموش", "يبقى حتى ٢٥٪؛ ويتوقف أثناء الشحن", "Stays on until 25 %; off while charging"),
        auto, R.drawable.ic3d_battery) { app.settings.setFlag(Keys.LOW_POWER_AUTO, it); app.mesh.powerChanged() }
    val state = when (mode.reason) {
        ir.ashganharam.app.core.power.MeshPower.Reason.NORMAL -> tr("اکنون: توان کامل", "الآن: بكامل القوة", "Now: full power")
        ir.ashganharam.app.core.power.MeshPower.Reason.MANUAL -> tr("اکنون: کم‌مصرف (دستی)", "الآن: توفير (يدوي)", "Now: low power (manual)")
        ir.ashganharam.app.core.power.MeshPower.Reason.BATTERY -> tr("اکنون: کم‌مصرف (باتری کم)", "الآن: توفير (بطارية منخفضة)", "Now: low power (battery low)")
        ir.ashganharam.app.core.power.MeshPower.Reason.SOS_OVERRIDE -> tr("اکنون: توان کامل به خاطر SOS باز", "الآن: بكامل القوة بسبب SOS مفتوح", "Now: full power because of an open SOS")
    } + (bat.pct?.let { " • " + tr("باتری ", "البطارية ", "battery ") + Geo.faDigits("$it") + "٪" + if (bat.charging) tr(" (در حال شارژ)", " (يشحن)", " (charging)") else "" } ?: "")
    Text(state, color = if (mode.lowPower) Ash.Gold else Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 64.dp, end = 16.dp, bottom = 8.dp))
}

/** Graphics tier: automatic (detected) or a fixed choice; applies at once, no restart. */
@Composable
private fun GraphicsModeRow(app: AshganApplication) {
    val perf = LocalPerf.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(tr("کیفیت گرافیک", "جودة الرسوميات", "Graphics quality"), color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
        Text(tr("خودکار: این گوشی «", "تلقائي: هذا الهاتف «", "Auto: this phone is «") + ir.ashganharam.app.DeviceInfo.tierLabel(perf.detected) +
            tr("» تشخیص داده شد. حالت سبک ظاهر را عوض نمی‌کند؛ فقط حرکت‌های هم‌زمان، تراکم نشانه‌های نقشه (۳۰ فریم) و اندازهٔ عکس‌ها را کم می‌کند.", "». الوضع الخفيف لا يغيّر المظهر؛ بل يقلّل الحركات المتزامنة وكثافة رموز الخريطة (٣٠ إطارًا) وحجم الصور.", "». Light mode keeps the same look; it only reduces simultaneous animations, map symbol density (30 fps) and photo size."),
            color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("auto" to tr("خودکار", "تلقائي", "Auto"), "high" to tr("بالا", "عالٍ", "High"), "medium" to tr("متوسط", "متوسط", "Medium"), "light" to tr("سبک", "خفيف", "Light")).forEach { (id, label) ->
                val sel = perf.choice == id
                Text(label, color = if (sel) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Ash.Gold else Ash.Elevated).border(1.dp, if (sel) Ash.Gold else Ash.Border, RoundedCornerShape(50))
                        .pressable({ app.setPerfChoice(id) }, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ block list

@Composable
fun BlockListScreen(app: AshganApplication, onBack: () -> Unit) {
    val blocked by app.settings.blocked.collectAsState()
    ScreenScaffold(tr("مسدودشده‌ها", "المحظورون", "Blocked"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("پیام‌ها، درخواست‌های کمک و موکب‌های افراد مسدودشده فقط روی گوشی شما پنهان می‌شوند. چیزی برای کسی فرستاده نمی‌شود.",
                "تُخفى رسائل المحظورين وطلباتهم ومواكبهم على هاتفك فقط. لا يُرسَل شيء لأحد.",
                "Messages, help requests and mawkibs of blocked people are hidden on your phone only. Nothing is sent to anyone."))
            if (blocked.isEmpty()) Text(tr("کسی مسدود نشده است.", "لا يوجد محظورون.", "Nobody is blocked."), color = Ash.Muted)
            blocked.toList().forEachIndexed { i, id ->
                Row(
                    Modifier.fillMaxWidth().enterStagger(i).clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(app.settings.blockedName(id).ifBlank { tr("بدون نام", "بلا اسم", "No name") }, color = Ash.Cream)
                        Text(MeshIdentity.fingerprintOf(id).take(8), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    GoldButton(tr("رفع مسدودی", "إلغاء الحظر", "Unblock"), { app.settings.unblock(id) }, color = Ash.Elevated, textColor = Ash.GoldLight)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ report a problem (local export)

@Composable
fun ReportProblemScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var attach by remember { mutableStateOf(true) }
    ScreenScaffold(tr("گزارش مشکل", "الإبلاغ عن مشكلة", "Report a problem"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("برنامه سرور ندارد. گزارش شما یک فایل متنی روی گوشی می‌شود که با هر روشی خواستید (پیام‌رسان، بلوتوث…) برای تیم بفرستید.",
                "لا يوجد خادم. يصبح بلاغك ملفًا نصيًا على الهاتف ترسله للفريق بالطريقة التي تريد.",
                "There is no server. Your report becomes a text file on the phone that you send to the team however you like."))
            AshField(text, { text = it.take(2000) }, tr("چه اتفاقی افتاد؟ کدام صفحه؟ چه انتظاری داشتید؟", "ماذا حدث؟ في أي صفحة؟ ماذا توقعت؟", "What happened? Which screen? What did you expect?"), Modifier.height(160.dp))
            SettingsSwitch(tr("پیوست اطلاعات فنی", "إرفاق معلومات تقنية", "Attach technical info"),
                tr("مدل گوشی، نسخه، کارایی؛ بدون پیام‌ها، نام یا موقعیت", "طراز الهاتف، الإصدار، الأداء؛ دون رسائل أو اسم أو موقع", "Phone model, version, performance; no messages, name or location"), attach) { attach = it }
            GoldButton(tr("ساخت و ارسال فایل گزارش", "إنشاء ملف البلاغ وإرساله", "Create and send the report file"), {
                val body = "Problem report\n\n" + text + "\n\n" + (if (attach) PerfMonitor.report(context, diagnosticsExtra(app, context)) else "")
                shareTextFile(context, "ashgan-report-" + System.currentTimeMillis() + ".txt", body)
            }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
        }
    }
}

fun diagnosticsExtra(app: AshganApplication, c: Context): String = buildString {
    val st = app.mesh.state.value
    val pack = Bootstrap.packInfo(c)
    append(ir.ashganharam.app.DeviceInfo.details(c, app))
    appendLine("mesh: " + st.phase + " peers: " + st.connectedCount + " error: " + (st.errorCode ?: "-"))
    appendLine("map pack: " + pack.first + " " + pack.second + " bytes")
    appendLine("services: " + app.content.servicePoints.size + " holy: " + app.content.holyPlaces.size)
    appendLine("language: " + ir.ashganharam.app.core.i18n.I18n.lang.tag)
    appendLine("reduce motion: " + app.settings.reduceMotion.value + " bg service: " + app.settings.isOn(Keys.BG_SERVICE, true))
}

// ------------------------------------------------------------------ diagnostics (FPS / jank / memory + export)

@Composable
fun DiagnosticsScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val snap by PerfMonitor.snapshot.collectAsState()
    LaunchedEffect(Unit) { while (true) { PerfMonitor.refreshMemory(context); delay(1000) } }
    ScreenScaffold(tr("عیب‌یابی و کارایی", "التشخيص والأداء", "Diagnostics & performance"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsGroup(tr("نرخ فریم (زنده)", "معدل الإطارات (مباشر)", "Frame rate (live)")) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Metric(String.format(java.util.Locale.US, "%.0f", snap.fps), "FPS", if (snap.fps >= 55) Ash.Green else if (snap.fps >= 40) Ash.Gold else Ash.Red)
                    Metric(String.format(java.util.Locale.US, "%.1f%%", snap.jankPercent), tr("فریم کند", "إطارات بطيئة", "Jank"), if (snap.jankPercent < 3) Ash.Green else if (snap.jankPercent < 8) Ash.Gold else Ash.Red)
                    Metric(String.format(java.util.Locale.US, "%.0f", snap.worstFrameMs), tr("بدترین (ms)", "الأسوأ (ms)", "Worst (ms)"), Ash.GoldLight)
                }
                Text(tr("برای اندازه‌گیری، چند ثانیه در صفحه‌های دیگر حرکت کنید و برگردید.", "تنقّل بين الصفحات لبضع ثوانٍ ثم عُد.", "Move around other screens for a few seconds, then come back."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            SettingsGroup(tr("حافظه", "الذاكرة", "Memory")) {
                SettingsRow(tr("حافظهٔ برنامه (heap)", "ذاكرة التطبيق", "App heap"), null, null, "${snap.heapUsedMb} / ${snap.heapMaxMb} MB")
                Divider()
                SettingsRow(tr("RAM آزاد گوشی", "الذاكرة الحرة", "Free phone RAM"), null, null, "${snap.availRamMb} MB" + if (snap.lowMemory) tr(" (کم)", " (منخفضة)", " (low)") else "")
                Divider()
                SettingsRow(tr("کیفیت گرافیک", "جودة الرسوميات", "Graphics quality"), null, null, ir.ashganharam.app.DeviceInfo.tierLabel(app.perf.tier) + " (" + app.perf.choice + ")")
            }
            SettingsGroup(tr("وضعیت", "الحالة", "Status")) {
                Text(diagnosticsExtra(app, context), color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldButton(tr("خروجی گرفتن", "تصدير", "Export"), {
                    shareTextFile(context, "ashgan-diagnostics-" + System.currentTimeMillis() + ".txt", PerfMonitor.report(context, diagnosticsExtra(app, context)))
                })
                GoldButton(tr("صفر کردن", "إعادة الضبط", "Reset"), { PerfMonitor.reset() }, color = Ash.Elevated, textColor = Ash.Cream)
            }
        }
    }
}

@Composable
private fun Metric(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Ash.Muted, style = MaterialTheme.typography.labelMedium)
    }
}
