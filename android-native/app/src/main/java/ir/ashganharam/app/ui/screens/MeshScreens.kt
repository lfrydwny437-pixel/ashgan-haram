package ir.ashganharam.app.ui.screens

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
    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_satellite_antenna, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("شبکهٔ آفلاین (بدون اینترنت)", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text(
                    when (state.phase) {
                        MeshPhase.OFF -> "خاموش"
                        MeshPhase.CHECKING -> "در حال بررسی بلوتوث و مجوزها..."
                        MeshPhase.STARTING -> "در حال راه‌اندازی" + (if (state.attempt > 1) " (تلاش " + Geo.faDigits("${state.attempt}") + ")" else "") + "..."
                        MeshPhase.WAITING_RADIO -> "منتظر روشن شدن بلوتوث / موقعیت"
                        MeshPhase.FAILED -> "راه نیفتاد — دوباره تلاش می‌شود"
                        MeshPhase.PARTIAL -> "روشن (فقط جست‌وجو) — " + Geo.faDigits("${state.connectedCount}") + " گوشی متصل"
                        MeshPhase.ACTIVE -> if (state.connectedCount == 0) "روشن — در حال جست‌وجو..." else "روشن — " + Geo.faDigits("${state.connectedCount}") + " گوشی متصل"
                    },
                    color = when (state.phase) { MeshPhase.ACTIVE -> Ash.Green; MeshPhase.OFF -> Ash.Muted; MeshPhase.FAILED -> Ash.Red; else -> Ash.Gold },
                    style = MaterialTheme.typography.labelLarge,
                )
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
                "برای پیدا کردن گوشی‌های نزدیک بدون اینترنت، برنامه از بلوتوث و Wi‑Fi استفاده می‌کند. اندروید برای این کار مجوز «دستگاه‌های نزدیک» و «موقعیت» می‌خواهد. " +
                    "موقعیت شما بدون رضایت جداگانه ارسال نمی‌شود؛ فقط در درخواست کمک (SOS) و پس از تأیید خودتان.",
                color = Ash.Cream, style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))
            GoldButton("اجازه می‌دهم", { launcher.launch(MeshManager.requiredPermissions()) }, Modifier.fillMaxWidth())
        }
        if (denied) {
            Spacer(Modifier.height(8.dp))
            InfoBanner("بدون این مجوزها شبکهٔ آفلاین کار نمی‌کند. از تنظیمات اندروید ← برنامه‌ها ← عاشقان حرم ← مجوزها، «دستگاه‌های نزدیک» و «موقعیت» را روشن کنید.", Ash.Red)
            Spacer(Modifier.height(6.dp))
            GoldButton("باز کردن تنظیمات برنامه", {
                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName))) }
            }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
        }
        // Radio checklist (shown while the switch is on or when something blocks it)
        if (state.running || explain) {
            val r = radio
            Spacer(Modifier.height(10.dp))
            RadioRow("بلوتوث", r.bluetoothOn, if (r.bluetoothOn) "روشن" else "خاموش — لازم است",
                if (!r.bluetoothOn) "روشن کردن" else null) {
                runCatching { btLauncher.launch(RadioCheck.bluetoothEnableIntent()) }
                    .onFailure { runCatching { settingsLauncher.launch(RadioCheck.bluetoothSettingsIntent()) } }
            }
            RadioRow("Wi‑Fi", r.wifiOn, if (r.wifiOn) "روشن (اتصال به اینترنت لازم نیست)" else "خاموش — پیشنهاد می‌شود؛ سرعت و برد بیشتر",
                if (!r.wifiOn) "روشن کردن" else null) { runCatching { settingsLauncher.launch(RadioCheck.wifiIntent()) } }
            RadioRow("موقعیت مکانی (Location)", r.locationOn,
                if (r.locationOn) "روشن" else if (r.locationRequired) "خاموش — در این نسخهٔ اندروید لازم است" else "خاموش — برای SOS و فاصله‌ها پیشنهاد می‌شود",
                if (!r.locationOn) "روشن کردن" else null) { runCatching { settingsLauncher.launch(RadioCheck.locationIntent()) } }
        }
        state.lastError?.let {
            Spacer(Modifier.height(8.dp))
            InfoBanner(it, if (state.phase == MeshPhase.PARTIAL || state.phase == MeshPhase.STARTING) Ash.Gold else Ash.Red)
            state.errorCode?.let { c -> Text("کد فنی برای پشتیبانی: " + c, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
            if (state.phase == MeshPhase.FAILED || state.phase == MeshPhase.WAITING_RADIO) {
                Spacer(Modifier.height(6.dp))
                GoldButton("تلاش دوباره", { tryStart() }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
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
fun CompanionsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val state by app.mesh.state.collectAsState()
    ScreenScaffold("همراهان نزدیک", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MeshControlCard(app)
            InfoBanner("شناسهٔ این گوشی: " + MeshIdentity.fingerprint + " — این کد را به همراهانتان بگویید تا پیام‌هایتان را بشناسند.")
            InfoBanner("فقط تا وقتی برنامه باز است کار می‌کند. برد هر اتصال محدود است (معمولاً ده‌ها متر) و پیام‌ها از گوشی‌ای به گوشی دیگر دست‌به‌دست می‌شوند؛ رسیدن پیام تضمین نمی‌شود.")
            if (state.peers.isEmpty()) {
                EmptyState(R.drawable.ic3d_busts_in_silhouette, if (state.running) "هنوز گوشی‌ای پیدا نشده" else "شبکه خاموش است",
                    "گوشی‌های نزدیکی که «عاشقان حرم» را باز و شبکهٔ آفلاین را روشن کرده‌اند اینجا نمایش داده می‌شوند.")
            } else {
                state.peers.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon3D(R.drawable.ic3d_bust_in_silhouette, 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("زائر " + p.name.removePrefix("AH1-").take(4), color = Ash.Cream, modifier = Modifier.weight(1f))
                        Text(if (p.connected) "متصل" else "پیدا شد", color = if (p.connected) Ash.Green else Ash.Gold, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            GoldButton("گفت‌وگوی نزدیک (پیام آفلاین)", { nav.go(Route.Chat) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun ChatScreen(app: AshganApplication, onBack: () -> Unit, onCaravans: () -> Unit = {}) {
    val state by app.mesh.state.collectAsState()
    val messages by app.mesh.chat.collectAsState(initial = emptyList())
    var text by remember { mutableStateOf("") }
    var lastResult by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size) }
    ScreenScaffold("پیام آفلاین", onBack) {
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
                        Text("کاروان‌ها (گروه خصوصی رمزنگاری‌شده)", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                        Text("ساخت کاروان یا پیوستن با کد", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("‹", color = Ash.Muted)
                }
                Spacer(Modifier.height(8.dp))
                InfoBanner("کانال عمومی نزدیک: پیام‌ها رمزنگاری نشده‌اند و هر کسی در نزدیکی که برنامه را دارد می‌تواند آن‌ها را ببیند. اطلاعات خصوصی ننویسید. پیام‌ها ۶ ساعت نگه داشته و حداکثر ۴ بار دست‌به‌دست می‌شوند.")
            }
            if (messages.isEmpty()) item {
                EmptyState(R.drawable.ic3d_speech_balloon, "هنوز پیامی نیست", "اولین پیام را بنویسید. اگر کسی متصل نباشد، پیام در صف می‌ماند و با اتصال گوشی بعدی ارسال می‌شود.")
            }
            items(messages, key = { it.messageId }) { m -> ChatBubble(m) }
        }
        lastResult?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
        Row(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                .border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                if (text.isEmpty()) Text("پیام برای زائران نزدیک...", color = Ash.Muted)
                BasicTextField(text, { if (it.length <= 500) text = it }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(if (text.isNotBlank()) Ash.Gold else Ash.Elevated)
                    .pressable({
                        val t = text.trim()
                        if (t.isNotEmpty()) {
                            text = ""
                            scope.launch {
                                val n = app.mesh.send("chat", t)
                                lastResult = if (n == 0) "در صف ذخیره شد؛ هیچ گوشی متصلی نیست." else "در حال تحویل به " + Geo.faDigits("$n") + " گوشی متصل..."
                            }
                        }
                    }, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("➤", color = if (text.isNotBlank()) Ash.Bg else Ash.Muted) }
        }
        if (!state.running) Spacer(Modifier.height(0.dp))
    }
}

@Composable
private fun ChatBubble(m: MeshMessageEntity) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.isMine) Alignment.Start else Alignment.End) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (m.isMine) Ash.Elevated else Ash.Surface)
                .border(1.dp, if (m.isMine) Ash.Gold.copy(alpha = 0.5f) else Ash.Border, RoundedCornerShape(20.dp)).padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!m.isMine) { Avatar(m.senderAvatar, m.senderName.ifBlank { "ز" }, 24.dp); Spacer(Modifier.width(6.dp)) }
                Text(if (m.isMine) "من" else (if (m.senderName.isNotBlank()) m.senderName + " • " + m.senderLabel.removePrefix("زائر ") else m.senderLabel),
                    color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
            }
            Text(m.body, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
            val status = if (m.isMine) {
                if (m.handedToPeers == 0) "در صف — هنوز به هیچ گوشی تحویل نشده" else "تحویل به " + Geo.faDigits("${m.handedToPeers}") + " گوشی نزدیک (تأیید خواندن ندارد)"
            } else "از طریق " + Geo.faDigits("${m.hopCount}") + " واسطه"
            Text(timeFa(m.createdAtMs) + " • " + status, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
