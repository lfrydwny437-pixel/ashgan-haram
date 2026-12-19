package ir.ashganharam.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.media.RecordGesture
import ir.ashganharam.app.ui.theme.Ash
import kotlin.math.roundToInt

/*
 * Visual pieces of the voice recorder (Telegram style). Every motion has a "reduce" path (Settings → reduce motion,
 * or the light graphics tier): no infinite pulses, no blinking, short fades instead of springs.
 */

/** Red recording dot that blinks softly (steady when motion is reduced). */
@Composable
fun RecDot(reduce: Boolean) {
    val a = if (reduce) 1f else {
        val t = rememberInfiniteTransition(label = "recdot")
        val v by t.animateFloat(1f, 0.15f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "recdotA")
        v
    }
    Box(Modifier.size(10.dp).alpha(a).clip(CircleShape).background(Ash.Red))
}

/** Live timer "0:01,2" in the UI's digits; turns red and pulses in the last 10 seconds. */
@Composable
fun RecTimer(elapsedMs: Long) {
    val warn = RecordGesture.showCountdown(elapsedMs)
    Text(Geo.faDigits(RecordGesture.timer(elapsedMs)), color = if (warn) Ash.Red else Ash.Cream, style = MaterialTheme.typography.bodyLarge)
}

/** Small chevron pointing toward the cancel side (drawn, so RTL text shaping can never mirror it). */
@Composable
fun CancelChevron(reduce: Boolean, color: Color = Ash.Muted) {
    val nudge = if (reduce) 0f else {
        val t = rememberInfiniteTransition(label = "chev")
        val v by t.animateFloat(0f, -5f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "chevX")
        v
    }
    Canvas(Modifier.size(12.dp, 16.dp).graphicsLayer { translationX = nudge * density }) {
        val p = Path().apply { moveTo(size.width * 0.75f, size.height * 0.15f); lineTo(size.width * 0.25f, size.height * 0.5f); lineTo(size.width * 0.75f, size.height * 0.85f) }
        drawPath(p, color, style = Stroke(width = 2.2f * density, cap = StrokeCap.Round))
    }
}

/**
 * "برای لغو کردن، نوار را بکشید ‹" — slides with the finger and fades as the cancel threshold gets closer.
 * In the last 10 seconds it becomes a countdown.
 */
@Composable
fun CancelHint(dragPx: Float, cancelProgress: Float, elapsedMs: Long, reduce: Boolean, modifier: Modifier = Modifier) {
    val follow by animateFloatAsState(-dragPx, if (reduce) tween(0) else spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh), label = "hintX")
    Box(modifier.graphicsLayer { translationX = follow; alpha = (1f - cancelProgress * 1.1f).coerceIn(0f, 1f) }, contentAlignment = Alignment.CenterEnd) {
        if (RecordGesture.showCountdown(elapsedMs)) {
            val s = RecordGesture.remainingSec(elapsedMs)
            Text(Geo.faDigits("$s") + tr(" ثانیه مانده", " ثانية متبقية", " s left"), color = Ash.Red, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            CancelChevron(reduce)
            Spacer(Modifier.width(4.dp))
            Text(tr("برای لغو کردن، نوار را بکشید", "اسحب الشريط للإلغاء", "Slide to cancel"), color = Ash.Muted, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Mini live waveform while recording hands-free (last levels, newest on the right). */
@Composable
fun LiveWave(levels: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier.height(26.dp)) {
        val n = 36; val w = size.width / n
        val start = (levels.size - n).coerceAtLeast(0)
        for (i in 0 until n) {
            val v = levels.getOrNull(start + i) ?: 0f
            val h = (0.12f + v * 0.88f) * size.height
            drawRoundRect(if (levels.getOrNull(start + i) == null) Ash.Muted.copy(alpha = 0.25f) else Ash.GoldLight,
                Offset(i * w + w * 0.25f, (size.height - h) / 2), Size(w * 0.5f, h), CornerRadius(w * 0.25f))
        }
    }
}

/**
 * The big round gold mic that grows past the input bar while the finger holds it. A soft ring breathes with the
 * microphone level; the button follows the finger a little and tints toward red as the cancel point gets closer.
 * Drawn with requiredSize so it overflows its 48 dp slot without moving the touch target.
 */
@Composable
fun BigMicButton(level: Float, dragX: Float, dragY: Float, cancelProgress: Float, reduce: Boolean) {
    val appear = remember { Animatable(if (reduce) 1f else 0.4f) }
    LaunchedEffect(Unit) { if (!reduce) appear.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    val ring by animateFloatAsState(if (reduce) 1.12f else 1f + level * 0.55f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow), label = "ring")
    val col = lerp(Ash.Gold, Ash.Red, (cancelProgress * 0.9f).coerceIn(0f, 1f))
    Box(Modifier.requiredSize(92.dp).graphicsLayer {
        translationX = -dragX * 0.35f; translationY = -dragY * 0.45f
        val s = appear.value * (1f - cancelProgress * 0.18f); scaleX = s; scaleY = s
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(92.dp).graphicsLayer { scaleX = ring; scaleY = ring; alpha = 0.28f }.clip(CircleShape).background(col))
        Box(Modifier.requiredSize(84.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(lerp(Ash.GoldLight, col, 0.4f), col))), contentAlignment = Alignment.Center) {
            Icon3D(R.drawable.ic3d_microphone, 44.dp)
        }
    }
}

/**
 * Lock bubble above the mic: rises with the finger, its chevron bobs upward, and the open padlock closes as the lock
 * point gets closer.
 */
@Composable
fun LockBubble(dragY: Float, lockProgress: Float, cancelProgress: Float, reduce: Boolean) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, if (reduce) tween(120) else spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    val bob = if (reduce) 0f else {
        val t = rememberInfiniteTransition(label = "lockbob")
        val v by t.animateFloat(0f, -4f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "lockbobY")
        v
    }
    val h: Dp = (78 - 26 * lockProgress).dp
    Box(Modifier.requiredSize(48.dp, 1.dp)) {
        Column(
            Modifier.offset { IntOffset(0, (-(150.dp.toPx()) + (1f - appear.value) * 40.dp.toPx() - dragY * 0.55f).roundToInt()) }
                .requiredSize(44.dp, h)
                .graphicsLayer { alpha = appear.value * (1f - cancelProgress).coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(22.dp)).background(Ash.Elevated).border(1.dp, Ash.Gold.copy(alpha = 0.55f), RoundedCornerShape(22.dp)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icon3D(if (lockProgress > 0.6f) R.drawable.ic3d_locked else R.drawable.ic3d_unlocked, 26.dp)
            if (lockProgress < 0.7f) Canvas(Modifier.padding(top = 4.dp).size(14.dp, 9.dp).graphicsLayer { translationY = bob * density; alpha = 1f - lockProgress }) {
                val p = Path().apply { moveTo(size.width * 0.15f, size.height * 0.85f); lineTo(size.width * 0.5f, size.height * 0.2f); lineTo(size.width * 0.85f, size.height * 0.85f) }
                drawPath(p, Ash.GoldLight, style = Stroke(width = 2f * density, cap = StrokeCap.Round))
            }
        }
    }
}

/** Gold send button with a drawn paper-plane arrow (no emoji). */
@Composable
fun SendGlyph(size: Dp = 22.dp, color: Color = Ash.Bg) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.08f, h * 0.12f); lineTo(w * 0.95f, h * 0.5f); lineTo(w * 0.08f, h * 0.88f)
            lineTo(w * 0.22f, h * 0.55f); lineTo(w * 0.58f, h * 0.5f); lineTo(w * 0.22f, h * 0.45f); close()
        }
        drawPath(p, color)
    }
}

/**
 * Cancel animation: the 3D wastebasket pops in, the 3D mic drops into it, the basket wobbles and everything fades.
 * With reduced motion only a short fade of the basket.
 */
@Composable
fun TrashAnimation(reduce: Boolean, onDone: () -> Unit) {
    val pop = remember { Animatable(if (reduce) 1f else 0f) }
    val drop = remember { Animatable(0f) }
    val wobble = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        if (reduce) { kotlinx.coroutines.delay(260); fade.animateTo(0f, tween(120)); onDone(); return@LaunchedEffect }
        pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
        drop.animateTo(1f, tween(260))
        for (a in listOf(14f, -12f, 8f, -5f, 0f)) wobble.animateTo(a, tween(60))
        fade.animateTo(0f, tween(180))
        onDone()
    }
    Box(Modifier.size(48.dp).graphicsLayer { alpha = fade.value }, contentAlignment = Alignment.BottomCenter) {
        if (!reduce && drop.value < 1f) Icon3D(R.drawable.ic3d_microphone, 22.dp, Modifier.graphicsLayer {
            translationY = (-46f + 40f * drop.value) * density; alpha = 1f - drop.value * 0.8f; scaleX = 1f - drop.value * 0.5f; scaleY = scaleX
        }.align(Alignment.TopCenter))
        Icon3D(R.drawable.ic3d_wastebasket, 34.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = wobble.value })
    }
}

