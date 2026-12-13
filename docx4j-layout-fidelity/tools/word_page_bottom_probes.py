# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round pagebottom: when does Word carry a paragraph's last line to the next page (Jason, 2026-12-14: "start:
Bottom-of-page fit: Word is stricter than us (bench 8f36ed144a). A probe is proposed."). On that document's page 1
Word for Mac carries a three-line list paragraph (Calibri 11, w:line 269, w:after 41) whose third line clears the
bottom margin by 1.6 to 2.2 pt by docx4j's arithmetic, and docx4j sets it. What Word counts at the page's foot is not
known: the last line's ink, its whole line (the leading its spacing adds below the text), or the paragraph's space
after as well.

Each file is one case; each of its pages from the second on is one STEP. A step's page holds
  a head line   "H<k> d<nominal>"          exact 20 pt, with a page break before
  a spacer      "s<k>"                     one exact line, as tall as the step needs
  the test paragraph                       "T<k> L1 <d>" [line break "T<k> L2 <d>", "T<k> L3 <d>"; the breaks are
                                           runs of the paragraph's own face and size]
and nothing else, so the test paragraph is either on its head's page or carried to a page of its own. The spacer is
sized to put the foot of the test paragraph's last line - its top plus n line heights, by Word's line metrics - at the
nominal distance d from the bottom margin (negative: inside it), in steps of 0.4 pt from 4 pt inside to 2.4 pt over.
Where the paragraph has space after there is a second window about the place its space after would reach the margin
(for 41 twips one run covers both). Exact lines are what both Word and docx4j set to the twip, so the steps are true
to 0.05 pt; the reader works from the measured baselines in any case.

  face      Aptos 12 (Word 365's Normal), and Calibri 11, the bench document's
  lines     w:line 240 (single), 269 (the document's 1.12), 276 (1.15), auto
  after     0, 41 (the document's list items), 240 twips
  kind      1line; 3line with w:widowControl (the whole paragraph goes or stays: the fit of its last line, with widow
            and orphan control in play); 3line with w:widowControl off (each line by itself, with a further window a
            line's height on, where the second line is at the margin: not a last line, no space after to count, and
            another line's leading below it); list (numbered, hanging, as the document's)

Reading it: where the last fitting step and the first carried one fall says what Word measures - d about 0 if the
whole line must fit, about the leading higher if only the ink must, about the space after lower if that counts.

A4, margins 72, mode 15, a plain save round.

usage: word_page_bottom_probes.py <staging dir>   (writes <staging>/pagebottom/<file>/, .sha256, order, pagebottom.tsv)
       word_page_bottom_probes.py --read <pdf dir> [names]
           per probe and step: the page each test line is on against its head's, the last line's baseline and its
           distance above the bottom margin; then the last step set and the first carried, per line"""
import hashlib, json, os, re, subprocess, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, sz

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'pagebottom'
PAGE_H, MARGIN = 841.9, 72.0
BOTTOM = PAGE_H - MARGIN                      # the bottom margin's edge, from the page's top
HEAD = 20.0                                   # the head line, exact
# Word's single line height per point of size (docx4j WordLineMetrics: hhea ascent + descent + line gap)
SINGLE = {'Aptos': 1.220703125, 'Calibri': 1.220703125}
FACES = {'aptos': ('Aptos', 12), 'calibri': ('Calibri', 11)}


def exact(pt):
    return f'<w:spacing w:before="0" w:after="0" w:line="{round(pt * 20)}" w:lineRule="exact"/>'


def rpr(face, size):
    return f'<w:rFonts w:ascii="{face}" w:hAnsi="{face}" w:cs="{face}"/>' + sz(size * 2)


def steps(after_twips, line_before=0.0):
    """The nominal distances of the last line's foot from the bottom margin, in tenths of a point; with line_before
    (a line's height), a further window where the line before the last is at the margin"""
    a = round(after_twips / 2)                # the space after, in tenths
    if a > 60:                                # a second window where the space after would reach the margin
        out = [d - a for d in range(-24, 28, 4)] + list(range(-24, 28, 4))
    elif a > 0:                               # one run covering both
        out = list(range(-40 - 4 * ((a + 3) // 4), 28, 4))
    else:
        out = list(range(-40, 28, 4))         # -4.0 .. +2.4
    if line_before:
        out += [d + round(line_before * 10) for d in range(-40, 28, 4)]
    return out


def body(face_key, lines, line, after, widow, numbered):
    face, size = FACES[face_key]
    lh = SINGLE[face] * size * line / 240.0
    r = rpr(face, size)
    out = []
    for k, d10 in enumerate(steps(after, lh if lines > 1 and not widow else 0.0), 1):
        d = d10 / 10.0
        spacer = BOTTOM + d - MARGIN - HEAD - lines * lh
        out.append(para(t(f'H{k} d{d:+.1f}'), '<w:pageBreakBefore/>' + exact(HEAD)))
        out.append(para(t(f's{k}', sz(12)), exact(spacer)))
        runs = ''.join(((f'<w:r><w:rPr>{r}</w:rPr><w:br/></w:r>' if j else '') + t(f'T{k} L{j + 1} {d:+.1f}', r)) for j in range(lines))
        ppr = ((T.numpr(1) + '<w:ind w:left="720" w:hanging="360"/>') if numbered else '') \
            + f'<w:widowControl{"" if widow else " w:val=" + chr(34) + "0" + chr(34)}/>' \
            + f'<w:spacing w:before="0" w:after="{after}" w:line="{line}" w:lineRule="auto"/>' \
            + f'<w:rPr>{r}</w:rPr>'
        out.append(para(runs, order(ppr)))
    return ''.join(out)


def order(ppr):
    """The paragraph properties in the schema's order: widowControl, numPr, spacing, ind, rPr"""
    pick = lambda tag: ''.join(re.findall(rf'<w:{tag}(?: [^>]*)?/>|<w:{tag}>.*?</w:{tag}>', ppr))
    return ''.join(pick(tag) for tag in ('pageBreakBefore', 'widowControl', 'numPr', 'spacing', 'ind', 'rPr'))


def case(n, face, kind, line, after):
    lines = 1 if kind in ('1line', 'list1') else 3
    widow = kind != '3nowidow'
    numbered = kind.startswith('list')
    words = {'1line': 'one line', '3line': 'three lines, widow control', '3nowidow': 'three lines, no widow control',
             'list1': 'a list item of one line', 'list3': 'a list item of three lines, widow control'}[kind]
    name = f'pb{n:02d}-{face}-{kind}-l{line}-a{after}'
    note = f'{FACES[face][0]} {FACES[face][1]}, {words}, w:line {line}, w:after {after}'
    return name, body(face, lines, line, after, widow, numbered), note, numbered


CASES = (
    # one line: the plain fit, three line spacings by three spaces after
    [('aptos', '1line', line, after) for line in (240, 269, 276) for after in (0, 41, 240)]
    # three lines, widow control: the whole paragraph
    + [('aptos', '3line', 269, 0), ('aptos', '3line', 269, 41), ('aptos', '3line', 269, 240),
       ('aptos', '3line', 240, 41), ('aptos', '3line', 276, 41)]
    # three lines, no widow control: each line by itself
    + [('aptos', '3nowidow', 269, 0), ('aptos', '3nowidow', 269, 41), ('aptos', '3nowidow', 269, 240),
       ('aptos', '3nowidow', 240, 0)]
    # list items
    + [('aptos', 'list1', 269, 41), ('aptos', 'list3', 269, 41)]
    # the bench document's face and settings
    + [('calibri', '1line', 269, 0), ('calibri', '1line', 269, 41), ('calibri', '3line', 269, 41),
       ('calibri', '3nowidow', 269, 41), ('calibri', 'list3', 269, 41)]
)
FILES = [case(n, *c) for n, c in enumerate(CASES, 1)]


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order_, manifest = [], [], ['set\tfile\tnote\n']
    for name, body_xml, note, numbered in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, body_xml, '', numbered, False, None)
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


def pdf_lines(pdf):
    """Every text line of the PDF: (page, baseline, text)"""
    st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, text=True).stdout
    out = []
    for p, page in enumerate(re.split(r'<page ', st)[1:], 1):
        for m in re.finditer(r'<line [^>]*>(.*?)</line>', page, re.S):
            ch = [dict(re.findall(r'(\w+)="([^"]*)"', tag)) for tag in re.findall(r'<char ([^>]*)>', m.group(1))]
            ch = [c for c in ch if 'y' in c and 'c' in c]
            if ch:
                out.append((p, float(ch[0]['y']), ''.join(c['c'] for c in ch).strip()))
    return out


def read(pdf_dir, names):
    """Per probe and step: where each test line landed; then, per line, the last step set and the first carried"""
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if names and not any(f.startswith(n) for n in names):
            continue
        heads, tests = {}, {}
        for p, y, text in pdf_lines(os.path.join(pdf_dir, f)):
            # (a list item's number may be drawn as part of the line or as a line of its own)
            m = re.search(r'\bH(\d+) d([+-][0-9.]+)', text)
            if m:
                heads[int(m.group(1))] = (p, float(m.group(2)))
            for m in re.finditer(r'\bT(\d+) L(\d) ([+-][0-9.]+)', text):
                tests[(int(m.group(1)), int(m.group(2)))] = (p, y)
        n = max((j for _, j in tests), default=0)
        print(f'== {f}: {len(heads)} steps, {n} line(s) to the test paragraph')
        last_set, first_carried = {}, {}
        for k in sorted(heads):
            hp, d = heads[k]
            cells = []
            for j in range(1, n + 1):
                if (k, j) not in tests:
                    cells.append(f'L{j} ?')
                    continue
                p, y = tests[(k, j)]
                on = p == hp
                cells.append(f'L{j} {"set    " if on else "carried"} {y:7.2f}' + (f' ({BOTTOM - y:5.2f} above the margin)' if on else ''))
                if on:
                    last_set[j] = (d, y)
                elif j not in first_carried:
                    first_carried[j] = d
            print(f'   step {k:2d} d {d:+5.1f}: ' + '; '.join(cells))
        for j in range(1, n + 1):
            if j in last_set and j in first_carried:
                d, y = last_set[j]
                print(f'   L{j}: set to d {d:+.1f} (baseline {y:.2f}, {BOTTOM - y:.2f} above the margin), carried from d {first_carried[j]:+.1f}')
            elif j in last_set:
                print(f'   L{j}: set at every step (the last: d {last_set[j][0]:+.1f}, baseline {last_set[j][1]:.2f})')
            elif j in first_carried:
                print(f'   L{j}: carried at every step (from d {first_carried[j]:+.1f})')


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    else:
        build(sys.argv[1])
