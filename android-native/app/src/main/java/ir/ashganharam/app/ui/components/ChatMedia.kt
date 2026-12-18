package ir.ashganharam.app.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.ImageUtils
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.media.MediaKind
import ir.ashganharam.app.core.media.MediaMeta
import ir.ashganharam.app.core.media.MediaPolicy
import ir.ashganharam.app.core.media.PhotoPrep
import ir.ashganharam.app.core.media.PreparedMedia
import ir.ashganharam.app.core.media.VoicePlayer
import ir.ashganharam.app.core.media.VoiceRecorder
import ir.ashganharam.app.core.media.Waveform
import ir.ashganharam.app.mesh.MediaStore
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** Parses the media JSON a chat row carries (with the caravan epoch/group the UI needs to resume a download). */
data class MediaRef(val meta: MediaMeta, val gid: String?, val epoch: Int)

fun mediaRefOf(json: String?): MediaRef? = runCatching {
    if (json.isNullOrBlank()) return null
    val o = org.json.JSONObject(json)
    val m = o.optJSONObject("m") ?: o
    MediaMeta.parse(m)?.let { MediaRef(it, o.optString("_g").takeIf { g -> g.isNotEmpty() }, o.optInt("_ep", 0)) }
}.getOrNull()

private fun mmss(ms: Int): String { val s = ms / 1000; return Geo.faDigits(String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)) }

/** Photo or voice inside a chat bubble: preview first, then the full file once all its pieces arrived. */
@Composable
fun MediaContent(ref: MediaRef, store: MediaStore, isMine: Boolean, sentHanded: Int? = null) {
    val meta = ref.meta
    LaunchedEffect(meta.id) { withContext(Dispatchers.IO) { runCatching { store.expect(meta, ref.gid, ref.epoch) } } }
    val progress by store.progress.collectAsState()
    val p = progress[meta.id]
    val ready = p?.ready == true || store.isReady(meta)
    when (meta.kind) {
        MediaKind.PHOTO -> PhotoContent(meta, store, ready)
        MediaKind.VOICE -> VoiceContent(meta, store, ready)
    }
    val status = when {
        isMine && sentHanded != null -> if (sentHanded > 0) tr("فایل کامل به شبکه رسید", "وصل الملف كاملًا إلى الشبكة", "File fully handed to the network")
            else tr("ارسال قطعه‌های فایل در صف...", "أجزاء الملف في الطابور...", "File pieces queued...")
        isMine -> null
        p?.failed == true -> tr("فایل خراب رسید؛ منتظر نسخهٔ سالم...", "وصل الملف تالفًا؛ بانتظار نسخة سليمة...", "File arrived corrupt; waiting for a clean copy...")
        ready -> null
        else -> tr("در حال دریافت ", "جارٍ الاستلام ", "Receiving ") + Geo.faDigits("${p?.have ?: 0}/${meta.chunks}") +
            " • " + Geo.faDigits("${(meta.size + 1023) / 1024}") + tr(" ک.ب", " ك.ب", " KB")
    }
    status?.let { Text(it, color = if (p?.failed == true) Ash.Red else Ash.Muted, style = MaterialTheme.typography.labelSmall) }
}

@Composable
private fun PhotoContent(meta: MediaMeta, store: MediaStore, ready: Boolean) {
    val maxPx = LocalPerf.current.photoMaxPx
    val thumb = remember(meta.id) { ImageUtils.fromB64(meta.thumbB64) }
    val full by produceState<ImageBitmap?>(null, meta.id, ready) {
        if (ready) value = withContext(Dispatchers.IO) {
            runCatching {
                val f = store.file(meta)
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, o)
                var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxPx) s *= 2
                BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
            }.getOrNull()
        }
    }
    var open by remember { mutableStateOf(false) }
    val ratio = if (meta.width > 0 && meta.height > 0) (meta.width / meta.height.toFloat()).coerceIn(0.5f, 2f) else 1.33f
    val img = full ?: thumb
    Box(Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(14.dp)).background(Ash.Bg)
        .then(if (full != null) Modifier.pressable({ open = true }, RoundedCornerShape(14.dp)) else Modifier), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (full == null) 0.75f else 1f)
        if (full == null) Text("⏳", color = Ash.Cream)
    }
    if (open && full != null) Dialog({ open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).pressable({ open = false }), contentAlignment = Alignment.Center) {
            Image(full!!, tr("عکس", "صورة", "Photo"), Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
private fun VoiceContent(meta: MediaMeta, store: MediaStore, ready: Boolean) {
    val st by VoicePlayer.state.collectAsState()
    val mine = st.id == meta.id
    val bars = remember(meta.id) { Waveform.decode(meta.wave) }
    val frac = if (mine && st.durationMs > 0) st.positionMs / st.durationMs.toFloat() else 0f
    Row(Modifier.widthIn(min = 200.dp, max = 260.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (ready) Ash.Gold else Ash.Elevated)
            .then(if (ready) Modifier.pressable({ VoicePlayer.toggle(meta.id, store.file(meta)) }, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            Text(if (mine && st.playing) "❚❚" else "▶", color = if (ready) Ash.Bg else Ash.Muted)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                val n = bars.size; val w = size.width / n
                for (i in 0 until n) {
                    val h = (bars[i].coerceIn(0.08f, 1f)) * size.height
                    drawRoundRect(if (i / n.toFloat() <= frac && mine) Ash.GoldLight else Ash.Muted.copy(alpha = 0.6f),
                        Offset(i * w + w * 0.2f, (size.height - h) / 2), Size(w * 0.6f, h), CornerRadius(w * 0.3f))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(mmss(if (mine && st.positionMs > 0) st.positionMs else meta.durationMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                if (VoicePlayer.speedSupported) Text(Geo.faDigits(if (st.speed == 1f) "1×" else if (st.speed == 1.5f) "1.5×" else "2×"),
                    color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Ash.Elevated).pressable({ VoicePlayer.cycleSpeed() }).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

/**
 * Chat input: text, photo (camera or gallery) and voice (hold the mic to record; slide up to lock hands-free; slide
 * sideways to cancel; max 2 minutes). Permissions are asked when first needed, with a way to the app's settings after
 * "don't ask again".
 */
@Composable
fun ChatComposer(
    placeholder: String,
    maxLen: Int,
    onSendText: (String) -> Unit,
    onSendMedia: (PreparedMedia, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var needSettings by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    var recording by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    val elapsed by recorder.elapsedMs.collectAsState()
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    fun deliver(pm: PreparedMedia?) {
        busy = null
        if (pm == null) { notice = tr("فایل آماده نشد (خیلی بزرگ یا خراب).", "تعذّر تجهيز الملف (كبير جدًا أو تالف).", "Could not prepare the file (too large or damaged)."); return }
        val cap = text.trim(); text = ""
        onSendMedia(pm, cap)
    }
    fun preparePhoto(uri: Uri, deleteAfter: File? = null) {
        busy = tr("آماده‌سازی عکس (فشرده‌سازی، حذف موقعیت)...", "تجهيز الصورة (ضغط وحذف الموقع)...", "Preparing photo (compressing, removing location)...")
        scope.launch {
            val pm = withContext(Dispatchers.Default) { runCatching { PhotoPrep.prepare(context, uri) }.getOrNull() }
            deleteAfter?.delete()
            deliver(pm)
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) preparePhoto(uri) }
    var camFile by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camFile ?: return@rememberLauncherForActivityResult
        if (ok && f.length() > 0) preparePhoto(Uri.fromFile(f), f) else f.delete()
    }
    fun openCamera() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "cap-" + System.currentTimeMillis() + ".jpg"); camFile = f
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        runCatching { camera.launch(uri) }.onFailure { notice = tr("دوربین باز نشد.", "تعذّر فتح الكاميرا.", "Could not open the camera.") }
    }
    val activity = remember(context) { var c: android.content.Context? = context; while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext; c as? android.app.Activity }
    fun deniedForever(p: String) = activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, p)
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openCamera() else {
            needSettings = deniedForever(Manifest.permission.CAMERA)
            notice = tr("برای عکس گرفتن اجازهٔ دوربین لازم است؛ می‌توانید از گالری انتخاب کنید.", "يلزم إذن الكاميرا للتصوير؛ يمكنك الاختيار من المعرض.", "Camera permission is needed to take a photo; you can pick from the gallery instead.")
        }
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) notice = tr("حالا دکمهٔ میکروفون را نگه دارید و صحبت کنید.", "الآن اضغط مطوّلًا على زر الميكروفون وتحدث.", "Now hold the microphone button and speak.")
        else {
            needSettings = deniedForever(Manifest.permission.RECORD_AUDIO)
            notice = tr("برای پیام صوتی اجازهٔ میکروفون لازم است. صدا فقط برای اعضای همین گفت‌وگو فرستاده می‌شود.", "يلزم إذن الميكروفون للرسالة الصوتية. يُرسَل الصوت لأعضاء هذه المحادثة فقط.", "Microphone permission is needed for voice messages. Audio goes only to this conversation.")
        }
    }
    fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    fun finishRecording(send: Boolean) {
        recording = false; locked = false
        if (!send) { recorder.cancel(); return }
        deliver(recorder.stop() ?: run { notice = tr("پیام صوتی خیلی کوتاه بود.", "الرسالة الصوتية قصيرة جدًا.", "The voice message was too short."); return })
    }
    recorder.onMaxReached = { scope.launch { finishRecording(true) } }

    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()) {
        (busy ?: notice)?.let { msg ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(msg, color = Ash.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                if (needSettings && busy == null) Text(tr("تنظیمات", "الإعدادات", "Settings"), color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.pressable({ runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }).padding(6.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(if (recording) Ash.Elevated else Ash.Surface)
                .border(1.dp, if (recording) Ash.Red.copy(alpha = 0.6f) else Ash.Border, RoundedCornerShape(24.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (recording) {
                Text("● " + mmss(elapsed.toInt()) + " / " + mmss(MediaPolicy.MAX_VOICE_MS), color = Ash.Red, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(8.dp))
                Text(if (locked) tr("ضبط بدون دست", "تسجيل دون يد", "Hands-free") else tr("↑ قفل • ↔ لغو", "↑ قفل • ↔ إلغاء", "↑ lock • ↔ cancel"),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                if (locked) {
                    Text("✕", color = Ash.Muted, modifier = Modifier.size(40.dp).clip(CircleShape).pressable({ finishRecording(false) }, CircleShape).padding(10.dp))
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Ash.Gold).pressable({ finishRecording(true) }, CircleShape), contentAlignment = Alignment.Center) { Text("➤", color = Ash.Bg) }
                }
            } else {
                Box {
                    Box(Modifier.size(40.dp).clip(CircleShape).pressable({ menu = true }, CircleShape), contentAlignment = Alignment.Center) { Text("📎", color = Ash.Cream) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(tr("📷  دوربین", "📷  الكاميرا", "📷  Camera")) }, {
                            menu = false; if (has(Manifest.permission.CAMERA)) openCamera() else camPerm.launch(Manifest.permission.CAMERA)
                        })
                        DropdownMenuItem({ Text(tr("🖼  گالری", "🖼  المعرض", "🖼  Gallery")) }, {
                            menu = false; runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        })
                    }
                }
                Box(Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 4.dp)) {
                    if (text.isEmpty()) Text(placeholder, color = Ash.Muted)
                    BasicTextField(text, { if (it.length <= maxLen) text = it }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.width(6.dp))
            if (!recording && text.isNotBlank()) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Ash.Gold).pressable({
                    val t = text.trim(); if (t.isNotEmpty()) { text = ""; notice = null; onSendText(t) }
                }, CircleShape), contentAlignment = Alignment.Center) { Text("➤", color = Ash.Bg) }
            } else if (!locked) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (recording) Ash.Red else Ash.Elevated)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (!has(Manifest.permission.RECORD_AUDIO)) { micPerm.launch(Manifest.permission.RECORD_AUDIO); return@awaitEachGesture }
                            VoicePlayer.stop()
                            if (!recorder.start()) { notice = tr("میکروفون در دسترس نیست.", "الميكروفون غير متاح.", "Microphone unavailable."); return@awaitEachGesture }
                            recording = true; notice = null
                            var cancelled = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                val dy = ch.position.y - down.position.y; val dx = ch.position.x - down.position.x
                                if (dy < -120f) { locked = true; break }
                                if (abs(dx) > 160f) { cancelled = true; break }
                                if (!ch.pressed) break
                            }
                            if (!locked) finishRecording(!cancelled)
                        }
                    }, contentAlignment = Alignment.Center) { Text("🎤") }
            }
        }
    }
}
