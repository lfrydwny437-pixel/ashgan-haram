package ir.ashganharam.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ir.ashganharam.app.core.i18n.I18n
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.R

object Ash {
    /** "Pure black (AMOLED)" appearance: same gold, deeper blacks. State-backed so the whole UI recomposes. */
    var amoled by androidx.compose.runtime.mutableStateOf(false)
    /** v1.18 §2.55: high contrast for strong sunlight (pure black, white text, strong gold borders). */
    var contrast by androidx.compose.runtime.mutableStateOf(false)
    val Bg get() = if (amoled || contrast) Color(0xFF000000) else Color(0xFF080807)
    val Surface get() = if (contrast) Color(0xFF000000) else if (amoled) Color(0xFF0C0B09) else Color(0xFF151310)
    val Elevated get() = if (contrast) Color(0xFF1C1710) else if (amoled) Color(0xFF16130F) else Color(0xFF201B15)
    val Border get() = if (contrast) Color(0xFFE5B65D) else Color(0xFF3B3020)
    val Gold get() = if (contrast) Color(0xFFFFC24D) else Color(0xFFC99A43)
    val GoldLight get() = if (contrast) Color(0xFFFFD27A) else Color(0xFFE5B65D)
    val Cream get() = if (contrast) Color(0xFFFFFFFF) else Color(0xFFF1E9D9)
    val Muted get() = if (contrast) Color(0xFFE6DDCC) else Color(0xFFB5AA98)
    val Green = Color(0xFF4F9B70)
    val Red = Color(0xFFD94848) // SOS only
}

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

/** True when the user asked for reduced motion in settings. */
val LocalReduceMotion = staticCompositionLocalOf { false }

private fun typography(): Typography {
    val base = Typography()
    fun TextStyle.v() = copy(fontFamily = Vazirmatn)
    return Typography(
        displayLarge = base.displayLarge.v(), displayMedium = base.displayMedium.v(), displaySmall = base.displaySmall.v(),
        headlineLarge = base.headlineLarge.v(), headlineMedium = base.headlineMedium.v(), headlineSmall = base.headlineSmall.v(),
        titleLarge = base.titleLarge.v().copy(fontWeight = FontWeight.Bold), titleMedium = base.titleMedium.v().copy(fontWeight = FontWeight.Bold),
        titleSmall = base.titleSmall.v(), bodyLarge = base.bodyLarge.v().copy(lineHeight = 28.sp), bodyMedium = base.bodyMedium.v().copy(lineHeight = 24.sp),
        bodySmall = base.bodySmall.v(), labelLarge = base.labelLarge.v(), labelMedium = base.labelMedium.v(), labelSmall = base.labelSmall.v(),
    )
}

@Composable
fun AshganTheme(textScale: Float, reduceMotion: Boolean, amoled: Boolean = false, contrast: Boolean = false, content: @Composable () -> Unit) {
    Ash.amoled = amoled
    Ash.contrast = contrast
    val colors = darkColorScheme(
        primary = Ash.Gold, onPrimary = Color(0xFF1A1206), secondary = Ash.GoldLight,
        background = Ash.Bg, onBackground = Ash.Cream, surface = Ash.Surface, onSurface = Ash.Cream,
        surfaceVariant = Ash.Elevated, onSurfaceVariant = Ash.Muted, outline = Ash.Border,
        error = Ash.Red, tertiary = Ash.Green,
    )
    val density = LocalDensity.current
    CompositionLocalProvider(
        // Persian and Arabic are right-to-left; English is left-to-right.
        LocalLayoutDirection provides (if (I18n.lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr),
        LocalReduceMotion provides reduceMotion,
        LocalDensity provides Density(density.density, density.fontScale * textScale),
    ) {
        MaterialTheme(colorScheme = colors, typography = typography(), content = content)
    }
}
