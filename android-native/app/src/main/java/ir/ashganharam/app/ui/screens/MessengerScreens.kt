package ir.ashganharam.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.abuse.Abuse
import ir.ashganharam.app.core.contacts.Messaging
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.appearIn
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.components.goldGlowPulse
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash

/** «last seen» in words. */
fun seenLabel(app: AshganApplication, key: String, now: Long): Pair<String, Boolean> {
    val direct = app.mesh.isDirect(key)
    val (s, n) = Messaging.seen(now, app.dm.entry(key)?.seenMs, direct)
    val f = Geo.faDigits("$n")
    return when (s) {
        Messaging.Seen.NEARBY_NOW -> tr("نزدیک شما و وصل", "قريب منك ومتصل", "nearby and linked") to true
        Messaging.Seen.JUST_NOW -> tr("لحظاتی پیش دیده شد", "شوهد قبل لحظات", "seen just now") to false
        Messaging.Seen.MINUTES -> tr("$f دقیقه پیش دیده شد", "شوهد قبل $f دقيقة", "seen $n min ago") to false
        Messaging.Seen.HOURS -> tr("$f ساعت پیش دیده شد", "شوهد قبل $f ساعة", "seen $n h ago") to false
        Messaging.Seen.DAYS -> tr("$f روز پیش دیده شد", "شوهد قبل $f يوم", "seen $n days ago") to false
        Messaging.Seen.NEVER -> tr("هنوز روی شبکه دیده نشده", "لم يُشاهَد على الشبكة بعد", "not seen on the network yet") to false
    }
}

fun contactName(app: AshganApplication, key: String): String =
    app.contacts.get(key)?.nick?.takeIf { it.isNotBlank() } ?: app.dm.entry(key)?.name?.takeIf { it.isNotBlank() } ?: (tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(key).take(4))

private fun myCard(app: AshganApplication) = Messaging.encodeCard(Messaging.Card(MeshIdentity.senderKeyId, runCatching { app.caravan.xPublicB64() }.getOrNull(), app.profile.name, app.contacts.myUsername.takeIf { it.isNotBlank() }, app.contacts.myBio))

// ================================================================ contacts

@Composable
fun ContactsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val contacts by app.contacts.contacts.collectAsState()
    val dir by app.dm.directory.collectAsState()
    val mesh by app.mesh.state.collectAsState()
    val blocked by app.settings.blocked.collectAsState()
    val prof by app.profile.profile.collectAsState()
    var query by remember { mutableStateOf("") }
    val now = remember(mesh.peers, dir) { System.currentTimeMillis() }
    val list = remember(contacts, dir, query, blocked) {
        contacts.values.filter { it.key !in blocked }.map { it to contactName(app, it.key) }
            .filter { (c, n) -> query.isBlank() || n.contains(query, true) || c.username.contains(query.removePrefix("@"), true) }
            .sortedByDescending { (c, _) -> dir[c.key]?.seenMs ?: c.addedMs }
    }
    val nearby = remember(mesh.peers, contacts, blocked) { mesh.peers.filter { it.connected && it.key != null && it.key !in blocked && !contacts.containsKey(it.key) } }
    ScreenScaffold(tr("پیام‌رسان آفلاین", "المراسلة دون إنترنت", "Offline messenger"), onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "me") {
                Row(Modifier.fillMaxWidth().appearIn().clip(RoundedCornerShape(22.dp)).background(Ash.Surface).border(1.dp, Ash.Gold.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                    .pressable({ nav.go(Route.MyContactCard) }, RoundedCornerShape(22.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(prof.thumbB64, prof.name.ifBlank { tr("من", "أنا", "Me") }, 52.dp, bitmap = prof.avatar)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(prof.name.ifBlank { tr("نام خود را در پروفایل بنویسید", "اكتب اسمك في الملف", "Set your name in the profile") }, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text(app.contacts.myUsername.takeIf { it.isNotBlank() }?.let { "@$it" } ?: tr("نام کاربری و QR من", "اسم المستخدم ورمزي", "My username & QR"), color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
                    }
                    Icon3D(R.drawable.ic3d_identification_card, 30.dp)
                }
            }
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("افزودن با QR", "إضافة بـQR", "Add by QR"), { nav.go(Route.QrScan) }, Modifier.weight(1f), icon = R.drawable.ic3d_camera)
                    GoldButton(tr("گفت‌وگوها", "المحادثات", "Chats"), { nav.go(Route.PrivateChats) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_speech_balloon)
                }
            }
            item(key = "search") { AshField(query, { query = it.take(30) }, tr("جست‌وجوی نام یا @نام‌کاربری", "ابحث بالاسم أو @المستخدم", "Search name or @username"), singleLine = true) }
            if (nearby.isNotEmpty()) {
                item(key = "nearT") { Text(tr("نزدیک شما — بزنید تا به مخاطبان اضافه شود", "قريبون منك — اضغط للإضافة", "Near you — tap to add"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall) }
                itemsIndexed(nearby, key = { _, p -> "n-" + p.endpointId }) { i, p ->
                    Row(Modifier.enterStagger(i).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ app.contacts.add(p.key!!); nav.go(Route.ContactProfile(p.key)) }, RoundedCornerShape(18.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.avatar, p.displayName.ifBlank { tr("زائر", "زائر", "P") }, 40.dp); Spacer(Modifier.width(10.dp))
                        Text(personLabel(app, p.key!!, p.displayName), color = Ash.Cream, modifier = Modifier.weight(1f))
                        Text("+", color = Ash.GoldLight, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            item(key = "listT") { Text(tr("مخاطبان", "جهات الاتصال", "Contacts") + " (" + Geo.faDigits("${list.size}") + ")", color = Ash.Cream, style = MaterialTheme.typography.titleSmall) }
            if (list.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_busts_in_silhouette, tr("هنوز مخاطبی ندارید", "لا جهات اتصال بعد", "No contacts yet"),
                    tr("QR همراهتان را اسکن کنید یا از فهرست «نزدیک شما» بزنید. پیام‌ها و تماس‌ها بدون اینترنت و رمزنگاری‌شده‌اند.", "امسح رمز رفيقك أو اختر من «قريبون منك». الرسائل والمكالمات دون إنترنت ومشفّرة.", "Scan your companion's QR or pick from «Near you». Messages and calls work without internet and are encrypted."))
            }
            itemsIndexed(list, key = { _, p -> p.first.key }) { i, (c, name) ->
                val (seen, direct) = seenLabel(app, c.key, now)
                Row(Modifier.enterStagger(i).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, if (direct) Ash.Green.copy(alpha = 0.5f) else Ash.Border, RoundedCornerShape(18.dp))
                    .pressable({ nav.go(Route.ContactProfile(c.key)) }, RoundedCornerShape(18.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box { Avatar(dir[c.key]?.avatar, name, 46.dp)
                        if (direct) Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(Ash.Green).border(2.dp, Ash.Surface, CircleShape)) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Ash.Cream, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text((if (c.username.isNotBlank()) "@${c.username} • " else "") + seen, color = if (direct) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    if (c.muted) Icon3D(R.drawable.ic3d_bell_with_slash, 20.dp)
                }
            }
        }
    }
}

// ================================================================ contact profile (messenger-style)

@Composable
fun ContactProfileScreen(app: AshganApplication, nav: Navigator, peer: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val contacts by app.contacts.contacts.collectAsState()
    val dir by app.dm.directory.collectAsState()
    val blocked by app.settings.blocked.collectAsState()
    val rows by remember(peer) { app.mesh.dao.dmRows(peer) }.collectAsState(initial = emptyList())
    val c = contacts[peer]
    val name = contactName(app, peer)
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(15_000); tick = System.currentTimeMillis() } }
    val (seen, direct) = remember(tick, dir) { seenLabel(app, peer, tick) }
    var tab by remember { mutableStateOf(Messaging.Tab.MEDIA) }
    var showQr by remember { mutableStateOf(false) }
    var nick by remember { mutableStateOf(c?.nick ?: "") }
    var callError by remember { mutableStateOf<String?>(null) }
    var pendingVideo by remember { mutableStateOf<Boolean?>(null) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        val v = pendingVideo ?: return@rememberLauncherForActivityResult
        if (r[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startCall(app, nav, peer, v) { callError = it }
        else callError = tr("برای تماس، اجازهٔ میکروفون لازم است.", "يلزم إذن الميكروفون للاتصال.", "Calls need the microphone permission.")
    }
    fun call(video: Boolean) {
        pendingVideo = video
        val need = buildList { add(Manifest.permission.RECORD_AUDIO); if (video) add(Manifest.permission.CAMERA) }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) startCall(app, nav, peer, video) { callError = it } else perm.launch(need.toTypedArray())
    }
    val items = remember(rows) {
        val r = app.dm.rows(rows).filter { it.kind == "msg" }
        val metas = r.associate { it.messageId to it.media?.let { m -> runCatching { ir.ashganharam.app.core.media.MediaMeta.parse(org.json.JSONObject(m).optJSONObject("m")) }.getOrNull() } }
        val texts = r.associate { it.messageId to (it.text ?: "") }
        Messaging.tabs(r.map { Triple(it.messageId, it.createdAtMs, it.isMine) }, { metas[it] }, { texts[it] ?: "" })
    }
    ScreenScaffold(tr("پروفایل", "الملف", "Profile"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // header: avatar with initials, name, last seen
            Box(Modifier.then(if (direct) Modifier.goldGlowPulse(Ash.Green, 14.dp) else Modifier.goldGlowPulse())) { Avatar(dir[peer]?.avatar, name, 104.dp, ring = if (direct) Ash.Green else Ash.Gold) }
            Text(name, color = Ash.Cream, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(seen, color = if (direct) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelLarge)
            // actions
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileAction(R.drawable.ic3d_speech_balloon, tr("پیام‌ها", "الرسائل", "Messages"), Modifier.weight(1f)) { nav.go(Route.PrivateChat(peer)) }
                ProfileAction(if (c?.muted == true) R.drawable.ic3d_bell else R.drawable.ic3d_bell_with_slash, if (c?.muted == true) tr("صدادار کردن", "إلغاء الكتم", "Unmute") else tr("بی‌صدا کردن", "كتم", "Mute"), Modifier.weight(1f)) {
                    app.contacts.setMuted(peer, c?.muted != true)
                }
                ProfileAction(R.drawable.ic3d_telephone_receiver, tr("تماس", "اتصال", "Call"), Modifier.weight(1f)) { call(false) }
                ProfileAction(R.drawable.ic3d_camera, tr("تصویری", "فيديو", "Video"), Modifier.weight(1f)) { call(true) }
            }
            callError?.let { InfoBanner(it, Ash.Red) }
            if (!direct) Text(tr("تماس تصویری فقط وقتی کار می‌کند که مستقیم وصل باشید (چند ده متر). تماس صوتی تا ۳ گوشی واسطه هم می‌رود.", "مكالمة الفيديو تعمل فقط باتصال مباشر (عشرات الأمتار). الصوتية تمر حتى ٣ هواتف وسيطة.", "Video calls work only on a direct link (tens of metres). Voice can cross up to 3 relaying phones."),
                color = Ash.Muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            // info
            AshCard(Modifier.fillMaxWidth()) {
                if (c?.bio?.isNotBlank() == true) { Text(c.bio, color = Ash.Cream); Text(tr("درباره", "نبذة", "Bio"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall); Spacer(Modifier.height(8.dp)) }
                if (c?.username?.isNotBlank() == true) { Text("@" + c.username, color = Ash.GoldLight); Text(tr("نام کاربری", "اسم المستخدم", "Username"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall); Spacer(Modifier.height(8.dp)) }
                Text(MeshIdentity.fingerprintOf(peer), color = Ash.Cream); Text(tr("شناسهٔ گوشی (برای مقایسهٔ حضوری)", "معرّف الهاتف (للمقارنة وجهًا لوجه)", "Phone ID (compare in person)"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Text(tr("نام، نام کاربری و «درباره» را خود شخص نوشته است.", "الاسم واسم المستخدم والنبذة كتبها الشخص نفسه.", "Name, username and bio are self-declared."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
            }
            if (c == null) GoldButton(tr("افزودن به مخاطبان", "إضافة إلى جهات الاتصال", "Add to contacts"), { app.contacts.add(peer) }, Modifier.fillMaxWidth(), icon = R.drawable.ic3d_busts_in_silhouette)
            else AshCard(Modifier.fillMaxWidth()) {
                AshField(nick, { nick = it.take(40) }, tr("نام دلخواه برای این مخاطب (فقط روی گوشی شما)", "اسم مخصص (على هاتفك فقط)", "Your nickname for this contact (only on your phone)"), singleLine = true)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("ذخیره", "حفظ", "Save"), { app.contacts.setNick(peer, nick) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                    GoldButton(tr("حذف مخاطب", "حذف", "Remove"), { app.contacts.remove(peer); onBack() }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Red)
                }
            }
            // QR of this contact (to pass on) — key only, no phone number
            GoldButton(if (showQr) tr("بستن QR", "إغلاق الرمز", "Hide QR") else tr("QR این مخاطب", "رمز هذا الشخص", "This contact's QR"), { showQr = !showQr }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_link)
            if (showQr) {
                val payload = remember(peer, c, dir) { Messaging.encodeCard(Messaging.Card(peer, dir[peer]?.xpubB64?.takeIf { it.isNotBlank() }, dir[peer]?.name ?: "", c?.username?.takeIf { it.isNotBlank() }, c?.bio)) }
                val qr = remember(payload) { runCatching { qrBitmap(payload, 560) }.getOrNull() }
                if (qr != null) Image(qr.asImageBitmap(), null, Modifier.size(220.dp).appearIn().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp))
            }
            // shared media tabs
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Messaging.Tab.entries.forEach { t ->
                    val sel = t == tab
                    val n = items[t]?.size ?: 0
                    Text(tabLabel(t) + if (n > 0) " " + Geo.faDigits("$n") else "", color = if (sel) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Ash.Gold else Ash.Surface).border(1.dp, if (sel) Ash.Gold else Ash.Border, RoundedCornerShape(50))
                            .pressable({ tab = t }, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
            AnimatedContent(tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "tabs") { t ->
                val list = items[t].orEmpty()
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list.isEmpty()) Text(tr("چیزی نیست", "لا شيء", "Nothing here"), color = Ash.Muted, modifier = Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center)
                    list.take(60).forEachIndexed { i, it ->
                        Box(Modifier.fillMaxWidth().enterStagger(i)) {
                            if (it.link != null) Text(it.link, color = Ash.GoldLight, style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ash.Surface).pressable({
                                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(if (it.link.startsWith("http", true)) it.link else "https://" + it.link))) }
                                }, RoundedCornerShape(12.dp)).padding(12.dp))
                            else if (it.meta != null) app.mesh.media?.let { store ->
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Surface).padding(8.dp)) {
                                    ir.ashganharam.app.ui.components.MediaContent(ir.ashganharam.app.ui.components.MediaRef(it.meta, ir.ashganharam.app.core.dm.DmCrypto.mediaGroup(it.meta.id), 0), store, it.mine)
                                    Text(timeFa(it.atMs) + (if (it.mine) tr(" • من", " • أنا", " • me") else ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
            // safety
            ReportBlockBar(app, Abuse.TargetType.SENDER, peer, peer, name)
            if (peer in blocked) InfoBanner(tr("این شخص مسدود است.", "هذا الشخص محظور.", "This person is blocked."), Ash.Red)
        }
    }
}

private fun tabLabel(t: Messaging.Tab) = when (t) {
    Messaging.Tab.MEDIA -> tr("رسانه", "الوسائط", "Media")
    Messaging.Tab.FILES -> tr("فایل‌ها", "الملفات", "Files")
    Messaging.Tab.LINKS -> tr("لینک‌ها", "الروابط", "Links")
    Messaging.Tab.MUSIC -> tr("موسیقی", "الموسيقى", "Music")
    Messaging.Tab.VOICE -> tr("صدا", "الصوت", "Voice")
}

@Composable
private fun ProfileAction(icon: Int, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).pressable(onClick, RoundedCornerShape(18.dp)).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon3D(icon, 30.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Ash.Cream, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

fun startCall(app: AshganApplication, nav: Navigator, peer: String, video: Boolean, onError: (String) -> Unit) {
    if (ir.ashganharam.app.service.CallManager.dial(peer, video)) nav.go(Route.CallR)
    else onError(if (peer in app.settings.blocked.value) tr("این شخص مسدود است.", "هذا الشخص محظور.", "This person is blocked.")
        else if (!app.dm.hasKey(peer)) tr("کلید رمزنگاری این شخص هنوز نرسیده؛ درخواست فرستاده شد. کمی بعد دوباره بزنید.", "لم يصل مفتاح التشفير بعد؛ أُرسل الطلب. أعد المحاولة بعد قليل.", "Their encryption key hasn't arrived yet; a request was sent. Try again shortly.")
        else tr("یک تماس دیگر در جریان است.", "هناك مكالمة أخرى جارية.", "Another call is in progress."))
}

// ================================================================ my card

@Composable
fun MyContactCardScreen(app: AshganApplication, onBack: () -> Unit) {
    val prof by app.profile.profile.collectAsState()
    var user by remember { mutableStateOf(app.contacts.myUsername) }
    var bio by remember { mutableStateOf(app.contacts.myBio) }
    var rr by remember { mutableStateOf(app.contacts.readReceipts) }
    var saved by remember { mutableStateOf(0) }
    val payload = remember(saved, prof.name) { myCard(app) }
    val qr = remember(payload) { runCatching { qrBitmap(payload, 600) }.getOrNull() }
    ScreenScaffold(tr("کارت من", "بطاقتي", "My card"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(prof.thumbB64, prof.name.ifBlank { tr("من", "أنا", "Me") }, 96.dp, bitmap = prof.avatar)
            Text(prof.name.ifBlank { tr("بی‌نام", "بلا اسم", "No name") }, color = Ash.Cream, style = MaterialTheme.typography.titleLarge)
            if (qr != null) Image(qr.asImageBitmap(), null, Modifier.size(240.dp).appearIn().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(10.dp))
            Text(tr("همراهتان این QR را با «عاشقان حرم» اسکن کند تا شما را به مخاطبانش اضافه کند. QR شمارهٔ تلفن ندارد.", "يمسح رفيقك هذا الرمز بالتطبيق لإضافتك. لا يحوي رقم هاتف.", "Your companion scans this QR with the app to add you. It contains no phone number."),
                color = Ash.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            AshCard(Modifier.fillMaxWidth()) {
                AshField(user, { user = Messaging.cleanUsername(it) }, tr("نام کاربری (۳ تا ۲۰ حرف انگلیسی، عدد یا _)", "اسم المستخدم (٣–٢٠ حرفًا لاتينيًا أو رقمًا أو _)", "Username (3–20 latin letters, digits or _)"), singleLine = true)
                if (user.isNotEmpty() && !Messaging.validUsername(user)) Text(tr("حداقل ۳ حرف", "٣ أحرف على الأقل", "At least 3 characters"), color = Ash.Red, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                AshField(bio, { bio = it.take(140) }, tr("درباره (حداکثر ۱۴۰ حرف)", "نبذة (حتى ١٤٠ حرفًا)", "Bio (up to 140 characters)"))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("رسید «خوانده شد»", "إشعار «تمت القراءة»", "«Read» receipts"), color = Ash.Cream)
                        Text(tr("اگر خاموش باشد نه می‌فرستید و نه می‌گیرید", "إن أُطفئ فلا ترسل ولا تستقبل", "Off = you neither send nor see them"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(rr, { rr = it; app.contacts.readReceipts = it }, colors = SwitchDefaults.colors(checkedThumbColor = Ash.Bg, checkedTrackColor = Ash.Gold))
                }
                GoldButton(tr("ذخیره", "حفظ", "Save"), {
                    app.contacts.myUsername = if (Messaging.validUsername(user)) user else ""; app.contacts.myBio = bio; saved++
                }, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}
