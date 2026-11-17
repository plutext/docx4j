# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes for Word's page-fit rule for an inline drawing, round 2 (Jason 2026-11-17: "maybe it is rotation which is the
key: word calculates there is room on the page without taking rotation into account?").

Round 1 (build_overflow.py) found Word moving a picture whose stated effect extent (a shadow's, stated as Word would)
doesn't fit. sa20-rotation's input stated 0 on a diagram whose first node is turned 30 degrees: Word placed the diagram
66pt down, below the turned node, and kept it on the page past the foot; on its own save (stated 66pt) it moved it.
Hypothesis: Word tests the fit with the STATED wp:effectExtent, and places the drawing by what it works out itself
(the turn's overhang). These probes separate the two, for SmartArt and for pictures:

- sd01..sd07: Word's sa20 save's diagrams (custAng 0, and custAng 30) with the stated effect extent varied, on pages
  sized to make the fit hinge on it (a 12pt label line, the 650 x 400pt diagram).
- ir01..ir06: a 300pt-wide picture turned 10 degrees (overhang 22.9pt above and below at 420pt tall), or with a shadow,
  or with a stated extent and no effect, on a 544pt page (body 472pt).

usage: build_overflow2.py SA20_WORD_DOCX OUTDIR"""
import math, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
EMU = 12700

def label(text):
    return (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/></w:pPr>'
            f'<w:r><w:t xml:space="preserve">{text}</w:t></w:r></w:p>')

def effect(l=0, t=0, r=0, b=0):
    return f'<wp:effectExtent l="{int(round(l))}" t="{int(round(t))}" r="{int(round(r))}" b="{int(round(b))}"/>'

# ---------------------------------------------------------------- SmartArt, from Word's sa20 save

def smartart(src, out, name, note, which, stated, page_h, with_label=True):
    """which: 0 (custAng 0, the first diagram) or 2 (custAng 30, the third); stated: an effectExtent element, or None for
    Word's own"""
    zin = zipfile.ZipFile(src)
    doc = zin.read('word/document.xml').decode('utf-8')
    ps = re.findall(r'<w:p\b(?:(?!<w:p\b).)*?</w:p>', doc, re.S)
    dg = [p for p in ps if 'dgm:relIds' in p][which]
    if stated is not None:
        dg = re.sub(r'<wp:effectExtent [^/]*/>', stated, dg)
    # the diagram's paragraph single spaced, nothing before or after
    dg = re.sub(r'^<w:p\b([^>]*)>', r'<w:p\1><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>', dg)
    head = doc[:doc.index('<w:body>') + len('<w:body>')]
    sect = (f'<w:sectPr><w:pgSz w:w="14441" w:h="{int(page_h * 20)}"/><w:pgMar w:top="720" w:right="720" w:bottom="720"'
            f' w:left="720" w:header="360" w:footer="360" w:gutter="0"/><w:cols w:space="720"/></w:sectPr>')
    body = (label(f'{name}: {note}') if with_label else '') + dg + label('AFTER the diagram.') + sect
    new = head + body + '</w:body></w:document>'
    path = os.path.join(out, name + '.docx')
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        for item in zin.infolist():
            data = new.encode('utf-8') if item.filename == 'word/document.xml' else zin.read(item.filename)
            z.writestr(item, data)
    print(path)

# ---------------------------------------------------------------- pictures

import build_overflow as b1

def turned(w, h, deg):
    """The overhang each side of a w x h box turned deg degrees: (left/right, top/bottom), points"""
    a = math.radians(deg)
    bw = w * math.cos(a) + h * math.sin(a)
    bh = w * math.sin(a) + h * math.cos(a)
    return (bw - w) / 2, (bh - h) / 2

def picture(w_pt, h_pt, rot=0, shadow=None, stated=(0, 0, 0, 0)):
    cx, cy = int(w_pt * EMU), int(h_pt * EMU)
    eff = '<a:effectLst/>'
    if shadow:
        side, d = shadow
        direction = 16200000 if side == 't' else 5400000
        eff = (f'<a:effectLst><a:outerShdw dist="{int(d * EMU)}" dir="{direction}" algn="ctr" rotWithShape="0">'
               f'<a:srgbClr val="000000"><a:alpha val="50000"/></a:srgbClr></a:outerShdw></a:effectLst>')
    rot_attr = f' rot="{int(rot * 60000)}"' if rot else ''
    l, t, r, b = stated
    drawing = (f'<w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="{cx}" cy="{cy}"/>'
               f'{effect(l * EMU, t * EMU, r * EMU, b * EMU)}<wp:docPr id="1" name="Picture 1"/>'
               f'<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr>'
               f'<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">'
               f'<pic:pic><pic:nvPicPr><pic:cNvPr id="1" name="p.png"/><pic:cNvPicPr/></pic:nvPicPr>'
               f'<pic:blipFill><a:blip r:embed="rIdImg"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>'
               f'<pic:spPr><a:xfrm{rot_attr}><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>'
               f'{eff}</pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing>')
    return (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>'
            f'<w:r>{drawing}</w:r></w:p>')

def main(src, out):
    os.makedirs(out, exist_ok=True)
    w = 14441 / 20  # unused: the diagram's page keeps sa20's width
    # SmartArt: body 440pt (page 512): label 12 + diagram 400 = 412 fits; Word's custAng 30 save states t=66pt
    smartart(src, out, 'sd01-node0-stated0', 'custAng 0, stated 0, body 440: fits (control)', 0, effect(), 512)
    smartart(src, out, 'sd02-node0-stated-top40', 'custAng 0, stated t=40 with nothing there: 452 by the stated', 0, effect(t=40 * EMU), 512)
    smartart(src, out, 'sd03-node0-stated-bottom40', 'custAng 0, stated b=40 with nothing there', 0, effect(b=40 * EMU), 512)
    smartart(src, out, 'sd04-node30-stated0', 'custAng 30, stated 0: the turn overhangs 66pt; 478 if counted', 2, effect(), 512)
    smartart(src, out, 'sd05-node30-stated-word', 'custAng 30, stated as Word writes it (t=66)', 2, None, 512)
    smartart(src, out, 'sd06-node0-extent-too-tall', 'custAng 0, stated 0, body 398: the extent alone does not fit', 0, effect(), 470)
    smartart(src, out, 'sd07-node30-stated0-first', 'custAng 30, stated 0, first on its page', 2, effect(), 512, with_label=False)
    # pictures: body 472 (page 544)
    lr420, tb420 = turned(300, 420, 10)
    lr380, tb380 = turned(300, 380, 10)
    pics = [
        ('ir01-turned-stated0', f'turned 10, 300x420, stated 0: 432 by the stated, {12 + 420 + 2 * tb420:.1f} with its overhang', [picture(300, 420, rot=10)]),
        ('ir02-turned-stated', 'turned 10, 300x420, stated as the overhang', [picture(300, 420, rot=10, stated=(lr420, tb420, lr420, tb420))]),
        ('ir03-shadow-stated0', 'shadow 30 up, 300x440, stated 0: 452 by the stated, 482 with the shadow', [picture(300, 440, shadow=('t', 30))]),
        ('ir04-stated-no-effect', 'no effect, 300x440, stated t=30: 482 by the stated, 452 by what is there', [picture(300, 440, stated=(0, 30, 0, 0))]),
        ('ir05-turned-short-stated0', 'turned 10, 300x380, stated 0: fits either way; where is it placed', [picture(300, 380, rot=10)]),
        ('ir06-turned-short-stated', 'turned 10, 300x380, stated as the overhang: fits; where is it placed', [picture(300, 380, rot=10, stated=(lr380, tb380, lr380, tb380))]),
    ]
    b1.PROBES[:] = [(n, note, blocks, True) for n, note, blocks in pics]
    b1.main(out)

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
