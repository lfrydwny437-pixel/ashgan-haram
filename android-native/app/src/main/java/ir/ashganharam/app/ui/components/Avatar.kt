package ir.ashganharam.app.ui.components

import ir.ashganharam.app.core.i18n.tr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.core.ImageUtils
import ir.ashganharam.app.ui.theme.Ash

/** Round avatar: a photo when there is one, otherwise the first letter of the name in gold. */
@Composable
fun Avatar(b64: String?, name: String, size: Dp = 40.dp, bitmap: ImageBitmap? = null, ring: Color = Ash.Gold.copy(alpha = 0.6f)) {
    val img = bitmap ?: remember(b64) { ImageUtils.fromB64(b64) }
    Box(
        Modifier.size(size).clip(CircleShape).background(Ash.Elevated).border(1.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        else { val ini = ir.ashganharam.app.core.contacts.Messaging.initials(name.ifBlank { tr("؟", "؟", "?") })
            Text(ini, color = Ash.GoldLight, fontWeight = FontWeight.Bold, fontSize = (size.value * (if (ini.length > 1) 0.34f else 0.42f)).sp) }
    }
}

@Composable
fun AshField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier,
    singleLine: Boolean = false, keyboard: KeyboardOptions = KeyboardOptions.Default,
) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Elevated).border(1.dp, Ash.Border, RoundedCornerShape(14.dp)).padding(12.dp)) {
        if (value.isEmpty()) Text(hint, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        BasicTextField(value, onChange, singleLine = singleLine, keyboardOptions = keyboard,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
    }
}
