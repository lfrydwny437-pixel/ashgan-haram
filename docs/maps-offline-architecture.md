# Map, Geo, and Offline Map Architecture

## Recommended sequence
1. Integrate Leaflet for a lightweight 2D mobile map. Confirm tile provider terms and show attribution directly on the map.
2. Keep a provider adapter so tiles/URLs can be changed without a code rewrite.
3. Add PMTiles only after a specific licensed offline archive is available and its size is measured on low-memory phones.
4. Use MapLibre GL JS only if vector styling or large datasets justify WebGL and the app passes low-end Android benchmarks.
5. Use a real pedestrian graph and A* for routes. The included A* module is a core algorithm, not a source of road data.

## Candidate repositories and licences
| Component | Upstream | Licence | Role |
|---|---|---|---|
| Leaflet | https://github.com/Leaflet/Leaflet | BSD-2-Clause | 2D map rendering |
| PMTiles JS | https://github.com/protomaps/PMTiles | BSD-3-Clause (JS reference code); spec is public domain/CC0 as applicable | Read vector/raster tile archives |
| MapLibre GL JS | https://github.com/maplibre/maplibre-gl-js | BSD-3-Clause | Optional vector/WebGL renderer |
| GraphHopper | https://github.com/graphhopper/graphhopper | Apache-2.0 | Possible separately hosted routing engine, not a browser package |
| OpenStreetMap data | https://www.openstreetmap.org/copyright | ODbL 1.0 | Road/service geography, with attribution/share-alike obligations |

## OpenStreetMap service restrictions
The standard raster tile server at tile.openstreetmap.org is not an offline tile source. It prohibits bulk downloads, prefetch, and offline-region features. Use only normal visible viewport requests and honour cache headers. For offline maps, use a provider whose licence explicitly grants offline use or self-host/generate licensed regional tiles. See:
- https://operations.osmfoundation.org/policies/tiles/
- https://operations.osmfoundation.org/policies/vector/
- https://www.openstreetmap.org/copyright

## Karbala data acquisition gate
Before adding a regional map archive:
- choose exact bounding box and zoom range;
- select and approve tile/data provider;
- check offline redistribution rights and any attribution/share-alike terms;
- generate on a desktop/build host (not on the user's low-memory phone);
- record extract timestamp, generator, source URL, tile count, byte size, hash, style licence and data licence;
- split optional packs from core app assets so initial launch does not download a large map.

No map tile archive has been bundled by this change. This is deliberate: a PMTiles reader without lawful tiles is not an offline map.
