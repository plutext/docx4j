# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-086 phase 3's check of a horizontal rule's place (vs17): a rule is in its paragraph's line, and the label lines
above it wrap otherwise in docx4j's PDF (Carlito for Aptos), so its place on the page isn't comparable with Word's; its
place against the lines either side is. For each vs17 probe, in Word's PDF and docx4j's: the baselines of the line above
the rule ("Text above the rule.", "Above.") and the line below, read by mutool, and the rule's fill (the first fill of
the probe's draws, read_vml_shapes.py's), its top and foot; then the foot's distance below the line above, the next
line's below the foot, and the rule's x and width, Word's against docx4j's.

usage: rule_lines.py WORD_PDF DOCX4J_PDF DOCX4J_JSON [--tolerance PT]
  WORD_PDF     Word's PDF of vs17-rules (the bridge's portfolio/vs17-rules/vs17-rules.pdf)
  DOCX4J_PDF   docx4j's PDF of the same file
  DOCX4J_JSON  docx4j's draws, read_vml_shapes.py --out's phase0-word.json
Exits 1 where a probe is further off than the tolerance (0.5 pt). The rule is the first fill of its page not black and
under 20 pt high (vs17-13's page draws its cell's black borders first)."""
import json, os, subprocess, sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
X0, Y0 = 180, 252

def baselines(pdf):
    """page -> [(line text, its first character's baseline)]"""
    x = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, check=True).stdout
    out = {}
    for n, page in enumerate(ET.fromstring(x).iter('page'), 1):
        lines = []
        for line in page.iter('line'):
            cs = list(line.iter('char'))
            if cs:
                lines.append((''.join(c.get('c') for c in cs), float(cs[0].get('y'))))
        out[n] = lines
    return out

def rule(draws):
    """The rule's fill: the first fill under 20 pt high that isn't black (a cell's borders, vs17-13, are drawn first)"""
    for d in draws:
        b = d.get('box')
        if d['kind'] == 'fill' and b and b[3] - b[1] < 20 and d.get('fill') != '000000':
            return [b[0] + X0, b[1] + Y0, b[2] + X0, b[3] + Y0]
    return None

def main(word_pdf, ours_pdf, ours_json, tolerance=0.5):
    word = json.load(open(os.path.join(HERE, 'phase0-word.json')))
    ours = json.load(open(ours_json))
    wb, ob = baselines(word_pdf), baselines(ours_pdf)
    worst, off = 0, []
    for i in range(1, 15):
        k = f'vs17-{i:02d}'
        if k not in word or k not in ours:
            print(k, 'not in both')
            off.append(k)
            continue
        row = []
        for b, d in ((wb, word[k]), (ob, ours[k])):
            above = [y for t, y in b[i] if t.startswith('Text above') or t.startswith('Above')]
            below = [y for t, y in b[i] if t.startswith('Text below') or t.startswith('Below')]
            r = rule(d['draws'])
            row.append((above[0], below[0], r))
        (wa, wbl, wr), (oa, obl, orr) = row
        diffs = {'foot below the line above': (orr[3] - oa) - (wr[3] - wa),
                 'next line below the foot': (obl - orr[3]) - (wbl - wr[3]),
                 'x': orr[0] - wr[0], 'width': (orr[2] - orr[0]) - (wr[2] - wr[0])}
        far = max(abs(v) for v in diffs.values())
        worst = max(worst, far)
        if far > tolerance:
            off.append(k)
        print(k, ' '.join(f'{n} {v:+.2f}' for n, v in diffs.items()), '' if far <= tolerance else 'OFF')
    print(f'{14 - len(off)} of 14 within {tolerance} pt; the farthest {worst:.2f}')
    return 1 if off else 0

if __name__ == '__main__':
    a = sys.argv[1:]
    tol = 0.5
    if '--tolerance' in a:
        tol = float(a[a.index('--tolerance') + 1])
        del a[a.index('--tolerance'):a.index('--tolerance') + 2]
    sys.exit(main(a[0], a[1], a[2], tol))
