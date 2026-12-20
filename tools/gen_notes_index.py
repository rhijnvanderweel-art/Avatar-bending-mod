#!/usr/bin/env python3
"""Regenerates the reference appendix of NOTES.md from the source tree.

Everything between the generated:begin and generated:end comment markers in NOTES.md is replaced: abilities (from Abilities.java + en_us.json), animations (every bending_animation JSON with its comment),
sound cues, config defaults, registries, network payloads, data-pack files, tools, and the class index (first
sentences of every class javadoc). The hand-written part above the markers is left alone.

Run from the repository root:  python3 tools/gen_notes_index.py
"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN = ROOT / 'src/main/java/com/avatarbending'
RES = ROOT / 'src/main/resources'
DATA = RES / 'data/avatarbending'
ASSETS = RES / 'assets/avatarbending'
NOTES = ROOT / 'NOTES.md'
BEGIN, END = '<!-- generated:begin -->', '<!-- generated:end -->'


def javadoc_text(raw, sentences=2, cap=420):
    lines = [re.sub(r'^\s*\* ?', '', l) for l in raw.split('\n')]
    text = ' '.join(l.strip() for l in lines if l.strip())
    text = re.sub(r'\{@(?:code|link|linkplain) ([^}]*)\}', r'`\1`', text)
    text = re.sub(r'<[^>]+>', ' ', text)
    text = re.sub(r'\s+', ' ', text).strip()
    out = ' '.join(re.split(r'(?<=[.!?])\s+', text)[:sentences])
    return out if len(out) <= cap else out[:cap - 3] + '...'


def first_sentences(text, n=2, cap=300):
    out = ' '.join(re.split(r'(?<=[.!?])\s+', text.strip())[:n])
    return out if len(out) <= cap else out[:cap - 3] + '...'


# ------------------------------------------------------------------ abilities
def abilities():
    lang = json.loads((ASSETS / 'lang/en_us.json').read_text())
    src = (MAIN / 'ability/Abilities.java').read_text()
    classes = {p.stem for p in (MAIN / 'ability').rglob('*.java')}
    out = ['## A. Abilities', '',
           'From `ability/Abilities.java` (the catalog) and `en_us.json` (name and in-game description). '
           'Numbers live in config `abilities.<element>.<name>` (see section D). Class = the `ActiveAbility`/`Ability` '
           'implementation in `ability/<element>/`.', '']
    pat = re.compile(r'(passive|base|slot|item|sub)\("([a-z_.]+)", (?:Element|SubElement)\.(\w+)(?:, (\d+))?(?:, ActivationType\.(\w+))?'
                     r'|new AbilityDef\("([a-z_.]+)", Element\.(\w+), [^,]+, (\d+),\s*ActivationType\.(\w+)')
    cur = None
    for m in pat.finditer(src):
        if m.group(6):
            kind, aid, el, num, act = 'base', m.group(6), m.group(7), m.group(8), m.group(9)
        else:
            kind, aid, el, num, act = m.groups()[:5]
        group = aid.split('.')[0]
        if group != cur:
            out += ['', f'### {group}', '', '| id | name | where | activation | class | what it does |', '|---|---|---|---|---|---|']
            cur = group
        name = lang.get(f'ability.avatarbending.{aid}', aid)
        desc = lang.get(f'ability.avatarbending.{aid}.desc', '').replace('|', '/').replace('\n', ' ')
        where = {'passive': 'passive', 'base': f'base slot ({num})', 'slot': f'slot {num}', 'item': 'wind staff',
                 'sub': f'sub slot {num}'}[kind]
        cls = ''.join(w.capitalize() for w in aid.split('.')[1].split('_'))
        cls = (f'`{cls}`' if cls in classes else f'`{cls}Ride`' if cls + 'Ride' in classes
               else '`Passives`' if kind == 'passive' else '')
        out.append(f'| `{aid}` | {name} | {where} | {(act or "-").lower()} | {cls} | {desc} |')
    return out


# ------------------------------------------------------------------ animations
def animations():
    base = DATA / 'bending_animation'
    out = ['## B. Animations', '',
           f'Every file under `data/avatarbending/bending_animation/<group>/<name>.json` (id `<group>/<name>`). '
           'Columns: length in ticks, layer, loop, events (name@tick; the server fires the ability hook and the cue '
           'on that tick), cues (event -> sound cue id), animated bones, and the file\'s own `_comment` (what the '
           'motion is). `first_person` = has its own first-person arm keys.', '']
    files = sorted(base.rglob('*.json'))
    cur = None
    for f in files:
        rel = f.relative_to(base).with_suffix('').as_posix()
        group = rel.split('/')[0]
        if group != cur:
            out += ['', f'### {group}', '', '| id | len | layer | loop | events | cues | bones | motion |',
                    '|---|---|---|---|---|---|---|---|']
            cur = group
        d = json.loads(f.read_text())
        ev = ', '.join(f'{k}@{v:g}' if isinstance(v, (int, float)) else k for k, v in (d.get('events') or {}).items())
        cues = ', '.join(f'{k}->{v}' for k, v in (d.get('cues') or {}).items())
        bones = ', '.join((d.get('bones') or {}).keys())
        if d.get('first_person'):
            bones += ' (+first_person)'
        extra = []
        for key in ('attach_arms', 'item_pose', 'root'):
            if key in d:
                extra.append(key)
        # drop the boilerplate sentences about units and attach_arms that many files repeat
        sents = re.split(r'(?<=[.!?])\s+', d.get('_comment', '').strip())
        sents = [x for x in sents if not re.match(r'(Rotations in degrees|attach_arms:|the shoulders follow|t in ticks)', x)]
        comment = first_sentences(' '.join(sents), 3, 360)
        comment = comment.replace('|', '/')
        loop = 'yes' if d.get('loop') else ''
        out.append(f'| `{rel}` | {d.get("length", "")} | {d.get("layer", "")} | {loop} | {ev} | {cues} | {bones}'
                   f'{" [" + ", ".join(extra) + "]" if extra else ""} | {comment} |')
    out += ['', f'{len(files)} animation files.']
    return out


# ------------------------------------------------------------------ sound cues
def sound_cues():
    base = DATA / 'sound_cue'
    out = ['## C. Sound cues', '',
           'A cue (`data/avatarbending/sound_cue/<group>/<name>.json`, id `<group>.<name>`) is a list of layers '
           '`{sound, volume, pitch, pitch_jitter, delay}` played together at the bender for everyone nearby '
           '(`BendingSounds.play(entity, cueId)`). The sound events themselves are in `assets/avatarbending/sounds.json`, '
           'generated from `tools/sound_defs.py` (see SOUNDS.md for every file and where it comes from).', '']
    rows = []
    for f in sorted(base.rglob('*.json')):
        rel = f.relative_to(base).with_suffix('').as_posix().replace('/', '.')
        d = json.loads(f.read_text())
        layers = ', '.join(l['sound'] + (f' +{l["delay"]}t' if l.get('delay') else '') for l in d.get('layers', []))
        rows.append(f'- `{rel}`: {layers}')
    out += rows + ['', f'{len(rows)} cues.']
    return out


# ------------------------------------------------------------------ config
def config():
    d = json.loads((RES / 'avatarbending_defaults.json').read_text())
    out = ['## D. Config defaults', '',
           'One file: `config/avatarbending.json`, defaults in `src/main/resources/avatarbending_defaults.json` '
           '(missing keys are filled from it). Read with `BendingConfig.get().d/f/i/l/b/s("a.b.c")` or '
           '`.section("abilities.fire.fireball")`; `section.variant("fullMoon"|"noon")` overlays a variant. '
           '`_comment` keys are documentation only.', '']

    def flat(x, p):
        for k, v in x.items():
            if k == '_comment':
                continue
            key = f'{p}.{k}' if p else k
            if isinstance(v, dict):
                yield from flat(v, key)
            else:
                yield key, v

    for sec, v in d.items():
        if sec == '_comment':
            continue
        if sec == 'abilities':
            continue
        out += [f'### `{sec}`', '']
        if isinstance(v, dict) and v.get('_comment'):
            out += [v['_comment'], '']
        out.append('```')
        for k, val in flat(v, ''):
            out.append(f'{k} = {json.dumps(val)}')
        out += ['```', '']
    out += ['### `abilities`', '', 'One line per ability: its numbers (`fullMoon`/`noon`/`staff` sub-sections are variant '
            'overrides). The `_comment` of each section describes the ability.', '']
    for el, abil in d['abilities'].items():
        if el == '_comment':
            continue
        out += [f'#### `abilities.{el}`', '']
        for name, sec in abil.items():
            if name == '_comment' or not isinstance(sec, dict):
                continue
            parts = []
            for k, val in sec.items():
                if k == '_comment':
                    continue
                if isinstance(val, dict):
                    inner = ', '.join(f'{a}={json.dumps(b)}' for a, b in val.items() if a != '_comment')
                    parts.append(f'{k}{{{inner}}}')
                else:
                    parts.append(f'{k}={json.dumps(val)}')
            out.append(f'- `{name}`: ' + '; '.join(parts))
        out.append('')
    return out


# ------------------------------------------------------------------ registries
def registries():
    out = ['## E. Registries, payloads and data files', '']
    reg = MAIN / 'registry'

    def names(path, pattern):
        return re.findall(pattern, path.read_text())

    items = names(reg / 'ModItems.java', r'(?:register|scroll)\("([a-z_]+)"')
    blocks = names(reg / 'ModBlocks.java', r'register\w*\("([a-z_]+)"')
    ents = names(reg / 'ModEntities.java', r'register\("([a-z_]+)"')
    parts = names(reg / 'ModParticles.java', r'register\w*\("([a-z_]+)"')
    effects = names(reg / 'ModEffects.java', r'id\("([a-z_]+)"\)')
    rules = names(reg / 'ModGameRules.java', r'"([a-z_]+)"')
    attach = names(reg / 'ModAttachments.java', r'id\("([a-z_]+)"\)')
    npc_variants = re.findall(r'^\t([A-Z]+)\(', (MAIN / 'npc/NpcVariant.java').read_text(), re.M)
    out += [f'- **Items** (`ModItems`): {", ".join(items)}; plus spawn eggs for every NPC entity type.',
            f'- **Blocks** (`ModBlocks`): {", ".join(blocks)}.',
            f'- **Entity types** (`ModEntities`): {", ".join(ents)}; NPC types (`Npcs`, one per `NpcVariant` '
            f'{", ".join(npc_variants)}): air_bender, water_bender, fire_bender, earth_bender, fire_nation_soldier, hama, '
            'iroh, water_tribe_bender.',
            f'- **Particles** (`ModParticles`): {", ".join(parts)}.',
            f'- **Mob effects** (`ModEffects`): {", ".join(effects)}.',
            f'- **Game rules** (`ModGameRules`): {", ".join(rules)}.',
            f'- **Attachments** (`ModAttachments`): {", ".join(attach)}.',
            '- **Structure type** `avatarbending:parts`, piece type `avatarbending:part` (`world/structure/ModStructures`).']
    out += extension_registries() + ['']
    pay = (MAIN / 'net/Payloads.java').read_text()
    out += ['### Network payloads (`net/Payloads.java`)', '']
    doc_re = r'/\*\*((?:(?!\*/).)*)\*/\s*public record (\w+)\(([^)]*)\)'
    for m in re.finditer(doc_re, pay, re.S):
        out.append(f'- `{m.group(2)}({re.sub(r"\s+", " ", m.group(3))})`: {javadoc_text(m.group(1), 2, 260)}')
    names_with_doc = {m.group(2) for m in re.finditer(doc_re, pay, re.S)}
    for m in re.finditer(r'public record (\w+)\(([^)]*)\)', pay):
        if m.group(1) not in names_with_doc:
            out.append(f'- `{m.group(1)}({re.sub(r"\s+", " ", m.group(2))})`')
    out += ['', '### Data-pack and asset files', '']
    for sub in ['structure', 'worldgen', 'loot_table', 'tags', 'dimension', 'dimension_type', 'damage_type', 'function',
                'recipe']:
        files = sorted(p.relative_to(DATA).as_posix() for p in (DATA / sub).rglob('*') if p.is_file())
        if files:
            out.append(f'- `{sub}/` ({len(files)}): ' + ', '.join(f'`{f[len(sub) + 1:]}`' for f in files))
    adv = sorted(p.relative_to(DATA / 'advancement').with_suffix('').as_posix() for p in (DATA / 'advancement').rglob('*.json'))
    out.append(f'- `advancement/` ({len(adv)}): ' + ', '.join(adv))
    tex = sorted(p.relative_to(ASSETS / 'textures').as_posix() for p in (ASSETS / 'textures').rglob('*.png'))
    dirs = {}
    for t in tex:
        dirs.setdefault(t.rsplit('/', 1)[0] if '/' in t else '.', []).append(t)
    out.append(f'- `assets/avatarbending/textures/` ({len(tex)} png): ' +
               ', '.join(f'{k}/ ({len(v)})' for k, v in sorted(dirs.items())))
    ogg = list((ASSETS / 'sounds').rglob('*.ogg'))
    out.append(f'- `assets/avatarbending/sounds/` ({len(ogg)} ogg, own synthesized placeholders; others point at vanilla files)')
    out.append('')
    return out


def extension_registries():
    """What each removable extension registers itself (decision 138): the ids in its main-side Java."""
    import sys
    sys.path.insert(0, str(ROOT / 'tools'))
    import editions_modules as em
    lines = []
    for name, module in em.MODULES.items():
        if 'entry' not in module:
            continue
        ids = []
        for pattern in module['java']:
            if not pattern.startswith(em.MAIN):
                continue
            path = ROOT / pattern[:-3] if pattern.endswith('/**') else ROOT / pattern
            files = sorted(path.rglob('*.java')) if pattern.endswith('/**') else [path]
            for f in files:
                if f.is_file():
                    for i in re.findall(r'(?:register\w*|\bid|spirit|newType)\("([a-z_]+)"', f.read_text()):
                        if i not in ids:
                            ids.append(i)
        entry = module['entry'].removeprefix('com.avatarbending.').replace('.', '/')
        lines.append(f'- **The {name} extension** (`{entry}`, decision 138; left out of the jars that do not hold it): '
                     f'{", ".join(sorted(ids))}.')
    return lines


# ------------------------------------------------------------------ tools
def tools():
    out = ['## F. Tools (`tools/`)', '', 'Python 3 (Pillow, numpy, scipy; ffmpeg for sounds; Blender\'s bpy for tools/blender). First docstring line of each:', '']
    for f in sorted((ROOT / 'tools').rglob('*')):
        if f.suffix not in ('.py', '.sh') or '__pycache__' in f.parts:
            continue
        text = f.read_text()
        m = re.match(r'(?:#![^\n]*\n)?\s*(?:"""|\'\'\')(.*?)(?:"""|\'\'\')', text, re.S)
        doc = ''
        if m:
            doc = first_sentences(' '.join(m.group(1).split()), 2, 260)
        else:
            com = [l[1:].strip() for l in text.split('\n')[:6] if l.startswith('#') and not l.startswith('#!')]
            doc = ' '.join(com)[:260]
        out.append(f'- `{f.relative_to(ROOT).as_posix()}`: {doc}')
    out.append('')
    return out


# ------------------------------------------------------------------ class index
def class_index():
    out = ['## G. Class index', '',
           'Every class, by package, with the first sentences of its javadoc. `main` = `src/main/java` (both sides), '
           '`client` = `src/client/java` (client only).', '']
    for base in ['src/main/java', 'src/client/java']:
        cur = None
        for f in sorted((ROOT / base).rglob('*.java')):
            src = f.read_text()
            pkg = re.search(r'^package ([\w.]+);', src, re.M).group(1)
            m = re.search(r'/\*\*(.*?)\*/\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:public |final |abstract |sealed |non-sealed )*'
                          r'(?:class|interface|enum|record|@interface) (\w+)', src, re.S)
            doc = javadoc_text(m.group(1)) if m else ''
            if pkg != cur:
                out += ['', f'### `{pkg}` ({base.split("/")[1]})', '']
                cur = pkg
            out.append(f'- **{f.stem}**: {doc}' if doc else f'- **{f.stem}**')
    return out


def main():
    body = []
    for part in (abilities, animations, sound_cues, config, registries, tools, class_index):
        body += part() + ['']
    gen = '\n'.join([BEGIN, '', '# Generated reference', '',
                     '_Generated by `tools/gen_notes_index.py`; do not edit by hand, rerun the script._', ''] + body + [END])
    text = NOTES.read_text() if NOTES.exists() else ''
    if BEGIN in text and END in text:
        text = text[:text.index(BEGIN)] + gen + text[text.rindex(END) + len(END):]
    else:
        text = text.rstrip('\n') + '\n\n' + gen + '\n'
    NOTES.write_text(text)
    print(f'NOTES.md: {len(text)} chars')


if __name__ == '__main__':
    main()
