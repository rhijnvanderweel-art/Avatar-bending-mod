#!/usr/bin/env python3
"""Generates the "Bending" advancement tab (data/avatarbending/advancement/bending/*.json) and the item model that
gives every achievement its own icon.

Each achievement lists the phase that builds what it needs; only achievements up to ACTIVE_PHASE are written, so the
tab never shows something that cannot be earned yet. Run from the repository root: python3 tools/gen_advancements.py
"""
from __future__ import annotations

import json
from collections import OrderedDict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "src/main/resources/data/avatarbending"
ASSETS = ROOT / "src/main/resources/assets/avatarbending"
NS = "avatarbending"
ACTIVE_PHASE = 11

TASK, GOAL, CHALLENGE = "task", "goal", "challenge"


def bending(event: str, min_value: float | None = None) -> dict:
    cond = OrderedDict(event=event)
    if min_value is not None:
        cond["min"] = min_value
    return OrderedDict(trigger=f"{NS}:bending", conditions=cond)


def location(structure: str) -> dict:
    # 26.3 format (as vanilla's adventuring_time): one entity_properties condition, component-style predicate keys
    return OrderedDict(trigger="minecraft:location", conditions=OrderedDict(
        player=OrderedDict(type="minecraft:entity_properties", entity="this",
                           predicate={"minecraft:location": OrderedDict(structures=f"{NS}:{structure}")})))


# id: (parent, frame, hidden, phase, criteria)
ACHIEVEMENTS: "OrderedDict[str, tuple]" = OrderedDict([
    ("choose_your_path", (None, TASK, False, 2, {"choose": bending("choose_element")})),
    ("fighting_stance", ("choose_your_path", TASK, False, 2, {"fight": bending("fighting_mode")})),
    ("four_in_one", ("choose_your_path", TASK, False, 2, {"avatar": bending("choose_avatar")})),
    ("grand_tour", ("choose_your_path", GOAL, False, 11, {
        "fire_temple": location("fire_temple"), "northern_water_tribe": location("northern_water_tribe"),
        "hamas_village": location("hamas_village"), "irohs_tea_camp": location("irohs_tea_camp")})),
    ("true_blue", ("choose_your_path", CHALLENGE, True, 2, {"blue": bending("blue_fire")})),
    ("first_bend", ("fighting_stance", TASK, False, 2, {"bend": bending("first_bend")})),
    ("running_on_empty", ("first_bend", TASK, False, 2, {"empty": bending("stamina_empty")})),
    ("armor_is_optional", ("first_bend", TASK, False, 4, {"armor": bending("armor_hit")})),
    ("duel", ("first_bend", TASK, False, 9, {"defeat": bending("defeat_bender")})),
    ("apprentice", ("first_bend", TASK, False, 2, {"three": bending("unlock_count", 3)})),
    ("wind_at_your_back", ("first_bend", TASK, False, 4, {"ride": bending("scooter_distance", 200)})),
    ("chill_out", ("first_bend", TASK, False, 7, {"freeze": bending("deep_freeze")})),
    ("sparks_fly", ("first_bend", TASK, False, 5, {"ignite": bending("fireball_ignite")})),
    ("skyscraper", ("first_bend", GOAL, False, 6, {"pillar": bending("pillar_height", 101)})),
    ("outnumbered", ("duel", GOAL, False, 9, {"five": bending("outnumbered")})),
    ("elemental_master", ("apprentice", CHALLENGE, False, 2, {"master": bending("element_master")})),
    ("moonlit", ("chill_out", GOAL, False, 7, {"moon": bending("full_moon_use")})),
    ("high_noon", ("sparks_fly", CHALLENGE, False, 5, {"noon": bending("noon_blast")})),
    ("glowing_eyes", ("four_in_one", CHALLENGE, False, 8, {"state": bending("avatar_state")})),
    ("ancient_knowledge", ("grand_tour", GOAL, False, 10, {"scroll": bending("scroll_learned")})),
    ("beyond_the_veil", ("grand_tour", GOAL, False, 11, {"enter": bending("spirit_world")})),
    ("lightning_obeys", ("ancient_knowledge", CHALLENGE, False, 5, {"learn": bending("lightning_learned")})),
    ("strings_attached", ("ancient_knowledge", GOAL, False, 7, {"puppet": bending("puppet_mob")})),
    ("a_fair_trade", ("beyond_the_veil", CHALLENGE, True, 11, {"trade": bending("fair_trade")})),
    # round 8 (decision 115)
    ("ungrateful_with_a_blessing", ("true_blue", CHALLENGE, True, 11, {"refuse": bending("blue_fire_refused")})),
    ("full_potential", ("glowing_eyes", GOAL, False, 11, {"one": bending("full_potential", 1)})),
    ("the_avatar_whole", ("full_potential", CHALLENGE, False, 11, {"four": bending("full_potential", 4)})),
])


def icon(name: str) -> dict:
    return OrderedDict(id=f"{NS}:achievement_icon",
                       components={"minecraft:custom_model_data": OrderedDict(strings=[name])})


def active_parent(name: str) -> str | None:
    """Nearest ancestor that is already active, so the tree stays connected while later phases are missing."""
    parent = ACHIEVEMENTS[name][0]
    while parent is not None and ACHIEVEMENTS[parent][3] > ACTIVE_PHASE:
        parent = ACHIEVEMENTS[parent][0]
    return parent


def write_advancements() -> list[str]:
    folder = DATA / "advancement/bending"
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob("*.json"):
        old.unlink()
    written = []
    for name, (parent, frame, hidden, phase, criteria) in ACHIEVEMENTS.items():
        if phase > ACTIVE_PHASE:
            continue
        display = OrderedDict(
            icon=icon(name),
            title=OrderedDict(translate=f"advancements.{NS}.{name}.title"),
            description=OrderedDict(translate=f"advancements.{NS}.{name}.description"),
            frame=frame, show_toast=True, announce_to_chat=True, hidden=hidden)
        adv = OrderedDict()
        p = active_parent(name)
        if p is not None:
            adv["parent"] = f"{NS}:bending/{p}"
        else:
            display["background"] = f"{NS}:gui/advancements/backgrounds/bending"
        adv["display"] = display
        adv["criteria"] = criteria
        if len(criteria) > 1:
            adv["requirements"] = [[c] for c in criteria]
        adv["rewards"] = OrderedDict(function=f"{NS}:achievement_sound")
        (folder / f"{name}.json").write_text(json.dumps(adv, indent=2) + "\n")
        written.append(name)
    return written


def write_reward_function() -> None:
    folder = DATA / "function"
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "achievement_sound.mcfunction").write_text(
        "# Played to a player when they earn a Bending achievement (cosmetic only).\n"
        f"playsound {NS}:ui.achievement master @s ~ ~ ~ 0.8 1\n")


def write_icon_models() -> None:
    cases = []
    for name in ACHIEVEMENTS:
        model = f"{NS}:item/achievement/{name}"
        (ASSETS / "models/item/achievement").mkdir(parents=True, exist_ok=True)
        (ASSETS / f"models/item/achievement/{name}.json").write_text(json.dumps(OrderedDict(
            parent="minecraft:item/generated", textures=OrderedDict(layer0=model)), indent=2) + "\n")
        cases.append(OrderedDict(when=name, model=OrderedDict(type="minecraft:model", model=model)))
    definition = OrderedDict(model=OrderedDict(
        type="minecraft:select", property="minecraft:custom_model_data", index=0, cases=cases,
        fallback=OrderedDict(type="minecraft:model", model=f"{NS}:item/achievement/choose_your_path")))
    (ASSETS / "items").mkdir(parents=True, exist_ok=True)
    (ASSETS / "items/achievement_icon.json").write_text(json.dumps(definition, indent=2) + "\n")


def main() -> None:
    written = write_advancements()
    write_reward_function()
    write_icon_models()
    print(f"phase {ACTIVE_PHASE}: {len(written)} of {len(ACHIEVEMENTS)} achievements active: {', '.join(written)}")


if __name__ == "__main__":
    main()
