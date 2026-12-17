package ir.ashganharam.app.update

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
    private const val MAX_APK_BYTES = 250L * 1024 * 1024

    sealed interface Status {
        data object Idle : Status
        data object NotConfigured : Status
        data object Checking : Status
        data class UpToDate(val atMs: Long) : Status
        data class Downloading(val versionName: String, val fraction: Float) : Status
        data class ReadyToInstall(val versionName: String, val changelog: String) : Status
        data class Installing(val versionName: String) : Status
        data class Failed(val messageFa: String) : Status
    }

    private val _status = MutableStateFlow<Status>(Status.Idle)
    val status: StateFlow<Status> = _status

    val configured: Boolean get() = BuildConfig.UPDATE_MANIFEST_URL.startsWith("https://")

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun isEnabled(c: Context) = prefs(c).getBoolean("enabled", false)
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

    fun checkNow(c: Context) {
        if (!configured) { _status.value = Status.NotConfigured; return }
        _status.value = Status.Checking
        WorkManager.getInstance(c).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    private fun currentVersionCode(c: Context): Long {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }

    private fun apkFile(c: Context, vc: Long) = File(File(c.cacheDir, "updates").apply { mkdirs() }, "ashgan-haram-$vc.apk")

    /** Runs one full check → download → verify → install attempt. Called from the worker. */
    suspend fun runOnce(c: Context): Boolean = withContext(Dispatchers.IO) {
        if (!configured) { _status.value = Status.NotConfigured; return@withContext true }
        _status.value = Status.Checking
        val manifest = runCatching { UpdateManifest.parse(httpGetText(BuildConfig.UPDATE_MANIFEST_URL, 64 * 1024)) }.getOrElse {
            _status.value = Status.Failed("فایل اطلاعات نسخهٔ جدید خوانده نشد (اینترنت یا آدرس). بعداً دوباره تلاش می‌شود.")
            return@withContext false
        }
        if (manifest == null || manifest.packageName != c.packageName) {
            _status.value = Status.Failed("اطلاعات نسخهٔ جدید نامعتبر است."); return@withContext true
        }
        val current = currentVersionCode(c)
        if (manifest.versionCode <= current) {
            _status.value = Status.UpToDate(System.currentTimeMillis()); prefs(c).edit().putLong("last_check", System.currentTimeMillis()).apply()
            return@withContext true
        }
        notify(c, "نسخهٔ جدید عاشقان حرم: " + manifest.versionName, manifest.changelogFa.ifBlank { "در حال دریافت در پس‌زمینه..." }, null)
        val file = apkFile(c, manifest.versionCode)
        if (!(file.exists() && sha256(file).equals(manifest.sha256, true))) {
            val ok = runCatching { download(manifest.apkUrl, file, manifest.sizeBytes) { f -> _status.value = Status.Downloading(manifest.versionName, f) } }.isSuccess
            if (!ok) { _status.value = Status.Failed("دریافت فایل نسخهٔ جدید کامل نشد؛ دوباره تلاش می‌شود."); return@withContext false }
        }
        val problem = verify(c, file, manifest)
        if (problem != null) {
            file.delete()
            _status.value = Status.Failed(problem)
            notify(c, "به‌روزرسانی نصب نشد", problem, null)
            return@withContext true
        }
        _status.value = Status.ReadyToInstall(manifest.versionName, manifest.changelogFa)
        install(c, file, manifest.versionName)
        true
    }

    private fun httpGetText(url: String, limit: Int): String {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 20_000; instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json"); setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (con.responseCode !in 200..299) error("HTTP ${con.responseCode}")
            val bytes = con.inputStream.use { it.readNBytesCompat(limit) }
            return String(bytes, Charsets.UTF_8)
        } finally { con.disconnect() }
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); var total = 0
        while (true) { val n = read(buf); if (n < 0) break; total += n; if (total > limit) error("too large"); out.write(buf, 0, n) }
        return out.toByteArray()
    }

    private fun download(url: String, to: File, expectedSize: Long, onProgress: (Float) -> Unit) {
        require(url.startsWith("https://")) { "https only" }
        val tmp = File(to.parentFile, to.name + ".part")
        val con = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 20_000; readTimeout = 60_000; instanceFollowRedirects = true }
        try {
            if (con.responseCode !in 200..299) error("HTTP ${con.responseCode}")
            val total = if (expectedSize > 0) expectedSize else con.contentLengthLong
            con.inputStream.use { input -> tmp.outputStream().use { out ->
                val buf = ByteArray(128 * 1024); var done = 0L
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    done += n; if (done > MAX_APK_BYTES) error("too large")
                    out.write(buf, 0, n)
                    if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            } }
        } finally { con.disconnect() }
        to.delete(); check(tmp.renameTo(to))
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { val b = ByteArray(128 * 1024); while (true) { val n = it.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun signerDigests(pi: PackageInfo?): Set<String> {
        if (pi == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) pi.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        else pi.signatures
        return sigs.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun packageInfoFlags() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    /** Null when the downloaded APK is safe to install over this app; otherwise a Persian reason. */
    fun verify(c: Context, apk: File, m: UpdateManifest): String? {
        if (!sha256(apk).equals(m.sha256, ignoreCase = true)) return "فایل دریافت‌شده با اثر انگشت (SHA-256) اعلام‌شده یکی نیست؛ نصب نشد."
        val archive = c.packageManager.getPackageArchiveInfo(apk.absolutePath, packageInfoFlags()) ?: return "فایل دریافت‌شده یک برنامهٔ اندروید معتبر نیست."
        if (archive.packageName != c.packageName) return "فایل دریافت‌شده متعلق به برنامهٔ دیگری است."
        val vc = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else @Suppress("DEPRECATION") archive.versionCode.toLong()
        if (vc != m.versionCode || vc <= currentVersionCode(c)) return "شمارهٔ نسخهٔ فایل با اطلاعات اعلام‌شده نمی‌خواند."
        val installed = signerDigests(c.packageManager.getPackageInfo(c.packageName, packageInfoFlags()))
        val incoming = signerDigests(archive)
        if (incoming.isEmpty() || installed.intersect(incoming).isEmpty()) return "امضای فایل با امضای برنامهٔ نصب‌شده یکی نیست؛ نصب نشد."
        if (m.signerSha256 != null && m.signerSha256.lowercase() !in incoming) return "امضای فایل با امضای اعلام‌شده در فهرست نسخه یکی نیست."
        return null
    }

    fun canInstall(c: Context) = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()
    fun installPermissionIntent(c: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.packageName))

    /** Streams the APK into a PackageInstaller session. On Android 12+ asks for no user action (Android decides). */
    fun install(c: Context, apk: File, versionName: String) {
        if (!canInstall(c)) {
            val pi = PendingIntent.getActivity(c, 2, installPermissionIntent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            notify(c, "برای نصب نسخهٔ $versionName اجازه لازم است", "یک بار «نصب برنامه‌های ناشناس» را برای عاشقان حرم روشن کنید؛ سپس «بررسی الان» را بزنید.", pi)
            _status.value = Status.Failed("اجازهٔ «نصب برنامه‌های ناشناس» برای این برنامه داده نشده است.")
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
                notify(c, "نسخهٔ $vn آماده است", "برای نصب بزنید (یک لمس).", pi)
                runCatching { c.startActivity(confirm) }   // works when the app is in front; otherwise the notification remains
                _status.value = Status.ReadyToInstall(vn, "")
            }
            PackageInstaller.STATUS_SUCCESS -> { notify(c, "عاشقان حرم به‌روز شد", "نسخهٔ $vn نصب شد.", null); _status.value = Status.UpToDate(System.currentTimeMillis()) }
            else -> {
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                notify(c, "نصب نسخهٔ $vn انجام نشد", "دوباره «بررسی الان» را بزنید. ($status ${msg.take(60)})", null)
                _status.value = Status.Failed("نصب انجام نشد (کد $status).")
            }
        }
    }

    private fun notify(c: Context, title: String, text: String, pi: PendingIntent?) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "به‌روزرسانی برنامه", NotificationManager.IMPORTANCE_DEFAULT))
        val launch = pi ?: c.packageManager.getLaunchIntentForPackage(c.packageName)?.let { PendingIntent.getActivity(c, 1, it, PendingIntent.FLAG_IMMUTABLE) }
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.mipmap.ic_launcher).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(launch).build()
        runCatching { NotificationManagerCompat.from(c).notify(NOTIF_ID, n) }
    }
}

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = if (UpdateManager.runOnce(applicationContext)) Result.success()
        else if (runAttemptCount < 3) Result.retry() else Result.failure()
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = UpdateManager.onInstallStatus(c, i)
}
