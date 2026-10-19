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


## Phase 3 — UI

Creative world with cheats, then once in survival for the hearts/food layout. Try GUI scale 2, 3 and 4 (Options > Video) for every screen.

- [ ] New world: `G` opens the element screen: five cards with symbols. Hovering a card blips and shows its description; clicking lifts it with a colored glow; the bottom button then reads "Become an Airbender" etc. Choosing chimes and closes. Esc closes without choosing.
- [ ] `R`: the ability bar replaces the hotbar, the element medallion sits left of it, the normal hotbar is vertical on the left (offhand slot under it when holding something). Slot 1 shows two symbols (tap big, hold small). Keys 1-7 / wheel move the bronze corner brackets.
- [ ] Stamina: segmented bar right above the slots in your element color, number in the little tab between hearts and food (survival). XP bar and level are hidden while fighting and back after `R`. `/bending debug stamina refill` and `/effect` tests later in phase 4 show the pale drain and the red pulse when low.
- [ ] `/bending debug xp add 300` as an airbender: unlock toasts show the ability symbol; new abilities appear in slots 2-7 automatically.
- [ ] `K` opens the skill tree (whoosh), tabs switch with a page sound, Esc / K closes (closing sound). Header shows the element, tagline and exp bar ("Bending exp: 300 / 420").
- [ ] Skill tree, single element: passive, then abilities 1-9 in a line with connectors lit up to the last unlocked; the next one pulses; locked ones show a lock and their exp. Clicking a node opens the bottom panel (big symbol, name, tags, explanation, status line); the X, a click outside or Esc closes it.
- [ ] Avatar: `/element @s avatar`, `/bending debug xp add 2500`. The tree shows Avatar State on the left and 7 columns. Click Water in column 1, then "Learn": the node turns colored, the other three grey out, column 2 starts pulsing. Pick slots 2-7 the same way; the hotbar fills.
- [ ] Fighting hotbar tab: click an ability to add or remove it (check mark), drag between slots to swap, drag a slot out to empty it, right click a slot to empty it. Changes show in the HUD at once and survive a relog.
- [ ] Keys tab: rebind slot 1 to `Z`, press `Z` in fighting mode: slot 1 selects. Bind two slots to the same key: red underline + tooltip. Bind one to `W`: yellow underline, tooltip "Also used by: Walk Forwards". Backspace resets one, "Reset all" resets everything.
- [ ] Settings tab: move the volume slider (the click on release plays at the new volume), toggle key labels / cooldown seconds and watch the HUD. Options > Music & Sounds has an "Avatar Bending: 100%" slider; it changes the same value. `config/avatarbending.json` updates a moment later.
- [ ] Fire with blue fire (`/bending debug bluefire true`): the selection frame and stamina bar turn blue.

**2 players**

- [ ] Two players with different elements each see only their own HUD, tree and keys; rebinding keys on one does not change the other.
- [ ] Player B's volume slider does not change what player A hears (each client has its own config).
- [ ] Player A's fighting stance animation (phase 2) still plays for B while A has screens open.

**Animation review**

- No new animations in this phase.
