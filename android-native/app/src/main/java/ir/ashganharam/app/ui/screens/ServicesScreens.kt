package ir.ashganharam.app.ui.screens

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
fun ServicesScreen(app: AshganApplication, nav: Navigator) {
    val counts = remember { app.content.servicePoints.groupingBy { it.category }.eachCount() }
    val cats = remember { app.content.categories.sortedByDescending { counts[it.id] ?: 0 } }
    ScreenScaffold("خدمات", null) {
        LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(span = { GridItemSpan(2) }) {
                InfoBanner(Geo.faDigits("${app.content.servicePoints.size}") + " نقطهٔ خدمات واقعی از OpenStreetMap در محدودهٔ کربلا و نجف. این داده‌ها روی زمین تأیید نشده‌اند و موکب‌های فصلی را شامل نمی‌شوند.")
            }
            itemsIndexed(cats) { i, c ->
                val n = counts[c.id] ?: 0
                Column(
                    Modifier.enterStagger(i).clip(RoundedCornerShape(22.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(22.dp))
                        .pressable({ if (c.id == "mawkib") nav.go(Route.Mawkibs) else nav.go(Route.ServiceList(c.id)) }, RoundedCornerShape(22.dp)).padding(14.dp),
                ) {
                    Icon3D(categoryIcon(c.id), 40.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(c.labelFa, color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                    Text(if (n > 0) Geo.faDigits("$n") + " مورد" else "هنوز داده‌ای ندارد", color = if (n > 0) Ash.GoldLight else Ash.Muted, style = MaterialTheme.typography.labelMedium)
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
    ScreenScaffold(app.content.categoryLabel(categoryId), onBack) {
        if (items.isEmpty()) {
            EmptyState(categoryIcon(categoryId), "داده‌ای وجود ندارد", "برای این دسته هنوز نقطهٔ تأییدشده یا دادهٔ OSM در محدودهٔ نقشه نداریم.")
            return@ScreenScaffold
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                InfoBanner(if (me == null) "برای مرتب‌سازی بر اساس فاصله، در نقشه «موقعیت من» را فعال کنید." else "مرتب‌شده بر اساس فاصلهٔ مستقیم از آخرین موقعیت شما.")
            }
            items(items.take(300), key = { it.id }) { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ nav.go(Route.MapR(lat = p.lat, lon = p.lon, category = categoryId)) }, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(categoryColors[categoryId] ?: "#B5AA98"))))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name.ifBlank { app.content.categoryLabel(categoryId) + " (بدون نام در OSM)" }, color = Ash.Cream, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                        Text("OSM • تأییدنشده", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    if (me != null) Text(Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, p.lat, p.lon)), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (items.size > 300) item { Text("فقط ۳۰۰ مورد اول نمایش داده شد؛ بقیه روی نقشه هستند.", color = Ash.Muted, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun MawkibsScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    ScreenScaffold("موکب‌ها", onBack) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (app.content.mawkibCount == 0) {
                EmptyState(R.drawable.ic3d_tent, "هنوز موکب تأییدشده‌ای ثبت نشده", "موکب‌ها فصلی‌اند و فقط با منبع معتبر و سال مشخص ثبت می‌شوند. هیچ موکب ساختگی نمایش داده نمی‌شود.")
                InfoBanner("وضعیت منبع: " + app.content.mawkibSourceStatus)
                InfoBanner("تا آن زمان می‌توانید نقاط غذا، آب و استراحت واقعیِ OSM را در بخش خدمات ببینید.")
                ir.ashganharam.app.ui.components.GoldButton("رفتن به خدمات", { nav.tab(Route.Services) }, Modifier.fillMaxWidth())
            } else {
                Text(Geo.faDigits("${app.content.mawkibCount}") + " موکب ثبت‌شده", color = Ash.Cream)
            }
        }
    }
}
