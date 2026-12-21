package ir.ashganharam.app.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.pilgrim.DriveFatigue

/**
 * v1.19 N18: driver fatigue. Runs only while «I'm the driver» is on (inside the foreground service): GPS fixes every
 * ~20 s feed [DriveFatigue.step]; after 2 h of continuous driving above 30 km/h a «take a 15-minute break» alert
 * sounds and vibrates. Passengers never get it (the switch is per phone).
 */
object DriveWatch {
    private const val CH = "driver_fatigue"
    private const val NOTIF_ID = 5801
    private var listener: LocationListener? = null
    private var last: Location? = null

    fun sync(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        if (app.road.driver.value) start(app) else stop(app)
    }

    @SuppressLint("MissingPermission")
    private fun start(app: AshganApplication) {
        if (listener != null || !ir.ashganharam.app.core.LocationHelper.hasPermission(app)) return
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) { runCatching { onFix(app, loc) } }
            @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }
        runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 20_000L, 0f, l, Looper.getMainLooper()); listener = l }
    }

    fun stop(c: Context) {
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        listener?.let { runCatching { lm.removeUpdates(it) } }
        listener = null; last = null
    }

    private fun onFix(app: AshganApplication, loc: Location) {
        if (loc.accuracy > 100) return
        val prev = last; last = loc
        val kmh = when {
            loc.hasSpeed() -> loc.speed * 3.6
            prev != null && loc.time > prev.time -> prev.distanceTo(loc) / ((loc.time - prev.time) / 1000.0) * 3.6
            else -> return
        }
        val out = DriveFatigue.step(app.road.fatigue(), System.currentTimeMillis(), kmh)
        app.road.saveFatigue(out.state)
        if (out.alert) alert(app)
    }

    private fun alert(c: Context) {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val pattern = longArrayOf(0, 600, 300, 600, 300, 900)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(NotificationChannel(CH, tr("هشدار خستگی راننده", "تنبيه تعب السائق", "Driver fatigue"), NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true); vibrationPattern = pattern
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            })
        }
        val pi = PendingIntent.getActivity(c, NOTIF_ID, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "driver")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        @Suppress("DEPRECATION")
        val n = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(tr("۲ ساعت پیوسته رانندگی کرده‌اید", "قدت ساعتين متواصلتين", "You've driven 2 hours straight"))
            .setContentText(tr("در اولین جای امن بایستید و ۱۵ دقیقه استراحت کنید.", "توقف في أول مكان آمن واسترح ١٥ دقيقة.", "Stop at the first safe place and rest 15 minutes."))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(sound).setVibrate(pattern).setAutoCancel(true).setContentIntent(pi)
            .setLargeIcon(android.graphics.BitmapFactory.decodeResource(c.resources, R.drawable.ic3d_automobile)).build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) }
    }
}
