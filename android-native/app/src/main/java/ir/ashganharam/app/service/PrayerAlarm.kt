package ir.ashganharam.app.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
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
import ir.ashganharam.app.core.prayer.PRAYER_CITIES
import ir.ashganharam.app.core.prayer.PrayerMethod
import ir.ashganharam.app.core.prayer.PrayerTimes
import java.util.Calendar
import java.util.TimeZone

/**
 * Feature 35: prayer-time notifications for the city chosen on the prayer screen (offline calculation). Rescheduled
 * after each alert and when the time zone or the city changes. Uses the default notification sound (no adhan audio
 * is bundled — no licensed recording yet).
 */
object PrayerAlarm {
    const val ACTION = "ir.ashganharam.app.PRAYER_ALERT"
    const val CH = "prayer_times"
    private fun prefs(c: Context) = c.getSharedPreferences("ashgan_prayer", Context.MODE_PRIVATE)

    fun enabled(c: Context) = prefs(c).getBoolean("notify", false)
    fun setEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("notify", on).apply(); if (on) schedule(c) else cancel(c) }

    /** Next (name, time) after now, from today's or tomorrow's times. */
    fun next(c: Context, now: Long = System.currentTimeMillis()): Pair<String, Long>? {
        val p = prefs(c)
        val city = PRAYER_CITIES.firstOrNull { it.id == p.getString("place", "karbala") } ?: PRAYER_CITIES.first()
        val tz = TimeZone.getTimeZone(city.zone)
        for (dayOffset in 0..1) {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = now; add(Calendar.DAY_OF_MONTH, dayOffset) }
            val t = PrayerTimes.compute(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), city.lat, city.lon,
                tz.getOffset(cal.timeInMillis) / 3_600_000.0, PrayerMethod.of(p.getString("method", null)), if (p.getBoolean("asr_hanafi", false)) 2 else 1) ?: continue
            val mid = Calendar.getInstance(tz).apply { timeInMillis = cal.timeInMillis; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            val list = listOf(tr("اذان صبح", "أذان الفجر", "Fajr") to t.fajr, tr("اذان ظهر", "أذان الظهر", "Dhuhr") to t.dhuhr, tr("اذان مغرب", "أذان المغرب", "Maghrib") to t.maghrib)
            list.map { (n, m) -> n to (mid + m * 60_000L) }.firstOrNull { it.second > now + 30_000 }?.let { return it.first + " • " + tr(city.fa, city.ar, city.en) to it.second }
        }
        return null
    }

    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 77, Intent(c, PrayerReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(c: Context) {
        if (!enabled(c)) return
        val (_, at) = next(c) ?: return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c))
                Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c))
                else -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi(c))
            }
        }
    }

    fun cancel(c: Context) = runCatching { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c)) }

    fun alert(c: Context) {
        val (name, _) = next(c, System.currentTimeMillis() - 90_000) ?: return
        if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CH, tr("اوقات شرعی", "أوقات الصلاة", "Prayer times"), NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val open = PendingIntent.getActivity(c, 78, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "prayer")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat_mesh).setContentTitle(tr("وقت نماز", "وقت الصلاة", "Prayer time"))
                .setContentText(name.substringBefore(" •")).setContentIntent(open).setAutoCancel(true).build()
            runCatching { NotificationManagerCompat.from(c).notify(5900, n) }
        }
        schedule(c)
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            PrayerAlarm.ACTION -> PrayerAlarm.alert(c)
            else -> PrayerAlarm.schedule(c)
        }
    }
}
