#!/usr/bin/env python3
"""Builds ASSETS_TODO.md from the texture/sound manifests plus the list of placeholders still to come.

Run from the repository root after the generators:  python3 tools/gen_assets_todo.py
"""
from __future__ import annotations

import json
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# Placeholders that later phases will generate. Moved out of this list automatically once they exist.
PLANNED = {
    "UI": [
        "Spirit World mini-game bar, marker, target zone; dialogue box, speaker portraits for Tui and La",
    ],
    "Items": [
        "Waterskin (empty / full), Wind Staff GUI icon, Wind Staff 3D hand model texture (closed and open wings)",
        "Bloodbending scroll, Firebending scroll, Lightning bending scroll",
        "Spawn eggs for the five hostile benders (tinted vanilla template, no texture needed)",
    ],
    "Entities and effects": [
        "Tui and La fish (spirit oasis), spirit Tui and La (glowing see-through variant)",
        "Hostile bender skins: a few per element + Fire Nation soldier",
        "Effect textures: air swirl, water surface, ice, fire (orange + blue), lightning, stone, dust",
        "Particles: air puff, water drop, ice shard, ember (orange + blue), spark, dust, stone chip",
        "Stone armor and stone fist overlays, ice shell, avatar-state eye glow",
    ],
    "Blocks": [
        "Spirit oasis stone, spirit oasis water, spirit grass (Spirit World island)",
    ],
    "Synthesized sounds": [
        "Status: avatar state start/end",
        "Spirit World: enter, leave, ambience loop, mini-game tick/success/fail, dialogue open/close, option hover/choose, trade confirm",
        "Ability layers vanilla cannot cover (per element, added with each element phase)",
    ],
}


def main() -> None:
    entries = []
    for name in ("manifest_textures.json", "manifest_sounds.json"):
        f = ROOT / "tools" / name
        if f.exists():
            entries += json.loads(f.read_text())
    by_cat = defaultdict(list)
    for e in entries:
        by_cat[e["category"]].append(e)

    lines = [
        "# Assets to replace",
        "",
        "Every texture and synthesized sound in the mod is a **placeholder** made by a script. Replace a file by",
        "dropping your own file at the same path (same size for textures, mono .ogg for sounds). Models and textures",
        "are separate files, so a texture can be swapped without touching any model.",
        "",
        "Regenerate placeholders: `python3 tools/gen_textures.py`, `python3 tools/gen_sounds.py`, then",
        "`python3 tools/gen_assets_todo.py` to rebuild this list. (Sounds made from vanilla sound files are listed in",
        "`SOUNDS.md`, not here.)",
        "",
        "## Generated placeholders",
        "",
    ]
    for cat in sorted(by_cat):
        lines += [f"### {cat}", "", "| File | What it is |", "|---|---|"]
        for e in sorted(by_cat[cat], key=lambda e: e["path"]):
            lines.append(f"| `{e['path']}` | {e['description']} |")
        lines.append("")
    lines += ["## Still to come (generated in later phases)", ""]
    for cat, items in PLANNED.items():
        lines.append(f"### {cat}")
        lines.append("")
        lines += [f"- {i}" for i in items]
        lines.append("")
    (ROOT / "ASSETS_TODO.md").write_text("\n".join(lines))
    print(f"ASSETS_TODO.md: {len(entries)} generated placeholders")


if __name__ == "__main__":
    main()
