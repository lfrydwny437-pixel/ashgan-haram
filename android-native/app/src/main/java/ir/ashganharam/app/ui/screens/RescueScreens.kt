package ir.ashganharam.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.rescue.*
import ir.ashganharam.app.mesh.MeshManager
import ir.ashganharam.app.mesh.RescueService
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun r(v: Any) = Geo.faDigits(v.toString())

/** Safety & rescue hub (roadmap §2, features 1–8). */
@Composable
fun RescueScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val medic by app.settings.flag(Keys.MEDIC_ROLE, false).collectAsState()
    val crowd by app.settings.flag(Keys.CROWD_SHARE, false).collectAsState()
    val fatigue by app.settings.flag(Keys.FATIGUE_ALERT, false).collectAsState()
    fun svc() { if (!app.settings.isOn(Keys.BG_SERVICE, true)) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) }; ir.ashganharam.app.service.WalkWatch.sync(context) }
    ScreenScaffold(tr("ایمنی و امداد", "السلامة والإغاثة", "Safety & rescue"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsGroup(tr("روی شبکه", "على الشبكة", "On the network"), 0) {
                SettingsRow(tr("اطلاعیهٔ کودک گمشده", "تنبيه طفل مفقود", "Lost-child alert"), tr("با اولویت SOS؛ یابنده به شما پیام خصوصی می‌دهد", "بأولوية SOS؛ يراسلك من يجده", "SOS priority; the finder messages you privately"), R.drawable.ic3d_baby) { nav.go(Route.LostChildR) }
                SettingsRow(tr("گزارش خطر مسیر", "بلاغات مخاطر الطريق", "Route hazards"), tr("مسیر بسته، آب‌گرفتگی، ازدحام؛ تأیید یا تکذیب دیگران", "طريق مغلق، غمر، ازدحام؛ تأكيد أو نفي الآخرين", "Closed road, flooding, crowding; others confirm or deny"), R.drawable.ic3d_warning) { nav.go(Route.Hazards) }
                SettingsRow(tr("ازدحام اطراف", "الازدحام حولك", "Crowding nearby"), tr("از تراکم گوشی‌ها؛ ناشناس", "من كثافة الهواتف؛ مجهول", "From phone density; anonymous"), R.drawable.ic3d_busts_in_silhouette) { nav.go(Route.CrowdR) }
                SettingsSwitch(tr("سهیم شدن ناشناس در نقشهٔ ازدحام", "المشاركة المجهولة في خريطة الازدحام", "Share anonymously for the crowd map"), tr("فقط تعداد همسایه‌ها و خانهٔ درشت ۱۵۰ متری، هر ۵ دقیقه", "عدد الجيران وخلية ١٥٠ م فقط، كل ٥ دقائق", "Only neighbour count and a coarse 150 m cell, every 5 min"), crowd, R.drawable.ic3d_bar_chart) { app.settings.setFlag(Keys.CROWD_SHARE, it); svc() }
                SettingsRow(tr("دسترس‌پذیری و کمک ویلچر", "إمكانية الوصول ومساعدة الكرسي", "Accessibility & wheelchair help"), tr("درخواست کمک از داوطلب‌ها، امانت و تعمیر ویلچر", "طلب مساعدة من المتطوعين، أمانات وتصليح الكراسي", "Ask volunteers for help; wheelchair lending & repair"), R.drawable.ic3d_manual_wheelchair) { nav.go(Route.AccessR) }
                SettingsRow(tr("تختهٔ ارتباط تصویری", "لوحة التواصل بالصور", "Picture board"), tr("نیاز با تصویر و متن بزرگ فارسی و عربی", "الحاجة بالصورة ونص كبير", "Show a need with a picture and big Persian/Arabic text"), R.drawable.ic3d_ear_with_hearing_aid) { nav.go(Route.Aac) }
                SettingsRow(tr("بررسی سلامت کاروان", "فحص سلامة القافلة", "Caravan wellness check"), tr("«حالتان خوب است؟» — برای مدیر", "«هل أنتم بخير؟» — للقائد", "«Are you OK?» — for the leader"), R.drawable.ic3d_clipboard) { nav.go(Route.Wellness) }
            }
            if (medic) {
                val (cards, now) = rememberSosCards(app)
                val me = remember(cards.size) { ir.ashganharam.app.core.LocationHelper.lastKnown(context) }
                val open = cards.filter { !it.view.isClosed && it.view.requesterKey != ir.ashganharam.app.mesh.MeshIdentity.senderKeyId }.associateBy { it.view.sosId }
                val sorted = MedicSort.sort(open.values.map { c -> MedicSort.Item(c.view.sosId, if (me != null && c.view.lat != null) Geo.distanceM(me.latitude, me.longitude, c.view.lat, c.view.lon!!) else null,
                    (now - c.view.openedAtMs) / 60_000, c.view.status is ir.ashganharam.app.core.sos.SosStatus.Claimed) })
                AshCard(borderColor = Ash.Red) {
                    Text(tr("درخواست‌های کمک — به ترتیب فاصله", "طلبات المساعدة — حسب المسافة", "Help requests — by distance"), color = Ash.Red, fontWeight = FontWeight.Bold)
                    if (sorted.isEmpty()) Text(tr("الان درخواست بازی نیست.", "لا طلبات مفتوحة الآن.", "No open requests right now."), color = Ash.Muted)
                    sorted.take(10).forEach { it2 -> val v = open[it2.id]!!.view
                        SettingsRow(v.requesterName.ifBlank { "SOS" }, listOfNotNull(it2.distanceM?.let { Geo.formatDistance(it) }, r(it2.ageMin) + tr(" دقیقه پیش", " دقيقة مضت", " min ago"),
                            if (it2.claimed) tr("کسی در راه است", "أحدهم في الطريق", "someone is on the way") else null).joinToString(" • "), R.drawable.ic3d_police_car_light) { nav.go(Route.Emergency) }
                    }
                }
            }
            SettingsGroup(tr("پزشکی", "طبي", "Medical"), 1) {
                SettingsSwitch(tr("من امدادگر/پزشک هستم", "أنا مسعف/طبيب", "I'm a medic / first-aider"), tr("SOSهای اطراف به ترتیب فاصله برایتان نشان داده می‌شود و نقش شما در شبکه اعلام می‌شود", "تظهر لك طلبات SOS حسب المسافة ويُعلن دورك", "Nearby SOS are sorted by distance for you and your role is announced"), medic, R.drawable.ic3d_medical_symbol) { app.settings.setFlag(Keys.MEDIC_ROLE, it); app.mesh.powerChanged() }
                SettingsRow(tr("تریاژ با پرسش‌نامهٔ علائم", "فرز بالأعراض", "Symptom triage"), tr("شدت حال و نزدیک‌ترین نقطهٔ درمانی", "شدة الحالة وأقرب نقطة علاج", "How serious, and the nearest medical point"), R.drawable.ic3d_hospital) { nav.go(Route.TriageR) }
                SettingsSwitch(tr("هشدار خستگی", "تنبيه الإرهاق", "Fatigue warning"), tr("مثلاً «۱۲ کیلومتر بدون استراحت»؛ با ردپا", "مثلًا «١٢ كم دون راحة»؛ مع الأثر", "E.g. «12 km without a rest»; needs the track"), fatigue, R.drawable.ic3d_sweat_droplets) { app.settings.setFlag(Keys.FATIGUE_ALERT, it); if (it) app.settings.setFlag(Keys.TRACK_RECORD, true); svc() }
                if (fatigue) {
                    var ageGroup by remember { mutableStateOf(app.health.getString("fatigue_age") ?: "") }
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(tr("سن (برای آستانهٔ هشدار؛ بیماری مزمن در پروفایل پزشکی آستانه را کم می‌کند)", "العمر (لعتبة التنبيه؛ المرض المزمن في الملف الطبي يخفضها)", "Age (sets the threshold; a chronic condition in the medical profile lowers it)"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                            listOf("" to tr("زیر ۵۰", "أقل من ٥٠", "Under 50"), "50" to tr("۵۰ تا ۶۴", "٥٠–٦٤", "50–64"), "65" to tr("۶۵ به بالا", "٦٥ فأكثر", "65+")).forEach { (k, l) ->
                                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (ageGroup == k) Ash.Gold else Ash.Surface).pressable({ ageGroup = k; app.health.putString("fatigue_age", k) }, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(l, color = if (ageGroup == k) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                        Text(tr("هشدار بعد از ", "تنبيه بعد ", "Warns after ") + r("%.0f".format(Fatigue.thresholdKm(ageGroup.toIntOrNull(), app.safety.medical.value.conditions.isNotBlank()))) + tr(" کیلومتر بدون استراحت ۱۵ دقیقه‌ای", " كم دون راحة ١٥ دقيقة", " km without a 15-minute rest"), color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                SettingsRow(tr("ثبت قند و فشار خون", "سجل السكر والضغط", "Blood sugar & pressure log"), tr("با نمودار برای نشان دادن به پزشک", "مع رسم بياني للطبيب", "With a chart to show a doctor"), R.drawable.ic3d_bar_chart) { nav.go(Route.Vitals) }
            }
        }
    }
}

@Composable
fun HazardsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hazards by app.rescue.flow(MeshManager.HAZARD).collectAsState(initial = emptyList())
    val votes by app.rescue.flow(MeshManager.HAZARD_VOTE).collectAsState(initial = emptyList())
    var type by remember { mutableStateOf("closed") }
    var note by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    val me = remember { ir.ashganharam.app.core.LocationHelper.lastKnown(context) }
    ScreenScaffold(tr("خطرهای مسیر", "مخاطر الطريق", "Route hazards"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("گزارش‌ها امضاشده‌اند و ۳ ساعت روی شبکه می‌مانند. تأیید دیگران اعتبار را بالا می‌برد و گزارش تکذیب‌شده محو می‌شود. با دقت گزارش دهید.", "البلاغات موقّعة وتبقى ٣ ساعات. تأكيد الآخرين يرفع المصداقية ويختفي المنفي.", "Reports are signed and live 3 hours. Confirmations raise credibility; denied reports fade. Report carefully."))
            AshCard {
                Text(tr("گزارش تازه از همین‌جا", "بلاغ جديد من هنا", "New report from here"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Hazard.TYPES.forEach { t -> Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (type == t) Ash.Gold else Ash.Surface).pressable({ type = t }, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(RescueService.hazardLabel(t), color = if (type == t) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelSmall) } }
                }
                AshField(note, { note = it.take(200) }, tr("توضیح کوتاه (اختیاری)", "وصف قصير (اختياري)", "Short note (optional)"))
                GoldButton(tr("ارسال گزارش", "إرسال البلاغ", "Send report"), {
                    scope.launch {
                        val l = withContext(Dispatchers.IO) { ir.ashganharam.app.core.LocationHelper.current(context, 10_000) }
                        if (l == null) { msg = tr("موقعیت پیدا نشد.", "لم يُحدد الموقع.", "No position."); return@launch }
                        if (!ir.ashganharam.app.core.IraqArea.contains(l.latitude, l.longitude)) { msg = tr("فقط داخل عراق.", "داخل العراق فقط.", "Inside Iraq only."); return@launch }
                        app.rescue.reportHazard(type, note.trim(), l.latitude, l.longitude); note = ""; msg = tr("فرستاده شد ✓", "أُرسل ✓", "Sent ✓")
                    }
                }, Modifier.fillMaxWidth().padding(top = 6.dp))
                msg?.let { Text(it, color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
            }
            hazards.forEach { h ->
                val p = runCatching { JSONObject(h.extra ?: "{}") }.getOrDefault(JSONObject())
                val vs = votes.filter { it.refId == h.messageId }.mapNotNull { v -> runCatching { JSONObject(v.extra ?: "{}") }.getOrNull()?.let { Hazard.Vote(v.senderKeyId, it.optBoolean("up"), v.createdAtMs) } }
                val (st, ud) = Hazard.state(h.senderKeyId, vs)
                if (st == Hazard.State.FADED) return@forEach
                AshCard(borderColor = when (st) { Hazard.State.CONFIRMED -> Ash.Red; Hazard.State.DISPUTED -> Ash.Border; else -> Ash.Gold.copy(alpha = 0.5f) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(if (p.optString("ty") == "flood") R.drawable.ic3d_water_wave else if (p.optString("ty") == "fire") R.drawable.ic3d_fire else R.drawable.ic3d_warning, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(RescueService.hazardLabel(p.optString("ty")), color = Ash.Cream, fontWeight = FontWeight.Bold)
                            Text(listOfNotNull(h.body.takeIf { it.isNotBlank() }, me?.let { m -> h.lat?.let { Geo.formatDistance(Geo.distanceM(m.latitude, m.longitude, it, h.lon!!)) } },
                                tr("تأیید ", "تأكيد ", "confirmed ") + r(ud.first) + " / " + tr("تکذیب ", "نفي ", "denied ") + r(ud.second)).joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        if (!h.isMine) {
                            GoldButton(tr("هنوز هست", "ما زال", "Still there"), { scope.launch { app.rescue.vote(h.messageId, true) } }, Modifier.weight(1f))
                            GoldButton(tr("دیگر نیست", "لم يعد", "Gone"), { scope.launch { app.rescue.vote(h.messageId, false) } }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                        }
                        if (h.lat != null) GoldButton(tr("نقشه", "الخريطة", "Map"), { nav.go(Route.MapR(lat = h.lat, lon = h.lon, label = RescueService.hazardLabel(p.optString("ty")))) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    }
                }
            }
        }
    }
}

@Composable
fun CrowdScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val rows by app.rescue.flow(MeshManager.CROWD).collectAsState(initial = emptyList())
    val now = System.currentTimeMillis()
    val cells = remember(rows) { Crowd.aggregate(rows.mapNotNull { e -> runCatching { JSONObject(e.extra ?: "{}") }.getOrNull()?.let { Crowd.Report(e.senderKeyId, it.optString("gh"), it.optInt("nb"), e.createdAtMs) } }, now) }
    val me = remember { ir.ashganharam.app.core.LocationHelper.lastKnown(context) }
    ScreenScaffold(tr("ازدحام اطراف", "الازدحام حولك", "Crowding nearby"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoBanner(tr("از گزارش ناشناس گوشی‌هایی که «سهیم شدن» را روشن کرده‌اند (۱۰ دقیقهٔ اخیر). تخمینی است؛ هر گوشی تعداد گوشی‌های نزدیک خودش را می‌شمارد.", "من بلاغات مجهولة للهواتف المشاركة (آخر ١٠ دقائق). تقديري.", "From anonymous reports of phones that opted in (last 10 minutes). An estimate."))
            if (cells.isEmpty()) EmptyState(R.drawable.ic3d_busts_in_silhouette, tr("گزارشی نرسیده", "لا بلاغات", "No reports yet"), tr("وقتی گوشی‌های اطراف سهیم شوند، اینجا دیده می‌شود.", "تظهر هنا عندما تشارك الهواتف القريبة.", "Appears when nearby phones share."))
            cells.forEach { c ->
                val col = when (c.level) { 3 -> Ash.Red; 2 -> Color(0xFFE08A3C); 1 -> Ash.Gold; else -> Ash.Green }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).pressable({ nav.go(Route.MapR(lat = c.lat, lon = c.lon)) }, RoundedCornerShape(16.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(col))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(when (c.level) { 3 -> tr("خیلی شلوغ", "مزدحم جدًا", "Very crowded"); 2 -> tr("شلوغ", "مزدحم", "Crowded"); 1 -> tr("متوسط", "متوسط", "Moderate"); else -> tr("خلوت", "هادئ", "Quiet") }, color = Ash.Cream, fontWeight = FontWeight.Bold)
                        Text(r(c.reporters) + tr(" گزارش • میانگین ", " بلاغ • متوسط ", " reports • avg ") + r("%.0f".format(c.avgNeighbours)) + tr(" گوشی نزدیک", " هاتف قريب", " nearby phones") +
                            (me?.let { " • " + Geo.formatDistance(Geo.distanceM(it.latitude, it.longitude, c.lat, c.lon)) } ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun TriageScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    var a by remember { mutableStateOf(Triage.Answers()) }
    val level = Triage.assess(a)
    val me = remember { ir.ashganharam.app.core.LocationHelper.lastKnown(context) }
    val clinics = remember(me) { me?.let { m -> app.content.servicePoints.filter { it.category == "medical" }.map { it to Geo.distanceM(m.latitude, m.longitude, it.lat, it.lon) }.sortedBy { it.second }.take(3) }.orEmpty() }
    @Composable fun Q(text: String, v: Boolean, set: (Boolean) -> Unit) = SettingsSwitch(text, null, v, null, set)
    ScreenScaffold(tr("تریاژ ساده", "فرز مبسّط", "Simple triage"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            InfoBanner(tr("این فقط کمک به تصمیم است، نه تشخیص پزشکی. در شک، کمک بخواهید.", "هذا مساعدة للقرار وليس تشخيصًا. عند الشك اطلب المساعدة.", "Decision help only, not a diagnosis. When in doubt, get help."), Ash.Red)
            SettingsGroup(tr("علائم خطر", "علامات الخطر", "Danger signs"), 0) {
                Q(tr("بیهوش است یا جواب نمی‌دهد", "فاقد الوعي أو لا يستجيب", "Unconscious or not responding"), a.unconscious) { a = a.copy(unconscious = it) }
                Q(tr("نفس‌تنگی شدید", "ضيق تنفس شديد", "Severe breathing trouble"), a.breathingTrouble) { a = a.copy(breathingTrouble = it) }
                Q(tr("درد قفسهٔ سینه", "ألم في الصدر", "Chest pain"), a.chestPain) { a = a.copy(chestPain = it) }
                Q(tr("خونریزی شدید", "نزيف شديد", "Heavy bleeding"), a.heavyBleeding) { a = a.copy(heavyBleeding = it) }
                Q(tr("گیجی یا حرف‌های نامفهوم", "ارتباك أو كلام غير مفهوم", "Confused or slurred speech"), a.confused) { a = a.copy(confused = it) }
                Q(tr("پوست داغ و خشک در گرما", "جلد ساخن وجاف في الحر", "Hot, dry skin in the heat"), a.hotDrySkin) { a = a.copy(hotDrySkin = it) }
            }
            SettingsGroup(tr("علائم دیگر", "أعراض أخرى", "Other signs"), 1) {
                Q(tr("نمی‌تواند بنوشد", "لا يستطيع الشرب", "Cannot drink"), a.cannotDrink) { a = a.copy(cannotDrink = it) }
                Q(tr("تب بالا", "حمى شديدة", "High fever"), a.highFever) { a = a.copy(highFever = it) }
                Q(tr("استفراغ یا اسهال", "قيء أو إسهال", "Vomiting or diarrhoea"), a.vomitingDiarrhoea) { a = a.copy(vomitingDiarrhoea = it) }
                Q(tr("درد قابل‌تحمل", "ألم محتمل", "Bearable pain"), a.pain) { a = a.copy(pain = it) }
            }
            val (title, col) = when (level) {
                Triage.Level.EMERGENCY -> tr("اورژانس — فوراً کمک بخواهید", "طوارئ — اطلب المساعدة فورًا", "Emergency — get help now") to Ash.Red
                Triage.Level.URGENT -> tr("فوری — همین حالا به درمانگاه بروید", "عاجل — اذهب للمستوصف الآن", "Urgent — go to a clinic now") to Color(0xFFE08A3C)
                Triage.Level.CLINIC -> tr("به درمانگاه یا موکب پزشکی سر بزنید", "راجع مستوصفًا أو موكبًا طبيًا", "Visit a clinic or medical mawkib") to Ash.Gold
                Triage.Level.SELF_CARE -> tr("مراقبت ساده؛ اگر بدتر شد دوباره بسنجید", "رعاية بسيطة؛ أعد التقييم إن ساءت", "Self-care; reassess if it gets worse") to Ash.Green
            }
            AshCard(borderColor = col) {
                Text(title, color = col, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (level == Triage.Level.EMERGENCY || level == Triage.Level.URGENT) GoldButton(tr("ارسال SOS", "إرسال SOS", "Send SOS"), { nav.go(Route.Emergency) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = Ash.Red, textColor = Color.White)
                if (clinics.isNotEmpty()) Text(tr("نزدیک‌ترین نقاط درمانی (OSM، تأییدنشده):", "أقرب نقاط العلاج (OSM، غير موثقة):", "Nearest medical points (OSM, unverified):"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                clinics.forEach { (p, d) -> SettingsRow(p.name.ifBlank { tr("نقطهٔ درمانی", "نقطة علاج", "Medical point") }, Geo.formatDistance(d), R.drawable.ic3d_hospital) { nav.go(Route.MapR(lat = p.lat, lon = p.lon, routeTo = true, label = p.name)) } }
            }
        }
    }
}

@Composable
fun LostChildScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alerts by app.rescue.flow(MeshManager.LOST_CHILD).collectAsState(initial = emptyList())
    val cancels by app.rescue.flow(MeshManager.LOST_CHILD_CANCEL).collectAsState(initial = emptyList())
    val deps by app.safety.dependents.collectAsState()
    var name by remember { mutableStateOf("") }
    var caravan by remember { mutableStateOf(app.safety.card.value.caravan) }
    var desc by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<String?>(null) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            photo = withContext(Dispatchers.Default) {
                ir.ashganharam.app.core.ImageUtils.decodeUri(context, uri, 600)?.let { ir.ashganharam.app.core.ImageUtils.b64(ir.ashganharam.app.core.ImageUtils.webpUnder(ir.ashganharam.app.core.ImageUtils.squareCrop(it, 128), 8_500, 70)) }
            }
        }
    }
    ScreenScaffold(tr("کودک گمشده", "طفل مفقود", "Lost child"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val active = alerts.filter { a -> cancels.none { it.refId == a.messageId && LostChild.cancelValid(a.senderKeyId, it.senderKeyId) } }
            active.forEach { a ->
                val p = runCatching { JSONObject(a.extra ?: "{}") }.getOrDefault(JSONObject())
                AshCard(borderColor = Ash.Red) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.optString("ph").takeIf { it.isNotBlank() }, p.optString("cn"), 52.dp, ring = Ash.Red)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.optString("cn"), color = Ash.Cream, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(listOf(p.optString("cv"), p.optString("d")).filter { it.isNotBlank() }.joinToString(" • "), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                            Text(tr("سرپرست: ", "الولي: ", "Guardian: ") + a.senderName.ifBlank { a.senderLabel }, color = Ash.GoldLight, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        if (a.isMine) GoldButton(tr("پیدا شد — لغو اطلاعیه", "وُجد — إلغاء التنبيه", "Found — cancel alert"), { scope.launch { app.rescue.cancelLostChild(a.messageId) } }, Modifier.weight(1f), color = Ash.Green)
                        else GoldButton(tr("دیدمش — پیام به سرپرست", "رأيته — راسل الولي", "I saw them — message guardian"), { nav.go(Route.PrivateChat(a.senderKeyId)) }, Modifier.weight(1f))
                        if (a.lat != null) GoldButton(tr("نقشه", "الخريطة", "Map"), { nav.go(Route.MapR(lat = a.lat, lon = a.lon, label = p.optString("cn"))) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    }
                }
            }
            AshCard {
                Text(tr("اعلام کودک گمشده", "الإبلاغ عن طفل مفقود", "Report a lost child"), color = Ash.Red, fontWeight = FontWeight.Bold)
                Text(tr("با اولویت SOS روی شبکه پخش می‌شود (۶ ساعت). فقط خود شما می‌توانید لغوش کنید.", "يُبث بأولوية SOS (٦ ساعات). أنت فقط تستطيع إلغاءه.", "Broadcast with SOS priority (6 hours). Only you can cancel it."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                if (deps.isNotEmpty()) Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    deps.take(4).forEach { d -> Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Ash.Surface).pressable({ name = d.name; caravan = d.caravan; desc = listOf(d.age, d.note).filter { it.isNotBlank() }.joinToString("، ") }, RoundedCornerShape(12.dp)).padding(8.dp)) { Text(d.name, color = Ash.Cream) } }
                }
                AshField(name, { name = it.take(60) }, tr("نام کودک", "اسم الطفل", "Child's name"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(caravan, { caravan = it.take(60) }, tr("کاروان", "القافلة", "Caravan"), singleLine = true)
                Spacer(Modifier.height(6.dp)); AshField(desc, { desc = it.take(300) }, tr("سن، لباس، نشانه‌ها", "العمر، الملابس، العلامات", "Age, clothes, features"))
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (photo != null) { Avatar(photo, name, 44.dp); Spacer(Modifier.width(8.dp)) }
                    GoldButton(if (photo == null) tr("عکس کوچک (اختیاری)", "صورة صغيرة (اختياري)", "Small photo (optional)") else tr("عوض کردن عکس", "تغيير الصورة", "Change photo"),
                        { pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }, color = Ash.Surface, textColor = Ash.GoldLight)
                }
                if (!confirm) GoldButton(tr("پخش اطلاعیه", "بث التنبيه", "Broadcast alert"), { confirm = true }, Modifier.fillMaxWidth().padding(top = 6.dp), enabled = name.isNotBlank(), color = Ash.Red, textColor = Color.White)
                else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    GoldButton(tr("بله، پخش کن", "نعم، ابثّ", "Yes, broadcast"), { scope.launch {
                        val l = withContext(Dispatchers.IO) { ir.ashganharam.app.core.LocationHelper.current(context, 8000) }
                        if (app.mesh.hasPermissions() && !app.mesh.state.value.running) app.mesh.start()
                        app.rescue.lostChild(name.trim(), caravan.trim(), desc.trim(), photo, l?.latitude, l?.longitude); confirm = false; name = ""; desc = ""; photo = null } }, Modifier.weight(1f), color = Ash.Red, textColor = Color.White)
                    GoldButton(tr("انصراف", "إلغاء", "Cancel"), { confirm = false }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.Muted)
                }
            }
        }
    }
}

@Composable
fun WellnessScreen(app: AshganApplication, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val caravans by app.caravan.caravans.collectAsState(initial = emptyList())
    val mine = caravans.filter { it.status == "active" && it.isLeader }
    ScreenScaffold(tr("بررسی سلامت کاروان", "فحص سلامة القافلة", "Caravan wellness check"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (mine.isEmpty()) { EmptyState(R.drawable.ic3d_clipboard, tr("مدیر کاروانی نیستید", "لست قائد قافلة", "You lead no caravan"), tr("بعد از حادثه، مدیر می‌پرسد «حالتان خوب است؟» و اعضا با یک لمس جواب می‌دهند.", "بعد الحادث يسأل القائد ويجيب الأعضاء بلمسة.", "After an incident the leader asks and members answer with one tap.")); return@Column }
            mine.forEach { c ->
                val rows by app.caravan.rowsFlow(c.groupId).collectAsState(initial = emptyList())
                val st = remember(rows) { app.caravan.wellnessStatus(rows) }
                AshCard {
                    Text(c.name, color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                    val members = app.caravan.members(c).filter { !it.removed && it.key != c.leaderKeyId }
                    val t = st?.let { Wellness.tally(members.map { m -> m.key }, it.third) }
                    val silent = t?.filterValues { it == Wellness.Answer.NONE }?.keys?.toList().orEmpty()
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        GoldButton(if (st == null) tr("بپرس: حالتان خوب است؟", "اسأل: هل أنتم بخير؟", "Ask: are you OK?") else tr("پرسش تازه", "سؤال جديد", "New check"),
                            { scope.launch { app.caravan.startWellness(c.groupId) } }, Modifier.weight(1f))
                        if (st != null && silent.isNotEmpty()) GoldButton(tr("یادآوری به ", "تذكير ", "Remind ") + r(silent.size) + tr(" بی‌پاسخ", " بلا رد", " silent"),
                            { scope.launch { app.caravan.startWellness(c.groupId, st.first to silent) } }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    }
                    if (st != null && t != null) {
                        Text(tr("خوب ", "بخير ", "OK ") + r(t.count { it.value == Wellness.Answer.OK }) + tr(" • کمک ", " • مساعدة ", " • help ") + r(t.count { it.value == Wellness.Answer.HELP }) + tr(" • بی‌پاسخ ", " • بلا رد ", " • no answer ") + r(t.count { it.value == Wellness.Answer.NONE }), color = Ash.Cream)
                        members.sortedBy { t[it.key]?.ordinal?.let { o -> if (o == 1) -1 else o } }.forEach { m ->
                            val ans = t[m.key]
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(when (ans) { Wellness.Answer.OK -> Ash.Green; Wellness.Answer.HELP -> Ash.Red; else -> Ash.Muted }))
                                Spacer(Modifier.width(8.dp))
                                Text(m.name.ifBlank { ir.ashganharam.app.mesh.MeshIdentity.fingerprintOf(m.key).take(4) }, color = Ash.Cream, modifier = Modifier.weight(1f))
                                Text(when (ans) { Wellness.Answer.OK -> tr("خوبم", "بخير", "OK"); Wellness.Answer.HELP -> tr("کمک لازم دارد", "يحتاج مساعدة", "needs help"); else -> tr("بی‌پاسخ", "بلا رد", "no answer") }, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VitalsScreen(app: AshganApplication, onBack: () -> Unit) {
    var list by remember { mutableStateOf(Vital.listFrom(app.health.getString("vitals"))) }
    var kind by remember { mutableStateOf(Vital.SUGAR) }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    fun save(l: List<Vital>) { list = l; app.health.putString("vitals", Vital.listToJson(l.takeLast(500))) }
    ScreenScaffold(tr("قند و فشار خون", "السكر والضغط", "Blood sugar & pressure"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Vital.SUGAR to tr("قند خون", "سكر الدم", "Blood sugar"), Vital.BP to tr("فشار خون", "ضغط الدم", "Blood pressure")).forEach { (k, l) ->
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (kind == k) Ash.Gold else Ash.Surface).pressable({ kind = k }, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) { Text(l, color = if (kind == k) Color(0xFF1A1206) else Ash.Cream) }
                }
            }
            val data = list.filter { it.kind == kind }.takeLast(30)
            AshCard {
                Text(if (kind == Vital.SUGAR) "mg/dL" else "mmHg", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                if (data.size >= 2) VitalsChart(data) else Text(tr("برای نمودار دست‌کم دو اندازه لازم است.", "يلزم قياسان على الأقل للرسم.", "At least two readings are needed for a chart."), color = Ash.Muted)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AshField(a, { a = it.filter(Char::isDigit).take(3) }, if (kind == Vital.SUGAR) tr("قند", "السكر", "Sugar") else tr("بالا (سیستول)", "الانقباضي", "Systolic"), Modifier.weight(1f), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (kind == Vital.BP) AshField(b, { b = it.filter(Char::isDigit).take(3) }, tr("پایین (دیاستول)", "الانبساطي", "Diastolic"), Modifier.weight(1f), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                val av = a.toIntOrNull() ?: 0; val bv = b.toIntOrNull() ?: 0
                GoldButton("+", { save(list + Vital(System.currentTimeMillis(), kind, av, bv)); a = ""; b = "" }, enabled = Vital.valid(kind, av, bv))
            }
            data.reversed().forEach { v ->
                val f = Vital.flag(v)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Surface).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(when (f) { 2 -> Ash.Red; 1 -> Ash.Gold; else -> Ash.Green }))
                    Spacer(Modifier.width(8.dp))
                    Text(r(if (v.kind == Vital.BP) "${v.a}/${v.b}" else "${v.a}"), color = Ash.Cream, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(r(java.text.SimpleDateFormat("MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(v.atMs))), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(tr("رنگ‌ها فقط راهنمای ساده‌اند، نه تشخیص. اعداد را به پزشک موکب نشان دهید.", "الألوان إرشاد بسيط لا تشخيص. اعرض الأرقام على الطبيب.", "Colours are a simple guide, not a diagnosis. Show the numbers to a doctor."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun VitalsChart(data: List<Vital>) {
    val max = (data.maxOf { maxOf(it.a, it.b) } * 1.1f).coerceAtLeast(1f); val min = (data.minOf { if (it.kind == Vital.BP) it.b else it.a } * 0.9f)
    Canvas(Modifier.fillMaxWidth().height(160.dp).padding(top = 8.dp)) {
        fun y(v: Int) = size.height - (v - min) / (max - min) * size.height
        fun x(i: Int) = if (data.size == 1) size.width / 2 else i * size.width / (data.size - 1)
        listOf<(Vital) -> Int>({ it.a }, { it.b }).forEachIndexed { s, sel ->
            if (s == 1 && data.first().kind != Vital.BP) return@forEachIndexed
            val p = Path(); data.forEachIndexed { i, v -> if (i == 0) p.moveTo(x(i), y(sel(v))) else p.lineTo(x(i), y(sel(v))) }
            drawPath(p, if (s == 0) Ash.Gold else Ash.GoldLight.copy(alpha = 0.6f), style = Stroke(4f))
            data.forEachIndexed { i, v -> drawCircle(if (Vital.flag(v) == 2) Ash.Red else Ash.Gold, 6f, Offset(x(i), y(sel(v)))) }
        }
    }
}
