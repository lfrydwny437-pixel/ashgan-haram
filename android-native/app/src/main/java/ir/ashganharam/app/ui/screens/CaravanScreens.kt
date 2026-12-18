package ir.ashganharam.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.ImageUtils
import ir.ashganharam.app.core.caravan.CaravanLedger
import ir.ashganharam.app.core.caravan.DeliveryStage
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.Pill
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.components.sharedContainer
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun qrBitmap(text: String, size: Int = 512): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

@Composable
fun CaravansScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list by app.caravan.caravans.collectAsState(initial = emptyList())
    var mode by remember { mutableStateOf("") }   // "" | create | join
    var name by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            photo = withContext(Dispatchers.Default) {
                ImageUtils.decodeUri(context, uri, 600)?.let { ImageUtils.b64(ImageUtils.webpUnder(ImageUtils.circle(ImageUtils.squareCrop(it, 128)), 6_000, 70)) }
            }
        }
    }
    ScreenScaffold("کاروان‌ها", onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "intro") {
                InfoBanner("کاروان یک گروه خصوصی است: پیام‌ها روی گوشی شما رمزنگاری می‌شوند (رمزنگاری سرتاسری) و گوشی‌های دیگر فقط متن رمزشده را دست‌به‌دست می‌کنند. " +
                    "مدیر کاروان کد ورود را به همراهان می‌دهد؛ هر عضو با وارد کردن کد درخواست می‌دهد و هر وقت مسیری تا گوشی مدیر پیدا شود، خودکار عضو می‌شود.")
            }
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton("ساخت کاروان", { mode = "create"; msg = null }, Modifier.weight(1f))
                    GoldButton("پیوستن با کد", { mode = "join"; msg = null }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.Cream)
                }
            }
            if (mode == "create") item(key = "create") {
                AshCard(Modifier.fillMaxWidth()) {
                    Text("کاروان جدید (شما مدیر هستید)", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    AshField(name, { name = it.take(60) }, "نام کاروان (مثلاً: کاروان شهدای اصفهان)", singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(photo, name.ifBlank { "ک" }, 48.dp)
                        Spacer(Modifier.width(10.dp))
                        GoldButton("عکس (اختیاری)", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                    Spacer(Modifier.height(8.dp))
                    GoldButton("ساختن", {
                        if (name.trim().length < 2) { msg = "نام کاروان را بنویسید."; return@GoldButton }
                        scope.launch { val c = app.caravan.create(name, photo); mode = ""; name = ""; photo = null; nav.go(Route.CaravanChat(c.groupId)) }
                    }, Modifier.fillMaxWidth())
                }
            }
            if (mode == "join") item(key = "join") {
                AshCard(Modifier.fillMaxWidth()) {
                    Text("پیوستن به کاروان", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    AshField(code, { code = it.uppercase().take(14) }, "کد ۱۰ حرفی کاروان (مثلاً: K7Q4M-9ZDHT)", singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    GoldButton("ارسال درخواست عضویت", {
                        scope.launch {
                            if (app.caravan.requestJoin(code)) { msg = "درخواست در صف شبکهٔ آفلاین قرار گرفت. وقتی مسیری تا گوشی مدیر کاروان پیدا شود، کلید گروه خودکار می‌رسد."; mode = ""; code = "" }
                            else msg = "کد باید ۱۰ حرف/رقم باشد."
                        }
                    }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    GoldButton("اسکن QR با دوربین (بدون اینترنت)", { nav.go(Route.QrScan) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
            }
            msg?.let { m -> item(key = "msg") { InfoBanner(m) } }
            if (list.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_busts_in_silhouette, "هنوز عضو کاروانی نیستید", "یک کاروان بسازید یا با کدی که مدیر کاروان می‌دهد عضو شوید.")
            }
            itemsIndexed(list, key = { _, it -> it.groupId }) { i, c ->
                Row(
                    Modifier.animateItem().enterStagger(i).sharedContainer("caravan-" + c.groupId).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ if (c.status != "pending") nav.go(Route.CaravanChat(c.groupId)) }, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(c.photoB64, c.name, 44.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                        Text(when (c.status) {
                            "pending" -> "در انتظار رسیدن کلید از مدیر (از طریق شبکهٔ آفلاین)"
                            "removed" -> "مدیر شما را از این کاروان حذف کرده است"
                            else -> (if (c.isLeader) "مدیر • " else "") + Geo.faDigits("${app.caravan.members(c).count { !it.removed }}") + " عضو"
                        }, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (c.status == "pending") TextButtonSmall("لغو") { scope.launch { app.caravan.leave(c.groupId) } }
                }
            }
        }
    }
}

@Composable
private fun TextButtonSmall(text: String, onClick: () -> Unit) {
    Text(text, color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).pressable(onClick, RoundedCornerShape(10.dp)).padding(8.dp))
}

@Composable
fun CaravanChatScreen(app: AshganApplication, groupId: String, nav: Navigator, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val list by app.caravan.caravans.collectAsState(initial = emptyList())
    val c = list.firstOrNull { it.groupId == groupId }
    val rowsFlow = remember(groupId) { app.mesh.dao.caravanRows(groupId) }
    val rows by rowsFlow.collectAsState(initial = emptyList())
    val me = MeshIdentity.senderKeyId
    val members = remember(c) { c?.let { app.caravan.members(it) }.orEmpty() }
    val items = remember(rows, members) {
        val parsed = app.caravan.rows(rows)
        val keys = members.filter { !it.removed }.map { it.key }.toSet() + parsed.map { it.senderKey }   // only key holders can produce decryptable rows
        CaravanLedger.build(parsed, groupId, me, keys)
    }
    var text by remember { mutableStateOf("") }
    var showInfo by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(items.size) { if (items.isNotEmpty()) listState.animateScrollToItem(items.size) }
    ScreenScaffold(c?.name ?: "کاروان", onBack, Modifier.sharedContainer("caravan-$groupId"), actions = {
        TextButtonSmall(if (showInfo) "پیام‌ها" else "اعضا و کد") { showInfo = !showInfo }
    }) {
        if (c == null) { EmptyState(R.drawable.ic3d_busts_in_silhouette, "این کاروان پیدا نشد", ""); return@ScreenScaffold }
        if (showInfo) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c.isLeader) item(key = "code") {
                    val code = remember(c.joinCodeSealed) { app.caravan.joinCode(c) }
                    AshCard(Modifier.fillMaxWidth()) {
                        Text("کد ورود به کاروان", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(code ?: "—", color = Ash.Cream, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                            modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        if (code != null) {
                            val qr = remember(code) { qrBitmap(CARAVAN_QR_PREFIX + code).asImageBitmap() }
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Image(qr, "QR", modifier = Modifier.size(200.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(6.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("این کد را فقط به همراهان کاروان بدهید. هر کس کد را داشته باشد می‌تواند عضو شود؛ با حذف هر عضو، کد و کلید گروه عوض می‌شوند.",
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                item(key = "mtitle") { Text("اعضا", color = Ash.Cream, style = MaterialTheme.typography.titleMedium) }
                items(members.filter { !it.removed }, key = { it.key }) { m ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(null, m.name.ifBlank { "ع" }, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name.ifBlank { "بی‌نام" } + (if (m.key == me) " (شما)" else "") + (if (m.key == c.leaderKeyId) " • مدیر" else ""), color = Ash.Cream)
                            Text("شناسهٔ گوشی " + MeshIdentity.fingerprintOf(m.key).take(4), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (c.isLeader && m.key != me) {
                            if (confirmRemove == m.key) TextButtonSmall("حذف قطعی") { confirmRemove = null; scope.launch { app.caravan.removeMember(groupId, m.key) } }
                            else TextButtonSmall("حذف") { confirmRemove = m.key }
                        }
                    }
                }
                item(key = "shareloc") {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    var sent by remember { mutableStateOf<String?>(null) }
                    GoldButton("ارسال موقعیت من به اعضای کاروان", {
                        scope.launch {
                            val l = ir.ashganharam.app.core.LocationHelper.current(ctx, 12000)
                            sent = if (l == null) "موقعیت GPS پیدا نشد (اجازهٔ موقعیت را بدهید و در فضای باز امتحان کنید)."
                            else if (app.caravan.shareLocation(groupId, l.latitude, l.longitude)) "موقعیت شما رمزنگاری‌شده برای اعضا فرستاده شد؛ در نقشه ← «اعضای کاروان» دیده می‌شود."
                            else "کلید کاروان هنوز نرسیده است."
                        }
                    }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                    sent?.let { InfoBanner(it) }
                }
                item(key = "sec") {
                    InfoBanner("امنیت: پیام‌ها با AES-256-GCM و کلیدی که فقط اعضا دارند رمز می‌شوند؛ کلید هنگام عضویت با X25519 فقط برای گوشی عضو فرستاده می‌شود. " +
                        "گوشی‌های واسطه فقط متن رمزشده، شناسهٔ گروه و زمان را می‌بینند. نام‌ها را خود افراد وارد کرده‌اند.")
                }
                if (!c.isLeader) item(key = "leave") {
                    GoldButton("خروج از کاروان (روی این گوشی)", { scope.launch { app.caravan.leave(groupId); onBack() } }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                }
            }
            return@ScreenScaffold
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "head") {
                MeshControlCard(app)
                Spacer(Modifier.height(8.dp))
                if (c.status == "removed") InfoBanner("مدیر شما را از این کاروان حذف کرده است؛ پیام‌های جدید را نمی‌توانید بخوانید.", Ash.Red)
                else InfoBanner("رمزنگاری سرتاسری. پیام یک بار فرستاده می‌شود، در صف می‌ماند و هر وقت مسیری از طریق گوشی‌های دیگر پیدا شود به اعضا می‌رسد (تا ۲۴ ساعت).")
            }
            if (items.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_speech_balloon, "هنوز پیامی نیست", "اولین پیام کاروان را بنویسید.")
            }
            items(items, key = { it.messageId }) { m ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.isMine) Alignment.Start else Alignment.End) {
                    Column(
                        Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (m.isMine) Ash.Elevated else Ash.Surface)
                            .border(1.dp, if (m.isMine) Ash.Gold.copy(alpha = 0.5f) else Ash.Border, RoundedCornerShape(20.dp)).padding(12.dp)
                    ) {
                        Text(if (m.isMine) "من" else m.senderName.ifBlank { "عضو " + MeshIdentity.fingerprintOf(m.senderKey).take(4) }, color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
                        Text(m.text, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
                        val status = if (!m.isMine) "" else " • " + when (m.stage) {
                            DeliveryStage.QUEUED -> "در صف"
                            DeliveryStage.SENT_TO_NETWORK -> "ارسال شد به شبکه"
                            DeliveryStage.DELIVERED -> "رسید به " + Geo.faDigits("${m.deliveredTo}") + " عضو"
                        }
                        Text(timeFa(m.createdAtMs) + status, color = if (m.stage == DeliveryStage.DELIVERED && m.isMine) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (c.status == "active") Row(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Ash.Surface)
                .border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                if (text.isEmpty()) Text("پیام رمزنگاری‌شده برای کاروان...", color = Ash.Muted)
                BasicTextField(text, { if (it.length <= 800) text = it }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(if (text.isNotBlank()) Ash.Gold else Ash.Elevated)
                    .pressable({
                        val t = text.trim()
                        if (t.isNotEmpty()) { text = ""; scope.launch { app.caravan.sendText(groupId, t) } }
                    }, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("➤", color = if (text.isNotBlank()) Ash.Bg else Ash.Muted) }
        }
    }
}
