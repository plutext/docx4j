# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""Per-diagram and per-layout verdicts from compare.py's rows.
usage: verdicts.py <cmp.json> <pptx dir (originals, for the layouts' algorithms)> <out prefix>"""
import json, os, re, sys, zipfile
from collections import defaultdict, Counter
rows = json.load(open(sys.argv[1])); src = sys.argv[2]; OUT = sys.argv[3]
def algs(f):
    z = zipfile.ZipFile(os.path.join(src, f))
    lo = z.read([n for n in z.namelist() if re.match(r'ppt/diagrams/layout\d+\.xml$', n)][0]).decode('utf-8')
    return sorted(set(re.findall(r'<dgm:alg\b[^>]*type="([^"]+)"', lo)))
def verdict(r):
    if r['status'] != 'ok': return 'declined' if r['status'] == 'declined' else 'threw'
    for band, name in (('1px', 'exact'), ('1pc', 'close'), ('5pc', 'rough')):
        if r['painted_' + band] and r['repro_' + band]: return name
    for band, name in (('1px', 'shapes-exact'), ('1pc', 'shapes-close'), ('5pc', 'shapes-rough')):
        if r['painted_' + band]: return name
    return 'no'
RANK = ['exact', 'close', 'rough', 'shapes-exact', 'shapes-close', 'shapes-rough', 'no', 'declined', 'threw']
PATHS = ['engine', 'engineExact', 'legacy', 'heuristic', 'chain']
by = defaultdict(dict)
for r in rows:
    by[r['file']][r['path']] = r
diag = []
for f, d in sorted(by.items()):
    e = d['engine']
    diag.append({'file': f, 'layout': e.get('layout') or (e['uniqueId'] or '').split('/')[-1], 'category': e.get('category'),
                 'dataset': e.get('dataset'), 'uniqueId': e['uniqueId'], 'engineFirst': e['engineFirst'], 'algs': algs(f),
                 **{p: verdict(d[p]) for p in PATHS},
                 'engineDetail': {k: e.get(k) for k in ('cached', 'produced', 'unmatchedCache', 'extra', 'geomBad', 'textBad', 'rotBad', 'fontBad', 'fontMaxPt', 'geoMaxPt', 'paintedCache', 'paintedPath', 'paintedGeoMaxPt')}})
json.dump(diag, open(OUT + '-diagrams.json', 'w'), indent=0)
lay = defaultdict(list)
for x in diag: lay[x['uniqueId']].append(x)
layouts = []
for uid, xs in sorted(lay.items(), key=lambda kv: kv[1][0]['layout'] or ''):
    worst = {p: max((x[p] for x in xs), key=RANK.index) for p in PATHS}
    best_path = min(['engine', 'legacy', 'heuristic'], key=lambda p: RANK.index(worst[p]))
    layouts.append({'uniqueId': uid, 'layout': xs[0]['layout'], 'category': xs[0]['category'], 'datasets': [x['dataset'] for x in xs],
                    'engineFirst': xs[0]['engineFirst'], 'algs': sorted(set(a for x in xs for a in x['algs'])), **worst, 'best': best_path})
json.dump(layouts, open(OUT + '-layouts.json', 'w'), indent=0)
with open(OUT + '-layouts.tsv', 'w') as o:
    o.write('layout\tcategory\tdatasets\tengineFirst\tengine\tlegacy\theuristic\tchain\talgs\tuniqueId\n')
    for l in layouts:
        o.write('\t'.join(str(v) for v in (l['layout'], l['category'], ','.join(d or '' for d in l['datasets']), l['engineFirst'], l['engine'], l['legacy'], l['heuristic'], l['chain'], ' '.join(l['algs']), l['uniqueId'])) + '\n')
print('diagrams:', len(diag))
for p in PATHS: print('  %-9s' % p, dict(sorted(Counter(x[p] for x in diag).items(), key=lambda kv: RANK.index(kv[0]))))
print('layouts (worst dataset):', len(layouts))
for p in PATHS: print('  %-9s' % p, dict(sorted(Counter(l[p] for l in layouts).items(), key=lambda kv: RANK.index(kv[0]))))
