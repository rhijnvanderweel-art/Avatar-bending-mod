#!/usr/bin/env python3
"""Generates every synthesized placeholder sound (.ogg Vorbis) and records it in tools/manifest_sounds.json.

Run from the repository root:  python3 tools/gen_sounds.py
Sounds that can be built from vanilla sound files are NOT made here; they are defined in sounds.json by
pointing at vanilla .ogg files (see SOUNDS.md). This script only covers what vanilla cannot.
"""
from __future__ import annotations

import json
import sys
import zlib
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import synth as s  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
SOUNDS = ROOT / "src/main/resources/assets/avatarbending/sounds"

REGISTRY: list[tuple[str, str, str, callable]] = []


def sound(name: str, category: str, description: str):
    def deco(fn):
        REGISTRY.append((name, category, description, fn))
        return fn
    return deco


# =================================================================== UI

@sound("ui/click", "UI", "Pixel button click")
def ui_click():
    body = s.osc(0.05, 1900, 900, "square") * s.env_exp(0.05, 0.001, 0.012)
    tick = s.highpass(s.white(0.02), 3000) * s.env_exp(0.02, 0.0005, 0.003)
    return s.fade(s.mix((body, 0.7, 0), (tick, 0.4, 0)))


@sound("ui/hover", "UI", "Soft tick when the mouse moves over a button or tab")
def ui_hover():
    return s.fade(s.osc(0.035, 2600, 2400, "sine") * s.env_exp(0.035, 0.001, 0.008))


@sound("dialogue/blip", "Spirit World dialogue", "One letter appearing in the spirit dialogue box (pitched per speaker in code)")
def dialogue_blip():
    tone = s.osc(0.045, 520, 500, "tri") * s.env_exp(0.045, 0.002, 0.018)
    return s.fade(s.lowpass(tone, 3000))


def main() -> None:
    manifest = []
    for name, category, description, fn in REGISTRY:
        s.seed(zlib.crc32(name.encode()))
        data = np.asarray(fn(), dtype=np.float64)
        path = SOUNDS / f"{name}.ogg"
        s.write_ogg(data, path)
        manifest.append({"path": str(path.relative_to(ROOT)), "category": category, "description": description,
                         "seconds": round(len(data) / s.SR, 3)})
    out = ROOT / "tools/manifest_sounds.json"
    out.write_text(json.dumps(sorted(manifest, key=lambda e: e["path"]), indent=1) + "\n")
    print(f"generated {len(manifest)} sounds")


if __name__ == "__main__":
    main()
