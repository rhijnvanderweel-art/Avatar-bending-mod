"""Renders the frames the game's own poser made (PoseFrames.java, run by run.sh) with the build script's preview
materials, onto a ground, with the action's target (red) and the rider (yellow), into one contact sheet. Run with the
Blender venv's python: render_frames.py <frames dir> <sheet.jpg> [comma-separated frame numbers]."""
import gzip, json, struct, sys
from pathlib import Path
import numpy as np

REPO = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(REPO / "tools/blender"))
import abx  # noqa: E402
import build_koizilla as bk  # noqa: E402
import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402

frames_dir = Path(sys.argv[1])
out = Path(sys.argv[2])
only = sys.argv[3].split(",") if len(sys.argv) > 3 else None


def read_abr(path):
    d = gzip.decompress(path.read_bytes())
    o = 4
    def i32():
        nonlocal o; v = struct.unpack_from(">i", d, o)[0]; o += 4; return v
    def utf():
        nonlocal o; n = struct.unpack_from(">H", d, o)[0]; o += 2; s = d[o:o + n].decode(); o += n; return s
    nb = i32()
    for _ in range(nb):
        utf(); o += 2 + 12
    nm = i32()
    for _ in range(nm):
        utf(); o += 2 + 12
    nv = i32()
    rec = np.dtype([("p", ">f4", 3), ("n", "i1", 3), ("uv", ">f4", 2), ("c", ">u4"), ("b", "u1", 4), ("w", "u1", 4), ("f", "u1")])
    arr = np.frombuffer(d, rec, nv, o)
    o += nv * rec.itemsize
    groups = {}
    for _ in range(i32()):
        name = utf(); n = i32()
        groups[name] = np.frombuffer(d, ">i4", n, o).astype(int).reshape(-1, 3); o += n * 4
    c = arr["c"].astype(np.int64)
    C = np.stack([(c >> 16) & 255, (c >> 8) & 255, c & 255, (c >> 24) & 255], axis=1).astype(float)
    return {"groups": groups, "UV": arr["uv"].astype(float), "C": C, "V": arr["p"].astype(float)}


model = read_abr(REPO / "src/main/resources/assets/avatarbending/models/rig/koizilla.abr")
manifest = json.loads((frames_dir / "manifest.json").read_text())
scene = abx.reset_scene("frames")
abx.setup_render(scene, 360, 440, 10)
abx.sky(scene, top=(0.02, 0.04, 0.09), bottom=(0.05, 0.08, 0.14), strength=0.8)
ground = abx.box("ground", (40, 40, 0.02), (0, 0, -0.01), abx.material("ground", (0.10, 0.16, 0.07), roughness=0.9))
mark = abx.box("target", (0.06, 0.06, 0.06), (0, 0, 0), abx.material("mark", (1.0, 0.1, 0.05), emission=8.0))
rider = abx.box("rider", (0.018, 0.009, 0.054), (0, 0, 0), abx.material("rider", (1.0, 0.85, 0.6), emission=6.0))
cam = abx.link(bpy.data.objects.new("cam", bpy.data.cameras.new("cam")))
cam.data.lens = 40
views = {"front": ((0.0, 7.4, 1.9), (0, 0, 1.55)), "front3q": ((4.8, 5.6, 2.4), (0, 0.6, 1.4)), "side": ((-7.4, 1.6, 1.3), (0, 1.0, 1.0))}
images, labels, objs = [], [], []
for i, f in enumerate(manifest):
    if only and str(i) not in only:
        continue
    pos = np.frombuffer((frames_dir / f["file"]).read_bytes(), "<f4").reshape(-1, 3).astype(float)
    for o in objs:
        bpy.data.objects.remove(o)
    objs = [bk.to_blender(model, f"k{i}", pos), bk.to_blender(model, f"k{i}s", pos, groups=("skirt",)),
            bk.to_blender(model, f"k{i}m", pos, groups=("membrane",))]
    cx, cy, cz = f["core"]
    rider.location = (-cx, cz, cy)
    tx, ty, tz = f["target"]
    mark.location = (-tx, tz, ty)
    mark.hide_render = abs(tx) + abs(ty) + abs(tz) < 1e-3
    at, look = views[f["view"]]
    cam.location = at
    abx.look_at(cam, Vector(look))
    images.append(abx.render(scene, out.parent / "frames_png" / f"{i:02d}.png", cam))
    labels.append(f"{i}: {f['label']}  (crouch {f['crouch']:.2f}, bow {np.degrees(f['bow']):.0f})")
abx.contact_sheet(images, 4, out, labels)
print("sheet", out)
