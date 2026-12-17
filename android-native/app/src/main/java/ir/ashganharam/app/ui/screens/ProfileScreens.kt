package ir.ashganharam.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.ImageUtils
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.AshField
import ir.ashganharam.app.ui.components.Avatar
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Display name + profile photo. Photo from the gallery (system photo picker, no storage permission) or the
 * camera (system camera app, no camera permission); the user frames it in a circle (drag + zoom).
 */
@Composable
fun ProfileEditScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by app.profile.profile.collectAsState()
    var name by remember { mutableStateOf(profile.name) }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    var msg by remember { mutableStateOf<String?>(null) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { ImageUtils.decodeUri(context, uri, 1024) }
            if (b == null) msg = "این عکس خوانده نشد. عکس دیگری انتخاب کنید." else { source = b; zoom = 1f; dx = 0f; dy = 0f; msg = null }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { b ->
        if (b != null) { source = b; zoom = 1f; dx = 0f; dy = 0f; msg = null }
    }
    val preview = remember(source, zoom, dx, dy) { source?.let { ImageUtils.circle(ImageUtils.squareCrop(it, 360, zoom, dx, dy)).asImageBitmap() } }

    ScreenScaffold("پروفایل من", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(180.dp).pointerInput(source) {
                detectDragGestures { _, d -> dx = (dx - d.x / 300f).coerceIn(-1f, 1f); dy = (dy - d.y / 300f).coerceIn(-1f, 1f) }
            }, contentAlignment = Alignment.Center) {
                if (preview != null) Image(preview, null, contentScale = ContentScale.Crop, modifier = Modifier.size(180.dp).clip(CircleShape).border(2.dp, Ash.Gold, CircleShape))
                else Avatar(profile.thumbB64, name.ifBlank { "زائر" }, 180.dp, bitmap = profile.avatar, ring = Ash.Gold)
            }
            if (source != null) {
                Text("عکس را بکشید تا در دایره جا شود؛ با نوار زیر بزرگ‌نمایی کنید.", color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Slider(zoom, { zoom = it }, valueRange = 1f..3f, colors = SliderDefaults.colors(thumbColor = Ash.Gold, activeTrackColor = Ash.Gold, inactiveTrackColor = Ash.Elevated))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoldButton("از گالری", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                GoldButton("دوربین", { runCatching { camera.launch(null) }.onFailure { msg = "برنامهٔ دوربین پیدا نشد." } }, color = Ash.Elevated, textColor = Ash.Cream)
                if (profile.thumbB64 != null && source == null) GoldButton("حذف عکس", { app.profile.clearPhoto() }, color = Ash.Elevated, textColor = Ash.Cream)
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text("نام نمایشی", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                AshField(name, { name = it.take(40) }, "مثلاً: علی از تهران", singleLine = true)
                Spacer(Modifier.height(6.dp))
                Text("شناسهٔ گوشی: " + MeshIdentity.fingerprint, color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            InfoBanner("نام و عکس کوچک شما همراه پیام‌های عمومی، درخواست کمک و موکب‌هایی که ثبت می‌کنید برای گوشی‌های نزدیک فرستاده می‌شود تا شما را بشناسند. " +
                "این اطلاعات فقط روی گوشی خودتان ذخیره است و تأییدشده نیست؛ دیگران همیشه شناسهٔ گوشی را هم کنار نام می‌بینند.")
            msg?.let { InfoBanner(it, Ash.Red) }
            GoldButton("ذخیره", {
                app.profile.setName(name)
                val s = source
                scope.launch {
                    if (s != null) app.profile.setPhoto(ImageUtils.squareCrop(s, 512, zoom, dx, dy))
                    onBack()
                }
            }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Header card on the profile tab. */
@Composable
fun ProfileHeaderCard(app: AshganApplication, onEdit: () -> Unit) {
    val p by app.profile.profile.collectAsState()
    AshCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.thumbB64, p.name.ifBlank { "زائر" }, 56.dp, bitmap = p.avatar)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name.ifBlank { "زائر " + MeshIdentity.fingerprint.take(4) }, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text(if (p.name.isBlank()) "نام و عکس خود را اضافه کنید تا دیگران شما را بشناسند." else "بدون ثبت‌نام؛ همه‌چیز روی همین گوشی می‌ماند.",
                    color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.clip(CircleShape).background(Ash.Elevated).border(1.dp, Ash.Border, CircleShape)) {
                GoldButton("ویرایش", onEdit, color = Ash.Elevated, textColor = Ash.GoldLight)
            }
        }
    }
}
