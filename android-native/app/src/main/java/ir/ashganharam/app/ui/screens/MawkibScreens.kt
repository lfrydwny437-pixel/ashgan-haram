package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.ImageUtils
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.mawkib.MawkibMerge
import ir.ashganharam.app.core.mawkib.MawkibServices
import ir.ashganharam.app.mesh.MawkibEntity
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.PickedPoint
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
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
import java.util.UUID

/** The mawkib form, kept in the navigator while the user picks a location on the map. */
data class MawkibDraft(
    val id: String?, val name: String = "", val services: Set<String> = emptySet(), val capacity: String = "",
    val hours: String = "", val contact: String = "", val photoB64: String? = null, val lat: Double? = null, val lon: Double? = null,
)

val MAWKIB_UNVERIFIED: String get() = tr("ثبت‌شده توسط کاربر، تأییدنشده", "سجّله مستخدم، غير موثَّق", "Registered by a user, unverified")

@Composable
fun MawkibsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val list by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val me = remember { LocationHelper.lastKnown(context) }
    val reports by app.mesh.reports.collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    val sorted = remember(list, me, reports, blocked) {
        val rs = reports.map { it.toReport() }
        // Blocked owners are hidden here; items reported by 3+ phones go to the end (still openable, with a warning).
        val visible = list.mapNotNull { m ->
            val v = ir.ashganharam.app.core.abuse.Abuse.verdict(ir.ashganharam.app.core.abuse.Abuse.TargetType.MAWKIB, m.id, m.ownerKeyId, rs, blocked)
            if (v.visibility == ir.ashganharam.app.core.abuse.Abuse.Visibility.BLOCKED) null else m to (v.visibility == ir.ashganharam.app.core.abuse.Abuse.Visibility.HIDDEN_WARNING)
        }
        visible.sortedWith(compareBy({ it.second }, { !it.first.isMine }, { if (me == null) 0.0 else Geo.distanceM(me.latitude, me.longitude, it.first.lat, it.first.lon) })).map { it.first }
    }
    ScreenScaffold(tr("موکب‌ها", "المواكب", "Mawkibs"), onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "add") {
                GoldButton(tr("ثبت موکب من", "تسجيل موكبي", "Register my mawkib"), { nav.mawkibDraft = null; nav.go(Route.MawkibEdit(null)) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                GoldButton(tr("تابلوی خدمات: شارژ، آب سرد، اسکان، داوطلب", "لوحة الخدمات: شحن، ماء بارد، مبيت، متطوعون", "Service boards: charging, cold water, host homes, volunteers"), { nav.go(Route.ServiceBoardsR) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight, icon = R.drawable.ic3d_electric_plug)
                Spacer(Modifier.height(8.dp))
                InfoBanner(tr("موکب‌ها را صاحبانشان روی گوشی خود ثبت می‌کنند و از طریق شبکهٔ آفلاین به گوشی‌های نزدیک می‌رسد. هیچ‌کدام توسط تیم برنامه بررسی نشده‌اند: «$MAWKIB_UNVERIFIED».", "يسجّل أصحاب المواكب مواكبهم على هواتفهم وتصل عبر الشبكة دون إنترنت إلى الهواتف القريبة. لم يراجع فريق التطبيق أيًّا منها: «$MAWKIB_UNVERIFIED».", "Mawkib owners register them on their own phones and they reach nearby phones over the offline network. None is checked by the app team: «$MAWKIB_UNVERIFIED»."))
            }
            if (sorted.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_tent, tr("هنوز موکبی دریافت نشده", "لم يصل أي موكب بعد", "No mawkib received yet"), tr("وقتی صاحبان موکب‌ها ثبت کنند و شبکهٔ آفلاین روشن باشد، موکب‌های اطراف اینجا و روی نقشه نمایش داده می‌شوند.", "عندما يسجّل أصحاب المواكب وتكون الشبكة دون إنترنت تعمل، تظهر المواكب القريبة هنا وعلى الخريطة.", "When owners register mawkibs and the offline network is on, nearby mawkibs show here and on the map."))
            }
            itemsIndexed(sorted, key = { _, it -> it.id }) { i, m -> Box(Modifier.animateItem().enterStagger(i)) { MawkibRow(m, me?.latitude, me?.longitude) { nav.go(Route.MawkibDetail(m.id)) } } }
            item(key = "osm") {
                InfoBanner(tr("نقاط غذا، آب و استراحتِ OpenStreetMap هم در بخش خدمات هستند.", "نقاط الطعام والماء والاستراحة من OpenStreetMap موجودة أيضًا في قسم الخدمات.", "OpenStreetMap food, water and rest points are also in Services."))
            }
        }
    }
}

@Composable
private fun MawkibRow(m: MawkibEntity, lat: Double?, lon: Double?, onClick: () -> Unit) {
    val photo = remember(m.photoB64) { ImageUtils.fromB64(m.photoB64) }
    Row(
        Modifier.fillMaxWidth().sharedContainer("mawkib-" + m.id).clip(RoundedCornerShape(20.dp)).background(Ash.Surface).border(1.dp, if (m.isMine) Ash.Gold.copy(alpha = 0.6f) else Ash.Border, RoundedCornerShape(20.dp))
            .pressable(onClick, RoundedCornerShape(20.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
        else Box(Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated), contentAlignment = Alignment.Center) { Icon3D(R.drawable.ic3d_tent, 36.dp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.name, color = Ash.Cream, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            Text(m.services.split(',').filter { it.isNotBlank() }.take(4).joinToString(tr("، ", "، ", ", ")) { MawkibServices.label(it) }, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(if (m.isMine) tr("موکب شما", "موكبك", "Your mawkib") else MAWKIB_UNVERIFIED, color = if (m.isMine) Ash.GoldLight else Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
        if (lat != null && lon != null) Text(Geo.formatDistance(Geo.distanceM(lat, lon, m.lat, m.lon)), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MawkibDetailScreen(app: AshganApplication, id: String, nav: Navigator, onBack: () -> Unit) {
    val list by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val m = list.firstOrNull { it.id == id }
    val photo = remember(m?.photoB64) { ImageUtils.fromB64(m?.photoB64) }
    ScreenScaffold(m?.name ?: tr("موکب", "موكب", "Mawkib"), onBack, Modifier.sharedContainer("mawkib-$id")) {
        if (m == null) { EmptyState(R.drawable.ic3d_tent, tr("این موکب دیگر در دسترس نیست", "هذا الموكب لم يعد متاحًا", "This mawkib is no longer available"), tr("ممکن است صاحب آن حذفش کرده باشد.", "ربما حذفه صاحبه.", "Its owner may have deleted it.")); return@ScreenScaffold }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(22.dp)))
            Pill(if (m.isMine) tr("موکب شما", "موكبك", "Your mawkib") else MAWKIB_UNVERIFIED, if (m.isMine) Ash.Gold else Ash.Muted)
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("خدمات", "الخدمات", "Services"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Text(m.services.split(',').filter { it.isNotBlank() }.joinToString(tr("، ", "، ", ", ")) { MawkibServices.label(it) }.ifBlank { "—" }, color = Ash.Cream)
                Spacer(Modifier.height(8.dp))
                m.capacity?.let { Text(tr("ظرفیت: ", "السعة: ", "Capacity: ") + Geo.faDigits("$it") + tr(" نفر", " شخص", " people"), color = Ash.Cream) }
                if (m.hours.isNotBlank()) Text(tr("ساعات: ", "الساعات: ", "Hours: ") + m.hours, color = Ash.Cream)
                if (m.contact.isNotBlank()) Text(tr("راه ارتباط / نشانی: ", "وسيلة التواصل / العنوان: ", "Contact / address: ") + m.contact, color = Ash.Cream)
                Spacer(Modifier.height(6.dp))
                Text(tr("ثبت‌کننده: ", "المسجِّل: ", "Registered by: ") + (m.ownerName.ifBlank { tr("بی‌نام", "بلا اسم", "No name") }) + tr(" • شناسهٔ گوشی ", " • معرّف الهاتف ", " • phone ID ") + MeshIdentity.fingerprintOf(m.ownerKeyId).take(4) +
                    tr(" • به‌روزرسانی ", " • تحديث ", " • updated ") + timeFa(m.updatedAtMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            GoldButton(tr("مسیر پیاده روی نقشه", "مسار المشي على الخريطة", "Walking route on the map"), { nav.go(Route.MapR(lat = m.lat, lon = m.lon, routeTo = true, label = m.name)) }, Modifier.fillMaxWidth())
            MawkibServicePanel(app, m, nav)
            if (m.isMine) {
                GoldButton(tr("ویرایش", "تعديل", "Edit"), {
                    nav.mawkibDraft = MawkibDraft(m.id, m.name, m.services.split(',').filter { it.isNotBlank() }.toSet(), m.capacity?.toString() ?: "", m.hours, m.contact, m.photoB64, m.lat, m.lon)
                    nav.go(Route.MawkibEdit(m.id))
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            } else {
                ReportBlockBar(app, ir.ashganharam.app.core.abuse.Abuse.TargetType.MAWKIB, m.id, m.ownerKeyId, m.name)
                InfoBanner(tr("این اطلاعات را صاحب موکب خودش وارد کرده و تیم برنامه آن را بررسی نکرده است. پیش از اتکا، حضوری مطمئن شوید.", "أدخل صاحب الموكب هذه المعلومات بنفسه ولم يراجعها فريق التطبيق. تأكّد حضوريًا قبل الاعتماد عليها.", "The mawkib owner entered this themselves and the app team has not checked it. Confirm in person before relying on it."))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MawkibEditScreen(app: AshganApplication, id: String?, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(nav.mawkibDraft ?: MawkibDraft(id)) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        nav.picked?.let { p -> d = d.copy(lat = p.lat, lon = p.lon); nav.picked = null }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val b64 = withContext(Dispatchers.Default) {
                ImageUtils.decodeUri(context, uri, 900)?.let { ImageUtils.b64(ImageUtils.webpUnder(ImageUtils.coverCrop(it, 360, 240), 9_000, 70)) }
            }
            if (b64 == null) error = tr("این عکس خوانده نشد.", "تعذّرت قراءة الصورة.", "Could not read this photo.") else d = d.copy(photoB64 = b64)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { b ->
        if (b != null) d = d.copy(photoB64 = ImageUtils.b64(ImageUtils.webpUnder(ImageUtils.coverCrop(b, 360, 240), 9_000, 70)))
    }
    val photo = remember(d.photoB64) { ImageUtils.fromB64(d.photoB64) }

    fun save(delete: Boolean) {
        val name = d.name.trim()
        if (!delete) {
            if (!MawkibMerge.validName(name)) { error = tr("نام موکب را بنویسید (حداقل ۲ حرف).", "اكتب اسم الموكب (حرفان على الأقل).", "Write the mawkib name (at least 2 letters)."); return }
            if (d.services.isEmpty()) { error = tr("دست‌کم یک خدمت را انتخاب کنید.", "اختر خدمة واحدة على الأقل.", "Choose at least one service."); return }
            if (d.lat == null || d.lon == null) { error = tr("محل موکب را روی نقشه یا با GPS مشخص کنید.", "حدّد مكان الموكب على الخريطة أو بالـGPS.", "Set the mawkib's location on the map or with GPS."); return }
        }
        val now = System.currentTimeMillis()
        val e = MawkibEntity(
            id = d.id ?: UUID.randomUUID().toString().replace("-", "").take(24), ownerKeyId = MeshIdentity.senderKeyId, ownerName = app.profile.name,
            name = name.take(80), services = d.services.joinToString(","), capacity = d.capacity.filter { it.isDigit() }.take(6).toIntOrNull(),
            hours = d.hours.trim().take(80), contact = d.contact.trim().take(200), photoB64 = d.photoB64,
            lat = d.lat ?: 0.0, lon = d.lon ?: 0.0, updatedAtMs = now, deleted = delete, isMine = true, lastSeenMs = now, lastAnnouncedMs = 0,
        )
        scope.launch {
            app.mesh.saveMyMawkib(e)
            nav.mawkibDraft = null
            onBack()
        }
    }

    ScreenScaffold(if (id == null) tr("ثبت موکب من", "تسجيل موكبي", "Register my mawkib") else tr("ویرایش موکب", "تعديل الموكب", "Edit mawkib"), { nav.mawkibDraft = null; onBack() }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("این اطلاعات عمومی است: از طریق شبکهٔ آفلاین برای همهٔ گوشی‌های نزدیک فرستاده و با کلید گوشی شما امضا می‌شود؛ فقط همین گوشی می‌تواند آن را ویرایش یا حذف کند. اطلاعات خصوصی ننویسید.", "هذه معلومات عامة: تُرسَل عبر الشبكة دون إنترنت لكل الهواتف القريبة وتُوقَّع بمفتاح هاتفك؛ ولا يستطيع تعديلها أو حذفها إلا هذا الهاتف. لا تكتب معلومات خاصة.", "This is public: it is sent over the offline network to all nearby phones and signed with your phone's key; only this phone can edit or delete it. Do not write private information."))
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("۱. نام موکب", "١. اسم الموكب", "1. Mawkib name"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                AshField(d.name, { d = d.copy(name = it.take(80)) }, tr("مثلاً: موکب خدام الحسین (ع) — اصفهان", "مثلًا: موكب خدام الحسين (ع) — أصفهان", "e.g. Khuddam al-Husayn Mawkib — Isfahan"), singleLine = true)
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("۲. خدمات", "٢. الخدمات", "2. Services"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MawkibServices.all.forEach { (sid, label) ->
                        val on = sid in d.services
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (on) Ash.Gold else Ash.Elevated).border(1.dp, if (on) Ash.Gold else Ash.Border, RoundedCornerShape(50))
                                .pressable({ d = d.copy(services = if (on) d.services - sid else d.services + sid) }, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text(label, color = if (on) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("۳. ظرفیت، ساعات و راه ارتباط", "٣. السعة والساعات ووسيلة التواصل", "3. Capacity, hours and contact"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                AshField(d.capacity, { d = d.copy(capacity = it.filter { c -> c.isDigit() }.take(6)) }, tr("ظرفیت (تعداد نفر، اختیاری)", "السعة (عدد الأشخاص، اختياري)", "Capacity (people, optional)"), singleLine = true,
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                Spacer(Modifier.height(6.dp))
                AshField(d.hours, { d = d.copy(hours = it.take(80)) }, tr("ساعات خدمت (مثلاً: شبانه‌روزی، یا ۶ تا ۲۴)", "ساعات الخدمة (مثلًا: على مدار الساعة، أو ٦ إلى ٢٤)", "Service hours (e.g. 24 h, or 6 to 24)"), singleLine = true)
                Spacer(Modifier.height(6.dp))
                AshField(d.contact, { d = d.copy(contact = it.take(200)) }, tr("یادداشت تماس یا نشانی (مثلاً: نزدیک عمود ۸۰۰، سمت راست جاده)", "ملاحظة تواصل أو عنوان (مثلًا: قرب العمود ٨٠٠، يمين الطريق)", "Contact note or address (e.g. near pole 800, right side of the road)"))
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("۴. عکس (اختیاری)", "٤. صورة (اختياري)", "4. Photo (optional)"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(16.dp)))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(tr("از گالری", "من المعرض", "From gallery"), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, color = Ash.Elevated, textColor = Ash.Cream)
                    GoldButton(tr("دوربین", "الكاميرا", "Camera"), { runCatching { camera.launch(null) } }, color = Ash.Elevated, textColor = Ash.Cream)
                    if (photo != null) GoldButton(tr("حذف", "إزالة", "Remove"), { d = d.copy(photoB64 = null) }, color = Ash.Elevated, textColor = Ash.Cream)
                }
                Text(tr("عکس برای ارسال در شبکهٔ آفلاین کوچک و فشرده می‌شود (حداکثر ۹ کیلوبایت).", "تُصغَّر الصورة وتُضغَط للإرسال في الشبكة دون إنترنت (حتى ٩ كيلوبايت).", "The photo is shrunk and compressed for the offline network (up to 9 KB)."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("۵. محل موکب", "٥. مكان الموكب", "5. Mawkib location"), color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(if (d.lat != null) tr("مختصات: ", "الإحداثيات: ", "Coordinates: ") + Geo.faDigits(String.format(java.util.Locale.US, tr("%.5f، %.5f", "%.5f، %.5f", "%.5f, %.5f"), d.lat, d.lon)) else tr("هنوز مشخص نشده", "لم يُحدَّد بعد", "Not set yet"),
                    color = if (d.lat != null) Ash.Cream else Ash.Muted)
                Spacer(Modifier.height(6.dp))
                GoldButton(tr("انتخاب روی نقشه / GPS", "اختيار على الخريطة / GPS", "Pick on the map / GPS"), {
                    nav.mawkibDraft = d
                    nav.picked = if (d.lat != null) PickedPoint(d.lat!!, d.lon!!) else LocationHelper.lastKnown(context)?.takeIf { MapArea.contains(it.latitude, it.longitude) }?.let { PickedPoint(it.latitude, it.longitude) }
                    nav.go(Route.MapPick)
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            }
            error?.let { InfoBanner(it, Ash.Red) }
            GoldButton(if (id == null) tr("ثبت و انتشار در شبکهٔ آفلاین", "تسجيل ونشر في الشبكة دون إنترنت", "Register and publish on the offline network") else tr("ذخیره و انتشار تغییرات", "حفظ ونشر التعديلات", "Save and publish changes"), { save(false) }, Modifier.fillMaxWidth())
            if (id != null) {
                if (!confirmDelete) GoldButton(tr("حذف موکب", "حذف الموكب", "Delete mawkib"), { confirmDelete = true }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                else GoldButton(tr("حذف قطعی (برای گوشی‌های دیگر هم حذف می‌شود)", "حذف نهائي (يُحذف من الهواتف الأخرى أيضًا)", "Delete for good (also removed from other phones)"), { save(true) }, Modifier.fillMaxWidth(), color = Ash.Red, textColor = androidx.compose.ui.graphics.Color.White)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
