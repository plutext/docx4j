# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round 4: where Word places an ANCHORED picture or WordArt whose stated wp:effectExtent, or its extent, would
reach above the top margin (Jason 2026-11-17 "fix it" [WordArt's effect extent]; top-and-wordart's wa05: anchored
top-and-bottom at its paragraph with 103.2pt stated above, Word put the extent at 36 + 103.2, the effect's top on the
margin). Each: a 544pt page (margins 36pt), a 12pt label line, then the anchor's paragraph (exactly 12pt) and two
AFTER lines.

usage: build_anchor.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_overflow as b1
import build_top as bt

EMU = 12700

def anchor(graphic, w_pt, h_pt, stated=(0, 0, 0, 0), rel_v='paragraph', off_v=0, wrap='<wp:wrapTopAndBottom/>', doc_id=1):
    cx, cy = int(w_pt * EMU), int(h_pt * EMU)
    return (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/></w:pPr><w:r><w:drawing>'
            f'<wp:anchor distT="0" distB="0" distL="0" distR="0" simplePos="0" relativeHeight="251659264" behindDoc="0"'
            f' locked="0" layoutInCell="1" allowOverlap="1"><wp:simplePos x="0" y="0"/>'
            f'<wp:positionH relativeFrom="column"><wp:posOffset>0</wp:posOffset></wp:positionH>'
            f'<wp:positionV relativeFrom="{rel_v}"><wp:posOffset>{int(off_v * EMU)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{cx}" cy="{cy}"/>{bt.eff(stated)}{wrap}'
            f'<wp:docPr id="{doc_id}" name="Drawing {doc_id}"/><wp:cNvGraphicFramePr/>{graphic}</wp:anchor></w:drawing></w:r>'
            f'<w:r><w:t>Anchor paragraph.</w:t></w:r></w:p>')

def pic_graphic(w_pt, h_pt):
    cx, cy = int(w_pt * EMU), int(h_pt * EMU)
    return (f'<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">'
            f'<pic:pic><pic:nvPicPr><pic:cNvPr id="1" name="p.png"/><pic:cNvPicPr/></pic:nvPicPr>'
            f'<pic:blipFill><a:blip r:embed="rIdImg"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>'
            f'<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>'
            f'</pic:spPr></pic:pic></a:graphicData></a:graphic>')

def main(out):
    os.makedirs(out, exist_ok=True)
    lab = bt.b2.label
    after = lab('AFTER one.') + lab('AFTER two.')
    P = pic_graphic(200, 100)
    WA = bt.wordart_wsp()
    probes = [
        ('an01-pic-para0-stated103', 'picture 200x100, paragraph +0, stated t=103', anchor(P, 200, 100, (0, 103, 0, 0))),
        ('an02-pic-para0-stated6', 'picture, paragraph +0, stated t=6 (its top at 42, below the margin)', anchor(P, 200, 100, (0, 6, 0, 0))),
        ('an03-pic-para0-stated20', 'picture, paragraph +0, stated t=20 (its top at 28, above the margin)', anchor(P, 200, 100, (0, 20, 0, 0))),
        ('an04-pic-page10-stated0', 'picture, page +10 (above the margin), stated 0', anchor(P, 200, 100, rel_v='page', off_v=10)),
        ('an05-pic-para-minus30-stated0', 'picture, paragraph -30 (extent at 18), stated 0', anchor(P, 200, 100, off_v=-30)),
        ('an06-pic-para-minus30-wrapnone', 'picture, paragraph -30, stated 0, no wrap', anchor(P, 200, 100, off_v=-30, wrap='<wp:wrapNone/>')),
        ('an07-wa-para0-stated-wrapnone', 'WordArt turned 30, paragraph +0, stated as its overhang, no wrap', anchor(WA, bt.WA_W, bt.WA_H, bt.stated_turned(), wrap='<wp:wrapNone/>')),
        ('an08-wa-margin0-stated', 'WordArt turned 30, margin +0, stated as its overhang', anchor(WA, bt.WA_W, bt.WA_H, bt.stated_turned(), rel_v='margin')),
        ('an09-wa-para0-stated20', 'WordArt not turned, paragraph +0, stated t=20', anchor(bt.wordart_wsp(0), bt.WA_W, bt.WA_H, (0, 20, 0, 0))),
    ]
    for name, note, block in probes:
        bt.write_minimal(out, name, lab(f'{name}: {note}') + block + after + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
