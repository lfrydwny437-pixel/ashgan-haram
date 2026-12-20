package ir.ashganharam.app.mesh

import android.content.Context
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.rescue.Crowd
import ir.ashganharam.app.core.rescue.Geohash
import ir.ashganharam.app.core.rescue.Hazard
import ir.ashganharam.app.core.rescue.LostChild
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

/** Public rescue boards on the mesh (roadmap §2, features 2, 3, 6): hazards, crowd cells, lost-child alerts. */
class RescueService(private val context: Context, private val mesh: MeshManager) {
    private val dao = mesh.dao
    fun flow(kind: String, now: Long = System.currentTimeMillis()): Flow<List<MeshMessageEntity>> = dao.byKind(kind, now - 1)

    init {
        mesh.boardHandler = { e, p ->
            if (e.kind == MeshManager.LOST_CHILD && !e.isMine) ir.ashganharam.app.service.HealthWatch.notify(context, 6100 + (e.messageId.hashCode() and 0xff),
                tr("کودک گمشده: ", "طفل مفقود: ", "Lost child: ") + p.optString("cn"),
                listOf(p.optString("cv"), p.optString("d")).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { tr("اگر دیدید، به سرپرست پیام دهید.", "إن رأيته فراسل وليّه.", "If you see them, message the guardian.") }, "lostchild")
            if (e.kind == MeshManager.HAZARD && !e.isMine && near(e.lat, e.lon)) ir.ashganharam.app.service.HealthWatch.notify(context, 6000,
                tr("گزارش خطر در مسیر", "بلاغ خطر على الطريق", "Route hazard reported"), hazardLabel(p.optString("ty")) + (p.optString("note").takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""), "hazards")
            if (e.kind == MeshManager.ASSIST && !e.isMine && System.currentTimeMillis() - e.createdAtMs < ir.ashganharam.app.core.care.Assist.TTL_MS) {
                val app = context.applicationContext as? ir.ashganharam.app.AshganApplication
                val volunteer = app != null && (app.settings.isOn(ir.ashganharam.app.core.Keys.MEDIC_ROLE, false) || app.care.helperRole)
                val me = ir.ashganharam.app.core.LocationHelper.lastKnown(context)
                val d = if (me != null && e.lat != null && e.lon != null) ir.ashganharam.app.core.Geo.distanceM(me.latitude, me.longitude, e.lat, e.lon) else null
                if (ir.ashganharam.app.core.care.Assist.shouldNotify(volunteer, d)) ir.ashganharam.app.service.HealthWatch.notify(context, 6200 + (e.messageId.hashCode() and 0xff),
                    tr("درخواست کمک برای ویلچر", "طلب مساعدة لكرسي متحرك", "Wheelchair help request"),
                    assistLabel(p.optString("k")) + (d?.let { " • " + ir.ashganharam.app.core.Geo.formatDistance(it) } ?: "") + (p.optString("note").takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""), "access")
            }
        }
    }

    /** Only hazards within 10 km notify (unknown position: notify). */
    private fun near(lat: Double?, lon: Double?): Boolean {
        val me = ir.ashganharam.app.core.LocationHelper.lastKnown(context) ?: return true
        return lat == null || lon == null || ir.ashganharam.app.core.Geo.distanceM(me.latitude, me.longitude, lat, lon) < 10_000
    }

    suspend fun reportHazard(type: String, note: String, lat: Double, lon: Double) {
        val p = JSONObject().put("ty", type).put("note", note.take(200)).put("lat", lat).put("lon", lon)
        mesh.publish(MeshManager.HAZARD, mesh.identityPayload(p), Hazard.TTL_MS, 6, body = note.take(200), lat = lat, lon = lon, extra = p.toString())
    }

    suspend fun vote(hazardId: String, up: Boolean) {
        val p = JSONObject().put("hid", hazardId).put("up", up)
        mesh.publish(MeshManager.HAZARD_VOTE, p, Hazard.TTL_MS, 6, refId = hazardId, extra = p.toString())
    }

    /** Anonymous: no name, no photo; only the coarse cell and the neighbour count. */
    suspend fun shareCrowd(lat: Double, lon: Double) {
        val gh = Geohash.encode(lat, lon)
        val p = JSONObject().put("gh", gh).put("nb", mesh.neighbourCount())
        mesh.publish(MeshManager.CROWD, p, Crowd.TTL_MS, 3, refId = gh, extra = p.toString())
    }

    suspend fun lostChild(name: String, caravan: String, desc: String, photoB64: String?, lat: Double?, lon: Double?) {
        val p = JSONObject().put("cn", name.take(60)).put("cv", caravan.take(60)).put("d", desc.take(300))
        photoB64?.takeIf { it.length <= 12_000 }?.let { p.put("ph", it) }
        if (lat != null && lon != null) p.put("lat", lat).put("lon", lon)
        mesh.publish(MeshManager.LOST_CHILD, mesh.identityPayload(p), LostChild.TTL_MS, 8, body = name.take(60), lat = lat, lon = lon, extra = p.toString())
    }

    suspend fun cancelLostChild(alertId: String) {
        val p = JSONObject().put("lid", alertId)
        mesh.publish(MeshManager.LOST_CHILD_CANCEL, p, LostChild.TTL_MS, 8, refId = alertId, extra = p.toString())
    }

    /** N5: border queue report (signed, 1 h, P3). Confirmed or denied with [vote] like a route hazard. */
    suspend fun reportBorderQueue(border: String, side: String, waitMin: Int, note: String, photoB64: String?) {
        val p = JSONObject().put("b", border).put("sd", side).put("w", waitMin.coerceIn(0, 24 * 60)).put("note", note.take(200))
        photoB64?.takeIf { it.length <= 12_000 }?.let { p.put("ph", it) }
        mesh.publish(MeshManager.BORDER_Q, mesh.identityPayload(p), ir.ashganharam.app.core.pilgrim.BorderQueue.TTL_MS, 6, body = note.take(200), extra = p.toString())
    }

    /** N6: «return companion» offer (signed, 6 h); contact only by private message. */
    suspend fun offerRide(from: String, to: String, vehicle: String, seats: Int, fare: Int, departAt: Long, note: String) {
        val p = JSONObject().put("fr", from.trim().take(60)).put("to", to.trim().take(60)).put("vh", vehicle).put("st", seats).put("fa", fare).put("dep", departAt).put("note", note.take(200))
        mesh.publish(MeshManager.RIDE, mesh.identityPayload(p), ir.ashganharam.app.core.pilgrim.RideBoard.TTL_MS, 6, body = (from + " → " + to).take(130), extra = p.toString())
    }

    /** N8/N13: a pilgrim-reported access point (wheelchair lending/repair, women-only mawkib or clinic, ramp). Signed, 24 h. */
    suspend fun reportAccess(type: String, note: String, lat: Double, lon: Double) {
        val p = JSONObject().put("ty", type).put("note", note.take(200)).put("lat", lat).put("lon", lon)
        mesh.publish(MeshManager.ACCESS, mesh.identityPayload(p), ir.ashganharam.app.core.care.AccessPoint.TTL_MS, 6, body = note.take(200), lat = lat, lon = lon, extra = p.toString())
    }

    /** N13: «help with a wheelchair» (P2, 2 h). Name and position go with it so a volunteer can find the person. */
    suspend fun requestAssist(kind: String, note: String, lat: Double?, lon: Double?) {
        val p = JSONObject().put("k", kind).put("note", note.take(200))
        if (lat != null && lon != null) p.put("lat", lat).put("lon", lon)
        mesh.publish(MeshManager.ASSIST, mesh.identityPayload(p), ir.ashganharam.app.core.care.Assist.TTL_MS, 6, body = note.take(200), lat = lat, lon = lon, extra = p.toString())
    }

    suspend fun assistAct(assistId: String, act: String) {
        val p = JSONObject().put("aid", assistId).put("act", act)
        mesh.publish(MeshManager.ASSIST_ACT, mesh.identityPayload(p), ir.ashganharam.app.core.care.Assist.TTL_MS, 6, refId = assistId, extra = p.toString())
    }

    companion object {
        fun accessLabel(t: String) = when (t) {
            "wc_lend" -> tr("امانت ویلچر/کالسکه", "أمانات الكراسي والعربات", "Wheelchair/stroller lending")
            "wc_repair" -> tr("تعمیر ویلچر", "تصليح الكراسي المتحركة", "Wheelchair repair")
            "women" -> tr("موکب یا درمانگاه ویژهٔ بانوان", "موكب أو مستوصف خاص بالنساء", "Women-only mawkib or clinic")
            else -> tr("مسیر قابل عبور با ویلچر", "ممر مناسب للكرسي", "Wheelchair-accessible way")
        }
        fun assistLabel(k: String) = when (k) {
            "push" -> tr("کمک برای هل دادن ویلچر", "مساعدة في دفع الكرسي", "Help pushing a wheelchair")
            "carry" -> tr("کمک برای جابه‌جایی/بلند کردن", "مساعدة في النقل أو الرفع", "Help moving / lifting")
            "repair" -> tr("ویلچر خراب شده", "تعطل الكرسي المتحرك", "Wheelchair broke down")
            else -> tr("همراهی تا مقصد", "مرافقة إلى الوجهة", "Escort to a place")
        }
        fun hazardLabel(t: String) = when (t) {
            "closed" -> tr("مسیر بسته", "طريق مغلق", "Road closed")
            "flood" -> tr("آب‌گرفتگی", "غمر بالمياه", "Flooding")
            "crowd" -> tr("ازدحام خطرناک", "ازدحام خطير", "Dangerous crowding")
            "fire" -> tr("آتش", "حريق", "Fire")
            else -> tr("خطر دیگر", "خطر آخر", "Other hazard")
        }
    }
}
