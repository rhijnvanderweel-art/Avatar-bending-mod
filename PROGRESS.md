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
