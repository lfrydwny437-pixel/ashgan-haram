package ir.ashganharam.app.ui.screens

import android.app.ActivityManager
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.mesh2.OemAutostart
import ir.ashganharam.app.core.mesh2.Persistence
import ir.ashganharam.app.service.MeshForegroundService
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash

private const val AUTOSTART_OK = "bg_autostart_confirmed"

/** Reads what Android lets an app read about its own background state (re-read on every resume). */
private fun readChecklist(app: AshganApplication, c: Context): List<Persistence.Status> {
    val sdk = Build.VERSION.SDK_INT
    val notif = sdk < 33 || ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val exact = if (Build.VERSION.SDK_INT >= 31) runCatching { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms() }.getOrDefault(true) else true
    val restricted = if (Build.VERSION.SDK_INT >= 28) runCatching { (c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isBackgroundRestricted }.getOrDefault(false) else false
    return Persistence.checklist(sdk, Build.MANUFACTURER ?: "", app.settings.isOn(Keys.BG_SERVICE, true), notif,
        MeshForegroundService.ignoringBatteryOptimizations(c), exact, restricted, app.settings.isOn(AUTOSTART_OK, false))
}

private fun appDetails(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Opens the maker's exact autostart page (first one that exists), with a one-line hint on top; falls back to the app's settings. */
fun openAutostart(c: Context): Boolean {
    val g = OemAutostart.guide(Build.MANUFACTURER ?: "")
    val ok = g.targets.any { t ->
        runCatching {
            val i = Intent().setComponent(ComponentName(t.pkg, t.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("package_name", c.packageName).putExtra("package_label", c.getString(R.string.app_name))
            if (i.resolveActivity(c.packageManager) == null && Build.VERSION.SDK_INT < 30) error("missing")
            c.startActivity(i); true
        }.getOrDefault(false)
    }
    if (!ok) runCatching { c.startActivity(appDetails(c)) }
    Toast.makeText(c, tr(Persistence.hintFa(Build.MANUFACTURER ?: ""), "شغّل مفتاح «عشّاق الحرم».", "Turn on «Ashgan Haram»."), Toast.LENGTH_LONG).show()
    return ok
}

/**
 * «ماندگاری در پس‌زمینه» (v1.13, owner request): a guided checklist that asks for everything with Android's own one-tap
 * dialogs, detects what is already granted, and re-checks whenever the user comes back to the app.
 */
@Composable
fun PersistenceScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(readChecklist(app, context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) list = readChecklist(app, context) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { app.settings.setFlag(Keys.PERSIST_ONBOARDED, true) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { list = readChecklist(app, context) }
    val brand = remember { OemAutostart.guide(Build.MANUFACTURER ?: "") }
    val done = list.count { it.done }

    fun act(item: Persistence.Item) {
        when (item) {
            Persistence.Item.SERVICE -> { app.settings.setFlag(Keys.BG_SERVICE, true); MeshForegroundService.start(context) }
            Persistence.Item.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            // The system dialog «Allow / Deny» — one tap, no settings list to search through.
            Persistence.Item.BATTERY -> runCatching { context.startActivity(MeshForegroundService.batteryOptimizationIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            Persistence.Item.EXACT_ALARMS -> if (Build.VERSION.SDK_INT >= 31) runCatching {
                context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { runCatching { context.startActivity(appDetails(context)) } }
            Persistence.Item.BG_RESTRICTION -> {
                runCatching { context.startActivity(appDetails(context)) }
                Toast.makeText(context, tr("باتری ← «بدون محدودیت» را انتخاب کنید.", "البطارية ← اختر «غير مقيَّد».", "Battery → choose «Unrestricted»."), Toast.LENGTH_LONG).show()
            }
            Persistence.Item.AUTOSTART -> openAutostart(context)
        }
        list = readChecklist(app, context)
    }

    ScreenScaffold(tr("ماندگاری در پس‌زمینه", "البقاء في الخلفية", "Keep running in the background"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoBanner(tr("تا شبکهٔ آفلاین، SOS و یادآورها با بسته بودن برنامه هم کار کنند، این موارد لازم است. هر دکمه همان پنجرهٔ خود اندروید را باز می‌کند؛ فقط «اجازه» را بزنید.",
                "لكي تعمل الشبكة دون إنترنت والاستغاثة والتذكيرات والتطبيق مغلق، يلزم ما يلي. كل زر يفتح نافذة أندرويد نفسها؛ اضغط «سماح» فقط.",
                "For the offline network, SOS and reminders to work with the app closed, these are needed. Each button opens Android's own window; just tap «Allow»."))
            AshCard(borderColor = if (Persistence.complete(list)) Ash.Green else Ash.Gold) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(if (Persistence.complete(list)) R.drawable.ic3d_shield else R.drawable.ic3d_gear, 40.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (Persistence.complete(list)) tr("همه چیز آماده است", "كل شيء جاهز", "All set") else Geo.faDigits("$done") + tr(" از ", " من ", " of ") + Geo.faDigits("${list.size}") + tr(" انجام شده", " مُنجز", " done"),
                            color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                        Text(brand.brandFa + " • " + (Build.MANUFACTURER ?: "") + " " + (Build.MODEL ?: ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                val prog by animateFloatAsState(if (list.isEmpty()) 1f else done.toFloat() / list.size, tween(500), label = "persist")
                LinearProgressIndicator(progress = { prog }, Modifier.fillMaxWidth().padding(top = 10.dp), color = Ash.Gold, trackColor = Ash.Elevated)
            }
            Persistence.next(list)?.let { n ->
                GoldButton(tr("مرحلهٔ بعد: ", "الخطوة التالية: ", "Next step: ") + itemTitle(n), { act(n) }, Modifier.fillMaxWidth())
            }
            list.forEach { st -> ChecklistRow(st, onClick = { act(st.item) },
                onConfirm = if (st.item == Persistence.Item.AUTOSTART && !st.done) ({ app.settings.setFlag(AUTOSTART_OK, true); list = readChecklist(app, context) }) else null) }
            if (brand.steps.isNotEmpty()) AshCard {
                Text(tr("اگر صفحهٔ سازنده باز نشد، دستی:", "إن لم تُفتح صفحة الشركة، يدويًا:", "If the maker's page did not open, by hand:"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                brand.steps.forEachIndexed { i, s -> Text(Geo.faDigits("${i + 1}") + ". " + s, color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
            Text(tr("اندروید به هیچ برنامه‌ای اجازه نمی‌دهد «اجرای خودکار» را خودش روشن کند یا وضعیتش را بخواند؛ برای همین آن یک مورد را بعد از روشن کردن، خودتان تأیید می‌کنید.",
                "لا يسمح أندرويد لأي تطبيق بتشغيل «التشغيل التلقائي» بنفسه أو قراءة حالته؛ لذا تؤكّد هذا البند بنفسك بعد تشغيله.",
                "Android lets no app switch on «autostart» itself or read it; so you confirm that one item yourself after turning it on."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun itemTitle(i: Persistence.Item) = when (i) {
    Persistence.Item.SERVICE -> tr("روشن کردن کار در پس‌زمینه", "تشغيل العمل في الخلفية", "Turn on background running")
    Persistence.Item.NOTIFICATIONS -> tr("اجازهٔ اعلان", "إذن الإشعارات", "Allow notifications")
    Persistence.Item.BATTERY -> tr("بدون محدودیت باتری", "دون قيود البطارية", "No battery restriction")
    Persistence.Item.EXACT_ALARMS -> tr("هشدارهای دقیق", "التنبيهات الدقيقة", "Exact alarms")
    Persistence.Item.BG_RESTRICTION -> tr("برداشتن محدودیت پس‌زمینه", "إزالة تقييد الخلفية", "Remove background restriction")
    Persistence.Item.AUTOSTART -> tr("اجرای خودکار (سازنده)", "التشغيل التلقائي (الشركة)", "Autostart (maker)")
}

private fun itemHint(i: Persistence.Item) = when (i) {
    Persistence.Item.SERVICE -> tr("اعلان ثابت «شبکهٔ آفلاین روشن است» نشان می‌دهد که برنامه زنده است.", "إشعار ثابت يبيّن أن التطبيق يعمل.", "A steady notification shows the app is alive.")
    Persistence.Item.NOTIFICATIONS -> tr("بدون آن، SOS و یادآورها دیده نمی‌شوند.", "بدونه لا تظهر الاستغاثات والتذكيرات.", "Without it SOS and reminders are not shown.")
    Persistence.Item.BATTERY -> tr("پنجرهٔ اندروید: «اجازه» را بزنید.", "نافذة أندرويد: اضغط «سماح».", "Android's window: tap «Allow».")
    Persistence.Item.EXACT_ALARMS -> tr("برای یادآور دارو و اذان سر وقت؛ کلید را روشن کنید.", "لتذكير الدواء والأذان في وقتهما؛ شغّل المفتاح.", "For on-time medication and prayer reminders; turn the switch on.")
    Persistence.Item.BG_RESTRICTION -> tr("اندروید برنامه را «محدود» کرده؛ باتری ← بدون محدودیت.", "قيّد أندرويد التطبيق؛ البطارية ← غير مقيَّد.", "Android restricted the app; Battery → Unrestricted.")
    Persistence.Item.AUTOSTART -> tr("صفحهٔ سازنده باز می‌شود؛ کلید «عاشقان حرم» را روشن کنید و برگردید.", "تُفتح صفحة الشركة؛ شغّل «عشّاق الحرم» وارجع.", "The maker's page opens; switch on «Ashgan Haram» and come back.")
}

@Composable
private fun ChecklistRow(st: Persistence.Status, onClick: () -> Unit, onConfirm: (() -> Unit)?) {
    val border by animateColorAsState(if (st.done) Ash.Green.copy(alpha = 0.6f) else Ash.Border, tween(400), label = "chk")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ash.Surface).border(1.dp, border, RoundedCornerShape(20.dp))
        .pressable(onClick, RoundedCornerShape(20.dp)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(when (st.item) {
                Persistence.Item.SERVICE -> R.drawable.ic3d_antenna_bars
                Persistence.Item.NOTIFICATIONS -> R.drawable.ic3d_bell
                Persistence.Item.BATTERY -> R.drawable.ic3d_battery
                Persistence.Item.EXACT_ALARMS -> R.drawable.ic3d_alarm_clock
                Persistence.Item.BG_RESTRICTION -> R.drawable.ic3d_unlocked
                Persistence.Item.AUTOSTART -> R.drawable.ic3d_gear
            }, 32.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(itemTitle(st.item), color = Ash.Cream, fontWeight = FontWeight.Bold)
                Text(itemHint(st.item), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (st.done) Ash.Green else Ash.Elevated), contentAlignment = Alignment.Center) {
                Text(if (st.done) "✓" else "", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        if (onConfirm != null) Text(tr("روشنش کردم ✓", "شغّلته ✓", "I turned it on ✓"), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).pressable(onConfirm, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
    }
}
