"""The mod's removable extensions (decision 138): which source files belong to each, and which editions leave them out.

Read by tools/gen_editions.py (which writes editions/<edition>.json and the editions' filtered resources) and by
tools/ci/check_edition.py (which checks a built jar). Every path is relative to the repository's root; a pattern
ending in "/**" takes a whole directory.

An extension is a part of the mod that a jar may leave out entirely: its classes are not compiled, its data and assets
are not packed, and nothing it registers exists. The shared code reaches it only through the hooks in
com.avatarbending.extension (Extension, Extensions) and com.avatarbending.client.extension (ClientExtension,
ClientExtensions); the jar's fabric.mod.json lists the extensions it holds as the custom entrypoints
"avatarbending:extension" and "avatarbending:client_extension".
"""

MAIN = 'src/main/java/com/avatarbending/'
CLIENT = 'src/client/java/com/avatarbending/client/'
SHOTS = 'src/gametest/java/com/avatarbending/shots/'

MODULES = {
	# The Koizilla (decisions 126 to 129): the giant of water a player becomes with La.
	'koizilla': {
		'entry': 'com.avatarbending.ability.koizilla.KoizillaExtension',
		'client_entry': 'com.avatarbending.client.koizilla.KoizillaClientExtension',
		'mixins': ['avatarbending.koizilla.mixins.json'],
		'client_mixins': ['avatarbending.koizilla.client.mixins.json'],
		'java': [
			MAIN + 'ability/koizilla/**',
			MAIN + 'entity/KoiBody.java', MAIN + 'entity/KoiChunk.java', MAIN + 'entity/KoiWaterEntity.java',
			MAIN + 'entity/KoizillaEntity.java', MAIN + 'entity/WhirlpoolEntity.java',
			MAIN + 'mixin/koizilla/**',
			CLIENT + 'koizilla/**',
			CLIENT + 'fx/KoizillaClientFx.java',
			CLIENT + 'render/KoiChunkRenderer.java', CLIENT + 'render/KoiWaterRenderer.java',
			CLIENT + 'render/KoizillaPoser.java', CLIENT + 'render/KoizillaRegenVisuals.java',
			CLIENT + 'render/KoizillaRenderer.java', CLIENT + 'render/KoizillaRig.java',
			CLIENT + 'render/KoizillaVisuals.java', CLIENT + 'render/WhirlpoolRenderer.java',
			CLIENT + 'render/model/RigAsset.java',
			CLIENT + 'water/WhirlpoolHoles.java',
			CLIENT + 'mixin/koizilla/**',
			SHOTS + 'KoizillaShots.java',
		],
		# resources (paths under a resource root, src/main/resources or src/client/resources; fnmatch patterns)
		'resources': [
			'avatarbending.koizilla.mixins.json', 'avatarbending.koizilla.client.mixins.json',
			'assets/avatarbending/textures/entity/koizilla/*', 'assets/avatarbending/textures/gui/koizilla/*',
			'assets/avatarbending/textures/gui/sprites/ability/koizilla/*',
			'assets/avatarbending/models/rig/*', 'assets/avatarbending/cutscene/koizilla_*',
			'data/avatarbending/bending_animation/koizilla/*', 'data/avatarbending/sound_cue/koizilla/*',
		],
		'advancements': ['koizilla'],
		# lang keys (regular expressions, matched from the key's start)
		'lang': [r'ability\.avatarbending\.koizilla\.', r'key\.avatarbending\.koizilla$', r'message\.avatarbending\.koizilla\.',
			r'message\.avatarbending\.fail\.koizilla_', r'command\.avatarbending\.creative\.koizilla\.'],
		'config': ['koizilla', 'abilities.koizilla'],
		'sounds': [r'koizilla\.'],
		# names that must not be found anywhere in a jar without it (paths, data, lang, class constants, registries)
		'traces': [r'(?i)koizilla', r'\bkoi_\w', r'\bKoi[A-Z]', r'\bKOI_', r'Whirlpool(Entity|Renderer|Holes)', r'\bRigAsset',
			r'models/rig\b'],
	},
	# The spirit wilds under the bedrock (decisions 128 to 131): its lands, wild spirits, the Fog of Lost Souls, Wan Shi
	# Tong's library, Koh, the element entrances and the Potions of Spirit Passage and Peaceful.
	'wilds': {
		'entry': 'com.avatarbending.spirit.wilds.WildsExtension',
		'client_entry': 'com.avatarbending.client.wilds.WildsClientExtension',
		'mixins': ['avatarbending.wilds.mixins.json'],
		'client_mixins': [],
		'java': [
			MAIN + 'spirit/wilds/**', MAIN + 'spirit/koh/**', MAIN + 'spirit/library/**',
			MAIN + 'world/entrance/**', MAIN + 'world/feature/**',
			MAIN + 'spirit/Insanity.java', MAIN + 'spirit/LostSoulSpawner.java', MAIN + 'spirit/PeacefulLoot.java',
			MAIN + 'spirit/SpiritSpawner.java', MAIN + 'spirit/SpiritWilds.java',
			MAIN + 'npc/LostSoul.java', MAIN + 'npc/Spirit.java',
			MAIN + 'effect/PeaceOfMindEffect.java', MAIN + 'effect/SpiritPassageEffect.java',
			MAIN + 'block/DoorMarkerBlock.java',
			MAIN + 'block/EntranceSealBlock.java', MAIN + 'block/KohLairBlock.java', MAIN + 'block/LibraryChestBlock.java',
			MAIN + 'block/LibraryGuardianBlock.java', MAIN + 'block/MoonLotusBlock.java',
			MAIN + 'block/PrismCrystalBlock.java', MAIN + 'block/SpiritMarkerBlock.java',
			MAIN + 'mixin/wilds/**',
			CLIENT + 'wilds/**', CLIENT + 'fog/**', CLIENT + 'koh/**',
			CLIENT + 'fx/EntranceClientFx.java', CLIENT + 'fx/KohClientFx.java', CLIENT + 'fx/LibraryClientFx.java',
			CLIENT + 'fx/SpiritClientFx.java',
			CLIENT + 'render/FacelessLayer.java', CLIENT + 'render/KohRenderer.java',
			CLIENT + 'render/LostSoulRenderer.java', CLIENT + 'render/SpiritRenderer.java',
			CLIENT + 'render/WanShiTongRenderer.java',
			SHOTS + 'SpiritWildsShots.java', SHOTS + 'EntranceShots.java',
		],
		'resources': [
			'avatarbending.wilds.mixins.json',
			'assets/avatarbending/textures/entity/koh/*', 'assets/avatarbending/textures/entity/wan_shi_tong/*',
			'assets/avatarbending/textures/gui/koh/*',
			'assets/avatarbending/textures/gui/sprites/talk/portrait_koh_*', 'assets/avatarbending/textures/gui/sprites/talk/portrait_wan_shi_tong*',
			'assets/avatarbending/models/mesh/creatures.json', 'assets/avatarbending/models/mesh/koh_*',
			'data/avatarbending/dimension/spirit_wilds.json', 'data/avatarbending/dimension_type/spirit_wilds.json',
			'data/avatarbending/worldgen/noise_settings/*', 'data/avatarbending/worldgen/material_rule/*',
			'data/avatarbending/worldgen/noise/spirit_wilds_*', 'data/avatarbending/worldgen/feature/*',
			'data/avatarbending/worldgen/placed_feature/*', 'data/avatarbending/tags/timeline/in_spirit_wilds.json',
			'data/avatarbending/tags/block/natural_ground.json', 'data/avatarbending/damage_type/lost_mind.json',
			'data/avatarbending/sound_cue/koh/*', 'data/avatarbending/sound_cue/fog/*', 'data/avatarbending/sound_cue/entrance/*',
			'data/avatarbending/sound_cue/spirit/*',
			'data/avatarbending/recipe/brewing/*peaceful*', 'data/avatarbending/recipe/brewing/*awkward_moss_block*',
		],
		# its structures: the template folder, the structure, its set and the set's biome tag go together
		'structures': ['wan_shi_tongs_library', 'kohs_lair', 'fog_horn_1', 'fog_horn_2', 'fog_horn_3', 'fog_horn_4',
			'spirit_ruin_1', 'spirit_ruin_2', 'spirit_ruin_3', 'fire_entrance', 'water_entrance', 'earth_entrance', 'air_entrance'],
		'structure_sets': ['wan_shi_tongs_library', 'kohs_lair', 'fog_horns', 'spirit_ruins', 'fire_entrance', 'water_entrance',
			'earth_entrance', 'air_entrance'],
		# its biomes: every biome of its dimension (the trials' own biome belongs to the trials)
		'biomes_of': 'spirit_wilds',
		'advancements': ['the_way_below', 'into_the_wilds', 'lost_in_the_fog', 'peace_of_mind', 'spirit_hunter', 'he_who_knows',
			'you_can_look', 'a_ride_home', 'face_to_face', 'faceless', 'a_face_like_stone', 'the_face_stealer_falls', 'push_and_pull'],
		'lang': [r'message\.avatarbending\.(spirit_wilds|entrance|library|koh)\.', r'message\.avatarbending\.spirit\.no_secret$',
			r'death\.attack\.avatarbending\.lost_mind', r'hud\.avatarbending\.(insanity|possessed)$',
			r'item\.avatarbending\.library_treasure$', r'npc\.avatarbending\.(wan_shi_tong|koh)\.',
			r'talk\.avatarbending\.(wan_shi_tong|koh)\.'],
		'config': ['spiritWilds', 'entrances', 'fogOfLostSouls', 'spirits', 'library', 'koh'],
		'sounds': [r'koh\.', r'owl\.', r'library\.', r'spirit\.(mask_watcher_stare|v_lurker|v_warden|v_swarm|marsh|grove)$'],
		'traces': [r'(?i)wilds', r'(?i)\bkoh\b', r'\bkoh_', r'\bkohs_', r'Koh[A-Z]', r'\bKOH_', r'(?i)wan[ _]?shi[ _]?tong',
			r'(?i)lost[ _]?souls?', r'(?i)insanity', r'(?i)library', r'(?i)spirit[ _]?passage', r'(?i)peace[ _]?of[ _]?mind',
			r'(?i)potion[ _]of[ _]peaceful', r'(?i)face[ _]?theft', r'(?i)faceless', r'(?i)lost_mind',
			r'(?i)lantern[ _]?wisp', r'(?i)hollow[ _]?stag', r'(?i)ink[ _]?serpent', r'(?i)mask[ _]?watcher', r'(?i)stone[ _]?crab',
			r'(?i)bog[ _]?lurker', r'(?i)root[ _]?warden', r'(?i)petal[ _]?swarm',
			r'(?i)\b(fire|water|earth|air)[ _]entrance', r'(?i)entrance[ _]?(seal|shaft)', r'\bEntrances\b',
			r'(?i)fog[ _]of[ _]lost', r'(?i)glowcap', r'(?i)prism[ _]?(garden|crystal|bloom)', r'(?i)moon[ _]?lotus'],
	},
	# The trials of the Avatar (decision 135): the Potion of Trials, the hall, the orb and the four trials.
	'trials': {
		'entry': 'com.avatarbending.trials.TrialsExtension',
		'client_entry': 'com.avatarbending.client.trials.TrialsClientExtension',
		'mixins': ['avatarbending.trials.mixins.json'],
		'client_mixins': [],
		'java': [
			MAIN + 'trials/**',
			MAIN + 'entity/TrialOrb.java', MAIN + 'entity/TrialRing.java',
			MAIN + 'block/TrialTileBlock.java', MAIN + 'block/TrialVeilBlock.java', MAIN + 'block/TrialWaterBlock.java',
			MAIN + 'item/PotionOfTrialsItem.java',
			MAIN + 'mixin/trials/**',
			CLIENT + 'trials/**',
			CLIENT + 'fx/TrialsClientFx.java',
			CLIENT + 'render/TrialOrbRenderer.java', CLIENT + 'render/TrialRingRenderer.java',
			SHOTS + 'TrialsShots.java',
		],
		'resources': [
			'avatarbending.trials.mixins.json',
			'assets/avatarbending/textures/entity/trials/*', 'assets/avatarbending/textures/gui/sprites/talk/portrait_trial_orb*',
			'data/avatarbending/dimension/trials.json', 'data/avatarbending/dimension_type/trials.json',
			'data/avatarbending/worldgen/biome/trials.json', 'data/avatarbending/tags/timeline/in_trials.json',
			'data/avatarbending/structure/trials/*', 'data/avatarbending/trials/*', 'data/avatarbending/recipe/potion_of_trials.json',
			'data/avatarbending/sound_cue/trials/*',
		],
		# The Trials Begin and every achievement under it
		'advancement_tree': 'the_trials_begin',
		'lang': [r'trial\.avatarbending\.', r'message\.avatarbending\.trials\.', r'message\.avatarbending\.fail\.trials$',
			r'toast\.avatarbending\.avatar_trials\.', r'talk\.avatarbending\.trial_orb\.'],
		'config': ['trials'],
		'sounds': [r'trials\.', r'status\.avatar_trials$'],
		'traces': [r'(?i)\btrials?\b', r'(?i)\btrials?_', r'\bTrials?[A-Z]', r'\bTRIALS?_', r'avatar_trials', r'\bDragonEgg'],
	},
	# Conversations with a speaker's portrait (Wan Shi Tong, Koh, the trials' orb): a library of the wilds and the
	# trials, left out only when both are.
	'talk': {
		'library_of': ['wilds', 'trials'],
		'java': [
			MAIN + 'talk/**',
			CLIENT + 'talk/**',
			CLIENT + 'screen/TalkScreen.java',
		],
		'lang': [r'screen\.avatarbending\.talk\.'],
		'traces': [r'TalkChoice', r'talk_choice', r'TalkScreen', r'TalkClient', r'com[/.]avatarbending[/.]talk[/.]',
			r'screen\.avatarbending\.talk\.', r'talk/portrait_', r'talk\.avatarbending\.'],
	},
	# The element stones (decision 130): the glyphs, rune stones, crystals and passage stone that line the entrances and
	# build the trials' rooms: a library of the wilds and the trials, left out only when both are.
	'stones': {
		'library_of': ['wilds', 'trials'],
		'java': [
			MAIN + 'stones/**',
		],
		'traces': [r'ElementStones', r'ElementCrystalBlock', r'ElementLightBlock', r'ElementMotes', r'com[/.]avatarbending[/.]stones[/.]'],
	},
}

# Besides what a module lists, gen_editions.py leaves out what its code registers and nothing kept uses (the ids in
# register("..."), AvatarBending.id("...") and Payloads.newType("...") calls and the names of new Potion("...")): the
# blockstates, item models and block loot tables of those ids, the models and textures only they use, their lang
# keys, sound events only they play and the sound files only those play, and their entries in tags and loot tables.

# Strings that look like a trace of a left-out module but belong to the shared mod (exact substrings): a match inside
# one of them is not a trace. Keep it short: rename a shared name rather than list it here.
ALLOW = []

# What each edition leaves out (the full jar leaves out nothing). A library goes when every extension using it goes.
EDITIONS = {
	'full': {'title': 'Avatar Bending', 'leaves_out': []},
	'lite': {'title': 'Avatar Bending Lite', 'leaves_out': ['koizilla', 'wilds']},
	'classic': {'title': 'Avatar Bending Classic', 'leaves_out': ['trials']},
	'classic-lite': {'title': 'Avatar Bending Classic Lite', 'leaves_out': ['koizilla', 'wilds', 'trials']},
}


def left_out(edition):
	"""The modules an edition leaves out, libraries included."""
	out = set(EDITIONS[edition]['leaves_out'])
	for name, m in MODULES.items():
		users = m.get('library_of')
		if users and all(u in out for u in users):
			out.add(name)
	return sorted(out)


def kept(edition):
	return [m for m in MODULES if m not in left_out(edition)]
