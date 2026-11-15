# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Writes docx4j-core's org/docx4j/model/shapes/msospt-names.tsv (CR-086 D2 (c)): the MSOSPT enumeration's names by
number, read from the table of [MS-ODRAW] section 2.4.24 in Microsoft's DOCX of the specification. Names and numbers
only (the identifiers a report names a type by); not the table's descriptions.

usage: msospt_names.py <[MS-ODRAW] .docx>"""
import os, re, sys, zipfile
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', '..', '..', 'docx4j-core', 'src', 'main', 'resources', 'org', 'docx4j', 'model',
                   'shapes', 'msospt-names.tsv')
W = '{http://schemas.openxmlformats.org/wordprocessingml/2006/main}'

def text(e):
    return ''.join(t.text or '' for t in e.iter(W + 't'))

def main(docx):
    body = ET.fromstring(zipfile.ZipFile(docx).read('word/document.xml')).find(W + 'body')
    items = list(body)
    at = next(i for i, e in enumerate(items) if e.tag == W + 'p' and text(e).strip() == 'MSOSPT')
    tbl = next(e for e in items[at:at + 10] if e.tag == W + 'tbl')
    rows = [[text(c).strip() for c in r.findall(W + 'tc')] for r in tbl.findall(W + 'tr')]
    assert rows[0][:2] == ['Name', 'Value'], rows[0]
    names = {}
    for name, value, *_ in rows[1:]:
        assert re.fullmatch(r'msospt\w+', name) and re.fullmatch(r'0x[0-9A-Fa-f]{8}', value), (name, value)
        names[int(value, 16)] = name
    assert sorted(names) == list(range(len(names))), 'the numbers are not 0 to n'
    with open(OUT, 'w', encoding='utf-8', newline='\n') as f:
        f.write('# This file is part of docx4j (CR-086 D2 (c)). The MSOSPT enumeration ([MS-ODRAW] section 2.4.24,\n')
        f.write(f'# {os.path.basename(docx)}): the name of each VML shape type number o:spt carries, for reports.\n')
        f.write('# Written by CR-086-notes/msospt_names.py.\n')
        for n in sorted(names):
            f.write(f'{n}\t{names[n]}\n')
    print(len(names), 'names ->', os.path.normpath(OUT))

if __name__ == '__main__':
    main(*sys.argv[1:])
