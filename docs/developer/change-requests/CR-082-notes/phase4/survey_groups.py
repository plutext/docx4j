# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""Word's round on the cacheless sample (findings §10): sorts each diagram by the hand-edit attributes (cust*) of its
data part's points, counts engineExact's boxes per group, and splits cmp.json and cmp-shapes.tsv per group so that
classify.py can be run on each.
  none:  no cust* attribute;
  custT: custT alone (text size set by hand);
  geom:  any other cust* attribute (a shape resized, moved, turned or flipped by hand).
Boxes within a band: no visible cache shape with text unmatched, no visible path shape extra, and the worst matched
shape's offset or extent within the band of the frame's larger side; font size, text and textless missing shapes
(connectors) are ignored.
usage: survey_groups.py <run dir with cmp.json and cmp-shapes.tsv> <pptx dir> <out layouts.tsv>"""
import csv, json, os, re, sys, zipfile
from collections import Counter, defaultdict
run, pptx, out = sys.argv[1:4]
rows = json.load(open(os.path.join(run, 'cmp.json')))
with open(os.path.join(run, 'cmp-shapes.tsv')) as fh:
    shape_lines = fh.read().splitlines()
text_missing = Counter()
for line in shape_lines[1:]:
    c = line.split('\t')
    if c[1] == 'engineExact' and c[2] == 'cacheOnly' and c[5] != '':
        text_missing[c[0]] += 1

group, attrs = {}, Counter()
for f in sorted({r['file'] for r in rows}):
    dm = zipfile.ZipFile(os.path.join(pptx, f)).read('ppt/diagrams/data1.xml').decode('utf-8')
    cust = set(re.findall(r'\b(cust\w+)="', dm))
    attrs.update(cust)
    group[f] = 'none' if not cust else ('custT' if cust == {'custT'} else 'geom')

def band(r):
    if r.get('status') != 'ok':
        return 'declined'
    if text_missing[r['file']] or r['extra']:
        return 'boxes missing or extra'
    g = r['geoMaxFrac'] or 0
    return 'boxes 1%' if g <= 0.01 else 'boxes 5%' if g <= 0.05 else 'boxes >5%'

ee = [r for r in rows if r['path'] == 'engineExact']
print('diagrams', len(ee), 'cust* attributes (diagrams):', dict(attrs.most_common()))
for g in ('none', 'custT', 'geom', 'all'):
    sel = [r for r in ee if g == 'all' or group[r['file']] == g]
    print('%-6s %3d %s' % (g, len(sel), dict(sorted(Counter(band(r) for r in sel).items()))))
    if g == 'all':
        continue
    fs = {r['file'] for r in sel}
    with open(os.path.join(run, 'cmp-%s.json' % g), 'w') as fh:
        json.dump([r for r in rows if r['file'] in fs], fh)
    with open(os.path.join(run, 'cmp-shapes-%s.tsv' % g), 'w') as fh:
        fh.write('\n'.join([shape_lines[0]] + [l for l in shape_lines[1:] if l.split('\t')[0] in fs]) + '\n')

per = defaultdict(Counter)
for r in ee:
    lo = r['uniqueId']
    per[lo]['diagrams'] += 1
    per[lo][group[r['file']]] += 1
    per[lo][band(r)] += 1
cols = ['diagrams', 'none', 'custT', 'geom', 'boxes 1%', 'boxes 5%', 'boxes >5%', 'boxes missing or extra', 'declined']
with open(out, 'w', newline='') as fh:
    w = csv.writer(fh, delimiter='\t', lineterminator='\n')
    w.writerow(['uniqueId'] + cols)
    for lo, c in sorted(per.items(), key=lambda kv: (-kv[1]['diagrams'], kv[0])):
        w.writerow([lo] + [c[k] for k in cols])
