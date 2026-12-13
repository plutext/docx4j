# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round tier2rm2: the follow-up probes the round tier2rm's gate raised (Jason, 2026-12-13: "run the extra
probes"). Built on word_tier2rm_probes.py's styles (Ctx, NoCtx, Tight; before 10, after 10, exact 12 pt).

  em  a cell's last paragraph empty: does an empty contextual paragraph lose its space at the row's end mark?
      (direct w:contextualSpacing on Normal-spaced cells; Normal itself contextual; the empty mark at 6 pt)
  fl  the row mark inside a floating table (w:tblpPr, vertAnchor text), followed by a paragraph
  se  the seam of a corpus document: a table whose cells end in an empty contextual paragraph, followed directly by a
      text-anchored floating table with tblpY -218; mid-page, and near the page foot at two filler heights, and a
      control without contextual spacing
  nm  Normal by name or by styleId: a default style named Normal whose id is Standard; a style with id Normal named
      Plain; both in one document

usage: word_tier2rm2_probes.py <staging dir>   (writes <staging>/tier2rm2/<file>/, the .sha256, the order, tier2rm2.tsv)
       read the PDFs with word_tier2_probes.py --read <pdf dir> [names]"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
import word_tier2rm_probes as RM
from word_tier2_probes import para, t, ps, cell
from word_tier2rm_probes import p, SP, OFF, NORMAL, N_CTX, N_SPACED
from word_defaults_probes import styles

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'tier2rm2'
CTX = '<w:contextualSpacing/>'
FLOAT = ('<w:tblpPr w:leftFromText="180" w:rightFromText="180" w:vertAnchor="text" w:horzAnchor="margin" '
         'w:tblpY="{y}"/>')
BORDERS = ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                  for e in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'))


def table(rows, tblppr=''):
    """2 columns; rows = [[cell paragraphs xml, ...], ...]"""
    return (f'<w:tbl><w:tblPr>{tblppr}<w:tblW w:w="9026" w:type="dxa"/><w:tblBorders>{BORDERS}</w:tblBorders></w:tblPr>'
            '<w:tblGrid><w:gridCol w:w="4513"/><w:gridCol w:w="4513"/></w:tblGrid>'
            + ''.join('<w:tr>' + ''.join(cell(c) for c in r) + '</w:tr>' for r in rows) + '</w:tbl>')


def cells_text_then_empty(style=None, extra='', mark_rpr=''):
    """2x2, each cell: 'rNcM a' then an empty paragraph (its mark optionally sized)"""
    def empty():
        ppr = (ps(style) if style else '') + extra + (f'<w:rPr>{mark_rpr}</w:rPr>' if mark_rpr else '')
        return para('', ppr)
    return [[p(f'r{r}c{c} a', style, extra) + empty() for c in (1, 2)] for r in (1, 2)]


def cells_two(style=None, extra=''):
    return [[p(f'r{r}c{c} a', style, extra) + p(f'r{r}c{c} b', style, extra) for c in (1, 2)] for r in (1, 2)]


def tight_table(label):
    return [[p(f'{label} r{r}c{c}', 'Tight') for c in (1, 2)] for r in (1, 2)]


def wrap(inner, before='NoCtx', after='NoCtx', filler=0):
    fill = ''.join(p(f'Filler line {i + 1}.', 'Tight') for i in range(filler))
    return (p('Probe body follows.', 'Tight') + fill + p('Before the table.', before) + inner
            + p('After the table.', after) + p('Reference: exact 12 pt, no spacing.', 'Tight'))


def seam(cell_extra, filler):
    first = table(cells_text_then_empty(None, cell_extra, '<w:sz w:val="12"/><w:szCs w:val="12"/>'))
    second = table(tight_table('Float'), FLOAT.format(y=-218))
    return wrap(first + second, filler=filler)


def normal_named(sid, name, ppr, default=True):
    d = ' w:default="1"' if default else ''
    return (f'<w:style w:type="paragraph"{d} w:styleId="{sid}"><w:name w:val="{name}"/><w:qFormat/>'
            f'<w:pPr>{ppr}</w:pPr></w:style>')


def styles_nm(normals, base_id):
    """word365's styles with Normal replaced by the given elements; Ctx, NoCtx, Tight based on base_id"""
    common = RM.COMMON.replace('<w:basedOn w:val="Normal"/>', f'<w:basedOn w:val="{base_id}"/>')
    return styles('word365').replace(NORMAL, normals).replace('</w:styles>', common + '</w:styles>')


def std(normal, extra=''):
    return RM.styles_part(normal)(extra)


# (file, styles part xml, body xml, note)
FILES = [
    ('em01-direct-empty-last', std(N_SPACED), wrap(table(cells_text_then_empty(None, CTX))),
     'Normal spaced, not contextual; cells: text then an empty paragraph, both with w:contextualSpacing stated'),
    ('em02-normalctx-empty-last', std(N_CTX), wrap(table(cells_text_then_empty())),
     'Normal contextual; cells unstated: text then an empty paragraph'),
    ('em03-direct-empty-last-6pt', std(N_SPACED),
     wrap(table(cells_text_then_empty(None, CTX, '<w:sz w:val="12"/><w:szCs w:val="12"/>'))),
     'as em01, the empty paragraphs\' marks 6 pt'),
    ('fl01-float-normalctx', std(N_CTX), wrap(table(cells_two(), FLOAT.format(y=0))),
     'Normal contextual, cells unstated (as rm01), the table floating (tblpPr vertAnchor text, tblpY 0)'),
    ('fl02-float-direct', std(N_SPACED), wrap(table(cells_two(None, CTX), FLOAT.format(y=0))),
     'as rm06 (direct contextualSpacing), the table floating'),
    ('se01-seam-mid', std(N_SPACED), seam(CTX, 0),
     'cells end in an empty contextual paragraph (6 pt mark); then directly a floating table, tblpY -218; mid-page'),
    ('se02-seam-foot', std(N_SPACED), seam(CTX, 41), 'as se01, near the page foot (41 filler lines)'),
    ('se03-seam-foot-lower', std(N_SPACED), seam(CTX, 43), 'as se01, nearer the page foot (43 filler lines)'),
    ('se04-seam-foot-noctx', std(N_SPACED), seam('', 41), 'control for se02: no contextual spacing'),
    ('nm01-standard-named-normal', styles_nm(normal_named('Standard', 'Normal', SP + CTX), 'Standard'),
     wrap(table(cells_two())), 'default style id Standard, name Normal, contextual; cells unstated'),
    ('nm02-normal-id-named-plain', styles_nm(normal_named('Normal', 'Plain', SP + CTX), 'Normal'),
     wrap(table(cells_two())), 'default style id Normal, name Plain, contextual; cells unstated'),
    ('nm03-id-and-name-apart', styles_nm(normal_named('Normal', 'Plain', SP + CTX, default=False)
                                         + normal_named('Standard', 'Normal', SP + OFF), 'Standard'),
     wrap(table(cells_two('Normal'))),
     'id Normal named Plain (contextual, not default); id Standard named Normal (default, not contextual); '
     'cells state pStyle Normal'),
]


def build(staging):
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, part, body_xml, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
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
