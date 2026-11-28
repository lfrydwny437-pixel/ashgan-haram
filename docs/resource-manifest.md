# Resource manifest

This manifest lists research candidates; it is not an install lockfile.

| Name | Source | License (upstream reported) | Intended role | Status |
|---|---|---|---|---|
| Leaflet | https://github.com/Leaflet/Leaflet | BSD-2-Clause | Prototype maps | Research |
| React Leaflet | https://github.com/PaulLeCam/react-leaflet | MIT | React map wrapper | Research |
| MapLibre GL JS | https://github.com/maplibre/maplibre-gl-js | BSD-3-Clause | Vector maps | Research |
| PMTiles | https://github.com/protomaps/PMTiles | BSD-3-Clause (JavaScript reader); specification CC0/public domain | Region/offline map packaging | Research |
| Turf.js | https://github.com/Turfjs/turf | MIT | Geospatial algorithms | Research |
| OpenRouteService | https://github.com/GIScience/openrouteservice | Apache-2.0 | Routing service candidate | Research |
| GraphHopper | https://github.com/graphhopper/graphhopper | Apache-2.0 | Routing backend | Research |
| OSRM | https://github.com/Project-OSRM/osrm-backend | BSD-2-Clause | Routing backend | Research |
| Dexie | https://github.com/dexie/Dexie.js | Apache-2.0 | IndexedDB offline storage | Research |
| Workbox | https://github.com/GoogleChrome/workbox | MIT | PWA cache/offline shell | Research |
| Zemzeme Android | https://github.com/whisperbit-labs/zemzeme-android | MIT (see `licenses/ZEMZEME-MIT.txt`; dependency licenses separate) | Primary BLE mesh/store-forward reference; automatic discovery | Reviewed reference only; not copied/installed |
| Google Nearby Connections API | https://developers.google.com/nearby/connections/overview | Google Play services SDK/API؛ samples Apache-2.0 | Optional direct peer transport | Requires Google Play services/permissions; not a vendored open-source library and has no built-in app-level multi-hop queue |
| Meshtastic | https://github.com/meshtastic/Meshtastic-Android | GPL-3.0 | LoRa radio mesh ecosystem | Reference only; needs compatible external radio hardware |
| Briar | https://github.com/briar/briar | GPL-3.0-or-later | Offline Bluetooth/Wi-Fi messaging architecture | Reference only; separate large app and copyleft |
| Nordic Android nRF Mesh Library | https://github.com/nordicsemi/Android-nRF-Mesh-Library | BSD-3-Clause | Bluetooth Mesh device provisioning/control | Not selected for smartphone messenger transport |
| Zod | https://github.com/colinhacks/zod | MIT | Data validation | Research |
| Lucide | https://github.com/lucide-icons/lucide | ISC | Icons | Research |
| Amiri | https://github.com/aliftype/amiri | OFL | Quran Arabic typography | Research |
| Noto Naskh Arabic | https://github.com/notofonts/noto-naskh-arabic | OFL | Arabic/Persian typography | Research |
| Scheherazade New | https://github.com/silnrsi/font-scheherazade | OFL | Quranic glyph/diacritics typography | Research |
| Tanzil text/metadata | https://tanzil.net | CC-BY 3.0 (text) | Primary Quran dataset candidate | License/edition verification before bundling |
| dotquran corpus | https://github.com/dotquran/corpus | CC-BY 3.0 source data | Processed text formats | Research |
| mjmirza Quran dataset | https://github.com/mjmirza/quran-dataset | CC-BY 4.0 dataset; Tanzil source notice | QA/build validation | Research |
| QuranEnc | https://quranenc.com/en/home/api | Edition-specific terms | Translation source | Per-edition review |
| fawazahmed0 Hadith API | https://github.com/fawazahmed0/hadith-api | Must verify per data source | Hadith data candidate | Research |
| Meshtastic | https://github.com/meshtastic/meshtastic | Verify upstream per component | Radio-linked mesh research | Out of MVP |
| Briar | https://github.com/briarproject/briar | Verify upstream per component | P2P research | Out of MVP |


## Offline messaging source review

The selected reference is Zemzeme Android at audited main snapshot `0233c6fe7c0e371870532df87624c67b995d019e`; details are in `docs/offline-messaging-architecture.md`. Its MIT license and attribution notices are stored in `licenses/`. No upstream code or binary has been copied into the app.
