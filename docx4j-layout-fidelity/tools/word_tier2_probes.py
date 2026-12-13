# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round tier2: one Word round for the bench rules pass's tier 2 (rules-merged.tsv; Jason, 2026-12-13: "please
draft one Word probe round covering all of tier 2, on Windows and Mac together"). Six families, each a few small
one-page files whose lines carry labels, so each baseline and line start can be read by text:

  t2c  contextual spacing across table and cell edges (paragraph before / first cell, a cell's last paragraph / the
       next cell's first, the row's last cell / the row-end mark, the last row / the paragraph after)
  t2b  lines holding only a break or only spaces: sized by the break's (space's) run or by the paragraph mark
  t2p  inline pictures: the line below a line holding a 72 pt picture, at line 1.0 / 1.15 / 2.0, picture first, last,
       alone
  t2g  w:docGrid: type lines and linesAndChars, linePitch 360, at sizes 10 and 14, auto, atLeast and exact; and
       w:beforeLines / w:afterLines against w:before / w:after, with and without the grid
  t2f  frames (w:framePr): yAlign bottom with no vAnchor (the bench shape), in the body and a footer; xAlign right and
       centre; a frame whose first paragraphs are empty
  t2l  list automatic spacing: two adjoining lists of NormalWeb items, one-sided auto spacing with a stated after

Normal is Aptos 12 pt (Word 365's defaults) except where a probe states otherwise. A4, margins 72 pt, mode 15.

usage: word_tier2_probes.py <staging dir>          (writes <staging>/tier2/<file>/, the .sha256, the order and tier2.tsv)
       word_tier2_probes.py --read <pdf dir> [names]  (every line on page 1: baseline, x, font, size, text; and images)"""
import hashlib, json, os, re, struct, subprocess, sys, zipfile, zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from word_defaults_probes import DECL, W, R, REL, CT_MAIN, CT_STYLES, CT_SETTINGS, CT_THEME, THEMES, styles

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'tier2'
CT_NUMBERING = 'application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml'
CT_FOOTER = 'application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml'
NS_DRAW = ('xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
           'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
           'xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"')
LONG = ('The quick brown fox jumps over the lazy dog, and the lazy dog lets it, so that this paragraph runs on past the '
        'end of its first line and onto a second, which gives the pitch of its lines.')


def t(text, rpr=''):
    return f'<w:r>{f"<w:rPr>{rpr}</w:rPr>" if rpr else ""}<w:t xml:space="preserve">{text}</w:t></w:r>'


def para(runs='', ppr=''):
    return f'<w:p>{f"<w:pPr>{ppr}</w:pPr>" if ppr else ""}{runs}</w:p>'


def sz(hp):
    return f'<w:sz w:val="{hp}"/><w:szCs w:val="{hp}"/>'


def ps(s):
    return f'<w:pStyle w:val="{s}"/>'


def png_grey(px=96):
    """A px-by-px mid-grey PNG"""
    raw = b''.join(b'\x00' + b'\x80' * px for _ in range(px))
    def chunk(k, d):
        return struct.pack('>I', len(d)) + k + d + struct.pack('>I', zlib.crc32(k + d) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', px, px, 8, 0, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))


def pic(n, pt=72):
    emu = pt * 12700
    return (f'<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="{emu}" cy="{emu}"/>'
            f'<wp:docPr id="{n}" name="Picture {n}"/><a:graphic><a:graphicData '
            'uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr>'
            f'<pic:cNvPr id="{n}" name="grey.png"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="rIdImg"/>'
            '<a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/>'
            f'<a:ext cx="{emu}" cy="{emu}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>'
            '</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>')


EXACT12 = '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/>'
STYLES_T2 = (
    # contextual and not, exact 12 pt lines so the gaps are the spacing alone
    '<w:style w:type="paragraph" w:customStyle="1" w:styleId="Ctx"><w:name w:val="Ctx"/><w:basedOn w:val="Normal"/>'
    '<w:pPr><w:spacing w:before="200" w:after="200" w:line="240" w:lineRule="exact"/><w:contextualSpacing/></w:pPr></w:style>'
    '<w:style w:type="paragraph" w:customStyle="1" w:styleId="NoCtx"><w:name w:val="NoCtx"/><w:basedOn w:val="Normal"/>'
    '<w:pPr><w:spacing w:before="200" w:after="200" w:line="240" w:lineRule="exact"/></w:pPr></w:style>'
    '<w:style w:type="paragraph" w:customStyle="1" w:styleId="Ctx2"><w:name w:val="Ctx2"/><w:basedOn w:val="Normal"/>'
    '<w:pPr><w:spacing w:before="200" w:after="200" w:line="240" w:lineRule="exact"/><w:contextualSpacing/></w:pPr></w:style>'
    '<w:style w:type="paragraph" w:customStyle="1" w:styleId="Tight"><w:name w:val="Tight"/><w:basedOn w:val="Normal"/>'
    f'<w:pPr>{EXACT12}</w:pPr></w:style>'
    '<w:style w:type="paragraph" w:styleId="NormalWeb"><w:name w:val="Normal (Web)"/><w:basedOn w:val="Normal"/>'
    '<w:pPr><w:spacing w:before="100" w:beforeAutospacing="1" w:after="100" w:afterAutospacing="1" w:line="240" '
    'w:lineRule="auto"/></w:pPr></w:style>'
    '<w:style w:type="paragraph" w:styleId="ListParagraph"><w:name w:val="List Paragraph"/><w:basedOn w:val="Normal"/>'
    '<w:pPr><w:ind w:left="720"/><w:contextualSpacing/></w:pPr></w:style>')

NUMBERING = (f'{DECL}<w:numbering xmlns:w="{W}">'
             + ''.join(f'<w:abstractNum w:abstractNumId="{i}"><w:multiLevelType w:val="singleLevel"/><w:lvl w:ilvl="0">'
                       f'<w:start w:val="1"/><w:numFmt w:val="{f}"/><w:lvlText w:val="%1."/><w:lvlJc w:val="left"/>'
                       '<w:pPr><w:ind w:left="720" w:hanging="360"/></w:pPr></w:lvl></w:abstractNum>'
                       for i, f in ((0, 'decimal'), (1, 'lowerLetter')))
             + '<w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num><w:num w:numId="2"><w:abstractNumId w:val="1"/>'
             '</w:num></w:numbering>')


def numpr(n):
    return f'<w:numPr><w:ilvl w:val="0"/><w:numId w:val="{n}"/></w:numPr>'


def cell(paras_xml, w=4513):
    return f'<w:tc><w:tcPr><w:tcW w:w="{w}" w:type="dxa"/></w:tcPr>{paras_xml}</w:tc>'


def table(rows):
    borders = ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                      for e in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'))
    return (f'<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/><w:tblBorders>{borders}</w:tblBorders></w:tblPr>'
            '<w:tblGrid><w:gridCol w:w="4513"/><w:gridCol w:w="4513"/></w:tblGrid>'
            + ''.join('<w:tr>' + ''.join(cell(c) for c in r) + '</w:tr>' for r in rows) + '</w:tbl>')


def ctx_body(before_s, cell_s, after_s):
    """Before the table; a 2x2 table whose cells hold two paragraphs each; after it"""
    def cp(r, c, k):
        return para(t(f'r{r}c{c} {k}'), ps(cell_s))
    rows = [[cp(r, c, 'a') + cp(r, c, 'b') for c in (1, 2)] for r in (1, 2)]
    return (para(t('Before the table.'), ps(before_s)) + table(rows) + para(t('After the table.'), ps(after_s))
            + para(t('Reference: exact 12 pt, no spacing.'), ps('Tight')))


def grid_body():
    out = []
    for size in (20, 28):
        for rule, line in (('auto', 240), ('atLeast', 240), ('exact', 300)):
            sp = f'<w:spacing w:before="0" w:after="0" w:line="{line}" w:lineRule="{rule}"/>'
            out.append(para(t(f'{size // 2} pt {rule} line one of a pair.', sz(size)), sp))
            out.append(para(t(f'{size // 2} pt {rule} line two of a pair.', sz(size)), sp))
    return ''.join(out)


def lines_body():
    zero = '<w:spacing w:after="0" w:line="240" w:lineRule="auto"/>'
    out = [para(t('Lines start.'), zero)]
    for label, sp in (('before=240 beforeLines=0', '<w:spacing w:before="240" w:beforeLines="0" w:after="0"/>'),
                      ('before=0 beforeLines=100', '<w:spacing w:before="0" w:beforeLines="100" w:after="0"/>'),
                      ('before=480 beforeLines=50', '<w:spacing w:before="480" w:beforeLines="50" w:after="0"/>'),
                      ('after=480 afterLines=50 then', '<w:spacing w:before="0" w:after="480" w:afterLines="50"/>')):
        out.append(para(t(label + '.'), sp))
    out.append(para(t('Lines end.'), zero))
    return ''.join(out)


SECT_PLAIN = ('<w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" '
              'w:header="708" w:footer="708" w:gutter="0"/>')
FRAME_BENCH = '<w:framePr w:w="2268" w:hSpace="180" w:wrap="around" w:hAnchor="page" w:x="8971" w:yAlign="bottom"/>'

# (file, body xml, extra sectPr content, uses numbering, uses picture, footer xml or None, note)
FILES = [
    ('t2c01-ctx-everywhere', ctx_body('Ctx', 'Ctx', 'Ctx'), '', False, False, None,
     'before, every cell paragraph and after all Ctx (before/after 10, contextual, exact 12)'),
    ('t2c02-noctx-control', ctx_body('NoCtx', 'NoCtx', 'NoCtx'), '', False, False, None, 'control: all NoCtx'),
    ('t2c03-ctx-cells-only', ctx_body('NoCtx', 'Ctx', 'NoCtx'), '', False, False, None,
     'cells Ctx; before and after NoCtx'),
    ('t2c04-ctx-outside-only', ctx_body('Ctx', 'NoCtx', 'Ctx'), '', False, False, None,
     'before and after Ctx; cells NoCtx'),
    ('t2c05-ctx-other-style', ctx_body('Ctx2', 'Ctx', 'Ctx2'), '', False, False, None,
     'cells Ctx; before and after Ctx2 (contextual, another style)'),
    ('t2b01-br-big-run',
     para(t('Text at 12.') + '<w:r><w:rPr>' + sz(48) + '</w:rPr><w:br/></w:r><w:r><w:rPr>' + sz(48)
          + '</w:rPr><w:br/></w:r>' + t('Text after two 24 pt breaks.'), EXACT12.replace('exact', 'auto'))
     + para(t('The next paragraph.')), '', False, False, None, 'a 12 pt paragraph: text, two breaks in 24 pt runs, text'),
    ('t2b02-br-small-run',
     para(t('Text at 12.') + '<w:r><w:rPr>' + sz(16) + '</w:rPr><w:br/></w:r><w:r><w:rPr>' + sz(16)
          + '</w:rPr><w:br/></w:r>' + t('Text after two 8 pt breaks.'), EXACT12.replace('exact', 'auto'))
     + para(t('The next paragraph.')), '', False, False, None, 'as t2b01, the breaks in 8 pt runs'),
    ('t2b03-spaces-big-run',
     para(t('Before the space-only paragraph.'), '<w:spacing w:after="0"/>')
     + para(t('     ', sz(48)), '<w:spacing w:after="0"/>') + para(t('After the space-only paragraph.')), '', False,
     False, None, 'a paragraph of five spaces in a 24 pt run, its mark 12 pt'),
    ('t2b04-spaces-small-run',
     para(t('Before the space-only paragraph.'), '<w:spacing w:after="0"/>')
     + para(t('     ', sz(16)), '<w:spacing w:after="0"/>') + para(t('After the space-only paragraph.')), '', False,
     False, None, 'as t2b03, the spaces in an 8 pt run'),
    ('t2b05-br-only-paragraph',
     para(t('Before.'), '<w:spacing w:after="0"/>')
     + para('<w:r><w:rPr>' + sz(48) + '</w:rPr><w:br/></w:r>', '<w:spacing w:after="0"/>') + para(t('After.')),
     '', False, False, None, 'a paragraph holding only a break in a 24 pt run'),
    ('t2b06-br-after-picture',
     para(pic(1, 60) + '<w:r><w:rPr>' + sz(48) + '</w:rPr><w:br/></w:r>' + t('Text after a 24 pt break.'),
          '<w:spacing w:after="0"/>') + para(t('The next paragraph.')), '', False, True, None,
     'a 60 pt inline picture, a break in a 24 pt run, then text'),
    ('t2p01-pic-first-100', para(pic(1) + t(' text beside the picture, ' + LONG), '<w:spacing w:after="0" w:line="240" w:lineRule="auto"/>')
     + para(t('The next paragraph.')), '', False, True, None, '72 pt picture first on a line, line 1.0'),
    ('t2p02-pic-first-115', para(pic(1) + t(' text beside the picture, ' + LONG), '<w:spacing w:after="0" w:line="276" w:lineRule="auto"/>')
     + para(t('The next paragraph.')), '', False, True, None, 'as t2p01, line 1.15'),
    ('t2p03-pic-first-200', para(pic(1) + t(' text beside the picture, ' + LONG), '<w:spacing w:after="0" w:line="480" w:lineRule="auto"/>')
     + para(t('The next paragraph.')), '', False, True, None, 'as t2p01, line 2.0'),
    ('t2p04-pic-last', para(t('Text before the picture ') + pic(1) + t(' and after it, ' + LONG),
                            '<w:spacing w:after="0" w:line="276" w:lineRule="auto"/>') + para(t('The next paragraph.')),
     '', False, True, None, 'text then the picture on the first line, line 1.15'),
    ('t2p05-pic-alone', para(t('Above the picture.'), '<w:spacing w:after="0"/>')
     + para(pic(1), '<w:spacing w:after="0" w:line="276" w:lineRule="auto"/>') + para(t('Below the picture.')),
     '', False, True, None, 'a paragraph holding only the picture, line 1.15'),
    ('t2g01-grid-lines', grid_body(), '<w:docGrid w:type="lines" w:linePitch="360"/>', False, False, None,
     'docGrid type lines, linePitch 360 (18 pt)'),
    ('t2g02-grid-linesandchars', grid_body(), '<w:docGrid w:type="linesAndChars" w:linePitch="360" w:charSpace="0"/>',
     False, False, None, 'docGrid linesAndChars, linePitch 360'),
    ('t2g03-grid-none', grid_body(), '', False, False, None, 'control: no docGrid'),
    ('t2g04-lines-grid', lines_body(), '<w:docGrid w:type="lines" w:linePitch="400"/>', False, False, None,
     'beforeLines/afterLines with docGrid lines 400 (20 pt)'),
    ('t2g05-lines-nogrid', lines_body(), '', False, False, None, 'beforeLines/afterLines, no docGrid'),
    ('t2f01-frame-bench-body', para(t('Body text before the frame.')) + para(t('Framed text at the foot.'), FRAME_BENCH)
     + para(t('Body text after the frame.')), '', False, False, None,
     'framePr hAnchor page x 8971 yAlign bottom, no vAnchor (the bench shape), in the body'),
    ('t2f02-frame-bench-footer', para(t('Body text.')), '', False, False,
     para(t('Footer: framed.'), FRAME_BENCH) + para(t('Footer: plain second paragraph.')),
     'the bench frame in a footer, beside a plain footer paragraph'),
    ('t2f03-frame-right-footer', para(t('Body text.')), '', False, False,
     para(t('Footer: framed right.'), '<w:framePr w:wrap="around" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right"/>')
     + para(t('Footer: plain second paragraph.')), 'footer frame xAlign right, vAnchor text, wrap around'),
    ('t2f04-frame-centre-page', para(t('Body text.'))
     + para(t('Framed, centred at the page foot.'), '<w:framePr w:wrap="none" w:vAnchor="page" w:hAnchor="margin" w:xAlign="center" w:yAlign="bottom"/>')
     + para(t('Body text after.')), '', False, False, None, 'body frame vAnchor page yAlign bottom, xAlign centre'),
    ('t2f05-frame-leading-empty', para(t('Body text before.'))
     + para('', FRAME_BENCH) + para('', FRAME_BENCH) + para(t('Framed after two empty framed paragraphs.'), FRAME_BENCH)
     + para(t('Body text after.')), '', False, False, None, 'the bench frame, its first two paragraphs empty'),
    ('t2l01-two-lists', para(t('Before the lists.'), ps('Tight'))
     + ''.join(para(t(f'List one item {i}.'), ps('NormalWeb') + numpr(1)) for i in (1, 2))
     + ''.join(para(t(f'List two item {i}.'), ps('NormalWeb') + numpr(2)) for i in (1, 2))
     + para(t('After the lists.'), ps('Tight')), '', True, False, None, 'two adjoining lists of NormalWeb items'),
    ('t2l02-one-list', para(t('Before the list.'), ps('Tight'))
     + ''.join(para(t(f'List one item {i}.'), ps('NormalWeb') + numpr(1)) for i in (1, 2, 3, 4))
     + para(t('After the list.'), ps('Tight')), '', True, False, None, 'control: one list of four NormalWeb items'),
    ('t2l03-one-sided', para(t('Before the list.'), ps('Tight'))
     + ''.join(para(t(f'Item {i}.'), numpr(1) + '<w:spacing w:before="100" w:beforeAutospacing="1" w:after="480" '
                     'w:line="240" w:lineRule="auto"/>') for i in (1, 2, 3))
     + para(t('After the list.'), ps('Tight')), '', True, False, None,
     'list items with beforeAutospacing and a stated after of 24 pt'),
    ('t2l04-after-only', para(t('Before the list.'), ps('Tight'))
     + ''.join(para(t(f'Item {i}.'), numpr(1) + '<w:spacing w:before="0" w:after="100" w:afterAutospacing="1" '
                     'w:line="240" w:lineRule="auto"/>') for i in (1, 2, 3))
     + para(t('After the list.'), ps('Tight')), '', True, False, None, 'list items with afterAutospacing only'),
]


def package(path, pid, note, body_xml, sect_extra, numbering, picture, footer):
    sty = styles('word365').replace('</w:styles>', STYLES_T2 + '</w:styles>')
    ct = [f'<Override PartName="/word/document.xml" ContentType="{CT_MAIN}"/>',
          f'<Override PartName="/word/styles.xml" ContentType="{CT_STYLES}"/>',
          f'<Override PartName="/word/settings.xml" ContentType="{CT_SETTINGS}"/>',
          f'<Override PartName="/word/theme/theme1.xml" ContentType="{CT_THEME}"/>']
    rels = [f'<Relationship Id="rId1" Type="{REL}styles" Target="styles.xml"/>',
            f'<Relationship Id="rId2" Type="{REL}settings" Target="settings.xml"/>',
            f'<Relationship Id="rId3" Type="{REL}theme" Target="theme/theme1.xml"/>']
    refs = ''
    if numbering:
        ct.append(f'<Override PartName="/word/numbering.xml" ContentType="{CT_NUMBERING}"/>')
        rels.append(f'<Relationship Id="rId4" Type="{REL}numbering" Target="numbering.xml"/>')
    if picture:
        rels.append(f'<Relationship Id="rIdImg" Type="{REL}image" Target="media/grey.png"/>')
    if footer is not None:
        ct.append(f'<Override PartName="/word/footer1.xml" ContentType="{CT_FOOTER}"/>')
        rels.append(f'<Relationship Id="rId5" Type="{REL}footer" Target="footer1.xml"/>')
        refs = '<w:footerReference w:type="default" r:id="rId5"/>'
    label = para(t(f'{pid}: {note}'), '<w:spacing w:after="160"/>')
    doc = (f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}" {NS_DRAW}><w:body>{label}{body_xml}'
           f'<w:sectPr>{refs}{SECT_PLAIN}{sect_extra}</w:sectPr></w:body></w:document>')
    settings = (f'{DECL}<w:settings xmlns:w="{W}"><w:compat><w:compatSetting w:name="compatibilityMode" '
                'w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>')
    defaults = ('<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
                '<Default Extension="xml" ContentType="application/xml"/>'
                + ('<Default Extension="png" ContentType="image/png"/>' if picture else ''))
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 13, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data if isinstance(data, bytes) else data.encode('utf-8'))
        entry('[Content_Types].xml', DECL + '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
              + defaults + ''.join(ct) + '</Types>')
        entry('_rels/.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
              f'<Relationship Id="rId1" Type="{REL}officeDocument" Target="word/document.xml"/></Relationships>')
        entry('word/document.xml', doc)
        entry('word/_rels/document.xml.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/'
              '2006/relationships">' + ''.join(rels) + '</Relationships>')
        entry('word/styles.xml', sty)
        entry('word/settings.xml', settings)
        entry('word/theme/theme1.xml', open(os.path.join(THEMES, 'theme-2023.xml'), encoding='utf-8').read())
        if numbering:
            entry('word/numbering.xml', NUMBERING)
        if picture:
            entry('word/media/grey.png', png_grey())
        if footer is not None:
            entry('word/footer1.xml', f'{DECL}<w:ftr xmlns:w="{W}" xmlns:r="{R}">{footer}</w:ftr>')


def build(staging):
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, body_xml, sect_extra, numbering, picture, footer, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, pid, note, body_xml, sect_extra, numbering, picture, footer)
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
    """Every text line on page 1 (baseline, first x, font, size, text) and every image's box, from mutool"""
    pdfs = sorted(f for f in os.listdir(pdf_dir) if f.endswith('.pdf') and not f.startswith('._'))
    for f in pdfs:
        if names and not any(f.startswith(n) for n in names):
            continue
        print('==', f)
        st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', os.path.join(pdf_dir, f), '1'],
                            capture_output=True, text=True).stdout
        rows = []
        for m in re.finditer(r'<line [^>]*>(.*?)</line>', st, re.S):
            b = m.group(1)
            fo = re.search(r'<font name="([^"]*)" size="([^"]*)"', b)
            ch = []
            for tag in re.findall(r'<char ([^>]*)>', b):
                at = dict(re.findall(r'(\w+)="([^"]*)"', tag))
                if 'x' in at and 'y' in at and 'c' in at:
                    ch.append((at['x'], at['y'], at['c']))
            if not ch or not fo:
                continue
            text = ''.join(c for _, _, c in ch).replace('&quot;', '"').replace('&amp;', '&')
            rows.append((float(ch[0][1]), float(ch[0][0]), re.sub(r'^[A-Z]{6}\+', '', fo.group(1)), fo.group(2), text))
        for y, x, fn, s, text in sorted(rows):
            print(f'   y {y:7.2f}  x {x:6.2f}  {fn[:18]:18} {s:>6}  {text[:60]}')
        tr = subprocess.run(['mutool', 'trace', os.path.join(pdf_dir, f), '1'], capture_output=True, text=True).stdout
        for m in re.finditer(r'<fill_image [^>]*transform="([^"]+)"', tr):
            a, b_, c, d, e, g = (float(v) for v in m.group(1).split())
            print(f'   image x {e:.2f}..{e + a + c:.2f} y {min(g, g + d):.2f}..{max(g, g + d):.2f}')


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    else:
        build(sys.argv[1])
