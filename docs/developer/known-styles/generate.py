#!/usr/bin/env python3
"""Generate docx4j-core's KnownStyles.xml, styles.xml and KnownNumbering.xml from Word's save of CR-103's round ks4.

CR-103 (docs/developer/change-requests/CR-103-known-styles-as-word-365-writes-them.md): round ks4 gave Word 365 a docx4j
createPackage() document, its styles part cut to Normal, Default Paragraph Font, Normal Table and No List, with Word
365's own latentStyles and document defaults (docx4j's language kept). Office JS read getStyles(), which makes Word
write every one of its built-in styles, and Word saved the document. That save's styles part and numbering part are
the source of all three files: nothing is spliced or edited by hand. The save itself is not kept in the repository.

  python3 generate.py <ks4-base.word.docx> <output folder>

writes, into the output folder (docx4j-core/src/main/resources/org/docx4j/openpackaging/parts/WordprocessingML/):
- KnownStyles.xml: Word's styles part whole (docDefaults, latentStyles, its 413 styles);
- styles.xml: the same root, docDefaults and latentStyles, with the styles docx4j's default styles part has had since
  3.0 (CR-103 D1) plus No List (D5), in Word's order;
- KnownNumbering.xml: Word's numbering part whole, the 13 list definitions its list styles bring (D3).

Each is Word's XML as Word wrote it, with the styles' w:rsid elements removed, indented one element a line (Word writes
each part on one line), with LF line ends.
"""
import re
import sys
import zipfile

# The default styles part's styles: the 22 of docx4j's styles.xml up to 17.3.9 (CR-103 D1), and No List (D5). That
# file also held 9 more in XML comments (Block Text, Footer, the footnote and endnote styles), never loaded: they stay
# out, and activateStyle adds them from KnownStyles.xml when a document uses them.
DEFAULT_STYLES = [
    'Normal', 'DefaultParagraphFont', 'TableNormal', 'NoList',
    'Heading1', 'Heading2', 'Heading3', 'Heading4',
    'Heading1Char', 'Heading2Char', 'Heading3Char', 'Heading4Char',
    'Title', 'TitleChar', 'Subtitle', 'SubtitleChar',
    'Header', 'HeaderChar', 'NormalIndent', 'Emphasis', 'Hyperlink', 'TableGrid', 'Caption',
]

DECL = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
TAG = re.compile(r'<[^>]+>')
STYLE = re.compile(r'<w:style [^>]*w:styleId="([^"]+)"[^>]*>.*?</w:style>', re.S)


def body(xml):
    """The part's XML after its declaration, checked to hold no text: only elements."""
    assert xml.startswith(DECL), xml[:80]
    rest = xml[len(DECL):].strip()
    assert not TAG.sub('', rest).strip(), 'text content'
    return rest


def indent(rest):
    """One element a line, indented two spaces a level."""
    out, depth = [DECL], 0
    for tag in TAG.findall(rest):
        if tag.startswith('</'):
            depth -= 1
            out.append('  ' * depth + tag)
        elif tag.endswith('/>'):
            out.append('  ' * depth + tag)
        else:
            out.append('  ' * depth + tag)
            depth += 1
    assert depth == 0
    return '\n'.join(out) + '\n'


def write(path, text):
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)


def main(save, folder):
    with zipfile.ZipFile(save) as z:
        styles = body(z.read('word/styles.xml').decode('utf-8'))
        numbering = body(z.read('word/numbering.xml').decode('utf-8'))

    styles = re.sub(r'<w:rsid w:val="[0-9A-F]{8}"/>', '', styles)
    assert '<w:rsid' not in styles
    ids = [m.group(1) for m in STYLE.finditer(styles)]
    assert len(ids) == 413 and len(set(ids)) == 413, len(ids)

    # The list styles' numIds are the numbering part's nums, each of an abstractNum naming the style
    nums = dict(re.findall(r'<w:num w:numId="(\d+)"[^>]*><w:abstractNumId w:val="(\d+)"/>', numbering))
    assert len(nums) == 13
    abstract = {m.group(1): m.group(0) for m in re.finditer(r'<w:abstractNum [^>]*w:abstractNumId="(\d+)".*?</w:abstractNum>', numbering, re.S)}
    for m in STYLE.finditer(styles):
        n = re.search(r'<w:numId w:val="(\d+)"/>', m.group(0))
        if n:
            a = abstract[nums[n.group(1)]]
            assert ('w:val="%s"' % m.group(1)) in a, (m.group(1), n.group(1))

    write(folder + '/KnownStyles.xml', indent(styles))

    head = styles[:styles.index('<w:style ')]
    tail = styles[styles.rindex('</w:style>') + len('</w:style>'):]
    assert tail == '</w:styles>', tail
    kept = [m.group(0) for m in STYLE.finditer(styles) if m.group(1) in DEFAULT_STYLES]
    assert len(kept) == len(DEFAULT_STYLES), sorted(set(DEFAULT_STYLES) - set(ids))
    write(folder + '/styles.xml', indent(head + ''.join(kept) + tail))

    write(folder + '/KnownNumbering.xml', indent(numbering))


if __name__ == '__main__':
    main(*sys.argv[1:3])
