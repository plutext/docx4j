# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Two style-resolution questions from the bench rules pass (rules-merged.tsv; Jason, 2026-12-13: "start ... PropertyResolver
ignoring w:customStyle, then move on to w:pStyle naming a character style falls back to Normal"), the round style-fallbacks:

  wcs: does Word take a table style named "Normal Table" as its built-in (108-twip cell margins, whatever the style
       says) when the style is w:customStyle="1"? docx4j's PropertyResolver goes by the name alone. The style states
       cell margins of 0 (or 300) so the first cell's text x shows which applied; default and named by w:tblStyle.
  wps: what does a paragraph take when its w:pStyle names a character style? The default paragraph style (Normal) is
       Arial 14, no spacing; the character style is Georgia 18 bold; a linked paragraph style, where there is one, is
       Courier New 16 italic. A control names a style that doesn't exist.

Every page: A4, margins 72 pt, a short paragraph, a long one (its line pitch), one after it, and a bordered two-cell
table whose cells give no margin. Read with read_word_defaults.py (face, size, pitch, cell_text_x; the table's edge is
the left margin, 72).

usage: word_style_probes.py <staging dir>   (writes <staging>/style-fallbacks/<file>/ with job.json, the .sha256, the
       order, and style-fallbacks.tsv beside this script)"""
import hashlib, json, os, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from word_defaults_probes import (DECL, W, R, REL, CT_MAIN, CT_STYLES, CT_SETTINGS, CT_THEME, THEMES, LONG, SECT, p,
                                  settings)

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'style-fallbacks'

STD = ('<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" '
       'w:cs="Times New Roman"/><w:sz w:val="20"/><w:szCs w:val="20"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>'
       '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>')
NORMAL = ('<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/>'
          '<w:pPr><w:spacing w:after="0"/></w:pPr><w:rPr><w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>'
          '<w:sz w:val="28"/><w:szCs w:val="28"/></w:rPr></w:style>')


def mar(tw):
    return (f'<w:tblPr><w:tblInd w:w="0" w:type="dxa"/><w:tblCellMar><w:top w:w="0" w:type="dxa"/><w:left w:w="{tw}" '
            f'w:type="dxa"/><w:bottom w:w="0" w:type="dxa"/><w:right w:w="{tw}" w:type="dxa"/></w:tblCellMar></w:tblPr>')


def tstyle(sid, name, tw, default=False, custom=None):
    d = ' w:default="1"' if default else ''
    c = f' w:customStyle="{custom}"' if custom is not None else ''
    return f'<w:style w:type="table"{d}{c} w:styleId="{sid}"><w:name w:val="{name}"/>{mar(tw)}</w:style>'


CHAR = ('<w:style w:type="character" w:customStyle="1" w:styleId="BigChar"><w:name w:val="Big Char"/>{link}'
        '<w:rPr><w:rFonts w:ascii="Georgia" w:hAnsi="Georgia" w:cs="Georgia"/><w:b/><w:sz w:val="36"/>'
        '<w:szCs w:val="36"/></w:rPr></w:style>')
LINKED = ('<w:style w:type="paragraph" w:customStyle="1" w:styleId="Big"><w:name w:val="Big"/><w:basedOn w:val="Normal"/>'
          '<w:link w:val="BigChar"/><w:rPr><w:rFonts w:ascii="Courier New" w:hAnsi="Courier New" w:cs="Courier New"/>'
          '<w:i/><w:sz w:val="32"/><w:szCs w:val="32"/></w:rPr></w:style>')

# (file, styles xml body (inside w:styles, after STD), the table's w:tblStyle or None, every paragraph's w:pStyle or None, note)
FILES = [
    ('wcs01-normaltable-builtin-0', NORMAL + tstyle('TableNormal', 'Normal Table', 0, default=True), None, None,
     'control: default Normal Table (no customStyle) stating margins 0'),
    ('wcs02-normaltable-custom-0', NORMAL + tstyle('TableNormal', 'Normal Table', 0, default=True, custom=1), None, None,
     'default table style named Normal Table, w:customStyle="1", stating margins 0'),
    ('wcs03-normaltable-custom-300', NORMAL + tstyle('TableNormal', 'Normal Table', 300, default=True, custom=1), None,
     None, 'as wcs02, stating 300'),
    ('wcs04-normaltable-custom0-0', NORMAL + tstyle('TableNormal', 'Normal Table', 0, default=True, custom=0), None, None,
     'as wcs02, w:customStyle="0"'),
    ('wcs05-named-custom-0', NORMAL + tstyle('TableNormal', 'Normal Table', 108, default=True)
     + tstyle('MyNT', 'Normal Table', 0, custom=1), 'MyNT', None,
     'built-in Normal Table default (108); the table names a second, w:customStyle="1" Normal Table stating 0'),
    ('wcs06-named-builtin-0', NORMAL + tstyle('Plain', 'Plain Table', 300, default=True)
     + tstyle('TableNormal', 'Normal Table', 0), 'TableNormal', None,
     'default table style Plain Table (300); the table names Normal Table (no customStyle) stating 0'),
    ('wcs07-alias-custom-0', NORMAL + tstyle('TableNormal', 'Table Normal', 0, default=True, custom=1), None, None,
     'default table style named Table Normal (the alias), w:customStyle="1", stating 0'),
    ('wcs08-no-table-style', NORMAL, None, None, 'control: no table style at all (CR-085: 10 twips)'),
    ('wps01-pstyle-char', NORMAL + CHAR.format(link=''), None, 'BigChar',
     'every paragraph w:pStyle BigChar, a character style (Georgia 18 bold); no linked paragraph style'),
    ('wps02-pstyle-char-linked', NORMAL + CHAR.format(link='<w:link w:val="Big"/>') + LINKED, None, 'BigChar',
     'w:pStyle BigChar, a character style linked to paragraph style Big (Courier New 16 italic)'),
    ('wps03-pstyle-missing', NORMAL, None, 'NoSuchStyle', 'control: w:pStyle names no style'),
    ('wps04-pstyle-table', NORMAL + tstyle('Grid', 'Grid Table', 300), None, 'Grid',
     'w:pStyle names a table style'),
    ('wps05-pstyle-linked', NORMAL + CHAR.format(link='<w:link w:val="Big"/>') + LINKED, None, 'Big',
     'control: w:pStyle Big, the linked paragraph style itself'),
]


def body(pid, note, tbl_style, pstyle):
    ppr = f'<w:pStyle w:val="{pstyle}"/>' if pstyle else ''
    cell = '<w:tc><w:tcPr><w:tcW w:w="4513" w:type="dxa"/></w:tcPr>' + p('{} cell', ppr) + '</w:tc>'
    ts = f'<w:tblStyle w:val="{tbl_style}"/>' if tbl_style else ''
    table = (f'<w:tbl><w:tblPr>{ts}<w:tblW w:w="9026" w:type="dxa"/><w:tblBorders>'
             + ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                       for e in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'))
             + '</w:tblBorders></w:tblPr><w:tblGrid><w:gridCol w:w="4513"/><w:gridCol w:w="4513"/></w:tblGrid>'
             + '<w:tr>' + cell.format('First') + cell.format('Second') + '</w:tr></w:tbl>')
    return (p(f'{pid}: {note}', ppr) + p('A short paragraph.', ppr) + p(LONG, ppr)
            + p('The paragraph after the long one.', ppr) + table + p('The paragraph after the table.', ppr))


def package(path, pid, styles_body, tbl_style, pstyle, note):
    st = f'{DECL}<w:styles xmlns:w="{W}">{STD}{styles_body}</w:styles>'
    doc = (f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}"><w:body>{body(pid, note, tbl_style, pstyle)}'
           f'{SECT.format("")}</w:body></w:document>')
    ct = ('<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
          '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
          '<Default Extension="xml" ContentType="application/xml"/>'
          f'<Override PartName="/word/document.xml" ContentType="{CT_MAIN}"/>'
          f'<Override PartName="/word/styles.xml" ContentType="{CT_STYLES}"/>'
          f'<Override PartName="/word/settings.xml" ContentType="{CT_SETTINGS}"/>'
          f'<Override PartName="/word/theme/theme1.xml" ContentType="{CT_THEME}"/></Types>')
    rels = (f'<Relationship Id="rId1" Type="{REL}styles" Target="styles.xml"/>'
            f'<Relationship Id="rId2" Type="{REL}settings" Target="settings.xml"/>'
            f'<Relationship Id="rId3" Type="{REL}theme" Target="theme/theme1.xml"/>')
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 13, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data.encode('utf-8'))
        entry('[Content_Types].xml', DECL + ct)
        entry('_rels/.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
              f'<Relationship Id="rId1" Type="{REL}officeDocument" Target="word/document.xml"/></Relationships>')
        entry('word/document.xml', doc)
        entry('word/_rels/document.xml.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/'
              '2006/relationships">' + rels + '</Relationships>')
        entry('word/styles.xml', st)
        entry('word/settings.xml', settings(15))
        entry('word/theme/theme1.xml', open(os.path.join(THEMES, 'theme-2023.xml'), encoding='utf-8').read())


def main(staging):
    sums, order = [], []
    manifest = ['set\tfile\tprobe\ttblStyle\tpStyle\tnote\n']
    for name, styles_body, tbl_style, pstyle, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, pid, styles_body, tbl_style, pstyle, note)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{pid}\t{tbl_style or "-"}\t{pstyle or "-"}\t{note}\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order), 'files')


if __name__ == '__main__':
    main(sys.argv[1])
