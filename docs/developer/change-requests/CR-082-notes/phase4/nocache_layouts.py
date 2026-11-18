# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j (Apache-2.0). CR-082 phase 4 (phase4-findings.md).
"""Layouts of the cacheless diagrams in the load survey's sample (score only: no document content kept).
usage: nocache_layouts.py <sample.tsv> <corpus dir> <out.json>"""
import json, os, posixpath, re, sys, zipfile
from collections import Counter
R = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'
sample, corpus, out = sys.argv[1:4]
per = []
for line in open(sample):
    sha, stratum, rel = line.rstrip('\n').split('\t')
    if stratum != 'no-cache':
        continue
    z = zipfile.ZipFile(os.path.join(corpus, rel))
    names = set(z.namelist())
    docs = []
    for host in [n for n in names if re.match(r'word/[^/]+\.xml$', n)]:
        relsn = posixpath.join('word/_rels', posixpath.basename(host) + '.rels')
        if relsn not in names: continue
        rels = {m.group(1): m.group(2) for m in re.finditer(r'<Relationship\b[^>]*?Id="([^"]+)"[^>]*?Target="([^"]+)"', z.read(relsn).decode('utf-8', 'replace'))}
        rels.update({m.group(2): m.group(1) for m in re.finditer(r'<Relationship\b[^>]*?Target="([^"]+)"[^>]*?Id="([^"]+)"', z.read(relsn).decode('utf-8', 'replace'))})
        x = z.read(host).decode('utf-8', 'replace')
        for m in re.finditer(r'<dgm:relIds\b[^>]*>', x):
            lo = re.search(r'r:lo="([^"]+)"', m.group(0))
            if not lo or lo.group(1) not in rels: continue
            lop = posixpath.normpath(posixpath.join('word', rels[lo.group(1)]))
            if lop not in names: continue
            L = z.read(lop).decode('utf-8', 'replace')
            uid = re.search(r'<dgm:layoutDef\b[^>]*uniqueId="([^"]*)"', L)
            docs.append({'uniqueId': uid.group(1) if uid else '', 'algs': sorted(set(re.findall(r'<dgm:alg\b[^>]*type="([^"]+)"', L))), 'layoutBytes': len(L)})
    per.append({'sha': sha, 'diagrams': docs})
json.dump(per, open(out, 'w'))
c = Counter(d['uniqueId'] for p in per for d in p['diagrams'])
print(len(per), 'documents', sum(len(p['diagrams']) for p in per), 'diagrams', len(c), 'layouts')
for k, v in c.most_common(): print(v, k)
