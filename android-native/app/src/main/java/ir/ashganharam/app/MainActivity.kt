package ir.ashganharam.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.LanguageManager
import ir.ashganharam.app.core.perf.PerfMonitor
import ir.ashganharam.app.ui.AppRoot
import ir.ashganharam.app.ui.theme.AshganTheme

/** AppCompatActivity so the per-app language (fa / ar / en) applies to the whole activity, including RTL/LTR. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as AshganApplication
        LanguageManager.apply(app.settings)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PerfMonitor.attach(this)
        app.pendingIntentRoute = intent?.getStringExtra(EXTRA_ROUTE)
        setContent {
            val scale by app.settings.textScale.collectAsStateWithLifecycle()
            val reduce by app.settings.reduceMotion.collectAsStateWithLifecycle()
            val amoled by app.settings.flag(Keys.THEME_AMOLED, false).collectAsStateWithLifecycle()
            androidx.compose.runtime.CompositionLocalProvider(ir.ashganharam.app.core.LocalPerf provides app.perf) {
                AshganTheme(textScale = scale, reduceMotion = reduce, amoled = amoled) {
                    AppRoot(app)
                }
            }
        }
    }

    override fun onResume() { super.onResume(); ir.ashganharam.app.service.AppVisibility.foreground = true }
    override fun onPause() { ir.ashganharam.app.service.AppVisibility.foreground = false; super.onPause() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        (application as AshganApplication).pendingIntentRoute = intent.getStringExtra(EXTRA_ROUTE)
    }

    companion object { const val EXTRA_ROUTE = "route" }
}
