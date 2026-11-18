# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-fits (fop/CR-050 section 16, after cr050-overlap2: the later of two overlapping drawings goes to
the earlier's right edge if it fits, else its left, else below; is "fits" the column (36 to 508) or the page (0 to
544)?). Jason 2026-11-18: "do the column-or-page probe". Setup as cr050-overlap2: mode 15, a 544pt page, margins 36pt,
12pt exact lines; five plain lines, then one paragraph holding A then B, top and bottom, nothing stated, positionV
paragraph 0, allowOverlap="0" on both, positionH column (pt) as given.

cp01: A 100x100 at 300 (page x 336-436), B 100x100 at 280 (316-416). Right: 436-536, in the page, past the column;
      left: 236-336, in the column. Column: left, 236; page: right, 436.
cp02: A 350x100 at 50 (86-436), B 100x100 at 120 (156-256). Right: 436-536, in the page only; left: -14-86, in
      neither. Column: below A (at 196, x 156); page: right, 436.
cp03: A 350x100 at 72 (108-458), B 100x100 at 200 (236-336). Right: 458-558, in neither; left: 8-108, in the page
      only. Column: below A; page: left, 8.

usage: build_overlap3.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_cr050 as bc
from build_mid import p
from build_overlap2 import pic

def main(out):
    os.makedirs(out, exist_ok=True)
    plain = ''.join(p(f'Plain line {i + 1}.') for i in range(5))
    tail = p('AFTER one.') + p('AFTER two.')
    probes = [
        ('cp01-right-page-only-left-column', bc.para(pic(100, 300, 1), pic(100, 280, 2))),
        ('cp02-right-page-only-left-none', bc.para(pic(350, 50, 1), pic(100, 120, 2))),
        ('cp03-left-page-only-right-none', bc.para(pic(350, 72, 1), pic(100, 200, 2))),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, plain + body + tail + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
