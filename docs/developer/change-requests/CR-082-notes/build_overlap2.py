# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-overlap2 (fop/CR-050 section 16, after cr050-overlap: Word moves the later of two overlapping
drawings right where either says allowOverlap="0"). The three unmeasured cases: the direction with room on both sides,
no room on the right, and the wrap distances in the clearance. Setup as cr050-overlap: mode 15, a 544pt page, margins
36pt (the column 36 to 508), 12pt exact lines; five plain lines, then one paragraph holding A then B, top and bottom,
nothing stated, positionV paragraph 0, allowOverlap="0" on both, positionH column as given.

d01: 100 x 100, A at 186 (x 222-322), B at 136 (x 172-272): B over A from the left; right to 322, or left to 122?
d02: 100 x 100, A at 136, B at 186: B over A from the right; right to 272, or left?
r01: 200 x 100, A at 272 (x 308-508), B at 222 (x 258-458): no room right, 108 left. Left, down, or overlapping?
r02: 200 x 100, A at 136 (x 172-372), B at 100: no room either side. Down below A, or overlapping?
t01: 200 x 100, A at 0, B at 150, distL and distR 9pt on both: B at 236, 245 or 254?
t02: as t01, distR 18pt on A only: B at 236 or 254?
t03: as t01, distL 18pt on B only: B at 236 or 254?

usage: build_overlap2.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_cr050 as bc
import build_anchor as ba
from build_mid import p

EMU = 12700

def pic(w, off_h, doc_id, dist_l=0, dist_r=0):
    d = bc.drawing(ba.pic_graphic(w, 100), w, 100, off_h=off_h, doc_id=doc_id)
    for a, b in (('allowOverlap="1"', 'allowOverlap="0"'), ('distL="0"', f'distL="{int(dist_l * EMU)}"'),
                 ('distR="0"', f'distR="{int(dist_r * EMU)}"')):
        assert d.count(a) == 1, a
        d = d.replace(a, b)
    return d

def main(out):
    os.makedirs(out, exist_ok=True)
    plain = ''.join(p(f'Plain line {i + 1}.') for i in range(5))
    tail = p('AFTER one.') + p('AFTER two.')
    probes = [
        ('d01-100-A186-B136-from-left', bc.para(pic(100, 186, 1), pic(100, 136, 2))),
        ('d02-100-A136-B186-from-right', bc.para(pic(100, 136, 1), pic(100, 186, 2))),
        ('r01-200-A272-B222-no-room-right', bc.para(pic(200, 272, 1), pic(200, 222, 2))),
        ('r02-200-A136-B100-no-room', bc.para(pic(200, 136, 1), pic(200, 100, 2))),
        ('t01-200-dist9-both', bc.para(pic(200, 0, 1, 9, 9), pic(200, 150, 2, 9, 9))),
        ('t02-200-distR18-A', bc.para(pic(200, 0, 1, 0, 18), pic(200, 150, 2))),
        ('t03-200-distL18-B', bc.para(pic(200, 0, 1), pic(200, 150, 2, 18, 0))),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, plain + body + tail + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
