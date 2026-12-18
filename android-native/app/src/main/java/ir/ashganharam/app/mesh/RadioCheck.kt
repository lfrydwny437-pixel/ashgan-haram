package ir.ashganharam.app.mesh

import ir.ashganharam.app.core.i18n.tr

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes

data class RadioStatus(
    val bluetoothSupported: Boolean,
    val bluetoothOn: Boolean,
    val wifiOn: Boolean,
    val locationOn: Boolean,
) {
    /** Android 11 and older need system location turned on for Bluetooth/Wi-Fi scanning. */
    val locationRequired: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val blocking: Boolean get() = !bluetoothOn || (locationRequired && !locationOn)
}

/** Radio pre-flight checks, the system screens that fix them, and Persian text for Nearby error codes. */
object RadioCheck {
    fun status(c: Context): RadioStatus {
        val bt = runCatching { (c.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter }.getOrNull()
        val btOn = runCatching { bt?.isEnabled == true }.getOrDefault(false)
        val wifiOn = runCatching { (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled }.getOrDefault(false)
        val locOn = runCatching { LocationManagerCompat.isLocationEnabled(c.getSystemService(Context.LOCATION_SERVICE) as LocationManager) }.getOrDefault(false)
        return RadioStatus(bt != null, btOn, wifiOn, locOn)
    }

    fun bluetoothEnableIntent() = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
    fun bluetoothSettingsIntent() = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    fun wifiIntent(): Intent = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
    fun locationIntent() = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)

    /** Friendly Persian text for a Nearby Connections status code. The raw code is shown separately, small. */
    fun friendly(code: Int?): String = when (code) {
        ConnectionsStatusCodes.STATUS_RADIO_ERROR ->
            tr("بلوتوث یا Wi‑Fi گوشی آمادهٔ کار نبود (معمولاً وقتی بلوتوث خاموش است، تازه روشن شده یا گوشی در حالت هواپیما است). ", "البلوتوث أو الواي فاي لم يكن جاهزًا (غالبًا عندما يكون البلوتوث مطفأً أو شُغّل للتو أو الهاتف في وضع الطيران). ", "Bluetooth or Wi-Fi was not ready (usually when Bluetooth is off, just turned on, or the phone is in airplane mode). ") +
                tr("بلوتوث را روشن کنید؛ برنامه خودش چند بار دوباره تلاش می‌کند.", "شغّل البلوتوث؛ سيعيد التطبيق المحاولة تلقائيًا.", "Turn on Bluetooth; the app retries by itself.")
        ConnectionsStatusCodes.STATUS_ALREADY_HAVE_ACTIVE_STRATEGY, ConnectionsStatusCodes.STATUS_OUT_OF_ORDER_API_CALL ->
            tr("راه‌اندازی قبلی هنوز تمام نشده بود؛ دوباره راه‌اندازی می‌شود.", "التشغيل السابق لم ينتهِ بعد؛ تُعاد التهيئة.", "The previous start had not finished; restarting.")
        ConnectionsStatusCodes.STATUS_ERROR -> tr("سرویس شبکهٔ نزدیک گوشی خطا داد؛ دوباره تلاش می‌شود.", "أعطت خدمة الشبكة القريبة خطأً؛ تُعاد المحاولة.", "The phone's nearby service reported an error; retrying.")
        ConnectionsStatusCodes.STATUS_NETWORK_NOT_CONNECTED -> tr("Wi‑Fi در دسترس نیست؛ از بلوتوث استفاده می‌شود.", "الواي فاي غير متاح؛ يُستخدم البلوتوث.", "Wi-Fi is not available; using Bluetooth.")
        8030, 8031, 8032, 8033, 8034, 8035, 8036, 8037, 8038, 8039 ->
            tr("یکی از مجوزهای «دستگاه‌های نزدیک» یا «موقعیت» داده نشده است. از تنظیمات برنامه آن را فعال کنید.", "أحد أذونات «الأجهزة القريبة» أو «الموقع» غير ممنوح. فعّله من إعدادات التطبيق.", "A «Nearby devices» or «Location» permission is missing. Enable it in the app settings.")
        null -> tr("خطای ناشناخته در شبکهٔ آفلاین.", "خطأ غير معروف في الشبكة دون إنترنت.", "Unknown error in the offline network.")
        else -> tr("شبکهٔ آفلاین فعلاً راه نیفتاد؛ دوباره تلاش می‌شود.", "لم تبدأ الشبكة دون إنترنت بعد؛ تُعاد المحاولة.", "The offline network did not start yet; retrying.")
    }

    fun retryable(code: Int?): Boolean = code !in setOf(8030, 8031, 8032, 8033, 8034, 8035, 8036, 8037, 8038, 8039)
}
