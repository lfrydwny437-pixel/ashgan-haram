package ir.ashganharam.app.ui.screens

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.mesh2.BatteryTier
import ir.ashganharam.app.core.mesh2.BeaconCodec
import ir.ashganharam.app.core.mesh2.OemAutostart
import ir.ashganharam.app.core.mesh2.Prio
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

private fun n(v: Any) = Geo.faDigits(v.toString())

fun tierLabel(t: BatteryTier) = when (t) {
    BatteryTier.A -> tr("الف — رله (شارژ یا بالای ۶۰٪)", "أ — مُرحِّل (شحن أو فوق ٦٠٪)", "A — relay (charging or > 60 %)")
    BatteryTier.B -> tr("ب — عادی (۲۰ تا ۶۰٪)", "ب — عادي (٢٠–٦٠٪)", "B — normal (20–60 %)")
    BatteryTier.C -> tr("ج — کم‌مصرف (زیر ۲۰٪)؛ فقط پیام‌های ضروری", "ج — توفير (تحت ٢٠٪)؛ الرسائل الضرورية فقط", "C — saver (< 20 %); essential messages only")
    BatteryTier.D -> tr("د — بقا (زیر ۸٪)؛ فقط چراغ بلوتوث و SOS", "د — بقاء (تحت ٨٪)؛ منارة بلوتوث وSOS فقط", "D — survival (< 8 %); BLE beacon and SOS only")
}

/** Local mesh-health numbers (roadmap §3.14): nothing leaves the phone unless the user shares the JSON. */
@Composable
fun MeshHealthScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val mesh = app.mesh
    val st by mesh.state.collectAsState()
    val tier by mesh.tier.collectAsState()
    val servant by mesh.servant.collectAsState()
    val sightings by mesh.ble.sightings.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }
    LaunchedEffect(Unit) { mesh.pingAll() }
    val m = mesh.metrics
    val now = remember(tick) { System.currentTimeMillis() }
    val queue = remember(tick) { mesh.queueByClass() }
    val caps = remember { mesh.ble.caps() }
    ScreenScaffold(tr("سلامت شبکهٔ آفلاین", "صحة الشبكة دون إنترنت", "Offline network health"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("این اعداد فقط روی همین گوشی شمرده می‌شوند و جایی فرستاده نمی‌شوند، مگر خودتان خروجی بگیرید.", "تُحسب هذه الأرقام على هذا الهاتف فقط ولا تُرسل إلى أي مكان إلا إذا صدّرتها بنفسك.", "These numbers are counted on this phone only and are never sent anywhere unless you export them."))
            ServantCard(servant.today(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())))
            AshCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_battery, 36.dp); Spacer(Modifier.width(10.dp))
                    Column { Text(tr("ردهٔ باتری", "فئة البطارية", "Battery tier"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        Text(tierLabel(tier), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium) }
                }
                if (st.survival) Text(tr("حالت بقا: شبکهٔ Nearby خاموش است تا باتری بماند؛ چراغ بلوتوث SOS و اسکن کم‌مصرف روشن‌اند.", "وضع البقاء: Nearby متوقف للحفاظ على البطارية؛ منارة SOS والمسح منخفض الطاقة يعملان.", "Survival: Nearby is off to save battery; the BLE SOS beacon and low-power scan are on."), color = Ash.Gold, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
            AshCard {
                Text(tr("اتصال‌ها", "الاتصالات", "Connections"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Stat(tr("پیوندهای فعال الان", "الروابط النشطة الآن", "Active links now"), n(mesh.linkCount()) + " / " + n(ir.ashganharam.app.core.mesh2.ConnectPolicy.maxLinks(tier, app.settings.isOn(ir.ashganharam.app.core.Keys.RELAY_STATION, false))))
                Stat(tr("بیشترین پیوند هم‌زمان", "أقصى روابط متزامنة", "Most links at once"), n(m.maxLinks))
                Stat(tr("گوشی‌های پیداشده", "الهواتف المكتشفة", "Phones discovered"), n(m.discoveries))
                Stat(tr("موفقیت اتصال", "نجاح الاتصال", "Connection success"), n(m.connectOk) + " / " + n(m.connectAttempts.coerceAtLeast(m.connectOk)))
                Stat(tr("میانگین زمان تا اتصال", "متوسط زمن الاتصال", "Average time to connect"), if (m.connectOk > 0) n(m.avgConnectMs / 100 / 10.0) + tr(" ثانیه", " ث", " s") else "—")
                Stat(tr("پینگ (میانه)", "زمن الذهاب والإياب", "Ping RTT (median)"), m.medianRtt?.let { n(it) + tr(" میلی‌ثانیه", " مللي ث", " ms") } ?: "—")
                Stat(tr("راه‌اندازی دوبارهٔ خودکار", "إعادة تشغيل تلقائية", "Watchdog restarts"), n(m.restarts))
                mesh.peerProtocols().forEach { (who, p) -> Stat(who, if (p >= 2) tr("نسخهٔ ۱.۶ (فشرده)", "إصدار ١٫٦ (مضغوط)", "v1.6 (compact)") else tr("نسخهٔ قدیمی (JSON)", "إصدار أقدم (JSON)", "older (JSON)")) }
            }
            AshCard {
                Text(tr("ترافیک", "حركة البيانات", "Traffic"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Stat(tr("فرستاده / دریافت", "مُرسل / مُستلم", "Sent / received"), kb(m.bytesOut) + " / " + kb(m.bytesIn))
                Stat(tr("قاب فشرده / پاکت JSON", "إطارات مضغوطة / JSON", "Compact frames / JSON"), n(m.binaryOut) + " / " + n(m.jsonOut))
                Stat(tr("نفرستاده چون همسایه داشت (Bloom)", "لم يُرسل لأن الجار يملكه (Bloom)", "Not resent, neighbour had it (Bloom)"), n(m.bloomSaved))
                Stat(tr("بازپخش‌های حذف‌شده در شلوغی", "إعادات بث محذوفة في الزحام", "Rebroadcasts skipped in crowds"), n(m.gossipSkipped))
                Stat(tr("نسخه‌های پاک‌شده با رسید", "نسخ حُذفت بالإيصال", "Copies dropped by receipts"), n(m.antiDeleted))
                Stat(tr("تحویل پیام خصوصی", "تسليم الرسائل الخاصة", "Private delivery"), m.deliveryRatio?.let { n((it * 100).toInt()) + "٪ (" + n(m.dmAcked) + "/" + n(m.dmSent) + ")" } ?: "—")
                Stat(tr("تأخیر تحویل (میانه)", "تأخير التسليم", "Delivery delay (median)"), m.medianDmLatency?.let { n(it / 1000) + tr(" ثانیه", " ث", " s") } ?: "—")
                val perMb = m.batteryPerMb(mesh.chargeCounter())
                Stat(tr("باتری به ازای هر مگابایت", "البطارية لكل ميغابايت", "Battery per MB"), perMb?.let { n((it / 1000).toInt()) + " mAh" } ?: tr("هنوز داده کافی نیست", "لا بيانات كافية بعد", "not enough data yet"))
            }
            AshCard {
                Text(tr("صف ارسال (اولویت‌ها)", "طابور الإرسال (الأولويات)", "Send queue (priorities)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Prio.entries.forEach { p -> QueueBar(p, queue[p] ?: 0, (queue.values.maxOrNull() ?: 0).coerceAtLeast(1)) }
                Text(tr("SOS همیشه اول می‌رود؛ بقیه با سهم ۲۵/۱۵/۸/۲ و بدون گرسنگی.", "SOS أولًا دائمًا؛ والباقي بحصص ٢٥/١٥/٨/٢ دون تجويع.", "SOS always first; the rest share 25/15/8/2 with no starvation."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            AshCard {
                Text(tr("توزیع پرش‌ها", "توزيع القفزات", "Hop distribution"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                val h = m.hopHistogram().take(9)
                val max = (h.maxOrNull() ?: 0).coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(70.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    h.forEachIndexed { i, c ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height((50f * c / max).dp.coerceAtLeast(2.dp)).clip(RoundedCornerShape(4.dp)).background(Ash.Gold.copy(alpha = 0.85f)))
                            Text(n(i), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            AshCard {
                Text(tr("مسیر فرعی بلوتوث کم‌مصرف (BLE)", "المسار الاحتياطي BLE", "BLE side-channel"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Stat(tr("تبلیغ چراغ SOS", "بث منارة SOS", "SOS beacon advertising"), if (caps.canAdvertise) tr("پشتیبانی می‌شود", "مدعوم", "supported") else tr("این گوشی فقط اسکن می‌کند", "هذا الهاتف يمسح فقط", "this phone can only scan"))
                Stat(tr("برد بلند (LE Coded)", "مدى بعيد (LE Coded)", "Long range (LE Coded)"), if (caps.coded) tr("دارد", "متوفر", "yes") else tr("ندارد", "غير متوفر", "no"))
                Stat(tr("چراغ‌های SOS دیده‌شده (تأییدنشده)", "منارات SOS مرئية (غير موثقة)", "SOS beacons seen (unverified)"), n(sightings.count { it.sos }))
                Stat(tr("اختلاف ساعت با GPS", "فرق الساعة مع GPS", "Clock offset vs GPS"), n(mesh.clockOffset() / 1000) + tr(" ثانیه", " ث", " s"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldButton(tr("اندازه‌گیری پینگ", "قياس الزمن", "Measure ping"), { mesh.pingAll() }, Modifier.weight(1f))
                GoldButton(tr("خروجی JSON", "تصدير JSON", "Export JSON"), {
                    val json = m.toJson(System.currentTimeMillis(), mesh.queueByClass(), mapOf("tier" to tier.name, "app" to ir.ashganharam.app.BuildConfig.VERSION_NAME,
                        "sdk" to Build.VERSION.SDK_INT, "bleAdvertise" to caps.canAdvertise, "bleCoded" to caps.coded)).toString(2)
                    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, json), tr("سلامت مش", "صحة الشبكة", "Mesh health"))) }
                }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ash.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
    }
}

private fun kb(b: Long) = if (b < 1024 * 1024) n(b / 1024) + " KB" else n((b / 1024 / 102.4).toInt() / 10.0) + " MB"

@Composable
private fun QueueBar(p: Prio, count: Int, max: Int) {
    val reduce = LocalReduceMotion.current
    val frac by animateFloatAsState(count.toFloat() / max, if (reduce) tween(0) else tween(600, easing = FastOutSlowInEasing), label = "q")
    val label = when (p) {
        Prio.P0 -> "P0 " + tr("SOS", "SOS", "SOS"); Prio.P1 -> "P1 " + tr("کنترل و موقعیت", "تحكم وموقع", "control & location")
        Prio.P2 -> "P2 " + tr("خصوصی", "خاص", "private"); Prio.P3 -> "P3 " + tr("عمومی", "عام", "public"); Prio.P4 -> "P4 " + tr("رسانه", "وسائط", "media")
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(120.dp))
        Canvas(Modifier.weight(1f).height(10.dp)) {
            drawRoundRect(Ash.Border, cornerRadius = CornerRadius(5.dp.toPx()))
            drawRoundRect(if (p == Prio.P0) Ash.Red else Ash.Gold, size = Size(size.width * frac, size.height), cornerRadius = CornerRadius(5.dp.toPx()))
        }
        Text(n(count), color = Ash.Cream, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(36.dp).padding(start = 6.dp))
    }
}

/** "خادم شبکه": a modest, honest count of what this phone carried for others. */
@Composable
fun ServantCard(c: ir.ashganharam.app.core.mesh2.ServantCounts) {
    AshCard(borderColor = Ash.Gold.copy(alpha = 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_open_hands, 40.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("خادم شبکه", "خادم الشبكة", "Network servant"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                val line = when {
                    c.sosRelayed > 0 -> tr("امروز ", "اليوم أوصلتَ ", "Today you carried ") + n(c.sosRelayed) + tr(" درخواست کمک و ", " طلب استغاثة و", " help requests and ") + n(c.relayed - c.sosRelayed) + tr(" پیام دیگر را برای زائران رساندید.", " رسالة أخرى للزوار.", " other messages for pilgrims.")
                    c.relayed > 0 -> tr("امروز ", "اليوم أوصلتَ ", "Today you carried ") + n(c.relayed) + tr(" پیام را برای زائران دیگر رساندید.", " رسالة لزوار آخرين.", " messages for other pilgrims.")
                    else -> tr("وقتی شبکه روشن است، گوشی شما پیام دیگران را هم می‌رساند.", "عندما تعمل الشبكة يوصل هاتفك رسائل الآخرين أيضًا.", "While the network is on, your phone also carries other people's messages.")
                }
                Text(line, color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                if (c.total > 0) Text(tr("از ابتدا: ", "منذ البداية: ", "All time: ") + n(c.total) + tr(" پیام، ", " رسالة، ", " messages, ") + n(c.sosTotal) + " SOS", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Unverified SOS beacons heard over Bluetooth LE (no Nearby, no signature). */
@Composable
fun BleSosSightings(app: AshganApplication, onShowOnMap: (Double, Double) -> Unit) {
    val list by app.mesh.ble.sightings.collectAsState()
    val sos = list.filter { it.sos }
    if (sos.isEmpty()) return
    AshCard(borderColor = Ash.Red.copy(alpha = 0.6f)) {
        Text(tr("سیگنال SOS بلوتوث در نزدیکی (تأییدنشده)", "إشارة SOS بلوتوث قريبة (غير موثقة)", "Bluetooth SOS signal nearby (unverified)"), color = Ash.Red, fontWeight = FontWeight.Bold)
        Text(tr("این سیگنال امضای دیجیتال ندارد؛ با احتیاط بررسی کنید. فاصله فقط تخمینی است.", "هذه الإشارة غير موقّعة؛ تحقّق بحذر. المسافة تقديرية فقط.", "This signal is not signed; check with care. Distance is only an estimate."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        sos.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon3D(R.drawable.ic3d_police_car_light, 30.dp); Spacer(Modifier.width(8.dp))
                Text(tr("حدود ", "حوالي ", "About ") + n(BeaconCodec.roughMetres(s.rssi).toInt()) + tr(" متر", " م", " m") + (if (s.coded) tr(" • برد بلند", " • مدى بعيد", " • long range") else ""),
                    color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                if (s.lat != null && s.lon != null) GoldButton(tr("روی نقشه", "على الخريطة", "On map"), { onShowOnMap(s.lat, s.lon) })
            }
        }
    }
}

/** Manufacturer guide: keep the mesh alive in the background (Autostart, battery). */
@Composable
fun OemGuideScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val g = remember { OemAutostart.guide(Build.MANUFACTURER ?: "") }
    ScreenScaffold(tr("ماندگاری در پس‌زمینه", "البقاء في الخلفية", "Keep running in the background"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("بعضی گوشی‌ها برنامه‌های پس‌زمینه را می‌بندند و شبکهٔ آفلاین قطع می‌شود. این مراحل را یک بار انجام دهید.", "بعض الهواتف تغلق تطبيقات الخلفية فتنقطع الشبكة. نفّذ هذه الخطوات مرة واحدة.", "Some phones close background apps and the offline network stops. Do these steps once."))
            AshCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_gear, 40.dp); Spacer(Modifier.width(12.dp))
                    Column { Text(g.brandFa, color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                        Text((Build.MANUFACTURER ?: "") + " " + (Build.MODEL ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                }
                g.steps.forEachIndexed { i, s -> Text(n(i + 1) + ". " + s, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            }
            if (g.targets.isNotEmpty()) GoldButton(tr("باز کردن تنظیمات سازنده", "فتح إعدادات الشركة المصنّعة", "Open the maker's settings"), {
                val ok = g.targets.any { t -> runCatching { context.startActivity(Intent().setComponent(ComponentName(t.pkg, t.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) }
                if (!ok) runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) }
            }, Modifier.fillMaxWidth())
            GoldButton(tr("تنظیمات برنامه در اندروید", "إعدادات التطبيق في أندرويد", "App settings in Android"), {
                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) }
            }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.GoldLight)
            if (Build.VERSION.SDK_INT >= 23) GoldButton(tr("بهینه‌سازی باتری", "تحسين البطارية", "Battery optimisation"), {
                runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.GoldLight)
        }
    }
}
