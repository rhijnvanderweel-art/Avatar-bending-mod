# Avatar Bending — Implementation Plan

Mod id: `avatarbending` · Root package: `com.avatarbending` · Target: **Minecraft 26.3, Fabric**

This document is the source of truth for architecture and decisions. Read it together with `IMAGES.md` (reference images), `PROGRESS.md` (state of each phase), `TESTING.md` (what to check in-game), `SOUNDS.md` and `ASSETS_TODO.md`.

---

## 1. Toolchain (verified 2026-10-19)

Verified from Fabric's own sources (the `26.3` branches of `FabricMC/fabric-api` and `FabricMC/fabric-example-mod` on GitHub), not from memory:

| Piece | Version | Source |
|---|---|---|
| Minecraft | `26.3` (released September 2026, "Wilderness Bound") | fabric-example-mod `26.3` branch |
| Fabric Loader | `0.19.5` | fabric-example-mod `gradle.properties` |
| Fabric Loom | `1.18-SNAPSHOT`, plugin id `net.fabricmc.fabric-loom` | fabric-example-mod `build.gradle` |
| Fabric API | `0.164.0+26.3` (released 2026-10-19; `0.163.0+26.3` is what the template pins) | fabric-api GitHub releases + `26.3` branch `gradle.properties` |
| Java | **25** (`options.release = 25`) | both repos |
| Gradle | `9.7.1` wrapper (Fabric API itself builds with 9.6.0) | fabric-example-mod wrapper |
| Mappings | **none**. Minecraft 26.x ships unobfuscated, so code uses Mojang's own names directly. There is no Yarn/`mappings` line any more. | fabric-example-mod `build.gradle` has no mappings dependency |

API changes in 26.x that matter for this mod (seen in the Fabric API 26.3 sources and test mods):

- `ResourceLocation` is now `net.minecraft.resources.Identifier`.
- GUI drawing goes through `GuiGraphicsExtractor` and `extractRenderState(...)` / `extractContents(...)` (no `GuiGraphics.render` any more). HUD elements are registered with `HudElementRegistry` relative to `VanillaHudElements`.
- Input uses SDL3 scancodes (`SDLScancode.SDL_SCANCODE_R`), not GLFW key codes. Key mappings take a `KeyMapping.Category` registered by `Identifier`.
- Players render through `AvatarRenderer` / `AvatarRenderState` (`Avatar` is the shared base of `Player` and `Mannequin`). Entity renderers use render states and `submit(state, poseStack, SubmitNodeCollector, CameraRenderState)`.
- Fabric's `FabricRenderState` + `RenderStateDataKey` let us attach our own data to any vanilla render state.
- Game rules are registry entries built with `GameRuleBuilder` and lowercase `Identifier`s.
- Data attachments (`AttachmentRegistry`) support persistence, `copyOnDeath`, and built-in client sync with `AttachmentSyncPredicate` (`all`, `targetOnly`, `allButTarget`).

### Libraries considered

| Library | 26.3? | Decision |
|---|---|---|
| GeckoLib | No 26.3 build found (newest builds found target 26.2). Its maven (Cloudsmith) is also unreachable from the build container. | **Not used.** NPCs and effect entities use vanilla entity models with our own keyframe/procedural animation. |
| Player Animation Library (PAL) | Its `main` branch declares 26.3 (`1.2.8`), release not verifiable. Player-only (cannot animate our NPC benders), extra download for every player, hosted on `repo.redlance.org`. | **Not used.** We write a small pose layer (see §7) that works on any `HumanoidModel`, so players and NPC benders share the exact same animations. |
| Dynamic lights mods | Not needed | Temporary `minecraft:light` blocks with guaranteed cleanup (§13). |

No third-party runtime dependency other than Fabric API. Players only install Fabric Loader, Fabric API and this mod.

### Build environment blocker (container only)

The cloud container this was developed in can reach Gradle, Maven Central and GitHub, but its network policy **denies** `maven.fabricmc.net`, `piston-meta.mojang.com`, `piston-data.mojang.com`, `libraries.minecraft.net` and `resources.download.minecraft.net`. Loom needs those to download Minecraft 26.3, Fabric Loader and Fabric API, so `./gradlew build` cannot run there until those hosts are allowed. On a normal PC with internet the build works as usual.

**Workaround in use:** every push runs `./gradlew build` on GitHub Actions (`.github/workflows/build.yml`, full internet access there), and a helper workflow on the scratch branch `ci-inspect` prints real 26.3 class signatures (`tools/ci/inspect.sh`) so code is written against the actual API, not from memory. A phase only counts as done when its commit builds green on Actions.

---

## 2. Architecture

```
            CLIENT (input, HUD, screens, rendering, client-side FX)                SERVER (all game logic)
 ┌───────────────────────────────────────────────────┐          ┌──────────────────────────────────────────────────┐
 │ InputHandler ── AbilityInputC2S ─────────────────────────────▶│ AbilityRunner (validates, starts, ticks, ends)   │
 │ Screens (element, skill tree, minigame, dialogue)  │          │  ├─ BenderData (attachment, saved per player)     │
 │ FightingHud (ability bar, stamina, vertical hotbar)│◀─ sync ──│  ├─ Cooldowns, Stamina, Exp, BurnOut            │
 │ PoseLayer (animations on every HumanoidModel)      │◀─ AnimPlayS2C (anim id, start tick, seed, target)  │
 │ Effect entity renderers (interpolated)             │◀─ vanilla entity tracking ──── Effect entities       │
 │ FxPlayer (particles from release frames)           │◀─ FxS2C (fx id, pos, dir, seed, color)               │
 │ Sounds: vanilla sound packets (positional)         │◀─ level.playSound for every layer of a cue           │
 └───────────────────────────────────────────────────┘          └──────────────────────────────────────────────────┘
```

Rules:

1. **Server-authoritative.** All checks (unlocked, cooldown, stamina, burn-out, water source, fighting mode) and all effects (damage, knockback, block changes, status effects) happen on the server. The client only sends intent ("slot 3, right click pressed") and renders.
2. **Same code for players and NPCs.** Abilities talk to a `Bender` interface, not to `ServerPlayer`. `PlayerBender` wraps a player (input from packets); `NpcBender` wraps a `BenderNpcEntity` (input from AI goals). Both have stamina, cooldowns and active-ability state from the same classes.
3. **Everything tunable is in one file**: `config/avatarbending.json` (§12). Code reads numbers through typed config keys. The defaults ship inside the jar (`avatarbending_defaults.json`) and are written to the config folder on first start.
4. **Singleplayer just works.** Singleplayer is an integrated server, so the same path is used. LAN/Essential/dedicated servers need the mod on both sides.

---

## 3. Package layout

```
com.avatarbending
├─ AvatarBending                     main initializer (common)
├─ registry/                         ModItems, ModEntities, ModEffects, ModSounds, ModDamageTypes, ModGameRules,
│                                    ModCriteria, ModAttachments, ModParticles, ModBlocks, ModDimensions
├─ config/                           BendingConfig (load/save/sync), ConfigKeys, ClientSection
├─ bender/                           Element, Bender (interface), PlayerBender, NpcBender, BenderData (+codecs),
│                                    PublicBenderState (synced to all), Stamina, Cooldowns, BendingExp, Advantages
├─ ability/                          Ability (interface), AbilityDef, AbilityRegistry, AbilityRunner, ActiveAbility,
│                                    AbilityContext, InputAction, ActivationType, Conditions (moon/noon), Modifiers
│  ├─ air/ water/ fire/ earth/ lightning/ blood/   one class per ability
├─ avatar/                           AvatarSlots (slot→choice mapping), AvatarState, AdvantageRules
├─ water/                            WaterSourceFinder (range + line of sight / air connection), WaterskinSource
├─ combat/                           BendingDamage (armor-ignoring damage), Knockback, Shields (block/absorb rules),
│                                    WetEffect, FreezeManager, BloodbendControl
├─ world/                            BlockDestructionQueue (spread over ticks), TempLightManager, TimeConditions,
│                                    StructureTriggers, MeditationTracker, SpiritWorldManager
├─ entity/                           effect entities (GustEntity, WaveEntity, BoulderEntity, IceSpikeEntity, FireSlashEntity...),
│                                    npc/ (BenderNpcEntity, goals), spirit/ (TuiLaFishEntity, SpiritFishEntity)
├─ item/                             WaterskinItem, WindStaffItem, ScrollItem(s)
├─ net/                              payload records + StreamCodecs, ServerNetworking
├─ anim/                             AnimationDef (shared data), AnimationLoader (datapack), AnimationSync, timing helpers
├─ sound/                            SoundCue (layered sounds), SoundCueLoader, BendingSounds (play helpers), LoopTracker
├─ advancement/                      BendingTrigger (custom criterion), AdvancementHooks
├─ command/                          /element, /max, /bending ... debug tree
└─ mixin/                            server-side mixins (damage, fall, glide, suffocation, input relay)

com.avatarbending.client             (client source set, `src/client`)
├─ AvatarBendingClient               client initializer
├─ input/                            KeyMappings, FightingInput (click interception), SubHotbarInput, BloodbendInput
├─ hud/                              FightingHud, StaminaBar, VerticalHotbar, SubHotbar, CooldownOverlay
├─ screen/                           ElementSelectScreen, SkillTreeScreen (+ tabs), MinigameScreen, SpiritDialogueScreen,
│                                    widgets (PixelButton, AbilityIcon, InfoPanel)
├─ anim/                             PoseLayer, AnimationPlayer, Easing, first-person arm hook
├─ render/                           effect entity renderers, NPC renderer, ice shell, stone armor/fists layers,
│                                    avatar-state eye glow layer, dust veil outline, wet drips
├─ fx/                               FxPlayer (particles by id), quality scaling, distance culling
├─ sound/                            client loop sounds (follow bender), UI sounds, dialogue blips
└─ mixin/                            client mixins (HumanoidModel pose, hotbar hide, click interception, sound options)
```

Resources:

```
src/main/resources/
  fabric.mod.json, avatarbending.mixins.json, avatarbending_defaults.json
  data/avatarbending/
    bending_animation/*.json        one animation definition per ability/action (datapack, synced to clients)
    sound_cue/*.json                layered sound cues (datapack)
    advancement/bending/*.json      the 24 achievements
    damage_type/*.json              armor-ignoring damage types
    tags/damage_type/*.json         bypasses_armor, bypasses_enchantments, ... (names verified against 26.3 at build time)
    structure/*.nbt                 generated by tools/gen_structures.py
    worldgen/structure/, worldgen/structure_set/, worldgen/template_pool/, worldgen/biome/ (spirit world)
    dimension/spirit_world.json, dimension_type/spirit_world.json
    loot_table/chests/*.json        Hama's chest, Iroh's chest (30% lightning scroll)
    tags/worldgen/biome/has_structure/*.json
  assets/avatarbending/
    lang/en_us.json, sounds.json, sounds/**.ogg (synthesized placeholders)
    textures/** (generated placeholders), models/**, items/** (item model definitions)
src/client/resources/avatarbending.client.mixins.json
tools/                              gen_textures.py, gen_sounds.py, gen_structures.py, nbt.py (Python 3 + Pillow + numpy, ffmpeg)
```

---

## 4. Data storage (per player)

Two Fabric data attachments on the player:

| Attachment | Persistent | Synced to | Contents |
|---|---|---|---|
| `avatarbending:bender` (`BenderData`) | yes, `copyOnDeath` | the player only (`targetOnly`) | element, blueFire, bendingExp, unlocked abilities, avatar slot choices, layout (which ability sits in which of the 7 slots, sub-hotbar), per-slot keybinds, learned advantages (moon, sun), sub-elements (lightning, blood), avatar-state cooldown end (game time), achievement counters (scooter distance etc.) |
| `avatarbending:runtime` (`RuntimeState`) | yes (cooldowns and stamina survive relog), `copyOnDeath` for cooldowns | the player only | stamina, regen delay, cooldown end times per ability (absolute game time), fighting mode flag, selected slot, sub-hotbar active |
| `avatarbending:public` (`PublicBenderState`) | no (rebuilt from the two above) | **everyone tracking the entity** (`all`) | element, blueFire, fightingMode, avatarState active, active toggles (whip, daggers, fists, armor, spikes count), frozen, wet, puppet-controlled. Only what other clients need to draw the bender correctly. |

NPC benders use the same `RuntimeState` and `PublicBenderState` types (attached to the mob). They never get `BenderData`; their element and ability whitelist come from the entity type and config.

Cooldowns use absolute **game time** so they keep counting while a player is logged out (`/bending debug cooldowns reset` clears them). Stamina is saved as-is.

---

## 5. Elements, slots and input

### Fighting hotbar layout (decision)

There are 7 ability slots. **Slot 1 is the element's permanent base slot** and cannot be changed or toggled off; it holds the (P\*) click abilities: *tap* right click and *hold* right click are two different abilities in that slot. This matches the avatar spec, where avatar ability 1 is "ability 1 and 2" of the main element.

| Element | Slot 1: tap right click | Slot 1: hold right click | Other permanent triggers | Abilities for slots 2–7 (chosen in the toggle tab) |
|---|---|---|---|---|
| Air | 1 Gust | 2 Vortex Beam | – | 3–9 (7 abilities for 6 slots: pick 6) |
| Water | – | 2 Tide Shield | 1 Water Spout: double-jump in a big body of water, works in any slot | 3–7 (5 abilities, 6 slots: one stays empty) |
| Fire | 1 Fireball | 2 Flame Stream | – | 3–8 (exactly 6) |
| Earth | 2 Boulder Throw (tap raises the boulder; left click on it throws) | 1 Stone Wall | – | 3–8 (exactly 6) |
| Avatar | main element 1 | main element 2 | Water Spout if water is main element | avatar slots 2–7, as chosen in the skill tree |

Abilities in slots 2–7 use the activation their spec describes: tap (right click), hold/charge (hold right click, release fires), toggle (right click toggles on/off; while on, left click is the toggle's attack and holding left click blocks for Stone Fists). Secondary inputs: Boulder Throw (right click raises, left click throws), Wind Sphere (sneak + right click while looking at an entity within 7 blocks gives the bubble; sneak dismisses), Air Scooter (sneak + jump dismounts).

### Keys (decision)

| Key | Default | What |
|---|---|---|
| Fighting mode | `R` | toggle fighting mode |
| Skill tree | `K` | open the skill tree screen |
| Choose element | `G` | open element selection; only works while you have no element (afterwards `/element` is the way to change). A chat hint on first join tells you to press it. |
| Ability slots 1–7 | `1`–`7` | select a fighting slot (only in fighting mode). **Stored per player** in `BenderData` and changed in the skill tree's keybind tab, as the brief requires. The mouse wheel also cycles slots. |
| Sub-element hotbar | `↑` / `↓` | switch to the 2-slot sub-element hotbar / back to the main bar |
| Sub-element slots | `←` / `→` | pick sub-slot 1 or 2 while the sub-hotbar is active |
| Vanilla hotbar while fighting | `Alt` + wheel | change the held item in the vertical hotbar without leaving fighting mode |

R, K and G are vanilla `KeyMapping`s (Controls screen, category "Avatar Bending"). The per-slot keys and arrows live in the per-player data and are read by our input handler only while fighting mode is on, so they never fight with vanilla keys outside fighting mode.

### Click interception

While fighting mode is on, a client mixin intercepts the use/attack key handling. A right click or left click becomes an `AbilityInputC2S(source = MAIN|SUB, slot, action = PRESS|RELEASE, sneaking)` instead of a vanilla use/attack. One exception keeps vanilla usable: if the held item has its own use (food, potion, bow, shield, etc.), right click uses the item; with an empty hand or a non-usable item it bends (Gust and Vortex Beam explicitly need an empty hand). Left click on a block while no toggle is active still breaks blocks.

The server measures hold time itself (press tick → release tick), so tap vs hold cannot be spoofed; `tapMaxTicks` is in the config (default 5 ticks).

---

## 6. Ability framework

```java
public interface Ability {
    AbilityDef def();                               // id, element, number, activation type, tags, unlock order
    boolean canStart(AbilityContext ctx);           // extra checks beyond the shared ones (e.g. "must be on ground")
    ActiveAbility start(AbilityContext ctx);        // creates the running instance
}

public abstract class ActiveAbility {               // one running use of an ability
    void onAnimationEvent(String event);            // "release", "release_2", "combo_hit" ... from the animation timeline
    void tick();                                    // per server tick while running
    void onInput(InputAction action);               // release / left click / sneak while running
    void onInterrupted(EndReason reason);           // death, logout, stamina empty, burn-out, frozen, hit (scooter)
    void end();                                     // cleanup: stop loops, remove entities/blocks, start cooldown
}
```

`AbilityDef` fields: `id` (e.g. `air.gust`), `element`, `number`, `activation` (`TAP`, `HOLD`, `CHARGE`, `TOGGLE`, `TRIGGER` for double-jump/passive-style triggers), tags (`PERMANENT`, `TOGGLE`, `CHARGE`, `NEEDS_WATER`, `TERRAIN`), the waterskin rule (`REUSABLE`, `EMPTIES`, `NOT_ALLOWED`), animation ids (start/loop/release/end/combo), sound cue ids, and its config section name.

Shared checks run in `AbilityRunner.tryStart(bender, ability, input)` in this order, each with its own failure sound and action-bar hint: element/unlocked → fighting mode → burn-out → frozen/puppeted → exclusive toggle (Water Whip blocks other abilities) → cooldown → stamina → water source (§9) → `canStart`.

Every requirement in the brief maps onto the framework:

| Requirement | How |
|---|---|
| tap / hold / charge / toggle | `ActivationType` + runner state machine; charge level = held ticks / `maxChargeTicks` |
| cooldown | `Cooldowns` (per bender, absolute game time), started in `end()` or at release as the def says |
| stamina | `Stamina.trySpend(cost)` at start; HOLD drains per tick; CHARGE cost scales with charge; TOGGLE costs on activation + upkeep per second. Not enough stamina → not fired (hold/toggle stop cleanly when empty) |
| water source | `requiresWater` + `WaterSourceFinder`; the found source is passed to the ability (for the grab animation start point) |
| burn-out blocking | runner refuses while the `avatarbending:burn_out` effect is active (only if gamerule `do_burn_out` is true) |
| full-moon / noon variants | `Conditions.isFullMoon(level, bender)` / `isNoon(level, bender)`; the ability reads a variant flag and uses its `fullMoon` / `noon` config sub-section. The variant only applies if the bender has the advantage (§10) |
| avatar-state boost | `Modifiers.damageMultiplier(bender, element)` multiplies avatar state (default 1.5), main-element bonus (1.2), blue fire (1.0), wind staff (1.25 for air); FX use the "boosted" quality tier |
| blue fire | `bender.fireColor()` is passed in every FX packet and set on every fire effect entity; renderers and particles pick the palette |
| AI-driven | `NpcBender` feeds `InputAction`s from goals into the same `AbilityRunner`; NPC whitelist in config |

### Bending exp (decision: default model from the brief)

- `bendingExp` is a running total, never spent. Ability N unlocks when the total reaches its threshold (ability 1, the base slot, is free at 0). Thresholds per element in the config.
- Exp is awarded only when an ability actually fires (at its release event), `exp = staminaCost × expPerStamina × hitBonus × spamFactor`. `hitBonus` (default 1.5) if it hit a living target. `spamFactor` drops by `0.7×` for each use of the *same* ability in the last 10 s (minimum 0.1), so rotating abilities is rewarded.
- Initial tuning target: ~45–75 minutes of active bending to unlock a full element. All numbers in config.
- Non-avatars unlock automatically at the threshold (toast + sound). The avatar gets a "slot available" toast at each slot threshold and chooses the element for that slot in the skill tree; the choice is permanent (`/bending debug respec` resets it).
- Passives, avatar state and sub-element abilities need no exp. NPCs never earn exp.

---

## 7. Animation system (own pose layer)

**Choice:** our own small data-driven pose layer, because no player-animation library can animate both players and our NPC benders on 26.3 (§1).

### Data

One JSON per animation in `data/avatarbending/bending_animation/<id>.json` (datapack, so `/reload` re-reads it; the server sends all definitions to clients on join and after reload, so every client times animations exactly like the server):

```json
{
  "length": 16,
  "layer": "upper",              // "upper" (arms, torso, head) | "full" | "lower"
  "blend_in": 3, "blend_out": 4,  // ticks of blending from/to the vanilla pose
  "loop": false,
  "events": { "release": 8, "sound_windup": 0 },
  "bones": {
    "right_arm": [ { "t": 0, "rot": [0, 0, 0], "ease": "ease_in_out_sine" },
                   { "t": 5, "rot": [-150, 20, 10], "ease": "ease_in_back" },
                   { "t": 8, "rot": [-90, -10, 0], "ease": "ease_out_expo" },
                   { "t": 16, "rot": [0, 0, 0], "ease": "ease_in_out_sine" } ],
    "body": [ ... ], "left_leg": [ ... ], "head": [ ... ]
  }
}
```

Bones: `head`, `body`, `right_arm`, `left_arm`, `right_leg`, `left_leg` (+ optional `pos` offsets and `body_y` lift). Rotations in degrees. Easing names follow easings.net. Hold/charge/toggle abilities have three definitions: `<id>.start`, `<id>.loop` (looped), `<id>.end`; combos have `<id>.combo_1` … `combo_n`.

### Runtime

- Server: `AnimationSync.play(entity, animId, seed, targetId)` sends `AnimPlayS2C(entityId, animId, startGameTime, seed, targetId)` to everyone tracking the entity (and the entity itself). The server schedules the gameplay part of the ability at `startGameTime + events.release`, so damage, sound and FX happen on the release frame.
- Client: `PoseLayer` keeps up to 3 active animation instances per entity (lower body, upper body, overlay). Time = `(clientGameTime - startGameTime + partialTick) × slowmo`. A mixin at the end of `HumanoidModel.setupAnim(...)` blends the keyframed rotations over the vanilla pose with smoothstep weights during `blend_in`/`blend_out`, so walking, sprinting, swimming, sneaking and riding stay visible on the layers the animation does not own (an `upper` animation leaves the legs to vanilla).
- First person: a mixin on the first-person arm rendering applies the same arm keyframes (scaled to the first-person view) so you see your own arms move.
- Same for everyone: the data reaches the model through a `RenderStateDataKey` set while the render state is extracted, which is the same path for the local player, other players and NPC benders.
- Freeze (Water 4): while frozen, the client pins the animation clock and limb swing of that entity to the freeze tick, so the pose pauses. (Feasibility to verify in-game; fallback is the ice shell only.)
- Safety: no clipping limits in the data, but the loader clamps arm rotations into ranges that keep arms out of the torso, and every instance always ends with a blend back to vanilla, so limbs are never left frozen.
- Review tools: `/bending debug animtest <ability_id>` loops the animation and FX on an invisible-armor-stand-like dummy bender in front of you; `/bending debug slowmo <factor|off>` scales animation time and effect entity speed for review.

### Effect entities

Waves, boulders, spikes, slashes, gusts, fireballs, tornadoes are real (non-living) entities tracked by vanilla. They use vanilla position interpolation (lerp over several ticks) plus our own smoothing for spin/scale, so they look smooth to other players with lag. Particles are spawned client-side by `FxPlayer` from `FxS2C(fxId, pos, dir, seed, color)` so each client can scale them by its effect-quality setting (`low`/`normal`/`high`), with per-frame particle caps and distance culling (default 48 blocks).

---

## 8. Sound system

- **Every** mod sound is an `avatarbending:*` sound event registered in `ModSounds` and defined in `assets/avatarbending/sounds.json`. That keeps them in our namespace for the volume controls below.
- **Layering:** a *sound cue* (`data/avatarbending/sound_cue/<id>.json`) is a list of layers `{ "sound": "avatarbending:...", "volume": 0.8, "pitch": 1.2, "pitch_jitter": 0.1, "delay": 2 }`. Abilities play cues, not raw events. The server plays each layer positionally at the bender with `level.playSound`, so every nearby player hears it.
- **Sources:** sound events point either to vanilla `.ogg` files (e.g. breeze wind bursts, blaze shoots, splashes, stone sounds; exact file paths are checked against the 26.3 asset index once the build can download it), with per-entry pitch/volume, or to our own synthesized placeholder `.ogg` files from `tools/gen_sounds.py` (numpy synthesis → WAV → ffmpeg `libvorbis`).
- **Loops** (Vortex Beam, Flame Stream, Inferno Blast, Twister, Air Scooter, toggles, spirit-world ambience) are client `SoundInstance`s that follow the entity. The server only sends "loop start/stop" state through `PublicBenderState`/the active ability; the client stops the loop whenever the state disappears (death, logout, stamina empty, burn-out, unload), so a loop can never hang.
- **Failure sounds** (no stamina, cooldown, no water, burn-out) are played to the bender only.
- **Volume:** config `client.masterVolume` multiplies all `avatarbending:*` sounds. An extra **"Bending"** slider in the vanilla Music & Sounds screen is added if 26.3 allows it cleanly (vanilla sound categories are a fixed enum; the plan is a mixin that adds one more option row and applies it in the sound engine to our namespace). If that turns out not to be clean in 26.3 the slider lives in our own options and this is listed under Deviations.
- `SOUNDS.md` lists every sound; all are marked "implemented, not heard" until confirmed. `/bending debug sound <id>` plays any event or cue.

---

## 9. Water sources

- A water source is a still water block (or waterlogged block, cauldron with water) within `water.sourceRange` (default 8) blocks, which is either **visible** (raycast from the eyes hits it without passing through a solid block) or **air-connected** (a flood fill through non-solid, non-liquid-blocking blocks from the player's position reaches a block adjacent to it, limited to the range). The nearest valid one is used.
- Rain at the player's position, or a cold biome (`#minecraft:is_taiga`, snowy biomes / biome temperature below the snow threshold), removes the requirement **only for water benders and water-main avatars** (Water Bond passive).
- Spirit oasis water is tagged `avatarbending:not_a_bending_source` and is ignored.
- Waterskin (worn in the chest slot, filled) counts for Tide Shield and Water Whip (reusable) and Icefall / Frost Barrage (empties it). It plays the waterskin-draw animation instead of the ground-draw animation.
- Water Spout's "big body of water" = at least `water.spout.minBodySize` (default 64) connected water source blocks found by a capped flood fill.

---

## 10. Avatar, advantages and passives

- Avatar slots 1–7 map exactly as in the spec (slot 1 = main element's abilities 1+2; …; slot 7 = air 8, air 9, fire 8 or earth 8). Slot 1 decides the **main element**.
- Main element: +20% damage (`avatar.mainElementDamageBonus = 1.2`) on that element's abilities and **only** that element's passive.
- Advantages: `MOON` (full-moon variants of water abilities) and `SUN` (Inferno Blast noon variant).
  - Water benders have `MOON`, fire benders have `SUN` built in.
  - Water-main avatars own `MOON`, fire-main avatars own `SUN` (it belongs to their main element: it never counts toward the extra limit and can never be traded).
  - Avatars can learn **one extra** advantage: `MOON` at the spirit oasis or `SUN` at the Fire Temple. A second one is refused with a message.
- Spirit World trade: gives bloodbending in exchange for the **extra** advantage. **Edge case (decision, may change):** if the avatar has no extra advantage, Tui and La say they have nothing to take, and bloodbending is **not** given.
- Bloodbending only works during the full moon, for everyone, with or without `MOON`.
- Sub-elements never come from exp; lightning comes from the lightning scroll (fire benders only), blood from Hama's scroll (water benders only) or the trade (avatar only).
- Avatar State: triggers on lethal damage while in fighting mode if the cooldown (5 Minecraft days = 120000 ticks, game time) is ready. Cancels death like a totem, restores full health, lasts 3600 ticks, gives the damage multiplier and the "boosted" FX tier, glowing blue eyes (emissive layer, seen by everyone), start/end sounds.
- Blue fire: rolled once when becoming a fire bender (choosing fire or `/element … fire`), 10% (`fire.blueFireChance`); `/element` re-rolls. Not for fire-main avatars by default (`fire.blueFireForAvatars = false`).

---

## 11. Combat rules

- **Armor ignored:** custom damage types `avatarbending:air|water|fire|earth|lightning|blood|ice` tagged so vanilla skips armor points, toughness and armor enchantments (`#minecraft:bypasses_armor`, `#minecraft:bypasses_enchantments`; exact tag names verified against the 26.3 data at build time). Not tagged `is_fire`, so Fire Resistance and fire-immune mobs do not block fire bending (it is bending, not vanilla fire). Knockback is applied by us with a fixed vector, so knockback resistance from netherite does not reduce it ("same knockback as anyone else"), also in water and lava.
- **Ability defenses still work:** Stone Armor (−65% of all damage, including bending), Tide Shield, Stone Wall, Wind Sphere, Flame Guard and Redirect are checked by `Shields` before damage is applied. Lightning Strike ignores all of them.
- **Fire bending** sets targets on fire unless the target is a fire bender / fire-main avatar (Ember Skin), who still takes the bending damage.
- **Element interactions ("basic logic"):** water abilities extinguish burning entities and fire blocks they pass; fire abilities melt snow and ice they touch (they do not remove water source blocks); air **feeds** fire: burning targets hit by air burn longer and fire blocks in an air ability's path can spread one block (`air.fanFlames`); earth walls stop water waves; ice melts in Fire Slam's radius.
- **Block destruction:** only if gamerule `mobGriefing` is true **and** config `world.bendingGriefing` is true. Large jobs (Rising Pillar up to 200 blocks, Inferno Blast Noon, Sky Crash) go through `BlockDestructionQueue` with a per-tick budget (default 256 block changes per tick), so the server never freezes.

---

## 12. Config file

`config/avatarbending.json`, one file, generated from `avatarbending_defaults.json` on first start (missing keys are filled from the defaults on every load, unknown keys kept). Sections: `client` (effectQuality, masterVolume, particle caps, HUD scale), `stamina` (max, regen per second, regen delay, low threshold), `exp` (thresholds per element, avatar slot thresholds, expPerStamina, hitBonus, spam window/factor), `water`, `fire`, `avatar`, `world`, `npc`, `structures`, and `abilities.<id>` with every cooldown, cost, damage, range, duration, radius, speed, and the `fullMoon`/`noon`/`staff` overrides. The server sends the non-client sections to clients on join so the HUD shows the right cooldown lengths and stamina max. `/bending debug config reload` re-reads it.

---

## 13. World systems

- **Temporary light:** `TempLightManager` places `minecraft:light` blocks (level 10–15) in air near fire/lightning effects and removes them after a few ticks. Every placed light is recorded in a `SavedData` so leftovers are removed on the next server start if the server crashed; all are removed on server stop and when the owning effect ends.
- **Time:** full moon = vanilla moon phase 0 at night (the brief's "phase 4 of 4"); noon = day time 6000 ± `world.noonWindow` (default 1000). `/bending debug moon|noon force|auto` overrides.
- **Burn-out:** status effect `avatarbending:burn_out` (blocks all abilities), gamerule `avatarbending:do_burn_out` (default true). **Decision:** 26.x game rules use lowercase identifiers, so the brief's `/gamerule DoBurnOut` becomes `/gamerule avatarbending:do_burn_out true|false` (to be confirmed against 26.3's gamerule command at build time; if the namespaced form has issues like the Fabric test mod notes for MC-303846, it becomes `/gamerule do_burn_out`).

---

## 14. Structures and the Spirit World

- `tools/gen_structures.py` builds `.nbt` templates (our own small NBT writer, gzip) from code: Fire Temple (multi-tier pagoda on a rock spur, main meditation room) + separate volcano template (large cone with a lava crater and flows), Northern Water Tribe (ice wall ring, ice houses, the big tiered temple with the spirit oasis room), Hama's village (a few wooden houses + Hama's house set apart up a slope, with the chest), Iroh's tea camp (tent, tea table, chest). Big pieces are split into several templates joined by jigsaw blocks. `DataVersion` is taken from the 26.3 jar once it can be downloaded.
- Registered data-driven: `worldgen/structure` (jigsaw type), `structure_set` (spacing/separation in config-backed defaults), `template_pool`, and biome tags:
  - Fire Temple + volcano: `#avatarbending:has_structure/fire_temple` = badlands, eroded badlands, wooded badlands, savanna plateau, windswept savanna, stony peaks (volcanic look nearby). Fire Nation soldier spawn weight is raised in these biomes.
  - Northern Water Tribe: `#avatarbending:has_structure/northern_water_tribe` = ice spikes, snowy plains, snowy slopes (land only).
  - Hama's village: swamp, plains, taiga (as the spec says).
  - Iroh's tea camp: cherry grove.
- Spirit oasis: blocks are a separate indestructible block family (`avatarbending:oasis_*`, unbreakable, blast-proof, not movable by pistons), water is a custom still block that looks like water but cannot be picked up/drained and is not a bending source. Tui and La are invulnerable, non-despawning fish entities.
- Meditation: a "meditate" pose (sneak + no movement for 1 s while not in fighting mode, shown with a seated pose animation) tracked by `MeditationTracker`: 20 s at noon in the Fire Temple main room (bounding box from the structure) spawns the firebending scroll for an avatar who owns Fire 8; 30 s looking at the oasis without moving teaches `MOON` to an eligible avatar; 10 s of meditation at the oasis (avatar only) opens the Spirit World mini-game.
- Spirit World: dimension `avatarbending:spirit_world` (flat void generator, single biome with spirit sky/fog, no mob spawning). The island is placed from a template at a fixed spot on first use and protected (indestructible blocks, no building). Entering saves a return point (the oasis); leaving, death, logging out inside, or falling below the island returns the player safely to the return point (or world spawn if missing).
- Mini-game (decision): **timing bar**. A marker swings across a pixel bar; press Space when it is inside the glowing zone, 3 successes in a row, zone shrinks each round; one miss fails (fail sound, UI closes, retry after 10 s).
- Dialogue: right click a spirit fish → `SpiritDialogueScreen` with letter-by-letter text, a blip per letter (Tui deeper pitch, La higher), options "Accept the trade" / "Leave", trade confirmation sound.

---

## 15. Hostile NPC benders

`BenderNpcEntity` (extends a `Monster`), variants `air`, `water`, `fire`, `earth`, `soldier` (fire with soldier look). Player-shaped (`PlayerModel` renderer) so the same pose layer animates them. Goals: wander, notice players in `npc.noticeRange`, keep distance for ranged abilities, close in for daggers/fists, react to incoming projectiles/attacks with Tide Shield or Stone Wall. Ability whitelist from config (defaults: air 1,2,4; water 2,3,5; fire 1,2,7; earth 1,2,5; soldier = fire). No advantages, no sub-elements, no avatar state, blue fire chance 0, water benders ignore the source rule. 24 HP default, drop 10 XP. Spawn via biome modifications at low weights (config), never on Peaceful. Spawn eggs.

---

## 16. Achievements

Data-driven advancement JSON in `data/avatarbending/advancement/bending/`, root "Choose Your Path" with its own background `avatarbending:textures/gui/advancements/backgrounds/bending.png`. One custom criterion trigger `avatarbending:bending` with an `event` string (plus optional `ability`, `element`, `min_value`) fired from code; Grand Tour uses four vanilla `minecraft:location` criteria with structure predicates (shows 0/4 progress). Icons: one hidden icon item `avatarbending:achievement_icon` whose item model picks a texture by `custom_model_data` string, so each achievement has its own pixel icon (toast + tab). Custom toast sound: when a `avatarbending:bending/*` advancement is granted, the server plays `avatarbending:ui.achievement` to that player.

---

## 17. Phases

| # | Phase | Checkpoint |
|---|---|---|
| 1 | Project setup, toolchain check, `IMAGES.md`, `PLAN.md`, asset/sound pipelines | |
| 2 | Core systems: data, element selection (+blue fire roll), fighting mode, keys, cooldowns, stamina, burn-out, bending exp, networking, commands, animation framework, sound framework, achievement framework | |
| 3 | UI: element selection, fighting HUD, skill tree (linear / avatar tree, info panel, toggle tab, keybind tab), all UI sounds | |
| 4 | Air, complete (all 9 abilities + passive, animations, sounds, achievements) | **STOP for playtest** |
| 5 | Fire + lightning + noon variant | |
| 6 | Earth | |
| 7 | Water + sources + full moon + bloodbending | **STOP for playtest** |
| 8 | Avatar: slots, avatar state, main element bonus, advantages | |
| 9 | Hostile NPC benders | |
| 10 | Items: waterskin, wind staff, scrolls | |
| 11 | Structures + Spirit World | |
| 12 | Polish, balance, performance, README | |

Every phase ships its own animations, sounds and achievements, `./gradlew build` passing, `PROGRESS.md` + `TESTING.md` updated (with "2 players" and "Animation review" sections) and a git commit.

---

## 18. Decisions

Defaults chosen where the spec or brief left room (I may change any of these on request):

1. **Slot 1 is the fixed base slot** with tap/hold right click (§5). Slots 2–7 are chosen in the toggle tab from unlocked abilities.
2. **Element selection key `G`**, only while you have no element. Changing element afterwards needs `/element`.
3. **Per-player keybinds** for slots 1–7 and the sub-hotbar live in `BenderData`, edited in the skill tree's keybind tab; R/K/G are vanilla key mappings.
4. **Sub-hotbar:** `↑` activates it (only if a sub-element is learned), `↓` returns to the main bar, `←`/`→` pick sub-slot 1/2.
5. **Right click in fighting mode with a usable item** (food, bow, shield, etc.) uses the item; with an empty hand or a non-usable item it bends.
6. **Tap vs hold** decided on the server: released within 5 ticks = tap.
7. **Bending exp** model as in §6; thresholds and gain in config; ~45–75 min of active play per element.
8. **Water source range 8 blocks**, visible-or-air-connected rule (§9). Big body of water for Water Spout = 64+ connected source blocks.
9. **Gamerule name** `avatarbending:do_burn_out` (lowercase identifiers in 26.x), see §13.
10. **Mini-game:** timing bar, 3 hits in a row (§14).
11. **Trade edge case:** no extra advantage → no bloodbending (§10).
12. **Fire bending damage is not tagged as vanilla fire**, so Fire Resistance does not block it (§11).
13. **Air feeds fire** (burning targets burn longer, fire spreads a little) rather than blowing it out (§11).
14. **NPC hostility:** only players are targeted; NPC benders ignore each other, villagers and animals.
15. **Northern Water Tribe** spawns on land only (ice spikes, snowy plains, snowy slopes).
16. **Hold abilities' stamina:** drain per tick; when stamina hits 0 the ability ends with its end animation and the "out of stamina" sound.
17. **Avatar-state FX:** "boosted" tier = more particles, extra glow trail and stronger sounds, still capped by the quality setting.
18. **Meditation pose:** sneak while standing still and not in fighting mode for 1 s (no extra key).
19. **Stamina bar position:** while fighting, the stamina bar takes the place of the vanilla experience bar (vanilla XP does not unlock bending) and its number sits in a small tab where the XP level number normally is, so hearts, armor and food stay where players expect them. Outside fighting mode the XP bar is back.
20. **Skill tree screen tabs:** *Skill tree*, *Fighting hotbar* (the "toggle" tab: click to add/remove, drag to place or swap, right click a slot to empty it), *Keys* (per-player keys) and a small *Settings* tab (mod volume, effect quality, HUD labels). The avatar may also rearrange or hide its chosen abilities in the hotbar tab; its choices themselves stay permanent.
21. **Avatar tree layout:** root = Avatar State, then one column per avatar slot (1–7) with that slot's options; branches lead from the last chosen node. A choice needs its exp threshold and (except slot 1) a main element; choosing asks for a second click on "Learn" in the info panel because it is permanent.
22. **Mod volume:** one "Avatar Bending" slider (config `client.masterVolume`) multiplies every sound in the `avatarbending` namespace. It sits in the vanilla Music & Sounds screen (added with a mixin) and in the Settings tab. A true extra `SoundSource` category would need an enum extension, which Fabric does not support; the slider behaves like one.
23. **Element selection is two-step:** click a card to read it, then the "Become …" button. A single misclick never picks an element, because the choice is permanent.
24. **Air Scooter** is not a vehicle: the rider keeps walking physics with speed, jump and step-height attribute bonuses, and every client draws the spinning ball around the feet with the tucked-knees pose. This keeps it smooth in multiplayer and lets every other ability be used while riding.
25. **Sky Tempest hover:** players hover through temporary flight with zero flying speed (they cannot move, but double jump lets them drop out); NPCs through no-gravity. A persistent flag repairs the flight on the next join if the server stopped mid-hover.
26. **Tailwind** is a 24-block wind zone at the spot where it was called (the spec's "the wind blows in the direction wherever the user looks when the ability gets activated"); speed changes are attribute modifiers so players feel them without rubber-banding.
27. **Twister escape:** an entity held for `immuneAfterTicks` (6.5 s) is released and no longer pulled; the bender and all airbenders are never pulled; only the bender walking in is launched.
28. **Effect visuals:** effects are 3D box models (Minecraft style) drawn with original scrolling textures in vanilla's translucent "wind" render type, plus original particles for detail, all from synced state (effect entities and public visual flags), so they look the same for every player. Effects bound to a bender (scooter ball, sphere, beam) are drawn in world space so they also show in first person. Particle counts scale with the quality setting; models are always drawn.
29. **animtest with ability ids** loops the real ability on your own character, harmless (no damage, knockback, cost, cooldown or exp). Watch with `F5` or from a second player; a separate dummy arrives with the NPC model in phase 9.
30. **Ember Skin** makes fire benders fire immune the vanilla way (like a blaze: lava, fire blocks, flint and steel, burning). Fire bending uses its own armor-ignoring damage type that is not vanilla fire, so it still hurts them.
31. **Bending block changes** go through one throttled queue (`world.blockChangesPerTick`, default 256), need `mobGriefing` and `world.bendingGriefing`, drop nothing (`world.bendingBlockDrops = false`), never break block entities (`world.protectBlockEntities = true`) or blocks harder than `fire.blockHardnessLimit` (3: stone and deepslate yes, obsidian no; the noon blast 4).
32. **Temporary light** uses invisible light blocks (level 13, 15 for blasts and lightning) placed only in air or water, refreshed by their source and expiring 6 ticks after; tracked in saved data so a crash cannot leave any.
33. **Which fire lights blocks**: Fireball and Flame Stream burn entities only (the spec's wording); Crescent Kick and Rising Slash light wood they touch; Fire Slam and Inferno Blast start fires. Placed fire is always vanilla fire, also for blue-fire benders.
34. **Flame Guard** is a 14-tick window that blocks every hit of the fire damage kind completely (also damage over time from streams and blasts) for whoever started it.
35. **Lightning Strike** is a charge ability (12-30 ticks); damage 7-15 by charge; it skips every ability defense. **Redirect** opens a 12-tick window; a bolt reaching the bender is re-fired along their aim (max 3 redirects per bolt); no bolt in the window = 2 s stun. Redirect has no cooldown.
36. **Inferno Blast (Noon)**: a 40-block cone, 20 wide at the end, whose destruction front advances 2 blocks per tick through the block queue; 60 s cooldown so it stays special.
37. **Rising Slash** follows the ground height and cuts 2 blocks deep with a sway and a lean, so the cut looks like a knife mark; it ends at cliffs it cannot climb.
38. **Air feeds fire**: a burning target hit by an air ability burns `air.feedsFireTicks` (60) ticks longer.
39. **Earth material**: earth rises as the ground's own material (dirt from grass and dirt, sandstone from sand, cobblestone from gravel, the stone itself from natural stone), otherwise `earth.tempBlockBlock` (stone). Rising Pillar is always that block.
40. **Temporary earth blocks** are real blocks placed only into air, still water or replaceable plants and snow layers (the spot goes back to air or water afterwards), tracked in saved data, unbreakable by players and by other bending, removed on release, on server stop and after a crash on the next start.
41. **Boulder Throw** keeps the ability active while the boulder floats (one boulder at a time); left click within 16 blocks and 30° of the aim throws it along the look direction; the 2 s cooldown starts once it is thrown or has sunk back.
42. **Stone Armor** takes 65 % off every hit (bending or not, one hook in `LivingEntity.hurtServer`); the absorbed part counts against 40 armour health; speed × 0.25; 2 min limit; 45 s cooldown.
43. **Stone Fists** combo: 4.5 / 4.5 / 6.5 damage, the finisher lifts; a strike every 7 ticks, the combo resets after 26 ticks without a strike; holding block takes 70 % off hits from the front at 0.15 stamina per tick.
44. **Dust Veil** is drawn per client from a synced cloud entity: fog at 3 blocks for players inside except the owner, name tags hidden for everyone inside, an outline (the vanilla glowing outline, on the owner's client only) around everyone inside.
45. **Sky Crash** drops from 28 blocks above the target; direct hit within 1.8 blocks: 16 damage; splash 5 damage with knockback within 6 blocks; crater radius 3 through the block queue (hardness up to 4).
46. **Earth Wave**: speed +140 %, step height 1.6, no fall damage while riding and for 2 s after; 6 damage and a big knockback once per second per target.
47. **Water Spout** is a vehicle the rider steers on their own client (like a boat), so the ride is smooth and everyone sees the column and rider move together; it stays over water (it stops at the shore) and ends after 5 s of standing still, on leaving the water or sneaking off.
48. **Tide Shield** blocks from within 75° of where the bender looks: bending hits, ordinary hits, projectiles and walkers. Health 30 (55 at full moon); fire wears it ×2 (×1 at full moon).
49. **Water Whip**: reach 7 (14), the lash lands 5 ticks after the click, 4 (6.5) damage, Wet 5 s; nothing else can be used while it is out; 6 s (3 s) cooldown after putting it away.
50. **Deep Freeze**: 5 s (fire benders 2.5 s); 60 s cooldown; frozen creatures keep pose, place and animation frame; fire bending melts the ice early. Water: the surface within radius 7 becomes temporary ice (TempBlocks) that turns back into water after 15 s; water with someone in it is skipped. A Tide Shield facing the bender takes the freeze (and bloodbending) instead of its holder. Full moon: everyone within 4 blocks of the Wet target shares one block of ice; the next hit on any of them shatters it and deals ×2 to all.
51. **Crashing Wave**: 2 s charge (4 s at full moon); width 3–7 (12), height 1.5–3 (5.5), range 12–24 (44); one hit of 3–7 damage (full moon: 4 every 10 ticks); ridden if the bender is in the air when pressing; a wall stops it when more solid blocks stand across its face than its width plus `wallTolerance` (3, or 8 at full moon).
52. **Icefall**: 6 up, 5 ahead; 6 spikes of 5 damage within 1.2 blocks (full moon: one spike of 14 within 3.2).
53. **Frost Barrage**: 7 spikes (3 big at full moon), 1 shot per second, 4.5 (9) damage, leftovers lie 5 s then melt.
54. **Bloodbending** works only during a full moon (vanilla moon phase at night, or `/bending debug moon force`), on any creature but armour stands within 16 blocks; Puppet Master 8 s, steering relative to the bloodbender's view, then 45 s burn-out; Disarm drops the main-hand item (off hand if the main hand is empty), then 20 s burn-out.
55. **Water against fire**: water hits put out burning targets; water abilities put out up to 24 fire blocks per check in their volume and quench fireballs and fire slashes (steam); fire bending melts Deep Freeze ice.
56. **Holds are per kind** (frozen, controlled, stunned): ending one never frees an entity from another. A held mob's whole AI step is skipped (goals and brain); Puppet Master runs the mob's move and jump controls itself. Direct hits from a held creature do no damage.
57. **Velocity sync**: every bending push marks the velocity for sync to the pushed player as well (vanilla's `syncVelocity`, what a hit sets), not only to the players watching.
58. **Animtest is harmless to the world too**: no pushes, no fire put out, no water frozen, no one bloodbent; the visuals and sounds still play.
59. **Bender data sync**: the data is changed in place, and Fabric only syncs an attachment when a different object is attached; `Benders.syncData` therefore attaches a copy and then the original again, so the owner's client always gets the change and every reference stays the attached object.
60. **Riding bending entities**: in 26.3 a player can only ride an entity type that can be saved, so ridden effect types (Water Spout, Crashing Wave, Earth Wave) are not marked `noSave()`; every bending effect entity still returns `shouldBeSaved() == false`, so none ever lands in a save.
61. **Attached shoulders** (`attach_arms` in an animation): the arm pivots turn with the torso's yaw and arm yaw is read relative to the torso, the way vanilla's attack swing does it; used by the close-combat animations. First-person combat (Stone Fists, Fire Daggers) is drawn by `CombatArms`: both hands in a guard, one procedural first-person motion per strike, timed by the playing strike animation.
62. **Earth Wave** is a rideable mound (vehicle steered on the rider's client like the Water Spout), not a speed boost: it follows the ground, climbs 1-block steps and stops at taller ones.
63. **Water source range** 24 blocks (playtest feedback, was 8); candidates are tried nearest first.
64. **Official element symbols**: at the owner's request the element symbols are pixel-art versions of the official symbols (reference/symbols/, tools/official_symbols.py), the one exception to "images are visual reference only".
65. **Air Scooter ride**: the rider's model is lifted onto the ball (root offset, the model resets every frame) and bounces with it; the local view banks with steering (a roll added after vanilla's hurt tilt in `GameRenderer.bobHurt`). Hitbox and eye height stay on the ground.
66. **Avatar State trigger**: Fabric's `ALLOW_DEATH` (the blow is cancelled before the totem check); damage that bypasses invulnerability (`/kill`, the void) is not stopped. The cooldown is game time; the end time is saved in the runtime state so a relog keeps the state; the public `avatar_state` flag every client draws from is derived from it every tick.
67. **"More spectacular effects"** in the Avatar State: every effect burst sent while an avatar-state bender's ability or effect entity runs gets a second "avatar.boost" burst (light-blue sparks and a ring) on top, and their effect entities trail sparks on every client. The bursts themselves are not changed, so no ability's look or hitbox drifts apart.
68. **Avatar State extras**: a no-damage shockwave (7 blocks) on start; immunity to bloodbending while it lasts; a shattered Deep Freeze and cleared harmful effects on start.
69. **Hostile benders** are one entity class (`BenderNpc`, a `Monster`) with five entity types (one per variant, so each has its own spawn egg, spawn weight and `/summon` id). They drive the real abilities through `AbilityRunner.npcStart/npcInput/npcToggleOff` and aim by turning the whole body, head and view (`NpcAim`), set again after movement so abilities that tick at the end of the server tick fire where the NPC aims. How each ability is used (range, hold/charge time, strike rate, role) is in `NpcMoves`, with a fallback by activation type for abilities added to the config list.
70. **NPC spawning**: monster category, any light level (day and night), biome tags `avatarbending:npc_spawns/<element>`; Fire Nation soldiers anywhere at a low weight plus extra weight in the fire lands until the Fire Temple exists.
71. **NPC targets**: players only (nearest player in range, or a player who hurts them); never each other, villagers or animals. Area attacks can still hurt other NPCs.
72. **Waterskin**: an equippable chest item; "full" is the item component `avatarbending:water` (the item model switches on `has_component`). Water is taken from it only when no real source, rain or cold biome supplies the ability (`WaterDraw.source`); Icefall and Frost Barrage remove the component.
73. **Wind staff**: gliding is vanilla elytra flight; the staff has the `minecraft:glider` component and a main-hand equippable (not swappable), and `WindStaffGlideMixin` (on `LivingEntity.canGlide` and `Player.canGlide`) refuses it to non air benders. The open glider is drawn in world space from a public visual flag; boost and Staff Slash go through the server (`WindStaffItem.boost`, `AbilityRunner` on right press). The 3D in-hand model is a JSON block model selected by `minecraft:display_context` (flat icon in the GUI, on the ground and in frames). The staff empowers air abilities through `Modifiers.damage` and `Modifiers.range` (air projectiles).
74. **Scrolls** are one item class with three kinds; they are consumed on success, kept on refusal.
75. **Structures** are single-template jigsaw structures (one start piece each; the Fire Temple template includes its volcano, 80 x 42 x 52). Templates are built from code by `tools/gen_structures.py` (our own NBT writer). Placement (spacing / separation / salt) is in the `structure_set` JSON and the 30 % lightning scroll in the Iroh's tea camp loot table: both are data-pack files, not the config file. Fire Nation soldiers spawn inside the Fire Temple's bounds (structure spawn override).
76. **Spirit oasis** blocks (stone, grass, water) and the Spirit World island blocks are indestructible like bedrock; the oasis water is a block that only looks like water (translucent, animated, 14 px high, no collision, slows wading, puts out fire), so it cannot be drained, does not flow and is never a bending source (bending only sees water fluid). Tui and La circle their pond's centre (found from the water around them, so rotated templates work) on a clock both sides compute, are invulnerable and ignore `/kill`.
77. **Meditation** starts after 1 s of sneaking still outside fighting mode, only while looking roughly ahead and not holding a block (so builders sneaking at a ledge do not sit down). The pose is the full-body animation `common/meditate`; while meditating the model's crouch is turned off. Moving, letting go of sneak, fighting mode or a hit ends it.
78. **Fire Temple scroll**: meditating 20 s on the temple's mat (inside the structure) at noon makes the firebending scroll appear for an avatar who chose Fire 8 and does not have the sun advantage yet, unless they already carry one or one lies within 8 blocks. Reading it then follows the scroll's rules (one extra advantage).
79. **Moon blessing**: an avatar without the moon advantage who looks at oasis blocks (pond, island grass or stone, within 24 blocks) for 30 s without moving learns it, if it is their first extra advantage; otherwise they are told the avatar can only learn one.
80. **Mini-game**: after 10 s of meditation on the oasis island an avatar gets the timing bar (3 hits in a row, the zone shrinks by 0.72 and the beam speeds up by 1.22 per hit). The bar runs on the client so it is fair at any ping; the server only accepts a result for a game it opened, from the same spot, at least 1.5 s later, within 60 s. A miss, Esc or walking away: try again after 10 s. The avatar stays seated while the game is open.
81. **Spirit World**: the island is placed from its template the first time anyone enters (pond centre at 0.5 / 64 / 0.5), recorded in saved data. Leaving: "Return to the oasis" in the dialogue, or meditating 10 s anywhere in the Spirit World. Falling 40 blocks below the island puts you back on it; logging out inside brings you out on the next join; dying respawns you normally; nobody builds or breaks there (creative excepted). The return point is a saved player attachment.
82. **Dialogue**: Tui and La take turns (the fish you clicked speaks first); the trade asks for a second confirmation because it cannot be undone. All lines are lang keys (`dialogue.avatarbending.*`).
83. **NPC damage share**: hostile benders deal `npc.damageMultiplier` (0.6) of a player's bending damage. Bending ignores armour, and at full damage a fire bender's daggers out-hit every vanilla mob against a player in diamond armour.
84. **Melee pacing**: Fire Daggers and Stone Fists strike at most every 10 ticks (the length of a combo swing, so every swing is seen to the end), about 8 to 9 damage per second over a full combo, like an iron or diamond sword. Staff Slash has a 24-tick cooldown (5 damage, about 4 per second) instead of 14 (7 per second, more than any base attack).
85. **The extra advantage** (avatar): learned only after the main element is chosen; an advantage the main element gives anyway is not counted as the extra one; once traded to Tui and La it is gone for good (a saved stat, cleared only by an element change). The Fire Temple gives one scroll per game day per player, and none to an avatar who could not learn from it.
86. **Temporary blocks** cannot be mined by players (decision 40 enforced); an explosion breaks them like stone. When an ability ends, a spot is restored only if our block still stands there, so a block built on the spot after an explosion or a melt is never removed. Fire melting bending ice restores the water through the tracker; ice melts into nothing where water evaporates.
87. **Hits through walls**: a projectile reaches only what is in front of the first solid block on its path that tick, and the wide edge of a blade needs a clear line to the target. Bending leaves the caster's own mount (and whoever rides with them) alone.
88. **Spirit World protection**: no bending griefing at all, nothing can be used on a block (placing, lighting, stripping, tilling, spawn eggs), ender pearls still flying are discarded when leaving. Creative players excepted, as before.
89. **Animtest (harmless)**: the loop shows the ability only: no damage, no knockback, no pull or push, no block changes, no stamina upkeep, no protection (a debug Wind Sphere protects nobody).
90. **NPC pursuit**: a hostile bender remembers an unseen target for `npc.giveUpTicks` (20 s) instead of vanilla's 3 s, and closes in to its strike reach (counting the target's size) when a close-combat toggle is out.
91. **CI gameplay test**: every push starts a dedicated server that places every structure, the Spirit World island and the fish, lets every hostile bender variant fight a sturdy golem for 30 s (each must hurt it), runs every implemented ability for real (normal, then full-moon, noon and sub variants) with a rested caster, requires the ranged attacks to hurt a target 10 blocks ahead, and fails on leftover effect entities, temporary blocks or lights, abilities still running, or any mod error in the log.
92. **Earth 3 is two moves in one** (request): looking down steeper than `pillarPitch` (45°) it is the Rising Pillar (in mid-air it now forms at once from the ground below up to the feet, or as floating rock with no ground in reach, so it always catches the fall); looking ahead it is a flat 2-wide stone bridge that starts at the point looked at (up to 40 blocks) and grows back to the bender, level all the way at the height of the ground under the bender plus how far that point is above or below the eyes. The bridge finishes by itself and stays like the pillar (permanent with griefing on, otherwise it crumbles after 10 s with fall protection for whoever is on it).
93. **Stone Wall push** (request): a left click while the wall stands (held, or up to 1.5 s after letting go) slides it forward 8 blocks, one block a tick, as real blocks so every player sees it without a new renderer; each column follows the ground one block up or down and breaks up against anything it cannot pass; everyone in its way is hit once (6 damage, knockback) and kept ahead of it; it crumbles where it stops.
94. **Flame Guard reflects** (request): in its window it blocks every attack, bending or not (arrows, swords and crits, a mace, a creeper), except Lightning Strike, and the attacker takes exactly the damage they would have dealt, as fire from the guard. Damage without an attacker (falls, lava, drowning) is not an attack and goes through. Reflected damage skips every defense, so two guards can never bounce it back and forth.
95. **Fire Slam** explodes only where its fireball hits a block or a creature; over a drop it flies on until it lands, and at the end of its range it fades.
96. **Water sources**: water within `water.nearSourceRange` (3 blocks) always counts, seen or not; further away a source counts if its surface or its middle can be seen, or it touches the air the bender stands in.
97. **Water Spout** forms instead of appearing: a swirl opens on the water, then the column rises over `riseTicks` (0.8 s) with the rider on top and water spiralling up it; the model is simpler (fewer rings, two foam bands, a two-ring cup, four rim splashes).
98. **Earth Wave** rolls up and down single steps: its collision box is narrow (the rider's client moves it and the server refuses a vehicle move whose box runs into a block), it climbs a step at once and drops only when its whole footprint is past the edge. It is still drawn three blocks wide.
99. **Dust Veil** is bigger (14-block radius, 9 high) and sight inside is 2 blocks for everyone but its bender, creatures included: a mob in the cloud, or after someone in it or seen through it, loses that target unless it is within 2 blocks (hostile benders too).
100. **Tuning** (request): Icefall comes down in about 1.5 s instead of 2.5 s (rise 10, hang 10, fall speed 1.8); Wet lasts twice as long (Water Whip 10 s, full-moon Frost Barrage 16 s); bloodbending burn-out is 10 s after Puppet Master (was 45 s) and 5 s after Disarm (was 20 s).
101. **Structures fit the ground** (request): the four overworld structures use our own structure type `avatarbending:parts` instead of one big jigsaw template on a flattened platform. A structure is a list of template parts (`data/avatarbending/worldgen/structure/<name>.json`, written by `tools/gen_structures.py`); the layout turns as a whole, and each part meets the ground its own way: **building** parts sit at the median ground height of their footprint, the ground under their floor is filled with the local soil and cut down above it, and within `blend` blocks around them it slopes 1:1 back to the natural terrain (only natural ground is cut, so a neighbour's walls never are); **ground** parts (paths, the ice wall, gardens) follow the terrain column by column; **natural** parts (the volcano) are filled underneath with their own rock. A site is skipped when a building's footprint varies more than its `max_slope`, the parts' ground heights differ more than the structure's `max_slope`, or a building would stand in water. Placement spacing, biomes and spawn overrides stay in the data pack (decision 75).
102. **Hama** lives in her house in Hama's village: a named waterbender (slim-armed skin) who attacks every player she sees there, with Water Whip, Crashing Wave, Tide Shield and both bloodbending moves. Her bloodbending ignores the full moon (her mastery) and burns her out for only `npc.bloodBurnOutScale` (a quarter) of the time; Puppet Master drags her puppet towards her and holds it for `npc.puppetTicks` (3.5 s) instead of 8 s. Defeated, she always drops **Hama's Key**. Her chest is **Hama's Locked Chest**: right click without the key rattles the lock; with the key the key is used up and it becomes a normal chest holding her loot table (the bloodbending scroll and her things), opened at once. Broken, it drops nothing: the scroll is lost.
103. **Iroh** lives at his tea camp: a named firebender with lightning (Fireball, Flame Stream, Fire Daggers, Flame Guard as his defence, Lightning Strike). He fights only players whose **evil meter** (decision 104) is high, and anyone who attacks him. Everyone else can talk to him (right click, a dialogue like Tui and La's): a cup of tea (a few seconds of Regeneration and a word of advice) or asking about lightning. He hands his **lightning scroll** to a calm fire bender who mastered fire and does not know lightning yet, and only once: one scroll per Iroh, whoever asks first, saved on him (`ScrollGiven`). A wary player (evil meter in the middle band) is refused. Defeated, he drops the scroll if he still has it. The camp chest no longer holds a scroll.
104. **Evil meter** (per player, saved with the bending data, kept on death): points per kill: villager or wandering trader 3, golem 1, someone's pet 2, another player 2, a peaceful Water Tribe bender 4, a hostile bender 1, Iroh 6, Hama 0 (`evil.*`). It fades by 1 point per game day. Below 5 Iroh is friendly, from 5 wary (talks, keeps his scroll), from 10 he attacks on sight. No HUD: Iroh's greeting shows it, and operators can read or set it with `/bending debug evil [set <n>]`.
105. **The Fire Temple's sun shaft** (request): a hidden 3x3 shaft runs from the main room's ceiling straight up through every tier, closed at the top by glass inside a golden ornament, so from outside no hole shows. At its bottom nine **sun lens** blocks (golden glass, indestructible like the mat) close the ceiling over the meditation mat. Sky light falls through glass to the mat; around noon (`world.noonCenterTime` +- `world.noonWindow`, fading over `world.sunBeamFadeTicks`) every lens that sees the sky draws a beam of sunlight down onto the mat (a block entity renderer, the same for every player), with motes drifting in it and now and then a soft shimmer sound. The scroll rule itself is unchanged (decision 78).
106. **Peaceful Water Tribe benders** live in the Northern Water Tribe (placed with the town, six of them): they stay near home, never despawn (also on Peaceful) and fight only a player who attacks one of them, then every tribe bender nearby joins in. Golems and other mobs leave them (and Iroh) alone while they are not fighting. Right click one for a greeting.
107. **Puppet Master becomes possession** (request round 3; players only, Hama keeps the old hold of decision 102). A player who uses it on a player or one of `possessTypes` (wandering trader, zombie (baby zombies too), skeleton, piglin, villager, drowned, iron golem, zombified piglin, bogged, creeper, husk, parched, piglin brute, pillager, stray, vindicator, wither skeleton, zombie villager) *becomes* the target for `possessTicks` (30 s). The bloodbender's own player moves into the target's place and view and gets the body's inventory, ender chest, experience, health (maximum health included) and hunger, so everything a player can do works without special code; what they change is written back into the target at the end. A possessed **player** turns spectator with the camera locked on the bloodbender (sneaking out and the spectator teleport menu are blocked) and gets their game mode back at the end; everyone sees the bloodbender with the target's skin and name tag. A possessed **mob** stays in the world as the visible body: its AI is off, it follows the bloodbender and shows what they hold and wear, it cannot be hit, shot or pushed (hits land on the bloodbender, whose own model is hidden), and the bloodbender is scaled to its height so they see from its eyes. A mob's inventory is what it really carries: hands and armour, a quiver of `possessArrows` for a bow or crossbow (tipped like a stray's, bogged's or parched's), and the own inventory of villagers, traders, piglins and pillagers; at the end the mob keeps what is in the hands and armour slots and its inventory slots, everything else the bloodbender picked up drops at its feet, the generated quiver does not. The bloodbender's own body stays behind as a **mannequin** with their skin, clothes and the bloodbending pose. The bloodbender takes `possessDamageReduction` (40 %) less damage, in the possessed body and on their own. If their own body's health runs out they wake up and die; if the possessed body dies they wake up and the target dies (bloodbending damage from the bloodbender, so kill credit and the evil meter work). It ends early on Puppet Master pressed again (fighting mode), walking the body more than `possessMaxDistance` (48) from the own body, a dimension change, or either player leaving; then `possessCooldown` (60 s) and the burn-out. A backup of the bloodbender's own things and home is saved on them (and the possessed player's game mode on them), so a crash in the middle gives everything back on the next login. No other bending is possible while possessing.
108. **NPC loot only from bending, and testing switches** (request round 3). An NPC bender killed by a bending hit, or by the world (a fall, lava, the void) within `npc.bendingKillWindowTicks` (5 s) of one, drops as before; killed any other way (sword, mace, arrows, anything with an attacker behind it) it drops nothing: no exp, no Hama's key, no Iroh's scroll (so a sword-killed Hama means the locked chest stays locked). `/bending creative nostamina <true|false> [targets]` and `/bending creative nocooldowns <true|false> [targets]` (permission level 2) switch off stamina costs (the bar stays full) and cooldowns per player; they are kept in the player's bender stats until switched back.
109. **Avatar State moves** (request round 4). While an avatar is in the Avatar State every fighting slot (the base slot, slots 2-7 and the sub slots) becomes a giant move, chosen by the number of the ability in it (`avatar/AvatarMoves`; thresholds in `avatar.stateMoves`): **air** 1-6 *Sky Maelstrom*, 7-9 *Gale Cannon*; **water** *Ocean's Wrath*; **fire** 1-4 *Phoenix Dive*, 5-8 *Comet Fall*; **earth** 1-3 *Titan Wall*, 4-8 *Earthen Moon*; **bloodbending** 1 *Blood Frenzy*, 2 *Moon Call*; **lightning** *Sky Splitter*. Two slots may show the same move. The owner left the names to us. The moves are not in any skill tree. Each Avatar State has a **power budget** (`avatar.statePowerBudget` 2): the five giant ones (Sky Maelstrom, Ocean's Wrath, Comet Fall, Titan Wall, Earthen Moon) cost 2 (one per state), the others 1 (two per state); once it is spent the avatar is **burned out for 60 s** after the last move ends (the state itself goes on). A new Avatar State refills it. Every move has its own config section, cooldown and animation, its sounds are layered cues and the big impacts go through every shield (`BendingDamage.pierce`). Three moves play a **cutscene** on the caster's screen only (a scripted camera path with black bars, the hand hidden): Sky Maelstrom (the avatar spins up through the forming tornado), Gale Cannon (zoom out while the air streams into the hands) and Comet Fall (raising a burning hand, dragging the comet down). Big impacts send **screen shake** to everyone within the move's `shakeRadius` (fading with distance) and **impact frames** (a few frames of white and inverted black with speed lines). Block damage goes through `BlockJobs` (so `mobGriefing` and bending-proof blocks are respected); craters are bowls carved from the middle out (`world/Craters`). Details of each move (all numbers in its config section): **Sky Maelstrom**: the avatar rises 24 blocks in 5 s inside a forming tornado (100 high, 6 to 19 blocks radius), glides down with slow falling; the tornado roams 20 s, pulls creatures within 42 blocks, spins, hurts every tick and carries them up, flings them from the top to fall; it tears loose blocks (hardness up to 2) near its foot that circle in the wind and fall back as blocks; its avatar is never touched. **Gale Cannon**: 3 s of gathering (cutscene), then aim and press again (or it fires itself after 10 s): an instant 100-block beam in any direction through every shield and block (hardness up to 60), 40 damage. **Ocean's Wrath**: a thunderstorm (2 minutes of rain and thunder, lightning flashes nearby) while the avatar calls the sea for 3 s; then 50 blocks behind them a tsunami 200 high and 120 wide (a new model: a curling sheet with an overhanging lip, foam and swells) rises and rolls 11 s forward, sweeping creatures along and tearing out soft blocks. **Blood Frenzy**: every mob within 48 blocks of the player looked at hunts them for 30 s; mobs that cannot attack are driven at them by the bloodbending and ram them. **Moon Call**: a summoned full moon in that world's sky (5 minutes, drawn for every player) counts as full moon for all water benders; using it again sends it away for free. **Phoenix Dive**: the avatar's camera rides a phoenix they steer by looking (their body stands still with 80 % less damage); it explodes where it strikes, on a second press, or at its range: fire ball, a pillar of fire from the sky, a crater with flames. **Comet Fall**: the target is fixed when used; after the cutscene a 50-block meteor falls 5 s from 180 blocks up, burning, then a crater 22 blocks wide ringed by fire, heavy damage within 40 blocks, and for 5 minutes the comet empowers every fire bender in that world (noon variants, +15 % fire damage) and burns in its sky. **Sky Splitter**: an instant colossal bolt where the avatar looks (150 blocks), through shields, with a crater, thunder and flashes. **Titan Wall**: a wall 40 wide and 200 tall rises 3 blocks in front (4 s, the avatar cannot be hurt), stands 1 s, topples forward and lands flat on everything in its footprint (60 damage, plants and trees flattened); whoever is in the footprint before it lands is held inside it, edge included. **Earthen Moon**: for 25 s the avatar tears real ground blocks up into a ball 50 across, 60 blocks above them, sweeping nearby creatures into it; then it is hurled at where they look: 70 damage to those under it, 80 to those carried, up to 30 within 45 blocks, 200 durability off all worn gear, a crater 22 wide.
110. **Avatar State looks** (request round 4). The glowing eyes are drawn in three emissive, additive layers, as if through a shader: the eye pixels themselves (now white-hot with a blue rim), a soft blue-white bloom halo around each eye, and a thin horizontal lens streak through it, breathing slowly. For the **first 20 s** of the state (`avatar.introTicks`) the avatar is lifted and floats (arms spread, `avatar/state_float`) inside a great bubble of air, with a ring of water circling on a steep slant, a ring of fire round the waist and rocks tumbling around them, as in the classic picture (reference image 19); using a state move ends the float early.
111. **Endless Avatar State for testing** (request round 5). `/bending creative avatarstate <true|false> [targets]` (permission level 2, avatars only) is a third testing switch (`TestModes.ENDLESS_AVATAR_STATE`, kept in the bender stats like the other two). Switched on, the state starts at once (with its usual opening, but without using up the 5-day cooldown) and never ends: it is pushed back before it runs out, and started again after a death or relog. Its power budget is never spent, and there is no cooldown, no stamina cost and no burn-out of any kind (state power, bloodbending, the effect is removed if anything adds it). Switched off, the state ends normally. `/bending debug avatarstate stop` alone does not end it while the switch is on (it starts again the next tick).
112. **Avatar State looks, redone** (request round 5, replaces parts of decision 110). The owner saw the round 4 eyes as "blue glasses". Cause: the eyes render type adds colour and ignores alpha, so the halo texture's faint pixels added their full blue and drew hard-edged discs, with a lens streak like a frame. Now every eye texture is premultiplied: the eye pixels are white-hot with a blue tint at their ends, the skin just above and below gets a faint blue light, and in front of each eye three gaussian blooms that fade to nothing (a white heart 3.6×1.8 px, a blue glow 6.5×3.4 px, a faint haze 10×5.5 px), breathing slowly, as in the shader picture (reference image 18). The streak is gone. **The opening** no longer lifts the avatar or holds them hovering (that was the freeze): for its 20 s the four elements are only drawn around them while they move and bend freely, and the `avatar/state_float` animation is removed. In the avatar's own first-person view there is no bubble of air (it covered the whole view); the water ring is only gently tilted and the rings and rocks circle wide (3.2-4.3 blocks) and low, below eye height, so they frame the bottom of the screen. Other players still see the full picture. **During the rest of the state** nothing circles the avatar any more: the four element orbs and the ring of light at the waist are removed; the glowing eyes, the rising blue sparks and the hum remain.
113. **Blender for the giant models and the cutscenes** (request round 6). The owner found the cutscenes weak and the Earthen Moon and the tsunami badly modelled, and asked for Blender. Blender runs here as a Python module (`bpy` 5.2.3 from PyPI; blender.org is blocked), headless with Cycles. The scripts in `tools/blender/` model in Blender, save the scenes as `.blend` files (`tools/blender/blend/`, for opening in Blender), render preview pictures and storyboards (`tools/blender/previews/`), and export what the mod reads: `.abm` animated meshes, `.abv` block shapes and cutscene JSON (formats in NOTES §4.16b). No library is added to the mod: small client loaders read these files and fall back to the old look if one cannot be read. **Tsunami**: a breaking wall of water swept along a cross-section through nine shape keys (a swelling mountain of water, a steep wall, the crest pitching forward, an open barrel, the lip plunging), the middle running ahead of ends that sink into the sea and curl later, an undulating crest, surface swells and ripples that stick to the water, foam on crest and lip, foam streaks down the face and a roll of whitewater along the foot (vertex colours, the game's water texture on top). Its default width goes from 120 to **300** blocks: at 120 wide and 200 high it read as a narrow tower, not a wave. **Earthen Moon**: the owner originally asked for a ball of real blocks, so it is now built from blocks. In Blender it is a lumpy sphere with boulders and slabs of torn ground jutting out and craters punched in, turned into 59 088 one-block cells (7 613 on the surface) with a build order (it grows from its heart outwards, unevenly, as the blocks fly in) and smooth material regions. In the game every block wears the textures of the blocks really torn from the ground there (the server syncs the six kinds torn up most and how many; grass keeps its green top and the biome's tint; with mobGriefing off the ground is only looked at), loose blocks circle it while it grows, and only faces between a block and air that face the camera are drawn. **Cutscenes**: each is a Blender scene at 20 frames per second with stand-ins that move on the game's timing (avatar, tornado, air streams, comet star, wall of 8-block stones), shot with keyframed camera rigs and timeline markers as cuts, and exported per tick. The player plays them with cuts, shots that follow the avatar or stay put, roll, field of view, an extra shake track, props, and a glide back into the player's own view over the last ticks (no hard cut back). Sky Maelstrom, Gale Cannon and Comet Fall are reshot (framed and checked in storyboards), and **Titan Wall** gets one (rock bursting up, the whole wall from far to the side, straight up its face from the avatar's feet, high behind as it topples and slams down); the avatar stays put until the wall lands. Comet Fall's comet now appears where the cutscene shows the star calling it: 170 blocks above the avatar, 45 ahead and 8 to the right (`spawnAhead`, `spawnSide`, `spawnHeight`), instead of 180 above and 60 behind the target.
114. **The Phoenix Dive camera keeps the player as the camera entity** (request round 7: the owner could not steer the phoenix). The client used to put its camera on the bird with `setCameraEntity`; in 26.3 `LocalPlayer` only sends its position and rotation while it is the camera entity, so the server never saw the player turn and the bird flew straight on. Now the player stays the camera entity and `CameraMixin` only places the camera on the bird (at its head in first person, 7 blocks behind and a little above it in third person), looking where the player looks. Turning the mouse turns the player, the server steers the bird towards that look as before (`turnRate`), so the view leads and the bird follows. The hand is hidden and the bird itself is not drawn in first person while flying it. Rule for later: never move the camera by switching the camera entity; place it in `CameraMixin`.
115. **Request round 8: the big update.** The owner's longest list yet, after playing the mod. Each answer, in the order of the request:
    - **Water sources**: outside dry biomes (deserts, badlands, the Nether) water is drawn out of the air within reach, through walls; in dry places only real water, plants or a waterskin count (`WaterSources`).
    - **Cooked meat**: an animal killed by fire bending drops its meat cooked.
    - **Ocean's Wrath** rises about ten blocks in front of the avatar, 200 high and 130 wide. **Blood Frenzy** reaches 128 blocks and turns every creature, the Ender Dragon, the Wither and the Warden included, on the victim (each has its own targeting hook).
    - **The Avatar State's power**: each state has three powers (one per giant move); once spent the avatar burns out for 40 s, and leaving the state ends that burn-out. The sub-bending moves (Blood Frenzy, Moon Call, Sky Splitter) cost no power but have long cooldowns (Moon Call's starts when the moon is sent away).
    - **Full potential**: a giant move needs its element's *full potential*, learned once per element: air in the air temple's sanctuary (read every air Avatar's plaque: the statues wake, everyone in the room blacks out, the avatar knows), fire from Roku's spirit in a Fire Temple's upper floor at sunset, earth from Kyoshi's spirit by her statue on Kyoshi Island at midnight, water from Tui and La on the first visit. Only avatars see the spirits (the server sends the entity only to them). Creative: `/bending creative fullpotential`.
    - **Avatar lightning** comes from Iroh like anyone's, once the avatar has at least two fire abilities and has defeated ten Fire Nation soldiers (both counted on the server).
    - **The skill tree** shows the sub-bending and full-potential moves as information pages only (they are not bought with exp).
    - **Full-power alerts** (a toast and a sound when the full moon or high noon empowers your bending; the slots glow), the **blue fire notice** with a permanent opt-out (and the achievement *Ungrateful with a Blessing*), three new achievements.
    - **The hotbar**: after choosing an element the player picks a scheme: *keys* (number keys 1-7 cast abilities, click abilities need an empty hand; the mouse wheel scrolls the item hotbar, drawn on the left with the vanilla texture) or the old *scroll* scheme. Every key is a real vanilla key mapping (Options → Controls).
    - **Inferno Blast at noon** starts narrow and spreads into a huge cone, drains the whole stamina bar at once and can still be held for its full 10 s.
    - **Air Scooter** drives with momentum: acceleration, a sprint boost, braking and reversing, carving turns that tighten at low speed, wall rides, water skimming and a speed-dependent field of view (all in `abilities.air.air_scooter`).
    - **Water 8 is Water Cannon**, a held beam. **Beam clashes**: two opposing beams (Gale Cannon, Inferno Blast, Water Cannon) that meet lock both benders in place in a side view; mashing the jump key pushes the meeting point, the beams' lengths follow live, and the winner's beam obliterates the loser (`combat/Beams`, `BeamClash`; `/bending creative clash` practises against a dummy).
    - **Water Whip** leaves from the casting hand; under the full moon it becomes two **tentacles** with a four-hit combo animated in Blender (`tools/blender/build_tentacle_combo.py`).
    - **Craters** of the giant impacts are carved at once with a natural shape (wobbling rim, rough floor, rubble lining, an ejecta ring, flying debris); Phoenix Dive and Comet Fall hit much harder and wider; the phoenix is flown from behind, further out, and its sky beam stays longer.
    - **Comet Fall** draws a Blender rock with molten cracks and a flame mantle instead of the ring shell. **Earthen Moon** forms in 10 s instead of 25, tears up far more blocks a tick, and is shot as a Blender cutscene.
    - **Moon Call** no longer uses the ring shell: the summoned moon is a crater-covered disc that swells far too big, slowly turns, beats like a heart (heard by the whole world), cracks red and bleeds a red halo; the vanilla moon disappears meanwhile, the night is lit (the lightmap's sky factor is raised), the night fog turns red and water leaps towards it.
    - **Blender props in Minecraft style** (the owner asked for that): the sanctuary doors and the glider are box models with pixel-art textures. The **statues** are Minecraft-style box models too: voxelising them into blocks at one block per cell looked crude, so each statue is a mesh drawn by a statue block (indestructible) on a pedestal, with invisible indestructible blocks for its body. Their glow masks (the air statues' eyes, Roku's gem) are drawn with the emissive render type.
    - **The sanctuary doors** (8 wide, 12 high) open only to airbending (any airbending effect in front of them) or a right click from inside, swing open as meshes and shut after 10 s unless someone stands in the doorway; the doorway is filled with invisible barrier blocks that turn passable while open. The sanctuary's shell is indestructible.
    - **Structures**: an air temple on a mountain with its Air Nomad village, the holy cave and the sanctuary; a second Fire Temple structure with an upper floor and Roku's statue (in the same structure set as the plain temple, weighted 7 to 3, so 30 % of temples have it); Kyoshi Island (a new `sea` placement mode: the island sits at sea level and the sea under it is filled down to the floor); a rare wrecked Fire Nation ship (a `seabed` mode: on the sea floor, water allowed) with a treasure room whose chests hold vanilla exploration maps to the mod's structures (one structure tag per destination).
    - **NPCs**: peaceful Air Nomads (airbenders) and neutral Kyoshi Warriors (no bending: they fight with an iron blade as their war fan, through vanilla's melee goal), both standing together when one is attacked, like the Water Tribe (the peaceful behaviour is now shared by every peaceful kind); new detailed fire NPC skins.
    - **The benders' blessing**: every NPC bender turns aside 80 % of a player's non-bending damage, the bosses 85 % (a damage reducer that lets bending damage through untouched). The necklace is only drawn when made visible (`/bending blessing`); players can only get it by command and carried it protects them the same way.
    - **Bosses**: Hama and Iroh get a boss bar while they fight and a second wind (Speed and Resistance, a line and a burst) below half health.
    - **Fire Nation raids**: a soldier defeated by bending drops the revenge potion 5 % of the time; drunk among Air Nomads or Kyoshi Warriors it calls three waves of soldiers with a boss bar, the defenders fight back, and every player who stood with them gets bending exp and maps to Hama's village, Iroh's tea camp and the other sanctuary (an air temple after a Kyoshi Island raid and the other way round). Raids are not saved across restarts.
    - **Seismic sense** (earth passive): tap sneak and hold it again; while held, every creature standing on the ground within 32 blocks is outlined in green with its name for the bender alone, under a sweeping green ring. The server decides who can be felt; crouch + the up arrow opens the list of players and creature kinds to show or hide, stored with the player.
    - **Puppet Master on mobs**: the possessed creature is drawn every frame at the bloodbender's own interpolated position, turn and stride (no delay or slide), shows its own arm in first person (humanoid models) or no bare hand, picks nothing up and drops nothing when released. Commands stay tied to the bloodbender's own account (possession never moves permissions).
    - **The wind staff** is held while gliding: both arms raise the Minecraft-style glider over the head.
    - **Impact sounds**: five generated heavy impact layers (air, fire, water, earth, lightning) under every strong hit.
    - **Icons** are 32x32 with livelier colours; water symbols turn dark blue while the full moon empowers them.
116. **Request round 9: bigger impacts and four fixes.**
    - **Craters**: Comet Fall's and Earthen Moon's craters are three times as wide as the rock itself (`craterScale` 3: radius 75 for the 50-block rocks), not a fixed radius. Phoenix Dive's crater grows from radius 13 to 45 and its blast from 16 to 36: the owner asked for "at least ten times as big", read as ten times the area it covers (radius about ×3.3); ten times the radius (130) would carve some 2.5 million blocks at once and stall the server. All three crack the ground with fissures running out of the rim (`world.craters.fissure*`).
    - **Quakes**: after these impacts `Cinematics.quake` shakes everyone around violently and keeps shaking with weaker aftershocks and a deep rumble (`quakeStrength`, `quakeTicks`, `aftershocks`, `aftershockGap`); the client allows stronger combined shakes.
    - **Earthen Moon's cutscene** never played: the client only registers the cutscene ids it lists, and `earthen_moon` was missing from that list. Now it plays.
    - **The phoenix** was hidden for its flyer whenever their camera setting was first person, but since round 8 the camera always sits behind the bird; now the bird is always drawn.
    - **Possessing a mob**: in first person the bloodbender no longer sees the creature they control (its head was around the camera); in third person it shows as before.
    - **Moon Call turns night**: called by day, the world's clock sweeps forward to midnight over three seconds (the 26.3 world-clock API, `clockManager().addTicks`), so the sun races down as the moon rises.
117. **The trailer (Blender).** The owner asked for a cinematic trailer made in Blender, using the character models they added to the repository (Aang, Katara, Toph, Zuko, Azula as Blockbench glTF files). It lives in `trailer/`, apart from the mod, and is generated entirely by scripts (`trailer/blender/build_trailer.py` makes the `.blend`, `trailer/audio/make_audio.py` the sound).
    - **Characters**: the glTF cuboids are straightened (the head and arms were exported slightly posed) and put on one clean armature each, bones pointing up with no roll, so a pose reads as Minecraft-style pitch, yaw and side angles. Rigid limbs, eased keys: clean but still Minecraft.
    - **Blocks**: new original 16×16 textures in the Minecraft style (`trailer/blender/tex.py`), never the game's. The effects use the mod's own textures and particle sprites, shaped like the mod draws them (box-model balls, rings, crescents, spikes, boulders).
    - **Look**: EEVEE, as a "shader pack": a low warm sun with soft shadows, a haze volume for light shafts, corner ambient occlusion baked into the voxel mesh, waving leaves and grass (geometry nodes), translucent leaves, reflective water, bloom, a per-mood tint and vignette in the compositor.
    - **Particles** are closed-form functions of a *story clock* (an empty's X position), not simulations: any frame renders on its own, and slow motion is just the clock slowing down. Aang's awakening runs on real time while the world is frozen.
    - **Speed**: rendered here without a graphics card (software OpenGL), so the world is split into 24-block chunks; each shot keys full detail only near its cameras and cheap stand-ins (canopy boxes, coarse ground) further out. The saved file is set up for a 1080p render with more samples on a real GPU.
    - **Sound**: an original synthesized score (pentatonic plucks, taiko, flute, pads, choir) following the trailer's moods, sound effects for every move, and forest ambience, placed from the story's event times (`trailer/out/cues.json`).
118. **Request round 10 ("Fixes 3"): the oasis riddle, the sanctuary door cutscene, cutscene invulnerability, rock armour and ice.**
    - **The spirit oasis is underground** now. The palace template is 12 layers deeper (its ground layer 13): under the hall lies a domed cavern (radius 9.5, 13 high under its flat top) with the old island, pond, lilies, lamps and Tui and La. The hall's floor has a round **window of moon ice** (a new indestructible translucent block) over it, so the oasis glows up through the floor and the moon's light falls down to it; the oasis' own rules (meditating on the island, the moon blessing by looking at it) did not change.
    - **The riddle**: the way down starts at a **shrine** against the hall's west wall (white spirit oasis stone). Its doorway (3 x 3) is closed by the **moon seal** (carved ice, indestructible; one key block keeps its state). Four **moon dials** beside it each show one of the moon's eight faces; a right click turns a dial on (sneak: back). Read left to right they must show the moon *waking from her first light to her full face* (`world.oasis.solution` = waxing crescent, first quarter, waxing gibbous, full). The riddle is carved over the seal (a click on the seal shows it), with the hint that the moon's light is born on her right side, so waxing and waning moons can be told apart. A knowledge puzzle fits the place (the oasis is the Moon's) better than a switch maze, and it is solved on the server from the blocks themselves, so it works in every palace with any number of players.
    - **Solved**, the seal melts (mist, meltwater, ice shards, a rising chord); it closes again after `sealOpenTicks` (30 s) once nobody stands in or by the doorway, and the dials are turned to random faces (never the answer), so everyone who comes later solves it again. From inside a click opens it, so nobody is ever shut in.
    - **The tunnel**: behind the seal a stair runs down west under the shrine and the wing, turns south down to the cavern's depth, and a level tunnel runs east into the cavern (about 30 blocks of walking, soul lanterns). The shrine, the tunnel and the cavern are wrapped in indestructible spirit oasis stone, so the riddle cannot be dug round. `gen_structures.check_oasis` walks it: through the open seal the hall reaches the island, with the seal shut nothing in the hall reaches the tunnel, and every cell of the way is wrapped in sacred blocks; the CI world test solves the riddle on a placed palace.
    - **The sanctuary doors' cutscene** (`world/sanctuary/DoorCutscene`): from outside only an airbending *player* opens the doors now: starting any air ability while looking at the closed doors (within 14 blocks), or one of their airbending effects reaching the space in front of the doors. The player steps to the spot 5 blocks in front of the middle of the doorway, faces it and is held still; the camera (`cutscene/sanctuary_door.json`, shot in Blender with the real door model) shows them sink into a stance and blast a beam of air from each hand into the mouths of the two great bronze horns on the doors (`air/door_blast`), the wind running up through both horns round the emblem (the horn paths come from the door model, `models/mesh/sanctuary_door_horns.json`), the iron clasp at the top springing in a burst of air while the blue swirls flash, and the doors swinging in. Everyone around sees the beams and the wind. One cutscene per door at a time; Air Nomads no longer open the doors (an NPC cannot watch a cutscene). What the player was bending ends when the cutscene starts: the bend goes into the doors.
    - **Cutscene invulnerability** (`combat/CutsceneGuard`): from the moment a cutscene starts on a player's screen until it ends, every hit on them is cancelled (only damage that ignores invulnerability, the void and `/kill`, still lands), bending knockback cannot move them, and no ability can pick them as its target, freeze them or possess them. It covers every cutscene (Sky Maelstrom, Gale Cannon, Comet Fall, Titan Wall, Earthen Moon, the sanctuary doors) and the blackout after the air trial. The beam clash's side view is not a cutscene (it is a fight) and is not covered.
    - **Stone Armor remodelled in Blender** (`tools/blender/build_shells.py`): the vanilla armour boxes gave a smooth suit. Now each body part has its own mesh of hewn rock: a dark underlayer of broken stone under chunky plates (each the convex hull of a jittered, knocked-off box with its faces broken into slanted facets), chips and pebbles stuck in them, a pauldron with a jutting stone, banded arms and legs, knee boulders, heavy boots, a helmet with a crest and an eye slit. Flat-shaded facets in earthy browns and greys over a pixel grain texture (a cracked one once the armour wears). The meshes sit on the wearer's model parts, so they follow every animation, and over 16 ticks the rock climbs up the body from the feet to the crown when the armour forms (nine mesh frames; the client notes when each creature's armour appeared). If the meshes cannot be read the old look is drawn.
    - **Deep Freeze remodelled in Blender**: a faceted, slightly tapering block of ice with lumps frozen onto it, clusters of hexagonal crystals growing out of its top and upper corners and frost shards spreading over the ground round its foot. Two variants built in the proportions they are drawn at, so crystals are not stretched: tall for people, a block for animals and the full-moon group. It grows out of the ground over 6 ticks. It is see-through, so its triangles are drawn far to near from the camera every frame (`MeshAsset.submitSorted`) to blend right from every side.
119. **Request round 11 ("Fixes 4"): elite mode for air, water, fire and earth.**
    - **What it is** (`ability/elite/EliteMode`): a short power-up of the four elements; the Avatar has the Avatar State instead and no elite mode. It is earned in a fight, not timed: `elite.damageThreshold` (60) *bending* damage (through `BendingDamage`, so sword hits do not count) within `elite.windowTicks` (30 s) fills the meter; old damage leaves the window, so the meter drains when the bender stops. A full meter stays ready for `readyTicks` (1 min) and the **elite key** (V, a player decision: the owner wanted a mode you "activate") enters it in fighting mode, for `durationTicks` (2 min; the owner gave no time). Leaving it any way (V again, the time, death, logging out, starting a Fair Duel) starts the `cooldownTicks` wait (10 min, as asked); its end is a bender stat, so a relog does not skip it. NPC benders have no elite mode: it is a player's mode with a cutscene and a hotbar.
    - **State and sync**: the server keeps who is elite; clients see it through the public visual `elite.active` (element number + 1, + 100 during the entry), so everyone draws the aura and the entry; the bender's own HUD reads the timers `elite.timer`, `elite.ready` and `elite.cooldown` from the cooldown sync and the meter from the bender stat `elite.meter` (synced in 5 % steps).
    - **The elite hotbar** (`client/hud/EliteHud`): it replaces the bending bar while elite (the sub-bending bar stays): a dark frame with a light running round it and sparks in the element's colours, an "ELITE <element>" banner, the elite mark on every slot, icons, cooldowns, keys and a time bar. The server maps the client's slot index to the elite move (`EliteMode.slotAbility`), so the normal hotbar layout is untouched. Elite moves are catalogued with number 0 (`Abilities.ELITE`, not in the skill tree) and only start while the bender's elite hotbar is up.
    - **The entries** (`EliteEntry`): each element's entry is a Blender cutscene (`cutscene/elite_<element>.json`) with a full-body animation (`elite/<element>_enter`), effects everyone sees (`elite.enter`), build-up and climax sounds; the climax pushes everyone near away and shakes their screen. The bender is held still and protected by `CutsceneGuard`. Meanwhile two of ten **phrases** per element (picked at random) type themselves out above the hotbar, only on the bender's screen.
    - **Silhouette impact frames** (`client/fx/Silhouette`, `SilhouetteLayer`): as the owner described them, the whole picture goes black except the bender, the blast and the target, drawn white. The light map is turned to black (LightmapExtractorMixin), the fog and so the clear colour to black (FogRendererMixin), the sky is not drawn (SkyRendererMixin), and the two creatures are drawn again in pure unlit white (`RenderTypes.eyes` with a white texture) by a layer every creature's renderer gets. Effects drawn fully lit (the blasts) stay bright. It lasts `impactFrames` ticks, then the light map is rebuilt at once. Used by Hand Cannon, Undertow Strike and Crushing Walls; the owner asked for none on Sky Lance.
    - **Two-person cutscenes**: Hand Cannon and Undertow Strike play one cutscene on both the bender's and a player target's screens (`EliteAbility.sharedCutscene`), and both are protected by `CutsceneGuard`. The blow itself lands during the cutscene: the target's protection is lifted for that one hit (it goes through every defence) and its knockback, then put back.
    - **Water**: Tide Bubble (toggle; durability 60 that every blow and push wears; the bender's other abilities make it collapse quietly; switching it off bursts it outwards), Ring Tide (an expanding ring that hits each creature once, carrying it outwards), Glacier Path (ice spikes stepping out along the look, growing; the first creature reached gets a big spike: damage, launch and `Freezes.freeze`), Hailstorm (a cloud over the aimed spot, a hit chance per creature per tick under open sky).
    - **Air**: Sky Lance (5 s cooldown as asked, 9 damage, light shake, no impact frames), Hand Cannon (teleport behind, both held, 24 damage that pierces, heavy shake and impact frames, then burn-out and slowness: "a lot of damage, that's why the user will be burned out"), Tempest Wall (a charge, standing still; a box 80 wide, 50 long and 20 high ahead for 3 s, damage every tick and a push along it plus a pull back to the middle, so getting out is hard), Undertow Strike (the target is moved along the pull line to the bender, then punched with 18 damage: less than Hand Cannon, with a shorter burn-out).
    - **Fire**: only Fire Geyser, as the owner asked (5.5 s cooldown: a rumble, then a column of fire 9 high for 2 s; blue for blue fire).
    - **Earth**: Boulder Storm (four of the normal boulders; a tap throws the one nearest the crosshair, a hold of `volleyHoldTicks` throws all), Earth Spikes (one big spike and a ring of small ones, 2.5 s cooldown), Crushing Walls (two walls rise either side of the look and slam together; 20 damage between them, impact frames), and the Fair Duel.
    - **The Fair Duel** (`world/arena/DuelArenas`): the platform is `size` x `size` (40) of a new block, duel stone, one thick, `height` (30) over the highest ground under it. The stone's collision exists only for the two fighters (visual `earth.duel`), so anyone else falls through, as asked. The rise and the countdown (3, 2, 1, FIGHT, over `countdownTicks`) hold both still while eating, the hotbar and the inventory still work, and protect them. In the fight only the two can hurt each other; ender pearls and chorus fruit do nothing for them; leaving the platform's space any way puts the fighter back on their spot, so jumping off, flying off or a pearl stasis cannot save anyone; the stone is unbreakable. The bender is taken out of elite mode at the start ("the user will get his original hotbar back"). When one dies (or after `maxTicks`, 5 min; `npcMaxTicks` when neither is a player) the platform sinks back down with whoever is left. The blocks are temporary blocks (gone after a crash); the rising and sinking platform is drawn by the clients, the real blocks only exist at the top.
    - **Test commands**: `/bending creative elite true|false|ready [players]`: endless elite mode (in at once; no meter, time limit or cooldown; V still goes in and out), back to normal, or the meter full now.
120. **Request round 12 ("Fixes 5"): elite mode made a last resort, the smooth duel, block spikes, cinematic air cutscenes, heavy sounds.**
    - **Why the duel bobbed**: the rise drove each player by velocity towards the planned point, computed from the server's idea of where they were; that is always a moment old, so the correction overshot every tick and they bounced up and down the whole way. Now the server sends each player fighter the eased path (`elite.duel_lift`) and their own client sets their velocity each tick from where it knows they are (no lag, so no overshoot); non-players are set on the same path by the server. At the top the server puts them on their spots as before (a no-op when the client did its job), and on the way down it only corrects someone far off the path. This keeps the server deciding everything (the path, the spots, the rules); the client only follows a path it was given, like a cutscene camera.
    - **One platform material**: the rising and sinking platform is drawn as real blocks (`BlockCubes`) of the duel stone itself on the arena's grid, with the same easing the fighters ride, and holds a moment at the top so the real blocks are there before it goes. The duel stone's texture is the grey-brown rock of the earth moves (the look the rising platform had), as the owner asked.
    - **Elite mode across a duel**: `EliteMode.suspend` puts it aside at the duel's start (moves end, normal hotbar, the time left kept, no cooldown) and `resume` gives it back when the platform is back on the ground; dying (losing) or logging out drops it and starts the cooldown. Round 11's choice (the duel ends elite mode) was the opposite of what the owner wanted.
    - **Block-built shapes** (`client/render/BlockShapes`, `BlockCubes`): for a Minecraft look the elite earth and ice moves are drawn as real blocks wearing their block models' own sprites and tints (the Earthen Moon's technique, made reusable): spikes in six families with per-seed height, taper, tip and turn (square, diamond, rough round, leaning shard with bridging so it never hangs by a corner, twin peaks, a spire with little spires), lumpy boulders, walls with broken tops and slabs; each cell knows its open faces. Material bands by height from the ground's block (`BlockCubes.layers`: grass gives dirt, coarse dirt and stone; sand gives sandstone; and so on; ice moves use packed and blue ice). They are drawn, not placed, so they cannot grief or get stuck, and every client sees the same shape from the burst's seed. Round 11's Blender spike meshes were removed. Crushing Walls snap to the nearest compass direction (on the server too) so the walls sit on the grid.
    - **Earth entry**: eleven block spikes lean in (each tilted about the tangent so its tip ends over the head) and close the bender in, fourteen block boulders land on the cone, it trembles, and at the climax every piece flies away as a rigid body (outwards, up, spinning, shrinking). All random numbers are drawn before any piece is skipped, so shapes never change mid-scene.
    - **Fire entry**: fourteen tongues of flame balls curling out of the feet in a widening spiral (radius growing with height) and a ring of fire running out over the ground; the climax flings them outwards.
    - **Tempest Wall**: a fan from the fists: `startWidth` at the hands, full `width` from `spreadDistance` on, its front out to `length` over `growTicks` (eased); the server's hit test uses the same fan and front, so only what the wind has reached hurts.
    - **The air cutscenes** (`elite_hand_cannon` 96 ticks, `elite_undertow` 90): the owner wanted to see what happens and to feel the damage, so each got a slow-motion close-up and a second beat. Slow motion is acted out (slow poses, the wind gathering slowly, the target crawling, slowed effects, a deep slowed whoom and a heartbeat): the game cannot slow time for two players without slowing the server for everyone. Hand Cannon: arrive, lay the palm (event `palm`), slow motion while the wind is crushed under it, the blast into the back (`blast`, first silhouette impact frames), the wind out of the chest seen from the front (`exit`, second impact frames, and the blow lands), the launch followed by the camera. Undertow: reach, the wind seizes the far target (`grab`), the rip (`pull`) to `slowGap` short, the crawl over `slowTicks` while wind coils round the fist, the punch (`punch`).
    - **The last-resort feel**: the owner said the elite moves felt like normal moves, water most of all. The Avatar State's giant moves feel big through scale, weather, shakes, impact flashes and heavy sound; elite moves got the same tools at a smaller size, and their numbers went up but stay well under the giant moves. Water: a bigger living Tide Bubble whose burst is a dome, a column and a ring wave (10 blocks, impact frames); Ring Tide a 6-7 block wall to 24 blocks; Glacier Path's colossal 12-block spire with a crown; Hailstorm a spiral storm with lightning and giant ice spears. Air: the Sky Lance's sky opens first. Fire: the geyser's cracks, 14-block column and lava bombs. Earth: block spikes, walls and bigger boulders. Everyone sees an elite bender's eyes blaze in the element's colours (the Avatar State's eye layer with element blooms) and an orbiting aura; the bender's own screen edges pulse in the element's colour like a heartbeat.
    - **Sounds**: the synthesized elite sounds are rebuilt around a shared impact stack (transient snap, crack, body thump, sub-bass drop, low rumble, optional debris) in a big room, glued with soft clipping (about 6 dB louder at the same low end), with risers into the blows. 29 elite cues layer real vanilla impacts under the cores (warden sonic boom, thunder, explosions, heavy mace smash, heavy splashes, ravager roar, beacon and conduit, heartbeat), the way the giant moves' cues already do.
121. **Request round 13 ("Fixes 5", second list): elite mode removed, Fire Bow, the worn glider, the real tsunami, the Spirit World rebuilt, real bosses, and many fixes.**
    - **Elite mode removed entirely** (the owner was not happy with it): the meter, the V key, the hotbar, the entries, all 13 moves, the Fair Duel and its sky arena, the commands, sounds, art and config are gone; the code went back to how it was before round 11 where elite mode had changed it. Tailwind is removed from air the same way (its slot 9 avatar option too).
    - **Fire Bow** (`ability/fire/FireBow`, replaces Rising Slash in fire slot 5; a save's `fire.rising_slash` moves over through `Abilities.current`): a toggle. The bow and the arrow are animated flame meshes made in Blender (`tools/blender/build_fire_bow.py`): a recurve whose limbs sweep back and curl forward, with tongues of fire flowing off them towards the tips and a flare of three flame horns at each tip; the arrow a white-hot shaft, a leaf head and rippling flame vanes; drawn see-through and again as glow, orange or blue. The bow sits across the left fist (`FireBowLayer`), the string is pulled by the right fist, a new arrow grows in the right palm while reloading (`FireBowVisuals`). The animations aim the arms where the bender looks (new `aim_arms` option of the pose layer) and stand the archer side-on, so the drawing hand comes back to the shoulder. Charge `minChargeTicks`..`maxChargeTicks` scales range (26-60) and damage (5-13). The beam is a straight ray (clipped at the first block), hurting every creature along it once (it pierces them) and setting them alight; it never lights blocks; it lingers `lingerTicks` while it burns away. The reload (`reloadTicks` 80) is the only limit between shots; the cooldown starts when the bow is put away. Toggles that take a held right click tell the gameplay test and animtest how long to hold it (`ActiveAbility.pressHoldTicks`).
    - **Wind staff, worn** (`WindStaffItem`): a chest-slot equippable with the glider component and no asset, so nothing shows; a second jump in the air opens it (vanilla's glide start). Boosts go through their own packet (`GlideBoost`), in and out of fighting mode: a tap (`boostCooldownTicks` 40) or the charged boost from a meter (`chargedBoostMin`..`Max`, `chargedCooldownTicks` 140), with separate cooldowns synced to the owner. The new glider is a Blender model (`tools/blender/build_glider.py`): fan wings on ribs with scalloped trailing edges, a V tail, a staff with caps and grips, an unfold animation and a rippling loop; the old box glider is gone. Cinematic flight (`client/air/GliderFlight`): a chase camera in third person (pulls back with speed, swings after turns on a spring, never through walls), the view banks into turns and widens with speed, a charged boost kicks and shakes it; contrails off the wing tips and air rushing past when fast.
    - **Ocean's Wrath, the real tsunami** (`TsunamiEntity`): 130 high, 520 wide, the Blender model's back body three times longer; no storm and no lightning any more. It keeps the level it rose at. It is 33 columns across, each measured every tick on both sides from the ground (no extra syncing): a column whose ground ahead rises `wallHeight` (40) above its level sinks over `sinkTicks`; lower rising ground makes the water slam into it and spray over (`water.tsunami_slam`, sized by how much water stands above it); where the ground falls away the model's foot is stretched down into the gap (`MeshAsset.submitWarped`). Creatures under its surface are pulled in and tumbled in loops for up to `holdTicks`, hurt every `hitInterval`, then thrown out and left alone for `releaseTicks`; carried creatures that collide both take damage, and debris hitting them too. Things sticking out of the ground ahead (trees, plants, fences, soft blocks) are torn away and some carried as `TsunamiDebris` (drawn as their real block, tumbling). Inside it (`client/water/TsunamiView`): murky fog of a few blocks, a dark vignette, silt and bubbles, a lurching view and a chaotic underwater roar.
    - **Stomp Burst** (charge): cracks run out over the ground (`GroundCracks`) and an opaque white dust (a `DustCloud` in stomp mode) sprays out of them for 3.5 s, stunning and hurting everyone in it every `hitEvery`; any restraint now stops mob AI and blocks player interaction. **Vortex Beam**: the mouse wheel pushes the catch away or pulls it closer along the beam (new `SCROLL_UP` / `SCROLL_DOWN` inputs; the wheel is the beam's while it holds something). **Waterskin**: worn or held, it supplies every water ability in dry places and never empties. **Gale Cannon**: a new cutscene of all the air being dragged into the hands (streams spiralling in, collapsing rings, a knot growing in the hands, seen by everyone), then two seconds to aim while the shaking builds, and it fires itself. **Avatar State**: the four eye pixels glow like neon (three additive glows shaped like the 2 x 1 eye, falling off from its edge, with a hum and flicker); the sparks round the body are replaced by a faint additive glow in the main element's colour; a cinematic entrance (a cutscene, the eyes igniting, light gathering, a rising shake for everyone near, then the burst with a column of light and impact frames). **Titan Wall** 80 wide and 130 high. **Phoenix Dive** a much bigger explosion with a camera that lingers on it. **Inferno Blast (Noon)** takes the stamina when let go. **Wind Sphere** see-through, rings show it. **Scroll scheme**: bending comes first, whatever is in either hand. **Fire burns**: bending fire burns for `fire.igniteScale` (0.35) of its seconds, at most `igniteMaxSeconds` (3).
    - **Spirit World rebuilt**: its own blocks (spirit wood, leaves, bell flowers, vines, crystal lanterns, carved bricks; original pixel art), a 61-wide island with a deep pond, a waterfall off the edge, a giant tree, a gate and floating islets; an older island in a saved world is cleared and rebuilt once (`island_version`). Spirit water holds you up and lets you climb out over the bank. Tui and La answer a right click on their pond too (their box is also bigger), and a hint says so near the pond.
    - **Bosses** (`npc/BossMoves`): Hama 150 and Iroh 180 health (was 70 and 90), +60 % per extra player fighting them (the share of health kept), and telegraphed attacks of their own, every one with marks on the ground first: Iroh's Dragon's Breath, Lightning Volley and Ring of Fire; Hama's Blood Slam (escape by breaking her line of sight), Ice Field and Whirlpool; the number of targets grows with the players, and the second wind shortens the cooldowns. Their ordinary combat pauses while an attack runs.
