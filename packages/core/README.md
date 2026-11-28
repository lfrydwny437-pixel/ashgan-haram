# Shared algorithms for Ashgan Haram

Dependency-free TypeScript modules intended to be imported into the Lovable TanStack/React app when the app repo is connected.

- `src/geo/haversine.ts`: validated great-circle distance in meters.
- `src/geo/a-star.ts`: A* path search on an explicitly supplied pedestrian graph; falls back to Dijkstra's zero heuristic when edge costs would make a geographic heuristic unsafe.
- `src/search/persian-normalize.ts`: separate search-key normalization for Arabic/Persian variants, digits, diacritics and ZWNJ.
- `src/mesh/build-mawkib-network.ts`: builds relationship edges only from published Mawkibs with owner-published coordinates and shared service tags.

These algorithms do not contain map data, real roads, real Mawkib records or live availability. A* is useful only after a trusted pedestrian graph is imported. The network utility is a UI/data relationship graph, not Bluetooth/Wi-Fi device mesh.
