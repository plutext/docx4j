#!/usr/bin/env python3
"""layout_table.py <phase4 dir> <allowed-layouts.txt> <report dir>: CR-082 phase 6's table of layouts (phase6-layouts.md).

One row a layout: its name and category (phase4/gallery-layouts.tsv, the gallery's 176), whether the engine lays out a
diagram on it that has no cache (allowed-layouts.txt), and how near the engine's layout is to the cache in each set of
<report dir>, SmartArtLayoutSpikeTest's TSVs (gallery.tsv: PowerPoint's caches; survey.tsv: Word's saves of the load
survey's cacheless sample; any other name: one of Word's probe rounds). An instance passes as allowed_layouts.py
passes it: every box within 1 pt (status exact, 0.01pt or 1pt) and every text size within 1 pt. "exact" is status exact
with every size equal. Cacheless counts: phase4/cacheless-sample-layouts.tsv. Writes the markdown table to stdout.
Standard library only; reads no document.
"""
import collections
import csv
import glob
import os
import re
import sys

csv.field_size_limit(10 ** 9)
phase4, allowf, reports = sys.argv[1:4]


def short(u):
    return re.sub(r'#\d+$', '', u)


def tail(u):
    return u.rsplit('/', 1)[-1]


lines = [l.split() for l in open(allowf, encoding='utf-8') if l.strip() and not l.startswith('#')]
allowed = {short(f[0]) for f in lines}
unedited = {short(f[0]) for f in lines if len(f) > 1 and f[1] == 'unedited'}  # phase 8 findings §9
info = {}
for r in csv.DictReader(open(os.path.join(phase4, 'gallery-layouts.tsv'), encoding='utf-8'), delimiter='\t'):
    info.setdefault(short(r['uniqueId']), r)
cacheless = {short(r['uniqueId']): int(r['diagrams'])
             for r in csv.DictReader(open(os.path.join(phase4, 'cacheless-sample-layouts.tsv'), encoding='utf-8'), delimiter='\t')}

# per layout (its uniqueId's last segment) and set: [instances, passed, exact]
sets = collections.defaultdict(lambda: collections.defaultdict(lambda: [0, 0, 0]))
for f in sorted(glob.glob(os.path.join(reports, '*.tsv'))):
    name = os.path.basename(f)[:-4]
    rows = list(csv.reader(open(f, encoding='utf-8'), delimiter='\t'))
    c = {k: i for i, k in enumerate(rows[0])}
    for r in rows[1:]:
        if r[0].startswith('#') or len(r) <= c['szDetail']:
            continue
        boxes = r[2] in ('exact', '0.01pt', '1pt')
        sizes = True
        for a, b in re.findall(r' (\S+) vs (\S+);', r[c['szDetail']]):
            try:
                sizes = sizes and abs(float(a) - float(b)) <= 1.0
            except ValueError:
                sizes = False
        s = sets[short(r[1])][name]
        s[0] += 1
        s[1] += boxes and sizes
        s[2] += r[2] == 'exact' and r[c['szChecked']] == r[c['szExact']]


def cell(s):
    return '' if not s or not s[0] else f"{s[1]}/{s[0]} ({s[2]} exact)"


rows = []
for u in set(info) | allowed | set(cacheless):
    r = info.get(u, {})
    t = tail(u)
    by = sets.get(t, {})
    rounds = [(n, s) for n, s in sorted(by.items()) if n not in ('gallery', 'survey')]
    rp = [sum(s[0] for _, s in rounds), sum(s[1] for _, s in rounds), sum(s[2] for _, s in rounds)]
    missed = ', '.join(f"{n} {s[0] - s[1]}" for n, s in rounds if s[1] < s[0])
    if by.get('gallery') and by['gallery'][1] < by['gallery'][0]:
        missed = ('gallery ' + str(by['gallery'][0] - by['gallery'][1]) + (', ' + missed if missed else ''))
    rows.append((u in allowed, r.get('category') or '', (r.get('layout') or t).strip(), t, cell(by.get('gallery')), cell(rp), missed,
                 cell(by.get('survey')), cacheless.get(u, 0)))
rows.sort(key=lambda x: (not x[0], x[1] or 'zz', x[2].lower()))
print('| Layout | Category | uniqueId | Laid out with no cache | Gallery (PowerPoint) | Word\'s rounds | Misses (set, instances) '
      '| Survey cacheless (Word) | Cacheless in sample |')
print('|---|---|---|---|---|---|---|---|---|')
for a, cat, name, t, g, rp, missed, sv, n in rows:
    print(f"| {name} | {cat} | {t} | {('unedited only' if any(u.endswith('/' + t) for u in unedited) else 'yes') if a else 'no'} | {g} | {rp} | {missed} | {sv} | {n or ''} |")
