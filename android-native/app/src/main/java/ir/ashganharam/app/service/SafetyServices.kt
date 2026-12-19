package ir.ashganharam.app.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.safety.FallDetector
import ir.ashganharam.app.core.safety.PowerPressCounter
import ir.ashganharam.app.core.safety.ReturnTimer
import ir.ashganharam.app.core.safety.Siren
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Feature 1: the "I'm lost" card as a PUBLIC notification, readable on the lock screen without unlocking. */
object LockCard {
    const val CH = "lost_card"
    const val ID = 4700

    fun update(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        val card = app.safety.card.value
        val nm = NotificationManagerCompat.from(c)
        if (!card.showOnLockScreen || card.isEmpty()) { runCatching { nm.cancel(ID) }; return }
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CH, tr("کارت «گم شده‌ام»", "بطاقة «أنا تائه»", "«I'm lost» card"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null); enableVibration(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC })
        val lines = card.lines(app.safety.medical.value)
        val style = NotificationCompat.InboxStyle().also { s -> lines.drop(1).forEach { s.addLine(it) } }
        val open = PendingIntent.getActivity(c, 47, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "lostcard")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(lines.first()).setContentText(lines.drop(1).joinToString(" • ")).setStyle(style)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setPriority(NotificationCompat.PRIORITY_DEFAULT).setContentIntent(open)
        b.setPublicVersion(b.build())
        runCatching { nm.notify(ID, b.build()) }
    }
}

/** Feature 5: torch (CameraManager on API 23+, the old Camera API on 21–22). The UI falls back to a flashing screen. */
class Torch(private val c: Context) {
    @Suppress("DEPRECATION") private var legacy: android.hardware.Camera? = null
    private var cameraId: String? = null

    fun available(): Boolean = c.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_FLASH)

    @Suppress("DEPRECATION")
    fun set(on: Boolean): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 23) {
            val cm = c.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val id = cameraId ?: cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }?.also { cameraId = it } ?: return false
            cm.setTorchMode(id, on); true
        } else {
            if (on) {
                val cam = legacy ?: android.hardware.Camera.open().also { legacy = it }
                val p = cam.parameters; p.flashMode = android.hardware.Camera.Parameters.FLASH_MODE_TORCH; cam.parameters = p
                runCatching { cam.setPreviewTexture(android.graphics.SurfaceTexture(0)) }; cam.startPreview(); true
            } else { legacy?.let { runCatching { it.stopPreview() }; it.release() }; legacy = null; true }
        }
    }.getOrDefault(false)
}

/** Feature 6: loud siren on the ALARM stream (rings even in silent mode on most phones). */
class SirenPlayer(private val c: Context) {
    private var track: AudioTrack? = null
    private var savedVolume = -1

    @Suppress("DEPRECATION")
    fun start() {
        if (track != null) return
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
        runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
        val data = Siren.samples()
        val t = AudioTrack(AudioManager.STREAM_ALARM, 22050, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, data.size * 2, AudioTrack.MODE_STATIC)
        t.write(data, 0, data.size)
        t.setLoopPoints(0, data.size, -1)
        t.play(); track = t
    }

    fun stop() {
        track?.let { runCatching { it.stop() }; it.release() }; track = null
        if (savedVolume >= 0) runCatching { (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0) }
        savedVolume = -1
    }
}

/**
 * Features 7 and 9 run inside the foreground service: fall detection (accelerometer) with a 30-second cancellable
 * countdown, and the hidden SOS by pressing the power button 5 times. Both are off by default.
 */
object SafetyWatch {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sensorListener: SensorEventListener? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var countdownJob: Job? = null
    const val COUNTDOWN_S = 30
    private val _countdown = MutableStateFlow(0)
    /** Seconds left before an automatic SOS after a fall (0 = none). The app shows a full-screen cancel. */
    val countdown: StateFlow<Int> = _countdown
    const val CH_FALL = "fall_alarm"
    const val ID_FALL = 4800
    const val ACTION_CANCEL_FALL = "ir.ashganharam.app.CANCEL_FALL"

    fun sync(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        if (app.settings.isOn(Keys.FALL_DETECT, false)) startFall(app) else stopFall(app)
        if (app.settings.isOn(Keys.POWER_SOS, false)) startPower(app) else stopPower(app)
    }

    fun stopAll(c: Context) { val app = c.applicationContext as? AshganApplication ?: return; stopFall(app); stopPower(app) }

    private fun startFall(app: AshganApplication) {
        if (sensorListener != null) return
        val sm = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val det = FallDetector()
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val g = kotlin.math.sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble()) / SensorManager.GRAVITY_EARTH
                if (det.onSample(g, System.currentTimeMillis())) { det.reset(); startCountdown(app) }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_GAME)) sensorListener = l
    }

    private fun stopFall(app: AshganApplication) {
        sensorListener?.let { (app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.unregisterListener(it) }
        sensorListener = null
    }

    fun startCountdown(app: AshganApplication) {
        if (countdownJob?.isActive == true) return
        vibrate(app, longArrayOf(0, 600, 300, 600, 300, 600))
        countdownJob = scope.launch {
            for (s in COUNTDOWN_S downTo 1) { _countdown.value = s; notifyFall(app, s); delay(1000) }
            _countdown.value = 0
            NotificationManagerCompat.from(app).cancel(ID_FALL)
            sendAutoSos(app, tr("زمین خوردم و حرکت نمی‌کنم (درخواست خودکار)", "سقطتُ ولا أتحرك (طلب تلقائي)", "I fell and am not moving (automatic request)"))
        }
    }

    fun cancelCountdown(c: Context) {
        countdownJob?.cancel(); countdownJob = null; _countdown.value = 0
        NotificationManagerCompat.from(c).cancel(ID_FALL)
    }

    private fun notifyFall(app: AshganApplication, s: Int) {
        if (Build.VERSION.SDK_INT >= 26) app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CH_FALL, tr("هشدار زمین خوردن", "تنبيه السقوط", "Fall alert"), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(app, 48, Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "fall")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val cancel = PendingIntent.getBroadcast(app, 49, Intent(app, SafetyReceiver::class.java).setAction(ACTION_CANCEL_FALL), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, CH_FALL).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(tr("حالتان خوب است؟", "هل أنت بخير؟", "Are you OK?"))
            .setContentText(tr("تا ", "خلال ", "Help request in ") + s + tr(" ثانیهٔ دیگر درخواست کمک فرستاده می‌شود.", " ثانية يُرسل طلب المساعدة.", " seconds."))
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM).setOnlyAlertOnce(true)
            .setFullScreenIntent(open, true).setContentIntent(open)
            .addAction(0, tr("خوبم، لغو کن", "أنا بخير، ألغِ", "I'm fine, cancel"), cancel).build()
        runCatching { NotificationManagerCompat.from(app).notify(ID_FALL, n) }
    }

    private fun startPower(app: AshganApplication) {
        if (screenReceiver != null) return
        val counter = PowerPressCounter()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (counter.onToggle(System.currentTimeMillis())) {
                    vibrate(app, longArrayOf(0, 200, 120, 200, 120, 600))
                    scope.launch { sendAutoSos(app, tr("درخواست کمک پنهان (۵ بار دکمهٔ پاور)", "طلب مساعدة خفي (٥ ضغطات على زر التشغيل)", "Hidden help request (power button ×5)")) }
                }
            }
        }
        runCatching {
            app.registerReceiver(r, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) })
            screenReceiver = r
        }
    }

    private fun stopPower(app: AshganApplication) { screenReceiver?.let { runCatching { app.unregisterReceiver(it) } }; screenReceiver = null }

    suspend fun sendAutoSos(app: AshganApplication, text: String) {
        val loc = runCatching { ir.ashganharam.app.core.LocationHelper.current(app, 8000) }.getOrNull()
        if (app.mesh.hasPermissions() && !app.mesh.state.value.running) app.mesh.start()
        runCatching { app.mesh.send("sos", text, loc?.latitude, loc?.longitude) }
    }

    @Suppress("DEPRECATION")
    fun vibrate(c: Context, pattern: LongArray) = runCatching {
        val v = c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1)) else v.vibrate(pattern, -1)
    }
}

/** Feature 8: the "if I'm not back" alarm. */
object ReturnAlarm {
    const val ACTION_DUE = "ir.ashganharam.app.RETURN_DUE"
    const val ACTION_REMIND = "ir.ashganharam.app.RETURN_REMIND"
    const val ID = 4900

    private fun pi(c: Context, action: String, code: Int) = PendingIntent.getBroadcast(c, code, Intent(c, SafetyReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    @SuppressLint("MissingPermission")
    fun schedule(c: Context, durationMs: Long, note: String) {
        val app = c.applicationContext as AshganApplication
        val now = System.currentTimeMillis()
        val due = ReturnTimer.dueAt(now, durationMs)
        app.safety.setReturn(due, note)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        fun set(at: Long, p: PendingIntent) = runCatching {
            when {
                Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
                Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
                else -> am.setExact(AlarmManager.RTC_WAKEUP, at, p)
            }
        }
        set(ReturnTimer.reminderAt(now, due), pi(c, ACTION_REMIND, 61))
        set(due, pi(c, ACTION_DUE, 62))
    }

    fun cancel(c: Context) {
        val app = c.applicationContext as AshganApplication
        app.safety.setReturn(0, "")
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching { am.cancel(pi(c, ACTION_REMIND, 61)); am.cancel(pi(c, ACTION_DUE, 62)) }
        NotificationManagerCompat.from(c).cancel(ID)
    }

    fun notifySelf(c: Context, title: String, text: String) {
        Notifications.ensureChannels(c)
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(c, 63, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "safety")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, Notifications.CH_CARAVAN).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open).build()
        runCatching { NotificationManagerCompat.from(c).notify(ID, n) }
    }
}

class SafetyReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as? AshganApplication ?: return
        when (i.action) {
            SafetyWatch.ACTION_CANCEL_FALL -> SafetyWatch.cancelCountdown(c)
            ReturnAlarm.ACTION_REMIND -> if (app.safety.returnDue.value > 0) ReturnAlarm.notifySelf(c,
                tr("برگشتید؟", "هل عدت؟", "Are you back?"),
                tr("زمان «اگر برنگشتم» نزدیک است. اگر رسیده‌اید، در برنامه تأیید کنید؛ وگرنه به کاروان هشدار می‌رود.", "اقترب موعد «إن لم أعد». إن وصلت فأكّد في التطبيق، وإلا يُرسل تنبيه إلى القافلة.", "Your «if I'm not back» time is near. Confirm in the app if you're back; otherwise your caravan is alerted."))
            ReturnAlarm.ACTION_DUE -> {
                if (app.safety.returnDue.value <= 0) return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        val note = app.safety.returnNote
                        val text = tr("هشدار خودکار: قرار بود برگردم و هنوز تأیید نکرده‌ام. ", "تنبيه تلقائي: كان يفترض أن أعود ولم أؤكد بعد. ", "Automatic alert: I was due back and have not confirmed yet. ") + note
                        val loc = runCatching { ir.ashganharam.app.core.LocationHelper.current(app, 8000) }.getOrNull()
                        app.meshServices()
                        if (app.mesh.hasPermissions() && !app.mesh.state.value.running) app.mesh.start()
                        app.meshDb.dao().caravansNow().filter { it.status == "active" }.forEach { cv ->
                            runCatching { app.caravan.sendText(cv.groupId, text) }
                            if (loc != null) runCatching { app.caravan.shareLocation(cv.groupId, loc.latitude, loc.longitude) }
                        }
                        app.safety.setReturn(0, "")
                        ReturnAlarm.notifySelf(c, tr("به کاروان خبر داده شد", "تم إبلاغ القافلة", "Your caravan was alerted"), text)
                    }
                    pending.finish()
                }
            }
        }
    }
}
