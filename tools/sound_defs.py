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
    S("clash.start", "Combat", "Two beams meet and a beam clash begins (heard far away)", [synth("clash/start")], 1.0,
      subtitle="Beams clash"),
    S("clash.loop", "Combat", "A beam clash goes on (repeated while it lasts)", [synth("clash/loop")], 0.8, subtitle="Beams grind"),
    S("clash.end", "Combat", "A beam clash is decided: the winner's beam blasts through", [synth("clash/end")], 1.0,
      subtitle="A beam blasts through"),
    S("block.sanctuary_door.open", "World", "The sanctuary's great doors grind open (heard round the doorway)", [synth("sanctuary/door_open")], 1.0,
      subtitle="Great doors open"),
    S("block.sanctuary_door.close", "World", "The sanctuary's great doors boom shut", [synth("sanctuary/door_close")], 1.0,
      subtitle="Great doors shut"),
    S("block.statue_pedestal.read", "World", "Reading a statue's plaque", [van("block/tuff/step1", 1.0, 0.8), van("block/tuff/step2", 1.0, 0.8)], 0.7,
      subtitle="Plaque read"),
    S("sanctuary.awaken", "World", "The air Avatars wake in the sanctuary: eyes alight, wind bursting from the statues",
      [synth("sanctuary/awaken")], 1.0, subtitle="The statues awaken"),
    S("sanctuary.blackout", "World", "Everyone in the sanctuary blacks out", [synth("sanctuary/blackout")], 1.0, subtitle="Darkness falls"),
    S("sanctuary.door_blast", "World", "Two beams of air blasted into the horns of the sanctuary doors (the door cutscene, decision 118)",
      [synth("sanctuary/door_blast")], 1.0, subtitle="Wind roars into the horns"),
    S("sanctuary.door_horns", "World", "The wind runs up through the bronze horns of the sanctuary doors", [synth("sanctuary/door_horns")], 1.0,
      subtitle="The horns sound"),
    S("sanctuary.door_unlock", "World", "The iron clasp of the sanctuary doors springs open", [synth("sanctuary/door_unlock")], 1.0,
      subtitle="A clasp springs open"),
    S("block.moon_dial.turn", "World", "A moon dial of the oasis seal is turned to the next face of the moon", [synth("oasis/dial_turn")], 0.8,
      subtitle="A moon dial turns"),
    S("block.oasis_seal.open", "World", "The moon seal melts away from the shrine's doorway (the oasis riddle is solved)", [synth("oasis/seal_open")], 1.0,
      subtitle="The moon seal melts"),
    S("block.oasis_seal.close", "World", "Ice grows back over the shrine's doorway", [synth("oasis/seal_close")], 0.9, subtitle="Ice seals the shrine"),
    S("spirit.avatar_appear", "Spirit", "A past Avatar's spirit appears (only avatars see it)", [synth("spirit/avatar_appear")], 0.9,
      subtitle="A spirit appears"),
    S("spirit.avatar_fade", "Spirit", "A past Avatar's spirit fades", [synth("spirit/avatar_fade")], 0.8, subtitle="A spirit fades"),
    S("spirit.gem_shine", "Spirit", "The setting sun lights the gem on Roku's statue", [synth("spirit/gem_shine")], 0.9, subtitle="A gem shines"),
    S("status.full_moon", "Status", "Full power: the full moon empowers your waterbending (toast, only you hear it)",
      [van("block/beacon/power2", 1.0, 0.7), van("block/conduit/activate", 0.8, 1.2)], 0.8),
    S("status.high_noon", "Status", "Full power: high noon empowers Inferno Blast (toast, only you hear it)",
      [van("block/respawn_anchor/set_spawn1", 1.0, 0.8), van("block/respawn_anchor/set_spawn2", 1.0, 0.8)], 0.8),
    S("status.blue_fire", "Status", "Your new fire turns out blue (toast, only you hear it)", [van("block/beacon/power3", 1.0, 1.3)], 0.8),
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
    S("air.gale_gather", "Air", "Gale Cannon: the air is dragged into the hands (decision 121)", [synth("air/gale_gather")], 1.0,
      subtitle="Air rushes in"),
    S("air.gale_ready", "Air", "Gale Cannon: the gathered air strains before the blast (decision 121)", [synth("air/gale_ready")], 1.0,
      subtitle="Air strains"),
    S("air.stomp_crack", "Air", "Stomp Burst cracks the ground open (decision 121)", [synth("air/stomp_crack")], 1.0, subtitle="Ground cracks"),
    S("air.stomp_spray", "Air", "Stomp Burst's dust bursts out of the cracks, half a second after the stamp (decision 122)", [synth("air/stomp_spray")], 1.0,
      subtitle="Dust bursts out"),
    S("air.stomp_dust", "Air", "Stomp Burst's dust sprays out of the cracks (client loop on the cloud, decision 121)", [synth("air/stomp_dust")], 0.8,
      subtitle="Dust sprays"),
    S("air.twister_start", "Air", "Twister forms", [synth("air/twister_start")], 0.8, subtitle="Twister forms"),
    S("air.twister_loop", "Air", "Twister spinning (client loop on the twister)", [synth("air/twister_loop")], 0.6, subtitle="Twister roars"),
    S("air.sphere_start", "Air", "Wind Sphere forms", [synth("air/sphere_start")], 0.7, subtitle="Wind Sphere forms"),
    S("air.sphere_loop", "Air", "Wind Sphere active (client loop on the holder)", [synth("air/sphere_loop")], 0.22, subtitle="Wind Sphere hums"),
    S("air.sphere_hit", "Air", "Wind Sphere absorbs a hit or a projectile", [synth("air/sphere_hit")], 0.7, subtitle="Wind Sphere absorbs"),
    S("air.sphere_pop", "Air", "Wind Sphere bursts or is dismissed", [synth("air/sphere_pop")], 0.7, subtitle="Wind Sphere bursts"),
    S("air.tempest_launch", "Air", "Sky Tempest launches the bender upwards", [synth("air/tempest_launch")], 0.9, subtitle="Bender soars"),
    S("air.tempest_slice", "Air", "Sky Tempest fires an air slice", [synth("air/tempest_slice")], 0.6, subtitle="Air slice"),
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
    S("air.v_elytra", "Air", "Vanilla layer: elytra wind (Sky Tempest hover loop)", [van("item/elytra/elytra_loop")], 0.35),
    # ---------------------------------------------------------------- fire and lightning (phase 5; cues on the server, loops on the client)
    S("fire.fireball", "Fire", "Fireball leaves the fist", [synth("fire/fireball")], 0.8, subtitle="Fireball"),
    S("fire.impact", "Fire", "Fireball, slash or dagger hits something", [synth("fire/impact")], 0.75, subtitle="Fire hits"),
    S("fire.stream_start", "Fire", "Flame Stream ignites", [synth("fire/stream_start")], 0.8, subtitle="Flames roar out"),
    S("fire.stream_loop", "Fire", "Flame Stream pouring (client loop on the bender)", [synth("fire/stream_loop")], 0.55, subtitle="Flames roar"),
    S("fire.stream_end", "Fire", "Flame Stream / Inferno Blast stops", [synth("fire/stream_end")], 0.6, subtitle="Flames die down"),
    S("fire.kick", "Fire", "Crescent Kick: the crescent leaves the foot", [synth("fire/kick")], 0.85, subtitle="Fire kick"),
    S("fire.guard", "Fire", "Flame Guard flares up", [synth("fire/guard")], 0.8, subtitle="Flame Guard flares"),
    S("fire.guard_block", "Fire", "Flame Guard swallows a fire attack", [synth("fire/guard_block")], 0.8, subtitle="Fire blocked"),
    S("fire.bow_form", "Fire", "Fire Bow: the bow is pulled out of a flame (decision 121)", [synth("fire/bow_form")], 0.9, subtitle="A bow of fire forms"),
    S("fire.bow_draw", "Fire", "Fire Bow: the string of fire is drawn", [synth("fire/bow_draw")], 0.75, subtitle="Fire bowstring drawn"),
    S("fire.bow_full", "Fire", "Fire Bow: full draw", [synth("fire/bow_full")], 0.6, subtitle="Fire arrow flares"),
    S("fire.bow_release", "Fire", "Fire Bow: the beam is loosed", [synth("fire/bow_release")], 1.0, subtitle="Fire arrow loosed"),
    S("fire.bow_hit", "Fire", "Fire Bow: the beam strikes a wall", [synth("fire/bow_hit")], 0.8, subtitle="Fire beam hits"),
    S("fire.bow_reload", "Fire", "Fire Bow: a new arrow forms in the palm", [synth("fire/bow_reload")], 0.7, subtitle="Fire arrow forms"),
    S("fire.bow_nock", "Fire", "Fire Bow: the new arrow is set on the string", [synth("fire/bow_nock")], 0.7, subtitle="Fire arrow nocked"),
    S("fire.bow_off", "Fire", "Fire Bow: put away", [synth("fire/bow_off")], 0.7, subtitle="Fire bow scatters"),
    S("fire.bow_fizzle", "Fire", "Fire Bow: too tired to loose the arrow", [synth("fire/bow_fizzle")], 0.6, subtitle="Fire arrow sputters"),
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
    # ---------------------------------------------------------------- water and bloodbending
    S("water.draw", "Water", "Water pulled from a source to the bender", [synth("water/draw")], 0.7, subtitle="Water flows"),
    S("water.steam", "Water", "Water meets fire (burning target, fire block, fireball)", [synth("water/steam")], 0.7, subtitle="Steam hisses"),
    S("water.shield_form", "Water", "Tide Shield forms", [synth("water/shield_form")], 0.8, subtitle="Water shield forms"),
    S("water.shield_hit", "Water", "Something hits the Tide Shield", [synth("water/shield_hit")], 0.85, subtitle="Water shield hit"),
    S("water.shield_hiss", "Water", "Fire hits the Tide Shield", [synth("water/shield_hiss")], 0.85, subtitle="Water shield hisses"),
    S("water.shield_burst", "Water", "Tide Shield worn out and bursts", [synth("water/shield_burst")], 1.0, subtitle="Water shield bursts"),
    S("water.shield_end", "Water", "Tide Shield let go", [synth("water/shield_end")], 0.7, subtitle="Water falls"),
    S("water.whip_on", "Water", "Water Whip drawn", [synth("water/whip_on")], 0.7, subtitle="Water whip forms"),
    S("water.whip_crack", "Water", "Water Whip lash lands", [synth("water/whip_crack")], 0.9, subtitle="Water whip cracks"),
    S("water.whip_hit", "Water", "Water Whip hits someone", [synth("water/whip_hit")], 0.85, subtitle="Water whip hits"),
    S("water.whip_off", "Water", "Water Whip put away", [synth("water/whip_off")], 0.6, subtitle="Water splashes"),
    S("water.freeze_cast", "Water", "Deep Freeze cast", [synth("water/freeze_cast")], 0.7, subtitle="Ice gathers"),
    S("water.freeze", "Water", "Something (or water) freezes", [synth("water/freeze")], 1.0, subtitle="Ice forms"),
    S("water.ice_shatter", "Water", "A frozen block of ice shatters", [synth("water/ice_shatter")], 1.0, subtitle="Ice shatters"),
    S("water.ice_melt", "Water", "Ice around a frozen creature melts", [synth("water/ice_melt")], 0.6, subtitle="Ice melts"),
    S("water.tentacle_swing", "Water", "Full-moon tentacle combo: a strike swings (animation cue)", [synth("water/tentacle_swing")], 0.8,
      subtitle="Tentacles swing"),
    S("water.tentacle_slap", "Water", "A full-moon tentacle slaps down", [synth("water/tentacle_slap")], 1.0, subtitle="A tentacle slaps"),
    S("water.tentacle_sweep", "Water", "The full-moon tentacles sweep a circle (combo finisher)", [synth("water/tentacle_sweep")], 1.0,
      subtitle="Tentacles sweep"),
    S("water.cannon_charge", "Water", "Water Cannon starts charging (water pressed into a ball)", [synth("water/cannon_charge")], 0.85,
      subtitle="Water is pressed together"),
    S("water.cannon_fire", "Water", "Water Cannon fires its jet", [synth("water/cannon_fire")], 1.0, subtitle="A water jet blasts"),
    S("water.cannon_hit", "Water", "The Water Cannon's jet hits someone", [synth("water/cannon_hit")], 0.9, subtitle="A jet of water slams"),
    S("water.wave_charge", "Water", "Crashing Wave starts charging", [synth("water/wave_charge")], 0.8, subtitle="Water gathers"),
    S("water.wave_push", "Water", "Crashing Wave released (the push)", [synth("water/wave_push")], 0.8, subtitle="Bender pushes"),
    S("water.wave_release", "Water", "The wave sets off", [synth("water/wave_release")], 1.0, subtitle="A wave surges"),
    S("water.wave_crash", "Water", "The wave smashes against a wall", [synth("water/wave_crash")], 1.0, subtitle="A wave crashes"),
    S("water.wave_full", "Water", "Crashing Wave (Full Moon) fully charged", [synth("water/wave_full")], 0.9, subtitle="The water surges"),
    S("water.spout_start", "Water", "Water Spout rises", [synth("water/spout_start")], 1.0, subtitle="Water spout rises"),
    S("water.spout_end", "Water", "Water Spout collapses", [synth("water/spout_end")], 0.9, subtitle="Water spout collapses"),
    S("water.icefall_rise", "Water", "Icefall: water rises into the air", [synth("water/icefall_rise")], 0.8, subtitle="Water rises"),
    S("water.icefall_freeze", "Water", "Icefall: the water freezes into spikes", [synth("water/icefall_freeze")], 0.9, subtitle="Ice cracks"),
    S("water.icefall_smash", "Water", "An Icefall spike lands", [synth("water/icefall_smash")], 1.0, subtitle="Ice smashes"),
    S("water.barrage_form", "Water", "Frost Barrage: spikes freeze around the bender", [synth("water/barrage_form")], 0.8, subtitle="Ice spikes form"),
    S("water.spike_fire", "Water", "Frost Barrage fires a spike", [synth("water/spike_fire")], 0.8, subtitle="Ice spike flies"),
    S("water.spike_hit", "Water", "An ice spike hits", [synth("water/spike_hit")], 0.85, subtitle="Ice spike hits"),
    S("water.spike_drop", "Water", "Leftover spikes fall to the ground", [synth("water/spike_drop")], 0.6, subtitle="Ice spikes fall"),
    S("water.spout_loop", "Water", "Water Spout (client loop on the column)", [synth("water/spout_loop")], 0.6, subtitle="Water rushes"),
    S("water.wave_loop", "Water", "A rolling wave (client loop on the wave)", [synth("water/wave_loop")], 0.7, subtitle="A wave rolls"),
    S("water.shield_loop", "Water", "Tide Shield held (client loop on the bender)", [synth("water/shield_loop")], 0.4, subtitle="Water churns"),
    S("water.whip_loop", "Water", "Water Whip held (client loop on the bender)", [synth("water/whip_loop")], 0.3, subtitle="Water sloshes"),
    S("water.barrage_loop", "Water", "Frost Barrage held (client loop on the bender)", [synth("water/barrage_loop")], 0.3, subtitle="Ice hums"),
    S("water.gather_loop", "Water", "Crashing Wave charging (client loop on the bender)", [synth("water/gather_loop")], 0.5, subtitle="Water swirls"),
    S("water.blob_loop", "Water", "Icefall's water in the air (client loop)", [synth("water/blob_loop")], 0.5, subtitle="Water sloshes"),
    S("blood.seize", "Bloodbending", "Puppet Master takes hold", [synth("blood/seize")], 0.9, subtitle="Bloodbending grips"),
    S("blood.release", "Bloodbending", "Puppet Master lets go", [synth("blood/release")], 0.7, subtitle="Bloodbending releases"),
    S("blood.disarm", "Bloodbending", "Disarm wrenches a hand open", [synth("blood/disarm")], 0.9, subtitle="Hand wrenched open"),
    S("blood.loop", "Bloodbending", "Puppet Master held (client loop on the bloodbender)", [synth("blood/loop")], 0.6, subtitle="A heartbeat pounds"),
    S("water.v_splash", "Water", "Vanilla layer: splash", [van("liquid/splash"), van("liquid/splash2"), van("random/splash")], 0.6),
    S("water.v_heavy_splash", "Water", "Vanilla layer: heavy splash", [van("liquid/heavy_splash")], 0.7),
    S("water.v_swim", "Water", "Vanilla layer: swimming", [van("liquid/swim1"), van("liquid/swim2"), van("liquid/swim3"), van("liquid/swim4"),
      van("liquid/swim5"), van("liquid/swim6")], 0.6),
    S("water.v_fill", "Water", "Vanilla layer: bucket fill", [van("item/bucket/fill1"), van("item/bucket/fill2"), van("item/bucket/fill3")], 0.6),
    S("water.v_empty", "Water", "Vanilla layer: bucket empty", [van("item/bucket/empty1"), van("item/bucket/empty2"), van("item/bucket/empty3")], 0.6),
    S("water.v_bubbles", "Water", "Vanilla layer: bubble column", [van("block/bubble_column/upwards_ambient1"), van("block/bubble_column/upwards_ambient2"),
      van("block/bubble_column/upwards_ambient3")], 0.6),
    S("water.tsunami_call", "Water", "Ocean's Wrath: the sea draws back and gathers (decision 121)", [synth("water/tsunami_call")], 1.0,
      subtitle="The sea draws back"),
    S("water.tsunami_catch", "Water", "Ocean's Wrath: pulled into the tsunami, a muffled plunge (decision 121)", [synth("water/tsunami_catch")], 1.0,
      subtitle="Dragged under"),
    S("water.tsunami_slam", "Water", "Ocean's Wrath: the tsunami slams into a cliff and sprays over (decision 121)", [synth("water/tsunami_slam")], 1.0,
      subtitle="Wave slams a cliff"),
    S("water.tsunami_underwater", "Water", "Inside the tsunami (client loop): the roar heard underwater, chaotic, with knocks (decision 121)",
      [synth("water/tsunami_underwater")], 0.9, subtitle="Churning water roars"),
    S("water.tree_torn", "Water", "Ocean's Wrath tears a whole tree out and carries it off (decision 122)", [synth("water/tree_torn")], 1.0,
      subtitle="Tree torn out"),
    S("water.debris_hit", "Water", "Something carried in the tsunami hits someone, a dull thud underwater (decision 121)", [synth("water/debris_hit")], 0.9,
      subtitle="Debris thuds"),
    S("water.v_whirl", "Water", "Vanilla layer: whirlpool", [van("block/bubble_column/whirlpool_ambient1"), van("block/bubble_column/whirlpool_ambient2"),
      van("block/bubble_column/whirlpool_ambient3")], 0.6),
    S("water.v_dolphin", "Water", "Vanilla layer: dolphin splash", [van("mob/dolphin/splash1"), van("mob/dolphin/splash2"), van("mob/dolphin/splash3")], 0.6),
    S("water.v_glass", "Water", "Vanilla layer: glass break", [van("random/glass1"), van("random/glass2"), van("random/glass3")], 0.6),
    S("water.v_crystal", "Water", "Vanilla layer: amethyst break", [van("block/amethyst/break1"), van("block/amethyst/break2"), van("block/amethyst/break3"),
      van("block/amethyst/break4")], 0.6),
    S("water.v_snow", "Water", "Vanilla layer: powder snow break", [van("block/powder_snow/break1"), van("block/powder_snow/break2"),
      van("block/powder_snow/break3"), van("block/powder_snow/break4")], 0.6),
    S("water.v_frost_step", "Water", "Vanilla layer: snow step", [van("step/snow1"), van("step/snow2"), van("step/snow3"), van("step/snow4")], 0.6),
    S("blood.v_heartbeat", "Bloodbending", "Vanilla layer: warden heartbeat", [van("mob/warden/heartbeat_1"), van("mob/warden/heartbeat_2"),
      van("mob/warden/heartbeat_3"), van("mob/warden/heartbeat_4")], 0.7),
    S("blood.moon_pulse", "Bloodbending", "Moon Call: the summoned moon beats like a heart (everyone in that world hears it, every beat)",
      [van("mob/warden/heartbeat_1", 1.0, 0.55), van("mob/warden/heartbeat_2", 1.0, 0.55), van("mob/warden/heartbeat_3", 1.0, 0.55)], 0.45,
      subtitle="The moon throbs"),
    S("blood.v_underwater", "Bloodbending", "Vanilla layer: going under water (muffled rush)", [van("ambient/underwater/enter1"),
      van("ambient/underwater/enter2"), van("ambient/underwater/enter3")], 0.5),
    # ---------------------------------------------------------------- avatar (phase 8)
    S("avatar.state_start", "Avatar", "The Avatar State begins (heard by everyone nearby)", [synth("avatar/state_start")], 1.0,
      subtitle="The Avatar State awakens"),
    S("avatar.state_ignite", "Avatar", "The Avatar State's entrance builds up before the burst (decision 121)", [synth("avatar/state_ignite")], 1.0,
      subtitle="Power gathers"),
    S("avatar.state_end", "Avatar", "The Avatar State ends by itself", [synth("avatar/state_end")], 0.8, subtitle="The Avatar State fades"),
    S("avatar.state_loop", "Avatar", "Avatar State held (client loop on the avatar, heard nearby)", [synth("avatar/state_loop")], 0.35,
      subtitle="A deep hum"),
    S("avatar.v_beacon", "Avatar", "Vanilla layer: beacon activates", [van("block/beacon/activate")], 0.8),
    S("avatar.v_conduit", "Avatar", "Vanilla layer: conduit activates", [van("block/conduit/activate")], 0.7),
    S("avatar.v_thunder", "Avatar", "Vanilla layer: distant thunder", [van("ambient/weather/thunder1"), van("ambient/weather/thunder2"),
      van("ambient/weather/thunder3")], 0.5),
    # the Avatar State's giant moves (decision 109): vanilla layers for their roars, booms and splashes
    S("avatar.v_roar", "Avatar", "Vanilla layer: ravager roar (pitched down: the roar of a giant move)", [van("mob/ravager/roar1"),
      van("mob/ravager/roar2"), van("mob/ravager/roar3"), van("mob/ravager/roar4")], 0.8),
    S("avatar.v_sonic", "Avatar", "Vanilla layer: warden sonic boom (the crack of a giant impact)", [van("mob/warden/sonic_boom1"),
      van("mob/warden/sonic_boom2"), van("mob/warden/sonic_boom3"), van("mob/warden/sonic_boom4")], 0.9),
    S("avatar.v_trident_thunder", "Avatar", "Vanilla layer: channeling thunder", [van("item/trident/thunder1"), van("item/trident/thunder2")], 1.0),
    S("avatar.v_splash", "Avatar", "Vanilla layer: big splash", [van("liquid/splash"), van("liquid/splash2")], 0.9),
    S("avatar.v_ghast_fire", "Avatar", "Vanilla layer: ghast fireball", [van("mob/ghast/fireball4")], 0.8),
    S("avatar.v_anchor", "Avatar", "Vanilla layer: respawn anchor depletes", [van("block/respawn_anchor/deplete1"),
      van("block/respawn_anchor/deplete2")], 0.6),
    S("avatar.v_beacon_off", "Avatar", "Vanilla layer: beacon deactivates", [van("block/beacon/deactivate")], 0.7),
    # ---------------------------------------------------------------- hostile benders (phase 9)
    S("npc.hurt", "NPC", "A hostile bender gets hurt", [van("mob/pillager/hurt1"), van("mob/pillager/hurt2"), van("mob/pillager/hurt3")], 0.9,
      1.05, subtitle="Bender hurts"),
    S("npc.death", "NPC", "A hostile bender dies", [van("mob/pillager/death1"), van("mob/pillager/death2")], 1.0, 1.05, subtitle="Bender dies"),
    S("npc.idle", "NPC", "A hostile bender wanders (now and then)", [van("mob/pillager/idle1"), van("mob/pillager/idle2"),
      van("mob/pillager/idle3"), van("mob/pillager/idle4")], 0.5, 1.1, subtitle="Bender mutters"),
    S("npc.notice_cry", "NPC", "Layer of the notice cue: a short battle cry", [synth("npc/notice")], 0.9, subtitle="Bender shouts"),
    S("npc.v_hit", "NPC", "Vanilla layer: body hit", [van("damage/hit1"), van("damage/hit2"), van("damage/hit3")], 0.6),
    # ---------------------------------------------------------------- Hama, Iroh, the Water Tribe (requests round 2)
    S("npc.hama.voice", "NPC", "Hama says something (a chat line): a dry, low old woman's murmur", [synth("npc/hama_voice")], 0.9,
      subtitle="Hama speaks"),
    S("npc.iroh.voice", "NPC", "Iroh says something (a chat line or dialogue): a warm low 'hm-hm'", [synth("npc/iroh_voice")], 0.9,
      subtitle="Iroh speaks"),
    S("avatar.quake_rumble", "Impacts", "An aftershock after a giant impact: the ground rumbles (heard far away)", [synth("impact/quake_rumble")], 1.0,
      subtitle="The ground rumbles"),
    S("impact.air", "Impacts", "Heavy layer under strong air hits (decision 115)", [synth("impact/air_heavy")], 0.8),
    S("impact.fire", "Impacts", "Heavy layer under strong fire hits", [synth("impact/fire_heavy")], 0.8),
    S("impact.water", "Impacts", "Heavy layer under strong water hits", [synth("impact/water_heavy")], 0.8),
    S("impact.earth", "Impacts", "Heavy layer under strong earth hits", [synth("impact/earth_heavy")], 0.85),
    S("impact.lightning", "Impacts", "Heavy layer under lightning hits", [synth("impact/lightning_heavy")], 0.85),
    S("earth.seismic_sense", "Earth", "Seismic sense wakes: a low thud through the ground (only you hear it)", [van("mob/warden/heartbeat_1", 0.9, 0.5),
      van("mob/warden/heartbeat_2", 0.9, 0.5)], 0.7, subtitle="You feel the ground"),
    S("raid.horn", "World", "A Fire Nation war horn: a raid or a new wave begins (heard far away)", [synth("raid/horn")], 1.0,
      subtitle="War horn"),
    S("raid.victory", "World", "A Fire Nation raid is beaten", [van("ui/toast/challenge_complete", 1.0, 1.0), van("random/levelup", 0.8, 0.8)], 0.9,
      subtitle="Raid beaten"),
    S("npc.boss_enrage", "NPC", "Hama or Iroh gets a second wind halfway through the fight", [van("mob/warden/sonic_charge1", 1.0, 1.3),
      van("mob/warden/sonic_charge2", 1.0, 1.3)], 0.9, subtitle="A boss grows stronger"),
    S("npc.boss_breath", "NPC", "Iroh draws breath for Dragon's Breath, then roars fire (decision 121)", [synth("npc/boss_breath")], 1.0,
      subtitle="Iroh breathes fire"),
    S("npc.boss_ring", "NPC", "Iroh's Ring of Fire bursts out (decision 121)", [synth("npc/boss_ring")], 1.0, subtitle="A ring of fire bursts"),
    S("npc.boss_grab", "NPC", "Hama reaches for her victims' blood (decision 121)", [synth("npc/boss_grab")], 1.0, subtitle="Hama reaches out"),
    S("npc.boss_slam", "NPC", "A bloodbent victim is slammed down (decision 121)", [synth("npc/boss_slam")], 1.0, subtitle="Slammed down"),
    S("npc.boss_frost", "NPC", "Frost spreads under Hama's foes before the ice erupts (decision 121)", [synth("npc/boss_frost")], 1.0,
      subtitle="Frost spreads"),
    S("npc.boss_whirlpool", "NPC", "Hama's whirlpool churns round her (decision 121)", [synth("npc/boss_whirlpool")], 1.0, subtitle="Water churns"),
    S("npc.air_nomad.voice", "NPC", "An Air Nomad says something (a chat line)", [F("avatarbending:npc/tribe_voice", 1.0, 1.15)], 0.8,
      subtitle="An Air Nomad speaks"),
    S("npc.kyoshi_warrior.voice", "NPC", "A Kyoshi Warrior says something (a chat line)", [F("avatarbending:npc/tribe_voice", 1.0, 1.3)], 0.8,
      subtitle="A Kyoshi Warrior speaks"),
    S("npc.tribe.voice", "NPC", "A Water Tribe bender says something (a chat line)", [synth("npc/tribe_voice")], 0.8,
      subtitle="Water Tribe bender speaks"),
    S("npc.iroh.tea", "NPC", "Iroh pours you a cup of tea", [synth("npc/tea_pour")], 0.8, subtitle="Tea is poured"),
    S("npc.iroh.gift", "NPC", "Iroh hands over his lightning scroll", [synth("npc/scroll_gift")], 0.9, subtitle="Iroh gives a scroll"),
    S("block.hamas_chest.locked", "Blocks", "Hama's chest tried without the key: the padlock rattles", [synth("block/chest_locked")], 0.9,
      subtitle="Lock rattles"),
    S("block.hamas_chest.unlock", "Blocks", "Hama's key turns in the lock and the padlock drops", [synth("block/chest_unlock")], 1.0,
      subtitle="Lock opens"),
    S("block.sun_lens.shimmer", "Blocks", "Now and then at noon, under the Fire Temple's sun lens: a soft shimmer of light", [synth("block/sun_shimmer")],
      0.6, subtitle="Sunlight shimmers"),
    # ---------------------------------------------------------------- items (phase 10)
    S("item.waterskin_equip", "Items", "Waterskin put on (chest slot)", [van("item/armor/equip_leather1"), van("item/armor/equip_leather2"),
      van("item/armor/equip_leather3"), van("item/armor/equip_leather4"), van("item/armor/equip_leather5"), van("item/armor/equip_leather6")], 0.9,
      subtitle="Waterskin strapped on"),
    S("item.waterskin_fill", "Items", "Waterskin refilled at a water source", [synth("item/waterskin_fill")], 0.8, subtitle="Waterskin fills"),
    S("item.waterskin_draw", "Items", "Water pulled out of the worn waterskin", [synth("item/waterskin_draw")], 0.8, subtitle="Waterskin uncorked"),
    S("item.waterskin_empty", "Items", "The last water leaves the waterskin (Icefall / Frost Barrage)", [synth("item/waterskin_empty")], 0.6,
      subtitle="Waterskin empties"),
    S("item.v_bottle_fill", "Items", "Vanilla layer: bottle fill", [van("item/bottle/fill1"), van("item/bottle/fill2"), van("item/bottle/fill3"),
      van("item/bottle/fill4")], 0.7),
    S("item.staff_equip", "Items", "Wind staff taken in hand", [synth("item/staff_equip")], 0.5, subtitle="Wind staff swishes"),
    S("item.staff_glide_start", "Items", "Gliding on the wind staff begins", [synth("item/staff_glide_start")], 0.9, subtitle="Glider snaps open"),
    S("item.staff_glide_loop", "Items", "Gliding on the wind staff (client loop on the glider)", [synth("item/staff_glide_loop")], 0.4,
      subtitle="Wind rushes"),
    S("item.staff_boost", "Items", "Wind staff boost while gliding", [synth("item/staff_boost")], 0.9, subtitle="Gust pushes the glider"),
    S("item.glider_charge", "Items", "Glider: the charged boost's meter fills (heard by the flyer, decision 121)", [synth("item/glider_charge")], 0.7,
      subtitle="Air gathers under the glider"),
    S("item.glider_charged_boost", "Items", "Glider: the charged boost goes off (decision 121)", [synth("item/glider_charged_boost")], 1.0,
      subtitle="Glider blasts forward"),
    S("item.v_firework", "Items", "Vanilla layer: firework launch", [van("fireworks/launch1")], 0.5),
    S("air.staff_slash", "Air", "Wind staff slash (release frame)", [synth("air/staff_slash")], 0.9, subtitle="Staff slashes the air"),
    S("item.scroll_open", "Items", "A scroll is unrolled", [synth("item/scroll_open")], 0.6, subtitle="Scroll unrolls"),
    S("item.scroll_learn", "Items", "A technique is learned from a scroll", [synth("item/scroll_learn")], 0.9, subtitle="Technique learned"),
    S("item.scroll_fail", "Items", "A scroll that cannot teach its reader (not fit, not experienced enough)", [synth("item/scroll_fail")], 0.6,
      subtitle="Scroll refuses"),
    S("item.v_enchant", "Items", "Vanilla layer: enchanting table", [van("block/enchantment_table/enchant1"), van("block/enchantment_table/enchant2"),
      van("block/enchantment_table/enchant3")], 0.6),
    S("item.v_bundle", "Items", "Vanilla layer: bundle insert", [van("item/bundle/insert1"), van("item/bundle/insert2"), van("item/bundle/insert3")], 0.6),
    # ---------------------------------------------------------------- spirit world, meditation, dialogue
    S("dialogue.blip", "Spirit World", "Each letter of spirit dialogue (Tui pitch 0.75, La pitch 1.35, +-0.06)", [synth("dialogue/blip")], 0.5),
    S("dialogue.open", "Spirit World", "Spirit dialogue opens (UI)", [synth("dialogue/open")], 0.6),
    S("dialogue.close", "Spirit World", "Spirit dialogue closes (UI)", [synth("dialogue/close")], 0.55),
    S("dialogue.hover", "Spirit World", "Mouse over a dialogue option (UI)", [synth("dialogue/hover")], 0.35),
    S("dialogue.choose", "Spirit World", "Dialogue option picked (UI)", [synth("dialogue/choose")], 0.6),
    S("dialogue.next", "Spirit World", "Next dialogue line (UI)", [synth("dialogue/next")], 0.4),
    S("spirit.ambience", "Spirit World", "Spirit World ambience: biome loop (minecraft:audio/ambient_sounds)", [synth("spirit/ambience")], 0.5,
      subtitle="Spirits hum"),
    S("spirit.chime", "Spirit World", "A far-off chime now and then (biome ambience addition)", [synth("spirit/chime")], 0.35,
      subtitle="Distant chime"),
    S("spirit.meditate_start", "Meditation", "A bender sits down to meditate", [synth("spirit/meditate_start")], 0.5, subtitle="Someone meditates"),
    S("spirit.meditate_end", "Meditation", "A bender stands up from meditation", [synth("spirit/meditate_end")], 0.35, subtitle="Meditation ends"),
    S("spirit.veil_calls", "Spirit World", "The meditation mini-game opens (played at the avatar)", [synth("spirit/veil_calls")], 0.7,
      subtitle="The veil calls"),
    S("spirit.minigame_tick", "Meditation", "Mini-game: the moonbeam turns (UI)", [synth("spirit/minigame_tick")], 0.35),
    S("spirit.minigame_hit", "Meditation", "Mini-game: a hit (UI; pitch rises with each hit)", [synth("spirit/minigame_hit")], 0.6),
    S("spirit.minigame_success", "Meditation", "Mini-game won (UI)", [synth("spirit/minigame_success")], 0.75),
    S("spirit.minigame_fail", "Meditation", "Mini-game missed or given up (UI)", [synth("spirit/minigame_fail")], 0.6),
    S("spirit.cross", "Spirit World", "Someone crosses the veil (positional, at both ends)", [synth("spirit/cross")], 0.9,
      subtitle="The veil parts"),
    S("spirit.arrive", "Spirit World", "Arriving on the spirit island, or caught after falling off it", [synth("spirit/arrive")], 0.7,
      subtitle="Spirit chime"),
    S("spirit.veil_in", "Spirit World", "Screen veil when entering the Spirit World (UI)", [synth("spirit/veil_in")], 0.6),
    S("spirit.veil_out", "Spirit World", "Screen veil when leaving the Spirit World (UI)", [synth("spirit/veil_out")], 0.6),
    S("spirit.scroll_appears", "Meditation", "The firebending scroll appears in the Fire Temple", [synth("spirit/scroll_appears")], 0.9,
      subtitle="Flames reveal a scroll"),
    S("spirit.moon_learned", "Meditation", "The moon blessing is learned at the oasis", [synth("spirit/moon_learned")], 0.85,
      subtitle="The moon answers"),
    S("spirit.trade", "Spirit World", "The trade with Tui and La is made", [synth("spirit/trade")], 0.9, subtitle="The spirits take their due"),
    # ---------------------------------------------------------------- decision 128: Wan Shi Tong's library
    S("owl.hoot", "Library", "Wan Shi Tong hoots as he takes wing", [synth("owl/hoot")], 1.0, subtitle="Wan Shi Tong hoots"),
    S("owl.voice", "Library", "Wan Shi Tong speaks (with his talking animation)", [synth("owl/voice")], 0.9, subtitle="Wan Shi Tong speaks"),
    S("owl.wings", "Library", "Wan Shi Tong's wings as he flies between his hall and the dome", [synth("owl/wings")], 1.0, subtitle="Great wings beat"),
    S("owl.carry", "Library", "Wan Shi Tong carries a visitor up to the overworld", [synth("owl/carry")], 1.0, subtitle="Wan Shi Tong carries someone away"),
    S("library.seal_close", "Library", "The guardian's seal closes the doorway and the dome while treasure is out", [synth("library/seal_close")], 1.2,
      subtitle="A seal closes the way out"),
    S("library.seal_open", "Library", "The seal lifts once everything is back", [synth("library/seal_open")], 1.0, subtitle="The seal lifts"),
    S("library.taken_back", "Library", "Treasure found outside the library goes back to its chest", [synth("library/taken_back")], 0.8,
      subtitle="Stolen treasure vanishes"),
    # ---------------------------------------------------------------- decision 128: Koh
    S("koh.v_voice", "Koh", "Koh's whisper (layer)", [synth("koh/voice")], 1.0, subtitle="Koh whispers"),
    S("koh.v_listen", "Koh", "The warden's listening growl, deep (layer under Koh's voice)",
      [van(f"mob/warden/listening_{i}") for i in range(1, 6)], 0.6),
    S("koh.v_creak", "Koh", "Creaking twitches and steps (layer under Koh's feet)",
      [van("mob/creaking/creaking_twitch")] + [van(f"mob/creaking/creaking_step{i}") for i in range(1, 6)], 0.7),
    S("koh.v_shriek", "Koh", "A sculk shrieker's shriek (layer under Koh's scream)", [van(f"block/sculk_shrieker/shriek{i}") for i in range(1, 6)], 0.9),
    S("koh.v_roar", "Koh", "The warden's roar (layer under Koh's roar)", [van(f"mob/warden/roar_{i}") for i in range(1, 6)], 0.9),
    S("koh.v_moan", "Koh", "A ghast's moan, slowed (layer)", [van(f"mob/ghast/moan{i}") for i in range(1, 8)], 0.6),
    S("koh.v_scream", "Koh", "Koh's jumpscare shriek (layer)", [synth("koh/scream")], 1.2),
    S("koh.scream_ui", "Koh", "Koh's jumpscare, in the victim's ears (UI)", [synth("koh/scream")], 1.0),
    S("koh.v_sting", "Koh", "The horror sting (layer)", [synth("koh/sting")], 1.1),
    S("koh.heartbeat", "Koh", "A heartbeat loop while Koh talks to you (client loop)", [synth("koh/heartbeat")], 0.9),
    S("koh.lair_drone", "Koh", "Koh's lair: the dark drone loop (client loop)", [synth("koh/lair_drone")], 0.7),
    S("koh.v_skitter", "Koh", "Koh's feet clicking (layer)", [synth("koh/skitter")], 0.8),
    S("koh.v_rush", "Koh", "Koh's rush (layer)", [synth("koh/rush")], 1.0),
    S("koh.blink", "Koh", "Koh slips away and back", [synth("koh/blink")], 0.9, subtitle="Koh vanishes"),
    S("koh.face_change", "Koh", "Koh changes his face", [synth("koh/face_change")], 1.0, subtitle="Koh changes faces"),
    S("koh.prompt", "Koh", "One of Koh's keys appears on the screen", [synth("koh/prompt")], 0.8),
    S("koh.prompt_hit", "Koh", "A key pressed in time (UI)", [synth("koh/prompt_hit")], 0.5),
    S("koh.prompt_miss", "Koh", "A key missed (UI)", [synth("koh/prompt_miss")], 0.8),
    S("koh.v_strike", "Koh", "Koh rears and strikes (layer)", [synth("koh/strike")], 1.0),
    S("koh.bite", "Koh", "Koh's jaws snap", [synth("koh/bite")], 1.0, subtitle="Koh bites"),
    S("koh.crush", "Koh", "The monster face's crushing blow", [synth("koh/crush")], 1.1, subtitle="A crushing blow"),
    S("koh.v_roar_synth", "Koh", "Koh's roar (layer)", [synth("koh/roar")], 1.0),
    S("koh.v_defeat", "Koh", "Koh's wail as he is beaten (layer)", [synth("koh/defeat")], 1.0),
    S("koh.v_notice", "Koh", "Koh notices a visitor (layer)", [synth("koh/notice")], 0.9),
    S("koh.secret", "Koh", "Koh tells an avatar the secret of reaching Tui and La", [synth("koh/secret")], 0.9, subtitle="A secret is told"),
    S("koh.face_back", "Koh", "A stolen face comes back", [synth("koh/face_back")], 0.8, subtitle="Your face returns"),
    S("koh.v_gather", "Koh", "The bender face gathers an element (layer)", [synth("koh/gather")], 0.9),
]

# =============================================================================================== cues
CUES: list[Cue] = [
    Cue("status.burnout_start", "Burn-out starts", [Layer("status.burnout_start"), Layer("status.burnout_fizz", 1.0, 0.7, 0.05, 2)]),
    Cue("status.burnout_end", "Burn-out ends", [Layer("status.burnout_end")]),
    # air
    Cue("air.gust", "Gust release frame", [Layer("air.gust"), Layer("air.v_wind_charge", 0.6, 1.5, 0.08)]),
    Cue("air.impact", "Gust / Gale Slash / air slice hits an entity", [Layer("air.gust_impact"), Layer("air.v_breeze_burst", 0.5, 1.6, 0.1), Layer("impact.air", 0.8, 1.0, 0.08)]),
    Cue("air.vortex_start", "Vortex Beam starts", [Layer("air.v_inhale", 0.8, 1.2), Layer("air.charge", 0.5, 1.4, 0.05)]),
    Cue("air.vortex_end", "Vortex Beam ends", [Layer("air.puff_end")]),
    Cue("air.vortex_push", "Vortex Beam: the wheel pushes the catch further out (decision 121)", [Layer("air.v_whirl", 0.6, 1.4, 0.08),
        Layer("air.v_wind_charge", 0.35, 1.6, 0.1)]),
    Cue("air.vortex_pull", "Vortex Beam: the wheel draws the catch closer (decision 121)", [Layer("air.v_inhale", 0.6, 1.3, 0.08),
        Layer("air.v_whirl", 0.4, 1.1, 0.1)]),
    Cue("air.scooter_start", "Air Scooter forms", [Layer("air.scooter_start"), Layer("air.v_jump", 0.5, 1.3, 0.05, 1)]),
    Cue("air.scooter_end", "Air Scooter ends (toggle off, hit, out of stamina, sneak + jump)", [Layer("air.puff_end"), Layer("air.v_slide", 0.5, 1.2)]),
    Cue("air.charge", "Gale Slash / Stomp Burst charge starts", [Layer("air.charge"), Layer("air.v_charge", 0.5, 1.1, 0.08)]),
    Cue("air.gale_slash", "Gale Slash release frame", [Layer("air.slash"), Layer("air.v_wind_charge", 0.5, 1.8, 0.1)]),
    Cue("air.stomp", "Stomp Burst release frame (foot lands)", [Layer("air.stomp"), Layer("air.stomp_crack", 1.0, 1.0, 0.05, 1),
        Layer("air.v_smash", 0.7, 1.2), Layer("earth.v_basalt", 0.6, 0.8, 0.1, 2), Layer("impact.air", 0.9, 0.85, 0.06)]),
    Cue("air.stomp_spray", "Stomp Burst's dust bursts out of the cracks (played by the cloud when it starts spraying)",
        [Layer("air.stomp_spray"), Layer("air.v_wind_charge", 0.6, 0.6, 0.08), Layer("earth.v_basalt", 0.5, 0.7, 0.1, 1)]),
    Cue("air.twister_start", "Twister release frame", [Layer("air.twister_start"), Layer("air.v_whirl", 0.8, 0.9)]),
    Cue("air.twister_launch", "The bender walks into their own Twister and is launched", [Layer("air.v_jump", 1.0, 1.0), Layer("air.gust", 0.7, 0.8, 0.05, 1)]),
    Cue("air.twister_end", "Twister fades", [Layer("air.puff_end", 0.8, 0.7)]),
    Cue("air.sphere_start", "Wind Sphere release frame", [Layer("air.sphere_start"), Layer("air.v_inhale", 0.5, 1.4, 0.08)]),
    Cue("air.sphere_hit", "Wind Sphere absorbs a hit or projectile", [Layer("air.sphere_hit"), Layer("air.v_deflect", 0.6, 1.2, 0.1)]),
    Cue("air.sphere_end", "Wind Sphere bursts, is dismissed or runs out", [Layer("air.sphere_pop")]),
    Cue("air.tempest_launch", "Sky Tempest release frame (lift-off)", [Layer("air.tempest_launch"), Layer("air.v_jump", 0.8, 0.9), Layer("air.v_breeze_burst", 0.6, 0.9, 0.05, 2)]),
    Cue("air.tempest_slice", "Sky Tempest fires a slice", [Layer("air.tempest_slice"), Layer("air.v_wind_charge", 0.3, 2.0, 0.1)]),
    Cue("air.tempest_end", "Sky Tempest ends (the bender starts falling)", [Layer("air.puff_end")]),
    Cue("air.light_step", "Light Step reduces fall damage", [Layer("air.light_step")]),
    # fire and lightning
    Cue("fire.fireball", "Fireball release frame", [Layer("fire.fireball"), Layer("fire.v_fireball", 0.5, 1.3, 0.1)]),
    Cue("fire.impact", "A fire projectile hits", [Layer("fire.impact"), Layer("fire.v_ignite", 0.6, 1.2, 0.1), Layer("impact.fire", 0.8, 1.0, 0.08)]),
    Cue("fire.stream_start", "Flame Stream start", [Layer("fire.stream_start"), Layer("fire.v_blaze", 0.5, 1.4, 0.08)]),
    Cue("fire.stream_end", "Flame Stream / Inferno Blast end", [Layer("fire.stream_end"), Layer("fire.v_fizz", 0.4, 1.3, 0.1, 2)]),
    Cue("fire.kick_windup", "Crescent Kick wind-up (the foot ignites)", [Layer("fire.v_ignite", 0.7, 0.9, 0.08)]),
    Cue("fire.kick", "Crescent Kick release frame", [Layer("fire.kick"), Layer("fire.v_fireball", 0.4, 0.9, 0.08), Layer("fire.v_sweep", 0.5, 0.7, 0.08)]),
    Cue("fire.guard", "Flame Guard raised", [Layer("fire.guard"), Layer("fire.v_blaze", 0.4, 1.0, 0.08)]),
    Cue("fire.guard_block", "Flame Guard blocks a fire attack", [Layer("fire.guard_block"), Layer("fire.v_fizz", 0.6, 1.0, 0.1),
                                                                  Layer("fire.v_blaze_hit", 0.4, 1.3, 0.1)]),
    Cue("fire.bow_form", "Fire Bow forms (decision 121)", [Layer("fire.bow_form"), Layer("fire.v_ignite", 0.7, 0.8, 0.05),
        Layer("fire.v_blaze", 0.35, 1.2, 0.1, 6)]),
    Cue("fire.bow_draw", "Fire Bow: drawing the string", [Layer("fire.bow_draw"), Layer("fire.v_crackle", 0.4, 1.1, 0.1)]),
    Cue("fire.bow_full", "Fire Bow: full draw", [Layer("fire.bow_full"), Layer("fire.v_ignite", 0.4, 1.4, 0.05)]),
    Cue("fire.bow_release", "Fire Bow: the beam is loosed (decision 122: heavier)", [Layer("fire.bow_release"),
        Layer("impact.fire", 1.0, 0.9, 0.05), Layer("fire.v_fireball", 0.9, 0.85, 0.05), Layer("fire.v_explode", 0.45, 1.5, 0.05),
        Layer("avatar.v_sonic", 0.3, 1.7, 0.05), Layer("fire.v_sweep", 0.6, 0.6, 0.05)]),
    Cue("fire.bow_hit", "Fire Bow: the beam strikes a wall", [Layer("fire.bow_hit"), Layer("fire.v_blaze_hit", 0.4, 1.2, 0.1),
        Layer("fire.v_fizz", 0.3, 1.0, 0.1, 2)]),
    Cue("fire.bow_reload", "Fire Bow: a new arrow forms", [Layer("fire.bow_reload"), Layer("fire.v_fire", 0.5, 1.1, 0.1, 10),
        Layer("fire.v_blaze", 0.25, 1.3, 0.1, 30)]),
    Cue("fire.bow_nock", "Fire Bow: the arrow is set on the string", [Layer("fire.bow_nock"), Layer("fire.v_ignite", 0.5, 1.5, 0.05)]),
    Cue("fire.bow_off", "Fire Bow put away", [Layer("fire.bow_off"), Layer("fire.v_fizz", 0.5, 1.2, 0.05)]),
    Cue("fire.bow_fizzle", "Fire Bow: too tired to loose", [Layer("fire.bow_fizzle"), Layer("fire.v_fizz", 0.5, 0.9, 0.05)]),
    Cue("fire.slam_gather", "Fire Slam gather frame", [Layer("fire.slam_gather"), Layer("fire.v_blaze", 0.5, 0.7, 0.05)]),
    Cue("fire.slam_throw", "Fire Slam release frame (slammed down)", [Layer("fire.slam_throw")]),
    Cue("fire.slam", "Fire Slam explosion", [Layer("fire.explosion"), Layer("fire.v_explode", 0.8, 1.1, 0.08), Layer("fire.v_fire", 0.6, 1.0, 0.1, 4), Layer("impact.fire", 1.0, 0.85, 0.05)]),
    Cue("fire.daggers_on", "Fire Daggers toggled on", [Layer("fire.daggers_on"), Layer("fire.v_ignite", 0.6, 1.3, 0.08)]),
    Cue("fire.daggers_off", "Fire Daggers toggled off", [Layer("fire.daggers_off"), Layer("fire.v_fizz", 0.4, 1.6, 0.1)]),
    Cue("fire.dagger_stab", "Dagger combo strikes 1 and 2 (lead stab, lunge): a short sharp thrust of flame", [Layer("fire.dagger_swing", 0.9, 1.45, 0.08), Layer("fire.v_fizz", 0.35, 1.8, 0.1), Layer("fire.v_sweep", 0.3, 1.5, 0.1)]),
    Cue("fire.dagger_plunge", "Dagger combo strike 3 (overhand plunge): heavier, coming down", [Layer("fire.dagger_swing", 1.0, 0.95, 0.05), Layer("fire.v_sweep", 0.5, 0.9, 0.08), Layer("fire.v_fizz", 0.3, 1.2, 0.1)]),
    Cue("fire.dagger_finisher", "Dagger combo finisher: both blades driven in", [Layer("fire.dagger_swing", 1.0, 0.8, 0.05), Layer("fire.v_strong", 0.6, 1.0, 0.08)]),
    Cue("fire.dagger_rip", "Dagger combo finisher: the blades torn out sideways", [Layer("fire.dagger_swing", 1.0, 0.68, 0.05), Layer("fire.v_strong", 0.7, 0.85, 0.08), Layer("fire.v_sweep", 0.5, 0.75, 0.1)]),
    Cue("fire.dagger_hit", "A dagger strike hits", [Layer("fire.impact", 0.7, 1.3, 0.1), Layer("fire.v_blaze_hit", 0.3, 1.5, 0.1), Layer("impact.fire", 0.45, 1.25, 0.1)]),
    Cue("fire.inferno_start", "Inferno Blast start", [Layer("fire.inferno_start"), Layer("fire.v_fireball", 0.6, 0.7, 0.05, 8)]),
    Cue("fire.inferno_noon_start", "Inferno Blast (Noon) start", [Layer("fire.inferno_start", 1.2, 0.8, 0.03),
                                                                   Layer("fire.v_explode", 0.5, 0.6, 0.05, 16), Layer("fire.v_fireball", 0.8, 0.5, 0.05, 16)]),
    Cue("fire.ember_skin", "Ember Skin protects from fire or lava", [Layer("fire.ember_skin"), Layer("fire.v_fizz", 0.25, 1.5, 0.1)]),
    Cue("lightning.charge", "Lightning Strike charge starts", [Layer("lightning.charge"), Layer("lightning.v_charge", 0.5, 1.5, 0.08)]),
    Cue("lightning.strike", "Lightning leaves the fingertips", [Layer("lightning.strike"), Layer("lightning.v_trident", 0.8, 1.2, 0.08),
                                                               Layer("lightning.v_thunder", 0.6, 1.3, 0.1, 2)]),
    Cue("lightning.impact", "Lightning hits", [Layer("lightning.strike", 0.6, 0.8, 0.08), Layer("fire.v_explode", 0.3, 1.7, 0.1), Layer("impact.lightning", 1.0, 1.0, 0.06)]),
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
                                                 Layer("earth.v_basalt", 0.6, 0.8, 0.1, 2), Layer("impact.earth", 1.0, 0.95, 0.06)]),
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
    Cue("earth.fist_hit", "Stone fist punch hits", [Layer("earth.fist_hit"), Layer("earth.v_golem_hit", 0.4, 1.2, 0.1), Layer("impact.earth", 0.6, 1.2, 0.08)]),
    Cue("earth.fist_finisher", "Stone Fists combo finisher hits", [Layer("earth.fist_finisher"), Layer("earth.v_smash", 0.7, 1.0, 0.08),
                                                                   Layer("earth.v_basalt", 0.5, 0.9, 0.1, 2), Layer("impact.earth", 0.9, 0.9, 0.06)]),
    Cue("earth.dust_on", "Dust Veil cloud kicked up", [Layer("earth.dust_on"), Layer("earth.v_sand", 0.6, 0.9, 0.1),
                                                       Layer("earth.v_heavy_step", 0.4, 0.7, 0.08)]),
    Cue("earth.dust_off", "Dust Veil disperses", [Layer("earth.dust_off"), Layer("earth.v_sand", 0.5, 1.1, 0.1)]),
    Cue("earth.sky_call", "Sky Crash: boulder called", [Layer("earth.sky_call"), Layer("earth.v_heavy_step", 0.6, 0.7, 0.05)]),
    Cue("earth.sky_crash", "Sky Crash boulder lands", [Layer("earth.sky_crash"), Layer("earth.v_smash_heavy", 0.9, 0.8, 0.05),
                                                       Layer("fire.v_explode", 0.5, 0.6, 0.05), Layer("earth.v_basalt", 0.7, 0.7, 0.1, 3),
                                                       Layer("earth.v_deepslate", 0.6, 0.6, 0.1, 6), Layer("impact.earth", 1.0, 0.75, 0.05)]),
    Cue("earth.wave_start", "Earth Wave starts", [Layer("earth.wave_start"), Layer("earth.v_heavy_step", 0.6, 0.7, 0.08),
                                                  Layer("earth.v_deepslate_place", 0.5, 0.6, 0.08, 3)]),
    Cue("earth.wave_hit", "Earth Wave knocks someone over", [Layer("earth.wave_hit"), Layer("earth.v_stone", 0.5, 0.8, 0.1), Layer("impact.earth", 0.7, 1.05, 0.08)]),
    Cue("earth.wave_end", "Earth Wave settles", [Layer("earth.wave_end"), Layer("earth.v_stone_step", 0.5, 0.7, 0.1, 2)]),
    Cue("water.draw", "Water pulled from a source", [Layer("water.draw"), Layer("water.v_fill", 0.5, 1.2, 0.08)]),
    Cue("water.steam", "Water meets fire", [Layer("water.steam"), Layer("fire.v_fizz", 0.6, 1.0, 0.1)]),
    Cue("water.shield_form", "Tide Shield forms", [Layer("water.shield_form"), Layer("water.v_swim", 0.5, 1.0, 0.1)]),
    Cue("water.shield_hit", "Tide Shield hit", [Layer("water.shield_hit"), Layer("water.v_splash", 0.5, 1.1, 0.1)]),
    Cue("water.shield_hiss", "Fire on the Tide Shield", [Layer("water.shield_hiss"), Layer("fire.v_fizz", 0.6, 0.9, 0.1)]),
    Cue("water.shield_burst", "Tide Shield bursts", [Layer("water.shield_burst"), Layer("water.v_heavy_splash", 0.7, 1.0, 0.08)]),
    Cue("water.shield_end", "Tide Shield let go", [Layer("water.shield_end"), Layer("water.v_empty", 0.5, 1.0, 0.1)]),
    Cue("water.whip_on", "Water Whip drawn", [Layer("water.whip_on"), Layer("water.v_fill", 0.4, 1.3, 0.1)]),
    Cue("water.whip_crack", "Water Whip lash lands", [Layer("water.whip_crack"), Layer("water.v_swim", 0.4, 1.4, 0.1)]),
    Cue("water.whip_hit", "Water Whip hits", [Layer("water.whip_hit"), Layer("water.v_splash", 0.5, 1.2, 0.1), Layer("impact.water", 0.7, 1.1, 0.08)]),
    Cue("water.whip_off", "Water Whip put away", [Layer("water.whip_off"), Layer("water.v_empty", 0.5, 1.1, 0.1)]),
    Cue("water.freeze_cast", "Deep Freeze cast", [Layer("water.freeze_cast"), Layer("water.v_crystal", 0.4, 1.4, 0.1)]),
    Cue("water.freeze", "Something freezes", [Layer("water.freeze"), Layer("water.v_snow", 0.6, 0.9, 0.1), Layer("water.v_crystal", 0.4, 0.8, 0.1, 4)]),
    Cue("water.ice_shatter", "Ice shatters", [Layer("water.ice_shatter"), Layer("water.v_glass", 0.7, 0.9, 0.1)]),
    Cue("water.ice_melt", "Ice melts", [Layer("water.ice_melt"), Layer("water.v_swim", 0.3, 1.5, 0.1)]),
    Cue("water.wave_charge", "Crashing Wave charging", [Layer("water.wave_charge"), Layer("water.v_whirl", 0.5, 1.0, 0.1)]),
    Cue("water.tentacle_slap", "A tentacle slaps", [Layer("water.tentacle_slap"), Layer("earth.v_stone", 0.4, 0.5, 0.1), Layer("impact.water", 0.85, 0.85, 0.06)]),
    Cue("water.tentacle_sweep", "Tentacles sweep", [Layer("water.tentacle_sweep"), Layer("water.tentacle_slap", 0.6, 0.8, 0.1, 6)]),
    Cue("water.cannon_fire", "Water Cannon fires", [Layer("water.cannon_fire"), Layer("water.v_glass", 0.2, 0.6, 0.1)]),
    Cue("water.cannon_hit", "The jet hits", [Layer("water.cannon_hit"), Layer("earth.v_stone", 0.35, 0.6, 0.1), Layer("impact.water", 0.9, 0.9, 0.06)]),
    Cue("water.wave_push", "Crashing Wave released", [Layer("water.wave_push"), Layer("fire.v_sweep", 0.4, 0.7, 0.08)]),
    Cue("water.wave_release", "The wave sets off", [Layer("water.wave_release"), Layer("water.v_heavy_splash", 0.6, 0.8, 0.08)]),
    Cue("water.wave_crash", "The wave smashes against a wall", [Layer("water.wave_crash"), Layer("water.v_heavy_splash", 0.9, 0.7, 0.05),
                                                                 Layer("water.v_splash", 0.6, 0.8, 0.1, 3), Layer("impact.water", 1.0, 0.8, 0.05)]),
    Cue("water.wave_full", "Crashing Wave fully charged", [Layer("water.wave_full"), Layer("water.v_bubbles", 0.5, 1.2, 0.08)]),
    Cue("water.spout_start", "Water Spout rises", [Layer("water.spout_start"), Layer("water.v_bubbles", 0.6, 1.0, 0.08),
                                                   Layer("water.v_dolphin", 0.5, 0.8, 0.1)]),
    Cue("water.spout_end", "Water Spout collapses", [Layer("water.spout_end"), Layer("water.v_heavy_splash", 0.7, 0.9, 0.08)]),
    Cue("water.icefall_rise", "Icefall: water rises", [Layer("water.icefall_rise"), Layer("water.v_fill", 0.6, 0.8, 0.08)]),
    Cue("water.icefall_freeze", "Icefall: the water freezes", [Layer("water.icefall_freeze"), Layer("water.v_crystal", 0.6, 0.9, 0.1)]),
    Cue("water.icefall_smash", "An Icefall spike lands", [Layer("water.icefall_smash"), Layer("water.v_glass", 0.7, 0.8, 0.1),
                                                          Layer("earth.v_stone", 0.5, 0.8, 0.1), Layer("impact.water", 0.6, 1.2, 0.1)]),
    Cue("water.barrage_form", "Frost Barrage forms", [Layer("water.barrage_form"), Layer("water.v_crystal", 0.5, 1.2, 0.1)]),
    Cue("water.spike_fire", "Frost Barrage fires", [Layer("water.spike_fire"), Layer("water.v_frost_step", 0.4, 1.4, 0.1)]),
    Cue("water.spike_hit", "An ice spike hits", [Layer("water.spike_hit"), Layer("water.v_glass", 0.4, 1.3, 0.1), Layer("impact.water", 0.5, 1.3, 0.1)]),
    Cue("water.spike_drop", "Leftover spikes fall", [Layer("water.spike_drop"), Layer("water.v_crystal", 0.3, 1.5, 0.1, 3)]),
    Cue("avatar.state_start", "The Avatar State begins", [Layer("avatar.state_start"), Layer("avatar.v_beacon", 0.8, 0.8, 0.03),
        Layer("avatar.v_conduit", 0.6, 1.2, 0.03, 4), Layer("avatar.v_thunder", 0.5, 1.3, 0.05, 16)]),
    Cue("avatar.state_ignite", "The Avatar State's entrance builds up", [Layer("avatar.state_ignite"), Layer("avatar.v_conduit", 0.7, 0.7, 0.03),
        Layer("blood.v_underwater", 0.4, 0.6, 0.05)]),
    Cue("avatar.state_end", "The Avatar State fades", [Layer("avatar.state_end"), Layer("avatar.v_beacon_off", 0.7, 0.9, 0.03),
        Layer("avatar.v_anchor", 0.4, 1.4, 0.05, 6)]),
    Cue("item.waterskin_fill", "Waterskin refilled", [Layer("item.waterskin_fill"), Layer("item.v_bottle_fill", 0.7, 0.8, 0.05)]),
    Cue("item.waterskin_draw", "Water from the waterskin", [Layer("item.waterskin_draw"), Layer("item.v_bundle", 0.4, 1.3, 0.05)]),
    Cue("item.staff_glide_start", "Wind staff glide starts", [Layer("item.staff_glide_start"), Layer("air.v_wind_charge", 0.5, 1.4, 0.05)]),
    Cue("item.glider_charged_boost", "Glider charged boost (decision 121)", [Layer("item.glider_charged_boost"),
        Layer("air.v_wind_charge", 0.9, 0.7, 0.05), Layer("air.v_breeze_burst", 0.6, 0.8, 0.05, 2), Layer("item.v_firework", 0.5, 0.8, 0.05)]),
    Cue("item.staff_boost", "Wind staff boost", [Layer("item.staff_boost"), Layer("item.v_firework", 0.4, 1.3, 0.05)]),
    Cue("air.staff_slash", "Wind staff slash", [Layer("air.staff_slash"), Layer("air.v_wind_charge", 0.6, 1.6, 0.08)]),
    Cue("avatar.full_potential", "An element's full potential is learned", [Layer("item.scroll_learn", 0.9, 0.8),
        Layer("avatar.v_beacon", 0.9, 1.3, 0.03), Layer("avatar.v_conduit", 0.7, 0.9, 0.03, 6), Layer("item.v_enchant", 0.7, 0.8, 0.05, 10)]),
    Cue("item.scroll_learn", "Learned from a scroll", [Layer("item.scroll_learn"), Layer("item.v_enchant", 0.7, 1.0, 0.05, 2),
        Layer("ui.unlock_level", 0.4, 1.2, 0.02, 6)]),
    Cue("npc.notice", "A hostile bender notices a player and takes its stance", [Layer("npc.notice_cry"),
        Layer("ui.fighting_on", 0.8, 0.9, 0.05, 2)]),
    Cue("blood.seize", "Puppet Master takes hold", [Layer("blood.seize"), Layer("blood.v_heartbeat", 0.8, 0.9, 0.05),
                                                    Layer("blood.v_underwater", 0.4, 0.6, 0.05)]),
    Cue("blood.release", "Puppet Master lets go", [Layer("blood.release"), Layer("blood.v_heartbeat", 0.5, 0.7, 0.05)]),
    Cue("blood.disarm", "Disarm", [Layer("blood.disarm"), Layer("blood.v_heartbeat", 0.6, 1.1, 0.05)]),
    # ---------------------------------------------------------------- Avatar State moves (decision 109)
    Cue("air.sky_maelstrom_rise", "Sky Maelstrom: the avatar spins up through the forming tornado",
        [Layer("air.v_whirl", 1.0, 0.6), Layer("air.v_elytra", 1.0, 0.7), Layer("air.v_charge", 0.8, 0.6), Layer("air.v_whirl", 0.9, 0.8, 0.05, 30),
         Layer("air.v_whirl", 1.0, 1.0, 0.05, 60), Layer("avatar.v_roar", 0.6, 0.7, 0.05, 80)]),
    Cue("air.sky_maelstrom_roar", "Sky Maelstrom: the tornado complete, roaring",
        [Layer("avatar.v_roar", 1.0, 0.55), Layer("air.v_breeze_burst", 1.0, 0.5), Layer("lightning.v_thunder", 0.6, 0.6)]),
    Cue("air.gale_cannon_gather", "Gale Cannon: the gathering starts (decision 121)", [Layer("air.gale_gather"), Layer("air.v_inhale", 0.8, 0.6, 0.03),
        Layer("avatar.v_conduit", 0.6, 0.8, 0.03, 20)]),
    Cue("air.gale_cannon_ready", "Gale Cannon: the two seconds before it fires (decision 121)", [Layer("air.gale_ready"), Layer("air.v_charge", 0.8, 0.8, 0.05)]),
    Cue("air.gale_cannon_fire", "Gale Cannon fires",
        [Layer("avatar.v_sonic", 1.0, 0.8), Layer("air.v_wind_charge", 1.0, 0.6), Layer("air.v_breeze_burst", 1.0, 0.7), Layer("fire.v_explode", 0.7, 1.2)]),
    Cue("water.oceans_wrath_call", "Ocean's Wrath: the sea is called (no storm, decision 121)",
        [Layer("water.tsunami_call"), Layer("water.v_whirl", 1.0, 0.6, 0.05, 20), Layer("water.v_heavy_splash", 0.6, 0.5, 0.05, 30)]),
    Cue("water.tsunami_catch", "Ocean's Wrath: someone is pulled into the tsunami (decision 121)",
        [Layer("water.tsunami_catch"), Layer("blood.v_underwater", 0.8, 0.7, 0.05)]),
    Cue("water.tsunami_slam", "Ocean's Wrath: the tsunami slams into a cliff (decision 121)",
        [Layer("water.tsunami_slam"), Layer("water.v_heavy_splash", 1.0, 0.45, 0.05), Layer("impact.water", 0.8, 0.7, 0.05)]),
    Cue("water.tree_torn", "Ocean's Wrath: a whole tree is torn out by the wave (decision 122)",
        [Layer("water.tree_torn"), Layer("earth.v_basalt", 0.7, 0.55, 0.1, 6), Layer("water.v_heavy_splash", 0.7, 0.6, 0.05, 8)]),
    Cue("water.debris_hit", "Ocean's Wrath: something carried in the tsunami hits someone (decision 121)",
        [Layer("water.debris_hit"), Layer("earth.v_stone", 0.3, 0.6, 0.1)]),
    Cue("water.oceans_wrath_rise", "Ocean's Wrath: the tsunami rises and rolls",
        [Layer("avatar.v_splash", 1.0, 0.5), Layer("water.v_heavy_splash", 1.0, 0.4), Layer("avatar.v_roar", 0.9, 0.5),
         Layer("water.v_heavy_splash", 1.0, 0.45, 0.05, 40), Layer("avatar.v_splash", 0.9, 0.5, 0.05, 90)]),
    Cue("blood.frenzy", "Blood Frenzy seizes every creature around the victim",
        [Layer("blood.seize", 1.0, 0.7), Layer("blood.v_heartbeat", 1.0, 0.6), Layer("avatar.v_roar", 0.5, 1.2)]),
    Cue("blood.moon_call", "Moon Call: the full moon rises", [Layer("avatar.v_beacon", 1.0, 0.6), Layer("avatar.v_conduit", 0.8, 0.7),
        Layer("blood.v_heartbeat", 0.6, 0.8, 0.05, 10)]),
    Cue("blood.moon_dismiss", "Moon Call: the moon sent away", [Layer("avatar.v_beacon_off", 1.0, 0.7)]),
    Cue("fire.phoenix_cry", "Phoenix Dive: the firebird bursts out with a cry",
        [Layer("fire.v_blaze", 1.0, 0.6), Layer("fire.v_fireball", 1.0, 0.7), Layer("avatar.v_ghast_fire", 0.7, 1.4)]),
    Cue("fire.phoenix_impact", "Phoenix Dive explodes",
        [Layer("fire.v_explode", 1.0, 0.6), Layer("avatar.v_sonic", 0.8, 1.1), Layer("fire.v_fire", 1.0, 0.7), Layer("fire.v_explode", 0.8, 0.5, 0.05, 6)]),
    Cue("fire.comet_fall_call", "Comet Fall: the avatar drags the comet down from the sky",
        [Layer("fire.v_fire", 1.0, 0.5), Layer("fire.v_crackle", 0.8, 0.6), Layer("avatar.v_roar", 0.5, 0.5, 0.05, 40), Layer("lightning.v_thunder", 0.6, 0.5, 0.05, 60)]),
    Cue("fire.comet_fall_roar", "Comet Fall: the meteor tears through the sky",
        [Layer("avatar.v_roar", 1.0, 0.45), Layer("fire.v_fire", 1.0, 0.4), Layer("air.v_elytra", 1.0, 0.5), Layer("avatar.v_roar", 1.0, 0.4, 0.05, 50)]),
    Cue("fire.comet_fall_impact", "Comet Fall strikes the ground",
        [Layer("fire.v_explode", 1.0, 0.4), Layer("avatar.v_sonic", 1.0, 0.6), Layer("earth.v_smash_heavy", 1.0, 0.5), Layer("lightning.v_thunder", 1.0, 0.5),
         Layer("fire.v_explode", 1.0, 0.35, 0.05, 8), Layer("earth.v_deepslate", 1.0, 0.5, 0.05, 14)]),
    Cue("lightning.sky_splitter", "Sky Splitter: a colossal bolt splits the sky",
        [Layer("avatar.v_trident_thunder", 1.0, 0.8), Layer("lightning.v_thunder", 1.0, 0.7), Layer("avatar.v_sonic", 0.9, 1.0), Layer("fire.v_explode", 0.8, 0.8)]),
    Cue("earth.titan_wall_rise", "Titan Wall tears out of the ground",
        [Layer("earth.v_deepslate", 1.0, 0.4), Layer("earth.v_basalt", 1.0, 0.45), Layer("avatar.v_roar", 0.7, 0.4), Layer("earth.v_deepslate", 1.0, 0.45, 0.05, 30),
         Layer("earth.v_deepslate", 1.0, 0.5, 0.05, 60)]),
    Cue("earth.titan_wall_impact", "Titan Wall slams down",
        [Layer("earth.v_smash_heavy", 1.0, 0.4), Layer("avatar.v_sonic", 1.0, 0.6), Layer("fire.v_explode", 1.0, 0.45), Layer("earth.v_deepslate", 1.0, 0.4, 0.05, 6)]),
    Cue("earth.earthen_moon_start", "Earthen Moon: the ground begins to rise", [Layer("earth.v_deepslate", 1.0, 0.45), Layer("earth.v_tuff", 0.9, 0.5)]),
    Cue("earth.earthen_moon_grind", "Earthen Moon: rock grinding onto the growing ball", [Layer("earth.v_basalt", 0.7, 0.5), Layer("earth.v_sand", 0.6, 0.6)]),
    Cue("earth.earthen_moon_throw", "Earthen Moon is hurled", [Layer("avatar.v_roar", 1.0, 0.45), Layer("earth.v_smash_air", 1.0, 0.5)]),
    Cue("earth.earthen_moon_impact", "Earthen Moon smashes down",
        [Layer("earth.v_smash_heavy", 1.0, 0.35), Layer("avatar.v_sonic", 1.0, 0.55), Layer("fire.v_explode", 1.0, 0.4), Layer("earth.v_deepslate", 1.0, 0.4, 0.05, 6),
         Layer("lightning.v_thunder", 0.8, 0.5, 0.05, 10)]),
    Cue("blood.possess", "Puppet Master possession: the bloodbender slips into another body",
        [Layer("blood.seize"), Layer("blood.v_underwater", 0.8, 0.5, 0.05), Layer("blood.v_heartbeat", 1.0, 0.7, 0.05),
         Layer("blood.v_heartbeat", 0.8, 0.7, 0.05, 8)]),
    # ---------------------------------------------------------------- the Koizilla (decision 126): layers of sounds the mod already has, pitched for a giant
    Cue("koizilla.transform", "Koizilla: La circles the one who transforms, climbs and dives into their head",
        [Layer("water.v_whirl", 1.0, 0.8, 0.03), Layer("water.v_dolphin", 0.8, 0.7, 0.05, 6), Layer("avatar.v_conduit", 0.7, 0.9, 0.03, 20),
         Layer("water.v_swim", 0.9, 0.7, 0.05, 30), Layer("water.v_whirl", 1.0, 1.1, 0.03, 48), Layer("water.v_dolphin", 1.0, 1.3, 0.05, 60)]),
    Cue("koizilla.flash", "Koizilla: La strikes and the burst of light swells",
        [Layer("avatar.v_beacon", 1.0, 1.3, 0.03), Layer("avatar.v_sonic", 0.6, 1.4, 0.03), Layer("water.v_crystal", 1.0, 0.6, 0.05),
         Layer("avatar.v_conduit", 1.0, 0.6, 0.03, 6)]),
    Cue("koizilla.rise", "Koizilla: the giant rises out of the light, roaring",
        [Layer("avatar.v_roar", 1.0, 0.4, 0.03, 8), Layer("water.v_heavy_splash", 1.0, 0.4, 0.05), Layer("avatar.v_splash", 1.0, 0.45, 0.05, 6),
         Layer("water.v_whirl", 1.0, 0.5, 0.03, 4), Layer("avatar.v_roar", 0.9, 0.5, 0.03, 30)]),
    Cue("koizilla.revert", "Koizilla: the form ends and the body falls as water",
        [Layer("avatar.v_beacon_off", 1.0, 0.7, 0.03), Layer("water.v_heavy_splash", 1.0, 0.5, 0.05, 4), Layer("avatar.v_splash", 1.0, 0.6, 0.05, 10),
         Layer("water.v_empty", 0.8, 0.5, 0.05, 14)]),
    Cue("koizilla.swing", "Koizilla: an arm as long as a tower swings", [Layer("earth.v_smash_air", 1.0, 0.45, 0.06), Layer("water.v_swim", 0.8, 0.5, 0.06)]),
    Cue("koizilla.punch_hit", "Koizilla: a fist lands",
        [Layer("earth.v_smash_heavy", 1.0, 0.5, 0.05), Layer("water.v_heavy_splash", 1.0, 0.55, 0.05), Layer("avatar.v_sonic", 0.5, 0.8, 0.05)]),
    Cue("koizilla.smash_hit", "Koizilla: both fists come down on the ground",
        [Layer("earth.v_smash_heavy", 1.0, 0.38, 0.04), Layer("avatar.v_sonic", 0.9, 0.6, 0.04), Layer("fire.v_explode", 0.9, 0.45, 0.04),
         Layer("water.v_heavy_splash", 1.0, 0.4, 0.05, 2), Layer("earth.v_deepslate", 1.0, 0.4, 0.05, 6)]),
    Cue("koizilla.grab", "Koizilla: its hand closes on a creature", [Layer("water.v_bubbles", 1.0, 0.6, 0.05), Layer("water.v_splash", 1.0, 0.6, 0.05)]),
    Cue("koizilla.tear", "Koizilla: a piece of the ground is torn out",
        [Layer("earth.v_deepslate", 1.0, 0.4, 0.05), Layer("earth.v_basalt", 1.0, 0.45, 0.05), Layer("earth.v_sand", 0.8, 0.5, 0.05, 4)]),
    Cue("koizilla.throw", "Koizilla: it hurls what it holds", [Layer("earth.v_smash_air", 1.0, 0.4, 0.05), Layer("air.v_elytra", 0.8, 0.6, 0.05)]),
    Cue("koizilla.chunk_impact", "Koizilla: the thrown lump (or a thrown creature) comes down",
        [Layer("earth.v_smash_heavy", 1.0, 0.42, 0.05), Layer("fire.v_explode", 0.9, 0.5, 0.05), Layer("earth.v_deepslate", 1.0, 0.45, 0.05, 4)]),
    Cue("koizilla.hit_confirm", "Koizilla: the thrown lump hit someone (only its thrower hears it)", [Layer("impact.water", 0.8, 0.8, 0.05)]),
    Cue("koizilla.domain_cast", "Koizilla's Domain: the giant raises its hands",
        [Layer("avatar.v_roar", 0.9, 0.5, 0.03), Layer("avatar.v_conduit", 1.0, 0.5, 0.03), Layer("water.v_whirl", 1.0, 0.5, 0.03, 10)]),
    Cue("koizilla.domain_rise", "Koizilla's Domain: the walls of water rise",
        [Layer("water.v_heavy_splash", 1.0, 0.35, 0.05), Layer("avatar.v_splash", 1.0, 0.4, 0.05, 10), Layer("avatar.v_roar", 0.8, 0.4, 0.03, 16),
         Layer("water.v_heavy_splash", 1.0, 0.4, 0.05, 30), Layer("avatar.v_beacon", 0.8, 0.6, 0.03, 40)]),
    Cue("koizilla.domain_fall", "Koizilla's Domain: the walls fall",
        [Layer("water.v_heavy_splash", 1.0, 0.45, 0.05), Layer("avatar.v_splash", 1.0, 0.5, 0.05, 8), Layer("avatar.v_beacon_off", 0.8, 0.6, 0.03)]),
    Cue("koizilla.domain_burn", "Koizilla's Domain: the wall's water hurts someone in it",
        [Layer("water.v_bubbles", 0.9, 0.8, 0.08), Layer("fire.v_fizz", 0.5, 0.8, 0.08)]),
    Cue("koizilla.spikes_cast", "Koizilla: its hand sweeps out before the ice", [Layer("earth.v_smash_air", 0.9, 0.5, 0.05), Layer("water.v_frost_step", 1.0, 0.5, 0.05)]),
    Cue("koizilla.spikes", "Koizilla: massive spikes of ice burst out of the ground",
        [Layer("water.v_glass", 1.0, 0.45, 0.05), Layer("earth.v_smash_heavy", 0.9, 0.6, 0.05), Layer("water.v_crystal", 1.0, 0.5, 0.05, 2),
         Layer("water.v_glass", 1.0, 0.5, 0.05, 5), Layer("water.v_glass", 1.0, 0.55, 0.05, 9)]),
    Cue("koizilla.spike_grow", "Koizilla: one crystal cluster of ice bursts out of the ground (decision 127)",
        [Layer("water.v_glass", 0.9, 0.55, 0.08), Layer("earth.v_basalt", 0.8, 0.6, 0.08), Layer("water.v_crystal", 0.7, 0.7, 0.08, 2)]),
    Cue("koizilla.spike_hit", "Koizilla: someone is struck by a spike of ice", [Layer("water.v_glass", 1.0, 0.7, 0.08), Layer("npc.v_hit", 0.8, 0.8, 0.05)]),
    # decision 128: the spirit wilds under the bedrock
    Cue("spirit.wilds_arrive", "Falling into the spirit wilds: the dark gives way to the spirits' light",
        [Layer("spirit.chime", 1.0, 0.7, 0.05), Layer("avatar.v_conduit", 0.6, 0.6, 0.03, 4), Layer("spirit.chime", 0.8, 1.0, 0.05, 12)]),
    # decision 128: the wild spirits of the spirit wilds
    Cue("spirit.lantern_wisp_idle", "A lantern wisp chimes as it drifts", [Layer("spirit.chime", 0.5, 1.4, 0.1)]),
    Cue("spirit.lantern_wisp_hurt", "A lantern wisp is hurt", [Layer("water.v_glass", 0.6, 1.6, 0.1)]),
    Cue("spirit.lantern_wisp_attack", "A lantern wisp gathers its light and flares", [Layer("avatar.v_beacon", 0.7, 1.6, 0.05), Layer("spirit.chime", 0.8, 1.8, 0.05, 4)]),
    Cue("spirit.hollow_stag_idle", "A hollow stag's bones creak as it walks", [Layer("earth.v_basalt", 0.4, 0.6, 0.1)]),
    Cue("spirit.hollow_stag_hurt", "A hollow stag is hurt", [Layer("npc.v_hit", 0.8, 0.6, 0.1), Layer("earth.v_basalt", 0.5, 0.8, 0.1)]),
    Cue("spirit.hollow_stag_attack", "A hollow stag lowers its antlers and charges", [Layer("earth.v_heavy_step", 1.0, 0.7, 0.05), Layer("air.v_whirl", 0.6, 0.7, 0.05, 3)]),
    Cue("spirit.ink_serpent_idle", "An ink serpent hisses as it swims through the air", [Layer("water.v_bubbles", 0.5, 0.6, 0.1), Layer("air.v_slide", 0.4, 0.7, 0.1)]),
    Cue("spirit.ink_serpent_hurt", "An ink serpent is hurt", [Layer("water.v_splash", 0.7, 0.8, 0.1)]),
    Cue("spirit.ink_serpent_attack", "An ink serpent coils and strikes", [Layer("water.v_swim", 0.9, 0.7, 0.05), Layer("water.v_splash", 0.7, 0.9, 0.05, 4)]),
    Cue("spirit.mask_watcher_idle", "A mask watcher breathes behind its mask", [Layer("blood.v_underwater", 0.4, 0.6, 0.1)]),
    Cue("spirit.mask_watcher_hurt", "A mask watcher is hurt", [Layer("npc.v_hit", 0.7, 0.5, 0.1)]),
    Cue("spirit.mask_watcher_attack", "A mask watcher reaches out and drains", [Layer("blood.v_heartbeat", 0.8, 0.8, 0.05), Layer("avatar.v_conduit", 0.5, 0.5, 0.05, 4)]),
    Cue("spirit.mask_watcher_blink", "A mask watcher vanishes and appears behind its prey", [Layer("air.v_deflect", 0.7, 0.5, 0.05), Layer("avatar.v_beacon_off", 0.5, 0.8, 0.05)]),
    Cue("spirit.stone_crab_idle", "A stone crab's shell grinds", [Layer("earth.v_stone_step", 0.5, 0.7, 0.1)]),
    Cue("spirit.stone_crab_hurt", "A stone crab is hurt", [Layer("earth.v_stone", 0.8, 0.8, 0.1)]),
    Cue("spirit.stone_crab_attack", "A stone crab raises its claws", [Layer("earth.v_basalt", 0.8, 0.7, 0.05)]),
    Cue("spirit.stone_crab_slam", "A stone crab slams its claws down: a shock of crystals", [Layer("earth.v_smash_heavy", 1.0, 0.9, 0.05), Layer("water.v_crystal", 0.8, 1.0, 0.05, 2)]),
    Cue("spirit.fade", "A spirit fades away", [Layer("avatar.v_beacon_off", 0.7, 1.2, 0.05), Layer("spirit.chime", 0.6, 0.8, 0.05, 4)]),
    # decision 128: the Fog of Lost Souls
    Cue("fog.lost_soul_moan", "A lost soul moans in the fog", [Layer("npc.v_hit", 0.25, 0.45, 0.1), Layer("spirit.chime", 0.3, 0.45, 0.1, 6)]),
    Cue("fog.possessed", "The fog has someone's mind entirely (it hurts)", [Layer("blood.v_heartbeat", 1.0, 0.7, 0.05), Layer("blood.v_heartbeat", 0.9, 0.7, 0.05, 8)]),
    Cue("fog.calm", "Eating or drinking calms a mind the fog is taking", [Layer("spirit.chime", 0.6, 1.2, 0.05), Layer("avatar.v_conduit", 0.4, 1.3, 0.05, 2)]),
    # decision 128: Fire Jet (it replaced Crescent Kick)
    Cue("fire.jet_start", "Fire Jet: fire bursts out of the feet and the bender takes off",
        [Layer("fire.v_ignite", 1.0, 0.8, 0.05), Layer("fire.v_fireball", 0.9, 0.7, 0.05), Layer("fire.v_blaze", 0.8, 0.8, 0.05, 2),
         Layer("air.v_breeze_burst", 0.6, 0.7, 0.05, 2)]),
    Cue("fire.jet_loop", "Fire Jet: the roar of the jets while flying (every few ticks)",
        [Layer("fire.v_fire", 0.9, 0.7, 0.08), Layer("fire.v_crackle", 0.6, 0.9, 0.1), Layer("air.v_elytra", 0.35, 1.2, 0.08)]),
    Cue("fire.jet_crash", "Fire Jet: a crash at speed, a fiery blast and a crater",
        [Layer("fire.v_explode", 1.0, 0.75, 0.05), Layer("earth.v_smash_heavy", 0.9, 0.8, 0.05), Layer("fire.v_fireball", 0.8, 0.6, 0.05, 2)]),
    Cue("fire.jet_end", "Fire Jet: the jets go out", [Layer("fire.v_fizz", 0.8, 1.0, 0.05), Layer("fire.v_crackle", 0.5, 1.1, 0.05)]),
    # decision 128: the spirit bar, the water form, the whirlpool, Spirit Regeneration
    Cue("koizilla.spirit_low", "Koizilla: its spirit is running low (a warning, once)",
        [Layer("avatar.v_beacon_off", 0.8, 1.2, 0.03), Layer("water.v_bubbles", 0.7, 0.6, 0.05, 4)]),
    Cue("koizilla.spent", "Koizilla: its spirit is spent and the form breaks",
        [Layer("avatar.v_beacon_off", 1.0, 0.6, 0.03), Layer("water.v_heavy_splash", 0.9, 0.6, 0.05, 6)]),
    Cue("koizilla.to_water", "Koizilla: the giant pours itself into a mass of water",
        [Layer("water.v_heavy_splash", 1.0, 0.35, 0.05), Layer("avatar.v_splash", 1.0, 0.45, 0.05, 6), Layer("water.v_whirl", 0.9, 0.6, 0.04, 12),
         Layer("water.v_heavy_splash", 0.9, 0.5, 0.05, 18), Layer("water.v_bubbles", 0.8, 0.5, 0.05, 24)]),
    Cue("koizilla.regrow", "Koizilla: the water swells and the giant rises out of it",
        [Layer("water.v_whirl", 1.0, 0.45, 0.03), Layer("water.v_fill", 1.0, 0.5, 0.05, 10), Layer("avatar.v_conduit", 0.8, 0.6, 0.03, 20),
         Layer("water.v_heavy_splash", 1.0, 0.4, 0.05, 40)]),
    Cue("koizilla.water_grow", "Koizilla's water form grows (the mouse wheel)", [Layer("water.v_fill", 0.8, 0.8, 0.08), Layer("water.v_swim", 0.6, 0.7, 0.08)]),
    Cue("koizilla.water_shrink", "Koizilla's water form shrinks (the mouse wheel)", [Layer("water.v_empty", 0.8, 0.9, 0.08), Layer("water.v_bubbles", 0.5, 1.1, 0.08)]),
    Cue("koizilla.whirlpool_stir", "Koizilla: its hand stirs the sea round and round",
        [Layer("water.v_swim", 1.0, 0.5, 0.05), Layer("water.v_whirl", 1.0, 0.5, 0.03, 4), Layer("water.v_swim", 0.9, 0.55, 0.05, 9),
         Layer("water.v_whirl", 1.0, 0.6, 0.03, 13)]),
    Cue("koizilla.whirlpool_open", "Koizilla: the whirlpool opens",
        [Layer("water.v_whirl", 1.0, 0.35, 0.03), Layer("water.v_heavy_splash", 1.0, 0.4, 0.05), Layer("avatar.v_roar", 0.6, 0.5, 0.03, 4),
         Layer("water.v_whirl", 1.0, 0.45, 0.03, 12)]),
    Cue("koizilla.whirlpool_loop", "Koizilla's whirlpool roars as it turns (every two seconds)",
        [Layer("water.v_whirl", 0.9, 0.4, 0.04), Layer("water.v_bubbles", 0.7, 0.4, 0.05, 10), Layer("water.v_whirl", 0.8, 0.45, 0.04, 22)]),
    Cue("koizilla.regen_draw", "Spirit Regeneration: the water round the Koizilla is drawn in",
        [Layer("water.v_fill", 1.0, 0.45, 0.05), Layer("water.v_whirl", 0.8, 0.7, 0.03, 6), Layer("avatar.v_conduit", 0.7, 0.8, 0.03, 12),
         Layer("water.v_fill", 0.9, 0.55, 0.05, 18)]),
    Cue("koizilla.regen_flare", "Spirit Regeneration: the water arrives and La's light flares",
        [Layer("avatar.v_beacon", 1.0, 1.1, 0.03), Layer("water.v_crystal", 1.0, 0.7, 0.05), Layer("avatar.v_splash", 0.8, 0.7, 0.05, 2)]),
    # decision 128: Koh
    Cue("koh.voice", "Koh speaks: his whisper over a deep growl", [Layer("koh.v_voice", 1.0, 1.0, 0.08), Layer("koh.v_listen", 0.45, 0.6, 0.05)]),
    Cue("koh.scream", "Koh's jumpscare: a tearing shriek, a shrieker and a roar", [Layer("koh.v_scream", 1.0, 1.0, 0.04),
        Layer("koh.v_shriek", 0.8, 0.8, 0.05), Layer("koh.v_roar", 0.6, 1.3, 0.05)]),
    Cue("koh.sting", "Koh suddenly face to face: the horror sting and a shriek", [Layer("koh.v_sting", 1.0, 1.0, 0.03),
        Layer("koh.v_shriek", 0.5, 1.2, 0.05)]),
    Cue("koh.skitter", "Koh's hundred feet on the stone", [Layer("koh.v_skitter", 0.9, 1.0, 0.1), Layer("koh.v_creak", 0.6, 1.4, 0.1)]),
    Cue("koh.rush", "Koh rushes at you", [Layer("koh.v_rush", 1.0, 1.0, 0.05), Layer("koh.v_creak", 0.7, 1.6, 0.1),
        Layer("koh.v_creak", 0.6, 1.3, 0.1, 6)]),
    Cue("koh.roar", "Koh roars as a fight begins", [Layer("koh.v_roar_synth", 1.0, 1.0, 0.04), Layer("koh.v_roar", 0.9, 0.8, 0.05)]),
    Cue("koh.notice", "Koh notices you", [Layer("koh.v_notice", 1.0, 1.0, 0.05), Layer("koh.v_moan", 0.35, 0.5, 0.05, 6)]),
    Cue("koh.defeat", "Koh is beaten and sinks into the dark", [Layer("koh.v_defeat", 1.0, 1.0, 0.03), Layer("koh.v_moan", 0.7, 0.4, 0.05)]),
    Cue("koh.strike", "Koh rears up to strike", [Layer("koh.v_strike", 1.0, 1.0, 0.06), Layer("koh.v_creak", 0.5, 0.9, 0.1)]),
    Cue("koh.lunge", "Koh coils and lunges", [Layer("koh.v_strike", 1.0, 1.25, 0.06), Layer("koh.v_skitter", 0.6, 1.3, 0.1)]),
    Cue("koh.air_gather", "The bender face draws the wind in", [Layer("koh.v_gather", 1.0, 1.3, 0.05), Layer("air.gust", 0.5, 0.7, 0.05, 8)]),
    Cue("koh.earth_gather", "The bender face stirs the ground", [Layer("koh.v_gather", 1.0, 0.7, 0.05), Layer("koh.v_creak", 0.5, 0.6, 0.05)]),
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
