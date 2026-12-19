package ir.ashganharam.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import ir.ashganharam.app.AshganApplication
import ir.ashganharam.app.R
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.Keys
import ir.ashganharam.app.core.backup.Backup
import ir.ashganharam.app.core.backup.BackupCrypto
import ir.ashganharam.app.core.calendar.Hijri
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.service.PrayerAlarm
import ir.ashganharam.app.ui.Navigator
import ir.ashganharam.app.ui.components.*
import ir.ashganharam.app.ui.theme.Ash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private fun g(v: Any) = Geo.faDigits(v.toString())

fun hijriText(h: Hijri.Date) = g(h.day) + " " + tr(Hijri.MONTHS_FA[h.month - 1], Hijri.MONTHS_AR[h.month - 1], Hijri.MONTHS_EN[h.month - 1]) + " " + g(h.year)

/** Feature 36: Iran / Iraq dual clock (one line, updates every 30 s). */
@Composable
fun DualClock(modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(Ash.Surface).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon3D(R.drawable.ic3d_alarm_clock, 22.dp); Spacer(Modifier.width(8.dp))
        Text(ir.ashganharam.app.widget.SosWidget.dualClock(now), color = Ash.Cream, style = MaterialTheme.typography.labelLarge)
    }
}

/** Features 34, 35, 36, 40: lunar calendar + Arbaeen countdown, prayer notifications, dual clock, silent at the shrine. */
@Composable
fun CalendarScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ashgan_prayer", Context.MODE_PRIVATE) }
    var offset by remember { mutableIntStateOf(prefs.getInt("hijri_offset", 0)) }
    var notify by remember { mutableStateOf(PrayerAlarm.enabled(context)) }
    val silent by app.settings.flag(Keys.SHRINE_SILENT, false).collectAsState()
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val tz = java.util.TimeZone.getDefault()
    val now = System.currentTimeMillis()
    val h = Hijri.of(now, tz, offset)
    val days = Hijri.daysToArbaeen(now, tz, offset)
    val next = remember(notify) { PrayerAlarm.next(context) }
    ScreenScaffold(tr("تقویم قمری و اربعین", "التقويم الهجري والأربعين", "Lunar calendar & Arbaeen"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AshCard(borderColor = Ash.Gold.copy(alpha = 0.6f)) {
                Text(tr("امروز", "اليوم", "Today"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Text(hijriText(h), color = Ash.GoldLight, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(tr("تقویم جدولی؛ شروع ماه با رؤیت هلال ممکن است ۱ یا ۲ روز فرق کند.", "تقويم حسابي؛ قد يختلف بدء الشهر يومًا أو يومين حسب الرؤية.", "Arithmetic calendar; the sighted month start may differ by 1–2 days."), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Text(tr("تصحیح: ", "تصحيح: ", "Adjust: "), color = Ash.Cream)
                    (-2..2).forEach { o -> Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (offset == o) Ash.Gold else Ash.Surface).pressable({ offset = o; prefs.edit().putInt("hijri_offset", o).apply() }, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(g(if (o > 0) "+$o" else "$o"), color = if (offset == o) Color(0xFF1A1206) else Ash.Cream) } }
                }
            }
            AshCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon3D(R.drawable.ic3d_mosque, 48.dp); Spacer(Modifier.width(12.dp))
                    Column {
                        Text(tr("اربعین حسینی", "الأربعين الحسيني", "Arbaeen"), color = Ash.GoldLight, fontWeight = FontWeight.Bold)
                        Text(if (days == 0) tr("امروز اربعین است", "اليوم الأربعين", "Today is Arbaeen") else g(days) + tr(" روز مانده", " يومًا متبقيًا", " days to go"), color = Ash.Cream, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(tr("۲۰ صفر", "٢٠ صفر", "20 Safar"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            DualClock(Modifier.align(Alignment.CenterHorizontally))
            SettingsGroup(tr("اعلان‌ها", "التنبيهات", "Notifications"), 0) {
                SettingsSwitch(tr("اعلان اذان (صبح، ظهر، مغرب)", "تنبيه الأذان (الفجر، الظهر، المغرب)", "Prayer alerts (Fajr, Dhuhr, Maghrib)"),
                    (next?.let { tr("بعدی: ", "التالي: ", "Next: ") + it.first + " " + g(java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(it.second))) } ?: "") +
                        tr(" — شهر از صفحهٔ اوقات شرعی", " — المدينة من صفحة أوقات الصلاة", " — city from the prayer-times screen"), notify, R.drawable.ic3d_bell) {
                    notify = it; PrayerAlarm.setEnabled(context, it); if (it && android.os.Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                SettingsSwitch(tr("بی‌صدا شدن خودکار در حرم", "الصامت التلقائي في الحرم", "Auto-silent at the shrine"),
                    tr("نزدیک حرم‌ها گوشی روی لرزش می‌رود و با دور شدن برمی‌گردد (اعلان‌های SOS همچنان می‌لرزند)", "قرب العتبات يصير الهاتف على الاهتزاز ويعود عند الابتعاد", "Near the shrines the phone goes to vibrate and returns when you leave (SOS still vibrates)"), silent, R.drawable.ic3d_kaaba) {
                    app.settings.setFlag(Keys.SHRINE_SILENT, it); if (it && !app.settings.isOn(Keys.BG_SERVICE, false)) { app.settings.setFlag(Keys.BG_SERVICE, true); ir.ashganharam.app.service.MeshForegroundService.start(context) } }
            }
        }
    }
}

/** Feature 37: travel journal with photo, time and place; PDF export. */
@Composable
fun JournalScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(Journal.load(context)) }
    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { photo = Journal.savePhoto(context, uri) }
    }
    ScreenScaffold(tr("دفترچهٔ خاطرات سفر", "دفتر مذكرات الرحلة", "Travel journal"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AshCard {
                AshField(text, { text = it.take(2000) }, tr("امروز چه گذشت؟", "ماذا حدث اليوم؟", "How was today?"))
                photo?.let { p -> Journal.thumb(context, p)?.let { Image(it.asImageBitmap(), null, Modifier.padding(top = 6.dp).height(120.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) } }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    GoldButton(tr("عکس", "صورة", "Photo"), { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), color = Ash.Surface, textColor = Ash.GoldLight)
                    GoldButton(tr("ثبت", "حفظ", "Save"), {
                        scope.launch {
                            val loc = withContext(Dispatchers.IO) { ir.ashganharam.app.core.LocationHelper.current(context, 6000) }
                            Journal.add(context, text.trim(), photo, loc?.latitude, loc?.longitude); entries = Journal.load(context); text = ""; photo = null
                        }
                    }, Modifier.weight(1f), enabled = text.isNotBlank() || photo != null)
                }
            }
            if (entries.isNotEmpty()) GoldButton(tr("خروجی PDF", "تصدير PDF", "Export PDF"), { scope.launch(Dispatchers.IO) { Journal.sharePdf(context, entries) } }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.GoldLight)
            entries.sortedByDescending { it.optLong("at") }.forEach { e ->
                AshCard {
                    Text(g(java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(e.optLong("at")))) + (if (e.has("lat")) " • " + ir.ashganharam.app.core.walk.PlusCode.encode(e.getDouble("lat"), e.getDouble("lon")) else ""), color = Ash.Muted, style = MaterialTheme.typography.labelSmall)
                    e.optString("p").takeIf { it.isNotBlank() }?.let { p -> Journal.thumb(context, p)?.let { Image(it.asImageBitmap(), null, Modifier.padding(vertical = 6.dp).fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) } }
                    if (e.optString("t").isNotBlank()) Text(e.optString("t"), color = Ash.Cream)
                    Text(tr("حذف", "حذف", "Delete"), color = Ash.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).pressable({ Journal.remove(context, e.optString("id")); entries = Journal.load(context) }, RoundedCornerShape(8.dp)).padding(6.dp))
                }
            }
        }
    }
}

object Journal {
    private fun prefs(c: Context) = c.getSharedPreferences("ashgan_journal", Context.MODE_PRIVATE)
    private fun dir(c: Context) = java.io.File(c.filesDir, "journal").apply { mkdirs() }
    fun load(c: Context): List<JSONObject> = runCatching { val a = JSONArray(prefs(c).getString("e", "[]")); (0 until a.length()).map { a.getJSONObject(it) } }.getOrDefault(emptyList())
    private fun save(c: Context, l: List<JSONObject>) = prefs(c).edit().putString("e", JSONArray(l).toString()).apply()
    fun add(c: Context, t: String, photo: String?, lat: Double?, lon: Double?) {
        val o = JSONObject().put("id", ir.ashganharam.app.mesh.Envelope.newId().take(12)).put("t", t).put("at", System.currentTimeMillis())
        photo?.let { o.put("p", it) }; if (lat != null && lon != null) o.put("lat", lat).put("lon", lon)
        save(c, load(c) + o)
    }
    fun remove(c: Context, id: String) { load(c).firstOrNull { it.optString("id") == id }?.optString("p")?.let { java.io.File(dir(c), it).delete() }; save(c, load(c).filterNot { it.optString("id") == id }) }
    fun savePhoto(c: Context, uri: android.net.Uri): String? = runCatching {
        val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val s = minOf(1f, 1280f / maxOf(bmp.width, bmp.height))
        val b = if (s < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
        val name = ir.ashganharam.app.mesh.Envelope.newId().take(12) + ".jpg"
        java.io.File(dir(c), name).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }
        name
    }.getOrNull()
    fun thumb(c: Context, name: String) = runCatching { BitmapFactory.decodeFile(java.io.File(dir(c), name).path, BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull()

    fun sharePdf(c: Context, entries: List<JSONObject>) = runCatching {
        val doc = PdfDocument()
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; color = 0xFF8A6420.toInt(); textAlign = Paint.Align.RIGHT; isFakeBoldText = true }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = 0xFF111111.toInt(); textAlign = Paint.Align.RIGHT }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF666666.toInt(); textAlign = Paint.Align.RIGHT }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create())
        var y = 60f
        page.canvas.drawText("دفترچهٔ خاطرات سفر — عاشقان حرم", 555f, y, title); y += 30
        fun ensure(h: Float) { if (y + h > 800) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create()); y = 50f } }
        entries.sortedBy { it.optLong("at") }.forEach { e ->
            ensure(30f)
            page.canvas.drawText(java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(e.optLong("at"))), 555f, y, small); y += 16
            e.optString("p").takeIf { it.isNotBlank() }?.let { p -> runCatching {
                val bmp = BitmapFactory.decodeFile(java.io.File(dir(c), p).path, BitmapFactory.Options().apply { inSampleSize = 2 })
                val w = 300f; val hh = w * bmp.height / bmp.width
                ensure(hh + 10); page.canvas.drawBitmap(bmp, null, android.graphics.RectF(555f - w, y, 555f, y + hh), null); y += hh + 10
            } }
            e.optString("t").chunked(70).forEach { line -> ensure(16f); page.canvas.drawText(line, 555f, y, body); y += 16 }
            y += 12
        }
        doc.finishPage(page)
        val f = java.io.File(java.io.File(c.cacheDir, "exports").apply { mkdirs() }, "journal.pdf")
        f.outputStream().use { doc.writeTo(it) }; doc.close()
        val uri = FileProvider.getUriForFile(c, c.packageName + ".files", f)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Feature 38: password-protected backup and restore. */
@Composable
fun BackupScreen(app: AshganApplication, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch { busy = true
            msg = withContext(Dispatchers.IO) { runCatching {
                val enc = BackupCrypto.encrypt(Backup.export(app), pass)
                context.contentResolver.openOutputStream(uri)!!.use { it.write(enc) }
                tr("پشتیبان ذخیره شد ✓ گذرواژه را جایی امن نگه دارید؛ بدون آن باز نمی‌شود.", "حُفظت النسخة ✓ احفظ كلمة المرور بأمان؛ لا تُفتح بدونها.", "Backup saved ✓ Keep the password safe; it cannot be opened without it.")
            }.getOrElse { tr("ذخیره نشد: ", "لم تُحفظ: ", "Not saved: ") + (it.message ?: "") } }; busy = false }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { busy = true
            msg = withContext(Dispatchers.IO) {
                val bytes = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull()
                val plain = bytes?.let { BackupCrypto.decrypt(it, pass) }
                if (plain == null) tr("گذرواژه اشتباه است یا فایل پشتیبان عاشقان حرم نیست.", "كلمة المرور خاطئة أو الملف ليس نسخة عشّاق الحرم.", "Wrong password, or not an Ashgan Haram backup.")
                else Backup.restore(app, plain)?.let { restored = true; tr("بازیابی شد ✓ ", "تمت الاستعادة ✓ ", "Restored ✓ ") + g(it.caravans) + tr(" کاروان. برای دیدن همه‌چیز، برنامه را ببندید و دوباره باز کنید.", " قافلة. أغلق التطبيق وافتحه من جديد.", " caravans. Close and reopen the app to see everything.") }
                    ?: tr("فایل خراب است.", "الملف تالف.", "The file is damaged.")
            }; busy = false }
    }
    ScreenScaffold(tr("پشتیبان و انتقال به گوشی جدید", "النسخ الاحتياطي والنقل لهاتف جديد", "Backup & move to a new phone"), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoBanner(tr("شامل: کاروان‌ها و کلیدهایشان، کلید پیام خصوصی، کارت گم شده‌ام، پروفایل پزشکی، همراهان وابسته، داروها، خرج‌ها، فهرست دعا، مکان‌های ذخیره‌شده و تنظیمات. شامل نیست: شناسهٔ امضای شبکه (در Keystore گوشی است و بیرون نمی‌آید؛ گوشی جدید شناسهٔ تازه می‌گیرد)، کیف مدارک و تاریخچهٔ پیام‌ها.",
                "يشمل: القوافل ومفاتيحها، مفتاح الرسائل الخاصة، بطاقة التائه، الملف الطبي، المرافقين، الأدوية، المصاريف، قائمة الدعاء، الأماكن والإعدادات. لا يشمل: هوية التوقيع (في Keystore)، محفظة الوثائق، سجل الرسائل.",
                "Includes: caravans and keys, the private-message key, lost card, medical profile, dependants, medications, expenses, prayer list, saved places and settings. Not included: the network signing identity (stays in the phone's Keystore; the new phone gets a new one), the document wallet and message history."))
            AshField(pass, { pass = it.take(64) }, tr("گذرواژه (حداقل ۶ حرف)", "كلمة المرور (٦ أحرف على الأقل)", "Password (at least 6 characters)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
            AshField(pass2, { pass2 = it.take(64) }, tr("تکرار گذرواژه (برای ساختن پشتیبان)", "تكرار كلمة المرور (للإنشاء)", "Repeat the password (to create)"), singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
            GoldButton(tr("ساختن فایل پشتیبان", "إنشاء نسخة احتياطية", "Create a backup file"), { create.launch("ashgan-backup.ashbk") }, Modifier.fillMaxWidth(), enabled = !busy && pass.length >= BackupCrypto.MIN_PASSWORD && pass == pass2)
            GoldButton(tr("بازیابی از فایل", "الاستعادة من ملف", "Restore from a file"), { open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy && pass.length >= BackupCrypto.MIN_PASSWORD, color = Ash.Surface, textColor = Ash.GoldLight)
            if (busy) Text(tr("در حال کار…", "جارٍ العمل…", "Working…"), color = Ash.Muted)
            msg?.let { Text(it, color = if (it.contains("✓")) Ash.Green else Ash.Red) }
            if (restored) GoldButton(tr("بستن برنامه", "إغلاق التطبيق", "Close the app"), { (context as? android.app.Activity)?.finishAffinity(); android.os.Process.killProcess(android.os.Process.myPid()) }, Modifier.fillMaxWidth(), color = Ash.Surface, textColor = Ash.Red)
        }
    }
}

/** Feature 39: speak an Arabic phrase with the phone's own TTS. Hidden when no Arabic voice is installed. */
object ArabicTts {
    private var tts: TextToSpeech? = null
    private val _ready = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)
    val ready: kotlinx.coroutines.flow.StateFlow<Boolean?> = _ready
    fun init(c: Context) {
        if (tts != null) return
        tts = TextToSpeech(c.applicationContext) { st ->
            val ok = st == TextToSpeech.SUCCESS && (tts?.isLanguageAvailable(java.util.Locale("ar"))?.let { it >= TextToSpeech.LANG_AVAILABLE } == true)
            if (ok) tts?.language = java.util.Locale("ar")
            _ready.value = ok
        }
    }
    @Suppress("DEPRECATION")
    fun speak(text: String) { if (_ready.value == true) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null) }
}

@Composable
fun SpeakButton(text: String) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ArabicTts.init(context) }
    val ready by ArabicTts.ready.collectAsState()
    if (ready == true) Box(Modifier.size(40.dp).clip(CircleShape).background(Ash.Surface).pressable({ ArabicTts.speak(text) }, CircleShape), contentAlignment = Alignment.Center) {
        Icon3D(R.drawable.ic3d_speaker_high_volume, 26.dp)
    }
}
