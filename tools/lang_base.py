#!/usr/bin/env python3
"""English texts of the mod (everything except sound subtitles, which tools/sound_defs.py adds).

Run tools/gen_lang.py to write src/main/resources/assets/avatarbending/lang/en_us.json.
"""
from collections import OrderedDict

L = OrderedDict()

# ------------------------------------------------------------------ keys
L["key.category.avatarbending.bending"] = "Avatar Bending"
L["key.avatarbending.fighting_mode"] = "Fighting mode"
L["key.avatarbending.skill_tree"] = "Skill tree"
L["key.avatarbending.choose_element"] = "Choose element"
for _n in range(1, 8):
    L[f"key.avatarbending.slot{_n}"] = f"Ability slot {_n}"
L["key.avatarbending.sub1"] = "Sub-bending slot 1"
L["key.avatarbending.sub2"] = "Sub-bending slot 2"
L["key.avatarbending.sub_up"] = "Sub-element bar on (scroll scheme)"
L["key.avatarbending.sub_down"] = "Sub-element bar off (scroll scheme)"
L["key.avatarbending.sub_left"] = "Sub-element slot 1 (scroll scheme)"
L["key.avatarbending.sub_right"] = "Sub-element slot 2 (scroll scheme)"

# ------------------------------------------------------------------ elements
L["element.avatarbending.air"] = "Air"
L["element.avatarbending.water"] = "Water"
L["element.avatarbending.fire"] = "Fire"
L["element.avatarbending.earth"] = "Earth"
L["element.avatarbending.avatar"] = "Avatar"
L["element.avatarbending.air.desc"] = (
    "Freedom and motion. Airbenders win by never standing still: blast enemies away, ride a ball of air, and "
    "pull or push anything around you. Light Step: you take only a fraction of fall damage. The sky itself can "
    "become your weapon once you master it.")
L["element.avatarbending.water.desc"] = (
    "Push and pull, like the tides. Waterbenders need water nearby (rain and snow help), whip, shield and freeze "
    "their foes, and ride waves across the sea. Under a full moon they grow far stronger, and some say an old "
    "technique lets them bend more than just water...")
# effect entity names (shown by commands and the debug screen)
L["entity.avatarbending.air_projectile"] = "Wind Blast"
L["entity.avatarbending.twister"] = "Twister"
for ent, name in [("maelstrom", "Sky Maelstrom"), ("tsunami", "Tsunami"), ("tsunami_debris", "Tsunami Debris"), ("phoenix", "Phoenix"), ("comet", "Comet"),
                  ("titan_wall", "Titan Wall"), ("earthen_moon", "Earthen Moon")]:
    L["entity.avatarbending." + ent] = name
L["entity.avatarbending.fire_projectile"] = "Fire Blast"
L["entity.avatarbending.earth_boulder"] = "Boulder"
L["entity.avatarbending.dust_cloud"] = "Dust Cloud"
L["entity.avatarbending.water_spout"] = "Water Spout"
L["entity.avatarbending.water_wave"] = "Wave"
L["entity.avatarbending.ice_spike"] = "Ice Spike"
L["entity.avatarbending.water_blob"] = "Water"
L["element.avatarbending.fire.desc"] = (
    "Power and drive. Firebenders hit hard and fast with fireballs, flames and blades of fire. Ember Skin: "
    "flames and lava cannot burn you. The sun at its highest fuels your greatest attack, and the most skilled "
    "firebenders learn to command lightning.")
L["element.avatarbending.earth.desc"] = (
    "Strength and patience. Earthbenders stand their ground: walls, boulders, stone armor and pillars that reach "
    "the clouds. Grounded: you never suffocate inside blocks. Slow to move, but almost impossible to break.")
L["element.avatarbending.avatar.desc"] = (
    "The bridge between worlds. The Avatar learns from all four elements, choosing an ability from any of them "
    "for each slot; the first choice becomes your main element and grants its passive. Avatar State: when you "
    "would die in battle, your past lives save you, once every few days.")

# ------------------------------------------------------------------ abilities: names and explanations
ABILITIES = [
    # air
    ("air.light_step", "Light Step", "Passive. Airbenders land softly: you take only 3/10 of normal fall damage."),
    ("air.gust", "Gust", "Tap right click with an empty hand to send a quick wave of wind that deals damage and knocks "
     "anyone back the same distance, armor or not, even in water or lava."),
    ("air.vortex_beam", "Vortex Beam", "Hold right click with an empty hand to pull a horizontal vortex towards you. "
     "Anything caught in it is dragged to you and follows wherever you look."),
    ("air.air_scooter", "Air Scooter", "Summon a spinning ball of air and ride it for a big burst of speed and higher "
     "jumps. It ends when it runs out, when you are hit, or when you sneak and jump. Cannot start in mid-air; "
     "no fall damage while riding."),
    ("air.gale_slash", "Gale Slash", "Charge, then release a fast horizontal blade of air. The longer you charge, the "
     "bigger, faster and stronger it gets."),
    ("air.stomp_burst", "Stomp Burst", "Charge, then stamp the ground to blast everything around you away. Charging "
     "longer widens the blast and adds damage."),
    ("air.twister", "Twister", "Summon a tornado that drags enemies in and hurts them while they are inside. Struggling "
     "gets easier over time. Walk into your own twister to be launched into the sky and land safely."),
    ("air.wind_sphere", "Wind Sphere", "Wrap yourself in a ball of air that stops projectiles, attacks and anyone "
     "trying to walk in, and lets you breathe underwater. Damage shrinks it; earth hits it twice as hard. Sneak "
     "while looking at someone within 7 blocks to give them a sphere. Sneak to drop yours."),
    ("air.sky_tempest", "Sky Tempest", "Launch yourself high into the air and hang there, firing blades of air "
     "wherever you look until the tempest ends."),
    # water
    ("water.water_bond", "Water Bond", "Passive. You pull water out of the air almost anywhere. Only in deserts and "
     "the Nether do you need a water source within 24 blocks (walls do not matter), rain, a cold biome or a full "
     "waterskin."),
    ("water.water_spout", "Water Spout", "Comes with waterbending, like Water Bond. Double jump in a large body of "
     "water to rise on a spinning column of water "
     "and travel fast across it. Keep moving or it collapses. You can bend other abilities while riding it."),
    ("water.tide_shield", "Tide Shield", "Hold right click to raise a wall of water in front of you that stops bending, "
     "projectiles and people. Fire wears it down faster."),
    ("water.water_whip", "Water Whip", "Toggle to draw a whip of water around your arm; left click to lash out from that "
     "hand after a short wind-up. Hits soak the target (Wet). While the whip is out you cannot use other abilities."),
    ("water.water_whip.full_moon", "Water Whip (Full Moon)", "Under the full moon, water tentacles coil around both arms "
     "and reach far out. Left click runs a four-strike combo: a right slap, a left backhand, a double slam and a spinning "
     "sweep. The tentacles slap down where you look, throwing everyone around that spot; the spin hits everyone around you."),
    ("water.deep_freeze", "Deep Freeze", "Freeze a Wet target solid where they stand, or freeze a large patch of water "
     "into ice. Firebenders thaw sooner. Long cooldown."),
    ("water.crashing_wave", "Crashing Wave", "Charge, then send out a wave that sweeps enemies along. Jump just before "
     "releasing to ride on top of it. Walls stop it."),
    ("water.icefall", "Icefall", "Lift water high above a spot in front of you, freeze it into spikes and smash it "
     "down."),
    ("water.frost_barrage", "Frost Barrage", "Toggle to form ice spikes that float around you. Right click fires them "
     "one by one where you look. Leftover spikes drop when you stop."),
    ("water.water_cannon", "Water Cannon", "Hold to press water into a ball between your hands, then let go: it "
     "bursts out as a high-pressure jet that follows your aim. Short range, but it hits hard, pushes back and leaves "
     "everyone it touches wet for 15 seconds. Meeting another beam head-on starts a beam clash: mash jump to win it."),
    ("water.water_cannon.full_moon", "Water Cannon (Full Moon)", "Under the full moon the jet is twice as thick, reaches "
     "much further and hits harder."),
    ("blood.puppet_master", "Puppet Master", "Full moon only. Take over the body of the player or creature you look "
     "at and become them for 30 seconds: their view, their inventory and ender chest, everything they can do. A "
     "possessed player can only watch. Your own body stays behind; you take 40%% less damage while it lasts. Press "
     "again to let go. Burns you out afterwards."),
    ("blood.disarm", "Disarm", "Full moon only. Force the target you look at to drop what they are holding. Causes a "
     "short burn-out."),
    # fire
    ("fire.ember_skin", "Ember Skin", "Passive. Fire and lava cannot burn you. Other firebenders' attacks still hurt, "
     "but they will not set you alight."),
    ("fire.fireball", "Fireball", "Tap right click to throw a fireball from your fist. It sets targets on fire."),
    ("fire.flame_stream", "Flame Stream", "Hold right click to pour a stream of fire from your fists, burning everything "
     "in front of you. Up to five seconds at a time."),
    ("fire.fire_jet", "Fire Jet", "Hold to fly on jets of fire out of your feet, where you look. The longer you fly, the "
     "faster you go, up to a limit. Flying into something at speed is a crash: a small crater and a blast of fire that "
     "hurts whoever is near, bigger the faster you were. You never take fall damage from a flight."),
    ("fire.flame_guard", "Flame Guard", "Time it right and any attack that hits you (bending, arrows, blades, even "
     "a mace) is blocked completely and the attacker takes the damage instead. Lightning cannot be blocked this way."),
    ("fire.fire_bow", "Fire Bow", "Toggle to pull a bow of living fire out of a flame, an arrow already on the "
     "string. Hold right click to draw (longer draws hit harder and reach farther), let go to loose a thin, straight "
     "beam of fire that runs through every creature in its way and sets them alight, but stops at blocks and never "
     "lights them. A new arrow takes about four seconds to form. Sneak + right click puts the bow away."),
    ("fire.fire_slam", "Fire Slam", "Gather a fireball and slam it down: it explodes where it hits the ground or "
     "someone, breaking and burning blocks."),
    ("fire.fire_daggers", "Fire Daggers", "Toggle to form a blade of fire from each fist. Left click to stab in a "
     "four-hit combo: a quick stab, a lunge, an overhand plunge, then both blades driven in and torn apart. Hits knock "
     "back and set targets on fire."),
    ("fire.inferno_blast", "Inferno Blast", "Plant your feet and blast fire from both fists: far stronger than Flame "
     "Stream and it sets blocks on fire, but you cannot move while blasting. Meeting another beam head-on starts a "
     "beam clash: mash jump to win it."),
    ("fire.inferno_blast.noon", "Inferno Blast (Noon)", "With the sun's advantage at noon, Inferno Blast starts as a "
     "narrow jet and flares out into an enormous blast sixty blocks long that burns and destroys everything in its path. "
     "It takes your whole stamina bar at once, then burns for up to ten seconds without needing any more."),
    ("lightning.lightning_strike", "Lightning Strike", "Gather energy and fire lightning from your fingertips. Nothing "
     "can block it: not shields, not walls, not spheres of air."),
    ("lightning.redirect", "Redirect", "Catch lightning aimed at you and send it away. No cooldown, but using it when "
     "no lightning is coming leaves you stunned."),
    # earth
    ("earth.grounded", "Grounded", "Passive. You never take suffocation damage, whatever block you are stuck in."),
    ("earth.stone_wall", "Stone Wall", "Hold right click to raise a wall of stone in front of you. It blocks every "
     "ability except lightning. Left click while it stands to push it forward into anyone in its way."),
    ("earth.boulder_throw", "Boulder Throw", "Stamp to raise a boulder that floats where you stood. Left click it to "
     "hurl it where you look. Left alone too long, it sinks back. One boulder at a time."),
    ("earth.rising_pillar", "Rising Pillar", "Look down and hold to raise a stone pillar under you (in mid-air it "
     "forms under your feet at once). Look ahead to make a flat stone bridge form from the point you look at back to you."),
    ("earth.stone_armor", "Stone Armor", "Toggle a full suit of rock: 65% less damage taken, but you move four times "
     "slower. Too much damage breaks it. Long cooldown."),
    ("earth.stone_fists", "Stone Fists", "Toggle to encase your hands in stone. Left click to punch in a combo, hold "
     "left click to block. The rocks crumble away when you stop."),
    ("earth.dust_veil", "Dust Veil", "Toggle a huge dust cloud. Inside it nobody, player or creature, can see further "
     "than two blocks, except you: you see everyone in it outlined. Long cooldown."),
    ("earth.earth_lift", "Earth Lift", "Look at earth and hold right click: the ground shakes in a circle that grows "
     "to a radius of five blocks the longer you hold; let go and that piece of ground tears out and hangs in front of you. "
     "Look at a tree instead to lift the whole tree. Right click again to drop it on whoever is below; it lands where it "
     "falls. Holding it costs stamina."),
    ("earth.earth_wave", "Earth Wave", "Toggle to ride a rolling wave of earth. Anyone in its way is thrown back "
     "hard. Does not work on water."),
    # avatar
    ("air.staff_slash", "Staff Slash", "Wind staff in hand, fighting mode: right click throws a long blade of air instead of "
     "Gust. Short cooldown, long reach, strong knockback."),
    ("avatar.avatar_state", "Avatar State", "Passive. If you would die while in fighting mode, your eyes blaze blue: "
     "you are fully healed, everyone near you is thrown back, and for three minutes you hit much harder, regain "
     "stamina faster and cannot be bloodbent. Once every five Minecraft days."),
    # Avatar State moves (decision 109): what the fighting slots become while the Avatar State lasts
    ("air.sky_maelstrom", "Sky Maelstrom", "Avatar State (air 1-6). You spin up into the sky while a tornado a hundred "
     "blocks high forms around you. It roams, pulls creatures and loose blocks in, whirls and hurts them, carries them "
     "to the top and flings them away to fall. It never touches you. Uses one of the state's three powers; needs the element's full potential."),
    ("air.gale_cannon", "Gale Cannon", "Avatar State (air 7-9). Every stream of air around rushes into your hands; then "
     "aim and press again: a near-instant beam of wind a hundred blocks long, in any direction, through every shield and "
     "block. The beam hangs in the air a moment and can clash with another beam. Uses one of the state's three powers; needs the element's full potential."),
    ("water.oceans_wrath", "Ocean's Wrath", "Avatar State (water). About ten blocks in front of you a tsunami rises, a "
     "hundred and thirty blocks high and a wall of water from one end of the horizon to the other, and rolls forward "
     "over everything. Uses one of the state's three powers; needs the element's full potential."),
    ("blood.blood_frenzy", "Blood Frenzy", "Avatar State (bloodbending 1). Look at a player: every creature around "
     "them, hostile or not, turns on them for thirty seconds. Costs none of the state's power, but has a long cooldown."),
    ("blood.moon_call", "Moon Call", "Avatar State (bloodbending 2). Call the full moon into the sky, day or night: "
     "every waterbender in this world bends with its strength, and bloodbending works. Use again to send it away. "
     "Costs none of the state's power, but has a long cooldown."),
    ("fire.phoenix_dive", "Phoenix Dive", "Avatar State (fire 1-4). Fly a phoenix of fire through its own eyes while "
     "your body stands still and takes 80%% less damage. It explodes where it strikes (or when you press again), with a "
     "pillar of fire from the sky, a huge crater, and a blast wave that tears down and burns everything far around it. "
     "Uses one of the state's three powers; needs the element's full potential."),
    ("fire.comet_fall", "Comet Fall", "Avatar State (fire 5-8). Drag a comet fifty blocks across down from the sky "
     "onto the spot you look at: a giant crater, and for a while every firebender in the world burns as at noon. "
     "Uses one of the state's three powers; needs the element's full potential."),
    ("lightning.sky_splitter", "Sky Splitter", "Avatar State (lightning). A colossal bolt splits the sky and strikes "
     "where you look, instantly, through every shield, leaving a crater. Costs none of the state's power, but has a long cooldown."),
    ("earth.titan_wall", "Titan Wall", "Avatar State (earth 1-3). A wall forty blocks wide and two hundred high tears "
     "out of the ground in front of you and topples over onto everything there. Nobody in its path can escape until it "
     "lands. You cannot be hurt while it rises. Uses one of the state's three powers; needs the element's full potential."),
    ("earth.earthen_moon", "Earthen Moon", "Avatar State (earth 4-8). For ten seconds you tear the ground up "
     "into a ball fifty blocks across high above you, sweeping up creatures with it, then hurl it where you look. "
     "Crushes, breaks armour and leaves a giant crater. Uses one of the state's three powers; needs the element's full potential."),
]
for aid, name, desc in ABILITIES:
    L["ability.avatarbending." + aid] = name
    L["ability.avatarbending." + aid + ".desc"] = desc
for base in ["water.water_spout", "water.tide_shield", "water.water_whip", "water.deep_freeze", "water.crashing_wave",
             "water.icefall", "water.frost_barrage", "water.water_cannon"]:
    L["ability.avatarbending." + base + ".full_moon"] = L["ability.avatarbending." + base] + " (Full Moon)"

L["ability.avatarbending.tag.toggle"] = "Toggle"
L["ability.avatarbending.tag.charge"] = "Charge"
L["ability.avatarbending.tag.water"] = "Needs water"
L["ability.avatarbending.tag.permanent"] = "Permanent"
L["ability.avatarbending.tag.passive"] = "Passive"
L["ability.avatarbending.tag.tap"] = "Tap"
L["ability.avatarbending.tag.hold"] = "Hold"
L["ability.avatarbending.tag.trigger"] = "Double jump"
L["ability.avatarbending.tag.waterskin"] = "Waterskin works"
L["ability.avatarbending.tag.sub"] = "Sub-element"
L["ability.avatarbending.tag.full_moon"] = "Full Moon variant"
L["ability.avatarbending.tag.noon"] = "Noon variant"
L["ability.avatarbending.tag.base"] = "Slot 1"

# ------------------------------------------------------------------ effects, gamerule, damage
L["effect.avatarbending.burn_out"] = "Burn-out"
L["effect.avatarbending.wet"] = "Wet"
L["gamerule.avatarbending.do_burn_out"] = "Bending burn-out"
L["gamerule.avatarbending.do_burn_out.description"] = "Bloodbending and failed techniques cause burn-out (no bending for a while)."
for el, verb in [("air", "was blown away"), ("water", "was swept away"), ("fire", "was burned to a crisp"),
                 ("earth", "was crushed"), ("lightning", "was struck down by lightning"), ("ice", "was impaled by ice"),
                 ("blood", "lost control of their own body")]:
    L[f"death.attack.avatarbending.{el}"] = f"%1$s {verb}"
    L[f"death.attack.avatarbending.{el}.player"] = f"%1$s {verb} by %2$s"

# ------------------------------------------------------------------ messages
L["message.avatarbending.choose_hint"] = "Press G to choose your element."
L["message.avatarbending.choose_first"] = "Choose your element first (press G)."
L["message.avatarbending.already_chosen"] = "You are already a bender of %s."
L["message.avatarbending.avatar_state_start"] = "The Avatar State awakens!"
L["message.avatarbending.avatar_state_end"] = "The Avatar State fades."
L["message.avatarbending.full_potential"] = "You learned the full potential of %s!"
L["message.avatarbending.full_potential.detail"] = "In the Avatar State, your %s abilities now become its giant moves (see the skill tree's Full potential page)."
L["gui.avatarbending.avatar_state.ready"] = "Avatar State: ready"
L["gui.avatarbending.clash.you"] = "You"
L["gui.avatarbending.clash.mash"] = "BEAM CLASH! Mash %s!"
L["gui.avatarbending.clash.stronger"] = "Your blast is the stronger one: it bears down on theirs"
L["gui.avatarbending.clash.weaker"] = "Their blast is stronger: mash harder to hold it!"
L["gui.avatarbending.clash.won"] = "YOUR BLAST BREAKS THROUGH!"
L["gui.avatarbending.clash.lost"] = "OVERPOWERED!"
L["gui.avatarbending.clash.draw"] = "The beams burst: a draw"
L["gui.avatarbending.avatar_state.active"] = "Avatar State: active, %s left"
L["gui.avatarbending.avatar_state.cooldown"] = "Avatar State: ready again in %s"
L["gui.avatarbending.avatar_state.needs_fighting"] = "Only triggers in fighting mode (R)"
for reason, text in [
        ("no_element", "You have no element yet. Press G."),
        ("locked", "%s is not unlocked yet."),
        ("not_fighting", "Enter fighting mode first (R)."),
        ("burn_out", "You are burned out."),
        ("restrained", "You cannot move a muscle!"),
        ("exclusive", "Put your Water Whip away first."),
        ("cooldown", "%s is not ready yet."),
        ("stamina", "Not enough stamina for %s."),
        ("no_water", "Too dry here: no water within 24 blocks (deserts and the Nether need a source or a full waterskin)."),
        ("condition", "You cannot use %s right now."),
        ("not_implemented", "%s is not implemented yet."),
        ("empty_hand", "%s needs an empty hand."),
        ("on_ground", "Stand on solid ground to use %s."),
        ("no_ground", "There is no ground below to use %s."),
        ("no_earth", "Look at earth or a tree to use %s."),
        ("not_in_water", "%s cannot be ridden in water."),
        ("not_wet", "The target must be soaked (Wet) to freeze it."),
        ("no_target", "Look at someone (or at water) to use %s."),
        ("needs_full_moon", "%s only works under a full moon."),
        ("cant_possess", "%s cannot take over that creature."),
        ("avatar_state_only", "%s only exists in the Avatar State."),
        ("avatar_power_spent", "The Avatar State has no power left for %s."),
        ("possessing", "You are in another body: press Puppet Master again to let go first."),
        ("not_on_water", "%s needs a lake, river or the sea under you."),
        ("small_water", "This water is too small for %s."),
        ("avatar.not_avatar", "Only the Avatar chooses slots."),
        ("avatar.bad_slot", "That slot does not exist."),
        ("avatar.already_chosen", "That slot is already chosen."),
        ("avatar.choose_main_first", "Choose your main element (slot 1) first."),
        ("avatar.not_enough_exp", "You need more bending exp for that slot."),
        ("avatar.bad_choice", "That choice is not possible for this slot."),
]:
    L["message.avatarbending.fail." + reason] = text
L["toast.avatarbending.unlock.title"] = "Ability unlocked!"
L["toast.avatarbending.avatar_slot.title"] = "Avatar slot available!"
L["toast.avatarbending.avatar_slot.body"] = "Choose slot %s in the skill tree"
L["toast.avatarbending.full_moon.title"] = "Full moon!"
L["toast.avatarbending.full_moon.body"] = "Your waterbending is at full power"
L["toast.avatarbending.high_noon.title"] = "High noon!"
L["toast.avatarbending.high_noon.body"] = "Inferno Blast is at full power"
L["toast.avatarbending.blue_fire.title"] = "Blue fire!"
L["toast.avatarbending.blue_fire.body"] = "Your flames burn blue: a rare gift"
L["message.avatarbending.blue_fire"] = "Your fire burns blue! Only a few firebenders are born with it. (You can give it up in the skill tree's Settings tab, but it never comes back.)"
L["message.avatarbending.blue_fire_refused"] = "Your flames turn orange again. Blue fire is gone, and it will never return."
L["screen.avatarbending.element_select.title"] = "Choose your element"
L["screen.avatarbending.element_select.prompt"] = "Pick an element to read about it. Your choice is for good."
L["screen.avatarbending.element_select.confirm"] = "Become %s"
L["screen.avatarbending.element_select.pick"] = "Pick an element"
for el, who in [("air", "an Airbender"), ("water", "a Waterbender"), ("fire", "a Firebender"), ("earth", "an Earthbender"),
                ("avatar", "the Avatar")]:
    L[f"screen.avatarbending.element_select.who.{el}"] = who

# skill tree screen
L["screen.avatarbending.skill_tree.title"] = "Bending"
L["screen.avatarbending.tab.tree"] = "Skill tree"
L["screen.avatarbending.tab.hotbar"] = "Fighting hotbar"
L["screen.avatarbending.tab.keys"] = "Keys"
L["screen.avatarbending.tab.settings"] = "Settings"
L["screen.avatarbending.exp"] = "Bending exp: %s"
L["screen.avatarbending.exp_next"] = "Bending exp: %s / %s"
L["screen.avatarbending.exp_max"] = "Bending exp: %s (everything unlocked)"
L["screen.avatarbending.main_element"] = "Main element: %s"
L["screen.avatarbending.no_main"] = "Choose your main element in slot 1"
L["screen.avatarbending.passive"] = "Passive"
L["screen.avatarbending.free"] = "Free"
L["screen.avatarbending.sub_section"] = "%s (sub-element)"
L["subelement.avatarbending.lightning"] = "Lightning"
L["subelement.avatarbending.blood"] = "Bloodbending"
for el, short in [("air", "Freedom, speed and evasion"), ("water", "Flow, control and the pull of the moon"),
                  ("fire", "Power, drive and relentless attack"), ("earth", "Strength, defense and endurance"),
                  ("avatar", "Master of all four elements")]:
    L[f"element.avatarbending.{el}.short"] = short
L["screen.avatarbending.slot"] = "Slot %s"
L["screen.avatarbending.root_hint"] = "Click a symbol to read about it."
L["screen.avatarbending.page.potential"] = "Full potential >"
L["screen.avatarbending.page.slots"] = "< Slots"
L["screen.avatarbending.potential.title"] = "Learned in the world, never with exp"
L["screen.avatarbending.potential.learned"] = "Full potential"
L["screen.avatarbending.potential.locked"] = "Locked"
L["screen.avatarbending.status.potential_learned"] = "Learned: the Avatar State turns slots into this"
L["screen.avatarbending.status.potential_where.air"] = "Locked: the air statues of an air temple sanctuary"
L["screen.avatarbending.status.potential_where.water"] = "Locked: Tui and La, in the Spirit World"
L["screen.avatarbending.status.potential_where.fire"] = "Locked: Roku's spirit, a fire temple at sunset"
L["screen.avatarbending.status.potential_where.earth"] = "Locked: Kyoshi's spirit, Kyoshi Island at midnight"
L["screen.avatarbending.status.sub_where.lightning"] = "Locked: Iroh's lightning scroll (master fire)"
L["screen.avatarbending.status.sub_where.lightning_avatar"] = "Locked: Iroh. Fire abilities %s/%s, soldiers %s/%s"
L["screen.avatarbending.status.sub_where.blood"] = "Locked: Hama's bloodbending scroll (master water)"
L["screen.avatarbending.status.sub_where.blood_avatar"] = "Locked: trade an extra advantage to Tui and La"
L["screen.avatarbending.status.unlocked"] = "Unlocked"
L["screen.avatarbending.status.in_hotbar"] = "Unlocked, in your fighting hotbar"
L["screen.avatarbending.status.needs"] = "Needs %s more bending exp (unlocks at %s)"
L["screen.avatarbending.status.scroll"] = "Learned from a scroll"
L["screen.avatarbending.status.always"] = "Always active"
L["screen.avatarbending.status.free"] = "Comes with your element: no bending exp needed"
L["screen.avatarbending.status.avatar_chosen"] = "Chosen for avatar slot %s"
L["screen.avatarbending.status.avatar_other"] = "Not chosen: slot %s went to %s"
L["screen.avatarbending.status.avatar_available"] = "Available now. Choosing is permanent for slot %s."
L["screen.avatarbending.status.avatar_needs"] = "Slot %s opens at %s bending exp (%s more)"
L["screen.avatarbending.status.avatar_main_first"] = "Choose your main element (slot 1) first"
L["screen.avatarbending.learn"] = "Learn"
L["screen.avatarbending.main.desc"] = ("Makes %1$s your main element. Slot 1 gets %2$s (tap right click) and %3$s "
                                         "(hold right click), you get the %4$s passive, and your %1$s abilities deal "
                                         "%5$s%% more damage.")
L["screen.avatarbending.main.water_extra"] = " Water Spout comes with it."
L["screen.avatarbending.main.name"] = "%s (main element)"
L["screen.avatarbending.hotbar.help"] = "Drag abilities into slots 2-7. Click to add or remove, right click a slot to empty it."
L["screen.avatarbending.hotbar.base"] = "Slot 1 is fixed: tap and hold right click"
L["screen.avatarbending.hotbar.full"] = "All slots are full: drag onto a slot to replace it."
L["screen.avatarbending.hotbar.available"] = "Your abilities"
L["screen.avatarbending.hotbar.locked"] = "Not unlocked yet"
L["screen.avatarbending.hotbar.avatar_unchosen"] = "Avatar slot %s: choose it in the skill tree"
L["screen.avatarbending.hotbar.sub"] = "Sub-element hotbar (arrow keys)"
L["screen.avatarbending.keys.help"] = "Click a key, then press the new one. Esc cancels, Backspace resets. Also in Options > Controls."
L["screen.avatarbending.keys.slot"] = "Ability slot %s"
L["screen.avatarbending.keys.sub"] = "Sub-bending slot %s"
L["screen.avatarbending.keys.sub_up"] = "Sub-element bar on"
L["screen.avatarbending.keys.sub_down"] = "Sub-element bar off"
L["screen.avatarbending.keys.sub_left"] = "Sub-element slot 1"
L["screen.avatarbending.keys.sub_right"] = "Sub-element slot 2"
L["screen.avatarbending.keys.listening"] = "> press a key <"
L["screen.avatarbending.keys.reset_all"] = "Reset all"
L["screen.avatarbending.keys.conflict_mod"] = "Used twice in fighting mode"
L["screen.avatarbending.keys.conflict_vanilla"] = "Also used by: %s"
L["screen.avatarbending.keys.vanilla"] = "Fighting mode, skill tree and element keys are in Options > Controls > Avatar Bending."
L["screen.avatarbending.settings.volume"] = "Bending sounds: %s%%"
L["screen.avatarbending.settings.quality"] = "Effect quality: %s"
L["screen.avatarbending.settings.quality.low"] = "Low"
L["screen.avatarbending.settings.quality.normal"] = "Normal"
L["screen.avatarbending.settings.quality.high"] = "High"
L["screen.avatarbending.settings.slot_numbers"] = "Key labels in the hotbar: %s"
L["screen.avatarbending.settings.cooldown_seconds"] = "Cooldown seconds in the hotbar: %s"
L["screen.avatarbending.settings.on"] = "On"
L["screen.avatarbending.settings.off"] = "Off"
L["screen.avatarbending.settings.saved"] = "Saved to config/avatarbending.json"
L["screen.avatarbending.settings.hotbar_scheme"] = "Fighting hotbar: %s"
L["screen.avatarbending.scheme.title"] = "How do you want to bend?"
L["screen.avatarbending.scheme.keys"] = "Ability keys"
L["screen.avatarbending.scheme.scroll"] = "Scroll and click"
L["screen.avatarbending.scheme.keys_desc"] = "Press 1-7 to bend that slot at once (8 and 9: sub-bending), hold the key for hold and charge moves. Abilities that strike with clicks use the mouse with an empty hand. The mouse wheel scrolls your items as usual."
L["screen.avatarbending.scheme.scroll_desc"] = "The number keys and the mouse wheel pick a slot, and right click bends it. Alt + wheel changes the held item. This is how fighting mode worked before."
L["screen.avatarbending.scheme.later"] = "You can switch any time in the skill tree's Settings tab."
L["screen.avatarbending.settings.hotbar_scheme.keys"] = "number keys"
L["screen.avatarbending.settings.hotbar_scheme.scroll"] = "scroll + right click"
L["screen.avatarbending.settings.blue_fire"] = "Give up blue fire"
L["screen.avatarbending.settings.blue_fire_confirm"] = "Click again: gone for good!"
L["screen.avatarbending.settings.blue_fire_hint"] = "Blue fire never comes back once given up."
L["options.avatarbending.volume"] = "Avatar Bending"

# ------------------------------------------------------------------ hostile benders (phase 9)
for ent, name in [("air_bender", "Air Bender"), ("water_bender", "Water Bender"), ("fire_bender", "Fire Bender"),
                  ("earth_bender", "Earth Bender"), ("fire_nation_soldier", "Fire Nation Soldier")]:
    L["entity.avatarbending." + ent] = name
    L["item.avatarbending." + ent + "_spawn_egg"] = name + " Spawn Egg"

# ------------------------------------------------------------------ items (phase 10)
L["item.avatarbending.waterskin"] = "Waterskin"
L["item.avatarbending.wind_staff"] = "Wind Staff"
L["item.avatarbending.bloodbending_scroll"] = "Bloodbending Scroll"
L["item.avatarbending.firebending_scroll"] = "Firebending Scroll"
L["item.avatarbending.lightning_scroll"] = "Lightning Scroll"
for key, text in [
        ("blood.not_master", "I'm not experienced enough. I should train more until I am a water master."),
        ("blood.not_fit", "I'm not fit for this technique."),
        ("blood.confused", "You're confused what this scroll means."),
        ("blood.learned", "You feel your connection with water being way stronger than before."),
        ("blood.known", "You already know bloodbending."),
        ("fire.not_fit", "You're not fit for this."),
        ("fire.learned", "You feel the sun fueling you. You're stronger in sun light now."),
        ("fire.known", "The sun already fuels you."),
        ("fire.one_extra", "You already learned an extra advantage. The avatar can only learn one."),
        ("fire.traded", "You gave your extra advantage to the spirits. It does not come back."),
        ("lightning.not_master", "Try again when you're stronger."),
        ("lightning.not_fire", "You're not supposed to learn this technique."),
        ("lightning.learned", "Now even lightning will obey you."),
        ("lightning.known", "Lightning already obeys you."),
]:
    L["message.avatarbending.scroll." + key] = text
L["message.avatarbending.staff.not_air"] = "Only air benders can use the wind staff."

# ------------------------------------------------------------------ structures and the Spirit World (phase 11)
for bid, name in [("spirit_oasis_stone", "Spirit Oasis Stone"), ("spirit_oasis_grass", "Spirit Oasis Grass"),
                  ("spirit_water", "Spirit Water"), ("spirit_grass", "Spirit Grass"), ("spirit_stone", "Spirit Stone"),
                  ("meditation_mat", "Meditation Mat"), ("spirit_log", "Spirit Wood"), ("spirit_leaves", "Spirit Leaves"),
                  ("spirit_bloom", "Spirit Bloom"), ("spirit_vine", "Spirit Vine"), ("spirit_lantern", "Spirit Lantern"),
                  ("spirit_bricks", "Spirit Bricks")]:
    L["block.avatarbending." + bid] = name
L["message.avatarbending.spirit.pond_hint"] = "Right-click Tui, La or their pond to speak with them."
L["entity.avatarbending.spirit_fish"] = "Spirit Fish"
L["entity.avatarbending.spirit_fish.tui"] = "Tui"
L["entity.avatarbending.spirit_fish.la"] = "La"
L["biome.avatarbending.spirit_meadow"] = "Spirit Meadow"
for key, text in [
        ("spirit.fish_tui", "Tui, the moon, circles La without end."),
        ("spirit.fish_la", "La, the ocean, circles Tui without end."),
        ("spirit.entered", "You crossed into the Spirit World."),
        ("spirit.left", "You wake up where you began your meditation."),
        ("spirit.caught", "The spirits catch you and set you back on the island."),
        ("meditate.temple_calm", "The temple is quiet. Your mind is calm."),
        ("meditate.temple_known", "The sun already fuels you."),
        ("meditate.temple_noon", "The temple waits for the sun at its highest. Come back at noon."),
        ("meditate.temple_have", "The scroll is already here."),
        ("meditate.temple_given", "The temple gave you its scroll today. Come back another day."),
        ("meditate.temple_one_extra", "The flames stay low. You already learned an extra advantage."),
        ("meditate.temple_traded", "The flames stay low. You gave your extra advantage to the spirits."),
        ("meditate.temple_scroll", "Flames rise around you, and a scroll appears in front of you."),
        ("meditate.oasis_calm", "The oasis is peaceful. Only the Avatar can cross into the Spirit World from here."),
        ("meditate.oasis_retry", "Your spirit is restless. Breathe for a moment before you try again."),
        ("meditate.minigame_failed", "The connection slips away. Meditate again to try once more."),
        ("moon.learned", "Your connection with the moon feels stronger as ever. You'll be at your strongest if there's full moon."),
        ("moon.one_extra", "You already learned an extra advantage. The avatar can only learn one."),
        ("moon.traded", "You gave your extra advantage to the spirits. It does not come back."),
        ("moon.choose_main", "The moon is silent. Choose your main element first."),
]:
    L["message.avatarbending." + key] = text
for key, text in [("temple", "Meditating under the sun"), ("oasis", "Reaching for the Spirit World"), ("moon", "The moon is watching"),
                  ("wake", "Waking up")]:
    L["hud.avatarbending.meditate." + key] = text
for key, text in [
        ("minigame.title", "Calm Your Spirit"),
        ("minigame.hint", "Press Space when the moonlight is inside the glow"),
        ("minigame.won", "The veil parts..."),
        ("minigame.missed", "Your focus breaks."),
        ("minigame.keys", "Space / click: focus    Esc: give up"),
        ("dialogue.title", "Tui and La"),
        ("dialogue.accept", "Accept the trade"),
        ("dialogue.stay", "Stay a while"),
        ("dialogue.return", "Return to the oasis"),
        ("dialogue.confirm_yes", "Yes, make the trade"),
        ("dialogue.confirm_no", "Not yet"),
]:
    L["screen.avatarbending." + key] = text
for key, text in [
        ("greet", "Avatar. You crossed the veil to find us."),
        ("offer_1", "We are the moon and the ocean: push and pull, always circling one another."),
        ("offer_2", "You carry a gift that was not born with you: %s."),
        ("offer_3", "Give it back to us, and we will teach you to feel the water inside every living thing. Bloodbending."),
        ("offer_4", "What belongs to your own element stays yours. Only what you learned elsewhere returns to us. "
                    "Once given, it cannot be taken back."),
        ("nothing_1", "You come with empty hands. We trade only for what was given to you beyond your own element."),
        ("nothing_2", "Learn the moon's blessing at the oasis, or the sun's fire at the temple, and return to us."),
        ("known_1", "The water inside living things already answers you."),
        ("known_2", "There is nothing more we can give. Go in peace, Avatar."),
        ("done_1", "It is done. The tides inside every living thing will answer you now."),
        ("done_2", "That power only wakes under the full moon. Use it wisely."),
        ("not_avatar_1", "You are not the Avatar. How did you find your way here?"),
        ("not_avatar_2", "Only the bridge between the worlds may bargain with spirits. Go back to your world."),
        ("trading", "Then close your eyes..."),
        ("gift.moon", "the moon's blessing"),
        ("gift.sun", "the sun's fire"),
        ("gift.and", "%s and %s"),
        ("potential_1", "Avatar. Before anything else: we have watched every one of your lives cross the sea."),
        ("potential_2", "Your water has only known the strength of your arms. Feel the pull of the moon behind it, and the weight of the whole ocean."),
        ("potential_3", "Take them with you. When the Avatar State wakes in you, the sea itself will rise when you call."),
        ("potential_4", "That is the full potential of water. Now, speak: why else did you come?"),
]:
    L["dialogue.avatarbending." + key] = text

# ------------------------------------------------------------------ commands
for key, text in [
        ("element", "%s is now a bender of %s"),
        ("max", "Maxed out %s"),
        ("no_element", "%s has no element"),
        ("no_element_self", "You have no element"),
        ("bad_element", "Unknown element"),
        ("cooldowns_reset", "Cooldowns reset"),
        ("stamina_refill", "Stamina refilled"),
        ("unlockall", "Every ability unlocked"),
        ("moon_force", "Full moon forced on"),
        ("moon_auto", "Full moon follows the real moon again"),
        ("noon_force", "Noon forced on"),
        ("noon_auto", "Noon follows the real time again"),
        ("bluefire.true", "Blue fire on"),
        ("bluefire.false", "Blue fire off"),
        ("xp", "Bending exp is now %s"),
        ("respec", "Avatar choices and unlocks reset"),
        ("sound", "Playing sound"),
        ("unknown_sound", "Unknown sound or cue"),
        ("animtest", "Looping animation %s (stop with /bending debug animtest stop)"),
        ("animtest_stop", "Animation test stopped"),
        ("unknown_animation", "Unknown animation"),
        ("slowmo", "Game speed set to %s"),
        ("config_reload", "Config reloaded"),
        ("not_avatar", "Only the avatar has an Avatar State"),
        ("avatarstate_start", "Avatar State started (the cooldown is not used up)"),
        ("avatarstate_stop", "Avatar State ended"),
        ("avatarstate_ready", "Avatar State ready again"),
        ("spawnnpc", "Spawned a %s"),
        ("spawnnpc_failed", "Could not spawn it here"),
        ("tsunami", "A test tsunami rises %s blocks in front of you and rolls towards you"),
        ("tsunami_failed", "Could not raise a tsunami here"),
        ("spiritworld_enter", "Entered the Spirit World"),
        ("spiritworld_leave", "Left the Spirit World"),
        ("spiritworld_already", "You are already in the Spirit World"),
        ("spiritworld_not_in", "You are not in the Spirit World"),
        ("spiritworld_missing", "The Spirit World could not be opened (see the server log)"),
        ("creative.nostamina.true", "%s now bends without stamina"),
        ("creative.nostamina.false", "%s uses stamina again"),
        ("creative.nocooldowns.true", "%s now bends without cooldowns"),
        ("creative.nocooldowns.false", "%s has cooldowns again"),
        ("creative.avatarstate.true", "%s is now in the Avatar State for good (no power limit, cooldowns, stamina or burn-out)"),
        ("creative.avatarstate.false", "%s leaves the endless Avatar State"),
        ("creative.avatarstate.not_avatar", "%s is not the avatar: only the avatar has an Avatar State"),
        ("creative.sub.true", "%s can now use %s"),
        ("creative.sub.false", "%s can no longer use %s"),
        ("creative.sub.unknown", "Unknown sub-bending: use lightning or blood"),
        ("creative.sub.wrong_element", "%s cannot use %s: it belongs to another element"),
        ("creative.xp", "Gave %s %s exp (now %s)"),
        ("creative.clash.started", "A clash dummy appears ahead. Fire your beam at it, then mash jump!"),
        ("creative.clash.no_beam", "Your element has no beam to clash with (air, fire and water do)"),
        ("creative.clash.no_opponent_beam", "Choose air, fire or water: earth has no beam"),
        ("creative.clash.dummy", "Clash dummy"),
        ("creative.fullpotential.true", "%s learned the full potential of %s"),
        ("creative.fullpotential.false", "%s no longer knows the full potential of %s"),
        ("creative.fullpotential.all", "all four elements"),
        ("blessing.true", "The benders' blessing now shows on %s NPC benders"),
        ("blessing.false", "The benders' blessing is now hidden on %s NPC benders"),
        ("blessing.none", "None of those are NPC benders"),
        ("creative.fullpotential.unknown", "Unknown element: use air, water, fire, earth or all"),
        ("creative.fullpotential.not_avatar", "%s is not the avatar: only the avatar has a full potential"),
]:
    L["command.avatarbending." + key] = text

# ------------------------------------------------------------------ Hama, Iroh and the Water Tribe (requests round 2)
for ent, name in [("hama", "Hama"), ("iroh", "Iroh"), ("water_tribe_bender", "Water Tribe Bender"), ("air_nomad", "Air Nomad"),
                  ("kyoshi_warrior", "Kyoshi Warrior")]:
    L["entity.avatarbending." + ent] = name
    L["item.avatarbending." + ent + "_spawn_egg"] = name + " Spawn Egg"
L["block.avatarbending.hamas_chest"] = "Hama's Locked Chest"
L["block.avatarbending.sun_lens"] = "Sun Lens"
L["item.avatarbending.hamas_key"] = "Hama's Key"
L["item.avatarbending.benders_blessing"] = "Benders' Blessing"
L["item.avatarbending.fire_nation_revenge_potion"] = "Fire Nation Revenge Potion"
for sid, name in [("hamas_village", "Hama's Village"), ("irohs_tea_camp", "Iroh's Tea Camp"), ("air_temple", "an Air Temple"),
                  ("kyoshi_island", "Kyoshi Island")]:
    L["item.avatarbending.map_to." + sid] = "Map to " + name
L["raid.avatarbending.title"] = "Fire Nation Raid"
L["raid.avatarbending.wave"] = "Fire Nation Raid: wave %s of %s"
for key, text in [
        ("raid.wrong_place", "Nothing happens. This potion only works among the Air Nomads or on Kyoshi Island."),
        ("raid.already", "The Fire Nation is already raiding this place."),
        ("raid.start", "War drums on the horizon. The Fire Nation has come for revenge!"),
        ("raid.wave", "Wave %s of %s: the soldiers are coming!"),
        ("raid.cleared", "Wave %s is beaten. Get ready for the next one."),
        ("raid.won", "The raid is over. The Fire Nation is beaten back!"),
        ("raid.reward", "You fought for them: %s bending exp, and maps to places the soldiers spoke of."),
        ("raid.withdrawn", "The Fire Nation withdraws from the raid."),
]:
    L["message.avatarbending." + key] = text
L["message.avatarbending.hamas_chest.locked"] = "It's locked. Whoever owns this chest keeps the key close."
L["message.avatarbending.hamas_chest.unlocked"] = "The old lock gives way."
L["chat.avatarbending.npc_says"] = "<%s> %s"
L["message.avatarbending.possessing"] = "You are %s: %s s left (press Puppet Master again to let go)"
L["message.avatarbending.possessed"] = "%s has taken over your body. You can only watch."
for key, text in [
        ("evil", "Evil meter: %s (Iroh: %s)"),
        ("evil.calm", "calm, will talk and may teach"),
        ("evil.wary", "wary, will talk but keeps his scroll"),
        ("evil.evil", "will attack"),
]:
    L["command.avatarbending." + key] = text
L["screen.avatarbending.dialogue.iroh_title"] = "Iroh"
L["screen.avatarbending.dialogue.iroh_tea"] = "Have a cup of tea"
L["screen.avatarbending.dialogue.iroh_lightning"] = "Ask about lightning"
L["screen.avatarbending.dialogue.iroh_bye"] = "Say goodbye"
# Iroh's dialogue (original lines in his spirit, not quotes)
for key, text in [
        ("greet_calm_1", "Ah, a traveller! Come, sit by the fire. The water is nearly boiling, and tea is always better with company."),
        ("greet_calm_2", "So, what brings you to my little camp? Thirst, curiosity, or both?"),
        ("greet_wary_1", "Hm. You walk with a heavy shadow behind you, friend. I can see it even from here."),
        ("greet_wary_2", "Still, no one is refused a cup of tea at my fire. Sit, if you like. But keep your hands where I can see them."),
        ("tea", "Here you are. Jasmine, my favourite. Drink it slowly: a hurried cup is a wasted cup."),
        ("proverb_0", "Fire is not only for burning. It also warms cold hands and boils water for tea. Remember that."),
        ("proverb_1", "When the road ahead looks dark, take a moment to look back at how far you have already walked."),
        ("proverb_2", "A strong flame starts with a calm breath. Anger only makes smoke."),
        ("proverb_3", "Tea leaves only show their true flavour in hot water. People are much the same."),
        ("proverb_4", "There is no shame in resting. Even the sun goes down every evening, and it rises again all the same."),
        ("proverb_5", "Pride is a heavy pack to carry on a long journey. Put it down, and see how far you can walk."),
        ("thinking", "Hmm..."),
        ("lightning_ask", "Lightning? Ah. It is the coldest kind of fire. You must let your feelings go before it will answer you."),
        ("gift_1", "You have mastered your flames, and your heart is calm. That is rarer than you might think."),
        ("gift_2", "Take this scroll. It holds what I know of lightning. Practise with care, and never let it pass through your heart."),
        ("given_away", "I am sorry, my friend. I already gave my scroll to another student. What I had to give, I have given."),
        ("not_fire", "Lightning is born from fire, and fire does not answer you. But tea? Tea answers everyone."),
        ("not_master", "Your flames are still young. Master every form of fire first, then come back, and we will talk about lightning."),
        ("known", "You already carry the lightning inside you. Remember: in through the stomach, out through the fingers, never through the heart."),
        ("troubled", "Lightning in the hands of a troubled heart only brings ruin. Find your peace first, and then come back to me."),
        ("avatar_fire", "The Avatar, at my humble fire! But lightning grows out of firebending, and yours has barely sprouted. Learn more of the flame first."),
        ("avatar_soldiers", "You know the flame, but not yet what it costs. Face the Fire Nation's soldiers, and come back when ten of them have learned to fear you."),
        ("avatar_taught_1", "So, you have walked through fire and through soldiers, and your heart is still calm. Then sit, and I will show you myself."),
        ("avatar_taught_2", "Feel the energy split, positive and negative, and let it come back together at your fingertips. Breathe... and release."),
        ("avatar_taught_3", "There! The world has many teachers, Avatar. Today, one of them was an old man with a teapot."),
]:
    L["dialogue.avatarbending.iroh." + key] = text
# what the characters and the tribe say in chat
for key, text in [
        ("hama.notice", "Another one, sniffing around an old woman's house... You should have stayed in the village."),
        ("hama.low", "No! I will never be locked away again!"),
        ("hama.defeated", "Take the key, then... You will never understand what they took from me."),
        ("hama.enraged", "You think you have beaten me? I have waited my whole life for a fight like this!"),
        ("iroh.enraged", "Enough. I had hoped it would not come to this."),
        ("iroh.move_breath", "Breathe in... and let it out!"),
        ("iroh.move_volley", "Lightning is the coldest fire. Stand very, very still."),
        ("iroh.move_ring", "Give an old man some room!"),
        ("hama.move_slam", "Your body is mine to command!"),
        ("hama.move_ice", "The cold remembers. Feel it under your feet!"),
        ("hama.move_whirlpool", "Come closer, dear. Come closer..."),
        ("iroh.notice_evil", "I have heard what you have done. I am sorry, but I cannot let you walk away from here."),
        ("iroh.defend", "There is no need for this! ...But if you insist, I will answer."),
        ("iroh.low", "I am getting far too old for this."),
        ("iroh.defeated", "Perhaps... the tea... will have to wait."),
        ("tribe.defend", "You dare attack us in our own city? Benders, to me!"),
        ("air_nomad.defend", "We do not seek a fight, but we will not let you harm the temple. Brothers, sisters!"),
        ("air_nomad.greet_0", "Welcome, friend. The wind brought you here for a reason."),
        ("air_nomad.greet_1", "Have you eaten? There are fruit pies in the kitchen, and nobody counts them."),
        ("air_nomad.greet_2", "The elders say the old cave under the mountain only opens to the wind."),
        ("air_nomad.greet_3", "Detach yourself from your worries. They are heavy, and you cannot fly with heavy things."),
        ("kyoshi_warrior.defend", "You picked the wrong island. Warriors, fans up!"),
        ("kyoshi_warrior.greet_0", "Welcome to Kyoshi Island. Behave, and you will leave in one piece."),
        ("kyoshi_warrior.greet_1", "We train every morning. Strength without discipline is just noise."),
        ("kyoshi_warrior.greet_2", "They say Avatar Kyoshi walks by her statue at midnight. I have never stayed up to see."),
        ("kyoshi_warrior.greet_3", "Our fans are not for cooling off, if that is what you were thinking."),
        ("tribe.greet_0", "The moon watches over our city. Welcome, traveller."),
        ("tribe.greet_1", "Mind the ice by the canal, it gets slippery at night."),
        ("tribe.greet_2", "The oasis lies far beneath the palace. Look down through the moon ice in the great hall and you can see Tui and La circling."),
        ("tribe.greet_3", "Push and pull, like the tide. That is all waterbending is, really."),
]:
    L["npc.avatarbending." + key] = text

# ------------------------------------------------------------------ achievements (27)

# ------------------------------------------------------------------ the sanctuary and the spirits of past Avatars (round 8, decision 115)
# the statues' plaques (read from the pedestal under each statue)
STATUES = [
    ("aang", "Avatar Aang",
     "Aang was the last of the Air Nomads, frozen in ice for a century before he woke to end the Hundred Year War. Gentle and playful, he found ways to win without taking a life."),
    ("yangchen", "Avatar Yangchen",
     "Yangchen of the Western Air Temple was a towering spiritual figure who placed the balance of the world above all else. Long after her time, the nations still kept her festivals."),
    ("dawa", "Avatar Dawa",
     "Dawa was an Air Nomad of the Eastern Air Temple who walked the world for ninety years with nothing but his robe. He ended a famine by teaching rival valleys to share one harvest."),
    ("lhamo", "Avatar Lhamo",
     "Lhamo of the Northern Air Temple meditated for forty days on a single cloud to calm a storm that had raged for a year. Monks still sit in silence on the day it broke."),
    ("korra", "Avatar Korra",
     "Korra of the Southern Water Tribe was a fearless fighter who mastered three elements as a child. She opened the spirit portals and brought spirits and people together again."),
    ("kuruk", "Avatar Kuruk",
     "Kuruk of the Northern Water Tribe was a big-hearted wanderer who spent his life hunting dark spirits that preyed on people. He fought those battles alone, so few knew what they cost him."),
    ("siku", "Avatar Siku",
     "Siku was a healer of the Southern Water Tribe who mended the wounded of both sides through a long war at sea. Her bowl of water is said to have never run dry."),
    ("taqqiq", "Avatar Taqqiq",
     "Taqqiq of the Northern Water Tribe was a hunter who led his people across the ice through the longest winter ever told. He bent the sea itself into a road home."),
    ("roku", "Avatar Roku",
     "Roku was born in the Fire Nation and kept the peace for decades beside his friend, Fire Lord Sozin. He died defending his island home when its volcano erupted."),
    ("szeto", "Avatar Szeto",
     "Szeto served the Fire Lord as a royal advisor and spent his life in the work of government. He used that office to bring order and prosperity to the Fire Nation and to aid the poor."),
    ("hoshen", "Avatar Hoshen",
     "Hoshen was a Fire Nation general who laid down his command the day he learned he was the Avatar. He spent the rest of his life guarding the border villages he had once raided."),
    ("ryuka", "Avatar Ryuka",
     "Ryuka was a dancer from the Fire Nation's southern islands who learned firebending from the dragons. Her flames were said to be warm enough to heal and bright enough to guide ships home."),
    ("kyoshi", "Avatar Kyoshi",
     "Kyoshi was an Earth Kingdom Avatar who lived for over two centuries and stood taller than most men. She split her home peninsula from the mainland to protect it, creating Kyoshi Island."),
    ("salai", "Avatar Salai",
     "Salai was an Earth Kingdom Avatar who travelled the kingdom's roads in a farmer's hat. They are remembered for settling a hundred quarrels with patience rather than force."),
    ("bao_shan", "Avatar Bao Shan",
     "Bao Shan was a quarryman from the mountain villages who could lift a house on his shoulder. As Avatar he raised the stone walls that first sheltered the farmlands of the east."),
    ("lan_yue", "Avatar Lan Yue",
     "Lan Yue grew up in a border fortress and was the most feared earthbender of her age. As Avatar she turned that strength to calming the earthquakes that shook the great desert cities."),
    ("roku_temple", "Avatar Roku",
     "Roku, the Avatar before Aang, watches over the Fire Temple. The gem on his brow marks the temple's guardian."),
    ("kyoshi_island", "Avatar Kyoshi",
     "Kyoshi raised this island from the mainland to protect its people. Her warriors still train in her name with the fans she made famous."),
]
for sid, name, text in STATUES:
    L["statue.avatarbending." + sid] = name
    L["statue.avatarbending." + sid + ".description"] = text
for bid, name in [("sanctuary_stone", "Sanctuary Stone"), ("sanctuary_bricks", "Sanctuary Bricks"), ("sanctuary_tiles", "Sanctuary Tiles"),
                  ("sanctuary_pillar", "Sanctuary Pillar"), ("statue", "Avatar Statue"), ("statue_barrier", "Statue Body"),
                  ("statue_pedestal", "Statue Pedestal"), ("sanctuary_door", "Sanctuary Door"), ("door_barrier", "Sanctuary Doorway")]:
    L["block.avatarbending." + bid] = name
# the way down to the spirit oasis (decision 118)
for bid, name in [("moon_ice", "Moon Ice"), ("oasis_seal", "Moon Seal"), ("moon_dial", "Moon Dial")]:
    L["block.avatarbending." + bid] = name
# the blocks of the spirit wilds (decision 128)
for bid, name in [("spirit_turf", "Spirit Turf"), ("spirit_loam", "Spirit Loam"), ("wild_stone", "Wild Stone"),
                  ("wild_stone_bricks", "Wild Stone Bricks"), ("chiseled_wild_stone", "Chiseled Wild Stone"),
                  ("ashen_stone", "Ashen Stone"), ("soul_ash", "Soul Ash"), ("horn_stone", "Horn Stone"),
                  ("spirit_sand", "Spirit Sand"), ("library_sandstone", "Library Sandstone"), ("library_bricks", "Library Bricks"),
                  ("library_carved", "Carved Library Sandstone"), ("library_tiles", "Library Tiles"), ("library_pillar", "Library Pillar"),
                  ("library_gold", "Gilded Library Trim"), ("library_dark_wood", "Library Dark Wood"),
                  ("library_bookshelf", "Library Scroll Shelf"), ("library_lamp", "Library Lamp"), ("koh_stone", "Koh's Cave Stone"),
                  ("koh_bark", "Dead Tree Bark"), ("koh_roots", "Gnarled Roots"), ("pale_moss", "Pale Moss"),
                  ("spirit_lily", "Spirit Lily"), ("ghost_grass", "Ghost Grass"), ("wisp_cap", "Wisp Cap"), ("soul_reed", "Soul Reed"),
                  # decision 129: the Lantern Marsh, the Elder Grove and the Petal Drifts
                  ("spirit_mud", "Spirit Mud"), ("blossom_turf", "Blossom Turf"), ("elder_log", "Elder Wood"),
                  ("elder_leaves", "Elder Leaves"), ("blossom_leaves", "Blossom Leaves"), ("elder_vine", "Elder Vine"),
                  ("lantern_reed", "Lantern Reed"), ("moon_lotus", "Moon Lotus"),
                  # decision 130: the Still Mirror, the Drifting Isles, the Prism Garden, the Glowcap Hollows, the Ink-Wash Vale
                  ("pearl_sand", "Pearl Sand"), ("pearl_stone", "Pearl Stone"), ("skystone", "Skystone"),
                  ("prism_crystal", "Prism Crystal"), ("opal_ground", "Opal Ground"), ("prism_bloom", "Prism Bloom"),
                  ("glowcap_stem", "Glowcap Stem"), ("glowcap_cap", "Glowcap Cap"), ("glowcap_gills", "Glowcap Gills"),
                  ("spore_moss", "Spore Moss"), ("paper_turf", "Paper Turf"), ("ink_stone", "Ink Stone"), ("ink_wood", "Ink Wood"),
                  ("ink_needles", "Ink Needles"), ("vermilion_lily", "Vermilion Lily")]:
    L["block.avatarbending." + bid] = name
# the spirit wilds' biomes (decisions 128, 129), as the debug screen and the locate command name them
for bid, name in [("spirit_plains", "Spirit Plains"), ("spirit_dunes", "Spirit Dunes"), ("fog_of_lost_souls", "Fog of Lost Souls"),
                  ("lantern_marsh", "Lantern Marsh"), ("elder_grove", "Elder Grove"), ("petal_drifts", "Petal Drifts"),
                  ("still_mirror", "Still Mirror"), ("drifting_isles", "Drifting Isles"), ("prism_garden", "Prism Garden"),
                  ("glowcap_hollows", "Glowcap Hollows"), ("ink_wash_vale", "Ink-Wash Vale")]:
    L["biome.avatarbending." + bid] = name
for key, text in [
        ("oasis_seal.title", "The Seal of the Moon"),
        ("oasis_seal.riddle", "\"Below lies the oasis of the Moon and the Ocean. Show me the Moon as she wakes, from her first light to her full face, and the ice will let you pass.\""),
        ("oasis_seal.hint", "Turn the four moon dials beside the seal with a right click (sneak to turn one back). They are read from left to right; the Moon's light is born on her right side."),
]:
    L["message.avatarbending." + key] = text
L["entity.avatarbending.avatar_spirit"] = "Spirit of a Past Avatar"
L["entity.avatarbending.avatar_spirit.roku"] = "Avatar Roku"
L["entity.avatarbending.avatar_spirit.kyoshi"] = "Avatar Kyoshi"
for key, text in [
        ("statue.worn", "The plaque is worn smooth; nothing can be read."),
        ("sanctuary.progress", "The air Avatars watch you: %s of %s plaques read."),
        ("sanctuary_door.locked", "The great doors do not move. Only the wind opens them."),
        ("avatar_spirit.roku", "The sun lights the gem on Roku's brow. Someone steps out of the stone."),
        ("avatar_spirit.kyoshi", "A mist rises at the foot of the statue. Kyoshi is here."),
]:
    L["message.avatarbending." + key] = text
L["screen.avatarbending.dialogue.farewell"] = "Thank you"
L["screen.avatarbending.seismic.title"] = "Seismic Sense: whom you feel"
L["screen.avatarbending.seismic.player"] = " (player)"
L["key.avatarbending.seismic_menu"] = "Seismic sense: choose whom to show (while crouching)"
for key, text in [
        ("roku.teach_1", "So, the Avatar has come to my temple at last. I have waited a long time for the sun to set on you here."),
        ("roku.teach_2", "Fire is not only anger, and not only the sun. It is the breath of life, the warmth that every living thing carries."),
        ("roku.teach_3", "I lit volcanoes with it, and I failed to stop one. Remember both. Let your fire be as large as it must be, and no larger."),
        ("roku.teach_4", "Take it. When the Avatar State wakes in you, fire will answer you fully. That is its full potential."),
        ("roku.known_1", "You already carry fire's full potential, Avatar."),
        ("roku.known_2", "Walk carefully with it. A spark becomes a wildfire faster than you think."),
        ("roku.stranger_1", "I did not come for you. My words are for another Avatar."),
        ("kyoshi.teach_1", "Midnight on my island, and the Avatar stands at my feet. Good. Stand straight."),
        ("kyoshi.teach_2", "Earth does not bend because you ask it nicely. It bends because you mean it, all the way down to the roots of the world."),
        ("kyoshi.teach_3", "I tore this island from the mainland to keep my people safe. Never apologise for doing what must be done."),
        ("kyoshi.teach_4", "Now you have it: the full potential of earth. When the Avatar State wakes, the ground itself will rise for you."),
        ("kyoshi.known_1", "You already know what the earth can do, Avatar."),
        ("kyoshi.known_2", "Then go and do it. Justice will not wait for you."),
        ("kyoshi.stranger_1", "Not you. I came for the other one. Step aside."),
]:
    L["dialogue.avatarbending." + key] = text


ACHIEVEMENTS = [
    ("choose_your_path", "Choose Your Path", "Pick the element you were born to bend."),
    ("fighting_stance", "Fighting Stance", "Feet apart, hands up. Enter fighting mode."),
    ("first_bend", "First Bend", "Bend your element for the very first time."),
    ("running_on_empty", "Running on Empty", "Push yourself until your stamina is completely gone."),
    ("armor_is_optional", "Armor Is Optional", "Hit an armored opponent with bending. Their armor did nothing."),
    ("duel", "Duel", "Defeat a hostile bender."),
    ("outnumbered", "Outnumbered", "Defeat five hostile benders within 60 seconds."),
    ("apprentice", "Apprentice", "Unlock three abilities."),
    ("elemental_master", "Elemental Master", "Unlock every ability of your element (the Avatar: all seven slots)."),
    ("wind_at_your_back", "Wind at Your Back", "Ride the Air Scooter for 200 blocks."),
    ("chill_out", "Chill Out", "Freeze an enemy solid with Deep Freeze."),
    ("sparks_fly", "Sparks Fly", "Set an enemy on fire with a Fireball."),
    ("skyscraper", "Skyscraper", "Raise a Rising Pillar more than 100 blocks high."),
    ("grand_tour", "Grand Tour", "Visit the Fire Temple, the Northern Water Tribe, Hama's village and Iroh's tea camp."),
    ("ancient_knowledge", "Ancient Knowledge", "Learn a technique from an old scroll."),
    ("high_noon", "High Noon", "Unleash Inferno Blast (Noon) with the sun at its highest."),
    ("moonlit", "Moonlit", "Use a full moon ability under the full moon."),
    ("beyond_the_veil", "Beyond the Veil", "Cross into the Spirit World."),
    ("a_fair_trade", "A Fair Trade", "Give up your extra advantage to Tui and La for bloodbending."),
    ("four_in_one", "Four in One", "Choose to become the Avatar."),
    ("glowing_eyes", "Glowing Eyes", "Survive certain death in the Avatar State."),
    ("true_blue", "True Blue", "Be born with blue fire, like a certain princess."),
    ("lightning_obeys", "Lightning Obeys", "Learn to bend lightning."),
    ("strings_attached", "Strings Attached", "Use Puppet Master on a mob."),
    ("ungrateful_with_a_blessing", "Ungrateful with a Blessing", "Give up your blue fire. It is never coming back."),
    ("full_potential", "Full Potential", "Learn the full potential of an element for the Avatar State."),
    ("the_avatar_whole", "The Avatar, Whole", "Learn the full potential of all four elements."),
    # round 20 (decision 128)
    ("the_way_below", "The Way Below", "Stand on the seal of an element entrance, look up to its glyph and open it with your bending."),
    ("into_the_wilds", "Through the Bottom of the World", "Fall through the bottom of the world into the spirit wilds."),
    ("lost_in_the_fog", "Lost in the Fog", "Let the Fog of Lost Souls possess you."),
    ("peace_of_mind", "Peace of Mind", "Bring your mind back from the brink with food, drink or the Potion of Peaceful."),
    ("spirit_hunter", "Spirit Hunter", "Defeat a wild spirit of the spirit wilds."),
    ("he_who_knows", "He Who Knows Ten Thousand Things", "Speak with Wan Shi Tong in his library."),
    ("you_can_look", "You Can Look...", "Take something from Wan Shi Tong's library. (He will not let you leave with it.)"),
    ("a_ride_home", "A Ride Home", "Be carried out of the spirit wilds by Wan Shi Tong."),
    ("face_to_face", "Face to Face", "Meet Koh, the Face Stealer."),
    ("faceless", "Faceless", "Show Koh an emotion."),
    ("a_face_like_stone", "A Face Like Stone", "Show Koh nothing at all until he lets you go."),
    ("the_face_stealer_falls", "The Face Stealer Falls", "Defeat Koh in his lair."),
    ("push_and_pull", "Push and Pull", "Learn from Koh the secret of reaching Tui and La."),
    ("koizilla", "Koizilla!", "Become the Koizilla."),
    ("clash_of_wills", "Clash of Wills", "Lock beams with another bender."),
    ("the_stronger_will", "The Stronger Will", "Win a beam clash."),
    ("last_stand", "Last Stand", "Defeat a player or a bender with bending while on your last three hearts."),
    ("flying_too_close", "Flying Too Close", "Crash into something at full speed with Fire Jet."),
    ("the_sky_falls", "The Sky Falls", "Call down a Comet Fall in the Avatar State."),
    ("a_moon_of_stone", "A Moon of Stone", "Raise an Earthen Moon in the Avatar State."),
    ("eye_of_the_storm", "Eye of the Storm", "Raise a Sky Maelstrom in the Avatar State."),
    ("the_oceans_wrath", "The Ocean's Wrath", "Raise Ocean's Wrath in the Avatar State."),
    ("walls_of_titans", "Walls of Titans", "Raise a Titan Wall in the Avatar State."),
    ("the_state_mastered", "The Avatar State, Mastered", "Use all ten of the Avatar State's own moves."),
    ("every_achievement", "Avatar of Everything", "Earn every other achievement in the Bending tab."),
    # decision 135: the Avatar trials
    ("the_trials_begin", "The Trials Begin", "Drink the Potion of Trials and meet the orb."),
    ("on_the_wind", "On the Wind", "Pass the trial of air."),
    ("still_waters", "Still Waters", "Pass the trial of water."),
    ("the_long_climb", "The Long Climb", "Pass the trial of earth."),
    ("through_the_fire", "Through the Fire", "Pass the trial of fire."),
    ("the_avatar_reborn", "The Avatar Reborn", "Pass all four trials and become the Avatar."),
]
for aid, title, desc in ACHIEVEMENTS:
    L[f"advancements.avatarbending.{aid}.title"] = title
    L[f"advancements.avatarbending.{aid}.description"] = desc

# ---------------------------------------------------------------- the Koizilla (decision 126)
for aid, name, desc in [
    ("koizilla.fists", "Fists of the Ocean", "Koizilla. No cooldown. Click to punch at what you look at; look down at the "
     "ground and click to bring both fists down on it. Hold the button to grab: a creature under the crosshair, or else a "
     "piece of the ground, torn out whole. Click again to throw what you hold at what you look at."),
    ("koizilla.oceans_wrath", "Ocean's Wrath", "Koizilla. The giant lifts its arms and throws them forward: the tsunami of "
     "the Avatar State rises in front of it and rolls away over everything. Cannot be used inside a Koizilla's domain."),
    ("koizilla.domain", "Koizilla's Domain", "Koizilla. The giant raises its hands and a body of glowing water rises round it: "
     "a sheer wall two hundred blocks out and a hundred and fifty high on the inside, sloping down outwards to the ground. "
     "Whoever gets into its water is hurt; those trying to get out are pushed back in, those outside are washed back down "
     "the slope. No tsunami can be raised inside. One minute's cooldown."),
    ("koizilla.ice_spikes", "Glacier Spikes", "Koizilla. A line of frost runs through the ground to where you look and "
     "clusters of massive ice crystals burst out there, leaning every way, the ground frosted round them. Whoever one "
     "grows into is hurt badly, thrown and slowed. The ice crumbles after a few seconds. Half a second's cooldown: cast "
     "it again and again."),
    # decision 128
    ("koizilla.water_form", "Water Form", "Koizilla. The giant pours itself into a mass of living water with La's blue light "
     "in it, for travelling: fast on land, faster in water, never hurt by a fall. Scroll to make the water bigger or "
     "smaller. It squeezes through any gap you fit through lying down. In water it is invisible but for the light; you see "
     "its outline. Use it again where the sky is open and the giant rises out of the water."),
    ("koizilla.whirlpool", "Whirlpool", "Koizilla. Only in deep water. The giant stirs the sea and a huge whirlpool opens where "
     "you look: everything round it is dragged round and in and pulled under at its eye, and whatever is inside is hurt "
     "again and again, worst at the eye. It never takes you."),
    ("koizilla.spirit_regeneration", "Spirit Regeneration", "Koizilla. Hold still: the water round you is drawn into La's light "
     "and the form's spirit fills again, by more the more water there is. Moving breaks it."),
]:
    L["ability.avatarbending." + aid] = name
    L["ability.avatarbending." + aid + ".desc"] = desc
L["key.avatarbending.koizilla"] = "Become the Koizilla"
# decision 128: the spirit wilds
L["message.avatarbending.spirit_wilds.fall_in"] = "The dark gives way to light: you are falling into the spirit wilds."
L["entity.avatarbending.lost_soul"] = "Lost Soul"
for ent, name in (("lantern_wisp", "Lantern Wisp"), ("hollow_stag", "Hollow Stag"), ("ink_serpent", "Ink Serpent"), ("mask_watcher", "Mask Watcher"),
                  ("stone_crab", "Stone Crab"), ("bog_lurker", "Bog Lurker"), ("root_warden", "Root Warden"),
                  ("petal_swarm", "Petal Swarm")):
    L["entity.avatarbending." + ent] = name
L["effect.avatarbending.peace_of_mind"] = "Peace of Mind"
for kind, word in (("potion", "Potion"), ("splash_potion", "Splash Potion"), ("lingering_potion", "Lingering Potion")):
    L[f"item.minecraft.{kind}.effect.peaceful"] = f"{word} of Peaceful"
L["item.minecraft.tipped_arrow.effect.peaceful"] = "Arrow of Peace"
# decision 130: the Potion of Spirit Passage (the void cannot hurt you: the way into the spirit wilds)
L["effect.avatarbending.spirit_passage"] = "Spirit Passage"
for kind, word in (("potion", "Potion"), ("splash_potion", "Splash Potion"), ("lingering_potion", "Lingering Potion")):
    L[f"item.minecraft.{kind}.effect.spirit_passage"] = f"{word} of Spirit Passage"
L["item.minecraft.tipped_arrow.effect.spirit_passage"] = "Arrow of Spirit Passage"
L["message.avatarbending.spirit_wilds.no_passage"] = "The void tears at you: only the Potion of Spirit Passage carries you through to the spirit world"
# decision 130: the element entrances
ELEMENT_WORD = {"fire": ("Fire", "fire", "firebender", "firebending"), "water": ("Water", "water", "waterbender", "waterbending"),
                "earth": ("Earth", "earth", "earthbender", "earthbending"), "air": ("Air", "air", "airbender", "airbending")}
for el, (Big, small, bender, bending) in ELEMENT_WORD.items():
    L[f"block.avatarbending.{el}_seal"] = f"{Big} Seal"
    L[f"block.avatarbending.{el}_glyph"] = f"{Big} Glyph"
    L[f"block.avatarbending.{el}_rune"] = f"{Big} Rune Stone"
    L[f"block.avatarbending.{el}_crystal"] = f"{Big} Crystal"
    L[f"message.avatarbending.entrance.hint.{el}"] = (f"A seal of {small} over a deep well. Look straight up at the glyph and use your "
                                                       f"first ability to open it.")
    L[f"message.avatarbending.entrance.hint_other.{el}"] = f"A seal of {small} over a deep well. Only a {bender} can open it."
    L[f"message.avatarbending.entrance.refuse.{el}"] = f"The seal does not stir: it answers only to {bending}."
    L[f"message.avatarbending.entrance.opened.{el}"] = f"The {small} seal opens. The way below lies open."
L["block.avatarbending.passage_stone"] = "Passage Stone"
L["message.avatarbending.entrance.no_passage"] = ("A cold wind rises from the void far below. Without Spirit Passage it will tear you apart "
                                                  "before you reach the spirit world.")
# decision 131: nothing of an entrance breaks
L["message.avatarbending.entrance.no_break"] = "The way below is sacred: no hand can break it."
L["death.attack.avatarbending.lost_mind"] = "%1$s lost their mind in the fog"
L["death.attack.avatarbending.lost_mind.player"] = "%1$s lost their mind in the fog, fleeing %2$s"
L["hud.avatarbending.insanity"] = "Insanity"
L["hud.avatarbending.possessed"] = "POSSESSED: eat or drink something!"
for ent, name in [("koizilla", "Koizilla"), ("koi_body", "Koizilla"), ("koi_chunk", "Torn Ground"), ("koi_water", "Koizilla's Water"),
                  ("whirlpool", "Whirlpool")]:
    L["entity.avatarbending." + ent] = name
for key, text in [
        ("granted", "La, the ocean spirit, will answer you: press the Koizilla key (B) to become the Koizilla. Sneak three times quickly to end it."),
        ("not_granted", "The ocean spirit does not answer you."),
        ("no_element", "Choose an element first."),
        ("not_now", "You cannot become the Koizilla right now."),
        ("not_here", "The ocean spirit cannot take this form here."),
        ("spent", "La's strength is spent: the Koizilla falls back into the sea."),
        ("spirit_low", "La's strength runs low. Draw the water in (Spirit Regeneration) or the form will break."),
        ("water_no_room", "The giant needs the open sky over it to rise."),
        ("whirlpool_shallow", "A whirlpool needs deep water: the giant must be swimming."),
        ("whirlpool_no_water", "There is no open water there for a whirlpool."),
        ("regen_dry", "There is not enough water here to draw in."),
        ("regen_moved", "Hold still to draw the water in."),
        ("no_room", "The Koizilla needs the open sky above you."),
]:
    L["message.avatarbending.koizilla." + key] = text
L["message.avatarbending.fail.koizilla_only"] = "%s belongs to the Koizilla."
L["message.avatarbending.fail.koizilla_domain"] = "No tsunami rises inside a Koizilla's domain."
L["message.avatarbending.fail.koizilla_water"] = "%s needs the giant, not its water form."
L["command.avatarbending.creative.koizilla.true"] = "%s can now become the Koizilla (the Koizilla key, B)"
L["command.avatarbending.creative.koizilla.false"] = "%s can no longer become the Koizilla"
# decision 128: Wan Shi Tong's library
for bid, name in (("library_entrance", "Library Doorway Marker"), ("library_dome_entrance", "Library Dome Marker"),
                  ("library_guardian", "Library Guardian Marker"), ("koh_lair_center", "Koh's Lair Marker"), ("library_chest", "Library Chest"),
                  ("library_seal", "Wan Shi Tong's Seal")):
    L["block.avatarbending." + bid] = name
L["entity.avatarbending.wan_shi_tong"] = "Wan Shi Tong"
L["item.avatarbending.library_treasure"] = "Property of Wan Shi Tong's library"
L["screen.avatarbending.talk.title"] = "A spirit speaks"
for key, text in [
        ("no_break", "The library's stone does not yield."),
        ("taken_back", "What you took from Wan Shi Tong's library has gone back to it."),
]:
    L["message.avatarbending.library." + key] = text
for key, text in [
        ("taken_1", "Pff. You can look at it, but I won't let you leave with it."),
        ("taken_2", "Every treasure here belongs to the library. And so, for now, do you."),
        ("taken_3", "Hmm. Another one who thinks knowledge fits in a pocket."),
        ("taken_4", "Carry it as far as the door, if you like. The door will not open."),
        ("taken_5", "Put it back where you found it, and we can stay friends."),
        ("taken_6", "Ten thousand years of thieves, and not one of them left with so much as a scroll."),
        ("taken_7", "Melt it, craft it, hide it in a sack. It is still mine."),
        ("taken_8", "You may admire it. Admire it here."),
        ("sealed", "The ways out are closed until everything is back where it belongs."),
        ("returned", "Everything is in its place again. The ways out are open."),
        ("hurt", "You cannot harm a spirit of knowledge, child."),
        ("thief_1", "Not while you carry what is mine. Empty your pockets first."),
        ("stay", "As you wish. My books will wait for you."),
        ("farewell", "Go, then. And remember: what you learned here, you may keep. Nothing else."),
]:
    L["npc.avatarbending.wan_shi_tong." + key] = text
for key, text in [
        ("hall_1", "I am Wan Shi Tong, he who knows ten thousand things, and this is my library."),
        ("hall_2", "Read whatever you like. Look at whatever you like. But nothing that belongs to the library ever leaves it."),
        ("hall_3", "When you wish to return to your world, climb to my dome. I will meet you there and carry you up."),
        ("thief_1", "You carry what is mine. Put it back, every piece of it, and then we may speak of leaving."),
        ("dome_1", "So you have climbed to my dome. From here I can carry you back to the world above."),
        ("dome_2", "Do you wish to go?"),
        ("option.goodbye", "Goodbye."),
        ("option.take_me", "Take me back to the world above."),
        ("option.stay", "Not yet."),
]:
    L["talk.avatarbending.wan_shi_tong." + key] = text
# decision 128: Koh
L["entity.avatarbending.koh"] = "Koh"
L["entity.avatarbending.koh.boss"] = "Koh, the Face Stealer"
for key, text in [
        ("face_taken", "Koh has taken your face. You cannot see, eat or drink until it is yours again: wait, or beat him."),
        ("face_back", "Your face is your own again."),
        ("no_mouth", "You have no mouth to eat or drink with."),
]:
    L["message.avatarbending.koh." + key] = text
L["message.avatarbending.spirit.no_secret"] = ("Tui and La's light is far beyond your reach. Something blocks the way... they say the Face "
                                               "Stealer knows the secret of reaching them.")
for key, text in [
        ("greet", "Ahh... a visitor. How rare. How delicious."),
        ("hint_ask", "You may ask me things, if you like. I know so many secrets."),
        ("talk_1", "Do you know who I am? Most do not keep their faces long enough to ask."),
        ("talk_2", "Such a lovely face. So full of... feeling."),
        ("talk_3", "Stay calm. Stay very, very calm."),
        ("talk_4", "I have so many faces. Fathers. Daughters. Warriors. Even a spirit or two."),
        ("talk_5", "Do not look away. It would be rude."),
        ("talk_6", "Your heart is beating so fast. I can hear it from here."),
        ("talk_7", "Shh. Be still. Still like the dead tree."),
        ("talk_8", "Show me nothing. Nothing at all."),
        ("talk_9", "Did something move behind you? No. Do not turn round."),
        ("talk_10", "The last one who came here smiled at me. I keep that smile very close."),
        ("talk_11", "How long can you keep that face so empty, I wonder."),
        ("talk_12", "Closer. I want to see your eyes."),
        ("talk_13", "Every face tells a story. Yours is about to have a very short one."),
        ("talk_14", "Breathe. Slowly. That's it."),
        ("unmoved", "Hm. A face like stone. Go, before I change my mind."),
        ("fled", "Running? How... interesting. Come back soon."),
        ("not_now", "Hmm? Not now, little face."),
        ("caught_sprint", "You ran. You were afraid. I saw it."),
        ("caught_stop", "You froze. Fear makes such pretty faces."),
        ("caught_look", "You flinched. Your face is mine now."),
        ("caught_key", "Too slow. Your face is mine now."),
        ("caught_attack", "Anger! Delicious anger. Your face is mine."),
        ("fight_start", "So you have come to fight. Let me show you some of my faces."),
        ("defeated", "No... no matter. The dark keeps me. I will be back for your face."),
]:
    L["npc.avatarbending.koh." + key] = text
for key, text in [
        ("ask_1", "You wish to ask me something? Ask, then. Quickly."),
        ("library_1", "The owl's tomb of books? The nearest lies at %s, %s, in the spirit wilds."),
        ("library_2", "He will not let you leave with anything, you know. Not so much as a page."),
        ("library_none", "There is no library of the owl anywhere near. Wander, little face."),
        ("tui_la_1", "Tui and La. Moon and ocean. Push and pull, always circling, always together."),
        ("tui_la_2", "Once they lived as fish in a pond at the edge of the world, and a mortal man killed one of them."),
        ("tui_la_3", "The moon went dark that night. Everyone cried. Oh, the faces I could have taken."),
        ("tui_la_4", "They are back in their pond now, in the Spirit World. They talk only to the Avatar."),
        ("tui_la_5", "But the way to them is closed to anyone who has not been shown it."),
        ("tui_la_6", "I could show you. Would you like to know the secret?"),
        ("secret_1", "Then listen. Sit by the spirit oasis and be still, as you were still before me."),
        ("secret_2", "The one who has looked into my face and shown me nothing will find the way to Tui and La."),
        ("secret_3", "Now go, little avatar. Before I grow hungry again."),
        ("option.library", "Where is the nearest of Wan Shi Tong's libraries?"),
        ("option.tui_la", "Tell me about Tui and La."),
        ("option.nothing", "Nothing."),
        ("option.secret", "Tell me the secret of reaching them."),
        ("option.leave", "..."),
        ("option.goodbye", "Goodbye."),
]:
    L["talk.avatarbending.koh." + key] = text

# decision 135: the Avatar trials
L["item.avatarbending.potion_of_trials"] = "Potion of Trials"
L["block.avatarbending.trial_veil"] = "Trial Veil"
L["block.avatarbending.trial_water"] = "Still Water of the Trials"
L["block.avatarbending.trial_tile"] = "Trial Tile"
L["entity.avatarbending.trial_orb"] = "Shining Orb"
L["entity.avatarbending.trial_ring"] = "Trial Ring"
for trial, name in (("air", "The trial of air"), ("water", "The trial of water"), ("earth", "The trial of earth"), ("fire", "The trial of fire")):
    L["trial.avatarbending." + trial] = name
L["message.avatarbending.fail.trials"] = "Your bending sleeps here: the trials are passed without it."
L["toast.avatarbending.avatar_trials.title"] = "You are the Avatar!"
L["toast.avatarbending.avatar_trials.body"] = "All four trials passed"
for key, text in [
        ("intro_1", "Oh! Oh, hello! Don't panic, don't panic. Your things are perfectly safe, I promise. I'm only looking after them."),
        ("intro_2", "You'll get every last one of them back when you return to your own world. Yes, even the pointy ones. I counted them twice."),
        ("intro_3", "Now then! This is the trial of the Avatar. Air, water, earth and fire: one gate each, one trial each."),
        ("intro_4", "Pass all four and you will be the Avatar, and every element will answer you... starting again from the very first "
                    "step, of course. Every Avatar does."),
        ("intro_5", "So! Will you take the trial? No pressure. Well. A little pressure. Ancient, cosmic, destiny-shaped pressure."),
        ("snubbed", "Hey! You walked off in the middle of my speech. Rude! ...I forgive you. Where was I? Ah, yes."),
        ("accepted_1", "Wonderful! I knew you would. Well, I hoped. Well, I knew!"),
        ("accepted_2", "The gates are open. Walk through any one of the four, in any order you like. I'll be waiting on the other "
                       "side. I'm quick like that."),
        ("hall_none", "Back to see me? No trial passed yet, but the gates are still open for you."),
        ("hall_some", "%s of the four trials passed! The gates you have finished are sealed with light. Shall we carry on?"),
        ("menu_air", "Need a breather? I like watching you fly, you know. Do you want to leave this trial and pick another, or give "
                     "up the trials altogether?"),
        ("menu_water", "The water is patient. Are you? You can leave this trial and pick another, or give up the trials "
                       "altogether."),
        ("menu_earth", "Resting on the way up? You can leave this trial and pick another, or give up the trials altogether."),
        ("menu_fire", "Too hot? You can leave this trial and pick another, or give up the trials altogether."),
        ("option.yes", "I will take the trial."),
        ("option.no", "No, take me back."),
        ("option.go", "Let's begin!"),
        ("option.stay", "I'll keep going."),
        ("option.quit", "I want to quit the trials."),
        ("option.exit", "Take me back to the hall: I'll try another trial."),
        ("option.goodbye", "Goodbye."),
]:
    L["talk.avatarbending.trial_orb." + key] = text
for key, text in [
        ("missing", "The potion fizzles and goes still: the way to the trials cannot be found."),
        # decision 137: a potion brought into a world played with a classic jar
        ("classic", "The potion stays still: the classic edition of the mod has no trials. Its Avatar is chosen on the element "
                    "selection screen."),
        ("already_in", "You are already in the trials."),
        ("no_element", "Choose your element before you take the Avatar's trial."),
        ("already_avatar", "You are already the Avatar."),
        ("not_now", "You cannot drink this right now."),
        ("not_your_orb", "This orb is waiting for someone else."),
        ("exited", "The orb whisks you back to the hall. Choose another gate."),
        ("declined", "You are back in your world, with all your things. The potion is gone, and the dragon egg has returned to the "
                     "End."),
        ("quit", "You have left the trials. Your things are yours again; the potion is gone, and the dragon egg has returned to the "
                 "End."),
        ("passed", "%s: passed! (%s of %s)"),
        ("avatar", "You have passed the trials. You are the Avatar now, and every element answers you; the gifts of %s stay "
                   "yours. Your bending begins again from the very first step."),
        ("orb_cheer.air", "The orb twirls: \"You flew like a true airbender!\""),
        ("orb_cheer.water", "The orb ripples: \"So calm! The water hardly noticed you.\""),
        ("orb_cheer.earth", "The orb bounces: \"All the way up! Solid as a rock!\""),
        ("orb_cheer.fire", "The orb flickers: \"Not even singed! Well. Hardly.\""),
        ("explain.air.1", "Orb: \"Air! Fly through every ring in order. The bright gold one is next.\""),
        ("explain.air.2", "Orb: \"Miss a ring, touch anything or fly off, and it's back to the platform.\""),
        ("explain.air.3", "Orb: \"The wings and rockets are only borrowed. Off you go!\""),
        ("explain.water.1", "Orb: \"Water! Cross the pool to the far gate.\""),
        ("explain.water.2", "Orb: \"Move too fast and the water will ripple up and carry you back.\""),
        ("explain.water.3", "Orb: \"Slowly... carefully... like a turtle-duck. Sneaking helps!\""),
        ("explain.earth.1", "Orb: \"Earth! Climb the stones round and round, all the way to the top.\""),
        ("explain.earth.2", "Orb: \"Falling won't hurt you here. Your pride, maybe.\""),
        ("explain.earth.3", "Orb: \"Steady feet, steady heart. Up you go!\""),
        ("explain.fire.1", "Orb: \"Fire! Step onto the squares. All of them but one will flicker red.\""),
        ("explain.fire.2", "Orb: \"Reach the safe square before fire roars up from the rest.\""),
        ("explain.fire.3", "Orb: \"Eight rounds in a row, and don't get burned!\""),
        ("air.searching", "The orb looks for a patch of open sky..."),
        ("air.no_sky", "The orb could not find open sky for the trial of air. Try the gate again in a moment."),
        ("air.ring", "Ring %s of %s!"),
        ("air.touched", "You touched something! Back to the platform."),
        ("air.away", "You flew off the course! Back to the platform."),
        ("air.missed", "You missed a ring! Back to the platform."),
        ("water.stir", "Ripples: %s"),
        ("water.rippled", "The water ripples up and carries you back. Slower!"),
        ("earth.fell", "A fall of %s blocks. The orb: \"Up you get! Again!\""),
        ("fire.round", "Round %s of %s survived!"),
        ("fire.caught", "Caught by the fire after %s rounds! Back to the start."),
]:
    L["message.avatarbending.trials." + key] = text
