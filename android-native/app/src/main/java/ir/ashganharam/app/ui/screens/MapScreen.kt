package ir.ashganharam.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Bootstrap
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.IraqArea
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.routing.NavProgress
import ir.ashganharam.app.core.routing.RouteStep
import ir.ashganharam.app.core.routing.StepType
import ir.ashganharam.app.core.search.SearchIndex
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.style.sources.GeoJsonOptions
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.SavedPlace
import ir.ashganharam.app.core.routing.RouteOutcome
import ir.ashganharam.app.mesh.SosRepo
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.PickedPoint
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.Pill
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.components.enterStagger
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

val categoryColors = mapOf(
    "water" to "#4FA3E0", "medical" to "#E06C6C", "pharmacy" to "#5FC48A", "toilet" to "#9C8FD6",
    "food" to "#E0A64F", "accommodation" to "#C98BD9", "mosque" to "#E5B65D", "police" to "#6C8FE0",
    "rest" to "#8FB8A8", "transport" to "#B5AA98",
)

/** Area covered by the bundled tiles, search and walking graph: the whole of Iraq. */
object MapArea {
    val bounds: LatLngBounds = LatLngBounds.from(IraqArea.CAM_MAX_LAT, IraqArea.CAM_MAX_LON, IraqArea.CAM_MIN_LAT, IraqArea.CAM_MIN_LON)
    const val KARBALA_LAT = IraqArea.KARBALA_LAT
    const val KARBALA_LON = IraqArea.KARBALA_LON
    /** Inside Iraq (or within GPS accuracy of the border). */
    fun contains(lat: Double, lon: Double) = IraqArea.classify(lat, lon) != IraqArea.Where.OUTSIDE
}

data class MapSelection(val id: String, val name: String, val kind: String, val lat: Double, val lon: Double, val sourceNote: String)

private fun bitmapFromRes(c: Context, res: Int, sizePx: Int, ring: Int = 0xFFC99A43.toInt()): Bitmap {
    val d = ContextCompat.getDrawable(c, res)!!
    val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(b)
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF151310.toInt() })
    val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ring; style = Paint.Style.STROKE; strokeWidth = sizePx * 0.06f }
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f - ringStroke.strokeWidth, ringStroke)
    val pad = (sizePx * 0.18f).toInt()
    d.setBounds(pad, pad, sizePx - pad, sizePx - pad)
    d.draw(canvas)
    return b
}

/** A MapView bound to the composition's lifecycle, frame-capped on weak phones. */
@Composable
fun rememberOfflineMapView(): MapView {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val perf = LocalPerf.current
    val mapView = remember { MapView(context).apply { onCreate(null); setMaximumFps(perf.mapMaxFps) } }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    return mapView
}

/** Common camera limits: the camera stays over Iraq (so it never shows an empty map). */
fun configureMap(m: MapLibreMap) {
    m.uiSettings.isLogoEnabled = false
    m.uiSettings.isAttributionEnabled = false
    m.uiSettings.isCompassEnabled = true
    m.uiSettings.isTiltGesturesEnabled = false
    m.setMinZoomPreference(5.2)
    m.setMaxZoomPreference(18.5)
    m.setLatLngBoundsForCameraTarget(MapArea.bounds)
}

/** What the GPS button found. */
enum class GpsState { NONE, WAITING, INSIDE, NEAR_BORDER, OUTSIDE, NO_FIX }

/** A quick destination in the search panel. */
private data class QuickPick(val id: String, val label: String, val icon: Int)

/** Text of one manoeuvre in the current language. */
fun stepText(s: RouteStep): String {
    val dir = Geo.compassFa(s.bearingDeg)
    val dist = Geo.formatDistance(s.distanceM)
    val head = when (s.type) {
        StepType.DEPART -> tr("حرکت به سمت $dir", "انطلق باتجاه $dir", "Head $dir")
        StepType.CONTINUE -> tr("مستقیم ادامه دهید", "تابع مباشرةً", "Continue straight")
        StepType.SLIGHT_LEFT -> tr("کمی به چپ", "انعطف قليلًا يسارًا", "Bear left")
        StepType.LEFT -> tr("به چپ بپیچید", "انعطف يسارًا", "Turn left")
        StepType.SHARP_LEFT -> tr("تند به چپ بپیچید", "انعطف بحدة يسارًا", "Sharp left")
        StepType.SLIGHT_RIGHT -> tr("کمی به راست", "انعطف قليلًا يمينًا", "Bear right")
        StepType.RIGHT -> tr("به راست بپیچید", "انعطف يمينًا", "Turn right")
        StepType.SHARP_RIGHT -> tr("تند به راست بپیچید", "انعطف بحدة يمينًا", "Sharp right")
        StepType.U_TURN -> tr("دور بزنید", "استدر للخلف", "Make a U-turn")
        StepType.ENTER_CORRIDOR -> tr("وارد مسیر پیاده‌روی اربعین شوید", "ادخل طريق مشاية الأربعين", "Join the Arbaeen walking route")
        StepType.ARRIVE -> return tr("به مقصد رسیدید", "وصلت إلى الوجهة", "You have arrived")
    }
    return head + tr("، سپس $dist", "، ثم $dist", ", then $dist") + (if (s.corridor) tr(" (مسیر اربعین)", " (طريق الأربعين)", " (Arbaeen route)") else "")
}

private fun stepArrow(t: StepType) = when (t) {
    StepType.LEFT, StepType.SHARP_LEFT -> "↰"; StepType.SLIGHT_LEFT -> "↖"
    StepType.RIGHT, StepType.SHARP_RIGHT -> "↱"; StepType.SLIGHT_RIGHT -> "↗"
    StepType.U_TURN -> "↶"; StepType.ARRIVE -> "◎"; StepType.ENTER_CORRIDOR -> "⇡"; else -> "↑"
}

private fun kindLabel(app: AshganApplication, kind: String) = when (kind) {
    "holy" -> tr("زیارتی", "مزار", "Shrine"); "mawkib" -> tr("موکب", "موكب", "Mawkib"); "sos" -> "SOS"
    "caravan" -> tr("کاروان", "القافلة", "Caravan"); "pin" -> tr("نقطه", "نقطة", "Point"); "hazard" -> tr("خطر", "خطر", "Hazard")
    "city" -> tr("شهر", "مدينة", "City"); "town" -> tr("شهرک", "بلدة", "Town"); "village" -> tr("روستا", "قرية", "Village")
    "street" -> tr("خیابان", "شارع", "Street"); "suburb", "hood" -> tr("محله", "حي", "District")
    "religious" -> tr("مذهبی", "ديني", "Religious"); "spot" -> tr("شارژ / آب سرد", "شحن / ماء بارد", "Charging / cold water")
    else -> app.content.categoryLabel(kind)
}

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(app: AshganApplication, route: Route.MapR, onBack: (() -> Unit)?, nav: Navigator) {
    if (!LocalPerf.current.mapSupported) {
        // MapLibre needs OpenGL ES 3.0; a few very old phones (some Android 5 models) only have 2.0. Everything else
        // (search, services list, routes text, SOS, chat) still works.
        ir.ashganharam.app.ui.components.ScreenScaffold(tr("نقشه", "الخريطة", "Map"), onBack) {
            ir.ashganharam.app.ui.components.EmptyState(ir.ashganharam.app.R.drawable.ic3d_world_map,
                tr("نقشه روی این گوشی نمایش داده نمی‌شود", "لا تُعرض الخريطة على هذا الهاتف", "The map cannot be shown on this phone"),
                tr("پردازندهٔ گرافیکی این گوشی OpenGL ES 3 ندارد. فهرست خدمات، مسیرها، کمک اضطراری و پیام‌ها کار می‌کنند.", "معالج الرسوميات في هذا الهاتف لا يدعم OpenGL ES 3. قائمة الخدمات والمسارات والطوارئ والرسائل تعمل.", "This phone's graphics chip lacks OpenGL ES 3. Services list, routes, emergency help and messages still work."))
            ir.ashganharam.app.ui.components.GoldButton(tr("فهرست خدمات", "قائمة الخدمات", "Services list"), { nav.go(Route.Services) }, Modifier.padding(16.dp))
        }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val perf = LocalPerf.current
    val reduce = LocalReduceMotion.current
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var selection by remember { mutableStateOf<MapSelection?>(null) }
    var filter by remember { mutableStateOf(route.category) }
    var locationOn by remember { mutableStateOf(false) }
    var gps by remember { mutableStateOf(GpsState.NONE) }
    var styleError by remember { mutableStateOf<String?>(null) }
    val saved by app.settings.saved.collectAsState()
    val mawkibs by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val sosRows by app.mesh.sos.collectAsState(initial = emptyList())
    val showCorridors by app.settings.flag(Keys.LAYER_CORRIDORS, true).collectAsState()
    val showServices by app.settings.flag(Keys.LAYER_SERVICES, true).collectAsState()
    val showMawkibs by app.settings.flag(Keys.LAYER_MAWKIBS, true).collectAsState()
    // search
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchIndex.Hit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var pickList by remember { mutableStateOf<Pair<String, List<MapSelection>>?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    // routing
    var routeTarget by remember { mutableStateOf(if (route.routeTo && route.lat != null && route.lon != null) PickedPoint(route.lat, route.lon) else null) }
    var routeLabel by remember { mutableStateOf(route.label ?: tr("مقصد", "الوجهة", "Destination")) }
    var routeStart by remember { mutableStateOf(if (route.fromLat != null && route.fromLon != null) PickedPoint(route.fromLat, route.fromLon) else null) }
    var routeStartIsMe by remember { mutableStateOf(false) }
    var routeResult by remember { mutableStateOf<RouteOutcome?>(null) }
    var routing by remember { mutableStateOf(false) }
    var stepsOpen by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<NavProgress?>(null) }

    val mapView = rememberOfflineMapView()

    fun myLocationInside(): PickedPoint? = (map?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation ?: LocationHelper.lastKnown(context))
        ?.let { if (MapArea.contains(it.latitude, it.longitude)) PickedPoint(it.latitude, it.longitude) else null }

    /** Reference point for "nearest …": my position inside Iraq, else the map centre. */
    fun reference(): PickedPoint = myLocationInside() ?: map?.cameraPosition?.target?.let { PickedPoint(it.latitude, it.longitude) }
        ?: PickedPoint(MapArea.KARBALA_LAT, MapArea.KARBALA_LON)

    fun activateLocation(): Boolean {
        val m = map ?: return false
        val s = style ?: return false
        if (!LocationHelper.hasPermission(context)) return false
        return runCatching {
            val lc = m.locationComponent
            if (!lc.isLocationComponentActivated) {
                val opts = LocationComponentOptions.builder(context)
                    .accuracyAlpha(0.18f).accuracyColor(0xFFC99A43.toInt())
                    .foregroundTintColor(0xFFE5B65D.toInt()).backgroundTintColor(0xFF080807.toInt())
                    .bearingTintColor(0xFFE5B65D.toInt())
                    .pulseEnabled(!perf.lite && !reduce).pulseColor(0xFFC99A43.toInt())
                    .build()
                lc.activateLocationComponent(LocationComponentActivationOptions.builder(context, s)
                    .locationComponentOptions(opts).useDefaultLocationEngine(true).build())
            }
            lc.isLocationComponentEnabled = true
            lc.renderMode = RenderMode.COMPASS   // heading arrow + accuracy circle
            locationOn = true
            true
        }.getOrDefault(false)
    }

    /** GPS button: inside Iraq → centre on me with accuracy circle and heading; outside → say so, keep the map. */
    fun locateMe() {
        if (!activateLocation()) return
        gps = GpsState.WAITING
        scope.launch {
            val lc = map?.locationComponent
            val loc = lc?.lastKnownLocation?.takeIf { System.currentTimeMillis() - it.time < 120_000 } ?: LocationHelper.current(context, 15000) ?: lc?.lastKnownLocation
            if (loc == null) { gps = GpsState.NO_FIX; return@launch }
            when (IraqArea.classify(loc.latitude, loc.longitude, loc.accuracy.toDouble())) {
                IraqArea.Where.OUTSIDE -> { gps = GpsState.OUTSIDE; runCatching { lc?.cameraMode = CameraMode.NONE } }
                IraqArea.Where.NEAR_BORDER -> gps = GpsState.NEAR_BORDER
                IraqArea.Where.INSIDE -> gps = GpsState.INSIDE
            }
            if (gps != GpsState.OUTSIDE) {
                runCatching { lc?.forceLocationUpdate(loc) }
                runCatching { lc?.cameraMode = CameraMode.TRACKING; lc?.zoomWhileTracking(16.5, if (reduce) 0 else 900) }
                    .onFailure { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 16.5)) }
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) locateMe()
    }

    fun computeRoute(fromMeForce: Boolean = false) {
        val t = routeTarget ?: return
        val start = (if (fromMeForce) null else routeStart) ?: myLocationInside()?.also { routeStartIsMe = true; routeStart = null }
        if (start == null) {
            routeResult = RouteOutcome.Failed(tr("نقطهٔ شروع را انتخاب کنید: روی نقشه انگشت را نگه دارید (لمس طولانی). موقعیت GPS شما داخل عراق نیست یا هنوز پیدا نشده.",
                "اختر نقطة البداية: اضغط مطولًا على الخريطة. موقعك ليس داخل العراق أو لم يُحدَّد بعد.",
                "Choose a start point: long-press the map. Your GPS position is not inside Iraq or not found yet."))
            return
        }
        routing = true
        scope.launch {
            routeResult = app.routing.route(start.lat, start.lon, t.lat, t.lon)
            routing = false
        }
    }

    fun routeTo(sel: MapSelection) {
        routeTarget = PickedPoint(sel.lat, sel.lon); routeLabel = sel.name; routeResult = null; follow = false; progress = null
        selection = null; computeRoute()
    }

    fun select(sel: MapSelection, zoom: Double = 16.0) {
        selection = sel; searchOpen = false; pickList = null
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(sel.lat, sel.lon), zoom), if (reduce) 1 else 900)
    }

    fun sourceNote(kind: String) = when (kind) {
        "holy" -> tr("مختصات تعیین‌شده توسط تیم پروژه / OSM", "إحداثيات من فريق المشروع / OSM", "Coordinates from the project team / OSM")
        "mawkib" -> tr("ثبت‌شده توسط کاربر، تأییدنشده", "سجّله مستخدم، غير موثَّق", "Registered by a user, unverified")
        "sos" -> tr("درخواست کمک از شبکهٔ آفلاین", "طلب مساعدة من الشبكة دون إنترنت", "Help request from the offline network")
        "caravan" -> tr("آخرین موقعیتی که این همسفر در کاروان فرستاده", "آخر موقع أرسله هذا الرفيق في القافلة", "Last position this member shared in the caravan")
        "hazard" -> tr("گزارش امضاشدهٔ یک زائر روی شبکه؛ تأییدنشده", "بلاغ موقّع من زائر على الشبكة؛ غير موثَّق", "A pilgrim's signed report on the network; unverified")
        "cpin" -> tr("نقطهٔ مشترک کاروان (رمزنگاری‌شده، فقط اعضا می‌بینند)", "نقطة مشتركة للقافلة (مشفّرة، للأعضاء فقط)", "Shared caravan pin (encrypted, members only)")
        "access", "women" -> tr("گزارش زائرها روی شبکه یا خبر منبع‌دار (جای عمود تخمینی)؛ تأییدنشده", "بلاغ زوار أو خبر موثّق المصدر (موقع العمود تقديري)؛ غير موثَّق", "Pilgrims' report or a sourced news item (pole position estimated); unverified")
        "pin" -> tr("نقطه‌ای که روی نقشه انتخاب کردید", "نقطة اخترتها على الخريطة", "A point you picked on the map")
        "spot" -> tr("گزارش امضاشدهٔ زائرها (۱۲ ساعت)؛ تأییدنشده", "بلاغ موقّع من الزوار (١٢ ساعة)؛ غير موثَّق", "Pilgrims' signed report (12 h); unverified")
        else -> tr("دادهٔ OpenStreetMap — روی زمین تأیید نشده", "بيانات OpenStreetMap — غير موثَّقة ميدانيًا", "OpenStreetMap data — not verified on the ground")
    }

    fun nearestService(cats: Set<String>, label: String) {
        val r = reference()
        val best = app.content.servicePoints.asSequence().filter { it.category in cats }
            .minByOrNull { Geo.distanceM(r.lat, r.lon, it.lat, it.lon) }
        if (best == null) { info = tr("موردی پیدا نشد.", "لم يُعثر على شيء.", "Nothing found."); return }
        val sel = MapSelection(best.id, best.name.ifBlank { label }, best.category, best.lat, best.lon, sourceNote(best.category))
        select(sel); routeTo(sel)
    }

    fun quick(id: String) {
        val holy = app.content.holyPlaces.firstOrNull { it.id == id }
        if (holy != null) { val sel = MapSelection(holy.id, holy.nameFa, "holy", holy.lat, holy.lon, sourceNote("holy")); select(sel); routeTo(sel); return }
        when (id) {
            "water" -> nearestService(setOf("water"), tr("آب", "ماء", "Water"))
            "medical" -> nearestService(setOf("medical"), tr("درمانگاه", "مستوصف", "Clinic"))
            "mawkib" -> {
                val r = reference()
                val best = mawkibs.filter { !it.deleted }.minByOrNull { Geo.distanceM(r.lat, r.lon, it.lat, it.lon) }
                if (best == null) info = tr("هنوز موکبی از شبکهٔ آفلاین دریافت نشده است. موکب‌ها را صاحبانشان ثبت می‌کنند و با نزدیک شدن به آن‌ها می‌رسند.",
                    "لم يصل أي موكب عبر الشبكة بعد. يسجّل أصحاب المواكب مواكبهم وتصل عند الاقتراب منها.",
                    "No mawkib has arrived over the offline network yet. Owners register them; they arrive as you get near.")
                else { val sel = MapSelection(best.id, best.name, "mawkib", best.lat, best.lon, sourceNote("mawkib")); select(sel); routeTo(sel) }
            }
            "caravan" -> scope.launch {
                val list = app.caravan.memberLocations().map {
                    MapSelection("cv-" + it.key, it.name + " • " + it.caravanName + " • " + agoLabel(it.atMs), "caravan", it.lat, it.lon, sourceNote("caravan"))
                }
                if (list.isEmpty()) info = tr("هنوز هیچ همسفری موقعیتش را در کاروان نفرستاده. در صفحهٔ کاروان «ارسال موقعیت من» را بزنید.",
                    "لم يشارك أي رفيق موقعه في القافلة بعد. اضغط «أرسل موقعي» في صفحة القافلة.",
                    "No member has shared a position in the caravan yet. Tap \"Share my location\" on the caravan page.")
                else pickList = tr("اعضای کاروان", "أفراد القافلة", "Caravan members") to list
            }
            "sos" -> {
                val open = SosRepo.cards(sosRows, System.currentTimeMillis()).filter { !it.view.isClosed && it.view.lat != null && it.view.lon != null }
                if (open.isEmpty()) info = tr("درخواست کمک فعالی با موقعیت وجود ندارد.", "لا توجد طلبات مساعدة نشطة بموقع.", "No active help request with a location.")
                else pickList = tr("درخواست‌های کمک فعال", "طلبات المساعدة النشطة", "Active help requests") to open.map {
                    MapSelection(it.view.sosId, tr("کمک: ", "مساعدة: ", "Help: ") + it.view.requesterName, "sos", it.view.lat!!, it.view.lon!!, sourceNote("sos"))
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        mapView.getMapAsync { m ->
            map = m
            configureMap(m)
            val focus = app.content.holyPlaces.firstOrNull { it.id == route.focusId }
            val target = when {
                route.lat != null && route.lon != null -> LatLng(route.lat, route.lon)
                focus != null -> LatLng(focus.lat, focus.lon)
                else -> LatLng(MapArea.KARBALA_LAT, MapArea.KARBALA_LON)
            }
            m.cameraPosition = CameraPosition.Builder().target(target).zoom(if (route.lat != null || focus != null) 16.0 else 13.8).build()
            val json = runCatching { Bootstrap.styleFile(context).readText() }.getOrNull()
                ?: runCatching { Bootstrap.renderStyle(context.assets.open(Bootstrap.STYLE_ASSET).bufferedReader().use { it.readText() }, Bootstrap.mbtilesFile(context).absolutePath) }.getOrNull()
            if (json == null) { styleError = tr("سبک نقشه پیدا نشد", "لم يُعثر على نمط الخريطة", "Map style not found"); return@getMapAsync }
            m.setStyle(Style.Builder().fromJson(json)) { s ->
                s.addImage("holy-icon", bitmapFromRes(context, R.drawable.ic3d_mosque, 96))
                s.addImage("mawkib-icon", bitmapFromRes(context, R.drawable.ic3d_tent, 84, 0xFF4F9B70.toInt()))
                s.addImage("sos-icon", bitmapFromRes(context, R.drawable.ic3d_police_car_light, 84, 0xFFD94848.toInt()))
                s.addImage("caravan-icon", bitmapFromRes(context, R.drawable.ic3d_busts_in_silhouette, 84, 0xFFE5B65D.toInt()))
                // Service points are clustered: 32k points of all Iraq stay smooth at every zoom.
                s.addSource(GeoJsonSource("svc-src", GeoJsonOptions().withCluster(true).withClusterMaxZoom(15)
                    .withClusterRadius(perf.clusterRadius)))
                s.addSource(GeoJsonSource("holy-src", FeatureCollection.fromFeatures(app.content.holyPlaces.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                        addStringProperty("id", p.id); addStringProperty("name", p.nameFa); addStringProperty("kind", "holy")
                        addNumberProperty("major", if (p.major) 1 else 0)
                    }
                })))
                s.addSource(GeoJsonSource("mawkib-src"))
                s.addSource(GeoJsonSource("sos-src"))
                s.addSource(GeoJsonSource("crowd-src"))
                s.addSource(GeoJsonSource("hazard-src"))
                s.addImage("hazard-icon", bitmapFromRes(context, R.drawable.ic3d_warning, 84, 0xFFE08A3C.toInt()))
                s.addSource(GeoJsonSource("cpin-src"))
                s.addImage("cpin-icon", bitmapFromRes(context, R.drawable.ic3d_pushpin, 84, 0xFFE5B65D.toInt()))
                s.addSource(GeoJsonSource("access-src"))
                s.addImage("access-icon", bitmapFromRes(context, R.drawable.ic3d_manual_wheelchair, 84, 0xFF5B8DEF.toInt()))
                s.addSource(GeoJsonSource("women-src"))
                s.addSource(GeoJsonSource("spot-src"))
                s.addImage("spot-icon", bitmapFromRes(context, R.drawable.ic3d_electric_plug, 84, 0xFF5BC0D9.toInt()))
                s.addImage("women-icon", bitmapFromRes(context, R.drawable.ic3d_female_sign, 84, 0xFFE07AB8.toInt()))
                s.addSource(GeoJsonSource("caravan-src"))
                s.addSource(GeoJsonSource("route-src"))
                s.addSource(GeoJsonSource("start-src"))
                val colorExpr = Expression.match(
                    Expression.get("kind"), Expression.color(0xFFB5AA98.toInt()),
                    *categoryColors.flatMap { (k, v) -> listOf(Expression.stop(k, Expression.color(android.graphics.Color.parseColor(v)))) }.toTypedArray(),
                )
                s.addLayer(LineLayer("route-casing", "route-src").withProperties(
                    PropertyFactory.lineColor("#080807"), PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(8, 4f), Expression.stop(17, 11f))),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
                s.addLayer(LineLayer("route-line", "route-src").withProperties(
                    PropertyFactory.lineColor("#E5B65D"), PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(8, 2.5f), Expression.stop(17, 7f))),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
                s.addLayer(CircleLayer("svc-cluster", "svc-src").withProperties(
                    PropertyFactory.circleColor(Expression.step(Expression.get("point_count"), Expression.color(0xCC8C6A2E.toInt()),
                        Expression.stop(50, Expression.color(0xDDAA8036.toInt())), Expression.stop(500, Expression.color(0xEEC99A43.toInt())))),
                    PropertyFactory.circleRadius(Expression.step(Expression.get("point_count"), Expression.literal(13f),
                        Expression.stop(50, 17f), Expression.stop(500, 22f))),
                    PropertyFactory.circleStrokeColor("#080807"), PropertyFactory.circleStrokeWidth(1.5f),
                ).withFilter(Expression.has("point_count")).apply { minZoom = 8f })
                s.addLayer(SymbolLayer("svc-cluster-count", "svc-src").withProperties(
                    PropertyFactory.textField(Expression.toString(Expression.get("point_count_abbreviated"))), PropertyFactory.textFont(arrayOf("noto_sans_bold")),
                    PropertyFactory.textSize(11f), PropertyFactory.textColor("#080807"), PropertyFactory.textAllowOverlap(true), PropertyFactory.textIgnorePlacement(true),
                ).withFilter(Expression.has("point_count")).apply { minZoom = 8f })
                s.addLayer(
                    CircleLayer("svc-layer", "svc-src").withProperties(
                        PropertyFactory.circleColor(colorExpr),
                        PropertyFactory.circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(12, 3.5f), Expression.stop(17, 8f))),
                        PropertyFactory.circleStrokeColor("#080807"),
                        PropertyFactory.circleStrokeWidth(1.2f),
                    ).withFilter(Expression.not(Expression.has("point_count"))).apply { minZoom = 8f }
                )
                s.addLayer(CircleLayer("start-layer", "start-src").withProperties(
                    PropertyFactory.circleColor("#4F9B70"), PropertyFactory.circleRadius(8f), PropertyFactory.circleStrokeColor("#F1E9D9"), PropertyFactory.circleStrokeWidth(2f)))
                fun pinLayer(id: String, src: String, icon: String, color: String, minZ: Float) = SymbolLayer(id, src).withProperties(
                    PropertyFactory.iconImage(icon), PropertyFactory.iconSize(0.5f), PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.textField(Expression.get("name")), PropertyFactory.textFont(arrayOf("noto_sans_bold")),
                    PropertyFactory.textSize(12f), PropertyFactory.textColor(color), PropertyFactory.textHaloColor("#080807"),
                    PropertyFactory.textHaloWidth(1.6f), PropertyFactory.textOffset(arrayOf(0f, 1.9f)), PropertyFactory.textAnchor("top"),
                    PropertyFactory.textOptional(true),
                ).apply { minZoom = minZ }
                s.addLayer(pinLayer("mawkib-layer", "mawkib-src", "mawkib-icon", "#8FD3A8", 11f))
                s.addLayer(pinLayer("caravan-layer", "caravan-src", "caravan-icon", "#E5B65D", 0f))
                s.addLayer(pinLayer("holy-layer", "holy-src", "holy-icon", "#E5B65D", 0f).withProperties(
                    PropertyFactory.iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(5, Expression.product(Expression.literal(0.3f), Expression.sum(Expression.literal(1f), Expression.get("major")))), Expression.stop(13, 0.55f))),
                    PropertyFactory.textSize(13f)))
                // §2.2 crowd heat: one soft disc per ~150 m cell, coloured quiet → very crowded (anonymous reports, last 10 min)
                s.addLayer(CircleLayer("crowd-layer", "crowd-src").withProperties(
                    PropertyFactory.circleRadius(Expression.interpolate(Expression.exponential(2f), Expression.zoom(), Expression.stop(11, 3f), Expression.stop(17, 70f))),
                    PropertyFactory.circleColor(Expression.match(Expression.get("lv"), Expression.color(0xFF4F9B70.toInt()),
                        Expression.stop(1, Expression.color(0xFFE5B65D.toInt())), Expression.stop(2, Expression.color(0xFFE08A3C.toInt())), Expression.stop(3, Expression.color(0xFFD94848.toInt())))),
                    PropertyFactory.circleOpacity(0.38f), PropertyFactory.circleBlur(0.6f)))
                s.addLayer(pinLayer("cpin-layer", "cpin-src", "cpin-icon", "#E5B65D", 0f))
                s.addLayer(pinLayer("access-layer", "access-src", "access-icon", "#9DBBF5", 10f))
                s.addLayer(pinLayer("women-layer", "women-src", "women-icon", "#F0A8D2", 10f))
                s.addLayer(pinLayer("spot-layer", "spot-src", "spot-icon", "#9FDCEB", 11f))
                s.addLayer(pinLayer("hazard-layer", "hazard-src", "hazard-icon", "#E08A3C", 0f))
                s.addLayer(pinLayer("sos-layer", "sos-src", "sos-icon", "#FF8A8A", 0f))
                style = s
                if (LocationHelper.hasPermission(context)) activateLocation()
                if (routeTarget != null) computeRoute()
            }
            m.addOnMapClickListener { point ->
                val sp = m.projection.toScreenLocation(point)
                val box = android.graphics.RectF(sp.x - 28, sp.y - 28, sp.x + 28, sp.y + 28)
                val cluster = m.queryRenderedFeatures(box, "svc-cluster").firstOrNull()
                if (cluster != null) {
                    (cluster.geometry() as? Point)?.let { c -> m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(c.latitude(), c.longitude()), m.cameraPosition.zoom + 2.2), 600) }
                    return@addOnMapClickListener true
                }
                val f = m.queryRenderedFeatures(box, "sos-layer", "hazard-layer", "cpin-layer", "access-layer", "women-layer", "spot-layer", "holy-layer", "caravan-layer", "mawkib-layer", "svc-layer").firstOrNull()
                if (f == null) { selection = null; return@addOnMapClickListener false }
                val pt = f.geometry() as? Point ?: return@addOnMapClickListener false
                val kind = f.getStringProperty("kind") ?: ""
                val name = f.getStringProperty("name").orEmpty().ifBlank { app.content.categoryLabel(kind) + tr(" (بدون نام)", " (بلا اسم)", " (no name)") }
                selection = MapSelection(f.getStringProperty("id") ?: "", name, kind, pt.latitude(), pt.longitude(), sourceNote(kind))
                true
            }
            m.addOnMapLongClickListener { p ->
                if (routeTarget != null) {
                    routeStart = PickedPoint(p.latitude, p.longitude); routeStartIsMe = false; follow = false
                    computeRoute(); true
                } else {
                    selection = MapSelection("pin-" + System.currentTimeMillis(), tr("نقطهٔ انتخابی", "النقطة المختارة", "Dropped pin"), "pin", p.latitude, p.longitude, sourceNote("pin"))
                    true
                }
            }
        }
    }

    // Marker drop-in: pins fall in with a little overshoot when their data appears (off with reduce motion / lite).
    fun dropIn(s: Style, layerId: String, base: Float) {
        val layer = s.getLayer(layerId) as? SymbolLayer ?: return
        if (reduce || perf.lite) return
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520; interpolator = android.view.animation.OvershootInterpolator(2.2f)
            addUpdateListener { a ->
                val v = a.animatedValue as Float
                runCatching { layer.setProperties(PropertyFactory.iconTranslate(arrayOf(0f, -26f * (1f - v.coerceAtMost(1f)))),
                    PropertyFactory.iconOpacity(v.coerceIn(0f, 1f)), PropertyFactory.textOpacity(v.coerceIn(0f, 1f))) }
            }
            start()
        }
    }

    LaunchedEffect(style) { style?.let { dropIn(it, "holy-layer", 0.55f) } }

    // Service points (filtered by the chip) are turned into GeoJSON off the main thread.
    LaunchedEffect(style, filter, showServices) {
        val s = style ?: return@LaunchedEffect
        val f = filter
        val fc = withContext(Dispatchers.Default) {
            FeatureCollection.fromFeatures(if (!showServices && f == null) emptyList() else app.content.servicePoints.asSequence().filter { f == null || it.category == f }.map { p ->
                Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                    addStringProperty("id", p.id); addStringProperty("name", p.name); addStringProperty("kind", p.category)
                }
            }.toList())
        }
        (s.getSource("svc-src") as? GeoJsonSource)?.setGeoJson(fc)
    }
    LaunchedEffect(style, mawkibs, showMawkibs) {
        val s = style ?: return@LaunchedEffect
        val blocked = app.settings.blocked.value
        (s.getSource("mawkib-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(
            if (!showMawkibs) emptyList() else mawkibs.filter { it.id !in blocked && it.ownerKeyId !in blocked }.map { mk ->
                Feature.fromGeometry(Point.fromLngLat(mk.lon, mk.lat)).apply {
                    addStringProperty("id", mk.id); addStringProperty("name", mk.name); addStringProperty("kind", "mawkib")
                }
            }))
        if (mawkibs.isNotEmpty()) dropIn(s, "mawkib-layer", 0.5f)
    }
    val crowdRows by app.rescue.flow(ir.ashganharam.app.mesh.MeshManager.CROWD).collectAsState(initial = emptyList())
    val hazardRows by app.rescue.flow(ir.ashganharam.app.mesh.MeshManager.HAZARD).collectAsState(initial = emptyList())
    val hazardVotes by app.rescue.flow(ir.ashganharam.app.mesh.MeshManager.HAZARD_VOTE).collectAsState(initial = emptyList())
    LaunchedEffect(style, crowdRows, hazardRows, hazardVotes) {
        val s = style ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        val cells = ir.ashganharam.app.core.rescue.Crowd.aggregate(crowdRows.mapNotNull { e -> runCatching { org.json.JSONObject(e.extra ?: "{}") }.getOrNull()?.let {
            ir.ashganharam.app.core.rescue.Crowd.Report(e.senderKeyId, it.optString("gh"), it.optInt("nb"), e.createdAtMs) } }, now)
        (s.getSource("crowd-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(cells.map { c ->
            Feature.fromGeometry(Point.fromLngLat(c.lon, c.lat)).apply { addNumberProperty("lv", c.level) } }))
        val live = hazardRows.filter { h -> h.lat != null && h.lon != null && ir.ashganharam.app.core.rescue.Hazard.state(h.senderKeyId, hazardVotes.filter { it.refId == h.messageId }.mapNotNull { v ->
            runCatching { org.json.JSONObject(v.extra ?: "{}") }.getOrNull()?.let { ir.ashganharam.app.core.rescue.Hazard.Vote(v.senderKeyId, it.optBoolean("up"), v.createdAtMs) } }).first != ir.ashganharam.app.core.rescue.Hazard.State.FADED }
        app.routing.avoid = if (!app.settings.isOn(Keys.ROUTE_AVOID, true)) emptyList() else
            live.map { h -> ir.ashganharam.app.core.routing.Avoid.fromHazard(runCatching { org.json.JSONObject(h.extra ?: "{}").optString("ty") }.getOrDefault(""), h.lat!!, h.lon!!) } +
            cells.mapNotNull { c -> ir.ashganharam.app.core.routing.Avoid.fromCrowd(c.level, c.lat, c.lon) }
        (s.getSource("hazard-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(live.map { h ->
            Feature.fromGeometry(Point.fromLngLat(h.lon!!, h.lat!!)).apply {
                val ty = runCatching { org.json.JSONObject(h.extra ?: "{}").optString("ty") }.getOrDefault("")
                addStringProperty("id", h.messageId); addStringProperty("name", ir.ashganharam.app.mesh.RescueService.hazardLabel(ty)); addStringProperty("kind", "hazard") } }))
    }
    val accessRows by app.rescue.flow(ir.ashganharam.app.mesh.MeshManager.ACCESS).collectAsState(initial = emptyList())
    LaunchedEffect(style, accessRows, hazardVotes) {
        val s = style ?: return@LaunchedEffect
        val poles = Poles.get(context)
        val live = accessRows.mapNotNull { r -> runCatching { org.json.JSONObject(r.extra ?: "{}") }.getOrNull()?.let { r to it } }.filter { (r, _) -> r.lat != null && r.lon != null &&
            ir.ashganharam.app.core.rescue.Hazard.state(r.senderKeyId, hazardVotes.filter { it.refId == r.messageId }.mapNotNull { v -> runCatching { org.json.JSONObject(v.extra ?: "{}") }.getOrNull()?.let { ir.ashganharam.app.core.rescue.Hazard.Vote(v.senderKeyId, it.optBoolean("up"), v.createdAtMs) } }).first != ir.ashganharam.app.core.rescue.Hazard.State.FADED }
        fun feat(lat: Double, lon: Double, id: String, name: String, kind: String) = Feature.fromGeometry(Point.fromLngLat(lon, lat)).apply { addStringProperty("id", id); addStringProperty("name", name); addStringProperty("kind", kind) }
        val wc = live.filter { it.second.optString("ty") != "women" }.map { (r, p) -> feat(r.lat!!, r.lon!!, r.messageId, ir.ashganharam.app.mesh.RescueService.accessLabel(p.optString("ty")), "access") } +
            listOfNotNull(poles.position(1182)?.let { feat(it.first, it.second, "behzisti-1182", tr("موکب بهزیستی (ویلچر) — عمود ۱۱۸۲", "موكب الرعاية (كراسي) — العمود ١١٨٢", "Behzisti (wheelchairs) — pole 1182"), "access") })
        val women = live.filter { it.second.optString("ty") == "women" }.map { (r, p) -> feat(r.lat!!, r.lon!!, r.messageId, ir.ashganharam.app.mesh.RescueService.accessLabel(p.optString("ty")), "women") } +
            listOfNotNull(poles.position(1403)?.let { feat(it.first, it.second, "zeynabiyeh-1403", tr("قرارگاه زینبیه (بانوان) — عمود ۱۴۰۳", "مقر الزينبية (نساء) — العمود ١٤٠٣", "Zeynabiyeh (women) — pole 1403"), "women") })
        (s.getSource("access-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(wc))
        (s.getSource("women-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(women))
    }
    // v1.17 §2.28: pilgrim-reported charging / cold-water points (not «probably gone» ones).
    val spotRows by app.services.flow(ir.ashganharam.app.mesh.MeshManager.SPOT).collectAsState(initial = emptyList())
    val confirmRows by app.services.flow(ir.ashganharam.app.mesh.MeshManager.CONFIRM).collectAsState(initial = emptyList())
    LaunchedEffect(style, spotRows, confirmRows) {
        val s = style ?: return@LaunchedEffect
        val votes = app.services.votes(confirmRows)
        val feats = spotRows.filter { it.lat != null && it.lon != null && ir.ashganharam.app.core.services.Confirm.state(votes, it.messageId, it.senderKeyId).first != ir.ashganharam.app.core.services.Confirm.State.GONE }.map { r ->
            val ty = runCatching { org.json.JSONObject(r.extra ?: "{}").optString("ty") }.getOrDefault("")
            Feature.fromGeometry(Point.fromLngLat(r.lon!!, r.lat!!)).apply { addStringProperty("id", r.messageId); addStringProperty("name", ir.ashganharam.app.mesh.ServiceBoardService.spotLabel(ty)); addStringProperty("kind", "spot") }
        }
        (s.getSource("spot-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(feats))
    }
    LaunchedEffect(style, sosRows) {
        val s = style ?: return@LaunchedEffect
        val open = SosRepo.cards(sosRows, System.currentTimeMillis()).filter { !it.view.isClosed && it.view.lat != null }
        (s.getSource("sos-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(open.map { c ->
            Feature.fromGeometry(Point.fromLngLat(c.view.lon!!, c.view.lat!!)).apply {
                addStringProperty("id", c.view.sosId); addStringProperty("name", tr("کمک: ", "مساعدة: ", "Help: ") + c.view.requesterName); addStringProperty("kind", "sos")
            }
        }))
        if (open.isNotEmpty()) dropIn(s, "sos-layer", 0.5f)
    }
    // Caravan members' last shared positions stay on the map (refreshed every 30 s), labelled with "last seen".
    var memberPins by remember { mutableStateOf<List<MapSelection>>(emptyList()) }
    LaunchedEffect(Unit) {
        while (true) {
            memberPins = runCatching { app.caravan.memberLocations() }.getOrDefault(emptyList()).map {
                MapSelection("cv-" + it.key, it.name + " • " + agoLabel(it.atMs), "caravan", it.lat, it.lon, sourceNote("caravan"))
            }
            kotlinx.coroutines.delay(30_000)
        }
    }
    val cver by app.caravan.extrasVersion.collectAsState()
    val caravansNow by app.caravan.caravans.collectAsState(initial = emptyList())
    LaunchedEffect(style, cver, caravansNow) {
        val s = style ?: return@LaunchedEffect
        val feats = caravansNow.filter { it.status == "active" }.flatMap { c -> app.caravan.pins(c.groupId).map { p ->
            Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply { addStringProperty("id", "cp-" + p.id); addStringProperty("name", pinLabel(p.type) + (if (p.label.isNotBlank()) " — " + p.label else "") + " • " + c.name); addStringProperty("kind", "cpin") } } }
        (s.getSource("cpin-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(feats))
    }
    LaunchedEffect(style, pickList, memberPins) {
        val s = style ?: return@LaunchedEffect
        val list = (pickList?.second.orEmpty().filter { it.kind == "caravan" } + memberPins).distinctBy { it.id }
        (s.getSource("caravan-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(list.map { c ->
            Feature.fromGeometry(Point.fromLngLat(c.lon, c.lat)).apply { addStringProperty("id", c.id); addStringProperty("name", c.name); addStringProperty("kind", "caravan") }
        }))
        if (list.isNotEmpty()) dropIn(s, "caravan-layer", 0.5f)
    }
    LaunchedEffect(style, showCorridors) {
        val s = style ?: return@LaunchedEffect
        s.layers.filter { it.id.startsWith("arbaeen") }.forEach { it.setProperties(PropertyFactory.visibility(if (showCorridors) Property.VISIBLE else Property.NONE)) }
    }
    LaunchedEffect(style, routeResult, routeStart) {
        val s = style ?: return@LaunchedEffect
        val r = routeResult
        (s.getSource("route-src") as? GeoJsonSource)?.setGeoJson(
            if (r is RouteOutcome.Ok) FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(r.points.map { Point.fromLngLat(it[1], it[0]) })))
            else FeatureCollection.fromFeatures(emptyList()))
        val st = routeStart
        (s.getSource("start-src") as? GeoJsonSource)?.setGeoJson(
            if (st != null) FeatureCollection.fromFeature(Feature.fromGeometry(Point.fromLngLat(st.lon, st.lat))) else FeatureCollection.fromFeatures(emptyList()))
        if (r is RouteOutcome.Ok && r.points.size > 1 && !follow) {
            val b = LatLngBounds.Builder(); r.points.forEach { b.include(LatLng(it[0], it[1])) }
            runCatching { map?.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 120, 300, 120, 460), if (reduce) 1 else 1000) }
        }
    }

    // Offline search (debounced); the index (~127k names of all Iraq) is loaded on first use.
    LaunchedEffect(query, searchOpen) {
        if (!searchOpen) return@LaunchedEffect
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(220)
        searching = true
        val ref = reference()
        results = withContext(Dispatchers.Default) { runCatching { app.content.searchIndex().search(q, ref.lat, ref.lon, 40) }.getOrDefault(emptyList()) }
        searching = false
    }
    LaunchedEffect(searchOpen) { if (searchOpen) launch(Dispatchers.Default) { runCatching { app.content.searchIndex() } } }

    // Follow me: camera follows with heading; progress along the route; automatic re-route when off the route.
    LaunchedEffect(follow, routeResult) {
        val m = map ?: return@LaunchedEffect
        val lc = m.locationComponent
        if (!follow) {
            if (lc.isLocationComponentActivated) runCatching { lc.cameraMode = CameraMode.NONE; lc.renderMode = RenderMode.COMPASS }
            progress = null
            return@LaunchedEffect
        }
        if (!activateLocation()) { follow = false; return@LaunchedEffect }
        runCatching { lc.cameraMode = CameraMode.TRACKING_GPS; lc.renderMode = RenderMode.GPS; lc.zoomWhileTracking(17.5, if (reduce) 0 else 800) }
        var lastReroute = 0L
        while (follow) {
            val r = routeResult as? RouteOutcome.Ok
            val loc = runCatching { lc.lastKnownLocation }.getOrNull()
            if (r != null && loc != null) {
                val p = NavProgress.of(r.points, r.steps, loc.latitude, loc.longitude)
                progress = p
                if (p.arrived) { follow = false; info = tr("به مقصد رسیدید.", "وصلت إلى الوجهة.", "You have arrived."); break }
                val now = System.currentTimeMillis()
                if (p.offRoute && now - lastReroute > 20_000 && MapArea.contains(loc.latitude, loc.longitude)) {
                    lastReroute = now
                    routeStart = null; routeStartIsMe = true
                    routeResult = app.routing.route(loc.latitude, loc.longitude, routeTarget!!.lat, routeTarget!!.lon)
                }
            }
            kotlinx.coroutines.delay(1000)
        }
    }

    Box(Modifier.fillMaxSize().background(Ash.Bg)) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ash.Surface.copy(alpha = 0.95f))
                    .border(1.dp, Ash.Border, RoundedCornerShape(20.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("بازگشت", "رجوع", "Back"), tint = Ash.Cream) }
                else Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("نقشهٔ آفلاین سراسر عراق", "خريطة العراق كاملة دون إنترنت", "Offline map of all Iraq"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                    Text(tr("بدون اینترنت • جست‌وجو و مسیریابی پیاده در همهٔ عراق • نقاط OSM و موکب‌ها تأییدنشده‌اند",
                        "دون إنترنت • بحث وتوجيه مشياً في كل العراق • نقاط OSM والمواكب غير موثَّقة",
                        "No internet • search and walking routes across Iraq • OSM points and mawkibs are unverified"),
                        color = Ash.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                }
            }
            Spacer(Modifier.height(8.dp))
            // Search bar
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Ash.Elevated.copy(alpha = 0.97f))
                    .border(1.dp, Ash.Gold.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .pressable({ searchOpen = true; pickList = null }, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌕", color = Ash.GoldLight, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(10.dp))
                Text(tr("جست‌وجوی مقصد در کل عراق (حرم، خیابان، شهر، آب…)", "ابحث عن وجهة في كل العراق (مرقد، شارع، مدينة، ماء…)", "Search all of Iraq (shrine, street, city, water…)"),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(tr("همه", "الكل", "All"), filter == null) { filter = null }
                listOf("water", "medical", "pharmacy", "toilet", "food", "accommodation", "mosque", "police").forEach { k ->
                    FilterChip(app.content.categoryLabel(k), filter == k) { filter = if (filter == k) null else k }
                }
            }
            val gpsMsg = when (gps) {
                GpsState.OUTSIDE -> tr("شما در عراق نیستید؛ موقعیت شما خارج از محدودهٔ نقشه است", "أنت لست في العراق؛ موقعك خارج نطاق الخريطة", "You are not in Iraq; your position is outside the map area")
                GpsState.NEAR_BORDER -> tr("شما نزدیک مرز عراق هستید؛ ممکن است موقعیت دقیق نباشد.", "أنت قرب حدود العراق؛ قد لا يكون الموقع دقيقًا.", "You are near the Iraqi border; the position may be off.")
                GpsState.NO_FIX -> tr("هنوز موقعیت GPS پیدا نشد؛ در فضای باز چند ثانیه صبر کنید و دوباره بزنید.", "لم يُحدَّد الموقع بعد؛ انتظر قليلًا في مكان مفتوح وأعد المحاولة.", "No GPS fix yet; wait a few seconds outdoors and try again.")
                GpsState.WAITING -> tr("در حال گرفتن موقعیت GPS...", "جارٍ تحديد الموقع...", "Getting your GPS position...")
                else -> null
            }
            AnimatedVisibility(gpsMsg != null || info != null, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut()) {
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface.copy(alpha = 0.96f))
                        .border(1.dp, if (gps == GpsState.OUTSIDE) Ash.Red.copy(alpha = 0.8f) else Ash.Gold, RoundedCornerShape(16.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(info ?: gpsMsg.orEmpty(), color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    if (gps == GpsState.OUTSIDE && info == null) Text(tr("کربلا", "كربلاء", "Karbala"), color = Ash.Bg, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Ash.Gold)
                            .pressable({ gps = GpsState.NONE; map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(MapArea.KARBALA_LAT, MapArea.KARBALA_LON), 14.5)) }, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp))
                    else Text("✕", color = Ash.Muted, modifier = Modifier.clip(CircleShape).pressable({ info = null; if (gps != GpsState.WAITING) gps = GpsState.NONE }, CircleShape).padding(6.dp))
                }
            }
            // Follow-me banner: next manoeuvre
            val r0 = routeResult
            val p0 = progress
            AnimatedVisibility(follow && r0 is RouteOutcome.Ok && p0 != null, enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
                if (r0 is RouteOutcome.Ok && p0 != null) {
                    val st = r0.steps.getOrNull(p0.stepIndex)
                    Row(
                        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Gold).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(st?.let { stepArrow(it.type) } ?: "↑", color = Ash.Bg, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (p0.offRoute) tr("از مسیر خارج شدید؛ مسیر دوباره محاسبه می‌شود", "خرجت عن المسار؛ يُعاد الحساب", "Off route; recalculating")
                                else Geo.formatDistance(p0.toNextStepM) + " — " + (st?.let { stepText(it).substringBefore(tr("، سپس", "، ثم", ", then")) } ?: ""),
                                color = Ash.Bg, style = MaterialTheme.typography.titleSmall)
                            Text(tr("باقی‌مانده: ", "المتبقي: ", "Remaining: ") + Geo.formatDistance(p0.remainingM) + " • " + walkTimeFa(kotlin.math.ceil(p0.remainingM / 75.0).toInt()),
                                color = Ash.Bg.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (styleError != null) Text(styleError!!, color = Ash.Cream, modifier = Modifier.align(Alignment.Center))

        val sheetUp = selection != null || routeTarget != null
        val fabPad by androidx.compose.animation.core.animateDpAsState(if (sheetUp) (if (stepsOpen) 420.dp else 250.dp) else 40.dp,
            if (reduce) androidx.compose.animation.core.tween(0) else androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 300f), label = "fab")
        // GPS button
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = fabPad)
                .size(56.dp).clip(CircleShape).background(if (gps == GpsState.INSIDE || gps == GpsState.NEAR_BORDER) Ash.Gold else Ash.Surface).border(1.dp, Ash.Gold.copy(alpha = 0.6f), CircleShape)
                .pressable({
                    if (LocationHelper.hasPermission(context)) locateMe()
                    else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (gps == GpsState.WAITING && !reduce) {
                val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "gps")
                val a by t.animateFloat(0.4f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(600), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
                Icon(Icons.Filled.LocationOn, tr("موقعیت من", "موقعي", "My location"), tint = Ash.GoldLight, modifier = Modifier.graphicsLayer { alpha = a })
            } else Icon(Icons.Filled.LocationOn, tr("موقعیت من", "موقعي", "My location"), tint = if (gps == GpsState.INSIDE || gps == GpsState.NEAR_BORDER) Ash.Bg else Ash.GoldLight)
        }

        Text("© OpenStreetMap contributors • VersaTiles", color = Ash.Muted, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp).background(Ash.Bg.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp))

        val sheetEnter = if (reduce) fadeIn(androidx.compose.animation.core.tween(0)) else slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 320f)) { it } + fadeIn()
        val sheetExit = if (reduce) fadeOut(androidx.compose.animation.core.tween(0)) else slideOutVertically(androidx.compose.animation.core.tween(220)) { it } + fadeOut()

        // Route sheet
        AnimatedVisibility(routeTarget != null && selection == null, modifier = Modifier.align(Alignment.BottomCenter), enter = sheetEnter, exit = sheetExit) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                    .border(1.dp, Ash.Gold.copy(alpha = 0.6f), RoundedCornerShape(24.dp)).padding(16.dp).animateContentSize()
            ) {
                Text(tr("مسیر پیاده تا: ", "مسار المشي إلى: ", "Walking route to: ") + routeLabel, color = Ash.Cream, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                when (val r = routeResult) {
                    null -> Text(if (routing) tr("در حال محاسبهٔ مسیر...", "جارٍ حساب المسار...", "Calculating the route...") else "", color = Ash.Muted)
                    is RouteOutcome.Ok -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(Geo.formatDistance(r.lengthM))
                            Pill(tr("حدود ", "نحو ", "about ") + walkTimeFa(r.walkMinutes), Ash.Green)
                            if (r.corridorM > 200) Pill(tr("اربعین: ", "الأربعين: ", "Arbaeen: ") + Geo.formatDistance(r.corridorM), Ash.GoldLight)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text((if (routeStartIsMe) tr("از موقعیت فعلی شما", "من موقعك الحالي", "From your current position") else tr("از نقطهٔ انتخابی روی نقشه", "من النقطة المختارة على الخريطة", "From the point picked on the map")) +
                            tr(" • زمان با ۴٫۵ کیلومتر در ساعت تخمین زده شده؛ در شلوغی بیشتر طول می‌کشد. مسیر از دادهٔ OSM است و روی زمین تأیید نشده.",
                                " • الوقت مقدَّر بسرعة ٤٫٥ كم/س؛ يطول في الزحام. المسار من بيانات OSM وغير موثَّق ميدانيًا.",
                                " • Time assumes 4.5 km/h; crowds make it longer. The path comes from OSM data and is not verified on the ground."),
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        if (r.avoidZones > 0) ir.ashganharam.app.ui.components.IconText(R.drawable.ic3d_warning, tr("مسیر تا جای ممکن از ", "يتجنب المسار قدر الإمكان ", "The route avoids where it can ") + Geo.faDigits("${r.avoidZones}") + tr(" محدودهٔ خطر یا ازدحامِ گزارش‌شده دوری می‌کند.", " منطقة خطر أو ازدحام مبلَّغ عنها.", " reported hazard or crowd zones."),
                            color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall, iconSize = 16.dp)
                        AnimatedVisibility(stepsOpen) {
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(top = 8.dp).fillMaxWidth().height(170.dp)) {
                                items(r.steps.size) { i ->
                                    val st = r.steps[i]
                                    val current = progress?.stepIndex == i && follow
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (current) Ash.Gold.copy(alpha = 0.18f) else Ash.Surface).padding(vertical = 6.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Text(stepArrow(st.type), color = Ash.GoldLight, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(28.dp))
                                        Text(stepText(st), color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    is RouteOutcome.Failed -> Text(r.messageFa, color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall)
                }
                if (routeResult !is RouteOutcome.Ok || !routeStartIsMe) Text(tr("برای انتخاب نقطهٔ شروع دیگر، روی نقشه انگشت را نگه دارید.", "لاختيار نقطة بداية أخرى اضغط مطولًا على الخريطة.", "Long-press the map to choose another start point."),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (routeResult is RouteOutcome.Ok) {
                        GoldButton(if (follow) tr("توقف همراهی", "إيقاف المتابعة", "Stop following") else tr("همراهی کن (مسیریابی زنده)", "تابعني (توجيه حيّ)", "Follow me (live)"), {
                            if (follow) follow = false
                            else if (!LocationHelper.hasPermission(context)) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            else if (myLocationInside() == null) info = tr("برای همراهی باید داخل عراق و نزدیک مسیر باشید.", "للمتابعة يجب أن تكون داخل العراق وقرب المسار.", "To follow you must be in Iraq, near the route.")
                            else { if (!routeStartIsMe) computeRoute(fromMeForce = true); follow = true }
                        })
                        GoldButton(if (stepsOpen) tr("بستن مراحل", "إخفاء الخطوات", "Hide steps") else tr("مراحل مسیر", "خطوات المسار", "Steps"), { stepsOpen = !stepsOpen }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                    GoldButton(tr("بستن مسیر", "إغلاق المسار", "Close route"), { follow = false; routeTarget = null; routeResult = null; routeStart = null; stepsOpen = false }, color = Ash.Elevated, textColor = Ash.Cream)
                }
            }
        }

        AnimatedVisibility(selection != null, modifier = Modifier.align(Alignment.BottomCenter), enter = sheetEnter, exit = sheetExit) {
            val sel = selection
            if (sel != null) {
                val isSaved = saved.any { it.id == sel.id }
                val me = remember(sel) { myLocationInside() }
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                        .border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sel.name, color = Ash.Cream, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 2)
                        Pill(kindLabel(app, sel.kind), if (sel.kind == "sos") Ash.Red else if (sel.kind == "mawkib") Ash.Green else Ash.Gold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(sel.sourceNote, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    if (me != null) {
                        val d = Geo.distanceM(me.lat, me.lon, sel.lat, sel.lon)
                        Text(tr("فاصلهٔ مستقیم: ", "المسافة المباشرة: ", "Straight-line distance: ") + Geo.formatDistance(d) + tr(" به سمت ", " باتجاه ", " towards ") + Geo.compassFa(Geo.bearingDeg(me.lat, me.lon, sel.lat, sel.lon)),
                            color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                    }
                    // v1.17 §2.29: crowd confirmation of OSM service points («still here?»)
                    if (sel.kind != "mawkib" && app.content.categories.any { it.id == sel.kind }) OsmConfirmRow(app, sel.id)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton(tr("مسیر پیاده", "مسار المشي", "Walking route"), { routeTo(sel) })
                        if (sel.kind == "mawkib") GoldButton(tr("جزئیات موکب", "تفاصيل الموكب", "Mawkib details"), { nav.go(Route.MawkibDetail(sel.id)) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind == "hazard") GoldButton(tr("تأیید یا تکذیب", "تأكيد أو نفي", "Confirm or deny"), { nav.go(Route.Hazards) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind == "sos") GoldButton(tr("جزئیات درخواست", "تفاصيل الطلب", "Request details"), { nav.go(Route.Emergency) }, color = Ash.Elevated, textColor = Ash.Cream)
                        GoldButton(tr("پیکان روی دوربین", "سهم على الكاميرا", "Camera arrow"), { nav.go(Route.ArrowR(sel.lat, sel.lon, sel.name)) }, color = Ash.Elevated, textColor = Ash.Cream, icon = R.drawable.ic3d_camera)
                        if (sel.kind == "access") GoldButton(tr("جزئیات و تأیید", "التفاصيل والتأكيد", "Details & confirm"), { nav.go(Route.AccessR) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind == "women") GoldButton(tr("سلامت بانوان", "صحة المرأة", "Women's health"), { nav.go(Route.WomenHealth) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind == "spot") GoldButton(tr("جزئیات و تأیید", "التفاصيل والتأكيد", "Details & confirm"), { nav.go(Route.ServiceBoardsR) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind != "sos" && sel.kind != "caravan" && sel.kind != "hazard") GoldButton(if (isSaved) tr("حذف از ذخیره‌ها", "إزالة من المحفوظات", "Remove from saved") else tr("ذخیره", "حفظ", "Save"), {
                            app.settings.toggleSaved(SavedPlace(sel.id, sel.name, sel.lat, sel.lon, sel.kind))
                        }, color = Ash.Elevated, textColor = Ash.Cream)
                        GoldButton(tr("بستن", "إغلاق", "Close"), { selection = null }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                }
            }
        }

        // Search panel
        AnimatedVisibility(searchOpen, enter = if (reduce) fadeIn(androidx.compose.animation.core.tween(0)) else fadeIn() + slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 360f)) { -it / 6 },
            exit = if (reduce) fadeOut(androidx.compose.animation.core.tween(0)) else fadeOut() + slideOutVertically { -it / 6 }) {
            androidx.activity.compose.BackHandler { searchOpen = false }
            Column(Modifier.fillMaxSize().background(Ash.Bg.copy(alpha = 0.985f)).statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { searchOpen = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("بازگشت", "رجوع", "Back"), tint = Ash.Cream) }
                    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                    ir.ashganharam.app.ui.components.AshField(query, { query = it.take(80) }, tr("نام مکان، خیابان، شهر، حرم…", "اسم مكان، شارع، مدينة، مرقد…", "Place, street, city, shrine…"),
                        Modifier.weight(1f).focusRequester(focus), singleLine = true)
                }
                Spacer(Modifier.height(10.dp))
                val list = pickList
                if (list != null) {
                    Text(list.first, color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list.second.size) { i ->
                            val s = list.second[i]
                            ResultRow(s.name, kindLabel(app, s.kind), reference(), s.lat, s.lon, Modifier) { select(s) }
                        }
                    }
                } else if (query.trim().length < 2) {
                    Text(tr("مقصدهای سریع", "وجهات سريعة", "Quick destinations"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    val picks = listOf(
                        QuickPick("holy-husayn", tr("حرم امام حسین (ع)", "مرقد الإمام الحسين (ع)", "Imam Husayn Shrine"), R.drawable.ic3d_mosque),
                        QuickPick("holy-abbas", tr("حرم حضرت عباس (ع)", "مرقد أبي الفضل العباس (ع)", "Al-Abbas Shrine"), R.drawable.ic3d_mosque),
                        QuickPick("holy-bayn", tr("بین‌الحرمین", "بين الحرمين", "Bayn al-Haramayn"), R.drawable.ic3d_mosque),
                        QuickPick("water", tr("نزدیک‌ترین آب", "أقرب ماء", "Nearest water"), R.drawable.ic3d_world_map),
                        QuickPick("medical", tr("نزدیک‌ترین درمانگاه", "أقرب مستوصف", "Nearest clinic"), R.drawable.ic3d_police_car_light),
                        QuickPick("mawkib", tr("نزدیک‌ترین موکب", "أقرب موكب", "Nearest mawkib"), R.drawable.ic3d_tent),
                        QuickPick("caravan", tr("اعضای کاروان", "أفراد القافلة", "Caravan members"), R.drawable.ic3d_busts_in_silhouette),
                        QuickPick("sos", tr("SOS فعال", "طلبات SOS النشطة", "Active SOS"), R.drawable.ic3d_police_car_light),
                    )
                    androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(picks.size) { i ->
                            val q = picks[i]
                            Row(
                                Modifier.fillMaxWidth().enterStagger(i).clip(RoundedCornerShape(16.dp)).background(Ash.Surface)
                                    .border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).pressable({ quick(q.id) }, RoundedCornerShape(16.dp)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ir.ashganharam.app.ui.components.Icon3D(q.icon, 30.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(q.label, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                } else {
                    if (searching && results.isEmpty()) Text(tr("در حال جست‌وجو...", "جارٍ البحث...", "Searching..."), color = Ash.Muted)
                    else if (!searching && results.isEmpty()) Text(tr("نتیجه‌ای پیدا نشد. املای دیگر یا نام عربی را امتحان کنید.", "لا نتائج. جرّب كتابة أخرى.", "No results. Try another spelling or the Arabic name."), color = Ash.Muted)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(results.size) { i ->
                            val h = results[i]
                            ResultRow(h.name, kindLabel(app, h.kind) + (h.altNames.firstOrNull { it != h.name }?.let { " • $it" } ?: ""), reference(), h.lat, h.lon, Modifier) {
                                select(MapSelection("s-" + (h.lat * 1e5).toLong() + "-" + (h.lon * 1e5).toLong(), h.name, h.kind, h.lat, h.lon, sourceNote(h.kind)),
                                    if (h.kind in setOf("city")) 12.5 else if (h.kind in setOf("town", "suburb")) 14.0 else 16.5)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(title: String, subtitle: String, ref: PickedPoint, lat: Double, lon: Double, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp))
            .pressable(onClick, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(subtitle, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Text(Geo.formatDistance(Geo.distanceM(ref.lat, ref.lon, lat, lon)), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
    }
}

fun walkTimeFa(min: Int): String =
    if (min < 60) Geo.faDigits("$min") + tr(" دقیقه", " دقيقة", " min")
    else Geo.faDigits("${min / 60}") + tr(" ساعت", " ساعة", " h") + (if (min % 60 > 0) tr(" و ", " و ", " ") + Geo.faDigits("${min % 60}") + tr(" دقیقه", " دقيقة", " min") else "")

/** Choose a point: move the map under the centre pin, or use the current GPS fix. */
@SuppressLint("MissingPermission")
@Composable
fun MapPickScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val mapView = rememberOfflineMapView()
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(Unit) {
        mapView.getMapAsync { m ->
            map = m
            configureMap(m)
            val start = nav.picked ?: PickedPoint(MapArea.KARBALA_LAT, MapArea.KARBALA_LON)
            m.cameraPosition = CameraPosition.Builder().target(LatLng(start.lat, start.lon)).zoom(16.0).build()
            Bootstrap.styleFile(context).takeIf { it.exists() }?.readText()?.let { m.setStyle(Style.Builder().fromJson(it)) }
        }
    }
    Box(Modifier.fillMaxSize().background(Ash.Bg)) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        // centre pin (the tip of the pin marks the point)
        Icon(Icons.Filled.LocationOn, null, tint = Ash.Gold, modifier = Modifier.align(Alignment.Center).padding(bottom = 44.dp).size(48.dp))
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp).clip(RoundedCornerShape(20.dp)).background(Ash.Surface.copy(alpha = 0.95f))
                .border(1.dp, Ash.Border, RoundedCornerShape(20.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("بازگشت", "رجوع", "Back"), tint = Ash.Cream) }
            Text(tr("نقشه را جابه‌جا کنید تا سنجاق روی محل موکب قرار بگیرد", "حرّك الخريطة حتى يقع الدبوس على مكان الموكب", "Move the map so the pin sits on the mawkib"), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            note?.let { InfoBanner(it, Ash.Red) }
            GoldButton(tr("استفاده از موقعیت فعلی من (GPS)", "استخدم موقعي الحالي (GPS)", "Use my current position (GPS)"), {
                if (!LocationHelper.hasPermission(context)) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                else {
                    val l = LocationHelper.lastKnown(context)
                    if (l == null) note = tr("هنوز موقعیتی از GPS نداریم؛ چند ثانیه در فضای باز صبر کنید و دوباره بزنید.", "لا يوجد موقع GPS بعد؛ انتظر ثوانيَ في مكان مفتوح واضغط مجددًا.", "No GPS position yet; wait a few seconds outdoors and tap again.")
                    else if (!MapArea.contains(l.latitude, l.longitude)) note = tr("شما در عراق نیستید؛ موقعیت شما خارج از محدودهٔ نقشه است.", "أنت لست في العراق؛ موقعك خارج نطاق الخريطة.", "You are not in Iraq; your position is outside the map area.")
                    else map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(l.latitude, l.longitude), 17.0))
                }
            }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            GoldButton(tr("انتخاب این نقطه", "اختيار هذه النقطة", "Choose this point"), {
                val t = map?.cameraPosition?.target
                if (t != null) { nav.picked = PickedPoint(t.latitude, t.longitude); onBack() }
            }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Surface.copy(alpha = 0.94f))
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50))
            .pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 7.dp)
    ) { Text(label, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge) }
}
