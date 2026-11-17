# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-mid (fop/CR-050, after cr050-space's s03: Word measures a paragraph-relative drawing's offset
from its paragraph's top before its space-before, at the page top. Away from it?). Setup as cr050-space: mode 15, a
544pt page, margins 36pt, 12pt exact lines, a picture 200 x 100 at x 0; five plain lines (36 to 96), then the anchor's
paragraph with 24pt before.

usage: build_mid.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
import build_cr050 as bc
import build_space as bs

def p(text, before=0, after=0):
    return (f'<w:p><w:pPr><w:spacing w:before="{before * 20}" w:beforeAutospacing="0" w:after="{after * 20}"'
            f' w:afterAutospacing="0" w:line="240" w:lineRule="exact"/></w:pPr><w:r><w:t xml:space="preserve">{text}</w:t></w:r></w:p>')

def main(out):
    os.makedirs(out, exist_ok=True)
    plain = ''.join(p(f'Plain line {i + 1}.') for i in range(5))
    plain_after18 = ''.join(p(f'Plain line {i + 1}.') for i in range(4)) + p('Plain line 5, 18pt after.', after=18)
    after = p('AFTER one.') + p('AFTER two.')
    probes = [
        ('m01-mid-24before-tb', plain + bs.anchor_para(bs.drawing(), before=24) + after),
        ('m02-mid-after18-24before-tb', plain_after18 + bs.anchor_para(bs.drawing(), before=24) + after),
        ('m03-mid-24before-tb-minus12', plain + bs.anchor_para(bs.drawing(off_v=-12), before=24) + after),
        ('m04-mid-24before-square', plain + bs.anchor_para(bs.drawing(wrap=bc.SQUARE), before=24) + after),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, body + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
