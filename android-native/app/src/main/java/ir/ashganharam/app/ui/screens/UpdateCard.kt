package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.R
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.update.UpdateManager

/** Settings card: بروزرسانی خودکار (toggle, Wi-Fi only, check now, status). */
@Composable
fun UpdateCard() {
    val context = LocalContext.current
    val status by UpdateManager.status.collectAsState()
    var enabled by remember { mutableStateOf(UpdateManager.isEnabled(context)) }
    var wifiOnly by remember { mutableStateOf(UpdateManager.wifiOnly(context)) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val installPerm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    AshCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon3D(R.drawable.ic3d_star, 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("بروزرسانی خودکار", "التحديث التلقائي", "Automatic updates"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text(tr("وقتی اینترنت هست، نسخهٔ جدید را دریافت و پس از بررسی امضا نصب می‌کند", "عند وجود إنترنت يُنزِّل الإصدار الجديد ويثبّته بعد التحقق من التوقيع", "When there is internet, downloads the new version and installs it after checking the signature"), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Switch(enabled, {
                enabled = it; UpdateManager.setEnabled(context, it)
                if (it && Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Gold, checkedThumbColor = Ash.Bg))
        }
        if (enabled) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("فقط با Wi‑Fi (بدون مصرف اینترنت همراه)", "عبر الواي فاي فقط (دون استهلاك بيانات الجوال)", "Wi-Fi only (no mobile data)"), color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(wifiOnly, { wifiOnly = it; UpdateManager.setWifiOnly(context, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Gold, checkedThumbColor = Ash.Bg))
        }
        Spacer(Modifier.height(6.dp))
        if (!UpdateManager.configured) {
            InfoBanner(tr("منبع عمومی به‌روزرسانی هنوز در این نسخه تنظیم نشده است؛ فعلاً نسخهٔ جدید را دستی نصب کنید.", "لم يُضبط مصدر عام للتحديثات في هذا الإصدار بعد؛ ثبّت الإصدار الجديد يدويًا حاليًا.", "No public update source is configured in this version yet; install new versions manually for now."))
        }
        when (val s = status) {
            is UpdateManager.Status.Checking -> Text(tr("در حال بررسی...", "جارٍ التحقق...", "Checking..."), color = Ash.Muted)
            is UpdateManager.Status.UpToDate -> Text(tr("برنامه به‌روز است (", "التطبيق محدَّث (", "The app is up to date (") + timeFa(s.atMs) + ")", color = Ash.Green)
            is UpdateManager.Status.Downloading -> Column {
                Text(tr("در حال دریافت نسخهٔ ", "جارٍ تنزيل الإصدار ", "Downloading version ") + s.versionName + " — " + (s.fraction * 100).toInt() + "%", color = Ash.Cream)
                LinearProgressIndicator(progress = { s.fraction }, color = Ash.Gold, trackColor = Ash.Elevated, modifier = Modifier.fillMaxWidth())
            }
            is UpdateManager.Status.ReadyToInstall -> Text(tr("نسخهٔ ", "الإصدار ", "Version ") + s.versionName + tr(" آماده است. ", " جاهز. ", " is ready. ") + s.changelog, color = Ash.GoldLight)
            is UpdateManager.Status.Installing -> Text(tr("در حال نصب نسخهٔ ", "جارٍ تثبيت الإصدار ", "Installing version ") + s.versionName + "...", color = Ash.Cream)
            is UpdateManager.Status.Failed -> InfoBanner(s.messageFa, Ash.Red)
            is UpdateManager.Status.SourceNotPublic -> InfoBanner(tr("منبع به‌روزرسانی تنظیم شده ولی هنوز در دسترس عموم نیست (مخزن پروژه هنوز عمومی نشده). به محض عمومی شدن، به‌روزرسانی خودکار کار می‌کند؛ لازم نیست کاری بکنید.", "مصدر التحديث مضبوط لكنه غير متاح للعموم بعد (مستودع المشروع لم يصبح عامًا). سيعمل التحديث التلقائي فور ذلك دون أي إجراء منك.", "The update source is set but not public yet (the project repository is still private). Automatic updates start working as soon as it is public; nothing to do on your side."))
            is UpdateManager.Status.WaitingForWifi -> Column {
                Text(tr("نسخهٔ ", "الإصدار ", "Version ") + s.versionName + tr(" آماده است (", " متاح (", " is available (") + UpdateManager.mb(s.sizeBytes) +
                    tr("). با وصل شدن به Wi‑Fi خودکار دریافت می‌شود.", "). سيُنزَّل تلقائيًا عند الاتصال بالواي فاي.", "). It downloads automatically on Wi-Fi."), color = Ash.GoldLight)
                Spacer(Modifier.height(6.dp))
                GoldButton(tr("دریافت الان با اینترنت همراه", "تنزيل الآن عبر بيانات الجوال", "Download now on mobile data"), { UpdateManager.checkNow(context, allowMetered = true) }, color = Ash.Elevated, textColor = Ash.Cream)
            }
            UpdateManager.Status.NotConfigured -> {}
            UpdateManager.Status.Idle -> {}
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoldButton(tr("بررسی الان", "تحقّق الآن", "Check now"), { UpdateManager.checkNow(context) }, enabled = UpdateManager.configured)
            if (UpdateManager.configured && !UpdateManager.canInstall(context))
                GoldButton(tr("اجازهٔ نصب", "إذن التثبيت", "Install permission"), { runCatching { installPerm.launch(UpdateManager.installPermissionIntent(context)) } }, color = Ash.Elevated, textColor = Ash.Cream)
        }
    }
}
