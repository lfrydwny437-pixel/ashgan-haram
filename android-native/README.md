# عاشقان حرم — اپ اندروید بومی (Compose v1، مرحلهٔ ۱)

Kotlin + Jetpack Compose (Material 3), package `ir.ashganharam.app`, minSdk 24, compileSdk 36, targetSdk 35.
Fully offline: no backend, no login, no API keys, no paid services. Branch: `app/compose-v1`.

## Build
```
cd android-native
./gradlew assembleDebug        # JDK 17 + Android SDK (platform 36)
```
CI: `.github/workflows/android-apk.yml` runs the unit tests and builds on every push to `app/compose-v1` (and manual dispatch).
`ashgan-haram-debug.apk` on the prerelease `v1-preview` is now the **preview** build type (R8 + resource shrinking, not debuggable,
signed with the shared debug key, versionCode = run number × 100); `ashgan-haram-debug-unminified.apk` is the plain debug build and
`update.json` the auto-update manifest. Unit tests: `./gradlew testDebugUnitTest`. Full change log and status: `DIAGNOSTIC_REPORT_FA.md`.
The debug key `app/debug-shared.keystore` is a public, non-secret debug key (password `android`) so each preview
installs over the previous one. Never use it for a store release.

## What is in stage 1
| Area | State |
|---|---|
| Loading screen | Real progress: copies the 15 MB map to internal storage (byte progress), writes the style, parses services, verifies the Quran (6,236 verses vs Tanzil structure), opens the mesh DB. Auto-enters when done. No login, no timer. |
| Home | Shrine photo carousel (auto-advance, off with reduce-motion), «السلام علیک یا اباعبدالله الحسین», «شروع زیارت» (shared-element hero), 10 tiles with Fluent 3D icons + موکب‌ها / پیام آفلاین, mesh status and nearby-SOS banner, bottom nav (خانه، نقشه، خدمات، قرآن، پروفایل). |
| Map | MapLibre Native 11.13.5, local MBTiles + VersaTiles eclipse style, local glyphs/sprites, no network. Shrine pins, 4,691 OSM service points (labelled «OSM، تأییدنشده»), category filters, tap for details + save, my-location (permission on tap). See `MAP_DATA.md`. |
| Services | Categories from `assets/data/service-categories.json` with real OSM counts; lists sorted by distance when a location is known. |
| Mawkibs | Honest empty state — `mawkib-catalog.json` has no verified records. |
| Quran | All 114 surahs, Tanzil Uthmani text verbatim, search, attribution. No Persian translation bundled yet. |
| Ziyarat-nameh | Not bundled (no licensed edition yet) — said plainly. Adhkar (Arabic + English, MIT) and 99 Names (Apache-2.0) are shown. |
| Routes | Straight-line distance/bearing only (no walking graph yet), clearly labelled. |
| Gallery / Saved / Essentials | Credited Commons photos; saved places and an editable checklist stored on the device. |
| Settings / About | Text size, reduce motion, ASMAN STUDIO team, licences. |
| Offline mesh | Google Nearby Connections, `Strategy.P2P_CLUSTER`, auto-connect (no pairing), signed envelopes (EC P-256 in Android Keystore) following `assets/data/offline-message-envelope-v1.schema.json`, Room store-and-forward queue, message-ID de-dup + seen table, TTL (chat 6 h, SOS 2 h), hop limit (chat 4, SOS 8), quota 500, sync of the queue to every newly connected phone, relay to other neighbours. Statuses: «در صف» vs «تحویل به N گوشی» (counted from Nearby transfer SUCCESS); never «رسید/دیده شد». |
| SOS | Consent screen (unencrypted broadcast warning, location toggle, landmark), broadcast over the mesh, cancel, received-SOS list with map link, Iraq emergency numbers (911 / 122 / 104 / 115, dial pad only), banner that it does not replace emergency services. |

## Known limits (not done in stage 1)
- Mesh has **not been tested on real devices**; it needs a 2-phone (direct) and 3-phone (relay) test.
- Mesh runs only while the app is open (no foreground service yet); needs Google Play services.
- Public channel is unencrypted by design and the UI says so; private E2E messages to verified contacts are a later stage.
- No walking-route graph, no Persian Quran translation, no ziyarat texts, no verified mawkib data.
