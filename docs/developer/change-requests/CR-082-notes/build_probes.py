#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 0: the Word probes, built from the transplanted gallery (transplant_gallery.py) for the bridge's
save verb (docx + pdf).

    python3 -I build_probes.py <gallery>/docx <glox-docx-dir> <control.docx> <out-dir>

Every probe is a diagram PowerPoint made (Microsoft's own layout, style and colours parts), so nothing here is
committed but this script; the probes stay on the VM share.  A diagram is one section, its page sized to it.

- sa10-gallery-NN   all 229 gallery diagrams, about 20 a file, caches as PowerPoint saved them.
- sa19-nocache      12 of them again, with their drawing parts (and dsp:dataModelExt) removed: does Word draw the
                    cache it is given, or lay the diagram out again at open (CR-082 section 2, D4)?
- sa20-rotation     Basic Block List, its first node turned by custAng 0 to 345 degrees in 15-degree steps, no cache:
                    the oracle for the txXfrm upright rule (D3).
- sa30..sa34        one diagram in the primary header, with the drawing related from the header (sa30), from the main
                    document as [MS-ODRAWXML] 2.1.3 says (sa31), or not at all (sa32); in a footnote, related from the
                    footnotes part (sa33), or with no cache (sa34).
- sa40..sa42        a stale cache: the data's first node's text changed, the cache not (sa40); the data's nodes
                    removed, the cache kept, as docxide-pdf's case37 (sa41); one diagram twice, its drawing part
                    shared by both (sa42).
- sa50, sa51        docx4j's own SmartArt (AddGloxToDocx, no cache), passed in already built.
- control           the bridge's control document.
"""
import json
import os
import re
import shutil
import sys
import zipfile
from xml.sax.saxutils import escape

R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
DRAWING_REL = "http://schemas.microsoft.com/office/2007/relationships/diagramDrawing"
KINDS = [("dm", "data", R + "/diagramData", "application/vnd.openxmlformats-officedocument.drawingml.diagramData+xml"),
         ("lo", "layout", R + "/diagramLayout", "application/vnd.openxmlformats-officedocument.drawingml.diagramLayout+xml"),
         ("qs", "quickStyle", R + "/diagramQuickStyle", "application/vnd.openxmlformats-officedocument.drawingml.diagramStyle+xml"),
         ("cs", "colors", R + "/diagramColors", "application/vnd.openxmlformats-officedocument.drawingml.diagramColors+xml"),
         (None, "drawing", DRAWING_REL, "application/vnd.ms-office.drawingml.diagramDrawing+xml")]
MARGIN = 457200
EMU_PER_TWIP = 635
W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
NS = (f'xmlns:w="{W}" xmlns:r="{R}" '
      'xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
      'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
      'xmlns:dgm="http://schemas.openxmlformats.org/drawingml/2006/diagram"')
EXT_LST = re.compile(r"<dgm:extLst>\s*<a:ext uri=\"http://schemas.microsoft.com/office/drawing/2008/diagram\">.*?</dgm:extLst>", re.S)


def read_diagram(path):
    """The diagram of a transplanted docx: its five parts' text, extent, theme."""
    with zipfile.ZipFile(path) as z:
        doc = z.read("word/document.xml").decode("utf-8")
        cx, cy = map(int, re.search(r'<wp:extent cx="(\d+)" cy="(\d+)"', doc).groups())
        parts = {k: z.read(f"word/diagrams/{k}1.xml").decode("utf-8") for _, k, _, _ in KINDS}
        return {"name": os.path.splitext(os.path.basename(path))[0], "cx": cx, "cy": cy, "parts": parts,
                "theme": z.read("word/theme/theme1.xml")}


STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="%s"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:asciiTheme="minorHAnsi" w:eastAsiaTheme="minorHAnsi" w:hAnsiTheme="minorHAnsi" w:cstheme="minorBidi"/><w:sz w:val="22"/><w:szCs w:val="22"/><w:lang w:val="en-AU" w:eastAsia="en-US" w:bidi="ar-SA"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="160" w:line="278" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style><w:style w:type="character" w:styleId="FootnoteReference"><w:name w:val="footnote reference"/><w:rPr><w:vertAlign w:val="superscript"/></w:rPr></w:style></w:styles>
""" % W
SETTINGS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:settings xmlns:w="%s"><w:defaultTabStop w:val="720"/>%%s<w:compat><w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>
""" % W


class Package:
    """A docx being built: parts, relationships per source part, content-type overrides."""

    def __init__(self, theme):
        self.files = {"word/styles.xml": STYLES, "word/theme/theme1.xml": theme}
        self.rels = {"word/document.xml": [("rIdStyles", R + "/styles", "styles.xml"),
                                           ("rIdSettings", R + "/settings", "settings.xml"),
                                           ("rIdTheme", R + "/theme", "theme/theme1.xml")]}
        self.overrides = {
            "/word/document.xml": "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
            "/word/styles.xml": "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml",
            "/word/settings.xml": "application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml",
            "/word/theme/theme1.xml": "application/vnd.openxmlformats-officedocument.theme+xml"}
        self.n = 0
        self.settings_extra = ""

    def rel(self, source, typ, target):
        rid = f"rId{len(self.rels.setdefault(source, [])) + 10}"
        self.rels[source].append((rid, typ, target))
        return rid

    def add_diagram(self, d, host="word/document.xml", drawing_host=None, cache=True, data=None, shared_drawing=None):
        """The diagram's parts and relationships; returns its dgm:relIds.  drawing_host: the part the drawing is
        related from (default the host).  data: the data part's text, if changed.  shared_drawing: reuse the
        drawing part of an earlier diagram (its part name)."""
        self.n += 1
        k = self.n
        data = d["parts"]["data"] if data is None else data
        ids = {}
        for attr, kind, typ, ct in KINDS[:4]:
            name = f"word/diagrams/{kind}{k}.xml"
            self.files[name] = data if kind == "data" else d["parts"][kind]
            self.overrides["/" + name] = ct
            ids[attr] = self.rel(host, typ, f"diagrams/{kind}{k}.xml" if host.count("/") == 1 else f"../diagrams/{kind}{k}.xml")
        if cache:
            name = shared_drawing or f"word/diagrams/drawing{k}.xml"
            if not shared_drawing:
                self.files[name] = d["parts"]["drawing"]
                self.overrides["/" + name] = KINDS[4][3]
            dh = drawing_host or host
            rid = self.rel(dh, DRAWING_REL, name[len("word/"):])
            self.files[f"word/diagrams/data{k}.xml"] = re.sub(r'(<dsp:dataModelExt\b[^>]*\brelId=")[^"]*"', r"\g<1>" + rid + '"',
                                                              self.files[f"word/diagrams/data{k}.xml"], count=1)
        else:
            self.files[f"word/diagrams/data{k}.xml"] = EXT_LST.sub("", self.files[f"word/diagrams/data{k}.xml"], count=1)
        return (f'<dgm:relIds r:dm="{ids["dm"]}" r:lo="{ids["lo"]}" r:qs="{ids["qs"]}" r:cs="{ids["cs"]}"/>')

    def inline(self, d, rel_ids):
        return ('<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0">'
                f'<wp:extent cx="{d["cx"]}" cy="{d["cy"]}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>'
                f'<wp:docPr id="{self.n}" name="Diagram {self.n}"/><wp:cNvGraphicFramePr/>'
                '<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/diagram">'
                f'{rel_ids}</a:graphicData></a:graphic></wp:inline></w:drawing></w:r>')

    def save(self, path, body):
        files = dict(self.files)
        files["word/document.xml"] = f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<w:document {NS}><w:body>{body}</w:body></w:document>\n'
        files["word/settings.xml"] = SETTINGS % self.settings_extra
        for src, rels in self.rels.items():
            d, f = src.rsplit("/", 1)
            files[f"{d}/_rels/{f}.rels"] = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
                                            '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                                            + "".join(f'<Relationship Id="{i}" Type="{t}" Target="{g}"/>' for i, t, g in rels)
                                            + "</Relationships>\n")
        files["_rels/.rels"] = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
                                '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
                                f'<Relationship Id="rId1" Type="{R}/officeDocument" Target="word/document.xml"/></Relationships>\n')
        files["[Content_Types].xml"] = ('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n'
                                        '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
                                        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
                                        '<Default Extension="xml" ContentType="application/xml"/>'
                                        + "".join(f'<Override PartName="{p}" ContentType="{c}"/>' for p, c in sorted(self.overrides.items()))
                                        + "</Types>\n")
        tmp = path + ".tmp"
        with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as z:
            for name in ["[Content_Types].xml", "_rels/.rels"] + sorted(n for n in files if n not in ("[Content_Types].xml", "_rels/.rels")):
                v = files[name]
                z.writestr(name, v.encode("utf-8") if isinstance(v, str) else v)
        os.replace(tmp, path)


def para(text):
    return f'<w:p><w:r><w:t xml:space="preserve">{escape(text)}</w:t></w:r></w:p>'


def sect(d, last=False):
    w = (d["cx"] + 2 * MARGIN) // EMU_PER_TWIP + 1
    h = (d["cy"] + 2 * MARGIN) // EMU_PER_TWIP + 1440
    m = MARGIN // EMU_PER_TWIP
    s = (f'<w:sectPr><w:pgSz w:w="{max(w, 12240)}" w:h="{max(h, 7200)}"/>'
         f'<w:pgMar w:top="{m}" w:right="{m}" w:bottom="{m}" w:left="{m}" w:header="{m // 2}" w:footer="{m // 2}" w:gutter="0"/></w:sectPr>')
    return s if last else f'<w:p><w:pPr>{s}</w:pPr></w:p>'


def diagrams_doc(path, label, items):
    """One diagram a section.  items: (diagram, title, add_diagram keyword arguments)."""
    pkg = Package(items[0][0]["theme"])
    body = []
    for i, (d, title, kw) in enumerate(items):
        rel_ids = pkg.add_diagram(d, **kw)
        body.append(para(f"{label} {i + 1:02d}: {title}"))
        body.append(f"<w:p>{pkg.inline(d, rel_ids)}</w:p>")
        body.append(sect(d, last=(i == len(items) - 1)))
    pkg.save(path, "".join(body))


def first_node(data):
    """The first dgm:pt of type node (no type attribute): its model id."""
    return re.search(r'<dgm:pt modelId="([^"]+)"><dgm:prSet', data).group(1)


def rotated(d, deg):
    data = d["parts"]["data"]
    node = first_node(data)
    data = re.sub(r"(<dgm:pt modelId=\"" + re.escape(node) + r"\">.*?<a:t>)[^<]*(</a:t>)",
                  r"\g<1>" + f"Rotated {deg} degrees" + r"\g<2>", data, count=1, flags=re.S)
    if deg:
        data, n = re.subn(r'(<dgm:prSet presAssocID="' + re.escape(node) + r'" presName="node")', r'\1 custAng="' + str(deg * 60000) + '"', data, count=1)
        assert n == 1
    return data


def header_doc(path, d, drawing_from):
    """sa30/31/32: the diagram in the primary header; drawing_from 'header', 'main' or None (no cache)."""
    pkg = Package(d["theme"])
    host = "word/header1.xml"
    pkg.files[host] = ""   # filled below
    pkg.overrides["/" + host] = "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"
    rel_ids = pkg.add_diagram(d, host=host, cache=drawing_from is not None,
                              drawing_host="word/document.xml" if drawing_from == "main" else host)
    pkg.files[host] = (f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<w:hdr {NS}>'
                       f'<w:p>{pkg.inline(d, rel_ids)}</w:p></w:hdr>\n')
    hid = pkg.rel("word/document.xml", R + "/header", "header1.xml")
    name = os.path.splitext(os.path.basename(path))[0]
    sp = sect(d, last=True).replace("<w:pgSz", f'<w:headerReference w:type="default" r:id="{hid}"/><w:pgSz')
    # the header holds the diagram: make the top margin room for it
    top = (d["cy"] + 2 * MARGIN) // EMU_PER_TWIP
    sp = re.sub(r'w:h="\d+"', f'w:h="{top + 4320}"', sp, count=1)
    sp = re.sub(r'w:top="\d+"', f'w:top="{top}"', sp, count=1)
    pkg.save(path, para(f"{name}: the diagram is in this page's header (drawing related from {drawing_from or 'nowhere: no cache'}).") + sp)


def footnote_doc(path, d, cache):
    """sa33/34: the diagram in a footnote, related from the footnotes part."""
    pkg = Package(d["theme"])
    host = "word/footnotes.xml"
    pkg.overrides["/" + host] = "application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml"
    rel_ids = pkg.add_diagram(d, host=host, cache=cache)
    sep = ('<w:footnote w:type="separator" w:id="-1"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>'
           '<w:footnote w:type="continuationSeparator" w:id="0"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>')
    pkg.files[host] = (f'<?xml version="1.0" encoding="UTF-8" standalone="yes"?>\n<w:footnotes {NS}>{sep}'
                       '<w:footnote w:id="1"><w:p><w:r><w:rPr><w:rStyle w:val="FootnoteReference"/></w:rPr><w:footnoteRef/></w:r>'
                       f'<w:r><w:t xml:space="preserve"> The footnote holds a diagram: </w:t></w:r></w:p><w:p>{pkg.inline(d, rel_ids)}</w:p></w:footnote></w:footnotes>\n')
    pkg.rel("word/document.xml", R + "/footnotes", "footnotes.xml")
    pkg.settings_extra = '<w:footnotePr><w:footnote w:id="-1"/><w:footnote w:id="0"/></w:footnotePr>'
    name = os.path.splitext(os.path.basename(path))[0]
    body = (f'<w:p><w:r><w:t xml:space="preserve">{name}: this paragraph has a footnote</w:t></w:r>'
            '<w:r><w:rPr><w:rStyle w:val="FootnoteReference"/></w:rPr><w:footnoteReference w:id="1"/></w:r>'
            '<w:r><w:t xml:space="preserve">, whose diagram is related from the footnotes part'
            f'{"" if cache else " (no cache)"}.</w:t></w:r></w:p>')
    pkg.save(path, body + sect(d, last=True))


def job(folder, stem, timeout=300):
    with open(os.path.join(folder, "job.json"), "w") as fh:
        json.dump({"verb": "save", "input": stem + ".docx", "timeoutSeconds": timeout, "formats": ["docx", "pdf"]}, fh)


def main():
    gallery, glox_dir, control, out = sys.argv[1:5]
    with open(os.path.join(gallery, "..", "pptx", "manifest.json")) as fh:
        manifest = json.load(fh)
    order = {c: i for i, c in enumerate(["list", "process", "cycle", "hierarchy", "relationship", "matrix", "pyramid",
                                         "picture", "timeline", "textcard", "meettheteam"])}
    manifest.sort(key=lambda m: (order.get(m["category"], 99), m["file"]))
    dia = {m["file"][:-5]: read_diagram(os.path.join(gallery, m["file"][:-5] + ".docx")) for m in manifest}

    probes = os.path.join(out, "cr082-phase0")
    os.makedirs(probes)
    made = []

    def folder(stem):
        f = os.path.join(probes, stem)
        os.makedirs(f)
        made.append(stem)
        return os.path.join(f, stem + ".docx")

    per = 20
    chunks = [manifest[i:i + per] for i in range(0, len(manifest), per)]
    for n, chunk in enumerate(chunks, 1):
        stem = f"sa10-gallery-{n:02d}"
        diagrams_doc(folder(stem), stem, [(dia[m["file"][:-5]], f'{m["layoutName"]} ({m["category"]}, {m["dataset"]})', {}) for m in chunk])
        job(os.path.dirname(os.path.join(probes, stem, "x")), stem)

    # one of each category, and the ones with turned text, without their caches
    pick = []
    for cat in order:
        pick += [m for m in manifest if m["category"] == cat][:1]
    for name in ("basic-cycle--hier5", "segmented-cycle--hier5", "basic-radial--hier5", "circle-arrow-process--hier5"):
        pick += [m for m in manifest if m["file"][:-5] == name]
    stem = "sa19-nocache"
    diagrams_doc(folder(stem), stem, [(dia[m["file"][:-5]], f'{m["layoutName"]} ({m["category"]}, {m["dataset"]}), no cache', {"cache": False}) for m in pick])
    job(os.path.join(probes, stem), stem)

    base = dia["basic-block-list--flat3"]
    stem = "sa20-rotation"
    diagrams_doc(folder(stem), stem, [(base, f"first node custAng {deg}", {"cache": False, "data": rotated(base, deg)}) for deg in range(0, 360, 15)])
    job(os.path.join(probes, stem), stem)

    for stem, how in (("sa30-header-hostrel", "header"), ("sa31-header-mainrel", "main"), ("sa32-header-nocache", None)):
        header_doc(folder(stem), base, how)
        job(os.path.join(probes, stem), stem)
    for stem, cache in (("sa33-footnote-hostrel", True), ("sa34-footnote-nocache", False)):
        footnote_doc(folder(stem), base, cache)
        job(os.path.join(probes, stem), stem)

    data = base["parts"]["data"]
    stale = data.replace("<a:t>Alpha</a:t>", "<a:t>Changed in the data part only</a:t>", 1)
    assert stale != data
    empty = re.sub(r'<dgm:pt modelId="[^"]+"><dgm:prSet phldrT="\[Text\]"/><dgm:spPr/><dgm:t>.*?</dgm:t></dgm:pt>', "", data, flags=re.S)
    assert empty.count("<a:t>") == 0, empty.count("<a:t>")
    stem = "sa40-stale-text"
    diagrams_doc(folder(stem), stem, [(base, "first node's text changed in the data, the cache kept", {"data": stale})])
    job(os.path.join(probes, stem), stem)
    stem = "sa41-empty-data"
    diagrams_doc(folder(stem), stem, [(base, "the data's nodes removed, the cache kept (docxide case37)", {"data": empty})])
    job(os.path.join(probes, stem), stem)
    stem = "sa42-shared-cache"
    diagrams_doc(folder(stem), stem, [(base, "this diagram's cache", {}),
                                      (base, "the same diagram, its data's first node changed, the drawing part shared with the first",
                                       {"data": stale, "shared_drawing": "word/diagrams/drawing1.xml"})])
    job(os.path.join(probes, stem), stem)

    for stem, src in (("sa50-glox-hier2level", "glox-hier2level.docx"), ("sa51-glox-vertical-process-pair", "glox-vertical-process-pair.docx")):
        shutil.copyfile(os.path.join(glox_dir, src), folder(stem))
        job(os.path.join(probes, stem), stem)

    ctl = os.path.join(out, "cr082-phase0-control", "cr082-mu-control-a")
    os.makedirs(ctl)
    shutil.copyfile(control, os.path.join(ctl, "mu-00-control.docx"))
    with open(os.path.join(ctl, "job.json"), "w") as fh:
        json.dump({"verb": "save", "input": "mu-00-control.docx", "formats": ["docx", "pdf"], "timeoutSeconds": 120}, fh)
    with open(os.path.join(out, "cr082-phase0.order.txt"), "w") as fh:
        fh.write("\n".join(made) + "\n")
    print(len(made), "jobs:", ", ".join(made))


if __name__ == "__main__":
    main()
