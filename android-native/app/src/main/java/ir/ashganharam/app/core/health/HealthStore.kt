package ir.ashganharam.app.core.health

import android.content.Context
import ir.ashganharam.app.core.LocalVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Local health/money/devotion data (v1.9). */
class HealthStore(context: Context) {
    private val c = context.applicationContext
    private val prefs = c.getSharedPreferences("ashgan_health", Context.MODE_PRIVATE)

    private val _meds = MutableStateFlow(Medication.listFrom(prefs.getString("meds", null)))
    val meds: StateFlow<List<Medication>> = _meds
    fun saveMed(m: Medication) { val l = _meds.value.filterNot { it.id == m.id } + m; _meds.value = l; prefs.edit().putString("meds", Medication.listToJson(l)).apply() }
    fun removeMed(id: String) { val l = _meds.value.filterNot { it.id == id }; _meds.value = l; prefs.edit().putString("meds", Medication.listToJson(l)).apply() }

    private val _expenses = MutableStateFlow(Expense.listFrom(prefs.getString("expenses", null)))
    val expenses: StateFlow<List<Expense>> = _expenses
    fun saveExpense(e: Expense) { val l = _expenses.value.filterNot { it.id == e.id } + e; _expenses.value = l; prefs.edit().putString("expenses", Expense.listToJson(l)).apply() }
    fun removeExpense(id: String) { val l = _expenses.value.filterNot { it.id == id }; _expenses.value = l; prefs.edit().putString("expenses", Expense.listToJson(l)).apply() }
    var people: List<String>
        get() = prefs.getString("people", "")!!.split('\n').filter { it.isNotBlank() }
        set(v) { prefs.edit().putString("people", v.distinct().joinToString("\n")).apply() }

    private val _requests = MutableStateFlow(Request.listFrom(prefs.getString("requests", null)))
    val requests: StateFlow<List<Request>> = _requests
    fun saveRequest(r: Request) { val l = _requests.value.filterNot { it.id == r.id } + r; _requests.value = l; prefs.edit().putString("requests", Request.listToJson(l)).apply() }
    fun removeRequest(id: String) { val l = _requests.value.filterNot { it.id == id }; _requests.value = l; prefs.edit().putString("requests", Request.listToJson(l)).apply() }

    var tasbih: Tasbih
        get() = Tasbih(prefs.getInt("tb_c", 0), prefs.getInt("tb_g", 33), prefs.getInt("tb_r", 0))
        set(v) { prefs.edit().putInt("tb_c", v.count).putInt("tb_g", v.goal).putInt("tb_r", v.rounds).apply() }

    fun getLong(k: String) = prefs.getLong(k, 0L)
    fun putLong(k: String, v: Long) = prefs.edit().putLong(k, v).apply()
    fun getString(k: String) = prefs.getString(k, null)
    fun putString(k: String, v: String?) = prefs.edit().putString(k, v).apply()
}

/**
 * Feature 30: encrypted document wallet. Each file is AES-256-GCM with a random app key that is itself sealed by the
 * Android Keystore (LocalVault). Files live in private storage; the screen uses FLAG_SECURE.
 */
class DocVault(context: Context) {
    private val c = context.applicationContext
    private val dir = File(c.filesDir, "docs").apply { mkdirs() }
    private val prefs = c.getSharedPreferences("ashgan_docs", Context.MODE_PRIVATE)
    data class Doc(val id: String, val title: String, val kind: String, val expiry: String, val atMs: Long)

    private val _docs = MutableStateFlow(load())
    val docs: StateFlow<List<Doc>> = _docs

    private fun load(): List<Doc> = runCatching {
        val a = org.json.JSONArray(prefs.getString("index", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Doc(it.getString("id"), it.optString("t"), it.optString("k"), it.optString("e"), it.optLong("at")) }
    }.getOrDefault(emptyList())
    private fun saveIndex(l: List<Doc>) { _docs.value = l; prefs.edit().putString("index", org.json.JSONArray().also { a -> l.forEach { d -> a.put(org.json.JSONObject().put("id", d.id).put("t", d.title).put("k", d.kind).put("e", d.expiry).put("at", d.atMs)) } }.toString()).apply() }

    private fun key(): ByteArray {
        prefs.getString("k", null)?.let { s -> LocalVault.open(s)?.let { return it } }
        val k = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("k", LocalVault.seal(k)).apply()
        return k
    }

    fun add(title: String, kind: String, expiry: String, jpeg: ByteArray): Doc {
        val id = ir.ashganharam.app.mesh.Envelope.newId().take(16)
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cph = Cipher.getInstance("AES/GCM/NoPadding"); cph.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key(), "AES"), GCMParameterSpec(128, iv))
        cph.updateAAD(id.toByteArray())
        File(dir, "$id.enc").writeBytes(iv + cph.doFinal(jpeg))
        val d = Doc(id, title.take(60), kind, expiry.take(10), System.currentTimeMillis())
        saveIndex(_docs.value + d)
        return d
    }

    fun read(id: String): ByteArray? = runCatching {
        val b = File(dir, "$id.enc").readBytes()
        val cph = Cipher.getInstance("AES/GCM/NoPadding"); cph.init(Cipher.DECRYPT_MODE, SecretKeySpec(key(), "AES"), GCMParameterSpec(128, b.copyOfRange(0, 12)))
        cph.updateAAD(id.toByteArray())
        cph.doFinal(b, 12, b.size - 12)
    }.getOrNull()

    fun update(d: Doc) = saveIndex(_docs.value.map { if (it.id == d.id) d else it })
    fun remove(id: String) { File(dir, "$id.enc").delete(); saveIndex(_docs.value.filterNot { it.id == id }) }
}
