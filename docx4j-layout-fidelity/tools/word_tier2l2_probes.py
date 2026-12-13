# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round tier2l2: what Word counts as one list when it drops automatic paragraph spacing between list items
(Jason, 2026-12-13: "do the probe of two numIds sharing a definition"). The round tier2's t2l01 put two adjoining
lists on different w:numId AND different w:abstractNum, so it could not say which of the two makes a list.

  ln01  two numIds sharing one abstractNum (no overrides; Word continues the numbering), NormalWeb items
  ln02  as ln01, the second numId restarting (w:lvlOverride/w:startOverride 1)
  ln03  control: two numIds on two abstractNums (t2l01's shape)
  ln04  one numId, items at ilvl 0 then ilvl 1 then ilvl 0 (levels within one list)
  ln05  as ln01 with t2l04's items (after automatic spacing only, before 0)

NormalWeb, Tight: word_tier2_probes.py's styles (Normal (Web) = before/after 100 with auto spacing, single lines).
A4, margins 72 pt, mode 15.

usage: word_tier2l2_probes.py <staging dir>  (writes <staging>/tier2l2/<file>/, the .sha256, the order and tier2l2.tsv)
       read the PDFs with word_tier2_probes.py --read <pdf dir> [names]"""
import hashlib, json, os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import word_tier2_probes as T
from word_tier2_probes import para, t, ps, DECL, W

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'tier2l2'
FMTS = ('decimal', 'lowerLetter', 'lowerRoman')


def abstract(i, levels=1, fmt='decimal'):
    lv = ''.join(f'<w:lvl w:ilvl="{k}"><w:start w:val="1"/><w:numFmt w:val="{FMTS[k] if levels > 1 else fmt}"/>'
                 f'<w:lvlText w:val="%{k + 1}."/><w:lvlJc w:val="left"/>'
                 f'<w:pPr><w:ind w:left="{720 * (k + 1)}" w:hanging="360"/></w:pPr></w:lvl>' for k in range(levels))
    kind = 'multilevel' if levels > 1 else 'singleLevel'
    return f'<w:abstractNum w:abstractNumId="{i}"><w:multiLevelType w:val="{kind}"/>{lv}</w:abstractNum>'


def num(n, a, restart=False):
    o = '<w:lvlOverride w:ilvl="0"><w:startOverride w:val="1"/></w:lvlOverride>' if restart else ''
    return f'<w:num w:numId="{n}"><w:abstractNumId w:val="{a}"/>{o}</w:num>'


def numbering(abstracts, nums):
    return f'{DECL}<w:numbering xmlns:w="{W}">{"".join(abstracts)}{"".join(nums)}</w:numbering>'


def item(text, n, ilvl=0, ppr_extra=''):
    return para(t(text), ppr_extra + f'<w:numPr><w:ilvl w:val="{ilvl}"/><w:numId w:val="{n}"/></w:numPr>')


AUTO = ps('NormalWeb')
AFTER_ONLY = ('<w:spacing w:before="0" w:after="100" w:afterAutospacing="1" w:line="240" w:lineRule="auto"/>')


def two_lists(ppr):
    return (para(t('Before the lists.'), ps('Tight'))
            + ''.join(item(f'List one item {i}.', 1, 0, ppr) for i in (1, 2))
            + ''.join(item(f'List two item {i}.', 2, 0, ppr) for i in (1, 2))
            + para(t('After the lists.'), ps('Tight')))


LEVELS = (para(t('Before the list.'), ps('Tight'))
          + item('Level 0 item 1.', 1, 0, AUTO) + item('Level 1 item 1.', 1, 1, AUTO) + item('Level 1 item 2.', 1, 1, AUTO)
          + item('Level 0 item 2.', 1, 0, AUTO) + para(t('After the list.'), ps('Tight')))

SHARED = numbering([abstract(0)], [num(1, 0), num(2, 0)])
# (file, numbering xml, body xml, note)
FILES = [
    ('ln01-shared-abstract', SHARED, two_lists(AUTO),
     'two adjoining lists, numId 1 and 2 on one abstractNum, NormalWeb items'),
    ('ln02-shared-abstract-restart', numbering([abstract(0)], [num(1, 0), num(2, 0, restart=True)]), two_lists(AUTO),
     'as ln01, numId 2 restarting at 1 (startOverride)'),
    ('ln03-two-abstracts', numbering([abstract(0), abstract(1, fmt='lowerLetter')], [num(1, 0), num(2, 1)]),
     two_lists(AUTO), 'control: numId 1 and 2 on two abstractNums (t2l01)'),
    ('ln04-levels', numbering([abstract(0, levels=2)], [num(1, 0)]), LEVELS,
     'one numId, items at ilvl 0, 1, 1, 0, NormalWeb'),
    ('ln05-shared-after-only', SHARED, two_lists(AFTER_ONLY),
     'as ln01, items with after automatic spacing only (t2l04)'),
]


def build(staging):
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, numbering_xml, body_xml, note in FILES:
        pid = name.split('-')[0]
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        T.NUMBERING = numbering_xml
        T.package(f, pid, note, body_xml, '', True, False, None)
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
