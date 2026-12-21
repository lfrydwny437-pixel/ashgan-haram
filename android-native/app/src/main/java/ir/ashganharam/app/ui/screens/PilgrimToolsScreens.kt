package ir.ashganharam.app.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.currency.Currency
import ir.ashganharam.app.core.currency.Notes
import ir.ashganharam.app.core.i18n.AppLang
import ir.ashganharam.app.core.i18n.I18n
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.phrases.Phrases
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun catLabel(c: Phrases.Category) = when (c) {
    Phrases.Category.GREETINGS -> tr("احوال‌پرسی", "التحية", "Greetings")
    Phrases.Category.DIRECTIONS -> tr("مسیر", "الطريق", "Directions")
    Phrases.Category.MEDICAL -> tr("پزشکی", "طبي", "Medical")
    Phrases.Category.FOOD -> tr("غذا و آب", "الطعام والماء", "Food & water")
    Phrases.Category.MAWKIB -> tr("موکب و اسکان", "الموكب والمبيت", "Mawkib & lodging")
    Phrases.Category.EMERGENCY -> tr("اضطراری", "طوارئ", "Emergency")
    Phrases.Category.MONEY -> tr("خرید و پول", "الشراء والمال", "Money")
}

private fun catIcon(c: Phrases.Category) = when (c) {
    Phrases.Category.GREETINGS -> R.drawable.ic3d_waving_hand
    Phrases.Category.DIRECTIONS -> R.drawable.ic3d_compass
    Phrases.Category.MEDICAL -> R.drawable.ic3d_stethoscope
    Phrases.Category.FOOD -> R.drawable.ic3d_bread
    Phrases.Category.MAWKIB -> R.drawable.ic3d_tent
    Phrases.Category.EMERGENCY -> R.drawable.ic3d_police_car_light
    Phrases.Category.MONEY -> R.drawable.ic3d_banknote
}

@Composable
private fun ToolChip(label: String, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    if (icon != null) IconText(icon, label, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge, iconSize = 18.dp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Elevated)
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp))
    else Text(label, color = if (selected) Ash.Bg else Ash.Cream, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) Ash.Gold else Ash.Elevated)
            .border(1.dp, if (selected) Ash.Gold else Ash.Border, RoundedCornerShape(50)).pressable(onClick, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp))
}

/** Arabic for pilgrims: tap a phrase to show it large to the person you are talking to. */
@Composable
fun PhrasesScreen(onBack: () -> Unit, onPictureBoard: (() -> Unit)? = null) {
    var cat by remember { mutableStateOf(Phrases.Category.DIRECTIONS) }
    var query by remember { mutableStateOf("") }
    var big by remember { mutableStateOf<Phrases.Phrase?>(null) }
    val list = remember(cat, query) { if (query.isBlank()) Phrases.of(cat) else Phrases.search(query) }
    ArabicTtsLifecycle()
    Box(Modifier.fillMaxSize()) {
        ScreenScaffold(tr("عبارات عربی برای زائر", "عبارات عربية للزائر", "Arabic phrases for pilgrims"), onBack, actions = {
            if (onPictureBoard != null) Icon3D(R.drawable.ic3d_ear_with_hearing_aid, 40.dp, Modifier.clip(RoundedCornerShape(12.dp)).pressable(onPictureBoard, RoundedCornerShape(12.dp)).padding(6.dp))
        }) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AshField(query, { query = it.take(40) }, tr("جست‌وجو (فارسی، عربی یا تلفظ)", "بحث (فارسي، عربي أو النطق)", "Search (Persian, Arabic or pronunciation)"), singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Phrases.Category.entries.forEach { c -> ToolChip(catLabel(c), query.isBlank() && cat == c, catIcon(c)) { cat = c; query = "" } }
                }
            }
            AnimatedContent(cat to query.isBlank(), transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) }, label = "phrases", modifier = Modifier.weight(1f)) { _ ->
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (list.isEmpty()) item { EmptyState(R.drawable.ic3d_speaking_head, tr("عبارتی پیدا نشد", "لم يُعثر على عبارة", "No phrase found"), "") }
                    itemsIndexed(list, key = { _, p -> p.ar }) { i, p ->
                        Column(Modifier.enterStagger(i).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(20.dp))
                            .pressable({ big = p }, RoundedCornerShape(20.dp)).padding(14.dp)) {
                            Text(if (I18n.lang == AppLang.EN) p.en else p.fa, color = Ash.Muted, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArabicText(p.ar, Modifier.weight(1f), color = Ash.GoldLight, size = 22.sp)
                                SpeakButton(p.ar)
                            }
                            Text(if (I18n.lang == AppLang.EN) p.latin else p.faPron, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                            if (I18n.lang != AppLang.EN) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(p.latin, color = Ash.Muted.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                            }
                            if (p.note.isNotBlank() && I18n.lang == AppLang.FA) IconText(R.drawable.ic3d_light_bulb, p.note, color = Ash.Gold, style = MaterialTheme.typography.labelSmall, iconSize = 16.dp)
                        }
                    }
                    item { Text(tr("عربی ساده و قابل‌فهم در عراق؛ برخی واژه‌ها لهجهٔ عراقی‌اند. روی هر عبارت بزنید تا بزرگ نمایش داده شود و به طرف مقابل نشان دهید.",
                        "عربية بسيطة مفهومة في العراق؛ بعض الكلمات باللهجة العراقية. اضغط أي عبارة لعرضها كبيرة.",
                        "Simple Arabic understood in Iraq; some words are Iraqi dialect. Tap a phrase to show it large to the other person."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
        AnimatedVisibility(big != null, enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.92f), exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f)) {
            val p = big ?: return@AnimatedVisibility
            Column(Modifier.fillMaxSize().background(Ash.Bg.copy(alpha = 0.97f)).pressable({ big = null }, RoundedCornerShape(0.dp)).statusBarsPadding().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                ArabicText(p.ar, color = Ash.GoldLight, size = 44.sp, center = true)
                Spacer(Modifier.height(14.dp))
                SpeakButton(p.ar)
                Spacer(Modifier.height(14.dp))
                Text(if (I18n.lang == AppLang.EN) p.latin else p.faPron, color = Ash.Cream, fontSize = 22.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(if (I18n.lang == AppLang.EN) p.en else p.fa, color = Ash.Muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(30.dp))
                Text(tr("برای بستن بزنید", "اضغط للإغلاق", "Tap to close"), color = Ash.Muted, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ------------------------------------------------------------------ dinar guide and converter

private const val RATES = "ashgan_rates"
private fun loadRates(c: Context): Currency.Rates {
    val p = c.getSharedPreferences(RATES, Context.MODE_PRIVATE)
    return Currency.Rates(p.getFloat("usd", -1f).takeIf { it > 0 }?.toDouble(), p.getFloat("toman", -1f).takeIf { it > 0 }?.toDouble(),
        p.getLong("usd_t", 0), p.getLong("toman_t", 0), p.getString("usd_src", "").orEmpty())
}
private fun saveRates(c: Context, r: Currency.Rates) {
    c.getSharedPreferences(RATES, Context.MODE_PRIVATE).edit()
        .putFloat("usd", (r.iqdPerUsd ?: -1.0).toFloat()).putFloat("toman", (r.iqdPer1000Toman ?: -1.0).toFloat())
        .putLong("usd_t", r.usdUpdatedMs).putLong("toman_t", r.tomanUpdatedMs).putString("usd_src", r.usdSource).apply()
}

private fun unitLabel(u: Currency.Money) = when (u) {
    Currency.Money.IQD -> tr("دینار عراق", "دينار عراقي", "Iraqi dinar")
    Currency.Money.USD -> tr("دلار", "دولار", "US dollar")
    Currency.Money.TOMAN -> tr("تومان", "تومان", "Toman")
}

@Composable
fun CurrencyScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rates by remember { mutableStateOf(loadRates(context)) }
    var amountText by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(Currency.Money.TOMAN) }
    var usdText by remember { mutableStateOf(rates.iqdPerUsd?.let { Currency.format(it, Currency.Money.IQD) }.orEmpty()) }
    var tomanText by remember { mutableStateOf(rates.iqdPer1000Toman?.let { Currency.format(it, Currency.Money.USD) }.orEmpty()) }
    var online by remember { mutableStateOf<String?>(null) }
    var fetching by remember { mutableStateOf(false) }
    val amount = Currency.parseNumber(amountText)

    fun commitRates() {
        val u = Currency.parseNumber(usdText)?.takeIf { it in 100.0..100_000.0 }
        val t = Currency.parseNumber(tomanText)?.takeIf { it > 0 && it < 100_000.0 }
        val now = System.currentTimeMillis()
        rates = rates.copy(iqdPerUsd = u, iqdPer1000Toman = t,
            usdUpdatedMs = if (u != rates.iqdPerUsd) now else rates.usdUpdatedMs, usdSource = if (u != rates.iqdPerUsd) "user" else rates.usdSource,
            tomanUpdatedMs = if (t != rates.iqdPer1000Toman) now else rates.tomanUpdatedMs)
        saveRates(context, rates)
    }

    ScreenScaffold(tr("دینار عراق و تبدیل", "الدينار العراقي والتحويل", "Iraqi dinar & converter"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AshCard(Modifier.fillMaxWidth().enterStagger(0).animateContentSize()) {
                Text(tr("تبدیل (آفلاین)", "التحويل (دون إنترنت)", "Converter (offline)"), color = Ash.GoldLight, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                AshField(amountText, { amountText = it.take(16) }, tr("مبلغ", "المبلغ", "Amount"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Currency.Money.entries.forEach { u -> ToolChip(unitLabel(u), from == u) { from = u } } }
                Spacer(Modifier.height(10.dp))
                Currency.Money.entries.filter { it != from }.forEach { to ->
                    val v = amount?.let { Currency.convert(it, from, to, rates) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(unitLabel(to), color = Ash.Muted, modifier = Modifier.weight(1f))
                        AnimatedContent(v, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "conv") { x ->
                            Text(if (x == null) (if (amount == null) "—" else tr("نرخ را وارد کنید", "أدخل السعر", "enter the rate")) else Geo.faDigits(Currency.format(x, to)),
                                color = if (x == null) Ash.Muted else Ash.Cream, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                val iqd = amount?.let { Currency.convert(it, from, Currency.Money.IQD, rates) }
                if (iqd != null && iqd >= 250) {
                    val parts = Currency.notesFor((iqd / 250).toLong() * 250)
                    Spacer(Modifier.height(6.dp))
                    Text(tr("با اسکناس: ", "بالأوراق: ", "In notes: ") + parts.joinToString(" + ") { (n, k) -> Geo.faDigits("$k×${Currency.format(n.toDouble(), Currency.Money.IQD)}") },
                        color = Ash.Gold, style = MaterialTheme.typography.labelMedium)
                }
            }
            AshCard(Modifier.fillMaxWidth().enterStagger(1)) {
                Text(tr("نرخ‌ها (خودتان وارد کنید)", "الأسعار (أدخلها بنفسك)", "Rates (enter them yourself)"), color = Ash.GoldLight, style = MaterialTheme.typography.titleMedium)
                Text(tr("نرخ صرافی‌ها فرق دارد و هر روز عوض می‌شود؛ نرخی را که صراف به شما می‌گوید وارد کنید.", "تختلف أسعار الصرافين وتتغير يوميًا؛ أدخل السعر الذي يعطيك إياه الصراف.", "Exchangers' rates differ and change daily; enter the rate your exchanger gives you."),
                    color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                AshField(usdText, { usdText = it.take(10); commitRates() }, tr("۱ دلار = چند دینار؟ (مثلاً ۱۴۲۰)", "١ دولار = كم دينار؟ (مثلًا ١٤٢٠)", "1 USD = how many dinars? (e.g. 1420)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (rates.usdUpdatedMs > 0) Text(tr("به‌روز: ", "حُدّث: ", "Updated: ") + agoLabel(rates.usdUpdatedMs) + (if (rates.usdSource == "online") tr(" (نرخ مرجع اینترنتی)", " (سعر مرجعي من الإنترنت)", " (online reference rate)") else ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                AshField(tomanText, { tomanText = it.take(10); commitRates() }, tr("۱۰۰۰ تومان = چند دینار؟", "١٠٠٠ تومان = كم دينار؟", "1,000 Toman = how many dinars?"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Spacer(Modifier.height(8.dp))
                GoldButton(if (fetching) tr("در حال دریافت...", "جارٍ الجلب...", "Fetching...") else tr("دریافت نرخ مرجع دلار (اگر اینترنت دارید)", "جلب سعر الدولار المرجعي (إن توفر إنترنت)", "Get a reference USD rate (if online)"), {
                    if (fetching) return@GoldButton
                    fetching = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching {
                                val conn = java.net.URL("https://open.er-api.com/v6/latest/USD").openConnection() as java.net.HttpURLConnection
                                conn.connectTimeout = 8000; conn.readTimeout = 8000
                                conn.inputStream.use { String(it.readBytes()) }.let { Currency.parseUsdIqd(it) }
                            }.getOrNull()
                        }
                        fetching = false
                        if (r == null) online = tr("اینترنت در دسترس نیست یا پاسخ نامعتبر بود. نرخ را دستی وارد کنید.", "الإنترنت غير متاح أو الرد غير صالح. أدخل السعر يدويًا.", "No internet or an invalid answer. Enter the rate by hand.")
                        else {
                            usdText = Currency.format(r, Currency.Money.IQD)
                            rates = rates.copy(iqdPerUsd = r, usdUpdatedMs = System.currentTimeMillis(), usdSource = "online"); saveRates(context, rates)
                            online = tr("نرخ مرجع (open.er-api.com): ", "السعر المرجعي (open.er-api.com): ", "Reference rate (open.er-api.com): ") + Geo.faDigits(Currency.format(r, Currency.Money.IQD)) +
                                tr(" دینار. نرخ بازار و صرافی ممکن است متفاوت باشد.", " دينار. قد يختلف سعر السوق والصراف.", " IQD. Street and exchanger rates may differ.")
                        }
                    }
                }, Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.GoldLight)
                online?.let { Spacer(Modifier.height(6.dp)); InfoBanner(it) }
                Text(tr("نرخ تومان همیشه دستی است (منبع آزاد و معتبری برای نرخ بازار نیست).", "سعر التومان يدوي دائمًا (لا يوجد مصدر مجاني موثوق لسعر السوق).", "The Toman rate is always manual (there is no reliable free market-rate source)."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
            }
            Text(tr("اسکناس‌های عراق", "الأوراق النقدية العراقية", "Iraqi banknotes"), color = Ash.Cream, style = MaterialTheme.typography.titleMedium)
            Notes.notes.forEachIndexed { i, n ->
                Row(Modifier.enterStagger(i + 2).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ash.Surface).border(1.dp, Ash.Border, RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 64.dp, height = 34.dp).clip(RoundedCornerShape(6.dp)).background(Color(n.argb)).border(1.dp, Ash.Gold.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center) { Text(Geo.faDigits(Currency.format(n.value.toDouble(), Currency.Money.IQD)), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Geo.faDigits(Currency.format(n.value.toDouble(), Currency.Money.IQD)) + tr(" دینار • ", " دينار • ", " dinars • ") + tr(n.colorFa, n.colorAr, n.colorEn), color = Ash.Cream, style = MaterialTheme.typography.titleSmall)
                        Text(tr(n.frontFa, n.frontAr, n.frontEn), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            AshCard(Modifier.fillMaxWidth()) {
                Text(tr("نکته‌ها", "ملاحظات", "Tips"), color = Ash.GoldLight, style = MaterialTheme.typography.titleMedium)
                listOf(
                    tr("سکه‌های ۲۵، ۵۰ و ۱۰۰ دیناری وجود دارند ولی کم دیده می‌شوند؛ قیمت‌های خُرد معمولاً به ۲۵۰ گرد می‌شوند.", "توجد عملات ٢٥ و٥٠ و١٠٠ دينار لكنها نادرة؛ وتُقرَّب الأسعار الصغيرة عادةً إلى ٢٥٠.", "25, 50 and 100 dinar coins exist but are rarely seen; small prices are usually rounded to 250."),
                    tr("قیمت‌ها اغلب «به هزار» گفته می‌شوند: «خمسة» یعنی ۵۰۰۰ دینار، «عشرة» یعنی ۱۰٬۰۰۰.", "تُذكر الأسعار غالبًا «بالآلاف»: «خمسة» تعني ٥٠٠٠ دينار و«عشرة» ١٠٬٠٠٠.", "Prices are often said «in thousands»: «khamsa» means 5,000 dinars, «ʿashra» 10,000."),
                    tr("اسکناس‌های ۵۰ و ۲۵ هزاری را جدا نگه دارید؛ رنگ قرمز = ۲۵٬۰۰۰، قهوه‌ای روشن = ۵۰٬۰۰۰.", "افصل ورقتي ٢٥ و٥٠ ألفًا؛ الأحمر = ٢٥٬٠٠٠ والبني الفاتح = ٥٠٬٠٠٠.", "Keep 25k and 50k notes apart; red = 25,000, light brown = 50,000."),
                    tr("ساعت عراق نیم ساعت از ایران عقب‌تر است (عراق UTC+3، ایران UTC+3:30).", "توقيت العراق متأخر نصف ساعة عن إيران (العراق UTC+3، إيران UTC+3:30).", "Iraq's clock is 30 minutes behind Iran (Iraq UTC+3, Iran UTC+3:30)."),
                    tr("واحدها مثل ایران متریک است: کیلومتر، کیلوگرم، لیتر، درجهٔ سانتی‌گراد. برق ۲۳۰ ولت با پریزهای مختلف؛ مبدل همراه داشته باشید.", "الوحدات مترية: كيلومتر وكيلوغرام ولتر ودرجة مئوية. الكهرباء ٢٣٠ فولت بمقابس مختلفة؛ احمل محوّلًا.", "Units are metric: km, kg, litres, °C. Power is 230 V with mixed sockets; bring an adapter."),
                    tr("در مسیر پیاده‌روی، عمودها حدود ۵۰ متر فاصله دارند (۲۰ عمود ≈ ۱ کیلومتر).", "في طريق المشي تتباعد الأعمدة نحو ٥٠ مترًا (٢٠ عمودًا ≈ ١ كم).", "On the walking route, poles are about 50 m apart (20 poles ≈ 1 km)."),
                ).forEach { Text("• $it", color = Ash.Cream, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                Text(tr("منبع اسکناس‌ها: بانک مرکزی عراق (سری ۲۰۰۳ به بعد)", "المصدر: البنك المركزي العراقي (سلسلة ٢٠٠٣ وما بعدها)", "Source: Central Bank of Iraq (2003-present series)"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}
