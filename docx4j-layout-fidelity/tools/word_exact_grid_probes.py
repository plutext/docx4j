# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round exactgrid (Jason, 2026-12-14: "please look into: exact line spacing puts the baseline 0.3-0.5pt off in
every probe; docGrid with no w:type is unprobed"). Two families:

  ex   where Word sets an exact line's baseline. One file per face (Aptos, Calibri, Times New Roman, Arial, Cambria,
       Courier New, Georgia, Segoe UI). Page 1 holds the label; every measured paragraph starts a page of its own
       (w:pageBreakBefore, before/after 0), so its first baseline less the 72 pt top margin is the baseline's place in
       the exact line. Pairs (text size, exact line), in points: 10/15, 14/15, 12/12, 12/18, 12/24, 12/36, 24/20 (a line
       shorter than its text), 8/30; and in ex01 (Aptos) two more: a 12 pt line of 10 pt text with a 20 pt run on it
       (mixed), and a two-line paragraph at 12/18 (the second baseline).
  gn   w:docGrid with no w:type, against the round tier2's t2g01 (type lines, linePitch 360) and t2g05 (beforeLines and
       afterLines, no grid): the same bodies with w:docGrid w:linePitch only (gn01, gn03), with w:type="default"
       (gn02), and type lines as this round's own control (gn04).

Normal is Aptos 12 pt (Word 365's defaults). A4, margins 72 pt, mode 15.

The set exactcompat (after gate x762, where documents in compatibility modes 12 and 14 moved away from Word's
baselines and mode-15 ones towards them): ex01 (Aptos), ex03 (Times New Roman) and ex06 (Courier New) again, in
compatibility modes 11, 12 and 14 (cx<mode>-<face>).

usage: word_exact_grid_probes.py <staging dir> [exactcompat]   (writes <staging>/<set>/<file>/, .sha256, order, <set>.tsv)
       word_exact_grid_probes.py --read <pdf dir> [names]   (every page: each line's first baseline, x, face, size, text)"""
import hashlib, json, os, re, subprocess, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, sz

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'exactgrid'
FACES = ['Aptos', 'Calibri', 'Times New Roman', 'Arial', 'Cambria', 'Courier New', 'Georgia', 'Segoe UI']
PAIRS = [(10, 15), (14, 15), (12, 12), (12, 18), (12, 24), (12, 36), (24, 20), (8, 30)]


def face(f):
    return f'<w:rFonts w:ascii="{f}" w:hAnsi="{f}" w:cs="{f}"/>'


def exact(line_pt):
    return (f'<w:pageBreakBefore/><w:spacing w:before="0" w:after="0" w:line="{int(line_pt * 20)}" '
            'w:lineRule="exact"/>')


def ex_body(f, extra):
    out = []
    for size, line in PAIRS:
        out.append(para(t(f'{f} {size} pt text on an exact {line} pt line.', face(f) + sz(size * 2)), exact(line)))
    if extra:
        out.append(para(t('Mixed 10 pt text ', face(f) + sz(20)) + t('and 20 pt', face(f) + sz(40))
                        + t(' on an exact 12 pt line.', face(f) + sz(20)), exact(12)))
        long_text = ' '.join(['Two lines of 12 pt text on exact 18 pt lines, so the second baseline is read too.'] * 2)
        out.append(para(t(long_text, face(f) + sz(24)), exact(18)))
    return ''.join(out)


FILES = []
for i, f in enumerate(FACES, 1):
    FILES.append((f'ex{i:02d}-{f.lower().replace(" ", "")}', ex_body(f, i == 1), '',
                  f'exact lines in {f}, each pair on a page of its own'))
FILES += [
    ('gn01-grid-notype', T.grid_body(), '<w:docGrid w:linePitch="360"/>', 'docGrid linePitch 360, no w:type (t2g01 body)'),
    ('gn02-grid-default', T.grid_body(), '<w:docGrid w:type="default" w:linePitch="360"/>',
     'docGrid type default, linePitch 360'),
    ('gn03-lines-notype', T.lines_body(), '<w:docGrid w:linePitch="400"/>',
     'beforeLines/afterLines, docGrid linePitch 400 with no w:type'),
    ('gn04-grid-lines', T.grid_body(), '<w:docGrid w:type="lines" w:linePitch="360"/>',
     'control: docGrid type lines, linePitch 360 (as t2g01)'),
]


COMPAT_FILES = []
for mode in (11, 12, 14):
    for i, f in ((1, 'Aptos'), (3, 'Times New Roman'), (6, 'Courier New')):
        COMPAT_FILES.append((f'cx{mode}-{f.lower().replace(" ", "")}', ex_body(f, False), '',
                             f'exact lines in {f}, compatibility mode {mode}', mode))


def set_mode(path, mode):
    """Rewrite the package's compatibilityMode"""
    import zipfile
    src = zipfile.ZipFile(path)
    items = [(i, src.read(i.filename)) for i in src.infolist()]
    src.close()
    with zipfile.ZipFile(path, 'w') as z:
        for info, data in items:
            if info.filename == 'word/settings.xml':
                s = data.decode('utf-8')
                assert 'w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"' in s
                data = s.replace('w:val="15"', f'w:val="{mode}"').encode('utf-8')
            z.writestr(info, data)


def build(staging, which=SET):
    global SET
    SET = which
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    files = FILES if SET == 'exactgrid' else COMPAT_FILES
    for entry in files:
        name, body, sect_extra, note = entry[:4]
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, body, sect_extra, False, False, None)
        if len(entry) > 4:
            set_mode(f, entry[4])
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
    """Every page's text lines, from mutool: the first character's baseline, x, face, size, and the text. For an ex
    probe the baseline less 72 is the baseline's place in the exact line"""
    for fn in sorted(os.listdir(pdf_dir)):
        if not fn.endswith('.pdf') or fn.startswith('._') or (names and not any(fn.startswith(n) for n in names)):
            continue
        print('==', fn)
        st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', os.path.join(pdf_dir, fn)],
                            capture_output=True, text=True).stdout
        for p, page in enumerate(re.split(r'<page ', st)[1:], 1):
            rows = []
            for m in re.finditer(r'<line [^>]*>(.*?)</line>', page, re.S):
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
            for y, x, f, s, text in sorted(rows):
                print(f'  p{p:<3} y {y:8.3f} (-72 = {y - 72:7.3f})  x {x:6.2f}  {f[:18]:18} {s:>6}  {text[:50]}')


if __name__ == '__main__':
    if len(sys.argv) > 1 and sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    else:
        build(sys.argv[1], *sys.argv[2:3])
