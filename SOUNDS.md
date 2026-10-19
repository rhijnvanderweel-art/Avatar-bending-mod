# Sounds

Every sound of the mod: its id, what triggers it, volume and pitch, and where it comes from.

- **Source "vanilla"**: the sound event points at one or more vanilla `.ogg` files with its own pitch/volume (defined in `assets/avatarbending/sounds.json`).
- **Source "synth"**: a placeholder made by `tools/gen_sounds.py` (also listed in `ASSETS_TODO.md`).
- **Cue**: several sound events played together or in sequence (`data/avatarbending/sound_cue/*.json`), used by abilities.
- **Status**: every sound stays **implemented, not heard** until you confirm it in-game. I cannot hear the result.

Volume is the base volume before the `client.masterVolume` config multiplier. Pitch shows base ± random jitter.

## UI and system

| Id | Trigger | Volume | Pitch | Source | Status |
|---|---|---|---|---|---|
| `avatarbending:ui.click` (file `sounds/ui/click.ogg`) | button / node click | 0.6 | 1.0 ± 0.05 | synth | file generated, registered in phase 2, not heard |
| `avatarbending:ui.hover` (file `sounds/ui/hover.ogg`) | mouse over a button/tab/node | 0.35 | 1.0 ± 0.05 | synth | file generated, registered in phase 2, not heard |

## Spirit World

| Id | Trigger | Volume | Pitch | Source | Status |
|---|---|---|---|---|---|
| `avatarbending:dialogue.blip` (file `sounds/dialogue/blip.ogg`) | each letter in the spirit dialogue (Tui pitch 0.75, La pitch 1.35, ± 0.06 per letter) | 0.5 | per speaker | synth | file generated, registered in phase 11, not heard |

## Abilities

Added per element phase (4: air, 5: fire, 6: earth, 7: water).
