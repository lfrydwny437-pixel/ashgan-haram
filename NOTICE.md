# NOTICE — عاشقان حرم | Ashgan Haram

© 2026 ASMAN STUDIO and the Ashgan Haram team. All rights reserved for the project's own source code, design and
brand (logo, name) unless a file says otherwise. This repository is public so the app can be audited and so its
offline-update files can be downloaded without a login. Publishing the source does **not** grant an open-source licence
for the project's own code; see "Project code" below.

The app bundles third-party data, images, fonts and libraries. Each keeps its own licence, listed here. Full licence
texts are in [`LICENSES/`](LICENSES/).

## Map data — OpenStreetMap (ODbL 1.0)

> Map data © OpenStreetMap contributors, available under the Open Database License (ODbL) 1.0.
> https://www.openstreetmap.org/copyright

Files derived from OpenStreetMap (source: Geofabrik Iraq extract, branch `data/iraq-map-files`):

| File | What it is | Licence |
|---|---|---|
| `android-native/app/mapdata/iraq-v2.mbtiles.part-*` | vector tiles (Planetiler, Shortbread 1.0 schema) | Produced Work of an ODbL database; the underlying data is ODbL 1.0 |
| `android-native/app/src/main/assets/routing/*` | walking graph (Derivative Database) | **ODbL 1.0** |
| `android-native/app/src/main/assets/search/*` | place search index (Derivative Database) | **ODbL 1.0** |
| `android-native/app/src/main/assets/osm/*` | service points, holy places (Derivative Database) | **ODbL 1.0** |
| `data/iraq/*` on branch `data/iraq-map-files` | original Geofabrik extracts | ODbL 1.0 |

The derivative databases above are made available under the ODbL 1.0 (`LICENSES/ODbL-1.0.txt`); individual contents
are under the Database Contents License where OSM applies it. Contact details (phone numbers, e-mails) that appear in
these files are public OSM tags of businesses and services, not personal data collected by this project. The app shows
"© OpenStreetMap contributors" on the map and in Settings → Licences.

## Map style, glyphs
- VersaTiles style «eclipse» + sprites — MIT, © yetzt, Michael Kreil (`android-native/app/src/main/assets/licenses/VERSATILES-STYLE-LICENSE.txt`).
- Noto Sans glyph PBFs — SIL OFL 1.1, © Google (`LICENSES/OFL-1.1.txt`).

## Islamic texts
- Tanzil Quran Text (Uthmani, v1.1) — © 2007–2024 Tanzil Project, CC BY 3.0, verbatim, source https://tanzil.net.
  Details and the other datasets (adhkar MIT, names Apache-2.0, prayer settings): `assets/islamic/THIRD_PARTY_NOTICES.md`.

## Images
- Microsoft Fluent Emoji (3D) — MIT, © Microsoft Corporation (`android-native/app/src/main/assets/licenses/FLUENT-EMOJI-MIT.txt`).
- Shrine photos from Wikimedia Commons, resized and re-encoded to WebP (no other change). Adaptations of CC BY-SA files
  stay under CC BY-SA 4.0.

| File (`android-native/app/src/main/res/drawable-nodpi/`) | Author | Licence | Source |
|---|---|---|---|
| `hero_husayn_night.webp` | Wadaa alaumry | CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:2E1A7056-01.jpg |
| `hero_abbas_night.webp` | Younis ziyad | CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:العتبة_العباسية_1.jpg |
| `hero_bayn_dusk.webp` | ازهر حميد (Azhar Hameed) | CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:صورة_من_بين_الحرمين_في_كربلاء.jpg |
| `hero_husayn_facade_night.webp` | Sameralhusseini1987 | CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:العتبة_الحسينية_المقدسة.jpg |
| `hero_abbas_bluehour.webp` | علي محمد الخفاجي (Ali Mohammed al-Khafaji) | CC BY-SA 4.0 | see in-app credits (Settings → Gallery & licences) |
| `photo_shrine_husayn_1.webp` | Amir Hesaminejad (Tasnim News) | CC BY 4.0 | https://commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_01.jpg |
| `photo_shrine_husayn_dome.webp` | Amir Hesaminejad (Tasnim News) | CC BY 4.0 | https://commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_04.jpg |
| `photo_shrine_ali_najaf.webp` | Goudarz.memar | CC BY-SA 4.0 | https://commons.wikimedia.org/wiki/File:Shrine_of_Imam_Ali_Najaf_August_2023.jpg |
| `photo_shrine_husayn_2.webp` | Fars News Agency | CC BY 4.0 | https://commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_2.jpg |

## Fonts
- Vazirmatn v33.003 — SIL OFL 1.1, © Saber Rastikerdar (`android-native/app/src/main/assets/licenses/VAZIRMATN-OFL.txt`).

## Libraries (Gradle dependencies, not vendored)
AndroidX / Jetpack Compose / Room / CameraX / WorkManager (Apache-2.0), Kotlin & kotlinx.coroutines (Apache-2.0),
MapLibre Native Android (BSD-2-Clause), Tink (Apache-2.0), ZXing (Apache-2.0), Google Play services Nearby and ML Kit
Barcode Scanning (Google APIs / ML Kit terms; proprietary binaries, not redistributed in this repository).

## Other records
- `licenses/README.md` — reference projects studied (Zemzeme MIT etc.; no code copied).
- `third_party/ECC-LICENSE` — MIT, © Affaan Mustafa (agent tooling).
- `android-native/THIRD_PARTY_NOTICES.md` — per-file table for the Android app.

## Project code
No open-source licence has been chosen yet for the project's own code; the owner decides. Until then, default copyright
applies (you may read and audit it; copying or redistribution needs permission).
