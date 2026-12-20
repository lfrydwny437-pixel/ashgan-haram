package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.ui.components.IconText
import android.Manifest
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.IraqArea
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.prayer.PRAYER_CITIES
import ir.ashganharam.app.core.prayer.PrayerMethod
import ir.ashganharam.app.core.prayer.PrayerTimes
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

private data class PrayerPlace(val name: String, val lat: Double, val lon: Double, val zone: String)

/** Zone of a GPS position: Iraq → Asia/Baghdad, Iran → Asia/Tehran, elsewhere the phone's own zone. */
private fun zoneFor(lat: Double, lon: Double): String = when {
    IraqArea.contains(lat, lon) -> "Asia/Baghdad"
    lat in 25.0..40.0 && lon in 44.0..63.5 -> "Asia/Tehran"
    else -> TimeZone.getDefault().id
}

/** اوقات شرعی (offline calculation) + قبله‌نما. */
@Composable
fun PrayerScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("ashgan_prayer", Context.MODE_PRIVATE) }
    var placeId by remember { mutableStateOf(prefs.getString("place", "karbala") ?: "karbala") }
    var method by remember { mutableStateOf(PrayerMethod.of(prefs.getString("method", null))) }
    var asrHanafi by remember { mutableStateOf(prefs.getBoolean("asr_hanafi", false)) }
    var gps by remember { mutableStateOf<PrayerPlace?>(null) }
    var gpsMsg by remember { mutableStateOf<String?>(null) }
    var dayOffset by remember { mutableIntStateOf(0) }
    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); nowTick = System.currentTimeMillis() } }

    fun locate() {
        gpsMsg = tr("در حال گرفتن موقعیت...", "جارٍ تحديد الموقع...", "Getting your location...")
        scope.launch {
            val l = LocationHelper.lastKnown(context)?.takeIf { System.currentTimeMillis() - it.time < 30 * 60_000 } ?: LocationHelper.current(context, 15_000)
            if (l == null) gpsMsg = tr("موقعیت پیدا نشد؛ یکی از شهرها را انتخاب کنید.", "تعذّر تحديد الموقع؛ اختر إحدى المدن.", "No location; pick one of the cities.")
            else { gps = PrayerPlace(tr("موقعیت من", "موقعي", "My location"), l.latitude, l.longitude, zoneFor(l.latitude, l.longitude)); gpsMsg = null }
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locate() else gpsMsg = tr("بدون اجازهٔ موقعیت، شهر را دستی انتخاب کنید.", "دون إذن الموقع، اختر المدينة يدويًا.", "Without location permission, choose the city manually.")
    }
    LaunchedEffect(placeId) { if (placeId == "gps" && gps == null) { if (LocationHelper.hasPermission(context)) locate() } }

    val place: PrayerPlace? = if (placeId == "gps") gps else PRAYER_CITIES.firstOrNull { it.id == placeId }?.let { PrayerPlace(tr(it.fa, it.ar, it.en), it.lat, it.lon, it.zone) }

    ScreenScaffold(tr("اوقات شرعی و قبله", "أوقات الصلاة والقبلة", "Prayer times & Qibla"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // place chips
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(tr("موقعیت من", "موقعي", "My location"), placeId == "gps", ir.ashganharam.app.R.drawable.ic3d_round_pushpin) {
                    placeId = "gps"; prefs.edit().putString("place", "gps").apply()
                    if (LocationHelper.hasPermission(context)) locate() else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                PRAYER_CITIES.forEach { c -> Chip(tr(c.fa, c.ar, c.en), placeId == c.id) { placeId = c.id; prefs.edit().putString("place", c.id).apply() } }
            }
            gpsMsg?.let { InfoBanner(it) }
            if (place != null) {
                val tz = TimeZone.getTimeZone(place.zone)
                val cal = Calendar.getInstance(tz).apply { timeInMillis = nowTick; add(Calendar.DAY_OF_MONTH, dayOffset) }
                val offsetH = tz.getOffset(cal.timeInMillis) / 3_600_000.0
                val t = remember(place, method, asrHanafi, cal.get(Calendar.DAY_OF_YEAR)) {
                    PrayerTimes.compute(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), place.lat, place.lon, offsetH, method, if (asrHanafi) 2 else 1)
                }
                val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowTick }
                val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
                AshCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.ic3d_mosque, 36.dp); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(place.name, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                            Text(Geo.faDigits(String.format(java.util.Locale.US, "%04d/%02d/%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))) +
                                " • " + place.zone, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Chip(if (dayOffset == 0) tr("امروز", "اليوم", "Today") else tr("فردا", "غدًا", "Tomorrow"), true) { dayOffset = 1 - dayOffset }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (t == null) InfoBanner(tr("برای این مکان و روز محاسبهٔ معتبری ممکن نیست.", "لا يمكن حساب أوقات صحيحة لهذا المكان واليوم.", "No valid calculation is possible for this place and day."), Ash.Red)
                    else {
                        val rows = listOf(
                            tr("اذان صبح", "الفجر", "Fajr") to t.fajr, tr("طلوع آفتاب", "الشروق", "Sunrise") to t.sunrise,
                            tr("اذان ظهر", "الظهر", "Dhuhr") to t.dhuhr, tr("عصر", "العصر", "Asr") to t.asr,
                            tr("غروب آفتاب", "الغروب", "Sunset") to t.sunset, tr("اذان مغرب", "المغرب", "Maghrib") to t.maghrib,
                            tr("عشاء", "العشاء", "Isha") to t.isha, tr("نیمه‌شب شرعی", "منتصف الليل الشرعي", "Midnight") to t.midnight,
                        )
                        val next = if (dayOffset == 0) rows.firstOrNull { it.second > nowMin }?.first else null
                        rows.forEach { (label, min) ->
                            val isNext = label == next
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (isNext) Ash.Gold.copy(alpha = 0.16f) else Ash.Bg.copy(alpha = 0f))
                                .padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(label, color = if (isNext) Ash.GoldLight else Ash.Cream, modifier = Modifier.weight(1f))
                                if (isNext) {
                                    val left = min - nowMin
                                    Text(tr("تا ", "بعد ", "in ") + Geo.faDigits("${left / 60}:${String.format(java.util.Locale.US, "%02d", left % 60)}") + "   ", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(Geo.faDigits(PrayerTimes.hhmm(min)), color = if (isNext) Ash.GoldLight else Ash.Cream, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(tr("محاسبه‌شده (آفلاین) با روش ", "محسوبة (دون إنترنت) بطريقة ", "Calculated offline with the ") + methodName(method) +
                        tr(" — برای اطمینان با تقویم مرجع تقلید خود مقایسه کنید.", " — قارنها بتقويم مرجعك للتأكد.", " method — compare with your own authority's calendar."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
                AshCard(Modifier.fillMaxWidth()) {
                    Text(tr("روش محاسبه", "طريقة الحساب", "Calculation method"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrayerMethod.entries.forEach { m -> Chip(methodName(m), method == m) { method = m; prefs.edit().putString("method", m.id).apply() } }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(tr("عصر: معمول (شیعه و اکثر مذاهب)", "العصر: المعتاد", "Asr: standard"), !asrHanafi) { asrHanafi = false; prefs.edit().putBoolean("asr_hanafi", false).apply() }
                        Chip(tr("عصر: حنفی", "العصر: حنفي", "Asr: Hanafi"), asrHanafi) { asrHanafi = true; prefs.edit().putBoolean("asr_hanafi", true).apply() }
                    }
                }
                QiblaCard(place.lat, place.lon)
            } else if (placeId == "gps") {
                GoldButton(tr("دوباره امتحان کن", "حاول مجددًا", "Try again"), { if (LocationHelper.hasPermission(context)) locate() else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun methodName(m: PrayerMethod) = when (m) {
    PrayerMethod.JAFARI -> tr("جعفری (مؤسسهٔ لوا، قم)", "الجعفري (مؤسسة ليفا، قم)", "Jafari (Leva, Qom)")
    PrayerMethod.TEHRAN -> tr("ژئوفیزیک دانشگاه تهران", "جيوفيزياء جامعة طهران", "Univ. of Tehran Geophysics")
    PrayerMethod.MWL -> tr("رابطهٔ جهان اسلام (مقایسه)", "رابطة العالم الإسلامي (للمقارنة)", "Muslim World League (comparison)")
}

@Composable
private fun Chip(text: String, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    if (icon != null) IconText(icon, text, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelMedium, iconSize = 16.dp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Elevated)
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 7.dp))
    else Text(text, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Elevated)
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 7.dp))
}

/**
 * Qibla: the true-north bearing is always shown as a number (works without a compass). With a magnetic sensor the
 * arrow turns with the phone (rotation-vector sensor, else accelerometer + magnetometer, corrected for magnetic
 * declination). Sensors run only while this card is on screen.
 */
@Composable
private fun QiblaCard(lat: Double, lon: Double) {
    val context = LocalContext.current
    val bearing = remember(lat, lon) { PrayerTimes.qiblaBearing(lat, lon) }
    val declination = remember(lat, lon) { GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination }
    var heading by remember { mutableStateOf<Float?>(null) }
    var lowAccuracy by remember { mutableStateOf(false) }
    val lite = LocalPerf.current.lite
    DisposableEffect(lat, lon) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val g = FloatArray(3); val m = FloatArray(3); var hasG = false; var hasM = false
        val r = FloatArray(9); val o = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> SensorManager.getRotationMatrixFromVector(r, e.values)
                    Sensor.TYPE_ACCELEROMETER -> { System.arraycopy(e.values, 0, g, 0, 3); hasG = true; if (!hasM || !SensorManager.getRotationMatrix(r, null, g, m)) return }
                    Sensor.TYPE_MAGNETIC_FIELD -> { System.arraycopy(e.values, 0, m, 0, 3); hasM = true; if (!hasG || !SensorManager.getRotationMatrix(r, null, g, m)) return }
                }
                SensorManager.getOrientation(r, o)
                heading = ((Math.toDegrees(o[0].toDouble()).toFloat() + declination) + 360f) % 360f
            }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) {
                if (s.type == Sensor.TYPE_MAGNETIC_FIELD || s.type == Sensor.TYPE_ROTATION_VECTOR) lowAccuracy = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        }
        val rate = if (lite) SensorManager.SENSOR_DELAY_NORMAL else SensorManager.SENSOR_DELAY_UI
        if (rv != null) sm.registerListener(l, rv, rate)
        else if (acc != null && mag != null) { sm.registerListener(l, acc, rate); sm.registerListener(l, mag, rate) }
        onDispose { sm.unregisterListener(l) }
    }
    AshCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_kaaba, 36.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("قبله‌نما", "اتجاه القبلة", "Qibla compass"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text(Geo.faDigits(bearing.toInt().toString()) + tr("° از شمال حقیقی", "° من الشمال الحقيقي", "° from true north"), color = Ash.GoldLight, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(8.dp))
        val h = heading
        if (h == null) {
            InfoBanner(tr("این گوشی قطب‌نما ندارد. رو به شمال بایستید و " + Geo.faDigits(bearing.toInt().toString()) + " درجه در جهت عقربه‌های ساعت بچرخید.",
                "لا بوصلة في هذا الهاتف. قف باتجاه الشمال ثم استدر " + bearing.toInt() + " درجة باتجاه عقارب الساعة.",
                "This phone has no compass. Face north, then turn " + bearing.toInt() + "° clockwise."))
        } else {
            val target = ((bearing.toFloat() - h) + 360f) % 360f
            val smooth by animateFloatAsState(target, tween(if (lite) 0 else 220), label = "qibla")
            val aligned = abs(((target + 180f) % 360f) - 180f) < 4f
            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(200.dp)) {
                    val c = Offset(size.width / 2, size.height / 2); val rad = size.minDimension / 2
                    drawCircle(Ash.Border, rad, c, style = Stroke(3f))
                    drawCircle(if (aligned) Ash.Green.copy(alpha = 0.25f) else Ash.Elevated, rad - 6f, c)
                    rotate(smooth, c) {
                        val p = Path().apply { moveTo(c.x, c.y - rad + 14f); lineTo(c.x - 22f, c.y + 10f); lineTo(c.x, c.y - 6f); lineTo(c.x + 22f, c.y + 10f); close() }
                        drawPath(p, if (aligned) Ash.Green else Ash.Gold)
                    }
                    drawCircle(Ash.Cream, 6f, c)
                }
                Icon3D(ir.ashganharam.app.R.drawable.ic3d_kaaba, 30.dp, Modifier.align(Alignment.TopCenter))
            }
            Text(if (aligned) tr("رو به قبله هستید", "أنت باتجاه القبلة", "You are facing the Qibla") else tr("گوشی را صاف نگه دارید و بچرخید تا پیکان بالا بیاید", "أمسك الهاتف مستويًا واستدر حتى يتجه السهم للأعلى", "Hold the phone flat and turn until the arrow points up"),
                color = if (aligned) Ash.Green else Ash.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
            if (lowAccuracy) InfoBanner(tr("دقت قطب‌نما کم است: گوشی را چند بار به شکل ۸ در هوا بچرخانید و از وسایل فلزی دور شوید.", "دقة البوصلة منخفضة: حرّك الهاتف بشكل ٨ عدة مرات وابتعد عن المعادن.", "Low compass accuracy: move the phone in a figure-8 a few times, away from metal."), Ash.Red)
        }
    }
}
