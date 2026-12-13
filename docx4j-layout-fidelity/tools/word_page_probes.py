# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Two Word rounds for the bench's tier-1 items 4 and 5 (Jason, 2026-12-13: "schedule these as well"):

  header-spacing (whs): a header's or footer's HTML automatic spacing (w:beforeAutospacing / w:afterAutospacing, as
      NormalWeb has it) and w:contextualSpacing in a header. The rules pass has the bench reading against docx4j's
      rule that a header's last paragraph's space after counts. Header distance 708, top margin 1440: a header taller
      than 36.6 pt pushes the body down, so the body's first baseline shows the header's height.
  page-borders (wpb): w:pgBorders, which docx4j doesn't draw: offsetFrom text and page, w:space, width and style,
      w:display, borders and the header and footer (w:bordersDoNotSurroundHeader / Footer), an art border.

Every file: Word 365's defaults (Aptos 12, after 8, 1.16), A4, margins 72 pt. Read the body's and the header's
baselines with read_word_defaults.py (header, footer, first_baseline_below_margin), and the borders' rectangles
with mutool trace (read_page_borders in this file).

usage: word_page_probes.py <staging dir> header-spacing|page-borders
       word_page_probes.py --read <pdf dir>   (each PDF's filled and stroked rectangles on page 1, as x0 y0 x1 y1)"""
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


def package(path, body_xml, sect_inner, styles_xml, settings_extra, header=None, footer=None):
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
    sect = (f'<w:sectPr>{refs}<w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" '
            f'w:left="1440" w:header="708" w:footer="708" w:gutter="0"/>{sect_inner}</w:sectPr>')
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
    rows = HS if set_name == 'header-spacing' else PB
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


def read_page_borders(pdf_dir):
    """Each PDF's paths on page 1 that aren't glyphs: fill_path and stroke_path bounding boxes, in points from the top"""
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        out = subprocess.run(['mutool', 'trace', os.path.join(pdf_dir, f), '1'], capture_output=True, text=True).stdout
        boxes = []
        for m in re.finditer(r'<(fill|stroke)_path ([^>]*)>(.*?)</\1_path>', out, re.S):
            t = [float(v) for v in re.search(r'transform="([^"]+)"', m.group(2)).group(1).split()]
            lw = re.search(r'linewidth="([^"]+)"', m.group(2))
            xs, ys = [], []
            for x, y in re.findall(r'x\d?="([-\d.]+)" y\d?="([-\d.]+)"', m.group(3)):
                x, y = float(x), float(y)
                xs.append(t[0] * x + t[2] * y + t[4]); ys.append(t[1] * x + t[3] * y + t[5])
            if xs:
                boxes.append(f'{m.group(1)}{"(" + lw.group(1) + ")" if lw else ""} {min(xs):.2f} {min(ys):.2f} '
                             f'{max(xs):.2f} {max(ys):.2f}')
        print(f, len(boxes)); [print('   ', b) for b in boxes[:12]]


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read_page_borders(sys.argv[2])
    else:
        build(sys.argv[1], sys.argv[2])
