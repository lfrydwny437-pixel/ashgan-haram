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
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.SavedPlace
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Pill
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

val categoryColors = mapOf(
    "water" to "#4FA3E0", "medical" to "#E06C6C", "pharmacy" to "#5FC48A", "toilet" to "#9C8FD6",
    "food" to "#E0A64F", "accommodation" to "#C98BD9", "mosque" to "#E5B65D", "police" to "#6C8FE0",
    "rest" to "#8FB8A8", "transport" to "#B5AA98",
)

data class MapSelection(val id: String, val name: String, val kind: String, val lat: Double, val lon: Double, val sourceNote: String)

private fun bitmapFromRes(c: Context, res: Int, sizePx: Int): Bitmap {
    val d = ContextCompat.getDrawable(c, res)!!
    val b = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(b)
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF151310.toInt() }
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, ring)
    val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC99A43.toInt(); style = Paint.Style.STROKE; strokeWidth = sizePx * 0.06f }
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f - ringStroke.strokeWidth, ringStroke)
    val pad = (sizePx * 0.18f).toInt()
    d.setBounds(pad, pad, sizePx - pad, sizePx - pad)
    d.draw(canvas)
    return b
}

@SuppressLint("MissingPermission")
@Composable
fun MapScreen(app: AshganApplication, route: Route.MapR, onBack: (() -> Unit)?, nav: Navigator) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var selection by remember { mutableStateOf<MapSelection?>(null) }
    var filter by remember { mutableStateOf(route.category) }
    var locationOn by remember { mutableStateOf(false) }
    var styleError by remember { mutableStateOf<String?>(null) }
    val saved by app.settings.saved.collectAsState()

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }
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

    fun enableLocation() {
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
            lc.cameraMode = CameraMode.TRACKING
            locationOn = true
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) enableLocation()
    }

    LaunchedEffect(Unit) {
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isAttributionEnabled = false
            m.uiSettings.isCompassEnabled = true
            m.setMinZoomPreference(5.0)
            m.setMaxZoomPreference(18.0)
            val focus = app.content.holyPlaces.firstOrNull { it.id == route.focusId }
            val target = when {
                route.lat != null && route.lon != null -> LatLng(route.lat, route.lon)
                focus != null -> LatLng(focus.lat, focus.lon)
                else -> LatLng(32.6168, 44.0341)
            }
            m.cameraPosition = CameraPosition.Builder().target(target).zoom(if (route.lat != null || focus != null) 16.0 else 14.6).build()
            val json = runCatching { Bootstrap.styleFile(context).readText() }.getOrNull()
            if (json == null) { styleError = "سبک نقشه پیدا نشد"; return@getMapAsync }
            m.setStyle(Style.Builder().fromJson(json)) { s ->
                style = s
                s.addImage("holy-icon", bitmapFromRes(context, R.drawable.ic3d_mosque, 96))
                val holy = app.content.holyPlaces.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                        addStringProperty("id", p.id); addStringProperty("name", p.nameFa); addStringProperty("kind", "holy")
                    }
                }
                s.addSource(GeoJsonSource("holy-src", FeatureCollection.fromFeatures(holy)))
                val svc = app.content.servicePoints.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                        addStringProperty("id", p.id); addStringProperty("name", p.name); addStringProperty("kind", p.category)
                    }
                }
                s.addSource(GeoJsonSource("svc-src", FeatureCollection.fromFeatures(svc)))
                val colorExpr = Expression.match(
                    Expression.get("kind"), Expression.color(0xFFB5AA98.toInt()),
                    *categoryColors.flatMap { (k, v) -> listOf(Expression.stop(k, Expression.color(android.graphics.Color.parseColor(v)))) }.toTypedArray(),
                )
                s.addLayer(
                    CircleLayer("svc-layer", "svc-src").withProperties(
                        PropertyFactory.circleColor(colorExpr),
                        PropertyFactory.circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(12, 2.5f), Expression.stop(17, 8f))),
                        PropertyFactory.circleStrokeColor("#080807"),
                        PropertyFactory.circleStrokeWidth(1.2f),
                    ).apply { minZoom = 12f }
                )
                s.addLayer(
                    SymbolLayer("holy-layer", "holy-src").withProperties(
                        PropertyFactory.iconImage("holy-icon"),
                        PropertyFactory.iconSize(0.55f),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.textField(Expression.get("name")),
                        PropertyFactory.textFont(arrayOf("noto_sans_bold")),
                        PropertyFactory.textSize(13f),
                        PropertyFactory.textColor("#E5B65D"),
                        PropertyFactory.textHaloColor("#080807"),
                        PropertyFactory.textHaloWidth(1.6f),
                        PropertyFactory.textOffset(arrayOf(0f, 2.0f)),
                        PropertyFactory.textAnchor("top"),
                        PropertyFactory.textOptional(true),
                    )
                )
                if (LocationHelper.hasPermission(context)) enableLocation()
            }
            m.addOnMapClickListener { point ->
                val sp = m.projection.toScreenLocation(point)
                val hits = m.queryRenderedFeatures(android.graphics.RectF(sp.x - 24, sp.y - 24, sp.x + 24, sp.y + 24), "holy-layer", "svc-layer")
                val f = hits.firstOrNull()
                if (f == null) { selection = null; return@addOnMapClickListener false }
                val pt = f.geometry() as? Point ?: return@addOnMapClickListener false
                val kind = f.getStringProperty("kind") ?: ""
                val name = f.getStringProperty("name").orEmpty().ifBlank { app.content.categoryLabel(kind) + " (بدون نام)" }
                selection = MapSelection(
                    f.getStringProperty("id") ?: "", name, kind, pt.latitude(), pt.longitude(),
                    if (kind == "holy") "مختصات تعیین‌شده توسط تیم پروژه" else "دادهٔ OpenStreetMap — روی زمین تأیید نشده",
                )
                true
            }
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
                    Text("بدون اینترنت • نقاط خدمات از OSM (تأییدنشده)", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                app.content.holyPlaces.forEach { p ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(Ash.Elevated.copy(alpha = 0.95f)).border(1.dp, Ash.Gold.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .pressable({ map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), 16.5)) }, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) { Text(p.nameFa.replace("حرم ", ""), color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                }
            }
        }

        if (styleError != null) {
            Text(styleError!!, color = Ash.Cream, modifier = Modifier.align(Alignment.Center))
        }

        // My location
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = if (selection != null) 190.dp else 40.dp)
                .size(54.dp).clip(CircleShape).background(if (locationOn) Ash.Gold else Ash.Surface).border(1.dp, Ash.Border, CircleShape)
                .pressable({
                    if (LocationHelper.hasPermission(context)) {
                        enableLocation()
                        map?.locationComponent?.let { lc -> if (lc.isLocationComponentActivated) lc.cameraMode = CameraMode.TRACKING }
                    } else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.LocationOn, "موقعیت من", tint = if (locationOn) Ash.Bg else Ash.GoldLight) }

        Text("© OpenStreetMap contributors • VersaTiles", color = Ash.Muted, style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp).background(Ash.Bg.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp))

        AnimatedVisibility(
            selection != null, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            val sel = selection
            if (sel != null) {
                val isSaved = saved.any { it.id == sel.id }
                val me = remember(sel) { LocationHelper.lastKnown(context) }
                Column(
                    Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                        .border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sel.name, color = Ash.Cream, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill(if (sel.kind == "holy") "زیارتی" else app.content.categoryLabel(sel.kind))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(sel.sourceNote, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    if (me != null) {
                        val d = Geo.distanceM(me.latitude, me.longitude, sel.lat, sel.lon)
                        val b = Geo.bearingDeg(me.latitude, me.longitude, sel.lat, sel.lon)
                        Text("فاصلهٔ مستقیم: " + Geo.formatDistance(d) + " به سمت " + Geo.compassFa(b), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GoldButton(if (isSaved) "حذف از ذخیره‌ها" else "ذخیره", {
                            app.settings.toggleSaved(SavedPlace(sel.id, sel.name, sel.lat, sel.lon, sel.kind))
                        })
                        GoldButton("بستن", { selection = null }, color = ir.ashganharam.app.ui.theme.Ash.Elevated, textColor = Ash.Cream)
                    }
                }
            }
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
