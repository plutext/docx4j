# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""Moves each SmartArt diagram of a Word-saved docx, with Word's cache, into a one-slide pptx made from a gallery file
(its five diagram parts replaced, the frame given the inline's extent, the theme the docx's), so that
strip_and_cache.py and run_paths.ts treat it as they treat the gallery.
usage: docx_to_pptx.py <template.pptx> <out dir> <docx> [<docx> ...]"""
import os, posixpath, re, sys, zipfile
import xml.etree.ElementTree as ET
R = '{http://schemas.openxmlformats.org/officeDocument/2006/relationships}'
WP = '{http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing}'
DGM = '{http://schemas.openxmlformats.org/drawingml/2006/diagram}'
DRAWING_REL = 'http://schemas.microsoft.com/office/2007/relationships/diagramDrawing'
tpl, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)

def rels(z, part):
    d, f = posixpath.split(part)
    name = posixpath.join(d, '_rels', f + '.rels')
    o = {}
    if name in z.namelist():
        for e in ET.fromstring(z.read(name)):
            o[e.get('Id')] = (e.get('Type'), posixpath.normpath(posixpath.join(d, e.get('Target'))))
    return o

for docx in sys.argv[3:]:
    job = os.path.basename(docx).replace('.word.docx', '').replace('.docx', '')
    z = zipfile.ZipFile(docx)
    host = 'word/document.xml'
    hr = rels(z, host)
    theme = [t for t, (ty, _) in hr.items() if ty.endswith('/theme')]
    theme_xml = z.read(hr[theme[0]][1]) if theme else None
    doc = ET.fromstring(z.read(host))
    n = 0
    for frame in list(doc.iter(WP + 'inline')) + list(doc.iter(WP + 'anchor')):
        ri = frame.find('.//' + DGM + 'relIds')
        if ri is None:
            continue
        n += 1
        ext = frame.find(WP + 'extent')
        cx, cy = ext.get('cx'), ext.get('cy')
        parts = {k: hr[ri.get(R + k)][1] for k in ('dm', 'lo', 'qs', 'cs')}
        dm = z.read(parts['dm']).decode('utf-8')
        m = re.search(r'dataModelExt[^>]*relId="([^"]+)"', dm)
        drawing = z.read(hr[m.group(1)][1]) if m and m.group(1) in hr and hr[m.group(1)][0] == DRAWING_REL else None
        if drawing is None:
            print(job, n, 'no cache, skipped'); continue
        t = zipfile.ZipFile(tpl)
        name = os.path.join(out, '%s-%02d.pptx' % (job, n))
        zo = zipfile.ZipFile(name, 'w', zipfile.ZIP_DEFLATED)
        repl = {'ppt/diagrams/data1.xml': dm.encode('utf-8'), 'ppt/diagrams/layout1.xml': z.read(parts['lo']),
                'ppt/diagrams/quickStyle1.xml': z.read(parts['qs']), 'ppt/diagrams/colors1.xml': z.read(parts['cs']),
                'ppt/diagrams/drawing1.xml': drawing}
        if theme_xml:
            repl['ppt/theme/theme1.xml'] = theme_xml
        for nm in t.namelist():
            b = repl.get(nm, t.read(nm))
            if nm == 'ppt/slides/slide1.xml':
                s = b.decode('utf-8')
                s = re.sub(r'(<p:graphicFrame\b.*?<p:xfrm>\s*<a:off x="\d+" y="\d+"/>\s*)<a:ext cx="\d+" cy="\d+"/>',
                           lambda mm: mm.group(1) + '<a:ext cx="%s" cy="%s"/>' % (cx, cy), s, count=1, flags=re.S)
                b = s.encode('utf-8')
            if nm == 'ppt/diagrams/data1.xml':
                # point the drawing ext at the template's drawing relationship id (strip_and_cache removes it again)
                b = re.sub(rb'relId="[^"]+"', b'relId="rId6"', b)
            zo.writestr(t.getinfo(nm), b)
        zo.close()
    print(job, n, 'diagrams')
