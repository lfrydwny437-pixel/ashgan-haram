package ir.ashganharam.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.walk.SeparationWatch
import ir.ashganharam.app.core.walk.StepDetector
import ir.ashganharam.app.core.walk.TrackPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Walking features that run inside the foreground service (roadmap §1, features 13, 15, 16, 17, 18):
 * low-power track recording, step counting, separation/arrival checks, and the caravan presence beacon for the radar.
 */
object WalkWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var locListener: LocationListener? = null
    private var stepListener: SensorEventListener? = null
    private var loop: Job? = null
    private val watches = HashMap<String, SeparationWatch>()
    private val leaderNotified = HashMap<String, Long>()
    const val SLOT_MS = 15L * 60 * 1000
    @Volatile private var lastCrowd = 0L
    @Volatile private var fatigueWarned = false

    fun sync(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        val record = app.settings.isOn(Keys.TRACK_RECORD, false)
        if (record) startTrack(app) else stopTrack(app)
        if (record || app.settings.isOn(Keys.STEP_COUNT, false)) startSteps(app) else stopSteps(app)
        DriveWatch.sync(app)
        if (loop?.isActive != true) loop = scope.launch {
            var n = 0
            while (isActive) {
                // N3 (v1.13): with the border watch on and no fresh fix from the track, take one location every 5 minutes.
                // §2.21: the city card needs a fix now and then too (every 15 minutes; the track gives fresher ones when it is on).
                val k = n++
                if (((k % 5 == 0 && app.settings.isOn(Keys.BORDER_WATCH, false)) || (k % 15 == 0 && app.settings.isOn(Keys.CITY_CARD, true))) && (ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.let { System.currentTimeMillis() - it.time > 5 * 60_000 } != false))
                    runCatching { kotlinx.coroutines.withContext(Dispatchers.IO) { ir.ashganharam.app.core.LocationHelper.current(app, 20_000) } }
                runCatching { tick(app) }; runCatching { HealthWatch.tick(app) }; delay(60_000)
            }
        }
    }

    fun stopAll(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        stopTrack(app); stopSteps(app); DriveWatch.stop(app); loop?.cancel(); loop = null; runCatching { app.mesh.ble.stopPresence() }
    }

    @SuppressLint("MissingPermission")
    private fun startTrack(app: AshganApplication) {
        if (locListener != null || !ir.ashganharam.app.core.LocationHelper.hasPermission(app)) return
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                if (loc.accuracy > 60) return
                app.walk.addPoint(TrackPoint(loc.latitude, loc.longitude, System.currentTimeMillis(), loc.accuracy))
            }
            @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }
        // Low power: one fix every 30 s or 15 m, whichever is later.
        val provider = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
        runCatching { lm.requestLocationUpdates(provider, 30_000L, 15f, l, Looper.getMainLooper()); locListener = l }
    }

    private fun stopTrack(app: AshganApplication) {
        locListener?.let { runCatching { (app.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(it) } }
        locListener = null
    }

    private fun startSteps(app: AshganApplication) {
        if (stepListener != null) return
        val sm = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val counter = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val l: SensorEventListener
        if (counter != null) {
            l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { app.walk.onCounter(e.values[0].toLong()) }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            if (sm.registerListener(l, counter, SensorManager.SENSOR_DELAY_NORMAL, 10_000_000)) stepListener = l
        } else {
            val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            val det = StepDetector()
            l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    val m = kotlin.math.sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
                    if (det.onSample(m, System.currentTimeMillis())) app.walk.addStep()
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            if (sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI)) stepListener = l
        }
    }

    private fun stopSteps(app: AshganApplication) {
        stepListener?.let { (app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.unregisterListener(it) }
        stepListener = null
    }

    private suspend fun tick(app: AshganApplication) {
        val now = System.currentTimeMillis()
        val caravans = app.meshDb.dao().caravansNow().filter { it.status == "active" }
        // Radar presence beacon (feature 16)
        if (app.settings.isOn(Keys.FINDABLE, false) && caravans.isNotEmpty()) {
            app.caravan.presenceToken(caravans.first().groupId, ir.ashganharam.app.mesh.MeshIdentity.senderKeyId, now / SLOT_MS)?.let { app.mesh.ble.startPresence(it) }
        } else app.mesh.ble.stopPresence()
        // §2 feature 2: anonymous crowd report every 5 minutes (opt-in)
        if (app.settings.isOn(Keys.CROWD_SHARE, false) && app.mesh.state.value.working && now - lastCrowd > 5 * 60_000) {
            ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.takeIf { now - it.time < 10 * 60_000 }?.let { l -> lastCrowd = now; runCatching { app.rescue.shareCrowd(l.latitude, l.longitude) } }
        }
        // §2.21: city card when entering Karbala, Najaf, Kufa, Kadhimiya or Samarra
        if (app.settings.isOn(Keys.CITY_CARD, true)) ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.takeIf { now - it.time < 10 * 60_000 }?.let { l ->
            val p = app.getSharedPreferences("ashgan_walk", android.content.Context.MODE_PRIVATE)
            val city = ir.ashganharam.app.core.city.CityCards.cityAt(l.latitude, l.longitude)?.id
            if (ir.ashganharam.app.core.city.CityCards.shouldShow(city, p.getString("city_last", null), p.getLong("city_t_$city", 0), now)) {
                p.edit().putString("city_last", city).putLong("city_t_$city", now).apply()
                HealthWatch.notify(app, 6600, tr("به ", "أهلًا بك في ", "Welcome to ") + ir.ashganharam.app.core.city.CityCards.name(city!!) + tr(" خوش آمدید", "", ""),
                    tr("کارت شهر: حرم‌ها، نقاط مهم و نکته‌ها — بزنید", "بطاقة المدينة: الأضرحة والنقاط المهمة — اضغط", "City card: shrines, key places and tips — tap"), "city:$city")
            } else if (city == null && p.getString("city_last", null) != null) p.edit().putString("city_last", null).apply()
        }
        // §2 feature 7: fatigue
        if (app.settings.isOn(Keys.FATIGUE_ALERT, false)) {
            val pts = app.walk.points.value.filter { now - it.t < 24 * 3600_000L }.map { ir.ashganharam.app.core.rescue.Fatigue.P(it.lat, it.lon, it.t) }
            val km = ir.ashganharam.app.core.rescue.Fatigue.sinceRestM(pts) / 1000
            val limit = ir.ashganharam.app.core.rescue.Fatigue.thresholdKm(app.health.getString("fatigue_age")?.toIntOrNull(), app.safety.medical.value.conditions.isNotBlank())
            if (km < 1) fatigueWarned = false
            if (km >= limit && !fatigueWarned) { fatigueWarned = true
                notify(app, 6300, tr("وقت استراحت است", "حان وقت الراحة", "Time to rest"), Geo.faDigits("%.0f".format(km)) + tr(" کیلومتر بدون استراحت رفته‌اید. ۱۵ دقیقه در سایه بنشینید و آب بنوشید.", " كم دون راحة. اجلس ١٥ دقيقة في الظل واشرب ماءً.", " km without a rest. Sit 15 minutes in the shade and drink water.")) }
        }
        if (!app.settings.isOn(Keys.SEPARATION_ALERT, false) || caravans.isEmpty()) return
        val me = ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.takeIf { now - it.time < 10 * 60_000 }
        val threshold = app.walk.separationM.toDouble()
        val members = runCatching { app.caravan.memberLocations() }.getOrDefault(emptyList())
        for (c in caravans) {
            val mp = app.caravan.meetingPoint(app.meshDb.dao().caravanRowsNow(c.groupId)) ?: continue
            if (me != null) {
                val d = Geo.distanceM(me.latitude, me.longitude, mp.lat, mp.lon)
                when (watches.getOrPut(c.groupId) { SeparationWatch(threshold) }.update(d)) {
                    SeparationWatch.Event.SEPARATED -> {
                        notify(app, c.groupId.hashCode(), tr("از کاروان دور شدید", "ابتعدت عن القافلة", "You are away from your caravan"),
                            tr("فاصلهٔ شما تا محل قرار «", "المسافة إلى مكان اللقاء «", "Distance to the meeting point «") + mp.label + "» " + Geo.formatDistance(d) + tr(" است.", ".", "."))
                        runCatching { app.caravan.sendText(c.groupId, tr("از محل قرار دور شدم (", "ابتعدت عن مكان اللقاء (", "I'm away from the meeting point (") + Geo.formatDistance(d) + ")") }
                        runCatching { app.caravan.shareLocation(c.groupId, me.latitude, me.longitude) }
                    }
                    SeparationWatch.Event.ARRIVED -> runCatching { app.caravan.sendText(c.groupId, tr("به محل قرار رسیدم", "وصلتُ إلى مكان اللقاء", "I've arrived at the meeting point") + " (" + mp.label + ")") }
                    else -> {}
                }
            }
            // Leader: members far from the meeting point (fresh positions only), at most once an hour each.
            if (c.isLeader) members.filter { it.groupId == c.groupId && it.key != ir.ashganharam.app.mesh.MeshIdentity.senderKeyId && now - it.atMs < 30 * 60_000 }.forEach { m ->
                val d = Geo.distanceM(m.lat, m.lon, mp.lat, mp.lon)
                val k = c.groupId + m.key
                if (d > threshold && now - (leaderNotified[k] ?: 0L) > 3600_000) {
                    leaderNotified[k] = now
                    notify(app, k.hashCode(), tr("جدا شدن از کاروان", "انفصال عن القافلة", "Separated from the caravan"),
                        m.name + tr(" از محل قرار ", " بعيد عن مكان اللقاء ", " is ") + Geo.formatDistance(d) + tr(" دور است.", ".", " from the meeting point."))
                }
            }
        }
    }

    private fun notify(c: Context, id: Int, title: String, text: String) {
        Notifications.ensureChannels(c)
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(c, Notifications.CH_CARAVAN).setSmallIcon(R.drawable.ic_stat_mesh).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        runCatching { NotificationManagerCompat.from(c).notify(5600 + (id and 0x3ff), n) }
    }
}

/** Feature 22: when the internet comes back and drafts are waiting, one notification «send them now». */
object DraftsWatch {
    @Volatile private var registered = false
    @Volatile private var lastNotified = 0L
    fun register(app: AshganApplication) {
        if (registered) return
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val req = android.net.NetworkRequest.Builder().addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        runCatching {
            cm.registerNetworkCallback(req, object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    val waiting = app.walk.drafts.value.count { !it.sent }
                    if (waiting == 0 || System.currentTimeMillis() - lastNotified < 3600_000) return
                    lastNotified = System.currentTimeMillis()
                    Notifications.ensureChannels(app)
                    if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
                    val open = android.app.PendingIntent.getActivity(app, 71, android.content.Intent(app, ir.ashganharam.app.MainActivity::class.java)
                        .putExtra(ir.ashganharam.app.MainActivity.EXTRA_ROUTE, "drafts").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
                    val n = NotificationCompat.Builder(app, Notifications.CH_CARAVAN).setSmallIcon(R.drawable.ic_stat_mesh)
                        .setContentTitle(tr("اینترنت وصل شد", "اتصل الإنترنت", "Internet is back"))
                        .setContentText(ir.ashganharam.app.core.Geo.faDigits("$waiting") + tr(" پیام آماده برای خانواده؛ الان بفرستید", " رسالة جاهزة للعائلة؛ أرسلها الآن", " messages ready for family; send them now"))
                        .setContentIntent(open).setAutoCancel(true).build()
                    runCatching { NotificationManagerCompat.from(app).notify(5590, n) }
                }
            })
            registered = true
        }
    }
}
