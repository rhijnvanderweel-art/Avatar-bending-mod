"""Builds everything made in Blender (decision 113): the tsunami mesh, the Earthen Moon block shape, the Avatar State
cutscenes and the sanctuary doors' cutscene (decision 118), the textured props (sanctuary doors, comet, glider), the
Stone Armor and Deep Freeze shells (decision 118), the Fire Bow's bow and arrow (decision 121) and the Avatar statues of the sanctuary and Kyoshi Island (decision
115), with their .blend files and preview pictures.

Run with Blender's Python: `python tools/blender/build_all.py` with the `bpy` module installed
(tools/requirements-blender.txt), or `blender -b -P tools/blender/build_all.py`. Each part can also run on its own.
"""
from __future__ import annotations

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import build_cutscenes  # noqa: E402
import build_earthen_moon  # noqa: E402
import build_fire_bow  # noqa: E402
import build_fire_dagger  # noqa: E402
import build_koh  # noqa: E402
import build_koizilla  # noqa: E402
import build_phoenix  # noqa: E402
import build_props  # noqa: E402
import build_shells  # noqa: E402
import build_spirits  # noqa: E402
import build_statues  # noqa: E402
import build_tentacle_combo  # noqa: E402
import build_tsunami  # noqa: E402
import build_wan_shi_tong  # noqa: E402

if __name__ == "__main__":
    build_tsunami.build()
    build_earthen_moon.build()
    build_cutscenes.build()
    build_props.build()
    build_shells.build()
    build_tentacle_combo.build()
    build_fire_bow.build()
    build_fire_dagger.build()
    build_phoenix.build()
    build_koizilla.build()
    build_statues.build()
    build_koh.build()
    build_wan_shi_tong.build()
    for name in build_spirits.SPIRITS:
        build_spirits.build_one(name)
