#!/usr/bin/env python3
"""The four editions' build data (decision 138): what each jar leaves out, and the shared files rewritten for it.

Every jar is built from the same code. tools/editions_modules.py says which source files belong to each removable
module (the Koizilla, the spirit wilds, the trials of the Avatar and the libraries they share) and which edition leaves
which out. This writes:

  editions/<edition>.json        read by build.gradle: the Java sources and resources the edition leaves out, its
                                 title and extensions; read by tools/ci/check_edition.py: the traces that must not be
                                 found in its jar and the ids that must not be registered;
  editions/<edition>/resources/  the shared files rewritten without what the edition leaves out (the lang file,
                                 sounds.json, the config defaults, tags, loot tables, fabric.mod.json), packed instead
                                 of the originals;
  src/main/resources/fabric.mod.json  the full jar's (every extension, every mixin config).

Then it checks its own work: nothing an edition packs may still name what it leaves out (resource paths, JSON, lang,
and the Java it compiles: identifiers and strings, as comments never reach a jar). Run it after any generator whose
output it reads (gen_structures.py, gen_spirit_wilds.py, gen_trials.py, gen_advancements.py, gen_lang.py,
sound_defs.py, gen_config_history.py, the texture scripts) and after changing a module's files; CI runs it with
--check and fails when its output is not up to date. It replaces tools/gen_lite.py and tools/gen_classic.py.

usage: python3 tools/gen_editions.py [--check]
"""
import fnmatch
import json
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / 'tools'))
import editions_modules as em  # noqa: E402

NS = 'avatarbending'
RES_ROOTS = {'main': ROOT / 'src/main/resources', 'client': ROOT / 'src/client/resources'}
JAVA_ROOTS = {'main': ROOT / 'src/main/java', 'client': ROOT / 'src/client/java', 'gametest': ROOT / 'src/gametest/java'}
OUT = ROOT / 'editions'
TEXT = ('.json', '.mcmeta', '.mcfunction', '.txt')
ASSETS = f'assets/{NS}/'
DATA = f'data/{NS}/'
# the order the extensions are asked in (the entrance seals take slot 1 before the Koizilla's moves do)
EXTENSION_ORDER = ['wilds', 'koizilla', 'trials']

FABRIC_MOD = {
	'schemaVersion': 1,
	'id': NS,
	'version': '${version}',
	'name': None,
	'description': 'Air, water, fire and earth bending, the Avatar, sub-bending, hostile benders, scrolls, temples and a small Spirit World.',
	'authors': ['rhijnvanderweel-art'],
	'contact': {},
	'license': 'All-Rights-Reserved',
	'icon': f'assets/{NS}/icon.png',
	'environment': '*',
	'entrypoints': None,
	'mixins': None,
	'depends': {'fabricloader': '>=0.19.5', 'minecraft': '~26.3', 'java': '>=25', 'fabric-api': '*'},
}


class Problems(list):
	def add(self, edition, text):
		self.append(f'{edition}: {text}')


# ---------------------------------------------------------------------------------------------------------------- Java

def java_files():
	out = set()
	for base in JAVA_ROOTS.values():
		out |= {f.relative_to(ROOT).as_posix() for f in base.rglob('*.java')}
	return out


def module_java(name):
	files = set()
	for p in em.MODULES[name]['java']:
		if p.endswith('/**'):
			base = ROOT / p[:-3]
			if not base.is_dir():
				raise SystemExit(f'{name}: {p} is not a directory')
			files |= {f.relative_to(ROOT).as_posix() for f in base.rglob('*.java')}
		elif (ROOT / p).is_file():
			files.add(p)
		else:
			raise SystemExit(f'{name}: {p} does not exist')
	return files


_COMMENTS = re.compile(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\\n])*"', re.S)


def code_of(path, cache={}):
	"""A Java file without its comments (strings kept): what can reach a class file."""
	if path not in cache:
		src = (ROOT / path).read_text(encoding='utf-8')
		cache[path] = _COMMENTS.sub(lambda m: m.group(0) if m.group(0).startswith('"') else (' ' if not m.group(0).startswith('/*')
			else '\n' * m.group(0).count('\n')), src)
	return cache[path]


_ID_CALL = re.compile(r'(?:\bregister|\bid|\bnewType|new Potion|\bspeaker|\bscene|\bspirit)\(\s*"([a-z0-9_./-]+)"')


def ids_in(files):
	out = set()
	for f in files:
		out |= set(_ID_CALL.findall(code_of(f)))
	return out


def java_root_of(path):
	for side, base in JAVA_ROOTS.items():
		rel = base.relative_to(ROOT).as_posix() + '/'
		if path.startswith(rel):
			return side, path[len(rel):]
	raise SystemExit(f'{path} is in no Java source folder')


# ------------------------------------------------------------------------------------------------------------ resources

def resource_files():
	"""Every resource: path under its root -> (root name, file)."""
	out = {}
	for side, base in RES_ROOTS.items():
		for f in sorted(base.rglob('*')):
			if f.is_file():
				rel = f.relative_to(base).as_posix()
				if rel in out:
					raise SystemExit(f'{rel} is in both resource roots')
				out[rel] = (side, f)
	return out


def load_json(f):
	return json.loads(f.read_text(encoding='utf-8'))


def strings_in(node):
	if isinstance(node, str):
		yield node
	elif isinstance(node, dict):
		for k, v in node.items():
			yield k
			yield from strings_in(v)
	elif isinstance(node, list):
		for v in node:
			yield from strings_in(v)


def ref_path(ref, kind):
	"""'avatarbending:block/x' -> the model or texture file it names, or None for another namespace."""
	if ':' in ref:
		ns, path = ref.split(':', 1)
	else:
		ns, path = 'minecraft', ref
	if ns != NS:
		return None
	return f'{ASSETS}models/{path}.json' if kind == 'model' else f'{ASSETS}textures/{path}.png'


def model_graph(files):
	"""Which models and textures each blockstate, item definition and model uses."""
	uses = {}
	for rel, (_, f) in files.items():
		if not rel.endswith('.json'):
			continue
		if rel.startswith(ASSETS + 'blockstates/') or rel.startswith(ASSETS + 'items/'):
			refs = set()
			for s in strings_in(load_json(f)):
				if re.fullmatch(rf'{NS}:(block|item)/[a-z0-9_/]+', s):
					refs.add(ref_path(s, 'model'))
			uses[rel] = refs
		elif rel.startswith(ASSETS + 'models/block/') or rel.startswith(ASSETS + 'models/item/'):
			j = load_json(f)
			refs = set()
			if isinstance(j.get('parent'), str) and ref_path(j['parent'], 'model'):
				refs.add(ref_path(j['parent'], 'model'))
			for v in (j.get('textures') or {}).values():
				if isinstance(v, str) and not v.startswith('#') and ref_path(v, 'texture'):
					refs.add(ref_path(v, 'texture'))
			uses[rel] = refs
	return uses


def sound_files(sounds):
	"""Sound event -> the .ogg files of this mod it plays."""
	out = {}
	for event, spec in sounds.items():
		refs = set()
		for s in spec.get('sounds', []):
			name = s if isinstance(s, str) else s.get('name')
			typ = 'file' if isinstance(s, str) else s.get('type', 'file')
			if typ == 'file' and name and name.startswith(NS + ':'):
				refs.add(f'{ASSETS}sounds/{name.split(":", 1)[1]}.ogg')
		out[event] = refs
	return out


def advancement_parents(files):
	out = {}
	for rel, (_, f) in files.items():
		if rel.startswith(DATA + 'advancement/') and rel.endswith('.json'):
			key = rel[len(DATA + 'advancement/'):-5]
			parent = load_json(f).get('parent')
			out[key] = parent.split(':', 1)[1] if isinstance(parent, str) and parent.startswith(NS + ':') else None
	return out


def dimension_biomes(files, dimension):
	rel = f'{DATA}dimension/{dimension}.json'
	if rel not in files:
		raise SystemExit(f'no dimension {dimension}')
	return sorted({s.split(':', 1)[1] for s in strings_in(load_json(files[rel][1]).get('generator', {}).get('biome_source', {}))
		if s.startswith(NS + ':')})


# ------------------------------------------------------------------------------------------------------------- traces

def scoped(p):
	"""A trace pattern that can stand inside an alternation: a leading (?i) scoped to the pattern itself."""
	return f'(?i:{p[4:]})' if p.startswith('(?i)') else f'(?:{p})'


def traces_of(modules):
	return [scoped(p) for m in modules for p in em.MODULES[m].get('traces', [])]


def trace_regex(modules):
	pats = traces_of(modules)
	return re.compile('|'.join(pats)) if pats else None


def find_traces(rx, text):
	"""The traces in a text, those inside an allowed string left out."""
	if rx is None:
		return []
	found = []
	for m in rx.finditer(text):
		allowed = False
		for a in em.ALLOW:
			start = text.rfind(a, max(0, m.start() - len(a)), m.end() + len(a))
			if start >= 0 and start <= m.start() and start + len(a) >= m.end():
				allowed = True
				break
		if not allowed:
			found.append(m.group(0))
	return found


def id_regex(ids):
	ids = sorted((i for i in ids if '/' not in i and '.' not in i), key=len, reverse=True)
	if not ids:
		return None
	return re.compile(rf'(?<![a-z0-9_]){NS}[:.]({"|".join(map(re.escape, ids))})(?![a-z0-9_])')


# --------------------------------------------------------------------------------------------------------- an edition

def lang_owned(key, gone, mods, gone_advancements, gone_events, gone_potions, gone_biomes):
	m = re.match(rf'(block|item|entity|effect|biome)\.{NS}\.([a-z0-9_]+)', key)
	if m and (m.group(2) in gone or (m.group(1) == 'biome' and m.group(2) in gone_biomes)):
		return True
	m = re.match(r'item\.minecraft\.(potion|splash_potion|lingering_potion|tipped_arrow)\.effect\.([a-z0-9_]+)$', key)
	if m and m.group(2) in gone_potions:
		return True
	m = re.match(rf'advancements\.{NS}\.([a-z0-9_]+)\.', key)
	if m and m.group(1) in gone_advancements:
		return True
	if key.startswith(f'subtitles.{NS}.') and key[len(f'subtitles.{NS}.'):] in gone_events:
		return True
	return any(re.match(p, key) for mod in mods for p in em.MODULES[mod].get('lang', []))


def strip_config(node, paths, prefix=''):
	out = {}
	for k, v in node.items():
		p = f'{prefix}.{k}' if prefix else k
		if p in paths:
			continue
		out[k] = strip_config(v, paths, p) if isinstance(v, dict) else v
	return out


def strip_loot(node, gone_items, gone_potions):
	"""A loot table without the entries that give a left-out item or potion."""
	if isinstance(node, dict):
		if node.get('type') == 'minecraft:item':
			name = node.get('name', '')
			if name.startswith(NS + ':') and name.split(':', 1)[1] in gone_items:
				return None
			for f in node.get('functions', []):
				if f.get('function') == 'minecraft:set_potion' and str(f.get('id', '')).startswith(NS + ':') \
						and f['id'].split(':', 1)[1] in gone_potions:
					return None
		out = {}
		for k, v in node.items():
			v2 = strip_loot(v, gone_items, gone_potions)
			if v2 is not None:
				out[k] = v2
		return out
	if isinstance(node, list):
		return [x for x in (strip_loot(v, gone_items, gone_potions) for v in node) if x is not None]
	return node


def fabric_mod(edition, kept_modules):
	j = dict(FABRIC_MOD)
	j['name'] = em.EDITIONS[edition]['title']
	ext = [m for m in EXTENSION_ORDER if m in kept_modules]
	entry = {'main': [f'com.{NS}.AvatarBending'], 'client': [f'com.{NS}.client.AvatarBendingClient']}
	if ext:
		entry[f'{NS}:extension'] = [em.MODULES[m]['entry'] for m in ext]
		entry[f'{NS}:client_extension'] = [em.MODULES[m]['client_entry'] for m in ext]
	j['entrypoints'] = entry
	mixins = [f'{NS}.mixins.json', {'config': f'{NS}.client.mixins.json', 'environment': 'client'}]
	for m in ext:
		mixins += em.MODULES[m].get('mixins', [])
		mixins += [{'config': c, 'environment': 'client'} for c in em.MODULES[m].get('client_mixins', [])]
	j['mixins'] = mixins
	return json.dumps(j, indent='\t', ensure_ascii=False) + '\n'


def build(edition, files, problems):
	"""What one edition leaves out and rewrites: (data for editions/<edition>.json, overlay files {path: text})."""
	left = em.left_out(edition)
	kept_mods = [m for m in em.MODULES if m not in left]
	mods_java = {m: module_java(m) for m in em.MODULES}
	all_java = java_files()
	gone_java = set().union(*(mods_java[m] for m in left)) if left else set()
	kept_java = all_java - gone_java
	gone = ids_in(gone_java) - ids_in(kept_java)
	gone_names = {i for i in gone if '/' not in i and '.' not in i}
	excluded = set()

	def exclude(rel, why):
		if rel not in files:
			problems.add(edition, f'{why}: {rel} does not exist')
		excluded.add(rel)

	def exclude_glob(pattern, why):
		hits = [r for r in files if fnmatch.fnmatchcase(r, pattern)]
		if not hits:
			problems.add(edition, f'{why}: {pattern} matches nothing')
		excluded.update(hits)

	for m in left:
		spec = em.MODULES[m]
		for p in spec.get('resources', []):
			exclude_glob(p, m)
		for s in spec.get('structures', []):
			exclude_glob(f'{DATA}structure/{s}/*', m)
			exclude(f'{DATA}worldgen/structure/{s}.json', m)
		for s in spec.get('structure_sets', []):
			exclude(f'{DATA}worldgen/structure_set/{s}.json', m)
			exclude(f'{DATA}tags/worldgen/biome/has_structure/{s}.json', m)
	gone_biomes = set()
	for m in left:
		dim = em.MODULES[m].get('biomes_of')
		if dim:
			for b in dimension_biomes(files, dim):
				gone_biomes.add(b)
				exclude(f'{DATA}worldgen/biome/{b}.json', m)
	# advancements: listed ones and whole trees
	parents = advancement_parents(files)
	gone_adv = set()
	for m in left:
		for a in em.MODULES[m].get('advancements', []):
			key = next((k for k in parents if k.split('/')[-1] == a), None)
			if key is None:
				problems.add(edition, f'{m}: no advancement {a}')
				continue
			gone_adv.add(key)
		top = em.MODULES[m].get('advancement_tree')
		if top:
			roots = [k for k in parents if k.split('/')[-1] == top]
			if not roots:
				problems.add(edition, f'{m}: no advancement {top}')
			for k in parents:
				seen, at = set(), k
				while at and at not in seen:
					if at in roots:
						gone_adv.add(k)
						break
					seen.add(at)
					at = parents.get(at)
	for k in gone_adv:
		exclude(f'{DATA}advancement/{k}.json', 'advancement')
	for k, p in parents.items():
		if k not in gone_adv and p in gone_adv:
			problems.add(edition, f'advancement {k} is kept but its parent {p} is left out')
	gone_adv_names = {k.split('/')[-1] for k in gone_adv}
	# an achievement's icon is a model of the achievement_icon item (and so its texture goes with it below)
	for a in gone_adv_names:
		if f'{ASSETS}models/item/achievement/{a}.json' in files:
			excluded.add(f'{ASSETS}models/item/achievement/{a}.json')
	# what the left-out code registers and nothing kept does
	for i in gone_names:
		for rel in (f'{ASSETS}blockstates/{i}.json', f'{ASSETS}items/{i}.json', f'{DATA}loot_table/blocks/{i}.json',
				f'{ASSETS}textures/mob_effect/{i}.png'):
			if rel in files:
				excluded.add(rel)
		for rel in files:
			base = rel.rsplit('/', 1)[-1].split('.')[0]
			if rel.startswith(f'{ASSETS}textures/entity/{i}/') or (rel.startswith(f'{ASSETS}textures/entity/') and (base == i or base.startswith(i + '_'))) \
					or (rel.startswith(f'{ASSETS}models/mesh/') and (base == i or base.startswith(i + '_'))):
				excluded.add(rel)
	for i in gone:
		if '/' in i and f'{ASSETS}{i}' in files:
			excluded.add(f'{ASSETS}{i}')
	# models and textures only left-out files use (to a fixed point: models use parent models)
	graph = model_graph(files)
	users = {}
	for user, refs in graph.items():
		for r in refs:
			users.setdefault(r, set()).add(user)
	changed = True
	while changed:
		changed = False
		for target, us in users.items():
			if target in files and target not in excluded and us and us <= excluded:
				excluded.add(target)
				changed = True
	for rel in list(excluded):
		if rel.endswith('.png') and rel + '.mcmeta' in files:
			excluded.add(rel + '.mcmeta')
	# item definitions choosing between models: the cases of left-out models go (the achievement icons)
	model_rx = re.compile(rf'{NS}:(block|item)/[a-z0-9_/]+')

	def drops_model(node):
		return any(model_rx.fullmatch(s) and ref_path(s, 'model') in excluded for s in strings_in(node))

	def strip_cases(node):
		if isinstance(node, dict):
			return {k: ([strip_cases(c) for c in v if not drops_model(c)] if k == 'cases' and isinstance(v, list) else strip_cases(v))
				for k, v in node.items()}
		if isinstance(node, list):
			return [strip_cases(v) for v in node]
		return node
	rewritten_models = {}
	for rel in sorted(files):
		if rel in excluded or not (rel.startswith(ASSETS + 'items/') or rel.startswith(ASSETS + 'blockstates/')):
			continue
		j = load_json(files[rel][1])
		if not drops_model(j):
			continue
		j2 = strip_cases(j)
		if rel.startswith(ASSETS + 'blockstates/') or drops_model(j2):
			problems.add(edition, f'{rel} is kept but uses a left-out model')
		rewritten_models[rel] = json.dumps(j2, indent=2, ensure_ascii=False) + '\n'
	# sound events and cues: the module's own, then (to a fixed point) every cue and event that only left-out code and
	# data play; a name built at run time is seen by neither side and stays
	sounds_rel = f'{ASSETS}sounds.json'
	sounds = load_json(files[sounds_rel][1])
	gone_events = {e for e in sounds if any(re.match(p, e) for m in left for p in em.MODULES[m].get('sounds', []))}
	cues = {}
	for rel in files:
		m = re.fullmatch(rf'{DATA}sound_cue/([a-z0-9_]+)/([a-z0-9_]+)\.json', rel)
		if m:
			cues[f'{m.group(1)}.{m.group(2)}'] = rel
	sound_names = set(cues) | set(sounds)
	quoted = re.compile(rf'"(?:{NS}:)?([a-z0-9_]+\.[a-z0-9_.]+)"')
	skip = {sounds_rel, f'{ASSETS}lang/en_us.json'}
	said = {}
	for rel in files:
		if rel.endswith(TEXT) and rel not in skip:
			said[rel] = {x for x in quoted.findall(files[rel][1].read_text(encoding='utf-8')) if x in sound_names}
	said_kept_java = {x for p in kept_java for x in quoted.findall(code_of(p)) if x in sound_names}
	said_gone_java = {x for p in gone_java for x in quoted.findall(code_of(p)) if x in sound_names}
	while left:
		needed = said_kept_java.union(*(v for r, v in said.items() if r not in excluded))
		only = said_gone_java.union(*(v for r, v in said.items() if r in excluded)) - needed
		new_cues = {cues[x] for x in only if x in cues and cues[x] not in excluded}
		new_events = {x for x in only if x in sounds and x not in gone_events}
		if not new_cues and not new_events:
			break
		excluded |= new_cues
		gone_events |= new_events
	plays = sound_files(sounds)
	kept_ogg = set().union(*(plays[e] for e in sounds if e not in gone_events)) if sounds else set()
	for e in gone_events:
		for f in plays[e]:
			if f not in kept_ogg and f in files:
				excluded.add(f)
	gone_potions = set(re.findall(r'new Potion\(\s*"([a-z0-9_]+)"', ''.join(code_of(f) for f in gone_java))) \
		- set(re.findall(r'new Potion\(\s*"([a-z0-9_]+)"', ''.join(code_of(f) for f in kept_java)))
	gone_items = gone_names
	gone_structures = {s for m in left for s in em.MODULES[m].get('structures', []) + em.MODULES[m].get('structure_sets', [])}

	# the shared files rewritten
	overlay = dict(rewritten_models)
	if left:
		lang_rel = f'{ASSETS}lang/en_us.json'
		lang = load_json(files[lang_rel][1])
		lang2 = {k: v for k, v in lang.items() if not lang_owned(k, gone_names, left, gone_adv_names, gone_events, gone_potions, gone_biomes)}
		# a key only the left-out code and data name goes too; a key the packed code or data names must stay (a key
		# built at run time is seen by neither side)
		key_rx = re.compile(r'"([a-z0-9_]+\.[a-z0-9_.]+)"')

		def keys_in(texts):
			return {k for t in texts for k in key_rx.findall(t) if k in lang}
		kept_res = [files[r][1].read_text(encoding='utf-8') for r in sorted(files) if r.endswith(TEXT) and r not in excluded and r not in skip]
		gone_res = [files[r][1].read_text(encoding='utf-8') for r in sorted(excluded) if r.endswith(TEXT) and r not in skip]
		said_kept = keys_in([code_of(f) for f in kept_java] + kept_res)
		said_gone = keys_in([code_of(f) for f in gone_java] + gone_res)
		for k in sorted(said_kept):
			if k not in lang2:
				problems.add(edition, f'the lang key {k} is left out, but the packed code or data uses it')
		lang2 = {k: v for k, v in lang2.items() if not (k in said_gone and k not in said_kept)}
		overlay[lang_rel] = json.dumps(lang2, indent=2, ensure_ascii=False) + '\n'
		overlay[sounds_rel] = json.dumps({k: v for k, v in sounds.items() if k not in gone_events}, indent=2, ensure_ascii=False) + '\n'
		paths = {p for m in left for p in em.MODULES[m].get('config', [])}
		defaults = load_json(files[f'{NS}_defaults.json'][1])
		for p in paths:
			node = defaults
			for part in p.split('.'):
				if not isinstance(node, dict) or part not in node:
					problems.add(edition, f'config section {p} does not exist')
					break
				node = node[part]
		overlay[f'{NS}_defaults.json'] = json.dumps(strip_config(defaults, paths), indent=2, ensure_ascii=False) + '\n'
		old = load_json(files[f'{NS}_old_defaults.json'][1])
		overlay[f'{NS}_old_defaults.json'] = json.dumps({k: v for k, v in old.items()
			if not any(k == p or k.startswith(p + '.') for p in paths)}, indent=1, ensure_ascii=False) + '\n'
		# tags: entries naming what is left out (a tag left with nothing goes too)
		gone_tags = set()
		for rel in sorted(files):
			if rel in excluded and re.match(r'data/[a-z0-9_]+/tags/', rel):
				gone_tags.add(rel)
		for rel in sorted(files):
			m = re.match(r'data/([a-z0-9_]+)/tags/(.+)\.json$', rel)
			if not m or rel in excluded:
				continue
			j = load_json(files[rel][1])
			vals = j.get('values', [])

			def gone_entry(v):
				ident = v if isinstance(v, str) else v.get('id', '')
				tag = ident.startswith('#')
				ident = ident.lstrip('#')
				if not ident.startswith(NS + ':'):
					return False
				name = ident.split(':', 1)[1]
				if tag:
					folder = m.group(2).rsplit('/', 1)[0]
					return f'{DATA}tags/{folder}/{name}.json' in gone_tags
				return name in gone_names or name in gone_biomes or name in gone_structures
			vals2 = [v for v in vals if not gone_entry(v)]
			if len(vals2) != len(vals):
				if vals2:
					j2 = dict(j)
					j2['values'] = vals2
					overlay[rel] = json.dumps(j2, indent=2, ensure_ascii=False) + '\n'
				else:
					excluded.add(rel)
		# loot tables: entries giving what is left out
		for rel in sorted(files):
			if rel.startswith(DATA + 'loot_table/') and rel.endswith('.json') and rel not in excluded:
				j = load_json(files[rel][1])
				j2 = strip_loot(j, gone_items, gone_potions)
				if j2 != j:
					overlay[rel] = json.dumps(j2, indent=2, ensure_ascii=False) + '\n'
	overlay['fabric.mod.json'] = fabric_mod(edition, kept_mods)
	excluded |= {r for r in overlay if r in files}

	# ------------------------------------------------------------------------------------------- the check of its work
	rx = trace_regex(left)
	rx_ids = id_regex(gone_names)
	packed = {}
	for rel, (side, f) in files.items():
		if rel in excluded:
			continue
		packed[rel] = f
	# nothing packed may use a model or texture the edition leaves out
	for user, refs in graph.items():
		if user in excluded and user not in overlay:
			continue
		if user in overlay:
			j = json.loads(overlay[user])
			refs = {ref_path(s, 'model') for s in strings_in(j) if model_rx.fullmatch(s)} if not user.startswith(ASSETS + 'models/') else refs
		for r in sorted(refs):
			if r in files and r in excluded and r not in overlay:
				problems.add(edition, f'{user} is packed but uses {r}, which is left out')
	if left:
		for rel in sorted(set(packed) | set(overlay)):
			for t in find_traces(rx, rel):
				problems.add(edition, f'packed path names a left-out module ({t}): {rel}')
				break
			base = rel.rsplit('/', 1)[-1].split('.')[0]
			for i in gone_names:
				if len(i) > 3 and (base == i or base.startswith(i + '_')) and re.match(rf'{ASSETS}(textures|models|blockstates|items|sounds)/', rel):
					problems.add(edition, f'packed file is named after the left-out id {i}: {rel}')
			if not rel.endswith(TEXT):
				continue
			text = overlay[rel] if rel in overlay else packed[rel].read_text(encoding='utf-8')
			hits = sorted(set(find_traces(rx, text)))
			if rx_ids:
				hits += sorted({f'{NS}:{m}' for m in rx_ids.findall(text)})
			if hits:
				problems.add(edition, f'{rel} still names {", ".join(hits[:8])}')
		for path in sorted(kept_java):
			hits = sorted(set(find_traces(rx, code_of(path))))
			if hits:
				problems.add(edition, f'{path} (code or strings) still names {", ".join(hits[:8])}')
		# what the packed code and data play must be packed (a rewritten file says what it says now)
		needed = said_kept_java.union(*(v for r, v in said.items() if r not in excluded))
		needed |= {x for r, t in overlay.items() if r not in skip and r.endswith(TEXT) for x in quoted.findall(t) if x in sound_names}
		for x in sorted(needed):
			if x in cues and cues[x] in excluded:
				problems.add(edition, f'the packed code or data plays the sound cue {x}, which is left out')
			if x in gone_events:
				problems.add(edition, f'the packed code or data plays the sound {x}, which is left out')
		# effects: sent by the server code, drawn by the client's
		fx_made = re.compile(r'FxPlayer\.register\(\s*"([a-z0-9_.]+)"')
		fx_sent = re.compile(r'\bFx\.send\w*\([^;"]*"([a-z0-9_.]+)"')
		made_kept = {s for p in kept_java for s in fx_made.findall(code_of(p))}
		made_gone = {s for p in gone_java for s in fx_made.findall(code_of(p))} - made_kept
		sent_kept = {s for p in kept_java for s in fx_sent.findall(code_of(p))}
		sent_gone = {s for p in gone_java for s in fx_sent.findall(code_of(p))} - sent_kept
		for s in sorted(sent_kept & made_gone):
			problems.add(edition, f'the packed code sends the effect {s}, which only left-out code draws')
		for s in sorted(made_kept & sent_gone):
			problems.add(edition, f'the packed client draws the effect {s}, which only left-out code sends')

	# what build.gradle and check_edition.py read
	java_ex = {side: [] for side in JAVA_ROOTS}
	for path in sorted(gone_java):
		side, rel = java_root_of(path)
		java_ex[side].append(rel)
	res_ex = {side: [] for side in RES_ROOTS}
	for rel in sorted(excluded):
		res_ex[files[rel][0]].append(rel)
	info = {
		'_comment': 'Written by tools/gen_editions.py (decision 138): do not edit.',
		'edition': edition,
		'title': em.EDITIONS[edition]['title'],
		'modules': kept_mods,
		'left_out': left,
		'exclude': {
			'main_java': java_ex['main'],
			'client_java': java_ex['client'],
			'gametest_java': java_ex['gametest'],
			'main_resources': res_ex['main'],
			'client_resources': res_ex['client'],
		},
		'gone_classes': sorted(p.split('/java/', 1)[1][:-5] for p in gone_java),
		'gone_ids': sorted(gone_names),
		'gone_sounds': sorted(gone_events),
		'traces': traces_of(left),
		'allow': em.ALLOW,
	}
	return info, overlay


def main():
	check = '--check' in sys.argv
	files = resource_files()
	# the full jar's fabric.mod.json lives with the resources (the others in their overlays)
	full_mod = fabric_mod('full', list(em.MODULES))
	problems = Problems()
	outputs = {}
	for edition in em.EDITIONS:
		info, overlay = build(edition, files, problems)
		if edition == 'full':
			overlay.pop('fabric.mod.json')
			info['exclude']['main_resources'] = [r for r in info['exclude']['main_resources'] if r != 'fabric.mod.json']
		outputs[edition] = (info, overlay)
	if problems:
		for p in problems:
			print('PROBLEM', p)
		raise SystemExit(f'gen_editions: {len(problems)} problems')
	wanted = {'src/main/resources/fabric.mod.json': full_mod}
	for edition, (info, overlay) in outputs.items():
		wanted[f'editions/{edition}.json'] = json.dumps(info, indent='\t', ensure_ascii=False) + '\n'
		for rel, text in overlay.items():
			wanted[f'editions/{edition}/resources/{rel}'] = text
	existing = {f.relative_to(ROOT).as_posix() for f in OUT.rglob('*') if f.is_file()} if OUT.exists() else set()
	stale = sorted(existing - set(wanted))
	differ = sorted(p for p, t in wanted.items() if not (ROOT / p).is_file() or (ROOT / p).read_text(encoding='utf-8') != t)
	if check:
		if stale or differ:
			print('gen_editions: out of date:', *(stale + differ)[:20], sep='\n  ')
			raise SystemExit(1)
		print('gen_editions: up to date')
		return
	for p in stale:
		(ROOT / p).unlink()
	for p in differ:
		(ROOT / p).parent.mkdir(parents=True, exist_ok=True)
		(ROOT / p).write_text(wanted[p], encoding='utf-8')
	for d in sorted(OUT.rglob('*'), reverse=True):
		if d.is_dir() and not any(d.iterdir()):
			d.rmdir()
	for edition, (info, overlay) in outputs.items():
		ex = info['exclude']
		print(f"{edition}: leaves out {', '.join(info['left_out']) or 'nothing'}; {len(ex['main_java']) + len(ex['client_java'])} classes, "
			f"{len(ex['main_resources']) + len(ex['client_resources'])} resources, {len(overlay)} files rewritten, {len(info['gone_ids'])} ids")


if __name__ == '__main__':
	main()
