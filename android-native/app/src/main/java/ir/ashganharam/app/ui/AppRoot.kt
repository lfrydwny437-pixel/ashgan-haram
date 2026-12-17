package ir.ashganharam.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.Bootstrap
import ir.ashganharam.app.ui.components.LocalAnimScope
import ir.ashganharam.app.ui.components.LocalSharedScope
import ir.ashganharam.app.ui.screens.*
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion

sealed interface Route {
    data object Home : Route
    data class MapR(val focusId: String? = null, val lat: Double? = null, val lon: Double? = null, val category: String? = null) : Route
    data object Services : Route
    data class ServiceList(val categoryId: String) : Route
    data object Quran : Route
    data class SurahR(val number: Int) : Route
    data object Profile : Route
    data object Emergency : Route
    data object Companions : Route
    data object Chat : Route
    data object Pilgrimage : Route
    data object ZiyaratTexts : Route
    data object Routes : Route
    data object Gallery : Route
    data object Saved : Route
    data object Essentials : Route
    data object Mawkibs : Route
    data object About : Route
    data object Licenses : Route
}

val tabRoutes = listOf<Route>(Route.Home, Route.MapR(), Route.Services, Route.Quran, Route.Profile)
fun Route.isTab() = this == Route.Home || this is Route.MapR && this == Route.MapR() || this == Route.Services || this == Route.Quran || this == Route.Profile

class Navigator(initial: Route) {
    val stack = mutableStateListOf(initial)
    var forward by mutableStateOf(true)
    var heroIndex by mutableStateOf(0)
    val current get() = stack.last()
    fun go(r: Route) { forward = true; stack.add(r) }
    fun tab(r: Route) { forward = true; stack.clear(); stack.add(r) }
    fun back(): Boolean {
        forward = false
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        if (stack.last() != Route.Home) { stack.clear(); stack.add(Route.Home); return true }
        return false
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppRoot(app: AshganApplication) {
    var ready by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var label by remember { mutableStateOf("در حال آماده‌سازی برنامه...") }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val reduce = LocalReduceMotion.current

    LaunchedEffect(error) {
        if (ready || error != null) return@LaunchedEffect
        runCatching {
            Bootstrap(context.applicationContext, app.content) { app.mesh.housekeeping(); ir.ashganharam.app.mesh.MeshIdentity.fingerprint }.run { p ->
                progress = p.fraction; label = p.label
            }
        }.onSuccess { ready = true }.onFailure { error = it.message ?: it.javaClass.simpleName }
    }

    AnimatedContent(
        targetState = ready,
        transitionSpec = { if (reduce) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else (fadeIn(tween(500)) + scaleIn(initialScale = 0.96f, animationSpec = tween(500))) togetherWith fadeOut(tween(300)) },
        label = "boot",
    ) { isReady ->
        if (!isReady) LoadingScreen(progress, label, error, onRetry = { error = null })
        else MainShell(app)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainShell(app: AshganApplication) {
    val nav = remember { Navigator(Route.Home) }
    val activity = LocalContext.current as? Activity
    val reduce = LocalReduceMotion.current
    BackHandler { if (!nav.back()) activity?.finish() }

    Box(Modifier.fillMaxSize().background(Ash.Bg)) {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = nav.current,
                transitionSpec = {
                    if (reduce) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else {
                        // RTL: forward navigation slides in from the left.
                        val dir = if (nav.forward) -1 else 1
                        (fadeIn(tween(320)) + slideInHorizontally(tween(320)) { w -> dir * w / 5 }) togetherWith
                            (fadeOut(tween(220)) + slideOutHorizontally(tween(320)) { w -> -dir * w / 8 })
                    }
                },
                contentKey = { it.toString() },
                label = "nav",
            ) { route ->
                CompositionLocalProvider(LocalSharedScope provides this@SharedTransitionLayout, LocalAnimScope provides this) {
                    val padMod = if (route.isTab()) Modifier.navigationBarsPadding().padding(bottom = 76.dp) else Modifier
                    Box(Modifier.fillMaxSize().then(padMod)) {
                        RouteContent(route, app, nav)
                    }
                }
            }
        }
        if (nav.current.isTab()) {
            BottomBar(current = nav.current, onSelect = { nav.tab(it) }, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun RouteContent(route: Route, app: AshganApplication, nav: Navigator) {
    val back = { nav.back(); Unit }
    when (route) {
        Route.Home -> HomeScreen(app, nav)
        is Route.MapR -> MapScreen(app, route, onBack = if (route.isTab()) null else back, nav = nav)
        Route.Services -> ServicesScreen(app, nav)
        is Route.ServiceList -> ServiceListScreen(app, route.categoryId, nav, back)
        Route.Quran -> QuranScreen(app, nav)
        is Route.SurahR -> SurahScreen(app, route.number, back)
        Route.Profile -> ProfileScreen(app, nav)
        Route.Emergency -> EmergencyScreen(app, nav, back)
        Route.Companions -> CompanionsScreen(app, nav, back)
        Route.Chat -> ChatScreen(app, back)
        Route.Pilgrimage -> PilgrimageScreen(app, nav, back)
        Route.ZiyaratTexts -> ZiyaratTextsScreen(app, back)
        Route.Routes -> RoutesScreen(app, nav, back)
        Route.Gallery -> GalleryScreen(app, back)
        Route.Saved -> SavedScreen(app, nav, back)
        Route.Essentials -> EssentialsScreen(app, back)
        Route.Mawkibs -> MawkibsScreen(app, nav, back)
        Route.About -> AboutScreen(back, nav)
        Route.Licenses -> LicensesScreen(back)
    }
}
