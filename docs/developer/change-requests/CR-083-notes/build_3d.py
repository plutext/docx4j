# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-083 phase 6: the round cr083-phase6, what Word does with 3-D WordArt and 3-D body text that phase 0 left open
(phase6-findings.md section 3, as revised by the design's review, section 6). Jason, 2026-11-14: "design Phase 6 (3-D
WordArt) then have fable review the design. you may adopt fable's suggestions then commence implementation".

One probe to a page, its first paragraph naming it (in Word's default face), the second giving its effects, then the
probe. The WordArt is in Word's form (textNoShape, wrap="none", a:spAutoFit, default insets) anchored at 144 pt by
252 pt on the page, with a 0.25 pt grey line so that its box shows, "WordArt" in Aptos 36 pt filled FFC000, unless the
probe says otherwise. **A bevel is on the runs' w14:props3d** (circle 3 pt by 3 pt, warmMatte), with the body's a:sp3d
beside it where the probe is in Word's form, as Word writes it: phase 0 found the body's a:sp3d alone draws nothing
(wa60-09). Body probes are "Body text effect" at 36 pt, then a 14 pt run in a line of plain words, as wb60.

  wa70  the source: the body's a:sp3d and a run's w14:props3d disagreeing; the body's a:sp3d alone from the front; the
        body's camera with no a:sp3d; the "no 3-D" form; a material alone; a contour alone; a w14:scene3d alone; a
        run's rig (harsh from tl; threePt turned); no w14:scene3d on WordArt; a:flatTx with a run's bevel; a "nothing"
        run beside a bevelled one
  wa71  the bevel on glyphs, from the front: widths 1, 3, 6, 12 pt at 3 pt high; heights 1, 6, 12 pt at 3 pt wide;
        sizes 11, 14, 18, 24 pt; the 12 presets at 3 pt on 72 pt bold; a hollow text with a bevel
  wa72  the frame and the camera: isometricLeftDown on a fixed box (top, centre, bottom), unequal insets, two lines,
        perspectiveFront, a rot, perspectiveRelaxed, obliqueTopLeft with depth, the box turned and flipped, the box
        filled, Follow Path and a warp under the camera, a back bevel, the body rig's direction and rot, in a header
  wa73  the paint, the effects, the runs: a gradient, an outline, the outline alone; a shadow from the front and under
        the camera; a glow; a reflection; two colours; two bevels from the front and under the camera; a bevel beside
        none under the camera; a run over two lines; a run with a shadow; a transparent fill; coloured depth; a contour
        under the camera; material clear; a WordArt whose shape (not body) has 3-D
  wb90  body text: the source cases on body runs; a run over two lines; neighbouring runs; a shadow; a contour (room);
        exact spacing; an underline; deep text under a camera; a highlight; gallery style 5 at 11 pt; a numbered
        paragraph's mark; a table cell

The second round, cr083-phase6b (phase6-findings.md section 9, from the review of the first round's reading), what
the first left resting on one probe or unmeasured:

  wa74  the rigs on a flat face: a run's harsh rig alone, with depth, with a bevel, with material none and matte; soft,
        flood, balanced and threePt turned with depth; threePt alone (6251's form); the body's harsh rig front and
        turned; a run's harsh rig under the body's front and turned threePt (which wins); 72 pt bold
  wa75  the outline under 3-D: 1.5, 3 and 6 pt over the fill with a bevel and with depth alone; hollow; under the
        body's camera; a gradient outline on hollow text; with no body scene; 72 pt bold
  wa76  flips and flat text: flipH turned, flipV, both; flipH with a run's bevel and no body scene; flat WordArt
        flipped and flipped turned (controls); flipH from the front with a plain run; a:flatTx alone, with a run's rig
        under the camera, alone with no 3-D, and under a front scene
  wa77  the contour with geometry: with depth from the front and turned, with a bevel from the front and turned, with
        both, with depth and no body scene
  wa78  transparency: a transparent fill with depth from the front and turned, with a bevel turned; material clear
        turned; a gradient with transparent stops; a transparent fill with a shadow; a transparent and an opaque run
        in one picture; with no body scene
  wb91  body text: a harsh rig with depth, a transparent fill, an outline over the fill, a contour with depth, a
        hyperlink's threePt rig alone

The third round, cr083-phase6c (phase6-findings.md section 10.5, from the review of the second round's reading): a rule
each of the second round rests on one probe for, and the open items that need a fit:

  wa79  every light rig alone on a face with no bevel or depth (72 pt bold): the 15 named and the 12 legacy; harsh
        from four directions and turned; three with Word's "no 3-D" props3d; harsh with material metal; harsh and soft
        on white, harsh on blue (to fit harsh's 0.553)
  wa80  flips: flat text flipped down and both ways; the top inset 0 and the bottom 20 pt, flipped down, flat and under
        isometricLeftDown (the half turn's centre); flipped down and turned under the camera; a shadow flipped down,
        flat and under the front scene with unequal insets; Follow Path and textWave1 flipped down; a run's bevel and a
        run's rig alone with no body scene, flipped down and across; a callout flipped across (its text rectangle);
        flipped down with a plain run beside a bevelled one under the front scene
  wa81  the contour with geometry: a coloured extrusion with a contour (the wall between its rims); contours of 1 and 6
        pt with 12 pt of depth turned; under isometricRightUp and isometricTopUp; on a gradient fill; the face's
        contour with a bevel from the front; with a metal material and a harsh rig; on HOH under isometricLeftDown
  wa82  translucent materials: clear with depth alone, front and turned, 6 and 12 pt; clear on blue; translucentPowder
        turned; powder turned (a control)

The fourth round, cr083-phase6d (phase6-findings.md section 12.4), what the third left open:

  wa83  the contour's rings: "HOH" in 72 pt bold, a blue extrusion (its walls apart from its red rings), contours of 1,
        2, 3, 4.5 and 6 pt by depths of 6, 12 and 24 pt under isometricLeftDown (how far a ring reaches along a wall);
        then contours of 1.5, 3, 4.5 and 6 pt over a circle 3 pt bevel, and a 6 pt contour over bevels 1.5 and 6 pt
        wide, from the front (when the contour covers the face)
  wa84  a rig turned: harsh alone on a face with no geometry, lat 30 and 330, lon 30 and 330; harsh with 6 pt of depth,
        lat 30 and 330 (the turn's sign)
  wa85  materials on text, the runs' bevel and depth under isometricLeftDown: powder from the front and turned, plastic,
        softEdge, dkEdge, flat, softmetal, legacyPlastic, legacyMetal; material none with a bevel, front and turned; a
        harsh rig with a props3d of no geometry and no prstMaterial

The fifth round, cr083-phase6e (phase6-findings.md section 13.6), the extrusion's walls alone, no bevel: Word's gold
walls under a camera are lit as less diffuse and more white than docx4j's (+2/+6/+12 on a lit wall), as CR-081 found
of a coloured shape's walls, grey walls fitting:

  wa86  text: "I" in 72 pt bold, 12 pt of depth: fills grey, gold, blue and red under isometricLeftDown, obliqueTopLeft
        and isometricOffAxis1Right; grey and gold matte (no highlight) under the first two; gold with a grey and a blue
        extrusionClr; white
  wa87  a shape: the text box itself, 72 by 72 pt, filled and extruded 12 pt, no line: the same fills and cameras;
        grey and gold matte

usage: build_3d.py <staging dir> [cr083-phase6 | cr083-phase6b | cr083-phase6c | cr083-phase6d | cr083-phase6e]   (writes
the set's probe list beside this script)"""
import hashlib, json, os, re, sys

import build_wordart as bw
import build_body as bb

HERE = os.path.dirname(os.path.abspath(__file__))
fx = bw.fx
EMU = bw.EMU
SET = 'cr083-phase6'
TIMEOUT = 600

# the header part declares every namespace an anchored WordArt needs
bb.HDR = f'{fx.DECL}<w:hdr ' + ' '.join(f'xmlns:{k}="{v}"' for k, v in bw.NS.items()) + ' mc:Ignorable="w14">{}</w:hdr>'

# ------------------------------------------------------------------------------------------------- the 3-D

GOLD = bw.text_fill(bw.solid('FFC000'))

_TOP = re.compile(r'<w14:(\w+)\b[^>]*?(?:/>|>.*?</w14:\1>)', re.S)


def order(xml):
    """a run's w14 effects in EG_RPrTextEffects' order (glow, shadow, reflection, textOutline, textFill, scene3d,
    props3d), as the schema has them"""
    parts = [m.group(0) for m in _TOP.finditer(xml)]
    assert ''.join(parts) == xml, xml
    return ''.join(sorted(parts, key=lambda x: bw.ORDER.index(re.match(r'<w14:(\w+)', x).group(1))))


def p3d(bevel=('circle', 38100, 38100), depth=0, material='warmMatte', contour=0, contour_clr=None, depth_clr=None, back=None):
    """w14:props3d; bevel and back (prst, w, h) or None; lengths in EMU"""
    a = (f' w14:extrusionH="{depth}"' if depth else '') + (f' w14:contourW="{contour}"' if contour else '')
    a += f' w14:prstMaterial="{material}"' if material else ''
    b = f'<w14:bevelT w14:w="{bevel[1]}" w14:h="{bevel[2]}" w14:prst="{bevel[0]}"/>' if bevel else ''
    b += f'<w14:bevelB w14:w="{back[1]}" w14:h="{back[2]}" w14:prst="{back[0]}"/>' if back else ''
    b += f'<w14:extrusionClr>{bw.w14_clr(depth_clr)}</w14:extrusionClr>' if depth_clr else ''
    b += f'<w14:contourClr>{bw.w14_clr(contour_clr)}</w14:contourClr>' if contour_clr else ''
    return f'<w14:props3d{a}>{b}</w14:props3d>' if b else f'<w14:props3d{a}/>'


def w14scene(camera='orthographicFront', rig='threePt', d='t', rev=0, lat=0, lon=0):
    return (f'<w14:scene3d><w14:camera w14:prst="{camera}"/><w14:lightRig w14:rig="{rig}" w14:dir="{d}">'
            f'<w14:rot w14:lat="{lat}" w14:lon="{lon}" w14:rev="{rev}"/></w14:lightRig></w14:scene3d>')


NOTHING = w14scene() + '<w14:props3d w14:extrusionH="0" w14:contourW="0" w14:prstMaterial="none"/>'
BEVEL = p3d()
WORD_BEVEL = p3d(depth=57150)          # Word's Bevel's run: circle 3 pt, 4.5 pt deep


def scene(camera='orthographicFront', rig='threePt', d='t', rot=None, lat=None, lon=None):
    """the body's a:scene3d; rot (lat, lon, rev) degrees on the light rig; lat/lon/... on the camera via its own rot"""
    crot = f'<a:rot lat="{int(lat * 60000)}" lon="{int(lon * 60000)}" rev="0"/>' if lat is not None else ''
    lrot = f'<a:rot lat="{rot[0] * 60000}" lon="{rot[1] * 60000}" rev="{rot[2] * 60000}"/>' if rot else ''
    cam = f'<a:camera prst="{camera}">{crot}</a:camera>' if crot else f'<a:camera prst="{camera}"/>'
    return f'<a:scene3d>{cam}<a:lightRig rig="{rig}" dir="{d}">{lrot}</a:lightRig></a:scene3d>' if lrot else \
        f'<a:scene3d>{cam}<a:lightRig rig="{rig}" dir="{d}"/></a:scene3d>'


def sp3d(prst='circle', w=38100, h=38100, depth=57150):
    b = f' prst="{prst}"' if prst != 'circle' else ''
    return f'<a:sp3d extrusionH="{depth}"><a:bevelT w="{w}" h="{h}"{b}/></a:sp3d>'


FRONT = scene() + sp3d()                 # Word's Bevel's body
ISO = 'isometricLeftDown'

# ------------------------------------------------------------------------------------------------- WordArt pages

_n = [0]


def art(note, runs_fx='', text=('WordArt',), body3d='', warp='textNoShape', size=36, bold=False, fill=GOLD, paras=None,
        box=None, wrap='none', anchor='t', ins=bw.INS, xfrm='', spfill=None, sppr3d='', header=False, geom=None, ln=None):
    """A WordArt page. runs_fx the run's w14 effects after its fill; text its lines (a paragraph each); paras, if given,
    a list of lists of bw.Run, in place of text; box (cx, cy) a fixed box (noAutofit) in place of Word's form; geom a
    preset geometry in place of rect"""
    _n[0] += 1
    if paras is None:
        paras = [[bw.Run(t, size=size, bold=bold, fx=order((fill or '') + runs_fx))] for t in text]
    else:
        for p in paras:
            for r in p:
                r.fx = order(r.fx)
    kw = dict(autofit='spAutoFit', size=bw.WORD_BOX) if box is None else dict(autofit='noAutofit', size=box)
    if ln is not None:
        kw['ln'] = ln
    a = bw.Art(note, paras, warp=warp, wrap=wrap, anchor=anchor, ins=ins, body3d=body3d, **kw)
    g = a.graphic()
    if xfrm:
        g = g.replace('<a:xfrm>', f'<a:xfrm{xfrm}>', 1)
    if geom:
        g = g.replace('<a:prstGeom prst="rect">', f'<a:prstGeom prst="{geom}">', 1)
    if spfill:
        g = g.replace('</a:prstGeom><a:noFill/>', f'</a:prstGeom>{spfill}', 1)
    if sppr3d:
        g = g.replace('</wps:spPr>', f'{sppr3d}</wps:spPr>', 1)
    cx, cy = a.size
    drawing = bb.anchored(g, cx, cy, _n[0])
    xml = ''.join(r.fx for p in paras for r in p) + body3d + sppr3d
    if header:
        page = bb.Page(note, [bb.P([bb.R('The body of a page whose header holds the WordArt.', size=14)])], 'WordArt',
                       header=[drawing])
    else:
        page = bb.Page(note, [drawing], 'WordArt')
    page.summary = lambda x=xml, a=a: (a.summary() + ' | ' + ' '.join(dict.fromkeys(re.findall(r'<(?:w14|a):(\w+)', x))))
    return page


def fam_source():
    return [
        art("the body's a:sp3d circle 3 pt, a run's w14:props3d angle 6 pt", p3d(('angle', 76200, 76200), 57150), body3d=FRONT),
        art("the body's a:sp3d angle 6 pt, a run's w14:props3d circle 3 pt", WORD_BEVEL, body3d=scene() + sp3d('angle', 76200, 76200)),
        art("the body's a:sp3d from the front, no run w14:props3d", body3d=FRONT),
        art("the body's isometricLeftDown with no a:sp3d, a run's bevel", BEVEL, body3d=scene(ISO)),
        art('a run with Word\'s "no 3-D" form (as numbering levels carry it)', NOTHING),
        art("a run's material (metal) alone, no bevel, depth or contour", p3d(None, material='metal')),
        art("a run's contour (3 pt red) alone", p3d(None, contour=38100, contour_clr='FF0000')),
        art("a run's w14:scene3d alone (harsh)", w14scene(rig='harsh')),
        art("a run's bevel with w14:scene3d harsh from tl", w14scene(rig='harsh', d='tl') + BEVEL),
        art("a run's bevel with w14:scene3d threePt turned (rot rev 90)", w14scene(rev=5400000) + BEVEL),
        art("a run's bevel with no w14:scene3d", BEVEL),
        art("a:flatTx with a run's bevel under the body's isometricLeftDown (a:flatTx and a:sp3d are a choice)", WORD_BEVEL,
            body3d=scene(ISO) + '<a:flatTx/>'),
        art('a "no 3-D" run beside a bevelled run', paras=[[bw.Run('Word', fx=GOLD + NOTHING), bw.Run('Art', fx=GOLD + WORD_BEVEL)]],
            body3d=FRONT),
    ]


def fam_bevel():
    out = []
    for w in (1, 3, 6, 12):
        out.append(art(f'circle {w} pt wide, 3 pt high, 36 pt', p3d(('circle', w * EMU, 38100)), body3d=FRONT))
    for h in (1, 6, 12):
        out.append(art(f'circle 3 pt wide, {h} pt high, 36 pt', p3d(('circle', 38100, h * EMU)), body3d=FRONT))
    for size in (11, 14, 18, 24):
        out.append(art(f'circle 3 pt at {size} pt', BEVEL, body3d=FRONT, size=size))
    for prst in ('relaxedInset', 'cross', 'coolSlant', 'angle', 'softRound', 'convex', 'slope', 'divot', 'riblet',
                 'hardEdge', 'artDeco', 'circle'):
        out.append(art(f'{prst} 3 pt on 72 pt bold', p3d((prst, 38100, 38100)), body3d=FRONT, size=72, bold=True))
    hollow = bw.outline(19050, bw.solid('C00000'))
    out.append(art('a hollow text (no fill, a 1.5 pt red outline) with a bevel', hollow + BEVEL, body3d=FRONT, fill=bw.text_fill(bw.NOFILL)))
    return out


def fam_frame():
    fixed = (288 * EMU, 144 * EMU)
    return [
        art('isometricLeftDown, a fixed box 288 by 144 pt, wrap square, anchored top', body3d=scene(ISO), box=fixed, wrap='square'),
        art('the same anchored centre', body3d=scene(ISO), box=fixed, wrap='square', anchor='ctr'),
        art('the same anchored bottom', body3d=scene(ISO), box=fixed, wrap='square', anchor='b'),
        art('isometricLeftDown, insets 0 left and 36 pt right', body3d=scene(ISO), ins=(0, 45720, 457200, 45720)),
        art('isometricLeftDown, insets 0 top and 36 pt bottom', body3d=scene(ISO), ins=(91440, 0, 91440, 457200)),
        art('isometricLeftDown, two lines', body3d=scene(ISO), text=('WordArt', 'Two lines')),
        art('isometricLeftDown, two lines in a fixed box, centred', body3d=scene(ISO), text=('WordArt', 'Two lines'), box=fixed,
            wrap='square', anchor='ctr'),
        art('perspectiveFront with the runs\' bevel and depth', WORD_BEVEL, body3d=scene('perspectiveFront') + sp3d()),
        art('orthographicFront turned by its rot, lon 45 degrees', body3d=scene(lat=0, lon=45)),
        art('perspectiveRelaxed with the runs\' bevel and depth', WORD_BEVEL, body3d=scene('perspectiveRelaxed') + sp3d()),
        art('obliqueTopLeft with 12 pt of depth on the runs', p3d(None, depth=152400), body3d=scene('obliqueTopLeft')),
        art('isometricLeftDown with the runs\' bevel and depth, the box turned 30 degrees', WORD_BEVEL, body3d=scene(ISO) + sp3d(),
            xfrm=' rot="1800000"'),
        art('isometricLeftDown with the runs\' bevel and depth, the box flipped across', WORD_BEVEL, body3d=scene(ISO) + sp3d(),
            xfrm=' flipH="1"'),
        art('isometricLeftDown, the box filled light grey', WORD_BEVEL, body3d=scene(ISO) + sp3d(),
            spfill='<a:solidFill><a:srgbClr val="D9D9D9"/></a:solidFill>'),
        art('Follow Path (textArchUp) under isometricLeftDown with the runs\' bevel', WORD_BEVEL, body3d=scene(ISO) + sp3d(), warp='textArchUp'),
        art('textWave1 under isometricLeftDown with the runs\' bevel', WORD_BEVEL, body3d=scene(ISO) + sp3d(), warp='textWave1'),
        art('a back bevel (circle 6 pt) and 6 pt of depth under isometricLeftDown', p3d(depth=76200, back=('circle', 76200, 76200)),
            body3d=scene(ISO)),
        art('the body\'s light rig from tl, front, the runs\' bevel', WORD_BEVEL, body3d=scene(d='tl') + sp3d()),
        art('the body\'s threePt with rot lat 30, front, the runs\' bevel', WORD_BEVEL, body3d=scene(rot=(30, 0, 0)) + sp3d()),
        art('isometricLeftDown with the runs\' bevel, in a header', WORD_BEVEL, body3d=scene(ISO) + sp3d(), header=True),
    ]


def fam_paint():
    grad = bb.tf(bb.grad(bb.ENDS, 90))
    shadow = bw.shadow(blurRad=0, dist=50800, dir=2700000, alpha=50000)
    two = [[bw.Run('Word', fx=bw.text_fill(bw.solid('C00000')) + WORD_BEVEL), bw.Run('Art', fx=bw.text_fill(bw.solid('0070C0')) + WORD_BEVEL)]]
    bevels = [[bw.Run('Word', fx=GOLD + WORD_BEVEL), bw.Run('Art', fx=GOLD + p3d(('angle', 76200, 76200), 57150))]]
    plain = [[bw.Run('Word', fx=GOLD), bw.Run('Art', fx=GOLD + WORD_BEVEL)]]
    return [
        art('a gradient fill, red to blue down, the runs\' bevel', WORD_BEVEL, body3d=FRONT, fill=grad),
        art('a 1.5 pt red outline over the fill, the runs\' bevel', bw.outline(19050, bw.solid('C00000')) + WORD_BEVEL, body3d=FRONT),
        art('a 1.5 pt red outline alone, the runs\' bevel', bw.outline(19050, bw.solid('C00000')) + WORD_BEVEL, body3d=FRONT,
            fill=bw.text_fill(bw.NOFILL)),
        art('an outer shadow, 4 pt at 45 degrees, unblurred, from the front', shadow + WORD_BEVEL, body3d=FRONT),
        art('the same shadow under isometricLeftDown', shadow + WORD_BEVEL, body3d=scene(ISO) + sp3d()),
        art('a glow of 8 pt, from the front', bw.glow(101600) + WORD_BEVEL, body3d=FRONT),
        art('a reflection, from the front', bw.reflection() + WORD_BEVEL, body3d=FRONT),
        art('two runs of different colours, the same bevel', paras=two, body3d=FRONT),
        art('two runs with different bevels, from the front', paras=bevels, body3d=FRONT),
        art('two runs with different bevels, under isometricLeftDown', paras=bevels, body3d=scene(ISO) + sp3d()),
        art('a run with a bevel beside one without, under isometricLeftDown', paras=plain, body3d=scene(ISO) + sp3d()),
        art('one run over two lines (a fixed box 108 pt wide), the runs\' bevel, no body scene', paras=[[bw.Run('WordArt WordArt', fx=GOLD + BEVEL)]],
            box=(108 * EMU, 144 * EMU), wrap='square'),
        art('a run with a shadow and a bevel, no body scene', shadow + BEVEL),
        art('a fill at 40% transparency, the runs\' bevel', WORD_BEVEL, body3d=FRONT, fill=bw.text_fill(bw.solid('FFC000', 40000))),
        art('12 pt of red depth under isometricLeftDown', p3d(None, depth=152400, depth_clr='C00000'), body3d=scene(ISO)),
        art('a 3 pt red contour under isometricLeftDown', p3d(None, contour=38100, contour_clr='C00000'), body3d=scene(ISO)),
        art('material clear with the runs\' bevel and depth, front', p3d(depth=57150, material='clear'), body3d=FRONT),
        art('the shape (wps:spPr) with isometricLeftDown, its body no 3-D', sppr3d=scene(ISO)),
    ]


# ------------------------------------------------------------------------------------------------- body text

def body(note, effect, size=36, small=True, **kw):
    """wb60's page: the effect on a 36 pt paragraph, then on a 14 pt run in a line of plain words"""
    effect = order(effect)
    paras = [bb.P([bb.R('Body text effect', size=size, fx=effect, **kw)], before=720)]
    if small:
        paras.append(bb.P([bb.R('Plain words before the effect, ', size=14), bb.R('this run has it', size=14, fx=effect, **kw),
                           bb.R(', and plain words after it in the same line.', size=14)], before=480))
    return bb.Page(note, paras, 'Body text effect')


def fam_body():
    shadow = bw.shadow(blurRad=0, dist=50800, dir=2700000, alpha=50000)
    style5 = [s for s in bw.styles_word() if s[0] == 5][0][1]
    out = [
        body('Word\'s "no 3-D" form', GOLD + NOTHING),
        body('a material (metal) alone', GOLD + p3d(None, material='metal')),
        body('a contour (3 pt red) alone', GOLD + p3d(None, contour=38100, contour_clr='FF0000')),
        body('a w14:scene3d alone (harsh)', GOLD + w14scene(rig='harsh')),
        body('a bevel with w14:scene3d harsh from tl', GOLD + w14scene(rig='harsh', d='tl') + BEVEL),
        body('a bevel with w14:scene3d threePt turned (rot rev 90)', GOLD + w14scene(rev=5400000) + BEVEL),
        bb.Page('a bevelled run over two lines', [bb.P([bb.R('Plain words, then ', size=24),
                                                        bb.R(bb.LONG2, size=24, fx=GOLD + BEVEL)], before=480)], 'Plain words'),
        bb.Page('two neighbouring runs with the same bevel, the second bold', [bb.P([bb.R('Body ', size=36, fx=GOLD + BEVEL),
                                                                   bb.R('text', size=36, fx=GOLD + BEVEL, b=True)], before=720)], 'Body'),
        body('a bevel and a shadow', GOLD + shadow + BEVEL),
        body('a contour of 6 pt (its room)', GOLD + p3d(None, contour=76200, contour_clr='C00000')),
        bb.Page('exact line spacing of 12 pt under a 36 pt bevelled run', [
            bb.P([bb.R('A plain line at 12 pt exact.', size=14)], line=240, rule='exact', before=480),
            bb.P([bb.R('Body text effect', size=36, fx=GOLD + BEVEL)], line=240, rule='exact'),
            bb.P([bb.R('A plain line after it.', size=14)], line=240, rule='exact')], 'Body text effect'),
        body('an underlined run with a bevel', GOLD + BEVEL, u='<w:u w:val="single"/>'),
        body('12 pt of depth under isometricOffAxis1Right (the camera ignored?)', GOLD + w14scene('isometricOffAxis1Right')
             + p3d(depth=152400)),
        body('a highlighted run with a bevel', GOLD + BEVEL, highlight='<w:highlight w:val="cyan"/>'),
        bb.numbered('a numbered paragraph whose mark has a bevel (its number)', size=36, mark=GOLD + BEVEL, run_fx=GOLD + BEVEL),
        bb.Page('a bevelled run in a table cell', [bb.table([[bb.P([bb.R('Body text effect', size=24, fx=GOLD + BEVEL)]),
                                                             bb.P([bb.R('plain', size=24)])]]), bb.P([])], 'Body text effect'),
    ]
    if style5:
        out.append(bb.Page('gallery style 5 at 11 pt', [bb.P([bb.R('Plain words, then ', size=11),
                                                              f'<w:r><w:rPr>{re.sub(r"<w:sz(Cs)? w:val=\"72\"/>", lambda m: m.group(0).replace("72", "22"), style5)}</w:rPr>'
                                                              '<w:t xml:space="preserve">gallery style 5 at 11 pt</w:t></w:r>'], before=480)],
                           'Plain words'))
    return out


# ------------------------------------------------------------------------------------------------- the second round

BIG = dict(size=72, bold=True)
DEPTH6 = p3d(None, depth=76200)
GOLD60 = bw.text_fill(bw.solid('FFC000', 40000))
RED = 'C00000'
NONE_FORM = '<w14:props3d w14:extrusionH="0" w14:contourW="0" w14:prstMaterial="none"/>'


def fam_rig():
    harsh = w14scene(rig='harsh')
    return [
        art("a run's w14:scene3d alone (harsh), 72 pt bold", harsh, **BIG),
        art("a run's harsh rig and 6 pt of depth (a flat face with geometry)", harsh + DEPTH6, **BIG),
        art("a run's harsh rig and a circle 3 pt bevel (the face beside the bevel)", harsh + BEVEL, **BIG),
        art("a run's harsh rig with Word's \"no 3-D\" props3d (material none)", harsh + NONE_FORM, **BIG),
        art("a run's harsh rig, 6 pt of depth, material matte", harsh + p3d(None, depth=76200, material='matte'), **BIG),
        art("a run's soft rig and 6 pt of depth", w14scene(rig='soft') + DEPTH6, **BIG),
        art("a run's flood rig and 6 pt of depth", w14scene(rig='flood') + DEPTH6, **BIG),
        art("a run's balanced rig and 6 pt of depth", w14scene(rig='balanced') + DEPTH6, **BIG),
        art("a run's threePt rig turned lat 30 and 6 pt of depth", w14scene(lat=1800000) + DEPTH6, **BIG),
        art("a run's threePt rig alone, no props3d (6251's form)", w14scene(), **BIG),
        art("the body's harsh rig, front, the runs' bevel and no run rig", BEVEL, body3d=scene(rig='harsh') + sp3d(), **BIG),
        art("the body's threePt, front; a run's harsh rig and bevel (which rig lights it)", harsh + BEVEL, body3d=FRONT, **BIG),
        art("the body's isometricLeftDown, threePt; a run's harsh rig and bevel", harsh + BEVEL, body3d=scene(ISO), **BIG),
        art("the body's harsh rig under isometricLeftDown, the runs' bevel", BEVEL, body3d=scene(ISO, rig='harsh'), **BIG),
    ]


def fam_outline():
    out = []
    for w in (19050, 38100, 76200):
        out.append(art(f'a {w / EMU:g} pt red outline over the fill, a circle 3 pt bevel, front', bw.outline(w, bw.solid(RED)) + BEVEL,
                       body3d=FRONT, **BIG))
    for w in (19050, 38100, 76200):
        out.append(art(f'a {w / EMU:g} pt red outline over the fill, 6 pt of depth alone, front', bw.outline(w, bw.solid(RED)) + DEPTH6,
                       body3d=FRONT, **BIG))
    o3 = bw.outline(38100, bw.solid(RED))
    out += [
        art('a 3 pt red outline, no fill, a circle 3 pt bevel, front', o3 + BEVEL, body3d=FRONT, fill=bw.text_fill(bw.NOFILL), **BIG),
        art('a 3 pt red outline over the fill, a bevel, under isometricLeftDown', o3 + BEVEL, body3d=scene(ISO), **BIG),
        art('a 3 pt red outline over the fill, 6 pt of depth, under isometricLeftDown', o3 + DEPTH6, body3d=scene(ISO), **BIG),
        art('a 3 pt gradient outline (red to blue), no fill, a bevel, front',
            bw.outline(38100, bw.grad([(0, RED), (100000, '0070C0')])) + BEVEL, body3d=FRONT, fill=bw.text_fill(bw.NOFILL), **BIG),
        art('a 3 pt red outline over the fill, a bevel, no body scene', o3 + BEVEL, **BIG),
    ]
    return out


def fam_flip():
    plain = [[bw.Run('Word', fx=GOLD), bw.Run('Art', fx=GOLD + WORD_BEVEL)]]
    return [
        art('flipped across and turned 30 degrees, isometricLeftDown, the runs\' bevel', WORD_BEVEL, body3d=scene(ISO) + sp3d(),
            xfrm=' rot="1800000" flipH="1"'),
        art('flipped down, isometricLeftDown, the runs\' bevel', WORD_BEVEL, body3d=scene(ISO) + sp3d(), xfrm=' flipV="1"'),
        art('flipped both ways, isometricLeftDown, the runs\' bevel', WORD_BEVEL, body3d=scene(ISO) + sp3d(), xfrm=' flipH="1" flipV="1"'),
        art('flipped across, a run\'s bevel, no body scene', BEVEL, xfrm=' flipH="1"'),
        art('flipped across, flat WordArt with no 3-D (a control)', xfrm=' flipH="1"'),
        art('flipped across and turned 30 degrees, flat WordArt with no 3-D (a control)', xfrm=' rot="1800000" flipH="1"'),
        art('flipped across, the body\'s front scene, a plain run beside a bevelled one', paras=plain, body3d=FRONT, xfrm=' flipH="1"'),
        art('a:flatTx with no a:scene3d, a run\'s bevel', BEVEL, body3d='<a:flatTx/>'),
        art('a:flatTx under isometricLeftDown, a run\'s harsh rig alone', w14scene(rig='harsh'), body3d=scene(ISO) + '<a:flatTx/>'),
        art('a:flatTx with no a:scene3d and no run 3-D (a control)', body3d='<a:flatTx/>'),
        art('a:flatTx under the body\'s front scene, a run\'s bevel', BEVEL, body3d=scene() + '<a:flatTx/>'),
    ]


def fam_contour():
    deep = p3d(None, depth=152400, contour=38100, contour_clr=RED)
    bev = p3d(contour=38100, contour_clr=RED)
    return [
        art('a 3 pt red contour and 12 pt of depth, front', deep, body3d=FRONT),
        art('a 3 pt red contour and 12 pt of depth, under isometricLeftDown', deep, body3d=scene(ISO)),
        art('a 3 pt red contour and a circle 3 pt bevel, front', bev, body3d=FRONT),
        art('a 3 pt red contour and a circle 3 pt bevel, under isometricLeftDown', bev, body3d=scene(ISO)),
        art('a 6 pt red contour, a bevel and 6 pt of depth, under isometricLeftDown', p3d(depth=76200, contour=76200, contour_clr=RED),
            body3d=scene(ISO)),
        art('a 3 pt red contour and 12 pt of depth, no body scene', deep),
    ]


def fam_alpha():
    shadow = bw.shadow(blurRad=0, dist=50800, dir=2700000, alpha=50000)
    stops = (f'<w14:gradFill><w14:gsLst><w14:gs w14:pos="0">{bw.w14_clr(RED)}</w14:gs><w14:gs w14:pos="100000">'
             f'{bw.w14_clr("0070C0", 60000)}</w14:gs></w14:gsLst><w14:lin w14:ang="5400000" w14:scaled="0"/></w14:gradFill>')
    two = [[bw.Run('Word', fx=GOLD60 + WORD_BEVEL), bw.Run('Art', fx=GOLD + WORD_BEVEL)]]
    return [
        art('a fill at 40% transparency, 6 pt of depth alone, front', DEPTH6, body3d=FRONT, fill=GOLD60),
        art('a fill at 40% transparency, 6 pt of depth alone, under isometricLeftDown', DEPTH6, body3d=scene(ISO), fill=GOLD60),
        art('a fill at 40% transparency, the runs\' bevel and depth, under isometricLeftDown', WORD_BEVEL, body3d=scene(ISO), fill=GOLD60),
        art('material clear, the runs\' bevel and depth, under isometricLeftDown', p3d(depth=57150, material='clear'), body3d=scene(ISO)),
        art('a gradient, red to blue at 60% transparency, the runs\' bevel, front', WORD_BEVEL, body3d=FRONT, fill=bw.text_fill(stops)),
        art('a fill at 40% transparency with a shadow and the runs\' bevel, front', shadow + WORD_BEVEL, body3d=FRONT, fill=GOLD60),
        art('a transparent run beside an opaque one, the runs\' bevel, under isometricLeftDown', paras=two, body3d=scene(ISO)),
        art('a fill at 40% transparency, a run\'s bevel, no body scene', BEVEL, fill=GOLD60),
    ]


def fam_body_b():
    blue = bw.text_fill(bw.solid('0563C1'))
    return [
        body("a run's harsh rig and 6 pt of depth", GOLD + w14scene(rig='harsh') + DEPTH6),
        body('a fill at 40% transparency and a bevel', GOLD60 + BEVEL),
        body('a 3 pt red outline over the fill and a bevel', GOLD + bw.outline(38100, bw.solid(RED)) + BEVEL),
        body('a 3 pt red contour and 12 pt of depth', GOLD + p3d(None, depth=152400, contour=38100, contour_clr=RED)),
        body("a hyperlink's colour with threePt alone (6251's form)", blue + w14scene()),
    ]


# ------------------------------------------------------------------------------------------------- the third round

RIGS_NAMED = ('threePt', 'balanced', 'soft', 'harsh', 'flood', 'contrasting', 'morning', 'sunrise', 'sunset', 'chilly', 'freezing',
              'flat', 'twoPt', 'glow', 'brightRoom')
RIGS_LEGACY = tuple(f'legacy{k}{n}' for k in ('Flat', 'Normal', 'Harsh') for n in range(1, 5))


def fam_flat_rigs():
    out = [art(f"a run's {rig} rig alone, no bevel or depth", w14scene(rig=rig), **BIG) for rig in RIGS_NAMED + RIGS_LEGACY]
    out += [art(f"a run's harsh rig alone from {d}", w14scene(rig='harsh', d=d), **BIG) for d in ('tl', 'l', 'b', 'r')]
    out += [
        art("a run's harsh rig alone turned lat 30", w14scene(rig='harsh', lat=1800000), **BIG),
        art("a run's harsh rig alone turned rev 90", w14scene(rig='harsh', rev=5400000), **BIG),
    ]
    out += [art(f"a run's {rig} rig with Word's \"no 3-D\" props3d (material none)", w14scene(rig=rig) + NONE_FORM, **BIG)
            for rig in ('soft', 'flood', 'contrasting')]
    out += [
        art("a run's harsh rig, material metal, no bevel or depth", w14scene(rig='harsh') + p3d(None, material='metal'), **BIG),
        art("a run's harsh rig alone on a white fill", w14scene(rig='harsh'), fill=bw.text_fill(bw.solid('FFFFFF')), **BIG),
        art("a run's harsh rig alone on a blue fill (0070C0)", w14scene(rig='harsh'), fill=bw.text_fill(bw.solid('0070C0')), **BIG),
        art("a run's soft rig alone on a white fill", w14scene(rig='soft'), fill=bw.text_fill(bw.solid('FFFFFF')), **BIG),
    ]
    return out


def fam_flip_b():
    shadow = bw.shadow(blurRad=0, dist=50800, dir=2700000, alpha=50000)
    low = (91440, 0, 91440, 254000)          # the top inset 0, the bottom 20 pt
    plain = [[bw.Run('Word', fx=GOLD), bw.Run('Art', fx=GOLD + WORD_BEVEL)]]
    return [
        art('flipped down, flat WordArt with no 3-D', xfrm=' flipV="1"'),
        art('flipped both ways, flat WordArt with no 3-D', xfrm=' flipH="1" flipV="1"'),
        art('flipped down and turned 30 degrees, flat WordArt with no 3-D', xfrm=' rot="1800000" flipV="1"'),
        art('flipped down, the top inset 0 and the bottom 20 pt, flat (the half turn\'s centre)', ins=low, xfrm=' flipV="1"'),
        art('the same, not flipped (a control)', ins=low),
        art('flipped down, the top inset 0 and the bottom 20 pt, isometricLeftDown, the runs\' bevel', WORD_BEVEL,
            body3d=scene(ISO) + sp3d(), ins=low, xfrm=' flipV="1"'),
        art('flipped down and turned 30 degrees, isometricLeftDown, the runs\' bevel', WORD_BEVEL, body3d=scene(ISO) + sp3d(),
            xfrm=' rot="1800000" flipV="1"'),
        art('flipped down, an outer shadow 4 pt at 45 degrees, flat', shadow, xfrm=' flipV="1"'),
        art('flipped down, the shadow and the runs\' bevel under the front scene, the top inset 0 and the bottom 20 pt',
            shadow + WORD_BEVEL, body3d=FRONT, ins=low, xfrm=' flipV="1"'),
        art('flipped down, Follow Path (textArchUp), flat', warp='textArchUp', xfrm=' flipV="1"'),
        art('flipped down, textWave1, flat', warp='textWave1', xfrm=' flipV="1"'),
        art('flipped down, a run\'s bevel, no body scene', BEVEL, xfrm=' flipV="1"'),
        art('flipped across, a run\'s harsh rig alone, no body scene', w14scene(rig='harsh'), xfrm=' flipH="1"', **BIG),
        art('flipped down, a run\'s harsh rig alone, no body scene', w14scene(rig='harsh'), xfrm=' flipV="1"', **BIG),
        art('a wedgeRectCallout box (filled light grey) flipped across, flat text (its text rectangle)', geom='wedgeRectCallout',
            spfill='<a:solidFill><a:srgbClr val="D9D9D9"/></a:solidFill>', box=(216 * EMU, 108 * EMU), wrap='square',
            xfrm=' flipH="1"'),
        art('the same callout not flipped (a control)', geom='wedgeRectCallout', spfill='<a:solidFill><a:srgbClr val="D9D9D9"/></a:solidFill>',
            box=(216 * EMU, 108 * EMU), wrap='square'),
        art('flipped down, the front scene, a plain run beside a bevelled one', paras=plain, body3d=FRONT, xfrm=' flipV="1"'),
    ]


def fam_contour_b():
    deep = dict(depth=152400, contour=38100, contour_clr=RED)
    return [
        art('a 3 pt red contour, 12 pt of blue depth (extrusionClr 0070C0), isometricLeftDown', p3d(None, depth_clr='0070C0', **deep),
            body3d=scene(ISO)),
        art('a 1 pt red contour and 12 pt of depth, isometricLeftDown', p3d(None, depth=152400, contour=12700, contour_clr=RED),
            body3d=scene(ISO)),
        art('a 6 pt red contour and 12 pt of depth, isometricLeftDown', p3d(None, depth=152400, contour=76200, contour_clr=RED),
            body3d=scene(ISO)),
        art('a 3 pt red contour and 12 pt of depth, isometricRightUp', p3d(None, **deep), body3d=scene('isometricRightUp')),
        art('a 3 pt red contour and 12 pt of depth, isometricTopUp', p3d(None, **deep), body3d=scene('isometricTopUp')),
        art('a 3 pt red contour and 12 pt of depth on "HOH", isometricLeftDown', p3d(None, **deep), body3d=scene(ISO), text=('HOH',),
            **BIG),
        art('a 3 pt red contour and 12 pt of depth on a gradient fill (gold to blue down), front', p3d(None, **deep), body3d=FRONT,
            fill=bw.text_fill(bw.grad([(0, 'FFC000'), (100000, '0070C0')]))),
        art('a 6 pt red contour, a circle 3 pt bevel and 6 pt of depth, front', p3d(depth=76200, contour=76200, contour_clr=RED),
            body3d=FRONT),
        art('a 1.5 pt red contour and a circle 3 pt bevel, front, 72 pt bold', p3d(contour=19050, contour_clr=RED), body3d=FRONT, **BIG),
        art('a 3 pt red contour and 12 pt of depth, material metal, isometricLeftDown', p3d(None, material='metal', **deep),
            body3d=scene(ISO)),
        art('a 3 pt red contour and 12 pt of depth, the body\'s harsh rig, front', p3d(None, **deep), body3d=scene(rig='harsh')),
    ]


def fam_clear():
    blue = bw.text_fill(bw.solid('0070C0'))
    return [
        art('material clear, 6 pt of depth alone, front', p3d(None, depth=76200, material='clear'), body3d=FRONT, **BIG),
        art('material clear, 6 pt of depth alone, isometricLeftDown', p3d(None, depth=76200, material='clear'), body3d=scene(ISO), **BIG),
        art('material clear, 12 pt of depth alone, isometricLeftDown', p3d(None, depth=152400, material='clear'), body3d=scene(ISO), **BIG),
        art('material clear, 6 pt of depth alone, a blue fill, isometricLeftDown', p3d(None, depth=76200, material='clear'),
            body3d=scene(ISO), fill=blue, **BIG),
        art('material translucentPowder, the runs\' bevel and depth, isometricLeftDown', p3d(depth=57150, material='translucentPowder'),
            body3d=scene(ISO), **BIG),
        art('material powder, the runs\' bevel and depth, isometricLeftDown (a control)', p3d(depth=57150, material='powder'),
            body3d=scene(ISO), **BIG),
        art('material clear, the runs\' bevel and depth, a run with no 3-D beside it, isometricLeftDown',
            paras=[[bw.Run('Word', fx=GOLD), bw.Run('Art', fx=GOLD + p3d(depth=57150, material='clear'))]], body3d=scene(ISO), **BIG),
    ]


# ------------------------------------------------------------------------------------------------- the fourth round

BLUE = '0070C0'


def fam_contour_c():
    out = []
    for depth in (6, 12, 24):
        for w in (1, 2, 3, 4.5, 6):
            out.append(art(f'a {w:g} pt red contour and {depth} pt of blue depth on "HOH", isometricLeftDown',
                           p3d(None, depth=int(depth * EMU), contour=int(w * EMU), contour_clr=RED, depth_clr=BLUE),
                           body3d=scene(ISO), text=('HOH',), **BIG))
    for w in (1.5, 3, 4.5, 6):
        out.append(art(f'a {w:g} pt red contour over a circle 3 pt bevel on "HOH", front', p3d(contour=int(w * EMU), contour_clr=RED),
                       body3d=FRONT, text=('HOH',), **BIG))
    for bw_ in (1.5, 6):
        out.append(art(f'a 6 pt red contour over a circle {bw_:g} pt bevel on "HOH", front',
                       p3d(('circle', int(bw_ * EMU), 38100), contour=76200, contour_clr=RED), body3d=FRONT, text=('HOH',), **BIG))
    return out


def fam_lat():
    return [
        art("a run's harsh rig alone turned lat 30", w14scene(rig='harsh', lat=1800000), **BIG),
        art("a run's harsh rig alone turned lat 330", w14scene(rig='harsh', lat=19800000), **BIG),
        art("a run's harsh rig alone turned lon 30", w14scene(rig='harsh', lon=1800000), **BIG),
        art("a run's harsh rig alone turned lon 330", w14scene(rig='harsh', lon=19800000), **BIG),
        art("a run's harsh rig turned lat 30, 6 pt of depth", w14scene(rig='harsh', lat=1800000) + DEPTH6, **BIG),
        art("a run's harsh rig turned lat 330, 6 pt of depth", w14scene(rig='harsh', lat=19800000) + DEPTH6, **BIG),
    ]


def fam_materials():
    out = [art('material powder, the runs\' bevel and depth, front', p3d(depth=57150, material='powder'), body3d=FRONT, **BIG)]
    for m in ('powder', 'plastic', 'softEdge', 'dkEdge', 'flat', 'softmetal', 'legacyPlastic', 'legacyMetal'):
        out.append(art(f'material {m}, the runs\' bevel and depth, isometricLeftDown', p3d(depth=57150, material=m), body3d=scene(ISO), **BIG))
    out += [
        art('material none, the runs\' bevel and depth, front', p3d(depth=57150, material='none'), body3d=FRONT, **BIG),
        art('material none, the runs\' bevel and depth, isometricLeftDown', p3d(depth=57150, material='none'), body3d=scene(ISO), **BIG),
        art("a run's harsh rig with a props3d of no geometry and no prstMaterial", w14scene(rig='harsh') + p3d(None, material=None), **BIG),
    ]
    return out


# ------------------------------------------------------------------------------------------------- the fifth round

WALL_FILLS = (('grey', '808080'), ('gold', 'FFC000'), ('blue', BLUE), ('red', RED))
WALL_CAMERAS = (ISO, 'obliqueTopLeft', 'isometricOffAxis1Right')
DEPTH12 = 152400


def fam_walls_text():
    out = []
    for cam in WALL_CAMERAS:
        for name, clr in WALL_FILLS:
            out.append(art(f'"I", {name} ({clr}), 12 pt of depth, {cam}', p3d(None, depth=DEPTH12), body3d=scene(cam), text=('I',),
                           fill=bw.text_fill(bw.solid(clr)), **BIG))
    for cam in WALL_CAMERAS[:2]:
        for name, clr in WALL_FILLS[:2]:
            out.append(art(f'"I", {name} ({clr}), 12 pt of depth, material matte, {cam}', p3d(None, depth=DEPTH12, material='matte'),
                           body3d=scene(cam), text=('I',), fill=bw.text_fill(bw.solid(clr)), **BIG))
    for name, clr in (('grey', '808080'), ('blue', BLUE)):
        out.append(art(f'"I", gold, 12 pt of {name} depth (extrusionClr {clr}), {ISO}', p3d(None, depth=DEPTH12, depth_clr=clr),
                       body3d=scene(ISO), text=('I',), **BIG))
    out.append(art(f'"I", white (FFFFFF), 12 pt of depth, {ISO}', p3d(None, depth=DEPTH12), body3d=scene(ISO), text=('I',),
                   fill=bw.text_fill(bw.solid('FFFFFF')), **BIG))
    return out


def wall_shape(note, clr, cam, material=None):
    m = f' prstMaterial="{material}"' if material else ''
    return art(note, text=(' ',), box=(72 * EMU, 72 * EMU), wrap='square', ln='<a:ln><a:noFill/></a:ln>',
               spfill=f'<a:solidFill><a:srgbClr val="{clr}"/></a:solidFill>', sppr3d=scene(cam) + f'<a:sp3d extrusionH="{DEPTH12}"{m}/>')


def fam_walls_shape():
    out = []
    for cam in WALL_CAMERAS:
        for name, clr in WALL_FILLS:
            out.append(wall_shape(f'a 72 pt square shape, {name} ({clr}), 12 pt of depth, {cam}', clr, cam))
    for name, clr in WALL_FILLS[:2]:
        out.append(wall_shape(f'a 72 pt square shape, {name} ({clr}), 12 pt of depth, material matte, {ISO}', clr, ISO, 'matte'))
    return out


FILES_E = [
    ('wa86-3d-walls-text', fam_walls_text, {}),
    ('wa87-3d-walls-shape', fam_walls_shape, {}),
]


FILES_D = [
    ('wa83-3d-contour-c', fam_contour_c, {}),
    ('wa84-3d-lat', fam_lat, {}),
    ('wa85-3d-materials', fam_materials, {}),
]


FILES_C = [
    ('wa79-3d-flat-rigs', fam_flat_rigs, {}),
    ('wa80-3d-flip-b', fam_flip_b, {}),
    ('wa81-3d-contour-b', fam_contour_b, {}),
    ('wa82-3d-clear', fam_clear, {}),
]


FILES_B = [
    ('wa74-3d-rig', fam_rig, {}),
    ('wa75-3d-outline', fam_outline, {}),
    ('wa76-3d-flip', fam_flip, {}),
    ('wa77-3d-contour', fam_contour, {}),
    ('wa78-3d-alpha', fam_alpha, {}),
    ('wb91-body-3d', fam_body_b, {}),
]


FILES = [
    ('wa70-3d-source', fam_source, {}),
    ('wa71-3d-bevel', fam_bevel, {}),
    ('wa72-3d-frame', fam_frame, {}),
    ('wa73-3d-paint', fam_paint, {}),
    ('wb90-body-3d', fam_body, dict(numbering=True)),
]


ROUNDS = {'cr083-phase6': (FILES, 'probes-3d.tsv'), 'cr083-phase6b': (FILES_B, 'probes-3d-b.tsv'),
          'cr083-phase6c': (FILES_C, 'probes-3d-c.tsv'), 'cr083-phase6d': (FILES_D, 'probes-3d-d.tsv'),
          'cr083-phase6e': (FILES_E, 'probes-3d-e.tsv')}


def main(staging, round_name=SET):
    files, tsv = ROUNDS[round_name]
    SET = round_name
    manifest = ['set\tfile\tpage\tprobe\tkind\tmode\tnote\tsummary\ttext\n']
    sums, order, count = [], [], 0
    for name, fam, kw in files:
        prefix = name.split('-')[0]
        probes = [(f'{prefix}-{i + 1:02d}', p) for i, p in enumerate(fam())]
        plain = [x for x in probes if not x[1].header]
        probes = plain + [x for x in probes if x[1].header]          # the headed probes last, as document() needs
        for page, (pid, p) in enumerate(probes, 1):
            manifest.append(f'{SET}\t{name}\t{page}\t{pid}\t{"body" if prefix.startswith("wb") else "wordart"}\t15\t{p.note}\t'
                            f'{p.summary()}\t{p.text()}\n')
        count += len(probes)
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        bb.package(f, probes, **kw)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': TIMEOUT, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
    open(os.path.join(HERE, tsv), 'w', newline='').writelines(manifest)
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    print(SET, len(order), 'files,', count, 'probes')


if __name__ == '__main__':
    main(*sys.argv[1:])
