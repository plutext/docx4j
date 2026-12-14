# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round footladder: how exactly Word fits a paragraph's last line at the foot of a page. The round pagebottom
(word_page_bottom_probes.py) found what Word counts - the last line's single height, the leading a multiple adds and
the space after hanging over the margin - in steps of 0.4 pt: set at a nominal +0.0, carried at +0.4. Bench redline
a1899173ff's page 6 falls inside that step: by docx4j's arithmetic its last paragraph's second line ends 0.002 pt
above the bottom margin (baseline 768.667, descent 2.331, margin 771.0), docx4j sets it and Word for Mac carries the
paragraph. Word's PDF draws each baseline on a 1/300 in dot, so it cannot say by how much Word's page is the taller:
read against docx4j's exact baselines, its Times New Roman lines are 0.131 to 0.139 pt lower at the head of the page
and 0.140 to 0.176 at its foot, a difference of 0.001 to 0.045 pt. This round asks where Word's edge is inside the
0.4 pt, and in what unit Word adds line heights up.

Each file is one case; each of its pages from the second on is one STEP, as in pagebottom:
  a head line   "H<k> d<nominal>"       exact 20 pt, with a page break before
  a spacer      "s<k>"                  one exact line, a whole number of twips
  fillers       "f"                     m single lines at the font's own height (the fine ladders only)
  the test paragraph                    "T<k> L1 <d>" [line break "T<k> L2 <d>"]
d is the distance of the foot of the test paragraph's last line - its top, the lines before it at their spacing and
the last at its single height - past the bottom margin, by exact arithmetic on the fonts' hhea heights.

  coarse ladders   the spacer steps a twip at a time, so d steps 0.05 pt from -0.30 to +0.30 (and a residue, the
                   same at every step, which is the font heights' part of a twip)
  exact controls   the test line itself of an exact or an at-least height, a whole number of twips: d is a whole
                   number of twips, and one step is at 0.00 exactly
  fine ladders     the spacer is fixed to the twip and the number of filler lines m steps: Arial 11's single height
                   is 12.6489 pt, 0.0011 short of a twip, so m lines step d by 0.0011 pt; Times New Roman 14 at 1.5
                   lines by 0.0021; Calibri 11 by 0.0277 less a twip, or 0.0054 between its residues; Arial 11 at
                   w:line 259 with w:after 160 (Normal's, the bench page's) by 0.0003. One file has d
                   in (0, +0.05], its twin in (-0.05, 0]. If Word adds heights exactly and its edge is d = 0, every
                   step of the first is carried and every step of the second set; an edge inside a file gives Word's
                   tolerance; a file whose steps go set, carried, set says Word rounds a line's height (to the twip,
                   or to a device dot) before adding it.

A4, margins 72, mode 15, a plain save round.

usage: word_page_foot_ladder_probes.py <staging dir>   (writes <staging>/footladder/<file>/, .sha256, order, tsv)
       word_page_foot_ladder_probes.py --flat <dir>      (the docx files alone, for a Word for Mac batch or a render)
       word_page_foot_ladder_probes.py --read <pdf dir> [names]
           per probe and step: d, the page of each test line against its head's, the baseline; then the edge"""
import hashlib, json, math, os, re, subprocess, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from word_defaults_probes import DECL, W, R, REL, CT_MAIN, CT_STYLES, CT_SETTINGS, CT_THEME, THEMES, styles
from word_tier2_probes import para, t, sz

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'footladder'
CT_NUMBERING = 'application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml'
BODY_TW = 16838 - 2 * 1440                    # the body's height, twips
HEAD_TW = 400                                 # the head line, exact 20 pt
# Word's single line height per point of size: hhea ascent + descent + line gap over the em
SINGLE = {'Arial': 2355 / 2048, 'Times New Roman': 2355 / 2048, 'Calibri': 2500 / 2048, 'Aptos': 2500 / 2048}


def package(path, title, body_xml, mode=15, numbering_xml=None, sect=None):
    """A docx of Word 365's default styles and theme, at a compatibility mode, with an optional numbering part"""
    ct = [f'<Override PartName="/word/document.xml" ContentType="{CT_MAIN}"/>',
          f'<Override PartName="/word/styles.xml" ContentType="{CT_STYLES}"/>',
          f'<Override PartName="/word/settings.xml" ContentType="{CT_SETTINGS}"/>',
          f'<Override PartName="/word/theme/theme1.xml" ContentType="{CT_THEME}"/>']
    rels = [f'<Relationship Id="rId1" Type="{REL}styles" Target="styles.xml"/>',
            f'<Relationship Id="rId2" Type="{REL}settings" Target="settings.xml"/>',
            f'<Relationship Id="rId3" Type="{REL}theme" Target="theme/theme1.xml"/>']
    if numbering_xml:
        ct.append(f'<Override PartName="/word/numbering.xml" ContentType="{CT_NUMBERING}"/>')
        rels.append(f'<Relationship Id="rId4" Type="{REL}numbering" Target="numbering.xml"/>')
    sect = sect or ('<w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" '
                    'w:left="1440" w:header="708" w:footer="708" w:gutter="0"/>')
    doc = (f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}"><w:body>'
           + para(t(title), '<w:spacing w:after="160"/>') + body_xml
           + f'<w:sectPr>{sect}</w:sectPr></w:body></w:document>')
    settings = (f'{DECL}<w:settings xmlns:w="{W}"><w:compat><w:compatSetting w:name="compatibilityMode" '
                f'w:uri="http://schemas.microsoft.com/office/word" w:val="{mode}"/></w:compat></w:settings>')
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 14, 0, 0, 0))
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
        entry('word/styles.xml', styles('word365'))
        entry('word/settings.xml', settings)
        entry('word/theme/theme1.xml', open(os.path.join(THEMES, 'theme-2023.xml'), encoding='utf-8').read())
        if numbering_xml:
            entry('word/numbering.xml', numbering_xml)


def rpr(face, size):
    return f'<w:rFonts w:ascii="{face}" w:hAnsi="{face}" w:cs="{face}"/>' + sz(round(size * 2))


def spacing(line, rule='auto', after=0):
    return f'<w:spacing w:before="0" w:after="{after}" w:line="{line}" w:lineRule="{rule}"/>'


class Test:
    """The test paragraph: n lines of a face and size at w:line by a rule, with a space after"""

    def __init__(self, face, size, lines=1, line=240, rule='auto', after=0):
        self.face, self.size, self.lines, self.line, self.rule, self.after = face, size, lines, line, rule, after
        self.single = SINGLE[face] * size

    def height(self):
        """From its top to the foot of its last line, the last line counted at what must fit: its single height
        under a multiple, its whole height where the rule is exact or at-least"""
        if self.rule == 'auto':
            return (self.lines - 1) * self.single * self.line / 240.0 + self.single
        whole = self.line / 20.0 if self.rule == 'exact' else max(self.line / 20.0, self.single)
        return self.lines * whole

    def xml(self, k, label):
        r = rpr(self.face, self.size)
        runs = ''.join(((f'<w:r><w:rPr>{r}</w:rPr><w:br/></w:r>' if j else '') + t(f'T{k} L{j + 1} {label}', r))
                       for j in range(self.lines))
        return para(runs, '<w:widowControl/>' + spacing(self.line, self.rule, self.after) + f'<w:rPr>{r}</w:rPr>')

    def words(self):
        n = 'one line' if self.lines == 1 else f'{self.lines} lines, widow control'
        return f'{self.face} {self.size:g}, {n}, w:line {self.line} {self.rule}, w:after {self.after}'


def filler(fill):
    """A filler line's height: fill is (face, size, w:line) or (face, size, w:line, w:after)"""
    return SINGLE[fill[0]] * fill[1] * fill[2] / 240.0 + (fill[3] / 20.0 if len(fill) > 3 else 0.0)


def step(k, test, spacer_tw, fill=None, m=0):
    """A step's page and its d: fill is (face, size, w:line[, w:after]) for the m one-line filler paragraphs"""
    used = HEAD_TW / 20.0 + spacer_tw / 20.0 + test.height()
    fillers = ''
    if fill and m:
        used += m * filler(fill)
        r = rpr(fill[0], fill[1])
        fillers = para(t('f', r), spacing(fill[2], after=fill[3] if len(fill) > 3 else 0) + f'<w:rPr>{r}</w:rPr>') * m
    d = used - BODY_TW / 20.0
    label = f'{d:+.4f}'
    xml = (para(t(f'H{k} d{label}'), '<w:pageBreakBefore/>' + spacing(HEAD_TW, 'exact'))
           + para(t(f's{k}', sz(12)), spacing(spacer_tw, 'exact')) + fillers + test.xml(k, label))
    return xml, d


def spacer_for(test, target, fill=None, m=0, up=False):
    """The spacer, in twips, which puts d nearest the target; with up, the least d above it"""
    rest = HEAD_TW / 20.0 + test.height() + (m * filler(fill) if fill and m else 0.0)
    x = (BODY_TW / 20.0 + target - rest) * 20.0
    return math.floor(x + 1e-9) + 1 if up else round(x)


def coarse(test):
    """d from -0.30 to +0.30 a twip at a time"""
    base = spacer_for(test, 0.0)
    return ''.join(step(k, test, base + i)[0] for k, i in enumerate(range(-6, 7), 1))


def fine(test, fill, count, positive):
    """m = 0 .. count filler lines, each step's spacer the one which leaves d in (0, +0.05] (positive) or in
    (-0.05, 0]"""
    out = []
    for k, m in enumerate(range(count + 1), 1):
        s = spacer_for(test, 0.0, fill, m, up=True) - (0 if positive else 1)
        out.append(step(k, test, s, fill, m)[0])
    return ''.join(out)


ARIAL1 = Test('Arial', 11)
DOCS = Test('Arial', 11, lines=2, line=288, after=240)       # a1899173ff's paragraph (style Paragraph)
FILES = [
    ('fk01-coarse-arial11-1line', coarse(ARIAL1), 'coarse: ' + ARIAL1.words()),
    ('fk02-coarse-arial11-2line-l288-a240', coarse(DOCS), 'coarse: ' + DOCS.words() + " (the bench document's)"),
    ('fk03-coarse-aptos12-1line', coarse(Test('Aptos', 12)), 'coarse: ' + Test('Aptos', 12).words()),
    ('fk04-coarse-tnr14-1line-l360', coarse(Test('Times New Roman', 14, line=360)),
     'coarse: ' + Test('Times New Roman', 14, line=360).words()),
    ('fk05-coarse-arial11-exact13', coarse(Test('Arial', 11, line=260, rule='exact')),
     'exact control: ' + Test('Arial', 11, line=260, rule='exact').words() + '; d a whole number of twips'),
    ('fk06-coarse-arial11-atleast15', coarse(Test('Arial', 11, line=300, rule='atLeast')),
     'exact control: ' + Test('Arial', 11, line=300, rule='atLeast').words() + '; d a whole number of twips'),
    ('fk07-fine-pos-arial11-fill-arial11', fine(ARIAL1, ('Arial', 11, 240), 46, True),
     'fine, d in (0, +0.05]: ' + ARIAL1.words() + '; 0 to 46 Arial 11 single filler lines'),
    ('fk08-fine-neg-arial11-fill-arial11', fine(ARIAL1, ('Arial', 11, 240), 46, False),
     'fine, d in (-0.05, 0]: ' + ARIAL1.words() + '; 0 to 46 Arial 11 single filler lines'),
    ('fk09-fine-pos-2line-fill-tnr14-l360', fine(DOCS, ('Times New Roman', 14, 360), 24, True),
     'fine, d in (0, +0.05]: ' + DOCS.words() + '; 0 to 24 Times New Roman 14 filler lines at w:line 360'),
    ('fk10-fine-neg-2line-fill-tnr14-l360', fine(DOCS, ('Times New Roman', 14, 360), 24, False),
     'fine, d in (-0.05, 0]: ' + DOCS.words() + '; 0 to 24 Times New Roman 14 filler lines at w:line 360'),
    ('fk11-fine-pos-arial11-fill-calibri11', fine(ARIAL1, ('Calibri', 11, 240), 18, True),
     'fine, d in (0, +0.05]: ' + ARIAL1.words() + '; 0 to 18 Calibri 11 single filler lines'),
    ('fk12-fine-neg-arial11-fill-calibri11', fine(ARIAL1, ('Calibri', 11, 240), 18, False),
     'fine, d in (-0.05, 0]: ' + ARIAL1.words() + '; 0 to 18 Calibri 11 single filler lines'),
    # the bench page's own arithmetic: Normal's lines (Arial 11 at w:line 259 is 13.650299 pt, w:after 160), which a
    # layout in whole millipoints makes 13.650, 0.0003 short a line
    ('fk13-fine-pos-arial11-fill-arial11-l259-a160', fine(ARIAL1, ('Arial', 11, 259, 160), 30, True),
     'fine, d in (0, +0.05]: ' + ARIAL1.words() + '; 0 to 30 Arial 11 filler lines at w:line 259, w:after 160'),
    ('fk14-fine-neg-arial11-fill-arial11-l259-a160', fine(ARIAL1, ('Arial', 11, 259, 160), 30, False),
     'fine, d in (-0.05, 0]: ' + ARIAL1.words() + '; 0 to 30 Arial 11 filler lines at w:line 259, w:after 160'),
]


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order_, manifest = [], [], ['set\tfile\tnote\n']
    for name, body_xml, note in FILES:
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, f'{name.split("-")[0]}: {note}', body_xml)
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
    for name, body_xml, note in FILES:
        package(os.path.join(out, name + '.docx'), f'{name.split("-")[0]}: {note}', body_xml)
    print(len(FILES), 'files in', out)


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
    """Per probe and step: where the test paragraph landed; then the edge, or each change of verdict"""
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if names and not any(f.startswith(n) for n in names):
            continue
        heads, tests = {}, {}
        for p, y, text in pdf_lines(os.path.join(pdf_dir, f)):
            m = re.search(r'\bH(\d+) d([+-][0-9.]+)', text)
            if m:
                heads[int(m.group(1))] = (p, float(m.group(2)))
            for m in re.finditer(r'\bT(\d+) L(\d) ([+-][0-9.]+)', text):
                tests[(int(m.group(1)), int(m.group(2)))] = (p, y)
        n = max((j for _, j in tests), default=0)
        if not heads:
            continue
        print(f'== {f}: {len(heads)} steps, {n} line(s) to the test paragraph')
        verdicts = []
        for k in sorted(heads):
            hp, d = heads[k]
            if (k, n) not in tests:
                print(f'   step {k:2d} d {d:+.4f}: ?')
                continue
            p, y = tests[(k, n)]
            on = p == hp
            verdicts.append((d, on, k))
            print(f'   step {k:2d} d {d:+.4f}: {"set    " if on else "carried"} last baseline {y:7.2f}')
        by_d = sorted(verdicts)
        sets = [d for d, on, _ in by_d if on]
        carried = [d for d, on, _ in by_d if not on]
        if sets and carried and max(sets) < min(carried):
            print(f'   edge: set to d {max(sets):+.4f}, carried from d {min(carried):+.4f}')
        elif not carried:
            print(f'   set at every step (d {min(sets):+.4f} .. {max(sets):+.4f})')
        elif not sets:
            print(f'   carried at every step (d {min(carried):+.4f} .. {max(carried):+.4f})')
        else:
            print('   no single edge: by d, ' + ' '.join(f'{d:+.4f}{"s" if on else "C"}' for d, on, _ in by_d))


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    elif sys.argv[1] == '--flat':
        flat(sys.argv[2])
    else:
        build(sys.argv[1])
