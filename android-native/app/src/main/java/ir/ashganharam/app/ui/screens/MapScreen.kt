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

/** Area covered by the bundled detailed tiles (z11–14) and the walking graph. */
object MapArea {
    val bounds: LatLngBounds = LatLngBounds.from(32.85, 44.65, 31.75, 43.75)
    const val KARBALA_LAT = 32.6168
    const val KARBALA_LON = 44.0341
    fun contains(lat: Double, lon: Double) = lat in 31.8..32.8 && lon in 43.8..44.6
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

/** Common camera limits: the camera stays over the bundled area (so it never shows an empty map). */
fun configureMap(m: MapLibreMap) {
    m.uiSettings.isLogoEnabled = false
    m.uiSettings.isAttributionEnabled = false
    m.uiSettings.isCompassEnabled = true
    m.uiSettings.isTiltGesturesEnabled = false
    m.setMinZoomPreference(8.0)
    m.setMaxZoomPreference(18.5)
    m.setLatLngBoundsForCameraTarget(MapArea.bounds)
}

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(app: AshganApplication, route: Route.MapR, onBack: (() -> Unit)?, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val perf = LocalPerf.current
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var selection by remember { mutableStateOf<MapSelection?>(null) }
    var filter by remember { mutableStateOf(route.category) }
    var locationOn by remember { mutableStateOf(false) }
    var outside by remember { mutableStateOf(false) }
    var styleError by remember { mutableStateOf<String?>(null) }
    val saved by app.settings.saved.collectAsState()
    val mawkibs by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val sosRows by app.mesh.sos.collectAsState(initial = emptyList())
    // routing
    var routeTarget by remember { mutableStateOf(if (route.routeTo && route.lat != null && route.lon != null) PickedPoint(route.lat, route.lon) else null) }
    var routeLabel by remember { mutableStateOf(route.label ?: "مقصد") }
    var routeStart by remember { mutableStateOf(if (route.fromLat != null && route.fromLon != null) PickedPoint(route.fromLat, route.fromLon) else null) }
    var routeStartIsMe by remember { mutableStateOf(false) }
    var routeResult by remember { mutableStateOf<RouteOutcome?>(null) }
    var routing by remember { mutableStateOf(false) }

    val mapView = rememberOfflineMapView()

    fun myLocationInside(): PickedPoint? = LocationHelper.lastKnown(context)?.let { if (MapArea.contains(it.latitude, it.longitude)) PickedPoint(it.latitude, it.longitude) else null }

    fun enableLocation(track: Boolean) {
        val m = map ?: return
        val s = style ?: return
        if (!LocationHelper.hasPermission(context)) return
        runCatching {
            val lc = m.locationComponent
            if (!lc.isLocationComponentActivated) {
                lc.activateLocationComponent(LocationComponentActivationOptions.builder(context, s).useDefaultLocationEngine(true).build())
            }
            lc.isLocationComponentEnabled = true
            lc.renderMode = RenderMode.COMPASS
            val last = LocationHelper.lastKnown(context)
            outside = last != null && !MapArea.contains(last.latitude, last.longitude)
            // Never follow a GPS fix outside the offline area: the map would be empty there.
            lc.cameraMode = if (track && !outside) CameraMode.TRACKING else CameraMode.NONE
            locationOn = true
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) enableLocation(true)
    }

    fun computeRoute() {
        val t = routeTarget ?: return
        val start = routeStart ?: myLocationInside()?.also { routeStartIsMe = true }
        if (start == null) { routeResult = RouteOutcome.Failed("نقطهٔ شروع را انتخاب کنید: روی نقشه انگشت را نگه دارید (لمس طولانی)."); return }
        routing = true
        scope.launch {
            routeResult = app.routing.route(start.lat, start.lon, t.lat, t.lon)
            routing = false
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
            m.cameraPosition = CameraPosition.Builder().target(target).zoom(if (route.lat != null || focus != null) 16.0 else 14.6).build()
            val json = runCatching { Bootstrap.styleFile(context).readText() }.getOrNull()
            if (json == null) { styleError = "سبک نقشه پیدا نشد"; return@getMapAsync }
            m.setStyle(Style.Builder().fromJson(json)) { s ->
                s.addImage("holy-icon", bitmapFromRes(context, R.drawable.ic3d_mosque, 96))
                s.addImage("mawkib-icon", bitmapFromRes(context, R.drawable.ic3d_tent, 84, 0xFF4F9B70.toInt()))
                s.addImage("sos-icon", bitmapFromRes(context, R.drawable.ic3d_police_car_light, 84, 0xFFD94848.toInt()))
                s.addSource(GeoJsonSource("svc-src"))
                s.addSource(GeoJsonSource("holy-src", FeatureCollection.fromFeatures(app.content.holyPlaces.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                        addStringProperty("id", p.id); addStringProperty("name", p.nameFa); addStringProperty("kind", "holy")
                    }
                })))
                s.addSource(GeoJsonSource("mawkib-src"))
                s.addSource(GeoJsonSource("sos-src"))
                s.addSource(GeoJsonSource("route-src"))
                s.addSource(GeoJsonSource("start-src"))
                val colorExpr = Expression.match(
                    Expression.get("kind"), Expression.color(0xFFB5AA98.toInt()),
                    *categoryColors.flatMap { (k, v) -> listOf(Expression.stop(k, Expression.color(android.graphics.Color.parseColor(v)))) }.toTypedArray(),
                )
                s.addLayer(LineLayer("route-casing", "route-src").withProperties(
                    PropertyFactory.lineColor("#080807"), PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 5f), Expression.stop(17, 11f))),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
                s.addLayer(LineLayer("route-line", "route-src").withProperties(
                    PropertyFactory.lineColor("#E5B65D"), PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, 3f), Expression.stop(17, 7f))),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
                s.addLayer(
                    CircleLayer("svc-layer", "svc-src").withProperties(
                        PropertyFactory.circleColor(colorExpr),
                        PropertyFactory.circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(12, 2.5f), Expression.stop(17, 8f))),
                        PropertyFactory.circleStrokeColor("#080807"),
                        PropertyFactory.circleStrokeWidth(1.2f),
                    ).apply { minZoom = if (perf.lite) 13.5f else 12f }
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
                s.addLayer(pinLayer("holy-layer", "holy-src", "holy-icon", "#E5B65D", 0f).withProperties(PropertyFactory.iconSize(0.55f), PropertyFactory.textSize(13f)))
                s.addLayer(pinLayer("sos-layer", "sos-src", "sos-icon", "#FF8A8A", 0f))
                style = s
                if (LocationHelper.hasPermission(context)) enableLocation(false)
                if (routeTarget != null) computeRoute()
            }
            m.addOnMapClickListener { point ->
                val sp = m.projection.toScreenLocation(point)
                val hits = m.queryRenderedFeatures(android.graphics.RectF(sp.x - 24, sp.y - 24, sp.x + 24, sp.y + 24), "sos-layer", "holy-layer", "mawkib-layer", "svc-layer")
                val f = hits.firstOrNull()
                if (f == null) { selection = null; return@addOnMapClickListener false }
                val pt = f.geometry() as? Point ?: return@addOnMapClickListener false
                val kind = f.getStringProperty("kind") ?: ""
                val name = f.getStringProperty("name").orEmpty().ifBlank { app.content.categoryLabel(kind) + " (بدون نام)" }
                selection = MapSelection(
                    f.getStringProperty("id") ?: "", name, kind, pt.latitude(), pt.longitude(),
                    when (kind) {
                        "holy" -> "مختصات تعیین‌شده توسط تیم پروژه"
                        "mawkib" -> "ثبت‌شده توسط کاربر، تأییدنشده"
                        "sos" -> "درخواست کمک از شبکهٔ آفلاین"
                        else -> "دادهٔ OpenStreetMap — روی زمین تأیید نشده"
                    },
                )
                true
            }
            m.addOnMapLongClickListener { p ->
                if (routeTarget != null) {
                    routeStart = PickedPoint(p.latitude, p.longitude); routeStartIsMe = false
                    computeRoute(); true
                } else false
            }
        }
    }

    // Service points are turned into GeoJSON off the main thread, once.
    LaunchedEffect(style) {
        val s = style ?: return@LaunchedEffect
        val fc = withContext(Dispatchers.Default) {
            FeatureCollection.fromFeatures(app.content.servicePoints.map { p ->
                Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                    addStringProperty("id", p.id); addStringProperty("name", p.name); addStringProperty("kind", p.category)
                }
            })
        }
        (s.getSource("svc-src") as? GeoJsonSource)?.setGeoJson(fc)
    }
    LaunchedEffect(style, mawkibs) {
        val s = style ?: return@LaunchedEffect
        (s.getSource("mawkib-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(mawkibs.map { mk ->
            Feature.fromGeometry(Point.fromLngLat(mk.lon, mk.lat)).apply {
                addStringProperty("id", mk.id); addStringProperty("name", mk.name); addStringProperty("kind", "mawkib")
            }
        }))
    }
    LaunchedEffect(style, sosRows) {
        val s = style ?: return@LaunchedEffect
        val open = SosRepo.cards(sosRows, System.currentTimeMillis()).filter { !it.view.isClosed && it.view.lat != null }
        (s.getSource("sos-src") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(open.map { c ->
            Feature.fromGeometry(Point.fromLngLat(c.view.lon!!, c.view.lat!!)).apply {
                addStringProperty("id", c.view.sosId); addStringProperty("name", "کمک: " + c.view.requesterName); addStringProperty("kind", "sos")
            }
        }))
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
        if (r is RouteOutcome.Ok && r.points.size > 1) {
            val b = LatLngBounds.Builder(); r.points.forEach { b.include(LatLng(it[0], it[1])) }
            runCatching { map?.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 120, 260, 120, 420)) }
        }
    }

    LaunchedEffect(filter, style) {
        val s = style ?: return@LaunchedEffect
        val layer = s.getLayer("svc-layer") as? CircleLayer ?: return@LaunchedEffect
        layer.setFilter(if (filter == null) Expression.literal(true) else Expression.eq(Expression.get("kind"), filter!!))
    }

    Box(Modifier.fillMaxSize().background(Ash.Bg)) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ash.Surface.copy(alpha = 0.94f))
                    .border(1.dp, Ash.Border, RoundedCornerShape(20.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", tint = Ash.Cream) }
                else Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("نقشهٔ آفلاین کربلا و نجف", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                    Text("بدون اینترنت • مسیریابی پیاده • نقاط OSM و موکب‌ها تأییدنشده‌اند", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip("همه", filter == null) { filter = null }
                listOf("water", "medical", "pharmacy", "toilet", "food", "accommodation", "mosque", "police").forEach { k ->
                    FilterChip(app.content.categoryLabel(k), filter == k) { filter = if (filter == k) null else k }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                app.content.holyPlaces.forEach { p ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(Ash.Elevated.copy(alpha = 0.95f)).border(1.dp, Ash.Gold.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .pressable({ map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), 16.5)) }, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) { Text(p.nameFa.replace("حرم ", ""), color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
            if (outside) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface.copy(alpha = 0.96f)).border(1.dp, Ash.Gold, RoundedCornerShape(16.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("شما خارج از محدودهٔ نقشهٔ آفلاین هستید. نقشه فقط کربلا، نجف و مسیر بین آن‌ها را دارد.", color = Ash.Cream,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text("رفتن به کربلا", color = Ash.Bg, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Ash.Gold)
                            .pressable({ map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(MapArea.KARBALA_LAT, MapArea.KARBALA_LON), 15.0)) }, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }

        if (styleError != null) {
            Text(styleError!!, color = Ash.Cream, modifier = Modifier.align(Alignment.Center))
        }

        val sheetUp = selection != null || routeTarget != null
        // My location
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = if (sheetUp) 230.dp else 40.dp)
                .size(54.dp).clip(CircleShape).background(if (locationOn) Ash.Gold else Ash.Surface).border(1.dp, Ash.Border, CircleShape)
                .pressable({
                    if (LocationHelper.hasPermission(context)) {
                        enableLocation(true)
                        val last = LocationHelper.lastKnown(context)
                        if (last != null && MapArea.contains(last.latitude, last.longitude))
                            map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(last.latitude, last.longitude), 16.0))
                    } else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.LocationOn, "موقعیت من", tint = if (locationOn) Ash.Bg else Ash.GoldLight) }

        Text("© OpenStreetMap contributors • VersaTiles", color = Ash.Muted, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp).background(Ash.Bg.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp))

        // Route sheet
        AnimatedVisibility(routeTarget != null && selection == null, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                    .border(1.dp, Ash.Gold.copy(alpha = 0.6f), RoundedCornerShape(24.dp)).padding(16.dp)
            ) {
                Text("مسیر پیاده تا: $routeLabel", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                when (val r = routeResult) {
                    null -> Text(if (routing) "در حال محاسبهٔ مسیر..." else "", color = Ash.Muted)
                    is RouteOutcome.Ok -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Pill(Geo.formatDistance(r.lengthM))
                            Pill("حدود " + walkTimeFa(r.walkMinutes) + " پیاده", Ash.Green)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text((if (routeStartIsMe) "از موقعیت فعلی شما" else "از نقطهٔ انتخابی روی نقشه") +
                            " • زمان با سرعت ۴٫۵ کیلومتر در ساعت تخمین زده شده؛ در شلوغی بیشتر طول می‌کشد. مسیر از دادهٔ OSM است و روی زمین تأیید نشده.",
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    is RouteOutcome.Failed -> Text(r.messageFa, color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall)
                }
                Text("برای انتخاب نقطهٔ شروع دیگر، روی نقشه انگشت را نگه دارید.", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                GoldButton("بستن مسیر", { routeTarget = null; routeResult = null; routeStart = null }, color = Ash.Elevated, textColor = Ash.Cream)
            }
        }

        AnimatedVisibility(
            selection != null, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            val sel = selection
            if (sel != null) {
                val isSaved = saved.any { it.id == sel.id }
                val me = remember(sel) { LocationHelper.lastKnown(context) }
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                        .border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sel.name, color = Ash.Cream, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill(when (sel.kind) { "holy" -> "زیارتی"; "mawkib" -> "موکب"; "sos" -> "SOS"; else -> app.content.categoryLabel(sel.kind) },
                            if (sel.kind == "sos") Ash.Red else if (sel.kind == "mawkib") Ash.Green else Ash.Gold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(sel.sourceNote, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    if (me != null) {
                        val d = Geo.distanceM(me.latitude, me.longitude, sel.lat, sel.lon)
                        Text("فاصلهٔ مستقیم: " + Geo.formatDistance(d) + " به سمت " + Geo.compassFa(Geo.bearingDeg(me.latitude, me.longitude, sel.lat, sel.lon)), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton("مسیر پیاده", {
                            routeTarget = PickedPoint(sel.lat, sel.lon); routeLabel = sel.name; routeResult = null
                            selection = null; computeRoute()
                        })
                        if (sel.kind == "mawkib") GoldButton("جزئیات موکب", { nav.go(Route.MawkibDetail(sel.id)) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind == "sos") GoldButton("جزئیات درخواست", { nav.go(Route.Emergency) }, color = Ash.Elevated, textColor = Ash.Cream)
                        if (sel.kind != "sos") GoldButton(if (isSaved) "حذف از ذخیره‌ها" else "ذخیره", {
                            app.settings.toggleSaved(SavedPlace(sel.id, sel.name, sel.lat, sel.lon, sel.kind))
                        }, color = Ash.Elevated, textColor = Ash.Cream)
                        GoldButton("بستن", { selection = null }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                }
            }
        }
    }
}

fun walkTimeFa(min: Int): String =
    if (min < 60) Geo.faDigits("$min") + " دقیقه"
    else Geo.faDigits("${min / 60}") + " ساعت" + (if (min % 60 > 0) " و " + Geo.faDigits("${min % 60}") + " دقیقه" else "")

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
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت", tint = Ash.Cream) }
            Text("نقشه را جابه‌جا کنید تا سنجاق روی محل موکب قرار بگیرد", color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            note?.let { InfoBanner(it, Ash.Red) }
            GoldButton("استفاده از موقعیت فعلی من (GPS)", {
                if (!LocationHelper.hasPermission(context)) permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                else {
                    val l = LocationHelper.lastKnown(context)
                    if (l == null) note = "هنوز موقعیتی از GPS نداریم؛ چند ثانیه در فضای باز صبر کنید و دوباره بزنید."
                    else if (!MapArea.contains(l.latitude, l.longitude)) note = "موقعیت فعلی شما خارج از محدودهٔ نقشه (کربلا و نجف) است."
                    else map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(l.latitude, l.longitude), 17.0))
                }
            }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            GoldButton("انتخاب این نقطه", {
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
