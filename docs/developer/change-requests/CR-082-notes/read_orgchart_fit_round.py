#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""Reads Word's round cr082-orgfit (build_orgchart_fit_probes.py): for each diagram of each job, in order, Word's
cached font size, its text box width and insets (so the room at the size Word chose, and at one point more), and the
word's widths in Aptos (kerned, plain) at those sizes, as given in widths.tsv (word, size, kerned, plain).

    python3 -I read_orgchart_fit_round.py <results folder (bridge/portfolio)> <widths.tsv> [jobs...]

Prints, per job, each diagram's room at the target size against the widths and Word's size, then the boundary: the
largest room Word rejected and the smallest it accepted at the target size."""
import os
import re
import sys
import zipfile

from lxml import etree

DSP = 'http://schemas.microsoft.com/office/drawing/2008/diagram'
A = 'http://schemas.openxmlformats.org/drawingml/2006/main'
NS = {'dsp': DSP, 'a': A}
JOBS = ['of1-assistant37', 'of2-assistant24', 'of3-spoke29', 'of4-avatar30', 'of5-minimum30']


def diagrams(docx):
    """Each diagram's (Word's size, text box width, left inset, right inset, text), in document order"""
    z = zipfile.ZipFile(docx)
    rels = {e.get('Id'): e.get('Target') for e in etree.fromstring(z.read('word/_rels/document.xml.rels'))}
    doc = z.read('word/document.xml').decode('utf-8')
    out = []
    for dm in re.findall(r'r:dm="([^"]+)"', doc):
        data = etree.fromstring(z.read('word/' + rels[dm]))
        ext = data.find('.//dsp:dataModelExt', NS)
        dr = etree.fromstring(z.read('word/' + rels[ext.get('relId')]))
        for sp in dr.iter('{%s}sp' % DSP):
            tb = sp.find('dsp:txBody', NS)
            text = '' if tb is None else ''.join(t.text or '' for t in tb.iter('{%s}t' % A))
            if not text:
                continue
            bp = tb.find('a:bodyPr', NS)
            sz = [int(e.get('sz')) / 100 for e in tb.iter() if e.get('sz')][0]
            w = int(sp.find('dsp:txXfrm/a:ext', NS).get('cx')) / 12700
            out.append((sz, w, int(bp.get('lIns', '91440')) / 12700, int(bp.get('rIns', '91440')) / 12700, text))
    return out


def main():
    results, widths = sys.argv[1:3]
    jobs = sys.argv[3:] or JOBS
    wid = {}
    for line in open(widths):
        word, size, k, p = line.split()
        wid[(word, int(size))] = (float(k), float(p))
    for job in jobs:
        f = os.path.join(results, job, job + '.word.docx')
        if not os.path.isfile(f):
            print(job, 'no save')
            continue
        target = int(re.search(r'(\d+)$', job).group(1))
        rej, acc = None, None
        print('==', job)
        for i, (sz, w, l, r, text) in enumerate(diagrams(f), 1):
            room = w - 0.05 * target * 2  # the insets at the target size are 0.05 x size each (Word's at its size)
            k, p = wid.get((text, target), (float('nan'), float('nan')))
            fits = sz >= target
            print('  %3d %-10s Word %4.1f  box %.4f ins %.3f/%.3f  room@%d %.4f  kerned %+.4f plain %+.4f  %s'
                  % (i, text, sz, w, l, r, target, room, room - k, room - p, 'ACCEPT' if fits else 'reject'))
            if fits:
                acc = room if acc is None else min(acc, room)
            else:
                rej = room if rej is None else max(rej, room)
        k, p = wid.get((text, target), (float('nan'), float('nan')))
        print('  boundary at %dpt: largest room rejected %s, smallest accepted %s; kerned %.4f plain %.4f'
              % (target, '-' if rej is None else '%.4f' % rej, '-' if acc is None else '%.4f' % acc, k, p))


if __name__ == '__main__':
    main()
