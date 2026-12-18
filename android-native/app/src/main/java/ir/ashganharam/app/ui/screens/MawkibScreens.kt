package ir.ashganharam.app.ui.screens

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

const val MAWKIB_UNVERIFIED = "ثبت‌شده توسط کاربر، تأییدنشده"

@Composable
fun MawkibsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val list by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val me = remember { LocationHelper.lastKnown(context) }
    val sorted = remember(list, me) {
        if (me == null) list else list.sortedWith(compareBy({ !it.isMine }, { Geo.distanceM(me.latitude, me.longitude, it.lat, it.lon) }))
    }
    ScreenScaffold("موکب‌ها", onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "add") {
                GoldButton("ثبت موکب من", { nav.mawkibDraft = null; nav.go(Route.MawkibEdit(null)) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                InfoBanner("موکب‌ها را صاحبانشان روی گوشی خود ثبت می‌کنند و از طریق شبکهٔ آفلاین به گوشی‌های نزدیک می‌رسد. هیچ‌کدام توسط تیم برنامه بررسی نشده‌اند: «$MAWKIB_UNVERIFIED».")
            }
            if (sorted.isEmpty()) item(key = "empty") {
                EmptyState(R.drawable.ic3d_tent, "هنوز موکبی دریافت نشده", "وقتی صاحبان موکب‌ها ثبت کنند و شبکهٔ آفلاین روشن باشد، موکب‌های اطراف اینجا و روی نقشه نمایش داده می‌شوند.")
            }
            itemsIndexed(sorted, key = { _, it -> it.id }) { i, m -> Box(Modifier.animateItem().enterStagger(i)) { MawkibRow(m, me?.latitude, me?.longitude) { nav.go(Route.MawkibDetail(m.id)) } } }
            item(key = "osm") {
                InfoBanner("نقاط غذا، آب و استراحتِ OpenStreetMap هم در بخش خدمات هستند.")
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
            Text(m.services.split(',').filter { it.isNotBlank() }.take(4).joinToString("، ") { MawkibServices.label(it) }, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(if (m.isMine) "موکب شما" else MAWKIB_UNVERIFIED, color = if (m.isMine) Ash.GoldLight else Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
        if (lat != null && lon != null) Text(Geo.formatDistance(Geo.distanceM(lat, lon, m.lat, m.lon)), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun MawkibDetailScreen(app: AshganApplication, id: String, nav: Navigator, onBack: () -> Unit) {
    val list by app.mesh.mawkibs.collectAsState(initial = emptyList())
    val m = list.firstOrNull { it.id == id }
    val photo = remember(m?.photoB64) { ImageUtils.fromB64(m?.photoB64) }
    ScreenScaffold(m?.name ?: "موکب", onBack, Modifier.sharedContainer("mawkib-$id")) {
        if (m == null) { EmptyState(R.drawable.ic3d_tent, "این موکب دیگر در دسترس نیست", "ممکن است صاحب آن حذفش کرده باشد."); return@ScreenScaffold }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(22.dp)))
            Pill(if (m.isMine) "موکب شما" else MAWKIB_UNVERIFIED, if (m.isMine) Ash.Gold else Ash.Muted)
            AshCard(Modifier.fillMaxWidth()) {
                Text("خدمات", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Text(m.services.split(',').filter { it.isNotBlank() }.joinToString("، ") { MawkibServices.label(it) }.ifBlank { "—" }, color = Ash.Cream)
                Spacer(Modifier.height(8.dp))
                m.capacity?.let { Text("ظرفیت: " + Geo.faDigits("$it") + " نفر", color = Ash.Cream) }
                if (m.hours.isNotBlank()) Text("ساعات: " + m.hours, color = Ash.Cream)
                if (m.contact.isNotBlank()) Text("راه ارتباط / نشانی: " + m.contact, color = Ash.Cream)
                Spacer(Modifier.height(6.dp))
                Text("ثبت‌کننده: " + (m.ownerName.ifBlank { "بی‌نام" }) + " • شناسهٔ گوشی " + MeshIdentity.fingerprintOf(m.ownerKeyId).take(4) +
                    " • به‌روزرسانی " + timeFa(m.updatedAtMs), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            GoldButton("مسیر پیاده روی نقشه", { nav.go(Route.MapR(lat = m.lat, lon = m.lon, routeTo = true, label = m.name)) }, Modifier.fillMaxWidth())
            if (m.isMine) {
                GoldButton("ویرایش", {
                    nav.mawkibDraft = MawkibDraft(m.id, m.name, m.services.split(',').filter { it.isNotBlank() }.toSet(), m.capacity?.toString() ?: "", m.hours, m.contact, m.photoB64, m.lat, m.lon)
                    nav.go(Route.MawkibEdit(m.id))
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            } else {
                InfoBanner("این اطلاعات را صاحب موکب خودش وارد کرده و تیم برنامه آن را بررسی نکرده است. پیش از اتکا، حضوری مطمئن شوید.")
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
            if (b64 == null) error = "این عکس خوانده نشد." else d = d.copy(photoB64 = b64)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { b ->
        if (b != null) d = d.copy(photoB64 = ImageUtils.b64(ImageUtils.webpUnder(ImageUtils.coverCrop(b, 360, 240), 9_000, 70)))
    }
    val photo = remember(d.photoB64) { ImageUtils.fromB64(d.photoB64) }

    fun save(delete: Boolean) {
        val name = d.name.trim()
        if (!delete) {
            if (!MawkibMerge.validName(name)) { error = "نام موکب را بنویسید (حداقل ۲ حرف)."; return }
            if (d.services.isEmpty()) { error = "دست‌کم یک خدمت را انتخاب کنید."; return }
            if (d.lat == null || d.lon == null) { error = "محل موکب را روی نقشه یا با GPS مشخص کنید."; return }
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

    ScreenScaffold(if (id == null) "ثبت موکب من" else "ویرایش موکب", { nav.mawkibDraft = null; onBack() }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner("این اطلاعات عمومی است: از طریق شبکهٔ آفلاین برای همهٔ گوشی‌های نزدیک فرستاده و با کلید گوشی شما امضا می‌شود؛ فقط همین گوشی می‌تواند آن را ویرایش یا حذف کند. اطلاعات خصوصی ننویسید.")
            AshCard(Modifier.fillMaxWidth()) {
                Text("۱. نام موکب", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                AshField(d.name, { d = d.copy(name = it.take(80)) }, "مثلاً: موکب خدام الحسین (ع) — اصفهان", singleLine = true)
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text("۲. خدمات", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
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
                Text("۳. ظرفیت، ساعات و راه ارتباط", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                AshField(d.capacity, { d = d.copy(capacity = it.filter { c -> c.isDigit() }.take(6)) }, "ظرفیت (تعداد نفر، اختیاری)", singleLine = true,
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                Spacer(Modifier.height(6.dp))
                AshField(d.hours, { d = d.copy(hours = it.take(80)) }, "ساعات خدمت (مثلاً: شبانه‌روزی، یا ۶ تا ۲۴)", singleLine = true)
                Spacer(Modifier.height(6.dp))
                AshField(d.contact, { d = d.copy(contact = it.take(200)) }, "یادداشت تماس یا نشانی (مثلاً: نزدیک عمود ۸۰۰، سمت راست جاده)")
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text("۴. عکس (اختیاری)", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(16.dp)))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton("از گالری", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, color = Ash.Elevated, textColor = Ash.Cream)
                    GoldButton("دوربین", { runCatching { camera.launch(null) } }, color = Ash.Elevated, textColor = Ash.Cream)
                    if (photo != null) GoldButton("حذف", { d = d.copy(photoB64 = null) }, color = Ash.Elevated, textColor = Ash.Cream)
                }
                Text("عکس برای ارسال در شبکهٔ آفلاین کوچک و فشرده می‌شود (حداکثر ۹ کیلوبایت).", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text("۵. محل موکب", color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(if (d.lat != null) "مختصات: " + Geo.faDigits(String.format(java.util.Locale.US, "%.5f، %.5f", d.lat, d.lon)) else "هنوز مشخص نشده",
                    color = if (d.lat != null) Ash.Cream else Ash.Muted)
                Spacer(Modifier.height(6.dp))
                GoldButton("انتخاب روی نقشه / GPS", {
                    nav.mawkibDraft = d
                    nav.picked = if (d.lat != null) PickedPoint(d.lat!!, d.lon!!) else LocationHelper.lastKnown(context)?.takeIf { MapArea.contains(it.latitude, it.longitude) }?.let { PickedPoint(it.latitude, it.longitude) }
                    nav.go(Route.MapPick)
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            }
            error?.let { InfoBanner(it, Ash.Red) }
            GoldButton(if (id == null) "ثبت و انتشار در شبکهٔ آفلاین" else "ذخیره و انتشار تغییرات", { save(false) }, Modifier.fillMaxWidth())
            if (id != null) {
                if (!confirmDelete) GoldButton("حذف موکب", { confirmDelete = true }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                else GoldButton("حذف قطعی (برای گوشی‌های دیگر هم حذف می‌شود)", { save(true) }, Modifier.fillMaxWidth(), color = Ash.Red, textColor = androidx.compose.ui.graphics.Color.White)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
