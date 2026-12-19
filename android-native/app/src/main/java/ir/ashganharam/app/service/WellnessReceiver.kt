package ir.ashganharam.app.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** §2 feature 1: «Are you OK?» from the caravan leader, answered with one tap from the notification. */
class WellnessReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as? AshganApplication ?: return
        val gid = i.getStringExtra("gid") ?: return; val wc = i.getStringExtra("wc") ?: return
        val ok = i.action == ACTION_OK
        NotificationManagerCompat.from(c).cancel(ID + (gid.hashCode() and 0xff))
        val p = goAsync()
        CoroutineScope(Dispatchers.IO).launch { runCatching { app.caravan.answerWellness(gid, wc, ok) }; p.finish() }
    }

    companion object {
        const val ACTION_OK = "ir.ashganharam.app.WELL_OK"
        const val ACTION_HELP = "ir.ashganharam.app.WELL_HELP"
        const val ID = 6200

        fun ask(c: Context, gid: String, caravan: String, wc: String) {
            Notifications.ensureChannels(c)
            if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
            fun pi(action: String) = PendingIntent.getBroadcast(c, (action + gid).hashCode(), Intent(c, WellnessReceiver::class.java).setAction(action).putExtra("gid", gid).putExtra("wc", wc),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(c, Notifications.CH_SOS).setSmallIcon(R.drawable.ic_stat_mesh)
                .setContentTitle(caravan + tr(" — حالتان خوب است؟", " — هل أنت بخير؟", " — are you OK?"))
                .setContentText(tr("مدیر کاروان می‌پرسد. با یک لمس جواب دهید.", "يسأل قائد القافلة. أجب بلمسة.", "Your caravan leader asks. Answer with one tap."))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
                .addAction(0, tr("خوبم ✓", "أنا بخير ✓", "I'm OK ✓"), pi(ACTION_OK))
                .addAction(0, tr("کمک لازم دارم", "أحتاج مساعدة", "I need help"), pi(ACTION_HELP)).build()
            runCatching { NotificationManagerCompat.from(c).notify(ID + (gid.hashCode() and 0xff), n) }
        }
    }
}
