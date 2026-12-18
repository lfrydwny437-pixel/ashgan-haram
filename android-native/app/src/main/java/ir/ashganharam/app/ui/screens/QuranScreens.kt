package ir.ashganharam.app.ui.screens

import ir.ashganharam.app.core.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.Route
import ir.ashganharam.app.ui.components.AshCard
import ir.ashganharam.app.ui.components.EmptyState
import ir.ashganharam.app.ui.components.InfoBanner
import ir.ashganharam.app.ui.components.Pill
import ir.ashganharam.app.ui.components.ScreenScaffold
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash

val TANZIL_NOTICE: String get() = tr("متن قرآن: Tanzil Quran Text (Uthmani, Version 1.1) — © 2007–2024 Tanzil Project — CC BY 3.0 — tanzil.net. متن بدون تغییر نمایش داده می‌شود.", "نص القرآن: Tanzil Quran Text (Uthmani, Version 1.1) — © 2007–2024 Tanzil Project — CC BY 3.0 — tanzil.net. يُعرَض النص دون تغيير.", "Quran text: Tanzil Quran Text (Uthmani, Version 1.1) — © 2007–2024 Tanzil Project — CC BY 3.0 — tanzil.net. Shown unchanged.")

@Composable
fun QuranScreen(app: AshganApplication, nav: Navigator) {
    var query by remember { mutableStateOf("") }
    val list = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) app.content.surahs
        else app.content.surahs.filter { it.name.contains(q) || it.transliteration.contains(q, ignoreCase = true) || it.number.toString() == q || Geo.faDigits(it.number.toString()) == q }
    }
    ScreenScaffold(tr("قرآن کریم", "القرآن الكريم", "The Holy Quran"), null) {
        if (app.content.surahs.isEmpty()) {
            EmptyState(R.drawable.ic3d_open_book, tr("متن قرآن بارگذاری نشد", "لم يُحمَّل نص القرآن", "The Quran text did not load"), tr("فایل‌های قرآن در بستهٔ برنامه پیدا نشد.", "لم يُعثر على ملفات القرآن في حزمة التطبيق.", "The Quran files were not found in the app package."))
            return@ScreenScaffold
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                InfoBanner(
                    if (app.content.quranIntegrityOk) tr("بررسی سلامت متن: ", "فحص سلامة النص: ", "Text integrity check: ") + Geo.faDigits("${app.content.quranVerseCount}") + tr(" آیه، مطابق ساختار Tanzil ✓", " آية، مطابقة لبنية Tanzil ✓", " verses, matching the Tanzil structure ✓")
                    else tr("هشدار: تعداد آیات با ساختار مرجع مطابقت ندارد.", "تحذير: عدد الآيات لا يطابق البنية المرجعية.", "Warning: the verse count does not match the reference structure."),
                    color = if (app.content.quranIntegrityOk) Ash.Green else Ash.Red,
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(14.dp)) {
                    if (query.isEmpty()) Text(tr("جست‌وجوی سوره (نام یا شماره)", "ابحث عن سورة (الاسم أو الرقم)", "Search a surah (name or number)"), color = Ash.Muted, style = MaterialTheme.typography.bodyMedium)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ash.Cream), cursorBrush = SolidColor(Ash.Gold), modifier = Modifier.fillMaxWidth())
                }
            }
            items(list, key = { it.number }) { s ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp))
                        .pressable({ nav.go(Route.SurahR(s.number)) }, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Ash.Elevated).border(1.dp, Ash.Gold.copy(alpha = 0.6f), CircleShape), contentAlignment = Alignment.Center) {
                        Text(Geo.faDigits("${s.number}"), color = Ash.GoldLight, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tr("سورهٔ ", "سورة ", "Surah ") + s.name, color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
                        Text(Geo.faDigits("${s.ayahCount}") + tr(" آیه • ", " آية • ", " verses • ") + (if (s.place == "meccan") tr("مکی", "مكية", "Meccan") else tr("مدنی", "مدنية", "Medinan")), color = Ash.Muted, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            item { Text(TANZIL_NOTICE, color = Ash.Muted, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun SurahScreen(app: AshganApplication, number: Int, onBack: () -> Unit) {
    val surah = app.content.surahs.firstOrNull { it.number == number }
    val verses = remember(number) { app.content.verses(number) }
    ScreenScaffold(tr("سورهٔ ", "سورة ", "Surah ") + (surah?.name ?: ""), onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(tr("ترجمهٔ فارسی هنوز در بستهٔ آفلاین نیست؛ فقط ترجمهٔ دارای مجوز و بدون تغییر اضافه خواهد شد.", "لا توجد ترجمة في الحزمة دون إنترنت بعد؛ ستُضاف فقط ترجمة مرخّصة دون تغيير.", "No translation is in the offline package yet; only a licensed, unmodified translation will be added."), color = Ash.Muted, style = MaterialTheme.typography.bodySmall)
            }
            items(verses, key = { it.aya }) { v ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).padding(16.dp)) {
                    Text(
                        v.text,
                        style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 24.sp, lineHeight = 46.sp, color = Ash.Cream, textAlign = TextAlign.Right, textDirection = TextDirection.Rtl),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Pill(tr("آیهٔ ", "الآية ", "Verse ") + Geo.faDigits("${v.aya}"))
                }
            }
            item { Text(TANZIL_NOTICE, color = Ash.Muted, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun ZiyaratTextsScreen(app: AshganApplication, onBack: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val adhkar = remember { app.content.loadAdhkar() }
    val asma = remember { app.content.loadAsma() }
    ScreenScaffold(tr("زیارت‌نامه و اذکار", "الزيارة والأذكار", "Ziyarat and dhikr"), onBack) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(tr("زیارت‌نامه", "الزيارة", "Ziyarat"), tr("اذکار", "الأذكار", "Dhikr"), tr("اسماء الحسنی", "الأسماء الحسنى", "The Beautiful Names")).forEachIndexed { i, t ->
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (tab == i) Ash.Gold else Ash.Surface).border(1.dp, if (tab == i) Ash.Gold else Ash.Border, RoundedCornerShape(50))
                        .pressable({ tab = i }, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp)
                ) { Text(t, color = if (tab == i) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge) }
            }
        }
        Spacer(Modifier.height(8.dp))
        when (tab) {
            0 -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EmptyState(R.drawable.ic3d_prayer_beads, tr("متن زیارت‌نامه هنوز افزوده نشده", "لم يُضَف نص الزيارة بعد", "Ziyarat text not added yet"), tr("زیارت عاشورا، زیارت اربعین و سایر زیارات فقط از یک نسخهٔ مرجع با مجوز انتشار روشن و پس از بازبینی متخصص دینی افزوده می‌شوند. برنامه هیچ متن دینی را خودش تولید یا بازنویسی نمی‌کند.", "تُضاف زيارة عاشوراء وزيارة الأربعين وسائر الزيارات فقط من نسخة مرجعية ذات ترخيص نشر واضح وبعد مراجعة مختص ديني. لا يولّد التطبيق أي نص ديني ولا يعيد صياغته.", "Ziyarat Ashura, Ziyarat Arbaeen and the others will be added only from a reference edition with a clear publishing licence, after review by a religious scholar. The app never generates or rewrites religious text."))
                InfoBanner(tr("تا آن زمان، اذکار و اسماء الحسنی از منابع دارای مجوز در زبانه‌های کناری در دسترس است.", "حتى ذلك الحين، الأذكار والأسماء الحسنى من مصادر مرخّصة متاحة في التبويبات المجاورة.", "Until then, dhikr and the Beautiful Names from licensed sources are in the tabs next to this one."))
            }
            1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { InfoBanner(tr("منبع: Ḥiṣn al-Muslim از طریق Seen-Arabic و fitrahive (MIT). ترجمه انگلیسی است و ترجمهٔ فارسی نیست. پیش از انتشار عمومی نیاز به بازبینی متخصص دارد.", "المصدر: حصن المسلم عبر Seen-Arabic و fitrahive (MIT). الترجمة إنجليزية. يحتاج إلى مراجعة مختص قبل النشر العام.", "Source: Hisn al-Muslim via Seen-Arabic and fitrahive (MIT). The translation is English. Needs scholarly review before public release.")) }
                itemsIndexed(adhkar, key = { _, d -> d.id }) { _, d ->
                    AshCard(Modifier.fillMaxWidth()) {
                        Text(d.arabic, style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 21.sp, lineHeight = 40.sp, color = Ash.Cream, textDirection = TextDirection.Rtl))
                        Spacer(Modifier.height(6.dp))
                        Text(d.translationEn, style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr), color = Ash.Muted)
                        Spacer(Modifier.height(6.dp))
                        Pill(Geo.faDigits("${d.repeat}") + tr(" مرتبه", " مرة", " times"))
                    }
                }
            }
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { InfoBanner(tr("منبع: my-prayers/muslim-data (Apache-2.0). معنا به انگلیسی است.", "المصدر: my-prayers/muslim-data (Apache-2.0). المعنى بالإنجليزية.", "Source: my-prayers/muslim-data (Apache-2.0). Meanings are in English.")) }
                items(asma, key = { it.number }) { n ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(16.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Geo.faDigits("${n.number}"), color = Ash.GoldLight, modifier = Modifier.width(36.dp))
                        Text(n.arabic, style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 22.sp, color = Ash.Cream), modifier = Modifier.weight(1f))
                        Text(n.meaningEn, style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr), color = Ash.Muted, modifier = Modifier.width(130.dp))
                    }
                }
            }
        }
    }
}
