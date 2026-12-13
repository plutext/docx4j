# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Word's run and paragraph defaults where a package has no styles part, or a styles part with no w:docDefaults: the
round word-defaults (docx4j CR-083 phase 7 findings section 5.3; Jason, 2026-11-15: "identify Word's defaults with no
styles part, or no w:docDefaults").

Found by phase 7: the probes' labels, which carry no font or size, are Aptos 12 in Word's PDF where docx4j draws them
in Aptos 11 (no styles part) or Times New Roman 10 (a styles part with styles but no w:docDefaults). This round asks
what Word takes in each case, and from where (the theme, the compatibility mode, its own template), varying:
  - the styles part: none; styles with no w:docDefaults (a character style alone, as cr083-phase5's wb82); an empty
    w:styles; an empty w:docDefaults; empty rPrDefault and pPrDefault; a Normal style with nothing in it; two controls,
    the defaults Word 365 writes and the standard's (Times New Roman 10, no spacing);
  - the theme: Office 2023 (minor font Aptos), Office 2013 (Calibri), none;
  - the settings: compatibility mode 15, mode 12, no settings part.

Every file is one A4 page, margins 72 pt, of paragraphs with no properties of their own: a short one, a long one that
wraps to several lines (the line pitch), one after it (the spacing after), an empty one and one after it (an empty
paragraph's height), a one-row table of two cells (a cell's paragraph), and a reference line in Courier New 10 pt
with no spacing (to check the reading). Read each in Word's PDF (face, size, baselines) and in Word's re-save (the
w:docDefaults and Normal style Word writes for what it assumed).

usage: word_defaults_probes.py <staging dir> [word-defaults|word-defaults-modes]   (writes <staging>/word-defaults/<file>/ with job.json, the .sha256,
       the order, and word-defaults.tsv beside this script's probes)"""
import hashlib, json, os, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.normpath(os.path.join(HERE, '..', '..'))
THEMES = os.path.join(REPO, 'docx4j-core', 'src', 'main', 'resources', 'org', 'docx4j', 'openpackaging', 'parts',
                      'WordprocessingML')
SET = 'word-defaults'
W = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'
R = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships'
REL = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships/'
DECL = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
CT_MAIN = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml'
CT_STYLES = 'application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml'
CT_SETTINGS = 'application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml'
CT_THEME = 'application/vnd.openxmlformats-officedocument.theme+xml'

SECT = ('<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" '
        'w:left="1440" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr>')

LONG = ('The quick brown fox jumps over the lazy dog, and the lazy dog lets it, so that this paragraph runs on well past '
        'the end of its first line and onto a second and a third, which give the pitch of its lines as Word sets them '
        'when nothing says what the font, its size or the spacing between the lines should be.')


def p(text='', ppr='', rpr=''):
    run = f'<w:r>{f"<w:rPr>{rpr}</w:rPr>" if rpr else ""}<w:t xml:space="preserve">{text}</w:t></w:r>' if text else ''
    return f'<w:p>{f"<w:pPr>{ppr}</w:pPr>" if ppr else ""}{run}</w:p>'


def body(pid, note):
    cell = ('<w:tc><w:tcPr><w:tcW w:w="4513" w:type="dxa"/></w:tcPr>' + p('{} cell') + '</w:tc>')
    table = ('<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/><w:tblBorders>'
             + ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="000000"/>'
                       for e in ('top', 'left', 'bottom', 'right', 'insideH', 'insideV'))
             + '</w:tblBorders></w:tblPr><w:tblGrid><w:gridCol w:w="4513"/><w:gridCol w:w="4513"/></w:tblGrid>'
             + '<w:tr>' + cell.format('First') + cell.format('Second') + '</w:tr></w:tbl>')
    ref = ('<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/>',
           '<w:rFonts w:ascii="Courier New" w:hAnsi="Courier New" w:cs="Courier New"/><w:sz w:val="20"/>'
           '<w:szCs w:val="20"/>')
    return (p(f'{pid}: {note}') + p('A short paragraph.') + p(LONG) + p('The paragraph after the long one.')
            + p() + p('The paragraph after an empty one.') + table + p('The paragraph after the table.')
            + p('Reference: Courier New 10 pt, no spacing.', *ref) + p('The last paragraph.'))


def styles(kind):
    """The styles part for a kind, or None for no styles part"""
    head = f'{DECL}<w:styles xmlns:w="{W}">'
    char = ('<w:style w:type="character" w:customStyle="1" w:styleId="Marked"><w:name w:val="Marked"/>'
            '<w:rPr><w:i/></w:rPr></w:style>')
    if kind == 'none':
        return None
    if kind == 'no-docdefaults':
        return head + char + '</w:styles>'
    if kind == 'empty':
        return head + '</w:styles>'
    if kind == 'empty-docdefaults':
        return head + '<w:docDefaults/>' + char + '</w:styles>'
    if kind == 'empty-rpr-ppr':
        return (head + '<w:docDefaults><w:rPrDefault><w:rPr/></w:rPrDefault><w:pPrDefault><w:pPr/></w:pPrDefault>'
                '</w:docDefaults>' + char + '</w:styles>')
    if kind == 'bare-normal':
        return (head + '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>'
                + char + '</w:styles>')
    if kind == 'word365':
        # as Word 365 (2608) writes a new document's defaults and Normal style
        return (head + '<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:asciiTheme="minorHAnsi" w:eastAsiaTheme="minorEastAsia" '
                'w:hAnsiTheme="minorHAnsi" w:cstheme="minorBidi"/><w:kern w:val="2"/><w:sz w:val="24"/><w:szCs w:val="24"/>'
                '<w:lang w:val="en-AU" w:eastAsia="en-US" w:bidi="ar-SA"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>'
                '<w:spacing w:after="160" w:line="278" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>'
                '<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>'
                + char + '</w:styles>')
    if kind == 'standard':
        # the standard's defaults stated: Times New Roman 10 pt, single, no spacing
        return (head + '<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" '
                'w:cs="Times New Roman"/><w:sz w:val="20"/><w:szCs w:val="20"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>'
                '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>'
                + char + '</w:styles>')
    raise ValueError(kind)


def settings(mode):
    if mode is None:
        return None
    return (f'{DECL}<w:settings xmlns:w="{W}"><w:compat><w:compatSetting w:name="compatibilityMode" '
            f'w:uri="http://schemas.microsoft.com/office/word" w:val="{mode}"/></w:compat></w:settings>')


THEME_FILE = {'2023': 'theme-2023.xml', '2013': 'theme-2013.xml', None: None}

# (file, styles kind, theme, compatibility mode, note)
FILES = [
    ('wdd01-nostyles', 'none', '2023', 15, 'no styles part; the 2023 theme (Aptos); mode 15'),
    ('wdd02-nostyles-2013', 'none', '2013', 15, 'no styles part; the 2013 theme (Calibri); mode 15'),
    ('wdd03-nostyles-notheme', 'none', None, 15, 'no styles part; no theme part; mode 15'),
    ('wdd04-nostyles-mode12', 'none', '2023', 12, 'no styles part; the 2023 theme; mode 12'),
    ('wdd05-nostyles-nosettings', 'none', '2023', None, 'no styles part; the 2023 theme; no settings part'),
    ('wdd06-document-only', 'none', None, None, 'no styles, theme or settings part: the document alone'),
    ('wdd07-nodefaults', 'no-docdefaults', '2023', 15, 'styles with no w:docDefaults (a character style alone, as wb82); the 2023 theme; mode 15'),
    ('wdd08-nodefaults-2013', 'no-docdefaults', '2013', 15, 'styles with no w:docDefaults; the 2013 theme; mode 15'),
    ('wdd09-nodefaults-notheme', 'no-docdefaults', None, 15, 'styles with no w:docDefaults; no theme part; mode 15'),
    ('wdd10-nodefaults-mode12', 'no-docdefaults', '2023', 12, 'styles with no w:docDefaults; the 2023 theme; mode 12'),
    ('wdd11-empty-styles', 'empty', '2023', 15, 'an empty w:styles; the 2023 theme; mode 15'),
    ('wdd12-empty-docdefaults', 'empty-docdefaults', '2023', 15, 'an empty w:docDefaults; the 2023 theme; mode 15'),
    ('wdd13-empty-rpr-ppr', 'empty-rpr-ppr', '2023', 15, 'w:docDefaults with an empty w:rPr and w:pPr; the 2023 theme; mode 15'),
    ('wdd14-bare-normal', 'bare-normal', '2023', 15, 'a Normal style with nothing in it, no w:docDefaults; the 2023 theme; mode 15'),
    ('wdd15-word365', 'word365', '2023', 15, "control: the defaults Word 365 writes (minor theme font, 12 pt, after 8 pt, 1.16 lines)"),
    ('wdd16-standard', 'standard', '2023', 15, "control: the standard's defaults stated (Times New Roman 10 pt, single, no spacing)"),
]


def package(path, pid, kind, theme, mode, note):
    st, se, th = styles(kind), settings(mode), THEME_FILE[theme]
    doc = (f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}"><w:body>{body(pid, note)}{SECT}</w:body></w:document>')
    rels, over = [], [f'<Override PartName="/word/document.xml" ContentType="{CT_MAIN}"/>']
    if st is not None:
        rels.append(f'<Relationship Id="rId1" Type="{REL}styles" Target="styles.xml"/>')
        over.append(f'<Override PartName="/word/styles.xml" ContentType="{CT_STYLES}"/>')
    if se is not None:
        rels.append(f'<Relationship Id="rId2" Type="{REL}settings" Target="settings.xml"/>')
        over.append(f'<Override PartName="/word/settings.xml" ContentType="{CT_SETTINGS}"/>')
    if th is not None:
        rels.append(f'<Relationship Id="rId3" Type="{REL}theme" Target="theme/theme1.xml"/>')
        over.append(f'<Override PartName="/word/theme/theme1.xml" ContentType="{CT_THEME}"/>')
    ct = ('<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
          '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
          '<Default Extension="xml" ContentType="application/xml"/>' + ''.join(over) + '</Types>')
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 11, 15, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data.encode('utf-8'))
        entry('[Content_Types].xml', DECL + ct)
        entry('_rels/.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
              f'<Relationship Id="rId1" Type="{REL}officeDocument" Target="word/document.xml"/></Relationships>')
        entry('word/document.xml', doc)
        entry('word/_rels/document.xml.rels', DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/'
              '2006/relationships">' + ''.join(rels) + '</Relationships>')
        if st is not None:
            entry('word/styles.xml', st)
        if se is not None:
            entry('word/settings.xml', se)
        if th is not None:
            entry('word/theme/theme1.xml', open(os.path.join(THEMES, th), encoding='utf-8').read())


# The compatibility-mode follow-up (2026-12-13, docx4j CR-085; Jason: "set up the 4 small probes"): word-defaults
# varied the mode only under the 2023 theme, and "no theme part" only at mode 15 and with no settings part. These
# ask whether a Word 2003/2007/2010 document with no theme part (modes 11, 12, 14) still takes Aptos, and the 2013
# theme at mode 12; wdd21 repeats wdd03's form as the same round's control.
MODE_FILES = [
    ('wdd17-nostyles-notheme-mode11', 'none', None, 11, 'no styles part; no theme part; mode 11'),
    ('wdd18-nostyles-notheme-mode12', 'none', None, 12, 'no styles part; no theme part; mode 12'),
    ('wdd19-nostyles-notheme-mode14', 'none', None, 14, 'no styles part; no theme part; mode 14'),
    ('wdd20-nostyles-2013-mode12', 'none', '2013', 12, 'no styles part; the 2013 theme (Calibri); mode 12'),
    ('wdd21-nostyles-notheme-mode15', 'none', None, 15, "control: wdd03's form (no styles, no theme, mode 15)"),
]
SETS = {'word-defaults': FILES, 'word-defaults-modes': MODE_FILES}


def main(staging, set_name=SET):
    files = SETS[set_name]
    sums, order = [], []
    manifest = ['set\tfile\tprobe\tstyles\ttheme\tmode\tnote\n']
    for name, kind, theme, mode, note in files:
        pid = name.split('-')[0]
        d = os.path.join(staging, set_name, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        package(f, pid, kind, theme, mode, note)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {set_name}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{set_name}\t{name}\t{pid}\t{kind}\t{theme or "none"}\t{mode or "none"}\t{note}\n')
    open(os.path.join(staging, set_name + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, set_name + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, set_name + '.tsv'), 'w', newline='').writelines(manifest)
    print(set_name, len(order), 'files')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else SET)
