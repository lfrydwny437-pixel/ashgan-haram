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
import org.json.JSONObject
import java.io.File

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
    private var expectedFileId: Long? = null
    private var incomingFile: Payload.File? = null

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
        val apk = ownApk(app)
        val pi = app.packageManager.getPackageInfo(app.packageName, UpdateManager.packageInfoFlags())
        val vc = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        val head = JSONObject().put("vc", vc).put("vn", pi.versionName).put("size", apk.length())
            .put("sha", UpdateManager.sha256(apk)).put("signer", UpdateManager.signerDigests(pi).firstOrNull() ?: "")
        val cb = object : ConnectionLifecycleCallback() {
            override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
                client(app).acceptConnection(id, object : PayloadCallback() {
                    override fun onPayloadReceived(e: String, p: Payload) {}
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
                if (r.status.statusCode != ConnectionsStatusCodes.STATUS_OK) return
                val filePayload = Payload.fromFile(apk)
                head.put("fid", filePayload.id)
                client(app).sendPayload(id, Payload.fromBytes(head.toString().toByteArray()))
                client(app).sendPayload(id, filePayload)
            }
            override fun onDisconnected(id: String) {}
        }
        client(app).startAdvertising(myName(), SERVICE_ID, cb, AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build())
            .addOnFailureListener { _state.value = State.Done(tr("شروع ارسال ممکن نشد: بلوتوث، موقعیت و مجوز «دستگاه‌های نزدیک» را بررسی کنید.", "تعذّر بدء الإرسال: تحقّق من البلوتوث والموقع وإذن الأجهزة القريبة.", "Could not start: check Bluetooth, location and the Nearby devices permission."), false) }
    }

    // ---------------------------------------------------------------- receiver
    fun startReceiving(c: Context) {
        val app = c.applicationContext
        header = null; expectedFileId = null; incomingFile = null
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
        val payloads = object : PayloadCallback() {
            override fun onPayloadReceived(e: String, p: Payload) {
                when (p.type) {
                    Payload.Type.BYTES -> runCatching {
                        val h = JSONObject(String(p.asBytes()!!))
                        header = h; expectedFileId = h.getLong("fid")
                        _state.value = State.Receiving(name, h.optString("vn"), 0f)
                    }
                    Payload.Type.FILE -> if (p.id == expectedFileId) incomingFile = p.asFile()
                }
            }
            override fun onPayloadTransferUpdate(e: String, u: PayloadTransferUpdate) {
                if (u.payloadId != expectedFileId) return
                val h = header ?: return
                when (u.status) {
                    PayloadTransferUpdate.Status.IN_PROGRESS -> _state.value = State.Receiving(name, h.optString("vn"), if (u.totalBytes > 0) u.bytesTransferred.toFloat() / u.totalBytes else 0f)
                    PayloadTransferUpdate.Status.SUCCESS -> { finish(app, h); runCatching { client(app).disconnectFromEndpoint(e) } }
                    else -> _state.value = State.Done(tr("دریافت قطع شد.", "انقطع الاستلام.", "Receiving was interrupted."), false)
                }
            }
        }
        client(app).requestConnection(myName(), endpointId, object : ConnectionLifecycleCallback() {
            override fun onConnectionInitiated(id: String, info: ConnectionInfo) { client(app).acceptConnection(id, payloads) }
            override fun onConnectionResult(id: String, r: ConnectionResolution) {
                if (r.status.statusCode != ConnectionsStatusCodes.STATUS_OK) _state.value = State.Done(tr("اتصال برقرار نشد.", "تعذّر الاتصال.", "Could not connect."), false)
            }
            override fun onDisconnected(id: String) {}
        })
    }

    /** Copies the received file into our cache and runs every check before offering to install. */
    private fun finish(c: Context, h: JSONObject) {
        val f = incomingFile ?: run { _state.value = State.Done(tr("فایل دریافت نشد.", "لم يُستلم الملف.", "The file did not arrive."), false); return }
        val out = File(File(c.cacheDir, "share").apply { mkdirs() }, "received.apk")
        runCatching {
            f.asParcelFileDescriptor()?.let { pfd -> android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { i -> out.outputStream().use { o -> i.copyTo(o, 128 * 1024) } } }
        }
        val reason = verify(c, out, h)
        _state.value = if (reason == null) State.Done(tr("فایل سالم و با امضای همین برنامه است.", "الملف سليم وموقَّع بتوقيع هذا التطبيق.", "The file is intact and signed like this app."), true, out, h.optString("vn"))
        else { out.delete(); State.Done(reason, false) }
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
