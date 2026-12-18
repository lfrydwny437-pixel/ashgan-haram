"""Builds app/src/main/assets/map/style-iraq.json from the VersaTiles "eclipse" style (style-eclipse.json):
 - tile source: the bundled all-Iraq Shortbread MBTiles (placeholder __MBTILES_URL__, filled in on the phone)
 - mask: everything outside Iraq is dimmed (inline GeoJSON, Iraq border simplified to ~300 m) + a thin gold border
 - Arbaeen walking corridors (GeoJSON file placeholder __CORRIDORS_URL__) as a toggleable layer group "arbaeen-*"
Usage: python3 build_style.py <style-eclipse.json> <iraq-mask.geojson> <out style-iraq.json>
"""
import json, sys
src, mask_path, out = sys.argv[1:4]
s = json.load(open(src))
mask = json.load(open(mask_path))
s['name'] = 'Ashgan Haram — Iraq (eclipse)'
s['sources']['iraq-mask'] = {'type': 'geojson', 'data': mask, 'tolerance': 0.6}
s['sources']['arbaeen'] = {'type': 'geojson', 'data': '__CORRIDORS_URL__'}
layers = s['layers']
# corridor lines go below the labels; the mask goes above every base layer (outside Iraq fades, labels included).
first_label = next(i for i, l in enumerate(layers) if l['id'].startswith('label-'))
mask_layers = [
    {'id': 'iraq-mask', 'type': 'fill', 'source': 'iraq-mask', 'filter': ['==', ['get', 'kind'], 'mask'],
     'paint': {'fill-color': '#080807', 'fill-opacity': 0.78}},
    {'id': 'iraq-border-glow', 'type': 'line', 'source': 'iraq-mask', 'filter': ['==', ['get', 'kind'], 'border'],
     'paint': {'line-color': '#C99A43', 'line-opacity': 0.25, 'line-width': ['interpolate', ['linear'], ['zoom'], 4, 3, 10, 6], 'line-blur': 3}},
    {'id': 'iraq-border', 'type': 'line', 'source': 'iraq-mask', 'filter': ['==', ['get', 'kind'], 'border'],
     'paint': {'line-color': '#C99A43', 'line-opacity': 0.8, 'line-width': ['interpolate', ['linear'], ['zoom'], 4, 0.8, 10, 1.6]}},
]
corridor_layers = [
    {'id': 'arbaeen-casing', 'type': 'line', 'source': 'arbaeen', 'filter': ['==', ['get', 'kind'], 'corridor'],
     'layout': {'line-cap': 'round', 'line-join': 'round'},
     'paint': {'line-color': '#2A1E0C', 'line-width': ['interpolate', ['linear'], ['zoom'], 5, 3, 10, 6, 16, 12]}},
    {'id': 'arbaeen-line', 'type': 'line', 'source': 'arbaeen', 'filter': ['==', ['get', 'kind'], 'corridor'],
     'layout': {'line-cap': 'round', 'line-join': 'round'},
     'paint': {'line-color': '#4F9B70', 'line-dasharray': [2, 1.2], 'line-width': ['interpolate', ['linear'], ['zoom'], 5, 1.5, 10, 3, 16, 6]}},
    {'id': 'arbaeen-pole-dot', 'type': 'circle', 'source': 'arbaeen', 'minzoom': 13,
     'filter': ['all', ['==', ['get', 'kind'], 'pole'], ['any', ['>=', ['zoom'], 15.5], ['==', ['%', ['get', 'n'], 10], 0]]],
     'paint': {'circle-radius': 3, 'circle-color': '#E5B65D', 'circle-stroke-color': '#080807', 'circle-stroke-width': 1}},
    {'id': 'arbaeen-pole-label', 'type': 'symbol', 'source': 'arbaeen', 'minzoom': 11,
     'filter': ['all', ['==', ['get', 'kind'], 'pole'], ['any', ['==', ['get', 'major'], 1], ['all', ['>=', ['zoom'], 13.5], ['==', ['%', ['get', 'n'], 10], 0]], ['>=', ['zoom'], 16]]],
     'layout': {'text-field': ['concat', '__POLE_WORD__ ', ['to-string', ['get', 'n']]], 'text-font': ['noto_sans_bold'], 'text-size': 11,
                'text-offset': [0, 1.0], 'text-anchor': 'top', 'text-optional': True},
     'paint': {'text-color': '#E5B65D', 'text-halo-color': '#080807', 'text-halo-width': 1.4}},
    {'id': 'arbaeen-name', 'type': 'symbol', 'source': 'arbaeen', 'minzoom': 7, 'filter': ['==', ['get', 'kind'], 'corridor'],
     'layout': {'symbol-placement': 'line', 'text-field': ['get', '__CORRIDOR_NAME_FIELD__'], 'text-font': ['noto_sans_bold'], 'text-size': 12,
                'symbol-spacing': 400},
     'paint': {'text-color': '#8FD3A8', 'text-halo-color': '#080807', 'text-halo-width': 1.6}},
]
s['layers'] = layers[:first_label] + corridor_layers[:3] + layers[first_label:] + mask_layers + corridor_layers[3:]
json.dump(s, open(out, 'w'), ensure_ascii=False, separators=(',', ':'))
print('layers', len(s['layers']))
