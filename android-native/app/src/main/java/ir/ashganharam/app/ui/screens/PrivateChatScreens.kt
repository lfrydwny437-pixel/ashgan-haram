package ir.ashganharam.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.abuse.Abuse
import ir.ashganharam.app.core.caravan.CaravanLedger
import ir.ashganharam.app.core.caravan.DeliveryStage
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.mesh.DmService
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.launch

/** Display name for someone, always with the short phone id (names are self-declared). */
fun personLabel(app: AshganApplication, key: String, fallbackName: String = ""): String {
    val n = app.dm.entry(key)?.name?.takeIf { it.isNotBlank() } ?: fallbackName
    val id = MeshIdentity.fingerprintOf(key).take(4)
    return if (n.isBlank()) tr("زائر ", "زائر ", "Pilgrim ") + id else "$n • $id"
}

/** Small gold "private message" action used on profiles, nearby lists and caravan members. */
@Composable
fun PrivateMessageButton(nav: Navigator, key: String, modifier: Modifier = Modifier) {
    if (key == MeshIdentity.senderKeyId) return
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Ash.Gold.copy(alpha = 0.14f)).border(1.dp, Ash.Gold.copy(alpha = 0.5f), RoundedCornerShape(50))
            .pressable({ nav.go(Route.PrivateChat(key)) }, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon3D(R.drawable.ic3d_locked_with_key, 18.dp); Spacer(Modifier.width(4.dp))
        Text(tr("پیام خصوصی", "رسالة خاصة", "Private message"), color = Ash.GoldLight, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun PrivateChatsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val all by remember { app.mesh.dao.dmAll() }.collectAsState(initial = emptyList())
    val dir by app.dm.directory.collectAsState()
    val blocked by app.settings.blocked.collectAsState()
    val pending by app.dm.pending.collectAsState()
    val mesh by app.mesh.state.collectAsState()
    val convs = remember(all, dir, blocked) { app.dm.conversations(all, dir, blocked) }
    val nearby = remember(mesh.peers, convs) { mesh.peers.filter { it.connected && it.key != null && it.key !in blocked && convs.none { c -> c.peer == it.key } } }
    ScreenScaffold(tr("پیام‌های خصوصی", "الرسائل الخاصة", "Private messages"), onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "intro") {
                InfoBanner(tr("گفت‌وگوی دونفره با رمزنگاری سرتاسری (X25519 + AES-256-GCM): فقط شما و طرف مقابل می‌توانید بخوانید؛ گوشی‌های واسطه فقط متن رمزشده را دست‌به‌دست می‌کنند. پیام‌ها تا ۲۳ ساعت در صف می‌مانند تا مسیری پیدا شود.",
                    "محادثة ثنائية بتشفير طرفي (X25519 + AES-256-GCM): لا يقرؤها إلا أنت والطرف الآخر؛ والهواتف الوسيطة تنقل النص المشفّر فقط. تبقى الرسائل في الطابور حتى ٢٣ ساعة إلى أن يُعثر على طريق.",
                    "One-to-one chat with end-to-end encryption (X25519 + AES-256-GCM): only you and the other person can read it; relaying phones only pass ciphertext. Messages wait in the queue up to 23 hours until a path appears."))
            }
            if (nearby.isNotEmpty()) {
                item(key = "nearbyT") { Text(tr("نزدیک شما (متصل)", "قريبون منك (متصلون)", "Near you (connected)"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium) }
                itemsIndexed(nearby, key = { _, p -> "n-" + p.endpointId }) { i, p ->
                    Row(Modifier.animateItem().enterStagger(i).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ nav.go(Route.PrivateChat(p.key!!)) }, RoundedCornerShape(18.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.avatar, p.displayName.ifBlank { tr("ز", "ز", "P") }, 40.dp); Spacer(Modifier.width(10.dp))
                        Text(personLabel(app, p.key!!, p.displayName), color = Ash.Cream, modifier = Modifier.weight(1f))
                        Icon3D(R.drawable.ic3d_locked_with_key, 22.dp)
                    }
                }
            }
            item(key = "convT") { Text(tr("گفت‌وگوها", "المحادثات", "Conversations"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium) }
            if (convs.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_locked_with_key, tr("هنوز گفت‌وگوی خصوصی ندارید", "لا محادثات خاصة بعد", "No private conversations yet"),
                    tr("از فهرست همراهان نزدیک، اعضای کاروان، پیام‌های عمومی یا یک آگهی گمشده، «پیام خصوصی» را بزنید.", "اضغط «رسالة خاصة» من قائمة الرفاق القريبين أو أعضاء القافلة أو الرسائل العامة أو إعلان مفقودات.", "Tap «Private message» on a nearby companion, a caravan member, a public message or a lost & found post."))
            }
            itemsIndexed(convs, key = { _, c -> c.peer }) { i, c ->
                val waiting = pending.count { it.peer == c.peer }
                Row(Modifier.animateItem().enterStagger(i).sharedContainer("dm-" + c.peer).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface)
                    .border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).pressable({ nav.go(Route.PrivateChat(c.peer)) }, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(c.avatar, c.name, 44.dp); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name + " • " + MeshIdentity.fingerprintOf(c.peer).take(4), color = Ash.Cream, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        EmojiAwareText(c.lastText, color = Ash.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        if (waiting > 0) Text(Geo.faDigits("$waiting") + tr(" پیام منتظر کلید", " رسالة بانتظار المفتاح", " waiting for the key"), color = Ash.Gold, style = MaterialTheme.typography.labelSmall)
                    }
                    Text(timeFa(c.lastAtMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun PrivateChatScreen(app: AshganApplication, peer: String, nav: Navigator, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val rowsFlow = remember(peer) { app.mesh.dao.dmRows(peer) }
    val rows by rowsFlow.collectAsState(initial = emptyList())
    val dir by app.dm.directory.collectAsState()
    val pending by app.dm.pending.collectAsState()
    val blockedSet by app.settings.blocked.collectAsState()
    val blocked = peer in blockedSet
    val me = MeshIdentity.senderKeyId
    val items = remember(rows) { CaravanLedger.build(app.dm.rows(rows), peer, me, setOf(peer)) }
    val myPending = pending.filter { it.peer == peer }
    val hasKey = dir[peer]?.xpubB64?.isNotBlank() == true
    var notice by remember { mutableStateOf<String?>(null) }
    var showSafety by remember { mutableStateOf(false) }
    DisposableEffect(peer) { DmService.openPeer = peer; app.mesh.setSticky(peer, true); onDispose { if (DmService.openPeer == peer) DmService.openPeer = null; app.mesh.setSticky(peer, false) } }
    // v1.20: «read» receipts for what is on screen, my profile card once, read state of what I sent.
    val readMine = remember(rows) { app.dm.readState(rows, peer).second }
    LaunchedEffect(items.size, hasKey) { if (hasKey && !blocked) { runCatching { app.dm.markRead(peer) }; runCatching { app.dm.sendProfileCardIfNeeded(peer) } } }
    LaunchedEffect(peer, hasKey) { if (!hasKey && !blocked) app.dm.requestKey(peer) }
    val listState = rememberLazyListState()
    LaunchedEffect(items.size, myPending.size) { val n = items.size + myPending.size; if (n > 0) listState.animateScrollToItem(n) }
    val title = personLabel(app, peer, rows.lastOrNull { !it.isMine && it.senderName.isNotBlank() }?.senderName.orEmpty())
    val context = androidx.compose.ui.platform.LocalContext.current
    var callErr by remember { mutableStateOf<String?>(null) }
    val callPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED)
            startCall(app, nav, peer, r[android.Manifest.permission.CAMERA] == true) { callErr = it }
        else callErr = tr("برای تماس، اجازهٔ میکروفون لازم است.", "يلزم إذن الميكروفون للاتصال.", "Calls need the microphone permission.")
    }
    fun call(video: Boolean) {
        val need = buildList { add(android.Manifest.permission.RECORD_AUDIO); if (video) add(android.Manifest.permission.CAMERA) }
            .filter { androidx.core.content.ContextCompat.checkSelfPermission(context, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) startCall(app, nav, peer, video) { callErr = it } else callPerm.launch(need.toTypedArray())
    }
    ScreenScaffold(title, onBack, Modifier.sharedContainer("dm-$peer"), actions = {
        if (!blocked) {
            Icon3D(R.drawable.ic3d_telephone_receiver, 30.dp, Modifier.clip(CircleShape).pressable({ call(false) }, CircleShape).padding(3.dp))
            Icon3D(R.drawable.ic3d_camera, 30.dp, Modifier.clip(CircleShape).pressable({ call(true) }, CircleShape).padding(3.dp))
            Icon3D(R.drawable.ic3d_bust_in_silhouette, 30.dp, Modifier.clip(CircleShape).pressable({ nav.go(Route.ContactProfile(peer)) }, CircleShape).padding(3.dp))
        }
        Text(if (showSafety) tr("پیام‌ها", "الرسائل", "Messages") else tr("امنیت", "الأمان", "Safety"), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).pressable({ showSafety = !showSafety }, RoundedCornerShape(10.dp)).padding(8.dp))
    }) {
        AnimatedVisibility(showSafety, enter = fadeIn() + expandVertically()) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoBanner(tr("شناسهٔ گوشی طرف مقابل: ", "معرّف هاتف الطرف الآخر: ", "Other phone's ID: ") + MeshIdentity.fingerprintOf(peer) +
                    tr(" — شناسهٔ شما: ", " — معرّفك: ", " — yours: ") + MeshIdentity.fingerprint +
                    tr(". اگر حضوری کنار هم هستید، این دو کد را با هم مقایسه کنید تا مطمئن شوید با همان شخص حرف می‌زنید. نام‌ها را خود افراد وارد کرده‌اند.",
                        ". إن كنتما معًا، قارنا هذين الرمزين للتأكد أنك تحادث الشخص نفسه. الأسماء أدخلها أصحابها.",
                        ". If you are together, compare these two codes to be sure you are talking to the same person. Names are self-declared."))
                ReportBlockBar(app, Abuse.TargetType.SENDER, peer, peer, title)
            }
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "head") {
                if (blocked) InfoBanner(tr("این شخص را مسدود کرده‌اید؛ پیام‌هایش نمایش داده نمی‌شود. برای نوشتن، از «امنیت» رفع مسدودی کنید.", "حظرت هذا الشخص؛ لا تظهر رسائله. لإرسال رسالة ألغِ الحظر من «الأمان».", "You blocked this person; their messages are hidden. To write, unblock them under «Safety»."), Ash.Red)
                else if (!hasKey) InfoBanner(tr("کلید رمزنگاری این شخص هنوز به گوشی شما نرسیده. درخواست کلید فرستاده شد؛ پیام‌هایتان آماده می‌ماند و به محض رسیدن کلید خودکار رمز و ارسال می‌شود.",
                    "لم يصل مفتاح تشفير هذا الشخص إلى هاتفك بعد. أُرسل طلب المفتاح؛ تبقى رسائلك جاهزة وتُشفَّر وتُرسَل تلقائيًا فور وصوله.",
                    "This person's encryption key has not reached your phone yet. A key request was sent; your messages stay ready and are encrypted and sent automatically as soon as it arrives."))
                else InfoBanner(tr("رمزنگاری سرتاسری فعال است.", "التشفير الطرفي مفعّل.", "End-to-end encryption is on."), Ash.Green, icon = ir.ashganharam.app.R.drawable.ic3d_locked)
                if (!blocked) LiveLocationCard(app, peer, rows, hasKey, title, nav)
            }
            if (!blocked && items.isEmpty() && myPending.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_locked_with_key, tr("هنوز پیامی نیست", "لا رسائل بعد", "No messages yet"), tr("اولین پیام خصوصی را بنویسید.", "اكتب أول رسالة خاصة.", "Write the first private message."))
            }
            if (!blocked) items(items, key = { it.messageId }) { m ->
                Column(Modifier.fillMaxWidth().animateItem(), horizontalAlignment = if (m.isMine) Alignment.Start else Alignment.End) {
                    Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(if (m.isMine) Ash.Elevated else Ash.Surface)
                        .border(1.dp, if (m.isMine) Ash.Gold.copy(alpha = 0.5f) else Ash.Border, RoundedCornerShape(20.dp)).padding(12.dp).animateContentSize()) {
                        val ref = remember(m.media) { mediaRefOf(m.media) }
                        if (ref != null) {
                            val handedFlow = remember(ref.meta.id) { app.mesh.dao.minHandedOf(ref.meta.id) }
                            val handed by handedFlow.collectAsState(initial = null)
                            app.mesh.media?.let { MediaContent(ref, it, m.isMine, if (m.isMine) handed ?: 0 else null) }
                        }
                        if (m.text.isNotBlank()) EmojiAwareText(m.text, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
                        // v1.20 delivery states: sent (on this phone) → relayed (handed to the network) → delivered → read
                        val st = ir.ashganharam.app.core.contacts.Messaging.stage(m.stage, m.messageId in readMine)
                        val status = if (!m.isMine) "" else " • " + when (st) {
                            ir.ashganharam.app.core.contacts.Messaging.Stage.SENT -> tr("ارسال شد ✓", "أُرسلت ✓", "Sent ✓")
                            ir.ashganharam.app.core.contacts.Messaging.Stage.RELAYED -> tr("در راه، دست‌به‌دست ✓", "في الطريق عبر الشبكة ✓", "Relayed ✓")
                            ir.ashganharam.app.core.contacts.Messaging.Stage.DELIVERED -> tr("رسید ✓✓", "وصلت ✓✓", "Delivered ✓✓")
                            ir.ashganharam.app.core.contacts.Messaging.Stage.READ -> tr("خوانده شد ✓✓", "قُرئت ✓✓", "Read ✓✓")
                        }
                        Text(timeFa(m.createdAtMs) + status, color = if (st == ir.ashganharam.app.core.contacts.Messaging.Stage.READ) Ash.GoldLight else if (st == ir.ashganharam.app.core.contacts.Messaging.Stage.DELIVERED) Ash.Green else Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            items(myPending, key = { "p-" + it.id }) { p ->
                Column(Modifier.fillMaxWidth().animateItem(), horizontalAlignment = Alignment.Start) {
                    Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp)).background(Ash.Elevated)
                        .border(1.dp, Ash.Gold.copy(alpha = 0.3f), RoundedCornerShape(20.dp)).padding(12.dp)) {
                        Text(p.text, color = Ash.Cream.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge)
                        Text(timeFa(p.atMs) + tr(" • منتظر کلید طرف مقابل", " • بانتظار مفتاح الطرف الآخر", " • waiting for their key"), color = Ash.Gold, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        notice?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
        callErr?.let { Text(it, color = Ash.Red, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp)) }
        if (!blocked) ChatComposer(
            tr("پیام خصوصی رمزنگاری‌شده...", "رسالة خاصة مشفّرة...", "Encrypted private message..."), 800,
            onSendText = { t -> scope.launch {
                notice = when (app.dm.sendText(peer, t)) {
                    DmService.SendResult.Sent -> null
                    DmService.SendResult.WaitingForKey -> tr("پیام آماده است و پس از رسیدن کلید طرف مقابل خودکار ارسال می‌شود.", "الرسالة جاهزة وتُرسَل تلقائيًا بعد وصول مفتاح الطرف الآخر.", "Your message is ready and goes out automatically once their key arrives.")
                    DmService.SendResult.Blocked -> tr("مسدود است.", "محظور.", "Blocked.")
                }
            } },
            onSendMedia = { pm, cap -> scope.launch {
                notice = when (app.dm.sendMedia(peer, pm.meta, pm.data, cap)) {
                    DmService.SendResult.Sent -> null
                    DmService.SendResult.WaitingForKey -> tr("عکس/صدا فقط پس از رسیدن کلید طرف مقابل فرستاده می‌شود؛ کمی بعد دوباره بفرستید.", "تُرسَل الصورة/الصوت فقط بعد وصول مفتاح الطرف الآخر؛ أعد الإرسال لاحقًا.", "Photo/voice can only go once their key has arrived; send it again a little later.")
                    DmService.SendResult.Blocked -> tr("مسدود است.", "محظور.", "Blocked.")
                }
            } },
            allowFiles = true,
        )
    }
}


/** §2.16 Temporary live location with one private contact (15 min / 1 h / 3 h), and the contact's live point if they share. */
@Composable
private fun LiveLocationCard(app: AshganApplication, peer: String, rows: List<ir.ashganharam.app.mesh.MeshMessageEntity>, hasKey: Boolean, title: String, nav: Navigator) {
    val shares by app.dm.liveShares.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(15_000); now = System.currentTimeMillis() } }
    val mine = shares.firstOrNull { it.peer == peer && it.untilMs > now }
    val theirs = remember(rows, now) { app.dm.livePoint(rows, peer, now) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var pendingMin by remember { mutableStateOf(0) }
    var choose by remember { mutableStateOf(false) }
    val perm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it } && pendingMin > 0) app.dm.startLive(peer, pendingMin)
    }
    fun f(ms: Long) = ir.ashganharam.app.core.Geo.faDigits(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(ms)))
    Column(Modifier.padding(top = 8.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (theirs != null) AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Gold) {
            IconText(ir.ashganharam.app.R.drawable.ic3d_round_pushpin, tr("موقعیت زندهٔ ", "الموقع المباشر لـ ", "Live location of ") + title, color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 22.dp)
            Text(tr("به‌روزرسانی ", "تحديث ", "Updated ") + agoLabel(theirs.atMs) + tr(" • تا ", " • حتى ", " • until ") + f(theirs.expMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            GoldButton(tr("نمایش و مسیر پیاده", "عرض ومسار المشي", "Show and walk there"), { nav.go(Route.MapR(lat = theirs.lat, lon = theirs.lon, routeTo = true, label = title)) }, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        if (mine != null) AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Green) {
            Text(tr("موقعیت شما هر ۳ دقیقه برای این شخص فرستاده می‌شود تا ", "يُرسَل موقعك كل ٣ دقائق لهذا الشخص حتى ", "Your position goes to this person every 3 minutes until ") + f(mine.untilMs), color = Ash.Cream)
            Text(tr("رمزنگاری سرتاسری؛ هر نقطه با پایان اشتراک منقضی می‌شود.", "تشفير طرفي؛ تنتهي كل نقطة بانتهاء المشاركة.", "End-to-end encrypted; every point expires when the share ends."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            GoldButton(tr("توقف اشتراک", "إيقاف المشاركة", "Stop sharing"), { app.dm.stopLive(peer) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.Cream)
        } else if (hasKey) {
            if (!choose) GoldButton(tr("اشتراک موقتِ موقعیت زنده", "مشاركة مؤقتة للموقع المباشر", "Share live location for a while"), icon = ir.ashganharam.app.R.drawable.ic3d_round_pushpin, onClick = { choose = true }, modifier = Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
            else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ir.ashganharam.app.core.caravan.LiveShare.DURATIONS_MIN.forEach { m ->
                    GoldButton(when (m) { 15 -> tr("۱۵ دقیقه", "١٥ دقيقة", "15 min"); 60 -> tr("۱ ساعت", "ساعة", "1 hour"); else -> tr("۳ ساعت", "٣ ساعات", "3 hours") }, {
                        choose = false
                        if (ir.ashganharam.app.core.LocationHelper.hasPermission(ctx)) app.dm.startLive(peer, m)
                        else { pendingMin = m; perm.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }
                    }, Modifier.weight(1f))
                }
            }
        }
    }
}
