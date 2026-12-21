package ir.ashganharam.app.ui.components

import ir.ashganharam.app.core.i18n.tr

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Shared-element hero between screens; disabled when reduce motion is on. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedHero(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    if (LocalReduceMotion.current) return this
    val state = with(shared) { rememberSharedContentState(key) }
    return with(shared) { this@sharedHero.sharedElement(state, anim) }
}

/**
 * Container transform: a list card grows into its detail screen (and shrinks back). Same key on the card and on the
 * detail screen's root. Off with reduce motion and on low-RAM phones.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedContainer(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    if (LocalReduceMotion.current || ir.ashganharam.app.core.LocalPerf.current.lite) return this
    val state = with(shared) { rememberSharedContentState("c-$key") }
    return with(shared) {
        this@sharedContainer.sharedBounds(
            state, anim,
            boundsTransform = { _, _ -> spring(dampingRatio = 0.86f, stiffness = 380f) },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
        )
    }
}

/** Slight scale-down while pressed. */
@Composable
fun Modifier.pressable(onClick: () -> Unit, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(24.dp)): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val s by animateFloatAsState(if (pressed && !reduce) 0.94f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "press")
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clip(shape)
        .clickable(interactionSource = source, indication = ripple(color = Ash.Gold), onClick = onClick)
}

/** Fade + rise on first appearance, staggered by index. */
@Composable
fun Modifier.enterStagger(index: Int): Modifier {
    val reduce = LocalReduceMotion.current || ir.ashganharam.app.core.LocalPerf.current.lite
    if (reduce || index > 14) return this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(45L * index); a.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 220f)) }
    return graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1f - a.value) * 48f; val sc = 0.96f + 0.04f * a.value; scaleX = sc; scaleY = sc }
}

@Composable
fun Icon3D(res: Int, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.size(size))
}

@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().background(Ash.Bg).navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("بازگشت", "رجوع", "Back"), tint = Ash.Cream) }
            } else Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = Ash.Cream, modifier = Modifier.weight(1f))
            actions()
        }
        content()
    }
}

@Composable
fun AshCard(modifier: Modifier = Modifier, borderColor: Color = Ash.Border, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        // v1.19 motion: every card fades and rises in the first time it appears (off with reduce motion).
        modifier = modifier.appearIn(), shape = RoundedCornerShape(22.dp), color = Ash.Surface,
        border = BorderStroke(1.dp, borderColor),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun Pill(text: String, color: Color = Ash.Gold, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) { Text(text, color = color, style = MaterialTheme.typography.labelMedium) }
}

@Composable
fun InfoBanner(text: String, color: Color = Ash.Gold, modifier: Modifier = Modifier, icon: Int? = null) {
    Row(
        modifier.fillMaxWidth().appearIn(60).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(16.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon3D(icon, 24.dp) else Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ash.Cream, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun EmptyState(icon: Int, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().appearIn().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon3D(icon, 72.dp, Modifier.floating())
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ash.Cream, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Ash.Muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Ash.Gold, textColor: Color = Color(0xFF1A1206), icon: Int? = null) {
    Box(
        modifier.then(if (enabled) Modifier.pressable(onClick, RoundedCornerShape(50)) else Modifier)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(color, if (color == Ash.Gold) Ash.GoldLight else color.copy(alpha = 0.85f)))
                        else androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Ash.Elevated, Ash.Elevated)))
            .padding(horizontal = 26.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon == null) Text(text, color = if (enabled) textColor else Ash.Muted, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.graphicsLayer { })
        else IconText(icon, text, color = if (enabled) textColor else Ash.Muted, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, iconSize = 22.dp)
    }
}

/** A Fluent 3D icon followed by text (replaces the old "emoji + text" labels). */
@Composable
fun IconText(
    icon: Int, text: String, modifier: Modifier = Modifier, color: Color = Ash.Cream,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null, iconSize: Dp = 20.dp, maxLines: Int = Int.MAX_VALUE,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon3D(icon, iconSize); Spacer(Modifier.width(6.dp))
        Text(text, color = color, style = style, fontWeight = fontWeight, maxLines = maxLines)
    }
}

/** Text that may start with a plain emoji (e.g. a message from an older version): the emoji is drawn as its 3D icon. */
@Composable
fun EmojiAwareText(
    text: String, modifier: Modifier = Modifier, color: Color = Ash.Cream,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge, maxLines: Int = Int.MAX_VALUE,
) {
    val (icon, rest) = remember(text) { ir.ashganharam.app.core.Emoji3D.split(text) }
    val clean = remember(rest) { ir.ashganharam.app.core.Emoji3D.strip(rest) }
    if (icon == null) Text(clean, modifier, color = color, style = style, maxLines = maxLines)
    else IconText(icon, clean, modifier, color, style, iconSize = 22.dp, maxLines = maxLines)
}
