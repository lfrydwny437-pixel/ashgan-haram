package ir.ashganharam.app.mesh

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
            "بلوتوث یا Wi‑Fi گوشی آمادهٔ کار نبود (معمولاً وقتی بلوتوث خاموش است، تازه روشن شده یا گوشی در حالت هواپیما است). " +
                "بلوتوث را روشن کنید؛ برنامه خودش چند بار دوباره تلاش می‌کند."
        ConnectionsStatusCodes.STATUS_ALREADY_HAVE_ACTIVE_STRATEGY, ConnectionsStatusCodes.STATUS_OUT_OF_ORDER_API_CALL ->
            "راه‌اندازی قبلی هنوز تمام نشده بود؛ دوباره راه‌اندازی می‌شود."
        ConnectionsStatusCodes.STATUS_ERROR -> "سرویس شبکهٔ نزدیک گوشی خطا داد؛ دوباره تلاش می‌شود."
        ConnectionsStatusCodes.STATUS_NETWORK_NOT_CONNECTED -> "Wi‑Fi در دسترس نیست؛ از بلوتوث استفاده می‌شود."
        8030, 8031, 8032, 8033, 8034, 8035, 8036, 8037, 8038, 8039 ->
            "یکی از مجوزهای «دستگاه‌های نزدیک» یا «موقعیت» داده نشده است. از تنظیمات برنامه آن را فعال کنید."
        null -> "خطای ناشناخته در شبکهٔ آفلاین."
        else -> "شبکهٔ آفلاین فعلاً راه نیفتاد؛ دوباره تلاش می‌شود."
    }

    fun retryable(code: Int?): Boolean = code !in setOf(8030, 8031, 8032, 8033, 8034, 8035, 8036, 8037, 8038, 8039)
}
