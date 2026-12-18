package ir.ashganharam.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.BuildConfigInfo
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.core.SavedPlace
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.Pill
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.components.sharedContainer
import ir.ashganharam.app.ui.components.sharedHero
import ir.ashganharam.app.ui.theme.Ash

data class PhotoCredit(val res: Int, val title: String, val author: String, val license: String, val url: String)

val photoCredits = listOf(
    PhotoCredit(R.drawable.hero_husayn_night, "حرم امام حسین (ع) در شب", "Wadaa alaumry", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:2E1A7056-01.jpg"),
    PhotoCredit(R.drawable.hero_abbas_night, "حرم حضرت عباس (ع) در شب", "Younis ziyad", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:العتبة_العباسية_1.jpg"),
    PhotoCredit(R.drawable.hero_bayn_dusk, "بین‌الحرمین هنگام غروب", "ازهر حميد (Azhar Hameed)", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:صورة_من_بين_الحرمين_في_كربلاء.jpg"),
    PhotoCredit(R.drawable.hero_husayn_facade_night, "صحن و ایوان حرم امام حسین (ع) در شب", "Sameralhusseini1987", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:العتبة_الحسينية_المقدسة.jpg"),
    PhotoCredit(R.drawable.hero_abbas_bluehour, "حرم حضرت عباس (ع) در ساعت آبی", "علي محمد الخفاجي (Ali Mohammed al-Khafaji)", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:Sg111111.jpg"),
    PhotoCredit(R.drawable.photo_shrine_husayn_1, "حرم امام حسین (ع)", "Amir Hesaminejad (Tasnim News)", "CC BY 4.0", "commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_01.jpg"),
    PhotoCredit(R.drawable.photo_shrine_husayn_dome, "گنبد حرم امام حسین (ع)", "Amir Hesaminejad (Tasnim News)", "CC BY 4.0", "commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_04.jpg"),
    PhotoCredit(R.drawable.photo_shrine_ali_najaf, "حرم امیرالمؤمنین (ع)، نجف", "Goudarz.memar", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:Shrine_of_Imam_Ali_Najaf_August_2023.jpg"),
    PhotoCredit(R.drawable.photo_shrine_husayn_2, "داخل حرم امام حسین (ع)", "Fars News Agency", "CC BY 4.0", "commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_2.jpg"),
)

@Composable
fun PilgrimageScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val me = remember { LocationHelper.lastKnown(context) }
    val idx = nav.heroIndex.coerceIn(0, heroPhotos.size - 1)
    Column(Modifier.fillMaxSize().background(Ash.Bg).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.1f)) {
            rememberHeroBitmap(heroPhotos[idx])?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().sharedHero("hero-$idx")) }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.5f to Color.Transparent, 1f to Ash.Bg)))
            Box(Modifier.systemBarsPadding().padding(8.dp).size(44.dp).clip(CircleShape).background(Ash.Bg.copy(alpha = 0.6f)).pressable(onBack, CircleShape), contentAlignment = Alignment.Center) {
                Text("→", color = Ash.Cream, fontSize = 22.sp)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                Text("زیارت", color = Ash.GoldLight, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("مقصد خود را انتخاب کنید", color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            app.content.holyPlaces.forEachIndexed { i, p ->
                Row(
                    Modifier.fillMaxWidth().enterStagger(i).clip(RoundedCornerShape(22.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(22.dp))
                        .pressable({ nav.go(Route.MapR(focusId = p.id)) }, RoundedCornerShape(22.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val thumb = remember(p.photoRes) { p.photoRes?.let { ir.ashganharam.app.core.ImageUtils.resource(context, it, 192) } }
                    if (thumb != null) Image(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.nameFa, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text(p.city + (if (me != null) " • " + Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, p.lat, p.lon)) + " فاصلهٔ مستقیم" else ""), color = Ash.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Pill("نقشه")
                }
            }
            GoldButton("زیارت‌نامه و اذکار", { nav.go(Route.ZiyaratTexts) }, Modifier.fillMaxWidth())
            GoldButton("جهت و فاصله تا حرم", { nav.go(Route.Routes) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun RoutesScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    var me by remember { mutableStateOf(LocationHelper.lastKnown(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { me = LocationHelper.lastKnown(context) }
    val najaf = app.content.holyPlaces.first { it.id == "holy-ali" }
    val husayn = app.content.holyPlaces.first { it.id == "holy-husayn" }
    val nk = Geo.distanceM(najaf.lat, najaf.lon, husayn.lat, husayn.lon)
    ScreenScaffold("مسیرها", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner("مسیریابی پیاده آفلاین است و از راه‌های OpenStreetMap ساخته شده (روی زمین تأیید نشده). اعداد زیر فاصلهٔ مستقیم‌اند؛ برای طول و زمان پیاده‌روی «مسیر پیاده» را بزنید.")
            AshCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_compass, 40.dp); Spacer(Modifier.width(10.dp))
                    Column {
                        Text("نجف ← کربلا (حرم به حرم)", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text("فاصلهٔ مستقیم: " + Geo.formatDistance(nk) + " به سمت " + Geo.compassFa(Geo.bearingDeg(najaf.lat, najaf.lon, husayn.lat, husayn.lon)), color = Ash.Muted)
                    }
                }
                Spacer(Modifier.height(8.dp))
                GoldButton("مسیر پیادهٔ نجف تا کربلا (طریق یا حسین)", {
                    nav.go(Route.MapR(lat = husayn.lat, lon = husayn.lon, routeTo = true, label = husayn.nameFa, fromLat = najaf.lat, fromLon = najaf.lon))
                }, Modifier.fillMaxWidth())
            }
            if (me == null) {
                GoldButton("استفاده از موقعیت من", {
                    if (LocationHelper.hasPermission(context)) me = LocationHelper.lastKnown(context)
                    else launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, Modifier.fillMaxWidth())
                if (LocationHelper.hasPermission(context)) Text("هنوز موقعیتی ثبت نشده؛ یک بار نقشه را باز کنید و «موقعیت من» را بزنید.", color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            app.content.holyPlaces.forEach { p ->
                val m = me
                AshCard(Modifier.fillMaxWidth()) {
                    Text(p.nameFa, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                    if (m != null) {
                        val d = Geo.distanceM(m.latitude, m.longitude, p.lat, p.lon)
                        Text("از شما: " + Geo.formatDistance(d) + " به سمت " + Geo.compassFa(Geo.bearingDeg(m.latitude, m.longitude, p.lat, p.lon)), color = Ash.GoldLight)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton("مسیر پیاده", { nav.go(Route.MapR(lat = p.lat, lon = p.lon, routeTo = true, label = p.nameFa)) })
                        GoldButton("نمایش روی نقشه", { nav.go(Route.MapR(focusId = p.id)) }, color = Ash.Elevated, textColor = Ash.Cream)
                    }
                }
            }
        }
    }
}

@Composable
fun GalleryScreen(app: AshganApplication, onBack: () -> Unit) {
    var open by remember { mutableStateOf<PhotoCredit?>(null) }
    Box(Modifier.fillMaxSize()) {
        ScreenScaffold("گالری", onBack) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(photoCredits, key = { it.res }) { p ->
                    val ctx = LocalContext.current
                    val img = remember(p.res) { ir.ashganharam.app.core.ImageUtils.resource(ctx, p.res, 720) }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).pressable({ open = p }, RoundedCornerShape(24.dp))) {
                        if (img != null) Image(img, p.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f))
                        Column(Modifier.padding(12.dp)) {
                            Text(p.title, color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                            Text("عکس: " + p.author + " • " + p.license, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                item { Text("همهٔ عکس‌ها از Wikimedia Commons با مجوز آزاد و ذکر نام عکاس.", color = Ash.Muted, style = MaterialTheme.typography.bodySmall) }
            }
        }
        AnimatedVisibility(open != null, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
            val p = open
            if (p != null) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f)).clickable { open = null }, contentAlignment = Alignment.Center) {
                Image(painterResource(p.res), p.title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
                Text(p.title + "\n" + p.author + " • " + p.license + "\n" + p.url, color = Ash.Cream, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(16.dp))
            }
        }
    }
}

@Composable
fun SavedScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val saved by app.settings.saved.collectAsState()
    ScreenScaffold("ذخیره‌ها", onBack) {
        if (saved.isEmpty()) {
            EmptyState(R.drawable.ic3d_star, "هنوز جایی ذخیره نکرده‌اید", "روی نقشه یک مکان را لمس کنید و «ذخیره» را بزنید. ذخیره‌ها فقط روی همین گوشی می‌مانند.")
            return@ScreenScaffold
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(saved, key = { _, it -> it.id }) { i, s: SavedPlace ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ nav.go(Route.MapR(lat = s.lat, lon = s.lon)) }, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon3D(if (s.kind == "holy") R.drawable.ic3d_mosque else categoryIcon(s.kind), 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(s.name, color = Ash.Cream, modifier = Modifier.weight(1f))
                    Text("حذف", color = Ash.Muted, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { app.settings.toggleSaved(s) }.padding(8.dp))
                }
            }
        }
    }
}

@Composable
fun EssentialsScreen(app: AshganApplication, onBack: () -> Unit) {
    val items by app.settings.essentials.collectAsState()
    var newItem by remember { mutableStateOf("") }
    ScreenScaffold("ضروریات سفر", onBack) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                val done = items.count { it.done }
                InfoBanner("فهرست پیشنهادی؛ هر چه بخواهید اضافه یا حذف کنید. " + Geo.faDigits("$done") + " از " + Geo.faDigits("${items.size}") + " آماده است.")
            }
            items(items, key = { it.id }) { e ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(e.done, { app.settings.toggleEssential(e.id) }, colors = CheckboxDefaults.colors(checkedColor = Ash.Green))
                    Text(e.label, color = if (e.done) Ash.Muted else Ash.Cream, modifier = Modifier.weight(1f))
                    Text("×", color = Ash.Muted, fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { app.settings.removeEssential(e.id) }.padding(10.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(14.dp)) {
                if (newItem.isEmpty()) Text("مورد جدید...", color = Ash.Muted)
                BasicTextField(newItem, { newItem = it.take(80) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            GoldButton("افزودن", { app.settings.addEssential(newItem); newItem = "" }, enabled = newItem.isNotBlank())
        }
    }
}

@Composable
fun ProfileScreen(app: AshganApplication, nav: Navigator) {
    val scale by app.settings.textScale.collectAsState()
    val reduce by app.settings.reduceMotion.collectAsState()
    ScreenScaffold("پروفایل و تنظیمات", null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileHeaderCard(app) { nav.go(Route.ProfileEdit) }
            AshCard(Modifier.fillMaxWidth()) {
                Text("اندازهٔ متن", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text("نمونه: السلام علیک یا اباعبدالله", color = Ash.Muted)
                Slider(scale, { app.settings.setTextScale(it) }, valueRange = 0.85f..1.4f, steps = 10,
                    colors = SliderDefaults.colors(thumbColor = Ash.Gold, activeTrackColor = Ash.Gold, inactiveTrackColor = Ash.Elevated))
                Text(Geo.faDigits("${(scale * 100).toInt()}") + "٪", color = Ash.GoldLight)
            }
            AshCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("کاهش حرکت و انیمیشن", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text("برای راحتی چشم و صرفه‌جویی در باتری", color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(reduce, { app.settings.setReduceMotion(it) }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Gold, checkedThumbColor = Ash.Bg))
                }
            }
            MeshControlCard(app)
            UpdateCard()
            listOf(
                Triple("موکب‌ها (ثبت موکب من)", R.drawable.ic3d_tent, Route.Mawkibs),
                Triple("کاروان‌ها", R.drawable.ic3d_busts_in_silhouette, Route.Caravans),
                Triple("ذخیره‌ها", R.drawable.ic3d_star, Route.Saved),
                Triple("ضروریات سفر", R.drawable.ic3d_backpack, Route.Essentials),
                Triple("دربارهٔ ما", R.drawable.ic3d_information, Route.About),
                Triple("مجوزها و منابع", R.drawable.ic3d_bookmark, Route.Licenses),
            ).forEach { (t, ic, r) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ nav.go(r) }, RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Icon3D(ic, 30.dp); Spacer(Modifier.width(12.dp)); Text(t, color = Ash.Cream, modifier = Modifier.weight(1f)); Text("‹", color = Ash.Muted, fontSize = 22.sp) }
            }
            Text("نسخهٔ " + BuildConfigInfo.VERSION, color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, nav: Navigator) {
    val team = listOf(
        "علی فریدونی" to "مدیر کل پروژه",
        "امیر عباس عبدی" to "برنامه‌نویس",
        "امیر علی گودورزی" to "برنامه‌نویس",
        "امیر علی راهنورد" to "دیباگ و تست",
    )
    ScreenScaffold("دربارهٔ ما", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.brand_logo), "عاشقان حرم", contentScale = ContentScale.Fit,
                modifier = Modifier.size(168.dp).clip(RoundedCornerShape(36.dp)).border(1.dp, Ash.Border, RoundedCornerShape(36.dp)))
            Text("همراه آفلاین زائران کربلا و نجف", color = Ash.Muted)
            AshCard(Modifier.fillMaxWidth()) {
                Text("ASMAN STUDIO", color = Ash.Gold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                team.forEachIndexed { i, (name, role) ->
                    Row(Modifier.fillMaxWidth().enterStagger(i).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Ash.Elevated).border(1.dp, Ash.Gold.copy(alpha = 0.6f), CircleShape), contentAlignment = Alignment.Center) {
                            Text(name.take(1), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column { Text(name, color = Ash.Cream, style = MaterialTheme.typography.titleSmall); Text(role, color = Ash.Muted, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            InfoBanner("نسخهٔ پیش‌نمایش. بدون سرور، بدون ثبت‌نام و بدون اینترنت کار می‌کند. برخی بخش‌ها هنوز داده ندارند و این صادقانه در برنامه گفته شده است.")
            GoldButton("مجوزها و منابع", { nav.go(Route.Licenses) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
        }
    }
}

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val entries = listOf(
        "نقشه" to "داده‌ها © OpenStreetMap contributors (ODbL 1.0)، کاشی‌های Shortbread از Geofabrik. سبک نقشه: VersaTiles «eclipse» (MIT). قلم نقشه: Noto Sans (OFL). موتور نقشه: MapLibre Native (BSD-2).",
        "قرآن" to TANZIL_NOTICE,
        "اذکار" to "Seen-Arabic/Morning-And-Evening-Adhkar-DB (MIT) و fitrahive/dua-dhikr (MIT)، برگرفته از Ḥiṣn al-Muslim.",
        "اسماء الحسنی" to "my-prayers/muslim-data (Apache-2.0).",
        "آیکون‌های سه‌بعدی" to "Microsoft Fluent Emoji (MIT) — github.com/microsoft/fluentui-emoji",
        "قلم برنامه" to "Vazirmatn از صابر راستی‌کردار (SIL Open Font License 1.1).",
        "عکس‌ها" to photoCredits.joinToString("\n") { "• " + it.title + ": " + it.author + " (" + it.license + ")، Wikimedia Commons" },
        "شبکهٔ آفلاین" to "Google Nearby Connections (Google Play services). پیام‌ها با کلید EC P-256 در Android Keystore امضا می‌شوند.",
        "کاروان‌ها" to "رمزنگاری: Google Tink (X25519, HKDF؛ Apache-2.0) و AES-256-GCM اندروید. QR: ZXing core (Apache-2.0).",
        "مسیریابی پیاده" to "گراف پیاده از راه‌های OpenStreetMap (ODbL 1.0، © OpenStreetMap contributors)، استخراج‌شده از فایل Geofabrik عراق ۲۰۲۶-۱۲-۰۱.",
    )
    ScreenScaffold("مجوزها و منابع", onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(entries) { (t, b) ->
                AshCard(Modifier.fillMaxWidth()) {
                    Text(t, color = Ash.GoldLight, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(b, color = Ash.Cream, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrRtl))
                }
            }
        }
    }
}
