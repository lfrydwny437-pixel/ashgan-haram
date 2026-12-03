# Map Foundation — Implementation Contract

This branch is the first implementation stage for the Ashgan Haram map. The Mawkib dataset is intentionally NOT imported here. The map must work as a real map before the separate Mawkib data branch is created and connected.

## Repository baseline discovered

- App: React + TypeScript + TanStack Start + Vite under `lovable-app/`.
- Existing `lovable-app/src/routes/map.tsx` on the base commit is a simulated SVG grid with mock places and a simulated user position. It is not a real map and must not be presented as one.
- `docs/maps-offline-architecture.md` and `assets/maps/README.md` recommend starting with Leaflet for lightweight 2D rendering, a provider adapter, and considering MapLibre only after low-end Android benchmarking.
- The existing `packages/core` A* code is an algorithm only; it is not a real road or pedestrian network.

## Phase 1 — Real online map foundation

Implement the existing map route using the current app stack. Do not create a second incompatible map route.

Required:
1. Replace the simulated SVG grid / mock map pins / simulated current-location dot with a real interactive 2D map renderer. Prefer Leaflet first, consistent with the existing architecture document. Record the exact dependency version and licence.
2. Keep the map provider behind a small adapter so the tile source can be switched without rewriting UI components.
3. Display normal visible-viewport tiles only. Show permanent, readable attribution on the map: © OpenStreetMap contributors (or the actual provider's required attribution).
4. Do not bulk-download, prefetch, or implement an offline-region downloader against `tile.openstreetmap.org`. Its standard public tile service is not an offline tile source. Use it only for normal interactive viewport requests while online.
5. Add location permission flow only after an explicit user action. Implement permission denied, unavailable, timeout and retry states. Never draw a fake current-position marker.
6. Add deliberate place search. Avoid uncontrolled autocomplete traffic. If Nominatim is used, follow its usage policy (maximum one request per second, identifying User-Agent/Referer where applicable, cache responses, and no bulk geocoding). Prefer a configurable/proxied geocoder adapter if needed for production.
7. Do not show demo, invented, unverified or guessed Mawkib/service pins in production. Until the separate source-backed data package is integrated, show the basemap and a truthful empty state for unavailable curated places.
8. Add map loading, tile error, offline/no-network, geolocation denied, empty results and retry states. Never label an external route link as offline routing.
9. Keep UI Persian-first, RTL, mobile-first and usable on low-memory Android devices. Avoid heavy WebGL until measured.
10. Ensure touch pan/zoom works; provide accessible controls and clear focus states.

## Phase 2 — Offline-ready architecture, without fake offline claims

- Define a provider/source abstraction so a licensed regional offline archive can be added later without a full rewrite.
- Do NOT claim offline basemap support until a valid archive is bundled/imported and airplane-mode testing passes.
- The existing `data/iraq/tiles/iraq-shortbread-1.0.mbtiles` has failed SQLite integrity checks and must not be consumed, repaired in-place, or bundled.
- The GeoPackage and PBF are preprocessing inputs, not browser-ready map bundles. Do not parse the 189 MB GeoPackage ZIP in the browser.
- PMTiles is a candidate output only after a new archive has been generated from licensed source data and validated. Preserve data/style/provider licences, attribution, extent, zoom range, file size and SHA-256 in a manifest.
- Regional packs should be optional and bounded (e.g. Najaf, Najaf–Karbala route corridor, Karbala) rather than one mandatory country-wide download.
- Do not use the standard OSM public tile server for tile-pack generation or prefetch.

## Phase 3 — Routing stays separate

- Do not implement pedestrian navigation from the GeoPackage road lines alone.
- A real pedestrian graph, restrictions, walking access rules and tested routing data are required before saying that walking routes work offline.
- Until then, clearly distinguish straight-line distance from a route and any external online directions from offline navigation.

## Acceptance checks

Before this branch is considered ready for the Mawkib dataset:
- [ ] The actual map is visible on the existing map screen on a normal online connection.
- [ ] Pan and zoom work on mobile touch.
- [ ] Provider attribution is visible.
- [ ] No fake pin or simulated GPS point remains in production.
- [ ] GPS works only after consent and has denied/error/retry states.
- [ ] Search works through the configured adapter and respects provider policy.
- [ ] Offline/no-network state is explicit; no false offline-map claim.
- [ ] Unit/component tests cover permission denial, geocoder error, empty results and provider failures.
- [ ] TypeScript, tests and production build pass.
- [ ] Lint result is reported accurately; do not hide baseline warnings/errors.
- [ ] Test on a low-end Android viewport or document a credible browser/device benchmark.

## Deferred work — separate Mawkib data branch

Only after this map foundation is implemented, validated and committed:
- Create a separate branch from this completed map branch for Mawkib records.
- Import the source-backed preliminary Iranian Mawkib list (currently 60 entries assembled from public web sources) with original Persian names, source URLs, source wording, area/route, pillar number where provided, service claims, reported year and verification state.
- Coordinates must remain null unless confirmed by a reliable map point or the Mawkib operator. Never convert a pillar number into a made-up latitude/longitude.
- Preserve duplicate/branch ambiguity (e.g. multiple branches at one pillar) rather than silently merging records.
- Distinguish Iranian Mawkibs, Iraqi Mawkibs, other service points and unclassified records.
- Record source date, retrieval date, year validity, confidence, and rights/attribution. Mark older/inconsistent annual claims as needing verification.
- Do not publish unverified records as active or verified. Keep them out of map pins until moderation/source validation.

## Source and policy references

- Project architecture: `docs/maps-offline-architecture.md`, `assets/maps/README.md`, `.harness/skills/map-data-pipeline/SKILL.md`, `.harness/skills/offline-first-mobile/SKILL.md`.
- Leaflet: https://leafletjs.com/
- MapLibre GL JS: https://maplibre.org/maplibre-gl-js/docs/
- PMTiles + MapLibre: https://docs.protomaps.com/pmtiles/maplibre
- PMTiles creation: https://docs.protomaps.com/pmtiles/create
- OSM tile usage policy: https://operations.osmfoundation.org/policies/tiles/
- Nominatim policy: https://operations.osmfoundation.org/policies/nominatim/
- OSM attribution/licence: https://www.openstreetmap.org/copyright

This contract is an implementation checklist, not evidence that any functionality has already been implemented.
