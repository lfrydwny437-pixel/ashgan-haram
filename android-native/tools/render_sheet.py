"""Converts render_check.js RGBA dumps to PNG and builds a labelled contact sheet.
python3 render_sheet.py <outDir> <sheet.png> name1 name2 ... (rows of 4)"""
import sys, os
from PIL import Image, ImageDraw, ImageFont
out, sheet, *names = sys.argv[1:]
S = 512; T = 256
ims = []
for n in names:
    raw = open(os.path.join(out, n + '.raw'), 'rb').read()
    im = Image.frombytes('RGBA', (S, S), raw)
    # MapLibre Native returns premultiplied RGBA; the background is opaque so this is the final colour
    im.convert('RGB').save(os.path.join(out, n + '.png'))
    ims.append((n, im.convert('RGB').resize((T, T), Image.LANCZOS)))
cols = 4; rows = (len(ims) + cols - 1) // cols
sh = Image.new('RGB', (cols * (T + 6) + 6, rows * (T + 26) + 6), (8, 8, 7))
d = ImageDraw.Draw(sh)
for i, (n, im) in enumerate(ims):
    x = 6 + (i % cols) * (T + 6); y = 6 + (i // cols) * (T + 26)
    sh.paste(im, (x, y + 20)); d.text((x + 4, y + 4), n, fill=(229, 182, 93))
sh.save(sheet); print(sheet, sh.size)
