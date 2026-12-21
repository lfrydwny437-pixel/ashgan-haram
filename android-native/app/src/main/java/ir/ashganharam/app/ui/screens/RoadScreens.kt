package ir.ashganharam.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.pilgrim.Abandoned
import ir.ashganharam.app.core.pilgrim.BagTag
import ir.ashganharam.app.core.pilgrim.DriveFatigue
import ir.ashganharam.app.core.pilgrim.ParkingFee
import ir.ashganharam.app.core.pilgrim.RoadStore
import ir.ashganharam.app.core.walk.Draft
import ir.ashganharam.app.core.walk.PlusCode
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.IconText
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.goldGlowPulse
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ================================================================ shared helpers

private fun jpegFrom(c: Context, uri: Uri, max: Int = 1280): ByteArray? = runCatching {
    val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val s = minOf(1f, max.toFloat() / maxOf(bmp.width, bmp.height))
    val b = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
    java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
}.getOrNull()

@Composable
private fun SealedPhoto(store: RoadStore, name: String?, onRemove: () -> Unit) {
    if (name == null) return
    val bmp = remember(name) { store.photo(name)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    if (bmp != null) Box {
        Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit)
        Text(tr("حذف عکس", "حذف الصورة", "Remove photo"), color = Ash.Red, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(10.dp)).background(Ash.Bg.copy(alpha = 0.8f)).pressable(onRemove, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

private fun dial(c: Context, n: String) = runCatching { c.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
private fun faN(n: Long) = Geo.faDigits(String.format(java.util.Locale.US, "%,d", n))

// ================================================================ N14 my caravan dossier + «I've been abandoned»

@Composable
fun MyCaravanScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val d by app.road.dossier.collectAsState()
    var caravan by remember { mutableStateOf(d.caravan) }
    var office by remember { mutableStateOf(d.office) }
    var phone by remember { mutableStateOf(d.managerPhone) }
    var hotelFa by remember { mutableStateOf(d.hotelFa) }
    var hotelAr by remember { mutableStateOf(d.hotelAr) }
    var area by remember { mutableStateOf(d.area) }
    var msg by remember { mutableStateOf<String?>(null) }
    var abandoned by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf(false) }
    fun save(photo: String? = d.contractPhoto) = app.road.saveDossier(RoadStore.Dossier(caravan.trim(), office.trim(), phone.trim(), hotelFa.trim(), hotelAr.trim(), area.trim(), photo))
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) jpegFrom(context, uri)?.let { bytes -> d.contractPhoto?.let { app.road.deletePhoto(it) }; save(app.road.savePhoto(bytes)); msg = tr("عکس قرارداد ذخیره شد ✓", "حُفظت صورة العقد ✓", "Contract photo saved ✓") }
    }
    if (card) { ArabicAddressCard(hotelAr.ifBlank { hotelFa }, area) { card = false }; return }
    ScreenScaffold(tr("کاروان من", "قافلتي", "My caravan"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The big red button first: this screen is opened in a hurry.
            Box(Modifier.fillMaxWidth().goldGlowPulse(Ash.Red, 10.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Red.copy(alpha = 0.22f))
                .pressable({ abandoned = !abandoned }, RoundedCornerShape(24.dp)).padding(18.dp), contentAlignment = Alignment.Center) {
                IconText(R.drawable.ic3d_sos_button, tr("کاروان رهایم کرده است", "تركتني القافلة", "My caravan abandoned me"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, iconSize = 30.dp)
            }
            if (abandoned) AshCard(borderColor = Ash.Red) {
                Text(tr("آرام باشید؛ این سه کار را انجام دهید:", "اهدأ؛ افعل هذه الثلاث:", "Stay calm; do these three things:"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(tr("۱. با ۱۲۸ (ستاد اربعین در عراق) یا کنسولگری ایران تماس بگیرید و نام کاروان و دفتر را بگویید.", "١. اتصل بـ ١٢٨ أو بالقنصلية الإيرانية واذكر اسم القافلة والمكتب.", "1. Call 128 (Arbaeen HQ in Iraq) or the Iranian consulate and give the caravan and office name."), color = Ash.Cream)
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("تماس ۱۲۸", "اتصل ١٢٨", "Call 128"), { dial(context, "128") }, Modifier.weight(1f))
                    GoldButton(tr("کنسولگری‌ها", "القنصليات", "Consulates"), { nav.go(Route.IranServicesR) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
                Text(tr("۲. کارت نشانی عربی هتل را به راننده یا پلیس نشان دهید.", "٢. اعرض بطاقة عنوان الفندق بالعربية للسائق أو الشرطة.", "2. Show the hotel's Arabic address card to a driver or the police."), color = Ash.Cream)
                GoldButton(tr("نمایش کارت نشانی عربی", "عرض بطاقة العنوان", "Show the Arabic address card"), { card = true }, Modifier.fillMaxWidth().padding(vertical = 6.dp), enabled = hotelAr.isNotBlank() || hotelFa.isNotBlank(), icon = R.drawable.ic3d_identification_card)
                if (hotelAr.isBlank() && hotelFa.isBlank()) Text(tr("نشانی هتل را پایین همین صفحه بنویسید.", "اكتب عنوان الفندق أدناه.", "Write the hotel address below."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Text(tr("۳. پیام آمادهٔ خانواده در «صف اینترنت» گذاشته می‌شود و با اولین اینترنت می‌فرستید.", "٣. تُوضع رسالة جاهزة للعائلة في «طابور الإنترنت» وترسلها عند توفر الإنترنت.", "3. A ready message for your family goes into the «internet queue»; send it as soon as you have internet."), color = Ash.Cream)
                GoldButton(tr("گذاشتن پیام خانواده در صف", "وضع رسالة العائلة في الطابور", "Queue the family message"), {
                    app.walk.saveDraft(Draft(java.util.UUID.randomUUID().toString().take(12), tr("خانواده", "العائلة", "Family"), Abandoned.familyMessage(caravan, office, hotelFa.ifBlank { hotelAr }), System.currentTimeMillis()))
                    msg = tr("در صف اینترنت گذاشته شد ✓", "وُضعت في طابور الإنترنت ✓", "Queued for the internet ✓")
                }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_envelope)
                GoldButton(tr("صف اینترنت", "طابور الإنترنت", "Internet queue"), { nav.go(Route.Drafts) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Surface, textColor = Ash.Cream)
            }
            InfoBanner(tr("این اطلاعات فقط روی همین گوشی و رمزنگاری‌شده می‌ماند. برنامه نمی‌تواند بدون اینترنت معتبر بودن مجوز کاروان را بررسی کند (فهرست عمومی قابل دانلودی وجود ندارد)؛ فقط ثبت و راهنمایی است.",
                "تبقى هذه المعلومات مشفّرة على هذا الهاتف فقط. لا يمكن التحقق من ترخيص القافلة دون إنترنت؛ هذا تسجيل وإرشاد فقط.",
                "This stays encrypted on this phone only. The app cannot check a caravan licence offline (no public downloadable list exists); it only records and guides."), icon = R.drawable.ic3d_information)
            AshCard {
                AshField(caravan, { caravan = it.take(60) }, tr("نام کاروان", "اسم القافلة", "Caravan name"), singleLine = true)
                Spacer(Modifier.height(6.dp))
                AshField(office, { office = it.take(60) }, tr("شمارهٔ مجوز یا دفتر زیارتی", "رقم الترخيص أو المكتب", "Licence or office number"), singleLine = true)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AshField(phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(16) }, tr("تلفن مدیر کاروان", "هاتف مدير القافلة", "Caravan manager's phone"), Modifier.weight(1f), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    if (phone.length >= 6) Icon3D(R.drawable.ic3d_telephone_receiver, 36.dp, Modifier.padding(start = 8.dp).pressable({ dial(context, phone) }))
                }
                Spacer(Modifier.height(6.dp))
                AshField(hotelFa, { hotelFa = it.take(120) }, tr("نام و نشانی هتل (فارسی)", "اسم الفندق وعنوانه (بالفارسية)", "Hotel name & address (Persian)"))
                Spacer(Modifier.height(6.dp))
                AshField(hotelAr, { hotelAr = it.take(120) }, tr("نام و نشانی هتل به عربی (از کارت هتل)", "اسم الفندق وعنوانه بالعربية", "Hotel name & address in Arabic (from the hotel card)"))
                Spacer(Modifier.height(6.dp))
                AshField(area, { area = it.take(60) }, tr("محله یا خیابان", "الحي أو الشارع", "Area or street"), singleLine = true)
                GoldButton(tr("ذخیره (رمزنگاری‌شده)", "حفظ (مشفّر)", "Save (encrypted)"), { save(); msg = tr("ذخیره شد ✓", "حُفظ ✓", "Saved ✓") }, Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            AshCard {
                IconText(R.drawable.ic3d_receipt, tr("عکس قرارداد کاروان", "صورة عقد القافلة", "Caravan contract photo"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                SealedPhoto(app.road, d.contractPhoto) { d.contractPhoto?.let { app.road.deletePhoto(it) }; save(null) }
                GoldButton(if (d.contractPhoto == null) tr("انتخاب عکس", "اختيار صورة", "Choose a photo") else tr("عکس دیگر", "صورة أخرى", "Another photo"),
                    { runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_camera)
            }
            msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** Full-screen white card for a driver or the police (same style as the Arabic address card, §1-23). */
@Composable
private fun ArabicAddressCard(address: String, area: String, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.White).pressable(onClose, RoundedCornerShape(0.dp)).systemBarsPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ArabicText(Abandoned.arabicCard(address, area), color = Color.Black, size = 34.sp, center = true)
            Text("زائر إيراني — شكرًا جزيلًا", color = Color(0xFFB08030), fontSize = 20.sp)
            Text(tr("برای بستن بزنید", "اضغط للإغلاق", "Tap to close"), color = Color(0xFF777777), fontSize = 14.sp)
        }
    }
}

// ================================================================ N16 luggage QR tag

@Composable
fun BagTagScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(app.profile.name.split(' ').firstOrNull().orEmpty()) }
    var withPhone by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    val payload = remember(name, withPhone, phone) { BagTag.encode(MeshIdentity.senderKeyId, name, if (withPhone) phone else null) }
    val qr = remember(payload) { runCatching { qrBitmap(payload, 720) }.getOrNull() }
    ScreenScaffold(tr("برچسب QR کوله و چمدان", "ملصق QR للحقيبة", "Luggage QR tag"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("این QR را چاپ کنید و روی کوله و چمدان بچسبانید. اگر کسی وسیله را پیدا کند و با «عاشقان حرم» اسکن کند، یک پیام خصوصی رمزنگاری‌شده «وسیلهٔ شما پیش من است» با موقعیتش از راه شبکهٔ آفلاین برای شما می‌آید. QR فقط کلید عمومی شما و نام کوچک را دارد؛ شماره تلفن فقط اگر خودتان بخواهید.",
                "اطبع هذا الرمز وألصقه على الحقيبة. إن وجدها أحد ومسحه بالتطبيق تصلك رسالة خاصة مشفّرة «حقيبتك عندي» مع موقعه عبر الشبكة. الرمز يحوي مفتاحك العام واسمك الأول فقط؛ والهاتف فقط إن أردت.",
                "Print this QR and stick it on your bags. If someone finds one and scans it with the app, an encrypted private «your bag is with me» message with their location reaches you over the offline network. The QR holds only your public key and first name; a phone number only if you choose."), icon = R.drawable.ic3d_luggage)
            AshCard {
                AshField(name, { name = it.take(30) }, tr("نام کوچک روی برچسب", "الاسم الأول على الملصق", "First name on the tag"), singleLine = true)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("شمارهٔ تلفن هم باشد", "أضف رقم الهاتف", "Include a phone number"), color = Ash.Cream, modifier = Modifier.weight(1f))
                    Switch(withPhone, { withPhone = it }, colors = SwitchDefaults.colors(checkedThumbColor = Ash.Bg, checkedTrackColor = Ash.Gold))
                }
                if (withPhone) AshField(phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(16) }, tr("شماره (هر کسی که QR را اسکن کند می‌بیند)", "الرقم (يراه كل من يمسح الرمز)", "Number (anyone who scans sees it)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
            }
            if (qr != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(qr.asImageBitmap(), null, Modifier.size(240.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldButton(tr("اشتراک PNG", "مشاركة PNG", "Share PNG"), { qr?.let { shareTagPng(context, it) } }, Modifier.weight(1f), icon = R.drawable.ic3d_framed_picture)
                GoldButton(tr("PDF برای چاپ", "PDF للطباعة", "PDF to print"), { qr?.let { shareTagPdf(context, it, name) } }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_label)
            }
        }
    }
}

private fun shareFile(c: Context, f: java.io.File, mime: String) {
    val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun shareTagPng(c: Context, qr: Bitmap) = runCatching {
    val f = java.io.File(java.io.File(c.cacheDir, "exports").apply { mkdirs() }, "bag-tag.png")
    f.outputStream().use { qr.compress(Bitmap.CompressFormat.PNG, 100, it) }
    shareFile(c, f, "image/png")
}

/** A4 page with six tags (cut along the lines), each with the QR and a short line in Persian and Arabic. */
private fun shareTagPdf(c: Context, qr: Bitmap, name: String) = runCatching {
    val doc = PdfDocument()
    val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val cv = page.canvas
    val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = 0xFF111111.toInt(); textAlign = Paint.Align.CENTER }
    val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = 0xFF8A6420.toInt(); textAlign = Paint.Align.CENTER }
    val line = Paint().apply { color = 0xFFBBBBBB.toInt(); strokeWidth = 0.5f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 4f), 0f) }
    for (i in 0 until 6) {
        val col = i % 2; val row = i / 2
        val x = 40f + col * 260f; val y = 40f + row * 260f
        cv.drawRect(x, y, x + 250f, y + 250f, line.apply { style = Paint.Style.STROKE })
        cv.drawBitmap(qr, null, android.graphics.RectF(x + 45f, y + 12f, x + 205f, y + 172f), null)
        cv.drawText("عاشقان حرم — " + name.take(20), x + 125f, y + 192f, g)
        cv.drawText("اگر پیدا کردید با برنامهٔ عاشقان حرم اسکن کنید", x + 125f, y + 212f, t)
        cv.drawText("إن وجدتها امسح الرمز بتطبيق عشّاق الحرم", x + 125f, y + 230f, t)
    }
    doc.finishPage(page)
    val f = java.io.File(java.io.File(c.cacheDir, "exports").apply { mkdirs() }, "bag-tags.pdf")
    f.outputStream().use { doc.writeTo(it) }; doc.close()
    shareFile(c, f, "application/pdf")
}

/** Opened by the QR scanner when a bag tag is scanned: tell the owner, privately, over the mesh. */
@Composable
fun BagFoundScreen(app: AshganApplication, raw: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val tag = remember(raw) { BagTag.parse(raw) }
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var withLocation by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(tr("وسیلهٔ پیدا شده", "حقيبة موجودة", "Found luggage"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tag == null) { InfoBanner(tr("این برچسب خوانا نیست.", "هذا الملصق غير صالح.", "This tag cannot be read."), Ash.Red); return@Column }
            AshCard(borderColor = Ash.Gold) {
                IconText(R.drawable.ic3d_luggage, tr("صاحب: ", "المالك: ", "Owner: ") + tag.name.ifBlank { tr("(بی‌نام)", "(بلا اسم)", "(no name)") }, style = MaterialTheme.typography.titleMedium, iconSize = 30.dp)
                if (tag.phone != null) GoldButton(tr("تماس با ", "اتصل بـ ", "Call ") + tag.phone, { dial(context, tag.phone) }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_telephone_receiver)
            }
            AshField(note, { note = it.take(200) }, tr("کجا هستید یا کجا تحویل می‌دهید؟ (اختیاری)", "أين أنت أو أين تسلّمها؟ (اختياري)", "Where are you / where will you hand it over? (optional)"))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("موقعیت فعلی من هم فرستاده شود", "أرسل موقعي الحالي", "Send my current location"), color = Ash.Cream, modifier = Modifier.weight(1f))
                Switch(withLocation, { withLocation = it }, colors = SwitchDefaults.colors(checkedThumbColor = Ash.Bg, checkedTrackColor = Ash.Gold))
            }
            GoldButton(if (sending) tr("در حال فرستادن…", "جارٍ الإرسال…", "Sending…") else tr("خبر دادن به صاحب (پیام خصوصی)", "أخبر المالك (رسالة خاصة)", "Tell the owner (private message)"), {
                sending = true
                scope.launch {
                    val loc = if (withLocation) withContext(Dispatchers.IO) { runCatching { LocationHelper.current(app, 15_000) }.getOrNull() ?: LocationHelper.lastKnown(app) } else null
                    val text = BagTag.finderMessage(loc?.latitude, loc?.longitude, loc?.let { PlusCode.encode(it.latitude, it.longitude) }, note)
                    val r = runCatching { app.dm.sendText(tag.key, text) }.getOrNull()
                    result = when (r) {
                        is ir.ashganharam.app.mesh.DmService.SendResult.Sent -> tr("در صف شبکه گذاشته شد ✓ با رسیدن به گوشی‌های نزدیک دست‌به‌دست می‌شود.", "وُضعت في طابور الشبكة ✓", "Queued on the network ✓ it hops phone to phone.")
                        is ir.ashganharam.app.mesh.DmService.SendResult.WaitingForKey -> tr("ذخیره شد ✓ به محض این‌که کلید صاحب برسد (از راه شبکه) رمزنگاری و فرستاده می‌شود.", "حُفظت ✓ وتُرسَل مشفّرة فور وصول مفتاح المالك.", "Saved ✓ it is encrypted and sent as soon as the owner's key arrives over the network.")
                        is ir.ashganharam.app.mesh.DmService.SendResult.Blocked -> tr("این فرد را مسدود کرده‌اید.", "لقد حظرت هذا الشخص.", "You blocked this person.")
                        null -> tr("فرستادن ممکن نشد؛ دوباره امتحان کنید.", "تعذّر الإرسال.", "Could not send; try again.")
                    }
                    sending = false
                }
            }, Modifier.fillMaxWidth(), enabled = !sending, icon = R.drawable.ic3d_locked_with_key)
            result?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

// ================================================================ N17 where is my car?

@Composable
fun ParkingScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p by app.road.parking.collectAsState()
    var plate by remember { mutableStateOf(p?.plate ?: "") }
    var note by remember { mutableStateOf(p?.note ?: "") }
    var cap by remember { mutableStateOf(app.road.capPerDay.toString()) }
    var asked by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); tick = System.currentTimeMillis() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val cur = app.road.parking.value
        if (uri != null && cur != null) jpegFrom(context, uri)?.let { b -> cur.photo?.let { app.road.deletePhoto(it) }; app.road.park(cur.copy(photo = app.road.savePhoto(b))) }
    }
    ScreenScaffold(tr("ماشینم کجاست؟", "أين سيارتي؟", "Where's my car?"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val cur = p
            if (cur == null) {
                InfoBanner(tr("در پارکینگ شهر مرزی (مهران، شلمچه، چذابه، خسروی) «ثبت محل پارک» را بزنید. موقعیت، پلاک و عکس رسید روی همین گوشی می‌ماند. در بازگشت پیکان و فاصله تا ماشین را می‌بینید و هزینه با سقف مصوب حساب می‌شود.",
                    "في موقف المدينة الحدودية اضغط «تسجيل مكان السيارة». في العودة ترى السهم والمسافة وتُحسب الأجرة حسب السقف المعلن.",
                    "At the border-city car park tap «Save parking spot». On the way back you get an arrow and distance to the car, and the fee is checked against the official cap."), icon = R.drawable.ic3d_automobile)
                AshField(plate, { plate = it.take(20) }, tr("پلاک (اختیاری)", "رقم اللوحة (اختياري)", "Plate (optional)"), singleLine = true)
                AshField(note, { note = it.take(80) }, tr("یادداشت: نام پارکینگ، ردیف، …", "ملاحظة: اسم الموقف، الصف…", "Note: car-park name, row, …"), singleLine = true)
                GoldButton(if (busy) tr("در حال گرفتن موقعیت…", "جارٍ تحديد الموقع…", "Getting location…") else tr("ثبت محل پارک", "تسجيل مكان السيارة", "Save parking spot"), {
                    busy = true; err = null
                    scope.launch {
                        val loc = withContext(Dispatchers.IO) { runCatching { LocationHelper.current(app, 20_000) }.getOrNull() ?: LocationHelper.lastKnown(app) }
                        if (loc == null) err = tr("موقعیت پیدا نشد. GPS را روشن کنید و در فضای باز دوباره بزنید.", "لم يُحدَّد الموقع. شغّل GPS وأعد المحاولة في مكان مفتوح.", "No location. Turn GPS on and try again in the open.")
                        else app.road.park(RoadStore.Parking(loc.latitude, loc.longitude, System.currentTimeMillis(), plate.trim(), note.trim()))
                        busy = false
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy, icon = R.drawable.ic3d_round_pushpin)
                err?.let { Text(it, color = Ash.Red, style = MaterialTheme.typography.bodySmall) }
            } else {
                val days = ParkingFee.days(cur.atMs, tick)
                val capV = cap.toIntOrNull() ?: ParkingFee.DEFAULT_CAP_TOMAN
                val here = remember(tick) { LocationHelper.lastKnown(app) }
                AshCard(borderColor = Ash.Gold) {
                    IconText(R.drawable.ic3d_automobile, tr("پارک شده از ", "مركونة منذ ", "Parked since ") + timeFa(cur.atMs) + " — " + Geo.faDigits(java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US).format(java.util.Date(cur.atMs))), style = MaterialTheme.typography.titleSmall, iconSize = 30.dp)
                    if (cur.plate.isNotBlank()) Text(tr("پلاک: ", "اللوحة: ", "Plate: ") + cur.plate, color = Ash.Cream)
                    if (cur.note.isNotBlank()) Text(cur.note, color = Ash.Muted)
                    if (here != null) Text(tr("فاصله: ", "المسافة: ", "Distance: ") + Geo.faDigits(Geo.formatDistance(Geo.distanceM(here.latitude, here.longitude, cur.lat, cur.lon))), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    Text(tr("کد مکان: ", "رمز الموقع: ", "Place code: ") + PlusCode.encode(cur.lat, cur.lon), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton(tr("پیکان روی دوربین", "سهم على الكاميرا", "Camera arrow"), { nav.go(Route.ArrowR(cur.lat, cur.lon, tr("ماشین من", "سيارتي", "My car"))) }, Modifier.weight(1f), icon = R.drawable.ic3d_compass)
                        GoldButton(tr("روی نقشه", "على الخريطة", "On the map"), { nav.go(Route.MapR(lat = cur.lat, lon = cur.lon, routeTo = true, label = tr("ماشین من", "سيارتي", "My car"))) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_world_map)
                    }
                }
                AshCard {
                    IconText(R.drawable.ic3d_banknote, tr("هزینهٔ پارکینگ", "أجرة الموقف", "Parking fee"), style = MaterialTheme.typography.titleSmall)
                    Text(Geo.faDigits("$days") + tr(" روز (هر ۲۴ ساعتِ شروع‌شده یک روز)", " يوم (كل ٢٤ ساعة بدأت تُحسب يومًا)", " day(s) (each started 24 h counts)"), color = Ash.Cream)
                    Text(tr("حداکثر مجاز: ", "الحد الأقصى: ", "Maximum allowed: ") + faN(ParkingFee.maxLegal(cur.atMs, tick, capV)) + tr(" تومان", " تومان", " toman"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    AshField(cap, { cap = it.filter(Char::isDigit).take(8); cap.toIntOrNull()?.let { v -> app.road.capPerDay = v } }, tr("سقف هر ۲۴ ساعت (تومان؛ هر سال عوض می‌شود)", "السقف لكل ٢٤ ساعة (تومان)", "Cap per 24 h (toman; changes every year)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    AshField(asked, { asked = it.filter(Char::isDigit).take(9) }, tr("مبلغی که می‌خواهند (تومان)", "المبلغ المطلوب (تومان)", "Amount they ask (toman)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    asked.toLongOrNull()?.let { a ->
                        if (ParkingFee.overcharged(a, cur.atMs, tick, capV)) Text(tr("بیشتر از سقف مصوب است (", "أكثر من السقف المعلن (", "More than the official cap (") + faN(a - ParkingFee.maxLegal(cur.atMs, tick, capV)) + tr(" تومان اضافه). می‌توانید به ستاد اربعین یا پلیس گزارش دهید.", " تومان زيادة).", " toman extra). You can report it to the Arbaeen HQ or the police."), color = Ash.Red, style = MaterialTheme.typography.bodySmall)
                        else Text(tr("در حد سقف مصوب است ✓", "ضمن السقف المعلن ✓", "Within the official cap ✓"), color = Ash.Green, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(tr("منبع سقف ۶۰ هزار تومان: اطلاعیهٔ ۷ ستاد اربعین ۱۴۰۵ — ", "المصدر: ", "Source: ") + ParkingFee.SOURCE, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
                AshCard {
                    IconText(R.drawable.ic3d_receipt, tr("عکس رسید یا پلاک", "صورة الإيصال أو اللوحة", "Receipt or plate photo"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    SealedPhoto(app.road, cur.photo) { cur.photo?.let { app.road.deletePhoto(it) }; app.road.park(cur.copy(photo = null)) }
                    GoldButton(tr("انتخاب عکس", "اختيار صورة", "Choose a photo"), { runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
                        Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_camera)
                }
                GoldButton(tr("ماشین را برداشتم (پاک کردن)", "أخذت السيارة (مسح)", "I've got the car (clear)"), { app.road.clearParking() }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.Red)
            }
        }
    }
}

// ================================================================ N18 driver fatigue

@Composable
fun DriverScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val on by app.road.driver.collectAsState()
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(on) { while (on) { tick = System.currentTimeMillis(); kotlinx.coroutines.delay(20_000) } }
    val st = remember(tick, on) { app.road.fatigue() }
    ScreenScaffold(tr("هشدار خستگی راننده", "تنبيه تعب السائق", "Driver fatigue alert"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AshCard(borderColor = if (on) Ash.Gold else Ash.Border) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_automobile, 40.dp, if (on) Modifier.goldGlowPulse() else Modifier)
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("من راننده‌ام", "أنا السائق", "I'm the driver"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text(if (on) tr("روشن — سرعت GPS پایش می‌شود", "يعمل — تُراقَب سرعة GPS", "On — GPS speed is watched") else tr("خاموش", "متوقف", "Off"), color = if (on) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Switch(on, { v ->
                        app.road.setDriver(v)
                        if (v && !app.settings.isOn(ir.ashganharam.app.core.Keys.BG_SERVICE, true)) { app.settings.setFlag(ir.ashganharam.app.core.Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }
                        ir.ashganharam.app.service.DriveWatch.sync(context)
                    }, colors = SwitchDefaults.colors(checkedThumbColor = Ash.Bg, checkedTrackColor = Ash.Gold))
                }
                if (on) {
                    val mins = DriveFatigue.drivingMinutes(st, tick)
                    Spacer(Modifier.height(10.dp))
                    Text(if (st.drivingSince == null) tr("هنوز رانندگی پیوسته ثبت نشده.", "لا قيادة متواصلة بعد.", "No continuous driving yet.")
                        else tr("رانندگی پیوسته: ", "قيادة متواصلة: ", "Continuous driving: ") + Geo.faDigits("${mins / 60}:" + "%02d".format(mins % 60)), color = Ash.GoldLight, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(8.dp).clip(RoundedCornerShape(50)).background(Ash.Elevated)) {
                        Box(Modifier.fillMaxWidth((mins / 120f).coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(50)).background(if (mins >= 120) Ash.Red else Ash.Gold))
                    }
                }
            }
            InfoBanner(tr("فقط روی گوشی راننده روشن کنید؛ مسافران هشدار نمی‌گیرند. وقتی سرعت GPS بیش از ۲ ساعت پیوسته بالای ۳۰ کیلومتر در ساعت بماند، اعلان «۱۵ دقیقه استراحت کنید» با صدا و لرزش می‌آید (تا وقتی ادامه دهید، هر ۳۰ دقیقه). توقف ۱۵ دقیقه‌ای شمارش را صفر می‌کند. برای کار در پس‌زمینه، «کار در پس‌زمینه» روشن می‌شود.",
                "فعّله على هاتف السائق فقط. إذا بقيت السرعة فوق ٣٠ كم/س ساعتين متواصلتين يأتي تنبيه «استرح ١٥ دقيقة» بصوت واهتزاز (كل ٣٠ دقيقة ما دمت تقود). التوقف ١٥ دقيقة يصفّر العدّ.",
                "Turn on only on the driver's phone; passengers get no alerts. When GPS speed stays above 30 km/h for 2 hours straight, a «take a 15-minute break» alert sounds and vibrates (every 30 minutes while you keep driving). A 15-minute stop resets the count."), icon = R.drawable.ic3d_alarm_clock)
            Text(tr("منبع ۲ ساعت / ۱۵ دقیقه: توصیهٔ رئیس پلیس راه ایلام در مهران (تسنیم، ۱۳ مرداد ۱۴۰۵) — ", "المصدر: ", "Source: ") + DriveFatigue.SOURCE, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Start)
        }
    }
}
