# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 4c's probe round, cr086-phase4c: a mode 15 header's (and footer's) wrapped shape.
Jason, 2026-11-17: "start CR-086 phase 4c". From mode 15 a header's shape wrapped top and bottom moves the header's own
text below its band, as in the body (findings 13.4 p4a-51, 15 p4b-21, 16.3 p4c-07). CR §6 phase 4c's questions:

  p4d-01, 02  square, column-wide (451.3 x 54 at its paragraph): DrawingML, VML (mode 12's p4a-46, 44 in mode 15)
  p4d-03, 04  square, narrow (144 x 54): VML, DrawingML. Does the header's text run beside it? (p4b-01, 02 in mode 15)
  p4d-05      top and bottom, narrow (144 x 54), VML: the header's text below it? (p4b-03 in mode 15)
  p4d-06      header distance 0; a VML text box 451.3 x 110 top and bottom 25 pt above its paragraph (p4c-07's VML twin:
              is it moved onto the page? where does the header's text go?)
  p4d-07, 08  a header of three paragraphs, the shape (451.3 x 54 top and bottom) in the first, 16 pt below its top (the
              band 51.4 to 105.4, below the first line's foot at 48.84): DrawingML, VML. Does the first line stay
              above it, the next two go below, as in the body (13.1)?
  p4d-09      the VML box (451.3 x 54 top and bottom, 0 pt) in a paragraph of text "Header", then "Header text"
              (mode 12's p4a-11): does the anchor's own line go below it?
  p4d-10      one header paragraph "Header text" holding a DrawingML shape 451.3 x 54 top and bottom 20 pt below its
              top (55.4 to 109.4): the line stays above it; does the body start below the band (as mode 12's mark)?
  p4d-11, 12  distance below 12 pt: VML, DrawingML (p4b-09, 10 in mode 15)
  p4d-13      a VML group 451.3 x 54 top and bottom at its paragraph (p4a-51's group twin)
  p4d-14      a DrawingML picture 451.3 x 54 top and bottom at its paragraph (a letterhead's; the load survey's 193
              mode 15 header shapes are mostly pictures), stroked 0.5 pt so its bounds read
  p4d-15      mode 14: p4a-51 (a VML box 451.3 x 54 top and bottom at its paragraph). Is the rule mode 15's?
  p4d-16, 17  footer: a box 451.3 x 200 top and bottom, the footer's paragraph only the box: VML, DrawingML (p4a-40, 43
              in mode 15: moved up onto the page? the body's foot above it?)
  p4d-18      footer: "Footer text" holding a VML box 451.3 x 54 top and bottom (on the page: 779.6 to 833.6), then
              "Footer line two". Do the footer's lines go below it, and the footer grow up into the body?

The rest as rounds cr086-phase4b/4b2's (build_phase4b.py): A4, 72 pt margins, header and footer at 35.4 pt (p4d-06: 0),
70 body lines in Aptos 11 pt, a box yellow with a 0.5 pt black line. Read by read_phase4b.py with prefix p4d.

usage: build_phase4c.py <staging dir>"""
import hashlib, importlib.util, json, os, re, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('p4b', os.path.join(HERE, 'build_phase4b.py'))
b = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(b)
a, B, W, fx = b.a, b.B, b.W, b.fx
para, run = a.para, a.run

SET = 'cr086-phase4c'
MODE = 15
NARROW = 144

def picture(pid, n, w, h, wrap, top=0, vrel='paragraph'):
    """build_phase4b's DrawingML anchor holding a picture (photo.png, the header's rIdP), stroked 0.5 pt black"""
    x = b.dml(pid, n, w, h, wrap, top=top, vrel=vrel)
    cx, cy = round(w * a.EMU), round(h * a.EMU)
    pic = (f'<a:graphic><a:graphicData uri="{fx.URI_PIC}"><pic:pic><pic:nvPicPr><pic:cNvPr id="{n}" name="photo.png"/>'
           f'<pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="rIdP"/><a:stretch><a:fillRect/></a:stretch>'
           f'</pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>'
           f'<a:prstGeom prst="rect"><a:avLst/></a:prstGeom>'
           f'<a:ln w="6350"><a:solidFill><a:srgbClr val="000000"/></a:solidFill></a:ln></pic:spPr></pic:pic>'
           f'</a:graphicData></a:graphic>')
    x, k = re.subn(r'<a:graphic>.*</a:graphic>', pic, x)
    assert k == 1
    return x.replace(f'name="Shape {n}"/>', f'name="Picture {n}"/>')

class Probe(b.Probe):
    """build_phase4b's probe, its id p4d-NN, mode 15 unless stated, with its header distance (pt) and a picture"""

    def __init__(self, n, note, where, shape=None, text='', after='', mode=MODE, region=None, header=35.4, pic=False):
        super().__init__(n, note, where, shape, text=text, after=after, mode=mode, region=region)
        self.header, self.pic = header, pic
        self.pid = f'p4d-{n:02d}'

    def document(self):
        d = super().document()
        if self.header != 35.4:
            assert d.count('w:header="708"') == 1
            d = d.replace('w:header="708"', f'w:header="{round(self.header * 20)}"')
        return d

def three_lines(shape):
    """a header of three paragraphs, the shape in the first (the third, "Header text", is build_phase4b's)"""
    return lambda p: para(run('Header line one') + shape(p.pid, p.n)) + para(run('Header line two'))

COL54 = dict(w=W, h=54)
PROBES = [
    Probe(1, 'mode 15; header: a DrawingML shape 451.3 x 54 square at its paragraph, then Header text', 'header',
          B(b.dml, **COL54, wrap='square'), after='Header text'),
    Probe(2, 'mode 15; header: a VML text box 451.3 x 54 square at its paragraph, then Header text', 'header',
          B(b.vml_box, **COL54, wrap='square'), after='Header text'),
    Probe(3, 'mode 15; header: a VML text box 144 x 54 square at its paragraph, then Header text', 'header',
          B(b.vml_box, w=NARROW, h=54, wrap='square'), after='Header text'),
    Probe(4, 'mode 15; header: a DrawingML shape 144 x 54 square at its paragraph, then Header text', 'header',
          B(b.dml, w=NARROW, h=54, wrap='square'), after='Header text'),
    Probe(5, 'mode 15; header: a VML text box 144 x 54 top and bottom at its paragraph, then Header text', 'header',
          B(b.vml_box, w=NARROW, h=54, wrap='topAndBottom'), after='Header text'),
    Probe(6, 'mode 15; header distance 0; header: a VML text box 451.3 x 110 top and bottom, 25 pt above its paragraph',
          'header', B(b.vml_box, w=W, h=110, wrap='topAndBottom', top=-25), after='Header text', header=0),
    Probe(7, 'mode 15; header of three lines, a DrawingML shape 451.3 x 54 top and bottom 16 pt down in the first',
          'header', region=three_lines(B(b.dml, **COL54, wrap='topAndBottom', top=16))),
    Probe(8, 'mode 15; header of three lines, a VML text box 451.3 x 54 top and bottom 16 pt down in the first',
          'header', region=three_lines(B(b.vml_box, **COL54, wrap='topAndBottom', top=16))),
    Probe(9, 'mode 15; header: Header then a VML text box 451.3 x 54 top and bottom in one paragraph, then Header text',
          'header', B(b.vml_box, **COL54, wrap='topAndBottom'), text='Header', after='Header text'),
    Probe(10, 'mode 15; header: one paragraph Header text, a DrawingML shape 451.3 x 54 top and bottom 20 pt down',
          'header', B(b.dml, **COL54, wrap='topAndBottom', top=20), text='Header text'),
    Probe(11, 'mode 15; header: a VML text box 451.3 x 54 top and bottom, 12 pt wrap distance below', 'header',
          B(b.vml_box, **COL54, wrap='topAndBottom', dist_bottom=12), after='Header text'),
    Probe(12, 'mode 15; header: a DrawingML shape 451.3 x 54 top and bottom, distB 12 pt', 'header',
          B(b.dml, **COL54, wrap='topAndBottom', dist_bottom=12), after='Header text'),
    Probe(13, 'mode 15; header: a VML group 451.3 x 54 top and bottom at its paragraph, then Header text', 'header',
          B(a.vml_group, **COL54, wrap='topAndBottom'), after='Header text'),
    Probe(14, 'mode 15; header: a DrawingML picture 451.3 x 54 top and bottom at its paragraph, then Header text',
          'header', B(picture, **COL54, wrap='topAndBottom'), after='Header text', pic=True),
    Probe(15, 'mode 14; header: a VML text box 451.3 x 54 top and bottom at its paragraph, then Header text', 'header',
          B(b.vml_box, **COL54, wrap='topAndBottom'), after='Header text', mode=14),
    Probe(16, 'mode 15; footer: a VML text box 451.3 x 200 top and bottom, its paragraph only the box', 'footer',
          B(b.vml_box, w=W, h=200, wrap='topAndBottom')),
    Probe(17, 'mode 15; footer: a DrawingML shape 451.3 x 200 top and bottom, its paragraph only the shape', 'footer',
          B(b.dml, w=W, h=200, wrap='topAndBottom')),
    Probe(18, 'mode 15; footer: Footer text holding a VML text box 451.3 x 54 top and bottom, then Footer line two',
          'footer', B(b.vml_box, **COL54, wrap='topAndBottom'), text='Footer text', after='Footer line two'),
]

HDR_RELS = ('<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            f'<Relationship Id="rIdP" Type="{fx.REL}image" Target="media/photo.png"/></Relationships>')

def package(path, p):
    a.package(path, p)
    if p.pic:
        with zipfile.ZipFile(path, 'a') as z:
            fx.entry(z, f'word/_rels/{p.where}1.xml.rels', fx.DECL + HDR_RELS)
            fx.entry(z, 'word/media/photo.png', fx.PICTURES['photo.png']())

def main(staging):
    manifest = ['set\tfile\tprobe\tmode\twhere\tnote\n']
    sums, order = [], []
    for p in PROBES:
        name = p.pid
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, p)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': a.TIMEOUT, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{p.pid}\t{p.mode}\t{p.where}\t{p.note}\n')
    open(os.path.join(HERE, 'probes-phase4c.tsv'), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    print(SET, len(order), 'files')

if __name__ == '__main__':
    main(*sys.argv[1:])
