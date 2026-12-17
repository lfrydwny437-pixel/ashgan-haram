"""Builds the offline pedestrian routing graph for the Karbala–Najaf area from the OSM PBF.
Output: ped-graph-v1.bin (little-endian). See android-native/MAP_DATA.md for the format."""
import osmium, struct, math, sys, collections, json, hashlib
PBF='/workspace/work/mapdata/data/iraq/raw/iraq-261201.osm.pbf'
BB=(43.8,31.8,44.6,32.8)
OUT=sys.argv[1] if len(sys.argv)>1 else 'ped-graph-v1.bin'
# class -> cost factor index (0..7); the device multiplies length by FACTOR[class]
CLASS={'footway':0,'pedestrian':0,'path':0,'steps':1,'living_street':0,'corridor':0,'cycleway':2,
 'residential':2,'service':2,'unclassified':2,'track':3,'road':2,
 'tertiary':3,'tertiary_link':3,'secondary':4,'secondary_link':4,'primary':4,'primary_link':4,
 'trunk':5,'trunk_link':5}
NOACCESS={'no','private'}
class H(osmium.SimpleHandler):
    def __init__(s):
        super().__init__(); s.ways=[]; s.coords={}; s.names={}
    def way(s,w):
        t=w.tags; hw=t.get('highway')
        if hw not in CLASS: return
        foot=t.get('foot','')
        if foot in ('no','use_sidepath') : return
        if t.get('access','') in NOACCESS and foot not in ('yes','designated','permissive'): return
        if t.get('area')=='yes' and hw!='pedestrian': return
        refs=[]; inb=False
        try:
            for n in w.nodes:
                refs.append(n.ref); s.coords[n.ref]=(n.lat,n.lon)
                if BB[0]<=n.lon<=BB[2] and BB[1]<=n.lat<=BB[3]: inb=True
        except osmium.InvalidLocationError: return
        if not inb or len(refs)<2: return
        s.ways.append((refs,CLASS[hw]))
h=H(); h.apply_file(PBF,locations=True,idx='flex_mem')
print('ways',len(h.ways))
use=collections.Counter()
for refs,_ in h.ways:
    for i,r in enumerate(refs): use[r]+= 2 if i in (0,len(refs)-1) else 1
def dist(a,b):
    la1,lo1=a; la2,lo2=b; R=6371008.8
    p1=math.radians(la1);p2=math.radians(la2);dl=math.radians(lo2-lo1);dp=p2-p1
    x=math.sin(dp/2)**2+math.cos(p1)*math.cos(p2)*math.sin(dl/2)**2
    return 2*R*math.asin(math.sqrt(x))
def perp(p,a,b):
    # metres, local equirectangular
    k=math.cos(math.radians(a[0]))
    ax,ay=a[1]*k*111320,a[0]*110540; bx,by=b[1]*k*111320,b[0]*110540; px,py=p[1]*k*111320,p[0]*110540
    dx,dy=bx-ax,by-ay; L=dx*dx+dy*dy
    if L==0: return math.hypot(px-ax,py-ay)
    t=max(0,min(1,((px-ax)*dx+(py-ay)*dy)/L)); return math.hypot(px-(ax+t*dx),py-(ay+t*dy))
def dp(pts,eps):
    if len(pts)<3: return pts
    keep=[False]*len(pts); keep[0]=keep[-1]=True; st=[(0,len(pts)-1)]
    while st:
        i,j=st.pop(); best=-1;bi=-1
        for k in range(i+1,j):
            d=perp(pts[k],pts[i],pts[j])
            if d>best: best,bi=d,k
        if best>eps: keep[bi]=True; st+=[(i,bi),(bi,j)]
    return [p for p,k in zip(pts,keep) if k]
EPS=2.5
idx={}; nodes=[]
def nid(r):
    if r not in idx: idx[r]=len(nodes); nodes.append(h.coords[r])
    return idx[r]
adj=collections.defaultdict(dict)
segs=0
for refs,cls in h.ways:
    # split at junctions (use>1) so junctions are always kept
    start=0
    for i in range(1,len(refs)):
        if i==len(refs)-1 or use[refs[i]]>1:
            part=refs[start:i+1]
            pts=[(r,h.coords[r]) for r in part]
            # DP on coordinates, keep refs
            kept=dp([p for _,p in pts],EPS)
            kr=[]; j=0
            for r,p in pts:
                if j<len(kept) and p==kept[j]: kr.append(r); j+=1
            for a,b in zip(kr,kr[1:]):
                if a==b: continue
                u=nid(a); v=nid(b); L=dist(h.coords[a],h.coords[b])
                key_cls=cls
                if v not in adj[u] or adj[u][v][0]>L:
                    adj[u][v]=(L,key_cls); adj[v][u]=(L,key_cls); segs+=1
            start=i
n=len(nodes)
# keep largest connected component(s): drop components smaller than 30 nodes
comp=[-1]*n; sizes=[]
for s0 in range(n):
    if comp[s0]!=-1: continue
    c=len(sizes); st=[s0]; comp[s0]=c; k=0
    while st:
        u=st.pop(); k+=1
        for v in adj[u]:
            if comp[v]==-1: comp[v]=c; st.append(v)
    sizes.append(k)
keepc={c for c,s in enumerate(sizes) if s>=30}
order=[i for i in range(n) if comp[i] in keepc]
# spatial sort (Hilbert-ish via z-order) for cache locality
def z(i):
    la,lo=nodes[i]; x=int((lo-43.0)*20000); y=int((la-31.0)*20000)
    r=0
    for b in range(17): r|=((x>>b)&1)<<(2*b)|((y>>b)&1)<<(2*b+1)
    return r
order.sort(key=z)
remap={o:i for i,o in enumerate(order)}
N=len(order)
first=[0]*(N+1); edges=[]
for i,o in enumerate(order):
    first[i]=len(edges)
    for v,(L,c) in sorted(adj[o].items(), key=lambda kv: remap.get(kv[0],0)):
        if v in remap:
            dm=max(1,int(round(L*10)))
            edges.append((remap[v], (c<<24)|dm))
first[N]=len(edges)
lat=[int(round(nodes[o][0]*1e6)) for o in order]; lon=[int(round(nodes[o][1]*1e6)) for o in order]
with open(OUT,'wb') as f:
    f.write(b'AHRG'); f.write(struct.pack('<HHii',1,0,N,len(edges)))
    f.write(struct.pack('<4i',*[int(x*1e6) for x in (BB[1],BB[0],BB[3],BB[2])]))
    f.write(struct.pack(f'<{N}i',*lat)); f.write(struct.pack(f'<{N}i',*lon))
    f.write(struct.pack(f'<{N+1}i',*first))
    f.write(struct.pack(f'<{len(edges)}i',*[e[0] for e in edges]))
    f.write(struct.pack(f'<{len(edges)}i',*[e[1] for e in edges]))
import os
print('nodes',N,'edges',len(edges),'components kept',len(keepc),'of',len(sizes),'largest',max(sizes),'bytes',os.path.getsize(OUT))
print('sha256',hashlib.sha256(open(OUT,'rb').read()).hexdigest())
