package ir.ashganharam.app.core.pilgrim

import android.content.Context
import ir.ashganharam.app.core.LocalVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * v1.19 storage for N14 (my caravan dossier), N17 (parked car) and N18 (driver mode). Everything is sealed with the
 * app's Keystore key (LocalVault) and stays on this phone; nothing here goes on the mesh.
 */
class RoadStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("ashgan_road", Context.MODE_PRIVATE)
    private val dir get() = java.io.File(app.filesDir, "road").apply { mkdirs() }

    data class Dossier(val caravan: String = "", val office: String = "", val managerPhone: String = "", val hotelFa: String = "",
                       val hotelAr: String = "", val area: String = "", val contractPhoto: String? = null) {
        fun toJson() = JSONObject().put("c", caravan).put("o", office).put("m", managerPhone).put("hf", hotelFa).put("ha", hotelAr).put("a", area).put("p", contractPhoto ?: "")
        val isEmpty get() = caravan.isBlank() && office.isBlank() && managerPhone.isBlank() && hotelFa.isBlank() && hotelAr.isBlank()
        companion object {
            fun from(o: JSONObject) = Dossier(o.optString("c"), o.optString("o"), o.optString("m"), o.optString("hf"), o.optString("ha"), o.optString("a"), o.optString("p").takeIf { it.isNotBlank() })
        }
    }

    data class Parking(val lat: Double, val lon: Double, val atMs: Long, val plate: String = "", val note: String = "", val photo: String? = null) {
        fun toJson() = JSONObject().put("la", lat).put("lo", lon).put("t", atMs).put("pl", plate).put("n", note).put("p", photo ?: "")
        companion object {
            fun from(o: JSONObject) = Parking(o.getDouble("la"), o.getDouble("lo"), o.getLong("t"), o.optString("pl"), o.optString("n"), o.optString("p").takeIf { it.isNotBlank() })
        }
    }

    private fun readSealed(key: String): JSONObject? = prefs.getString(key, null)?.let { LocalVault.open(it) }?.let { runCatching { JSONObject(String(it, Charsets.UTF_8)) }.getOrNull() }
    private fun writeSealed(key: String, o: JSONObject?) {
        if (o == null) prefs.edit().remove(key).apply() else prefs.edit().putString(key, LocalVault.seal(o.toString().toByteArray(Charsets.UTF_8))).apply()
    }

    private val _dossier = MutableStateFlow(readSealed("dossier")?.let { Dossier.from(it) } ?: Dossier())
    val dossier: StateFlow<Dossier> = _dossier
    fun saveDossier(d: Dossier) { _dossier.value = d; writeSealed("dossier", d.toJson()) }

    private val _parking = MutableStateFlow(readSealed("parking")?.let { runCatching { Parking.from(it) }.getOrNull() })
    val parking: StateFlow<Parking?> = _parking
    fun park(p: Parking) { _parking.value = p; writeSealed("parking", p.toJson()) }
    fun clearParking() { _parking.value?.photo?.let { deletePhoto(it) }; _parking.value = null; writeSealed("parking", null) }

    var capPerDay: Int
        get() = prefs.getInt("cap", ParkingFee.DEFAULT_CAP_TOMAN)
        set(v) = prefs.edit().putInt("cap", v.coerceIn(0, 10_000_000)).apply()

    // ---- N18 driver mode
    private val _driver = MutableStateFlow(prefs.getBoolean("driver", false))
    val driver: StateFlow<Boolean> = _driver
    fun setDriver(on: Boolean) { _driver.value = on; prefs.edit().putBoolean("driver", on).apply(); if (!on) saveFatigue(DriveFatigue.State()) }
    fun fatigue(): DriveFatigue.State = DriveFatigue.State(prefs.getLong("f_since", 0).takeIf { it > 0 }, prefs.getLong("f_slow", 0).takeIf { it > 0 }, prefs.getLong("f_alert", 0).takeIf { it > 0 })
    fun saveFatigue(s: DriveFatigue.State) = prefs.edit().putLong("f_since", s.drivingSince ?: 0).putLong("f_slow", s.slowSince ?: 0).putLong("f_alert", s.lastAlert ?: 0).apply()

    // ---- photos (contract, parking receipt): JPEG sealed on disk
    fun savePhoto(jpeg: ByteArray): String {
        val name = java.util.UUID.randomUUID().toString().take(12) + ".sealed"
        java.io.File(dir, name).writeText(LocalVault.seal(jpeg))
        return name
    }
    fun photo(name: String): ByteArray? = runCatching { LocalVault.open(java.io.File(dir, name).readText()) }.getOrNull()
    fun deletePhoto(name: String) { runCatching { java.io.File(dir, name).delete() } }
}
