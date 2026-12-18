package ir.ashganharam.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import ir.ashganharam.app.core.i18n.tr

/** True while the main activity is on screen (then in-app UI shows new things; no notification needed). */
object AppVisibility { @Volatile var foreground = false }

object Notifications {
    /** A caravan message arrived while the app is not on screen. */
    fun caravanMessage(c: android.content.Context, caravan: String, from: String, text: String, gid: String) {
        if (AppVisibility.foreground) return
        val app = c.applicationContext as? ir.ashganharam.app.AshganApplication ?: return
        if (!app.settings.isOn(ir.ashganharam.app.core.Keys.NOTIF_CARAVAN, true)) return
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannels(c)
        val pi = android.app.PendingIntent.getActivity(c, gid.hashCode(), android.content.Intent(c, ir.ashganharam.app.MainActivity::class.java)
            .putExtra(ir.ashganharam.app.MainActivity.EXTRA_ROUTE, "caravan:$gid").addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        val n = androidx.core.app.NotificationCompat.Builder(c, CH_CARAVAN).setSmallIcon(ir.ashganharam.app.R.drawable.ic_stat_mesh)
            .setContentTitle("$caravan • $from").setContentText(text.take(200)).setAutoCancel(true).setContentIntent(pi).build()
        runCatching { androidx.core.app.NotificationManagerCompat.from(c).notify(ID_CARAVAN + (gid.hashCode() and 0xff), n) }
    }

    const val CH_SERVICE = "mesh_service"
    const val CH_SOS = "sos_alerts_v2"
    const val CH_CARAVAN = "caravan_messages"
    const val ID_SERVICE = 4100
    const val ID_SOS_BASE = 5000
    const val ID_CARAVAN = 4200

    fun ensureChannels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, tr("شبکهٔ آفلاین (پس‌زمینه)", "الشبكة دون إنترنت (الخلفية)", "Offline network (background)"), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_SOS, tr("درخواست‌های کمک (SOS)", "طلبات المساعدة (SOS)", "Help requests (SOS)"), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true); vibrationPattern = longArrayOf(0, 300, 150, 300, 150, 500)
        })
        nm.createNotificationChannel(NotificationChannel(CH_CARAVAN, tr("پیام‌های کاروان", "رسائل القافلة", "Caravan messages"), NotificationManager.IMPORTANCE_DEFAULT))
    }
}
