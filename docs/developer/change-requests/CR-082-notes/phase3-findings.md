# CR-082 phase 3: connectors, anchored diagrams, headers and footers, HTML (findings)

Begun and built 2026-11-18 on Jason's word ("start CR-082 phase 3"; as phases 1 and 2, built by an Opus 5.5 session
and reviewed before the commit by a Claude Fable 5.1 subagent, §6).

## 1. `dsp:cxnSp`: not in the schema

Phase 3's first item was `dsp:cxnSp` connectors (CR-080.3). The diagram drawing's schema has no such element:
- the schema docx4j binds (`xsd/dml/dml-diagramDrawing.xsd`, from MSDN's [MS-ODRAWXML] schema, and its copy
  `xsd/odrawxml/oartdrawingdiagram2008.xsd`) gives `dsp:spTree` (`CT_GroupShape`) a choice of `dsp:sp` and
  `dsp:grpSp` only;
- PowerPoint and Word draw a diagram's connectors as `dsp:sp` (lines, arrows, `custGeom`);
- phase 0 found none in any cache: the gallery's 229, the probes, and 4,766 caches of the load survey, counted from
  the XML, not the JAXB model.

So there is nothing to draw. One a producer writes all the same is dropped as the part is read: `JaxbXmlPart`'s
strict first pass fails on it, logged as an error with its stack trace, and its second, lenient pass warns
("unexpected element ... cxnSp") and drops it. The shapes either side of it are drawn:
`SmartArtFoTest.aConnectorTheSchemaLacksLosesNoOtherShape`, both routes.

## 2. What was built

- **One policy for every output** (docx4j-chart-render, `org.docx4j.chart.render.api.SmartArt.draw`, exported): the
  diagram from its cache; with no cache, its data's text as a list, reported (`render.smartart.no_engine`); a broken
  package nothing, reported (`render.smartart.broken`). It moved from docx4j-export-fo's `FOShapes.drawDiagram`,
  unchanged, so the PDF's two routes and HTML draw a diagram, and report its gaps, alike. The log line names the
  output where it isn't the PDF ("in HTML").
- **HTML**, both routes (until 17.3.7 a diagram was nothing in HTML; phase 1's default warned
  `render.smartart.not_drawn`):
  - `ShapeDrawer.drawDiagram(ref, theme)` (docx4j-core's SPI; its default, for a drawer that doesn't draw SmartArt, throws `UnsupportedOperationException`), implemented by chart-render's `ShapeSvgDrawer`
    through `SmartArt.draw`;
  - `HtmlShapes.diagram`: a box of the diagram's extent in its line, as a DrawingML shape's (CR-080 phase 5), classed
    `docx4j-shape docx4j-smartart`, holding the drawing as an inline `svg` whose text is SVG text a reader can find
    and select. A cached drawing shows what it paints past its extent (`overflow: visible`, as a shape's); the list
    of a diagram with no cache is cut off at it (`hidden`, as the PDF's viewport cuts it). It is a figure
    (`role="figure"`), named by its `docPr` (its description, else its name, else "Diagram"); its svg is not
    `aria-hidden`, as its text is the diagram's own. Its SVG ids are prefixed as a shape's.
  - The visitor (`HTMLExporterVisitorGenerator.createDiagramBox`) and the XSLT (`docx2xhtml-core.xslt`'s
    `wp:inline|wp:anchor` template, `HtmlShapes.diagramXslt`).
  - `XsltHTMLFunctions.isShapeBox` tests the class's tokens: it had tested the whole class for `docx4j-shape`, so the
    diagram's box was taken for a run's span and rebuilt from its class and style alone, losing its role and label.
  - An anchored diagram is a box in its anchor's line, as an anchored shape is in HTML; one with no wrap that paints
    nothing is left out.
  - Without docx4j-chart-render on the classpath (or with a drawer that doesn't draw SmartArt) the box is kept, empty,
    and `render.smartart.not_drawn` says why.

## 3. Against Word: round cr082-phase3

**The probes** (`build_phase3.py`): Basic Block List from the gallery, 216 by 144pt, no cache, so that Word lays it
out at that size and saves its cache, which docx4j then draws (as sa19 and sa60). Letter pages with filler text:

| Probe | The diagram |
|---|---|
| sa70 | anchored, paragraph +0, column +0, square |
| sa71 | anchored, paragraph +12, right of the margin, square |
| sa72 | anchored, paragraph +0, centred in the column, tight (a rectangle's polygon) |
| sa73 | anchored, paragraph +0, column +36, top and bottom |
| sa74 | anchored, page (108, 144), behind the text |
| sa75 | anchored, page (108, 144), in front of the text |
| sa76 | in the header, anchored behind the text at page (324, 36) |
| sa77 | in the footer, inline |
| sa78 | in the footer, anchored square at page (72, 612) |

Word 16.0.20326.20318, bridge 958f35f, 2026-11-18 14:55: all silent, a page each. Each save kept its placement and
related its new cache from the diagram's own story: the main document, header1 (sa76), footer1 (sa77, sa78).

**docx4j against Word's PDFs** (Word's saves converted, both routes, fonts vm-common; words paired by text, after the
page's median offset; scratch `cmptext.py`):
- no `render.*` event: every diagram drawn from its cache;
- sa70, sa71, sa73, sa75, sa76 (the header's): every word of the page paired, the diagram's and the text round it,
  within 0.49pt, both routes alike;
- sa74 (behind the text): the same, within 0.49pt; the comparer's two unpaired lines are the page's first, which it
  leaves out, read in another order where a drawing lies behind the text;
- sa72, sa77, sa78: §4.

**A diagram wraps as a picture of its extent does.** Each of sa70, sa72, sa77 and sa78 converted again with its
diagram replaced by a picture of the same extent (scratch `topic.py`): every word but the diagram's own in the same
place, 0.00pt. So where docx4j's page differs from Word's, it does for a picture too.

## 4. Where docx4j's page isn't Word's (pictures alike)

- **Tight wrap (sa72).** Word's save rewrote the staged rectangle polygon to the diagram's own outline (`edited="0"`,
  ten points round the three nodes) and set the text on both sides and into the gaps between the shapes. docx4j sets
  a tight drawing's text on one side of its extent: CR-001 §6.6 items 10 and 11 (text on both sides of an object),
  the register's anchored-picture-wrap-geometry. Recorded there.
- **A footer's tall inline drawing (sa77).** Word's "Footer:" baseline is at 743.0pt, docx4j's at 721.6, both routes:
  the whole footer 21.4pt higher, the drawing in the same place on its line. A lead in the register's open leads.
- **A footer's anchored square drawing (sa78).** Word sets the footer's text beside it; docx4j sets it full width over
  it. A lead in the register's open leads.

## 5. HTML

- The gallery (sa10-gallery-02, 20 diagrams, Word's save): every diagram a box with its drawing, 354 texts, both
  routes alike; Chrome draws it.
- **Fonts**: the SVG's text names the face docx4j's font mapping chose for the PDF (`'Akasia'` here, the fidelity
  fonts' Aptos), with no generic family after it, and each run is split at its kerning pairs, placed at that face's
  advances. A browser without the face draws its default serif, the pieces at the mapped face's places. Charts in
  HTML are drawn by the same `SvgWriter` and do the same (CR-037 D6); `docx4j.chart.render.textAsShapes` draws
  outlines instead, for both. Not changed here: a follow-up for charts and diagrams together (Jason, 2026-11-18:
  "make it a follow-up for charts and diagrams"; CR §10).

## 6. The load survey's sample

Phase 0's 413 documents, read in place, to HTML by both routes (scratch `ConvHtml`):
- **Converted:** the visitor 411, the XSLT 412. The failures aren't the diagram's, and fail with no ShapeDrawer too:
  3f1900f9 (both routes) a relationship target that isn't a valid part name (`PartialDeepCopy`); 45b1707e (the
  visitor) a picture whose part is missing (`/word/NULL`: a null buffer in the picture handler).
- **Diagrams:** the visitor 658 boxes in 407 documents, 655 drawn, 17,785 texts; the XSLT 659, 656 and 17,809 (45b1707e
  too). The empty ones have no text.
- **Events**, each route: `render.smartart.no_engine` 157 (152 lists, 5 with no text kept empty, two of them anchored
  with no wrap and so left out); no `render.smartart.broken`, no diagram failed to draw.

**The fidelity gate**: b548 against b547 (drop r100; b547's classpath with this change's chart-render and export-fo),
and b549 after the review's changes: each 0 movers, every event count equal, the four corpora's and the probes'
scoreboards byte for byte the same. No corpus document has SmartArt, so this shows the PDF's policy moved without a
change.

## 7. Tests

- docx4j-export-fo-tests `SmartArtHtmlTest` (10, both routes):
  - the cache drawn in the diagram's box, its text SVG text, in its line between the paragraphs round it;
  - a diagram with no cache its list, cut off; one with no text its box empty;
  - anchored, drawn, and an empty one with no wrap left out;
  - two diagrams' SVG ids distinct; a run holding text and the diagram (the run's spans merged round the box, its
    role and label kept); its label its docPr's description;
  - a broken package's box kept empty, the conversion going on; with no ShapeDrawer the box kept empty;
  - a footnote's diagram drawn from the footnotes part's relationships.
- `SmartArtFoTest` (11): `aConnectorTheSchemaLacksLosesNoOtherShape`, and its fixtures shared with the HTML test.

## 8. The review

A Claude Fable 5.1 subagent reviewed the change before the commit (read-only), at Jason's word for CR-082 ("you
implement, fable reviews"). Nothing serious. Applied:
- the HTML XSLT matched a diagram by `a:graphicData`'s `uri`, where the PDF's XSLT and both visitors match its
  `dgm:relIds`: a producer's diagram under another uri was drawn in PDF and HTML's visitor but not HTML's XSLT. Now
  `dgm:relIds`, the stylesheet declaring `dgm`;
- the new public API took the host part and the extent beside the `DiagramRef`, which carries both, so a caller
  could pass a host other than the ref's (fonts from one part, pictures from another). Now
  `SmartArt.draw(ref, theme, output)` and `ShapeDrawer.drawDiagram(ref, theme)`;
- a `ShapeDrawer` that keeps the interface's default (one that doesn't draw SmartArt) left an empty box unreported:
  the default now throws `UnsupportedOperationException`, which `HtmlShapes.diagram` reports as
  `render.smartart.not_drawn`;
- FOShapes guards a null ref before reading the theme;
- the record of a stray `dsp:cxnSp` (§1) said JAXB warns; it logs an error with a stack trace first, then warns;
- the tests the review listed (§7).

Noted, not changed:
- the PDF's SmartArt lines now come from the logger `org.docx4j.chart.render.api.SmartArt`, not FOShapes; the text is
  the same, and the gate counts codes, not loggers;
- `SmartArt`'s picture reader repeats FOShapes', which other shapes still use;
- an anchored diagram with no wrap sits in its line in HTML, as CR-080 phase 5's shapes do.
