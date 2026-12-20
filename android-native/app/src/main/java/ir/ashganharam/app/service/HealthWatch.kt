package ir.ashganharam.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.health.Energy
import ir.ashganharam.app.core.health.Hydration
import ir.ashganharam.app.core.health.Shrines
import ir.ashganharam.app.core.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Health checks run from the foreground service's minute loop (features 24, 27, 28, 32): water/rest reminders while
 * walking in the heat, phone overheating, battery-empty prediction, and the prayer-request reminder near a shrine.
 */
object HealthWatch {
    private val stepSamples = ArrayDeque<Pair<Long, Long>>()
    private val battery = ArrayList<Pair<Long, Int>>()
    private val _emptyAt = MutableStateFlow<Long?>(null)
    /** Predicted time the battery reaches 0 % (null = unknown / charging). */
    val emptyAt: StateFlow<Long?> = _emptyAt
    private val _tempC = MutableStateFlow<Double?>(null)
    val tempC: StateFlow<Double?> = _tempC

    fun readTemp(c: Context): Double? = runCatching {
        val i = c.applicationContext.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val t = i.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (t == Int.MIN_VALUE) null else t / 10.0
    }.getOrNull()

    fun tick(app: AshganApplication) {
        val now = System.currentTimeMillis()
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        // 24: water & rest
        val steps = app.walk.steps.value
        stepSamples.addLast(now to steps); while (stepSamples.size > 40) stepSamples.removeFirst()
        val ago = stepSamples.firstOrNull { now - it.first >= 30 * 60_000 }?.second ?: stepSamples.lastOrNull { now - it.first >= 25 * 60_000 }?.second
        if (app.settings.isOn(Keys.WATER_REMINDER, false) && Hydration.due(app.health.getLong("water_last"), now, hour, Hydration.walking(steps, ago))) {
            app.health.putLong("water_last", now)
            notify(app, 5700, tr("آب بنوشید و کمی بنشینید", "اشرب ماءً واسترح قليلًا", "Drink water and rest a little"),
                if (hour in 11..15) tr("ساعت‌های گرم روز است؛ در سایه استراحت کنید.", "إنها ساعات الحر؛ استرح في الظل.", "These are the hot hours; rest in the shade.") else tr("یک لیوان آب و چند دقیقه استراحت.", "كوب ماء ودقائق راحة.", "A glass of water and a few minutes' rest."))
        }
        // 27: overheating
        val t = readTemp(app); _tempC.value = t
        if (Energy.overheating(t) && now - app.health.getLong("hot_last") > 30 * 60_000) {
            app.health.putLong("hot_last", now)
            notify(app, 5701, tr("گوشی داغ شده (", "الهاتف ساخن (", "Phone is hot (") + Geo.faDigits("%.0f".format(t)) + "°C)",
                tr("گوشی را از آفتاب دور کنید، نور صفحه را کم کنید، شبکه را کم‌مصرف کنید و GPS را خاموش کنید.", "أبعده عن الشمس، خفّف السطوع، فعّل توفير الشبكة وأطفئ GPS.", "Keep it out of the sun, dim the screen, switch the network to low power and turn GPS off."))
        }
        // 28: battery prediction
        val b = ir.ashganharam.app.core.power.Battery.read(app)
        if (b.charging || b.pct == null) { battery.clear(); _emptyAt.value = null }
        else { battery.add(now to b.pct); battery.removeAll { now - it.first > 40 * 60_000 }; _emptyAt.value = Energy.emptyAt(battery, now) }
        if (now - app.health.getLong("prayer_sched") > 30 * 60_000) { app.health.putLong("prayer_sched", now); PrayerAlarm.schedule(app) }
        // 40: silent (vibrate) near a shrine; restored when leaving. SOS alerts still vibrate and show.
        if (app.settings.isOn(Keys.SHRINE_SILENT, false)) ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.takeIf { now - it.time < 10 * 60_000 }?.let { l ->
            val d = Shrines.nearest(l.latitude, l.longitude).second
            val am = app.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            val silenced = app.health.getLong("silenced") == 1L
            if (d < 150 && !silenced && am.ringerMode == android.media.AudioManager.RINGER_MODE_NORMAL) runCatching {
                am.ringerMode = android.media.AudioManager.RINGER_MODE_VIBRATE; app.health.putLong("silenced", 1L)
                notify(app, 5703, tr("حالت بی‌صدا در حرم", "الوضع الصامت في الحرم", "Silent at the shrine"), tr("گوشی روی لرزش رفت؛ با دور شدن برمی‌گردد.", "صار الهاتف على الاهتزاز؛ يعود عند الابتعاد.", "The phone is on vibrate; it returns when you leave."))
            } else if (d > 250 && silenced) runCatching { if (am.ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE) am.ringerMode = android.media.AudioManager.RINGER_MODE_NORMAL; app.health.putLong("silenced", 0L) }
        }
        // N3 (v1.13): at a land border ask «did you get the entry stamp?» (or close the trip on the way back); warn from day 25 of the 30-day stay.
        borderTick(app, now)
        // 32: prayer requests near a shrine (once a day per shrine)
        val open = app.health.requests.value.count { !it.done }
        if (open > 0) ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.takeIf { now - it.time < 15 * 60_000 }?.let { l ->
            val (s, d) = Shrines.nearest(l.latitude, l.longitude)
            val day = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
            if (d < 400 && app.health.getString("req_${s.id}") != day) {
                app.health.putString("req_${s.id}", day)
                notify(app, 5702, tr("نزدیک ", "قرب ", "Near ") + tr(s.fa, s.ar, s.en), Geo.faDigits("$open") + tr(" نفر التماس دعا یا نیابت سپرده‌اند.", " أشخاص طلبوا الدعاء أو النيابة.", " people asked for prayers or proxy pilgrimage."), "requests")
            }
        }
    }

    private fun borderTick(app: AshganApplication, now: Long) {
        val trip = ir.ashganharam.app.core.pilgrim.Borders.tripFrom(app.health.getString("trip"))
        if (app.settings.isOn(Keys.BORDER_WATCH, false)) ir.ashganharam.app.core.LocationHelper.lastKnown(app)?.takeIf { now - it.time < 15 * 60_000 }?.let { l ->
            val c = ir.ashganharam.app.core.pilgrim.Borders.near(l.latitude, l.longitude) { a, b, x, y -> Geo.distanceM(a, b, x, y) } ?: return@let
            when (ir.ashganharam.app.core.pilgrim.Borders.ask(trip, now, app.health.getLong("border_ask"))) {
                ir.ashganharam.app.core.pilgrim.Borders.Ask.ENTRY -> {
                    app.health.putLong("border_ask", now); app.health.putString("border_pending", "entry:" + c.id)
                    notify(app, 5704, tr("مرز ", "منفذ ", "Border: ") + tr(c.fa, c.iraqSide, c.id) + tr(" — مهر ورود را گرفتی؟", " — هل خُتم جوازك؟", " — did you get the entry stamp?"),
                        tr("نبود مهر ورود یعنی ورود غیرقانونی. بزنید تا تاریخ ورود و مرز ثبت شود.", "عدم الختم يعني دخولًا غير قانوني. اضغط لتسجيل الدخول والمنفذ.", "No entry stamp means illegal entry. Tap to record the date and border."), "border")
                }
                ir.ashganharam.app.core.pilgrim.Borders.Ask.EXIT -> {
                    app.health.putLong("border_ask", now); app.health.putString("border_pending", "exit:" + c.id)
                    notify(app, 5704, tr("در مرز بازگشت هستید؟", "هل أنت عند منفذ العودة؟", "At the border on your way back?"),
                        tr("مهر خروج را بگیرید و سفر را ببندید.", "احصل على ختم الخروج وأغلق الرحلة.", "Get the exit stamp and close the trip."), "border")
                }
                ir.ashganharam.app.core.pilgrim.Borders.Ask.NONE -> {}
            }
        }
        if (trip != null && ir.ashganharam.app.core.pilgrim.Borders.mustWarn(trip, now)) {
            val day = ir.ashganharam.app.core.pilgrim.Borders.dayOfStay(trip, now)
            if (app.health.getLong("stay_warn_day") != day.toLong()) {
                app.health.putLong("stay_warn_day", day.toLong())
                notify(app, 5705, tr("روز ", "اليوم ", "Day ") + Geo.faDigits("$day") + tr(" از ۳۰ روز اقامت", " من ٣٠ يومًا للإقامة", " of your 30-day stay"),
                    tr("مهلت اقامت با مهر ورود نزدیک است؛ بازگشت را برنامه‌ریزی کنید.", "اقتربت نهاية الإقامة؛ خطّط للعودة.", "Your stay limit is close; plan your return."), "border")
            }
        }
    }

    fun notify(c: Context, id: Int, title: String, text: String, route: String? = null) {
        Notifications.ensureChannels(c)
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val b = NotificationCompat.Builder(c, Notifications.CH_CARAVAN).setSmallIcon(R.drawable.ic_stat_mesh).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true)
        if (route != null) b.setContentIntent(PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        runCatching { NotificationManagerCompat.from(c).notify(id, b.build()) }
    }
}

/** Feature 26: medication alarms with «taken» / «later» actions; rescheduled when the time zone changes. */
object MedAlarm {
    const val ACTION_FIRE = "ir.ashganharam.app.MED_FIRE"
    const val ACTION_TAKEN = "ir.ashganharam.app.MED_TAKEN"
    const val ACTION_LATER = "ir.ashganharam.app.MED_LATER"

    private fun pi(c: Context, action: String, id: String) = PendingIntent.getBroadcast(c, (action + id).hashCode(),
        Intent(c, MedReceiver::class.java).setAction(action).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun setAlarm(c: Context, at: Long, p: PendingIntent) = runCatching {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        when {
            Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
            else -> am.setExact(AlarmManager.RTC_WAKEUP, at, p)
        }
    }

    fun rescheduleAll(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        val zone = java.util.TimeZone.getDefault().id
        val now = System.currentTimeMillis()
        app.health.meds.value.forEach { m -> m.nextFire(now, zone)?.let { setAlarm(c, it, pi(c, ACTION_FIRE, m.id)) } }
    }

    fun cancel(c: Context, id: String) = runCatching { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(c, ACTION_FIRE, id)) }

    fun fire(c: Context, id: String) {
        val app = c.applicationContext as? AshganApplication ?: return
        val m = app.health.meds.value.firstOrNull { it.id == id } ?: return
        Notifications.ensureChannels(c)
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) { rescheduleAll(c); return }
        val n = NotificationCompat.Builder(c, Notifications.CH_CARAVAN).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(tr("وقت دارو: ", "موعد الدواء: ", "Medication time: ") + m.name).setContentText(m.dose)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true)
            .addAction(0, tr("خوردم ✓", "تناولته ✓", "Taken ✓"), pi(c, ACTION_TAKEN, id))
            .addAction(0, tr("۱۵ دقیقهٔ دیگر", "بعد ١٥ دقيقة", "In 15 minutes"), pi(c, ACTION_LATER, id)).build()
        runCatching { NotificationManagerCompat.from(c).notify(5800 + (id.hashCode() and 0xff), n) }
        rescheduleAll(c)
    }

    fun later(c: Context, id: String) {
        NotificationManagerCompat.from(c).cancel(5800 + (id.hashCode() and 0xff))
        setAlarm(c, System.currentTimeMillis() + 15 * 60_000L, PendingIntent.getBroadcast(c, ("snz$id").hashCode(),
            Intent(c, MedReceiver::class.java).setAction(ACTION_FIRE).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }
}

class MedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getStringExtra("id")
        when (i.action) {
            MedAlarm.ACTION_FIRE -> id?.let { MedAlarm.fire(c, it) }
            MedAlarm.ACTION_TAKEN -> id?.let { NotificationManagerCompat.from(c).cancel(5800 + (it.hashCode() and 0xff)) }
            MedAlarm.ACTION_LATER -> id?.let { MedAlarm.later(c, it) }
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> { MedAlarm.rescheduleAll(c); PrayerAlarm.schedule(c); ScheduleAlarm.schedule(c); CareAlarm.schedule(c) }
        }
    }
}
