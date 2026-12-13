# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round printerscale: is the ~1.0003 scale of Word's PDFs (every position docx4j's times about 1.0003 from the
page's top left; seen in rounds exactgrid and exactcompat and the probe pagebreak-paragraph-compat14) the default
printer's? Jason, 2026-12-14: "could the drift be a rounding error related to 300dpi default printer (grid)?", then
"yes, and if it comes down to it, there are a bunch of printers we can test against".

Each probe is one page: 32 paragraphs of Courier New 12 pt on exact 18 pt lines, each "L<n>" at the left margin
and, right-aligned in the same paragraph's tab stop at the right margin, "R<n>" - so the left and right margins and
32 baselines are read on one page - then a right-aligned paragraph "END" on an auto line.

  ps01  A4 (11906 x 16838 twips: not whole 600 dpi dots, 4960.6 x 7015.8)
  ps02  Letter (12240 x 15840 twips: whole dots at 300 and 600 dpi, 5100 x 6600)

Margins 72 pt. Mode 15. Each is meant to be printed through more than one printer (the bridge's default, the
golden printer, and others), the same file each time.

usage: word_printer_scale_probes.py <staging dir>   (writes <staging>/printerscale/<file>/, .sha256, order, .tsv)
       word_printer_scale_probes.py --fit <pdf>...  (fits y = s * y_ideal and x = s * x_ideal over the page)"""
import hashlib, json, os, re, subprocess, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'printerscale'
COURIER = '<w:rFonts w:ascii="Courier New" w:hAnsi="Courier New" w:cs="Courier New"/><w:sz w:val="24"/>'
N = 32


def body(text_width_twips):
    tab = f'<w:tabs><w:tab w:val="right" w:pos="{text_width_twips}"/></w:tabs>'
    sp = '<w:spacing w:before="0" w:after="0" w:line="360" w:lineRule="exact"/>'
    out = []
    for i in range(1, N + 1):
        out.append(para(t(f'L{i:02d}', COURIER) + f'<w:r><w:rPr>{COURIER}</w:rPr><w:tab/></w:r>' + t(f'R{i:02d}', COURIER),
                        tab + sp))
    out.append(para(t('END', COURIER), '<w:jc w:val="right"/>'))
    return ''.join(out)


A4 = '<w:pgSz w:w="11906" w:h="16838"/>'
LETTER = '<w:pgSz w:w="12240" w:h="15840"/>'
FILES = [
    ('ps01-a4', body(11906 - 2880), None, 'A4, 32 exact 18 pt lines, L at the left margin, R at the right'),
    ('ps02-letter', body(12240 - 2880), LETTER, 'Letter, 32 exact 18 pt lines, L at the left margin, R at the right'),
]


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, b, size, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, b, '', False, False, None)
        if size:
            set_size(f, size)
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


def set_size(path, size):
    """Replace the package's A4 w:pgSz"""
    import zipfile
    src = zipfile.ZipFile(path)
    items = [(i, src.read(i.filename)) for i in src.infolist()]
    src.close()
    with zipfile.ZipFile(path, 'w') as z:
        for info, data in items:
            if info.filename == 'word/document.xml':
                s = data.decode('utf-8')
                assert s.count(A4) == 1
                data = s.replace(A4, size).encode('utf-8')
            z.writestr(info, data)


def fit(pdfs):
    """For each PDF: the MediaBox; the L lines' baselines against 72 + 18 (n - 1) + 0.8 * 18 below the label's block
    (the first L line's baseline taken as given, so the fit reads the pitch), and the L and R x extents"""
    for p in pdfs:
        st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', p, '1'], capture_output=True, text=True).stdout
        mb = re.search(r'Page size:\s*(.*)', subprocess.run(['pdfinfo', p], capture_output=True, text=True).stdout).group(1)
        ls, rs = {}, {}
        for m in re.finditer(r'<line [^>]*>(.*?)</line>', st, re.S):
            ch = [dict(re.findall(r'(\w+)="([^"]*)"', x)) for x in re.findall(r'<char ([^>]*)>', m.group(1))]
            ch = [c for c in ch if 'y' in c and 'c' in c]
            text = ''.join(c['c'] for c in ch)
            for mm in re.finditer(r'([LR])(\d\d)', text):
                c = ch[mm.start()]
                (ls if mm.group(1) == 'L' else rs)[int(mm.group(2))] = (float(c['x']), float(c['y']))
        n = sorted(ls)
        if len(n) < 2:
            print(p, 'no L lines'); continue
        pitch = (ls[n[-1]][1] - ls[n[0]][1]) / (n[-1] - n[0])
        print(f'{os.path.basename(p)}: MediaBox {" ".join(mb.split())}; L lines {len(n)}, pitch {pitch:.5f} '
              f'(x 18 = {pitch / 18:.6f}); first L y {ls[n[0]][1]:.3f} x {ls[n[0]][0]:.3f}; '
              f'last R x {rs[max(rs)][0]:.3f}' if rs else '')


if __name__ == '__main__':
    if sys.argv[1] == '--fit':
        fit(sys.argv[2:])
    else:
        build(sys.argv[1])
