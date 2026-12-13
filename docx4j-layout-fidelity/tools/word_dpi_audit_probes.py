# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round dpiaudit: which of the quantities docx4j puts on a 1/300 or 1/600 inch grid follow the default printer's
resolution in Word for Windows, and which are Word's own (Jason, 2026-12-14: "is there anywhere in our code we assume
300dpi or 600dpi (or the corresponding grid)? should this be a docx4j property setting?", then "yes" to this audit).
The same files are run on the 300 dpi FX DocuPrint C2255 and the 600 dpi Microsoft Print to PDF (and on Word for Mac);
what differs between the two printers follows the printer.

  da01  borders: paragraphs with a single bottom border at w:sz 2, 3, 4, 6, 8, 12, 18, 24 and a double at 4 and 12;
        a table whose rows' bottom borders are the same sizes  (BorderLines, AbstractBorder, UnitsOfMeasurement)
  da02  dot leaders: "Entry n" + a right tab with a dot leader to the margin + a page number, in Aptos 10, 11, 12 and
        Times New Roman 11, 12  (WordLayoutCustomizer's leader step)
  da03  cell margins: one-row tables stacked, cell top and bottom margins 0, 15, 45, 57, 85, 100, 113, 144 twips
        (AbstractCellMargin's 1/600 inch)
  da04  line heights: three-line paragraphs, single spacing, at 7, 8, 9, 10, 10.5, 11, 12, 13, 14, 15 pt, in Aptos and
        Times New Roman  (WordLineMetrics' 1/600 inch line height)
  da05  drawn font sizes: one line per size 7, 8, 9, 10, 10.5, 11, 11.5, 12, 14, 16 in Aptos, Times New Roman, Calibri
        (WidthFactors' sizes on the 1/300 inch grid)

A4, margins 72, mode 15. A plain save round (no markup), so the default printer is the only variable.

usage: word_dpi_audit_probes.py <staging dir>   (writes <staging>/dpiaudit/<file>/, .sha256, order, dpiaudit.tsv)"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, sz

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'dpiaudit'
SINGLE = '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/>'


def face(f):
    return f'<w:rFonts w:ascii="{f}" w:hAnsi="{f}" w:cs="{f}"/>'


def borders():
    out = []
    for kind, s in [('single', n) for n in (2, 3, 4, 6, 8, 12, 18, 24)] + [('double', 4), ('double', 12)]:
        bdr = f'<w:pBdr><w:bottom w:val="{kind}" w:sz="{s}" w:space="1" w:color="000000"/></w:pBdr>'
        out.append(para(t(f'P {kind} sz {s}'), bdr + '<w:spacing w:before="0" w:after="240"/>'))
    rows = ''
    for kind, s in [('single', n) for n in (2, 3, 4, 6, 8, 12, 18, 24)]:
        tc = (f'<w:tc><w:tcPr><w:tcW w:w="4513" w:type="dxa"/><w:tcBorders><w:bottom w:val="{kind}" w:sz="{s}" '
              'w:space="0" w:color="000000"/></w:tcBorders></w:tcPr>' + para(t(f'T {kind} sz {s}'), SINGLE) + '</w:tc>')
        rows += f'<w:tr><w:trPr><w:trHeight w:val="400" w:hRule="exact"/></w:trPr>{tc}{tc}</w:tr>'
    tbl = ('<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/></w:tblPr><w:tblGrid><w:gridCol w:w="4513"/>'
           f'<w:gridCol w:w="4513"/></w:tblGrid>{rows}</w:tbl>')
    return ''.join(out) + tbl + para(t('End.'))


def leaders():
    tab = '<w:tabs><w:tab w:val="right" w:leader="dot" w:pos="9026"/></w:tabs>'
    out = []
    for f, size in (('Aptos', 10), ('Aptos', 11), ('Aptos', 12), ('Times New Roman', 11), ('Times New Roman', 12)):
        r = face(f) + sz(size * 2)
        for n in (1, 2):
            out.append(para(t(f'Entry {n} {f} {size}', r) + f'<w:r><w:rPr>{r}</w:rPr><w:tab/></w:r>' + t(f'{n * 7}', r),
                            tab + SINGLE))
    return ''.join(out)


def cell_margins():
    out = []
    for m in (0, 15, 45, 57, 85, 100, 113, 144):
        mar = f'<w:tblCellMar><w:top w:w="{m}" w:type="dxa"/><w:bottom w:w="{m}" w:type="dxa"/></w:tblCellMar>'
        bd = ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>' for e in ('top', 'bottom'))
        out.append(f'<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/><w:tblBorders>{bd}</w:tblBorders>{mar}</w:tblPr>'
                   '<w:tblGrid><w:gridCol w:w="9026"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w="9026" w:type="dxa"/>'
                   f'</w:tcPr>{para(t(f"C margin {m}"), SINGLE)}</w:tc></w:tr></w:tbl>' + para(t(f'after {m}'), SINGLE))
    return ''.join(out)


def line_heights():
    out = []
    for f in ('Aptos', 'Times New Roman'):
        for size in (7, 8, 9, 10, 10.5, 11, 12, 13, 14, 15):
            r = face(f) + sz(int(size * 2))
            txt = ' '.join([f'H {f} {size} line text to wrap across three lines of the page.'] * 6)
            out.append(para(t(txt, r), SINGLE))
    return ''.join(out)


def font_sizes():
    out = []
    for f in ('Aptos', 'Times New Roman', 'Calibri'):
        for size in (7, 8, 9, 10, 10.5, 11, 11.5, 12, 14, 16):
            out.append(para(t(f'S {f} {size}', face(f) + sz(int(size * 2))), SINGLE))
    return ''.join(out)


FILES = [
    ('da01-borders', borders(), 'paragraph and cell bottom borders, w:sz 2..24, single and double'),
    ('da02-leaders', leaders(), 'dot leaders to a right tab at the margin, Aptos and Times New Roman'),
    ('da03-cell-margins', cell_margins(), 'one-row tables, cell top/bottom margins 0..144 twips'),
    ('da04-line-heights', line_heights(), 'three-line single-spaced paragraphs, 7..15 pt, Aptos and Times New Roman'),
    ('da05-font-sizes', font_sizes(), 'one line per size 7..16 in Aptos, Times New Roman, Calibri'),
]


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, body, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, body, '', False, False, None)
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


if __name__ == '__main__':
    build(sys.argv[1])
