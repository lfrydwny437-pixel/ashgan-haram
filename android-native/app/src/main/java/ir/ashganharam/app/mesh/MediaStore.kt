package ir.ashganharam.app.mesh

import android.content.Context
import android.util.Base64
import android.util.Log
import ir.ashganharam.app.core.media.MediaChunker
import ir.ashganharam.app.core.media.MediaCrypto
import ir.ashganharam.app.core.media.MediaKind
import ir.ashganharam.app.core.media.MediaMeta
import ir.ashganharam.app.core.media.MediaPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Media files of the chat (photos, voice) on this phone, and their transfer over the mesh as "media-chunk" envelopes.
 * See [ir.ashganharam.app.core.media] for the wire format and the limits.
 *
 * Files: files/media/<id>.<ext> (complete, verified) and files/media/parts/<id>/<i> (received chunks as they arrived,
 * still encrypted for caravans). Parts survive restarts, so a half-received photo resumes when more chunks arrive.
 */
class MediaStore(private val context: Context, private val mesh: MeshManager) {
    data class Progress(val have: Int, val total: Int, val ready: Boolean, val failed: Boolean)

    private data class Expect(val meta: MediaMeta, val gid: String?, val epoch: Int)

    private val root = File(context.filesDir, "media").apply { mkdirs() }
    private val partsRoot = File(root, "parts").apply { mkdirs() }
    private val expected = ConcurrentHashMap<String, Expect>()
    private val lock = Mutex()
    private val _progress = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val progress: StateFlow<Map<String, Progress>> = _progress

    /** Set by CaravanService: the group key for (caravan, epoch), or null when this phone is not a member. */
    var keyFor: (suspend (gid: String, epoch: Int) -> ByteArray?)? = null

    fun file(meta: MediaMeta): File = File(root, meta.id + ir.ashganharam.app.core.media.MediaFiles.extension(meta))
    fun isReady(meta: MediaMeta) = file(meta).let { it.exists() && it.length() == meta.size.toLong() }

    private fun partsDir(id: String) = File(partsRoot, id)
    private fun haveParts(id: String): Set<Int> = partsDir(id).list()?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()

    private fun publishProgress(meta: MediaMeta) {
        val p = if (isReady(meta)) Progress(meta.chunks, meta.chunks, true, false) else Progress(haveParts(meta.id).size, meta.chunks, false, false)
        _progress.update { it + (meta.id to p) }
    }

    /** Called for every chat/caravan message that carries media (also from the UI after a restart). */
    suspend fun expect(meta: MediaMeta, gid: String?, epoch: Int) {
        if (isReady(meta)) { publishProgress(meta); return }
        expected[meta.id] = Expect(meta, gid, epoch)
        tryAssemble(meta.id)
        publishProgress(meta)
    }

    /** A chunk arrived (already signature-checked by MeshManager). Saved even before its message is known. */
    suspend fun onChunk(p: JSONObject) {
        val id = p.optString("mid"); val i = p.optInt("i", -1); val n = p.optInt("n", -1)
        if (!Regex("^[0-9a-f]{32}$").matches(id) || n !in 1..MediaChunker.MAX_CHUNKS || i !in 0 until n) return
        val data = runCatching { Base64.decode(p.getString("d"), Base64.NO_WRAP) }.getOrNull() ?: return
        if (data.size > MediaChunker.CHUNK + 64) return
        val dir = partsDir(id)
        if (dir.list()?.size ?: 0 >= MediaChunker.MAX_CHUNKS) return
        val f = File(dir.apply { mkdirs() }, i.toString())
        if (!f.exists()) { val tmp = File(dir, "$i.tmp"); tmp.writeBytes(data); tmp.renameTo(f) }
        expected[id]?.let { publishProgress(it.meta) }
        tryAssemble(id)
    }

    private suspend fun tryAssemble(id: String) = lock.withLock {
        val e = expected[id] ?: return@withLock
        if (isReady(e.meta)) return@withLock
        val have = haveParts(id)
        if (MediaChunker.missing(have, e.meta.chunks).isNotEmpty()) return@withLock
        val key = if (e.gid != null) keyFor?.invoke(e.gid, e.epoch) ?: return@withLock else null
        val parts = HashMap<Int, ByteArray>()
        for (i in 0 until e.meta.chunks) {
            val raw = File(partsDir(id), i.toString()).readBytes()
            parts[i] = if (key != null) MediaCrypto.open(key, e.gid!!, e.epoch, id, i, raw) ?: run { markFailed(e.meta); return@withLock } else raw
        }
        val all = MediaChunker.join(parts, e.meta) ?: run { markFailed(e.meta); return@withLock }
        val out = file(e.meta); val tmp = File(root, out.name + ".tmp")
        tmp.writeBytes(all); tmp.renameTo(out)
        partsDir(id).deleteRecursively()
        expected.remove(id)
        publishProgress(e.meta)
        trimStorage()
    }

    private fun markFailed(meta: MediaMeta) {
        Log.w("AshganMedia", "media ${meta.id} failed verification")
        partsDir(meta.id).deleteRecursively()   // a corrupt or forged chunk: drop and wait for clean copies
        _progress.update { it + (meta.id to Progress(0, meta.chunks, false, true)) }
    }

    /** Stores my own file and queues it as chunks (store-and-forward like text). */
    suspend fun sendChunks(meta: MediaMeta, data: ByteArray, gid: String?, epoch: Int, key: ByteArray?, ttlMs: Long, maxHops: Int, recipients: List<String>) {
        file(meta).writeBytes(data)
        publishProgress(meta)
        MediaChunker.split(data).forEachIndexed { i, chunk ->
            val d = if (key != null && gid != null) MediaCrypto.seal(key, gid, epoch, meta.id, i, chunk) else chunk
            val p = JSONObject().put("mid", meta.id).put("i", i).put("n", meta.chunks).put("d", Base64.encodeToString(d, Base64.NO_WRAP))
            if (gid != null) p.put("gid", gid).put("ep", epoch)
            mesh.publish(MeshManager.MEDIA_CHUNK, p, ttlMs, maxHops, recipients = recipients, refId = meta.id)
        }
    }

    /** Nearby (public) chat: photo/voice message + its chunks, reaching phones at most 2 hops away. */
    suspend fun sendPublic(meta: MediaMeta, data: ByteArray, caption: String): Int {
        // "text" is what phones with an older version show; this version shows the caption ("cap") and the media.
        val old = (when (meta.kind) { MediaKind.PHOTO -> ir.ashganharam.app.core.i18n.tr("[عکس] ", "[صورة] ", "[photo] "); MediaKind.VOICE -> ir.ashganharam.app.core.i18n.tr("[صدا] ", "[صوت] ", "[voice] "); MediaKind.FILE -> ir.ashganharam.app.core.i18n.tr("[فایل] ", "[ملف] ", "[file] ") }) + ir.ashganharam.app.core.i18n.tr("(برای دیدن، برنامه را به‌روز کنید) ", "(حدّث التطبيق لعرضها) ", "(update the app to view) ") + caption
        val payload = mesh.identityPayload(JSONObject().put("text", old.take(560)).put("cap", caption.take(500)).put("m", meta.toJson()))
        val (_, n) = mesh.publish("chat", payload, MeshManager.CHAT_TTL_MS, MediaPolicy.PUBLIC_MEDIA_HOPS, body = caption.take(500),
            extra = JSONObject().put("m", meta.toJson()).toString())
        sendChunks(meta, data, null, 0, null, MeshManager.CHAT_TTL_MS, MediaPolicy.PUBLIC_MEDIA_HOPS, listOf(Envelope.PUBLIC_CHANNEL))
        return n
    }

    /** Drops partial downloads nobody completed within 26 h (the longest message lifetime is 24 h). */
    fun prune(now: Long) {
        partsRoot.listFiles()?.forEach { d -> if (now - d.lastModified() > 26L * 60 * 60 * 1000) d.deleteRecursively() }
    }

    /** Keeps at most ~120 MB of received media; oldest files go first (my own files included only past the cap). */
    private fun trimStorage() {
        val files = root.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) { if (total < 120L * 1024 * 1024) break; total -= f.length(); f.delete() }
    }

    companion object {
        fun placeholder(k: MediaKind) = when (k) { MediaKind.PHOTO -> "[photo]"; MediaKind.VOICE -> "[voice]"; MediaKind.FILE -> "[file]" }
    }
}
