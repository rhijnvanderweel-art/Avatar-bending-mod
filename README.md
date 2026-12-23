# Avatar Bending (Minecraft 26.3, Fabric)

A Fabric mod based on *Avatar: The Last Airbender*. Choose an element and learn to bend it: air, water, fire, earth, or become the Avatar and master all four. It adds sub-bending (lightning and bloodbending), the Avatar State, hostile benders, the waterskin, the wind staff and ancient scrolls, four structures to find, and a small Spirit World where Tui and La wait.

Everything is server-authoritative and built for multiplayer: other players see your bending, poses and effects, and hear your sounds.

> **Status.** All twelve planned phases are implemented and every build passes on GitHub Actions, including a dedicated-server test that starts the game, generates the structures and runs every ability (see *Testing* below). It has **not been played in the game client yet**: animations are marked "implemented, not visually verified" and sounds "implemented, not heard" in `PROGRESS.md`. All textures and sounds are generated placeholders (listed in `ASSETS_TODO.md`).

---


**Four versions** (decisions 132, 137 and 138): every release has four jars.

| Jar | Name in the mod list | What it has |
|---|---|---|
| `avatarbending-*.jar` | Avatar Bending | The whole mod. |
| `avatarbending-lite-*.jar` | Avatar Bending Lite | Everything except the Koizilla and the spirit wilds under the bedrock (no Fog of Lost Souls, Wan Shi Tong's library, Koh, wild spirits, element entrances or Potions of Spirit Passage and Peaceful); the Spirit World of Tui and La stays, and reaching Tui and La needs no secret from Koh. |
| `avatarbending-classic-*.jar` | Avatar Bending Classic | The whole mod without the trials of the Avatar (no Potion of Trials, no trials, none of their six achievements): the Avatar is picked on the element selection screen, beside the four elements. |
| `avatarbending-classic-lite-*.jar` | Avatar Bending Classic Lite | The lite version without the trials of the Avatar. |

Put one of them in the mods folder, not more, and the same one on a server and its players.

A smaller jar holds **nothing** of what it leaves out (since round 30). Those creatures, blocks, items, potions and
effects do not exist there: they are not in `/summon`, `/give` or any other command, nor in the creative tabs. Their
textures, sounds, texts, achievements, settings and code are not in the jar at all. Settings an earlier jar had and
this one does not are taken out of `config/avatarbending.json`. A world moved to a smaller jar loses those things the
way it would with any removed mod. A player who was inside the spirit wilds or the trials wakes at their spawn point.

## Installing

You need:

- Minecraft Java Edition **26.3**
- **Fabric Loader** 0.19.5 or newer
- **Fabric API** 0.164.0+26.3
- Java 25 (the official launcher brings it)

Put `avatarbending-<version>.jar` and Fabric API into your `mods` folder. In multiplayer (LAN, a dedicated server, Essential), the server and every player need the mod.

The jar of every commit is on the repository's **Actions** page: open the latest green "build" run and download the `avatarbending-jar` artifact.

---

## Getting started

1. Join a world. A chat line tells you to press **G** to choose your element.
2. Move over the five cards (Air, Water, Fire, Earth and the Avatar: the one under the mouse comes forward), click the one you want, then press **Become …**. The choice is permanent (an operator can change it with `/element`). Then choose how your hotbar works: **keys** (number keys 1–7 cast abilities, the mouse wheel moves through your items) or **scroll** (keys and wheel select a slot, right click casts); you can change it later in the skill tree's settings.
3. Press **R** to enter fighting mode. Your hotbar turns into the bending bar: seven ability slots, your stamina bar and your element's badge. Your normal hotbar moves to the side (Alt + mouse wheel still changes the held item).
4. Select a slot with **1–7** (or the mouse wheel) and **right click** to bend. Some abilities are a tap, some you hold, some you charge and release, some you switch on and off.
5. Bending earns bending exp, and ordinary experience helps a little: every 5 points of vanilla experience you pick up (orbs from mobs and ores, smelting, trading, breeding, fishing) give 1 bending exp, at most 50 in each Minecraft day of play. New abilities unlock as you go; press **K** for the skill tree to see them, read what they do and place them in your fighting hotbar.

### Controls

| Key | Default | What it does |
|---|---|---|
| Fighting mode | `R` | Bending bar on / off |
| Skill tree | `K` | Skill tree, fighting hotbar layout, your keys, settings |
| Choose element | `G` | Element selection (only while you have none) |
| Ability slots | `1`–`7`, mouse wheel | *Keys* scheme: cast the ability (click abilities need an empty hand); the wheel moves through the item hotbar on the left. *Scroll* scheme: select a slot, right click casts; bending comes first, whatever is in your hands (food, a shield, a bow) |
| Seismic menu | crouch + `↑` | Earth: choose whom seismic sense shows |
| Become the Koizilla | `B` | Transform (if you were granted the form); sneak three times to end it |
| Sub-element bar | `↑` / `↓` | Switch to your 2-slot lightning / bloodbending bar and back |
| Sub-element slots | `←` / `→` | Pick sub-slot 1 or 2 |
| Right click | | Bend with the selected slot (tap, hold, charge or toggle) |
| Left click | | A toggle's own action (Fire Daggers and Stone Fists strike, Boulder Throw throws, …) |

With food, a bow, a shield or another usable item in hand, right click uses the item as usual. Every bending key is in Options → Controls under "Avatar Bending".

### Stamina, cooldowns and burn-out

Every ability costs stamina (held abilities drain it while held); it refills when you stop bending for a moment. Running completely empty causes **burn-out**: you cannot bend for a while. Each ability has its own cooldown, shown on its slot. Burn-out can be turned off with the game rule `avatarbending:do_burn_out`.

**Damage.** Bending ignores armour, so against players and benders it deals modest damage (nobody is one-shot). Against creatures it hits twice as hard, against big game (wither, ender dragon, warden, elder guardian, enderman, ravager, iron golem...) three and a half times, and even harder against creatures with a lot of health (`combat.mobs`).

---

## The elements

**How bending looks.** Every move of the four elements is drawn in the style of its symbol: bold shapes in a few flat tones with curled ends, crescents and golden glints, in pixels like the game's own. Fire is living ink that twists and tears, water runs in ribbons and freezes into cut crystal (violet with golden stars under the full moon), air is strokes of a brush, and earth is the real blocks of the ground you stand on. The whole body moves along, after the martial art behind each element, and in first person you see both your arms do it.

Slot 1 is your element's permanent base slot: a tap and a hold of right click are two different abilities there. **Slot 1 is free**: it comes with your element, as do the passives (and Water Spout), which are never in the hotbar. The other abilities unlock with bending exp and go into slots 2–7.

### Air

| Ability | How |
|---|---|
| Light Step (passive) | You take only 3/10 of normal fall damage |
| Gust | Slot 1, tap: a blast of air that throws targets back |
| Vortex Beam | Slot 1, hold (empty hand): a vortex that catches what you aim at; the mouse wheel pushes it away or pulls it closer, as far as the vortex reaches |
| Air Scooter | Toggle: drive a spinning ball of air: it gathers speed (sprint boosts), brakes and reverses, carves turns, rides up walls and skims water (sneak + jump to get off) |
| Gale Slash | Charge: a blade of air |
| Stomp Burst | Charge: stamp the ground: it cracks open (the cracks follow every step of the ground) and half a second later a thick white dust bursts out of the cracks and keeps jetting up for about 3.5 seconds, hiding everyone in range (you can barely see through it), stunning them and hurting them as long as they are in it; the longer the charge, the wider |
| Twister | Tap: a tornado that drags enemies in; walk into your own to be launched into the sky |
| Wind Sphere | Toggle: a protective bubble you can see through (sneak + right click a nearby creature to give it to them) |
| Sky Tempest | Tap: launch high into the air, hang there and fire blades of air where you look |

### Water

| Ability | How |
|---|---|
| Water Bond (passive) | Rain and cold biomes always give you enough water |
| Water Spout | Comes with waterbending, like Water Bond: double jump in a big body of water: a column of water rises out of it and carries you |
| Water Whip | Slot 1, tap to turn it on and off: a long ribbon of water from your hand (left click cracks it); under the full moon two tentacles with a four-hit combo |
| Tide Shield | Hold: a wall of water that blocks hits and projectiles |
| Deep Freeze | Tap: freeze a wet target solid (clear ice with crystals closes round them) |
| Crashing Wave | Charge: a wave that you can ride |
| Icefall | Tap: water rises, freezes into spikes and smashes down in front of you |
| Frost Barrage | Toggle: fire ice spikes with right click |
| Water Cannon | Hold: charge and fire a beam of water |

Waterbenders pull water out of the air almost anywhere, through walls. Only in deserts, badlands and the Nether do water abilities need a source: still water within 24 blocks (walls don't matter), rain, a cold biome, or a full waterskin worn on your chest. Under the **full moon** they become their stronger full-moon variants (a toast tells you, and their slots glow).

**Beam clashes**: when two opposing beams meet (Gale Cannon, Inferno Blast, Water Cannon), both benders are held in a side view: mash **Space** to push; the winner's beam blasts through the loser. The two streams press into one knot of light that moves with the struggle, swelling and thinning, and each push sends a surge down your beam. A **stronger blast** (noon, full moon, the Avatar State) is drawn thicker, is named on the meter, and bears down on the weaker one by itself, so the weaker side has to out-mash it just to hold. The benders show it too: braced while it is even, leaning in and driving forward when ahead, bent back when behind; the loser is blown off their feet as the winner's blast goes through.

### Fire

| Ability | How |
|---|---|
| Ember Skin (passive) | Fire and lava cannot burn you (other firebenders' attacks still hurt, without setting you alight) |
| Fireball | Slot 1, tap |
| Flame Stream | Slot 1, hold: a stream of fire |
| Fire Jet | Hold: fire roars out of your feet and you fly where you look, faster the longer you fly (up to a cap). In flight you lie along where you look like a flying hero, one fist forward, the fire out of your soles behind you. Crash into something at speed for a crater and a blast of fire, bigger the faster you were. No fall damage from the flight. |
| Flame Guard | Tap at the right moment: a brief shield of fire that blocks any attack (not Lightning Strike) and turns its damage back on the attacker |
| Fire Bow | Toggle: pull a bow of living fire out of a flame. Hold right click to draw (the longer, the stronger and farther), let go to loose a thin straight beam of fire that goes through every creature in its way and sets them alight, but stops at blocks and never lights them; it hangs in the air a moment. A new arrow forms in your hand in about four seconds. Sneak + right click puts the bow away. Blue-fire benders draw a blue bow. In first person you hold the bow in both hands, as big as others see it, pointing where you shoot |
| Fire Slam | Tap: gather a fireball and slam it down; it explodes where it hits the ground or someone |
| Fire Daggers | Toggle: a long thin blade of fire from each fist, trailing along your forearms. Left click stabs in a four-hit combo: a quick stab, a lunge that carries you forward, an overhand plunge, then both blades driven in and torn apart |
| Inferno Blast | Hold: a huge stream of fire; at **noon** with the sun advantage it becomes Inferno Blast (Noon): it starts small and spreads into a huge blast, lasts its full 10 seconds while held and drains your whole stamina bar when you let go, and carves through terrain |

Fire bending sets targets alight only briefly (far shorter than lava or a fire block), so it cannot stack up burn damage. About one in ten firebenders is born with **blue fire** (a notice tells you; you can refuse it for good in the settings). Animals killed by fire bending drop cooked meat.

### Earth

| Ability | How |
|---|---|
| Grounded (passive) | No suffocation damage |
| Seismic sense (passive) | Tap sneak, then hold it: a green ring sweeps over the ground and every creature standing on the ground within 32 blocks is outlined in green with its name, for you only. Crouch + `↑` chooses which players and creatures it shows |
| Stone Wall | Slot 1, hold: raise a wall of earth; left click while it stands to push it forward into anyone in its way |
| Boulder Throw | Slot 1, tap to raise a boulder, left click to throw it |
| Rising Pillar | Look down and hold: rise on a pillar of earth (also in mid-air). Look ahead: a flat stone bridge forms from the point you look at back to you |
| Stone Armor | Toggle: a suit of hewn stones flies up onto your body (much less damage, slower) |
| Stone Fists | Toggle: great fists of stone (left click combo, hold left click to block) |
| Dust Veil | Toggle: a huge cloud of dust; inside, nobody but you (players and creatures alike) sees further than 2 blocks, and name tags vanish |
| Earth Lift | Hold on earth: the ground shakes in a circle that grows to 5 blocks across; let go and that piece tears out and hangs in front of you, following your look. Look at a tree instead and the whole tree comes. Right click again to drop it: it falls on whoever is under it and its blocks land where it falls |
| Earth Wave | Toggle: ride a wave of earth (it rolls up and down single steps) |

Earth raised by bending is temporary: it goes back when you let go, and it cannot be mined. Boulders, walls, pillars, the armor, the fists and the Earth Wave are made of the blocks of the ground they came out of, and Earth Lift carries the very blocks it tore out.

### Sub-bending

- **Lightning** (fire benders who mastered fire, or an Avatar with at least two fire abilities who defeated ten Fire Nation soldiers): *Lightning Strike* (charge) and *Redirect* (catch a bolt aimed at you and send it back). Learned from Iroh's lightning scroll.
- **Bloodbending** (water benders who mastered water, or the Avatar through Tui and La): *Puppet Master* and *Disarm*. Only works under the full moon. Learned from Hama's scroll.
  - **Puppet Master**: look at a player or a humanoid-ish mob (wandering trader, villager, zombie villager, zombie or baby zombie, husk, drowned, skeleton, stray, bogged, parched, wither skeleton, piglin, piglin brute, zombified piglin, pillager, vindicator, creeper, iron golem) and **become them** for 30 seconds. You see through their eyes, at their size, and have their inventory, ender chest, experience, health and hunger: you can do anything a player can (open their ender chest, take off their armour, shoot a skeleton's bow...). A mob carries only what it really has: its weapon and armour, a skeleton or pillager a quiver of arrows, a villager, trader, piglin or pillager its own pockets. A possessed player can only watch from their body; everyone else sees you with their skin and name. A mob moves exactly with you and you see its own arm; a possessed mob picks nothing up. What you do with the body stays with it. Your own body stays behind, standing in the bloodbending pose, and you take **40 % less damage** while it lasts (in either body). If your own body is killed you wake up and die; if the possessed body dies, you wake up and the target dies. You cannot bend anything else meanwhile; leave fighting mode (R) to use the body's hotbar, and press Puppet Master again (in fighting mode) to let go early. It also ends if you take the body more than 48 blocks from your own. Afterwards: a 60-second cooldown and a short burn-out. (Hama still uses the old Puppet Master: she drags you towards her.)
  - **Disarm**: the target drops what it holds.

### The Avatar

The Avatar builds a path through all four elements in the skill tree: slot 1 decides the **main element** (its abilities deal more damage and only its passive applies), and slots 2–7 are permanent choices between abilities of the other elements. The Avatar owns the advantage of its main element (the moon for water, the sun for fire) and, once the main element is chosen, can learn **one** extra advantage.

**Avatar State**: when an Avatar in fighting mode would die, the Avatar State saves them: a short cutscene (you cannot be hurt during it) in which their eyes ignite and light gathers round them while the ground shakes harder and harder for everyone near, then it bursts: a shockwave, a column of light into the sky and impact frames. Full health, eyes whose four pixels glow like neon, a faint glow round the body in their main element's colour (air gold, water blue, fire red, earth green), stronger and brighter bending for three minutes. For the first 20 seconds a bubble of air, rings of water and fire and circling rocks surround the Avatar, who can move and bend freely meanwhile (in your own first-person view only the rings and rocks show, low around you, so you can see). It then needs five Minecraft days to recover.

**Avatar State moves**: while the state lasts, every hotbar slot turns into a giant move, decided by the number of the ability in it:

| Slot's ability | Becomes | What it does |
|---|---|---|
| Air 1-6 | **Sky Maelstrom** | You spin up into the sky (a cutscene) while a tornado 100 blocks high forms; it roams, sucks in creatures and loose blocks, hurts them every moment and flings them from the top. It never touches you. |
| Air 7-9 | **Gale Cannon** | All the air around is dragged into your hands (a cutscene); then you have two seconds to turn where you want it while the ground shakes harder and harder, and it fires itself: an instant 100-block beam through every shield and block. |
| Water | **Ocean's Wrath** | A tsunami 130 blocks high and 2400 wide (a wall of water from one end of the horizon to the other) rises in front of you and rolls forward for 30 seconds, curling over into a barrel as it comes; it is seen from far away for as long as it lasts. It keeps its height: it fills gaps instead of floating over them, runs into hills instead of riding up them, slams into cliffs that stand 40 blocks over it and sinks there, and sprays over lower ones. It tears up patches of the ground and rips out whole trees: trees and blocks tumble at its foot, are thrown over its lip and swirl round whoever is caught. Whoever it reaches is dragged in and tumbled round inside (murky water, a few blocks of sight, the roar heard underwater), hurt now and then and by whatever is carried with them (trees, earth, plants, fences, other creatures), then thrown out. |
| Fire 1-4 | **Phoenix Dive** | Fly a phoenix of fire through its own eyes: a firebird with a hooked beak, a crest, feathered wings and a long train, that beats its wings, banks into turns and folds them back when it dives. It explodes where it strikes in a huge blast (fireballs, shock rings, a glowing crater 64 blocks across that breaks nearly anything, flying chunks and a pillar of fire from the sky), and a blast wave rolls on out to 130 blocks: trees and plants go, whatever stands up into it is torn down from the side it comes from, the ground is scorched and set alight, and creatures out there are burnt and thrown. The view lingers to watch it. Your body takes 80 % less damage meanwhile. |
| Fire 5-8 | **Comet Fall** | Drag a burning meteor 50 blocks across down from the sky (a cutscene) onto where you looked: a crater three times its size, cracks in the ground and an earthquake, and for five minutes every firebender burns as at noon. |
| Earth 1-3 | **Titan Wall** | A wall 80 wide and 130 high rises (a cutscene; you cannot be hurt meanwhile) and topples onto everything in front; nobody in its path can get out. |
| Earth 4-8 | **Earthen Moon** | For 10 seconds (a cutscene) you tear the ground up into a ball 50 blocks across above you, built block by block from the very blocks you tore out (creatures get swept up into it), then hurl it where you look: crushing damage, ruined armour, a giant crater. |
| Bloodbending 1 | **Blood Frenzy** | Every creature around the player you look at turns on them for 30 seconds. |
| Bloodbending 2 | **Moon Call** | Drags a swollen, throbbing, red-cracked moon into the sky: called by day the sun races down and it turns night; the full moon for every waterbender and a much brighter night; use again to send it away. |
| Lightning | **Sky Splitter** | A colossal bolt strikes where you look, instantly, leaving a crater. |

A giant move needs its element's **full potential**, learned once per element: **air** in the sanctuary under an air temple (read the plaque of every air Avatar's statue), **fire** from Avatar Roku's spirit in a Fire Temple's upper floor at sunset, **earth** from Avatar Kyoshi's spirit by her statue on Kyoshi Island at midnight, **water** from Tui and La in the Spirit World. Only avatars see the spirits. The skill tree shows these moves on their own pages.

Each Avatar State has power for three moves (pips above the medallion); once it is used up you are burned out for 40 seconds, and leaving the Avatar State ends that burn-out. The sub-bending moves (Blood Frenzy, Moon Call, Sky Splitter) use no power but have long cooldowns. Big impacts shake the screen of everyone nearby and flash impact frames. The cutscenes (Sky Maelstrom, Gale Cannon, Comet Fall, Titan Wall, Earthen Moon) are shot in Blender and only you see your own. **Nobody can hurt you while you are in a cutscene** (also not knock you back, freeze, bloodbend or possess you).

### The trials of the Avatar

*Not in the classic jars, where the Avatar is picked on the element selection screen only.* Any bender can become the Avatar by passing its trials. Put the **dragon egg** in the middle of a crafting table with a **diamond** above, below, left and right of it: that makes the **Potion of Trials**. Drink it (you need an element and must not already be the Avatar) and you are taken to a holy square hall of old stone with four gates, one for each element. **Your items and effects are kept safe** and given back when you leave; inside, your bending is off, you cannot place or break blocks, attack or eat, and nothing hurts you.

After a moment a **white shining orb** comes to talk to you (a little playful): your things are safe; this is the trial of the Avatar; do you want to take it? **No** takes you back to where you drank, with everything (the potion is gone, and the dragon egg goes back on top of the End's exit fountain). **Yes** opens the gates: walk through any of them. In each trial the orb waits at the start and explains the trial above your hotbar while you can already move; talk to it there to go back to the hall and pick another trial, or to quit the trials (back home, the potion gone, the egg back on the fountain).

| Trial | What you do |
|---|---|
| **Air** | High in the sky over land nobody has been to, on a small platform, with an elytra and rockets (lent: you cannot drop them, and they are taken away after). The orb first looks for a patch of open sky, which takes a few seconds while that far land is made; if none can be found you stay in the hall and can walk through the gate again. Fly through the twelve rings in order (the next one glows gold). Miss a ring, touch anything or fly away from the course: back on the platform. |
| **Water** | A long hall of still water to your feet, with half walls to weave round. Move too fast or jump and the water ripples up and carries you back to the start; creep slowly (sneak) to the far gate. |
| **Earth** | A parkour of stone jumps spiralling up round a great cavern to a platform at the top: about 45 seconds if you never fall. No fall damage. |
| **Fire** | A grid of squares. All but one flicker red: get onto the safe one before fire roars up from the others (2 to 4 seconds). Eight rounds in a row; caught, and you start again. |

Each passed trial seals its gate. After the fourth you are back where you drank, **the Avatar**: your bending exp starts again at 0, so you unlock the abilities from the beginning, and your **main element** (its passive and its advantage) is the element you had. If the potion is lost in the world (burned, blown up, despawned, fallen into the void), the dragon egg also goes back on the fountain, so there is always one to find.

### The Koizilla

The merge of a bender and La, the ocean spirit: a giant of glowing water a hundred blocks tall, with a koi's face (a dark mask round slanted white eyes, a diamond on its forehead, white whiskers hanging like a moustache), a crest of spikes, spotted skin, long dripping arms and clawed hands. For now it is given by command (`/bending creative koizilla @s`). While you are the giant, painted waves lap round your ability bar down to the bottom of the screen.

Press **`B`** (with an element, under the open sky): La swims twice round you, climbs and dives into your head, a burst of light swells, and out of it the giant rises with you floating in the swirl of light in its chest. It glows: its eyes and markings shine, light runs round its outline and ripples down its body, and it lights the ground round it. The view switches to third person, behind it and high enough to see over its head (F5 still gives first person). **Sneak three times quickly** to end the form: the giant slumps down into water, watched from far off.

As the Koizilla you take only 30 percent of every hit, have about 100 hearts and heal slowly, and nothing can freeze, hold, bloodbend or push you; but you have no items (no eating either) and none of your own bending. It can be hit anywhere on its body. Slots 1-4 are its moves:

| Slot | Move | What it does |
|---|---|---|
| 1 | **Fists of the Ocean** | No cooldown. Click: a punch at what you look at, leaving a trail of glowing water. Looking down at the ground: both fists smash into it (where you look, 18 to 48 blocks out; it sinks into its column of water to reach). Hold the button: grab a creature under the crosshair (held in a bubble of water), or else tear a lump out of the ground (its blocks still joined). Click again: throw it. The ground breaks the way the blow fell: craters, cracks, rings of force, rubble and dust. |
| 2 | **Ocean's Wrath** | The Avatar State's tsunami, raised by the giant. Not inside a Koizilla's domain. |
| 3 | **Koizilla's Domain** | A cutscene, then a body of glowing water rises round you for 45 seconds: a sheer wall 200 blocks out and 150 high on the inside, sloping down outwards to the ground. Whoever tries to escape through it is hurt and pushed back in; whoever comes from outside is hurt and washed back down the slope. No tsunami can be raised inside. One minute's cooldown. |
| 4 | **Glacier Spikes** | A line of frost runs through the ground to where you look and clusters of massive ice crystals burst out, leaning every way, the ground frosted round them; whoever one grows into is hurt badly, thrown and slowed. Half a second's cooldown: cast it again and again. |
| 5 | **Water Form** | The giant turns to water: it slumps into a great pool as big as itself, which slowly draws in to a mass of living water with La's blue light in it, for travelling: fast on land, faster in water, no fall damage. Scroll to make it bigger or smaller (4 × 3 up to 70 × 40 blocks). It squeezes through any gap you fit through lying down. Under water only its light shows (you see its outline). Use it again under the open sky: the water swells into a tower, the giant's shape forms in it and the giant stands up with the water running off it. The camera stands far off while it changes. |
| 6 | **Whirlpool** | Only while swimming in deep water: a huge whirlpool opens where you look, a real funnel down into the sea with La's light far below, and drags everything round and in, hurting it most at its eye. It never takes you. |
| 7 | **Spirit Regeneration** | Hold still: thick streams of water rise out of the sea all round you and pour into La's light, and the spirit bar fills (more water, more spirit). |

A **spirit bar** over the hotbar runs down while you are the giant (four minutes; faster in water form; the big moves cost some too). When it is empty you change back.

On land it strides fast (about 24 blocks a second); in a large body of water it sinks to its waist and swims faster still; nothing of it shows below the surface, and water clings to it where it comes out.

---

## Items

- **Waterskin** (bundle + lead + string): wear it on your chest or hold it, fill it at any water. In deserts, badlands and the Nether it supplies every water ability, without ever running dry.
- **Wind staff** (sticks, orange wool, a feather): for air benders and the Avatar. Right click to wear it in your chest-plate slot (nobody sees it there). Jump, then jump again in the air, and it opens on your back into a glider; you hang under it. While gliding, a quick right click boosts you (every 2 seconds); hold right click to fill a meter and let go for a huge boost (every 7 seconds); the two recover separately. Opening the glider switches to third person (and back when you land); the glider is held over your back in both hands, the view banks into turns and widens with speed. In the main hand, on the ground in fighting mode, right click on slot 1 swings a long blade of air. Worn or held it makes air bending stronger.
- **Scrolls** (bloodbending, firebending, lightning): right click to read; if you are fit for the technique you learn it and the scroll is used up.
- **Fire Nation revenge potion** (sometimes dropped by Fire Nation soldiers defeated with bending): drink it among the Air Nomads or on Kyoshi Island to call a **Fire Nation raid** (three waves; the villagers fight back). Beat it for a lot of bending exp and maps to Hama's village, Iroh's tea camp and the other sanctuary.
- **Potion of Trials** (the dragon egg in the middle of a crafting table, a diamond above, below, left and right): takes you to the trials of the Avatar (see *The Avatar*). Not in the classic jars: one brought from a world played with another jar is refused there and kept.
- **Potion of Spirit Passage** (in the chests of the Northern Water Tribe's houses): for four minutes the overworld's void does not hurt you, so you can fall through it into the spirit wilds. Without it the void kills you long before you get there.
- **Benders' blessing** (only by command): a necklace that turns aside 80 % of other players' non-bending damage while you carry it.

---

## Places to find

| Structure | Where | What is there |
|---|---|---|
| **Fire Temple** | Badlands, savanna plateaus, deserts | A pagoda at the foot of a volcano, both sitting naturally on the land. At noon a beam of sunlight falls through a hidden shaft in the roof onto the meditation mat. An Avatar who chose Fire 8 and meditates there at noon for 20 seconds receives the **firebending scroll** (the sun advantage). Fire Nation soldiers guard it. |
| **Northern Water Tribe** | Snowy plains, ice spikes, snowy taiga | An ice town whose walls follow the hills, with ice houses, a canal and the great tiered ice palace. The **spirit oasis**, where Tui and La circle in the pond, lies in a cavern deep under the palace; you can see it through the round window of moon ice in the hall's floor. To get down, solve the **riddle of the moon seal** at the shrine by the hall's west wall: turn the four moon dials (right click, sneak to turn back) so that, from left to right, they show the moon waking from her first light to her full face. The ice melts and a stair and tunnel lead down to the oasis (it closes again after a while; from inside a click opens it). Peaceful **Water Tribe benders** live there (they fight back if you attack one). An Avatar who looks at the oasis for 30 seconds without moving learns the **moon advantage**. |
| **Hama's village** | Swamps, plains, taiga | Small houses and, set apart, Hama's house. **Hama** herself lives there: she waterbends and bloodbends (at any time of night or day) and attacks whoever comes. Defeat her with bending for **Hama's Key** (kill her with a weapon and the key is lost), which opens her **locked chest** with the **bloodbending scroll**. Break the chest instead and everything in it is lost. |
| **Iroh's tea camp** | Cherry groves | A tent and a tea table, and **Iroh**. Right click him to talk: he offers tea, and gives his **lightning scroll** to a calm fire bender who mastered fire — once; after that he has none to give, whoever asks. If your **evil meter** is high (you killed villagers, peaceful benders, pets, players...), he attacks you instead, with fire and lightning, and you only get the scroll by defeating him. |
| **Air temple** | Mountains (windswept hills, peaks, meadows, groves) | A temple on a peak with an **Air Nomad** village (peaceful airbenders who stand together if attacked). In the mountainside a holy cave leads down to two great wooden doors that only **airbending** opens: bend air at them and a cutscene plays in which you blast a beam of air from each hand into the two great horns on the doors, the wind runs up through the horns to the clasp at the top, and the doors swing open (one person at a time; you cannot be hurt meanwhile). They shut after 10 seconds; from inside a click opens them. Behind them, the **sanctuary**: a huge room with sixteen statues of past Avatars in air, water, fire and earth sections, each with a plaque to read. Its walls cannot be mined. |
| **Fire Temple (upper floor)** | Like the Fire Temple, 3 in 10 temples | An upper floor with a stone statue of **Avatar Roku** with a red gem on his brow. |
| **Kyoshi Island** | Oceans | An island village with a dojo, a harbour, **Kyoshi Warriors** (neutral; they fight with blades, not bending) and a statue of **Avatar Kyoshi** about ten blocks high on a pedestal. |
| **Fire Nation wreck** | Oceans and beaches, rare | A broken black-metal warship on the sea floor or a beach: chests in its cabins and a treasure room whose two chests hold treasure maps to the mod's places. |
| **Element entrances** (fire, water, earth, air) | Rare, each in its element's lands: fire in badlands, deserts and savannas; water in snowy lands and swamps; earth in plains, forests and taigas; air in meadows, groves, slopes, stony peaks and windswept hills | A domed shrine on a stepped base: twelve pillars, a drum of coloured windows, a tall ribbed dome with a spire, braziers and hanging lanterns, guardian lights at the four ways up. The dais holds a seal carved with the element's symbol, a glowing glyph of it at the dome's crown above. **Nothing of an entrance can be broken** (not by anyone, not by bending, explosions or pistons). **A bender of that element** (or the Avatar) stands on the seal, **looks straight up** at the glyph and **uses their first ability**: the seal opens and they sink slowly down a rough shaft through the bedrock into the void, past rings of glowing runes, crystals of the element, glow lichen and hanging glow berries. Drink the **Potion of Spirit Passage** first: out of the bottom you fall through the void into the spirit wilds; without it you never get there. Anyone else is refused. The seal closes again after a while. Opening one earns *The Way Below*. |

In the spirit wilds (below) there are also **Wan Shi Tong's library** (dunes, plains and petal drifts), **Koh's lair** (plains and the elder grove) and the curled horns of the **Fog of Lost Souls**.

Visiting the first four earns *Grand Tour*. Operators can use `/locate structure avatarbending:fire_temple` (also `northern_water_tribe`, `hamas_village`, `irohs_tea_camp`, `fire_temple_roku`, `air_temple`, `kyoshi_island`, `fn_wreck`, `fire_entrance`, `water_entrance`, `earth_entrance`, `air_entrance`).

**The evil meter.** Every player has one. Killing those who did you no harm raises it: a villager or wandering trader 3 points, a peaceful Water Tribe bender 4, someone's pet 2, another player 2, a golem 1, any other bender 1, Iroh himself 6 (Hama: nothing). It fades by 1 point every game day. Below 5 Iroh greets you warmly; from 5 he is wary and keeps his scroll from you; from 10 he attacks you on sight. Operators: `/bending debug evil` shows it, `/bending debug evil set <n>` sets it.

### Meditation and the Spirit World

**Meditate** by sneaking while standing still (outside fighting mode) for a second: you sit down cross-legged. A ring under the crosshair shows progress at special places.

An Avatar who meditates on the oasis island for 10 seconds is offered a way into the **Spirit World**: a short timing game (press Space when the moonlight is inside the glow, three times in a row). The Spirit World is a big floating island of its own glowing trees, flowers and crystal lanterns, with a waterfall off its edge and islets drifting round it, in a glowing haze, with the spirit forms of **Tui and La** in its pond. Right click one of them, or their pond, to talk (fall in and you float, and can climb out over the bank): if you carry an extra advantage (the moon's blessing or the sun's fire), they offer **bloodbending** in exchange for it. The trade is final: the extra advantage can never be learned again. Your main element's own advantage and your passives are never taken.

**The way to Tui and La is closed** until Koh, the Face Stealer, has told you its secret (see the spirit wilds below).

To leave, choose "Return to the oasis" in the dialogue or meditate for 10 seconds anywhere on the island. Falling off the island, logging out or dying never leaves you stuck: you are caught, brought back out on your next join, or respawn normally.

---

## Hostile benders

Air, water, fire and earth benders and Fire Nation soldiers spawn in the world (day and night, never on Peaceful). Every NPC bender wears the **benders' blessing**: other players' non-bending hits (swords, arrows, maces, spears) do only a fifth of their damage, against the bosses Hama and Iroh even less; bending always hits fully, except that the held beams (Flame Stream, Inferno Blast, Water Cannon, Gale Cannon) do only 40 % of their damage to NPC benders and 22 % to the bosses Hama, Iroh and Koh (players can step out of a beam; NPCs cannot). **Hama and Iroh** fight as real bosses: a boss bar, far more health (more again for every extra player fighting them), a second wind below half health, and attacks of their own, each warned of by marks on the ground: Iroh breathes a sweeping cone of fire, calls lightning down on everyone's spot and bursts a ring of fire when crowded (jump it); Hama seizes players' blood and slams them down (get out of her sight), freezes the ground under everyone into erupting ice, and drags everyone in with a whirlpool. They fight with the same abilities players use, keep their distance or close in depending on their moves, and defend themselves with Tide Shield or Stone Wall. Their bending hits deal 60 % of a player's (`npc.damageMultiplier`). Benders only count as defeated by **bending**: one killed with a sword, mace, arrows or the like drops nothing at all (no exp, and Hama no key, Iroh no scroll). Knocking one off a cliff or into lava with bending still counts. They target players only and keep looking for one who hides for 20 seconds. Spawn eggs are in the creative menu.

---

### The spirit wilds

A second spirit world under the overworld's bedrock. **Drink the Potion of Spirit Passage, then fall through the void**: through an element entrance's shaft, or by breaking through the bedrock. Without the potion you cannot enter: the void kills you on the way. About 300 blocks down you are in the spirit wilds, still falling, and you land unhurt. Blocks can be placed and broken there only between y -365 and -216. To leave, fly back up, or ask Wan Shi Tong. Its lands are wide (a land can go on for many hundreds of blocks). Wide plains of glowing turf with rivers in their valleys, standing stones, stone circles and little springs; golden dunes with hoodoos, bleached trees and the bones of something enormous; the **Lantern Marsh** (pools everywhere, moon lotuses and lantern reeds), the **Elder Grove** (giant spirit trees with glowing crowns and hanging vines), the **Petal Drifts** (blossom turf and blossom trees), the **Still Mirror** (a vast plain of pearl sand under still water a block deep that mirrors the sky, lone pearl arches with lanterns under them), the **Drifting Isles** (islands floating over a lake, glowing vines hanging from their undersides, waterfalls pouring off their edges), the **Prism Garden** (leaning spires of see-through crystal in five colours on opal ground, crystal trees, crystal geodes, shard fields and crystal arches), the **Glowcap Hollows** (dim misty hollows under giant glowing mushrooms) and the **Ink-Wash Vale** (a land like an ink painting: paper-white ground, tall black ink towers with pines on their heads, red lilies). No music plays there. Wild spirits come now and then (never more than three round you, never in the Fog of Lost Souls) and attack whoever comes close: the lantern wisp (flares and blinds), the hollow stag (charges), the ink serpent (spits ink, bites), the mask watcher (it stares at you; stare back for a second and it is behind you, striking and draining), the stone crab (slams the ground), the bog lurker (hides in the marsh water with only its eyes and lure showing, then grabs you and drags you under), the root warden (sleeps as a stump in the grove; wakes, sweeps, and snares you with roots from afar) and the petal swarm (a cloud of moths that stings and blinds, and splits in two when struck; fire hurts it most).

- **The Fog of Lost Souls**: a very rare, wide grey basin in thick fog with dead trees and cairns (never near the library or Koh's lair). An **insanity meter** over your hotbar jumps up the moment you step into it and keeps filling while you stay: the higher, the slower you walk and the more your view shakes and warps; at full you are possessed and keep losing health. Eating and drinking bring it down (cooked meat a fair way, fish hardly, a golden apple a lot, an enchanted one all of it), less each time you eat the same thing again. Lost souls come out of the fog all round you, heads down. The **Potion of Peaceful** (in seaside chests, shipwrecks and the Water Tribe's houses, or brewed from an awkward potion and a moss block; a flower makes it last longer) calms it most of all.
- **Wan Shi Tong's library** (rare): a domed palace half buried in dunes that slope into the land round it, with the owl spirit **Wan Shi Tong** watching over it. Four hidden chests hold the best treasure there is, but **nothing leaves the library**: take anything and his seal closes the doorway and the dome until every piece is back (crafting it into something else, hiding it in a bundle, dropping it or dying with it changes nothing). Climb to the dome room at the top: he flies up and, if you carry nothing of his, carries you back to the overworld.
- **Koh's lair**: a cave leading into a vast, dark cavern with a dead tree, where **Koh, the Face Stealer** lives. No music: only whispers, creaks, drips and his legs on the stone. He crawls over the floor, the walls and the ceiling, keeps where you can see him, and scares you (his face before yours, a leap at you, a drop from the ceiling, the dark flickering, a whisper behind you). He comes for you and talks; **show him no emotion**: no sudden sprinting or stopping, no jerks of the view, and press every key he flashes on your screen in time. Fail and he takes your face (blind, no eating or drinking, for three minutes or until you beat him). Right-click him while he talks to ask where the nearest library is, or, as the Avatar, about Tui and La and the secret of reaching them. Attack him before he talks and he fights you as a hard boss, changing between his monkey, monster and bender faces and dropping on you from the ceiling. **In creative** he only talks: no keys, no scares, no tests, and he never takes your face; the fog's madness does not touch you either.

---
## Achievements

58 achievements (52 in the classic jar, 44 in the lite one, 38 in the classic lite one) in their own "Bending" tab, from *Choose Your Path* to hidden challenges such as *A Fair Trade*, *True Blue* and *Ungrateful with a Blessing*, and *Avatar of Everything* for earning all the others.

---

## Commands

| Command | What |
|---|---|
| `/element <players> <air\|water\|fire\|earth\|avatar>` | Set a player's element (resets their progress) |
| `/max <players>` | Unlock everything for a player |
| `/gamerule avatarbending:do_burn_out true\|false` | Burn-out on or off |
| `/bending creative nostamina true\|false [players]` · `nocooldowns true\|false [players]` · `avatarstate true\|false [players]` | Testing: bend without using stamina, or without cooldowns, or (Avatars only) stay in the Avatar State for good with unlimited power and no cooldowns, stamina or burn-out (each stays on until switched off) |
| `/bending creative sub <lightning\|blood> true\|false [players]` · `xp <amount> [players]` · `fullpotential <air\|water\|fire\|earth\|all> true\|false [players]` | Testing: give or take a sub-element, give bending exp, give or take an element's full potential |
| `/bending creative koizilla [players] [true\|false]` | Give (or take) the power to become the Koizilla with the `B` key |
| `/bending creative clash <air\|fire\|water> [normal\|full] [normal\|full]` | Practise a beam clash against a dummy bender (your power, its power) |
| `/bending blessing <targets> true\|false` | Show or hide the benders' blessing necklace on NPC benders |
| `/bending debug cooldowns reset` · `stamina refill` · `unlockall` | Testing helpers |
| `/bending debug moon force\|auto` · `noon force\|auto` | Force the full moon / noon |
| `/bending debug bluefire true\|false\|roll` · `xp add\|set <n>` · `respec` | Blue fire, bending exp, reset avatar choices |
| `/bending debug avatarstate start\|stop\|ready` | Avatar State |
| `/bending debug spawnnpc <variant>` | Spawn a hostile bender |
| `/bending debug spiritworld enter\|leave` | Enter or leave the Spirit World |
| `/bending debug tsunami [distance]` | A test tsunami rises 40 (or distance) blocks in front of you and rolls at you: it catches you (without hurting you) so you can see what it is like inside |
| `/bending debug animtest <ability or animation>` · `animtest stop` | Loop an ability (harmless) or an animation on yourself |
| `/bending debug slowmo <factor>\|off` · `sound <id>` · `config reload` | Slow motion, play a sound, reload the config |

`/element`, `/max` and the debug commands need operator permission (or the permission nodes `avatarbending:command.element`, `avatarbending:command.max` and `avatarbending:command.debug` with a permissions mod).

---

## Configuration

Everything that can be tuned is in **one file**: `config/avatarbending.json`, written on first start. Times are in ticks (20 ticks = 1 second). Missing keys are filled in from the defaults, so deleting a key restores its default. **The file follows new versions**: a value you never changed takes its new default when an update changes it (a wider tsunami, a bigger crater), while values you set yourself stay as you set them; the mod keeps `config/avatarbending.defaults.json` next to the file to tell the two apart (leave that file alone). To reset everything, delete `avatarbending.json`. `/bending debug config reload` applies changes without a restart; the server sends its numbers to every client so cooldowns and stamina shown in the HUD match.

Sections: `client` (effect quality, mod volume, particle limits, HUD), `input`, `stamina`, `exp`, `cooldowns`, `burnOut`, `air`, `water`, `fire`, `earth`, `avatar`, `passives`, `world` (noon window, night, griefing, block change budget), `animation`, `sound`, `combat`, `items`, `npc`, `spirit` (meditation times, mini-game, Spirit World), `debug` and `abilities.<id>` (every ability's cost, cooldown, damage, range, duration and its full-moon / noon / staff variants).

Two settings live in data-pack files instead, because the game reads them while generating the world: structure spacing (`data/avatarbending/worldgen/structure_set/`) and chest loot (`data/avatarbending/loot_table/chests/`).

**Block damage**: bending only breaks or changes blocks when the game rule `mobGriefing` is on and `world.bendingGriefing` is true. It never breaks containers or unbreakable blocks, never changes anything in the Spirit World, and large jobs are spread over several ticks.

The mod volume is an extra "Avatar Bending" slider in Music & Sounds.

---

## Testing

- `TESTING.md` lists what to check in game, phase by phase, with two-player checks and an animation review.
- Every push builds on GitHub Actions and then starts a **dedicated 26.3 server** with the mod (`AVATARBENDING_SMOKE_TEST=1 ./gradlew runServer`), which checks that the data pack loads (dimension, biome, structures, loot tables, advancements), builds the Spirit World island, places all structure templates, lets every hostile bender variant fight a target, runs **every ability for real** (normal, full-moon and noon variants; the ranged attacks must hurt a target 10 blocks ahead) and checks that nothing is left behind (effect entities, temporary blocks and lights, running abilities). The build fails if anything goes wrong.

## Building

```
./gradlew build
```

The jar is written to `build/libs/`.

Placeholder textures, sounds, structures, language and achievements are generated by the scripts in `tools/` (Python 3 with Pillow, numpy and scipy, and ffmpeg): `gen_textures.py`, `gen_sounds.py`, `sound_defs.py`, `gen_structures.py`, `gen_lang.py`, `gen_advancements.py`.

## Documents

- `NOTES.md` — the full developer reference: every system, how it works, every ability, animation, sound cue, config value and class (appendix generated by `tools/gen_notes_index.py`)
- `CLAUDE.md` — working rules, build/CI workflow and API pitfalls for continuing development
- `CLASSIC_LITE.md` — the whole mod as the classic lite jar has it (no Koizilla, spirit wilds or trials), for whoever continues work on that edition
- `PLAN.md` — architecture, decisions and phases
- `PROGRESS.md` — what is done per phase, known issues, deviations
- `TESTING.md` — what to check in game
- `IMAGES.md` — the reference images and how they were used
- `SOUNDS.md` — every sound and where it comes from
- `ASSETS_TODO.md` — every placeholder texture and sound to replace

## Art and credits

All textures, models, structures and sounds are original placeholders made for this mod by the generator scripts; nothing is copied from the show or from other mods. The element selection screen and the ability symbols are the owner's own designs (`reference/design/`). The one exception, at the owner's request, is the four official element symbols, redrawn as pixel art. *Avatar: The Last Airbender* belongs to its owners; this is a fan project.
