# Ashgan Haram — Offline-First System Blueprint

This product must remain useful with **no internet, no SIM/cellular service, and unreliable infrastructure**. It is offline-first, not “offline-only downloads magically included”: data packages and map regions must be preloaded or transferred locally before they can be used.

## Product modules

1. **Offline core & onboarding**: explain offline mode; language, text size, accessibility; permissions requested only when feature is used; check installed package versions and offline readiness.
2. **Local data vault**: SQLite/IndexedDB-backed records, migration/versioning, encrypted private fields, export/import backup, clear-data controls; never log private profile, location, medical notes or keys.
3. **Nearby communication**: short public community announcements, opt-in private messaging, QR transfer, queued messages, nearby peer discovery, relay status. Show accurate states: queued / sent to nearby device / relayed / recipient acknowledged. Do not display “delivered” without receipt.
4. **Offline SOS**: explicit confirmation, incident category (lost, separated, medical help, assistance), optional note, consented location, time and local incident ID. Queue if no peers; retry when connection is available. Receiver can accept, decline, mark arrived, resolve; initiator can cancel. Show prominent limitation: no guarantee that anyone receives or responds; it is not emergency-service replacement.
5. **Lost/separated pilgrim workflow**: create a report, share a short QR/code, allow helper offer, reporter selects and helper confirms; cancellation/withdrawal and replacement offers; append-only status history, no automatic assignment without confirmation.
6. **Offline map packages**: locally stored map region packages with version, coverage bounds, size, attribution, checksum, source license and expiry/refresh info. Render only package coverage; clearly indicate outside coverage. No bulk scraping of public tile servers. Map downloads happen while connectivity exists or via approved local package transfer.
7. **Navigation**: local compass (sensor-dependent), Qibla bearing from offline coordinates, saved places and waypoints, distance/bearing, locally available route graph if a compatible route bundle is included. If route data is absent, never fabricate routes; fall back to compass/distance and show unavailable.
8. **Mawkib directory**: create/edit local draft profiles; name, services, capacity/availability (time-stamped), accessible facilities, contact method, location consent, photos with resized thumbnails, QR share; community profile can be shared device-to-device. “Verified” is a moderator status, not self-declared.
9. **Service & facility catalog**: water, food, rest, toilets, medical point, accessible route, shelter, charging, lost-and-found, family meeting point, transport, religious services. Offline searchable, filterable, data-source/time labels and confidence.
10. **Quran & ziyarat library**: verified Arabic text, translation with clear attribution/license, selected ziyarat texts, prayer/visit checklist; downloadable text bundles; preserve Quran text byte/character integrity and separate search normalization from display. Audio is optional predownloaded packs; provide no streaming dependency in offline mode.
11. **Prayer utilities**: prayer-time calculator with method, timezone, offline coordinates and clear method settings; compass/Qibla sensor status; local reminders scheduled on device. Explain that calculated times can differ by method/local authority.
12. **Preparedness & helpful guidance**: short, vetted, downloadable public safety and pilgrim-help cards, translated offline, source/version/date. Keep guidance conservative and clearly sourced.
13. **Local notifications**: queued SOS/response, package update reminders, reminders; notifications must not imply network delivery.
14. **Offline search**: Persian/Arabic normalization for search index only (ي/ی, ك/ک, diacritics, whitespace); never rewrite canonical Arabic Quran/quoted text.
15. **Sync & reconciliation**: event-based sync between nearby devices; stable event IDs, timestamps, signatures where available, duplicate suppression, version compatibility, bounded storage, expiry, conflict rules, user-visible provenance. Treat incoming peer data as untrusted and validate.
16. **Battery & radio**: user-controlled session, foreground notice where Android requires it, adaptive scan intervals, pause, low-power mode, transparent battery impact. Manufacturer background restrictions may interrupt.
17. **Privacy & security**: data minimization, private profile fields separated from public Mawkib info, consent-based location sharing, encryption at rest for private fields, local identity/key backup design, block/report, rate limits, spam controls, secure QR exchange. Never include secrets in repo.
18. **Compatibility & resilience**: Android permission matrix, low-RAM mode, 32-bit/64-bit compatibility only if build/runtime supports, crash recovery, storage quota, corrupted-package recovery, no-network boot, clock/time-zone changes, RTL, large font, reduced motion.
19. **Offline content import**: signed/checksummed content packages; import from QR for tiny data, nearby transfer for larger bundles, file picker for packages. Preview and verify before activation; atomic install/rollback.
20. **Mesh**: prototype and field validation only. Mesh requires participating compatible devices, radios, permissions and background availability. Internet-independent transport is not guaranteed range, delivery or rescue. Test across several physical phones and versions before calling it reliable.

## Offline data/package format

Each content bundle should include:
- manifest: package ID, semantic version, schema version, region/language, generated timestamp, source, license/attribution, coverage bounds, file list, sizes, SHA-256 hashes, optional signature, compatibility range.
- staged import → verify hashes/schema/license → user preview → atomic activate → retain previous known-good bundle → rollback on failure.
- separate packages for maps, service POIs, Quran/ziyarat, safety cards, routing graphs and language packs. Never bundle all world maps by default.

## Suggested dependency candidates (not installed or runtime-validated yet)

- Map rendering: Leaflet + React Leaflet for simple web prototype; MapLibre for vector maps after mobile performance test.
- Offline map archive: PMTiles, with lawful region data and attribution.
- Geo algorithms: Turf.js; keep lightweight pure functions for distance, bearing and search normalization.
- Browser storage: Dexie/IndexedDB; Workbox for shell and cache lifecycle.
- Schema validation: Zod (or project-native validation); strict validation on peer/import payloads.
- Offline communications: primary Android reference is the selectively audited MIT-licensed Zemzeme BLE mesh (docs/offline-messaging-architecture.md); do not import the complete app or its internet transports. Rebuild durable storage, per-recipient ACK and secure relay rather than reuse its in-memory StoreForwardManager unchanged. Nearby Connections is an optional Google Play services direct-link adapter, not the app-level multi-hop queue. Wi-Fi Aware is optional only on supported devices. DisasterMesh and ResQMesh have no verified repository licence in this review; resQ-mesh is GPL-3.0; AlertNet is MIT metadata but still needs source/security review; IgniRelay is AGPL-3.0. See docs/offline-transport-license-review.md. Do not copy code until exact files, all transitive licences, protocol/security, Android requirements and project build compatibility are audited.
- Local database: SQLite (Android) / IndexedDB (web prototype), repository abstraction and migration tests.
- Cryptography: use platform-keystore-backed, vetted primitives and audited protocol libraries; do not invent crypto or implement encryption algorithms from scratch.

## Build order

**Phase 0 — Audit:** determine actual app framework, existing dependencies, supported Android targets, and branch before adding packages.
**Phase 1 — Offline shell:** app launch, local storage, package manifest/import, offline readiness screen, no-network test.
**Phase 2 — Useful static content:** Quran/ziyarat, help cards, services catalog, saved locations, search, Qibla/prayer calculations.
**Phase 3 — Offline map:** one legally sourced small test region, PMTiles/renderer, package integrity and offline coverage tests.
**Phase 4 — Mawkib directory:** local drafts, image processing, share/import, clear privacy controls; sync when nearby.
**Phase 5 — Communication prototype:** two-device nearby text, queued delivery, transparent status, block/rate-limit.
**Phase 6 — SOS & helper workflow:** incident lifecycle and confirmations; test on multiple devices with explicit non-guarantee UI.
**Phase 7 — Mesh evaluation:** multi-hop, store-and-forward, duplicate suppression, expiry, signed event handling, power/background testing, compatibility testing, security review. No “mesh active” claim before actual radio tests.
**Phase 8 — Release readiness:** licenses, source attribution, package provenance, test matrix, offline install/launch, airplane-mode tests, storage failure, RTL, accessibility, security/privacy review.

## Required test checklist

- Cold start in airplane mode; no blank/error loop.
- Core pages, search, Quran/ziyarat, saved places and help cards available without network.
- Offline package import: valid, wrong hash, malformed, wrong version, interrupted import, rollback.
- Map displays only package coverage and attribution; no internet tile calls.
- No internet permission/request in offline-only release unless separately justified.
- Nearby messaging tested on real devices; queued and relay states honest.
- SOS is not marked delivered unless recipient acknowledgement exists; cancellation and response state reconcile after reconnect.
- Permissions denied/removed; Bluetooth off; location unavailable; notification denied.
- Battery saver, screen lock, process killed, restart and storage low.
- Incoming peer data malformed, oversized, duplicated, expired and incompatible.
- Privacy: no location/profile/medical details in logs or public defaults.
- No route, distance, live status, map coverage, Quran text or service availability fabricated.


## 21) پیام‌رسانی آفلاین آدرس‌دهی‌شده و Mesh

- مرجع Android: Zemzeme/Bitchat BLE mesh با مجوز MIT ثبت‌شده در `licenses/ZEMZEME-MIT.txt`؛ مرجع انتخابی است و هنوز وارد کد اپ نشده.
- کشف peer باید خودکار باشد؛ کاربر پس از فعال‌سازی اولیه و تأیید مجوزها، Bluetooth pairing تکراری برای هر مخاطب انجام ندهد.
- مخاطب با QR/fingerprint یک‌بار اضافه و تأیید شود. پیام خصوصی به کلید مخاطب آدرس‌دهی و رمز شود؛ broadcast فقط برای اعلان عمومی که کاربر انتخاب می‌کند.
- هر پیام شناسه یکتا، زمان ایجاد/انقضا، بودجه hop، ciphertext و امضای معتبر داشته باشد.
- پیام‌ها و بسته‌های رله در پایگاه داده پایدار ذخیره شوند؛ process death صف را پاک نکند.
- رسید مقصد لازم است؛ دریافت توسط واسط معادل تحویل نهایی نیست.
- Android ممکن است برای scan/advertise/connect، مجوز Nearby devices، foreground service و اعلان فعال نیاز داشته باشد. تحویل قطعی یا «همیشه آنلاین» وعده داده نشود.
- جزئیات در `docs/offline-messaging-architecture.md` و `docs/android-mesh-permissions.md` ثبت شده است.
