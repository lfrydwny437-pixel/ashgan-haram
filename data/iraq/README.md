# Iraq OpenStreetMap source data

This directory contains source and derived data for the Ashgan Haram offline map.

## Uploaded source files

| File | Path | Format / role | Exact size |
|---|---|---|---:|
| Iraq extract | `raw/iraq-261201.osm.pbf` | Raw OpenStreetMap PBF source extract; use for data extraction and filtering | 92,118,362 bytes (87.9 MiB) |
| Iraq GeoPackage | `geopackage/iraq-261130-free.gpkg.zip` | Compressed GeoPackage delivery; inspect archive contents before choosing layers | 198,591,920 bytes (189.4 MiB) |
| Iraq vector tiles | `tiles/iraq-shortbread-1.0.mbtiles` | MBTiles database, named as Shortbread 1.0; inspect metadata and vector layers before configuring the renderer | 249,638,912 bytes (238.1 MiB) |

The filenames indicate different extract dates: the PBF is marked `261201` and the GeoPackage is marked `261130`. Verify provider metadata before treating these filename markers as authoritative timestamps. The MBTiles filename does not include an extract date.

## Git LFS

The large files are tracked with Git LFS using the repository-level `.gitattributes` rules for `.pbf`, `.mbtiles`, `.gpkg`, and `.zip`.

When cloning or preparing this branch for processing, ensure Git LFS is installed and retrieve the actual binary objects:

```bash
git lfs install
git lfs pull
```

A normal Git tree stores small LFS pointer files for these paths. The pointer's reported size and SHA-256 identify the expected binary object; do not pass the pointer text itself to a GIS parser. Confirm that each binary is materialized locally before processing.

## Processing guidance for Codex

1. Work on branch `data/iraq-map-files`; do not modify `main`.
2. Run `git lfs pull` before inspecting the large files.
3. Keep the original PBF, ZIP, and MBTiles immutable.
4. Inspect the GeoPackage ZIP archive first; list its contents and then inspect the internal GeoPackage layers, coordinate reference systems, and feature counts.
5. Inspect MBTiles metadata (including `metadata`, `tiles`, tile format, zoom range, and vector-layer description) before selecting a renderer or style.
6. Use a reproducible local pipeline (prefer `osmium-tool` / `pyosmium` or GDAL with OSM support) to export only the layers required by the app.
7. Do not treat all points as Arbaeen mawkebs. Mawkebs are seasonal and require separately sourced, year-specific, verified records.

## Planned derived outputs

- `derived/iraq-poi.geojson`: curated points of interest with OSM tags and source attribution.
- `derived/iraq-roads.geojson`: road network features for display / downstream routing preparation.
- `derived/iraq-admin.geojson`: administrative boundaries where present in the source.
- `derived/mawkebs-YYYY.csv`: separate year-specific mawkeb dataset only when supported by a reliable source.
- `derived/metadata.json`: extraction timestamp, source URL, attribution, processing version, coverage notes, and input checksums.

Do not commit generated caches or duplicate full extracts unless intentionally using Git LFS or an external data release. Keep the app's normal source tree lightweight.

## Important limitations

- The PBF is a raw OSM source extract, not a rendered map and not an offline routing package.
- MBTiles provides map tiles; it does not by itself provide a routing graph.
- A GeoPackage can contain multiple GIS layers; inspect the actual layers rather than assuming a specific schema.
- The files are general Iraq map data, not an official year-specific mawkeb registry.
- Do not invent missing coordinates, service details, operating hours, or mawkeb locations.

## Attribution

© OpenStreetMap contributors. Data is available under the Open Database License (ODbL). Preserve attribution and review ODbL obligations before redistributing derived databases.
