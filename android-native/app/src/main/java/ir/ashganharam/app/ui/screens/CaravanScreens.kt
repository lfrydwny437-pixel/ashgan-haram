package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.ui.components.IconText
import ir.ashganharam.app.ui.components.EmojiAwareText
import ir.ashganharam.app.core.i18n.tr

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.animation.animateContentSize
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
import ir.ashganharam.app.ui.components.ChatComposer
import ir.ashganharam.app.ui.components.MediaContent
import ir.ashganharam.app.ui.components.mediaRefOf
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

internal fun qrBitmap(text: String, size: Int = 512): Bitmap {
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
    ScreenScaffold(tr("کاروان‌ها", "القوافل", "Caravans"), onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "intro") {
                InfoBanner(tr("کاروان یک گروه خصوصی است: پیام‌ها روی گوشی شما رمزنگاری می‌شوند (رمزنگاری سرتاسری) و گوشی‌های دیگر فقط متن رمزشده را دست‌به‌دست می‌کنند. ", "القافلة مجموعة خاصة: تُشفَّر الرسائل على هاتفك (تشفير طرفي) والهواتف الأخرى تنقل النص المشفّر فقط. ", "A caravan is a private group: messages are encrypted on your phone (end-to-end) and other phones only pass the ciphertext along. ") +
                    tr("مدیر کاروان کد ورود را به همراهان می‌دهد؛ هر عضو با وارد کردن کد درخواست می‌دهد و هر وقت مسیری تا گوشی مدیر پیدا شود، خودکار عضو می‌شود.", "يعطي قائد القافلة رمز الدخول للمرافقين؛ يطلب كل عضو الانضمام بإدخال الرمز وينضم تلقائيًا متى وُجد طريق إلى هاتف القائد.", "The caravan leader gives the join code to companions; each member requests with the code and joins automatically once a path to the leader's phone is found."))
            }
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("ساخت کاروان", "إنشاء قافلة", "Create a caravan"), { mode = "create"; msg = null }, Modifier.weight(1f))
                    GoldButton(tr("پیوستن با کد", "الانضمام برمز", "Join with a code"), { mode = "join"; msg = null }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.Cream)
                }
                Spacer(Modifier.height(8.dp))
                GoldButton(tr("پیوستن گروهی کنار مدیر (کد ۴ رقمی)", "الانضمام الجماعي قرب القائد (رمز من ٤ أرقام)", "Batch join next to the leader (4-digit PIN)"), { mode = "batch"; msg = null }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
            }
            if (mode == "create") item(key = "create") {
                AshCard(Modifier.fillMaxWidth()) {
                    Text(tr("کاروان جدید (شما مدیر هستید)", "قافلة جديدة (أنت القائد)", "New caravan (you are the leader)"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    AshField(name, { name = it.take(60) }, tr("نام کاروان (مثلاً: کاروان شهدای اصفهان)", "اسم القافلة (مثلًا: قافلة شهداء أصفهان)", "Caravan name (e.g. Isfahan Martyrs Caravan)"), singleLine = true)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(photo, name.ifBlank { tr("ک", "ق", "C") }, 48.dp)
                        Spacer(Modifier.width(10.dp))
                        GoldButton(tr("عکس (اختیاری)", "صورة (اختياري)", "Photo (optional)"), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                    Spacer(Modifier.height(8.dp))
                    GoldButton(tr("ساختن", "إنشاء", "Create"), {
                        if (name.trim().length < 2) { msg = tr("نام کاروان را بنویسید.", "اكتب اسم القافلة.", "Write the caravan name."); return@GoldButton }
                        scope.launch { val c = app.caravan.create(name, photo); mode = ""; name = ""; photo = null; nav.go(Route.CaravanChat(c.groupId)) }
                    }, Modifier.fillMaxWidth())
                }
            }
            if (mode == "join") item(key = "join") {
                AshCard(Modifier.fillMaxWidth()) {
                    Text(tr("پیوستن به کاروان", "الانضمام إلى قافلة", "Join a caravan"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    AshField(code, { code = it.uppercase().take(14) }, tr("کد ۱۰ حرفی کاروان (مثلاً: K7Q4M-9ZDHT)", "رمز القافلة من ١٠ خانات (مثلًا: K7Q4M-9ZDHT)", "10-character caravan code (e.g. K7Q4M-9ZDHT)"), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    GoldButton(tr("ارسال درخواست عضویت", "إرسال طلب الانضمام", "Send join request"), {
                        scope.launch {
                            if (app.caravan.requestJoin(code)) { msg = tr("درخواست در صف شبکهٔ آفلاین قرار گرفت. وقتی مسیری تا گوشی مدیر کاروان پیدا شود، کلید گروه خودکار می‌رسد.", "وُضع الطلب في طابور الشبكة دون إنترنت. عندما يُعثر على طريق إلى هاتف القائد، يصل مفتاح المجموعة تلقائيًا.", "The request is queued in the offline network. When a path to the leader's phone is found, the group key arrives automatically."); mode = ""; code = "" }
                            else msg = tr("کد باید ۱۰ حرف/رقم باشد.", "يجب أن يكون الرمز ١٠ أحرف/أرقام.", "The code must be 10 letters/digits.")
                        }
                    }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    GoldButton(tr("اسکن QR با دوربین (بدون اینترنت)", "مسح QR بالكاميرا (دون إنترنت)", "Scan QR with the camera (offline)"), { nav.go(Route.QrScan) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                }
            }
            if (mode == "batch") item(key = "batch") {
                var pin by remember { mutableStateOf("") }
                AshCard(Modifier.fillMaxWidth()) {
                    Text(tr("پیوستن گروهی", "الانضمام الجماعي", "Batch join"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Text(tr("کنار گوشی مدیر بایستید و شبکهٔ آفلاین را روشن نگه دارید. کد ۴ رقمی روی صفحهٔ مدیر را وارد کنید؛ تا ۳ دقیقه معتبر است و خود کد روی هوا فرستاده نمی‌شود.", "قف قرب هاتف القائد وأبقِ الشبكة دون إنترنت مفعّلة. أدخل الرمز ذا الأرقام الأربعة الظاهر على شاشة القائد؛ صالح ٣ دقائق ولا يُرسل الرمز نفسه.", "Stand next to the leader's phone with the offline network on. Enter the 4-digit PIN on the leader's screen; it is valid 3 minutes and the PIN itself never goes on the air."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(6.dp))
                    AshField(pin, { pin = it.map { ch -> if (ch in '۰'..'۹') '0' + (ch - '۰') else ch }.filter(Char::isDigit).joinToString("").take(4) }, tr("کد ۴ رقمی", "رمز من ٤ أرقام", "4-digit PIN"), singleLine = true,
                        keyboard = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    Spacer(Modifier.height(8.dp))
                    GoldButton(tr("درخواست پیوستن", "طلب الانضمام", "Request to join"), {
                        scope.launch {
                            if (app.caravan.requestBatchJoin(pin)) {
                                if (app.mesh.hasPermissions() && !app.mesh.state.value.running) app.mesh.start()
                                msg = tr("درخواست به گوشی‌های نزدیک فرستاده شد؛ با تأیید گوشی مدیر، کاروان در فهرست شما ظاهر می‌شود.", "أُرسل الطلب إلى الهواتف القريبة؛ تظهر القافلة في قائمتك بعد قبول هاتف القائد.", "Request sent to nearby phones; the caravan appears in your list once the leader's phone admits you."); mode = ""
                            } else msg = tr("کد باید ۴ رقم باشد.", "يجب أن يكون الرمز ٤ أرقام.", "The PIN must be 4 digits.")
                        }
                    }, Modifier.fillMaxWidth(), enabled = pin.length == 4)
                }
            }
            msg?.let { m -> item(key = "msg") { InfoBanner(m) } }
            if (list.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_busts_in_silhouette, tr("هنوز عضو کاروانی نیستید", "لست عضوًا في أي قافلة بعد", "You are not in a caravan yet"), tr("یک کاروان بسازید یا با کدی که مدیر کاروان می‌دهد عضو شوید.", "أنشئ قافلة أو انضم برمز من قائد القافلة.", "Create a caravan or join with the code the leader gives you."))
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
                            "pending" -> tr("در انتظار رسیدن کلید از مدیر (از طریق شبکهٔ آفلاین)", "بانتظار وصول المفتاح من القائد (عبر الشبكة دون إنترنت)", "Waiting for the key from the leader (over the offline network)")
                            "removed" -> tr("مدیر شما را از این کاروان حذف کرده است", "أزالك القائد من هذه القافلة", "The leader removed you from this caravan")
                            else -> (if (c.isLeader) tr("مدیر • ", "القائد • ", "Leader • ") else "") + Geo.faDigits("${app.caravan.members(c).count { !it.removed }}") + tr(" عضو", " عضو", " members")
                        }, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (c.status == "pending") TextButtonSmall(tr("لغو", "إلغاء", "Cancel")) { scope.launch { app.caravan.leave(c.groupId) } }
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
    var locs by remember { mutableStateOf<List<ir.ashganharam.app.mesh.CaravanService.MemberLocation>>(emptyList()) }
    LaunchedEffect(groupId, rows.size) { locs = app.caravan.memberLocations().filter { it.groupId == groupId } }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var confirmStolen by remember { mutableStateOf<String?>(null) }
    var stolenSent by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(items.size) { if (items.isNotEmpty()) listState.animateScrollToItem(items.size) }
    ScreenScaffold(c?.name ?: tr("کاروان", "القافلة", "Caravan"), onBack, Modifier.sharedContainer("caravan-$groupId"), actions = {
        if (c?.status == "active") TextButtonSmall(tr("ابزار", "أدوات", "Tools")) { nav.go(Route.CaravanTools(groupId)) }
        TextButtonSmall(if (showInfo) tr("پیام‌ها", "الرسائل", "Messages") else tr("اعضا و کد", "الأعضاء والرمز", "Members & code")) { showInfo = !showInfo }
    }) {
        if (c == null) { EmptyState(R.drawable.ic3d_busts_in_silhouette, tr("این کاروان پیدا نشد", "لم يُعثر على هذه القافلة", "Caravan not found"), ""); return@ScreenScaffold }
        if (showInfo) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c.isLeader) item(key = "code") {
                    val code = remember(c.joinCodeSealed) { app.caravan.joinCode(c) }
                    AshCard(Modifier.fillMaxWidth()) {
                        Text(tr("کد ورود به کاروان", "رمز دخول القافلة", "Caravan join code"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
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
                        Text(tr("این کد را فقط به همراهان کاروان بدهید. هر کس کد را داشته باشد می‌تواند عضو شود؛ با حذف هر عضو، کد و کلید گروه عوض می‌شوند.", "أعطِ هذا الرمز لمرافقي القافلة فقط. من يملك الرمز يستطيع الانضمام؛ وعند إزالة أي عضو يتغيّر الرمز ومفتاح المجموعة.", "Give this code only to your caravan companions. Anyone with the code can join; removing a member changes the code and the group key."),
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (c.isLeader && c.status == "active") item(key = "batch") {
                    val session by app.caravan.batch.collectAsState()
                    var now by remember { mutableStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(session) { while (session != null) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
                    val s = session?.takeIf { it.gid == groupId }
                    val open = ir.ashganharam.app.core.caravan.BatchJoin.open(s, now)
                    AshCard(Modifier.fillMaxWidth().animateContentSize(), borderColor = if (open) Ash.Gold else Ash.Border) {
                        Text(tr("پیوستن گروهی (بدون اسکن تک‌تک)", "الانضمام الجماعي (دون مسح فردي)", "Batch join (no one-by-one scanning)"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                        if (open && s != null) {
                            Text(Geo.faDigits(s.pin), color = Ash.Cream, fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            val left = ((s.untilMs - now) / 1000).coerceAtLeast(0)
                            Text(tr("باقی‌مانده: ", "المتبقي: ", "Left: ") + Geo.faDigits("%d:%02d".format(left / 60, left % 60)) + tr(" • پیوسته: ", " • انضم: ", " • joined: ") + Geo.faDigits("${s.joined}"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            val joined = remember(s.joined, c) { app.caravan.batchJoined(c, s) }
                            joined.forEach { m -> Text("✓ " + m.name.ifBlank { MeshIdentity.fingerprintOf(m.key).take(4) }, color = Ash.Green) }
                            GoldButton(tr("پایان", "إنهاء", "Stop"), { app.caravan.stopBatch() }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.Cream)
                        } else {
                            Text(tr("یک کد ۴ رقمی ۳ دقیقه‌ای نشان داده می‌شود؛ اعضای کنار شما در «کاروان‌ها ← پیوستن گروهی» آن را وارد می‌کنند. هر کسی که این کد را ببیند و نزدیک باشد می‌تواند بپیوندد؛ فهرست تازه‌واردها را نگاه کنید و در صورت لزوم حذف کنید.", "يظهر رمز من ٤ أرقام لمدة ٣ دقائق؛ يدخله الأعضاء القريبون في «القوافل ← الانضمام الجماعي». من يرى الرمز ويكون قريبًا يمكنه الانضمام؛ راجع قائمة المنضمين وأزل عند الحاجة.", "A 4-digit PIN is shown for 3 minutes; members next to you enter it under «Caravans → Batch join». Anyone nearby who sees it can join, so check the newcomers and remove if needed."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            if (s != null && s.failures >= ir.ashganharam.app.core.caravan.BatchJoin.MAX_FAILURES) Text(tr("به‌خاطر چند تلاش نادرست بسته شد.", "أُغلق بسبب محاولات خاطئة.", "Closed after several wrong attempts."), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
                            GoldButton(tr("شروع پیوستن گروهی", "بدء الانضمام الجماعي", "Start batch join"), {
                                app.caravan.startBatch(groupId); if (app.mesh.hasPermissions() && !app.mesh.state.value.running) scope.launch { app.mesh.start() }
                            }, Modifier.fillMaxWidth().padding(top = 6.dp))
                        }
                    }
                }
                item(key = "autoloc") {
                    val auto by app.caravan.autoShare.collectAsState()
                    val lastAuto by app.caravan.lastAuto.collectAsState()
                    val on = groupId in auto
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
                        if (r.values.any { it }) app.caravan.setAutoShare(groupId, true)
                    }
                    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
                        ir.ashganharam.app.ui.screens.SettingsSwitch(tr("اشتراک خودکار موقعیت من", "مشاركة موقعي تلقائيًا", "Share my position automatically"),
                            tr("رمزنگاری‌شده، فقط برای اعضای همین کاروان. فاصلهٔ ارسال بر اساس گوشی و باتری: ۳ تا ۳۰ دقیقه.", "مشفّر، لأعضاء هذه القافلة فقط. الفاصل حسب الهاتف والبطارية: من ٣ إلى ٣٠ دقيقة.", "Encrypted, only for this caravan's members. Interval by phone and battery: 3 to 30 minutes."),
                            on, R.drawable.ic3d_round_pushpin) { v ->
                            if (v && !ir.ashganharam.app.core.LocationHelper.hasPermission(ctx)) permLauncher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                            else app.caravan.setAutoShare(groupId, v)
                        }
                        if (on) Text((lastAuto[groupId]?.let { tr("آخرین ارسال خودکار: ", "آخر إرسال تلقائي: ", "Last automatic share: ") + agoLabel(it) } ?: tr("ارسال اول تا یک دقیقهٔ دیگر...", "أول إرسال خلال دقيقة...", "First share within a minute...")) +
                            tr(" • با بستن برنامه فقط اگر «کار در پس‌زمینه» روشن باشد ادامه دارد.", " • يستمر بعد إغلاق التطبيق فقط إن كان «العمل في الخلفية» مفعّلًا.", " • Continues with the app closed only if «Run in the background» is on."),
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp))
                        if (c.isLeader) {
                            var asked by remember { mutableStateOf(false) }
                            Spacer(Modifier.height(8.dp))
                            GoldButton(if (asked) tr("درخواست فرستاده شد ✓", "أُرسل الطلب ✓", "Request sent ✓") else tr("درخواست موقعیت از همهٔ اعضا", "طلب الموقع من جميع الأعضاء", "Ask every member for their position"), {
                                scope.launch { asked = app.caravan.requestLocations(groupId) }
                            }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                            Text(tr("اعضایی که اشتراک خودکار را روشن کرده‌اند فوراً جواب می‌دهند؛ بقیه یک اعلان می‌بینند و خودشان تصمیم می‌گیرند.", "يجيب فورًا الأعضاء المفعّلون للمشاركة التلقائية؛ ويرى الباقون إشعارًا ويقررون بأنفسهم.", "Members with automatic sharing on answer at once; the others get a notification and decide themselves."),
                                color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                item(key = "mtitle") { Text(tr("اعضا", "الأعضاء", "Members"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium) }
                item(key = "stolen") {
                    val ver by app.caravan.extrasVersion.collectAsState()
                    val reports = remember(ver, groupId) { if (c.isLeader) app.caravan.stolenReports(groupId) else emptyList() }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (stolenSent) InfoBanner(tr("گزارش برای مدیر کاروان فرستاده شد. مدیر با یک لمس آن گوشی را بیرون می‌کند و کلید تازه می‌شود.", "أُرسل البلاغ للقائد. يُخرج الهاتف بلمسة ويتجدد المفتاح.", "Report sent to the leader. They remove that phone with one tap and the key is renewed."), Ash.Green, icon = R.drawable.ic3d_check_mark_button)
                        reports.groupBy { it.memberKey }.forEach { (k, rs) ->
                            val nm = members.firstOrNull { it.key == k }?.name?.ifBlank { null } ?: MeshIdentity.fingerprintOf(k).take(4)
                            AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Red) {
                                IconText(R.drawable.ic3d_mobile_phone_off, tr("گزارش دزدیده شدن گوشی «", "بلاغ سرقة هاتف «", "Stolen-phone report: «") + nm + "»", color = Ash.Red, fontWeight = FontWeight.Bold, iconSize = 24.dp)
                                Text(tr("گزارش‌دهنده: ", "المُبلِّغ: ", "Reported by: ") + rs.joinToString("، ") { it.by } + " • " + agoLabel(rs.maxOf { it.atMs }), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                                    GoldButton(tr("بیرون کن و کلید تازه", "أخرِجه وجدّد المفتاح", "Remove & renew key"), { scope.launch { app.caravan.markStolen(groupId, k) } }, Modifier.weight(1f), color = Ash.Red, textColor = androidx.compose.ui.graphics.Color.White)
                                    GoldButton(tr("نادیده بگیر", "تجاهل", "Dismiss"), { app.caravan.clearStolenReports(groupId, k) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                                }
                            }
                        }
                    }
                }
                items(members.filter { !it.removed }, key = { it.key }) { m ->
                    val stNow = remember(rows) { app.caravan.statuses(rows, System.currentTimeMillis()) }
                    val roleNow = remember(m.key) { app.caravan.roles(groupId)[m.key] }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(null, m.name.ifBlank { tr("ع", "ع", "M") }, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name.ifBlank { tr("بی‌نام", "بلا اسم", "No name") } + (if (m.key == me) tr(" (شما)", " (أنت)", " (you)") else "") + (if (m.key == c.leaderKeyId) tr(" • مدیر", " • القائد", " • leader") else ""), color = Ash.Cream)
                            Text(tr("شناسهٔ گوشی ", "معرّف الهاتف ", "Phone ID ") + MeshIdentity.fingerprintOf(m.key).take(4) + (roleNow?.let { " • " + roleLabel(it) } ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            stNow[m.key]?.let { st -> IconText(memberStatusIcon(st.code), memberStatusLabel(st.code) + " • " + agoLabel(st.atMs), color = if (st.code == "help") Ash.Red else Ash.GoldLight, style = MaterialTheme.typography.labelSmall, iconSize = 16.dp) }
                            val seen = locs.firstOrNull { it.key == m.key }
                            if (seen != null && m.key != me) IconText(R.drawable.ic3d_round_pushpin, tr("آخرین موقعیت: ", "آخر موقع: ", "Last position: ") + agoLabel(seen.atMs), color = Ash.Gold, style = MaterialTheme.typography.labelSmall, iconSize = 16.dp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable({ nav.go(Route.MapR(lat = seen.lat, lon = seen.lon, routeTo = true, label = seen.name)) }, RoundedCornerShape(8.dp)))
                        }
                        if (m.key != me && m.key !in app.settings.blocked.value) { PrivateMessageButton(nav, m.key); Spacer(Modifier.width(6.dp)) }
                        if (c.isLeader && m.key != me) {
                            if (confirmRemove == m.key) TextButtonSmall(tr("حذف قطعی", "إزالة نهائية", "Remove for good")) { confirmRemove = null; scope.launch { app.caravan.removeMember(groupId, m.key) } }
                            else if (confirmStolen == m.key) TextButtonSmall(tr("بله، دزدیده شد", "نعم، سُرق", "Yes, stolen")) { confirmStolen = null; scope.launch { app.caravan.markStolen(groupId, m.key) } }
                            else Column(horizontalAlignment = Alignment.End) {
                                TextButtonSmall(tr("حذف", "إزالة", "Remove")) { confirmRemove = m.key }
                                TextButtonSmall(tr("دزدیده شد", "سُرق", "Stolen")) { confirmStolen = m.key }
                            }
                        } else if (!c.isLeader && m.key != me) {
                            if (confirmStolen == m.key) TextButtonSmall(tr("گزارش به مدیر", "أبلغ القائد", "Report to leader")) { confirmStolen = null; scope.launch { stolenSent = app.caravan.reportStolen(groupId, m.key) } }
                            else TextButtonSmall(tr("دزدیده شد؟", "سُرق؟", "Stolen?")) { confirmStolen = m.key }
                        }
                    }
                }
                item(key = "shareloc") {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    var sent by remember { mutableStateOf<String?>(null) }
                    GoldButton(tr("ارسال موقعیت من به اعضای کاروان", "أرسل موقعي إلى أعضاء القافلة", "Share my location with the caravan"), {
                        scope.launch {
                            val l = ir.ashganharam.app.core.LocationHelper.current(ctx, 12000)
                            sent = if (l == null) tr("موقعیت GPS پیدا نشد (اجازهٔ موقعیت را بدهید و در فضای باز امتحان کنید).", "لم يُحدَّد موقع GPS (اسمح بالموقع وجرّب في مكان مفتوح).", "No GPS fix (allow location and try outdoors).")
                            else if (app.caravan.shareLocation(groupId, l.latitude, l.longitude)) tr("موقعیت شما رمزنگاری‌شده برای اعضا فرستاده شد؛ در نقشه ← «اعضای کاروان» دیده می‌شود.", "أُرسل موقعك مشفّرًا إلى الأعضاء؛ يظهر في الخريطة ← «أفراد القافلة».", "Your position was sent encrypted to the members; it shows on the map under «Caravan members».")
                            else tr("کلید کاروان هنوز نرسیده است.", "لم يصل مفتاح القافلة بعد.", "The caravan key has not arrived yet.")
                        }
                    }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                    sent?.let { InfoBanner(it) }
                }
                item(key = "meet") {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    var label by remember { mutableStateOf("") }
                    var res by remember { mutableStateOf<String?>(null) }
                    AshCard(Modifier.fillMaxWidth()) {
                        IconText(R.drawable.ic3d_round_pushpin, tr("محل قرار کاروان", "مكان لقاء القافلة", "Caravan meeting point"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall, iconSize = 22.dp)
                        Text(tr("جای فعلی شما (GPS) به‌عنوان محل قرار برای همهٔ اعضا فرستاده می‌شود (رمزنگاری‌شده). اعضا مسیر پیاده تا آن را می‌بینند. اگر گم شدید، همین‌جا بیایید.", "يُرسَل موقعك الحالي (GPS) كمكان لقاء لجميع الأعضاء (مشفّرًا). يرى الأعضاء مسار المشي إليه. إن تاه أحد، فليأتِ إلى هنا.", "Your current position (GPS) is sent to all members as the meeting point (encrypted). Members get a walking route to it. If anyone gets lost, come here."),
                            color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(6.dp))
                        AshField(label, { label = it.take(80) }, tr("نشانه (مثلاً: عمود ۱۲۰۰، کنار موکب ...)", "علامة (مثلًا: عمود ١٢٠٠، قرب موكب ...)", "Landmark (e.g. pole 1200, next to mawkib ...)"), singleLine = true)
                        Spacer(Modifier.height(6.dp))
                        GoldButton(tr("محل قرار را همین‌جا بگذار", "اجعل مكان اللقاء هنا", "Set the meeting point here"), {
                            scope.launch {
                                val l = ir.ashganharam.app.core.LocationHelper.current(ctx, 15000)
                                res = if (l == null) tr("موقعیت GPS پیدا نشد (اجازهٔ موقعیت را بدهید و در فضای باز امتحان کنید).", "لم يُحدَّد موقع GPS (اسمح بالموقع وجرّب في مكان مفتوح).", "No GPS fix (allow location and try outdoors).")
                                else if (app.caravan.setMeetingPoint(groupId, l.latitude, l.longitude, label)) tr("محل قرار برای اعضا فرستاده شد.", "أُرسل مكان اللقاء إلى الأعضاء.", "Meeting point sent to the members.")
                                else tr("کلید کاروان هنوز نرسیده است.", "لم يصل مفتاح القافلة بعد.", "The caravan key has not arrived yet.")
                            }
                        }, Modifier.fillMaxWidth())
                        res?.let { Spacer(Modifier.height(6.dp)); InfoBanner(it) }
                    }
                }
                item(key = "sec") {
                    InfoBanner(tr("امنیت: پیام‌ها با AES-256-GCM و کلیدی که فقط اعضا دارند رمز می‌شوند؛ کلید هنگام عضویت با X25519 فقط برای گوشی عضو فرستاده می‌شود. ", "الأمان: تُشفَّر الرسائل بـ AES-256-GCM بمفتاح لا يملكه إلا الأعضاء؛ ويُرسَل المفتاح عند الانضمام بـ X25519 لهاتف العضو فقط. ", "Security: messages are encrypted with AES-256-GCM using a key only members hold; the key is sent to each member's phone with X25519 when they join. ") +
                        tr("گوشی‌های واسطه فقط متن رمزشده، شناسهٔ گروه و زمان را می‌بینند. نام‌ها را خود افراد وارد کرده‌اند.", "الهواتف الوسيطة ترى النص المشفّر ومعرّف المجموعة والوقت فقط. الأسماء أدخلها أصحابها.", "Relaying phones only see ciphertext, the group ID and the time. Names are self-declared."))
                }
                if (!c.isLeader) item(key = "leave") {
                    GoldButton(tr("خروج از کاروان (روی این گوشی)", "الخروج من القافلة (على هذا الهاتف)", "Leave the caravan (on this phone)"), { scope.launch { app.caravan.leave(groupId); onBack() } }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                }
            }
            return@ScreenScaffold
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "head") {
                MeshControlCard(app)
                Spacer(Modifier.height(8.dp))
                if (c.status == "removed") InfoBanner(tr("مدیر شما را از این کاروان حذف کرده است؛ پیام‌های جدید را نمی‌توانید بخوانید.", "أزالك القائد من هذه القافلة؛ لا يمكنك قراءة الرسائل الجديدة.", "The leader removed you from this caravan; you cannot read new messages."), Ash.Red)
                else {
                    val reqAt = remember(rows, c) { if (c.isLeader) null else app.caravan.pendingRequest(c, rows, System.currentTimeMillis()) }
                    val auto by app.caravan.autoShare.collectAsState()
                    androidx.compose.animation.AnimatedVisibility(reqAt != null && groupId !in auto) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        var sent by remember { mutableStateOf<String?>(null) }
                        AshCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), borderColor = Ash.Gold) {
                            IconText(R.drawable.ic3d_round_pushpin, tr("مدیر کاروان موقعیت شما را خواسته است", "طلب قائد القافلة موقعك", "The caravan leader asked for your position"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall, iconSize = 22.dp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GoldButton(tr("یک بار بفرست", "أرسل مرة", "Send once"), {
                                    scope.launch {
                                        val l = ir.ashganharam.app.core.LocationHelper.current(ctx, 12000)
                                        sent = if (l != null && app.caravan.shareLocation(groupId, l.latitude, l.longitude)) tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓") else tr("موقعیت GPS پیدا نشد.", "لم يُحدَّد موقع GPS.", "No GPS fix.")
                                    }
                                }, Modifier.weight(1f))
                                GoldButton(tr("خودکار بفرست", "أرسل تلقائيًا", "Share automatically"), { app.caravan.setAutoShare(groupId, true) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                            }
                            sent?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    val mp = remember(rows) { app.caravan.meetingPoint(rows) }
                    if (mp != null) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val here = remember(mp) { ir.ashganharam.app.core.LocationHelper.lastKnown(ctx) }
                        AshCard(Modifier.fillMaxWidth()) {
                            IconText(R.drawable.ic3d_round_pushpin, tr("محل قرار کاروان", "مكان لقاء القافلة", "Caravan meeting point"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall, iconSize = 22.dp)
                            Text(mp.label.ifBlank { tr("بدون توضیح", "دون وصف", "No description") }, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
                            val dist = here?.let { ir.ashganharam.app.core.Geo.distanceM(it.latitude, it.longitude, mp.lat, mp.lon) }
                            Text(tr("تعیین‌شده توسط ", "حدّده ", "Set by ") + mp.setBy + " • " + timeFa(mp.atMs) +
                                (dist?.let { " • " + ir.ashganharam.app.core.Geo.faDigits(if (it < 1000) "${it.toInt()}" else String.format(java.util.Locale.US, "%.1f", it / 1000)) + (if (it < 1000) tr(" متر", " م", " m") else tr(" کیلومتر", " كم", " km")) } ?: ""),
                                color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            GoldButton(tr("پیکان روی دوربین تا محل قرار", "سهم على الكاميرا إلى مكان اللقاء", "Camera arrow to the meeting point"), { nav.go(ir.ashganharam.app.ui.Route.ArrowR(mp.lat, mp.lon, mp.label.ifBlank { tr("محل قرار کاروان", "مكان لقاء القافلة", "Caravan meeting point") })) },
                                Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_camera)
                            Spacer(Modifier.height(6.dp))
                            GoldButton(tr("مسیر پیاده تا محل قرار", "مسار المشي إلى مكان اللقاء", "Walking route to the meeting point"),
                                { nav.go(ir.ashganharam.app.ui.Route.MapR(lat = mp.lat, lon = mp.lon, routeTo = true, label = mp.label.ifBlank { tr("محل قرار", "مكان اللقاء", "Meeting point") })) }, Modifier.fillMaxWidth())
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    InfoBanner(tr("رمزنگاری سرتاسری. پیام یک بار فرستاده می‌شود، در صف می‌ماند و هر وقت مسیری از طریق گوشی‌های دیگر پیدا شود به اعضا می‌رسد (تا ۲۴ ساعت).", "تشفير طرفي. تُرسَل الرسالة مرة واحدة وتبقى في الطابور وتصل للأعضاء متى وُجد طريق عبر الهواتف الأخرى (حتى ٢٤ ساعة).", "End-to-end encrypted. A message is sent once, waits in the queue and reaches members whenever a path through other phones appears (up to 24 h)."))
                }
            }
            if (items.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_speech_balloon, tr("هنوز پیامی نیست", "لا رسائل بعد", "No messages yet"), tr("اولین پیام کاروان را بنویسید.", "اكتب أول رسالة في القافلة.", "Write the caravan's first message."))
            }
            items(items, key = { it.messageId }) { m ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.isMine) Alignment.Start else Alignment.End) {
                    Column(
                        Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (m.isMine) Ash.Elevated else Ash.Surface)
                            .border(1.dp, if (m.isMine) Ash.Gold.copy(alpha = 0.5f) else Ash.Border, RoundedCornerShape(20.dp)).padding(12.dp)
                    ) {
                        Text(if (m.isMine) tr("من", "أنا", "Me") else m.senderName.ifBlank { tr("عضو ", "عضو ", "Member ") + MeshIdentity.fingerprintOf(m.senderKey).take(4) }, color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
                        val ref = remember(m.media) { mediaRefOf(m.media) }
                        if (ref != null) {
                            Spacer(Modifier.height(4.dp))
                            val handedFlow = remember(ref.meta.id) { app.mesh.dao.minHandedOf(ref.meta.id) }
                            val handed by handedFlow.collectAsState(initial = null)
                            app.mesh.media?.let { MediaContent(ref, it, m.isMine, if (m.isMine) handed ?: 0 else null) }
                        }
                        if (m.text.isNotBlank()) EmojiAwareText(m.text, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
                        val status = if (!m.isMine) "" else " • " + when (m.stage) {
                            DeliveryStage.QUEUED -> tr("در صف", "في الطابور", "Queued")
                            DeliveryStage.SENT_TO_NETWORK -> tr("ارسال شد به شبکه", "أُرسلت إلى الشبكة", "Sent to the network")
                            DeliveryStage.DELIVERED -> tr("رسید به ", "وصلت إلى ", "Delivered to ") + Geo.faDigits("${m.deliveredTo}") + tr(" عضو", " عضو", " members")
                        }
                        Text(timeFa(m.createdAtMs) + status, color = if (m.stage == DeliveryStage.DELIVERED && m.isMine) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (c.status == "active") ChatComposer(
            tr("پیام رمزنگاری‌شده برای کاروان...", "رسالة مشفّرة للقافلة...", "Encrypted message to the caravan..."), 800,
            onSendText = { t -> scope.launch { app.caravan.sendText(groupId, t) } },
            onSendMedia = { pm, cap -> scope.launch { app.caravan.sendMedia(groupId, pm.meta, pm.data, cap) } },
        )
    }
}
