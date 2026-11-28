# Open-source Resource Kit — Ashgan Haram

> Curated candidates for the Lovable prototype and later AndroidHarness implementation. This is a source/license/architecture catalog, not a claim that dependencies have been installed or features are live. Verify current upstream versions, licenses, and runtime fit before adding packages.

## 1. Maps, routing, and geospatial

### Prototype (Lovable / browser)
- **Leaflet** — https://github.com/Leaflet/Leaflet — lightweight map renderer; BSD-2-Clause.
- **React Leaflet** — https://github.com/PaulLeCam/react-leaflet — React bindings; MIT. Use only if the generated project is React.
- **OpenStreetMap data** — https://www.openstreetmap.org — data is ODbL; credit OSM contributors. Do not use public OSM standard tile servers for bulk/offline downloads or treat their tile policy as an unrestricted production tile API.
- **MapLibre GL JS** — https://github.com/maplibre/maplibre-gl-js — WebGL vector map renderer; BSD-3-Clause. Candidate for a richer vector-map experience if phone performance is verified.
- **PMTiles** — https://github.com/protomaps/PMTiles — single-file tile archive; PMTiles specification is public domain/CC0, while the JavaScript reader implementation is BSD-3-Clause. Candidate for offline/region map bundles, but map-data licensing, storage size, and hosting still need review.
- **OpenRouteService** — https://github.com/GIScience/openrouteservice — open routing engine; Apache-2.0. For demo prototype use local mocked route lines; production requires a service or local regional routing graph.
- **GraphHopper** — https://github.com/graphhopper/graphhopper — routing engine; Apache-2.0. Backend/self-hosted candidate, not a mobile browser dependency.
- **OSRM** — https://github.com/Project-OSRM/osrm-backend — routing engine; BSD-2-Clause. Candidate backend service, not a package to run in Lovable preview.
- **Turf.js** — https://github.com/Turfjs/turf — geospatial utilities; MIT. Useful for distance, bearing, bounds, nearest-point, geofence calculations in frontend.
- **Geolocation** — browser/device API. Permission must be optional, explain purpose, allow manual place/landmark, and do not request on first launch.

Map requirements:
- Map sources and attribution always visible.
- Map can render a graceful fallback without location permission.
- Demo pins/route are labeled sample; don't invent live crowd density, open services, or official data.
- Offline map package must be explicit user-downloadable, region-bounded, versioned, and have storage-size estimates.
- Never upload or publish user GPS by default.
- Avoid custom marker artwork copied from other products; use project's own icon set.

## 2. Quran, ziyarat, and religious content

- **Tanzil** — https://tanzil.net — Arabic Quran text CC BY 3.0; license requires verbatim text (do not modify the Quran text) and required attribution. Verify the exact edition/version and terms before bundling.
- **Tanzil metadata** — https://tanzil.net/res/text/metadata/quran-data.xml — chapter/structure metadata source; preserve attribution.
- **QuranEnc** — https://quranenc.com/en/home/api — translation API/download content has publisher-specific conditions; check the edition's exact redistribution requirements before bundling.
- **dotquran/corpus** — https://github.com/dotquran/corpus — processed Tanzil text variants in JSON/YAML/XML, CC-BY attribution; check source variant and file notices.
- **mjmirza/quran-dataset** — https://github.com/mjmirza/quran-dataset — reproducible build/validation scripts and CC BY 4.0 dataset; includes source notice for Tanzil CC-BY 3.0. Candidate for validation and metadata, not automatically accepted as primary mushaf.
- **risan/quran-json** — https://github.com/risan/quran-json — multi-edition dataset; each text edition has separate terms. Do not bulk copy without selecting and checking the specific edition's rights.
- **fawazahmed0/hadith-api** — https://github.com/fawazahmed0/hadith-api — Hadith dataset/API; collection/source and authenticity labels must be preserved; review data licensing and provenance for each collection before bundling.
- **Hisn al-Muslim** — use a verified edition with source citations and licensing review; no unattributed dua text should be added.
- **Ziyarat texts** — maintain exact Arabic text, Persian translation, source/book, edition, and review status. Do not use AI-generated or silently edited Arabic religious text as canonical.
- **Quran typography candidates**: Amiri — https://github.com/aliftype/amiri (SIL Open Font License); Noto Naskh Arabic — https://github.com/notofonts/noto-naskh-arabic (OFL); Scheherazade New — https://github.com/silnrsi/font-scheherazade (OFL). Include font license files and test diacritics/ligatures and low-end performance.

Content verification policy:
- Use text data only from selected, permission-compatible source.
- Store a source/edition/license/attribution manifest with the dataset.
- Never claim scholarly verification until a qualified reviewer checks the content.
- Provide an offline reading pack; avoid downloading large audio files at first. Audio downloads are optional and clearly sized/licensed.

## 3. Offline-first, local storage, and resilience

- **Dexie** — https://github.com/dexie/Dexie.js — IndexedDB wrapper; Apache-2.0. Candidate for web prototype local favorites, downloaded text and settings.
- **Workbox** — https://github.com/GoogleChrome/workbox — MIT. Candidate for service-worker cache/offline shell, but don't cache sensitive user content or live location.
- **Zod** — https://github.com/colinhacks/zod — MIT. Validate imported JSON and API response boundaries.
- **TanStack Query** — https://github.com/TanStack/query — MIT. Candidate for network request caching/retries, only if app architecture needs it.
- Use explicit network state, retry/backoff, offline queue with expiry and user-visible pending state. Don't present queued SOS or reports as server-received.

## 4. UI, icons, and accessibility

- **Lucide** — https://github.com/lucide-icons/lucide — ISC; consistent line icons. Select only required icons and avoid emoji in primary navigation.
- **Radix UI** — https://github.com/radix-ui/primitives — MIT; accessibility primitives; use only where compatible with Lovable's existing stack.
- **Motion** — https://github.com/motiondivision/motion — MIT; restrained UI transitions. Use sparingly and respect reduced-motion.
- **shadcn/ui** — https://github.com/shadcn-ui/ui — MIT, copy-owned components; do not wholesale import a large UI template. Check generated stack before adoption.

## 5. Mesh / communication (Android native, research reviewed)

- **Primary BLE reference — Zemzeme Android**: https://github.com/whisperbit-labs/zemzeme-android — upstream MIT; audited snapshot and licence copy in `docs/offline-messaging-architecture.md` and `licenses/ZEMZEME-MIT.txt`. Use only its BLE discovery/relay concepts as a reference. Do not import the whole application, its Nostr/libp2p internet transports or the 21 MB Go AAR. Its current StoreForwardManager is not suitable unchanged: queues are in memory and it marks/removes before a recipient-signed receipt. Rebuild durable Room/SQLite queue and signed destination ACK.
- **Nearby Connections** — https://developers.google.com/nearby/connections/overview — Google Play services API, not a standalone open-source SDK to vendor. Optional direct-link adapter; requires supported Play services, runtime permissions and mutual first connection acceptance. No application-level multi-hop store-forward queue.
- **Wi-Fi Aware** — https://developer.android.com/develop/connectivity/wifi/wifi-aware — optional direct-link fallback on compatible Android 8+/API 26+ hardware; support varies by device and isAvailable must be checked. Does not provide multihop by itself.
- **Meshtastic** — https://github.com/meshtastic/meshtastic — LoRa firmware ecosystem; requires compatible external radio hardware. A phone alone does not become a LoRa mesh radio.
- **Briar** — https://github.com/briarproject/briar — GPL-3.0-or-later and substantial independent app; architecture reference only, not a drop-in library.
- Other inspected prototypes and their license status are recorded in `docs/offline-transport-license-review.md`. Do not import code without an exact file/commit and transitive dependency licence/security review.
- The app-level queue, end-to-end addressing, encryption, multi-hop forwarding, duplicate suppression and recipient receipts must be implemented and tested by Ashgan Haram. Never call a relay receipt “delivered”.

## 6. Safety and community/service data

Potential data entities: service point, service type, operator/organization, hours, last_verified_at, source, verification status, accessibility, temporary closure, and user report. Do not publish a service as open/current unless it has a verification timestamp and source.

For volunteer/mawkib uploads: user-supplied images, profile, service categories, coverage area, hours, and contact preferences. Store uploads privately until review; consent, image metadata stripping, moderation, and role-based publication are required. Do not create public phone-number listings without explicit consent.

## 7. Candidate algorithms (implement/test ourselves; do not copy blindly)

- Qibla direction: great-circle initial bearing from user coordinates to Kaaba coordinates; verify compass calibration and manual direction fallback.
- Prayer times: vetted astronomical library plus selectable method/Asr convention and user adjustments; cross-check against recognized local authority schedules. Never hard-code universal times.
- Map distance/bearing: geodesic formulas; display approximate distances.
- Route: use actual graph/service only; demo route lines are clearly illustrative. Avoid shortest-path claims for crowd safety; routes need closures, accessibility, and authority verification.
- Nearby service ranking: distance + category + verification freshness + open status; show why ranked. No unverified “open now”.
- SOS claim/release: atomic server-side state transitions, idempotency keys, audit log, privacy-limited payload; concurrency tests required.
- Offline sync: local outbox, event IDs, retry with backoff, expiration, conflict handling, explicit sent/queued/error status.
- Search: local text index and Persian normalization (ی/ي, ک/ك, diacritics, spacing) without altering canonical Quran/Arabic source text.
- Privacy: coarse location by default; exact location opt-in and access-limited; retention/purge schedule.

## 8. Licensing gate

Before any asset/package is committed to the app runtime:
1. Pin version or commit.
2. Confirm license in upstream repository and for any data separately.
3. Copy NOTICE/license alongside imported assets.
4. Check whether the license imposes attribution, share-alike, or non-commercial restrictions.
5. Record why the asset is needed and bundle-size/performance impact.
6. Run build, type-check, tests and mobile preview.


## 9) تصمیم تکمیلی: پیام‌رسان Mesh بدون Pair مکرر

مرجع اصلی بررسی کد Android، [Zemzeme](https://github.com/whisperbit-labs/zemzeme-android) است؛ این پروژه از BLE advertising/scanning برای کشف خودکار peer و رلهٔ TTL-based store-and-forward استفاده می‌کند. مجوز upstream در `licenses/ZEMZEME-MIT.txt` ثبت شده است. این پروژهٔ کامل را وارد اپ نمی‌کنیم؛ transport/relay را انتخابی بازطراحی می‌کنیم.

- کشف peer پس از فعال‌سازی اولیه و مجوزها خودکار است؛ Pair سیستمی مکرر با تک‌تک گوشی‌ها هدف ما نیست.
- مخاطب با QR/fingerprint یک‌بار تأیید می‌شود؛ این کار Pair بلوتوث نیست.
- پیام خصوصی با شناسهٔ کلید مقصد آدرس‌دهی و رمز می‌شود؛ رله‌ها متن پیام را نبینند.
- صف پایدار و رسید مقصد لازم است؛ صف حافظه‌ای کافی نیست.
- وضعیت تحویل: صف محلی، رله‌شده، تحویل مقصد و خوانده‌شدهٔ اختیاری؛ فقط رسید مقصد «تحویل» محسوب شود.
- محدودیت‌های Android: Bluetooth، مجوز Nearby و foreground service ممکن است لازم شوند؛ force-stop و battery saver تحویل را متوقف می‌کنند.

جزئیات و نقد StoreForwardManager upstream در `docs/offline-messaging-architecture.md` آمده است.
