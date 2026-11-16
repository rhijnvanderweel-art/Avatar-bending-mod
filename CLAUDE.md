# CLAUDE.md: Avatar Bending (Minecraft 26.3 Fabric mod)

This file is loaded automatically into every new session. It has the rules, the workflow and the traps. **The full
map of the code is `NOTES.md`**. It covers every system, how a bend works end to end, the animation format, NPCs,
structures, recipes for common changes, history and known issues. Its generated appendix lists every ability, every
animation file with its motion, every sound cue, every config default, every registry entry and packet, and a
one-line description of all 433 classes. Read the relevant NOTES.md section before you change a system.
`PLAN.md` §18 has the numbered design decisions (129 so far).

## The project

A Fabric mod based on *Avatar: The Last Airbender*, for the owner (GitHub user `rhijnvanderweel-art`, repository
`rhijnvanderweel-art/Avatar-bending-mod`; it was called `avatar-mod-pictures` until round 10, and the old name's API
URLs no longer answer). The work is on branch `claude/avatar-bending-mod`; `main` only holds the owner's pictures.

- Elements: air, water, fire and earth, plus the Avatar.
- Sub-bending: lightning and bloodbending (a player's Puppet Master possesses the target, `ability/blood/Possession`). Full-moon and noon variants. The Avatar State, with its own ten giant moves (`ability/avatar/AvatarMoves`).
- NPCs:
  - Hostile benders.
  - Hama: she waterbends and bloodbends (the old Puppet Master hold), and drops the key to her locked chest when
    defeated by bending (NPCs killed without bending drop nothing).
  - Iroh: tea, one lightning scroll per Iroh, the evil meter. Hama and Iroh fight as real bosses (boss bar, second
    wind, telegraphed attacks of their own in `npc/BossMoves`, health scaled by the number of players).
  - Peaceful Water Tribe benders, Air Nomads and (non-bending) Kyoshi Warriors.
  - Every NPC bender has the benders' blessing (blocks most non-bending player damage); Fire Nation raids.
  - Roku's and Kyoshi's spirits (seen only by avatars) teach full potential.
- Items: the waterskin, the wind staff (worn in the chest slot; a glider with boosts), three scrolls, the benders'
  blessing and the Fire Nation revenge potion.
- Eight terrain-fitting structures: the Fire Temple (and its Roku variant), the Northern Water Tribe, Hama's village,
  Iroh's tea camp, the air temple with the sanctuary of the Avatars, Kyoshi Island and the Fire Nation wreck.
- Meditation and a Spirit World (its own blocks, floating islets) with Tui and La.
- The Koizilla (round 18): a 100-block giant of water a player becomes with La (`ability/koizilla/`), its own seven
  moves (round 20 added the water form, the whirlpool and Spirit Regeneration) and a spirit bar.
- The spirit wilds (round 20): a second spirit world under the overworld's bedrock (`spirit/SpiritWilds`), with the
  Fog of Lost Souls (insanity), wild spirits, Wan Shi Tong's library (`spirit/library/`) and Koh's lair
  (`spirit/koh/`).
- 51 achievements.

All 12 planned phases and twenty request rounds after them are finished.

**Current state**: requests round 20 (decision 128) is done (NOTES.md §4.30, PROGRESS.md "Requests round 20"):
**the spirit wilds** (fall through the bedrock; three biomes, 26 blocks, wild spirits; the Fog of Lost Souls with its
insanity meter and the Potion of Peaceful; Wan Shi Tong's library with marked treasure that never leaves, his seal and
the ride home; Koh with his emotion rules, keys, jumpscares, face theft, questions, the secret of Tui and La (now
needed to reach them) and a three-faced boss fight), the Koizilla's water form, whirlpool, regeneration and spirit
bar, Fire Jet (instead of Crescent Kick), fire and air redrawn with soft sprites (`client/render/Vfx`), a rebuilt
beam clash, more bending damage against mobs, 24 achievements, and two 26.3 traps fixed (block state caches and the
heightmap tag, see the API facts). The CI's artifact storage is full: the jar now comes as a **draft release**
(a commit with `[release]` in its message; see Building). Nothing of round 20 has been seen or heard by the owner
yet. The shots job (`SpiritWildsShots`, `AbilityShots`, `KoizillaShots`, `BlueFireChecks`) photographed the wilds,
its creatures, Koh's screens, the moves, a clash between two dummies, a Fire Jet flight and the water form; those
pictures found wild spirits that could not be made at all (see the API facts), a turf that read as static, a
ball-shaped water form, tiny Fire Jet flames, a practice clash that died outside fighting mode and a missing config
key, all fixed; it also shows the library (outside and its hall), Koh's lair and the Fog of Lost Souls. A shot taken
20 ticks after raising the view distance shows only fog: wait about 100 ticks. Round 20's jar (commit `3a11a69`, CI run
#386 passed): the draft release "Avatar Bending test build 3a11a69",
https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-3d4f4e4ba9aed47cad79
Round 19 (decision 127, NOTES.md §4.29): **the Koizilla remodelled after the
owner's three pictures**. The owner had played round 18: the giant looked weird and the sky and the sea showed
through it. Now:
- the model is signed-distance primitives meshed by marching cubes, decimated with pyfqmr, unwrapped with xatlas and
  painted in Python (`tools/blender/koizilla_shape.py` + `build_koizilla.py` → the ABR2 rig `models/rig/koizilla.abr`
  and `textures/entity/koizilla/*.png`);
- the body is drawn **solid** (`entitySolid`), with additive glow passes on it (glow map, fresnel rim, caustics), and
  `SoftGlow.haze` stopped every soft glow in the mod darkening;
- animations with anticipation, follow-through and springs (`KoizillaPoser`); fist trails, rings, cracks, rubble;
- Glacier Spikes every half second (`IceSpikes` owns the ice: crystal clusters); the domain a sloped body of water
  (`Domains.profile`, shared by server and client); 1.2 blocks a tick on land;
- blows land on their tick (cross-fades, not easing every frame), it crouches into its column to reach the ground, the
  rider and a held creature follow the drawn pose on clients, smashes are aimed where the fists reach the ground, and
  the camera stands 86 blocks back and 38 above the eyes (the crosshair just over its crest);
- two new ways to see the client side without the game: `tools/koizilla_frames/run.sh` (the real poser, offline,
  rendered in Blender) and the CI's `shots` job (`[shots]` in a commit message: real in-game screenshots, see below).
The last code commit is `f7b225e` (CI run #363 passed: build, smoke test, world test with a smash, gameplay test). The
jar: https://github.com/rhijnvanderweel-art/Avatar-bending-mod/actions/runs/43648475373/artifacts/14135355942
Round 19 has been seen only in the shots job's software-rendered screenshots, not yet by the owner (sounds unheard).
Round 18 (decision 126, NOTES.md §4.28): **the Koizilla, "the base"**: a 100-block giant of water a player becomes
with La, ridden in its chest (`KoizillaEntity`, the pose solved by `KoizillaRig`), hit through six `KoiBody` pieces
found by `LevelMixin`; La's transformation, the far camera, waves round the hotbar; four moves (fists with grab and
throw, Ocean's Wrath, the domain, ice spikes); swimming with a waterline and clinging water. Granted with
`/bending creative koizilla @s`, `B` transforms, three sneaks end it.
Round 17 (decision 125, NOTES.md §4.27): Fire Daggers as Blender blades of living fire (blade tracks, four stabs); a
real phoenix and its blast wave; beam clashes redrawn; Ocean's Wrath 2400 wide; **the config follows changed
defaults** (`BendingConfig`, `tools/gen_config_history.py`: rerun it whenever a default changes). A hotfix after it
(`58eccd3`) let the tsunami packet carry 129 columns (it allowed 64 and disconnected every client).
**Rounds 17 to 20 live on branch `claude/upbeat-bohr-qtwwwm`** (the branch those sessions were given), on top of
round 16 of `claude/avatar-bending-mod`. They have not been brought into `claude/avatar-bending-mod`: ask the owner,
or fast-forward it if they say so, before building on the older branch.
**Why the owner may never have seen some earlier changes**: until round 17 a config file kept the numbers it was
first written with, so defaults changed in later rounds (tsunami width, crater sizes, ...) did not reach a player
with an older file. When the owner says a change "did nothing", check whether it was a config default first.
Round 16 (decision 124): Ocean's Wrath's wave no longer vanishes: it renews its own chunk ticket
(`ModEntities.TSUNAMI_TICKET`, `TsunamiEntity.keepTicking`) so it ticks beyond the simulation distance, and
`OceansWrath` ends right after the release instead of discarding the wave when cut short (NOTES.md §4.26).
Round 15 (decision 123): the tsunami carries far more debris where it can be seen: every piece has a `Ride` in
`TsunamiEntity` (churning at the foot of the face, rolling over the lip, swirling round a caught player), the oldest
pieces break up to make room (NOTES.md §4.25).
Round 14 (decision 122): the Fire Bow in both hands in first person, gliding in vanilla third person with the glider
on the body (`GliderLayer`), Stomp Burst's stepped cracks and delayed thick dust, the tsunami sent to clients by
`Payloads.Tsunami` (`TsunamiClient`), longer, thinner, wider, finer, tearing ground and whole trees, and
`/bending debug tsunami` (NOTES.md §4.24).
Round 13 (decision 121) removed elite mode and Tailwind and added the Fire Bow, the worn glider, the real tsunami,
the rebuilt Spirit World and real bosses (NOTES.md §4.23).
Rounds 11 and 12 (decisions 119-120) added and grew elite mode; it is gone now (NOTES.md §4.22).
Round 10 (decision 118) put the oasis behind the moon riddle, gave the sanctuary doors a cutscene, made every
cutscene invulnerable and remodelled Stone Armor and the ice in Blender (NOTES.md §4.21).
Round 9 (decision 116) made the big impacts bigger; round 8 (decision 115) was the big update (see PROGRESS.md).

**The trailer** (decision 117): `trailer/` holds a scripted Blender trailer for the mod (see `trailer/README.md` and
NOTES.md §4.16c). EEVEE does render headless here once `libegl1 libegl-mesa0` are installed (software OpenGL).

**The owner has started playing the mod** (round 7 was their first in-game report). Anything they have not reported
on is still unseen and unheard; keep writing "implemented, not visually verified / not heard" until they confirm.
All art and sounds are generated placeholders.

## Rules from the owner (keep following them)

- **Every round**:
  - a passing CI build;
  - update `PROGRESS.md`: a new section with **Done**, **Animations**, **Sounds**, **Not done / known issues** and
    **Deviations**;
  - update `TESTING.md`: a new section whose checks include **"2 players"** and **"Animation review"**
    subsections;
  - update `README.md` when players would notice the change;
  - add a numbered decision to `PLAN.md` §18 (next number: **130**);
  - then commit and push.
- **Decide, don't ask.** Make reasonable design choices yourself and record them as PLAN.md decisions. Ask the
  owner only about things that are truly theirs to decide.
- **No silent stubs.** Anything not done or done differently goes under *Not done* or *Deviations* in PROGRESS.md.
- **One config file**: every tunable number goes in `src/main/resources/avatarbending_defaults.json`, with a
  `_comment`, and is read through `BendingConfig.get()`. Nothing hard-coded. After changing a default, run
  `python3 tools/gen_config_history.py` (decision 125: it lets configs from before round 17 pick the change up).
- **Art**, verbatim from the owner: *"Images are visual reference only. Do not copy artwork from the show or
  textures and UI assets from other mods."* The official element symbols in `reference/symbols/` are the one
  allowed exception. All art is original pixel art made by the scripts in `tools/`. The owner cares a lot about
  good character skins (Hama, Iroh); ordinary benders can be low detail.
- **Animations are top priority**:
  - Every ability move gets a real animation.
  - Damage, sound and particles land on the animation's event frame.
  - Write "implemented, not visually verified" for animations and "implemented, not heard" for sounds until the
    owner confirms them.
- **Sounds for everything**, and **effects visible to every player** (multiplayer).
- **Server-authoritative**: the client only sends intent and draws; all logic and checks run on the server.
- Git:
  - Work on and push to branch **`claude/avatar-bending-mod`**.
  - **No pull request unless the owner asks.** The owner opened PR #1 ("Phase 1: …", branch → `main`) themselves;
    it follows the branch. Leave it alone: don't merge it, retitle it or comment on it unless asked.
  - Never put model names or identifiers in commits, code or docs.
  - The owner writes informally, sometimes in Dutch-influenced English. They usually want a **download link** to
    the jar when a round is done (see below).

## Toolchain

- Minecraft **26.3**: unobfuscated, **Mojang names**, no mappings line.
- Fabric Loader 0.19.5, Loom `1.18-SNAPSHOT`, Fabric API `0.164.0+26.3`, Java 25, Gradle 9.7.1 wrapper.
- Group `com.avatarbending`, mod id `avatarbending`. No third-party libraries (no GeckoLib, no animation library).
- Common code is in `src/main/java`, client-only code in `src/client/java` (split source sets). Mixins are listed
  in `src/main/resources/avatarbending.mixins.json` and `src/client/resources/avatarbending.client.mixins.json`.
- Python 3 tools in `tools/` need Pillow, numpy and scipy (`tools/requirements.txt`). Sounds also need ffmpeg.
- Blender (decision 113): `tools/blender/` scripts model the tsunami, the Earthen Moon, the Fire Bow, the fire dagger
  and the phoenix (flame meshes share `build_fire_bow.py`'s helpers and textures) and shoot the cutscenes. They
  run with Blender as a Python module (`bpy` 5.2.3 from PyPI, needs Python 3.13, ~400 MB): make a venv in the
  scratchpad, `pip install -r tools/requirements-blender.txt`, then `python tools/blender/build_all.py`. blender.org
  is blocked; PyPI works (resume a stalled wheel download with `curl -C -`). Only Cycles renders headless. Look at
  the storyboards in `tools/blender/previews/` with the Read tool before pushing. The Koizilla is not modelled in
  Blender: `build_koizilla.py` sculpts it from signed distances (`koizilla_shape.py`) with scikit-image, pyfqmr and
  xatlas (all in the requirements file) and uses Blender only for its previews.

## Building: there is no local build

The container's network blocks the Mojang and Fabric maven hosts, so **`./gradlew` cannot run here**. Don't try. All
builds run on **GitHub Actions**:

- `.github/workflows/build.yml` runs on every push except to `ci-inspect`:
  1. `./gradlew build`;
  2. uploads the `avatarbending-jar` artifact;
  3. runs the server smoke test (`AVATARBENDING_SMOKE_TEST=1 ./gradlew runServer`). The log must contain
     `SMOKE TEST PASSED` and no `ERROR` lines from avatarbending.

  The smoke test also runs `WorldTest` (all 4 structures generated, plus the quest checks) and `GameplayTest` (NPC
  fights; every ability cast for real). If compilation fails, an extra `errors` job prints just the compiler errors.
- **Wait for a run**: `tools/ci/waitci.sh <sha>` (or `waitci.sh <sha> inspect`) polls the public API and prints
  `completed success <run id> #<n>`. It sleeps between polls, so start it with the Bash tool's `run_in_background`
  and wait for it to finish. Never use a foreground `sleep`.
- **Read the logs**:
  1. Load the GitHub MCP tools with ToolSearch (`select:mcp__github__actions_list,mcp__github__get_job_logs`).
  2. `actions_list` with method `list_workflow_jobs` (owner, repo, run id) gives the job ids.
  3. `get_job_logs` with `job_id`, `return_content: true` and `tail_lines: 2500` returns the log. Large results are
     saved to a file.
  4. `python3 tools/ci/unfold_log.py <saved file> <out.txt>` turns it into plain text, then grep it.

  Plain curl of the log URL is blocked by the proxy. Fix every failure at its root cause. Never disable or skip a
  test.
- **In-game screenshots** (decision 127): a commit whose message contains `[shots]` also runs the build workflow's
  `shots` job: a real client runs `src/gametest` (`KoizillaShots`, a Fabric client game test, compiled only with
  `-PclientShots`) under Xvfb with Mesa's software rendering and takes screenshots (a few minutes). 26.3 opens its window
  with SDL3: under Xvfb only EGL works (`SDL_VIDEO_FORCE_EGL=1`); it tries OpenGL, then Vulkan (lavapipe), and if both
  fail it waits on an error box for ever (the job's watchdog stops it). The pictures are printed into the job's log as
  base64 (artifacts cannot be downloaded here): `get_job_logs` (it returns only the last 5,000 lines, saved to a file),
  `tools/ci/unfold_log.py`, then `python3 tools/ci/extract_shots.py <unfolded log> <dir>`, and look at them with Read.
  Change what is shown in `KoizillaShots` (a view distance under 8 puts the giant in fog).
- **Download link** for the owner: the account's artifact storage is full (uploads no longer fail the build, but
  they may not exist). Put `[release]` in the round's last commit message: the build job then makes a **draft
  release** with the jar (`gh release create --draft`); its page is
  `https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases` (drafts are visible to the owner only). When an
  artifact does exist: `actions_list` with method `list_workflow_run_artifacts` (run id) gives its id, and the link is
  `https://github.com/rhijnvanderweel-art/Avatar-bending-mod/actions/runs/<run id>/artifacts/<artifact id>`.

## Checking the real 26.3 API (the inspect workflow)

Write code against the real API, not from memory: 26.x changed many signatures.

1. Make a separate worktree on top of the inspect branch so the main checkout stays clean:
   `git fetch origin ci-inspect && git worktree add --detach <scratchpad>/inspect-wt origin/ci-inspect`.
2. Write the questions into `tools/ci/inspect.txt`, one per line. Commands:
   - `javap <class>`: member signatures.
   - `javapg <class> <regex>`: only matching members.
   - `src <class>`: decompiled source (Vineflower).
   - `srcpkg`, `ls <pkg/path>`, `grep <regex>`.
   - `fjavap` and `fgrep`: the same for Fabric API classes.
   - `res` and `lsres`: jar resources.
   - `assets <regex>`: vanilla sound and texture asset names.

   The header of `tools/ci/inspect.sh` lists all of them.
3. Commit, then `git push origin HEAD:ci-inspect` (a plain fast-forward push: the session's safety checks refuse a
   force push). `.github/workflows/inspect.yml` runs.
4. Wait with `tools/ci/waitci.sh <sha> inspect`, then read the log as above. The output is folded 30 lines per log
   line with separator U+2424; `unfold_log.py` splits them again.
5. Never merge `ci-inspect` into the main branch.

## 26.3 API facts already learned (traps)

- `ResourceLocation` is now `net.minecraft.resources.Identifier`.
- GUI: draw through `GuiGraphicsExtractor` / `extractRenderState`. HUD elements go through `HudElementRegistry`
  relative to `VanillaHudElements`.
- Keys use SDL3 scancodes. `KeyMapping.Category` is registered by `Identifier`.
- Rendering:
  - Players render through `AvatarRenderer` / `AvatarRenderState`.
  - The translucent entity render types (`entityTranslucentEmissive` and friends) write no depth, cull nothing and
    blend order-independently: a big model drawn with them shows the sky, clouds and water through itself
    (decision 127). Draw a body with `entitySolid` (opaque, depth, culled; hand it normals pointing straight up for
    full light and shade the colour yourself) and add glow on top with `energySwirl(tex, u, v)` (additive, emissive,
    writes depth, alpha cut at 0.1: only on a surface that is already drawn). `eyes` alpha-blends, it does not add:
    pass colours through `SoftGlow.haze`. Depth is reversed (greater-or-equal passes).
  - Entity renderers: `createRenderState`, `extractRenderState`, `submit(state, PoseStack, SubmitNodeCollector,
    CameraRenderState)`.
  - Block entity renderers: `extractRenderState(T, S, float, Vec3, CrumblingOverlay)`, and draw with
    `submitCustomGeometry(pose, RenderTypes.beaconBeam(tex, true), (pose, buffer) -> ...)`.
  - Register block entity renderers with Fabric `BlockEntityRendererRegistry.register(type, Renderer::new)`.
- There is no `ItemBlockRenderTypes` and no Fabric `BlockRenderLayerMap`. Translucency comes from
  `"force_translucent": true` on the texture in the block model.
- Blocks:
  - No `codec()` / `simpleCodec` override any more.
  - `BlockBehaviour.Properties`: `isViewBlocking` takes 4 arguments (state, level, pos, AABB-type); `isValidSpawn`
    takes 4; `isRedstoneConductor` and `isSuffocating` take 3.
  - `InteractionResult.TRY_WITH_EMPTY_HAND` exists.
- Game rules are built with `GameRuleBuilder` and lowercase ids (`avatarbending:do_burn_out`).
- Attachments: `AttachmentRegistry` with persistence, `copyOnDeath` and sync predicates. Changing data in place
  doesn't sync; set it again.
- Items and players:
  - `ServerPlayer.drop(ItemStack, boolean)` is gone: use `entity.spawnAtLocation(serverLevel, stack)`.
  - Look up vanilla entity types by registry id (`BuiltInRegistries.ENTITY_TYPE.getKey(...)`); the field names
    moved.
  - In 26.3 a player can only ride an entity type that can be saved.
  - Never move the view with `mc.setCameraEntity(other)`: `LocalPlayer` only sends its position and rotation while
    it is the camera entity. Place the camera in `CameraMixin` instead (decision 114).
- Targeting and mobs:
  - `TargetingConditions.Selector` is `(LivingEntity target, ServerLevel level)`. Whether a mob may target an entity
    goes through `canAttack` / `canBeSeenAsEnemy`.
  - Mob home API: `setHomeTo(BlockPos, int)`, `hasHome()`, `isWithinHome()`, `getHomePosition()`.
- Worldgen:
  - `RandomState` has no `sampler()`: use `randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED)`.
  - `StructureProcessor.processBlock(LevelReader, BlockPos target, BlockPos reference, BlockPos templateRelativePos,
    StructureBlockInfo info, StructurePlaceSettings)`, and `codec()` returns a `MapCodec`.
  - `TemplateStructurePiece.postProcess` recomputes the bounding box, so `PartPiece` overrides it completely.
  - On a live `ServerLevel` the `*_WG` heightmaps don't exist; map them to `WORLD_SURFACE` / `OCEAN_FLOOR`.
- Fabric `FakePlayer.get(level, new GameProfile(uuid, name))` gives players for server tests. A fake player never ticks and
  refuses to ride anything (`startRiding` is false), and its stamina starts at -1 (call `Stamina.refill`) so
  `tryStart` refuses even free abilities.
- `new ClipContext(from, to, block, fluid, entity)` throws a message-less NullPointerException when the entity is
  null (decision 126): always pass one. `Entity.invulnerableTime` is private.
- Blocks (decision 128): 26.3 builds block state caches (solidity among others) only for vanilla's blocks, so
  `ModBlocks.init` calls `initCache()` on every state of the mod's blocks. `BlockState.blocksMotion()` is gone; the
  `MOTION_BLOCKING` and `OCEAN_FLOOR` heightmaps read the tag `minecraft:blocks_motion_in_heightmap`: every solid
  block of the mod must be in it (`gen_structures.py`, `MOTION_BLOCKING`), or the ground reads as what lies under it
  and structures are placed there.
- Brewing is data (decision 128): `data/<ns>/recipe/brewing/<container>_<input>_<reagent>.json` (`tools/gen_brewing.py`).
- Dimensions (decision 128): a noise router has `chunk_surface_level` and `final_density` (a constant 0 for the
  first is fine); noise JSON is `{"base_amplitude", "base_octave", "octave_count"}`; the y gradient is
  `{"type": "minecraft:gradient", "axis": "y", "from_coordinate", "from_value", "to_coordinate", "to_value"}`.
- An entity's `tickCount` starts again on each client that sees it: time a synced animation by game time.
- `/place structure` refuses a structure reaching into chunks that are not loaded (the library and Koh's lair are that
  big): tests place one with `debug/StructurePlacer` (it generates every chunk first). 26.3's `Options` has no
  `hideGui`, and a client game test's screenshot always shows the HUD: in third person the hotbar hides the feet.
- `Mob`'s constructor calls `registerGoals()` before a subclass's constructor body runs: a field set there is still
  null in `registerGoals` (every wild spirit failed to be made this way, round 20). Add field-dependent goals in the
  constructor.
- The CI log only shows log lines matching ERROR/WARN/Exception: a crash's stack frames are not in it. A
  NullPointerException without a message is an `Objects.requireNonNull` or a switch on null inside Minecraft.

## Conventions in the code

- Tabs; one class per concept.
- A javadoc on **every class**, explaining what it is for in plain words, with decision numbers where they apply
  (`gen_notes_index.py` reads the first sentences). Comment density is moderate: say *why*, not *what*.
- Abilities:
  - Extend `ActiveAbility`, or `ChargedAbility` for charge moves.
  - Read numbers through `cfg()`.
  - Act in `onEvent("release")`, which fires on the animation's frame.
  - Call `fired(hit)` once the ability really did something, so exp is awarded.
  - Respect `harmless()`: animtest must not hurt or change anything.
  - Clean up everything in `onEnd`.
- Damage goes through `BendingDamage`. Block changes go through `BlockJobs` or `TempBlocks`, never `setBlock`
  directly. Light comes from `TempLights`. Delayed work uses `Scheduler.later`. Velocity changes use `util/Motion`
  so the moved player's own client gets them.
- Visuals: persistent looks come from `setVisual(n)` → `PublicBenderState` → a client layer or renderer. One-shot
  bursts go through `Fx.send(...)` → `FxPlayer`. Moving things are `BendingEffectEntity` subclasses.
- Generated files: **never hand-edit** `en_us.json` (from `tools/lang_base.py` + `gen_lang.py`), `sounds.json` and
  `sound_cue/` (from `tools/sound_defs.py`), the structure `.nbt` and worldgen JSON (from
  `tools/gen_structures.py`), advancements (`gen_advancements.py`), textures (the `tools/*_textures.py` scripts and
  `gen_textures.py`), `SOUNDS.md`, `ASSETS_TODO.md`, or the NOTES.md appendix (`gen_notes_index.py`), or the
  Blender outputs (`models/mesh/*.abm`, `models/voxel/*.abv`, `cutscene/*.json`, `tools/blender/blend/`,
  `tools/blender/previews/`; from `tools/blender/*.py`). Change the generator and rerun it.
- Animations are hand-edited JSON in `data/avatarbending/bending_animation/<group>/`, except Stone Fists, Fire
  Daggers and the beam clash's `common/clash_*` (`tools/gen_combat_anims.py`) and Air Scooter
  (`tools/gen_scooter_anims.py`). Check poses offline with
  `tools/pose_preview.py`. The Koizilla's animations are code: run the real poser outside the game with
  `tools/koizilla_frames/run.sh` (decision 127; it found blows landing late and short) before pushing a change to it.
- NPC AI only presses keys the way a player would. A toggle that fires on a *right* press won't work for NPCs (they
  strike with left clicks).

## Committing

- A Stop hook (`~/.claude/stop-hook-git-check.sh`) refuses to end a turn with uncommitted or unpushed changes. Commit
  and push before finishing.
- Push with `git push -u origin claude/avatar-bending-mod`. On network errors retry up to 4 times (2 s, 4 s, 8 s,
  16 s).
- End every commit message with the attribution lines the session's system prompt gives. Don't invent your own.
- Before a code push, re-read your diff against the 26.3 facts above. Use the inspect workflow for any API you
  haven't seen used in this codebase. One validated push beats three speculative ones.
- Long rounds: push working checkpoints, and wait for the green CI run before telling the owner a round is done.
  Then give the download link.

## Delegating

The owner's rounds are big; parallel sub-agents worked well for art (skins, textures) and structures. Give an agent
precise specs and ask for preview PNGs. Review those PNGs yourself with the Read tool before integrating. Agents
must follow the same art rule (original art only).
