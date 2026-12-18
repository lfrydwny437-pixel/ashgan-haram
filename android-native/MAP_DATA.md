# Offline map data in the APK (v1.2 — all of Iraq)

Everything below is bundled in the APK and works with no internet. Source for all data: OpenStreetMap contributors (ODbL 1.0),
Geofabrik Iraq extract `iraq-261201.osm.pbf` (branch `data/iraq-map-files`).

## Vector tiles — whole Iraq, `map/iraq-v2.mbtiles` (118 MB)
- Built with **Planetiler** (Shortbread 1.0 profile) from the Geofabrik extract — a clean SQLite file (the v1 Karbala/Najaf
  subset came from a partly corrupt upload; that file is no longer used).
- Zooms 0–14 for the whole country; MapLibre over-zooms z14, so streets stay sharp to ~z18.
- GitHub refuses files over 100 MB, so the file is stored as two parts in `app/mapdata/`
  (`iraq-v2.mbtiles.part-00` 60 MB + `part-01` 58 MB) with `iraq-v2.mbtiles.sha256`
  (`893b23da577c2082db89c283c3940b7288f9cce94546f065a561a75ed1b778f5`).
  The Gradle task **`mergeIraqMap`** (runs before every build) joins the parts into
  `build/generated/mapassets/map/iraq-v2.mbtiles`, checks the SHA-256 and fails the build if it differs.
- Stored uncompressed in the APK (`noCompress "mbtiles"`); on first launch it is copied once to
  `files/maps/iraq-v2.mbtiles` with byte-accurate progress (the old `karbala-najaf-v1.mbtiles` is deleted).

## Style — `map/style-iraq.json`
VersaTiles «eclipse» (MIT), adapted by `tools/build_style.py`:
- local sources only; glyphs `asset://glyphs/…` (Noto Sans regular/bold: Latin, Arabic 0600–08FF, presentation forms),
  sprite `asset://sprites/base`;
- **outside-Iraq mask** (dark fill over everything outside the simplified Iraq border) + **gold border** line with a soft glow;
- **Arbaeen layer group** `arbaeen-*` (corridor casing/line, estimated pole dots and labels, corridor names), toggled in
  Settings → Map.
- Placeholders filled at first run by `Bootstrap.renderStyle()` for the current UI language:
  `__MBTILES_URL__` → `mbtiles://<files>/maps/iraq-v2.mbtiles`, `__CORRIDORS_URL__` → `asset://map/arbaeen-corridors.geojson`,
  `__CORRIDOR_NAME_FIELD__` → `name_fa|name_ar|name_en`, `__POLE_WORD__` → «عمود» / «Pole».
  The rendered style is cached per language (`files/maps/style-v2-<lang>.json`).

## Camera
Camera target limited to Iraq plus a small margin (28.7,38.4 → 37.7,49.0), min zoom 5.2, max 18.5. The map always opens on
Karbala (32.6168, 44.0341). GPS: `IraqArea.classify()` (point-in-polygon on the simplified border, ±2 km / ±accuracy =
NEAR_BORDER). Outside Iraq the app does not move the camera and says «شما در عراق نیستید؛ موقعیت شما خارج از محدودهٔ نقشه است».

## Holy places — `map/holy-places.json` (17)
Karbala (Imam Husayn, al-Abbas, Bayn al-Haramayn — owner's coordinates), Najaf (Imam Ali), Kadhimiya, Samarra (al-Askariyayn),
Kufa mosque, Muslim ibn Aqil, Sahla mosque, Maytham al-Tammar, Kumayl, Salman al-Farsi, Sayyid Muhammad (Sab' al-Dujayl),
Qasim ibn al-Kadhim, Zayd ibn Ali, Awn ibn Abdullah, Tiflan Muslim. Names in fa/ar/en; `major` places get bigger pins.

## Service points — `osm/service-points-iraq.json` (32,655, schema v2)
`{"fields":["id","cat","lat","lon","name"],"rows":[…]}` — OSM nodes and area centroids inside Iraq: food 8,430, mosque 6,592,
medical 6,563, accommodation 3,486, police 2,996, pharmacy 2,824, rest 564, transport 556, water 376, toilets 268.
Clustered on the map (GeoJSON clustering, radius 48 px, up to z15). Not verified on the ground; seasonal mawkibs are not in OSM.

## Search — `search/search-index.tsv` (127,042 entries)
`kind \t latE5 \t lonE5 \t name|alt|…` (places, streets and POIs of all Iraq with their Arabic/Kurdish/Persian/English names)
plus the holy places added at runtime. `SearchIndex` normalises Arabic/Persian letters, diacritics and digits and expands
Persian words to their Arabic equivalents (حرم → مرقد/عتبه/ضریح…, بیمارستان → مستشفی, خیابان → شارع…). Loaded on first search.

## Walking graph — `routing/ped-graph-v2.bin` (54.8 MB, AHRG v2)
Built by `tools/build_iraq_graph.py` for all of Iraq (+2 km margin): **1,730,086 nodes, 4,255,568 directed edges**,
sha256 `6de7d57c1494c97fd3dad31cca83f21132a56eb6feda74d66efaeb812094efd3`.
Same binary layout as v1 (header, latE6, lonE6, CSR first/target, packed = class<<24 | decimetres); class 6 = Arbaeen corridor
(cost factor 1.0, so walkers are steered onto the pilgrim roads). Stored uncompressed and **memory-mapped** straight from the APK
(no copy, no heap). A* on the device; walking time at 4.5 km/h. `Directions` turns the polyline into turn-by-turn steps; `NavProgress`
drives «follow me» (off-route > 60 m → automatic re-route, arrival < 25 m).

## Arbaeen corridors — `map/arbaeen-corridors.geojson`
8 computed corridors to Karbala: Najaf («طریق یا حسین», 79.4 km), Basra 513 km, Baghdad/Kadhimiya 104 km, Hilla 43 km, Kut 199 km,
Nasiriyah 322 km, Diwaniyah 125 km, Samarra 217 km — shortest walking paths over the graph, not official routes.
1,416 **estimated** pole («عمود») points on the Najaf–Karbala road: OSM has a few signed pole numbers; the number is fitted to
the distance along the road (~50 m apart) and every pole is labelled as an estimate.

## Render check
`docs/map-render-check-iraq.png`: Karbala, Najaf, Kadhimiya, Baghdad, Samarra, Basra, Mosul, Erbil and border areas
(Khanaqin, Kut, Amarah, Sulaymaniyah east) at z10/z14/z17 plus all of Iraq at z6, rendered offline with MapLibre Native (Node)
from the bundled tiles, style, glyphs and sprites (`tools/render_check.js`, `tools/render_sheet.py`). Renderer check, not a
phone screenshot. Older v1 checks (`map-preview-karbala-z15.png`, `map-zoom-check-z12-z17.png`, `route-*.png`) remain for reference.
