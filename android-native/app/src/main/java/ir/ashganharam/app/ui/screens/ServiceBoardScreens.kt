package ir.ashganharam.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.services.Confirm
import ir.ashganharam.app.core.services.Housing
import ir.ashganharam.app.core.services.MawkibStatus
import ir.ashganharam.app.core.services.Queue
import ir.ashganharam.app.core.services.Rating
import ir.ashganharam.app.core.services.Spot
import ir.ashganharam.app.core.services.VolunteerNeed
import ir.ashganharam.app.mesh.MawkibEntity
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.mesh.MeshManager
import ir.ashganharam.app.mesh.ServiceBoardService
import ir.ashganharam.app.mesh.ServiceBoardService.Companion.bedsLabel
import ir.ashganharam.app.mesh.ServiceBoardService.Companion.confirmLabel
import ir.ashganharam.app.mesh.ServiceBoardService.Companion.forLabel
import ir.ashganharam.app.mesh.ServiceBoardService.Companion.queueServiceLabel
import ir.ashganharam.app.mesh.ServiceBoardService.Companion.skillLabel
import ir.ashganharam.app.mesh.ServiceBoardService.Companion.spotLabel
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Roadmap §2.25–2.31 (v1.17): mawkib status, ratings, queues, volunteer needs; host homes; charging & cold-water spots. */

private val DARK = Color(0xFF1A1206)
private fun n(v: Any) = Geo.faDigits(v.toString())

@Composable
private fun Chip(text: String, on: Boolean, icon: Int? = null, onClick: () -> Unit) {
    val m = Modifier.clip(RoundedCornerShape(50)).background(if (on) Ash.Gold else Ash.Elevated)
        .border(1.dp, if (on) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 7.dp)
    if (icon != null) IconText(icon, text, m, color = if (on) DARK else Ash.Cream, style = MaterialTheme.typography.labelMedium, iconSize = 18.dp)
    else Text(text, m, color = if (on) DARK else Ash.Cream, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun SectionTitle(icon: Int, text: String) = IconText(icon, text, color = Ash.GoldLight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, iconSize = 26.dp)

@Composable
private fun Stars(value: Int, onPick: ((Int) -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..5).forEach { i ->
            val res = if (i <= value) R.drawable.ic3d_glowing_star else R.drawable.ic3d_star
            val mod = Modifier.semantics { contentDescription = tr("$i ستاره", "$i نجوم", "$i stars") }
            Box(if (onPick != null) mod.clip(RoundedCornerShape(50)).pressable({ onPick(i) }, RoundedCornerShape(50)).padding(2.dp) else mod) {
                Icon3D(res, if (onPick != null) 34.dp else 18.dp, Modifier.alpha(if (i <= value) 1f else 0.3f))
            }
        }
    }
}

// ====================================================================== mawkib detail panel

/** Shown inside the mawkib page: live status (§2.25), ratings (§2.26), queues (§2.30), volunteer need (§2.31). */
@Composable
fun MawkibServicePanel(app: AshganApplication, m: MawkibEntity, nav: Navigator) {
    MawkibStatusCard(app, m)
    MawkibQueueCard(app, m)
    MawkibRatingCard(app, m)
    if (m.isMine) MawkibVolunteerCard(app, m)
}

@Composable
private fun MawkibStatusCard(app: AshganApplication, m: MawkibEntity) {
    val scope = rememberCoroutineScope()
    val rows by app.services.flow(MeshManager.MK_STATUS).collectAsState(initial = emptyList())
    val now = System.currentTimeMillis()
    val st = remember(rows, m.id) { MawkibStatus.current(app.services.statuses(rows.filter { it.refId == m.id }), m.ownerKeyId, now) }
    var edit by remember { mutableStateOf(false) }
    var beds by remember(st) { mutableStateOf(st?.beds ?: "few") }
    var food by remember(st) { mutableStateOf(st?.food ?: false) }
    var ch by remember(st) { mutableStateOf(st?.charging ?: false) }
    var sh by remember(st) { mutableStateOf(st?.shower ?: false) }
    var note by remember(st) { mutableStateOf(st?.note ?: "") }
    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        SectionTitle(R.drawable.ic3d_tent, tr("وضعیت لحظه‌ای", "الحالة الآن", "Live status"))
        Spacer(Modifier.height(6.dp))
        if (st == null) Text(tr("صاحب موکب در ۲ ساعت گذشته وضعیتی نفرستاده است.", "لم يرسل صاحب الموكب حالة خلال الساعتين الماضيتين.", "The owner has not posted a status in the last 2 hours."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        else {
            IconText(R.drawable.ic3d_bed, bedsLabel(st.beds), color = if (st.beds == "none") Ash.Red else Ash.Cream)
            IconText(R.drawable.ic3d_pot_of_food, if (st.food) tr("غذای آماده هست", "طعام جاهز", "Food ready") else tr("غذای آماده نیست", "لا طعام جاهز", "No food ready"), color = if (st.food) Ash.Green else Ash.Muted)
            IconText(R.drawable.ic3d_electric_plug, if (st.charging) tr("شارژ گوشی هست", "شحن الهاتف متاح", "Phone charging available") else tr("شارژ گوشی نیست", "لا شحن", "No phone charging"), color = if (st.charging) Ash.Green else Ash.Muted)
            IconText(R.drawable.ic3d_shower, if (st.shower) tr("حمام هست", "الحمّام متاح", "Shower available") else tr("حمام نیست", "لا حمّام", "No shower"), color = if (st.shower) Ash.Green else Ash.Muted)
            if (st.note.isNotBlank()) Text(st.note, color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
            Text(tr("امضای صاحب موکب • ", "بتوقيع صاحب الموكب • ", "Signed by the owner • ") + agoLabel(st.atMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
        if (m.isMine) {
            if (!edit) GoldButton(tr("به‌روزرسانی وضعیت", "تحديث الحالة", "Update status"), { edit = true }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight)
            else Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MawkibStatus.BEDS.forEach { b -> Chip(bedsLabel(b), beds == b, R.drawable.ic3d_bed) { beds = b } }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(tr("غذا", "طعام", "Food"), food, R.drawable.ic3d_pot_of_food) { food = !food }
                    Chip(tr("شارژ", "شحن", "Charging"), ch, R.drawable.ic3d_electric_plug) { ch = !ch }
                    Chip(tr("حمام", "حمّام", "Shower"), sh, R.drawable.ic3d_shower) { sh = !sh }
                }
                AshField(note, { note = it.take(120) }, tr("یادداشت کوتاه (مثلاً: شام ساعت ۲۰)", "ملاحظة قصيرة", "Short note (e.g. dinner at 20:00)"), singleLine = true)
                GoldButton(tr("انتشار (۲ ساعت معتبر)", "نشر (صالح ساعتين)", "Publish (valid 2 h)"), { scope.launch { app.services.postStatus(m, beds, food, ch, sh, note.trim()); edit = false } }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun MawkibRatingCard(app: AshganApplication, m: MawkibEntity) {
    val scope = rememberCoroutineScope()
    val rows by app.services.flow(MeshManager.MK_RATE).collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    val sum = remember(rows, m.id, blocked) { Rating.summary(app.services.ratings(rows.filter { it.refId == m.id }), m.id, m.ownerKeyId, blocked) }
    val mine = remember(m.id) { app.services.myRating(m.id) }
    var stars by remember { mutableStateOf(mine?.first ?: 0) }
    var note by remember { mutableStateOf(mine?.second ?: "") }
    var sent by remember { mutableStateOf(false) }
    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        SectionTitle(R.drawable.ic3d_glowing_star, tr("امتیاز زائرها", "تقييم الزوار", "Pilgrims' rating"))
        Spacer(Modifier.height(6.dp))
        if (sum == null) Text(tr("هنوز امتیازی نرسیده است.", "لم يصل أي تقييم بعد.", "No ratings yet."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stars(Math.round(sum.avg).toInt(), null); Spacer(Modifier.width(8.dp))
                Text(n(String.format(java.util.Locale.US, "%.1f", sum.avg)) + tr(" از ", " من ", " from ") + n(sum.count) + tr(" زائر", " زائر", " pilgrims"), color = Ash.Cream)
            }
            sum.latest.filter { it.note.isNotBlank() }.take(3).forEach { r ->
                Text("«" + r.note + "» • " + agoLabel(r.atMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        Text(tr("هر گوشی یک امتیاز (آخرین امتیاز حساب می‌شود)؛ صاحب موکب نمی‌تواند به خودش امتیاز بدهد.", "تقييم واحد لكل هاتف (يُحتسب الأخير)؛ لا يقيّم صاحب الموكب نفسه.", "One rating per phone (the latest counts); the owner can't rate their own."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        if (!m.isMine) {
            Spacer(Modifier.height(8.dp))
            Stars(stars) { stars = it }
            AshField(note, { note = it.take(200) }, tr("نظر کوتاه (اختیاری)", "رأي قصير (اختياري)", "Short comment (optional)"))
            GoldButton(if (mine == null) tr("ثبت امتیاز", "إرسال التقييم", "Send rating") else tr("تغییر امتیاز من", "تعديل تقييمي", "Change my rating"),
                { scope.launch { app.services.rate(m, stars, note.trim()); sent = true } }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = stars in 1..5)
            if (sent) Text(tr("فرستاده شد ✓ (تا ۷ روز خودکار دوباره پخش می‌شود)", "أُرسل ✓ (يُعاد بثه تلقائيًا ٧ أيام)", "Sent ✓ (re-broadcast automatically for 7 days)"), color = Ash.Green, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MawkibQueueCard(app: AshganApplication, m: MawkibEntity) {
    val scope = rememberCoroutineScope()
    val rows by app.services.flow(MeshManager.MK_QUEUE).collectAsState(initial = emptyList())
    val mine by app.services.myQueues.collectAsState()
    val all = remember(rows) { app.services.queues(rows) }
    val myTag = app.services.myTag
    var requested by remember { mutableStateOf(setOf<String>()) }
    AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        SectionTitle(R.drawable.ic3d_ticket, tr("نوبت‌دهی", "الأدوار", "Queue"))
        Spacer(Modifier.height(6.dp))
        if (m.isMine) {
            Text(tr("گوشی شما شماره می‌دهد؛ زائرها از روی گوشی خودشان نوبت می‌گیرند و وقتی نوبتشان نزدیک شد اعلان می‌گیرند.", "هاتفك يوزّع الأرقام؛ يأخذ الزوار دورهم من هواتفهم ويصلهم إشعار عند اقتراب دورهم.", "Your phone hands out numbers; pilgrims take a number on their own phones and get a notification when their turn is close."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Queue.SERVICES.forEach { s ->
                    val q = mine[Queue.key(m.id, s)]
                    Chip(queueServiceLabel(s), q?.open == true, R.drawable.ic3d_ticket) { scope.launch { if (q?.open == true) app.services.closeQueue(Queue.key(m.id, s)) else app.services.openQueue(m, s) } }
                }
            }
            mine.values.filter { it.mid == m.id }.sortedBy { it.svc }.forEach { q ->
                val key = Queue.key(q.mid, q.svc)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated).padding(10.dp)) {
                    Text(queueServiceLabel(q.svc) + if (q.open) "" else tr(" (بسته)", " (مغلق)", " (closed)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    Text(tr("الان: ", "الآن: ", "Now serving: ") + n(q.serving) + tr(" • در صف: ", " • في الانتظار: ", " • waiting: ") + n(Queue.waiting(q)) + tr(" • شمارهٔ بعدی: ", " • الرقم التالي: ", " • next number: ") + n(q.next), color = Ash.Cream)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GoldButton(tr("نفر بعدی", "التالي", "Next"), { scope.launch { app.services.advance(key) } }, enabled = Queue.waiting(q) > 0)
                        GoldButton(tr("شروع از ۱", "البدء من ١", "Restart at 1"), { scope.launch { app.services.resetQueue(key) } }, color = Ash.Surface, textColor = Ash.Cream)
                    }
                }
            }
        } else {
            val open = all.filter { it.mid == m.id && it.signer == m.ownerKeyId }.groupBy { it.svc }.mapNotNull { (_, l) -> l.maxByOrNull { it.atMs } }.filter { it.open }
            if (open.isEmpty()) Text(tr("این موکب الان نوبت‌دهی باز ندارد.", "لا أدوار مفتوحة في هذا الموكب الآن.", "This mawkib has no open queue right now."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            open.forEach { q ->
                val key = Queue.key(q.mid, q.svc)
                val my = Queue.myNumber(q, myTag)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated).padding(10.dp)) {
                    Text(queueServiceLabel(q.svc), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    Text(tr("الان: ", "الآن: ", "Now serving: ") + n(q.serving) + tr(" • در صف: ", " • في الانتظار: ", " • waiting: ") + n(Queue.waiting(q)) + " • " + agoLabel(q.atMs), color = Ash.Cream)
                    if (my != null) Text(tr("شمارهٔ شما: ", "رقمك: ", "Your number: ") + n(my) + (if (my == q.serving) tr(" — نوبت شماست", " — حان دورك", " — your turn") else tr(" — ", " — ", " — ") + n(my - q.serving) + tr(" نفر جلوی شما", " قبلك", " ahead of you")),
                        color = if (my == q.serving) Ash.Green else Ash.GoldLight, fontWeight = FontWeight.Bold)
                    else if (key in requested) Text(tr("درخواست فرستاده شد؛ وقتی گوشی موکب در دسترس شبکه باشد شماره می‌رسد.", "أُرسل الطلب؛ يصل الرقم عندما يكون هاتف الموكب في متناول الشبكة.", "Request sent; your number arrives once the mawkib's phone is reachable."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    if (my == null) GoldButton(tr("گرفتن نوبت", "أخذ دور", "Take a number"), { scope.launch { app.services.requestTicket(q.mid, q.svc); requested = requested + key } }, Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
            Text(tr("شناسهٔ نوبت شما: ", "معرّف دورك: ", "Your queue ID: ") + myTag, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MawkibVolunteerCard(app: AshganApplication, m: MawkibEntity) {
    AshCard(Modifier.fillMaxWidth()) {
        SectionTitle(R.drawable.ic3d_raising_hands, tr("نیاز به داوطلب", "نحتاج متطوعين", "Volunteers needed"))
        VolunteerForm(app, m)
    }
}

@Composable
private fun VolunteerForm(app: AshganApplication, m: MawkibEntity?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var skills by remember { mutableStateOf(setOf<String>()) }
    var hours by remember { mutableStateOf(6) }
    var msg by remember { mutableStateOf<String?>(null) }
    if (!open) { GoldButton(tr("آگهی تازه برای داوطلب", "إعلان جديد لطلب متطوعين", "New volunteer notice"), { open = true }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight); msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }; return }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AshField(title, { title = it.take(80) }, tr("عنوان (مثلاً: ۳ نفر برای پخت شام)", "العنوان (مثلًا: ٣ أشخاص لطبخ العشاء)", "Title (e.g. 3 people to cook dinner)"), singleLine = true)
        AshField(desc, { desc = it.take(300) }, tr("توضیح (ساعت، محل دقیق، …)", "وصف (الوقت، المكان…)", "Details (time, exact place, …)"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VolunteerNeed.SKILLS.forEach { s -> Chip(skillLabel(s), s in skills) { skills = if (s in skills) skills - s else skills + s } }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(2, 6, 12, 24).forEach { h -> Chip(tr("تا ", "لمدة ", "for ") + n(h) + tr(" ساعت", " ساعة", " h"), hours == h) { hours = h } }
        }
        GoldButton(tr("انتشار", "نشر", "Publish"), {
            scope.launch {
                val l = if (m == null) LocationHelper.current(context, 12_000) else null
                if (m == null && (l == null || l.latitude !in 29.0..37.5 || l.longitude !in 38.5..49.6)) { msg = tr("موقعیت داخل عراق لازم است.", "يلزم موقع داخل العراق.", "A position inside Iraq is needed."); return@launch }
                app.services.postVolunteer(m, title.trim(), desc.trim(), skills, hours, l?.latitude, l?.longitude)
                title = ""; desc = ""; skills = emptySet(); open = false; msg = tr("منتشر شد ✓", "نُشر ✓", "Published ✓")
            }
        }, Modifier.fillMaxWidth(), enabled = title.trim().length >= 2)
        Text(tr("تماس فقط با پیام خصوصی است؛ شماره تلفن ننویسید.", "التواصل برسالة خاصة فقط؛ لا تكتب رقم هاتف.", "Contact is by private message only; don't write a phone number."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
    }
    msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
}

// ====================================================================== service boards hub

@Composable
fun ServiceBoardsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    ScreenScaffold(tr("تابلوی خدمات", "لوحة الخدمات", "Service boards"), onBack) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(tr("شارژ و آب سرد", "الشحن والماء البارد", "Charging & cold water"), tab == 0, R.drawable.ic3d_electric_plug) { tab = 0 }
            Chip(tr("اسکان", "المبيت", "Host homes"), tab == 1, R.drawable.ic3d_house) { tab = 1 }
            Chip(tr("داوطلب", "متطوعون", "Volunteers"), tab == 2, R.drawable.ic3d_raising_hands) { tab = 2 }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tab) { 0 -> SpotsTab(app, nav); 1 -> HousingTab(app, nav); else -> VolunteersTab(app, nav) }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SpotsTab(app: AshganApplication, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by app.services.flow(MeshManager.SPOT).collectAsState(initial = emptyList())
    val vrows by app.services.flow(MeshManager.CONFIRM).collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    val votes = remember(vrows) { app.services.votes(vrows) }
    val me = remember { LocationHelper.lastKnown(context) }
    var ty by remember { mutableStateOf("charge") }
    var note by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    InfoBanner(tr("نقطه‌های شارژ گوشی و آب سرد را زائرها گزارش می‌کنند (۱۲ ساعت). با «هنوز هست» و «نیست» بقیه را کمک کنید؛ گزارشی که چند نفر رد کنند کم‌رنگ و بعد پنهان می‌شود.", "يبلّغ الزوار عن نقاط شحن الهاتف والماء البارد (١٢ ساعة). ساعد الآخرين بـ«ما زال موجودًا» و«غير موجود».", "Pilgrims report phone-charging and cold-water points (12 h). Help others with «Still there» / «Not there»; reports several people deny fade and then hide."), icon = R.drawable.ic3d_ice)
    AshCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Spot.TYPES.forEach { t -> Chip(spotLabel(t), ty == t, if (t == "charge") R.drawable.ic3d_electric_plug else R.drawable.ic3d_ice) { ty = t } } }
        Spacer(Modifier.height(6.dp))
        AshField(note, { note = it.take(160) }, tr("توضیح (نام موکب، عمود، …)", "وصف (اسم الموكب، العمود…)", "Note (mawkib name, pole, …)"), singleLine = true)
        GoldButton(tr("گزارش همین‌جا که هستم", "أبلغ عن مكاني الحالي", "Report where I am"), {
            scope.launch {
                val l = LocationHelper.current(context, 12_000)
                msg = if (l == null) tr("موقعیت GPS پیدا نشد.", "لم يُحدَّد الموقع.", "No GPS fix.") else if (l.latitude !in 29.0..37.5 || l.longitude !in 38.5..49.6) tr("فقط داخل عراق.", "داخل العراق فقط.", "Only inside Iraq.")
                else { app.services.postSpot(ty, note.trim(), l.latitude, l.longitude); note = ""; tr("ثبت شد ✓", "سُجِّل ✓", "Posted ✓") }
            }
        }, Modifier.fillMaxWidth().padding(top = 6.dp), icon = R.drawable.ic3d_round_pushpin)
        msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
    }
    val list = rows.filter { it.senderKeyId !in blocked && it.lat != null && it.lon != null }.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { r to it } }
        .map { (r, p) -> Triple(r, p, Confirm.state(votes, r.messageId, r.senderKeyId)) }.filter { it.third.first != Confirm.State.GONE }
        .sortedWith(compareBy({ it.third.first == Confirm.State.DISPUTED }, { if (me == null) 0.0 else Geo.distanceM(me.latitude, me.longitude, it.first.lat!!, it.first.lon!!) }))
    if (list.isEmpty()) EmptyState(R.drawable.ic3d_electric_plug, tr("گزارشی نیست", "لا بلاغات", "No reports"), tr("گزارش‌ها از گوشی به گوشی می‌رسند؛ کمی بعد دوباره نگاه کنید.", "تصل البلاغات من هاتف لآخر.", "Reports travel phone to phone; look again a little later."))
    list.forEach { (r, p, st) ->
        val faded = st.first == Confirm.State.DISPUTED
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(12.dp)) {
            IconText(if (p.optString("ty") == "charge") R.drawable.ic3d_electric_plug else R.drawable.ic3d_ice, spotLabel(p.optString("ty")) + (if (me != null) " • " + Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, r.lat!!, r.lon!!)) else ""),
                color = if (faded) Ash.Muted else Ash.Cream, fontWeight = FontWeight.Bold)
            Text(listOf(p.optString("note"), agoLabel(r.createdAtMs), confirmLabel(st.first), tr("بله ", "نعم ", "yes ") + n(st.second.first) + " / " + tr("نه ", "لا ", "no ") + n(st.second.second)).filter { it.isNotBlank() }.joinToString(" • "),
                color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GoldButton(tr("مسیر", "المسار", "Route"), { nav.go(Route.MapR(lat = r.lat, lon = r.lon, routeTo = true, label = spotLabel(p.optString("ty")))) })
                if (!r.isMine) {
                    GoldButton(tr("هنوز هست", "ما زال موجودًا", "Still there"), { scope.launch { app.services.confirm(r.messageId, true) } }, color = Ash.Elevated, textColor = Ash.Green)
                    GoldButton(tr("نیست", "غير موجود", "Not there"), { scope.launch { app.services.confirm(r.messageId, false) } }, color = Ash.Elevated, textColor = Ash.Red)
                }
            }
        }
    }
}

@Composable
private fun HousingTab(app: AshganApplication, nav: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by app.services.flow(MeshManager.HOUSING).collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    var filter by remember { mutableStateOf<String?>(null) }
    var form by remember { mutableStateOf(false) }
    var ty by remember { mutableStateOf("offer") }
    var fo by remember { mutableStateOf("any") }
    var beds by remember { mutableStateOf(2) }
    var area by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf(12) }
    var withLoc by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val me = MeshIdentity.senderKeyId
    InfoBanner(tr("میزبان‌های عراقی جای خواب پیشنهاد می‌دهند و زائرها نیازشان را می‌نویسند. تأییدنشده؛ نشانی دقیق را فقط در پیام خصوصی بدهید و تنها نروید. حداکثر ۲۴ ساعت.", "يعرض المضيفون العراقيون أماكن للمبيت ويكتب الزوار حاجتهم. غير موثَّق؛ أعطِ العنوان الدقيق برسالة خاصة فقط ولا تذهب وحدك. حتى ٢٤ ساعة.", "Iraqi hosts offer beds and pilgrims post what they need. Unverified; give the exact address only by private message and don't go alone. Up to 24 h."), Ash.Red, icon = R.drawable.ic3d_house)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip(tr("همه", "الكل", "All"), filter == null) { filter = null }
        listOf("men", "women", "family").forEach { f -> Chip(forLabel(f), filter == f) { filter = f } }
    }
    GoldButton(if (form) tr("بستن", "إغلاق", "Close") else tr("آگهی تازه", "إعلان جديد", "New post"), { form = !form }, Modifier.fillMaxWidth(), color = if (form) Ash.Elevated else Ash.Gold, textColor = if (form) Ash.Cream else DARK)
    if (form) AshCard(Modifier.fillMaxWidth().animateContentSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(tr("جای خواب دارم", "لدي مكان للمبيت", "I have beds"), ty == "offer", R.drawable.ic3d_house) { ty = "offer" }
            Chip(tr("جای خواب می‌خواهم", "أحتاج مكانًا للمبيت", "I need beds"), ty == "need", R.drawable.ic3d_bed) { ty = "need" }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Housing.FOR.forEach { f -> Chip(forLabel(f), fo == f) { fo = f } } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("تعداد نفر: ", "عدد الأشخاص: ", "People: "), color = Ash.Cream)
            GoldButton("−", { beds = (beds - 1).coerceAtLeast(1) }, color = Ash.Elevated, textColor = Ash.Cream)
            Text(n(beds), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            GoldButton("+", { beds = (beds + 1).coerceAtMost(200) }, color = Ash.Elevated, textColor = Ash.Cream)
        }
        AshField(area, { area = it.take(80) }, tr("محله یا نزدیک کدام عمود/حرم (بدون نشانی دقیق)", "الحي أو قرب أي عمود/مرقد (دون عنوان دقيق)", "Area or nearest pole/shrine (no exact address)"), singleLine = true)
        AshField(note, { note = it.take(200) }, tr("توضیح (حمام، غذا، ساعت ورود، …)", "وصف (حمّام، طعام، وقت الدخول…)", "Note (shower, food, check-in time, …)"))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(3, 6, 12, 24).forEach { h -> Chip(tr("تا ", "لمدة ", "for ") + n(h) + tr(" ساعت", " ساعة", " h"), hours == h) { hours = h } }
        }
        Chip(tr("موقعیت تقریبی من هم برود", "أرسل موقعي التقريبي", "Include my approximate position"), withLoc, R.drawable.ic3d_round_pushpin) { withLoc = !withLoc }
        GoldButton(tr("انتشار", "نشر", "Publish"), {
            scope.launch {
                var la: Double? = null; var lo: Double? = null
                if (withLoc) {
                    val l = LocationHelper.current(context, 12_000)
                    if (l == null || l.latitude !in 29.0..37.5 || l.longitude !in 38.5..49.6) { msg = tr("موقعیت داخل عراق پیدا نشد.", "لم يُحدَّد موقع داخل العراق.", "No position inside Iraq."); return@launch }
                    // ~300 m grid: approximate on purpose
                    la = Math.round(l.latitude * 400) / 400.0; lo = Math.round(l.longitude * 400) / 400.0
                }
                app.services.postHousing(ty, fo, beds, area.trim(), note.trim(), hours, la, lo)
                form = false; area = ""; note = ""; msg = tr("منتشر شد ✓", "نُشر ✓", "Published ✓")
            }
        }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = area.trim().length >= 2)
    }
    msg?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }
    val now = System.currentTimeMillis()
    val list = rows.filter { it.senderKeyId !in blocked }.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { r to it } }
        .filter { (_, p) -> Housing.live(p, now) && Housing.matches(p, filter) }.sortedWith(compareBy({ it.second.optString("ty") != "offer" }, { it.second.optLong("until") }))
    if (list.isEmpty()) EmptyState(R.drawable.ic3d_house, tr("آگهی‌ای نیست", "لا إعلانات", "No posts"), tr("آگهی‌ها از گوشی به گوشی می‌رسند؛ کمی بعد دوباره نگاه کنید.", "تصل الإعلانات من هاتف لآخر.", "Posts travel phone to phone; look again a little later."))
    list.forEach { (r, p) ->
        AshCard(Modifier.fillMaxWidth()) {
            IconText(if (p.optString("ty") == "offer") R.drawable.ic3d_house else R.drawable.ic3d_bed,
                (if (p.optString("ty") == "offer") tr("جای خواب برای ", "مبيت لـ ", "Beds for ") else tr("نیاز به جای خواب برای ", "بحاجة لمبيت لـ ", "Needs beds for ")) + n(p.optInt("bd")) + tr(" نفر • ", " • ", " • ") + forLabel(p.optString("fo")),
                color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            Text(p.optString("ar"), color = Ash.Cream)
            p.optString("note").takeIf { it.isNotBlank() }?.let { Text(it, color = Ash.Cream, style = MaterialTheme.typography.bodySmall) }
            Text(r.senderName.ifBlank { r.senderLabel } + " • " + agoLabel(r.createdAtMs) + tr(" • تا ", " • حتى ", " • until ") + timeFa(p.optLong("until")) + " • " + tr("تأییدنشده", "غير موثَّق", "unverified"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r.lat != null && r.lon != null) GoldButton(tr("نقشه", "الخريطة", "Map"), { nav.go(Route.MapR(lat = r.lat, lon = r.lon, label = p.optString("ar"))) }, color = Ash.Elevated, textColor = Ash.Cream)
                if (r.senderKeyId != me) PrivateMessageButton(nav, r.senderKeyId)
            }
            if (r.senderKeyId != me) ReportBlockBar(app, ir.ashganharam.app.core.abuse.Abuse.TargetType.SENDER, r.senderKeyId, r.senderKeyId, r.senderName.ifBlank { r.senderLabel })
        }
    }
}

@Composable
private fun VolunteersTab(app: AshganApplication, nav: Navigator) {
    val context = LocalContext.current
    val rows by app.services.flow(MeshManager.VOLUNTEER).collectAsState(initial = emptyList())
    val mawkibs by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    val me = remember { LocationHelper.lastKnown(context) }
    val myKey = MeshIdentity.senderKeyId
    InfoBanner(tr("موکب‌ها و هیئت‌ها اینجا داوطلب می‌خواهند. اگر در تنظیمات «امدادگر» یا «داوطلب» هستید، آگهی‌های تا ۵ کیلومتری اعلان می‌شوند. تماس فقط با پیام خصوصی.", "تطلب المواكب هنا متطوعين. إن كنت «مسعفًا» أو «متطوعًا» في الإعدادات تصلك إشعارات الإعلانات حتى ٥ كم. التواصل برسالة خاصة فقط.", "Mawkibs ask for volunteers here. If you're a medic or helper in Settings, notices within 5 km notify you. Contact by private message only."), icon = R.drawable.ic3d_raising_hands)
    AshCard(Modifier.fillMaxWidth()) {
        Text(tr("آگهی بدون موکب ثبت‌شده (با موقعیت فعلی). صاحبان موکب از صفحهٔ موکب خود آگهی می‌دهند.", "إعلان دون موكب مسجَّل (بموقعك الحالي). يعلن أصحاب المواكب من صفحة موكبهم.", "A notice without a registered mawkib (with your current position). Mawkib owners post from their mawkib's page."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        VolunteerForm(app, null)
    }
    val now = System.currentTimeMillis()
    val list = rows.filter { it.senderKeyId !in blocked }.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { r to it } }
        .filter { (_, p) -> p.optLong("until") > now }
        .sortedBy { (r, _) -> if (me == null || r.lat == null || r.lon == null) Double.MAX_VALUE else Geo.distanceM(me.latitude, me.longitude, r.lat, r.lon) }
    if (list.isEmpty()) EmptyState(R.drawable.ic3d_raising_hands, tr("آگهی‌ای نیست", "لا إعلانات", "No notices"), tr("آگهی‌ها از گوشی به گوشی می‌رسند.", "تصل الإعلانات من هاتف لآخر.", "Notices travel phone to phone."))
    list.forEach { (r, p) ->
        val mk = p.optString("mid").takeIf { it.isNotBlank() }?.let { id -> mawkibs.firstOrNull { it.id == id && it.ownerKeyId == r.senderKeyId } }
        AshCard(Modifier.fillMaxWidth()) {
            IconText(R.drawable.ic3d_raising_hands, p.optString("ti"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            p.optString("d").takeIf { it.isNotBlank() }?.let { Text(it, color = Ash.Cream, style = MaterialTheme.typography.bodySmall) }
            val sk = VolunteerNeed.skills(p)
            if (sk.isNotEmpty()) Text(sk.joinToString(tr("، ", "، ", ", ")) { skillLabel(it) }, color = Ash.Cream, style = MaterialTheme.typography.labelMedium)
            Text(listOfNotNull(mk?.name, r.senderName.ifBlank { r.senderLabel }, agoLabel(r.createdAtMs), tr("تا ", "حتى ", "until ") + timeFa(p.optLong("until")),
                if (me != null && r.lat != null && r.lon != null) Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, r.lat, r.lon)) else null).joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mk != null) GoldButton(tr("صفحهٔ موکب", "صفحة الموكب", "Mawkib page"), { nav.go(Route.MawkibDetail(mk.id)) }, color = Ash.Elevated, textColor = Ash.Cream)
                else if (r.lat != null && r.lon != null) GoldButton(tr("مسیر", "المسار", "Route"), { nav.go(Route.MapR(lat = r.lat, lon = r.lon, routeTo = true, label = p.optString("ti"))) }, color = Ash.Elevated, textColor = Ash.Cream)
                if (r.senderKeyId != myKey) PrivateMessageButton(nav, r.senderKeyId)
            }
        }
    }
}

// ====================================================================== §2.29 «still here?» for OSM points (map sheet)

@Composable
fun OsmConfirmRow(app: AshganApplication, osmId: String) {
    val scope = rememberCoroutineScope()
    val target = remember(osmId) { Confirm.osmTarget(osmId) }
    val vrows by app.services.flow(MeshManager.CONFIRM).collectAsState(initial = emptyList())
    val st = remember(vrows, target) { Confirm.state(app.services.votes(vrows.filter { it.refId == target }), target) }
    var voted by remember(osmId) { mutableStateOf<Boolean?>(null) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(tr("هنوز اینجاست؟ ", "ما زال هنا؟ ", "Still here? ") + confirmLabel(st.first) + " (" + tr("بله ", "نعم ", "yes ") + n(st.second.first) + " / " + tr("نه ", "لا ", "no ") + n(st.second.second) + ")",
            color = when (st.first) { Confirm.State.CONFIRMED -> Ash.Green; Confirm.State.GONE, Confirm.State.DISPUTED -> Ash.Red; else -> Ash.Muted }, style = MaterialTheme.typography.labelSmall)
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GoldButton(tr("بله، هست", "نعم، موجود", "Yes, it's here"), { scope.launch { app.services.confirm(target, true); voted = true } }, color = if (voted == true) Ash.Gold else Ash.Elevated, textColor = if (voted == true) DARK else Ash.Green)
            GoldButton(tr("نه، نیست", "لا، غير موجود", "No, it's gone"), { scope.launch { app.services.confirm(target, false); voted = false } }, color = if (voted == false) Ash.Gold else Ash.Elevated, textColor = if (voted == false) DARK else Ash.Red)
        }
    }
}
