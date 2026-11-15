# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Reads Word's PDFs of CR-086 phase 0's probes (probes.tsv, built by build_vml_shapes.py) into:
- phase0-word.json: for each probe, what its page draws below the label lines, in the shape's own frame: points from
  (180 pt, 252 pt) on the page, y down. Fills and strokes keep every segment (to 0.01 pt), colours, line width, cap,
  join, dash and alpha; shadings their dictionary; pictures their box (CR-080's read_shapes.py, through its
  pdfpaths.py). For a probe holding a text box, the box of the first glyph of "Text box" (its place: CR-080's text gate).
- phase0-word.tsv: a line a probe: how many fills, strokes, shadings and pictures; the box of the fills and of the
  strokes; the first stroke's width, cap, join and dash; the fill and stroke colours; the glyph's box.
Inline shapes, horizontal rules and shapes in a cell or a header are read in the same frame: their numbers are page
positions less (180, 252), to be read as such.

usage: read_vml_shapes.py [--out DIR] <results dir: one folder a job, <file>/<file>.pdf> [file ...]
--out writes the two files to DIR (docx4j's PDFs, say, in phase 2)"""
import csv, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'CR-080-notes'))
import pdfpaths                                                            # noqa: E402
import read_shapes as rs                                                   # noqa: E402

LABEL_BOTTOM = 120          # the label lines end above this (page y, from the top); a draw wholly above is the page's own

def main(results, only, out_dir=HERE):
    # probes.tsv (cr086-phase0) and each later set's probes-<set>.tsv; a (file, page) listed twice is read once
    rows_in = {}
    for t in ['probes.tsv'] + sorted(x for x in os.listdir(HERE) if x.startswith('probes-') and x.endswith('.tsv')):
        for q in csv.DictReader(open(os.path.join(HERE, t)), delimiter='\t'):
            rows_in[(q['file'], q['page'])] = q
    probes = list(rows_in.values())
    files = sorted({p['file'] for p in probes if not only or p['file'] in only})
    data, rows = {}, []
    for name in files:
        pdf = os.path.join(results, name, name + '.pdf')
        if not os.path.exists(pdf):
            print('not in the results:', name)
            continue
        pages = pdfpaths.pd.pages(pdf)
        text = rs.glyphs(pdf)
        for p in (q for q in probes if q['file'] == name):
            n = int(p['page'])
            if n > len(pages):
                print(f'{p["probe"]}: page {n} past the PDF\'s {len(pages)}')
                continue
            po = pages[n - 1]
            f = rs.local(pdfpaths.page_height(pdf, po))
            out = []
            for d in pdfpaths.page_paths(pdf, po):
                if d['kind'] in ('fill', 'stroke', 'fillstroke'):
                    b = d['box']
                    (l, t), (r, bt) = f(b[0], b[3]), f(b[2], b[1])
                    out.append({'kind': d['kind'], 'op': d['op'], 'box': [l, t, r, bt],
                                'subpaths': [[rs.seg_local(s, f) for s in sp] for sp in d['subpaths']],
                                'fill': rs.hexcol(d['fill']), 'stroke': rs.hexcol(d['stroke']), 'lw': round(d['lw'], 3),
                                'cap': d['cap'], 'join': d['join'], 'miter': d['miter'],
                                'dash': [[round(v, 3) for v in d['dash'][0]], round(d['dash'][1], 3)],
                                'alpha': list(d['alpha']),
                                'pattern': {str(k): v for k, v in (d.get('pattern') or {}).items()} or None})
                elif d['kind'] == 'shading':
                    out.append({'kind': 'shading', 'dict': d['dict'], 'ctm': [round(v, 4) for v in d['ctm']],
                                'alpha': list(d['alpha'])})
                elif d['kind'] == 'image':
                    b = d['box']
                    (l, t), (r, bt) = f(b[0], b[3]), f(b[2], b[1])
                    out.append({'kind': 'image', 'box': [l, t, r, bt], 'px': [d.get('w'), d.get('h')],
                                'filter': d.get('filter'), 'smask': bool(d.get('smask'))})
            out = [d for d in out if 'box' not in d or d['box'][3] > LABEL_BOTTOM - rs.Y0]
            glyph, chars = None, text.get(n, [])
            for i, (c, gx0, gy0, gx1, gy1, size) in enumerate(chars):
                if c == 'T' and ''.join(x[0] for x in chars[i:i + 8]) == 'Text box' and size > 14:
                    glyph = [round(gx0 - rs.X0, 2), round(gy0 - rs.Y0, 2), round(gx1 - rs.X0, 2), round(gy1 - rs.Y0, 2)]
                    break
            data[p['probe']] = {'file': name, 'page': n, 'note': p['note'], 'summary': p['summary'], 'draws': out,
                                'glyph': glyph}
            kinds = [d['kind'] for d in out]
            def ubox(ds):
                bs = [d['box'] for d in ds]
                return ' '.join(f'{v:.2f}' for v in (min(b[0] for b in bs), min(b[1] for b in bs),
                                                     max(b[2] for b in bs), max(b[3] for b in bs))) if bs else ''
            fills = [d for d in out if d['kind'] in ('fill', 'fillstroke')]
            strokes = [d for d in out if d['kind'] in ('stroke', 'fillstroke')]
            s0 = strokes[0] if strokes else {}
            rows.append({'file': name, 'page': n, 'probe': p['probe'], 'note': p['note'],
                         'fills': len(fills), 'strokes': len(strokes),
                         'shadings': kinds.count('shading'), 'images': kinds.count('image'),
                         'fill_box': ubox(fills), 'stroke_box': ubox(strokes),
                         'lw': s0.get('lw', ''), 'cap': s0.get('cap', ''), 'join': s0.get('join', ''),
                         'dash': ' '.join(f'{v:g}' for v in s0['dash'][0]) if s0 else '',
                         'fill_colours': ' '.join(sorted({d['fill'] for d in fills if d['fill']})),
                         'stroke_colours': ' '.join(sorted({d['stroke'] for d in strokes if d['stroke']})),
                         'alpha': ' '.join(sorted({str(tuple(d['alpha'])) for d in fills + strokes if any(a is not None for a in d['alpha'])})),
                         'glyph': ' '.join(f'{v:.2f}' for v in glyph) if glyph else ''})
    with open(os.path.join(out_dir, 'phase0-word.json'), 'w') as fjson:
        json.dump(data, fjson, separators=(',', ':'))
    cols = ['file', 'page', 'probe', 'note', 'fills', 'strokes', 'shadings', 'images', 'fill_box', 'stroke_box',
            'lw', 'cap', 'join', 'dash', 'fill_colours', 'stroke_colours', 'alpha', 'glyph']
    with open(os.path.join(out_dir, 'phase0-word.tsv'), 'w', newline='') as ftsv:
        w = csv.DictWriter(ftsv, cols, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(rows)
    print(len(rows), 'probes read')

if __name__ == '__main__':
    a = sys.argv[1:]
    out = HERE
    if a and a[0] == '--out':
        out, a = a[1], a[2:]
    main(a[0], a[1:], out)
