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
    lateinit var perf: PerfConfig; private set
    val meshDb: MeshDatabase by lazy { MeshDatabase.create(this) }
    val mesh: MeshManager by lazy {
        MeshManager(this, meshDb, profile).also { m -> m.freshLocation = { ir.ashganharam.app.core.LocationHelper.current(this, 8000) }
            m.privacy = { settings.isOn(ir.ashganharam.app.core.Keys.SHARE_NAME, true) to settings.isOn(ir.ashganharam.app.core.Keys.SHARE_PHOTO, true) } }
    }
    val caravan: CaravanService by lazy { CaravanService(this, mesh, profile) }
    val routing: RoutingService by lazy { RoutingService(this) }
    /** Route requested by a notification tap ("sos", "caravan:<id>"), consumed by the UI. */
    @Volatile var pendingIntentRoute: String? = null

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        content = ContentRepository(this)
        profile = ProfileStore(this)
        perf = PerfConfig.detect(this)
        // Fully offline: no API key, no tile server. The style points at local assets and the copied MBTiles.
        MapLibre.getInstance(this)
        runCatching { ir.ashganharam.app.update.UpdateManager.schedule(this) }
    }
}
