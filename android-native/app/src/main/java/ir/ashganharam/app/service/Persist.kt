package ir.ashganharam.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.Keys
import java.util.concurrent.TimeUnit

/**
 * v1.14 background persistence without user steps (owner request). Android gives no app a way to switch on an OEM
 * «autostart» for itself, so the app depends on it as little as possible:
 *  - the background service is on by default and starts at first launch, after an update and after a reboot;
 *  - a WorkManager watchdog (every 15 min) and an AlarmManager watchdog (exact when allowed, else inexact,
 *    allow-while-idle) restart it if the system or the maker's battery manager killed it;
 *  - swiping the app away schedules a restart in a few seconds.
 */
object Persist {
    const val WORK = "mesh-watchdog"
    const val ACTION_ALARM = "ir.ashganharam.app.WATCHDOG"
    const val PERIOD_MS = 15L * 60 * 1000
    const val TASK_REMOVED_DELAY_MS = 3_000L

    /** Background running is on unless the user explicitly turned it off. */
    fun wanted(app: AshganApplication): Boolean { app.initIfNeeded(); return app.settings.isOn(Keys.BG_SERVICE, true) }

    /** First launch and updates: a user who never touched the switch gets background running on. */
    fun ensureDefaultOn(app: AshganApplication) { app.initIfNeeded(); if (!app.settings.has(Keys.BG_SERVICE)) app.settings.setFlag(Keys.BG_SERVICE, true) }

    fun ensure(c: Context) {
        val app = c.applicationContext as? AshganApplication ?: return
        if (!wanted(app)) { cancel(c); return }
        runCatching {
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WatchdogWorker>(15, TimeUnit.MINUTES).build())
        }
        arm(c, PERIOD_MS)
    }

    fun cancel(c: Context) {
        runCatching { WorkManager.getInstance(c).cancelUniqueWork(WORK) }
        runCatching { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(alarmIntent(c)) }
    }

    private fun alarmIntent(c: Context) = PendingIntent.getBroadcast(c, 4711, Intent(c, WatchdogReceiver::class.java).setAction(ACTION_ALARM),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Exact (allow-while-idle) when the app may, inexact allow-while-idle otherwise; both wake the phone from Doze. */
    fun arm(c: Context, inMs: Long) = runCatching {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = SystemClock.elapsedRealtime() + inMs
        val pi = alarmIntent(c)
        when {
            Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            else -> am.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    /** Starts the service when it should run and is not running. Background starts never ask for the location type. */
    fun kick(c: Context, background: Boolean) {
        val app = c.applicationContext as? AshganApplication ?: return
        if (!wanted(app)) return
        if (!MeshForegroundService.running) MeshForegroundService.start(c, fromBoot = background)
    }

    /** Pure decision used by every trigger (unit-tested). */
    fun shouldRestart(wanted: Boolean, running: Boolean, userUnlocked: Boolean) = wanted && !running && userUnlocked

    fun userUnlocked(c: Context) = Build.VERSION.SDK_INT < 24 || (c.getSystemService(Context.USER_SERVICE) as android.os.UserManager).isUserUnlocked
}

class WatchdogWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? AshganApplication ?: return Result.success()
        if (Persist.shouldRestart(Persist.wanted(app), MeshForegroundService.running, true)) Persist.kick(applicationContext, background = true)
        Persist.arm(applicationContext, Persist.PERIOD_MS)
        return Result.success()
    }
}

/** Alarm watchdog and the restart after the app is swiped away. Also retries a boot that happened while the phone was locked. */
class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!Persist.userUnlocked(c)) { Persist.arm(c, 60_000L); return }   // direct-boot: wait for the first unlock
        val app = c.applicationContext as? AshganApplication ?: return
        if (!Persist.wanted(app)) return
        Persist.kick(c, background = true)
        Persist.arm(c, Persist.PERIOD_MS)
    }
}

/**
 * Xiaomi/Redmi/Poco keep «autostart» in a private app-op (10008). Reading it is not an official API, so the result is
 * only trusted when the call works; null = unknown (other makers, or the call failed).
 */
object AutostartState {
    const val MIUI_OP_AUTO_START = 10008
    fun read(c: Context): Boolean? {
        if (ir.ashganharam.app.core.mesh2.OemAutostart.brandKey(Build.MANUFACTURER ?: "") != "xiaomi") return null
        return runCatching {
            val ops = c.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            val m = android.app.AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            (m.invoke(ops, MIUI_OP_AUTO_START, c.applicationInfo.uid, c.packageName) as Int) == android.app.AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }
    /** The one-time automatic jump to the maker's toggle: only when the state is known to be off, and only once. */
    fun shouldOfferOnce(state: Boolean?, alreadyShown: Boolean) = state == false && !alreadyShown
}
