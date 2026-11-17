# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-space (fop/CR-050 section 6's open point; Jason 2026-11-18 "build and stage the word round"):
does a paragraph with spacing before, pushed below a top-and-bottom drawing at the page's top, keep its spacing? Setup
as anchor-top: mode 15, a 544pt page, margins 36pt, 12pt exact lines, a picture 200 x 100 at x 0. The label (the
paragraph before the anchor's) has 24pt before (w:before="480"), no autospacing, no contextual spacing.

usage: build_space.py OUTDIR"""
import os, sys, zipfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_cr050 as bc

def p(text, before=0):
    return (f'<w:p><w:pPr><w:spacing w:before="{before * 20}" w:beforeAutospacing="0" w:after="0" w:line="240"'
            f' w:lineRule="exact"/></w:pPr><w:r><w:t xml:space="preserve">{text}</w:t></w:r></w:p>')

def anchor_para(drawing_xml, before=0):
    return (f'<w:p><w:pPr><w:spacing w:before="{before * 20}" w:beforeAutospacing="0" w:after="0" w:line="240"'
            f' w:lineRule="exact"/></w:pPr><w:r>{drawing_xml}</w:r><w:r><w:t>Anchor paragraph.</w:t></w:r></w:p>')

def drawing(stated=(0, 0, 0, 0), rel_v='paragraph', off_v=0, wrap='<wp:wrapTopAndBottom/>'):
    d = bc.drawing(bc.ba.pic_graphic(200, 100), 200, 100, stated, off_v=off_v, wrap=wrap)
    return d.replace('<wp:positionV relativeFrom="paragraph">', f'<wp:positionV relativeFrom="{rel_v}">')

def main(out):
    os.makedirs(out, exist_ok=True)
    after = p('AFTER one.') + p('AFTER two.')
    probes = [
        ('s00-control-no-drawing', p('s00 label: 24pt before, at the page top', 24) + p('Anchor paragraph (no drawing).') + after),
        ('s01-para0-stated6', p('s01 label: 24pt before; picture paragraph +0, t=6, top and bottom', 24)
         + anchor_para(drawing((0, 6, 0, 0))) + after),
        ('s02-page10', p('s02 label: 24pt before; picture page +10, top and bottom', 24)
         + anchor_para(drawing(rel_v='page', off_v=10)) + after),
        ('s03-anchor-first-24before', anchor_para(drawing((0, 6, 0, 0)), before=24) + after),
        ('s04-midpage-control', ''.join(p(f'Plain line {i + 1}.') for i in range(5))
         + anchor_para(drawing()) + p('Pushed paragraph: 24pt before.', 24) + after),
        ('s05-square-para0-stated6', p('s05 label: 24pt before; picture paragraph +0, t=6, square', 24)
         + anchor_para(drawing((0, 6, 0, 0), wrap=bc.SQUARE)) + after),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, body + bt.sect(544), False)
    # s01 and s02 again in mode 12
    for src, name in (('s01-para0-stated6', 's01m12-para0-stated6'), ('s02-page10', 's02m12-page10')):
        a, b = os.path.join(out, src + '.docx'), os.path.join(out, name + '.docx')
        with zipfile.ZipFile(a) as zin, zipfile.ZipFile(b, 'w', zipfile.ZIP_DEFLATED) as z:
            for item in zin.infolist():
                data = zin.read(item.filename)
                if item.filename == 'word/settings.xml':
                    data = data.replace(b'w:val="15"', b'w:val="12"')
                elif item.filename == 'word/document.xml':
                    data = data.replace(src[:3].encode() + b' label', name[:6].encode() + b' label')
                z.writestr(item, data)
        print(b)

if __name__ == '__main__':
    main(sys.argv[1])
