package ir.ashganharam.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.ImageUtils
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.abuse.Abuse
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.lostfound.LostFound
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun typeLabel(t: LostFound.Type) = if (t == LostFound.Type.LOST) tr("گمشده", "مفقود", "Lost") else tr("پیدا شده", "عُثر عليه", "Found")
private fun typeColor(t: LostFound.Type) = if (t == LostFound.Type.LOST) Ash.Gold else Ash.Green

fun agoLabel(atMs: Long, now: Long = System.currentTimeMillis()): String {
    val m = ((now - atMs).coerceAtLeast(0) / 60_000)
    return when {
        m < 1 -> tr("همین الان", "الآن", "just now")
        m < 60 -> Geo.faDigits("$m") + tr(" دقیقه پیش", " دقيقة مضت", " min ago")
        m < 48 * 60 -> Geo.faDigits("${m / 60}") + tr(" ساعت پیش", " ساعة مضت", " h ago")
        else -> Geo.faDigits("${m / 1440}") + tr(" روز پیش", " يوم مضى", " days ago")
    }
}

fun leftLabel(untilMs: Long, now: Long = System.currentTimeMillis()): String {
    val m = ((untilMs - now).coerceAtLeast(0) / 60_000)
    return when {
        m < 60 -> Geo.faDigits("$m") + tr(" دقیقهٔ دیگر", " دقيقة متبقية", " min left")
        else -> Geo.faDigits("${m / 60}") + tr(" ساعت دیگر", " ساعة متبقية", " h left")
    }
}

@Composable
private fun rememberBoard(app: AshganApplication): List<LostFound.Post> {
    val versions by remember { app.lostFound.versions }.collectAsState(initial = emptyList())
    val mine by app.lostFound.mine.collectAsState()
    val blocked by app.settings.blocked.collectAsState()
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tick++ } }
    return remember(versions, mine, blocked, tick) { LostFound.board(versions + mine, System.currentTimeMillis(), blocked) }
}

@Composable
fun LostFoundScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val board = rememberBoard(app)
    var filter by remember { mutableStateOf<LostFound.Type?>(null) }
    var query by remember { mutableStateOf("") }
    val shown = remember(board, filter, query) { board.filter { (filter == null || it.type == filter) && LostFound.matches(it, query) } }
    ScreenScaffold(tr("اشیای گمشده و پیداشده", "المفقودات والموجودات", "Lost & found"), onBack) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "intro") {
                InfoBanner(tr("تابلوی آفلاین: آگهی‌ها امضاشده‌اند و از گوشی به گوشی می‌رسند (بدون اینترنت). شمارهٔ تلفن ننویسید؛ با «پیام خصوصی» رمزنگاری‌شده در خود برنامه تماس بگیرید. آگهی‌ها حداکثر ۳ روز می‌مانند.",
                    "لوحة دون إنترنت: الإعلانات موقّعة وتنتقل من هاتف لآخر. لا تكتب رقم هاتف؛ تواصل عبر «رسالة خاصة» مشفّرة داخل التطبيق. تبقى الإعلانات ٣ أيام كحد أقصى.",
                    "Offline board: posts are signed and travel phone to phone (no internet). Do not write phone numbers; contact through the in-app encrypted «Private message». Posts last at most 3 days."))
            }
            item(key = "new") {
                GoldButton(tr("+ ثبت آگهی گمشده یا پیداشده", "+ إعلان مفقود أو موجود", "+ Post a lost or found item"), { nav.go(Route.LostFoundNew) }, Modifier.fillMaxWidth())
            }
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AshField(query, { query = it.take(40) }, tr("جست‌وجو (مثلاً: کیف، گذرنامه، کودک...)", "بحث (مثلًا: حقيبة، جواز، طفل...)", "Search (e.g. bag, passport, child...)"), singleLine = true)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LfChip(tr("همه", "الكل", "All") + " (" + Geo.faDigits("${board.size}") + ")", filter == null) { filter = null }
                        LfChip(tr("گمشده", "مفقود", "Lost"), filter == LostFound.Type.LOST) { filter = LostFound.Type.LOST }
                        LfChip(tr("پیدا شده", "عُثر عليه", "Found"), filter == LostFound.Type.FOUND) { filter = LostFound.Type.FOUND }
                    }
                }
            }
            if (shown.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_magnifying_glass, tr("آگهی‌ای نیست", "لا إعلانات", "No posts"),
                    tr("آگهی‌های گوشی‌های نزدیک وقتی شبکهٔ آفلاین روشن است خودکار می‌رسند.", "تصل إعلانات الهواتف القريبة تلقائيًا عندما تكون الشبكة دون إنترنت مفعّلة.", "Posts from nearby phones arrive automatically while the offline network is on."))
            }
            itemsIndexed(shown, key = { _, p -> p.id }) { i, p -> LostFoundCard(app, p, Modifier.animateItem().enterStagger(i)) { nav.go(Route.LostFoundDetail(p.id)) } }
        }
    }
}

@Composable
private fun LfChip(label: String, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    if (icon != null) IconText(icon, label, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge, iconSize = 18.dp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Elevated)
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp))
    else Text(label, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Elevated)
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp))
}

@Composable
private fun LostFoundCard(app: AshganApplication, p: LostFound.Post, modifier: Modifier, onClick: () -> Unit) {
    val v = rememberVerdict(app, Abuse.TargetType.LOSTFOUND, p.id, p.authorKey)
    Row(modifier.sharedContainer("lf-" + p.id).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ash.Surface)
        .border(1.dp, if (p.resolved) Ash.Border else typeColor(p.type).copy(alpha = 0.45f), RoundedCornerShape(20.dp))
        .pressable(onClick, RoundedCornerShape(20.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val img = remember(p.photoB64) { if (v.visibility == Abuse.Visibility.HIDDEN_WARNING) null else ImageUtils.fromB64(p.photoB64) }
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated), contentAlignment = Alignment.Center) {
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon3D(R.drawable.ic3d_magnifying_glass, 34.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(typeLabel(p.type), typeColor(p.type)); Spacer(Modifier.width(6.dp))
                if (p.resolved) Pill(tr("حل شد ✓", "تم ✓", "Resolved ✓"), Ash.Muted)
                if (p.authorKey == MeshIdentity.senderKeyId) { Spacer(Modifier.width(6.dp)); Pill(tr("آگهی من", "إعلاني", "Mine"), Ash.GoldLight) }
            }
            Spacer(Modifier.height(4.dp))
            if (v.visibility == Abuse.Visibility.HIDDEN_WARNING) IconText(ir.ashganharam.app.R.drawable.ic3d_warning, tr("چندین گزارش — برای دیدن بزنید", "عدة بلاغات — اضغط للعرض", "Several reports — tap to view"),
                color = Ash.Cream, style = MaterialTheme.typography.titleSmall, iconSize = 18.dp, maxLines = 1)
            else Text(p.title, color = Ash.Cream, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(p.place.ifBlank { "—" } + " • " + agoLabel(p.updatedAtMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
fun LostFoundDetailScreen(app: AshganApplication, id: String, nav: Navigator, onBack: () -> Unit) {
    val board = rememberBoard(app)
    val p = board.firstOrNull { it.id == id }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var revealed by remember { mutableStateOf(false) }
    ScreenScaffold(tr("آگهی", "الإعلان", "Post"), onBack, Modifier.sharedContainer("lf-$id")) {
        if (p == null) { EmptyState(R.drawable.ic3d_magnifying_glass, tr("این آگهی دیگر فعال نیست", "لم يعد هذا الإعلان فعّالًا", "This post is no longer active"), tr("منقضی یا حذف شده است.", "انتهى أو حُذف.", "It expired or was deleted.")); return@ScreenScaffold }
        val v = rememberVerdict(app, Abuse.TargetType.LOSTFOUND, p.id, p.authorKey)
        val mine = p.authorKey == MeshIdentity.senderKeyId
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (v.visibility == Abuse.Visibility.HIDDEN_WARNING && !revealed) {
                InfoBanner(tr("این آگهی را چند گوشی مختلف گزارش کرده‌اند.", "أبلغت عدة هواتف عن هذا الإعلان.", "Several different phones reported this post."), Ash.Red)
                GoldButton(tr("با این حال نشان بده", "اعرضه على أي حال", "Show anyway"), { revealed = true }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                return@Column
            }
            val img = remember(p.photoB64) { ImageUtils.fromB64(p.photoB64) }
            if (img != null) Image(img, null, Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(22.dp)).border(1.dp, Ash.Border, RoundedCornerShape(22.dp)), contentScale = ContentScale.Crop)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(typeLabel(p.type), typeColor(p.type)); Spacer(Modifier.width(6.dp))
                if (p.resolved) Pill(tr("حل شد ✓", "تم ✓", "Resolved ✓"), Ash.Green)
            }
            Text(p.title, color = Ash.Cream, style = MaterialTheme.typography.headlineSmall)
            if (p.description.isNotBlank()) Text(p.description, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
            AshCard(Modifier.fillMaxWidth()) {
                IconText(ir.ashganharam.app.R.drawable.ic3d_round_pushpin, tr("محل: ", "المكان: ", "Place: ") + p.place.ifBlank { "—" }, color = Ash.Cream)
                Text(tr("ثبت/به‌روزرسانی: ", "النشر/التحديث: ", "Posted/updated: ") + agoLabel(p.updatedAtMs) + " • " + tr("انقضا: ", "ينتهي: ", "Expires: ") + leftLabel(p.expiresAtMs),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Text(tr("ثبت‌کننده: ", "الناشر: ", "Posted by: ") + personLabel(app, p.authorKey, p.authorName) + tr(" (نام را خود فرد نوشته)", " (الاسم من إدخاله)", " (self-declared name)"),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            if (p.lat != null && p.lon != null) GoldButton(tr("نمایش و مسیر روی نقشه", "العرض والمسار على الخريطة", "Show and route on the map"),
                { nav.go(Route.MapR(lat = p.lat, lon = p.lon, routeTo = true, label = p.title)) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
            if (mine) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(if (p.resolved) tr("باز کردن دوباره", "إعادة الفتح", "Reopen") else tr("حل شد (پیدا/تحویل شد)", "تم (وُجد/سُلّم)", "Resolved (found/returned)"),
                        { scope.launch { app.lostFound.setResolved(p.id, !p.resolved) } }, Modifier.weight(1f))
                    GoldButton(tr("حذف", "حذف", "Delete"), { scope.launch { app.lostFound.delete(p.id); onBack() } }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.Cream)
                }
                InfoBanner(tr("تغییرات شما امضا و دوباره در شبکه پخش می‌شود؛ نسخهٔ تازه‌تر جای قبلی را می‌گیرد.", "تُوقَّع تغييراتك وتُنشر مجددًا؛ تحلّ النسخة الأحدث محل السابقة.", "Your change is signed and shared again; the newer version replaces the old one."))
            } else {
                GoldButton(tr("پیام خصوصی به ثبت‌کننده", "رسالة خاصة للناشر", "Private message to the poster"), icon = ir.ashganharam.app.R.drawable.ic3d_locked, onClick = {
                    if (p.authorX.isNotBlank()) app.dm.learn(p.authorKey, p.authorX, p.authorName, null, p.updatedAtMs)
                    nav.go(Route.PrivateChat(p.authorKey))
                }, modifier = Modifier.fillMaxWidth())
                ReportBlockBar(app, Abuse.TargetType.LOSTFOUND, p.id, p.authorKey, p.authorName.ifBlank { p.title })
            }
        }
    }
}

@Composable
fun LostFoundNewScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(LostFound.Type.LOST) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(2) }
    var photo by remember { mutableStateOf<String?>(null) }
    var useGps by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            photo = withContext(Dispatchers.Default) {
                ImageUtils.decodeUri(context, uri, 900)?.let { ImageUtils.b64(ImageUtils.webpUnder(ImageUtils.coverCrop(it, 360, 270), 11_000, 75)) }
            }
            if (photo == null) msg = tr("عکس خوانده نشد.", "تعذّرت قراءة الصورة.", "Could not read the photo.")
        }
    }
    ScreenScaffold(tr("آگهی تازه", "إعلان جديد", "New post"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LfChip(tr("چیزی گم کرده‌ام", "أضعت شيئًا", "I lost something"), type == LostFound.Type.LOST, ir.ashganharam.app.R.drawable.ic3d_magnifying_glass) { type = LostFound.Type.LOST }
                LfChip(tr("چیزی پیدا کرده‌ام", "وجدت شيئًا", "I found something"), type == LostFound.Type.FOUND, ir.ashganharam.app.R.drawable.ic3d_open_hands) { type = LostFound.Type.FOUND }
            }
            AnimatedContent(type, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "lfType") { t ->
                InfoBanner(if (t == LostFound.Type.FOUND) tr("برای امنیت، همهٔ مشخصات را ننویسید (مثلاً رنگ کیف را بگویید ولی محتوایش را نه) تا صاحب واقعی با پیام خصوصی نشانه بدهد.",
                    "للأمان لا تكتب كل التفاصيل (مثلًا اذكر لون الحقيبة دون محتواها) ليُثبت صاحبها الحقيقي ملكيته برسالة خاصة.",
                    "For safety, do not write every detail (say the bag's colour but not what is inside) so the real owner can prove it in a private message.")
                else tr("کودک گمشده؟ اول از «اضطراری ← درخواست کمک (SOS)» استفاده کنید؛ سریع‌تر و با اولویت پخش می‌شود.",
                    "طفل مفقود؟ استخدم أولًا «الطوارئ ← طلب مساعدة (SOS)»؛ فهو أسرع وبأولوية.",
                    "A lost child? Use «Emergency → Help request (SOS)» first; it spreads faster and with priority."))
            }
            AshField(title, { title = it.take(LostFound.TITLE_MAX) }, tr("عنوان (مثلاً: کیف دستی مشکی)", "العنوان (مثلًا: حقيبة يد سوداء)", "Title (e.g. black handbag)"), singleLine = true)
            AshField(desc, { desc = it.take(LostFound.DESC_MAX) }, tr("توضیح (بدون شمارهٔ تلفن)", "الوصف (دون رقم هاتف)", "Description (no phone numbers)"))
            AshField(place, { place = it.take(LostFound.PLACE_MAX) }, tr("محل (مثلاً: عمود ۸۵۰، کنار موکب ...)", "المكان (مثلًا: عمود ٨٥٠، قرب موكب ...)", "Place (e.g. pole 850, next to mawkib ...)"), singleLine = true)
            AshCard(Modifier.fillMaxWidth().animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val img = remember(photo) { ImageUtils.fromB64(photo) }
                    Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated), contentAlignment = Alignment.Center) {
                        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon3D(R.drawable.ic3d_framed_picture, 36.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GoldButton(if (photo == null) tr("افزودن عکس (اختیاری)", "إضافة صورة (اختياري)", "Add a photo (optional)") else tr("تغییر عکس", "تغيير الصورة", "Change photo"),
                            { runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }, color = Ash.Elevated, textColor = Ash.GoldLight)
                        if (photo != null) Text(tr("حذف عکس", "حذف الصورة", "Remove photo"), color = Ash.Muted, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable({ photo = null }, RoundedCornerShape(8.dp)).padding(6.dp))
                    }
                }
                Text(tr("عکس کوچک (حدود ۱۰ کیلوبایت) فرستاده می‌شود تا شبکه سنگین نشود.", "تُرسَل صورة صغيرة (نحو ١٠ ك.ب) كي لا تثقل الشبكة.", "A small photo (about 10 KB) is sent so the network stays light."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            SettingsSwitch(tr("موقعیت GPS من را هم بفرست", "أرسل موقعي GPS أيضًا", "Also send my GPS position"), tr("برای نمایش روی نقشه؛ اختیاری", "للعرض على الخريطة؛ اختياري", "To show it on the map; optional"), useGps, R.drawable.ic3d_round_pushpin) { useGps = it }
            Text(tr("مدت نمایش", "مدة العرض", "Show for"), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..LostFound.MAX_DAYS).forEach { d -> LfChip(Geo.faDigits("$d") + tr(" روز", " يوم", if (d == 1) " day" else " days"), days == d) { days = d } }
            }
            msg?.let { InfoBanner(it, Ash.Red) }
            GoldButton(if (busy) tr("در حال ثبت...", "جارٍ النشر...", "Posting...") else tr("امضا و انتشار", "توقيع ونشر", "Sign and post"), {
                if (busy) return@GoldButton
                if (title.trim().length < 2) { msg = tr("عنوان را بنویسید.", "اكتب العنوان.", "Write a title."); return@GoldButton }
                if (Regex("(\\+?\\d[\\d\\s-]{8,}|[۰-۹٠-٩][۰-۹٠-٩\\s-]{8,})").containsMatchIn(desc + " " + title + " " + place)) {
                    msg = tr("شمارهٔ تلفن ننویسید؛ تماس از راه پیام خصوصی برنامه است.", "لا تكتب رقم هاتف؛ التواصل عبر الرسائل الخاصة في التطبيق.", "Do not write phone numbers; contact goes through in-app private messages."); return@GoldButton
                }
                busy = true
                scope.launch {
                    val loc = if (useGps) LocationHelper.current(context, 12_000) else null
                    val inIraq = loc != null && loc.latitude in 29.0..37.5 && loc.longitude in 38.5..49.6
                    val p = app.lostFound.create(type, title, desc, place, if (inIraq) loc!!.latitude else null, if (inIraq) loc!!.longitude else null, photo, days)
                    busy = false
                    nav.back(); nav.go(Route.LostFoundDetail(p.id))
                }
            }, Modifier.fillMaxWidth(), enabled = !busy)
        }
    }
}
