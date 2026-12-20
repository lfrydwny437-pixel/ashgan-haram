package ir.ashganharam.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.feedback.Feedback
import ir.ashganharam.app.core.i18n.I18n
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun isOnline(c: Context): Boolean = runCatching {
    val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    if (Build.VERSION.SDK_INT >= 23) cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    else @Suppress("DEPRECATION") (cm.activeNetworkInfo?.isConnected == true)
}.getOrDefault(false)

private fun env(c: Context) = Feedback.Env(
    runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?",
    Build.VERSION.SDK_INT, (Build.MANUFACTURER ?: "") + " " + (Build.MODEL ?: ""), I18n.lang.tag,
)

private fun categoryLabel(id: String) = when (id) {
    "bug" -> tr("اشکال", "خلل", "Bug")
    "idea" -> tr("پیشنهاد", "اقتراح", "Idea")
    "map" -> tr("نقشه و مکان‌ها", "الخريطة والأماكن", "Map & places")
    "mesh" -> tr("شبکهٔ آفلاین", "الشبكة دون إنترنت", "Offline network")
    "language" -> tr("ترجمه و زبان", "الترجمة واللغة", "Translation")
    else -> tr("سایر", "أخرى", "Other")
}

/** Opens the prefilled GitHub issue in the user's browser. */
fun sendFeedbackGithub(c: Context, i: Feedback.Item): Boolean = runCatching {
    c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Feedback.issueUrl(i, env(c)))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
}.getOrDefault(false)

/** E-mail fallback (works without a GitHub account); attaches the screenshot when there is one. */
fun sendFeedbackEmail(c: Context, app: AshganApplication, i: Feedback.Item): Boolean = runCatching {
    val body = Feedback.body(i, env(c))
    val shot = i.screenshot?.let { File(app.feedback.shotDir, it) }?.takeIf { it.exists() }
    val intent = if (shot != null) {
        val uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", shot)
        Intent(Intent.ACTION_SEND).setType("message/rfc822").putExtra(Intent.EXTRA_EMAIL, arrayOf(Feedback.EMAIL)).putExtra(Intent.EXTRA_SUBJECT, Feedback.mailSubject(i))
            .putExtra(Intent.EXTRA_TEXT, body).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .also { it.clipData = android.content.ClipData.newRawUri("screenshot", uri) }
    } else Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Feedback.EMAIL)).putExtra(Intent.EXTRA_SUBJECT, Feedback.mailSubject(i)).putExtra(Intent.EXTRA_TEXT, body)
    c.startActivity(Intent.createChooser(intent, tr("فرستادن با ایمیل", "إرسال بالبريد", "Send by e-mail")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)); true
}.getOrDefault(false)

/** «رأيك / نظر شما»: rating, category, text and an optional screenshot; saved locally and queued until online. */
@Composable
fun FeedbackScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by app.feedback.items.collectAsState()
    var stars by remember { mutableIntStateOf(0) }
    var category by remember { mutableStateOf("idea") }
    var text by remember { mutableStateOf("") }
    var shot by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var online by remember { mutableStateOf(isOnline(context)) }
    LaunchedEffect(Unit) { app.feedback.prompted = true; while (true) { online = isOnline(context); kotlinx.coroutines.delay(5000) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            shot = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
                    val sc = minOf(1f, 1280f / maxOf(bmp.width, bmp.height))
                    val s = if (sc < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt(), (bmp.height * sc).toInt(), true) else bmp
                    val name = "shot-" + System.currentTimeMillis() + ".jpg"
                    File(app.feedback.shotDir, name).outputStream().use { s.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }
                    name
                }.getOrNull()
            }
        }
    }
    ScreenScaffold(tr("نظر شما", "رأيك", "Your feedback"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("نظرتان روی همین گوشی ذخیره می‌شود. هر وقت اینترنت داشتید، با یک لمس به صفحهٔ پروژه در GitHub یا با ایمیل فرستاده می‌شود. چیزی خودکار فرستاده نمی‌شود.",
                "يُحفظ رأيك على هذا الهاتف. متى توفّر الإنترنت يُرسَل بلمسة إلى صفحة المشروع على GitHub أو بالبريد. لا يُرسَل شيء تلقائيًا.",
                "Your feedback is saved on this phone. Whenever you are online, one tap sends it to the project's GitHub page or by e-mail. Nothing is sent automatically."))
            AshCard {
                Text(tr("چه امتیازی می‌دهید؟", "كم تقيّم التطبيق؟", "How would you rate it?"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    (1..5).forEach { n ->
                        val on = n <= stars
                        val sc by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "star")
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).pressable({ stars = n }, RoundedCornerShape(14.dp)).padding(4.dp)) {
                            Icon3D(R.drawable.ic3d_star, 40.dp, Modifier.scale(sc).alpha(if (on) 1f else 0.28f))
                        }
                    }
                }
            }
            AshCard {
                Text(tr("موضوع", "الموضوع", "Topic"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Feedback.CATEGORIES.forEach { c ->
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (category == c) Ash.Gold else Ash.Surface).pressable({ category = c }, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(categoryLabel(c), color = if (category == c) Color(0xFF1A1206) else Ash.Cream, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                AshField(text, { text = it.take(4000) }, tr("بنویسید چه چیزی خوب بود یا باید بهتر شود…", "اكتب ما أعجبك أو ما يجب تحسينه…", "Tell us what worked or what should be better…"))
                Text(tr("شماره تلفن یا اطلاعات شخصی ننویسید؛ متن در GitHub عمومی دیده می‌شود.", "لا تكتب رقم هاتف أو معلومات شخصية؛ النص يظهر علنًا على GitHub.", "Don't write phone numbers or personal details; the text is public on GitHub."),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GoldButton(if (shot == null) tr("افزودن عکس صفحه (اختیاری)", "إضافة لقطة شاشة (اختياري)", "Add a screenshot (optional)") else tr("عوض کردن عکس", "تغيير الصورة", "Change picture"),
                        { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    shot?.let { name ->
                        val bmp = remember(name) { BitmapFactory.decodeFile(File(app.feedback.shotDir, name).absolutePath) }
                        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.padding(start = 8.dp).size(56.dp).clip(RoundedCornerShape(10.dp)))
                    }
                }
                GoldButton(if (online) tr("ذخیره و فرستادن", "حفظ وإرسال", "Save and send") else tr("ذخیره در صف (بدون اینترنت)", "حفظ في الطابور (دون إنترنت)", "Save to the queue (offline)"), {
                    val item = Feedback.Item(ir.ashganharam.app.mesh.Envelope.newId().take(12), System.currentTimeMillis(), stars, category, text.trim(), shot)
                    app.feedback.add(item)
                    msg = if (online && sendFeedbackGithub(context, item)) { app.feedback.markSent(item.id, System.currentTimeMillis()); tr("صفحهٔ GitHub باز شد؛ آنجا «Submit» را بزنید. سپاس!", "فُتحت صفحة GitHub؛ اضغط «Submit» هناك. شكرًا!", "GitHub opened; press «Submit» there. Thank you!") }
                        else tr("ذخیره شد ✓ وقتی اینترنت آمد از همین صفحه یا خانه بفرستید.", "حُفظ ✓ أرسله من هنا أو من الرئيسية عند توفر الإنترنت.", "Saved ✓ Send it from here or Home when you are online.")
                    stars = 0; text = ""; shot = null
                }, Modifier.fillMaxWidth().padding(top = 10.dp), enabled = Feedback.valid(stars, category, text))
                AnimatedVisibility(msg != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { Text(msg.orEmpty(), color = Ash.Green, modifier = Modifier.padding(top = 6.dp)) }
            }
            if (items.isNotEmpty()) Text(tr("نظرهای من", "آرائي", "My feedback"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
            items.reversed().forEach { i ->
                AshCard(borderColor = if (i.queued) Ash.Gold.copy(alpha = 0.6f) else Ash.Border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        repeat(i.stars) { Icon3D(R.drawable.ic3d_star, 16.dp) }
                        Text(" • " + categoryLabel(i.category) + " • " + if (i.queued) tr("در صف", "في الطابور", "Queued") else tr("باز شد برای ارسال", "فُتح للإرسال", "Opened to send"),
                            color = if (i.queued) Ash.Gold else Ash.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                    if (i.text.isNotBlank()) Text(i.text.take(240), color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GoldButton("GitHub", { if (sendFeedbackGithub(context, i)) app.feedback.markSent(i.id, System.currentTimeMillis()) }, Modifier.weight(1f), enabled = online)
                        GoldButton(tr("ایمیل", "البريد", "E-mail"), { if (sendFeedbackEmail(context, app, i)) app.feedback.markSent(i.id, System.currentTimeMillis()) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                        GoldButton(tr("حذف", "حذف", "Delete"), { app.feedback.remove(i.id) }, Modifier.weight(0.7f), color = Ash.Elevated, textColor = Ash.Muted)
                    }
                }
            }
            if (!online) Text(tr("اکنون اینترنت ندارید؛ ایمیل هم در صندوق خروجی می‌ماند تا وصل شوید.", "لا إنترنت الآن؛ البريد يبقى في صندوق الصادر حتى الاتصال.", "No internet now; an e-mail waits in your outbox until you connect."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
