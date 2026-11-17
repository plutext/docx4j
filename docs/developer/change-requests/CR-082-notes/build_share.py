# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-share (fop/CR-050: the share model from cr050-mid, Jason in the fork session "Probe first, then
decide"): the gap between two paragraphs is max(after, before), the later paragraph's share of it
max(before, prevAfter) - prevAfter; the paragraph-relative origin is before that share; a pushed paragraph keeps it.
Setup as cr050-mid: mode 15, a 544pt page, margins 36pt, 12pt exact lines, a picture 200 x 100 at x 0; five plain
lines (the fifth carrying the space-after), then the anchor's paragraph; top and bottom, +0, nothing stated, unless said.

usage: build_share.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_cr050 as bc
import build_space as bs
from build_mid import p

def anchor(before, drawing_xml):
    return (f'<w:p><w:pPr><w:spacing w:before="{before * 20}" w:beforeAutospacing="0" w:after="0" w:afterAutospacing="0"'
            f' w:line="240" w:lineRule="exact"/></w:pPr><w:r>{drawing_xml}</w:r><w:r><w:t>Anchor paragraph.</w:t></w:r></w:p>')

def plain(after):
    return ''.join(p(f'Plain line {i + 1}.') for i in range(4)) + p(f'Plain line 5, {after}pt after.', after=after)

def main(out):
    os.makedirs(out, exist_ok=True)
    tail = p('AFTER one.') + p('AFTER two.')
    tb = bs.drawing()
    probes = [
        ('p00-control-after18-before24', plain(18) + p('Next paragraph: 24pt before (no drawing).', before=24) + tail),
        ('p01-after12-before24', plain(12) + anchor(24, tb) + tail),
        ('p02-after24-before12', plain(24) + anchor(12, tb) + tail),
        ('p03-after18-before18', plain(18) + anchor(18, tb) + tail),
        ('p04-pushed-label-after18-before24', plain(18) + p('Label: 24pt before.', before=24) + anchor(0, bs.drawing(off_v=-30)) + tail),
        ('p05-square-after12-before24', plain(12) + anchor(24, bs.drawing(wrap=bc.SQUARE)) + tail),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, body + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
