package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion

private data class Tab(val route: Route, val label: String, val icon: ImageVector)

@Composable
fun BottomBar(current: Route, onSelect: (Route) -> Unit, modifier: Modifier = Modifier) {
    val tabs = listOf(
        Tab(Route.Home, tr("خانه", "الرئيسية", "Home"), Icons.Filled.Home),
        Tab(Route.MapR(), tr("نقشه", "الخريطة", "Map"), Icons.Filled.LocationOn),
        Tab(Route.Companions, tr("همراهان", "الرفاق", "Companions"), PeopleIcon),
        Tab(Route.Quran, tr("قرآن", "القرآن", "Quran"), Icons.Filled.Star),
        Tab(Route.Profile, tr("پروفایل", "الملف", "Profile"), Icons.Filled.Person),
    )
    val reduce = LocalReduceMotion.current
    val selectedIndex = tabs.indexOfFirst { it.route == current }.coerceAtLeast(0)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Ash.Surface)
            .border(1.dp, Ash.Border, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .navigationBarsPadding()
            .height(76.dp)
            .padding(horizontal = 6.dp),
    ) {
        val tabW = maxWidth / tabs.size
        // One gold pill that slides (spring) to the selected tab and stretches a little while moving.
        val x by androidx.compose.animation.core.animateDpAsState(tabW * selectedIndex,
            if (reduce) androidx.compose.animation.core.tween(0) else androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 420f), label = "pill")
        val target = tabW * selectedIndex
        val stretch = if (reduce) 0f else ((x - target).value / tabW.value).let { kotlin.math.abs(it) }.coerceIn(0f, 1f)
        Box(
            Modifier.align(Alignment.TopStart).padding(top = 10.dp).offset(x = x + (tabW - 52.dp) / 2)
                .size(52.dp, 32.dp).graphicsLayer { scaleX = 1f + 0.5f * stretch }
                .clip(CircleShape).background(Ash.Gold.copy(alpha = 0.24f))
        )
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { i, t ->
                val selected = i == selectedIndex
                val tint by animateColorAsState(if (selected) Ash.GoldLight else Ash.Muted, label = "tint")
                val lift by animateFloatAsState(if (selected && !reduce) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 500f), label = "lift")
                Column(
                    Modifier.weight(1f).pressable({ onSelect(t.route) }, RoundedCornerShape(18.dp)).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(48.dp, 32.dp), contentAlignment = Alignment.Center) {
                        Icon(t.icon, contentDescription = t.label, tint = tint, modifier = Modifier.graphicsLayer { val sc = 1f + 0.12f * lift; scaleX = sc; scaleY = sc; translationY = -2f * lift })
                    }
                    Text(t.label, color = tint, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/** Two people (Material "Group" path, Apache-2.0); the core icon set has no group icon. */
private val PeopleIcon: ImageVector by lazy {
    ImageVector.Builder("people", 24.dp, 24.dp, 24f, 24f).addPath(
        androidx.compose.ui.graphics.vector.PathParser().parsePathString(
            "M16,11c1.66,0 2.99,-1.34 2.99,-3S17.66,5 16,5c-1.66,0 -3,1.34 -3,3s1.34,3 3,3zM8,11c1.66,0 2.99,-1.34 2.99,-3S9.66,5 8,5C6.34,5 5,6.34 5,8s1.34,3 3,3zM8,13c-2.33,0 -7,1.17 -7,3.5L1,19h14v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5zM16,13c-0.29,0 -0.62,0.02 -0.97,0.05 1.16,0.84 1.97,1.97 1.97,3.45L17,19h6v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5z"
        ).toNodes(),
        fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
    ).build()
}
