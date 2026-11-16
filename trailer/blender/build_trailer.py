"""Builds the whole trailer scene and saves trailer/out/avatar_bending_trailer.blend.

Run with Blender as a Python module (bpy 5.2, Python 3.13):   python trailer/blender/build_trailer.py [--preview]
or with Blender itself:                                        blender -b -P trailer/blender/build_trailer.py

Order: textures → voxel world (numpy) → characters → choreography keys → rig sampling → effects → world meshes →
cameras → compositor grade → audio strips → save. Also writes trailer/out/cues.json (event times for the sound).
"""
from __future__ import annotations

import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import bpy  # noqa: E402

import anim  # noqa: E402
import chars  # noqa: E402
import look  # noqa: E402
import particles as P  # noqa: E402
import shots  # noqa: E402
import story as ST  # noqa: E402
import story_fx  # noqa: E402
import tex  # noqa: E402
import world as W  # noqa: E402
import worldbuild  # noqa: E402
from common import AUDIO, FPS, OUT  # noqa: E402

PREVIEW = "--preview" in sys.argv


def log(msg, t0=[time.time()]):
    print(f"[{time.time() - t0[0]:7.1f}s] {msg}", flush=True)


def camera_tree(w: W.World):
    """The tree the opening shot is filmed from: a trunk beside the path with a branch under the camera."""
    w._tree(6, -131, "oak", h=6)
    for x in (4, 5):
        w.set(x, -132, 5, W.OAK_LOG)
    for (x, y, z) in [(4, -134, 6), (4, -128, 5), (4, -127, 6)]:
        w.set(x, y, z, W.OAK_LEAVES, replace=False)


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    sc = bpy.context.scene
    sc.name = "Avatar Bending Trailer"
    OUT.mkdir(parents=True, exist_ok=True)
    tex.make_all()
    log("textures")
    w = W.World()
    camera_tree(w)
    w.clear_plants_near(3.0, -131.5, 1.5)
    log("world generated")

    look.render_settings(sc, preview=PREVIEW)
    sc.frame_start = 1
    sc.frame_end = int(round(shots.END * FPS))
    sc.render.fps = FPS

    cc = bpy.data.collections.new("Characters")
    sc.collection.children.link(cc)
    C = {}
    for n in ("aang", "katara", "toph", "zuko", "azula"):
        C[n] = chars.build(n, cc, glow=(n == "aang"))
    log("characters")

    s = ST.Story(w, C)
    s.wave_root = s.toph_ride()
    s.toph_fight1()
    s.zuko_fight1()
    hits = s.katara_fight1()
    s.zuko_blocks(hits)
    mid = s.toph_dust()
    s.regroup(mid)
    s.aang()
    s.zuko_vs_aang()
    s.katara_vs_toph()
    s.happy()
    s.tension()
    s.awakening()
    anim.K.write()
    anim.K.ch.clear()
    log("choreography keyed")

    # the story clock (slow motion) for particles and text
    keys = []
    for f in range(sc.frame_start, sc.frame_end + 2, 2):
        keys.append((f, anim.story_from_real((f - 1) / FPS)))
    P.key_clock(keys)
    P.real_clock()

    rig = story_fx.Rig(C)
    fx_out = story_fx.build(s, C, w)
    anim.K.write()
    anim.K.ch.clear()
    log("effects")

    sh = shots.Shots(s, rig, w, s.events)
    sh.plan()
    cams = bpy.data.collections.new("Cameras")
    sc.collection.children.link(cams)
    sh.build(cams)
    look.make_sky(sc)
    look.make_sun(sc)
    look.make_haze(sc)
    look.compositor(sc)
    sh.grade(sc, s.events["eyes_open"]["real"])
    anim.K.write()
    anim.K.ch.clear()
    log("cameras + grade")

    # keep plants out of the way of low cameras, then mesh the world
    for x in sh.list:
        for (cx, cy, cz) in x["cams"][::3]:
            if cz - w.ground_z(cx, cy) < 1.7:
                w.clear_plants_near(cx, cy, 1.4)
    full, lod = worldbuild.build(w, sc)
    worldbuild.set_visibility(full, lod, [(int(round(1 + x["t0"] * FPS)), x["cams"]) for x in sh.list])
    anim.K.write()
    anim.K.ch.clear()
    log("world meshes")

    # cue sheet for the sound design (real seconds)
    cues = {k: dict(v, real=v.get("real", anim.real_from_story(v["t"]))) for k, v in s.events.items()}
    cues["_shots"] = [dict(name=x["name"], t0=x["t0"], t1=x["t1"]) for x in sh.list]
    cues["_fireballs"] = dict(launch=[ST.T_FB1] + list(s.fb_times), hit=[ST.T_HIT1] + list(s.defl_times))
    cues["_whip"] = [l["t"] for l in s.whip_lashes]
    cues["_spikes"] = list(s.spike_times)
    (OUT / "cues.json").write_text(json.dumps(cues, indent=1, default=lambda o: list(o)))

    # sound strips (if the mix exists)
    add_audio(sc)

    sc.frame_set(1)
    if not PREVIEW:
        # ready for a full-quality render on a computer with a graphics card
        sc.render.resolution_x, sc.render.resolution_y = 1920, 1080
        sc.eevee.taa_render_samples = 32
        sc.eevee.shadow_resolution_scale = 1.0
        sc.eevee.volumetric_tile_size = "4"
        sc.render.use_sequencer = False
        try:
            if hasattr(sc.render.image_settings, "media_type"):
                sc.render.image_settings.media_type = "VIDEO"
            sc.render.image_settings.file_format = "FFMPEG"
            sc.render.ffmpeg.format = "MPEG4"
            sc.render.ffmpeg.codec = "H264"
            sc.render.ffmpeg.constant_rate_factor = "HIGH"
            sc.render.ffmpeg.audio_codec = "AAC"
            sc.render.ffmpeg.audio_bitrate = 192
            sc.render.filepath = "//avatar_bending_trailer_render.mp4"
        except Exception as e:
            print("video output not set:", e)
            sc.render.filepath = "//frames/"
    path = OUT / ("avatar_bending_trailer_preview.blend" if PREVIEW else "avatar_bending_trailer.blend")
    bpy.ops.file.pack_all()
    bpy.ops.wm.save_as_mainfile(filepath=str(path), compress=True)
    log(f"saved {path}")


def add_audio(sc):
    stems = [("Music", AUDIO / "music.ogg", 1), ("Sound Effects", AUDIO / "sfx.ogg", 2), ("Ambience", AUDIO / "ambience.ogg", 3)]
    if not any(p.exists() for _, p, _ in stems):
        return
    if sc.sequence_editor is None:
        sc.sequence_editor_create()
    se = sc.sequence_editor
    strips = se.strips if hasattr(se, "strips") else se.sequences
    for name, p, ch in stems:
        if p.exists():
            st = strips.new_sound(name, str(p), channel=ch, frame_start=1)
    sc.render.ffmpeg.audio_codec = "AAC"


if __name__ == "__main__":
    main()
