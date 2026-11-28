# Map data and offline packs

No map tiles or OSM extracts are bundled yet. A rendering library and a licensed tile/data source are separate decisions.

## Intended client stack
- First candidate: Leaflet for lightweight 2D map rendering (BSD-2-Clause).
- Offline vector archive: `pmtiles` JavaScript reader and PMTiles archives (the JS reference implementation is BSD-3-Clause; the PMTiles specification is public domain/CC0 where applicable).
- MapLibre GL JS is a later alternative for vector styling/WebGL only if real-device benchmarks justify its higher rendering complexity.
- Use the app's existing map route and shared data adapter; do not build a second incompatible map screen.

## Map data rules
- OpenStreetMap data is ODbL 1.0 and requires visible attribution: © OpenStreetMap contributors.
- The public `tile.openstreetmap.org` tile server does not permit bulk tile downloads, background prefetch, or offline-region downloads. Do not use it to build an offline pack.
- For offline Karbala/Between-the-Shrines coverage, either use a provider whose terms explicitly permit offline/prefetch use or generate a regional PMTiles archive from an appropriately licensed OSM extract on a separate build machine. Include the exact extract date, extent, data licence, attribution and file checksum.
- Keep style licence and data licence separate. A PMTiles archive does not automatically grant rights to its tiles.
- Do not invent roads, service locations, Mawkib pins or live traffic.
- Mawkib coordinates must be owner-confirmed public service locations, not inferred home addresses.

## Route data
Use a verified pedestrian graph. The pure TypeScript A* utility in `packages/core/src/geo/a-star.ts` only finds paths through edges supplied by a trusted graph. Until that graph exists, show direct distance or an external provider route clearly labelled as such; never call a straight line a pedestrian route.
