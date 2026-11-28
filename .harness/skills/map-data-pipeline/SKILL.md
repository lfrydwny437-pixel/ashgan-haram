---
name: map-data-pipeline
description: Select, import, license, validate and cache real map data for the Ashgan Haram pilgrim app.
category: geospatial
---
# Map data pipeline

- Read `docs/maps-offline-architecture.md` and `assets/maps/README.md` first.
- Treat renderer code, tile data, styles and routing graph as separate licences/assets.
- Never use the standard OSM tile server for prefetch or offline-region downloads.
- Require visible © OpenStreetMap contributors attribution for OSM data.
- Record provider, licence, source URL, extract date, bounding box, zoom range, file size and checksum for every offline pack.
- Never invent routes, roads or Mawkib pins.
- Prefer Leaflet first; benchmark MapLibre on low-end Android before enabling WebGL.
- Use PMTiles only when an archive is actually available and its provider grants offline rights.
- Route only over a verified pedestrian graph; otherwise label straight-line distance accurately.
