# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""Classifies each diagram's engine result by what stands between it and Word's cache, at a band.
usage: classify.py <cmp.json> <cmp-shapes.tsv> <band: 1px|1pc|5pc> <path> [nocache-layouts.json]"""
import csv, json, sys
from collections import Counter, defaultdict
rows = json.load(open(sys.argv[1])); band = sys.argv[3]; path = sys.argv[4]
miss = defaultdict(list)
for r in csv.DictReader(open(sys.argv[2]), delimiter='\t'):
    if r['kind'] == 'cacheOnly': miss[(r['file'], r['path'])].append(r['cText'])
def cls(r):
    if r['status'] != 'ok': return 'declined'
    inb = r['geoMaxPt'] <= 0.76 if band == '1px' else r['geoMaxFrac'] <= (0.01 if band == '1pc' else 0.05)
    m = miss[(r['file'], path)]
    if not (inb and r['extra'] == 0 and r['geomBad'] == 0 and r['rotBad'] == 0): return 'layout'
    if r['textBad']: return 'text'
    gaps = []
    if m:
        if all(t == '' for t in m): gaps.append('connectors')
        else: return 'layout'
    if r['fontBad']: gaps.append('font')
    if not r['paintedStructOk'] and not m: gaps.append('paint')
    return '+'.join(gaps) or 'exact'
out = {}
for r in rows:
    if r['path'] == path: out[r['file']] = (r['uniqueId'], r.get('layout'), cls(r))
c = Counter(v[2] for v in out.values())
print('diagrams', len(out), dict(c.most_common()))
RANK = ['exact', 'paint', 'font', 'connectors', 'font+paint', 'connectors+font', 'text', 'layout', 'declined']
lay = defaultdict(list)
for uid, name, k in out.values(): lay[uid].append(k)
worst = {u: max(ks, key=lambda k: RANK.index(k) if k in RANK else 99) for u, ks in lay.items()}
print('layouts', len(worst), dict(Counter(worst.values()).most_common()))
if len(sys.argv) > 5:
    per = json.load(open(sys.argv[5]))
    pc = Counter()
    for p in per:
        for d in p['diagrams']: pc[worst.get(d['uniqueId'].split('#')[0], 'not in gallery')] += 1
    print('cacheless sample diagrams (158) by their layout\'s class:', dict(pc.most_common()))
