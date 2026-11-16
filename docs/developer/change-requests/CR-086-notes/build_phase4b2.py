# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 4b's second probe round, cr086-phase4b2: a header's wrapped shape that would start above the page.
Jason, 2026-11-17: "stage a probe for a Word round". Phase 4b's candidate b522 moves such a shape down onto the page,
its top at the page's, from one corpus document (12363: Word draws a picture 110.25 pt high, wrapped top and bottom,
25.25 pt above its paragraph at the page's top, from 0 to 110.25, the body below it). Not probed until this round.

  p4c-01  header distance 0; a DrawingML shape 451.3 x 110 top and bottom, 25 pt above its paragraph (12363's form)
  p4c-02  as 01, a VML text box
  p4c-03  as 01, wrapped square
  p4c-04  as 01, not wrapped: does Word move a shape it doesn't wrap? (the footer's isn't: p4a-42)
  p4c-05  header distance 35.4; the DrawingML shape 50 pt above its paragraph (from -14.6)
  p4c-06  header distance 0; the DrawingML shape relative to the page at -25 pt
  p4c-07  mode 15, as 01
  p4c-08  header distance 0; the DrawingML shape at its paragraph's top, 0 pt (the control: 0 to 110)

Each: a second header paragraph "Header text" after the shape's; the rest as round cr086-phase4b's (build_phase4b.py):
A4, 72 pt margins, the footer at 35.4 pt, 70 body lines in Aptos 11 pt, mode 12 unless stated.
Read by read_phase4b.py with prefix p4c (the yellow shape's rectangle, L01, the header's text).

usage: build_phase4b2.py <staging dir>"""
import hashlib, importlib.util, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('p4b', os.path.join(HERE, 'build_phase4b.py'))
b = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(b)
a, B, W = b.a, b.B, b.W

SET = 'cr086-phase4b2'
H = 110

class Probe(b.Probe):
    """build_phase4b's probe, its id p4c-NN, with its header distance (pt)"""

    def __init__(self, n, note, shape, header=0, mode=a.MODE):
        super().__init__(n, note, 'header', shape, after='Header text', mode=mode)
        self.header = header
        self.pid = f'p4c-{n:02d}'

    def document(self):
        d = super().document()
        assert d.count('w:header="708"') == 1
        return d.replace('w:header="708"', f'w:header="{round(self.header * 20)}"')

PROBES = [
    Probe(1, 'header distance 0; header: a DrawingML shape 451.3 x 110 top and bottom, 25 pt above its paragraph',
          B(b.dml, w=W, h=H, wrap='topAndBottom', top=-25)),
    Probe(2, 'header distance 0; header: a VML text box 451.3 x 110 top and bottom, 25 pt above its paragraph',
          B(b.vml_box, w=W, h=H, wrap='topAndBottom', top=-25)),
    Probe(3, 'header distance 0; header: a DrawingML shape 451.3 x 110 square, 25 pt above its paragraph',
          B(b.dml, w=W, h=H, wrap='square', top=-25)),
    Probe(4, 'header distance 0; header: a DrawingML shape 451.3 x 110 not wrapped, 25 pt above its paragraph',
          B(b.dml, w=W, h=H, wrap='none', top=-25)),
    Probe(5, 'header distance 35.4; header: a DrawingML shape 451.3 x 110 top and bottom, 50 pt above its paragraph',
          B(b.dml, w=W, h=H, wrap='topAndBottom', top=-50), header=35.4),
    Probe(6, 'header distance 0; header: a DrawingML shape 451.3 x 110 top and bottom, -25 pt from the page top',
          B(b.dml, w=W, h=H, wrap='topAndBottom', top=-25, vrel='page')),
    Probe(7, 'mode 15; header distance 0; header: a DrawingML shape 451.3 x 110 top and bottom, 25 pt above its paragraph',
          B(b.dml, w=W, h=H, wrap='topAndBottom', top=-25), mode=15),
    Probe(8, 'header distance 0; header: a DrawingML shape 451.3 x 110 top and bottom at its paragraph (control)',
          B(b.dml, w=W, h=H, wrap='topAndBottom', top=0)),
]

def main(staging):
    manifest = ['set\tfile\tprobe\tmode\twhere\tnote\n']
    sums, order = [], []
    for p in PROBES:
        name = p.pid
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        a.package(f, p)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': a.TIMEOUT, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{p.pid}\t{p.mode}\theader\t{p.note}\n')
    open(os.path.join(HERE, 'probes-phase4b2.tsv'), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    print(SET, len(order), 'files')

if __name__ == '__main__':
    main(*sys.argv[1:])
