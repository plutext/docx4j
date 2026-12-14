# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round labelcell: a list label wider than its hanging indent, in a table cell too narrow for the tab stop the
label's tab would go to. In the body Word sends the first line's text to the next tab stop after the label and leaves
the lines after it at w:ind left (the list-label-width golden; docx4j 1f8a2093e). In a narrow cell the next stop can
lie beyond the cell's right edge, with room for part of a word before it or none, or the label itself can be wider
than the cell: what Word does with the tab and the first word there had not been measured (real2 9838's golden shows
an empty numbered paragraph advanced to a stop past its cell; real2 13145's wide labels are in the body).

Each file is one indent shape at one compatibility mode, and holds one single-cell table a case, a caption line above
each ("c07 mid w100"). A case's paragraph is numbered from a level of its own whose label carries the case's number,
and its text is ten tokens T07a .. T07j, so the reader finds the label, the token starting the first line and the
tokens starting the lines after it by their text. Everything in a cell is Arial 10.

  indent    h1  w:ind left 720 hanging 720   the label at the cell's text edge, the body at 36 pt
            h2  left 720 hanging 360         the label at 18, the body at 36
            h0  left 720, no hanging         the label at 36, where the body is
            z0  no indent                    the label at the text edge, where the body is
            tb  left 720 hanging 360 and a paragraph tab stop at 108 pt
  label     short "N07" (18 pt: fits h1's hanging indent, the control), mid "N07.10.1" (41 pt),
            long "Clause N07.10.1" (75 pt); the level's w:suff is the default, a tab, and the level has no tab stop
  cell      the text width (the cell less its 5.4 pt margins): 180, 150, 130, 100, 80, 64 pt - from one which holds
            the stop and a few tokens after it down to one narrower than the long label
  mode      15 and 14

usage: word_label_cell_probes.py <staging dir>     (writes <staging>/labelcell/<file>/, .sha256, order, labelcell.tsv)
       word_label_cell_probes.py --flat <dir>        (the docx files alone, for a Word for Mac batch or a render)
       word_label_cell_probes.py --read <pdf dir> [names]
           per case, relative to the cell's text edge: the label's start and end, where the text on the label's line
           starts and what it is, and where the lines after it start and what each holds (a token less its number:
           "Ta" whole, "T" then "a" where Word broke it)
       word_label_cell_probes.py --compare <pdf dir A> <pdf dir B> [tolerance pt, default 0.5]
           the cases whose reading differs between the two"""
import hashlib, json, os, re, subprocess, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from word_defaults_probes import DECL, W
from word_tier2_probes import para, t, sz
from word_page_foot_ladder_probes import package

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'labelcell'
MARGIN = 72.0                                  # the page's left margin
CELL_MAR = 5.4                                 # a cell's left and right margin, 108 twips
ARIAL10 = '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/>' + sz(20)
INDENTS = {'h1': ('<w:ind w:left="720" w:hanging="720"/>', 'left 720 hanging 720'),
           'h2': ('<w:ind w:left="720" w:hanging="360"/>', 'left 720 hanging 360'),
           'h0': ('<w:ind w:left="720"/>', 'left 720, no hanging'),
           'z0': ('', 'no indent'),
           'tb': ('<w:tabs><w:tab w:val="left" w:pos="2160"/></w:tabs><w:ind w:left="720" w:hanging="360"/>',
                  'left 720 hanging 360, tab stop at 2160')}
LABELS = {'short': 'N{n:02d}', 'mid': 'N{n:02d}.10.%1', 'long': 'Clause N{n:02d}.10.%1'}
WIDTHS = (180, 150, 130, 100, 80, 64)
TOKENS = 'abcdefghij'


def cases(indent):
    """(n, label kind, text width) for a file: every label by every width"""
    return [(n, lab, w) for n, (lab, w) in enumerate(((lab, w) for lab in LABELS for w in WIDTHS), 1)]


def body(indent):
    out = []
    for n, lab, w in cases(indent):
        text = ' '.join(f'T{n:02d}{c}' for c in TOKENS)
        ppr = (f'<w:numPr><w:ilvl w:val="0"/><w:numId w:val="{n}"/></w:numPr>'
               + '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/>'
               + INDENTS[indent][0] + f'<w:rPr>{ARIAL10}</w:rPr>')
        # the schema's order: numPr, tabs, spacing, ind, rPr
        tabs = re.search(r'<w:tabs>.*?</w:tabs>', ppr)
        if tabs:
            ppr = ppr.replace(tabs.group(0), '').replace('<w:spacing', tabs.group(0) + '<w:spacing', 1)
        tcw = round((w + 2 * CELL_MAR) * 20)
        borders = ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                          for e in ('top', 'left', 'bottom', 'right'))
        out.append(para(t(f'c{n:02d} {lab} w{w}', sz(12)), '<w:spacing w:before="60" w:after="20"/>'))
        out.append(f'<w:tbl><w:tblPr><w:tblW w:w="{tcw}" w:type="dxa"/>'
                   f'<w:tblBorders>{borders}</w:tblBorders><w:tblLayout w:type="fixed"/>'
                   '<w:tblCellMar><w:left w:w="108" w:type="dxa"/><w:right w:w="108" w:type="dxa"/></w:tblCellMar>'
                   f'</w:tblPr><w:tblGrid><w:gridCol w:w="{tcw}"/></w:tblGrid><w:tr><w:tc><w:tcPr>'
                   f'<w:tcW w:w="{tcw}" w:type="dxa"/></w:tcPr>{para(t(text, ARIAL10), ppr)}</w:tc></w:tr></w:tbl>')
    out.append(para())
    return ''.join(out)


def numbering(indent):
    """A level of its own for each case: its label carries the case's number"""
    abstract, nums = [], []
    for n, lab, w in cases(indent):
        text = LABELS[lab].format(n=n)
        abstract.append(f'<w:abstractNum w:abstractNumId="{n}"><w:multiLevelType w:val="singleLevel"/>'
                        f'<w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="decimal"/><w:lvlText w:val="{text}"/>'
                        f'<w:lvlJc w:val="left"/><w:pPr>{INDENTS[indent][0]}</w:pPr><w:rPr>{ARIAL10}</w:rPr></w:lvl>'
                        '</w:abstractNum>')
        nums.append(f'<w:num w:numId="{n}"><w:abstractNumId w:val="{n}"/></w:num>')
    return f'{DECL}<w:numbering xmlns:w="{W}">' + ''.join(abstract) + ''.join(nums) + '</w:numbering>'


FILES = [(f'lc{k:02d}-{indent}-m{mode}', indent, mode,
          f'wide list labels in narrow cells: {INDENTS[indent][1]}; mode {mode}')
         for k, (mode, indent) in enumerate(((m, i) for m in (15, 14) for i in INDENTS), 1)]


def write(path, name, indent, mode, note):
    package(path, f'{name.split("-")[0]}: {note}', body(indent), mode, numbering(indent))


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order_, manifest = [], [], ['set\tfile\tnote\n']
    for name, indent, mode, note in FILES:
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        write(f, name, indent, mode, note)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order_.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{note}\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order_)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order_), 'files')


def flat(out):
    os.makedirs(out, exist_ok=True)
    for name, indent, mode, note in FILES:
        write(os.path.join(out, name + '.docx'), name, indent, mode, note)
    print(len(FILES), 'files in', out)


def pdf_words(pdf):
    """Every word of the PDF in pdftotext's order: (page, top, x0, x1, text). pdftotext keeps a glyph drawn outside
    the cell's clip, which mutool's text device drops"""
    x = subprocess.run(['pdftotext', '-bbox', pdf, '-'], capture_output=True, text=True).stdout
    out = []
    for p, page in enumerate(re.split(r'<page ', x)[1:], 1):
        for m in re.finditer(r'<word xMin="([0-9.]+)" yMin="([0-9.]+)" xMax="([0-9.]+)" yMax="[0-9.]+">([^<]*)</word>', page):
            text = m.group(4).replace('&amp;', '&').replace('&lt;', '<').replace('&gt;', '>').replace('&quot;', '"')
            out.append((p, float(m.group(2)), float(m.group(1)), float(m.group(3)), text))
    return out


def reading(pdf):
    """{case: (caption, label x0, label x1, [(x of the line's first word after any label, its text)])}: the label and
    each line of the case's cell, x from the cell's text edge. A line's text is its words less the case's number,
    so a whole token reads "Ta" and one Word broke after its first letter "T" then "a"."""
    # a table with no w:tblInd: from mode 15 its edge is on the page margin and the cell's text a cell margin in;
    # before that the text is on the page margin
    edge = MARGIN + (0.0 if '-m14' in os.path.basename(pdf) else CELL_MAR)
    ws = sorted(pdf_words(pdf), key=lambda w: (w[0], round(w[1] / 3), w[2]))
    # by place, not by pdftotext's order: it reads a glyph beyond the cell's edge as a column of its own.  A caption
    # is "c07" at the page margin with its kind and width after it on the line
    caps = [k for k, w in enumerate(ws) if re.fullmatch(r'c\d\d', w[4]) and abs(w[2] - MARGIN) < 1 and k + 2 < len(ws)
            and ws[k + 1][4] in LABELS and re.fullmatch(r'w\d+', ws[k + 2][4])]
    out = {}
    for i, k in enumerate(caps):
        n = int(ws[k][4][1:])
        cell = ws[k + 3:caps[i + 1] if i + 1 < len(caps) else len(ws)]
        lines = []
        for w in cell:
            if lines and lines[-1][0][0] == w[0] and abs(lines[-1][0][1] - w[1]) < 3:
                lines[-1].append(w)
            else:
                lines.append([w])
        if not lines:
            out[n] = None
            continue
        # the label: the first line's words up to the first which is (part of) a token
        is_label = lambda w: w[4] == 'Clause' or w[4].startswith('N')
        lab = []
        for w in lines[0]:
            if not is_label(w) and not (lab and re.fullmatch(r'[0-9.]+', w[4]) and w[2] - lab[-1][3] < 1):
                break
            lab.append(w)
        if not lab:
            out[n] = None
            continue
        rows = []
        for j, line in enumerate(lines):
            rest = line[len(lab):] if j == 0 else line
            if rest:
                text = ' '.join(re.sub(r'\d', '', w[4]) for w in rest)
                rows.append((round(rest[0][2] - edge, 2), text, j == 0))
        out[n] = (f'{ws[k][4]} {ws[k + 1][4]} {ws[k + 2][4]}', round(lab[0][2] - edge, 2), round(lab[-1][3] - edge, 2), rows)
    return out


def show(r):
    if r is None:
        return 'not found'
    cap, x0, x1, rows = r
    width = float(cap.split(' w')[1])
    first = [(x, s) for x, s, on in rows if on]
    after = sorted({x for x, s, on in rows if not on})
    one = (f'label line: text at {first[0][0]:6.2f}{" PAST THE CELL" if first[0][0] > width else ""} "{first[0][1]}"'
           if first else 'label line: no text')
    return (f'label {x0:6.2f}..{x1:6.2f}{" wider than the cell" if x1 > width + 0.5 else ""}  {one}  '
            f'then at {"/".join(f"{a:.2f}" for a in after) or "-"}: ' + ' | '.join(s for x, s, on in rows if not on))


def pdfs(d, names=()):
    return [f for f in sorted(os.listdir(d)) if f.endswith('.pdf') and not f.startswith('._') and f.startswith('lc')
            and (not names or any(f.startswith(n) for n in names))]


def read(pdf_dir, names):
    for f in pdfs(pdf_dir, names):
        print(f'== {f}')
        for n, r in reading(os.path.join(pdf_dir, f)).items():
            print(f'   {r[0] if r else f"c{n:02d}":16s} {show(r)}')


def compare(a, b, tol):
    """The cases which differ: another number of lines, a line's text, or a line's start by more than the tolerance
    (the label's start and each line's, each measured from the label line's first x so a constant shift of the table
    between the two is not counted)"""
    same = differ = 0
    for f in pdfs(a):
        if not os.path.exists(os.path.join(b, f)):
            continue
        ra, rb = reading(os.path.join(a, f)), reading(os.path.join(b, f))
        head = False
        for n in ra:
            x, y = ra[n], rb.get(n)
            ok = x is not None and y is not None and len(x[3]) == len(y[3]) and all(
                p[1] == q[1] and p[2] == q[2] and abs((p[0] - x[1]) - (q[0] - y[1])) <= tol for p, q in zip(x[3], y[3]))
            if ok:
                same += 1
                continue
            differ += 1
            if not head:
                print(f'== {f}')
                head = True
            print(f'   {x[0] if x else f"c{n:02d}":16s} A {show(x)}\n   {"":16s} B {show(y)}')
    print(f'{same} cases the same within {tol} pt, {differ} differ')


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    elif sys.argv[1] == '--compare':
        compare(sys.argv[2], sys.argv[3], float(sys.argv[4]) if len(sys.argv) > 4 else 0.5)
    elif sys.argv[1] == '--flat':
        flat(sys.argv[2])
    else:
        build(sys.argv[1])
