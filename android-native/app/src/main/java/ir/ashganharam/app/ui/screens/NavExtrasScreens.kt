package ir.ashganharam.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.city.CityCards
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.walk.Track
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion

// ================================================================ §2.21 city card

@Composable
fun CityCardScreen(app: AshganApplication, city: String, nav: Navigator, onBack: () -> Unit) {
    val c = CityCards.CITIES.firstOrNull { it.id == city } ?: CityCards.CITIES.first()
    val places = remember(city) { app.content.holyPlaces.filter { Geo.distanceM(it.lat, it.lon, c.lat, c.lon) <= c.radiusM + 2_000 } }
    val on by app.settings.flag(ir.ashganharam.app.core.Keys.CITY_CARD, true).collectAsState()
    ScreenScaffold(CityCards.name(c.id), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AshCard {
                IconText(R.drawable.ic3d_mosque, tr("به ", "أهلًا بك في ", "Welcome to ") + CityCards.name(c.id) + tr(" خوش آمدید", "", ""), color = Ash.GoldLight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, iconSize = 34.dp)
                CityCards.highlights(c.id).forEach { h -> Text("• $h", color = Ash.Cream, modifier = Modifier.padding(top = 6.dp)) }
            }
            if (places.isNotEmpty()) AshCard {
                IconText(R.drawable.ic3d_round_pushpin, tr("حرم‌ها و زیارتگاه‌های این شهر", "أضرحة هذه المدينة", "Shrines in this city"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 24.dp)
                places.forEach { p -> SettingsRow(p.nameFa, tr("مسیر پیاده", "مسار المشي", "Walking route"), R.drawable.ic3d_compass) { nav.go(Route.MapR(lat = p.lat, lon = p.lon, routeTo = true, label = p.nameFa)) } }
            }
            AshCard {
                IconText(R.drawable.ic3d_information, tr("نزدیک‌ترین‌ها", "الأقرب", "Nearest"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 24.dp)
                SettingsRow(tr("درمانگاه و بیمارستان", "مستوصف ومستشفى", "Clinic & hospital"), null, R.drawable.ic3d_hospital) { nav.go(Route.MapR(category = "medical")) }
                SettingsRow(tr("داروخانه", "صيدلية", "Pharmacy"), null, R.drawable.ic3d_pill) { nav.go(Route.MapR(category = "pharmacy")) }
                SettingsRow(tr("پلیس", "شرطة", "Police"), null, R.drawable.ic3d_police_officer) { nav.go(Route.MapR(category = "police")) }
                SettingsRow(tr("آب و سرویس بهداشتی", "ماء وحمّامات", "Water & toilets"), null, R.drawable.ic3d_restroom) { nav.go(Route.MapR(category = "toilet")) }
                SettingsRow(tr("خدمات ایران در عراق (۱۲۸)", "خدمات إيران في العراق (١٢٨)", "Iran's services in Iraq (128)"), null, R.drawable.ic3d_telephone_receiver) { nav.go(Route.IranServicesR) }
                SettingsRow(tr("اوقات شرعی و قبله", "أوقات الصلاة والقبلة", "Prayer times & Qibla"), null, R.drawable.ic3d_kaaba) { nav.go(Route.Prayer) }
            }
            SettingsSwitch(tr("کارت شهر هنگام ورود", "بطاقة المدينة عند الدخول", "City card on arrival"), tr("اعلان یک‌باره هنگام ورود به کربلا، نجف، کوفه، کاظمین و سامرا (هر ۱۲ ساعت حداکثر یک بار)", "تنبيه عند دخول المدن (مرة كل ١٢ ساعة)", "One notification entering Karbala, Najaf, Kufa, Kadhimiya or Samarra (at most every 12 h)"), on, R.drawable.ic3d_bell) {
                app.settings.setFlag(ir.ashganharam.app.core.Keys.CITY_CARD, it)
            }
        }
    }
}

// ================================================================ §2.19 camera arrow to a target

/** Live camera with a big arrow turning towards [lat],[lon] (rotation-vector compass, corrected for magnetic declination). */
@Composable
fun CameraArrowScreen(lat: Double, lon: Double, label: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var me by remember { mutableStateOf(LocationHelper.lastKnown(context)) }
    LaunchedEffect(Unit) { while (true) { LocationHelper.current(context, 8_000)?.let { me = it }; kotlinx.coroutines.delay(4_000) } }
    var heading by remember { mutableStateOf<Float?>(null) }
    var lowAccuracy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val g = FloatArray(3); val m = FloatArray(3); var hasG = false; var hasM = false
        val r = FloatArray(9); val rr = FloatArray(9); val o = FloatArray(3)
        val decl = GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> SensorManager.getRotationMatrixFromVector(r, e.values)
                    Sensor.TYPE_ACCELEROMETER -> { System.arraycopy(e.values, 0, g, 0, 3); hasG = true; if (!hasM || !SensorManager.getRotationMatrix(r, null, g, m)) return }
                    Sensor.TYPE_MAGNETIC_FIELD -> { System.arraycopy(e.values, 0, m, 0, 3); hasM = true; if (!hasG || !SensorManager.getRotationMatrix(r, null, g, m)) return }
                }
                // Phone held upright looking through the camera: remap so the azimuth is where the back camera points.
                SensorManager.remapCoordinateSystem(r, SensorManager.AXIS_X, SensorManager.AXIS_Z, rr)
                SensorManager.getOrientation(rr, o)
                heading = ((Math.toDegrees(o[0].toDouble()).toFloat() + decl) + 360f) % 360f
            }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) { if (s.type == Sensor.TYPE_MAGNETIC_FIELD || s.type == Sensor.TYPE_ROTATION_VECTOR) lowAccuracy = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW }
        }
        if (rv != null) sm.registerListener(l, rv, SensorManager.SENSOR_DELAY_UI)
        else if (acc != null && mag != null) { sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI); sm.registerListener(l, mag, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm.unregisterListener(l) }
    }
    ScreenScaffold(tr("پیکان روی دوربین", "سهم على الكاميرا", "Camera arrow"), onBack) {
        Box(Modifier.fillMaxSize()) {
            if (granted) {
                DisposableEffect(Unit) { onDispose { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } } }
                AndroidView(factory = { ctx ->
                    val view = PreviewView(ctx)
                    val future = ProcessCameraProvider.getInstance(ctx)
                    future.addListener({
                        val provider = future.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                        runCatching { provider.unbindAll(); provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview) }
                    }, ContextCompat.getMainExecutor(ctx))
                    view
                }, modifier = Modifier.fillMaxSize())
            } else Box(Modifier.fillMaxSize().background(Ash.Bg))
            val bearing = me?.let { Geo.bearingDeg(it.latitude, it.longitude, lat, lon) }
            val dist = me?.let { Geo.distanceM(it.latitude, it.longitude, lat, lon) }
            val target = if (bearing != null && heading != null) Track.arrowDeg(bearing, heading!!.toDouble()).toFloat() else 0f
            // shortest-way rotation so the arrow never spins the long way round 0°/360°
            val acc = remember { FloatArray(1) }
            acc[0] += ((target - acc[0] % 360f + 540f) % 360f) - 180f
            val reduce = LocalReduceMotion.current
            val angle by animateFloatAsState(acc[0], if (reduce) spring(stiffness = 10_000f) else spring(dampingRatio = 0.8f, stiffness = 120f), label = "arrow")
            Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xCC080807)).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = Ash.GoldLight, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(dist?.let { Geo.formatDistance(it) } ?: tr("در انتظار موقعیت GPS...", "بانتظار موقع GPS...", "Waiting for a GPS fix..."), color = Ash.Cream, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    if (lowAccuracy) Text(tr("قطب‌نما دقیق نیست؛ گوشی را به شکل ۸ در هوا بچرخانید.", "البوصلة غير دقيقة؛ حرّك الهاتف على شكل ٨.", "Compass is inaccurate; move the phone in a figure 8."), color = Ash.Red, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
                if (bearing != null && heading != null) Icon3D(R.drawable.ic3d_backhand_index_pointing_up, 170.dp, Modifier.graphicsLayer { rotationZ = angle })
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!granted) GoldButton(tr("اجازهٔ دوربین", "السماح بالكاميرا", "Allow camera"), { launcher.launch(Manifest.permission.CAMERA) })
                    Text(tr("گوشی را صاف جلوی خود نگه دارید. جهت مستقیم است، نه مسیر خیابان؛ برای راه رفتن از «مسیر پیاده» استفاده کنید. تصویری ذخیره نمی‌شود.", "أمسك الهاتف مستقيمًا أمامك. الاتجاه مباشر وليس مسار الشارع؛ للمشي استخدم «مسار المشي». لا تُحفظ صور.", "Hold the phone upright in front of you. This is the straight-line direction, not the street path; use «Walking route» to walk. No image is stored."),
                        color = Ash.Cream, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xCC080807)).padding(10.dp))
                }
            }
        }
    }
}
