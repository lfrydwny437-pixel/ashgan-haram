package ir.ashganharam.app.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.caravan.*
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.mesh.CaravanService
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun d(v: Any) = Geo.faDigits(v.toString())

/** Label of a one-tap member status (§2.14). */
fun memberStatusLabel(code: String): String = when (code) {
    "haram" -> tr("در حرم", "في الحرم", "At the shrine")
    "mawkib" -> tr("در موکب", "في الموكب", "At a mawkib")
    "rest" -> tr("استراحت", "استراحة", "Resting")
    "walk" -> tr("در مسیر", "في الطريق", "Walking")
    "help" -> tr("نیاز به کمک", "يحتاج مساعدة", "Needs help")
    else -> code
}

/** Fluent 3D icon of a one-tap member status. */
fun memberStatusIcon(code: String): Int = when (code) {
    "haram" -> ir.ashganharam.app.R.drawable.ic3d_mosque
    "mawkib" -> ir.ashganharam.app.R.drawable.ic3d_tent
    "rest" -> ir.ashganharam.app.R.drawable.ic3d_bed
    "walk" -> ir.ashganharam.app.R.drawable.ic3d_person_walking
    "help" -> ir.ashganharam.app.R.drawable.ic3d_sos_button
    else -> ir.ashganharam.app.R.drawable.ic3d_information
}

fun roleLabel(role: String?): String = when (role) {
    Roles.DEPUTY -> tr("معاون", "النائب", "Deputy")
    Roles.SISTERS -> tr("مسئول خواهران", "مسؤولة الأخوات", "Sisters' guide")
    else -> tr("عضو", "عضو", "Member")
}

private fun dayKey(offsetDays: Int): String {
    val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offsetDays) }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Ash.Gold else Ash.Surface).pressable(onClick, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(text, color = if (on) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium)
    }
}

/** Caravan tools (roadmap §2 features 9–15): status, day plan, polls, roles and end-of-day report. */
@Composable
fun CaravanToolsScreen(app: AshganApplication, groupId: String, nav: Navigator, onBack: () -> Unit) {
    val list by app.caravan.caravans.collectAsState(initial = emptyList())
    val c = list.firstOrNull { it.groupId == groupId }
    val rowsFlow = remember(groupId) { app.caravan.rowsFlow(groupId) }
    val rows by rowsFlow.collectAsState(initial = emptyList())
    val ver by app.caravan.extrasVersion.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }
    ScreenScaffold(c?.name?.let { tr("ابزار کاروان — ", "أدوات القافلة — ", "Caravan tools — ") + it } ?: tr("ابزار کاروان", "أدوات القافلة", "Caravan tools"), onBack) {
        if (c == null || c.status != "active") { EmptyState(R.drawable.ic3d_busts_in_silhouette, tr("این کاروان فعال نیست", "هذه القافلة غير نشطة", "This caravan is not active"), ""); return@ScreenScaffold }
        val me = MeshIdentity.senderKeyId
        val roles = remember(ver, groupId) { app.caravan.roles(groupId) }
        val manager = remember(ver, c) { app.caravan.canManage(c) }
        val tabs = buildList {
            add(tr("وضعیت", "الحالة", "Status")); add(tr("برنامه", "البرنامج", "Plan")); add(tr("نظرسنجی", "استطلاع", "Polls"))
            add(tr("نقش‌ها", "الأدوار", "Roles")); add(tr("خانواده", "العائلة", "Family")); add(tr("نقطه‌ها", "النقاط", "Pins")); if (manager) add(tr("گزارش روز", "تقرير اليوم", "Day report"))
        }
        if (tab >= tabs.size) tab = 0
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, t -> Chip(t, tab == i) { tab = i } }
        }
        AnimatedContent(tab, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "ctools", modifier = Modifier.weight(1f)) { t ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (t) {
                    0 -> StatusTab(app, c, rows, me)
                    1 -> ScheduleTab(app, c, manager, ver)
                    2 -> PollsTab(app, c, rows, me, manager)
                    3 -> RolesTab(app, c, roles, me)
                    4 -> FamilyTab(app, c, rows, nav)
                    5 -> PinsTab(app, c, nav, ver)
                    else -> DayReportTab(app, c, rows, nav)
                }
            }
        }
    }
}

@Composable
private fun StatusTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, rows: List<ir.ashganharam.app.mesh.MeshMessageEntity>, me: String) {
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick = System.currentTimeMillis() } }
    val st = remember(rows, tick) { app.caravan.statuses(rows, System.currentTimeMillis()) }
    var sent by remember { mutableStateOf<String?>(null) }
    AshCard {
        Text(tr("وضعیت من (برای همهٔ اعضا)", "حالتي (لكل الأعضاء)", "My status (for every member)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
        Text(tr("با یک لمس؛ رمزنگاری‌شده و تا ۱۲ ساعت. مسافت امروز شما (اگر ردپا روشن باشد) هم فرستاده می‌شود.", "بلمسة؛ مشفّرة وحتى ١٢ ساعة. وتُرسل مسافة اليوم إن كان الأثر مفعّلًا.", "One tap; encrypted, up to 12 h. Today's distance (if the track is on) goes with it."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(6.dp))
        val mine = st[me]?.code
        MemberStatus.CODES.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { code ->
                    val on = mine == code
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) (if (code == "help") Ash.Red else Ash.Gold) else Ash.Surface)
                        .pressable({
                            scope.launch {
                                val km = ir.ashganharam.app.core.walk.Track.distanceM(app.walk.todayPoints()).takeIf { it > 50 }?.div(1000.0)
                                app.caravan.sendStatus(c.groupId, code, km); sent = tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓")
                            }
                        }, RoundedCornerShape(14.dp)).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        IconText(memberStatusIcon(code), memberStatusLabel(code), color = if (on) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium, iconSize = 18.dp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        sent?.let { Text(it, color = Ash.Green, style = MaterialTheme.typography.labelSmall) }
    }
    val members = remember(c) { app.caravan.members(c).filter { !it.removed } }
    AshCard {
        Text(tr("وضعیت اعضا", "حالة الأعضاء", "Members' status"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
        members.sortedBy { if (st[it.key]?.code == "help") 0 else if (st[it.key] == null) 2 else 1 }.forEach { m ->
            val s = st[m.key]
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).animateContentSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(when (s?.code) { null -> Ash.Muted; "help" -> Ash.Red; else -> Ash.Green }))
                Spacer(Modifier.width(8.dp))
                Text(m.name.ifBlank { MeshIdentity.fingerprintOf(m.key).take(4) } + if (m.key == me) tr(" (شما)", " (أنت)", " (you)") else "", color = Ash.Cream, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    if (s != null) IconText(memberStatusIcon(s.code), memberStatusLabel(s.code), color = if (s.code == "help") Ash.Red else Ash.Cream, style = MaterialTheme.typography.labelMedium, iconSize = 18.dp)
                    else Text(tr("بدون وضعیت", "بلا حالة", "No status"), color = Ash.Cream, style = MaterialTheme.typography.labelMedium)
                    s?.let { Text(agoLabel(it.atMs) + (it.km?.let { k -> " • " + Geo.formatDistance(k * 1000) } ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
    }
}

@Composable
private fun ScheduleTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, manager: Boolean, ver: Int) {
    val scope = rememberCoroutineScope()
    val plan = remember(ver, c.groupId) { app.caravan.schedule(c.groupId) }
    val today = dayKey(0); val tomorrow = dayKey(1)
    AshCard {
        Text(tr("برنامهٔ روزانهٔ کاروان", "برنامج القافلة اليومي", "Caravan day plan"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
        if (plan == null || plan.items.isEmpty()) Text(tr("هنوز برنامه‌ای نرسیده است.", "لم يصل برنامج بعد.", "No plan has arrived yet."), color = Ash.Muted)
        else {
            Text((if (plan.day == today) tr("امروز", "اليوم", "Today") else if (plan.day == tomorrow) tr("فردا", "غدًا", "Tomorrow") else d(plan.day)) +
                tr(" • یادآوری ۱۰ دقیقه پیش از هر مورد", " • تذكير قبل ١٠ دقائق من كل بند", " • reminder 10 min before each item"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            val now = System.currentTimeMillis()
            val upcoming = remember(plan) { Schedule.reminders(plan, now).map { it.second }.toSet() }
            plan.items.forEach { i ->
                val ahead = i in upcoming
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (ahead) Ash.Gold else Ash.Surface).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Text(d("%02d:%02d".format(i.h, i.m)), color = if (ahead) Color(0xFF1A1206) else Ash.Muted, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(i.text, color = if (ahead) Ash.Cream else Ash.Muted, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (manager) {
        var text by remember(plan) { mutableStateOf(plan?.items?.joinToString("\n") { "%02d:%02d %s".format(it.h, it.m, it.text) }.orEmpty()) }
        var day by remember { mutableStateOf(today) }
        var msg by remember { mutableStateOf<String?>(null) }
        val parsed = remember(text) { Schedule.parse(text) }
        AshCard {
            Text(tr("فرستادن برنامه (مدیر یا معاون)", "إرسال البرنامج (القائد أو النائب)", "Send a plan (leader or deputy)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(tr("امروز", "اليوم", "Today"), day == today) { day = today }
                Chip(tr("فردا", "غدًا", "Tomorrow"), day == tomorrow) { day = tomorrow }
            }
            AshField(text, { text = it.take(2000) }, tr("هر خط یک مورد، مثلاً:\n۰۵:۰۰ حرکت\n۱۲:۳۰ ناهار موکب", "بند في كل سطر، مثلًا:\n05:00 الحركة\n12:30 غداء الموكب", "One item per line, e.g.:\n05:00 Depart\n12:30 Lunch at the mawkib"))
            Text(d(parsed.size) + tr(" مورد معتبر", " بند صالح", " valid items"), color = if (parsed.isEmpty()) Ash.Muted else Ash.Green, style = MaterialTheme.typography.labelSmall)
            GoldButton(tr("ارسال برای همهٔ اعضا", "أرسل لجميع الأعضاء", "Send to every member"), {
                scope.launch {
                    val ok = app.caravan.sendSchedule(c.groupId, Schedule.Plan(day, parsed, System.currentTimeMillis()))
                    msg = if (ok) tr("فرستاده شد؛ گوشی هر عضو یادآوری می‌کند.", "أُرسل؛ سيذكّر هاتف كل عضو.", "Sent; each member's phone will remind them.") else tr("کلید کاروان هنوز نرسیده یا اجازه ندارید.", "لم يصل المفتاح أو لا صلاحية.", "No caravan key yet, or not allowed.")
                }
            }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = parsed.isNotEmpty())
            msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun PollsTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, rows: List<ir.ashganharam.app.mesh.MeshMessageEntity>, me: String, manager: Boolean) {
    val scope = rememberCoroutineScope()
    val (polls, votes) = remember(rows) { app.caravan.polls(rows) }
    val members = remember(c) { app.caravan.members(c).filter { !it.removed }.map { it.key }.toSet() + me }
    if (manager) {
        var q by remember { mutableStateOf("") }
        val opts = remember { mutableStateListOf("", "") }
        var msg by remember { mutableStateOf<String?>(null) }
        AshCard(Modifier.animateContentSize()) {
            Text(tr("نظرسنجی تازه", "استطلاع جديد", "New poll"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            AshField(q, { q = it.take(120) }, tr("پرسش", "السؤال", "Question"), singleLine = true)
            opts.forEachIndexed { i, o -> Spacer(Modifier.height(4.dp)); AshField(o, { opts[i] = it.take(60) }, tr("گزینهٔ ", "الخيار ", "Option ") + d(i + 1), singleLine = true) }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (opts.size < 6) Chip("+ " + tr("گزینه", "خيار", "option"), false) { opts.add("") }
                if (opts.size > 2) Chip("− " + tr("گزینه", "خيار", "option"), false) { opts.removeAt(opts.lastIndex) }
            }
            val ok = q.isNotBlank() && opts.count { it.isNotBlank() } >= 2
            GoldButton(tr("ارسال نظرسنجی", "إرسال الاستطلاع", "Send poll"), {
                scope.launch {
                    msg = if (app.caravan.createPoll(c.groupId, q, opts.toList())) { q = ""; opts.clear(); opts.add(""); opts.add(""); tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓") }
                    else tr("فرستاده نشد (کلید کاروان یا اجازه).", "لم يُرسل (المفتاح أو الصلاحية).", "Not sent (caravan key or permission).")
                }
            }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = ok)
            msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
        }
    }
    val shown = polls.filter { app.caravan.canManage(c, it.by) }
    if (shown.isEmpty()) EmptyState(R.drawable.ic3d_ballot_box_with_ballot, tr("نظرسنجی‌ای نیست", "لا استطلاعات", "No polls"), tr("مدیر یا معاون کاروان نظرسنجی می‌فرستد؛ هر عضو یک رأی دارد و آخرین رأی هر کس شمرده می‌شود.", "يرسل القائد أو النائب الاستطلاع؛ لكل عضو صوت واحد ويُحتسب آخر صوت.", "The leader or deputy sends polls; one vote per member, their latest counts."))
    shown.forEach { p ->
        val tally = Polls.tally(p, votes, members)
        val total = tally.sum().coerceAtLeast(1)
        val my = Polls.myVote(p, votes, me)
        AshCard {
            Text(p.question, color = Ash.Cream, fontWeight = FontWeight.Bold)
            Text(agoLabel(p.atMs) + " • " + d(tally.sum()) + tr(" رأی", " صوت", " votes"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            p.options.forEachIndexed { i, o ->
                val frac by animateFloatAsState(tally[i].toFloat() / total, tween(500), label = "poll")
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Ash.Surface)
                    .pressable({ scope.launch { app.caravan.vote(c.groupId, p.id, i) } }, RoundedCornerShape(12.dp))) {
                    Box(Modifier.fillMaxWidth(frac).height(40.dp).background(if (my == i) Ash.Gold.copy(alpha = 0.55f) else Ash.Gold.copy(alpha = 0.2f)))
                    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((if (my == i) "✓ " else "") + o, color = Ash.Cream, modifier = Modifier.weight(1f))
                        Text(d(tally[i]), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RolesTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, roles: Map<String, String>, me: String) {
    val scope = rememberCoroutineScope()
    val members = remember(c) { app.caravan.members(c).filter { !it.removed && it.key != c.leaderKeyId } }
    val draft = remember(roles) { mutableStateMapOf<String, String>().also { it.putAll(roles) } }
    var msg by remember { mutableStateOf<String?>(null) }
    InfoBanner(tr("معاون همهٔ کارهای کنترلی (حضور و غیاب، بررسی سلامت، محل قرار، برنامه و نظرسنجی) را انجام می‌دهد اگر مدیر در دسترس نباشد. حذف عضو و تعویض کلید فقط با مدیر است.",
        "النائب يقوم بكل أعمال التحكم (التفقد، فحص السلامة، مكان اللقاء، البرنامج والاستطلاع) إن غاب القائد. الإزالة وتغيير المفتاح للقائد فقط.",
        "The deputy can run every control action (roll call, wellness check, meeting point, plan, polls) when the leader is away. Removing members and rotating the key stay with the leader."))
    AshCard {
        Text(tr("مدیر: ", "القائد: ", "Leader: ") + (app.caravan.members(c).firstOrNull { it.key == c.leaderKeyId }?.name?.ifBlank { null } ?: MeshIdentity.fingerprintOf(c.leaderKeyId).take(4)) + if (c.isLeader) tr(" (شما)", " (أنت)", " (you)") else "",
            color = Ash.GoldLight, fontWeight = FontWeight.Bold)
        members.forEach { m ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(m.name.ifBlank { MeshIdentity.fingerprintOf(m.key).take(4) } + if (m.key == me) tr(" (شما)", " (أنت)", " (you)") else "", color = Ash.Cream)
                if (c.isLeader) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf<String?>(null, Roles.DEPUTY, Roles.SISTERS).forEach { r ->
                        Chip(roleLabel(r), draft[m.key] == r) { if (r == null) draft.remove(m.key) else draft[m.key] = r }
                    }
                } else Text(roleLabel(roles[m.key]), color = if (roles[m.key] != null) Ash.Gold else Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (c.isLeader) {
            GoldButton(tr("ذخیره و ارسال نقش‌ها", "حفظ وإرسال الأدوار", "Save and send roles"), {
                scope.launch { msg = if (app.caravan.setRoles(c.groupId, draft.toMap())) tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓") else tr("کلید کاروان هنوز نرسیده است.", "لم يصل مفتاح القافلة بعد.", "The caravan key has not arrived yet.") }
            }, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = draft.toMap() != roles)
            msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun DayReportTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, rows: List<ir.ashganharam.app.mesh.MeshMessageEntity>, nav: Navigator) {
    val context = LocalContext.current
    var locs by remember { mutableStateOf<List<CaravanService.MemberLocation>>(emptyList()) }
    LaunchedEffect(rows.size) { locs = app.caravan.memberLocations().filter { it.groupId == c.groupId } }
    val now = System.currentTimeMillis()
    val summary = remember(rows, locs) {
        val st = app.caravan.statuses(rows, now)
        val rc = app.caravan.rollCallStatus(rows)?.takeIf { now - it.second < 24L * 60 * 60 * 1000 }
        val me = MeshIdentity.senderKeyId
        val myKm = ir.ashganharam.app.core.walk.Track.distanceM(app.walk.todayPoints(now)) / 1000.0
        DayReport.build(app.caravan.members(c).filter { !it.removed }.map { m ->
            val loc = locs.firstOrNull { it.key == m.key }
            val seen = if (m.key == me) now else listOfNotNull(rows.filter { it.senderKeyId == m.key && !it.isMine }.maxOfOrNull { it.createdAtMs }, loc?.atMs).maxOrNull()
            DayReport.Line(m.key, m.name.ifBlank { MeshIdentity.fingerprintOf(m.key).take(4) }, seen, loc?.lat, loc?.lon, st[m.key]?.code,
                if (m.key == me) myKm.takeIf { it > 0.05 } else st[m.key]?.km, rc?.let { r -> m.key == me || m.key in r.third })
        }, now)
    }
    val text = remember(summary) { DayReport.text(summary, c.name + " — " + d(dayKey(0)), { timeFa(it) }, { Geo.formatDistance(it * 1000) }, MemberStatus.CODES.associateWith { memberStatusLabel(it) }) }
    AshCard {
        Text(tr("گزارش پایان روز", "تقرير نهاية اليوم", "End-of-day report"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
        Text(d(summary.lines.size) + tr(" عضو • ", " عضو • ", " members • ") + d(summary.absent.size) + tr(" بی‌خبر بیش از ۳ ساعت", " بلا خبر أكثر من ٣ ساعات", " not heard from in 3 h"), color = if (summary.absent.isEmpty()) Ash.Green else Ash.Red)
        summary.lines.forEach { l ->
            val absent = l in summary.absent
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (absent) Ash.Red else Ash.Green))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.name, color = Ash.Cream)
                    Text(listOfNotNull(l.km?.let { Geo.formatDistance(it * 1000) }, l.status?.let { memberStatusLabel(it) },
                        l.presentAtRollCall?.let { if (it) tr("حاضر در حضور و غیاب", "حاضر في التفقد", "present at roll call") else tr("غایب در حضور و غیاب", "غائب في التفقد", "absent at roll call") },
                        l.lastSeenMs?.let { tr("آخرین خبر ", "آخر خبر ", "last heard ") + agoLabel(it) } ?: tr("بی‌خبر", "بلا خبر", "never heard")).joinToString(" • "),
                        color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
                if (l.lastLat != null && l.lastLon != null) Icon3D(ir.ashganharam.app.R.drawable.ic3d_round_pushpin, 34.dp, Modifier.clip(RoundedCornerShape(8.dp)).pressable({ nav.go(Route.MapR(lat = l.lastLat, lon = l.lastLon, routeTo = true, label = l.name)) }, RoundedCornerShape(8.dp)).padding(6.dp))
            }
        }
        GoldButton(tr("اشتراک گزارش (متن)", "مشاركة التقرير (نص)", "Share the report (text)"), {
            runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }, Modifier.fillMaxWidth().padding(top = 8.dp), color = Ash.Elevated, textColor = Ash.GoldLight)
    }
    InfoBanner(tr("از داده‌های همین گوشی ساخته می‌شود: موقعیت‌ها، وضعیت‌ها، حضور و غیاب امروز و مسافتی که اعضا با وضعیت خود فرستاده‌اند.", "يُبنى من بيانات هذا الهاتف: المواقع والحالات وتفقد اليوم والمسافات المرسلة مع الحالة.", "Built from what this phone has: positions, statuses, today's roll call and distances members sent with their status."))
}

/** §2.12 Family subgroup: separate view with messages and positions only family members can read. */
@Composable
private fun FamilyTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, rows: List<ir.ashganharam.app.mesh.MeshMessageEntity>, nav: Navigator) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val ver by app.caravan.extrasVersion.collectAsState()
    val fams = remember(ver, c.groupId) { app.caravan.families(c.groupId) }
    var sel by remember(fams) { mutableStateOf(fams.firstOrNull()?.fid) }
    var newName by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    InfoBanner(tr("زیرگروه خانواده: پیام و موقعیت فقط بین اعضای خانواده. کلید آن از کلید کاروان و یک رمز جداگانه ساخته می‌شود؛ بقیهٔ اعضای کاروان آن را رله می‌کنند ولی نمی‌خوانند.", "مجموعة العائلة: الرسائل والمواقع بين أفرادها فقط. مفتاحها من مفتاح القافلة وسر منفصل؛ يمررها بقية الأعضاء دون قراءتها.", "Family subgroup: messages and positions only among family members. Its key comes from the caravan key plus a separate secret; other caravan members relay but cannot read it."))
    if (fams.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { fams.forEach { f -> Chip(f.name, sel == f.fid) { sel = f.fid } } }
    val f = fams.firstOrNull { it.fid == sel }
    if (f != null) {
        val list = remember(rows, f) { app.caravan.familyMessages(c, rows, f) }
        AshCard(Modifier.animateContentSize()) {
            IconText(ir.ashganharam.app.R.drawable.ic3d_people_hugging, f.name, color = Ash.GoldLight, fontWeight = FontWeight.Bold, iconSize = 24.dp)
            if (list.isEmpty()) Text(tr("هنوز پیامی در خانواده نیست.", "لا رسائل في العائلة بعد.", "No family messages yet."), color = Ash.Muted)
            list.takeLast(40).forEach { m ->
                Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (m.mine) Ash.Elevated else Ash.Surface).padding(10.dp)) {
                    Text(m.name + " • " + timeFa(m.atMs), color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall)
                    m.text?.let { Text(it, color = Ash.Cream) }
                    if (m.lat != null && m.lon != null) IconText(ir.ashganharam.app.R.drawable.ic3d_round_pushpin, tr("موقعیت — مسیر پیاده", "الموقع — مسار المشي", "Position — walking route"), color = Ash.Gold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable({ nav.go(Route.MapR(lat = m.lat, lon = m.lon, routeTo = true, label = m.name)) }, RoundedCornerShape(8.dp)).padding(4.dp))
                }
            }
            var text by remember { mutableStateOf("") }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AshField(text, { text = it.take(500) }, tr("پیام برای خانواده...", "رسالة للعائلة...", "Message to the family..."), Modifier.weight(1f))
                GoldButton(tr("ارسال", "إرسال", "Send"), { val t = text.trim(); scope.launch { if (app.caravan.sendFamily(c.groupId, f, org.json.JSONObject().put("t", t))) text = "" else msg = tr("کلید کاروان هنوز نرسیده است.", "لم يصل مفتاح القافلة بعد.", "The caravan key has not arrived yet.") } }, enabled = text.isNotBlank())
            }
            GoldButton(tr("فرستادن موقعیت من فقط به خانواده", "أرسل موقعي للعائلة فقط", "Send my position to the family only"), {
                scope.launch {
                    val l = ir.ashganharam.app.core.LocationHelper.current(context, 12_000)
                    msg = if (l == null) tr("موقعیت GPS پیدا نشد.", "لم يُحدَّد موقع GPS.", "No GPS fix.")
                    else if (app.caravan.sendFamily(c.groupId, f, org.json.JSONObject().put("lat", l.latitude).put("lon", l.longitude))) tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓") else tr("کلید کاروان هنوز نرسیده است.", "لم يصل مفتاح القافلة بعد.", "The caravan key has not arrived yet.")
                }
            }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Elevated, textColor = Ash.GoldLight)
        }
        AshCard {
            Text(tr("دعوت عضو خانواده (حضوری)", "دعوة فرد من العائلة (حضوريًا)", "Invite a family member (in person)"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            val fcode = remember(f) { Family.code(f) }
            val qr = remember(fcode) { qrBitmap(fcode).asImageBitmap() }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(qr, "QR", modifier = Modifier.size(180.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(6.dp))
            }
            Text(tr("فقط به اعضای خانواده نشان دهید؛ آن‌ها باید عضو همین کاروان باشند و با «اسکن QR» یا چسباندن کد بپیوندند.", "اعرضه على أفراد العائلة فقط؛ يجب أن يكونوا في القافلة نفسها وينضموا بمسح QR أو لصق الرمز.", "Show it only to family members; they must be in this caravan and join by scanning or pasting the code."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GoldButton(tr("اشتراک کد", "مشاركة الرمز", "Share code"), { runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, fcode), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
                GoldButton(tr("خروج از خانواده", "مغادرة العائلة", "Leave family"), { app.caravan.leaveFamily(c.groupId, f.fid) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Cream)
            }
        }
    }
    AshCard {
        Text(tr("خانوادهٔ تازه یا پیوستن", "عائلة جديدة أو انضمام", "New family or join"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
        AshField(newName, { newName = it.take(40) }, tr("نام خانواده (مثلاً: خانوادهٔ احمدی)", "اسم العائلة", "Family name"), singleLine = true)
        GoldButton(tr("ساختن خانواده", "إنشاء عائلة", "Create family"), { val n = app.caravan.createFamily(c.groupId, newName); sel = n.fid; newName = "" }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = newName.isNotBlank())
        Spacer(Modifier.height(8.dp))
        AshField(code, { code = it.trim().take(200) }, tr("کد خانواده را بچسبانید", "الصق رمز العائلة", "Paste a family code"), singleLine = true)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GoldButton(tr("پیوستن", "انضمام", "Join"), { scope.launch { val j = app.caravan.joinFamily(code); msg = if (j == null) tr("کد نامعتبر است یا عضو این کاروان نیستید.", "رمز غير صالح أو لست في هذه القافلة.", "Invalid code, or you are not in this caravan.") else { sel = j.fid; code = ""; tr("پیوستید ✓", "انضممت ✓", "Joined ✓") } } }, Modifier.weight(1f), enabled = code.isNotBlank())
            GoldButton(tr("اسکن QR", "مسح QR", "Scan QR"), { nav.go(Route.QrScan) }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.GoldLight)
        }
    }
    msg?.let { InfoBanner(it) }
}


fun pinLabel(t: String) = when (t) {
    "tent" -> tr("خیمه / محل استراحت", "الخيمة / مكان الراحة", "Tent / rest place")
    "water" -> tr("آب", "ماء", "Water")
    "toilet" -> tr("سرویس بهداشتی", "حمّام", "Toilet")
    "food" -> tr("غذا", "طعام", "Food")
    "meet" -> tr("محل جمع شدن", "مكان التجمّع", "Gathering point")
    else -> tr("نقطه", "نقطة", "Point")
}
fun pinIcon(t: String) = when (t) {
    "tent" -> R.drawable.ic3d_tent; "water" -> R.drawable.ic3d_potable_water; "toilet" -> R.drawable.ic3d_restroom
    "food" -> R.drawable.ic3d_pot_of_food; "meet" -> R.drawable.ic3d_busts_in_silhouette; else -> R.drawable.ic3d_pushpin
}

/** §2.24 Shared caravan pins: every member can add; the author edits; author or manager deletes. Shown on every member's map. */
@Composable
private fun PinsTab(app: AshganApplication, c: ir.ashganharam.app.mesh.CaravanEntity, nav: Navigator, ver: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pins = remember(ver, c.groupId) { app.caravan.pins(c.groupId).sortedByDescending { it.atMs } }
    val me = MeshIdentity.senderKeyId
    val manager = remember(ver, c) { app.caravan.canManage(c) }
    var type by remember { mutableStateOf("tent") }
    var label by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    InfoBanner(tr("خیمه، آب، سرویس و… را یک بار ثبت کنید تا روی نقشهٔ همهٔ اعضا (رمزنگاری‌شده) نمایش داده شود.", "سجّل الخيمة والماء والحمّام… مرة لتظهر على خريطة كل الأعضاء (مشفّرة).", "Mark the tent, water, toilet… once and it shows on every member's map (encrypted)."))
    AshCard {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ir.ashganharam.app.core.caravan.CaravanPins.TYPES.forEach { t ->
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (type == t) Ash.Gold else Ash.Surface).pressable({ type = t }, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    IconText(pinIcon(t), pinLabel(t), color = if (type == t) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium, iconSize = 18.dp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        AshField(label, { label = it.take(60) }, tr("توضیح (مثلاً: خیمهٔ سبز پشت موکب)", "وصف (مثلًا: الخيمة الخضراء خلف الموكب)", "Note (e.g. green tent behind the mawkib)"), singleLine = true)
        GoldButton(tr("ثبت در همین‌جا که هستم", "سجّل حيث أنا", "Mark where I am"), {
            scope.launch {
                val l = ir.ashganharam.app.core.LocationHelper.current(context, 12_000)
                msg = if (l == null) tr("موقعیت GPS پیدا نشد.", "لم يُحدَّد الموقع.", "No GPS fix.")
                else if (l.latitude !in 29.0..37.5 || l.longitude !in 38.5..49.6) tr("فقط داخل عراق.", "داخل العراق فقط.", "Only inside Iraq.")
                else if (app.caravan.sharePin(c.groupId, type, label, l.latitude, l.longitude)) { label = ""; tr("ثبت و برای اعضا فرستاده شد ✓", "سُجّل وأُرسل للأعضاء ✓", "Saved and sent to members ✓") }
                else tr("کلید کاروان هنوز نرسیده است.", "لم يصل مفتاح القافلة بعد.", "The caravan key has not arrived yet.")
            }
        }, Modifier.fillMaxWidth().padding(top = 8.dp), icon = R.drawable.ic3d_round_pushpin)
        msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
    }
    if (pins.isEmpty()) Text(tr("هنوز نقطه‌ای ثبت نشده.", "لا نقاط بعد.", "No pins yet."), color = Ash.Muted)
    pins.forEach { p ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon3D(pinIcon(p.type), 34.dp); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(pinLabel(p.type) + (if (p.label.isNotBlank()) " — " + p.label else ""), color = Ash.Cream)
                Text((if (p.by == me) tr("ثبت من", "سجّلتُه", "mine") else MeshIdentity.fingerprintOf(p.by).take(4)) + " • " + agoLabel(p.atMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            Icon3D(R.drawable.ic3d_compass, 30.dp, Modifier.clip(RoundedCornerShape(8.dp)).pressable({ nav.go(Route.MapR(lat = p.lat, lon = p.lon, routeTo = true, label = pinLabel(p.type))) }, RoundedCornerShape(8.dp)).padding(4.dp))
            if (p.by == me || manager) Text("×", color = Ash.Muted, fontSize = 20.sp, modifier = Modifier.clip(RoundedCornerShape(50)).pressable({ scope.launch { app.caravan.sharePin(c.groupId, p.type, p.label, p.lat, p.lon, id = p.id, delete = true) } }, RoundedCornerShape(50)).padding(horizontal = 10.dp))
        }
    }
}
