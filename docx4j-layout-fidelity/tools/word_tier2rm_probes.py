# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round tier2rm: what Word compares a table's end-of-row mark with, under w:contextualSpacing, and a cell holding
a single contextual paragraph in a style other than Normal (Jason, 2026-12-13: "test the treatment of the row's end
mark; also measure a cell holding a single contextual paragraph in a non-Normal style"). Follows the round tier2's t2c
files (word_tier2_probes.py), which showed a contextual paragraph beside a row mark keeping its space, without saying
what the mark is.

  rm  the row mark: Normal itself contextual (cells unstated, cells stating Normal, paragraphs around the table in
      Normal); a default paragraph style that is not Normal; the contextual flag stated on the cells' paragraphs only
  sp  one contextual paragraph per cell: Ctx (not Normal) in a 2x2 table and a one-column table, Normal-contextual in a
      one-column table (the planner's shape), Ctx with Ctx paragraphs around the table

Every spaced style is before 10, after 10, exact 12 pt, so a gap is the line plus the space that survives. Styles that
must not be contextual say w:contextualSpacing w:val="0", as Normal may be contextual. A4, margins 72 pt, mode 15.

usage: word_tier2rm_probes.py <staging dir>   (writes <staging>/tier2rm/<file>/, the .sha256, the order and tier2rm.tsv)
       read the PDFs with word_tier2_probes.py --read <pdf dir> [names]"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, ps, cell
from word_defaults_probes import styles

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'tier2rm'
SP = '<w:spacing w:before="200" w:after="200" w:line="240" w:lineRule="exact"/>'
OFF = '<w:contextualSpacing w:val="0"/>'
NORMAL = '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>'


def sty(sid, ppr, default=False):
    d = ' w:default="1"' if default else ''
    return (f'<w:style w:type="paragraph"{d} w:customStyle="1" w:styleId="{sid}"><w:name w:val="{sid}"/>'
            f'<w:basedOn w:val="Normal"/><w:pPr>{ppr}</w:pPr></w:style>')


COMMON = (sty('Ctx', SP + '<w:contextualSpacing/>') + sty('NoCtx', SP + OFF)
          + sty('Tight', '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/>' + OFF))


def styles_part(normal):
    """word365's styles with Normal replaced by the given element (or kept), plus Ctx, NoCtx, Tight and extras"""
    base = styles('word365')
    if normal:
        base = base.replace(NORMAL, normal)
    return lambda extra='': base.replace('</w:styles>', COMMON + extra + '</w:styles>')


N_PLAIN = None
N_CTX = ('<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/>'
         f'<w:pPr>{SP}<w:contextualSpacing/></w:pPr></w:style>')
N_SPACED = ('<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/>'
            f'<w:pPr>{SP}</w:pPr></w:style>')
# Normal not the default: Body is, and the cells' style decides which one the mark could be
N_CTX_NOT_DEFAULT = N_CTX.replace(' w:default="1"', '')
N_PLAIN_NOT_DEFAULT = NORMAL.replace(' w:default="1"', '')


def p(text, style=None, extra=''):
    ppr = (ps(style) if style else '') + extra
    return para(t(text), ppr)


def table(rows, ncols):
    borders = ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                      for e in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'))
    w = 9026 // ncols
    return (f'<w:tbl><w:tblPr><w:tblW w:w="{w * ncols}" w:type="dxa"/><w:tblBorders>{borders}</w:tblBorders></w:tblPr>'
            '<w:tblGrid>' + f'<w:gridCol w:w="{w}"/>' * ncols + '</w:tblGrid>'
            + ''.join('<w:tr>' + ''.join(cell(c, w) for c in r) + '</w:tr>' for r in rows) + '</w:tbl>')


def body(before, cells, after, ncols=2, nrows=2, per_cell=2, cell_extra=''):
    """before / after: (style or None); cells: style or None (unstated); per_cell paragraphs a, b, ..."""
    rows = [[''.join(p(f'r{r}c{c} {k}', cells, cell_extra) for k in 'ab'[:per_cell]) for c in range(1, ncols + 1)]
            for r in range(1, nrows + 1)]
    return (p('Probe body follows.', 'Tight') + p('Before the table.', before) + table(rows, ncols)
            + p('After the table.', after) + p('Reference: exact 12 pt, no spacing.', 'Tight'))


BODY_DEFAULT = sty('Body', SP + '<w:contextualSpacing/>', default=True)
BODY_PLAIN_DEFAULT = sty('Body', SP + OFF, default=True)

# (file, Normal element or None, extra styles, body xml, note)
FILES = [
    ('rm01-normal-ctx-cells', N_CTX, '', body('NoCtx', None, 'NoCtx'),
     'Normal contextual; cells unstated (Normal); before and after NoCtx'),
    ('rm02-normal-ctx-stated', N_CTX, '', body('NoCtx', 'Normal', 'NoCtx'),
     'as rm01, the cells stating pStyle Normal'),
    ('rm03-normal-ctx-around', N_CTX, '', body(None, 'Ctx', None),
     'Normal contextual; before and after the table Normal, cells Ctx'),
    ('rm04-body-default-cells', N_PLAIN_NOT_DEFAULT, BODY_DEFAULT, body('NoCtx', None, 'NoCtx'),
     'default style Body (contextual), Normal plain and not default; cells unstated (Body)'),
    ('rm05-normal-ctx-not-default', N_CTX_NOT_DEFAULT, BODY_PLAIN_DEFAULT, body('NoCtx', 'Normal', 'NoCtx'),
     'Normal contextual but not default (Body is, not contextual); cells state Normal'),
    ('rm06-direct-ctx-cells', N_SPACED, '', body('NoCtx', None, 'NoCtx', cell_extra='<w:contextualSpacing/>'),
     'Normal spaced, not contextual; cells unstated with w:contextualSpacing stated on each paragraph'),
    ('sp01-single-ctx-2x2', N_PLAIN, '', body('NoCtx', 'Ctx', 'NoCtx', per_cell=1),
     'one Ctx paragraph per cell, 2x2; before and after NoCtx'),
    ('sp02-single-ctx-1col', N_PLAIN, '', body('NoCtx', 'Ctx', 'NoCtx', ncols=1, nrows=3, per_cell=1),
     'one Ctx paragraph per cell, one column, three rows; before and after NoCtx'),
    ('sp03-single-normalctx-1col', N_CTX, '', body('NoCtx', None, 'NoCtx', ncols=1, nrows=3, per_cell=1),
     'Normal contextual; one unstated paragraph per cell, one column, three rows'),
    ('sp04-single-ctx-2x2-around', N_PLAIN, '', body('Ctx', 'Ctx', 'Ctx', per_cell=1),
     'one Ctx paragraph per cell, 2x2; before and after Ctx'),
]


def build(staging):
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, normal, extra, body_xml, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        part = styles_part(normal)(extra)
        T.STYLES_T2 = ''
        T.styles = lambda kind, part=part: part
        T.package(f, pid, note, body_xml, '', False, False, None)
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
