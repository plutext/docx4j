# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round cr050-frame (fop/CR-050: does a frame's band keep the share of the space that a DrawingML picture's
does? Jason 2026-11-18 "do the frame round"; the fork applies the share to CR-024's unmarked bands only if Word shows
it for them). Setup as cr050-share: mode 15, a 544pt page, margins 36pt, 12pt exact lines; four plain lines, a fifth
with 18pt after (line 5 ends at 96), then the frame's paragraph (w:framePr, 200 x 100pt exact, not beside, at the
margin's left, shaded, nothing before or after), then the anchor's paragraph with 24pt before.

f00: no frame (the control: Word's gap max(18, 24), the next line at 120).
f01: the frame relative to the text, y 0: where does it go (96 or 114), and the pushed paragraph below its foot
     (+ its share 6, or + 24)?
f02: the frame relative to the page at y 100pt (meeting where the anchor's line would be, 120): the pushed paragraph at
     200 + 6 or + 24?

usage: build_frame.py OUTDIR"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_top as bt
from build_mid import p

def frame(v_anchor, y_pt):
    return ('<w:p><w:pPr><w:framePr w:w="4000" w:h="2000" w:hRule="exact" w:wrap="notBeside"'
            f' w:vAnchor="{v_anchor}" w:hAnchor="margin" w:x="0" w:y="{int(y_pt * 20)}"/>'
            '<w:shd w:val="clear" w:color="auto" w:fill="FFFF99"/>'
            '<w:spacing w:before="0" w:beforeAutospacing="0" w:after="0" w:afterAutospacing="0" w:line="240"'
            ' w:lineRule="exact"/></w:pPr><w:r><w:t>FRAME text.</w:t></w:r></w:p>')

def main(out):
    os.makedirs(out, exist_ok=True)
    plain = ''.join(p(f'Plain line {i + 1}.') for i in range(4)) + p('Plain line 5, 18pt after.', after=18)
    anchor = p('Anchor paragraph: 24pt before.', before=24)
    tail = p('AFTER one.') + p('AFTER two.')
    probes = [
        ('f00-control-after18-before24', plain + anchor + tail),
        ('f01-frame-text-y0-notbeside', plain + frame('text', 0) + anchor + tail),
        ('f02-frame-page-y100-notbeside', plain + frame('page', 100) + anchor + tail),
    ]
    for name, body in probes:
        bt.write_minimal(out, name, body + bt.sect(544), False)

if __name__ == '__main__':
    main(sys.argv[1])
