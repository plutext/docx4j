# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Two Word rounds for the bench's tier-1 items 4 and 5 (Jason, 2026-12-13: "schedule these as well"):

  header-spacing (whs): a header's or footer's HTML automatic spacing (w:beforeAutospacing / w:afterAutospacing, as
      NormalWeb has it) and w:contextualSpacing in a header. The rules pass has the bench reading against docx4j's
      rule that a header's last paragraph's space after counts. Header distance 708, top margin 1440: a header taller
      than 36.6 pt pushes the body down, so the body's first baseline shows the header's height.
  page-borders (wpb): w:pgBorders, which docx4j doesn't draw: offsetFrom text and page, w:space, width and style,
      w:display, borders and the header and footer (w:bordersDoNotSurroundHeader / Footer), an art border.
  page-borders-cont (wpc): w:pgBorders on sections that share a page through a continuous break (Jason, 2026-12-15:
      "CR-101 page borders: measure a continuous section break in mid-page, where two sections share a page and Word
      draws the border of the section the page starts in. does it draw that for the whole page?").  Border A single
      black 0.5 pt space 24; B double red 1.5 pt space 12; C single green 3 pt space 4.  Word for Mac 16.115.3,
      2026-12-15, and Word for Windows 16.0.20326.20440 on the C2255 the same (every page's rectangles within 0.24 pt):
        wpc01  A, then B from mid-page 1        page 1: A's 12 rectangles, full height (48.00 to 793.92), none of B's;
                                                pages 2, 3 (starting in B): B's 36
        wpc02  none, then B                      page 1: nothing; pages 2, 3: B
        wpc03  A, then none                      page 1: A whole; pages 2, 3: nothing
        wpc04  wpc01, B's margins 144            page 1: A at A's margins (47.52, 547.68), though B's lines on page 1
                                                are already set from x 144; pages 2, 3: B at B's (127.68 to 467.52)
        wpc05  A, B (two paragraphs), C          page 1: A; pages 2, 3: C; B, which begins and ends on page 1, nowhere
        wpc06  wpc01, B display firstPage        page 1: A; pages 2, 3: nothing - B's first page is page 1, where it
                                                begins, and page 1 shows A's
        wpc07  wpc01, B display notFirstPage     page 1: A; pages 2 to 4: B
        wpc08  control: B from a new page        page 1: A; pages 2, 3: B
        wpc09  A, B (to mid-page 2), A again     page 1: A; page 2 (starting in B): B; page 3 (starting in the third
                                                section): A
      So a page shows the border of the section its first line belongs to, over the whole page and at that section's
      own margins, whatever the later sections on the page say; a section that begins mid-page counts that page as
      its first (w:display) though it shows another's border there.
  page-borders-2 (wpd): CR-101 phase 0, the rest of Word's rule: the compound styles at two widths, triple, the 3D
      styles, the dashed and dotted ones, a style on each side, w:shadow, a header taller than its distance, one
      bordersDoNotSurround setting alone, an empty header, landscape, two columns, a shaded paragraph in front of and
      behind the border, sides missing under offsetFrom page, mirrored margins, a gutter, a space over the margin.

Every file: Word 365's defaults (Aptos 12, after 8, 1.16), A4, margins 72 pt. Read the body's and the header's
baselines with read_word_defaults.py (header, footer, first_baseline_below_margin), and the borders' rectangles
with mutool trace (read_page_borders in this file).

usage: word_page_probes.py <staging dir> header-spacing|page-borders|page-borders-cont|page-borders-2
       word_page_probes.py --read <pdf dir>   (each PDF's filled and stroked rectangles on page 1, as x0 y0 x1 y1)
       word_page_probes.py --read-all <pdf dir>   (the same for pages 1 to 3)
       word_page_probes.py --read-every <pdf dir>   (pages 1 and 2, every path, with its colour: the compound styles)"""
import hashlib, json, os, re, subprocess, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from word_defaults_probes import (DECL, W, R, REL, CT_MAIN, CT_STYLES, CT_SETTINGS, CT_THEME, THEMES, LONG, p, styles)

HERE = os.path.dirname(os.path.abspath(__file__))
CT_HEADER = 'application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml'
CT_FOOTER = 'application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml'

NORMALWEB = ('<w:style w:type="paragraph" w:styleId="NormalWeb"><w:name w:val="Normal (Web)"/><w:basedOn w:val="Normal"/>'
             '<w:pPr><w:spacing w:before="100" w:beforeAutospacing="1" w:after="100" w:afterAutospacing="1" w:line="240" '
             'w:lineRule="auto"/></w:pPr></w:style>')
CTX = ('<w:style w:type="paragraph" w:customStyle="1" w:styleId="Ctx"><w:name w:val="Ctx"/><w:basedOn w:val="Normal"/>'
       '<w:pPr><w:spacing w:before="200" w:after="200"/><w:contextualSpacing/></w:pPr></w:style>')
NOCTX = ('<w:style w:type="paragraph" w:customStyle="1" w:styleId="NoCtx"><w:name w:val="NoCtx"/><w:basedOn w:val="Normal"/>'
         '<w:pPr><w:spacing w:before="200" w:after="200"/></w:pPr></w:style>')


def ps(style):
    return f'<w:pStyle w:val="{style}"/>'


# header-spacing: (file, header paragraphs, footer paragraphs, note); a paragraph is (text, style or None)
HS = [
    ('whs01-control', [('Header: one paragraph, Normal.', None)], [], 'control: a Normal header paragraph'),
    ('whs02-auto-text', [('Header: one NormalWeb paragraph.', 'NormalWeb')], [], 'one NormalWeb paragraph (auto before and after)'),
    ('whs03-auto-empty', [('', 'NormalWeb')], [], 'one empty NormalWeb paragraph'),
    ('whs04-auto-first-of-two', [('Header: NormalWeb first.', 'NormalWeb'), ('Header: Normal second.', None)], [],
     'NormalWeb then Normal'),
    ('whs05-auto-last-of-two', [('Header: Normal first.', None), ('Header: NormalWeb last.', 'NormalWeb')], [],
     'Normal then NormalWeb'),
    ('whs06-auto-both', [('Header: NormalWeb one.', 'NormalWeb'), ('Header: NormalWeb two.', 'NormalWeb')], [],
     'two NormalWeb paragraphs'),
    ('whs07-ctx', [('Header: Ctx one.', 'Ctx'), ('Header: Ctx two.', 'Ctx')], [], 'two contextual paragraphs, before/after 10 pt'),
    ('whs08-noctx', [('Header: NoCtx one.', 'NoCtx'), ('Header: NoCtx two.', 'NoCtx')], [], 'control: as whs07, not contextual'),
    ('whs09-footer-auto', [], [('Footer: one NormalWeb paragraph.', 'NormalWeb')], 'a footer of one NormalWeb paragraph'),
    ('whs10-footer-control', [], [('Footer: one paragraph, Normal.', None)], 'control: a Normal footer paragraph'),
    ('whs11-footer-ctx', [], [('Footer: Ctx one.', 'Ctx'), ('Footer: Ctx two.', 'Ctx')], 'a footer of two contextual paragraphs'),
]


def border(side, val='single', sz=4, space=24, color='000000'):
    return f'<w:{side} w:val="{val}" w:sz="{sz}" w:space="{space}" w:color="{color}"/>'


def pgb(attrs='', **kw):
    return f'<w:pgBorders{attrs}>' + ''.join(border(s, **kw) for s in ('top', 'left', 'bottom', 'right')) + '</w:pgBorders>'


# page-borders: (file, w:pgBorders xml, header?, settings extra, pages, note)
PB = [
    ('wpb01-text-24', pgb(), False, '', 1, 'offsetFrom text (default), single 0.5 pt, space 24 pt'),
    ('wpb02-page-24', pgb(' w:offsetFrom="page"'), False, '', 1, 'offsetFrom page, space 24 pt'),
    ('wpb03-text-4', pgb(space=4), False, '', 1, 'offsetFrom text, space 4 pt'),
    ('wpb04-thick-double', pgb(val='double', sz=24, space=12), False, '', 1, 'double, sz 24 (3 pt), space 12'),
    ('wpb05-colour-dashed', pgb(val='dashed', sz=12, space=12, color='C00000'), False, '', 1, 'dashed 1.5 pt red'),
    ('wpb06-first-page', pgb(' w:display="firstPage"'), False, '', 2, 'display firstPage, two pages'),
    ('wpb07-not-first', pgb(' w:display="notFirstPage"'), False, '', 2, 'display notFirstPage, two pages'),
    ('wpb08-with-hf', pgb(), True, '', 1, 'offsetFrom text with a header and footer (surrounded by default)'),
    ('wpb09-hf-not-surrounded', pgb(), True, '<w:bordersDoNotSurroundHeader/><w:bordersDoNotSurroundFooter/>', 1,
     'as wpb08, bordersDoNotSurroundHeader and Footer'),
    ('wpb10-top-bottom', '<w:pgBorders>' + border('top') + border('bottom') + '</w:pgBorders>', False, '', 1,
     'top and bottom only'),
    ('wpb11-art', pgb(val='apples', sz=20, space=24), False, '', 1, 'an art border (apples, 20 pt)'),
    ('wpb12-page-back', pgb(' w:offsetFrom="page" w:zOrder="back"'), False, '', 1, 'offsetFrom page, zOrder back'),
]


# page-borders-cont (wpc): two (or three) sections sharing page 1 by a continuous break, the later one running onto
# page 2 (and 3).  Border A: single black, sz 4 (0.5 pt), space 24, offsetFrom text (wpb01's: rules at 47.52).
# Border B: double red, sz 12 (three bands of 1.5 pt), space 12 (inner edge at 60, outer at 55.5).  Border C: single
# green, sz 24 (3 pt), space 4 (outer edge at 65).  Each section: (w:pgBorders xml or '', w:type of the section ('' for
# the first), paragraphs of LONG, margins (left, right) or None).  The question: on a page two sections share, whose
# border does Word draw, and over the whole page or only the part each section holds?
A = pgb()
B = pgb(val='double', sz=12, space=12, color='C00000')
C = pgb(val='single', sz=24, space=4, color='00B050')
PBC = [
    ('wpc01-a-then-b', [(A, '', 2, None), (B, 'continuous', 16, None)], 'A, then B from mid-page 1 (continuous); B runs onto page 2'),
    ('wpc02-none-then-b', [('', '', 2, None), (B, 'continuous', 16, None)], 'no border, then B from mid-page 1'),
    ('wpc03-a-then-none', [(A, '', 2, None), ('', 'continuous', 16, None)], 'A, then no border from mid-page 1'),
    ('wpc04-a-then-b-margins', [(A, '', 2, None), (B, 'continuous', 16, (2880, 2880))],
     'as wpc01, the second section with left and right margins of 144 pt'),
    ('wpc05-three-sections', [(A, '', 2, None), (B, 'continuous', 2, None), (C, 'continuous', 16, None)],
     'A, B (two paragraphs) and C on page 1; C runs onto page 2'),
    ('wpc06-b-first-page', [(A, '', 2, None), (pgb(' w:display="firstPage"', val='double', sz=12, space=12, color='C00000'),
     'continuous', 16, None)], 'as wpc01, B with display firstPage: does the section\'s first page count page 1?'),
    ('wpc07-b-not-first-page', [(A, '', 2, None), (pgb(' w:display="notFirstPage"', val='double', sz=12, space=12,
     color='C00000'), 'continuous', 26, None)], 'as wpc01, B with display notFirstPage, running onto page 3'),
    ('wpc08-a-then-b-next-page', [(A, '', 2, None), (B, 'nextPage', 16, None)], 'control: A, then B from a new page'),
    ('wpc09-b-ends-on-page-2', [(A, '', 2, None), (B, 'continuous', 14, None), (A, 'continuous', 4, None)],
     'A, B from mid-page 1 to mid-page 2, A again from mid-page 2 (continuous): page 2 starts in B'),
]


# page-borders-2 (wpd): CR-101 phase 0, what's left of Word's rule (CR-101 §5).  Every file: wpb01's page (A4, margins
# 72, header and footer at 35.4), one style on all four sides unless noted, space 24, offsetFrom text unless noted.
# Two widths for each compound style (sz 6 = 0.75 pt, the narrowest most allow, and sz 36 = 4.5 pt), so a band that
# is fixed shows apart from one that scales.  The 3D styles in blue, to read which of their rules is the dark one.
# Each row: (file, w:pgBorders xml, options, note); options: hdr / ftr (the part's paragraphs), settings, pages,
# landscape, cols, margins, gutter, body (the body's paragraphs, replacing the default three).
SHADED = ('<w:shd w:val="clear" w:color="auto" w:fill="FFD966"/><w:ind w:left="-720" w:right="-720"/>')
HDR5 = ''.join(p(f'Header paragraph {k + 1} of five: the header is taller than its 35.4 pt distance allows.')
               for k in range(5))
PB2 = []
for i, (style, widths) in enumerate([('thinThickSmallGap', (6, 36)), ('thickThinSmallGap', (6, 36)),
                                     ('thinThickMediumGap', (6, 36)), ('thickThinMediumGap', (6, 36)),
                                     ('thinThickLargeGap', (6, 36)), ('thickThinLargeGap', (6, 36)),
                                     ('thinThickThinSmallGap', (6, 36)), ('thinThickThinMediumGap', (6, 36)),
                                     ('thinThickThinLargeGap', (6, 36)), ('triple', (6, 12)),
                                     ('threeDEmboss', (6, 36)), ('threeDEngrave', (6, 36))]):
    for k, sz in enumerate(widths):
        colour = '4472C4' if style.startswith('threeD') else '000000'
        PB2.append((f'wpd{2 * i + k + 1:02d}-{style}-{sz}', pgb(val=style, sz=sz, color=colour), {},
                    f'{style}, sz {sz} ({sz / 8:g} pt)'))
PB2 += [
    ('wpd25-double-6', pgb(val='double', sz=6), {}, 'double, sz 6 (0.75 pt): wpb04 was sz 24'),
    ('wpd26-thick-12', pgb(val='thick', sz=12), {}, 'thick, sz 12: single\'s width, or another?'),
    ('wpd27-dotted-12', pgb(val='dotted', sz=12), {}, 'dotted, sz 12: the dots and their pitch'),
    ('wpd28-dashSmallGap-12', pgb(val='dashSmallGap', sz=12), {}, 'dashSmallGap, sz 12'),
    ('wpd29-dotDash-12', pgb(val='dotDash', sz=12), {}, 'dotDash, sz 12'),
    ('wpd30-dotDotDash-12', pgb(val='dotDotDash', sz=12), {}, 'dotDotDash, sz 12'),
    ('wpd31-dashDotStroked-24', pgb(val='dashDotStroked', sz=24), {}, 'dashDotStroked, sz 24'),
    ('wpd32-doubleWave-6', pgb(val='doubleWave', sz=6), {}, 'doubleWave, sz 6'),
    ('wpd33-wave-6', pgb(val='wave', sz=6), {}, 'wave, sz 6'),
    ('wpd34-outset-12', pgb(val='outset', sz=12, color='4472C4'), {}, 'outset, sz 12, blue'),
    ('wpd35-inset-12', pgb(val='inset', sz=12, color='4472C4'), {}, 'inset, sz 12, blue'),
    ('wpd36-dashed-4', pgb(val='dashed', sz=4), {}, 'dashed, sz 4: the dash at the commonest width (wpb05 was sz 12)'),
    ('wpd40-per-side', '<w:pgBorders>' + border('top', 'single', 4, 10) + border('left', 'double', 12, 20)
     + border('bottom', 'thick', 24, 30) + border('right', 'dashed', 8, 15, 'C00000') + '</w:pgBorders>', {},
     'a style, width and space of its own on each side: how the corners meet'),
    ('wpd41-shadow', '<w:pgBorders>' + ''.join(border(sd, 'single', 12, 24).replace('/>', ' w:shadow="1"/>')
                                               for sd in ('top', 'left', 'bottom', 'right')) + '</w:pgBorders>', {},
     'single sz 12 with w:shadow on every side'),
    ('wpd42-tall-header', pgb(), {'hdr': HDR5, 'ftr': p('Footer: one paragraph.')},
     'offsetFrom text, a header of five paragraphs (taller than its distance), surrounded: does the top rule move?'),
    ('wpd43-tall-header-not-surrounded', pgb(), {'hdr': HDR5, 'ftr': p('Footer: one paragraph.'),
     'settings': '<w:bordersDoNotSurroundHeader/><w:bordersDoNotSurroundFooter/>'},
     'as wpd42, not surrounded: does the top rule follow the body down, or stay at the margin?'),
    ('wpd44-not-surround-header-alone', pgb(), {'hdr': p('Header: one paragraph.'), 'ftr': p('Footer: one paragraph.'),
     'settings': '<w:bordersDoNotSurroundHeader/>'}, 'a header and a footer, bordersDoNotSurroundHeader alone'),
    ('wpd45-not-surround-footer-alone', pgb(), {'hdr': p('Header: one paragraph.'), 'ftr': p('Footer: one paragraph.'),
     'settings': '<w:bordersDoNotSurroundFooter/>'}, 'a header and a footer, bordersDoNotSurroundFooter alone'),
    ('wpd46-empty-header', pgb(), {'hdr': p()}, 'offsetFrom text, a header part of one empty paragraph, no footer'),
    ('wpd47-header-no-footer', pgb(), {'hdr': p('Header: one paragraph.')},
     'offsetFrom text, a header and no footer part: the bottom rule at the margin?'),
    ('wpd48-landscape-text', pgb(), {'landscape': True}, 'A4 landscape, offsetFrom text'),
    ('wpd49-landscape-page', pgb(' w:offsetFrom="page"'), {'landscape': True}, 'A4 landscape, offsetFrom page'),
    ('wpd50-two-columns', pgb(), {'cols': '<w:cols w:num="2" w:space="720"/>'}, 'two columns, offsetFrom text'),
    ('wpd51-shaded-front', pgb(), {'body': p('wpd51: a shaded paragraph across the left and right rules, zOrder front.')
     + p('Shaded. ' + LONG, SHADED) + p('A short paragraph.')}, 'a shaded paragraph wider than the text, the border in front'),
    ('wpd52-shaded-back', pgb(' w:zOrder="back"'), {'body': p('wpd52: a shaded paragraph across the left and right rules, '
     'zOrder back.') + p('Shaded. ' + LONG, SHADED) + p('A short paragraph.')},
     'as wpd51, the border behind (zOrder back)'),
    ('wpd53-page-bottom-only', '<w:pgBorders w:offsetFrom="page">' + border('bottom') + '</w:pgBorders>', {},
     'offsetFrom page, the bottom side alone (1,021 documents have only a bottom): how long is the rule?'),
    ('wpd54-page-top-bottom', '<w:pgBorders w:offsetFrom="page">' + border('top') + border('bottom') + '</w:pgBorders>',
     {}, 'offsetFrom page, top and bottom only (wpb10 was offsetFrom text)'),
    ('wpd55-text-bottom-only', '<w:pgBorders>' + border('bottom') + '</w:pgBorders>', {},
     'offsetFrom text, the bottom side alone'),
    ('wpd56-page-left-top', '<w:pgBorders w:offsetFrom="page">' + border('top') + border('left') + '</w:pgBorders>', {},
     'offsetFrom page, top and left: where does each rule end on the side with no rule?'),
    ('wpd57-mirror-margins', pgb(), {'settings': '<w:mirrorMargins/>', 'margins': (1440, 2880), 'pages': 2},
     'mirrorMargins, inside 72 and outside 144, two pages, offsetFrom text: page 2\'s rules'),
    ('wpd58-gutter', pgb(), {'gutter': 720}, 'a gutter of 36 pt (left), offsetFrom text: from the margin or the gutter?'),
    ('wpd59-page-space-over-margin', pgb(' w:offsetFrom="page"', space=31), {'margins': (360, 360, 360, 360)},
     'offsetFrom page, space 31, margins 18: the rule inside the text area'),
    ('wpd60-text-space-over-margin', pgb(space=31), {'margins': (360, 360, 360, 360)},
     'offsetFrom text, space 31, margins 18: past the page edge?'),
    ('wpd61-title-page-first', pgb(' w:display="firstPage"'), {'hdr': p('Header: one paragraph.'), 'title_pg': True,
     'pages': 2}, 'display firstPage, a title page (w:titlePg) with no first header: page 1 surrounds no header?'),
]


def sect_pr(sect_inner, refs='', sect_type='', margins=None, landscape=False, gutter=0, title_pg=False):
    """A w:sectPr: A4, margins 72 pt (or margins = (left, right) or (left, right, top, bottom) in twips), header and
    footer at 708; sect_type, where given, is the w:type of the section this sectPr ends (it comes before w:pgSz, as the
    schema orders it); sect_inner goes after w:pgMar (w:pgBorders, then w:cols)"""
    left, right, top, bottom = (tuple(margins) + (1440, 1440))[:4] if margins else (1440, 1440, 1440, 1440)
    typ = f'<w:type w:val="{sect_type}"/>' if sect_type else ''
    size = '<w:pgSz w:w="16838" w:h="11906" w:orient="landscape"/>' if landscape else '<w:pgSz w:w="11906" w:h="16838"/>'
    return (f'<w:sectPr>{refs}{typ}{size}<w:pgMar w:top="{top}" w:right="{right}" '
            f'w:bottom="{bottom}" w:left="{left}" w:header="708" w:footer="708" w:gutter="{gutter}"/>{sect_inner}'
            f'{"<w:titlePg/>" if title_pg else ""}</w:sectPr>')


def package(path, body_xml, sect_inner, styles_xml, settings_extra, header=None, footer=None, sect_type='', margins=None,
            **sect_kw):
    ct = ['<Override PartName="/word/document.xml" ContentType="%s"/>' % CT_MAIN,
          '<Override PartName="/word/styles.xml" ContentType="%s"/>' % CT_STYLES,
          '<Override PartName="/word/settings.xml" ContentType="%s"/>' % CT_SETTINGS,
          '<Override PartName="/word/theme/theme1.xml" ContentType="%s"/>' % CT_THEME]
    rels = [f'<Relationship Id="rId1" Type="{REL}styles" Target="styles.xml"/>',
            f'<Relationship Id="rId2" Type="{REL}settings" Target="settings.xml"/>',
            f'<Relationship Id="rId3" Type="{REL}theme" Target="theme/theme1.xml"/>']
    refs = ''
    if header is not None:
        ct.append(f'<Override PartName="/word/header1.xml" ContentType="{CT_HEADER}"/>')
        rels.append(f'<Relationship Id="rId4" Type="{REL}header" Target="header1.xml"/>')
        refs += '<w:headerReference w:type="default" r:id="rId4"/>'
    if footer is not None:
        ct.append(f'<Override PartName="/word/footer1.xml" ContentType="{CT_FOOTER}"/>')
        rels.append(f'<Relationship Id="rId5" Type="{REL}footer" Target="footer1.xml"/>')
        refs += '<w:footerReference w:type="default" r:id="rId5"/>'
    sect = sect_pr(sect_inner, refs, sect_type, margins, **sect_kw)
    doc = f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}"><w:body>{body_xml}{sect}</w:body></w:document>'
    settings = (f'{DECL}<w:settings xmlns:w="{W}">{settings_extra}<w:compat><w:compatSetting w:name="compatibilityMode" '
                'w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>')
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 13, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data.encode('utf-8'))
        entry('[Content_Types].xml', DECL + '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
              '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
              '<Default Extension="xml" ContentType="application/xml"/>' + ''.join(ct) + '</Types>')
        entry('_rels/.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
              f'<Relationship Id="rId1" Type="{REL}officeDocument" Target="word/document.xml"/></Relationships>')
        entry('word/document.xml', doc)
        entry('word/_rels/document.xml.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/'
              '2006/relationships">' + ''.join(rels) + '</Relationships>')
        entry('word/styles.xml', styles_xml)
        entry('word/settings.xml', settings)
        entry('word/theme/theme1.xml', open(os.path.join(THEMES, 'theme-2023.xml'), encoding='utf-8').read())
        if header is not None:
            entry('word/header1.xml', f'{DECL}<w:hdr xmlns:w="{W}" xmlns:r="{R}">{header}</w:hdr>')
        if footer is not None:
            entry('word/footer1.xml', f'{DECL}<w:ftr xmlns:w="{W}" xmlns:r="{R}">{footer}</w:ftr>')


def word365_styles(extra):
    s = styles('word365')
    return s.replace('</w:styles>', extra + '</w:styles>')


def paras(lst):
    return ''.join(p(t, ps(st) if st else '') for t, st in lst) or p()


def build(staging, set_name):
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    rows = {'header-spacing': HS, 'page-borders': PB, 'page-borders-cont': PBC, 'page-borders-2': PB2}[set_name]
    for row in rows:
        name, note = row[0], row[-1]
        pid = name.split('-')[0]
        d = os.path.join(staging, set_name, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        if set_name == 'header-spacing':
            _, hdr, ftr, _ = row
            body = (p(f'{pid}: {note}') + p('A short paragraph.') + p(LONG) + p('The paragraph after the long one.'))
            package(f, body, '', word365_styles(NORMALWEB + CTX + NOCTX), '',
                    paras(hdr) if hdr else None, paras(ftr) if ftr else None)
        elif set_name == 'page-borders-cont':
            _, sections, _ = row
            body, n = '', 0
            for i, (borders, typ, count, margins) in enumerate(sections):
                paras_ = [p(f'{pid} S{i + 1}: {note}' if i == 0 else f'S{i + 1} begins (continuous).' if typ == 'continuous'
                            else f'S{i + 1} begins.')]
                paras_ += [p(f'S{i + 1} paragraph {k + 1}. ' + LONG) for k in range(count)]
                if i < len(sections) - 1:
                    # the section ends with this paragraph: its w:sectPr, typed as the NEXT section's start says
                    last = paras_.pop()
                    nxt = sections[i + 1][1]
                    sp = sect_pr(borders, '', typ if i > 0 else '', margins)
                    body += ''.join(paras_) + last.replace('<w:p>', f'<w:p><w:pPr>{sp}</w:pPr>', 1)
                else:
                    body += ''.join(paras_)
            final = sections[-1]
            package(f, body, final[0], word365_styles(''), '', sect_type=final[1], margins=final[3])
        elif set_name == 'page-borders-2':
            _, borders, o, _ = row
            body = o.get('body') or (p(f'{pid}: {note}') + p('A short paragraph.') + p(LONG)
                                     + (p(LONG) + p(LONG) if o.get('cols') else ''))
            if o.get('pages') == 2:
                body += '<w:p><w:r><w:br w:type="page"/></w:r></w:p>' + p('The second page.')
            package(f, body, borders + o.get('cols', ''), word365_styles(''), o.get('settings', ''),
                    o.get('hdr'), o.get('ftr'), margins=o.get('margins'), landscape=o.get('landscape', False),
                    gutter=o.get('gutter', 0), title_pg=o.get('title_pg', False))
        else:
            _, borders, hf, extra, pages, _ = row
            body = p(f'{pid}: {note}') + p('A short paragraph.') + p(LONG)
            if pages == 2:
                body += p('', '', '') + '<w:p><w:r><w:br w:type="page"/></w:r></w:p>' + p('The second page.')
            package(f, body, borders, word365_styles(''), extra,
                    p('Header: one paragraph.') if hf else None, p('Footer: one paragraph.') if hf else None)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {set_name}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{set_name}\t{name}\t{note}\n')
    open(os.path.join(staging, set_name + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, set_name + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, set_name + '.tsv'), 'w', newline='').writelines(manifest)
    print(set_name, len(order), 'files')


def read_page_borders(pdf_dir, pages=('1',), limit=12, colours=False):
    """Each PDF's paths that aren't glyphs, on page 1 (or each page named): fill_path and stroke_path bounding boxes,
    in points from the top"""
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
      for page in pages:
        out = subprocess.run(['mutool', 'trace', os.path.join(pdf_dir, f), page], capture_output=True, text=True).stdout
        if not out.strip():
            continue
        boxes = []
        for m in re.finditer(r'<(fill|stroke)_path ([^>]*)>(.*?)</\1_path>', out, re.S):
            t = [float(v) for v in re.search(r'transform="([^"]+)"', m.group(2)).group(1).split()]
            lw = re.search(r'linewidth="([^"]+)"', m.group(2))
            xs, ys = [], []
            for x, y in re.findall(r'x\d?="([-\d.]+)" y\d?="([-\d.]+)"', m.group(3)):
                x, y = float(x), float(y)
                xs.append(t[0] * x + t[2] * y + t[4]); ys.append(t[1] * x + t[3] * y + t[5])
            if xs:
                col = re.search(r' color="([^"]+)"', m.group(2))
                boxes.append(f'{m.group(1)}{"(" + lw.group(1) + ")" if lw else ""} {min(xs):.2f} {min(ys):.2f} '
                             f'{max(xs):.2f} {max(ys):.2f}' + (f' [{col.group(1)}]' if col and colours else ''))
        print(f if pages == ('1',) else f'{f} page {page}', len(boxes)); [print('   ', b) for b in boxes[:limit]]


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read_page_borders(sys.argv[2])
    elif sys.argv[1] == '--read-all':
        read_page_borders(sys.argv[2], ('1', '2', '3'))
    elif sys.argv[1] == '--read-every':
        read_page_borders(sys.argv[2], ('1', '2'), limit=10000, colours=True)
    else:
        build(sys.argv[1], sys.argv[2])
