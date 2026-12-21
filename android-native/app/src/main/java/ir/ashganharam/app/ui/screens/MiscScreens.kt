package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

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

val photoCredits get() = listOf(
    PhotoCredit(R.drawable.hero_husayn_night, tr("حرم امام حسین (ع) در شب", "مرقد الإمام الحسين (ع) ليلًا", "Imam Husayn Shrine at night"), "Wadaa alaumry", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:2E1A7056-01.jpg"),
    PhotoCredit(R.drawable.hero_abbas_night, tr("حرم حضرت عباس (ع) در شب", "مرقد أبي الفضل العباس (ع) ليلًا", "Al-Abbas Shrine at night"), "Younis ziyad", "CC BY-SA 4.0", tr("commons.wikimedia.org/wiki/File:العتبة_العباسية_1.jpg", "commons.wikimedia.org/wiki/File:العتبة_العباسية_1.jpg", "commons.wikimedia.org/wiki/File:العتبة_العباسية_1.jpg")),
    PhotoCredit(R.drawable.hero_bayn_dusk, tr("بین‌الحرمین هنگام غروب", "بين الحرمين عند الغروب", "Bayn al-Haramayn at sunset"), tr("ازهر حميد (Azhar Hameed)", "أزهر حميد", "Azhar Hameed"), "CC BY-SA 4.0", tr("commons.wikimedia.org/wiki/File:صورة_من_بين_الحرمين_في_كربلاء.jpg", "commons.wikimedia.org/wiki/File:صورة_من_بين_الحرمين_في_كربلاء.jpg", "commons.wikimedia.org/wiki/File:صورة_من_بين_الحرمين_في_كربلاء.jpg")),
    PhotoCredit(R.drawable.hero_husayn_facade_night, tr("صحن و ایوان حرم امام حسین (ع) در شب", "صحن وإيوان مرقد الإمام الحسين (ع) ليلًا", "Courtyard and iwan of Imam Husayn Shrine at night"), "Sameralhusseini1987", "CC BY-SA 4.0", tr("commons.wikimedia.org/wiki/File:العتبة_الحسينية_المقدسة.jpg", "commons.wikimedia.org/wiki/File:العتبة_الحسينية_المقدسة.jpg", "commons.wikimedia.org/wiki/File:العتبة_الحسينية_المقدسة.jpg")),
    PhotoCredit(R.drawable.hero_abbas_bluehour, tr("حرم حضرت عباس (ع) در ساعت آبی", "مرقد أبي الفضل العباس (ع) في الساعة الزرقاء", "Al-Abbas Shrine at blue hour"), tr("علي محمد الخفاجي (Ali Mohammed al-Khafaji)", "علي محمد الخفاجي", "Ali Mohammed al-Khafaji"), "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:Sg111111.jpg"),
    PhotoCredit(R.drawable.photo_shrine_husayn_1, tr("حرم امام حسین (ع)", "مرقد الإمام الحسين (ع)", "Imam Husayn Shrine"), "Amir Hesaminejad (Tasnim News)", "CC BY 4.0", "commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_01.jpg"),
    PhotoCredit(R.drawable.photo_shrine_husayn_dome, tr("گنبد حرم امام حسین (ع)", "قبة مرقد الإمام الحسين (ع)", "Dome of Imam Husayn Shrine"), "Amir Hesaminejad (Tasnim News)", "CC BY 4.0", "commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_04.jpg"),
    PhotoCredit(R.drawable.photo_shrine_ali_najaf, tr("حرم امیرالمؤمنین (ع)، نجف", "مرقد أمير المؤمنين (ع)، النجف", "Imam Ali Shrine, Najaf"), "Goudarz.memar", "CC BY-SA 4.0", "commons.wikimedia.org/wiki/File:Shrine_of_Imam_Ali_Najaf_August_2023.jpg"),
    PhotoCredit(R.drawable.photo_shrine_husayn_2, tr("داخل حرم امام حسین (ع)", "داخل مرقد الإمام الحسين (ع)", "Inside Imam Husayn Shrine"), "Fars News Agency", "CC BY 4.0", "commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_2.jpg"),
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
                Text(tr("زیارت", "الزيارة", "Ziyarat"), color = Ash.GoldLight, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(tr("مقصد خود را انتخاب کنید", "اختر وجهتك", "Choose your destination"), color = Ash.Cream, style = MaterialTheme.typography.bodyLarge)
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
                        Text(p.city + (if (me != null) " • " + Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, p.lat, p.lon)) + tr(" فاصلهٔ مستقیم", " مسافة مباشرة", " straight-line") else ""), color = Ash.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    Pill(tr("نقشه", "الخريطة", "Map"))
                }
            }
            GoldButton(tr("زیارت‌نامه و اذکار", "الزيارة والأذكار", "Ziyarat and dhikr"), { nav.go(Route.ZiyaratTexts) }, Modifier.fillMaxWidth())
            GoldButton(tr("جهت و فاصله تا حرم", "الاتجاه والمسافة إلى المرقد", "Direction and distance to the shrine"), { nav.go(Route.Routes) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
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
    ScreenScaffold(tr("مسیرها", "المسارات", "Routes"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("مسیریابی پیاده آفلاین است و از راه‌های OpenStreetMap ساخته شده (روی زمین تأیید نشده). اعداد زیر فاصلهٔ مستقیم‌اند؛ برای طول و زمان پیاده‌روی «مسیر پیاده» را بزنید.", "التوجيه مشيًا يعمل دون إنترنت ومبني على طرق OpenStreetMap (غير موثَّقة ميدانيًا). الأرقام أدناه مسافات مباشرة؛ لطول المشي ووقته اضغط «مسار المشي».", "Walking directions work offline and are built from OpenStreetMap paths (not verified on the ground). The numbers below are straight-line; tap «Walking route» for walking length and time."))
            AshCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_compass, 40.dp); Spacer(Modifier.width(10.dp))
                    Column {
                        Text(tr("نجف ← کربلا (حرم به حرم)", "النجف ← كربلاء (من مرقد إلى مرقد)", "Najaf → Karbala (shrine to shrine)"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text(tr("فاصلهٔ مستقیم: ", "المسافة المباشرة: ", "Straight-line distance: ") + Geo.formatDistance(nk) + tr(" به سمت ", " باتجاه ", " towards ") + Geo.compassFa(Geo.bearingDeg(najaf.lat, najaf.lon, husayn.lat, husayn.lon)), color = Ash.Muted)
                    }
                }
                Spacer(Modifier.height(8.dp))
                GoldButton(tr("مسیر پیادهٔ نجف تا کربلا (طریق یا حسین)", "مسار المشي من النجف إلى كربلاء (طريق يا حسين)", "Walk Najaf to Karbala (Ya Husayn road)"), {
                    nav.go(Route.MapR(lat = husayn.lat, lon = husayn.lon, routeTo = true, label = husayn.nameFa, fromLat = najaf.lat, fromLon = najaf.lon))
                }, Modifier.fillMaxWidth())
            }
            if (me == null) {
                GoldButton(tr("استفاده از موقعیت من", "استخدم موقعي", "Use my position"), {
                    if (LocationHelper.hasPermission(context)) me = LocationHelper.lastKnown(context)
                    else launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }, Modifier.fillMaxWidth())
                if (LocationHelper.hasPermission(context)) Text(tr("هنوز موقعیتی ثبت نشده؛ یک بار نقشه را باز کنید و «موقعیت من» را بزنید.", "لم يُسجَّل موقع بعد؛ افتح الخريطة مرة واضغط «موقعي».", "No position yet; open the map once and tap «My location»."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            app.content.holyPlaces.forEach { p ->
                val m = me
                AshCard(Modifier.fillMaxWidth()) {
                    Text(p.nameFa, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                    if (m != null) {
                        val d = Geo.distanceM(m.latitude, m.longitude, p.lat, p.lon)
                        Text(tr("از شما: ", "منك: ", "From you: ") + Geo.formatDistance(d) + tr(" به سمت ", " باتجاه ", " towards ") + Geo.compassFa(Geo.bearingDeg(m.latitude, m.longitude, p.lat, p.lon)), color = Ash.GoldLight)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoldButton(tr("مسیر پیاده", "مسار المشي", "Walking route"), { nav.go(Route.MapR(lat = p.lat, lon = p.lon, routeTo = true, label = p.nameFa)) })
                        GoldButton(tr("نمایش روی نقشه", "عرض على الخريطة", "Show on the map"), { nav.go(Route.MapR(focusId = p.id)) }, color = Ash.Elevated, textColor = Ash.Cream)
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
        ScreenScaffold(tr("گالری", "المعرض", "Gallery"), onBack) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(photoCredits, key = { it.res }) { p ->
                    val ctx = LocalContext.current
                    val img = remember(p.res) { ir.ashganharam.app.core.ImageUtils.resource(ctx, p.res, 720) }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(24.dp)).pressable({ open = p }, RoundedCornerShape(24.dp))) {
                        if (img != null) Image(img, p.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.5f))
                        Column(Modifier.padding(12.dp)) {
                            Text(p.title, color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                            Text(tr("عکس: ", "الصورة: ", "Photo: ") + p.author + " • " + p.license, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                item { Text(tr("همهٔ عکس‌ها از Wikimedia Commons با مجوز آزاد و ذکر نام عکاس.", "كل الصور من Wikimedia Commons برخص حرّة مع ذكر اسم المصوّر.", "All photos are from Wikimedia Commons under free licences, credited to their photographers."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall) }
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
    ScreenScaffold(tr("ذخیره‌ها", "المحفوظات", "Saved"), onBack) {
        if (saved.isEmpty()) {
            EmptyState(R.drawable.ic3d_star, tr("هنوز جایی ذخیره نکرده‌اید", "لم تحفظ أي مكان بعد", "No saved places yet"), tr("روی نقشه یک مکان را لمس کنید و «ذخیره» را بزنید. ذخیره‌ها فقط روی همین گوشی می‌مانند.", "المس مكانًا على الخريطة واضغط «حفظ». تبقى المحفوظات على هذا الهاتف فقط.", "Tap a place on the map and press «Save». Saved places stay on this phone only."))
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
                    Text(tr("حذف", "إزالة", "Remove"), color = Ash.Muted, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { app.settings.toggleSaved(s) }.padding(8.dp))
                }
            }
        }
    }
}

@Composable
fun EssentialsScreen(app: AshganApplication, onBack: () -> Unit) {
    val items by app.settings.essentials.collectAsState()
    var newItem by remember { mutableStateOf("") }
    ScreenScaffold(tr("ضروریات سفر", "مستلزمات السفر", "Travel essentials"), onBack) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                val done = items.count { it.done }
                InfoBanner(tr("فهرست پیشنهادی؛ هر چه بخواهید اضافه یا حذف کنید. ", "قائمة مقترحة؛ أضف أو احذف ما تشاء. ", "A suggested list; add or remove whatever you like. ") + Geo.faDigits("$done") + tr(" از ", " من ", " of ") + Geo.faDigits("${items.size}") + tr(" آماده است.", " جاهزة.", " ready."))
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
                if (newItem.isEmpty()) Text(tr("مورد جدید...", "عنصر جديد...", "New item..."), color = Ash.Muted)
                BasicTextField(newItem, { newItem = it.take(80) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(8.dp))
            GoldButton(tr("افزودن", "إضافة", "Add"), { app.settings.addEssential(newItem); newItem = "" }, enabled = newItem.isNotBlank())
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, nav: Navigator) {
    val team = listOf(
        tr("علی فریدونی", "علي فريدوني", "Ali Fereydouni") to tr("مدیر کل پروژه", "مدير المشروع", "Project lead"),
        tr("امیر عباس عبدی", "أمير عباس عبدي", "Amir Abbas Abdi") to tr("برنامه‌نویس", "مبرمج", "Developer"),
        tr("امیر علی گودورزی", "أمير علي گودرزي", "Amir Ali Goudarzi") to tr("برنامه‌نویس", "مبرمج", "Developer"),
        tr("امیر علی راهنورد", "أمير علي راهنورد", "Amir Ali Rahnavard") to tr("دیباگ و تست", "تصحيح الأخطاء والاختبار", "Debugging and testing"),
    )
    ScreenScaffold(tr("دربارهٔ ما", "من نحن", "About us"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.brand_logo), tr("عاشقان حرم", "عشّاق الحرم", "Ashgan Haram"), contentScale = ContentScale.Fit,
                modifier = Modifier.size(220.dp).clip(RoundedCornerShape(36.dp)).border(1.dp, Ash.Border, RoundedCornerShape(36.dp)))
            Text(tr("همراه آفلاین زائران در سراسر عراق", "رفيق الزوار دون إنترنت في كل العراق", "The offline companion for pilgrims across Iraq"), color = Ash.Muted)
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
            InfoBanner(tr("نسخهٔ پیش‌نمایش. بدون سرور، بدون ثبت‌نام و بدون اینترنت کار می‌کند. برخی بخش‌ها هنوز داده ندارند و این صادقانه در برنامه گفته شده است.", "نسخة تجريبية. تعمل دون خادم ودون تسجيل ودون إنترنت. بعض الأقسام لا بيانات فيها بعد، ويقول التطبيق ذلك بصراحة.", "Preview version. Works with no server, no sign-up and no internet. Some sections have no data yet, and the app says so honestly."))
            GoldButton(tr("مجوزها و منابع", "التراخيص والمصادر", "Licences and sources"), { nav.go(Route.Licenses) }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
        }
    }
}

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val entries = listOf(
        tr("نقشه", "الخريطة", "Map") to tr("داده‌ها © OpenStreetMap contributors (ODbL 1.0)، کاشی‌های Shortbread ساخته‌شده با Planetiler از فایل Geofabrik. سبک نقشه: VersaTiles «eclipse» (MIT). قلم نقشه: Noto Sans (OFL). موتور نقشه: MapLibre Native (BSD-2).", "البيانات © OpenStreetMap contributors (ODbL 1.0)، بلاطات Shortbread مولَّدة بـ Planetiler من مستخرج Geofabrik. نمط الخريطة: VersaTiles «eclipse» (MIT). خط الخريطة: Noto Sans (OFL). محرك الخريطة: MapLibre Native (BSD-2).", "Data © OpenStreetMap contributors (ODbL 1.0); Shortbread tiles built with Planetiler from the Geofabrik extract. Map style: VersaTiles «eclipse» (MIT). Map font: Noto Sans (OFL). Map engine: MapLibre Native (BSD-2)."),
        tr("قرآن", "القرآن", "Quran") to TANZIL_NOTICE,
        tr("اذکار", "الأذكار", "Dhikr") to tr("Seen-Arabic/Morning-And-Evening-Adhkar-DB (MIT) و fitrahive/dua-dhikr (MIT)، برگرفته از Ḥiṣn al-Muslim.", "Seen-Arabic/Morning-And-Evening-Adhkar-DB (MIT) و fitrahive/dua-dhikr (MIT)، مأخوذة من حصن المسلم.", "Seen-Arabic/Morning-And-Evening-Adhkar-DB (MIT) and fitrahive/dua-dhikr (MIT), from Hisn al-Muslim."),
        tr("اسماء الحسنی", "الأسماء الحسنى", "The Beautiful Names") to "my-prayers/muslim-data (Apache-2.0).",
        tr("آیکون‌های سه‌بعدی", "أيقونات ثلاثية الأبعاد", "3D icons") to "Microsoft Fluent Emoji (MIT) — github.com/microsoft/fluentui-emoji",
        tr("قلم برنامه", "خط التطبيق", "App font") to tr("Vazirmatn از صابر راستی‌کردار (SIL Open Font License 1.1).", "Vazirmatn من صابر راستي كردار (SIL Open Font License 1.1).", "Vazirmatn by Saber Rastikerdar (SIL Open Font License 1.1)."),
        tr("عکس‌ها", "الصور", "Photos") to photoCredits.joinToString("\n") { "• " + it.title + ": " + it.author + " (" + it.license + tr(")، Wikimedia Commons", ")، Wikimedia Commons", "), Wikimedia Commons") },
        tr("شبکهٔ آفلاین", "الشبكة دون إنترنت", "Offline network") to tr("Google Nearby Connections (Google Play services). پیام‌ها با کلید EC P-256 در Android Keystore امضا می‌شوند.", "Google Nearby Connections (خدمات Google Play). تُوقَّع الرسائل بمفتاح EC P-256 في Android Keystore.", "Google Nearby Connections (Google Play services). Messages are signed with an EC P-256 key in the Android Keystore."),
        tr("کاروان‌ها", "القوافل", "Caravans") to tr("رمزنگاری: Google Tink (X25519, HKDF؛ Apache-2.0) و AES-256-GCM اندروید. QR: ZXing core (Apache-2.0) و ML Kit Barcode.", "التشفير: Google Tink (X25519, HKDF؛ Apache-2.0) و AES-256-GCM من أندرويد. QR: ZXing core (Apache-2.0) و ML Kit Barcode.", "Encryption: Google Tink (X25519, HKDF; Apache-2.0) and Android AES-256-GCM. QR: ZXing core (Apache-2.0) and ML Kit Barcode."),
        tr("مسیریابی پیاده", "التوجيه مشيًا", "Walking routes") to tr("گراف پیادهٔ سراسر عراق از راه‌های OpenStreetMap (ODbL 1.0، © OpenStreetMap contributors)، استخراج‌شده از فایل Geofabrik عراق ۲۰۲۶-۱۲-۰۱.", "شبكة مشي مبنية من طرق OpenStreetMap (ODbL 1.0، © OpenStreetMap contributors) لكل العراق، مستخرجة من ملف Geofabrik للعراق ٢٠٢٦-١٢-٠١.", "Walking graph built from OpenStreetMap paths (ODbL 1.0, © OpenStreetMap contributors) for all of Iraq, from the Geofabrik Iraq extract 2026-12-01."),
    )
    ScreenScaffold(tr("مجوزها و منابع", "التراخيص والمصادر", "Licences and sources"), onBack) {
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
