# Progress

Status of every phase from `PLAN.md`. Animations are marked **implemented, not visually verified** and sounds **implemented, not heard** until you confirm them in-game.

## Phase 1 — Project setup, toolchain check, image review, plan

**Done**

- Toolchain verified against Fabric's own 26.3 sources: Minecraft 26.3, Fabric Loader 0.19.5, Loom 1.18-SNAPSHOT, Fabric API 0.164.0+26.3, Java 25, Gradle 9.7.1 wrapper (from the official template), no mappings (26.x is unobfuscated). Details and sources in `PLAN.md` §1.
- Reference images moved to `reference/img-N.jpeg`; `IMAGES.md` describes each one and where it is used.
- `PLAN.md`: architecture, packages, data storage, input/slot model, ability framework, animation system, sound system, water sources, avatar rules, combat rules, config, world systems, structures and Spirit World, NPCs, achievements, phases, decisions.
- Project skeleton: Gradle wrapper, `build.gradle` with split client/common source sets, `fabric.mod.json`, empty mixin configs, common and client entrypoints, mod icon.
- Placeholder asset pipelines:
  - `tools/gen_textures.py` (+ `tools/pixelart.py`): crisp pixel art from supersampled shapes; currently makes the mod icon and the five element symbols.
  - `tools/gen_sounds.py` (+ `tools/synth.py`): numpy/scipy synthesis → Ogg Vorbis (mono, 44.1 kHz, reproducible); currently makes the UI click, UI hover and dialogue blip.
  - `tools/gen_assets_todo.py` rebuilds `ASSETS_TODO.md` from what the generators actually produced plus the list still to come.
- CI: `.github/workflows/build.yml` runs `./gradlew build` on every push and uploads the mod jar as an artifact (Actions tab → run → "avatarbending-jar"). `.github/workflows/inspect.yml` + `tools/ci/inspect.sh` print real 26.3 class signatures on the scratch branch `ci-inspect`, so code is written against the actual API instead of memory.

**Not done / known issues**

- **The development container cannot run `./gradlew build` itself.** Its network policy denies `maven.fabricmc.net`, `piston-meta.mojang.com`, `piston-data.mojang.com`, `libraries.minecraft.net` and `resources.download.minecraft.net`. Builds are verified on GitHub Actions instead (see the build status of each commit). Allowing those hosts in the environment's network settings would make local builds possible and faster.
- Builds on GitHub Actions use your Actions minutes (the repository is private; a cached build takes a few minutes).

**Deviations**

- Gradle wrapper is 9.7.1 (what the official 26.3 example mod ships) rather than the 9.6.0 Fabric API itself uses. Both support Java 25.
- Placeholder PNGs are marked as placeholders in their PNG metadata and in `ASSETS_TODO.md`, not with a visible mark, so they do not look broken in-game. Ogg files are listed in `ASSETS_TODO.md` (the bit-exact encoder settings that make the files reproducible strip the comment tag).

## Phase 2 — Core systems

**Done** (build green on GitHub Actions)

- **Config:** one file `config/avatarbending.json`, generated from the bundled defaults, missing keys filled on load, arrays kept on one line, server values synced to clients, `/bending debug config reload`. Missing keys are reported in the log (tested locally).
- **Per-player data** (Fabric attachments, saved with the player, kept on death): element, blue fire, bending exp, unlocks, avatar slot choices, 7-slot layout, per-player key bindings, learned advantages, sub-elements, avatar-state cooldown, achievement counters. Runtime state (stamina, cooldowns in absolute game time, fighting mode, selected slot) saved too. Public state (element, blue fire, fighting stance, avatar state, toggle visuals) synced to everyone who can see the player.
- **Element selection:** `G` opens the selection screen (only without an element), `/element <targets> <element>` assigns. Fire rolls blue fire (10%, config); `/element` re-rolls. Join message tells new players to press G.
- **Fighting mode:** `R` toggles (needs an element). Number keys 1-7 (per-player bindings) and the mouse wheel select ability slots; Alt + wheel still changes the held item; the vanilla hotbar keys never change the held item while fighting. Right click bends unless the held item has its own use (food, shield, bow ...).
- **Ability framework:** `Ability` / `ActiveAbility` / `AbilityRunner` with tap, hold, charge, toggle and trigger activation; tap vs hold decided on the server (5 ticks); shared checks in a fixed order (element, unlocked, fighting, burn-out, restrained, exclusive toggle, cooldown, stamina, water source, ability check); failure feedback (sound + hint) rate limited; full-moon and noon variants; avatar-state / main-element / blue-fire multipliers; abilities end cleanly on death, logout, respawn, burn-out, stamina loss and leaving fighting mode; NPC benders plug in through the same `Bender` interface.
- **Stamina** (max, regen per second, regen delay, avatar-state regen bonus, all in config), **cooldowns** (absolute game time, survive relog), **bending exp** (award on fire, hit bonus, spam diminishing returns, thresholds per element and per avatar slot, auto-unlock with toast + sound, avatar slot-available toast).
- **Burn-out** status effect (blocks all abilities, start/end sounds heard by everyone nearby) and game rule `avatarbending:do_burn_out` (default true).
- **Armor-ignoring damage:** 7 bending damage types tagged `bypasses_armor`, `bypasses_enchantments`, `no_knockback` (fixed knockback is applied by the mod) and `bypasses_cooldown`; `BendingDamage` helper with defense hooks, Ember Skin ignition rule and fluid knockback compensation. Used by abilities from phase 4 on.
- **Water sources:** range + line of sight or air connection, rain/cold-biome exemption for water benders and water-main avatars only, hook for the waterskin, tag for the spirit-oasis water. Used from phase 7 on.
- **Grounded** (earth passive: no suffocation damage) is already active.
- **Animation framework:** data-driven definitions (`data/avatarbending/bending_animation/`), loaded on the server and synced to clients on join and `/reload`; server sends only (animation, start tick, seed, target); client pose layer blends keyframes over the vanilla pose on every humanoid model (players and future NPCs), only on the bones an animation defines; first-person arm hook; late joiners get running animations; `/bending debug animtest <id>` loops an animation with its sound cues; `/bending debug slowmo <factor|off>` slows the whole game via the tick rate. Two real animations ship: taking a fighting stance (R on) and relaxing (R off), seen by everyone nearby.
- **Sound framework:** `ModSounds` registers whatever `sounds.json` declares; `tools/sound_defs.py` generates `sounds.json`, the cue files and `SOUNDS.md` from one table; server cue playback (positional, heard by everyone nearby, delayed layers); client UI/status/failure sounds; loop sounds that follow an entity and stop when it disappears; 27 sound events (synthesized placeholders + vanilla layers); `/bending debug sound <id>`.
- **Achievement framework:** "Bending" tab with its own background, custom criterion `avatarbending:bending`, one pixel icon per achievement (hidden icon item + item model), custom toast sound (advancement reward function), 8 achievements active (Choose Your Path, Fighting Stance, Four in One, True Blue, First Bend, Running on Empty, Apprentice, Elemental Master). The rest are defined and switch on in the phase that builds them.
- **Commands:** `/element`, `/max`, `/bending debug cooldowns reset | stamina refill | unlockall | moon force/auto | noon force/auto | bluefire true/false/roll | xp add/set | respec | sound | animtest | slowmo | config reload`.

**Not done / known issues**

- No abilities exist yet (air arrives in phase 4), so First Bend, Running on Empty and exp gain cannot happen in normal play yet; use `/bending debug xp add` to test unlocking.
- The HUD and element screen are functional but plain (shapes and vanilla buttons); the pixel-art versions are phase 3. `K` prints the progression summary in chat until the skill tree screen exists (phase 3).
- `/bending debug spiritworld` and `/bending debug spawnnpc` arrive with their phases (11 and 9).
- Master sound volume is read for client-played sounds; applying it to server-played sounds and the "Bending" slider in the sound settings come with phase 3.

**Animations:** `common/stance_enter`, `common/stance_exit` — implemented, not visually verified.

**Deviations**

- Game rule is `/gamerule avatarbending:do_burn_out` (26.x game rules use lowercase namespaced ids, `DoBurnOut` is not a valid name).
- Achievement toast sound is played by an advancement reward function (vanilla mechanism; no gameplay reward). Fabric has no "advancement granted" event in 26.3.

## Phase 3 — UI

**Done** (build green on GitHub Actions)

- **Fighting HUD** (layout idea from img. 1, all art original): stone-and-bronze ability bar with 7 slots where the hotbar is; each slot shows its ability symbol (slot 1 shows the tap ability with the hold ability small in the corner), the key label, a cooldown curtain with seconds left, a pulsing glow while a toggle is on, and a charge meter while a charge ability is held. Corner-bracket selection frame in the element color (blue for blue-fire firebenders). Element medallion left of the bar (glows during avatar state), 2-slot sub-element bar right of it (only once a sub-element is learned, dimmed until `↑` activates it). The normal hotbar is drawn vertically on the left edge with its own frame, the offhand slot under it.
- **Stamina bar** only in fighting mode: segmented bar in the element color directly above the ability slots (in the experience bar's place), the number in a raised tab between hearts and food, a pale "ghost" that drains after a loss, and a red pulse below the low-stamina threshold.
- **Element selection screen** (`G`): five pixel cards with the element symbols; hover or click a card to read its 2–4 line description; a "Become …" button confirms (two steps, because the choice is permanent).
- **Skill tree screen** (`K`) with four tabs:
  - *Skill tree*: header with the element, a short tagline and the bending exp bar (current / next unlock). Single elements get a linear path (passive first, then abilities 1…N with their exp thresholds; it wraps into a snake on narrow screens). The avatar gets a real branching tree: Avatar State as the root, one column per avatar slot with the four choices, branches from the last chosen node, available choices pulsing, other choices of a decided slot greyed out. Sub-element abilities get their own section once learned. Clicking a node covers the bottom of the window with the info panel: the symbol at 2x, name, tags (Tap/Hold/Charge/Toggle, Slot 1, Permanent, Needs water, Waterskin works, Full Moon / Noon variant), the explanation, and the status (unlocked, in hotbar, "needs X more bending exp", avatar slot state). Avatar choices are made with the panel's "Learn" button.
  - *Fighting hotbar* (the toggle tab): the 7 slots, the list of your abilities (locked ones greyed with their unlock status). Click to add/remove, drag to place or swap, right click a slot to empty it. Works for the avatar too (its chosen abilities).
  - *Keys*: per-player keys for slots 1–7 and the sub-element bar (click, press a key; Esc cancels, Backspace resets; "Reset all"); duplicate keys are underlined red, keys also used by a vanilla action yellow with a tooltip. Saved with the player on the server.
  - *Settings*: mod volume slider, effect quality (low/normal/high), key labels and cooldown seconds in the HUD on/off. Written to `config/avatarbending.json`.
- **Ability symbols**: 41 original 16x16 square symbols (one palette per element, plus lightning, blood and avatar palettes), used in the HUD, the tree, the info panel and the toast. Small 16x16 element symbols for the HUD and the avatar tree.
- **Unlock toast**: own toast with the ability symbol ("Ability unlocked!" / "Avatar slot available!"), with the unlock sparkle + level-up layer.
- **UI sounds** everywhere: hover blip on every button/card/tab/node/slot, click, tab switch, screen open/close, element chosen, slot placed, keybind set, locked/failed clicks. All existing sound events from phase 2, so `SOUNDS.md` is unchanged.
- **Mod volume**: the "Avatar Bending" slider in the vanilla Music & Sounds screen and in the Settings tab; it multiplies every sound of the mod (server cues, UI, loops) through one mixin.
- Server: the hotbar layout accepts any ability the player may slot (avatar included); an avatar choice no longer overwrites a slot the player rearranged.
- CI: pull requests from branches of this repository are not built twice (the push build already covers them).

**Not done / known issues**

- No abilities exist yet (air arrives in phase 4), so cooldown curtains, toggle glows and the charge meter can only be seen once abilities are in. Use `/bending debug xp add` and `/bending debug unlockall` to fill the tree and the hotbar.
- The screens are drawn by the mod itself (no vanilla widgets), so they have no keyboard (Tab) navigation and no narrator support.
- The Keys tab binds keyboard keys only (mouse buttons are used for bending).
- Every screen and sprite is laid out from code and checked as a generated mockup only; I could not open them in the game.

**Deviations**

- The "separate sound category" from the sound rules is an extra slider backed by the mod config, not a new vanilla `SoundSource` (Fabric cannot add enum values). It sits in the vanilla Music & Sounds screen and behaves like a category slider for the mod's sounds.
- While fighting, the vanilla experience bar and level number are hidden (the stamina bar takes their place); riding a horse in fighting mode also hides its jump bar.

## Phase 4 — Air (CHECKPOINT)

**Done** (build green on GitHub Actions, run 16; download the `avatarbending-jar` artifact from that run)

- **All nine air abilities and the passive**, built on the shared framework (same code path for players and, later, NPC benders):
  - *Light Step* (passive): fall damage × 0.3 for airbenders and air-main avatars through the vanilla fall-damage-multiplier attribute (transient, re-checked every second); a soft "cushion" sound when it softens a landing.
  - *Gust* (slot 1 tap, empty hand): a fast wave of air from the palm on the animation's release frame; damage + fixed knockback that ignores armor and knockback resistance and is boosted in water and lava so it travels the same distance.
  - *Vortex Beam* (slot 1 hold, empty hand): pulls creatures and items in the beam to ~2.5 blocks in front; caught ones follow the aim; drains stamina per tick.
  - *Air Scooter* (toggle, start on the ground): ridden ball of air: speed, jump and step-height bonuses (attributes), no fall damage, ends on hit, sneak + jump, toggle or time-out; counts blocks ridden for "Wind at Your Back".
  - *Gale Slash* (charge): horizontal air blade; width, speed and damage scale with charge; cuts through every entity on its path.
  - *Stomp Burst* (charge, on the ground): radial blast; radius and damage scale with charge.
  - *Twister* (tap): drifting tornado entity; pulls, spins and hurts; the grip weakens over time and lets go after ~6.5 s; the bender and other airbenders are not pulled; the bender walking in is launched without fall damage.
  - *Wind Sphere* (toggle; sneak + right click on an entity within 7 blocks gives it to them): absorbs bending and ordinary damage by shrinking (earth ×2), pops when too small or in lava, never blocks fall/void/starvation/drowning/suffocation, stops projectiles and anyone walking in, endless air underwater, holder sneaks to dismiss.
  - *Sky Tempest* (tap, on the ground): launch ~14 blocks, hover unable to move, alternating left/right slices (horizontal, vertical, diagonal) where you look for 5 s, then a fall without damage. Players hover through temporary flight with zero flying speed, restored on every end path and repaired on the next join if the server stopped mid-hover.
  - *Tailwind* (tap): wind zone in the facing direction; others moving with it +80 % speed, against it −55 % (attribute modifiers, removed when they leave or the wind ends); the bender is not affected.
- **Effect entities** (air projectile, twister, tailwind): never saved, move identically on server and client, hits decided on the server; every client draws them (3D wind models since the playtest fixes below, plus particles).
- **Client visuals**: three original particle types (air puff, wind streak, air ring), trails, impact bursts, stomp ring with dust of the block below, scooter ball, sphere shell, vortex beam, twister funnel with ground dust, tailwind streaks, hover wind. All scaled by the effect-quality setting, capped per tick, culled beyond `client.fxCullDistance`.
- **21 animations** (data files in `data/avatarbending/bending_animation/air/`), each with wind-up, release frame and recovery; start → loop → end for holds and toggles; held charge poses (new `"hold": true` flag); slices alternate hands. Stacked animations now blend into each other instead of snapping (e.g. Gust while riding the scooter).
- **Sounds**: 19 synthesized air placeholders plus 10 vanilla layers (breeze, wind charge, mace, elytra) in 20 cues; loops (vortex, scooter, sphere, twister, hover) follow their entity and stop with the visual for every listener. See `SOUNDS.md`.
- **Achievements**: "Armor Is Optional" (bending hit on an armored target) and "Wind at Your Back" (200 blocks on the Air Scooter, counted across rides) are active.
- **animtest** now takes ability ids: `/bending debug animtest air.twister` loops the real ability with effects and sounds, harmless (no damage, knockback, cost, cooldown or exp), releasing holds/charges and toggles by itself.
- Exp: delayed hits (projectiles, stomp) add the hit bonus when they land.
- Config: every number in `abilities.air.*`, plus `input.maxChargeHoldTicks`, `input.defaultMaxChargeTicks`, `debug.animtestHoldTicks`, `debug.animtestToggleTicks`.

**Animations:** all 21 air animations — implemented, not visually verified.

**Sounds:** all air sounds — implemented, not heard.

**Not done / known issues**

- `animtest` plays on your own character (use `F5` front view or a second player to watch); a separate dummy in front of you comes with the humanoid NPC model in phase 9.
- Sky Tempest hover on a dedicated server relies on temporary flight; it is restored on every end path, but other mods that also grant flight at the same time could be overridden.
- Air Scooter: the rider stays at normal height (no actual vehicle); the ball is drawn around the feet and legs.

**Deviations**

- "Can't activate mid-air" is also applied to Stomp Burst and Sky Tempest (a stomp and a launch need ground).
- Twister: "after 6-7 seconds the user is immune" is read as: an entity caught for ~6.5 s is no longer pulled (it can walk out); the bender and other airbenders are never pulled.
- Tailwind is a zone (24-block radius) around where it was called, not a wind that follows the bender.

### Phase 4 playtest fixes

**Done** (build green on GitHub Actions, run 24; download the `avatarbending-jar` artifact from that run)

- **Element selection button** could not be clicked: Minecraft 26.3 numbers mouse buttons the SDL way (left = 1, right = 3), and the mod screens still expected left = 0. All mod screens now translate the button first, so the confirm button, the skill tree, the hotbar tab (right click clears a slot), the volume slider and dragging all work. `Enter` also confirms the picked element.
- **Real 3D air** instead of particles only. Three original box models (Minecraft style) drawn with a new scrolling wind texture, fully lit and translucent, in the same render type vanilla uses for wind charges:
  - *Air Scooter*: a spinning, rolling ball of air one block across under the rider (several layers turning on different axes); puffs fly off its surface and dust kicks up from the ground.
  - *Wind Sphere*: a large swirling shell around the holder (fainter for the holder in first person so the view stays clear).
  - *Gust*: a swirling ball stretched along its flight.
  - *Gale Slash* and *Sky Tempest* slices: a crescent blade across the flight direction (tilted for the diagonal/vertical slices).
  - *Twister*: ten stacked rings, narrow at the ground and wide at the top, each turning at its own speed and swaying.
  - *Vortex Beam*: spinning rings along the aim that widen with distance and drift towards the bender.
  - *Stomp Burst* and the Wind Sphere pop: an expanding shockwave ring on the ground.
  - Bender effects (ball, sphere, beam rings) are drawn in world space, so they also show in first person.
- **Better particles**: new 6-frame air puff (three curling arms that fray and spin as it fades), 4-frame wind streak and 5-frame ring; particle counts lowered where the 3D shapes now carry the effect.

**Animations:** unchanged.

**Sounds:** unchanged.

**Not done / known issues**

- Tailwind is still drawn with streaks only (it is a large zone, not an object).

## Phase 5 — Fire and lightning

**Done** (build green on GitHub Actions, run 36; download the `avatarbending-jar` artifact from that run)

- **All eight fire abilities, the passive and lightning bending**, on the shared framework (players and later NPC firebenders):
  - *Ember Skin* (passive): fire benders and fire-main avatars are fire immune like a blaze: lava, fire blocks and flint and steel never set them alight or hurt them. Fire bending has its own damage type, so other firebenders' attacks still hurt them; they are just not set on fire. A soft sizzle plays when fire or lava touches them.
  - *Fireball* (slot 1 tap): from alternating fists on the punch's release frame; damage, sets the target on fire ("Sparks Fly"), 1.5 s cooldown.
  - *Flame Stream* (slot 1 hold): a flamethrower from both fists for up to 5 s; damage every 5 ticks, burns entities (not blocks), 10 s cooldown after it ends.
  - *Crescent Kick*: a spinning kick sends a horizontal crescent of fire that cuts a slot through soft blocks (up to 48, hardness up to 3), lights wood and stops at hard blocks.
  - *Flame Guard*: a 0.7 s window in which every firebending hit is blocked completely (no damage, burning or knockback), from players and NPCs alike. Lightning goes through.
  - *Rising Slash*: an upward arm slash sends a five-block wall of fire that follows the ground, leans a little and sways, carving a thin, crooked cut 2 blocks into the terrain (no explosion), burning entities and lighting wood.
  - *Fire Slam*: a fireball gathered overhead and slammed onto the ground 3 blocks ahead: an explosion with falloff damage, burning and knockback, a crater of broken soft blocks and scattered fires.
  - *Fire Daggers* (toggle): a blade of fire in each hand; left click (or hold) strikes a 3-hit combo (right slash, left slash, double-thrust finisher with more damage and knockback); hits burn.
  - *Inferno Blast* (hold): feet planted (cannot walk or jump), a big blast from both fists that burns entities and sets blocks on fire. **Noon** (with the sun's advantage, day time 6000 ± 1000): an enormous cone about 40 blocks long and 20 wide that burns and carves the terrain slab by slab through the block queue ("High Noon").
  - *Lightning Strike* (sub-element hotbar, charge): arcs crackle around the fingers while charging; released, a bolt flies from the fingertips. Damage scales with the charge; releasing too early fizzles. Nothing blocks it: Wind Sphere, Flame Guard and later shields are skipped.
  - *Redirect* (sub-element hotbar, tap): a 0.6 s window; a bolt that would hit you is caught and sent on where you look (up to 3 redirects in a row). Used with no lightning coming, you are stunned for 2 s (cannot bend, barely move). No cooldown.
- **Blue fire**: every fire visual (3D flames, particles, daggers, explosion, blasts) and the lightning (blue-violet) use the blue palette for blue-fire benders; everyone sees it. Placed fire blocks stay vanilla fire (the brief says not to recolour vanilla fire).
- **Light from fire and lightning**: temporary invisible light blocks follow fireballs, slashes, streams, blasts, explosions and bolts, expire a few ticks after their source moves on, are all removed when the server stops, and positions are saved so a crash leaves nothing behind (removed on the next start).
- **Block changes** (cutting, burning, melting, blasting) go through one queue with a per-tick budget (`world.blockChangesPerTick`), only with `mobGriefing` and `world.bendingGriefing` on; no drops by default (`world.bendingBlockDrops`), chests and other block entities are never broken (`world.protectBlockEntities`), unbreakable and hard blocks stay (hardness limit `fire.blockHardnessLimit`).
- **Element logic**: fire melts snow and ice it touches; air feeds fire (a burning target hit by an air ability burns 3 s longer).
- **3D visuals**: fireballs with a comet tail and glow, crescent and upright slash blades, flowing flame cones for Flame Stream and Inferno Blast, the Flame Guard disc, the fireball held for Fire Slam, fire daggers on the hands (also in first person), explosion fireballs and fire rings, and jagged, forked, flickering lightning bolts. Original textures (rising flame tongues in orange and blue, lightning filaments), translucent flames with an additive glow pass, fully lit. Particles: flames, embers, smoke and sparks (orange or blue).
- **23 animations** (`data/avatarbending/bending_animation/fire/` and `lightning/`), each with wind-up, release frame and recovery; start → loop → end for Flame Stream, Inferno Blast (with its own longer noon wind-up) and Fire Daggers; the dagger combo strikes play on the overlay channel over the guard loop.
- **Sounds**: 20 synthesized fire and 7 lightning placeholders plus 14 vanilla layers (ghast fireball, ignite, campfire crackle, explosions, sweeps, blaze, thunder, trident thunder, respawn anchor) in 27 cues; loops for Flame Stream, Inferno Blast, Fire Daggers, fireballs in flight and the lightning charge. See `SOUNDS.md`.
- **Achievements**: "Sparks Fly", "High Noon" and "Lightning Obeys" (earned with `/max` until the scroll exists in phase 10) are active.
- `animtest` also strikes with toggles that attack (Fire Daggers shows the combo).
- Config: every number in `abilities.fire.*`, `abilities.lightning.*`, `fire.*`, `air.feedsFireTicks`, and `world.bendingBlockDrops`, `world.protectBlockEntities`, `world.lightsPerSourceTicks`.

**Animations:** all 23 fire and lightning animations — implemented, not visually verified.

**Sounds:** all fire and lightning sounds — implemented, not heard.

**Not done / known issues**

- The lightning scroll comes with the items in phase 10; until then `/max @s` (as a fire bender) teaches lightning bending.
- The avatar's sun upgrade comes from the Fire Temple (phase 11). Fire benders have the sun advantage built in; `/bending debug noon force` makes it noon.
- Water against fire (Tide Shield wearing out faster against fire, water putting out fires and burning targets) comes with water in phase 7.
- Fire Daggers in first person: the dagger is drawn on the visible (right) arm only, like vanilla's first-person hand.

**Deviations**

- Fireball and Flame Stream set entities on fire but not blocks (the spec only mentions entities); Crescent Kick, Rising Slash, Fire Slam and Inferno Blast light blocks.
- Lightning Strike is a charge ability (the classic circular gathering stance); a release before 12 ticks fizzles with a short 1 s cooldown.
- Redirect's "no cooldown, but can't spam" is the stun on a miss; while its window is open it cannot be started again.

## Phase 6 — Earth

**Done** (build green on GitHub Actions, run 48; download the `avatarbending-jar` artifact from that run)

- **All eight earth abilities and the passive**, on the shared framework (players and later NPC earthbenders):
  - *Grounded* (passive, since phase 2): earthbenders and earth-main avatars never take suffocation damage (sand, gravel, any block).
  - *Stone Wall* (slot 1 hold): both palms push up and a wall 5 wide and 4 tall rises row by row 2.5 blocks in front, out of the ground's own material (dirt from grass, sandstone from sand, the stone itself from natural stone). It is made of real, tracked temporary blocks, so it stops every projectile, blast, wave and walker; only lightning passes through. Released (or after 10 s), it crumbles top-down and every spot is air (or water) again.
  - *Boulder Throw* (slot 1 tap): a stomp, a boulder bursts out of the ground and floats where you stood (bobbing) while you move around. Left click while looking at it (within 16 blocks, 30° of your aim) throws it exactly where you look; it smashes into the first creature or block (damage, knockback, a few soft blocks broken, rubble). Only one boulder at a time; left alone for 10 s it sinks back into the ground. The 2 s cooldown starts when the boulder is gone.
  - *Rising Pillar* (hold): a solid 2x2 stone pillar rises under you while held, carrying you up, at most 200 blocks above where it left the ground. Used mid-air, it grows from the real ground below until it reaches you. The pillar stays ("Skyscraper" above 100 blocks).
  - *Stone Armor* (toggle): rock climbs up the body and covers it completely except a slit at the eyes; −65 % damage from everything (bending too), four times slower. The absorbed damage wears it down (it looks darker and more cracked) and after 40 absorbed damage it shatters. 45 s cooldown.
  - *Stone Fists* (toggle): stone gauntlets on both hands (also in first person). Left click punches: right hook, left hook, uppercut finisher that lifts the target (3-hit combo). Holding left click raises the fists as a block: hits from the front lose 70 % of their damage while it drains stamina. Toggled off, the rock falls from the arms to the ground.
  - *Dust Veil* (toggle): a stomp and a sweep of the arms kick up a big dust cloud (radius 9, 6 high). Every other player inside sees no further than 3 blocks (thick dust fog) and everyone inside loses their name tag; the bender sees the cloud too but with an outline around everyone in it (only on the bender's screen). Toggled off, the cloud is torn apart and thins out. 60 s cooldown.
  - *Sky Crash* (tap): arms reach to the sky and pull down; a dust ring marks the spot you look at (up to 40 blocks) for everyone, and a huge boulder falls out of the sky onto it. Direct hit: heavy damage; everyone within 6 blocks is thrown back and hurt a little; dust rings, rubble and a crater (with griefing on). 45 s cooldown.
  - *Earth Wave* (toggle): the ground under you heaves into a rolling wave of rocks you ride: much faster, steps up 1.6 blocks, no fall damage. Anyone it runs into takes damage and a big knockback. Cannot be started in water and collapses when you end up in water.
- **Temporary blocks** (walls, non-permanent pillars) are tracked in saved data: they only go into air, still water or replaceable plants (never over a real block), cannot be mined by players or broken by other bending, are removed when the server stops, and anything left after a crash is removed on the next start.
- **Damage reduction** (Stone Armor, Stone Fists block) works on every hit through one hook in `LivingEntity.hurtServer`, so ordinary attacks, arrows and all bending are reduced the same way.
- **3D visuals**: lumpy boulders (rising, floating, tumbling in flight, plummeting from the sky), the stone armour suit and stone gauntlets drawn as body layers for every viewer, the rolling wave of rocks under an Earth Wave rider, flying and falling rock chunks (armour and gauntlets falling off, shattered boulders), dust rings on impacts and the Sky Crash target ring, and a churning dust cloud. Original rock and dust textures; rock is lit by the world (dark at night and in caves). Debris particles use the real block of the ground (grass, sand, deepslate ...).
- **23 animations** (`data/avatarbending/bending_animation/earth/`): wind-up, release frame and recovery; start → loop → end for Stone Wall, Rising Pillar and Earth Wave; on/off for the toggles; the fist combo strikes and the block play on the overlay channel over the guard loop.
- **Sounds**: 27 synthesized earth placeholders plus 14 vanilla layers (stone, deepslate, basalt, tuff, sand, iron golem, ravager steps, mace smashes) in 24 cues; loops for the Earth Wave, the dust cloud and the falling Sky Crash boulder. See `SOUNDS.md`.
- **Achievement**: "Skyscraper" (a Rising Pillar more than 100 blocks high) is active.
- Config: every number in `abilities.earth.*`, plus `earth.tempBlockBlock` (the pillar block and fallback material, stone) and `earth.blockHardnessLimit`.

**Animations:** all 23 earth animations — implemented, not visually verified.

**Sounds:** all earth sounds — implemented, not heard.

**Not done / known issues**

- Water against earth (earth walls stopping water waves) is automatic once water exists (phase 7): the wall is made of real blocks.
- Stone Fists in first person: the gauntlet is drawn on the visible (right) arm only, like vanilla's first-person hand.
- The dust fog, hidden name tags and the outline are drawn on each client from the synced cloud; I could not check them on a real screen.
- An explosion (TNT, a creeper) that hits a Stone Wall breaks those blocks like normal stone and drops them. Pistons cannot move them.
- Fixed after a code review of this phase: Earth Wave now hits for players too (it only did for NPCs), name tags really hide in the dust, armour wear and fist blocking only count hits that land (not every tick in lava or sand), the fist block no longer stops falling or fire damage, Rising Pillar starts on slabs, paths and farmland and steps past flowers and torches, the boulder flies to the crosshair, only one boulder exists at a time, abilities end cleanly when you change dimension, Vortex Beam and Twister are stopped by walls.

**Deviations**

- Stone Wall and non-permanent earth are made from the ground's own material; Rising Pillar is always stone (the spec says "a solid stone pillar"; block in config).
- Rising Pillar stays in the world when `mobGriefing` and `world.bendingGriefing` allow it (config `permanent`); otherwise it crumbles away 2 s after release.
- Stone Armor also ends after 2 minutes (config `maxTicks`) and drains a little stamina per second, so it cannot be worn forever.
- Stone Fists block reduces frontal hits by 70 % instead of blocking them completely (holding block would otherwise make an earthbender untouchable from the front).
- Temporary earth replaces short plants and snow layers in its way; when it goes, the spot becomes air (the plant is not put back).
- Dust Veil's cloud stays where it was raised (config `followsBender` makes it follow) and lasts at most 30 s.

## Phase 7 — Water, full moon and bloodbending (CHECKPOINT)

**Done** (build green on GitHub Actions, run #62; download the `avatarbending-jar` artifact from that run)

- **All seven water abilities, their full-moon versions, the passive and bloodbending**, on the shared framework (players and later NPC waterbenders):
  - *Water Bond* (passive): most water abilities need a water source within 8 blocks that you can see or reach through air (a wall in between blocks it). For water benders and water-main avatars, rain, cold biomes (taiga, snowy, icy, or a base temperature of 0.3 or less) count as a source.
  - *Water Spout* (double jump in fighting mode in a lake, river or the sea; at least 64 connected water blocks): a spinning column of water lifts you 4 blocks above the water and you steer it with WASD, much faster than swimming. Other abilities still work up there. It never runs out; it ends when you stand still for 5 s, leave the water (it stops at the shore) or sneak. **Full moon:** anyone the column bumps into takes damage every half second.
  - *Tide Shield* (slot 1, hold right click): a curved shield of water in front of you. From the front it stops every bending attack (lightning aside), arrows and other projectiles, sword hits and anyone walking in. Hits wear it down, fire twice as fast (it hisses with steam); worn out, it bursts. **Full moon:** bigger, lasts longer, and fire wears it no faster than anything else.
  - *Water Whip* (toggle): water spirals up from the source around your arm. Left click lashes out (7 blocks); the lash lands after a short delay and soaks (Wet, 5 s: the target drips water for everyone). While the whip is out, no other ability works; the cooldown starts when you put it away. **Full moon:** both arms, reach 14, harder hits, strikes alternate arms, shorter cooldown.
  - *Deep Freeze* (tap): look at a Wet creature: it freezes solid where it is, in the exact pose and animation frame it had (mid-air too), inside a block of ice. It cannot move, turn, attack, use items or bend for 5 s (fire benders 2.5 s). Fire bending on the ice melts it early. Looking at water instead freezes a patch with a radius of 7 into ice that turns back into water after 15 s (water someone is swimming in stays water, so nobody is trapped). Not Wet: it fails with a message. 60 s cooldown. **Full moon:** only the target needs to be Wet; everyone within 4 blocks of it is frozen too, all in one big block of ice; the next hit on any of them shatters it and deals double damage to all of them ("Chill Out").
  - *Crashing Wave* (charge): water gathers around you; released, a wave rolls forward along the ground. A longer charge makes it wider (3–7 blocks), taller, faster, stronger and longer-reaching. Everyone it reaches is swept along until it has rolled out. Jump just before pressing to ride on top of it. A wall in its way stops it: the wave rears up, smashes against it and collapses. It puts out fires and quenches fire attacks. **Full moon:** charges twice as long; at full charge the water flashes and the wave is huge (12 wide, 5.5 tall, 44 blocks), hurts every half second, only a big wall stops it, and if you ride it, it turns where you look.
  - *Icefall* (tap): water rises from the source to 6 blocks up and 5 ahead (a ring of frost marks the spot below for everyone), hangs there and freezes into six spikes that smash down onto the spot. **Full moon:** one huge spike.
  - *Frost Barrage* (toggle): seven ice spikes float around your chest and head, all pointing where you look. Right click fires one, fast, at most one per second; sneak + right click puts the barrage away and the spikes that are left drop to the ground, lie there and melt. **Full moon:** three big spikes that also soak (Wet 8 s).
  - *Puppet Master* (bloodbending, sub hotbar, full moon only): look at a player or mob (16 blocks): for 8 s your WASD and jump walk them, relative to where you look, while you stand still; they cannot move by themselves, turn, attack or bend. Red strings run from your hands to them. Afterwards you are burned out for 45 s ("Strings Attached" when it is a mob).
  - *Disarm* (bloodbending, sub hotbar, full moon only): look at a player or mob: their hand jerks open and they drop what they hold. 20 s burn-out.
- **Water against fire**: water hits put out burning targets; water abilities put out fire blocks they pass and quench fireballs and fire slashes in their way, with a puff and hiss of steam; fire melts Deep Freeze ice (and, from phase 5, ice blocks).
- **Held mobs stop thinking**: a frozen or controlled mob's whole AI is paused (goals and the brains of piglins, wardens, breezes and the like), and nothing held can strike by touch either (slimes).
- **Freezing and bloodbending on every client**: the frozen creature's walk cycle, turn, swing and bending animation stop on the frame they froze in; a frozen or controlled player's own keys and mouse do nothing (the bloodbender's keys walk them instead), and the server also blocks their attacks, item use, block breaking and bending. Frozen players in the air are held up without the server kicking them for flying.
- **3D visuals**: flowing see-through water (original texture with caustic light lines, lit by the world) for the spout column, the curling wave with foam, the shield dome, the whip sleeve and lash, water streams flowing from the source to the hands, Icefall's wobbling water; see-through ice for spikes and frozen blocks; glowing red bloodbending strings. Particles: droplets, spray, steam, ice shards, snowflakes, blood motes. Wet creatures drip (the effect's own particles).
- **24 animations** (`data/avatarbending/bending_animation/water/` and `blood/`): water-bending forms with flowing arm circles, wind-up and release frames; start → loop → end for the spout, the shield, the whip, the barrage and Puppet Master; whip lashes and barrage shots on the overlay channel.
- **Sounds**: 40 synthesized water and bloodbending placeholders plus 14 vanilla layers (splashes, swimming, buckets, bubble columns, dolphin splash, glass, amethyst, powder snow, snow steps, warden heartbeat, going under water) in 32 cues; loops for the spout, the wave, the shield, the whip, the barrage, the charging wave, Icefall's water and Puppet Master. See `SOUNDS.md`.
- **Achievements**: "Chill Out" (freeze a creature), "Moonlit" (use a full-moon ability) and "Strings Attached" (Puppet Master on a mob) are active.
- `animtest` also shows Frost Barrage's shots, and Puppet Master and Disarm without a target in front. `/bending debug moon force` makes it a full moon (for the full-moon versions and bloodbending); animtest then shows the full-moon versions.
- Config: every number in `abilities.water.*`, `abilities.blood.*`, plus `water.extinguishBurning`, `water.extinguishFireBlocks`, `water.fireProjectilesQuenched`, `water.coldBiomeMaxTemperature` (now used).

**Animations:** all 24 water and bloodbending animations — implemented, not visually verified.

**Sounds:** all water and bloodbending sounds — implemented, not heard.

**Not done / known issues**

- The waterskin (a portable source) comes with the items in phase 10; Hama's scroll (bloodbending for water benders) too; until then `/max @s` as a water bender teaches bloodbending.
- The avatar's moon advantage from the spirit oasis comes in phase 11; water benders and water-main avatars have it built in.
- Puppet Master on another player: Minecraft lets each player's own game move them, so the controlled player's game applies the bloodbender's keys. A modified client could ignore that; the server still stops them from attacking, using items and bending.
- Everything was written against the 26.3 API and compiles; I could not run the game, so the riding, the frozen poses and the input lock are untested.
- While controlling someone with Puppet Master, your own body stays still on the ground, in water and when flying; only jump still lifts you a little in water or creative flight (the jump key has to reach the server for the puppet).
- Fixed in this phase for every element: pushes without damage (air gusts, the wave sweeping along, shield pushes, wall bounces) now also reach the pushed player's own game; before, only other players saw them move.

**Deviations**

- Frost Barrage is put away with sneak + right click, because right click fires (the spec gives both jobs to the same button).
- Deep Freeze only works on Wet targets, as specified; looking at water freezes it into temporary ice (like Stone Wall: it also works with griefing off, since it always turns back into water, also when the server stops).
- A normal (not full-moon) freeze is not broken by hits; only the full-moon block of ice shatters on the next hit.
- Crashing Wave is a moving wave of water drawn in 3D, not water blocks: it never floods anything.
- Water Spout's column is 6 blocks tall (config `height`).
- Bloodbending works on every creature except armour stands (undead and golems too), as the spec does not limit it.
- Tide Shield also stops what is not damage when it comes from the front: Deep Freeze and bloodbending hit the shield (it wears down) instead of the holder, and a Crashing Wave parts around the holder instead of sweeping them along.
- Puppet Master and Disarm get a short cooldown (20 s / 10 s) on top of the burn-out, so they cannot be chained when the `do_burn_out` game rule is off. Using Puppet Master while riding a Water Spout ends the ride (the same keys would steer both).

## Phase 7 playtest fixes

**Done** (build green on GitHub Actions, run #66)

- **Choosing an element did not reach your own game**: after picking an element with `G`, pressing `R` still said "Choose your element first" until you rejoined the world. The server had the element, but your game never got the update: Fabric only sends an attachment when a different object is attached, and the bender data is changed in place. Every update (element, ability layout, keys, unlocks, exp) now goes out right away. This bug was there since phase 2; rejoining the world was the only thing that refreshed it.

## Phase 7 playtest round 2

**Done** (build green on GitHub Actions, run #78)

- **Water Spout and riding Crashing Wave did nothing**: Minecraft 26.3 refuses to let a player ride an entity type that can never be saved, and both were registered that way, so the spout vanished in the same tick and the wave never picked you up. Both can be ridden now (they are still never written into a save). Jumping just before pressing *or* releasing Crashing Wave (within 12 ticks, `rideJumpWindowTicks`) now puts you on top of it.
- **Water Spout looks like a water tornado** (img. 3 and 4): a twisting funnel, narrow at the water and wider at the top, with bands of white foam winding up around it; at the top you stand in a cup of swirling water up to the waist, its rim throwing spray; moving, the lower part bends and trails behind like a tornado. It is 6 blocks tall now.
- **Stone Fists and Fire Daggers animations, redone**:
  - Third person: the shoulders now follow the torso when it twists (before, a punch turned the body and left the arms floating off the shoulders). New guards and strikes, checked with a pose preview tool (`tools/pose_preview.py`): Stone Fists has an orthodox boxer's guard, a right cross, a left hook, a dipping right uppercut and a forearm block in front of the face; Fire Daggers has a lighter guard on the balls of the feet, a right and a left diagonal slash and a lunging double thrust.
  - First person: both fists are up in a guard (before, only the right arm showed, turned by scaled third-person angles), and every strike has its own first-person motion (straight punch, hook, uppercut, slash, thrust, block) that lands on the strike's hit frame. The stone gauntlets and fire blades sit on both arms.
- **Earth Wave is a big wave of earth now**: a mound about 4 blocks wide and 1.4 tall rises under you (blocks in the ground's own colour, turf keeps its green top) and you ride on top of it, steering with WASD (`rideSpeed`). A crest of earth leans over the front with rocks tumbling over it; earth sprays off the sides and settles behind; it bursts out of the ground at the start and falls apart at the end. It rolls up 1-block steps and down slopes, stops at taller walls, collapses on water; sneak to step off. Anyone it runs into is hit and thrown back as before.
- **Full moon**: the water ability symbols (hotbar, skill tree) turn dark blue while your full-moon versions are active (including `/bending debug moon force`).
- **Water source reach** is 24 blocks (was 8); the search tries the nearest water first, so the bigger range costs little.

**Animations:** the new Stone Fists, Fire Daggers and Earth Wave poses and the first-person combat arms — implemented, checked in the pose preview tool, not visually verified in the game.

**Deviations**

- Stone Fists' first strike is a right cross now (was a right hook), the second a left hook, the third an uppercut.
- Earth Wave is ridden (a vehicle under you, steered with your movement keys) instead of making you run faster on foot.

## Phase 7 playtest round 3 (requests)

**Done** (build green on GitHub Actions, run #82)

- **Official element symbols**: the Air, Fire, Water and Earth symbols you sent are now the element symbols everywhere (element selection cards, the HUD medallion, the skill tree, the mod icon), as pixel art: coloured lines on a cream ground like the printed symbols (air golden, fire red, water blue, earth green), 32x32 and a 16x16 version for small places. The avatar symbol shows the four together.
- **Element selection**: picking a card washes the whole screen in that element's colour (air golden, water blue, fire red, earth green, avatar light blue), fading in and blending when you switch cards; hovering a card gives a light hint of its colour first.
- **Air Scooter**:
  - You stand on top of the ball now (balanced, arms out, swaying), as in the reference, instead of sitting on it. The ball is a little smaller (radius 0.42) so you are not lifted too high.
  - Rider and ball bounce together in small hops.
  - Riding it, your view banks into turns and sideways steering (up to 16 degrees), leans slightly forward when you go forward, and bobs with the bounce.

**Animations:** the new Air Scooter start/loop/end poses — implemented, checked in the pose preview tool, not visually verified in the game.

**Deviations**

- On the Air Scooter only the drawn model stands on the ball; your hitbox and first-person eye height stay on the ground (moving the real player up would change how the scooter moves, which you liked as it was).

## Phase 8 — Avatar

**Done** (build green on GitHub Actions, run #88; download the `avatarbending-jar` artifact from that run)

- **Slots, main element, passives and advantages** (built in phases 2–3, checked again now): avatar slot 1 is the main element's abilities 1 + 2 and decides the main element; slots 2–7 offer abilities 3–8 of the four elements, slot 7 air 8, air 9, fire 8 or earth 8. Abilities of the main element do +20% damage. Only the main element's passive works (Light Step, Ember Skin, Grounded, Water Bond's rain/cold bonus). Water-main avatars have the moon advantage built in, fire-main avatars the sun advantage; the one extra advantage is learned at the spirit oasis / the Fire Temple (phase 11). The avatar gets no sub-bending (only through the Spirit World trade, phase 11).
- **Avatar State** (the spec's passive): an avatar in fighting mode who takes a blow that would kill them does not die if the state is ready (once every 5 Minecraft days of game time, 120000 ticks; `/kill` and the void are not stopped):
  - full health, fire and every harmful effect gone, a Deep Freeze shattered, no fall damage for 5 s;
  - a burst of light-blue light: a sphere of light flashes outwards, a ring rolls over the ground, sparks and the four elements fly out, a pillar of light rises; everyone within 7 blocks is thrown back (harder the closer they stand, no damage); the screen of everyone close flashes;
  - for 3 minutes: **glowing blue eyes** (an emissive layer over the skin's eyes, seen by everyone, also in the dark), four element orbs (a wind ball, a fireball, a water drop and a stone) circling the avatar, a ring of light at the waist, light-blue sparks rising around them, a low hum; ×1.5 damage and ×1.3 knockback on everything, faster stamina regeneration, nobody can bloodbend them (a running Puppet Master lets go), and **every effect of every ability gets a light-blue flare on top** (projectiles, waves and boulders also trail sparks), so all of it looks bigger and brighter;
  - on the avatar's own screen: a light-blue glow pulsing at the screen edges and a bar over the HUD medallion with the time left; when the state is ready, a small light-blue gem sits in the medallion's corner. The skill tree's Avatar State node says "ready", "active, 2:41 left" or "ready again in 3d 7h" (Minecraft days and hours);
  - ends after 3 minutes with its own sound, a fall of sparks and an exhausted animation; ends silently on death, respawn and an element change; survives a relog (the end time is saved).
- **Debug**: `/bending debug avatarstate start` (starts it without using up the cooldown and without the achievement), `… stop`, `… ready` (resets the 5-day cooldown).
- **Animations**: `avatar/state_start` (curls in, then arches back with the arms flung out and up, head thrown back, wide stance) and `avatar/state_end` (sags forward, head bowed, then straightens).
- **Sounds**: 3 synthesized (`avatar/state_start`: rising rush, deep boom and a swelling sung chord; `avatar/state_end`: the chord sinking away; `avatar/state_loop`: low hum with a faint chord) plus 5 vanilla layers (beacon on/off, conduit, distant thunder, respawn anchor) in 2 cues.
- **Achievement**: "Glowing Eyes" (survive certain death in the Avatar State) is active.
- Config: `avatar.shockwaveRadius`, `avatar.shockwaveStrength`, `avatar.shockwaveLift` (new), `avatar.stateDurationTicks`, `avatar.stateCooldownTicks`, `avatar.stateDamageMultiplier`, `avatar.stateKnockbackMultiplier`, `avatar.mainElementDamageBonus`, `stamina.avatarStateRegenMultiplier` (now all used).

**Animations:** `avatar/state_start`, `avatar/state_end` — implemented, not visually verified.

**Sounds:** all avatar sounds — implemented, not heard.

**Not done / known issues**

- The glowing eyes sit where the default skins have their eyes (face row 12, columns 9–10 and 13–14). On a custom skin with the eyes somewhere else the glow is in that spot, not on the skin's eyes.
- Everything compiles against 26.3; I could not run the game, so the trigger, the shockwave and the visuals are untested.

**Deviations**

- The spec says the state happens "when the avatar would die"; damage that ignores invulnerability (`/kill`, falling into the void) still kills, otherwise those could never end.
- The cooldown counts game time (it also runs while nobody sleeps, and not while the server is off).
- The shockwave throws people back but does no damage, so the state never kills by itself.

## Phase 9 — Hostile benders

**Done** (build green on GitHub Actions, run #94; download the `avatarbending-jar` artifact from that run)

- **Five hostile NPCs**: Air Bender, Water Bender, Fire Bender, Earth Bender and Fire Nation Soldier (a firebender in armour). Player-shaped, so the same bending pose layer animates them, and they use the **real abilities through the same framework as players**: the same checks, stamina, cooldowns, animations, 3D effects, particles and sounds. Fire daggers, stone fists / armour and the water whip show on them like on players.
- **Abilities** (config whitelist `npc.abilities.<variant>`, defaults from the spec): air Gust, Vortex Beam, Gale Slash; water Tide Shield, Water Whip, Crashing Wave; fire Fireball, Flame Stream, Fire Daggers; earth Stone Wall, Boulder Throw, Stone Fists; soldier like fire. Nothing that destroys terrain (Stone Wall is temporary and puts back what was there).
- **Limits**: no advantages (no full-moon or noon versions), no sub-elements (no bloodbending or lightning), no avatar state, no bending exp, blue fire chance 0 (`npc.blueFireChance`); water benders carry their own water (`npc.waterIgnoresSource`).
- **Behaviour** (`BenderCombatGoal`): hostile to players only (creative and spectator players are left alone); they never target each other, villagers or animals, and only fight back against players. They wander and look around, notice a player within 24 blocks (`npc.noticeRange`), shout and take their fighting stance, then:
  - turn to aim exactly like a player aiming with the mouse (a little ahead of a moving target for ranged moves) and press, hold, charge, release, toggle and left-click their abilities;
  - keep their preferred distance (8 blocks) for ranged moves, strafing from side to side while they face you, and walk around obstacles to reach you when they cannot see you;
  - take out their close-combat toggle (whip, daggers, fists) when you are close or now and then to close in, then fight at arm's length (the whip a bit further) with strikes and combos;
  - raise their defence (Tide Shield, Stone Wall) when a projectile or a bending effect flies at them, or when you aim a running ability at them (75% of the time, `npc.defendChance`);
  - stand still while charging, defending and aiming a boulder (they throw it at you once it is in front of them);
  - pause briefly between moves; give up after 20 s without seeing you.
- **Stats**: 24 health, drop 10 XP (vanilla XP, config `npc.health`, `npc.xp`), speed and notice range in the config.
- **Spawning**: natural, rare (config weights), in the overworld, day and night, never on Peaceful. Element by biome through biome tags `avatarbending:npc_spawns/<element>` (data files you can edit): fire in desert, badlands, savanna and stony peaks; water at rivers, beaches, stony shores, snowy plains, ice spikes, snowy taiga and swamps; earth in mountains, badlands and windswept hills; air in plains, meadows and high peaks. Fire Nation soldiers anywhere at a low weight and more often in the fire lands.
- **Looks**: 15 generated placeholder skins (3 per variant, different skin tones and hair): Air Nomads in yellow and orange robes with a sash and the blue arrow on the head, Water Tribe warriors in blue parkas with white fur, Fire Nation benders in dark red and black with gold trim and a topknot pin, Earth Kingdom benders in green and tan, soldiers in red armour with a dark helmet and a face mask. All original pixel art (`tools/npc_skins.py`).
- **Spawn eggs** for all five (spawn eggs tab of the creative menu), and `/bending debug spawnnpc <air|water|fire|earth|soldier>` (spawns one 3 blocks in front of you, facing you).
- **Sounds**: hurt, death and a mutter now and then (vanilla human-like voice files), and a battle cry with a stance swish when they notice you (synthesized); their abilities make the same sounds as players'.
- **Achievements**: "Duel" (defeat a hostile bender) and "Outnumbered" (defeat five within 60 seconds) are active.
- Config: the new `npc` section (health, speed, notice range, xp, blue fire chance, water source, preferred and melee distance, think interval, pause between moves, defend chance, threat range, give-up time, ability lists, spawn weights, Outnumbered count and window).

**Animations:** NPCs use the existing ability animations and the fighting-stance animation — implemented, not visually verified on NPCs.

**Sounds:** all NPC sounds — implemented, not heard.

**Not done / known issues**

- Fire Nation soldiers spawn more often "near the Fire Temple" once the temple exists (phase 11); until then they spawn more often in the fire lands (desert, badlands, savanna).
- Everything compiles against 26.3; I could not run the game, so how well they fight is untested. All AI numbers are in the config.

**Deviations**

- The spec says "use defensive abilities when an attack is coming": they react to projectiles and bending effects flying at them and to a player aiming a running ability at them, not to plain melee swings.
- Hostile benders can hurt each other with area attacks (the abilities hit everyone in their area, as for players), but they never fight each other.
- While the Water Bender's whip is out it only lashes (the whip blocks every other ability, for players too).

## Phase 10 — Items

**Done** (build green on GitHub Actions, run #98; download the `avatarbending-jar` artifact from that run)

- **Waterskin** (crafted from a bundle, a lead and string): worn in the chest slot (right click to put it on, or the armour slot); you see a leather strap across the chest and the bag at the hip on the player. Full, it is a water source for water benders (and water-main avatars) when no lake, river, rain or cold biome is in reach: Tide Shield and Water Whip can use it again and again, Icefall and Frost Barrage use it up (a gurgle when it empties). The water then comes out of the bag: the right hand reaches across to the hip and swings the water up, with a pop and a slosh, and the water stream flows from the bag to the hands. Refill: hold it and right-click a water source block (the player bends down to the water; it gurgles full). Full and empty have their own icons.
- **Wind staff** (crafted from sticks, orange wool and a feather), for air benders and the avatar:
  - flat pixel icon in the inventory, hotbar and on the ground, a **3D model in the hand** (wooden staff with the orange glider wings folded along the top, red tips, a carved head);
  - **glide mode**: jump, then jump again in the air with the staff in hand: you glide (like elytra, the staff carries Minecraft's glider component). The staff opens into a **glider above your back** (orange cloth wings with red tips, rippling a little), your arms reach up to it, the wind rushes (louder the faster) and streaks fly off the wing tips. Right click while gliding boosts you forward (weaker than a firework, 1.5 s cooldown shown on the item); fireworks work too. Others cannot glide with it ("Only air benders can use the wind staff.");
  - **weapon mode**: in fighting mode, on the ground, right click on slot 1 throws a long, wide blade of air (Staff Slash) instead of Gust: sweeps alternate right-to-left and back, short cooldown, long reach, strong knockback;
  - held in the main hand it makes air bending stronger: ×1.25 damage and ×1.4 reach for air projectiles (config).
- **Scrolls** (right click to read; the player holds it open and reads, a paper rustle; the message from the spec appears above the hotbar):
  - *Bloodbending scroll*: water benders who unlocked every water ability learn bloodbending ("You feel your connection with water being way stronger than before."); not experienced enough: "I'm not experienced enough. I should train more until I am a water master."; other benders: "I'm not fit for this technique."; no element: "You're confused what this scroll means.".
  - *Firebending scroll*: avatars who chose Fire 8 (Inferno Blast) learn the sun advantage ("You feel the sun fueling you. You're stronger in sun light now."); everyone else: "You're not fit for this.". Fire-main avatars already have it; it counts as the avatar's one extra advantage.
  - *Lightning scroll*: fire benders who unlocked every fire ability learn lightning ("Now even lightning will obey you."); not yet: "Try again when you're stronger."; others: "You're not supposed to learn this technique.".
  - A scroll is used up when it teaches you (also the firebending and lightning scrolls), with a chime; a refusal plays a dull tone and keeps the scroll. Where they are found comes with the structures (phase 11); for now `/give @s avatarbending:bloodbending_scroll` (and `firebending_scroll`, `lightning_scroll`) or the creative menu (ingredients tab; waterskin and staff in tools & utilities).
- **Sounds**: 12 synthesized (waterskin fill / draw / empty, staff equip, glide start, glide loop, boost, staff slash, scroll open / learn / refuse) plus vanilla layers (leather equip, bottle fill, bundle, firework launch, enchanting table) in 6 cues.
- **Animations**: `water/waterskin_draw` (overlay, plays over any water ability), `water/waterskin_fill`, `air/staff_slash_r`, `air/staff_slash_l`, `air/staff_boost`, `air/staff_glide` (loop), `common/read_scroll`.
- **Achievement**: "Ancient Knowledge" (learn a technique from a scroll) is active.
- Config: `items.windStaff` (boost strength and cooldown, air damage and range multipliers), `abilities.air.staff_slash`.

**Animations:** the seven item animations and the glider model — implemented, not visually verified.

**Sounds:** all item sounds — implemented, not heard.

**Not done / known issues**

- The scrolls are not placed in the world yet: Hama's chest, Iroh's tea camp chest (30% lightning scroll) and the Fire Temple meditation come in phase 11.
- The glider is drawn above the gliding player's back where the body lies in vanilla's glide pose; the arms are raised to it by the `air/staff_glide` animation. Untested in game.

**Deviations**

- The spec gives two texts for a non-water-bender reading the bloodbending scroll ("i'm not fit for this technique" in the item section, "you're confused what this scroll means" in Hama's village). Both are used: benders of another element get the first, players without an element the second.
- All three scrolls are used up when they teach (the brief only says it for the bloodbending scroll), so a scroll cannot be passed around to teach a whole server.
- The wind staff works for the avatar too (Aang uses it), not only for air benders.
- The wind staff has a crafting recipe (the spec does not say where it comes from): sticks, orange wool and a feather.
- Gliding uses Minecraft's own elytra flight (pose, physics, fireworks) with the staff as the glider, so it behaves exactly like elytra flight and the server's movement checks accept it.


## Phase 11 — Structures and the Spirit World

**Done** (build and server smoke test green on GitHub Actions; download the `avatarbending-jar` artifact from the latest run)

- **Five structures**, built from code as Minecraft structure templates (`tools/gen_structures.py`, original builds, no copied artwork), placed by world generation as jigsaw structures:
  - **Fire Temple** (badlands, eroded and wooded badlands, savanna plateau, windswept savanna, desert): a stepped black-and-red pagoda with three roof tiers, a gold sun on the back wall, braziers, lanterns and a black stone path to a **volcano** with a lava crater, glowing cracks and lava running down three channels. The main room holds the **meditation mat** (red with a gold sun) and a chest of Fire Nation supplies. Fire Nation soldiers spawn inside its bounds.
  - **Northern Water Tribe** (ice spikes, snowy plains, snowy taiga): a ring of ice walls with crenellations and a gate, a canal with ice bridges, ice-dome houses, and the tiered **ice palace** whose main room holds the **spirit oasis**: moon-white stone, a round island of bright grass with flowers and glowing lanterns, the pond in the middle, moonlight from the ceiling, and **Tui and La** (a white and a black koi) circling each other in the pond.
  - **Hama's village** (swamp, plains, taiga): four small wooden houses around a well; **Hama's house** apart, up a terrace, dark and lonely, with cobwebs, candles, dried herbs and her chest with the **bloodbending scroll** (always).
  - **Iroh's tea camp** (cherry grove): a tent, a tea table with cushions and a teapot, a fire with a kettle, and a chest with a **30 % chance of the lightning scroll** plus tea-time supplies.
  - The **spirit island** template (placed by code in the Spirit World).
- **The spirit oasis** is indestructible (stone, grass and water cannot be mined, blown up or moved). Its water is a block that only looks like water (translucent, animated, slightly lower than a full block, glows softly): it cannot be picked up with a bucket, never drains or flows, and is never a bending source. Wading through it slows you a little and puts out fire. **Tui and La** cannot be hurt, pushed, burned or killed (not even with `/kill`); right-clicking one at the oasis shows a line about them.
- **Meditation**: sneak while standing still, outside fighting mode, for 1 second (looking roughly ahead, no block in hand) and you sit down cross-legged with the hands in the lap, breathing slowly; everyone sees it. A singing-bowl sound starts it, a soft breath ends it. Moving, letting go of sneak, fighting mode or a hit stands you up. At special places a ring of pixels below the crosshair fills while you meditate (sun or moon), with motes rising around you:
  - **Fire Temple at noon**: an avatar who chose Fire 8 (Inferno Blast) meditating 20 s on the mat: flames ring the spot, a gong, and the **firebending scroll** appears in front of them ("Flames rise around you, and a scroll appears in front of you."). Not noon: "The temple waits for the sun at its highest. Come back at noon." Already has the sun: "The sun already fuels you."
  - **Spirit oasis**: an avatar meditating 10 s on the oasis island gets the **mini-game** (other benders: "The oasis is peaceful. Only the Avatar can cross into the Spirit World from here.").
- **The moon blessing**: an avatar (who does not already have the moon advantage) who looks at the oasis for 30 s without moving learns it: "Your connection with the moon feels stronger as ever. You'll be at your strongest if there's full moon." (moonlight falls around them, a silvery chord). If they already have an extra advantage (the sun): "You already learned an extra advantage. The avatar can only learn one."
- **Mini-game** (pixel UI, night-blue box with a silver frame): a beam of moonlight sweeps back and forth along a bar; press Space (or click) while it is inside the glowing zone. Three hits in a row (three moons fill up; each hit rings a higher bell, the zone shrinks and the beam speeds up) open the veil; one miss breaks it (a dull falling tone, "Your focus breaks."), and you can try again after 10 s. Esc gives up. A soft tick each time the beam turns.
- **The Spirit World** (`avatarbending:spirit_world`): a small dimension of pale, glowing haze with a floating island (mint spirit grass, lavender stone hanging in points below, glowing pale trees with blossoms, flowers and lanterns) and the spirit pond with the **spirit Tui and La**: glowing, see-through koi with a soft halo, leaving a trail of light. A choir-like ambience loop with far-off chimes, drifting motes. Crossing either way: a column of light, a deep rush and a chime (heard by everyone near), and your screen washes white-blue and clears.
  - **Leaving**: talk to Tui or La ("Return to the oasis"), or meditate 10 s anywhere on the island; you wake up where you began your meditation.
  - **Safe**: falling off the island catches you and puts you back ("The spirits catch you and set you back on the island."); logging out inside brings you back out when you join again; dying respawns you normally; nothing can be built or broken there (except in creative). The island is built the first time anyone enters and kept.
- **Dialogue with Tui and La**: right click a spirit fish. A dialogue box at the bottom of the screen with the speaker's portrait and name; the text appears letter by letter with a blip per letter (Tui deep, La high); Tui and La take turns. Space / Enter / click finishes a line or goes on. Then the choices (hover and click sounds, an opening and closing chime):
  - with an extra advantage: they offer **bloodbending in exchange for every learned extra advantage** (the moon's blessing and/or the sun's fire); "Accept the trade" asks once more ("Yes, make the trade"); then a heartbeat-like pulse, a dark choir, red threads flowing from the spirits to the avatar; bloodbending is learned and the extra advantage is gone. The main element's own advantage and the passives are never taken. "A Fair Trade".
  - without an extra advantage: nothing to give, so no trade (decision).
  - already a bloodbender, or not the avatar: they say so.
  - "Stay a while" closes the dialogue; "Return to the oasis" leaves the Spirit World.
- **Sounds**: 21 new synthesized ones (spirit ambience loop, chime, meditation start/end, the veil calling, mini-game tick/hit/success/fail, crossing, arrival, veil in/out, scroll appears, moon learned, the trade, dialogue open/close/hover/choose/next, plus the letter blip from phase 2).
- **Animation**: `common/meditate` (looping, full body).
- **Achievements**: "Grand Tour" (visit all four structures; shows 0/4), "Beyond the Veil" (enter the Spirit World), "A Fair Trade" (hidden challenge). All 24 achievements are now active.
- **Debug**: `/bending debug spiritworld enter|leave`.
- Config: `spirit.*` (meditation times, look range, island height, fall catch depth, talk range, fish orbit, mini-game hits / zone / shrink / speed / retry / timeout).

**Animations:** `common/meditate` — implemented, not visually verified. The fish swimming (tail, fins, roll) — implemented, not visually verified.

**Sounds:** all phase 11 sounds — implemented, not heard.

**Not done / known issues**

- None of the structures has been seen in a generated world yet; their look was checked in top-down / side previews of the templates, and the new **CI server smoke test** places every template on a real 26.3 server and checks its key blocks (see below). How often they appear (spacing) may need tuning after playing.

**CI server smoke test (new)**: every build now also starts a dedicated 26.3 server with the mod (`AVATARBENDING_SMOKE_TEST=1 ./gradlew runServer`). It loads the whole data pack (dimension, biome, structures, loot tables, advancements), builds the Spirit World island, places the four structure templates and checks their key blocks (meditation mat, oasis water, the chests), Tui and La, then stops; the build fails without "SMOKE TEST PASSED" or with mod errors in the log. It found one real bug right away: 26.3 reads template palette entries as `{id, properties}` instead of `{Name, Properties}`, so every structure would have generated as air (fixed in `tools/gen_structures.py`). The Spirit World island also repairs itself if its pond is ever missing, so arrivals can never fall into an empty void.
- Structure placement (spacing, separation) and the 30 % lightning scroll chance live in data-pack JSON files, not in the config file (see Deviations).

**Deviations**

- The plan said big structures would be split into several jigsaw pieces; each structure is one template instead (the Fire Temple with its volcano is 80 x 42 x 52), which keeps the build in one piece.
- Structure placement and the loot chance are data-pack files (`structure_set`, `loot_table`), not `config/avatarbending.json`: Minecraft reads them while the world generates, before the mod's config could change them. A data pack can still change them.
- The Northern Water Tribe also generates in snowy taiga (not snowy slopes, where an ice town would sit on a mountainside), and the Fire Temple in desert (not stony peaks).
- Fire Nation soldiers spawn inside the Fire Temple instead of at a raised weight in the whole biome.
- Leaving the Spirit World by meditating, and the trade's second confirmation, are additions (the spec only says leaving returns to the oasis).

## Phase 12 — Review, gameplay test, balance, performance, polish

**Done** (build, server smoke test and gameplay test green on GitHub Actions; download the `avatarbending-jar` artifact from the latest run)

- **CI gameplay test**: after the smoke test, the server plays the mod by itself for about a minute (game time at 5x speed, in arenas built in the Spirit World):
  - **Fights**: each hostile bender variant gets a sturdy, motionless iron golem as its target for 30 s and must hurt it. The log shows every 5 s what each NPC is doing (its move, toggle, distance and stamina).
  - **Every ability**: every implemented ability is started for real by an NPC caster facing a golem 10 blocks away, then driven like a player would (holds released, charges let go, toggles used and put away, Boulder Throw clicked), first normally, then the full-moon, noon and sub-element variants. The caster is rested before every run. The log shows each run's length, why it ended and the damage dealt; the ranged attacks must hurt the golem.
  - **Leftovers**: no effect entities, temporary blocks or lights left behind, no ability still running.
- **Bugs the gameplay test found**: hostile benders crashed the server as soon as they got a target (the combat goal was built before the NPC's bender existed); hostile benders with Fire Daggers or Stone Fists out stopped just outside their own strike reach and never swung (they now close in, and reach counts the target's size); full-moon variants in a long fight ended at once because burn-out and stamina carried over (test-side).
- **Whole-mod review**: six read-only reviews (ability framework; air, fire and lightning; earth, water and blood; Avatar, NPCs, items and the Spirit World; client rendering and effects; client UI, input and network), about 65 findings, each traced in the code; all fixed except one (see known issues). The main ones:
  - **Exploits**: an avatar could learn the moon before choosing a main element and trade it away for free bloodbending; a traded advantage could be learned again; firebending scrolls could be farmed by stashing them and meditating again; a charge ability drained during the charge fired for free; Redirect's stun could be skipped by leaving fighting mode; spectators and dead players could bend with a modified client.
  - **World safety**: removing a temporary block deleted whatever stood there by then (a block a player built after an explosion or a melt); players could mine temporary blocks (decision 40 says they cannot); fire melting Deep Freeze ice left a stale record and put water in the Nether; Rising Pillar pushed its rider into a low ceiling and dropped them to their death when it crumbled with griefing off; Sky Crash did nothing under any ceiling; Crescent Kick flew through walls it was not allowed to cut; bending and items could still change the Spirit World island.
  - **Combat**: projectiles hit players behind walls (and wide blades round corners); bending hit the caster's own horse; Stomp Burst pushed players whose damage was refused (no PvP, team mates, shields); a frozen bender's attacks already in flight did no damage; Tailwind's speed change could stay on after a dimension change; two Wind Spheres on one holder broke each other; Deep Freeze could ice over a diver; covered water counted as a visible source.
  - **Progress and state**: changing element left the sub-element hotbar active, so the main hotbar did nothing; leaving the End through the exit portal ended the Avatar State; a refused hotbar edit left the client showing its own guess; a hand-edited key name crashed the client every tick; logging out on a Crashing Wave dropped you from the air on the next join; hostile benders forgot a hiding player after 3 s; the meditation stillness check could be skipped by holding sneak through a teleport; the Spirit dialogue could hang on "trading…" while the fish swam out of range.
  - **Client**: a replaced animation dipped to the vanilla pose for a few ticks between start / loop / end and between combo strikes (now a crossfade); frozen creatures lost their bending pose a second into the freeze; loop sounds were never forgotten (a slow leak holding old levels) and never restarted after a sound reload; Frost Barrage spikes stuttered on old worlds (float game time) and jumped when their bender turned; instant-use items (pearls, splash potions, rods, buckets, flint and steel, eyes of ender, spawn eggs, scrolls) bent instead of being used in fighting mode; hotbar keys were swallowed for spectators and even when the ability slots were rebound elsewhere.
  - **Memory**: per-creature maps (animations, fall guards, holds, the fireball's fist, frozen poses) now forget creatures that despawn or unload.
- **Balance** (decisions 83, 84): hostile benders deal 60 % of a player's bending damage (`npc.damageMultiplier`; bending ignores armour). Fire Daggers and Stone Fists strike at most every 10 ticks (the swing's length): about 8 to 9 damage per second over a combo instead of about 14. Staff Slash's cooldown is 24 ticks instead of 14 (it out-damaged every base attack). In the gameplay test's 30 s fights against a motionless target (with these numbers) the fire bender and the soldier deal about 85 to 90 damage, the earth bender about 95, the water bender about 55 and the air bender about 25 (air spends its stamina on Vortex Beam); the full-moon variants now really run in the test (full-moon Water Whip about 27 in one use).
- **Performance**: config values are resolved once and cached (they were split and looked up every frame); the water source search (a cube of 117,649 blocks, twice per water ability start) only reads chunk sections that hold water and is cached per tick; effect particles of far away water and earth effects and gliders are skipped; the animation sampling allocates less per frame.
- **Polish**: the crossfades and frozen poses above; Fire Dagger slashes keep their arc at every particle quality; bolts, rings and chunks from before a dimension change no longer show in the new one.
- **README** for the finished mod (install, controls, every element and ability, sub-bending, the Avatar, items, places, the Spirit World, hostile benders, achievements, commands, configuration, testing, building).

**Animations:** the crossfade between animations and the frozen pose for the whole freeze — implemented, not visually verified. No new animation files.

**Sounds:** no new sounds. Loop sounds restarting after a sound reload and starting silently at volume 0 — implemented, not heard.

**Not done / known issues**

- The mod has still not been played in a client. Everything the server does is now exercised by the CI gameplay test, but every animation, effect, sound and screen is "implemented, not visually verified / not heard".
- **Endermen can pick up a temporary dirt block** from a Stone Wall raised from dirt or grass (with `mobGriefing` on). Fabric has no event for the enderman's block taking, and a mixin into its goal could not be checked against 26.3 here.
- A hostile bender given Sky Tempest in the config whose chunk unloads mid-hover is saved without gravity (NPCs do not have Sky Tempest by default).
- The client effect code still scans the rendered entity list once per effect family per tick; each check is cheap, so it was kept.
- Structure spacing and the balance numbers are tuned from the code and the gameplay test, not from playing.

**Deviations**

- The Spirit World forbids using any item on a block (not only placing blocks): lighting, stripping, tilling, flattening and spawn eggs could all change the shared island, which only repairs its pond.
- The extra fire-lands weight for Fire Nation soldiers is off by default (`npc.spawnWeight.soldierFireLands` 0), matching Phase 11's "soldiers spawn inside the Fire Temple"; it was still on.

## Requests round (after Phase 12)

**Done**

- **Water Spout** forms instead of popping up: a swirl opens on the water, then the column rises out of it in 0.8 s (`riseTicks`) with the rider standing on top the whole way and water spiralling up it, a ring of spray where it starts. The tornado is simpler: fewer rings, two foam bands instead of three, a low two-ring cup instead of four rings and a water blob, four rim splashes instead of seven, one ring at the foot.
- **Fire Daggers** look right from other players' view now. The main cause was the blade: it stuck out of the thumb side of the fist like vanilla's sword grip, so in the raised guard and at every strike both blades stood straight up in front of the face. In third person it now comes out of the end of the fist and runs on along the arm, broad side to the side, a little shorter. All six animations are redone to go with it (`tools/gen_combat_anims.py`): a high guard like Stone Fists with the lead blade out front and both blades pointing at the opponent; slashes with a windup over the shoulder, a cut down through the middle as the torso whips round, and a follow-through; a finisher that squares up, draws both blades back and lunges with a double thrust; the legs and body now layer over walking instead of freezing the legs. First person still draws the blade across the fist. `tools/pose_preview.py --blade` draws the blades in the previews.
- **Earth Wave** rolls up and down single steps. The cause: the mound is moved by its rider's client and the server refuses any vehicle move whose collision box runs into a block; its box was three blocks wide and climbed a step only part way per tick. It now has a narrow box (it is still drawn three blocks wide), climbs a step at once and drops only when its whole footprint is past the edge.
- **Bloodbending burn-out**: 10 s after Puppet Master (was 45 s), 5 s after Disarm (was 20 s).
- **Earth 3** is two moves now (decision 92): **looking down**, the Rising Pillar, which now also works in mid-air (it forms at once from the ground below up to your feet, or as floating rock with no ground in reach, then rises while held); **looking ahead**, a flat 2-wide **stone bridge** starts forming exactly at the point you look at (up to 40 blocks) and grows back to you, 2 blocks a tick, level all the way: at the height of the ground under you when the point is at eye level, 6 blocks higher when the point is 6 blocks higher. It stays with griefing on, otherwise it crumbles after 10 s from the far end (fall protection for whoever is on it).
- **Water sources**: water within 3 blocks always counts, seen or not; further away the surface is checked as well as the middle of the block. (The search itself was correct in every shore layout traced; this makes the case "right next to water but out of sight" impossible.)
- **Stone Wall push**: a left click while the wall stands (held, or up to 1.5 s after letting go) slides it 8 blocks forward, a block a tick, following the ground up and down single blocks; everyone in its way is hurt (6) and knocked back once and kept ahead of it; it breaks up against anything it cannot pass and crumbles where it stops. The left button no longer mines or attacks while the wall stands. The CI gameplay test pushes a wall into its target.
- **Dust Veil**: radius 14 (was 9), 9 high (was 6); inside, sight is 2 blocks (was 3) for everyone but its bender, and creatures are blinded too: a mob in the cloud, or after someone in it or seen through it, loses that target unless it is within 2 blocks (hostile benders included).
- **Ability icons**: all 49 ability symbols are redrawn pixel by pixel at 16x16 (generator `tools/ability_icons.py`). Each tile has a dark element background, a bright 1-pixel element frame and rounded corners. Each glyph is a 2–4 colour pictogram with a dark outline. Two colour rules hold everywhere: the white figure is always the bender, and red marks an attack coming in (white on the red fire tiles). The pictograms show the newest behaviour: Stone Wall has a push arrow, Rising Pillar a pillar with a bridge slab, Flame Guard an attack bouncing back, and Dust Veil a crossed-out eye. Full-moon water icons are the same pictures in night blue with a silver frame and a small moon in the corner. Trade-offs: Sky Tempest shows only the launch (the blades it fires are too small at 16 px); Gale Slash and Staff Slash both show a crescent blade, but one has speed lines and the other the staff. Implemented, not visually verified in game.
- **Fire Slam** explodes only where its fireball hits a block or a creature; over a drop it flies on until it lands, at the end of its range it fades.
- **Flame Guard** (decision 94): in its window every attack is blocked, bending or not (arrows, swords, crits, a mace, a creeper's blast), except Lightning Strike, and the attacker takes exactly that damage. Falls, lava and drowning go through.
- **Icefall** comes down in about 1.5 s (was 2.5 s). **Wet** lasts twice as long (Water Whip 10 s, full-moon Frost Barrage 16 s; the other water moves never soaked and still do not).

**Animations:** Fire Daggers (all six), the Water Spout forming and the Stone Wall push and bridge gestures (existing animations) — implemented, not visually verified.

**Sounds:** no new sound files: the push reuses the earth heave and wave-hit sounds, the bridge the pillar start and stone sounds — implemented, not heard.

**Not done / known issues**

- A config file written by an older version keeps its own values (for example a `sourceRange` of 8); delete a key to get the new default.

**Deviations**

- The bridge is part of Earth 3 (Rising Pillar keeps its name and slot); which one you get depends on where you look (decision 92).

## Requests round 2 (Hama, Iroh, structures)

**Done**

- **Structures fit the land** (decision 101): the four overworld structures are no longer one big template on a flattened platform. They use our own structure type `avatarbending:parts`: each structure is a set of parts placed at their own height. Buildings sit at the median height of the ground under them; the ground beneath their floor is filled with the local soil, the ground above it is cut away, and around them it slopes back to the natural terrain within about 6 blocks (only natural ground is ever cut). Paths and the Water Tribe's ice wall follow the hills column by column. The volcano is filled underneath with its own rock so its flanks reach the ground. Sites where a building would stand on a steep slope or in water are skipped. `/place structure avatarbending:<name>` uses the same rules. Parts: **Fire Temple**: the volcano (its rock filled down to the ground), the temple and the black stone path with braziers. **Northern Water Tribe**: the palace, the gatehouse, the canal (level water, three ice bridges), four ice houses and four ice huts (doors facing the town centre), the wall ring with seven towers (it follows the hills) and the streets with a plaza and lamp posts. **Hama's village**: four houses on stone footings, the well, a garden, the paths, and Hama's house about 20 blocks away. **Iroh's tea camp**: one part (tent, tea table, fire, chest).
- **Hama** (decision 102) lives in her house: a waterbender with her own slim-armed skin who attacks every player she sees there (Water Whip, Crashing Wave, Tide Shield, Puppet Master, Disarm). She bloodbends without the full moon; Puppet Master drags her victim towards her for 3.5 s, and she is worn out only briefly afterwards. She talks in chat (spotting you, at low health, defeated). Defeated, she drops **Hama's Key**.
- **Hama's Locked Chest**: without the key the padlock rattles ("It's locked..."); with the key the key is used up, the lock opens with a sound and it becomes a normal chest with her loot (the bloodbending scroll and her things), opened for you at once. Broken, it drops nothing.
- **Iroh** (decision 103) lives at his tea camp: a firebender with lightning and his own skin (Fireball, Flame Stream, Fire Daggers, Flame Guard as his defence, Lightning Strike). Right click: a dialogue with his portrait, letter by letter like Tui and La's, with three choices: a cup of tea (Regeneration for a few seconds and a word of advice, six different ones), ask about lightning, or goodbye. He gives his **lightning scroll** to a calm fire bender who mastered fire and does not know lightning yet, **once per Iroh** (for anyone after that he has given it away); otherwise he explains why not (not a fire bender, not a master yet, already knows it, or a troubled heart). If your evil meter is high he attacks you on sight instead (and he fights back against anyone who hits him); defeated, he drops the scroll if he still has it. The camp chest no longer has a scroll.
- **Evil meter** (decision 104), per player, kept on death: killing a villager or trader +3, a peaceful tribe bender +4, someone's pet +2, another player +2, a golem +1, any other bender +1, Iroh +6 (Hama 0); it fades by 1 per game day. Below 5 Iroh is warm, from 5 wary (keeps his scroll), from 10 hostile. `/bending debug evil [set <n>]` shows or sets it.
- **Peaceful Water Tribe benders** (decision 106): six live in the Northern Water Tribe with their own skins. They stay in town, never despawn (also on Peaceful), greet you when you right click them and only fight a player who attacks one of them; then the tribe benders around join in. Golems and other mobs leave them and Iroh alone.
- **The Fire Temple's sun shaft** (decision 105): a hidden shaft runs from the main room's ceiling straight up through the temple, closed at the top by glass inside a golden ornament, so no hole shows from outside. Nine **sun lenses** (golden glass) close the ceiling over the mat; around noon a beam of warm sunlight falls through them onto the mat (fading in and out about an hour either side of noon, weaker in rain, only while the lenses see the sky), with motes drifting down it and now and then a soft shimmer.
- **Skins** (hand-placed pixel art, both layers used for volume; original designs): **Hama** (slim arms): silver hair combed back into a bun with a dark hair stick, small loops at the temples, low sharp brows over narrow dark eyes, hollow cheeks; a plum robe with a crossed collar and maroon inner collar, a charcoal sash with a knot, the robe falling to the ankles over dark shoes. **Iroh**: shiny bald crown with grey hair round the sides and a small topknot, white bushy brows, kind eyes, rosy cheeks and nose, a moustache and a full grey beard; a maroon tunic with dark trim and a khaki undershirt at the V, a round belly, an olive sash with hanging ends, dark trousers and boots. **Water Tribe**: a young woman in a light-blue parka with hair loops and a braid, a man in a navy parka with a wolf tail and shaved sides, an elder in a slate-blue parka with a fur-rimmed hood; white fur trim, patterned hems, fur-topped boots. Also: three spawn eggs, Hama's key (an old iron key with a blue bead and a white tassel), the locked chest (dark wood, iron corner bands and straps, a hasp with a padlock, ring handles), the sun lens (gold-framed amber glass), the sunbeam texture, and dialogue portraits of Iroh and Hama.
- **Water Tribe palace**, redone: a raised platform with blind arches and a broad central staircase between totems, three-wide waterfalls into pools on both sides, colonnaded wings with whalebone-tusk arches, five stepped tiers with pilasters, cornices, wave friezes, arched windows and ice-spike pinnacles, a pediment over the portal and a big crescent-moon medallion on top. Inside, an atrium rises through every tier above the spirit oasis, with a moon of sea lanterns hanging on a beam of light; the stairs lead through the portal straight to the pond with Tui and La. Two tribe benders stand in the hall, one at each ice house.
- **Sounds** (8 new, synthesized): Hama's, Iroh's and the tribe's voices (a short murmur with every chat line), tea pouring, Iroh handing over the scroll, the padlock rattling, the lock opening, the sunbeam's shimmer.
- **CI**: the smoke test now generates and places all four structures for real on the test server (far away, site checks off) and checks their key blocks and residents (the 9 sun lenses and a clear shaft from the sky to the mat, Tui and La, the tribe, Hama, her chest, Iroh), then tries Hama's key on her chest, Iroh's one scroll with two fake players, and the evil meter.

**Animations:** no new animations; Hama, Iroh and the tribe use the existing water, bloodbending, fire and lightning animations — implemented, not visually verified.

**Sounds:** the eight above — implemented, not heard.

**Not done / known issues**

- None of the new structures has been seen in a generated world yet (reviewed in rendered previews; the CI test places them on a real server).
- Hama, Iroh and the tribe stay on Peaceful (they belong to their homes), so Hama still fights there.

**Deviations**

- Hama bloodbends without the full moon (her mastery); players still need it.
- The evil meter has no HUD; Iroh's greeting and the debug command show it.
- The Water Tribe's gatehouse is its own building part instead of part of the wall ring: a ground-following arch would break apart on a slope.

## Requests round 3 (Puppet Master possession, bending-only NPC loot, testing commands)

**Done**

- **Puppet Master is now possession** for players (decision 107). Look at a player or one of the allowed mobs (wandering trader, villager, zombie villager, zombie and baby zombie, husk, drowned, skeleton, stray, bogged, parched, wither skeleton, piglin, piglin brute, zombified piglin, pillager, vindicator, creeper, iron golem; the list is `possessTypes` in the config) and you become them for 30 s:
  - Your player moves into the target's place and view and gets their inventory, ender chest, experience, health (and maximum health) and hunger, so you can do everything a normal player can: open their ender chest, take off their armour, eat their food, build, fight. What you change stays with them afterwards.
  - A possessed **player** becomes a spectator whose camera is locked onto you: they watch from their own eyes and cannot do anything (sneaking out and the spectator teleport menu are blocked). Everyone sees you with their skin and name tag. They get their game mode back at the end, standing where you left their body.
  - A possessed **mob** stays visible as the body: it follows you, shows what you hold and wear (a skeleton draws its bow when you draw it), cannot be hit, shot or pushed (hits land on you), and its AI is off. You are scaled to its height (a baby zombie is small, an iron golem tall), so you see from its eyes. Its inventory is realistic: its weapon in your selected hotbar slot, its armour worn, its off hand; a quiver of 16 arrows for a skeleton or pillager (slowness arrows for a stray, poison for bogged, weakness for parched); a villager's, trader's, piglin's or pillager's own pockets in your inventory. No ender chest, no experience, no hunger. At the end it keeps what is in its hands and armour slots and its pockets; anything else you picked up drops at its feet (the quiver it never had does not).
  - Your own body stays where you stood as a mannequin with your skin, clothes and name, in the Puppet Master pose. You take 40 % less damage while it lasts, in either body. If your own body is killed, you wake up and die; if the possessed body dies, you wake up and the target dies by your bloodbending (kill credit, evil meter).
  - It ends after 30 s, when you press Puppet Master again (in fighting mode), when you take the body more than 48 blocks from your own, on a dimension change, or when either player leaves. Then a 60 s cooldown and the burn-out. No other bending meanwhile. The actionbar counts down.
  - Safe against crashes: your own things and where you stood are saved on you, the possessed player's game mode on them; if the server stops in between, everything comes back on the next login, and leftover mannequins disappear.
  - Hama keeps the old Puppet Master (she drags her victim towards her).
- **Only bending defeats NPC benders** (decision 108): killed by a bending hit, or by a fall, lava or the void within 5 s of one, they drop as before; killed with a sword, mace, arrows or anything else, nothing drops: no exp, no Hama's key, no Iroh's scroll.
- **Testing commands** (decision 108): `/bending creative nostamina true|false [players]` (abilities cost no stamina, the bar stays full) and `/bending creative nocooldowns true|false [players]` (no cooldowns). They stay on (also after relogging) until switched off.
- **Fix (after the owner's first try)**: possession ended on its first tick (only the cooldown and burn-out showed): the crash cleanup that removes leftover mannequins removed the new one the moment it was added, because it was registered only afterwards. The mannequin is now registered before it is added, and the world test lets each possession run two ticks before letting go.
- **CI**: the world test now also checks possession with two fake players (inventories and ender chest swap and come back, the target is a spectator meanwhile, things picked up in the body stay with it), a skeleton (bow, arrows and helmet; a helmet taken off stays off; nothing of it stays with the possessor), that a cow cannot be possessed, and that a sword kill is no bending kill while a bloodbending kill is.

**Animations:** no new animations. The mannequin left behind plays `blood/puppet_master_start` then loops `blood/puppet_master_loop`; you play `blood/puppet_master_end` when you wake up — implemented, not visually verified.

**Sounds:** one new cue, `blood.possess` (the seize sound with a muffled underwater rush and a double heartbeat, made of existing sounds); the release cue on waking up; the NPC hurt sound when your left-behind body is hit — implemented, not heard.

**Not done / known issues**

- Never run in a client: the possession camera, the skin and name swap, the hidden model inside a mob and the scaling are untested in a real game (the server side is covered by the CI test).
- A possessed mob does not swing its arms when you attack (26.3 changed the swing API); its walking animation comes from being moved along.
- The tab list still shows the possessed player under their own name.
- If the server crashes (not a normal stop) during a possession, the possessed player keeps their inventory as it was before, while items dropped from their body during the possession may also have been saved in the world.
- You do not see your own body in first person inside a mob other than your normal arm.

**Deviations**

- A possessed player's body is played by your own player (with their skin and name) while they spectate; their own player entity is hidden. This is what makes "everything a normal player can do" work without special cases.
- Health and hunger belong to the body: your own health is kept aside and only your left-behind body's hits count against it.
- Puppet Master's cooldown for players is 60 s (`possessCooldown`), longer than Hama's.

## Requests round 4 (Avatar State moves, eyes, elemental opening)

**Done**

- **Avatar State moves** (decision 109): while the Avatar State lasts every fighting slot turns into a giant move picked by the number of the ability in it: air 1-6 **Sky Maelstrom**, air 7-9 **Gale Cannon**, water **Ocean's Wrath**, fire 1-4 **Phoenix Dive**, fire 5-8 **Comet Fall**, earth 1-3 **Titan Wall**, earth 4-8 **Earthen Moon**, bloodbending 1 **Blood Frenzy**, bloodbending 2 **Moon Call**, lightning **Sky Splitter** (names chosen by us). The hotbar shows the moves while the state lasts, with pips for the power left.
- **Power and burn-out**: each Avatar State has 2 power. Sky Maelstrom, Ocean's Wrath, Comet Fall, Titan Wall and Earthen Moon take both (one per state); the rest take one (two per state). When it is spent you burn out for a minute after the last move.
- **Sky Maelstrom**: cutscene (only for you) of you spinning up into the sky while the tornado forms around you; then you glide down. The tornado is 100 blocks high and up to 38 wide, roams for 20 s, pulls in creatures from 42 blocks away, spins and hurts them every tick, carries them up and flings them out to fall. It tears loose blocks out near its foot (they circle and fall again as blocks). It never touches you.
- **Gale Cannon**: cutscene (zooming out while every stream of air rushes into your hands), then aim and press again: an almost instant beam 100 blocks long in any direction, through every shield and block, tearing out the blocks along it. The screen shakes for everyone around, with impact frames.
- **Ocean's Wrath**: it starts to thunder (a real storm for 2 minutes, lightning flashes around you), then 50 blocks behind you a tsunami 200 high and 120 wide rises and rolls forward for 11 s, sweeping creatures along and tearing out plants and leaves. **New model**: one curved sheet of water with a crest curling over into a hanging lip, a hollow face below it, foam on the crest, travelling swells and water climbing up its face.
- **Blood Frenzy**: look at a player: every mob within 48 blocks of them hunts them for 30 s, hostile or not (cows, pigs and villagers are driven at them and ram them; zombies, skeletons, golems, withers and dragons use their own attacks).
- **Moon Call**: summons the full moon into this world's sky for 5 minutes (drawn in the sky for everyone): every water bender bends as under the full moon, bloodbending works. Use it again to send it away (free).
- **Phoenix Dive**: you fly a phoenix of fire through its own eyes (it follows where you look) while your body stands still with 80 % less damage; it explodes on impact (or when you press again): fire ball, a pillar of fire from the sky, a crater, shake and impact frames.
- **Comet Fall**: the target is where you look when you use it. Cutscene of you raising a burning hand and dragging it down, straining. A meteor 50 blocks across falls from 180 blocks up, burning through the air with a fire tail, and strikes: heavy damage within 40 blocks even without a direct hit, a crater 22 blocks wide ringed with fire, huge shake and impact frames, and for 5 minutes the comet burns in the sky and empowers every fire bender (noon variants, +15 % fire damage).
- **Sky Splitter**: a colossal bolt instantly where you look (150 blocks), through every shield, with a crater, thunder, flashes, shake and impact frames.
- **Titan Wall**: a wall 40 wide and 200 high tears out of the ground in front of you (you cannot be hurt while it rises), then topples forward and slams flat on everything in its path; whoever is in that area while it rises and falls cannot leave it, not even over the edge.
- **Earthen Moon**: for 25 s you rip real ground blocks up into a ball 50 blocks across high above you, sweeping nearby creatures up into it; then it flies to where you look and smashes down: crushing damage (most to those directly under it and those carried in it), 200 durability off all worn gear, a giant crater.
- **Cutscenes, screen shake, impact frames** (new client systems): cutscenes move only the caster's camera (black bars, no hand); shakes and impact frames reach everyone within the move's range.
- **Avatar State eyes** (decision 110): much brighter, as if through a shader: white-hot eyes with a blue rim, a soft blue bloom around each eye and a thin light streak through it, glowing in the dark.
- **Avatar State opening** (decision 110): for the first 20 s you float with your arms spread inside a bubble of air, with a slanted ring of water, a ring of fire around your waist and rocks circling you. Using a state move ends the float.
- **CI**: the gameplay test casts all ten moves through NPC casters at a target golem (in the Spirit World arena, where no blocks change) and checks that they end and leave nothing behind. The NPC fight part of the test now waits until every arena's chunk really ticks before its 30 s start (an NPC in a late chunk stood idle once and failed the run).

**Animations** (19 new, all hand-written keyframes in `bending_animation/avatar/`): `sky_splitter`, `gale_cannon_charge` / `_aim` / `_fire`, `blood_frenzy`, `moon_call`, `oceans_wrath_call` / `_release`, `sky_maelstrom_rise` / `_release`, `phoenix_cast` / `phoenix_end`, `comet_fall_call` / `_release`, `titan_wall_raise` / `_push`, `earthen_moon_raise` / `_raise_loop` / `_throw`, `state_float`. Checked offline with `pose_preview.py` (the float and the comet pull); implemented, not visually verified.

**Sounds**: 20 new cues for the moves, layered from existing mod sounds and new vanilla layers (ravager roar pitched down, warden sonic boom, channeling thunder, big splash, ghast fireball); implemented, not heard.

**Not done / known issues**

- Never played in a client: the cutscene camera paths, the phoenix camera, the shake strength, the impact frames, the eye bloom and the opening look are all untested in a real game. Their numbers are in the config.
- The tsunami does not leave water behind and does not flood; it breaks soft blocks only.
- Earthen Moon's ball is drawn from rock chunks tinted with the colour of the ground it was torn from, not from the real block textures.
- A crater from Comet Fall or Earthen Moon is carved over several seconds (the block change budget per tick); with `mobGriefing` off nothing is carved.
- The comet's empowerment and the summoned moon are not saved: a server restart ends them.
- Mob possession fixes (hand and skin inside a possessed mob, leftover drops) are parked at the owner's request.

**Deviations**

- "Air 1-6 / 6+" and "earth 1-3 / 3+" overlap at 6 and 3: we read them as 1-6 / 7-9 and 1-3 / 4-8.
- Titan Wall is 40 wide and 200 tall (we read "40 x 200" that way); it falls forward over a 200-block-long strip.
- The power rule: giant moves (whole budget) and smaller moves (half) instead of an exact "two per state".
- Sky Maelstrom: the avatar rises 24 blocks (not to the tornado's full 100) and glides down; the tornado then roams on its own.
- Moon Call lasts 5 minutes at most (also if the Avatar State ends first), so a moon can never hang in the sky forever.

## Requests round 5 (endless Avatar State for testing, eyes, opening, no orbs)

**Done**

- **`/bending creative avatarstate true|false [players]`** (decision 111): an avatar enters the Avatar State at once and stays in it for good: the state never ends (also after a death or relog it starts again), its power never runs out, and there is no cooldown, no stamina cost and no burn-out of any kind. `false` ends the state. Only avatars can get it (others get a message).
- **Eyes** (decision 112): the round 4 eyes drew hard-edged blue discs ("blue glasses"): the glow texture's faint pixels were added at full colour, as the eyes render type ignores alpha. The textures are now premultiplied and the glow is soft: white-hot eyes, a little blue light on the skin just above and below, and three soft blooms per eye that fade to nothing (white heart, blue glow, faint haze), like the shader picture. The light streak is gone. Checked with an offline preview of a face at night and by day.
- **No freeze at the start** (decision 112): the opening no longer lifts you or holds you hovering; you can walk, jump and bend right away. The float animation is removed.
- **No orbs or ring during the state** (decision 112): the four element orbs and the ring of light that circled the avatar for the whole state are gone. The eyes, the rising blue sparks and the hum stay.
- **Clear view in the opening** (decision 112): in your own first-person view there is no bubble of air any more, the water ring is only slightly tilted, and the rings and rocks circle wider and lower, below your eyes. Other players still see the full bubble with the rings and rocks.

**Animations**: none new. `avatar/state_float` is removed (the opening has no float any more). The start animation `avatar/state_start` (32 ticks) still plays but does not stop you moving. Implemented, not visually verified.

**Sounds**: no changes.

**Not done / known issues**

- Never played in a client: the new eyes and the first-person opening are checked only in offline previews; implemented, not visually verified.
- In bright daylight the eyes look whiter than at night: an additive glow can only brighten, so on lit skin the blue washes out.
- The blooms are flat in front of the face; seen from straight beside the head they thin out.
- Mob possession fixes (own hand and skin inside a possessed mob, leftover drops) are still parked at the owner's request.

**Deviations**

- The bubble of air of the opening is not drawn in the avatar's own first-person view (only others see it); that was the clearest way to keep the view free.
- While the endless switch is on, `/bending debug avatarstate stop` ends the state for only a tick before it starts again; switch the endless mode off to end it.

## Requests round 6 (Blender: models and cutscenes)

**Done** (decision 113)

- **Blender pipeline**: Blender 5.2.3 runs here as a Python module. The scripts in `tools/blender/` build each model or cutscene in a Blender scene, save it as a `.blend` file (`tools/blender/blend/`, open it in Blender), render preview pictures (`tools/blender/previews/`) and export what the mod reads. The mod gained small loaders for these files, no library.
- **Ocean's Wrath tsunami, remodelled**: a breaking wall of water that swells, steepens, pitches its crest forward, curls into an open barrel and plunges over its life (nine Blender shape keys, blended smoothly). The middle runs ahead of the ends, which sink into the sea and curl later; the crest undulates; swells and ripples cover the surface; foam on the crest and lip, foam streaks down the face, a roll of whitewater along its foot; the water texture flows over it. It is now 300 blocks wide (it was 120, which looked like a tower of water).
- **Earthen Moon, remodelled as real blocks**: shaped in Blender (a lumpy ball with boulders and slabs of torn ground sticking out and craters punched in) and turned into about 59 000 blocks. In the game it grows block by block from its heart outwards while loose blocks circle it, and every block wears the texture of the blocks really torn from the ground there (grass with its green top and the biome's colour, dirt, stone, sand, snow, whatever was there).
- **Cutscenes reshot in Blender**: Sky Maelstrom (close on the glowing eyes, then from inside the funnel looking up as you launch, circling you as you spin up, and the whole tornado from afar), Gale Cannon (the cupped hands, the air streaming in from everywhere, the glowing eyes and round behind your head), Comet Fall (the burning hand rising, over your shoulder into the sky as a star appears and swells, the strain of pulling it down). Each was staged with stand-ins and checked in rendered storyboards. Cutscenes now have real cuts, camera roll, zoom (field of view), their own shake, and glide smoothly back into your own view at the end.
- **New Titan Wall cutscene**: the rock bursting out of the ground in front of you, the whole wall from far to the side as it towers up, straight up its face from your feet, and from high behind you as it topples and slams down. You stay in place until it lands.
- **Comet Fall**: the comet now comes from where the cutscene showed the star (high above you, a little ahead and to the right).

**Animations**: none new or changed (the cutscenes use the existing ones). Implemented, not visually verified.

**Sounds**: no changes.

**Not done / known issues**

- Never played in a client: the new tsunami, the block moon and all four cutscenes have only been seen in Blender's own renders with stand-ins (`tools/blender/previews/`), not in the game. Implemented, not visually verified.
- The camera roll's direction (left or right) depends on a detail of the 26.3 camera that is assumed, not checked; if a rolling shot tilts the wrong way, flip the sign in `CameraMixin`.
- The Earthen Moon draws up to about 7 000 block faces a frame while it is complete; on a weak computer that may cost frames for the 25 seconds it exists.
- The comet star in Comet Fall's cutscene is only drawn on the caster's screen (as before, only the caster sees the cutscene).
- Mob possession fixes (own hand and skin inside a possessed mob, leftover drops) are still parked at the owner's request.

**Deviations**

- The tsunami's default width is now 300 blocks instead of 120 (decision 113).
- The Earthen Moon is drawn as blocks (one per block of its Blender shape) rather than as a smooth mesh, because the owner asked for a ball of real blocks; its shape and growth come from Blender, its textures from the blocks really torn up.
- The models are built by scripts that drive Blender (so they can be rebuilt and changed exactly), not sculpted by hand; the saved `.blend` files can be opened and changed in Blender.

## Requests round 7 (Phoenix Dive steering)

**Done** (decision 114)

- **Phoenix Dive can be steered again**: the camera used to be handed to the phoenix itself, and while the camera belongs to another entity Minecraft stops telling the server where the player looks, so the bird just flew straight. Now the camera only sits on the bird (at its head, or behind it in third person) and keeps looking where you look; the bird turns towards your look, as it was meant to. No hand in view while flying; in first person the bird itself isn't drawn in your face.

**Animations**: none changed.

**Sounds**: no changes.

**Not done / known issues**

- Implemented, not visually verified: how quickly the bird follows your look (`turnRate` 0.22) may want tuning once flown.
- In third person the camera can clip into hills behind the bird (it does not pull in like the normal third-person camera).
- Mob possession fixes (own hand and skin inside a possessed mob, leftover drops) are still parked at the owner's request.

**Deviations**

- None.

## Requests round 8 (the big update)

**Done** (decision 115)

- **Water**: outside deserts, badlands and the Nether, water can be pulled out of the air anywhere within reach, even through walls. Animals killed by fire bending drop cooked meat.
- **Avatar State**: each state has three powers (pips) for the giant moves, then a 40-second burn-out that ends when you leave the state; Blood Frenzy, Moon Call and Sky Splitter cost no power but have long cooldowns. Ocean's Wrath now rises about ten blocks in front of you, 200 high and 130 wide. Blood Frenzy reaches 128 blocks and turns everything on the victim, the Ender Dragon, the Wither and the Warden too.
- **Full potential**: every giant move needs its element's full potential, learned once: air in the sanctuary under an air temple, fire from Roku's spirit at sunset, earth from Kyoshi's spirit at midnight, water from Tui and La. The skill tree has pages for the sub-bending and full-potential moves (information only).
- **Avatar lightning**: an Avatar learns lightning from Iroh like anyone, once they have at least two fire abilities and have defeated ten Fire Nation soldiers.
- **Full power alert**: a toast, a sound and glowing slots when the full moon or high noon empowers your bending. **Blue fire**: a notice when your fire turns blue, a permanent way to refuse it in the settings, and the achievement *Ungrateful with a Blessing*. Three new achievements (27 in all).
- **Hotbar**: after choosing your element you choose a scheme: number keys 1-7 cast abilities (click abilities need an empty hand) and the mouse wheel moves through the item hotbar, now drawn on the left with the vanilla look; or the old scroll scheme. All keys are vanilla key mappings in Options → Controls.
- **Icons**: 32x32, livelier colours; water symbols turn dark blue at full moon.
- **Inferno Blast at noon**: starts small at your hands and spreads into a huge blast; it drains your whole stamina bar at once but can be held the full 10 seconds.
- **Air Scooter**: really driven now: it gathers speed, boosts while sprinting, brakes and reverses, carves tighter turns when slow, rides up walls, skims water, and the view widens with speed.
- **Water Cannon** (water 8): a held beam of water. **Beam clashes**: when two opposing beams (Gale Cannon, Inferno Blast, Water Cannon) meet, both benders are held in a side view and mash the jump key; the beams' lengths follow the struggle, and the winner's beam blasts through the loser. `/bending creative clash <air|fire|water> [normal|full] [normal|full]` practises against a dummy.
- **Water Whip** comes from your casting hand; under the full moon it becomes two water tentacles with a four-hit combo (slap, slap, slam, spin), animated in Blender.
- **Craters** from the giant moves are blasted out at once and look natural (an uneven rim, a rough floor, rubble and scorched lining, a ring of thrown-out earth, flying chunks). Phoenix Dive is flown from behind and further out, explodes much bigger, and its sky beam stays longer. Comet Fall hits far harder and wider, and its meteor is a Blender rock with molten cracks and a flame mantle (no rings).
- **Earthen Moon**: forms in 10 seconds (was 25), tears up far more blocks, and is shot as a Blender cutscene.
- **Moon Call**: no rings: the moon you call swells far too big, slowly turns, throbs like a heart (everyone in the world hears the heartbeat), cracks red and bleeds a red halo; the normal moon is gone meanwhile, the night is lit up, the night fog turns red and water leaps up towards it; the ground trembles when you call it.
- **Air temples** on the mountains: a temple on a peak with an Air Nomad village, the holy cave, and behind 12-block wooden doors that only the wind opens (they shut after 10 seconds, and open from inside with a click) the sanctuary: a huge room with sixteen Avatar statues in four sections (air, water, fire, earth). Read every air statue's plaque as the Avatar: the statues' eyes light, wind bursts out of them, everyone in the room blacks out for 5 seconds, and you learn air's full potential. The room cannot be mined into.
- **Fire Temples**: 3 in 10 have an upper floor with a statue of Roku with a red gem on his brow; at sunset the sun through the window lights the gem and Roku's spirit steps out (only avatars see him) to teach fire's full potential.
- **Kyoshi Island**: an island in the ocean with a village, a dojo, a harbour, Kyoshi Warriors and a ten-block statue of Kyoshi on a pedestal; at midnight her spirit appears there for an avatar and teaches earth's full potential.
- **Wrecked Fire Nation ships** (rare): black metal hulls on the sea floor or a beach, cabins with chests, and a treasure room with two chests holding treasure maps to the mod's places.
- **Statues and doors** modelled in Blender in Minecraft style (box models with pixel-art stone and wood).
- **NPCs**: peaceful Air Nomads (airbenders) and neutral Kyoshi Warriors (they fight with blades, not bending), who stand together if one is attacked; much more detailed fire NPC skins.
- **Bosses**: Hama and Iroh have a boss bar while they fight and a second wind below half health.
- **The benders' blessing**: NPC benders block 80 % of non-bending damage from players (bosses 85 %), so they cannot just be crit to death. The necklace is hidden on them unless shown with `/bending blessing <targets> true`; players can only get it by command (`/give @s avatarbending:benders_blessing`), and carried it protects them the same way.
- **Fire Nation raids**: a soldier defeated by bending sometimes (5 %) drops the Fire Nation revenge potion. Drink it among the Air Nomads or on Kyoshi Island: three waves of soldiers attack, the villagers fight back, and when the raid is beaten everyone who fought gets a lot of bending exp and maps to Hama's village, Iroh's tea camp and the other sanctuary (Kyoshi Island after an air temple raid, an air temple after a Kyoshi Island raid).
- **Seismic sense** (earthbenders and the Avatar): tap sneak, then hold it: a green ring sweeps out over the ground and every creature standing on the ground within 32 blocks is outlined in green with its name, for you only. Crouch and press the up arrow to choose which players and kinds of creature it shows; hidden players stay hidden when they come back.
- **Puppet Master on mobs**: the mob moves exactly with you now (no delay, no sliding while you stand still), your hand in first person is the mob's arm, the body picks nothing up and nothing drops when you let go. Possessing someone never gives you their commands.
- **Wind staff**: while gliding you hold the glider over your head with both hands (a new Minecraft-style glider).
- **Impact sounds**: heavy impact layers under every strong hit (air, fire, water, earth, lightning).
- **Creative commands**: `/bending creative sub <lightning|blood> <on>`, `xp <amount>`, `fullpotential <element|all> <on>`, `clash …`.

**Animations**: new: `water/water_cannon_*` (charge, release, fire, end), `water/tentacle_combo_1`-`4` and `water/tentacle_loop` (made in Blender), the arms holding the glider while gliding (a pose set in code). Changed: the Water Cannon charge pose (arms no longer cross). All implemented, not visually verified.

**Sounds**: new: the full-power and blue fire toasts, the full-potential lesson, the water cannon (charge, fire, hit), beam clashes (start, loop, end), tentacles (swing, slap, sweep), the moon's heartbeat, the sanctuary doors (open, close), reading a plaque, the statues waking, the blackout, a spirit appearing and fading, Roku's gem, the boss second wind, the Air Nomads' and Kyoshi Warriors' voices, the war horn and the raid victory, seismic sense, five heavy impact layers. All implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen or heard in the game yet: implemented, not visually verified / not heard.
- Statues, doors, the glider and the comet were checked only in Blender's renders; their size and position in the game (the doors' swing, the glider in the hands, `items.windStaff.gliderForward`/`gliderUp`) may need tuning.
- The sanctuary trial's progress is kept until you leave the server, not saved.
- Fire Nation raids are not saved: a server restart ends a running raid (the soldiers stay).
- Seismic sense shows creatures standing on the ground only (by design: it is felt through the earth); flying and swimming creatures are not felt.
- Puppet Master: creatures without humanoid arms (cows, creepers...) show no hand at all in first person.
- Roku's sunbeam is a line of light motes from the statue's window side, not a rendered beam.
- Roku's gem lights at sunset whichever way his window happens to face (the window faces away from the volcano so the hill never blocks it; the sun's real direction is not traced).
- Statue details to look at in game: Kyoshi's closed fan reads as a dark slat, Lan Yue's hands are thin from below, and the original Avatars share a few face designs (they differ in hair, clothes and props).
- In the sanctuary the statues stand 7 to 8 blocks tall on 1-block pedestals; the Fire Temple's Roku is the same model at two thirds of the size, so his gem is small.

**Deviations**

- The statues are Blender box models drawn by an indestructible statue block on a pedestal, with invisible indestructible blocks for their bodies, rather than statues built from blocks: built from blocks at that size they could not look good (decision 115).
- Kyoshi Warriors are not benders (as in the show): they fight with an iron blade as their war fan.
- The Kyoshi Island statue is the size the owner asked for (about ten blocks), so it is smaller than the sanctuary's room-sized figures would suggest.

## Requests round 9 (bigger impacts, fixes)

**Done** (decision 116)

- **Craters**: Comet Fall and Earthen Moon now blast a crater three times as wide as the meteor or moon itself (150 blocks across). Phoenix Dive's crater is about ten times the area it was (90 blocks across) and its blast reaches much further. Cracks split the ground outwards from all three craters.
- **Earthquakes**: after those impacts the screen shakes much harder, and aftershocks keep the ground heaving for several seconds with a deep rumble.
- **Earthen Moon's cutscene** now really plays (it was never hooked up on the client).
- **Phoenix Dive**: you see the phoenix you are flying.
- **Puppet Master on a mob**: in first person you no longer look at the inside of the mob's head; in third person you still see the mob.
- **Moon Call**: called by day, the sun races down and it turns night (the clock sweeps to midnight in three seconds).

**Animations**: none changed.

**Sounds**: new: the aftershock rumble. Implemented, not heard.

**Not done / known issues**

- Implemented, not visually verified: the new crater sizes, fissures and quakes. A 150-block crater carves a few hundred thousand blocks over about a second; on a weak server that can stutter.
- Moon Call moves the world's clock forward (like `/time add`), so it also moves the day count on.

**Deviations**

- Phoenix Dive's crater is about ten times its old *area* (radius 13 → 45), not ten times its width: ten times the width would carve millions of blocks at once and freeze the server (decision 116).

## Requests round 10 ("Fixes 3": oasis riddle, sanctuary door cutscene, cutscene invulnerability, rock armour and ice)

**Done** (decision 118)

- **Spirit oasis**: it is no longer right there in the palace hall. It lies in a domed cavern deep under the palace, seen through a round window of moon ice in the hall's floor. The way down starts at a shrine by the hall's west wall: a riddle carved over its ice doorway asks for the moon waking from her first light to her full face, and four moon dials beside it must be turned (right click, sneak to turn back) to waxing crescent, first quarter, waxing gibbous and full, read left to right. Then the moon seal melts, and a stair and tunnel lead down (west, south, east) to the oasis. The seal grows back after about 30 seconds and the dials are turned to other faces; from inside a click opens it. The shrine, tunnel and cavern cannot be mined into.
- **The Avatars' sanctuary doors**: bending air at them (any air ability while looking at the doors, or your airbending reaching them) plays a cutscene: you step up in front of the doors and blast a beam of air from each hand into the two great horns on the doors, the wind runs up through both horns round the emblem to the clasp, which springs, and the doors swing open. One person at a time; you cannot be hurt during it. Air Nomads no longer open the doors.
- **Cutscene invulnerability**: during every cutscene (the Avatar State moves, the door cutscene, the sanctuary blackout) you cannot be hurt, knocked back, frozen, bloodbent or possessed (only the void and `/kill` still count).
- **Stone Armor** remodelled in Blender: hewn rock instead of a smooth shell, broken plates with chips and pebbles, a jutting stone on the shoulders, knee boulders, boots and a helmet with an eye slit; it climbs up the body from the feet when it forms, and darkens and cracks as it wears.
- **Deep Freeze** remodelled in Blender: a faceted block of ice with lumps frozen onto it, crystal clusters growing out of the top and frost shards on the ground; it grows up out of the ground, and has a taller shape for people and a squarer one for animals.

**Animations**: new: `air/door_blast` (the door cutscene's stance, double thrust and hold). The door cutscene's camera track was shot in Blender (`cutscene/sanctuary_door.json`). Implemented, not visually verified.

**Sounds**: new: the twin air beams, the horns sounding, the clasp springing, a moon dial turning, the moon seal melting and the ice growing back. Implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen or heard in the game yet: implemented, not visually verified / not heard. The Blender meshes were only checked in Blender's renders (`tools/blender/previews/shells.jpg`, `cutscene_sanctuary_door.jpg`), the palace in the offline structure previews and the generator's walk check.
- Palaces generated before this version keep their old oasis in the hall (structures are placed once); only new ones have the riddle and the cavern.
- The door cutscene's camera was shot for a vestibule with room in front of the doors; the player is put 5 blocks out (or the nearest free spot 3 to 7 out, or left where they stand), so a crowded vestibule can frame it a little off.
- The hands' beams start from where the arms of the animation point, worked out from the body (not read from the drawn model), so with odd skins or scaled players they can start a little beside the hands.
- The armour's rock climbs from the moment the client first sees the armour; someone who comes into view already armoured shows the climb once.
- The see-through ice sorts its own triangles; another see-through thing inside it (a Water Spout) can still draw in the wrong order.

**Deviations**

- From outside, only a player's air opens the sanctuary doors now: a non-player bender cannot be in a cutscene, so Air Nomads fighting nearby no longer open them.
- The beam clash's side view is not counted as a cutscene (it is a fight: being invulnerable would break it).
- The puzzle is a riddle of the moon's faces (decided, decision 118); the owner said "a puzzle or something".

## Requests round 11 ("Fixes 4": elite mode)

**Done** (decision 119)

- **Elite mode** for air, water, fire and earth (not the Avatar). Deal 60 bending damage within 30 seconds and the meter beside the bending bar fills (it drains again as old damage leaves the window); full, it is ready for one minute: a banner and a chime say so, and **V** (a new key) enters it in fighting mode. It lasts two minutes; V again leaves early. After leaving it (V, time up, death, logging out, starting a Fair Duel) it needs 10 minutes before the meter fills again; the meter shows the minutes left, and the wait survives a relog.
- **The elite hotbar** replaces the bending bar: a dark frame with a running light and sparks in the element's colours, an "ELITE <element>" banner over it, a glowing elite mark on every slot, the ability icons, cooldowns and keys, and a bar of the time left. Slots 1-4 (1 for fire) are the elite moves.
- **Entry cutscenes**, one per element, shot in Blender (`cutscene/elite_<element>.json`), with their animations, sounds and effects seen by everyone around: water drops gather and float up round the bender, a stamp shatters them; a beam of wind strikes down on the bender for a few seconds and stops dead at a stamp; fire starts at the feet and climbs until flames five blocks high cover them, an arm sweep puts it out; spikes of rock close in round the bender, boulders bury them, and it all blasts away. The climax pushes everyone near away and shakes their screen. The bender cannot be hurt during it.
- **Phrases**: during the entry, two lines of what the bender "says" about feeling stronger with their element type themselves out above the hotbar; two of ten per element, picked at random every time.
- **Water**: Tide Bubble (a toggle: a ball of water over the whole bender with 60 durability that takes every blow and every push; any other ability makes it fall apart; switching it off makes it burst outwards, hitting and soaking everyone within 6 blocks), Ring Tide (a ring wave rolling out from the bender in every direction to 14 blocks), Glacier Path (a stamp; ice spikes burst up in a line towards the look, growing as it runs; at the first creature a huge spike erupts: 14 damage, launched, frozen for 4 seconds), Hailstorm (rain over the aimed spot that freezes as it falls: ice spikes hail down for 8 seconds on everyone under the cloud and the open sky).
- **Air**: Sky Lance (5 s cooldown: a beam of wind from the sky where the bender looks, 9 damage, a little screen shake, no impact frames), Hand Cannon (the bender is put behind the target, who is held still, palm on their back; a small blast of huge force goes through them and out of their chest: a cutscene both see (`cutscene/elite_hand_cannon.json`), both invulnerable to everyone else, 24 damage through every defence, screen shake and silhouette impact frames; then 15 s burn-out and slowness), Tempest Wall (a charge: hands together, standing still; released, a wall of wind 80 wide and 50 long for 3 seconds, hurting every tick and pushing everyone along it, hard to get out of), Undertow Strike (the target is ripped in from up to 30 blocks very fast and punched as it arrives: a cutscene for both (`cutscene/elite_undertow.json`), 18 damage, impact frames and shake, then 8 s burn-out).
- **Fire**: Fire Geyser (5.5 s cooldown: the ground where the bender points cracks and glows, then a geyser of fire 9 blocks high roars out of it for 2 seconds, burning and throwing up whoever stands there; blue with blue fire).
- **Earth**: Boulder Storm (four boulders; a left click throws the one nearest the crosshair, holding left click throws them all), Earth Spikes (2.5 s cooldown: a big spike of rock under whoever or wherever the bender looks, with a ring of smaller ones), Fair Duel (see below), Crushing Walls (two walls rise a few blocks ahead, one each side of the look, and clap together: 20 damage to whoever is between, impact frames).
- **Fair Duel**: the bender and the target rise 30 blocks over the highest ground on a 40 x 40, one block thick platform of duel stone; the stone is solid only for the two fighters, so anyone else falls through. A countdown of 4 seconds (3, 2, 1, FIGHT!): neither can move, but eating, the hotbar and the inventory work. Then they fight; the bender is out of elite mode with the normal hotbar. Nobody else can hurt either of them; ender pearls and chorus fruit do nothing; whoever leaves the platform any way (jumping off, flying, a far stasis) is put back on it; the stone cannot be broken. When one of them dies (or after 5 minutes), the platform sinks back to the ground with whoever is left on it. The platform is made of temporary blocks, so a crash cannot leave it in the sky.
- **Silhouette impact frames**: for a few frames the whole picture of the bender and the target goes black (the light, the fog and the sky), with only the two of them drawn pure white and the blast bright.
- **Test commands**: `/bending creative elite true [players]` (endless elite mode: entered at once, no meter, no time limit, no cooldown, V still goes in and out), `false` (back to normal), `ready` (the meter full now, any cooldown gone).

**Animations**: new, in `bending_animation/elite/` (from `tools/gen_elite_anims.py`): `water_enter`, `air_enter`, `fire_enter`, `earth_enter` (the entries), `water_bubble`, `water_bubble_burst`, `water_ring`, `water_stamp`, `water_hail`, `air_lance`, `air_hand_cannon` (palm on the back, the blast on frame 24), `air_tempest_charge` (held), `air_tempest_release`, `air_undertow` (the pull on frame 6, the punch on 19), `fire_geyser`, `earth_boulders`, `earth_spikes`, `earth_duel`, `earth_walls` (rise on 6, clap on 22). Six new cutscene camera tracks shot in Blender. Implemented, not visually verified.

**Sounds**: 36 new (`sounds/elite/`): the meter ready chime, leaving, each entry's build-up and climax, and every elite move (bubble form, hit and burst, ring wave, ice spikes and the glacier eruption, hail, the sky lance, the palm blast, the tempest's gathering and roar, the undertow's rush and punch, the geyser's rumble and roar, boulders, spikes, the duel platform's rise, countdown beeps, the fight horn and the sinking, the walls rising and slamming). Implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen or heard in the game yet: implemented, not visually verified / not heard. The cutscenes were only checked in Blender's storyboards (`tools/blender/previews/cutscene_elite_*.jpg`), the animations in `tools/pose_preview.py`.
- NPC benders have no elite mode (they cannot see cutscenes or a hotbar); the CI gameplay test still casts every elite move through NPCs, so all thirteen run on the server.
- The cutscene cameras of Hand Cannon and Undertow Strike follow where the target is expected to fly after the blow; a target stopped by a wall right behind it flies less far than the camera expects.
- The Fair Duel platform's rising and sinking is drawn by each client; the real blocks only exist at the top. A third player who was standing where the platform appears sees it pass through them and stays below.
- The silhouette frames darken the world through the light map, fog and sky; light sources other mods draw themselves (shaders, emissive textures) may stay lit during them.
- The sub-bending bar (lightning, bloodbending) keeps its own two slots while elite mode is up; it has no elite moves.

**Deviations**

- Fire has one elite move, as the owner asked ("just this one for now"); its hotbar has one slot.
- Undertow Strike deals "much damage too, but less than ab 1": read as less than Hand Cannon (ability 2, the one that "will do a lot of damage"), since Sky Lance is meant to do "a good amount of damage but not too much"; its burn-out is shorter than Hand Cannon's, as asked.
- Elite mode lasts two minutes (`elite.durationTicks`) and a full meter waits one minute for the key (`elite.readyTicks`); the owner gave no times. Bending damage only fills the meter (sword hits do not).
- Starting the Fair Duel ends elite mode for the bender (the owner: "the user will get his original hotbar back"), so its 10-minute wait starts then.
- Tide Bubble falls apart quietly when another ability is used (no burst): the burst is the reward for letting go of it on purpose.
- Tempest Wall's 80 x 50 blocks is a box in front of the bender, 20 blocks high.

## Requests round 12 ("Fixes 5": elite mode bigger, the duel, block spikes, cinematic air cutscenes, sounds)

**Done** (decision 120)

- **Fair Duel, smooth**: the fighters no longer bob up and down while the platform rises or sinks. The server used to steer a player by velocity from where it last heard they were, a moment late, which overshot every tick; now each fighter's own client is sent the path and carries them along it smoothly (anyone else is moved by the server along the same path), and the server only puts them exactly in place at the top.
- **Fair Duel platform**: one material all the way: it is drawn, block by block on the arena's grid, out of the very duel stone the real platform is built of, and the duel stone now looks like the grey-brown rock the rising platform was before. The drawn platform stays a moment at the top so it meets the real one without a flicker.
- **Elite mode comes back after the duel**: starting a Fair Duel pauses the earthbender's elite mode (normal hotbar for the fight, no cooldown, its time left kept); when the duel is over and they are back on the ground it comes back with that time (a flash, a sound, "Elite Earth!"). Losing the duel (dying) starts the cooldown instead. V during the duel says elite mode waits for it.
- **Minecraft-style spikes**: Earth Spikes, the earth entry's spikes and the Glacier Path's ice are built of real blocks on the world's grid (the ground's own blocks: dirt and stone out of grass, sandstone out of sand, and so on; packed and blue ice for Glacier Path), in six families: square, diamond and rough round spires, a leaning shard, twin peaks, and a spire with little spires round it; every spike gets its own height, taper, tip and turn from its seed, so a field of them never repeats. They shoot up past their height, settle, stand and sink back, throwing up the ground's own block particles.
- **Earth entry**: the spikes now lean in and close over the bender's head, walling them in; then boulders of the same blocks crash down onto that cone until a mound covers it; it trembles; then every spike and boulder is flung away, spinning, with a burst of block debris.
- **Fire entry**: the flames spread out of the feet: fourteen tongues of fire curling up and out in a widening spiral and a ring of fire running out over the ground, until they wrap the bender five blocks high; the arm sweep flings them all outwards.
- **Tempest Wall**: the blast now leaves the joined fists as a knot of wind and fans out, its lanes of wind spreading and climbing until they are a wall 80 wide 18 blocks out; its front races out to 50 blocks in half a second. Only what the wind has reached hurts and carries.
- **Hand Cannon cutscene** (96 ticks, was 50): wide as the bender lands behind the target out of the gust; over the shoulder as the palm is slowly laid on the back; slow motion, close from the side, while the wind is crushed into a knot under the palm (a deep slowed whoom and a heartbeat); the blast into the back with the first impact frames; cut to the front of the target as the wind bursts out of the chest, slowly, with the second impact frames (the blow lands then); then the target thrown away, the camera following it.
- **Undertow Strike cutscene** (90 ticks, was 44): the hand reaches out; the wind races out and seizes the far target; it is ripped in; slow motion as it crawls the last stretch while the fist draws back with wind coiling round it; the punch with impact frames; the target thrown away.
- **Elite moves feel like a last resort**, especially water:
  - Tide Bubble: a bigger, wobbling ball of sea with currents racing round it; letting go throws out a dome of water, a column of spray and a ring wave over the ground: up to 14 damage within 10 blocks (half at the edge), a strong shake and impact frames.
  - Ring Tide: a towering wall of sea, 6 to 7 blocks high where it rises, rolls out to 24 blocks with spray off its crest; 11 damage; the ground shakes as it rolls.
  - Glacier Path: spikes of ice blocks growing to 5 blocks along the line; at the target a colossal 12-block spire with a crown of six smaller ones, a frost burst, a shake and impact frames; 17 damage and frozen.
  - Hailstorm: a storm cloud wheeling in dark spiral arms, lit by lightning, thunder rolling; a harder rain of ice; every second or so a giant ice spear falls out of the cloud near someone under it and shatters (7 damage round it, slowness), leaving a stump of ice standing in the ground.
  - Sky Lance: the clouds wheel open over the spot and the wind whirls on the ground for a moment, then a thicker beam slams down with dust, a shock ring and the ground's own debris (11 damage, still only a little shake, no impact frames).
  - Fire Geyser: glowing cracks run out over the ground while it rumbles; then a column of fire 14 blocks high, wide at the foot, with a ring of flame round it, throwing lava bombs that arc out and splash down in fire.
  - Crushing Walls: two walls of the ground's own blocks, 7 long and 5 high with broken tops, rise along the nearest compass direction and slam together with a burst of their own blocks, flying rock, a shock ring and the impact frames (22 damage).
  - Boulder Storm's boulders are bigger (2.2); Earth Spikes' spikes are 8 blocks high with seven more round them (13 damage).
  - Everyone sees an elite bender's **eyes blaze in their element's colours** (like the Avatar State's), with motes of their element circling them at three heights; on the bender's own screen the edges glow in the element's colour with a slow double pulse, like a heartbeat.
- **Sounds**: every elite sound was rebuilt to hit hard: each blow is a stack of a sharp transient, a crack, a body thump and a sub-bass drop, with debris or spray, in a big room, pushed loud with soft clipping (about 6 dB louder than before, with as much low end); risers lead into the blows. The big ones are now cues with real vanilla impacts layered under them: the warden's sonic boom under the Hand Cannon and Undertow Strike, thunder under the Sky Lance and the Hailstorm, heavy splashes under the water moves, explosions and the heavy mace smash under the earth and fire moves, the ravager's roar under Tempest Wall, a heartbeat under the slow motion.

**Animations**: `elite/air_hand_cannon` (96 ticks: lands low, the palm laid on slowly at 26, held trembling, the blast at 52, the wind out of the chest at 58) and `elite/air_undertow` (90 ticks: reach and grab at 12, rip at 24, the fist drawn back through the slow motion, the punch at 60) were rewritten; two Blender cutscenes reshot. Implemented, not visually verified.

**Sounds**: all 36 elite sounds rebuilt; new: elite mode returning after a duel, thunder in the storm, a giant ice spear crashing, the sky opening before the Sky Lance, the wind crushed under the palm, the slow motion, the wind bursting out of the chest, the Undertow's grab; 29 layered cues with vanilla impacts. Implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen or heard in the game yet: implemented, not visually verified / not heard. The cutscenes were checked in Blender's storyboards, the spike shapes in an offline voxel preview, the poses in `tools/pose_preview.py`, the sounds only by their loudness and spectrograms.
- The duel lift moves a player through their own client: if that message is lost, they stay below and are put on their spot at the top when the countdown starts.
- The "slow motion" is acted out (slow poses, slow wind, a crawling target, slowed effects): the game itself does not slow down, so other players' moves nearby run at normal speed.
- The block spikes are drawn as blocks, not placed: they can stand inside walls and trees, and light is taken at their foot.
- Lava bombs are only drawn (they do not set fire to anything where they land); the column of fire does the damage, as before.
- The Undertow Strike's camera still assumes how far the target flies after the punch.

**Deviations**

- Starting a Fair Duel no longer starts elite mode's 10-minute wait (round 11 did): the owner asked for elite mode back when the duel ends, so it is paused and resumed instead; dying in the duel still ends it.
- Crushing Walls now rise along the nearest compass direction (not exactly where the bender looks), so the walls sit on the block grid.
- Glacier Path's ice and the earth spikes no longer use round 11's Blender spike meshes (removed); they are built of blocks.

## Requests round 13 ("Fixes 5", second list: elite mode removed, Fire Bow, the worn glider, the real tsunami, Spirit World, bosses)

**Done** (decision 121)

- **Elite mode is gone**, all of it: the meter, the V key, the elite hotbar, the entries and cutscenes, the 13 moves, the Fair Duel and its sky arena, the `/bending creative elite` command, its sounds, art and settings. **Tailwind** is gone from air too.
- **Fire Bow** replaces Rising Slash (fire slot 5; a saved layout or unlock moves over): a toggle. A flame catches in the left hand and the right hand draws a recurve bow of living fire out of it, an arrow already on the string. Hold right click to draw (the archer turns side-on and the string comes back to the shoulder, aimed wherever you look; a meter under the slot fills, and at full draw the arrow flares and trembles), let go to loose: a thin straight beam of fire, not an arc, out to 26-60 blocks by the draw, through every creature in its way (each hurt once, 5-13 damage, set alight) but stopped by blocks, which it never lights; it hangs in the air for a moment and burns away. Then the right hand goes to the hip, a flame gathers in the palm and is kneaded into a new arrow over about four seconds, and it is set on the string. No cooldown between shots; sneak + right click puts the bow away. Blue-fire benders have a blue bow. The bow and the arrow are animated flame meshes made in Blender (tongues of fire flowing off the limbs, horned flame tips; a white-hot shaft with a leaf head and rippling vanes); drawn in first person too.
- **Wind staff**: right click puts it on in the chest-plate slot, where nobody sees it. Jump and jump again in the air and it opens on your back into a glider, you hanging under it. A quick right click boosts (every 2 s); holding right click fills a meter under the crosshair and letting go throws you forward, the harder the fuller (every 7 s); either works while the other recovers, and small bars show both recovering. Flying feels cinematic: in third person a chase camera trails behind on a spring, pulling back the faster you fly and swinging round after you in turns; the view banks into turns and widens with speed, a charged boost kicks it and shakes it; contrails stream off the wing tips and the air rushes past when you are fast. A new glider model made in Blender: broad scalloped wings on ribs, a V tail, a wooden staff with metal caps and leather grips; it unfolds when the glide starts and its cloth ripples in flight.
- **Ocean's Wrath**: no storm and no lightning any more. The tsunami is 130 high, 520 wide and a deep mountain of water (its back three times longer). It keeps the level it rose at: over a gap its water reaches down and fills it; into a hill it simply runs; where the ground ahead rises 40 blocks over its level the wave slams into it and slowly sinks there, while the rest rolls on; lower rises make it slam and spray over the top. Whoever it reaches is dragged in and tumbled round inside it for up to 6 seconds, hurt every second, then thrown out ahead. Trees, plants and fences it meets are torn away and some tumble along inside it; creatures carried into each other, or struck by that debris, are hurt (both of them for two creatures). Inside it the water is murky: a few blocks of sight, a darkened view, silt and bubbles, the view lurching, and the wave's roar the way it sounds underwater, muffled and chaotic with things knocking in it. From far away it has a faint mist and spray hanging round it.
- **Stomp Burst**: cracks tear open in the ground round you and a thick white dust sprays out of them for 3.5 s, wider than the old blast; nobody can see through it, everyone in it is stunned and hurt again and again.
- **Vortex Beam**: the mouse wheel pushes what you caught away or pulls it closer, along the beam and no farther than it reaches.
- **Waterskin**: worn or held, in deserts, badlands and the Nether it supplies every water ability, unlimited.
- **Gale Cannon**: a new cutscene where all the air around is dragged into the hands; then two seconds to turn where you want it while the shaking grows from nothing, and it fires by itself.
- **Avatar State**: the four eye pixels glow like neon in a shader (a tight halo round the pixels, a blue glow and a wide haze, shaped like the eye, humming and flickering); the sparks round the avatar are replaced by a faint glow in the main element's colour (air gold, water blue, fire red, earth green); a cinematic entrance: a short cutscene where the eyes ignite and light gathers while the ground shakes harder and harder for everyone near, then the burst with the shockwave, a column of light into the sky and impact frames.
- **Titan Wall** 130 high and 80 wide. **Phoenix Dive**'s explosion is much bigger (fireballs, cores, shock rings, a dust ring, a glowing crater, flying chunks, a column of fire, embers) and the camera lingers on it. **Inferno Blast (Noon)** only drains the stamina when you let go. **Wind Sphere** is see-through, with rings turning round it so you still see it is there.
- **Scroll scheme**: the mouse wheel and right click bend first, whatever is in your hands (a shield, food).
- **Fire burns briefly**: a fire bending hit sets a target alight for about a third as long as before (at most 3 s).
- **Spirit World rebuilt** of its own blocks (spirit wood, spirit leaves, bell flowers, hanging vines, crystal lanterns, carved bricks): a big floating island with a deep pond, its water running off in a channel and falling over the edge, a giant glowing tree with lanterns hanging from it and two smaller ones, a carved gate in front of where you arrive, flowers and lanterns in the grass, and islets floating round it. An old island in an existing world is replaced once. Spirit water holds you up: fall in and you float up, and pushing against the bank lifts you out. Right click Tui, La or their pond to talk to them (a hint says so near the pond); their hitbox is bigger too.
- **Bosses**: Hama (150 health) and Iroh (180) are much tougher and get more health for every extra player fighting them. Each has three attacks of their own, always warned of by glowing marks on the ground and a line: Iroh breathes a cone of fire that sweeps from side to side, calls a bolt of lightning down onto everyone's spot, and when crowded bursts a ring of fire outwards (jump it); Hama marks players, then lifts and slams down those still in her sight, freezes the ground under everyone into erupting ice, and drags everyone in with a whirlpool that hurts those it brings close. More players means more targets; the second wind makes the attacks come faster.

**Animations**: new `fire/fire_bow_form` (palms together, the right hand sweeping up and down the length of the forming bow, the torso turning side-on, the arrow pinched onto the string), `fire_bow_hold` (loop), `fire_bow_draw` (side-on, full draw to the shoulder, held), `fire_bow_release` (the string slips, the right hand flies back, the bow kicks, then the hand drops to the hip), `fire_bow_reload` (the palm at the hip turns up, a flame kneaded into an arrow in front of the stomach, held), `fire_bow_nock` and `fire_bow_off`, checked with `tools/pose_preview.py`; the pose layer's new `aim_arms` option makes the bow arms follow the look. The Avatar State's entrance cutscene `avatar_state` and the new Gale Cannon cutscene were shot in Blender and checked in storyboards. The bosses' attacks reuse fitting animations (Inferno Blast, Lightning Strike, Fire Slam, Puppet Master, Icefall, Crashing Wave). All implemented, not visually verified.

**Sounds**: new: the Fire Bow forming, drawing, at full draw, loosing, hitting a wall, reloading, nocking, put away and fizzling; Stomp Burst's crack and its dust; Gale Cannon's gathering and the strain before it fires; the Avatar State's entrance build-up; the glider's charging meter and its charged boost; the sea drawing back, being dragged into the tsunami, the tsunami slamming a cliff, the roar inside it and debris thudding; the bosses' fire breath, ring of fire, blood grab, slam, frost and whirlpool; each layered with vanilla sounds in its cue. Ocean's Wrath's call has no thunder any more. All implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen or heard in the game yet: implemented, not visually verified / not heard. Models and cutscenes were checked in Blender previews, poses in `tools/pose_preview.py`, the island in the voxel preview.
- The tsunami's columns are measured on each side from the ground it can see; a client far away whose chunks are not loaded draws those columns as if the ground were level. The underwater view is decided by the same shape the server uses, so in rare spots near the edges the two can disagree for a moment.
- The tsunami "fills" gaps by reaching its water down into them (drawn, and creatures there are caught); it does not place real water blocks (they would flow and stay behind).
- Tsunami debris breaks up into particles when the wave lets go of it; the torn blocks do not come back (only with mobGriefing on, as before).
- The Fire Bow's first-person view places the bow at the left fist with a fixed upright frame and the drawing hand is placed by hand; it may need tuning once seen.
- The glider's chase camera stops short of walls but can still clip foliage; front-facing third person keeps vanilla's camera.
- Hama's and Iroh's attacks reuse existing animations rather than new ones.

**Deviations**

- "Double click to make the glider appear" is vanilla's glide start: jump, then jump again in the air.
- The tsunami's depth (three times as thick) is its long back slope: the front face stays steep so it still reads as a breaking wave. Its crest therefore rises far ahead of the avatar (its back reaches to just in front of them), and the wave is tracked from farther away so it can be seen.
- Rising Slash's id `fire.rising_slash` is now `fire.fire_bow` (saved layouts and unlocks move over); its wall-of-fire projectile is removed.
- Elite mode's leftovers that other code had reused (the block-drawing helper) stay, used now for the tsunami's debris.

## Requests round 14 (Fire Bow in first person, gliding in third person, Stomp Burst's cracks and dust, the tsunami up close)

**Done** (decision 122)

- **Fire Bow in first person**: as big as others see it, held in both hands. The left arm reaches forward to the grip, the bow stands in front of you facing the way the beam flies, and the right hand draws the string back towards your eye (the new arrow forms on the string). The arms are placed so the shoulders stay out of view.
- **Fire Bow release sound**: much heavier: a sharp snap and crack, a deep boom dropping away and a roar of fire, layered with a fireball, a blast, a sonic crack and a sweep of flame.
- **Wind staff glider**: opening it in first person switches to vanilla's third person behind you, and landing switches back (unless you picked another view meanwhile; `client.gliderThirdPerson` turns it off). Round 13's chase camera is gone; the view still banks into turns and widens with speed. The glider is now drawn on your own body, held in both fists over your back (the glide pose's arms reach up and meet at the staff), so it turns, pitches and banks exactly with you and can no longer drift away from you in turns.
- **Stomp Burst cracks** follow the ground block by block: across each block's top, and down or up the face of a step; a step higher than two blocks, a drop or water ends a crack. Leaves and plants are looked through; a snow layer counts as ground.
- **Stomp Burst dust** bursts out half a second (10 ticks) after the stamp, with a blast of its own; until then only grit trickles out of the cracks. Then it jets out of every crack, narrow and fast where it leaves the ground and billowing as it climbs and slows, while the body of the cloud thickens behind the jets into a white mass you can barely see through: soft round puffs lit by the world instead of the see-through wind swirls. Particles shoot up out of the cracks when it bursts. The stun, the damage and the fog start with the dust.
- **Ocean's Wrath tsunami**:
  - It **lasts 30 s** instead of 16 and sinks back into the sea over its last 2.5 s.
  - It **stays visible as long as it exists**: the server now sends the wave to every player within 1000 blocks every tick and clients draw it from that. Before, it vanished as soon as its centre (hundreds of blocks out in front) left your view distance, which is most likely why it seemed to disappear too soon.
  - **Thinner, wider**: its back slope is about half as long (1.5 wave heights instead of 2.8); it is 720 wide instead of 520 and keeps its full height over more of its width; it bows forward in the middle as the model does (the water you can be caught in now matches what you see).
  - **Better looking**: a much finer model (96 x 180 instead of 64 x 110), its own water texture (flow lines up the face, swells, a faint net of light, glints), deeper colours (a dark blue body, turquoise where the light comes through the lip, lace foam on the crest, foam streaks down the face); the faint mist pass round it is subtler.
  - **Tears up more**: patches of the loose ground along its front (soil, sand, gravel, clay, snow; 6 % of the columns, two blocks deep), a third of it carried along; more of what it tears off is carried (45 %, up to 160 pieces). **Whole trees** go: the logs and the leaves within four blocks of them are torn out together (with a creak, a split and roots ripping) and tumble slowly along inside the wave as one tree, hitting whoever they roll into; up to 24 trees a wave.
- **`/bending debug tsunami [distance]`**: a full-size test wave rises with its front 40 (or `distance`) blocks in front of you and rolls at you. It catches and tumbles you too (without hurting you, it is your own) so you can see what being inside it is like; everything else it does as a real one.

**Animations**: `air/staff_glide` reworked: the raised arms swing inward and meet at the staff over the back. The Fire Bow's first-person arms are placed in code (`CombatArms`), shoulder to fist. Implemented, not visually verified.

**Sounds**: new `air.stomp_spray` (the dust bursting out of the cracks: a thump and a pressurised blast settling into a roar) and `water.tree_torn` (a tree torn out: creaking, splitting, roots ripping, with a splash); `fire.bow_release` remade (see above). Implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen or heard in the game yet: implemented, not visually verified / not heard. The tsunami model was checked in Blender previews, the stomp dust's puff texture and the tsunami texture as images, the glide pose in `tools/pose_preview.py`.
- The finer tsunami (about 35,000 triangles, drawn twice) costs more to draw; on a weak machine the frame rate may drop while a wave is in view.
- Between the server's messages the tsunami is moved on at its steady speed; on a lagging connection it can jump by a block.
- Each client still measures the gaps under the tsunami from its own loaded chunks; far away, unloaded ground counts as level.
- Whole trees: at most 8 tree searches a tick; a tree bigger than 320 blocks (or 80 logs: giant jungle and dark oak trees), a log build without leaves, or a protected block in it is torn block by block as before. In a dense forest the leaves of a neighbour within four blocks may go with the tree. Torn blocks never come back (with mobGriefing off nothing is torn, as before).
- Torn blocks are removed through the block budget (256 changes a tick); in a big forest that queue can lag a little behind the wave, so a block can linger a moment after its debris was lifted.
- The glider's grip position is worked out from the glide pose; another mod that changes the player model could move the hands off it.

**Deviations**

- "Too thick, but it should be wider": thinner front to back (the back slope half as long) and wider, at full height over more of its width; the height stays 130.
- The test tsunami does not hurt its caller (it only catches and tumbles them), so the inside can be watched without dying; it hurts every other creature as a real one does.
- "Use the vanilla third person": the glide switches to vanilla's third-person back view and the chase camera is removed; the view's bank into turns and its widening with speed stay.

## Requests round 15 (the tsunami full of debris)

**Done** (decision 123)

- **Far more is carried**: 85 % of what the tsunami tears off (was 45 %), torn ground in 14 % of the columns along its front (was 6 %), 70 % of that ground carried (was 35 %); twice as many tree searches a tick (16), so it gets through a forest without skipping trees. Up to 320 blocks and 48 whole trees ride in the wave at once; when it is full, the oldest pieces break up to make room, so there is always fresh debris and the wave keeps tearing new things away.
- **Where you can see it**: the debris no longer hides inside the body of the wave. Most of it churns at the foot of the face, rolling over and over just in front of it, so whoever the wave rolls at sees trees and blocks tumbling towards them; about a third is carried up the face, over the lip and down in front again in big loops, trees too.
- **Inside it**: whoever is caught gets twelve pieces swirling round them, 2.6-6 blocks away, one of them a tree when there is one: the nearest pieces from the foot come over, and if there are too few the ground under them is torn up for more. You can see 9 blocks inside it (was 6), enough to see them go round you.
- Torn blocks can be seen from farther away (tracked up to 16 chunks, was 10).

**Animations**: none new (the debris turns as before: single blocks spin fast, trees roll slowly).

**Sounds**: none new (trees torn out, debris thuds and the underwater roar as before). Implemented, not heard.

**Not done / known issues**

- Nothing of this round has been seen in the game yet: implemented, not visually verified.
- Many trees in the wave at once (up to 48) cost frame rate to draw, and hundreds of moving pieces cost some network traffic; lower `maxTrees` and `maxDebris` if it stutters.
- A piece swirling round someone inside can bump into them now and then (hurting them, as before).
- With mobGriefing off nothing is torn, so there is no debris at all (as before).

**Deviations**

- The chaos comes from the wave's own torn blocks and trees (none are made up), so a wave rolling over bare stone carries little.

## Requests round 16 (Ocean's Wrath's wave vanishing)

**Done** (decision 124)

- **The wave no longer vanishes at random.** Two causes, both fixed:
  - **It froze far away.** Minecraft only runs entities near players (the simulation distance, about 10-12 chunks). The wave's middle rises some 230 blocks in front of the avatar and rolls away, so depending on the direction you faced it stopped moving the moment it was cast or soon after, stopped being sent to the clients and disappeared, and was later unloaded. The wave now keeps the chunks round its middle loaded and running wherever it rolls (a chunk ticket, the way a thrown ender pearl does), so it lives its full 30 s.
  - **The move took it down with it.** Ocean's Wrath stayed running for the wave's whole life, and if the move was cut short in that time (fighting mode switched off, stunned, burned out, ...) it threw the wave away. Now the move ends as soon as the avatar has thrown the wave (the release animation, about a second), and a risen wave always rolls on by itself.
- A client that misses the wave's updates for a moment (a lag spike) keeps showing it for 3 s instead of 1 before forgetting it; the server still says when it is really gone.

**Animations**: none new.

**Sounds**: none new.

**Not done / known issues**

- Not tested in the game yet: implemented, not visually verified.
- While it rolls, the wave keeps a 7 x 7 chunk area round its middle loaded and running, and rolling into land nobody has visited makes the server generate it (as an ender pearl or elytra flight would).
- The wave still ends early when every part of it has run into cliffs 40 blocks above its level (as designed: it sinks there).

**Deviations**

- None.

## Requests round 17 (fire daggers, the phoenix, beam clashes, the tsunami's width, a config that follows the defaults)

**Done** (decision 125)

- **Why earlier changes may not have shown in your game.** Your `config/avatarbending.json` kept every number it was first written with. Later versions changed many defaults (the tsunami's width three times, the phoenix's crater three times), but a file from an older version kept its old numbers: a file written when you first played would still say a tsunami 300 wide and 200 high and a phoenix crater of 5 blocks, whatever the newer versions shipped (I could not see your file, but that is what those versions wrote, and it fits what you kept asking for). From this version on, every value you never changed follows its new default, and values you set yourself stay. Nothing to do: it happens by itself the first time this version starts (the log says how many values were brought up to date).
- **Fire Daggers**
  - A new blade, modelled in Blender after your picture 9: a thin curved blade of fire with a white-hot core in an orange glow (blue for blue fire), slightly wavy, ending in a wisp, with a small cross-guard of flame at the fist.
  - It never sits still: a wave runs down the blade, flames flow along its back and die away, the wisps at the point whip about, its length breathes and its glow flickers. It grows out of the fist when you light the daggers and shrinks back in when you put them out.
  - In the guard the blades lie back along the outside of your forearms, like in the picture. When you stab, the blade whips round to point at the target.
  - The combo is now four stabs instead of two slashes and a thrust: (1) a quick stab with the front hand, (2) a deep lunge with the rear hand that carries you a step forward, (3) an overhand plunge, the blade flipped into a reverse grip and brought down point first, (4) the finisher: both blades drawn back to the hips, driven in side by side, then torn apart sideways. The finisher hits twice: the thrust, then the rip that throws the target off.
  - Stabs only reach what is nearly straight in front of you (80 degrees); the rip catches everything in front (130 degrees).
  - First person: each of the four has its own motion, and the blades sweep outwards from your fists at rest and whip to the crosshair when you stab.
- **Phoenix Dive**
  - A real phoenix, modelled in Blender: a hooked beak, a long curved neck, a crest of plumes, big wings with separate flame feathers (long splayed ones at the tips), tucked talons, and a train of nine long tail plumes.
  - It flies like a bird: a full wing beat (down quicker than up, the wing tips trailing, every feather bending), it beats faster when it climbs, banks into its turns, and folds its wings back into a stoop when it dives. When you shape it, it swells out of your hands and opens its wings. It leaves a trail of flames and embers.
  - The view sits further behind it (13 blocks) so you see the whole bird.
  - The explosion destroys far more: the crater is 64 blocks across (was 45) and now breaks nearly everything, obsidian included. From the crater a blast wave rolls out to 130 blocks in under two seconds: trees and plants are gone, walls and buildings are torn down from the side facing the blast, slopes facing it are scoured, the ground is left burnt and burning, and creatures out there are burnt and thrown. A wall of fire races out with it, with more fireballs, more flying rock and burning debris raining down.
- **Beam clashes**
  - The beams are streams of their element now (they were rows of balls): a rushing sheath, a bright core, a glow and wisps twisting round them.
  - A beam is as thick as its blast is strong and as much of the line as it holds: the side that is winning swells, the other thins and starts to waver. Each push sends a surge of light down your beam.
  - The clash point: a white-hot core, a disc of light, shock rings, spray thrown back at both benders and crackling arcs; it flares with every surge.
  - A stronger blast (noon, full moon, the Avatar State) shows and matters more: the meter says who has it, and it pushes the clash point by itself, so the weaker side has to out-mash it just to hold.
  - The benders play the struggle: braced when even, leaning in and driving forward when ahead, bent backwards with shaking arms when behind. When it is decided, the winner thrusts once more and the loser is blown off their feet.
  - The finish stays on screen for a second and a half: the loser's beam collapses, the winner's swells and drives through them and on, with a burst where they stood, a flash and the ground shaking. The meter then says how it went.
- **Ocean's Wrath**: the wave is 2400 blocks wide (was 720). From the front it is a wall of water from one end of the horizon to the other: you cannot see its ends. Its in-game description is corrected too (it still said 200 high, 130 wide and a thunderstorm).
- Fixed: the tsunami's sunken parts were drawn mirrored (a cliff on its left made the water drop on its right).

**Animations** (implemented, not visually verified; poses checked offline with `tools/pose_preview.py`, models in Blender's renders: `tools/blender/previews/fire_dagger.jpg`, `phoenix.jpg`, `tsunami.jpg`)

- `fire/fire_daggers_combo_1..4` (new: lead stab, lunge, plunge, finisher), `fire_daggers_loop`, `_start`, `_end` (reworked, with blade tracks).
- `common/clash_hold`, `clash_drive`, `clash_buckle` (loops), `clash_win`, `clash_lose`.
- The dagger blade's 16-frame loop; the phoenix's 24-frame wing beat and 12-frame stoop.

**Sounds** (implemented, not heard)

- New cues made of the existing dagger and fire sounds: `fire.dagger_stab` (stabs 1 and 2: short and sharp), `fire.dagger_plunge` (heavier), `fire.dagger_rip` (the tearing apart). No new sound files.
- The clash and the phoenix use their existing sounds.

**Not done / known issues**

- Nothing of this round has been seen in the game: the blades' angles in the hands (third and first person), the phoenix's banking direction and the clash's new look are worked out offline.
- Minecraft arms cannot bend, so a stab is the whole arm swinging up from the hip with the blade held on the target; in the guard the blades trail past the shoulders.
- The blast wave is heavy: about 40,000 columns are checked over 36 ticks and tens of thousands of blocks can change. Lower `scorchRadius` if a server struggles. It only touches loaded chunks, and nothing at all with mobGriefing off.
- The blast wave cannot tell a house from a hill: it tears away what faces it, so a cliff facing the blast is scoured too (up to 10 blocks deep at the crater, less further out).
- The clash's struggle poses follow where each bender looks; a player looking away from the other bender pushes in that direction.
- A config value you had deliberately set to exactly one of its old default values is treated as unchanged the first time this version starts (it could not be told apart); set it again if that happens.
- The tsunami is drawn only within your view distance plus 96 blocks, so from very far off (beyond that) you would not see its far parts even if nothing else hid them.

**Deviations**

- The daggers' combo has four strikes, not three, and its finisher hits twice.
- The stronger blast pushing by itself is a rule change, not only a look: an empowered beam now wins a clash in which nobody mashes.
- The phoenix's blast wave also hurts and throws creatures beyond the fireball (up to 130 blocks), which the old explosion did not.


## Requests round 18 (the Koizilla: the base)

**Done** (decision 126)

- **The Koizilla**: the merge of a bender and La, the ocean spirit. A giant of glowing water, 100 blocks tall (`koizilla.height`), modelled and rigged in Blender: a koi's head with barbels, cheek fins and a crest, a deep chest on a narrow waist, long arms with webbed three-fingered hands, and below the hips a column of water that flares into a skirt of waves. An original design; the show is only the reference.
- **Getting it**: `/bending creative koizilla @s` (add `false` to take it away). While you can transform, pixel waves lap round your ability bar; in the form they stand higher and brighter.
- **Transforming**: press `B` (Options → Controls → "Become the Koizilla"). La swims twice round you, climbing from your feet to your head, swims up high above you and dives into your head. The impact is a burst of light that swells until it hides everything; out of it the giant rises (34 ticks) with you carried up in its chest. You get a short cutscene of it and cannot be hurt until the giant stands. You need an element and the open sky above you.
- **In the form**
  - You float in the middle of its chest, visible through the water, and you glow like in the Avatar State. The giant has a light-blue spirit glow: its whole body shines, with soft light on its eyes, its mouth, the core round you and its hands when it strikes.
  - The view switches to third person by itself, far behind the giant (130 blocks); F5 still switches to first person, where you see its arms.
  - Third person has no crosshair, so a small ring of light marks the spot you look at (where a fist would land).
  - 70 percent damage resistance (`koizilla.damageTaken` 0.3), 180 more health, slow healing (0.4 a second). No items: nothing can be used, eaten, attacked or broken with your own hands, and the item hotbar is hidden. Nothing can freeze, hold, bloodbend, push or carry the giant.
  - It can be hit: six big boxes from its foot to its head pass every hit on to you, so swords, arrows and every bending attack that touches the body count.
  - Your fighting slots 1-4 are its four moves; nothing else (no bending of your own, no Avatar State moves).
  - **Sneak three times quickly** to end the form. It also ends when you die or leave. You are set down on the ground under it.
- **Move 1, Fists of the Ocean** (no cooldown): click to punch at what you look at, one fist then the other. Look down (38 degrees or more) and click: both fists come down on the ground. Hold the button: it grabs. With a creature under the crosshair it takes the creature into its hand; otherwise it tears a piece out of the ground, a lump about 12 blocks across made of the real blocks, still joined as they lay. Click again to throw what it holds at what you look at.
  - The ground breaks the way the blow fell: a punch drives an oval pit into whatever it hits, along the blow, and throws the pit's rim out as falling blocks; a smash leaves a bowl under each fist with cracks running out, and a ring of force tears up trees and loose things round it; the thrown lump blasts a crater and scatters some of its own blocks; a thrown creature leaves a small crater where it lands.
- **Move 2, Ocean's Wrath**: the Avatar State's tsunami (same wave, same numbers), raised by the giant: arms up, then both palms thrown forward. 45 seconds' cooldown.
- **Move 3, Koizilla's Domain**: a cutscene on your screen (the giant raises its hands, then a view from high behind it), and a ring of glowing water rises 200 blocks out and 150 high. Whoever is in the wall's water takes damage for every tick they stay (dealt every half second) and is pushed back towards the middle. It stands 45 seconds, or until the form ends. No tsunami can be raised inside it (the Avatar's Ocean's Wrath neither). 60 seconds' cooldown.
- **Move 4, Glacier Spikes**: six massive spikes of ice burst out of the ground where you look, each 20 to 36 blocks long, leaning any way (up to 58 degrees from upright), made of real ice blocks. Whoever one grows into takes 34 damage and is thrown. The ice crumbles after 7.5 seconds. 10 seconds' cooldown.
- **Water passive**: where the giant stands in a large body of water it sinks to its waist and swims three times as fast (1.7 against 0.55 blocks a tick). Nothing of it is drawn below the water. Where it comes out of the water, water clings to it: a thicker, paler skin from the surface up, swollen at the waterline, thinning into slow uneven tongues that end at its stomach.
- **Fixed on the way**: bursts, shakes, impact frames and cutscenes were dropped on a client whose camera was more than 48 blocks from them (`client.fxCullDistance`). Shakes, impact frames and cutscenes are now never dropped for distance (they fade with distance themselves), so far-off giant impacts shake the screen as their radius says.

**Animations** (implemented, not visually verified; the rig's poses checked in Blender: `tools/blender/previews/koizilla.jpg`; cutscene storyboards: `cutscene_koizilla_transform.jpg`, `cutscene_koizilla_domain.jpg`)

- The giant is posed by code, not keyframe files (`client/render/KoizillaPoser`): every motion is aimed at the point you looked at. Standing (breathing, crest and barbels swaying, leaning into its walk, lying forward when it swims), holding, punch (wind-up, drive, hold, recover), two-fisted smash, grab, throw, the raised arms and the push of Ocean's Wrath, the domain's raised arms, the spikes' sweep and upward jerk. Its head follows your eyes.
- Damage, sound and broken ground land on the tick the fist arrives (`punchHitTick`, `smashHitTick`, `grabTakeTick`, `throwReleaseTick`, `castTicks`).
- `koizilla/transform` (new, the player): the head turns after La, the arms open, the head goes back and the arms wide as it dives.
- Two new cutscene camera tracks: `koizilla_transform` (150 ticks), `koizilla_domain` (110 ticks).

**Sounds** (implemented, not heard)

- 19 new cues, all layers of sounds the mod already has, pitched low for a giant: `koizilla.transform`, `flash`, `rise`, `revert`, `swing`, `punch_hit`, `smash_hit`, `grab`, `tear`, `throw`, `chunk_impact`, `hit_confirm`, `domain_cast`, `domain_rise`, `domain_fall`, `domain_burn`, `spikes_cast`, `spikes`, `spike_hit`. No new sound files.

**Not done / known issues**

- Nothing of this round has been seen in the game. The model, its poses and the cutscene cameras were checked in Blender's renders; the in-game renderer (the waterline, the clinging water, the glow, the first-person arms), the camera and the HUD are untested by eye.
- This is the base. Not in it: a way to earn the form in survival (only the command), the player's own body mirroring the giant's moves inside the chest, footsteps or damage from the giant walking through things (it passes through terrain and stands on the average ground under it).
- The domain's wall is not made of water blocks (it would be about half a million): it is drawn as one sheet, and its water is a rule (damage and a push), so you cannot swim in it and it does not put out fire or stop arrows.
- The giant needs the open sky: it cannot be summoned under a roof, in a cave or in the Spirit World, and it stands on the highest ground of a place (in the Nether that is the roof).
- A held creature rides in the giant's hand; a player held there cannot get out by sneaking. It is dropped after 15 seconds if not thrown.
- With `mobGriefing` off (or `world.bendingGriefing` false) nothing breaks: the lump in the hand is then a copy of the ground, which stays.
- Vanilla food regeneration still works on top of the giant's slow healing (you cannot eat, so it only lasts as long as your hunger bar does).
- Particles are too small to see from the giant's camera, so its blows are drawn as crowns of water and light at their own size; the particles are for whoever stands near.

**Deviations**

- "Damage per tick" in the domain's wall is dealt in one piece every ten ticks: a creature that was just hurt ignores hits for half a second, so damage every tick would mostly be lost.
- The form does not put you in the real Avatar State (no power budget, no timer): you only glow like it, and the Avatar State's own moves are replaced by the giant's four. Because you count as glowing in the Avatar State, its damage and knockback multipliers (`avatar.stateDamageMultiplier`, `avatar.stateKnockbackMultiplier`) apply to the giant's blows on top of the numbers in `abilities.koizilla`.
- The transformation plays a cutscene on your own screen (you asked for the cutscene only for the domain): without it you would not see La circle you.
- Ability 2 has its own cooldown (45 seconds) instead of the Avatar State's power budget.
- "ultracode" is not something this session has; the round was built directly.

## Requests round 19 (the Koizilla: a better model, solid with a spirit glow, better moves)

**Done** (decision 127)

- **A new model, after your three pictures** (they were only the reference; the model is our own). It is one smooth body now, not a set of tubes:
  - **Head and shoulders:** a broad koi head sunk between hunched shoulders with no neck, the hump of the back rising behind it.
  - **Face:** an angry brow, slanted white glowing eyes in a dark mask, and the diamond on the forehead with its white outline.
  - **Whiskers:** thin white whiskers sweep out from the upper lip and hang down like a moustache, and one hangs from the chin.
  - **Crest and fins:** a crest of flame-like spikes, two small horns, and a ridge of fins down the back.
  - **Arms and hands:** long heavy arms with water dripping off them, and three clawed, webbed fingers and a thumb on each hand.
  - **Skin:** light-blue, covered in darker spots.
  - **Chest:** a hollow where you float behind a swirling skin of water.
  - **Lower body:** a column of water that breaks into a skirt of curling waves at the ground.
  - **Detail:** about 36,000 triangles (it was 4,000), with a painted texture of 1024 × 1024 pixels.
- **No more seeing the sky and the sea through it.** The body was drawn see-through, and in 26.3 see-through models neither hide what is behind them nor what is drawn after them (clouds, water). It is drawn solid now.
- **The spirit's glow:**
  - the eyes, the markings, the whiskers, the edges of the crest, the claws and the swirl in the chest shine, pulsing slowly;
  - a light-blue glow runs round its outline, wherever the body turns away from you, like in the pictures;
  - a shimmer of water ripples runs down its whole body;
  - soft light hangs on its eyes, mouth, core and striking hands, with a faint haze round it;
  - it lights the ground round its feet and its hands.
- **All glows in the mod were darkening instead of lighting.** In 26.3 the render type the mod used for soft light blends colours instead of adding them, so dim glows laid a dark haze over things. They now always brighten. This also improves the glow round Fire Daggers, the phoenix and beam clashes.
- **Better animations:**
  - **Alive at rest:** it breathes, flexes its fingers and glances about.
  - **Walking:** it heaves with every stride, leans into its walk, swings its arms against it and banks into turns.
  - **Swimming:** it pulls itself through the water with a breaststroke.
  - **Every blow:** a wind-up, a fast drive, a moment held on the impact (trembling with it), follow-through and recovery. The smash bounces off the ground, the throw follows through across the body, and in the domain the arms strain and shake as the walls rise.
  - **Reactions:** it flinches when hit, its head follows your view with a little lag, and its whiskers and crest swing and sway with its movements.
- **Blows land on the tick they hit.** The fists used to arrive about two ticks after the damage, the craters and the sound (every pose was smoothed from frame to frame, which lags a fast blow). Now only changes that would jump are blended: a new move, taking or letting go of something, going into or out of the water.
- **It reaches the ground.** A smash or a grab at the ground before it used to stop about ten blocks above it. When bowing is not enough, it now sinks into its own column of water (the column squashes, its hips come down) until its fists reach.
- **A smash lands where you look at the ground**, between 18 and 48 blocks out from its middle, where its fists reach. Looking at ground further out than its fists reach used to aim the blow at a point in the air.
- **The camera looks over its head.** The body is solid now, so from the old place (below its head) its back hid everything in front of it. The camera is now 38 blocks above your eyes (was 18) and 86 blocks back: the crosshair passes just over the giant's crest, with its head and shoulders below it, and it comes closer at short view distances so the giant never fades into the fog.
- **You stay in its chest.** When it bowed deep into a blow you were left hanging where its chest had been, up to 24 blocks away (or inside its back). Now you go with its chest on every player's screen, and a creature in its hand goes with the hand. The camera behind it stays steady.
- **Faster on land:** 1.2 blocks a tick (was 0.55), and it gathers speed quicker.
- **The third-person camera is closer** (80 blocks behind instead of 130), so the giant is never in the fog at an ordinary view distance.
- **Fists of the Ocean:**
  - a glowing trail of water behind every striking fist;
  - a ring of force racing over the ground, cracks, and rubble of the very block that was hit;
  - dust rolling out from smashes, tearing ground out, and the thrown lump landing;
  - a lump in the hand crumbles and drips, and a thrown lump trails debris and water;
  - a creature in its hand is held in a swirling bubble of water.
- **Koizilla's Domain:**
  - **Shape:** it is no longer a thin sheet. A sheer wall of water stands 200 blocks out and 150 high on the inside, its crest white with foam, and from the crest a long slope runs down outwards to the ground (210 blocks wide by default).
  - **Rising and falling:** it rises out of the ground with its slope spreading as it climbs. When it ends it slumps outwards and runs away. Spray blows off the crest.
  - **Who gets pushed where:** if you came into the water from inside, you are pushed back in and down. If you came from outside, you are washed back down the slope.
- **Glacier Spikes:**
  - **Cooldown:** half a second (was 10 seconds). The ice now lives on its own, so you can cast again while the last spikes are still growing.
  - **Frost line:** a line of frost runs through the ground to the spot first.
  - **Crystal clusters:** they burst out instead of cones. Each has a six-sided main crystal turned its own way, with three smaller crystals round its foot.
  - **Materials:** blue ice at the heart, packed ice round it, and neither melts. The ground round them is frosted with snow.
  - **Hits:** whoever is hit is slowed too. Ice shards, cold mist, cracks and a frost ring burst out with each cluster.
  - **The gesture:** the hand sweeps low towards the spot, then rips upwards beside the body (it used to come up across its face).
  - **Block limit:** all the standing ice together is kept under 14,000 blocks; past that, the oldest casts crumble early.

**Animations** (implemented, not visually verified; the model and the poses checked in Blender's renders: `tools/blender/previews/koizilla.jpg`)

- The giant's motions are all code (`client/render/KoizillaPoser`): standing, walking, swimming, holding, punch, smash, grab, throw, the raised arms and push of Ocean's Wrath, the domain, the spikes. Secondary motion (whiskers, crest, flinch, head lag) runs on springs per giant on each client.
- **Seen in the game for the first time:** the build can now start a real Minecraft client on GitHub (no screen, software graphics), turn a player into the Koizilla and take screenshots: from behind and from the front, by day and at night, a punch, a smash, Glacier Spikes and the domain. They showed the solid body and the glow working, the face as in your pictures, and four things that were fixed: the fists' trails looked like white beams of light (now a short blue smear), the light in a striking hand was a white sun (now a smaller blue glow), the camera's view was blocked by the giant's back, and at a short view distance the giant faded into the fog.
- **Checked outside the game:** the game's own animation code was run outside Minecraft (`tools/koizilla_frames`) through every move at the real timings, and 24 moments were rendered, from each wind-up to the tick each blow lands. The punch, the grab and the smash now put the fist within two blocks of their target on that tick. This is what found the late fists, the smashes stopping above the ground and the rider left behind. The colours, glow and lighting in the game are still unseen.
- Damage, sound and broken ground still land on the tick the fist arrives (the server's `*HitTick` numbers).

**Sounds** (implemented, not heard)

- One new cue, `koizilla.spike_grow` (each crystal cluster bursting out: deep glass, rock and crystal). The rest use the round 18 cues.

**Not done / known issues**

- Nothing of this round has been seen in the game: the solid body, the glow passes (glow map, outline, shimmer), the colours, the trails, the domain's new shape and the crystals are worked out offline; only the model was looked at, in Blender.
- The giant now draws its body several times a frame (the body, its glow, its outline, the shimmer: about 36,000 triangles each, the outline and shimmer only where they show). On a weak computer that may cost frames; `koizilla.shimmer` false and a smaller `koizilla.glowDistance` cut it down.
- In the domain the push depends on where you first touched its water: someone who walks round the outside and then up the slope is treated as an outsider.
- The giant still has no survival way to be earned (only the command) and still passes through terrain.
- From the camera behind it, the giant's body still hides the ground right in front of it: look down to see where a smash lands (the crosshair then passes over its head), or use F5.
- The in-game screenshots are taken with software graphics on a flat test world at view distance 8: the domain's walls, 200 blocks out, lie in the fog there and have not been seen yet; sounds are off in that test.

**Deviations**

- The model follows the pictures in its features (face, markings, whiskers, crest, spots, the hollow in the chest), but it is our own sculpt, as the art rule says.
- The giant's skin is painted (a texture) instead of being coloured per corner as before; the old water texture is only used for its skirt and the clinging water now.
- Glacier Spikes was made of ice blocks with regular ice at the tips; regular ice melts near light, which would have left water behind, so the tips are packed ice now.

## Requests round 20 (the spirit wilds, Wan Shi Tong's library, Koh, the Koizilla's new moves, Fire Jet, better fire and air)

**Done** (decision 128)

- **Fixes:**
  - **Blue fire after dying:** most abilities went back to red after a death. The game sent your bending data before your blue-fire look, so the client used red; both are now sent again just after you respawn.
  - **Hama** only appears on full-moon nights.
  - **Beam clash:** pressing space pushes your beam and no longer makes you jump.
  - **Bending against mobs hits harder.** Players and benders still take the same low damage that ignores armour (so nobody is one-shot), but every other creature takes double, and big game (wither, ender dragon, warden, elder guardian, enderman, ravager, iron golem and more, in the `avatarbending:big_game` tag) takes 3.5 times. Anything with more than 60 health takes up to 2.5 times more again the more health it has, so bosses from other mods count too (`combat.mobs`).
  - **Wild spirits** could not be made at all: the game asked a spirit what kind it was before it had been told, so making one failed (the first spirit to appear would have stopped the server, and `/summon` refused them). They are made properly now, and the server test makes every kind.
  - **Wan Shi Tong** can be removed with `/kill` like any creature (the library calls him back).
  - **`/bending creative clash`** now works outside fighting mode too: it turns fighting mode on (before, your beam stopped at once and the dummy never fired back).
  - **The water form's missing setting** (`staminaPerSecond`) is in the config; the server logged an error each time the form began.
  - **The fog's dark haze** round someone far gone is for others to see: it no longer floats in front of your own eyes as a black blot.
  - **Fire Jet's flames** are drawn for any flyer (a bender NPC too), not only players.
  - **The mod's blocks were never solid in 26.3** (this was hidden since the move to 26.3): the game builds the solidity of vanilla's blocks only. Water could wash the mod's blocks away like flowers, and the game looked straight through them for the ground: in the spirit wilds creatures were placed under the floor. All the mod's blocks are solid now, and the game sees them as ground (in 26.3 a block must also be in a list for that, or the spirit wilds' structures would have been buried at the bottom of the world).
- **Fire, higher quality** (not the Fire Bow): every fire effect is redrawn with smooth painted sprites instead of Minecraft's square particles. Flames lick and curl (an animated flame), there is smoke and glowing cores, and sparks streak along their flight.
  - **Fireball and Fire Slam** are churning balls of flame with a white-hot heart, a halo and streaming flames.
  - **Flame Stream** is a stream of fire, **Flame Guard** a ring of fire, and **Fire Daggers** have real flames on the blades.
  - Impacts leave scorch marks.
- **Air, higher quality** (not Stomp Burst):
  - **Gust, Gale Slash, Staff Slash and Sky Tempest's slices** are walls and crescent blades of wind with streaks.
  - **The Twister** is a funnel of spiralling wind.
  - **Wind Sphere and Air Scooter** are shimmering balls of air with wheeling bands.
  - **Vortex Beam** is a spiral tunnel.
  - **Sky Tempest** launches you out of a vortex, and a storm turns round you while you hover.
  - Impacts send out shock rings and dust.
- **Beam clash, rebuilt:**
  - the beams are curtains of flame and bands of wind round a white-hot core;
  - where they meet there is a turning star of light, with rings racing along the line;
  - sparks, flame and wind fly off every tick, and every push of space sends a surge;
  - it ends in a soft blast.
- **Fire Jet** replaces Crescent Kick (it takes its slot). Hold it: fire roars a block or two out of each foot (bigger since the first in-game pictures) and you fly where you look, faster the longer you fly, up to a cap. Crashing into a block or a creature at speed (or slamming into the ground) leaves a crater and a blast of fire; the faster you were, the bigger both are and the more it hurts. You take no fall damage from the flight.
- **The Koizilla:**
  - **Spirit bar:** a bar over the hotbar runs down while you are the Koizilla (4 minutes, faster in water form). When it is empty you change back into yourself. Its big moves cost some of it too.
  - **Hotbar waves:** new painted waves behind the hotbar show that you can transform (the old pixel waves are gone).
  - **Water Form (slot 5):** you pour into a mass of living water with La's blue light in it, for travelling: fast on land, faster in water, no fall damage.
    - **Shape:** it never keeps one shape. On the ground it slumps into a low mound whose edge bulges out and draws in all the time, its top heaving (the first in-game pictures showed a ball). It flows round whatever is near and leans and squashes as it moves.
    - **Size:** scroll to make it bigger or smaller, from 4 × 3 blocks to 70 × 40 (and up to 18 high).
    - **Gaps:** it squeezes through any gap you could fit through lying down, even a 1 × 1 hole.
    - **In water:** the water is invisible and only the blue light shows; you see its outline so you can steer.
    - **Hits:** it can be attacked.
    - **Becoming the giant again:** use it again where the sky is open and the water grows back into the giant.
  - **Whirlpool** (only while swimming in deep water): a huge whirlpool opens where you look. It drags everything round and in and pulls it under at its eye, and it hurts whatever it holds, most at the eye. It never takes you.
  - **Spirit Regeneration:** hold still for a moment. The water round you is drawn into La's light and the spirit bar fills, by more the more water there is.
- **The spirit wilds**, a new spirit world under the overworld, open to everyone.
  - **Getting there:** break through the bedrock and fall. About 300 blocks down you are in the spirit wilds, still falling, and you land unhurt. The void does not hurt you on the way. The overworld's chunks are not loaded twice: you really change world when you pass y -215.
  - **Building:** you can build and break blocks only between y -365 and -216.
  - **Getting out:** fly back up, or ask Wan Shi Tong.
  - **The land:** wide rolling plains of glowing spirit turf (a calmer moss since the first in-game pictures, where it looked like static) with pale grass, lilies and glowing caps, golden dunes round Wan Shi Tong's library, and the Fog of Lost Souls. 26 blocks of its own.
- **The Fog of Lost Souls**, a grey stone valley in thick fog with curled stone spikes on its sides.
  - **The meter:** while you are in it, an insanity meter fills over your hotbar. The higher it gets, the slower you walk, the more your view shakes and sways, and later the world warps. Others see it on you: a dark haze and a twitching head.
  - **Possessed:** at full you are possessed and lose almost half a heart every half second until you bring it down.
  - **Bringing it down:** eat or drink.
    - Cooked meat helps a fair bit; fish (even cooked) hardly.
    - A golden apple helps a lot, and an enchanted golden apple clears it all.
    - The same food helps less each time you eat it again. It only slowly helps fully again: the longer you kept eating one thing, the longer that takes.
  - **Leaving:** the meter goes away when you leave the fog.
  - **Lost souls** wander the fog, staring at the ground: grey, hollow-eyed, possessed.
- **Potion of Peaceful:**
  - **What it does:** it calms the fog's madness a great deal and keeps it rising much slower for a while.
  - **Where to find it:** chests in shipwrecks, Hama's village, Kyoshi Island, the Fire Nation wreck and a new chest in the Water Tribe's ice houses.
  - **Brewing:** an awkward potion and a moss block; a flower (or redstone) makes it last longer.
- **Wild spirits**, which attack you if you come close (they do not see far):
  - the **lantern wisp** flares and blinds;
  - the **hollow stag** charges with its antlers;
  - the **ink serpent** swims through the air, spits blinding ink and bites;
  - the **mask watcher** blinks behind you, weakens you and drains your life;
  - the **stone crab** slams the ground and slows you.
- **Wan Shi Tong's library**, a domed palace half buried in the dunes, its great library inside and under it.
  - **The treasure:** four hidden chests of the best loot there is (maxed netherite arms and armour, a perfect bow, diamonds and their blocks, netherite, golden apples, the best enchanted books), not too much of it.
  - **The guardian:** Wan Shi Tong, an owl two and a half times your height, watches over it from the central hall. Take anything and he tells you ("Pff, you can look at it, but I won't let you leave with it", and seven more lines).
  - **The seal:** while anything of his is out of its chests, his seal closes the doorway and the dome with glowing glyph stone. Put everything back and it opens again.
  - **Nothing gets out**, however you try:
    - crafting it into something else (with or without your own things) makes that his too;
    - a bundle or a shulker box holding it is his;
    - dropping it, throwing it or handing it to a creature keeps the library sealed;
    - you cannot break, dig through, build on or bend the library;
    - inside, you cannot place blocks, buckets, boats or carts, throw pearls or eat chorus fruit;
    - dying with it sends it back to its chest;
    - and anything of his found on anyone outside the library goes straight back to its chest.
  - **The way home:** climb to the dome room, a half-hollow ball at the top. He flies up after you, and if you talk to him (and carry nothing of his) he carries you up to the overworld. If you come with treasure, the dome is sealed too. This is the way out of the spirit wilds for those who cannot fly.
- **Koh's lair:** a cave entrance in the spirit wilds leads into a huge cavern with a giant dead twisted tree. Koh, the Face Stealer, lives there: a vast pale centipede of a spirit with a human mask for a face. A low drone plays in the lair.
  - **He comes for you:** he crawls closer, circles you and starts to whisper to you in the chat. Your heart beats in your ears.
  - **Show him nothing.** Any of these is showing emotion:
    - breaking into a sprint without walking first, or stopping dead from a sprint (slow down to a walk first, then stop);
    - jerking your view around (move it smoothly);
    - not pressing in time a key he flashes on your screen, or pressing the wrong one;
    - attacking him while he talks.
  - **His scares:** his face suddenly right before yours, a sudden rush at you, or a burst of keys one after another. The time to press them shrinks as he goes on.
  - **Lose and he takes your face:** a jumpscare (his face fills your screen with a scream), then your face is blank skin for everyone to see. You are blind and cannot eat or drink, for 3 minutes or until you beat him.
  - **Last through everything he says** and he lets you go.
  - **Questions:** right-click him while he talks to ask him things:
    - where the nearest library of Wan Shi Tong is (he gives the coordinates);
    - for the Avatar only, about Tui and La. He tells you of them and, if you ask, the secret of reaching them.
  - **Tui and La's spirit world is closed until Koh has told you that secret.**
  - **Fighting him:** attack him before he starts to talk and he fights, as a hard boss with a bar. Every 12 seconds he changes his face (you see the mask turn):
    - the **monkey face** makes him fast and he blinks away from your blows;
    - the **monster face** makes his blows crushing;
    - the **bender face** keeps his distance and bends every element: a cone of fire, a blast of air, stone bursting up under you, water dragging you in, lightning on your marks;
    - in between he strikes and lunges with his own face.
  - **Beaten,** he sinks into the dark, everyone he robbed gets their face back, and he returns later.
- **24 new achievements**, among them:
  - **the spirit world:** falling into the spirit wilds, being possessed by the fog and brought back, defeating a wild spirit;
  - **Wan Shi Tong:** speaking with him, taking from his library, being carried home;
  - **Koh:** meeting him, losing your face, showing him nothing, defeating him, learning the secret;
  - **combat:** a beam clash and winning one, Last Stand (defeat a player or bender with bending on your last three hearts), crashing Fire Jet at full speed;
  - **the Koizilla:** becoming it;
  - **the Avatar State:** Comet Fall, Earthen Moon, Sky Maelstrom, Ocean's Wrath and Titan Wall in the Avatar State, and all ten of its moves;
  - **and Avatar of Everything,** for earning every other achievement.

**Animations** (implemented, not visually verified)

- **Fire Jet:** a take-off and a flying pose.
- **The Koizilla:** the whirlpool's stirring and the regeneration's gathering; the water form is a living shape, not a pose.
- **Wild spirits:** each has its own moving loop and attack from Blender. Each blow lands on its animation's frame, and walkers' feet keep pace with the ground.
- **Wan Shi Tong:**
  - at rest he breathes and turns his head;
  - when he speaks he turns to you, his beak moving;
  - he beats his wings flying up and down.
- **Koh:**
  - he rests, crawls with his feet in step with the ground, strikes and lunges, each blow on its frame;
  - he drops his face to yours and arches up behind it;
  - his face plate follows his head every frame and turns over when he changes faces.
- **Lost souls** shuffle with their heads hanging and twitch now and then.
- **Checked offline:** the spirits, Koh and Wan Shi Tong were looked at in Blender's previews, and Koh's jumpscare faces and the talk portraits in Blender's renders. The CI's test screenshots show the models standing in the game (single frames, no motion): the owner has not seen any of it move yet.

**Sounds** (implemented, not heard)

- **New sounds** (synthesized or layered on vanilla sounds):
  - **Wan Shi Tong:** hoots, voice, wings, carrying someone away;
  - **the library:** the seal closing and lifting, treasure going home;
  - **Koh:** whispers, the jumpscare scream, the horror sting, the heartbeat while he talks, the lair's drone, his feet, rushes, blinks, face changes, the key prompts, strikes, bites, crushing blows, his roar and his defeat, the secret, a face coming back;
  - **elsewhere:** Fire Jet's start, roar and crash, the whirlpool, regeneration, the water form, the fog's moans and calm, and every wild spirit's idle, hurt and attack.
- **Layered on vanilla:** Koh's layers use the warden, the creaking, the sculk shrieker and the ghast (the original game files, referenced, not copied).

**Not done / known issues**

- **Not played or heard by the owner yet.** All sounds are unheard (the test client has no sound).
  - **Seen only in software-rendered test screenshots** (the CI's shots job, a real game client):
    - the spirit wilds' plains and dunes, and the Fog of Lost Souls with the insanity meter;
    - Wan Shi Tong's library from outside (three domed towers) and its great hall with the owl;
    - Koh's lair with its giant dead tree;
    - Wan Shi Tong, Koh and the five wild spirits, and a lost soul;
    - a stolen face, Koh's key prompt, his jumpscare and the talk screen;
    - the fire and air moves, Fire Jet (a dummy hovering on it, a real flight), a beam clash and the water form.
  - **What those pictures led to fixing:**
    - wild spirits that could not be made;
    - the noisy turf and the ball-shaped water form;
    - the small Fire Jet flames;
    - the practice clash outside fighting mode;
    - the water form's missing setting;
    - the fog's haze over your own view.
  - **Not seen at all:** anything moving, the whirlpool, the water form in water, Koh's scares and fight in his lair, the library's seal and the owl's flight.
  - **The server tests ran:**
    - the spirit wilds generate with all three biomes, the ground at the right height and the blocks solid;
    - a library is placed for real: the chests fill with marked treasure, the owl comes, a theft seals the doorway, putting it back opens it, and treasure taken outside goes home;
    - Koh's lair calls him up, and a stolen face blinds and stops eating;
    - every kind of wild spirit is made;
    - every ability is still cast for real.
- **The library's anti-theft** was tested against what a player can do with items. The ways in are closed: blocks, buckets, vehicles and creatures cannot be used inside. Something exotic from another mod (a mod's own teleport, a portable storage that is not a bundle or shulker box) could still slip past.
- **A stolen face** is the same pale skin for everyone; the game gives no way to read each player's own skin colour on every client.
- **Fire Jet's reference picture** was not among the uploaded pictures (the files named for it were the library's), so the jet follows the description only.
- **Koh's model:** the hood's opening is roundish. Wan Shi Tong's folded wings end in blocky feathers. The stag's eye sockets are flat dark patches, and the mask watcher's hem is blocky.
- **Koh's encounter is for one visitor at a time;** others in the lair wait their turn. His fight takes on everyone near.
- **The jar** is no longer an artifact: the account's artifact storage on GitHub is full, so the jar comes as a draft release, "Avatar Bending test build 3a11a69" (https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-3d4f4e4ba9aed47cad79, visible to the owner). Old artifacts were not deleted.

**Deviations**

- **The water form's "40 × 70"** is read as 70 long by 40 wide, and up to 18 high.
- **The library's chests** are ordinary chests once the game runs (the structure leaves markers that turn into filled chests).
- **Putting crafted treasure back** counts as putting it back: the library only needs everything of its own back in its chests.
- **Wan Shi Tong** carries you to the overworld's surface straight above where you stand.
- **Koh's keys** are Y, U, I, O, H, J, N, M, Z and V (unused by Minecraft in survival and by the mod). If you bound one of them to something, he may ask you to press it anyway.
- **Peace of Mind** (the potion's effect) also slows the fog's madness while it lasts, so the potion lasts longer than one drink.

## Requests round 21 (the owner's first play of round 20: Koizilla transitions, a real whirlpool, the spirit wilds remade, a scarier Koh, water and earth redrawn)

**Done** (decision 129)

- **Fixes from the owner's play:**
  - **No spirits and no lost souls anywhere:** three faults, one after the other. The spawners asked the game whether the spot was loaded at height 0, which lies outside the spirit wilds (they run from y −384 to −1), and the game says no to any height outside the world, so not one spirit or lost soul was ever made; the test screenshots found this (nothing came in any land) and a new server test now makes both for real. 26.3 also looks for the ground of creatures through its own list of solid blocks, and the mod's blocks were not on it (they are on all four of the game's lists now). And spirits were only placed where the spot was empty air, but the plains are covered in ghost grass; a spot a creature can stand in is enough now. The mask watcher had the same two faults: it could not appear behind you on grass or reeds, and it never slipped away afterwards; the bog lurker never moved to new water. Bog lurkers now only appear in water. Spirits also come far more often (every 3 seconds, up to 6 round a player, 12 to 32 blocks away) and are about twice as strong. Lost souls fill the fog: one every 1.5 seconds, up to 12 round you, 8 to 24 blocks away.
  - **The insanity meter never rose:** it skipped creative players, and the owner was testing in creative. It rises for everyone now (not in spectator).
  - **The full-moon Water Whip** drew two tentacles on each arm; it has one on each arm now.
  - **Beams were too strong against NPCs:** Inferno Blast, Flame Stream, Water Cannon and Gale Cannon now do 40 percent of their damage to bender NPCs and 22 percent to bosses (Hama, Iroh, Koh). Players take the same as before, since they can dodge and run (`combat.beams`).
  - **Koh stood inside blocks:** he is only ever placed where his whole body fits.
  - **Music:** no droning loop in the spirit wilds (the lands now only chime, croak or creak now and then), nor in the Spirit World's meadow; no lair drone and no boss music for Koh.
- **The mask watcher, the owner's idea:** it hangs still and stares at the nearest player from up to 28 blocks, creeping closer while they look away. Look straight at it for a second and it is gone, and then right behind you: it strikes, drains your life and weakens you, then slips off to stare again. It is much stronger (60 health, 11 damage and 7 drained).
- **Koh, scarier and harder:**
  - **He crawls everywhere:** on the floor, up the walls and across the ceiling, wrapping round edges and leaping across gaps, his many legs rattling on the stone as he goes.
  - **He stays in sight:** while he stalks you and while he talks he keeps where you can see him, 4.5 to 9 blocks off. If he is hidden from you (a wall, or you look away or down at his feet) for more than a second, he moves to where you see him.
  - **Six scares, over and over:**
    - his face suddenly right before yours;
    - a leap straight at your camera that stops a hand from your face;
    - a drop from the ceiling in front of you;
    - the dark flickering, with him closer each time;
    - a whisper right behind you: turn round and he is in your face;
    - a burst of keys one after another.
  - **Four jumpscares:** when he takes your face, his face lunges in, strobes, slides in from the side or rises from below, a different one each time.
  - **His lair is dark:** black fog closes in round you and the edges of the view are dim. Instead of music, whispers far off, stone creaking, water dripping, things skittering in the walls and slow breathing all round you, and your heartbeat while he talks.
  - **His fight is harder:** 720 health plus 260 for every other player near, he takes only three quarters of every blow, his blows hit harder, and every 9 seconds he is up on the ceiling over someone, dust falling where he will land, and drops on them.
- **The spirit wilds, remade:**
  - **The Fog of Lost Souls is rare and comes as one big area:** about 5 percent of the land, roughly one area every 1.5 km, each 400 to 750 blocks across, in a shallow basin, instead of many small patches joined by thin lines.
  - **Never round the library or Koh's lair:** Wan Shi Tong's library is never built within 200 blocks of the fog, and Koh's lair never within 170.
  - **Rivers:** fewer, narrower valleys, with rivers in them. (The game makes every fluid that deep lava; the test screenshots showed the marsh's pools glowing orange, so the spirit wilds' fluid is made water at every depth.)
  - **Three new lands:**
    - the **Lantern Marsh**, sunk down to the water: pools everywhere (about half its ground is under water, with mud islands between), moon lotuses, lantern reeds and spirit mud;
    - the **Elder Grove**, giant spirit trees 15 to 25 blocks tall with flared trunks, roots like buttresses, great boughs, glowing crowns and hanging vines;
    - the **Petal Drifts**, blossom turf strewn with petals and small blossom trees.
  - **Eight new blocks:** spirit mud, blossom turf, elder wood, elder leaves, blossom leaves, elder vines, lantern reeds and moon lotuses.
- **Three new spirits:**
  - the **bog lurker** (Lantern Marsh) hides under the water with only its eyes and a glowing lure showing. Come close and it rises, lunges and grabs you, dragging you down into the water and hurting you, until you break free (hit it hard enough, or after 4 seconds).
  - the **root warden** (Elder Grove) sleeps as an old stump until you come near. Then it wakes, sweeps you away up close and, from further off, slams the ground: cracks run along the ground to you, and a moment later roots burst up round you and hold you.
  - the **petal swarm** (Petal Drifts) is a cloud of glowing moths that settles on you, stings and blinds you. Strike it and it splits into two smaller swarms (twice at most); fire hurts it double.
- **Wan Shi Tong's library:**
  - **It sits in the land:** its dunes now bend into the ground round it, no longer a square cut into the landscape as if printed into the world.
  - **The stair to the second level:** you hit your head on the gallery floor at the seventh step. It has head room now; a new check looks for this on every stair of every structure.
  - **The dome's spiral stair:** its corners were patches of stairs going up and down twice; now each corner is a step and a landing.
  - **Light:** lamps light the gallery's dark stretches.
- **The Koizilla:**
  - **Becoming water:** the giant keeps its size and slumps down into a great pool of water as big as itself. The pool then slowly draws in to the size you steer (over 5.5 seconds) instead of the giant shrinking away.
  - **Becoming the giant again:** the water swells up into a tower as tall as the giant, the giant's shape forms in it out of water, and the giant stands there at full height with the water running off it (6 seconds).
  - **When the form ends** (sneaking, the spirit bar running out), the giant also slumps into a pool of water instead of shrinking.
  - **The camera watches it:** while the giant melts, while the pool draws in and while the water swells back into the giant, the camera stands back and frames what is changing (its middle in the view, as far back as its height needs), then eases in to the water form's camera, or at the end of the regrow over to the giant's own. The first test screenshots were taken from the water form's close camera, inside the hundred-block body of water; the second from the giant's camera, which looks over its crest and past the melting body.
  - **The hotbar waves** reach the bottom of the screen, and they are only there while you are the Koizilla (they stayed behind after untransforming).
  - **The whirlpool** is a real hole in the sea now, no longer a flat plate: the sea's surface is not drawn inside it, and a turning funnel of water goes down into the sea, steepening into a dark shaft with La's light far below.
  - **Spirit Regeneration** draws thick streams of water up out of the sea all round you, one after another. They arc up and pour into La's light in your chest, with beads of light running along them, and the light swells as more of them arrive.
- **Water and earth redrawn** like fire and air (not Rising Pillar or Stone Armor, as asked): smooth painted sprites instead of square particles. Water sends up soft mist, drops stretched along their flight, splash crowns, foam, steam and tumbling ice shards; earth sends up grainy dust in the colour of the ground it came from and chips of rock. Both are dimmer where it is dark.
- **Fire Daggers** look as they did in round 17 again: the blades' glow, the embers at the fists and the old streaks on the stabs, without this round's flame effects.
- **First person:**
  - smooth sprites fade out when they come right up to your eye, where they used to fill the view; drops flying past fade by their whole length;
  - Flame Stream and Inferno Blast come from your fists low in the view. Their hot roots are soft glows (the test screenshots showed the old strips, seen end-on, as two pale wedges in the middle of the view), and your own flames are half as many, start a little further out, and are smaller and see-through, so you can see what you aim at;
  - Water Cannon gathers low between your hands and its jet starts a little way out.
- **Debris from grass** is the colour of earth (it came out lime green).

**Animations** (implemented, not visually verified)

- **The Koizilla:** the giant slumping into water and the pool drawing in; the water swelling into a tower and the giant forming in it and standing up wet. The whirlpool's turning funnel and the regeneration's streams are drawn as moving shapes. Checked only in the CI's in-game screenshots (still frames).
- **Koh:** crawling on walls and ceilings (his body turned to the surface he is on), his leaps, his drop from the ceiling, his leap at the camera, and the four jumpscares.
- **The mask watcher:** its stare, its vanishing and appearing behind you.
- **The new spirits** (Blender models for the lurker and the warden, sprites for the swarm):
  - the lurker hiding, rising, grabbing and sinking;
  - the warden waking, sweeping and slamming;
  - the swarm's moths settling, stinging and splitting.
- **Water and earth sprites:** their drift, stretch, spin and fade. Fire Daggers keep round 17's animation.

**Sounds** (implemented, not heard)

- **Koh:** his legs on the stone, his lair's noises (stone creaking, water dripping, something skittering, breathing, whispers far off), a whisper right behind you, the dark flickering, his leap and his drop from the ceiling.
- **Spirits:** the mask watcher noticing you look back; the bog lurker's gurgle, rise and grab; the root warden's groan, its waking, its slam and the roots bursting up; the petal swarm's wings, its sting and its splitting.
- **The new lands:** now and then the Lantern Marsh croaks and the Elder Grove's old trees creak.
- **Removed:** the spirit wilds' and the Spirit World's music loops, Koh's lair drone and his boss music.

**Not done / known issues**

- **Not played or heard by the owner yet.** The test client has no sound.
  - **What the screenshots showed:** eight runs of the CI's in-game screenshots (a real client with software rendering and a short view distance) checked this round, and every fault they found is fixed (see Done). The last runs show:
    - wild spirits coming in every land (two or three round the player within eight seconds) and lost souls in the fog;
    - the Lantern Marsh's water and lotuses, the Elder Grove's trees and the Petal Drifts;
    - the three new spirits standing, and Koh coming into view in his dark lair;
    - the Koizilla melting into its pool and the water swelling back into it, framed from far off;
    - the whirlpool's funnel in a poured sea;
    - the water and earth sprites, round 17's Fire Daggers, and the fire beams and Water Cannon in first person.
  - **The regeneration's streams** show only faintly in the pictures (arcs round the water form, one coming in to the giant's chest): the giant's camera stands far off and the test's hotbar covers its lower half, where the streams rise. The test logs them running on both sides.
  - **Not seen at all:** anything moving (the pictures are single frames), Koh crawling on walls and ceilings, his scares and jumpscares, the mask watcher's stare and strike, the bog lurker and root warden in action, and the library's stairs walked (a check in the structure generator measures their head room).
- **Only new land changes:** the remade spirit wilds (rarer fog, rivers, the new lands, the library's dunes) only appear in chunks generated now. Places already visited keep their old land, and a library or lair already built stays as it was (stairs included). A fresh world, or wilds not yet visited, shows the new ones.
- **The moon lotus** can be placed on any block, not only on water.
- **The new water and earth sprites** are only dimmed by the block light where they are, not by night.
- **The whirlpool's hole:** while it is open the sea's own water is not drawn in a round column round it (the game redraws those chunks when it opens and closes). Seen from under the water, or from the side, the sea ends there in a sharp round wall.
- **The hidden bog lurker** shows only its eyes and lure; you cannot see its body under the water until it rises.
- **Koh's crawling** on very rough walls may look jerky: he steps from one flat spot to the next.
- **Inferno Blast in first person** still fills much of the view with fire once the cone opens out; it is lighter than before but you are standing at the point of a cone of fire.
- **The jar:** the draft release "Avatar Bending test build 5cc3cc7" (CI run #401), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-9b9b00358b860f2af091 (visible to the owner).

**Deviations**

- **"Get rid of the music when you enter the spirit world"** was read as both spirit worlds: the spirit wilds and the Spirit World's meadow have no music loop now.
- **The hotbar waves** show only while you are the Koizilla, no longer while you merely could transform.
- **The bog lurker's hold** breaks after 12 damage or 4 seconds. The swarm splits at most twice. The root warden falls asleep again after 30 seconds without prey.
- **Where structures may stand:** the library may now also stand in the Petal Drifts, and Koh's lair in the Elder Grove.
- **Beams against NPCs:** the four beams are weaker against NPCs and bosses only; their damage to players and to other mobs is unchanged.

## Requests round 22 (the owner's play of round 21: element entrances into the spirit wilds, the Potion of Spirit Passage, five new lands, water and earth revamped)

**Done** (decision 130)

- **Fixes from the owner's play:**
  - **Koh glitching and stuck in his cave:** he crawled with his full fighting box, so a rough cave stopped every other step and he flipped between surfaces each tick; and his turning and his crawl fought each other. He crawls with a smaller box now, steps out of the stone before he moves, turns smoothly, steps round things before climbing them, changes surface at most twice a second, and his body bends along the way he came instead of sticking straight back into the rock.
  - **The fog's madness never rose:** the meter was rounded away every tick. It now jumps up the moment you step into the Fog of Lost Souls (with a whisper) and fills in about two minutes.
  - **Spirits:** none in the Fog of Lost Souls, and far fewer everywhere else (at most three round you, 24 to 56 blocks away, a try every 20 seconds).
  - **Fire Daggers** have no fire particles any more; **Fire Jet's** crash leaves no black cracks.
  - **Wan Shi Tong's library:** its yellow sand no longer stops in a hard line; it thins out into the land round it in patches.
- **The Potion of Spirit Passage:** the new way into the spirit wilds. Under its effect (four minutes) the overworld's void does not hurt you; without it the void hurts as usual and kills you long before you reach the spirit wilds (dropping under the bedrock without it tells you so). Found only in the chests of the Northern Water Tribe's houses.
- **Four element entrances** (rare, each only in its element's lands: fire in badlands, deserts and savannas; water in snowy lands and swamps; earth in plains, forests and taigas; air in meadows, groves, slopes, stony peaks and windswept hills):
  - a small temple of its element's stone round a covered well; the floor's middle is a 3 by 3 seal carved with the official symbol, the ceiling above it a glowing glyph of the same;
  - a bender of that element (or the Avatar) stands on the seal, looks straight up at the glyph and uses their first ability: the floor opens (ten seconds) and they drop in; anyone else is told whose seal it is;
  - underneath, a rough shaft falls through the bedrock into the void: dark, unbreakable rock with chambers and ledges, rings of glowing runes, crystals of the element growing out of the walls, glow lichen, glow berry vines, the element's own stones (magma, ice and sea lanterns, moss and jade, calcite and pearl lights), and a glow at the bottom;
  - you sink slowly down the middle (no fall damage), so you see it go by; out of the bottom you fall into the void, so drink the Potion of Spirit Passage first;
  - a new achievement, **The Way Below**.
- **Five new lands in the spirit wilds:**
  - **The Still Mirror:** a vast plain of pale pearl sand under still water one block deep, lone pearl arches with lanterns hanging under them, lotuses and glowing reeds; as rare and as wide as the Fog of Lost Souls.
  - **The Drifting Isles:** floating islands with pointed undersides of pale skystone, hung with glowing vines, waterfalls pouring off their edges into the lake below, blossom trees on top.
  - **The Prism Garden:** pale opal ground grown with leaning spires of see-through crystal in five colours, crystal flowers, sparkles in the air.
  - **The Glowcap Hollows:** dim, misty hollows of indigo spore moss under giant glowing mushrooms, spores drifting.
  - **The Ink-Wash Vale:** an ink painting: paper-white ground over black ink stone, tall ink towers with pines on their heads, crooked ink pines, a red lily here and there, ash drifting like ink.
  - 16 new blocks (all can be mined and are in the creative tabs), wild spirits for each land.
- **Water and earth fully revamped:** every water and earth body was built from boxes; now they are smooth shapes that move:
  - **Water Whip:** one rope of water uncoiling in a travelling S to a heavy drop that cracks into foam; the water round the arm is a spiral, the full-moon tentacles smooth;
  - **Water Cannon:** a heaving ball of water fed by spiralling streams, then a churning jet that swells and shudders, a spiral of water wound round it and a head of foam;
  - **Tide Shield:** a lens of water bulging at the threat, rings rippling out over it and a rolling rim of foam, torn at the edge as it wears;
  - **Crashing Wave:** one sheet of water curling over at its crest, foam along its lip; its gathering a set of water ribbons spiralling up the legs;
  - **Icefall:** the hanging drop a heaving ball frosting over; its mark a ring of ice crystals; **Frost Barrage**, the ice spikes and **Deep Freeze's** frost are faceted crystals of ice;
  - the water spout: one twisting column with foam bands and a rolling cup; streams of water are smooth ropes;
  - **Boulder Throw** and **Sky Crash:** rough faceted rocks, each its own shape, pebbles circling a floating one; rock chips, the Earthen Moon's rocks and the Stone Fists gauntlets are rough rocks too;
  - **Earth Wave** and **Titan Wall:** their blocks are rough lumpy blocks of earth and rock, each its own shape, no longer boxes.

**Animations** (implemented, not visually verified)

- **Water and earth:** the whip's travelling wave and crack, the cannon's heaving ball and shuddering jet, the shield's ripples and torn rim, the wave's curl, the spout's twist, the frost growing, the boulder's pebbles circling.
- **The entrances:** the seal's opening (a ring of light over it, a column of motes up to the glyph, the seal's stone breaking into the shaft, a breath of the element rising out of it), the slow sink down the shaft, motes drifting off the runes and crystals. The opening itself needs no new body animation (you look up and use your ability as usual).
- **Koh:** his body bending along his path, his eased turns.

**Sounds** (implemented, not heard)

- **The entrances:** each seal opening with its own element's sound (flame, ringing ice, a deep split, a howl of wind) over grinding stone and chimes; the seal closing; a dull knock and a whisper when it refuses you; a chime when you step on it; wind and crystals ringing as you sink.
- **The fog:** a whisper and a heartbeat the moment you step in.

**Not done / known issues**

- **Not played or heard by the owner yet.** The test client has no sound.
  - **What the first screenshots showed** (CI run #412): the five new lands as meant (the pearl plain with its arches, islands with pointed undersides and hanging vines seen from the lake, the many-coloured crystal spires, the ink towers and black pines on white ground), the water moves as smooth water (the whip a rope, the cannon's spiralling streams, the shield's bulging lens, the Icefall ball and its falling crystal, the ribbons round the legs before the wave) and the boulders as real rough rock. Fixed after them: the Glowcap Hollows' caps were so wide they roofed the whole land over in glittering cyan (smaller caps, softer spots); half the Still Mirror stood dry (its small bumps halved, a little deeper); bending water was nearly black under the night sky (it now catches at least a little light); the entrance pictures timed out waiting for the far chunks to be drawn, which also stopped the Koizilla pictures after them.
  - **What the second screenshots showed** (CI run #415, every test ran): a water and a fire entrance placed in a world of their own (the game test's own world is superflat): each temple in the woods, its glyph seen from the seal overhead, *The Way Below* given and the warning about Spirit Passage shown when the seal opened, then the shafts from inside: rough dark rock all the way down past rings of runes, the element's crystals jutting from the walls (ice for water, flame-coloured for fire), sea lanterns, packed ice and prismarine or magma and blackstone, glow berries, and the black void opening at the bottom. By day the water moves read as water (the sleeve's spiral, the ribbons round the legs, the see-through rippling shield, the Icefall ball and its ring of crystals), the boulder as real rough rock with pebbles circling it, the Earth Wave as a lumpy mound of rough blocks; the Still Mirror is now a wide sheet of still water with lone arches, the glowcaps separate domes. Not shown well: the seal's opening itself (the picture was taken from behind the curb round the seal, so the open seal is only at the top of the frame); the whip's lash, the cannon's ball and its jet are in front of the bender and hidden by them in the pictures from behind.
- **Only new land changes:** the five new lands, the entrances and the library's softer edge only appear in chunks generated now; places already visited keep what they had.
- **The old ways in still work in creative:** a player who breaks the bedrock in creative and falls still needs the potion to survive the void.
- **Kept as they were:** Puppet Master's strings and the blocks of frozen ice; Rising Pillar, Stone Wall and Stone Armor are real blocks as before (they are the world's own blocks, raised and lowered).
- **The new lands borrow their sounds** (chimes, the grove's creak) and particles from what the game has.
- **gen_sounds.py:** two synth helpers shared a name, so `koh/voice` and `koh/notice` could not be generated again; fixed, but the sound files were not regenerated this round (they are unchanged).
- **The jar:** the draft release "Avatar Bending test build 9c6bc0f" (CI run #416), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-8765ef7220ac99f20ffd (visible to the owner).

**Deviations**

- **"Use your first slot ability"** is read as the first ability slot (the base slot), with fighting mode on as for any ability.
- **The shaft's walls cannot be broken** (otherwise anyone could dig round the seal and the rule that only its element opens it would mean nothing). In creative they break as anything does.
- **The Avatar** can open all four seals.
- **The potion is called Spirit Passage**, lasts four minutes (`spiritWilds.passagePotionTicks`) and is the only thing that stops the void; nothing else was changed about the way down.

## Requests round 23 (the owner's play of round 22: earth remade, Earth Lift, holy unbreakable entrances, bigger and fuller spirit wilds, the wave, the whip, Koh in one piece, creative spared)

**Done** (decision 131)

- **The earth moves remade** (the owner found Earth Wave, Stone Wall and Boulder Throw ("earth 1") and the Stone Fists gauntlets buggy, weird and wrong): earth is drawn with the game's own blocks now, the ground it came from, not grey lumps:
  - **Earth Wave:** a mound of the ground's own blocks (grass, dirt, sand, stone, ...) standing on the world's grid, rising in front of the rider and settling back behind.
  - **Boulder Throw:** a rough lump of small real blocks of the ground it was torn from (grass and dirt from a lawn, sand from a beach, stone from a mountain).
  - **Stone Wall** stays the world's own blocks; the clods and chips it, the boulder and the other earth moves throw are now little blocks of the ground they came from.
  - **Stone Fists:** each gauntlet a block of stone round the fist with a cobblestone striking face.
- **Earth Lift** (earth slot 6, in Sky Crash's place; a saved hotbar moves over by itself):
  - look at earth and **hold right click**: the ground there shakes in a circle that grows from 1.5 to **5 blocks** across in a second and a half (it follows your look over the ground);
  - **let go**: that piece of ground tears out of the earth (turf, earth and stone, deepest in the middle) and rises to hang in front of you, following where you look; the plants on it come along;
  - look at a **tree** instead (a log or its leaves) and the **whole tree** comes, however big (trees are the only thing bigger than five blocks across that can be lifted; up to 2400 blocks);
  - **right click again**: it drops, falls, hurts whoever it lands on (more the bigger it is) and its blocks go back into the world where it lands;
  - holding it costs stamina (more the bigger it is); out of stamina, or after 30 seconds, it falls by itself; whatever ends the move, it never stays hanging.
- **The entrances to the spirit wilds remade** ("wayyy better, more holy"):
  - each is now a **domed shrine** on a stepped base: a plinth of its element's stone, a terrace up a flight of steps all round with processional ways and lamp posts, and the dais up a second flight; on the dais twelve pillars carry a band, a drum of coloured windows and a tall ribbed dome; the glyph shines in a ring of runes at the dome's crown right over the seal, and over the dome a crown, a spire and a lit finial;
  - in the floor the seal inside a curb, a halo of light round it, spokes of inlay out to the pillars, braziers between them, lanterns hanging on long chains from the dome; outside, guardian posts lit on top flank the four ways up, banners of the element's colour hang on the pillars, and the element's own garden sits in the plinth's corners (fire, ice and sea lanterns, moss and azalea, calcite and light rods);
  - **nothing of an entrance can be broken:** not the shrine, not the tunnel, by anyone (creative players too), by bending, by explosions or by pistons ("The way below is sacred: no hand can break it."); only commands change it;
  - **the bedrock under the tunnel is gone:** the world's last layer of bedrock was left under every shaft (Minecraft never lets a structure write the world's bottom layer); the shafts now go through it, and opening the seal of an older entrance clears it.
- **No way into the spirit wilds without Spirit Passage:** falling through the void without its effect no longer takes you into the spirit wilds at all; the void kills you.
- **Crashing Wave looks like a wave:** a breaking wave: a long back rising out of the sea, the crest curling over into a lip above a hollow face, white water over the crest, foam along the lip and churning where the face meets the sea; its height falls smoothly to nothing at both ends (the sides no longer end in a wall), and nothing lies flat on the water any more (the "weird texture" on water).
- **Frost Barrage's spikes** lying on the ground melt in about a second (they lay there far too long).
- **The full-moon Water Whip in first person:** the lash comes out of the tentacle on your arm and reaches to where you aim, not out of your arm.
- **Koh is one body again:** walking, he looked like two Kohs (his back half and his front half); his body now hangs on a chain his head drags, so it bends along his path in one piece.
- **Creative:** no insanity in the fog, no face taken by Koh, and no Koh minigame (no keys, scares or tests; he only talks).
- **The spirit wilds:**
  - **Wan Shi Tong's library** appears far less (a chance in a region of 72 by 72 chunks, at least 28 apart; was 32 and 12);
  - **every land twice as big across;**
  - **the Fog of Lost Souls far rarer** (about one fog land in 20 square kilometres; it was one in 3) and the Glowcap Hollows a little less common;
  - **more in every land** (the Prism Garden most of all):
    - **Prism Garden:** crystal trees with crowns of other colours, broken geodes (craters lined with crystal, crystals growing from their floors), fields of small crystal shards, great spires, crystal arches with soul lanterns, many more crystal flowers;
    - **plains:** standing stones with a green light on top, rare stone circles round a glowing stone, little springs with a glowing bed and lotuses, fallen elder trunks, more lone elders;
    - **dunes:** hoodoos (banded sandstone pillars under a red cap rock), the giant ribs and skull of something enormous half sunk in the sand, bleached dead trees, cairns with lanterns, more grass;
    - **Fog of Lost Souls:** twisted dead trees, cairns with soul lanterns;
    - **Lantern Marsh:** stone lanterns by the water, small glowing marsh trees, fallen trunks;
    - **Elder Grove:** fallen elders, springs, mossy stone circles, stone lanterns;
    - **Petal Drifts:** vermilion shrine gates, springs with lotuses, stone lanterns;
    - **Still Mirror:** lone pearl pillars standing in the water (some broken), more arches and lotuses;
    - **Drifting Isles:** standing stones and fallen trunks on the islands;
    - **Glowcap Hollows:** fallen glowcap stems, glowing springs;
    - **Ink-Wash Vale:** vermilion shrine gates, black stone lanterns, cairns, more ink towers and pines.
- **Also fixed** (found on the way): in Minecraft 26.3 the grass block (and podzol, mycelium, moss, mud) left the `#minecraft:dirt` tag. Earth Lift found no ground on a lawn; every structure's ground shaping laid plain dirt round itself in grassland and left turf standing where it cut the ground down; the tsunami tore up no turf. They all know turf again.

**Animations** (implemented, not visually verified)

- **Earth Lift:** gathering (a wide crouch bent over the ground, both arms reaching down with the palms up as if gripping the earth, a small tremble while the circle grows), the rip (both arms heave up over the head, the body rising and arching back), carrying (arms raised forward and up to the mass, legs braced wide, a slow strained heave) and the drop (both arms thrown down and forward, the mass let go on that frame).
- **The earth moves:** the Earth Wave's mound rising and settling block by block; the boulder's lump.
- **Crashing Wave:** the crest curling and pitching over, the rear-up and collapse against a wall.
- **The full-moon whip's strike:** the tentacle reaching from the arm to the crosshair.
- **Koh:** the chain body following his head round turns.

**Sounds** (implemented, not heard)

- **Earth Lift:** the ground starting to shake as the circle grows, the rip (a stomp and deep stone tearing), the let-go, and the landing (a heavy crash, louder the bigger the mass), each heard by everyone near.

**Not done / known issues**

- **Not played or heard by the owner yet.** The test client has no sound.
  - **What the first screenshots showed** (CI run #421, every test ran): the water shrine as meant (a white and teal domed shrine with its spire, guardian posts and steps; from the seal, the ribbed dome rising to the glyph in its ring of runes and the lanterns on their chains) and the fire shrine's red dome, orange windows, basalt pillars and magma lights; at the bottom of both shafts the void opening black, no bedrock; Earth Lift: the circle shaking round the bender, a disc of real turf and earth hanging in front (deepest in the middle), the crash of its landing, and a whole oak rising; the boulder a lump of real grass and earth, the gauntlets stone blocks on the fists, Stone Wall a wall of the ground; the full-moon whip's lash reaching out of the tentacle to the crosshair; Koh crawling as one dark body; the dunes' hoodoos (banded sandstone under red cap rocks) and bones, the marsh's small glowing trees, the Still Mirror's arches and pillars, and a Prism Garden crowded with crystal spires and trees. Fixed after them: the Earth Wave's mound of turf vanished into the lawn round it (its surface is torn now: turf, bare earth and broken earth); the fire shrine's eight campfire braziers filled the dome with smoke (they are shroomlight now); the plains still looked bare (standing stones, springs, fallen trunks, stone circles, lone elders twice as common, stone lanterns added, and a spring now fits the flat ground it finds); the Still Mirror's lone pillars were single blocks under flat caps and read as lamp posts (columns three blocks across under square capitals, broken drums beside the broken ones). Not shown: the Crashing Wave itself (the pictures were taken while it was being drawn up; it goes out after the release), the opened seal (the curb hid it) and the inside of the dome (the camera stood at a brazier); the next run photographs them.
  - **What the second screenshots showed** (CI run #423): the Crashing Wave from the front a great curling sheet of water with its lip over the face, coming at the camera, and from behind its long back tapering away at both ends; the Earth Wave a mound of churned earth (bare earth, broken earth and patches of turf) under its rider, its crest in front and its tail behind; under the domes, the seal in its halo with the pillars, the chained lanterns and the ribbed dome above (the fire shrine's shroomlight braziers glowing, no smoke); from above, the opened seal a 3 by 3 hole into the shaft with motes going down; standing stones and lone elders on the plains; the mirror's columns standing in the water, one broken.
- **Only new land changes:** the new shrines, the bigger lands and the new growths appear only in chunks generated now. An entrance generated before keeps its old temple (it is still unbreakable, and its shaft's bedrock is cleared when its seal opens).
- **Earth Lift:** blocks of a lifted mass that find no room where it lands are lost (as in a fall into the void); in a world with mob griefing off (or `world.bendingGriefing` off) it lifts nothing. Only natural ground (soil, sand, gravel, clay, stone, terracotta, the spirit wilds' ground) and trees (logs with leaves of their own, standing on earth) can be lifted; a house of logs is no tree.
- **Explosions next to a shrine** spare the whole shrine's box, the ground in it included.
- **The jar:** the draft release "Avatar Bending test build 120489a" (CI run #427), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-54a4113efb8af0ea753f (visible to the owner). Two release builds before it failed in the world test on their worlds' seeds (a Drifting Isles window between islands, no Still Mirror in the old 3840-block sample, a Water Tribe of the world's own beside the placed one); the test copes with any seed now.

**Deviations**

- **Earth Lift's size:** the circle grows while the button is held (1.5 to 5 blocks across over 30 ticks), so a short hold lifts a small piece; the owner's "maximum of a radius of 5 blocks" is its full size.
- **"Pick up trees if they look at that specifically":** looking at any log or leaf of a tree lifts the whole tree (its logs, joined even corner to corner, and the leaves within six blocks of them); leaves stay on the lifted tree when it is set down again.
- **"Unable to enter the spirit world"** is done by the fall itself: without Spirit Passage nobody is taken into the spirit wilds, however they survive the void (before, surviving it was enough).
- **Indestructible entrances** hold against creative players too; commands (`/fill`, `/setblock`) still change them.
- **"Make the biomes bigger":** every land is twice as big across (four times the area); the Fog of Lost Souls rarer as asked, and the Glowcap Hollows a little less common (it was the most common of the special lands).

## Requests round 24 (a version without the Koizilla and the spirit wilds)

**Done** (decision 132)

- **A second jar, the lite edition** ("Avatar Bending Lite", `avatarbending-lite-*.jar`), with everything of the mod except the Koizilla and the spirit wilds under the bedrock and everything that belongs to them:
  - left out: the spirit wilds (its eleven lands, growths and wild spirits, the Fog of Lost Souls and its insanity, Wan Shi Tong's library, Koh's lair and Koh), the four element entrances, the Potions of Spirit Passage and Peaceful (and the Peaceful's brewing, its shipwreck loot and both potions in the mod's chests), the Koizilla (its command, its key, its form) and the 14 achievements of these;
  - kept: everything else, the Spirit World with Tui and La included; meditating reaches Tui and La without Koh's secret, as before the spirit wilds existed;
  - the void under the overworld is the game's own again: it kills.
- **Both jars from one codebase**: every later round updates both. CI builds and tests both (the lite one in a fresh world, with checks that nothing of the left-out parts is there), and a release holds both jars.

**Animations**

- None new.

**Sounds**

- None new.

**Not done / known issues**

- **Not played by the owner yet.**
- **The left-out parts' code and art are still inside the lite jar**, switched off and out of reach (no data, no command, no key, nothing in the creative tabs). An operator's `/give` can still make their blocks and items, and some `/bending debug` commands that reach into the spirit wilds do nothing there.
- **Use one jar, not both**, and the same one on a server and its players. A world played with the full jar keeps what it has from the spirit wilds when opened with the lite jar (an entrance already generated stays, but it leads nowhere).
- **The jars:** the draft release "Avatar Bending test build 4cd43e3" (CI run #429: both jars built and smoke-tested), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-02fabdce2eeb7319299f: `avatarbending-0.1.0.jar` (full) and `avatarbending-lite-0.1.0.jar` (lite).

**Deviations**

- **"Everything related"** was read as: the entrances (they only lead into the spirit wilds), both potions, Koh and his secret, the library, the fog with its insanity, the wild spirits and their achievements. The Spirit World of Tui and La and everything else stay.
- **One codebase with a switch** instead of a separate copy with the code deleted, so the two versions never drift apart.

## Requests round 25 (the earth's first looks back, fire over ice)

**Done** (decision 133)

- **Earth looks as it did at first** (before round 21's redraw): the thrown boulders, the Stone Fists gauntlets, the rock chips, the Titan Wall and the earth layers are drawn as in round 20 again, with the game's own dust and block crumbs as particles. **Kept**: round 23's Earth Wave and Earth Lift.
- **Fire over ice**: fire (and air) shot over ice was hidden wherever ice lay behind it, so only the bits against the grass beside showed. The sprites and glows of fire and air now blend together with ice, water and stained glass and show in front of them.
- **The world test** moves a structure it places on along when the world already grew one of the mod's own there (a release build failed on a seed with a natural air temple where the test put its own).

**Animations**

- None new.

**Sounds**

- None new.

**Not done / known issues**

- **Not played by the owner yet**: the earth's restored looks and the fire over ice are implemented, not visually verified by the owner.
- The sprites' new render type blends overlapping sprites a little differently from before (an average rather than layered), so dense fire may look slightly softer.
- The Fire Bow's glow strips are still sent both ways round under the new type, so they are a touch stronger than before.
- **The jars:** the draft release "Avatar Bending test build 4b44aac" (CI run #434: both jars built and smoke-tested), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-b6476b96c5b7ed237880: `avatarbending-0.1.0.jar` (full) and `avatarbending-lite-0.1.0.jar` (lite).

**Deviations**

- **"At first"** was read as round 20's earth, the last version before the earth was redrawn with soft sprites in round 21.
- The Koizilla's and the Avatar's glows keep their old render type: they are not fire.

## Requests round 26 (Fire Jet like a flying hero)

**Done** (decision 134)

- **Fire Jet flown like a flying hero**: in flight you lie along where you look, one fist out in front, the other arm along your side, legs together behind with the fire roaring out of your soles; head first when you dive, upright when you climb straight up or hover. Every player sees it on every flyer, NPC firebenders too.
- **Straighter flight**: the flight follows your eyes more closely (steer 0.5, was 0.3), so it goes where you look and is easier to aim.

**Animations**

- The flying pose (code, `FireJetPose`, over `fire/fire_jet_loop`): implemented, not visually verified by the owner.

**Sounds**

- None new.

**Not done / known issues**

- **Not played by the owner yet.**
- The hitbox and the first-person camera stay upright: only the drawn body lies down.
- Seen only in the screenshot run (CI run #437): from the front the flyer lies along the flight, face ahead, fist out, the fire behind; a hovering NPC stays upright.
- **The jars:** the draft release "Avatar Bending test build 36a8410" (CI run #436: both jars built and smoke-tested), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-5c48fd014b3f4dfa9fc7.

**Deviations**

- None.

## Requests round 27 (bending exp from vanilla exp, the first ability free, Water Whip first, the Potion of Trials and the four trials of the Avatar)

**Done** (decision 135)

- **Vanilla exp gives bending exp**: every point of experience you pick up (mobs, ores, smelting, trading, breeding, fishing, `/xp`) also counts as bending exp (`exp.vanillaExpFactor`, 1 point for 1 point).
- **The first ability in the hotbar is always free** for every element: it needs no bending exp, it comes with your element. **Passives no longer count as the first ability**: Water Spout (a double jump in water, never in the hotbar) comes with waterbending like Water Bond and has no number, so the first ability is the first move in the hotbar.
- **Water Whip and Tide Shield swapped**: Water Whip is the water bender's first ability (slot and unlock order); old saves are moved over when you join.
- **The Potion of Trials**: the dragon egg in the middle of a crafting table with a diamond above, below, left and right. Drink it (with an element, and not already the Avatar) and you are taken to the trials: a holy square hall with four gates (air, water, earth, fire). Your items and effects are kept safe, your bending is off, you cannot build, break, attack or use items there, and you take no damage.
- **The orb**: a shining white orb greets you after 2.5 seconds (so you can notice your things are gone), a little playful: your things are safe and come back when you go home; this is the trial of the Avatar; will you take it? **No** takes you back with everything (the potion is gone and the dragon egg returns to the End). **Yes** opens the gates; walk through any of them. In every trial the orb waits at the start: talk to it to go back to the hall and pick another trial, or to quit the trials (back to where you drank, the potion gone, the egg back). It explains each trial above the hotbar, so you can move while it talks.
- **The air trial**: high in the sky over land that has never been generated, on a small 3 by 2 platform, with an elytra on and rockets in hand (lent: you cannot drop them and they are taken away after). Fly through the twelve rings in order (the next one glows gold). Missing a ring, touching anything or flying off the course puts you back on the platform.
- **The water trial**: a long pool of still water to the ankles, with half walls to weave round. Move too fast (or jump) and the water ripples up and carries you back to the start; creep (sneak) slowly to the far gate.
- **The earth trial**: a parkour of 40 stone jumps spiralling up round a cavern's pillar to a platform 26 blocks up, about 45 seconds without a fall. No fall damage.
- **The fire trial**: a grid of 5 by 5 squares. All squares but one flicker red; get to the safe one before fire roars up from the others (2 to 4 seconds). Survive eight rounds in a row (caught: back to round 0 at the start).
- **The Avatar**: after all four you are back where you drank, the Avatar, your bending exp at 0 so you unlock the abilities from the start again, and your main element (the passive and the other first-slot gifts) is the element you had. A blue flame stays blue.
- **The dragon egg returns** to the top of the End's exit fountain when you say no, quit, or the potion is lost in the world (burned, blown up, despawned, fallen into the void), also while nobody is in the End (the release build's own log showed it could not: the End's centre was never loaded, so its height read as the bottom of the world; it is loaded first now, and the world test tries it that way). Never two eggs.
- **Six achievements**: The Trials Begin, On the Wind, Still Waters, The Long Climb, Through the Fire, The Avatar Reborn.
- **Both jars**: the trials are in the full and in the lite jar.
- **The world test** places every room of the trials for real and checks the starts, the gates (closed, opened, sealed), the pool, the earth course's finish, the fire grid and the dragon egg's return.
- **The orb stays.** The first in-game pictures of the trials showed no orb at all: it was made in a room's chunks that the game let go of for a moment (a player taken within the trials' dimension keeps their old chunks loaded until their game answers the move, and the rooms are 256 blocks apart), and the orb, never saved, went with them, so it could not greet you, be talked to or take you out of a trial. The room you are in is now held loaded while you are in it, and an orb that goes anyway comes back at its spot within a second (and the server's log says how it went). The pictures after that fix showed the orb only as a pale haze, lost against the hall's sandstone: it now has a solid white body with a pearly rim inside its light. In the water, earth and fire trials it floated beside the start, out of sight when you arrive: it now floats ahead of you, a little to the right.
- **Checked in the game's own pictures** (the build's screenshot job, software rendering): a waterbender drinks the potion, the orb greets them, the yes opens the gates; the water trial (the orb's words above the hotbar, its menu), out through the far gate (passed); the earth spiral, the finish (passed); the hall with two gates sealed; the fire grid flickering red round the safe square and the fire roaring up; out through the orb's menu; the air trial's course found out in the overworld in half a second, the platform, the lent elytra and the rings. Not played by hand: these steps are driven by the test.
- **Found on the way: the element entrances' shafts are always closed now.** A test build failed because a water entrance's shaft was open to a cave at y -18. The shaft's wall followed the distance from its axis alone, and where a ledge reached in sharply the wall missed the open space beside it: about three shafts in a hundred had a gap like that (a copy of the shape in Python found three in a hundred random shafts, and none with the new wall). The wall is now grown out of the open space, at least two blocks thick everywhere, above and below too; the rough look stays the same. When it fails, the world test now says where the flood got out and through what.

**Animations**

- The orb (code, `TrialOrbRenderer`): bobbing and breathing, bouncing and pulsing while it talks, two motes circling it: seen still in the in-game pictures (a white ball of light with sparkles in the hall, beside each trial's start and beside the air trial's platform); its movement not visually verified.
- The air trial's rings (code, `TrialRingRenderer`): the next ring pulsing gold with a veil of light, the others pale blue, passed ones faint: seen still in the in-game pictures (the gold ring and the pale blue ones round the course); the pulsing not visually verified.
- The veils' light drifting up (animated textures), the still water's caustics, the fire tiles flickering and burning: implemented, not visually verified.
- No new player animations: in the trials the player has no bending.

**Sounds**

- New (all implemented, not heard): the orb's giggle, chime, appearing and voice (a high, bubbly dialogue blip); the gates opening (a choir over grinding stone); a gate sealed (a temple bell); walking through a gate; arriving; being taken back to a start (a reversed shimmer); a trial passed (a fanfare of bells); becoming the Avatar (a drone swelling into a sung chord, bells, thunder); the water's ripples and its splash back; the fire trial's warning throb, countdown ticks, the fire bursting up, a round survived and being caught; a ring flown through; drinking the potion and refusing it; saying no or quitting; the dragon egg's return; the toast.

**Not done / known issues**

- **Not played by the owner yet**: everything of this round is implemented, not visually verified and not heard.
- The air trial needs land that has never been saved: on a world whose every chunk 2,000 to 20,000 blocks out has been explored it gives up after 20 tries and says so (try again).
- A potion that is lost without an item entity (cleared with `/clear`, or inside a shulker box that is destroyed) is not noticed, so the egg does not come back for it.
- The orb, the rings and the trials' state are server-side; a server restart while someone is in the trials puts them back in the hall when they join (their items stay safe).
- The earth course's time (about 45 seconds) is estimated from the jump distances; the real time depends on the player.
- Entrance shafts generated before this round keep their blocks: a rare old one may still have its gap (new ones cannot).
- **The jars:** the draft release "Avatar Bending test build 1b56a76" (CI run #452: both jars built and smoke-tested), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-1425b7eea89409fcf1ba: `avatarbending-0.1.0.jar` (full) and `avatarbending-lite-0.1.0.jar` (lite). The release before it (a4633ae, CI run #451) still had the dragon egg that could not come back while nobody was in the End.

**Deviations**

- An Avatar or a player without an element cannot drink the potion (it says why and stays in the inventory).
- Becoming the Avatar this way loses sub-bending (lightning, bloodbending), as for any Avatar in this mod.
- The dragon egg does not return when someone becomes the Avatar (config `trials.eggReturnsAfterAvatar`).
- The water trial's "move too quickly" is measured as the player's speed over the water: sneaking is always calm.

## Requests round 28 (Water Whip and Tide Shield switched, vanilla exp only a little)

**Done** (decision 136)

- **Vanilla exp now helps only a little**: every 5 points of vanilla experience you pick up give 1 bending exp (`exp.vanillaExpFactor` 0.2; round 27 gave 1 for 1), and vanilla experience gives at most 50 bending exp in each Minecraft day of play (20 minutes of game time, `exp.vanillaExpCap`, `exp.vanillaExpCapTicks`). A zombie's orbs give 1 bending exp, about half of one Gust; the Ender Dragon's 12,000 points give 50 instead of every ability at once. Bending is still the way to unlock abilities. A config file written by round 27 picks the new value up by itself (unless you changed it).
- **Water Whip in slot 1, Tide Shield in slot 2**: this switch was already in round 27's jar: Water Whip is water's first ability, the tap of slot 1, from the start; Tide Shield is the second and goes into slot 2 when it unlocks at 40 bending exp; a save from before is moved over when you join. It stays that way, and the smoke test now proves it on a real server. A game that still shows Tide Shield in slot 1 is running a jar from before round 27.
- **The smoke test checks both** (`ProgressionTest`, in both jars): a new bender of each element has its slot 1 ability with no exp; a new waterbender's slot 1 is Water Whip and Tide Shield lands in slot 2 when it unlocks; a round 26 waterbender's save (Water Whip in slot 2, Deep Freeze in slot 3) becomes Tide Shield in slot 2 and Deep Freeze in slot 3, with Water Whip in slot 1; 50 points of vanilla experience give 10 bending exp, 12,000 more stop at 50, taking experience away takes none, and a player without an element gets none.
- **The jars:** the draft release "Avatar Bending test build 546b51f" (CI run #454: both jars built and smoke-tested, the new progression checks passed in both), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-044aaf5e2bec9e32ea4a: `avatarbending-0.1.0.jar` (full) and `avatarbending-lite-0.1.0.jar` (lite).

**Animations**

- None new or changed.

**Sounds**

- None new or changed.

**Not done / known issues**

- Not seen by the owner yet: the slot order and the new exp rate are checked by the smoke test only.
- An experience farm still gives up to 50 bending exp every Minecraft day.

**Deviations**

- Asked to switch Water Whip and Tide Shield, the round keeps them where round 27 put them (Water Whip first, as asked in round 27) instead of switching them back, which would have put Tide Shield in slot 1 again. Putting Tide Shield first again is a small change if that is what was meant.
- The cap of 50 bending exp a Minecraft day was not asked for: without it the Ender Dragon alone (12,000 points, 2,400 bending exp even at a fifth) unlocks every ability, which is more than "a little".

## Requests round 29 (a version without the trials: the Avatar picked on the selection screen)

**Done** (decision 137)

- **Two classic jars**, with everything of the mod except the trials of the Avatar:
  - `avatarbending-classic-*.jar` ("Avatar Bending Classic"): the full mod without the trials;
  - `avatarbending-classic-lite-*.jar` ("Avatar Bending Classic Lite"): the lite edition (no Koizilla, no spirit wilds) without the trials;
  - left out: the Potion of Trials' recipe (and the potion in the creative tabs), the trials' dimension, the hall and the four trial rooms, and the six trial achievements (The Trials Begin, On the Wind, Still Waters, The Long Climb, Through the Fire, The Avatar Reborn);
  - kept: everything else new, from vanilla exp giving a little bending exp (a fifth, at most 50 a Minecraft day) to the free first ability, Water Spout coming with water and Water Whip in slot 1 with Tide Shield in slot 2.
- **The Avatar is picked on the selection screen**, the fifth card beside Air, Water, Fire and Earth, as before round 27. That card was never taken away: in the normal jars too a new player can pick the Avatar there; the trials were only a second way, for players who already have an element. In the classic jars there is no second way (an operator's `/element` still changes anyone's element).
- **A world played with another jar**: a Potion of Trials someone still has is refused in a classic jar ("the classic edition of the mod has no trials") and kept; a player who was inside the trials when the world was last played comes home with all their things and effects as they join.
- **Found and fixed on the way**: such a player (inside the trials when the trials are gone) would have been sent back towards a hall that did not exist in the first tick after joining, which could crash the server; now they go home first.
- **Smoke-tested**: CI builds all four jars and smoke-tests each in its own world. The classic jars check that nothing of the trials is left, that a brought potion is refused and kept, and that a player saved inside the trials comes home with their things; every jar checks that a player with no element can pick the Avatar on the selection screen.

**Animations**

- None new or changed.

**Sounds**

- None new: a refused Potion of Trials plays the trials' existing refusal sound.

**Not done / known issues**

- **Not played by the owner yet**: the classic jars are checked by the smoke tests only.
- **The trials' code and art are still inside the classic jars**, switched off and out of reach (no recipe, no dimension, nothing in the creative tabs). An operator's `/give` can still make a Potion of Trials there; drinking it is refused.
- **Use one jar, not more**, and the same one on a server and its players. A dragon egg used for a Potion of Trials in a world played with another jar stays used in a classic jar (unless that potion is destroyed: then the egg comes back to the End as before).
- In the classic jars a bender who already has an element cannot become the Avatar by playing: only by an operator's `/element`, as before round 27.
- **The jars:** the draft release "Avatar Bending test build 89058cc" (CI run #457: all four jars built and smoke-tested), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-5de13fd586c252b8ae61: `avatarbending-0.1.0.jar` (full), `avatarbending-lite-0.1.0.jar` (lite), `avatarbending-classic-0.1.0.jar` (classic) and `avatarbending-classic-lite-0.1.0.jar` (classic lite). The draft "Avatar Bending test build c88770d" holds the same four jars, built from the same code one commit earlier (CI run #456; its commit message happened to name the release tag).

**Deviations**

- **Two classic jars instead of one**: the owner asked for "a version"; a classic jar of each edition means that whichever of the two they play (full or lite), there is one without the trials.
- **The selection screen was not changed**: it already had the Avatar card in every jar; the request was read as "the trials gone, the card the only way", which is what the classic jars are.

## Requests round 30 (no trace of what a jar leaves out)

**Done** (decision 138)

- **The jars without something now hold nothing of it.** The lite and classic lite jars hold nothing of the Koizilla or the spirit wilds: Koh, Wan Shi Tong and his library, the wild spirits, the lost souls, the Fog of Lost Souls and its insanity, the element entrances, the Potions of Spirit Passage and Peaceful. The classic jars hold nothing of the trials of the Avatar. The gone things are:
  - not in `/summon`, `/give`, `/effect`, `/place`, `/locate` or any other command, not in the creative tabs, and not registered at all;
  - not packed: no textures, models, sounds, lang lines, data, achievements, config settings or code.
- **Why it was still there**: the editions of rounds 24 and 29 left out only data. Every jar carried the whole mod's code and art, with the left-out parts switched off. The new check finds 4,781 leftovers in round 29's classic lite jar.
- **How**:
  - The Koizilla, the spirit wilds and the trials are now **extensions**: each registers everything it adds itself, and the rest of the mod reaches it only through a small set of hooks.
  - A jar is built without the extensions it leaves out. Their code is not compiled in, and their files are not packed.
  - What each jar leaves out, and the shared files rewritten without it (lang, sounds, config defaults, tags, loot tables), is generated by `tools/gen_editions.py` from the list in `tools/editions_modules.py`. Round 24's and 29's `gen_lite.py` and `gen_classic.py` are gone.
- **Checked three times**:
  - the generator refuses to write an edition while anything kept still names something left out;
  - each jar's smoke test writes down every registry entry, achievement and command path it has;
  - `tools/ci/check_edition.py` then checks the jar: every file, every class (names and texts inside the code), the mod's metadata, that list, and the config file it wrote.

  All four jars passed in CI run #461.
- **The config file follows**: settings that an earlier jar had and this jar does not are taken out of `avatarbending.json`. A player who moves from the full jar to a lite one is left with no Koizilla or wilds settings; settings they added themselves stay.
- **A player saved somewhere the jar does not have** (inside the trials or the spirit wilds, when the world was last played with another jar) wakes at their respawn point with a message, instead of in the overworld at the same coordinates (inside rock, in the air or under the world).
- **Found and fixed on the way**:
  - the moon seal of the spirit oasis made the server log eight warnings each time world generation placed it ("Tried to load a block entity ... but failed"). It no longer does;
  - the world test of the element entrances could fail on an unlucky world (CI run #464: "the seal does not close again"). The test puts a shrine over land that already has its animals, and one left standing where the seal now is kept it open, since a seal never closes on anyone in it. The test now clears the seal first, and names whatever is in it if it still stays open. In a real world the shrine is built before any animal appears.
  - the CI's screenshot job lost the full jar's pictures (run #463): Loom clears the game's run folder when the next client (classic lite) starts. Each client's pictures are now moved out of it first;
  - the screenshots of the beam clash showed a tree: the one grown for the Earth Lift test stood between the camera and the clash. It is cleared away after its test now.
- **For players**: the full jar plays as before. The lite, classic and classic lite jars play as in rounds 24 and 29, without anything of what they leave out.

**Animations**

- None new or changed.

**Sounds**

- None new or changed. The smaller jars no longer contain the sounds of what they leave out (implemented, not heard).

**Not done / known issues**

- **Not played by the owner yet**: the four jars are checked by CI only (builds, smoke tests, world tests, the edition check).
- **A world moved to a smaller jar loses what that jar leaves out**, as with any removed mod. Minecraft drops the blocks, items, creatures and saved player data it does not know: the Koizilla's and the wilds' blocks and creatures in a lite jar, the trial rooms in a classic jar. Also:
  - things the trials kept safe for a player saved inside them are lost in a classic jar;
  - a dragon egg spent on a Potion of Trials does not come back there (round 29's classic jars still gave it back when the potion was destroyed: that was the trials' own code).
- **The respawn-point rescue needs a save written by a round 30 jar or later**: a player saved inside the spirit wilds or the trials by an older jar is not caught, and is put in the overworld at the same coordinates by Minecraft.
- **The rescue is only as fresh as its last record**: the level is noted on join, leave and respawn, and every second. A player whose server stopped within a second of entering another level, without leaving normally, is not caught.
- A config file older than round 17 (decision 125) has no record of earlier defaults and keeps settings it does not know.
- `gen_editions.py` follows names written out in code and data. A sound, lang key or texture name put together while the game runs would not be seen, though the jar check would still catch any of the left-out parts' own names.
- The insanity vignette and Koh's screens are now drawn after the mod's other HUD parts, and the Koizilla's key is registered after the other keys. Neither should be noticeable.
- **The jars:** the draft release "Avatar Bending test build c59daa0" (CI run #466: all four jars built and smoke-tested, the lite, classic and classic lite jars passed the edition check, and real clients of the full and classic lite jars took their screenshots), https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-1695cd9193c9262d0272: `avatarbending-0.1.0.jar` (full), `avatarbending-lite-0.1.0.jar` (lite), `avatarbending-classic-0.1.0.jar` (classic) and `avatarbending-classic-lite-0.1.0.jar` (classic lite).

**Deviations**

- **The classic jars hold no trace of the trials either**: the owner asked this for the jars without the Koizilla and the spirit wilds; the classic jars were held to the same rule.
- **Two shared pieces go along**: the conversation box (Wan Shi Tong, Koh and the trials' orb) and the element stones (the entrances' and trial rooms' glyphs, runes, crystals and passage stone). Each is left out only when both the spirit wilds and the trials are, so only in the classic lite jar.
- **Source code is published with the full jar only**: a sources jar of a smaller edition would only show what it leaves out.

## Requests round 31 (the basic bending moves new from scratch to look at, the owner's selection screen and ability symbols)

**Done** (decision 139)

- **All 33 basic abilities look completely new**, for whoever bends and for whoever watches, players and NPCs alike. They do exactly what they did: reach, damage, cost, cooldown and the frame each thing happens on are the same. They are painted in one style, that of the owner's ability symbols: bold shapes in a few flat tones, curled ends, crescents and golden four-point glints, in square pixels like the game's own.
  - **Fire** is living ink. Fireball: a comet with a white-hot head that tears into tongues. Flame Stream: two strands that twist into one roaring body. Inferno Blast: the same, huge, with golden wheels at the fists and a whole sun behind them at noon. Fire Jet: a jet from each sole and a bow wave of flame round the flyer. Flame Guard: a wheel of crescents. Fire Bow: two blades of light wrapped in climbing flame, a golden arrow, a thin beam that cools in the air. Fire Slam: a gathered sun, then a crown of fire. Fire Daggers: long thin blades of gold light along the forearms, without sparks (decision 130). Ember Skin: fire that winds round a firebender who stands in it and lets go in embers. Blue fire and the noon sun have their own colours.
  - **Water** is ribbons, **ice** is cut crystal. Water Whip: one long ribbon that cracks at its tip. Tide Shield: its symbol standing in the air. Deep Freeze: a snowflake that springs open, then clear ice with crystals round its victim. Crashing Wave: a breaker with a crest of foam, a hollow face and a thin sheet of water left behind on the ground. Icefall: a whirl that grows spikes. Frost Barrage: two-toned lances waiting on a ring of frozen water. Water Cannon: a ball between the palms, let go as a wound jet. Water Spout: a waisted pillar with ribbons round it. Under the **full moon** all of it is violet with golden stars and has shapes of its own: two tentacles, a shield with six turning arms, a second wave behind the first, twin twisted beams and spouts, three great spikes round a star.
  - **Air** is brush strokes. Gust: three strokes that wind round each other and end in curls. Vortex Beam: a white heart in a tunnel of rings. Air Scooter: a wound-up ball. Gale Slash and Staff Slash: crescents with brushed wings. Stomp Burst: eight rays over the ground, cracks that shine, then the thick dust. Twister: loop upon loop of brushed wind. Wind Sphere: three tilted rounds. Sky Tempest: a pinwheel of four curled arms. The wind also follows the hands through every airbending motion, and Light Step's soft landing shows now.
  - **Earth** is the real blocks of its ground, cut square, with dust and light in the cracks. Stone Wall: pillars that shoot up side by side. Boulder Throw: a square block torn out with its turf and a root of rock, small blocks circling it. Rising Pillar: one great pillar growing course by course, or a bridge whose stones roll up and lock. Stone Armor: a suit of hewn stones that flies up out of the ground. Stone Fists: great fists built of blocks. Dust Veil: a cloud heaped up like a thunderhead. Earth Lift: the real ground coming out in a ring of light. Earth Wave: the ground rising in square pillars under its rider, like keys being played.
  - **The clash of two beams** is drawn anew with them: two streams that press into a knot of light, swell with every push and break through.
- **Not touched**, as asked: lightning, bloodbending and the Avatar State's ten giant moves. The Koizilla too.
- **One's own view** of every move: both arms do the real motion in first person, with the fists low and never over the crosshair, and the fire, water or wind leaves those very fists. The boulder one holds up hangs lower and smaller for oneself; bursts right before the eye keep small enough to see past.
- **The element selection screen** is the owner's picture: the painted sky, the "Avatar Spiritbound" lettering, five framed cards. The card under the mouse grows a bit and lifts; picking one washes the whole screen in its colour; then the button at the bottom confirms. The Avatar's card stays in every jar.
- **The ability symbols** are the owner's sheet, pixel for pixel: 64 symbols with their full-moon and noon versions, in the hotbar, the skill tree and the unlock toasts, clean at every GUI scale. The sheet has none for the Koizilla's seven moves; those are drawn in its style (full and classic jars only).
- **An effects engine of our own** draws the moves (`client/look/`): shapes built in code every frame and painted by the mod's own shaders, instead of soft sprites and Blender meshes. Fire, ice, dust and stone are solid and write depth, so fire cannot vanish over ice or water any more (decision 133), and nothing turns into a flat pale wedge in first person (decision 129).
- **Seen in the game's own pictures and put right before anyone played it.** The CI's shots job runs a real client that plays every move and photographs it from the side, from behind and in the bender's own view (`LookShots`), and the screens (`ScreenShots`). It showed:
  - whoever rode a wave of water or earth sat on it: they stand now;
  - the body sank half-way back to the standing pose between two motions;
  - Gust's strokes were too wide right before the eye;
  - the back of the Crashing Wave had white stripes that read as cracks, and its trail looked like scales;
  - a fireball began beside the hand that threw it, and one's own boulder covered the crosshair;
  - the bow and one's own arms were partly outside the picture;
  - whoever a Rising Pillar carried was drawn inside the stone on other players' screens;
  - the stones of the bridge came after its real blocks, and showed where the bridge ends in a hill;
  - loose stones stayed dark after an Earth Lift;
  - a scorch mark hung in the air on a burning block in a clash;
  - Ember Skin still had its old look.
- **Seen from further away**: bursts are sent to players within 72 blocks (was 32) and drawn within 80 (was 48), since a boulder or a Fire Bow's shot often lands further off than that.
- **For whoever works on it next**: `tools/look_preview` plays the looks of all the moves without the game, with the mod's own shaders; `LookShots` photographs any of them in the game; `tools/gen_element_anims.py` holds every body motion as a few readable poses. NOTES.md §4.41.

**Animations** (implemented, not visually verified)

- **83 body motions choreographed anew** (`tools/gen_element_anims.py`): every tap, charge, release, loop and end of the basic moves of air, water, fire and earth, after the martial art behind each element (Ba Gua, Tai Chi, Northern Shaolin, Hung Gar). Whole-body moves: feet that step, hips that lead, a torso that bends at the hips. Two are new: carrying the raised boulder (`earth/boulder_hold`) and riding the Crashing Wave (`water/crashing_wave_ride`).
- The events (the frames on which something happens) are the same in every one of them.
- **A move done on the run keeps the legs running** (`stance`); the arms follow the look up and down for the time of the blow (`aim_arms`); one motion flows into the next without the body standing up in between.
- Fire Daggers, Stone Fists, the beam clash and the full-moon tentacles keep their round 17 and earlier motions, with the new looks on them.

**Sounds**

- None new or changed: every moment that is shown already had its own sound on the same frame, and the cues were carried over to the new motions (implemented, not heard).

**Not done / known issues**

- **Not played by the owner yet.** What is known comes from the offline preview and the shots job's still pictures (a software-rendered client on a flat world by day and by night). How the moves flow at a real frame rate, and what a big fight costs in frames, has not been seen. The heaviest look (the full-moon Crashing Wave) is about 8,000 squares a frame, most moves are 300 to 2,000.
- **Never tried together with a shader mod**: the looks have shaders of their own.
- **The bosses' own attacks** (Hama's and Iroh's telegraphed ones, `npc.boss_*`), the Avatar State, bloodbending and lightning keep their older, softer look beside the new moves.
- **In one's own view** a Stone Wall raised right in front fills the view, Inferno Blast at full power fills much of it, and at the end of an Earth Wave ride the camera drops through the settling blocks for a moment. That is what these moves do.
- The flames on burning creatures and the fire over one's own view are Minecraft's own.
- All sounds are still generated placeholders.
- **The jars:** THE_JARS_LINE

**Deviations**

- **"Avatar Spiritbound" stands only on the selection screen**, as the owner's picture has it. The mod itself is still called "Avatar Bending" (jars, mod list, menus): a new name is the owner's to decide.
- **The texts on the cards** are one short line per element, as in the picture; the longer descriptions are gone from the screen (the abilities are described in the skill tree).
- **The clash, Light Step's landing and Ember Skin** were remade as well: they belong to the basic moves and would have stood out.
- **The sub-bending and Avatar State symbols** changed too, since the owner's sheet has them; only their symbols, not their moves.
