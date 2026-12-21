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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import ir.ashganharam.app.R
import ir.ashganharam.app.core.media.RecordGesture
import ir.ashganharam.app.ui.theme.LocalReduceMotion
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
        MediaKind.FILE -> FileContent(meta, store, ready)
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
        if (full == null) Icon3D(R.drawable.ic3d_hourglass, 34.dp)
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
    val reduce = LocalReduceMotion.current || LocalPerf.current.lite
    val bars = remember(meta.id) { Waveform.decode(meta.wave) }
    val target = if (mine && st.durationMs > 0) (st.positionMs / st.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val frac by animateFloatAsState(target, if (reduce || target == 0f) tween(0) else tween(140, easing = LinearEasing), label = "voiceProgress")
    val playing = mine && st.playing
    val btn by animateFloatAsState(if (playing) 1.06f else 1f, if (reduce) tween(0) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "playBtn")
    Row(Modifier.widthIn(min = 210.dp, max = 270.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).graphicsLayer { scaleX = btn; scaleY = btn }.clip(CircleShape)
            .background(if (ready) Ash.Elevated else Ash.Surface).border(1.dp, if (ready) Ash.Gold.copy(alpha = 0.6f) else Ash.Border, CircleShape)
            .then(if (ready) Modifier.pressable({ VoicePlayer.toggle(meta.id, store.file(meta)) }, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            Crossfade(if (!ready) 0 else if (playing) 2 else 1, animationSpec = tween(if (reduce) 0 else 160), label = "playIcon") { k ->
                Icon3D(when (k) { 0 -> R.drawable.ic3d_hourglass; 2 -> R.drawable.ic3d_pause_button; else -> R.drawable.ic3d_play_button }, if (k == 0) 24.dp else 28.dp)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(30.dp).then(if (mine) Modifier.pointerInput(meta.id) {
                detectTapGestures { o -> VoicePlayer.seek(meta.id, o.x / size.width) }
            } else Modifier)) {
                val n = bars.size; val w = size.width / n
                for (i in 0 until n) {
                    val h = (bars[i].coerceIn(0.08f, 1f)) * size.height
                    val played = mine && (i + 0.5f) / n <= frac
                    drawRoundRect(if (played) Ash.GoldLight else Ash.Muted.copy(alpha = 0.55f),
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

/** What the voice part of the composer is doing. */
private enum class RecPhase { IDLE, HOLD, LOCKED, DISCARD }

/**
 * Chat input: text, photo (camera or gallery) and voice, Telegram style: hold the mic → a big gold mic grows past the
 * bar with a ring that breathes with your voice, a red dot and a live timer; slide toward the hint to cancel (3D
 * wastebasket animation), slide up to the padlock to record hands-free, lift to send. 60 seconds at most. The mic
 * permission is asked with a Persian explanation first, with a way to the app's settings after "don't ask again".
 * The bar is laid out like the owner's reference (mic on the right, cancel by sliding left) in every language.
 */
@Composable
fun ChatComposer(
    placeholder: String,
    maxLen: Int,
    onSendText: (String) -> Unit,
    onSendMedia: (PreparedMedia, String) -> Unit,
    /** v1.20: private chats may also send a small file (document or music, ≤ 360 KB). */
    allowFiles: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val reduce = LocalReduceMotion.current || LocalPerf.current.lite
    val textDir = LocalLayoutDirection.current
    var text by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var needSettings by remember { mutableStateOf(false) }
    var rationale by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    var phase by remember { mutableStateOf(RecPhase.IDLE) }
    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }
    var cancelP by remember { mutableStateOf(0f) }
    var lockP by remember { mutableStateOf(0f) }
    val elapsed by recorder.elapsedMs.collectAsState()
    val level by recorder.level.collectAsState()
    val levels = remember { mutableStateListOf<Float>() }
    val shake = remember { Animatable(0f) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }
    LaunchedEffect(phase) {
        if (phase == RecPhase.HOLD) levels.clear()
        if (phase == RecPhase.HOLD || phase == RecPhase.LOCKED) recorder.level.collect { levels.add(it); if (levels.size > 60) levels.removeAt(0) }
    }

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
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = tr("آماده‌سازی فایل...", "تجهيز الملف...", "Preparing file...")
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ir.ashganharam.app.core.media.FilePrep.prepare(context, uri) }.getOrNull() }
            if (r == ir.ashganharam.app.core.media.FilePrep.TOO_BIG) { busy = null; notice = tr("فایل بزرگ‌تر از ۳۶۰ کیلوبایت است؛ شبکهٔ آفلاین فایل‌های کوچک را می‌برد.", "الملف أكبر من ٣٦٠ ك.ب؛ الشبكة دون إنترنت تنقل الملفات الصغيرة فقط.", "The file is larger than 360 KB; the offline network carries small files only.") }
            else deliver(r)
        }
    }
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
        if (ok) { needSettings = false; notice = tr("حالا دکمهٔ میکروفون را نگه دارید و صحبت کنید.", "الآن اضغط مطوّلًا على زر الميكروفون وتحدث.", "Now hold the microphone button and speak.") }
        else {
            needSettings = deniedForever(Manifest.permission.RECORD_AUDIO)
            notice = tr("برای پیام صوتی اجازهٔ میکروفون لازم است. صدا فقط برای اعضای همین گفت‌وگو فرستاده می‌شود.", "يلزم إذن الميكروفون للرسالة الصوتية. يُرسَل الصوت لأعضاء هذه المحادثة فقط.", "Microphone permission is needed for voice messages. Audio goes only to this conversation.")
        }
    }
    fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    fun resetDrag() { dragX = 0f; dragY = 0f; cancelP = 0f; lockP = 0f }
    fun discard() {
        recorder.cancel(); resetDrag()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        phase = RecPhase.DISCARD
        if (!reduce) scope.launch { for (x in listOf(16f, -13f, 9f, -5f, 0f)) shake.animateTo(x, tween(55)) }
    }
    fun finishRecording(send: Boolean) {
        if (phase != RecPhase.HOLD && phase != RecPhase.LOCKED) return
        if (!send) { discard(); return }
        phase = RecPhase.IDLE; resetDrag()
        val pm = recorder.stop()
        if (pm == null) { notice = tr("برای ضبط پیام صوتی، دکمهٔ میکروفون را نگه دارید.", "اضغط مطوّلًا على زر الميكروفون لتسجيل رسالة صوتية.", "Hold the microphone button to record a voice message."); return }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        deliver(pm)
    }
    recorder.onMaxReached = { scope.launch { finishRecording(true) } }

    if (rationale) AlertDialog(
        onDismissRequest = { rationale = false },
        icon = { Icon3D(R.drawable.ic3d_microphone, 48.dp) },
        title = { Text(tr("اجازهٔ میکروفون", "إذن الميكروفون", "Microphone permission")) },
        text = { Text(tr(
            "برای فرستادن پیام صوتی، عاشقان حرم به میکروفون نیاز دارد. صدا فقط وقتی دکمهٔ میکروفون را نگه داشته‌اید (یا قفل کرده‌اید) ضبط می‌شود، حداکثر ۶۰ ثانیه، و فقط برای همین گفت‌وگو فرستاده می‌شود؛ در پیام خصوصی و کاروان رمزنگاری‌شده است. هیچ صدایی به اینترنت فرستاده نمی‌شود.",
            "لإرسال رسالة صوتية يحتاج «عشّاق الحرم» إلى الميكروفون. يُسجَّل الصوت فقط أثناء ضغطك على الزر (أو بعد قفله)، ٦٠ ثانية كحد أقصى، ويُرسَل لهذه المحادثة فقط؛ وهو مشفّر في الرسائل الخاصة والقافلة. لا يُرسَل أي صوت إلى الإنترنت.",
            "To send voice messages the app needs the microphone. Audio is recorded only while you hold (or lock) the mic button, 60 seconds at most, and goes only to this conversation; private chats and caravans are encrypted. No audio is sent to the internet.")) },
        confirmButton = { TextButton({ rationale = false; micPerm.launch(Manifest.permission.RECORD_AUDIO) }) { Text(tr("اجازه می‌دهم", "أسمح", "Allow"), color = Ash.GoldLight) } },
        dismissButton = { TextButton({ rationale = false }) { Text(tr("الان نه", "ليس الآن", "Not now"), color = Ash.Muted) } },
        containerColor = Ash.Surface, titleContentColor = Ash.Cream, textContentColor = Ash.Cream,
    )

    Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()) {
        (busy ?: notice)?.let { msg ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(msg, color = Ash.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                if (needSettings && busy == null) Text(tr("تنظیمات", "الإعدادات", "Settings"), color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.pressable({ runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }).padding(6.dp))
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp)) {
                val active = phase == RecPhase.HOLD || phase == RecPhase.LOCKED
                Row(
                    Modifier.fillMaxWidth().padding(end = 54.dp).graphicsLayer { translationX = shake.value * density }
                        .heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(if (active) Ash.Elevated else Ash.Surface)
                        .border(1.dp, if (active) Ash.Red.copy(alpha = 0.45f) else Ash.Border, RoundedCornerShape(26.dp)).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Crossfade(phase, animationSpec = tween(if (reduce) 0 else 180), label = "composer") { ph ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                            when (ph) {
                                RecPhase.IDLE -> {
                                    Box {
                                        Box(Modifier.size(40.dp).clip(CircleShape).pressable({ menu = true }, CircleShape), contentAlignment = Alignment.Center) { Icon3D(R.drawable.ic3d_paperclip, 26.dp) }
                                        CompositionLocalProvider(LocalLayoutDirection provides textDir) {
                                            DropdownMenu(menu, { menu = false }) {
                                                DropdownMenuItem({ Text(tr("دوربین", "الكاميرا", "Camera")) }, {
                                                    menu = false; if (has(Manifest.permission.CAMERA)) openCamera() else camPerm.launch(Manifest.permission.CAMERA)
                                                }, leadingIcon = { Icon3D(R.drawable.ic3d_camera, 24.dp) })
                                                DropdownMenuItem({ Text(tr("گالری", "المعرض", "Gallery")) }, {
                                                    menu = false; runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                                }, leadingIcon = { Icon3D(R.drawable.ic3d_framed_picture, 24.dp) })
                                                if (allowFiles) DropdownMenuItem({ Text(tr("فایل یا موسیقی (تا ۳۶۰ ک.ب)", "ملف أو موسيقى (حتى ٣٦٠ ك.ب)", "File or music (up to 360 KB)")) }, {
                                                    menu = false; runCatching { filePicker.launch(arrayOf("*/*")) }
                                                }, leadingIcon = { Icon3D(R.drawable.ic3d_paperclip, 24.dp) })
                                            }
                                        }
                                    }
                                    CompositionLocalProvider(LocalLayoutDirection provides textDir) {
                                        Box(Modifier.weight(1f).padding(vertical = 12.dp, horizontal = 4.dp)) {
                                            if (text.isEmpty()) Text(placeholder, color = Ash.Muted, maxLines = 1)
                                            BasicTextField(text, { if (it.length <= maxLen) text = it }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                }
                                RecPhase.HOLD -> {
                                    Spacer(Modifier.width(6.dp)); RecDot(reduce); Spacer(Modifier.width(8.dp)); RecTimer(elapsed)
                                    Spacer(Modifier.width(10.dp))
                                    CancelHint(dragX, cancelP, elapsed, reduce, Modifier.weight(1f).padding(end = 30.dp))
                                }
                                RecPhase.LOCKED -> {
                                    Box(Modifier.size(40.dp).clip(CircleShape).pressable({ finishRecording(false) }, CircleShape), contentAlignment = Alignment.Center) { Icon3D(R.drawable.ic3d_wastebasket, 28.dp) }
                                    Spacer(Modifier.width(4.dp)); RecDot(reduce); Spacer(Modifier.width(8.dp)); RecTimer(elapsed)
                                    Spacer(Modifier.width(10.dp))
                                    if (RecordGesture.showCountdown(elapsed)) Text(Geo.faDigits("${RecordGesture.remainingSec(elapsed)}") + tr(" ثانیه مانده", " ثانية متبقية", " s left"), color = Ash.Red, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    else LiveWave(levels, Modifier.weight(1f).padding(end = 18.dp))
                                }
                                RecPhase.DISCARD -> {
                                    TrashAnimation(reduce) { if (phase == RecPhase.DISCARD) phase = RecPhase.IDLE }
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("لغو شد", "أُلغي", "Cancelled"), color = Ash.Muted, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                // Action slot on the right: send text, or the mic (hold) / send (locked). Its 48 dp touch target never moves.
                Box(Modifier.align(Alignment.CenterEnd).size(48.dp), contentAlignment = Alignment.Center) {
                    when {
                        phase == RecPhase.IDLE && text.isNotBlank() -> Box(Modifier.size(46.dp).clip(CircleShape).background(Ash.Gold).pressable({
                            val t = text.trim(); if (t.isNotEmpty()) { text = ""; notice = null; onSendText(t) }
                        }, CircleShape), contentAlignment = Alignment.Center) { SendGlyph() }
                        phase == RecPhase.LOCKED -> {
                            val pop = remember { Animatable(if (reduce) 1f else 0.6f) }
                            LaunchedEffect(Unit) { if (!reduce) pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) }
                            Box(Modifier.requiredSize(60.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape)
                                .background(Brush.radialGradient(listOf(Ash.GoldLight, Ash.Gold))).pressable({ finishRecording(true) }, CircleShape),
                                contentAlignment = Alignment.Center) { SendGlyph(26.dp) }
                        }
                        else -> Box(Modifier.size(48.dp).pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (phase != RecPhase.IDLE) return@awaitEachGesture
                                if (!has(Manifest.permission.RECORD_AUDIO)) {
                                    if (needSettings) micPerm.launch(Manifest.permission.RECORD_AUDIO) else rationale = true
                                    return@awaitEachGesture
                                }
                                VoicePlayer.stop()
                                if (!recorder.start()) { notice = tr("میکروفون در دسترس نیست.", "الميكروفون غير متاح.", "Microphone unavailable."); return@awaitEachGesture }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                notice = null; resetDrag(); phase = RecPhase.HOLD
                                val cancelPx = 120.dp.toPx(); val lockPx = 95.dp.toPx()
                                var decision = RecordGesture.Decision.NONE
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    ch.consume()
                                    val toward = (down.position.x - ch.position.x).coerceAtLeast(0f)
                                    val up = (down.position.y - ch.position.y).coerceAtLeast(0f)
                                    val ph = RecordGesture.evaluate(toward, up, cancelPx, lockPx)
                                    dragX = toward; dragY = up; cancelP = ph.cancel; lockP = ph.lock
                                    if (ph.decision != RecordGesture.Decision.NONE) { decision = ph.decision; break }
                                    if (phase != RecPhase.HOLD) break   // 60 s reached and already sent
                                }
                                when (decision) {
                                    RecordGesture.Decision.LOCK -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); resetDrag(); phase = RecPhase.LOCKED }
                                    RecordGesture.Decision.CANCEL -> if (phase == RecPhase.HOLD) discard()
                                    RecordGesture.Decision.NONE -> if (phase == RecPhase.HOLD) finishRecording(true)
                                }
                            }
                        }, contentAlignment = Alignment.Center) {
                            if (phase == RecPhase.HOLD) {
                                LockBubble(dragY, lockP, cancelP, reduce)
                                BigMicButton(level, dragX, dragY, cancelP, reduce)
                            } else Box(Modifier.size(46.dp).clip(CircleShape).background(Ash.Elevated).border(1.dp, Ash.Gold.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center) { Icon3D(R.drawable.ic3d_microphone, 30.dp) }
                        }
                    }
                }
            }
        }
    }
}

/** v1.20: a file in a private chat; music plays in place, anything else opens with the phone's own app. */
@Composable
private fun FileContent(meta: ir.ashganharam.app.core.media.MediaMeta, store: ir.ashganharam.app.mesh.MediaStore, ready: Boolean) {
    val context = LocalContext.current
    val music = ir.ashganharam.app.core.media.MediaFiles.isMusic(meta)
    val st by VoicePlayer.state.collectAsState()
    val playing = st.id == meta.id && st.playing
    Row(Modifier.widthIn(min = 200.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Bg.copy(alpha = 0.4f))
        .then(if (ready) Modifier.pressable({
            if (music) VoicePlayer.toggle(meta.id, store.file(meta))
            else runCatching {
                val uri = FileProvider.getUriForFile(context, context.packageName + ".files", store.file(meta))
                context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, meta.mime)
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { android.widget.Toast.makeText(context, tr("برنامه‌ای برای باز کردن این فایل نیست.", "لا يوجد تطبيق لفتح هذا الملف.", "No app can open this file."), android.widget.Toast.LENGTH_SHORT).show() }
        }, RoundedCornerShape(14.dp)) else Modifier).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon3D(if (music) (if (playing) R.drawable.ic3d_pause_button else R.drawable.ic3d_play_button) else R.drawable.ic3d_paperclip, 34.dp)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(meta.fileName ?: "file", color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            Text(Geo.faDigits(ir.ashganharam.app.core.contacts.Messaging.sizeLabel(meta.size)) + (if (music) tr(" • موسیقی", " • موسيقى", " • music") else ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
