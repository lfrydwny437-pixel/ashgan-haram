package ir.ashganharam.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.walk.Draft
import ir.ashganharam.app.core.walk.LocationText
import ir.ashganharam.app.core.walk.PlusCode
import ir.ashganharam.app.core.walk.PoleIndex
import ir.ashganharam.app.core.walk.RollCall
import ir.ashganharam.app.core.walk.Track
import ir.ashganharam.app.mesh.BleSos
import ir.ashganharam.app.service.WalkWatch
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun f(v: Any) = Geo.faDigits(v.toString())

/** Lazily loaded pole index (estimated poles of the Najaf–Karbala road, from the map asset). */
object Poles {
    @Volatile private var idx: PoleIndex? = null
    fun get(c: Context): PoleIndex = idx ?: synchronized(this) {
        idx ?: PoleIndex.fromGeoJson(runCatching { c.assets.open(ir.ashganharam.app.core.Bootstrap.CORRIDORS_ASSET).bufferedReader().use { it.readText() } }.getOrDefault("{}")).also { idx = it }
    }
}

private const val KARBALA_LAT = 32.6160
private const val KARBALA_LON = 44.0324

@Composable
private fun rememberHeading(): State<Float?> {
    val context = LocalContext.current
    val h = remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rv = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val l = object : SensorEventListener {
            val m = FloatArray(9); val o = FloatArray(3)
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(m, e.values); SensorManager.getOrientation(m, o)
                val deg = ((Math.toDegrees(o[0].toDouble()) + 360) % 360).toFloat()
                val prev = h.value
                h.value = if (prev == null) deg else { val diff = ((deg - prev + 540) % 360) - 180; (prev + diff * 0.2f + 360) % 360 }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (rv != null) sm.registerListener(l, rv, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
    return h
}

@Composable
private fun Arrow(angle: Float, color: Color, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val a by animateFloatAsState(angle, if (reduce) snap() else spring(dampingRatio = 0.7f, stiffness = 120f), label = "arrow")
    Canvas(modifier.rotate(a)) {
        val w = size.width; val h = size.height
        val p = Path().apply { moveTo(w / 2, 0f); lineTo(w * 0.85f, h * 0.85f); lineTo(w / 2, h * 0.65f); lineTo(w * 0.15f, h * 0.85f); close() }
        drawPath(p, Brush.verticalGradient(listOf(color, color.copy(alpha = 0.55f))))
    }
}

/** Walking & finding each other (roadmap §1, features 12–23). */
@Composable
fun WalkScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loc by remember { mutableStateOf(ir.ashganharam.app.core.LocationHelper.lastKnown(context)) }
    LaunchedEffect(Unit) { while (true) { withContext(Dispatchers.IO) { ir.ashganharam.app.core.LocationHelper.current(context, 12_000) }?.let { loc = it }; delay(30_000) } }
    val poles = remember { Poles.get(context) }
    val pole = loc?.let { poles.nearest(it.latitude, it.longitude) }
    val plus = loc?.let { PlusCode.encode(it.latitude, it.longitude) }
    val steps by app.walk.steps.collectAsState()
    val points by app.walk.points.collectAsState()
    val home by app.walk.home.collectAsState()
    val record by app.settings.flag(Keys.TRACK_RECORD, false).collectAsState()
    val stepsOn by app.settings.flag(Keys.STEP_COUNT, false).collectAsState()
    val sep by app.settings.flag(Keys.SEPARATION_ALERT, false).collectAsState()
    val findable by app.settings.flag(Keys.FINDABLE, false).collectAsState()
    val heading by rememberHeading()
    val now = System.currentTimeMillis()
    val todayKm = remember(points) { Track.distanceM(app.walk.todayPoints(now)) }
    val pace = remember(points) { Track.paceMps(points, now) }
    var sepM by remember { mutableIntStateOf(app.walk.separationM) }
    val gpx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(Track.gpx(points, "Ashgan Haram").toByteArray()) } } }
    }
    fun ensureService() { if (!app.settings.isOn(Keys.BG_SERVICE, false)) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }; WalkWatch.sync(context) }

    ScreenScaffold(tr("مسیر و پیدا کردن هم", "الطريق والعثور على بعضنا", "Walking & finding each other"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AshCard(borderColor = Ash.Gold.copy(alpha = 0.5f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_round_pushpin, 44.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (pole != null) tr("عمود ", "عمود ", "Pole ") + f(pole.pole) else tr("روی مسیر نجف–کربلا نیستید", "لستَ على طريق النجف–كربلاء", "Not on the Najaf–Karbala road"),
                            color = Ash.GoldLight, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        if (pole != null) Text(tr("تخمینی (از روی فاصله در طول جاده)؛ شمارهٔ روی عمود را هم ببینید.", "تقريبي (من المسافة على الطريق)؛ تحقّق من الرقم على العمود.", "Estimated from distance along the road; check the number on the pole."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        if (plus != null) Text(tr("کد مکان: ", "رمز المكان: ", "Plus Code: ") + plus, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                        if (loc == null) Text(tr("در حال گرفتن موقعیت…", "جارٍ تحديد الموقع…", "Getting your position…"), color = Ash.Muted)
                    }
                }
                if (loc != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    val l = loc!!
                    GoldButton(tr("اشتراک", "مشاركة", "Share"), {
                        val t = LocationText.sms(l.latitude, l.longitude, plus!!, pole?.pole)
                        runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null)) }
                    }, Modifier.weight(1f))
                    GoldButton(tr("پیامک", "رسالة SMS", "SMS"), {
                        val t = LocationText.sms(l.latitude, l.longitude, plus!!, pole?.pole)
                        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", t)) }
                    }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                }
            }
            AshCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_footprints, 40.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("امروز", "اليوم", "Today"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        Text(f(steps) + tr(" گام • ", " خطوة • ", " steps • ") + Geo.formatDistance(todayKm), color = Ash.Cream, fontWeight = FontWeight.Bold)
                        val l = loc
                        if (l != null && pole != null) {
                            val remaining = Geo.distanceM(l.latitude, l.longitude, KARBALA_LAT, KARBALA_LON) * 1.08   // road vs straight line
                            val eta = Track.etaMs(remaining, pace)
                            Text(tr("تا کربلا حدود ", "إلى كربلاء حوالي ", "To Karbala about ") + Geo.formatDistance(remaining) +
                                (eta?.let { tr(" • با سرعت خودتان ", " • بسرعتك ", " • at your pace ") + f(it / 3_600_000) + tr(" ساعت و ", " ساعة و", " h ") + f((it / 60_000) % 60) + tr(" دقیقه", " دقيقة", " min") } ?: ""),
                                color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall)
                        }
                        if (pace == null) Text(tr("زمان رسیدن بعد از ۱۰ دقیقه پیاده‌روی با ردپا، بر اساس سرعت و استراحت‌های خودتان حساب می‌شود.", "يُحسب وقت الوصول بعد ١٠ دقائق من المشي مع التتبع، حسب سرعتك واستراحاتك.", "Arrival time is computed after 10 minutes of tracked walking, from your own pace and rests."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            SettingsGroup(tr("ردپا و برگشت", "الأثر والعودة", "Track & way back"), 0) {
                SettingsSwitch(tr("ثبت ردپا (کم‌مصرف)", "تسجيل الأثر (موفّر)", "Record my track (low power)"), tr("هر ۳۰ ثانیه یا ۱۵ متر؛ فقط روی گوشی خودتان", "كل ٣٠ ثانية أو ١٥ م؛ على هاتفك فقط", "Every 30 s or 15 m; only on your phone"), record, R.drawable.ic3d_footprints) { app.settings.setFlag(Keys.TRACK_RECORD, it); ensureService() }
                SettingsSwitch(tr("گام‌شمار", "عدّاد الخطى", "Step counter"), tr("حسگر گام گوشی، یا شتاب‌سنج اگر نبود", "حساس الخطى، أو مقياس التسارع", "The step sensor, or the accelerometer"), stepsOn || record, R.drawable.ic3d_stopwatch) { app.settings.setFlag(Keys.STEP_COUNT, it); ensureService() }
                if (points.isNotEmpty()) SettingsRow(tr("خروجی GPX ردپا", "تصدير GPX", "Export track as GPX"), f(points.size) + tr(" نقطه", " نقطة", " points"), R.drawable.ic3d_world_map) { gpx.launch("ashgan-track.gpx") }
            }
            AshCard {
                Text(tr("برگرد به خیمه / موکب", "ارجع إلى الخيمة / الموكب", "Back to my tent / mawkib"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                val h = home; val l = loc
                if (h != null && l != null) {
                    val d = Geo.distanceM(l.latitude, l.longitude, h.lat, h.lon)
                    val b = Geo.bearingDeg(l.latitude, l.longitude, h.lat, h.lon)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Box(Modifier.size(96.dp).clip(CircleShape).background(Ash.Surface).border(1.dp, Ash.Border, CircleShape), contentAlignment = Alignment.Center) {
                            Arrow(heading?.let { Track.arrowDeg(b, it.toDouble()).toFloat() } ?: b.toFloat(), Ash.Gold, Modifier.size(64.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(Geo.formatDistance(d), color = Ash.Cream, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(h.label.ifBlank { tr("خیمهٔ من", "خيمتي", "My tent") } + " • " + Geo.compassFa(b), color = Ash.Muted)
                            if (heading == null) Text(tr("قطب‌نما ندارد؛ پیکان سمت شمال را نشان می‌دهد.", "لا بوصلة؛ السهم بالنسبة للشمال.", "No compass; the arrow is relative to north."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    GoldButton(if (home == null) tr("همین‌جا را ذخیره کن", "احفظ هذا المكان", "Save this spot") else tr("جای تازه", "مكان جديد", "New spot"), {
                        loc?.let { app.walk.setHome(ir.ashganharam.app.core.walk.WalkStore.Home(it.latitude, it.longitude, tr("خیمهٔ من", "خيمتي", "My tent"))) }
                    }, Modifier.weight(1f), enabled = loc != null)
                    if (home != null) GoldButton(tr("مسیر پیاده", "مسار المشي", "Walking route"), { nav.go(Route.MapR(lat = home!!.lat, lon = home!!.lon, routeTo = true, label = home!!.label)) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                }
            }
            SettingsGroup(tr("کاروان", "القافلة", "Caravan"), 1) {
                SettingsSwitch(tr("هشدار جدا شدن از کاروان", "تنبيه الانفصال عن القافلة", "Separation alert"),
                    tr("دورتر از ", "أبعد من ", "Farther than ") + f(sepM) + tr(" متر از محل قرار → اعلان برای شما و مدیر؛ با رسیدن، «رسیدم» خودکار", " م من مكان اللقاء ← تنبيه لك وللمسؤول؛ وعند الوصول «وصلت» تلقائيًا", " m from the meeting point → you and the leader are notified; «arrived» is sent automatically"),
                    sep, R.drawable.ic3d_warning) { app.settings.setFlag(Keys.SEPARATION_ALERT, it); ensureService() }
                if (sep) Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(200, 500, 1000, 2000).forEach { m ->
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sepM == m) Ash.Gold else Ash.Surface).pressable({ sepM = m; app.walk.separationM = m }, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(Geo.formatDistance(m.toDouble()), color = if (sepM == m) Color(0xFF1A1206) else Ash.Cream)
                        }
                    }
                }
                SettingsSwitch(tr("قابل پیدا شدن با رادار", "قابل للعثور بالرادار", "Findable by the radar"), tr("توکن چرخشی بلوتوث که فقط اعضای کاروان می‌شناسند", "رمز بلوتوث متغير لا يعرفه إلا أعضاء القافلة", "A rotating Bluetooth token only caravan members recognise"), findable, R.drawable.ic3d_satellite) { app.settings.setFlag(Keys.FINDABLE, it); ensureService() }
                SettingsRow(tr("رادار گرم و سرد", "رادار ساخن وبارد", "Hot/cold radar"), tr("پیدا کردن همراه در شلوغی", "العثور على رفيق في الزحام", "Find a companion in a crowd"), R.drawable.ic3d_satellite_antenna) { nav.go(Route.Radar) }
                SettingsRow(tr("حضور و غیاب با یک لمس", "تفقّد الحضور بلمسة", "One-tap roll call"), tr("برای مدیر کاروان", "لقائد القافلة", "For the caravan leader"), R.drawable.ic3d_clipboard) { nav.go(Route.RollCallR) }
            }
            SettingsGroup(tr("ارتباط با بیرون", "التواصل", "Reaching out"), 2) {
                SettingsRow(tr("پیام‌های آماده برای وقتی اینترنت آمد", "رسائل جاهزة لحين عودة الإنترنت", "Messages for when the internet is back"), tr("با وصل شدن اینترنت اعلان می‌آید و خودتان می‌فرستید", "يظهر تنبيه عند الاتصال وترسلها بنفسك", "You get a notification and send them yourself"), R.drawable.ic3d_envelope) { nav.go(Route.Drafts) }
                SettingsRow(tr("کارت نشانی بزرگ به عربی", "بطاقة عنوان كبيرة بالعربية", "Big Arabic address card"), tr("برای راننده یا پلیس", "للسائق أو الشرطة", "For a driver or the police"), R.drawable.ic3d_identification_card) { nav.go(Route.AddressCard) }
            }
        }
    }
}

/** Feature 16: hot/cold radar from the BLE RSSI of a caravan member's rotating token, plus the bearing to their last position. */
@Composable
fun RadarScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val caravans by app.caravan.caravans.collectAsState(initial = emptyList())
    val active = caravans.filter { it.status == "active" }
    var target by remember { mutableStateOf<Pair<String, ir.ashganharam.app.mesh.CaravanMember>?>(null) }
    val presence by app.mesh.ble.presence.collectAsState()
    var tokens by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var lastLoc by remember { mutableStateOf<ir.ashganharam.app.mesh.CaravanService.MemberLocation?>(null) }
    var me by remember { mutableStateOf(ir.ashganharam.app.core.LocationHelper.lastKnown(context)) }
    val heading by rememberHeading()
    DisposableEffect(Unit) { app.mesh.ble.startScan(lowPower = false); onDispose { app.mesh.ble.stopScan() } }
    LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        while (true) {
            val slot = System.currentTimeMillis() / WalkWatch.SLOT_MS
            tokens = setOfNotNull(app.caravan.presenceToken(t.first, t.second.key, slot), app.caravan.presenceToken(t.first, t.second.key, slot - 1))
            lastLoc = app.caravan.memberLocations().filter { it.groupId == t.first && it.key == t.second.key }.maxByOrNull { it.atMs }
            me = withContext(Dispatchers.IO) { ir.ashganharam.app.core.LocationHelper.current(context, 8000) } ?: me
            delay(15_000)
        }
    }
    val hit = presence.filter { it.shortId in tokens }.maxByOrNull { it.atMs }
    var smooth by remember { mutableFloatStateOf(-100f) }
    LaunchedEffect(hit?.atMs) { hit?.let { smooth = if (smooth < -99f) it.rssi.toFloat() else smooth * 0.7f + it.rssi * 0.3f } }
    val warmth = ((smooth + 95f) / 50f).coerceIn(0f, 1f)
    ScreenScaffold(tr("رادار گرم و سرد", "رادار ساخن وبارد", "Hot/cold radar"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (target == null) {
                InfoBanner(tr("همراهتان باید در «مسیر و پیدا کردن هم» گزینهٔ «قابل پیدا شدن با رادار» را روشن کرده باشد. یک نفر را انتخاب کنید.", "يجب أن يفعّل رفيقك «قابل للعثور بالرادار». اختر شخصًا.", "Your companion must turn on «Findable by the radar». Pick someone."))
                active.forEach { c ->
                    Text(c.name, color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    app.caravan.members(c).filter { !it.removed && it.key != ir.ashganharam.app.mesh.MeshIdentity.senderKeyId }.forEach { m ->
                        SettingsRow(m.name.ifBlank { ir.ashganharam.app.mesh.MeshIdentity.fingerprintOf(m.key).take(4) }, null, R.drawable.ic3d_bust_in_silhouette) { target = c.groupId to m }
                    }
                }
                if (active.isEmpty()) EmptyState(R.drawable.ic3d_busts_in_silhouette, tr("کاروانی ندارید", "لا قافلة", "No caravan"), tr("رادار بین اعضای یک کاروان کار می‌کند.", "يعمل الرادار بين أعضاء القافلة.", "The radar works between caravan members."))
            } else {
                val reduce = LocalReduceMotion.current
                val pulse = if (reduce) 1f else rememberInfiniteTransition(label = "r").animateFloat(0.85f, 1.15f, infiniteRepeatable(tween((1400 - warmth * 1000).toInt().coerceAtLeast(300)), RepeatMode.Reverse), label = "p").value
                val col = lerp(Color(0xFF3B6FB6), Ash.Red, warmth)
                Text(target!!.second.name, color = Ash.Cream, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
                Box(Modifier.size(240.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        for (i in 3 downTo 1) drawCircle(col.copy(alpha = 0.12f * i), radius = size.minDimension / 2 * (i / 3f) * (if (hit != null) pulse else 1f))
                        drawCircle(col, radius = size.minDimension / 10)
                    }
                    if (lastLoc != null && me != null) {
                        val b = Geo.bearingDeg(me!!.latitude, me!!.longitude, lastLoc!!.lat, lastLoc!!.lon)
                        Arrow(heading?.let { Track.arrowDeg(b, it.toDouble()).toFloat() } ?: b.toFloat(), Ash.Gold, Modifier.size(90.dp))
                    }
                }
                Text(when {
                    hit == null || System.currentTimeMillis() - hit.atMs > 30_000 -> tr("سیگنالی نیست — سرد ❄️", "لا إشارة — بارد ❄️", "No signal — cold ❄️")
                    warmth > 0.75f -> tr("خیلی نزدیک — داغ 🔥", "قريب جدًا — ساخن 🔥", "Very close — hot 🔥")
                    warmth > 0.45f -> tr("نزدیک — گرم", "قريب — دافئ", "Close — warm")
                    else -> tr("دور — خنک", "بعيد — فاتر", "Far — cool")
                }, color = col, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
                if (hit != null) Text(tr("حدود ", "حوالي ", "About ") + f(ir.ashganharam.app.core.mesh2.BeaconCodec.roughMetres(smooth.toInt()).toInt()) + tr(" متر (تخمینی؛ بدن و جمعیت سیگنال را کم می‌کنند)", " م (تقديري؛ الأجسام والزحام تضعف الإشارة)", " m (rough; bodies and crowds weaken the signal)"), color = Ash.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                lastLoc?.let { Text(tr("پیکان: سمت آخرین موقعیت ارسالی (", "السهم: اتجاه آخر موقع مُرسل (", "Arrow: towards the last shared position (") + Geo.faDigits(((System.currentTimeMillis() - it.atMs) / 60_000).toString()) + tr(" دقیقه پیش)", " دقيقة مضت)", " min ago)"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                GoldButton(tr("انتخاب شخص دیگر", "اختيار شخص آخر", "Pick someone else"), { target = null; smooth = -100f }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.GoldLight)
            }
        }
    }
}

/** Feature 19: one-tap roll call for the caravan leader. */
@Composable
fun RollCallScreen(app: AshganApplication, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val caravans by app.caravan.caravans.collectAsState(initial = emptyList())
    val mine = caravans.filter { it.status == "active" && it.isLeader }
    var gid by remember { mutableStateOf(mine.firstOrNull()?.groupId) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3000); tick++ } }
    ScreenScaffold(tr("حضور و غیاب کاروان", "تفقّد حضور القافلة", "Caravan roll call"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mine.isEmpty()) { EmptyState(R.drawable.ic3d_clipboard, tr("مدیر کاروانی نیستید", "لست قائد قافلة", "You lead no caravan"), tr("حضور و غیاب را مدیر کاروان شروع می‌کند؛ گوشی اعضا خودکار جواب می‌دهد.", "يبدأ قائد القافلة التفقّد؛ وتجيب هواتف الأعضاء تلقائيًا.", "The leader starts it; members' phones answer automatically.")); return@Column }
            val c = mine.firstOrNull { it.groupId == gid } ?: mine.first()
            if (mine.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { mine.forEach { cv -> Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (cv.groupId == c.groupId) Ash.Gold else Ash.Surface).pressable({ gid = cv.groupId }, RoundedCornerShape(12.dp)).padding(10.dp)) { Text(cv.name, color = if (cv.groupId == c.groupId) Color(0xFF1A1206) else Ash.Cream) } } }
            val rows by app.caravan.rowsFlow(c.groupId).collectAsState(initial = emptyList())
            val status = remember(rows, tick) { app.caravan.rollCallStatus(rows) }
            val lastSeen = remember(rows) { rows.filter { !it.isMine }.groupBy { it.senderKeyId }.mapValues { (_, l) -> l.maxOf { it.createdAtMs } } }
            GoldButton(tr("شروع حضور و غیاب", "بدء التفقّد", "Start roll call"), { scope.launch { app.caravan.startRollCall(c.groupId) } }, Modifier.fillMaxWidth())
            if (status != null) {
                val list = RollCall.tally(app.caravan.members(c).filter { !it.removed }.map { it.key to it.name.ifBlank { ir.ashganharam.app.mesh.MeshIdentity.fingerprintOf(it.key).take(4) } }, status.third, lastSeen, c.leaderKeyId)
                Text(tr("حاضر ", "حاضر ", "Present ") + f(list.count { it.state == RollCall.State.PRESENT }) + tr(" • غایب ", " • غائب ", " • absent ") + f(list.count { it.state == RollCall.State.ABSENT }) +
                    tr(" • شروع ", " • البدء ", " • started ") + Geo.faDigits(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(status.second))), color = Ash.GoldLight)
                list.forEach { r ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(if (r.state == RollCall.State.PRESENT) Ash.Green else Ash.Red))
                        Spacer(Modifier.width(10.dp))
                        Text(r.name, color = Ash.Cream, modifier = Modifier.weight(1f))
                        Text(if (r.state == RollCall.State.PRESENT) tr("حاضر", "حاضر", "present") else r.lastSeenMs?.let { tr("آخرین بار ", "آخر ظهور ", "last seen ") + Geo.faDigits(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(it))) } ?: tr("دیده نشده", "لم يُرَ", "not seen"),
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(tr("پاسخ‌ها از طریق شبکهٔ آفلاین می‌رسند؛ چند دقیقه صبر کنید.", "تصل الردود عبر الشبكة دون إنترنت؛ انتظر بضع دقائق.", "Answers travel over the offline network; give it a few minutes."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Feature 22: messages prepared for family in Iran, sent by the user when the internet returns. */
@Composable
fun DraftsScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val drafts by app.walk.drafts.collectAsState()
    var to by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    ScreenScaffold(tr("پیام برای وقتی اینترنت آمد", "رسائل لحين عودة الإنترنت", "Messages for when the internet is back"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("پیام را حالا بنویسید. وقتی اینترنت وصل شد، اعلان «الان بفرست» می‌آید و خودتان با پیام‌رسان دلخواه می‌فرستید.", "اكتب الرسالة الآن. عند عودة الإنترنت يظهر تنبيه وترسلها بنفسك عبر التطبيق الذي تريد.", "Write now. When the internet is back you get a notification and send it yourself with any messenger."))
            AshField(to, { to = it.take(40) }, tr("برای (مثلاً مامان)", "إلى (مثلًا أمي)", "To (e.g. Mum)"), singleLine = true)
            AshField(text, { text = it.take(1000) }, tr("متن پیام", "نص الرسالة", "Message"))
            GoldButton(tr("ذخیره", "حفظ", "Save"), { app.walk.saveDraft(Draft(ir.ashganharam.app.mesh.Envelope.newId().take(10), to.trim(), text.trim(), System.currentTimeMillis())); to = ""; text = "" }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
            drafts.sortedBy { it.sent }.forEach { d ->
                AshCard(borderColor = if (d.sent) Ash.Border else Ash.Gold.copy(alpha = 0.5f)) {
                    if (d.to.isNotBlank()) Text(d.to, color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    Text(d.text, color = if (d.sent) Ash.Muted else Ash.Cream)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        GoldButton(tr("الان بفرست", "أرسل الآن", "Send now"), {
                            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, d.text), d.to)) }
                            app.walk.saveDraft(d.copy(sent = true))
                        }, Modifier.weight(1f))
                        GoldButton(tr("حذف", "حذف", "Delete"), { app.walk.removeDraft(d.id) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Red)
                    }
                }
            }
        }
    }
}

/** Feature 23: a full-screen Arabic address card at full brightness, built from saved places. */
@Composable
fun AddressCardScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val saved by app.settings.saved.collectAsState()
    var pick by remember { mutableStateOf<ir.ashganharam.app.core.SavedPlace?>(null) }
    var landmark by remember { mutableStateOf("") }
    DisposableEffect(pick) {
        val w = (context as? Activity)?.window
        if (pick != null && w != null) { val lp = w.attributes; lp.screenBrightness = 1f; w.attributes = lp }
        onDispose { if (w != null) { val lp = w.attributes; lp.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; w.attributes = lp } }
    }
    val p = pick
    if (p != null) {
        val poles = remember { Poles.get(context) }
        val pole = poles.nearest(p.lat, p.lon)
        Box(Modifier.fillMaxSize().background(Color.White).pressable({ pick = null }, RoundedCornerShape(0.dp)).systemBarsPadding().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("أرجو إيصالي إلى هذا العنوان", color = Color(0xFF555555), fontSize = 22.sp)
                Text(p.name, color = Color.Black, fontSize = 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (landmark.isNotBlank()) Text("قرب: $landmark", color = Color.Black, fontSize = 28.sp, textAlign = TextAlign.Center)
                if (pole != null) Text("عمود ${pole.pole} تقريبًا — طريق النجف كربلاء", color = Color.Black, fontSize = 26.sp)
                Text("رمز الموقع: " + PlusCode.encode(p.lat, p.lon), color = Color(0xFF333333), fontSize = 24.sp)
                Text("%.5f, %.5f".format(java.util.Locale.US, p.lat, p.lon), color = Color(0xFF777777), fontSize = 18.sp)
                Text("شكرًا جزيلًا — زائر إيراني", color = Color(0xFFB08030), fontSize = 20.sp)
            }
        }
        return
    }
    ScreenScaffold(tr("کارت نشانی به عربی", "بطاقة العنوان بالعربية", "Arabic address card"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("یکی از مکان‌های ذخیره‌شده را انتخاب کنید؛ کارت بزرگ با نور کامل صفحه نشان داده می‌شود. نام مکان همان است که خودتان ذخیره کرده‌اید.", "اختر مكانًا محفوظًا؛ تظهر بطاقة كبيرة بإضاءة كاملة. الاسم كما حفظته.", "Pick a saved place; a big card is shown at full brightness. The name is as you saved it."))
            AshField(landmark, { landmark = it.take(60) }, tr("نشانهٔ نزدیک (اختیاری، به عربی بهتر)", "معلم قريب (اختياري)", "Nearby landmark (optional, Arabic is best)"), singleLine = true)
            if (saved.isEmpty()) EmptyState(R.drawable.ic3d_star, tr("مکانی ذخیره نشده", "لا أماكن محفوظة", "No saved places"), tr("روی نقشه، مکان هتل یا موکب را با ستاره ذخیره کنید.", "احفظ مكان الفندق أو الموكب بنجمة على الخريطة.", "Save your hotel or mawkib on the map with the star."))
            saved.forEach { s -> SettingsRow(s.name, PlusCode.encode(s.lat, s.lon), R.drawable.ic3d_round_pushpin) { pick = s } }
        }
    }
}
