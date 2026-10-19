# In-game testing checklist

One section per phase. Each has what to check alone, a **2 players** part (LAN or a local dedicated server) and, once there are animations, an **Animation review** part.

How to get a test build: open the repository's **Actions** tab on GitHub, open the latest green "build" run for the branch, download the `avatarbending-jar` artifact, and put the jar (not the `-sources` one) in your `mods` folder next to Fabric API `0.164.0+26.3` for Minecraft 26.3 with Fabric Loader 0.19.5 or newer.

## Phase 1 — setup

Nothing gameplay-related yet. Optional smoke test:

- [ ] The game starts with the mod installed; the mod list shows "Avatar Bending" with its icon.
- [ ] The log contains `Avatar Bending initializing` (and `Avatar Bending client initializing` on the client).

**2 players**

- [ ] A second player with the same mods can join a LAN world (or a dedicated server with the mod) without errors.

## Phase 2 — core systems

Use a creative world with cheats on.

- [ ] On first join the chat says "Press G to choose your element". `G` opens the element screen; hovering a button shows the description; choosing plays a chime and closes the screen. Pressing `G` again only shows "You are already a bender of ...".
- [ ] Advancement screen (L): a "Bending" tab with a dark tiled background and the root "Choose Your Path" earned after choosing; each earned achievement shows its own pixel icon, the vanilla toast, and plays the extra Bending fanfare.
- [ ] `/element @s fire` a few times: occasionally (10%) "True Blue" pops (hidden until earned). `/bending debug bluefire true` forces it.
- [ ] `R` toggles fighting mode: whoosh sound, the HUD switches to 7 ability slots at the bottom, a stamina bar above them, the normal hotbar vertical on the left, and your arms do a short "guard" gesture (F5 to see it). "Fighting Stance" is earned. `R` again: falling whoosh, arms shake loose, normal hotbar back.
- [ ] In fighting mode: keys 1-7 and the mouse wheel move the slot highlight (tick sound); the held item does not change; Alt + wheel changes the held item. Eating food and blocking with a shield still work.
- [ ] `/bending debug xp add 300`: "Ability unlocked!" toasts with the sparkle sound for every ability whose threshold you passed; `K` prints exp, next threshold and unlocked abilities. With enough exp "Apprentice" and later "Elemental Master" (`/bending debug unlockall`).
- [ ] Avatar: `/element @s avatar` ("Four in One"); `/bending debug xp add 500` shows "Avatar slot available" toasts. (Choosing slots needs the skill tree, phase 3.)
- [ ] Clicking a slot whose ability is not implemented yet shows "... is not implemented yet" with a short buzz (expected until phase 4+).
- [ ] `/effect give @s avatarbending:burn_out 5`: deep drone + fizz when it starts, airy sparkle when it ends (also heard by a second player). `/gamerule avatarbending:do_burn_out false` turns the blocking off.
- [ ] `/bending debug sound ui.unlock` (tab completion lists every sound and cue) plays the sound. `/bending debug animtest common/stance_enter` loops the guard gesture; `/bending debug animtest stop` stops it. `/bending debug slowmo 0.25` slows everything; `/bending debug slowmo off` restores.
- [ ] Earth bender: stand inside sand/gravel (e.g. drop sand on yourself): no suffocation damage.
- [ ] Relog: element, exp, unlocks, layout, fighting mode and stamina are kept. Die and respawn: the same.
- [ ] `config/avatarbending.json` exists and is readable; change `stamina.max` and run `/bending debug config reload`.

**2 players** (LAN or dedicated server)

- [ ] Both players pick different elements; each sees only their own HUD and progress.
- [ ] When player A toggles fighting mode, player B sees A's guard / relax gesture. B does not hear A's UI sounds.
- [ ] Burn-out start/end sounds of A are heard by B when nearby.
- [ ] A joins while B is mid-animation (e.g. animtest loop): A sees the animation running.

**Animation review**

- `common/stance_enter`: third person front, side and back (F5 twice for front). Fists should come up into a guard by tick 5 with a small overshoot, hold, then sink back halfway; no arm should pass through the body. Watch it while walking, sprinting and sneaking: legs keep walking normally, only arms/torso animate. First person: right arm lifts slightly.
- `common/stance_exit`: arms flick outward and settle, a small head nod; nothing should stay frozen afterwards.
- Use `/bending debug slowmo 0.25` + `/bending debug animtest common/stance_enter` to review frame by frame. Edit `data/avatarbending/bending_animation/common/*.json` in a datapack and `/reload` to tune.

