# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 4b's probe round, cr086-phase4b: a header's or footer's wrapped shape and the body, for fop/CR-048.
Jason, 2026-11-17: "Run Word round cr086-phase4b". fop/CR-048 §8.4 (decided D4: this round before its build) and §9:

  p4b-01..03  a narrow box (144 x 54) at the header's top: VML square, DrawingML square, VML top and bottom. Does the
              body run beside it (first line at 72) or go below it (about 90)? (§8.4 1; §6 "a narrow shape")
  p4b-04..08  a column-wide header box placed below the margin (its paragraph at 35.4): 44.6 pt down (the box 80 to
              134), 37.6 pt down (73 to 127: a point below the margin, §9 finding 7's discontinuity), square, DrawingML,
              and relative to the page at 300 pt. Does Word clear the body round it? (§8.4 2; design B's question)
  p4b-09..11  wrap distances, 12 pt: below a header box (VML, DrawingML), above a footer box (VML). (§8.4 3)
  p4b-12..15  a margin-relative shape in the body (a blue box, not wrapped, 0 pt from the margin) on a page whose header
              has: a wrapped box at its top (VML; DrawingML), a wrapped box below the margin (VML), only four lines of
              text (the control: CR-045's item 73, a header of text). Where is the blue box? (§8.4 4; CR-048 D3, §3.6)
  p4b-16, 17  a header's floating table, a yellow cell 54 pt high, at the page's 35.4 pt and at its paragraph. Does the
              body clear it as it clears a shape? (§2's fifth case)
  p4b-18, 19  a letterhead table in the header (one row 30 pt, two cells), a box 200 x 60 wrapped top and bottom in its
              second cell (VML; DrawingML layoutInCell). (§9 review: the walk's cell origin)
  p4b-20, 21  mode 15: the box below the margin (as 04); the margin-relative shape under a wrapped header box (as 14).

The rest as round cr086-phase4a's (build_phase4a.py): one probe a document, A4, 72 pt margins, header and footer at
35.4 pt, 70 body lines "Lnn ..." in Aptos 11 pt, mode 12 unless stated; a box yellow with a 0.5 pt black line.

usage: build_phase4b.py <staging dir>"""
import hashlib, importlib.util, json, os, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('p4a', os.path.join(HERE, 'build_phase4a.py'))
a = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(a)
fx, para, run, B, W = a.fx, a.para, a.run, a.B, a.COL

SET = 'cr086-phase4b'
BLUE = '#9CC3E5'

def vml_box(pid, n, w, h, wrap, top=0, vrel='text', dist_top=0, dist_bottom=0, fill='#FFFF99', label='Box'):
    """build_phase4a's VML text box, with its distances above and below apart, and a fill"""
    style = (f'position:absolute;margin-left:0;margin-top:{top}pt;width:{w}pt;height:{h}pt;z-index:251659264;'
             f'mso-position-horizontal-relative:text;mso-position-vertical-relative:{vrel}'
             + (f';mso-wrap-distance-top:{dist_top}pt' if dist_top else '')
             + (f';mso-wrap-distance-bottom:{dist_bottom}pt' if dist_bottom else ''))
    return (f'<w:r>{a.RPR}<w:pict>{a.T202}<v:shape id="Text Box {n}" o:spid="_x0000_s{1025 + n}" type="#_x0000_t202" '
            f'style="{style}" fillcolor="{fill}" strokeweight=".5pt">'
            f'<v:textbox>{a.txbx(label + " " + pid)}</v:textbox><w10:wrap type="{wrap}"/></v:shape></w:pict></w:r>')

def dml(pid, n, w, h, wrap, top=0, vrel='paragraph', dist_top=0, dist_bottom=0, fill='FFFF99'):
    """build_phase4a's DrawingML shape without text, with its distances apart and a fill"""
    x = a.dml(pid, n, w, h, wrap, top=top, vrel=vrel, text=False)
    x = x.replace('distT="0" distB="0"', f'distT="{round(dist_top * a.EMU)}" distB="{round(dist_bottom * a.EMU)}"')
    return x.replace('<a:srgbClr val="FFFF99"/>', f'<a:srgbClr val="{fill}"/>')

def blue_vml(pid, n):
    """the body's margin-relative shape: a blue box 200 x 40, not wrapped, 0 pt below the margin, 200 pt right"""
    return vml_box(pid, n + 50, 200, 40, 'none', top=0, vrel='margin', fill=BLUE, label='Blue').replace(
        'margin-left:0;', 'margin-left:200pt;')

def blue_dml(pid, n):
    x = dml(pid, n + 50, 200, 40, 'none', top=0, vrel='margin', fill='9CC3E5')
    return x.replace('<wp:posOffset>0</wp:posOffset></wp:positionH>', f'<wp:posOffset>{200 * a.EMU}</wp:posOffset></wp:positionH>')

TBL_BORDERS = ('<w:tblBorders>' + ''.join(f'<w:{s} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
               for s in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV')) + '</w:tblBorders>')

def floating_table(pid, anchor):
    """a floating table: one cell 451.3 wide, its row exactly 54 pt, shaded yellow; at the page's 35.4 pt or at its
    paragraph"""
    pos = ('w:vertAnchor="page" w:tblpY="708"' if anchor == 'page' else 'w:vertAnchor="text" w:tblpY="1"')
    return (f'<w:tbl><w:tblPr><w:tblpPr w:leftFromText="180" w:rightFromText="180" {pos}/>'
            f'<w:tblW w:w="9026" w:type="dxa"/>{TBL_BORDERS}<w:tblLayout w:type="fixed"/><w:tblLook w:val="04A0"/></w:tblPr>'
            f'<w:tblGrid><w:gridCol w:w="9026"/></w:tblGrid><w:tr><w:trPr><w:trHeight w:val="1080" w:hRule="exact"/></w:trPr>'
            f'<w:tc><w:tcPr><w:tcW w:w="9026" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="FFFF99"/></w:tcPr>'
            f'{para(run("Table " + pid))}</w:tc></w:tr></w:tbl>')

def letterhead(pid, n, shape):
    """a header table: one row exactly 30 pt, two cells of 225.65 pt; the shape in the second cell's paragraph"""
    cell = lambda content: (f'<w:tc><w:tcPr><w:tcW w:w="4513" w:type="dxa"/></w:tcPr>{para(content)}</w:tc>')
    return (f'<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/>{TBL_BORDERS}<w:tblLayout w:type="fixed"/>'
            f'<w:tblLook w:val="04A0"/></w:tblPr><w:tblGrid><w:gridCol w:w="4513"/><w:gridCol w:w="4513"/></w:tblGrid>'
            f'<w:tr><w:trPr><w:trHeight w:val="600" w:hRule="exact"/></w:trPr>'
            f'{cell(run("Letterhead " + pid))}{cell(run("Cell") + shape(pid, n))}</w:tr></w:tbl>')

class Probe(a.Probe):
    """build_phase4a's probe, its id p4b-NN; body: a shape in L01 as well (the margin-relative one); region: the
    region's content in place of its paragraphs (a table)"""

    def __init__(self, n, note, where, shape=None, text='', after='', mode=a.MODE, body=None, region=None):
        super().__init__(n, note, where, shape=shape, text=text, after=after, mode=mode)
        self.body, self.region_xml = body, region
        self.pid = f'p4b-{n:02d}'

    def region(self):
        if self.region_xml is None:
            return super().region()
        tag = 'ftr' if self.where == 'footer' else 'hdr'
        # a table is followed by a paragraph, as Word requires
        return f'{fx.DECL}<w:{tag} {a.XMLNS} mc:Ignorable="w14">{self.region_xml(self)}{para(run("Header text"))}</w:{tag}>'

    def document(self):
        d = super().document()
        if self.body:
            first = para(run(f'L01 {self.pid}: {self.note}'))
            assert d.count(first) == 1
            d = d.replace(first, para(run(f'L01 {self.pid}: {self.note}') + self.body(self.pid, self.n)))
        return d

TOP = B(vml_box, w=W, h=54, wrap='topAndBottom')
BELOW = B(vml_box, w=W, h=54, wrap='topAndBottom', top=44.6)
HDR4 = ['Header line one', 'Header line two', 'Header line three', 'Header line four']

PROBES = [
    Probe(1, 'header: a VML text box 144 x 54 wrapped square at its paragraph, then Header text', 'header',
          B(vml_box, w=144, h=54, wrap='square'), after='Header text'),
    Probe(2, 'header: a DrawingML shape 144 x 54 wrapped square at its paragraph, then Header text', 'header',
          B(dml, w=144, h=54, wrap='square'), after='Header text'),
    Probe(3, 'header: a VML text box 144 x 54 wrapped top and bottom at its paragraph, then Header text', 'header',
          B(vml_box, w=144, h=54, wrap='topAndBottom'), after='Header text'),

    Probe(4, 'header: a VML text box 451.3 x 54 top and bottom, 44.6 pt below its paragraph (80 to 134)', 'header',
          BELOW, after='Header text'),
    Probe(5, 'header: a VML text box 451.3 x 54 top and bottom, 37.6 pt below its paragraph (73 to 127)', 'header',
          B(vml_box, w=W, h=54, wrap='topAndBottom', top=37.6), after='Header text'),
    Probe(6, 'header: a VML text box 451.3 x 54 square, 44.6 pt below its paragraph (80 to 134)', 'header',
          B(vml_box, w=W, h=54, wrap='square', top=44.6), after='Header text'),
    Probe(7, 'header: a DrawingML shape 451.3 x 54 top and bottom, 44.6 pt below its paragraph (80 to 134)', 'header',
          B(dml, w=W, h=54, wrap='topAndBottom', top=44.6), after='Header text'),
    Probe(8, 'header: a VML text box 451.3 x 54 top and bottom, 300 pt from the page top', 'header',
          B(vml_box, w=W, h=54, wrap='topAndBottom', top=300, vrel='page'), after='Header text'),

    Probe(9, 'header: a VML text box 451.3 x 54 top and bottom at its paragraph, 12 pt wrap distance below', 'header',
          B(vml_box, w=W, h=54, wrap='topAndBottom', dist_bottom=12), after='Header text'),
    Probe(10, 'header: a DrawingML shape 451.3 x 54 top and bottom at its paragraph, distB 12 pt', 'header',
          B(dml, w=W, h=54, wrap='topAndBottom', dist_bottom=12), after='Header text'),
    Probe(11, 'footer: a VML text box 451.3 x 200 top and bottom, 12 pt wrap distance above', 'footer',
          B(vml_box, w=W, h=200, wrap='topAndBottom', dist_top=12)),

    Probe(12, 'margin-relative blue box in L01; header: a VML box 451.3 x 54 top and bottom at its paragraph', 'header',
          TOP, after='Header text', body=blue_vml),
    Probe(13, 'margin-relative blue DrawingML shape in L01; header: a DrawingML shape 451.3 x 54 top and bottom', 'header',
          B(dml, w=W, h=54, wrap='topAndBottom'), after='Header text', body=blue_dml),
    Probe(14, 'margin-relative blue box in L01; header: a VML box 451.3 x 54 top and bottom 44.6 pt down', 'header',
          BELOW, after='Header text', body=blue_vml),
    Probe(15, 'margin-relative blue box in L01; header: four lines of text, no shape (control)', 'header',
          None, text=HDR4[0], after=HDR4[1], body=blue_vml,
          region=lambda p: ''.join(para(run(t)) for t in HDR4[:-1]) + para(run(HDR4[3]))),

    Probe(16, 'header: a floating table, a yellow cell 54 pt high, at the page 35.4 pt, then Header text', 'header',
          region=lambda p: floating_table(p.pid, 'page')),
    Probe(17, 'header: a floating table, a yellow cell 54 pt high, at its paragraph, then Header text', 'header',
          region=lambda p: floating_table(p.pid, 'text')),

    Probe(18, 'header: a letterhead table 30 pt, a VML box 200 x 60 top and bottom in its second cell', 'header',
          region=lambda p: letterhead(p.pid, p.n, B(vml_box, w=200, h=60, wrap='topAndBottom'))),
    Probe(19, 'header: a letterhead table 30 pt, a DrawingML shape 200 x 60 top and bottom in its second cell', 'header',
          region=lambda p: letterhead(p.pid, p.n, B(dml, w=200, h=60, wrap='topAndBottom'))),

    Probe(20, 'mode 15; header: a VML text box 451.3 x 54 top and bottom, 44.6 pt below its paragraph', 'header',
          BELOW, after='Header text', mode=15),
    Probe(21, 'mode 15; margin-relative blue DrawingML shape in L01; header: a DrawingML shape 451.3 x 54 top and bottom',
          'header', B(dml, w=W, h=54, wrap='topAndBottom'), after='Header text', body=blue_dml, mode=15),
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
        manifest.append(f'{SET}\t{name}\t{p.pid}\t{p.mode}\t{p.where}\t{p.note}\n')
    open(os.path.join(HERE, 'probes-phase4b.tsv'), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    print(SET, len(order), 'files')

if __name__ == '__main__':
    main(*sys.argv[1:])
