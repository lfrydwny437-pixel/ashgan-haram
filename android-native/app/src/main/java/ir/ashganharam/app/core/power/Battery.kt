package ir.ashganharam.app.core.power

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** Battery level and charging state from the sticky ACTION_BATTERY_CHANGED broadcast (no receiver kept registered). */
object Battery {
    data class Status(val pct: Int?, val charging: Boolean)

    fun read(c: Context): Status = runCatching {
        val i: Intent = c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return Status(null, false)
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else null
        Status(pct, st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL)
    }.getOrDefault(Status(null, false))
}
