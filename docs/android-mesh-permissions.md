# Android radio permissions and background constraints — offline mesh

## Goal
Automatic nearby peer discovery and store-and-forward without repeatedly opening Android Bluetooth settings to pair every participant. This does **not** mean permissions can be skipped or that Android guarantees a permanently running radio service.

## Permission approach

### Android 12+ (API 31+)
- Declare/request `BLUETOOTH_SCAN` for discovering peers.
- Declare/request `BLUETOOTH_ADVERTISE` when this device advertises itself.
- Declare/request `BLUETOOTH_CONNECT` for GATT/connection work.
- Request at runtime only when the user activates the offline communication feature.
- Do not request location merely because Bluetooth is used if the app can truthfully assert scan results are not used to derive location. If SOS/map uses GPS, request location in that separate user flow and explain why.

### Android 11 and earlier
- Legacy Bluetooth permissions are required.
- BLE scanning requires location permission on Android 11 and lower; on affected devices, Location services must also be enabled for scan results.
- Keep this separate from optional sharing of the user's actual GPS position.

### Android 13+
- Explain notification permission and ongoing foreground notification if persistent mesh mode is enabled.
- If notification permission is denied, clearly explain how the user can inspect or stop the ongoing mesh session.

### Android 14+
- Foreground services must declare the correct service type and prerequisites. For Bluetooth connection/communication use the connected-device type where applicable, after checking the exact service behavior and platform requirements.
- Do not use a location foreground service unless the service actually obtains location and the user has granted the relevant permissions.

### Background operation
- Android may restrict starting foreground services from the background.
- A BLE connection can close if the app process is killed.
- Foreground service, WorkManager, PendingIntent scan patterns and Companion Device Manager each have different trade-offs; choose based on the actual API and target device.
- Starting mesh from an explicit user action while the app is visible is the safe default. Do not promise auto-start or uninterrupted background relaying after force-stop, reboot, OEM task-kill, permission revocation, or battery saver.
- Exemption from battery optimization is optional and must be explained; do not force the user to disable power saving for all app usage.

## UX requirements
- One clear switch: «ارتباط آفلاین نزدیک» / «خاموش».
- On first enable: show one permission explainer and request only needed permissions.
- After setup, automatically discover peers while enabled; no system Bluetooth pairing screen for every phone.
- Ongoing status: Mesh active, paused (battery saver), Bluetooth off, permission missing, no peer nearby, peer count, last sync time.
- A permanent notification is expected while continuous foreground mode is active; include a stop action.
- Make radio activity user-controlled and show battery-saving mode.
- No access to contacts/SMS/call logs is needed for mesh; contacts are added using a one-time QR/fingerprint verification.

## Official Android references reviewed 2026-11-28
- Bluetooth permissions: https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- Background BLE communication: https://developer.android.com/develop/connectivity/bluetooth/ble/background
- Foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
- Background foreground-service start restrictions: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start

## Acceptance tests
- User can enable/disable Mesh without manually pairing with each peer.
- Permission denied or Bluetooth off yields explicit paused state, never fake active status.
- Background service follows Android target-SDK requirements and has a user-visible notification.
- Validate on several physical phones and vendor ROMs, including Redmi/Xiaomi power management.
- Force-stop, process death, reboot and battery saver tests must not claim guaranteed availability.


## Optional transport adapters

### Preferred: native BLE mesh
The primary design reference is Zemzeme's BLE advertising/scanning + GATT mesh. No system Bluetooth pairing is performed for each message. The user grants nearby permissions once when enabling the feature and adds recipients through an in-app QR/fingerprint trust flow.

### Google Nearby Connections (optional)
- Uses Bluetooth/BLE/Wi-Fi internally and can exchange data peer-to-peer without internet.
- Requires Google Play services and the version-appropriate runtime permissions.
- The API requires both sides to accept the first connection; the app may automatically accept only a cryptographically verified, previously trusted group member.
- Its sendPayload success means accepted by the Nearby stack, not recipient delivery. Keep the app-level signed recipient receipt.
- Not a multi-hop store-and-forward protocol by itself.

### Wi-Fi Aware (optional)
- Android 8/API 26+, but check FEATURE_WIFI_AWARE and isAvailable() at runtime; support varies by device/OEM.
- Android 13+ uses NEARBY_WIFI_DEVICES as applicable. Do not assume all Redmi/low-end devices support this feature.
- Provides direct peer connections; app-level relay remains required.
