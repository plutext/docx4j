#!/usr/bin/env python3
"""layout_edits.py <out.tsv> name=dir ...: per input deck of each gate set, the hand edits its data model carries (prSet cust* attributes)."""
import sys, os, zipfile, re, collections
out = open(sys.argv[1], 'w')
out.write('set\tfile\tedits\n')
for arg in sys.argv[2:]:
    name, d = arg.split('=', 1)
    for f in sorted(os.listdir(d)):
        if not f.endswith('.pptx'): continue
        try:
            z = zipfile.ZipFile(os.path.join(d, f))
        except Exception:
            continue
        attrs = collections.Counter()
        for n in z.namelist():
            if re.match(r'ppt/diagrams/data\d*\.xml$', n):
                x = z.read(n).decode('utf-8', 'replace')
                for p in re.findall(r'<dgm:prSet\b[^>]*>', x):
                    for a in re.findall(r'\b(cust[A-Za-z]+)="', p):
                        attrs[a] += 1
        out.write(f"{name}\t{f}\t{','.join(sorted(attrs))}\n")
