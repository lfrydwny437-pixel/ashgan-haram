package ir.ashganharam.app.update

import ir.ashganharam.app.core.i18n.tr

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ir.ashganharam.app.BuildConfig
import ir.ashganharam.app.R
import ir.ashganharam.app.core.update.UpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Auto-update: check a public JSON manifest, download the APK in the background, verify SHA-256, package name,
 * version and signing certificate against the installed app, then install with a PackageInstaller session.
 * The manifest URL is a build constant (BuildConfig.UPDATE_MANIFEST_URL); no token is ever embedded.
 */
object UpdateManager {
    private const val PREFS = "ashgan_update"
    private const val CHANNEL = "updates"
    private const val WORK_PERIODIC = "ashgan-update-periodic"
    private const val WORK_NOW = "ashgan-update-now"
    private const val NOTIF_ID = 4101
    private const val NOTIF_PROGRESS_ID = 4102
    private const val MAX_APK_BYTES = 450L * 1024 * 1024
    private const val WORK_DOWNLOAD = "ashgan-update-download"
    const val KEY_ALLOW_METERED = "allow_metered"


    sealed interface Status {
        data object Idle : Status
        data object NotConfigured : Status
        data object Checking : Status
        data class UpToDate(val atMs: Long) : Status
        data class Downloading(val versionName: String, val fraction: Float) : Status
        data class ReadyToInstall(val versionName: String, val changelog: String) : Status
        data class Installing(val versionName: String) : Status
        data class Failed(val messageFa: String) : Status
        /** The release host answered 404: the repository is not public yet (or the first release is not out). */
        data object SourceNotPublic : Status
        /** A new version exists; it downloads on Wi-Fi (the user chose "Wi-Fi only"). */
        data class WaitingForWifi(val versionName: String, val sizeBytes: Long) : Status
    }

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status

    val configured: Boolean get() = BuildConfig.UPDATE_MANIFEST_URL.startsWith("https://")

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** On by default since v1.3 (the update source is configured); the user can turn it off. */
    fun isEnabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun lastCheck(c: Context) = prefs(c).getLong("last_check", 0)
    fun wifiOnly(c: Context) = prefs(c).getBoolean("wifi_only", true)

    fun setEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("enabled", on).apply(); schedule(c) }
    fun setWifiOnly(c: Context, on: Boolean) { prefs(c).edit().putBoolean("wifi_only", on).apply(); schedule(c) }

    private fun constraints(c: Context) = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly(c)) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresStorageNotLow(true).build()

    /** (Re)schedules the 12-hourly check, or cancels it when the switch is off. */
    fun schedule(c: Context) {
        val wm = WorkManager.getInstance(c)
        if (!isEnabled(c) || !configured) { wm.cancelUniqueWork(WORK_PERIODIC); return }
        wm.enqueueUniquePeriodicWork(WORK_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS).setConstraints(constraints(c)).build())
    }

    /** Manual "check now" (any network). [allowMetered] = the user tapped "download now" on mobile data. */
    fun checkNow(c: Context, allowMetered: Boolean = false) {
        if (!configured) { _status.value = Status.NotConfigured; return }
        _status.value = Status.Checking
        WorkManager.getInstance(c).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpdateWorker>().setInputData(androidx.work.workDataOf(KEY_ALLOW_METERED to allowMetered))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    /** Called when the phone gets internet (and at app start): a quiet check when the last one is older than 6 h. */
    fun onInternet(c: Context) {
        if (!configured || !isEnabled(c)) return
        if (System.currentTimeMillis() - lastCheck(c) < 6L * 60 * 60 * 1000) return
        WorkManager.getInstance(c).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    @Volatile private var netRegistered = false
    /** Watches connectivity so a check runs as soon as internet appears (no polling while offline). */
    fun watchConnectivity(c: Context) {
        if (netRegistered || !configured) return
        val app = c.applicationContext
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val req = android.net.NetworkRequest.Builder().addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        runCatching {
            cm.registerNetworkCallback(req, object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) { onInternet(app) }
            })
            netRegistered = true
        }
    }

    private fun isMetered(c: Context): Boolean {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        return runCatching { cm.isActiveNetworkMetered }.getOrDefault(true)
    }

    fun currentVersionCode(c: Context): Long {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }

    private fun apkFile(c: Context, vc: Long, abi: String) = File(File(c.cacheDir, "updates").apply { mkdirs() }, "ashgan-haram-$vc-$abi.apk")

    /** Removes downloads of other versions (keeps a partial download of the wanted file so it can resume). */
    private fun cleanOld(c: Context, keep: File) {
        File(c.cacheDir, "updates").listFiles()?.forEach { f -> if (f.name != keep.name && f.name != keep.name + ".part") f.delete() }
    }

    /** Runs one full check → download → verify → install attempt. Called from the worker. */
    suspend fun runOnce(c: Context, allowMetered: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!configured) { _status.value = Status.NotConfigured; return@withContext true }
        _status.value = Status.Checking
        val text = try { httpGetText(BuildConfig.UPDATE_MANIFEST_URL, 64 * 1024) } catch (e: HttpStatus) {
            if (e.code == 404) { _status.value = Status.SourceNotPublic; prefs(c).edit().putLong("last_check", System.currentTimeMillis()).apply(); return@withContext true }
            _status.value = Status.Failed(readFailText()); return@withContext false
        } catch (e: Exception) { _status.value = Status.Failed(readFailText()); return@withContext false }
        val manifest = UpdateManifest.parse(text)
        if (manifest == null || manifest.packageName != c.packageName) {
            _status.value = Status.Failed(tr("اطلاعات نسخهٔ جدید نامعتبر است.", "معلومات الإصدار الجديد غير صالحة.", "The new version's information is invalid.")); return@withContext true
        }
        prefs(c).edit().putLong("last_check", System.currentTimeMillis()).apply()
        val current = currentVersionCode(c)
        if (manifest.versionCode <= current) { _status.value = Status.UpToDate(System.currentTimeMillis()); return@withContext true }
        if (manifest.minSdk > Build.VERSION.SDK_INT) {
            _status.value = Status.Failed(tr("نسخهٔ جدید به اندروید جدیدتری نیاز دارد؛ این گوشی روی نسخهٔ فعلی می‌ماند.", "الإصدار الجديد يحتاج أندرويد أحدث؛ يبقى هذا الهاتف على الإصدار الحالي.", "The new version needs a newer Android; this phone stays on the current version."))
            return@withContext true
        }
        val pick = manifest.pick(Build.SUPPORTED_ABIS.orEmpty().toList())
        val log = manifest.changelogFor(ir.ashganharam.app.core.i18n.I18n.lang.tag)
        val file = apkFile(c, manifest.versionCode, pick.abi)
        cleanOld(c, file)
        val have = file.exists() && sha256(file).equals(pick.sha256, true)
        if (!have && wifiOnly(c) && !allowMetered && isMetered(c)) {
            _status.value = Status.WaitingForWifi(manifest.versionName, pick.sizeBytes)
            if (prefs(c).getLong("told_wifi", 0) != manifest.versionCode) {
                prefs(c).edit().putLong("told_wifi", manifest.versionCode).apply()
                notify(c, tr("نسخهٔ جدید عاشقان حرم: ", "إصدار جديد من عشّاق الحرم: ", "New Ashgan Haram version: ") + manifest.versionName,
                    tr("با اتصال به Wi‑Fi خودکار دریافت می‌شود (", "سيُنزَّل تلقائيًا عند الاتصال بالواي فاي (", "Downloads automatically on Wi-Fi (") + mb(pick.sizeBytes) + "). " + log, null)
            }
            WorkManager.getInstance(c).enqueueUniqueWork(WORK_DOWNLOAD, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresStorageNotLow(true).build()).build())
            return@withContext true
        }
        if (!have) {
            notify(c, tr("نسخهٔ جدید عاشقان حرم: ", "إصدار جديد من عشّاق الحرم: ", "New Ashgan Haram version: ") + manifest.versionName,
                log.ifBlank { tr("در حال دریافت در پس‌زمینه...", "جارٍ التنزيل في الخلفية...", "Downloading in the background...") }, null)
            var lastPct = -1
            val ok = runCatching {
                download(pick.url, file, pick.sizeBytes) { f ->
                    _status.value = Status.Downloading(manifest.versionName, f)
                    val pct = (f * 100).toInt()
                    if (pct != lastPct && pct % 2 == 0) { lastPct = pct; progress(c, manifest.versionName, pct) }
                }
            }.isSuccess
            cancelProgress(c)
            if (!ok) {
                _status.value = Status.Failed(tr("دریافت فایل نسخهٔ جدید کامل نشد؛ بعداً از همان‌جا ادامه می‌دهد.", "لم يكتمل تنزيل ملف الإصدار الجديد؛ سيُستأنف لاحقًا من حيث توقف.", "The download did not finish; it will resume later where it stopped."))
                return@withContext false
            }
        }
        val problem = verify(c, file, manifest, pick.sha256)
        if (problem != null) {
            file.delete()
            _status.value = Status.Failed(problem)
            notify(c, tr("به‌روزرسانی نصب نشد", "لم يُثبَّت التحديث", "Update not installed"), problem, null)
            return@withContext true
        }
        _status.value = Status.ReadyToInstall(manifest.versionName, log)
        install(c, file, manifest.versionName)
        true
    }

    private fun readFailText() = tr("فایل اطلاعات نسخهٔ جدید خوانده نشد (اینترنت یا آدرس). بعداً دوباره تلاش می‌شود.", "تعذّرت قراءة ملف معلومات الإصدار الجديد (الإنترنت أو العنوان). سيُعاد المحاولة لاحقًا.", "Could not read the new version's info file (internet or address). Will try again later.")

    fun mb(bytes: Long): String = if (bytes <= 0) "?" else String.format(java.util.Locale.US, "%.0f MB", bytes / 1048576.0)

    private class HttpStatus(val code: Int) : Exception("HTTP $code")

    private fun httpGetText(url: String, limit: Int): String {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000; instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json"); setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (con.responseCode !in 200..299) throw HttpStatus(con.responseCode)
            val bytes = con.inputStream.use { it.readNBytesCompat(limit) }
            return String(bytes, Charsets.UTF_8)
        } finally { con.disconnect() }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var total = 0
        while (true) { val n = read(buf); if (n < 0) break; total += n; if (total > limit) error("too large"); out.write(buf, 0, n) }
        return out.toByteArray()
    }

    /** Resumable download (HTTP Range) into "<file>.part", renamed when complete. */
    private fun download(url: String, to: File, expectedSize: Long, onProgress: (Float) -> Unit) {
        require(url.startsWith("https://")) { "https only" }
        val tmp = File(to.parentFile, to.name + ".part")
        var start = if (tmp.exists()) tmp.length() else 0L
        if (expectedSize > 0 && start >= expectedSize) { tmp.delete(); start = 0 }
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 60_000; instanceFollowRedirects = true
            if (start > 0) setRequestProperty("Range", "bytes=$start-")
        }
        try {
            val code = con.responseCode
            if (code !in 200..299) error("HTTP $code")
            val append = code == 206 && start > 0
            if (!append) start = 0
            val len = con.contentLength.toLong()
            val total = if (expectedSize > 0) expectedSize else if (len > 0) start + len else -1L
            con.inputStream.use { input ->
                java.io.FileOutputStream(tmp, append).use { out ->
                    val buf = ByteArray(128 * 1024); var done = start
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        done += n; if (done > MAX_APK_BYTES) error("too large")
                        out.write(buf, 0, n)
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        } finally { con.disconnect() }
        to.delete(); check(tmp.renameTo(to))
    }

    private fun progress(c: Context, versionName: String, pct: Int) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(c)
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_mesh)
            .setContentTitle(tr("دریافت نسخهٔ ", "تنزيل الإصدار ", "Downloading version ") + versionName)
            .setContentText("$pct%").setProgress(100, pct, false).setOngoing(true).setOnlyAlertOnce(true).setSilent(true).build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_PROGRESS_ID, n) }
    }

    private fun cancelProgress(c: Context) { runCatching { NotificationManagerCompat.from(c).cancel(NOTIF_PROGRESS_ID) } }

    private fun ensureChannel(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("به‌روزرسانی برنامه", "تحديث التطبيق", "App update"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { val b = ByteArray(128 * 1024); while (true) { val n = it.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    fun signerDigests(pi: PackageInfo?): Set<String> {
        if (pi == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) pi.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        else pi.signatures
        return sigs.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    @Suppress("DEPRECATION")
    fun packageInfoFlags() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    /** Null when the downloaded APK is safe to install over this app; otherwise a Persian reason. */
    fun verify(c: Context, apk: File, m: UpdateManifest, expectedSha: String = m.sha256): String? {
        if (!sha256(apk).equals(expectedSha, ignoreCase = true)) return tr("فایل دریافت‌شده با اثر انگشت (SHA-256) اعلام‌شده یکی نیست؛ نصب نشد.", "بصمة الملف المستلم (SHA-256) لا تطابق المعلنة؛ لم يُثبَّت.", "The received file's SHA-256 does not match the announced one; not installed.")
        val archive = c.packageManager.getPackageArchiveInfo(apk.absolutePath, packageInfoFlags()) ?: return tr("فایل دریافت‌شده یک برنامهٔ اندروید معتبر نیست.", "الملف المستلم ليس تطبيق أندرويد صالحًا.", "The received file is not a valid Android app.")
        if (archive.packageName != c.packageName) return tr("فایل دریافت‌شده متعلق به برنامهٔ دیگری است.", "الملف المستلم يخص تطبيقًا آخر.", "The received file belongs to another app.")
        val vc = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else @Suppress("DEPRECATION") archive.versionCode.toLong()
        if (vc != m.versionCode || vc <= currentVersionCode(c)) return tr("شمارهٔ نسخهٔ فایل با اطلاعات اعلام‌شده نمی‌خواند.", "رقم إصدار الملف لا يطابق المعلومات المعلنة.", "The file's version number does not match the announced information.")
        val installed = signerDigests(c.packageManager.getPackageInfo(c.packageName, packageInfoFlags()))
        val incoming = signerDigests(archive)
        when (ir.ashganharam.app.core.update.SignerPolicy.check(installed, incoming, m.signerSha256, m.signerLineage)) {
            ir.ashganharam.app.core.update.SignerPolicy.Result.SIGNER_CHANGED -> return tr(
                "امضای نسخه جدید عوض شده؛ برای این نسخه یک بار حذف و نصب دوباره لازم است",
                "تغيّر توقيع الإصدار الجديد؛ يلزم لهذا الإصدار حذف التطبيق وتثبيته من جديد مرة واحدة",
                "The new version's signature has changed; this version needs a one-time uninstall and reinstall")
            ir.ashganharam.app.core.update.SignerPolicy.Result.NOT_ANNOUNCED -> return tr("امضای فایل با امضای اعلام‌شده در فهرست نسخه یکی نیست.", "توقيع الملف لا يطابق التوقيع المعلن في قائمة الإصدار.", "The file's signature does not match the one announced in the version list.")
            ir.ashganharam.app.core.update.SignerPolicy.Result.OK -> Unit
        }
        return null
    }

    fun canInstall(c: Context) = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()
    fun installPermissionIntent(c: Context) =
        if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName))
        else Intent(Settings.ACTION_SECURITY_SETTINGS)

    /** Streams the APK into a PackageInstaller session. On Android 12+ asks for no user action (Android decides). */
    fun install(c: Context, apk: File, versionName: String) {
        if (!canInstall(c)) {
            val pi = PendingIntent.getActivity(c, 2, installPermissionIntent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            notify(c, tr("برای نصب نسخهٔ $versionName اجازه لازم است", "يلزم إذن لتثبيت الإصدار $versionName", "Permission needed to install version $versionName"), tr("یک بار «نصب برنامه‌های ناشناس» را برای عاشقان حرم روشن کنید؛ سپس «بررسی الان» را بزنید.", "فعّل مرة واحدة «تثبيت التطبيقات غير المعروفة» لعشّاق الحرم؛ ثم اضغط «تحقّق الآن».", "Turn on «Install unknown apps» for Ashgan Haram once, then tap «Check now»."), pi)
            _status.value = Status.Failed(tr("اجازهٔ «نصب برنامه‌های ناشناس» برای این برنامه داده نشده است.", "لم يُمنح إذن «تثبيت التطبيقات غير المعروفة» لهذا التطبيق.", "«Install unknown apps» is not allowed for this app."))
            return
        }
        _status.value = Status.Installing(versionName)
        val installer = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= 26) setInstallReason(android.content.pm.PackageManager.INSTALL_REASON_USER)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("base.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out, 128 * 1024) }; s.fsync(out) }
            val intent = Intent(c, UpdateInstallReceiver::class.java).putExtra("versionName", versionName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            s.commit(PendingIntent.getBroadcast(c, id, intent, flags).intentSender)
        }
    }

    fun onInstallStatus(c: Context, i: Intent) {
        val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val vn = i.getStringExtra("versionName").orEmpty()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else i.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val pi = PendingIntent.getActivity(c, 3, confirm, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                notify(c, tr("نسخهٔ $vn آماده است", "الإصدار $vn جاهز", "Version $vn is ready"), tr("برای نصب بزنید (یک لمس).", "اضغط للتثبيت (لمسة واحدة).", "Tap to install (one tap)."), pi)
                runCatching { c.startActivity(confirm) }   // works when the app is in front; otherwise the notification remains
                _status.value = Status.ReadyToInstall(vn, "")
            }
            PackageInstaller.STATUS_SUCCESS -> { notify(c, tr("عاشقان حرم به‌روز شد", "تم تحديث عشّاق الحرم", "Ashgan Haram was updated"), tr("نسخهٔ $vn نصب شد.", "تم تثبيت الإصدار $vn.", "Version $vn installed."), null); _status.value = Status.UpToDate(System.currentTimeMillis()) }
            else -> {
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                notify(c, tr("نصب نسخهٔ $vn انجام نشد", "لم يتم تثبيت الإصدار $vn", "Version $vn was not installed"), tr("دوباره «بررسی الان» را بزنید. ($status ${msg.take(60)})", "اضغط «تحقّق الآن» مجددًا. ($status ${msg.take(60)})", "Tap «Check now» again. ($status ${msg.take(60)})"), null)
                _status.value = Status.Failed(tr("نصب انجام نشد (کد $status).", "لم يتم التثبيت (الرمز $status).", "Install failed (code $status)."))
            }
        }
    }

    private fun notify(c: Context, title: String, text: String, pi: PendingIntent?) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(c)
        val launch = pi ?: c.packageManager.getLaunchIntentForPackage(c.packageName)?.let { PendingIntent.getActivity(c, 1, it, PendingIntent.FLAG_IMMUTABLE) }
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_mesh).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(launch).build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) }
    }
}

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = if (UpdateManager.runOnce(applicationContext, inputData.getBoolean(UpdateManager.KEY_ALLOW_METERED, false))) Result.success()
        else if (runAttemptCount < 3) Result.retry() else Result.failure()
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = UpdateManager.onInstallStatus(c, i)
}
