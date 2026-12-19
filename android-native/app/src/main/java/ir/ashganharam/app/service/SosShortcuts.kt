package ir.ashganharam.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import ir.ashganharam.app.MainActivity
import ir.ashganharam.app.R
import ir.ashganharam.app.core.i18n.tr

/**
 * Feature 11: SOS from the notification shade (Quick Settings tile, API 24+), a launcher shortcut (long-press the app
 * icon, API 25+), and a pinned home-screen shortcut (any version; old launchers via INSTALL_SHORTCUT).
 */
object SosShortcuts {
    private fun sosIntent(c: Context) = Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
        .putExtra(MainActivity.EXTRA_ROUTE, "sos").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    private fun info(c: Context) = ShortcutInfoCompat.Builder(c, "sos")
        .setShortLabel("SOS").setLongLabel(tr("درخواست کمک (SOS)", "طلب مساعدة (SOS)", "Help request (SOS)"))
        .setIcon(IconCompat.createWithResource(c, R.drawable.ic3d_police_car_light)).setIntent(sosIntent(c)).build()

    fun publishDynamic(c: Context) = runCatching { ShortcutManagerCompat.pushDynamicShortcut(c, info(c)) }

    fun pinSupported(c: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(c)
    fun requestPin(c: Context) = runCatching { ShortcutManagerCompat.requestPinShortcut(c, info(c), null) }.getOrDefault(false)

    fun openIntent(c: Context) = sosIntent(c)
}

@RequiresApi(24)
class SosTileService : TileService() {
    override fun onStartListening() {
        qsTile?.let { t -> t.state = Tile.STATE_INACTIVE; t.label = "SOS"; runCatching { t.updateTile() } }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val i = SosShortcuts.openIntent(this)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 91, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}
