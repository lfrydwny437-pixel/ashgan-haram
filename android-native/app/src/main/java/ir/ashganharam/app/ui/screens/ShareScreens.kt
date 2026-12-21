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
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.app.ActivityCompat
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

const val CARAVAN_QR_PREFIX = "ASHGAN-CARAVAN:"

private fun android.content.Context.findActivityOrNull(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) { if (c is android.app.Activity) return c; c = c.baseContext }
    return null
}

/** Decodes a QR from a picked picture with the bundled (offline) ML Kit model. Large photos are downsampled first. */
object QrFromImage {
    fun decode(c: android.content.Context, uri: Uri, done: (String?) -> Unit) {
        val main = ContextCompat.getMainExecutor(c)
        Executors.newSingleThreadExecutor().execute {
            val bmp = ir.ashganharam.app.core.ImageUtils.decodeUri(c, uri, 1600)
            if (bmp == null) { main.execute { done(null) }; return@execute }
            val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
            scanner.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { codes -> main.execute { done(codes.firstNotNullOfOrNull { it.rawValue }) } }
                .addOnFailureListener { main.execute { done(null) } }
                .addOnCompleteListener { scanner.close() }
        }
    }
}

/** Scan the caravan leader's QR (CameraX + bundled ML Kit model: fully offline) and send the join request. */
@Composable
fun QrScanScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var result by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }
    // Permission flow: explain first, ask on tap; after "don't ask again" offer the app's settings page instead.
    val activity = remember(context) { context.findActivityOrNull() }
    var deniedForever by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        deniedForever = !ok && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) deniedForever = false
    }
    var decoding by remember { mutableStateOf(false) }

    fun onCode(raw: String) {
        if (handled) return
        // v1.20: a contact card → add the person and open their profile.
        ir.ashganharam.app.core.contacts.Messaging.parseCard(raw)?.let { card ->
            if (card.key == ir.ashganharam.app.mesh.MeshIdentity.senderKeyId) return
            handled = true
            app.dm.learn(card.key, card.xpub, card.name, null, System.currentTimeMillis())
            app.contacts.add(card.key, card.username, card.bio)
            nav.go(ir.ashganharam.app.ui.Route.ContactProfile(card.key)); return
        }
        // v1.19 N16: a luggage tag → tell its owner privately.
        if (ir.ashganharam.app.core.pilgrim.BagTag.parse(raw) != null) { handled = true; nav.go(ir.ashganharam.app.ui.Route.BagFoundR(raw.trim())); return }
        ir.ashganharam.app.core.safety.Dependent.parseQr(raw)?.let { d ->
            handled = true
            result = (if (d.child) tr("کودک: ", "طفل: ", "Child: ") else tr("همراه سالمند: ", "مرافق مسن: ", "Elderly companion: ")) + d.name +
                (if (d.caravan.isNotBlank()) tr(" • کاروان ", " • القافلة ", " • caravan ") + d.caravan else "") +
                (if (d.phone.isNotBlank()) tr(" • تماس: ", " • اتصال: ", " • call: ") + d.phone else "")
            if (d.leaderKey != null) nav.go(ir.ashganharam.app.ui.Route.PrivateChat(d.leaderKey))
            else if (d.phone.isNotBlank()) runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + d.phone))) }
            return
        }
        if (raw.trim().startsWith(ir.ashganharam.app.core.caravan.Family.PREFIX)) {
            handled = true
            scope.launch {
                val f = app.caravan.joinFamily(raw)
                if (f != null) { result = tr("به خانوادهٔ «", "انضممت إلى عائلة «", "Joined the family «") + f.name + "» ✓"; nav.go(ir.ashganharam.app.ui.Route.CaravanTools(f.gid)) }
                else { result = tr("اول باید عضو همان کاروان باشید.", "يجب أن تكون عضوًا في القافلة نفسها أولًا.", "You must be in that caravan first."); handled = false }
            }
            return
        }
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

    // QR from a photo (screenshot sent by the leader, or a picture of the code): system Photo Picker (backported on old
    // Android through Google Play services / the document picker), so no storage permission is needed. Decoded offline.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        decoding = true
        QrFromImage.decode(context, uri) { value ->
            decoding = false
            if (value == null) result = tr("در این تصویر QR پیدا نشد. تصویر واضح‌تر یا بزرگ‌تری انتخاب کنید.", "لم يُعثر على رمز QR في هذه الصورة. اختر صورة أوضح أو أكبر.", "No QR code found in this picture. Pick a clearer or larger one.")
            else onCode(value)
        }
    }
    fun pickFromGallery() = runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        .onFailure { result = tr("گالری باز نشد.", "تعذّر فتح المعرض.", "Could not open the gallery.") }

    ScreenScaffold(tr("اسکن QR کاروان", "مسح رمز القافلة", "Scan caravan QR"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!granted) {
                AshCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.ic3d_shield, 36.dp); Spacer(Modifier.size(10.dp))
                        Text(tr("چرا دوربین؟", "لماذا الكاميرا؟", "Why the camera?"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(tr("فقط برای خواندن QR کاروان از صفحهٔ گوشی مدیر کاروان. هیچ عکسی ذخیره یا از گوشی خارج نمی‌شود و همه‌چیز بدون اینترنت انجام می‌شود. اگر نمی‌خواهید، می‌توانید عکسِ QR را از گالری انتخاب کنید.",
                        "فقط لقراءة رمز القافلة من شاشة هاتف القائد. لا تُحفظ أي صورة ولا تغادر الهاتف، وكل شيء دون إنترنت. يمكنك بدلًا من ذلك اختيار صورة الرمز من المعرض.",
                        "Only to read the caravan QR from the leader's screen. No picture is stored or leaves the phone, and it all works offline. You can pick a photo of the QR from the gallery instead."),
                        color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    if (deniedForever) {
                        InfoBanner(tr("اجازهٔ دوربین قبلاً رد شده و اندروید دیگر نمی‌پرسد. از تنظیمات برنامه «دوربین» را روشن کنید.", "رُفض إذن الكاميرا سابقًا ولن يسأل أندرويد مجددًا. فعّل «الكاميرا» من إعدادات التطبيق.", "Camera permission was denied and Android will not ask again. Turn on «Camera» in the app's settings."), Ash.Red)
                        Spacer(Modifier.height(8.dp))
                        GoldButton(tr("باز کردن تنظیمات برنامه", "فتح إعدادات التطبيق", "Open app settings"), {
                            runCatching { settingsLauncher.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) }
                        }, Modifier.fillMaxWidth())
                    } else {
                        GoldButton(tr("اجازهٔ دوربین", "السماح بالكاميرا", "Allow camera"), { launcher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
                    }
                }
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
            GoldButton(if (decoding) tr("در حال خواندن تصویر...", "جارٍ قراءة الصورة...", "Reading the picture...") else tr("انتخاب عکس QR از گالری", "اختيار صورة الرمز من المعرض", "Pick a QR photo from the gallery"),
                { pickFromGallery() }, Modifier.fillMaxWidth(), enabled = !decoding, color = Ash.Elevated, textColor = Ash.Cream)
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
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }

    ScreenScaffold(tr("فرستادن برنامه", "شارك التطبيق", "Share the app"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("برنامه (حدود $sizeMb مگابایت با نقشهٔ کامل عراق) بدون اینترنت از گوشی به گوشی فرستاده می‌شود. گوشی گیرنده فقط فایلی را نصب می‌کند که امضا و اثر انگشتش با همین برنامه یکی باشد.",
                "يُرسَل التطبيق (نحو $sizeMb ميغابايت مع خريطة العراق كاملة) من هاتف لهاتف دون إنترنت. لا يثبّت الهاتف المستقبِل إلا ملفًا يطابق توقيعه وبصمته هذا التطبيق.",
                "The app (about $sizeMb MB with the full Iraq map) goes phone to phone without internet. The receiving phone only installs a file whose signature and fingerprint match this app."))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(ir.ashganharam.app.R.drawable.brand_logo), tr("عاشقان حرم", "عشّاق الحرم", "Asheghan Haram"),
                    Modifier.size(170.dp).clip(RoundedCornerShape(28.dp)))
            }
            // v1.14: QR of the release page, so a pilgrim with internet can scan and download directly.
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("با اینترنت: این کد را اسکن کنید", "مع الإنترنت: امسح هذا الرمز", "With internet: scan this code"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                val qr = remember { runCatching { qrBitmap(ir.ashganharam.app.core.feedback.Feedback.RELEASES_URL, 560) }.getOrNull() }
                if (qr != null) Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Image(qr.asImageBitmap(), null, Modifier.size(200.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp))
                }
                Text(tr("صفحهٔ دانلود رسمی (GitHub). بدون اینترنت از دکمه‌های پایین استفاده کنید.", "صفحة التنزيل الرسمية (GitHub). دون إنترنت استخدم الأزرار أدناه.", "Official download page (GitHub). Without internet use the buttons below."),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                GoldButton(tr("فرستادن پیوند", "مشاركة الرابط", "Share the link"), {
                    runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                        tr("عاشقان حرم — راهنمای آفلاین زائران کربلا: ", "عشّاق الحرم — دليل الزائر دون إنترنت: ", "Ashgan Haram — offline pilgrim guide: ") + ir.ashganharam.app.core.feedback.Feedback.RELEASES_URL), null)) }
                }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight)
            }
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
                        if (s.apk != null) GoldButton(tr("نصب نسخهٔ ", "تثبيت الإصدار ", "Install version ") + s.versionName, { ApkShare.install(context, s.apk, s.versionName) }, Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("گوشی مقصد برنامه را ندارد", "الهاتف الآخر لا يملك التطبيق", "The other phone does not have the app"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                Text(tr("با اشتراک‌گذاری اندروید (Quick Share یا بلوتوث) بفرستید. گیرنده باید «نصب از منابع ناشناس» را اجازه دهد.",
                    "أرسله عبر مشاركة أندرويد (Quick Share أو البلوتوث). يجب أن يسمح المستلم بالتثبيت من مصادر غير معروفة.",
                    "Send it with Android sharing (Quick Share or Bluetooth). The receiver must allow installing unknown apps."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                GoldButton(if (preparing) tr("در حال آماده‌سازی فایل...", "جارٍ تجهيز الملف...", "Preparing the file...") else tr("اشتراک فایل نصب", "مشاركة ملف التثبيت", "Share the install file"), {
                    // v1.13 fix: the ~200 MB copy ran on the main thread (frozen screen / «not responding»); now it runs on IO,
                    // and the content URI is granted through ClipData so the receiving app can read it.
                    preparing = true
                    scope.launch {
                        val uri = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { ir.ashganharam.app.core.share.ApkFile.prepare(context) }.getOrNull() }
                        preparing = false
                        if (uri != null) runCatching {
                            val send = Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive").putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = android.content.ClipData.newRawUri("Ashgan Haram", uri) }
                            context.startActivity(Intent.createChooser(send, "Ashgan Haram").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        }
                    }
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            }
        }
    }
}
