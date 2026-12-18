package ir.ashganharam.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import ir.ashganharam.app.core.i18n.tr

object Notifications {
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
