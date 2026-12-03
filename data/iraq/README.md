# Iraq OpenStreetMap source data

This directory contains source and derived data for the Ashgan Haram offline map.

## Source file received

- File: `iraq-261201.osm.pbf`
- Format: OpenStreetMap PBF (binary extract)
- Size: 92,118,362 bytes (about 87.9 MiB / 92.1 MB decimal)
- Filename date marker: `261201` (likely 2026-12-01; verify against the download page before treating it as the extract timestamp)
- Coverage: Iraq extract; confirm exact coverage and source timestamp from the provider metadata.

## Important

The PBF is a raw OSM source extract, not a rendered map and not an offline routing package. Do not treat all points as Arbaeen mawkebs. Mawkebs are seasonal and require separately sourced, year-specific, verified records.

## Planned derived outputs

- `iraq-poi.geojson`: curated points of interest with OSM tags and source attribution.
- `iraq-roads.geojson`: road network features for display / downstream routing preparation.
- `iraq-admin.geojson`: administrative boundaries where present in the source.
- `mawkebs-YYYY.csv`: separate year-specific mawkeb dataset only when supported by a reliable source.
- `metadata.json`: extraction timestamp, source URL, attribution, processing version, and coverage notes.

## Processing guidance for Codex

Use a reproducible local pipeline (prefer `osmium-tool` / `pyosmium` or GDAL with OSM support). Keep the original PBF immutable. Filter and export only the layers needed by the app; do not commit generated caches or duplicate full extracts unless intentionally using Git LFS or an external data release.

For large binary source files, use Git LFS or GitHub Releases rather than the normal Git contents API. Keep the repository's normal source tree lightweight.

## Attribution

© OpenStreetMap contributors. Data is available under the Open Database License (ODbL). Preserve attribution and review ODbL obligations before redistributing derived databases.
