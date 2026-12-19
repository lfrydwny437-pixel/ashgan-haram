package ir.ashganharam.app.mesh

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import ir.ashganharam.app.core.mesh2.BeaconCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Connectionless BLE side-channel (roadmap §3.9): works without Google Play services and when Nearby is stuck or off
 * (battery tier D).
 *
 *  - SOS beacon: legacy 31-byte advertisement with [BeaconCodec] service data (every BLE phone from API 21 can scan it;
 *    advertising needs `isMultipleAdvertisementSupported`). On API 26+ with LE Coded PHY hardware, a second, long-range
 *    extended advertising set carries the same data (≈2–4× range).
 *  - Scanning: low-power scan windows with a service-UUID filter. Sightings are UNVERIFIED (a beacon has no room
 *    for a signature) and are shown as such until the signed SOS arrives over the mesh.
 */
class BleSos(private val context: Context) {
    data class Sighting(val shortId: Int, val sos: Boolean, val lat: Double?, val lon: Double?, val rssi: Int, val atMs: Long, val coded: Boolean, val presence: Boolean = false)

    data class Caps(val bleAvailable: Boolean, val canAdvertise: Boolean, val extended: Boolean, val coded: Boolean)

    companion object {
        private const val TAG = "AshganBle"
        val UUID: ParcelUuid = ParcelUuid(java.util.UUID.fromString(String.format("0000%04x-0000-1000-8000-00805f9b34fb", BeaconCodec.UUID16)))
        const val SIGHTING_TTL_MS = 10L * 60 * 1000
    }

    private val adapter: BluetoothAdapter? get() = runCatching { (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter }.getOrNull()
    private val _sightings = MutableStateFlow<List<Sighting>>(emptyList())
    private val _presence = MutableStateFlow<List<Sighting>>(emptyList())
    /** Caravan presence tokens heard in the last minute (radar, feature 16). */
    val presence: StateFlow<List<Sighting>> = _presence
    @Volatile private var presenceOn = false
    private val presenceCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) { presenceOn = true }
        override fun onStartFailure(errorCode: Int) { presenceOn = false }
    }
    private var presencePayload: ByteArray? = null

    /** Advertises my rotating caravan token so members can find me with the hot/cold radar. */
    @SuppressLint("MissingPermission")
    fun startPresence(token: Int) {
        val payload = BeaconCodec.encode(BeaconCodec.Beacon(false, token, null, null, 0, presence = true))
        if (presenceOn && presencePayload?.contentEquals(payload) == true) return
        stopPresence()
        val a = adapter ?: return
        if (!a.isEnabled || !canAdvertisePerm()) return
        val adv = runCatching { a.bluetoothLeAdvertiser }.getOrNull() ?: return
        presencePayload = payload
        val data = AdvertiseData.Builder().setIncludeDeviceName(false).addServiceUuid(UUID).addServiceData(UUID, payload).build()
        val st = AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(false).setTimeout(0).build()
        runCatching { adv.startAdvertising(st, data, presenceCallback) }
    }

    @SuppressLint("MissingPermission")
    fun stopPresence() {
        presencePayload = null
        if (presenceOn) runCatching { adapter?.bluetoothLeAdvertiser?.stopAdvertising(presenceCallback) }
        presenceOn = false
    }
    val sightings: StateFlow<List<Sighting>> = _sightings
    @Volatile var advertising = false; private set
    @Volatile var codedActive = false; private set
    @Volatile private var scanning = false
    private var codedSet: AdvertisingSet? = null

    fun caps(): Caps {
        val a = adapter ?: return Caps(false, false, false, false)
        val ble = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val canAdv = runCatching { a.isMultipleAdvertisementSupported }.getOrDefault(false)
        val ext = Build.VERSION.SDK_INT >= 26 && runCatching { a.isLeExtendedAdvertisingSupported }.getOrDefault(false)
        val coded = Build.VERSION.SDK_INT >= 26 && runCatching { a.isLeCodedPhySupported }.getOrDefault(false)
        return Caps(ble, canAdv, ext, coded)
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    private fun canAdvertisePerm() = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_ADVERTISE)
    private fun canScanPerm() = if (Build.VERSION.SDK_INT >= 31) granted(Manifest.permission.BLUETOOTH_SCAN) else granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)

    private val advCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) { advertising = true }
        override fun onStartFailure(errorCode: Int) { advertising = false; Log.d(TAG, "adv failed $errorCode") }
    }

    private val setCallback: Any? = if (Build.VERSION.SDK_INT >= 26) object : AdvertisingSetCallback() {
        override fun onAdvertisingSetStarted(set: AdvertisingSet?, txPower: Int, status: Int) {
            codedSet = set; codedActive = status == AdvertisingSetCallback.ADVERTISE_SUCCESS
        }
        override fun onAdvertisingSetStopped(set: AdvertisingSet?) { codedActive = false; codedSet = null }
    } else null

    private var lastPayload: ByteArray? = null

    /** Starts (or refreshes) the beacon. [lowPower] = tier D. */
    @SuppressLint("MissingPermission")
    fun startBeacon(b: BeaconCodec.Beacon, lowPower: Boolean) {
        val payload = BeaconCodec.encode(b)
        if (advertising && lastPayload?.contentEquals(payload) == true) return
        stopBeacon()
        val a = adapter ?: return
        if (!a.isEnabled || !canAdvertisePerm()) return
        val adv = runCatching { a.bluetoothLeAdvertiser }.getOrNull() ?: return
        lastPayload = payload
        val data = AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false)
            .addServiceUuid(UUID).addServiceData(UUID, payload).build()
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(if (lowPower) AdvertiseSettings.ADVERTISE_MODE_LOW_POWER else AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(if (lowPower) AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM else AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(false).setTimeout(0).build()
        runCatching { adv.startAdvertising(settings, data, advCallback) }.onFailure { Log.d(TAG, "adv", it) }
        // Long range on BT 5 hardware (API 26+): an extra extended set on LE Coded PHY.
        if (Build.VERSION.SDK_INT >= 26 && caps().coded && caps().extended) runCatching {
            val p = AdvertisingSetParameters.Builder().setLegacyMode(false).setConnectable(false).setScannable(false)
                .setPrimaryPhy(BluetoothDevice.PHY_LE_CODED).setSecondaryPhy(BluetoothDevice.PHY_LE_CODED)
                .setInterval(if (lowPower) AdvertisingSetParameters.INTERVAL_HIGH else AdvertisingSetParameters.INTERVAL_MEDIUM)
                .setTxPowerLevel(AdvertisingSetParameters.TX_POWER_HIGH).build()
            adv.startAdvertisingSet(p, data, null, null, null, setCallback as AdvertisingSetCallback)
        }.onFailure { Log.d(TAG, "coded", it) }
    }

    @SuppressLint("MissingPermission")
    fun stopBeacon() {
        lastPayload = null
        val adv = runCatching { adapter?.bluetoothLeAdvertiser }.getOrNull()
        if (advertising) runCatching { adv?.stopAdvertising(advCallback) }
        if (Build.VERSION.SDK_INT >= 26 && setCallback != null) runCatching { adv?.stopAdvertisingSet(setCallback as AdvertisingSetCallback) }
        advertising = false; codedActive = false
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) { onResult(result) }
        override fun onBatchScanResults(results: MutableList<ScanResult>) { results.forEach { onResult(it) } }
        override fun onScanFailed(errorCode: Int) { scanning = false; Log.d(TAG, "scan failed $errorCode") }
    }

    private fun onResult(r: ScanResult) {
        val data = r.scanRecord?.getServiceData(UUID) ?: return
        val b = BeaconCodec.decode(data) ?: return
        val now = System.currentTimeMillis()
        val coded = Build.VERSION.SDK_INT >= 26 && runCatching { r.primaryPhy == BluetoothDevice.PHY_LE_CODED }.getOrDefault(false)
        val s = Sighting(b.sosShortId, b.sos, b.lat, b.lon, r.rssi, now, coded, b.presence)
        if (b.presence) { _presence.value = _presence.value.filter { now - it.atMs < 60_000 && it.shortId != s.shortId } + s; return }
        _sightings.value = (_sightings.value.filter { it.shortId != s.shortId && now - it.atMs < SIGHTING_TTL_MS } + s).takeLast(50)
    }

    /** Low-power scan for [durationMs] (call inside a rendezvous window). */
    @SuppressLint("MissingPermission")
    fun startScan(lowPower: Boolean) {
        if (scanning) return
        val a = adapter ?: return
        if (!a.isEnabled || !canScanPerm()) return
        val sc = runCatching { a.bluetoothLeScanner }.getOrNull() ?: return
        val filters = listOf(ScanFilter.Builder().setServiceUuid(UUID).build())
        val sb = ScanSettings.Builder().setScanMode(if (lowPower) ScanSettings.SCAN_MODE_LOW_POWER else ScanSettings.SCAN_MODE_BALANCED)
        if (Build.VERSION.SDK_INT >= 26 && caps().extended) runCatching { sb.setLegacy(false).setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED) }
        runCatching { sc.startScan(filters, sb.build(), scanCallback); scanning = true }.onFailure { Log.d(TAG, "scan", it) }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!scanning) return
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        scanning = false
    }

    fun prune(now: Long) { _sightings.value = _sightings.value.filter { now - it.atMs < SIGHTING_TTL_MS } }
    fun stopAll() { stopBeacon(); stopScan(); stopPresence() }
}

/** Walking or still, from a 2-second accelerometer sample every minute (roadmap §3.8). */
class MotionProbe(private val context: Context) {
    @Volatile var moving = false; private set
    private var lastSampleMs = 0L

    fun sampleIfDue(now: Long) {
        if (now - lastSampleMs < 60_000) return
        lastSampleMs = now
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager ?: return
        val acc = sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) ?: return
        val values = java.util.Collections.synchronizedList(ArrayList<Float>())
        val l = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                values.add(kotlin.math.sqrt(x * x + y * y + z * z))
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        runCatching {
            sm.registerListener(l, acc, android.hardware.SensorManager.SENSOR_DELAY_UI)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { sm.unregisterListener(l) }
                moving = ir.ashganharam.app.core.mesh2.Motion.isMoving(synchronized(values) { values.toList() })
            }, 2000)
        }
    }
}
