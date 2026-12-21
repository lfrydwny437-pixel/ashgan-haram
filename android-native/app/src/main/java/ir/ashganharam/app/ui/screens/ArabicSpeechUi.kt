package ir.ashganharam.app.ui.screens

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ir.ashganharam.app.R
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.tts.SpeechLogic
import ir.ashganharam.app.core.tts.SpeechLogic.Status
import ir.ashganharam.app.ui.components.GoldButton
import ir.ashganharam.app.ui.components.Icon3D
import ir.ashganharam.app.ui.components.goldGlowPulse
import ir.ashganharam.app.ui.components.pressable
import ir.ashganharam.app.ui.theme.Ash
import ir.ashganharam.app.ui.theme.Vazirmatn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * v1.19: Arabic speech with the phone's own TTS engine. Initialises once (on the main thread), queues what is asked
 * before it is ready, walks a locale chain (ar-IQ → … → ar), detects a missing Arabic voice and says so in Persian
 * with a button to install it, retries when the user comes back, and never fails silently.
 */
object ArabicTts {
    private var tts: TextToSpeech? = null
    private var appCtx: Context? = null
    private val pending = SpeechLogic.PendingQueue()
    private val _status = MutableStateFlow(Status.INITIALIZING)
    val status: StateFlow<Status> = _status
    private val _speaking = MutableStateFlow<String?>(null)
    /** The text being spoken now (the button glows). */
    val speaking: StateFlow<String?> = _speaking
    /** Kept for older call sites: true = ready, false = cannot speak, null = still starting. */
    private val _ready = MutableStateFlow<Boolean?>(null)
    val ready: StateFlow<Boolean?> = _ready

    private fun set(s: Status) { _status.value = s; _ready.value = when (s) { Status.READY -> true; Status.INITIALIZING -> null; else -> false } }

    fun init(c: Context) {
        appCtx = c.applicationContext
        if (tts != null && _status.value != Status.NO_ENGINE && _status.value != Status.ERROR) return
        set(Status.INITIALIZING)
        val holder = arrayOfNulls<TextToSpeech>(1)
        // onInit may run before the constructor returns on some engines: read the instance through `holder`,
        // which is filled right after construction, and finish setup on the main looper.
        val created = runCatching {
            TextToSpeech(c.applicationContext) { st ->
                android.os.Handler(android.os.Looper.getMainLooper()).post { onInit(holder[0], st) }
            }
        }.getOrNull()
        holder[0] = created
        tts = created
        if (created == null) set(Status.NO_ENGINE)
    }

    private fun onInit(engine: TextToSpeech?, st: Int) {
        if (engine == null || engine !== tts) return
        if (st != TextToSpeech.SUCCESS) {
            set(if (runCatching { engine.engines.isEmpty() }.getOrDefault(true)) Status.NO_ENGINE else Status.ERROR); return
        }
        val pick = SpeechLogic.pick { tag -> engine.isLanguageAvailable(java.util.Locale.forLanguageTag(tag)) }
        if (pick.status == Status.READY && pick.tag != null) {
            val r = runCatching { engine.setLanguage(java.util.Locale.forLanguageTag(pick.tag)) }.getOrDefault(SpeechLogic.LANG_NOT_SUPPORTED)
            if (!SpeechLogic.usable(r)) { set(if (r == SpeechLogic.LANG_MISSING_DATA) Status.MISSING_DATA else Status.NOT_SUPPORTED); return }
            runCatching { engine.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()) }
            runCatching { engine.setSpeechRate(0.9f) }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { _speaking.value = null }
                @Deprecated("API 21 signature") override fun onError(utteranceId: String?) { _speaking.value = null }
                override fun onError(utteranceId: String?, errorCode: Int) { _speaking.value = null
                    if (errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) set(Status.MISSING_DATA) }
            })
            set(Status.READY)
            pending.drain().forEach { speakNow(it) }
        } else set(pick.status)
    }

    /** Speaks now, or queues until the engine is ready. Returns the status the UI should react to. */
    fun speak(text: String): Status {
        val t = SpeechLogic.clean(text)
        if (t.isEmpty()) return _status.value
        return when (_status.value) {
            Status.READY -> { speakNow(t); Status.READY }
            Status.INITIALIZING -> { pending.add(t); Status.INITIALIZING }
            else -> _status.value
        }
    }

    @Suppress("DEPRECATION")
    private fun speakNow(t: String) {
        val e = tts ?: return
        _speaking.value = t
        val id = "ar-" + t.hashCode()
        val r = runCatching { e.speak(t, TextToSpeech.QUEUE_FLUSH, Bundle(), id) }.getOrDefault(TextToSpeech.ERROR)
        if (r != TextToSpeech.SUCCESS) { _speaking.value = null; set(Status.ERROR) }
    }

    fun stop() { runCatching { tts?.stop() }; _speaking.value = null }

    /** After the user installed voice data / an engine: start again from scratch. */
    fun retry(c: Context) {
        if (_status.value == Status.READY) return
        runCatching { tts?.shutdown() }; tts = null
        init(c)
    }

    /** Media volume is at zero: speech would be inaudible. */
    fun mediaMuted(c: Context): Boolean = runCatching {
        (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    }.getOrDefault(false)

    fun installDataIntent() = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun ttsSettingsIntent() = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun googleTtsIntent() = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.google.android.tts")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** Re-checks the engine whenever the screen comes back (e.g. after installing the Arabic voice). */
@Composable
fun ArabicTtsLifecycle() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { ArabicTts.init(context) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) ArabicTts.retry(context) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); ArabicTts.stop() }
    }
}

/** Speaker button: always visible. Glows while speaking; explains and offers the fix when Arabic voice is missing. */
@Composable
fun SpeakButton(text: String) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ArabicTts.init(context) }
    val status by ArabicTts.status.collectAsState()
    val speaking by ArabicTts.speaking.collectAsState()
    var help by remember { mutableStateOf(false) }
    val ok = status == Status.READY || status == Status.INITIALIZING
    Box(Modifier.size(44.dp).then(if (speaking == SpeechLogic.clean(text)) Modifier.goldGlowPulse() else Modifier).clip(CircleShape)
        .background(if (ok) Ash.Surface else Ash.Red.copy(alpha = 0.18f))
        .pressable({ if (!sayArabic(context, text)) help = true }, CircleShape), contentAlignment = Alignment.Center) {
        Icon3D(R.drawable.ic3d_speaker_high_volume, 26.dp, if (ok) Modifier else Modifier.graphicsLayer { alpha = 0.55f })
    }
    if (help) TtsHelpDialog(status) { help = false }
}

/** Speaks; returns false when the UI must explain a problem (missing voice, no engine). Mutes are told with a toast. */
fun sayArabic(context: Context, text: String): Boolean {
    ArabicTts.init(context)
    val st = ArabicTts.speak(text)
    if (st == Status.READY && ArabicTts.mediaMuted(context)) android.widget.Toast.makeText(context,
        tr("صدای رسانهٔ گوشی صفر است؛ دکمهٔ افزایش صدا را بزنید.", "صوت الوسائط على الصفر؛ ارفع الصوت.", "Media volume is zero; turn the volume up."), android.widget.Toast.LENGTH_SHORT).show()
    return st == Status.READY || st == Status.INITIALIZING
}

@Composable
fun TtsHelpDialog(status: Status, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val (title, body) = when (status) {
        Status.MISSING_DATA -> tr("صدای عربی نصب نیست", "الصوت العربي غير مثبّت", "Arabic voice not installed") to
            tr("موتور «متن به گفتار» گوشی شما عربی را می‌شناسد ولی دادهٔ صدای آن دانلود نشده است. «نصب صدای عربی» را بزنید و در صفحهٔ باز شده عربی را دانلود کنید (یک بار، حدود ۱۰ تا ۳۰ مگابایت، با اینترنت؛ بهتر است پیش از سفر). بعد به برنامه برگردید؛ دوباره امتحان می‌شود.",
                "محرّك تحويل النص إلى كلام يعرف العربية لكن بيانات الصوت غير منزّلة. اضغط «تثبيت الصوت العربي» ونزّل العربية (مرة واحدة، ١٠–٣٠ ميغابايت، بالإنترنت). ثم عُد إلى التطبيق.",
                "Your text-to-speech engine knows Arabic but its voice data is not downloaded. Tap «Install Arabic voice», download Arabic (once, about 10–30 MB, needs internet; best before the trip), then come back.")
        Status.NOT_SUPPORTED -> tr("موتور گفتار گوشی عربی ندارد", "محرّك الكلام لا يدعم العربية", "Speech engine has no Arabic") to
            tr("موتور «متن به گفتار» فعلی گوشی شما عربی را پشتیبانی نمی‌کند. «Speech Services by Google» را نصب کنید و در تنظیمات اندروید ← زبان و ورودی ← خروجی متن به گفتار، آن را موتور اصلی کنید و صدای عربی را دانلود کنید. متن عربی همیشه روی صفحه هست و می‌توانید آن را نشان دهید.",
                "محرّك الكلام الحالي لا يدعم العربية. ثبّت «Speech Services by Google» واجعله المحرّك الافتراضي ونزّل الصوت العربي. النص العربي يبقى على الشاشة ويمكنك عرضه.",
                "The current text-to-speech engine has no Arabic. Install «Speech Services by Google», make it the default engine and download Arabic. The Arabic text is always on screen to show.")
        Status.NO_ENGINE -> tr("موتور «متن به گفتار» پیدا نشد", "لا يوجد محرّك كلام", "No text-to-speech engine") to
            tr("روی این گوشی هیچ موتور «متن به گفتار» فعالی نیست. «Speech Services by Google» را نصب یا فعال کنید و صدای عربی را دانلود کنید. تا آن موقع متن عربی را روی صفحه نشان دهید.",
                "لا يوجد محرّك كلام مفعّل. ثبّت أو فعّل «Speech Services by Google» ونزّل الصوت العربي. حتى ذلك الحين اعرض النص العربي.",
                "There is no active text-to-speech engine. Install or enable «Speech Services by Google» and download Arabic. Until then, show the Arabic text.")
        else -> tr("پخش صدا ممکن نشد", "تعذّر تشغيل الصوت", "Could not play the audio") to
            tr("موتور گفتار خطا داد. «تلاش دوباره» را بزنید؛ اگر باز نشد، در تنظیمات اندروید موتور «متن به گفتار» را بررسی کنید.", "حدث خطأ في محرّك الكلام. أعد المحاولة أو افحص إعدادات تحويل النص إلى كلام.", "The speech engine failed. Try again, or check Android's text-to-speech settings.")
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Ash.Surface,
        icon = { Icon3D(R.drawable.ic3d_speaker_high_volume, 44.dp) },
        title = { Text(title, color = Ash.Cream) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(body, color = Ash.Cream, style = MaterialTheme.typography.bodyMedium)
                if (status == Status.MISSING_DATA) GoldButton(tr("نصب صدای عربی", "تثبيت الصوت العربي", "Install Arabic voice"), {
                    runCatching { context.startActivity(ArabicTts.installDataIntent()) }.onFailure { runCatching { context.startActivity(ArabicTts.ttsSettingsIntent()) } }
                }, Modifier.fillMaxWidth())
                if (status == Status.NOT_SUPPORTED || status == Status.NO_ENGINE) GoldButton(tr("دریافت موتور گفتار Google", "تنزيل محرّك Google", "Get Google speech engine"), {
                    runCatching { context.startActivity(ArabicTts.googleTtsIntent()) }.onFailure { runCatching { context.startActivity(ArabicTts.ttsSettingsIntent()) } }
                }, Modifier.fillMaxWidth())
                GoldButton(tr("تنظیمات متن به گفتار", "إعدادات تحويل النص إلى كلام", "Text-to-speech settings"), { runCatching { context.startActivity(ArabicTts.ttsSettingsIntent()) } },
                    Modifier.fillMaxWidth(), color = Ash.Elevated, textColor = Ash.Cream)
            }
        },
        confirmButton = { TextButton({ ArabicTts.retry(context); onDismiss() }) { Text(tr("تلاش دوباره", "إعادة المحاولة", "Try again"), color = Ash.GoldLight) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("بستن", "إغلاق", "Close"), color = Ash.Muted) } },
    )
}

/** Arabic text: always right-to-left, Vazirmatn (full harakat support), extra line height so diacritics are not clipped. */
@Composable
fun ArabicText(text: String, modifier: Modifier = Modifier, color: Color = Ash.Cream, size: TextUnit = MaterialTheme.typography.bodyLarge.fontSize, center: Boolean = false) {
    Text(text, modifier, color = color, textAlign = if (center) TextAlign.Center else TextAlign.Start,
        style = TextStyle(fontFamily = Vazirmatn, fontSize = size, lineHeight = 1.75.em, textDirection = TextDirection.Rtl))
}
