#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""Reads Word's round cr082-kernsrc (build_kern_source_probes.py): which kerning Word gave each probe's text, from
the PDF's content streams. Word shows text with TJ arrays, a number between two strings moving the next glyph by
-n/1000 em; within a string glyphs stand at their plain advances. A word's adjustments, summed, are its kerning plus
Word's rounding of glyph positions, which doesn't accumulate (a few thousandths of an em at most), so a word's total
tells the two kernings apart where a single pair can't:

    Assistant  legacy kern table +8 units, GPOS -25 (its "ss" -33 is GPOS's alone)
    Spoke      table -49, GPOS -41 ("Sp" +8)
    AVATAR     -342 either way (the control: kerned at all, or not: 0)

    python3 -I read_kern_source_round.py <results folder (bridge/portfolio)> [jobs...]

Reads every text object of 20 pt or more (the probes are 36 pt; labels are 11 pt) whose font is Aptos (or matches the
regular expression in KERN_FONTS: Akasia, docx4j's Aptos, to read docx4j's own PDF)."""
import os
import re
import subprocess
import sys
import tempfile
import zlib

JOBS = ['ks1-text', 'ks2-chart', 'ks3-chart0', 'ks4-smartart']
UPEM = 2048
EXPECT = {'Assistant': (8, -25), 'Spoke': (-49, -41), 'AVATAR': (-342, -342)}


def streams(pdf):
    """Each page's content (decompressed by mutool), with its font resources' base fonts"""
    with tempfile.TemporaryDirectory() as d:
        out = os.path.join(d, 'x.pdf')
        subprocess.run(['mutool', 'clean', '-d', pdf, out], check=True, capture_output=True)
        data = open(out, 'rb').read().decode('latin-1')
    objs = {m.group(1): m.group(2) for m in re.finditer(r'(?ms)^(\d+) 0 obj\s*(.*?)endobj', data)}
    pages = []
    for num, body in objs.items():
        if not re.search(r'/Type /Page\b', body):
            continue
        fonts = {}
        # the resources, and their font dictionary, inline or by reference (FOP writes both by reference)
        res = re.search(r'/Resources (\d+) 0 R', body)
        rbody = objs.get(res.group(1), '') if res else body
        fr = re.search(r'/Font (\d+) 0 R', rbody)
        fm = re.search(r'/Font <<(.*?)>>', rbody, re.S) if not fr else re.search(r'<<(.*)>>', objs.get(fr.group(1), ''), re.S)
        if fm:
            for name, ref in re.findall(r'/(\w+) (\d+) 0 R', fm.group(1)):
                fobj = objs.get(ref, '')
                bf = re.search(r'/BaseFont /(\S+)', fobj)
                tu = re.search(r'/ToUnicode (\d+) 0 R', fobj)
                fonts[name] = (bf.group(1) if bf else '?', tounicode(objs.get(tu.group(1), '')) if tu else None)
        content = ''
        for ref in re.findall(r'/Contents (?:\[([^\]]*)\]|(\d+) 0 R)', body):
            for r in re.findall(r'(\d+)', ref[0] or ref[1]):
                s = objs.get(r, '')
                m = re.search(r'stream\r?\n(.*?)endstream', s, re.S)
                if m:
                    content += m.group(1)
        pages.append((int(num), fonts, content))
    pages.sort()
    return pages


def tounicode(obj):
    """A ToUnicode CMap's codes to characters"""
    m = re.search(r'stream\r?\n(.*?)endstream', obj, re.S)
    if not m:
        return {}
    cmap, s = {}, m.group(1)
    for block in re.findall(r'beginbfchar(.*?)endbfchar', s, re.S):
        for a, b in re.findall(r'<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>', block):
            cmap[int(a, 16)] = chr(int(b[:4], 16))
    for block in re.findall(r'beginbfrange(.*?)endbfrange', s, re.S):
        for a, b, c in re.findall(r'<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>\s*<([0-9A-Fa-f]+)>', block):
            for k in range(int(a, 16), int(b, 16) + 1):
                cmap[k] = chr(int(c[:4], 16) + k - int(a, 16))
    return cmap


def strings(lit):
    """A PDF literal string's characters (escapes undone)"""
    return re.sub(r'\\(.)', r'\1', lit)


def main():
    results = sys.argv[1]
    jobs = sys.argv[2:] or JOBS
    for job in jobs:
        pdf = os.path.join(results, job, job + '.pdf')
        if not os.path.isfile(pdf):
            print(job, 'no pdf')
            continue
        for p, (_, fonts, content) in enumerate(streams(pdf), 1):
            for m in re.finditer(r'/(\w+) ([\d.]+) Tf(.*?)ET', content, re.S):
                font, tu = fonts.get(m.group(1), ('?', None))
                size = float(m.group(2))
                if size < 20 or not re.search(os.environ.get('KERN_FONTS', 'Aptos'), font):
                    continue
                # the text shown, as (char, adjustment before it in 1/1000 em)
                seq = []
                for arr, single in re.findall(r'\[((?:[^\]\\]|\\.)*)\]\s*TJ|\(((?:[^)\\]|\\.)*)\)\s*Tj', m.group(3)):
                    if single:
                        seq += [(c, 0.0) for c in strings(single)]
                        continue
                    pending = 0.0
                    for lit, hexs, num in re.findall(r'\(((?:[^)\\]|\\.)*)\)|<([0-9A-Fa-f]*)>|(-?[\d.]+)', arr):
                        if num:
                            pending += float(num)
                        else:
                            cs = strings(lit) if not hexs else ''.join(
                                (tu or {}).get(int(hexs[i:i + 4], 16), '?') for i in range(0, len(hexs), 4))
                            for i, c in enumerate(cs):
                                seq.append((c, pending if i == 0 else 0.0))
                                pending = 0.0
                text = ''.join(c for c, _ in seq)
                for word, (table, gpos) in EXPECT.items():
                    for w in re.finditer(word, text):
                        adj = sum(a for _, a in seq[w.start() + 1:w.end()])
                        units = -adj * UPEM / 1000.0
                        kind = ('table' if abs(units - table) < abs(units - gpos) else 'GPOS') if table != gpos else \
                            ('kerned' if abs(units - table) < abs(units) else 'not kerned')
                        print('%-13s p%-2d %-9s %5.2fpt %-22s %+7.1f units  [table %+d, GPOS %+d] -> %s'
                              % (job, p, word, size, font[:22], units, table, gpos, kind))
                if not any(re.search(w, text) for w in EXPECT):
                    print('%-13s p%-2d (%s at %.2fpt: %r)' % (job, p, font[:22], size, text[:40]))


if __name__ == '__main__':
    main()
