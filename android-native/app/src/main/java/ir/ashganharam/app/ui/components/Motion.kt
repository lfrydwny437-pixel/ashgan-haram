package ir.ashganharam.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.core.LocalPerf
import ir.ashganharam.app.core.mesh2.LinkStatus
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion

/**
 * v1.19 motion kit (Compose only, no Lottie). Every effect checks [motionOn]: it is off when the user chose «reduce
 * motion», when the system animator scale is 0 (Android «remove animations»; folded into LocalReduceMotion by
 * MainActivity) and, for infinite effects, in low-RAM light mode.
 */
@Composable
fun motionOn(): Boolean = !LocalReduceMotion.current

/** Infinite effects (pulses, shimmer, radar sweep) also stop in light mode. */
@Composable
fun loopsOn(): Boolean = !LocalReduceMotion.current && !LocalPerf.current.lite

/** Soft fade + rise the first time a card appears (cheap: one Animatable, graphicsLayer only). */
fun Modifier.appearIn(delayMs: Int = 0): Modifier = composed {
    if (!motionOn()) return@composed this
    val lite = LocalPerf.current.lite
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(if (lite) 160 else 320, delayMillis = if (lite) 0 else delayMs, easing = FastOutSlowInEasing)) }
    graphicsLayer { alpha = a.value; translationY = (1f - a.value) * (if (lite) 0f else 24f) }
}

/** Gold glow that breathes behind important actions (SOS, call, connected badge). */
fun Modifier.goldGlowPulse(color: Color = Ash.Gold, radius: Dp = 18.dp): Modifier = composed {
    if (!loopsOn()) return@composed this
    val t = rememberInfiniteTransition(label = "glow")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glowP")
    drawBehind {
        val r = size.minDimension / 2f + radius.toPx() * p
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.35f * (1f - p * 0.6f)), Color.Transparent), center, r), r, center)
    }
}

/** Loading shimmer: a gold sheen sweeping across a placeholder. Static placeholder colour when motion is off. */
fun Modifier.shimmer(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)): Modifier = composed {
    val base = this.clip(shape).background(Ash.Elevated)
    if (!loopsOn()) return@composed base
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "shX")
    base.drawBehind {
        val w = size.width
        drawRect(Brush.linearGradient(listOf(Color.Transparent, Ash.Gold.copy(alpha = 0.18f), Color.Transparent),
            start = Offset(w * x - w * 0.4f, 0f), end = Offset(w * x, size.height)))
    }
}

/** A few shimmering lines while something loads. */
@Composable
fun ShimmerBlock(lines: Int = 3, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        repeat(lines) { i -> Box(Modifier.fillMaxWidth(if (i == lines - 1) 0.6f else 1f).height(14.dp).shimmer()) }
    }
}

/**
 * Connection radar: concentric gold rings expanding from the centre with a rotating sweep while searching, a calm
 * steady glow when connected, a slow amber blink while connecting, grey when off and red on a problem.
 */
@Composable
fun ConnectionRadar(kind: LinkStatus.Kind, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    val color = when (kind) {
        LinkStatus.Kind.CONNECTED -> Ash.Green
        LinkStatus.Kind.SEARCHING, LinkStatus.Kind.CONNECTING -> Ash.Gold
        LinkStatus.Kind.PROBLEM -> Ash.Red
        LinkStatus.Kind.OFF -> Ash.Muted
    }
    val loops = loopsOn() && kind != LinkStatus.Kind.OFF && kind != LinkStatus.Kind.PROBLEM
    val t = rememberInfiniteTransition(label = "radar")
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (kind == LinkStatus.Kind.CONNECTED) 2400 else 1600, easing = LinearEasing)), label = "ring")
    val sweep by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "sweep")
    Canvas(modifier.size(size)) {
        val c = center; val max = this.size.minDimension / 2f
        // static rings
        for (i in 1..3) drawCircle(color.copy(alpha = 0.18f), max * i / 3f, c, style = Stroke(1.dp.toPx()))
        if (loops) {
            // expanding rings
            for (k in 0..1) {
                val p = (ring + k * 0.5f) % 1f
                drawCircle(color.copy(alpha = 0.55f * (1f - p)), max * p, c, style = Stroke(2.dp.toPx()))
            }
            if (kind != LinkStatus.Kind.CONNECTED) rotate(sweep, c) {
                drawArc(Brush.sweepGradient(listOf(Color.Transparent, color.copy(alpha = 0.45f)), c), 0f, 70f, true,
                    topLeft = Offset(c.x - max, c.y - max), size = androidx.compose.ui.geometry.Size(max * 2, max * 2))
            }
        }
        drawCircle(color, max * 0.18f, c)
    }
}

/** Small animated chip: radar dot + text, colour follows the state. */
@Composable
fun ConnectionChip(kind: LinkStatus.Kind, text: String, modifier: Modifier = Modifier) {
    val color = when (kind) {
        LinkStatus.Kind.CONNECTED -> Ash.Green
        LinkStatus.Kind.PROBLEM -> Ash.Red
        LinkStatus.Kind.OFF -> Ash.Muted
        else -> Ash.Gold
    }
    val pulse = if (loopsOn() && kind == LinkStatus.Kind.CONNECTING) {
        val t = rememberInfiniteTransition(label = "chip")
        t.animateFloat(0.45f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "chipA").value
    } else 1f
    val scale by animateFloatAsState(1f, spring(dampingRatio = 0.6f), label = "chipS")
    Row(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f))
        .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).graphicsLayer { alpha = pulse }.clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

/** Gentle up-and-down float for empty-state and hero icons. */
fun Modifier.floating(amplitude: Dp = 6.dp): Modifier = composed {
    if (!loopsOn()) return@composed this
    val t = rememberInfiniteTransition(label = "float")
    val y by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "floatY")
    graphicsLayer { translationY = y * amplitude.toPx() }
}
