# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""Probes, round 3 (Jason 2026-11-17: "(1) does Word do the same thing with rotated Word Art? and (2) what happens with
diagrams at the top of a page, rotated so that some of their content is above the page (or its margin, or intrudes on
the header)?").

WordArt (wa01..wa05): a WordArt text box (wps:wsp, a:prstTxWarp textPlain, no autofit, so its box is its extent) 432 x
72pt turned 30 degrees, which overhangs 103.2pt above and below; inline after a 12pt label on a page whose body (285pt)
holds the turned box alone (278.4pt) but not label and box; stated wp:effectExtent 0 or as the overhang; one not turned
with a made-up 40pt stated (body 110pt); anchored top-and-bottom, turned, stated 0 and stated, with text after it.

Top of the page (tp01..tp08): a drawing FIRST on its page, turned so that it overhangs above its extent, stated 0; with
a header holding a line of text (header 18pt from the edge), and with a top margin of 10pt (smaller than the overhang):
a picture (300 x 200pt turned 30 degrees, overhang 61.6pt), sa20's diagram (custAng 30, overhang 66pt; Word's own
save's parts), the WordArt (overhang 103.2pt); and the picture with its overhang stated, margin 10pt.

usage: build_top.py SA20_WORD_DOCX OUTDIR"""
import math, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_overflow as b1
import build_overflow2 as b2

EMU = 12700
W_NS = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main'
NS = (' xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"'
      ' xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"'
      ' xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"'
      ' xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"'
      ' xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"'
      ' xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"')

def turned(w, h, deg):
    a = math.radians(deg)
    return max(0.0, (w * math.cos(a) + h * math.sin(a) - w) / 2), max(0.0, (w * math.sin(a) + h * math.cos(a) - h) / 2)

WA_W, WA_H, WA_ROT = 432, 72, 30

def wordart_wsp(rot=WA_ROT):
    cx, cy = WA_W * EMU, WA_H * EMU
    rot_attr = f' rot="{rot * 60000}"' if rot else ''
    return (f'<a:graphic><a:graphicData uri="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"><wps:wsp>'
            f'<wps:cNvSpPr txBox="1"/><wps:spPr><a:xfrm{rot_attr}><a:off x="0" y="0"/><a:ext cx="{cx}" cy="{cy}"/></a:xfrm>'
            f'<a:prstGeom prst="rect"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></wps:spPr>'
            f'<wps:txbx><w:txbxContent><w:p><w:pPr><w:jc w:val="center"/></w:pPr><w:r><w:rPr><w:color w:val="1F4E79"/>'
            f'<w:sz w:val="72"/><w:szCs w:val="72"/></w:rPr><w:t>WORDART</w:t></w:r></w:p></w:txbxContent></wps:txbx>'
            f'<wps:bodyPr rot="0" vert="horz" wrap="square" lIns="91440" tIns="45720" rIns="91440" bIns="45720" anchor="ctr">'
            f'<a:prstTxWarp prst="textPlain"><a:avLst/></a:prstTxWarp><a:noAutofit/></wps:bodyPr></wps:wsp></a:graphicData></a:graphic>')

def stated_turned(rot=WA_ROT):
    lr, tb = turned(WA_W, WA_H, rot)
    return (lr, tb, lr, tb)

def eff(st):
    l, t, r, b = st
    return f'<wp:effectExtent l="{int(round(l * EMU))}" t="{int(round(t * EMU))}" r="{int(round(r * EMU))}" b="{int(round(b * EMU))}"/>'

def wordart_inline(stated, rot=WA_ROT):
    return (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr><w:r><w:drawing>'
            f'<wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="{WA_W * EMU}" cy="{WA_H * EMU}"/>{eff(stated)}'
            f'<wp:docPr id="2" name="WordArt 1"/><wp:cNvGraphicFramePr/>{wordart_wsp(rot)}</wp:inline></w:drawing></w:r></w:p>')

def wordart_anchor(stated, rot=WA_ROT):
    return (f'<w:p><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="exact"/></w:pPr><w:r><w:drawing>'
            f'<wp:anchor distT="0" distB="0" distL="0" distR="0" simplePos="0" relativeHeight="251659264" behindDoc="0"'
            f' locked="0" layoutInCell="1" allowOverlap="1"><wp:simplePos x="0" y="0"/>'
            f'<wp:positionH relativeFrom="column"><wp:posOffset>0</wp:posOffset></wp:positionH>'
            f'<wp:positionV relativeFrom="paragraph"><wp:posOffset>0</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{WA_W * EMU}" cy="{WA_H * EMU}"/>{eff(stated)}<wp:wrapTopAndBottom/>'
            f'<wp:docPr id="2" name="WordArt 1"/><wp:cNvGraphicFramePr/>{wordart_wsp(rot)}</wp:anchor></w:drawing></w:r>'
            f'<w:r><w:t>Anchored here.</w:t></w:r></w:p>')

HDR = (f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:hdr{NS}><w:p><w:pPr><w:spacing w:before="0" w:after="0"'
       f' w:line="240" w:lineRule="exact"/></w:pPr><w:r><w:t>HEADER TEXT, ITS LINE 18 TO 30PT FROM THE PAGE TOP</w:t></w:r></w:p></w:hdr>')

def sect(page_h, top=36, header=False, page_w=544):
    ref = '<w:headerReference w:type="default" r:id="rIdHdr"/>' if header else ''
    hdist = 18 if top >= 30 else 4
    return (f'<w:sectPr>{ref}<w:pgSz w:w="{int(page_w * 20)}" w:h="{int(page_h * 20)}"/><w:pgMar w:top="{top * 20}" w:right="720"'
            f' w:bottom="720" w:left="720" w:header="{hdist * 20}" w:footer="360" w:gutter="0"/></w:sectPr>')

def write_minimal(out, name, body, header, image=True):
    """A minimal package (as build_overflow's) with an optional header part"""
    doc = f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document{NS}><w:body>{body}</w:body></w:document>'
    ct = b1.CT.replace('</Types>', '<Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/></Types>') if header else b1.CT
    rels = b1.DOC_RELS.replace('</Relationships>', '<Relationship Id="rIdHdr" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/></Relationships>') if header else b1.DOC_RELS
    path = os.path.join(out, name + '.docx')
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        z.writestr('[Content_Types].xml', ct)
        z.writestr('_rels/.rels', b1.RELS)
        z.writestr('word/_rels/document.xml.rels', rels)
        z.writestr('word/document.xml', doc)
        z.writestr('word/settings.xml', b1.SETTINGS)
        z.writestr('word/media/p.png', b1.png(60, 40, (0x1F, 0x4E, 0x79)))
        if header:
            z.writestr('word/header1.xml', HDR)
    print(path)

def smartart_top(src, out, name, header, top, page_h=512):
    """sa20's custAng 30 diagram first on its page, stated 0, with a header and the given top margin"""
    zin = zipfile.ZipFile(src)
    doc = zin.read('word/document.xml').decode('utf-8')
    ps = re.findall(r'<w:p\b(?:(?!<w:p\b).)*?</w:p>', doc, re.S)
    dg = [p for p in ps if 'dgm:relIds' in p][2]
    dg = re.sub(r'<wp:effectExtent [^/]*/>', eff((0, 0, 0, 0)), dg)
    dg = re.sub(r'^<w:p\b([^>]*)>', r'<w:p\1><w:pPr><w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>', dg)
    head = doc[:doc.index('<w:body>') + len('<w:body>')]
    body = dg + b2.label('AFTER the diagram.') + sect(page_h, top, header, page_w=14441 / 20)
    new = head + body + '</w:body></w:document>'
    hdr = HDR.replace(f'<w:hdr{NS}>', '<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">')
    path = os.path.join(out, name + '.docx')
    with zipfile.ZipFile(path, 'w', zipfile.ZIP_DEFLATED) as z:
        for item in zin.infolist():
            data = zin.read(item.filename)
            if item.filename == 'word/document.xml':
                data = new.encode('utf-8')
            elif header and item.filename == 'word/_rels/document.xml.rels':
                data = data.decode('utf-8').replace('</Relationships>', '<Relationship Id="rIdHdr" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/></Relationships>').encode('utf-8')
            elif header and item.filename == '[Content_Types].xml':
                data = data.decode('utf-8').replace('</Types>', '<Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/></Types>').encode('utf-8')
            z.writestr(item, data)
        if header:
            z.writestr('word/header1.xml', hdr)
    print(path)

def main(src, out):
    os.makedirs(out, exist_ok=True)
    lab = b2.label
    after = lab('AFTER one.') + lab('AFTER two.')
    # WordArt, inline: body 285 (page 357): the turned box alone 278.4 fits an empty page, label + box doesn't
    write_minimal(out, 'wa01-inline-turned-stated0', lab('wa01: WordArt turned 30, inline, stated 0') + wordart_inline((0, 0, 0, 0)) + after + sect(357), False)
    write_minimal(out, 'wa02-inline-turned-stated', lab('wa02: WordArt turned 30, inline, stated as its overhang') + wordart_inline(stated_turned()) + after + sect(357), False)
    write_minimal(out, 'wa03-inline-stated40-unturned', lab('wa03: WordArt not turned, stated t=40, body 110') + wordart_inline((0, 40, 0, 0), rot=0) + after + sect(182), False)
    write_minimal(out, 'wa04-anchor-turned-stated0', lab('wa04: WordArt turned 30, anchored top and bottom, stated 0') + wordart_anchor((0, 0, 0, 0)) + after + sect(544), False)
    write_minimal(out, 'wa05-anchor-turned-stated', lab('wa05: WordArt turned 30, anchored top and bottom, stated') + wordart_anchor(stated_turned()) + after + sect(544), False)
    # the top of the page: first on its page, stated 0
    pic = lambda st: b2.picture(300, 200, rot=30, stated=st)
    lr, tb = turned(300, 200, 30)
    write_minimal(out, 'tp01-picture-header', pic((0, 0, 0, 0)) + after + sect(544, 36, True), True)
    write_minimal(out, 'tp02-picture-margin10', pic((0, 0, 0, 0)) + after + sect(544, 10, True), True)
    write_minimal(out, 'tp03-picture-stated-margin10', pic((lr, tb, lr, tb)) + after + sect(544, 10, True), True)
    smartart_top(src, out, 'tp04-smartart-header', True, 36)
    smartart_top(src, out, 'tp05-smartart-margin10', True, 10)
    write_minimal(out, 'tp06-wordart-header', wordart_inline((0, 0, 0, 0)) + after + sect(544, 36, True), True)
    write_minimal(out, 'tp07-wordart-margin10', wordart_inline((0, 0, 0, 0)) + after + sect(544, 10, True), True)
    write_minimal(out, 'tp08-wordart-stated-margin10', wordart_inline(stated_turned()) + after + sect(544, 10, True), True)

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
