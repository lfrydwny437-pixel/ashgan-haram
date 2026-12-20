package ir.ashganharam.app.ui.screens

import android.content.Intent
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.service.AutostartState
import ir.ashganharam.app.service.MeshForegroundService
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion

private const val AUTOSTART_HINT_SHOWN = "bg_autostart_hint_shown"

/**
 * v1.14 first launch (owner): no explanation screen. The system's own battery-exemption dialog opens by itself (one
 * «Allow» tap). After the user is back, and only on phones where the maker's autostart can be read and is OFF, a single
 * animated hint offers the exact toggle page once; it never comes back. Everything else (service, watchdogs) is automatic.
 */
@Composable
fun FirstRunPersistence(app: AshganApplication) {
    val context = LocalContext.current
    var hint by remember { mutableStateOf(false) }
    var batteryAsked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (app.settings.isOn(Keys.PERSIST_ONBOARDED, false)) return@LaunchedEffect
        app.settings.setFlag(Keys.PERSIST_ONBOARDED, true)
        kotlinx.coroutines.delay(900)
        if (Build.VERSION.SDK_INT >= 23 && !MeshForegroundService.ignoringBatteryOptimizations(context)) {
            batteryAsked = runCatching { context.startActivity(MeshForegroundService.batteryOptimizationIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
        }
        if (!batteryAsked) hint = AutostartState.shouldOfferOnce(AutostartState.read(context), app.settings.isOn(AUTOSTART_HINT_SHOWN, false))
    }
    // Back from the battery dialog → only now look at autostart.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, batteryAsked) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME && batteryAsked) {
                batteryAsked = false
                hint = AutostartState.shouldOfferOnce(AutostartState.read(context), app.settings.isOn(AUTOSTART_HINT_SHOWN, false))
            }
        }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    if (hint) LaunchedEffect(Unit) { app.settings.setFlag(AUTOSTART_HINT_SHOWN, true) }   // shown once, whatever the answer
    AnimatedVisibility(hint, enter = fadeIn(tween(300)) + scaleIn(initialScale = 0.94f), exit = fadeOut(tween(200))) {
        AutostartHint(onGo = { hint = false; openAutostart(context) }, onLater = { hint = false })
    }
}

/** A mock of the maker's toggle with an animated pointer tapping it; one tap opens the real page. */
@Composable
private fun AutostartHint(onGo: () -> Unit, onLater: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "ptr")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "p")
    val phase = if (reduce) 1f else p
    val on = phase > 0.55f
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).clip(RoundedCornerShape(28.dp)).background(Ash.Surface).border(1.dp, Ash.Gold.copy(alpha = 0.5f), RoundedCornerShape(28.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("یک کار آخر", "خطوة أخيرة", "One last step"), color = Ash.GoldLight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Elevated).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_mosque, 30.dp); Spacer(Modifier.width(10.dp))
                    Text(tr("عاشقان حرم", "عشّاق الحرم", "Ashgan Haram"), color = Ash.Cream, modifier = Modifier.weight(1f))
                    val knob by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 400f), label = "knob")
                    Box(Modifier.size(48.dp, 26.dp).clip(CircleShape).background(if (on) Ash.Gold else Ash.Muted.copy(alpha = 0.5f)).padding(3.dp)) {
                        Box(Modifier.size(20.dp).graphicsLayer { translationX = knob * 22.dp.toPx() }.clip(CircleShape).background(Color.White))
                    }
                }
                // Pointer: glides to the switch, presses it.
                Canvas(Modifier.matchParentSize()) {
                    val start = Offset(size.width * 0.55f, size.height * 1.4f)
                    val end = Offset(size.width - 34.dp.toPx(), size.height * 0.55f)
                    val k = (phase / 0.5f).coerceIn(0f, 1f)
                    val press = if (phase in 0.5f..0.65f) 0.85f else 1f
                    val at = Offset(start.x + (end.x - start.x) * k, start.y + (end.y - start.y) * k)
                    val r = 11.dp.toPx() * press
                    drawCircle(Ash.GoldLight.copy(alpha = 0.35f), r * 1.9f, at)
                    drawCircle(Color.White, r, at)
                    val tail = Path().apply { moveTo(at.x, at.y + r); lineTo(at.x - r * 0.6f, at.y + r * 2.6f); lineTo(at.x + r * 0.6f, at.y + r * 2.6f); close() }
                    drawPath(tail, Color.White)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(tr("گوشی شما «اجرای خودکار» این برنامه را خاموش نگه داشته است. در صفحه‌ای که باز می‌شود فقط کلید «عاشقان حرم» را روشن کنید.",
                "هاتفك يُبقي «التشغيل التلقائي» لهذا التطبيق مطفأً. في الصفحة التي ستُفتح شغّل مفتاح «عشّاق الحرم» فقط.",
                "Your phone keeps this app's «autostart» off. On the page that opens, just switch on «Ashgan Haram»."),
                color = Ash.Cream, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(14.dp))
            GoldButton(tr("باز کن", "افتح", "Open"), onGo, Modifier.fillMaxWidth())
            Text(tr("بعداً", "لاحقًا", "Later"), color = Ash.Muted, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).pressable(onLater, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }
}

