package ir.ashganharam.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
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
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.safety.Dependent
import ir.ashganharam.app.core.safety.LostCard
import ir.ashganharam.app.core.safety.MedicalProfile
import ir.ashganharam.app.core.safety.Morse
import ir.ashganharam.app.core.safety.Phone
import ir.ashganharam.app.service.LockCard
import ir.ashganharam.app.service.ReturnAlarm
import ir.ashganharam.app.service.SafetyWatch
import ir.ashganharam.app.service.SirenPlayer
import ir.ashganharam.app.service.Torch
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun fa(v: Any) = Geo.faDigits(v.toString())

/** Personal safety hub (roadmap §1, features 1–11). */
@Composable
fun SafetyScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val due by app.safety.returnDue.collectAsState()
    val fall by app.settings.flag(Keys.FALL_DETECT, false).collectAsState()
    val power by app.settings.flag(Keys.POWER_SOS, false).collectAsState()
    val bg by app.settings.flag(Keys.BG_SERVICE, true).collectAsState()
    ScreenScaffold(tr("ایمنی فردی", "السلامة الشخصية", "Personal safety"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsGroup(tr("اگر گم شدم", "إن تهتُ", "If I get lost"), 0) {
                SettingsRow(tr("کارت «گم شده‌ام» روی صفحهٔ قفل", "بطاقة «أنا تائه» على شاشة القفل", "«I'm lost» card on the lock screen"), tr("نام، کاروان، محل قرار و شمارهٔ مدیر به فارسی و عربی", "الاسم والقافلة ومكان اللقاء ورقم المسؤول بالفارسية والعربية", "Name, caravan, meeting point and leader's number in Persian and Arabic"), R.drawable.ic3d_identification_card) { nav.go(Route.LostCardEdit) }
                SettingsRow(tr("پروفایل پزشکی اضطراری", "الملف الطبي للطوارئ", "Emergency medical profile"), tr("گروه خون، حساسیت، دارو؛ رمزنگاری‌شده روی گوشی", "فصيلة الدم والحساسية والدواء؛ مشفّر على الهاتف", "Blood type, allergies, medication; encrypted on the phone"), R.drawable.ic3d_medical_symbol) { nav.go(Route.MedicalEdit) }
                SettingsRow(tr("کارت همراهان وابسته (کودک/سالمند)", "بطاقات المرافقين (طفل/مسن)", "Dependants' cards (child/elderly)"), tr("کارت QR برای چاپ یا مچ‌بند", "بطاقة QR للطباعة أو السوار", "QR card to print or put on a wristband"), R.drawable.ic3d_baby) { nav.go(Route.Dependents) }
                SettingsRow(tr("شناسهٔ گوشی من (IMEI)", "معرّف هاتفي (IMEI)", "My phone IDs (IMEI)"), tr("برای پیگیری اگر گوشی دزدیده شد؛ رمزنگاری‌شده", "للمتابعة إن سُرق الهاتف؛ مشفّر", "For follow-up if the phone is stolen; encrypted"), R.drawable.ic3d_mobile_phone) { nav.go(Route.PhoneIds) }
                SettingsRow(tr("حالت کودک / سالمند", "وضع الطفل / المسن", "Child / elderly mode"), tr("فقط دو دکمهٔ بزرگ؛ گوشی روی همین صفحه سنجاق می‌شود", "زرّان كبيران فقط؛ يُثبَّت الهاتف على هذه الشاشة", "Only two big buttons; the phone is pinned to this screen"), R.drawable.ic3d_older_person) { nav.go(Route.ChildMode) }
            }
            SettingsGroup(tr("علامت دادن", "الإشارة", "Signalling"), 1) {
                SettingsRow(tr("چراغ‌قوه و چشمک SOS (مورس)", "مصباح وومضات SOS (مورس)", "Flashlight and SOS flashes (Morse)"), tr("بدون فلاش: صفحهٔ سفید چشمک‌زن", "دون فلاش: شاشة بيضاء وامضة", "No flash: a flashing white screen"), R.drawable.ic3d_flashlight) { nav.go(Route.Signal) }
                SettingsRow(tr("سوت و آژیر بلند", "صافرة وإنذار عالٍ", "Loud whistle and siren"), tr("برای پیدا شدن در شلوغی", "ليعثروا عليك في الزحام", "So companions find you in a crowd"), R.drawable.ic3d_loudspeaker) { nav.go(Route.Signal) }
            }
            SettingsGroup(tr("درخواست کمک خودکار", "طلب مساعدة تلقائي", "Automatic help"), 2) {
                SettingsSwitch(tr("تشخیص زمین خوردن", "كشف السقوط", "Fall detection"),
                    tr("افتادن و بی‌حرکتی → ۳۰ ثانیه شمارش معکوس → SOS. فقط وقتی «کار در پس‌زمینه» روشن است.", "سقوط ثم سكون ← عدّ تنازلي ٣٠ ثانية ← SOS. فقط عند تشغيل «العمل في الخلفية».", "Fall then stillness → 30-second countdown → SOS. Only while «Run in the background» is on."),
                    fall, R.drawable.ic3d_warning) { app.settings.setFlag(Keys.FALL_DETECT, it); if (it && !bg) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }; SafetyWatch.sync(context) }
                SettingsSwitch(tr("SOS پنهان با ۵ بار زدن دکمهٔ پاور", "SOS خفي بخمس ضغطات على زر التشغيل", "Hidden SOS: press power 5 times"),
                    tr("بدون باز کردن برنامه؛ لرزش تأیید می‌کند. رفتار گوشی‌ها فرق دارد؛ یک بار امتحان کنید.", "دون فتح التطبيق؛ يؤكد الاهتزاز. تختلف الهواتف؛ جرّبه مرة.", "Without opening the app; a vibration confirms. Phones differ; try it once."),
                    power, R.drawable.ic3d_mobile_phone) { app.settings.setFlag(Keys.POWER_SOS, it); if (it && !bg) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }; SafetyWatch.sync(context) }
                SettingsRow(tr("تایمر «اگر برنگشتم»", "مؤقّت «إن لم أعد»", "«If I'm not back» timer"),
                    if (due > 0) tr("فعال تا ", "مفعّل حتى ", "Active until ") + clock(due) else tr("اگر تأیید نکنید، به کاروان هشدار می‌رود", "إن لم تؤكد يُرسل تنبيه للقافلة", "If you don't confirm, your caravan is alerted"),
                    R.drawable.ic3d_stopwatch) { nav.go(Route.ReturnTimerR) }
            }
            SettingsGroup(tr("دسترسی سریع به SOS", "وصول سريع إلى SOS", "Quick SOS access"), 3) {
                SettingsRow(tr("میان‌بر SOS روی صفحهٔ اصلی", "اختصار SOS على الشاشة الرئيسية", "SOS shortcut on the home screen"),
                    tr("کاشی «SOS» هم در نوار اعلان (تنظیمات سریع) هست؛ آیکون برنامه را نگه دارید تا SOS را ببینید.", "يوجد مربع «SOS» في الإعدادات السريعة أيضًا؛ اضغط مطولًا على أيقونة التطبيق.", "There is also an «SOS» Quick Settings tile; long-press the app icon for SOS."),
                    R.drawable.ic3d_mobile_phone_with_arrow) { ir.ashganharam.app.service.SosShortcuts.requestPin(context) }
            }
            InfoBanner(tr("ویجت صفحهٔ اصلی: صفحهٔ اصلی گوشی را نگه دارید ← ویجت‌ها ← «عاشقان حرم». SOS با یک لمس، نماز بعدی، محل قرار و ساعت ایران/عراق.", "ودجة الشاشة الرئيسية: اضغط مطولًا على الشاشة الرئيسية ← الودجات ← «عشّاق الحرم».", "Home-screen widget: long-press the home screen → Widgets → «Ashgan Haram»."))
        }
    }
}

private fun clock(t: Long) = Geo.faDigits(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(t)))

@Composable
fun LostCardEditScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val cur by app.safety.card.collectAsState()
    var name by remember { mutableStateOf(cur.name.ifBlank { app.profile.name }) }
    var caravan by remember { mutableStateOf(cur.caravan) }
    var meet by remember { mutableStateOf(cur.meetingPoint) }
    var phone by remember { mutableStateOf(cur.leaderPhone) }
    var lock by remember { mutableStateOf(cur.showOnLockScreen) }
    var med by remember { mutableStateOf(cur.includeMedical) }
    var saved by remember { mutableStateOf(false) }
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { LockCard.update(context) }
    ScreenScaffold(tr("کارت «گم شده‌ام»", "بطاقة «أنا تائه»", "«I'm lost» card"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("اگر گم شوید، هر کسی بدون باز کردن قفل گوشی این کارت را روی صفحهٔ قفل می‌بیند. فقط چیزی بنویسید که دیدنش برای غریبه‌ها اشکالی ندارد.", "إن تهت، يرى أي شخص هذه البطاقة على شاشة القفل دون فتح الهاتف. اكتب فقط ما لا بأس أن يراه الغرباء.", "If you get lost, anyone sees this card on the lock screen without unlocking. Write only what strangers may see."))
            AshField(name, { name = it.take(60) }, tr("نام", "الاسم", "Name"), singleLine = true)
            AshField(caravan, { caravan = it.take(60) }, tr("نام کاروان", "اسم القافلة", "Caravan name"), singleLine = true)
            AshField(meet, { meet = it.take(120) }, tr("محل قرار (مثلاً عمود ۸۵۰ یا نام موکب)", "مكان اللقاء (مثلًا عمود ٨٥٠ أو اسم الموكب)", "Meeting point (e.g. pillar 850 or a mawkib)"))
            AshField(phone, { phone = it.take(24) }, tr("شمارهٔ مدیر کاروان", "رقم مسؤول القافلة", "Caravan leader's number"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
            if (phone.isNotBlank() && !Phone.valid(phone)) Text(tr("شماره کامل نیست.", "الرقم غير مكتمل.", "The number looks incomplete."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
            SettingsSwitch(tr("نمایش روی صفحهٔ قفل", "العرض على شاشة القفل", "Show on the lock screen"), tr("اعلان دائمی بی‌صدا", "إشعار دائم صامت", "A silent ongoing notification"), lock, R.drawable.ic3d_locked) { lock = it }
            SettingsSwitch(tr("پروفایل پزشکی را هم نشان بده", "اعرض الملف الطبي أيضًا", "Also show the medical profile"), null, med, R.drawable.ic3d_medical_symbol) { med = it }
            val preview = LostCard(name, caravan, meet, phone, lock, med).lines(app.safety.medical.value)
            AshCard(borderColor = Ash.Gold.copy(alpha = 0.6f)) { preview.forEachIndexed { i, l -> Text(l, color = if (i == 0) Ash.GoldLight else Ash.Cream, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal) } }
            GoldButton(tr("ذخیره", "حفظ", "Save"), {
                app.safety.setCard(LostCard(name.trim(), caravan.trim(), meet.trim(), phone.trim(), lock, med))
                if (lock && Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS) else LockCard.update(context)
                saved = true
            }, Modifier.fillMaxWidth())
            if (saved) Text(tr("ذخیره شد ✓ اگر روی صفحهٔ قفل دیده نمی‌شود، در تنظیمات گوشی «نمایش محتوای اعلان روی صفحهٔ قفل» را روشن کنید.", "حُفظ ✓ إن لم تظهر على شاشة القفل ففعّل «إظهار محتوى الإشعارات على شاشة القفل».", "Saved ✓ If it does not show on the lock screen, enable «show notification content on the lock screen» in phone settings."), color = Ash.Green, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun MedicalEditScreen(app: AshganApplication, onBack: () -> Unit) {
    val cur by app.safety.medical.collectAsState()
    var blood by remember { mutableStateOf(cur.bloodType) }
    var allergies by remember { mutableStateOf(cur.allergies) }
    var meds by remember { mutableStateOf(cur.medications) }
    var cond by remember { mutableStateOf(cur.conditions) }
    var sos by remember { mutableStateOf(cur.attachToSos) }
    var saved by remember { mutableStateOf(false) }
    ScreenScaffold(tr("پروفایل پزشکی اضطراری", "الملف الطبي للطوارئ", "Emergency medical profile"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("این اطلاعات با کلید امن گوشی رمزنگاری و فقط روی همین گوشی نگه داشته می‌شود. فقط اگر خودتان اجازه دهید، به درخواست کمک (SOS) پیوست می‌شود و آن وقت هر کسی که SOS را ببیند آن را می‌خواند.", "تُشفّر هذه المعلومات بمفتاح الهاتف الآمن وتبقى عليه. لا تُرفق بطلب المساعدة إلا بإذنك، وعندها يقرؤها كل من يرى الطلب.", "Encrypted with the phone's secure key and kept on this phone. Attached to an SOS only if you allow it — then anyone who sees the SOS can read it."))
            Text(tr("گروه خون", "فصيلة الدم", "Blood type"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll2()) {
                (listOf("") + MedicalProfile.BLOOD_TYPES).forEach { b ->
                    val sel = blood == b
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) Ash.Gold else Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(12.dp))
                        .pressable({ blood = b }, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(if (b.isEmpty()) tr("نمی‌دانم", "لا أعرف", "Unknown") else b, color = if (sel) Color(0xFF1A1206) else Ash.Cream)
                    }
                }
            }
            AshField(allergies, { allergies = it.take(120) }, tr("حساسیت‌ها (دارو، غذا...)", "الحساسية (دواء، طعام...)", "Allergies (drugs, food…)"))
            AshField(meds, { meds = it.take(160) }, tr("داروهای مصرفی", "الأدوية", "Medications"))
            AshField(cond, { cond = it.take(160) }, tr("بیماری‌ها (دیابت، قلب، صرع...)", "الأمراض (سكري، قلب، صرع...)", "Conditions (diabetes, heart, epilepsy…)"))
            SettingsSwitch(tr("پیوست به درخواست کمک (SOS)", "إرفاق بطلب المساعدة (SOS)", "Attach to help requests (SOS)"), tr("با رضایت صریح شما؛ هر وقت بخواهید خاموش کنید", "بموافقتك الصريحة؛ أوقفه متى شئت", "With your explicit consent; turn off any time"), sos, R.drawable.ic3d_police_car_light) { sos = it }
            GoldButton(tr("ذخیره", "حفظ", "Save"), { app.safety.setMedical(MedicalProfile(blood, allergies.trim(), meds.trim(), cond.trim(), sos)); saved = true }, Modifier.fillMaxWidth())
            if (saved) Text(tr("ذخیره شد ✓", "حُفظ ✓", "Saved ✓"), color = Ash.Green)
        }
    }
}

@Composable
private fun Modifier.horizontalScroll2(): Modifier = this.then(Modifier.horizontalScroll(rememberScrollState()))

@Composable
fun DependentsScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val list by app.safety.dependents.collectAsState()
    var editing by remember { mutableStateOf<Dependent?>(null) }
    val card by app.safety.card.collectAsState()
    ScreenScaffold(tr("کارت همراهان وابسته", "بطاقات المرافقين", "Dependants' cards"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("برای هر کودک یا سالمند یک کارت با QR بسازید و چاپ کنید یا عکسش را روی مچ‌بند بگذارید. هر کسی با هر برنامهٔ QR نام و شمارهٔ مدیر را می‌بیند؛ با «عاشقان حرم» مستقیم به مدیر پیام می‌دهد.", "أنشئ بطاقة QR لكل طفل أو مسن واطبعها أو ضعها على السوار. أي قارئ QR يُظهر الاسم ورقم المسؤول؛ ومع «عشّاق الحرم» تُرسل رسالة مباشرة إلى المسؤول.", "Make a QR card for each child or elderly companion; print it or put it on a wristband. Any QR reader shows the name and leader's number; Ashgan Haram messages the leader directly."))
            list.forEach { d ->
                AshCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(if (d.kind == Dependent.Kind.CHILD) R.drawable.ic3d_baby else R.drawable.ic3d_older_person, 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(listOf(d.age, d.caravan, d.leaderPhone).filter { it.isNotBlank() }.joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    val bmp = remember(d) { qrBitmap(d.qrText(), 360) }
                    Image(bmp.asImageBitmap(), null, Modifier.padding(top = 8.dp).size(160.dp).clip(RoundedCornerShape(8.dp)).align(Alignment.CenterHorizontally))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                        GoldButton(tr("تصویر کارت", "صورة البطاقة", "Card image"), { shareCard(context, d, pdf = false) }, Modifier.weight(1f))
                        GoldButton("PDF", { shareCard(context, d, pdf = true) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                        GoldButton(tr("ویرایش", "تعديل", "Edit"), { editing = d }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    }
                }
            }
            if (editing == null) GoldButton(tr("افزودن همراه وابسته", "إضافة مرافق", "Add a dependant"), {
                editing = Dependent(ir.ashganharam.app.mesh.Envelope.newId().take(12), "", Dependent.Kind.CHILD, "", "", card.caravan, card.leaderPhone, "")
            }, Modifier.fillMaxWidth())
            editing?.let { e -> DependentForm(app, e, onDone = { editing = null }) }
        }
    }
}

@Composable
private fun DependentForm(app: AshganApplication, d0: Dependent, onDone: () -> Unit) {
    var name by remember { mutableStateOf(d0.name) }
    var kind by remember { mutableStateOf(d0.kind) }
    var age by remember { mutableStateOf(d0.age) }
    var note by remember { mutableStateOf(d0.note) }
    var caravan by remember { mutableStateOf(d0.caravan) }
    var phone by remember { mutableStateOf(d0.leaderPhone) }
    var sendToMe by remember { mutableStateOf(d0.leaderKey.isNotBlank() || d0.name.isBlank()) }
    AshCard(borderColor = Ash.Gold.copy(alpha = 0.5f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Dependent.Kind.CHILD to tr("کودک", "طفل", "Child"), Dependent.Kind.ELDER to tr("سالمند", "مسن", "Elderly")).forEach { (k, l) ->
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (kind == k) Ash.Gold else Ash.Surface).pressable({ kind = k }, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(l, color = if (kind == k) Color(0xFF1A1206) else Ash.Cream)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        AshField(name, { name = it.take(60) }, tr("نام", "الاسم", "Name"), singleLine = true)
        Spacer(Modifier.height(6.dp)); AshField(age, { age = it.take(12) }, tr("سن", "العمر", "Age"), singleLine = true)
        Spacer(Modifier.height(6.dp)); AshField(note, { note = it.take(120) }, tr("نکتهٔ مهم (بیماری، زبان...)", "ملاحظة مهمة (مرض، لغة...)", "Important note (illness, language…)"))
        Spacer(Modifier.height(6.dp)); AshField(caravan, { caravan = it.take(60) }, tr("کاروان", "القافلة", "Caravan"), singleLine = true)
        Spacer(Modifier.height(6.dp)); AshField(phone, { phone = it.take(24) }, tr("شمارهٔ سرپرست یا مدیر", "رقم الولي أو المسؤول", "Guardian's or leader's number"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
        SettingsSwitch(tr("اسکن QR به من پیام خصوصی بدهد", "مسح QR يرسل لي رسالة خاصة", "Scanning messages me privately"), tr("کلید شبکهٔ این گوشی در QR قرار می‌گیرد", "يوضع مفتاح شبكة هذا الهاتف في QR", "This phone's network key is put in the QR"), sendToMe, null) { sendToMe = it }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GoldButton(tr("ذخیره", "حفظ", "Save"), {
                app.safety.saveDependent(d0.copy(name = name.trim(), kind = kind, age = age.trim(), note = note.trim(), caravan = caravan.trim(), leaderPhone = phone.trim(),
                    leaderKey = if (sendToMe) ir.ashganharam.app.mesh.MeshIdentity.senderKeyId else ""))
                onDone()
            }, Modifier.weight(1f), enabled = name.isNotBlank())
            if (d0.name.isNotBlank()) GoldButton(tr("حذف", "حذف", "Delete"), { app.safety.removeDependent(d0.id); onDone() }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Red)
            GoldButton(tr("انصراف", "إلغاء", "Cancel"), onDone, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Muted)
        }
    }
}

/** Renders a printable card (Persian + Arabic text and the QR) as PNG or PDF and opens the share sheet. */
private fun shareCard(context: android.content.Context, d: Dependent, pdf: Boolean) = runCatching {
    val w = 1000; val h = 600
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    drawCard(c, d, w, h)
    val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
    val f: java.io.File
    val mime: String
    if (pdf) {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())   // A4 at 72 dpi
        page.canvas.save(); page.canvas.translate(47f, 60f); page.canvas.scale(0.5f, 0.5f); drawCard(page.canvas, d, w, h); page.canvas.restore()
        doc.finishPage(page)
        f = java.io.File(dir, "card-${d.id}.pdf"); f.outputStream().use { doc.writeTo(it) }; doc.close(); mime = "application/pdf"
    } else {
        f = java.io.File(dir, "card-${d.id}.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }; mime = "image/png"
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), d.name))
}

private fun drawCard(c: android.graphics.Canvas, d: Dependent, w: Int, h: Int) {
    val bg = Paint().apply { color = 0xFFFFFFFF.toInt() }
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
    val gold = Paint().apply { color = 0xFFC99A43.toInt(); style = Paint.Style.STROKE; strokeWidth = 10f }
    c.drawRect(8f, 8f, w - 8f, h - 8f, gold)
    val qr = qrBitmap(d.qrText(), 380)
    c.drawBitmap(qr, 40f, (h - 380) / 2f, null)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt(); textSize = 44f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.RIGHT }
    val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF333333.toInt(); textSize = 32f; textAlign = Paint.Align.RIGHT }
    val x = w - 40f; var y = 90f
    c.drawText(if (d.kind == Dependent.Kind.CHILD) "کودک گمشده؟ — طفل تائه؟" else "همراه سالمند — مرافق مسن", x, y, p); y += 70
    c.drawText("نام / الاسم: ${d.name}", x, y, s); y += 52
    if (d.age.isNotBlank()) { c.drawText("سن / العمر: ${d.age}", x, y, s); y += 52 }
    if (d.caravan.isNotBlank()) { c.drawText("کاروان / القافلة: ${d.caravan}", x, y, s); y += 52 }
    if (d.leaderPhone.isNotBlank()) { c.drawText("تماس / اتصل: ${Phone.clean(d.leaderPhone)}", x, y, s.apply { color = 0xFFB00020.toInt() }); y += 52 }
    if (d.note.isNotBlank()) { c.drawText(d.note.take(40), x, y, s.apply { color = 0xFF333333.toInt() }); y += 52 }
    c.drawText("عاشقان حرم — عشّاق الحرم", x, h - 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC99A43.toInt(); textSize = 28f; textAlign = Paint.Align.RIGHT })
}

/** Feature 3: two huge buttons, screen pinned with startLockTask (API 21). Exit: hold the small lock 3 s, then the PIN. */
@Composable
fun ChildModeScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val card by app.safety.card.collectAsState()
    var pinned by remember { mutableStateOf(false) }
    var pinSetup by remember { mutableStateOf(!app.safety.hasChildPin()) }
    var pin by remember { mutableStateOf("") }
    var askExit by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var showCard by remember { mutableStateOf(false) }
    val reduce = LocalReduceMotion.current
    val pulse = if (reduce) 1f else rememberInfiniteTransition(label = "p").animateFloat(1f, 1.06f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s").value
    androidx.activity.compose.BackHandler(enabled = pinned) { askExit = true }
    if (pinSetup) {
        ScreenScaffold(tr("حالت کودک / سالمند", "وضع الطفل / المسن", "Child / elderly mode"), onBack) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoBanner(tr("یک رمز ۴ رقمی برای خروج از این حالت بگذارید (فقط بزرگ‌ترها بدانند). اندروید هنگام سنجاق کردن صفحه یک بار تأیید می‌خواهد.", "ضع رمزًا من ٤ أرقام للخروج من هذا الوضع (للكبار فقط). يطلب أندرويد تأكيدًا عند تثبيت الشاشة.", "Set a 4-digit PIN to leave this mode (for adults only). Android asks once to confirm screen pinning."))
                AshField(pin, { pin = it.filter(Char::isDigit).take(4) }, tr("رمز ۴ رقمی", "رمز من ٤ أرقام", "4-digit PIN"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                GoldButton(tr("ذخیره و شروع", "حفظ وبدء", "Save and start"), { app.safety.setChildPin(pin); pin = ""; pinSetup = false }, Modifier.fillMaxWidth(), enabled = pin.length == 4)
            }
        }
        return
    }
    LaunchedEffect(Unit) { runCatching { activity?.startLockTask(); pinned = true } }
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(20.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            if (card.name.isNotBlank()) Text(card.name, color = Ash.GoldLight, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Box(Modifier.fillMaxWidth().weight(1f).scale(pulse).clip(RoundedCornerShape(36.dp)).background(Ash.Red)
                .pressable({ showCard = true; if (!sent) { sent = true; scope.launch { SafetyWatch.sendAutoSos(app, tr("گم شده‌ام (حالت کودک/سالمند)", "أنا تائه (وضع الطفل/المسن)", "I'm lost (child/elderly mode)")) } } }, RoundedCornerShape(36.dp)),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon3D(R.drawable.ic3d_police_car_light, 96.dp)
                    Text("گم شده‌ام", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text("أنا تائه", color = Color.White, fontSize = 30.sp)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(36.dp)).background(Ash.Green)
                .pressable({ if (card.leaderPhone.isNotBlank()) runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Phone.clean(card.leaderPhone)))) } }, RoundedCornerShape(36.dp)),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon3D(R.drawable.ic3d_telephone_receiver, 96.dp)
                    Text("تماس با مدیر", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(if (card.leaderPhone.isBlank()) tr("شماره ثبت نشده", "لا رقم", "No number saved") else Geo.faDigits(Phone.clean(card.leaderPhone)), color = Color.White, fontSize = 22.sp)
                }
            }
            if (sent) Text(tr("درخواست کمک فرستاده شد. همین‌جا بمانید.", "أُرسل طلب المساعدة. ابقَ مكانك.", "Help request sent. Stay where you are."), color = Ash.GoldLight, fontSize = 20.sp, textAlign = TextAlign.Center)
        }
        Box(Modifier.align(Alignment.TopStart).size(44.dp).clip(CircleShape).background(Ash.Surface)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { askExit = true }) }, contentAlignment = Alignment.Center) { Icon3D(R.drawable.ic3d_locked, 26.dp) }
        AnimatedVisibility(showCard, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.White).pressable({ showCard = false }, RoundedCornerShape(0.dp)).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    card.lines(app.safety.medical.value).forEach { Text(it, color = Color.Black, fontSize = 24.sp, textAlign = TextAlign.Center) }
                }
            }
        }
        if (askExit) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
            AshCard(Modifier.padding(24.dp)) {
                Text(tr("رمز خروج", "رمز الخروج", "Exit PIN"), color = Ash.Cream)
                AshField(pin, { pin = it.filter(Char::isDigit).take(4) }, "••••", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    GoldButton(tr("خروج", "خروج", "Exit"), {
                        if (app.safety.checkChildPin(pin)) { runCatching { activity?.stopLockTask() }; pinned = false; askExit = false; pin = ""; onBack() } else pin = ""
                    }, Modifier.weight(1f), enabled = pin.length == 4)
                    GoldButton(tr("بماند", "ابقَ", "Stay"), { askExit = false; pin = "" }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Muted)
                }
            }
        }
    }
}

/** Features 5 and 6: flashlight, SOS Morse (torch or white screen), and the siren. */
@Composable
fun SignalScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val torch = remember { Torch(context) }
    val siren = remember { SirenPlayer(context) }
    var torchOn by remember { mutableStateOf(false) }
    var morse by remember { mutableStateOf(false) }
    var screenFlash by remember { mutableStateOf(false) }
    var flashOn by remember { mutableStateOf(false) }
    var sirenOn by remember { mutableStateOf(false) }
    val hasFlash = remember { torch.available() }
    DisposableEffect(Unit) { onDispose { torch.set(false); siren.stop(); setBrightness(context, null) } }
    LaunchedEffect(morse, screenFlash) {
        if (!morse) { if (!torchOn) torch.set(false); flashOn = false; return@LaunchedEffect }
        if (screenFlash) setBrightness(context, 1f)
        while (true) {
            Morse.timings("SOS").forEachIndexed { i, ms ->
                val on = i % 2 == 0
                if (screenFlash || !hasFlash) flashOn = on else torch.set(on)
                delay(ms)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ScreenScaffold(tr("چراغ‌قوه، مورس و آژیر", "مصباح ومورس وإنذار", "Flashlight, Morse and siren"), onBack) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AshCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.ic3d_flashlight, 48.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("چراغ‌قوه", "المصباح", "Flashlight"), color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(if (hasFlash) tr("فلاش دوربین", "فلاش الكاميرا", "Camera flash") else tr("این گوشی فلاش ندارد؛ از صفحهٔ سفید استفاده کنید", "لا فلاش؛ استخدم الشاشة البيضاء", "No flash; use the white screen"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (hasFlash) GoldButton(if (torchOn) tr("خاموش", "إطفاء", "Off") else tr("روشن", "تشغيل", "On"), { morse = false; torchOn = !torchOn; torch.set(torchOn) })
                    }
                }
                AshCard {
                    Text(tr("چشمک SOS به مورس (··· ——— ···)", "ومضات SOS بمورس (··· ——— ···)", "SOS in Morse (··· ——— ···)"), color = Ash.Cream, fontWeight = FontWeight.Bold)
                    Text(tr("برای علامت دادن در شب و شلوغی. همراهانتان را از دور خبر کنید.", "للإشارة ليلًا وفي الزحام.", "For signalling at night and in crowds."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        GoldButton(if (morse && !screenFlash) tr("توقف", "إيقاف", "Stop") else tr("با فلاش", "بالفلاش", "With flash"), { torchOn = false; screenFlash = false; morse = !(morse && !screenFlash) }, Modifier.weight(1f), enabled = hasFlash)
                        GoldButton(if (morse && screenFlash) tr("توقف", "إيقاف", "Stop") else tr("با صفحه", "بالشاشة", "With screen"), { torch.set(false); torchOn = false; screenFlash = true; morse = !(morse && screenFlash) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    }
                }
                AshCard(borderColor = if (sirenOn) Ash.Red else Ash.Border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.ic3d_loudspeaker, 48.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("سوت / آژیر بلند", "صافرة / إنذار عالٍ", "Whistle / loud siren"), color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(tr("دکمه را نگه دارید؛ با رها کردن قطع می‌شود. صدا روی بلندترین حالت هشدار پخش می‌شود.", "اضغط مطولًا؛ يتوقف عند الإفلات. يُشغَّل على أعلى صوت للمنبه.", "Hold the button; releasing stops it. Plays at full alarm volume."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(if (sirenOn) Ash.Red else Ash.Gold)
                        .pointerInput(Unit) { detectTapGestures(onPress = { sirenOn = true; runCatching { siren.start() }; tryAwaitRelease(); siren.stop(); sirenOn = false }) },
                        contentAlignment = Alignment.Center) {
                        Text(if (sirenOn) tr("در حال پخش…", "يعمل…", "Sounding…") else tr("نگه دارید برای آژیر", "اضغط مطولًا للإنذار", "Hold for the siren"), color = if (sirenOn) Color.White else Color(0xFF1A1206), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (morse && (screenFlash || !hasFlash)) Box(Modifier.fillMaxSize().background(if (flashOn) Color.White else Color.Black).pointerInput(Unit) { detectTapGestures { morse = false; setBrightness(context, null) } }, contentAlignment = Alignment.BottomCenter) {
            Text(tr("برای توقف لمس کنید", "المس للإيقاف", "Tap to stop"), color = Color.Gray, modifier = Modifier.padding(24.dp))
        }
    }
}

private fun setBrightness(context: android.content.Context, v: Float?) {
    val w = (context as? Activity)?.window ?: return
    val lp = w.attributes; lp.screenBrightness = v ?: android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; w.attributes = lp
}

/** Feature 8 screen: set or cancel the «if I'm not back» timer. */
@Composable
fun ReturnTimerScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val due by app.safety.returnDue.collectAsState()
    var hours by remember { mutableIntStateOf(2) }
    var mins by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    ScreenScaffold(tr("اگر برنگشتم", "إن لم أعد", "If I'm not back"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (due > 0) {
                val left = (due - now).coerceAtLeast(0) / 1000
                AshCard(borderColor = Ash.Gold) {
                    Text(tr("زمان باقی‌مانده", "الوقت المتبقي", "Time left"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    Text(fa(String.format(java.util.Locale.US, "%d:%02d:%02d", left / 3600, (left / 60) % 60, left % 60)), color = Ash.GoldLight, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    if (app.safety.returnNote.isNotBlank()) Text(app.safety.returnNote, color = Ash.Cream)
                }
                GoldButton(tr("برگشتم ✓", "عدتُ ✓", "I'm back ✓"), { ReturnAlarm.cancel(context) }, Modifier.fillMaxWidth(), color = Ash.Green)
                GoldButton(tr("۳۰ دقیقه بیشتر", "٣٠ دقيقة أخرى", "30 more minutes"), { ReturnAlarm.schedule(context, due - System.currentTimeMillis() + 30 * 60_000L, app.safety.returnNote) }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.GoldLight)
            } else {
                InfoBanner(tr("مثلاً «تا ۲ ساعت دیگر از حرم برمی‌گردم». اگر سر وقت «برگشتم» را نزنید، پیام هشدار و آخرین موقعیتتان به کاروان‌هایتان (رمزنگاری‌شده) فرستاده می‌شود.", "مثلًا «سأعود من الحرم خلال ساعتين». إن لم تضغط «عدتُ» في الوقت، تُرسل رسالة تنبيه وآخر موقع لك إلى قوافلك (مشفّرة).", "E.g. «back from the shrine in 2 hours». If you don't tap «I'm back» in time, an alert and your last position go to your caravans (encrypted)."))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stepper(tr("ساعت", "ساعة", "h"), hours, 0..23) { hours = it }
                    Stepper(tr("دقیقه", "دقيقة", "min"), mins, 0..55, 5) { mins = it }
                }
                AshField(note, { note = it.take(120) }, tr("کجا می‌روید؟ (اختیاری)", "إلى أين؟ (اختياري)", "Where are you going? (optional)"))
                val total = hours * 60 + mins
                GoldButton(tr("شروع تایمر", "بدء المؤقت", "Start the timer"), { ReturnAlarm.schedule(context, total * 60_000L, note.trim()) }, Modifier.fillMaxWidth(), enabled = total >= 15)
                if (total in 1..14) Text(tr("حداقل ۱۵ دقیقه", "١٥ دقيقة على الأقل", "At least 15 minutes"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, onChange: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("−", color = Ash.GoldLight, fontSize = 24.sp, modifier = Modifier.clip(CircleShape).pressable({ onChange((value - step).coerceIn(range)) }, CircleShape).padding(horizontal = 12.dp))
        Text(fa(value) + " " + label, color = Ash.Cream, modifier = Modifier.padding(horizontal = 6.dp))
        Text("+", color = Ash.GoldLight, fontSize = 24.sp, modifier = Modifier.clip(CircleShape).pressable({ onChange((value + step).coerceIn(range)) }, CircleShape).padding(horizontal = 12.dp))
    }
}

/** Full-screen countdown after a detected fall (feature 7). Shown over every screen. */
@Composable
fun FallCountdownOverlay(app: AshganApplication) {
    val s by SafetyWatch.countdown.collectAsState()
    val context = LocalContext.current
    AnimatedVisibility(s > 0, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color(0xF2200808)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(24.dp)) {
                Icon3D(R.drawable.ic3d_warning, 88.dp)
                Text(tr("حالتان خوب است؟", "هل أنت بخير؟", "Are you OK?"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(fa(s), color = Ash.Red, fontSize = 72.sp, fontWeight = FontWeight.Bold)
                Text(tr("به نظر می‌رسد زمین خورده‌اید. اگر لغو نکنید، درخواست کمک با موقعیت شما فرستاده می‌شود.", "يبدو أنك سقطت. إن لم تلغِ، يُرسل طلب مساعدة مع موقعك.", "It looks like you fell. Unless you cancel, a help request with your position is sent."), color = Ash.Cream, textAlign = TextAlign.Center)
                GoldButton(tr("خوبم، لغو کن", "أنا بخير، ألغِ", "I'm fine, cancel"), { SafetyWatch.cancelCountdown(context) }, Modifier.fillMaxWidth().height(64.dp), color = Ash.Green)
            }
        }
    }
}
