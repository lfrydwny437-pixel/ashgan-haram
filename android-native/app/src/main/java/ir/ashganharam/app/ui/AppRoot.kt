package ir.ashganharam.app.ui

import ir.ashganharam.app.core.i18n.tr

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
import androidx.compose.runtime.collectAsState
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
    data class MapR(
        val focusId: String? = null, val lat: Double? = null, val lon: Double? = null, val category: String? = null,
        /** Draw a walking route to (lat, lon) as soon as the map opens. */
        val routeTo: Boolean = false, val label: String? = null,
        /** Optional fixed start for the route (otherwise: my location, or a long-press on the map). */
        val fromLat: Double? = null, val fromLon: Double? = null,
    ) : Route
    data object MapPick : Route
    data object ProfileEdit : Route
    data class MawkibEdit(val id: String? = null) : Route
    data class MawkibDetail(val id: String) : Route
    data object Caravans : Route
    data class CaravanChat(val groupId: String) : Route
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
    data object Diagnostics : Route
    data object BlockList : Route
    data object ReportProblem : Route
    data object QrScan : Route
    data object ShareApp : Route
    data object Prayer : Route
    // v1.4
    data object LostFound : Route
    data class LostFoundDetail(val id: String) : Route
    data object LostFoundNew : Route
    data object PrivateChats : Route
    data class PrivateChat(val peer: String) : Route
    data object Phrases : Route
    data object Currency : Route
    // v1.6
    data object MeshHealth : Route
    data object OemGuide : Route
    // v1.7 personal safety
    data object Safety : Route
    data object LostCardEdit : Route
    data object MedicalEdit : Route
    data object Dependents : Route
    data object ChildMode : Route
    data object Signal : Route
    data object ReturnTimerR : Route
    // v1.8 walking & finding each other
    data object Walk : Route
    data object Radar : Route
    data object RollCallR : Route
    data object Drafts : Route
    data object AddressCard : Route
    // v1.9 health, energy, documents, money
    data object Health : Route
    data object FirstAid : Route
    data object Meds : Route
    data object Docs : Route
    data object Expenses : Route
    data object Requests : Route
    data object Tasbih : Route
    // v1.10
    data object CalendarR : Route
    data object Journal : Route
    data object BackupR : Route
    // v1.11 safety & rescue (roadmap §2)
    data object Rescue : Route
    data object Hazards : Route
    data object CrowdR : Route
    data object TriageR : Route
    data object LostChildR : Route
    data object Wellness : Route
    data object Vitals : Route
    // v1.12 caravan & family (roadmap §2 9–16)
    data class CaravanTools(val groupId: String) : Route
    // v1.13 pilgrim problems N1–N7 (border, papers & return)
    data object Border : Route
    data object BorderTrip : Route
    data object IranServicesR : Route
    data object PassportLost : Route
    data object Fares : Route
    data object BorderQueueR : Route
    data object Rides : Route
    // v1.14 Iraq outreach & feedback
    data object FeedbackR : Route
    // v1.15 pilgrim problems N8–N13
    data object WomenHealth : Route
    data object Aac : Route
    data object FoodSafety : Route
    data object CoolWalkR : Route
    data object AccessR : Route
    data object ServiceBoardsR : Route
    data object SecurityR : Route
    data object CrashLogR : Route
    data object PhoneIds : Route
    // v1.19 pilgrim problems N14, N16, N17, N18
    data object MyCaravanR : Route
    data object BagTagR : Route
    data class BagFoundR(val raw: String) : Route
    data object ParkingR : Route
    data object DriverR : Route
    // v1.20 messenger, contacts and offline calls
    data object Contacts : Route
    data class ContactProfile(val peer: String) : Route
    data object MyContactCard : Route
    data object CallR : Route
    // v1.16 roadmap §2.17–2.24
    data class CityR(val city: String) : Route
    data class ArrowR(val lat: Double, val lon: Double, val label: String) : Route
}

/** v1.13 (owner): the third tab is «همراهان» (companions); «خدمات» moved into the Home grid. */
val tabRoutes = listOf<Route>(Route.Home, Route.MapR(), Route.Companions, Route.Quran, Route.Profile)
fun Route.isTab() = this == Route.Home || this is Route.MapR && this == Route.MapR() || this == Route.Companions || this == Route.Quran || this == Route.Profile

/** A location chosen on the map picker, handed back to the screen that opened it. */
data class PickedPoint(val lat: Double, val lon: Double)

class Navigator(initial: Route) {
    val stack = mutableStateListOf(initial)
    var picked by mutableStateOf<PickedPoint?>(null)
    /** Keeps the mawkib form while the user picks a point on the map. */
    var mawkibDraft by mutableStateOf<MawkibDraft?>(null)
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
    var label by remember { mutableStateOf(tr("در حال آماده‌سازی برنامه...", "جارٍ تجهيز التطبيق...", "Preparing the app...")) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val reduce = LocalReduceMotion.current

    LaunchedEffect(error) {
        if (ready || error != null) return@LaunchedEffect
        runCatching {
            Bootstrap(context.applicationContext, app.content) {
                app.mesh.housekeeping(); ir.ashganharam.app.mesh.MeshIdentity.fingerprint
                app.meshServices() // registers the caravan, private-chat and lost & found handlers before any mesh traffic
                app.mesh.ensureReannounce() // an SOS of mine that is still open keeps being re-announced
                ir.ashganharam.app.service.Persist.ensureDefaultOn(app)
                if (ir.ashganharam.app.service.Persist.wanted(app)) {
                    ir.ashganharam.app.service.MeshForegroundService.start(context.applicationContext)   // app in front: location type allowed
                    ir.ashganharam.app.service.Persist.ensure(context.applicationContext)
                }
            }.run { p ->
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
    val lite = ir.ashganharam.app.core.LocalPerf.current.lite
    BackHandler { if (!nav.back()) activity?.finish() }
    SosAlertEffect(app, nav)

    Box(Modifier.fillMaxSize().background(Ash.Bg)) {
        SharedTransitionLayout {
            AnimatedContent(
                targetState = nav.current,
                transitionSpec = {
                    if (reduce) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else if (lite) fadeIn(tween(160)) togetherWith fadeOut(tween(120))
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
        FallCountdownOverlay(app)
        FirstRunPersistence(app)   // v1.14: automatic battery dialog + one-time autostart hint, above everything
        // v1.18 §2.56: app lock above everything; SOS opens the emergency screen alone without unlocking.
        val locked by app.security.locked.collectAsState()
        var sosWhileLocked by remember { mutableStateOf(false) }
        LaunchedEffect(locked) { if (!locked) sosWhileLocked = false }
        LaunchedEffect(nav.current) { if (nav.current != Route.Emergency) sosWhileLocked = false }
        if (locked && !sosWhileLocked) LockScreen(app) { sosWhileLocked = true; nav.go(Route.Emergency) }
    }
}

@Composable
private fun RouteContent(route: Route, app: AshganApplication, nav: Navigator) {
    val back = { nav.back(); Unit }
    val survival by app.settings.flag(ir.ashganharam.app.core.Keys.SURVIVAL_MODE, false).collectAsState()
    if (survival && route.isTab()) { SurvivalScreen(app, nav); return }
    // v1.18 §2.60: sensitive sections stay hidden while border-safe mode is on
    val borderSafe by app.security.borderSafe.collectAsState()
    if (ir.ashganharam.app.core.security.BorderSafe.hidden(borderSafe, route.toString())) { BorderSafeHiddenScreen(app, back); return }
    when (route) {
        Route.Home -> HomeScreen(app, nav)
        is Route.MapR -> MapScreen(app, route, onBack = if (route.isTab()) null else back, nav = nav)
        Route.Services -> ServicesScreen(app, nav, back)
        is Route.ServiceList -> ServiceListScreen(app, route.categoryId, nav, back)
        Route.Quran -> QuranScreen(app, nav)
        is Route.SurahR -> SurahScreen(app, route.number, back)
        Route.Profile -> ProfileScreen(app, nav)
        Route.Emergency -> EmergencyScreen(app, nav, back)
        Route.Companions -> CompanionsScreen(app, nav, null)
        Route.Chat -> ChatScreen(app, back, { nav.go(Route.Caravans) }, nav)
        Route.Pilgrimage -> PilgrimageScreen(app, nav, back)
        Route.ZiyaratTexts -> ZiyaratTextsScreen(app, back)
        Route.Routes -> RoutesScreen(app, nav, back)
        Route.Gallery -> GalleryScreen(app, back)
        Route.Saved -> SavedScreen(app, nav, back)
        Route.Essentials -> EssentialsScreen(app, back)
        Route.Mawkibs -> MawkibsScreen(app, nav, back)
        Route.About -> AboutScreen(back, nav)
        Route.MapPick -> MapPickScreen(app, nav, back)
        Route.ProfileEdit -> ProfileEditScreen(app, back)
        is Route.MawkibEdit -> MawkibEditScreen(app, route.id, nav, back)
        is Route.MawkibDetail -> MawkibDetailScreen(app, route.id, nav, back)
        Route.Caravans -> CaravansScreen(app, nav, back)
        is Route.CaravanChat -> CaravanChatScreen(app, route.groupId, nav, back)
        Route.Licenses -> LicensesScreen(back)
        Route.Diagnostics -> DiagnosticsScreen(app, back)
        Route.BlockList -> BlockListScreen(app, back)
        Route.ReportProblem -> ReportProblemScreen(app, back)
        Route.QrScan -> QrScanScreen(app, nav, back)
        Route.ShareApp -> ShareAppScreen(app, back)
        Route.Prayer -> PrayerScreen(app, back)
        Route.LostFound -> LostFoundScreen(app, nav, back)
        is Route.LostFoundDetail -> LostFoundDetailScreen(app, route.id, nav, back)
        Route.LostFoundNew -> LostFoundNewScreen(app, nav, back)
        Route.PrivateChats -> PrivateChatsScreen(app, nav, back)
        is Route.PrivateChat -> PrivateChatScreen(app, route.peer, nav, back)
        Route.Phrases -> PhrasesScreen(back) { nav.go(Route.Aac) }
        Route.Currency -> CurrencyScreen(app, back)
        Route.MeshHealth -> MeshHealthScreen(app, back)
        Route.OemGuide -> PersistenceScreen(app, back)
        Route.Safety -> SafetyScreen(app, nav, back)
        Route.LostCardEdit -> LostCardEditScreen(app, back)
        Route.MedicalEdit -> MedicalEditScreen(app, back)
        Route.Dependents -> DependentsScreen(app, back)
        Route.ChildMode -> ChildModeScreen(app, nav, back)
        Route.Signal -> SignalScreen(back)
        Route.ReturnTimerR -> ReturnTimerScreen(app, back)
        Route.Walk -> WalkScreen(app, nav, back)
        Route.Radar -> RadarScreen(app, back)
        Route.RollCallR -> RollCallScreen(app, back)
        Route.Drafts -> DraftsScreen(app, back)
        Route.AddressCard -> AddressCardScreen(app, back)
        Route.Health -> HealthScreen(app, nav, back)
        Route.FirstAid -> FirstAidScreen(back)
        Route.Meds -> MedsScreen(app, back)
        Route.Docs -> DocsScreen(app, back)
        Route.Expenses -> ExpensesScreen(app, back)
        Route.Requests -> RequestsScreen(app, back)
        Route.Tasbih -> TasbihScreen(app, back)
        Route.CalendarR -> CalendarScreen(app, back)
        Route.Journal -> JournalScreen(app, back)
        Route.BackupR -> BackupScreen(app, back)
        Route.Rescue -> RescueScreen(app, nav, back)
        Route.Hazards -> HazardsScreen(app, nav, back)
        Route.CrowdR -> CrowdScreen(app, nav, back)
        Route.TriageR -> TriageScreen(app, nav, back)
        Route.LostChildR -> LostChildScreen(app, nav, back)
        Route.Wellness -> WellnessScreen(app, back)
        Route.Vitals -> VitalsScreen(app, back)
        is Route.CaravanTools -> CaravanToolsScreen(app, route.groupId, nav, back)
        Route.Border -> BorderHubScreen(app, nav, back)
        Route.WomenHealth -> WomenHealthScreen(app, nav, back)
        Route.Aac -> AacScreen(back)
        Route.FoodSafety -> FoodSafetyScreen(app, back)
        Route.CoolWalkR -> CoolWalkScreen(app, back)
        Route.AccessR -> AccessScreen(app, nav, back)
        Route.ServiceBoardsR -> ServiceBoardsScreen(app, nav, back)
        Route.SecurityR -> SecurityScreen(app, nav, back)
        Route.CrashLogR -> CrashLogScreen(back)
        Route.PhoneIds -> PhoneIdsScreen(app, back)
        Route.MyCaravanR -> MyCaravanScreen(app, nav, back)
        Route.BagTagR -> BagTagScreen(app, back)
        is Route.BagFoundR -> BagFoundScreen(app, route.raw, back)
        Route.ParkingR -> ParkingScreen(app, nav, back)
        Route.DriverR -> DriverScreen(app, back)
        Route.Contacts -> ContactsScreen(app, nav, back)
        is Route.ContactProfile -> ContactProfileScreen(app, nav, route.peer, back)
        Route.MyContactCard -> MyContactCardScreen(app, back)
        Route.CallR -> CallScreen(app, back)
        is Route.CityR -> CityCardScreen(app, route.city, nav, back)
        is Route.ArrowR -> CameraArrowScreen(route.lat, route.lon, route.label, back)
        Route.BorderTrip -> BorderTripScreen(app, back)
        Route.IranServicesR -> IranServicesScreen(app, nav, back)
        Route.PassportLost -> PassportLostScreen(app, nav, back)
        Route.Fares -> FaresScreen(app, back)
        Route.BorderQueueR -> BorderQueueScreen(app, back)
        Route.Rides -> RidesScreen(app, nav, back)
        Route.FeedbackR -> FeedbackScreen(app, back)
    }
}
