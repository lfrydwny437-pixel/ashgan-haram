package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.ui.components.EmojiAwareText
import ir.ashganharam.app.core.i18n.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.mesh.MeshManager
import ir.ashganharam.app.mesh.MeshPhase
import ir.ashganharam.app.mesh.RadioCheck
import ir.ashganharam.app.ui.components.ChatComposer
import ir.ashganharam.app.ui.components.MediaContent
import ir.ashganharam.app.ui.components.mediaRefOf
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.mesh.MeshMessageEntity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun timeFa(ms: Long): String = Geo.faDigits(SimpleDateFormat("HH:mm", Locale.US).format(Date(ms)))

/** Explains, asks for permissions, checks Bluetooth/Wi-Fi/location and switches the offline network on/off. */
@Composable
fun MeshControlCard(app: AshganApplication) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val state by app.mesh.state.collectAsState()
    var explain by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var radio by remember { mutableStateOf(app.mesh.radioStatus()) }
    fun tryStart() {
        radio = app.mesh.radioStatus()
        app.mesh.start()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (app.mesh.hasPermissions()) { denied = false; explain = false; tryStart() } else denied = true
    }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { radio = app.mesh.radioStatus() }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { radio = app.mesh.radioStatus() }
    LaunchedEffect(state.phase) { radio = app.mesh.radioStatus() }
    val connecting by app.mesh.connecting.collectAsState()
    val linkKind = ir.ashganharam.app.core.mesh2.LinkStatus.of(state.running, state.working, state.phase == MeshPhase.FAILED || state.phase == MeshPhase.WAITING_RADIO, connecting, state.connectedCount)
    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                ir.ashganharam.app.ui.components.ConnectionRadar(linkKind, 56.dp)
                Icon3D(R.drawable.ic3d_satellite_antenna, 26.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("شبکهٔ آفلاین (بدون اینترنت)", "الشبكة دون إنترنت", "Offline network (no internet)"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state.phase) {
                        MeshPhase.OFF -> tr("خاموش", "متوقفة", "off")
                        MeshPhase.CHECKING -> tr("در حال بررسی بلوتوث و مجوزها...", "جارٍ التحقق من البلوتوث والأذونات...", "Checking Bluetooth and permissions...")
                        MeshPhase.STARTING -> tr("در حال راه‌اندازی", "جارٍ التشغيل", "Starting") + (if (state.attempt > 1) tr(" (تلاش ", " (محاولة ", " (attempt ") + Geo.faDigits("${state.attempt}") + ")" else "") + "..."
                        MeshPhase.WAITING_RADIO -> tr("منتظر روشن شدن بلوتوث / موقعیت", "بانتظار تشغيل البلوتوث / الموقع", "Waiting for Bluetooth / location")
                        MeshPhase.FAILED -> tr("راه نیفتاد — دوباره تلاش می‌شود", "لم تبدأ — تُعاد المحاولة", "Did not start — retrying")
                        MeshPhase.PARTIAL -> tr("روشن (فقط جست‌وجو) — ", "تعمل (بحث فقط) — ", "On (search only) — ") + Geo.faDigits("${state.connectedCount}") + tr(" گوشی متصل", " هاتف متصل", " phones connected")
                        MeshPhase.ACTIVE -> if (state.connectedCount == 0) tr("روشن — در حال جست‌وجو...", "تعمل — جارٍ البحث...", "On — searching...") else tr("روشن — ", "تعمل — ", "On — ") + Geo.faDigits("${state.connectedCount}") + tr(" گوشی متصل", " هاتف متصل", " phones connected")
                    },
                    color = when (state.phase) { MeshPhase.ACTIVE -> Ash.Green; MeshPhase.OFF -> Ash.Muted; MeshPhase.FAILED -> Ash.Red; else -> Ash.Gold },
                    style = MaterialTheme.typography.labelLarge,
                )
                if (state.running) {
                    Spacer(Modifier.height(4.dp))
                    ir.ashganharam.app.ui.components.ConnectionChip(linkKind, when (linkKind) {
                        ir.ashganharam.app.core.mesh2.LinkStatus.Kind.CONNECTED -> tr("متصل به ", "متصل بـ ", "Linked to ") + Geo.faDigits("${state.connectedCount}") + tr(" گوشی", " هاتف", " phones")
                        ir.ashganharam.app.core.mesh2.LinkStatus.Kind.CONNECTING -> tr("در حال اتصال…", "جارٍ الاتصال…", "Connecting…")
                        ir.ashganharam.app.core.mesh2.LinkStatus.Kind.SEARCHING -> tr("در حال جست‌وجو…", "جارٍ البحث…", "Searching…")
                        ir.ashganharam.app.core.mesh2.LinkStatus.Kind.PROBLEM -> tr("مشکل اتصال", "مشكلة اتصال", "Connection problem")
                        ir.ashganharam.app.core.mesh2.LinkStatus.Kind.OFF -> tr("خاموش", "متوقفة", "Off")
                    })
                }
            }
            Switch(
                checked = state.running,
                onCheckedChange = { on ->
                    if (!on) app.mesh.stop()
                    else if (app.mesh.hasPermissions()) tryStart()
                    else explain = true
                },
                colors = SwitchDefaults.colors(checkedThumbColor = Ash.Bg, checkedTrackColor = Ash.Gold),
            )
        }
        if (explain && !state.running) {
            Spacer(Modifier.height(10.dp))
            Text(
                tr("برای پیدا کردن گوشی‌های نزدیک بدون اینترنت، برنامه از بلوتوث و Wi‑Fi استفاده می‌کند. اندروید برای این کار مجوز «دستگاه‌های نزدیک» و «موقعیت» می‌خواهد. ", "للعثور على الهواتف القريبة دون إنترنت يستخدم التطبيق البلوتوث والواي فاي. ويطلب أندرويد لذلك إذني «الأجهزة القريبة» و«الموقع». ", "To find nearby phones without internet the app uses Bluetooth and Wi-Fi. Android asks for the «Nearby devices» and «Location» permissions for that. ") +
                    tr("موقعیت شما بدون رضایت جداگانه ارسال نمی‌شود؛ فقط در درخواست کمک (SOS) و پس از تأیید خودتان.", "لا يُرسَل موقعك دون موافقة منفصلة؛ فقط في طلب المساعدة (SOS) وبعد تأكيدك.", "Your position is never sent without separate consent; only in a help request (SOS), after you confirm."),
                color = Ash.Cream, style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))
            GoldButton(tr("اجازه می‌دهم", "أسمح", "Allow"), { launcher.launch(MeshManager.requiredPermissions()) }, Modifier.fillMaxWidth())
        }
        if (denied) {
            Spacer(Modifier.height(8.dp))
            when (app.mesh.permissionProblem()) {
                ir.ashganharam.app.core.mesh2.MeshPermissions.Problem.PRECISE_LOCATION -> InfoBanner(tr("شما فقط «موقعیت تقریبی» داده‌اید؛ اندروید ۱۲ برای پیدا کردن گوشی‌های نزدیک «موقعیت دقیق» می‌خواهد. در تنظیمات برنامه ← مجوزها ← موقعیت، «استفاده از موقعیت دقیق» را روشن کنید.", "منحت «الموقع التقريبي» فقط؛ وأندرويد ١٢ يحتاج «الموقع الدقيق» للعثور على الهواتف القريبة. من إعدادات التطبيق ← الأذونات ← الموقع فعّل «استخدام الموقع الدقيق».", "You allowed only «approximate location»; Android 12 needs «precise location» to find nearby phones. In app settings → Permissions → Location, turn on «Use precise location»."), Ash.Red)
                ir.ashganharam.app.core.mesh2.MeshPermissions.Problem.WIFI_DEVICES -> InfoBanner(tr("مجوز «دستگاه‌های Wi‑Fi نزدیک» داده نشده؛ بدون آن اتصال سریع گوشی‌به‌گوشی کار نمی‌کند.", "لم يُمنح إذن «أجهزة Wi‑Fi القريبة»؛ ودونه لا يعمل الاتصال السريع بين الهواتف.", "The «Nearby Wi-Fi devices» permission is missing; fast phone-to-phone links need it."), Ash.Red)
                else -> {}
            }
            Spacer(Modifier.height(4.dp))
            InfoBanner(tr("بدون این مجوزها شبکهٔ آفلاین کار نمی‌کند. از تنظیمات اندروید ← برنامه‌ها ← عاشقان حرم ← مجوزها، «دستگاه‌های نزدیک» و «موقعیت» را روشن کنید.", "دون هذه الأذونات لا تعمل الشبكة دون إنترنت. من إعدادات أندرويد ← التطبيقات ← عشّاق الحرم ← الأذونات، فعّل «الأجهزة القريبة» و«الموقع».", "Without these permissions the offline network cannot work. In Android Settings → Apps → Ashgan Haram → Permissions, turn on «Nearby devices» and «Location»."), Ash.Red)
            Spacer(Modifier.height(6.dp))
            GoldButton(tr("باز کردن تنظیمات برنامه", "فتح إعدادات التطبيق", "Open app settings"), {
                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName))) }
            }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
        }
        // Radio checklist (shown while the switch is on or when something blocks it)
        if (state.running || explain) {
            val r = radio
            Spacer(Modifier.height(10.dp))
            RadioRow(tr("بلوتوث", "البلوتوث", "Bluetooth"), r.bluetoothOn, if (r.bluetoothOn) tr("روشن", "تعمل", "on") else tr("خاموش — لازم است", "مطفأ — مطلوب", "Off — required"),
                if (!r.bluetoothOn) tr("روشن کردن", "تشغيل", "Turn on") else null) {
                runCatching { btLauncher.launch(RadioCheck.bluetoothEnableIntent()) }
                    .onFailure { runCatching { settingsLauncher.launch(RadioCheck.bluetoothSettingsIntent()) } }
            }
            RadioRow("Wi‑Fi", r.wifiOn, if (r.wifiOn) tr("روشن (اتصال به اینترنت لازم نیست)", "يعمل (لا حاجة للاتصال بالإنترنت)", "On (no internet connection needed)") else tr("خاموش — پیشنهاد می‌شود؛ سرعت و برد بیشتر", "مطفأ — يُنصح بتشغيله؛ سرعة ومدى أكبر", "Off — recommended; faster and longer range"),
                if (!r.wifiOn) tr("روشن کردن", "تشغيل", "Turn on") else null) { runCatching { settingsLauncher.launch(RadioCheck.wifiIntent()) } }
            RadioRow(tr("موقعیت مکانی (Location)", "الموقع (Location)", "Location"), r.locationOn,
                if (r.locationOn) tr("روشن", "تعمل", "on") else if (r.locationRequired) tr("خاموش — در این نسخهٔ اندروید لازم است", "مطفأ — مطلوب في هذا الإصدار من أندرويد", "Off — required on this Android version") else tr("خاموش — برای SOS و فاصله‌ها پیشنهاد می‌شود", "مطفأ — يُنصح به لـ SOS والمسافات", "Off — recommended for SOS and distances"),
                if (!r.locationOn) tr("روشن کردن", "تشغيل", "Turn on") else null) { runCatching { settingsLauncher.launch(RadioCheck.locationIntent()) } }
        }
        state.lastError?.let {
            Spacer(Modifier.height(8.dp))
            InfoBanner(it, if (state.phase == MeshPhase.PARTIAL || state.phase == MeshPhase.STARTING) Ash.Gold else Ash.Red)
            state.errorCode?.let { c -> Text(tr("کد فنی برای پشتیبانی: ", "رمز تقني للدعم: ", "Technical code for support: ") + c, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
            if (state.phase == MeshPhase.FAILED || state.phase == MeshPhase.WAITING_RADIO) {
                Spacer(Modifier.height(6.dp))
                GoldButton(tr("تلاش دوباره", "إعادة المحاولة", "Try again"), { tryStart() }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            }
        }
    }
}

@Composable
private fun RadioRow(title: String, ok: Boolean, detail: String, action: String?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (ok) Ash.Green else Ash.Red))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
            Text(detail, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
        if (action != null) Text(action, color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).pressable(onAction, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@Composable
fun CompanionsScreen(app: AshganApplication, nav: Navigator, onBack: (() -> Unit)?) {
    val state by app.mesh.state.collectAsState()
    ScreenScaffold(tr("همراهان نزدیک", "الرفاق القريبون", "Nearby companions"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            run { val sv by app.mesh.servant.collectAsState(); if (sv.total > 0) ServantCard(sv.today(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()))) }
            MeshControlCard(app)
            ReachCard(app, state.connectedCount)
            InfoBanner(tr("شناسهٔ این گوشی: ", "معرّف هذا الهاتف: ", "This phone's ID: ") + MeshIdentity.fingerprint + tr(" — این کد را به همراهانتان بگویید تا پیام‌هایتان را بشناسند.", " — أخبر رفاقك بهذا الرمز ليتعرّفوا على رسائلك.", " — tell your companions this code so they recognise your messages."))
            InfoBanner(tr("برد هر اتصال محدود است (معمولاً ده‌ها متر) و پیام‌ها از گوشی‌ای به گوشی دیگر دست‌به‌دست می‌شوند؛ رسیدن پیام تضمین نمی‌شود. در پس‌زمینه فقط وقتی کار می‌کند که «کار در پس‌زمینه» را در تنظیمات روشن کنید.", "مدى كل اتصال محدود (عادةً عشرات الأمتار) والرسائل تنتقل من هاتف لآخر؛ وصول الرسالة غير مضمون. يعمل في الخلفية فقط إن شغّلت «العمل في الخلفية» في الإعدادات.", "Each connection has limited range (usually tens of metres) and messages hop from phone to phone; delivery is not guaranteed. It runs in the background only if you turn on «Run in the background» in Settings."))
            if (state.peers.isEmpty()) {
                EmptyState(R.drawable.ic3d_busts_in_silhouette, if (state.running) tr("هنوز گوشی‌ای پیدا نشده", "لم يُعثر على أي هاتف بعد", "No phone found yet") else tr("شبکه خاموش است", "الشبكة متوقفة", "The network is off"),
                    tr("گوشی‌های نزدیکی که «عاشقان حرم» را باز و شبکهٔ آفلاین را روشن کرده‌اند اینجا نمایش داده می‌شوند.", "تظهر هنا الهواتف القريبة التي تفتح «عشّاق الحرم» وتشغّل الشبكة دون إنترنت.", "Nearby phones running Ashgan Haram with the offline network on appear here."))
            } else {
                state.peers.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().enterStagger(i).clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (p.key != null) Avatar(p.avatar, p.displayName.ifBlank { tr("ز", "ز", "P") }, 32.dp) else Icon3D(R.drawable.ic3d_bust_in_silhouette, 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (p.displayName.isNotBlank()) p.displayName + " • " + p.name.removePrefix("AH1-").take(4) else tr("زائر ", "زائر ", "Pilgrim ") + p.name.removePrefix("AH1-").take(4), color = Ash.Cream)
                            ir.ashganharam.app.ui.components.ConnectionChip(
                                if (p.connected) ir.ashganharam.app.core.mesh2.LinkStatus.Kind.CONNECTED else ir.ashganharam.app.core.mesh2.LinkStatus.Kind.SEARCHING,
                                if (p.connected) tr("متصل", "متصل", "Connected") else tr("پیدا شد", "عُثر عليه", "Found"))
                        }
                        if (p.key != null && p.connected && p.key !in app.settings.blocked.value) PrivateMessageButton(nav, p.key)
                    }
                }
            }
            GoldButton(tr("گفت‌وگوی نزدیک (پیام آفلاین)", "محادثة قريبة (رسائل دون إنترنت)", "Nearby chat (offline messages)"), { nav.go(Route.Chat) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ChatScreen(app: AshganApplication, onBack: () -> Unit, onCaravans: () -> Unit = {}, nav: Navigator? = null) {
    val state by app.mesh.state.collectAsState()
    val messages by app.mesh.chat.collectAsState(initial = emptyList())
    var text by remember { mutableStateOf("") }
    var lastResult by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size) }
    ScreenScaffold(tr("پیام آفلاین", "رسالة دون إنترنت", "Offline message"), onBack) {
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                MeshControlCard(app)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Gold.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .pressable(onCaravans, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon3D(R.drawable.ic3d_busts_in_silhouette, 32.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("کاروان‌ها (گروه خصوصی رمزنگاری‌شده)", "القوافل (مجموعة خاصة مشفّرة)", "Caravans (private encrypted groups)"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                        Text(tr("ساخت کاروان یا پیوستن با کد", "إنشاء قافلة أو الانضمام برمز", "Create a caravan or join with a code"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("‹", color = Ash.Muted)
                }
                if (nav != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Gold.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                            .pressable({ nav.go(Route.Contacts) }, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon3D(R.drawable.ic3d_locked_with_key, 32.dp); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("پیام‌رسان: مخاطبان، پیام خصوصی و تماس", "المراسلة: جهات الاتصال والرسائل والمكالمات", "Messenger: contacts, private messages & calls"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                            Text(tr("متن، عکس، صدا، فایل، تماس صوتی و تصویری؛ رمزنگاری‌شده، بدون اینترنت", "نص وصورة وصوت وملف ومكالمات؛ مشفّرة دون إنترنت", "Text, photo, voice, files, voice & video calls; encrypted, no internet"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        Text("‹", color = Ash.Muted)
                    }
                }
                Spacer(Modifier.height(8.dp))
                InfoBanner(tr("کانال عمومی نزدیک: پیام‌ها رمزنگاری نشده‌اند و هر کسی در نزدیکی که برنامه را دارد می‌تواند آن‌ها را ببیند. اطلاعات خصوصی ننویسید. پیام‌ها ۶ ساعت نگه داشته و حداکثر ۴ بار دست‌به‌دست می‌شوند؛ عکس و صدا فقط تا ۲ گوشی آن‌طرف‌تر می‌رسند. برای عکس و صدای خصوصی از کاروان استفاده کنید.", "قناة عامة قريبة: الرسائل غير مشفّرة ويمكن لأي شخص قريب لديه التطبيق رؤيتها. لا تكتب معلومات خاصة. تُحفَظ الرسائل ٦ ساعات وتنتقل ٤ مرات كحد أقصى؛ والصور والصوت تصل حتى هاتفين فقط. للصور والصوت الخاصة استخدم القافلة.", "Public nearby channel: messages are not encrypted and anyone nearby with the app can read them. Do not write private information. Messages are kept 6 hours and hop at most 4 times; photos and voice reach at most 2 phones away. Use a caravan for private photos and voice."))
            }
            if (messages.isEmpty()) item {
                EmptyState(R.drawable.ic3d_speech_balloon, tr("هنوز پیامی نیست", "لا رسائل بعد", "No messages yet"), tr("اولین پیام را بنویسید. اگر کسی متصل نباشد، پیام در صف می‌ماند و با اتصال گوشی بعدی ارسال می‌شود.", "اكتب أول رسالة. إن لم يكن أحد متصلًا تبقى الرسالة في الطابور وتُرسَل مع اتصال الهاتف التالي.", "Write the first message. If nobody is connected it waits in the queue and goes out with the next phone that connects."))
            }
            items(messages, key = { it.messageId }) { m -> ChatBubble(m, app, nav) }
        }
        lastResult?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
        fun report(n: Int) {
            lastResult = if (n == 0) tr("در صف ذخیره شد؛ هیچ گوشی متصلی نیست.", "حُفظت في الطابور؛ لا يوجد هاتف متصل.", "Saved in the queue; no phone connected.") else tr("در حال تحویل به ", "جارٍ التسليم إلى ", "Delivering to ") + Geo.faDigits("$n") + tr(" گوشی متصل...", " هاتف متصل...", " phones connected...")
        }
        ChatComposer(
            tr("پیام برای زائران نزدیک...", "رسالة للزوار القريبين...", "Message to nearby pilgrims..."), 500,
            onSendText = { t -> scope.launch { report(app.mesh.send("chat", t)) } },
            onSendMedia = { pm, cap -> scope.launch { app.mesh.media?.let { report(it.sendPublic(pm.meta, pm.data, cap)) } } },
        )
        if (!state.running) Spacer(Modifier.height(0.dp))
    }
}

@Composable
private fun ChatBubble(m: MeshMessageEntity, app: AshganApplication, nav: Navigator? = null) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.isMine) Alignment.Start else Alignment.End) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (m.isMine) Ash.Elevated else Ash.Surface)
                .border(1.dp, if (m.isMine) Ash.Gold.copy(alpha = 0.5f) else Ash.Border, RoundedCornerShape(20.dp)).padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!m.isMine) { Avatar(m.senderAvatar, m.senderName.ifBlank { tr("ز", "ز", "P") }, 24.dp); Spacer(Modifier.width(6.dp)) }
                Text(if (m.isMine) tr("من", "أنا", "Me") else (if (m.senderName.isNotBlank()) m.senderName + " • " + m.senderLabel.removePrefix(tr("زائر ", "زائر ", "Pilgrim ")) else m.senderLabel),
                    color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
                if (!m.isMine && nav != null) {
                    Spacer(Modifier.width(6.dp))
                    Icon3D(ir.ashganharam.app.R.drawable.ic3d_locked, 28.dp, Modifier.clip(CircleShape).pressable({ nav.go(Route.PrivateChat(m.senderKeyId)) }, CircleShape).padding(4.dp))
                }
            }
            val ref = remember(m.extra) { mediaRefOf(m.extra) }
            if (ref != null) {
                Spacer(Modifier.height(4.dp))
                val handedFlow = remember(ref.meta.id) { app.mesh.dao.minHandedOf(ref.meta.id) }
                val handed by handedFlow.collectAsState(initial = null)
                app.mesh.media?.let { MediaContent(ref, it, m.isMine, if (m.isMine) handed ?: 0 else null) }
            }
            if (m.body.isNotBlank()) EmojiAwareText(m.body, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
            val status = if (m.isMine) {
                if (m.handedToPeers == 0) tr("در صف — هنوز به هیچ گوشی تحویل نشده", "في الطابور — لم يُسلَّم لأي هاتف بعد", "Queued — not handed to any phone yet") else tr("تحویل به ", "سُلِّم إلى ", "Handed to ") + Geo.faDigits("${m.handedToPeers}") + tr(" گوشی نزدیک (تأیید خواندن ندارد)", " هاتف قريب (لا يوجد تأكيد قراءة)", " nearby phones (no read receipts)")
            } else tr("از طریق ", "عبر ", "via ") + Geo.faDigits("${m.hopCount}") + tr(" واسطه", " وسيط", " relays")
            Text(timeFa(m.createdAtMs) + " • " + status, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * v1.20 honest reach: one radio hop is tens of metres in a crowd; 2 km is reached only by many phones relaying in a
 * chain (store-and-forward). Shows the estimate from the most relays a message to me crossed in the last 30 minutes.
 */
@Composable
fun ReachCard(app: AshganApplication, linked: Int) {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(10_000); tick++ } }
    val hops = remember(tick, linked) { maxOf(app.mesh.recentMaxHops(), if (linked > 0) 1 else 0) }
    val wifi = remember(tick) { app.mesh.radioStatus().wifiOn }
    val r = ir.ashganharam.app.core.call.Reach.estimate(maxOf(hops, 1), wifi)
    val need = ir.ashganharam.app.core.call.Reach.phonesFor(2000, wifi)
    AshCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_antenna_bars, 34.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("برد تخمینی شبکه", "المدى التقديري للشبكة", "Estimated network reach"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                Text(if (hops == 0) tr("هنوز گوشی‌ای وصل نیست", "لا هاتف متصل بعد", "No phone linked yet")
                    else tr("حدود ", "حوالي ", "About ") + Geo.faDigits("${r.first}–${r.last}") + tr(" متر (", " متر (", " m (") + Geo.faDigits("$hops") + tr(" جهش)", " قفزة)", " hops)"),
                    color = Ash.GoldLight, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("هر جهش رادیویی در شلوغی حدود ", "كل قفزة لاسلكية في الزحام نحو ", "Each radio hop in a crowd is about ") +
            Geo.faDigits(ir.ashganharam.app.core.call.Reach.perHop(wifi).let { "${it.first}–${it.last}" }) +
            tr(" متر است. برای ۲ کیلومتر باید حدود ", " متر. لبلوغ ٢ كم يلزم نحو ", " m. Covering 2 km needs about ") + Geo.faDigits("${need.first}–${need.last}") +
            tr(" گوشی با برنامه در زنجیره باشند؛ پیام‌ها تا ۲۳ ساعت نگه داشته و دست‌به‌دست می‌شوند. تماس صوتی تا ۳ گوشی واسطه و تماس تصویری فقط مستقیم. روشن بودن Wi‑Fi برد هر جهش را بیشتر می‌کند؛ «ایستگاه رله» در تنظیمات هم کمک می‌کند.",
                " هاتفًا بالتطبيق في سلسلة؛ تُحفظ الرسائل حتى ٢٣ ساعة وتنتقل. الصوت حتى ٣ وسطاء والفيديو مباشر فقط. تشغيل الواي فاي يزيد المدى.",
                " phones with the app in a chain; messages are kept up to 23 h and passed on. Voice calls cross up to 3 relays, video is direct only. Wi-Fi on gives each hop more range; «relay station» in Settings helps too."),
            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
    }
}
