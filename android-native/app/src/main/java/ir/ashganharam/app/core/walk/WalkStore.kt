package ir.ashganharam.app.core.walk

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Local walking data: track (JSON lines in private storage), home point, today's steps, drafts. Never leaves the phone. */
class WalkStore(context: Context) {
    private val c = context.applicationContext
    private val prefs = c.getSharedPreferences("ashgan_walk", Context.MODE_PRIVATE)
    private val trackFile = File(c.filesDir, "track.jsonl")

    data class Home(val lat: Double, val lon: Double, val label: String)
    private val _home = MutableStateFlow(loadHome())
    val home: StateFlow<Home?> = _home
    private fun loadHome(): Home? = if (!prefs.contains("home_lat")) null else Home(prefs.getFloat("home_lat", 0f).toDouble(), prefs.getFloat("home_lon", 0f).toDouble(), prefs.getString("home_label", "") ?: "")
    fun setHome(h: Home?) {
        _home.value = h
        if (h == null) prefs.edit().remove("home_lat").remove("home_lon").remove("home_label").apply()
        else prefs.edit().putFloat("home_lat", h.lat.toFloat()).putFloat("home_lon", h.lon.toFloat()).putString("home_label", h.label.take(60)).apply()
    }

    private val _points = MutableStateFlow(readTrack())
    /** Track of the last 7 days. */
    val points: StateFlow<List<TrackPoint>> = _points

    @Synchronized fun addPoint(p: TrackPoint) {
        val last = _points.value.lastOrNull()
        if (last != null && p.t - last.t < 20_000) return
        runCatching { trackFile.appendText("${p.lat},${p.lon},${p.t},${p.acc}\n") }
        _points.value = (_points.value + p).takeLast(20_000)
    }

    @Synchronized fun clearTrack() { runCatching { trackFile.delete() }; _points.value = emptyList() }

    private fun readTrack(): List<TrackPoint> = runCatching {
        if (!trackFile.exists()) return emptyList()
        val since = System.currentTimeMillis() - 7L * 24 * 3600_000
        trackFile.readLines().mapNotNull { l -> l.split(',').takeIf { it.size >= 3 }?.let { runCatching { TrackPoint(it[0].toDouble(), it[1].toDouble(), it[2].toLong(), it.getOrNull(3)?.toFloat() ?: 0f) }.getOrNull() } }
            .filter { it.t >= since }.takeLast(20_000)
    }.getOrDefault(emptyList())

    fun todayPoints(now: Long = System.currentTimeMillis()): List<TrackPoint> {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0) }
        return _points.value.filter { it.t >= cal.timeInMillis }
    }

    // ---- steps (feature 13)
    private fun today() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    private val _steps = MutableStateFlow(if (prefs.getString("steps_day", "") == today()) prefs.getLong("steps", 0) else 0L)
    val steps: StateFlow<Long> = _steps

    /** From TYPE_STEP_COUNTER (cumulative since boot): keeps a per-day base. */
    @Synchronized fun onCounter(total: Long) {
        val day = today()
        if (prefs.getString("steps_day", "") != day || total < prefs.getLong("steps_base", Long.MAX_VALUE)) {
            prefs.edit().putString("steps_day", day).putLong("steps_base", total - (if (prefs.getString("steps_day", "") == day) _steps.value else 0)).apply()
        }
        val v = (total - prefs.getLong("steps_base", total)).coerceAtLeast(0)
        _steps.value = v; prefs.edit().putLong("steps", v).apply()
    }

    /** From the accelerometer fallback: +1 step. */
    @Synchronized fun addStep() {
        val day = today()
        if (prefs.getString("steps_day", "") != day) { prefs.edit().putString("steps_day", day).putLong("steps", 0).putLong("steps_base", Long.MAX_VALUE).apply(); _steps.value = 0 }
        _steps.value += 1
        if (_steps.value % 10 == 0L) prefs.edit().putLong("steps", _steps.value).apply()
    }

    var separationM: Int
        get() = prefs.getInt("sep_m", 500)
        set(v) { prefs.edit().putInt("sep_m", v.coerceIn(100, 5000)).apply() }

    // ---- drafts for when internet returns (feature 22)
    private val _drafts = MutableStateFlow(Draft.listFrom(prefs.getString("drafts", null)))
    val drafts: StateFlow<List<Draft>> = _drafts
    fun saveDraft(d: Draft) { val l = _drafts.value.filterNot { it.id == d.id } + d; _drafts.value = l; prefs.edit().putString("drafts", Draft.listToJson(l)).apply() }
    fun removeDraft(id: String) { val l = _drafts.value.filterNot { it.id == id }; _drafts.value = l; prefs.edit().putString("drafts", Draft.listToJson(l)).apply() }
}
