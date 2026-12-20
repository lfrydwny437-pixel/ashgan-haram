package ir.ashganharam.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.care.FoodSafety
import ir.ashganharam.app.core.i18n.tr

/**
 * N11/N12 reminders on one alarm: «cooked food is one hour old», the start and end of each cool-walk leg,
 * and (when turned on) a daily 10:00 «packaged water only» reminder. Fires once per event (fired keys remembered).
 */
object CareAlarm {
    const val ACTION = "ir.ashganharam.app.CARE_ALERT"
    data class Ev(val key: String, val atMs: Long, val title: String, val text: String, val route: String)

    private fun pi(c: Context) = PendingIntent.getBroadcast(c, 83, Intent(c, CareReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun hm(t: Long) = Geo.faDigits(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(t)))

    fun events(app: AshganApplication, now: Long): List<Ev> {
        val out = ArrayList<Ev>()
        app.care.foods.value.forEach { f ->
            out += Ev("food:${f.id}", FoodSafety.dueAt(f.gotAtMs), tr("یک ساعت از گرفتن غذا گذشت", "مرّت ساعة على استلام الطعام", "The food is an hour old"),
                (f.label.ifBlank { tr("غذا", "الطعام", "Food") }) + tr(" — در گرما بیش از یک ساعت نگه ندارید؛ اگر هنوز نخورده‌اید، دور بریزید.", " — لا تحفظه أكثر من ساعة في الحر؛ إن لم تأكله بعد فتخلّص منه.", " — don't keep cooked food over an hour in the heat; if not eaten yet, throw it away."), "food")
        }
        app.care.plan()?.legs?.forEachIndexed { i, l ->
            val n = Geo.faDigits("${i + 1}")
            out += Ev("cw:s:${l.startMs}", l.startMs, tr("شروع پیاده‌روی خنک — بخش ", "بدء المشي في البرودة — المرحلة ", "Cool-hours walk — leg ") + n,
                tr("حدود ", "حوالي ", "About ") + Geo.faDigits("%.1f".format(l.km)) + tr(" کیلومتر تا ", " كم حتى ", " km until ") + hm(l.endMs) + tr("؛ آب همراه داشته باشید.", "؛ خذ ماءً معك.", "; take water."), "coolwalk")
            out += Ev("cw:e:${l.endMs}", l.endMs, tr("پایان بخش ", "نهاية المرحلة ", "End of leg ") + n,
                tr("گرما نزدیک است؛ در موکب یا سایه استراحت کنید.", "الحر قريب؛ استرح في موكب أو ظل.", "The heat is coming; rest in a mawkib or the shade."), "coolwalk")
        }
        if (app.care.waterReminder) {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 10); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
            if (cal.timeInMillis < now - 5 * 60_000L) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            out += Ev("water:${cal.timeInMillis / 86_400_000L}", cal.timeInMillis, tr("فقط آب بسته‌بندی‌شده", "ماء معبأ فقط", "Packaged water only"),
                tr("در پژوهش روی زائران، نوشیدن آب بسته‌بندی‌نشده خطر بیماری غذایی را چند برابر کرد. دست‌ها را با صابون بشویید.", "في دراسة على الزوار ضاعف شرب الماء غير المعبأ خطر التسمم الغذائي. اغسل يديك بالصابون.", "In a pilgrim study, unpackaged water multiplied the risk of food-borne illness. Wash hands with soap."), "food")
        }
        return out
    }

    private fun fired(c: Context) = c.getSharedPreferences("ashgan_care", Context.MODE_PRIVATE)

    fun schedule(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        val now = System.currentTimeMillis()
        val done = fired(c).getStringSet("fired", emptySet()) ?: emptySet()
        val next = events(app, now).filter { it.key !in done && it.atMs > now - 5 * 60_000L }.minByOrNull { it.atMs }
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (next == null) { runCatching { am.cancel(pi(c)) }; return }
        val at = maxOf(next.atMs, now + 5_000)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c))
                Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c))
                else -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi(c))
            }
        }
    }

    fun alert(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        val now = System.currentTimeMillis()
        val p = fired(c)
        val done = (p.getStringSet("fired", emptySet()) ?: emptySet()).toMutableSet()
        events(app, now).filter { it.key !in done && it.atMs in (now - 30 * 60_000L)..(now + 60_000L) }.forEach { e ->
            HealthWatch.notify(c, 6300 + (e.key.hashCode() and 0xff), e.title, e.text, e.route); done += e.key
        }
        // forget keys older than two days so the set stays small
        val keep = done.filter { k -> k.substringAfterLast(':').toLongOrNull()?.let { it > now - 2 * 86_400_000L || it < 100_000L } ?: true }.takeLast(200).toSet()
        p.edit().putStringSet("fired", keep).apply()
        schedule(c)
    }
}

class CareReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == CareAlarm.ACTION) CareAlarm.alert(c) else CareAlarm.schedule(c) }
}
