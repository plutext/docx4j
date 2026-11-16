# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Writes CR-086 phase 1's test oracle, docx4j-core-tests/src/test/resources/shapes/cr086-word.tsv.gz (gzip, no name
or time, so the same input writes the same bytes), from phase 0's probe builder (build_vml_shapes.py) and Word's PDFs
read into phase0-word.json (read_vml_shapes.py), for the geometry files: vs10 (the preset elements), vs11 (paths, in
the parts phase0b ran), vs12 (types with no shapetype), vs30 (every harvested type, no shapetype), vs31 (every harvested
type, each adj value moved), vs32 (connectors) and vs33 (the open questions).

Two kinds of line:
    D  file  the file's word/document.xml as Word was given it (one line: its newlines are only between elements)
    P  probe  file  page  Word's draws
A probe is the VML element in its page's w:pict (the page-th w:pict or w:object of the document, in order), read in its
document, so that a shapetype written by an earlier probe of the file counts as it did for Word. The draws are
';'-separated, each 'F' (a fill; 'F:RRGGBB' with its colour where it is one, since CR-086 phase 2) or 'S' (a stroke)
and its path: 'M x y', 'L x y', 'C x1 y1 x2 y2 x3 y3', 'Z', in points from (180 pt, 252 pt) on the page, y down, as
Word's PDF drew it.

usage: export_test_paths.py"""
import gzip, io, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import build_vml_shapes as b                                               # noqa: E402

OUT = os.path.join(HERE, '..', '..', '..', '..', 'docx4j-core-tests', 'src', 'test', 'resources', 'shapes', 'cr086-word.tsv.gz')
PREFIXES = ('vs10', 'vs11', 'vs12', 'vs30', 'vs31', 'vs32', 'vs33')

def num(v):
    s = f'{v:.2f}'.rstrip('0').rstrip('.')
    return '0' if s in ('-0', '') else s

def path(subpaths):
    out = []
    for sp in subpaths:
        for seg in sp:
            out.append(' '.join([seg[0].upper().replace('H', 'Z')] + [num(v) for v in seg[1:]]))
    return ' '.join(out)

def files():
    """(file, mode, [(probe id, P)]) for each file Word ran, as build_vml_shapes.main numbers them"""
    seen = set()
    for setname in ('cr086-phase0', 'cr086-phase0b', 'cr086-phase0d', 'cr086-phase3a', 'cr086-phase3b'):
        for name, fam, mode, *sub in b.SETS[setname]:
            if not name.startswith(PREFIXES) or name in seen:
                continue
            if setname == 'cr086-phase0' and name.startswith(('vs11', 'vs12')):
                continue                       # cr086-phase0 stopped at vs11; phase0b ran these
            seen.add(name)
            prefix = sub[0] if sub else name.split('-')[0]
            ids = sub[1] if sub else None
            ps = b._pick(fam, ids)() if ids else fam()
            yield name, mode, [(f'{prefix}-{(ids[i] if ids else i + 1):02d}', p) for i, p in enumerate(ps)]

def main():
    data = json.load(open(os.path.join(HERE, 'phase0-word.json')))
    rows, docs = [], []
    for name, mode, probes in files():
        doc, _, _ = b.bv.document(probes, mode)
        assert '\t' not in doc, name
        docs.append(['D', name, doc.replace('\r', '').replace('\n', ' ')])
        for page, (pid, p) in enumerate(probes, 1):
            d = data.get(pid)
            if d is None or d['file'] != name:
                continue
            draws = []
            for dr in d['draws']:
                if dr['kind'] in ('fill', 'fillstroke'):
                    # a fill's colour where it is one (not a pattern or shading), for Word's shaded faces (phase 2)
                    c = dr['fill'] if len(dr['fill'] or '') == 6 else ''
                    draws.append('F' + (':' + c if c else '') + ' ' + path(dr['subpaths']))
                if dr['kind'] in ('stroke', 'fillstroke'):
                    draws.append('S ' + path(dr['subpaths']))
            rows.append(['P', pid, name, str(page), ';'.join(draws)])
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'wb') as raw, gzip.GzipFile(filename='', mode='wb', fileobj=raw, mtime=0) as gz, \
            io.TextIOWrapper(gz, encoding='utf-8', newline='') as f:
        f.write('# CR-086 phase 0: Word 16.0.20326.20318\'s PDFs of the VML geometry probes, read by CR-086-notes/\n')
        f.write('# read_vml_shapes.py and written by export_test_paths.py. Points from (180, 252) on the page, y down.\n')
        for r in docs + rows:
            assert not any('\t' in c or '\n' in c for c in r), r[1]
            f.write('\t'.join(r) + '\n')
    print(len(docs), 'files,', len(rows), 'probes ->', os.path.normpath(OUT), os.path.getsize(OUT), 'bytes')

if __name__ == '__main__':
    main()
