package ir.ashganharam.app

import android.app.Application
import ir.ashganharam.app.core.AppSettings
import ir.ashganharam.app.core.ContentRepository
import ir.ashganharam.app.mesh.MeshDatabase
import ir.ashganharam.app.mesh.MeshManager
import org.maplibre.android.MapLibre

class AshganApplication : Application() {
    lateinit var settings: AppSettings; private set
    lateinit var content: ContentRepository; private set
    val meshDb: MeshDatabase by lazy { MeshDatabase.create(this) }
    val mesh: MeshManager by lazy { MeshManager(this, meshDb) }

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        content = ContentRepository(this)
        // Fully offline: no API key, no tile server. The style points at local assets and the copied MBTiles.
        MapLibre.getInstance(this)
    }
}
