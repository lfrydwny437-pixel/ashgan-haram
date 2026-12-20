package ir.ashganharam.app.mesh

import android.content.Context
import ir.ashganharam.app.core.ProfileStore
import ir.ashganharam.app.core.caravan.CaravanCrypto
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.lostfound.LostFound
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lost & found board (see core/lostfound/LostFound for the rules). My own posts are kept on this phone and re-signed
 * every 12 h while they are open, so they keep travelling until they expire; received posts live in the mesh queue.
 */
class LostFoundService(private val context: Context, private val mesh: MeshManager, private val profile: ProfileStore, private val myX: () -> String?) {
    private val prefs = context.getSharedPreferences("ashgan_lostfound", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val _mine = MutableStateFlow(loadMine())
    /** My posts (also when they are not on the board any more). */
    val mine: StateFlow<List<LostFound.Post>> = _mine

    init {
        mesh.lostFoundHandler = { e, p ->
            val post = LostFound.parse(p, e.senderKeyId, System.currentTimeMillis())
            if (post != null && !post.deleted && !post.resolved && post.updatedAtMs > System.currentTimeMillis() - 60 * 60_000)
                ir.ashganharam.app.service.Notifications.lostFound(context,
                    if (post.type == LostFound.Type.LOST) tr("گمشده: ", "مفقود: ", "Lost: ") + post.title else tr("پیدا شده: ", "تم العثور: ", "Found: ") + post.title,
                    post.place, icon = if (post.type == LostFound.Type.LOST) ir.ashganharam.app.R.drawable.ic3d_magnifying_glass else ir.ashganharam.app.R.drawable.ic3d_open_hands)
        }
        mesh.extraSync = { reannounce() }
    }

    /** Every version of every post that reached this phone (mine included), parsed and validated. */
    val versions: Flow<List<LostFound.Post>> = mesh.dao.lostFound().map { rows ->
        val now = System.currentTimeMillis()
        rows.mapNotNull { r -> r.extra?.let { runCatching { JSONObject(it) }.getOrNull() }?.let { LostFound.parse(it, r.senderKeyId, now) } }
    }

    private fun loadMine(): List<LostFound.Post> = runCatching {
        val a = JSONArray(prefs.getString("mine", "[]"))
        val me = MeshIdentity.senderKeyId
        (0 until a.length()).mapNotNull { LostFound.parse(a.getJSONObject(it), me, Long.MAX_VALUE / 2) }
    }.getOrDefault(emptyList())

    private fun saveMine(l: List<LostFound.Post>) {
        val now = System.currentTimeMillis()
        val keep = l.filter { it.expiresAtMs > now - LostFound.DAY_MS }   // a day after expiry they are forgotten
        _mine.value = keep
        prefs.edit().putString("mine", JSONArray().apply { keep.forEach { put(it.toJson()) } }.toString()).apply()
    }

    suspend fun create(type: LostFound.Type, title: String, description: String, place: String, lat: Double?, lon: Double?, photoB64: String?, days: Int): LostFound.Post = lock.withLock {
        val now = System.currentTimeMillis()
        val me = MeshIdentity.senderKeyId
        val p = LostFound.Post(LostFound.newId(me, CaravanCrypto.randomBytes(8)), me, profile.name, myX().orEmpty(), type,
            title.trim().take(LostFound.TITLE_MAX), description.trim().take(LostFound.DESC_MAX), place.trim().take(LostFound.PLACE_MAX),
            lat, lon, photoB64?.takeIf { it.length <= LostFound.PHOTO_B64_MAX }, now, LostFound.clampExpiry(now, days), false, false)
        saveMine(_mine.value + p)
        announce(p)
        p
    }

    suspend fun setResolved(id: String, resolved: Boolean) = update(id) { it.copy(resolved = resolved) }
    suspend fun delete(id: String) = update(id) { it.copy(deleted = true) }

    private suspend fun update(id: String, f: (LostFound.Post) -> LostFound.Post) = lock.withLock {
        val p = _mine.value.firstOrNull { it.id == id } ?: return@withLock
        val now = System.currentTimeMillis()
        val n = f(p).copy(updatedAtMs = maxOf(now, p.updatedAtMs + 1), authorName = profile.name, authorX = myX().orEmpty())
        saveMine(_mine.value.map { if (it.id == id) n else it })
        announce(n)
    }

    private suspend fun announce(p: LostFound.Post) {
        val payload = p.toJson()
        // A re-announcement is a new signed version with the same post id (u unchanged = same content; newest u wins).
        val ttl = (p.expiresAtMs - System.currentTimeMillis()).coerceIn(60_000L, 23L * 60 * 60 * 1000)
        mesh.publish(MeshManager.LOST_FOUND, payload, ttl, LostFound.MAX_HOPS, refId = p.id, body = p.title,
            lat = p.lat, lon = p.lon, extra = JSONObject(payload.toString()).put("v", 1).put("kind", MeshManager.LOST_FOUND).toString())
        prefs.edit().putLong("ann_${p.id}", System.currentTimeMillis()).apply()
    }

    /** Re-signs my open posts every 12 h (called on every new neighbour). */
    suspend fun reannounce() = lock.withLock {
        val now = System.currentTimeMillis()
        _mine.value.forEach { p -> if (LostFound.reannounceDue(p, prefs.getLong("ann_${p.id}", 0), now)) runCatching { announce(p) } }
    }
}
