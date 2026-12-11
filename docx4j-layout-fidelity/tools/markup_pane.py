#!/usr/bin/env python3
#  Copyright 2026, Plutext Pty Ltd.
#
#  This file is part of docx4j.
"""Reads Word's markup pane from PDFs printed with comment balloons (docx4j CR-100 §3.5, §5), page by page:
the scale k and the content's top, read from the pane's rectangle, against the law and the measured table for the
page's section; and the balloons in the pane, by their labels.

    python3 -I markup_pane.py <docs dir> <pdf dir> [--pages] [--names <file>]

<docs dir> holds <name>.docx; <pdf dir> holds <name>.pdf or goldens__<name>.pdf (Word's goldens) or a docx4j
render.  One TSV row per document, then a summary.  --pages adds a row per page.  Reads the PDF through
`mutool trace`, so fills, strokes and text are all modelled (the pane passes the paper's right edge by up to 1.1pt,
where `mutool draw -F stext` sees nothing).

What a row says:
  pages, panes          pages, and pages with a pane
  k                     the distinct scales, in 300ths
  top                   the distinct content tops, in 1/300in px
  k_law                 pages whose k is floor(300 Wpx / (Wpx - mrpx + 1101)) / 300 (paper width and right margin in
                        Word's 300 dpi pixels, rounded) for one of the document's sections of the page's paper size
  top_table, top_law    pages whose top is the measured table's (where it has the geometry) / the approximate law's,
                        floor((Hpx - Hpx W / (W - mr + 267)) / 2 - 0.55), within 1px of all 21 measured geometries
  untabled              pages whose geometry the table lacks
  balloons, refs        "Commented [..]" labels in the panes; w:commentReference elements in the package
  other                 balloons of other kinds (Deleted Cells and the like), by their heads
  per_page              balloons per page

Mirror margins: Word keeps w:right on every page (gold-n7); the left (inside) margin is tried too on even pages, as
a check that it is never the one that fits.
"""
import os
import re
import subprocess
import sys
import zipfile
import xml.etree.ElementTree as ET
from fractions import Fraction
from math import floor

PANE_GREY = 0.949

# CR-100 §3.5: measured tops on Word for Windows (bridge rounds gold-n3 and gold-n7, and the 118), in 1/300in px, keyed by the paper's width
# and height and the right margin, in points.
TOP_TABLE = {
    (612.0, 792.0, 18.0): 476, (612.0, 792.0, 36.0): 451, (612.0, 792.0, 54.0): 425, (612.0, 792.0, 70.9): 399,
    (612.0, 792.0, 72.0): 398, (612.0, 792.0, 90.0): 369, (612.0, 792.0, 108.0): 339, (612.0, 792.0, 144.0): 275,
    (595.3, 841.9, 36.0): 489, (595.3, 841.9, 72.0): 432, (595.3, 841.9, 89.85): 401, (595.3, 841.9, 108.0): 369,
    (595.0, 842.0, 72.45): 431,
    (841.9, 595.3, 36.0): 266, (841.9, 595.3, 72.0): 232, (792.0, 612.0, 36.0): 287, (792.0, 612.0, 72.0): 251,
    (419.55, 595.3, 72.0): 393, (612.0, 1008.0, 72.0): 506, (841.9, 1190.55, 72.0): 466, (792.0, 1224.0, 72.0): 503,
}


def px(pt):
    return int(Fraction(pt) * 300 / 72 + Fraction(1, 2))


def k_law(W, mr):
    """Word for Windows' scale, in 300ths, in its 300 dpi pixels: floor(300 Wpx / (Wpx - mrpx + 1101))."""
    wpx = px(W)
    return (300 * wpx) // (wpx - px(mr) + 1101)


def top_law(W, H, mr):
    """The approximate law for the content's top, in px (CR-100 §3.5): within 1px of the 21 measured geometries."""
    hpx = H * Fraction(300, 72)
    return floor((hpx - hpx * W / (W - mr + 267)) / 2 - Fraction(55, 100))


def top_table(W, H, mr):
    for (w, h, m), tpx in TOP_TABLE.items():
        if abs(w - float(W)) < 0.06 and abs(h - float(H)) < 0.06 and abs(m - float(mr)) < 0.03:
            return tpx
    return None


def sections(docx):
    """The document's section geometries: (W, H, right, left, gutter) in points as Fractions, and mirror margins."""
    z = zipfile.ZipFile(docx)
    doc = z.read('word/document.xml').decode('utf-8', 'replace')
    try:
        settings = z.read('word/settings.xml').decode('utf-8', 'replace')
    except KeyError:
        settings = ''
    mirror = re.search(r'<w:mirrorMargins(?:\s+w:val="(?:1|true|on)")?\s*/>', settings) is not None
    out = []
    for sp in re.findall(r'<w:sectPr\b.*?</w:sectPr>', doc, re.S):
        sz = re.search(r'<w:pgSz\b[^>]*>', sp)
        mar = re.search(r'<w:pgMar\b[^>]*>', sp)
        if not sz:
            continue

        def attr(el, name, default):
            m = re.search(r'\bw:' + name + r'="(-?\d+)"', el.group(0)) if el else None
            return Fraction(int(m.group(1)), 20) if m else Fraction(default, 20)
        out.append((attr(sz, 'w', 12240), attr(sz, 'h', 15840), attr(mar, 'right', 1440), attr(mar, 'left', 1440),
                    attr(mar, 'gutter', 0)))
    if not out:
        out.append((Fraction(612), Fraction(792), Fraction(72), Fraction(72), Fraction(0)))
    refs = 0
    for n in z.namelist():
        if n.startswith('word/') and n.endswith('.xml'):
            refs += len(re.findall(rb'<w:commentReference\b', z.read(n)))
    return out, mirror, refs


def mat(s):
    return [float(v) for v in s.split()]


def ap(m, x, y):
    return m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5]


def read(pdf):
    """Per page: (W, H, paths, glyphs); paths (kind, colour, x0, y0, x1, y1), glyphs (x, y, unicode), y downwards."""
    xml = subprocess.run(['mutool', 'trace', pdf], capture_output=True, text=True).stdout
    root = ET.fromstring(xml)
    pages = []
    for pg in root.iter('page'):
        mb = mat(pg.get('mediabox'))
        W, H = mb[2] - mb[0], mb[3] - mb[1]
        paths, glyphs = [], []
        for el in pg.iter():
            if el.tag in ('fill_path', 'stroke_path'):
                t = mat(el.get('transform'))
                pts = [ap(t, float(p.get('x')), float(p.get('y'))) for p in el if p.get('x') is not None]
                if not pts:
                    continue
                xs = [p[0] for p in pts]
                ys = [p[1] for p in pts]
                paths.append((el.tag[:4], el.get('color') or '', min(xs), min(ys), max(xs), max(ys)))
            elif el.tag == 'fill_text':
                t = mat(el.get('transform'))
                for sp in el.findall('span'):
                    for g in sp.findall('g'):
                        x, y = ap(t, float(g.get('x')), float(g.get('y')))
                        glyphs.append((x, y, g.get('unicode') or ''))
        pages.append((W, H, paths, glyphs))
    return pages


def is_grey(colour):
    v = colour.split()
    return v and all(abs(float(c) - PANE_GREY) < 0.002 for c in v)


def pane(W, H, paths):
    for kind, colour, x0, y0, x1, y1 in paths:
        h = y1 - y0
        if kind == 'fill' and is_grey(colour) and x0 > 0.4 * W and x1 > W - 3 and 0.5 * H < h < 0.99 * H and y0 >= 0:
            return x0, y0, x1, y1
    return None


def balloons(glyphs, x0):
    """The pane's text, line by line, and the balloon heads found in it."""
    rows = {}
    for x, y, u in glyphs:
        if x >= x0:
            rows.setdefault(round(y, 1), []).append((x, u))
    text = []
    for y in sorted(rows):
        gs = sorted(rows[y])
        text.append(''.join(u for _, u in gs))
    labels, other = [], []
    for line in text:
        labels += re.findall(r'Commented\s*\[([^\]\s]{1,40})\]', line)
        for head in re.findall(r'^(Deleted Cells|Inserted Cells|Merged Cells|Split Cells|Formatted|Deleted|Inserted|'
                               r'Moved \(insertion\)|Moved \(deletion\)|Moved up|Moved down)\b', line):
            other.append(head)
    return labels, other


def main(argv):
    docs, pdfs = argv[1], argv[2]
    per_page = '--pages' in argv
    names = None
    if '--names' in argv:
        names = [l.strip() for l in open(argv[argv.index('--names') + 1]) if l.strip()]
    if names is None:
        names = sorted(f[:-5] for f in os.listdir(docs) if f.endswith('.docx'))
    cols = ['name', 'pages', 'panes', 'k', 'top', 'k_law', 'top_table', 'top_law', 'untabled', 'balloons', 'refs',
            'other', 'per_page']
    print('\t'.join(cols))
    tot = dict(docs=0, pages=0, panes=0, k_law=0, top_table=0, tabled=0, top_law=0, balloons=0, refs=0,
               docs_all_k=0, docs_all_top=0, docs_balloons_eq_refs=0)
    for name in names:
        pdf = next((p for p in (os.path.join(pdfs, name + '.pdf'), os.path.join(pdfs, 'goldens__' + name + '.pdf'))
                    if os.path.exists(p)), None)
        docx = os.path.join(docs, name + '.docx')
        if pdf is None or not os.path.exists(docx):
            print(name + '\tMISSING', file=sys.stderr)
            continue
        secs, mirror, refs = sections(docx)
        pages = read(pdf)
        ks, tops, nk, ntt, ntl, unt, npane, nb = set(), set(), 0, 0, 0, 0, 0, 0
        others, pp = [], []
        for i, (W, H, paths, glyphs) in enumerate(pages, 1):
            p = pane(W, H, paths)
            if p is None:
                pp.append('-')
                if per_page:
                    print('  page\t%s\t%d\tno pane' % (name, i))
                continue
            npane += 1
            h = p[3] - p[1]
            k = round(300 * (h - 0.25) / H)
            top = round(p[1] * 300 / 72)
            ks.add(k)
            tops.add(top)
            cands = []
            for sW, sH, mr, ml, gut in secs:
                if abs(float(sW) - W) > 0.6 or abs(float(sH) - H) > 0.6:
                    continue
                cands.append((sW, sH, mr))
                if mirror and i % 2 == 0:
                    cands.append((sW, sH, ml + gut))
            k_ok = any(k_law(cW, cmr) == k for cW, cH, cmr in cands)
            tabled = [top_table(cW, cH, cmr) for cW, cH, cmr in cands]
            tt_ok = any(t == top for t in tabled if t is not None)
            tl_ok = any(top_law(cW, cH, cmr) == top for cW, cH, cmr in cands)
            if all(t is None for t in tabled):
                unt += 1
            nk += k_ok
            ntt += tt_ok
            ntl += tl_ok
            labels, other = balloons(glyphs, p[0])
            nb += len(labels)
            others += other
            pp.append(str(len(labels)))
            if per_page:
                exp = ['%s:k%d/t%s/l%d' % (float(cmr), k_law(cW, cmr), top_table(cW, cH, cmr), top_law(cW, cH, cmr))
                       for cW, cH, cmr in cands]
                print('  page\t%s\t%d\t%.2fx%.2f\tk=%d top=%d (%.3f)\t%s\tballoons=%d %s\t%s' % (
                    name, i, W, H, k, top, p[1] * 300 / 72 - top, ' '.join(exp) or 'no section of this size',
                    len(labels), ' '.join(labels), ' '.join(other)))
        print('\t'.join(str(v) for v in (name, len(pages), npane, ','.join(map(str, sorted(ks))),
                                         ','.join(map(str, sorted(tops))), nk, ntt, ntl, unt, nb, refs,
                                         ','.join(sorted(set(others))) or '-', ' '.join(pp))))
        tot['docs'] += 1
        tot['pages'] += len(pages)
        tot['panes'] += npane
        tot['k_law'] += nk
        tot['top_table'] += ntt
        tot['tabled'] += npane - unt
        tot['top_law'] += ntl
        tot['balloons'] += nb
        tot['refs'] += refs
        tot['docs_all_k'] += npane > 0 and nk == npane
        tot['docs_all_top'] += npane > 0 and (ntl == npane or ntt == npane)
        tot['docs_balloons_eq_refs'] += nb == refs
    print('# documents %(docs)d, pages %(pages)d, with a pane %(panes)d; k by the law %(k_law)d; top by the table '
          '%(top_table)d of %(tabled)d tabled, by the law %(top_law)d; balloons %(balloons)d, references %(refs)d; '
          'documents with every page\'s k by the law %(docs_all_k)d, every top by the table or law %(docs_all_top)d, '
          'balloons = references %(docs_balloons_eq_refs)d' % tot)


if __name__ == '__main__':
    main(sys.argv)
