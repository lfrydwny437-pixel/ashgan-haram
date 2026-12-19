package ir.ashganharam.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.prayer.PRAYER_CITIES
import ir.ashganharam.app.core.prayer.PrayerMethod
import ir.ashganharam.app.core.prayer.PrayerTimes
import java.util.Calendar
import java.util.TimeZone

/**
 * Home-screen widget (feature 10, RemoteViews, API 21): one-tap SOS (opens the emergency screen ready to send),
 * next prayer, distance to the caravan meeting point, nearby phones, and the Iran/Iraq dual clock.
 */
class SosWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { update(c, m, ids) }

    companion object {
        fun refresh(c: Context) = runCatching {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, SosWidget::class.java))
            if (ids.isNotEmpty()) update(c, m, ids)
        }

        /** Next prayer from the city chosen on the prayer screen (default Karbala). */
        fun nextPrayer(c: Context, now: Long = System.currentTimeMillis()): String? = runCatching {
            val prefs = c.getSharedPreferences("ashgan_prayer", Context.MODE_PRIVATE)
            val city = PRAYER_CITIES.firstOrNull { it.id == prefs.getString("place", "karbala") } ?: PRAYER_CITIES.first()
            val tz = TimeZone.getTimeZone(city.zone)
            val cal = Calendar.getInstance(tz).apply { timeInMillis = now }
            val t = PrayerTimes.compute(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), city.lat, city.lon,
                tz.getOffset(now) / 3_600_000.0, PrayerMethod.of(prefs.getString("method", null))) ?: return null
            val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val names = listOf(tr("اذان صبح", "الفجر", "Fajr") to t.fajr, tr("اذان ظهر", "الظهر", "Dhuhr") to t.dhuhr, tr("اذان مغرب", "المغرب", "Maghrib") to t.maghrib)
            val (n, at) = names.firstOrNull { it.second > mins } ?: names.first()
            n + " " + Geo.faDigits(String.format(java.util.Locale.US, "%02d:%02d", (at / 60) % 24, at % 60)) + " • " + tr(city.fa, city.ar, city.en)
        }.getOrNull()

        /** Saves "meeting point: 350 m north" for the widget (first active caravan with a meeting point). */
        suspend fun refreshMeeting(app: AshganApplication) {
            val prefs = app.getSharedPreferences("ashgan_safety", Context.MODE_PRIVATE)
            val loc = ir.ashganharam.app.core.LocationHelper.lastKnown(app)
            val mp = app.meshDb.dao().caravansNow().filter { it.status == "active" }.firstNotNullOfOrNull { c -> app.caravan.meetingPoint(app.meshDb.dao().caravanRowsNow(c.groupId)) }
            val text = when {
                mp == null -> null
                loc == null -> tr("محل قرار: ", "مكان اللقاء: ", "Meeting point: ") + mp.label
                else -> tr("محل قرار ", "مكان اللقاء ", "Meeting point ") + Geo.formatDistance(Geo.distanceM(loc.latitude, loc.longitude, mp.lat, mp.lon)) + " " + Geo.compassFa(Geo.bearingDeg(loc.latitude, loc.longitude, mp.lat, mp.lon))
            }
            prefs.edit().putString("widget_meet", text).apply()
        }

        fun dualClock(now: Long = System.currentTimeMillis()): String {
            fun hm(z: String) = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).apply { timeZone = TimeZone.getTimeZone(z) }.format(java.util.Date(now))
            return Geo.faDigits(tr("ایران ", "إيران ", "Iran ") + hm("Asia/Tehran") + " • " + tr("عراق ", "العراق ", "Iraq ") + hm("Asia/Baghdad"))
        }

        private fun update(c: Context, m: AppWidgetManager, ids: IntArray) {
            val app = c.applicationContext as? AshganApplication
            val v = RemoteViews(c.packageName, R.layout.widget_sos)
            val sos = PendingIntent.getActivity(c, 90, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "sos")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_sos, sos)
            v.setTextViewText(R.id.w_prayer, nextPrayer(c) ?: tr("اوقات شرعی", "أوقات الصلاة", "Prayer times"))
            val peers = app?.mesh?.state?.value?.connectedCount ?: 0
            v.setTextViewText(R.id.w_peers, if (app?.mesh?.state?.value?.running == true) Geo.faDigits("$peers") + tr(" گوشی نزدیک متصل", " هاتف قريب متصل", " nearby phones connected") else tr("شبکهٔ آفلاین خاموش", "الشبكة دون إنترنت متوقفة", "Offline network off"))
            val meet = c.getSharedPreferences("ashgan_safety", Context.MODE_PRIVATE).getString("widget_meet", null)
            v.setTextViewText(R.id.w_meet, meet ?: tr("محل قرار ثبت نشده", "لا مكان لقاء", "No meeting point"))
            v.setTextViewText(R.id.w_clock, dualClock())
            ids.forEach { runCatching { m.updateAppWidget(it, v) } }
        }
    }
}
