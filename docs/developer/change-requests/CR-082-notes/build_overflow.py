# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes for Word's rule on an inline drawing that runs past the page's foot (Jason 2026-11-17, after CR-082 phase 1's
sa20-rotation, findings §5). Each file: one page 544pt high (body 472pt, margins 36pt), a label line exactly 12pt,
then a paragraph holding one inline picture (single spacing, no space before or after unless said), then a line AFTER.
The picture's effect extent comes from a real outer shadow (no blur), which Word works out itself; the stored
wp:effectExtent is given as Word would compute it (the shadow's distance on its side).

usage: build_overflow.py OUTDIR"""
import base64, os, struct, sys, zipfile, zlib

def png(w, h, rgb):
    raw = b''.join(b'\x00' + bytes(rgb) * w for _ in range(h))
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + \
        chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b'')

EMU = 12700
W_NS = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'

def run(text):
    return f'<w:r><w:t xml:space="preserve">{text}</w:t></w:r>'

def label(text):
    return f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/></w:pPr>{run(text)}</w:p>'

def picture(w_pt, h_pt, shadow=None, before=0, text_before=''):
    """shadow: (side, pt) with side 't' (up) or 'b' (down)"""
    cx, cy = int(w_pt * EMU), int(h_pt * EMU)
    t = b = 0
    eff = '<a:effectLst/>'
    if shadow:
        side, d = shadow
        dist = int(d * EMU)
        direction = 16200000 if side == 't' else 5400000
        eff = (f'<a:effectLst><a:outerShdw dist="{dist}" dir="{direction}" algn="ctr" rotWithShape="0">'
               f'<a:srgbClr val="000000"><a:alpha val="50000"/></a:srgbClr></a:outerShdw></a:effectLst>')
        if side == 't':
            t = dist
        else:
            b = dist
    drawing = (f'<w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="{cx}" cy="{cy}"/>'
               f'<wp:effectExtent l="0" t="{t}" r="0" b="{b}"/><wp:docPr id="1" name="Picture 1"/>'
               f'<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr>'
               f'<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">'
               f'<pic:pic><pic:nvPicPr><pic:cNvPr id="1" name="p.png"/><pic:cNvPicPr/></pic:nvPicPr>'
               f'<pic:blipFill><a:blip r:embed="rIdImg"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>'
               f'<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>'
               f'{eff}</pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing>')
    pre = run(text_before) if text_before else ''
    return (f'<w:p><w:pPr><w:spacing w:before="{before * 20}" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>'
            f'{pre}<w:r>{drawing}</w:r></w:p>')

PROBES = [
    ('io01-fits', 'a 440pt picture, no effect: 12 + 440 = 452 of 472, fits', [picture(300, 440)], True),
    ('io02-top-shadow-30', 'a 440pt picture, shadow 30pt up: the extent fits (452), with its effect not (482)', [picture(300, 440, ('t', 30))], True),
    ('io03-bottom-shadow-30', 'a 440pt picture, shadow 30pt down: the extent fits (452), with its effect not (482)', [picture(300, 440, ('b', 30))], True),
    ('io04-extent-too-tall', 'a 470pt picture, no effect: the extent itself does not fit (482)', [picture(300, 470)], True),
    ('io05-first-line', 'no label: a 470pt picture first on its page, then AFTER', [picture(300, 470)], False),
    ('io06-top-shadow-then-text', 'as io02, then two lines of text', [picture(300, 440, ('t', 30)), label('AFTER one.'), label('AFTER two.')], True),
    ('io07-space-before', 'as io02, with 20pt before the picture paragraph (12 + 20 + 440 = 472 exactly; with its effect 502)', [picture(300, 440, ('t', 30), before=20)], True),
    ('io08-top-shadow-60', 'a 430pt picture, shadow 60pt up: the extent fits (442), with its effect not (502)', [picture(300, 430, ('t', 60))], True),
    ('io09-text-beside', 'as io02, with text before the picture on its line', [picture(300, 440, ('t', 30), text_before='Beside ')], True),
]

CT = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
      '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
      '<Default Extension="xml" ContentType="application/xml"/><Default Extension="png" ContentType="image/png"/>'
      '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>'
      '<Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>'
      '</Types>')
RELS = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
DOC_RELS = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
            '<Relationship Id="rIdImg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/p.png"/>'
            '<Relationship Id="rIdSet" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>'
            '</Relationships>')
SETTINGS = (f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:settings xmlns:w="{W_NS}">'
            '<w:compat><w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>')

def document(name, note, blocks, with_label):
    body = (label(f'{name}: {note}') if with_label else '') + ''.join(blocks) + label('AFTER the picture.')
    return (f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="{W_NS}"'
            ' xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"'
            ' xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"'
            ' xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"'
            ' xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">'
            f'<w:body>{body}<w:sectPr><w:pgSz w:w="10880" w:h="10880"/>'
            '<w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720" w:header="360" w:footer="360" w:gutter="0"/>'
            '</w:sectPr></w:body></w:document>')

def main(out):
    os.makedirs(out, exist_ok=True)
    img = png(60, 88, (0x1F, 0x4E, 0x79))
    for name, note, blocks, with_label in PROBES:
        path = os.path.join(out, name + '.docx')
        with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
            z.writestr('[Content_Types].xml', CT)
            z.writestr('_rels/.rels', RELS)
            z.writestr('word/_rels/document.xml.rels', DOC_RELS)
            z.writestr('word/document.xml', document(name, note, blocks, with_label))
            z.writestr('word/settings.xml', SETTINGS)
            z.writestr('word/media/p.png', img)
        print(path)

if __name__ == '__main__':
    main(sys.argv[1])
