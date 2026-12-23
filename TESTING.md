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

## Phase 4 — Air (CHECKPOINT)

Setup: creative world with cheats, `/element @s air`, `/bending debug unlockall`, `R`. For survival checks use `/gamemode survival` (hearts, fall damage). Spawn targets with `/summon zombie ~ ~ ~5 {NoAI:1b}` (and a zombie in armor: `/summon zombie ~ ~ ~5 {NoAI:1b,equipment:{chest:{id:"netherite_chestplate"}}}`). Abilities sit in slots 2-7 by default; Sky Tempest or Tailwind may need moving there in the Fighting hotbar tab (`K`) because Air has 7 abilities for 6 slots.

- [ ] **Light Step** (passive): jump off a 10-block tower in survival: you take about 3/10 of the usual damage and hear a soft cushion of air. A fire bender (`/element @s fire`) takes full damage from the same height.
- [ ] **Gust** (slot 1, tap right click, empty hand): the right palm thrusts forward and a puffy wave of air flies out at the release frame; it hurts and pushes back the zombie, the armored zombie just as far ("Armor Is Optional" pops on the first armored hit), also when the target stands in water. With an item that has no use (a sword) in hand: "Gust needs an empty hand." + buzz.
- [ ] **Vortex Beam** (slot 1, hold right click, empty hand): both hands reach forward, a swirling particle beam flows towards you, nearby mobs and dropped items get dragged to about 2.5 blocks in front of you; turn around while holding and they swing along. Stamina drains while held; release (or running dry) ends it with hands pulling in and a falling puff.
- [ ] **Air Scooter** (toggle): only works standing on the ground ("Stand on solid ground ..."). A small spinning ball of air under your feet, knees tucked, arms out; much faster, higher jumps, rolls up single blocks, dust kicks up from the ground; whirring loop sound. No fall damage while riding (and just after). Ends when toggled again, after 20 s, when you take damage, or on sneak + jump. Ride 200 blocks in total → "Wind at Your Back".
- [ ] **Gale Slash** (charge): hold right click: the hand draws back across the chest, rising "gathering" sound; the charge meter fills in the slot. Release: a flat sweeping cut sends a crescent blade of air; a short tap gives a small slow blade, a full charge a wide fast one. The blade cuts through several mobs in a line and stops at walls.
- [ ] **Stomp Burst** (charge, on the ground): the right knee lifts high while charging; release slams the foot down: shock ring + dust of the block below, everything around is blasted away (bigger radius and damage with longer charge).
- [ ] **Twister** (tap): arms circle overhead, a tornado (particle funnel + roaring loop) forms 5 blocks ahead and drifts the way you faced. Mobs are pulled in, spin up and take damage each second; after about 6-7 s inside they are no longer held. Walk into your own twister: you are launched high and land without fall damage. A second airbender is not pulled.
- [ ] **Wind Sphere** (toggle): arms rise and open, a shell of swirling air forms around you (soft hum). Arrows from a skeleton bounce off, zombies cannot walk in, hits make the shell shrink with a muffled thud until it bursts. Underwater you keep full air. Lava bursts it at once. Sneak to dismiss. Sneak + right click while looking at another mob or player (within 7 blocks): the sphere forms around them instead; a player inside can sneak to pop it.
- [ ] **Sky Tempest** (tap, on the ground): quick crouch, then you shoot about 14 blocks up, hang there (you cannot move), arms spread, and fire alternating left/right air slices (horizontal, vertical, diagonal) wherever you look for 5 s. Afterwards you fall with no fall damage. Double-jumping to stop flying ends it early. In survival you can not keep flying afterwards.
- [ ] **Tailwind** (tap): arms sweep forward; wind streaks blow the way you faced for 20 s. Others walking with the wind are much faster, against it much slower, you are not affected.
- [ ] HUD: cooldown curtains with seconds count down after each use; toggles (Scooter, Sphere) glow in their slot while active; the charge meter fills for Gale Slash and Stomp Burst; stamina drops and regenerates.
- [ ] Exp: using abilities raises bending exp (`K`); hits add a bonus; spamming the same ability gives less.
- [ ] `/bending debug animtest air.gust` (and every other air id: tab completion lists them) loops the real ability with effects and sounds but without damage, cost or cooldown; holds and charges release by themselves, toggles switch off by themselves. `/bending debug animtest stop` ends it.

**2 players**

- [ ] Player B sees and hears every air ability of player A: gust trail and impact puff, the vortex beam and things being pulled, the scooter ball and its whirr under A, A's sphere shell, the twister funnel and roar, A hovering during Sky Tempest with the slices flying, the tailwind streaks.
- [ ] A hits B with Gust while B wears full netherite: same knockback as without armor, damage not reduced by armor.
- [ ] A gives B a Wind Sphere (sneak + right click looking at B): B sees the shell around themselves, can sneak to pop it, and B's arrows/hits from A are absorbed.
- [ ] B (not an airbender) walking with A's tailwind is fast, against it slow; A's twister pulls B but not A.
- [ ] B joins (or comes into view) while A rides the scooter / holds a sphere / hovers: B sees the ball / shell / hover pose right away.

**Animation review** (third person front `F5`×2, side, back; also as seen by player B; slow down with `/bending debug slowmo 0.25` + `animtest`)

- `air/gust`: wind-up (palm pulls back, body twists), thrust exactly when the wave leaves, follow-through, settle. Left arm counter-swings.
- `air/vortex_beam_start` → `_loop` → `_end`: hands come forward and keep circling slightly, body leans back as if pulling; on release the hands pull to the chest.
- `air/air_scooter_start` → `_loop` → `_end`: hop with knees tucked, arms out balancing with a gentle sway; walking legs must not show through. Gust/other abilities while riding should blend over the arms without snapping.
- `air/gale_slash_charge` → `_release`: hand held back across the chest (slight tremble), then a flat fast sweep to the other side.
- `air/stomp_burst_charge` → `_release`: knee high, arms up for balance, then a hard stamp with the body dropping forward.
- `air/twister`: arms circle up and around, pointing down-forward when the tornado appears.
- `air/wind_sphere_start` / `_give` / `_end`: arms overhead then open wide / both palms push towards the target / arms flick out to burst it.
- `air/sky_tempest_launch` → `_loop` (+ `_slice_r` / `_slice_l`) → `_end`: crouch, launch with arms up, spread hover pose with a slow bob; each slice a quick cut that returns to the spread pose.
- `air/tailwind`: arms sweep from behind to pointing forward together.
- First person: the right arm movement should be visible but small for every ability.

## Phase 4 re-review (playtest fixes)

- [ ] New world (or a player who has no element yet), press `G`: clicking a card picks it, clicking "Become a ... bender" confirms it (also `Enter`). Right click does nothing there.
- [ ] `K` opens the skill tree; tabs, nodes, the Fighting hotbar tab (drag abilities into slots, right click a slot to clear it) and the Settings tab volume slider (click and drag) all react to the left mouse button.
- [ ] **Air Scooter**: a solid, spinning ball of wind (several swirling layers) under your feet that rolls as you ride; visible in first person when you look down, and from F5 front/back. Puffs fly off it.
- [ ] **Gust**: a swirling ball of air flies out, not only puffs.
- [ ] **Gale Slash**: a visible crescent blade of air flies forward, wider with more charge.
- [ ] **Sky Tempest**: slices are crescent blades, tilted for the vertical/diagonal cuts.
- [ ] **Twister**: a funnel of spinning rings, narrow at the bottom and wide at the top, swaying; dust at the base.
- [ ] **Wind Sphere**: a large swirling shell around you (faint in first person, clear in F5 and for other players); on pop an expanding ring.
- [ ] **Vortex Beam**: spinning rings along your aim, wider further out, drifting towards you.
- [ ] **Stomp Burst**: a shockwave ring spreads over the ground with the dust.
- [ ] Particles: puffs curl and spin while fading; streaks are thin and fast. Effects look right at night and in caves (fully lit).
- [ ] Effect quality `low` (Settings tab): fewer particles, 3D shapes still drawn.

**2 players**

- [ ] Player B sees A's scooter ball, sphere shell, vortex rings, blades, twister and shockwaves exactly as A sees them in F5.

**Animation review**

- Unchanged since Phase 4; check that the scooter pose sits on top of the new ball (feet inside the top half of the ball).

## Phase 5 — Fire and lightning

Setup: creative world with cheats, `/element @s fire`, `/max @s` (all fire abilities + lightning), `R`. For survival checks `/gamerule mobGriefing true` (default) and `/gamerule doFireTick true`. Targets: `/summon zombie ~ ~ ~6 {NoAI:1b}`. Lightning lives in the sub-element hotbar: `↑` to switch to it, `←`/`→` for Lightning Strike / Redirect, `↓` back. For blue fire: `/bending debug bluefire true`.

- [ ] **Ember Skin**: walk into lava and fire, use flint and steel on yourself: no burning, no damage, a soft sizzle. A second fire bender's Fireball still hurts you but does not set you on fire.
- [ ] **Fireball** (slot 1, tap right click): punches alternate between fists, a fireball with a comet tail and glow flies out, the zombie burns ("Sparks Fly"). Spamming is limited to one every 1.5 s. At night the fireball lights up its surroundings as it flies.
- [ ] **Flame Stream** (slot 1, hold): both fists forward, a flowing cone of flames with embers and smoke and a roaring loop; mobs in it burn and take damage; blocks are not set alight; snow melts. Stops after 5 s or on release, then 10 s cooldown.
- [ ] **Crescent Kick**: a spinning kick, a horizontal crescent of fire flies forward at waist height, cuts a slot through dirt/stone/wood (not obsidian), lights wood; mobs in its path burn.
- [ ] **Flame Guard**: forearms cross and a ring of fire flares in front. Right then, a second fire bender's Fireball/Flame Stream/Fire Slam is swallowed completely (burst of flame, no damage, no burning). Lightning Strike still hits.
- [ ] **Rising Slash**: an upward arm slash, a tall (5 block) leaning wall of fire runs along the ground, leaving a thin, slightly crooked cut in the terrain (like a knife, no crater), cutting through a small wall in its way and lighting wood.
- [ ] **Fire Slam**: arms up with a fireball overhead, slammed down 3 blocks ahead: a big fireball blast, a ring of fire, a crater, scattered fires, mobs thrown back and burning.
- [ ] **Fire Daggers** (toggle): a blade of fire appears in each hand (also on your arm in first person), guard pose; left click: right slash, left slash, double thrust (3-hit combo, the finisher knocks back further); holding left keeps striking; targets burn. Toggle off: the blades go out with a flick.
- [ ] **Inferno Blast** (hold): feet plant wide, you cannot walk or jump, a much bigger cone of fire from both fists, blocks it hits catch fire.
- [ ] **Inferno Blast (Noon)**: `/time set 6000` (or `/bending debug noon force`): a longer wind-up (arms to the sky), then an enormous blast ~40 blocks long and ~20 wide that burns and carves the terrain over a second or two without freezing the game ("High Noon").
- [ ] **Lightning Strike** (sub slot 1, hold then release): hands circle, arcs crackle around the fingers; on release a jagged, forked bolt flickers to the target with a thunder crack; it goes straight through a Wind Sphere and a Flame Guard. Releasing very early only fizzles.
- [ ] **Redirect** (sub slot 2, tap): with a second player striking you with lightning, tap just before: the bolt is caught and goes where you look (back at them, or at a mob). Tapping with no lightning coming: you are stunned for 2 s (twitching, sparks, cannot bend).
- [ ] **Blue fire** (`/bending debug bluefire true`): every flame, ember, dagger, explosion and blast is blue; lightning is blue-violet. Fire blocks placed in the world stay normal fire.
- [ ] **Light**: in a dark cave every fire ability and lightning bolt lights up the area; afterwards no light blocks are left behind (check with a light block in hand to see them).
- [ ] **Griefing off**: `/gamerule mobGriefing false`: slashes, Fire Slam and Inferno Blast still hurt and burn mobs but do not change any block.
- [ ] Air feeds fire: set a zombie on fire, hit it with Gust: it keeps burning longer.
- [ ] `/bending debug animtest fire.fire_daggers` shows the toggle, three strikes and the toggle off; every other fire and lightning id loops too.

**2 players**

- [ ] Player B sees and hears every fire ability of player A: fireballs, flame cones, the kick crescent, the guard ring, the rising wall, the slam fireball and blast, the daggers in A's hands (and the strikes), Inferno Blast (and the noon blast), the lightning charge arcs and bolts, and the stun.
- [ ] B is a fire bender too: A's Fireball hurts B but does not set B on fire; B's Flame Guard blocks A's Fireball and Flame Stream.
- [ ] A strikes B with lightning while B taps Redirect: the bolt bounces back towards where B looks; B sees and hears the redirect.
- [ ] A with blue fire: B sees A's fire blue.
- [ ] B joins while A holds Fire Daggers / Inferno Blast: B sees the daggers / blast right away.

**Animation review** (third person front, side, back; also as seen by player B; slow down with `/bending debug slowmo 0.25` + `animtest`)

- `fire/fireball_r` / `fireball_l`: fist cocks back with a body twist, straight punch exactly when the fireball leaves, other hand pulls back; throws alternate.
- `fire/flame_stream_start` → `_loop` → `_end`: fists chamber at the hips then drive forward; in the loop they shake with the recoil; at the end they pull back with a shake-off.
- `fire/crescent_kick`: body coils, the right leg sweeps up and across in a wide arc, arms out for balance, clean recovery (no leg through the body).
- `fire/flame_guard`: forearms snap into an X in front of the chest, braced, then open.
- `fire/rising_slash`: dip with the arm low behind, whip up to high front exactly when the wall leaves.
- `fire/fire_slam`: arms rise overhead with the fireball, body arches back, hammers down with a lunge.
- `fire/fire_daggers_start` → `_loop` (+ `_combo_1/2/3`) → `_end`: flick out and up into a guard; strikes blend over the guard and return to it; the finisher is a two-handed thrust.
- `fire/inferno_blast_start` / `_noon_start` → `_loop` → `_end`: wide planted stance (legs apart), chamber at the hips (noon: arms to the sky first), both fists forward shaking, then straighten up.
- `lightning/lightning_strike_charge` → `_release`: hands trace circles, side stance, pointing fingers; the arm snaps straight on release.
- `lightning/redirect`: left fingers catch, the hands sweep down past the stomach, right arm shoots out.
- `lightning/stunned`: twitching torso, limp arms, head down, fading out over two seconds.
- First person: the right arm movement is visible but small for every ability; the fire dagger sits in the fist.

## Phase 6 — Earth

Setup: creative world with cheats, `/element @s earth`, `/max @s` (all earth abilities), `R`. `/gamerule mobGriefing true` (default) for the block checks. Targets: `/summon zombie ~ ~ ~6 {NoAI:1b}`; for Stone Armor / Stone Fists block tests: `/summon skeleton ~ ~ ~8` (it shoots you) or a second player.

- [ ] **Grounded**: stand where sand falls on you (or `/fill ~ ~1 ~ ~ ~2 ~ sand`): no suffocation damage.
- [ ] **Stone Wall** (slot 1, hold right click): palms push up and a 5x4 wall rises row by row in front, out of the ground's own material (dirt on grass, sandstone on sand). A skeleton's arrows, a second player's Fireball or Gust and a thrown boulder all stop at it; Lightning Strike goes through. Release: it crumbles top-down, nothing is left. You cannot mine the wall blocks (no drops).
- [ ] **Boulder Throw** (slot 1, tap right click): a stomp, the boulder bursts out of the ground and floats where you stood while you walk around. Left click while looking at it: it flies exactly where you look and smashes the zombie (knockback, rubble). Tapping again while it floats does nothing (one boulder only). Leave it 10 s: it sinks back into the ground with dust.
- [ ] **Rising Pillar** (hold): a 2x2 stone pillar rises under you while held, carrying you up; release stops it; the pillar stays. Jump off a cliff and use it mid-air: the pillar starts at the ground below and catches you. Hold long enough for more than 100 blocks: "Skyscraper". It stops at 200 above where it started.
- [ ] **Stone Armor** (toggle): rock climbs up your body, only an eye slit is open; you are very slow; zombie hits and arrows hurt much less (about a third); after enough hits the armour looks cracked and finally shatters with rubble. Toggle off: it falls off. 45 s cooldown afterwards.
- [ ] **Stone Fists** (toggle): stone gauntlets on both hands (also on your arm in first person), boxer's guard. Left click: right hook, left hook, uppercut (the third lifts the zombie). Hold left click: fists up in front of the face; hits from the front hurt much less while stamina drains. Toggle off: rocks fall from the arms to the ground.
- [ ] **Dust Veil** (toggle): a stomp and a sweep, a big dust cloud rises around you. You see the cloud but every creature/player inside has an outline. Toggle off: the cloud is pulled apart and thins out. 60 s cooldown.
- [ ] **Sky Crash** (tap): arms up, then pull down; a ring of dust appears where you look; a huge boulder falls out of the sky onto it: the zombie under it takes heavy damage, mobs around are thrown back, dust rings, rubble and a crater.
- [ ] **Earth Wave** (toggle): the ground heaves and you ride a rolling wave of rocks, much faster, up 1-block steps; running into the zombie throws it far and hurts it. Ride into a lake: the wave collapses. Starting it while in water fails with a message.
- [ ] **Griefing off**: `/gamerule mobGriefing false`: Sky Crash and Boulder Throw still hurt but break no blocks; Rising Pillar crumbles away after release instead of staying; Stone Wall still works (it is temporary).
- [ ] **Leftovers**: raise a Stone Wall and quit the world while holding it; reload: no wall blocks left. (Optional: kill the game process while holding it; on the next start the blocks are gone too.)
- [ ] `/bending debug animtest earth.stone_fists` shows the toggle, three strikes and the toggle off; every other earth id loops too.

**2 players**

- [ ] Player B sees and hears every earth ability of player A: the wall rising and crumbling, the floating and flying boulder, the pillar, the stone armour and gauntlets on A (they also crack and fall off for B), the dust cloud, the Sky Crash target ring and falling boulder, A riding the earth wave.
- [ ] **Dust Veil**: B walks into A's cloud: B sees only about 3 blocks (thick dust), A's and B's name tags are gone for B; A sees B outlined through the dust (B does not see an outline on anyone). B leaves the cloud: normal view again.
- [ ] B attacks A while A wears Stone Armor: much less damage; B's bending is reduced too. B attacks A from the front while A blocks with Stone Fists: much less damage; from behind: full damage.
- [ ] B (air bender) holds Wind Sphere; A throws a boulder at B: the sphere shrinks twice as fast as from other attacks.
- [ ] B joins while A wears Stone Armor / Stone Fists or rides the wave: B sees it right away.

**Animation review** (third person front, side, back; also as seen by player B; slow down with `/bending debug slowmo 0.25` + `animtest`)

- `earth/stone_wall_start` → `_loop` → `_end`: short crouch, both palms drive up and forward as the wall rises; held palms push with a slight strain; on release the hands drop palms-down.
- `earth/boulder_raise`: the right knee lifts and stomps exactly when the boulder bursts up, then both hands lift palms-up.
- `earth/boulder_throw`: a hard straight push of the right palm, body driving forward, left hand back.
- `earth/rising_pillar_start` → `_loop` → `_end`: deep crouch, palms down, fists drive up overhead; held: fists up, legs braced with a strained shake; end: fists come down.
- `earth/stone_armor_on` / `_off`: stomp, arms sweep up along the body as the rock climbs; off: arms flung out, shaking the rock off.
- `earth/stone_fists_on` → `_loop` (+ `_combo_1/2/3`, `_block`) → `_off`: fists punch down to the ground and come up into a boxer's guard; hooks alternate with the body turning; the uppercut dips first; block raises both forearms in front of the face; off: arms drop and shake.
- `earth/dust_veil_on` / `_off`: a stomp and a wide circular sweep of both arms; off: hands come together and tear apart to the sides.
- `earth/sky_crash`: arms reach to the sky, body arches back, then the arms pull down hard with a crouch exactly when the boulder is called.
- `earth/earth_wave_start` → `_loop` → `_end`: a stamp into a surfer's stance (side-on, knees bent, arms out), bobbing with the wave, a hop off at the end.
- First person: the right arm movement is visible but small for every ability; the stone gauntlet sits on the fist.

## Phase 7 — Water, full moon and bloodbending (CHECKPOINT)

Setup: creative world with cheats, stand next to a lake or the sea (at least 64 connected water blocks; a river works too). `/element @s water`, `/max @s` (all water abilities and, for now, bloodbending), `R`. Targets: `/summon zombie ~ ~ ~6 {NoAI:1b}`; for the shield: `/summon skeleton ~ ~ ~8` (it shoots you) or a second player. Full moon: `/bending debug moon force` (`/bending debug moon auto` back to the real moon). Bloodbending lives in the sub-element hotbar: `↑` to switch to it, `←`/`→` for Puppet Master / Disarm, `↓` back. Several checks need the target to be Wet first: hit it with the Water Whip.

- [ ] **Water Bond**: walk 20 blocks away from any water in a plains biome: most water abilities fail with "No water in reach.". Stand behind a wall from the lake: they fail too. `/weather rain` or go to a snowy/taiga biome: they work without a lake.
- [ ] **Water Spout** (in fighting mode, double jump while swimming in the lake): a spinning water column lifts you 4 blocks above the surface; WASD steers it, much faster than swimming; you look like you are standing on it (not sitting). Other abilities (whip, barrage) work up there. Stand still for 5 s, sneak, or steer onto land: the column falls back into the water and you drop in. Try it in a 2x2 pool: it fails with "This water is too small …". Try it on land: "… needs a lake, river or the sea under you". No "flying is not enabled" kick.
- [ ] **Tide Shield** (slot 1, hold right click): water flows from the lake to your hands and a curved shield of water forms in front of you. Skeleton arrows stop at it (front only; from behind they hit), the zombie (with AI) cannot walk through it, a second player's Fireball or sword hit from the front does nothing to you and the shield hisses and steams on fire. Many hits: it looks worn and finally bursts with a splash. Release: it splashes down.
- [ ] **Water Whip** (toggle): water spirals up your right arm (also in first person). Left click: the lash flies out and hits the zombie at up to 7 blocks a moment later; the zombie drips water (Wet). While it is out, the other slots do nothing. Burning zombie (`/summon zombie ~ ~ ~6 {NoAI:1b,Fire:200s}`): the lash puts the fire out with steam. Toggle off: the water falls from your arm; the cooldown starts now.
- [ ] **Deep Freeze** (tap, looking at the Wet zombie): it freezes in a block of ice in the exact pose it had (arms out, mid-step); a zombie with AI stops walking and turning for 5 s, then thaws with ice shards. Not Wet: "The target must be soaked (Wet) to freeze it.". Looking at the lake surface: a patch of 7 around the spot turns to ice, but not where someone swims; after 15 s it turns back into water from the edge inwards. Player B holds Tide Shield facing you: the freeze hits the shield (it wears) and B is not frozen. "Chill Out" when you freeze something. A fire bender (player B) hitting the ice with fire melts it early.
- [ ] **Crashing Wave** (hold right click to charge, release): water gathers around you (it flashes at full charge); a wave rolls forward along the ground, short charge narrow and small, full charge 7 wide and taller. The zombie is swept along with it until it rolls out. Jump, then release: you ride on top of the wave. Wall in front (`/fill` a 3-high stone wall 8 blocks away): the wave rears up, smashes against it and collapses. A single tree trunk or a 2-block step in its path: it breaks there too (it climbs 1-block steps only). Off a cliff: it pours down and is gone after a moment. Over a campfire / fire blocks (`/fill ~ ~ ~ ~3 ~ ~3 fire` on netherrack): the fire is put out with steam.
- [ ] **Icefall** (tap): water rises from the lake to a spot 6 above and 5 ahead, a frost ring appears on the ground below, the water hangs and freezes into six spikes that smash down: the zombie on the ring takes damage, ice shards scatter, the spikes melt away. Without a lake in reach: "No water in reach.".
- [ ] **Frost Barrage** (toggle): seven ice spikes float around your chest and head, all pointing where you look while you turn. Right click: one spike flies where you look, fast (one per second at most); it sticks in the zombie or the ground and melts. Sneak + right click: the barrage is put away and the spikes that are left drop, lie on the ground and melt.
- [ ] **Full moon** (`/bending debug moon force`; "Moonlit" on the first full-moon ability):
  - [ ] Spout: running into the zombie hurts it every half second.
  - [ ] Shield: bigger, fire wears it no faster than other hits.
  - [ ] Whip: a whip on both arms, reach 14, the strikes alternate arms.
  - [ ] Deep Freeze: only the target needs to be Wet; summon three zombies next to each other, freeze one: all three are frozen together in one big block of ice. Hit one: the ice shatters and all three take double damage.
  - [ ] Crashing Wave: takes twice as long to charge; at full charge the wave is huge (12 wide), hurts every half second and only a big wall stops it; ride it and look left/right: it turns.
  - [ ] Icefall: one huge spike. Frost Barrage: three big spikes that also make the target Wet.
- [ ] **Puppet Master** (full moon, sub slot 1): look at the zombie with AI: red strings from your hands to it; for 8 s your WASD and jump walk it (forward = away from you in the direction you look) while you cannot move; it does not walk, turn or attack on its own. "Strings Attached". Afterwards bloodbending is burned out for 45 s. Without full moon (`/bending debug moon auto` in the day): "… only works under a full moon.". Nothing in front: "Look at someone …". Use it while swimming or flying in creative: you stay where you are (only jump lifts you a little). Use it while riding a Water Spout: the spout ends first. Frozen and controlled at once (B freezes the zombie you control): it stays frozen in the ice until the freeze ends, also when your control ends first.
- [ ] **Disarm** (full moon, sub slot 2): look at a zombie holding a sword (`/summon zombie ~ ~ ~4 {NoAI:1b,HandItems:[{id:"iron_sword",count:1},{}]}`; if that NBT format does not work, use player B): its hand jerks open and the sword drops in front of it. 20 s burn-out.
- [ ] **Held mobs**: freeze (or, at full moon, control) a piglin, a hoglin, a slime and a ghast (`/summon`, with AI): none of them attacks, shoots or hurts you by touch while held; afterwards they behave normally again.
- [ ] **Water against fire**: a second player's Fireball or Fire Slash that flies into Crashing Wave or Tide Shield goes out with a hiss of steam.
- [ ] **Leftovers**: freeze the lake surface with Deep Freeze and quit right away; reload: the lake is water again. Frozen while the server stops (on a server: B freezes A in mid-air, then stop the server): after the restart A can move and is not stuck flying.
- [ ] `/bending debug animtest water.frost_barrage` shows the barrage forming, two shots and putting it away; every other water id loops too; with `/bending debug moon force` the full-moon versions play; `animtest blood.puppet_master` / `blood.disarm` play the animation only (nobody is taken over or disarmed, also with a mob in front); animtest water abilities do not push anyone, put out fires or freeze water.

**2 players**

- [ ] Player B sees and hears every water ability of player A: the spout under A (A standing on it, the column moving smoothly), the shield, the whip sleeve and lashes, the frost ring and spikes of Icefall, the barrage around A's head pointing where A looks, the rolling wave with A riding it, the water streams from the lake to A's hands.
- [ ] **Freeze B**: A whips B (B drips water), then Deep Freeze on B: B sees themselves frozen in ice; B's keys and mouse do nothing (no walking, turning, jumping, attacking, using items, breaking blocks, bending) for 5 s (2.5 s if B is a fire bender); A sees B in the ice in the exact pose B had, also when B was in the air or sprinting; nobody is kicked. A third player who fire-bends at the ice melts it early.
- [ ] **Puppet Master on B** (full moon): B cannot move or turn; A's WASD walk B, B sees their own view move with it; B cannot attack, use items or bend; A sees red strings to B. After 8 s B can move again.
- [ ] **Disarm B**: B holds a sword; A disarms: B's hand drops the sword, B sees the arm jerk; A sees the same.
- [ ] B joins while A rides the spout, holds the shield, has the whip out or the barrage up, or while someone is frozen: B sees it right away.
- [ ] B (air bender) holds Wind Sphere; A's whip / barrage hit the sphere like other attacks.
- [ ] B holds Tide Shield facing A: A's Crashing Wave parts around B (B is not swept along, the shield wears down); A's Deep Freeze, Puppet Master and Disarm hit the shield instead of B. From behind B, all of them work.
- [ ] A's Crashing Wave sweeps B along: B's own screen really moves with the wave (not only on the first hit); A's shield pushes B back when B walks into it.

**Animation review** (third person front, side, back; also as seen by player B; slow down with `/bending debug slowmo 0.25` + `animtest`)

- `water/water_spout_start` → `_loop` → `_end`: arms sweep up from low at the sides as the column rises; held: arms out to the sides, balancing, knees slightly bent, a slow sway; end: arms drop as the column collapses.
- `water/tide_shield_start` → `_loop` → `_end`: both arms draw a big circle in front and push palms forward; held: palms forward, braced, the body slightly turned; end: arms drop down and out (the shield splashes).
- `water/water_whip_on` → `_loop` (+ `_strike_r`, `_strike_l`) → `_off`: the right hand circles up from the hip as the water climbs the arm; held: the arm loose at the side, the hand making small circles; strike: a cracking overhand lash with the body turning into it; full moon: the left arm strikes too; off: a flick that throws the water off.
- `water/deep_freeze`: both hands pull in to the chest and thrust out with fingers spread, a sharp stop (the "freeze" moment) when the target freezes.
- `water/crashing_wave_charge` → `_release`: a deep crouch with both arms gathering in wide circles (it builds while held); release: both arms push forward and up, the body rising out of the crouch.
- `water/icefall`: both arms lift slowly from low to overhead (the water rising), hold, then pull down hard together when the spikes drop.
- `water/frost_barrage_on` → `_loop` (+ `_fire_r`, `_fire_l`) → `_off`: hands circle up around the chest; held: hands ready at the chest; shots: a quick alternating palm thrust; off: hands open and drop (the spikes fall).
- `blood/puppet_master_start` → `_loop` → `_end`: hands come up with clawed, tense fingers; held: fingers twitching like pulling strings, the body hunched, slight trembling; end: the hands release and fall.
- `blood/disarm`: one clawed hand jerks sharply to the side.
- Frozen creatures: any walk cycle, swing and bending pose stop on the frame they froze in (also for player B).
- First person: the right arm movement is visible but small for every ability; the whip sleeve sits on the arm.

## Phase 7 playtest fixes

- [ ] New world: press `G`, pick an element, confirm; press `R` right away (without rejoining): fighting mode turns on and the ability bar shows that element's abilities.
- [ ] Open the skill tree (`G` again) and move an ability to another slot, change a key in the Keys tab: the bar and the keys update at once.

## Phase 7 playtest round 2

- [ ] **Water Spout**: in fighting mode, swim in a lake and double jump: a 6-block twisting water tornado lifts you; you stand in a swirl of water up to your waist, foam bands wind up the column, spray flies off the top. WASD steers it; moving, the lower column bends and trails behind you. No "flying is not enabled" kick.
- [ ] **Crashing Wave ride**: jump, then press and hold to charge (or charge, then jump and release right away): you stand on top of the wave and ride it until it rolls out.
- [ ] **Stone Fists** (third person, F5, front and side): the guard holds both stone fists up in front of the chin; left clicks: right cross (the body turns into it, the right shoulder comes forward with it), left hook (wide, then across at head height), uppercut (dip, then the fist rises overhead). Hold left click: forearms cross in front of the face. The arms stay attached to the shoulders through every twist.
- [ ] **Stone Fists** (first person): both stone fists are up in front of you; each click shows its own motion (straight punch, hook from the side, uppercut from low), the hit lands as the fist reaches forward.
- [ ] **Fire Daggers** (third and first person): a lighter guard with a blade on each forearm; right slash and left slash cut diagonally down across, the third strike pulls both blades back and lunges forward with both.
- [ ] **Earth Wave**: a big mound of earth bursts up under you and you ride on top of it (WASD steers): about 4 blocks wide, a crest of earth leaning over the front with rocks tumbling, earth spraying off the sides; on grass the top is green turf over brown earth, on sand it is sand-coloured. It climbs 1-block steps, stops at a 2-block wall, collapses at water. Sneak: you step off and it falls apart. Running it into a zombie throws the zombie far.
- [ ] **Full moon icons**: `/bending debug moon force` (as a water bender): within a second the water ability symbols in the hotbar and skill tree turn dark blue; `/bending debug moon auto` in the day: bright blue again.
- [ ] **Source reach**: stand about 20 blocks from a lake (in sight of it): water abilities work; 30 blocks away: "No water in reach."
- [ ] **2 players**: player B sees A's tornado spout, A riding the Crashing Wave and the Earth Wave mound, and A's new Stone Fists / Fire Daggers strikes with the arms attached to the shoulders.

## Phase 7 playtest round 3

- [ ] **Symbols**: `G` on a new world: the four cards show the official symbols (air golden spirals, red flame, blue water circle, green earth trapezoid), the avatar card all four. The HUD medallion and the skill tree show them too; the mod icon in the mod list has all four.
- [ ] **Element colours**: hover a card: a light hint of its colour over the whole screen; click it: the whole screen turns that colour (earth green, fire red, water blue, air golden); click another card: the colour blends over.
- [ ] **Air Scooter** (third person): you stand on top of the ball, arms out, swaying a little; rider and ball bounce together in small hops; the ball rolls the way you face.
- [ ] **Air Scooter** (first person): steer left/right and turn the mouse: the view banks into the turn, back to level when you ride straight; small bobs with the bounce. Nothing tilts when you are not on the scooter.
- [ ] **2 players**: B sees A standing on the ball and bouncing.

## Phase 8 — Avatar

Setup: creative world with cheats, survival mode for the trigger (`/gamemode survival`), `/element @s avatar`, `/max @s`, `R`. Something deadly: `/summon zombie ~ ~ ~3` with a netherite sword (or player B), or simply `/damage @s 100 minecraft:generic` (normal damage, so it triggers). `/bending debug avatarstate ready` resets the 5-day cooldown between tries.

- [ ] **Slots**: the skill tree's avatar tree: choose slot 1 = fire: slot 1 in the bar shows Fireball (tap) and Flame Stream (hold); fire abilities do 20% more damage than air ones of similar strength (zombie with `/data get entity @e[type=zombie,limit=1] Health` before/after); Ember Skin works (lava does not burn you), Light Step does not (fall damage is normal).
- [ ] **Advantages**: avatar with water main: full-moon variants work (`/bending debug moon force`). Fire main: Inferno Blast's noon variant at noon (`/bending debug noon force`). Air or earth main: neither (until the oasis / Fire Temple in phase 11).
- [ ] **Trigger**: in fighting mode, take a lethal blow (`/damage @s 100 minecraft:generic`): you do not die; health is full; "The Avatar State awakens!" over the hotbar; a light-blue flash on the screen; your character arches back with the arms flung out (F5); a sphere of light bursts out, a ring rolls over the ground, sparks and puffs of air, fire, water and dust fly outwards; nearby zombies are thrown back (no damage); "Glowing Eyes" achievement; the sound: a rising rush, a boom and a sung chord with a beacon/thunder layer.
- [ ] **Not in fighting mode** (`R` off): the same blow kills you. **Cooldown**: right after a state ends, another lethal blow kills you. `/kill @s` always kills you.
- [ ] **During the state**: F5: your eyes glow light blue (also at night / in a dark cave), four small orbs (wind ball, fireball, water drop, stone) circle you, a light-blue ring turns at your waist, sparks rise around you, a low hum. First person: the orbs circle low and wide (below your view), a faint blue glow pulses at the screen edges, a light-blue bar over the HUD medallion shrinks over 3 minutes.
- [ ] **Boosted bending**: during the state every ability's burst has light-blue sparks and a ring on top; fireballs, gusts, boulders and waves trail light-blue sparks; damage is higher (zombie health before/after, ×1.5 on top of the main-element bonus); stamina refills faster.
- [ ] **Harmful effects**: `/effect give @s poison 60` and set yourself on fire, then the lethal blow: the poison and the fire are gone.
- [ ] **End**: after 3 minutes (or `/bending debug avatarstate stop`): "The Avatar State fades.", a fall of sparks, the body sags forward and straightens, a fading chord; eyes, orbs, ring and edge glow are gone. No "cooldown ready" ding at that moment.
- [ ] **Relog** during the state: it is still on afterwards (eyes, orbs, timer) and ends on time.
- [ ] **Death during the state** (`/kill @s`): after respawn no glowing eyes, no orbs.
- [ ] **Element change** during the state (`/element @s fire`): it ends at once, without the fade show.
- [ ] **Medallion gem**: when the state is ready, a small light-blue gem pulses in the medallion's top-right corner; after a state it is gone. The skill tree's Avatar State node: "Avatar State: ready" / "active, 2:41 left" / "ready again in 4d 23h".
- [ ] `/bending debug avatarstate start` as an avatar: the state starts (no achievement, the cooldown is not used up); as a fire bender: "Only the avatar has an Avatar State".

**2 players**

- [ ] B sees A's Avatar State start (the arching animation, the light sphere, the ground ring, the sparks) and hears it; B standing within 7 blocks is thrown back, and B's screen flashes if B is close.
- [ ] B sees A's glowing eyes (also in the dark), the circling orbs, the ring and the sparks, and hears the hum near A; B joins the server while A is in the state: B sees it right away.
- [ ] B (water bender, full moon) tries Puppet Master or Disarm on A in the state: it does not take hold (as if a shield stopped it); B controls A with Puppet Master, then A takes a lethal blow: A enters the state and B's Puppet Master lets go.
- [ ] B freezes A (Deep Freeze), then A takes a lethal blow: the ice shatters and A can move.
- [ ] B hits A with fire bending in the state: A's own attacks back are visibly brighter (light-blue flares) and hurt more.

**Animation review** (third person front, side, back; also as seen by player B; slow down with `/bending debug slowmo 0.25` + `/bending debug animtest avatar/state_start`)

- `avatar/state_start`: for a moment the avatar curls in (head and body forward, arms crossing in front), then snaps back: the body arched, the head thrown back looking up, both arms flung out and up to the sides above shoulder height, the legs spread into a wide stance; holds that pose while the light rolls out, then settles back over about a second. First person: the right arm swings up and out.
- `avatar/state_end`: the head drops and the body sags forward, the arms hang a little in front, a breath, then the avatar straightens up.
- The eyes glow pulses slowly and follows the head (look up/down, turn); the orbs keep circling while you walk and fight.

## Phase 9 — Hostile benders

Setup: survival world (`/gamemode survival`) with cheats, normal difficulty. Spawn them with `/bending debug spawnnpc fire` (or air, water, earth, soldier) or the spawn eggs (creative menu, spawn eggs tab). Watch from a distance first; `/gamemode creative` makes them ignore you.

- [ ] **Looks**: each of the five has its own outfit (Air Nomad robes with the blue arrow, Water Tribe parka with white fur, Fire Nation red and black with gold, Earth Kingdom green and tan, soldier in red armour with a dark helmet and face mask); spawn several: different skin tones and hair. Names: "Air Bender", "Water Bender", "Fire Bender", "Earth Bender", "Fire Nation Soldier".
- [ ] **Noticing**: walk up to 20 blocks away: it shouts, takes a fighting stance (arms come up) and turns to you. In creative it does not react.
- [ ] **Fire Bender / Soldier**: throws fireballs from range (they lead you a bit when you run sideways), uses Flame Stream at 2–7 blocks, takes out fire daggers when you are close and slashes in combos (right, left, double thrust). Strafes from side to side while facing you. Every attack has the same effects and sounds as a player's.
- [ ] **Air Bender**: Gust from range, Vortex Beam pulls you in, Gale Slash after a short charge (standing still while charging).
- [ ] **Water Bender**: no lake needed. Crashing Wave after a charge; takes out the whip and lashes you (you drip water); shoot an arrow or a fireball at it: it raises a Tide Shield that stops it.
- [ ] **Earth Bender**: raises a boulder, stands still a moment, throws it at you; fights close with stone fists; throw a fireball / shoot an arrow at it: a Stone Wall rises (and goes away again, putting back the ground).
- [ ] **No spam**: after a few moves it waits (stamina and cooldowns, same numbers as players).
- [ ] **Limits**: at full moon (`/bending debug moon force`) the Water Bender's moves are the normal ones (no huge wave, one-arm whip); at noon the Fire Bender has no Inferno Blast; none of them uses bloodbending or lightning.
- [ ] **Hostile to players only**: spawn two of them next to a zombie, a villager and a cow: they never attack them or each other. Hit one with an arrow from a skeleton you made angry: it does not turn on the skeleton. Hit it yourself: it fights you.
- [ ] **Giving up**: hide behind a wall for 20 s: it gives up (drops the stance) and wanders again.
- [ ] **Death**: hurt and death sounds; it drops XP. "Duel" when you defeat the first one; defeat five within a minute: "Outnumbered" (`/bending debug spawnnpc` five times).
- [ ] **Spawning**: in a desert / badlands / savanna world area, stay a while (or `/tick sprint 6000`): fire benders and soldiers turn up now and then; river/beach/snowy biomes: water benders; mountains: earth (and air on the peaks); plains: air. Never on Peaceful (`/difficulty peaceful` removes them).
- [ ] **Relog**: an NPC keeps its skin after a reload of the world.

**2 players**

- [ ] B sees everything an NPC does exactly as A does: its animations, fireballs, daggers, whip, shield, wall, boulder, with the same sounds.
- [ ] Both players fight one NPC: it targets the one who notices it first, switches to the one who hits it.
- [ ] B joins while an NPC has its daggers / fists / whip out: B sees them right away.
- [ ] A Water Bender NPC freezes nobody (Deep Freeze is not in its list), but A can freeze it (whip it first) and B can see it frozen in its pose; A can bloodbend it at full moon.

**Animation review** (third person, front, side and back; `/bending debug slowmo 0.25`)

- NPC fighting stance when it notices you: arms come up into a guard, like a player pressing R.
- Every NPC move uses the player animation of that ability: check that the arms point where the attack goes (it turns its whole body and head to aim, so a fireball leaves its hand towards you, not to the side).
- While strafing sideways the legs walk sideways and the upper body stays turned to you; no snapping of the body between moves.
- Close combat: fire daggers and stone fists on both hands, combos play as for players.

## Phase 10 — Items

Setup: creative world with cheats. Items are in the creative menu (waterskin and wind staff: tools & utilities; scrolls: ingredients) or `/give @s avatarbending:waterskin` (`wind_staff`, `bloodbending_scroll`, `firebending_scroll`, `lightning_scroll`). Recipes: waterskin = bundle + lead + string (shapeless); wind staff = sticks, orange wool, feather (check the recipe book).

- [ ] **Waterskin icons**: an empty skin looks flat and wrinkled, a full one round with a blue drop at the neck.
- [ ] **Refill**: hold the empty waterskin, right-click lake water: the player bends down, a gurgle, the icon turns full. Right-click air: it goes into the chest slot (leather sound); F5: a strap across the chest and the bag at the left hip.
- [ ] **As a source**: `/element @s water`, `/max @s`, wear the full skin, stand 40 blocks from any water in a plains biome in clear weather. Tide Shield and Water Whip work again and again (the skin stays full); Icefall works once and empties it (gurgle, empty icon), then fails with "No water in reach." until you refill. Each time: the right hand reaches to the hip, the water comes out of the bag and flows to the hands. Next to a lake, the lake is used instead and the skin stays full. In the rain the rain is used. Crashing Wave never uses the skin.
- [ ] **Wind staff in hand**: in the hotbar a flat icon; in hand (first and third person) a 3D wooden staff with folded orange wings at the top, held upright.
- [ ] **Glide**: as an air bender (survival is fine), jump, then press jump again in the air: you glide like with elytra; the glider opens above your back (orange wings, red tips), arms up to it, a snap and rushing wind; streaks off the wing tips. Right click while gliding: a boost forward (1.5 s cooldown shown on the staff). Fireworks from the off hand boost too. Land: the glider is gone.
- [ ] **Not an air bender** (`/element @s fire`): jumping twice does nothing with the staff; right click: "Only air benders can use the wind staff.". With elytra on, a fire bender still glides normally. As the avatar: works.
- [ ] **Weapon mode**: air bender, fighting mode, staff in hand, slot 1, right click: a sweeping staff swing throws a long blade of air (zombie 20+ blocks away is hit and thrown back); the next swing sweeps the other way; fast repeats are limited by a short cooldown. Without the staff: Gust as before. With the staff, Gust's and Gale Slash's blades reach further and hit harder.
- [ ] **Bloodbending scroll**: as a fire bender: "I'm not fit for this technique."; with no element (fresh player): "You're confused what this scroll means."; water bender without everything unlocked (`/bending debug respec` / new water bender): "I'm not experienced enough …"; after `/bending debug unlockall`: "You feel your connection with water …", chime, the scroll is gone, the sub-element bar shows bloodbending, "Ancient Knowledge". Reading another one: "You already know bloodbending." (kept).
- [ ] **Firebending scroll**: as an avatar whose slot 7 is not Inferno Blast: "You're not fit for this."; an avatar with Inferno Blast in slot 7 (air main): "You feel the sun fueling you …", scroll used; at noon (`/bending debug noon force`) Inferno Blast is the noon version. An avatar who learned the moon at the oasis first (phase 11): "You already learned an extra advantage …".
- [ ] **Lightning scroll**: not a fire bender: "You're not supposed to learn this technique."; fire bender without everything: "Try again when you're stronger."; with everything: "Now even lightning will obey you.", "Lightning Obeys" and "Ancient Knowledge".

**2 players**

- [ ] B sees A's waterskin on A's body, A's hand going to the bag and the water coming from it.
- [ ] B sees A gliding with the open glider above A's back and the arms up, hears the wind near A; B sees A's boost puff and the staff slashes (the 3D staff in A's hand).
- [ ] B sees A reading a scroll (A holds it open, head bowed).

**Animation review** (third person, front, side and back; `/bending debug slowmo 0.25`)

- `water/waterskin_draw`: the right hand reaches across the belly to the left hip, the torso turns a little, the hand pulls up and swings forward with the water; the ability's own pose continues around it.
- `water/waterskin_fill`: the body and head bend forward, the right arm reaches down to the water and holds there, then straightens.
- `air/staff_slash_r` / `_l`: the staff arm starts pulled back to one side at shoulder height and sweeps flat across to the other side, the torso twisting with it; the blade leaves at the end of the sweep; arms stay attached to the shoulders.
- `air/staff_boost`: while gliding the staff arm sweeps down and back, then returns.
- `air/staff_glide`: lying in the glide pose, both arms reach up from the shoulders to the glider bar, slightly apart, swaying a little; the glider sits above the back between the hands.
- `common/read_scroll`: both hands hold the scroll open in front of the chest, head bowed, then lowered.


## Phase 11 — Structures and the Spirit World

Setup: creative world with cheats, a new world (structures only appear in newly generated chunks). Find structures with `/locate structure avatarbending:fire_temple` (also `northern_water_tribe`, `hamas_village`, `irohs_tea_camp`) and `/tp` there. Become the avatar with `/element @s avatar`; `/bending debug unlockall` gives every avatar choice (pick Fire 8 = Inferno Blast for slot 7 in the skill tree when testing the temple). `/bending debug noon force` makes it noon.

- [ ] **Fire Temple**: a black-and-red pagoda with three roofs at the foot of a volcano with a lava crater and lava channels; the path of black stone with braziers; inside, the red mat with a gold sun in the middle, braziers, lanterns, a gold sun on the back wall, a chest (blaze powder, fire charges, gold, iron, coal …). Fire Nation soldiers appear inside at night (survival).
- [ ] **Temple meditation**: avatar with Fire 8, standing on the mat, out of fighting mode: sneak and stay still: after 1 s you sit cross-legged (F5); a sun ring under the crosshair fills; embers rise around you. Without noon: "The temple waits for the sun at its highest. Come back at noon." With `/bending debug noon force`: after 20 s, a ring of flames, a gong, the firebending scroll pops up in front of you. Meditate again with the scroll in your bag: "The scroll is already here.". Read it: "You feel the sun fueling you …". Then meditating again: "The sun already fuels you.". Avatar without Fire 8 / another bender: only "The temple is quiet. Your mind is calm.".
- [ ] **Meditation pose**: moving, jumping, letting go of sneak, entering fighting mode (R) or being hit stands you up (soft breath). Sneaking at a ledge while looking down, or with a block in hand, does not sit you down.
- [ ] **Northern Water Tribe**: ice wall ring with a gate, canal with bridges, ice domes, the palace; inside, the oasis: white floor, a round green island with flowers and lanterns, the glowing pond, Tui (white) and La (black) circling opposite each other, tails swinging.
- [ ] **Oasis is sacred**: in survival, the oasis stone, grass, water and the meditation mat cannot be broken; a bucket does not pick up the oasis water; TNT next to it leaves it; a piston does not move it; water bending (as a water bender, away from rain and snow) does not use the pond as a source. Hitting, shooting, burning or `/kill`ing Tui or La does nothing; right click: "Tui, the moon, circles La without end.".
- [ ] **Moon blessing**: avatar without an extra advantage (water-main avatars already have the moon): stand still and look at the pond for 30 s: a moon ring fills; then moonlight falls, a silvery chord, the chat line "Your connection with the moon feels stronger as ever. You'll be at your strongest if there's full moon.". Moving or looking away resets the ring. An avatar who read the firebending scroll first: "You already learned an extra advantage. The avatar can only learn one.". After learning the moon, reading a firebending scroll gives the same refusal.
- [ ] **Mini-game**: avatar meditating on the oasis island for 10 s: the veil calls (rising shimmer) and the timing bar opens; you stay seated. Space when the beam is inside the glow: a bell and a moon fills; three in a row: chord, "The veil parts…", and you cross over. Miss: dull tone, "Your focus breaks.", the screen closes, "The connection slips away. Meditate again to try once more."; meditating again within 10 s: "Your spirit is restless …". Esc counts as a miss. A non-avatar meditating there: "The oasis is peaceful …".
- [ ] **Spirit World**: the screen washes white-blue; you stand on a floating island in a pale glowing haze facing the pond; the spirit Tui and La glow, see-through, with a halo and a light trail; a soft choir loop and far chimes; motes drift. "Beyond the Veil".
- [ ] **Safety**: jump off the island: you are caught and put back ("The spirits catch you …"), no fall damage. Try to break or place a block (survival): nothing happens; a water bucket does nothing. Log out on the island and log back in: you are back at the oasis. Die there (`/kill @s`): you respawn at your normal spawn point.
- [ ] **Leaving**: meditate 10 s anywhere on the island (moon ring, "Waking up"): you wake up at the oasis where you meditated. `/bending debug spiritworld enter` / `leave` work from anywhere (leave returns to where you entered).
- [ ] **Dialogue**: right click a spirit fish: the box at the bottom, portrait and name, letters appearing one by one with blips (Tui lower, La higher), the two take turns starting with the one you clicked; Space skips to the end of a line, then the next; options hover/click sounds.
  - With the moon (or the sun) learned: the offer names "the moon's blessing" (or "the sun's fire"); Accept → "Yes, make the trade" → pulse, choir, red threads, "It is done …"; the sub-element bar now has bloodbending (usable at full moon: `/bending debug moon force`); the moon advantage is gone for good (look at the oasis again: "You gave your extra advantage to the spirits. It does not come back."); a water-main avatar keeps their own moon; "A Fair Trade".
  - Without an extra advantage: "You come with empty hands …", no trade option.
  - Already a bloodbender: "The water inside living things already answers you." Not the avatar (`/element @s water`, then `/bending debug spiritworld enter`): "You are not the Avatar …".
- [ ] **Hama's village**: four houses around a well, Hama's dark house up the terrace with cobwebs and candles; her chest always holds the bloodbending scroll.
- [ ] **Iroh's tea camp**: tent, tea table with teapot, fire with a kettle; the chest has the lightning scroll about 3 times in 10 (check a few camps).
- [ ] **Grand Tour**: the achievement shows 0/4 and fills as you enter each of the four structures.

**2 players**

- [ ] B sees A sit down cross-legged and stand up again, and the motes around A at the temple and the oasis.
- [ ] B sees Tui and La circling at the same place as A sees them (same moment of the circle).
- [ ] When A crosses into the Spirit World, B (near A at the oasis) sees the column of light and hears the crossing; A disappears. B can follow (B must be an avatar and play the mini-game, or use the debug command) and then sees A on the island.
- [ ] B sees the red threads of A's trade from next to A.
- [ ] A in the Spirit World logging out and in: comes back at the oasis, B sees A appear there.

**Animation review** (third person, front, side and back; `/bending debug slowmo 0.25`)

- `common/meditate`: the body sinks into a seated pose with the hips just above the ground (no crouch lean, the back straight), legs pointing forward and crossing in front, both forearms reaching forward and in so the hands meet in the lap; a slow breath every 4 s (the body and arms rise and fall a little); the head follows the view. Blends in over half a second from the sneak pose and back out when standing up.
- Tui and La: the body sways a little, the tail and tail fin swing behind it in a wave, the side fins flap gently, the fish rolls a little as it turns along the circle; the spirit fish glow and the halo pulses slowly.

## Phase 12 — Review fixes, balance and polish

Setup: creative world with cheats unless a step says survival. Most steps re-check a fix from the Phase 12 review; the phase entry in PROGRESS.md explains each one.

- [ ] **Charge without stamina**: start charging Gale Slash with a little more stamina than its minimum, turn on Air Scooter and let its upkeep drain you while you keep charging; release: the charge fizzles (no blade), no free attack.
- [ ] **Spectators**: in fighting mode with Stone Fists out, `/gamemode spectator`: the fists end, the number keys 1–9 open the spectator menu again, nothing bends.
- [ ] **Instant-use items in fighting mode** (survival): with an ender pearl, a splash potion, a snowball, a fishing rod, a water bucket, flint and steel and a spawn egg in hand, right click throws, casts, pours, lights and spawns as normal instead of bending. Food, bow and shield still work; an empty hand or a stick bends.
- [ ] **Rebound slots**: in the skill tree's keys tab bind the slots to Z, X, C …; in fighting mode the number keys switch the held item again.
- [ ] **Avatar extra advantage**: a new avatar (`/element @s avatar`) looks at the oasis for 30 s before choosing slot 1: "The moon is silent. Choose your main element first." After choosing a main element: the moon is learned. Trade it to Tui and La; then look at the oasis again: "You gave your extra advantage to the spirits. It does not come back."; a firebending scroll says the same. With Fire 8 chosen and the moon learned, meditating at the temple at noon: "The flames stay low. You already learned an extra advantage." (no scroll).
- [ ] **One scroll a day**: avatar with Fire 8 and no extra advantage, noon forced: meditate on the temple mat, get the scroll, put it in a chest, meditate again: "The temple gave you its scroll today. Come back another day."; after a game day (`/time add 24000`, noon forced again) a new one appears.
- [ ] **Temporary blocks** (survival, `mobGriefing` on): a Stone Wall cannot be mined (no cracks finish, nothing breaks). Blow a hole in it with TNT, place a block of your own in the hole, release the wall: your block stays.
- [ ] **Rising Pillar**: in a room 4 blocks high the pillar stops with two blocks of head room under the ceiling (you are never pushed into it). With `/gamerule mobGriefing false` rise 30 blocks and let go: the pillar crumbles under you and you land without damage.
- [ ] **Sky Crash in a cave** (or the Nether): the boulder falls from just under the ceiling and lands on the target ring.
- [ ] **Walls stop projectiles**: a villager (or B) right behind a one-block wall is not hit by Gust, Gale Slash, Fireball or Crescent Kick aimed at the wall; with `mobGriefing false` Crescent Kick stops at the first wall.
- [ ] **Own mount**: riding a horse, Gust, Gale Slash, Fire Slam, Flame Stream, Lightning Strike, Vortex Beam and Stomp Burst never hurt or push the horse.
- [ ] **Redirect**: tap Redirect and press R (fighting mode off) before the window ends: you are stunned anyway.
- [ ] **Tailwind across dimensions**: stand in your own Tailwind running with the wind (faster), go through a Nether portal: your speed is normal on the other side.
- [ ] **Wind Sphere**: airbender B has a sphere up; A gives B a sphere: B's own one ends (pop sound), A's protects B; when A's ends, B has no invisible sphere left.
- [ ] **Fire in the Nether**: Fireball at ice placed in the Nether: the ice is gone, no water appears.
- [ ] **Deep Freeze over a diver**: someone swimming 2 blocks under the surface: the surface above them stays open water.
- [ ] **Spirit World island** (survival): Fire Slam, Crescent Kick and Earth Wave change no blocks; flint and steel, an axe on a log, a hoe or a shovel on grass, a spawn egg on the ground do nothing.
- [ ] **Hostile benders**: a fire bender and an earth bender with their daggers / fists out walk up to you and strike (they no longer hover just out of reach). Hide behind a wall: they keep looking for you for about 20 s.
- [ ] **End exit**: in the Avatar State, enter the End's exit portal (after the credits): the Avatar State goes on, its timer under the medallion keeps counting.
- [ ] **Element change**: a firebender with the lightning bar selected gets `/element @s air`: the main bar is active and the air abilities work at once.
- [ ] **Logout on a wave**: log out while riding a Crashing Wave, log back in: you stand on the ground below, no fall damage.
- [ ] **Loop sounds**: set the Avatar Bending volume to 0, start a Twister, raise the volume while it runs: its roar is heard. Press F3+T during an Air Scooter ride: the scooter's sound comes back.
- [ ] **Balance feel**: Fire Daggers and Stone Fists combos swing at a steady rhythm, each swing seen to its end; a hostile fire bender's dagger strikes hurt a little less than a zombie on hard (2.4, the third strike 3.9), but bending ignores armour.

**2 players**

- [ ] A on a horse, B next to the horse: A's Gust and Fire Slam hit B, never the horse.
- [ ] B crouches right behind a one-block wall: A's Fireball and Gale Slash hit the wall, not B.
- [ ] A raises a Stone Wall: B cannot mine it.
- [ ] A and B both start Staff Slash at the same moment: each blade leans the way its own swing goes.
- [ ] B watches A chain Flame Stream (start, loop, end) and a Fire Daggers combo: the arms never drop to the walking pose in between.
- [ ] A freezes a creature mid-fireball (Deep Freeze): B sees it hold the throwing pose for the whole freeze, not snap back after a second.

**Animation review** (third person, front, side and back; `/bending debug slowmo 0.25`)

- Chains on one channel (any `*_start` → `*_loop` → `*_end`, every combo strike to the next): the new pose blends over the old one; bones only the old animation moved ease back to the walking pose as the new one comes in; nothing drops to the vanilla pose for a frame.
- Full-body after upper-body (e.g. Sky Tempest after Fireball) and back: the lower body eases in and out instead of snapping.
- A creature frozen mid-animation keeps that frame (arms, legs, head) for the whole freeze and takes up its normal pose when the ice breaks.
- Frost Barrage spikes circle smoothly around the bender even in an old world (`/time add` a few million ticks first), and turn with the bender without jumping.

## Requests round (after Phase 12)

Setup: creative world with cheats; `/element @s <element>` and `/bending debug unlockall`.

- [ ] **Water Spout forms**: double jump in a lake (fighting mode): a swirl opens on the water, then the column rises out of it in under a second with you on top and water spiralling up it; no popping in at full height. The column is calmer than before (fewer rings, two foam bands, a low cup), with spray at its foot.
- [ ] **Fire Daggers**: from the front, the side and behind (F5, or a second player), the guard holds both blades forward; each slash winds up, cuts across with the body turning into it and recovers; the finisher steps in with a double thrust; no arm passes through the body and the blades point the way the hands do.
- [ ] **Earth Wave**: ride it up a single block step and down one: it rolls over both; a two-block step still stops it.
- [ ] **Bloodbending burn-out**: after Puppet Master (full moon) you can bend again after about 10 s, after Disarm after about 5 s.
- [ ] **Earth 3, pillar**: look down and hold: the pillar rises as before. Jump off a cliff, look down and press it mid-air: a column forms at once under your feet from the ground below and you stand on it, then it rises while held. High over the void (`/tp ~ 300 ~` in the End, or far above the ground): a chunk of floating rock forms under you.
- [ ] **Earth 3, bridge**: look across a ravine at a point on the far side at eye level and press it: a flat 2-wide stone bridge starts forming right there and grows back to you at the level of the ground you stand on. Look at a point 6 blocks higher than your eyes: the bridge forms at that height and ends above your head. It stays (griefing on); with `/gamerule mobGriefing false` it crumbles after 10 s, starting at the far end, and whoever stands on it lands without damage.
- [ ] **Water next to you**: stand on the bank right next to a pond (also behind a slab, or with the water one block lower than the bank) and use Water Whip: it works.
- [ ] **Stone Wall push**: hold to raise the wall, left click: it slides 8 blocks forward, steps up and down single blocks, knocks back and hurts whoever is in its way (once each), and crumbles where it stops (also against a tree). Let go of the button and left click within about a second and a half: it is pushed too; later it crumbles as before.
- [ ] **Dust Veil**: the cloud is much bigger; inside, a second player sees about 2 blocks; a zombie or skeleton that was after you loses you when you are in the cloud and more than 2 blocks away, and finds you again when you step out; a hostile bender too.
- [ ] **Ability icons**: every icon in the hotbar, the skill tree and the unlock toast is a clear picture of what the ability does; abilities of one element are easy to tell apart; the full-moon water icons are the same pictures on the night-blue tile.
- [ ] **Fire Slam**: aimed over a cliff, the fireball flies on down and explodes where it lands, never in mid-air.
- [ ] **Flame Guard**: time it against a skeleton's arrow, a zombie's hit, a sword crit from a second player and a mace smash: you take nothing and the attacker takes that damage. Against a firebender's fireball and an airbender's Gust: blocked and reflected. Lightning Strike still hits you. Falling into lava during the guard still burns.
- [ ] **Icefall** smashes down about a second sooner than before.
- [ ] **Wet** from Water Whip lasts about 10 s (Deep Freeze can follow up for longer).

**2 players**

- [ ] B sees A's Water Spout rise out of the water with A on it, and the spray.
- [ ] B watches A's Fire Daggers combo from the side and from behind: it reads as clean slashes and a thrust.
- [ ] A pushes a Stone Wall into B: B is hit and pushed once, and sees the wall slide and crumble.
- [ ] A builds a bridge across a ravine; B walks across it too.
- [ ] B (inside A's Dust Veil) sees about 2 blocks; A sees B outlined.
- [ ] B hits A with a sword while A's Flame Guard is up: B takes the hit's damage, A takes none.

**Animation review** (third person, front, side and back; `/bending debug slowmo 0.25`)

- `fire/fire_daggers_*` (guard, start, end, three combo strikes): see the Fire Daggers step above; the guard and strikes should match the quality of Stone Fists.
- Water Spout forming: the swirl opens, the column grows from the water with the rider on top, no jump at the end of the rise.
- Stone Wall push uses `earth/boulder_throw` (a forward shove); the bridge uses `earth/stone_wall_start` and `earth/stone_wall_end` (both palms lift the stone, then lower).

## Requests round 2 (Hama, Iroh, structures)

Setup: creative world with cheats. `/locate structure avatarbending:<name>` finds each structure; `/place structure avatarbending:<name>` puts one where you stand (the ground there is reshaped the same way; on ground too steep for it the command fails, like in world generation).

- [ ] **Structures sit on the land**: find (or `/place`) each of the four on hilly ground. No big flat platform: every building stands at its own height with a short earth bank or a cut into the slope around it (about 6 blocks), paths and the ice wall run up and down with the hills, the volcano's flanks run into the ground. Nothing floats, no doorway is buried.
- [ ] **Water Tribe palace**: a grand tiered ice palace with a broad staircase, columns, arched windows and moon/wave ornaments; inside, the spirit oasis with Tui and La still works (look at it 30 s as an Avatar: moon advantage; meditate on it: the Spirit World).
- [ ] **Peaceful tribe benders**: six walk around the town and stay there; they do not attack you; right click one: a greeting in chat. Hit one: it and the tribe benders around fight back; after you run off they calm down. On Peaceful they stay.
- [ ] **Hama**: walk up to her house: she says a line in chat and attacks with water and bloodbending (also by day). Puppet Master drags you towards her, then she is briefly worn out. Below a third of her health she shouts; defeated, she drops **Hama's Key**.
- [ ] **Hama's chest**: right click without the key: the lock rattles and "It's locked". With the key: the lock opens (sound), the key is gone and the chest opens with the bloodbending scroll inside. In another village, break the locked chest instead: nothing drops.
- [ ] **Iroh, calm**: `/bending debug evil set 0`, right click Iroh: a dialogue box with his portrait; "Have a cup of tea": Regeneration for a few seconds and a word of advice. "Ask about lightning" as a fire bender who unlocked every fire ability but not lightning (`/element @s fire`, `/bending debug unlockall`; `/max` would teach lightning already): he gives the lightning scroll. Ask again (or a second player): he already gave it away. As a water bender: "fire does not answer you"; as a fire bender who is not a master: "come back".
- [ ] **Iroh, wary**: `/bending debug evil set 6`: he greets you warily and refuses the lightning scroll ("a troubled heart").
- [ ] **Iroh, evil**: `/bending debug evil set 12` (or kill a few villagers): he says a line and attacks with fire, Flame Guard and Lightning Strike. Defeated, he drops the lightning scroll if he still had it, nothing if he already gave it away.
- [ ] **Evil meter**: `/bending debug evil set 0`, kill a villager: `/bending debug evil` shows 3; wait a game day (`/time add 24000`): 2.
- [ ] **Sunbeam**: in the Fire Temple at noon (`/time set 6000`) a beam of warm light falls from the golden lenses in the ceiling onto the mat, with motes drifting in it and now and then a soft shimmer; it fades out an hour or so either side of noon and is weak in rain. From outside, the temple's top shows a golden ornament, not a hole.

**2 players**

- [ ] A talks to Iroh and gets the scroll; B then asks the same Iroh: he has none left.
- [ ] A attacks a tribe bender: the tribe goes after A, not B.
- [ ] Both see the sunbeam in the temple at noon.
- [ ] A fights Hama; B sees her bloodbend A (A is dragged towards her).

**Animation review**

- Hama and Iroh use the existing water, bloodbending, fire and lightning animations on the player model (Hama with slim arms); check their skins front, side and back.

## Requests round 3 (possession, bending-only loot, testing commands)

Setup: creative world with cheats, a water bender with bloodbending (`/element @s water`, `/max @s`, then get the bloodbending scroll from Hama's chest or `/give` it), `/bending debug moon force`, fighting mode on, Puppet Master on the sub bar. Switch to survival for the damage checks.

- [ ] **Testing commands**: `/bending creative nostamina true`: bend a lot, the stamina bar stays full. `/bending creative nocooldowns true`: abilities are ready again at once. Relog: both still on. `... false` switches them off.
- [ ] **Possess a zombie with armour and a sword**: your view drops to its eye height, its sword is in your hand, its armour is worn, nothing else. Look at yourself in third person (F5): you are the zombie, holding what you hold. Take off its helmet and drop it. Press Puppet Master again: you wake up in your own body where you stood, with your own things; the zombie walks on without a helmet and with whatever is in its hands.
- [ ] **Skeleton**: its bow and 16 arrows; shoot something; the skeleton's arms come up while you draw. A **stray**: slowness arrows; **bogged**: poison; **parched**: weakness.
- [ ] **Villager / wandering trader / piglin / pillager**: their own pockets show in your inventory (give a villager bread first, a piglin gold).
- [ ] **Baby zombie**: tiny view. **Iron golem**: tall view and 100 health.
- [ ] **Cow, Hama, a hostile bender**: "cannot take over that creature".
- [ ] **Your own body**: a mannequin with your skin and name stands where you were, in the bloodbending pose. Hit it from the possessed body: you lose (60 % of the) health when you wake up. Kill it: you wake up and die.
- [ ] **The body dies** (walk a zombie into lava): you wake up in your own body, the zombie dies.
- [ ] **Range and time**: walk the body more than 48 blocks from your own: it ends. Stand still: after 30 s it ends; the actionbar counts down. Then a 60 s cooldown and the burn-out.
- [ ] While possessing, other abilities fail ("You are in another body").
- [ ] **NPC loot**: kill a hostile bender with a sword: no exp, no drops. Kill one with bending: exp. Push one off a cliff with Gust: exp. Kill Hama with a sword: no key; with bending: the key. Iroh with a weapon: no scroll.

**2 players**

- [ ] A possesses B: A sees through B's eyes with B's hotbar, inventory, ender chest (open an ender chest), experience and health. B sees what A does from B's own eyes and cannot move, sneak out, open the spectator teleport menu or do anything. A third player C sees "B" (B's skin and name) walking around and A's mannequin standing still.
- [ ] A drops B's diamond and puts dirt in B's inventory, then lets go: B has the dirt, not the diamond (it lies on the ground), and stands where A left the body, in their normal game mode; A has exactly their own things back.
- [ ] B logs out while possessed: A wakes up at once with their own things; B logs back in normally. A logs out while possessing: B gets their body back.
- [ ] C hits the possessed body: damage is 40 % lower. C hits A's mannequin: A's own health drops when A wakes up.
- [ ] A walks B into lava until the body dies: A wakes up, B dies (death message by A's bloodbending), A's evil meter goes up.
- [ ] Stop the server while A possesses B (normal stop), start again: both have their own things and game mode.

**Animation review**

- The mannequin: `blood/puppet_master_start` (arms rise with clawed hands), then `blood/puppet_master_loop` (puppeteer jerks) for the whole possession; when you wake up, your player plays `blood/puppet_master_end` (arms fall, body sags).
- The skin and name tag swap on the possessor (both in first-person spectating by B and in third person by C); the possessor is not drawn inside a mob.

## Requests round 4 (Avatar State moves, eyes, opening)

Setup: creative world with cheats, `/element @s avatar`, `/max @s`, choose slots in the skill tree so every element is in your hotbar (and get bloodbending or lightning for the sub slots), fighting mode on, `/bending debug avatarstate start`. Switch to survival for the damage checks. `/bending creative nocooldowns true` helps; `/bending debug avatarstate start` again refills the power.

- [ ] **Opening**: on entering the state you rise a little and float for 20 s, arms spread, inside a bubble of air with a slanted spinning ring of water, a ring of fire at your waist and rocks circling. Using a move ends it early.
- [ ] **Eyes**: look at yourself (F5) at night: bright white eyes with a soft blue glow around them and a thin streak of light, visible from far away in the dark.
- [ ] **Hotbar**: every slot shows its state move; two pips above the medallion; a giant move empties both, a smaller one one; afterwards a minute of burn-out.
- [ ] **Sky Maelstrom** (air 1-6): cutscene of you spinning up while the tornado forms; then you glide down safely. The tornado is huge, wanders, sucks in mobs (and nearby loose blocks with mobGriefing on), throws them out of the top. It never touches you.
- [ ] **Gale Cannon** (air 7-9): cutscene of air streaming into your hands; then aim anywhere (up, down, diagonal) and press again: a beam 100 blocks long through blocks and shields, the screen shakes, impact frames.
- [ ] **Ocean's Wrath** (water): a thunderstorm starts, lightning nearby, then the giant curling wave rises behind you and rolls forward past you, sweeping mobs along.
- [ ] **Phoenix Dive** (fire 1-4): your view rides a firebird that follows your look; it explodes on a block or mob (or when you press again) with a pillar of fire from the sky; your body takes very little damage meanwhile.
- [ ] **Comet Fall** (fire 5-8): cutscene of the struggling pull-down; a burning 50-block meteor falls where you looked; a crater 22 wide, fire on the rim, huge shake; afterwards a comet in the sky and stronger fire bending (noon variants).
- [ ] **Sky Splitter** (lightning): an instant giant bolt where you look, crater, thunder.
- [ ] **Titan Wall** (earth 1-3): a huge wall rises in front of you, you cannot be hurt meanwhile; it topples forward and slams down. A mob or player in front cannot get out of the area until it lands.
- [ ] **Earthen Moon** (earth 4-8): the ground around you tears up into a growing ball above you for 25 s, mobs nearby get sucked into it; then it smashes where you look; armour loses lots of durability; crater.
- [ ] **Blood Frenzy** (bloodbending 1): look at another player: all mobs around them, cows and pigs too, attack them for 30 s.
- [ ] **Moon Call** (bloodbending 2): a big full moon appears in the sky; a water bender gets full-moon abilities and bloodbending by day; use again: it disappears.
- [ ] With `/gamerule mobGriefing false`: no blocks change, everything else works.

**2 players**

- [ ] B watches A's moves: B never sees A's cutscenes, but feels the shakes and impact frames close to the big impacts, and sees the tornado, wave, phoenix, meteor, wall and ball.
- [ ] A uses Blood Frenzy on B: the mobs around B attack B, not A.
- [ ] A uses Moon Call: B (a water bender) gets full-moon variants; A uses it again: gone for B too.
- [ ] A uses Comet Fall: B (a fire bender) bends with the noon variants until the comet fades.
- [ ] B stands in front of A's Titan Wall: B cannot leave the area until it lands.
- [ ] B sees A's eyes glowing and A's floating opening with the four elements.

**Animation review**

- `avatar/state_float` (arms spread, legs trailing), `avatar/comet_fall_call` (arm up, then the jerking pull-down with bending knees), `avatar/gale_cannon_charge` / `_aim` / `_fire` (cupped hands at the hip, push forward, recoil), `avatar/sky_maelstrom_rise` (arms flung wide, rising), `avatar/titan_wall_raise` / `_push`, `avatar/earthen_moon_raise` / `_raise_loop` / `_throw`, `avatar/oceans_wrath_call` / `_release`, `avatar/phoenix_cast` / `phoenix_end`, `avatar/sky_splitter`, `avatar/blood_frenzy`, `avatar/moon_call`.
- Cutscene camera paths: Sky Maelstrom (circling below to above), Gale Cannon (close on the hands, pulling back), Comet Fall (low hero shot, then up to the sky).

## Requests round 5 (endless Avatar State, eyes, opening)

Setup: creative world with cheats, `/element @s avatar`, `/max @s`, fighting mode on.

- [ ] `/bending creative avatarstate true`: the state starts at once (shockwave, eyes, opening). Wait 3+ minutes: it never ends. Use giant moves one after another: no power limit, no cooldowns, no stamina use, no burn-out.
- [ ] Die (or `/kill`) and respawn, and relog: the state comes back by itself. `/bending creative avatarstate false`: it ends with its normal end effect, and moves have power, cooldowns and burn-out again.
- [ ] `/bending creative avatarstate true` on a non-avatar: refused with a message.
- [ ] **No freeze**: `/bending debug avatarstate start` (or the endless switch): you can walk, sprint, jump and bend at once; you are not lifted or held in the air.
- [ ] **Opening, first person**: for 20 s a ring of water, a ring of fire and rocks circle you low and wide; there is no bubble in front of your eyes and you can see clearly ahead.
- [ ] **Opening, third person (F5)**: the full picture: bubble of air, slanted water ring, fire ring at the waist, rocks.
- [ ] **After the opening**: no orbs and no ring of light around you; only the glowing eyes, rising blue sparks and the hum.
- [ ] **Eyes** (F5, at night and by day): two bright white-blue eyes with a soft blue glow fading out around them, no hard-edged blue circles and no streak (nothing that looks like glasses). Also with a skin that has a hat layer.

**2 players**

- [ ] B looks at A in the state at night from close and from 30+ blocks: glowing eyes with a soft bloom, no blue discs.
- [ ] B sees A's whole opening (bubble included) while A, in first person, sees no bubble.
- [ ] A with `/bending creative avatarstate true` and B without: B's moves still use power, cooldowns and burn-out.

**Animation review**

- `avatar/state_start` plays on entering the state (curl in, arch back with arms flung out) while you can still move; `avatar/state_float` no longer appears anywhere.
- The eye glow breathes slowly (about every 2 seconds) and looks the same from the front and at an angle.

## Requests round 6 (Blender models and cutscenes)

Setup: creative world with cheats, `/element @s avatar`, `/max @s`, fighting mode on, `/bending creative avatarstate true` (endless state: no power limit or cooldowns), slots set so earth 1-3, earth 4-8, water, air 1-6, air 7-9 and fire 5-8 are in the hotbar. Open, flat ground with grass works best; also try a desert and a snowy biome.

- [ ] **Titan Wall** (earth 1-3): a cutscene plays: the rock bursting up in front of you, the wall from far to the side as it rises, the view straight up its face from your feet (tilting a little), then from high behind you as it topples away and slams down; the bars, the shake at the landing; the camera glides back to your own view. You cannot walk away until it lands.
- [ ] **Earthen Moon** (earth 4-8): the ball high above grows from a small core outwards, block by block, uneven, with loose blocks circling it; its blocks look like the ground you tore up (grass blocks with green tops on grass, sand in a desert, snow in the snow). When thrown it keeps its blocks; impact and crater as before. With `/gamerule mobGriefing false` the ground stays but the ball still wears the ground's blocks.
- [ ] **Ocean's Wrath** (water): the wave rising behind you is a wide wall of water (about 300 blocks), the middle ahead of the lower ends; over its life it steepens, the crest pitches forward and curls into a barrel and the lip plunges; foam on the crest and lip, white streaks down the face, whitewater at its foot; the water texture flows. Look at it from the front, the side and behind.
- [ ] **Sky Maelstrom** (air 1-6): close-up of the glowing eyes, then from the ground inside the funnel looking up as you shoot up (the view slowly rolls), then circling you as you spin, then the whole tornado from afar; then back to your own view.
- [ ] **Gale Cannon** (air 7-9): the cupped hands, the air streaming in from everywhere (wide, low), the glowing eyes close, round behind your head; then you aim as before.
- [ ] **Comet Fall** (fire 5-8): low shot of the burning hand going up; over your shoulder into the sky: a burning star appears and swells; from the side, straining to pull it down; then the comet falls from where the star was onto where you looked.
- [ ] Every cutscene: black bars, no hand in view, no hard cut back at the end (it glides into your view), the field of view changes during shots (zooms) and is normal again afterwards.

**2 players**

- [ ] B watches A use each move: B never sees A's cutscenes or the comet star, but sees the wall, the block moon (with the same blocks A sees), the new wave and the comet, and feels the shakes.
- [ ] B stands in the Titan Wall's path: B is held as before; A is held in place until it lands.
- [ ] A's Earthen Moon in one biome looks the same for B (same blocks), B standing elsewhere.

**Animation review**

- The avatar's animations during the cutscenes (`avatar/titan_wall_raise` / `_push`, `avatar/sky_maelstrom_rise`, `avatar/gale_cannon_charge`, `avatar/comet_fall_call`) seen from the cutscene cameras: do the poses read well from those angles?
- The tsunami's shape flowing smoothly between its stages (no jumps), and the Earthen Moon growing smoothly.

## Requests round 7 (Phoenix Dive steering)

Setup: `/element @s avatar`, `/max @s`, fighting mode on, `/bending creative avatarstate true`, fire 1-4 in a slot.

- [ ] Use Phoenix Dive: the view moves to the bird's head; move the mouse left, right, up and down: the bird turns and follows where you look (with a slight delay), it does not just fly straight.
- [ ] Fly it into a hill or a mob: it explodes there; press again mid-flight: it explodes where it is; the view comes back to your body.
- [ ] Press F5 while flying: the camera is behind the bird and steering still works; F5 back to first person: no bird model in your face, no hand.
- [ ] Your body stands still where you cast it and takes little damage while you fly.

**2 players**

- [ ] B watches A fly: B sees the phoenix turning as A steers it, and A's body standing still.

**Animation review**

- `avatar/phoenix_cast` and `avatar/phoenix_end` on A's body, seen by B.


## Requests round 8 (the big update)

Setup: creative world with cheats. Most checks: `/element @s avatar`, `/max @s`, fighting mode on, `/bending creative avatarstate true`. Find places with `/locate structure avatarbending:air_temple` (also `fire_temple_roku`, `kyoshi_island`, `fn_wreck`) and `/tp`.

- [ ] **Hotbar scheme**: with a new player, choose an element: the scheme screen asks *keys* or *scroll*. Keys: 1-7 cast (a click ability only with an empty hand), the mouse wheel moves the item hotbar on the left (vanilla look). Options → Controls lists every bending key; rebind one and use it.
- [ ] **Water from the air**: in a plains biome, far from water, water abilities work (through a wall too); in a desert and the Nether they don't without a waterskin.
- [ ] **Full potential**: as a fresh avatar, every giant move is refused with "needs the full potential"; `/bending creative fullpotential all true` unlocks them; the skill tree shows the sub-bending and full-potential pages.
- [ ] **Avatar State power**: three giant moves, then burn-out for 40 s; leave the state: the burn-out ends; Moon Call / Blood Frenzy / Sky Splitter don't use power.
- [ ] **Inferno Blast at noon** (`/time set 6000`): a narrow start spreading into a huge cone; stamina drops to zero at once, the blast still lasts 10 s while held.
- [ ] **Air Scooter**: speeds up, sprint boosts, back brakes and reverses, turns tighter when slow, rides up a wall, skims water.
- [ ] **Water Cannon** (water 8): hold to charge and fire a beam. **Beam clash**: `/bending creative clash fire`: both held, side view, mash Space, beams follow, the winner blasts through; try `clash water full normal` at full moon.
- [ ] **Full-moon Water Whip** (`/time set 18000` on a full moon or Moon Call): two tentacles, four clicks: slap, slap, slam, spin.
- [ ] **Craters**: Phoenix Dive and Comet Fall leave instant craters with uneven rims, rubble, a raised ring and flying chunks; the phoenix is flown from behind; its sky beam stays a few seconds.
- [ ] **Comet Fall**: a dark rock with glowing cracks and flames, no rings.
- [ ] **Earthen Moon**: a cutscene of about 10 s (stomp, rock rising into the moon, circling far out, looking up past your arms at the moon), then throw.
- [ ] **Moon Call** at night: the moon appears small and swells huge, turns slowly, throbs (heartbeat sound), cracks red with a red glow; the normal moon is gone; the night is much brighter; the fog reddish; water drops leap up from ponds; calling again shrinks it away.
- [ ] **Air temple**: the village with Air Nomads (right click one: a line), the cave entrance, the long passage, the great doors: a right click from outside says only wind opens them; an air blast at them opens them (they swing in), they shut after 10 s (not on someone in the doorway); from inside a right click opens them. Try to mine the sanctuary walls, floor and ceiling: impossible.
- [ ] **Sanctuary**: sixteen statues in four coloured sections; right click each pedestal: name and story in chat. As an avatar without air's potential (`/bending creative fullpotential air false`), read the four air plaques: "x of 4" each time; at the fourth the air statues' eyes glow, wind bursts out, the screen goes black for 5 s, then "full potential of air".
- [ ] **Roku**: in a `fire_temple_roku` (upper floor), as an avatar without fire's potential, stand near the statue at sunset (`/time set 12000`): the gem glows with a sunbeam, Roku's spirit steps out; right click: his dialogue, fire's potential learned, he fades.
- [ ] **Kyoshi Island**: the village, warriors (they fight with blades if attacked, and stand together), the statue on its pedestal (read the plaque). At midnight (`/time set 18000`) as an avatar without earth's potential: Kyoshi appears, talk to her, earth's potential.
- [ ] **Fire Nation wreck**: black hull on the sea floor or a beach, cabin chests, the treasure room's two chests with a treasure map to one of the mod's places.
- [ ] **Bosses**: fight Hama and Iroh: a boss bar; below half health a burst, a line and they get faster and tougher.
- [ ] **Blessing**: hit an NPC bender with a sword: very little damage; bending: full damage. `/bending blessing @e[type=avatarbending:fire_bender,limit=1,sort=nearest] true`: the necklace shows on its chest. `/give @s avatarbending:benders_blessing`: a second player's sword hits you for 80 % less.
- [ ] **Raid**: `/give @s avatarbending:fire_nation_revenge_potion`, drink it outside: nothing happens, the bottle stays. Drink it among the Air Nomads: war horn, boss bar, three waves of soldiers, the nomads fight them; beat all three: exp and three maps (Hama's village, Iroh's camp, Kyoshi Island). On Kyoshi Island the third map leads to an air temple.
- [ ] **Seismic sense** (as an earthbender): tap sneak, then hold: a green ring sweeps out, creatures on the ground are outlined green with names (through walls), birds and swimmers are not; let go: gone. Crouch + up arrow: the list of players and creatures; hide zombies: they are no longer outlined.
- [ ] **Puppet Master on a zombie** (bloodbending, full moon): it moves exactly with you, no sliding when you stand still; in first person you see the zombie's arm; walk over items: not picked up; let go: nothing drops.
- [ ] **Wind staff gliding**: both arms up holding the glider above your head; F5 to see it.
- [ ] **Impact sounds**: Gust, Boulder Throw, Fireball, Lightning, Water Whip hits all have a heavy thump under them.

**2 players**

- [ ] B sees A's Moon Call moon the same (and hears the heartbeat), B's night is brighter too.
- [ ] B (not an avatar) never sees Roku's or Kyoshi's spirit while A (an avatar) talks to it.
- [ ] B stands in the sanctuary while A wakes the air statues: B blacks out too.
- [ ] B sees A's sanctuary doors swing open and shut.
- [ ] A's seismic sense outlines B for A only; B sees nothing; A hides B in the list, B leaves and rejoins: still hidden.
- [ ] B watches A possess a zombie: the zombie moves smoothly with A, no lag.
- [ ] A and B in a beam clash with each other (A Gale Cannon, B Inferno Blast facing each other): both get the side view and meter.
- [ ] Both fight a Fire Nation raid: both get the rewards; B sees the boss bar.
- [ ] B sees A gliding with the glider held over the head.

**Animation review**

- `water/water_cannon_charge`, `_release`, `_fire`, `_end`: the cupped hands and the push (arms must not cross).
- `water/tentacle_combo_1`-`4` and `water/tentacle_loop`: the slaps, the slam and the spin read well, the tentacles leave from the hands.
- The arms holding the glider while gliding.
- The spirits of Roku and Kyoshi: floating, see-through, facing you.

## Requests round 9 (bigger impacts, fixes)

Setup: `/element @s avatar`, `/max @s`, fighting mode on, `/bending creative avatarstate true`, `/bending creative fullpotential all true`. Open ground; stand 60+ blocks away from the target for the craters.

- [ ] **Comet Fall**: the crater is about 150 blocks across (three times the meteor), cracks run out of it, the screen shakes violently and keeps shaking with rumbling aftershocks for several seconds.
- [ ] **Earthen Moon**: the cutscene plays (stomp, rock rising, circling, looking up past your arms at the moon); the impact crater is about 150 across with cracks and the earthquake.
- [ ] **Phoenix Dive**: you see the bird while flying it (whatever your F5 setting); its crater is about 90 across with cracks and a quake.
- [ ] **Puppet Master on a zombie**: first person shows the world, not the inside of a zombie head; F5 shows the zombie.
- [ ] **Moon Call at noon** (`/time set 6000`): the sun races down and it is midnight in about three seconds, with the summoned moon up.

**2 players**

- [ ] B, 100 blocks away, feels A's Comet Fall quake and aftershocks and hears the rumble.
- [ ] B sees night fall when A calls the moon.

**Animation review**

- None changed; check the Earthen Moon cutscene's framing (the avatar's raise pose seen from the cutscene cameras).

## Requests round 10 ("Fixes 3": oasis riddle, sanctuary door cutscene, cutscene invulnerability, rock armour and ice)

Setup: `/locate structure avatarbending:northern_water_tribe` and `/locate structure avatarbending:air_temple`, or `/place structure ...` in a fresh world (the old palaces from before this version keep their old oasis). For the armour and ice: `/element @s earth` / `water`, `/max @s`, fighting mode on.

- [ ] **The oasis window**: in the palace hall, the middle of the floor is a round window of clear ice; looking down you see the oasis glowing far below, with Tui and La circling in the pond.
- [ ] **The shrine**: by the hall's west wall stands a white shrine with a doorway of carved ice and four moon dials beside it. A right click on the ice shows the riddle in chat. The ice cannot be broken, nor can the shrine.
- [ ] **The dials**: a right click turns a dial to the next face of the moon (a grind, a click and a chime), sneak + right click turns it back. Every face is easy to tell apart (new, thin crescent on the right, half lit on the right, nearly full with a dark sliver on the left, full, nearly full with a dark sliver on the right, half lit on the left, thin crescent on the left).
- [ ] **Solving it**: set the dials, from left to right as you face the shrine, to the thin crescent on the right, the right half, the nearly full moon and the full moon. The ice melts with mist, water drops, ice shards and a rising chord. Any other order keeps it shut.
- [ ] **The tunnel**: behind the seal a stair goes down west, turns south and goes on down, then a level tunnel runs east into the cavern; lit by soul lanterns, nowhere too low to walk. The cavern: a dome over the island and pond, the window high above.
- [ ] **No way round it**: digging down through the hall floor, the platform or the ground towards the tunnel or cavern hits unbreakable stone.
- [ ] **Closing**: about 30 seconds after it opened, once nobody stands in or right by the doorway, frost gathers and the ice grows back, and the dials are turned to other faces. From inside (on the stair) a right click on the ice opens it again.
- [ ] **The oasis still works**: an Avatar meditating on the island gets the Spirit World mini-game; looking at the oasis for 30 s gives the moon blessing; returning from the Spirit World puts you back on the island.
- [ ] **The sanctuary doors**: stand in front of the closed doors outside, look at them and use any air ability (Gust, Air Scooter, Tailwind ...). The camera takes over: low behind you as you sink into a stance; high behind as two beams of air leave your hands for the dark mouths low on the two bronze horns; the whole emblem as the wind races up both horns; close on the iron clasp as it springs (a clank, a burst, a small shake, the swirls flash); behind you as the doors swing open; then back to your own view. Your bend ends when it starts.
- [ ] **During the door cutscene** you cannot move or jump and nothing hurts you (have a zombie hit you, or `/damage @s 5` — it does nothing). A second airbender's wind at the same doors does nothing until it is over. A projectile of yours that reaches the doors from further away also starts it.
- [ ] **Air Nomads** fighting near the doors no longer open them.
- [ ] **Cutscene invulnerability**: during Sky Maelstrom, Gale Cannon, Comet Fall, Titan Wall and Earthen Moon cutscenes (`/bending creative avatarstate true`), mobs, arrows, lava (step in it before) and other players' bending do not hurt you, push you, freeze or possess you. Right after the cutscene ends you can be hurt again. `/kill` still works.
- [ ] **The sanctuary blackout** (read every air plaque as an avatar): nobody in the room takes damage while the screen is black.
- [ ] **Stone Armor**: toggle it on: rough rock climbs up from your feet to your head in under a second; it is a suit of broken plates, chips and pebbles with a pauldron stone, knee boulders, boots and a helmet with an eye slit, not a smooth shell. It moves with every animation (punch, walk, crouch). Take hits: it darkens and shows cracks. Off: the rock falls off as before.
- [ ] **Deep Freeze**: freeze a wet zombie or player: a faceted block of ice with crystals on top and frost on the ground grows up round them in a fraction of a second; it looks right from every side (no faces vanishing as you walk round it). Freeze a cow or pig: a squarer block, crystals not stretched. Full moon group freeze: one big block.

**2 players**

- [ ] B watches A's door cutscene from the vestibule: B sees A step in front of the doors, the stance and the arms, both beams, the wind up the horns, the clasp burst and the doors opening; B's own camera stays theirs. B cannot start the doors while A's cutscene runs; B can right after.
- [ ] B tries to hurt, knock back, freeze or Puppet-Master A while A is in a cutscene: nothing lands, and Deep Freeze / Puppet Master do not even pick A as a target.
- [ ] A solves the moon riddle; B, standing in the hall, sees the seal melt and the dials as A left them; when the seal closes B sees the dials turn to new faces.
- [ ] B sees A's Stone Armor climb up and B's Deep Freeze ice on A.

**Animation review**

- [ ] `air/door_blast` (new; also `/bending debug animtest air/door_blast`): a sink into a wide stance with the hands drawn back past the hips, both arms thrust out forward, up and apart at the horns' mouths (the beams start on that frame), held there with a slight tremble while leaning into the push, then lowered while looking up at the doors.
- [ ] The door cutscene's framing: the beams meet the horns' mouths, the emblem is in frame while the wind runs up, the clasp shot sees the clasp.
- [ ] Stone Armor and the freeze ice are not animations, but check their growth: the rock climbs from the feet to the crown, the ice grows from the ground up.

## Requests round 11 ("Fixes 4": elite mode)

Setup: `/element @s water` (then air, fire, earth), `/max @s`, fighting mode on (R). `/bending creative elite ready` fills the meter, `/bending creative elite true` gives endless elite mode, `false` ends it. Mobs to hit: `/summon zombie` a few times, or `/bending debug spawnnpc <variant>`.

- [ ] **The meter**: a small bar beside the bending bar. Bending zombies fills it (60 bending damage within 30 seconds); sword hits do not. Stop bending and it drains again within 30 seconds. Full: a chime, a flash of the element's colour and "Elite mode is ready! Press V" above the hotbar; the meter glows "ELITE [V]". After a minute without pressing V it empties again.
- [ ] **Entering**: V out of fighting mode says to enter fighting mode first; V with an empty meter says to deal more damage. V when ready starts the entry cutscene (you cannot move or be hurt; zombies' hits do nothing), then "Elite <element>!" and the elite hotbar.
- [ ] **Water entry**: drops gather and float up round you while the camera circles, you rise into a stance, stamp, and every drop shatters (spray, a splash ring, a crack, a shake); creatures near are pushed back.
- [ ] **Air entry**: the camera looks up as a beam of wind comes down from the sky onto you, roars round you for a few seconds, then you stamp and it stops dead with a blast.
- [ ] **Fire entry**: fire at your feet grows until flames about five blocks high cover you; you sweep your arms out and it is gone with a burst.
- [ ] **Earth entry**: spikes of rock rise round you and close in, boulders rain down on them until a mound buries you, then it all flies apart.
- [ ] **Phrases**: during the entry two lines type themselves out above the hotbar, then fade. Enter a few times (`/bending creative elite ready` again after leaving, with `nocooldowns` or `elite true`/`false`): the lines differ.
- [ ] **The elite hotbar**: a dark frame with a light running round it and sparks in the element's colours, "ELITE WATER" (etc.) over it, the four (fire: one) elite moves with their icons and a glowing mark, cooldowns, key labels and a bar of the time left (two minutes). Keys 1-4 / the wheel select only those slots.
- [ ] **Leaving**: V again (or two minutes, or dying) ends it: a burst, a sound, the normal bending bar back. The meter then shows the minutes left (10); V says how many minutes. Relog: the wait goes on.
- [ ] **Endless**: `/bending creative elite true`: you go in at once, no timer runs out, V leaves and enters again with no wait. `false`: out, and the meter works normally.
- [ ] **Tide Bubble** (water 1, toggle): a ball of water closes round you; zombies, arrows and bending do not hurt or push you; the ball wobbles and thins as it takes hits and bursts when worn through. Switch it off: it bursts outwards, hitting and soaking everyone within 6 blocks. Use Ring Tide while it is up: the bubble just falls apart.
- [ ] **Ring Tide** (water 2): a ring of water rises round you and rolls out to about 14 blocks, hitting everyone it passes once and carrying them outwards.
- [ ] **Glacier Path** (water 3): a stamp; small ice spikes burst up in a line towards where you look, bigger as it runs; at the first creature a huge spike erupts: heavy damage, launched and frozen solid.
- [ ] **Hailstorm** (water 4): a cloud forms over where you look, rain falls and freezes; for eight seconds ice spikes hail down, hitting creatures under the open sky (not under a roof).
- [ ] **Sky Lance** (air 1): a beam of wind comes down from the sky where you look, a little screen shake, no black frames; 5 s cooldown.
- [ ] **Hand Cannon** (air 2): look at a zombie (or player): you appear behind it, it cannot move; the cutscene shows your palm on its back, a small white blast going through its chest and out the front, black frames with only you, it and the blast white, a strong shake; it flies off with a lot of damage. Then you are burned out and slowed. Nobody can hurt either of you during the cutscene.
- [ ] **Tempest Wall** (air 3, charge): hold: hands together, you stand still; let go: a wall of wind 80 wide roars 50 blocks ahead for three seconds; creatures in it are hurt every moment and carried along, and walking out of it sideways is very hard.
- [ ] **Undertow Strike** (air 4): look at a zombie up to 30 blocks away: the cutscene shows it ripped towards you very fast, your punch as it arrives, black frames, a shake, and it flies off. Less damage than Hand Cannon, a shorter burn-out.
- [ ] **Fire Geyser** (fire 1): point at the ground: it cracks and glows, then a geyser of fire about 9 blocks high roars out for two seconds, burning and throwing up whoever stands there. Blue with blue fire. About 5.5 s cooldown.
- [ ] **Boulder Storm** (earth 1): four boulders tear out of the ground and float round you; a left click throws the one nearest your crosshair where you look; holding left click throws all that are left.
- [ ] **Earth Spikes** (earth 2): a big rock spike bursts out under the zombie you look at (or wherever you look), with smaller ones round it, throwing it up; you can cast it again after about 2.5 s.
- [ ] **Fair Duel** (earth 3): look at a zombie: you both rise on a 40 x 40 stone platform about 30 blocks up; "3", "2", "1", "FIGHT!" (neither can move, but you can eat, scroll and open your inventory), then fight with your normal hotbar. The platform cannot be broken. Jump off: you are put back on it. An ender pearl does nothing. Kill the zombie: "<you> wins the duel" and the platform sinks back to the ground with you on it.
- [ ] **Crushing Walls** (earth 4): two walls of rock rise a few blocks ahead, one each side of where you look, and slam together: black frames, a shake, heavy damage to whoever is between them.

**2 players**

- [ ] B sees A's elite aura, A's entry cutscene from outside (the drops, the beam, the fire, the rock mound) and hears it; B is pushed back at the climax; B's camera stays B's own. B sees no phrases and no elite hotbar of A's.
- [ ] B sees every elite move of A's: the bubble round A, the ring wave, the ice spikes, the hail, the sky beam, the tempest, the geyser, the boulders, the spikes, the walls.
- [ ] Hand Cannon and Undertow Strike on B: B sees the same cutscene as A (from the same camera), with the black-and-white frames; C (a third player, or B watching A use it on a zombie) cannot hurt A or B during it.
- [ ] Fair Duel against B: B rises with A and sees the countdown; neither can move until FIGHT. C, standing where the platform appears, falls through it and cannot hit A or B, and A and B cannot hit C. B jumps off: put back. B throws an ender pearl: nothing. When B dies, A sinks back down.
- [ ] Tide Bubble on A: B's bending and arrows do not hurt A until the bubble is worn through; B sees it burst.

**Animation review**

- [ ] `elite/water_enter`, `air_enter`, `fire_enter`, `earth_enter` (also `/bending debug animtest elite/<name>`): water: the hands circle and lift, the right foot stamps on 50 and the arms fling out; air: both arms up into the beam, a stamp on 52 with the arms snapping down; fire: arms crossed before the chest, swept out wide on 58; earth: a low wide stance, the arms drive back and burst up and out on 80.
- [ ] `elite/water_bubble` (both hands sweep round, closing the water) and `water_bubble_burst` (arms in, then flung out); `water_ring` (arms high, then down hard and out, a dip of the knees; the wave on frame 10); `water_stamp` (the right foot stamps forward on 7, the hand thrusts down along the ice); `water_hail` (both hands to the sky on 14, the fists close).
- [ ] `elite/air_lance` (the right arm points at the sky, then sweeps down at the target on 9); `air_hand_cannon` (the palm flat on the target's back, the left hand bracing the wrist, the blast jolting the arm on 24); `air_tempest_charge` (hands pressed together and pushed forward, legs apart, held steady) and `air_tempest_release` (the thrust, pushed back by it); `air_undertow` (the left hand rips back on 6, the right fist drives forward on 19).
- [ ] `elite/fire_geyser` (the palm presses down to the ground, then sweeps up on 9); `earth_boulders` (a stamp on 8, both arms heave up); `earth_spikes` (a quick stamp on 6, a fist punching up); `earth_duel` (a point at the opponent, a stamp on 8, both arms rise); `earth_walls` (arms swing out wide on 6, a clap in front on 22).
- [ ] The six cutscenes' framing: water and air circle the bender, fire starts at the feet and pulls back, earth goes high and wide for the burial; Hand Cannon and Undertow keep both the bender and the target in frame.

## Requests round 12 ("Fixes 5": elite mode bigger, the duel, block spikes, cinematic air cutscenes, sounds)

Setup: `/element @s <element>`, `/max @s`, fighting mode on, `/bending creative elite true` (endless elite mode). Summon zombies or a dummy bender to hit (`/bending debug spawnnpc <variant>`). Turn the sound up: every elite sound is new.

- [ ] **Duel rise**: earth, Fair Duel on a zombie (or player B): you glide up with the platform smoothly, no bobbing up and down; at the top you stand on it at once. **Sinking**: after the fight, you glide down with it, smoothly, and land on the ground.
- [ ] **Duel platform**: while rising it is grey-brown rock made of blocks; at the top it is the same blocks (no change of look, no flicker when the real platform takes over); sinking, the same.
- [ ] **Elite back after the duel**: during the duel your normal hotbar is up and V says elite mode waits; after the platform is back on the ground your elite hotbar comes back (a flash, a sound, "Elite Earth!") with the time it had left. Lose the duel (let the zombie kill you): no elite mode, the 10-minute wait runs.
- [ ] **Earth Spikes**: cast it several times on flat grass, on sand, on stone: each spike is made of blocks (dirt, coarse dirt and stone out of grass; sandstone out of sand; stone out of stone), on the block grid, and they differ: square spires, diamond ones, rough round ones, leaning shards, twin peaks, spires with small spires round them. They burst up past their height and settle, then sink back.
- [ ] **Earth entry**: spikes of blocks rise round you leaning in until their tips close over your head; boulders of blocks rain down onto them and cover the cone; it shakes; then everything is flung away spinning, with block debris and a shock ring.
- [ ] **Fire entry**: flames start at your feet and spread outwards and upwards in a spiral, a ring of fire running out over the ground, until they cover you five blocks high; the arm sweep flings them outwards.
- [ ] **Tempest Wall**: release: the wind leaves your fists narrow and fans out quickly (in about half a second it is a wall 80 wide, 50 long); a zombie a block in front of you but 6 blocks to the side is not caught (the fan is still narrow there), one 30 blocks ahead and 30 to the side is.
- [ ] **Hand Cannon** (on a zombie, then on player B): the cutscene is longer: wide view as you land behind it; over the shoulder as the palm goes slowly onto its back; slow-motion side close-up with wind gathering under the palm (a deep whoom and a heartbeat); the blast into the back with black-and-white impact frames; cut to the front of the target as the wind bursts slowly out of its chest, impact frames again; then it is thrown far and the camera follows. The damage lands when the wind leaves the chest.
- [ ] **Undertow Strike**: reach; the camera goes to the far target as the wind seizes it; it is ripped in; slow motion as it crawls the last stretch to your fist while wind coils round your fist; the punch with impact frames; it is thrown away.
- [ ] **Tide Bubble**: a big wobbling ball of water with rings of current round it. Let go: a dome of water, a column of spray, a ring wave over the ground; zombies within 10 blocks are thrown hard (harder near you), the screen shakes and flashes.
- [ ] **Ring Tide**: a wall of water 6-7 blocks high rises round you and rolls out to about 24 blocks, spray off its crest, the ground shaking.
- [ ] **Glacier Path**: ice spikes of packed and blue ice blocks grow along the line to 5 blocks; at the first zombie a colossal spire 12 blocks high with six smaller ones round it, a frost burst, a shake and a flash; the zombie is frozen.
- [ ] **Hailstorm**: a dark storm cloud turning in spiral arms, lightning flashing in it with thunder; ice rains hard; about every second a giant ice spear falls near a zombie under it and shatters, leaving a stump of ice; zombies near it are hurt and slowed.
- [ ] **Sky Lance**: the clouds swirl open over the spot and the wind whirls on the ground for a moment, then a thick beam slams down with dust and flying bits of the ground; a little shake, no black frames.
- [ ] **Fire Geyser**: glowing cracks run out over the ground, then a column of fire about 14 high with a ring of flame round it; lava bombs fly out in arcs and splash down in fire.
- [ ] **Crushing Walls**: two walls of the ground's own blocks, 7 long and 5 high with broken tops, rise along the nearest compass direction and slam together with a burst of blocks and dust, the screen black and white for a moment.
- [ ] **Elite eyes and aura**: in elite mode your eyes glow in your element's colours (air pale white-blue, water blue, fire orange-red, earth green), motes of your element circle you, and the edges of your screen glow in its colour with a slow double pulse.
- [ ] **Sounds**: every elite move sounds heavy: deep booms you can feel, sharp cracks, debris, splashes, thunder; the Hand Cannon's chest burst and the Undertow's punch the heaviest of the air moves.

**2 players**

- [ ] B watches A's duel rise and sink from the ground: A and the platform move together smoothly, the platform looks the same all the way up and at the top.
- [ ] Duel against B: B (the target) also rises and sinks smoothly on B's own screen.
- [ ] B sees A's elite eyes and aura, A's block spikes, walls, entry mound and its blast, the fire entry's spreading flames, the Tempest Wall fanning out, the storm and its ice spears, the geyser and its lava bombs.
- [ ] Hand Cannon and Undertow on B: B sees the same longer cutscene with the slow motion and both impact-frame beats; C cannot hurt either of them meanwhile.
- [ ] B hears every new sound from where they stand (thunder and the big impacts from far off).

**Animation review**

- [ ] `elite/air_hand_cannon` (`/bending debug animtest elite/air_hand_cannon`): lands low (0), the right palm rises slowly and is laid flat in front at 26 with the left hand bracing the wrist, held with a small tremble, the body leaning in; at 52 the arm jolts back and the body recoils; the arm stays out, then lowers by 96.
- [ ] `elite/air_undertow`: the left hand reaches far forward, fingers out (10-22), rips back at 24; the right fist cocks at the hip and draws back further and further, the body twisting (40-58); at 60 the fist drives straight forward and the body untwists; held, then let go.
- [ ] The two cutscenes' framing: Hand Cannon's slow-motion shot shows the palm on the back, the chest shot shows the wind leaving the chest, the launch shot keeps the target in view; Undertow's slow-motion shot shows both the fist and the target.

## Requests round 13 ("Fixes 5", second list: elite mode removed, Fire Bow, worn glider, the real tsunami, Spirit World, bosses)

Setup: `/element @s <element>`, `/max @s`, fighting mode on. For the Avatar State moves `/bending creative avatarstate true` (endless state) and `/bending creative fullpotential all true`. Summon zombies to hit; `/bending debug spawnnpc hama` / `iroh` for the bosses. Use a world with hills, a ravine and trees for Ocean's Wrath.

- [ ] **Elite mode is gone**: no meter beside the bending bar, V does nothing, `/bending creative elite` is unknown; air has no Tailwind (slot 9 avatar options neither).
- [ ] **Fire Bow** (fire slot 5): a flame catches in your left hand and a bow of fire forms out of it, the right hand sweeping along it, an arrow on the string. Hold right click: you turn side-on and pull the string to your shoulder, aiming where you look (up and down too); the meter under the slot fills; at full draw the arrow flares and trembles. Let go: a thin straight beam of fire to the first block (longer the longer you drew), through two zombies standing in a line (both hurt and burning), not lighting the grass or wood it hits; it hangs a moment and burns away. A short tap only puts the arrow back. Then a flame gathers in your right palm and a new arrow forms over about four seconds and is set on the string; holding right click meanwhile draws as soon as it is on. Sneak + right click: the bow scatters into sparks. As a blue-fire bender the bow and beam are blue. In first person the bow stands upright in the left hand and the string comes back towards you.
- [ ] **Wind staff**: right click it: it goes into the chest-plate slot and you see nothing on yourself (F5). Jump, jump again in the air: the glider unfolds on your back and you hang under it. Quick right click: a boost (not again for 2 s). Hold right click: a meter under the crosshair fills; let go: a huge boost with a ring of air, the view kicking wider and shaking; the tap still works meanwhile (small bars show both recovering). F5: the camera trails behind, pulls back as you speed up and swings round after you in turns; the view banks into turns; contrails off the wing tips; streaks of air rush past when fast. A firework in hand still works the vanilla way. As a non-air bender the staff will not go on.
- [ ] **Glider model**: broad orange wings with a pale band and dark hem on wooden ribs, a small V tail, a wooden staff with metal caps and leather grips; it unfolds from the bare staff in about half a second and its cloth ripples while you fly.
- [ ] **Ocean's Wrath** (water Avatar State move): no rain, no thunder, no lightning. The tsunami rises far ahead (its long back slope reaching to just in front of you), 130 high and 520 wide, and rolls away at the same height: over a ravine its water reaches down into it; into a hill it just runs on (the hill stands in it); against a cliff 40+ blocks over its level it slams, sprays, and sinks there while the rest rolls on; over lower rises spray shoots up and over the top. Trees in its way are torn away, some logs and leaves tumbling along inside it.
- [ ] **Inside the tsunami** (let it reach you as a second, non-avatar player, or stand where it will roll): you are pulled in and tumbled round and round; the water is murky (a few blocks of sight), the view darkens and lurches, silt and bubbles drift past, the roar is muffled and chaotic with knocks; you are hurt about once a second, and when a log or another creature hits you; after about 6 seconds you are thrown out ahead.
- [ ] **Stomp Burst** (charge): cracks race out over the ground and white dust sprays out of them for about 3.5 s; zombies in it are stunned and hurt again and again; you cannot see through it (also from inside); a longer charge covers more.
- [ ] **Vortex Beam**: catch a zombie, scroll up: it moves away along the beam (not past its reach); scroll down: it comes closer.
- [ ] **Waterskin**: in a desert, wear or hold the waterskin: every water ability works without any other water, again and again, and the waterskin stays full.
- [ ] **Gale Cannon**: the cutscene shows the air dragged in from all round into your hands; afterwards you can turn for two seconds while the shaking grows, and it fires by itself (pressing again changes nothing).
- [ ] **Avatar State**: entering it plays a short cutscene: your eyes ignite, light gathers round you, the ground shakes harder and harder, then the burst (shockwave, a column of light, impact frames). Afterwards the four eye pixels glow like neon (white-hot pixels in a blue glow, faint haze), a faint glow round your body in your main element's colour (air gold, water blue, fire red, earth green), no sparks.
- [ ] **Titan Wall** 80 wide and 130 high; **Phoenix Dive**'s explosion is huge and the view stays on it a moment; **Inferno Blast (Noon)** keeps your stamina until you let go, then drains it; **Wind Sphere** is see-through with rings turning round it.
- [ ] **Scroll scheme**: with a shield or food in either hand, right click still bends and the wheel still picks slots.
- [ ] **Fire burns**: a fireball sets a zombie (or player B) alight only about a second.
- [ ] **Spirit World**: the island is new (glowing pale trees, cyan leaves, bell flowers, vines under its edge, crystal lanterns, a carved gate in front of you, a waterfall off one side, islets floating round); in an old world the old island was replaced. Jump into the pond: you float up and can climb out over the edge. Right click the pond (not a fish): Tui and La answer; near the pond a hint says how.
- [ ] **Bosses**: fight Hama: a boss bar, much more health; she shouts and marks you with red rings, then lifts and slams you (hide behind a block before it lands to slip free); frost circles under you, then ice erupts (move off them); a whirlpool drags you in (run outwards). Iroh: a sweeping cone of fire, blue-white circles then lightning on them, and a ring of fire when you stand close (jump it). Below half health they get faster.

**2 players**

- [ ] B sees A's Fire Bow form, draw, the beam linger and the new arrow form, and A's glider (unfolding, rippling, contrails), the tsunami from far away (mist round it) and up close, its debris, its slams against a cliff, the Stomp Burst dust and cracks, the Avatar State's entrance (shake felt too), the eye glow and the faint aura, the Gale Cannon's gathering.
- [ ] B is caught by A's tsunami: B is dragged and tumbled, sees the murky view and hears the underwater roar; if both B and a zombie are carried and collide, both are hurt.
- [ ] A and B fight Iroh together: he has more health than against one player, the lightning volley marks both of them, the fire ring hits whoever crowds him.
- [ ] B (not in fighting mode) uses the wind staff's boosts.

**Animation review**

- [ ] `fire/fire_bow_form`, `fire_bow_hold`, `fire_bow_draw`, `fire_bow_release`, `fire_bow_reload`, `fire_bow_nock`, `fire_bow_off` (third person, and with others watching): the arms aim with the look, the drawing hand meets the string, the bow sits in the left fist across the arm.
- [ ] The Avatar State's entrance cutscene (`avatar_state`) and the new Gale Cannon cutscene: framing, the glide back into your own view.
- [ ] The glider's unfold and flutter, the hanging pose under it (`air/staff_glide`).
- [ ] Hama's and Iroh's attacks: the reused animations fit the attacks (breath, lightning, slam, puppet hold, icefall, wave).

## Requests round 14 (Fire Bow in first person, gliding in third person, Stomp Burst, the tsunami up close)

Setup: `/element @s <element>`, `/max @s`, fighting mode on. For Ocean's Wrath `/bending creative avatarstate true`. Use a world with hills, steps, a forest and a beach.

- [ ] **Fire Bow, first person** (fire slot 5): the bow is big, in front of you, held in both hands (left arm out to the grip, right hand on the string), and it points where the beam goes. Drawing pulls the string back towards your eye; the new arrow forms on the string. It looks about as big as in F5.
- [ ] **Fire Bow release**: the loose sounds heavy: a crack, a deep boom and a roar of fire.
- [ ] **Glider, camera**: in first person, open the glider (jump, jump again): the view switches to third person behind you; land: back to first person. Press F5 during a glide to pick another view: landing then leaves it alone. With `client.gliderThirdPerson` false nothing switches.
- [ ] **Glider on the body**: the glider is over your back, both fists on its staff; turn hard left and right, dive and climb: it stays exactly over you, never drifting off to the side.
- [ ] **Stomp Burst cracks**: stamp on uneven ground (steps, a hillside, a slab): the cracks lie flat on each block and run down and up the faces of steps, never through blocks or hanging in the air; they stop at walls more than two blocks high, at drops and at water.
- [ ] **Stomp Burst dust**: for half a second only the cracks (and a little grit); then a blast, and dust jets up out of every crack, thin at the ground and billowing as it rises; the cloud thickens into a white mass you can barely see through, from outside and inside. Zombies in it are stunned and hurt only once the dust is out.
- [ ] **`/bending debug tsunami`**: a huge wave rises 40 blocks in front of you and rolls at you; you are pulled in and tumbled round, not hurt; the view is murky, dark and lurching, the roar muffled. `/bending debug tsunami 100`: it rises farther away.
- [ ] **Ocean's Wrath**: the wave rolls for about 30 s, then sinks back into the sea; it stays in view the whole time, even far away (no sudden vanishing). It is less deep front to back than before and very wide, at full height over most of its width. Close up the water has fine flow lines and foam lace on the crest, a dark blue body and turquoise light through the lip.
- [ ] **Tsunami tearing**: in a forest whole trees are torn out with a creak and a crack and roll slowly along in the wave, logs and leaves together; patches of grass, dirt and sand vanish along its path and clods tumble in the water; a tree that rolls into a zombie in the water hurts it.

**2 players**

- [ ] B sees A's Fire Bow in third person as before while A sees it in first person (A's view switch to both hands does not change what B sees).
- [ ] B watches A glide: the glider is on A's back with A's hands on it, also in turns.
- [ ] B sees A's Stomp Burst: the cracks follow the steps, the dust bursts out after half a second, jets out of the cracks, and is thick; B hears the burst.
- [ ] B stands far to one end of A's tsunami (several hundred blocks from its middle): B still sees it until it sinks, and when it reaches B, B is caught (murky view, tumbling).
- [ ] B uses `/bending debug tsunami` near A: A is caught and hurt by B's test wave; B is caught but not hurt.

**Animation review**

- [ ] `air/staff_glide`: both arms reach up from the back and the fists meet on the glider's staff; the sway does not pull them off it.
- [ ] Fire Bow in first person: the left fist sits on the bow's grip, the right fist on the string through form, draw, release, reload and nock; no shoulder or arm stump shows at the screen's edge.

## Requests round 15 (the tsunami full of debris)

Setup: a world with a forest on grass or sand, `/bending creative avatarstate true`, mobGriefing on.

- [ ] **Watching it come**: stand in a forest and `/bending debug tsunami 120`: as the wave approaches, whole trees and lots of blocks (dirt, sand, logs, leaves, flowers) tumble over and over at its foot in front of the face, and some are carried up the face and thrown over the lip; it never runs out of debris.
- [ ] **Inside it**: `/bending debug tsunami`: once caught, about a dozen blocks and a tree swirl round you, close enough to see through the murk (about 9 blocks of sight).
- [ ] **Ocean's Wrath**: through a forest, trees are torn out whole one after another (no tree left half standing); after a while old pieces break apart into particles while new ones keep coming.

**2 players**

- [ ] B stands in front of A's Ocean's Wrath: B sees the trees and blocks tumbling at the foot coming at them; once caught, B sees blocks swirling round, and A sees the debris round B.

**Animation review**

- [ ] The debris: single blocks spin fast, trees roll slowly; pieces flying up the face and over the lip move smoothly, not jumping.

## Requests round 16 (Ocean's Wrath's wave vanishing)

Setup: `/element @s avatar`, `/bending creative avatarstate true`, fighting mode on. A big open area.

- [ ] Cast Ocean's Wrath facing north, east, south, west and diagonally: every time the wave rises, rolls away for about 30 s and then sinks back; it never just vanishes, even when it is far away.
- [ ] Cast it, then right after it rises switch fighting mode off, or get stunned (Stomp Burst from a second player): the wave rolls on.
- [ ] Cast it and walk the other way: the wave still lives its full time (visible from far away).
- [ ] Right after the wave rises you can move and bend again (the move ends with its release animation).

**2 players**

- [ ] B stands 300 blocks in front of A: A's wave reaches B, catches B and rolls on past, while A stays where they cast it.

**Animation review**

- [ ] The release animation plays to its end before you move again; nothing of the call pose stays stuck.

## Requests round 17 (fire daggers, the phoenix, beam clashes, the tsunami's width, the config)

Setup: keep your old `config/avatarbending.json` (do not delete it: that is the test).

- [ ] **Config**: start the game once. The log has a line like "Config: N values you had not changed were brought up to date". In `config/avatarbending.json`, `abilities.water.oceans_wrath.width` is 2400 and `abilities.fire.phoenix_dive.craterRadius` is 64; a value you changed yourself is still yours. `config/avatarbending.defaults.json` exists next to it.
- [ ] **Fire Daggers** (`/element @s fire`, `/max @s`, fighting mode, slot with Fire Daggers): toggle on: the hands flick down, the blades shoot out and swing back along the forearms. Third person (F5): thin curved blades of fire lie along the outside of both forearms, rippling and flickering, never still. Blue fire (`/bending debug bluefire true`): blue blades.
- [ ] Left click four times quickly: a quick stab with the front hand, a lunge with the rear hand (you move a step forward), an overhand plunge, then both blades thrust forward and torn apart. In each stab the blade whips round and points at the target. Holding the left button keeps the combo going.
- [ ] A mob straight ahead is hit by every stab; a mob 60 degrees to the side is missed by the stabs but hit by the finisher's rip and thrown back. The finisher hurts twice.
- [ ] First person: the blades sweep out sideways from your fists and whip to the crosshair with each stab; the plunge comes down from above; the finisher's arms tear apart.
- [ ] Toggle off: the blades shrink back into the fists (not gone at once).
- [ ] **Phoenix Dive** (`/element @s avatar`, `/bending creative avatarstate true`, fire as main element): the bird swells out of your hands and opens its wings. It is clearly a bird: beak, neck, crest, feathered wings, long tail plumes. It beats its wings, banks when you turn the mouse, and folds its wings back when you dive steeply. You see the whole bird from behind.
- [ ] Fly it into a forest or a village (mobGriefing on): a crater about 64 blocks across, then a wall of fire rolls out and for about 130 blocks around the trees are gone, walls facing the blast are torn down, the ground is burnt and burning. Mobs 100 blocks away are set alight and thrown.
- [ ] With `/gamerule mobGriefing false`: the same show, no blocks changed.
- [ ] **Beam clash**: `/bending creative clash fire normal normal`: both beams are streams (not rows of balls), meeting in a bright splashing point with rings and arcs. Mash Space: surges of light run down your beam, your beam swells and the dummy's thins and wavers as you gain; your body leans in and drives forward when you are ahead, and bends back when you are behind.
- [ ] `/bending creative clash fire full normal`: your beam is thicker from the start, the meter says your blast is the stronger one, and the clash point moves towards the dummy even if you do not press anything. `... normal full`: the reverse: it bears down on you unless you mash.
- [ ] Win one: your beam swells and drives through the dummy and on, a burst where it stood, a flash, the ground shakes, "YOUR BLAST BREAKS THROUGH!"; the side view stays until it is over. Lose one: "OVERPOWERED!" and you are thrown back.
- [ ] Air and water clashes (`/bending creative clash air`, `water`) look like their own element.
- [ ] **Ocean's Wrath**: `/bending debug tsunami 300`: the wave fills the whole horizon; you cannot see either end of it. Walk 500 blocks along it: still wave. A hill on its left makes the water drop on its left (not on the right).

**2 players**

- [ ] A fights B with Fire Daggers: B sees A's blades along the forearms, the four different stabs and the blades whipping forward; the lunge moves A forward on B's screen too.
- [ ] A (fire, noon forced: `/bending debug noon force`) and B (water) fire Inferno Blast and Water Cannon at each other: both see the same streams, the same clash point and each other's struggle poses; A's beam is thicker and the meter tells each of them who is stronger; a third player watching from the side sees it all without the meter.
- [ ] B watches A's phoenix from the ground: the bird beats, banks and stoops for B as well; the blast wave reaches B at the same moment the wall of fire does.
- [ ] A and B stand 800 blocks apart along the same tsunami front: both are caught.

**Animation review**

- [ ] Fire Daggers guard: fists up, left side forward, a light bounce, blades swaying a little on the forearms.
- [ ] Stab 1: the front shoulder dips back, then drives through; the blade goes straight in and out. Stab 2: the rear hand drops to the hip with the blade level, then a deep lunge. Stab 3: the hand goes up over the head, the blade flips, and comes down point first as the body drops. Stab 4: both hands at the hips, a long lunge with both blades, then the arms tear apart. No arm or blade passes through the head or chest.
- [ ] (`/bending debug slowmo 0.25` helps.) The blades never pop from one direction to another: they swing.
- [ ] Phoenix: the wing tips trail the beat, the feathers bend, the tail plumes wave; the stoop blends in and out smoothly; the roll into a turn is smooth and to the right side (right wing down in a right turn).
- [ ] Clash: braced (trembling), driving (a shove every half second), buckling (bent back, head ducked, arms shaking); the change between them is a blend, not a snap; the winner's thrust and the loser's fall play to the end.


## Requests round 18 (the Koizilla: the base)

Setup: a world with cheats, an element (`/element @s water`), an open plain near the sea. `/bending creative koizilla @s`.

- [ ] **Hotbar**: in fighting mode (R) pixel waves lap round the ability bar, two rows drifting opposite ways. Without the grant (`/bending creative koizilla @s false`) they are gone, and `B` says the ocean spirit does not answer.
- [ ] **Transformation** (`B`): you stand still; a glowing black koi swims twice round you, rising from your feet to your head, climbs high above you and dives into your head. A burst of light swells and hides everything; as it fades the giant rises to its full height with you in its chest. You cannot be hurt until it stands. A cutscene shows it: close circling, looking up at the dive, thrown back by the light, then far off as the giant rises.
- [ ] Under a roof or in a cave: `B` says it needs the open sky.
- [ ] **The giant**: about 100 blocks tall, glowing light blue, a koi's head with barbels and a crest, long arms, no legs (a column of water with a skirt). You are visible in its chest and glow like in the Avatar State. The view is third person from far behind; F5 gives first person (you see its arms), F5 again third person.
- [ ] In third person a small ring of light sits on the spot you look at and follows your view; it is not there in first person or for other players.
- [ ] Walk (WASD): it glides over hills and forests without breaking them, turns after your view, its head follows your eyes.
- [ ] **No hotbar**: the item hotbar on the left is gone; right click with food in hand does not eat; you cannot break or place blocks. The bar shows four moves in slots 1-4.
- [ ] **Health**: about 100 hearts. Let a zombie or another player hit its foot: you lose health (30 percent of the hit). An arrow shot at its body hits. Deep Freeze, Puppet Master and knockback do nothing to it.
- [ ] **Punch**: look ahead and click: a fist drives out at the crosshair, left and right in turn. Punch a mountainside: an oval pit about 12 blocks across, rubble flying out. A mob at the crosshair is hit hard and thrown.
- [ ] **Smash**: look down at the ground and click: both fists go up and come down; two craters side by side with cracks, trees round them torn up, mobs thrown into the air.
- [ ] **Grab the ground**: look at the ground, hold the left button: the hand reaches down, closes and lifts a lump of the ground (grass on top, dirt and stone below, as it lay); a pit is left. Click: it winds up and throws the lump at the crosshair; a crater where it lands, blocks scattered.
- [ ] **Grab a creature**: look at a cow, hold the left button: it is in the giant's palm. Click: it is thrown at the crosshair and hurt where it lands.
- [ ] **Ocean's Wrath** (slot 2): arms up, then thrown forward: the tsunami rises in front of the giant and rolls away. The giant is not hurt by it.
- [ ] **Koizilla's Domain** (slot 3): a cutscene (from below as the hands go up, then from high behind); walls of glowing water rise in a ring 200 blocks out, 150 high. Walk a mob or a second player into the wall: hurt every half second and pushed back in. Slot 2 inside the domain: refused ("No tsunami rises inside a Koizilla's domain"). After 45 seconds the wall sinks. Cooldown 60 seconds.
- [ ] **Glacier Spikes** (slot 4): look at the ground 60 blocks away: six spikes of ice burst out one after another, leaning different ways, 20-36 blocks long, made of ice blocks. A mob there is hurt and thrown. After about 8 seconds they crumble, leaving nothing. Cooldown 10 seconds.
- [ ] **Water**: walk into the sea: the giant sinks to its waist and moves about three times as fast. Nothing of it shows under the surface (look from under water with a second player or spectator). Where it leaves the water a paler, thicker skin of water clings to it, highest in slow tongues, never above its stomach.
- [ ] **Ending**: sneak three times within a second and a half: the giant falls as water, you stand on the ground (or the water) below, unhurt; your health is the same share of your normal hearts; the view goes back to what it was. Spikes and the domain are gone.
- [ ] Die as the giant, or log out and in: you are an ordinary player again, no giant left, normal health.
- [ ] `/gamerule mobGriefing false`: every move plays, nothing breaks; the grabbed lump is a copy.
- [ ] Config: `koizilla.height` 60 and restart: a smaller giant, its reach and camera fitting.

**2 players**

- [ ] B watches A transform from 50 blocks: La circling, the light, the giant rising. B sees A small in the chest.
- [ ] B sees the giant's punches, smashes, the lump in its hand and its flight exactly where A aims them, and the same spikes and wall.
- [ ] B attacks the giant's foot with a sword and with bending (Fire Stream, Boulder Throw, Water Cannon): A loses health each time. A's own moves never hurt A.
- [ ] A grabs B: B rides in the palm, cannot sneak out, is thrown and hurt where they land.
- [ ] B (avatar, Avatar State, water) inside A's domain: Ocean's Wrath is refused. Outside: B's tsunami hurts the giant but does not carry it.
- [ ] B stands 300 blocks away: the domain's wall and the giant are still drawn; the smash still shakes B's screen a little.
- [ ] Two giants: each can punch the other; neither can grab the other.

**Animation review**

- [ ] (`/bending debug slowmo 0.25` helps.) Punch: the fist is cocked at the shoulder as the trunk winds back, then driven out with the trunk turning into it, held a moment, drawn back; the other fist stays up on guard. The fist arrives when the pit appears.
- [ ] Smash: a lean back with both fists over the head, then the trunk folds over them; the craters appear as the fists land.
- [ ] Grab: an open hand reaches down, closes, lifts to in front of the chest, palm up. Throw: the hand swings up behind the shoulder, whips forward, follows through.
- [ ] Ocean's Wrath and the domain: the arms rise wide and slowly, the head goes back, the mouth opens; the push is both palms forward.
- [ ] Spikes: the right hand sweeps low towards the spot, then jerks up as the ice comes.
- [ ] Standing: it breathes, the crest and barbels sway; walking it leans a little; swimming fast it lies forward with its arms trailing.
- [ ] No pose snaps: every motion starts from and returns to the stance (or the holding pose).
- [ ] The player in `koizilla/transform`: head following the fish, arms opening, head back and arms wide at the dive.

## Requests round 19 (the Koizilla: the new model, the glow, better moves)

Setup as in round 18: `/element @s water`, `/bending creative koizilla @s`, near the sea, best at night (`/time set night`) to see the glow.

- [ ] **The model** (press `B`, then F5 to look at it from the front): a broad koi head sunk between hunched shoulders, an angry brow, slanted white eyes in a dark-blue mask, a white-outlined diamond on the forehead, thin white whiskers sweeping from the upper lip and hanging down like a moustache, a crest of spikes, spots all over, long dripping arms with clawed webbed hands, a swirl of light in the chest with you floating in it, waves curling at its foot. Compare with the three reference pictures.
- [ ] **Solid**: from behind (the normal third-person view) and from every side, no clouds, sky or sea show through the giant's body.
- [ ] **The glow**: at night its eyes, markings, whiskers, crest edges and claws shine and pulse slowly; a light-blue glow runs round its outline; ripples of light run down its body; the ground round its feet and hands is lit. In daylight it is a bright blue giant, not washed out.
- [ ] **Other glows in the mod** (Fire Daggers, Phoenix Dive, a beam clash): their soft light brightens what is behind it; there is no dark haze round them any more.
- [ ] **Camera**: the third-person view is about 86 blocks behind the giant and above it: the crosshair sits just over its crest, its head and shoulders below, above the hotbar; you look over its head at what is in front of it. At view distance 6 the camera comes closer and the giant is not lost in the fog.
- [ ] **Walking** (WASD on land): about twice as fast as before; it heaves with each stride, leans forward, swings its arms; turning, it banks; stopping, it rocks back. Its whiskers swing back when it sets off and swing on when it stops.
- [ ] **Swimming** (walk into deep sea): it swims with a breaststroke; nothing of it shows under the water.
- [ ] **Punch**: a wind-up (the trunk turns away, the fist is cocked by the shoulder), a fast blow, a moment held on the impact, a glowing trail of water behind the fist; a ring of force races over the ground, cracks open, rubble of the struck block flies.
- [ ] **Smash** (look down and click): both arms go up as it rears back, slam down, the body bounces off the ground; two craters, cracks, rings of force, dust rolling out. The fists really reach the ground (it sinks into its column of water to get there) and land in the two craters, on the same moment as the crash. Look at ground far away (shallowly downwards): the smash still lands on the ground, about 48 blocks out at most.
- [ ] **You stay in the chest**: F5 to the front view, then smash, grab low and swim: you stay in the swirl of its chest the whole time; the normal view behind it does not lurch with the blow.
- [ ] **Grab and throw**: the hand opens, closes and lifts; the lump crumbles and drips while held; the throw winds up, whips and follows through across the body; the lump trails debris and water; where it lands: crater, ring of force, cracks, dust. A grabbed cow is held in a swirling bubble of water.
- [ ] **Koizilla's Domain** (slot 3): the walls rise as a thick body of water: a sheer wall on the inside with a white foaming crest, a long slope down outwards to the ground; spray blows off the crest. Swim up the inner wall: you are hurt and pushed back in and down. Walk into the slope from outside: you are hurt and washed back down it. After 45 seconds it slumps outwards and is gone.
- [ ] **Glacier Spikes** (slot 4): hold or tap the key: a new cast every half second, each rising beside the last. A line of frost races through the ground to the spot, then crystal clusters burst out (six-sided spikes with smaller crystals round their feet, blue ice inside, packed ice outside, snow round them), with shards, mist, cracks and a ring of frost. A mob hit is hurt, thrown and slowed. Cast it 40 times quickly: older ice crumbles early; when everything has crumbled nothing is left (no ice, no snow, no water).
- [ ] End the form (three sneaks): every spike and the domain go at once.

**2 players**

- [ ] B watches A from the front: B sees the same new model, solid, with A visible in the swirl in its chest, and the same glow.
- [ ] B sees A's fist trails, rings of force, cracks and rubble; the domain's slope and crest; the frost lines and crystal clusters.
- [ ] B stands on the domain's slope (outside): B is washed back down it. B inside: B cannot climb out.
- [ ] B is grabbed: B sees the bubble of water round themselves, and is carried with the hand when A winds up to throw.
- [ ] B watches A smash from the side: A stays in the giant's chest as it bows, and its fists reach the ground.

**Animation review**

- [ ] (`/bending debug slowmo 0.25` helps.) Nothing snaps: every change of motion blends.
- [ ] Punch: wind-up, fast drive, held impact with a tremble, recovery; the other fist up on guard; the head turned to the target.
- [ ] Smash: rear back with both fists high and the mouth open, slam, bounce, recover.
- [ ] Throw: wind up with the arm back behind the shoulder and the other arm forward, whip, follow through across the body.
- [ ] Domain: arms rise slowly with the fingers opening; while the walls rise the arms tremble and the head shakes as it roars.
- [ ] Spikes: the hand sweeps low and clawed towards the spot, then rips upwards as the ice bursts.
- [ ] Whiskers keep hanging down when the head tilts; they swing after a turn or a stop; the crest sways.
- [ ] Hit it (B with a bow): it flinches, rearing back with its head snapping aside.

## Requests round 20 (the spirit wilds, the library, Koh, the Koizilla's new moves, Fire Jet, fire and air)

Setup: a creative or survival world. `/time set night` helps to see glows. To reach the spirit wilds fast, `/tp @s ~ -220 ~` in the overworld drops you in. Find structures with `/locate structure avatarbending:wan_shi_tongs_library` (and `kohs_lair`, `fog_horn_1`) in the spirit wilds.

- [ ] **Blue fire after death** (`/bending creative bluefire @s`, then die): after respawning every fire ability is still blue.
- [ ] **Hama**: on a night that is not a full moon (`/time set` to a different moon phase) no Hama appears at her village; on a full-moon night she does.
- [ ] **Beam clash**: two fire benders (or you and an NPC) hold Flame Stream at each other: a clash starts; spamming space pushes your beam and you do not jump.
- [ ] **Damage vs mobs**: Fireball a zombie: it takes about twice what a player would. A warden or enderman: about 3.5 times. A player and an NPC bender take the same as before.
- [ ] **Blocks are solid**: pour water next to spirit grass or library sandstone: the water does not wash them away.
- [ ] **Fire** (each fire ability): smooth licking flames, smoke and streaking sparks, no square particles; Fireball a churning ball with a white heart; Flame Guard a ring of fire; Fire Daggers with real flames; scorch marks where fire lands.
- [ ] **Air** (each air ability but Stomp Burst): walls and crescents of wind with streaks; the Twister a spiralling funnel; Wind Sphere and Air Scooter shimmering balls with wheeling bands; Vortex Beam a spiral tunnel; Sky Tempest's launch vortex and the storm round you while hovering.
- [ ] **Beam clash look**: flame curtains and wind bands round a white-hot core, a turning star where they meet, rings racing along, sparks every tick, a surge for every space, a soft blast at the end.
- [ ] **Practice clash outside fighting mode**: with fighting mode off, `/bending creative clash fire`: fighting mode turns on, your Inferno Blast fires, the dummy answers and the clash starts.
- [ ] **Fire Jet flames**: each foot pours out a jet of fire a block or two long (longer when you are fast), white-hot at the sole.
- [ ] **Fire Jet** (fire, the slot where Crescent Kick was): hold: fire out of both feet, you fly where you look, faster and faster up to a cap; let go mid-air: you land without fall damage. Fly into a hillside fast: a crater and a blast; slowly: a small one. Fly into a mob: it is hurt and set on fire.
- [ ] **Koizilla spirit bar** (`/bending creative koizilla @s`, B): a bar over the hotbar runs down; big moves take chunks; at empty you change back.
- [ ] **Hotbar waves**: before transforming, painted waves roll behind the hotbar.
- [ ] **Water Form** (slot 5): you become a mass of water with a blue light inside, its shape always moving (on flat ground a low mound, not a ball: its edge bulges and draws in, its top heaves); scroll: bigger (up to 70 × 40) and smaller (down to 4 × 3); walk at a 1 × 1 hole in a wall: you squeeze through; dive into the sea: only the blue light shows and you see the outline; on land under open sky use it again: the water grows back into the giant. Hit it with a sword: it takes damage.
- [ ] **Whirlpool** (swimming in deep sea): a huge whirlpool opens where you look; boats, mobs and B are dragged round and in, hurt most at the eye; it never takes you.
- [ ] **Spirit Regeneration**: stand still in the sea: the water is drawn into the light and the bar fills (less in shallow water; moving breaks it).
- [ ] **Into the spirit wilds**: dig through the bedrock and fall: after a while you are in a pale-skied world, still falling, and land unhurt on glowing turf. Fly up past y -205: you come out under the overworld's bedrock.
- [ ] **Build limits**: in the spirit wilds you can place and break blocks between y -365 and -216 only.
- [ ] **The land**: rolling plains with ghost grass, lilies and glowing caps, golden dunes, a grey foggy valley with curled stone horns, small ruins.
- [ ] **The Fog of Lost Souls**: the insanity meter appears over the hotbar and fills; walking slows, the view shakes and sways, later warps. At full, POSSESSED: you lose almost half a heart every half second. Eat steak: it drops a fair bit; again: less; cooked cod: hardly; a golden apple: a lot; an enchanted one: all of it. Leave the fog: the meter goes. Lost souls shuffle about head-down.
- [ ] **Potion of Peaceful**: brew awkward potion + moss block: Potion of Peaceful; + a flower: the long one; splash and lingering versions too. Drink it possessed: most of the madness goes and it rises slowly afterwards. Found in shipwreck supply chests, Hama's village, Kyoshi Island, the Fire Nation wreck and the Water Tribe's big ice house chest.
- [ ] **Wild spirits**: walk the plains and the fog: wisps flare and blind you, stags charge, serpents spit ink and bite, watchers blink behind you and drain you, crabs slam the ground. They only notice you close by. `/summon avatarbending:lantern_wisp` (and `hollow_stag`, `ink_serpent`, `mask_watcher`, `stone_crab`) makes one, and the server keeps running when they appear.
- [ ] **Wan Shi Tong's library**: the domed palace in the dunes, the doorway at the back of its south arch. Inside: the great hall, walls of books, four deep wells. Wan Shi Tong stands in the central hall and turns his head after you; right-click him: he introduces himself.
- [ ] **The treasure**: find the four chests in the wells' shelf stacks: maxed netherite gear, a bow, diamonds, golden apples, books, every item saying "Property of Wan Shi Tong's library". Take one: he says a line in the chat; the doorway and the dome opening fill with glowing glyph stone. Try to break it, dig through a wall, place blocks, throw a pearl, eat chorus fruit, put the item in a bundle: nothing works and the seal stays. Craft diamonds into a block: the block is his too. Put everything back: the seal lifts.
- [ ] **The dome**: climb the spiral stair to the dome room: he flies up after you. Right-click him: "take me back": you appear on the overworld's surface above, unhurt.
- [ ] **Treasure never leaves**: (creative) `/give` yourself a library item copied with its mark, or die in the library holding treasure: it goes back to its chest; nothing drops.
- [ ] **Koh's lair**: a cave entrance; inside a huge cavern with a dead twisted tree; a low drone plays. Koh crawls towards you (not straight), circles and whispers in the chat; a heartbeat starts.
- [ ] **The rules**: while he talks, start sprinting from standing: jumpscare (his face fills the screen with a scream), your face is blank, you are blind and cannot eat or drink. Wait 3 minutes: the face comes back. Next time: walk, then sprint (fine); slow to a walk, then stop (fine); flick the mouse (jumpscare); a key flashes in the middle of the screen: press it in time (fine), too late or the wrong key (jumpscare). His face suddenly before yours: do not flinch.
- [ ] **Unmoved**: last through all his lines: he lets you go ("A face like stone").
- [ ] **Questions**: right-click him while he talks: "the nearest library" gives coordinates; as the Avatar, "Tui and La" is a conversation ending with the secret.
- [ ] **The gate**: as an avatar, meditate at the spirit oasis without Koh's secret: Tui and La's light is out of reach; with it: the mini-game opens as before.
- [ ] **Fighting Koh**: hit him before he talks: a boss bar, a roar. Every 12 seconds his mask turns over: the monkey face (fast, blinks away when hit), the monster face (crushing blows, you are thrown), the bender face (keeps away; a cone of fire, an air blast, stone bursting under you, a whirl dragging you in, lightning on marks), his own face (strikes and lunges). Beat him: he sinks into the dark; your face comes back.
- [ ] **Achievements**: the Bending tab has the new ones with their icons; "Avatar of Everything" comes once all the others are done.

**2 players**

- [ ] A breaks through the bedrock: B (still in the overworld) sees A fall away; A arrives alone in the spirit wilds, B can follow.
- [ ] B sees A's insanity: a dark haze round A and A's head twitching when A is far gone.
- [ ] A takes a treasure; B (who took nothing) is sealed in too until A puts it back. A gives the item to B: B carries it, it is still treasure; B dies with it: it goes back to its chest.
- [ ] A has their face stolen: B sees A's blank face plate.
- [ ] Koh talks to A only; B waits; when A is done (or caught) he comes for B.
- [ ] Both fight Koh: the boss bar shows for both, his health is higher with two.
- [ ] B sees A's Fire Jet flames, the water form's light (and, outside the water, its body), the whirlpool, the new fire and air effects.

**Animation review**

- [ ] Fire Jet: a take-off, then a flying pose leaning into the flight.
- [ ] Wild spirits: the wisp bobs and flares, the stag walks with its feet planted and lowers its antlers to charge, the serpent swims through the air and strikes, the watcher drifts and reaches, the crab walks sideways and slams both claws.
- [ ] Wan Shi Tong: breathing and turning his head at rest, turning to you with his beak moving while he speaks, beating his wings flying up and down.
- [ ] Koh: resting, crawling with planted feet, rearing to strike, coiling to lunge, dropping his face to yours with his body arched up behind; his mask turning over at a face change; sinking when beaten.
- [ ] Lost souls: shuffling with heads hanging, twitching now and then.
- [ ] The Koizilla: the whirlpool's stir and the regeneration's gathering.

## Requests round 21 (Koizilla transitions, the whirlpool, the spirit wilds remade, a scarier Koh, water and earth redrawn)

Setup: a creative or survival world, normal difficulty. The remade spirit wilds only show in chunks generated now: use a new world, or go somewhere in the wilds you have not been. `/tp @s ~ -220 ~` in the overworld drops you in; `/locate biome avatarbending:lantern_marsh` (and `elder_grove`, `petal_drifts`, `fog_of_lost_souls`) finds the lands; `/locate structure avatarbending:wan_shi_tongs_library` and `kohs_lair`.

- [ ] **Spirits appear**: walk the plains in the spirit wilds (creative is fine): within a minute spirits come, up to six round you, from 12 to 32 blocks away; they hit hard (about twice round 20).
- [ ] **Lost souls**: stand in the Fog of Lost Souls: grey figures come out of the fog all round you, a new one every second and a half, up to twelve.
- [ ] **Insanity in creative**: in creative, stand in the fog: the meter over the hotbar fills.
- [ ] **The mask watcher** (`/summon avatarbending:mask_watcher ~ ~ ~10`): it hangs still and stares at you; look away and it creeps closer; look straight at it for a second: it is gone, then behind you, striking and draining; then it slips off to stare again.
- [ ] **The full-moon Water Whip**: on a full-moon night, Water Whip: one tentacle on each arm.
- [ ] **Beams against NPCs**: hold Inferno Blast on a fire bender NPC and on Iroh: the NPC loses health far slower than in round 20, Iroh slower still. On a player the damage is unchanged.
- [ ] **No music**: in the spirit wilds, in the Spirit World's meadow and in Koh's lair (also while fighting him) no music plays. The marsh croaks and the grove's trees creak now and then.
- [ ] **The Fog of Lost Souls, rare and big**: fly over the wilds (or `/locate biome`): the fog is a single large grey area now and then (hundreds of blocks across), not patches joined by thin lines.
- [ ] **Never round the library or lair**: at several libraries and lairs (`/locate structure`), no fog within about 200 blocks.
- [ ] **Rivers**: the valleys hold rivers.
- [ ] **The Lantern Marsh**: dark mud and pools of water everywhere (water, never lava; the rivers too), mud islands between them, moon lotuses on the water, glowing lantern reeds at the edges.
- [ ] **The Elder Grove**: giant trees 15 to 25 blocks tall: flared trunks with roots like buttresses, great boughs, glowing crowns, vines hanging.
- [ ] **The Petal Drifts**: pink blossom turf, petals falling, small blossom trees.
- [ ] **The bog lurker** (marsh): only two eyes and a glowing lure on the water; come close: it rises and grabs you, dragging you under, until you hit it hard enough or four seconds pass.
- [ ] **The root warden** (grove): a stump that wakes as you come near; up close it sweeps you away; from further it slams the ground: cracks run to you, then roots burst up round you and hold you.
- [ ] **The petal swarm** (petals): a cloud of glowing moths that settles on you, stings and blinds; hit it: two smaller swarms; hit one: two smaller again; fire burns it fast.
- [ ] **The library in the land**: walk round a library: its dunes slope down into the land on every side, no square cut.
- [ ] **The library's stairs**: climb the stair to the second level without hitting your head; climb the spiral stair in the dome: each corner is a step and a landing.
- [ ] **Koh crawls everywhere** (his lair, non-spectator): he walks the floor, climbs the walls, crosses the ceiling, never stuck in a block, his legs rattling.
- [ ] **Koh in sight**: turn away from him or hide behind a pillar while he stalks you: within about a second he is somewhere you can see him again.
- [ ] **Koh's scares**: over a few minutes in his lair: his face before yours, a leap at the camera stopping a hand from your face, a drop from the ceiling in front of you, the screen flickering black with him closer each time, a whisper behind you (turn round: he is there), bursts of keys.
- [ ] **Jumpscares**: lose to him four times: his face lunges in, strobes, slides in from the side, rises from below.
- [ ] **The dark lair**: inside, the fog closes in black and the edges of the screen dim; whispers, creaks, drips, skittering and breathing all round.
- [ ] **Koh's fight**: a long fight (720 health alone, more with others); every 9 seconds dust falls over someone and he drops from the ceiling there.
- [ ] **The Koizilla into water** (`/bending creative koizilla @s`, B, then slot 5): the camera pulls back as far as the giant's; the giant slumps into a great pool its own size; the camera eases in while the pool slowly draws in to the water form.
- [ ] **Back into the giant** (slot 5 again, open sky): the camera pulls back; the water swells into a tower, the giant's shape forms in it, the giant stands with water running off it.
- [ ] **Ending the form** (three sneaks): the giant slumps into water, seen from far off; the hotbar waves go.
- [ ] **Hotbar waves**: they reach the bottom edge of the screen and show only while you are the Koizilla.
- [ ] **The whirlpool** (swimming in deep sea): a real hole in the sea: no flat water surface inside it, a turning funnel going down to a dark shaft with La's light far below; when it closes the sea is whole again.
- [ ] **Spirit Regeneration** (in the sea, as the giant and as water): thick glowing streams of water rise out of the sea all round, one after another, bulge outwards and pour into La's light at the front of the chest (as water: a fountain into the water mass); beads of light run along them; rings spread on the sea; the light swells.
- [ ] **Water sprites**: Water Whip, Crashing Wave, Water Cannon, Frost Barrage, Tide Shield: soft mist, stretched drops, splash crowns where water lands, foam, steam, tumbling ice shards; no square particles.
- [ ] **Earth sprites**: Boulder Throw, Earth Wave, Sky Crash, Dust Veil and the rest (not Rising Pillar or Stone Armor): grainy dust the colour of the ground, chips of rock; from grass they are earth brown, not green.
- [ ] **Fire Daggers**: as in round 17: the glowing blades, embers at the fists, the old streaks on the stabs.
- [ ] **First person**: Flame Stream and Inferno Blast come from your fists low in the view, with no flat pale shapes in the middle, and you can see what you aim at through your own flames; Water Cannon gathers low between your hands; nothing fills the view when it comes right up to the eye.

**2 players**

- [ ] B watches A turn into water and back: B sees the giant slump into the pool, the pool draw in, the tower swell and the giant form in it.
- [ ] B sees A's whirlpool as a hole in the sea and A's regeneration streams.
- [ ] Both in the fog: lost souls come round each of them; both meters fill.
- [ ] Both in Koh's lair: the lair is dark for both; Koh stalks one at a time and stays in that one's sight.
- [ ] B sees A's water and earth sprites and A's Fire Daggers.
- [ ] A petal swarm on A splits when B hits it; a bog lurker holding A lets go when B hits it hard enough.

**Animation review**

- [ ] The Koizilla melting: the body sinks and spreads into water over about two and a half seconds; the pool draws in smoothly.
- [ ] The regrow: the tower swells, the giant forms in it, the giant stands up wet.
- [ ] The whirlpool's funnel turns; the regeneration's streams flow upward.
- [ ] Koh: crawling on a wall and on the ceiling (his body turned to the surface), his leaps between surfaces, his drop, his leap at the camera; the four jumpscares.
- [ ] The mask watcher's stare, its vanishing and appearing behind you.
- [ ] The bog lurker hiding, rising, grabbing and sinking; the root warden waking, sweeping and slamming; the petal swarm settling, stinging and splitting.
- [ ] Water and earth sprites: drift, stretch, spin, fade.

## Requests round 22 (element entrances, the Potion of Spirit Passage, five new lands, water and earth revamped)

Setup: a creative or survival world, normal difficulty. The new lands, the entrances and the library's softer edge only show in chunks generated now: use a new world, or go somewhere you have not been. `/locate structure avatarbending:water_entrance` (and `fire_entrance`, `earth_entrance`, `air_entrance`) finds the entrances (rare: they can be far); `/locate biome avatarbending:still_mirror` (and `drifting_isles`, `prism_garden`, `glowcap_hollows`, `ink_wash_vale`) the new lands. `/give @s minecraft:potion[minecraft:potion_contents={potion:"avatarbending:spirit_passage"}]` gives the potion (in survival find it in the chests of the Northern Water Tribe's houses).

- [ ] **Koh in his cave**: in his lair, watch Koh crawl for a few minutes (floor, walls, ceiling): no jitter or twitching between surfaces, never stuck in the rock, his body bends along the way he came; in his fight too.
- [ ] **The fog's madness**: walk into the Fog of Lost Souls: the meter jumps up at once with a whisper and a heartbeat, and keeps filling (full in about two minutes); in creative too.
- [ ] **No spirits in the fog**: stand in the fog for a minute: no wild spirits (lost souls still come).
- [ ] **Far fewer spirits**: walk the plains for a few minutes: a spirit now and then, never more than three round you, never right next to you when they appear.
- [ ] **Fire Daggers**: no fire particles round the blades or the fists (the blades themselves are unchanged).
- [ ] **Fire Jet**: crash into the ground at speed: a crater and dust, no black cracks.
- [ ] **The library's edge**: walk off a library's yellow sand into the land round it: the sand thins out in patches, no hard line.
- [ ] **The void without the potion** (survival): `/tp @s ~ -70 ~` below the bedrock somewhere: the void hurts as usual and kills you before you get far; a message says the potion is needed.
- [ ] **Spirit Passage**: drink the potion (four minutes) and drop into the void (`/tp @s ~ -70 ~`): no void damage; you reach the spirit wilds. When the effect runs out in the void, it hurts again.
- [ ] **The potion in the Water Tribe**: open the chests in the Northern Water Tribe's houses (a new world): one sometimes holds a Potion of Spirit Passage.
- [ ] **An entrance**: each of the four: a small temple of its element's stone round a covered well, a 3 by 3 seal of the element's symbol in the floor, a glowing glyph in the ceiling right above it, little motes drifting off it; stepping on the seal shows a hint.
- [ ] **Opening it**: as a bender of the temple's element (`/element @s water`, fighting mode on), stand on the seal, look straight up at the glyph and use your first ability: a ring of light, a column of motes, the seal breaks open with the element's own sound, you drop in. Looking up but not far enough, or using another slot, does nothing.
- [ ] **Refused**: a bender of another element (not the Avatar) tries the same: a dull knock, "this seal answers only to ..."; nothing opens. The Avatar opens all four.
- [ ] **The descent**: you sink slowly down the middle of the shaft (no fall damage); the walls are rough dark rock with chambers and ledges, rings of glowing runes every dozen blocks, crystals of the element sticking out of the walls, glow lichen, hanging glow berry vines, the element's own stones (fire: magma and gilded blackstone; water: ice, prismarine, sea lanterns; earth: moss, emerald ore; air: calcite and pearl lights) and a glow at the bottom.
- [ ] **Through the bedrock**: the shaft goes through the bedrock into the void; with the potion you fall on into the spirit wilds; without it the void kills you.
- [ ] **It closes**: after about ten seconds the seal closes again, but never on someone standing in the opening.
- [ ] **The shaft's rock**: it cannot be broken in survival; in creative it can.
- [ ] **The Way Below**: opening a seal gives the achievement.
- [ ] **The Still Mirror**: a huge plain of pale pearl sand under still water one block deep that mirrors the sky; pearl arches standing alone with lanterns under them; lotuses, glowing reeds.
- [ ] **The Drifting Isles**: islands floating over a lake, their undersides pointed and pale, glowing vines hanging from them, waterfalls pouring off their edges, blossom trees on top.
- [ ] **The Prism Garden**: pale opal ground, leaning spires of see-through crystal in five colours (you can see through them), crystal flowers, sparkles.
- [ ] **The Glowcap Hollows**: dim misty hollows, indigo spore moss, giant glowing mushrooms (no mushroom on top of the library or another building), spores drifting.
- [ ] **The Ink-Wash Vale**: white paper ground over black ink stone, tall black towers with pines on top, crooked black pines, red lilies, drifting ash.
- [ ] **New blocks**: the 16 new blocks are in the creative tab and can be mined.
- [ ] **Water Whip**: one smooth rope of water uncoiling from your hand in a travelling S to a heavy drop at the tip that cracks into foam where it hits; the water round your arm is a spiral; on a full moon the tentacles are smooth too.
- [ ] **Water Cannon**: while charging, a ball of water that heaves and swells, fed by spiralling streams; the shot a thick churning jet with a spiral of water round it and a head of foam.
- [ ] **Tide Shield**: a curved lens of water in front of you, bulging towards the threat, rings rippling out over it, a rolling rim of foam; as it wears the edge tears.
- [ ] **Crashing Wave**: ribbons of water spiral up your legs; the wave is one sheet curling over at its top with foam along its lip.
- [ ] **Icefall**: a heaving ball of water hanging above you frosting over; the mark on the ground a ring of ice crystals; the ice falls as before.
- [ ] **Frost Barrage, Deep Freeze, the Koizilla's ice spikes**: ice as faceted crystals, not boxes.
- [ ] **Water spouts** (the full-moon spout, the Koizilla's water): one twisting column with foam bands and a rolling cup at the top.
- [ ] **Boulder Throw and Sky Crash**: rough faceted rocks, each its own shape, a few pebbles circling a floating one; rock chips and the Stone Fists gauntlets look like real rock too.
- [ ] **Earth Wave and Titan Wall** (the wall as the Avatar in the Avatar State, Earth 1-3: `/element @s avatar`, `/bending debug avatarstate start`): the wave's mound and the wall are built of rough lumpy blocks of earth and rock, each a different shape, no plain boxes.

**2 players**

- [ ] B watches A open a seal: B sees the ring of light, the motes and the seal open, and hears it; B can drop in after A while it is open.
- [ ] B (another element) tries the seal A opened after it closed: refused.
- [ ] Both sink down the shaft together: neither takes fall damage; both are carried down the middle.
- [ ] B sees A's Water Whip, Water Cannon, Tide Shield, Crashing Wave, Icefall and A's boulders exactly as A does.
- [ ] Both in the fog: both meters jump at once.
- [ ] Only one of them drank Spirit Passage: in the void only the other one is hurt.

**Animation review**

- [ ] The Water Whip's travelling wave and the crack at its tip; the cannon's heaving ball and shuddering jet; the shield's ripples and its torn rim; the wave's curl; the spout's twist; the frost spreading on the Icefall drop; pebbles circling a boulder.
- [ ] The seal opening (ring, motes, the breath of the element rising), the slow sink down the shaft, motes off the runes and crystals.
- [ ] Koh bending along his path and turning smoothly.

## Requests round 23 (earth remade, Earth Lift, holy unbreakable entrances, bigger and fuller spirit wilds, the wave, the whip, Koh, creative)

Setup: a creative or survival world, normal difficulty, mob griefing on. The new shrines, the bigger lands and their new growths only show in chunks generated now: use a new world, or go somewhere you have not been. `/locate structure avatarbending:earth_entrance` (and `fire_`, `water_`, `air_entrance`) finds the entrances; `/locate biome avatarbending:prism_garden` (and the other lands) the lands. Earth Lift is earth slot 6 (`/element @s earth`, `/bending debug unlockall`).

- [ ] **Earth Wave**: ride it over grass, then over sand and stone: a mound of the ground's own blocks (grass, dirt, sand, stone) on the block grid, rising in front of you and settling behind; no grey lumps, nothing flickering or floating.
- [ ] **Boulder Throw**: pull one from a lawn, a beach and bare stone: each a rough lump of small blocks of that ground; it flies and breaks into clods of the same.
- [ ] **Stone Wall**: the wall is the world's own blocks as before; the chips and dust are little blocks of the ground.
- [ ] **Stone Fists**: each fist in a block of stone with a cobblestone face; strikes as before.
- [ ] **Earth Lift, ground**: look at the ground and hold right click: a circle shakes and grows to 5 blocks across in about a second and a half (it follows your look); let go: the piece tears out, deepest in the middle, and rises to hang in front of you, following your look; the hole stays.
- [ ] **Earth Lift, short hold**: tap and let go quickly: only a small piece comes up.
- [ ] **Earth Lift, a tree**: look at a log or the leaves of a tree and do the same: the whole tree comes (logs and leaves), however big; a big spruce or a jungle giant too; a house of logs does not come.
- [ ] **Earth Lift, dropping**: right click while holding: it drops, falls, lands with a crash and dust, and its blocks are set into the world where it lands (a tree stands again where it fell, leaves and all); a mob under it is hurt (more for a bigger mass) and knocked aside.
- [ ] **Earth Lift, limits**: hold it until your stamina runs out (or 30 seconds): it falls by itself. Die or leave the game while holding: it falls, never stays hanging. Look at water or air: refused ("no earth").
- [ ] **Earth Lift, griefing off**: `/gamerule mobGriefing false`: nothing is torn out.
- [ ] **The shrines**: each of the four: a domed shrine on a stepped base (plinth, terrace with processional ways and lamp posts, the dais), twelve pillars, a drum of coloured windows, a tall ribbed dome with a spire and a lit finial; the seal in the dais in a halo of light, spokes, braziers, lanterns on long chains; guardian posts at the four ways up; banners; the element's garden in the corners. It sits level in the land.
- [ ] **The glyph**: on the seal, look straight up: the glyph shines at the dome's crown in a ring of runes; opening the seal still works as before (look up, first ability) and its light rises to the glyph.
- [ ] **Unbreakable**: try to break the shrine's blocks, the seal, the glyph and the tunnel's walls, crystals and vines: in survival and in creative nothing breaks ("The way below is sacred"). Earth bending (Earth Lift, Earth Wave) leaves it; TNT next to it leaves it whole; a piston cannot push it.
- [ ] **No bedrock under the tunnel**: open a seal and look down, or fly down the shaft: it opens into the void at the bottom, no floor of bedrock.
- [ ] **An older entrance** (a world from round 22): opening its seal clears the bedrock at the bottom of its shaft.
- [ ] **Spirit Passage needed**: without the effect, drop through an open seal or below the bedrock (`/tp @s ~ -70 ~`): you die in the void and never reach the spirit wilds (in creative too); with it you arrive.
- [ ] **Crashing Wave**: on land and on water: a breaking wave (a long back, the crest curling over into a lip, foam along it, white water where it meets the sea), lower towards both ends with no flat sides; nothing lies flat on the water.
- [ ] **Frost Barrage**: the spikes lying on the ground after a toggle-off melt in about a second.
- [ ] **Full-moon Water Whip in first person** (`/time set 18000` on a full moon, or `/bending debug moon force`): each lash comes out of the tentacle on your arm and reaches to the crosshair, not out of the arm.
- [ ] **Koh walking**: watch him crawl about his lair, round corners and up walls: one body bending along his path, never two halves.
- [ ] **Creative**: in creative, the fog's meter stays empty; Koh never takes your face; no keys, scares or tests (he only talks).
- [ ] **Wan Shi Tong's library**: far rarer (`/locate structure avatarbending:wan_shi_tongs_library` finds one much further away).
- [ ] **Bigger lands**: walk the spirit wilds: each land goes on about twice as far as before; the Fog of Lost Souls is rare (often thousands of blocks away; `/locate biome avatarbending:fog_of_lost_souls`).
- [ ] **Prism Garden**: crystal trees with crowns of other colours, crystal geodes (craters lined with crystal), shard fields, great spires, crystal arches with soul lanterns, many crystal flowers.
- [ ] **The other lands**: plains (standing stones, rare stone circles, springs, fallen trunks), dunes (hoodoos, giant ribs, bleached trees, cairns), fog (dead trees, cairns), marsh (stone lanterns by the water, small glowing trees, fallen trunks), grove (fallen elders, springs, mossy circles, lanterns), petals (vermilion gates, springs, lanterns), mirror (lone pillars in the water), isles (standing stones, fallen trunks), hollows (fallen stems, glowing springs), vale (vermilion gates, black lanterns, cairns). None of them on a building's roof or cut into the library or Koh's lair.
- [ ] **Turf**: a structure in grassland (a village of Hama's, the tea camp) has grass round its edge, not a ring of plain dirt.

**2 players**

- [ ] B watches A lift a piece of ground and a tree: B sees the circle shake, the mass rise, hang and follow A's look, fall and land, and hears it.
- [ ] A drops a mass on B: B is hurt and knocked aside.
- [ ] B tries to break a shrine block while A watches, and A tries too: neither can break it.
- [ ] Both drop through an open seal, only A under Spirit Passage: A reaches the spirit wilds, B dies in the void.
- [ ] B sees A's Earth Wave, boulders, Stone Fists and Crashing Wave exactly as A does; B sees A's full-moon whip lash from A's tentacle.

**Animation review**

- [ ] Earth Lift: the crouch gripping the ground (trembling) while the circle grows, the heave up over the head as it tears out, the braced carry with the slow strain, the throw down as it drops.
- [ ] The Earth Wave's mound rising and settling block by block; the boulder lump; the gauntlets on the fists through a punch combo.
- [ ] Crashing Wave: the crest curling and pitching over; the rear-up and collapse against a wall.
- [ ] The full-moon whip's tentacle reaching to the crosshair on each strike.
- [ ] Koh's body following his head through turns and onto walls.

## Requests round 24 (the lite edition: no Koizilla, no spirit wilds)

Setup: the lite jar (`avatarbending-lite-*.jar`) alone in the mods folder (not together with the full jar), a new world.

- [ ] **The name**: the mod list shows "Avatar Bending Lite".
- [ ] **No spirit wilds**: `/tp @s ~ -80 ~` under the bedrock (survival): the void kills you, you never land anywhere; no "Spirit Passage" warning.
- [ ] **No entrances**: `/locate structure avatarbending:water_entrance` (and the other three): unknown structure.
- [ ] **No potions of the wilds**: the creative inventory's potions, splash and lingering potions and tipped arrows have no Spirit Passage or Peaceful; the Water Tribe's, Hama's, Kyoshi Island's and the wreck's chests have none.
- [ ] **No spirit wilds blocks** in the creative tabs (spirit turf, prism crystal, library bricks and the like).
- [ ] **No Koizilla**: `/bending creative` offers no `koizilla`; the Controls have no Koizilla key.
- [ ] **Achievements**: the Bending tab has no The Way Below, Into the Wilds, Koh's, the library's, the fog's or the Koizilla's achievements; A Fair Trade (Tui and La) is there; "every achievement" is reached without the missing ones.
- [ ] **Tui and La**: meditate as before; the way to Tui and La opens without having talked to Koh.
- [ ] **Everything else as in the full jar**: bending, Earth Lift, the structures, NPCs, Hama and Iroh, the Spirit World.

**2 players**

- [ ] Both with the lite jar on a lite server: everything works as in the full jar apart from the left-out parts.
- [ ] A player with the full jar cannot join a lite server (the game says the mods differ): use the same jar on both sides.

**Animation review**

- [ ] Nothing new to review; spot-check a few moves of each element in the lite jar (they are the same as in the full jar).

## Requests round 25 (the earth's first looks back, fire over ice)

- [ ] **Boulder Throw, Stone Fists, rock chips**: they look as in the mod's first versions (round 20), with the game's own dust and crumbs.
- [ ] **Titan Wall** (Avatar, earth 1-3): the wall looks as in round 20.
- [ ] **Earth Wave**: still round 23's wave of blocks of its ground with a torn surface.
- [ ] **Earth Lift**: still tears out the real blocks and carries them.
- [ ] **Fire over ice**: on a frozen lake, shoot Fireball, Flame Stream and Fire Daggers across the ice in daylight and at night: the fire shows whole in front of the ice, not only where grass is behind it. Same over water and through stained glass.
- [ ] **Air over water**: Air Blast over water shows whole.

**2 players**

- [ ] The second player watches the first shoot fire over ice and throw boulders: both see the same.

**Animation review**

- [ ] Boulder Throw, Stone Fists and Titan Wall look right with their animations (the old looks on the current moves).
- [ ] Fire moves over ice and over grass look the same apart from the ground.

## Requests round 26 (Fire Jet like a flying hero)

- [ ] **Flying pose**: hold Fire Jet in third person and fly level: you lie along the flight, right fist forward, left arm at your side, legs behind, the fire out of your soles behind you.
- [ ] **Diving and climbing**: look down while flying: you dive head first; look up: you turn upright into the climb.
- [ ] **Hover and take-off**: right after take-off and when slow you stand upright and stretch out as you speed up; no snapping.
- [ ] **Steering**: the flight goes where you look and turns quickly; crashes still make their crater.

**2 players**

- [ ] The second player watches the first fly: same pose and jets from the soles; an NPC firebender on Fire Jet flies the same way.

**Animation review**

- [ ] The head looks ahead (not at the ground) while lying, the arms and legs don't jitter, the blend from upright to lying is smooth.

## Requests round 27 (bending exp from vanilla exp, the first ability free, Water Whip first, the trials of the Avatar)

- [ ] **Vanilla exp**: kill a mob, mine coal, smelt something, `/xp add @s 50`: the bending exp in the skill tree rises by the same amount each time.
- [ ] **The first ability free**: a new bender of each element has its slot 1 ability at 0 bending exp (no unlock toast for it); the next ability needs exp as before.
- [ ] **Passives**: in the skill tree, Water Spout shows as coming with waterbending (like Water Bond), not as ability 1; a new waterbender can double jump in deep water at once.
- [ ] **Water Whip first**: a new waterbender has Water Whip in slot 1, Tide Shield where Water Whip was; an old save (from round 26) has the two swapped too after joining.
- [ ] **The recipe**: the dragon egg in the middle of a crafting table, a diamond above, below, left and right gives the Potion of Trials (one bottle; it does not stack).
- [ ] **Refusals**: drinking it as the Avatar, or without an element: a message, the potion stays.
- [ ] **Arriving**: drink it: you are in a square holy hall with four gates of coloured light (air, water, earth, fire); your inventory and effects are gone; about 2.5 seconds later the orb talks to you (its voice blips high and bubbly; it giggles).
- [ ] **No**: say no: you are back where you drank, with every item and effect, the potion gone; the dragon egg is back on top of the End's exit fountain.
- [ ] **Walking off**: press Esc in the middle of the orb's speech: it sulks and asks again a few seconds later.
- [ ] **Yes**: the gates open (a choir and grinding stone); walk into any gate: you are in its trial, the orb is at the start and explains above the hotbar while you can move.
- [ ] **Nothing works in the trials**: no bending (a message), no fighting mode, no placing or breaking blocks, no eating, no attacking; you take no damage and do not get hungry. A creative player in the trials cannot build either.
- [ ] **The orb is always there**: in every trial's start and back in the hall the orb floats at its spot, also when you go straight from one trial into the next. If it is ever missing, the server log has a line starting "Trial orb" saying how it went (it should come back within a second): report that line.
- [ ] **Talking to the orb in a trial**: "Take me back to the hall" returns you to the hall (the gate of that trial still open); "Quit the trials" takes you home with your items, the potion gone, the egg back; "I'll keep going" closes the box.
- [ ] **Air, the wait**: walk into the air gate: "The orb looks for a patch of open sky..." shows above the hotbar (again every two seconds) while the course's chunks are made, usually a few seconds; then you are on the platform. On a world where no course can be made in two minutes (`trials.air.searchTimeoutTicks`), you stay in the hall, are told so, and can walk into the gate again.
- [ ] **Air**: you stand on a small platform high in the sky with an elytra on and rockets in hand. Fly through the gold ring, the next one turns gold; the course is twelve rings. Miss a ring, touch a block or water, or fly far off: back on the platform with fresh rockets. Try to drop the elytra or the rockets (Q, dragging out of the inventory): they stay. The last ring: back in the hall, the air gate sealed with light, the elytra and rockets gone.
- [ ] **Water**: walk into the pool: the water ripples and after about half a second it carries you back to the start. Sneak across, weaving round the half walls: you reach the far gate and pass. Jumping in the pool stirs it a lot.
- [ ] **Earth**: climb the spiral of stones to the top platform: about 45 seconds without falling; falls do no damage; the orb says something when you fall back to the floor; the top platform passes the trial.
- [ ] **Fire**: step onto the grid: all squares but one flicker red; stand on the safe one when the fire roars up: round 1 of 8. Stay on a red square: caught, back to the start at round 0. Eight rounds pass the trial.
- [ ] **All four**: after the fourth trial you are back where you drank, the Avatar (toast, the four elements spiralling round you), bending exp 0, the slot 1 element is the one you had (its passive works), a blue flame stays blue. Six new achievements.
- [ ] **Losing the potion**: throw it into lava, blow it up, or let it despawn (5 minutes on the ground), in the overworld, with nobody in the End: the dragon egg comes back on the fountain (go and look; the server log says "The dragon egg is back on the End's fountain"). With an egg already there, no second one.
- [ ] **Logging out in a trial**: join again: you are in the hall, your items still kept safe; leave the trials: everything back.
- [ ] **Lite jar**: the trials work the same in the lite jar.

**2 players**

- [ ] Two players drink a potion each (two eggs: use creative to get the second): each has a hall of their own and an orb that only talks to them; neither sees the other's rooms.
- [ ] The second player watches the first drink: the first vanishes in a flash with a sound; coming back, they appear with the same flash.
- [ ] One player in the air trial: the course is far out in the overworld's sky (2,000 to 20,000 blocks from the world's middle). A second player who flies there sees the platform, the rings and the orb, but the rings only count for the player in the trial, and the second player is never put back on the platform.

**Animation review**

- [ ] The orb bobs and breathes, bounces while it talks, two motes circle it; its portrait in the dialogue box has a happy face.
- [ ] The air trial's next ring pulses gold with a soft veil inside; passed rings fade; the course can be seen from the platform.
- [ ] The veils' light drifts upwards; open veils are brighter than closed ones; sealed veils are white stone with gold and the element's colour.
- [ ] The still water's light moves slowly; ripples spread from your feet when you move too fast; the splash when it carries you back.
- [ ] The fire tiles flicker red, then burn with flames, sparks and smoke; the safe square glimmers.

## Requests round 28 (Water Whip and Tide Shield switched, vanilla exp only a little)

- [ ] **Water Whip first**: `/element @s water`, then `/bending debug xp set 0`: Water Whip is in slot 1 (tap right click draws it, left click lashes) and a hold of slot 1 does nothing; `/bending debug xp set 40`: Tide Shield unlocks (a toast) and appears in slot 2 (hold right click raises the wall).
- [ ] **An old world**: a waterbender from round 26 or older joins with this jar: Water Whip in slot 1, Tide Shield where Water Whip was.
- [ ] **A little exp**: open the skill tree (K) and note the bending exp; `/xp add @s 50`: it rises by 10; kill a zombie: by about 1.
- [ ] **At most 50 a day**: `/xp add @s 1000` twice: the bending exp rises by 50 in all (from the start of that 20 minutes of play), not 400; after 20 minutes of play it counts again.
- [ ] **Not a bender**: a player who has not chosen an element picks up orbs: no bending exp (the skill tree shows none once they choose).
- [ ] **The config**: with a config file from round 27 that still says `"vanillaExpFactor": 1.0`, the game uses 0.2 (a value you changed yourself stays).

**2 players**

- [ ] Two benders pick up the orbs of the same fights: each gets a fifth of what they picked up, and the 50 a day is counted for each player on their own.

**Animation review**

- [ ] Nothing new to look at: Water Whip's draw and lash and Tide Shield's wall look as before, in slots 1 and 2.

## Requests round 29 (the classic jars: no trials, the Avatar picked on the selection screen)

Setup: the classic jar (`avatarbending-classic-*.jar`) or the classic lite jar (`avatarbending-classic-lite-*.jar`) alone in the mods folder (not together with another of the jars), a new world.

- [ ] **The name**: the mod list shows "Avatar Bending Classic" (or "Avatar Bending Classic Lite").
- [ ] **The Avatar card**: a new player gets the element selection screen (or presses G): five cards, Air, Water, Fire, Earth and the Avatar. Pick the Avatar, read it, press the button: you are the Avatar (the skill tree shows the Avatar's path; slot 1 chooses the main element). Pressing G again says you have already chosen.
- [ ] **No trials**: a crafting table makes nothing from the dragon egg with four diamonds round it; the creative "Ingredients" tab has no Potion of Trials; `/execute in avatarbending:trials run tp @s 0 100 0` is refused (no such dimension).
- [ ] **A potion from elsewhere**: as a bender, `/give @s avatarbending:potion_of_trials` and drink it: the message says the classic edition has no trials, the trials' refusal sound plays and the bottle stays in your hand; nothing else happens.
- [ ] **Achievements**: the Bending tab has no The Trials Begin, On the Wind, Still Waters, The Long Climb, Through the Fire or The Avatar Reborn; Avatar of Everything comes once all the others in the tab are earned.
- [ ] **The rest of rounds 27 and 28 is there**: vanilla orbs give a little bending exp (`/xp add @s 50`: 10 more); every element's slot 1 ability works with no exp; water's slot 1 is Water Whip and slot 2 gets Tide Shield at 40 exp; Water Spout with a double jump.
- [ ] **A world from the full jar**: with the full jar, drink a Potion of Trials and quit while in the hall; open the world with the classic jar: you are back where you drank, with all your things and effects.

**2 players**

- [ ] Both with the same classic jar on a classic server: one picks the Avatar on the selection screen and the other an element; both bend as usual and see each other's moves and the Avatar's.
- [ ] A player with another of the jars (full, lite) cannot join a classic server (the game says the mods differ): use the same jar on both sides.

**Animation review**

- [ ] Nothing new to look at: drinking a refused Potion of Trials shows the normal drinking and nothing after it; spot-check the Avatar's moves of a few elements in the classic jar (the same as in the full jar).

## Requests round 30 (no trace of what a jar leaves out)

Setup: one of the jars alone in the mods folder (never two of them together), a new world in creative with cheats on. "Lite" means the lite and the classic lite jar (no Koizilla, no spirit wilds); "classic" means the classic and the classic lite jar (no trials of the Avatar).

- [ ] **`/summon`**: type `/summon avatarbending:` and look at the suggestions.
  - Lite: no `koizilla`, `koi_body`, `koi_chunk`, `koi_water`, `whirlpool`, `koh`, `wan_shi_tong`, `lost_soul` or wild spirit (lantern wisp, hollow stag, ink serpent, mask watcher, stone crab, bog lurker, root warden, petal swarm). `/summon avatarbending:koh` says the entity is unknown.
  - Classic: no `trial_orb` or `trial_ring`.
  - The benders, Hama, Iroh, the Kyoshi Warriors and the effects of the moves are still there.
- [ ] **`/give`**: type `/give @s avatarbending:`.
  - Lite: none of the spirit wilds' blocks (glowcap, elder log, lantern reed, library bricks, Koh's stone, the entrance seals and stones), no library treasure, no spirit marker.
  - Classic: no `potion_of_trials` and no trial tiles, veil or water.
- [ ] **Potions and effects**:
  - lite: `/effect give @s avatarbending:` offers only Burn Out and Wet, the brewing stand makes no Potion of Peaceful, and the Water Tribe's chests hold no Potion of Spirit Passage;
  - the creative tabs and the inventory search ("koh", "spirit passage", "peaceful", "trials", "koizilla") find nothing of the left-out parts.
- [ ] **Other commands**:
  - lite: `/bending creative koizilla @s` does not exist (the suggestions after `/bending creative` have no `koizilla`); `/execute in avatarbending:spirit_wilds run tp @s 0 -100 0` is refused (no such dimension); `/locate structure avatarbending:` offers no library, Koh's lair, fog horn, spirit ruin or entrance;
  - classic: `/execute in avatarbending:trials run tp @s 0 100 0` is refused.
- [ ] **Achievements**:
  - lite: the Bending tab has none of the spirit wilds' achievements (The Way Below, Into the Wilds, Lost in the Fog, He Who Knows, Face to Face and the others) and no Koizilla achievement;
  - classic: none of the six trial achievements;
  - Avatar of Everything comes once all the others in the tab are earned.
- [ ] **Keys**: lite: the controls list has no Koizilla key.
- [ ] **The jar itself**: open the jar as a zip file. Lite: no path or file name contains `koizilla`, `wilds`, `koh`, `library` or `entrance`. Classic: none contains `trial`. The full jar still has them all.
- [ ] **The config file**: play a world once with the full jar, close the game and start it with the lite jar. The log says "Config: 8 settings this version does not have were taken out of avatarbending.json." `config/avatarbending.json` has no `koizilla`, `spiritWilds`, `entrances`, `fogOfLostSouls`, `spirits`, `library` or `koh` section any more. A setting you added yourself (any name the mod never had) is still there. Back with the full jar, those sections come back with their defaults.
- [ ] **A player saved somewhere the jar does not have**:
  - with the full jar, drink a Potion of Spirit Passage, fall through the bedrock into the spirit wilds and quit there;
  - open the world with the lite jar: you wake at your spawn point (or bed) with the message "The place you were in is not part of this world any more. You wake up at your spawn point.";
  - the same with a classic jar for a player who quit inside the trials (their kept things are lost there: see PROGRESS.md);
  - a player saved in the overworld, the Nether or the End is never moved.
- [ ] **The full jar is unchanged**: the Koizilla (`/bending creative koizilla @s`, B), a fall into the spirit wilds, Koh, the library and the trials work as in rounds 27 to 29.
- [ ] **The oasis seal**: in a world where the Northern Water Tribe generates, the server log has no "Tried to load a block entity for block Block{avatarbending:oasis_seal}" lines; the moon seal still reads its riddle, opens from inside and closes again after a while.

**2 players**

- [ ] Both with the same lite (or classic lite) jar on a server of that jar: both bend, see each other's moves, and neither has anything of the left-out parts in `/summon`, `/give` or the creative tabs.
- [ ] A player with a different jar (for example the full jar against a lite server) cannot join: the game refuses because the mods' registries differ. Use the same jar on the server and every player.
- [ ] A friend saved inside the spirit wilds on a full-jar server, when the server switches to the lite jar, joins at their spawn point with the message; the other player who was in the overworld stays where they were.

**Animation review**

- [ ] Nothing new to animate. Check that the extension split changed nothing you can see:
  - **full jar**: the Koizilla's transformation, its far camera, the waves round the hotbar, its spirit bar where the stamina bar was, and the whirlpool;
  - **full or classic jar**: Koh crawling, the fog's grey and the insanity vignette in the Fog of Lost Souls, Wan Shi Tong's talk box;
  - **full or lite jar**: the trials' orb and its talk box, the air trial's rings;
  - **every jar**: the bending HUD, the stamina bar and the camera are drawn as before.

## Requests round 31 (the basic moves new from scratch to look at, the owner's selection screen and ability symbols)

Setup: a world in creative with cheats on, by day. `/element <you> <element>` gives an element, `/bending debug unlockall` every ability, `/bending creative nostamina true` and `/bending creative nocooldowns true` free bending. Do every move three times: in first person, from behind (F5 once) and from the front (F5 twice). `/bending debug moon force` and `/bending debug noon force` give the full moon and noon (`auto` ends them), `/bending debug slowmo 0.3` slows the body motions down (`off` ends it).

**The new screens**

- [ ] **Element selection** (a new world, `G`): the screen looks like your own picture: the painted sky, "Avatar Spiritbound", five framed cards. Move the mouse over the cards: the one under it gets a bit bigger and lifts, the others go back. Below the cards stands what that element is good at.
- [ ] **Picking**: click a card: the whole screen gets that element's colour; the button below says "Become ...". Click another card to change your mind; nothing is chosen until you press the button. The arrow keys and Enter work too.
- [ ] **Sizes**: the screen looks right in a small window, full screen and at GUI scales 1 to 4 (Options, Video Settings): nothing overlaps, letters are sharp.
- [ ] **Ability symbols**: the hotbar in fighting mode, the skill tree (`K`), the hotbar tab and the toast of a new ability all show the symbols of your own sheet, sharp, in round slots. Under the full moon waterbending shows its violet ones, at noon Inferno Blast its noon one.

**The moves**: each does what it did before; only the look and the body motion are new.

- [ ] **Fireball, Flame Stream, Inferno Blast**: a comet that tears into tongues; two strands of fire that twist into one; a huge one with golden wheels at the fists, and a sun behind them at noon. In first person the fire leaves your fists and you still see where you aim.
- [ ] **Fire Jet**: a jet from each sole, a bow wave of flame round you at speed, flown lying like a flying hero.
- [ ] **Flame Guard, Fire Slam**: a wheel of burning crescents; a gathered sun, then a crown of fire where it lands.
- [ ] **Fire Bow**: two blades of light wrapped in flame; both hands on it in first person; the arrow grows while you draw; the shot is a thin beam that cools in the air.
- [ ] **Fire Daggers**: long thin blades of gold light along your forearms, no sparks round them; four different stabs.
- [ ] **Ember Skin**: stand in fire or lava as a firebender: fire winds round you; in first person it only licks up in the lower corners.
- [ ] **Blue fire** (`/bending debug bluefire true`): every fire move is blue, sparks and light too.
- [ ] **Water Whip**: a long ribbon that cracks at its tip on a left click; full moon: two tentacles, and yours reach the crosshair.
- [ ] **Tide Shield, Deep Freeze**: the symbol's plate standing in the air; a snowflake that springs open and clear ice with crystals round the victim.
- [ ] **Crashing Wave**: charge and let go: a breaker with a crest of foam and a hollow face; you stand on it like a surfer; it leaves a thin sheet of water with an edge of foam that dries. At its end it breaks.
- [ ] **Icefall, Frost Barrage**: a whirl that grows spikes and comes down; two-toned lances on a ring of frozen water, gone from the ground within a second.
- [ ] **Water Cannon, Water Spout**: a ball between your palms that pours out as a wound jet; a waisted pillar with ribbons.
- [ ] **Full moon**: all water moves are violet with golden stars: a shield with six turning arms, a second wave, twin twisted beams and spouts, three great spikes. The water is not dark at night.
- [ ] **Gust, Gale Slash, Staff Slash**: strokes that wind and end in curls; crescents with brushed wings.
- [ ] **Vortex Beam, Twister, Wind Sphere, Air Scooter, Sky Tempest**: a tunnel of rings; loops of brushed wind; three tilted rounds you can see through; a wound-up ball under you; a pinwheel of four arms.
- [ ] **Stomp Burst**: eight rays over the ground, cracks that shine and follow the steps in the ground, and half a second later the thick white dust nobody but you can see through.
- [ ] **Stone Wall, Rising Pillar, the bridge**: pillars side by side; one great pillar under you; look ahead and stones roll up and lock into a bridge that comes towards you, together with the real blocks (never after them). Try it on grass, stone, sand and snow: they are made of what lies there.
- [ ] **Boulder Throw**: a square block torn out with its turf, small blocks circling it; in first person your view stays free while you hold it.
- [ ] **Stone Armor, Stone Fists, Dust Veil**: a suit of hewn stones flying up onto you; great fists of blocks; a heaped-up cloud.
- [ ] **Earth Lift, Earth Wave**: the ground comes out in a ring of light and lands again with its blocks; the ground rises under you like keys being played.
- [ ] **Light Step**: fall from 8 blocks as an airbender: a soft swirl under your feet.
- [ ] **Fire over ice, water and glass**: shoot fire across a frozen lake, the sea and through a glass wall: it shows whole in front of them, and is seen through what stands before it.
- [ ] **Video settings**: Fast, Fancy and Fabulous graphics (Options, Video Settings, improved transparency on and off): water, wind and light look the same.
- [ ] **What was not touched** still works and looks as it did: lightning, bloodbending, the Avatar State's giant moves, the Koizilla (full and classic jars).
- [ ] **Speed**: the frame rate (F3) in a fight with two or three benders is about what it was with the previous jar.

**2 players**

- [ ] Each watches the other do every move: the same shapes, starting from the other's hands, at the right moment; also from 60 blocks away.
- [ ] The other one's legs keep running when they bend while running, and stand in the move's own stance when they stand still.
- [ ] Watch the other ride a Crashing Wave and an Earth Wave: they stand on it. Let them raise a Rising Pillar with you close beside them: whoever it carries stands on top of the stone for the other, not in it.
- [ ] Stomp Burst and Dust Veil: the other one cannot see through the dust, its bender can.
- [ ] A beam clash (Inferno Blast against Water Cannon; alone: `/bending creative clash water`): two streams press into one knot of light, it moves with the pushes, and the winner's breaks through.
- [ ] An NPC bender of each element uses the same new looks and motions.

**Animation review**

- [ ] Each of the 83 new motions (`/bending debug animtest <ability id>`, or an animation's own id such as `air/gust`): the blow comes on the frame the fire, water, wind or stone leaves; the hips and feet move with it; no arm bends through the body.
- [ ] Two moves right after each other: the body goes from one into the next without standing up in between.
- [ ] Look up and down while bending: the arms follow for the time of the blow, then come back.
- [ ] First person: both arms come in from below, never cover the crosshair, and the hands are where the fire or water is.
- [ ] The boulder is carried with both arms up while you walk; the wave's rider stands low with the arms out.
