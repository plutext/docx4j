# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 0's probe rounds: how Word draws a VML shape that is the document's own (no DrawingML Choice beside it).
Jason, 2026-11-16: "do CR-086 phase 0".

The probes are CR-083's build_vml.py form (one to a page, the page's first paragraph naming it, the second holding the
drawing and the probe's summary), with CR-080's frame: every positioned shape anchored to the page at (180 pt, 252 pt)
with no wrap, so that read_vml_shapes.py reads its drawing in the shape's own frame exactly as CR-080's read_shapes.py
does. A4, 72 pt margins. Mode 12 (what Word 2007 wrote), but vs21, mode 15. The shapetypes used are Word's own as it
writes them (75 and 202, in every document holding a picture or a text box in mode 12); a probe of a shapetype of its
own gives it an id of its own (_x0000_t9NNN). One 24 by 24 PNG (build_vml.png) for every picture.

Round 1, cr086-phase0 (needs nothing from the harvest):
  vs10  the preset elements: v:rect, v:oval, v:roundrect (arcsize in both forms), v:line each way, v:polyline open and
        closed with filled on and off, v:arc over angle pairs each way round, v:curve; each in Word's absolute form
        (from/to and points in the page's points, no margin) and, for line, polyline and curve, the relative form too
  vs11  v:shape with its own path (no type): each command of Part 4 section 19.1.2.14, nf/ns, sub-paths and the fill
        rule, coordsize and coordorigin, v:formulas and adj on the shape, limo, textboxrect with a text box; a shape's
        own path over its shapetype's; a shapetype of only an o:spt; a v:shape with neither path nor type
  vs12  D2's question: v:shape type="#_x0000_tNNN" with no shapetype in the package, for built-in types Word may hold
        (1, 3, 4, 5, 13, 20, 32, 34, 67, 109, 176, 202) and a number it has none for (9999); the same with a shapetype
        of only its o:spt
  vs13  fills: fillcolor in VML's colour forms; default (no fillcolor); filled="f"; opacity; gradients (angle, focus,
        colors, method, opacity2), gradientRadial (focusposition, focussize), pattern and tile with a picture (size,
        origin, aspect), frame; a fill on a v:line and on an open v:polyline
  vs14  strokes: strokeweight in each unit and bare (CR-086 section 1.6), strokecolor forms, opacity; the dashstyle
        presets and a custom array; linestyle's five kinds at three weights; joinstyle; endcap; miterlimit; the six
        arrow kinds, sizes and ends, on a line and a curve; stroked="f"
  vs15  v:shadow kinds on a rectangle, an oval, a line and an unfilled rectangle; o:extrusion on (D9)
  vs16  text boxes' shapes: a v:shape (spt 202), v:rect, v:roundrect and v:oval each holding a v:textbox, filled and
        stroked; inset; stroked/filled off; a dashed and a bare-weight stroke; w10 borders; a picture's frame (spt 75)
  vs17  horizontal rules (v:rect o:hr) as Word's Borders and Shading > Horizontal Line writes them: o:hrpct, o:hralign,
        o:hrstd, o:hrnoshade, height, fillcolor; in a table cell
  vs18  groups: coordsize and coordorigin, two levels, a child turned, the group turned and flipped, fillcolor on the
        group, a line and an oval in one, a group in a w:object
  vs19  placement: inline, against the margin and the text, behind and in front of body text, in a table cell,
        turned 30 and 90, flipped, turned and flipped, a turned oval and line
  vs20  host control (spt 201) with and without a picture, o:ink (D10's probes)
  vs21  eight of the above in a mode-15 document
  vs22  shapes in a header (each its own section)

usage: build_vml_shapes.py <staging dir> [set]   (cr086-phase0 if none is named)"""
import hashlib, importlib.util, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'CR-083-notes'))
import build_vml as bv                                                     # noqa: E402
bw, fx = bv.bw, bv.bw.fx

SET = 'cr086-phase0'
TIMEOUT = 300              # the VM's suggestion after cr086-phase0 (a Save As dialog held its job 600 s)
X0, Y0 = 180, 252
FONT = 'Aptos'

# Word's own shapetypes for a picture and a text box, as it writes them in every such document (mode 12)
T75 = ('<v:shapetype id="_x0000_t75" coordsize="21600,21600" o:spt="75" o:preferrelative="t" path="m@4@5l@4@11@9@11@9@5xe" '
       'filled="f" stroked="f"><v:stroke joinstyle="miter"/><v:formulas><v:f eqn="if lineDrawn pixelLineWidth 0"/>'
       '<v:f eqn="sum @0 1 0"/><v:f eqn="sum 0 0 @1"/><v:f eqn="prod @2 1 2"/><v:f eqn="prod @3 21600 pixelWidth"/>'
       '<v:f eqn="prod @3 21600 pixelHeight"/><v:f eqn="sum @0 0 1"/><v:f eqn="prod @6 1 2"/>'
       '<v:f eqn="prod @7 21600 pixelWidth"/><v:f eqn="sum @8 21600 0"/><v:f eqn="prod @7 21600 pixelHeight"/>'
       '<v:f eqn="sum @10 21600 0"/></v:formulas><v:path o:extrusionok="f" gradientshapeok="t" o:connecttype="rect"/>'
       '<o:lock v:ext="edit" aspectratio="t"/></v:shapetype>')
T202 = ('<v:shapetype id="_x0000_t202" coordsize="21600,21600" o:spt="202" path="m,l,21600r21600,l21600,xe">'
        '<v:stroke joinstyle="miter"/><v:path gradientshapeok="t" o:connecttype="rect"/></v:shapetype>')
WORD_TYPES = {'75': T75, '202': T202}

WRAP = '<w10:wrap anchorx="page" anchory="page"/>'

def pos(w=144, h=72, x=X0, y=Y0, z=1, extra='', rel='page', hrel=None, vrel=None):
    """A positioned shape's style: its box at (x, y) of rel, w by h points"""
    return (f'position:absolute;margin-left:{x:g}pt;margin-top:{y:g}pt;width:{w:g}pt;height:{h:g}pt;z-index:{z};{extra}'
            f'mso-position-horizontal:absolute;mso-position-horizontal-relative:{hrel or rel};'
            f'mso-position-vertical:absolute;mso-position-vertical-relative:{vrel or rel}')

def abs_style(z=1, extra=''):
    """The style Word gives a v:line, v:polyline or v:curve whose from/to/points are the page's own points"""
    return (f'position:absolute;z-index:{z};{extra}mso-position-horizontal-relative:page;'
            'mso-position-vertical-relative:page')

def txbx(text='Text box', size=40, inset=None, style=None):
    ins = f' inset="{inset}"' if inset is not None else ''
    st = f' style="{style}"' if style else ''
    return (f'<v:textbox{ins}{st}><w:txbxContent><w:p><w:r><w:rPr><w:sz w:val="{size}"/></w:rPr>'
            f'<w:t xml:space="preserve">{text}</w:t></w:r></w:p></w:txbxContent></v:textbox>')

class P:
    """One page: one VML element (or several, raw) in a w:pict, in the page's second paragraph.

    el      the element's name (v:rect, v:shape, ...), or None with raw
    style   its style (pos() by default)
    attrs   its other attributes, as written
    kids    its children, as written
    types   ids of WORD_TYPES (or (id, xml) pairs) its w:pict needs: written once a file before first use, as Word does
    raw     f(n) -> the w:pict's content, for groups and the like
    after   XML after the probe's paragraph (body text, a table)
    inline  the w:pict in the summary line, or (False) the paragraph replaced by after
    object  a w:object in place of w:pict"""
    kind = 'vml'

    def __init__(self, note, el='v:rect', style=None, attrs='', kids='', types=(), raw=None, after='', wrap=WRAP,
                 object=False, what=None, page_xml=None):
        self.__dict__.update(locals())
        del self.__dict__['self']

    def summary(self):
        return self.what or (self.el or 'raw') + ((' ' + self.attrs) if self.attrs else '')

    def element(self, n, style=None):
        st = style or self.style or pos(z=n)
        return (f'<{self.el} id="S{n}" o:spid="_x0000_s{1024 + n}" style="{st}"'
                f'{(" " + self.attrs) if self.attrs else ""}>{self.kids}{self.wrap}</{self.el}>')

    def type_xml(self, typed):
        out = ''
        for t in self.types:
            tid, xml = (t, WORD_TYPES[t]) if isinstance(t, str) else t
            if tid not in typed:
                typed.add(tid)
                out += xml
        return out

    def page(self, n, typed):
        if self.page_xml is not None:
            return self.page_xml(self, n, typed)
        body = self.raw(n) if self.raw else self.element(n)
        tag = 'w:object' if self.object else 'w:pict'
        return f'<w:r><{tag}>{self.type_xml(typed)}{body}</{tag}></w:r>', self.after

BODY = 'Body text the shape is set over and beside, as a page of a document has it. ' * 6

def body():
    return bw.para([bw.Run(BODY, size=11)], jc='left', before=120)

FILL = 'fillcolor="#9DC3E6" strokecolor="#1F4E79" strokeweight="1pt"'

# ----------------------------------------------------------------------------------------------------------- vs10

def line(note, x1, y1, x2, y2, attrs='', kids='', rel=False):
    """A v:line from (x1, y1) to (x2, y2) on the page; rel: Word's other form, margin-left/top and from/to inside it"""
    if rel:
        l, t = min(x1, x2), min(y1, y2)
        st = pos(w=abs(x2 - x1) or 0.01, h=abs(y2 - y1) or 0.01, x=l, y=t).replace('z-index:1;', 'z-index:1;')
        ft = f'from="{x1 - l:g}pt,{y1 - t:g}pt" to="{x2 - l:g}pt,{y2 - t:g}pt"'
    else:
        st, ft = abs_style(), f'from="{x1:g}pt,{y1:g}pt" to="{x2:g}pt,{y2:g}pt"'
    return P(note, 'v:line', style=st, attrs=(ft + ' ' + attrs).strip(), kids=kids,
             what=f'v:line {"(margin form) " if rel else ""}{ft} {attrs}'.strip())

def polyline(note, pts, attrs='', kids='', rel=False):
    if rel:
        xs, ys = pts[0::2], pts[1::2]
        l, t = min(xs), min(ys)
        st = pos(w=max(xs) - l, h=max(ys) - t, x=l, y=t)
        p = ','.join(f'{v - (l if i % 2 == 0 else t):g}pt' for i, v in enumerate(pts))
    else:
        st, p = abs_style(), ','.join(f'{v:g}pt' for v in pts)
    return P(note, 'v:polyline', style=st, attrs=f'points="{p}" {attrs}'.strip(), kids=kids,
             what=f'v:polyline {"(margin form) " if rel else ""}points="{p}" {attrs}'.strip())

def curve(note, f, c1, c2, t, attrs='', kids='', rel=False):
    pts = f + c1 + c2 + t
    if rel:
        xs, ys = pts[0::2], pts[1::2]
        l, tp = min(xs), min(ys)
        st = pos(w=max(xs) - l, h=max(ys) - tp, x=l, y=tp)
        sh = lambda q: f'{q[0] - l:g}pt,{q[1] - tp:g}pt'
    else:
        st, sh = abs_style(), (lambda q: f'{q[0]:g}pt,{q[1]:g}pt')
    a = f'from="{sh(f)}" control1="{sh(c1)}" control2="{sh(c2)}" to="{sh(t)}"'
    return P(note, 'v:curve', style=st, attrs=f'{a} filled="f" {attrs}'.strip(), kids=kids,
             what=f'v:curve {"(margin form) " if rel else ""}{a} {attrs}'.strip())

def fam_presets():
    out = []
    for el in ('v:rect', 'v:oval', 'v:roundrect'):
        for w, h in ((144, 72), (100, 100)):
            out.append(P(f'{el} {w} by {h} pt, filled and stroked', el, style=pos(w, h), attrs=FILL))
    for a in (None, '0', '.1', '.3', '.5', '10923f', '1'):
        out.append(P(f'v:roundrect arcsize {a if a is not None else "absent (VML default .2)"}', 'v:roundrect',
                     style=pos(), attrs=FILL + (f' arcsize="{a}"' if a is not None else '')))
    x1, y1, x2, y2 = X0, Y0, X0 + 144, Y0 + 72
    out += [line('v:line top left to bottom right', x1, y1, x2, y2),
            line('v:line bottom right to top left', x2, y2, x1, y1),
            line('v:line bottom left to top right', x1, y2, x2, y1),
            line('v:line level', x1, y1, x2, y1),
            line('v:line upright', x1, y1, x1, y2),
            line('v:line top left to bottom right, the margin form (margin-left/top, from/to inside)', x1, y1, x2, y2, rel=True),
            line('v:line no from or to (VML defaults 0,0 and 10,10)', x1, y1, x2, y2, attrs='') ]
    out[-1].attrs, out[-1].what = '', 'v:line, no from/to'
    zig = [X0, Y0 + 72, X0 + 36, Y0, X0 + 72, Y0 + 72, X0 + 108, Y0, X0 + 144, Y0 + 72]
    tri = [X0, Y0 + 72, X0 + 72, Y0, X0 + 144, Y0 + 72, X0, Y0 + 72]
    out += [polyline('v:polyline open zigzag, filled="f"', zig, 'filled="f" ' + FILL.split(' ', 1)[1]),
            polyline('v:polyline open zigzag, filled (VML default)', zig, FILL),
            polyline('v:polyline closed triangle, filled', tri, FILL),
            polyline('v:polyline closed triangle, filled="f"', tri, 'filled="f" ' + FILL.split(' ', 1)[1]),
            polyline('v:polyline open zigzag, the margin form', zig, FILL, rel=True),
            polyline('v:polyline crossing itself (a bow tie; the fill rule)',
                     [X0, Y0, X0 + 144, Y0 + 72, X0 + 144, Y0, X0, Y0 + 72, X0, Y0], FILL)]
    for s, e in ((0, 90), (90, 0), (0, 180), (180, 0), (-90, 90), (45, 315), (315, 45), (0, 360)):
        out.append(P(f'v:arc startAngle {s} endAngle {e}, filled="f"', 'v:arc', style=pos(100, 100),
                     attrs=f'startAngle="{s}" endAngle="{e}" filled="f" strokecolor="#1F4E79" strokeweight="1pt"'))
    out.append(P('v:arc 0 to 90, filled (the pie or the chord?)', 'v:arc', style=pos(100, 100),
                 attrs='startAngle="0" endAngle="90" ' + FILL))
    out.append(P('v:arc with no angles (VML defaults -180 and null)', 'v:arc', style=pos(100, 100), attrs=FILL))
    s0, s3 = (X0, Y0 + 72), (X0 + 144, Y0 + 72)
    out += [curve('v:curve an S (controls on either side)', s0, (X0 + 48, Y0 - 36), (X0 + 96, Y0 + 108), s3,
                  'strokecolor="#1F4E79" strokeweight="1pt"'),
            curve('v:curve an arch (both controls above)', s0, (X0 + 36, Y0), (X0 + 108, Y0), s3,
                  'strokecolor="#1F4E79" strokeweight="1pt"'),
            curve('v:curve an arch, the margin form', s0, (X0 + 36, Y0), (X0 + 108, Y0), s3,
                  'strokecolor="#1F4E79" strokeweight="1pt"', rel=True),
            curve('v:curve an arch, filled="t"', s0, (X0 + 36, Y0), (X0 + 108, Y0), s3, FILL)]
    out[-1].attrs = out[-1].attrs.replace('filled="f" ', 'filled="t" ')
    return out

# ----------------------------------------------------------------------------------------------------------- vs11

def own(note, path, attrs='', kids='', w=144, h=72, cs='21600,21600', co=None, typ=None, types=()):
    a = (f' coordsize="{cs}"' if cs else '') + (f' coordorigin="{co}"' if co else '')
    t = f' type="#_x0000_t{typ}"' if typ else ''
    p = f' path="{path}"' if path is not None else ''
    return P(note, 'v:shape', style=pos(w, h), attrs=f'{t.strip()}{a}{p} {FILL} {attrs}'.strip(), kids=kids, types=types,
             what=f'v:shape{t}{a}{p} {attrs}'.strip())

def shapetype(tid, path=None, spt=100, cs='21600,21600', extra='', kids=''):
    p = f' path="{path}"' if path else ''
    c = f' coordsize="{cs}"' if cs else ''
    return (f'_x0000_t{tid}', f'<v:shapetype id="_x0000_t{tid}"{c} o:spt="{spt}"{p}{extra}>{kids}</v:shapetype>')

def fam_paths():
    out = [own('m l x e: a triangle', 'm0,21600l10800,0,21600,21600xe'),
           own('the same triangle not closed (no x): is it filled, and is the last side stroked?', 'm0,21600l10800,0,21600,21600e'),
           own('r (relative lineto)', 'm0,21600r10800,-21600,10800,21600xe'),
           own('t (relative moveto) between two triangles', 'm0,21600l5400,0,10800,21600xt0,0l5400,0r5400,21600,5400,-21600xe'),
           own('c (curveto): a lens', 'm0,10800c5400,0,16200,0,21600,10800c16200,21600,5400,21600,0,10800xe'),
           own('v (relative curveto)', 'm0,10800v5400,-10800,16200,-10800,21600,0,-5400,10800,-16200,10800,-21600,0xe'),
           own('qx then qy: an ellipse from four quarters', 'm10800,qx21600,10800qy10800,21600qx0,10800qy10800,xe'),
           own('qb: a quadratic Bezier through (10800,-10800)', 'm0,21600qb10800,-10800,21600,21600xe'),
           own('qb with two control points (a spline)', 'm0,21600qb5400,0,16200,0,21600,21600xe'),
           own('ae: an angleellipseto, a full ellipse', 'ae10800,10800,10800,10800,0,23592960xe'),
           own('al: an angleellipse with its implied moveto, 90 to 270', 'al10800,10800,10800,10800,5898240,11796480xe'),
           own('at: arcto, from the left point to the right (anticlockwise)', 'at0,0,21600,21600,0,10800,21600,10800xe'),
           own('ar: arc, from the left point to the right (a moveto)', 'ar0,0,21600,21600,0,10800,21600,10800xe'),
           own('wa: clockwisearcto, left to right', 'wa0,0,21600,21600,0,10800,21600,10800xe'),
           own('wr: clockwisearc, left to right', 'wr0,0,21600,21600,0,10800,21600,10800xe'),
           own('two sub-paths, one in the other (a frame: even-odd or nonzero?)',
               'm0,0l21600,0,21600,21600,0,21600xm5400,5400l16200,5400,16200,16200,5400,16200xe'),
           own('two sub-paths, the inner wound the other way', 'm0,0l21600,0,21600,21600,0,21600xm5400,5400l5400,16200,16200,16200,16200,5400xe'),
           own('two sets: the first nf (stroked only), the second ns (filled only)',
               'm0,0l10000,0,10000,21600,0,21600xnfem11600,0l21600,0,21600,21600,11600,21600xnse'),
           own('coordsize 1000,1000', 'm0,1000l500,0,1000,1000xe', cs='1000,1000'),
           own('coordsize 100,50 (not square)', 'm0,50l50,0,100,50xe', cs='100,50'),
           own('coordorigin -500,-500 with coordsize 1000,1000', 'm-500,500l0,-500,500,500xe', cs='1000,1000', co='-500,-500'),
           own('no coordsize (VML default 1000,1000)', 'm0,1000l500,0,1000,1000xe', cs=None),
           own('a path past its coordsize (to 2x the box)', 'm0,21600l21600,-21600,43200,21600xe'),
           own('formulas and adj on the shape: the apex at @0 (adj 5400)', 'm0,21600l@0,0,21600,21600xe',
               attrs='adj="5400"', kids='<v:formulas><v:f eqn="val #0"/></v:formulas>'),
           own('limo="10800,10800" (a limo stretch point) on a triangle', 'm0,21600l10800,0,21600,21600xe',
               attrs='o:spt="100"', kids='<v:path limo="10800,10800"/>', w=288, h=72),
           own('textboxrect on the v:path, with a text box (where the text goes)', 'm0,0l21600,0,21600,21600,0,21600xe',
               kids='<v:path textboxrect="10800,10800,21600,21600"/>' + txbx(), w=144, h=100),
           own('a path with an error (an unknown command "z9") after a triangle', 'm0,21600l10800,0,21600,21600xz9e')]
    tid = 9001
    out.append(own("the shape's own path (a triangle) over its shapetype's (a rectangle)", 'm0,21600l10800,0,21600,21600xe',
                   typ=tid, types=[shapetype(tid, 'm,l21600,r,21600l,21600xe')]))
    out.append(own("the shapetype's path (a triangle), the shape with none", None, typ=9002,
                   types=[shapetype(9002, 'm0,21600l10800,0,21600,21600xe')]))
    out.append(own('a shapetype of only o:spt 5 (no path), the shape with none', None, typ=9003,
                   types=[shapetype(9003, None, spt=5)]))
    out.append(own('neither path nor type (Word draws nothing? CR-083 D6)', None, cs=None))
    out.append(own("adj on the shape over its shapetype's (the apex moved from 10800 to 2700)", None, attrs='adj="2700"',
                   typ=9004, types=[shapetype(9004, 'm0,21600l@0,0,21600,21600xe', extra=' adj="10800"',
                                              kids='<v:formulas><v:f eqn="val #0"/></v:formulas>')]))
    out.append(own('two shapetypes of one id: the first a triangle, the second a rectangle (CR-083: the last)', None,
                   typ=9005, types=[('_x0000_t9005a', shapetype(9005, 'm0,21600l10800,0,21600,21600xe')[1]),
                                    ('_x0000_t9005b', shapetype(9005, 'm,l21600,r,21600l,21600xe')[1])]))
    return out

# ----------------------------------------------------------------------------------------------------------- vs12

BUILTIN = [(1, 'rectangle'), (3, 'ellipse'), (4, 'diamond'), (5, 'isosceles triangle'), (13, 'right arrow'),
           (20, 'line'), (32, 'straight connector'), (34, 'bent connector 3'), (67, 'down arrow'),
           (109, 'flowchart process'), (176, 'flowchart alternate process'), (202, 'text box'), (9999, 'no such type')]

def fam_undefined():
    out = []
    for spt, name in BUILTIN:
        out.append(P(f'type #_x0000_t{spt} ({name}) with no shapetype in the package', 'v:shape', style=pos(),
                     attrs=f'type="#_x0000_t{spt}" {FILL}', what=f'v:shape type="#_x0000_t{spt}", no shapetype'))
    for spt, name in ((4, 'diamond'), (13, 'right arrow')):
        out.append(P(f'type #_x0000_t{spt} ({name}) with o:spt="{spt}" on the shape too, no shapetype', 'v:shape',
                     style=pos(), attrs=f'type="#_x0000_t{spt}" o:spt="{spt}" {FILL}'))
        out.append(P(f'o:spt="{spt}" ({name}) on the shape, no type', 'v:shape', style=pos(),
                     attrs=f'o:spt="{spt}" {FILL}'))
    for spt, name in ((4, 'diamond'), (5, 'isosceles triangle')):
        st = shapetype(spt, None, spt=spt)
        out.append(P(f'type #_x0000_t{spt} ({name}) with a shapetype of only its o:spt (no path)', 'v:shape',
                     style=pos(), attrs=f'type="#_x0000_t{spt}" {FILL}', types=[st]))
    out.append(P('type #_x0000_t5 with no shapetype, adj="5400" (does the built-in take it?)', 'v:shape', style=pos(),
                 attrs=f'type="#_x0000_t5" adj="5400" {FILL}'))
    return out

# ----------------------------------------------------------------------------------------------------------- vs13

def rect(note, attrs='', kids='', el='v:rect', w=144, h=72, what=None, types=()):
    return P(note, el, style=pos(w, h), attrs=attrs, kids=kids, what=what or f'{el} {attrs} {kids}'.strip(), types=types)

STROKE = 'strokecolor="#1F4E79" strokeweight="1pt"'
IMG = 'r:id="rIdImg1" o:title=""'

def fam_fills():
    out = [rect('no fillcolor (VML default white), default stroke'),
           rect('fillcolor="red"', 'fillcolor="red"'),
           rect('fillcolor="#336699"', 'fillcolor="#336699"'),
           rect('fillcolor="#336699 [4]" (a colour and a scheme index)', 'fillcolor="#336699 [4]"'),
           rect('fillcolor="windowText" (a system colour)', 'fillcolor="windowText"'),
           rect('fillcolor="buttonFace"', 'fillcolor="buttonFace"'),
           rect('fillcolor="#369" (three digits)', 'fillcolor="#369"'),
           rect('filled="f" (the stroke alone)', 'filled="f" fillcolor="red"'),
           rect('v:fill opacity .5', 'fillcolor="#336699"', '<v:fill opacity=".5"/>'),
           rect('v:fill opacity 32768f (a fraction of 65536)', 'fillcolor="#336699"', '<v:fill opacity="32768f"/>'),
           rect('v:fill color="red" over fillcolor="blue" (which wins)', 'fillcolor="blue"', '<v:fill color="red"/>'),
           rect('v:fill on="f"', 'fillcolor="red"', '<v:fill on="f"/>')]
    for ang in (0, 45, 90, -135):
        out.append(rect(f'gradient red to blue, angle {ang}', 'fillcolor="red"', f'<v:fill color2="blue" angle="{ang}" type="gradient"/>'))
    for focus in ('50%', '100%', '-50%'):
        out.append(rect(f'gradient red to blue, focus {focus}', 'fillcolor="red"', f'<v:fill color2="blue" focus="{focus}" type="gradient"/>'))
    for method in ('none', 'linear', 'linear sigma', 'any'):
        out.append(rect(f'gradient red to blue, method {method}', 'fillcolor="red"', f'<v:fill color2="blue" method="{method}" type="gradient"/>'))
    out += [rect('gradient with a colours list (red, yellow at 50%, blue)', 'fillcolor="red"',
                 '<v:fill color2="blue" colors="0 red;32768f yellow;1 blue" method="none" type="gradient"/>'),
            rect('gradient opacity .2 to o:opacity2 .8', 'fillcolor="red"',
                 '<v:fill color2="blue" opacity=".2" o:opacity2=".8" type="gradient"/>'),
            rect('gradient with no color2 (VML default white)', 'fillcolor="red"', '<v:fill type="gradient"/>'),
            rect('gradient color2 "fill lighten(51)"', 'fillcolor="red"', '<v:fill color2="fill lighten(51)" type="gradient"/>'),
            rect('gradientRadial, focusposition .5,.5, focussize 0,0', 'fillcolor="red"',
                 '<v:fill color2="blue" focusposition=".5,.5" focussize="0,0" type="gradientRadial"/>'),
            rect('gradientRadial, focusposition 0,0', 'fillcolor="red"',
                 '<v:fill color2="blue" focusposition="0,0" focussize="0,0" type="gradientRadial"/>'),
            rect('gradientRadial, focusposition .5,.5, focussize .5,.5', 'fillcolor="red"',
                 '<v:fill color2="blue" focusposition=".5,.5" focussize=".5,.5" type="gradientRadial"/>'),
            rect('gradientRadial on an oval', 'fillcolor="red"', '<v:fill color2="blue" focusposition=".5,.5" focussize="" type="gradientRadial"/>', el='v:oval'),
            rect('pattern with the picture, red on yellow', 'fillcolor="red"', f'<v:fill {IMG} color2="yellow" type="pattern"/>'),
            rect('tile with the picture', 'fillcolor="red"', f'<v:fill {IMG} type="tile"/>'),
            rect('tile, size 12pt,12pt', 'fillcolor="red"', f'<v:fill {IMG} size="12pt,12pt" type="tile"/>'),
            rect('tile, origin .5,.5', 'fillcolor="red"', f'<v:fill {IMG} origin=".5,.5" type="tile"/>'),
            rect('frame with the picture (stretched?)', 'fillcolor="red"', f'<v:fill {IMG} type="frame"/>'),
            rect('frame, aspect atleast', 'fillcolor="red"', f'<v:fill {IMG} aspect="atLeast" type="frame"/>'),
            rect('frame, aspect atmost', 'fillcolor="red"', f'<v:fill {IMG} aspect="atMost" type="frame"/>'),
            rect('frame on an oval', 'fillcolor="red"', f'<v:fill {IMG} type="frame"/>', el='v:oval')]
    out.append(line('a v:line with fillcolor red, filled="t"', X0, Y0, X0 + 144, Y0 + 72, attrs='filled="t" fillcolor="red"'))
    return out

# ----------------------------------------------------------------------------------------------------------- vs14

def hline(note, attrs='', kids='', y=36):
    return line(note, X0, Y0 + y, X0 + 144, Y0 + y, attrs=attrs, kids=kids)

DASHES = ['solid', 'shortdash', 'shortdot', 'shortdashdot', 'shortdashdotdot', 'dot', 'dash', 'longdash', 'dashdot',
          'longdashdot', 'longdashdotdot']
ARROWS = ['block', 'classic', 'oval', 'diamond', 'open']

def fam_strokes():
    out = []
    for w in ('1pt', '4px', '1mm', '.05in', '.1cm', '1pc', '2', '12700', '100', '99'):
        out.append(rect(f'strokeweight="{w}"' + (' (bare: pixels? points? EMU?)' if w[-1].isdigit() else ''),
                        f'filled="f" strokeweight="{w}"'))
    out += [rect('no strokeweight (VML default .75pt), strokecolor red', 'filled="f" strokecolor="red"'),
            rect('strokecolor "fill darken(118)" over fillcolor red, 4pt', 'fillcolor="red" strokecolor="fill darken(118)" strokeweight="4pt"'),
            rect('strokecolor "#336699 [4]", 4pt', 'filled="f" strokecolor="#336699 [4]" strokeweight="4pt"'),
            rect('stroked="f"', 'fillcolor="red" stroked="f"'),
            rect('v:stroke on="f"', 'fillcolor="red"', '<v:stroke on="f"/>'),
            rect('v:stroke opacity .5, 6pt, over a red fill', 'fillcolor="red" strokeweight="6pt"', '<v:stroke opacity=".5"/>'),
            rect('v:stroke color and weight over the attributes (blue 3pt over red 1pt)', 'filled="f" strokecolor="red" strokeweight="1pt"',
                 '<v:stroke color="blue" weight="3pt"/>')]
    for i, d in enumerate(DASHES):
        out.append(hline(f'dashstyle {d}, 2pt', 'strokeweight="2pt"', f'<v:stroke dashstyle="{d}"/>'))
    out += [hline('dashstyle a custom array "4 2 1 2", 2pt', 'strokeweight="2pt"', '<v:stroke dashstyle="4 2 1 2"/>'),
            hline('dashstyle dash, 2pt, endcap round', 'strokeweight="2pt"', '<v:stroke dashstyle="dash" endcap="round"/>'),
            rect('dashstyle dash on a rectangle, 2pt (where the dashes start)', 'filled="f" strokeweight="2pt"', '<v:stroke dashstyle="dash"/>')]
    for ls in ('single', 'thinThin', 'thinThick', 'thickThin', 'thickBetweenThin'):
        for w in ('1pt', '3pt', '6pt'):
            out.append(rect(f'linestyle {ls}, {w}', f'filled="f" strokeweight="{w}"', f'<v:stroke linestyle="{ls}"/>'))
    tri = [X0, Y0 + 72, X0 + 36, Y0, X0 + 72, Y0 + 72]
    for j in ('round', 'bevel', 'miter'):
        out.append(polyline(f'joinstyle {j}, 6pt, a sharp open polyline', tri, f'filled="f" strokeweight="6pt"',
                            f'<v:stroke joinstyle="{j}"/>'))
    for m in ('1', '8'):
        out.append(polyline(f'joinstyle miter, miterlimit {m}, 6pt', tri, f'filled="f" strokeweight="6pt"',
                            f'<v:stroke joinstyle="miter" miterlimit="{m}"/>'))
    for c in ('flat', 'square', 'round'):
        out.append(hline(f'endcap {c}, 8pt', 'strokeweight="8pt"', f'<v:stroke endcap="{c}"/>'))
    for a in ARROWS:
        out.append(hline(f'endarrow {a}, its default size, 1.5pt', 'strokeweight="1.5pt"', f'<v:stroke endarrow="{a}"/>'))
    for a in ARROWS:
        out.append(hline(f'startarrow {a}, 1.5pt', 'strokeweight="1.5pt"', f'<v:stroke startarrow="{a}"/>'))
    for w in ('narrow', 'medium', 'wide'):
        for ln in ('short', 'medium', 'long'):
            out.append(hline(f'endarrow block, width {w}, length {ln}, 1.5pt', 'strokeweight="1.5pt"',
                             f'<v:stroke endarrow="block" endarrowwidth="{w}" endarrowlength="{ln}"/>'))
    out += [hline('endarrow block at 6pt (the head scales with the weight?)', 'strokeweight="6pt"', '<v:stroke endarrow="block"/>'),
            hline('both ends: startarrow oval, endarrow open, 1.5pt', 'strokeweight="1.5pt"', '<v:stroke startarrow="oval" endarrow="open"/>'),
            hline('endarrow classic on a dashed line, 1.5pt', 'strokeweight="1.5pt"', '<v:stroke dashstyle="dash" endarrow="classic"/>'),
            curve('endarrow block on a v:curve (the head along the tangent)', (X0, Y0 + 72), (X0 + 36, Y0), (X0 + 108, Y0),
                  (X0 + 144, Y0 + 72), 'strokeweight="1.5pt"', '<v:stroke startarrow="diamond" endarrow="block"/>'),
            polyline('endarrow block on an open polyline', [X0, Y0 + 72, X0 + 72, Y0, X0 + 144, Y0 + 72], 'filled="f" strokeweight="1.5pt"',
                     '<v:stroke endarrow="block"/>'),
            rect('endarrow block on a closed rectangle (ignored?)', 'filled="f" strokeweight="1.5pt"', '<v:stroke endarrow="block"/>')]
    return out

# ----------------------------------------------------------------------------------------------------------- vs15

def fam_shadows():
    f = 'fillcolor="#336699" ' + STROKE
    sh = [('on="t"', 'v:shadow on, its defaults'),
          ('on="t" offset="4pt,4pt"', 'offset 4pt,4pt'),
          ('on="t" offset="-3pt,2pt"', 'offset -3pt,2pt'),
          ('on="t" offset="10%,10%"', 'offset as a percentage, 10%,10%'),
          ('on="t" color="red" opacity=".5" offset="4pt,4pt"', 'red at .5'),
          ('on="t" type="double" color="#868686" color2="red" offset="3pt,3pt" offset2="6pt,6pt"', 'double'),
          ('on="t" type="perspective" color="#868686" opacity=".5" offset="0,0" origin="0,.5" matrix=",,,.5,,-4768371582e-16"', 'perspective'),
          ('on="t" type="emboss" color="#868686"', 'emboss'),
          ('on="t" obscured="t" offset="4pt,4pt"', 'obscured'),
          ('color="#868686"', 'no on (off)')]
    out = [rect(f'v:shadow: {note}', f, f'<v:shadow {a}/>') for a, note in sh]
    out += [rect('v:shadow offset 4pt,4pt on an oval', f, '<v:shadow on="t" offset="4pt,4pt"/>', el='v:oval'),
            rect('v:shadow offset 4pt,4pt on an unfilled rectangle (a shadow of the stroke?)', 'filled="f" ' + STROKE,
                 '<v:shadow on="t" offset="4pt,4pt"/>'),
            hline('v:shadow offset 4pt,4pt on a line, 3pt', 'strokeweight="3pt"', '<v:shadow on="t" offset="4pt,4pt"/>'),
            rect('v:shadow offset 4pt,4pt, fill opacity .5', f, '<v:fill opacity=".5"/><v:shadow on="t" offset="4pt,4pt"/>'),
            rect('o:extrusion on (3-D; D9 draws it flat)', f, '<o:extrusion v:ext="view" on="t"/>')]
    return out

# ----------------------------------------------------------------------------------------------------------- vs16

def tb(note, el='v:shape', attrs='', kids='', w=144, h=72, inset=None, types=None):
    t = ['202'] if el == 'v:shape' and types is None else (types or [])
    a = ('type="#_x0000_t202" ' if el == 'v:shape' else '') + attrs
    return P(note, el, style=pos(w, h), attrs=a.strip(), kids=kids + txbx(inset=inset), types=t,
             what=f'{el} {a} with a v:textbox{f" inset={inset}" if inset else ""}'.strip())

def fam_textboxes():
    f = 'fillcolor="#FFFF99" strokecolor="red" strokeweight="2pt"'
    out = [tb('text box (spt 202) at Word\'s defaults: white fill, black .75pt', attrs='filled="t" stroked="t"'),
           tb('text box (spt 202) yellow, red 2pt', attrs=f),
           tb('text box (spt 202) yellow, red 2pt, inset 0,0,0,0', attrs=f, inset='0,0,0,0'),
           tb('text box (spt 202) yellow, red 2pt, inset 18pt,9pt,18pt,9pt', attrs=f, inset='18pt,9pt,18pt,9pt'),
           tb('text box (spt 202) stroked="f"', attrs='fillcolor="#FFFF99" stroked="f"'),
           tb('text box (spt 202) filled="f"', attrs='filled="f" strokecolor="red" strokeweight="2pt"'),
           tb('text box (spt 202) a dashed 2pt stroke', attrs=f, kids='<v:stroke dashstyle="dash"/>'),
           tb('text box (spt 202) strokeweight="2" (bare)', attrs='fillcolor="#FFFF99" strokecolor="red" strokeweight="2"'),
           tb('text box (spt 202) strokeweight="25400" (bare, large: EMU?)', attrs='fillcolor="#FFFF99" strokecolor="red" strokeweight="25400"'),
           tb('text box (spt 202) a gradient fill', attrs=f, kids='<v:fill color2="#9DC3E6" type="gradient"/>'),
           tb('text box in a v:rect', el='v:rect', attrs=f),
           tb('text box in a v:roundrect (arcsize .3)', el='v:roundrect', attrs=f + ' arcsize=".3"'),
           tb('text box in a v:oval', el='v:oval', attrs=f, w=144, h=100),
           tb('text box (spt 202) with w10 borders: a 4pt red top (does Word draw them over the stroke?)', attrs=f,
              kids='<w10:bordertop type="single" width="32"/>'),
           tb('text box (spt 202) with a shadow', attrs=f, kids='<v:shadow on="t" offset="4pt,4pt"/>')]
    pic = '<v:imagedata r:id="rIdImg1" o:title=""/>'
    out += [P('a picture (spt 75), no stroke (Word\'s form)', 'v:shape', style=pos(100, 100), attrs='type="#_x0000_t75"',
              kids=pic, types=['75']),
            P('a picture (spt 75), stroked="t" strokecolor red 3pt (its frame)', 'v:shape', style=pos(100, 100),
              attrs='type="#_x0000_t75" stroked="t" strokecolor="red" strokeweight="3pt"', kids=pic, types=['75']),
            P('a picture (spt 75), strokecolor red only (stroked stays the shapetype\'s "f"?)', 'v:shape', style=pos(100, 100),
              attrs='type="#_x0000_t75" strokecolor="red" strokeweight="3pt"', kids=pic, types=['75']),
            P('a picture (spt 75), v:stroke dashed red 3pt', 'v:shape', style=pos(100, 100),
              attrs='type="#_x0000_t75" stroked="t" strokecolor="red" strokeweight="3pt"',
              kids=pic + '<v:stroke dashstyle="dash"/>', types=['75']),
            P('a picture (spt 75), filled="t" fillcolor yellow (under a picture with no alpha: unseen?)', 'v:shape',
              style=pos(100, 100), attrs='type="#_x0000_t75" filled="t" fillcolor="yellow"', kids=pic, types=['75'])]
    return out

# ----------------------------------------------------------------------------------------------------------- vs17

def hr(note, attrs, h='1.5pt', cell=False, w='0'):
    el = f'<v:rect id="HR{{n}}" style="width:{w};height:{h}" {attrs}/>'
    def page_xml(p, n, typed, el=el):
        pict = f'<w:r><w:pict>{el.format(n=n)}</w:pict></w:r>'
        if not cell:
            return '', bw.para([bw.Run('Text above the rule.', size=11)], jc='left') + f'<w:p>{pict}</w:p>' + \
                bw.para([bw.Run('Text below the rule.', size=11)], jc='left')
        tbl = ('<w:tbl><w:tblPr><w:tblW w:w="4000" w:type="dxa"/><w:tblBorders><w:top w:val="single" w:sz="4"/>'
               '<w:left w:val="single" w:sz="4"/><w:bottom w:val="single" w:sz="4"/><w:right w:val="single" w:sz="4"/>'
               '</w:tblBorders><w:tblLayout w:type="fixed"/></w:tblPr><w:tblGrid><w:gridCol w:w="4000"/></w:tblGrid>'
               '<w:tr><w:tc><w:tcPr><w:tcW w:w="4000" w:type="dxa"/></w:tcPr>'
               f'<w:p><w:r><w:t>Above.</w:t></w:r></w:p><w:p>{pict}</w:p><w:p><w:r><w:t>Below.</w:t></w:r></w:p></w:tc></w:tr></w:tbl>')
        return '', tbl + '<w:p/>'
    return P(note, None, page_xml=page_xml, what=f'v:rect style="width:{w};height:{h}" {attrs}' + (' in a table cell' if cell else ''))

def fam_rules():
    std = 'o:hralign="center" o:hrstd="t" o:hr="t" fillcolor="#a0a0a0" stroked="f"'
    return [hr('Word\'s standard horizontal line (o:hrstd, centred, grey)', std),
            hr('o:hrpct="500" (50%), centred', 'o:hrpct="500" o:hralign="center" o:hr="t" fillcolor="#a0a0a0" stroked="f"'),
            hr('o:hrpct="500", left', 'o:hrpct="500" o:hralign="left" o:hr="t" fillcolor="#a0a0a0" stroked="f"'),
            hr('o:hrpct="500", right', 'o:hrpct="500" o:hralign="right" o:hr="t" fillcolor="#a0a0a0" stroked="f"'),
            hr('o:hrpct="1000" (100%)', 'o:hrpct="1000" o:hralign="center" o:hr="t" fillcolor="#a0a0a0" stroked="f"'),
            hr('o:hrpct="0" (0: the column?)', 'o:hrpct="0" o:hralign="center" o:hr="t" fillcolor="#a0a0a0" stroked="f"'),
            hr('o:hrpct="333", width:200pt given too (which wins)', 'o:hrpct="333" o:hralign="center" o:hr="t" fillcolor="#a0a0a0" stroked="f"', w='200pt'),
            hr('height 4pt, red, o:hrnoshade', 'o:hralign="center" o:hrstd="t" o:hrnoshade="t" o:hr="t" fillcolor="red" stroked="f"', h='4pt'),
            hr('height 4pt, red, shaded (o:hrnoshade absent)', 'o:hralign="center" o:hrstd="t" o:hr="t" fillcolor="red" stroked="f"', h='4pt'),
            hr('height 10pt, o:hrstd="f", no fillcolor', 'o:hralign="center" o:hrstd="f" o:hr="t" stroked="f"', h='10pt'),
            hr('o:hrstd="t" with o:hrnoshade="t" and no fillcolor', 'o:hralign="center" o:hrstd="t" o:hrnoshade="t" o:hr="t" stroked="f"', h='3pt'),
            hr('stroked (no stroked="f"), 4pt', 'o:hralign="center" o:hrstd="t" o:hr="t" fillcolor="#a0a0a0"', h='4pt'),
            hr('in a table cell', std, cell=True),
            hr('width:200pt with no o:hrpct (the style\'s width)', 'o:hralign="center" o:hr="t" fillcolor="#a0a0a0" stroked="f"', w='200pt')]

# ----------------------------------------------------------------------------------------------------------- vs18

def group(note, members, gstyle=None, cs='1000,500', co='0,0', gattrs='', object=False, what=None):
    def raw(n):
        kids = ''.join(m.format(n=n, i=i) for i, m in enumerate(members))
        return (f'<v:group id="G{n}" o:spid="_x0000_s{1024 + n}" style="{gstyle or pos(200, 100, z=n)}" '
                f'coordorigin="{co}" coordsize="{cs}"{(" " + gattrs) if gattrs else ""}>{kids}</v:group>')
    return P(note, None, raw=raw, object=object, what=what or f'v:group coordsize {cs} coordorigin {co} {gattrs}'.strip())

def m(el, l, t, w, h, attrs=FILL, kids='', extra=''):
    return (f'<{el} id="G{{n}}m{{i}}" style="position:absolute;left:{l};top:{t};width:{w};height:{h}{extra}" '
            f'{attrs}>{kids}</{el}>')

def fam_groups():
    out = [group('a group: a rectangle at (100, 100) 400 by 300 and an oval at (500, 100) 400 by 300, in 1000 by 500',
                 [m('v:rect', 100, 100, 400, 300), m('v:oval', 500, 100, 400, 300)]),
           group('coordorigin 1000,1000: the rectangle at (1100, 1100)', [m('v:rect', 1100, 1100, 400, 300)], co='1000,1000'),
           group('coordsize 2000,500 (members stretched across)', [m('v:rect', 100, 100, 800, 300), m('v:oval', 1100, 100, 800, 300)],
                 cs='2000,500'),
           group('a line and a roundrect in a group', [
               '<v:line id="G{n}m{i}" style="position:absolute" from="0,0" to="1000,500" strokeweight="2pt"/>',
               m('v:roundrect', 300, 100, 400, 300, attrs=FILL + ' arcsize=".3"')]),
           group('a child turned 30 in the group', [m('v:rect', 300, 100, 400, 300, extra=';rotation:30')]),
           group('the group turned 30', [m('v:rect', 100, 100, 400, 300), m('v:oval', 500, 100, 400, 300)],
                 gstyle=pos(200, 100, extra='rotation:30;')),
           group('the group flip:x (a triangle path child shows it)', [m('v:shape', 100, 100, 400, 300,
                 attrs=FILL + ' coordsize="21600,21600" path="m0,21600l0,0,21600,21600xe"')],
                 gstyle=pos(200, 100, extra='flip:x;')),
           group('fillcolor on the group, none on the members (inherited?)', [m('v:rect', 100, 100, 400, 300, attrs=''),
                 m('v:oval', 500, 100, 400, 300, attrs='')], gattrs='fillcolor="red"'),
           group('two levels: an inner group (500, 0) 500 by 500 of 100s, a rectangle (10, 10) 80 by 40 in it',
                 [m('v:rect', 100, 100, 300, 300),
                  '<v:group id="G{n}i" style="position:absolute;left:500;top:0;width:500;height:500" coordorigin="0,0" '
                  'coordsize="100,100">' + m('v:rect', 10, 10, 80, 40).replace('m{i}', 'i0') + '</v:group>']),
           group('a group in a w:object', [m('v:rect', 100, 100, 400, 300), m('v:oval', 500, 100, 400, 300)], object=True),
           group('a text box (spt 202) in a group', [m('v:shape', 100, 100, 800, 300,
                 attrs='type="#_x0000_t202" fillcolor="#FFFF99" strokecolor="red" strokeweight="2pt"', kids=txbx(size=24))])]
    out[-1].types = ['202']
    return out

# ----------------------------------------------------------------------------------------------------------- vs19

def fam_placement():
    out = [P('inline (no position): text before and after', 'v:rect', style='width:72pt;height:36pt', attrs=FILL, wrap=''),
           P('an inline v:oval', 'v:oval', style='width:72pt;height:36pt', attrs=FILL, wrap=''),
           P('anchored to the margin at 108, 180 (the page\'s 180, 252)', 'v:rect', style=pos(x=108, y=180, rel='margin'),
             attrs=FILL, wrap='<w10:wrap anchorx="margin" anchory="margin"/>'),
           P('anchored to the column and the paragraph (text) at 36, 20', 'v:rect', style=pos(x=36, y=20, rel='text'),
             attrs=FILL, wrap='<w10:wrap/>'),
           P('behind the body text (z-index negative), silver', 'v:rect', style=pos(y=150, z=-251658240),
             attrs='fillcolor="silver" stroked="f"', after=body()),
           P('in front of the body text, silver', 'v:rect', style=pos(y=150), attrs='fillcolor="silver" stroked="f"',
             after=body()),
           P('wrapped square, body text round it', 'v:rect', style=pos(y=150), attrs=FILL,
             wrap='<w10:wrap type="square" anchorx="page" anchory="page"/>', after=body())]
    for rot in (30, 90):
        out.append(P(f'a rectangle turned {rot}', 'v:rect', style=pos(extra=f'rotation:{rot};'), attrs=FILL))
    tri = 'coordsize="21600,21600" path="m0,21600l0,0,21600,21600xe"'
    for flip in ('x', 'y', 'x y'):
        out.append(P(f'a right triangle flip:{flip}', 'v:shape', style=pos(extra=f'flip:{flip};'), attrs=f'{tri} {FILL}'))
    out += [P('a right triangle turned 30 and flip:x', 'v:shape', style=pos(extra='rotation:30;flip:x;'), attrs=f'{tri} {FILL}'),
            P('an oval turned 45', 'v:oval', style=pos(extra='rotation:45;'), attrs=FILL),
            P('a line turned 30 (rotation on a v:line)', 'v:line', style=abs_style(extra='rotation:30;'),
              attrs=f'from="{X0}pt,{Y0}pt" to="{X0 + 144}pt,{Y0}pt" strokeweight="2pt"')]
    def cell(p, n, typed):
        pict = f'<w:r><w:pict><v:rect id="S{n}" style="{pos(x=10, y=10, w=72, h=36, rel="text")}" {FILL}><w10:wrap/></v:rect></w:pict></w:r>'
        tbl = ('<w:tbl><w:tblPr><w:tblW w:w="5000" w:type="dxa"/><w:tblBorders><w:top w:val="single" w:sz="4"/>'
               '<w:left w:val="single" w:sz="4"/><w:bottom w:val="single" w:sz="4"/><w:right w:val="single" w:sz="4"/>'
               '</w:tblBorders><w:tblLayout w:type="fixed"/></w:tblPr><w:tblGrid><w:gridCol w:w="5000"/></w:tblGrid>'
               '<w:tr><w:trPr><w:trHeight w:val="2400"/></w:trPr><w:tc><w:tcPr><w:tcW w:w="5000" w:type="dxa"/></w:tcPr>'
               f'<w:p>{pict}<w:r><w:t>In a cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl>')
        return '', tbl + '<w:p/>'
    out.append(P('in a table cell, 10 and 10 from the cell (o:allowincell default)', None, page_xml=cell,
                 what='v:rect 72x36pt at (10, 10) relative to text, in a cell'))
    return out

# ----------------------------------------------------------------------------------------------------------- vs20

T201 = shapetype(201, 'm,l,21600r21600,l21600,xe', spt=201,
                 kids='<v:stroke joinstyle="miter"/><v:path shadowok="f" o:extrusionok="f" strokeok="f" fillok="f" '
                      'o:connecttype="rect"/><o:lock v:ext="edit" shapetype="t"/>')

def fam_misc():
    pic = '<v:imagedata r:id="rIdImg1" o:title=""/>'
    return [P('a host control (spt 201) with a picture, no control part', 'v:shape', style=pos(100, 50),
              attrs='type="#_x0000_t201"', kids=pic, types=[T201]),
            P('a host control (spt 201) with no picture', 'v:shape', style=pos(100, 50), attrs='type="#_x0000_t201"',
              types=[T201]),
            P('a host control (spt 201) with no picture, filled and stroked', 'v:shape', style=pos(100, 50),
              attrs=f'type="#_x0000_t201" filled="t" stroked="t" {FILL}', types=[T201]),
            P('o:ink holding no data (an ink shape\'s shell)', 'v:shape', style=pos(100, 50),
              attrs=f'coordsize="21600,21600" path="m0,0l21600,21600e" {FILL}', kids='<o:ink i="" annotation="f"/>')]

# ----------------------------------------------------------------------------------------------------------- vs21

def fam_mode15():
    p = fam_presets()
    f = fam_fills()
    s = fam_strokes()
    pick = [p[0], p[2], p[6], p[13], p[20], f[13], s[1], fam_textboxes()[1]]
    for q in pick:
        q.note += ', in a mode-15 document'
    return pick

# ----------------------------------------------------------------------------------------------------------- vs22

class HeaderShape(bw.Mark):
    """One page and its own section: a VML shape in the section's header, over body text"""

    def __init__(self, note, el, attrs, kids='', style=None, types=()):
        self.note, self.el, self.attrs, self.kids, self.st, self.types = note, el, attrs, kids, style, types

    def summary(self):
        return f'in the header: {self.el} {self.attrs}'

    def header(self, n):
        xmlns = ' '.join(f'xmlns:{k}="{v}"' for k, v in bw.NS.items())
        st = self.st or pos(z=n)
        ty = ''.join(WORD_TYPES[t] for t in self.types)
        shape = (f'<{self.el} id="H{n}" o:spid="_x0000_s{2048 + n}" style="{st}" o:allowincell="f" {self.attrs}>'
                 f'{self.kids}{WRAP}</{self.el}>')
        return f'{fx.DECL}<w:hdr {xmlns} mc:Ignorable="w14"><w:p><w:r><w:pict>{ty}{shape}</w:pict></w:r></w:p></w:hdr>'

    def page(self, n):
        return '', body()

def fam_header():
    return [HeaderShape('a rectangle in the header, positioned on the page', 'v:rect', FILL),
            HeaderShape('an oval in the header, behind the text, silver', 'v:oval', 'fillcolor="silver" stroked="f"',
                        style=pos(y=300, z=-251658240)),
            HeaderShape('a text box (spt 202) in the header', 'v:shape', 'type="#_x0000_t202" fillcolor="#FFFF99" strokecolor="red" strokeweight="2pt"',
                        kids=txbx(), types=['202'])]

# ------------------------------------------------------------------------------------------------------- the sets

FILES = [('vs10-presets', fam_presets, 12),
         ('vs11-paths', fam_paths, 12),
         ('vs12-undefined', fam_undefined, 12),
         ('vs13-fills', fam_fills, 12),
         ('vs14-strokes', fam_strokes, 12),
         ('vs15-shadows', fam_shadows, 12),
         ('vs16-textboxes', fam_textboxes, 12),
         ('vs17-rules', fam_rules, 12),
         ('vs18-groups', fam_groups, 12),
         ('vs19-placement', fam_placement, 12),
         ('vs20-misc', fam_misc, 12),
         ('vs21-mode15', fam_mode15, 15),
         ('vs22-header', fam_header, 12)]

# cr086-phase0 stopped at vs11-paths (2026-11-16): Word's SaveAs opened its own Save As dialog, so one of vs11's probes
# stops Word saving. cr086-phase0b runs vs11 split (vs11-27, the unknown command "z9", alone; the rest in four parts),
# each probe keeping its vs11-NN id, then the 11 files not run, unchanged. A fifth element names the probes a file takes.
def _pick(fam, picks):
    return lambda: [p for i, p in enumerate(fam(), 1) if i in picks]

VS11_PARTS = [('vs11z-paths', [27]), ('vs11a-paths', range(1, 9)), ('vs11b-paths', range(9, 17)),
              ('vs11c-paths', range(17, 27)), ('vs11d-paths', range(28, 34))]

# ------------------------------------------------------------------------------------------- round 2, cr086-phase0d
#
# From the harvest (cr086-phase0a, harvest_shapes.py -> shapetypes-word.xml; Word's PDF of it already draws each type at
# its defaults, 100 by 100 at (180, 252)):
#   vs30  each harvested type as type="#_x0000_tNNN" with no shapetype in the package (D2, type by type: is Word's
#         built-in the harvested definition?), 100 by 100, as the harvest drew it
#   vs31  each harvested type with its shapetype, each adj value moved in turn (as CR-083's wv42)
#   vs32  connectors as Word writes them (AddConnector's saves: 32 straight, 34 elbow and 38 curved, turned 90 and
#         flipped, with adj), and the connector types the harvest has no shapetype for (33, 35 to 37, 39, 40), typeless
#   vs33  open questions of phase0-findings section 7: the default coordsize of a shape's own path against a shapetype's;
#         bare lengths in style and in v:stroke weight
#   vs34a..f  vs11-28 to -33, one a file: which stops Word saving a docx

_HARVEST = os.path.join(HERE, 'shapetypes-word.xml')
HTYPES = {}
if os.path.exists(_HARVEST):
    import re
    HTYPES = {int(m.group(1)): m.group(0) for m in
              re.finditer(r'<v:shapetype\b[^>]*?o:spt="(\d+)".*?</v:shapetype>', open(_HARVEST, encoding='utf-8').read(), re.S)}

def h_attr(xml, name):
    import re
    m = re.search(r'^<v:shapetype\b[^>]*?\s' + re.escape(name) + r'="([^"]*)"', xml)
    return m.group(1) if m else None

def h_handles(xml):
    """{adj index: (lo, hi)} from the shapetype's v:h ranges (bv.handles' rule, on a harvested type)"""
    import re
    out = {}
    for h in re.findall(r'<v:h\b[^>]*>', xml):
        def a(n):
            m = re.search(r'\s' + n + r'="([^"]*)"', h)
            return m.group(1) if m else None
        p = a('position') or ''
        for i, rng in ((0, a('xrange')), (1, a('yrange'))):
            refs = re.findall(r'#(\d)', p.split(',')[i] if ',' in p else p)
            if rng and refs:
                try:
                    lo, hi = (int(float(v)) for v in rng.split(','))
                    out[int(refs[0])] = (lo, hi)
                except ValueError:
                    pass
    return out

H100 = dict(w=100, h=100)

def fam_builtin_each():
    return [P(f'type #_x0000_t{t} (harvested o:spt {t}) with no shapetype in the package', 'v:shape',
              style=pos(**H100), attrs=f'type="#_x0000_t{t}" {FILL}', what=f'v:shape type="#_x0000_t{t}", no shapetype')
            for t in sorted(HTYPES)]

def fam_adj_each():
    out = []
    for t in sorted(HTYPES):
        xml = HTYPES[t]
        adj = h_attr(xml, 'adj')
        if not adj:
            continue
        vals, hs = adj.split(','), h_handles(xml)
        for i, v in enumerate(vals):
            if not v.strip():
                continue
            new = bv.moved(v, hs.get(i))
            a = ','.join([''] * i + [str(new)])
            out.append(P(f'o:spt {t}, adj value {i} moved from {v} to {new}', 'v:shape', style=pos(**H100),
                         attrs=f'type="#_x0000_t{t}" adj="{a}" {FILL}', types=[(f'_x0000_t{t}', xml)]))
    return out

def fam_connectors():
    out = []
    wst = lambda extra='': pos(144, 72, extra=extra)
    for t, kind in ((32, 'straight'), (34, 'elbow'), (38, 'curved')):
        if t not in HTYPES:
            continue
        ty = [(f'_x0000_t{t}', HTYPES[t])]
        out.append(P(f'connector {t} ({kind}), o:connectortype {kind}, its defaults', 'v:shape', style=wst(),
                     attrs=f'type="#_x0000_t{t}" o:connectortype="{kind}" {STROKE}', types=ty))
        if t != 32:
            out.append(P(f'connector {t} ({kind}) as Word\'s AddConnector wrote it: rotation 90, flip x, adj ",19440,-11045"',
                         'v:shape', style=wst('rotation:90;flip:x;'),
                         attrs=f'type="#_x0000_t{t}" o:connectortype="{kind}" adj="{"10800," if t == 38 else ","}19440,-11045" {STROKE}',
                         types=ty))
            out.append(P(f'connector {t} ({kind}), adj 5400', 'v:shape', style=wst(),
                         attrs=f'type="#_x0000_t{t}" o:connectortype="{kind}" adj="5400" {STROKE}', types=ty))
        out.append(P(f'connector {t} ({kind}) with an endarrow', 'v:shape', style=wst(),
                     attrs=f'type="#_x0000_t{t}" o:connectortype="{kind}" {STROKE}', kids='<v:stroke endarrow="block"/>',
                     types=ty))
    for t in (33, 35, 36, 37, 39, 40):
        out.append(P(f'connector type {t}, no shapetype (Word\'s built-in?)', 'v:shape', style=wst(),
                     attrs=f'type="#_x0000_t{t}" {STROKE}', what=f'v:shape type="#_x0000_t{t}", no shapetype'))
    return out

def fam_open():
    tri1000 = 'm0,1000l500,0,1000,1000xe'
    out = [own('no coordsize, own path, no type (vs11-22 again: 1000?)', tri1000, cs=None),
           own('no coordsize on the shape, its own path, a type whose shapetype has coordsize 1000,1000', tri1000, cs=None,
               typ=9101, types=[shapetype(9101, 'm,l21600,r,21600l,21600xe', cs='1000,1000')]),
           own('no coordsize on the shape, its own path, a type whose shapetype has none', tri1000, cs=None,
               typ=9102, types=[shapetype(9102, 'm,l21600,r,21600l,21600xe', cs=None)]),
           own('the shapetype\'s path in 1000s and no coordsize anywhere (CR-083: 21600?)', None, cs=None,
               typ=9103, types=[shapetype(9103, tri1000, cs=None)]),
           own('the shapetype\'s path in 21600s and no coordsize anywhere', None, cs=None,
               typ=9104, types=[shapetype(9104, 'm0,21600l10800,0,21600,21600xe', cs=None)]),
           P('a bare length in style: width:144;height:72 (pixels: 108 by 54?)', 'v:rect',
             style=pos().replace('width:144pt;height:72pt', 'width:144;height:72'), attrs=FILL),
           rect('v:stroke weight="2" (bare)', 'filled="f"', '<v:stroke weight="2"/>'),
           rect('v:stroke weight="25400" (bare)', 'filled="f"', '<v:stroke weight="25400"/>'),
           rect('strokeweight="2pt" with v:stroke weight="2" (bare): which wins', 'filled="f" strokeweight="2pt"', '<v:stroke weight="2"/>'),
           rect('v:shadow on with no color: 808080 or 868686?', 'fillcolor="#336699"', '<v:shadow on="t" offset="4pt,4pt"/>')]
    return out

PHASE0D = [('vs30-builtin', fam_builtin_each, 12), ('vs31-adj', fam_adj_each, 12), ('vs32-connectors', fam_connectors, 12),
           ('vs33-open', fam_open, 12)]
PHASE0D += [(f'vs34{c}-paths', fam_paths, 12, 'vs34', [n]) for c, n in zip('abcdef', range(28, 34))]

# ------------------------------------------------------------------------------------------ phase 3, cr086-phase3a
#
# Two questions phase 3 left (phase0-findings section 11):
#   vs40  a shadow: Word strokes a spt 202 text box's shadow as well as filling it (vs16-15), where a v:rect's it only fills
#         (vs15): is it the text box or the v:shape? Each 144 by 72, 2 pt stroke, shadow offset 4pt,4pt.
#   vs41  a picture's frame in its line (spt 75, stroked): where it is drawn, and whether it takes room in the line. Each
#         page: "Before" [picture 72 by 72] "after." in an 11 pt paragraph, then "Next line." below.

SH = '<v:shadow on="t" offset="4pt,4pt"/>'
F2 = 'fillcolor="#9DC3E6" strokecolor="#1F4E79" strokeweight="2pt"'

def fam_shadows3():
    tb = txbx()
    return [P('v:shape type 1 (built-in rectangle), no text box, with a shadow', 'v:shape', style=pos(),
              attrs=f'type="#_x0000_t1" {F2}', kids=SH, what='v:shape type 1, no text box, shadow'),
            P('v:shape type 202, no text box, with a shadow', 'v:shape', style=pos(), attrs=f'type="#_x0000_t202" {F2}',
              kids=SH, types=['202']),
            P('v:shape with its own rectangle path, no type, no text box, with a shadow', 'v:shape', style=pos(),
              attrs=f'coordsize="21600,21600" path="m0,0l21600,0,21600,21600,0,21600xe" {F2}', kids=SH),
            rect('v:rect, no text box, a 2 pt stroke, with a shadow (vs15-02 at 2 pt)', F2, SH),
            rect('v:rect with a text box, with a shadow', F2, SH + tb),
            rect('v:roundrect with a text box, with a shadow', F2 + ' arcsize=".2"', SH + tb, el='v:roundrect'),
            rect('v:oval, no text box, with a shadow', F2, SH, el='v:oval'),
            P('v:shape type 202 with a text box, with a shadow (vs16-15 again)', 'v:shape', style=pos(),
              attrs=f'type="#_x0000_t202" {F2}', kids=SH + tb, types=['202']),
            P('v:shape type 202 with a text box, filled="f", with a shadow', 'v:shape', style=pos(),
              attrs='type="#_x0000_t202" filled="f" strokecolor="#1F4E79" strokeweight="2pt"', kids=SH + tb, types=['202']),
            P('v:shape type 202 with a text box, stroked="f", with a shadow', 'v:shape', style=pos(),
              attrs='type="#_x0000_t202" fillcolor="#9DC3E6" stroked="f"', kids=SH + tb, types=['202'])]

def inline_pic(note, attrs, kids=''):
    def page_xml(p, n, typed):
        t = '' if '75' in typed else T75
        typed.add('75')
        pict = (f'<w:r><w:pict>{t}<v:shape id="P{n}" o:spid="_x0000_i{1024 + n}" type="#_x0000_t75" '
                f'style="width:72pt;height:72pt" {attrs}><v:imagedata r:id="rIdImg1" o:title=""/>{kids}</v:shape></w:pict></w:r>')
        para = (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>'
                f'<w:r><w:rPr><w:sz w:val="22"/></w:rPr><w:t xml:space="preserve">Before </w:t></w:r>{pict}'
                f'<w:r><w:rPr><w:sz w:val="22"/></w:rPr><w:t xml:space="preserve"> after.</w:t></w:r></w:p>')
        nxt = bw.para([bw.Run('Next line.', size=11)], jc='left')
        return '', para + nxt
    return P(note, None, page_xml=page_xml, what=f'inline v:shape type 75, 72 by 72 pt, {attrs} {kids}'.strip())

def fam_inline_frames():
    red = 'stroked="t" strokecolor="red"'
    return [inline_pic('an inline picture, no stroke (its line, for the others)', ''),
            inline_pic('an inline picture, stroked red 3 pt', red + ' strokeweight="3pt"'),
            inline_pic('an inline picture, stroked red 3 pt, dashed', red + ' strokeweight="3pt"', '<v:stroke dashstyle="dash"/>'),
            inline_pic('an inline picture, stroked red 8 pt (room in the line?)', red + ' strokeweight="8pt"'),
            inline_pic('an inline picture, stroked="t" alone (black 0.75 pt)', 'stroked="t"'),
            inline_pic('an inline picture, stroked red 3 pt, dotted', red + ' strokeweight="3pt"', '<v:stroke dashstyle="1 1"/>')]

def fam_vertical():
    """vs42: text boxes whose text runs down the box (v:textbox layout-flow:vertical): the shape drawn as the box, the
    text turned, as phase 3 draws it in a container turned by its reference-orientation"""
    def vtb(note, el, attrs, kids='', alt=False, w=144, h=72, types=(), extra=''):
        st = 'layout-flow:vertical' + (';mso-layout-flow-alt:bottom-to-top' if alt else '')
        return P(note, el, style=pos(w, h, extra=extra), attrs=attrs, kids=kids + txbx(size=24, style=st), types=types,
                 what=f'{el} {attrs} {kids} with a v:textbox style="{st}"'.strip())
    t202 = 'type="#_x0000_t202" '
    grad = '<v:fill color2="#FFFF99" type="gradient"/>'
    return [vtb('vertical text box (spt 202), filled and stroked 2pt', 'v:shape', t202 + F2, types=['202']),
            vtb('vertical text box, bottom to top', 'v:shape', t202 + F2, alt=True, types=['202']),
            vtb('vertical text box, a gradient fill (its direction shows a turn)', 'v:shape', t202 + F2, grad, types=['202']),
            vtb('vertical text box, a gradient fill, bottom to top', 'v:shape', t202 + F2, grad, alt=True, types=['202']),
            vtb('vertical text box, a dashed stroke', 'v:shape', t202 + F2, '<v:stroke dashstyle="dash"/>', types=['202']),
            vtb('vertical text box in a v:roundrect, 100 by 144 (taller than wide)', 'v:roundrect', F2 + ' arcsize=".3"', w=100, h=144),
            vtb('vertical text box with a shadow', 'v:shape', t202 + F2, SH, types=['202']),
            vtb('vertical text box turned 30 (rotation:30)', 'v:shape', t202 + F2, types=['202'], extra='rotation:30;')]

PHASE3A = [('vs40-shadows', fam_shadows3, 12), ('vs41-inline-frames', fam_inline_frames, 12), ('vs42-vertical', fam_vertical, 12)]

# ------------------------------------------------------------------------------------------ phase 3, cr086-phase3b
#
#   vs43  the line width at which Word strokes a filled shape's shadow (vs15: not at 1 pt; vs40: at 2 pt)
#   vs44  a picture's border as Word 2003 wrote it (w10:bordertop and the like, o:bordertopcolor), in its line and
#         positioned: vs41 found no frame drawn for a stroked picture in its line

def fam_shadow_weights():
    out = [rect(f'v:rect filled, a {wt} pt stroke, with a shadow', f'fillcolor="#9DC3E6" strokecolor="#1F4E79" strokeweight="{wt}pt"', SH)
           for wt in ('0.75', '1', '1.25', '1.5', '1.75', '2.25', '3')]
    out.append(rect('v:oval filled, a 1.5 pt stroke, with a shadow', 'fillcolor="#9DC3E6" strokecolor="#1F4E79" strokeweight="1.5pt"', SH,
                    el='v:oval'))
    return out

BORDERS = ''.join(f'<w10:border{side} type="single" width="24"/>' for side in ('top', 'left', 'bottom', 'right'))
BCOLOURS = ' '.join(f'o:border{side}color="red"' for side in ('top', 'left', 'bottom', 'right'))

def fam_picture_borders():
    out = [inline_pic('an inline picture, Word 2003\'s border: w10:border* single 24 (3 pt?), red', BCOLOURS, BORDERS),
           inline_pic('an inline picture, w10:bordertop alone, red', 'o:bordertopcolor="red"', '<w10:bordertop type="single" width="24"/>'),
           inline_pic('an inline picture, w10:border* single 8, no colour', '', BORDERS.replace('width="24"', 'width="8"')),
           P('a positioned picture, w10:border* single 24, red', 'v:shape', style=pos(100, 100), attrs='type="#_x0000_t75" ' + BCOLOURS,
             kids='<v:imagedata r:id="rIdImg1" o:title=""/>' + BORDERS, types=['75']),
           P('a positioned picture, w10:border* single 24, red, and stroked blue 3 pt', 'v:shape', style=pos(100, 100),
             attrs='type="#_x0000_t75" stroked="t" strokecolor="blue" strokeweight="3pt" ' + BCOLOURS,
             kids='<v:imagedata r:id="rIdImg1" o:title=""/>' + BORDERS, types=['75'])]
    return out

PHASE3B = [('vs43-shadow-weights', fam_shadow_weights, 12), ('vs44-picture-borders', fam_picture_borders, 12)]

SETS = {SET: FILES,
        # the vs11 parts last, so that the 11 others run even if the bridge stops at the first dialog
        'cr086-phase0b': FILES[2:] + [(name, fam_paths, 12, 'vs11', list(picks)) for name, picks in VS11_PARTS],
        'cr086-phase0d': PHASE0D,
        'cr086-phase3a': PHASE3A,
        'cr086-phase3b': PHASE3B}

def main(staging, setname=SET):
    files = SETS[setname]
    manifest = ['set\tfile\tpage\tprobe\tmode\tnote\tsummary\n']
    sums, order, count = [], [], 0
    for name, fam, mode, *sub in files:
        prefix = sub[0] if sub else name.split('-')[0]
        ids = sub[1] if sub else None
        probes = [(f'{prefix}-{(ids[i] if ids else i + 1):02d}', p) for i, p in enumerate(_pick(fam, ids)() if ids else fam())]
        for i, (pid, p) in enumerate(probes, 1):
            summary = p.summary().replace('\n', ' / ').replace('\t', ' ')
            manifest.append(f'{setname}\t{name}\t{i}\t{pid}\t{mode}\t{p.note}\t{summary}\n')
        count += len(probes)
        d = os.path.join(staging, setname, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        bv.package(f, probes, mode)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': TIMEOUT, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {setname}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        print(f'{name}: {len(probes)} probes, mode {mode}')
    tsv = 'probes.tsv' if setname == SET else 'probes-' + setname.split('-')[-1] + '.tsv'
    open(os.path.join(HERE, tsv), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, setname + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, setname + '.order.txt'), 'w', newline='').writelines(order)
    print(setname, len(order), 'files,', count, 'probes')

if __name__ == '__main__':
    main(*sys.argv[1:])
