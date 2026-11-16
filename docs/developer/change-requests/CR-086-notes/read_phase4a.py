# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 4a: read a cr086-phase4a PDF's lines (pdftotext -bbox): each body line "Lnn" as page and baseline-ish
yMax; the region's "Header text"/"Footer text"; the shapes' "Box"/"Group"/"DML" labels. Prints one probe a line:
  pid  last line on page 1  L01..L70 yMax by page  region text  labels

usage: read_phase4a.py <pdf> [<pdf> ...]   (prints a TSV row a PDF)
       read_phase4a.py --cmp <dirA> <dirB>   (the same probe in both: per line, B's yMax - A's, where on the same page)"""
import html, os, re, subprocess, sys

def words(pdf):
    out = subprocess.run(['pdftotext', '-bbox', pdf, '-'], capture_output=True, text=True).stdout
    page, rows = 0, []
    for line in out.splitlines():
        if '<page ' in line:
            page += 1
        m = re.search(r'<word xMin="([\d.]+)" yMin="([\d.]+)" xMax="([\d.]+)" yMax="([\d.]+)">(.*)</word>', line)
        if m:
            rows.append((page, float(m.group(1)), float(m.group(2)), float(m.group(4)), html.unescape(m.group(5))))
    return rows

FILLS = {'yellow': (1, 1, .6), 'blue': (.612, .765, .898)}

def shapes(pdf, page=1):
    """The probe's filled rectangles on a page, in page coordinates from the top: [(colour, x0, y0, x1, y1)]
    (mutool's trace: each fill_path's points through its transform, which maps to device space, y down)"""
    out = subprocess.run(['mutool', 'draw', '-F', 'trace', '-o', '-', pdf, str(page)], capture_output=True,
                         text=True).stdout
    found, cur = [], None
    for line in out.splitlines():
        m = re.search(r'<fill_path [^>]*colorspace="DeviceRGB" color="([\d. ]+)"[^>]*transform="([-\d. e]+)"', line)
        if m:
            rgb = tuple(float(v) for v in m.group(1).split())
            name = next((k for k, c in FILLS.items() if all(abs(a - b) < 0.02 for a, b in zip(rgb, c))), None)
            cur = (name, [float(v) for v in m.group(2).split()], []) if name else None
            continue
        if cur and '</fill_path>' in line:
            name, t, pts = cur
            if pts:
                xs = [t[0] * x + t[2] * y + t[4] for x, y in pts]
                ys = [t[1] * x + t[3] * y + t[5] for x, y in pts]
                found.append((name, round(min(xs), 2), round(min(ys), 2), round(max(xs), 2), round(max(ys), 2)))
            cur = None
            continue
        if cur:
            p = re.search(r'<(?:moveto|lineto) x="([-\d.e]+)" y="([-\d.e]+)"', line)
            if p:
                cur[2].append((float(p.group(1)), float(p.group(2))))
    return found

def read(pdf):
    ws = words(pdf)
    lines = {}
    for page, x0, y0, y1, t in ws:
        m = re.fullmatch(r'L(\d\d)', t)
        if m and x0 < 100 and int(m.group(1)) not in lines:
            lines[int(m.group(1))] = (page, y1)
    other = [(p, round(x0, 1), round(y1, 2), t) for p, x0, y0, y1, t in ws
             if p == 1 and (t in ('Header', 'Footer', 'Box', 'Group', 'DML'))]
    last1 = max((n for n, (p, _) in lines.items() if p == 1), default=0)
    return lines, last1, other

def main(args):
    if args[0] == '--cmp':
        a, b = args[1], args[2]
        for name in sorted(os.listdir(a)):
            pa = [os.path.join(a, name, f) for f in os.listdir(os.path.join(a, name)) if f.endswith('.pdf')]
            pb = [os.path.join(b, name, f) for f in os.listdir(os.path.join(b, name))] if os.path.isdir(os.path.join(b, name)) else []
            pb = [f for f in pb if f.endswith('.pdf')]
            if not pa or not pb:
                continue
            la, ka, _ = read(pa[0])
            lb, kb, _ = read(pb[0])
            moved = [(n, round(lb[n][1] - la[n][1], 2)) for n in sorted(la) if n in lb and la[n][0] == lb[n][0]]
            off = [n for n in sorted(la) if n in lb and la[n][0] != lb[n][0]]
            worst = max((abs(d) for _, d in moved), default=0)
            print(f'{name}\tpage-1 last A L{ka:02d} B L{kb:02d}\tworst {worst}\tother page {off[:6]}')
        return
    for pdf in args:
        lines, last1, other = read(pdf)
        first = ' '.join(f'L{n:02d}:{lines[n][0]}/{lines[n][1]:.1f}' for n in (1, 4, 5, 6, 7, 8, 12) if n in lines)
        foot = ' '.join(f'L{n:02d}:{lines[n][0]}/{lines[n][1]:.1f}' for n in range(max(1, last1 - 2), last1 + 3) if n in lines)
        print(f'{os.path.basename(pdf)[:7]}\tlast on 1: L{last1:02d}\t{first}\t... {foot}\t{other}')

if __name__ == '__main__':
    main(sys.argv[1:])
