"""Renders the trailer's frames to PNG, resumable: frames already on disk are skipped.

python trailer/blender/render_frames.py <file.blend> <frames_dir> <first> <last> [--step N --offset K]

With --step/--offset several processes can share one range (process k renders frames first+k, first+k+N, ...).
"""
import os
import sys
import time
from pathlib import Path

import bpy

args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
blend, out = args[0], Path(args[1])
first, last = int(args[2]), int(args[3])
step, offset = 1, 0
if "--step" in args:
    step = int(args[args.index("--step") + 1])
if "--offset" in args:
    offset = int(args[args.index("--offset") + 1])
out.mkdir(parents=True, exist_ok=True)
bpy.ops.wm.open_mainfile(filepath=blend)
sc = bpy.context.scene
if "--res" in args:
    w, h = args[args.index("--res") + 1].split("x")
    sc.render.resolution_x, sc.render.resolution_y = int(w), int(h)
if "--samples" in args:
    sc.eevee.taa_render_samples = int(args[args.index("--samples") + 1])
if "--shadow" in args:
    sc.eevee.shadow_resolution_scale = float(args[args.index("--shadow") + 1])
if "--fast" in args:
    # settings for a computer without a graphics card (software OpenGL): coarser haze, opaque leaf shadows
    ee = sc.eevee
    ee.volumetric_tile_size = "8"
    ee.volumetric_samples = 32
    ee.volumetric_shadow_samples = 8
    for m in bpy.data.materials:
        if m.name in ("Leaves", "Plants"):
            m.use_transparent_shadow = False
sc.render.resolution_percentage = 100
if hasattr(sc.render.image_settings, "media_type"):
    sc.render.image_settings.media_type = "IMAGE"
sc.render.image_settings.file_format = "PNG"
sc.render.image_settings.color_mode = "RGB"
done = 0
t_start = time.time()
for f in range(first + offset, last + 1, step):
    p = out / f"{f:05d}.png"
    if p.exists() and p.stat().st_size > 1000:
        continue
    sc.frame_set(f)
    sc.render.filepath = str(p) + ".tmp.png"
    t0 = time.time()
    bpy.ops.render.render(write_still=True)
    os.replace(str(p) + ".tmp.png", p)
    done += 1
    el = time.time() - t_start
    print(f"RENDER frame {f} {time.time() - t0:.1f}s  ({done} done, {el / done:.1f}s avg)", flush=True)
print("RENDER finished", flush=True)
