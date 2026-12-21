package ir.ashganharam.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.LanguageManager
import ir.ashganharam.app.core.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps the offline network (mesh relay, SOS re-announce and alerts, caravan messages) running with the app closed.
 * Started only when the user turns on "background service" in Settings; restarts after reboot while that setting is on.
 * Types: connectedDevice (Nearby over Bluetooth/Wi-Fi) + location (only when location permission is granted, so the
 * SOS re-announcements can carry a fresh position).
 */
class MeshForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null
    private var widgetJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as AshganApplication
        LanguageManager.apply(app.settings)
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        Notifications.ensureChannels(this)
        val fromBoot = intent?.getBooleanExtra(EXTRA_FROM_BOOT, false) == true
        val type = serviceTypes(this, allowLocation = !fromBoot)
        val ok = runCatching {
            ServiceCompat.startForeground(this, Notifications.ID_SERVICE, buildNotification(0), type)
        }.isSuccess
        if (!ok) { running = false; stopSelf(); return START_NOT_STICKY }
        running = true
        Persist.ensure(this)
        if (app.mesh.hasPermissions() && !app.mesh.state.value.running) app.mesh.start()
        app.meshServices() // caravan, private chat and lost & found handlers registered before traffic
        app.mesh.ensureReannounce()
        SosAlerter.start(app)
        SafetyWatch.sync(this)
        runCatching { CallManager.init(application as ir.ashganharam.app.AshganApplication) }
        WalkWatch.sync(this)
        LockCard.update(this)
        watch?.cancel()
        watch = scope.launch {
            app.mesh.state.collectLatest { st ->
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                runCatching { nm.notify(Notifications.ID_SERVICE, buildNotification(st.connectedCount)) }
                ir.ashganharam.app.widget.SosWidget.refresh(this@MeshForegroundService)
            }
        }
        widgetJob?.cancel()
        widgetJob = scope.launch {
            while (true) { runCatching { ir.ashganharam.app.widget.SosWidget.refreshMeeting(app) }; ir.ashganharam.app.widget.SosWidget.refresh(this@MeshForegroundService); kotlinx.coroutines.delay(5 * 60_000L) }
        }
        return START_STICKY
    }

    private fun buildNotification(peers: Int): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, MeshForegroundService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val text = if (peers > 0) tr("$peers گوشی نزدیک متصل است؛ کمک‌رسانی و کاروان فعال است.", "$peers هاتف قريب متصل؛ المساعدة والقافلة فعّالتان.", "$peers nearby phones connected; SOS and caravan are active.")
        else tr("در حال جست‌وجوی گوشی‌های نزدیک (بدون اینترنت)", "جارٍ البحث عن هواتف قريبة (دون إنترنت)", "Looking for nearby phones (no internet)")
        return NotificationCompat.Builder(this, Notifications.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(tr("شبکهٔ آفلاین عاشقان حرم روشن است", "شبكة عشّاق الحرم دون إنترنت تعمل", "Ashgan Haram offline network is on"))
            .setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open)
            .addAction(0, tr("خاموش کردن", "إيقاف", "Turn off"), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** v1.14: swiping the app away from recents (some makers kill the service with it) schedules a restart. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as AshganApplication
        if (Persist.wanted(app)) Persist.arm(this, Persist.TASK_REMOVED_DELAY_MS)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        SafetyWatch.stopAll(this)
        WalkWatch.stopAll(this)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "ir.ashganharam.app.STOP_MESH"
        const val EXTRA_FROM_BOOT = "from_boot"
        /** True while the service runs in this process (read by the watchdogs). */
        @Volatile var running = false

        fun serviceTypes(c: Context, allowLocation: Boolean): Int {
            if (Build.VERSION.SDK_INT < 29) return 0
            var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            val loc = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (allowLocation && loc) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            return t
        }

        fun start(c: Context, fromBoot: Boolean = false) {
            runCatching { ContextCompat.startForegroundService(c, Intent(c, MeshForegroundService::class.java).putExtra(EXTRA_FROM_BOOT, fromBoot)) }
        }

        fun stop(c: Context) { runCatching { c.stopService(Intent(c, MeshForegroundService::class.java)) } }

        fun ignoringBatteryOptimizations(c: Context): Boolean =
            Build.VERSION.SDK_INT < 23 || (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

        @android.annotation.SuppressLint("BatteryLife")
        fun batteryOptimizationIntent(c: Context): Intent =
            if (Build.VERSION.SDK_INT >= 23) Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.packageName))
            else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))
    }
}

/**
 * Restarts the background service after a reboot (normal, locked direct-boot, HTC/old «quick boot») and after an app
 * update. v1.14: on by default unless the user turned it off; locked boot waits for the first unlock.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val actions = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON", "com.htc.intent.action.QUICKBOOT_POWERON")
        if (i.action !in actions) return
        if (!Persist.userUnlocked(c)) { Persist.arm(c, 60_000L); return }   // credential storage is closed until unlock
        val app = c.applicationContext as? AshganApplication ?: return
        if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Persist.ensureDefaultOn(app)
        if (Persist.wanted(app)) { MeshForegroundService.start(c, fromBoot = true); Persist.ensure(c) }
    }
}
