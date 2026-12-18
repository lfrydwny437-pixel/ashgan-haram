"""Builds the offline pedestrian routing graph for ALL OF IRAQ (format AHRG v2) plus the Arbaeen walking
corridors layer from the Geofabrik Iraq extract.

    python3 build_iraq_graph.py <iraq.osm.pbf> <iraq.wkt> <out_dir>

Outputs (in out_dir):
  ped-graph-v2.bin            AHRG v2 graph (see MAP_DATA.md); stored uncompressed in the APK and memory-mapped
  arbaeen-corridors.geojson   corridor lines (Najaf–Karbala "Ya Husayn" road, Basra–, Baghdad–, Hilla–Karbala …)
                              + estimated pole ("عمود") points along the Najaf–Karbala road
Requires: pyosmium, shapely>=2, numpy, scipy.
"""
import osmium, struct, math, sys, collections, json, hashlib, os
import numpy as np
from shapely import wkt as shp_wkt
from shapely import contains_xy, prepare
import scipy.sparse as sp
from scipy.sparse.csgraph import dijkstra

PBF, WKT, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
os.makedirs(OUT, exist_ok=True)
IRAQ = shp_wkt.loads(open(WKT).read()).buffer(0.02)   # ~2 km margin so border towns keep their streets
prepare(IRAQ)
MINLON, MINLAT, MAXLON, MAXLAT = IRAQ.bounds

# class -> walking cost factor index (device: CLASS_FACTOR v2)
CLASS = {'footway': 0, 'pedestrian': 0, 'path': 0, 'living_street': 0, 'corridor': 0, 'steps': 1,
         'residential': 2, 'service': 2, 'unclassified': 2, 'road': 2, 'cycleway': 2,
         'tertiary': 3, 'tertiary_link': 3,
         'secondary': 4, 'secondary_link': 4, 'primary': 4, 'primary_link': 4,
         'trunk': 5, 'trunk_link': 5}
CORRIDOR_CLASS = 6
# Desert/farm tracks are left out (they are most of rural Iraq's OSM ways and pilgrims walk on roads); see MAP_DATA.md.
NOACCESS = {'no', 'private'}
SKIP_SERVICE = {'driveway', 'parking_aisle', 'drive-through', 'emergency_access'}


class H(osmium.SimpleHandler):
    def __init__(s):
        super().__init__(); s.ways = []; s.coords = {}

    def way(s, w):
        t = w.tags; hw = t.get('highway')
        if hw not in CLASS: return
        if hw == 'service' and t.get('service', '') in SKIP_SERVICE: return
        foot = t.get('foot', '')
        if foot in ('no', 'use_sidepath'): return
        if t.get('access', '') in NOACCESS and foot not in ('yes', 'designated', 'permissive'): return
        if t.get('area') == 'yes' and hw != 'pedestrian': return
        refs = []
        try:
            for n in w.nodes:
                refs.append(n.ref); s.coords[n.ref] = (n.lat, n.lon)
        except osmium.InvalidLocationError:
            return
        if len(refs) < 2: return
        s.ways.append((refs, CLASS[hw]))


h = H(); h.apply_file(PBF, locations=True, idx='flex_mem')
print('ways', len(h.ways), 'coords', len(h.coords), flush=True)

# keep only nodes inside Iraq (+margin)
refs_all = np.fromiter(h.coords.keys(), dtype=np.int64, count=len(h.coords))
ll = np.array([h.coords[r] for r in refs_all])
inside = contains_xy(IRAQ, ll[:, 1], ll[:, 0])
inset = set(refs_all[inside].tolist())
print('inside', len(inset), flush=True)
del refs_all, ll, inside

use = collections.Counter()
for refs, _ in h.ways:
    for i, r in enumerate(refs): use[r] += 2 if i in (0, len(refs) - 1) else 1


def dist(a, b):
    la1, lo1 = a; la2, lo2 = b; R = 6371008.8
    p1 = math.radians(la1); p2 = math.radians(la2); dl = math.radians(lo2 - lo1); dp_ = p2 - p1
    x = math.sin(dp_ / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * R * math.asin(math.sqrt(x))


def perp(p, a, b):
    k = math.cos(math.radians(a[0]))
    ax, ay = a[1] * k * 111320, a[0] * 110540; bx, by = b[1] * k * 111320, b[0] * 110540; px, py = p[1] * k * 111320, p[0] * 110540
    dx, dy = bx - ax, by - ay; L = dx * dx + dy * dy
    if L == 0: return math.hypot(px - ax, py - ay)
    t = max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / L)); return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def dp(pts, eps):
    if len(pts) < 3: return list(range(len(pts)))
    keep = [False] * len(pts); keep[0] = keep[-1] = True; st = [(0, len(pts) - 1)]
    while st:
        i, j = st.pop(); best = -1; bi = -1
        for k in range(i + 1, j):
            d = perp(pts[k], pts[i], pts[j])
            if d > best: best, bi = d, k
        if best > eps: keep[bi] = True; st += [(i, bi), (bi, j)]
    return [i for i, k in enumerate(keep) if k]


EPS = 5.0
idx = {}; nodes = []
def nid(r):
    v = idx.get(r)
    if v is None: v = idx[r] = len(nodes); nodes.append(h.coords[r])
    return v

E = {}   # (u,v) u<v -> (L, cls)
for refs, cls in h.ways:
    # cut the way where it leaves Iraq
    run = []
    runs = []
    for r in refs:
        if r in inset: run.append(r)
        else:
            if len(run) >= 2: runs.append(run)
            run = []
    if len(run) >= 2: runs.append(run)
    for rr in runs:
        start = 0
        for i in range(1, len(rr)):
            if i == len(rr) - 1 or use[rr[i]] > 1:
                part = rr[start:i + 1]
                kept = [part[k] for k in dp([h.coords[r] for r in part], EPS)]
                for a, b in zip(kept, kept[1:]):
                    if a == b: continue
                    u = nid(a); v = nid(b)
                    # true length along the original geometry between kept points
                    L = dist(h.coords[a], h.coords[b])
                    key = (u, v) if u < v else (v, u)
                    old = E.get(key)
                    if old is None or old[0] > L: E[key] = (L, cls)
                start = i
print('nodes', len(nodes), 'undirected edges', len(E), flush=True)
del h.ways

n = len(nodes)
eu = np.fromiter((k[0] for k in E), dtype=np.int32, count=len(E))
ev = np.fromiter((k[1] for k in E), dtype=np.int32, count=len(E))
eL = np.fromiter((x[0] for x in E.values()), dtype=np.float64, count=len(E))
ec = np.fromiter((x[1] for x in E.values()), dtype=np.int32, count=len(E))
del E
lat = np.array([p[0] for p in nodes]); lon = np.array([p[1] for p in nodes])
del nodes

# connected components; keep components with >= 30 nodes
A = sp.coo_matrix((np.ones(len(eu)), (eu, ev)), shape=(n, n)).tocsr()
ncomp, labels = sp.csgraph.connected_components(A, directed=False)
sizes = np.bincount(labels)
keepnode = sizes[labels] >= 30
print('components', ncomp, 'largest', sizes.max(), 'kept nodes', keepnode.sum(), flush=True)

# ---------------- Arbaeen corridors: shortest paths on main roads towards Imam Husayn shrine
W_CORR = np.where(ec >= 4, 1.0, np.where(ec == 3, 1.4, 2.2))   # prefer primary/trunk/secondary like walking pilgrims do
G = sp.coo_matrix((np.concatenate([eL * W_CORR, eL * W_CORR]), (np.concatenate([eu, ev]), np.concatenate([ev, eu]))), shape=(n, n)).tocsr()

def nearest(la, lo):
    d = (lat - la) ** 2 + ((lon - lo) * math.cos(math.radians(la))) ** 2
    d[~keepnode] = 1e9
    return int(np.argmin(d))

HUSAYN = (32.6164, 44.0324)
STARTS = {
    'najaf': ('طریق یا حسین: نجف ← کربلا', 'طريق يا حسين: النجف ← كربلاء', 'Ya Husayn road: Najaf → Karbala', (31.9958, 44.3146)),
    'basra': ('بصره ← کربلا', 'البصرة ← كربلاء', 'Basra → Karbala', (30.5085, 47.7804)),
    'baghdad': ('بغداد (کاظمین) ← کربلا', 'بغداد (الكاظمية) ← كربلاء', 'Baghdad (Kadhimiya) → Karbala', (33.3797, 44.3383)),
    'hilla': ('حله ← کربلا', 'الحلة ← كربلاء', 'Hilla → Karbala', (32.4836, 44.4209)),
    'kut': ('کوت ← کربلا', 'الكوت ← كربلاء', 'Kut → Karbala', (32.5128, 45.8182)),
    'nasiriyah': ('ناصریه ← کربلا', 'الناصرية ← كربلاء', 'Nasiriyah → Karbala', (31.0439, 46.2577)),
    'diwaniyah': ('دیوانیه ← کربلا', 'الديوانية ← كربلاء', 'Diwaniyah → Karbala', (31.9890, 44.9255)),
    'samarra': ('سامرا ← کربلا', 'سامراء ← كربلاء', 'Samarra → Karbala', (34.1988, 43.8740)),
}
target = nearest(*HUSAYN)
dist_to, pred = dijkstra(G, directed=False, indices=target, return_predecessors=True)
corr_edges = set()
features = []
paths = {}
for key, (fa, ar, en, (la, lo)) in STARTS.items():
    s = nearest(la, lo)
    if not np.isfinite(dist_to[s]): print('no corridor for', key); continue
    path = [s]
    while path[-1] != target:
        p = pred[path[-1]]
        if p < 0: break
        path.append(int(p))
    paths[key] = path
    for a, b in zip(path, path[1:]): corr_edges.add((a, b) if a < b else (b, a))
    coords = [[round(float(lon[i]), 6), round(float(lat[i]), 6)] for i in path]
    km = sum(dist((lat[a], lon[a]), (lat[b], lon[b])) for a, b in zip(path, path[1:])) / 1000
    features.append({'type': 'Feature', 'properties': {'id': key, 'kind': 'corridor', 'name_fa': fa, 'name_ar': ar, 'name_en': en,
                                                         'km': round(km, 1)}, 'geometry': {'type': 'LineString', 'coordinates': coords}})
    print('corridor', key, round(km, 1), 'km', len(path), 'nodes', flush=True)

# mark corridor edges (class 6 = preferred, factor 1.0)
for i in range(len(eu)):
    a, b = int(eu[i]), int(ev[i])
    if (a, b) in corr_edges: ec[i] = CORRIDOR_CLASS

# ---------------- estimated poles ("عمود") along the Najaf–Karbala road
# OSM has a few signed pole numbers on this road; the poles are ~50 m apart. We fit the pole number to the distance
# along the corridor (least squares over the signed anchors) and publish every pole as an ESTIMATE.
ANCHORS = [(1, 32.0615038, 44.3190552), (68, 32.0918724, 44.3215786), (127, 31.9350384, 44.4433706), (583, 32.3185919, 44.2706613)]
poles = []
if 'najaf' in paths:
    path = paths['najaf']
    cum = [0.0]
    for a, b in zip(path, path[1:]): cum.append(cum[-1] + dist((lat[a], lon[a]), (lat[b], lon[b])))
    P = np.array([[lat[i], lon[i]] for i in path])
    usable = []
    for num, la, lo in ANCHORS:
        d2 = (P[:, 0] - la) ** 2 + ((P[:, 1] - lo) * math.cos(math.radians(la))) ** 2
        k = int(np.argmin(d2)); off = math.sqrt(d2[k]) * 111000
        if off < 300: usable.append((num, cum[k]))
        print('anchor', num, 'offset m', round(off), 'along km', round(cum[k] / 1000, 2))
    if len(usable) >= 2:
        nums = np.array([u[0] for u in usable], float); ds = np.array([u[1] for u in usable])
        slope, icpt = np.polyfit(nums, ds, 1)   # metres per pole, metres at pole 0
        print('pole spacing m', round(slope, 1), 'offset', round(icpt))
        if 35 <= slope <= 70:
            total = cum[-1]; k = 0
            num = 1
            while True:
                d = icpt + slope * num
                if d > total: break
                while k < len(cum) - 2 and cum[k + 1] < d: k += 1
                t = (d - cum[k]) / max(1e-6, cum[k + 1] - cum[k])
                a, b = path[k], path[k + 1]
                features.append({'type': 'Feature', 'properties': {'kind': 'pole', 'n': num, 'major': 1 if num % 50 == 0 else 0},
                                 'geometry': {'type': 'Point', 'coordinates': [round(float(lon[a] + t * (lon[b] - lon[a])), 6), round(float(lat[a] + t * (lat[b] - lat[a])), 6)]}})
                poles.append(num); num += 1
print('poles', len(poles))
json.dump({'type': 'FeatureCollection', 'properties': {'source': 'OpenStreetMap contributors (ODbL), iraq-261201; corridors computed; poles estimated'},
           'features': features}, open(os.path.join(OUT, 'arbaeen-corridors.geojson'), 'w'), ensure_ascii=False, separators=(',', ':'))

# ---------------- write AHRG v2 (directed CSR, spatially ordered)
order = np.nonzero(keepnode)[0]
xs = ((lon[order] - MINLON) * 20000).astype(np.int64); ys = ((lat[order] - MINLAT) * 20000).astype(np.int64)
zc = np.zeros(len(order), dtype=np.int64)
for b in range(18):
    zc |= ((xs >> b) & 1) << (2 * b) | ((ys >> b) & 1) << (2 * b + 1)
order = order[np.argsort(zc, kind='stable')]
remap = np.full(n, -1, dtype=np.int64); remap[order] = np.arange(len(order))
N = len(order)
src = np.concatenate([remap[eu], remap[ev]]); dst = np.concatenate([remap[ev], remap[eu]])
dm = np.maximum(1, np.round(np.concatenate([eL, eL]) * 10)).astype(np.int64)
cls = np.concatenate([ec, ec]).astype(np.int64)
ok = (src >= 0) & (dst >= 0)
src, dst, dm, cls = src[ok], dst[ok], dm[ok], cls[ok]
o = np.lexsort((dst, src))
src, dst, dm, cls = src[o], dst[o], dm[o], cls[o]
first = np.zeros(N + 1, dtype=np.int64); np.add.at(first, src + 1, 1); first = np.cumsum(first)
packed = (cls << 24) | np.minimum(dm, 0xFFFFFF)
latE6 = np.round(lat[order] * 1e6).astype('<i4'); lonE6 = np.round(lon[order] * 1e6).astype('<i4')
path_out = os.path.join(OUT, 'ped-graph-v2.bin')
with open(path_out, 'wb') as f:
    f.write(b'AHRG'); f.write(struct.pack('<HHii', 2, 0, N, len(dst)))
    f.write(struct.pack('<4i', *[int(x * 1e6) for x in (MINLAT, MINLON, MAXLAT, MAXLON)]))
    f.write(latE6.tobytes()); f.write(lonE6.tobytes())
    f.write(first.astype('<i4').tobytes()); f.write(dst.astype('<i4').tobytes()); f.write(packed.astype('<i4').tobytes())
print('graph nodes', N, 'directed edges', len(dst), 'bytes', os.path.getsize(path_out))
print('sha256', hashlib.sha256(open(path_out, 'rb').read()).hexdigest())
