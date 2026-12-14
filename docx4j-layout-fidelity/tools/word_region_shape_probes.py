# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round regionshape: a header's or footer's wrapped shape placed on the PAGE, and where the region's own text and
the body's edge go (Jason, 2026-12-14: "do it", after the bench's 8f36ed144a was reduced: its footers hold a group
placed on the page, wrapped square, and Word for Mac ends the body a line short of the margin).

A4, margins 72, header and footer at 35.4, mode 15: the footer's foot is at 806.5, the body's by the margin at 769.9.
The shape is a filled rectangle from x 72, placed on the page; the footer's and header's paragraphs are Aptos 12,
single (14.65 pt lines), "Footer line n" / "Header line n".

Footer probes (rf..): each page from the second on is a step, as in the round pagebottom: a head line, a spacer (one
exact line) and a one-line test paragraph whose foot is at a stepped place, 0.4 pt a step, in two windows: about
a first guess at the body's foot (the "from" in each test line's label; the guess was wrong, which does not matter)
and about the margin's foot.  The body's foot is read from which test lines and which spacers stay on their head's
page (a spacer which does not fit takes the test line to a page of their own, where it is 20 pt higher).

What Word for Mac answered (2026-12-14), and the rule (WordLayoutFixups.regionBandOnPage): Word lays the footer's
lines down from a top T, a line which meets the shape's band going below it, h(T) their foot less T; T0 is the
margin's foot, T1 = the footer's foot - h(T0), T2 = the footer's foot - h(T1); the body ends at T1 (at the band's top
where the band lies across that) and the footer's lines are where the pass from T2 puts them.
  rf01  square, wide (451 pt), 760 to the footer's foot; one paragraph    body to 755.3; the footer's line at 751.92,
                                                                          above the shape and over the body's foot
  rf02  as rf01, two footer paragraphs                                    body to 740.6; lines at 737.28, 751.92
  rf03  as rf01, wrapTopAndBottom                                         as rf01
  rf04  as rf01, wrapNone (control)                                       body to 769.9; line at 803.04
  rf05  square, wide, 780 to the footer's foot                            body below 761.3 (755.3 by the rule); the
                                                                          line BELOW the shape, at 817.68
  rf06  square, wide, 720 to 750: above the body's foot                   an obstacle in the body: Word moves the
                                                                          body's own lines below it (not the footer's)
  rf07  square, wide, 740 to 790: across the body's foot                  body to 740; line at 801.36, below the shape
  rf08  as rf01 with 9 pt above it (distT)                                body to 751, the band's top; line at 817.68
  rf09  square, narrow (100 pt), 760 to the footer's foot                 as the control (text beside it)
  rf10  square, wide, 760 to the page's foot (841.9)                      body above 741.3; the line off the page
Header probes (rh..): the body is three lines; the first body baseline and the header's are read.  A header's shape
placed on the page is as one placed against its paragraph at that height: the header's lines go below it.
  rh01  square, wide, 35.4 to 65.4; one header paragraph      header line 76.56, body from 116.40
  rh02  as rh01, wrapTopAndBottom                             the same
  rh03  as rh01, wrapNone (control)                           header line 46.56, body from 108.24
  rh04  square, wide, 20 to 70 (from above the header's top)  header line 81.36, body from 120.96
  rh05  square, wide, 55 to 90: below the header's line, across the body's top   header 46.56, body from 126.24
  rh06  as rh01, two header paragraphs                        header 76.56, 91.44; body from 131.04

usage: word_region_shape_probes.py <staging dir>  (writes <staging>/regionshape/<file>/, .sha256, order, regionshape.tsv)
       word_region_shape_probes.py --read <pdf dir> [names]
           per probe: page 1's header or footer baselines; a header probe's body baselines; a footer probe's steps
           summed up - the test lines set on their head's page, those carried to a page's top (the spacer stayed), and
           those carried with their spacer and set on that page - with the nominal feet of each group"""
import hashlib, json, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
import word_page_bottom_probes as PB
from word_tier2_probes import para, t

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'regionshape'
PAGE_H, MARGIN, REGION = 841.9, 72.0, 35.4
FOOT = PAGE_H - REGION                        # the footer's foot
BODY_FOOT = PAGE_H - MARGIN
LINE = 12 * 1.220703125                       # an Aptos 12 single line
SINGLE = '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/>'
NS = ('xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
      'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
      'xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"')
CT_HEADER = 'application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml'


def emu(pt):
    return round(pt * 12700)


def shape(n, top, height, wrap, width=451.3, dist_t=0):
    """A filled rectangle placed on the page: its left at the margin, its top at `top`"""
    w = {'square': '<wp:wrapSquare wrapText="bothSides"/>', 'topAndBottom': '<wp:wrapTopAndBottom/>',
         'none': '<wp:wrapNone/>'}[wrap]
    return (f'<w:r><w:drawing {NS}><wp:anchor distT="{emu(dist_t)}" distB="0" distL="114300" distR="114300" simplePos="0" '
            f'relativeHeight="2516592{n:02d}" behindDoc="0" locked="0" layoutInCell="1" allowOverlap="1">'
            '<wp:simplePos x="0" y="0"/>'
            f'<wp:positionH relativeFrom="page"><wp:posOffset>{emu(MARGIN)}</wp:posOffset></wp:positionH>'
            f'<wp:positionV relativeFrom="page"><wp:posOffset>{emu(top)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{emu(width)}" cy="{emu(height)}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>{w}'
            f'<wp:docPr id="{n}" name="Shape {n}"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData '
            'uri="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"><wps:wsp><wps:cNvSpPr/><wps:spPr>'
            f'<a:xfrm><a:off x="0" y="0"/><a:ext cx="{emu(width)}" cy="{emu(height)}"/></a:xfrm><a:prstGeom prst="rect">'
            '<a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val="FFE699"/></a:solidFill><a:ln w="6350"><a:solidFill>'
            '<a:srgbClr val="7F6000"/></a:solidFill></a:ln></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic>'
            '</wp:anchor></w:drawing></w:r>')


def region(word, shape_run, paragraphs=1):
    """A header's or footer's content: its paragraphs, the first holding the shape"""
    return ''.join(para((shape_run if j == 0 else '') + t(f'{word} line {j + 1}'), SINGLE) for j in range(paragraphs))


def stepped(expected):
    """The body of a footer probe: a step to a page, about the expected foot and (where elsewhere) the margin's"""
    feet = [expected] + ([BODY_FOOT] if abs(BODY_FOOT - expected) > 6.5 else [])
    out, k = [], 0
    for foot in feet:
        for d10 in range(-40, 28, 4):
            k += 1
            d = d10 / 10.0
            spacer = foot + d - MARGIN - PB.HEAD - LINE
            out.append(para(t(f'H{k} d{d:+.1f}'), '<w:pageBreakBefore/>' + PB.exact(PB.HEAD)))
            out.append(para(t(f's{k}', T.sz(12)), PB.exact(spacer)))
            out.append(para(t(f'T{k} L1 {d:+.1f} from {foot:.2f}'), '<w:widowControl w:val="0"/>' + SINGLE))
    return ''.join(out)


BODY3 = ''.join(para(t(f'Body line {j}'), SINGLE) for j in (1, 2, 3))
TO_FOOT = FOOT - 760

# name, footer, header, body, note
FILES = [
    ('rf01-square-760', region('Footer', shape(1, 760, TO_FOOT, 'square')), None, stepped(760 - LINE),
     'footer: square, wide, 760 to the footer foot; one paragraph'),
    ('rf02-square-760-two', region('Footer', shape(2, 760, TO_FOOT, 'square'), 2), None, stepped(760 - 2 * LINE),
     'footer: as rf01, two paragraphs'),
    ('rf03-topbottom-760', region('Footer', shape(3, 760, TO_FOOT, 'topAndBottom')), None, stepped(760 - LINE),
     'footer: as rf01, wrapTopAndBottom'),
    ('rf04-none-760', region('Footer', shape(4, 760, TO_FOOT, 'none')), None, stepped(BODY_FOOT),
     'footer: as rf01, wrapNone (control)'),
    ('rf05-square-780', region('Footer', shape(5, 780, FOOT - 780, 'square')), None, stepped(780 - LINE),
     'footer: square, wide, 780 to the footer foot'),
    ('rf06-square-720-750', region('Footer', shape(6, 720, 30, 'square')), None, stepped(720),
     'footer: square, wide, 720 to 750, above the body foot'),
    ('rf07-square-740-790', region('Footer', shape(7, 740, 50, 'square')), None, stepped(740),
     'footer: square, wide, 740 to 790, across the body foot'),
    ('rf08-square-760-dist', region('Footer', shape(8, 760, TO_FOOT, 'square', dist_t=9)), None, stepped(751 - LINE),
     'footer: as rf01 with 9 pt above the shape'),
    ('rf09-square-760-narrow', region('Footer', shape(9, 760, TO_FOOT, 'square', width=100)), None, stepped(760 - LINE),
     'footer: square, narrow (100 pt), 760 to the footer foot'),
    ('rf10-square-760-pagefoot', region('Footer', shape(10, 760, PAGE_H - 760, 'square')), None, stepped(760 - LINE),
     'footer: square, wide, 760 to the page foot'),
    ('rh01-square-35', None, region('Header', shape(11, REGION, 30, 'square')), BODY3,
     'header: square, wide, 35.4 to 65.4; one paragraph'),
    ('rh02-topbottom-35', None, region('Header', shape(12, REGION, 30, 'topAndBottom')), BODY3,
     'header: as rh01, wrapTopAndBottom'),
    ('rh03-none-35', None, region('Header', shape(13, REGION, 30, 'none')), BODY3, 'header: as rh01, wrapNone (control)'),
    ('rh04-square-20-70', None, region('Header', shape(14, 20, 50, 'square')), BODY3,
     'header: square, wide, 20 to 70'),
    ('rh05-square-55-90', None, region('Header', shape(15, 55, 35, 'square')), BODY3,
     'header: square, wide, 55 to 90, below the header line and across the body top'),
    ('rh06-square-35-two', None, region('Header', shape(16, REGION, 30, 'square'), 2), BODY3,
     'header: as rh01, two paragraphs'),
]


def add_header(path, header_xml):
    """Adds /word/header1.xml to a package word_tier2_probes.package wrote, as the section's default header"""
    with zipfile.ZipFile(path) as z:
        parts = [(i, z.read(i.filename)) for i in z.infolist()]
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 14, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data if isinstance(data, bytes) else data.encode('utf-8'))
        for i, data in parts:
            x = data.decode('utf-8') if i.filename.endswith(('.xml', '.rels')) else data
            if i.filename == '[Content_Types].xml':
                x = x.replace('</Types>', f'<Override PartName="/word/header1.xml" ContentType="{CT_HEADER}"/></Types>')
            elif i.filename == 'word/_rels/document.xml.rels':
                x = x.replace('</Relationships>', f'<Relationship Id="rIdHdr" Type="{T.REL}header" Target="header1.xml"/></Relationships>')
            elif i.filename == 'word/document.xml':
                assert x.count('<w:sectPr>') == 1
                x = x.replace('<w:sectPr>', '<w:sectPr><w:headerReference w:type="default" r:id="rIdHdr"/>')
            entry(i.filename, x)
        entry('word/header1.xml', f'{T.DECL}<w:hdr xmlns:w="{T.W}" xmlns:r="{T.R}">{header_xml}</w:hdr>')


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, footer, header, body_xml, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, body_xml, '', False, False, footer)
        if header is not None:
            add_header(f, header)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{note}\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order), 'files')


def read(pdf_dir, names):
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if names and not any(f.startswith(n) for n in names):
            continue
        lines = PB.pdf_lines(os.path.join(pdf_dir, f))
        heads, tests, region = {}, {}, {}
        for p, y, text in lines:
            m = re.search(r'\bH(\d+) d([+-][0-9.]+)', text)
            if m:
                heads[int(m.group(1))] = p
            m = re.search(r'\bT(\d+) L1 ([+-][0-9.]+) from ([0-9.]+)', text)
            if m:
                tests[int(m.group(1))] = (p, y, float(m.group(3)) + float(m.group(2)))
            if re.search(r'(Footer|Header) line', text):
                region.setdefault(p, []).append(f'{y:.2f}')
        print(f'== {f}: {max(p for p, _, _ in lines)} pages; the region\'s lines on page 1: {region.get(1)}')
        if not heads:
            print('   body: ' + ', '.join(f'{y:.2f}' for p, y, text in lines if p == 1 and 'Body line' in text))
            continue
        on = [tests[k] for k in heads if k in tests and tests[k][0] == heads[k]]
        off = [tests[k] for k in heads if k in tests and tests[k][0] != heads[k]]
        top, low = [c for c in off if c[1] < 200], [c for c in off if c[1] >= 200]
        if on:
            print(f'   set on the head\'s page: nominal feet {min(c[2] for c in on):.2f} .. {max(c[2] for c in on):.2f} '
                  f'(baselines {min(c[1] for c in on):.2f} .. {max(c[1] for c in on):.2f}; {len(on)} steps)')
        if top:
            print(f'   carried to a page\'s top, the spacer staying: nominal feet {min(c[2] for c in top):.2f} .. '
                  f'{max(c[2] for c in top):.2f} (spacers\' {min(c[2] for c in top) - LINE:.2f} .. '
                  f'{max(c[2] for c in top) - LINE:.2f}; {len(top)} steps)')
        if low:
            print(f'   carried with the spacer and set on that page: nominal feet {min(c[2] for c in low):.2f} .. '
                  f'{max(c[2] for c in low):.2f}, there 20 pt higher (baselines {min(c[1] for c in low):.2f} .. '
                  f'{max(c[1] for c in low):.2f}; {len(low)} steps)')
        lost = [k for k in heads if k not in tests]
        if lost:
            print(f'   no test line read for steps {lost}')


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    else:
        build(sys.argv[1])
