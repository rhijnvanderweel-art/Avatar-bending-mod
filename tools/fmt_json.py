#!/usr/bin/env python3
"""Pretty-prints JSON files with 2-space indent but keeps arrays of numbers/strings on one line (easier to tune)."""
import json
import re
import sys
from collections import OrderedDict


def fmt(obj) -> str:
    text = json.dumps(obj, indent=2, ensure_ascii=False)
    # collapse arrays whose items are all scalars
    pattern = re.compile(r'\[\s*\n((?:\s*(?:-?\d[\d.eE+-]*|"[^"\n]*"|true|false|null),?\s*\n)+)\s*\]')
    return pattern.sub(lambda m: "[" + ", ".join(x.strip().rstrip(",") for x in m.group(1).strip().split("\n")) + "]", text) + "\n"


if __name__ == "__main__":
    for path in sys.argv[1:]:
        data = json.load(open(path, encoding="utf-8"), object_pairs_hook=OrderedDict)
        open(path, "w", encoding="utf-8").write(fmt(data))
