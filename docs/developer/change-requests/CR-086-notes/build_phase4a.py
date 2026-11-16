# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 4a's probe round, cr086-phase4a: where Word lets a VML box's wrap take room, beside DrawingML twins.
Jason, 2026-11-16: "commit phase 4 then do the 2 follow-ups as a phase 4a".

docx4j places a VML text box, shape or group by WordLayoutFixups.anchorTextBox, which reads every wrap but none as square
(a box 0.6 of the column wide or more reserves its height at its paragraph; a narrower one none). The questions:
  - in a footer or a header: does a wrapped box take room in the region (a paragraph of only the box; one with text)?
  - in the body, wrapped top and bottom: where do the lines after it go (relative to the paragraph at 0 and 30 pt, to the
    page; narrow; near the page's foot where it doesn't fit)?
each beside its DrawingML twins: a text box (wps with txbx, anchorTextBox's path too) and a shape without text
(anchorImage's path, whose rules were measured: corpus 17, fw10-07, fw11-07).

One probe a document, one section: A4, 72 pt margins, header and footer at 35.4 pt; 70 body paragraphs of one line
each, "Lnn ..." in Aptos 11 pt, single spacing, no space between, so that Word's PDF gives every line's place and the
page's foot. Mode 12, as the VML rounds before (Word 2007's documents hold the VML). A box is yellow with a 0.5 pt
black line and its probe id in it; a group is a blue rectangle and a text box side by side.

Files:
  p4a-01..12  the shape in the footer (01 the control: no shape) or the header (10 to 12)
  p4a-20..32  the shape in the body, anchored in L05 or L48

usage: build_phase4a.py <staging dir> [set]   (cr086-phase4a if none is named; cr086-phase4a2 the second round)

Round 2, cr086-phase4a2 (findings 13.4's open questions):
  p4a-40..43  a footer box 200 pt high: top and bottom, square, not wrapped; a DrawingML shape (does it bound the body?)
  p4a-44..46  a header box wrapped square, not wrapped; a DrawingML shape square
  p4a-47, 48  wrap distances 12 pt above and below, VML and DrawingML
  p4a-49..51  mode 15: the 0 pt box (VML, DrawingML), the header box
  p4a-52      the 0 pt box with 6 pt after the paragraph before (does the line before still go below?)"""
import hashlib, importlib.util, json, os, sys, zipfile
from xml.sax.saxutils import escape

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('cr081', os.path.join(HERE, '..', 'CR-081-notes', 'build_phase0.py'))
fx = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(fx)

SET = 'cr086-phase4a'
TIMEOUT = 300
MODE = 12
COL = 451.3                     # A4's column at 72 pt margins: 595.3 - 144
LINES = 70
EMU = 12700

NS = dict(fx.NS, v='urn:schemas-microsoft-com:vml', o='urn:schemas-microsoft-com:office:office',
          w10='urn:schemas-microsoft-com:office:word', w14='http://schemas.microsoft.com/office/word/2010/wordml')
XMLNS = ' '.join(f'xmlns:{k}="{v}"' for k, v in NS.items())

T202 = ('<v:shapetype id="_x0000_t202" coordsize="21600,21600" o:spt="202" path="m,l,21600r21600,l21600,xe">'
        '<v:stroke joinstyle="miter"/><v:path gradientshapeok="t" o:connecttype="rect"/></v:shapetype>')

RPR = '<w:rPr><w:rFonts w:ascii="Aptos" w:hAnsi="Aptos"/><w:sz w:val="22"/></w:rPr>'
PPR = '<w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>'

def run(text):
    return f'<w:r>{RPR}<w:t xml:space="preserve">{escape(text)}</w:t></w:r>'

def para(content):
    return f'<w:p>{PPR}{content}</w:p>'

def txbx(text):
    return f'<w:txbxContent>{para(run(text))}</w:txbxContent>'

# ------------------------------------------------------------------------------------------------------- the shapes

def vml_style(w, h, top, vrel, dist=0):
    d = f';mso-wrap-distance-top:{dist}pt;mso-wrap-distance-bottom:{dist}pt' if dist else ''
    return (f'position:absolute;margin-left:0;margin-top:{top}pt;width:{w}pt;height:{h}pt;z-index:251659264;'
            f'mso-position-horizontal-relative:text;mso-position-vertical-relative:{vrel}{d}')

def vml_box(pid, n, w, h, wrap, top=0, vrel='text', dist=0):
    return (f'<w:r>{RPR}<w:pict>{T202}<v:shape id="Text Box {n}" o:spid="_x0000_s{1025 + n}" type="#_x0000_t202" '
            f'style="{vml_style(w, h, top, vrel, dist)}" fillcolor="#FFFF99" strokeweight=".5pt">'
            f'<v:textbox>{txbx("Box " + pid)}</v:textbox><w10:wrap type="{wrap}"/></v:shape></w:pict></w:r>')

def vml_group(pid, n, w, h, wrap, top=0, vrel='text'):
    return (f'<w:r>{RPR}<w:pict>{T202}<v:group id="Group {n}" o:spid="_x0000_s{1025 + n}" style="{vml_style(w, h, top, vrel)}" '
            f'coordsize="1000,1000">'
            f'<v:rect id="Rect {n}" o:spid="_x0000_s{1125 + n}" style="position:absolute;left:0;top:0;width:400;height:1000" '
            f'fillcolor="#9CC3E5" stroked="f"/>'
            f'<v:shape id="Text Box {n}" o:spid="_x0000_s{1225 + n}" type="#_x0000_t202" '
            f'style="position:absolute;left:450;top:0;width:550;height:1000" fillcolor="#FFFF99" strokeweight=".5pt">'
            f'<v:textbox>{txbx("Group " + pid)}</v:textbox></v:shape>'
            f'<w10:wrap type="{wrap}"/></v:group></w:pict></w:r>')

DML_WRAP = {'topAndBottom': '<wp:wrapTopAndBottom/>', 'square': '<wp:wrapSquare wrapText="bothSides"/>',
            'none': '<wp:wrapNone/>'}

def dml(pid, n, w, h, wrap, top=0, vrel='paragraph', text=True, dist=0):
    cx, cy = round(w * EMU), round(h * EMU)
    body = (f'<wps:txbx>{txbx("DML box " + pid)}</wps:txbx>' if text else '')
    nv = '<wps:cNvSpPr txBox="1"/>' if text else '<wps:cNvSpPr/>'
    return (f'<w:r>{RPR}<w:drawing><wp:anchor distT="{round(dist * EMU)}" distB="{round(dist * EMU)}" distL="114300" distR="114300" simplePos="0" '
            f'relativeHeight="{251659264 + n}" behindDoc="0" locked="0" layoutInCell="1" allowOverlap="1">'
            f'<wp:simplePos x="0" y="0"/><wp:positionH relativeFrom="column"><wp:posOffset>0</wp:posOffset></wp:positionH>'
            f'<wp:positionV relativeFrom="{vrel}"><wp:posOffset>{round(top * EMU)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{cx}" cy="{cy}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>{DML_WRAP[wrap]}'
            f'<wp:docPr id="{n}" name="Shape {n}"/><wp:cNvGraphicFramePr/>'
            f'<a:graphic><a:graphicData uri="{fx.URI_WPS}"><wps:wsp>{nv}'
            f'<wps:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>'
            f'<a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val="FFFF99"/></a:solidFill>'
            f'<a:ln w="6350"><a:solidFill><a:srgbClr val="000000"/></a:solidFill></a:ln></wps:spPr>{body}'
            f'<wps:bodyPr rot="0" vert="horz" wrap="square" lIns="91440" tIns="45720" rIns="91440" bIns="45720" anchor="t" '
            f'anchorCtr="0"><a:noAutofit/></wps:bodyPr></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>')

# ------------------------------------------------------------------------------------------------------- the probes

class Probe:
    """where: 'footer', 'header' or a body line (5, 48); shape: a function of (pid, n) giving the run; text: the
    region's paragraph's own text before the shape (header or footer); after: a second paragraph in the region"""

    def __init__(self, n, note, where, shape=None, text='', after='', mode=MODE, before_after=0):
        self.__dict__.update(locals())
        del self.__dict__['self']
        self.pid = f'p4a-{n:02d}'

    def region(self):
        own = self.shape(self.pid, self.n) if self.shape else ''
        paras = para((run(self.text) if self.text else '') + own)
        if self.after:
            paras += para(run(self.after))
        tag = 'ftr' if self.where == 'footer' else 'hdr'
        return f'{fx.DECL}<w:{tag} {XMLNS} mc:Ignorable="w14">{paras}</w:{tag}>'

    def document(self):
        rows = []
        for i in range(1, LINES + 1):
            own = self.shape(self.pid, self.n) if self.shape and self.where == i else ''
            label = f'L{i:02d} {self.pid}: {self.note}' if i == 1 else f'L{i:02d} body text, one line.'
            p = para(run(label) + own)
            if self.before_after and i == self.where - 1:      # the paragraph before the anchor: space after it
                p = p.replace('w:after="0"', f'w:after="{round(self.before_after * 20)}"')
            rows.append(p)
        refs = ''
        if self.where in ('footer', 'header'):
            refs = f'<w:{self.where}Reference w:type="default" r:id="rIdR"/>'
        sect = fx.SECT.replace('<w:sectPr>', f'<w:sectPr>{refs}')
        return f'{fx.DECL}<w:document {XMLNS} mc:Ignorable="w14"><w:body>{"".join(rows)}{sect}</w:body></w:document>'

def B(fn, **kw):
    return lambda pid, n: fn(pid, n, **kw)

W, NARROW = COL, 144
PROBES = [
    Probe(1, 'control: the footer one line of text, no shape', 'footer', text='Footer text'),
    Probe(2, 'footer: a VML text box 451.3 x 80 wrapped square, its paragraph only the box', 'footer',
          B(vml_box, w=W, h=80, wrap='square')),
    Probe(3, 'footer: a VML text box 451.3 x 80 wrapped top and bottom, its paragraph only the box', 'footer',
          B(vml_box, w=W, h=80, wrap='topAndBottom')),
    Probe(4, 'footer: a VML text box 451.3 x 80 wrapped square, in a paragraph of text', 'footer',
          B(vml_box, w=W, h=80, wrap='square'), text='Footer text'),
    Probe(5, 'footer: a VML group 451.3 x 80 wrapped top and bottom, its paragraph only the group', 'footer',
          B(vml_group, w=W, h=80, wrap='topAndBottom')),
    Probe(6, 'footer: a VML group 451.3 x 81.65 wrapped through, 12.25 pt below its paragraph of text', 'footer',
          B(vml_group, w=W, h=81.65, wrap='through', top=12.25), text='Footer text'),
    Probe(7, 'footer: a VML text box 144 x 80 wrapped square, its paragraph only the box', 'footer',
          B(vml_box, w=NARROW, h=80, wrap='square')),
    Probe(8, 'footer: a DrawingML text box 451.3 x 80 wrapped top and bottom, its paragraph only the box', 'footer',
          B(dml, w=W, h=80, wrap='topAndBottom')),
    Probe(9, 'footer: a DrawingML shape without text 451.3 x 80 wrapped top and bottom, its paragraph only the shape',
          'footer', B(dml, w=W, h=80, wrap='topAndBottom', text=False)),
    Probe(10, 'header: a VML text box 451.3 x 54 wrapped top and bottom, its paragraph only the box, then Header text',
          'header', B(vml_box, w=W, h=54, wrap='topAndBottom'), after='Header text'),
    Probe(11, 'header: a VML text box 451.3 x 54 wrapped top and bottom, in a paragraph of text', 'header',
          B(vml_box, w=W, h=54, wrap='topAndBottom'), text='Header text'),
    Probe(12, 'header: a DrawingML shape without text 451.3 x 54 wrapped top and bottom, its paragraph only the shape, '
          'then Header text', 'header', B(dml, w=W, h=54, wrap='topAndBottom', text=False), after='Header text'),

    Probe(20, 'L05: a VML text box 451.3 x 100 wrapped top and bottom, 0 pt below its paragraph', 5,
          B(vml_box, w=W, h=100, wrap='topAndBottom')),
    Probe(21, 'L05: a VML text box 451.3 x 100 wrapped top and bottom, 30 pt below its paragraph', 5,
          B(vml_box, w=W, h=100, wrap='topAndBottom', top=30)),
    Probe(22, 'L05: a VML text box 144 x 100 wrapped top and bottom', 5, B(vml_box, w=NARROW, h=100, wrap='topAndBottom')),
    Probe(23, 'L05: a VML group 451.3 x 100 wrapped top and bottom', 5, B(vml_group, w=W, h=100, wrap='topAndBottom')),
    Probe(24, 'L48: a VML group 451.3 x 200 wrapped top and bottom, too tall for the page left', 48,
          B(vml_group, w=W, h=200, wrap='topAndBottom')),
    Probe(25, 'L48: a VML text box 451.3 x 200 wrapped top and bottom, too tall for the page left', 48,
          B(vml_box, w=W, h=200, wrap='topAndBottom')),
    Probe(26, 'L05: a VML text box 451.3 x 100 wrapped top and bottom, 400 pt from the page top', 5,
          B(vml_box, w=W, h=100, wrap='topAndBottom', top=400, vrel='page')),
    Probe(27, 'L05: a VML group 300 x 100 wrapped square', 5, B(vml_group, w=300, h=100, wrap='square')),
    Probe(28, 'L05: a DrawingML text box 451.3 x 100 wrapped top and bottom', 5, B(dml, w=W, h=100, wrap='topAndBottom')),
    Probe(29, 'L05: a DrawingML shape without text 451.3 x 100 wrapped top and bottom', 5,
          B(dml, w=W, h=100, wrap='topAndBottom', text=False)),
    Probe(30, 'L48: a DrawingML shape without text 451.3 x 200 wrapped top and bottom, too tall for the page left', 48,
          B(dml, w=W, h=200, wrap='topAndBottom', text=False)),
    Probe(31, 'L05: a DrawingML shape without text 144 x 100 wrapped top and bottom', 5,
          B(dml, w=NARROW, h=100, wrap='topAndBottom', text=False)),
    Probe(32, 'L05: a DrawingML shape without text 451.3 x 100 wrapped top and bottom, 30 pt below its paragraph', 5,
          B(dml, w=W, h=100, wrap='topAndBottom', top=30, text=False)),
]

CT_PART = {'footer': 'application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml',
           'header': 'application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml'}

def package(path, p):
    rels = [f'<Relationship Id="rId1" Type="{fx.REL}settings" Target="settings.xml"/>',
            f'<Relationship Id="rId2" Type="{fx.REL}theme" Target="theme/theme1.xml"/>']
    ct = fx.CT
    region = p.where if p.where in ('footer', 'header') else None
    if region:
        rels.append(f'<Relationship Id="rIdR" Type="{fx.REL}{region}" Target="{region}1.xml"/>')
        ct = ct.replace('</Types>', f'<Override PartName="/word/{region}1.xml" ContentType="{CT_PART[region]}"/></Types>')
    settings = fx.SETTINGS.replace('w:val="15"', f'w:val="{p.mode}"')
    with zipfile.ZipFile(path, 'w') as z:
        fx.entry(z, '[Content_Types].xml', fx.DECL + ct)
        fx.entry(z, '_rels/.rels', fx.DECL + fx.RELS)
        fx.entry(z, 'word/document.xml', p.document())
        fx.entry(z, 'word/_rels/document.xml.rels', fx.DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/'
                 'package/2006/relationships">' + ''.join(rels) + '</Relationships>')
        fx.entry(z, 'word/settings.xml', settings)
        fx.entry(z, 'word/theme/theme1.xml', open(os.path.join(fx.THEMES, fx.THEME_2023), encoding='utf-8').read())
        if region:
            fx.entry(z, f'word/{region}1.xml', p.region())

H2 = 200
PROBES2 = [
    Probe(40, 'footer: a VML text box 451.3 x 200 wrapped top and bottom, its paragraph only the box', 'footer',
          B(vml_box, w=W, h=H2, wrap='topAndBottom')),
    Probe(41, 'footer: a VML text box 451.3 x 200 wrapped square, its paragraph only the box', 'footer',
          B(vml_box, w=W, h=H2, wrap='square')),
    Probe(42, 'footer: a VML text box 451.3 x 200 not wrapped, its paragraph only the box', 'footer',
          B(vml_box, w=W, h=H2, wrap='none')),
    Probe(43, 'footer: a DrawingML shape without text 451.3 x 200 wrapped top and bottom', 'footer',
          B(dml, w=W, h=H2, wrap='topAndBottom', text=False)),
    Probe(44, 'header: a VML text box 451.3 x 54 wrapped square, its paragraph only the box, then Header text',
          'header', B(vml_box, w=W, h=54, wrap='square'), after='Header text'),
    Probe(45, 'header: a VML text box 451.3 x 54 not wrapped, its paragraph only the box, then Header text',
          'header', B(vml_box, w=W, h=54, wrap='none'), after='Header text'),
    Probe(46, 'header: a DrawingML shape 451.3 x 54 wrapped square, then Header text', 'header',
          B(dml, w=W, h=54, wrap='square', text=False), after='Header text'),
    Probe(47, 'L05: a VML box 451.3 x 100 top and bottom, 30 pt down, wrap distances 12 pt', 5,
          B(vml_box, w=W, h=100, wrap='topAndBottom', top=30, dist=12)),
    Probe(48, 'L05: a DrawingML shape 451.3 x 100 top and bottom, 30 pt down, distT distB 12 pt', 5,
          B(dml, w=W, h=100, wrap='topAndBottom', top=30, dist=12, text=False)),
    Probe(49, 'L05: a VML box 451.3 x 100 top and bottom, 0 pt, mode 15', 5,
          B(vml_box, w=W, h=100, wrap='topAndBottom'), mode=15),
    Probe(50, 'L05: a DrawingML shape 451.3 x 100 top and bottom, 0 pt, mode 15', 5,
          B(dml, w=W, h=100, wrap='topAndBottom', text=False), mode=15),
    Probe(51, 'header: a VML box 451.3 x 54 top and bottom, then Header text, mode 15', 'header',
          B(vml_box, w=W, h=54, wrap='topAndBottom'), after='Header text', mode=15),
    Probe(52, 'L05: a VML box 451.3 x 100 top and bottom, 0 pt, 6 pt after L04', 5,
          B(vml_box, w=W, h=100, wrap='topAndBottom'), before_after=6),
]

SETS = {SET: PROBES, SET + '2': PROBES2}

def main(staging, setname=SET):
    manifest = ['set\tfile\tprobe\tmode\twhere\tnote\n']
    sums, order = [], []
    SETNAME = setname
    for p in SETS[setname]:
        name = p.pid
        d = os.path.join(staging, SETNAME, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, p)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': TIMEOUT, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SETNAME}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SETNAME}\t{name}\t{p.pid}\t{p.mode}\t{p.where}\t{p.note}\n')
    open(os.path.join(HERE, 'probes-' + SETNAME.split('-', 1)[1] + '.tsv'), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, SETNAME + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SETNAME + '.order.txt'), 'w', newline='').writelines(order)
    print(SETNAME, len(order), 'files')

if __name__ == '__main__':
    main(*sys.argv[1:])
