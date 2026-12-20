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
    fun caravanMessage(c: android.content.Context, caravan: String, from: String, text: String, gid: String, icon: Int? = null) {
        if (AppVisibility.foreground) return
        val app = c.applicationContext as? ir.ashganharam.app.AshganApplication ?: return
        if (!app.settings.isOn(ir.ashganharam.app.core.Keys.NOTIF_CARAVAN, true)) return
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannels(c)
        val pi = android.app.PendingIntent.getActivity(c, gid.hashCode(), android.content.Intent(c, ir.ashganharam.app.MainActivity::class.java)
            .putExtra(ir.ashganharam.app.MainActivity.EXTRA_ROUTE, "caravan:$gid").addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        val n = androidx.core.app.NotificationCompat.Builder(c, CH_CARAVAN).setSmallIcon(ir.ashganharam.app.R.drawable.ic_stat_mesh)
            .setContentTitle("$caravan • $from").setContentText(body(text).take(200)).setAutoCancel(true).setContentIntent(pi).withIcon(c, icon ?: legacyIcon(text)).build()
        runCatching { androidx.core.app.NotificationManagerCompat.from(c).notify(ID_CARAVAN + (gid.hashCode() and 0xff), n) }
    }

    /** A private message arrived while its conversation is not on screen. */
    fun privateMessage(c: android.content.Context, from: String, text: String, peer: String, icon: Int? = null) {
        if (AppVisibility.foreground && ir.ashganharam.app.mesh.DmService.openPeer == peer) return
        val app = c.applicationContext as? ir.ashganharam.app.AshganApplication ?: return
        if (!app.settings.isOn(ir.ashganharam.app.core.Keys.NOTIF_DM, true)) return
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannels(c)
        val pi = android.app.PendingIntent.getActivity(c, peer.hashCode(), android.content.Intent(c, ir.ashganharam.app.MainActivity::class.java)
            .putExtra(ir.ashganharam.app.MainActivity.EXTRA_ROUTE, "dm:$peer").addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        val n = androidx.core.app.NotificationCompat.Builder(c, CH_DM).setSmallIcon(ir.ashganharam.app.R.drawable.ic_stat_mesh)
            .setContentTitle(from).setContentText(body(text).take(200)).setAutoCancel(true).setContentIntent(pi).withIcon(c, icon ?: legacyIcon(text) ?: ir.ashganharam.app.R.drawable.ic3d_locked).build()
        runCatching { androidx.core.app.NotificationManagerCompat.from(c).notify(ID_DM + (peer.hashCode() and 0xff), n) }
    }

    /** A new lost & found post arrived (only when the user turned this on). */
    fun lostFound(c: android.content.Context, title: String, text: String, icon: Int? = null) {
        if (AppVisibility.foreground) return
        val app = c.applicationContext as? ir.ashganharam.app.AshganApplication ?: return
        if (!app.settings.isOn(ir.ashganharam.app.core.Keys.NOTIF_LOSTFOUND, false)) return
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        ensureChannels(c)
        val pi = android.app.PendingIntent.getActivity(c, 77, android.content.Intent(c, ir.ashganharam.app.MainActivity::class.java)
            .putExtra(ir.ashganharam.app.MainActivity.EXTRA_ROUTE, "lostfound").addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        val n = androidx.core.app.NotificationCompat.Builder(c, CH_CARAVAN).setSmallIcon(ir.ashganharam.app.R.drawable.ic_stat_mesh)
            .setContentTitle(title).setContentText(text.take(200)).setAutoCancel(true).setContentIntent(pi).withIcon(c, icon).build()
        runCatching { androidx.core.app.NotificationManagerCompat.from(c).notify(ID_LOSTFOUND, n) }
    }

    /** Messages from older versions may start with a plain emoji: shown as the 3D icon (large icon) and removed from the text. */
    private fun legacyIcon(text: String): Int? = ir.ashganharam.app.core.Emoji3D.split(text).first
    private fun body(text: String): String = ir.ashganharam.app.core.Emoji3D.strip(ir.ashganharam.app.core.Emoji3D.split(text).second)

    private val iconCache = HashMap<Int, android.graphics.Bitmap>()
    /** Fluent 3D icon as the notification's large icon (decoded once, ~128 px). */
    fun androidx.core.app.NotificationCompat.Builder.withIcon(c: Context, res: Int?): androidx.core.app.NotificationCompat.Builder {
        if (res == null) return this
        val bmp = synchronized(iconCache) { iconCache.getOrPut(res) { android.graphics.BitmapFactory.decodeResource(c.resources, res) ?: return this } }
        return setLargeIcon(bmp)
    }

    const val CH_DM = "private_messages"
    const val ID_DM = 4400
    const val ID_LOSTFOUND = 4600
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
        nm.createNotificationChannel(NotificationChannel(CH_DM, tr("پیام‌های خصوصی", "الرسائل الخاصة", "Private messages"), NotificationManager.IMPORTANCE_DEFAULT))
    }
}
