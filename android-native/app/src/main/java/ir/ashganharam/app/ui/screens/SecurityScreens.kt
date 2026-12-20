package ir.ashganharam.app.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.security.AppLockPolicy
import ir.ashganharam.app.core.security.CrashLog
import ir.ashganharam.app.core.security.SecurePin
import ir.ashganharam.app.core.security.SecurityStore
import ir.ashganharam.app.core.security.Sunlight
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.delay

/** Roadmap §2.55–2.60 (v1.18): sunlight contrast, app lock, panic wipe, crash log, border-safe mode. */

private val INK = Color(0xFF1A1206)
private fun d(v: Any) = Geo.faDigits(v.toString())

@Composable
private fun SChip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(text, Modifier.clip(RoundedCornerShape(50)).background(if (on) Ash.Gold else Ash.Elevated).border(1.dp, if (on) Ash.Gold else Ash.Border, RoundedCornerShape(50))
        .pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 7.dp), color = if (on) INK else Ash.Cream, style = MaterialTheme.typography.labelMedium)
}

/** A PIN field pair (new + repeat). Calls [onDone] with a valid, matching PIN. */
@Composable
private fun NewPinForm(label: String, extraCheck: (String) -> String?, onDone: (String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AshField(a, { a = it.filter(Char::isDigit).take(8) }, tr("PIN تازه (۴ تا ۸ رقم)", "رمز جديد (٤ إلى ٨ أرقام)", "New PIN (4–8 digits)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        AshField(b, { b = it.filter(Char::isDigit).take(8) }, tr("تکرار PIN", "أعد الرمز", "Repeat PIN"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        GoldButton(label, {
            err = when {
                !SecurePin.valid(a) -> tr("PIN باید ۴ تا ۸ رقم باشد.", "يجب أن يكون الرمز ٤ إلى ٨ أرقام.", "The PIN must be 4–8 digits.")
                a != b -> tr("دو PIN یکی نیستند.", "الرمزان غير متطابقين.", "The two PINs differ.")
                else -> extraCheck(a)
            }
            if (err == null) { onDone(a); a = ""; b = "" }
        }, Modifier.fillMaxWidth())
        err?.let { Text(it, color = Ash.Red, style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
fun SecurityScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val sec = app.security
    val lockOn by sec.lockOn.collectAsState()
    val border by sec.borderSafe.collectAsState()
    val contrast by sec.contrast.collectAsState()
    var timeout by remember { mutableStateOf(sec.timeoutS) }
    var bio by remember { mutableStateOf(sec.biometric) }
    var hasPanic by remember { mutableStateOf(sec.hasPin("panic")) }
    var changing by remember { mutableStateOf(false) }
    var panicForm by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(tr("امنیت و حریم خصوصی", "الأمان والخصوصية", "Security & privacy"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // §2.56 app lock
            AshCard(Modifier.fillMaxWidth()) {
                IconText(R.drawable.ic3d_locked, tr("قفل برنامه", "قفل التطبيق", "App lock"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 26.dp)
                Text(tr("با PIN (همهٔ گوشی‌ها) و اگر بخواهید اثر انگشت (اندروید ۹ به بالا). دکمهٔ SOS روی صفحهٔ قفل همیشه کار می‌کند.", "برمز (كل الهواتف) وبالبصمة إن شئت (أندرويد ٩+). زر SOS على شاشة القفل يعمل دائمًا.", "With a PIN (all phones) and, if you like, fingerprint (Android 9+). The SOS button on the lock screen always works."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                if (!lockOn || changing) NewPinForm(if (lockOn) tr("تغییر PIN", "تغيير الرمز", "Change PIN") else tr("روشن کردن قفل", "تفعيل القفل", "Turn on the lock"),
                    { p -> if (sec.isPanicPin(p)) tr("نباید با PIN پاک‌سازی یکی باشد.", "يجب ألا يطابق رمز المسح.", "It must differ from the wipe PIN.") else null }) { p ->
                    sec.setLockPin(p); changing = false; msg = tr("قفل روشن شد ✓", "تم تفعيل القفل ✓", "Lock is on ✓")
                } else {
                    Text(tr("روشن است", "مُفعَّل", "On"), color = Ash.Green, fontWeight = FontWeight.Bold)
                    Text(tr("دوباره پرسیدن PIN بعد از:", "طلب الرمز مجددًا بعد:", "Ask again after:"), color = Ash.Cream, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLockPolicy.TIMEOUTS_S.forEach { s ->
                            SChip(if (s == 0) tr("هر بار", "كل مرة", "Every time") else if (s < 60) d(s) + tr(" ثانیه", " ثانية", " s") else d(s / 60) + tr(" دقیقه", " دقيقة", " min"), timeout == s) { timeout = s; sec.setTimeout(s) }
                        }
                    }
                    if (sec.biometricAvailable()) SettingsSwitch(tr("اثر انگشت", "البصمة", "Fingerprint"), tr("به‌جای PIN؛ PIN همچنان کار می‌کند", "بدل الرمز؛ يبقى الرمز صالحًا", "Instead of the PIN; the PIN still works"), bio, R.drawable.ic3d_hand_with_fingers_splayed) { bio = it; sec.setBiometric(it) }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton(tr("قفل کن", "اقفل الآن", "Lock now"), { sec.lockNow() }, icon = R.drawable.ic3d_locked)
                        GoldButton(tr("تغییر PIN", "تغيير الرمز", "Change PIN"), { changing = true }, color = Ash.Elevated, textColor = Ash.Cream)
                        GoldButton(tr("خاموش کردن قفل", "إيقاف القفل", "Turn the lock off"), { sec.removeLock(); sec.removePanic(); hasPanic = false; msg = tr("قفل خاموش شد", "أُوقف القفل", "Lock is off") }, color = Ash.Elevated, textColor = Ash.Red)
                    }
                }
            }
            // §2.60 border-safe
            AshCard(Modifier.fillMaxWidth()) {
                IconText(R.drawable.ic3d_passport_control, tr("حالت امن برای مرز", "الوضع الآمن للحدود", "Border-safe mode"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 26.dp)
                Text(tr("با یک لمس، کیف مدارک، سلامت بانوان، پیام‌های خصوصی و کاروان، دفترچهٔ خاطرات، دفتر خرج، پیش‌نویس‌ها، سفارش‌های دعا، پروندهٔ پزشکی، شناسهٔ گوشی و پشتیبان پنهان و قفل می‌شوند. برگرداندن فقط با PIN قفل برنامه. SOS، نقشه و بقیهٔ برنامه کار می‌کنند.", "بلمسة تُخفى وتُقفل محفظة الوثائق وصحة المرأة والرسائل الخاصة ومحادثة القافلة واليوميات والمصاريف والمسودات والطلبات والملف الطبي ومعرّف الهاتف والنسخ الاحتياطي. الإظهار برمز القفل فقط.", "One tap hides and locks documents, women's health, private and caravan messages, journal, expenses, drafts, requests, medical file, phone IDs and backup. Showing them again needs the app-lock PIN. SOS, the map and the rest keep working."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                if (!lockOn) Text(tr("اول قفل برنامه را روشن کنید.", "فعّل قفل التطبيق أولًا.", "Turn on the app lock first."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
                else if (!border) GoldButton(tr("روشن کردن حالت امن مرز", "تفعيل الوضع الآمن", "Turn on border-safe mode"), { sec.setBorderSafe(true) }, Modifier.fillMaxWidth(), icon = R.drawable.ic3d_shield)
                else BorderSafeUnlock(app)
            }
            // §2.57 panic PIN
            AshCard(Modifier.fillMaxWidth()) {
                IconText(R.drawable.ic3d_wastebasket, tr("PIN پاک‌سازی اضطراری", "رمز المسح الطارئ", "Emergency wipe PIN"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 26.dp)
                Text(tr("یک PIN جدا. اگر روی صفحهٔ قفل وارد شود، همهٔ داده‌های برنامه روی این گوشی بی‌صدا و برگشت‌ناپذیر پاک می‌شود: کلیدها، پیام‌ها، کاروان‌ها، مدارک، یادداشت‌ها و تنظیمات. نقشه و متن‌های داخل برنامه می‌مانند. پیامی که به گوشی‌های دیگر رفته پاک نمی‌شود.", "رمز منفصل. إن أُدخل على شاشة القفل تُمسح كل بيانات التطبيق على هذا الهاتف بلا رجعة: المفاتيح والرسائل والقوافل والوثائق والملاحظات والإعدادات. تبقى الخريطة والنصوص. ما وصل إلى هواتف أخرى لا يُمسح.", "A separate PIN. Typed on the lock screen, it silently and permanently erases all of this app's data on this phone: keys, messages, caravans, documents, notes and settings. The map and built-in texts stay. Messages already on other phones are not erased."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                if (!lockOn) Text(tr("اول قفل برنامه را روشن کنید.", "فعّل قفل التطبيق أولًا.", "Turn on the app lock first."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
                else if (hasPanic && !panicForm) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("تنظیم شده", "مضبوط", "Set"), color = Ash.Green, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
                    GoldButton(tr("تغییر", "تغيير", "Change"), { panicForm = true }, color = Ash.Elevated, textColor = Ash.Cream)
                    GoldButton(tr("حذف", "حذف", "Remove"), { sec.removePanic(); hasPanic = false }, color = Ash.Elevated, textColor = Ash.Red)
                } else if (!panicForm) GoldButton(tr("تعیین PIN پاک‌سازی", "تعيين رمز المسح", "Set a wipe PIN"), { panicForm = true }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                else NewPinForm(tr("ذخیره", "حفظ", "Save"), { p -> if (!sec.panicOk(p, null)) tr("باید با PIN قفل فرق داشته باشد.", "يجب أن يختلف عن رمز القفل.", "It must differ from the lock PIN.") else null }) { p ->
                    sec.setPanicPin(p); hasPanic = true; panicForm = false; msg = tr("PIN پاک‌سازی ذخیره شد ✓", "حُفظ رمز المسح ✓", "Wipe PIN saved ✓")
                }
            }
            // §2.55 sunlight contrast
            AshCard(Modifier.fillMaxWidth()) {
                IconText(R.drawable.ic3d_sun, tr("کنتراست بالا در آفتاب", "تباين عالٍ تحت الشمس", "High contrast in sunlight"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 26.dp)
                Text(tr("مشکی خالص، متن سفید و حاشیه‌های طلایی پررنگ. «خودکار» با حسگر نور: زیر نور شدید آفتاب روشن و در سایه خاموش می‌شود.", "أسود خالص ونص أبيض وحواف ذهبية قوية. «تلقائي» بحساس الضوء.", "Pure black, white text and strong gold borders. «Auto» uses the light sensor: on in strong sunlight, off in the shade."),
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SChip(tr("خاموش", "إيقاف", "Off"), contrast == Sunlight.Mode.OFF) { sec.setContrast(Sunlight.Mode.OFF) }
                    SChip(tr("روشن", "تشغيل", "On"), contrast == Sunlight.Mode.ON) { sec.setContrast(Sunlight.Mode.ON) }
                    SChip(tr("خودکار", "تلقائي", "Auto"), contrast == Sunlight.Mode.AUTO) { sec.setContrast(Sunlight.Mode.AUTO) }
                }
            }
            // §2.59 crash log
            AshCard(Modifier.fillMaxWidth()) {
                SettingsRow(tr("گزارش‌های خطا (آفلاین)", "تقارير الأعطال (دون إنترنت)", "Crash reports (offline)"), tr("اگر برنامه بسته شد، این‌جا ذخیره می‌شود؛ خودتان می‌فرستید", "تُحفظ هنا عند توقف التطبيق؛ ترسلها بنفسك", "Saved here if the app closes unexpectedly; you send them yourself"), R.drawable.ic3d_clipboard) { nav.go(Route.CrashLogR) }
            }
            msg?.let { InfoBanner(it, Ash.Green) }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun BorderSafeUnlock(app: AshganApplication) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    Text(tr("روشن است؛ بخش‌های حساس پنهان‌اند.", "مُفعَّل؛ الأقسام الحساسة مخفية.", "On; sensitive sections are hidden."), color = Ash.Green, fontWeight = FontWeight.Bold)
    AshField(pin, { pin = it.filter(Char::isDigit).take(8); err = false }, tr("PIN قفل برای خاموش کردن", "رمز القفل للإيقاف", "Lock PIN to turn off"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
    GoldButton(tr("خاموش کردن حالت امن", "إيقاف الوضع الآمن", "Turn border-safe off"), { if (app.security.verifyLock(pin)) { app.security.setBorderSafe(false); pin = "" } else err = true }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.Cream)
    if (err) Text(tr("PIN درست نیست.", "الرمز غير صحيح.", "Wrong PIN."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
}

/** Shown instead of a sensitive section while border-safe mode is on. */
@Composable
fun BorderSafeHiddenScreen(app: AshganApplication, onBack: () -> Unit) {
    ScreenScaffold(tr("پنهان در حالت امن مرز", "مخفي في الوضع الآمن", "Hidden in border-safe mode"), onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EmptyState(R.drawable.ic3d_shield, tr("این بخش فعلاً پنهان است", "هذا القسم مخفي الآن", "This section is hidden for now"), tr("حالت امن مرز روشن است. برای دیدن، آن را با PIN قفل برنامه خاموش کنید.", "الوضع الآمن مُفعَّل. لإظهاره أوقفه برمز القفل.", "Border-safe mode is on. Turn it off with the app-lock PIN to see this."))
            AshCard(Modifier.fillMaxWidth()) { BorderSafeUnlock(app) }
        }
    }
}

/** §2.56 lock screen. PIN pad, fingerprint (API 28+), and an SOS button that works while locked. */
@Composable
fun LockScreen(app: AshganApplication, onSos: () -> Unit) {
    val context = LocalContext.current
    val sec = app.security
    var pin by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableStateOf(sec.waitLeftMs()) }
    var wiping by remember { mutableStateOf(false) }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(1000); wait = sec.waitLeftMs() } }
    fun bioPrompt() {
        val act = context as? Activity ?: return
        if (Build.VERSION.SDK_INT < 28 || !sec.biometric) return
        runCatching {
            val p = android.hardware.biometrics.BiometricPrompt.Builder(act).setTitle(tr("باز کردن عاشقان حرم", "فتح عشاق الحرم", "Unlock Ashgan Haram"))
                .setNegativeButton(tr("PIN", "الرمز", "PIN"), act.mainExecutor) { _, _ -> }.build()
            p.authenticate(android.os.CancellationSignal(), act.mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) { sec.unlockedByBiometric() }
            })
        }
    }
    LaunchedEffect(Unit) { bioPrompt() }
    fun submit() {
        when (sec.tryUnlock(pin)) {
            SecurityStore.Result.OK -> {}
            SecurityStore.Result.PANIC -> { wiping = true; sec.wipeEverything() }
            SecurityStore.Result.WAIT -> { wait = sec.waitLeftMs() }
            SecurityStore.Result.WRONG -> { msg = tr("PIN درست نیست.", "الرمز غير صحيح.", "Wrong PIN."); wait = sec.waitLeftMs() }
        }
        pin = ""
    }
    Box(Modifier.fillMaxSize().background(Ash.Bg).statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        if (wiping) { Text("…", color = Ash.Muted); return@Box }
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon3D(R.drawable.ic3d_locked, 72.dp)
            Text(tr("PIN را وارد کنید", "أدخل الرمز", "Enter your PIN"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.semantics { contentDescription = tr("${pin.length} رقم وارد شده", "${pin.length} أرقام", "${pin.length} digits entered") }) {
                repeat(8) { i -> Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < pin.length) Ash.Gold else Ash.Elevated).border(1.dp, Ash.Border, CircleShape)) }
            }
            if (wait > 0) Text(tr("چند بار اشتباه شد؛ ", "أخطاء متكررة؛ ", "Too many tries; ") + d(wait / 1000 + 1) + tr(" ثانیه صبر کنید", " ثانية", " s to wait"), color = Ash.Red, style = MaterialTheme.typography.labelMedium)
            else msg?.let { Text(it, color = Ash.Red, style = MaterialTheme.typography.labelMedium) }
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { k ->
                        val label = when (k) { "⌫" -> tr("پاک", "حذف", "Del"); "OK" -> tr("تأیید", "تأكيد", "OK"); else -> d(k) }
                        Box(Modifier.size(72.dp).clip(CircleShape).background(if (k == "OK") Ash.Gold else Ash.Surface).border(1.dp, Ash.Border, CircleShape)
                            .pressable({
                                if (wait > 0) return@pressable
                                when (k) { "⌫" -> pin = pin.dropLast(1); "OK" -> if (pin.length >= 4) submit(); else -> if (pin.length < 8) pin += k }
                            }, CircleShape), contentAlignment = Alignment.Center) {
                            Text(label, color = if (k == "OK") INK else Ash.Cream, fontSize = if (k.length == 1) 26.sp else 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 28 && sec.biometric) GoldButton(tr("اثر انگشت", "البصمة", "Fingerprint"), { bioPrompt() }, color = Ash.Elevated, textColor = Ash.Cream, icon = R.drawable.ic3d_hand_with_fingers_splayed)
            GoldButton(tr("SOS — کمک فوری (بدون باز کردن قفل)", "SOS — مساعدة عاجلة (دون فتح القفل)", "SOS — urgent help (without unlocking)"), onSos, Modifier.fillMaxWidth(), color = Ash.Red, textColor = Color.White, icon = R.drawable.ic3d_sos_button)
        }
    }
}

/** §2.59 list, share and clear crash reports. */
@Composable
fun CrashLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(CrashLog.list(context)) }
    var open by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(tr("گزارش‌های خطا", "تقارير الأعطال", "Crash reports"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("فقط متن فنی خطا (نسخه، مدل گوشی، اندروید و ردِ کد)؛ بدون پیام، نام یا موقعیت. چیزی خودکار فرستاده نمی‌شود؛ با «اشتراک» برای توسعه‌دهنده بفرستید (پیام‌رسان، ایمیل یا صفحهٔ «نظر شما»).", "نص تقني فقط (الإصدار، الطراز، أندرويد، أثر الكود)؛ دون رسائل أو أسماء أو مواقع. لا يُرسل شيء تلقائيًا؛ شاركه مع المطوّر بنفسك.", "Technical text only (version, phone model, Android, stack trace); no messages, names or locations. Nothing is sent automatically; share it with the developer yourself."), icon = R.drawable.ic3d_information)
            if (files.isEmpty()) EmptyState(R.drawable.ic3d_check_mark_button, tr("گزارشی نیست", "لا تقارير", "No reports"), tr("برنامه از آخرین پاک کردن بسته نشده است.", "لم يتوقف التطبيق منذ آخر مسح.", "The app hasn't crashed since the last clear."))
            files.forEach { f ->
                val text = remember(f) { runCatching { f.readText() }.getOrDefault("") }
                AshCard(Modifier.fillMaxWidth()) {
                    Text(text.lineSequence().drop(1).take(2).joinToString(" • "), color = Ash.Cream, style = MaterialTheme.typography.labelMedium)
                    Text(text.lineSequence().firstOrNull { it.startsWith("\t") || it.contains("Exception") || it.contains("Error") }?.take(140) ?: "", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton(tr("اشتراک", "مشاركة", "Share"), {
                            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, f.name).putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        })
                        GoldButton(if (open == f.name) tr("بستن", "إغلاق", "Close") else tr("متن کامل", "النص الكامل", "Full text"), { open = if (open == f.name) null else f.name }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                    if (open == f.name) Text(text, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (files.isNotEmpty()) GoldButton(tr("پاک کردن همه", "مسح الكل", "Clear all"), { CrashLog.clear(context); files = emptyList() }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Red)
        }
    }
}
