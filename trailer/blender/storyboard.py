"""Renders a storyboard of the trailer: small frames at chosen real times, then labelled contact sheets.

python trailer/blender/storyboard.py <file.blend> <out_dir> [t1 t2 ...] [--res 480] [--samples 4]
"""
import sys
import time
from pathlib import Path

import bpy

args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
blend, out = args[0], Path(args[1])
rest = args[2:]
res = 480
samples = 4
times = []
i = 0
while i < len(rest):
    if rest[i] == "--res":
        res = int(rest[i + 1]); i += 2; continue
    if rest[i] == "--samples":
        samples = int(rest[i + 1]); i += 2; continue
    times.append(float(rest[i])); i += 1
out.mkdir(parents=True, exist_ok=True)
bpy.ops.wm.open_mainfile(filepath=blend)
sc = bpy.context.scene
sc.render.resolution_x = res
sc.render.resolution_y = int(res * 9 / 16)
sc.render.resolution_percentage = 100
sc.eevee.taa_render_samples = samples
files = []
for t in times:
    f = int(round(1 + t * sc.render.fps))
    sc.frame_set(f)
    p = out / f"f{f:05d}.png"
    sc.render.filepath = str(p)
    t0 = time.time()
    bpy.ops.render.render(write_still=True)
    print(f"SB frame {f} t={t:.2f} {time.time() - t0:.1f}s", flush=True)
    files.append((t, f, p))

from PIL import Image, ImageDraw
cols = 4
per = 16
for s in range(0, len(files), per):
    grp = files[s:s + per]
    w, h = res, int(res * 9 / 16)
    rows = (len(grp) + cols - 1) // cols
    sheet = Image.new("RGB", (cols * w, rows * (h + 16)), (20, 20, 20))
    d = ImageDraw.Draw(sheet)
    for k, (t, f, p) in enumerate(grp):
        im = Image.open(p).convert("RGB")
        x, y = (k % cols) * w, (k // cols) * (h + 16)
        sheet.paste(im, (x, y))
        d.text((x + 4, y + h + 2), f"t={t:.2f}s  f{f}", fill=(255, 255, 255))
    sheet.save(out / f"sheet_{s // per:02d}.jpg", quality=88)
print("SB done", flush=True)
