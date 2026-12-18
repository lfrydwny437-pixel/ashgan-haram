package ir.ashganharam.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.share.ApkShare
import ir.ashganharam.app.mesh.MeshManager
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import ir.ashganharam.app.update.UpdateManager
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

const val CARAVAN_QR_PREFIX = "ASHGAN-CARAVAN:"

/** Scan the caravan leader's QR (CameraX + bundled ML Kit model: fully offline) and send the join request. */
@Composable
fun QrScanScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var result by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    fun onCode(raw: String) {
        if (handled) return
        if (!raw.startsWith(CARAVAN_QR_PREFIX)) { result = tr("این QR مربوط به کاروان عاشقان حرم نیست.", "هذا الرمز ليس لقافلة عشّاق الحرم.", "This QR is not an Ashgan Haram caravan code."); return }
        handled = true
        scope.launch {
            val ok = app.caravan.requestJoin(raw.removePrefix(CARAVAN_QR_PREFIX))
            if (ok && app.mesh.hasPermissions() && !app.mesh.state.value.running) app.mesh.start()
            result = if (ok) tr("درخواست عضویت فرستاده شد؛ وقتی به گوشی مدیر کاروان برسد، عضو می‌شوید.", "أُرسل طلب الانضمام؛ تنضم عند وصوله إلى هاتف قائد القافلة.", "Join request sent; you join when it reaches the leader's phone.")
            else tr("کد کاروان معتبر نیست.", "رمز القافلة غير صالح.", "Invalid caravan code.")
            if (!ok) handled = false
        }
    }

    ScreenScaffold(tr("اسکن QR کاروان", "مسح رمز القافلة", "Scan caravan QR"), onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!granted) {
                InfoBanner(tr("برای اسکن، اجازهٔ دوربین لازم است. تصویر از گوشی خارج نمی‌شود.", "يلزم إذن الكاميرا للمسح. لا تغادر الصورة الهاتف.", "Camera permission is needed to scan. Images never leave the phone."))
                GoldButton(tr("اجازه دادن", "السماح", "Allow"), { launcher.launch(Manifest.permission.CAMERA) })
            } else {
                Box(Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(28.dp)).border(2.dp, Ash.Gold, RoundedCornerShape(28.dp))) {
                    val executor = remember { Executors.newSingleThreadExecutor() }
                    val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()) }
                    DisposableEffect(Unit) { onDispose { executor.shutdown(); scanner.close(); runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } } }
                    AndroidView(factory = { ctx ->
                        val view = PreviewView(ctx)
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            val provider = future.get()
                            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                            analysis.setAnalyzer(executor) { proxy ->
                                val img = proxy.image
                                if (img == null) { proxy.close(); return@setAnalyzer }
                                scanner.process(InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees))
                                    .addOnSuccessListener { codes -> codes.firstOrNull()?.rawValue?.let { v -> ContextCompat.getMainExecutor(ctx).execute { onCode(v) } } }
                                    .addOnCompleteListener { proxy.close() }
                            }
                            runCatching { provider.unbindAll(); provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) }
                                .onFailure { result = tr("دوربین باز نشد.", "تعذّر فتح الكاميرا.", "Could not open the camera.") }
                        }, ContextCompat.getMainExecutor(ctx))
                        view
                    }, modifier = Modifier.fillMaxSize())
                    // animated scan line
                    if (!LocalReduceMotion.current) {
                        val t = rememberInfiniteTransition(label = "scan")
                        val y by t.animateFloat(0.08f, 0.92f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "y")
                        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(3.dp).graphicsLayer { translationY = size.height * 0 + 360.dp.toPx() * y }.background(Ash.GoldLight.copy(alpha = 0.85f)))
                    }
                }
                Text(tr("QR را از صفحهٔ «اعضا و کد» در گوشی مدیر کاروان اسکن کنید.", "امسح الرمز من صفحة «الأعضاء والرمز» على هاتف القائد.", "Scan the QR on the leader's \"Members & code\" page."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            result?.let { InfoBanner(it) }
            if (handled) GoldButton(tr("رفتن به کاروان‌ها", "إلى القوافل", "Go to caravans"), { nav.go(Route.Caravans) }, Modifier.fillMaxWidth())
        }
    }
}

/** Send this app to another phone: offline over Nearby (verified), or via the system share sheet (Quick Share / Bluetooth). */
@Composable
fun ShareAppScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val st by ApkShare.state.collectAsState()
    var permsOk by remember { mutableStateOf(app.mesh.hasPermissions()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permsOk = app.mesh.hasPermissions() }
    DisposableEffect(Unit) { onDispose { ApkShare.stop(context) } }
    val sizeMb = remember { File(context.applicationInfo.sourceDir).length() / (1024 * 1024) }

    ScreenScaffold(tr("فرستادن برنامه", "إرسال التطبيق", "Send the app"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("برنامه (حدود $sizeMb مگابایت با نقشهٔ کامل عراق) بدون اینترنت از گوشی به گوشی فرستاده می‌شود. گوشی گیرنده فقط فایلی را نصب می‌کند که امضا و اثر انگشتش با همین برنامه یکی باشد.",
                "يُرسَل التطبيق (نحو $sizeMb ميغابايت مع خريطة العراق كاملة) من هاتف لهاتف دون إنترنت. لا يثبّت الهاتف المستقبِل إلا ملفًا يطابق توقيعه وبصمته هذا التطبيق.",
                "The app (about $sizeMb MB with the full Iraq map) goes phone to phone without internet. The receiving phone only installs a file whose signature and fingerprint match this app."))
            if (!permsOk) GoldButton(tr("اجازهٔ دستگاه‌های نزدیک", "إذن الأجهزة القريبة", "Allow nearby devices"), { launcher.launch(MeshManager.requiredPermissions()) }, Modifier.fillMaxWidth())
            AshCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_open_hands, 36.dp); Spacer(Modifier.size(10.dp))
                    Text(tr("هر دو گوشی برنامه را دارند (به‌روزرسانی آفلاین)", "لدى الهاتفين التطبيق (تحديث دون إنترنت)", "Both phones have the app (offline update)"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("فرستادن", "إرسال", "Send"), { ApkShare.startSending(context) }, enabled = permsOk)
                    GoldButton(tr("دریافت", "استلام", "Receive"), { ApkShare.startReceiving(context) }, enabled = permsOk, color = Ash.Elevated, textColor = Ash.Cream)
                }
                Spacer(Modifier.height(8.dp))
                when (val s = st) {
                    ApkShare.State.Idle -> {}
                    is ApkShare.State.Sending -> {
                        Text(if (s.peer == null) tr("منتظر گوشی گیرنده... در آن گوشی «دریافت» را بزنید.", "بانتظار الهاتف المستقبِل... اضغط «استلام» عليه.", "Waiting for the receiving phone... tap \"Receive\" on it.")
                            else tr("در حال فرستادن به ", "جارٍ الإرسال إلى ", "Sending to ") + s.peer, color = Ash.Cream)
                        LinearProgressIndicator(progress = { s.fraction }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Gold, trackColor = Ash.Elevated)
                    }
                    is ApkShare.State.Searching -> {
                        Text(if (s.found.isEmpty()) tr("در حال جست‌وجوی گوشی فرستنده...", "جارٍ البحث عن الهاتف المرسِل...", "Looking for the sending phone...") else tr("گوشی فرستنده را انتخاب کنید:", "اختر الهاتف المرسِل:", "Choose the sending phone:"), color = Ash.Cream)
                        s.found.forEach { (id, name) ->
                            Text(name, color = Ash.GoldLight, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated)
                                .pressable({ ApkShare.receiveFrom(context, id, name) }, RoundedCornerShape(14.dp)).padding(12.dp))
                        }
                    }
                    is ApkShare.State.Receiving -> {
                        Text(tr("در حال دریافت نسخهٔ ", "جارٍ استلام الإصدار ", "Receiving version ") + s.versionName, color = Ash.Cream)
                        LinearProgressIndicator(progress = { s.fraction }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Gold, trackColor = Ash.Elevated)
                    }
                    is ApkShare.State.Done -> {
                        InfoBanner(s.message, if (s.ok) Ash.Green else Ash.Red)
                        if (s.apk != null) GoldButton(tr("نصب نسخهٔ ", "تثبيت الإصدار ", "Install version ") + s.versionName, { UpdateManager.install(context, s.apk, s.versionName) }, Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("گوشی مقصد برنامه را ندارد", "الهاتف الآخر لا يملك التطبيق", "The other phone does not have the app"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                Text(tr("با اشتراک‌گذاری اندروید (Quick Share یا بلوتوث) بفرستید. گیرنده باید «نصب از منابع ناشناس» را اجازه دهد.",
                    "أرسله عبر مشاركة أندرويد (Quick Share أو البلوتوث). يجب أن يسمح المستلم بالتثبيت من مصادر غير معروفة.",
                    "Send it with Android sharing (Quick Share or Bluetooth). The receiver must allow installing unknown apps."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                GoldButton(tr("اشتراک فایل نصب", "مشاركة ملف التثبيت", "Share the install file"), {
                    runCatching {
                        val dir = File(context.cacheDir, "share").apply { mkdirs() }
                        val out = File(dir, "ashgan-haram.apk")
                        if (!out.exists() || out.length() != File(context.applicationInfo.sourceDir).length()) File(context.applicationInfo.sourceDir).copyTo(out, overwrite = true)
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", out)
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive")
                            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Ashgan Haram"))
                    }
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            }
        }
    }
}
