#!/usr/bin/env python3
"""Writes assets/avatarbending/lang/en_us.json from tools/lang_base.py plus the sound subtitles (tools/sound_defs.py)."""
import json
import sys
from collections import OrderedDict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import lang_base  # noqa: E402
import sound_defs  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/avatarbending/lang/en_us.json"


def main() -> None:
    lang = OrderedDict(lang_base.L)
    for snd in sound_defs.SOUNDS:
        lang["subtitles.avatarbending." + snd.id] = snd.subtitle or snd.trigger.split("(")[0].strip()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")
    print(f"en_us.json: {len(lang)} entries")


if __name__ == "__main__":
    main()
