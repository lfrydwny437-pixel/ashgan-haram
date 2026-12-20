package ir.ashganharam.app.core.backup

import android.content.Context
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.LocalVault
import org.json.JSONArray
import org.json.JSONObject

/**
 * Feature 38: backup to a password-protected file and restore on a new phone.
 * Included: caravans and their keys, the private-message key, settings, saved places, essentials, the lost card,
 * medical profile, dependants, walking data (home point, drafts), medications, expenses, prayer requests, prayer settings.
 * NOT included: the mesh signing identity (it lives in the Android Keystore and cannot leave the phone — the new phone
 * gets a new identity), the encrypted document wallet (too large; re-add the photos), and message history.
 */
object Backup {
    private val FILES = listOf("ashgan_settings", "ashgan_walk", "ashgan_health", "ashgan_prayer", "ashgan_safety", "ashgan_care")
    /** Values sealed with this phone's Keystore: opened for export, re-sealed on import. */
    private val SEALED = mapOf("ashgan_safety" to setOf("medical", "dependents", "child_pin"), "ashgan_care" to setOf("cycle", "ids"))

    suspend fun export(app: AshganApplication): ByteArray {
        val root = JSONObject().put("v", 1).put("app", ir.ashganharam.app.BuildConfig.VERSION_NAME).put("at", System.currentTimeMillis())
        val prefs = JSONObject()
        FILES.forEach { name ->
            val sp = app.getSharedPreferences(name, Context.MODE_PRIVATE)
            val o = JSONObject()
            sp.all.forEach { (k, v) ->
                val sealed = SEALED[name]?.contains(k) == true
                when {
                    sealed && v is String -> LocalVault.open(v)?.let { o.put(k, JSONObject().put("t", "sealed").put("v", String(it, Charsets.UTF_8))) }
                    v is String -> o.put(k, JSONObject().put("t", "s").put("v", v))
                    v is Boolean -> o.put(k, JSONObject().put("t", "b").put("v", v))
                    v is Int -> o.put(k, JSONObject().put("t", "i").put("v", v))
                    v is Long -> o.put(k, JSONObject().put("t", "l").put("v", v))
                    v is Float -> o.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                    v is Set<*> -> o.put(k, JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() })))
                }
            }
            prefs.put(name, o)
        }
        root.put("prefs", prefs).put("caravan", app.caravan.exportBackup())
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    data class Result(val caravans: Int, val files: Int)

    suspend fun restore(app: AshganApplication, plain: ByteArray): Result? = runCatching {
        val root = JSONObject(String(plain, Charsets.UTF_8))
        if (root.optInt("v") != 1) return null
        val prefs = root.getJSONObject("prefs")
        var files = 0
        FILES.forEach { name ->
            val o = prefs.optJSONObject(name) ?: return@forEach
            val ed = app.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            o.keys().forEach { k ->
                val e = o.getJSONObject(k)
                when (e.optString("t")) {
                    "sealed" -> ed.putString(k, LocalVault.seal(e.getString("v").toByteArray(Charsets.UTF_8)))
                    "s" -> ed.putString(k, e.getString("v"))
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "ss" -> ed.putStringSet(k, e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                }
            }
            ed.commit(); files++
        }
        val n = root.optJSONObject("caravan")?.let { app.caravan.importBackup(it) } ?: 0
        Result(n, files)
    }.getOrNull()
}
