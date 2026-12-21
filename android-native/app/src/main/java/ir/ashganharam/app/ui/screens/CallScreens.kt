package ir.ashganharam.app.ui.screens

import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.call.CallMachine
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.service.CallManager
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.ui.components.ConnectionChip
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.loopsOn
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import java.io.ByteArrayOutputStream

/** v1.20 full-screen call UI: rings, answer/decline, mute, speaker, camera switch, end; video only on a direct link. */
@Composable
fun CallScreen(app: AshganApplication, onBack: () -> Unit) {
    val ui by CallManager.ui.collectAsState()
    val remote by CallManager.remoteVideo.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(500) } }
    LaunchedEffect(ui.phase) {
        if (ui.phase == CallMachine.Phase.IDLE) onBack()
        if (ui.phase == CallMachine.Phase.ENDED) { kotlinx.coroutines.delay(2200); CallManager.clearEnded(); onBack() }
    }
    val context = LocalContext.current
    var permNote by remember { mutableStateOf<String?>(null) }
    fun micGranted() = ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    // The callee may never have granted the microphone (or camera): ask on «Answer», answer only with the microphone.
    val answerPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (micGranted()) { permNote = null; CallManager.accept() }
        else permNote = tr("برای پاسخ، اجازهٔ میکروفون لازم است.", "يلزم إذن الميكروفون للرد.", "Answering needs the microphone permission.")
    }
    fun answer() {
        val need = buildList { add(android.Manifest.permission.RECORD_AUDIO); if (ui.video) add(android.Manifest.permission.CAMERA) }
            .filter { ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) CallManager.accept() else runCatching { answerPerm.launch(need.toTypedArray()) }
    }
    val showVideo = ui.video && ui.direct && (ui.phase == CallMachine.Phase.ACTIVE || ui.phase == CallMachine.Phase.CONNECTING)
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF2A1E08), Ash.Bg), radius = 1400f))) {
        val r = remote
        if (showVideo && r != null) Image(r.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (showVideo && ui.cameraOn) LocalCameraPreview(ui.frontCamera, Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(16.dp).size(110.dp, 150.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Ash.Gold, RoundedCornerShape(18.dp)))
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(if (showVideo && r != null) 12.dp else 60.dp))
            if (!(showVideo && r != null)) CallAvatar(app, ui, 132.dp)
            Spacer(Modifier.height(18.dp))
            Text(ui.name, color = Ash.Cream, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(statusText(ui, now), color = if (ui.phase == CallMachine.Phase.ENDED) Ash.Red else Ash.GoldLight, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (ui.phase != CallMachine.Phase.ENDED) ConnectionChip(
                if (ui.direct) ir.ashganharam.app.core.mesh2.LinkStatus.Kind.CONNECTED else ir.ashganharam.app.core.mesh2.LinkStatus.Kind.CONNECTING,
                if (ui.direct) tr("اتصال مستقیم", "اتصال مباشر", "Direct link") else tr("از طریق گوشی‌های واسطه", "عبر هواتف وسيطة", "Through relaying phones"))
            if (ui.video && !ui.direct && ui.phase != CallMachine.Phase.ENDED) Text(tr("برای تصویر باید مستقیم وصل باشید (نزدیک‌تر شوید)؛ فعلاً فقط صدا.", "للفيديو يلزم اتصال مباشر (اقتربا)؛ الآن صوت فقط.", "Video needs a direct link (move closer); voice only for now."),
                color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f))
            when (ui.phase) {
                CallMachine.Phase.INCOMING -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    permNote?.let { Text(it, color = Ash.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 12.dp)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        CallButton(R.drawable.ic3d_cross_mark, tr("رد", "رفض", "Decline"), Ash.Red) { CallManager.decline() }
                        CallButton(R.drawable.ic3d_telephone_receiver, tr("پاسخ", "رد", "Answer"), Ash.Green, pulse = true) { answer() }
                    }
                }
                CallMachine.Phase.ENDED, CallMachine.Phase.IDLE -> {}
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        CallButton(R.drawable.ic3d_microphone, if (ui.muted) tr("صدا بسته", "مكتوم", "Muted") else tr("بی‌صدا", "كتم", "Mute"), if (ui.muted) Ash.Gold else Ash.Elevated) { CallManager.toggleMute() }
                        CallButton(R.drawable.ic3d_speaker_high_volume, tr("بلندگو", "مكبّر", "Speaker"), if (ui.speaker) Ash.Gold else Ash.Elevated) { CallManager.toggleSpeaker() }
                        if (ui.video) {
                            CallButton(R.drawable.ic3d_counterclockwise_arrows_button, tr("چرخش", "تبديل", "Flip"), Ash.Elevated) { CallManager.switchCamera() }
                            CallButton(R.drawable.ic3d_camera, if (ui.cameraOn) tr("دوربین", "الكاميرا", "Camera") else tr("دوربین خاموش", "مطفأة", "Camera off"), if (ui.cameraOn) Ash.Elevated else Ash.Gold) { CallManager.toggleCamera() }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    CallButton(R.drawable.ic3d_telephone_receiver, tr("پایان", "إنهاء", "End"), Ash.Red, big = true) { CallManager.hangup() }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun statusText(ui: CallManager.Ui, now: Long): String = when (ui.phase) {
    CallMachine.Phase.OUTGOING -> tr("در حال زنگ خوردن…", "يرنّ…", "Ringing…")
    CallMachine.Phase.INCOMING -> if (ui.video) tr("تماس تصویری ورودی", "مكالمة فيديو واردة", "Incoming video call") else tr("تماس صوتی ورودی", "مكالمة صوتية واردة", "Incoming voice call")
    CallMachine.Phase.CONNECTING -> tr("در حال وصل شدن…", "جارٍ الاتصال…", "Connecting…")
    CallMachine.Phase.ACTIVE -> { val s = ((now - ui.activeSince) / 1000).coerceAtLeast(0); Geo.faDigits(String.format(java.util.Locale.US, "%02d:%02d", s / 60, s % 60)) }
    CallMachine.Phase.ENDED -> when (ui.end) {
        CallMachine.End.BUSY -> tr("مشغول است", "مشغول", "Busy")
        CallMachine.End.DECLINED -> tr("تماس رد شد", "رُفضت المكالمة", "Call declined")
        CallMachine.End.NO_ANSWER -> tr("پاسخ نداد", "لا رد", "No answer")
        CallMachine.End.LOST -> tr("ارتباط قطع شد (خیلی دور شدید)", "انقطع الاتصال (ابتعدتما)", "Connection lost (too far apart)")
        CallMachine.End.MISSED -> tr("تماس از دست رفته", "مكالمة فائتة", "Missed call")
        CallMachine.End.FAILED -> tr("وصل نشد؛ نزدیک‌تر شوید یا دوباره بزنید", "تعذّر الاتصال؛ اقتربا وأعيدا المحاولة", "Couldn't connect; move closer and try again")
        else -> tr("تماس تمام شد", "انتهت المكالمة", "Call ended")
    }
    CallMachine.Phase.IDLE -> ""
}

@Composable
private fun CallAvatar(app: AshganApplication, ui: CallManager.Ui, size: Dp) {
    val ringing = ui.phase == CallMachine.Phase.OUTGOING || ui.phase == CallMachine.Phase.INCOMING || ui.phase == CallMachine.Phase.CONNECTING
    val loops = loopsOn() && ringing
    val t = rememberInfiniteTransition(label = "call")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "callP")
    val breathe by t.animateFloat(0.97f, 1.03f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "callB")
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 2)) {
            if (loops) for (k in 0..2) {
                val q = (p + k / 3f) % 1f
                drawCircle(Ash.Gold.copy(alpha = 0.5f * (1f - q)), size.toPx() / 2 + q * size.toPx() / 2, center, style = Stroke(2.dp.toPx()))
            } else drawCircle(Ash.Gold.copy(alpha = if (ui.phase == CallMachine.Phase.ACTIVE) 0.25f else 0.12f), size.toPx() / 2 + 10.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        }
        val breatheOn = ui.phase == CallMachine.Phase.ACTIVE && loopsOn()
        Box(Modifier.graphicsLayer { val s = if (breatheOn) breathe else 1f; scaleX = s; scaleY = s }) {
            Avatar(ui.peer?.let { app.dm.entry(it)?.avatar }, ui.name, size)
        }
    }
}

@Composable
private fun CallButton(icon: Int, label: String, color: Color, big: Boolean = false, pulse: Boolean = false, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "cb")
    val s by t.animateFloat(1f, if (pulse && loopsOn()) 1.08f else 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "cbS")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(if (big) 76.dp else 60.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(color).pressable(onClick, CircleShape), contentAlignment = Alignment.Center) {
            Icon3D(icon, if (big) 40.dp else 30.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Ash.Cream, style = MaterialTheme.typography.labelMedium)
    }
}

/** Small self-view; its analyser sends ~6 JPEG frames a second (≈ 320×240, quality 45) to CallManager. */
@Composable
private fun LocalCameraPreview(front: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
    DisposableEffect(front) { onDispose { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } } }
    androidx.compose.runtime.key(front) { AndroidView(factory = { ctx -> PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }.also { view ->
        val future = ProcessCameraProvider.getInstance(view.context)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            @Suppress("DEPRECATION")
            val analysis = ImageAnalysis.Builder().setTargetResolution(Size(320, 240)).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            var last = 0L
            analysis.setAnalyzer(ContextCompat.getMainExecutor(view.context)) { img ->
                val t = System.currentTimeMillis()
                if (t - last >= 160) { last = t; runCatching { toJpeg(img)?.let { CallManager.sendVideo(it, img.imageInfo.rotationDegrees) } } }
                img.close()
            }
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            runCatching { provider.unbindAll(); provider.bindToLifecycle(lifecycle, selector, preview, analysis) }
        }, ContextCompat.getMainExecutor(view.context))
    } }, modifier = modifier) }
}

/** YUV_420_888 → NV21 → JPEG (handles row and pixel strides). */
private fun toJpeg(img: ImageProxy, quality: Int = 45): ByteArray? {
    if (img.format != ImageFormat.YUV_420_888 || img.planes.size < 3) return null
    val w = img.width; val h = img.height
    val nv21 = ByteArray(w * h * 3 / 2)
    val y = img.planes[0]; val u = img.planes[1]; val v = img.planes[2]
    val yb = y.buffer; var pos = 0
    for (row in 0 until h) { yb.position(row * y.rowStride); if (y.pixelStride == 1) { yb.get(nv21, pos, w); pos += w } else for (col in 0 until w) nv21[pos++] = yb.get(row * y.rowStride + col * y.pixelStride) }
    val ub = u.buffer; val vb = v.buffer
    for (row in 0 until h / 2) for (col in 0 until w / 2) {
        nv21[pos++] = vb.get(row * v.rowStride + col * v.pixelStride)
        nv21[pos++] = ub.get(row * u.rowStride + col * u.pixelStride)
    }
    val out = ByteArrayOutputStream()
    YuvImage(nv21, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), quality, out)
    return out.toByteArray()
}
