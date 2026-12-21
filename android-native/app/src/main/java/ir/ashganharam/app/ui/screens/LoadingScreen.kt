package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import ir.ashganharam.app.ui.components.appearIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion

/** Loading screen: the percentage is the real progress of first-run preparation, never a timer. */
@Composable
fun LoadingScreen(progress: Float, label: String, error: String?, onRetry: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val shown by animateFloatAsState(progress, if (reduce) tween(0) else tween(180), label = "p")
    val pct = (progress * 100).toInt().coerceIn(0, 100)
    Column(
        Modifier.fillMaxSize().background(Ash.Bg).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // v1.19: the official logo (dome, minarets and the «عاشقان حرم» calligraphy) opens the app.
        Image(painterResource(R.drawable.brand_logo), tr("عاشقان حرم", "عشّاق الحرم", "Asheghan Haram"), contentScale = ContentScale.Fit,
            modifier = Modifier.size(200.dp).appearIn())
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(2.2f).clip(RoundedCornerShape(28.dp)).border(1.dp, Ash.Border, RoundedCornerShape(28.dp))) {
            Image(painterResource(R.drawable.photo_shrine_husayn_dome), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Ash.Bg.copy(alpha = 0.7f)))))
            Text(tr("حرم امام حسین (ع) — کربلا", "مرقد الإمام الحسين (ع) — كربلاء", "Imam Husayn Shrine — Karbala"), color = Ash.Cream, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.BottomStart).padding(14.dp))
        }
        Spacer(Modifier.height(28.dp))
        Text(Geo.faDigits("$pct") + tr("٪", "٪", "%"), color = Ash.Green, fontSize = 40.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Ash.Elevated)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceIn(0f, 1f)).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(Ash.Gold, Ash.GoldLight))))
        }
        Spacer(Modifier.height(12.dp))
        Text(if (error == null) label else tr("آماده‌سازی کامل نشد", "لم يكتمل التجهيز", "Preparation did not finish"), color = Ash.Muted, style = MaterialTheme.typography.bodyMedium)
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = Ash.Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            GoldButton(tr("تلاش دوباره", "إعادة المحاولة", "Try again"), onRetry)
        }
    }
}
