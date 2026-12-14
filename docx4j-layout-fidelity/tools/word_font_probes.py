# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round fonts3 (2026-12-14, Word for Mac 16.115.3 on macOS 26.4.1; a Windows set staged, not ordered): which
face Word draws for a font it lacks, the line it gives the faces it has, and what a complex-script run takes where
only half of its formatting is stated. Asked by the bench triage of that day (neurotic_docx_bench convert_1000) and by
the font fixes 1a163c561 .. f525e905f.

Every probe is a UNIT: a label line "#<id> <note>" (Arial 8, exact 10 pt), the probe's paragraphs (single spacing, no
space before or after, kept together), and an end line "#/" of the label's format. So
    height = the end line's baseline - the label's baseline - 10
is what the probe's paragraphs took, and the pitch is read between the probe's own lines.

  fa  an absent face (a made-up name, "Qzx..") by its fontTable entry: w:family by w:pitch, no entry, a name with a
      class word in it, a CSS list as the name
  fp  the same by w:panose1 (family auto, pitch variable), and panose against family or pitch
  fn  the same by w:altName: a face Word for Mac has, one it lacks, one in Office's cloud-font cache; with a panose
  fb  the bench documents' own entries: Myriad Pro, FS Jack, Stencil Std, Kaiti TC, Noto Sans Symbols (a bullet),
      Times, Baskerville
  fy  two cloud faces this Mac had not fetched: what is drawn while one is on its way (cold once only)
  fz  cloud faces (Lato, Source Sans Pro): last, since opening one may download it
      fa, fp, fn and fb are written once per document default: Aptos (the 2023 theme), Calibri (the 2007 theme) and
      Georgia (stated in docDefaults), which separates "the entry's rule" from "the document's default"
  lm  the single line of the faces both sides draw: four lines at 24 pt regular, bold and italic, four at 10 pt,
      and three empty 12 pt paragraphs
  cs  complex script: w:b without w:bCs (and the reverse), w:i, w:sz without w:szCs, on an rtl run, on Arabic in a
      plain run, on Latin in a w:cs run; with docDefaults that state w:szCs and that do not
  ce  the empty paragraph's mark: which slot's face and which size, bidi or not, w:rtl or not
  cl  a list label in a bidi paragraph
  cd  digits of an LTR run in a bidi paragraph, with w:themeFontLang w:bidi="ar-SA" and without
  ca  Arabic text in a face with none: Aptos, Calibri, an absent sans, serif faces

Word for Mac's answers (two runs, a fresh Word per document, the same but for one cloud face; docx4j f525e905f on
that Mac, target=mac, beside them where it differs):

  an absent face (fa, fp, fn; the same under all three document defaults)
    w:family roman, or no fontTable entry at all        Cambria      (a CSS list as the name too; docx4j: Calibri for
                                                                     that, Cousine for a name with "Mono" in it)
    any other w:family, or an entry without one         Calibri      (docx4j: Courier New for modern + fixed)
    w:pitch, w:panose1, a class word in the name        no effect
    w:altName                                           that face where Word has it or can fetch it (Arial, Tahoma,
        Helvetica; Segoe UI, Open Sans, Roboto, Univers, Lato, Montserrat, Poppins from Office's cloud fonts, fetched
        while the document opens); else the family rule (Frutiger: Calibri, Cambria if roman).  A comma list is not
        read as a list (the family rule).  docx4j: Arimo for Segoe UI and Helvetica, the family rule for cloud faces
    the name itself a cloud face (Noto Sans, Lato, Source Sans Pro, Raleway, Segoe UI, Open Sans)
                                                        that face, whatever w:altName says.  On the run which fetched
        Noto Sans its lines were Arial's (the altName's, 23.08 at 20 pt) under Noto Sans glyphs; 27.28 once cached
    Myriad Pro (both bench entries)                     Segoe UI, 26.7 a line at 20 pt  (docx4j: Arimo, 22.96).
        214f17788e's Word PDF has Arial: not reproduced here
    Stencil Std                                         Impact; the same entry under another name: Calibri (by name)
    Kaiti TC (charset 88)                               Microsoft JhengHei, Latin too, 34.6 a line at 20 pt
                                                        (docx4j: Arial Unicode MS + Calibri, 24.4)
    FS Jack: Calibri.  Times: Times New Roman, 1.15 em.  Baskerville: macOS's Baskerville (docx4j: 26.2 for 22.96)
    a bullet U+25CF in Noto Sans Symbols (altName Calibri): Calibri, the mark italic or bold too; in an absent face
        with no entry: Times New Roman  (docx4j: Segoe UI Symbol, 1.55 pt a line taller).  a3d29116c7's Segoe Print
        Bold: not reproduced

  the single line (lm), per em: hhea ascender - descender + lineGap of the file drawn, in every face read (Palatino
    1.1001, Book Antiqua 1.2056 in all four styles, Baskerville 1.144 / bold 1.151 / italic 1.127, Geneva 1.3335,
    Arial 1.1499, Calibri and Aptos 1.2207, and the other faces of lm02 and lm03), but:
      Times New Roman   1.15: macOS's file (hhea gap 87), not Word's own copy (gap 0, 1.1074)
      Helvetica         1.20 where the run names it (hhea 1.00, no gap; OS/2 win 1.175); drawn for an absent face
                        by w:altName (fn04) its line is the hhea 1.00
      Baskerville Old Face 1.153 (hhea 1.00; win 1.14)
      Microsoft JhengHei   1.728 (hhea 1.3301 x 1.3, as East Asian faces on Windows)
    "Times" and "Courier" are drawn in Times New Roman and Courier New.  docx4j: Palatino 1.656 and Baskerville 1.30
    (OS/2 win), Book Antiqua 1.243, Helvetica and Helvetica Neue in Arimo at 1.15, Geneva in Arial, Monaco in Courier
    New, Avenir in Arimo, Didot and Hoefler Text in Cambria

  complex script (cs, ce, cl, cd, ca)
    a w:rtl or w:cs run, Arabic or Latin    w:bCs, w:iCs, w:szCs; w:b, w:i, w:sz are not read.  No w:szCs anywhere:
                                            10 pt (docx4j: w:sz)
    Arabic in a run with neither            w:b, w:i, w:sz (in a bidi paragraph too)
    an empty paragraph's mark               w:rtl or w:cs on the mark: the cs face and w:szCs (docx4j: the ascii face);
                                            w:bidi alone: the ascii face at w:szCs; neither: ascii and w:sz
    a list label                            in a w:bidi paragraph the cs face, w:szCs and w:bCs of the level (or of
                                            the mark), whatever the text; else ascii, w:sz, w:b  (docx4j: the Latin
                                            set in both)
    digits                                  as typed in every run (rtl and cs runs too), themeFontLang bidi or not
    Arabic in a face with none              Aptos, Verdana: Arial; Times New Roman, Cambria, Georgia, an absent roman
                                            face: Times New Roman; Helvetica: Times New Roman (docx4j: Arial); an
                                            absent swiss face: its Calibri, which has Arabic (docx4j: Arial); Geeza
                                            Pro: itself (docx4j: SF Arabic).  The line is the drawn face's (Aptos
                                            with Arabic: 23.04 at 20 pt; docx4j: Aptos's 24.4)

usage: word_font_probes.py <staging dir>      (writes <staging>/fonts3/<file>/, .sha256, order, fonts3.tsv)
       word_font_probes.py --flat <dir>         (the docx files alone, for a Word for Mac batch or a render)
       word_font_probes.py --read <pdf dir> [names]
           per probe: the faces drawn (PostScript name @ size), the first line's x extent, the pitch, the height
       word_font_probes.py --compare <Word's pdf dir> <docx4j's pdf dir> [names]      (tab separated)
       word_font_probes.py --tables <font dir>...
           per face of every font file: head unitsPerEm, hhea, OS/2 typo and win, fsSelection (tab separated;
           the standard library alone, so it runs on the Mac)"""
import hashlib, json, os, re, struct, subprocess, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'fonts3'
W = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'
R = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'
REL = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships/'
DECL = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
CT = 'application/vnd.openxmlformats-officedocument.'
THEMES = os.path.join(HERE, '..', '..', 'docx4j-core', 'src', 'main', 'resources', 'org', 'docx4j', 'openpackaging',
                      'parts', 'WordprocessingML')

SINGLE = '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/>'
LABEL_RPR = '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Arial"/><w:sz w:val="16"/><w:szCs w:val="16"/>'
LABEL_PPR = '<w:spacing w:before="0" w:after="0" w:line="200" w:lineRule="exact"/>'
LATIN = 'Hamburgefonstiv 0123 quick fox'
ARABIC = 'هذا نص عربي للتجربة فقط'
CJK = '繁體中文測試 Latin 2026'


def esc(s):
    return s.replace('&', '&amp;').replace('<', '&lt;').replace('"', '&quot;')


def run(text, rpr=''):
    return f'<w:r>{f"<w:rPr>{rpr}</w:rPr>" if rpr else ""}<w:t xml:space="preserve">{esc(text)}</w:t></w:r>'


def para(runs='', ppr=''):
    return f'<w:p>{f"<w:pPr>{ppr}</w:pPr>" if ppr else ""}{runs}</w:p>'


def fonts(name, cs=None):
    n = esc(name)
    return f'<w:rFonts w:ascii="{n}" w:eastAsia="{n}" w:hAnsi="{n}" w:cs="{esc(cs or name)}"/>'


def size(hp):
    return f'<w:sz w:val="{hp}"/><w:szCs w:val="{hp}"/>'


def lines(text, rpr, n, ppr=''):
    """One paragraph of n lines of the text, a w:br between them, its mark as its runs"""
    runs = ''.join((f'<w:r><w:rPr>{rpr}</w:rPr><w:br/></w:r>' if k else '') + run(text, rpr) for k in range(n))
    return para(runs, f'<w:keepNext/><w:keepLines/>{SINGLE}{ppr}<w:rPr>{rpr}</w:rPr>')


def empties(rpr, n, ppr=''):
    return para('', f'<w:keepNext/>{SINGLE}{ppr}<w:rPr>{rpr}</w:rPr>') * n


def unit(pid, note, content):
    return (para(run(f'#{pid} {note}', LABEL_RPR), '<w:keepNext/>' + LABEL_PPR) + content
            + para(run('#/', LABEL_RPR), LABEL_PPR))


def font(name, family=None, pitch=None, alt=None, panose=None, charset='00', not_tt=False):
    """A fontTable entry, its children in the schema's order"""
    return (f'<w:font w:name="{esc(name)}">' + (f'<w:altName w:val="{esc(alt)}"/>' if alt else '')
            + (f'<w:panose1 w:val="{panose}"/>' if panose else '') + f'<w:charset w:val="{charset}"/>'
            + (f'<w:family w:val="{family}"/>' if family else '') + ('<w:notTrueType/>' if not_tt else '')
            + (f'<w:pitch w:val="{pitch}"/>' if pitch else '') + '</w:font>')


def words(**kw):
    return ' '.join(f'{k}={v}' for k, v in kw.items() if v) or 'an entry of charset alone'


def absent(pid, name, entry_kw, note=None, text=LATIN, extra='', hp=40):
    """A unit of two lines in the absent face `name`, and its entry (None for no entry)"""
    entry = font(name, **entry_kw) if entry_kw is not None else None
    note = note or (f'{name}: ' + (words(**entry_kw) if entry_kw is not None else 'no fontTable entry'))
    return unit(pid, note, lines(text, fonts(name) + size(hp) + extra, 2)), entry


PANOSE = {'arial': '020B0604020202020204', 'times-new-roman': '02020603050405020304',
          'courier-new': '02070309020205020404', 'georgia': '02040502050405020303', 'verdana': '020B0604030504040204',
          'calibri': '020F0502020204030204', 'cambria': '02040503050406030204', 'impact': '020B0806030902050204',
          'comic-sans': '030F0702030302020204', 'segoe-ui': '020B0502040204020203',
          'arial-black': '020B0A04020102020204', 'arial-narrow': '020B0606020202030204',
          'consolas': '020B0609020204030204', 'brush-script': '03060802040406070304',
          'myriad-pro': '020B0503030403020204', 'fs-jack': '02000503000000020004',
          'stencil-std': '04020904080802020404', 'times-mac': '02000500000000000000',
          'baskerville': '02020502070401020303', 'kaiti': '02010600040101010101', 'zeros': '0' * 20}


def fa():
    out, k = [], 0
    for family in ('roman', 'swiss', 'modern', 'script', 'decorative', 'auto', None):
        for pitch in ('fixed', 'variable', 'default', None):
            k += 1
            out.append(absent(f'fa{k:02d}', f'Qzxa{k:02d}', dict(family=family, pitch=pitch)))
    out.append(absent('fa29', 'Qzxa29', None))
    out.append(absent('fa30', 'Qzxa Sans', None))
    out.append(absent('fa31', 'Qzxa Serif', None))
    out.append(absent('fa32', 'Qzxa Mono', None))
    out.append(absent('fa33', '"Calibri", Arial, sans-serif', None, note='a CSS list as the name, no entry (d9cd734a9d)'))
    out.append(absent('fa34', 'Qzxa34', None, extra='<w:b/><w:bCs/>', note='Qzxa34: no entry, bold'))
    out.append(absent('fa35', 'Qzxa35', dict(family='roman', pitch='variable'), extra='<w:b/><w:bCs/>',
                      note='Qzxa35: family=roman pitch=variable, bold'))
    out.append(absent('fa36', 'Qzxa36', dict(family='swiss', pitch='variable'), extra='<w:i/><w:iCs/>',
                      note='Qzxa36: family=swiss pitch=variable, italic'))
    return out


def fp():
    out = []
    for k, (label, p) in enumerate(PANOSE.items(), 1):
        out.append(absent(f'fp{k:02d}', f'Qzxp{k:02d}', dict(family='auto', pitch='variable', panose=p),
                          note=f'Qzxp{k:02d}: family=auto pitch=variable panose={p} ({label})'))
    k = len(PANOSE)
    for family, pitch, p, bold in (('roman', 'variable', 'arial', False), ('swiss', 'variable', 'times-new-roman', False),
                                   ('auto', 'fixed', 'arial', False), ('modern', 'fixed', 'arial', False),
                                   ('modern', 'variable', 'courier-new', False), (None, None, 'arial', False),
                                   (None, None, 'times-new-roman', False), (None, None, 'courier-new', False),
                                   ('auto', 'variable', 'myriad-pro', True), ('auto', 'variable', 'times-new-roman', True),
                                   ('swiss', 'variable', 'zeros', False), ('roman', 'variable', 'zeros', False)):
        k += 1
        out.append(absent(f'fp{k:02d}', f'Qzxp{k:02d}', dict(family=family, pitch=pitch, panose=PANOSE[p]),
                          extra='<w:b/><w:bCs/>' if bold else '',
                          note=f'Qzxp{k:02d}: family={family} pitch={pitch} panose of {p}' + (', bold' if bold else '')))
    k += 1
    out.append(absent(f'fp{k:02d}', f'Qzxp{k:02d}', dict(family='decorative', pitch='variable', panose=PANOSE['stencil-std'],
                                                         charset='4D', not_tt=True),
                      note=f'Qzxp{k:02d}: Stencil Std\'s entry (charset 4D, notTrueType) under another name'))
    return out


def fn():
    out, k = [], 0
    alts = ('Arial', 'Times New Roman', 'Courier New', 'Helvetica', 'Tahoma', 'Segoe UI', 'Open Sans', 'Roboto',
            'Frutiger', 'Univers', 'Qzxnone', 'Arial, Helvetica', 'Segoe UI, Arial', 'Frutiger, Times New Roman')
    for alt in alts:
        k += 1
        out.append(absent(f'fn{k:02d}', f'Qzxn{k:02d}', dict(family='swiss', pitch='variable', alt=alt)))
    for alt, kw in (('Segoe UI', dict(family='swiss', pitch='variable', panose=PANOSE['zeros'], not_tt=True)),
                    ('Segoe UI', dict(family='swiss', pitch='variable', panose=PANOSE['myriad-pro'])),
                    ('Segoe UI', dict(family='roman', pitch='variable')),
                    ('Segoe UI', dict(family='modern', pitch='fixed')),
                    ('Segoe UI', dict()),
                    ('Frutiger', dict(family='roman', pitch='variable')),
                    ('Frutiger', dict(family='auto', pitch='variable', panose=PANOSE['times-new-roman'])),
                    ('Arial', dict(family='roman', pitch='variable')),
                    ('Arial', dict(family='auto', pitch='variable', panose=PANOSE['times-new-roman'])),
                    ('Times New Roman', dict(family='swiss', pitch='variable', panose=PANOSE['arial'])),
                    ('Arial', dict()),
                    ('Calibri', dict(family='auto', pitch='default'))):
        k += 1
        out.append(absent(f'fn{k:02d}', f'Qzxn{k:02d}', dict(alt=alt, **kw)))
    return out


def bullet_unit(pid, num_id, note, mark=''):
    """Two items of a bullet list; `mark` is added to the paragraph mark's rPr alone, which the label takes"""
    ppr = f'<w:keepNext/><w:numPr><w:ilvl w:val="0"/><w:numId w:val="{num_id}"/></w:numPr>{SINGLE}'
    r = fonts('Arial') + size(24)
    return unit(pid, note, para(run('A bullet whose label is in the absent face', r), ppr + f'<w:rPr>{r}{mark}</w:rPr>') * 2)


def fb(myriad):
    """The bench documents' entries; `myriad` chooses which document's Myriad Pro entry (a name has one entry)"""
    out = []
    if myriad == 1:
        out.append(absent('fb01', 'Myriad Pro', dict(family='auto', pitch='variable', panose=PANOSE['myriad-pro']),
                          note='Myriad Pro as 1fef0faeb8: family=auto pitch=variable panose 020B0503030403020204'))
    else:
        out.append(absent('fb01', 'Myriad Pro', dict(family='swiss', pitch='variable', alt='Segoe UI',
                                                     panose=PANOSE['zeros'], not_tt=True),
                          note='Myriad Pro as 214f17788e: altName Segoe UI, panose zeros, swiss, notTrueType, variable'))
    out.append(absent('fb02', 'FS Jack', dict(family='modern', pitch='variable', panose=PANOSE['fs-jack'], not_tt=True),
                      note='FS Jack as c28aafcf60: modern, variable, notTrueType, panose 02000503000000020004'))
    out.append(absent('fb03', 'Stencil Std', dict(family='decorative', pitch='variable', panose=PANOSE['stencil-std'],
                                                  charset='4D', not_tt=True),
                      note='Stencil Std as 3a0f2e4a57: decorative, variable, charset 4D, panose 04020904080802020404'))
    out.append(absent('fb04', 'Kaiti TC', dict(family='auto', pitch='variable', panose=PANOSE['kaiti'], charset='88'),
                      text=CJK, note='Kaiti TC as 61e555c547: auto, variable, charset 88; Han and Latin'))
    out.append(absent('fb05', 'Times', dict(family='auto', pitch='variable', panose=PANOSE['times-mac']),
                      note='Times as 3a0f2e4a57: auto, variable, panose 02000500000000000000'))
    out.append(absent('fb06', 'Baskerville', dict(family='roman', pitch='variable', alt='Baskerville Old Face',
                                                  panose=PANOSE['baskerville']),
                      note='Baskerville as 3a0f2e4a57: altName Baskerville Old Face, roman, variable'))
    out.append((bullet_unit('fb07', 1, 'a bullet U+25CF in Noto Sans Symbols as a3d29116c7: altName Calibri, auto, default'),
                font('Noto Sans Symbols', family='auto', pitch='default', alt='Calibri')))
    out.append((bullet_unit('fb08', 2, 'a bullet U+25CF in Qzxb08, no entry'), None))
    out.append(absent('fb09', 'Noto Sans', dict(family='swiss', pitch='variable', alt='Arial'),
                      note='Noto Sans as b7f325bd51: altName Arial, swiss, variable'))
    # a3d29116c7's paragraph marks are italic, and its Word PDF has SegoePrint-Bold for the bullets
    out.append((bullet_unit('fb10', 1, 'the bullet of fb07, the mark italic (as a3d29116c7)', '<w:i/><w:iCs/>'), None))
    out.append((bullet_unit('fb11', 1, 'the bullet of fb07, the mark bold', '<w:b/><w:bCs/>'), None))
    out.append((bullet_unit('fb12', 2, 'the bullet of fb08, the mark italic', '<w:i/><w:iCs/>'), None))
    return out


def fz():
    out = [absent('fz01', 'Lato', dict(family='swiss', pitch='variable', alt='Arial'),
                  note='Lato as b7f325bd51: altName Arial, swiss, variable'),
           absent('fz02', 'Qzxz02', dict(family='swiss', pitch='variable', alt='Lato')),
           absent('fz03', 'Source Sans Pro', dict(family='swiss', pitch='variable', alt='Source Sans Pro'),
                  note='Source Sans Pro as 8f05cb9991: altName itself, swiss, variable'),
           absent('fz04', 'Qzxz04', dict(family='swiss', pitch='variable', alt='Montserrat')),
           absent('fz05', 'Segoe UI', None, note='Segoe UI itself (in the cloud-font cache of this Mac), no entry'),
           absent('fz06', 'Open Sans', None, note='Open Sans itself (in the cloud-font cache of this Mac), no entry')]
    return out


def fy():
    """Cloud faces this Mac had not yet fetched when the probe was first run (2026-12-14): what Word lays out and
    draws while a face is on its way.  Cold once only; a second run reads the cached face"""
    return [absent('fy01', 'Qzxy01', dict(family='roman', pitch='variable', alt='Poppins')),
            absent('fy02', 'Raleway', dict(family='swiss', pitch='variable', alt='Times New Roman'),
                   note='Raleway itself: altName Times New Roman, swiss, variable')]


LM = {
    'lm01': ('the faces the bench asked of', ['Palatino', 'Book Antiqua', 'Helvetica', 'Times', 'Baskerville', 'Geneva',
                                              'Arial', 'Times New Roman', 'Calibri', 'Aptos']),
    'lm02': ('macOS faces', ['Helvetica Neue', 'Courier', 'Gill Sans', 'Optima', 'Futura', 'Menlo', 'Monaco',
                             'Lucida Grande', 'Avenir', 'Didot', 'American Typewriter', 'Palatino Linotype',
                             'Baskerville Old Face', 'Hoefler Text']),
    'lm03': ('Office faces', ['Cambria', 'Georgia', 'Verdana', 'Tahoma', 'Courier New', 'Garamond', 'Trebuchet MS',
                              'Century Schoolbook', 'Bookman Old Style', 'Impact', 'Segoe Print', 'Microsoft JhengHei',
                              'Century Gothic', 'Arial Narrow']),
}


def lm(prefix):
    out = []
    for k, face in enumerate(LM[prefix][1], 1):
        f, p = fonts(face), f'{prefix}.{k:02d}'
        out.append((unit(p + 'r', f'{face} 24 regular, 4 lines', lines(LATIN, f + size(48), 4)), None))
        out.append((unit(p + 'b', f'{face} 24 bold, 4 lines', lines(LATIN, f + size(48) + '<w:b/><w:bCs/>', 4)), None))
        out.append((unit(p + 'i', f'{face} 24 italic, 4 lines', lines(LATIN, f + size(48) + '<w:i/><w:iCs/>', 4)), None))
        out.append((unit(p + 's', f'{face} 10 regular, 4 lines', lines(LATIN, f + size(20), 4)), None))
        out.append((unit(p + 'e', f'{face} 12, 3 empty paragraphs', empties(f + size(24), 3)), None))
    return out


RTL, BIDI = '<w:rtl/>', '<w:bidi/>'
AR20 = fonts('Arial') + size(40)


def cs():
    """Half-stated complex-script formatting; the faces are Arial in every slot, 20 pt where a size is whole"""
    f = fonts('Arial')
    rows = [
        ('rtl run, Arabic: sz 40 and szCs 40 (control)', ARABIC, f + size(40) + RTL, BIDI),
        ('rtl run, Arabic: w:b alone', ARABIC, f + '<w:b/>' + size(40) + RTL, BIDI),
        ('rtl run, Arabic: w:bCs alone', ARABIC, f + '<w:bCs/>' + size(40) + RTL, BIDI),
        ('rtl run, Arabic: w:i alone', ARABIC, f + '<w:i/>' + size(40) + RTL, BIDI),
        ('rtl run, Arabic: w:iCs alone', ARABIC, f + '<w:iCs/>' + size(40) + RTL, BIDI),
        ('rtl run, Arabic: w:sz 40 alone', ARABIC, f + '<w:sz w:val="40"/>' + RTL, BIDI),
        ('rtl run, Arabic: w:szCs 40 alone', ARABIC, f + '<w:szCs w:val="40"/>' + RTL, BIDI),
        ('plain run, Arabic: w:b alone', ARABIC, f + '<w:b/>' + size(40), ''),
        ('plain run, Arabic: w:bCs alone', ARABIC, f + '<w:bCs/>' + size(40), ''),
        ('plain run, Arabic: w:i alone', ARABIC, f + '<w:i/>' + size(40), ''),
        ('plain run, Arabic: w:sz 40 alone', ARABIC, f + '<w:sz w:val="40"/>', ''),
        ('plain run, Arabic: w:szCs 40 alone', ARABIC, f + '<w:szCs w:val="40"/>', ''),
        ('w:cs run, Latin: w:b alone', LATIN, f + '<w:b/>' + size(40) + '<w:cs/>', ''),
        ('w:cs run, Latin: w:bCs alone', LATIN, f + '<w:bCs/>' + size(40) + '<w:cs/>', ''),
        ('w:cs run, Latin: w:sz 40 alone', LATIN, f + '<w:sz w:val="40"/><w:cs/>', ''),
        ('w:cs run, Latin: w:szCs 40 alone', LATIN, f + '<w:szCs w:val="40"/><w:cs/>', ''),
        ('rtl run, Latin: w:b alone', LATIN, f + '<w:b/>' + size(40) + RTL, ''),
        ('rtl run, Latin: w:sz 40 alone', LATIN, f + '<w:sz w:val="40"/>' + RTL, ''),
        ('rtl run, Latin: w:szCs 40 alone', LATIN, f + '<w:szCs w:val="40"/>' + RTL, ''),
        ('plain run, Latin: w:bCs alone (control)', LATIN, f + '<w:bCs/>' + size(40), ''),
        ('plain run, Latin: w:szCs 40 alone (control)', LATIN, f + '<w:szCs w:val="40"/>', ''),
        ('plain run, Arabic, bidi paragraph: w:b alone', ARABIC, f + '<w:b/>' + size(40), BIDI),
        ('plain run, Arabic, bidi paragraph: w:sz 40 alone', ARABIC, f + '<w:sz w:val="40"/>', BIDI),
    ]
    return [(unit(f'cs{k:02d}', note, lines(text, rpr, 2, ppr)), None) for k, (note, text, rpr, ppr) in enumerate(rows, 1)]


def ce():
    """Three empty paragraphs by their mark: Arial 1.149 em a line, Calibri 1.2207"""
    two = '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Calibri"/>'
    one = fonts('Arial')
    rows = [
        ('LTR, mark Arial in every slot, 20 pt (control: 3 x 23.0)', one + size(40), ''),
        ('LTR, mark ascii Arial, cs Calibri, 20 pt (ascii 69.0, cs 73.2)', two + size(40), ''),
        ('bidi, the same', two + size(40), BIDI),
        ('bidi, the same, mark w:rtl', two + size(40) + RTL, BIDI),
        ('LTR, the same, mark w:rtl', two + size(40) + RTL, ''),
        ('bidi, the same, mark w:cs', two + size(40) + '<w:cs/>', BIDI),
        ('LTR, mark Arial, sz 20, szCs 60 (sz 34.5, szCs 103.4)', one + '<w:sz w:val="20"/><w:szCs w:val="60"/>', ''),
        ('bidi, the same', one + '<w:sz w:val="20"/><w:szCs w:val="60"/>', BIDI),
        ('bidi, the same, mark w:rtl', one + '<w:sz w:val="20"/><w:szCs w:val="60"/>' + RTL, BIDI),
        ('LTR, the same, mark w:rtl', one + '<w:sz w:val="20"/><w:szCs w:val="60"/>' + RTL, ''),
        ('bidi, the same, mark w:cs', one + '<w:sz w:val="20"/><w:szCs w:val="60"/><w:cs/>', BIDI),
        ('bidi, mark Arial, sz 60 alone', one + '<w:sz w:val="60"/>', BIDI),
        ('bidi, mark Arial, szCs 60 alone', one + '<w:szCs w:val="60"/>', BIDI),
        ('LTR, mark Arial, szCs 60 alone', one + '<w:szCs w:val="60"/>', ''),
    ]
    return [(unit(f'ce{k:02d}', note, empties(rpr, 3, ppr)), None) for k, (note, rpr, ppr) in enumerate(rows, 1)]


# list labels: the level's own rPr (abstract 10, 11), or the paragraph mark's (abstract 12)
CL_LEVELS = {
    10: '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Courier New"/><w:b/><w:sz w:val="40"/>',
    11: '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Courier New"/><w:bCs/><w:szCs w:val="40"/>',
    12: '',
}


def cl():
    lat = fonts('Arial') + size(24)
    ara = lat + RTL
    mark_a = '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Courier New"/><w:b/><w:sz w:val="40"/>'
    mark_c = '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Courier New"/><w:bCs/><w:szCs w:val="40"/>'
    rows = [
        (10, 'level: ascii Arial, cs Courier New, w:b, w:sz 40; LTR paragraph', '', None),
        (10, 'the same; bidi paragraph, Arabic', BIDI, None),
        (10, 'the same; bidi paragraph, Latin text', BIDI, 'latin'),
        (11, 'level: ascii Arial, cs Courier New, w:bCs, w:szCs 40; LTR paragraph', '', None),
        (11, 'the same; bidi paragraph, Arabic', BIDI, None),
        (12, 'level without rPr; the mark: ascii Arial, cs Courier New, w:b, w:sz 40; LTR paragraph', '', mark_a),
        (12, 'the same; bidi paragraph, Arabic', BIDI, mark_a),
        (12, 'level without rPr; the mark: w:bCs, w:szCs 40; LTR paragraph', '', mark_c),
        (12, 'the same; bidi paragraph, Arabic', BIDI, mark_c),
        (12, 'level without rPr; the mark as the mark of 2 with w:rtl; bidi paragraph, Arabic', BIDI, mark_a + RTL),
    ]
    out = []
    for k, (abstract, note, bidi, mark) in enumerate(rows, 1):
        latin = mark == 'latin'
        mark = '' if latin or mark is None else mark
        text = run(ARABIC, ara) if bidi and not latin else run('The text of the item', lat)
        ppr = (f'<w:keepNext/><w:numPr><w:ilvl w:val="0"/><w:numId w:val="{100 + k}"/></w:numPr>{bidi}{SINGLE}'
               + (f'<w:rPr>{mark}</w:rPr>' if mark else ''))
        out.append((unit(f'cl{k:02d}', note, para(text, ppr) * 2), None, (100 + k, abstract)))
    return out


def cd():
    lat = fonts('Arial') + size(40)
    def lang(code):
        return f'<w:lang w:bidi="{code}"/>' if code else ''
    rows = [
        ('bidi paragraph, one plain run, w:lang bidi ar-MA', BIDI, [('Year 2018 and 0,1%', lat + lang('ar-MA'))]),
        ('bidi paragraph, one plain run, w:lang bidi ar-SA', BIDI, [('Year 2018 and 0,1%', lat + lang('ar-SA'))]),
        ('bidi paragraph, one plain run, no w:lang', BIDI, [('Year 2018 and 0,1%', lat)]),
        ('bidi paragraph, a plain run of digits alone, ar-SA', BIDI, [('2018', lat + lang('ar-SA'))]),
        ('bidi paragraph, Arabic rtl runs about a plain run of digits, ar-SA', BIDI,
         [(ARABIC + ' ', lat + RTL), ('2018', lat + lang('ar-SA')), (' ' + ARABIC[:7], lat + RTL)]),
        ('bidi paragraph, digits inside the rtl run, ar-SA', BIDI, [(ARABIC[:7] + ' 2018 ' + ARABIC[8:], lat + RTL + lang('ar-SA'))]),
        ('bidi paragraph, digits in a w:cs run, ar-SA', BIDI, [('Year 2018 and 0,1%', lat + '<w:cs/>' + lang('ar-SA'))]),
        ('LTR paragraph, digits inside an rtl run, ar-SA', '', [(ARABIC[:7] + ' 2018 ' + ARABIC[8:], lat + RTL + lang('ar-SA'))]),
        ('LTR paragraph, one plain run, ar-SA', '', [('Year 2018 and 0,1%', lat + lang('ar-SA'))]),
        ('LTR paragraph, one plain run, no w:lang (control)', '', [('Year 2018 and 0,1%', lat)]),
    ]
    out = []
    for k, (note, bidi, runs) in enumerate(rows, 1):
        body = para(''.join(run(tx, rp) for tx, rp in runs), f'<w:keepNext/>{SINGLE}{bidi}<w:rPr>{lat}</w:rPr>')
        out.append((unit(f'cd{k:02d}', note, body), None))
    return out


def ca():
    faces = [('Aptos', None), ('Calibri', None), ('Qzxc Grotesk', dict(family='swiss', pitch='variable')),
             ('Qzxc03', dict(family='swiss', pitch='variable', panose=PANOSE['arial'])), ('Helvetica', None),
             ('Verdana', None), ('Times New Roman', None), ('Cambria', None), ('Georgia', None),
             ('Qzxc Antiqua', dict(family='roman', pitch='variable')), ('Courier New', None), ('Arial', None),
             ('Geeza Pro', None)]
    out = []
    for k, (face, kw) in enumerate(faces, 1):
        entry = font(face, **kw) if kw is not None else None
        every = fonts(face) + size(40)
        latin_only = f'<w:rFonts w:ascii="{face}" w:hAnsi="{face}"/>' + size(40)
        out.append((unit(f'ca{k:02d}a', f'{face} in every slot: Arabic in a plain run, LTR paragraph', lines(ARABIC, every, 2)), entry))
        out.append((unit(f'ca{k:02d}b', f'{face} in every slot: Arabic in an rtl run, bidi paragraph',
                         lines(ARABIC, every + RTL, 2, BIDI)), None))
        out.append((unit(f'ca{k:02d}c', f'{face} in ascii and hAnsi alone: Arabic in a plain run, LTR paragraph',
                         lines(ARABIC, latin_only, 2)), None))
    return out


# name -> (default kind, settings kind, units, note)
DEFAULTS = {'aptos': 'Aptos (the 2023 theme)', 'calibri': 'Calibri (the 2007 theme)', 'georgia': 'Georgia (docDefaults)'}


def files():
    out = []
    for d in DEFAULTS:
        out.append((f'fa-{d}', d, None, fa(), f'absent faces by w:family and w:pitch; the default {DEFAULTS[d]}'))
        out.append((f'fp-{d}', d, None, fp(), f'absent faces by w:panose1; the default {DEFAULTS[d]}'))
        out.append((f'fn-{d}', d, None, fn(), f'absent faces by w:altName; the default {DEFAULTS[d]}'))
        out.append((f'fb1-{d}', d, None, fb(1), f"the bench documents' entries; the default {DEFAULTS[d]}"))
        out.append((f'fb2-{d}', d, None, fb(2), f"the same, 214f17788e's Myriad Pro; the default {DEFAULTS[d]}"))
    for p in LM:
        out.append((p + '-lines', 'aptos', None, lm(p), 'single line heights: ' + LM[p][0]))
    out.append(('cs1-szcs', 'aptos', None, cs(), 'half-stated complex-script formatting; docDefaults sz 24, szCs 24'))
    out.append(('cs2-noszcs', 'noszcs', None, cs(), 'the same; docDefaults w:sz 24 alone'))
    out.append(('ce1-marks', 'aptos', None, ce(), "an empty paragraph's mark: slot and size"))
    out.append(('cl1-labels', 'aptos', None, cl(), 'a list label in a bidi paragraph'))
    out.append(('cd1-digits-ar', 'aptos', 'ar-SA', cd(), 'digits; w:themeFontLang w:bidi="ar-SA"'))
    out.append(('cd2-digits-plain', 'aptos', None, cd(), 'digits; w:themeFontLang without w:bidi'))
    out.append(('ca1-arabic-ar', 'aptos', 'ar-SA', ca(), 'Arabic in a face with none; themeFontLang bidi ar-SA'))
    out.append(('ca2-arabic-plain', 'aptos', None, ca(), 'Arabic in a face with none; themeFontLang without bidi'))
    out.append(('zy-cold', 'aptos', None, fy(), 'cloud faces not yet fetched; cold on the first run alone'))
    out.append(('zz-cloud', 'aptos', None, fz(), 'cloud faces; run last'))
    return out


def styles(kind):
    theme = ('<w:rFonts w:asciiTheme="minorHAnsi" w:eastAsiaTheme="minorEastAsia" w:hAnsiTheme="minorHAnsi" '
             'w:cstheme="minorBidi"/>')
    rfonts = '<w:rFonts w:ascii="Georgia" w:hAnsi="Georgia" w:cs="Georgia"/>' if kind == 'georgia' else theme
    szcs = '' if kind == 'noszcs' else '<w:szCs w:val="24"/>'
    return (f'{DECL}<w:styles xmlns:w="{W}"><w:docDefaults><w:rPrDefault><w:rPr>{rfonts}<w:sz w:val="24"/>{szcs}'
            '<w:lang w:val="en-AU" w:eastAsia="en-US" w:bidi="ar-SA"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>'
            '<w:spacing w:after="160" w:line="278" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>'
            '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>'
            '</w:styles>')


def numbering(units):
    """Bullets 1 and 2 (Noto Sans Symbols, Qzxb08) and the list-label probes' numbers"""
    def lvl(fmt, text, rpr):
        return (f'<w:lvl w:ilvl="0"><w:start w:val="1"/><w:numFmt w:val="{fmt}"/><w:lvlText w:val="{text}"/>'
                '<w:lvlJc w:val="left"/><w:pPr><w:ind w:left="720" w:hanging="360"/></w:pPr>'
                + (f'<w:rPr>{rpr}</w:rPr>' if rpr else '') + '</w:lvl>')
    abstracts = {1: lvl('bullet', '●', fonts('Noto Sans Symbols')), 2: lvl('bullet', '●', fonts('Qzxb08'))}
    for a, rpr in CL_LEVELS.items():
        abstracts[a] = lvl('decimal', '%1.', rpr)
    nums = {1: 1, 2: 2}
    for u in units:
        if len(u) > 2:
            nums[u[2][0]] = u[2][1]
    return (f'{DECL}<w:numbering xmlns:w="{W}">'
            + ''.join(f'<w:abstractNum w:abstractNumId="{a}"><w:multiLevelType w:val="hybridMultilevel"/>{x}</w:abstractNum>'
                      for a, x in abstracts.items())
            + ''.join(f'<w:num w:numId="{n}"><w:abstractNumId w:val="{a}"/></w:num>' for n, a in nums.items())
            + '</w:numbering>')


def package(path, name, kind, theme_bidi, units, note):
    entries = [u[1] for u in units if u[1]]
    body = ''.join(u[0] for u in units)
    parts = [('styles', 'wordprocessingml.styles+xml', 'styles.xml', styles(kind)),
             ('settings', 'wordprocessingml.settings+xml', 'settings.xml',
              f'{DECL}<w:settings xmlns:w="{W}"><w:compat><w:compatSetting w:name="compatibilityMode" '
              f'w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat><w:themeFontLang w:val="en-AU"'
              + (f' w:bidi="{theme_bidi}"' if theme_bidi else '') + '/></w:settings>'),
             ('theme', 'theme+xml', 'theme/theme1.xml',
              open(os.path.join(THEMES, 'theme-2007.xml' if kind == 'calibri' else 'theme-2023.xml'), encoding='utf-8').read()),
             ('fontTable', 'wordprocessingml.fontTable+xml', 'fontTable.xml',
              f'{DECL}<w:fonts xmlns:w="{W}">' + font('Arial', family='swiss', pitch='variable', panose=PANOSE['arial'])
              + ''.join(entries) + '</w:fonts>'),
             ('numbering', 'wordprocessingml.numbering+xml', 'numbering.xml', numbering(units))]
    doc = (f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}"><w:body>'
           + para(run(f'#00 {name}: {note}', LABEL_RPR), LABEL_PPR) + body
           + '<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" '
           'w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>')
    with zipfile.ZipFile(path, 'w') as z:
        def entry(n, data):
            i = zipfile.ZipInfo(n, (2026, 12, 14, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data.encode('utf-8'))
        entry('[Content_Types].xml', DECL + '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
              '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
              '<Default Extension="xml" ContentType="application/xml"/>'
              f'<Override PartName="/word/document.xml" ContentType="{CT}wordprocessingml.document.main+xml"/>'
              + ''.join(f'<Override PartName="/word/{f}" ContentType="{CT}{ct}"/>' for _, ct, f, _ in parts) + '</Types>')
        entry('_rels/.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
              f'<Relationship Id="rId1" Type="{REL}officeDocument" Target="word/document.xml"/></Relationships>')
        entry('word/document.xml', doc)
        entry('word/_rels/document.xml.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/'
              '2006/relationships">' + ''.join(f'<Relationship Id="rId{k}" Type="{REL}{rel}" Target="{f}"/>'
                                               for k, (rel, _, f, _) in enumerate(parts, 1)) + '</Relationships>')
        for _, _, f, data in parts:
            entry('word/' + f, data)


def build(staging):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order_, manifest = [], [], ['set\tfile\tnote\n']
    for name, kind, bidi, units, note in files():
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, name, kind, bidi, units, note)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order_.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{note}\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order_)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order_), 'files')


def flat(out):
    os.makedirs(out, exist_ok=True)
    fs = files()
    for name, kind, bidi, units, note in fs:
        package(os.path.join(out, name + '.docx'), name, kind, bidi, units, note)
    print(len(fs), 'files in', out)


# ---- reading

def pdf_lines(pdf):
    """Every text line: (page, baseline, [span]); a span is [face, size, text, x0, x1], faces without a subset tag"""
    st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, text=True).stdout
    rows = {}
    page, face, fsize = 0, '', 0.0
    for m in re.finditer(r'<page |<font name="([^"]*)" size="([^"]*)"|<char ([^>]*)/>', st):
        if m.group(0).startswith('<page'):
            page += 1
        elif m.group(1) is not None:
            face, fsize = re.sub(r'^[A-Z]{6}\+', '', m.group(1)), float(m.group(2))
        else:
            a = dict(re.findall(r'(\w+)="([^"]*)"', m.group(3)))
            c = (a.get('c', '').replace('&quot;', '"').replace('&amp;', '&').replace('&lt;', '<').replace('&gt;', '>')
                 .replace('&apos;', "'"))
            c = re.sub(r'&#x([0-9a-fA-F]+);', lambda h: chr(int(h.group(1), 16)), c)
            q = [float(v) for v in a['quad'].split()]
            y = float(a['y'])
            key = next((k for k in rows if k[0] == page and abs(k[1] - y) < 1.0), None)
            if key is None:
                key = (page, y)
                rows[key] = []
            rows[key].append((min(q[0::2]), max(q[0::2]), face, fsize, c))
    out = []
    for (page, y), chars in sorted(rows.items()):
        chars.sort()
        spans = []
        for x0, x1, f, s, c in chars:
            if spans and spans[-1][0] == f and abs(spans[-1][1] - s) < 0.01:
                spans[-1][2] += c
                spans[-1][4] = max(spans[-1][4], x1)
            else:
                spans.append([f, s, c, x0, x1])
        out.append((page, y, spans))
    return out


def probes(pdf):
    """{id: dict(note, faces, x0, x1, pitch, height, lines, text)} in the document's order"""
    out, cur = {}, None
    for page, y, spans in pdf_lines(pdf):
        text = ''.join(s[2] for s in spans).strip()
        ink = [s for s in spans if s[2].strip()]         # Word for Mac writes the mark as a space of its own
        small = bool(ink) and all(abs(s[1] - 8) < 0.6 for s in ink)
        m = re.match(r'#(\w[\w.]*) (.*)', text) if small else None
        if m:
            cur = dict(note=m.group(2), page=page, y=y, lines=[], height=None)
            out[m.group(1)] = cur
        elif small and text.startswith('#/'):
            if cur is not None and cur['page'] == page:
                cur['height'] = y - cur['y'] - 10.0
            cur = None
        elif cur is not None:
            cur['lines'].append((page, y, spans))
    for p in out.values():
        ls = p['lines']
        ink = [[s for s in spans if s[2].strip()] for _, _, spans in ls]
        faces = []
        for spans in ink:
            for s in spans:
                tag = f'{s[0]}@{s[1]:g}'
                if tag not in faces:
                    faces.append(tag)
        p['faces'] = ' + '.join(faces)
        p['x0'] = min((s[3] for s in ink[0]), default=None) if ink else None
        p['x1'] = max((s[4] for s in ink[0]), default=None) if ink else None
        steps = sorted(b[1] - a[1] for a, b in zip(ls, ls[1:]) if a[0] == b[0])
        p['pitch'] = steps[len(steps) // 2] if steps else None
        p['text'] = ''.join(s[2] for s in ls[0][2]).strip() if ls else ''
    return out


def num(v, fmt='{:.2f}'):
    return '' if v is None else fmt.format(v)


def digits(text):
    d = [c for c in text if c.isdigit()]
    return ('U+' + '/'.join(sorted({f'{ord(c) & 0xFFF0:04X}' for c in d}))) if d else ''


def pdfs(pdf_dir, names):
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if not names or any(f.startswith(n) for n in names):
            yield f


def read(pdf_dir, names):
    for f in pdfs(pdf_dir, names):
        print(f'== {f}')
        for pid, p in probes(os.path.join(pdf_dir, f)).items():
            if pid == '00':
                continue
            print(f'   {pid:8s} {p["faces"]:44s} x {num(p["x0"], "{:6.1f}")}-{num(p["x1"], "{:6.1f}")} pitch '
                  f'{num(p["pitch"]):>6s} height {num(p["height"]):>7s} {digits(p["text"]):7s} | {p["note"]}')


def compare(word_dir, ours_dir, names):
    print('file\tprobe\tnote\tword faces\tword width\tword pitch\tword height\tword digits\t'
          'docx4j faces\tdocx4j width\tdocx4j pitch\tdocx4j height\tdocx4j digits')
    for f in pdfs(word_dir, names):
        w = probes(os.path.join(word_dir, f))
        o = probes(os.path.join(ours_dir, f)) if os.path.exists(os.path.join(ours_dir, f)) else {}
        for pid, p in w.items():
            if pid == '00':
                continue
            def cells(q):
                if q is None:
                    return ['', '', '', '', '']
                width = None if q['x0'] is None else q['x1'] - q['x0']
                return [q['faces'], num(width, '{:.1f}'), num(q['pitch']), num(q['height']), digits(q['text'])]
            print('\t'.join([f[:-4], pid, p['note']] + cells(p) + cells(o.get(pid))))


# ---- font tables (the standard library alone)

def face_tables(data, off):
    n = struct.unpack('>H', data[off + 4:off + 6])[0]
    t = {}
    for k in range(n):
        tag, _, o, ln = struct.unpack('>4sIII', data[off + 12 + 16 * k:off + 28 + 16 * k])
        t[tag.decode('latin-1')] = (o, ln)
    row = {}
    if 'head' in t:
        row['upm'] = struct.unpack('>H', data[t['head'][0] + 18:t['head'][0] + 20])[0]
    if 'hhea' in t:
        row['hhea'] = struct.unpack('>hhh', data[t['hhea'][0] + 4:t['hhea'][0] + 10])
    if 'OS/2' in t and t['OS/2'][1] >= 78:
        o = t['OS/2'][0]
        row['fs'] = struct.unpack('>H', data[o + 62:o + 64])[0]
        row['typo'] = struct.unpack('>hhh', data[o + 68:o + 74])
        row['win'] = struct.unpack('>HH', data[o + 74:o + 78])
        row['panose'] = data[o + 32:o + 42].hex().upper()
    names = {}
    if 'name' in t:
        o = t['name'][0]
        count, strings = struct.unpack('>HH', data[o + 2:o + 6])
        for k in range(count):
            pl, enc, lang, nid, ln, so = struct.unpack('>HHHHHH', data[o + 6 + 12 * k:o + 18 + 12 * k])
            if nid in (1, 2, 4, 6, 16) and (nid, pl) not in names:
                raw = data[o + strings + so:o + strings + so + ln]
                if pl == 3 and lang != 0x409:
                    continue
                names[(nid, pl)] = raw.decode('utf-16-be' if pl in (0, 3) else 'mac-roman', 'replace')
    def name(nid):
        return names.get((nid, 3)) or names.get((nid, 1)) or names.get((nid, 0)) or ''
    row.update(ps=name(6), family=name(16) or name(1), sub=name(2))
    return row


def tables(dirs):
    print('file\tface\tpostscript\tfamily\tsubfamily\tunitsPerEm\thhea asc\thhea desc\thhea gap\ttypo asc\ttypo desc\t'
          'typo gap\twin asc\twin desc\tUSE_TYPO_METRICS\tpanose\thhea asc+desc\thhea +gap\ttypo +gap\twin')
    for d in dirs:
        for root, _, fs in os.walk(d):
            for f in sorted(fs):
                if not f.lower().endswith(('.ttf', '.ttc', '.otf', '.otc')):
                    continue
                try:
                    data = open(os.path.join(root, f), 'rb').read()
                    offs = ([0] if data[:4] != b'ttcf'
                            else list(struct.unpack('>%dI' % struct.unpack('>I', data[8:12])[0],
                                                    data[12:12 + 4 * struct.unpack('>I', data[8:12])[0]])))
                    for k, off in enumerate(offs):
                        r = face_tables(data, off)
                        if 'upm' not in r or 'hhea' not in r:
                            continue
                        u, h = float(r['upm']), r['hhea']
                        ty, wn = r.get('typo'), r.get('win')
                        print('\t'.join(str(x) for x in [
                            os.path.join(root, f), k, r['ps'], r['family'], r['sub'], r['upm'], h[0], h[1], h[2],
                            *(ty or ('', '', '')), *(wn or ('', '')), (r['fs'] >> 7) & 1 if 'fs' in r else '',
                            r.get('panose', ''), f'{(h[0] - h[1]) / u:.4f}', f'{(h[0] - h[1] + h[2]) / u:.4f}',
                            f'{(ty[0] - ty[1] + ty[2]) / u:.4f}' if ty else '', f'{(wn[0] + wn[1]) / u:.4f}' if wn else '']))
                except Exception as e:                      # a font file this reader cannot read: say so, go on
                    print(f'{os.path.join(root, f)}\t?\t{type(e).__name__}', file=sys.stderr)


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    elif sys.argv[1] == '--compare':
        compare(sys.argv[2], sys.argv[3], sys.argv[4:])
    elif sys.argv[1] == '--flat':
        flat(sys.argv[2])
    elif sys.argv[1] == '--tables':
        tables(sys.argv[2:])
    else:
        build(sys.argv[1])
