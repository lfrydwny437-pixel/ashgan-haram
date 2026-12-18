package ir.ashganharam.app.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.abuse.Abuse
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.sos.SosTargeting
import ir.ashganharam.app.mesh.MeshEvent
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.mesh.SosRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * One place that decides whether an incoming SOS alerts this phone (vibration + high-priority notification), with the
 * app open or closed. Each request alerts once per round: re-announcements (same sosId) never alert again; a
 * "couldn't find" release starts a new round and may alert the next ring. Blocked senders never alert.
 */
object SosAlerter {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val alerted = ConcurrentHashMap<String, Int>() // sosId -> round alerted

    fun start(app: AshganApplication) {
        if (job?.isActive == true) return
        job = scope.launch {
            app.mesh.events.collect { ev ->
                if (ev !is MeshEvent.SosChanged || !ev.fromOther) return@collect
                if (ev.kind != "sos" && ev.kind != SosRepo.PING && ev.kind != "sos-release") return@collect
                val now = System.currentTimeMillis()
                val c = SosRepo.cards(app.mesh.dao.sosNow(), now).firstOrNull { it.view.sosId == ev.sosId } ?: return@collect
                if (c.view.isClosed) return@collect
                if (c.view.requesterKey in app.settings.blocked.value) return@collect
                val reports = app.mesh.dao.reportsNow().map { Abuse.Report(it.reporterKey, Abuse.TargetType.of(it.targetType) ?: Abuse.TargetType.SOS, it.targetId, Abuse.Reason.of(it.reason), it.atMs) }
                if (Abuse.verdict(Abuse.TargetType.SENDER, c.view.requesterKey, null, reports, emptySet()).visibility == Abuse.Visibility.HIDDEN_WARNING) return@collect
                if ((alerted[c.view.sosId] ?: -1) >= c.view.round) return@collect
                val mate = c.view.requesterKey in app.caravan.mateKeys
                val me = LocationHelper.lastKnown(app)
                if (!SosTargeting.shouldAlert(c.view, MeshIdentity.senderKeyId, me?.latitude, me?.longitude, now, caravanMate = mate)) return@collect
                alerted[c.view.sosId] = c.view.round
                if (!app.settings.isOn(Keys.NOTIF_SOS, true)) return@collect
                if (app.settings.isOn(Keys.NOTIF_VIBRATE, true)) vibrate(app)
                notify(app, c.view.sosId, c.view.requesterName, c.open.body, mate)
            }
        }
    }

    private fun notify(c: Context, sosId: String, name: String, body: String, mate: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        Notifications.ensureChannels(c)
        val pi = PendingIntent.getActivity(c, sosId.hashCode(), Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "sos")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = if (mate) tr("همسفر کاروان شما کمک می‌خواهد: $name", "أحد أفراد قافلتك يطلب المساعدة: $name", "Someone in your caravan needs help: $name")
        else tr("درخواست کمک در نزدیکی شما: $name", "طلب مساعدة بالقرب منك: $name", "Help request near you: $name")
        val n = NotificationCompat.Builder(c, Notifications.CH_SOS)
            .setSmallIcon(R.drawable.ic_stat_mesh).setContentTitle(title).setContentText(body.take(200))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true).setContentIntent(pi).setColor(0xFFD94848.toInt()).build()
        runCatching { NotificationManagerCompat.from(c).notify(Notifications.ID_SOS_BASE + (sosId.hashCode() and 0xfff), n) }
    }

    fun vibrate(c: Context) = runCatching {
        val v = if (Build.VERSION.SDK_INT >= 31) (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
        else @Suppress("DEPRECATION") v.vibrate(longArrayOf(0, 300, 150, 300, 150, 500), -1)
    }
}
