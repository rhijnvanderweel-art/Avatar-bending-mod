# CLASSIC_LITE.md: Avatar Bending Classic Lite, the whole mod for the next AI

This file describes **the classic lite edition** of the Avatar Bending mod (`avatarbending-classic-lite-0.1.0.jar`,
"Avatar Bending Classic Lite"): everything a player gets in that jar, how each part works in the code, how to build and
test it, and the rules the owner set. It combines the two roles of `CLAUDE.md` (rules, workflow, traps) and `NOTES.md`
(the map of the code), but leaves out everything that classic lite does not contain.

- **Snapshot**: written after round 29, rewritten for round 30 (decision 138) and brought up to date with round 31
  (decision 139: the basic moves look and move new), on branch `claude/upbeat-bohr-qtwwwm`. Later rounds may have changed things. Where this file and the code disagree, the code
  wins. Update this file when you change classic lite.
- **Same code, four jars.** Classic lite is not a separate project. One source tree builds four jars. Since round 30
  classic lite is the shared mod built **without** three removable extensions, so nothing of them is in it: no class,
  registry entry, command, texture, sound, lang line, data file or config setting. Every change you make to shared code
  reaches all four jars. Section 1 explains this and what it means for your work.
- **More detail**: `NOTES.md` has the generated appendices: every ability (A), animation file (B), sound cue (C),
  config default (D), registry entry and packet (E), tool (F) and a one-line description of every class (G). Read
  them against the "left out" list in section 1.3: they cover all four editions (appendix E names what each extension
  registers). `PLAN.md` §18 has the numbered design decisions (1 to 139).

---

## 0. The fifteen things that bite (read these even if you read nothing else)

1. **There is no local build.** The container's network blocks the Mojang and Fabric maven hosts, so `./gradlew`
   cannot run here. Every build and test runs on GitHub Actions (section 3). Don't try gradle locally.
2. **Shared code.** A change to an ability, NPC, structure or screen changes the full, lite, classic and classic lite
   jars at once. Classic lite differs only by what it is built without: the Koizilla, the spirit wilds and the trials
   (and the talk box and element stones they share). See section 1.
3. **Shared code must never use an extension's class.** Classic lite is compiled without them, so such a use breaks
   its build. Shared code asks the hooks of `extension/Extension` and `client/extension/ClientExtension` instead. New
   features of the Koizilla, the spirit wilds or the trials go in their extension (section 1.4).
4. **Rerun `python3 tools/gen_editions.py`** after any generator (structures, spirit wilds, trials, advancements,
   lang, sounds, config history, textures, Blender) and after Java that registers or names something. It refuses to
   write an edition while anything kept still names something left out; CI's first step (`--check`) fails while
   `editions/` is stale.
5. **Never hand-edit generated files** (language file, `sounds.json`, sound cues, structure `.nbt` and worldgen JSON,
   advancements, textures, `editions/`, `fabric.mod.json`, the NOTES appendix, Blender outputs). Change the generator
   and rerun it (section 8).
6. **One config file.** Every tunable number goes in `src/main/resources/avatarbending_defaults.json` with a
   `_comment`, read through `BendingConfig.get()`. After changing any default, run
   `python3 tools/gen_config_history.py`.
7. **Server-authoritative.** The client only sends intent (slot, click) and draws. All checks and effects run on the
   server.
8. **Animations first.** Every ability move gets a real animation; damage, sound and particles land on the
   animation's event frame (`onEvent("release")`).
9. **`[release]` and `[shots]` in a commit message trigger CI jobs**, anywhere in the message, the body included.
   Write them only in the one commit that should make a draft release or take screenshots. Writing the word in a
   sentence about a release once made an accidental extra draft (round 29).
10. **Fake players** (`FakePlayer.get`) never tick, refuse to ride, start with stamina -1 (call `Stamina.refill`) and
    are in no player list.
11. **Bender data is changed in place**; Fabric only syncs an attachment when you `set` a new object. Call
    `Benders.syncData(p)` / `Benders.refreshPublic(p)` after a change.
12. **Block changes** go through `BlockJobs` or `TempBlocks`, never `setBlock` directly; light through `TempLights`;
    delays through `Scheduler.later`; velocity through `util/Motion`; damage through `BendingDamage`.
13. **The 26.3 API is not the one you remember.** Mojang names, `Identifier` not `ResourceLocation`, new rendering
    and GUI pipelines. Check unfamiliar API with the inspect workflow (section 3.6); section 9 lists the known traps.
14. **`Element.CLASSIC`** is the array of the four classical elements (air, water, fire, earth). It has nothing to do
    with the classic edition, which is simply the jar built without the trials (`Edition.title()` names the jar).
15. **Decide, don't ask.** Make reasonable design choices yourself and record them as `PLAN.md` decisions. Only ask
    the owner about things that are truly theirs to decide.

---

## 1. What classic lite is

### 1.1 The four editions

| Edition | Gradle flags | Jar | Name in the mod list | Achievements |
|---|---|---|---|---|
| full | (none) | `avatarbending-0.1.0.jar` | Avatar Bending | 58 |
| lite | `-Plite` | `avatarbending-lite-0.1.0.jar` | Avatar Bending Lite | 44 |
| classic | `-Pclassic` | `avatarbending-classic-0.1.0.jar` | Avatar Bending Classic | 52 |
| **classic lite** | `-Pclassic -Plite` | `avatarbending-classic-lite-0.1.0.jar` | **Avatar Bending Classic Lite** | **38** |

- **lite** (round 24, decision 132): the owner wanted the mod without the Koizilla and the spirit wilds.
- **classic** (round 29, decision 137): the owner asked for "a version that has these new things but with the old
  avatar system", where the Avatar is picked on the element selection screen beside the four elements, with no trials.
- **classic lite** is both at once: no Koizilla, no spirit wilds, no trials of the Avatar.

The Avatar card on the element selection screen (`ElementSelectScreen`, the fifth of `Element.values()`) was never
removed from any jar. The trials (round 27) were only a second way to become the Avatar, for players who already had
an element.

### 1.2 What a classic lite player gets

- **Four elements and the Avatar**:
  - 31 element abilities and four passives (Light Step, Water Bond, Ember Skin, Grounded);
  - Water Spout, which comes with water;
  - the wind staff's Staff Slash.
- **Sub-bending**: lightning (Lightning Strike, Redirect) and bloodbending (Puppet Master possession, Disarm).
- **The Avatar**: picked on the selection screen. It builds slots from all four elements. The Avatar State saves it
  from death, and ten giant Avatar State moves need the "full potential" of their element.
- **Progression**: bending exp from bending (vanilla exp helps a little), unlocks by thresholds, and a skill tree.
- **NPCs**:
  - hostile air, water, fire and earth benders, and Fire Nation soldiers;
  - Hama and Iroh, who fight as bosses;
  - peaceful Water Tribe benders, Air Nomads and Kyoshi Warriors;
  - the spirits of Avatars Roku and Kyoshi;
  - Fire Nation raids.
- **Eight overworld structures**:
  - the Fire Temple, and its Roku variant;
  - the Northern Water Tribe, with the moon-seal riddle and the spirit oasis;
  - Hama's village and Iroh's tea camp;
  - the air temple with the sanctuary of the Avatars;
  - Kyoshi Island and the Fire Nation wreck.
- **Meditation, the moon blessing and the sun scroll.** Then the **Spirit World** (`avatarbending:spirit_world`), a
  floating island where Tui and La trade an extra advantage for bloodbending and teach water's full potential.
- **Items**:
  - the waterskin;
  - the wind staff (worn as a glider);
  - three scrolls and Hama's key;
  - the Fire Nation revenge potion;
  - the benders' blessing (only by command).
- **38 achievements** in the "Bending" tab.
- **Commands**: `/element`, `/max` and `/bending` (creative switches and debug tools).

### 1.3 What classic lite leaves out (and how)

Since round 30 (decision 138) classic lite holds **nothing** of these. Their classes are not compiled, their files
are not packed, and nothing of them is registered: they are in no command (`/summon`, `/give`, `/effect`, `/place`,
`/locate`, `/bending creative koizilla`), in no creative tab and in no registry.

| Left out | The extension | What goes with it |
|---|---|---|
| **The Koizilla** (round 18 on): the giant water form, its seven moves, its camera, HUD waves and spirit bar | `koizilla` (`ability/koizilla/KoizillaExtension`, `client/koizilla/KoizillaClientExtension`, mixin configs `avatarbending.koizilla.mixins.json` and `avatarbending.koizilla.client.mixins.json`) | its entity types (`koizilla`, `koi_body`, `koi_chunk`, `koi_water`, `whirlpool`), its rig and textures, its animation, cues and sounds, its achievement, its key, its config sections `koizilla` and `abilities.koizilla`, the `koi_domain` packet |
| **The spirit wilds** (round 20 on): the dimension under the bedrock and its eleven lands, rivers, wild spirits, the Fog of Lost Souls and its insanity, Wan Shi Tong's library, Koh's lair and Koh, the fog horns, spirit ruins, the **four element entrances**, the Potions of Spirit Passage and Peaceful | `wilds` (`spirit/wilds/WildsExtension`, `client/wilds/WildsClientExtension`, `avatarbending.wilds.mixins.json`) | the dimension and all its worldgen, the structures, templates and sets, its blocks and their loot tables, its entities, effects (`peace_of_mind`, `spirit_passage`) and potions, the damage type `lost_mind`, 13 achievements, its sounds and cues, its config sections, the packets `koh_cue` and `koh_answer`; the wilds' potions are taken out of the four chest loot tables that had them |
| **The trials of the Avatar** (round 27): the Potion of Trials, the trials dimension, the hall, the orb, the air, water, earth and fire trials, the dragon egg's return | `trials` (`trials/TrialsExtension`, `client/trials/TrialsClientExtension`, `avatarbending.trials.mixins.json`) | the dimension, its type, biome and timeline tag, the room templates, `trials/layout.json`, the potion and its recipe, its blocks, entities (`trial_orb`, `trial_ring`), the attachment `trial_state`, the item component `trial_gear` and the ticket type `trial`, six achievements, its sounds, cues and config section |
| **The talk box** and **the element stones** (libraries) | `talk` (`talk/`, `client/talk/`, `client/screen/TalkScreen`) and `stones` (`stones/`) | gone only because both their users (the wilds and the trials) are: the `talk_choice` packet, the portraits, the glyph, rune, crystal, light and passage-stone blocks |

How you can see that nothing is left:

- **CI** checks the built jar with `tools/ci/check_edition.py`: every path and file name, every text file, every
  class's constant pool (class names, descriptors, strings), `fabric.mod.json`, and the list of every registry entry,
  achievement and command path the running jar wrote (`debug/EditionAudit`). Round 29's classic lite jar had 4,781
  leftovers by that check; round 30's has none (CI run #461: `EDITION CHECK PASSED: classic-lite (... nothing of
  koizilla, stones, talk, trials, wilds)`).
- **The config file**: the left-out parts' sections are not in classic lite's defaults. A file an earlier jar wrote
  loses them when classic lite loads it (`ConfigTree.dropRetired`); settings a player added stay.

What a world moved to classic lite loses (accepted, as with any removed mod):

- Minecraft drops the blocks, items, creatures and player data it does not know.
- A player saved inside the trials or the spirit wilds wakes at their respawn point with a message (`world/LostLevel`,
  only for saves written by a round 30 jar or later). Their things kept safe by the trials are lost, and a dragon egg
  spent on a Potion of Trials does not come back.
- Use one jar per world and server, the same on the server and every client: a client with another jar cannot join.

### 1.4 How the edition is built

- **The extensions** (`extension/Extension`, `extension/Extensions`; `client/extension/ClientExtension`,
  `client/extension/ClientExtensions`):
  - A jar's `fabric.mod.json` lists the extensions it holds as the custom entrypoints `avatarbending:extension` and
    `avatarbending:client_extension`. Classic lite lists none.
  - `Extensions.init` loads them after the shared registries and logs "0 extension(s) loaded" in classic lite. Every
    hook then answers the shared way: nothing refused, nothing guarded, no form, vanilla camera and fog.
- **`tools/editions_modules.py`** lists each module's Java files, resources, structures, advancements, lang patterns,
  config sections, sound patterns and traces. Traces are names that must not appear anywhere in a jar without it.
  `EDITIONS['classic-lite']` leaves out `koizilla`, `wilds` and `trials`; the libraries `talk` and `stones` follow
  (`library_of`).
- **`tools/gen_editions.py`** writes `editions/classic-lite.json` and `editions/classic-lite/resources/`:
  - the JSON holds the sources and resources classic lite is built without, its gone classes, ids and sounds, and its
    traces;
  - the resources are the 16 shared files rewritten without the left-out parts: the lang file, `sounds.json`, the
    config defaults and their history, tags, the four chest loot tables, the achievement icon item, `fabric.mod.json`
    ("Avatar Bending Classic Lite", no extension entrypoints, only the two shared mixin configs).

  Beyond the module lists it also leaves out what only left-out code registers, draws, plays or names: blockstates,
  models, textures, block loot tables, effect icons, sound cues, sound events, ogg files and lang keys. It refuses to
  write the edition while anything kept still names something left out.
- **`build.gradle`**: `-Pclassic -Plite` picks `editions/classic-lite.json`. It excludes those files from the main
  and client source sets and adds `editions/classic-lite/resources` to `processResources`, where those files win.
  The jar is named `avatarbending-classic-lite-<version>.jar`, and no sources jar is built for it.
- **`Edition.title()`** reads the jar's name from its own metadata ("Avatar Bending Classic Lite"). It appears in the
  start-up log line `"{} initialized"` and in the smoke test's first line. There is no other edition switch in code.
- **The classic lite jar's data, by kind** (1,308 resource files, against 2,351 in the full jar's sources):

  | Kind | Count | What |
  |---|---|---|
  | advancements | 38 | |
  | animation JSON files | 147 | |
  | sound cue files | 168 | |
  | sound files (ogg) | 238 | |
  | damage types | 7 | air, water, ice, fire, lightning, earth, blood |
  | dimension | 1 | `spirit_world` |
  | structure templates | 26 | the eight structures' parts and `spirit_island.nbt` |
  | worldgen structures | 8 | |
  | structure sets | 7 | |
  | biome | 1 | `spirit_meadow` |
  | recipes | 2 | waterskin, wind staff |
  | chest loot tables | 8 | (no block loot tables: every one belonged to the wilds' blocks) |

  To list it again, take `src/main/resources` and `src/client/resources` without the paths in
  `editions/classic-lite.json` and add `editions/classic-lite/resources`.

**Making something differ only in classic lite**: there is no flag, on purpose. A difference belongs to a feature
("this is part of the wilds", "this is part of the trials"): put it in that extension, and every jar is right at once.

### 1.5 Code that is not in classic lite

These are not compiled into classic lite (the module lists in `tools/editions_modules.py` are the exact list). Never
call into them from shared code.

- **Koizilla**: `ability/koizilla/*` (with `KoizillaExtension`, `KoizillaEntities`, `KoizillaCommands`,
  `KoizillaMoves`, `KoizillaTest`), `entity/KoizillaEntity`, `KoiBody`, `KoiChunk`, `KoiWaterEntity`, `WhirlpoolEntity`,
  `mixin/koizilla/*`; client `client/koizilla/*`, `client/render/Koizilla*`, `KoiChunkRenderer`, `KoiWaterRenderer`,
  `WhirlpoolRenderer`, `client/water/WhirlpoolHoles`, `client/fx/KoizillaClientFx`, `client/render/model/RigAsset`,
  `client/mixin/koizilla/*`.
- **Spirit wilds**: `spirit/wilds/*` (with `WildsExtension`, `WildsBlocks`, `WildsEntities`, `WildsEffects`,
  `WildsPotions`, `WildsWorldgen`, `WildsAchievements`, `WildsTest`), `spirit/library/*`, `spirit/koh/*`,
  `spirit/SpiritWilds`, `SpiritSpawner`, `Insanity`, `LostSoulSpawner`, `PeacefulLoot`, `npc/Spirit`, `npc/LostSoul`,
  `effect/PeaceOfMindEffect`, `effect/SpiritPassageEffect`, `world/entrance/*`, `world/feature/*`, the wilds' blocks,
  `mixin/wilds/*`; client `client/wilds/*`, `client/fog/*`, `client/koh/*`, their `*ClientFx` and renderers.
- **Trials**: `trials/*` (with `TrialsExtension`, `TrialsRegistry`, `TrialBlocks`, `TrialsTest`), `entity/TrialOrb`,
  `TrialRing`, `block/Trial*Block`, `item/PotionOfTrialsItem`, `mixin/trials/*`; client `client/trials/*`,
  `TrialOrbRenderer`, `TrialRingRenderer`, `TrialsClientFx`.
- **Libraries**: `talk/*`, `client/talk/*`, `client/screen/TalkScreen` and `stones/*`.

Shared pieces that classic lite **does** use, though they were built for a left-out feature:

- `client/render/SoftGlow` and `Vfx`;
- `client/render/organic/*` (water shapes, used by bloodbending's and the Avatar State's water);
- `PartPiece.fillWins` (structure blending);
- `world/Soil`;
- `debug/StructurePlacer`;
- the `Payloads.PlayerSetting` packet;
- `npc/Boss` (a creature fought as a boss without being a bender), `entity/OwnedPart`.

---

## 2. The project, the owner and the rules

### 2.1 The project and the owner

- A Minecraft **26.3** Fabric mod based on *Avatar: The Last Airbender*, made for the owner (GitHub user
  `rhijnvanderweel-art`, repository `rhijnvanderweel-art/Avatar-bending-mod`; it was called `avatar-mod-pictures`
  until round 10).
- Mod id `avatarbending`, package `com.avatarbending`, version 0.1.0.
- The owner writes informally, sometimes in Dutch-influenced English. They play the mod and send lists of requests
  ("rounds"). When a round is done they usually want a **download link** to the jar (section 3.4).
- **The owner has played some of it** (round 7 was their first in-game report). Anything they have not reported on
  is unseen and unheard. Write "implemented, not visually verified" for animations and visuals and "implemented, not
  heard" for sounds until they confirm. All art and sounds are generated placeholders.
- When the owner says a change "did nothing", first check whether it was a config default. Before round 17 an
  existing config file kept old values; since decision 125 configs follow changed defaults.

### 2.2 Branches and git

- **Where the work is**: rounds 17 to 29 live on **`claude/upbeat-bohr-qtwwwm`** (`b1cffc0` and later).
  `claude/avatar-bending-mod` stopped at round 16 (`ead7082`) and is an ancestor of it, 140 commits behind. `main`
  only holds the owner's pictures. `ci-inspect` is the API inspection branch; never merge it.
- A session is told in its system prompt which branch to develop on. Follow that. `CLAUDE.md` still names
  `claude/avatar-bending-mod`. Don't build on that older branch without asking the owner; fast-forward it only if they
  say so.
- **No pull request unless the owner asks.** The owner opened PR #1 themselves; leave it alone.
- Push with `git push -u origin <branch>`; on network errors retry up to 4 times (2, 4, 8, 16 s).
- End every commit message with the attribution lines the session's system prompt gives. Never put model names or
  identifiers in commits, code or docs.
- A Stop hook refuses to end a turn with uncommitted or unpushed changes: commit and push before finishing.

### 2.3 The owner's rules (keep following them)

- **Every round** (a request list from the owner) ends with:
  - a passing CI build;
  - `PROGRESS.md`: a new section with **Done**, **Animations**, **Sounds**, **Not done / known issues** and
    **Deviations**;
  - `TESTING.md`: a new section whose checks include **"2 players"** and **"Animation review"** subsections;
  - `README.md` updated when players would notice;
  - a numbered decision in `PLAN.md` §18 (**next number: 138**);
  - `NOTES.md` (a §4.x section, the history row, known issues) and `CLAUDE.md` (the state paragraph) updated;
  - commit, push, wait for green CI, then the download link.

  Pure documentation work (like this file) needs no PLAN decision.
- **Decide, don't ask.** Record choices as PLAN decisions.
- **No silent stubs.** Anything not done, or done differently, goes under *Not done* or *Deviations* in PROGRESS.md.
- **One config file**: see section 0, point 6.
- **Art**, verbatim from the owner: *"Images are visual reference only. Do not copy artwork from the show or
  textures and UI assets from other mods."* The official element symbols in `reference/symbols/` are the one allowed
  exception. The owner's **own designs** in `reference/design/` (round 31: the element selection screen and the sheet of
  ability symbols) are used as they are, because the owner asked for it. All other art is original, made by scripts in
  `tools/`. The owner cares a lot about good character skins
  (Hama, Iroh); ordinary benders can be low detail.
- **Animations are top priority**: every ability move gets a real animation, and damage, sound and particles land on
  the animation's event frame.
- **Sounds for everything**, and **effects visible to every player** (multiplayer).
- **Server-authoritative**.
- **Never disable or skip a test.** Fix failures at their root cause.

### 2.4 Conventions in the code

- Tabs; one class per concept; a javadoc on **every class** explaining in plain words what it is for, with decision
  numbers where they apply (`tools/gen_notes_index.py` reads the first sentences). Comments say *why*, not *what*.
- Common code in `src/main/java`, client-only code in `src/client/java` (split source sets: common code must never
  reference a client class; `entity/ClientBridge` hands visuals over).
- Abilities extend `ActiveAbility` (or `ChargedAbility`), read numbers through `cfg()`, act in `onEvent("release")`,
  call `fired(hit)` once they really did something (exp), respect `harmless()` (animtest must change nothing), and
  clean up everything in `onEnd`.
- Visuals:
  - the looks of the basic moves live in `client/look/` (round 31, section 5.8): plain Java that knows nothing of
    Minecraft, so the offline preview can draw them; `client/look/game/` hangs them on the game;
  - persistent looks come from `setVisual(n)`, through `PublicBenderState`, to a look (`Looks.worn`), a client layer or
    a renderer;
  - one-shot bursts go through `Fx.send(...)` to `FxPlayer`;
  - moving things are `BendingEffectEntity` subclasses.
- NPC AI only presses keys the way a player would. A toggle that fires on a **right** press does nothing for NPCs:
  they strike with left clicks.

---

## 3. Toolchain, building and CI

### 3.1 Versions

- Minecraft **26.3**: unobfuscated, **Mojang names**, no mappings line.
- Fabric Loader 0.19.5, Loom `1.18-SNAPSHOT`, Fabric API `0.164.0+26.3`, Java 25, Gradle 9.7.1 wrapper.
- No third-party libraries: no GeckoLib and no animation library. The pose layer, the meshes and the cutscenes are
  the mod's own.
- Python 3 tools need Pillow, numpy and scipy (`pip install -r tools/requirements.txt`); sounds also need ffmpeg.
- Blender scripts run with `bpy` 5.2.3 from PyPI (Python 3.13, ~400 MB):
  1. make a venv in the scratchpad;
  2. `pip install -r tools/requirements-blender.txt`;
  3. run `python tools/blender/build_all.py`.

  blender.org is blocked; PyPI works (resume a stalled wheel with `curl -C -`). Only Cycles renders headless.

### 3.2 How CI builds and tests classic lite

`.github/workflows/build.yml` runs on every push except to `ci-inspect`. Its build job runs these steps in order:

1. **"editions up to date"**: `python3 tools/gen_editions.py --check` (fails while `editions/` is stale).
2. `./gradlew build` (the full jar) and its server smoke test (`AVATARBENDING_SMOKE_TEST=1 ./gradlew runServer`), then
   `check_edition.py full`.
3. **"lite and classic editions (build, server smoke test, edition check)"**: a loop over `lite`, `classic` and
   **`classic-lite`** (`-Pclassic -Plite`). Each pass:
   - deletes `build/classes` and `build/resources` and builds;
   - smoke-tests the jar on a fresh `run/world` with `AVATARBENDING_AUDIT_FILE` set (one `run/config` for all, so each
     pass also takes the settings it does not have out of the config file);
   - runs `tools/ci/check_edition.py <edition> <jar> <audit> build/libs --also run/config/avatarbending.json
     run/config/avatarbending.defaults.json`.
4. With `[release]` in the commit message: a **draft release** "Avatar Bending test build `<short sha>`" with all four
   jars, attached by their exact names (`V=$(sed -n 's/^version=//p' gradle.properties)`).

Each smoke test passes when the server log contains `SMOKE TEST PASSED` and no `ERROR` line from avatarbending. If
compilation fails, an extra `errors` job prints only the compiler errors.

**A classic lite pass is good when** the job log, after the line `== classic-lite (-Pclassic -Plite)`, shows:

- `Config: N settings this version does not have were taken out of avatarbending.json.` (after the classic pass);
- `0 extension(s) loaded`;
- `Smoke test enabled (Avatar Bending Classic Lite): the server stops once it has started and been checked`;
- `Edition audit: N lines written to .../audit-classic-lite.txt` (3,069 in run #461);
- `SMOKE TEST PASSED`;
- `EDITION CHECK PASSED: classic-lite (avatarbending-classic-lite-0.1.0.jar: nothing of koizilla, stones, talk,
  trials, wilds)`.

### 3.3 Waiting for CI and reading logs

1. Wait for a run: start `tools/ci/waitci.sh <sha>` with the Bash tool's `run_in_background`. It prints
   `completed success <run id> #<n>`. Never use a foreground `sleep`.
2. Find the job ids: `gh api repos/rhijnvanderweel-art/Avatar-bending-mod/actions/runs/<id>/jobs --jq '.jobs[] | [.id, .name, .conclusion] | @tsv'`.
3. Save a job's log: `gh api repos/rhijnvanderweel-art/Avatar-bending-mod/actions/jobs/<job id>/logs > log.txt`.
4. Unfold it with `python3 tools/ci/unfold_log.py log.txt out.txt`, then grep it.

Limits and traps:

- Plain `curl` of the log URL is blocked by the proxy.
- GitHub GraphQL is refused, so `gh pr`, `gh release list` and `gh search` fail. Use `gh api` REST only (for example
  `gh api repos/rhijnvanderweel-art/Avatar-bending-mod/releases`). If the session has the GitHub MCP tools
  (`actions_list`, `get_job_logs`) instead, `CLAUDE.md` explains them.
- The CI log only keeps lines matching ERROR, WARN or Exception from the game, so a crash's stack frames are not in
  it. Put what a failure needs into the problem text of the test.
- Each smoke step echoes only the server log lines its `grep -E` matches. The editions loop's pattern is
  `SMOKE TEST|Smoke test|Edition audit|Config:|extension|ERROR|WARN|Exception|Caused by`, with "Gameplay test" lines
  dropped. The world test's "World test:" lines are never shown, so a failure has to say everything in its problem
  text. `check_edition.py` prints each problem as `EDITION CHECK PROBLEM: ...`.
- A `NullPointerException` without a message is an `Objects.requireNonNull` or a switch on null inside Minecraft.

### 3.4 The download link

The account's artifact storage is full: the `avatarbending-jar` artifact upload no longer fails the build, but may
not exist. Put **`[release]` in the round's last commit message, and nowhere else**. The build job then makes a draft
release (visible to the owner only) at `https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases`. Find its
page with `gh api repos/rhijnvanderweel-art/Avatar-bending-mod/releases --jq '.[0] | [.name, .html_url] | @tsv'`
(the release step also prints it in the build job's log, after `DRAFT RELEASES:`) and give the owner that link. They
download `avatarbending-classic-lite-0.1.0.jar` from it.

Don't delete releases.

### 3.5 In-game screenshots (`[shots]`)

- **How it runs**: a commit whose message contains `[shots]` also runs the `shots` job. A real client runs
  `src/gametest` under Xvfb with Mesa's software rendering, compiled only with `-PclientShots`. Since round 30 it runs
  twice: the **full** edition with every test, then **classic lite** with the shared tests only (the tests of the
  left-out parts are not compiled and their entrypoints are taken out of the test mod's `fabric.mod.json`). After
  each client, its pictures are moved to `kept-screenshots/` and named `full-*` and `classic-lite-*`: Loom clears the
  game's run folder (`deleteGameTestRunDir`) when the next client starts.
- **Getting the pictures**: they are printed into the job's log as base64. Run `tools/ci/unfold_log.py`, then
  `python3 tools/ci/extract_shots.py <unfolded log> <dir>`, and look at them with Read.
- **Only some of it** (round 31): `[shots:LookShots]` runs just that test class (several with commas between them) and
  the short `BlueFireChecks`, in the full jar only; `[shots:LookShots:fire|gust]` only the takes of `LookShots` whose
  name matches the pattern (no `]` in it). Plain `[shots]` still runs everything in both jars.
- **Which tests run for classic lite**: `LookShots` (every basic move as a strip of pictures, from outside and through
  the bender's own eyes, by day, at noon and under the full moon), `ScreenShots` (the element selection, the skill tree
  and the HUD), `AbilityShots` (the Avatar's and other moves) and `BlueFireChecks`. `KoizillaShots`, `SpiritWildsShots`,
  `EntranceShots` and `TrialsShots` show left-out features (full edition only).
- **Known limits**:
  - 26.3 opens its window with SDL3; under Xvfb only EGL works (`SDL_VIDEO_FORCE_EGL=1`).
  - A shot taken 20 ticks after raising the view distance shows only fog; wait about 100 ticks.
  - A client game test's screenshot always shows the HUD.
  - The test world is superflat with seed 1, no structures, time or weather; set `WorldPresets.NORMAL` in
    `adjustSettings` for real terrain.

### 3.6 Checking the real 26.3 API (the inspect workflow)

1. Make a worktree on the inspect branch so the main checkout stays clean:
   `git fetch origin ci-inspect && git worktree add --detach <scratchpad>/inspect-wt origin/ci-inspect`.
2. Write questions into `tools/ci/inspect.txt`, one per line. The commands are listed in the header of
   `tools/ci/inspect.sh`:
   - `javap <class>`, `javapg <class> <regex>`, `src <class>` (decompiled source), `srcpkg`, `ls <pkg/path>`,
     `grep <regex>`;
   - `fjavap` and `fgrep` for Fabric API classes;
   - `res`, `lsres` and `assets <regex>` for resources and vanilla asset names.
3. Commit, then `git push origin HEAD:ci-inspect` (a plain fast-forward push).
4. Wait with `tools/ci/waitci.sh <sha> inspect`, then read the log as in 3.3. Its output is folded 30 lines per log
   line with separator U+2424; `unfold_log.py` splits them again.

One validated push beats three speculative ones: before a code push, reread your diff against section 9.

---

## 4. The game as a classic lite player sees it

### 4.1 First steps and controls

1. On joining, a chat line says to press **G**.
2. `ElementSelectScreen` shows the owner's own design (round 31): a painted landscape with the lettering "Avatar
   Spiritbound" and five cards, Air, Water, Fire, Earth and the Avatar. The card under the mouse grows a bit, below it
   stands what that element is good at, a click picks it and "Become …" is permanent (`ElementService.chooseFromScreen`
   refuses a second pick; only `/element` changes it). The mod itself is still called "Avatar Bending".
3. The player picks a hotbar scheme:
   - **keys**: number keys 1–7 cast;
   - **scroll**: keys and wheel select a slot, right click casts.

   It can be changed later in the skill tree's Settings tab (`PlayerSettings`, packet `PlayerSetting("hotbar_scheme", ...)`).
4. **R** toggles **fighting mode**:
   - the vanilla hotbar is replaced by the 7-slot bending bar, the stamina bar (in the XP bar's place) and the element
     medallion;
   - the vanilla hotbar moves to the side, vertically;
   - Alt + wheel still changes the held item.
5. **K** opens the skill tree (`SkillTreeScreen`), with four tabs: Tree, Hotbar, Keys and Settings.

| Key (default) | What |
|---|---|
| `R` | Fighting mode on/off |
| `K` | Skill tree, hotbar layout, keys, settings |
| `G` | Element selection (only while the player has none) |
| `1`–`7`, wheel | Fighting slots (keys scheme: cast; scroll scheme: select) |
| `8`, `9` | Sub-bending slots 1 and 2 |
| `↑` / `↓` | Switch to the 2-slot sub bar (lightning or blood) and back |
| `←` / `→` | Pick sub-slot 1 or 2 |
| crouch + `↑` | Earth: the seismic sense menu |
| right click | Bend with the selected slot (tap, hold, charge or toggle) |
| left click | A toggle's own action (Stone Fists and Fire Daggers strike, Boulder Throw throws, Stone Wall pushes) |
| Space (in a beam clash) | Push the clash |

**About the keys:**

- There is **no `B` key in classic lite**: `Keys.KOIZILLA` is never registered there.
- Every key is a vanilla `KeyMapping` in the "Avatar Bending" category (`client/input/Keys`, binding ids in
  `bender/KeyBindings`: `slot1..slot7`, `sub1`, `sub2`, `sub_up`, `sub_down`, `sub_left`, `sub_right`).
- In the keys scheme the vanilla hotbar presses are drained while fighting (`MinecraftMixin`), so the held item does
  not change.
- With food, a bow, a shield or another usable item in hand, right click uses the item as usual.

### 4.2 Stamina, cooldowns, burn-out and exp

- **Stamina** (`stamina.*`): max 100, regenerating 9 a second after 30 ticks without spending; the Avatar State
  regenerates it twice as fast. Every ability costs stamina; holds and toggles drain it each tick.
- **Burn-out**: running completely empty causes it (`BurnOutEffect`; default 900 ticks, some abilities set their
  own). Game rule `avatarbending:do_burn_out` switches it off.
- **Cooldowns**: every ability has its own, shown on its slot. They are absolute server game times in `RuntimeState`,
  sent by `Payloads.Cooldowns`.
- **Bending exp** is a running total that is never spent (`bender/Progression`). An ability that fired gives
  `max(exp.minExpPerUse 0.5, staminaCost × exp.expPerStamina 0.25)`, then:
  - ×`hitBonus` 1.5 if it hit something;
  - ×`spamFactor` 0.7 for every use of the same ability within the last 200 ticks (at least ×0.1).
- **Vanilla exp helps a little** (rounds 27 and 28): every point of vanilla experience picked up gives
  `exp.vanillaExpFactor` 0.2 bending exp. That is at most `exp.vanillaExpCap` 50 per `vanillaExpCapTicks` 24000 of
  game time (one Minecraft day), counted in the stats `vanilla_exp_window` and `vanilla_exp_given`. It comes through
  `ServerPlayerMixin` on `giveExperiencePoints`, positive amounts only.
- **Unlocks** (`exp.thresholds`): ability number *n* of an element unlocks at the *n*-th threshold. **Ability 1 is
  always free** (decision 135), and **Water Spout** comes with water (no number, `AbilityDef.isFree`). Unlocked
  abilities are placed in slots 2–7 automatically if there is room; the Hotbar tab rearranges them.

| Number | Air | Water | Fire | Earth |
|---|---|---|---|---|
| 1 | Gust (0, slot 1 tap) | Water Whip (0, slot 1 tap) | Fireball (0, slot 1 tap) | Stone Wall (0, slot 1 hold) |
| 2 | Vortex Beam (40, slot 1 hold) | Tide Shield (40) | Flame Stream (40, slot 1 hold) | Boulder Throw (40, slot 1 tap) |
| 3 | Air Scooter (120) | Deep Freeze (300) | Fire Jet (130) | Rising Pillar (130) |
| 4 | Gale Slash (250) | Crashing Wave (550) | Flame Guard (280) | Stone Armor (280) |
| 5 | Stomp Burst (420) | Icefall (900) | Fire Bow (480) | Stone Fists (480) |
| 6 | Twister (650) | Frost Barrage (1350) | Fire Slam (750) | Dust Veil (750) |
| 7 | Wind Sphere (950) | Water Cannon (1850) | Fire Daggers (1100) | Earth Lift (1100) |
| 8 | Sky Tempest (1300) | (none) | Inferno Blast (1550) | Earth Wave (1550) |

Notes on the table:

- Air's thresholds list has a ninth value (1750) left over from the removed Tailwind; it is unused.
- **Slot 1** is the base slot. A tap and a hold of right click there are two different abilities, decided on the
  server by press timing (`input.tapMaxTicks` 5).
- Water has only a tap there: Water Whip, a toggle. Tide Shield is water's ability 2 and goes in slot 2.
- **"Master"** (`Progression.isMaster`) means every ability of the element is unlocked; for the Avatar, all seven
  slots are chosen. The scrolls need it.

### 4.3 The abilities

Every ability below has:

- a definition in `ability/Abilities.java`;
- a class in `ability/<element>/` (registered in `<Element>Abilities.register()`);
- a config section `abilities.<element>.<name>` with `cooldown`, `staminaCost` and the rest;
- animations in `data/avatarbending/bending_animation/<element>/`;
- sound cues in `sound_cue/<element>/`;
- a name and description in `tools/lang_base.py`.

Activation types:

- **tap**: fires once;
- **hold**: lasts while held;
- **charge**: hold, then let go;
- **toggle**: on and off; left click is its action;
- **trigger**: started by its own input, not by a slot.

**How they look** (round 31, decision 139): every ability of the four elements was drawn new from scratch, with a new
body motion, in the style of the owner's ability symbols: bold shapes in a few flat tones, crescents, curled ends and
golden glints, in pixels of the game's kind. Fire is living ink, water runs in ribbons (violet with golden stars under
the full moon) and freezes into cut crystal, air is strokes of a brush, earth is the real blocks of its ground. What
they do, their numbers and their moments did not change. Sub-bending and the Avatar State's moves kept their looks.
Section 5.8 says where the drawing lives.

**Air** (`ability/air/`; passive **Light Step**: 3/10 fall damage):

- **Gust** (tap): a fast wave of wind that knocks back the same distance, armour or not.
- **Vortex Beam** (hold, empty hand): a horizontal vortex that drags what it catches to you and holds it where you
  look. The wheel pushes it away or pulls it closer (`InputAction.SCROLL_UP/SCROLL_DOWN`).
- **Air Scooter** (toggle): ride a spinning air ball. It gathers speed (sprint boosts), carves turns, rides up walls
  and skims water. No fall damage while riding; sneak + jump ends it. `client/air/ScooterRide` lifts the model onto
  the ball.
- **Gale Slash** (charge): a horizontal blade of air that grows with the charge.
- **Stomp Burst** (charge): the ground cracks step by step (`GroundCracks`). Half a second later thick white dust
  jets out for about 3.5 s (`DustCloud` stomp mode), hiding, stunning and hurting everyone in it.
- **Twister** (tap): a tornado that drags enemies in. Walk into your own to be launched and land safely.
- **Wind Sphere** (toggle): a bubble that stops projectiles, attacks and walkers, and lets you breathe underwater.
  Earth hits it twice as hard. Sneak while looking at someone within 7 blocks to give them a sphere.
- **Sky Tempest** (tap): launch high, hang there (`combat/Hover`) and fire air blades where you look.
- **Staff Slash** (item ability): wind staff in hand, fighting mode, on the ground, slot 1. A long air blade instead
  of Gust.

**Water** (`ability/water/`; passive **Water Bond**; `water/WaterSources`):

- **Water sources**:
  - Waterbenders pull water out of the air almost anywhere.
  - Only in dry places do they need a source: the Nether and desert biomes (`c:is_desert`). There a still water
    block within `water.sourceRange` 24 counts (walls do not matter), and so do rain, a cold biome (Water Bond) or a
    full waterskin (worn or held, never runs dry).
- **Water Spout** (trigger, free): double jump in a big body of water. A column rises out of it and carries you.
- **Water Whip** (toggle, slot 1 tap): a whip round the arm; left click lashes after a short wind-up. Hits soak the
  target (**Wet**). While the whip is out no other ability starts. Under the full moon (with the moon advantage) it
  becomes two tentacles with a four-hit combo; in first person the lash comes from the own tentacle.
- **Tide Shield** (hold): a wall of water that stops bending, projectiles and people. Fire wears it down faster.
- **Deep Freeze** (tap): freezes a Wet target solid (clear ice with crystals closes round them; `Freezes`), or a patch
  of water into ice. Firebenders thaw sooner.
- **Crashing Wave** (charge): a breaking wave that sweeps enemies along. Jump just before release to ride it; walls
  stop it.
- **Icefall** (tap): water lifts, freezes into spikes and smashes down (about 1.5 s).
- **Frost Barrage** (toggle): ice spikes float round you; **right click** fires them one by one. NPCs can't use it
  (decision: removed from Hama).
- **Water Cannon** (charge): a ball pressed between the hands bursts into a jet that follows the aim and soaks for
  15 s. It can start a beam clash.

**Fire** (`ability/fire/`; passive **Ember Skin**: immune to fire and lava, `mixin/EntityMixin`; bending fire is its
own damage type):

- **Fireball** (tap): sets targets alight.
- **Flame Stream** (hold): a stream of fire, up to 5 s.
- **Fire Jet** (hold): fly on jets of fire from the feet, faster the longer you fly.
  - The flyer's own client moves them (`client/fire/FireJetClient`), lying along the look like a flying hero
    (`client/fire/FireJetPose`, round 26).
  - The server finds crashes from position changes. A crash at speed makes a crater and a blast of fire.
  - Flights never cause fall damage.
- **Flame Guard** (tap, timed): blocks any attack in its window (not lightning) and turns the damage back on the
  attacker.
- **Fire Bow** (toggle): a bow of living fire, phases in its visual flag.
  - Hold right click to draw, let go to loose a thin beam that pierces every creature and stops at blocks.
  - A new arrow forms in about 4 s. Sneak + right click puts it away.
  - Two blades of light wrapped in flame, held in both hands in first person (`look/fire/Bow`, `OwnBow`, `OwnArms`).
- **Fire Slam** (tap): a fireball slammed down. It explodes where it hits, breaking and burning blocks.
- **Fire Daggers** (toggle): a long thin blade of fire from each fist (`look/fire/Daggers`, placed by `DaggerVisuals`
  with the animation's blade tracks). Left
  click runs a four-hit combo: stab, lunge, overhand plunge, then both blades driven in and torn apart (`rip`). No
  fire particles (round 22).
- **Inferno Blast** (hold): a planted double-fisted blast that sets blocks alight; you cannot move meanwhile.
  - **Noon variant**, with the sun advantage at noon: it starts small, spreads huge, lasts its full 10 s, drains all
    stamina and carves terrain.
  - It can start a beam clash.
- **Blue fire**: one in ten firebenders is born with it (`fire.blueFireChance` 0.1). A notice tells them; they can
  refuse it for good in Settings (achievement "Ungrateful with a Blessing"). Particles are white sprites tinted in
  code.

**Earth** (`ability/earth/`):

- **Passives**:
  - **Grounded**: no suffocation damage.
  - **Seismic sense** (`SeismicSense`; also for the Avatar): tap sneak, then hold it. A green ring sweeps out and
    every creature on the ground within 32 blocks (`passives.seismicSense`) is outlined for you alone. The client
    (`client/earth/SeismicClient`) turns it on and off with `PlayerSetting("seismic", "on"/"off")`. Crouch + `↑` opens
    `client/earth/SeismicScreen` to choose whom it shows (each online player and each kind of creature); every choice
    travels as `PlayerSetting("seismic_off", "<key>|1")` (or `|0`) and is saved on the server with the player.
- **Stone Wall** (hold, slot 1): raise a wall (temporary blocks). It blocks every ability except lightning. Left click
  while it stands pushes it 8 blocks forward into anyone in its way.
- **Boulder Throw** (tap, slot 1): stamp up a floating boulder, left click to hurl it. One at a time; it sinks back if
  left alone.
- **Rising Pillar** (hold): look down for a pillar under you (formed at once in mid-air); look ahead for a flat stone
  bridge from the aimed point back to you.
- **Stone Armor** (toggle): a suit of hewn stones that flies up onto the body. 65% less damage, four times slower; too much damage
  breaks it.
- **Stone Fists** (toggle): stone gauntlets. Left click runs a punch combo, hold left click to block.
- **Dust Veil** (toggle): a huge dust cloud.
  - Inside it nobody sees past 2 blocks, players and creatures alike (fog in `FogRendererMixin`, hidden name tags in
    `EntityRendererMixin`).
  - The owner sees everyone in it outlined (`client/fx/DustClouds`).
- **Earth Lift** (hold; `EarthLift`, entity `LiftedEarth`):
  - Look at earth (`world/Soil`, sand, stone, terracotta) and hold: a circle grows to radius 5. Let go and that piece
    of ground tears out and hangs in front of you.
  - Look at a tree instead and the whole tree comes.
  - A right click drops it on whoever is below. Its blocks land in the world on the block grid.
  - Holding it costs stamina.
- **Earth Wave** (toggle): ride a rolling wave of earth (`EarthWaveMount`). It rolls up and down single steps, throws
  anyone in its way, and does not work on water.
- **Looks**: everything earth raises wears the real pictures of the blocks of its ground (`look/game/Soils`,
  `EarthMaterial`), cut into worked stones (`look/earth/Hewn`); dust is flat-toned puffs. Earth Lift carries real blocks.
  The Titan Wall of the Avatar State kept round 20's look.

**Sub-bending** (`ability/lightning/`, `ability/blood/`; a 2-slot sub bar):

- **Lightning Strike** (charge): lightning from the fingertips that nothing blocks.
- **Redirect** (tap): catch a bolt aimed at you and send it away. No cooldown, but a miss stuns you.
- **Puppet Master** (tap, full moon only):
  - A player's Puppet Master **possesses** the target for 30 s (`ability/blood/Possession`, section 5.11).
  - Hama's NPC version is the old hold that drags the victim to her.
- **Disarm** (tap, full moon only): the target drops what it holds; a short burn-out.
- **How they are learned**:
  - **Lightning**: a fire **master** reads the lightning scroll, from Iroh. An Avatar learns it from Iroh in person
    after bending at least two fire abilities (a fire base slot counts as two) and defeating 10 Fire Nation
    soldiers (`npc.characters.iroh.avatarLightning*`).
  - **Bloodbending**: a water **master** reads the bloodbending scroll, from Hama's chest. An Avatar gets it by
    trading their extra advantage to Tui and La.

**Advantages** (`bender/Advantage`: `MOON`, `SUN`; `world/TimeConditions`):

- **Moon**: water abilities get their **full-moon** variants under the full moon (config `fullMoon` overlays). Water
  benders own it.
- **Sun**: Inferno Blast gets its **noon** variant. Fire benders own it.
- **The Avatar** owns its main element's advantage and can learn **one extra**:
  - the **moon blessing**: look at the spirit oasis for 30 s without moving;
  - or the **sun**: the firebending scroll, from meditating 20 s on the Fire Temple's mat at noon, having chosen Fire
    8 (Inferno Blast) for avatar slot 7.

### 4.4 The Avatar (classic: picked on the selection screen)

- **Slot 1** chooses the **main element** (`Progression.chooseAvatarSlot(p, 1, element)`):
  - its base abilities and free abilities (Water Spout) come with it;
  - only its passive applies;
  - its bending deals ×`avatar.mainElementDamageBonus` 1.2.
- **Slots 2–7** are permanent picks, one per slot, each from the slot abilities of the four elements:

  | Slot | Air | Water | Fire | Earth |
  |---|---|---|---|---|
  | 2 | Air Scooter | Tide Shield | Fire Jet | Rising Pillar |
  | 3 | Gale Slash | Deep Freeze | Flame Guard | Stone Armor |
  | 4 | Stomp Burst | Crashing Wave | Fire Bow | Stone Fists |
  | 5 | Twister | Icefall | Fire Slam | Dust Veil |
  | 6 | Wind Sphere | Frost Barrage | Fire Daggers | Earth Lift |
  | 7 | Sky Tempest | Water Cannon | Inferno Blast | Earth Wave |

  (`Abilities.avatarOptions(slot)`.) Slot *k* opens at `exp.avatarSlotThresholds` [0, 150, 400, 750, 1150, 1650,
  2250]. `/bending debug respec` resets the choices.
- **Avatar State** (`ability/avatar/AvatarState`; through Fabric `ALLOW_DEATH`, before the totem):
  - **When**: an Avatar in fighting mode who would die, with the state ready.
  - **The opening**: a cutscene (the player cannot be hurt). Eyes ignite, the ground shakes, then a shockwave, a
    column of light and impact frames.
  - **Effects**:
    - full heal, harmful effects removed, a freeze shattered;
    - for 3 minutes (`stateDurationTicks` 3600): ×1.5 damage, stamina twice as fast, immune to bloodbending;
    - neon eyes (`AvatarEyesLayer`) and a faint aura in the main element's colour;
    - for the first 20 s, the elemental opening round the Avatar (`AvatarVisuals.intro`).
  - **Ready again** after 5 Minecraft days (`stateCooldownTicks` 120000).
- **Avatar State moves** (`AvatarMoves.replacement`, decisions 109–110): while the state lasts, every slot becomes a
  giant move, chosen by its ability's element and number:

  | Slot's ability | Becomes |
  |---|---|
  | Air 1–6 / 7–8 | **Sky Maelstrom** (100-block tornado, cutscene) / **Gale Cannon** (100-block beam, cutscene) |
  | Water (any) | **Ocean's Wrath** (the tsunami, `TsunamiEntity`, 2400 wide by default) |
  | Fire 1–4 / 5–8 | **Phoenix Dive** (fly a Blender phoenix; crater and blast wave) / **Comet Fall** (a meteor, cutscene; noon for firebenders for 5 minutes) |
  | Earth 1–3 / 4–8 | **Titan Wall** (a toppling wall, cutscene) / **Earthen Moon** (a ball of the torn ground, hurled) |
  | Blood sub 1 / 2 | **Blood Frenzy** (creatures turn on the target) / **Moon Call** (a summoned full moon, night) |
  | Lightning sub | **Sky Splitter** (a colossal bolt and crater) |

  The splits come from `avatar.stateMoves` (`airMaelstromUpTo` 6, `firePhoenixUpTo` 4, `earthWallUpTo` 3).

  **Power**:
  - each state has `statePowerBudget` 3 pips;
  - once they are spent comes a burn-out of `statePowerBurnOutTicks` 800 (leaving the state ends it);
  - the sub-bending moves cost no power but have long cooldowns.

  **Full potential**: a giant move needs its element's full potential (`BenderData.hasFullPotential`; sub moves follow
  their parent element). Each element's is learned once:
  - **air**: in the air temple's sanctuary, by reading the plaque of every air Avatar's statue (`Sanctuary`);
  - **fire**: from Avatar Roku's spirit in a Roku Fire Temple at sunset (`AvatarSpirits`);
  - **earth**: from Avatar Kyoshi's spirit by her statue on Kyoshi Island at midnight;
  - **water**: from Tui and La in the Spirit World (`SpiritTrade`, dialogue prefix `potential_`).

  Only avatars see the spirits.

  **Cutscenes** (`Cinematics` on the server, `client/fx/Cinema` on the client; Blender camera tracks
  `cutscene/<id>.json`) protect their viewer (`combat/CutsceneGuard`): no damage, knockback or targeting.
- **Testing**:
  - `/bending creative avatarstate true` gives an endless state with no limits;
  - `/bending debug avatarstate start|stop|ready`;
  - `/bending creative fullpotential <element|all> true`.

### 4.5 Items (`registry/ModItems`, `item/`)

| Item | How to get it | What it does |
|---|---|---|
| Waterskin (`WaterskinItem`) | Recipe: bundle, lead, string | Worn on the chest or held; filled at any water; in dry places it supplies every water ability without running dry. Fill state is the component `avatarbending:water` |
| Wind staff (`WindStaffItem`) | Recipe: sticks, orange wool, a feather | Right click wears it in the chest slot. Jump, then jump again in the air: a glider (vanilla glider component; `WindStaffGlideMixin` limits it to air benders and avatars). Quick right click boosts (every 2 s), hold and release for a charged boost (every 7 s); `Payloads.GlideBoost`. Gliding switches to vanilla third person (`client.gliderThirdPerson`). In hand: Staff Slash. Worn or held: air damage ×1.25, range ×1.4 |
| Bloodbending scroll | Hama's locked chest | A water master learns bloodbending |
| Lightning scroll | Iroh (one per Iroh, for anyone; dropped if he is defeated by bending while he still has it) | A fire master learns lightning |
| Firebending scroll | Meditating on the Fire Temple mat at noon (an Avatar who chose Fire 8) | The sun advantage |
| Hama's key | Hama, defeated by bending | Opens `hamas_chest` (it becomes a vanilla chest with `chests/hama_house` loot); the key is used up |
| Fire Nation revenge potion (`RevengePotionItem`) | 5% drop from soldiers defeated by bending | Drunk among Air Nomads or Kyoshi Warriors: a raid (`world/raid/FireNationRaid`, see 4.7); elsewhere nothing happens and it is kept |
| Benders' blessing | Command only (`/give`) | Turns aside 80% of other players' non-bending damage while carried |
| Achievement icon | Hidden | Icon item for the achievements (one model per achievement) |

Spawn eggs exist for every NPC type. **In classic lite** these are not available: the Potions of Spirit Passage and
Peaceful (not registered); the Potion of Trials (registered, not in the creative tab, refused when drunk).

### 4.6 Structures (`world/structure/`, `tools/gen_structures.py`)

All use the mod's structure type **`avatarbending:parts`** (`PartsStructure`, pieces `PartPiece`). Each is laid out as
several template parts that fit the terrain (section 5.12).

| Structure | Biomes | What is there |
|---|---|---|
| `fire_temple` | badlands, savanna plateaus, deserts | Volcano and pagoda. A hidden shaft brings a **noon sunbeam** onto the meditation mat through 9 sun lenses (`SunLensBlock`, `SunLensRenderer`). Fire Nation soldiers guard it |
| `fire_temple_roku` | same set (weights 7:3) | The temple with an upper hall and **Roku's statue** (red gem; his spirit comes at sunset) |
| `northern_water_tribe` | snowy plains, ice spikes, snowy taiga | Ice town, walls, canal, the palace. **Moon seal riddle**: four moon dials (`MoonDialBlock`, right click, sneak to turn back) must show the phases 1, 2, 3, 4 left to right (`world.oasis.solution`; `world/oasis/OasisSeals`). Then a stair and tunnel lead down to the **spirit oasis** cavern (Tui and La circle in its pond, a moon-ice window above). Peaceful Water Tribe benders |
| `hamas_village` | swamps, plains, taiga | Houses, a well, and Hama's house with **Hama** and her locked chest |
| `irohs_tea_camp` | cherry groves | **Iroh**'s tent and tea table |
| `air_temple` | windswept hills, peaks, meadows, groves | A terraced peak with Air Nomads. A cave leads to the **sanctuary doors** that only airbending opens (`DoorCutscene`, a Blender cutscene). Behind them sixteen Avatar statues (`StatueBlock`, Blender box meshes) with plaques: air's full potential |
| `kyoshi_island` | oceans | An island village at sea level with a dojo, harbour, **Kyoshi Warriors** and Kyoshi's statue (her spirit comes at midnight) |
| `fn_wreck` | oceans and beaches, rare | A broken warship on the sea floor. Its treasure room's chests hold maps to the mod's places |

- `/locate structure avatarbending:<name>` and `/place structure avatarbending:<name>` work.
- Visiting the Fire Temple, the Northern Water Tribe, Hama's village and Iroh's tea camp earns *Grand Tour*.
- Chest loot: `loot_table/chests/{fire_temple, hama_house, irohs_tea_camp, air_temple, kyoshi_island, fn_wreck,
  fn_wreck_treasure, water_tribe_house}`. In classic lite four of them are the lite copies, without the wilds'
  potions.

**The sacred blocks** (indestructible: spirit oasis blocks, sanctuary stone, statues, doors, barriers, moon ice, the
seal) are not in the creative tabs. The Spirit World's own blocks (`spirit_log`, `spirit_leaves`, `spirit_bloom`,
`spirit_vine`, `spirit_lantern`, `spirit_bricks`, `spirit_grass`, `spirit_stone`, `spirit_water`) build its island.

### 4.7 NPCs (`npc/`)

**The variants.** One entity class, `BenderNpc` (a `Monster` with the player model), has ten entity types, one per
`NpcVariant`:

| Variant | Entity id | Bends | Kind | Notes |
|---|---|---|---|---|
| AIR, WATER, FIRE, EARTH | `<element>_bender` | their element | hostile | spawn by biome tag `npc_spawns/<element>`, weight 3 |
| SOLDIER | `fire_nation_soldier` | fire | hostile | anywhere in the overworld, weight 2; also placed in the Fire Temple |
| HAMA | `hama` | water + blood | character (boss) | Water Whip, Crashing Wave, Tide Shield, the old Puppet Master hold (70 ticks, any time of day), Disarm; slim arms |
| IROH | `iroh` | fire + lightning | character (boss) | Fireball, Flame Stream, Fire Daggers, Flame Guard, Lightning Strike; tea dialogue |
| TRIBE | `water_tribe_bender` | water | peaceful | Northern Water Tribe; fight back and alert their kind |
| AIR_NOMAD | `air_nomad` | air | peaceful | Air temple; stand together if attacked |
| KYOSHI_WARRIOR | `kyoshi_warrior` | nothing (`bends()` false) | peaceful | Kyoshi Island; vanilla melee with an iron sword |

**How they fight and behave:**

- **Fighting** (`BenderCombatGoal`): it drives the real abilities through the same `AbilityRunner` as players, with
  `InputAction`s. Profiles per ability are in `NpcMoves` (role, use, range). The abilities of each variant are in
  config `npc.abilities.<variant>`.
- **Damage**: NPC bending hits deal `npc.damageMultiplier` 0.6, or per-character values.
- **Target**: they target players only, and chase an unseen one for `npc.giveUpTicks` (20 s).
- **Spawning**: hostiles spawn day and night, never on Peaceful. Residents (Hama, Iroh and the peaceful kinds) only
  come with their structures and never despawn.
- **Speech** (`NpcSpeech`): chat lines `<Name> text` to players within `npc.speechRange`.
- **Loot only from bending** (decision 108): `dropAllDeathLoot` does nothing unless the killing hit was bending
  (damage tag `avatarbending:bending`), or the world killed them within 100 ticks of a bending hit. A sword-killed Hama
  drops no key, and Iroh no scroll.
- **The benders' blessing** (`npc/BendersBlessing`, a `DamageReducers.Reducer`): every NPC bender blocks 80% of a player's
  non-bending damage (bosses 85%). The necklace is hidden unless `/bending blessing <targets> true`.
- **Held beams** (Flame Stream, Inferno Blast, Water Cannon, Gale Cannon) deal 40% against NPC benders and 22%
  against the bosses (`combat.beams`). Against ordinary creatures bending deals ×2, and ×3.5 against big game (tag
  `avatarbending:big_game`); a creature with more than 60 health takes up to 2.5 times that again, one more time per
  200 health over 60 (`combat.mobs`, `BendingDamage.againstCreature`).

**Bosses** (Hama and Iroh; `BenderNpc.boss`, `BossMoves`):

- a boss bar within 48 blocks;
- health scaled by +60% per extra player;
- a second wind below half health;
- telegraphed moves with ground marks:
  - Iroh: a sweeping cone of breath fire, a lightning volley on every player's spot, and a ring of fire when crowded
    (jump it);
  - Hama: a blood slam (get out of her sight), erupting ice, and a whirlpool.

**Iroh's dialogue** (`IrohDialogue`, `IrohDialogueScreen`, `Payloads.IrohChoice`):

- **tea**: Regeneration and one of six proverbs.
- **lightning**: the checks run in this order: given away → not fire → already knows → not a master → not calm. Then
  he gives his one scroll.

**The evil meter** (`EvilMeter`; stats `evil_points`, `evil_day`; kept on death):

- Points per kill: villager or trader 3, golem 1, pet 2, player 2, peaceful bender 4, Iroh 6, Hama 0, any other bender
  1.
- It fades by 1 a day.
- Iroh calm below 5, wary from 5, and attacks from 10.
- No HUD. `/bending debug evil [set <n>]` shows or sets it.

**Fire Nation raids** (`world/raid/FireNationRaid`, `world.raid.*`):

- The revenge potion drunk within 48 blocks of Air Nomads or Kyoshi Warriors starts it.
- 3 waves of soldiers (4, then +2 a wave) come from 40 blocks out, with a boss bar; the defenders fight back.
- Winning gives every player in the area 600 bending exp and maps to Hama's village, Iroh's tea camp and the other of
  air temple / Kyoshi Island.

**Avatar spirits** (`spirit/AvatarSpirit`, `AvatarSpirits`): Roku at sunset in a Roku temple, Kyoshi at midnight by
her statue. They come once a day for an Avatar lacking that full potential, are seen only by avatars (the server
sends them to nobody else), and talk through `SpiritDialogueScreen`.

### 4.8 Meditation and the Spirit World (`spirit/`)

- **Meditating** (`Meditation`): sneak while standing still outside fighting mode for 1 s, and the player sits
  cross-legged (`common/meditate`, seen by all). A HUD ring (`SpiritHud`, `Payloads.MeditationProgress`) shows
  progress at special places:
  - **TEMPLE**: an Avatar who chose Fire 8, 20 s on the Fire Temple mat at noon, gets the firebending scroll (the sun
    advantage).
  - **MOON**: an Avatar without the moon advantage, looking at the oasis for 30 s without moving, learns it.
  - **OASIS**: an Avatar meditating 10 s on the oasis island. **In classic lite the mini-game is offered at once**:
    the full jar first demands Koh's secret, which needs the wilds.
  - **WAKE**: 10 s anywhere in the Spirit World returns the player.
- **The mini-game** (`Minigame` on the server, `MinigameScreen` on the client): a timing bar. Press Space when the
  moonlight is inside the glow, three times in a row. The server checks the timing is plausible.
- **The Spirit World** (`SpiritWorld`):
  - the dimension `avatarbending:spirit_world`: a void with biome `spirit_meadow` and timeline tag `in_spirit_world`;
  - a 61 × 58 × 61 island placed from `structure/spirit_island.nbt` the first time anyone enters (rebuilt once if
    `SpiritWorld.Saved.version` is older than `ISLAND_VERSION`);
  - the return point is the `spirit_return` attachment;
  - falling off, logging out or dying never strands anyone;
  - protected (decision 88): no bending griefing, and no item can be used on a block.
- **Tui and La** (`entity/SpiritFish`, circling the pond; `SpiritTrade`, `SpiritDialogueScreen`,
  `Payloads.SpiritChoice`): right click a fish or the pond.
  - An Avatar with an extra advantage may **trade it for bloodbending**. The trade is final: the advantage can never
    be learned again.
  - An Avatar can also learn water's full potential here.
  - "Return to the oasis" leaves.
- `/bending debug spiritworld enter|leave` goes there and back for testing.

### 4.9 Achievements (38 in classic lite; `advancement/`, `tools/gen_advancements.py`)

**How they work:**

- One criterion trigger, `avatarbending:bending` (`BendingTrigger`), with an `event` name and an optional `min`. The
  event names are constants in `Achievements`; code fires them with `Achievements.fire(player, EVENT[, value])`.
- `Achievements.checkAll` (every 5 s) awards *Avatar of Everything* when every **loaded** `bending/` achievement but
  itself is done, so it needs no change per edition.
- The tab's icons are the hidden `achievement_icon` item with one model per achievement. `function/achievement_sound`
  plays the sound.

The tree, by parent:

- **Choose Your Path** (choose an element)
  - **Fighting Stance** (fighting mode)
    - **First Bend**
      - Apprentice (3 unlocks)
        - Elemental Master
      - Armor Is Optional
      - Chill Out
        - Moonlit
      - Clash of Wills
        - The Stronger Will
      - Duel
        - Last Stand
        - Outnumbered
      - Running on Empty
      - Skyscraper (a pillar over 100 high)
      - Sparks Fly
        - Flying Too Close (a Fire Jet crash at 1.4+)
        - High Noon
      - Wind at Your Back (200 blocks on the scooter)
  - **Four in One** (choose the Avatar)
    - **Glowing Eyes** (the Avatar State)
      - Full Potential
        - The Avatar, Whole (all four)
          - **Avatar of Everything**
      - the six move achievements: Eye of the Storm, The Ocean's Wrath, The Sky Falls, Walls of Titans, A Moon of
        Stone, The Avatar State Mastered (all ten moves)
  - **Grand Tour**
    - Ancient Knowledge (a scroll)
      - Lightning Obeys
      - Strings Attached (Puppet Master on a mob)
    - Beyond the Veil (the Spirit World)
      - *A Fair Trade* (hidden)
  - *True Blue* (hidden)
    - *Ungrateful with a Blessing* (hidden)

**Left out of classic lite:**

- the 14 achievements of the wilds and the Koizilla: The Way Below, Into the Wilds, Lost in the Fog, Peace of Mind,
  Spirit Hunter, He Who Knows, You Can Look, A Ride Home, Face to Face, Faceless, A Face Like Stone, The Face Stealer
  Falls, Push and Pull, Koizilla;
- the 6 of the trials: The Trials Begin, On the Wind, Still Waters, The Long Climb, Through the Fire, The Avatar
  Reborn.

### 4.10 Commands (`command/BendingCommands`, permission level 2 or the nodes `avatarbending:command.element|max|debug`)

| Command | Effect |
|---|---|
| `/element <players> <air\|water\|fire\|earth\|avatar>` | Set the element (resets element progress, keeps exp) |
| `/max <players>` | Unlock everything; fire gets lightning, water bloodbending; the Avatar every slot (no sub-bending) |
| `/gamerule avatarbending:do_burn_out <bool>` | Burn-out on/off |
| `/bending creative nostamina\|nocooldowns\|avatarstate <bool> [players]` | Testing switches (`TestModes`, kept in the bender stats) |
| `/bending creative sub <lightning\|blood> <bool> [players]` · `xp <amount> [players]` · `fullpotential <element\|all> <bool> [players]` | Sub-bending, exp, full potential without the quests |
| `/bending creative clash <air\|fire\|water> [normal\|full] [normal\|full]` | Practise a beam clash against a dummy (`ClashSimulator`) |
| `/bending blessing <targets> <bool>` | Show or hide the blessing necklace on NPCs |
| `/bending debug cooldowns reset` · `stamina refill` · `unlockall` · `respec` | Helpers (`respec` resets the avatar choices) |
| `/bending debug xp add\|set <n>` | Bending exp |
| `/bending debug moon force\|auto` · `noon force\|auto` | Force the full moon / noon (`TimeConditions`) |
| `/bending debug bluefire true\|false\|roll` | Blue fire |
| `/bending debug evil [set <n>]` | The evil meter |
| `/bending debug tsunami [distance]` | A harmless test tsunami rolling at you |
| `/bending debug spawnnpc <variant>` | Spawn an NPC (`air`, `water`, `fire`, `earth`, `soldier`, `hama`, `iroh`, `tribe`, `air_nomad`, `kyoshi_warrior`) |
| `/bending debug avatarstate start\|stop\|ready` | The Avatar State |
| `/bending debug spiritworld enter\|leave` | The Spirit World |
| `/bending debug animtest <ability or animation id>` · `animtest stop` | Loop an ability (harmless) or an animation on yourself |
| `/bending debug slowmo <factor>\|off` · `sound <id>` · `config reload` | Slow motion, play a sound, re-read the config |

- `/bending creative koizilla` does not exist in classic lite.
- `/max` gives fire benders lightning; to test Iroh's scroll, use `unlockall`.

---

## 5. Architecture: how the code works

### 5.1 Repository layout

```
build.gradle, gradle.properties, settings.gradle, gradlew   Loom, MC 26.3, Fabric; the edition flags (-Plite, -Pclassic, -PclientShots)
.github/workflows/build.yml    editions check → build and smoke tests of all four jars, edition checks → [release] draft; shots job ([shots])
.github/workflows/inspect.yml  pushes to ci-inspect: questions about the 26.3 jars
editions/<edition>.json        what each edition is built without (generated by tools/gen_editions.py)
editions/<edition>/resources/  the shared files rewritten for it, fabric.mod.json among them (generated)
src/main/java/com/avatarbending/      common code (both sides)
  AvatarBending, Edition, ServerEvents; extension/ (the hooks)
  ability/ (+ air water fire earth lightning blood avatar | koizilla: not in classic lite)   framework and every ability
  advancement/ anim/ bender/ block/ combat/ command/ config/ debug/ effect/ entity/ item/ mixin/ net/ npc/
  registry/ sound/ spirit/ util/ water/ | spirit/wilds/ library/ koh/ trials/ talk/ stones/: not in classic lite
  world/ (+ structure/ sanctuary/ oasis/ raid/ | entrance/ feature/: not in classic lite)
src/client/java/com/avatarbending/client/   client-only code
  AvatarBendingClient, ClientState; extension/ (the hooks); air/ anim/ earth/ fire/ fx/ gui/ hud/ input/ mixin/ net/
  look/ (+ air/ water/ fire/ earth/: the basic moves' drawing, without Minecraft; game/: what ties it to the game)
  render/ (+ model/ organic/) screen/ sound/ water/ | fog/ koh/ koizilla/ wilds/ trials/ talk/: not in classic lite
src/client/resources/assets/avatarbending/shaders/   the looks' own shaders (core/look*.vsh/.fsh, include/) and the symbols'
src/gametest/   client screenshot tests (only with -PclientShots)
src/main/resources/
  fabric.mod.json, avatarbending.mixins.json, avatarbending_defaults.json, avatarbending_old_defaults.json
  assets/avatarbending/  blockstates items models textures particles sounds sounds.json lang/en_us.json equipment
                         models/mesh/*.abm (Blender meshes)  models/voxel/*.abv  cutscene/*.json
  data/avatarbending/    bending_animation sound_cue advancement structure worldgen loot_table tags dimension
                         dimension_type damage_type recipe function (+ the wilds' and trials' data, left out)
src/client/resources/avatarbending.client.mixins.json
tools/          Python generators, previews and CI helpers (tools/ci/); tools/blender/ Blender scripts;
                tools/look_preview/ draws the basic moves' looks and motions outside the game
reference/      the owner's images (visual reference only), the official element symbols, and design/: the owner's own
                designs of the selection screen and the ability symbols
trailer/        a scripted Blender trailer (decision 117), separate from the mod
docs: CLAUDE.md NOTES.md PLAN.md PROGRESS.md TESTING.md README.md SOUNDS.md ASSETS_TODO.md IMAGES.md CLASSIC_LITE.md
```

### 5.2 Start-up order

**Common** (`AvatarBending.onInitialize`):

1. `BendingConfig.load` (the config first);
2. `Abilities.bootstrap`;
3. registries: `ModAttachments`, `ModEffects` (`burn_out`, `wet`), `ModGameRules`, `ModSounds`, `ModItems`,
   `ModEntities`, `ModStructures`, `Npcs` (types, eggs, attributes, spawns, death handling), `BendersBlessing`,
   `ModParticles`;
4. each element's `<El>Abilities.register()` (air, fire, lightning, earth, water, blood, avatar);
5. `Extensions.init`: the extensions the jar holds register what they add (none in classic lite; "0 extension(s)
   loaded");
6. `ModBlocks.init` (also `initCache()` on every state of the mod's blocks, a 26.3 need, after the extensions so
   theirs are included);
7. `AvatarState.init`, `Achievements.init`, `ServerNetworking.register`, `ServerEvents.register`,
   `SmokeTest.register`, the commands;
8. the log line `"{} initialized"` with `Edition.title()`.

**Client** (`AvatarBendingClient.onInitializeClient`):

1. `Keys.register`, `ClientNetworking.register`, the effect registrations;
2. one end-of-tick hook: `FightingInput`, `PoseLayer`, `FrozenPoses`, `ClientSounds`, `ScooterRide`, `GliderFlight`,
   `TsunamiClient`, `FireJetClient`, `ClientExtensions.tick` (nothing in classic lite), `TsunamiView`, `ClashRenderer`,
   `Looks` (last of all: what the looks follow has moved by then), and the config save.
3. HUD elements through `HudElementRegistry`:
   - the fighting hotbar replaces `VanillaHudElements.HOTBAR`;
   - stamina, glider meter and spirit ring after it;
   - the Avatar State glow and the tsunami murk before it;
   - the cinema bars, clash meter and sanctuary blackout last;
   - `INFO_BAR` and `EXPERIENCE_LEVEL` hidden while fighting.
4. Start-of-tick hooks for every `*ClientFx`, `Vfx`, `DustClouds`, `LocalRestraint`, `SeismicClient` and others.
5. `ClientExtensions.init` last: the client halves of the extensions the jar holds (none in classic lite).

### 5.3 How one bend works, end to end

1. **Client input**: `client/input/FightingInput` and `client/mixin/MinecraftMixin` intercept clicks and keys in
   fighting mode; a usable item in hand is used normally instead. The client sends
   `Payloads.AbilityInput(action, sub, slot, sneaking)`. `MouseHandlerMixin` makes the wheel cycle slots.
2. **Server**: `net/ServerNetworking` hands it to `ability/AbilityRunner`.
   - **Resolving the slot**: the slot-1 tap or hold is decided by press/release timing; in the Avatar State
     `AvatarMoves.replacement` swaps the slot's ability.
   - **Checks**, in a fixed order: element and unlocked → fighting mode → burn-out → restrained (frozen, puppeted,
     stunned) → exclusive toggle → cooldown → stamina → water source → the ability's own `canStart`. Extra refusals:
     possession (`possessing`), `Extensions.bendingRefusal` (an extension's own refusal; none in classic lite).
   - A failure sends `Payloads.Fail(reason, abilityId)`; the client shows `message.avatarbending.fail.<reason>` and
     plays a failure sound.
3. **Start**: `AbilityImpl` creates the `ActiveAbility` subclass. `start(fullMoon, noon)` applies a variant only if
   the bender has the advantage and `TimeConditions` says so. Then `onStart()` runs.
4. **Animation timeline**: `playAnim("fire/fireball_r")` sends `Payloads.AnimPlay` to everyone tracking the bender
   (`anim/AnimationSync`) and schedules the animation's `events` on the ability. On that tick `onEvent("release")`
   fires and the event's sound cue plays: damage, sound and particles land together.
5. **Effect**: an effect entity (`entity/*`) or a direct hit. Hits go through `combat/BendingDamage`:
   - seven damage types: air, water, ice, fire, lightning, earth, blood. They bypass
     armour; tag `avatarbending:bending`.
   - `Modifiers` multipliers;
   - shields, spheres, Tide Shield, Flame Guard reflection, PvP and team checks;
   - walls stop hits (decision 87).

   Bursts go out as `Fx.send(...)` → `Payloads.Fx` → `client/fx/FxPlayer`; persistent looks come from
   `setVisual(n)` → `PublicBenderState` flags → `Looks` (the basic moves), client layers and renderers.
6. **Stamina, exp, cooldown**: `spend(cost)` for extra stamina; hold and toggle upkeep is drained per tick.
   `fired(hit)` awards exp once per use; `startCooldown()` usually runs on release or end.
7. **End**: `finish(EndReason)` always runs the same cleanup: loops stop, visual flags clear, owned entities go, the
   end animation plays. It happens on button release, toggle off, death, logout, a dimension change, burn-out, a
   freeze, empty stamina or a changed element. `onEnd(reason)` is the ability's own cleanup hook.

NPCs go through the **same** runner: `BenderCombatGoal` produces the same `InputAction`s that a player's packets
would.

### 5.4 Benders and their data (`bender/`, `registry/ModAttachments`)

- **`Bender`** is the interface every ability talks to: `entity()`, `level()`, `now()`, `element()`,
  `mainElement()`, `blueFire()`, `runtime()`, `hasAdvantage()`, `hasSub()`, `inAvatarState()`, `bloodbendsAnytime()`,
  `ignoresWaterSource()`, `earnsExp()`, `fighting()`, `player()`, `isAvatar()`, `hasPassive()`. It has two
  implementations: `PlayerBender` and `npc/NpcBender`.
- **Player attachments**:

  | Attachment | Holds |
  |---|---|
  | `avatarbending:bender` → `BenderData` | Saved, copied on death, synced to the owner only. Element, blue fire, exp, unlocks, avatar choices, hotbar layout (7 slots, `BenderData.SLOTS`), learned advantages, sub-elements, full potentials, the Avatar State ready time, and a free **stats** map (evil meter, test modes, settings, counters, `abilities_migrated`, vanilla exp window) |
  | `avatarbending:runtime` → `RuntimeState` | Stamina, cooldowns (absolute game time), fighting mode, selected slot, the sub bar |
  | `avatarbending:public` → `PublicBenderState` | Synced to everyone tracking; rebuilt from the other two. What other clients need to draw: element, blue fire, stance, glows, per-ability visual flags |
  | `spirit_return` | Where to send a player back from the Spirit World |
  | `possession_backup`, `possessed_mode`, `disguise` | Puppet Master possession (section 5.11) |
  | `last_level` | The level a player was last in, so a jar without that level sends them to their respawn point (`world/LostLevel`, decision 138) |

- **Helpers**:
  - `Benders`: lookups and sync (`Benders.data(p)`, `runtime(p)`, `publicState(e)`, `syncData`, `refreshPublic`).
  - `ElementService`: `chooseFromScreen`, `assign` (wipes element progress, keeps exp, rolls blue fire), `max`.
  - `Progression`: exp, thresholds, unlocks, avatar slots, `isMaster`, `vanillaExp`, `migrate`.
  - `Progression.migrate` runs once per save on join (stat `abilities_migrated` = 135) and moves round 26 layouts
    (Water Whip used to be number 2) over.
  - `Abilities.current(id)` maps renamed ids: Rising Slash → Fire Bow, Crescent Kick → Fire Jet, Sky Crash → Earth
    Lift.
  - `Stamina`, `Passives` (re-checked every second), `KeyBindings`, `PlayerSettings` (blue fire refusal, hotbar
    scheme), `TestModes`.
  - The enums: `Advantage`, `SubElement` (`LIGHTNING`, `BLOOD`), `Element` (`AIR`, `WATER`, `FIRE`, `EARTH`,
    `AVATAR`; `Element.CLASSIC` = the four).

### 5.5 The ability framework (`ability/`)

- **`Abilities`** is the catalog. An `AbilityDef` has:
  - an id `element.name`, an element or sub-element, and a number;
  - an `ActivationType`: `TAP`, `HOLD`, `CHARGE`, `TOGGLE`, `TRIGGER`, `PASSIVE`;
  - a `BaseInput` (`TAP`, `HOLD`, `NONE`), whether it needs water, and a `WaterskinUse` (`NONE`, `REUSABLE`,
    `EMPTIES`).

  The constructors are `passive()`, `base()`, `slot()`, `free()`, `sub()`, `item()`, `avatarMove()`, `koiMove()`. The
  queries are `ofElement`, `baseOf`, `slotAbilities`, `avatarOptions`, `freeOf`, `all()`.
- **`AbilityRegistry`** maps an id to `AbilityImpl(def, startCheck, factory)`.
- **`ActiveAbility`** is one running use:
  - **Hooks**: `onStart`, `onTick`, `onEvent(event)`, `onInput(InputAction)`, `onRelease`, `onToggleOff`,
    `onEnd(reason)`, `onBenderHurt`.
  - **Flags**: `exclusive()`, `wantsLeftClick()`, `wantsRightPress(sneaking)`, `pressHoldTicks` (how long tests and
    animtest hold).
  - **Helpers**: `cfg()` (the ability's section with the `fullMoon`/`noon` variant overlaid), `charge()`,
    `playAnim`, `stopAnim`, `cue`, `startCooldown`, `spend`, `fired`, `setVisual`, `handPos`, `look`, `lookFlat`,
    `harmless()`.
  - **Fields**: `age`, `heldTicks`, `holding`, `fullMoon`, `noon`, `staminaSpent`.
- **`ChargedAbility`**: hold the pose, release on button up (or after `input.maxChargeHoldTicks`), pay stamina scaled
  by charge (at least `stamina.chargeMinFraction`), then play the release animation.
- **Other classes**:
  - `InputAction`, `EndReason` and `FailReason` (enums);
  - `Restraints` (holds per kind: frozen, puppet, stunned);
  - `Aim` (forgiving creature and block targeting; never a player in a cutscene).
- **Per-element helpers**: `AirChecks`, `EarthCombat`, `FireCombat`, `water/WaterCombat` (Wet, ice hits, water
  putting out fire), `blood/Bloodbending`.
- **Shared ongoing state**: `WindSpheres`, `FlameGuards`, `Redirects`, `Freezes`, `EarthGuards`, `LightningBolts`.

### 5.6 Combat (`combat/`)

- **`BendingDamage`**: every bending hit goes through it (above). `againstBeam` scales held beams against NPCs.
  `pierce` ignores defences (Avatar State moves). `knockback` respects cutscene protection.
- **`Modifiers`**: Avatar State ×1.5, main element ×1.2, wind staff ×1.25 (air), the NPC multipliers, against mobs ×2
  (big game ×3.5, plus a health bonus), and noon / comet for fire.
- **`DamageReducers`**: Stone Armor, Stone Fists blocking, the benders' blessing, possession's 40% cut, the full-moon
  ice. Hooked in `LivingEntityMixin` and `PlayerMixin` (`actuallyHurt`).
- **Smaller helpers**: `FallGuard` (cancels the next fall damage), `Hover` (holds an entity in mid-air), `CutsceneGuard`.
- **Beam clashes** (`Beams`, `BeamClash`, `ClashSimulator`; client `ClashRenderer`, drawn by `look/Duel`):
  - Gale Cannon, Inferno Blast and Water Cannon call `Beams.update` every tick. Two opposing beams that meet start a
    clash; both benders are rooted and shown from the side.
  - Jump presses (`Payloads.ClashPush`) move `progress` -1..1. The stronger blast drifts on its own
    (`strengthDriftPerSecond`), and stance animations follow (`common/clash_*`).
  - The loser takes `obliterateDamage` through every guard. Broadcast as `Payloads.Clash`.
- **Frozen or bloodbent mobs** skip their whole AI step (`MobMixin`, `MobAccess`).

### 5.7 World systems (`world/`)

- **`BlockJobs`**: every block change bending makes goes through one throttled queue (`world.blockChangesPerTick`
  256).
  - It only changes blocks when `mobGriefing` is on and `world.bendingGriefing` is true.
  - It never touches containers, unbreakable blocks, the `avatarbending:bending_proof` tag or the Spirit World.
  - `take` and `put` lift and set blocks (Earth Lift).
- **`TempBlocks`**: temporary blocks (Stone Wall, pillar, bridge). They go only into air, plants or water; players
  can't mine them, pistons can't push them (`PistonBaseBlockMixin`), and removal only takes back a block that is
  still the one placed.
- **`TempLights`**: invisible light blocks for fire (level 13; 15 for blasts and lightning).
- **`Scheduler.later(ticks, task)`**: small delayed server tasks.
- **`TimeConditions`**: the full moon and noon from the vanilla clock, with force/auto overrides; also a summoned moon
  and the comet (`CelestialEvents`).
- **`Craters`**: bowls carved within a few ticks with debris; `blastWave` for Phoenix Dive.
- **`Soil.is`**: what counts as soil. 26.3's `#minecraft:dirt` misses the grass block, podzol, mycelium, moss, mud and
  more.
- **Sub-packages**: `sanctuary/` (`Sanctuary`, `Statues`, `DoorCutscene`), `oasis/` (`OasisSeals`), `raid/`
  (`FireNationRaid`), `structure/`.

### 5.8 Effect entities and client visuals

- **`entity/BendingEffectEntity`** is the base for moving effects:
  - server-driven, never saved, unhittable, updated every tick;
  - `ClientBridge` hands visuals to client code;
  - rideables (`WaterSpout`, `EarthWaveMount`) are steered on the rider's own client like a boat; `StandingRide`
    draws the rider standing.
- **The entities active in classic lite**: `AirProjectile`, `TwisterEntity`, `FireProjectile`, `EarthBoulder`,
  `DustCloud`, `EarthWaveMount`, `WaterSpout`, `WaterWave`, `IceSpike`, `WaterBlob`, `LiftedEarth` (with
  `BlockLump`), `SpiritFish`, `AvatarSpirit`, and the Avatar State's `MaelstromEntity`, `TsunamiEntity`,
  `TsunamiDebris`, `PhoenixEntity`, `CometEntity`, `TitanWallEntity`, `EarthenMoonEntity`.
- **The basic moves' looks** (`client/look/`, round 31, decision 139; the whole story is `NOTES.md` §4.41):
  - `client/look/` with `air/`, `water/`, `fire/` and `earth/` is plain Java and JOML that **imports nothing of
    Minecraft**: the offline preview (`tools/look_preview/run.sh <out dir> <shot> ...`) compiles and draws the very same
    classes. A look strokes its shapes with a `Paint` in an `Ink` (the tones of the owner's symbols) onto a `Layer`.
  - The shaders (`src/client/resources/assets/avatarbending/shaders/core/look_*.fsh`) paint them: every surface is
    snapped to texels, so it is pixel art of the game's kind at any distance.
  - `client/look/game/` ties it to the game. `Looks` is the hub: `worn` (a visual flag), `moving` (an animation),
    `entity` (a bending entity) and `play` (a burst); `AirLooks`, `WaterLooks`, `FireLooks` and `EarthLooks` say which
    look hangs on what. `Hands` knows where every fist really is; `OwnArms` draws both arms in first person.
  - Solid shapes (fire, ice, stone, dust) are drawn before the see-through blocks and write depth, so fire over ice,
    water and glass is right; water, wind and light are blended and drawn after them.
- **Renderers** (`client/render/`), for what was not remade and what is held:
  - **World-space**, drawn from public visual flags: `BenderVisualsRenderer` (it also draws `Looks`),
    `FireVisualsRenderer`, `EarthVisualsRenderer`, `WaterVisualsRenderer`, `AvatarVisuals`, `AvatarMovesRenderer`.
  - **Body layers**: `HandsLayer` (draws nothing: notes the fists), `StoneLayer` (the suit and the stone fists),
    `DaggerLayer`, `FireBowLayer`, `AvatarEyesLayer`, `GliderLayer`, `BlessingLayer`.
  - The Avatar State's moves, bloodbending, lightning and the bosses' own attacks still use `EarthModels`,
    `render/organic/`, `Vfx` and `SoftGlow.over` (the translucent entity type, so ice and water do not paint over it).
- **Blender assets** (`tools/blender/`, outputs never hand-edited):
  - meshes `.abm`: the tsunami, the phoenix, the glider, the statues (the Fire Bow, the dagger, the Stone Armor and the
    ice went in round 31);
  - voxels `.abv`: the Earthen Moon;
  - cutscenes `cutscene/*.json`: `sky_maelstrom`, `gale_cannon`, `comet_fall`, `titan_wall`, `avatar_state`,
    `sanctuary_door`, and the Earthen Moon's.

  They are loaded by `client/render/model/MeshAsset`, `VoxelAsset` and `client/fx/CutsceneTrack`; a bad file logs one
  warning and falls back.
- **Particles**: the mod's own particle types (`ModParticles`), white sprites tinted in code, for what was not remade
  (the basic moves have their own `Motes` and `Rubble` in `client/look/`). Spawned by `client/fx/*ClientFx`, bursts
  dispatched by `FxPlayer`. Quality, caps and culling are in the `client` config section (`client.fxCullDistance` 80);
  `sound.fxRange` 72 is how far from a burst players are told about it.

### 5.9 The animation system (`anim/`, `client/anim/PoseLayer`)

The mod's own data-driven pose layer (no library supports 26.3); players and NPCs animate the same way.

**Files**: `data/avatarbending/bending_animation/<group>/<name>.json`, id `<group>/<name>`. There are 149 in the
classic lite jar: air 25, avatar 21, blood 4, common 9, earth 27, fire 27, lightning 4, water 32 (the Koizilla's one
file is not in it). `NOTES.md` appendix B lists every file with its motion.

```jsonc
{
  "_comment": "what the motion is (documentation only)",
  "length": 12,                 // ticks
  "layer": "upper",             // channel: upper | lower | full | overlay; a new animation replaces the one in its channel
  "blend_in": 2, "blend_out": 4,// smoothstep blending ticks
  "loop": false, "hold": false, // loop until stopped / keep the last frame (charge poses)
  "attach_arms": false,         // shoulders follow the torso twist (punches)
  "stance": false,              // true: the legs only while the bender stands still on the ground; walking, they walk
  "aim_arms": false,            // true, a weight or [tick, weight] pairs: how far the arms turn with the look up and down
  "over_hips": true,            // a leaning torso bends at the hips, not at the neck (on by itself where no leg is placed)
  "additive": ["head"],         // bones added on top of vanilla instead of replacing it
  "events": { "release": 4 },   // the server calls onEvent(name) on that tick
  "cues":   { "release": "fire.fireball" },   // the sound cue played on that tick
  "bones": { "right_arm": [ { "t": 0, "rot": [0,0,0] }, { "t": 4, "rot": [-95,-8,-2], "ease": "ease_out_expo" } ] },
  "first_person": { "right_arm": [ ] }        // optional own first-person keys
}
```

**The format:**

- Bones: `root`, `head`, `body`, `right_arm`, `left_arm`, `right_leg`, `left_leg`, and the blade pseudo-bones
  `right_blade` / `left_blade` (Fire Daggers' blade tracks, `AnimationDef.Bone.RIGHT_BLADE` in code; `rot` = [swing,
  plane, roll], `pos` = [stretch, flare, 0]).
- Rotations are in degrees: **x = pitch (negative lifts an arm forward)**, y = yaw, z = roll, applied Z·Y·X like
  vanilla.
- Easings follow easings.net names (`anim/Easing`); the default is `ease_in_out_sine`.
- Naming:
  - taps are one file;
  - holds and toggles have `_start` / `_loop` / `_end` (or `_on` / `_off`);
  - combos `_combo_N`; charges `_charge` / `_release`; hands `_l` / `_r`.

**The runtime:**

- **Server**: `AnimationRegistry` loads the files as a data pack (`/reload` re-reads them). `AnimationSync.play`
  sends `AnimPlay(entityId, animId, startTick, seed, targetId)` and remembers each channel for late trackers.
  `AnimDefs` sends every definition's raw JSON to clients, so both sides time animations alike.
- **Client**: `PoseLayer` samples per entity and frame. `LivingEntityRendererMixin` stores the sample on the render
  state; `HumanoidModelMixin` applies it after vanilla `setupAnim` (players, NPCs, armour). First person goes through
  `FirstPersonHandsMixin`, `look/game/OwnArms` and `AvatarRendererMixin`: both arms doing the real motion. An animation that takes over from
  another blends straight into it (`Limb`), without sinking back in between. `FrozenPoses` freezes a frozen creature's pose;
  `FireJetPose` turns the root in flight.
- **Generated sets** (edit the generator, not the JSON):
  - the 83 motions of the four elements' basic moves: `tools/gen_element_anims.py`, a few key poses in plain terms each,
    turned into a clip by `tools/choreo.py` (it refuses to change a clip's events and carries its sound cues over);
  - Stone Fists' and Fire Daggers' combos and `common/clash_*`: `tools/gen_combat_anims.py`;
  - the full-moon tentacle combo: `tools/blender/build_tentacle_combo.py`.

  The rest is hand-edited JSON.
- **Checking poses**:
  - offline: `tools/pose_preview.py <anim ids> --times 0,2,4 [--views front,right] [--blade]` draws the player model
    with the game's maths; `tools/look_preview/run.sh <out dir> body/<group>/<animation>` plays one as a strip (also
    `side/`, `back/`, `turn/`), and a move's own shot shows it with its fire, water, wind or stone;
  - in game: `/bending debug animtest <id>` and `/bending debug slowmo <f>`.

### 5.10 Sounds (`sound/`, `client/sound/`, `tools/sound_defs.py`, `tools/gen_sounds.py`)

- **One source**: `tools/sound_defs.py` defines every sound event (`S(id, category, trigger, [F(file, volume,
  pitch)], volume, pitch, jitter, subtitle)`) and every cue (`Cue(id, trigger, [Layer(sound, volume, pitch,
  pitch_jitter, delay)])`); `trigger` says in words when it plays. It writes `sounds.json`,
  `data/avatarbending/sound_cue/**.json` and `SOUNDS.md`; subtitles go into the language file through `gen_lang.py`.
- **Sources**: some events point at vanilla `.ogg` files (checked against the 26.3 asset index). The rest are
  synthesized placeholders from `tools/gen_sounds.py` (`@sound` functions, `tools/synth.py`, ffmpeg Vorbis, mono
  44.1 kHz).
- **Runtime**:
  - `ModSounds` registers the events; `SoundCueLoader` loads the cues;
  - `BendingSounds.play(entity, cueId)` plays every layer as a positional sound for everyone near;
  - loops (holds, toggles, rides) are client `SoundInstance`s in `ClientSounds`;
  - the "Avatar Bending" volume slider sits in Music & Sounds (`SoundOptionsScreenMixin`, `BendingVolume`,
    `AbstractSoundInstanceMixin`).

### 5.11 Puppet Master possession (`ability/blood/Possession`, decision 107)

- **Who and what**: a player's Puppet Master takes over a player, or one of the mobs in `possessTypes`, for
  `possessTicks` (30 s).
- **Taking over** (`begin`):
  - The user's own state is saved as the persistent attachment `possession_backup`: inventory, ender chest, xp,
    health, food, position and dimension.
  - A **shell** stands in for the user's body: a vanilla `minecraft:mannequin` with their skin, tagged
    `avatarbending_shell`.
  - The user takes on the body's things and position.
- **The target**:
  - A possessed **player** turns spectator, watching through the user (`possessed_mode`; the spectator teleport
    packet is cancelled by `ServerGamePacketListenerImplMixin`). Everyone sees the user with the target's skin and
    name (`disguise` attachment, `AvatarRendererMixin`).
  - A possessed **mob** snaps to the user each tick (`client/render/PossessedBodies`) and picks nothing up
    (`ItemEntityMixin`).
- **During**: the user takes 40% less damage. Other abilities are refused, and a second Puppet Master press lets go.
- **Ending** (`end`): on time, too far (48 blocks), a dimension change, death of either body, or logout. Everything
  goes back.
- **Safety**:
  - a leftover backup is restored on join (`Possession.onJoin`);
  - leftover shells are removed on load;
  - possessions end on leave and first thing when the server stops.

### 5.12 Structures (`world/structure/`, decision 101)

- **The data**: `data/avatarbending/worldgen/structure/<name>.json` has the usual settings,
  `"type": "avatarbending:parts"`, `max_slope` and `parts`. Each part has `template`, `x`, `z`, `rotation`, `mode`,
  `ground`, `blend`, `max_slope` and `fill`.
- **Modes**:
  - `building`: the ground is shaped to the pad, then the template is placed;
  - `natural`: placed, then filled down to the ground;
  - `ground`: each block follows the terrain (`GroundProcessor`);
  - `sea`: an island at sea level, filled down to the sea floor;
  - `seabed`: sunk into the sea floor.
- **Site choice** (`findGenerationPoint`):
  1. one rotation for the whole layout;
  2. 9 ground samples per rigid part;
  3. a site is refused if it is too steep, too wet, or the parts' medians are too far apart.
- **Placement**: `PartPiece` overrides `postProcess` entirely, because vanilla recomputes the bounding box.
- **Traps**:
  - On a live `ServerLevel` the `*_WG` heightmaps don't exist: map them to `WORLD_SURFACE` / `OCEAN_FLOOR`.
  - Vanilla never hands a structure the world's bottom layer.
  - A new solid block must be in all four motion-blocking tags (`gen_structures.py`, `MOTION_BLOCKING`), or the
    ground reads as what lies under it.
- **Editing a structure**:
  1. change `tools/gen_structures.py` and run it (it writes the `.nbt` templates, worldgen JSON, sets and tags);
  2. preview with `python3 tools/structure_preview.py [name/part] [--structure <name>] [--view se] [--cut-z N]`
     (`--structure` draws a whole layout on hills) and look at the PNGs with Read;
  3. rerun `tools/gen_editions.py`;
  4. check that the world test still passes.

  `tools/nbt.py` is the NBT writer. Spacing is in `worldgen/structure_set/<name>.json`, biomes in
  `tags/worldgen/biome/has_structure/<name>.json`.

### 5.13 Networking (`net/`, `client/net/ClientNetworking`)

- **The pieces**: `Payloads` defines every packet; `ServerNetworking` registers them and handles intents; `ServerNet`
  sends (`send`, `sendToTrackingAndSelf`); `Fx` sends effect bursts near a position.
- **Client to server** (intent only): `ChooseElement`, `SelectSlot`, `AbilityInput`, `SetLayout`, `AvatarChoose`,
  `FightingMode`, `MinigameResult`, `IrohChoice`, `SpiritChoice`, `PlayerSetting`, `ClashPush`, `GlideBoost`.
- **Server to client**: `Cooldowns`, `Mode`, `Fail`, `Unlock`, `AnimPlay`, `AnimStop`, `AnimDefs`, `Config` (the
  server's gameplay config, so the HUD matches), `OpenScreen`, `Fx`, `Clash`, `Tsunami` (sent every tick to players
  near the wave), `MeditationProgress`, `SeismicTargets`, `Stamina`, `Puppet` (Hama's hold: her movement keys and
  look for the held player's own client, `client/water/LocalRestraint`, every tick).
- **Not in classic lite**: the extensions register their own packets (`koh_cue`, `koh_answer`, `talk_choice`,
  `koi_domain`) with `Payloads.newType`; none of them exists there.

### 5.14 HUD and screens (client)

- **HUD** (`client/hud/`):
  - `FightingHud`: 7 slots, the medallion, cooldowns, the sub bar, the Avatar State's power pips;
  - `StaminaHud`, `AvatarHud`, `SpiritHud`;
  - `UnlockToast` and `Feedback` (hints and sounds);
  - `GliderFlight.hud`, `ClashRenderer.hud`, `Cinema.hud`, `SanctuaryClientFx.hud`, `TsunamiView.hud`.
- **Screens** (`client/screen/`, base `BendingScreen` with `PixelButton`s):
  - `ElementSelectScreen` (the owner's design, taken apart by `tools/element_select_art.py`; decision 139);
  - `SkillTreeScreen` (`TreeTab`: a linear path or the branching avatar tree with Avatar State pages; `HotbarTab`,
    `KeysTab`, `SettingsTab`, `HotbarSchemeScreen`);
  - `MinigameScreen`, `SpiritDialogueScreen`, `IrohDialogueScreen`, `SeismicScreen`.

  `ScreenOpener` opens them by name: `element_select`, `skill_tree`, `spirit_minigame`, `spirit_dialogue`,
  `iroh_dialogue`, ...
- **`ClientState`** is what the local client knows about its own bender.
- **Art**: GUI art is original pixel art from `tools/ui_textures.py`. The element medallions use the official symbols
  (`tools/official_symbols.py`). The ability symbols are cut pixel for pixel from the owner's sheet
  (`tools/ability_icons.py`), 64 pixels wide, and drawn by `client/gui/Symbols` through a shader of their own.

### 5.15 Config (`config/`)

- **The file**: one file, `config/avatarbending.json`, written on first start from `avatarbending_defaults.json`.
  `BendingConfig.get()` returns a `ConfigTree`, read by dotted path: `d()`, `i()`, `f()`, `l()`, `b()`, `s()`,
  `strings()`, `ints()`, `has()`, `section()`. A key missing from both trees is a bug: it is logged once and answered
  with a neutral value.
- **Following the defaults** (decision 125):
  - the mod keeps `config/avatarbending.defaults.json` beside the file;
  - a value the user never changed takes a new default, while values they set stay;
  - `avatarbending_old_defaults.json`, written by `tools/gen_config_history.py`, lists every earlier default so files
    from before decision 125 are understood;
  - **rerun that script after changing any default**.
- **Reload**: `/bending debug config reload` re-reads it.
- **Sections that matter in classic lite**: `client`, `input`, `stamina`, `exp`, `cooldowns`, `burnOut`, `fire`,
  `air`, `earth`, `avatar`, `passives` (with `seismicSense`), `world` (with `tempLight`, `craters`, `sanctuary`, `oasis`, `raid`),
  `water`, `animation`, `sound`, `debug`, `combat` (`mobs`, `beams`, `beamClash`), `items` (`windStaff`), `npc`
  (`abilities`, `spawnWeight`, `characters`, `blessing`, `boss`), `spirit` (`minigame`, `avatars`), `evil`, and
  `abilities.<air|water|blood|fire|lightning|earth>.<name>`.
- **The left-out parts' sections** (`koizilla`, `abilities.koizilla`, `spiritWilds`, `entrances`, `fogOfLostSouls`,
  `spirits`, `library`, `koh`, `trials`) are not in classic lite's defaults. Loading a file an earlier jar wrote takes
  them out (`ConfigTree.dropRetired`, from the record of seen defaults); keys a player added themselves stay.
- **In data packs instead**: structure spacing (`worldgen/structure_set/`) and chest loot (`loot_table/chests/`).

### 5.16 Mixins

**Active in classic lite.** Common (`avatarbending.mixins.json`):

| Mixin | What it does |
|---|---|
| `EntityMixin` | Ember Skin |
| `ItemEntityMixin` | Possessed mobs pick nothing up |
| `LivingEntityMixin`, `PlayerMixin` | Damage reducers on `actuallyHurt` |
| `MobMixin`, `MobAccess` | Restraints skip the AI |
| `MannequinAccess` | The possession shell |
| `PistonBaseBlockMixin` | Temp blocks can't be pushed |
| `ServerGamePacketListenerImplMixin` | Possession |
| `ServerPlayerMixin` | Vanilla exp → bending exp |
| `StructureTemplateAccess` | Part footprints |
| `WindStaffGlideMixin` | Glider for air benders and avatars only |

Client (`avatarbending.client.mixins.json`):

| Mixin | What it does |
|---|---|
| `AbstractSoundInstanceMixin` | Volume slider |
| `AvatarRendererMixin` | Disguise; the first-person arm with the daggers or the stone on it |
| `CameraMixin` | Cutscenes, phoenix camera, glider |
| `ClientInputAccess`, `KeyboardInputMixin` | Restraints |
| `EntityRendererMixin` | Dust Veil and possession hiding |
| `FirstPersonHandsMixin` | Both arms doing the real motion in first person, the Fire Bow in both hands |
| `FogRendererMixin` | Dust Veil fog, tsunami murk |
| `GameRendererMixin` | Scooter bank, hand hiding, glider FOV |
| `HumanoidModelMixin` | Applies poses and Fire Jet's pose |
| `LightmapExtractorMixin`, `SkyRendererMixin` | Moon Call |
| `LivingEntityRendererMixin` | Samples poses; a bender carried by a Rising Pillar is drawn on its top |
| `MinecraftMixin` | Fighting clicks |
| `MouseHandlerMixin` | Slot wheel |
| `SoundOptionsScreenMixin` | The volume slider |

**Not in classic lite**: the extensions' own mixin configs and their mixins: `avatarbending.koizilla.mixins.json`
(`LevelMixin`, `KoiEntityMixin`, `KoiPlayerMixin`), `avatarbending.koizilla.client.mixins.json`
(`FluidRendererMixin`, `KoiEntityRendererMixin`), `avatarbending.wilds.mixins.json` (`NoiseBasedChunkGeneratorMixin`, `ServerLevelMixin`,
`ServerExplosionMixin`, `CraftingMenuMixin`, `ConsumeMixin`) and `avatarbending.trials.mixins.json` (`TrialGearMixin`).
Classic lite's `fabric.mod.json` lists only the two shared configs.

---

## 6. Tests

All tests run inside the CI's dedicated server (section 3.2), through `debug/SmokeTest`, only when the environment
variable `AVATARBENDING_SMOKE_TEST` is set.

1. **`SmokeTest`** checks the data pack:
   - every template, structure, loot table and advancement it expects is there;
   - the Spirit World dimension exists, its island can be placed (≥20 spirit water, spirit grass at the arrival spot)
     and both spirit fish are there.

   Any `ERROR` from avatarbending fails the build.
2. **`WorldTest`**, in classic lite:
   - `structures`: places all eight overworld structures far out (x = 40000 + i·512, site checks off,
     `StructurePlacer`) and counts their key blocks and residents. Examples: the Fire Temple's mats and lenses and a
     clear shaft; Tui and La and tribe benders; Hama's chest and Hama; Iroh and his chest.
   - `characters`: the quests with fake players:
     - Hama's key opens the chest, the scroll is inside, and the key is used up;
     - Iroh gives the scroll once, then never again;
     - evil meter points and bands;
     - a sword kill is no bending kill, a blood kill is;
     - possession of a fake player and of a skeleton, and a cow refused.
   - `earthLift`: a grown tree found whole, a log column that is no tree, a radius-5 lawn piece, and a dropped mass
     landing on the grid.
   - `Extensions.worldTest`: each extension checks its own things (`KoizillaTest`, `WildsTest`, `TrialsTest`); none
     runs in classic lite. Round 24's `liteLeavesOut` and round 29's `TrialsTest.classic` went with the code they
     needed: the edition check (below) proves the absence now.
   - `ProgressionTest` (every jar):
     - every ability 1 is free;
     - water's order (Water Whip slot 1 tap, Tide Shield ability 2 in slot 2 at its threshold);
     - a round 26 save migrated;
     - vanilla exp a fifth and capped;
     - `avatarCard`: the Avatar picked through `chooseFromScreen`, a second pick refused.
   - `LostLevelTest` (every jar): a player saved in a level the world has stays put on joining; one saved in a level
     it does not have is put at their respawn point; the level kept is the one they are in.
3. **`GameplayTest`**, in arenas in the Spirit World's void:
   - every hostile bender variant fights a motionless iron golem and must hurt it within 30 s;
   - **every ability** (`Abilities.all()` except passives, triggers and Koizilla moves) is cast by an NPC at a golem
     10 blocks away, driven as a player would, then in its full-moon, noon and sub variants; ranged attacks must
     hurt the golem;
   - afterwards no effect entities, temp blocks, lights or running abilities may be left.

4. **`SmokeTest.check`** starts with `ConfigTree.dropRetired` on its own (retired keys out, own keys kept).
5. **`debug/EditionAudit`** (with `AVATARBENDING_AUDIT_FILE` set) writes every registry entry of the mod's namespace,
   every advancement and every command path; **`tools/ci/check_edition.py`** then checks the jar, that list and the
   config file the jar wrote (section 3.2).
6. **The shots job** (`[shots]`) starts a real classic lite client and runs `AbilityShots` and `BlueFireChecks`
   (section 3.5).

**What CI cannot check**: anything visual or audible, the client's input, two players, and the feel of a move.
That's what `TESTING.md`'s per-round checklists are for. Write them for the owner.

**The smoke test's world has a new seed every run**: a test that depends on the terrain must be made seed-proof.
Rounds 21 to 23 had release builds fail on seed luck. On some seeds vanilla logs a harmless "Tried to load a DUMMY
block entity" warning while placing the air temple cave (run #456).

---

## 7. Recipes: how to change things

**Add or change an ability:**

1. Define it in `ability/Abilities.java`: `base()` for a slot-1 tap or hold, `slot()` for a numbered slot ability,
   `free()` for a trigger that comes with the element, `sub()` for sub-bending. Renumbering changes unlock order and
   saved layouts: add a `RENAMED` entry or a `Progression.migrate` step if old saves must move.
2. Write the class in `ability/<el>/`, extending `ActiveAbility` or `ChargedAbility`. Use `cfg()`, `playAnim`, `cue`,
   `fired`, `startCooldown`, and act on `onEvent("release")`.
3. Register it in `<El>Abilities.register()` with `AbilityImpl.of(def, Class::new)` or
   `new AbilityImpl(def, check, Class::new)`.
4. Add the config section `abilities.<el>.<name>` with `_comment`, `cooldown`, `staminaCost` and every number. Add
   `exp.thresholds` if the count changed. Run `tools/gen_config_history.py`.
5. Texts: `tools/lang_base.py`, then `python3 tools/gen_lang.py`.
6. Symbol: `tools/ability_icons.py` (a cell of the owner's sheet, or one drawn in its style), then
   `python3 tools/gen_textures.py` (it fails if an ability has no symbol).
7. Animations: a clip in `tools/gen_element_anims.py` (key poses, events, cues), then run it; look at it with
   `tools/look_preview/run.sh <out dir> body/<el>/<name>`.
8. Sounds: `S(...)` and `Cue(...)` in `tools/sound_defs.py` (and an `@sound` in `gen_sounds.py` if synthesized).
   Then run `python3 tools/gen_sounds.py && python3 tools/sound_defs.py && python3 tools/gen_lang.py`.
9. NPC use: a profile in `npc/NpcMoves.PROFILES` and the id in `npc.abilities.<variant>`. NPCs only left-click
   toggles.
10. Its look: a class in `client/look/<el>/` (no Minecraft imports), a shot in `tools/look_preview/src/preview/` to
    judge it, one line in the element's `*Looks` that hangs it on its flag, entity, animation or burst, and a take in
    `src/gametest/.../LookShots`. Write it with the strokes the element shares (`Flames`, `Flow`, `Ice`, `Breeze`,
    `Grit`, `Hewn`).
11. `GameplayTest` picks the new ability up automatically: make sure it can be driven (hold, release, left click),
    and that it ends cleanly.
12. Docs: PLAN decision, PROGRESS, TESTING ("2 players", "Animation review"), README, then
    `python3 tools/gen_assets_todo.py` and `python3 tools/gen_notes_index.py`. Update this file if classic lite
    players notice.

**Other changes:**

- **Texts**: `tools/lang_base.py` → `tools/gen_lang.py`. Never edit `en_us.json`.
- **Textures**: the generator scripts (`gen_textures.py` calls `ui_textures`, `element_select_art`, `ability_icons`, `item_textures`,
  `spirit_textures`, `quest_textures`, `sanctuary_textures`, `oasis_textures`, `npc_skins`, `official_symbols`,
  `vfx_textures`, `matter_textures`, ...). Then `gen_assets_todo.py`. Review the PNGs with Read before committing.
- **Structures**: section 5.12. **Achievements**: `tools/gen_advancements.py`, then `tools/gen_editions.py`.
- **A new block**: register it in `ModBlocks` (its states get `initCache()` there). If it is solid, add it to the
  motion tags (`gen_structures.py`). Add its model, blockstate and loot table through the generators.
- **Generator order** after big changes:
  1. textures;
  2. sounds (`gen_sounds.py`, then `sound_defs.py`);
  3. `gen_lang.py`;
  4. `gen_advancements.py`;
  5. `gen_structures.py`;
  6. `gen_config_history.py` (if defaults changed);
  7. `gen_editions.py`;
  8. `gen_assets_todo.py`;
  9. `gen_notes_index.py`.
- **Something for the Koizilla, the spirit wilds or the trials** (full, lite or classic jars only): put it in that
  extension's packages (or list the file in its module in `tools/editions_modules.py`), register it from the
  extension's `init`, reach shared code through a hook (add one to `Extension` / `ClientExtension` that defaults to
  the shared way if none fits), put mixins in its mixin config, then run `gen_editions.py` and fix what it reports.
  Never add to `ALLOW` to silence it.
- **Blender models and cutscenes**: change the script in `tools/blender/`, run it with `bpy`, look at
  `tools/blender/previews/` with Read.
- **Delegating art**: parallel sub-agents worked well for skins, textures and structures, but only when the owner or
  standing instructions allow agents. Give precise specs, ask for preview PNGs, review them yourself, and keep the
  art rule.

---

## 8. Generated files (never hand-edit)

| File(s) | Generator |
|---|---|
| `assets/avatarbending/lang/en_us.json` | `tools/lang_base.py` + `tools/gen_lang.py` |
| `sounds.json`, `data/avatarbending/sound_cue/**`, `SOUNDS.md` | `tools/sound_defs.py` (synthesized `.ogg`: `gen_sounds.py`) |
| structure `.nbt`, `worldgen/structure*`, structure tags, motion tags | `tools/gen_structures.py` |
| `data/avatarbending/advancement/**` | `tools/gen_advancements.py` |
| textures and `tools/manifest_textures.json` | `tools/gen_textures.py` and the `tools/*_textures.py` scripts |
| `editions/**`, `src/main/resources/fabric.mod.json` | `tools/gen_editions.py` (from `tools/editions_modules.py`) |
| `avatarbending_old_defaults.json` | `tools/gen_config_history.py` |
| `ASSETS_TODO.md` | `tools/gen_assets_todo.py` |
| the `NOTES.md` appendix (between `generated:begin`/`end`) | `tools/gen_notes_index.py` |
| `models/mesh/*.abm`, `models/voxel/*.abv`, `cutscene/*.json`, `tools/blender/blend/`, `tools/blender/previews/` | `tools/blender/*.py` |
| the motions of the four elements' moves; the Stone Fists and Fire Daggers combos and the clash; the full-moon tentacle combo | `tools/gen_element_anims.py`; `tools/gen_combat_anims.py`; `tools/blender/build_tentacle_combo.py` |
| the spirit wilds' and the trials' data (left out of classic lite; every brewing recipe is the Peaceful's) | `tools/gen_spirit_wilds.py`, `tools/gen_trials.py`, `tools/gen_brewing.py` |

---

## 9. 26.3 API traps that matter in classic lite

**Names and GUI:**

- `ResourceLocation` is now `net.minecraft.resources.Identifier`.
- GUI draws through `GuiGraphicsExtractor` / `extractRenderState`. HUD elements go through `HudElementRegistry`,
  relative to `VanillaHudElements`.
- Keys use SDL3 scancodes; `KeyMapping.Category` is registered by `Identifier`.

**Rendering:**

- Players render through `AvatarRenderer` / `AvatarRenderState`. Entity renderers implement `createRenderState`,
  `extractRenderState` and `submit(state, PoseStack, SubmitNodeCollector, CameraRenderState)`.
- Block entity renderers: `extractRenderState(T, S, float, Vec3, CrumblingOverlay)`; draw with
  `submitCustomGeometry(pose, RenderTypes.beaconBeam(tex, true), ...)`. Register them with Fabric
  `BlockEntityRendererRegistry`.
- The translucent entity types (`entityTranslucentEmissive` and friends) write no depth, cull nothing and blend order
  independently: a big model drawn with them shows the sky through itself. Draw solid bodies with `entitySolid`; add
  glow with `energySwirl`.
- `eyes` alpha-blends (pass colours through `SoftGlow.haze`). It is drawn before translucent terrain and writes no
  depth, so ice and water paint over it: fire and air use `SoftGlow.over`. Depth is reversed.
- There is no `ItemBlockRenderTypes` and no `BlockRenderLayerMap`. Translucency is `"force_translucent": true` in the
  block model.
- A strip facing the camera round its own axis is a flat pale wedge when that axis points away from the eye: in first
  person draw billboards along it.
- `PoseStack.mulPose` takes a `Matrix4f`: turn by a quaternion with `WindModels.rotate(pose, q)`.

**Blocks:**

- No `codec()` override. `BlockBehaviour.Properties`: `isViewBlocking` takes 4 arguments, `isValidSpawn` 4,
  `isRedstoneConductor` and `isSuffocating` 3. `InteractionResult.TRY_WITH_EMPTY_HAND` exists.
- 26.3 builds block state caches only for vanilla's blocks: `ModBlocks.init` calls `initCache()` on the mod's.
- `BlockState.blocksMotion()` is gone. The motion heightmaps read tags: `MOTION_BLOCKING` reads
  `minecraft:blocks_motion_in_heightmap`, and `MOTION_BLOCKING_NO_LEAVES` reads its own `..._no_leaves` tag.
- `#minecraft:dirt` lacks turf: use `world/Soil.is`.
- `Blocks` has no `WHITE_TERRACOTTA` field; the id works in templates. Chains are `minecraft:iron_chain`.

**Game rules, attachments and entities:**

- Game rules are built with `GameRuleBuilder` and lowercase ids (`avatarbending:do_burn_out`).
- Attachments: `AttachmentRegistry` with persistence, `copyOnDeath` and sync predicates. Changing data in place
  doesn't sync.
- `ServerPlayer.drop(ItemStack, boolean)` is gone: use `entity.spawnAtLocation(level, stack)`. Look up vanilla entity
  types by registry id.
- A player can only ride an entity type that can be saved.
- Never `mc.setCameraEntity(other)`: the player then stops sending its rotation. Place the camera in `CameraMixin`
  (decision 114).
- `Mob`'s constructor calls `registerGoals()` before the subclass's fields are set: add field-dependent goals in the
  constructor.
- An entity's `tickCount` restarts on each client: time synced animations by game time.
- `TargetingConditions.Selector` is `(LivingEntity, ServerLevel)`. Mob home API: `setHomeTo(BlockPos, int)`.

**World and chunks:**

- `RandomState` has no `sampler()`: use `createClimateSampler(SamplerContext.EMPTY_UNCACHED)`.
  `StructureProcessor.processBlock` has 6 arguments; `codec()` returns a `MapCodec`.
- `Level.isLoaded(pos)` is false for any y outside the world's height.
- `Level.getHeight` / `getHeightmapPos` read an unloaded chunk as the world's bottom: load it first
  (`level.getChunk(cx, cz)`).
- A teleport within a level moves the player's chunk ticket only once their client answers. `getChunk` / `setBlock`
  hold a chunk for one tick only: hold a place with your own ticket (`addTicketWithRadius`).
- `getEntitiesOfClass` misses entities in chunks that are loaded but not entity-ticking.
- `/fill` places at most 32768 blocks. `/place structure` refuses structures reaching unloaded chunks: use
  `debug/StructurePlacer`.

**Small traps:**

- `new ClipContext(from, to, block, fluid, entity)` throws a message-less NPE with a null entity: always pass one.
  `Entity.invulnerableTime` is private.
- Passing a generic method's result straight to `LOGGER.info(String, ...)` is ambiguous with
  `info(String, Throwable)`: put it in a typed local first.

The full list, including the wilds-only traps, is in `CLAUDE.md`.

---

## 10. History in short (what exists from when)

- **Phases 1–12**: the framework, the four elements, sub-bending, the Avatar State, NPCs, items, structures, the
  Spirit World, achievements and the CI tests.
- **Rounds 1–3**: tuning; parts structures; Hama, Iroh, the tribe and the evil meter; Puppet Master possession; loot
  only from bending; testing switches.
- **Rounds 4–7**: the Avatar State's ten moves, eyes and opening; Blender models and cutscenes; the phoenix camera.
- **Round 8** (decision 115), the big update:
  - the air temple and sanctuary, Roku's temple, Kyoshi Island and the wreck;
  - statues and Avatar spirits; full potential;
  - Air Nomads, Kyoshi Warriors and raids; beam clashes; seismic sense; hotbar schemes.
- **Rounds 9–10**: bigger impacts; the trailer; the oasis riddle; the sanctuary door cutscene; cutscene invulnerability;
  Blender rock armour and ice.
- **Rounds 11–12**: elite mode, which round 13 removed entirely.
- **Rounds 13–17**:
  - the Fire Bow, the worn glider, the real tsunami (rounds 13–16), the rebuilt Spirit World, real bosses;
  - Fire Daggers of living fire, the Blender phoenix and its blast wave, clash looks;
  - the config following changed defaults (round 17).
- **Rounds 18–19**: the Koizilla (left out of classic lite).
- **Rounds 20–23**: the spirit wilds, entrances, library and Koh (all left out). Also kept for every jar:
  - Fire Jet and soft-sprite fire and air;
  - water and earth redrawn;
  - Earth Lift (in Sky Crash's slot);
  - a breaking Crashing Wave and the full-moon whip in first person;
  - mob damage multipliers; turf counted as soil.
- **Round 24**: the lite edition.
- **Round 25**: the earth's first looks back; fire over ice.
- **Round 26**: Fire Jet flown like a flying hero.
- **Round 27**: vanilla exp gives bending exp; ability 1 free; Water Spout free; Water Whip first and Tide Shield
  second; the trials of the Avatar (left out of classic).
- **Round 28**: vanilla exp only a fifth, at most 50 a day.
- **Round 29**: the classic editions, the first build of classic lite. Release: "Avatar Bending test build 89058cc",
  CI run #457, https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-5de13fd586c252b8ae61
- **Round 30** (decision 138): no trace of what a jar leaves out. The Koizilla, the spirit wilds and the trials became
  removable extensions and the editions generated data (`gen_editions.py`). A jar check runs in CI; retired settings
  are taken out of the config file; a player saved in a missing level wakes at their respawn point; the oasis seal no
  longer makes world generation warn. Release: "Avatar Bending test build c59daa0", CI run #466,
  https://github.com/rhijnvanderweel-art/Avatar-bending-mod/releases/tag/untagged-1695cd9193c9262d0272
- **Round 31** (decision 139): every basic move of the four elements drawn new from scratch with its own shaders
  (`client/look/`), new body motions for all of them, both arms in first person, the beam clash, and the owner's own
  designs for the element selection screen and the ability symbols. No rule or number of a move changed.
  LITE_JARS_LINE

---

## 11. Known issues and open ends (classic lite)

- **Unseen by the owner**:
  - most animations, effects, sounds and screens since round 20;
  - rounds 25 to 31 entirely (Fire Jet's pose, vanilla exp, the free first ability, the water slot order, the classic
    jars, the jars without a trace, and round 31's new looks, motions, selection screen and symbols, which were judged in
    the shots job's pictures from the real game).

  Keep writing "implemented, not visually verified / not heard".
- **Round 31's looks in a crowd**: how many of the new moves at once a slow computer can draw is not measured; the
  heaviest are the full-moon Crashing Wave and the Earth Wave.
- **Seen only offline**: the Blender models and cutscenes, in Blender renders with stand-ins. The camera roll's
  direction is assumed.
- **Gameplay**:
  - Endermen can pick up a temporary dirt block from a Stone Wall.
  - An NPC given Sky Tempest in the config is saved without gravity if its chunk unloads mid-hover (no NPC has it by
    default).
- **The tsunami** (Ocean's Wrath):
  - it keeps a 7 × 7 chunk area loaded and generates unvisited land in its path;
  - up to 48 trees and 320 debris blocks cost frames;
  - it is drawn only within the view distance plus 96 blocks.
- **The phoenix's blast wave** is heavy: about 40,000 columns over 36 ticks.
- **Old saves**: palaces generated before round 10 keep the old oasis in the hall.
- **Deviations the owner accepted or was told about**:
  - the glider opens with vanilla's glide start;
  - only a player's airbending opens the sanctuary doors from outside;
  - Hama bloodbends without the full moon and stays on Peaceful;
  - the evil meter has no HUD;
  - the Spirit World forbids using items on blocks;
  - the soldiers' extra fire-lands spawn weight is off by default;
  - Earth 3 is pillar or bridge depending on the look;
  - Frost Barrage is not given to NPCs.
- **Edition-specific**: a world moved to classic lite loses what it leaves out (1.3); the respawn-point rescue needs a
  save written by a round 30 jar or later. Use one jar per world and server.
- `gen_editions.py` follows names written out in code and data: a sound, lang key or texture name put together while
  the game runs is not seen (the jar check still catches the left-out parts' own names).

---

## 12. Where to look next

- **`NOTES.md`**:
  - §4.x: per-round systems, with more detail than here;
  - §5: recipes;
  - appendix A: abilities;
  - appendix B: animation files and their motions;
  - appendix C: sound cues;
  - appendix D: every config default with its comment;
  - appendix E: registries and payloads;
  - appendix F: tools;
  - appendix G: every class.

  Skip what section 1.3 lists as left out.
- **`PLAN.md`** §18: decisions 1–139. Those about the left-out features are 126–132 in part, 135 in part, 137 and 138.
- **`PROGRESS.md`** and **`TESTING.md`**: per round, what was done and what to check in game.
- **`README.md`**: the player's manual. Its sections on the Koizilla, the spirit wilds, the element entrances and the
  trials do not apply to classic lite.
- **`CLAUDE.md`**: the rules and the full trap list. It is loaded automatically into every session; this file is
  not, so CLAUDE.md points here.
