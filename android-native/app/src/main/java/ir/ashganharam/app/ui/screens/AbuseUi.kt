package ir.ashganharam.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.core.abuse.Abuse
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.mesh.ReportEntity
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.launch

fun ReportEntity.toReport() = Abuse.Report(reporterKey, Abuse.TargetType.of(targetType) ?: Abuse.TargetType.MESSAGE, targetId, Abuse.Reason.of(reason), atMs)

/** Verdict for one item from the collected mesh reports and this phone's block list. */
@Composable
fun rememberVerdict(app: AshganApplication, type: Abuse.TargetType, targetId: String, authorKey: String?): Abuse.Verdict {
    val reports by app.mesh.reports.collectAsState(initial = emptyList())
    val blocked by app.settings.blocked.collectAsState()
    return remember(reports, blocked, targetId) { Abuse.verdict(type, targetId, authorKey, reports.map { it.toReport() }, blocked) }
}

fun reasonLabel(r: Abuse.Reason) = when (r) {
    Abuse.Reason.FAKE -> tr("جعلی / نادرست", "مزيّف / غير صحيح", "Fake / wrong")
    Abuse.Reason.SPAM -> tr("تبلیغ یا هرزنامه", "إعلان أو رسائل مزعجة", "Spam")
    Abuse.Reason.OFFENSIVE -> tr("توهین‌آمیز", "مسيء", "Offensive")
    Abuse.Reason.DANGEROUS -> tr("خطرناک", "خطير", "Dangerous")
    Abuse.Reason.OTHER -> tr("دیگر", "غير ذلك", "Other")
}

/** Report (public, signed, counted once per phone) and block (local only) for an item someone else published. */
@Composable
fun ReportBlockBar(app: AshganApplication, type: Abuse.TargetType, targetId: String, authorKey: String, authorName: String) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    val v = rememberVerdict(app, type, targetId, authorKey)
    val mine = authorKey == MeshIdentity.senderKeyId
    if (mine) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (v.visibility == Abuse.Visibility.HIDDEN_WARNING || v.visibility == Abuse.Visibility.REPORTED)
            InfoBanner(tr("گزارش‌شده توسط ", "أبلغ عنه ", "Reported by ") + ir.ashganharam.app.core.Geo.faDigits("${v.distinctReporters}") +
                tr(" گوشی", " هاتف", " phones") + (v.topReason?.let { " • " + reasonLabel(it) } ?: ""), if (v.visibility == Abuse.Visibility.HIDDEN_WARNING) Ash.Red else Ash.Gold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoldButton(tr("گزارش", "إبلاغ", "Report"), { open = !open }, color = Ash.Elevated, textColor = Ash.GoldLight)
            GoldButton(if (v.visibility == Abuse.Visibility.BLOCKED) tr("رفع مسدودی", "إلغاء الحظر", "Unblock") else tr("مسدود کردن", "حظر", "Block"), {
                if (v.visibility == Abuse.Visibility.BLOCKED) app.settings.unblock(authorKey) else app.settings.block(authorKey, authorName)
            }, color = Ash.Elevated, textColor = Ash.Cream)
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("دلیل گزارش (با ۳ گزارش از گوشی‌های مختلف، پشت هشدار پنهان می‌شود؛ حذف نمی‌شود):",
                    "سبب البلاغ (بعد ٣ بلاغات من هواتف مختلفة يُخفى خلف تحذير؛ ولا يُحذف):",
                    "Reason (after 3 reports from different phones it is hidden behind a warning; never deleted):"), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
                Abuse.Reason.entries.forEach { r ->
                    Text(reasonLabel(r), color = Ash.Cream, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ash.Elevated)
                        .border(1.dp, Ash.Border, RoundedCornerShape(14.dp))
                        .pressable({ open = false; scope.launch { app.mesh.report(type, targetId, r); done = tr("گزارش شما امضا و در شبکه پخش شد.", "وُقّع بلاغك ونُشر في الشبكة.", "Your report was signed and shared on the network.") } }, RoundedCornerShape(14.dp))
                        .padding(12.dp))
                }
            }
        }
        done?.let { InfoBanner(it, Ash.Green) }
    }
}
