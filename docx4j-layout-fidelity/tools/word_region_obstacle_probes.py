# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round regionobst: a header's or footer's wrapped shape which lies in the BODY's area - what the body's lines do
about it.  The round regionshape (word_region_shape_probes.py) left one footer probe unbuilt, rf06: a footer's shape
from 720 to 750, wholly above the body's foot (769.9), where both Words set a body line whose foot is at 720.0 and
move one whose foot is at 720.4 to the shape's foot, 750, on every page.  That is an obstacle in the body; this round
asks what kind: which wraps, text beside a narrow one, the distances, a shape placed against its paragraph or the
margin, a header's, and how it compares with the same shape anchored in the body.

A4, margins 72, header and footer at 35.4, mode 15 (ro17: 14).  The body is twenty paragraphs of three lines, Aptos
12, single (14.65pt lines), which run onto a second page, so each probe shows the shape on two pages.  The shape is a
filled rectangle, wide (451.3pt, the column) or narrow (100pt), from 400 to 450 on the page unless the note says
otherwise.

What Word for Mac answered (2026-12-14; Windows staged, not run), body baselines about the band, and the rule
(WordLayoutFixups.regionObstacle): the shape is an obstacle to the body's lines exactly as the same shape anchored in
the body is - a line whose box meets its band is set at the band's foot, or beside it where it is square and narrow.
  ro05  footer's, not wrapped (control)              386.64, 401.28 ..: under it
  ro01  footer's, square, wide                       386.64, then 461.28 (its top at 450)
  ro02, ro04  top and bottom, wide and narrow        as ro01
  ro08  ro01 with 9 pt above and below               386.64, then 470.40
  ro03, ro06, ro07  square, tight, through, narrow   401.28 to 459.84 from x 181 (the shape's right + 9), 474.48 from 72
  ro16  square, narrow, mid-column                   401.28 to 459.84 in two segments, to 241 and from 359
  ro09, ro10, ro19  the same shapes anchored in the body   as ro01, ro03, ro16, to 0.01 pt
  ro11, ro12, ro20  a header's                       as ro01, ro03, ro01
  ro13, ro14, ro15  against its paragraph, the margin   the band at 400 to 450, as ro01
  ro17  mode 14                                      as ro01
  ro18  narrow, across the body's foot               lines to 738.24; the next (it would be beside the shape, where the
                                                     paragraph takes four lines for three) carried with its widow
The region's own line is where it is without the shape in every probe (46.56; 803.04).

The round regionobst2 (CASES2; Word for Mac alone, 2026-12-14; Windows staged, not ordered): what the review of the
renderer's design for these obstacles asked of Word first.  Body baselines, Word for Mac:
  rq01  ro18's shape anchored in the body            as ro18 line for line: lines to 738.24, P15's third carried with
                                                     its widow, and page 2 opens with it at full width (72 to 431.56)
  rq02, rq03  ro18 and rq01, no widow control        P15's third stays, beside the shape (752.88, from x 181.0); its
                                                     fourth ("lazy dog.") opens page 2 from x 72
  rq20, rq21  ro18 and rq01, the body a line lower   P15's second is beside the shape (752.88, x 181.0 to 510.29); its
                                                     third and fourth open page 2 at full width (72 to 503.42)
      so the break is decided on the narrowed lines, a carried line is set at its own page's width, and the footer's
      shape and the body's give the same lines
  rq04, rq05, rq08, rq09  wholly in the left margin (x 10 to 60): square, top and bottom; a header's, the body's
                                                     no effect (386.64, 401.28 ..), top and bottom included
  rq06, rq10  across the column's edge (x 40 to 140), square   401.28 to 459.84 from x 149.0 (140 + 9), 474.48 from 72
  rq07, rq11  the same, top and bottom               386.64, then 461.28, as ro01
  rq12 .. rq15  the body a table of twenty rows (73.68 pt each): a footer's and the body's shape, wide and narrow
                                                     the table's part on a page is set as one block: where it would
                                                     meet the band it starts at the band's foot (its first row's text
                                                     at 461.76, four rows a page; pages 1 to 4 of the footer's, empty
                                                     from the page's top to 450), and where it ends above the band it
                                                     stays (page 5: rows 17 to 20 from 83.76, to 366.7).  The narrow
                                                     shape acts as the wide one: no row is set beside it.  The body's
                                                     shape gives the same page 1
  rq16, rq17  two sections, the second continuous from after P06 or P07 on page 1, each with its own header; the band
              in the first's                         page 1 (Header A): the band acts, on the second section's lines
                                                     too (386.64, then 461.28); page 2 (Header B): none (405.60 to
                                                     449.52 under its place)
  rq18, rq19  the band in the second's               page 1 (Header A): none, the second section's lines run through
                                                     its place (401.28 to 445.20); page 2 (Header B): 390.96, then
                                                     461.28
      so the shapes which act on a page are those of the header the page shows, the header of the section the page
      begins in, and they act on every line of the page

usage: word_region_obstacle_probes.py <staging dir> [regionobst2]
           (writes <staging>/<set>/<file>/, .sha256, order, <set>.tsv; the set is regionobst unless named)
       word_region_obstacle_probes.py --read <pdf dir> [names]
           per probe and page: the body's lines from 340 to 520 (baseline, first and last x, the text's start), and the
           region's lines
       word_region_obstacle_probes.py --lines <pdf dir> <from> <to> [names]
           every line whose baseline is in that range, with its page"""
import hashlib, json, os, re, subprocess, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
import word_region_shape_probes as RS
from word_tier2_probes import para, t

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'regionobst'
PAGE_H, MARGIN, REGION = 841.9, 72.0, 35.4
LINE = 12 * 1.220703125
SINGLE = RS.SINGLE
COL = 451.3
POLY = ('<wp:wrapPolygon edited="0"><wp:start x="0" y="0"/><wp:lineTo x="0" y="21600"/><wp:lineTo x="21600" y="21600"/>'
        '<wp:lineTo x="21600" y="0"/><wp:lineTo x="0" y="0"/></wp:wrapPolygon>')
WRAPS = {'square': '<wp:wrapSquare wrapText="bothSides"/>', 'topAndBottom': '<wp:wrapTopAndBottom/>',
         'none': '<wp:wrapNone/>', 'tight': f'<wp:wrapTight wrapText="bothSides">{POLY}</wp:wrapTight>',
         'through': f'<wp:wrapThrough wrapText="bothSides">{POLY}</wp:wrapThrough>'}


def emu(pt):
    return round(pt * 12700)


def shape(n, wrap, top=400.0, height=50.0, x=MARGIN, width=COL, v_from='page', dist=0):
    """A filled rectangle: its left `x` from the page's, its top `top` from `v_from` (page, paragraph, margin)"""
    return (f'<w:r><w:drawing {RS.NS}><wp:anchor distT="{emu(dist)}" distB="{emu(dist)}" distL="114300" distR="114300" '
            f'simplePos="0" relativeHeight="2516593{n:02d}" behindDoc="0" locked="0" layoutInCell="1" allowOverlap="1">'
            '<wp:simplePos x="0" y="0"/>'
            f'<wp:positionH relativeFrom="page"><wp:posOffset>{emu(x)}</wp:posOffset></wp:positionH>'
            f'<wp:positionV relativeFrom="{v_from}"><wp:posOffset>{emu(top)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{emu(width)}" cy="{emu(height)}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>{WRAPS[wrap]}'
            f'<wp:docPr id="{n}" name="Shape {n}"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData '
            'uri="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"><wps:wsp><wps:cNvSpPr/><wps:spPr>'
            f'<a:xfrm><a:off x="0" y="0"/><a:ext cx="{emu(width)}" cy="{emu(height)}"/></a:xfrm><a:prstGeom prst="rect">'
            '<a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val="FFE699"/></a:solidFill><a:ln w="6350"><a:solidFill>'
            '<a:srgbClr val="7F6000"/></a:solidFill></a:ln></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic>'
            '</wp:anchor></w:drawing></w:r>')


def body(first='', ppr=SINGLE, after=None, lead=False, n=20):
    """Twenty (`n`) paragraphs of three lines; `first` (a shape's run) in the first; `after` = (k, pPr content) puts
    that in paragraph k's pPr after its spacing (a section's end); `lead` puts a paragraph of one line before them"""
    return (para(t('P00 one line.'), ppr) if lead else '') + ''.join(
        para((first if k == 1 else '') + t(f'P{k:02d} {T.LONG} {T.LONG[:60]}'),
             ppr + (after[1] if after and after[0] == k else '')) for k in range(1, n + 1))


def region(word, run):
    return para(run + t(f'{word} line 1'), SINGLE)


F, H, B = 'footer', 'header', 'body'
NARROW = dict(width=100.0)
# name, where the shape is anchored, the shape, mode, note
CASES = [
    ('ro01-f-square', F, shape(1, 'square'), 15, 'footer: square, wide, 400 to 450 on the page'),
    ('ro02-f-topbottom', F, shape(2, 'topAndBottom'), 15, 'footer: as ro01, wrapTopAndBottom'),
    ('ro03-f-square-narrow', F, shape(3, 'square', **NARROW), 15, 'footer: square, narrow (100 pt at the left)'),
    ('ro04-f-topbottom-narrow', F, shape(4, 'topAndBottom', **NARROW), 15, 'footer: wrapTopAndBottom, narrow'),
    ('ro05-f-none', F, shape(5, 'none'), 15, 'footer: as ro01, wrapNone (control)'),
    ('ro06-f-tight-narrow', F, shape(6, 'tight', **NARROW), 15, 'footer: wrapTight, narrow'),
    ('ro07-f-through-narrow', F, shape(7, 'through', **NARROW), 15, 'footer: wrapThrough, narrow'),
    ('ro08-f-square-dist', F, shape(8, 'square', dist=9), 15, 'footer: as ro01 with 9 pt above and below the shape'),
    ('ro09-b-square', B, shape(9, 'square'), 15, 'body: ro01\'s shape anchored in the first body paragraph'),
    ('ro10-b-square-narrow', B, shape(10, 'square', **NARROW), 15, 'body: ro03\'s shape anchored in the first body paragraph'),
    ('ro11-h-square', H, shape(11, 'square'), 15, 'header: square, wide, 400 to 450 on the page'),
    ('ro12-h-square-narrow', H, shape(12, 'square', **NARROW), 15, 'header: square, narrow'),
    ('ro13-f-square-para', F, shape(13, 'square', top=-391.85, v_from='paragraph'), 15,
     'footer: square, wide, 391.85 above its paragraph (400 where the footer\'s line is at 791.85)'),
    ('ro14-h-square-para', H, shape(14, 'square', top=364.6, v_from='paragraph'), 15,
     'header: square, wide, 364.6 below its paragraph (400)'),
    ('ro15-f-square-margin', F, shape(15, 'square', top=328.0, v_from='margin'), 15,
     'footer: square, wide, 328 below the top margin (400)'),
    ('ro16-f-square-mid', F, shape(16, 'square', x=250.0, **NARROW), 15,
     'footer: square, narrow, mid-column (250 to 350): text on both sides'),
    ('ro17-f-square-mode14', F, shape(17, 'square'), 14, 'footer: as ro01, mode 14'),
    ('ro18-f-square-narrow-across', F, shape(18, 'square', top=750.0, height=40.0, **NARROW), 15,
     'footer: square, narrow, 750 to 790: across the body foot'),
    ('ro19-b-square-mid', B, shape(19, 'square', x=250.0, **NARROW), 15,
     'body: ro16\'s shape anchored in the first body paragraph'),
    ('ro20-h-topbottom-narrow', H, shape(20, 'topAndBottom', **NARROW), 15, 'header: wrapTopAndBottom, narrow'),
]


# ---- the round regionobst2 (2026-12-14): the four questions fork CR-093's review put to Word first
SET2 = 'regionobst2'
NOWIDOW = '<w:widowControl w:val="0"/>' + SINGLE
ACROSS = dict(top=750.0, height=40.0, width=100.0)          # ro18's shape
IN_MARGIN = dict(x=10.0, width=50.0)                        # 10 to 60: with its 9 pt, clear of the column (from 72)
STRADDLE = dict(x=40.0, width=100.0)                        # 40 to 140: 68 pt of it in the column


def table_body(first=''):
    """A paragraph (`first`, a shape's run, in it), then a table of twenty rows of two cells, four lines a cell"""
    rows = [[para(t(f'R{r:02d}c{c} {T.LONG}'), SINGLE) for c in (1, 2)] for r in range(1, 21)]
    return para(first + t('Before the table.'), SINGLE) + T.table(rows) + para(t('After the table.'), SINGLE)


def w_plain(where, run, ppr=SINGLE, table=False, lead=False):
    """One section; the shape's run in the footer, the header or the first body paragraph.  The label paragraph
    (T.package's, the probe's note) must stay one line, or the body is a line lower than the notes say"""
    def write(f, pid, note):
        assert len(note) < 85, note
        mk = table_body if table else (lambda first='': body(first, ppr, lead=lead))
        T.package(f, pid, note, mk(run if where == B else ''), '', False, False,
                  region('Footer', run) if where == F else None)
        if where == H:
            RS.add_header(f, region('Header', run))
    return write


def w_sections(band_in, last_of_first):
    """Two sections, the second continuous, each with its own header ("Header A", "Header B"); the square, wide band
    (400 to 450) in `band_in`'s; the first section ends with paragraph `last_of_first`.  Thirty-two paragraphs, so
    that the second page's lines pass the band's place too"""
    def write(f, pid, note):
        assert len(note) < 85, note
        n = int(pid[2:])
        end = f'<w:sectPr><w:headerReference w:type="default" r:id="rIdHdrA"/>{T.SECT_PLAIN}</w:sectPr>'
        T.package(f, pid, note, body(after=(last_of_first, end), n=32), '', False, False, None)
        hdr = {x: region(f'Header {x}', shape(n, 'square') if x == band_in else '') for x in 'AB'}
        with zipfile.ZipFile(f) as z:
            parts = [(i, z.read(i.filename)) for i in z.infolist()]
        with zipfile.ZipFile(f, 'w') as z:
            def entry(name, data):
                i = zipfile.ZipInfo(name, (2026, 12, 14, 0, 0, 0))
                i.compress_type = zipfile.ZIP_DEFLATED
                z.writestr(i, data if isinstance(data, bytes) else data.encode('utf-8'))
            for i, data in parts:
                x = data.decode('utf-8') if i.filename.endswith(('.xml', '.rels')) else data
                if i.filename == '[Content_Types].xml':
                    x = x.replace('</Types>', ''.join(
                        f'<Override PartName="/word/header{k}.xml" ContentType="{RS.CT_HEADER}"/>' for k in 'AB')
                        + '</Types>')
                elif i.filename == 'word/_rels/document.xml.rels':
                    x = x.replace('</Relationships>', ''.join(
                        f'<Relationship Id="rIdHdr{k}" Type="{T.REL}header" Target="header{k}.xml"/>' for k in 'AB')
                        + '</Relationships>')
                elif i.filename == 'word/document.xml':
                    at = x.rindex('<w:sectPr>')
                    x = (x[:at] + '<w:sectPr><w:headerReference w:type="default" r:id="rIdHdrB"/>'
                         '<w:type w:val="continuous"/>' + x[at + len('<w:sectPr>'):])
                entry(i.filename, x)
            for k in 'AB':
                entry(f'word/header{k}.xml', f'{T.DECL}<w:hdr xmlns:w="{T.W}" xmlns:r="{T.R}">{hdr[k]}</w:hdr>')
    return write


# name, writer, note.  P06 ends at 361.0 (two lines of P07 fit above the band); P07 ends at 404.65 without the band
CASES2 = [
    # 1. ro18's break, against the same shape anchored in the body, and without widow control
    ('rq01-b-across', w_plain(B, shape(1, 'square', **ACROSS)),
     'body: ro18\'s shape (square, narrow, 750 to 790) anchored in P01'),
    ('rq02-f-across-nowidow', w_plain(F, shape(2, 'square', **ACROSS), NOWIDOW),
     'footer: ro18, the body\'s paragraphs without widow control'),
    ('rq03-b-across-nowidow', w_plain(B, shape(3, 'square', **ACROSS), NOWIDOW),
     'body: rq01, the body\'s paragraphs without widow control'),
    # 2. a shape outside the column, or partly
    ('rq04-h-square-margin', w_plain(H, shape(4, 'square', **IN_MARGIN)),
     'header: square, 400 to 450, wholly in the left margin (x 10 to 60)'),
    ('rq05-h-topbottom-margin', w_plain(H, shape(5, 'topAndBottom', **IN_MARGIN)), 'header: as rq04, wrapTopAndBottom'),
    ('rq06-h-square-straddle', w_plain(H, shape(6, 'square', **STRADDLE)),
     'header: square, 400 to 450, across the column\'s left edge (x 40 to 140)'),
    ('rq07-h-topbottom-straddle', w_plain(H, shape(7, 'topAndBottom', **STRADDLE)), 'header: as rq06, wrapTopAndBottom'),
    ('rq08-b-square-margin', w_plain(B, shape(8, 'square', **IN_MARGIN)),
     'body: rq04\'s shape anchored in the first body paragraph'),
    ('rq09-b-topbottom-margin', w_plain(B, shape(9, 'topAndBottom', **IN_MARGIN)),
     'body: rq05\'s shape anchored in the first body paragraph'),
    ('rq10-b-square-straddle', w_plain(B, shape(10, 'square', **STRADDLE)),
     'body: rq06\'s shape anchored in the first body paragraph'),
    ('rq11-b-topbottom-straddle', w_plain(B, shape(11, 'topAndBottom', **STRADDLE)),
     'body: rq07\'s shape anchored in the first body paragraph'),
    # 3. a table running across pages as the body
    ('rq12-f-square-table', w_plain(F, shape(12, 'square'), table=True),
     'footer: ro01\'s shape (square, wide) over a two-column table of twenty rows'),
    ('rq13-f-square-narrow-table', w_plain(F, shape(13, 'square', **NARROW), table=True),
     'footer: ro03\'s shape (square, narrow) over the table'),
    ('rq14-b-square-table', w_plain(B, shape(14, 'square'), table=True),
     'body: rq12\'s shape anchored in the paragraph before the table'),
    ('rq15-b-square-narrow-table', w_plain(B, shape(15, 'square', **NARROW), table=True),
     'body: rq13\'s shape anchored in the paragraph before the table'),
    # 6. a continuous section change on the page, the two sections' headers differing
    ('rq16-h-sect-a-above', w_sections('A', 6),
     'sections: the band in the first\'s header; the continuous change after P06'),
    ('rq17-h-sect-a-below', w_sections('A', 7),
     'sections: the band in the first\'s header; the change after P07'),
    ('rq18-h-sect-b-above', w_sections('B', 6),
     'sections: the band in the second\'s header; the change after P06'),
    ('rq19-h-sect-b-below', w_sections('B', 7),
     'sections: the band in the second\'s header; the change after P07'),
    # 1 again, the body a line lower: P15's second line is beside the shape, and two of its lines are carried
    ('rq20-f-across-lower', w_plain(F, shape(20, 'square', **ACROSS), lead=True), 'footer: ro18, the body a line lower'),
    ('rq21-b-across-lower', w_plain(B, shape(21, 'square', **ACROSS), lead=True), 'body: rq01, the body a line lower'),
]


def set_mode(path, mode):
    with zipfile.ZipFile(path) as z:
        parts = [(i, z.read(i.filename)) for i in z.infolist()]
    with zipfile.ZipFile(path, 'w') as z:
        for i, data in parts:
            if i.filename == 'word/settings.xml':
                x = data.decode('utf-8')
                assert 'w:val="15"' in x
                data = x.replace('w:val="15"', f'w:val="{mode}"').encode('utf-8')
            j = zipfile.ZipInfo(i.filename, (2026, 12, 14, 0, 0, 0))
            j.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(j, data)


def w_first(where, run, mode):
    def write(f, pid, note):
        w_plain(where, run)(f, pid, note)
        if mode != 15:
            set_mode(f, mode)
    return write


SETS = {SET: [(name, w_first(where, run, mode), note) for name, where, run, mode, note in CASES], SET2: CASES2}


def build(staging, which=SET):
    if os.path.exists(os.path.join(staging, which)):
        sys.exit(f'{which} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, write, note in SETS[which]:
        pid = name.split('-')[0]
        d = os.path.join(staging, which, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        write(f, pid, note)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {which}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{which}\t{name}\t{note}\n')
    open(os.path.join(staging, which + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, which + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, which + '.tsv'), 'w', newline='').writelines(manifest)
    print(which, len(order), 'files')


def pdf_lines(pdf):
    """Every text line of the PDF: (page, baseline, first x, last x, text)"""
    st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, text=True).stdout
    out = []
    for p, page in enumerate(re.split(r'<page ', st)[1:], 1):
        for m in re.finditer(r'<line [^>]*>(.*?)</line>', page, re.S):
            ch = [dict(re.findall(r'(\w+)="([^"]*)"', tag)) for tag in re.findall(r'<char ([^>]*)>', m.group(1))]
            ch = [c for c in ch if 'y' in c and 'c' in c and c['c'].strip()]
            if ch:
                out.append((p, float(ch[0]['y']), float(ch[0]['x']), float(ch[-1]['x']), ''.join(c['c'] for c in ch)))
    return sorted(out)


def read(pdf_dir, names, lo=340.0, hi=520.0):
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if names and not any(f.startswith(n) for n in names):
            continue
        lines = pdf_lines(os.path.join(pdf_dir, f))
        pages = max(p for p, _, _, _, _ in lines)
        print(f'== {f}: {pages} pages')
        for p in range(1, pages + 1):
            mine = [l for l in lines if l[0] == p]
            reg = [f'{y:.2f}' for _, y, _, _, text in mine if re.match(r'(Footer|Header) ?line', text)]
            body_ = [l for l in mine if not re.match(r'(Footer|Header) ?line', l[4])]
            ys = sorted(set(round(l[1], 2) for l in body_))
            print(f'   page {p}: region {reg}; body lines {len(ys)}, first {ys[0] if ys else None}, last {ys[-1] if ys else None}')
            for _, y, x0, x1, text in body_:
                if lo <= y <= hi or (f.startswith('ro18') and y > 700):
                    print(f'      {y:7.2f}  x {x0:6.2f} .. {x1:6.2f}  {text[:28]}')


def lines(pdf_dir, lo, hi, names):
    """Every line with its baseline from lo to hi, a page at a time"""
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if names and not any(f.startswith(n) for n in names):
            continue
        print(f'== {f}')
        for p, y, x0, x1, text in pdf_lines(os.path.join(pdf_dir, f)):
            if lo <= y <= hi:
                print(f'   p{p} {y:7.2f}  x {x0:6.2f} .. {x1:6.2f}  {text[:40]}')


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    elif sys.argv[1] == '--lines':
        lines(sys.argv[2], float(sys.argv[3]), float(sys.argv[4]), sys.argv[5:])
    else:
        build(*sys.argv[1:3])
