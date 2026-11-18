# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""Compares each layout path's shapes with Word's cache (= PowerPoint's, phase 0 §3.2), shape by shape.
usage: compare.py <caches.json> <paths.json> <manifest.json> <out prefix>
Writes <prefix>.tsv (a line a diagram and path) and <prefix>-shapes.tsv (a line a matched or unmatched shape)."""
import json, re, sys
EMU = 9525.0
caches, paths, manifest = (json.load(open(a)) for a in sys.argv[1:4])
OUT = sys.argv[4]
meta = {m['file']: m for m in manifest}

def hungarian(cost):
    """Min-cost assignment for a square matrix (list of lists). Returns col index for each row."""
    n = len(cost); INF = float('inf')
    u = [0.0] * (n + 1); v = [0.0] * (n + 1); p = [0] * (n + 1); way = [0] * (n + 1)
    for i in range(1, n + 1):
        p[0] = i; j0 = 0; minv = [INF] * (n + 1); used = [False] * (n + 1)
        while True:
            used[j0] = True; i0 = p[j0]; delta = INF; j1 = 0
            for j in range(1, n + 1):
                if not used[j]:
                    cur = cost[i0 - 1][j - 1] - u[i0] - v[j]
                    if cur < minv[j]: minv[j] = cur; way[j] = j0
                    if minv[j] < delta: delta = minv[j]; j1 = j
            for j in range(n + 1):
                if used[j]: u[p[j]] += delta; v[j] -= delta
                else: minv[j] -= delta
            j0 = j1
            if p[j0] == 0: break
        while True:
            j1 = way[j0]; p[j0] = p[j1]; j0 = j1
            if j0 == 0: break
    ans = [0] * n
    for j in range(1, n + 1):
        if p[j]: ans[p[j] - 1] = j - 1
    return ans

def norm(t): return re.sub(r'\s+', '', t or '')

def cache_shapes(c):
    return [dict(s, x=s['x'] / EMU, y=s['y'] / EMU, w=s['w'] / EMU, h=s['h'] / EMU, pt=s['sz']) for s in c['shapes']]

def path_shapes(p):
    out = []
    for s in p:
        painted = not ((s['fill'] in (None, 'none', 'transparent')) and (s['stroke'] in (None, 'none', 'transparent')))
        out.append(dict(s, pt=None if not s['fontPx'] else s['fontPx'] * 0.75, painted=painted, invisible=not painted and not norm(s['text'])))
    return out

def rotd(a, b):
    d = (a - b) % 360
    return min(d, 360 - d)

def compare(cs, ps, fw, fh, use_text=True):
    scale = fw + fh
    n = max(len(cs), len(ps))
    DUMMY = 3.0
    cost = [[DUMMY] * n for _ in range(n)]
    for i, c in enumerate(cs):
        for j, p in enumerate(ps):
            g = (abs(c['x'] - p['x']) + abs(c['y'] - p['y']) + abs(c['w'] - p['w']) + abs(c['h'] - p['h'])) / scale
            cost[i][j] = g + (1.0 if use_text and norm(c['text']) != norm(p['text']) else 0) + (0.25 if c['geom'] != p['geom'] else 0)
    a = hungarian(cost)
    pairs, unc, unp = [], [], set(range(len(ps)))
    for i in range(len(cs)):
        j = a[i]
        if j < len(ps) and cost[i][j] < DUMMY:
            pairs.append((cs[i], ps[j])); unp.discard(j)
        else:
            unc.append(cs[i])
    return pairs, unc, [ps[j] for j in sorted(unp)]

BANDS = [('1px', lambda fw, fh: 1.01), ('1pc', lambda fw, fh: 0.01 * max(fw, fh)), ('5pc', lambda fw, fh: 0.05 * max(fw, fh))]
rows, srows = [], []
for f, c in sorted(caches.items()):
    m = meta.get(f, {}); r = paths[f]
    fw, fh = c['frame'][2] / EMU, c['frame'][3] / EMU
    cs = cache_shapes(c)
    if 'paths' not in r:  # their loader found no diagram (§10: an empty one, whose cache is empty too)
        print(f, 'not compared:', r.get('error'), '; cached shapes', len(cs), file=sys.stderr); continue
    for path in [k for k in ('engine', 'engineRaw', 'engineExact', 'legacy', 'heuristic', 'chain') if k in r['paths']]:
        pr = r['paths'][path]
        row = {'file': f, 'layout': m.get('layoutName'), 'category': m.get('category'), 'dataset': m.get('dataset'),
               'uniqueId': c['uniqueId'], 'engineFirst': r['engineFirst'], 'path': path, 'cached': len(cs)}
        if not pr['ok']:
            row.update(status=pr['why']); rows.append(row); continue
        ps = path_shapes(pr['shapes'])
        pairs, unc, unp = compare(cs, ps, fw, fh)
        unc_vis = [s for s in unc if not s['invisible']]
        unp_vis = [s for s in unp if not s['invisible']]
        gmax = max([max(abs(a['x'] - b['x']), abs(a['y'] - b['y']), abs(a['w'] - b['w']), abs(a['h'] - b['h'])) for a, b in pairs] or [0])
        geom_bad = sum(1 for a, b in pairs if a['geom'] != b['geom'])
        text_bad = sum(1 for a, b in pairs if norm(a['text']) != norm(b['text']))
        rot_bad = sum(1 for a, b in pairs if rotd(a['rot'], b['rot']) > 0.5)
        fpairs = [(a, b) for a, b in pairs if norm(a['text']) and a['pt']]
        font_bad = sum(1 for a, b in fpairs if b['pt'] is None or abs(a['pt'] - b['pt']) > 0.5)
        fmax = max([abs(a['pt'] - (b['pt'] or 0)) for a, b in fpairs] or [0])
        struct_ok = not unc_vis and not unp_vis and geom_bad == 0 and text_bad == 0 and rot_bad == 0
        row.update(status='ok', produced=len(ps), matched=len(pairs), unmatchedCache=len(unc_vis), extra=len(unp_vis),
                   geomBad=geom_bad, textBad=text_bad, rotBad=rot_bad, fontBad=font_bad, fontMaxPt=round(fmax, 2),
                   geoMaxPt=round(gmax * 0.75, 2), geoMaxFrac=round(gmax / max(fw, fh), 4), structOk=struct_ok)
        for name, tol in BANDS:
            row['repro_' + name] = struct_ok and font_bad == 0 and gmax <= tol(fw, fh)
            row['geom_' + name] = struct_ok and gmax <= tol(fw, fh)
        # geometry only: the painted shapes, text ignored
        gc = [x for x in cs if x['painted']]; gp = [x for x in ps if x['painted']]
        gpairs, gunc, gunp = compare(gc, gp, fw, fh, use_text=False)
        gg = max([max(abs(a['x'] - b['x']), abs(a['y'] - b['y']), abs(a['w'] - b['w']), abs(a['h'] - b['h'])) for a, b in gpairs] or [0])
        gstruct = not gunc and not gunp and all(a['geom'] == b['geom'] and rotd(a['rot'], b['rot']) <= 0.5 for a, b in gpairs)
        row.update(paintedCache=len(gc), paintedPath=len(gp), paintedStructOk=gstruct, paintedGeoMaxPt=round(gg * 0.75, 2))
        for name, tol in BANDS:
            row['painted_' + name] = gstruct and gg <= tol(fw, fh)
        rows.append(row)
        for a, b in pairs:
            srows.append([f, path, 'pair', a['geom'], b['geom'], norm(a['text'])[:30], norm(b['text'])[:30],
                          *(round(v, 1) for v in (a['x'], a['y'], a['w'], a['h'], b['x'], b['y'], b['w'], b['h'])),
                          a['rot'], b['rot'], a['pt'], b['pt'] and round(b['pt'], 2)])
        for a in unc_vis:
            srows.append([f, path, 'cacheOnly', a['geom'], '', norm(a['text'])[:30], '', *(round(v, 1) for v in (a['x'], a['y'], a['w'], a['h'])), '', '', '', '', a['rot'], '', a['pt'], ''])
        for b in unp_vis:
            srows.append([f, path, 'pathOnly', '', b['geom'], '', norm(b['text'])[:30], '', '', '', '', *(round(v, 1) for v in (b['x'], b['y'], b['w'], b['h'])), '', b['rot'], '', b['pt']])
cols = ['file', 'layout', 'category', 'dataset', 'uniqueId', 'engineFirst', 'path', 'status', 'cached', 'produced', 'matched',
        'unmatchedCache', 'extra', 'geomBad', 'textBad', 'rotBad', 'fontBad', 'fontMaxPt', 'geoMaxPt', 'geoMaxFrac', 'structOk',
        'geom_1px', 'geom_1pc', 'geom_5pc', 'repro_1px', 'repro_1pc', 'repro_5pc', 'paintedCache', 'paintedPath', 'paintedStructOk', 'paintedGeoMaxPt', 'painted_1px', 'painted_1pc', 'painted_5pc']
with open(OUT + '.tsv', 'w') as o:
    o.write('\t'.join(cols) + '\n')
    for r in rows: o.write('\t'.join(str(r.get(k, '')) for k in cols) + '\n')
with open(OUT + '-shapes.tsv', 'w') as o:
    o.write('file\tpath\tkind\tcGeom\tpGeom\tcText\tpText\tcx\tcy\tcw\tch\tpx\tpy\tpw\tph\tcRot\tpRot\tcPt\tpPt\n')
    for r in srows: o.write('\t'.join('' if v is None else str(v) for v in r) + '\n')
json.dump(rows, open(OUT + '.json', 'w'))
