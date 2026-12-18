# Third-party notices — Android app (android-native/)

Everything below is bundled in the APK and works offline. Islamic datasets keep their own notices in
`assets/islamic/THIRD_PARTY_NOTICES.md` (Tanzil CC BY 3.0, adhkar MIT, asma Apache-2.0) and are read from there at build time.

| Component | Files | Licence | Source |
|---|---|---|---|
| Microsoft Fluent Emoji (3D style) | `app/src/main/res/drawable-nodpi/ic3d_*.webp` (resized to 128 px WebP) | MIT, © Microsoft Corporation — full text `app/src/main/assets/licenses/FLUENT-EMOJI-MIT.txt` | https://github.com/microsoft/fluentui-emoji |
| Vazirmatn font v33.003 | `app/src/main/res/font/vazirmatn_*.ttf` | SIL OFL 1.1 — `app/src/main/assets/licenses/VAZIRMATN-OFL.txt` | https://github.com/rastikerdar/vazirmatn |
| OpenStreetMap data (whole-Iraq vector tiles, walking graph, search index, service points) | `app/mapdata/iraq-v2.mbtiles.part-*`, `app/src/main/assets/routing/*`, `app/src/main/assets/search/*`, `app/src/main/assets/osm/*` | ODbL 1.0, © OpenStreetMap contributors (Geofabrik extract; tiles Planetiler/Shortbread 1.0). Derivative databases are offered under ODbL 1.0 — full text `../LICENSES/ODbL-1.0.txt` | branch `data/iraq-map-files` |
| VersaTiles style "eclipse" v9.1.3 + sprites | `app/src/main/assets/map/style-eclipse.json`, `app/src/main/assets/sprites/*` | MIT, © yetzt, Michael Kreil — `app/src/main/assets/licenses/VERSATILES-STYLE-LICENSE.txt` | https://github.com/versatiles-org/versatiles-style |
| Noto Sans glyph PBFs (from VersaTiles fonts v3.2.0) | `app/src/main/assets/glyphs/noto_sans_*` | SIL OFL 1.1, © Google | https://github.com/versatiles-org/versatiles-fonts |
| MapLibre Native Android 11.13.5 | Gradle dependency | BSD-2-Clause | https://github.com/maplibre/maplibre-native |
| Google Play services Nearby 19.3.0 | Gradle dependency | Android SDK / Google APIs terms | https://developers.google.com/nearby/connections |
| Shrine photos | `app/src/main/res/drawable-nodpi/photo_*.webp` | see below | Wikimedia Commons |

## Photos (Wikimedia Commons)
Hero photos (`hero_*.webp`, CC BY-SA 4.0) are listed in the root `NOTICE.md` and in the app.

- `photo_shrine_husayn_1.webp` — "Imam Husayn Shrine by Tasnimnews 01.jpg", Amir Hesaminejad (Tasnim News), CC BY 4.0 — https://commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_01.jpg
- `photo_shrine_husayn_dome.webp` — "Imam Husayn Shrine by Tasnimnews 04.jpg", Amir Hesaminejad (Tasnim News), CC BY 4.0 — https://commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_by_Tasnimnews_04.jpg
- `photo_shrine_ali_najaf.webp` — "Shrine of Imam Ali Najaf August 2023.jpg", Goudarz.memar, CC BY-SA 4.0 — https://commons.wikimedia.org/wiki/File:Shrine_of_Imam_Ali_Najaf_August_2023.jpg (resized; adaptations must stay CC BY-SA 4.0)
- `photo_shrine_husayn_2.webp` — "Imam Husayn Shrine 2.jpg", Fars News Agency, CC BY 4.0 — https://commons.wikimedia.org/wiki/File:Imam_Husayn_Shrine_2.jpg

All photos were resized/re-encoded to WebP; no other changes. Credits are also shown in the app (گالری، مجوزها و منابع).
