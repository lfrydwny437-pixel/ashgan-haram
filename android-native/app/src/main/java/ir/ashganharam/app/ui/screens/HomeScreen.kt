package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.enterStagger
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.components.sharedHero
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/** Night photos of Karbala (Wikimedia Commons, credited in the gallery and licences screen). */
val heroPhotos = listOf(
    R.drawable.hero_husayn_night,
    R.drawable.hero_abbas_night,
    R.drawable.hero_bayn_dusk,
    R.drawable.hero_husayn_facade_night,
    R.drawable.hero_abbas_bluehour,
)

/** The few hero photos stay decoded while the app runs, so the endless carousel never decodes the same photo twice. */
object HeroBitmapCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, androidx.compose.ui.graphics.ImageBitmap>()
    fun get(res: Int, max: Int) = map["$res@$max"]
    fun put(res: Int, max: Int, b: androidx.compose.ui.graphics.ImageBitmap) { if (map.size < 12) map["$res@$max"] = b }
}

/** Hero photo decoded once at the right size off the main thread (no full-size decode per page). */
@androidx.compose.runtime.Composable
fun rememberHeroBitmap(res: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val max = ir.ashganharam.app.core.LocalPerf.current.photoMaxPx
    val state = androidx.compose.runtime.produceState(HeroBitmapCache.get(res, max), res, max) {
        if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ir.ashganharam.app.core.ImageUtils.resource(context, res, max)?.also { HeroBitmapCache.put(res, max, it) }
        }
    }
    return state.value
}

private data class HomeTile(val label: String, val icon: Int, val route: Route)

@Composable
fun HomeScreen(app: AshganApplication, nav: Navigator) {
    val reduce = LocalReduceMotion.current
    val mesh by app.mesh.state.collectAsState()
    val (sosCards, sosNow) = rememberSosCards(app)
    val context = androidx.compose.ui.platform.LocalContext.current
    val activeSos = remember(sosCards, sosNow) {
        val me = ir.ashganharam.app.core.LocationHelper.lastKnown(context)
        sosCards.filter { !it.view.isClosed && it.view.requesterKey != ir.ashganharam.app.mesh.MeshIdentity.senderKeyId }
            .let { open -> open to open.count { ir.ashganharam.app.core.sos.SosTargeting.shouldAlert(it.view, ir.ashganharam.app.mesh.MeshIdentity.senderKeyId, me?.latitude, me?.longitude, sosNow) } }
    }

    val tiles = remember {
        listOf(
            HomeTile(tr("نقشه", "الخريطة", "Map"), R.drawable.ic3d_world_map, Route.MapR()),
            HomeTile(tr("اضطراری", "الطوارئ", "Emergency"), R.drawable.ic3d_police_car_light, Route.Emergency),
            HomeTile(tr("ایمنی فردی", "السلامة", "Safety"), R.drawable.ic3d_shield, Route.Safety),
            HomeTile(tr("امداد", "الإغاثة", "Rescue"), R.drawable.ic3d_ambulance, Route.Rescue),
            HomeTile(tr("مسیر و همراه", "الطريق والرفاق", "Walk & find"), R.drawable.ic3d_footprints, Route.Walk),
            HomeTile(tr("سلامت و سفر", "الصحة والسفر", "Health & travel"), R.drawable.ic3d_medical_symbol, Route.Health),
            HomeTile(tr("تقویم اربعین", "تقويم الأربعين", "Arbaeen calendar"), R.drawable.ic3d_crescent_moon, Route.CalendarR),
            // v1.13 (owner): «همراهان» is now a bottom tab; «خدمات» takes its old slot here, and the freed slot holds the new border hub.
            HomeTile(tr("مرز و بازگشت", "الحدود والعودة", "Border & return"), R.drawable.ic3d_passport_control, Route.Border),
            HomeTile(tr("خدمات", "الخدمات", "Services"), R.drawable.ic3d_open_hands, Route.Services),
            HomeTile(tr("قرآن", "القرآن", "Quran"), R.drawable.ic3d_open_book, Route.Quran),
            HomeTile(tr("زیارت‌نامه", "الزيارة", "Ziyarat"), R.drawable.ic3d_prayer_beads, Route.ZiyaratTexts),
            HomeTile(tr("اوقات شرعی و قبله", "الصلاة والقبلة", "Prayer & Qibla"), R.drawable.ic3d_kaaba, Route.Prayer),
            HomeTile(tr("مسیرها", "المسارات", "Routes"), R.drawable.ic3d_compass, Route.Routes),
            HomeTile(tr("گالری", "المعرض", "Gallery"), R.drawable.ic3d_mosque, Route.Gallery),
            HomeTile(tr("ذخیره‌ها", "المحفوظات", "Saved"), R.drawable.ic3d_star, Route.Saved),
            HomeTile(tr("ضروریات", "المستلزمات", "Essentials"), R.drawable.ic3d_backpack, Route.Essentials),
            HomeTile(tr("گمشده‌ها", "المفقودات", "Lost items"), R.drawable.ic3d_magnifying_glass, Route.LostFound),
            HomeTile(tr("عربی سفر", "عبارات", "Arabic"), R.drawable.ic3d_speaking_head, Route.Phrases),
            HomeTile(tr("پول عراق", "الدينار", "Dinar"), R.drawable.ic3d_money_bag, Route.Currency),
            HomeTile(tr("پیام‌رسان و تماس", "المراسلة والمكالمات", "Messenger & calls"), R.drawable.ic3d_speech_balloon, Route.Contacts),
        )
    }

    Column(Modifier.fillMaxSize().background(Ash.Bg).verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        // Hero carousel
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.86f)
                .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp, topStart = 28.dp, topEnd = 28.dp))
                .border(1.dp, Ash.Border, RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp, topStart = 28.dp, topEnd = 28.dp))
        ) {
            HeroCarousel(nav, Modifier.fillMaxSize()) { heroPagerState, heroProgress ->
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.45f to Color.Transparent, 1f to Ash.Bg.copy(alpha = 0.92f))))
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr("السلام علیک یا اباعبدالله الحسین", "السلام عليك يا أبا عبد الله الحسين", "السلام عليك يا أبا عبد الله الحسين"), color = Ash.GoldLight, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineSmall)
                Text(tr("(ع)", "(ع)", "(ع)"), color = Ash.GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                GoldButton(tr("شروع زیارت", "ابدأ الزيارة", "Begin ziyarat"), { nav.go(Route.Pilgrimage) }, Modifier.width(210.dp))
                Spacer(Modifier.height(16.dp))
                HeroIndicator(heroPagerState, heroProgress)
            }
            }
        }

        Spacer(Modifier.height(14.dp))
        // Mesh status + nearby SOS
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                .pressable({ nav.tab(Route.Companions) }, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp).animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon3D(R.drawable.ic3d_antenna_bars, 28.dp)
            Spacer(Modifier.width(10.dp))
            val statusText = when {
                !mesh.running -> tr("شبکهٔ آفلاین خاموش است — برای روشن کردن بزنید", "الشبكة دون إنترنت متوقفة — اضغط للتشغيل", "Offline network is off — tap to turn on")
                mesh.connectedCount == 0 -> tr("شبکهٔ آفلاین روشن است؛ در حال جست‌وجوی گوشی‌های نزدیک...", "الشبكة دون إنترنت تعمل؛ جارٍ البحث عن هواتف قريبة...", "Offline network on; looking for nearby phones...")
                else -> tr("شبکهٔ آفلاین: ", "الشبكة دون إنترنت: ", "Offline network: ") + Geo.faDigits("${mesh.connectedCount}") + tr(" گوشی نزدیک متصل", " هاتف قريب متصل", " nearby phones connected")
            }
            Text(statusText, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (mesh.running && mesh.connectedCount > 0) Ash.Green else if (mesh.running) Ash.Gold else Ash.Muted))
        }
        Spacer(Modifier.height(10.dp))
        DualClock(Modifier.align(Alignment.CenterHorizontally))
        AnimatedVisibility(activeSos.first.isNotEmpty(), enter = fadeIn() + expandVertically()) {
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Red.copy(alpha = 0.16f))
                    .border(1.dp, Ash.Red, RoundedCornerShape(18.dp)).pressable({ nav.go(Route.Emergency) }, RoundedCornerShape(18.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon3D(R.drawable.ic3d_police_car_light, 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(Geo.faDigits("${activeSos.first.size}") + tr(" درخواست کمک باز", " طلب مساعدة مفتوح", " open help requests") + (if (activeSos.second > 0) " (" + Geo.faDigits("${activeSos.second}") + tr(" نزدیک شما)", " قريب منك)", " near you)") else "") +
                    tr(" — مشاهده و کمک", " — عرض ومساعدة", " — view and help"), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
            }
        }

        FeedbackHomeCards(app, nav)
        Spacer(Modifier.height(16.dp))
        tiles.chunked(5).forEachIndexed { row, chunk ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chunk.forEachIndexed { col, t ->
                    Column(
                        Modifier.weight(1f).enterStagger(row * 5 + col)
                            .clip(RoundedCornerShape(26.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(26.dp))
                            .pressable({ nav.go(t.route) }, RoundedCornerShape(26.dp)).padding(vertical = 14.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon3D(t.icon, 40.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(t.label, color = Ash.Cream, style = MaterialTheme.typography.labelMedium, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WideTile(tr("موکب‌ها", "المواكب", "Mawkibs"), R.drawable.ic3d_tent, Modifier.weight(1f).enterStagger(14)) { nav.go(Route.Mawkibs) }
            WideTile(tr("پیام و کاروان", "الرسائل والقافلة", "Messages & caravan"), R.drawable.ic3d_speech_balloon, Modifier.weight(1f).enterStagger(14)) { nav.go(Route.Chat) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun WideTile(label: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(26.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(26.dp))
            .pressable(onClick, RoundedCornerShape(26.dp)).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon3D(icon, 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, color = Ash.GoldLight, style = MaterialTheme.typography.titleMedium)
    }
}

/** v1.14: gentle one-time feedback prompt after 3 days of use, and a reminder when queued feedback can be sent. */
@Composable
private fun FeedbackHomeCards(app: AshganApplication, nav: Navigator) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val items by app.feedback.items.collectAsState()
    var show by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(ir.ashganharam.app.core.feedback.Feedback.shouldPrompt(app.feedback.firstUse, System.currentTimeMillis(), app.feedback.prompted)) }
    val queued = items.count { it.queued }
    val online = androidx.compose.runtime.remember(queued) { queued > 0 && isOnline(context) }
    AnimatedVisibility(show, enter = fadeIn() + expandVertically(), exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically()) {
        Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Gold.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon3D(R.drawable.ic3d_speech_balloon, 30.dp); Spacer(Modifier.width(10.dp))
                Text(tr("چند روز است با «عاشقان حرم» همراهید. نظرتان چیست؟", "مرّت أيام وأنت مع «عشّاق الحرم». ما رأيك؟", "You've used Ashgan Haram for a few days. What do you think?"), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldButton(tr("نظر می‌دهم", "أعطي رأيي", "Give feedback"), { app.feedback.prompted = true; show = false; nav.go(Route.FeedbackR) }, Modifier.weight(1f))
                GoldButton(tr("نه، ممنون", "لا، شكرًا", "No thanks"), { app.feedback.prompted = true; show = false }, Modifier.weight(1f), color = Ash.Elevated, textColor = Ash.Muted)
            }
        }
    }
    AnimatedVisibility(online && !show, enter = fadeIn() + expandVertically()) {
        Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
            .pressable({ nav.go(Route.FeedbackR) }, RoundedCornerShape(18.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_envelope, 28.dp); Spacer(Modifier.width(10.dp))
            Text(Geo.faDigits("$queued") + tr(" نظر در صف؛ اینترنت وصل است — بفرستید", " رأي في الطابور؛ الإنترنت متاح — أرسل", " queued feedback; you're online — send"), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
