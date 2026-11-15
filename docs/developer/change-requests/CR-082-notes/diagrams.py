#!/usr/bin/env python3
# Copyright 2026, Plutext Pty Ltd. This file is part of docx4j (Apache-2.0).
"""CR-082 phase 0: read a docx's SmartArt diagrams and their caches, in document order (a library for read_phase0.py).

diagrams(path) -> [Diagram]: each with the host part, the extent, the data part's text, and the cache's shapes
(model id, geometry, offset, extent, rotation, text rectangle and its rotation, text, run sizes, bodyPr).
"""
import posixpath
import re
import zipfile
import xml.etree.ElementTree as ET

NS = {"w": "http://schemas.openxmlformats.org/wordprocessingml/2006/main",
      "wp": "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing",
      "a": "http://schemas.openxmlformats.org/drawingml/2006/main",
      "dgm": "http://schemas.openxmlformats.org/drawingml/2006/diagram",
      "dsp": "http://schemas.microsoft.com/office/drawing/2008/diagram",
      "r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships"}
R = "{%s}" % NS["r"]
DRAWING_REL = "http://schemas.microsoft.com/office/2007/relationships/diagramDrawing"


def rels(z, part):
    d, f = posixpath.split(part)
    name = posixpath.join(d, "_rels", f + ".rels")
    out = {}
    if name in z.namelist():
        for e in ET.fromstring(z.read(name)):
            out[e.get("Id")] = (e.get("Type"), posixpath.normpath(posixpath.join(d, e.get("Target"))))
    return out


def text_of(el):
    paras = []
    for p in el.iter("{%s}p" % NS["a"]):
        t = "".join(x.text or "" for x in p.iter("{%s}t" % NS["a"]))
        paras.append(t)
    return paras


class Shape:
    def __init__(self, sp):
        self.model_id = sp.get("modelId")
        pr = sp.find("dsp:spPr", NS)
        xf = pr.find("a:xfrm", NS) if pr is not None else None
        self.rot = int(xf.get("rot", 0)) if xf is not None else 0
        self.flip = (xf.get("flipH"), xf.get("flipV")) if xf is not None else (None, None)
        self.off = tuple(int(xf.find("a:off", NS).get(k)) for k in "xy") if xf is not None and xf.find("a:off", NS) is not None else None
        self.ext = tuple(int(xf.find("a:ext", NS).get(k)) for k in ("cx", "cy")) if xf is not None and xf.find("a:ext", NS) is not None else None
        g = pr.find("a:prstGeom", NS) if pr is not None else None
        self.geom = g.get("prst") if g is not None else ("custGeom" if pr is not None and pr.find("a:custGeom", NS) is not None else None)
        tx = sp.find("dsp:txXfrm", NS)
        self.tx_rot = int(tx.get("rot", 0)) if tx is not None else None
        self.tx_off = tuple(int(tx.find("a:off", NS).get(k)) for k in "xy") if tx is not None else None
        self.tx_ext = tuple(int(tx.find("a:ext", NS).get(k)) for k in ("cx", "cy")) if tx is not None else None
        tb = sp.find("dsp:txBody", NS)
        self.text = text_of(tb) if tb is not None else []
        self.sizes = sorted({int(r.get("sz")) for r in tb.iter() if r.tag in ("{%s}rPr" % NS["a"], "{%s}endParaRPr" % NS["a"]) and r.get("sz")}) if tb is not None else []
        bp = tb.find("a:bodyPr", NS) if tb is not None else None
        self.body = dict(bp.attrib) if bp is not None else {}
        self.autofit = [c.tag.split("}")[1] for c in bp] if bp is not None else []
        self.raw = ET.tostring(sp, encoding="unicode")

    def key(self):
        return (self.geom, self.off, self.ext, self.rot, self.tx_off, self.tx_ext, self.tx_rot, tuple(self.text), tuple(self.sizes))


class Diagram:
    pass


def diagrams(path):
    out = []
    with zipfile.ZipFile(path) as z:
        hosts = ["word/document.xml"] + sorted(n for n in z.namelist() if re.match(r"word/(header|footer|footnotes|endnotes)\d*\.xml$", n))
        for host in hosts:
            root = ET.fromstring(z.read(host))
            hr = rels(z, host)
            main_rels = rels(z, "word/document.xml")
            for gd in root.iter("{%s}graphicData" % NS["a"]):
                ri = gd.find("dgm:relIds", NS)
                if ri is None:
                    continue
                d = Diagram()
                d.host = host
                d.data_part = hr[ri.get(R + "dm")][1]
                d.layout = hr[ri.get(R + "lo")][1]
                dm = z.read(d.data_part).decode("utf-8")
                d.data_xml = dm
                d.lo_type = (re.search(r'loTypeId="([^"]+)"', dm) or [None, None])[1]
                m = re.search(r'dataModelExt\b[^>]*\brelId="([^"]+)"', dm)
                d.drawing_part = None
                d.drawing_holder = None
                if m:
                    for holder, rr in ((host, hr), ("word/document.xml", main_rels)):
                        if m.group(1) in rr and rr[m.group(1)][0] == DRAWING_REL:
                            d.drawing_part, d.drawing_holder = rr[m.group(1)][1], holder
                            break
                d.shapes = []
                if d.drawing_part:
                    dr = ET.fromstring(z.read(d.drawing_part))
                    d.drawing_xml = z.read(d.drawing_part).decode("utf-8")
                    for sp in dr.iter("{%s}sp" % NS["dsp"]):
                        d.shapes.append(Shape(sp))
                    d.grp = len(list(dr.iter("{%s}grpSp" % NS["dsp"])))
                # the data model's node text
                droot = ET.fromstring(dm.encode("utf-8"))
                d.model_text = []
                for pt in droot.iter("{%s}pt" % NS["dgm"]):
                    if pt.get("type", "node") in ("node", "asst"):
                        t = pt.find("dgm:t", NS)
                        if t is not None:
                            d.model_text += [x for x in text_of(t) if x.strip()]
                out.append(d)
    return out
