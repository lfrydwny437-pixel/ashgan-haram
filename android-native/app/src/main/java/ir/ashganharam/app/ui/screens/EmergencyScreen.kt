package ir.ashganharam.app.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.LocationHelper
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch

private enum class SosStep { Idle, Consent, Sending }

@Composable
fun EmergencyScreen(app: AshganApplication, nav: Navigator, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mesh by app.mesh.state.collectAsState()
    val sosAll by app.mesh.sos.collectAsState(initial = emptyList())
    var step by remember { mutableStateOf(SosStep.Idle) }
    var understood by remember { mutableStateOf(false) }
    var shareLocation by remember { mutableStateOf(true) }
    var landmark by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    val now = System.currentTimeMillis()
    val mine = sosAll.firstOrNull { it.isMine && it.kind == "sos" && it.expiresAtMs > now }
    val myCancel = sosAll.firstOrNull { it.isMine && it.kind == "sos-cancel" && mine != null && it.createdAtMs > mine.createdAtMs }
    val myActive = mine != null && myCancel == null
    val cancels = sosAll.filter { it.kind == "sos-cancel" }
    val others = sosAll.filter { s -> !s.isMine && s.kind == "sos" && s.expiresAtMs > now && cancels.none { it.senderKeyId == s.senderKeyId && it.createdAtMs > s.createdAtMs } }

    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    fun dial(n: String) { runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n"))) } }

    ScreenScaffold("اضطراری", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner("این برنامه جایگزین خدمات امدادی رسمی نیست. در خطر جدی فوراً با شماره‌های اضطراری تماس بگیرید یا از نیروهای امدادی و خادمان حرم کمک بخواهید.", Ash.Red)

            AshCard(Modifier.fillMaxWidth()) {
                Text("شماره‌های اضطراری عراق", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                listOf("۹۱۱" to "911" to "شمارهٔ واحد اضطراری (عراق فدرال)", "۱۲۲" to "122" to "اورژانس / آمبولانس", "۱۰۴" to "104" to "پلیس", "۱۱۵" to "115" to "دفاع مدنی / آتش‌نشانی")
                    .forEach { (nums, label) ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(Ash.Elevated)
                                .pressable({ dial(nums.second) }, RoundedCornerShape(14.dp)).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, color = Ash.Cream, modifier = Modifier.weight(1f))
                            Text(nums.first, color = Ash.GoldLight, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                    }
                Spacer(Modifier.height(6.dp))
                Text("منبع: سفارت آمریکا در عراق، اپراتور زین عراق و توصیه‌نامهٔ سفر دولت بریتانیا (بررسی‌شده آذر ۱۴۰۵). شماره‌ها ممکن است در اقلیم کردستان متفاوت باشد؛ محلی هم بپرسید.",
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }

            AnimatedContent(targetState = if (myActive) "active" else step.name, label = "sos") { s ->
                when (s) {
                    "active" -> AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Red) {
                        Text("درخواست کمک شما فعال است", color = Ash.Red, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        val handed = mine?.handedToPeers ?: 0
                        Text(
                            if (handed == 0) "هنوز به هیچ گوشی نزدیکی تحویل نشده و در صف مانده است. به محض اتصال یک گوشی، ارسال می‌شود. (شبکه: " +
                                (if (mesh.running) "روشن" else "خاموش") + ")"
                            else "به " + Geo.faDigits("$handed") + " گوشی نزدیک تحویل شد. این به معنی دیده شدن یا رسیدن کمک نیست.",
                            color = Ash.Cream, style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(10.dp))
                        GoldButton("لغو درخواست کمک (پیدا شدم / نیاز ندارم)", {
                            scope.launch { app.mesh.send("sos-cancel", "درخواست کمک لغو شد") }
                        }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
                    }
                    "Idle" -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        SosButton { step = SosStep.Consent; understood = false }
                        Spacer(Modifier.height(8.dp))
                        Text("درخواست کمک برای زائران نزدیک از طریق شبکهٔ آفلاین", color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    "Consent" -> AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Red) {
                        Text("پیش از ارسال درخواست کمک", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("• درخواست شما بدون اینترنت به گوشی‌های نزدیکی که این برنامه را باز دارند ارسال و دست‌به‌دست می‌شود (حداکثر ۸ بار، به مدت ۲ ساعت).\n" +
                            "• این پیام رمزنگاری نشده است؛ هر کسی که برنامه را دارد آن را و موقعیت شما را (اگر اجازه دهید) می‌بیند.\n" +
                            "• هیچ تضمینی برای رسیدن پیام یا کمک وجود ندارد.", color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ارسال موقعیت GPS من", color = Ash.Cream, modifier = Modifier.weight(1f))
                            Switch(shareLocation, {
                                shareLocation = it
                                if (it && !LocationHelper.hasPermission(context)) locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Red, checkedThumbColor = Color.White))
                        }
                        Spacer(Modifier.height(6.dp))
                        Field(landmark, { landmark = it.take(120) }, "نشانی یا نشانه (مثلاً: کنار باب القبله، عمود ۱۲۰۰)")
                        Spacer(Modifier.height(6.dp))
                        Field(note, { note = it.take(200) }, "توضیح کوتاه (اختیاری)")
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(understood, { understood = it }, colors = CheckboxDefaults.colors(checkedColor = Ash.Red))
                            Text("متوجه شدم و رضایت می‌دهم", color = Ash.Cream)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoldButton("ارسال درخواست کمک", {
                                step = SosStep.Sending
                                scope.launch {
                                    if (!mesh.running && app.mesh.hasPermissions()) app.mesh.start()
                                    val loc = if (shareLocation) LocationHelper.current(context, 12000) else null
                                    val text = note.ifBlank { "به کمک نیاز دارم" }
                                    val n = app.mesh.send("sos", text, loc?.latitude, loc?.longitude, landmark)
                                    result = (if (shareLocation && loc == null) "موقعیت GPS پیدا نشد؛ فقط نشانی ارسال می‌شود. " else "") +
                                        (if (n == 0) "هیچ گوشی متصلی نیست؛ درخواست در صف ماند." else "در حال تحویل به " + Geo.faDigits("$n") + " گوشی...")
                                    step = SosStep.Idle
                                }
                            }, enabled = understood && (landmark.isNotBlank() || shareLocation), color = Ash.Red, textColor = Color.White)
                            GoldButton("انصراف", { step = SosStep.Idle }, color = Ash.Elevated, textColor = Ash.Cream)
                        }
                    }
                    else -> AshCard(Modifier.fillMaxWidth()) { Text("در حال گرفتن موقعیت و آماده‌سازی ارسال...", color = Ash.Cream) }
                }
            }
            result?.let { InfoBanner(it) }
            MeshControlCard(app)

            Text("درخواست‌های کمک نزدیک", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
            if (others.isEmpty()) Text("درخواستی دریافت نشده است.", color = Ash.Muted, style = MaterialTheme.typography.bodyMedium)
            val me = remember(others.size) { LocationHelper.lastKnown(context) }
            others.forEach { s ->
                AshCard(Modifier.fillMaxWidth(), borderColor = Ash.Red) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon3D(R.drawable.ic3d_police_car_light, 30.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(s.senderLabel + " • " + timeFa(s.createdAtMs), color = Ash.Cream, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    }
                    Text(s.body, color = Ash.Cream)
                    s.landmark?.let { Text("نشانی: $it", color = Ash.GoldLight) }
                    if (s.lat != null && s.lon != null) {
                        if (me != null) Text("فاصلهٔ مستقیم: " + Geo.formatDistance(Geo.distanceM(me.latitude, me.longitude, s.lat, s.lon)), color = Ash.Muted)
                        Spacer(Modifier.height(6.dp))
                        GoldButton("نمایش روی نقشه", { nav.go(Route.MapR(lat = s.lat, lon = s.lon)) })
                    }
                    Text("از طریق " + Geo.faDigits("${s.hopCount}") + " واسطه • امضای فرستنده بررسی شد", color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Elevated).border(1.dp, Ash.Border, RoundedCornerShape(14.dp)).padding(12.dp)) {
        if (value.isEmpty()) Text(hint, color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
        BasicTextField(value, onChange, textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SosButton(onClick: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "pulse")
    val pulse by t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
        Box(Modifier.size(180.dp).graphicsLayer { val s = if (reduce) 1f else pulse; scaleX = s; scaleY = s }.clip(CircleShape).background(Ash.Red.copy(alpha = 0.18f)))
        Box(
            Modifier.size(150.dp).clip(CircleShape).background(Ash.Red).pressable(onClick, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SOS", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                Text("درخواست کمک", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
