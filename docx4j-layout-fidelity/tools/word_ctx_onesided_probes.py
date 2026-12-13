# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round ctx1: contextual spacing when only one of two adjoining paragraphs of the same style asks for it (Jason,
2026-12-14, after the bench-loss diagnosis: "yes" to the contextual-spacing round). docx4j drops the space between two
paragraphs of one style when EITHER has w:contextualSpacing; on the bench (38a1ef5bb6, 95e967cf7b) Word for Mac kept
the first paragraph's space after where only the second was contextual. The round tier2 (t2c01-05) never had that
shape. Each probe is one case; the measured gap is between the baselines of "A ..." and "B ..." (12 pt Aptos lines).

  cx01  A Normal, w:after 240, not contextual; B Normal, contextual           (the second only)
  cx02  A Normal, w:after 240, contextual; B Normal, not contextual           (the first only)
  cx03  A Normal, w:after 240, contextual; B Normal, contextual               (both: control, expect 0)
  cx04  an EMPTY Normal paragraph, w:after 240, not contextual; B contextual  (38a1ef5bb6's shape, in the body)
  cx05  A Normal, w:after 240, not contextual; a table whose first cell's paragraph is Normal, contextual
  cx06  A, then an EMPTY Normal w:after 240, not contextual; a table as cx05  (38a1ef5bb6's shape)
  cx07  A Normal, w:afterAutospacing, not contextual; B Normal, contextual    (95e967cf7b: auto spacing)
  cx08  A Normal, w:after 240, not contextual; B Normal, contextual, w:before 360 (which space stands)
  cx09  A NoCtx (another style), w:after 240; B Normal, contextual            (different styles: control)
  cx10  A Normal, w:after 240, contextual; B Normal, not contextual, w:before 360

Normal is Word 365's (Aptos 12, after 8, line 1.16) unless a probe states otherwise. A4, margins 72, mode 15.

usage: word_ctx_onesided_probes.py <staging dir>   (writes <staging>/ctx1/<file>/, .sha256, order, ctx1.tsv)
       read with word_tier2_probes.py --read <pdf dir> [names]"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, ps

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'ctx1'
CTX = '<w:contextualSpacing/>'


def sp(after=None, before=None, after_auto=False):
    a = []
    if before is not None:
        a.append(f'w:before="{before}"')
    if after is not None:
        a.append(f'w:after="{after}"')
    if after_auto:
        a.append('w:afterAutospacing="1"')
    return f'<w:spacing {" ".join(a)}/>' if a else ''


def p(text, ppr=''):
    return para(t(text) if text else '', ppr)


def one_cell_table(cell_para):
    return T.table([[cell_para, p('second cell.')]]) + p('After the table.')


TAIL = p('Z: a plain Normal paragraph after the case.')
FILES = [
    ('cx01-second-only', p('A: Normal, after 240, not contextual.', sp(240)) + p('B: Normal, contextual.', CTX) + TAIL,
     'A after 240 not contextual; B contextual'),
    ('cx02-first-only', p('A: Normal, after 240, contextual.', sp(240) + CTX) + p('B: Normal, not contextual.') + TAIL,
     'A after 240 contextual; B not contextual'),
    ('cx03-both', p('A: Normal, after 240, contextual.', sp(240) + CTX) + p('B: Normal, contextual.', CTX) + TAIL,
     'both contextual (control)'),
    ('cx04-empty-then-ctx', p('A: a heading line, then an empty paragraph.') + p('', sp(240))
     + p('B: Normal, contextual.', CTX) + TAIL, 'empty Normal after 240 not contextual; B contextual'),
    ('cx05-table-second-only', p('A: Normal, after 240, not contextual.', sp(240))
     + one_cell_table(p('B: first cell, Normal, contextual.', CTX)), 'A after 240 not contextual; table cell B contextual'),
    ('cx06-table-empty-then-ctx', p('A: a heading line, then an empty paragraph.') + p('', sp(240))
     + one_cell_table(p('B: first cell, Normal, contextual.', CTX)), 'empty Normal after 240; table cell B contextual'),
    ('cx07-autospacing-then-ctx', p('A: Normal, after auto, not contextual.', sp(after_auto=True))
     + p('B: Normal, contextual.', CTX) + TAIL, 'A afterAutospacing not contextual; B contextual'),
    ('cx08-second-only-before', p('A: Normal, after 240, not contextual.', sp(240))
     + p('B: Normal, contextual, before 360.', sp(before=360) + CTX) + TAIL, 'A after 240; B contextual before 360'),
    ('cx09-different-styles', p('A: NoCtx style, after 240.', ps('NoCtx') + sp(240)) + p('B: Normal, contextual.', CTX) + TAIL,
     'A another style after 240; B Normal contextual (control)'),
    ('cx10-first-only-before', p('A: Normal, after 240, contextual.', sp(240) + CTX)
     + p('B: Normal, not contextual, before 360.', sp(before=360)) + TAIL, 'A contextual after 240; B before 360'),
]


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, body, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.package(f, pid, note, body, '', False, False, None)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{note}\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order), 'files')


if __name__ == '__main__':
    build(sys.argv[1])
