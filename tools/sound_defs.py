#!/usr/bin/env python3
"""Single source of truth for every mod sound.

Generates, from the tables below:
  - src/main/resources/assets/avatarbending/sounds.json        (sound events; registered by ModSounds)
  - src/main/resources/data/avatarbending/sound_cue/*.json      (layered cues, played by abilities on the server)
  - (subtitle strings are written into the language file by tools/gen_lang.py)
  - SOUNDS.md                                                   (one line per sound, for review)

Run from the repository root:  python3 tools/sound_defs.py
Synthesized files themselves come from tools/gen_sounds.py.
"""
from __future__ import annotations

import json
from collections import OrderedDict
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/avatarbending"
DATA = ROOT / "src/main/resources/data/avatarbending"
VANILLA_LIST = ROOT / "tools/vanilla_sound_files.txt"


@dataclass
class F:
    """One file a sound event can play (several = random choice)."""
    path: str              # "minecraft:mob/breeze/wind_burst1" or "avatarbending:ui/click"
    volume: float = 1.0
    pitch: float = 1.0


@dataclass
class S:
    id: str                # event id without namespace, e.g. "ui.click"
    category: str
    trigger: str
    files: list[F]
    volume: float = 1.0    # base volume (written into sounds.json; cue layer volumes multiply it)
    pitch: float = 1.0
    jitter: float = 0.05
    subtitle: str | None = None


@dataclass
class Layer:
    sound: str
    volume: float = 1.0
    pitch: float = 1.0
    pitch_jitter: float = 0.05
    delay: int = 0


@dataclass
class Cue:
    id: str
    trigger: str
    layers: list[Layer] = field(default_factory=list)


def synth(name: str, volume: float = 1.0) -> F:
    return F("avatarbending:" + name, volume)


def van(name: str, volume: float = 1.0, pitch: float = 1.0) -> F:
    return F("minecraft:" + name, volume, pitch)


# =============================================================================================== sounds
SOUNDS: list[S] = [
    # ---------------------------------------------------------------- UI (played on the client only)
    S("ui.click", "UI", "Button, card or skill-tree node clicked", [synth("ui/click")], 0.6),
    S("ui.hover", "UI", "Mouse moves onto a button, card, tab or node", [synth("ui/hover")], 0.35),
    S("ui.tab", "UI", "Skill tree tab switched", [synth("ui/tab")], 0.6),
    S("ui.screen_open", "UI", "Skill tree / element screen opens", [synth("ui/screen_open")], 0.7),
    S("ui.screen_close", "UI", "Skill tree / element screen closes", [synth("ui/screen_close")], 0.6),
    S("ui.fighting_on", "UI", "Fighting mode on (R)", [synth("ui/stance_on")], 0.8, subtitle="Fighting stance taken"),
    S("ui.fighting_off", "UI", "Fighting mode off (R)", [synth("ui/stance_off")], 0.7, subtitle="Fighting stance dropped"),
    S("ui.slot", "UI", "Ability slot selected (keys 1-7 or mouse wheel)", [synth("ui/slot")], 0.45),
    S("ui.sub_switch", "UI", "Sub-element hotbar switched on/off or sub slot changed (arrow keys)", [synth("ui/sub_switch")], 0.55),
    S("ui.element_chosen", "UI", "Element chosen in the selection screen", [synth("ui/element_chosen")], 0.8),
    S("ui.unlock", "UI", "Ability unlocked / avatar slot available (with the unlock toast)", [synth("ui/unlock")], 0.8),
    S("ui.unlock_level", "UI", "Second layer of the unlock sound", [van("random/levelup", 1.0, 1.4)], 0.35),
    S("ui.keybind_set", "UI", "A per-player key binding was changed", [synth("ui/keybind_set")], 0.6),
    S("ui.achievement", "UI", "A Bending achievement was earned (played with the vanilla toast)", [synth("ui/achievement")], 0.8),
    # ---------------------------------------------------------------- status (client only)
    S("status.stamina_low", "Status", "Stamina falls below the low threshold (once per drop)", [synth("status/stamina_low")], 0.6),
    S("status.stamina_empty", "Status", "Stamina reaches zero", [synth("status/stamina_empty")], 0.7),
    S("status.cooldown_ready", "Status", "An ability in the fighting hotbar comes off cooldown", [synth("status/cooldown_ready")], 0.35),
    S("status.burnout_start", "Status", "Burn-out effect starts (heard by nearby players)", [synth("status/burnout_start")], 0.9,
      subtitle="Bender burns out"),
    S("status.burnout_fizz", "Status", "Fizz layer of the burn-out start", [van("random/fizz", 1.0, 0.7)], 0.6),
    S("status.burnout_end", "Status", "Burn-out effect ends (heard by nearby players)", [synth("status/burnout_end")], 0.7,
      subtitle="Bender recovers"),
    # ---------------------------------------------------------------- failures (client only, rate limited)
    S("fail.generic", "Failure", "Ability refused for a reason without its own sound", [synth("fail/generic")], 0.45),
    S("fail.stamina", "Failure", "Not enough stamina", [synth("fail/stamina")], 0.55),
    S("fail.cooldown", "Failure", "Ability still on cooldown", [synth("fail/cooldown")], 0.5),
    S("fail.no_water", "Failure", "(W) ability without a water source in reach", [synth("fail/no_water")], 0.55),
    S("fail.burn_out", "Failure", "Tried to bend while burned out", [synth("fail/burn_out")], 0.7),
    S("fail.locked", "Failure", "Ability not unlocked yet", [synth("fail/locked")], 0.5),
    # ---------------------------------------------------------------- air (phase 4; played on the server as cues, heard nearby)
    S("air.gust", "Air", "Gust leaves the hand", [synth("air/gust")], 0.8, subtitle="Gust of wind"),
    S("air.gust_impact", "Air", "Gust, air blade or air slice hits something", [synth("air/gust_impact")], 0.7, subtitle="Wind hits"),
    S("air.vortex_loop", "Air", "Vortex Beam running (client loop on the bender)", [synth("air/vortex_loop")], 0.5, subtitle="Vortex howls"),
    S("air.scooter_start", "Air", "Air Scooter forms", [synth("air/scooter_start")], 0.7, subtitle="Air Scooter forms"),
    S("air.scooter_loop", "Air", "Air Scooter riding (client loop on the rider)", [synth("air/scooter_loop")], 0.35, subtitle="Air Scooter whirs"),
    S("air.puff_end", "Air", "Air Scooter, Vortex Beam or Sky Tempest ends", [synth("air/puff_end")], 0.6, subtitle="Air disperses"),
    S("air.charge", "Air", "Gale Slash / Stomp Burst starts charging", [synth("air/slash_charge")], 0.55, subtitle="Air gathers"),
    S("air.slash", "Air", "Gale Slash released", [synth("air/slash")], 0.8, subtitle="Air blade"),
    S("air.stomp", "Air", "Stomp Burst lands", [synth("air/stomp")], 0.9, subtitle="Air blast"),
    S("air.twister_start", "Air", "Twister forms", [synth("air/twister_start")], 0.8, subtitle="Twister forms"),
    S("air.twister_loop", "Air", "Twister spinning (client loop on the twister)", [synth("air/twister_loop")], 0.6, subtitle="Twister roars"),
    S("air.sphere_start", "Air", "Wind Sphere forms", [synth("air/sphere_start")], 0.7, subtitle="Wind Sphere forms"),
    S("air.sphere_loop", "Air", "Wind Sphere active (client loop on the holder)", [synth("air/sphere_loop")], 0.22, subtitle="Wind Sphere hums"),
    S("air.sphere_hit", "Air", "Wind Sphere absorbs a hit or a projectile", [synth("air/sphere_hit")], 0.7, subtitle="Wind Sphere absorbs"),
    S("air.sphere_pop", "Air", "Wind Sphere bursts or is dismissed", [synth("air/sphere_pop")], 0.7, subtitle="Wind Sphere bursts"),
    S("air.tempest_launch", "Air", "Sky Tempest launches the bender upwards", [synth("air/tempest_launch")], 0.9, subtitle="Bender soars"),
    S("air.tempest_slice", "Air", "Sky Tempest fires an air slice", [synth("air/tempest_slice")], 0.6, subtitle="Air slice"),
    S("air.tailwind", "Air", "Tailwind is called", [synth("air/tailwind")], 0.9, subtitle="Wind rises"),
    S("air.light_step", "Air", "Light Step softens a landing", [synth("air/light_step")], 0.5, subtitle="Soft landing"),
    S("air.v_wind_charge", "Air", "Vanilla layer: wind charge burst", [van("entity/wind_charge/wind_burst1"), van("entity/wind_charge/wind_burst2"),
                                                                       van("entity/wind_charge/wind_burst3")], 0.5),
    S("air.v_breeze_burst", "Air", "Vanilla layer: breeze wind burst", [van("mob/breeze/wind_burst1"), van("mob/breeze/wind_burst2"),
                                                                        van("mob/breeze/wind_burst3")], 0.6),
    S("air.v_whirl", "Air", "Vanilla layer: breeze whirl", [van("mob/breeze/whirl")], 0.6),
    S("air.v_charge", "Air", "Vanilla layer: breeze charging", [van("mob/breeze/charge1"), van("mob/breeze/charge2"), van("mob/breeze/charge3")], 0.5),
    S("air.v_inhale", "Air", "Vanilla layer: breeze inhale", [van("mob/breeze/inhale1"), van("mob/breeze/inhale2")], 0.5),
    S("air.v_jump", "Air", "Vanilla layer: breeze jump", [van("mob/breeze/jump1"), van("mob/breeze/jump2")], 0.6),
    S("air.v_deflect", "Air", "Vanilla layer: breeze deflect", [van("mob/breeze/deflect1"), van("mob/breeze/deflect2"), van("mob/breeze/deflect3")], 0.6),
    S("air.v_slide", "Air", "Vanilla layer: breeze slide", [van("mob/breeze/slide1"), van("mob/breeze/slide2"), van("mob/breeze/slide3"),
                                                            van("mob/breeze/slide4")], 0.5),
    S("air.v_smash", "Air", "Vanilla layer: mace ground smash", [van("item/mace/smash_ground1"), van("item/mace/smash_ground2"),
                                                                 van("item/mace/smash_ground3"), van("item/mace/smash_ground4")], 0.6),
    S("air.v_elytra", "Air", "Vanilla layer: elytra wind (Sky Tempest hover loop, Tailwind loop at a lower pitch)", [van("item/elytra/elytra_loop")], 0.35),
    # ---------------------------------------------------------------- spirit world (registered now, used in phase 11)
    S("dialogue.blip", "Spirit World", "Each letter of spirit dialogue (Tui pitch 0.75, La pitch 1.35, +-0.06)", [synth("dialogue/blip")], 0.5),
]

# =============================================================================================== cues
CUES: list[Cue] = [
    Cue("status.burnout_start", "Burn-out starts", [Layer("status.burnout_start"), Layer("status.burnout_fizz", 1.0, 0.7, 0.05, 2)]),
    Cue("status.burnout_end", "Burn-out ends", [Layer("status.burnout_end")]),
    # air
    Cue("air.gust", "Gust release frame", [Layer("air.gust"), Layer("air.v_wind_charge", 0.6, 1.5, 0.08)]),
    Cue("air.impact", "Gust / Gale Slash / air slice hits an entity", [Layer("air.gust_impact"), Layer("air.v_breeze_burst", 0.5, 1.6, 0.1)]),
    Cue("air.vortex_start", "Vortex Beam starts", [Layer("air.v_inhale", 0.8, 1.2), Layer("air.charge", 0.5, 1.4, 0.05)]),
    Cue("air.vortex_end", "Vortex Beam ends", [Layer("air.puff_end")]),
    Cue("air.scooter_start", "Air Scooter forms", [Layer("air.scooter_start"), Layer("air.v_jump", 0.5, 1.3, 0.05, 1)]),
    Cue("air.scooter_end", "Air Scooter ends (toggle off, hit, out of stamina, sneak + jump)", [Layer("air.puff_end"), Layer("air.v_slide", 0.5, 1.2)]),
    Cue("air.charge", "Gale Slash / Stomp Burst charge starts", [Layer("air.charge"), Layer("air.v_charge", 0.5, 1.1, 0.08)]),
    Cue("air.gale_slash", "Gale Slash release frame", [Layer("air.slash"), Layer("air.v_wind_charge", 0.5, 1.8, 0.1)]),
    Cue("air.stomp", "Stomp Burst release frame (foot lands)", [Layer("air.stomp"), Layer("air.v_smash", 0.7, 1.2), Layer("air.v_breeze_burst", 0.6, 0.8, 0.05, 1)]),
    Cue("air.twister_start", "Twister release frame", [Layer("air.twister_start"), Layer("air.v_whirl", 0.8, 0.9)]),
    Cue("air.twister_launch", "The bender walks into their own Twister and is launched", [Layer("air.v_jump", 1.0, 1.0), Layer("air.gust", 0.7, 0.8, 0.05, 1)]),
    Cue("air.twister_end", "Twister fades", [Layer("air.puff_end", 0.8, 0.7)]),
    Cue("air.sphere_start", "Wind Sphere release frame", [Layer("air.sphere_start"), Layer("air.v_inhale", 0.5, 1.4, 0.08)]),
    Cue("air.sphere_hit", "Wind Sphere absorbs a hit or projectile", [Layer("air.sphere_hit"), Layer("air.v_deflect", 0.6, 1.2, 0.1)]),
    Cue("air.sphere_end", "Wind Sphere bursts, is dismissed or runs out", [Layer("air.sphere_pop")]),
    Cue("air.tempest_launch", "Sky Tempest release frame (lift-off)", [Layer("air.tempest_launch"), Layer("air.v_jump", 0.8, 0.9), Layer("air.v_breeze_burst", 0.6, 0.9, 0.05, 2)]),
    Cue("air.tempest_slice", "Sky Tempest fires a slice", [Layer("air.tempest_slice"), Layer("air.v_wind_charge", 0.3, 2.0, 0.1)]),
    Cue("air.tempest_end", "Sky Tempest ends (the bender starts falling)", [Layer("air.puff_end")]),
    Cue("air.tailwind", "Tailwind release frame", [Layer("air.tailwind"), Layer("air.v_whirl", 0.5, 0.75, 0.05, 2)]),
    Cue("air.light_step", "Light Step reduces fall damage", [Layer("air.light_step")]),
]


# =============================================================================================== generation

def vanilla_files() -> set[str]:
    if not VANILLA_LIST.exists():
        return set()
    return {line.strip() for line in VANILLA_LIST.read_text().splitlines() if line.strip()}


def check(sounds: list[S]) -> None:
    known = vanilla_files()
    ids = set()
    for snd in sounds:
        assert snd.id not in ids, f"duplicate sound id {snd.id}"
        ids.add(snd.id)
        for f in snd.files:
            ns, path = f.path.split(":", 1)
            if ns == "minecraft":
                assert not known or path in known, f"{snd.id}: vanilla file {path} not in the 26.3 asset index"
            else:
                assert (ASSETS / "sounds" / (path + ".ogg")).exists(), f"{snd.id}: missing {path}.ogg"
    for cue in CUES:
        for layer in cue.layers:
            assert layer.sound in ids, f"cue {cue.id} uses unknown sound {layer.sound}"


def write_sounds_json(sounds: list[S]) -> None:
    out = OrderedDict()
    for snd in sounds:
        entries = []
        for f in snd.files:
            e = OrderedDict(name=f.path)
            vol = round(snd.volume * f.volume, 3)
            if vol != 1.0:
                e["volume"] = vol
            if f.pitch != 1.0:
                e["pitch"] = f.pitch
            entries.append(e)
        ev = OrderedDict(sounds=entries)
        ev["subtitle"] = "subtitles.avatarbending." + snd.id
        out[snd.id] = ev
    (ASSETS / "sounds.json").write_text(json.dumps(out, indent=2) + "\n")


def write_cues() -> None:
    folder = DATA / "sound_cue"
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.rglob("*.json"):
        old.unlink()
    for cue in CUES:
        path = folder / (cue.id.replace(".", "/") + ".json")
        path.parent.mkdir(parents=True, exist_ok=True)
        layers = [OrderedDict(sound=l.sound, volume=l.volume, pitch=l.pitch, pitch_jitter=l.pitch_jitter, delay=l.delay)
                  for l in cue.layers]
        path.write_text(json.dumps(OrderedDict(layers=layers), indent=2) + "\n")


def merge_subtitles(sounds: list[S]) -> None:
    lang_path = ASSETS / "lang/en_us.json"
    lang = OrderedDict()
    if lang_path.exists():
        lang = json.loads(lang_path.read_text(), object_pairs_hook=OrderedDict)
    for snd in sounds:
        key = "subtitles.avatarbending." + snd.id
        lang[key] = snd.subtitle or snd.trigger.split("(")[0].strip()
    lang_path.parent.mkdir(parents=True, exist_ok=True)
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n")


def write_sounds_md(sounds: list[S]) -> None:
    lines = [
        "# Sounds",
        "",
        "Generated by `tools/sound_defs.py` (edit the tables there and rerun; it also writes `sounds.json`, the cue files",
        "and the subtitle strings). One line per sound event and per cue.",
        "",
        "- **Source `vanilla`**: the event plays a vanilla `.ogg` with its own volume/pitch (layering of existing vanilla sounds).",
        "- **Source `synth`**: placeholder made by `tools/gen_sounds.py`, listed in `ASSETS_TODO.md`, replace freely.",
        "- **Cues** (`data/avatarbending/sound_cue/`) play several events together or with small delays; abilities play cues on the server so every nearby player hears them.",
        "- Volume is the base volume (in `sounds.json`); cue layer volumes multiply it; the client config `client.masterVolume` multiplies every mod sound. Pitch is base +- jitter.",
        "- **Status: every sound is _implemented, not heard_ until you confirm it in-game.** I cannot hear the result.",
        "- Try any of them with `/bending debug sound <id>`.",
        "",
    ]
    cats = OrderedDict()
    for snd in sounds:
        cats.setdefault(snd.category, []).append(snd)
    for cat, items in cats.items():
        lines += [f"## {cat}", "", "| Id | Trigger | Volume | Pitch | Source | Status |", "|---|---|---|---|---|---|"]
        for snd in items:
            src = ", ".join(("vanilla `" if f.path.startswith("minecraft:") else "synth `") + f.path.split(":", 1)[1] + "`"
                            for f in snd.files)
            lines.append(f"| `avatarbending:{snd.id}` | {snd.trigger} | {snd.volume:g} | {snd.pitch:g} ± {snd.jitter:g} | {src} | implemented, not heard |")
        lines.append("")
    lines += ["## Cues", "", "| Cue | Trigger | Layers (sound × volume, pitch, delay ticks) | Status |", "|---|---|---|---|"]
    for cue in CUES:
        layers = "; ".join(f"`{l.sound}` × {l.volume:g}, {l.pitch:g}, +{l.delay}" for l in cue.layers)
        lines.append(f"| `{cue.id}` | {cue.trigger} | {layers} | implemented, not heard |")
    lines.append("")
    (ROOT / "SOUNDS.md").write_text("\n".join(lines))


def main() -> None:
    check(SOUNDS)
    write_sounds_json(SOUNDS)
    write_cues()
    write_sounds_md(SOUNDS)
    print(f"{len(SOUNDS)} sound events, {len(CUES)} cues")


if __name__ == "__main__":
    main()
