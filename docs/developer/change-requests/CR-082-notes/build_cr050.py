# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050 (fop/CR-050's open questions, after round anchor-top): square wrap for both rules; distT with an
effect extent (does the clamp include distT?); a header running past the top margin (the clamp's edge); two drawings
in one paragraph. Each: a 544pt page (margins 36pt), a 12pt label, the anchor's paragraph, two AFTER lines.

usage: build_cr050.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_anchor as ba

EMU = 12700
SQUARE = '<wp:wrapSquare wrapText="bothSides"/>'

def drawing(graphic, w_pt, h_pt, stated=(0, 0, 0, 0), off_v=0, off_h=0, wrap='<wp:wrapTopAndBottom/>', dist_t=0, doc_id=1):
    cx, cy = int(w_pt * EMU), int(h_pt * EMU)
    return (f'<w:drawing><wp:anchor distT="{int(dist_t * EMU)}" distB="0" distL="0" distR="0" simplePos="0"'
            f' relativeHeight="{251659264 + doc_id}" behindDoc="0" locked="0" layoutInCell="1" allowOverlap="1"><wp:simplePos x="0" y="0"/>'
            f'<wp:positionH relativeFrom="column"><wp:posOffset>{int(off_h * EMU)}</wp:posOffset></wp:positionH>'
            f'<wp:positionV relativeFrom="paragraph"><wp:posOffset>{int(off_v * EMU)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{cx}" cy="{cy}"/>{bt.eff(stated)}{wrap}'
            f'<wp:docPr id="{doc_id}" name="Drawing {doc_id}"/><wp:cNvGraphicFramePr/>{graphic}</wp:anchor></w:drawing>')

def para(*drawings):
    return (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/></w:pPr>'
            + ''.join(f'<w:r>{d}</w:r>' for d in drawings) + '<w:r><w:t>Anchor paragraph.</w:t></w:r></w:p>')

HDR4 = bt.HDR.replace('<w:p><w:pPr>', '<w:p><w:pPr>', 1)

def header_lines(n):
    lines = ''.join(f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/></w:pPr>'
                    f'<w:r><w:t>HEADER LINE {i + 1}</w:t></w:r></w:p>' for i in range(n))
    return f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:hdr{bt.NS}>{lines}</w:hdr>'

def main(out):
    os.makedirs(out, exist_ok=True)
    lab = bt.b2.label
    after = lab('AFTER one.') + lab('AFTER two.')
    P = ba.pic_graphic(200, 100)
    probes = [
        ('c01-square-para0-stated103', 'square, picture 200x100, paragraph +0, stated t=103',
         para(drawing(P, 200, 100, (0, 103, 0, 0), wrap=SQUARE))),
        ('c02-square-para-minus30', 'square, paragraph -30, stated 0', para(drawing(P, 200, 100, off_v=-30, wrap=SQUARE))),
        ('c03-square-band-over-label', 'square, paragraph +0, stated t=6 (its band over the label)',
         para(drawing(P, 200, 100, (0, 6, 0, 0), wrap=SQUARE))),
        ('c04-tb-distT20-stated20', 'top and bottom, paragraph +0, distT 20, stated t=20',
         para(drawing(P, 200, 100, (0, 20, 0, 0), dist_t=20))),
        ('c05-tb-distT20-minus30', 'top and bottom, paragraph -30, distT 20, stated 0', para(drawing(P, 200, 100, off_v=-30, dist_t=20))),
        ('c08-two-tb-0-and-150', 'two top and bottom: +0 stated t=103, and +150 stated 0',
         para(drawing(P, 200, 100, (0, 103, 0, 0), doc_id=1), drawing(P, 200, 100, off_v=150, off_h=240, doc_id=2))),
        ('c09-two-tb-30-and-60', 'two top and bottom, side by side at +0: stated t=30 and t=60',
         para(drawing(P, 200, 100, (0, 30, 0, 0), doc_id=1), drawing(P, 200, 100, (0, 60, 0, 0), off_h=240, doc_id=2))),
    ]
    for name, note, block in probes:
        bt.write_minimal(out, name, lab(f'{name}: {note}') + block + after + bt.sect(544), False)
    # a header of 4 exact 12pt lines from 18pt: its foot at 66, past the 36pt margin
    for name, note, block in [
        ('c06-header-past-margin-stated103', 'header to 66pt; top and bottom, paragraph +0, stated t=103', para(drawing(P, 200, 100, (0, 103, 0, 0)))),
        ('c07-header-past-margin-minus30', 'header to 66pt; top and bottom, paragraph -30, stated 0', para(drawing(P, 200, 100, off_v=-30))),
    ]:
        bt.write_minimal(out, name, lab(f'{name}: {note}') + block + after + bt.sect(544, 36, True), True)
        import zipfile
        path = os.path.join(out, name + '.docx')
        tmp = path + '.tmp'
        with zipfile.ZipFile(path) as zin, zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as z:
            for item in zin.infolist():
                data = header_lines(4).encode('utf-8') if item.filename == 'word/header1.xml' else zin.read(item.filename)
                z.writestr(item, data)
        os.replace(tmp, path)

if __name__ == '__main__':
    main(sys.argv[1])
