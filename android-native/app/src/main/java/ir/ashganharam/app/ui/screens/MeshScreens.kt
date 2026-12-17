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

/** Explains, asks for permissions and switches the offline network on/off. */
@Composable
fun MeshControlCard(app: AshganApplication) {
    val state by app.mesh.state.collectAsState()
    var explain by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (app.mesh.hasPermissions()) { denied = false; app.mesh.start() } else denied = true
    }
    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_satellite_antenna, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("شبکهٔ آفلاین (بدون اینترنت)", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        !state.running -> "خاموش"
                        state.connectedCount == 0 -> "روشن — در حال جست‌وجو..."
                        else -> "روشن — " + Geo.faDigits("${state.connectedCount}") + " گوشی متصل"
                    },
                    color = if (state.running) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelLarge,
                )
            }
            Switch(
                checked = state.running,
                onCheckedChange = { on ->
                    if (!on) app.mesh.stop()
                    else if (app.mesh.hasPermissions()) app.mesh.start()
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
            InfoBanner("بدون این مجوزها شبکهٔ آفلاین کار نمی‌کند. می‌توانید از تنظیمات اندروید ← برنامه‌ها ← عاشقان حرم ← مجوزها آن‌ها را فعال کنید.", Ash.Red)
        }
        state.lastError?.let { Spacer(Modifier.height(8.dp)); InfoBanner(it, Ash.Red) }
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
fun ChatScreen(app: AshganApplication, onBack: () -> Unit) {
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
            Text(if (m.isMine) "من" else m.senderLabel, color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
            Text(m.body, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
            val status = if (m.isMine) {
                if (m.handedToPeers == 0) "در صف — هنوز به هیچ گوشی تحویل نشده" else "تحویل به " + Geo.faDigits("${m.handedToPeers}") + " گوشی نزدیک (تأیید خواندن ندارد)"
            } else "از طریق " + Geo.faDigits("${m.hopCount}") + " واسطه"
            Text(timeFa(m.createdAtMs) + " • " + status, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
