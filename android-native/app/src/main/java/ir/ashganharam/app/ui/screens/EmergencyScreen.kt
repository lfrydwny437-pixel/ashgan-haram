package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.sos.SosStatus
import ir.ashganharam.app.core.sos.SosTargeting
import ir.ashganharam.app.mesh.MeshEvent
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.mesh.SosCard
import ir.ashganharam.app.mesh.SosRepo
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.Pill
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SosStep { Idle, Consent, Sending }

/** All SOS cards, recomputed when rows change and once every 30 s (expiry, alert ring growth). */
@Composable
fun rememberSosCards(app: AshganApplication): Pair<List<SosCard>, Long> {
    val rows by app.mesh.sos.collectAsState(initial = emptyList())
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick = System.currentTimeMillis() } }
    val now = maxOf(tick, rows.maxOfOrNull { it.receivedAtMs } ?: 0L)
    val cards = remember(rows, tick) { SosRepo.cards(rows, System.currentTimeMillis()) }
    return cards to now
}

/** Starts the app-wide SOS alerter (vibration + notification, once per request round) and opens SOS from a notification tap. */
@Composable
fun SosAlertEffect(app: AshganApplication, nav: Navigator) {
    LaunchedEffect(Unit) {
        ir.ashganharam.app.service.SosAlerter.start(app)
        ir.ashganharam.app.service.CallManager.init(app)
        var shownCall: String? = null
        while (true) {
            when (app.pendingIntentRoute) {
                "sos" -> { app.pendingIntentRoute = null; nav.go(ir.ashganharam.app.ui.Route.Emergency) }
                null -> {}
                else -> {
                    val r = app.pendingIntentRoute.orEmpty(); app.pendingIntentRoute = null
                    if (r.startsWith("caravantools:")) nav.go(ir.ashganharam.app.ui.Route.CaravanTools(r.removePrefix("caravantools:")))
                    else if (r.startsWith("caravan:")) nav.go(ir.ashganharam.app.ui.Route.CaravanChat(r.removePrefix("caravan:")))
                    else if (r.startsWith("dm:")) nav.go(ir.ashganharam.app.ui.Route.PrivateChat(r.removePrefix("dm:")))
                    else if (r == "lostfound") nav.go(ir.ashganharam.app.ui.Route.LostFound)
                    else if (r == "lostcard") nav.go(ir.ashganharam.app.ui.Route.LostCardEdit)
                    else if (r == "safety") nav.go(ir.ashganharam.app.ui.Route.ReturnTimerR)
                    else if (r == "drafts") nav.go(ir.ashganharam.app.ui.Route.Drafts)
                    else if (r == "requests") nav.go(ir.ashganharam.app.ui.Route.Requests)
                    else if (r == "hazards") nav.go(ir.ashganharam.app.ui.Route.Hazards)
                    else if (r == "lostchild") nav.go(ir.ashganharam.app.ui.Route.LostChildR)
                    else if (r == "border") nav.go(ir.ashganharam.app.ui.Route.BorderTrip)
                    else if (r == "access") nav.go(ir.ashganharam.app.ui.Route.AccessR)
                    else if (r == "services") nav.go(ir.ashganharam.app.ui.Route.ServiceBoardsR)
                    else if (r.startsWith("mawkib:")) nav.go(ir.ashganharam.app.ui.Route.MawkibDetail(r.removePrefix("mawkib:")))
                    else if (r.startsWith("city:")) nav.go(ir.ashganharam.app.ui.Route.CityR(r.removePrefix("city:")))
                    else if (r == "food") nav.go(ir.ashganharam.app.ui.Route.FoodSafety)
                    else if (r == "coolwalk") nav.go(ir.ashganharam.app.ui.Route.CoolWalkR)
                    else if (r == "driver") nav.go(ir.ashganharam.app.ui.Route.DriverR)
                    else if (r == "call") nav.go(ir.ashganharam.app.ui.Route.CallR)
                    // v1.14 QA fix: these two notification routes were never handled (the tap only opened Home).
                    else if (r == "prayer") nav.go(ir.ashganharam.app.ui.Route.Prayer)
                    else if (r == "fall") { /* the fall countdown overlay shows itself over any screen */ }
                }
            }
            // v1.20: an incoming call opens the call screen while the app is on screen.
            ir.ashganharam.app.service.CallManager.ui.value.let { c ->
                if (c.phase == ir.ashganharam.app.core.call.CallMachine.Phase.INCOMING && c.callId != null && c.callId != shownCall) { shownCall = c.callId; nav.go(ir.ashganharam.app.ui.Route.CallR) }
            }
            delay(400)
        }
    }
}

private fun vibrate(c: Context) = runCatching {
    val v = if (Build.VERSION.SDK_INT >= 31) (c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    else @Suppress("DEPRECATION") (c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
    else @Suppress("DEPRECATION") v.vibrate(longArrayOf(0, 300, 150, 300, 150, 500), -1)
}

fun statusLabel(s: SosStatus): Pair<String, Color> = when (s) {
    is SosStatus.Open -> (if (s.round == 0) tr("در انتظار کمک‌رسان", "بانتظار مُسعِف", "Waiting for a helper") else tr("دوباره باز شد — در انتظار کمک‌رسان", "أُعيد فتحه — بانتظار مُسعِف", "Reopened — waiting for a helper")) to Ash.Red
    is SosStatus.Claimed -> (tr("کمک‌رسان در راه است: ", "المُسعِف في الطريق: ", "Helper on the way: ") + s.responderName) to Ash.Gold
    is SosStatus.Found -> (if (s.byRequester) tr("پیدا شد (تأیید خودِ زائر)", "عُثر عليه (بتأكيد الزائر نفسه)", "Found (confirmed by the pilgrim)") else tr("پیدا شد — ", "عُثر عليه — ", "Found — ") + s.byName) to Ash.Green
    is SosStatus.Cancelled -> tr("لغو شد توسط درخواست‌کننده", "ألغاه صاحب الطلب", "Cancelled by the requester") to Ash.Muted
    SosStatus.Expired -> tr("بدون سیگنال: مدتی است از گوشی درخواست‌کننده خبری نرسیده", "دون إشارة: لم يصل شيء من هاتف صاحب الطلب منذ مدة", "No signal: nothing heard from the requester's phone for a while") to Ash.Muted
}

@Composable
fun EmergencyScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mesh by app.mesh.state.collectAsState()
    val (cards, now) = rememberSosCards(app)
    var step by remember { mutableStateOf(SosStep.Idle) }
    var understood by remember { mutableStateOf(false) }
    var shareLocation by remember { mutableStateOf(true) }
    var landmark by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    val myKey = MeshIdentity.senderKeyId
    val mine = cards.filter { it.view.requesterKey == myKey }.maxByOrNull { it.view.openedAtMs }
    val myActive = mine != null && !mine.view.isClosed
    var me by remember { mutableStateOf(LocationHelper.lastKnown(context)) }
    LaunchedEffect(cards.size) { me = LocationHelper.lastKnown(context) }
    val blockedKeys by app.settings.blocked.collectAsState()
    val others = remember(cards, me, blockedKeys) { SosTargeting.sortForList(cards.filter { it.view.requesterKey != myKey && it.view.requesterKey !in blockedKeys }.map { it.view }, me?.latitude, me?.longitude)
        .mapNotNull { v -> cards.firstOrNull { it.view.sosId == v.sosId } } }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { me = LocationHelper.lastKnown(context) }

    fun dial(n: String) { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n"))) } }

    ScreenScaffold(tr("اضطراری", "الطوارئ", "Emergency"), onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "banner") {
                InfoBanner(tr("این برنامه جایگزین خدمات امدادی رسمی نیست. در خطر جدی فوراً با شماره‌های اضطراری تماس بگیرید یا از نیروهای امدادی و خادمان حرم کمک بخواهید.", "هذا التطبيق ليس بديلًا عن خدمات الإسعاف الرسمية. في الخطر الجدي اتصل فورًا بأرقام الطوارئ أو اطلب المساعدة من فرق الإغاثة وخدام العتبة.", "This app does not replace official emergency services. In real danger call the emergency numbers right away or ask rescue teams and shrine servants for help."), Ash.Red)
            }
            item(key = "numbers") {
                AshCard(Modifier.fillMaxWidth()) {
                    Text(tr("شماره‌های اضطراری عراق", "أرقام الطوارئ في العراق", "Emergency numbers in Iraq"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    listOf(tr("۹۱۱", "٩١١", "911") to "911" to tr("شمارهٔ واحد اضطراری (عراق فدرال)", "رقم الطوارئ الموحّد (العراق الاتحادي)", "Unified emergency number (federal Iraq)"), tr("۱۲۲", "١٢٢", "122") to "122" to tr("اورژانس / آمبولانس", "الإسعاف", "Ambulance"), tr("۱۰۴", "١٠٤", "104") to "104" to tr("پلیس", "الشرطة", "Police"), tr("۱۱۵", "١١٥", "115") to "115" to tr("دفاع مدنی / آتش‌نشانی", "الدفاع المدني / الإطفاء", "Civil defence / fire"))
                        .forEach { (nums, label) ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated)
                                    .pressable({ dial(nums.second) }, RoundedCornerShape(14.dp)).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, color = Ash.Cream, modifier = Modifier.weight(1f))
                                Text(nums.first, color = Ash.GoldLight, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            }
                        }
                    Spacer(Modifier.height(6.dp))
                    Text(tr("منبع: سفارت آمریکا در عراق، اپراتور زین عراق و توصیه‌نامهٔ سفر دولت بریتانیا (بررسی‌شده آذر ۱۴۰۵). شماره‌ها ممکن است در اقلیم کردستان متفاوت باشد؛ محلی هم بپرسید.", "المصدر: السفارة الأمريكية في العراق، مشغّل زين العراق، ونصائح السفر للحكومة البريطانية (تمت المراجعة في كانون الأول ٢٠٢٦). قد تختلف الأرقام في إقليم كردستان؛ اسأل محليًا أيضًا.", "Sources: US Embassy in Iraq, Zain Iraq and UK government travel advice (checked December 2026). Numbers may differ in the Kurdistan Region; ask locally too."),
                        color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            item(key = "mine") {
                AnimatedContent(targetState = if (myActive) "active" else step.name, label = "sos") { s ->
                    when (s) {
                        "active" -> if (mine != null) MySosCard(app, mine, mesh.running, nav)
                        "Idle" -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            SosButton { step = SosStep.Consent; understood = false }
                            Spacer(Modifier.height(8.dp))
                            Text(tr("درخواست کمک برای نزدیک‌ترین زائران از طریق شبکهٔ آفلاین", "طلب مساعدة لأقرب الزوار عبر الشبكة دون إنترنت", "Ask the nearest pilgrims for help over the offline network"), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        "Consent" -> AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Red) {
                            Text(tr("پیش از ارسال درخواست کمک", "قبل إرسال طلب المساعدة", "Before sending a help request"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(tr("• درخواست شما بدون اینترنت اول به نزدیک‌ترین گوشی‌هایی که این برنامه را باز دارند می‌رسد و دست‌به‌دست دورتر می‌رود (تا ۸ بار). تا وقتی درخواست باز است، گوشی شما هر ۳ دقیقه آن را دوباره اعلام می‌کند؛ محدودیتی برای تعداد درخواست نیست.\n", "• يصل طلبك دون إنترنت أولًا إلى أقرب الهواتف التي تفتح هذا التطبيق ثم ينتقل من يد ليد أبعد (حتى ٨ مرات). وما دام الطلب مفتوحًا يعيد هاتفك إعلانه كل ٣ دقائق؛ ولا حدّ لعدد الطلبات.\n", "• Without internet your request first reaches the nearest phones running this app, then hops further (up to 8 times). While it is open your phone re-announces it every 3 minutes; there is no limit on how many requests you send.\n") +
                                tr("• اول به اعضای کاروان‌های شما (رمزنگاری‌شده) و هم‌زمان به همهٔ گوشی‌های نزدیک می‌رسد.\n", "• يصل أولًا إلى أعضاء قوافلك (مشفّرًا) وفي الوقت نفسه إلى كل الهواتف القريبة.\n", "• It goes to the members of your caravans first (encrypted) and at the same time to every nearby phone.\n") +
                                tr("• وقتی کسی «قبول می‌کنم» بزند، نام او را می‌بینید و دیگران می‌فهمند کسی در راه است.\n", "• عندما يضغط أحدهم «أقبل» ترى اسمه ويعرف الآخرون أن أحدًا في الطريق.\n", "• When someone taps «I'll go» you see their name and others know someone is on the way.\n") +
                                tr("• نام و عکس پروفایل شما همراه درخواست می‌رود. پیام رمزنگاری نشده است؛ هر کسی که برنامه را دارد آن را و موقعیت شما را (اگر اجازه دهید) می‌بیند.\n", "• يُرسَل اسمك وصورتك مع الطلب. الرسالة غير مشفّرة؛ يراها وموقعك (إن سمحت) كل من لديه التطبيق.\n", "• Your name and profile photo go with the request. It is not encrypted; anyone with the app can see it and your position (if you allow it).\n") +
                                tr("• هیچ تضمینی برای رسیدن پیام یا کمک وجود ندارد.", "• لا يوجد أي ضمان لوصول الرسالة أو المساعدة.", "• There is no guarantee that the message or help will arrive."), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("ارسال موقعیت GPS من", "أرسل موقع GPS الخاص بي", "Send my GPS position"), color = Ash.Cream, modifier = Modifier.weight(1f))
                                Switch(shareLocation, {
                                    shareLocation = it
                                    if (it && !LocationHelper.hasPermission(context)) locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Red, checkedThumbColor = Color.White))
                            }
                            Spacer(Modifier.height(6.dp))
                            AshField(landmark, { landmark = it.take(120) }, tr("نشانی یا نشانه (مثلاً: کنار باب القبله، عمود ۱۲۰۰)", "العنوان أو علامة (مثلًا: قرب باب القبلة، عمود ١٢٠٠)", "Address or landmark (e.g. by Bab al-Qibla, pole 1200)"))
                            Spacer(Modifier.height(6.dp))
                            AshField(note, { note = it.take(200) }, tr("توضیح کوتاه (اختیاری؛ مثلاً لباس، سن، همراه)", "وصف قصير (اختياري؛ مثلًا الملابس، العمر، المرافق)", "Short description (optional; e.g. clothes, age, companion)"))
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(understood, { understood = it }, colors = CheckboxDefaults.colors(checkedColor = Ash.Red))
                                Text(tr("متوجه شدم و رضایت می‌دهم", "فهمت وأوافق", "I understand and agree"), color = Ash.Cream)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GoldButton(tr("ارسال درخواست کمک", "إرسال طلب المساعدة", "Send help request"), {
                                    step = SosStep.Sending
                                    scope.launch {
                                        if (!mesh.running && app.mesh.hasPermissions()) app.mesh.start()
                                        val loc = if (shareLocation) LocationHelper.current(context, 12000) else null
                                        val text = note.ifBlank { tr("به کمک نیاز دارم", "أحتاج إلى مساعدة", "I need help") }
                                        val n = app.mesh.send("sos", text, loc?.latitude, loc?.longitude, landmark)
                                        result = (if (shareLocation && loc == null) tr("موقعیت GPS پیدا نشد؛ فقط نشانی ارسال می‌شود. ", "لم يُحدَّد موقع GPS؛ يُرسَل العنوان فقط. ", "No GPS fix; only the address is sent. ") else "") +
                                            (if (n == 0) tr("هنوز گوشی متصلی نیست؛ درخواست در صف ماند و با اولین اتصال ارسال می‌شود.", "لا يوجد هاتف متصل بعد؛ بقي الطلب في الطابور ويُرسَل مع أول اتصال.", "No phone connected yet; the request is queued and goes out with the first connection.") else tr("در حال تحویل به ", "جارٍ التسليم إلى ", "Delivering to ") + Geo.faDigits("$n") + tr(" گوشی نزدیک...", " هاتف قريب...", " nearby phones..."))
                                        step = SosStep.Idle
                                    }
                                }, enabled = understood && (landmark.isNotBlank() || shareLocation), color = Ash.Red, textColor = Color.White)
                                GoldButton(tr("انصراف", "إلغاء", "Cancel"), { step = SosStep.Idle }, color = Ash.Elevated, textColor = Ash.Cream)
                            }
                        }
                        else -> AshCard(Modifier.fillMaxWidth()) { Text(tr("در حال گرفتن موقعیت و آماده‌سازی ارسال...", "جارٍ تحديد الموقع وتجهيز الإرسال...", "Getting your position and preparing to send..."), color = Ash.Cream) }
                    }
                }
            }
            result?.let { r -> item(key = "result") { InfoBanner(r) } }
            item(key = "iran") { SettingsRow(tr("خدمات ایران در عراق", "خدمات إيران في العراق", "Iranian services in Iraq"), tr("۱۲۸ (رایگان، فارسی)، ۱۱۷، سفارت و کنسولگری‌ها", "١٢٨ (مجاني، بالفارسية)، ١١٧، السفارة والقنصليات", "128 (free, Persian), 117, embassy and consulates"), ir.ashganharam.app.R.drawable.ic3d_telephone_receiver) { nav.go(Route.IranServicesR) } }
            item(key = "rescue") { SettingsRow(tr("ایمنی و امداد", "السلامة والإغاثة", "Safety & rescue"), tr("کودک گمشده، خطر مسیر، ازدحام، تریاژ", "طفل مفقود، مخاطر، ازدحام، فرز", "Lost child, hazards, crowding, triage"), ir.ashganharam.app.R.drawable.ic3d_ambulance) { nav.go(Route.Rescue) } }
            item(key = "safety") { SettingsRow(tr("ابزار ایمنی فردی", "أدوات السلامة الشخصية", "Personal safety tools"), tr("چراغ‌قوه، آژیر، کارت گم شده‌ام، تشخیص زمین خوردن", "مصباح، إنذار، بطاقة تائه، كشف السقوط", "Flashlight, siren, lost card, fall detection"), ir.ashganharam.app.R.drawable.ic3d_shield) { nav.go(Route.Safety) } }
            item(key = "ble-sos") { BleSosSightings(app) { la, lo -> nav.go(Route.MapR(lat = la, lon = lo, routeTo = true, label = tr("سیگنال SOS بلوتوث (تأییدنشده)", "إشارة SOS بلوتوث (غير موثقة)", "Bluetooth SOS signal (unverified)"))) } }
            item(key = "meshcard") { MeshControlCard(app) }
            item(key = "title") {
                Text(tr("درخواست‌های کمک نزدیک", "طلبات المساعدة القريبة", "Help requests nearby"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                if (others.isEmpty()) Text(tr("درخواستی دریافت نشده است.", "لم يصل أي طلب.", "No requests received."), color = Ash.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            items(others, key = { it.view.sosId }) { c -> OtherSosCard(app, c, me?.latitude, me?.longitude, now, nav) }
            item(key = "end") { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun Timeline(c: SosCard) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        c.view.timeline.forEach { e ->
            val t = when (e.kind) {
                ir.ashganharam.app.core.sos.SosKind.OPEN -> tr("درخواست کمک ثبت شد", "سُجّل طلب المساعدة", "Help request created")
                ir.ashganharam.app.core.sos.SosKind.CLAIM -> e.senderName + tr(" قبول کرد و در راه است", " قبل الطلب وهو في الطريق", " accepted and is on the way")
                ir.ashganharam.app.core.sos.SosKind.RELEASE -> e.senderName + tr(" نتوانست پیدا کند", " لم يستطع العثور عليه", " could not find them") + (e.note?.let { ": $it" } ?: "") + tr(" — دوباره برای نزدیک‌ترها ارسال شد", " — أُعيد إرساله للأقرب", " — sent again to the next nearest")
                ir.ashganharam.app.core.sos.SosKind.FOUND -> if (e.senderKey == c.view.requesterKey) tr("زائر تأیید کرد که کمک رسید", "أكّد الزائر وصول المساعدة", "The pilgrim confirmed help arrived") else e.senderName + tr(": پیدایش کردم", ": عثرتُ عليه", ": found them")
                ir.ashganharam.app.core.sos.SosKind.CANCEL -> tr("لغو شد", "أُلغي", "Cancelled")
            }
            Text(timeFa(e.atMs) + " — " + t, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MySosCard(app: AshganApplication, c: SosCard, meshOn: Boolean, nav: Navigator) {
    val scope = rememberCoroutineScope()
    val (label, color) = statusLabel(c.view.status)
    AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Red) {
        Text(tr("درخواست کمک شما فعال است", "طلب مساعدتك فعّال", "Your help request is active"), color = Ash.Red, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Pill(label, color)
        Spacer(Modifier.height(6.dp))
        val s = c.view.status
        if (s is SosStatus.Claimed) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(c.responderAvatar, s.responderName, 44.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.responderName + tr(" به سمت شما می‌آید", " قادم إليك", " is coming to you"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                    Text(tr("از ", "من ", "from ") + timeFa(s.atMs) + (if (s.lat != null && c.view.lat != null) tr(" • فاصلهٔ او هنگام قبول: ", " • مسافته عند القبول: ", " • distance when accepting: ") +
                        Geo.formatDistance(Geo.distanceM(s.lat, s.lon!!, c.view.lat, c.view.lon!!)) else ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            if (c.handedToPeers == 0) tr("هنوز به هیچ گوشی نزدیکی تحویل نشده و در صف مانده است. به محض اتصال یک گوشی، ارسال می‌شود. (شبکه: ", "لم يُسلَّم لأي هاتف قريب بعد وبقي في الطابور. يُرسَل فور اتصال هاتف. (الشبكة: ", "Not delivered to any nearby phone yet; it waits in the queue and goes out as soon as a phone connects. (Network: ") + (if (meshOn) tr("روشن", "تعمل", "on") else tr("خاموش", "متوقفة", "off")) + ")"
            else tr("به ", "سُلِّم إلى ", "Handed to ") + Geo.faDigits("${c.handedToPeers}") + tr(" گوشی نزدیک تحویل شد و از آن‌ها دورتر می‌رود.", " هاتف قريب ويبتعد منهم أكثر.", " nearby phones and travels further from them."),
            color = Ash.Cream, style = MaterialTheme.typography.bodyMedium,
        )
        Timeline(c)
        Spacer(Modifier.height(10.dp))
        GoldButton(tr("کمک رسید / پیدا شدم", "وصلت المساعدة / وُجدت", "Help arrived / I'm found"), { scope.launch { app.mesh.send("sos-found", tr("کمک رسید", "وصلت المساعدة", "Help arrived"), sosId = c.view.sosId) } }, Modifier.fillMaxWidth(), color = Ash.Green, textColor = Color.White)
        Spacer(Modifier.height(8.dp))
        GoldButton(tr("لغو درخواست کمک", "إلغاء طلب المساعدة", "Cancel the help request"), { scope.launch { app.mesh.send("sos-cancel", tr("درخواست کمک لغو شد", "أُلغي طلب المساعدة", "Help request cancelled"), sosId = c.view.sosId) } },
            Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
    }
}

@Composable
private fun OtherSosCard(app: AshganApplication, c: SosCard, myLat: Double?, myLon: Double?, now: Long, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val v = c.view
    val myKey = MeshIdentity.senderKeyId
    val (label, color) = statusLabel(v.status)
    var confirmClaim by remember { mutableStateOf(false) }
    var releasing by remember { mutableStateOf(false) }
    var releaseNote by remember { mutableStateOf("") }
    var sendMyLoc by remember { mutableStateOf(true) }
    val alerting = SosTargeting.shouldAlert(v, myKey, myLat, myLon, now)
    AshCard(Modifier.fillMaxWidth(), borderColor = if (v.isClosed) Ash.Border else Ash.Red) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(c.open.senderAvatar, v.requesterName, 44.dp, ring = if (v.isClosed) Ash.Border else Ash.Red)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(v.requesterName, color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                Text(c.open.senderLabel + " • " + timeFa(v.openedAtMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            if (alerting) Pill(tr("نزدیک شما", "قريب منك", "Near you"), Ash.Red)
        }
        Spacer(Modifier.height(6.dp))
        Pill(label, color)
        Spacer(Modifier.height(4.dp))
        Text(c.open.body, color = Ash.Cream)
        c.open.extra?.let { x -> runCatching { org.json.JSONObject(x).optString("med") }.getOrNull()?.takeIf { it.isNotBlank() }?.let { med ->
            Text(tr("پزشکی: ", "طبي: ", "Medical: ") + med, color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall) } }
        c.open.landmark?.let { Text(tr("نشانی: $it", "العنوان: $it", "Address: $it"), color = Ash.GoldLight) }
        if (v.lat != null && v.lon != null && myLat != null && myLon != null) {
            val d = Geo.distanceM(myLat, myLon, v.lat, v.lon)
            Text(tr("فاصلهٔ مستقیم: ", "المسافة المباشرة: ", "Straight-line distance: ") + Geo.formatDistance(d) + tr(" به سمت ", " باتجاه ", " towards ") + Geo.compassFa(Geo.bearingDeg(myLat, myLon, v.lat, v.lon)), color = Ash.Cream)
        } else if (v.lat == null) Text(tr("موقعیت GPS ارسال نشده؛ از نشانی استفاده کنید.", "لم يُرسَل موقع GPS؛ استخدم العنوان.", "No GPS position sent; use the address."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        Timeline(c)
        Spacer(Modifier.height(8.dp))
        val s = v.status
        if (!v.isClosed) {
            if (v.lat != null && v.lon != null) {
                GoldButton(tr("مسیر پیاده روی نقشه", "مسار المشي على الخريطة", "Walking route on the map"), { nav.go(Route.MapR(lat = v.lat, lon = v.lon, routeTo = true, label = tr("درخواست کمک: ", "طلب مساعدة: ", "Help request: ") + v.requesterName)) },
                    Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                Spacer(Modifier.height(8.dp))
            }
            when {
                s is SosStatus.Open && !confirmClaim -> GoldButton(tr("قبول می‌کنم، سراغش می‌روم", "أقبل، سأذهب إليه", "I'll go to them"), { confirmClaim = true }, Modifier.fillMaxWidth(), color = Ash.Red, textColor = Color.White)
                s is SosStatus.Open && confirmClaim -> Column {
                    Text(tr("با قبول کردن، به بقیه اعلام می‌شود که شما در راه هستید و نام و عکس شما برای درخواست‌کننده نمایش داده می‌شود.", "بالقبول يُعلَن للآخرين أنك في الطريق، ويظهر اسمك وصورتك لصاحب الطلب.", "Accepting tells everyone you are on the way, and your name and photo are shown to the requester."), color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(sendMyLoc, { sendMyLoc = it }, colors = CheckboxDefaults.colors(checkedColor = Ash.Gold))
                        Text(tr("موقعیت من هم ارسال شود", "أرسل موقعي أيضًا", "Send my position too"), color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton(tr("تأیید و رفتن", "تأكيد والانطلاق", "Confirm and go"), {
                            confirmClaim = false
                            scope.launch {
                                val loc = if (sendMyLoc) LocationHelper.lastKnown(context) else null
                                app.mesh.send("sos-claim", tr("در راهم", "في الطريق", "On my way"), loc?.latitude, loc?.longitude, sosId = v.sosId)
                            }
                        }, color = Ash.Red, textColor = Color.White)
                        GoldButton(tr("انصراف", "إلغاء", "Cancel"), { confirmClaim = false }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                }
                s is SosStatus.Claimed && s.responderKey == myKey -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("شما کمک‌رسان این درخواست هستید.", "أنت المُسعِف لهذا الطلب.", "You are the helper for this request."), color = Ash.GoldLight, style = MaterialTheme.typography.bodySmall)
                    GoldButton(tr("پیدایش کردم", "عثرتُ عليه", "I found them"), { scope.launch { app.mesh.send("sos-found", tr("پیدا شد", "عُثر عليه", "Found"), sosId = v.sosId) } }, Modifier.fillMaxWidth(), color = Ash.Green, textColor = Color.White)
                    if (!releasing) GoldButton(tr("نتوانستم پیدا کنم", "لم أستطع العثور عليه", "I couldn't find them"), { releasing = true }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                    else {
                        AshField(releaseNote, { releaseNote = it.take(160) }, tr("توضیح اختیاری (مثلاً: کنار باب القبله نبود)", "ملاحظة اختيارية (مثلًا: لم يكن قرب باب القبلة)", "Optional note (e.g. not at Bab al-Qibla)"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoldButton(tr("ارسال و بازگشایی", "إرسال وإعادة الفتح", "Send and reopen"), {
                                releasing = false
                                scope.launch { app.mesh.send("sos-release", releaseNote.trim(), sosId = v.sosId) }
                            }, color = Ash.Red, textColor = Color.White)
                            GoldButton(tr("انصراف", "إلغاء", "Cancel"), { releasing = false }, color = Ash.Elevated, textColor = Ash.Cream)
                        }
                    }
                }
                s is SosStatus.Claimed -> Text(s.responderName + tr(" این درخواست را قبول کرده و در راه است (از ", " قبل هذا الطلب وهو في الطريق (من ", " accepted this request and is on the way (from ") + timeFa(s.atMs) + ").", color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(tr("از طریق ", "عبر ", "via ") + Geo.faDigits("${c.open.hopCount}") + tr(" واسطه • امضای فرستنده بررسی شد • نام‌ها تأییدنشده‌اند", " وسيط • توقيع المرسل موثَّق • الأسماء غير موثَّقة", " relays • sender signature verified • names unverified"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SosButton(onClick: () -> Unit) {
    val reduce = LocalReduceMotion.current || LocalPerf.current.lite
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
        if (reduce) Box(Modifier.size(180.dp).clip(CircleShape).background(Ash.Red.copy(alpha = 0.18f)))
        else {
            // Heartbeat pulse: two rings ripple outward and fade, offset by half a beat; the core breathes slightly.
            val t = rememberInfiniteTransition(label = "pulse")
            val p1 by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = androidx.compose.animation.core.LinearOutSlowInEasing)), label = "p1")
            val p2 by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = androidx.compose.animation.core.LinearOutSlowInEasing), initialStartOffset = androidx.compose.animation.core.StartOffset(900)), label = "p2")
            val breathe by t.animateFloat(1f, 1.05f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "b")
            listOf(p1, p2).forEach { p ->
                Box(Modifier.size(150.dp).graphicsLayer { val sc = 1f + 0.38f * p; scaleX = sc; scaleY = sc; alpha = (1f - p) * 0.55f }
                    .clip(CircleShape).background(Ash.Red))
            }
            Box(Modifier.size(170.dp).graphicsLayer { scaleX = breathe; scaleY = breathe }.clip(CircleShape).background(Ash.Red.copy(alpha = 0.18f)))
        }
        Box(
            Modifier.size(150.dp).clip(CircleShape).background(Ash.Red).border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape).pressable(onClick, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SOS", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                Text(tr("درخواست کمک", "طلب مساعدة", "Help request"), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
