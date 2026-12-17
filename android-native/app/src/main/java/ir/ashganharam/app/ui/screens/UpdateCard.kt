package ir.ashganharam.app.ui.screens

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
                Text("بروزرسانی خودکار", color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                Text("وقتی اینترنت هست، نسخهٔ جدید را دریافت و پس از بررسی امضا نصب می‌کند", color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Switch(enabled, {
                enabled = it; UpdateManager.setEnabled(context, it)
                if (it && Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Gold, checkedThumbColor = Ash.Bg))
        }
        if (enabled) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("فقط با Wi‑Fi (بدون مصرف اینترنت همراه)", color = Ash.Cream, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(wifiOnly, { wifiOnly = it; UpdateManager.setWifiOnly(context, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Ash.Gold, checkedThumbColor = Ash.Bg))
        }
        Spacer(Modifier.height(6.dp))
        if (!UpdateManager.configured) {
            InfoBanner("منبع عمومی به‌روزرسانی هنوز در این نسخه تنظیم نشده است؛ فعلاً نسخهٔ جدید را دستی نصب کنید.")
        }
        when (val s = status) {
            is UpdateManager.Status.Checking -> Text("در حال بررسی...", color = Ash.Muted)
            is UpdateManager.Status.UpToDate -> Text("برنامه به‌روز است (" + timeFa(s.atMs) + ")", color = Ash.Green)
            is UpdateManager.Status.Downloading -> Column {
                Text("در حال دریافت نسخهٔ " + s.versionName, color = Ash.Cream)
                LinearProgressIndicator(progress = { s.fraction }, color = Ash.Gold, trackColor = Ash.Elevated, modifier = Modifier.fillMaxWidth())
            }
            is UpdateManager.Status.ReadyToInstall -> Text("نسخهٔ " + s.versionName + " آماده است. " + s.changelog, color = Ash.GoldLight)
            is UpdateManager.Status.Installing -> Text("در حال نصب نسخهٔ " + s.versionName + "...", color = Ash.Cream)
            is UpdateManager.Status.Failed -> InfoBanner(s.messageFa, Ash.Red)
            UpdateManager.Status.NotConfigured -> {}
            UpdateManager.Status.Idle -> {}
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoldButton("بررسی الان", { UpdateManager.checkNow(context) }, enabled = UpdateManager.configured)
            if (UpdateManager.configured && !UpdateManager.canInstall(context))
                GoldButton("اجازهٔ نصب", { runCatching { installPerm.launch(UpdateManager.installPermissionIntent(context)) } }, color = Ash.Elevated, textColor = Ash.Cream)
        }
    }
}
