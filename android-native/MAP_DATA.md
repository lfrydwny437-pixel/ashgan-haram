# Offline map data in the APK

## Vector tiles — `app/src/main/assets/map/karbala-najaf.mbtiles` (~15 MB)
Derived from `data/iraq/tiles/iraq-shortbread-1.0.mbtiles` (branch `data/iraq-map-files`, LFS oid sha256 `8f59b799…a028`).

- Zooms 0–10: all of Iraq (bbox 38.78,29.0 → 49.56,37.4) for orientation.
- Zooms 11–14: Karbala, Najaf and the Najaf–Karbala corridor (bbox 43.8,31.8 → 44.6,32.8).
- The source has no zoom 15+; MapLibre over-zooms z14 tiles, so streets stay sharp to ~z18.
- Metadata (Shortbread 1.0, ODbL, OpenStreetMap contributors / Geofabrik) is kept; bounds/center/description updated.

**Source file problem found:** the uploaded MBTiles is a damaged SQLite database (`PRAGMA integrity_check` fails; some
B-tree pages are unreadable). The Karbala–Najaf z11–14 tiles all read cleanly. For the Iraq-wide z7–10 layer, tiles in
eastern Iraq (around lon 45–48) were only partly recoverable with `sqlite3 .recover`, so a few low-zoom tiles there may be
missing. Re-export or re-upload the original MBTiles to fix this; nothing in Karbala/Najaf is affected.

Reproduce (Python, standard library):
```
sqlite3 iraq-shortbread-1.0.mbtiles .recover | sqlite3 rec.mbtiles
# then copy rows from `tiles` filtered by zoom_level and tile_column/tile_row (TMS y) ranges for the two bboxes
```

## Style — `app/src/main/assets/map/style-eclipse.json`
VersaTiles style "eclipse" v9.1.3 (MIT). Changes: tile source replaced by the local MBTiles
(`mbtiles://<app files dir>/maps/...`, filled in at first run), glyphs → `asset://glyphs/{fontstack}/{range}.pbf`,
sprite → `asset://sprites/base` (sprite-id prefix `base:` removed), `sky`/`projection` removed, and the 9 `landcover-*` layers that need a separate VersaTiles landcover source were dropped. Validated with @maplibre/maplibre-gl-style-spec (0 errors). No network URLs remain.

Glyph ranges bundled (Noto Sans regular/bold): Latin, Arabic (0600–08FF), punctuation, Arabic presentation forms (FB00–FFFF).
Labels in other scripts would not render.

## Service points — `app/src/main/assets/osm/service-points.json`
4,691 real OSM nodes inside bbox 43.8,31.8 → 44.6,32.8, extracted with pyosmium from `data/iraq/raw/iraq-261201.osm.pbf`
(drinking water, toilets, hospitals/clinics/doctors, pharmacies, places of worship, police, hotels/guest houses, shelters,
bus stations, restaurants). Not verified on the ground. Seasonal mawkibs are not included; `assets/data/mawkib-catalog.json`
is still empty and the app says so.

## Shrine pins
Coordinates given by the project owner: Imam Husayn 32.6164,44.0324; al-Abbas 32.6172,44.0358; Bayn al-Haramayn = their
midpoint 32.6168,44.0341; Imam Ali (Najaf) 31.9958,44.3146.

## Render check
`docs/map-preview-karbala-z15.png` was rendered offline in the build sandbox with MapLibre Native (Node binding) from the
bundled style, glyphs, sprites and tiles, with the three Karbala pins added the same way the app does. Arabic/Persian
labels shape correctly. This is a renderer check, not a screenshot from a phone.

## Camera limits (since 1.1)
The camera target is limited to 31.75,43.75 → 32.85,44.65 (min zoom 8, max 18.5) and the map always opens on Karbala.
A GPS fix outside that box is never followed; the map shows «شما خارج از محدودهٔ نقشهٔ آفلاین هستید» with a «رفتن به کربلا» button.
The MBTiles metadata has `maxzoom 14`, so MapLibre over-zooms z14 tiles. Render check at z12–z17 (Karbala) and z15/z17 (Najaf):
`docs/map-zoom-check-z12-z17.png` (MapLibre Native/Node, same tiles, style, glyphs and sprites as the app; source min/max zoom taken from
the MBTiles metadata exactly as the Android `mbtiles://` source does). Every requested tile was served; none missing.

## Pedestrian routing graph — `app/src/main/assets/routing/ped-graph-v1.bin` (5.9 MB, ~2.6 MB compressed in the APK)
Built by `tools/build_ped_graph.py` (pyosmium) from `data/iraq/raw/iraq-261201.osm.pbf` for bbox 43.8,31.8 → 44.6,32.8.
- Ways: highway = footway, pedestrian, path, steps, living_street, corridor, cycleway, residential, service, unclassified, track, road,
  tertiary(+link), secondary(+link), primary(+link), trunk(+link). Motorways, construction/proposed and foot=no / access=private
  (unless foot=yes) are excluded. Ways are split at junctions and simplified (Douglas–Peucker, 2.5 m); components < 30 nodes dropped.
- Result: 184,334 nodes, 460,082 directed edges. sha256 `967de62481b72e047aacf5905d8942215f886499851defb9f263ae4634a7a914`.
- Format "AHRG" v1 (little-endian): header (magic, version, N, E, bbox) + latE6[N] + lonE6[N] + CSR firstEdge[N+1] + target[E] +
  packed[E] = (class << 24) | length in dm. Class → walking cost factor 1.0–1.3 (footways preferred slightly over big roads).
- The device runs A* (straight-line heuristic, admissible because factors ≥ 1). Husayn → Abbas shrine: 359 m. Imam Ali (Najaf) →
  Imam Husayn (Karbala): 79.6 km along the Najaf–Karbala road (`docs/route-najaf-karbala-z9.png`). Walking time uses 4.5 km/h.
- Known gaps: the Bayn al-Haramayn plaza is an area in OSM, not a walkable line, so routes there follow the surrounding streets;
  routes are OSM data, not verified on the ground.
