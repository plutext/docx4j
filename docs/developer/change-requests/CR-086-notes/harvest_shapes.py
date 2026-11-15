# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 0 (D2): Word's own VML shapetypes, read from the legacy-shapes script's saves (cr086-phase0a):
vs00-autoshapes (mode 12: every MsoAutoShapeType Word makes there, one a page), vs01-autoshapes-m15 (mode 15: each a
wps:wsp whose mc:Fallback is VML) and vs02-others (lines, connectors, freeforms, a text box, a canvas, a group, a rule).

Writes:
- shapetypes-word.xml: every v:shapetype Word wrote, one per o:spt (mode 12's where it wrote one, else the mode-15
  Fallback's), with a provenance comment, as CR-083's shapetypes-word.xml; a type written differently in the two modes
  is reported, not merged.
- harvest-word.tsv: a line a page of each document: the page's label (the call the script made), the elements Word
  wrote for its shape (v:rect, v:roundrect, v:oval, v:line, v:polyline, v:shape, v:group ...), its type and o:spt, and
  whether its shapetype has a path, formulas, adj, handles and a textboxrect.

usage: harvest_shapes.py <the job's shapes folder> [out dir]"""
import csv, os, re, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))

def attrs(tag):
    return dict(re.findall(r'([\w:]+)="([^"]*)"', tag))

def pages(xml):
    """The body split at its page breaks: each page's paragraphs' text (the label) and its XML"""
    body = xml[xml.index('<w:body>'):]
    parts = re.split(r'<w:br w:type="page"/>|<w:pageBreakBefore/>', body)
    out = []
    for p in parts:
        text = ''.join(re.findall(r'<w:t(?:\s[^>]*)?>([^<]*)</w:t>', p))
        out.append((text.strip(), p))
    return out

TYPE_RE = re.compile(r'<v:shapetype\b[^>]*?(?:/>|>.*?</v:shapetype>)', re.S)
SHAPE_EL = re.compile(r'<(v:(?:shape|rect|roundrect|oval|line|polyline|curve|arc|group|image))\b([^>]*)>')

def shapetypes(xml, where):
    out = {}
    for m in TYPE_RE.finditer(xml):
        a = attrs(re.match(r'<v:shapetype\b([^>]*)', m.group(0)).group(1))
        spt = a.get('o:spt')
        if spt is not None:
            # w14:anchorId (mode 15's Fallback) is the shape's own id, not the type's: dropped
            out.setdefault(spt, []).append((re.sub(r' w14:anchorId="[^"]*"', '', m.group(0)), where))
    return out

def fallbacks(xml):
    return ''.join(re.findall(r'<mc:Fallback>(.*?)</mc:Fallback>', xml, re.S))

def main(shapes_dir, out_dir=HERE):
    rows, types, word = [], {}, None
    for stem, mode in (('vs00-autoshapes', 12), ('vs01-autoshapes-m15', 15), ('vs02-others', 12)):
        f = os.path.join(shapes_dir, stem + '.docx')
        if not os.path.exists(f):
            print('missing', f)
            continue
        with zipfile.ZipFile(f) as z:
            xml = z.read('word/document.xml').decode('utf-8')
            app = z.read('docProps/app.xml').decode('utf-8') if 'docProps/app.xml' in z.namelist() else ''
        word = word or (re.search(r'<AppVersion>([^<]*)', app) or [None, None])[1]
        vml = fallbacks(xml) if mode == 15 else xml
        for spt, found in shapetypes(vml, stem).items():
            types.setdefault(spt, []).extend(found)
        for n, (label, px) in enumerate(pages(xml), 1):
            seen = fallbacks(px) if mode == 15 else px
            els = [(m.group(1), attrs(m.group(2))) for m in SHAPE_EL.finditer(seen)]
            first = els[0] if els else (None, {})
            st = None
            t = first[1].get('type', '').lstrip('#')
            m = re.search(r'<v:shapetype id="' + re.escape(t) + r'"[^>]*?(?:/>|>.*?</v:shapetype>)', vml, re.S) if t else None
            st = m.group(0) if m else ''
            sa = attrs(re.match(r'<v:shapetype\b([^>]*)', st).group(1)) if st else {}
            rows.append({'document': stem, 'mode': mode, 'page': n, 'label': label[:120],
                         'elements': ' '.join(e for e, _ in els), 'type': t, 'spt': sa.get('o:spt') or first[1].get('o:spt', ''),
                         'path': 'own' if 'path' in first[1] else ('type' if sa.get('path') else ''),
                         'formulas': len(re.findall(r'<v:f ', st)), 'adj': sa.get('adj', ''),
                         'handles': len(re.findall(r'<v:h ', st)),
                         'textboxrect': (re.search(r'textboxrect="([^"]*)"', st) or [None, ''])[1],
                         'wps': 'wps:wsp' in px})
    # one definition per o:spt: mode 12's first, else the Fallback's; differences between the saves reported
    chosen, differ = {}, []
    for spt, found in sorted(types.items(), key=lambda kv: int(kv[0])):
        norm = lambda x: re.sub(r' id="[^"]*"', '', x)
        m12 = [x for x in found if x[1] != 'vs01-autoshapes-m15']
        pick = (m12 or found)[0]
        chosen[spt] = pick
        if len({norm(x) for x, _ in found}) > 1:
            differ.append((spt, sorted({w for _, w in found})))
    head = ('<?xml version="1.0" encoding="UTF-8"?>\n'
            f'<!-- Word\'s own VML shapetypes, by o:spt, as Word {word or "?"} writes them: the legacy-shapes script\'s saves\n'
            '     (cr086-phase0a; CR-086 D2): Shapes.AddShape for every MsoAutoShapeType in a mode-12 document, the mode-15\n'
            '     document\'s mc:Fallback for the types mode 12 refuses, and lines, connectors and freeforms. Microsoft\'s\n'
            '     functional shape data as Word writes it into every such document (CR-083 phase 7 findings section 11), not a\n'
            '     document\'s content; the oracle for CR-086 phase 1 and its tests\' fixture. -->\n'
            '<shapetypes xmlns:v="urn:schemas-microsoft-com:vml" xmlns:o="urn:schemas-microsoft-com:office:office">\n')
    with open(os.path.join(out_dir, 'shapetypes-word.xml'), 'w', encoding='utf-8', newline='\n') as f:
        f.write(head)
        for spt, (x, where) in chosen.items():
            f.write(f'<!-- o:spt {spt}, from {where} -->\n{x}\n')
        f.write('</shapetypes>\n')
    cols = ['document', 'mode', 'page', 'label', 'elements', 'type', 'spt', 'path', 'formulas', 'adj', 'handles',
            'textboxrect', 'wps']
    with open(os.path.join(out_dir, 'harvest-word.tsv'), 'w', newline='') as f:
        w = csv.DictWriter(f, cols, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(rows)
    print(len(chosen), 'shapetypes (o:spt', ', '.join(chosen), ')')
    print(len(rows), 'pages;', len(differ), 'types written differently across the saves:', differ)

if __name__ == '__main__':
    main(*sys.argv[1:])
