package ir.ashganharam.app.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.call.CallFrame
import ir.ashganharam.app.core.call.CallMachine
import ir.ashganharam.app.core.call.CallRouter
import ir.ashganharam.app.core.call.ImaAdpcm
import ir.ashganharam.app.core.call.JitterBuffer
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.mesh.MeshIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v1.20 offline calls between phones (no internet). Signaling = end-to-end encrypted private messages over the
 * mesh; media = AES-GCM call frames sent straight on Nearby links (direct, or ≤ 3 relays for voice; video direct only).
 * See core/call/CallLogic for the codec, jitter buffer, state machine and router (all unit-tested).
 */
object CallManager {
    private const val TAG = "AshganCall"
    private const val RATE = 8000
    private const val PACKET_SAMPLES = 320          // 40 ms
    private const val CH_CALLS = "calls_v1"
    const val NOTIF_CALL = 5901

    data class Ui(
        val phase: CallMachine.Phase = CallMachine.Phase.IDLE, val peer: String? = null, val name: String = "", val video: Boolean = false,
        val muted: Boolean = false, val speaker: Boolean = false, val activeSince: Long = 0, val end: CallMachine.End = CallMachine.End.NONE,
        val direct: Boolean = false, val callId: String? = null, val frontCamera: Boolean = true, val cameraOn: Boolean = true,
    )

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui
    private val _remoteVideo = MutableStateFlow<Bitmap?>(null)
    val remoteVideo: StateFlow<Bitmap?> = _remoteVideo

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val machine = CallMachine()
    private val router by lazy { CallRouter(CallFrame.fp(MeshIdentity.fingerprint)) }
    private var app: AshganApplication? = null
    @Volatile private var key: ByteArray? = null
    private var audioJob: Job? = null
    private var playJob: Job? = null
    private var tickJob: Job? = null
    private var jitter = JitterBuffer()
    @Volatile private var seqA = 0
    @Volatile private var seqV = 0
    private var ringtone: android.media.Ringtone? = null
    private var tone: ToneGenerator? = null

    fun init(a: AshganApplication) {
        if (app != null) return
        app = a
        a.dm.callSignal = { peer, plain -> onSignal(peer, plain) }
        a.mesh.callFrames = { bytes, ep -> onFrame(bytes, ep) }
    }

    private fun nameOf(peer: String): String {
        val a = app ?: return ""
        return a.contacts.get(peer)?.nick?.takeIf { it.isNotBlank() } ?: a.dm.entry(peer)?.name?.takeIf { it.isNotBlank() }
            ?: (tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(peer).take(4))
    }

    private fun publish() {
        val s = machine.state
        val a = app
        _ui.value = _ui.value.copy(phase = s.phase, peer = s.peer, name = s.peer?.let { nameOf(it) } ?: "", video = s.video, end = s.end,
            activeSince = s.startedActiveMs, callId = s.callId, direct = s.peer?.let { a?.mesh?.isDirect(it) } == true)
    }

    // ------------------------------------------------------------------ user actions
    /** Returns false when the call cannot start (no key yet, blocked, already in a call). */
    fun dial(peer: String, video: Boolean): Boolean {
        val a = app ?: return false
        if (!a.dm.hasKey(peer) || peer in a.settings.blocked.value) { scope.launch { runCatching { a.dm.requestKey(peer) } }; return false }
        val cid = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        val k = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val out = machine.dial(peer, cid, video, System.currentTimeMillis())
        if (out.send != CallMachine.Send.OFFER) return false
        key = k
        _ui.value = Ui(speaker = video)
        publish()
        a.mesh.setSticky(peer, true)
        scope.launch { a.dm.sendCallSignal(peer, JSONObject().put("op", "offer").put("cid", cid).put("v", video).put("k", Base64.encodeToString(k, Base64.NO_WRAP))) }
        startRingback(); ensureTick()
        return true
    }

    fun accept() {
        val out = machine.accept(System.currentTimeMillis())
        if (out.send != CallMachine.Send.ANSWER) return
        stopRinging(); publish()
        send(out)
        startMedia()
    }

    fun decline() { val out = machine.decline(System.currentTimeMillis()); send(out); finish() }
    fun hangup() { val out = machine.hangup(System.currentTimeMillis()); send(out); finish() }
    fun toggleMute() { _ui.value = _ui.value.copy(muted = !_ui.value.muted) }
    fun toggleSpeaker() { val on = !_ui.value.speaker; _ui.value = _ui.value.copy(speaker = on); applySpeaker(on) }
    fun switchCamera() { _ui.value = _ui.value.copy(frontCamera = !_ui.value.frontCamera) }
    fun toggleCamera() { _ui.value = _ui.value.copy(cameraOn = !_ui.value.cameraOn) }
    /** The call screen closed after the end card. */
    fun clearEnded() { if (machine.state.phase == CallMachine.Phase.ENDED) { machine.reset(); _ui.value = Ui(); _remoteVideo.value = null } }

    private fun send(out: CallMachine.Out) {
        val a = app ?: return
        val to = out.to ?: return; val cid = out.callId ?: return
        val p = when (out.send) {
            CallMachine.Send.ANSWER -> JSONObject().put("op", "answer")
            CallMachine.Send.REJECT_BUSY -> JSONObject().put("op", "reject").put("busy", true)
            CallMachine.Send.REJECT_DECLINED -> JSONObject().put("op", "reject").put("busy", false)
            CallMachine.Send.HANGUP -> JSONObject().put("op", "end")
            else -> return
        }.put("cid", cid)
        scope.launch { runCatching { a.dm.sendCallSignal(to, p) } }
    }

    // ------------------------------------------------------------------ signaling in
    private fun onSignal(peer: String, p: JSONObject) {
        val now = System.currentTimeMillis()
        val cid = p.optString("cid").takeIf { it.matches(Regex("^[0-9a-f]{8,32}$")) } ?: return
        when (p.optString("op")) {
            "offer" -> {
                val k = runCatching { Base64.decode(p.getString("k"), Base64.NO_WRAP) }.getOrNull()?.takeIf { it.size == 32 } ?: return
                val before = machine.state.phase
                val out = machine.onOffer(peer, cid, p.optBoolean("v"), now)
                if (out.send == CallMachine.Send.REJECT_BUSY) { send(out); return }
                if (machine.state.callId == cid && before != machine.state.phase) {
                    key = k
                    if (machine.state.phase == CallMachine.Phase.INCOMING) { _ui.value = Ui(speaker = p.optBoolean("v")); publish(); ring(peer); ensureTick() }
                    else if (out.send == CallMachine.Send.ANSWER) { send(out); stopRinging(); publish(); startMedia() }   // glare
                }
            }
            "answer" -> { val out = machine.onAnswer(peer, cid, now); if (out.state.phase == CallMachine.Phase.CONNECTING) { stopRinging(); publish(); startMedia() } }
            "reject" -> { machine.onReject(peer, cid, p.optBoolean("busy"), now); if (machine.state.phase == CallMachine.Phase.ENDED) finish() }
            "end" -> { machine.onRemoteHangup(peer, cid, now); if (machine.state.phase == CallMachine.Phase.ENDED) finish() }
        }
    }

    private fun ensureTick() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive) {
                delay(1000)
                val out = machine.tick(System.currentTimeMillis())
                if (out.state.phase == CallMachine.Phase.ENDED) { send(out); finish(); break }
                publish()
                if (out.state.phase == CallMachine.Phase.IDLE) break
            }
        }
    }

    // ------------------------------------------------------------------ media
    private fun cipher(mode: Int, h: CallFrame.Header, aad: ByteArray): Cipher? {
        val k = key ?: return null
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(k, "AES"), GCMParameterSpec(128, CallFrame.nonce(h.src, h.type, h.seq)))
            updateAAD(aad)
        }
    }

    private fun buildFrame(type: Int, payload: ByteArray): ByteArray? {
        val s = machine.state
        val peer = s.peer ?: return null; val cid = s.callId ?: return null
        val seq = if (type == CallFrame.AUDIO) seqA++ else seqV++
        val ttl = if (type == CallFrame.VIDEO) 0 else CallFrame.MAX_TTL
        val h = CallFrame.Header(type, ttl, CallFrame.fp(MeshIdentity.fingerprintOf(peer)), CallFrame.fp(MeshIdentity.fingerprint), CallFrame.callNum(cid), seq)
        val head = CallFrame.header(h)
        val ct = runCatching { cipher(Cipher.ENCRYPT_MODE, h, CallFrame.aad(head))?.doFinal(payload) }.getOrNull() ?: return null
        return head + ct
    }

    private fun sendFrame(frame: ByteArray, videoOnlyDirect: Boolean) {
        val a = app ?: return
        val links = a.mesh.callLinks()
        val h = CallFrame.parse(frame) ?: return
        val targets = if (videoOnlyDirect) links.entries.filter { it.value == h.dst }.map { it.key } else router.firstHop(h.dst, links, System.currentTimeMillis())
        targets.forEach { a.mesh.sendCallFrame(it, frame) }
    }

    private fun onFrame(bytes: ByteArray, fromEp: String) {
        val a = app ?: return
        val h = CallFrame.parse(bytes) ?: return
        when (val d = router.onFrame(h, fromEp, a.mesh.callLinks(), System.currentTimeMillis())) {
            CallRouter.Decision.Drop -> {}
            is CallRouter.Decision.Forward -> { val f = CallFrame.withTtl(bytes, d.ttl); d.endpoints.forEach { a.mesh.sendCallFrame(it, f) } }
            CallRouter.Decision.Deliver -> deliver(h, bytes)
        }
    }

    private fun deliver(h: CallFrame.Header, bytes: ByteArray) {
        val s = machine.state
        val peer = s.peer ?: return; val cid = s.callId ?: return
        if (h.src != CallFrame.fp(MeshIdentity.fingerprintOf(peer)) || h.call != CallFrame.callNum(cid)) return
        val plain = runCatching { cipher(Cipher.DECRYPT_MODE, h, CallFrame.aad(bytes))?.doFinal(bytes, CallFrame.HEADER, bytes.size - CallFrame.HEADER) }.getOrNull() ?: return
        val before = s.phase
        machine.onMedia(cid, System.currentTimeMillis())
        if (before != CallMachine.Phase.ACTIVE && machine.state.phase == CallMachine.Phase.ACTIVE) publish()
        when (h.type) {
            CallFrame.AUDIO -> jitter.put(h.seq, plain)
            CallFrame.VIDEO -> if (plain.size > 1) {
                val rot = (plain[0].toInt() and 0xff) * 90
                val bmp = BitmapFactory.decodeByteArray(plain, 1, plain.size - 1) ?: return
                _remoteVideo.value = if (rot == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, android.graphics.Matrix().apply { postRotate(rot.toFloat()) }, true)
            }
        }
    }

    /** Called by the call screen's camera analyser (≈ 6 fps JPEG). Video goes only on a direct link. */
    fun sendVideo(jpeg: ByteArray, rotationDeg: Int) {
        val s = machine.state
        if (!s.video || s.phase != CallMachine.Phase.ACTIVE && s.phase != CallMachine.Phase.CONNECTING || !_ui.value.cameraOn) return
        if (jpeg.size > 30_000) return
        val f = buildFrame(CallFrame.VIDEO, byteArrayOf(((rotationDeg / 90) and 3).toByte()) + jpeg) ?: return
        sendFrame(f, videoOnlyDirect = true)
    }

    @SuppressLint("MissingPermission")
    private fun startMedia() {
        val a = app ?: return
        if (audioJob?.isActive == true) return
        jitter = JitterBuffer(); seqA = 0; seqV = 0
        // Without the microphone permission a typed foreground service cannot start (API 34+); the call screen asks first.
        if (ContextCompat.checkSelfPermission(a, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED)
            CallForegroundService.start(a, machine.state.video)
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { am.mode = AudioManager.MODE_IN_COMMUNICATION }
        applySpeaker(_ui.value.speaker)
        audioJob = scope.launch(Dispatchers.IO) {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = runCatching { AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, PACKET_SAMPLES * 8)) }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { android.util.Log.w(TAG, "no microphone"); return@launch }
            val aec = runCatching { if (android.media.audiofx.AcousticEchoCanceler.isAvailable()) android.media.audiofx.AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true } else null }.getOrNull()
            val ns = runCatching { if (android.media.audiofx.NoiseSuppressor.isAvailable()) android.media.audiofx.NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true } else null }.getOrNull()
            val buf = ShortArray(PACKET_SAMPLES)
            try {
                rec.startRecording()
                while (isActive) {
                    var n = 0
                    while (n < PACKET_SAMPLES && isActive) { val r = rec.read(buf, n, PACKET_SAMPLES - n); if (r <= 0) break; n += r }
                    if (n < PACKET_SAMPLES) continue
                    val pcm = if (_ui.value.muted) ShortArray(PACKET_SAMPLES) else buf
                    buildFrame(CallFrame.AUDIO, ImaAdpcm.encode(pcm))?.let { sendFrame(it, false) }
                }
            } finally { runCatching { rec.stop() }; rec.release(); aec?.release(); ns?.release() }
        }
        playJob = scope.launch(Dispatchers.IO) {
            val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            @Suppress("DEPRECATION")
            val track = runCatching { AudioTrack(AudioManager.STREAM_VOICE_CALL, RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, PACKET_SAMPLES * 8), AudioTrack.MODE_STREAM) }.getOrNull() ?: return@launch
            var last = ShortArray(PACKET_SAMPLES)
            try {
                track.play()
                var next = System.nanoTime()
                while (isActive) {
                    val d = jitter.take()
                    val pcm = if (d != null) ImaAdpcm.decode(d, PACKET_SAMPLES).also { last = it } else ShortArray(PACKET_SAMPLES) { (last[it] / 4).toShort() }.also { last = it }
                    track.write(pcm, 0, pcm.size)
                    next += 40_000_000L
                    val wait = (next - System.nanoTime()) / 1_000_000
                    if (wait > 0) delay(wait) else if (wait < -400) next = System.nanoTime()
                }
            } finally { runCatching { track.stop() }; track.release() }
        }
        ensureTick()
    }

    private fun applySpeaker(on: Boolean) {
        val am = app?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        @Suppress("DEPRECATION") runCatching { am.isSpeakerphoneOn = on }
    }

    private fun finish() {
        val a = app
        stopRinging()
        audioJob?.cancel(); playJob?.cancel(); audioJob = null; playJob = null
        key = null
        a?.let { ctx ->
            runCatching { (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).mode = AudioManager.MODE_NORMAL }
            applySpeaker(false)
            machine.state.peer?.let { ctx.mesh.setSticky(it, false) }
            CallForegroundService.stop(ctx)
            NotificationManagerCompat.from(ctx).cancel(NOTIF_CALL)
        }
        publish()
    }

    // ------------------------------------------------------------------ ringing
    private fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_CALLS) == null) nm.createNotificationChannel(NotificationChannel(CH_CALLS, tr("تماس‌ها", "المكالمات", "Calls"), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(true) })
    }

    private fun ring(peer: String) {
        val a = app ?: return
        runCatching { ringtone = RingtoneManager.getRingtone(a, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.also { it.play() } }
        ensureChannel(a)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(a, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val pi = PendingIntent.getActivity(a, NOTIF_CALL, Intent(a, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "call")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(a, CH_CALLS).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(nameOf(peer)).setContentText(if (machine.state.video) tr("تماس تصویری بدون اینترنت", "مكالمة فيديو دون إنترنت", "Offline video call") else tr("تماس صوتی بدون اینترنت", "مكالمة صوتية دون إنترنت", "Offline voice call"))
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_CALL).setOngoing(true)
            .setFullScreenIntent(pi, true).setContentIntent(pi).setVibrate(longArrayOf(0, 800, 600, 800, 600, 800)).build()
        runCatching { NotificationManagerCompat.from(a).notify(NOTIF_CALL, n) }
    }

    private fun startRingback() { runCatching { tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 60).also { it.startTone(ToneGenerator.TONE_SUP_RINGTONE) } } }

    private fun stopRinging() {
        runCatching { ringtone?.stop() }; ringtone = null
        runCatching { tone?.stopTone(); tone?.release() }; tone = null
        app?.let { NotificationManagerCompat.from(it).cancel(NOTIF_CALL) }
    }
}

/** Keeps the microphone (and camera for video) allowed while a call runs with the screen off or another app open. */
class CallForegroundService : Service() {
    companion object {
        private const val ID = 5902
        fun start(c: Context, video: Boolean) = runCatching {
            ContextCompat.startForegroundService(c, Intent(c, CallForegroundService::class.java).putExtra("video", video))
        }
        fun stop(c: Context) = runCatching { c.stopService(Intent(c, CallForegroundService::class.java)) }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val video = intent?.getBooleanExtra("video", false) == true
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel("call_ongoing") == null) nm.createNotificationChannel(NotificationChannel("call_ongoing", tr("تماس در جریان", "مكالمة جارية", "Ongoing call"), NotificationManager.IMPORTANCE_LOW))
        }
        val pi = PendingIntent.getActivity(this, ID, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, "call")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, "call_ongoing").setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(tr("تماس بدون اینترنت در جریان است", "مكالمة دون إنترنت جارية", "Offline call in progress")).setOngoing(true).setContentIntent(pi).build()
        var type = 0
        if (Build.VERSION.SDK_INT >= 30) {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (video && ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        runCatching { ServiceCompat.startForeground(this, ID, n, type) }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }
}
