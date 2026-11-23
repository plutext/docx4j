#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""Reads CR-082 phase 5's Word round, cr082-phase5 (stage_phase5_probes.py): for each layout,

- opened   Word's open of our file (p5-<layout>-own) and of the bare one: silent, else what;
- cache    our cache against the cache in Word's save of our file, shape by shape (paired by their presentation
           point's place in tree order, which Word's save keeps): preset, box and text box within 1 pt, rotation,
           font sizes within 1 pt; and the order;
- same     the cache in Word's save of our file against that of the bare one (ours changes nothing, if equal);
- pres     our presentation model against the one Word wrote for the bare data: presName, presAssocID, label,
           index, count, in order; presOf and presParOf connections.

    python3 -I read_phase5_round.py <the round's results folder (bridge/portfolio)> <the built files> [out.tsv]"""
import json
import os
import sys
import zipfile

from lxml import etree

D = 'http://schemas.openxmlformats.org/drawingml/2006/diagram'
DSP = 'http://schemas.microsoft.com/office/drawing/2008/diagram'
A = 'http://schemas.openxmlformats.org/drawingml/2006/main'
NS = {'dgm': D, 'dsp': DSP, 'a': A}
TOL = 12700
PARSER = etree.XMLParser(remove_blank_text=True)


def parts(docx):
    """The diagram's data and drawing parts (by the main document's relationships)"""
    z = zipfile.ZipFile(docx)
    rels = {e.get('Id'): (e.get('Type'), e.get('Target')) for e in etree.fromstring(z.read('word/_rels/document.xml.rels'))}
    data = drawing = None
    for ty, t in rels.values():
        if ty.endswith('/diagramData'):
            data = etree.fromstring(z.read('word/' + t), PARSER)
    if data is not None:
        ext = data.find('.//dsp:dataModelExt', NS)
        if ext is not None and ext.get('relId') in rels:
            drawing = etree.fromstring(z.read('word/' + rels[ext.get('relId')][1]), PARSER)
    return data, drawing


def canon(data):
    """Each point's canonical name: doc, nodes by place, transitions by their connection's child, pres by place"""
    name, k = {}, {}
    pts = list(data.iter('{%s}pt' % D))
    for p in pts:
        ty = p.get('type', 'node')
        if ty in ('doc', 'node', 'asst'):
            name[p.get('modelId')] = '%s%d' % (ty, k.setdefault(ty, 0))
            k[ty] += 1
    for c in data.iter('{%s}cxn' % D):
        if c.get('type') in (None, 'parOf'):
            for a, t in (('parTransId', 'parT'), ('sibTransId', 'sibT')):
                if c.get(a):
                    name[c.get(a)] = '%s(%s)' % (t, name.get(c.get('destId')))
    i = 0
    for p in pts:
        if p.get('type') == 'pres':
            name[p.get('modelId')] = 'pres%d' % i
            i += 1
    return name


def model(data):
    name = canon(data)
    pres = []
    for p in data.iter('{%s}pt' % D):
        if p.get('type') == 'pres':
            ps = p.find('dgm:prSet', NS)
            pres.append((ps.get('presName'), name.get(ps.get('presAssocID')), ps.get('presStyleLbl'), ps.get('presStyleIdx'),
                         ps.get('presStyleCnt')))
    cxns = sorted((c.get('type'), name.get(c.get('srcId')), name.get(c.get('destId')), c.get('srcOrd', '0'), c.get('destOrd', '0'))
                  for c in data.iter('{%s}cxn' % D) if c.get('type') in ('presOf', 'presParOf'))
    return pres, cxns


def xf(e):
    if e is None:
        return None
    off, ext = e.find('a:off', NS), e.find('a:ext', NS)
    return (int(e.get('rot', '0')), int(off.get('x')), int(off.get('y')), int(ext.get('cx')), int(ext.get('cy')))


def shapes(data, drawing):
    name = canon(data)
    out = []
    for sp in drawing.iter('{%s}sp' % DSP):
        spPr = sp.find('dsp:spPr', NS)
        g = spPr.find('a:prstGeom', NS)
        tb = sp.find('dsp:txBody', NS)
        szs = [] if tb is None else [int(e.get('sz')) for e in tb.iter() if e.get('sz') and etree.QName(e).localname in ('rPr', 'endParaRPr', 'defRPr')]
        text = '' if tb is None else ''.join(t.text or '' for t in tb.iter('{%s}t' % A))
        out.append(dict(id=name.get(sp.get('modelId'), '?'), preset=g.get('prst') if g is not None else 'cust',
                        box=xf(spPr.find('a:xfrm', NS)), tx=xf(sp.find('dsp:txXfrm', NS)), sz=szs, text=text))
    return out


def near(a, b):
    """boxes within 1 pt, turns equal modulo 360 degrees within 0.01 degree (Word writes 180 and -90 either way round)"""
    if a is None or b is None:
        return a is None and b is None
    turn = abs(a[0] - b[0]) % 21600000
    return min(turn, 21600000 - turn) <= 600 and all(abs(p - q) <= TOL for p, q in zip(a[1:], b[1:]))


def compare(ours, word):
    """Shapes of ours that match Word's, and the detail of the rest"""
    wb = {s['id']: s for s in word}
    ok, detail = 0, []
    for s in ours:
        w = wb.get(s['id'])
        why = []
        if w is None:
            why.append('not in Word')
        else:
            if s['preset'] != w['preset']:
                why.append('preset %s/%s' % (s['preset'], w['preset']))
            if not near(s['box'], w['box']):
                why.append('box %s/%s' % (s['box'], w['box']))
            if s['text'] and not near(s['tx'], w['tx']):
                why.append('txXfrm %s/%s' % (s['tx'], w['tx']))
            if s['text'] and (len(s['sz']) != len(w['sz']) or any(abs(p - q) > 100 for p, q in zip(s['sz'], w['sz']))):
                why.append('sz %s/%s' % (s['sz'][:3], w['sz'][:3]))
        if why:
            detail.append(s['id'] + ' ' + '; '.join(why))
        else:
            ok += 1
    order = [s['id'] for s in ours] == [s['id'] for s in word]
    return ok, detail, order


def opened(folder):
    try:
        with open(os.path.join(folder, 'result.json')) as fh:
            r = json.load(fh)
        return r.get('opened', '?') + ('' if not r.get('dialogs') else ' dialogs')
    except OSError:
        return 'no result'


def main():
    results, built = sys.argv[1:3]
    out = open(sys.argv[3], 'w') if len(sys.argv) > 3 else sys.stdout
    stems = sorted({f[:-9] for f in os.listdir(built) if f.endswith('-own.docx')})
    print('layout\topenedOwn\topenedBare\tcacheOk\tcacheOf\tcacheOrder\tsameAsBare\tpresSame\tpresCxnsSame\tdetail', file=out)
    totals = dict(layouts=0, silent=0, exact=0, same=0, pres=0)
    for stem in stems:
        own, bare = stem + '-own', stem + '-bare'
        fo, fb = os.path.join(results, own), os.path.join(results, bare)
        row = [stem, opened(fo), opened(fb) if os.path.isdir(fb) else '-']
        ours_d, ours_c = parts(os.path.join(built, own + '.docx'))
        detail = []
        wo = os.path.join(fo, own + '.word.docx')
        if os.path.isfile(wo):
            wd, wc = parts(wo)
            if wc is None:
                row += ['', '', '', '', '', '']
                detail.append('Word saved no cache')
            else:
                so, sw = shapes(ours_d, ours_c), shapes(wd, wc)
                ok, det, order = compare(so, sw)
                if len(so) != len(sw):
                    det.insert(0, 'shapes %d/%d' % (len(so), len(sw)))
                detail += det[:4]
                same = '-'
                wbx = os.path.join(fb, bare + '.word.docx')
                pres_same = cx_same = '-'
                if os.path.isfile(wbx):
                    bd, bc = parts(wbx)
                    sb = shapes(bd, bc) if bc is not None else []
                    same = str(len(sb) == len(sw) and compare(sw, sb)[0] == len(sw))
                    po, pb = model(ours_d), model(bd)
                    pres_same, cx_same = str(po[0] == pb[0]), str(po[1] == pb[1])
                    if po[0] != pb[0]:
                        diff = [(a, b) for a, b in zip(po[0], pb[0]) if a != b][:2]
                        detail.append('pres %d/%d %s' % (len(po[0]), len(pb[0]), diff))
                row += [str(ok), str(len(so)), str(order), same, pres_same, cx_same]
                totals['exact'] += ok == len(so) == len(sw)
                totals['same'] += same == 'True'
                totals['pres'] += pres_same == 'True' and cx_same == 'True'
        else:
            row += ['', '', '', '', '', '']
            detail.append('no Word save')
        totals['layouts'] += 1
        totals['silent'] += row[1] == 'silent'
        row.append(' | '.join(detail))
        print('\t'.join(row), file=out)
    print('# %(layouts)d files: opened silently %(silent)d; cache within 1 pt %(exact)d; Word\'s save of ours = of the bare one %(same)d; '
          'presentation model = Word\'s %(pres)d' % totals, file=out)


if __name__ == '__main__':
    main()
