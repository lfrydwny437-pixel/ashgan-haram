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
        app.initIfNeeded()
        LanguageManager.apply(app.settings)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PerfMonitor.attach(this)
        ir.ashganharam.app.service.SosShortcuts.publishDynamic(this)
        ir.ashganharam.app.service.LockCard.update(this)
        app.pendingIntentRoute = intent?.getStringExtra(EXTRA_ROUTE)
        if (savedInstanceState == null && ir.ashganharam.app.core.PerfConfig.shouldAnnounce(this)) {
            // One-time hint on first run: which graphics tier this phone got (changeable in Settings).
            val p = app.perf
            android.widget.Toast.makeText(this, ir.ashganharam.app.core.i18n.tr("گوشی شما: ", "هاتفك: ", "Your phone: ") + DeviceInfo.model() +
                ir.ashganharam.app.core.i18n.tr(" — حالت ", " — وضع ", " — ") + DeviceInfo.tierLabel(p.tier) +
                ir.ashganharam.app.core.i18n.tr(" فعال شد", " مُفعَّل", " mode on"), android.widget.Toast.LENGTH_LONG).show()
        }
        setContent {
            val perf by app.perfState.collectAsStateWithLifecycle()
            val scale by app.settings.textScale.collectAsStateWithLifecycle()
            val reduceUser by app.settings.reduceMotion.collectAsStateWithLifecycle()
            val sysOff by sysAnimOff.collectAsStateWithLifecycle()
            // v1.19: Android's «remove animations» (animator scale 0) also turns the app's motion off.
            val reduce = reduceUser || sysOff
            val amoled by app.settings.flag(Keys.THEME_AMOLED, false).collectAsStateWithLifecycle()
            val cmode by app.security.contrast.collectAsStateWithLifecycle()
            val sunny by sunState.collectAsStateWithLifecycle()
            androidx.compose.runtime.LaunchedEffect(cmode) { lightOff(); lightOn() }
            androidx.compose.runtime.CompositionLocalProvider(ir.ashganharam.app.core.LocalPerf provides perf) {
                AshganTheme(textScale = scale, reduceMotion = reduce, amoled = amoled, contrast = ir.ashganharam.app.core.security.Sunlight.effective(cmode, sunny)) {
                    AppRoot(app)
                }
            }
        }
    }

    override fun onResume() { super.onResume(); ir.ashganharam.app.service.AppVisibility.foreground = true; lightOn(); sysAnimOff.value = systemAnimationsOff() }

    private val sysAnimOff = kotlinx.coroutines.flow.MutableStateFlow(false)
    private fun systemAnimationsOff(): Boolean = runCatching {
        android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    override fun onPause() { ir.ashganharam.app.service.AppVisibility.foreground = false; lightOff(); super.onPause() }

    // v1.18 §2.56: lock after the chosen time in the background
    override fun onStart() { super.onStart(); (application as AshganApplication).let { if (it.initialized) it.security.onForeground() } }
    override fun onStop() { (application as AshganApplication).let { if (it.initialized) it.security.backgroundSinceMs = System.currentTimeMillis() }; super.onStop() }

    // v1.18 §2.55: light sensor drives «auto» high contrast (only while visible, only in auto mode)
    private val sunState = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val lightListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(e: android.hardware.SensorEvent) { sunState.value = ir.ashganharam.app.core.security.Sunlight.next(sunState.value, e.values[0]) }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
    }
    private fun lightOn() {
        val app = application as AshganApplication
        if (!app.initialized || app.security.contrast.value != ir.ashganharam.app.core.security.Sunlight.Mode.AUTO) return
        val sm = getSystemService(SENSOR_SERVICE) as? android.hardware.SensorManager ?: return
        sm.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT)?.let { sm.registerListener(lightListener, it, android.hardware.SensorManager.SENSOR_DELAY_NORMAL) }
    }
    private fun lightOff() { runCatching { (getSystemService(SENSOR_SERVICE) as? android.hardware.SensorManager)?.unregisterListener(lightListener) } }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        (application as AshganApplication).pendingIntentRoute = intent.getStringExtra(EXTRA_ROUTE)
    }

    companion object { const val EXTRA_ROUTE = "route" }
}
