#!/usr/bin/env python3
"""The classic edition's data (decision 137): the jar without the trials of the Avatar.

The owner asked for a version with everything new but "the old avatar system": the Avatar is chosen on the element
selection screen beside the four elements, with no Potion of Trials and no trials. The classic jars are built from the
same code with `./gradlew build -Pclassic` (and `-Pclassic -Plite` for the classic lite jar). This writes what those
builds need:

  classic/excludes.txt          the resources they leave out (paths under src/main/resources, globs allowed): the
                                trials' dimension, its type, biome and timeline tag, the rooms' templates and their
                                layout (all of tools/gen_trials.py's output), and the trial achievements (every
                                advancement under The Trials Begin, itself included);
  src/classic/resources/        what they add: the edition marker (com.avatarbending.Edition looks for it).

Run it after tools/gen_trials.py and tools/gen_advancements.py (it reads their output).
"""
import json
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
DATA = RES / "data/avatarbending"
CLASSIC = ROOT / "src/classic/resources"
EXCLUDES = ROOT / "classic/excludes.txt"

# what tools/gen_trials.py writes
TRIALS_DATA = [
    "data/avatarbending/dimension/trials.json",
    "data/avatarbending/dimension_type/trials.json",
    "data/avatarbending/tags/timeline/in_trials.json",
    "data/avatarbending/worldgen/biome/trials.json",
    "data/avatarbending/structure/trials/**",
    "data/avatarbending/trials/**",
    "data/avatarbending/recipe/potion_of_trials.json",
]
# the first trial achievement: it and everything under it are the trials'
ROOT_ACHIEVEMENT = "avatarbending:bending/the_trials_begin"


def trial_achievements() -> list[str]:
    """The advancements whose line of parents reaches The Trials Begin (it included), as resource paths."""
    folder = DATA / "advancement"
    parents = {}
    for f in folder.rglob("*.json"):
        key = "avatarbending:" + f.relative_to(folder).with_suffix("").as_posix()
        parents[key] = json.loads(f.read_text()).get("parent")
    if ROOT_ACHIEVEMENT not in parents:
        raise SystemExit(f"classic: {ROOT_ACHIEVEMENT} is not among the advancements (run tools/gen_advancements.py)")

    def under(key: str) -> bool:
        seen = set()
        while key and key not in seen:
            if key == ROOT_ACHIEVEMENT:
                return True
            seen.add(key)
            key = parents.get(key)
        return False

    out = sorted(k for k in parents if under(k))
    return ["data/avatarbending/advancement/" + k.split(":", 1)[1] + ".json" for k in out]


def main():
    excludes = list(TRIALS_DATA)
    achievements = trial_achievements()
    excludes += achievements
    # nothing left in the jar may still point at what is left out
    left_out = set()
    for pattern in excludes:
        matched = list(RES.glob(pattern))
        if not matched:
            raise SystemExit(f"classic: {pattern} matches nothing under src/main/resources")
        left_out.update(p.resolve() for p in matched)
    for f in sorted(RES.joinpath("data").rglob("*.json")):
        if f.resolve() in left_out:
            continue
        text = f.read_text()
        if "avatarbending:potion_of_trials" in text or "avatarbending:trials" in text:
            raise SystemExit(f"classic: {f.relative_to(RES)} mentions the trials and is not left out")
    if CLASSIC.exists():
        shutil.rmtree(CLASSIC)
    CLASSIC.mkdir(parents=True)
    (CLASSIC / "avatarbending_classic.marker").write_text(
        "The classic edition: no trials of the Avatar; the Avatar is chosen on the selection screen (decision 137).\n")
    EXCLUDES.parent.mkdir(parents=True, exist_ok=True)
    EXCLUDES.write_text("# Written by tools/gen_classic.py (decision 137): resources the classic jars (-Pclassic) leave out.\n"
                        + "\n".join(excludes) + "\n")
    print(f"classic: {len(excludes)} patterns left out ({len(achievements)} achievements)")


if __name__ == "__main__":
    main()
