package ir.ashganharam.app.ui.screens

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

/** Hero photo decoded once at the right size off the main thread (no full-size decode per page). */
@androidx.compose.runtime.Composable
fun rememberHeroBitmap(res: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val max = ir.ashganharam.app.core.LocalPerf.current.photoMaxPx
    val state = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, res, max) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ir.ashganharam.app.core.ImageUtils.resource(context, res, max) }
    }
    return state.value
}

private data class HomeTile(val label: String, val icon: Int, val route: Route)

@Composable
fun HomeScreen(app: AshganApplication, nav: Navigator) {
    val reduce = LocalReduceMotion.current
    val pager = rememberPagerState(initialPage = nav.heroIndex.coerceIn(0, heroPhotos.size - 1)) { heroPhotos.size }
    LaunchedEffect(pager) { androidx.compose.runtime.snapshotFlow { pager.currentPage }.collect { nav.heroIndex = it } }
    LaunchedEffect(reduce) {
        if (reduce) return@LaunchedEffect
        while (true) {
            delay(6000)
            if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % heroPhotos.size, animationSpec = androidx.compose.animation.core.tween(700))
        }
    }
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
            HomeTile("نقشه", R.drawable.ic3d_world_map, Route.MapR()),
            HomeTile("اضطراری", R.drawable.ic3d_police_car_light, Route.Emergency),
            HomeTile("خدمات", R.drawable.ic3d_open_hands, Route.Services),
            HomeTile("همراهان", R.drawable.ic3d_busts_in_silhouette, Route.Companions),
            HomeTile("قرآن", R.drawable.ic3d_open_book, Route.Quran),
            HomeTile("زیارت‌نامه", R.drawable.ic3d_prayer_beads, Route.ZiyaratTexts),
            HomeTile("مسیرها", R.drawable.ic3d_compass, Route.Routes),
            HomeTile("گالری", R.drawable.ic3d_mosque, Route.Gallery),
            HomeTile("ذخیره‌ها", R.drawable.ic3d_star, Route.Saved),
            HomeTile("ضروریات", R.drawable.ic3d_backpack, Route.Essentials),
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
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { heroPhotos[it] }) { page ->
                val bmp = rememberHeroBitmap(heroPhotos[page])
                if (bmp != null) Image(
                    bmp, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().sharedHero("hero-$page"),
                ) else Box(Modifier.fillMaxSize().background(Ash.Surface))
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.45f to Color.Transparent, 1f to Ash.Bg.copy(alpha = 0.92f))))
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("السلام علیک یا اباعبدالله الحسین", color = Ash.GoldLight, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineSmall)
                Text("(ع)", color = Ash.GoldLight, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                GoldButton("شروع زیارت", { nav.go(Route.Pilgrimage) }, Modifier.width(210.dp))
                Spacer(Modifier.height(16.dp))
                PagerDots(pager)
            }
        }

        Spacer(Modifier.height(14.dp))
        // Mesh status + nearby SOS
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                .pressable({ nav.go(Route.Companions) }, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp).animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon3D(R.drawable.ic3d_antenna_bars, 28.dp)
            Spacer(Modifier.width(10.dp))
            val statusText = when {
                !mesh.running -> "شبکهٔ آفلاین خاموش است — برای روشن کردن بزنید"
                mesh.connectedCount == 0 -> "شبکهٔ آفلاین روشن است؛ در حال جست‌وجوی گوشی‌های نزدیک..."
                else -> "شبکهٔ آفلاین: " + Geo.faDigits("${mesh.connectedCount}") + " گوشی نزدیک متصل"
            }
            Text(statusText, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (mesh.running && mesh.connectedCount > 0) Ash.Green else if (mesh.running) Ash.Gold else Ash.Muted))
        }
        AnimatedVisibility(activeSos.first.isNotEmpty(), enter = fadeIn() + expandVertically()) {
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Red.copy(alpha = 0.16f))
                    .border(1.dp, Ash.Red, RoundedCornerShape(18.dp)).pressable({ nav.go(Route.Emergency) }, RoundedCornerShape(18.dp)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon3D(R.drawable.ic3d_police_car_light, 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(Geo.faDigits("${activeSos.first.size}") + " درخواست کمک باز" + (if (activeSos.second > 0) " (" + Geo.faDigits("${activeSos.second}") + " نزدیک شما)" else "") +
                    " — مشاهده و کمک", color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
            }
        }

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
            WideTile("موکب‌ها", R.drawable.ic3d_tent, Modifier.weight(1f).enterStagger(10)) { nav.go(Route.Mawkibs) }
            WideTile("پیام و کاروان", R.drawable.ic3d_speech_balloon, Modifier.weight(1f).enterStagger(11)) { nav.go(Route.Chat) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** Page dots read the pager state here, so a page change only recomposes the dots, not the whole home screen. */
@Composable
private fun PagerDots(pager: androidx.compose.foundation.pager.PagerState) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(heroPhotos.size) { i ->
            val selected = pager.currentPage == i
            val w by animateDpAsState(if (selected) 22.dp else 8.dp, label = "dot")
            Box(Modifier.size(w, 8.dp).clip(CircleShape).background(if (selected) Ash.GoldLight else Ash.Muted.copy(alpha = 0.6f)))
        }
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
