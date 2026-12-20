package ir.ashganharam.app.core.share

import android.content.Context
import android.os.Build
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.mesh.MeshIdentity
import ir.ashganharam.app.update.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * Pure decisions of the phone-to-phone update (unit-tested). v1.13 fix: the receiver decides from the small header
 * BEFORE the ~200 MB file is transferred, instead of after it.
 */
object ShareProtocol {
    enum class Decision { ACCEPT, NOT_NEWER, OTHER_SIGNER, NO_SPACE, BAD_HEADER }
    /** Free space needed: the Nearby copy + our verified copy + 20 MB margin. */
    fun spaceNeeded(size: Long) = size * 2 + 20L * 1024 * 1024
    fun decide(h: JSONObject?, installedVc: Long, installedSigners: Set<String>, freeBytes: Long): Decision {
        if (h == null || !h.has("vc") || !h.has("fid") || h.optLong("size") <= 0 || h.optString("sha").length != 64) return Decision.BAD_HEADER
        if (h.optLong("vc") <= installedVc) return Decision.NOT_NEWER
        val signer = h.optString("signer")
        if (signer.isNotEmpty() && installedSigners.isNotEmpty() && signer !in installedSigners) return Decision.OTHER_SIGNER
        if (freeBytes in 0 until spaceNeeded(h.optLong("size"))) return Decision.NO_SPACE
        return Decision.ACCEPT
    }
    /** The file payload can arrive before or after the header; keep both by id and pair them in either order. */
    class Pairing<F> {
        private val files = HashMap<Long, F>()
        var expected: Long? = null; private set
        fun header(fid: Long): F? { expected = fid; return files[fid] }
        fun file(id: Long, f: F): F? { files[id] = f; return if (id == expected) f else null }
        fun get(): F? = expected?.let { files[it] }
        fun clear() { files.clear(); expected = null }
    }
}

/**
 * Phone-to-phone sharing of this app over Nearby Connections (Bluetooth/Wi-Fi Direct, no internet).
 * The sender streams its own installed APK after a small header {versionCode, versionName, size, sha256, signer}.
 * The receiver accepts it ONLY when: the bytes' SHA-256 equals the header, the APK is this app (package name), it is
 * newer than the installed version, and its signing certificate equals the installed app's certificate. Then it is
 * installed with the same installer as the auto-update.
 */
object ApkShare {
    const val SERVICE_ID = "ir.ashganharam.share.v1"

    sealed interface State {
        data object Idle : State
        data class Sending(val peer: String?, val fraction: Float) : State
        data class Searching(val found: List<Pair<String, String>>) : State
        data class Receiving(val peer: String, val versionName: String, val fraction: Float) : State
        data class Done(val message: String, val ok: Boolean, val apk: File? = null, val versionName: String = "") : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private var header: JSONObject? = null
    private val pairing = ShareProtocol.Pairing<Payload.File>()
    /** v1.13 fix: hashing, copying and installing ~200 MB ran on the main thread (ANR); all heavy work runs here. */
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cachedHead: Pair<Long, JSONObject>? = null

    private fun client(c: Context) = Nearby.getConnectionsClient(c)
    private fun myName() = "AHS-" + MeshIdentity.fingerprint

    fun stop(c: Context) {
        runCatching { client(c).stopAdvertising(); client(c).stopDiscovery(); client(c).stopAllEndpoints() }
        if (_state.value !is State.Done) _state.value = State.Idle
    }

    fun reset() { _state.value = State.Idle }

    private fun ownApk(c: Context) = File(c.applicationInfo.sourceDir)

    // ---------------------------------------------------------------- sender
    fun startSending(c: Context) {
        val app = c.applicationContext
        _state.value = State.Sending(null, 0f)
        io.launch {
            val head = runCatching { ownHeader(app) }.getOrElse { _state.value = State.Done(tr("خواندن فایل برنامه ممکن نشد.", "تعذّرت قراءة ملف التطبيق.", "Could not read the app file."), false); return@launch }
            kotlinx.coroutines.withContext(Dispatchers.Main) { advertise(app, head) }
        }
    }

    /** Header of the installed APK; the SHA-256 of ~200 MB is computed once per install (cached by lastUpdateTime). */
    private fun ownHeader(app: Context): JSONObject {
        val apk = ownApk(app)
        val pi = app.packageManager.getPackageInfo(app.packageName, UpdateManager.packageInfoFlags())
        cachedHead?.takeIf { it.first == pi.lastUpdateTime }?.let { return JSONObject(it.second.toString()) }
        val vc = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        val head = JSONObject().put("vc", vc).put("vn", pi.versionName).put("size", apk.length())
            .put("sha", UpdateManager.sha256(apk)).put("signer", UpdateManager.signerDigests(pi).firstOrNull() ?: "")
        cachedHead = pi.lastUpdateTime to head
        return JSONObject(head.toString())
    }

    private fun advertise(app: Context, head: JSONObject) {
        val apk = ownApk(app)
        val cb = object : ConnectionLifecycleCallback() {
            override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
                client(app).acceptConnection(id, object : PayloadCallback() {
                    override fun onPayloadReceived(e: String, p: Payload) {
                        // The receiver refuses before the transfer (older/other signer/no space): show why.
                        if (p.type == Payload.Type.BYTES) runCatching { JSONObject(String(p.asBytes()!!)).optString("refuse") }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                            _state.value = State.Done(refuseText(it), false); runCatching { client(app).disconnectFromEndpoint(e) }
                        }
                    }
                    override fun onPayloadTransferUpdate(e: String, u: PayloadTransferUpdate) {
                        if (u.totalBytes > 10_000) {
                            val f = if (u.totalBytes > 0) u.bytesTransferred.toFloat() / u.totalBytes else 0f
                            _state.value = when (u.status) {
                                PayloadTransferUpdate.Status.SUCCESS -> State.Done(tr("برنامه فرستاده شد. در گوشی مقصد نصب را تأیید کنید.", "أُرسل التطبيق. أكّد التثبيت على الهاتف الآخر.", "App sent. Confirm the install on the other phone."), true)
                                PayloadTransferUpdate.Status.FAILURE, PayloadTransferUpdate.Status.CANCELED -> State.Done(tr("ارسال قطع شد.", "انقطع الإرسال.", "Sending was interrupted."), false)
                                else -> State.Sending(info.endpointName, f)
                            }
                        }
                    }
                })
            }
            override fun onConnectionResult(id: String, r: ConnectionResolution) {
                if (r.status.statusCode != ConnectionsStatusCodes.STATUS_OK) return   // keep advertising for another try
                runCatching {
                    val filePayload = Payload.fromFile(apk)
                    head.put("fid", filePayload.id)
                    // Header first; the receiver may still refuse it, which cancels the file before it is sent.
                    client(app).sendPayload(id, Payload.fromBytes(head.toString().toByteArray()))
                    client(app).sendPayload(id, filePayload)
                }.onFailure { _state.value = State.Done(tr("خواندن فایل برنامه ممکن نشد.", "تعذّرت قراءة ملف التطبيق.", "Could not read the app file."), false) }
            }
            override fun onDisconnected(id: String) {
                if (_state.value is State.Sending && (_state.value as State.Sending).peer != null) _state.value = State.Done(tr("اتصال قطع شد؛ دوباره «فرستادن» را بزنید.", "انقطع الاتصال؛ اضغط «إرسال» مجددًا.", "Disconnected; tap «Send» again."), false)
            }
        }
        client(app).startAdvertising(myName(), SERVICE_ID, cb, AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build())
            .addOnFailureListener { _state.value = State.Done(tr("شروع ارسال ممکن نشد: بلوتوث، موقعیت و مجوز «دستگاه‌های نزدیک» را بررسی کنید.", "تعذّر بدء الإرسال: تحقّق من البلوتوث والموقع وإذن الأجهزة القريبة.", "Could not start: check Bluetooth, location and the Nearby devices permission."), false) }
    }

    private fun refuseText(code: String) = when (code) {
        "not_newer" -> tr("گوشی مقصد همین نسخه یا نسخهٔ جدیدتری دارد؛ چیزی فرستاده نشد.", "لدى الهاتف الآخر هذا الإصدار أو أحدث؛ لم يُرسَل شيء.", "The other phone already has this or a newer version; nothing was sent.")
        "signer" -> tr("امضای برنامهٔ دو گوشی یکی نیست؛ چیزی فرستاده نشد.", "توقيع التطبيق مختلف بين الهاتفين؛ لم يُرسَل شيء.", "The two phones have differently signed apps; nothing was sent.")
        "space" -> tr("گوشی مقصد جای خالی کافی ندارد.", "لا توجد مساحة كافية على الهاتف الآخر.", "The other phone does not have enough free space.")
        else -> tr("گوشی مقصد دریافت را نپذیرفت.", "رفض الهاتف الآخر الاستلام.", "The other phone refused.")
    }

    // ---------------------------------------------------------------- receiver
    fun startReceiving(c: Context) {
        val app = c.applicationContext
        header = null; pairing.clear()
        _state.value = State.Searching(emptyList())
        client(app).startDiscovery(SERVICE_ID, object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
                val cur = (_state.value as? State.Searching)?.found.orEmpty()
                _state.value = State.Searching((cur + (id to info.endpointName)).distinctBy { it.first })
            }
            override fun onEndpointLost(id: String) {
                val cur = (_state.value as? State.Searching)?.found.orEmpty()
                _state.value = State.Searching(cur.filter { it.first != id })
            }
        }, DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build())
            .addOnFailureListener { _state.value = State.Done(tr("جست‌وجو شروع نشد: بلوتوث و موقعیت را روشن کنید.", "تعذّر البحث: شغّل البلوتوث والموقع.", "Could not search: turn on Bluetooth and location."), false) }
    }

    fun receiveFrom(c: Context, endpointId: String, name: String) {
        val app = c.applicationContext
        runCatching { client(app).stopDiscovery() }
        header = null; pairing.clear()
        _state.value = State.Receiving(name, "", 0f)
        val payloads = object : PayloadCallback() {
            override fun onPayloadReceived(e: String, p: Payload) {
                when (p.type) {
                    Payload.Type.BYTES -> {
                        val h = runCatching { JSONObject(String(p.asBytes()!!)) }.getOrNull()
                        val installed = runCatching { UpdateManager.signerDigests(app.packageManager.getPackageInfo(app.packageName, UpdateManager.packageInfoFlags())) }.getOrDefault(emptySet())
                        val d = ShareProtocol.decide(h, UpdateManager.currentVersionCode(app), installed, app.cacheDir.usableSpace)
                        if (d != ShareProtocol.Decision.ACCEPT) {
                            val code = when (d) { ShareProtocol.Decision.NOT_NEWER -> "not_newer"; ShareProtocol.Decision.OTHER_SIGNER -> "signer"; ShareProtocol.Decision.NO_SPACE -> "space"; else -> "bad" }
                            runCatching { client(app).sendPayload(e, Payload.fromBytes(JSONObject().put("refuse", code).toString().toByteArray())) }
                            h?.optLong("fid")?.let { runCatching { client(app).cancelPayload(it) } }
                            _state.value = State.Done(when (d) {
                                ShareProtocol.Decision.NOT_NEWER -> tr("نسخهٔ گوشی فرستنده (", "إصدار الهاتف المرسِل (", "The sender's version (") + (h?.optString("vn") ?: "") + tr(") جدیدتر از نسخهٔ شما نیست؛ چیزی دریافت نشد.", ") ليس أحدث من نسختك؛ لم يُستلم شيء.", ") is not newer than yours; nothing was received.")
                                ShareProtocol.Decision.OTHER_SIGNER -> tr("امضای برنامهٔ فرستنده با برنامهٔ شما یکی نیست؛ دریافت نشد.", "توقيع تطبيق المرسِل مختلف؛ لم يُستلم.", "The sender's app is signed differently; not received.")
                                ShareProtocol.Decision.NO_SPACE -> tr("جای خالی کافی نیست (حدود ", "لا توجد مساحة كافية (نحو ", "Not enough free space (about ") + (ShareProtocol.spaceNeeded(h?.optLong("size") ?: 0) / (1024 * 1024)) + tr(" مگابایت لازم است).", " ميغابايت مطلوبة).", " MB needed).")
                                else -> tr("اطلاعات نسخه نامعتبر بود.", "معلومات الإصدار غير صالحة.", "Invalid version information.")
                            }, false)
                            runCatching { client(app).disconnectFromEndpoint(e) }
                            return
                        }
                        header = h
                        _state.value = State.Receiving(name, h!!.optString("vn"), 0f)
                        pairing.header(h.getLong("fid"))
                    }
                    Payload.Type.FILE -> p.asFile()?.let { pairing.file(p.id, it) }
                }
            }
            override fun onPayloadTransferUpdate(e: String, u: PayloadTransferUpdate) {
                val h = header ?: return
                if (u.payloadId != pairing.expected) return
                when (u.status) {
                    PayloadTransferUpdate.Status.IN_PROGRESS -> _state.value = State.Receiving(name, h.optString("vn"), if (u.totalBytes > 0) u.bytesTransferred.toFloat() / u.totalBytes else 0f)
                    PayloadTransferUpdate.Status.SUCCESS -> { _state.value = State.Receiving(name, h.optString("vn"), 1f); finish(app, h); runCatching { client(app).disconnectFromEndpoint(e) } }
                    else -> _state.value = State.Done(tr("دریافت قطع شد.", "انقطع الاستلام.", "Receiving was interrupted."), false)
                }
            }
        }
        client(app).requestConnection(myName(), endpointId, object : ConnectionLifecycleCallback() {
            override fun onConnectionInitiated(id: String, info: ConnectionInfo) { client(app).acceptConnection(id, payloads) }
            override fun onConnectionResult(id: String, r: ConnectionResolution) {
                if (r.status.statusCode != ConnectionsStatusCodes.STATUS_OK) _state.value = State.Done(tr("اتصال برقرار نشد.", "تعذّر الاتصال.", "Could not connect."), false)
            }
            override fun onDisconnected(id: String) {
                if (_state.value is State.Receiving && (_state.value as State.Receiving).fraction < 1f) _state.value = State.Done(tr("اتصال قطع شد؛ دوباره «دریافت» را بزنید.", "انقطع الاتصال؛ اضغط «استلام» مجددًا.", "Disconnected; tap «Receive» again."), false)
            }
        }).addOnFailureListener { _state.value = State.Done(tr("اتصال برقرار نشد.", "تعذّر الاتصال.", "Could not connect."), false) }
    }

    /** Copies the received file into our cache (off the main thread), deletes Nearby's copy, and runs every check before offering to install. */
    private fun finish(c: Context, h: JSONObject) {
        val f = pairing.get() ?: run { _state.value = State.Done(tr("فایل دریافت نشد.", "لم يُستلم الملف.", "The file did not arrive."), false); return }
        io.launch {
            val out = File(File(c.cacheDir, "share").apply { mkdirs() }, "received.apk")
            val copied = runCatching {
                val input = if (Build.VERSION.SDK_INT >= 29) f.asUri()?.let { c.contentResolver.openInputStream(it) } else null
                (input ?: f.asParcelFileDescriptor()?.let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it) } ?: throw java.io.IOException("no stream"))
                    .use { i -> out.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
                true
            }.getOrDefault(false)
            // Nearby leaves its own ~200 MB copy in Downloads; remove it.
            runCatching { if (Build.VERSION.SDK_INT >= 29) f.asUri()?.let { c.contentResolver.delete(it, null, null) } else @Suppress("DEPRECATION") f.asJavaFile()?.delete() }
            pairing.clear()
            val reason = if (!copied) tr("ذخیرهٔ فایل دریافتی ممکن نشد.", "تعذّر حفظ الملف المستلم.", "Could not save the received file.") else verify(c, out, h)
            _state.value = if (reason == null) State.Done(tr("فایل سالم و با امضای همین برنامه است.", "الملف سليم وموقَّع بتوقيع هذا التطبيق.", "The file is intact and signed like this app."), true, out, h.optString("vn"))
            else { out.delete(); State.Done(reason, false) }
        }
    }

    /** Installs off the main thread; when «install unknown apps» is not allowed yet, opens that exact settings page first. */
    fun install(c: Context, apk: File, versionName: String): Boolean {
        if (!UpdateManager.canInstall(c)) {
            runCatching { c.startActivity(UpdateManager.installPermissionIntent(c).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return false
        }
        val app = c.applicationContext
        io.launch { runCatching { UpdateManager.install(app, apk, versionName) }.onFailure { _state.value = State.Done(tr("نصب شروع نشد: ", "لم يبدأ التثبيت: ", "Install did not start: ") + (it.message ?: ""), false) } }
        return true
    }

    fun verify(c: Context, apk: File, h: JSONObject): String? {
        if (!apk.exists() || apk.length() != h.optLong("size")) return tr("اندازهٔ فایل درست نیست؛ نصب نشد.", "حجم الملف غير صحيح؛ لم يُثبَّت.", "Wrong file size; not installed.")
        if (!UpdateManager.sha256(apk).equals(h.optString("sha"), true)) return tr("اثر انگشت SHA-256 فایل یکی نیست؛ نصب نشد.", "بصمة SHA-256 غير مطابقة؛ لم يُثبَّت.", "SHA-256 does not match; not installed.")
        val pm = c.packageManager
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, UpdateManager.packageInfoFlags()) ?: return tr("فایل یک برنامهٔ معتبر نیست.", "الملف ليس تطبيقًا صالحًا.", "Not a valid app file.")
        if (archive.packageName != c.packageName) return tr("فایل متعلق به برنامهٔ دیگری است.", "الملف لتطبيق آخر.", "The file belongs to another app.")
        val installed = UpdateManager.signerDigests(pm.getPackageInfo(c.packageName, UpdateManager.packageInfoFlags()))
        val incoming = UpdateManager.signerDigests(archive)
        if (incoming.isEmpty() || installed.intersect(incoming).isEmpty()) return tr("امضای نسخه جدید عوض شده؛ برای این نسخه یک بار حذف و نصب دوباره لازم است", "تغيّر توقيع الإصدار الجديد؛ يلزم لهذا الإصدار حذف التطبيق وتثبيته من جديد مرة واحدة", "The new version's signature has changed; this version needs a one-time uninstall and reinstall")
        val vc = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else @Suppress("DEPRECATION") archive.versionCode.toLong()
        if (vc <= UpdateManager.currentVersionCode(c)) return tr("نسخهٔ فرستاده‌شده جدیدتر از نسخهٔ شما نیست.", "النسخة المرسلة ليست أحدث من نسختك.", "The sent version is not newer than yours.")
        // Since v1.3 the sender may run a per-ABI build (e.g. arm64 only); it must contain code for this phone's processor.
        if (!abiCompatible(apk)) return tr("این فایل برای نوع پردازندهٔ گوشی شما ساخته نشده (فرستنده نسخهٔ مخصوص گوشی خودش را دارد). نسخهٔ «universal» را از گوشی دیگری یا از اینترنت بگیرید.",
            "هذا الملف لم يُبنَ لنوع معالج هاتفك (لدى المرسِل نسخة خاصة بهاتفه). احصل على نسخة «universal» من هاتف آخر أو من الإنترنت.",
            "This file is not built for your phone's processor (the sender has a build for its own phone). Get the «universal» build from another phone or online.")
        return null
    }

    /** True when the APK has no native code or has a lib/<abi>/ folder for one of this phone's ABIs. */
    fun abiCompatible(apk: File): Boolean = runCatching {
        java.util.zip.ZipFile(apk).use { z ->
            val abis = z.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") }.map { it.removePrefix("lib/").substringBefore('/') }.toSet()
            abis.isEmpty() || Build.SUPPORTED_ABIS.orEmpty().any { it in abis }
        }
    }.getOrDefault(true)
}

/** The installed APK as a shareable content URI (Quick Share / Bluetooth). Call off the main thread: it copies ~200 MB once per version. */
object ApkFile {
    fun name(versionName: String?) = "ashgan-haram-" + (versionName ?: "app").replace(Regex("[^0-9A-Za-z._-]"), "_") + ".apk"
    fun prepare(c: Context): android.net.Uri {
        val src = File(c.applicationInfo.sourceDir)
        val vn = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull()
        val dir = File(c.cacheDir, "share").apply { mkdirs() }
        val out = File(dir, name(vn))
        // Old copies of other versions are removed (they are only a cache of the installed APK).
        dir.listFiles()?.filter { it.name.startsWith("ashgan-haram") && it.name != out.name }?.forEach { it.delete() }
        if (!out.exists() || out.length() != src.length()) {
            val tmp = File(dir, out.name + ".part")
            src.inputStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o, 256 * 1024) } }
            if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
        }
        return androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", out)
    }
}
