# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""CR-083 phase 6 (findings section 10.4). The count quoted in the findings, from gate_3d.py's output (run with --align
--all), one file a probe file: each picture line is

- unpaired: a page where one side has no picture ("word N docx4j M pictures");
- translucent: Word's picture mostly under 0.9 alpha (an "alpha W" measure, its fitted colour not counted);
- unmeasured: no fitted colour (too few pixels opaque on both sides);
- paired: a fitted colour error, counted within 9/255 (the gate's), and within 10.

Usage: tally_3d.py [--over] gate-output.txt ...  (--over lists the paired pictures past 9/255)"""
import re
import sys

over = '--over' in sys.argv
files = [a for a in sys.argv[1:] if not a.startswith('--')]
total = dict(paired=0, within9=0, within10=0, translucent=0, unmeasured=0, unpaired=0)
past = []
for f in files:
    t = dict.fromkeys(total, 0)
    for line in open(f):
        m = re.match(r'\s*(\d+)(?:\.(\d+))?\s', line)
        if not m:
            continue
        if 'pictures' in line:
            t['unpaired'] += 1
            continue
        if 'alpha W' in line:
            t['translucent'] += 1
            continue
        fm = re.search(r'fitted (\S+)', line)
        if not fm or fm.group(1) == '-':
            t['unmeasured'] += 1
            continue
        v = float(fm.group(1).split('@')[0])
        t['paired'] += 1
        t['within9'] += v <= 9
        t['within10'] += v <= 10
        if v > 9:
            past.append('%s %s.%s %.1f' % (f.rsplit('/', 1)[-1], m.group(1), m.group(2) or '0', v))
    for k in total:
        total[k] += t[k]
    print('%-40s paired %3d  <=9 %3d  <=10 %3d  translucent %2d  unmeasured %2d  unpaired %2d' % (
        f.rsplit('/', 1)[-1][:40], t['paired'], t['within9'], t['within10'], t['translucent'], t['unmeasured'], t['unpaired']))
print('%-40s paired %3d  <=9 %3d  <=10 %3d  translucent %2d  unmeasured %2d  unpaired %2d' % (
    'total', total['paired'], total['within9'], total['within10'], total['translucent'], total['unmeasured'], total['unpaired']))
if over:
    for p in past:
        print('  past 9:', p)
