package ir.ashganharam.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ashganharam.app.ui.AppRoot
import ir.ashganharam.app.ui.theme.AshganTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AshganApplication
        setContent {
            val scale by app.settings.textScale.collectAsStateWithLifecycle()
            val reduce by app.settings.reduceMotion.collectAsStateWithLifecycle()
            androidx.compose.runtime.CompositionLocalProvider(ir.ashganharam.app.core.LocalPerf provides app.perf) {
                AshganTheme(textScale = scale, reduceMotion = reduce) {
                    AppRoot(app)
                }
            }
        }
    }
}
