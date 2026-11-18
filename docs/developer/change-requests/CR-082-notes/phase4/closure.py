# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""The transitive import closure of a TS file (relative imports only), lines a directory.
usage: closure.py <root> <entry.ts>"""
import os, re, sys
from collections import Counter
root, entry = sys.argv[1], sys.argv[2]
seen, todo = set(), [os.path.normpath(os.path.join(root, entry))]
while todo:
    f = todo.pop()
    if f in seen or not os.path.exists(f): continue
    seen.add(f)
    src = open(f, encoding='utf-8').read()
    for m in re.finditer(r"(?:import|export)\s[^;]*?from\s+'(\.[^']+)'", src, re.S):
        p = os.path.normpath(os.path.join(os.path.dirname(f), m.group(1)))
        for cand in (p + '.ts', os.path.join(p, 'index.ts'), p):
            if os.path.isfile(cand): todo.append(cand); break
lines = Counter(); files = Counter()
for f in seen:
    d = os.path.relpath(os.path.dirname(f), root)
    n = sum(1 for _ in open(f, encoding='utf-8'))
    lines[d] += n; files[d] += 1
for d, n in lines.most_common(): print('%6d lines %3d files  %s' % (n, files[d], d))
print('%6d lines %3d files  total' % (sum(lines.values()), len(seen)))
