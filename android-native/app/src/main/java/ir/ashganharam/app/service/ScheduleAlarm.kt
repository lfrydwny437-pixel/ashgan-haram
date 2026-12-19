package ir.ashganharam.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.caravan.Schedule
import org.json.JSONObject

/** §2.10: reminders 10 minutes before each item of the caravan day plans stored on this phone (one alarm at a time). */
object ScheduleAlarm {
    const val ACTION = "ir.ashganharam.app.SCHEDULE_ALERT"
    private fun plans(c: Context): List<Pair<String, Schedule.Plan>> {
        val p = c.getSharedPreferences("caravan_extras", Context.MODE_PRIVATE)
        return p.all.filterKeys { it.startsWith("sch_") }.mapNotNull { (k, v) -> runCatching { val o = JSONObject(v as String)
            Schedule.fromJson(o.optJSONObject("p"), o.optLong("at"))?.let { k.removePrefix("sch_") to it } }.getOrNull() }
    }
    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 79, Intent(c, ScheduleReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun next(c: Context, now: Long) = plans(c).flatMap { (g, p) -> Schedule.reminders(p, now).map { Triple(g, it.first, it.second) } }.minByOrNull { it.second }

    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val n = next(c, System.currentTimeMillis() + 20_000) ?: run { runCatching { am.cancel(pi(c)) }; return }
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.second, pi(c))
                Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.second, pi(c))
                else -> am.setExact(AlarmManager.RTC_WAKEUP, n.second, pi(c))
            }
        }
    }

    fun alert(c: Context) {
        val now = System.currentTimeMillis()
        val due = plans(c).flatMap { (g, p) -> Schedule.reminders(p, now - 3 * 60_000).filter { it.first <= now + 60_000 }.map { g to it.second } }
        Notifications.ensureChannels(c)
        if (Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
            due.forEach { (g, i) ->
                val open = PendingIntent.getActivity(c, ("sch$g").hashCode(), Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "caravantools:$g")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val t = ir.ashganharam.app.core.Geo.faDigits("%02d:%02d".format(i.h, i.m))
                val n = NotificationCompat.Builder(c, Notifications.CH_CARAVAN).setSmallIcon(R.drawable.ic_stat_mesh)
                    .setContentTitle(tr("۱۰ دقیقهٔ دیگر — ", "بعد ١٠ دقائق — ", "In 10 minutes — ") + t).setContentText(i.text).setContentIntent(open).setAutoCancel(true).build()
                runCatching { NotificationManagerCompat.from(c).notify(6400 + ((g + i.h + i.m).hashCode() and 0xff), n) }
            }
        schedule(c)
    }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == ScheduleAlarm.ACTION) ScheduleAlarm.alert(c) else ScheduleAlarm.schedule(c) }
}
