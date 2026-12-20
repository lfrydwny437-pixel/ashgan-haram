package ir.ashganharam.app.ui.screens

import android.app.Activity
import android.graphics.BitmapFactory
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.*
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
import ir.ashganharam.app.core.health.*
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.service.HealthWatch
import ir.ashganharam.app.service.MedAlarm
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun n(v: Any) = Geo.faDigits(v.toString())
private fun hm(t: Long) = Geo.faDigits(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(t)))

/** Health, energy, documents, money and devotion (roadmap §1, features 24–33). */
@Composable
fun HealthScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val water by app.settings.flag(Keys.WATER_REMINDER, false).collectAsState()
    val survival by app.settings.flag(Keys.SURVIVAL_MODE, false).collectAsState()
    val emptyAt by HealthWatch.emptyAt.collectAsState()
    val temp by HealthWatch.tempC.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { HealthWatch.readTemp(context) } }
    ScreenScaffold(tr("سلامت، انرژی و سفر", "الصحة والطاقة والسفر", "Health, energy & travel"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AshCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_battery, 40.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("انرژی گوشی", "طاقة الهاتف", "Phone energy"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                        Text(emptyAt?.let { tr("با این روند حدود ساعت ", "بهذا المعدل ينطفئ حوالي ", "At this rate it switches off around ") + hm(it) + tr(" خاموش می‌شوید", "", "") }
                            ?: tr("پیش‌بینی خاموشی پس از ۱۰ دقیقه مصرف (بدون شارژ) نمایش داده می‌شود.", "يظهر توقّع الانطفاء بعد ١٠ دقائق من الاستهلاك (دون شحن).", "A switch-off estimate appears after 10 minutes on battery."), color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                        (temp ?: HealthWatch.readTemp(context))?.let { t -> Text(tr("دمای باتری ", "حرارة البطارية ", "Battery temperature ") + n("%.0f".format(t)) + "°C" + if (Energy.overheating(t)) tr(" — داغ است!", " — ساخنة!", " — hot!") else "", color = if (Energy.overheating(t)) Ash.Red else Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            SettingsGroup(tr("سلامت", "الصحة", "Health"), 0) {
                SettingsSwitch(tr("یادآور آب و استراحت", "تذكير الماء والراحة", "Water & rest reminder"), tr("هنگام پیاده‌روی؛ ساعت ۱۱ تا ۱۶ هر نیم ساعت", "أثناء المشي؛ من ١١ إلى ١٦ كل نصف ساعة", "While walking; every 30 min from 11 to 16"), water, R.drawable.ic3d_droplet) {
                    app.settings.setFlag(Keys.WATER_REMINDER, it); if (it) { app.settings.setFlag(Keys.STEP_COUNT, true); if (!app.settings.isOn(Keys.BG_SERVICE, true)) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }; ir.ashganharam.app.service.WalkWatch.sync(context) } }
                SettingsRow(tr("کمک‌های اولیهٔ آفلاین", "الإسعافات الأولية دون إنترنت", "Offline first aid"), tr("گرمازدگی، کم‌آبی، تاول، اسهال، غش، سوختگی", "ضربة الشمس، الجفاف، البثور، الإسهال، الإغماء، الحروق", "Heat stroke, dehydration, blisters, diarrhoea, fainting, burns"), R.drawable.ic3d_medical_symbol) { nav.go(Route.FirstAid) }
                SettingsRow(tr("غذا، ORS و آب سالم", "الطعام والإرواء والماء السليم", "Food, ORS & safe water"), tr("تایمر یک‌ساعتهٔ غذا، محاسبه‌گر ORS، یادآور آب بسته‌بندی", "مؤقّت الطعام، حاسبة الإرواء، تذكير الماء المعبأ", "One-hour food timer, ORS calculator, packaged-water reminder"), R.drawable.ic3d_pot_of_food) { nav.go(Route.FoodSafety) }
                SettingsRow(tr("سلامت بانوان", "صحة المرأة", "Women's health"), tr("تقویم پنهان و رمزنگاری‌شده، نشانه‌های خطر بارداری، عبارات عربی، موکب ویژهٔ بانوان", "تقويم خاص مشفّر، علامات خطر الحمل، عبارات، مواكب النساء", "Private encrypted calendar, pregnancy danger signs, Arabic phrases, women-only mawkibs"), R.drawable.ic3d_female_sign) { nav.go(Route.WomenHealth) }
                SettingsRow(tr("یادآور دارو", "تذكير الدواء", "Medication reminder"), tr("با تنظیم خودکار ساعت ایران/عراق", "مع ضبط تلقائي لوقت إيران/العراق", "Adjusts to Iran/Iraq time automatically"), R.drawable.ic3d_pill) { nav.go(Route.Meds) }
                SettingsSwitch(tr("حالت بقا برای کل برنامه", "وضع البقاء للتطبيق كله", "Survival mode for the whole app"), tr("صفحهٔ مشکی، بدون انیمیشن، فقط SOS و کاروان", "شاشة سوداء، دون حركة، SOS والقافلة فقط", "Black screen, no animation, SOS and caravan only"), survival, R.drawable.ic3d_low_battery) {
                    app.settings.setFlag(Keys.SURVIVAL_MODE, it); if (it) { app.settings.setFlag(Keys.LOW_POWER_MESH, true); app.settings.setFlag(Keys.THEME_AMOLED, true); app.settings.setReduceMotion(true); app.mesh.powerChanged() } }
            }
            SettingsGroup(tr("مدارک، پول و نظم سفر", "الوثائق والمال والتنظيم", "Documents, money & order"), 1) {
                SettingsRow(tr("کیف مدارک رمزنگاری‌شده", "محفظة وثائق مشفّرة", "Encrypted document wallet"), tr("گذرنامه، روادید، بیمه، بلیت", "جواز، تأشيرة، تأمين، تذكرة", "Passport, visa, insurance, ticket"), R.drawable.ic3d_passport_control) { nav.go(Route.Docs) }
                SettingsRow(tr("دفتر خرج و تقسیم هزینه", "دفتر المصاريف والتقسيم", "Expenses & splitting"), tr("چه کسی به چه کسی بدهکار است", "من يدين لمن", "Who owes whom"), R.drawable.ic3d_receipt) { nav.go(Route.Expenses) }
                SettingsRow(tr("التماس دعا و نیابت", "طلبات الدعاء والنيابة", "Prayer requests & proxy pilgrimage"), tr("نزدیک حرم یادآوری می‌کند", "يذكّرك قرب الحرم", "Reminds you near a shrine"), R.drawable.ic3d_folded_hands) { nav.go(Route.Requests) }
                SettingsRow(tr("تسبیح دیجیتال", "مسبحة رقمية", "Digital tasbih"), tr("با دکمهٔ صدا و لرزش", "بأزرار الصوت والاهتزاز", "With volume keys and vibration"), R.drawable.ic3d_prayer_beads) { nav.go(Route.Tasbih) }
            }
            SettingsGroup(tr("تقویم، خاطرات و پشتیبان", "التقويم والمذكرات والنسخ", "Calendar, journal & backup"), 2) {
                SettingsRow(tr("تقویم قمری و شمارش معکوس اربعین", "التقويم الهجري والعدّ للأربعين", "Lunar calendar & Arbaeen countdown"), tr("اعلان اذان، ساعت ایران/عراق، بی‌صدا در حرم", "تنبيه الأذان، ساعة إيران/العراق، صامت في الحرم", "Prayer alerts, Iran/Iraq clock, silent at the shrine"), R.drawable.ic3d_crescent_moon) { nav.go(Route.CalendarR) }
                SettingsRow(tr("دفترچهٔ خاطرات سفر", "دفتر مذكرات الرحلة", "Travel journal"), tr("یادداشت با عکس، زمان و مکان؛ خروجی PDF", "ملاحظات بصورة ووقت ومكان؛ PDF", "Notes with photo, time and place; PDF"), R.drawable.ic3d_notebook) { nav.go(Route.Journal) }
                SettingsRow(tr("پشتیبان و انتقال به گوشی جدید", "النسخ والنقل لهاتف جديد", "Backup & move to a new phone"), tr("رمزنگاری با گذرواژه", "مشفّر بكلمة مرور", "Encrypted with a password"), R.drawable.ic3d_key) { nav.go(Route.BackupR) }
            }
        }
    }
}

/** Feature 25: offline first aid with an Arabic phrase each. General guidance only; sources named. */
object FirstAidContent {
    data class Topic(val icon: Int, val title: String, val steps: List<String>, val danger: String, val arabic: String)
    fun all() = listOf(
        Topic(R.drawable.ic3d_hot_face, tr("گرمازدگی", "ضربة الشمس", "Heat stroke"), listOf(
            tr("فرد را فوراً به سایه یا جای خنک ببرید.", "انقل الشخص فورًا إلى الظل أو مكان بارد.", "Move the person into shade or a cool place at once."),
            tr("لباس اضافه را درآورید؛ بدن را با آب خنک خیس کنید و باد بزنید.", "انزع الملابس الزائدة؛ بلّل الجسم بماء بارد وهوِّ عليه.", "Remove extra clothing; wet the body with cool water and fan it."),
            tr("اگر هوشیار است، کمی کمی آب بدهید.", "إن كان واعيًا فأعطه الماء رشفة رشفة.", "If fully awake, give small sips of water."),
            tr("گیجی، تشنج یا بی‌هوشی = اورژانس؛ فوراً کمک بخواهید.", "الارتباك أو التشنج أو الإغماء = طوارئ؛ اطلب المساعدة فورًا.", "Confusion, seizure or unconsciousness = emergency; get help now.")),
            tr("خطر جانی دارد؛ تا رسیدن کمک خنک کردن را ادامه دهید.", "خطر على الحياة؛ استمر بالتبريد حتى وصول المساعدة.", "Life-threatening; keep cooling until help arrives."), "عنده ضربة شمس، نحتاج إسعاف"),
        Topic(R.drawable.ic3d_droplet, tr("کم‌آبی", "الجفاف", "Dehydration"), listOf(
            tr("محلول ORS (پودر نمک و قند خوراکی) را طبق دستور روی بسته در آب سالم حل کنید و کم‌کم بنوشید.", "أذب محلول الإرواء (ORS) في ماء نظيف حسب التعليمات واشربه تدريجيًا.", "Mix ORS (oral rehydration salts) in safe water as the packet says and sip it."),
            tr("در سایه استراحت کنید.", "استرح في الظل.", "Rest in the shade."),
            tr("ادرار کم و تیره، سرگیجه یا خشکی دهان نشانهٔ کم‌آبی است.", "قلة البول وغمقه أو الدوار أو جفاف الفم علامات جفاف.", "Little dark urine, dizziness or a dry mouth are signs of dehydration.")),
            tr("اگر نمی‌تواند بنوشد یا استفراغ ادامه دارد، به درمانگاه بروید.", "إن لم يستطع الشرب أو استمر القيء فاذهب للمستوصف.", "If they cannot drink or keep vomiting, go to a clinic."), "أحتاج محلول إرواء (او آر اس)"),
        Topic(R.drawable.ic3d_footprints, tr("تاول پا", "بثور القدم", "Foot blisters"), listOf(
            tr("تاول سالم را نترکانید؛ با پانسمان نرم یا چسب تاول بپوشانید.", "لا تفقأ البثرة السليمة؛ غطّها بضماد ناعم.", "Do not pop an intact blister; cover it with a soft dressing."),
            tr("اگر ترکیده، با آب تمیز بشویید و پانسمان تمیز بگذارید.", "إن انفجرت فاغسلها بماء نظيف وضع ضمادًا نظيفًا.", "If it burst, rinse with clean water and apply a clean dressing."),
            tr("جوراب خشک بپوشید و هر چند ساعت عوض کنید.", "البس جوارب جافة وغيّرها كل بضع ساعات.", "Wear dry socks and change them every few hours.")),
            tr("قرمزی رو به گسترش، چرک یا تب = عفونت؛ به موکب پزشکی بروید.", "احمرار يتسع أو صديد أو حمى = التهاب؛ اذهب للموكب الطبي.", "Spreading redness, pus or fever = infection; see a medical mawkib."), "عندي بثور في رجلي، أحتاج ضماد"),
        Topic(R.drawable.ic3d_pill, tr("اسهال", "الإسهال", "Diarrhoea"), listOf(
            tr("ORS و مایعات زیاد بنوشید.", "اشرب محلول الإرواء وسوائل كثيرة.", "Drink ORS and plenty of fluids."),
            tr("دست‌ها را با صابون بشویید؛ فقط آب و غذای سالم.", "اغسل يديك بالصابون؛ ماء وطعام سليمان فقط.", "Wash hands with soap; only safe water and food."),
            tr("بدون نظر پزشک داروی ضداسهال به کودک ندهید.", "لا تعطِ الطفل دواء ضد الإسهال دون طبيب.", "Do not give children anti-diarrhoea drugs without a doctor.")),
            tr("خون در مدفوع، تب بالا یا علائم کم‌آبی شدید = پزشک.", "دم في البراز أو حمى شديدة أو جفاف شديد = طبيب.", "Blood in stool, high fever or severe dehydration = doctor."), "عندي إسهال، وين أقرب مستوصف؟"),
        Topic(R.drawable.ic3d_older_person, tr("غش", "الإغماء", "Fainting"), listOf(
            tr("فرد را به پشت بخوابانید و پاها را کمی بالا ببرید.", "مدّد الشخص على ظهره وارفع رجليه قليلًا.", "Lay the person on their back and raise the legs a little."),
            tr("لباس تنگ را شل کنید؛ هوای تازه برسد.", "فكّ الملابس الضيقة؛ ليصل الهواء.", "Loosen tight clothing; let fresh air in."),
            tr("اگر نفس می‌کشد ولی به هوش نمی‌آید، به پهلو (وضعیت بهبود) بخوابانید.", "إن كان يتنفس ولم يستفق فضعه على جنبه (وضعية الإفاقة).", "If breathing but not waking, turn them on their side (recovery position).")),
            tr("اگر نفس نمی‌کشد: کمک بخواهید و احیای قلبی‌ریوی (CPR) را شروع کنید.", "إن لم يتنفس: اطلب المساعدة وابدأ الإنعاش القلبي الرئوي.", "If not breathing: call for help and start CPR."), "أغمي عليه، نحتاج دكتور بسرعة"),
        Topic(R.drawable.ic3d_fire, tr("سوختگی", "الحروق", "Burns"), listOf(
            tr("محل سوختگی را ۲۰ دقیقه زیر آب خنک (نه یخ) بگیرید.", "ضع الحرق تحت ماء بارد (ليس ثلجًا) ٢٠ دقيقة.", "Cool the burn under cool (not ice) water for 20 minutes."),
            tr("انگشتر و ساعت را پیش از ورم درآورید.", "انزع الخواتم والساعة قبل التورّم.", "Remove rings and watches before swelling."),
            tr("با پوشش تمیز و غیرچسبنده (مثل نایلون تمیز) بپوشانید؛ کره یا خمیردندان نزنید.", "غطّه بغطاء نظيف غير لاصق؛ لا تضع زبدة أو معجون أسنان.", "Cover with a clean non-stick wrap; no butter or toothpaste.")),
            tr("سوختگی بزرگ، صورت، دست یا تناسلی = پزشک.", "حرق كبير أو في الوجه أو اليد = طبيب.", "Large burns or burns on face, hands or genitals = doctor."), "عنده حرق، نحتاج مساعدة طبية"),
    )
    const val SOURCES = "IFRC International First Aid, Resuscitation and Education Guidelines 2020 • WHO: Oral Rehydration Salts"
}

@Composable
fun FirstAidScreen(onBack: () -> Unit) {
    var open by remember { mutableIntStateOf(-1) }
    ScreenScaffold(tr("کمک‌های اولیه", "الإسعافات الأولية", "First aid"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("راهنمای عمومی و خلاصه؛ جایگزین پزشک یا امدادگر نیست. هنوز توسط پزشک این برنامه بازبینی نشده است.", "دليل عام مختصر؛ لا يغني عن الطبيب أو المسعف. لم يراجعه طبيب التطبيق بعد.", "General summary; not a substitute for a doctor or first-aider. Not yet reviewed by a physician for this app."), Ash.Red)
            FirstAidContent.all().forEachIndexed { i, t ->
                AshCard(Modifier.animateContentSize().pressable({ open = if (open == i) -1 else i }, RoundedCornerShape(24.dp))) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon3D(t.icon, 40.dp); Spacer(Modifier.width(10.dp)); Text(t.title, color = Ash.Cream, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(if (open == i) "▴" else "▾", color = Ash.Muted) }
                    if (open == i) {
                        t.steps.forEachIndexed { j, s -> Text(n(j + 1) + ". " + s, color = Ash.Cream, modifier = Modifier.padding(top = 6.dp)) }
                        IconText(R.drawable.ic3d_warning, t.danger, color = Ash.Red, modifier = Modifier.padding(top = 8.dp))
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Surface).padding(12.dp)) { Text(t.arabic, color = Ash.GoldLight, fontSize = 20.sp) }
                    }
                }
            }
            Text(tr("منابع: ", "المصادر: ", "Sources: ") + FirstAidContent.SOURCES, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun MedsScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val meds by app.health.meds.collectAsState()
    var name by remember { mutableStateOf("") }
    var generic by remember { mutableStateOf("") }
    var dose by remember { mutableStateOf("") }
    var times by remember { mutableStateOf("08:00, 20:00") }
    var local by remember { mutableStateOf(true) }
    var tripDays by remember { mutableStateOf(app.health.getLong("med_trip_days").takeIf { it > 0 }?.toInt() ?: 14) }
    var cardFor by remember { mutableStateOf<Medication?>(null) }
    var boxFor by remember { mutableStateOf<String?>(null) }
    var viewBox by remember { mutableStateOf<String?>(null) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // N7: photo of the medicine box, kept encrypted in the document wallet (AES-GCM).
    val boxPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = boxFor
        if (uri != null && id != null) scope.launch(Dispatchers.IO) {
            runCatching {
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching
                val scale = minOf(1f, 1600f / maxOf(bmp.width, bmp.height))
                val sc = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                val out = java.io.ByteArrayOutputStream(); sc.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
                val m = app.health.meds.value.firstOrNull { it.id == id } ?: return@runCatching
                val doc = app.docs.add(tr("جعبهٔ دارو: ", "علبة الدواء: ", "Medicine box: ") + m.name, "medbox", "", out.toByteArray())
                m.boxDoc?.let { old -> runCatching { app.docs.remove(old) } }
                app.health.saveMed(m.copy(boxDoc = doc.id))
            }
        }
    }
    cardFor?.let { m -> MedArabicCard(m) { cardFor = null }; return }
    viewBox?.let { v ->
        val bytes = remember(v) { app.docs.read(v) }
        val bmp = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
        DisposableEffect(Unit) {
            val w = (context as? Activity)?.window; w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black).pressable({ viewBox = null }, RoundedCornerShape(0.dp)), contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth()) else Text(tr("باز نشد", "تعذّر الفتح", "Could not open"), color = Ash.Red)
        }
        return
    }
    ScreenScaffold(tr("یادآور و کارت دارو", "تذكير الدواء وبطاقته", "Medication reminder & card"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("ستاد اربعین: ورود داروهای کدئین‌دار و برخی داروهای ترک اعتیاد به عراق ممنوع است؛ نام دارو و نسخه را همراه داشته باشید.", "مقر الأربعين: يُمنع إدخال الأدوية التي تحتوي على الكودايين وبعض أدوية علاج الإدمان إلى العراق؛ احمل اسم الدواء والوصفة.", "Arbaeen HQ: medicines containing codeine and some addiction-treatment drugs may not be taken into Iraq; carry the drug name and prescription."), Ash.Gold)
            Text(tr("منبع: ", "المصدر: ", "Source: ") + ir.ashganharam.app.core.pilgrim.MedCard.SRC_BAN.title + " — " + ir.ashganharam.app.core.pilgrim.MedCard.SRC_BAN.date, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            AshCard {
                Text(tr("روزهای سفر (برای شمارش قرص)", "أيام الرحلة (لعدّ الحبوب)", "Trip days (for the pill count)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 10, 14, 21, 30).forEach { d ->
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (tripDays == d) Ash.Gold else Ash.Surface)
                            .pressable({ tripDays = d; app.health.putLong("med_trip_days", d.toLong()) }, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Text(Geo.faDigits("$d"), color = if (tripDays == d) Color(0xFF1A1206) else Ash.Cream)
                        }
                    }
                }
                Text(tr("به‌اضافهٔ ۳ روز ذخیره برای تأخیر در بازگشت.", "مع ٣ أيام احتياط لتأخر العودة.", "Plus 3 spare days in case the return is delayed."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            meds.forEach { m ->
                val banned = ir.ashganharam.app.core.pilgrim.MedCard.banned(m.name) || ir.ashganharam.app.core.pilgrim.MedCard.banned(m.generic)
                AshCard(borderColor = if (banned) Ash.Red else Ash.Border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.ic3d_pill, 36.dp); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name + (if (m.generic.isNotBlank()) " (" + m.generic + ")" else ""), color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(listOf(m.dose, Geo.faDigits(m.times.joinToString("، ")), if (m.followLocal) tr("ساعت محلی", "التوقيت المحلي", "local time") else tr("ساعت ایران", "توقيت إيران", "Iran time")).filter { it.isNotBlank() }.joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            m.nextFire(System.currentTimeMillis(), java.util.TimeZone.getDefault().id)?.let { Text(tr("بعدی: ", "التالي: ", "Next: ") + hm(it), color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall) }
                            Text(tr("برای ", "لـ ", "For ") + Geo.faDigits("$tripDays") + tr(" روز سفر: ", " يوم سفر: ", " trip days: ") + Geo.faDigits("${ir.ashganharam.app.core.pilgrim.MedCard.pillsNeeded(m.perDay, tripDays)}") + tr(" نوبت (با ۳ روز ذخیره)", " جرعة (مع ٣ أيام احتياط)", " doses (with 3 spare days)"), color = Ash.Cream, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("×", color = Ash.Muted, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).pressable({ MedAlarm.cancel(context, m.id); m.boxDoc?.let { runCatching { app.docs.remove(it) } }; app.health.removeMed(m.id) }, CircleShape).padding(10.dp))
                    }
                    if (banned) IconText(R.drawable.ic3d_warning, tr("این دارو کدئین دارد؛ ورودش به عراق ممنوع اعلام شده است. پیش از سفر با پزشک دربارهٔ جایگزین مشورت کنید.", "هذا الدواء يحتوي على الكودايين؛ أُعلن منع إدخاله إلى العراق. استشر طبيبك عن بديل قبل السفر.", "This medicine contains codeine; taking it into Iraq has been announced as banned. Ask your doctor about an alternative before travelling."), color = Ash.Red, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GoldButton(tr("کارت عربی", "بطاقة عربية", "Arabic card"), { cardFor = m }, Modifier.weight(1f))
                        GoldButton(if (m.boxDoc == null) tr("عکس جعبه", "صورة العلبة", "Box photo") else tr("دیدن جعبه", "عرض العلبة", "View box"), {
                            if (m.boxDoc == null) { boxFor = m.id; boxPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } else viewBox = m.boxDoc
                        }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    }
                }
            }
            AshCard {
                Text(tr("داروی تازه", "دواء جديد", "New medication"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp)); AshField(name, { name = it.take(40) }, tr("نام دارو (روی جعبه)", "اسم الدواء (على العلبة)", "Name (on the box)"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(generic, { generic = it.take(60) }, tr("نام ژنریک / مادهٔ مؤثر (مثلاً Metformin)", "الاسم العلمي / المادة الفعالة", "Generic name / active ingredient"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(dose, { dose = it.take(40) }, tr("مقدار (مثلاً ۵۰۰ میلی‌گرم، یک قرص)", "الجرعة", "Dose"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(times, { times = it.take(60) }, tr("ساعت‌ها: 08:00, 20:00", "الأوقات: 08:00, 20:00", "Times: 08:00, 20:00"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Text))
                if (ir.ashganharam.app.core.pilgrim.MedCard.banned(name) || ir.ashganharam.app.core.pilgrim.MedCard.banned(generic))
                    IconText(R.drawable.ic3d_warning, tr("کدئین‌دار — ورود به عراق ممنوع اعلام شده", "يحتوي على الكودايين — ممنوع إدخاله", "Contains codeine — announced as banned in Iraq"), color = Ash.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                SettingsSwitch(tr("ساعت محلی همان‌جا که هستم", "التوقيت المحلي حيث أكون", "Local time where I am"), tr("خاموش = همیشه به ساعت ایران (برای داروهای دقیق مثل انسولین با پزشک مشورت کنید)", "مطفأ = دائمًا بتوقيت إيران", "Off = always Iran time (ask your doctor for time-critical drugs)"), local, null) { local = it }
                val parsed = times.split(',', '،', ' ').map { it.trim() }.filter { it.isNotEmpty() }
                val ok = name.isNotBlank() && parsed.isNotEmpty() && parsed.all { Medication.validTime(it) }
                GoldButton(tr("افزودن", "إضافة", "Add"), {
                    app.health.saveMed(Medication(ir.ashganharam.app.mesh.Envelope.newId().take(10), name.trim(), dose.trim(), parsed.map { t -> t.split(':').let { "%02d:%02d".format(it[0].toInt(), it[1].toInt()) } }, local, generic = generic.trim()))
                    MedAlarm.rescheduleAll(context); name = ""; dose = ""; generic = ""
                    if (android.os.Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = ok)
            }
        }
    }
}

/** N7: full-screen Arabic card for a pharmacy or medical mawkib (big text, max brightness). */
@Composable
private fun MedArabicCard(m: Medication, onClose: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val w = (context as? Activity)?.window
        val old = w?.attributes?.screenBrightness
        w?.let { it.attributes = it.attributes.apply { screenBrightness = 1f } }
        onDispose { w?.let { it.attributes = it.attributes.apply { screenBrightness = old ?: -1f } } }
    }
    androidx.activity.compose.BackHandler { onClose() }
    Column(Modifier.fillMaxSize().background(Color.White).pressable(onClose, RoundedCornerShape(0.dp)).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(ir.ashganharam.app.core.pilgrim.MedCard.arabicCard(m.generic, m.name, m.dose), color = Color.Black, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 44.sp)
        Spacer(Modifier.height(18.dp))
        Text(m.name + (if (m.generic.isNotBlank()) " — " + m.generic else ""), color = Color.DarkGray, fontSize = 22.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Text(tr("برای بستن بزنید", "اضغط للإغلاق", "Tap to close"), color = Color.Gray, style = MaterialTheme.typography.labelMedium)
    }
}

/** Feature 30: encrypted document wallet (FLAG_SECURE while open). */
@Composable
fun DocsScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val docs by app.docs.docs.collectAsState()
    var viewing by remember { mutableStateOf<String?>(null) }
    var kind by remember { mutableStateOf("passport") }
    var expiry by remember { mutableStateOf("") }
    DisposableEffect(Unit) {
        val w = (context as? Activity)?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val kinds = listOf("passport" to tr("گذرنامه", "جواز السفر", "Passport"), "visa" to tr("روادید", "التأشيرة", "Visa"), "insurance" to tr("بیمه", "التأمين", "Insurance"), "ticket" to tr("بلیت", "التذكرة", "Ticket"), "other" to tr("سایر", "أخرى", "Other"))
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching {
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching
                val scale = minOf(1f, 2000f / maxOf(bmp.width, bmp.height))
                val s = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                val out = java.io.ByteArrayOutputStream(); s.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                app.docs.add(kinds.first { it.first == kind }.second, kind, expiry.trim(), out.toByteArray())
            }
        }
    }
    val v = viewing
    if (v != null) {
        val bytes = remember(v) { app.docs.read(v) }
        val bmp = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
        Box(Modifier.fillMaxSize().background(Color.Black).pressable({ viewing = null }, RoundedCornerShape(0.dp)), contentAlignment = Alignment.Center) {
            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth()) else Text(tr("باز نشد", "تعذّر الفتح", "Could not open"), color = Ash.Red)
        }
        return
    }
    ScreenScaffold(tr("کیف مدارک", "محفظة الوثائق", "Document wallet"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("عکس مدارک با AES-256-GCM و کلید امن گوشی رمزنگاری و فقط روی همین گوشی نگه داشته می‌شود. از این صفحه نمی‌شود عکس صفحه گرفت.", "تُشفّر صور الوثائق بـAES-256-GCM ومفتاح الهاتف الآمن وتبقى على الهاتف. لا يمكن تصوير هذه الشاشة.", "Document photos are encrypted (AES-256-GCM, phone's secure key) and stay on this phone. Screenshots are blocked here."))
            docs.forEach { d ->
                AshCard(Modifier.pressable({ viewing = d.id }, RoundedCornerShape(24.dp))) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(if (d.kind == "ticket") R.drawable.ic3d_receipt else R.drawable.ic3d_passport_control, 36.dp); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.title, color = Ash.Cream, fontWeight = FontWeight.Bold)
                            if (d.expiry.isNotBlank()) Text(tr("انقضا: ", "الانتهاء: ", "Expires: ") + Geo.faDigits(d.expiry), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("×", color = Ash.Muted, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).pressable({ app.docs.remove(d.id) }, CircleShape).padding(10.dp))
                    }
                }
            }
            AshCard {
                Text(tr("افزودن مدرک", "إضافة وثيقة", "Add a document"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    kinds.take(4).forEach { (k, l) -> Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (kind == k) Ash.Gold else Ash.Surface).pressable({ kind = k }, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) { Text(l, color = if (kind == k) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium) } }
                }
                AshField(expiry, { expiry = it.take(10) }, tr("تاریخ انقضا (اختیاری) 2026-09-30", "تاريخ الانتهاء (اختياري)", "Expiry date (optional) 2026-09-30"), singleLine = true)
                GoldButton(tr("انتخاب عکس", "اختيار صورة", "Pick a photo"), { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
    }
}

/** Feature 31: trip expenses and who owes whom (dinar by default). */
@Composable
fun ExpensesScreen(app: AshganApplication, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val list by app.health.expenses.collectAsState()
    var people by remember { mutableStateOf(app.health.people.ifEmpty { listOf(app.profile.name.ifBlank { tr("من", "أنا", "Me") }) }) }
    var newPerson by remember { mutableStateOf("") }
    var payer by remember { mutableStateOf(people.first()) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("IQD") }
    var among by remember { mutableStateOf(people.toSet()) }
    val caravans by app.caravan.caravans.collectAsState(initial = emptyList())
    var shared by remember { mutableStateOf(false) }
    ScreenScaffold(tr("دفتر خرج سفر", "دفتر مصاريف الرحلة", "Trip expenses"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("IQD", "IRR", "USD").forEach { cur ->
                val t = Ledger.settle(Ledger.balances(list, cur))
                if (t.isNotEmpty()) AshCard(borderColor = Ash.Gold.copy(alpha = 0.5f)) {
                    Text(tr("تسویه ", "التسوية ", "Settle up ") + cur, color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    t.forEach { (from, to, x) -> Text(from + tr(" به ", " إلى ", " → ") + to + ": " + n("%,d".format(x)), color = Ash.Cream) }
                }
            }
            AshCard {
                Text(tr("همسفرها", "رفاق السفر", "Travel companions"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Text(people.joinToString("، "), color = Ash.Cream)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    AshField(newPerson, { newPerson = it.take(30) }, tr("نام", "الاسم", "Name"), Modifier.weight(1f), singleLine = true)
                    Spacer(Modifier.width(6.dp))
                    GoldButton("+", { people = (people + newPerson.trim()).distinct(); app.health.people = people; among = among + newPerson.trim(); newPerson = "" }, enabled = newPerson.isNotBlank())
                }
            }
            AshCard {
                Text(tr("خرج تازه", "مصروف جديد", "New expense"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Text(tr("پرداخت‌کننده", "الدافع", "Paid by"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                FlowChips(people, setOf(payer)) { payer = it }
                Text(tr("بین", "بين", "Split among"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                FlowChips(people, among) { among = if (it in among) among - it else among + it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AshField(amount, { amount = it.filter { c -> c.isDigit() || c in '۰'..'۹' }.take(12) }, tr("مبلغ", "المبلغ", "Amount"), Modifier.weight(1f), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Spacer(Modifier.width(6.dp))
                    listOf("IQD", "IRR", "USD").forEach { cur -> Box(Modifier.padding(2.dp).clip(RoundedCornerShape(10.dp)).background(if (currency == cur) Ash.Gold else Ash.Surface).pressable({ currency = cur }, RoundedCornerShape(10.dp)).padding(6.dp)) { Text(cur, color = if (currency == cur) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelSmall) } }
                }
                AshField(note, { note = it.take(40) }, tr("بابت (ناهار، تاکسی...)", "لأجل (غداء، تاكسي...)", "For (lunch, taxi…)"), Modifier.padding(top = 6.dp), singleLine = true)
                val amt = ir.ashganharam.app.core.safety.Phone.clean(amount).filter { it.isDigit() }.toLongOrNull() ?: 0L
                GoldButton(tr("ثبت", "تسجيل", "Add"), {
                    app.health.saveExpense(Expense(ir.ashganharam.app.mesh.Envelope.newId().take(10), payer, amt, currency, people.filter { it in among }, note.trim(), System.currentTimeMillis()))
                    amount = ""; note = ""
                }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = amt > 0 && among.isNotEmpty())
            }
            list.sortedByDescending { it.atMs }.forEach { e ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Surface).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.payer + ": " + n("%,d".format(e.amount)) + " " + e.currency, color = Ash.Cream)
                        Text((if (e.note.isNotBlank()) e.note + " • " else "") + e.among.joinToString("، "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("×", color = Ash.Muted, fontSize = 20.sp, modifier = Modifier.clip(CircleShape).pressable({ app.health.removeExpense(e.id) }, CircleShape).padding(8.dp))
                }
            }
            val active = caravans.filter { it.status == "active" }
            if (active.isNotEmpty() && list.isNotEmpty()) GoldButton(if (shared) tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓") else tr("فرستادن خلاصهٔ تسویه به کاروان (رمزنگاری‌شده)", "إرسال ملخص التسوية للقافلة (مشفّر)", "Send the settle-up summary to the caravan (encrypted)"), {
                val text = tr("تسویهٔ خرج سفر:\n", "تسوية المصاريف:\n", "Trip settle-up:\n") + listOf("IQD", "IRR", "USD").flatMap { cur -> Ledger.settle(Ledger.balances(list, cur)).map { (a, b, x) -> "$a → $b: ${"%,d".format(x)} $cur" } }.joinToString("\n")
                scope.launch { app.caravan.sendText(active.first().groupId, text); shared = true }
            }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.GoldLight)
        }
    }
}

@Composable
private fun FlowChips(items: List<String>, selected: Set<String>, onTap: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        items.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { p -> Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (p in selected) Ash.Gold else Ash.Surface).pressable({ onTap(p) }, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) { Text(p, color = if (p in selected) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium) } }
            }
        }
    }
}

/** Feature 32: prayer requests and proxy pilgrimage with «done». */
@Composable
fun RequestsScreen(app: AshganApplication, onBack: () -> Unit) {
    val list by app.health.requests.collectAsState()
    var name by remember { mutableStateOf("") }
    var niyaba by remember { mutableStateOf(false) }
    ScreenScaffold(tr("التماس دعا و نیابت", "طلبات الدعاء والنيابة", "Prayer requests"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoBanner(tr("نزدیک حرم‌ها (کربلا، نجف، کاظمین، سامرا) یادآوری می‌کند.", "يذكّرك قرب العتبات (كربلاء، النجف، الكاظمية، سامراء).", "You are reminded near the shrines (Karbala, Najaf, Kadhimiya, Samarra)."))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AshField(name, { name = it.take(50) }, tr("نام", "الاسم", "Name"), Modifier.weight(1f), singleLine = true)
                Spacer(Modifier.width(6.dp))
                GoldButton("+", { app.health.saveRequest(Request(ir.ashganharam.app.mesh.Envelope.newId().take(10), name.trim(), if (niyaba) Request.NIYABA else Request.DUA, false)); name = "" }, enabled = name.isNotBlank())
            }
            SettingsSwitch(tr("نایب‌الزیاره", "نائب الزيارة", "Proxy pilgrimage"), null, niyaba, null) { niyaba = it }
            list.sortedBy { it.done }.forEach { r ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(r.done, { app.health.saveRequest(r.copy(done = it)) }, colors = CheckboxDefaults.colors(checkedColor = Ash.Green))
                    Column(Modifier.weight(1f)) {
                        Text(r.name, color = if (r.done) Ash.Muted else Ash.Cream)
                        Text(if (r.kind == Request.NIYABA) tr("نیابت", "نيابة", "Proxy") else tr("التماس دعا", "دعاء", "Prayer"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("×", color = Ash.Muted, fontSize = 20.sp, modifier = Modifier.clip(CircleShape).pressable({ app.health.removeRequest(r.id) }, CircleShape).padding(10.dp))
                }
            }
        }
    }
}

/** Feature 33: tasbih with the volume keys, vibration and a goal. */
@Composable
fun TasbihScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    var t by remember { mutableStateOf(app.health.tasbih) }
    val focus = remember { FocusRequester() }
    val reduce = LocalReduceMotion.current
    var bump by remember { mutableIntStateOf(0) }
    val s by animateFloatAsState(if (bump % 2 == 0) 1f else 1.06f, if (reduce) snap() else spring(dampingRatio = 0.4f, stiffness = 600f), label = "b")
    fun tap() {
        val nt = t.tap(); t = nt; app.health.tasbih = nt; bump++
        ir.ashganharam.app.service.SafetyWatch.vibrate(context, if (nt.completedRound) longArrayOf(0, 120, 80, 250) else longArrayOf(0, 25))
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    ScreenScaffold(tr("تسبیح", "المسبحة", "Tasbih"), onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp).focusRequester(focus).focusable()
            .onPreviewKeyEvent { e -> if ((e.key == Key.VolumeUp || e.key == Key.VolumeDown)) { if (e.type == KeyEventType.KeyDown) tap(); true } else false },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(33, 34, 100, 0).forEach { g -> Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (t.goal == g) Ash.Gold else Ash.Surface).pressable({ t = Tasbih(0, g, 0); app.health.tasbih = t }, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) { Text(if (g == 0) "∞" else n(g), color = if (t.goal == g) Color(0xFF1A1206) else Ash.Cream) } }
            }
            Box(Modifier.size(240.dp).scale(s).clip(CircleShape).background(Ash.Surface).border(3.dp, Ash.Gold, CircleShape).pressable({ tap() }, CircleShape), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon3D(R.drawable.ic3d_prayer_beads, 56.dp)
                    Text(n(t.count), color = Ash.GoldLight, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                    if (t.goal > 0) Text(tr("از ", "من ", "of ") + n(t.goal), color = Ash.Muted)
                }
            }
            Text(tr("دور: ", "الدورات: ", "Rounds: ") + n(t.rounds), color = Ash.Cream)
            Text(tr("دکمه‌های صدا هم می‌شمارند.", "أزرار الصوت تعدّ أيضًا.", "The volume keys count too."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            GoldButton(tr("صفر کردن", "تصفير", "Reset"), { t = Tasbih(0, t.goal, 0); app.health.tasbih = t }, color = Ash.Surface, textColor = Ash.GoldLight)
        }
    }
}

/** Feature 29: survival mode — black, no animation, only SOS and caravan. */
@Composable
fun SurvivalScreen(app: AshganApplication, nav: Navigator) {
    val st by app.mesh.state.collectAsState()
    val bat by app.mesh.battery.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(20.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("حالت بقا", "وضع البقاء", "Survival mode"), color = Color(0xFF8A7A5A), fontSize = 18.sp)
            Text((bat.pct?.let { Geo.faDigits("$it") + "٪ • " } ?: "") + Geo.faDigits("${st.connectedCount}") + tr(" گوشی نزدیک", " هاتف قريب", " nearby"), color = Color(0xFF8A7A5A))
            Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF5A1010)).pressable({ nav.go(Route.Emergency) }, RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
                Text("SOS", color = Color(0xFFE0B0B0), fontSize = 44.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF1A1A12)).pressable({ nav.go(Route.Caravans) }, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Text(tr("کاروان", "القافلة", "Caravan"), color = Color(0xFFB09A6A), fontSize = 26.sp)
            }
            Text(tr("خروج از حالت بقا", "الخروج من وضع البقاء", "Leave survival mode"), color = Color(0xFF6A6A6A), modifier = Modifier.clip(RoundedCornerShape(12.dp)).pressable({ app.settings.setFlag(Keys.SURVIVAL_MODE, false) }, RoundedCornerShape(12.dp)).padding(12.dp))
        }
    }
}
