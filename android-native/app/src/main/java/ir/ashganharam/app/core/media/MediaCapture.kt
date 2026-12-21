package ir.ashganharam.app.core.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import ir.ashganharam.app.core.ImageUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max

/** A prepared media file ready to send. */
class PreparedMedia(val meta: MediaMeta, val data: ByteArray)

/**
 * Photo preparation: decode at ≤ 1280 px (EXIF rotation applied), re-encode to WebP around 150 KB. Re-encoding from
 * pixels writes no EXIF at all, so camera model, time and GPS location never leave the phone. A ≤ 6 KB preview goes
 * inside the message so it shows before the full photo arrives.
 */
object PhotoPrep {
    fun prepare(c: Context, uri: Uri): PreparedMedia? {
        val bmp = ImageUtils.decodeUri(c, uri, MediaPolicy.PHOTO_MAX_PX) ?: return null
        return prepare(bmp)
    }

    fun prepare(src: Bitmap): PreparedMedia? {
        val scale = MediaPolicy.PHOTO_MAX_PX / max(src.width, src.height).toFloat()
        val b = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true) else src
        var data = ImageUtils.webpUnder(b, MediaPolicy.PHOTO_TARGET_BYTES, 78)
        if (data.size > MediaPolicy.MAX_PHOTO_BYTES) {
            // very detailed photo: one more step down in size
            val s2 = Bitmap.createScaledBitmap(b, (b.width * 0.75f).toInt(), (b.height * 0.75f).toInt(), true)
            data = ImageUtils.webpUnder(s2, MediaPolicy.PHOTO_TARGET_BYTES, 70)
            if (data.size > MediaPolicy.MAX_PHOTO_BYTES) return null
        }
        val ts = 160f / max(b.width, b.height)
        val thumbBmp = Bitmap.createScaledBitmap(b, (b.width * ts).toInt().coerceAtLeast(1), (b.height * ts).toInt().coerceAtLeast(1), true)
        val thumb = Base64.encodeToString(ImageUtils.webpUnder(thumbBmp, 5500, 55), Base64.NO_WRAP)
        val meta = MediaMeta(MediaChunker.newId(), MediaKind.PHOTO, "image/webp", data.size, MediaChunker.count(data.size),
            MediaChunker.sha256Hex(data), thumb.takeIf { it.length <= MediaPolicy.MAX_THUMB_B64 }, b.width, b.height)
        return PreparedMedia(meta, data)
    }
}

/**
 * Voice notes: AAC-LC, mono, 16 kHz, ~16 kb/s in an MP4 container (plays on every Android from 5.0; Opus/Ogg would be
 * a little smaller but Android 5–9 cannot record or play it), at most 60 seconds (older versions: 2 minutes). Amplitude is sampled for the waveform.
 */
class VoiceRecorder(private val c: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var job: Job? = null
    private val samples = ArrayList<Int>()
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level
    private val _elapsed = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsed
    var onMaxReached: (() -> Unit)? = null

    fun start(): Boolean {
        cancel()
        val f = File(File(c.cacheDir, "voice").apply { mkdirs() }, "rec-" + System.currentTimeMillis() + ".m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else @Suppress("DEPRECATION") MediaRecorder()
        return runCatching {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(MediaPolicy.VOICE_BITRATE)
            r.setMaxDuration(MediaPolicy.RECORD_MAX_MS)
            r.setOutputFile(f.absolutePath)
            r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onMaxReached?.invoke() }
            r.prepare(); r.start()
            rec = r; file = f; startedAt = System.currentTimeMillis(); samples.clear()
            job = CoroutineScope(Dispatchers.Default).launch {
                while (isActive) {
                    val a = runCatching { rec?.maxAmplitude ?: 0 }.getOrDefault(0)
                    samples.add(a); _level.value = RecordGesture.level(a)
                    _elapsed.value = System.currentTimeMillis() - startedAt
                    delay(100)
                }
            }
            true
        }.getOrElse { runCatching { r.release() }; f.delete(); false }
    }

    /** Stops and returns the voice note, or null when it is too short (< 0.7 s) or failed. */
    fun stop(): PreparedMedia? {
        val r = rec ?: return null
        job?.cancel()
        val dur = (System.currentTimeMillis() - startedAt).toInt().coerceAtMost(MediaPolicy.RECORD_MAX_MS)
        val ok = runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        rec = null
        val f = file ?: return null
        file = null
        if (!ok || dur < 700) { f.delete(); return null }
        val data = f.readBytes(); f.delete()
        if (data.isEmpty() || data.size > MediaPolicy.MAX_VOICE_BYTES) return null
        val meta = MediaMeta(MediaChunker.newId(), MediaKind.VOICE, "audio/mp4", data.size, MediaChunker.count(data.size),
            MediaChunker.sha256Hex(data), durationMs = dur, wave = Waveform.encode(samples))
        return PreparedMedia(meta, data)
    }

    fun cancel() {
        job?.cancel()
        rec?.let { runCatching { it.stop() }; runCatching { it.release() } }
        rec = null; file?.delete(); file = null; _level.value = 0f; _elapsed.value = 0
    }

    val recording get() = rec != null
}

/** 48 bars (0..255) from raw MediaRecorder amplitudes, normalised to the loudest sample. */
object Waveform {
    const val BARS = 48
    fun bars(samples: List<Int>): ByteArray {
        if (samples.isEmpty()) return ByteArray(BARS)
        val peak = max(1, samples.max())
        return ByteArray(BARS) { i ->
            val from = i * samples.size / BARS; val to = max(from + 1, (i + 1) * samples.size / BARS).coerceAtMost(samples.size)
            val v = samples.subList(from.coerceAtMost(samples.size - 1), to).max()
            (v * 255 / peak).coerceIn(8, 255).toByte()
        }
    }
    fun encode(samples: List<Int>): String = Base64.encodeToString(bars(samples), Base64.NO_WRAP)
    fun decode(s: String?): FloatArray = runCatching {
        Base64.decode(s, Base64.NO_WRAP).map { (it.toInt() and 0xff) / 255f }.toFloatArray()
    }.getOrDefault(FloatArray(BARS) { 0.15f })
}

/** One voice note plays at a time; speed 1× / 1.5× / 2× on Android 6+. */
object VoicePlayer {
    data class State(val id: String? = null, val playing: Boolean = false, val positionMs: Int = 0, val durationMs: Int = 0, val speed: Float = 1f)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var mp: MediaPlayer? = null
    private var ticker: Job? = null
    val speedSupported get() = Build.VERSION.SDK_INT >= 23

    fun toggle(id: String, file: File) {
        val s = _state.value
        if (s.id == id && mp != null) {
            if (s.playing) { runCatching { mp?.pause() }; _state.value = s.copy(playing = false) }
            else { runCatching { mp?.start() }; applySpeed(s.speed); _state.value = s.copy(playing = true); tick() }
            return
        }
        stop()
        val p = MediaPlayer()
        runCatching {
            p.setDataSource(file.absolutePath); p.prepare()
            p.setOnCompletionListener { _state.value = _state.value.copy(playing = false, positionMs = 0); ticker?.cancel() }
            mp = p; p.start()
            _state.value = State(id, true, 0, p.duration, s.speed)
            applySpeed(s.speed); tick()
        }.onFailure { runCatching { p.release() } }
    }

    /** Jumps the note that is playing (or paused) to [fraction] 0..1 of its length. */
    fun seek(id: String, fraction: Float) {
        val s = _state.value
        if (s.id != id || mp == null || s.durationMs <= 0) return
        val pos = (fraction.coerceIn(0f, 1f) * s.durationMs).toInt()
        runCatching { mp?.seekTo(pos) }
        _state.value = s.copy(positionMs = pos)
    }

    fun cycleSpeed() {
        val next = when (_state.value.speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
        _state.value = _state.value.copy(speed = next)
        if (_state.value.playing) applySpeed(next)
    }

    private fun applySpeed(sp: Float) {
        if (Build.VERSION.SDK_INT >= 23) runCatching { mp?.let { it.playbackParams = it.playbackParams.setSpeed(sp) } }
    }

    private fun tick() {
        ticker?.cancel()
        ticker = CoroutineScope(Dispatchers.Main).launch {
            while (isActive && _state.value.playing) { _state.value = _state.value.copy(positionMs = runCatching { mp?.currentPosition ?: 0 }.getOrDefault(0)); delay(120) }
        }
    }

    fun stop() {
        ticker?.cancel(); runCatching { mp?.stop() }; runCatching { mp?.release() }; mp = null
        _state.value = State(speed = _state.value.speed)
    }
}

/** v1.20: a small file from the system picker (≤ [MediaPolicy.MAX_FILE_BYTES]); name and mime cleaned. */
object FilePrep {
    val TOO_BIG = PreparedMedia(MediaMeta("0".repeat(32), MediaKind.FILE, "application/octet-stream", 1, 1, "0".repeat(64), fileName = "x"), ByteArray(0))
    fun prepare(c: Context, uri: Uri): PreparedMedia? {
        val cr = c.contentResolver
        var name = "file"; var size = -1L
        cr.query(uri, null, null, null, null)?.use { cur ->
            if (cur.moveToFirst()) {
                cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = cur.getString(it) ?: name }
                cur.getColumnIndex(android.provider.OpenableColumns.SIZE).takeIf { it >= 0 }?.let { if (!cur.isNull(it)) size = cur.getLong(it) }
            }
        }
        if (size > MediaPolicy.MAX_FILE_BYTES) return TOO_BIG
        val data = cr.openInputStream(uri)?.use { s -> val buf = java.io.ByteArrayOutputStream(); val b = ByteArray(16 * 1024)
            while (true) { val n = s.read(b); if (n < 0) break; buf.write(b, 0, n); if (buf.size() > MediaPolicy.MAX_FILE_BYTES) return TOO_BIG }
            buf.toByteArray() } ?: return null
        if (data.isEmpty()) return null
        val mime = (cr.getType(uri) ?: "application/octet-stream").lowercase().takeIf { MediaFiles.validMime(it) } ?: "application/octet-stream"
        val clean = MediaFiles.cleanName(name).ifEmpty { "file" }
        val meta = MediaMeta(MediaChunker.newId(), MediaKind.FILE, mime, data.size, MediaChunker.count(data.size), MediaChunker.sha256Hex(data), fileName = clean)
        return PreparedMedia(meta, data)
    }
}
