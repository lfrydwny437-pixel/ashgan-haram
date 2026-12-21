package ir.ashganharam.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.LocalVault
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.pilgrim.*
import ir.ashganharam.app.core.rescue.Hazard
import ir.ashganharam.app.mesh.MeshManager
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun p(v: Any) = Geo.faDigits(v.toString())
private fun latin(s: String) = s.map { c -> if (c in '۰'..'۹') '0' + (c - '۰') else if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")

@Composable
private fun SourceLine(s: Source, extra: String? = null) {
    val context = LocalContext.current
    Text(tr("منبع: ", "المصدر: ", "Source: ") + s.title + " — " + s.date + (extra?.let { " • $it" } ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }, RoundedCornerShape(8.dp)).padding(vertical = 2.dp))
}

@Composable
private fun Unverified() {
    Text(tr("تأییدنشده", "غير مؤكَّد", "Unverified"), color = Color(0xFF1A1206), style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Ash.Gold.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) Ash.Gold else Ash.Surface).pressable(onClick, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(text, color = if (on) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium)
    }
}

private fun dial(c: Context, number: String) = runCatching { c.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse(IranServices.dialUri(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
private fun borderName(id: String) = Borders.CROSSINGS.firstOrNull { it.id == id }?.let { tr("مرز " + it.fa, "منفذ " + it.iraqSide, it.id.replaceFirstChar { c -> c.uppercase() } + " border") } ?: id

/** Hub: border, documents and return (pilgrim problems research, priority 1). */
@Composable
fun BorderHubScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val watch by app.settings.flag(Keys.BORDER_WATCH, false).collectAsState()
    val trip = remember { Borders.tripFrom(app.health.getString("trip")) }
    ScreenScaffold(tr("مرز، مدارک و بازگشت", "الحدود والوثائق والعودة", "Border, papers & return"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (trip != null) TripCard(trip) { nav.go(Route.BorderTrip) }
            AshCard(borderColor = Ash.Gold) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("تماس ۱۲۸ (در عراق)", "اتصل ١٢٨ (في العراق)", "Call 128 (in Iraq)"), { dial(context, "128") }, Modifier.weight(1f))
                    GoldButton(tr("تماس ۱۱۷ (در ایران)", "اتصل ١١٧ (في إيران)", "Call 117 (in Iran)"), { dial(context, "117") }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
            }
            SettingsGroup(tr("مرز و اقامت", "الحدود والإقامة", "Border & stay"), 0) {
                SettingsRow(tr("مهر ورود و شمارش ۳۰ روز", "ختم الدخول وعدّ ٣٠ يومًا", "Entry stamp & 30-day count"), tr("و «از همان مرزی که رفتی برگرد»", "و«عُد من المنفذ نفسه»", "and «return through the same border»"), R.drawable.ic3d_passport_control) { nav.go(Route.BorderTrip) }
                SettingsSwitch(tr("پرسش خودکار در مرز", "سؤال تلقائي عند الحدود", "Ask automatically at the border"), tr("نزدیک مهران، شلمچه، چذابه یا خسروی می‌پرسد «مهر ورود را گرفتی؟»؛ با کار در پس‌زمینه", "قرب المنافذ يسأل «هل خُتم جوازك؟»", "Near Mehran, Shalamcheh, Chazabeh or Khosravi it asks «did you get the entry stamp?»; runs in the background"), watch, R.drawable.ic3d_bell) {
                    app.settings.setFlag(Keys.BORDER_WATCH, it)
                    if (it && !app.settings.isOn(Keys.BG_SERVICE, true)) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }
                    ir.ashganharam.app.service.WalkWatch.sync(context)
                }
                SettingsRow(tr("حالت امن مرز", "الوضع الآمن للحدود", "Border-safe mode"), tr("پنهان کردن مدارک و پیام‌ها با یک لمس", "إخفاء الوثائق والرسائل بلمسة", "Hide documents and messages with one tap"), R.drawable.ic3d_shield) { nav.go(Route.SecurityR) }
                SettingsRow(tr("صف مرز", "طابور الحدود", "Border queue"), tr("گزارش زائرها روی شبکه؛ عمر ۱ ساعت", "بلاغات الزوار على الشبكة؛ ساعة واحدة", "Pilgrims' reports on the network; 1 hour"), R.drawable.ic3d_hourglass) { nav.go(Route.BorderQueueR) }
                SettingsRow(tr("هم‌مسیر بازگشت", "رفيق العودة", "Return companions"), tr("ون یا اتوبوس گروهی به شهر شما", "فان أو حافلة جماعية إلى مدينتك", "Shared van or bus to your city"), R.drawable.ic3d_bus) { nav.go(Route.Rides) }
                SettingsRow(tr("تابلوی خدمات", "لوحة الخدمات", "Service boards"), tr("شارژ گوشی، آب سرد، اسکان در خانهٔ میزبان، داوطلب موکب", "شحن الهاتف، ماء بارد، مبيت عند مضيف، متطوعون", "Phone charging, cold water, host homes, mawkib volunteers"), R.drawable.ic3d_house) { nav.go(Route.ServiceBoardsR) }
                SettingsRow(tr("ماشینم کجاست؟", "أين سيارتي؟", "Where's my car?"), tr("پین پارکینگ مرزی، رسید و سقف هزینه", "مكان الموقف والإيصال وسقف الأجرة", "Border car-park pin, receipt and fee cap"), R.drawable.ic3d_automobile) { nav.go(Route.ParkingR) }
                SettingsRow(tr("هشدار خستگی راننده", "تنبيه تعب السائق", "Driver fatigue alert"), tr("فقط برای راننده: بعد از ۲ ساعت رانندگی پیوسته", "للسائق فقط: بعد ساعتين من القيادة", "Driver only: after 2 hours of continuous driving"), R.drawable.ic3d_alarm_clock) { nav.go(Route.DriverR) }
                SettingsRow(tr("کرایهٔ مصوب و کارت توافق", "الأجرة المعلنة وبطاقة الاتفاق", "Announced fares & agreement card"), tr("جدول ۱۴۰۵ و کارت عربی پیش از سوار شدن", "جدول ١٤٠٥ وبطاقة عربية قبل الركوب", "1405 table and an Arabic card before boarding"), R.drawable.ic3d_banknote) { nav.go(Route.Fares) }
            }
            SettingsGroup(tr("مدارک و کمک", "الوثائق والمساعدة", "Papers & help"), 1) {
                SettingsRow(tr("خدمات ایران در عراق", "خدمات إيران في العراق", "Iranian services in Iraq"), tr("۱۲۸، ۱۱۷، سفارت و کنسولگری‌ها", "١٢٨، ١١٧، السفارة والقنصليات", "128, 117, embassy and consulates"), R.drawable.ic3d_telephone_receiver) { nav.go(Route.IranServicesR) }
                SettingsRow(tr("کاروان من و «رها شده‌ام»", "قافلتي و«تُركت»", "My caravan & «abandoned»"), tr("مجوز، قرارداد، تلفن مدیر، نشانی هتل", "الترخيص والعقد وهاتف المدير وعنوان الفندق", "Licence, contract, manager's phone, hotel address"), R.drawable.ic3d_clipboard) { nav.go(Route.MyCaravanR) }
                SettingsRow(tr("برچسب QR کوله و چمدان", "ملصق QR للحقيبة", "Luggage QR tag"), tr("یابنده با اسکن، پیام خصوصی می‌فرستد", "من يجدها يرسل رسالة خاصة بالمسح", "A finder scans it and sends you a private message"), R.drawable.ic3d_luggage) { nav.go(Route.BagTagR) }
                SettingsRow(tr("گذرنامه‌ام گم شد", "فقدت جوازي", "I lost my passport"), tr("پروندهٔ برگهٔ عبور و سه قدم", "ملف ورقة العبور وثلاث خطوات", "Travel-pass file and three steps"), R.drawable.ic3d_identification_card) { nav.go(Route.PassportLost) }
                SettingsRow(tr("کارت دارو", "بطاقة الدواء", "Medication card"), tr("کارت عربی برای داروخانه و هشدار داروی ممنوع", "بطاقة عربية للصيدلية وتحذير الأدوية الممنوعة", "Arabic card for pharmacies and the banned-drug warning"), R.drawable.ic3d_pill) { nav.go(Route.Meds) }
            }
        }
    }
}

@Composable
private fun TripCard(t: Borders.Trip, onClick: () -> Unit) {
    val now = System.currentTimeMillis()
    val day = Borders.dayOfStay(t, now)
    AshCard(Modifier.pressable(onClick, RoundedCornerShape(24.dp)), borderColor = if (Borders.mustWarn(t, now)) Ash.Red else Ash.Gold.copy(alpha = 0.6f)) {
        Text(tr("روز ", "اليوم ", "Day ") + p(day) + tr(" از ۳۰ اقامت", " من ٣٠ للإقامة", " of 30 of your stay"), color = if (Borders.mustWarn(t, now)) Ash.Red else Ash.GoldLight, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(tr("برای بازگشت: ", "للعودة: ", "To return: ") + borderName(t.border) + (if (!t.stamped) tr(" • مهر ورود ثبت نشده!", " • لم يُسجَّل ختم الدخول!", " • entry stamp not recorded!") else ""), color = Ash.Cream)
    }
}

/** N1 */
@Composable
fun IranServicesScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    ScreenScaffold(tr("خدمات ایران در عراق", "خدمات إيران في العراق", "Iranian services in Iraq"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AshCard(borderColor = Ash.Gold) {
                Text(Geo.faDigits("128"), color = Ash.GoldLight, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text(tr("سامانهٔ تلفنی رایگان وزارت امور خارجه در عراق؛ بدون پیش‌شماره، به فارسی یا عربی. بیشتر برای موارد اضطراری.", "خط مجاني لوزارة الخارجية الإيرانية في العراق؛ دون رمز، بالفارسية أو العربية. للطوارئ أساسًا.", "Free line of Iran's foreign ministry in Iraq; no prefix, Persian or Arabic. Mainly for emergencies."), color = Ash.Cream)
                SourceLine(IranServices.SRC_128)
                GoldButton(tr("شماره‌گیری ۱۲۸", "اتصل بـ ١٢٨", "Call 128"), { dial(context, "128") }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            AshCard {
                Text(Geo.faDigits("117"), color = Ash.GoldLight, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(tr("پاسخ‌گویی ستاد مرکزی اربعین در ایران (راهنمایی و انتقاد؛ مثلاً گرفتن بیش از ۶۰ هزار تومان برای ۲۴ ساعت پارکینگ مرزی).", "خط مقر الأربعين في إيران.", "Arbaeen HQ line in Iran (guidance and complaints, e.g. border parking above 60,000 toman per 24 h)."), color = Ash.Cream)
                SourceLine(IranServices.SRC_117)
                GoldButton(tr("شماره‌گیری ۱۱۷", "اتصل بـ ١١٧", "Call 117"), { dial(context, "117") }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight)
            }
            InfoBanner(tr("در ایام اربعین دفترهای موقت کنسولی شبانه‌روزی در ", "في أيام الأربعين مكاتب قنصلية مؤقتة على مدار الساعة في ", "During Arbaeen, 24-hour temporary consular offices are in ") + IranServices.ARBAEEN_OFFICES_FA.joinToString("، ") +
                tr(" هستند؛ برای گم شدن گذرنامه لازم نیست به سفارت یا سرکنسولگری بروید.", "؛ لفقدان الجواز لا داعي للذهاب إلى السفارة.", "; for a lost passport you need not go to the embassy or a consulate."))
            SourceLine(IranServices.SRC_128)
            Text(tr("سفارت و سرکنسولگری‌ها (در طول سال)", "السفارة والقنصليات (طوال العام)", "Embassy and consulates (all year)"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
            IranServices.OFFICES.forEach { o ->
                AshCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(o.fa, o.ar, o.en), color = Ash.GoldLight, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (o.address != null || o.lat != null) Unverified()
                    }
                    o.address?.let { Text(tr("نشانی: ", "العنوان: ", "Address: ") + it, color = Ash.Cream, style = MaterialTheme.typography.bodySmall) }
                    o.phone?.let { Text(tr("تلفن: ", "الهاتف: ", "Phone: ") + it, color = Ash.Cream, style = MaterialTheme.typography.bodySmall) }
                    if (o.address != null || o.phone != null) SourceLine(IranServices.SRC_ADDR, tr("ممکن است تغییر کرده باشد", "قد يكون تغيّر", "may have changed"))
                    if (o.lat != null && o.lon != null) {
                        Text(tr("مکان روی نقشه از ", "الموقع من ", "Map position from ") + IranServices.OSM + " (" + o.osmRef + ")", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        GoldButton(tr("مسیر پیاده", "مسار المشي", "Walking route"), { nav.go(Route.MapR(lat = o.lat, lon = o.lon, routeTo = true, label = tr(o.fa, o.ar, o.en))) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight)
                    } else Text(tr("مکان دقیق روی نقشه نیست؛ از ۱۲۸ بپرسید.", "الموقع الدقيق غير متاح؛ اسأل ١٢٨.", "No exact map position; ask 128."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** N2: lost passport — a ready file for the travel pass (برگهٔ عبور). Encrypted at rest; screenshots blocked. */
@Composable
fun PassportLostScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        val w = (context as? Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val saved = remember { app.health.getString("passdoss")?.let { s -> LocalVault.open(s)?.let { runCatching { JSONObject(String(it)) }.getOrNull() } } ?: JSONObject() }
    var no by remember { mutableStateOf(saved.optString("no")) }
    var samah by remember { mutableStateOf(saved.optString("sm")) }
    var phone by remember { mutableStateOf(saved.optString("ph")) }
    var name by remember { mutableStateOf(saved.optString("nm").ifBlank { app.profile.name }) }
    var expiry by remember { mutableStateOf(saved.optString("ex")) }
    var passDoc by remember { mutableStateOf(saved.optString("pd").ifBlank { null }) }
    var photoDoc by remember { mutableStateOf(saved.optString("fd").ifBlank { null }) }
    var full by remember { mutableStateOf(false) }
    val docs by app.docs.docs.collectAsState()
    fun save() {
        val o = JSONObject().put("no", no.trim()).put("sm", samah.trim()).put("ph", phone.trim()).put("nm", name.trim()).put("ex", expiry.trim()).put("pd", passDoc ?: "").put("fd", photoDoc ?: "")
        app.health.putString("passdoss", LocalVault.seal(o.toString().toByteArray()))
    }
    var target by remember { mutableStateOf("pd") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val d = withContext(Dispatchers.IO) { runCatching {
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
                val sc = minOf(1f, 1600f / maxOf(bmp.width, bmp.height))
                val s = if (sc < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt(), (bmp.height * sc).toInt(), true) else bmp
                val out = java.io.ByteArrayOutputStream(); s.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                app.docs.add(if (target == "pd") tr("صفحهٔ اول گذرنامه", "صفحة الجواز الأولى", "Passport first page") else tr("عکس ۳×۴", "صورة ٣×٤", "3×4 photo"), if (target == "pd") "passport" else "other", "", out.toByteArray())
            }.getOrNull() }
            if (d != null) { if (target == "pd") passDoc = d.id else photoDoc = d.id; save() }
        }
    }
    if (full) { PassportFullCard(app, name, no, samah, phone, passDoc, photoDoc) { full = false }; return }
    ScreenScaffold(tr("گذرنامه‌ام گم شد", "فقدت جوازي", "I lost my passport"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AshCard(borderColor = Ash.Gold) {
                Text(tr("سه قدم", "ثلاث خطوات", "Three steps"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Text(tr("۱. با ۱۲۸ تماس بگیرید (رایگان، فارسی).", "١. اتصل بـ ١٢٨ (مجاني).", "1. Call 128 (free, Persian)."), color = Ash.Cream)
                Text(tr("۲. به دفتر کنسولی بروید؛ در اربعین دفترهای موقت در کربلا، نجف، کاظمین، سامرا و پایانه‌های مرزی هستند.", "٢. اذهب إلى المكتب القنصلي؛ في الأربعين مكاتب مؤقتة في كربلاء والنجف والكاظمية وسامراء والمنافذ.", "2. Go to a consular office; during Arbaeen there are temporary ones in Karbala, Najaf, Kadhimiya, Samarra and the border terminals."), color = Ash.Cream)
                Text(tr("۳. برگهٔ عبور با عکس می‌گیرید؛ بدون گذرنامه یا برگهٔ عبور نمی‌شود برگشت.", "٣. تحصل على ورقة عبور بصورة؛ لا عودة دون جواز أو ورقة عبور.", "3. You get a travel pass with a photo; you cannot return without a passport or a travel pass."), color = Ash.Cream)
                SourceLine(IranServices.SRC_128); SourceLine(IranServices.SRC_ADDR)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldButton(tr("تماس ۱۲۸", "اتصل ١٢٨", "Call 128"), { dial(context, "128") }, Modifier.weight(1f))
                    GoldButton(tr("کنسولگری‌ها", "القنصليات", "Consulates"), { nav.go(Route.IranServicesR) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
            }
            AshCard(Modifier.animateContentSize()) {
                Text(tr("پرونده (پیش از گم شدن پر کنید)", "الملف (املأه قبل الفقدان)", "File (fill it in before anything is lost)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Text(tr("رمزنگاری‌شده روی همین گوشی؛ از این صفحه عکس صفحه گرفته نمی‌شود.", "مشفّر على هذا الهاتف؛ لا لقطات شاشة.", "Encrypted on this phone; no screenshots here."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp)); AshField(name, { name = it.take(60); save() }, tr("نام و نام خانوادگی", "الاسم الكامل", "Full name"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(no, { no = it.take(20); save() }, tr("شمارهٔ گذرنامه", "رقم الجواز", "Passport number"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(samah, { samah = it.take(30); save() }, tr("کد رهگیری سماح", "رمز تتبع سماح", "Samah tracking code"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(phone, { phone = it.take(20); save() }, tr("شمارهٔ تماس", "رقم الهاتف", "Phone number"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
                Spacer(Modifier.height(6.dp)); AshField(expiry, { expiry = latin(it).take(10); save() }, tr("انقضای گذرنامه 2027-05-30", "انتهاء الجواز 2027-05-30", "Passport expiry 2027-05-30"), singleLine = true)
                Borders.passportOk(expiry, System.currentTimeMillis())?.let { ok ->
                    IconText(if (ok) R.drawable.ic3d_check_mark_button else R.drawable.ic3d_warning, if (ok) tr("دست‌کم ۶ ماه اعتبار دارد.", "صالح ٦ أشهر على الأقل.", "Valid for at least 6 months.") else tr("کمتر از ۶ ماه اعتبار دارد؛ پیش از سفر تعویض کنید.", "صلاحيته أقل من ٦ أشهر؛ جدّده قبل السفر.", "Less than 6 months left; renew before travelling."), color = if (ok) Ash.Green else Ash.Red, style = MaterialTheme.typography.labelMedium, iconSize = 18.dp)
                    SourceLine(Borders.SRC_PASSPORT)
                }
                DocChooser(tr("عکس صفحهٔ اول گذرنامه", "صورة صفحة الجواز الأولى", "Passport first-page photo"), passDoc, docs, { passDoc = it; save() }) { target = "pd"; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                DocChooser(tr("عکس ۳×۴", "صورة ٣×٤", "3×4 photo"), photoDoc, docs, { photoDoc = it; save() }) { target = "fd"; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                InfoBanner(tr("ستاد اربعین: شناسنامه و کارت ملی را همراه نبرید تا گم نشوند.", "مقر الأربعين: لا تحمل شهادة الميلاد والبطاقة الوطنية.", "Arbaeen HQ: do not carry your birth certificate or national card, so they cannot be lost."))
                SourceLine(IranServices.SRC_128)
            }
            GoldButton(tr("نمایش تمام‌صفحه برای مأمور کنسولی", "عرض بملء الشاشة للموظف القنصلي", "Full screen for the consular officer"), { full = true }, Modifier.fillMaxWidth(), enabled = no.isNotBlank() || passDoc != null)
            GoldButton(tr("خروجی PDF برای چاپ", "تصدير PDF للطباعة", "Export PDF to print"), { scope.launch(Dispatchers.IO) { passportPdf(context, app, name, no, samah, phone, passDoc, photoDoc) } }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight, enabled = no.isNotBlank() || passDoc != null)
        }
    }
}

@Composable
private fun DocChooser(label: String, current: String?, docs: List<ir.ashganharam.app.core.health.DocVault.Doc>, onPick: (String?) -> Unit, onNew: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label + ": " + (docs.firstOrNull { it.id == current }?.title ?: tr("انتخاب نشده", "غير محدد", "none")), color = Ash.Cream, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Pill(tr("از کیف مدارک", "من المحفظة", "From wallet"), open) { open = !open }
            Spacer(Modifier.width(4.dp))
            Pill(tr("عکس تازه", "صورة جديدة", "New photo"), false, onNew)
        }
        if (open) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (docs.isEmpty()) Text(tr("کیف مدارک خالی است.", "المحفظة فارغة.", "The wallet is empty."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            docs.forEach { d -> Pill(d.title, d.id == current) { onPick(d.id); open = false } }
        }
    }
}

@Composable
private fun PassportFullCard(app: AshganApplication, name: String, no: String, samah: String, phone: String, passDoc: String?, photoDoc: String?, onClose: () -> Unit) {
    val pass = remember(passDoc) { passDoc?.let { app.docs.read(it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    val photo = remember(photoDoc) { photoDoc?.let { app.docs.read(it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState()).pressable(onClose, RoundedCornerShape(0.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("طلب ورقة عبور — جواز سفر مفقود / درخواست برگهٔ عبور — گذرنامهٔ مفقود", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row {
            photo?.let { Image(it.asImageBitmap(), null, Modifier.size(90.dp, 120.dp)); Spacer(Modifier.width(12.dp)) }
            Column {
                Text("الاسم / نام: $name", color = Color.Black, fontSize = 18.sp)
                Text("رقم الجواز / شمارهٔ گذرنامه: " + latin(no), color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                if (samah.isNotBlank()) Text("سماح: " + latin(samah), color = Color.Black, fontSize = 18.sp)
                if (phone.isNotBlank()) Text("الهاتف / تلفن: " + latin(phone), color = Color.Black, fontSize = 18.sp)
            }
        }
        pass?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth()) }
        Text(tr("برای بستن لمس کنید", "المس للإغلاق", "Tap to close"), color = Color.Gray, fontSize = 12.sp)
    }
}

private fun passportPdf(c: Context, app: AshganApplication, name: String, no: String, samah: String, phone: String, passDoc: String?, photoDoc: String?) = runCatching {
    val doc = PdfDocument()
    val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val cv = page.canvas
    val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; color = 0xFF000000.toInt(); textAlign = Paint.Align.RIGHT; isFakeBoldText = true }
    val b = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f; color = 0xFF111111.toInt(); textAlign = Paint.Align.RIGHT }
    var y = 50f
    cv.drawText("درخواست برگهٔ عبور — گذرنامهٔ مفقود / طلب ورقة عبور", 555f, y, t); y += 30
    listOf("نام / الاسم: $name", "شمارهٔ گذرنامه / رقم الجواز: ${latin(no)}", "سماح: ${latin(samah)}", "تلفن / الهاتف: ${latin(phone)}").forEach { cv.drawText(it, 555f, y, b); y += 22 }
    photoDoc?.let { app.docs.read(it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { bm -> cv.drawBitmap(bm, null, android.graphics.RectF(40f, 40f, 130f, 160f), null) }
    y += 10
    passDoc?.let { app.docs.read(it) }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { bm ->
        val w = 515f; val h = minOf(842f - y - 40f, w * bm.height / bm.width); val ww = h * bm.width / bm.height
        cv.drawBitmap(bm, null, android.graphics.RectF(555f - ww, y, 555f, y + h), null)
    }
    doc.finishPage(page)
    val f = java.io.File(java.io.File(c.cacheDir, "exports").apply { mkdirs() }, "travel-pass.pdf")
    f.outputStream().use { doc.writeTo(it) }; doc.close()
    val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
    c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** N3: entry stamp, 30-day stay, return border. */
@Composable
fun BorderTripScreen(app: AshganApplication, onBack: () -> Unit) {
    var trip by remember { mutableStateOf(Borders.tripFrom(app.health.getString("trip"))) }
    val pending = remember { app.health.getString("border_pending") }
    var border by remember { mutableStateOf(trip?.border ?: pending?.substringAfter(':') ?: Borders.CROSSINGS.first().id) }
    var daysAgo by remember { mutableStateOf(0) }
    fun save(t: Borders.Trip?) { trip = t; app.health.putString("trip", t?.let { Borders.tripToJson(it) }); app.health.putString("border_pending", null) }
    ScreenScaffold(tr("مهر ورود و ۳۰ روز", "ختم الدخول و٣٠ يومًا", "Entry stamp & 30 days"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("ستاد اربعین: نبود مهر ورود در گذرنامه یعنی ورود غیرقانونی. با مهر ورود تا یک ماه می‌توانید در عراق بمانید.", "مقر الأربعين: عدم ختم الدخول يعني دخولًا غير قانوني. مع الختم يمكنك البقاء شهرًا.", "Arbaeen HQ: no entry stamp means illegal entry. With the stamp you may stay up to one month."), Ash.Red)
            SourceLine(Borders.SRC_STAMP); SourceLine(Borders.SRC_STAY)
            val t = trip
            if (pending?.startsWith("exit") == true && t != null) AshCard(borderColor = Ash.Gold) {
                Text(tr("در مرز بازگشت هستید؟", "هل أنت عند منفذ العودة؟", "At the border on your way back?"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Text(tr("مهر خروج را هم بگیرید. سفر بسته شود؟", "احصل على ختم الخروج. هل نغلق الرحلة؟", "Get the exit stamp too. Close the trip?"), color = Ash.Cream)
                GoldButton(tr("بله، برگشتم", "نعم، عدت", "Yes, I'm back"), { save(null) }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            if (t != null) {
                TripCard(t) {}
                if (!t.stamped) GoldButton(tr("مهر ورود را گرفتم", "حصلت على ختم الدخول", "I got the entry stamp"), { save(t.copy(stamped = true)) }, Modifier.fillMaxWidth())
                InfoBanner(tr("از همان مرزی برگردید که رفتید (", "عُد من المنفذ الذي دخلت منه (", "Return through the border you came in by (") + borderName(t.border) +
                    tr("). در ۱۴۰۳ کمبود اتوبوس مهران به این دلیل بود که بسیاری از مرز دیگری برگشتند.", "). في ١٤٠٣ نقصت الحافلات في مهران لأن كثيرين عادوا من منفذ آخر.", "). In 1403 Mehran ran short of buses because many returned by another border."))
                SourceLine(Source("خبرگزاری مهر", "https://www.mehrnews.com/news/6208507/", "۶ شهریور ۱۴۰۳"), tr("از پژوهش؛ تأییدنشده", "من البحث؛ غير مؤكد", "from research; unverified"))
                GoldButton(tr("سفر تمام شد (برگشتم)", "انتهت الرحلة", "Trip over (I'm back)"), { save(null) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            } else AshCard {
                Text(tr("ثبت ورود به عراق", "تسجيل الدخول إلى العراق", "Record entering Iraq"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Borders.CROSSINGS.forEach { c -> Pill(c.fa + " / " + c.iraqSide, border == c.id) { border = c.id } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to tr("امروز", "اليوم", "Today"), 1 to tr("دیروز", "أمس", "Yesterday"), 2 to tr("۲ روز پیش", "قبل يومين", "2 days ago"), 3 to tr("۳ روز پیش", "قبل ٣ أيام", "3 days ago")).forEach { (d, l) -> Pill(l, daysAgo == d) { daysAgo = d } }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldButton(tr("مهر ورود خورد ✓", "خُتم الدخول ✓", "Stamped ✓"), { save(Borders.Trip(System.currentTimeMillis() - daysAgo * 86_400_000L, border, true)) }, Modifier.weight(1f))
                    GoldButton(tr("مهر نخورد", "لم يُختم", "Not stamped"), { save(Borders.Trip(System.currentTimeMillis() - daysAgo * 86_400_000L, border, false)) }, Modifier.weight(1f), color = Ash.Red, textColor = Color.White)
                }
                Text(tr("اگر مهر نخورده، همان‌جا از مأمور مرزی عراق بخواهید؛ در غیر این صورت با ۱۲۸ تماس بگیرید.", "إن لم يُختم فاطلب من موظف الحدود العراقي فورًا؛ وإلا اتصل بـ ١٢٨.", "If not stamped, ask the Iraqi border officer right there; otherwise call 128."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            Text(tr("مرزها از OpenStreetMap؛ تشخیص خودکار در شعاع ۸ کیلومتر.", "المنافذ من OpenStreetMap؛ الكشف ضمن ٨ كم.", "Crossings from OpenStreetMap; automatic detection within 8 km."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** N4 */
@Composable
fun FaresScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val table = remember { runCatching { context.assets.open("pilgrim/fares.json").bufferedReader().use { it.readText() } }.getOrNull()?.let { Fares.parse(it) } }
    var paid by remember { mutableStateOf(Fares.paidFrom(app.health.getString("fares_paid"))) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("car") }
    var card by remember { mutableStateOf<Int?>(null) }
    val vlabel = mapOf("car" to tr("سواری", "سيارة", "Car"), "van" to tr("ون", "فان", "Van"), "bus" to tr("اتوبوس", "حافلة", "Bus"))
    card?.let { a ->
        val w = (context as? Activity)?.window
        DisposableEffect(Unit) { w?.let { val lp = it.attributes; lp.screenBrightness = 1f; it.attributes = lp }; onDispose { w?.let { val lp = it.attributes; lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; it.attributes = lp } } }
        Column(Modifier.fillMaxSize().background(Color.White).pressable({ card = null }, RoundedCornerShape(0.dp)).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("الأجرة المتفق عليها", color = Color.Black, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(Fares.arabicDigits(a), color = Color.Black, fontSize = 72.sp, fontWeight = FontWeight.Bold)
            Text("دينار عراقي — للشخص الواحد", color = Color.Black, fontSize = 24.sp)
            if (from.isNotBlank() || to.isNotBlank()) Text((if (from.isNotBlank()) "من $from " else "") + (if (to.isNotBlank()) "إلى $to" else ""), color = Color.Black, fontSize = 24.sp, textAlign = TextAlign.Center)
            Text("نتفق قبل الركوب، رجاءً", color = Color.DarkGray, fontSize = 20.sp)
            Spacer(Modifier.height(20.dp)); Text(tr("برای بستن لمس کنید", "المس للإغلاق", "Tap to close"), color = Color.Gray, fontSize = 12.sp)
        }
        return
    }
    ScreenScaffold(tr("کرایهٔ مصوب", "الأجرة المعلنة", "Announced fares"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (table == null) InfoBanner(tr("جدول کرایه باز نشد.", "تعذّر فتح الجدول.", "The fare table could not be opened."), Ash.Red)
            table?.let { t ->
                AshCard {
                    Text(t.title, color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    Text(tr("نرخ اعلام‌شده، نه تضمین.", "سعر معلن، لا ضمان.", "Announced rate, not a guarantee."), color = Ash.Red, style = MaterialTheme.typography.labelMedium)
                    t.routes.forEach { r ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(Ash.Surface).pressable({ from = r.from; to = r.to }, RoundedCornerShape(12.dp)).padding(8.dp)) {
                            Text(r.from + " ← " + r.to, color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(listOf("car" to r.car, "van" to r.van, "bus" to r.bus).joinToString(" • ") { (k, v) -> vlabel[k] + " " + p("%,d".format(v.first)) + "–" + p("%,d".format(v.last)) }, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    SourceLine(t.source)
                }
            }
            AshCard {
                Text(tr("کارت توافق کرایه به عربی", "بطاقة اتفاق الأجرة", "Arabic fare-agreement card"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Text(tr("پیش از سوار شدن نشان دهید؛ صفحه با نور کامل باز می‌شود.", "اعرضها قبل الركوب؛ تُفتح بسطوع كامل.", "Show it before boarding; it opens at full brightness."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AshField(from, { from = it.take(40) }, tr("از", "من", "From"), Modifier.weight(1f), singleLine = true)
                    AshField(to, { to = it.take(40) }, tr("به", "إلى", "To"), Modifier.weight(1f), singleLine = true)
                }
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { vlabel.forEach { (k, l) -> Pill(l, vehicle == k) { vehicle = k } } }
                AshField(amount, { amount = latin(it).filter(Char::isDigit).take(7) }, tr("مبلغ توافقی (دینار)", "المبلغ المتفق عليه (دينار)", "Agreed amount (dinar)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                val a = amount.toIntOrNull()
                val route = table?.routes?.firstOrNull { from.contains(it.from.removePrefix("مرز ").trim()) && to.contains(it.to) }
                if (a != null && route != null) {
                    val range = when (vehicle) { "van" -> route.van; "bus" -> route.bus; else -> route.car }
                    val cmp = Fares.compare(a, range)
                    Text(when (cmp) { 0 -> tr("در محدودهٔ اعلام‌شده است.", "ضمن السعر المعلن.", "Within the announced range."); -1 -> tr("کمتر از نرخ اعلام‌شده.", "أقل من المعلن.", "Below the announced range."); 1 -> tr("بیشتر از نرخ اعلام‌شده است.", "أعلى من المعلن.", "Above the announced range."); else -> tr("خیلی بیشتر از نرخ اعلام‌شده است (بیش از ۱٫۵ برابر).", "أعلى بكثير من المعلن.", "Far above the announced range (over 1.5×).") },
                        color = if (cmp <= 0) Ash.Green else Ash.Red, style = MaterialTheme.typography.labelMedium)
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldButton(tr("نمایش کارت", "اعرض البطاقة", "Show card"), { card = a }, Modifier.weight(1f), enabled = a != null && a > 0)
                    GoldButton(tr("ثبت پرداخت", "سجّل الدفع", "Log payment"), {
                        paid = (paid + Fares.Paid(System.currentTimeMillis(), from.trim(), to.trim(), vehicle, a!!)).takeLast(200); app.health.putString("fares_paid", Fares.paidToJson(paid)); amount = ""
                    }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight, enabled = a != null && a > 0)
                }
            }
            if (paid.isNotEmpty()) AshCard {
                Text(tr("کرایه‌های پرداختی من", "أجوري المدفوعة", "Fares I paid"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                paid.reversed().take(30).forEach { x ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(listOf(x.from, x.to).filter { it.isNotBlank() }.joinToString(" ← ").ifBlank { "—" } + " • " + vlabel[x.vehicle], color = Ash.Cream, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(p("%,d".format(x.amount)), color = Ash.GoldLight)
                        Text("×", color = Ash.Muted, modifier = Modifier.clip(CircleShape).pressable({ paid = paid - x; app.health.putString("fares_paid", Fares.paidToJson(paid)) }, CircleShape).padding(8.dp))
                    }
                }
                Text(tr("مجموع: ", "المجموع: ", "Total: ") + p("%,d".format(paid.sumOf { it.amount })) + tr(" دینار", " دينار", " dinar"), color = Ash.Cream, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** N5 */
@Composable
fun BorderQueueScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reports by app.rescue.flow(MeshManager.BORDER_Q).collectAsState(initial = emptyList())
    val votes by app.rescue.flow(MeshManager.HAZARD_VOTE).collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    var border by remember { mutableStateOf(Borders.CROSSINGS.first().id) }
    var side by remember { mutableStateOf("out") }
    var wait by remember { mutableStateOf(60) }
    var note by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch(Dispatchers.Default) { photo = ir.ashganharam.app.core.ImageUtils.decodeUri(context, uri, 600)?.let { ir.ashganharam.app.core.ImageUtils.b64(ir.ashganharam.app.core.ImageUtils.webpUnder(ir.ashganharam.app.core.ImageUtils.squareCrop(it, 160), 8_500, 70)) } }
    }
    val me = ir.ashganharam.app.mesh.MeshIdentity.senderKeyId
    ScreenScaffold(tr("صف مرز", "طابور الحدود", "Border queue"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("گزارش زائرها، امضاشده و با عمر ۱ ساعت؛ «هنوز همین‌طور است» یا «دیگر نه» دیگران اعتبار را بالا یا پایین می‌برد. تأییدنشده.", "بلاغات الزوار موقّعة لساعة؛ تأكيد الآخرين أو نفيهم يغيّر المصداقية. غير مؤكدة.", "Pilgrims' reports, signed, live 1 hour; others' «still so» or «not any more» changes credibility. Unverified."))
            AshCard(Modifier.animateContentSize()) {
                Text(tr("گزارش تازه", "بلاغ جديد", "New report"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Borders.CROSSINGS.forEach { c -> Pill(c.fa, border == c.id) { border = c.id } } }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(tr("خروج از ایران", "الخروج من إيران", "Leaving Iran"), side == "out") { side = "out" }
                    Pill(tr("بازگشت به ایران", "العودة إلى إيران", "Back to Iran"), side == "in") { side = "in" }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 60, 120, 180, 300).forEach { m -> Pill(if (m < 60) p(m) + tr(" دقیقه", " دقيقة", " min") else p(m / 60) + tr(" ساعت", " ساعة", " h"), wait == m) { wait = m } }
                }
                AshField(note, { note = it.take(200) }, tr("توضیح (مثلاً: گیت‌های زرباطیه)", "ملاحظة", "Note (e.g. Zurbatiyah gates)"))
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoldButton(if (photo == null) tr("عکس کوچک (اختیاری)", "صورة صغيرة (اختياري)", "Small photo (optional)") else tr("عکس ✓", "صورة ✓", "Photo ✓"), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    GoldButton(tr("ارسال", "إرسال", "Send"), { scope.launch { app.rescue.reportBorderQueue(border, side, wait, note.trim(), photo); note = ""; photo = null; msg = tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓") } }, Modifier.weight(1f))
                }
                msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }
            }
            if (reports.isEmpty()) EmptyState(R.drawable.ic3d_hourglass, tr("گزارشی در این یک ساعت نیست", "لا بلاغات في الساعة الأخيرة", "No reports in the last hour"), tr("گزارش‌ها از گوشی به گوشی می‌رسند.", "تصل البلاغات من هاتف لآخر.", "Reports travel phone to phone."))
            reports.filter { it.senderKeyId !in blocked }.forEach { r ->
                val x = runCatching { JSONObject(r.extra ?: "{}") }.getOrDefault(JSONObject())
                val vs = votes.filter { it.refId == r.messageId }.mapNotNull { v -> runCatching { JSONObject(v.extra ?: "{}") }.getOrNull()?.let { Hazard.Vote(v.senderKeyId, it.optBoolean("up"), v.createdAtMs) } }
                val (st, ud) = Hazard.state(r.senderKeyId, vs)
                if (st == Hazard.State.FADED) return@forEach
                AshCard(borderColor = if (st == Hazard.State.CONFIRMED) Ash.Gold else Ash.Border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        x.optString("ph").takeIf { it.isNotBlank() }?.let { b -> remember(b) { runCatching { android.util.Base64.decode(b, android.util.Base64.NO_WRAP).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull() }?.let { Image(it.asImageBitmap(), null, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))); Spacer(Modifier.width(10.dp)) } }
                        Column(Modifier.weight(1f)) {
                            Text(borderName(x.optString("b")) + " • " + if (x.optString("sd") == "in") tr("بازگشت", "العودة", "return") else tr("خروج", "الخروج", "leaving"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                            val w = x.optInt("w"); Text(tr("انتظار حدود ", "انتظار نحو ", "About ") + (if (w < 60) p(w) + tr(" دقیقه", " دقيقة", " min") else p("%.1f".format(w / 60.0)) + tr(" ساعت", " ساعة", " h")), color = Ash.Cream, fontSize = 18.sp)
                            x.optString("note").takeIf { it.isNotBlank() }?.let { Text(it, color = Ash.Cream, style = MaterialTheme.typography.bodySmall) }
                            Text(agoLabel(r.createdAtMs) + " • ✓" + p(ud.first) + " ✗" + p(ud.second), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (r.senderKeyId != me) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GoldButton(tr("هنوز همین‌طور است", "ما زال كذلك", "Still so"), { scope.launch { app.rescue.vote(r.messageId, true) } }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                        GoldButton(tr("دیگر نه", "لم يعد", "Not any more"), { scope.launch { app.rescue.vote(r.messageId, false) } }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Cream)
                    }
                }
            }
        }
    }
}

/** N6 */
@Composable
fun RidesScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val rides by app.rescue.flow(MeshManager.RIDE).collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("van") }
    var seats by remember { mutableStateOf("") }
    var fare by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf(2) }
    var note by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("") }
    var form by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val me = ir.ashganharam.app.mesh.MeshIdentity.senderKeyId
    val vlabel = mapOf("car" to tr("سواری", "سيارة", "Car"), "van" to tr("ون", "فان", "Van"), "bus" to tr("اتوبوس", "حافلة", "Bus"))
    ScreenScaffold(tr("هم‌مسیر بازگشت", "رفيق العودة", "Return companions"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("تأییدنشده؛ پیش از پرداخت مدارک راننده را ببینید. پرداخت درون برنامه وجود ندارد و تماس فقط با پیام خصوصی است. آگهی‌ها ۶ ساعت می‌مانند.", "غير مؤكد؛ تحقق من وثائق السائق قبل الدفع. لا دفع داخل التطبيق والتواصل برسالة خاصة فقط. تبقى الإعلانات ٦ ساعات.", "Unverified; check the driver's papers before paying. No payments in the app; contact is by private message only. Offers last 6 hours."), Ash.Red)
            AshField(filter, { filter = it.take(40) }, tr("جست‌وجوی شهر یا استان مقصد", "ابحث عن مدينة الوجهة", "Search destination city or province"), singleLine = true)
            GoldButton(if (form) tr("بستن", "إغلاق", "Close") else tr("آگهی تازه (جای خالی دارم)", "إعلان جديد (لدي مقاعد)", "New offer (I have seats)"), { form = !form }, Modifier.fillMaxWidth(), color = if (form) Ash.Elevated else Ash.Gold, textColor = if (form) Ash.Cream else Color(0xFF1A1206))
            if (form) AshCard(Modifier.animateContentSize()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AshField(from, { from = it.take(60) }, tr("مبدأ (مرز یا شهر)", "من (منفذ أو مدينة)", "From (border or city)"), Modifier.weight(1f), singleLine = true)
                    AshField(to, { to = it.take(60) }, tr("مقصد (استان یا شهر)", "إلى (محافظة أو مدينة)", "To (province or city)"), Modifier.weight(1f), singleLine = true)
                }
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { vlabel.forEach { (k, l) -> Pill(l, vehicle == k) { vehicle = k } } }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AshField(seats, { seats = latin(it).filter(Char::isDigit).take(2) }, tr("صندلی خالی", "مقاعد فارغة", "Empty seats"), Modifier.weight(1f), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    AshField(fare, { fare = latin(it).filter(Char::isDigit).take(9) }, tr("کرایهٔ پیشنهادی هر نفر (تومان)", "الأجرة المقترحة (تومان)", "Suggested fare per person (toman)"), Modifier.weight(1f), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 4, 6, 12).forEach { h -> Pill(tr("حرکت ", "انطلاق بعد ", "Leaves in ") + p(h) + tr(" ساعت دیگر", " ساعة", " h"), hours == h) { hours = h } }
                }
                AshField(note, { note = it.take(200) }, tr("توضیح (محل سوار شدن، ...)", "ملاحظة", "Note (pick-up point, ...)"))
                val s = seats.toIntOrNull(); val f = fare.toIntOrNull()
                GoldButton(tr("انتشار", "نشر", "Publish"), {
                    scope.launch { app.rescue.offerRide(from, to, vehicle, s!!, f ?: 0, System.currentTimeMillis() + hours * 3600_000L, note.trim()); form = false; from = ""; to = ""; seats = ""; fare = ""; note = ""; msg = tr("آگهی منتشر شد ✓", "نُشر ✓", "Published ✓") }
                }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = from.trim().length >= 2 && to.trim().length >= 2 && s != null && s in 1..60)
            }
            msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }
            val shown = rides.filter { it.senderKeyId !in blocked }.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { r to it } }
                .filter { (_, x) -> filter.isBlank() || x.optString("to").contains(filter.trim()) || x.optString("fr").contains(filter.trim()) }
                .filter { (_, x) -> x.optLong("dep") > System.currentTimeMillis() - 3600_000 }.sortedBy { it.second.optLong("dep") }
            if (shown.isEmpty()) EmptyState(R.drawable.ic3d_bus, tr("آگهی‌ای نیست", "لا إعلانات", "No offers"), tr("آگهی‌ها از گوشی به گوشی می‌رسند؛ کمی بعد دوباره نگاه کنید.", "تصل الإعلانات من هاتف لآخر.", "Offers travel phone to phone; look again a little later."))
            shown.forEach { (r, x) ->
                AshCard {
                    Text(x.optString("fr") + " ← " + x.optString("to"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(vlabel[x.optString("vh")], p(x.optInt("st")) + tr(" صندلی", " مقاعد", " seats"), x.optInt("fa").takeIf { it > 0 }?.let { p("%,d".format(it)) + tr(" تومان", " تومان", " toman") },
                        tr("حرکت ", "الانطلاق ", "leaves ") + timeFa(x.optLong("dep"))).joinToString(" • "), color = Ash.Cream)
                    x.optString("note").takeIf { it.isNotBlank() }?.let { Text(it, color = Ash.Cream, style = MaterialTheme.typography.bodySmall) }
                    Text(r.senderName.ifBlank { r.senderLabel } + " • " + agoLabel(r.createdAtMs) + " • " + tr("تأییدنشده", "غير مؤكد", "unverified"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    if (r.senderKeyId != me) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        PrivateMessageButton(nav, r.senderKeyId); Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) { ReportBlockBar(app, ir.ashganharam.app.core.abuse.Abuse.TargetType.SENDER, r.senderKeyId, r.senderKeyId, r.senderName.ifBlank { r.senderLabel }) }
                    }
                }
            }
        }
    }
}
