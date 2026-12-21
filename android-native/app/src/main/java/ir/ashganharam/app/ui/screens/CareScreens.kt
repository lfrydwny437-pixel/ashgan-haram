package ir.ashganharam.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.care.*
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.prayer.PrayerTimes
import ir.ashganharam.app.core.rescue.Hazard
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.mesh.MeshManager
import ir.ashganharam.app.mesh.RescueService
import ir.ashganharam.app.service.CareAlarm
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun f(v: Any) = Geo.faDigits(v.toString())
private val DARK = Color(0xFF1A1206)

/** Sources named on screen (tap opens the page when there is internet). */
data class CareSource(val title: String, val date: String, val url: String)
object CareSources {
    val PREGNANCY = CareSource("خبرگزاری مهر — رئیس مرکز بهداشت خوزستان", "۷ شهریور ۱۴۰۲", "https://www.mehrnews.com/news/5874071/")
    val ZEYNABIYEH = CareSource("خبرگزاری مهر — قرارگاه زینبیه (عمود ۱۴۰۳)", "۱۴ مرداد ۱۴۰۵", "https://www.mehrnews.com/news/6908809/")
    val WOMEN_STUDY = CareSource("Nexus Press — ۳۰ زائر زن ایرانی", "2025", "https://ojs.nexuspress.org/journal-ahrdm/article/view/125")
    val WHO_ORS = CareSource("WHO — Management and prevention of diarrhoea", "1993", "https://iris.who.int/bitstream/handle/10665/37036/9241544546_eng.pdf")
    val FOOD_HOUR = CareSource("صداوسیما — کارشناس تغذیه", "مرداد ۱۴۰۵", "https://www.irib-news.ir/fa/news/5870540/")
    val WATER_2026 = CareSource("Scientific Reports — ۱۰۳۰ زائر ایرانی", "2026", "https://www.nature.com/articles/s41598-026-62196-w")
    val WATER_2024 = CareSource("مطالعهٔ مورد-شاهدی (PubMed)", "2024", "https://pubmed.ncbi.nlm.nih.gov/39333896")
    val RED_CRESCENT = CareSource("خبرگزاری مهر — هلال‌احمر: پیاده‌روی در ساعات پایانی روز", "۱۵ مرداد ۱۴۰۴", "https://www.mehrnews.com/news/6553157/")
    val BEHZISTI = CareSource("خبرآنلاین — موکب بهزیستی عمود ۱۱۸۲", "۱۴۰۳", "https://www.khabaronline.ir/live/1946709/")
    val ALAWI = CareSource("آستان علوی — سه مرکز امانت ویلچر و کالسکه", "Aug 2026", "https://en.imamali.net/12019/holy-alawi-shrine-designates-three-centers-for-stroller-and-wheelchair-deposits-for-arbaeen-pilgrims")
}

@Composable
fun SourceRef(s: CareSource) {
    val context = LocalContext.current
    Text(tr("منبع: ", "المصدر: ", "Source: ") + s.title + " — " + s.date, color = Ash.Muted, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }, RoundedCornerShape(8.dp)).padding(vertical = 2.dp))
}

@Composable
private fun CareChip(text: String, on: Boolean, icon: Int? = null, onClick: () -> Unit) {
    val m = Modifier.clip(RoundedCornerShape(50)).background(if (on) Ash.Gold else Ash.Elevated)
        .border(1.dp, if (on) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 7.dp)
    if (icon != null) IconText(icon, text, m, color = if (on) DARK else Ash.Cream, style = MaterialTheme.typography.labelMedium, iconSize = 18.dp)
    else Text(text, m, color = if (on) DARK else Ash.Cream, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun Title(icon: Int, text: String) = IconText(icon, text, color = Ash.GoldLight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, iconSize = 28.dp)

private fun dayLabel(day: Long): String {
    val ms = day * 86_400_000L + 12 * 3_600_000L
    return Geo.faDigits(java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US).format(java.util.Date(ms)))
}

// ================================================================ N8 women's health

@Composable
fun WomenHealthScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    ArabicTtsLifecycle()
    var unlocked by remember { mutableStateOf(!app.care.hasPin()) }
    ScreenScaffold(tr("سلامت بانوان", "صحة المرأة", "Women's health"), onBack) {
        if (!unlocked) { PinGate(app) { unlocked = true }; return@ScreenScaffold }
        val cycle by app.care.cycle.collectAsState()
        val today = remember { Cycle.dayOf(System.currentTimeMillis()) }
        val scope = rememberCoroutineScope()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("این بخش فقط روی همین گوشی است، رمزنگاری‌شده، در خانه دیده نمی‌شود و هیچ‌چیزش روی شبکه فرستاده نمی‌شود.", "هذا القسم على هذا الهاتف فقط، مشفّر، لا يظهر في الرئيسية ولا يُرسَل شيء منه عبر الشبكة.", "This section stays on this phone, encrypted, hidden from Home, and nothing in it is sent over the network."), Ash.Green, icon = R.drawable.ic3d_locked)
            // ---- cycle calendar
            AshCard(Modifier.animateContentSize()) {
                Title(R.drawable.ic3d_spiral_calendar, tr("تقویم قاعدگی", "تقويم الدورة", "Cycle calendar"))
                val open = Cycle.open(cycle)
                val next = Cycle.nextStart(cycle)
                Spacer(Modifier.height(6.dp))
                Text(when {
                    open != null -> tr("دورهٔ فعلی از ", "الدورة الحالية منذ ", "Current period since ") + dayLabel(open.startDay) + " (" + tr("روز ", "اليوم ", "day ") + f(today - open.startDay + 1) + ")"
                    next != null -> tr("شروع بعدی (تخمینی): ", "البداية التالية (تقديرية): ", "Next start (estimate): ") + dayLabel(next) + if (next >= today) " — " + f(next - today) + tr(" روز دیگر", " يومًا", " days") else ""
                    else -> tr("با ثبت دو دوره، تاریخ بعدی تخمین زده می‌شود.", "بعد تسجيل دورتين يُقدَّر الموعد التالي.", "After two logged periods the next one is estimated.")
                }, color = Ash.Cream)
                Cycle.averageCycle(cycle)?.let { Text(tr("میانگین طول چرخه: ", "متوسط طول الدورة: ", "Average cycle: ") + f(it) + tr(" روز", " يومًا", " days") + (Cycle.averageLength(cycle)?.let { l -> tr(" • مدت: ", " • المدة: ", " • length: ") + f(l) + tr(" روز", " أيام", " days") } ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                val trip = remember { ir.ashganharam.app.core.pilgrim.Borders.tripFrom(app.health.getString("trip"))?.takeIf { System.currentTimeMillis() - it.entryAtMs < 30L * 86_400_000L } }
                if (trip != null && Cycle.overlapsTrip(cycle, today, Cycle.dayOf(trip.entryAtMs) + 30))
                    IconText(R.drawable.ic3d_information, tr("دورهٔ بعدی احتمالاً در روزهای سفر است؛ وسایل بهداشتی کافی همراه داشته باشید.", "يُرجَّح أن تأتي الدورة التالية أثناء السفر؛ خذي ما يكفي من المستلزمات.", "Your next period is likely during the trip; pack enough supplies."), color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (open == null) GoldButton(tr("امروز شروع شد", "بدأت اليوم", "Started today"), { app.care.startPeriod(today) }, Modifier.weight(1f))
                    else GoldButton(tr("امروز تمام شد", "انتهت اليوم", "Ended today"), { app.care.endPeriod(today) }, Modifier.weight(1f))
                    if (open == null) GoldButton(tr("دیروز شروع شد", "بدأت أمس", "Started yesterday"), { app.care.startPeriod(today - 1) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
                cycle.takeLast(6).reversed().forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(dayLabel(e.startDay) + " → " + (e.endDay?.let { dayLabel(it) } ?: tr("ادامه دارد", "مستمرة", "ongoing")), color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("×", color = Ash.Muted, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(50)).pressable({ app.care.removeEntry(e.startDay) }, RoundedCornerShape(50)).padding(horizontal = 10.dp))
                    }
                }
            }
            // ---- pregnancy danger signs
            AshCard(borderColor = Ash.Red.copy(alpha = 0.6f)) {
                Title(R.drawable.ic3d_pregnant_woman, tr("نشانه‌های خطر در بارداری", "علامات الخطر في الحمل", "Danger signs in pregnancy"))
                Text(tr("سفر بارداری فقط با نظر پزشک یا ماما. اگر هر کدام از این‌ها را دارید، فوراً به نزدیک‌ترین مرکز درمانی بروید:", "السفر في الحمل بإذن الطبيب أو القابلة فقط. إن ظهرت أي علامة فاذهبي فورًا لأقرب مركز صحي:", "Travel in pregnancy only with a doctor's or midwife's OK. With any of these, go to the nearest clinic at once:"), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                val signs = listOf(
                    tr("خونریزی", "نزيف", "Bleeding"),
                    tr("درد زیر شکم یا دردهای زودرس زایمان", "ألم أسفل البطن أو آلام ولادة مبكرة", "Lower-belly pain or early labour pains"),
                    tr("پارگی کیسهٔ آب (آبریزش)", "تمزّق كيس الماء (نزول ماء)", "Waters breaking (fluid leaking)"),
                    tr("سردرد شدید، تاری دید یا ورم ناگهانی (فشار خون بالا)", "صداع شديد أو تشوش الرؤية أو تورم مفاجئ (ضغط مرتفع)", "Severe headache, blurred vision or sudden swelling (high blood pressure)"),
                    tr("استفراغ شدید و پشت سر هم", "قيء شديد ومتكرر", "Severe, repeated vomiting"),
                    tr("نیمهٔ اول بارداری: خطر سقط و حاملگی خارج از رحم", "النصف الأول: خطر الإجهاض والحمل خارج الرحم", "First half: risk of miscarriage and ectopic pregnancy"),
                )
                val checked = remember { mutableStateListOf<Int>() }
                signs.forEachIndexed { i, s ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable({ if (i in checked) checked.remove(i) else checked.add(i) }, RoundedCornerShape(10.dp))) {
                        Checkbox(i in checked, { if (it) checked.add(i) else checked.remove(i) }, colors = CheckboxDefaults.colors(checkedColor = Ash.Red))
                        Text(s, color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                    }
                }
                AnimatedVisibility(checked.isNotEmpty(), enter = fadeIn() + scaleIn(initialScale = 0.96f), exit = fadeOut() + scaleOut(targetScale = 0.96f)) {
                    Column {
                        Text(tr("این نشانه اورژانسی است. همین حالا کمک بخواهید.", "هذه علامة طارئة. اطلبي المساعدة الآن.", "This is an emergency sign. Get help now."), color = Ash.Red, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoldButton("SOS", { nav.go(Route.Emergency) }, Modifier.weight(1f), color = Ash.Red, textColor = Color.White, icon = R.drawable.ic3d_sos_button)
                            GoldButton(tr("درمانگاه نزدیک", "أقرب مستوصف", "Nearest clinic"), { nav.go(Route.TriageR) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_hospital)
                        }
                    }
                }
                Text(tr("همراه داشته باشید: کپی پروندهٔ بارداری و دفترچهٔ بیمه، داروها و مکمل‌ها (اسید فولیک، آهن). در ساعاتی از روز استراحت کنید و طولانی نایستید.", "احملي: نسخة من ملف الحمل والتأمين، والأدوية والمكملات. استريحي في أوقات من النهار ولا تقفي طويلًا.", "Carry: a copy of your pregnancy record and insurance booklet, medicines and supplements (folic acid, iron). Rest during the day; don't stand for long."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                SourceRef(CareSources.PREGNANCY)
                Text(tr("هنوز توسط پزشک این برنامه بازبینی نشده است.", "لم يراجعه طبيب التطبيق بعد.", "Not yet reviewed by a physician for this app."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            // ---- Arabic women's phrases
            AshCard {
                Title(R.drawable.ic3d_speaking_head, tr("عبارات پزشکی بانوان به عربی", "عبارات طبية للنساء", "Women's medical phrases in Arabic"))
                listOf(
                    "أريد طبيبة امرأة من فضلك" to tr("پزشک زن می‌خواهم", "", "I'd like a female doctor"),
                    "أنا حامل في الشهر ..." to tr("باردارم، ماه ...", "", "I'm pregnant, month ..."),
                    "عندي نزيف" to tr("خونریزی دارم", "", "I'm bleeding"),
                    "عندي ألم شديد في أسفل البطن" to tr("زیر شکمم درد شدید دارد", "", "Severe lower-belly pain"),
                    "أحتاج فوط صحية" to tr("نوار بهداشتی لازم دارم", "", "I need sanitary pads"),
                    "عندي حرقة في البول" to tr("موقع ادرار می‌سوزد", "", "It burns when I urinate"),
                    "وين حمّام النساء؟" to tr("سرویس بانوان کجاست؟", "", "Where is the women's toilet?"),
                    "أحتاج مكانًا خاصًا للنساء للراحة" to tr("جای استراحت مخصوص بانوان لازم دارم", "", "I need a women-only place to rest"),
                ).forEach { (ar, fa) ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            ArabicText(ar, color = Ash.GoldLight, size = 19.sp)
                            if (fa.isNotBlank()) Text(fa, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        SpeakButton(ar)
                    }
                }
            }
            // ---- women-only places
            AshCard {
                Title(R.drawable.ic3d_female_sign, tr("موکب و درمانگاه ویژهٔ بانوان", "مواكب ومستوصفات خاصة بالنساء", "Women-only mawkibs & clinics"))
                val pos = remember { Poles.get(app).position(1403) }
                Text(tr("قرارگاه زینبیه — موکب ویژهٔ بانوان و کودکان، عمود ۱۴۰۳ (ظرفیت ۱۰ هزار نفر)", "مقر الزينبية — موكب للنساء والأطفال، العمود ١٤٠٣", "Zeynabiyeh base — women & children's mawkib, pole 1403 (10,000 places)"), color = Ash.Cream, modifier = Modifier.padding(top = 6.dp))
                Text(tr("جای عمود تخمینی است و ممکن است امسال جابه‌جا شده باشد.", "موقع العمود تقديري وقد يتغير هذا العام.", "The pole position is an estimate and may have moved this year."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                SourceRef(CareSources.ZEYNABIYEH)
                if (pos != null) GoldButton(tr("روی نقشه و مسیر پیاده", "على الخريطة ومسار المشي", "On the map, walking route"), { nav.go(Route.MapR(lat = pos.first, lon = pos.second, routeTo = true, label = tr("قرارگاه زینبیه (عمود ۱۴۰۳)", "مقر الزينبية (العمود ١٤٠٣)", "Zeynabiyeh (pole 1403)"))) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_round_pushpin)
                Spacer(Modifier.height(8.dp))
                AccessReports(app, nav, setOf("women"))
                ReportAccessForm(app, listOf("women"))
                Text(tr("اطلاعیه‌های رسمی امضاشده (وقتی ستاد کلید رسمی داشته باشد) هم همین‌جا نمایش داده می‌شوند.", "تظهر هنا أيضًا الإعلانات الرسمية الموقّعة.", "Signed official announcements will also appear here."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
            }
            // ---- privacy controls
            AshCard {
                Title(R.drawable.ic3d_key, tr("حریم خصوصی این بخش", "خصوصية هذا القسم", "Privacy of this section"))
                var pin by remember { mutableStateOf("") }
                var msg by remember { mutableStateOf<String?>(null) }
                Spacer(Modifier.height(6.dp))
                AshField(pin, { pin = it.filter(Char::isDigit).take(8) }, tr("رمز ۴ تا ۸ رقمی برای باز کردن این بخش", "رمز من ٤ إلى ٨ أرقام", "4–8 digit PIN for this section"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    GoldButton(tr("تنظیم رمز", "تعيين الرمز", "Set PIN"), { if (SectionPin.valid(pin)) { scope.launch { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { app.care.setPin(pin) }; pin = ""; msg = tr("رمز تنظیم شد ✓", "تم تعيين الرمز ✓", "PIN set ✓") } } else msg = tr("۴ تا ۸ رقم", "٤ إلى ٨ أرقام", "4 to 8 digits") }, Modifier.weight(1f), enabled = pin.isNotEmpty())
                    if (app.care.hasPin()) GoldButton(tr("برداشتن رمز", "إزالة الرمز", "Remove PIN"), { app.care.clearPin(); msg = tr("رمز برداشته شد.", "أُزيل الرمز.", "PIN removed.") }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
                msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                var confirm by remember { mutableStateOf(false) }
                GoldButton(if (confirm) tr("مطمئنید؟ همهٔ تاریخ‌ها پاک می‌شود", "متأكدة؟ ستُحذف كل التواريخ", "Sure? All dates will be erased") else tr("پاک کردن همهٔ داده‌های تقویم", "حذف كل بيانات التقويم", "Erase all calendar data"),
                    { if (confirm) { app.care.clearCycle(); confirm = false } else confirm = true }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.Red)
                SourceRef(CareSources.WOMEN_STUDY)
            }
        }
    }
}

@Composable
private fun PinGate(app: AshganApplication, onOk: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon3D(R.drawable.ic3d_locked, 72.dp)
        Spacer(Modifier.height(12.dp))
        Text(tr("رمز این بخش را وارد کنید", "أدخلي رمز هذا القسم", "Enter this section's PIN"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        AshField(pin, { pin = it.filter(Char::isDigit).take(8); wrong = false }, "••••", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        if (wrong) Text(tr("رمز درست نیست.", "الرمز غير صحيح.", "Wrong PIN."), color = Ash.Red, modifier = Modifier.padding(top = 6.dp))
        GoldButton(tr("باز کن", "افتح", "Open"), { scope.launch { val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { app.care.checkPin(pin) }; if (ok) onOk() else wrong = true } }, Modifier.fillMaxWidth().padding(top = 12.dp), enabled = pin.length >= 4)
    }
}

// ================================================================ N9 picture board

@Composable
fun AacScreen(onBack: () -> Unit) {
    var group by remember { mutableStateOf(Aac.Group.PAIN) }
    var shown by remember { mutableStateOf<Aac.Card?>(null) }
    val context = LocalContext.current
    ArabicTtsLifecycle()
    var ttsHelp by remember { mutableStateOf(false) }
    val ttsStatus by ArabicTts.status.collectAsState()
    if (ttsHelp) TtsHelpDialog(ttsStatus) { ttsHelp = false }
    ScreenScaffold(tr("تختهٔ ارتباط تصویری", "لوحة التواصل بالصور", "Picture board"), onBack) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Text(tr("تصویر را بزنید تا بزرگ با متن فارسی و عربی نمایش داده شود؛ برای ناشنوا، کسی که نمی‌تواند حرف بزند، سالمند و کودک.", "اضغط الصورة لتظهر كبيرة بالفارسية والعربية؛ للأصم ومن لا يستطيع الكلام والمسن والطفل.", "Tap a picture to show it large in Persian and Arabic; for deaf people, people who can't speak, the elderly and children."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Aac.Group.entries.forEach { g -> CareChip(groupLabel(g), group == g, AacCards.groupIcon(g)) { group = g } }
                }
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AacCards.of(group), key = { it.id }) { c ->
                        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(20.dp))
                            .pressable({ shown = c; if (!sayArabic(context, c.ar)) ttsHelp = true }, RoundedCornerShape(20.dp)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon3D(c.icon, 56.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(tr(c.fa, c.ar, c.en), color = Ash.Cream, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                }
            }
            AacOverlay(shown) { shown = null }
        }
    }
}

@Composable
private fun AacOverlay(shown: Aac.Card?, onClose: () -> Unit) {
    var last by remember { mutableStateOf(shown) }
    if (shown != null) last = shown
    AnimatedVisibility(shown != null, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        val c = last
        if (c != null) Column(Modifier.fillMaxSize().background(Ash.Bg).pressable(onClose, RoundedCornerShape(0.dp)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon3D(c.icon, 160.dp)
            Spacer(Modifier.height(20.dp))
            ArabicText(c.ar, color = Ash.GoldLight, size = 40.sp, center = true)
            Spacer(Modifier.height(12.dp))
            Text(c.fa, color = Ash.Cream, fontSize = 28.sp, textAlign = TextAlign.Center, lineHeight = 38.sp)
            Spacer(Modifier.height(20.dp))
            SpeakButton(c.ar)
            Spacer(Modifier.height(12.dp))
            Text(tr("برای بستن، صفحه را بزنید", "اضغط للإغلاق", "Tap to close"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun groupLabel(g: Aac.Group) = when (g) {
    Aac.Group.PAIN -> tr("درد و بدن", "الألم والجسم", "Pain & body")
    Aac.Group.FOOD -> tr("آب و غذا", "الماء والطعام", "Water & food")
    Aac.Group.TOILET -> tr("سرویس و وضو", "الحمّام والوضوء", "Toilet & wudu")
    Aac.Group.LOST -> tr("گم شدن", "الضياع", "Lost")
    Aac.Group.MEDICINE -> tr("دارو و درمان", "الدواء والعلاج", "Medicine")
    Aac.Group.HELP -> tr("کمک", "مساعدة", "Help")
}

// ================================================================ N11 food timer, ORS, water

@Composable
fun FoodSafetyScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val foods by app.care.foods.collectAsState()
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); tick = System.currentTimeMillis() } }
    ScreenScaffold(tr("غذا، ORS و آب سالم", "الطعام والإرواء والماء", "Food, ORS & safe water"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AshCard(Modifier.animateContentSize()) {
                Title(R.drawable.ic3d_pot_of_food, tr("تایمر غذا", "مؤقّت الطعام", "Food timer"))
                Text(tr("در گرمای کربلا غذای پخته را بیش از یک ساعت نگه ندارید. «غذا را کی گرفتی؟» را بزنید؛ یک ساعت بعد اعلان می‌آید.", "في حر كربلاء لا تحفظ الطعام المطبوخ أكثر من ساعة. اضغط متى استلمته؛ بعد ساعة يصلك تنبيه.", "In Karbala heat keep cooked food at most one hour. Tap when you got it; an alert comes an hour later."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                var label by remember { mutableStateOf("") }
                Spacer(Modifier.height(6.dp))
                AshField(label, { label = it.take(40) }, tr("چه غذایی؟ (اختیاری)", "أي طعام؟ (اختياري)", "What food? (optional)"), singleLine = true)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to tr("همین الان", "الآن", "Just now"), 15 to tr("۱۵ دقیقه پیش", "قبل ١٥ د", "15 min ago"), 30 to tr("۳۰ دقیقه پیش", "قبل ٣٠ د", "30 min ago")).forEach { (m, l) ->
                        GoldButton(l, { app.care.addFood(label, System.currentTimeMillis() - m * 60_000L); label = ""; CareAlarm.schedule(context) }, Modifier.weight(1f), color = if (m == 0) Ash.Gold else Ash.Elevated, textColor = if (m == 0) DARK else Ash.GoldLight)
                    }
                }
                foods.filter { tick - it.gotAtMs < 6L * 60 * 60 * 1000 }.sortedByDescending { it.gotAtMs }.forEach { fd ->
                    val left = FoodSafety.minutesLeft(fd.gotAtMs, tick)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(if (left > 0) R.drawable.ic3d_timer_clock else R.drawable.ic3d_warning, 26.dp); Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(fd.label.ifBlank { tr("غذا", "طعام", "Food") } + " • " + timeFa(fd.gotAtMs), color = Ash.Cream)
                            Text(if (left > 0) f(left) + tr(" دقیقه تا پایان مهلت", " دقيقة متبقية", " min left") else tr("بیش از یک ساعت گذشته — نخورید", "مرّت أكثر من ساعة — لا تأكله", "Over an hour — don't eat it"), color = if (left > 0) Ash.GoldLight else Ash.Red, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("×", color = Ash.Muted, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(50)).pressable({ app.care.removeFood(fd.id); CareAlarm.schedule(context) }, RoundedCornerShape(50)).padding(horizontal = 10.dp))
                    }
                }
                SourceRef(CareSources.FOOD_HOUR)
            }
            AshCard(Modifier.animateContentSize()) {
                Title(R.drawable.ic3d_cup_with_straw, tr("محاسبه‌گر ORS (محلول آب‌رسانی خوراکی)", "حاسبة محلول الإرواء (ORS)", "ORS calculator"))
                var age by remember { mutableStateOf(FoodSafety.Age.OVER10) }
                var stools by remember { mutableStateOf(0) }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CareChip(tr("زیر ۲ سال", "أقل من سنتين", "Under 2"), age == FoodSafety.Age.UNDER2, R.drawable.ic3d_baby) { age = FoodSafety.Age.UNDER2 }
                    CareChip(tr("۲ تا ۱۰ سال", "٢–١٠ سنوات", "2–10 years"), age == FoodSafety.Age.TWO_TO_TEN, R.drawable.ic3d_child) { age = FoodSafety.Age.TWO_TO_TEN }
                    CareChip(tr("۱۰ سال به بالا", "١٠ سنوات فأكثر", "10+ years"), age == FoodSafety.Age.OVER10, R.drawable.ic3d_bust_in_silhouette) { age = FoodSafety.Age.OVER10 }
                }
                val (lo, hi) = FoodSafety.orsPerStool(age)
                Text(tr("بعد از هر بار مدفوع آبکی: ", "بعد كل إسهال: ", "After each loose stool: ") + f(lo) + (hi?.let { "–" + f(it) } ?: "+") + tr(" میلی‌لیتر", " مل", " ml") + if (hi == null) tr(" (هر قدر که می‌خواهد)", " (قدر ما يريد)", " (as much as wanted)") else "", color = Ash.Cream)
                Text(tr("راهنمای روزانه: حدود ", "الدليل اليومي: حوالي ", "Daily guide: about ") + f(FoodSafety.orsPerDayMl(age)) + tr(" میلی‌لیتر = ", " مل = ", " ml = ") + f(FoodSafety.sachetsPerDay(age)) + tr(" بستهٔ یک‌لیتری", " كيس لتر", " one-litre sachet(s)"), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text(tr("دفعات امروز: ", "مرات اليوم: ", "Times today: ") + f(stools), color = Ash.Cream, modifier = Modifier.weight(1f))
                    GoldButton("−", { if (stools > 0) stools-- }, color = Ash.Elevated, textColor = Ash.GoldLight); Spacer(Modifier.width(6.dp)); GoldButton("+", { if (stools < 40) stools++ })
                }
                if (stools > 0) { val r = FoodSafety.orsSoFarMl(age, stools); Text(tr("تا الان باید حدود ", "حتى الآن يلزم حوالي ", "So far about ") + f(r.first) + (if (r.last != r.first) "–" + f(r.last) else "+") + tr(" میلی‌لیتر نوشیده باشد.", " مل.", " ml should have been drunk."), color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall) }
                Text(tr("طرز تهیه: کل یک بسته را در ۱ لیتر آب سالم (بسته‌بندی یا جوشیده و سردشده) حل کنید؛ روی بسته را ببینید چون بعضی بسته‌ها برای حجم کمتر است. محلول آماده را حداکثر ۲۴ ساعت نگه دارید. به کودک زیر ۲ سال هر ۱ تا ۲ دقیقه یک قاشق چای‌خوری بدهید؛ اگر استفراغ کرد ۱۰ دقیقه صبر کنید و آهسته‌تر ادامه دهید.", "التحضير: أذب الكيس كله في لتر ماء سليم؛ راجع العلبة فبعض الأكياس لحجم أقل. احفظ المحلول ٢٤ ساعة على الأكثر. للطفل دون سنتين ملعقة صغيرة كل ١–٢ دقيقة؛ إن تقيأ انتظر ١٠ دقائق ثم أكمل ببطء.", "Mix: dissolve a whole sachet in 1 litre of safe water (bottled, or boiled and cooled); check the packet, some are for less water. Keep the solution at most 24 h. Under 2: a teaspoon every 1–2 minutes; if they vomit, wait 10 minutes and go slower."),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                Text(tr("نشانه‌های کم‌آبی شدید (بی‌حالی، چشم گود، نوشیدن ضعیف، ادرار خیلی کم) = فوراً درمانگاه.", "علامات الجفاف الشديد (خمول، عيون غائرة، ضعف الشرب، قلة البول) = المستوصف فورًا.", "Severe dehydration signs (lethargy, sunken eyes, drinking poorly, very little urine) = clinic now."), color = Ash.Red, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                SourceRef(CareSources.WHO_ORS)
            }
            AshCard {
                Title(R.drawable.ic3d_potable_water, tr("فقط آب بسته‌بندی‌شده", "ماء معبأ فقط", "Packaged water only"))
                Text(tr("در پژوهش روی ۱۰۳۰ زائر ایرانی، ۲۳٪ بیماری غذایی گرفتند و نوشیدن آب بسته‌بندی‌نشده خطر را حدود ۵ برابر کرد؛ مطالعهٔ دیگری شستن نادرست دست، غذای نذری و توالت عمومی را هم مهم دانست.", "في دراسة على ١٠٣٠ زائرًا إيرانيًا أصيب ٢٣٪ بمرض غذائي، وزاد الماء غير المعبأ الخطر نحو ٥ أضعاف؛ ودراسة أخرى أشارت لغسل اليدين والطعام النذري والحمامات العامة.", "In a study of 1,030 Iranian pilgrims, 23% got food-borne illness and unpackaged water raised the risk about fivefold; another study also flagged poor hand-washing, donated food and public toilets."), color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                var on by remember { mutableStateOf(app.care.waterReminder) }
                SettingsSwitch(tr("یادآور روزانه (ساعت ۱۰ صبح)", "تذكير يومي (١٠ صباحًا)", "Daily reminder (10:00)"), tr("«فقط آب بسته‌بندی؛ دست‌ها با صابون»", "«ماء معبأ فقط؛ اغسل يديك بالصابون»", "«Packaged water only; wash hands with soap»"), on, R.drawable.ic3d_bell) { on = it; app.care.waterReminder = it; CareAlarm.schedule(context) }
                SourceRef(CareSources.WATER_2026); SourceRef(CareSources.WATER_2024)
            }
        }
    }
}

// ================================================================ N12 cool-hours walk planner

@Composable
fun CoolWalkScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val poles = remember { Poles.get(context) }
    val here = remember { LocationHelper.lastKnown(context) }
    var fromPole by remember { mutableStateOf(here?.let { poles.nearest(it.latitude, it.longitude, 2_000.0)?.pole?.toString() } ?: "1") }
    var toPole by remember { mutableStateOf("1416") }
    var days by remember { mutableStateOf(3) }
    var arriveHour by remember { mutableStateOf(20) }
    val measured = remember { ir.ashganharam.app.core.walk.Track.paceMps(app.walk.todayPoints(), System.currentTimeMillis())?.times(3.6) }
    var pace by remember { mutableStateOf(measured?.coerceIn(2.0, 5.5) ?: 3.5) }
    var maxH by remember { mutableStateOf(7.0) }
    var saved by remember { mutableStateOf(app.care.plan()) }
    ScreenScaffold(tr("برنامه‌ریز پیاده‌روی خنک", "مخطط المشي في البرودة", "Cool-hours walk planner"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("هلال‌احمر توصیه کرده پیاده‌روی به ساعات پایانی روز منتقل شود. برنامه فقط از یک ساعت پیش از مغرب تا یک ساعت بعد از طلوع آفتاب راه رفتن را می‌چیند و روز را برای استراحت در موکب می‌گذارد.", "أوصى الهلال الأحمر بنقل المشي إلى آخر النهار. يرتّب المخطط المشي من ساعة قبل المغرب إلى ساعة بعد الشروق ويترك النهار للراحة.", "The Red Crescent advises walking late in the day. The plan only walks from an hour before maghrib to an hour after sunrise and leaves the day for resting."), icon = R.drawable.ic3d_night_with_stars)
            AshCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) { Text(tr("از عمود", "من العمود", "From pole"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall); AshField(fromPole, { fromPole = it.filter(Char::isDigit).take(4) }, "1", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
                    Column(Modifier.weight(1f)) { Text(tr("تا عمود", "إلى العمود", "To pole"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall); AshField(toPole, { toPole = it.filter(Char::isDigit).take(4) }, "1416", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
                }
                Text(tr("عمود ۱ نزدیک نجف و ۱۴۱۶ نزدیک حرم امام حسین (ع)؛ شماره‌ها تخمینی‌اند.", "العمود ١ قرب النجف و١٤١٦ قرب الحرم الحسيني؛ الأرقام تقديرية.", "Pole 1 is near Najaf and 1416 near Imam Husayn's shrine; numbers are estimates."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                Text(tr("رسیدن تا", "الوصول خلال", "Arrive within"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..6).forEach { d -> CareChip(f(d) + tr(" شب", " ليالٍ", " nights"), days == d) { days = d } }
                }
                Text(tr("ساعت رسیدن در شب آخر: ", "ساعة الوصول في الليلة الأخيرة: ", "Arrival time on the last night: ") + f("%02d:00".format(arriveHour % 24)), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(20, 23, 26, 29).forEach { h -> CareChip(f("%02d:00".format(h % 24)), arriveHour == h) { arriveHour = h } }
                }
                Text(tr("سرعت راه رفتن (بدون توقف)", "سرعة المشي (دون توقف)", "Walking speed (moving)") + (measured?.let { tr(" — اندازه‌گیری امروز: ", " — قياس اليوم: ", " — measured today: ") + f("%.1f".format(it)) } ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2.5, 3.0, 3.5, 4.0, 4.5).forEach { p -> CareChip(f("%.1f".format(p)) + tr(" کیلومتر/ساعت", " كم/س", " km/h"), Math.abs(pace - p) < 0.01) { pace = p } }
                }
                Text(tr("بیشترین ساعت راه رفتن در هر شب", "أقصى ساعات مشي في الليلة", "Most walking hours per night"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(4.0, 5.0, 6.0, 7.0, 8.0).forEach { h -> CareChip(f(h.toInt()), maxH == h) { maxH = h } } }
            }
            val plan = remember(fromPole, toPole, days, arriveHour, pace, maxH) {
                val a = fromPole.toIntOrNull(); val b = toPole.toIntOrNull()
                if (a == null || b == null || a !in 1..1416 || b !in 1..1416) null else {
                    val tz = java.util.TimeZone.getTimeZone("Asia/Baghdad")
                    val now = System.currentTimeMillis()
                    val nights = (0..days).mapNotNull { d ->
                        val cal = java.util.Calendar.getInstance(tz).apply { timeInMillis = now; add(java.util.Calendar.DAY_OF_YEAR, d) }
                        val next = java.util.Calendar.getInstance(tz).apply { timeInMillis = cal.timeInMillis; add(java.util.Calendar.DAY_OF_YEAR, 1) }
                        val t1 = PrayerTimes.compute(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH), 32.3, 44.2, 3.0) ?: return@mapNotNull null
                        val t2 = PrayerTimes.compute(next.get(java.util.Calendar.YEAR), next.get(java.util.Calendar.MONTH) + 1, next.get(java.util.Calendar.DAY_OF_MONTH), 32.3, 44.2, 3.0) ?: return@mapNotNull null
                        startOfDay(cal.timeInMillis, tz) + t1.maghrib * 60_000L to startOfDay(next.timeInMillis, tz) + t2.sunrise * 60_000L
                    }
                    val lastDay = java.util.Calendar.getInstance(tz).apply { timeInMillis = now; add(java.util.Calendar.DAY_OF_YEAR, days - 1) }
                    val arriveBy = startOfDay(lastDay.timeInMillis, tz) + arriveHour * 3_600_000L
                    CoolWalk.plan(CoolWalk.kmBetweenPoles(a, b), pace, now, arriveBy, nights, maxH)
                }
            }
            if (plan != null) AshCard(Modifier.animateContentSize(), borderColor = if (plan.feasible) Ash.Gold else Ash.Red) {
                Title(R.drawable.ic3d_person_walking, tr("برنامهٔ پیشنهادی", "الخطة المقترحة", "Suggested plan"))
                plan.legs.forEachIndexed { i, l ->
                    val day = java.text.SimpleDateFormat("EEE", java.util.Locale(ir.ashganharam.app.core.i18n.I18n.lang.tag.substringBefore('-'))).format(java.util.Date(l.startMs))
                    Text(tr("شب ", "الليلة ", "Night ") + f(i + 1) + " (" + day + "): " + timeFa(l.startMs) + " → " + timeFa(l.endMs) + tr(" — حدود ", " — حوالي ", " — about ") + f("%.1f".format(l.km)) + tr(" کیلومتر", " كم", " km"), color = Ash.Cream, modifier = Modifier.padding(top = 6.dp))
                }
                Text(tr("روزها: استراحت در موکب و سایه. هر ساعت ۱۰ دقیقه استراحت در برنامه حساب شده است.", "النهار: راحة في موكب أو ظل. حُسبت ١٠ دقائق راحة كل ساعة.", "Daytime: rest in a mawkib or shade. A 10-minute rest per hour is included."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                if (!plan.feasible) Text(tr("با این شرایط حدود ", "بهذه الشروط يبقى حوالي ", "With these settings about ") + f("%.1f".format(plan.shortKm)) + tr(" کیلومتر می‌ماند؛ شب بیشتری انتخاب کنید یا ساعت‌های شبانه را بالا ببرید.", " كم؛ اختر ليالي أكثر أو ساعات أطول.", " km remain; pick more nights or more hours per night."), color = Ash.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                GoldButton(tr("ذخیره و یادآوری شروع و پایان هر بخش", "احفظ وذكّرني ببداية كل مرحلة ونهايتها", "Save and remind me at each start and end"), {
                    app.care.savePlan(plan, fromPole + "→" + toPole); saved = app.care.plan(); CareAlarm.schedule(context)
                }, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = plan.legs.isNotEmpty(), icon = R.drawable.ic3d_alarm_clock)
                SourceRef(CareSources.RED_CRESCENT)
            }
            saved?.let { s ->
                AshCard {
                    Title(R.drawable.ic3d_bell, tr("برنامهٔ ذخیره‌شده ", "الخطة المحفوظة ", "Saved plan ") + Geo.faDigits(s.label))
                    s.legs.forEach { l -> Text(timeFa(l.startMs) + " → " + timeFa(l.endMs) + " • " + f("%.1f".format(l.km)) + tr(" کیلومتر", " كم", " km"), color = if (l.endMs < System.currentTimeMillis()) Ash.Muted else Ash.Cream, style = MaterialTheme.typography.bodySmall) }
                    GoldButton(tr("حذف برنامه و یادآورها", "حذف الخطة والتذكيرات", "Delete plan and reminders"), { app.care.clearPlan(); saved = null; CareAlarm.schedule(context) }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.Red)
                }
            }
        }
    }
}

// ================================================================ N13 accessibility & wheelchair help

@Composable
fun AccessScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val medic by app.settings.flag(Keys.MEDIC_ROLE, false).collectAsState()
    var helper by remember { mutableStateOf(app.care.helperRole) }
    val asks by app.rescue.flow(MeshManager.ASSIST).collectAsState(initial = emptyList())
    val acts by app.rescue.flow(MeshManager.ASSIST_ACT).collectAsState(initial = emptyList())
    val me = MeshIdentity.senderKeyId
    ScreenScaffold(tr("دسترس‌پذیری و کمک ویلچر", "إمكانية الوصول ومساعدة الكرسي", "Accessibility & wheelchair help"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // ---- ask for help
            AshCard(Modifier.animateContentSize()) {
                Title(R.drawable.ic3d_person_in_manual_wheelchair, tr("درخواست «کمک برای ویلچر»", "طلب «مساعدة لكرسي متحرك»", "Ask for «wheelchair help»"))
                Text(tr("به امدادگرها و خادم‌های داوطلب نزدیک (تا ۳ کیلومتر) اعلان می‌دهد؛ نام و موقعیت شما همراهش می‌رود. اولویت بالاتر از گفت‌وگوی عمومی، پایین‌تر از SOS. برای خطر جانی از SOS استفاده کنید.", "يُنبّه المسعفين والخدّام المتطوعين القريبين (حتى ٣ كم)؛ يُرسل اسمك وموقعك. أولوية أعلى من المحادثة العامة وأدنى من SOS.", "Alerts nearby first-aiders and volunteer helpers (up to 3 km); your name and position go with it. Higher priority than public chat, lower than SOS. For danger to life use SOS."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                var kind by remember { mutableStateOf("push") }
                var note by remember { mutableStateOf("") }
                var msg by remember { mutableStateOf<String?>(null) }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Assist.KINDS.forEach { k -> CareChip(RescueService.assistLabel(k), kind == k) { kind = k } }
                }
                AshField(note, { note = it.take(200) }, tr("توضیح کوتاه (مثلاً: کنار موکب سفید، عمود ۸۲۰)", "وصف قصير (مثلًا: قرب الموكب الأبيض، العمود ٨٢٠)", "Short note (e.g. next to the white mawkib, pole 820)"))
                GoldButton(tr("فرستادن درخواست", "إرسال الطلب", "Send request"), {
                    scope.launch {
                        val l = LocationHelper.current(context, 10_000)
                        app.rescue.requestAssist(kind, note, l?.latitude, l?.longitude); note = ""
                        msg = tr("فرستاده شد ✓ ", "أُرسل ✓ ", "Sent ✓ ") + if (l == null) tr("(بدون موقعیت GPS؛ جای خود را در توضیح بنویسید)", "(دون موقع GPS؛ اكتب مكانك في الوصف)", "(no GPS fix; write where you are in the note)") else ""
                    }
                }, Modifier.fillMaxWidth().padding(top = 8.dp), icon = R.drawable.ic3d_handshake)
                msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }
            }
            // ---- open requests
            val now = System.currentTimeMillis()
            val here = remember(asks.size) { LocationHelper.lastKnown(context) }
            val open = asks.filter { now - it.createdAtMs < Assist.TTL_MS }.map { a ->
                val st = Assist.state(a.senderKeyId, acts.filter { it.refId == a.messageId }.mapNotNull { x -> runCatching { JSONObject(x.extra ?: "{}") }.getOrNull()?.let { Triple(x.senderKeyId, it.optString("act"), x.createdAtMs) } })
                Triple(a, st, if (here != null && a.lat != null && a.lon != null) Geo.distanceM(here.latitude, here.longitude, a.lat, a.lon) else null)
            }.filter { !it.second.closed }
            val mine = open.filter { it.first.isMine }
            if (mine.isNotEmpty()) AshCard {
                Title(R.drawable.ic3d_hourglass_done, tr("درخواست‌های من", "طلباتي", "My requests"))
                mine.forEach { (a, st, _) ->
                    val p = runCatching { JSONObject(a.extra ?: "{}") }.getOrDefault(JSONObject())
                    Text(RescueService.assistLabel(p.optString("k")) + " • " + agoLabel(a.createdAtMs), color = Ash.Cream, modifier = Modifier.padding(top = 6.dp))
                    Text(if (st.helper != null) tr("یک داوطلب در راه است (", "متطوع في الطريق (", "A volunteer is on the way (") + MeshIdentity.fingerprintOf(st.helper).take(4) + ")" else tr("منتظر داوطلب...", "بانتظار متطوع...", "Waiting for a volunteer..."), color = if (st.helper != null) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        if (st.helper != null) PrivateMessageButton(nav, st.helper)
                        GoldButton(tr("دیگر لازم نیست", "لم أعد بحاجة", "No longer needed"), { scope.launch { app.rescue.assistAct(a.messageId, "close") } }, color = Ash.Elevated, textColor = Ash.GoldLight)
                    }
                }
            }
            AshCard {
                SettingsSwitch(tr("من خادم/داوطلب کمک هستم", "أنا خادم/متطوع للمساعدة", "I'm a volunteer helper"), tr("درخواست‌های ویلچر اطراف برای شما نمایش داده و اعلان می‌شود (امدادگرها هم می‌بینند)", "تظهر لك طلبات الكراسي القريبة مع تنبيه (والمسعفون أيضًا)", "Nearby wheelchair requests are shown and notified to you (first-aiders see them too)"), helper, R.drawable.ic3d_handshake) { helper = it; app.care.helperRole = it }
                if (medic || helper) {
                    val others = open.filter { !it.first.isMine }.sortedBy { it.third ?: Double.MAX_VALUE }
                    if (others.isEmpty()) Text(tr("الان درخواستی نیست.", "لا طلبات الآن.", "No requests right now."), color = Ash.Muted, modifier = Modifier.padding(8.dp))
                    others.take(12).forEach { (a, st, d) ->
                        val p = runCatching { JSONObject(a.extra ?: "{}") }.getOrDefault(JSONObject())
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(Ash.Elevated).padding(10.dp)) {
                            Text(RescueService.assistLabel(p.optString("k")) + (d?.let { " • " + Geo.formatDistance(it) } ?: ""), color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(listOf(a.senderName.ifBlank { a.senderLabel }, agoLabel(a.createdAtMs), p.optString("note")).filter { it.isNotBlank() }.joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            if (st.helper != null) Text(if (st.helper == me) tr("شما پذیرفته‌اید", "قبلتَ الطلب", "You took it") else tr("کسی در راه است", "أحدهم في الطريق", "Someone is on the way"), color = Ash.Green, style = MaterialTheme.typography.labelSmall)
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (st.helper != me) GoldButton(tr("می‌آیم", "قادم", "I'm coming"), { scope.launch { app.rescue.assistAct(a.messageId, "claim") } })
                                if (a.lat != null && a.lon != null) GoldButton(tr("مسیر پیاده", "مسار المشي", "Walking route"), { nav.go(Route.MapR(lat = a.lat, lon = a.lon, routeTo = true, label = RescueService.assistLabel(p.optString("k")))) }, color = Ash.Surface, textColor = Ash.GoldLight)
                                PrivateMessageButton(nav, a.senderKeyId)
                            }
                        }
                    }
                } else Text(tr("با روشن کردن نقش خادم یا امدادگر، درخواست‌های اطراف را می‌بینید.", "فعّل دور الخادم أو المسعف لترى الطلبات القريبة.", "Turn on the helper or first-aider role to see nearby requests."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp))
            }
            // ---- places
            AshCard {
                Title(R.drawable.ic3d_manual_wheelchair, tr("امانت و تعمیر ویلچر", "أمانات وتصليح الكراسي", "Wheelchair lending & repair"))
                val pos = remember { Poles.get(context).position(1182) }
                Text(tr("موکب بهزیستی — عمود ۱۱۸۲: ویلچر می‌دهد و تعمیر می‌کند (گزارش ۱۴۰۳؛ جای امسال را تأیید کنید).", "موكب الرعاية — العمود ١١٨٢: يعير الكراسي ويصلحها (تقرير ١٤٠٣؛ تأكد هذا العام).", "Behzisti mawkib — pole 1182: lends and repairs wheelchairs (1403 report; check this year)."), color = Ash.Cream, modifier = Modifier.padding(top = 6.dp))
                SourceRef(CareSources.BEHZISTI)
                if (pos != null) GoldButton(tr("عمود ۱۱۸۲ روی نقشه", "العمود ١١٨٢ على الخريطة", "Pole 1182 on the map"), { nav.go(Route.MapR(lat = pos.first, lon = pos.second, routeTo = true, label = tr("موکب بهزیستی (عمود ۱۱۸۲)", "موكب الرعاية (العمود ١١٨٢)", "Behzisti mawkib (pole 1182)"))) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_round_pushpin)
                Text(tr("حرم امیرالمؤمنین (ع): سه مرکز امانت ویلچر و کالسکهٔ کودک در اطراف حرم، با ظرفیت نزدیک هزار عدد. نشانی دقیق اعلام نشده؛ از خادمان حرم بپرسید.", "العتبة العلوية: ثلاثة مراكز لأمانات الكراسي وعربات الأطفال حول الحرم بسعة نحو ألف. لم يُعلن العنوان الدقيق؛ اسأل الخدم.", "Imam Ali's shrine: three wheelchair & stroller deposit centres around the shrine, about 1,000 places. No exact address published; ask shrine staff."), color = Ash.Cream, modifier = Modifier.padding(top = 10.dp))
                SourceRef(CareSources.ALAWI)
                Spacer(Modifier.height(8.dp))
                AccessReports(app, nav, setOf("wc_lend", "wc_repair", "ramp"))
                ReportAccessForm(app, listOf("wc_lend", "wc_repair", "ramp"))
            }
        }
    }
}

/** Pilgrim-reported access points of [types], with confirm/deny (same voting as route hazards). */
@Composable
fun AccessReports(app: AshganApplication, nav: Navigator, types: Set<String>) {
    val scope = rememberCoroutineScope()
    val rows by app.rescue.flow(MeshManager.ACCESS).collectAsState(initial = emptyList())
    val votes by app.rescue.flow(MeshManager.HAZARD_VOTE).collectAsState(initial = emptyList())
    val list = rows.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.takeIf { it.optString("ty") in types }?.let { r to it } }
    if (list.isEmpty()) { Text(tr("هنوز گزارشی از زائرها روی شبکه نیست.", "لا بلاغات من الزوار على الشبكة بعد.", "No pilgrim reports on the network yet."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall); return }
    Text(tr("گزارش زائرها (امضاشده، تأییدنشده):", "بلاغات الزوار (موقّعة، غير موثّقة):", "Pilgrims' reports (signed, unverified):"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
    list.forEach { (r, p) ->
        val vs = votes.filter { it.refId == r.messageId }.mapNotNull { v -> runCatching { JSONObject(v.extra ?: "{}") }.getOrNull()?.let { Hazard.Vote(v.senderKeyId, it.optBoolean("up"), v.createdAtMs) } }
        val (st, ud) = Hazard.state(r.senderKeyId, vs)
        if (st == Hazard.State.FADED) return@forEach
        Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated).padding(10.dp)) {
            IconText(if (p.optString("ty") == "women") R.drawable.ic3d_female_sign else R.drawable.ic3d_manual_wheelchair, RescueService.accessLabel(p.optString("ty")), color = Ash.Cream, fontWeight = FontWeight.Bold, iconSize = 20.dp)
            Text(listOf(p.optString("note"), agoLabel(r.createdAtMs), tr("تأیید ", "تأكيد ", "yes ") + f(ud.first) + " / " + tr("رد ", "نفي ", "no ") + f(ud.second)).filter { it.isNotBlank() }.joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.lat != null && r.lon != null) GoldButton(tr("مسیر", "المسار", "Route"), { nav.go(Route.MapR(lat = r.lat, lon = r.lon, routeTo = true, label = RescueService.accessLabel(p.optString("ty")))) })
                if (!r.isMine) {
                    GoldButton(tr("هنوز هست", "ما زال موجودًا", "Still there"), { scope.launch { app.rescue.vote(r.messageId, true) } }, color = Ash.Surface, textColor = Ash.Green)
                    GoldButton(tr("نیست", "غير موجود", "Not there"), { scope.launch { app.rescue.vote(r.messageId, false) } }, color = Ash.Surface, textColor = Ash.Red)
                }
            }
        }
    }
}

@Composable
fun ReportAccessForm(app: AshganApplication, types: List<String>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var ty by remember { mutableStateOf(types.first()) }
    var note by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    if (!open) { GoldButton(tr("گزارش یک جای تازه (همین‌جا که هستم)", "أبلغ عن مكان جديد (حيث أنا)", "Report a new place (where I am)"), { open = true }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight); return }
    Column(Modifier.padding(top = 8.dp)) {
        if (types.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { types.forEach { t -> CareChip(RescueService.accessLabel(t), ty == t) { ty = t } } }
        Spacer(Modifier.height(6.dp))
        AshField(note, { note = it.take(200) }, tr("توضیح (نام موکب، ساعت کار، ...)", "وصف (اسم الموكب، ساعات العمل...)", "Note (mawkib name, hours, ...)"))
        GoldButton(tr("ثبت با موقعیت فعلی", "سجّل بموقعي الحالي", "Post with my current position"), {
            scope.launch {
                val l = LocationHelper.current(context, 12_000)
                msg = if (l == null) tr("موقعیت GPS پیدا نشد.", "لم يُحدَّد الموقع.", "No GPS fix.") else if (l.latitude !in 29.0..37.5 || l.longitude !in 38.5..49.6) tr("فقط داخل عراق.", "داخل العراق فقط.", "Only inside Iraq.")
                else { app.rescue.reportAccess(ty, note, l.latitude, l.longitude); note = ""; open = false; tr("ثبت شد ✓ (۲۴ ساعت روی شبکه)", "سُجِّل ✓ (٢٤ ساعة)", "Posted ✓ (24 h on the network)") }
            }
        }, Modifier.fillMaxWidth().padding(top = 6.dp), icon = R.drawable.ic3d_round_pushpin)
    }
    msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
}

// ================================================================ N10 phone identifiers

@Composable
fun PhoneIdsScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val cur = remember { app.care.ids() }
    var i1 by remember { mutableStateOf(cur?.imei1 ?: "") }
    var i2 by remember { mutableStateOf(cur?.imei2 ?: "") }
    var sn by remember { mutableStateOf(cur?.serial ?: "") }
    var note by remember { mutableStateOf(cur?.note ?: "") }
    val model = remember { android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + android.os.Build.MODEL }
    var msg by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(tr("شناسهٔ گوشی من (IMEI)", "معرّف هاتفي (IMEI)", "My phone IDs (IMEI)"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("اگر گوشی دزدیده شود، پلیس و پیگیری با IMEI و سریال انجام می‌شود. برنامه نمی‌تواند IMEI را خودش بخواند (اندروید ۱۰ به بعد اجازه نمی‌دهد)؛ کد *#06# را بزنید و عددها را این‌جا بنویسید. رمزنگاری‌شده روی همین گوشی می‌ماند؛ یک عکس از این صفحه را هم در کیف مدارک یا جای دیگری نگه دارید.", "إن سُرق الهاتف تتم المتابعة بالـIMEI والرقم التسلسلي. لا يمكن للتطبيق قراءة IMEI (أندرويد ١٠+)؛ اطلب *#06# واكتب الأرقام هنا. تُحفظ مشفّرة.", "If the phone is stolen, police follow up by IMEI and serial. Apps can't read the IMEI (Android 10+); dial *#06# and type the numbers here. Stored encrypted on this phone; also keep a copy elsewhere."), icon = R.drawable.ic3d_mobile_phone)
            GoldButton(tr("باز کردن شماره‌گیر با *#06#", "افتح الطالب مع *#06#", "Open the dialer with *#06#"), {
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(DeviceIds.DIAL_CODE))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic3d_telephone_receiver)
            AshCard {
                Text(tr("مدل: ", "الطراز: ", "Model: ") + model, color = Ash.Cream)
                Spacer(Modifier.height(8.dp))
                AshField(i1, { i1 = it.filter(Char::isDigit).take(15) }, "IMEI 1 (15)", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (i1.length == 15 && !DeviceIds.imeiValid(i1)) Text(tr("رقم کنترل درست نیست؛ دوباره نگاه کنید.", "رقم التحقق غير صحيح.", "Check digit doesn't match; look again."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                AshField(i2, { i2 = it.filter(Char::isDigit).take(15) }, tr("IMEI 2 (گوشی دو سیم‌کارته)", "IMEI 2 (شريحتان)", "IMEI 2 (dual SIM)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (i2.length == 15 && !DeviceIds.imeiValid(i2)) Text(tr("رقم کنترل درست نیست.", "رقم التحقق غير صحيح.", "Check digit doesn't match."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                AshField(sn, { sn = it.take(30) }, tr("شمارهٔ سریال (تنظیمات ← دربارهٔ گوشی)", "الرقم التسلسلي (الإعدادات ← حول الهاتف)", "Serial number (Settings → About phone)"), singleLine = true)
                Spacer(Modifier.height(6.dp))
                AshField(note, { note = it.take(120) }, tr("یادداشت (رنگ، قاب، ...)", "ملاحظة (اللون، الغطاء...)", "Note (colour, case, ...)"), singleLine = true)
                GoldButton(tr("ذخیره (رمزنگاری‌شده)", "حفظ (مشفّر)", "Save (encrypted)"), { app.care.saveIds(CareStore.Ids(i1, i2, sn, model, note)); msg = tr("ذخیره شد ✓", "حُفظ ✓", "Saved ✓") }, Modifier.fillMaxWidth().padding(top = 10.dp))
                msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }
            }
            InfoBanner(tr("اگر گوشی یکی از اعضای کاروان دزدیده شد: صفحهٔ کاروان ← اعضا ← «دزدیده شد». مدیر با یک لمس آن گوشی را بیرون می‌کند و کلید تازه پخش می‌شود؛ بقیهٔ اعضا می‌توانند به مدیر گزارش دهند.", "إن سُرق هاتف أحد أفراد القافلة: صفحة القافلة ← الأعضاء ← «سُرق». يُخرجه القائد بلمسة ويُوزَّع مفتاح جديد.", "If a caravan member's phone is stolen: caravan page → members → «Stolen». The leader removes it with one tap and a new key goes out; other members can report it to the leader."), icon = R.drawable.ic3d_mobile_phone_off)
        }
    }
}
