package ir.ashganharam.app

import android.app.Application
import ir.ashganharam.app.core.AppSettings
import ir.ashganharam.app.core.ContentRepository
import ir.ashganharam.app.core.PerfConfig
import ir.ashganharam.app.core.ProfileStore
import ir.ashganharam.app.core.routing.RoutingService
import ir.ashganharam.app.mesh.CaravanService
import ir.ashganharam.app.mesh.MeshDatabase
import ir.ashganharam.app.mesh.MeshManager
import org.maplibre.android.MapLibre

class AshganApplication : Application() {
    lateinit var settings: AppSettings; private set
    lateinit var content: ContentRepository; private set
    lateinit var profile: ProfileStore; private set
    lateinit var perfState: kotlinx.coroutines.flow.MutableStateFlow<PerfConfig>; private set
    /** Effective graphics tier (auto-detected or the user's override). */
    val perf: PerfConfig get() = perfState.value
    fun setPerfChoice(choice: String) { PerfConfig.setChoice(this, choice); perfState.value = PerfConfig.detect(this) }
    val meshDb: MeshDatabase by lazy { MeshDatabase.create(this) }
    val mesh: MeshManager by lazy {
        MeshManager(this, meshDb, profile).also { m -> m.media = ir.ashganharam.app.mesh.MediaStore(this, m); m.freshLocation = { ir.ashganharam.app.core.LocationHelper.current(this, 8000) }
            m.privacy = { settings.isOn(ir.ashganharam.app.core.Keys.SHARE_NAME, true) to settings.isOn(ir.ashganharam.app.core.Keys.SHARE_PHOTO, true) }
            m.powerPrefs = { settings.isOn(ir.ashganharam.app.core.Keys.LOW_POWER_MESH, false) to settings.isOn(ir.ashganharam.app.core.Keys.LOW_POWER_AUTO, true) }
            m.relayStation = { settings.isOn(ir.ashganharam.app.core.Keys.RELAY_STATION, false) }
            m.sosMedical = { safety.medical.value.sosField() }
            m.medicRole = { settings.isOn(ir.ashganharam.app.core.Keys.MEDIC_ROLE, false) } }
    }
    /** Personal-safety data (lost card, medical profile, dependants, return timer). */
    val safety: ir.ashganharam.app.core.safety.SafetyStore by lazy { ir.ashganharam.app.core.safety.SafetyStore(this) }
    /** Walking data (track, home point, steps, drafts). */
    /** v1.14: local feedback queue (no backend). */
    val feedback: ir.ashganharam.app.core.feedback.FeedbackStore by lazy { ir.ashganharam.app.core.feedback.FeedbackStore(this) }
    val walk: ir.ashganharam.app.core.walk.WalkStore by lazy { ir.ashganharam.app.core.walk.WalkStore(this) }
    /** Health, money and devotion data; encrypted document wallet (v1.9). */
    val health: ir.ashganharam.app.core.health.HealthStore by lazy { ir.ashganharam.app.core.health.HealthStore(this) }
    val road: ir.ashganharam.app.core.pilgrim.RoadStore by lazy { ir.ashganharam.app.core.pilgrim.RoadStore(this) }
    val care: ir.ashganharam.app.core.care.CareStore by lazy { ir.ashganharam.app.core.care.CareStore(this) }
    val docs: ir.ashganharam.app.core.health.DocVault by lazy { ir.ashganharam.app.core.health.DocVault(this) }
    val caravan: CaravanService by lazy { CaravanService(this, mesh, profile) }
    /** Private 1:1 chat (end-to-end encrypted). Created after the caravan service (shares its X25519 identity). */
    val dm: ir.ashganharam.app.mesh.DmService by lazy { ir.ashganharam.app.mesh.DmService(this, mesh, profile, caravan, { it in settings.blocked.value }, contacts) }
    val contacts: ir.ashganharam.app.core.contacts.ContactStore by lazy { ir.ashganharam.app.core.contacts.ContactStore(this) }
    val lostFound: ir.ashganharam.app.mesh.LostFoundService by lazy { ir.ashganharam.app.mesh.LostFoundService(this, mesh, profile) { runCatching { caravan.xPublicB64() }.getOrNull() } }
    val rescue: ir.ashganharam.app.mesh.RescueService by lazy { ir.ashganharam.app.mesh.RescueService(this, mesh) }
    /** Registers every mesh handler (caravan, private chat, lost & found, rescue boards) before any traffic arrives. */
    /** v1.18 app lock, panic PIN, border-safe mode, contrast. */
    val security: ir.ashganharam.app.core.security.SecurityStore by lazy { ir.ashganharam.app.core.security.SecurityStore(this) }
    /** v1.17 service boards; created after lost & found and rescue because it chains their mesh hooks. */
    val services: ir.ashganharam.app.mesh.ServiceBoardService by lazy { lostFound; rescue; ir.ashganharam.app.mesh.ServiceBoardService(this, mesh) }
    fun meshServices() { caravan; dm; lostFound; rescue; services; dm.ensureLiveLoop() }
    val routing: RoutingService by lazy { RoutingService(this) }
    /** Route requested by a notification tap ("sos", "caravan:<id>"), consumed by the UI. */
    @Volatile var pendingIntentRoute: String? = null

    override fun onCreate() {
        super.onCreate()
        // v1.14: the boot/watchdog receivers are direct-boot aware. Before the first unlock the credential-encrypted
        // storage is closed, so nothing else may start; they re-check after unlock.
        if (!ir.ashganharam.app.service.Persist.userUnlocked(this)) {
            runCatching {
                registerReceiver(object : android.content.BroadcastReceiver() {
                    override fun onReceive(c: android.content.Context, i: android.content.Intent) { initIfNeeded() }
                }, android.content.IntentFilter(android.content.Intent.ACTION_USER_UNLOCKED))
            }
            return
        }
        initIfNeeded()
    }

    @Volatile var initialized = false; private set
    /** Full start-up; runs once, as soon as the user's storage is unlocked. Safe to call from any component. */
    @Synchronized fun initIfNeeded() {
        if (initialized || !ir.ashganharam.app.service.Persist.userUnlocked(this)) return
        initialized = true
        ir.ashganharam.app.core.security.CrashLog.install(this)
        security.onColdStart()
        ir.ashganharam.app.core.LocalVault.init(this)
        ir.ashganharam.app.mesh.MeshIdentity.init(this)
        settings = AppSettings(this)
        content = ContentRepository(this)
        profile = ProfileStore(this)
        perfState = kotlinx.coroutines.flow.MutableStateFlow(PerfConfig.detect(this))
        // Fully offline: no API key, no tile server. The style points at local assets and the copied MBTiles.
        MapLibre.getInstance(this)
        runCatching {
            ir.ashganharam.app.update.UpdateManager.schedule(this)
            ir.ashganharam.app.update.UpdateManager.watchConnectivity(this)   // check as soon as internet appears
            ir.ashganharam.app.service.DraftsWatch.register(this)
            ir.ashganharam.app.service.MedAlarm.rescheduleAll(this)
        }
    }
}
