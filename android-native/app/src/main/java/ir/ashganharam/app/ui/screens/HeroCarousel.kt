package ir.ashganharam.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.components.sharedHero
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlin.math.abs

/** How long one photo stays before the carousel moves on by itself. */
const val HERO_SLIDE_MS = 4500L
private const val LOOPS = 1000

/**
 * Self-moving hero carousel:
 *  - slides by itself every [HERO_SLIDE_MS], forever (a very long virtual page range, so it loops in both directions);
 *  - pauses while a finger is on it (and while the user swipes; swiping still works);
 *  - each photo slowly zooms and pans (Ken Burns, direction alternates per photo), with parallax + crossfade between
 *    photos and an animated indicator whose active dot fills up until the next slide;
 *  - Reduce motion: no automatic movement, no zoom, no parallax. Low-RAM ("lite") phones: auto-slide stays, the
 *    Ken Burns zoom and parallax are off.
 * Returns the pager so the caller can place the indicator.
 */
@Composable
fun HeroCarousel(nav: Navigator, modifier: Modifier = Modifier, overlay: @Composable androidx.compose.foundation.layout.BoxScope.(PagerState, Animatable<Float, *>) -> Unit) {
    val reduce = LocalReduceMotion.current
    val lite = LocalPerf.current.lite
    val n = heroPhotos.size
    val pager = rememberPagerState(initialPage = n * (LOOPS / 2) + nav.heroIndex.coerceIn(0, n - 1)) { n * LOOPS }
    val progress = remember { Animatable(0f) }
    var touching by remember { mutableStateOf(false) }
    val dragged by pager.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { nav.heroIndex = it % n } }

    // Auto-slide: restarts (from 0) after every touch, swipe or page change.
    LaunchedEffect(reduce, touching, dragged, pager.settledPage) {
        progress.snapTo(0f)
        if (reduce || touching || dragged) return@LaunchedEffect
        progress.animateTo(1f, tween(HERO_SLIDE_MS.toInt(), easing = LinearEasing))
        pager.animateScrollToPage(pager.currentPage + 1, animationSpec = tween(if (lite) 600 else 1100, easing = FastOutSlowInEasing))
    }

    Box(modifier.pointerInput(Unit) {
        // Observe touches without consuming them, so the pager still gets its swipes.
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touching = true
            do { val e = awaitPointerEvent(PointerEventPass.Initial) } while (e.changes.any { it.pressed })
            touching = false
        }
    }) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { page ->
            val real = page % n
            val bmp = rememberHeroBitmap(heroPhotos[real])
            val kb = remember { Animatable(0f) }
            val current = pager.currentPage == page
            LaunchedEffect(current, reduce, lite) {
                if (reduce || lite) { kb.snapTo(0f); return@LaunchedEffect }
                if (current) { kb.snapTo(0f); kb.animateTo(1f, tween((HERO_SLIDE_MS * 2.2).toInt(), easing = LinearEasing)) }
            }
            val dir = if (real % 2 == 0) 1f else -1f
            if (bmp != null) Image(
                bmp, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().sharedHero("hero-$real").graphicsLayer {
                    val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
                    if (!reduce && !lite) {
                        // Ken Burns: slow zoom 1.06 → 1.18 with a gentle diagonal pan.
                        val z = 1.06f + 0.12f * kb.value
                        scaleX = z; scaleY = z
                        translationX = dir * size.width * 0.035f * (kb.value - 0.5f) + off * size.width * 0.35f  // + parallax
                        translationY = -size.height * 0.02f * kb.value
                        alpha = 1f - 0.55f * abs(off).coerceIn(0f, 1f)                                          // crossfade
                    }
                },
            ) else Box(Modifier.fillMaxSize().background(Ash.Surface))
        }
        overlay(pager, progress)
    }
}

/** Animated page indicator: the active dot stretches (spring) and fills with gold until the next automatic slide. */
@Composable
fun HeroIndicator(pager: PagerState, progress: Animatable<Float, *>, modifier: Modifier = Modifier) {
    val n = heroPhotos.size
    val reduce = LocalReduceMotion.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(n) { i ->
            val selected = pager.currentPage % n == i
            val w by animateDpAsState(if (selected) 26.dp else 8.dp, if (reduce) tween(0) else spring(dampingRatio = 0.6f, stiffness = 300f), label = "dot")
            Box(Modifier.size(w, 8.dp).clip(CircleShape).background(if (selected) Ash.Muted.copy(alpha = 0.45f) else Ash.Muted.copy(alpha = 0.55f))) {
                if (selected) Canvas(Modifier.fillMaxSize()) {
                    val f = if (reduce) 1f else progress.value
                    drawRoundRect(Ash.GoldLight, size = size.copy(width = size.width * f.coerceAtLeast(0.15f)), cornerRadius = CornerRadius(size.height / 2))
                }
            }
        }
    }
}
