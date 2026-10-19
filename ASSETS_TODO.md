# Assets to replace

Every texture and synthesized sound in the mod is a **placeholder** made by a script. Replace a file by
dropping your own file at the same path (same size for textures, mono .ogg for sounds). Models and textures
are separate files, so a texture can be swapped without touching any model.

Regenerate placeholders: `python3 tools/gen_textures.py`, `python3 tools/gen_sounds.py`, then
`python3 tools/gen_assets_todo.py` to rebuild this list. (Sounds made from vanilla sound files are listed in
`SOUNDS.md`, not here.)

## Generated placeholders

### Achievement icons

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/textures/gui/advancements/backgrounds/bending.png` | 16x16 tiled background of the Bending advancement tab |
| `src/main/resources/assets/avatarbending/textures/item/achievement/a_fair_trade.png` | 16x16 icon of the 'a_fair_trade' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/ancient_knowledge.png` | 16x16 icon of the 'ancient_knowledge' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/apprentice.png` | 16x16 icon of the 'apprentice' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/armor_is_optional.png` | 16x16 icon of the 'armor_is_optional' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/beyond_the_veil.png` | 16x16 icon of the 'beyond_the_veil' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/chill_out.png` | 16x16 icon of the 'chill_out' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/choose_your_path.png` | 16x16 icon of the 'choose_your_path' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/duel.png` | 16x16 icon of the 'duel' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/elemental_master.png` | 16x16 icon of the 'elemental_master' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/fighting_stance.png` | 16x16 icon of the 'fighting_stance' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/first_bend.png` | 16x16 icon of the 'first_bend' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/four_in_one.png` | 16x16 icon of the 'four_in_one' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/glowing_eyes.png` | 16x16 icon of the 'glowing_eyes' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/grand_tour.png` | 16x16 icon of the 'grand_tour' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/high_noon.png` | 16x16 icon of the 'high_noon' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/lightning_obeys.png` | 16x16 icon of the 'lightning_obeys' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/moonlit.png` | 16x16 icon of the 'moonlit' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/outnumbered.png` | 16x16 icon of the 'outnumbered' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/running_on_empty.png` | 16x16 icon of the 'running_on_empty' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/skyscraper.png` | 16x16 icon of the 'skyscraper' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/sparks_fly.png` | 16x16 icon of the 'sparks_fly' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/strings_attached.png` | 16x16 icon of the 'strings_attached' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/true_blue.png` | 16x16 icon of the 'true_blue' achievement (tab and toast) |
| `src/main/resources/assets/avatarbending/textures/item/achievement/wind_at_your_back.png` | 16x16 icon of the 'wind_at_your_back' achievement (tab and toast) |

### Element symbols

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/textures/gui/sprites/element/air.png` | 32x32 air element symbol (element selection, skill tree header, HUD badge) |
| `src/main/resources/assets/avatarbending/textures/gui/sprites/element/avatar.png` | 32x32 avatar element symbol (element selection, skill tree header, HUD badge) |
| `src/main/resources/assets/avatarbending/textures/gui/sprites/element/earth.png` | 32x32 earth element symbol (element selection, skill tree header, HUD badge) |
| `src/main/resources/assets/avatarbending/textures/gui/sprites/element/fire.png` | 32x32 fire element symbol (element selection, skill tree header, HUD badge) |
| `src/main/resources/assets/avatarbending/textures/gui/sprites/element/water.png` | 32x32 water element symbol (element selection, skill tree header, HUD badge) |

### Failure

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/sounds/fail/burn_out.ogg` | Tried to bend while burned out: weak sizzle |
| `src/main/resources/assets/avatarbending/sounds/fail/cooldown.ogg` | Ability still on cooldown: tick-tock |
| `src/main/resources/assets/avatarbending/sounds/fail/generic.ogg` | Ability refused (generic): short dull buzz |
| `src/main/resources/assets/avatarbending/sounds/fail/locked.ogg` | Ability not unlocked yet: dull lock clunk |
| `src/main/resources/assets/avatarbending/sounds/fail/no_water.ogg` | No water source in reach: dry hiss |
| `src/main/resources/assets/avatarbending/sounds/fail/stamina.ogg` | Not enough stamina: two weak thuds |

### Mod icon

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/icon.png` | 128x128 mod icon (mod menu / launcher) |

### Spirit World dialogue

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/sounds/dialogue/blip.ogg` | One letter appearing in the spirit dialogue box (pitched per speaker in code) |

### Status

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/sounds/status/burnout_end.ogg` | Burn-out ends: rising airy sparkle |
| `src/main/resources/assets/avatarbending/sounds/status/burnout_start.ogg` | Burn-out begins: deep drone and swelling hiss |
| `src/main/resources/assets/avatarbending/sounds/status/cooldown_ready.ogg` | An ability came off cooldown: light ding |
| `src/main/resources/assets/avatarbending/sounds/status/stamina_empty.ogg` | Stamina ran out: falling tone and a tired breath |
| `src/main/resources/assets/avatarbending/sounds/status/stamina_low.ogg` | Stamina dropped below the low threshold: soft double heartbeat |

### Status effects

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/textures/mob_effect/burn_out.png` | 18x18 icon of the Burn-out effect |
| `src/main/resources/assets/avatarbending/textures/mob_effect/wet.png` | 18x18 icon of the Wet effect |

### UI

| File | What it is |
|---|---|
| `src/main/resources/assets/avatarbending/sounds/ui/achievement.ogg` | Bending achievement toast: short three-note fanfare |
| `src/main/resources/assets/avatarbending/sounds/ui/click.ogg` | Pixel button click |
| `src/main/resources/assets/avatarbending/sounds/ui/element_chosen.ogg` | Element chosen: rising bell arpeggio |
| `src/main/resources/assets/avatarbending/sounds/ui/hover.ogg` | Soft tick when the mouse moves over a button or tab |
| `src/main/resources/assets/avatarbending/sounds/ui/keybind_set.ogg` | A key binding was changed |
| `src/main/resources/assets/avatarbending/sounds/ui/screen_close.ogg` | Closing the skill tree or element screen |
| `src/main/resources/assets/avatarbending/sounds/ui/screen_open.ogg` | Opening the skill tree or element screen: paper swish and a soft chime |
| `src/main/resources/assets/avatarbending/sounds/ui/slot.ogg` | Switching the selected ability slot |
| `src/main/resources/assets/avatarbending/sounds/ui/stance_off.ogg` | Leaving fighting mode: falling whoosh |
| `src/main/resources/assets/avatarbending/sounds/ui/stance_on.ogg` | Entering fighting mode: rising whoosh with a soft chime |
| `src/main/resources/assets/avatarbending/sounds/ui/sub_switch.ogg` | Switching to or from the sub-element hotbar |
| `src/main/resources/assets/avatarbending/sounds/ui/tab.ogg` | Switching a tab in the skill tree screen |
| `src/main/resources/assets/avatarbending/sounds/ui/unlock.ogg` | Ability unlocked or avatar slot available: sparkle chime |

## Still to come (generated in later phases)

### Ability symbols (16x16, one palette per element)

- Air: Light Step, Gust, Vortex Beam, Air Scooter, Gale Slash, Stomp Burst, Twister, Wind Sphere, Sky Tempest, Tailwind
- Water: Water Bond, Water Spout, Tide Shield, Water Whip, Deep Freeze, Crashing Wave, Icefall, Frost Barrage, Puppet Master, Disarm
- Fire: Ember Skin, Fireball, Flame Stream, Crescent Kick, Flame Guard, Rising Slash, Fire Slam, Fire Daggers, Inferno Blast, Lightning Strike, Redirect
- Earth: Grounded, Stone Wall, Boulder Throw, Rising Pillar, Stone Armor, Stone Fists, Dust Veil, Sky Crash, Earth Wave
- Avatar: Avatar State

### UI

- Fighting HUD frame, ability slot, selected-slot highlight, sub-hotbar frame, vertical hotbar frame
- Stamina bar frame + fill (per element tint), cooldown overlay, locked-slot overlay
- Element selection cards, skill tree background, node frames (locked/unlocked/available), branch lines, info panel, tabs, pixel buttons
- Spirit World mini-game bar, marker, target zone; dialogue box, speaker portraits for Tui and La

### Achievements

- 24 achievement icons (one per achievement) and the Bending tab background

### Items

- Waterskin (empty / full), Wind Staff GUI icon, Wind Staff 3D hand model texture (closed and open wings)
- Bloodbending scroll, Firebending scroll, Lightning bending scroll
- Spawn eggs for the five hostile benders (tinted vanilla template, no texture needed)

### Entities and effects

- Tui and La fish (spirit oasis), spirit Tui and La (glowing see-through variant)
- Hostile bender skins: a few per element + Fire Nation soldier
- Effect textures: air swirl, water surface, ice, fire (orange + blue), lightning, stone, dust
- Particles: air puff, water drop, ice shard, ember (orange + blue), spark, dust, stone chip
- Stone armor and stone fist overlays, ice shell, avatar-state eye glow

### Blocks

- Spirit oasis stone, spirit oasis water, spirit grass (Spirit World island)

### Synthesized sounds

- UI: tab, open/close screen, fighting mode on/off, slot switch, sub-hotbar switch, unlock, keybind set, achievement toast
- Status: stamina low/empty, cooldown ready, burn-out start/end, avatar state start/end, failure sounds
- Spirit World: enter, leave, ambience loop, mini-game tick/success/fail, dialogue open/close, option hover/choose, trade confirm
- Ability layers vanilla cannot cover (per element, added with each element phase)
