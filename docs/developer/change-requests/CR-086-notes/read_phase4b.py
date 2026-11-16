# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 4b: read round cr086-phase4b's (and cr086-phase5a's) PDFs, on read_phase4a.py's: per probe, page 1's
first body line (L01) and last, as yMax; the region's "Header"/"Footer" words; the probe's filled rectangles (yellow
boxes and cells, the blue margin-relative box) and its stroked paths' bounds. Prints one probe a line.

usage: read_phase4b.py <results dir holding p4b-NN/, p5a-NN/> [prefix]"""
import importlib.util, os, re, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location('r4a', os.path.join(HERE, 'read_phase4a.py'))
r = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(r)

def strokes(pdf, page=1):
    """The bounds of each stroked path on the page, from the top: [(x0, y0, x1, y1)]"""
    out = subprocess.run(['mutool', 'draw', '-F', 'trace', '-o', '-', pdf, str(page)], capture_output=True, text=True).stdout
    found, cur = [], None
    for line in out.splitlines():
        m = re.search(r'<stroke_path [^>]*transform="([-\d. e]+)"', line)
        if m:
            cur = ([float(v) for v in m.group(1).split()], [])
            continue
        if cur and '</stroke_path>' in line:
            t, pts = cur
            if pts:
                xs = [t[0] * x + t[2] * y + t[4] for x, y in pts]
                ys = [t[1] * x + t[3] * y + t[5] for x, y in pts]
                found.append((round(min(xs), 1), round(min(ys), 1), round(max(xs), 1), round(max(ys), 1)))
            cur = None
            continue
        if cur:
            p = re.search(r'<(?:moveto|lineto|curveto) [^>]*x="([-\d.e]+)" y="([-\d.e]+)"', line)
            if p:
                cur[1].append((float(p.group(1)), float(p.group(2))))
    return found

def main(d, prefix='p4b'):
    for name in sorted(os.listdir(d)):
        if not name.startswith(prefix):
            continue
        pdfs = [f for f in os.listdir(os.path.join(d, name)) if f.endswith('.pdf')]
        if not pdfs:
            print(name, 'no pdf')
            continue
        pdf = os.path.join(d, name, pdfs[0])
        lines, last1, other = r.read(pdf)
        first = lines.get(1)
        region = [(round(x, 1), y, t) for p, x, y, t in other if t in ('Header', 'Footer')]
        shapes = r.shapes(pdf)
        print(f'{name}\tL01 {first[1] if first else "-":>7}\tlast p1 L{last1:02d} {lines[last1][1] if last1 in lines else "-":>7}'
              f'\tregion {region}\tfills {shapes}\tstrokes {strokes(pdf)[:6]}')

if __name__ == '__main__':
    main(*sys.argv[1:])
