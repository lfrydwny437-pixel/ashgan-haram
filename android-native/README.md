# Android native implementation workspace

This directory is the native Android implementation track. It is intentionally separate from `lovable-app/` (the web/PWA demo).

## Current status
- Kotlin/Gradle source scaffold and dependency catalog are prepared here.
- This is not yet a verified Android build: the AndroidHarness workspace must open this directory with Android SDK + Gradle available.
- Do not copy web dependencies from `lovable-app/package.json` into Gradle.
- Keep the existing Lovable UI, assets, README and web source unchanged.

## First AndroidHarness action
Open/import this directory as a Gradle project. Set `ANDROID_HOME` / SDK path in the IDE if requested, install the SDK platform matching `compileSdk`, then sync Gradle. Do not change minSdk until ABI/device support is confirmed.

## Planned modules
- `:app`: Android application shell, permissions and lifecycle.
- `:core`: platform-independent domain contracts (pilgrim, caravan, mawkib, SOS, message envelope).
- `:data`: Room entities/DAOs and offline repositories.
- `:maps`: Mapsforge renderer adapter; map files are separate licensed data packs.
- `:transport`: Android BLE and Wi-Fi Direct adapters. These use Android framework APIs, not a third-party mesh SDK.

## Integration order
1. Confirm AndroidHarness can sync/build a blank app on the target device/emulator.
2. Connect existing Quran/adhkar/asma JSON assets using Android assets + Room/SQLite; do not duplicate content.
3. Add prayer calculations with the existing approved Adhan JS dependency in the web target; native target selection is a separate decision.
4. Implement offline message persistence and recipient ACK semantics before adding radio transports.
5. Add a legally sourced regional map pack only after renderer smoke test.
