# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-overlap (fop/CR-050 section 16: where Word puts a drawing whose anchor says allowOverlap="0"
over another). Setup as cr050-share: mode 15, a 544pt page, margins 36pt, 12pt exact lines; five plain lines (36 to
96), then the anchor's paragraph holding a pair of pictures 200 x 100, top and bottom, nothing stated, at V 0 and 0, H 0
and 150 (overlapping by 50pt): sb02, which Word draws overlapping in one band where both allow overlap.

sb02: both allowOverlap 1 (the control).
o01: both 0.  o02: the second 0.  o03: the first 0.
o04: o01's pair in two paragraphs, the second's after the first's.
o05: o01 relative to the page, both at y 100.

usage: build_overlap.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_cr050 as bc
import build_anchor as ba
from build_mid import p

P = ba.pic_graphic(200, 100)

def pic(overlap, off_h, doc_id, rel_v='paragraph', off_v=0):
    d = bc.drawing(P, 200, 100, off_v=off_v, off_h=off_h, doc_id=doc_id)
    assert d.count('allowOverlap="1"') == 1
    d = d.replace('allowOverlap="1"', f'allowOverlap="{overlap}"')
    return d.replace('<wp:positionV relativeFrom="paragraph">', f'<wp:positionV relativeFrom="{rel_v}">')

def main(out):
    os.makedirs(out, exist_ok=True)
    plain = ''.join(p(f'Plain line {i + 1}.') for i in range(5))
    tail = p('AFTER one.') + p('AFTER two.')
    probes = [
        ('sb02-both1-control', bc.para(pic(1, 0, 1), pic(1, 150, 2))),
        ('o01-both0', bc.para(pic(0, 0, 1), pic(0, 150, 2))),
        ('o02-second0', bc.para(pic(1, 0, 1), pic(0, 150, 2))),
        ('o03-first0', bc.para(pic(0, 0, 1), pic(1, 150, 2))),
        ('o04-both0-two-paragraphs', bc.para(pic(0, 0, 1)) + bc.para(pic(0, 150, 2))),
        ('o05-both0-page100', bc.para(pic(0, 0, 1, 'page', 100), pic(0, 150, 2, 'page', 100))),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, plain + body + tail + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
