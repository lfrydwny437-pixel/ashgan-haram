package ir.ashganharam.app.core.safety

import android.content.Context
import ir.ashganharam.app.core.LocalVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Local storage of the personal-safety features. The medical profile and dependents are sealed with the
 * Android Keystore (LocalVault); nothing is sent anywhere unless the user attaches it to an SOS.
 */
class SafetyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ashgan_safety", Context.MODE_PRIVATE)

    private fun sealedGet(key: String): String? = prefs.getString(key, null)?.let { LocalVault.open(it)?.let { b -> String(b, Charsets.UTF_8) } }
    private fun sealedPut(key: String, v: String) { prefs.edit().putString(key, LocalVault.seal(v.toByteArray(Charsets.UTF_8))).apply() }

    private val _card = MutableStateFlow(LostCard.parse(prefs.getString("lost_card", null)))
    val card: StateFlow<LostCard> = _card
    fun setCard(c: LostCard) { _card.value = c; prefs.edit().putString("lost_card", c.toJson().toString()).apply() }

    private val _medical = MutableStateFlow(MedicalProfile.parse(runCatching { sealedGet("medical") }.getOrNull()))
    val medical: StateFlow<MedicalProfile> = _medical
    fun setMedical(m: MedicalProfile) { _medical.value = m; runCatching { sealedPut("medical", m.toJson().toString()) } }

    private val _dependents = MutableStateFlow(Dependent.listFrom(runCatching { sealedGet("dependents") }.getOrNull()))
    val dependents: StateFlow<List<Dependent>> = _dependents
    fun saveDependent(d: Dependent) { val l = _dependents.value.filterNot { it.id == d.id } + d; _dependents.value = l; runCatching { sealedPut("dependents", Dependent.listToJson(l)) } }
    fun removeDependent(id: String) { val l = _dependents.value.filterNot { it.id == id }; _dependents.value = l; runCatching { sealedPut("dependents", Dependent.listToJson(l)) } }

    /** Return timer: due time (0 = none) and when it was set. */
    private val _returnDue = MutableStateFlow(prefs.getLong("return_due", 0L))
    val returnDue: StateFlow<Long> = _returnDue
    val returnSetAt: Long get() = prefs.getLong("return_set", 0L)
    val returnNote: String get() = prefs.getString("return_note", "") ?: ""
    fun setReturn(due: Long, note: String) { _returnDue.value = due; prefs.edit().putLong("return_due", due).putLong("return_set", System.currentTimeMillis()).putString("return_note", note.take(120)).apply() }

    /** Child mode exit PIN (4 digits), sealed. */
    fun setChildPin(pin: String) = runCatching { sealedPut("child_pin", pin) }
    fun checkChildPin(pin: String) = runCatching { sealedGet("child_pin") == pin }.getOrDefault(false)
    fun hasChildPin() = prefs.contains("child_pin")
}
