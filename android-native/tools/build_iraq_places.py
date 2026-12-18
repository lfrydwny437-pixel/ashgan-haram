"""Extracts, for ALL OF IRAQ, from the Geofabrik extract:
  service-points-iraq.json   service points (water, toilets, medical, pharmacy, mosques, police, lodging, food, shelters,
                             bus stations) as compact rows [id, cat, lat, lon, name]
  search-index.tsv           offline destination search: kind \t latE5 \t lonE5 \t names (name | name:ar | name:fa | name:en …)
                             places (cities, towns, villages, suburbs, neighbourhoods), named POIs and named streets
                             (one entry per street name per ~1.5 km cell)

    python3 build_iraq_places.py <iraq.osm.pbf> <iraq.wkt> <out_dir>
"""
import osmium, sys, json, os, math, collections
from shapely import wkt as shp_wkt, contains_xy, prepare
import shapely.wkb as W

PBF, WKT, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
IRAQ = shp_wkt.loads(open(WKT).read()).buffer(0.01); prepare(IRAQ)


def cat_of(t):
    a = t.get('amenity'); tour = t.get('tourism')
    if a in ('drinking_water', 'water_point') or t.get('man_made') == 'water_tap': return 'water'
    if a == 'toilets': return 'toilet'
    if a in ('hospital', 'clinic', 'doctors') or t.get('healthcare') in ('hospital', 'clinic', 'centre'): return 'medical'
    if a == 'pharmacy' or t.get('healthcare') == 'pharmacy': return 'pharmacy'
    if a == 'place_of_worship' and t.get('religion', 'muslim') == 'muslim': return 'mosque'
    if a == 'police': return 'police'
    if tour in ('hotel', 'guest_house', 'hostel', 'motel'): return 'accommodation'
    if a == 'shelter': return 'rest'
    if a in ('bus_station',) or t.get('public_transport') == 'station': return 'transport'
    if a in ('restaurant', 'fast_food', 'food_court'): return 'food'
    return None


def names(t):
    out = []
    for k in ('name', 'name:ar', 'name:fa', 'name:en', 'alt_name', 'official_name', 'name:ckb', 'old_name'):
        v = t.get(k)
        if v:
            v = v.replace('\t', ' ').replace('|', ' ').strip()
            if v and v not in out: out.append(v[:80])
    return out


PLACE_KIND = {'city': 'city', 'town': 'town', 'village': 'village', 'suburb': 'suburb', 'neighbourhood': 'hood', 'quarter': 'hood', 'hamlet': 'village'}
POI_KIND_KEYS = ('amenity', 'tourism', 'historic', 'healthcare', 'leisure')

svc = []
search = []
streets = collections.defaultdict(list)   # (name, cell) -> [lat, lon, count]
fab = osmium.geom.WKBFactory()


class H(osmium.SimpleHandler):
    def node(s, n):
        if not n.tags: return
        s.item(n.tags, n.location.lat, n.location.lon, 'n%d' % n.id)

    def area(s, a):
        t = a.tags
        if not (cat_of(t) or t.get('place') or t.get('amenity') or t.get('tourism') or t.get('historic')): return
        if not t.get('name') and not cat_of(t): return
        try:
            g = W.loads(fab.create_multipolygon(a), hex=True); c = g.representative_point()
        except Exception:
            return
        s.item(t, c.y, c.x, ('w%d' if a.from_way() else 'r%d') % a.orig_id())

    def way(s, w):
        t = w.tags; hw = t.get('highway'); nm = t.get('name')
        if not hw or not nm or hw in ('motorway', 'motorway_link', 'construction', 'proposed'): return
        try:
            ns = list(w.nodes); mid = ns[len(ns) // 2]; la, lo = mid.lat, mid.lon
        except Exception:
            return
        key = (nm, int(la / 0.015), int(lo / 0.015))
        if key not in streets: streets[key] = [la, lo, names(t)]

    def item(s, t, la, lo, oid):
        if not contains_xy(IRAQ, lo, la): return
        c = cat_of(t)
        if c:
            svc.append(['osm-' + oid, c, round(la, 6), round(lo, 6), t.get('name', '')[:80]])
        nm = names(t)
        if not nm: return
        p = t.get('place')
        if p in PLACE_KIND: kind = PLACE_KIND[p]
        elif c: kind = c
        elif t.get('amenity') == 'place_of_worship' or t.get('historic') in ('tomb', 'shrine', 'memorial'): kind = 'religious'
        elif any(k in t for k in POI_KIND_KEYS): kind = 'poi'
        else: return
        search.append((kind, la, lo, nm))


H().apply_file(PBF, locations=True, idx='flex_mem')
for (nm, _, _), (la, lo, nms) in streets.items():
    if contains_xy(IRAQ, lo, la): search.append(('street', la, lo, nms))

os.makedirs(OUT, exist_ok=True)
json.dump({'schemaVersion': 2, 'source': 'OpenStreetMap contributors (ODbL-1.0), extract iraq-261201.osm.pbf; nodes and areas inside Iraq',
           'note': 'Real OSM objects; not verified on the ground. Seasonal mawkibs are NOT included.',
           'fields': ['id', 'cat', 'lat', 'lon', 'name'], 'rows': svc},
          open(os.path.join(OUT, 'service-points-iraq.json'), 'w'), ensure_ascii=False, separators=(',', ':'))
order = {'city': 0, 'town': 1, 'religious': 2, 'suburb': 3, 'medical': 4, 'village': 5, 'hood': 6}
search.sort(key=lambda r: (order.get(r[0], 9), r[3][0]))
with open(os.path.join(OUT, 'search-index.tsv'), 'w') as f:
    for kind, la, lo, nm in search:
        f.write('%s\t%d\t%d\t%s\n' % (kind, round(la * 1e5), round(lo * 1e5), '|'.join(nm)))
print('service points', len(svc), collections.Counter(r[1] for r in svc))
print('search entries', len(search), collections.Counter(r[0] for r in search))
for fn in ('service-points-iraq.json', 'search-index.tsv'):
    print(fn, os.path.getsize(os.path.join(OUT, fn)))
