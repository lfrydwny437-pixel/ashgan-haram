// Offline render check with MapLibre Native (Node binding) using exactly the app's style, MBTiles, glyphs and sprites.
// node render_check.js <assetsDir> <mbtiles> <style.json> <corridors.geojson> <outDir> name:lat:lon:zoom [...]
// Writes <outDir>/<name>.raw (RGBA) + prints tile stats (requested/served/missing) per view.
const mbgl = require('@maplibre/maplibre-gl-native');
const { DatabaseSync } = require('node:sqlite');
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const [assets, mbtiles, stylePath, corridors, outDir, ...views] = process.argv.slice(2);
const db = new DatabaseSync(mbtiles, { readOnly: true });
const q = db.prepare('SELECT tile_data FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=?');
let stats = { req: 0, ok: 0, empty: 0 };
let style = fs.readFileSync(stylePath, 'utf8')
  .replace('__CORRIDOR_NAME_FIELD__', 'name_fa').replace('__POLE_WORD__', 'عمود');
style = JSON.parse(style);
style.sources['versatiles-shortbread'] = { type: 'vector', tiles: ['mbt://{z}/{x}/{y}'], minzoom: 0, maxzoom: 14 };
style.sources['arbaeen'].data = JSON.parse(fs.readFileSync(corridors, 'utf8'));
style.glyphs = 'glyph://{fontstack}/{range}';
style.sprite = 'sprite://base';
// app overlay layers (same as MapScreen.kt): clustered service points + holy places
if (!process.env.NO_GEOJSON) {
const svc = JSON.parse(fs.readFileSync(path.join(assets, 'osm/service-points-iraq.json'), 'utf8'));
style.sources['svc'] = { type: 'geojson', cluster: true, clusterRadius: 46, clusterMaxZoom: 15,
  data: { type: 'FeatureCollection', features: svc.rows.map(r => ({ type: 'Feature', properties: { kind: r[1], name: r[4] }, geometry: { type: 'Point', coordinates: [r[3], r[2]] } })) } };
const colors = { water: '#4FA3E0', medical: '#E06C6C', pharmacy: '#5FC48A', toilet: '#9C8FD6', food: '#E0A64F', accommodation: '#C98BD9', mosque: '#E5B65D', police: '#6C8FE0', rest: '#8FB8A8', transport: '#B5AA98' };
const match = ['match', ['get', 'kind']]; for (const [k, v] of Object.entries(colors)) match.push(k, v); match.push('#B5AA98');
style.layers.push(
  { id: 'svc-cluster', type: 'circle', source: 'svc', filter: ['has', 'point_count'], minzoom: 8,
    paint: { 'circle-color': '#201B15', 'circle-stroke-color': '#C99A43', 'circle-stroke-width': 1.5,
      'circle-radius': ['step', ['get', 'point_count'], 12, 20, 15, 100, 19, 500, 23] } },
  { id: 'svc-cluster-count', type: 'symbol', source: 'svc', filter: ['has', 'point_count'], minzoom: 8,
    layout: { 'text-field': ['get', 'point_count_abbreviated'], 'text-font': ['noto_sans_bold'], 'text-size': 11, 'text-allow-overlap': true },
    paint: { 'text-color': '#E5B65D' } },
  { id: 'svc-layer', type: 'circle', source: 'svc', filter: ['!', ['has', 'point_count']], minzoom: 8,
    paint: { 'circle-color': match, 'circle-radius': ['interpolate', ['linear'], ['zoom'], 12, 3.5, 17, 8], 'circle-stroke-color': '#080807', 'circle-stroke-width': 1.2 } });
const holy = JSON.parse(fs.readFileSync(path.join(__dirname, 'holy-places.json'), 'utf8'));
style.sources['holy'] = { type: 'geojson', data: { type: 'FeatureCollection', features: holy.map(h => ({ type: 'Feature', properties: { name: h.fa, major: h.major ? 1 : 0 }, geometry: { type: 'Point', coordinates: [h.lon, h.lat] } })) } };
style.layers.push({ id: 'holy-dot', type: 'circle', source: 'holy', paint: { 'circle-radius': 9, 'circle-color': '#151310', 'circle-stroke-color': '#C99A43', 'circle-stroke-width': 2 } },
  { id: 'holy-label', type: 'symbol', source: 'holy', filter: ['any', ['==', ['get', 'major'], 1], ['>=', ['zoom'], 9]],
    layout: { 'text-field': ['get', 'name'], 'text-font': ['noto_sans_bold'], 'text-size': 13, 'text-offset': [0, 1.2], 'text-anchor': 'top', 'text-optional': true },
    paint: { 'text-color': '#E5B65D', 'text-halo-color': '#080807', 'text-halo-width': 1.6 } });
} else {
  // GeoJSON sources crash this sandbox's MapLibre Native build (SIGILL); render base tiles only, overlays are drawn by render_overlay.py
  delete style.sources['iraq-mask']; delete style.sources['arbaeen'];
  style.layers = style.layers.filter(l => l.source !== 'iraq-mask' && l.source !== 'arbaeen');
}

function request(req, cb) {
  try {
    const u = req.url; if (process.env.DBG) console.log("req", u.slice(0,80));
    if (u.startsWith('mbt://')) {
      const [z, x, y] = u.slice(6).split('/').map(Number);
      stats.req++;
      const row = q.get(z, x, (1 << z) - 1 - y);
      if (!row) { stats.empty++; return cb(); }
      stats.ok++;
      return cb(null, { data: zlib.gunzipSync(Buffer.from(row.tile_data)) });
    }
    if (u.startsWith('glyph://')) {
      const [font, range] = u.slice(8).split('/');
      const f = path.join(assets, 'glyphs', decodeURIComponent(font).split(',')[0], range + '.pbf');
      return fs.existsSync(f) ? cb(null, { data: fs.readFileSync(f) }) : cb();
    }
    if (u.startsWith('sprite://')) {
      const f = path.join(assets, 'sprites', u.slice(9).replace('base', 'base'));
      return fs.existsSync(f) ? cb(null, { data: fs.readFileSync(f) }) : cb();
    }
    cb(new Error('unexpected url ' + u));
  } catch (e) { cb(e); }
}
(async () => {
  for (const v of views) {
    const [name, lat, lon, zoom] = v.split(':');
    stats = { req: 0, ok: 0, empty: 0 };
    const map = new mbgl.Map({ request, ratio: 1 });
    map.load(style);
    await new Promise((res, rej) => map.render({ zoom: +zoom, center: [+lon, +lat], width: 512, height: 512 }, (err, buf) => {
      if (err) return rej(err);
      fs.writeFileSync(path.join(outDir, name + '.raw'), buf); res();
    }));
    map.release();
    console.log(name, JSON.stringify(stats));
  }
})().catch(e => { console.error(e); process.exit(1); });
