# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""For each gallery pptx: write a copy with the diagram drawing part removed (part, relationship, content-type
override, dsp:dataModelExt), and dump the original's cache shape by shape (EMU, relative to the frame) to JSON.
usage: strip_and_cache.py <gallery dir> <out dir>"""
import json, os, re, sys, zipfile
import xml.etree.ElementTree as ET
A = '{http://schemas.openxmlformats.org/drawingml/2006/main}'
DSP = '{http://schemas.microsoft.com/office/drawing/2008/diagram}'
src, out = sys.argv[1], sys.argv[2]
os.makedirs(os.path.join(out, 'stripped'), exist_ok=True)
caches = {}
for f in sorted(os.listdir(src)):
    if not f.endswith('.pptx'):
        continue
    z = zipfile.ZipFile(os.path.join(src, f))
    names = z.namelist()
    drawings = [n for n in names if re.match(r'ppt/diagrams/drawing\d+\.xml$', n)]
    assert len(drawings) == 1, (f, drawings)
    dname = drawings[0]
    root = ET.fromstring(z.read(dname))
    shapes = []
    for sp in root.iter(DSP + 'sp'):
        xfrm = sp.find(DSP + 'spPr/' + A + 'xfrm')
        off, ext = xfrm.find(A + 'off'), xfrm.find(A + 'ext')
        prst = sp.find(DSP + 'spPr/' + A + 'prstGeom')
        geom = prst.get('prst') if prst is not None else ('custGeom' if sp.find(DSP + 'spPr/' + A + 'custGeom') is not None else '?')
        paras = []
        sizes = []
        tb = sp.find(DSP + 'txBody')
        if tb is not None:
            for p in tb.iter(A + 'p'):
                paras.append(''.join(t.text or '' for t in p.iter(A + 't')))
                for r in p.iter(A + 'rPr'):
                    if r.get('sz'):
                        sizes.append(int(r.get('sz')) / 100)
        spPr = sp.find(DSP + 'spPr')
        FILLS = ('solidFill', 'gradFill', 'pattFill', 'blipFill', 'grpFill')
        style = sp.find(DSP + 'style')
        def ref(name):
            e = style.find(A + name) if style is not None else None
            return int(e.get('idx')) if e is not None else 0
        if spPr.find(A + 'noFill') is not None: filled = False
        elif any(spPr.find(A + k) is not None for k in FILLS): filled = True
        else: filled = ref('fillRef') > 0
        ln = spPr.find(A + 'ln')
        if ln is not None and ln.find(A + 'noFill') is not None: lined = False
        elif ln is not None and any(ln.find(A + k) is not None for k in FILLS): lined = True
        else: lined = ref('lnRef') > 0
        nofill, noline = not filled, not lined
        txx = sp.find(DSP + 'txXfrm')
        shapes.append({
            'geom': geom,
            'x': int(off.get('x')), 'y': int(off.get('y')), 'w': int(ext.get('cx')), 'h': int(ext.get('cy')),
            'rot': int(xfrm.get('rot', '0')) / 60000,
            'flipH': xfrm.get('flipH') == '1', 'flipV': xfrm.get('flipV') == '1',
            'text': '\n'.join(paras), 'sz': sizes[0] if sizes else None,
            'painted': filled or lined, 'invisible': nofill and noline and not ''.join(paras).strip(),
            'txXfrm': None if txx is None else [int(txx.find(A + 'off').get('x')), int(txx.find(A + 'off').get('y')),
                                                int(txx.find(A + 'ext').get('cx')), int(txx.find(A + 'ext').get('cy'))],
        })
    # the frame
    slide = z.read('ppt/slides/slide1.xml').decode('utf-8')
    m = re.search(r'<p:graphicFrame\b.*?<p:xfrm>\s*<a:off x="(\d+)" y="(\d+)"/>\s*<a:ext cx="(\d+)" cy="(\d+)"/>', slide, re.S)
    layout = z.read('ppt/diagrams/' + [n for n in names if re.match(r'ppt/diagrams/layout\d+\.xml$', n)][0].split('/')[-1]).decode('utf-8')
    uid = re.search(r'uniqueId="([^"]*)"', layout)
    caches[f] = {'frame': [int(g) for g in m.groups()], 'uniqueId': uid.group(1) if uid else None, 'shapes': shapes}
    # the stripped copy
    base = dname.split('/')[-1]
    zo = zipfile.ZipFile(os.path.join(out, 'stripped', f), 'w', zipfile.ZIP_DEFLATED)
    for n in names:
        if n == dname:
            continue
        b = z.read(n)
        if n.endswith('.rels'):
            s = b.decode('utf-8')
            s2 = re.sub(r'<Relationship\b[^>]*Target="[^"]*' + re.escape(base) + r'"[^>]*/>', '', s)
            b = s2.encode('utf-8')
        elif n == '[Content_Types].xml':
            s = b.decode('utf-8')
            b = re.sub(r'<Override\b[^>]*PartName="/' + re.escape(dname) + r'"[^>]*/>', '', s).encode('utf-8')
        elif re.match(r'ppt/diagrams/data\d+\.xml$', n):
            s = b.decode('utf-8')
            s2, k = re.subn(r'<a:ext uri="http://schemas.microsoft.com/office/drawing/2008/diagram">.*?</a:ext>', '', s, flags=re.S)
            b = s2.encode('utf-8')
        zo.writestr(z.getinfo(n), b)
    zo.close()
    zs = zipfile.ZipFile(os.path.join(out, 'stripped', f))
    assert not any('drawing' in n and n.startswith('ppt/diagrams/') for n in zs.namelist())
    assert base not in ''.join(zs.read(n).decode('utf-8', 'replace') for n in zs.namelist() if n.endswith('.rels'))
    assert 'dataModelExt' not in zs.read([n for n in zs.namelist() if 'diagrams/data' in n][0]).decode('utf-8')
json.dump(caches, open(os.path.join(out, 'caches.json'), 'w'))
print(len(caches), 'files;', sum(len(c['shapes']) for c in caches.values()), 'cached shapes')
