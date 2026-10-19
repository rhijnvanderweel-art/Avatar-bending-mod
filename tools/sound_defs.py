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
    # ---------------------------------------------------------------- fire and lightning (phase 5; cues on the server, loops on the client)
    S("fire.fireball", "Fire", "Fireball leaves the fist", [synth("fire/fireball")], 0.8, subtitle="Fireball"),
    S("fire.impact", "Fire", "Fireball, slash or dagger hits something", [synth("fire/impact")], 0.75, subtitle="Fire hits"),
    S("fire.stream_start", "Fire", "Flame Stream ignites", [synth("fire/stream_start")], 0.8, subtitle="Flames roar out"),
    S("fire.stream_loop", "Fire", "Flame Stream pouring (client loop on the bender)", [synth("fire/stream_loop")], 0.55, subtitle="Flames roar"),
    S("fire.stream_end", "Fire", "Flame Stream / Inferno Blast stops", [synth("fire/stream_end")], 0.6, subtitle="Flames die down"),
    S("fire.kick", "Fire", "Crescent Kick: the crescent leaves the foot", [synth("fire/kick")], 0.85, subtitle="Fire kick"),
    S("fire.guard", "Fire", "Flame Guard flares up", [synth("fire/guard")], 0.8, subtitle="Flame Guard flares"),
    S("fire.guard_block", "Fire", "Flame Guard swallows a fire attack", [synth("fire/guard_block")], 0.8, subtitle="Fire blocked"),
    S("fire.rising_slash", "Fire", "Rising Slash: the wall of fire leaves", [synth("fire/rising_slash")], 0.85, subtitle="Fire slash"),
    S("fire.slam_gather", "Fire", "Fire Slam: fireball gathers overhead", [synth("fire/slam_gather")], 0.75, subtitle="Fire gathers"),
    S("fire.slam_throw", "Fire", "Fire Slam: the fireball is slammed down", [synth("fire/slam_throw")], 0.7, subtitle="Fireball slams"),
    S("fire.explosion", "Fire", "Fire Slam explodes", [synth("fire/explosion")], 1.0, subtitle="Fire explosion"),
    S("fire.daggers_on", "Fire", "Fire Daggers ignite in the hands", [synth("fire/daggers_on")], 0.7, subtitle="Fire daggers ignite"),
    S("fire.daggers_loop", "Fire", "Fire Daggers burning (client loop on the bender)", [synth("fire/daggers_loop")], 0.3, subtitle="Daggers crackle"),
    S("fire.daggers_off", "Fire", "Fire Daggers put out", [synth("fire/daggers_off")], 0.6, subtitle="Daggers go out"),
    S("fire.dagger_swing", "Fire", "A fire dagger strike swings", [synth("fire/dagger_swing")], 0.7, subtitle="Dagger swings"),
    S("fire.inferno_start", "Fire", "Inferno Blast erupts", [synth("fire/inferno_start")], 1.0, subtitle="Inferno erupts"),
    S("fire.inferno_loop", "Fire", "Inferno Blast roaring (client loop on the bender; noon: louder, lower)", [synth("fire/inferno_loop")], 0.8,
      subtitle="Inferno roars"),
    S("fire.projectile_loop", "Fire", "A fireball or fire slash in flight (client loop on the projectile)", [synth("fire/projectile_loop")], 0.45,
      subtitle="Fire whooshes"),
    S("fire.ember_skin", "Fire", "Ember Skin: fire or lava touches a firebender (rate limited)", [synth("fire/ember_skin")], 0.4,
      subtitle="Ember Skin sizzles"),
    S("fire.v_fireball", "Fire", "Vanilla layer: ghast/blaze fireball", [van("mob/ghast/fireball4")], 0.6),
    S("fire.v_ignite", "Fire", "Vanilla layer: flint and steel ignite", [van("fire/ignite")], 0.6),
    S("fire.v_fire", "Fire", "Vanilla layer: burning fire", [van("fire/fire")], 0.6),
    S("fire.v_crackle", "Fire", "Vanilla layer: campfire / furnace crackle", [van("block/campfire/crackle1"), van("block/campfire/crackle2"),
      van("block/campfire/crackle3"), van("block/furnace/fire_crackle1"), van("block/furnace/fire_crackle2")], 0.6),
    S("fire.v_explode", "Fire", "Vanilla layer: explosion", [van("random/explode1"), van("random/explode2"), van("random/explode3"),
      van("random/explode4")], 0.7),
    S("fire.v_fizz", "Fire", "Vanilla layer: fizz", [van("random/fizz")], 0.5),
    S("fire.v_sweep", "Fire", "Vanilla layer: sweeping attack", [van("entity/player/attack/sweep1"), van("entity/player/attack/sweep2"),
      van("entity/player/attack/sweep3"), van("entity/player/attack/sweep4")], 0.6),
    S("fire.v_strong", "Fire", "Vanilla layer: strong attack", [van("entity/player/attack/strong1"), van("entity/player/attack/strong2"),
      van("entity/player/attack/strong3")], 0.6),
    S("fire.v_blaze", "Fire", "Vanilla layer: blaze breath", [van("mob/blaze/breathe1"), van("mob/blaze/breathe2"), van("mob/blaze/breathe3"),
      van("mob/blaze/breathe4")], 0.5),
    S("fire.v_blaze_hit", "Fire", "Vanilla layer: blaze hit", [van("mob/blaze/hit1"), van("mob/blaze/hit2"), van("mob/blaze/hit3")], 0.5),
    S("lightning.charge", "Lightning", "Lightning Strike starts charging", [synth("lightning/charge")], 0.7, subtitle="Lightning gathers"),
    S("lightning.charge_loop", "Lightning", "Lightning Strike charging (client loop on the bender)", [synth("lightning/charge_loop")], 0.45,
      subtitle="Lightning crackles"),
    S("lightning.strike", "Lightning", "Lightning leaves the fingertips (also heard at the impact)", [synth("lightning/strike")], 1.0,
      subtitle="Lightning strikes"),
    S("lightning.fizzle", "Lightning", "Lightning Strike released too early", [synth("lightning/fizzle")], 0.6, subtitle="Lightning fizzles"),
    S("lightning.redirect_ready", "Lightning", "Redirect: the bender opens the window", [synth("lightning/redirect_ready")], 0.6,
      subtitle="Bender readies Redirect"),
    S("lightning.redirect", "Lightning", "Redirect catches a bolt and sends it on", [synth("lightning/redirect")], 0.9, subtitle="Lightning redirected"),
    S("lightning.stunned", "Lightning", "Redirect with no lightning coming: the bender is stunned", [synth("lightning/stunned")], 0.8,
      subtitle="Bender is stunned"),
    S("lightning.v_thunder", "Lightning", "Vanilla layer: thunder", [van("ambient/weather/thunder1"), van("ambient/weather/thunder2"),
      van("ambient/weather/thunder3")], 0.5),
    S("lightning.v_trident", "Lightning", "Vanilla layer: channeling trident thunder", [van("item/trident/thunder1"), van("item/trident/thunder2")], 0.7),
    S("lightning.v_charge", "Lightning", "Vanilla layer: respawn anchor charge", [van("block/respawn_anchor/charge1"),
      van("block/respawn_anchor/charge2"), van("block/respawn_anchor/charge3")], 0.5),
    S("lightning.v_deplete", "Lightning", "Vanilla layer: respawn anchor deplete", [van("block/respawn_anchor/deplete1"),
      van("block/respawn_anchor/deplete2")], 0.5),
    # ---------------------------------------------------------------- earth
    S("earth.stomp", "Earth", "Earthbending stomp (Boulder Throw raise, Rising Pillar, Earth Wave start)", [synth("earth/stomp")], 0.85,
      subtitle="Ground thuds"),
    S("earth.wall_rise", "Earth", "Stone Wall rises out of the ground", [synth("earth/wall_rise")], 0.9, subtitle="Stone wall rises"),
    S("earth.wall_crumble", "Earth", "Stone Wall crumbles back (top down)", [synth("earth/wall_crumble")], 0.8, subtitle="Stone wall crumbles"),
    S("earth.boulder_throw", "Earth", "A raised boulder is thrown", [synth("earth/boulder_throw")], 0.85, subtitle="Boulder thrown"),
    S("earth.boulder_impact", "Earth", "A thrown boulder hits and shatters", [synth("earth/boulder_impact")], 0.95, subtitle="Boulder smashes"),
    S("earth.boulder_fall", "Earth", "Sky Crash boulder falling (client loop on the boulder)", [synth("earth/boulder_fall")], 0.8,
      subtitle="Boulder plummets"),
    S("earth.pillar_start", "Earth", "Rising Pillar starts pushing up", [synth("earth/pillar_start")], 0.85, subtitle="Stone pillar rises"),
    S("earth.pillar_stop", "Earth", "Rising Pillar stops (released or full height)", [synth("earth/pillar_stop")], 0.75, subtitle="Pillar stops"),
    S("earth.armor_on", "Earth", "Stone Armor forms around the bender", [synth("earth/armor_on")], 0.8, subtitle="Stone armor forms"),
    S("earth.armor_off", "Earth", "Stone Armor taken off", [synth("earth/armor_off")], 0.7, subtitle="Stone armor falls off"),
    S("earth.armor_break", "Earth", "Stone Armor broken by damage", [synth("earth/armor_break")], 0.9, subtitle="Stone armor shatters"),
    S("earth.fists_on", "Earth", "Stone Fists form on the hands", [synth("earth/fists_on")], 0.7, subtitle="Stone fists form"),
    S("earth.fists_off", "Earth", "Stone Fists crumble off", [synth("earth/fists_off")], 0.6, subtitle="Stone fists crumble"),
    S("earth.fists_block", "Earth", "Stone Fists raised to block", [synth("earth/fists_block")], 0.7, subtitle="Stone fists block"),
    S("earth.fists_blocked", "Earth", "A hit is stopped by the stone gauntlets", [synth("earth/fists_blocked")], 0.8, subtitle="Hit blocked by stone"),
    S("earth.fist_swing", "Earth", "A stone fist punch swings", [synth("earth/fist_swing")], 0.7, subtitle="Stone fist swings"),
    S("earth.fist_hit", "Earth", "A stone fist punch hits", [synth("earth/fist_hit")], 0.85, subtitle="Stone fist hits"),
    S("earth.fist_finisher", "Earth", "Stone Fists combo finisher hits", [synth("earth/fist_finisher")], 0.95, subtitle="Stone fists crash"),
    S("earth.dust_on", "Earth", "Dust Veil kicks up the cloud", [synth("earth/dust_on")], 0.85, subtitle="Dust billows up"),
    S("earth.dust_off", "Earth", "Dust Veil disperses", [synth("earth/dust_off")], 0.7, subtitle="Dust settles"),
    S("earth.dust_loop", "Earth", "Dust cloud standing (client loop on the cloud)", [synth("earth/dust_loop")], 0.45, subtitle="Dust swirls"),
    S("earth.sky_call", "Earth", "Sky Crash: the bender calls a boulder down", [synth("earth/sky_call")], 0.9, subtitle="Rumble from above"),
    S("earth.sky_crash", "Earth", "Sky Crash boulder lands", [synth("earth/sky_crash")], 1.0, subtitle="Boulder crashes down"),
    S("earth.wave_start", "Earth", "Earth Wave rises under the bender", [synth("earth/wave_start")], 0.9, subtitle="Earth heaves"),
    S("earth.wave_loop", "Earth", "Riding the Earth Wave (client loop on the bender)", [synth("earth/wave_loop")], 0.6, subtitle="Earth rumbles"),
    S("earth.wave_hit", "Earth", "The Earth Wave knocks someone over", [synth("earth/wave_hit")], 0.8, subtitle="Earth wave hits"),
    S("earth.wave_end", "Earth", "Earth Wave settles", [synth("earth/wave_end")], 0.7, subtitle="Earth settles"),
    S("earth.v_stone", "Earth", "Vanilla layer: stone dig", [van("dig/stone1"), van("dig/stone2"), van("dig/stone3"), van("dig/stone4")], 0.7),
    S("earth.v_stone_step", "Earth", "Vanilla layer: stone step", [van("step/stone1"), van("step/stone2"), van("step/stone3"), van("step/stone4"),
      van("step/stone5"), van("step/stone6")], 0.6),
    S("earth.v_deepslate", "Earth", "Vanilla layer: deepslate break", [van("block/deepslate/break1"), van("block/deepslate/break2"),
      van("block/deepslate/break3"), van("block/deepslate/break4")], 0.7),
    S("earth.v_deepslate_place", "Earth", "Vanilla layer: deepslate place", [van("block/deepslate/place1"), van("block/deepslate/place2"),
      van("block/deepslate/place3"), van("block/deepslate/place4"), van("block/deepslate/place5"), van("block/deepslate/place6")], 0.7),
    S("earth.v_basalt", "Earth", "Vanilla layer: basalt break", [van("block/basalt/break1"), van("block/basalt/break2"), van("block/basalt/break3"),
      van("block/basalt/break4"), van("block/basalt/break5")], 0.7),
    S("earth.v_tuff", "Earth", "Vanilla layer: tuff break", [van("block/tuff/break1"), van("block/tuff/break2"), van("block/tuff/break3"),
      van("block/tuff/break4"), van("block/tuff/break5")], 0.7),
    S("earth.v_sand", "Earth", "Vanilla layer: blowing desert sand", [van("block/sand/sand1"), van("block/sand/sand2"), van("block/sand/sand3"),
      van("block/sand/sand4"), van("block/sand/sand5"), van("block/sand/sand6")], 0.6),
    S("earth.v_golem_hit", "Earth", "Vanilla layer: iron golem attack", [van("mob/irongolem/throw")], 0.6),
    S("earth.v_golem_damage", "Earth", "Vanilla layer: iron golem hurt (cracking)", [van("mob/irongolem/damage1"), van("mob/irongolem/damage2")], 0.6),
    S("earth.v_golem_repair", "Earth", "Vanilla layer: iron golem repaired", [van("mob/irongolem/repair")], 0.6),
    S("earth.v_heavy_step", "Earth", "Vanilla layer: ravager step", [van("mob/ravager/step1"), van("mob/ravager/step2"), van("mob/ravager/step3"),
      van("mob/ravager/step4"), van("mob/ravager/step5")], 0.7),
    S("earth.v_smash", "Earth", "Vanilla layer: mace ground smash", [van("item/mace/smash_ground1"), van("item/mace/smash_ground2"),
      van("item/mace/smash_ground3"), van("item/mace/smash_ground4")], 0.7),
    S("earth.v_smash_heavy", "Earth", "Vanilla layer: heavy mace smash", [van("item/mace/smash_ground_heavy")], 0.8),
    S("earth.v_smash_air", "Earth", "Vanilla layer: mace swing", [van("item/mace/smash_air1"), van("item/mace/smash_air2"),
      van("item/mace/smash_air3")], 0.6),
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
    # fire and lightning
    Cue("fire.fireball", "Fireball release frame", [Layer("fire.fireball"), Layer("fire.v_fireball", 0.5, 1.3, 0.1)]),
    Cue("fire.impact", "A fire projectile hits", [Layer("fire.impact"), Layer("fire.v_ignite", 0.6, 1.2, 0.1)]),
    Cue("fire.stream_start", "Flame Stream start", [Layer("fire.stream_start"), Layer("fire.v_blaze", 0.5, 1.4, 0.08)]),
    Cue("fire.stream_end", "Flame Stream / Inferno Blast end", [Layer("fire.stream_end"), Layer("fire.v_fizz", 0.4, 1.3, 0.1, 2)]),
    Cue("fire.kick_windup", "Crescent Kick wind-up (the foot ignites)", [Layer("fire.v_ignite", 0.7, 0.9, 0.08)]),
    Cue("fire.kick", "Crescent Kick release frame", [Layer("fire.kick"), Layer("fire.v_fireball", 0.4, 0.9, 0.08), Layer("fire.v_sweep", 0.5, 0.7, 0.08)]),
    Cue("fire.guard", "Flame Guard raised", [Layer("fire.guard"), Layer("fire.v_blaze", 0.4, 1.0, 0.08)]),
    Cue("fire.guard_block", "Flame Guard blocks a fire attack", [Layer("fire.guard_block"), Layer("fire.v_fizz", 0.6, 1.0, 0.1),
                                                                  Layer("fire.v_blaze_hit", 0.4, 1.3, 0.1)]),
    Cue("fire.rising_slash", "Rising Slash release frame", [Layer("fire.rising_slash"), Layer("fire.v_sweep", 0.6, 0.9, 0.08)]),
    Cue("fire.slam_gather", "Fire Slam gather frame", [Layer("fire.slam_gather"), Layer("fire.v_blaze", 0.5, 0.7, 0.05)]),
    Cue("fire.slam_throw", "Fire Slam release frame (slammed down)", [Layer("fire.slam_throw")]),
    Cue("fire.slam", "Fire Slam explosion", [Layer("fire.explosion"), Layer("fire.v_explode", 0.8, 1.1, 0.08), Layer("fire.v_fire", 0.6, 1.0, 0.1, 4)]),
    Cue("fire.daggers_on", "Fire Daggers toggled on", [Layer("fire.daggers_on"), Layer("fire.v_ignite", 0.6, 1.3, 0.08)]),
    Cue("fire.daggers_off", "Fire Daggers toggled off", [Layer("fire.daggers_off"), Layer("fire.v_fizz", 0.4, 1.6, 0.1)]),
    Cue("fire.dagger_swing", "Dagger combo strikes 1 and 2", [Layer("fire.dagger_swing"), Layer("fire.v_sweep", 0.45, 1.2, 0.1)]),
    Cue("fire.dagger_finisher", "Dagger combo finisher (double thrust)", [Layer("fire.dagger_swing", 1.0, 0.8, 0.05), Layer("fire.v_strong", 0.6, 1.0, 0.08)]),
    Cue("fire.dagger_hit", "A dagger strike hits", [Layer("fire.impact", 0.7, 1.3, 0.1), Layer("fire.v_blaze_hit", 0.3, 1.5, 0.1)]),
    Cue("fire.inferno_start", "Inferno Blast start", [Layer("fire.inferno_start"), Layer("fire.v_fireball", 0.6, 0.7, 0.05, 8)]),
    Cue("fire.inferno_noon_start", "Inferno Blast (Noon) start", [Layer("fire.inferno_start", 1.2, 0.8, 0.03),
                                                                   Layer("fire.v_explode", 0.5, 0.6, 0.05, 16), Layer("fire.v_fireball", 0.8, 0.5, 0.05, 16)]),
    Cue("fire.ember_skin", "Ember Skin protects from fire or lava", [Layer("fire.ember_skin"), Layer("fire.v_fizz", 0.25, 1.5, 0.1)]),
    Cue("lightning.charge", "Lightning Strike charge starts", [Layer("lightning.charge"), Layer("lightning.v_charge", 0.5, 1.5, 0.08)]),
    Cue("lightning.strike", "Lightning leaves the fingertips", [Layer("lightning.strike"), Layer("lightning.v_trident", 0.8, 1.2, 0.08),
                                                               Layer("lightning.v_thunder", 0.6, 1.3, 0.1, 2)]),
    Cue("lightning.impact", "Lightning hits", [Layer("lightning.strike", 0.6, 0.8, 0.08), Layer("fire.v_explode", 0.3, 1.7, 0.1)]),
    Cue("lightning.redirect_ready", "Redirect window opens", [Layer("lightning.redirect_ready")]),
    Cue("lightning.redirect", "Redirect catches and sends a bolt", [Layer("lightning.redirect"), Layer("lightning.v_charge", 0.5, 1.8, 0.08)]),
    Cue("lightning.fizzle", "Lightning Strike fizzles", [Layer("lightning.fizzle"), Layer("fire.v_fizz", 0.3, 1.8, 0.1)]),
    Cue("lightning.stunned", "Failed Redirect stuns the bender", [Layer("lightning.stunned"), Layer("lightning.v_deplete", 0.5, 1.4, 0.08)]),
    Cue("earth.stomp", "Earthbending stomp", [Layer("earth.stomp"), Layer("earth.v_heavy_step", 0.6, 0.8, 0.08)]),
    Cue("earth.wall_rise", "Stone Wall rises", [Layer("earth.wall_rise"), Layer("earth.v_deepslate_place", 0.6, 0.7, 0.08),
                                                Layer("earth.v_deepslate_place", 0.5, 0.8, 0.08, 4), Layer("earth.v_stone", 0.4, 0.7, 0.1, 8)]),
    Cue("earth.wall_crumble", "Stone Wall crumbles", [Layer("earth.wall_crumble"), Layer("earth.v_stone", 0.6, 0.9, 0.1),
                                                      Layer("earth.v_tuff", 0.5, 0.8, 0.1, 5)]),
    Cue("earth.boulder_throw", "Boulder thrown (release frame)", [Layer("earth.boulder_throw"), Layer("earth.v_golem_hit", 0.5, 0.9, 0.08)]),
    Cue("earth.boulder_impact", "Boulder hits", [Layer("earth.boulder_impact"), Layer("earth.v_smash", 0.6, 0.9, 0.08),
                                                 Layer("earth.v_basalt", 0.6, 0.8, 0.1, 2)]),
    Cue("earth.pillar_start", "Rising Pillar starts", [Layer("earth.pillar_start"), Layer("earth.v_deepslate_place", 0.6, 0.7, 0.08)]),
    Cue("earth.pillar_stop", "Rising Pillar stops", [Layer("earth.pillar_stop"), Layer("earth.v_stone_step", 0.6, 0.6, 0.08)]),
    Cue("earth.armor_on", "Stone Armor on", [Layer("earth.armor_on"), Layer("earth.v_golem_repair", 0.5, 0.8, 0.06, 6),
                                             Layer("earth.v_stone", 0.4, 1.1, 0.1, 3)]),
    Cue("earth.armor_off", "Stone Armor off", [Layer("earth.armor_off"), Layer("earth.v_tuff", 0.5, 1.0, 0.1, 2)]),
    Cue("earth.armor_break", "Stone Armor broken", [Layer("earth.armor_break"), Layer("earth.v_golem_damage", 0.6, 0.9, 0.08),
                                                    Layer("earth.v_basalt", 0.5, 1.0, 0.1, 2)]),
    Cue("earth.fists_on", "Stone Fists on", [Layer("earth.fists_on"), Layer("earth.v_stone", 0.4, 1.2, 0.1, 4)]),
    Cue("earth.fists_off", "Stone Fists off", [Layer("earth.fists_off"), Layer("earth.v_tuff", 0.4, 1.2, 0.1)]),
    Cue("earth.fists_block", "Stone Fists block raised", [Layer("earth.fists_block"), Layer("earth.v_stone_step", 0.5, 1.1, 0.08)]),
    Cue("earth.fists_blocked", "A hit lands on the raised stone fists", [Layer("earth.fists_blocked"), Layer("earth.v_golem_damage", 0.4, 1.2, 0.1)]),
    Cue("earth.fist_swing", "Stone fist punch swings", [Layer("earth.fist_swing"), Layer("earth.v_smash_air", 0.3, 1.2, 0.1)]),
    Cue("earth.fist_hit", "Stone fist punch hits", [Layer("earth.fist_hit"), Layer("earth.v_golem_hit", 0.4, 1.2, 0.1)]),
    Cue("earth.fist_finisher", "Stone Fists combo finisher hits", [Layer("earth.fist_finisher"), Layer("earth.v_smash", 0.7, 1.0, 0.08),
                                                                   Layer("earth.v_basalt", 0.5, 0.9, 0.1, 2)]),
    Cue("earth.dust_on", "Dust Veil cloud kicked up", [Layer("earth.dust_on"), Layer("earth.v_sand", 0.6, 0.9, 0.1),
                                                       Layer("earth.v_heavy_step", 0.4, 0.7, 0.08)]),
    Cue("earth.dust_off", "Dust Veil disperses", [Layer("earth.dust_off"), Layer("earth.v_sand", 0.5, 1.1, 0.1)]),
    Cue("earth.sky_call", "Sky Crash: boulder called", [Layer("earth.sky_call"), Layer("earth.v_heavy_step", 0.6, 0.7, 0.05)]),
    Cue("earth.sky_crash", "Sky Crash boulder lands", [Layer("earth.sky_crash"), Layer("earth.v_smash_heavy", 0.9, 0.8, 0.05),
                                                       Layer("fire.v_explode", 0.5, 0.6, 0.05), Layer("earth.v_basalt", 0.7, 0.7, 0.1, 3),
                                                       Layer("earth.v_deepslate", 0.6, 0.6, 0.1, 6)]),
    Cue("earth.wave_start", "Earth Wave starts", [Layer("earth.wave_start"), Layer("earth.v_heavy_step", 0.6, 0.7, 0.08),
                                                  Layer("earth.v_deepslate_place", 0.5, 0.6, 0.08, 3)]),
    Cue("earth.wave_hit", "Earth Wave knocks someone over", [Layer("earth.wave_hit"), Layer("earth.v_stone", 0.5, 0.8, 0.1)]),
    Cue("earth.wave_end", "Earth Wave settles", [Layer("earth.wave_end"), Layer("earth.v_stone_step", 0.5, 0.7, 0.1, 2)]),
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
