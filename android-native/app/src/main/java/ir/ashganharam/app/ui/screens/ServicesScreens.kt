package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.components.sharedContainer
import ir.ashganharam.app.ui.theme.Ash

fun categoryIcon(id: String): Int = when (id) {
    "water" -> R.drawable.ic3d_droplet
    "medical", "pharmacy" -> R.drawable.ic3d_hospital
    "food" -> R.drawable.ic3d_open_hands
    "rest", "accommodation" -> R.drawable.ic3d_tent
    "mosque", "ziyarat" -> R.drawable.ic3d_mosque
    "police" -> R.drawable.ic3d_shield
    "transport" -> R.drawable.ic3d_compass
    "mawkib" -> R.drawable.ic3d_tent
    "lost-found" -> R.drawable.ic3d_information
    "charging" -> R.drawable.ic3d_light_bulb
    "accessibility" -> R.drawable.ic3d_people_hugging
    "toilet" -> R.drawable.ic3d_information
    else -> R.drawable.ic3d_round_pushpin
}

@Composable
fun ServicesScreen(app: AshganApplication, nav: Navigator, onBack: (() -> Unit)? = null) {
    val counts = remember { app.content.servicePoints.groupingBy { it.category }.eachCount() }
    val cats = remember { app.content.categories.sortedByDescending { counts[it.id] ?: 0 } }
    ScreenScaffold(tr("خدمات", "الخدمات", "Services"), onBack) {
        LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { GridItemSpan(2) }) {
                InfoBanner(Geo.faDigits("${app.content.servicePoints.size}") + tr(" نقطهٔ خدمات واقعی از OpenStreetMap در سراسر عراق. این داده‌ها روی زمین تأیید نشده‌اند و موکب‌های فصلی را شامل نمی‌شوند.", " نقطة خدمة حقيقية من OpenStreetMap في كل العراق. هذه البيانات غير موثَّقة ميدانيًا ولا تشمل المواكب الموسمية.", " real service points from OpenStreetMap across Iraq. Not verified on the ground and without seasonal mawkibs."))
            }
            itemsIndexed(cats) { i, c ->
                val n = counts[c.id] ?: 0
                Column(
                    Modifier.enterStagger(i).sharedContainer("svc-" + c.id).clip(RoundedCornerShape(22.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(22.dp))
                        .pressable({ if (c.id == "mawkib") nav.go(Route.Mawkibs) else nav.go(Route.ServiceList(c.id)) }, RoundedCornerShape(22.dp)).padding(14.dp),
                ) {
                    Icon3D(categoryIcon(c.id), 40.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(app.content.categoryLabel(c.id), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                    Text(if (n > 0) Geo.faDigits("$n") + tr(" مورد", " عنصر", " items") else tr("هنوز داده‌ای ندارد", "لا بيانات بعد", "No data yet"), color = if (n > 0) Ash.GoldLight else Ash.Muted, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun ServiceListScreen(app: AshganApplication, categoryId: String, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val me = remember { LocationHelper.lastKnown(context) }
    val items = remember(categoryId) {
        val list = app.content.servicePoints.filter { it.category == categoryId }
        if (me != null) list.sortedBy { Geo.distanceM(me.latitude, me.longitude, it.lat, it.lon) } else list.sortedBy { it.name.isBlank() }
    }
    ScreenScaffold(app.content.categoryLabel(categoryId), onBack, Modifier.sharedContainer("svc-$categoryId")) {
        if (items.isEmpty()) {
            EmptyState(categoryIcon(categoryId), tr("داده‌ای وجود ندارد", "لا توجد بيانات", "No data"), tr("برای این دسته هنوز نقطهٔ تأییدشده یا دادهٔ OSM در محدودهٔ نقشه نداریم.", "لا توجد لهذه الفئة نقاط موثَّقة أو بيانات OSM بعد.", "This category has no verified points or OSM data yet."))
            return@ScreenScaffold
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                InfoBanner(if (me == null) tr("برای مرتب‌سازی بر اساس فاصله، در نقشه «موقعیت من» را فعال کنید.", "للترتيب حسب المسافة فعّل «موقعي» في الخريطة.", "To sort by distance, turn on «My location» on the map.") else tr("مرتب‌شده بر اساس فاصلهٔ مستقیم از آخرین موقعیت شما.", "مرتّبة حسب المسافة المباشرة من آخر موقع لك.", "Sorted by straight-line distance from your last position."))
            }
            itemsIndexed(items.take(300), key = { _, it -> it.id }) { i, p ->
                Row(
                    Modifier.animateItem().enterStagger(i).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ nav.go(Route.MapR(lat = p.lat, lon = p.lon, category = categoryId)) }, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(categoryColors[categoryId] ?: "#B5AA98"))))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name.ifBlank { app.content.categoryLabel(categoryId) + tr(" (بدون نام در OSM)", " (بلا اسم في OSM)", " (no name in OSM)") }, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                        Text(tr("OSM • تأییدنشده", "OSM • غير موثَّق", "OSM • unverified"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (me != null) Text(Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, p.lat, p.lon)), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (items.size > 300) item { Text(tr("فقط ۳۰۰ مورد اول نمایش داده شد؛ بقیه روی نقشه هستند.", "عُرضت أول ٣٠٠ نتيجة فقط؛ والبقية على الخريطة.", "Only the first 300 are listed; the rest are on the map."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

