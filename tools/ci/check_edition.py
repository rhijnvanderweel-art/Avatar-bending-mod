#!/usr/bin/env python3
"""Checks a built jar against its edition (decision 138): nothing of what the edition leaves out may be in it.

usage: python3 tools/ci/check_edition.py <edition> <jar> [<audit file>] [<libs dir>] [--also <file>...]

Reads editions/<edition>.json (written by tools/gen_editions.py) and looks at:
  - every path in the jar: no class of a left-out module, no file the edition leaves out, no name of a left-out
    module (its traces) and no file named after an id only it registers;
  - every text file (JSON, lang, mixin configs, the manifest): no trace, no id of the mod's namespace only it registers;
  - every class file's constant pool (class, field, method and local names, descriptors, strings): no trace, no
    reference to a left-out class;
  - fabric.mod.json: the edition's title, exactly its extensions' entrypoints and mixin configs, and every class those
    name present in the jar;
  - the audit file the smoke test wrote (debug/EditionAudit: every registry entry of the mod, its advancements, every
    command path): no id only a left-out module registers, no trace;
  - the libs directory: no sources jar for a reduced edition;
  - the files after --also (the config file the jar wrote over an earlier jar's): no trace, no id only it registers.
Prints every problem and exits 1 if there is any.
"""
import json
import re
import struct
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
NS = 'avatarbending'
TEXT = ('.json', '.mcmeta', '.txt', '.MF', '.properties', '.mcfunction', '.accesswidener')


def utf8_constants(data):
	"""The CONSTANT_Utf8 entries of a class file's constant pool."""
	if data[:4] != b'\xca\xfe\xba\xbe':
		raise ValueError('not a class file')
	count = struct.unpack('>H', data[8:10])[0]
	i, idx, out = 10, 1, []
	while idx < count:
		tag = data[i]
		if tag == 1:
			n = struct.unpack('>H', data[i + 1:i + 3])[0]
			out.append(data[i + 3:i + 3 + n].decode('utf-8', 'replace'))
			i += 3 + n
		elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
			i += 5
		elif tag in (5, 6):
			i += 9
			idx += 1
		elif tag in (7, 8, 16, 19, 20):
			i += 3
		elif tag == 15:
			i += 4
		else:
			raise ValueError(f'unknown constant pool tag {tag} at {i}')
		idx += 1
	return out


def main():
	if len(sys.argv) < 3:
		raise SystemExit(__doc__)
	args, also = sys.argv[1:], []
	if '--also' in args:
		also = [Path(a) for a in args[args.index('--also') + 1:]]
		args = args[:args.index('--also')]
	edition, jar = args[0], Path(args[1])
	audit = Path(args[2]) if len(args) > 2 and args[2] else None
	libs = Path(args[3]) if len(args) > 3 else None
	info = json.loads((ROOT / f'editions/{edition}.json').read_text(encoding='utf-8'))
	problems = []
	traces = re.compile('|'.join(info['traces'])) if info['traces'] else None
	allow = info.get('allow', [])
	ids = sorted(info['gone_ids'], key=len, reverse=True)
	id_rx = re.compile(rf'(?<![a-z0-9_]){NS}[:.]({"|".join(map(re.escape, ids))})(?![a-z0-9_])') if ids else None
	gone_classes = [c for c in info['gone_classes']]
	gone_class_rx = re.compile(r'(?<![\w/$])(' + '|'.join(re.escape(c) for c in sorted(gone_classes, key=len, reverse=True)) + r')(?![\w])') \
		if gone_classes else None
	left_files = set(info['exclude']['main_resources']) | set(info['exclude']['client_resources'])

	def found(text):
		hits = []
		if traces:
			for m in traces.finditer(text):
				if not any(a in text[max(0, m.start() - len(a)):m.end() + len(a)] for a in allow):
					hits.append(m.group(0))
		if id_rx:
			hits += [f'{NS}:{m}' for m in id_rx.findall(text)]
		return sorted(set(hits))

	with zipfile.ZipFile(jar) as z:
		names = [n for n in z.namelist() if not n.endswith('/')]
		overlay_dir = ROOT / f'editions/{edition}/resources'
		overlay = {f.relative_to(overlay_dir).as_posix() for f in overlay_dir.rglob('*') if f.is_file()} if overlay_dir.is_dir() else set()
		for n in names:
			hits = found(n)
			if hits:
				problems.append(f'jar path {n} names {", ".join(hits)}')
			if n in left_files and n not in overlay:
				problems.append(f'jar holds {n}, which the edition leaves out')
			if n.endswith('.class'):
				cls = n[:-6].split('$')[0]
				if cls in gone_classes:
					problems.append(f'jar holds the class {n} of a left-out module')
			base = n.rsplit('/', 1)[-1].split('.')[0]
			if re.match(rf'assets/{NS}/(textures|models|blockstates|items|sounds)/', n):
				for i in ids:
					if len(i) > 3 and (base == i or base.startswith(i + '_')):
						problems.append(f'jar file {n} is named after {i}, which only a left-out module registers')
		for n in names:
			data = z.read(n)
			if n.endswith('.class'):
				try:
					consts = utf8_constants(data)
				except ValueError as e:
					problems.append(f'{n}: {e}')
					continue
				for c in consts:
					hits = found(c)
					if gone_class_rx:
						hits += sorted(set(gone_class_rx.findall(c)))
					if hits:
						problems.append(f'{n} holds "{c[:120]}" ({", ".join(hits[:6])})')
			elif n.endswith(TEXT):
				hits = found(data.decode('utf-8', 'replace'))
				if hits:
					problems.append(f'{n} names {", ".join(hits[:10])}')
		# fabric.mod.json: the title, the extensions and the mixin configs the edition holds, all present
		mod = json.loads(z.read('fabric.mod.json').decode('utf-8'))
		if mod.get('name') != info['title']:
			problems.append(f'fabric.mod.json is named "{mod.get("name")}", not "{info["title"]}"')
		sys.path.insert(0, str(ROOT / 'tools'))
		import editions_modules as em
		kept = [m for m in em.MODULES if m in info['modules']]
		want_ext = sorted(em.MODULES[m]['entry'] for m in kept if 'entry' in em.MODULES[m])
		want_client = sorted(em.MODULES[m]['client_entry'] for m in kept if 'client_entry' in em.MODULES[m])
		entry = mod.get('entrypoints', {})
		if sorted(entry.get(f'{NS}:extension', [])) != want_ext:
			problems.append(f'fabric.mod.json lists the extensions {entry.get(f"{NS}:extension", [])}, not {want_ext}')
		if sorted(entry.get(f'{NS}:client_extension', [])) != want_client:
			problems.append(f'fabric.mod.json lists the client extensions {entry.get(f"{NS}:client_extension", [])}, not {want_client}')
		for side, classes in entry.items():
			for c in classes:
				if c.replace('.', '/') + '.class' not in names:
					problems.append(f'the {side} entrypoint {c} is not in the jar')
		configs = [m if isinstance(m, str) else m['config'] for m in mod.get('mixins', [])]
		want_configs = {f'{NS}.mixins.json', f'{NS}.client.mixins.json'}
		for m in kept:
			want_configs |= set(em.MODULES[m].get('mixins', [])) | set(em.MODULES[m].get('client_mixins', []))
		if set(configs) != want_configs:
			problems.append(f'fabric.mod.json lists the mixin configs {sorted(configs)}, not {sorted(want_configs)}')
		for c in configs:
			if c not in names:
				problems.append(f'the mixin config {c} is not in the jar')
				continue
			cfg = json.loads(z.read(c).decode('utf-8'))
			pkg = cfg.get('package', '')
			for key in ('mixins', 'client', 'server'):
				for cls in cfg.get(key, []):
					path = f'{pkg}.{cls}'.replace('.', '/') + '.class'
					if path not in names:
						problems.append(f'{c} lists the mixin {cls}, which is not in the jar')
		for n in names:
			if n.startswith(f'{NS}.') and n.endswith('mixins.json') and n not in configs:
				problems.append(f'the jar holds the mixin config {n}, which fabric.mod.json does not list')
	# what the running jar registered
	if audit is not None:
		if not audit.is_file():
			problems.append(f'no audit file {audit} (the smoke test writes it when AVATARBENDING_AUDIT_FILE is set)')
		else:
			lines = audit.read_text(encoding='utf-8').splitlines()
			registered = 0
			for line in lines:
				if line.startswith('registry '):
					registered += 1
					ident = line.rsplit(' ', 1)[-1]
					if ident.startswith(NS + ':') and ident.split(':', 1)[1].split('/')[-1] in info['gone_ids']:
						problems.append(f'registered: {line}')
						continue
				hits = found(line)
				if hits:
					problems.append(f'audit: {line} ({", ".join(hits)})')
			if registered < 100:
				problems.append(f'the audit file lists only {registered} registry entries of the mod: it looks incomplete')
	if libs is not None and info['left_out']:
		for f in libs.glob(f'avatarbending-{edition}-*-sources.jar'):
			problems.append(f'{f.name}: a reduced edition builds no sources jar')
	for f in also:
		if not f.is_file():
			problems.append(f'no file {f} to check')
			continue
		hits = found(f.read_text(encoding='utf-8', errors='replace'))
		if hits:
			problems.append(f'{f} names {", ".join(hits[:10])}')
	for p in problems[:400]:
		print('EDITION CHECK PROBLEM:', p)
	if problems:
		print(f'EDITION CHECK FAILED: {edition}, {len(problems)} problems in {jar.name}')
		sys.exit(1)
	print(f'EDITION CHECK PASSED: {edition} ({jar.name}: nothing of {", ".join(info["left_out"]) or "nothing"})')


if __name__ == '__main__':
	main()
