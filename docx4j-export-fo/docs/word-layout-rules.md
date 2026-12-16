# Word's layout rules, and how docx4j reproduces them

How Word lays out a page, as measured against Word 365, and what docx4j does about it when
converting a docx to PDF via XSL-FO and Apache FOP. A reference, organised by topic: each
rule is stated once, with the measurement that established it and the property that turns
it off where there is one. Describes docx4j 17.1.0 with FOP 2.11.

Since docx4j 17.3.6 the layout managers these rules describe are the docx4j FO renderer's,
not a copy in docx4j (CR-071; [README-word-layout.md](../README-word-layout.md)): where a rule
names `WordLineLayoutManager`, `WordListItemLayoutManager` or `LBP`, read the renderer's
Word-mode managers.

---

## 1. Scope, method and switches

### 1.1 What this covers

PDF output via XSL-FO (`Docx4J.toPDF`, or `toFO` plus FOP). Both exporter pathways - the
visitor exporter, which is the default, and the XSLT one (`FLAG_EXPORT_PREFER_XSL`) -
behave the same unless a rule says otherwise. A few rules (paragraph borders, hidden text,
`w:keepLines`, caps, default cell margins) apply to HTML output too, and say so.

Nothing here needs an extra jar, bar hyphenation patterns (§4.7). The FOP layout managers
live in docx4j-export-fo, package
`org.docx4j.fop.wordlayout`, and are installed on every FopFactory docx4j builds through
the `FopFactoryCustomizer` SPI (`ServiceLoader`, `META-INF/services`). That SPI remains
available for an application's own FopFactory customisations.

### 1.2 How the rules were established

Each rule was measured before it was implemented: a synthetic probe document isolating the
rule is rendered by Word 365 on Windows (that PDF is the golden) and by docx4j with FOP;
the two PDFs' text lines are paired by longest common subsequence on the line text, and
line-break parity, page-break parity, baseline deltas and x deltas are reported, with a
rasterised overlay per page.

The harness is `docx4j-layout-fidelity` (in the repository, not in the reactor, not
deployed; see its README). 60 probes have Word goldens:

`spacing-adjacent`, `spacing-contextual`, `spacing-autospacing`,
`spacing-autospacing-context`, `spacing-page-top`, `spacing-section-start`,
`spacing-in-table`, `spacing-char`, `line-auto`, `line-exact-atleast`, `line-mixed`,
`break-ragged`, `break-justified`, `widow-orphan`, `kern-title`, `footnotes`,
`footnote-space-after`, `image-inline`, `image-anchored`, `ptab-right`,
`page-header-footer`, `page-header-footnotes`, `page-first-even-odd`,
`page-first-even-odd-heights`, `page-tall-header`, `page-landscape-margins`,
`page-blank`, `table-fixed`, `table-autofit`, `table-width`, `table-span`,
`table-nested`, `table-floating`, `table-cellspacing`, `table-rowheight`,
`table-indent-compat14`, `table-indent-compat15`, `hyphenation`, `hyphenation-zone`,
`tab-jc`, `tab-clamp-right`, `tab-leader-resolved`, `tab-leader-trailing`,
`tab-toc-pageref`, `pbdr-space`, `table-grid-edge-compat11`,
`table-grid-edge-compat12`, `table-grid-edge-compat14`, `table-grid-edge-compat15`,
`table-grid-overwide`, `table-autofit-wrap`, `table-floating-anchor`,
`columns-unequal`, `table-grid-edge-signed-compat12`, `-compat14`, `-compat15`,
`page-empty`, `picture-header-cell`, `tab-run-font`, `picture-anchor-negative`.

A rule a probe could not settle on its own was checked against a corpus of 194 real
documents scored against Word's own PDFs of them, so a change is accepted only when the
aggregate - documents with Word's page count, share of lines matching Word exactly, mean
and median per-document line parity - does not fall and no document regresses beyond
noise. Over the 17.0.5 cycle that went from 69.7% of lines matching Word exactly to 82.5%,
and from 128 to 152 of 190 scored documents having Word's page count.

<a id="s13malformed"></a>
### 1.3 Malformed input Word renders anyway

Some producers write nesting that is in no content model, and Word renders it: a `w:r`
directly inside a `w:r`, and a `w:p` directly inside a `w:r` or a `w:hyperlink`. JAXB
reports "unexpected element" for each, docx4j falls back to its preprocessing pass
(`org/docx4j/jaxb/mc-preprocessor.xslt`, the same one that resolves `mc:AlternateContent`)
and lets unmarshalling continue - and the whole offending subtree was then discarded
silently. Measured on a document holding 76 runs nested in runs and 76 paragraphs nested
in hyperlinks: the text docx4j extracted was 119,726 characters against 145,483 in the
document, one word appearing 302 times against 472 and another 11 times against 21, and
the FO held none of the first at all; Word's 54 pages came out as 44.

The preprocessor now hoists such content into the legal position around it. The run holding
it is **split**: each nested run becomes a sibling run keeping its own `w:rPr`, each of the
outer run's own children is wrapped in a run carrying the outer `w:rPr`, and a nested
paragraph contributes the runs it holds (its `w:pPr` goes, since there is nowhere legal to
carry it). Flattening the nested content into the outer run instead - which is what 17.1.0
first did - loses both the nested runs' character formatting and their whitespace: measured
on the document above, whose hyperlinks hold `w:hyperlink/w:r/(w:rPr, w:r, w:r, …)` with
the words in `w:rStyle="Highlight"` runs and the spaces between them in runs of their own,
Word paints `Orbán Viktor » Mondatok` in the highlighted style and we painted
`OrbánViktor» Mondatok`, the lone-space runs gone, on 466 lines. Only a **direct** child is
matched: a `w:r` deeper inside a `w:r` is the ordinary shape of a text box
(`w:r/w:pict/v:textbox/w:txbxContent/w:p/w:r`), which is perfectly legal. 10 documents of
the three corpora hold the shape; the one measured above went from 0.383 to 0.463 of
Word's lines and from 44 pages to 51 of Word's 54.

**`mc:AlternateContent`: Word draws the first `mc:Choice` it understands.** ECMA-376
Part 3 §10.2.1 makes the `mc:Fallback` the last resort, not the first choice, and docx4j
always took it. For `Requires="wps"` - a DrawingML shape, whose text box both FO pathways
do render (`wps:wsp/wps:txbx/w:txbxContent`) - that meant taking the VML `w:pict` twin
Word never looks at, with the position it carries: measured on a corpus header holding
one such pair, Word draws the box at x=528.0..581.8 and the fallback's
`style="left:605.25pt"` put ours at 519.9..803.5, most of it off the page. The prefix
list is `docx4j.jaxb.mc.preferChoice`, and it is applied in three places which have to
agree: the visitor exporters (`AbstractVisitorExporterGenerator.walkJAXBElements`, so
HTML takes it too), `docx2fo.xslt`, and the unmarshalling preprocessor for the
`mc:AlternateContent` that is not inside a `w:r` (which the docx4j content model does not
keep).

**It ships as `wps wpg wpc` since 17.3.7** (CR-080 D12, D13): a DrawingML shape's Choice is drawn, which the
FO exporter paints as Word does (CR-080 phase 2), with an inline shape set on its line in an
`fo:inline-container`, its foot on the baseline. Gate b401 against 17.3.6's default: six
documents move, all up (corpus 14372 a line; five probes), none down. `wpg` and `wpc` joined it
(CR-080 D13): a group or canvas holding a text box, which Word writes beside a VML Fallback, is
drawn from its Choice (CR-080 phase 3), where the Fallback painted nothing and lost the text. Set
it empty to draw the fallback. Until 17.3.6 it shipped off (the list empty), because that is what measured better
then. Of the 25
documents of the three corpora that carry an `mc:Choice Requires="wps"`, choosing it
moved two and left 23 untouched, and both of those two fell - 0.932 -> 0.894 and
0.927 -> 0.897, a sum of -0.067. In each, the Choice's DrawingML box lands within 0.6pt
of the fallback's and of Word's (Word's page-number box y=791.3 x=474.7..524.8, the
fallback's 790.7 x=476.5..524.5, the Choice's 791.0), so nothing visible is gained, while
the header text and the page-number box then share one baseline where Word's are 4.8pt
apart (17.1.0).

**White space in a `w:t` with no `xml:space="preserve"`.** `xml:space` is what makes an
element's leading and trailing white space significant, and Word writes it whenever the
space matters - so a `w:t` without it whose text has leading or trailing space came from
another producer, and Word trims it. Measured against Word 365: a centred paragraph of
`<w:t>Chantier\nd'enlèvement d'amiante</w:t>` then `<w:t>\n${caze.descriptive}</w:t>`,
neither with `xml:space`, is 136.6..458.6 = 322.0pt in Word and was 132.7..458.5 = 325.9
for us, and being centred it also started 3.9pt to the left; `<w:t>WEIGHT: </w:t>` is
72.0..218.6 in Word and was 72.0..220.4 (that document 0.967 -> 1.000). The rule is in
the `w:t` emission path both the FO and the HTML exporters share
(`RunFontSelector.fontSelector(PPr, RPr, Text)`), so the load path is untouched and a
document read and written back is unchanged. Property
`docx4j.fonts.runFontSelector.trimUnpreservedWhitespace`.

*A `w:t` of nothing but white space keeps it.* Emptying one changes what the paragraph
is rather than how wide it is, and the FO layer then treats the block as having no
content at all and gives it a line of its own: measured, page 12 of an 80-page corpus
document opened 20.6pt below Word's (133.8 against 113.3) because one such paragraph
gained a line. Word paints no glyph for it either way.

### 1.4 Compatibility modes

Several of Word's rules changed with its 2013 layout engine. Word records which engine
lays a document out in `word/settings.xml`, as
`w:compat/w:compatSetting[@w:name="compatibilityMode"]/@w:val`; docx4j reads it with
`DocumentSettingsPart.getCompatibilityMode()`. **A document with no such setting is mode
12**, not mode 15 (verified against Word goldens), and takes the older rules.

Rules that depend on it: the table grid edge (§6.1), space-before after a hard page break
(§3.3), space-after at the bottom of a table cell (§3.5), and space compression on
justified lines (§4.2). Of those, space-before after a page break keys on the
`w:suppressSpBfAfterPgBrk` flag with the mode as its default (§1.6); the other three have
no `w:compat` flag at all, so the mode is their only key.

### 1.5 Properties

Every property below is read through `Docx4jProperties` and has its default in the code.
Since 17.2.0 the reference configuration keeps them in `docx4j-fo.properties` (in
`docx4j-samples-resources`, beside `docx4j.properties`): an optional second file, read from the
classpath after `docx4j.properties` and consulted only for the keys that file does not set - so a
key in `docx4j.properties` still wins, and a deployment without either file gets the defaults.

| Property | Default | Effect |
| --- | --- | --- |
| `docx4j.convert.out.fo.wordLayout` | `true` | Word's layout managers: greedy line breaking, Word's line box and leading placement, tab-stop resolution, justified-space compression. `false` restores plain FOP layout, and the `docx4j:` foreign attributes are then not written either. |
| `docx4j.convert.out.fo.wordLayout.maxSpaceShrink` | `0.24` | How far the spaces of a justified line may be compressed to pull one more word in, as a fraction of their natural width. Only read when `wordLayout` is on; set explicitly, it applies whatever the compatibility mode. |
| `docx4j.convert.out.fo.wordLayout.maxHyphenSpaceShrink` | `0.10` | The same, for taking a longer **hyphenation fragment** rather than a whole word; Word pays much less for one (§4.7). Capped by `maxSpaceShrink`. |
| `docx4j.convert.out.fo.wordLayout.labelAscentAgainstBaseline` | `true` | A list label's excess ascent is measured against the paragraph's own ascent (`docx4j:baseline`), not against the ascent the line's runs report, wherever the line is the paragraph's own size ([§2.8](#s28against)). `false` restores 17.1.0's behaviour, which grew every numbered paragraph by the difference between a substitute's ascent share and the document font's. |
| `docx4j.convert.out.fo.wordLayout.tocStretchingLeader` | `true` | A table-of-contents entry (first stop right-aligned with a dot leader) keeps the stretching `fo:leader` and `text-align-last="justify"`. `false` lays its tabs out against the stops like any other tab, which also gives its dots Word's grid phase; measured, the two are a wash (§4.4). |
| `docx4j.convert.out.fo.wordLayout.tocBreakBeforeTab` | `true` | A table-of-contents entry may break before its page number's tab, as Word's does where the number does not fit after the text: the dots and the number go down to the next line ([§4.4](#s44tocbreak)). `false` breaks inside the text, as before 17.3.1. |
| `docx4j.convert.out.fo.wordLayout.hyphenationZone` | `false` | `true` enforces `w:hyphenationZone` as the largest gap tolerated before hyphenating, which is what docx4j did to 17.0.5. Measured against Word, the zone never fires (§4.7). |
| `docx4j.convert.out.fo.wordLayout.justifySoftReturn` | `true` | A justified line that ends in a soft return (`w:br` with no type) is justified, as Word justifies it unless `w:compat/w:doNotExpandShiftReturn` is set (§4.2). `false` restores 17.0.5's behaviour, which was the flag-on behaviour for every document. |
| `docx4j.convert.out.fo.wordLayout.emptyLineAfterBreak` | `true` | A `w:br` whose new line holds nothing that paints still takes a line box, as Word gives it (&sect;2.5). `false` restores 17.0.5's behaviour. |
| `docx4j.convert.out.fo.wordLayout.emergencyBreak` | `true` | A word too long for a line of its own is broken inside it, at the last character that fits, as Word breaks one (§4.3). `false` paints it whole, off the page, as FOP does. |
| `docx4j.convert.out.fo.wordLayout.emergencyBreakTolerance` | `72` | How far past the measure, in points, such a word may run before it is broken. 8 is worth about +0.004 of mean line parity but breaks three documents' page counts, whose columns we size wrongly (§4.3). |
| `docx4j.convert.out.fo.wordLayout.seamBreak` | `true` | A word split across two runs at a hyphen (`foo-` in one `fo:inline`, `bar` in the next) may break after the hyphen, as Word breaks it: FOP flags the penalty it puts at such a seam like a hyphenation point, so it is never taken with hyphenation off ([§10](#s10inlineseam)). `false` leaves the seam to FOP. |
| `docx4j.fonts.wordLineMetrics.deviceGrid` | `false` | Deprecated (17.3.9). `true` rounds a font's single line height to 1/600 inch, which the round dpiaudit shows Word does not do ([§2.1](#s21device)): leave it off. |
| `docx4j.convert.out.fo.deviceResolution` | unset (300) | The resolution, in dots an inch, of the device Word is taken to draw on ([§2.1](#s21device), `DeviceResolution`): 300, the printer Word's reference PDFs were made on, or 600, what most Windows machines draw at (Microsoft Print to PDF does). Under the Windows target, setting it has the page painted on that device's dots where the renderer has a paint grid: text at its size to the nearest dot, a border's ink in whole dots, each baseline on a dot; unset, the page is painted at layout precision as before. Under the Mac target the grid is Word for Mac's own, 300, whatever this says. It moves no line: Word's layout does not follow the printer. |
| `docx4j.convert.out.fo.wordLayoutFixups` | `true` | The DOM pass over the generated FO (`WordLayoutFixups`): Word's spacing edge rules, the line-box attributes, exact-height rows, anchored pictures, text boxes. `false` gives the FO docx4j 17.0.4 produced. |
| `docx4j.convert.out.fo.glyphWidths.round` | `true` | Glyph advances are rounded to the nearest 1/1000 em, as Word measures and as Word's own PDFs record them; FOP truncates them, which runs every line it measures up to 0.1% narrow ([§10](#s10advances)). `false` leaves FOP's width table - and the `/Widths` written from it - alone. |
| `docx4j.convert.out.fo.kerning` | `false` | `false`: fonts are declared unkerned, with a kerned twin that only the runs Word kerns are sent to (§5.4). `true`: every font kerns, as before 17.0.5. |
| `docx4j.convert.out.fo.ligatures` | `false` | `false`: Latin runs asking for neither ligatures nor kerning are set in a `+noliga` declaration to which FOP applies no OpenType feature (§5.5). `true`: FOP's own behaviour, GSUB `liga` everywhere. |
| `docx4j.convert.out.fo.tables.shortfallByText` | `true` | Where a content-sized table's minima do not fit the width it has, each column keeps its cell margins and any picture and the shortfall comes out of the text, in proportion ([§6.5](#s65shortfall)). `false` scales every column in proportion, as 17.1.0 did. |
| `docx4j.convert.out.fo.tables.refitGridByContent` | `true` | An autofit table whose cached `w:tblGrid` is beyond `GRID_OVERHANG_LIMIT` and whose measured minima do not fit the column either is laid out on those minima, squeezed as above, rather than on its grid scaled ([§6.5](#s65shortfall)). `false` scales the grid, as 17.1.0 did. |
| `docx4j.convert.out.fo.tables.minimumAtBreakOpportunities` | `true` | The autofit sizer takes a column's minimum to be its widest run between the **line manager's break opportunities** - UAX #14 as FOP applies it, with Word's solidus rules - so a URL is measured to its `?` and its hyphens, where it will be broken ([§6.3](#s63breaks)). `false` measures the widest white-space-delimited token, as 17.1.0 did. |
| `docx4j.convert.out.fo.tables.refitStaleGrid` | `true` | A table every cell of which states a `w:tcW`, of auto width, whose `w:tblGrid` cannot be a layout of those widths (a column 1.2x wider than its preference though its content needs less) is laid out on the preferences as Word lays it out - each column's maximum its preference, its minimum its content, the slack shared by what the preference is above the minimum ([§6.3](#s63stalegrid)). `false` keeps the grid, as 17.1.0 did. |
| `docx4j.convert.out.fo.wordLayout.dumpAutofit` | unset | A file to which the column sizer appends one record per table - the minima, maxima, preferred widths and floors it measured, the width it fitted them into and what it chose - for the harness's `ShortfallFit`. Unset, nothing is written; set, the output is unchanged. |
| `docx4j.convert.out.fo.tables.position` | `true` | A floating table's `w:tblpPr`: the grid edge at `tblpX`/`tblpXSpec`, and a page- or margin-anchored table which opens its section placed absolutely (§6.8). `false` lays every table out in the flow, as 17.0.5 did. |
| `docx4j.convert.out.fo.frames.position` | `true` | A paragraph whose `w:framePr` is anchored to the page or to the margin is lifted into a positioned block-container, and the flow keeps the band of a frame no text may run beside (§9.5). `false` lays every framed paragraph out where it falls, as 17.0.5 did. |
| `docx4j.convert.out.fo.floats.wideBoxAsObstacle` | `true` | On a renderer with `obstacle-keep-on-page` (docx4j-fo-renderer 2.12-docx4j.5): a wrapped box at a paragraph offset whose band clears the column (top and bottom, or square with under 18pt on each side) is an anchored obstacle at its offset, however low under its anchor, which the renderer keeps on its page as Word does (§9.2). `false`: a wide square box reserves its offset and height in the flow, and a box whose offset with its height passes the body's height is drawn where that lands, unwrapped. No effect on another renderer. |
| `docx4j.convert.out.fo.floats.narrowBoxAsObstacle` | `true` | With the above: a box with room for text beside it is kept on its page too (a square picture or shape is marked; a narrow square text box, and a wide one with room beside it, become the obstacle), as Word keeps it (§9.2). On since 17.3.9 on docx4j-fo-renderer 2.12-docx4j.5 (off until then: r157 didn't lay these out as Word does). `false` writes such a box as before. |
| `docx4j.convert.out.fo.pictures.float` | `true` | Whether a picture Word wraps text around may be an `fo:float`. `false` lays such pictures out in the flow (no text beside them, but immune to the FOP float defect, §10). Text boxes are never floats whatever this says. |
| `docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage.ImageMagickExecutable` | unset | Names an ImageMagick/GraphicsMagick executable. Set, a picture FOP cannot paint (EMF) is converted to PNG and painted; unset, its space is reserved but it is not drawn (§9.4). |
| `docx4j.convert.out.fo.pictures.convertDensity` | `300` | Pixels per inch that converter rasterises a metafile at. |
| `docx4j.fonts.altName.enabled` | `true` | Whether a font this machine does not have may be resolved through the `w:altName` its own font table gives it (§5.1). `false` goes straight to the class-based fallback. |
| `docx4j.convert.out.printHiddenText` | `false` | Hidden text (`w:vanish`) is not rendered and takes no space, as Word prints it. `true` renders it. PDF and HTML. |
| `docx4j.convert.out.fo.pgNumType.oddEvenParityFix` | `true` | A section whose `w:pgNumType/@w:start` FOP has to clamp (0, which XSL-FO forbids) gets its ODD and EVEN page-master alternatives swapped, so the headers land on the side Word puts them (§7). |
| `docx4j.convert.out.fo.mirrorMargins` | `true` | `w:settings/w:mirrorMargins`: each page master gains a mirrored twin, chosen on even pages, whose left and right margins are the other way round (§7). |
| `docx4j.convert.out.fields.docPropertyCachedResult` | `true` | A `DOCPROPERTY` keeps the result the document cached, which is what Word paints until the field is updated (&sect;7). `false` evaluates the property. Also HTML. |
| `docx4j.convert.out.fields.dateCachedResult` | `false` | `true` paints a `DATE` or `TIME` as the result the document stores rather than from the clock, so that a conversion is reproducible and a comparison against a Word PDF cut on another day does not differ on every dated line ([§7](#s7storedfields)). Only those two: `PAGE`, `NUMPAGES`, `SECTIONPAGES`, `PAGEREF` and `PRINTDATE` are evaluated whatever this says, as Word evaluates them whatever its update setting. Also HTML. |
| `docx4j.convert.out.fields.dropResultlessIf` | `true` | An `IF` field with no `w:fldChar w:fldCharType="separate"` has no result and paints nothing, its branches being field instruction (§7). Also HTML. |
| `docx4j.convert.out.fields.formFieldResults` | `true` | A legacy form field paints the state its `w:ffData` holds: a `FORMDROPDOWN` the `w:listEntry` its `w:result` selects, a `FORMTEXT` with nothing typed into it its `w:default` ([§7](#s7formfield)). `false` paints nothing, as before 17.1.0. Also HTML. |
| `docx4j.convert.out.fo.wordLayout.boundKeepChains` | `true` | A `keep-with-next` chain taller than a page has its keeps reduced to a finite penalty, so the breaker may break inside it as Word does, instead of FOP running the whole chain off the bottom of one page ([§3](#s39keepchain)). |
| `docx4j.convert.out.fo.wordLayout.keepChainPenalty` | `900` | The penalty such a keep is reduced to, against FOP's infinite 1000: high enough that the breaker still keeps the blocks together wherever they fit. |
| `docx4j.convert.out.fo.wordLayout.keepChainTolerance` | `3.0` | How many times the page a keep chain must exceed before it is bounded. The flow-level height sum over-estimates what the page must hold, and a chain 12% over is one Word fits ([§3](#s39keepchain)). |
| `docx4j.convert.out.fo.tables.rowKeepWithNext` | `true` | A table row whose first paragraph (first cell) carries `w:keepNext` is written with `keep-with-next="always"` on the `fo:table-row`, so it keeps with the next row and, on the last row, keeps the table with the paragraph after it ([§3](#s39rowkeep)). `false` leaves the keep on the cells' blocks alone, as 17.1.0 did, where FOP drops it at the last row. |
| `docx4j.convert.out.fo.tables.hideMark` | `true` | A cell with `w:hideMark` whose last paragraph paints nothing takes no line for it: the row is as tall as its margins and borders, as Word sizes it ([§6](#s6hidemark)). `false` gives the mark its line, as 17.1.0 did. |
| `docx4j.convert.out.fo.wordLayout.keepBreakOnlyParagraph` | `true` | A paragraph of one or two `w:br` and nothing that paints is marked `keep-together.within-page="always"`: Word's widow control cannot split a two- or three-line paragraph, where FOP breaks between the nested blocks the breaks are written as ([§3](#s39brkeep)). `false` leaves it breakable, as 17.1.0 did. |
| `docx4j.convert.out.fo.wordLayout.pageBreakParagraphLine` | `true` | A paragraph holding only a page break keeps the line before its break, sized by its mark, at the foot of the page it is on; where the page has no room for it the line goes to the next page and the break to the one after ([§3.3](#s33line)). On since 17.3.1 (off until then: over the corpora it cost more pages than it gave while the differences it rides on were docx4j's). `false` folds the paragraph into what follows. |
| `docx4j.convert.out.fo.wordLayout.tableTakesPageBreak` | `true` | A break-only paragraph followed by a table gives its break to the table, which starts at the top of the page as Word's does, rather than keeping the paragraph's line there ([§3.3](#s33table)). On since 17.3.1, with continuous sections' margins and the page-break line Word's. `false` keeps the line. |
| `docx4j.convert.out.fo.wordLayout.restartParityBlankPage` | `true` | In a document with different odd and even headers, a nextPage section restarting its folio at the parity of the page before it gets a blank page between, as Word's does (an oddPage or evenPage one always does) ([§7](#s7parity)). `false` leaves it out. On since 17.3.1 (CR-031 phase 1). |
| `docx4j.convert.out.fo.wordLayout.pageMasterByContent` | `auto` | A merged run of continuous sections whose top or bottom margins, or header or footer distances, differ gets a page master per part, and each page takes the masters of the section owning its first line, as Word gives it ([§7](#s7pagemasters)). `auto` does so where the FO renderer chooses page masters by content (the docx4j FO renderer's capability `page-master-by-content`, fork CR-017); `false` never; `true` writes them whatever the renderer, which ignores what it does not know. |
| `docx4j.convert.out.fo.measuredRegionExtents` | `auto` | Header and footer extents are measured by the FO renderer from each master's static content (`fox:extent="measured"`), and the extent pre-pass is skipped ([§7](#s7measured)). `auto` does so where the renderer has the capability `measured-region-extents` (fork CR-018); `false` always runs the pre-pass; `true` asks whatever the renderer, which on one that does not measure leaves the body under the header. |
| `docx4j.convert.out.fo.fieldErrors` | `en` | What a REF or PAGEREF field whose bookmark is missing prints: Word's English error text (`en`), or `cached`, the field's cached result, as 17.1.0 to 17.3.0 did ([§4.4](#s44missingbm)). |
| `docx4j.jaxb.mc.preferChoice` | `wps wpg wpc` | The `mc:Choice/@Requires` prefixes we claim to be able to draw; the first `mc:Choice` naming only those wins over the `mc:Fallback`, as it does in Word. `wps wpg wpc` since 17.3.7 (CR-080 D12, D13); empty always takes the fallback, the default until 17.3.6 (§1.3). Also HTML. |
| `docx4j.fonts.runFontSelector.trimUnpreservedWhitespace` | `true` | The leading and trailing white space of a `w:t` with no `xml:space="preserve"` is dropped, as Word drops it (§1.3). Also HTML. |
| `docx4j.convert.out.fo.hyphenate` | unset | Overrides the document's own `w:autoHyphenation`: `true` hyphenates every paragraph that does not suppress hyphenation, `false` hyphenates nothing. Unset, the document decides (§4.7). |
| `docx4j.convert.out.fo.revisions.colour` | `fixed` | The colour tracked changes are drawn in, where they are drawn (the markup view): `fixed`, insertions blue and deletions red as before, or `byAuthor`, each author's in that author's ink as Word prints them, with moved text struck through or underlined twice ([§11](#s11revisions)). The reference `docx4j.properties` sets `byAuthor`. Also `FOSettings.setRevisionColour`. |
| `docx4j.convert.out.fo.revisions.changeBars` | `true` | Word's bar in the margin beside each line a tracked change touches ([§11](#s11revisions)), on the docx4j FO renderer (capabilities `anchor-positions` and `page-overlays`); `false` draws none, as before 17.3.9. Also `FOSettings.setChangeBars`. |
| `docx4j.convert.out.fo.decorationRules` | `font` | Underlines and strikethroughs placed and weighted from the font, as Word draws them, and double ones drawn double, where the FO renderer can (capability `decoration-rules`; [§11](#s11revisions)). `renderer` leaves them to the renderer's own rule, as before 17.3.9. |

**A cell's margins where its row splits across pages** (17.3.2, `cellPaddingAtRowBreaks`). Word lays
the continuation of a split row out as a cell of its own, top margin included: on 11657 the step from
the repeated header row to the first body line is 20.19pt on every page, a continued row's included,
where FOP's was 18.71. XSL-FO discards padding at a break unless its conditionality is retain, and FOP
honours that only on `padding-before`, not on `padding-top` (measured), so every cell's padding-top is
written as padding-before with retain. The bottom margin is not retained: Word does not keep it at
every split (gate b206: 11657 -55, 12363 -8), though it refuses to start a row whose first line would
not fit with the margin below it (11657's page 30), a rule left to the renderer.

<a id="s16settings"></a>
### 1.6 Settings sensitivity

Which `word/settings.xml` settings each rule here is sensitive to, and which of them docx4j
reads, is audited in [word-layout-settings.md](word-layout-settings.md) - the `w:compat`
flags one by one, the `w:compatSetting` names, and the top-level children, with the
compatibility-mode bundle each flag's default comes from.

**The policy is: a rule keys on the flag, and the compatibility mode supplies the flag's
default where the document does not state one - which, measured, is "off".** The settings
document's §2 tabulates what Word *writes* at each mode, and 17.1.0 measured that neither
half of that implies a behaviour: a mode-11 corpus document which omits
`useWord2002TableStyleRules` from an otherwise complete Word-2003 compat block has Word
applying the modern table style rules to it, and so do two more which *state* the flag.
So every legacy flag defaults off, and the three rules keyed on one that a real document
states - `growAutofit`, `useWord2002TableStyleRules`, `forgetLastTabAlignment` - were
measured and unkeyed again ([settings §4(e)](word-layout-settings.md)). The rules that do
read a flag are `doNotExpandShiftReturn` (§4.2), `noTabHangInd` (§4.4),
`allowSpaceOfSameStyleInTable` (§3.5 - resolved, but measured to change nothing in Word 365), `splitPgBreakAndParaMark` and
`suppressSpBfAfterPgBrk` (§3.3); the last two have defaults which are themselves
measurements of Word 365.

`org.docx4j.model.CompatibilityOptions` is the single implementation of that resolution -
built once per conversion, hung on the conversion context, and passed into
`WordLayoutFixups` beside `HyphenationSettings` - so §2 of the settings document has
exactly one place in the code. A flag stated as
`w:val="0"` beats the mode default; a flag not stated at all does not (the three states
of `CT_OnOff` that `BooleanDefaultTrue.isVal()` cannot report on its own). Flags the FOP
layout managers need travel to them as `docx4j:` attributes on `fo:root`, as the
hyphenation settings do (Appendix).

The rules below name the flag they key on where they have one. Everything else the audit
lists as IGNORED is a behaviour docx4j implements one way and a flag that would change it,
which is a measurement waiting for a Word golden rather than a rule.

The foreign attributes the layout managers read are in the namespace
`http://docx4j.org/fop/word-layout`, registered with FOP by `WordLayoutElementMapping` so
that FOP keeps them rather than rejecting the FO. They are written only when the installed
`FopFactoryCustomizer` reports that namespace, so `wordLayout=false` leaves the FO free of
them. They are listed in the appendix.

---

## 2. Line height and leading

### 2.1 The pitch of a single-spaced line

Word's "single" spacing is neither 1.2 x the font size (XSL-FO's `normal`) nor the
ascender/descender FOP places its own baselines from. It is GDI's text metric height plus
external leading, from the font's `hhea` and `OS/2` tables:

```
tmHeight          = usWinAscent + usWinDescent
tmExternalLeading = max(0, (hhea.ascender - hhea.descender + hhea.lineGap) - tmHeight)
single            = (tmHeight + tmExternalLeading) / unitsPerEm * fontSize
```

Verified against Word 365: Liberation Serif 13.80pt at 12pt, Carlito 13.44pt at 11pt,
Liberation Sans 11.52pt at 10pt, DejaVu Sans 11.64pt at 10pt. `org.docx4j.fonts.
WordLineMetrics` computes it; the pitch agrees with Word's to 0.05pt over four fonts and
five multiples. Sizing lines as a percentage of the block's font size instead (12pt single
came out at ~11.7pt) put 15-20% more lines on a page than Word has.

<a id="s21grid"></a>**Word's `single` is a whole number of 1/600 inch, and ours is not**
(measured 17.1.0, **not** applied by default). Word lays a page out in 600 dpi device units
- its A4 page is 595.32 x 841.92pt, which is 4961 x 7016 of them - and a single line is a
whole number of them. All four of the `line-auto` golden's fonts confirm it, and the
arithmetic above is 0.001 to 0.021pt short of every one of them:

| font / size | exact | Word | units |
|---|---|---|---|
| Liberation Serif 12 | 13.7988 | **13.80** | 115 |
| Carlito 11 | 13.4277 | **13.44** | 112 |
| Liberation Sans 10 | 11.4990 | **11.52** | 96 |
| DejaVu Sans 10 | 11.6406 | **11.64** | 97 |

Half a unit goes to the even one. What `w:spacing` then makes of `single` is **not** rounded
again: Word's own pitch inside one paragraph alternates between the two units either side of
the exact value - Liberation Serif 12pt at `w:line="276"` is 115 x 276/240 = 132.25 units
and the golden's four pitches are 15.96 / 15.84 / 15.87 / 15.84, averaging 15.8775 against
the exact 15.87 - so it is the accumulated *position* Word rounds, not the pitch. (Rounding
the pitch as well was tried and is worse again: it moved a page break in this very probe.)

<a id="s21device"></a>**What follows the printer, and what does not (17.3.9).** The round
dpiaudit (`word_dpi_audit_probes.py`, 2026-12-14) ran five documents on the 300 dpi FX
DocuPrint C2255 (the printer of every golden here), on the 600 dpi Microsoft Print to PDF and
on Word for Mac:

| | 300 dpi | 600 dpi | Word for Mac |
|---|---|---|---|
| drawn size of 8 / 9 / 10 / 14 / 16pt text | 7.92 / 9.12 / 10.08 / 13.92 / 16.08 | 8.04 / 9.00 / 9.96 / 14.04 / 15.96 | as 300 |
| ink of a `w:sz` 12 / 18 / 24 border | 1.44 / 2.16 / 2.88 | 1.44 / 2.16 / 3.00 | as 300 |
| dot leader pitch, Times New Roman 11 / 12 | 2.88 / 3.12 | 2.76 / 3.00 | 2.750 / 3.000 |
| dot leader pitch, Aptos 10 / 11 / 12 | 2.88 / 3.12 / 3.36 | 2.88 / 3.12 / 3.48 | 2.857 / 3.142 / 3.427 |
| two pitches of 7pt Aptos (single 8.545) | 8.40, 8.64 | 8.52, 8.52 | 8.40, 8.64 |
| a row under cell margins 0 to 144 twips | - | within 0.15 of 300 | within 0.15 |

So: **text is drawn at its size to the nearest dot** (a half up: 9pt is 37.5 dots at 300 dpi
and drawn 9.12); **a border is inked in whole dots**, cut down (3pt is 12.5 dots at 300 dpi,
2.88; 25 at 600, 3.00), and what follows it is placed by its exact width at either
resolution (a `w:sz` 3 border is Word's quarter-point line on both, 0.24, which is not the
grid's doing); **a dot leader steps the dot's advance at the drawn size, to the nearest dot**
(Times New Roman 11 is drawn 11.04, its dot 2.76: 11.5 dots at 300 dpi, so 12, 2.88; 23 at
600, 2.76), and Word for Mac steps the advance at the stated size on no grid; **each line is
drawn on a dot** - and **a line's height is not rounded**. That last is the layout's, and it
settles the question above: fifty lines down da04's first page, in ten sizes of two faces,
Word's paragraphs are where the exact heights put them to within a dot on all three (rms
0.09pt at 300 dpi, 0.06 at 600, 0.14 on the Mac), where heights rounded to the 300 dpi dot
leave them up to 1.0pt away (rms 0.51; rounded up or down, 5 to 6pt). The table of 13.80 /
13.44 / 11.52 / 11.64 above reads drawn distances as heights. Cell margins do not follow the
printer either ([§6.2](#s62grid) stands).

docx4j: `docx4j.convert.out.fo.deviceResolution` (§1.5, `DeviceResolution`) names
the device. It moves no line. Under the Windows target, set, the page masters ask the
renderer's paint grid (fop/CR-085) for that device's dots, which draws sizes, border ink and
baselines as Word does on it (da05's thirty sizes and da01's borders are Word's numbers at
300 and at 600, on the renderer that has the grid; the lines of a double border at 600 dpi
are 1.48 where Word's are 1.44); unset, nothing is asked, as before. Under the Mac target
the grid is asked at 300 always. The leader's step is the renderer's: docx4j tells it the device's dot
(`docx4j:leader-grid` on the root, `LeaderGrid`; fork fop/CR-089) - under the Windows target
always, 0.24pt unless the property says otherwise, since where a leader's dots fall is
layout; `none` under the Mac target. On that renderer da02's pitches are Word's on all
three: 2.88 / 3.12 / 3.36 / 2.88 / 3.12 at 300 dpi, 2.88 / 3.12 / 3.48 / 2.76 / 3.00 at 600,
2.856 / 3.142 / 3.428 / 2.750 / 3.000 for the Mac (Aptos 10, 11, 12, Times New Roman 11,
12); without it the renderer steps the stated size's advance on a 1/300 inch grid (Times New
Roman 11: 2.64). A run still opens 2.5 to 4.8pt later than Word's, a dot or two fewer
(`DeviceResolutionPdfTest`). Word's comment-markup geometry (`MarkupGeometry`, `BalloonPlacement`) is measured
at 300 dpi only and does not follow the setting.

<a id="s21decoration"></a>**An underline and a strikethrough are ruled from the font's own
figures, on the device's dots (measured 17.3.9; not drawn so yet).** CR-100 phase 7's marks
probe (Liberation Serif 12pt, inserted text underlined and deleted text struck; Word for
Windows on the 300 dpi C2255, round gold-n11, and Word for Mac 16.115.3), each rule against
its line's baseline:

| | font figure | at 12pt | Word draws |
|---|---|---|---|
| underline's top, below the baseline | `post.underlinePosition` 123/2048 | 0.721 | 0.72 (3 dots) |
| strikethrough's top, above the baseline | `OS/2.yStrikeoutPosition` 420/2048 | 2.461 | 2.40 (10 dots) |
| thickness | `post.underlineThickness` 100/2048 | 0.586 | 0.48 (2 dots) |
| thickness at 24pt (an insertion in the bars probe) | | 1.172 | 1.20 (5 dots), from 1.44 |

Each is taken **to the nearest dot** (the 24pt thickness is 4.88 dots and drawn 5; a border
is cut down, this is not), and it is the rule's **top** which is placed, not its centre.
Word for Mac's rules look different - the underline from 1.20, the strike from 3.12 - and
are the same rule: the Mac has no Liberation Serif and set the probe in Times New Roman,
whose underline position is 223/2048 em (1.307pt, 5.4 dots: 1.20) and whose strikeout
position 530/2048 em (3.105pt, 12.9 dots: 3.12 - the reading which says nearest, where
Liberation Serif's 10.25 dots could be either); both 0.48 thick. Moved text's double strike
is two rules of the single's thickness one thickness apart about the single's centre (tops
2.88 and 1.92 above the baseline; the Mac's 3.60 and 2.64). Its double underline is two
rules of one dot with their tops 5 dots (1.20) apart, the first 0.48 below the baseline in
Liberation Serif, one dot above the single's top, and 0.72 in the Mac's Times New Roman, two
above: how the first is placed one size of each face does not say. XSL FO has no property
for any of this: the renderer rules a decoration, from the face it draws the text in, and
Apache FOP and the docx4j FO renderer to r142 use their own placing (12pt Liberation Serif:
underline from 1.13, strike from 3.69, 0.32 thick). It is asked of the renderer, which has
the device's dots from the page's paint grid (`TextDecorationRulePdfTest`, waiting on it).
Not measured: 600 dpi; a face which is drawn in a substitute whose figures differ from the
document font's (Word rules by the font it draws); Times New Roman's 530 is from its
published tables, not read from the Mac's file.

`docx4j.fonts.wordLineMetrics.deviceGrid=true` applies the rounding (deprecated in 17.3.9:
see above), and it is **off by
default**. 0.02pt a line is smaller than what the rest of the layout still gets wrong, and
moving it changes which line falls at a page bottom: measured over the 156 documents of the
hardest corpus, rounding cost 124 matched lines (54491 -> 54367 of 71610), took the median
document from 0.9065 to 0.9035, and lost 0.146 on one seven-page document whose page breaks
it flipped. Worth revisiting once page breaks are not already decided by other errors.

### 2.2 `w:spacing/@w:lineRule`

- **`auto`**: `single` x `w:line`/240.
- **`exact`**: `w:line`/20 pt, whatever the font.
- **`atLeast`**: the larger of `single` and `w:line`/20 pt.

### 2.3 Where the leading goes

For an `auto` multiple, Word puts everything beyond the single-spacing pitch **below** the
text and **drops it at the bottom of a page**: the last line of a page fits if its text box
does, and a page's first line starts with its ascent. Measured: Word let 10.4pt of an
11.6pt leading hang below the bottom margin. FOP centres the leading, so with 1.5 or double
spacing the page's last line moved to the next page and every baseline sat half a leading
out.

Each paragraph block carries `docx4j:line-box` (the text box), `docx4j:baseline` (ascent +
external leading) and `docx4j:line-rule`. `WordLineLayoutManager` makes each line that box
and emits the leading as glue after the break possibility that follows the line, so FOP's
page breaker discards it when it takes the break; `WordFlowLayoutManager` moves a
paragraph's last leading behind the break the flow adds after the block, and
`WordListItemLayoutManager` does the same for a list item (FOP's list-item manager
otherwise folds that glue into its boxes, so the last bullet of a page would not fit when
its text does). Result: baselines within 0.1pt of Word's on every prose probe, median
0.02pt, from a median of -1.4pt.

For **`exact`**, the baseline sits 0.80 of the way down the line, whatever the face and the
text's size, and the line is clipped to it (round exactgrid, 2026-12-14: Aptos, Calibri, Times
New Roman, Arial, Cambria, Courier New, Georgia and Segoe UI, text 8 to 24pt on lines of 12 to
36pt, a line shorter than its text and a line of mixed sizes alike; and in compatibility modes 11, 12
and 14 as in 15, round exactcompat; `ExactLineBaselinePdfTest`). Word's long runs of exact lines drift
down about 0.007pt a line (29 exact 24pt lines: +0.20); docx4j's lines are the stated height (not built).
Until 17.3.9 docx4j took the face's `usWinAscent / (usWinAscent + usWinDescent)`, which agrees
only for a face whose ratio is near 0.80 (Liberation Serif 0.81, on which it was fitted). For **`atLeast`**, a shortfall goes above the text. An
`auto` multiple below 1 shrinks the box from the top. (`line-exact-atleast` within 0.1pt,
from a 0.75pt median and 4.6pt maximum.)

### 2.4 A line's height comes from the runs on it

Word sizes a line from the largest ascent and the largest descent among the runs on it, not
from the paragraph's font: a line holding a 24pt run in a 10pt paragraph is 27.6pt
(`line-mixed` within 0.4pt, was 5.8), a footnote's first line is sized by the 11pt number
it holds (`footnotes` within 1.6pt, was 4.8), and a line holding only a picture is the
picture's height with no descent (`image-inline` within 0.3pt, was 2.9). A raised or
lowered run counts its full height, not its shifted height. Each run's `fo:inline` carries
Word's pitch for its own font and size, and the line manager takes the maximum; a line with
no runs takes the paragraph's font.

<a id="s24pic"></a>The line box the line manager works from is written by
`applyBlockLineHeight`, which sizes it from the **text** runs on the line - so a paragraph
whose only content is a picture had none at all, and the line manager then left the line
to FOP, which puts the paragraph font's descent below the picture. Measured on a real
document: a 67.5pt logo above a 14pt paragraph put the next baseline at y=298.2 against
Word's 293.9. `WordLayoutFixups.imageOnlyLineBox` gives such a paragraph the picture's own
height as its line box (an *inline* picture only: one about to be lifted into a positioned
container takes no line of its own, and its paragraph gets the paragraph mark's line,
[§2.5](#s25)).

<a id="s24picbox"></a>**And the rule applies even where the paragraph already has a line
box.** `applyBlockLineHeight` very often writes one for such a paragraph - from the run the
picture sits in (a picture inside a run which carries `w:i` gets an `fo:inline` with a
line-height of its own), or from the paragraph mark - and `imageOnlyLineBox` used to skip
any block which had one, i.e. exactly the paragraphs the rule was written for. The
picture's line then came out as the paragraph's height *plus* the picture. Measured:
a 125.04pt picture in a block of `line-box="13.799pt"` put every line of the document a
flat **+4.8pt** below Word's (207.0 against 211.8) with x exact to 0.1pt - 13.799 - 11.203
is 2.6pt of added descent, plus rounding. The larger of the two now wins, the baseline
sits at the foot of the box (which is how the line manager knows the line has no descent
at all), and **the paragraph's line-spacing multiple does not apply to the picture**: with
`line-box="13.428pt" line-height="20.142pt"` around a 269.68pt diagram, the extra leading
was half the *picture* - the caption after it at y=515.8 against Word's 383.2, **+132.6pt**
- and `mutool draw -F trace` counted two diagrams on each of Word's pages 65-67 against one
on each of ours; 88 Word pages came out as 105, and are 83 now. The multiple is only
cancelled where there is one to cancel (a `line-height` beyond the box); a single-spaced
paragraph's `line-height` is its box, and raising that grew a header holding a picture by
10.3pt, which re-centred the picture in its vertically-centred cell 5.1pt below Word's.

<a id="s24picmult"></a>**The multiple still adds its own leading, though - `(m - 1)` times
the paragraph font's *natural* pitch.** Measured on `picture-header-cell`: an 11pt
paragraph (natural pitch 13.428pt) at `w:spacing w:line="276" w:lineRule="auto"`
(m = 1.15) holding a 24pt picture puts the next baseline 40.1pt below the previous one,
against 26.1 for the same picture on an exact 12pt line - so its line is 26.0pt =
24 + 0.15 x 13.428 (2.01). Cancelling the multiple outright gave 24.0 and 37.8, 2.3pt
short of Word on every such paragraph. The line box stays the picture (that is what tells
the line manager the line has no descent) and the leading is carried as the `line-height`
the manager reads as a factor over it.
An **exact** line rule still clips a picture as it clips anything else. A block whose only content is a
`external-graphic` taller than its own line box occurs in 142 documents of the three
corpora, 961 blocks.

<a id="s24piconly"></a>**What else may be on a picture-only line.** A **space leader** - a
tab, or the leader §4.5 writes for leading whitespace - reserves width and paints nothing,
and an **anchored** picture is about to be lifted out of the flow altogether, so neither is
on the line and neither makes it taller than the picture. Both used to disqualify the
paragraph. Measured on a body paragraph of [anchored 62.25pt logo][1.7pt tab][inline 25.5pt
logo], with `w:pgMar w:top="584"` (29.2pt): Word's first baseline is **63.1** - the
paragraph is exactly the inline picture's 25.5pt - where ours was 66.8, the picture plus the
13pt run's descent and line gap; it is 63.0 now. A leader that does paint (dots, a rule)
still disqualifies the line, and where the anchored picture is the paragraph's only one the
rule still does nothing (the paragraph gets the mark's line, [§2.5](#s25)).

**A picture's size is fractional.** `wp:extent` is in EMU, and 12700 EMU is exactly one
point, so a picture Word sizes at 857250 EMU is 67.5pt. docx4j wrote `content-height` and
`content-width` with `Integer.toString`, which threw the fraction away - "67px", which FOP
reads as 67pt at its default 72dpi - and everything below the picture moved up half a
point. 291 such attributes in 75 of 156 corpus documents. The size is now written in
points, with its decimals.

<a id="s2grid"></a>**A section's line grid (`w:docGrid w:type="lines"` or `"linesAndChars"`)
sets its lines on the grid's pitch, and `w:beforeLines` / `w:afterLines` are spacing in lines**
(17.3.9). Measured on the round tier2 (`word_tier2_probes.py` t2g01 to t2g05, Word 365 for
Windows 2026-12-13, Word for Mac within 0.25pt; Aptos, whose single line is 12.21 at 10pt, 14.65
at 12pt and 17.09 at 14pt). Baselines in points from the page's top:

| probe | shape | Word | docx4j until 17.3.9 | docx4j 17.3.9 |
|---|---|---|---|---|
| t2g01 | `w:docGrid w:type="lines" w:linePitch="360"`; pairs of 10pt then 14pt paragraphs: single, at least 12pt, exactly 15pt | 10pt 113.06 131.09, 149.09 167.09, 184.85 199.75; 14pt 216.55 234.55, 252.55 270.55, 286.90 301.78 | as t2g03 | 113.14 131.14, 149.14 167.14, 184.39 199.39; 216.45 234.45, 252.45 270.45, 286.39 301.39 |
| t2g02 | the same, `w:type="linesAndChars"` | as t2g01 to the hundredth | as t2g03 | as t2g01 |
| t2g03 | the same, no grid (the control) | 106.34 118.61, 130.85 142.85, 157.73 172.61; 188.93 206.23, 223.27 240.31, 256.15 271.03 | 106.36 118.56, 130.77 142.98, 157.33 172.33; 188.94 206.03, 223.12 240.21, 255.69 270.69 | unchanged |
| t2g04 | grid lines, `w:linePitch="400"`; a single-spaced line, then `before=240 beforeLines=0`, `before=0 beforeLines=100`, `before=480 beforeLines=50`, `after=480 afterLines=50`, a single-spaced line | 117.14 150.77 193.97 227.11 250.39 281.86 | 108.23 134.88 151.85 192.82 209.79 250.75 | 117.11 150.70 193.86 227.03 250.20 281.78 |
| t2g05 | the same paragraphs, no grid | 108.26 134.93 163.97 186.77 203.83 226.87 | as for t2g04 | 108.23 134.88 163.85 186.82 203.79 226.75 |

- **Lines of automatic or at-least spacing are a grid line high**, the 10pt and the 14pt alike:
  18.0 from baseline to baseline at pitch 360, where they are 12.2 and 17.1 without the grid.
  **The text is in the middle of its line**: the first 10pt baseline is 12.2 below its line's
  top, (18 - 12.21) / 2 + its 9.39 ascent.
- **A multiple scales the grid line**: the probes' 12pt title at 1.16 lines takes 20.85
  (18 x 1.158), its baseline 14.42 below the page's top margin, (20.85 - 14.65) / 2 + 11.27;
  at pitch 400 it takes 23.17 (t2g04, 87.62).
- **Lines of exact spacing are as without the grid**, 14.9 apart, their baseline 12.0 below the
  line's top.
- **`w:beforeLines` / `w:afterLines` above 0 are the space**, in hundredths of a line, whatever
  `w:before` / `w:after` say; at 0 the points apply. **A line is 12pt without a grid** (t2g05:
  the gaps come to 12, 12, 6 and 6pt) **and the grid's pitch with one** (t2g04: 12, 20, 10 and
  10pt). docx4j read the points alone (24pt where Word has 6).

`XsltFOFunctions.applyDocumentGrid` sets the line-unit spacing and stamps the pitch on the
paragraph's block; `WordLayoutFixups.snapLinesToGrid` makes the block's line-height and line
box the grid line and lowers its baseline by half of what the line has over the text's own
box, under the at-least rule, so that a taller run still makes its line taller.
`DocGridAndLineUnitsPdfTest`. Not measured, built as the rule gives them: text taller than
the pitch (the next whole number of grid lines), and a multiple below 1 (left as it is). **Not
built:** a
line holding a larger run or a picture (it grows by that run's own box, not to the grid),
footnotes, `w:type="snapToChars"`, a grid with no `w:type` (taken as none, for the line unit
too), the characters of `linesAndChars`, and the page's foot, where a line is said to be let
in if its text fits though its grid line does not. `w:snapToGrid="0"` leaves a paragraph off
the grid, as the markup says (not measured).

**A table cell's paragraphs are on the grid where the document says
`w:compat/w:adjustLineHeightInTable`**, and not otherwise (the second not measured). Corpus
ndb 2cf5d3545b is a one-page Japanese form made of tables, `w:docGrid w:type="linesAndChars"
w:linePitch="398"`, with the setting: Word's lines in its cells are 19.92 apart (144.58,
164.50, 184.42 ..) and its last line is at 789.17. With no grid docx4j's last line was at
668.11; with the body's paragraphs alone on the grid, 687.24 (gate x746, the one document
down: 0.4898 to 0.4694); with the cells' too, 790.84, and every line of the page within 2.8
of Word's. `DocGridInTableCellTest`.

The same document's **original** (before Word's re-save) stayed down in gate x748 for a reason
of its own: its docDefaults name the East Asian font natively, `ＭＳ 明朝`, where the re-save
writes `MS Mincho`, and under the native name docx4j had no Word line metrics for it - the line
was the substitute face's own, 20.1pt at 11pt for MS Mincho's 14.1, which the 19.9pt grid made
two grid lines (39.8; a text box's title 10pt low). A CJK font's native name now resolves to
the family the metrics table has (`RunFontSelector.lineMetricsFamily`,
`LineMetricsNativeCjkNameTest`), and the original renders as the re-save does.

Seen in the same probes: Word sets an exact line's baseline 12.0 below the top of a 15pt line
for 10pt and for 14pt Aptos alike - 0.80 of the line - where docx4j placed it by the face's
ascent and descent (0.769 for Aptos: 11.54). Now 0.80 for every face (§2.3, round exactgrid).
A `w:docGrid` with no `w:type`, or type `default`, is no grid: its lines and its line units
(`w:beforeLines`, 12pt) are as without one (exactgrid gn01 to gn03).

<a id="s25"></a>
### 2.5 The paragraph mark

Word ignores the paragraph mark's size when sizing the lines of a **non-empty** paragraph
(a 36pt mark on a 12pt paragraph used to give 36pt lines). An **empty** paragraph keeps the
mark's font and size, and is one line high.

<a id="s25brline"></a>**A `w:br` whose new line holds nothing that paints still takes a
line** (17.1.0) - the same rule one level down. `BrWriter` writes a line break as a nested
`fo:block line-height="0pt" linefeed-treatment="preserve"`, so where what follows on the new
line is empty (an empty run, a field with no result) nothing sizes the line and the 0pt
line-height stands. Measured on a paragraph reading
`555 test <br/> asfdsdfsdf <fld/> <br/> <fld/> <br/> <fld/> <br/> <fld/>` whose fields have
no result: Word runs y=200.7 to 293.9 - **six line boxes** - where ours ran 200.5 to 247.3,
three lines and 46.5pt lost. Such a break's own block gives up its 0pt line-height, so it
measures the paragraph's line box like any other line. (Putting content on the new line
instead does not work in both pathways: where the break's block is a direct child of the
paragraph's, which is the XSLT pathway's shape, a space there is an anonymous block of its
own and the default white-space treatment drops it against the linefeed the break itself
is.) A break immediately followed by **another** break is already right and is left alone -
the postprocessor takes the 0pt line-height off the second of a contiguous pair.
`docx4j.convert.out.fo.wordLayout.emptyLineAfterBreak=false` restores 17.0.5's behaviour.
**748 such breaks in 50 documents of the three corpora.**

<a id="s25bronly"></a>**A line holding only a line break is as tall as the break's run makes
it; a break ending a line that text or a picture sizes adds nothing; a paragraph of spaces
only, or of breaks only, has its paragraph mark's line** (17.3.9). Measured on the round tier2
(`word_tier2_probes.py` t2b01 to t2b06, Word 365 for Windows 2026-12-13, Word for Mac within
0.25pt); Normal is Aptos 12pt (single line 14.65, ascent 11.27, descent 3.38), 1.16 lines
(16.97) unless stated. Baselines in points from the page's top:

| probe | shape | Word | docx4j until 17.3.9 | docx4j 17.3.9 |
|---|---|---|---|---|
| t2b01 | single-spaced 12pt paragraph: text, a break in a 24pt run, another, text; then a paragraph | 108.26 / 152.21 / 166.85 | 108.23 / 137.53 / 152.18 | 108.23 / 152.18 / 166.83 |
| t2b02 | the same, the breaks in 8pt runs | 108.26 / 132.77 / 147.41 | 108.23 / 137.53 / 152.18 | 108.23 / 132.65 / 147.30 |
| t2b03 | a paragraph of five spaces in a 24pt run, its mark 12pt, between two paragraphs | 108.26 / 142.13 | 108.24 / 159.14 | 108.24 / 142.17 |
| t2b04 | the same, the spaces in an 8pt run | 108.26 / 142.13 | 108.24 / 136.52 | 108.24 / 142.17 |
| t2b05 | a paragraph holding only a break in a 24pt run, between two paragraphs | 108.26 / 176.21 | 108.24 / 193.08 | 108.24 / 176.11 |
| t2b06 | a 60pt inline picture, a break in a 24pt run, text; then a paragraph | picture to 156.97; 170.69 / 187.49 | 177.74 / 194.71 | unchanged |

- t2b01: 43.95 from the first line to the third = the first line's descent (3.38), a **24pt
  line** (29.30) and the 12pt ascent (11.27). The first break, which ends the line of text,
  leaves that line's baseline and height alone; the middle line, which holds only the second
  break, is that break's run's. t2b02: 24.51 = 3.38 + an **8pt line** (9.77) + 11.27 (24.41;
  Word 0.10 over), so the line is *shorter* than the paragraph's own. docx4j gave the middle
  line the paragraph's 14.65 in both. The second of two contiguous breaks is the block that
  makes the line between them; `WordLayoutFixups.breakOnlyLineHeights` gives it the paragraph's
  line-height scaled by its run's size over the paragraph's.
- t2b03 = t2b04 exactly, 33.87 = two 12pt lines (33.94): **the spaces' run does not size the
  line, the paragraph mark does**. docx4j sized the block by the run holding most of its
  characters, the spaces': a 24pt line (50.90) and an 8pt one (28.28). Corpus 3115 opens with
  such a paragraph, one 22pt space on an 11pt mark: Word draws the space 10.4 below the top
  margin, an 11pt line's ascent. (Its `EMPLOYMENT HISTORY` paragraph, an 11pt and a 14pt space
  for which "the first of two equal runs wins" was written in 17.3.0, has an 11pt mark too.)
- t2b05: 67.95 = the paragraph before's 5.70 below its baseline, a **24pt line at 1.16**
  (33.94), a **12pt line** (16.97) and the ascent (67.87): the break's line at its run's size,
  then the mark's line at the mark's. docx4j drew both at 24pt (84.84); its stylesheet
  exporter drew one.
- t2b06 is **not** a break rule: the break adds nothing to the picture's line in Word or in
  docx4j (the break's block is 0pt high). Word's 13.72 from the picture's foot to the next
  baseline is the 12pt ascent and 2.45, the extra of a 12pt line at 1.16 (2.32), where docx4j
  has 20.77: the 1.16 applied to the picture's 60pt (9.50). That is the picture-line rule of
  t2p01 to t2p03 (Word's line below a 72pt picture at 1.0 / 1.15 / 2.0: 14.64 / 16.80 / 29.28;
  docx4j 14.65 / 25.96 / 90.03), left to it.

A paragraph "of spaces only" holds U+0020 and nothing else that is content: no text, tab,
picture, field or break of another kind (`XsltFOFunctions.holdsOnlyBlanks`); it is sized as an
empty paragraph is. Not measured, and left as they were: spaces at the *end* of a line of text
in a larger run; a paragraph of no-break spaces; a break-only line under exact or at-least
spacing, or in a run of another face than the paragraph's (the size is scaled, the face's own
line not looked up); the empty line after a paragraph's last break where the paragraph has
text (it is still the break's run's, not the mark's); and a break whose following line holds an
empty run or a field without a result (that line is the paragraph's, as below).
`docx4j.convert.out.fo.wordLayout.breakOnlyLineHeight=false` turns the break-line sizing off.
`BreakAndSpaceOnlyLinesPdfTest`.

A break which clears floats (`w:br w:clear="all"`) is no different, though its
block goes and the paragraph is split at it: the paragraph's line before the split is the
break's and takes its run's height, the continuation the mark's. Corpus real3 11257 has a
paragraph holding only such a break in an 11pt Arial run, its mark 12pt Times New Roman, at
1.5 lines: Word has 657.8 from the line before it to a caption 39 paragraphs on, which is an
11pt line (18.97) and a 12pt one (20.70), 657.87, where docx4j had two 11pt lines (656.14)
and 17.3.9's first build two 12pt ones (659.59; gate x740, the one document down).
`WordLayoutFixups.clearBreaks`.

"Empty" means *nothing on a line*, not "no runs": a paragraph whose runs came to no inline
content gets the same line. Two shapes reach the FO as a block FOP can build no line area
from - a run holding only an empty `w:t`, and a run whose only content is an anchored
picture or a text box, which is lifted out into a positioned container. Measured: a
document whose first body paragraph holds only a `wrapNone` anchored picture had every line
15.44pt (that block's own line height) above Word's, and a table whose three spacer rows
each hold one paragraph with an empty `w:t` lost 33.7pt of Word's row height at the third
line of the document. `WordLayoutFixups` gives such a block the same
`white-space-treatment="preserve"` space a run-less paragraph gets; it already carries the
mark's font and line-box attributes. A paragraph all of whose runs and whose mark are
hidden text still gets no line ([§9.3](#93-hidden-text)).

**And a run takes no size from the mark either** (17.1.0). A `w:r` with no `w:rPr` gets no
`font-size` of its own in the FO - the XSLT pathway does not even wrap it in an
`fo:inline` - so it inherits the block's, which starts as the paragraph's effective size
(docDefaults, then the paragraph style's `w:rPr`). That was right until
[§2.4](#24-a-lines-height-comes-from-the-runs-on-it) replaced the block's size with the
dominant run's, at which point the sizeless runs silently changed size with it. Word does
not: a run takes its size from the style chain, and the mark's `w:rPr` sizes the mark alone.
Measured on a corpus header of [115.8pt picture][45 spaces][24pt text] whose mark carries
`w:sz="48"`: Word's spaces are 45 x 2.5 = 111.6pt and ours were 45 x 5.42 = **244.1**, which
wrapped the heading, made the header two lines on every page, and made 8 Word pages 10 of
ours. The block still takes the dominant run's size for its lines; its children keep the
size they were measured at.

<a id="s25emptyfont"></a>**An empty paragraph is measured in its paragraph mark's font.**
The block's content is a single space standing for the mark, and the font for it was asked
for with that space as the sample - but `RunFontSelector` adds a space to whatever span it is
building without ever firing a font action (a space belongs to the run it falls in), so for
text that is *only* a space there is no span and no font, and the block went out with no
`font-family` at all. FOP's initial value for the property is `sans-serif`, which its base-14
collection answers with **Helvetica**: that measured the line and was written into the PDF.
Measured on a document whose first paragraph is empty, its line box is **10.2pt short** of
Word's and every line of page 1 carried the -10.2 (Word 143.1 / 340.7 / 472.9 against 132.9 /
330.5 / 462.9). **137 of the three corpora's 449 renders referenced base-14 Helvetica** (121
of them drawing nothing but blanks in it), every one of the 137 has such a block, and 465 of
465 of those blocks carried no `docx4j:line-box` either, since the line-box pass has no font
to read metrics from. A whitespace-only sample now falls back to a character the selector
does act on (`XsltFOFunctions.resolveFontFamily`, `EmptyParagraphFontTest`).

A separate base-14 fallback, **Times**, is what FOP renders a `font-family` it cannot resolve
in. Across the same 449 documents exactly one document font name reaches it - a corporate
sans whose `w:altName` is itself absent and whose name matches none of `FontFallback`'s class
keywords, so it gets no class default, and whose own theme names it, so even the last-resort
document default is circular. A measured substitute for it is
[held back](#s5nokia). The other 17 documents drawing base-14 Times draw it inside `<svg>`,
where Batik resolves the AWT logical family `Dialog` itself and docx4j's mapper is never
consulted.

### 2.6 Superscripts and subscripts

`w:vertAlign` is drawn at 65% of the run's size, raised by 0.36 of that size, or lowered by
0.16 for a subscript (measured). The FO root carries
`line-height-shift-adjustment="disregard-shifts"`, because FOP otherwise grows the line by
the shift - one footnote reference made its line 8-10pt taller.

### 2.7 Line height when a substitute renders the font

Word takes `usWinAscent`, `usWinDescent` and `lineGap` from **the font the document
names**, installed or not. A metric-compatible clone matches in advance widths but not
always vertically: Caladea's single-spacing factor is 1.300 to Cambria's 1.172, DejaVu
Serif's 1.164 to Symbol's 1.225, Cousine's 1.133 to Consolas's 1.171. Sizing lines from the
substitute made every heading, bullet and code line drift.

docx4j therefore ships the vertical metrics of **512 Microsoft font families**,
`org/docx4j/fonts/word-line-metrics.properties` in docx4j-core, which `WordLineMetrics`
consults before the physical font's own tables. One line per family:

```
family = unitsPerEm;usWinAscent;usWinDescent;hheaAscender;hheaDescender;hheaLineGap[;eastAsian[;sTypoAscender;sTypoDescender;sTypoLineGap]]
```

The seventh field flags an East Asian family (its line is 1.3 x the usWin box). Fields 8-10
are present for a family whose Regular face sets OS/2 `fsSelection` **USE_TYPO_METRICS** and
whose typo box differs from its usWin box: Word lays such a font out on the typo box. Measured
on Aptos from Word's own PDF: 13.45pt at 11pt, its typo box 2500/2048, where the usWin rule
gives 14.13 - 0.7pt a line. Twenty-seven of the 512 families are of this kind (Aptos, Georgia
Pro, Bierstadt, Seaford, Montserrat, Cambria Math, ...); `WordLineMetrics` applies the same rule
when it reads a physical font's own file. Cambria Math joined them in 17.3.1: it is the second
face of `cambria.ttc`, and the pass that read the flag (`etc/GenWordLineMetricsTypo`) read only a
collection's first face, Cambria, which does not set it. On its usWin box (5.58 em) a line
holding a Cambria Math run - an equation, or a symbol set in the font - was 117pt tall at 21pt;
on the typo box (1.17 em) three corpus documents reach Word's page count (7320 86 to 85, 5604 8
to 7, 3640 37 to 33) and 4957 comes a page closer (64 to 63 against 60). It is the typo box and not the hhea box: Bierstadt (typo 2462,
hhea and usWin 2341) steps 13.20pt at 11pt in Word's PDF, the typo rule's 13.22 and not 12.57
(the `line-box-typo-metrics` golden). And the bit is honoured whatever the OS/2 table's version:
DokChampa sets it in a version 3 table, where the specification does not define it, and Word
steps it at 14.79, its typo box, not the 21.31 of its usWin box.

Keys are lower-cased and taken from both the legacy family name documents use in
`w:rFonts` (name table id 1, e.g. `calibri light`, `aptos display`) and the typographic
family (id 16). The table was read from the font files of an Office 365 installation
together with Office's downloaded cloud fonts (`FontCache/CloudFonts`), where Microsoft
365's current default fonts live.

So the line manager can apply this per run, the run font selector stamps the document font
on each span (`docx4j:font`): a run of Tahoma set in Arimo keeps Tahoma's line height. A
font that cannot be read at all falls back to a factor of 1.2, FOP's `normal`.

<a id="s27alias"></a>**A document font in neither the table nor the machine** falls back to
the physical substitute's own metrics, and those are not the metrics of the font it stands
in for. Measured on a 9pt single-spaced Helvetica document: Word's line pitch is 10.34pt
(1.149 em) and docx4j's was 12.89pt, +24.6% on every line, 249 reference lines against our
320, five Word pages against six. The 12.89pt is Arimo's OS/2 `usWinAscent`/`usWinDescent`,
2136/797 over 2048 units, a factor of 1.432; Arial's are 1854/434 with a 67-unit external
leading, 1.150 - which is what Word gives Helvetica, because Windows substitutes Arial for
it. So the rule is not "use hhea when the win metrics look large": it is that Word uses the
metrics of the font it substitutes, and `WordLineMetrics` therefore carries a short list of
such aliases (Helvetica and Helvetica Neue take Arial's row). A font with no entry and no
alias still takes the physical font's, which is all there is to go on.

A document which declares its own alias in `w:altName` (§5.1) adds one of these too: where
that alias is what resolves the font, Word is using the alternate font outright, so the
line metrics are the alternate's.

<a id="s27face"></a>**A bold (or italic) run's line is the family's, not FOP's face height
(17.3.1).** Each run's span carries Word's pitch for its document font as `line-height`; where
that equals the block's, the line manager took it for an inherited value and scaled FOP's content
height for the run by the block's box. FOP's content height comes from the face's typo metrics,
and those differ by face where the win and hhea metrics do not: Liberation Serif Bold's
`sTypoAscender` is 1387 to the Regular's 1420, so a line of bold runs only was 1829/1862 of the
box. Measured on the `line-box-bold-run` probe (corpus documents 4025, 13321): Liberation Serif
12pt lines all in bold pitch 13.80 in Word as regular ones do (15.84 at 1.15), where docx4j's
were 13.55 (15.59); mixed lines matched already. A span naming its document font
(`docx4j:font`) now takes the block's box under auto spacing; atLeast keeps the old path. The
attribute is read off the innermost inline of the element's position chain
(`WordLineLayoutManager.innermostForeignAttribute`): the element's own layout manager is the
outermost inline's once positions are wrapped. Gate b146: 2600 +64 lines (+80 in real-c2), 3653 +9,
8132 +8, 5320 to Word's 2 pages; 9698 -87, its bold title now pitching 16.1 as Word's does
(15.8 before), and 5041, 3229 and 7639 move a knife-edge break each (7639 one page short of
Word's 34). (A 2.5pt offset on 9698's title, read here before, was pdftotext's `yMin`: the
baseline less the embedded face's ascent, Times New Roman's in Word's PDF and Tinos's in ours.
On baselines the title is at 214.66 against Word's 214.63, and its body within 0.2pt.)
`BoldLineHeightTest` (fails on the old code: 13556 against 13799).

<a id="s27split"></a>**...and the line's split into ascent and descent is the document font's
(17.3.1).** The same pass splits each run's pitch by the ascent share of the font its span names
in `docx4j:font`, read since 17.3.1 off the innermost inline; it had been read off the outermost,
found nothing, and taken the substitute's own share. An element naming no document font, in the
block's own font - the block's text, a bookmark's empty `fo:inline` - takes the block's split,
which is the document font's; the substitute's is not (Nimbus Sans Narrow's 0.7917 against Arial
Narrow's 0.8166), and beside a run naming Arial Narrow the line took one's ascent and the other's
descent, 0.51pt over Word's box at 18pt (corpus document 9623, its headings and running head).
Gates b155 and b156: 6251's pitch 11.50 to Word's 12.00 (median dy -0.85 to -0.35, and a knife-edge
line, -4), 12363, 6115 and 9919 +1. The lookup alone had also brought 9919 to Word's 87 pages, but
with its contents lines 27.7pt apart where Word's are 22.4, a wrong pitch standing in for
something else; the block's split takes it back. `BookmarkLineHeightTest` (fails without the
block's split).

### 2.8 List labels

Word raises a list item's first line by the amount the label's ascent exceeds the text's -
**unmultiplied** (the paragraph's line multiple is not applied to it) and **ignoring the
label's descent**. Measured: a Symbol bullet on Calibri 11pt makes the line 16.04pt rather
than 15.44pt; a Courier New `o`, whose descent exceeds Calibri's but whose ascent does not,
leaves it at 15.44pt. The label block gets the combined box and baseline, and the body
block carries `docx4j:label-ascent` for the line manager to add after the multiple.

<a id="s28against"></a>**What the label's ascent is measured against** is the paragraph's
own ascent - the `docx4j:baseline` the exporter wrote from the document font's metrics, and
the value it measured the label against - and not the ascent the line's runs report at
layout time, wherever the line is the paragraph's own size. The two differ when a
substitute renders a run whose document font the span does not name: the run's ascent is
then the substitute's share of its pitch, which is smaller than Word's for the font it
stands in for (Arimo 0.728 against Arial's 0.815), so a label set in the very font of the
text looked a point taller than its line and every numbered paragraph grew by that much.
Measured on a corpus contract in Arial 10pt with 6pt before and after: Word's gap from the
last line of one item to the first line of the next is 17.52pt (11.52 + 6.00) and ours was
18.51pt, over 89 such boundaries; the item's first line was 12.505pt where its other lines
were 11.499pt. A line of *smaller* runs than the paragraph's is genuinely shorter than the
paragraph's ascent, and the label does raise that one, so the rule applies only where the
line's box is the paragraph's (`docx4j.convert.out.fo.wordLayout.labelAscentAgainstBaseline`,
on by default; CR-001 batch 40, scored +8 documents on Word's page count over the three
corpora with nothing worse).

<a id="s28cut"></a>**Under an auto multiple below 1 the label is cut with its line (17.3.1).**
A multiple below 1 takes its shortfall off the top of the line (`applyLineBoxHints`), and Word
takes the same off the label: an item's first line is as short as any other. Measured on the
`list-label-line-multiplier` probe (corpus document 3493): numbered and bulleted items of
Liberation Serif 11pt at `w:line="180"` auto have Word's first lines 9.48pt like every line,
where docx4j gave the label its whole 10.27pt ascent over the cut 7.11pt baseline, +3.2pt an
item; at 240 the two agreed. `applyLineBoxHints` records the cut (`docx4j-autocut`, the natural
ascent less the baseline) where it computes it, and `listLabelLines` takes it off the label's
ascent; recomputing it there from metrics could invent a cut at a multiple of 1 where a
substitute's metrics differ from the document font's. `WordLayoutFixupsTest`.

<a id="s28def"></a>**Which level definition the label comes from.** A numbering instance may
carry a level definition of its own (`w:num/w:lvlOverride/w:lvl`, ECMA-376 17.9.8), which
replaces the abstract one; docx4j read the **abstract** level only, so an override's
`w:ind` was lost. Measured on a document whose `w:num` 32 overrides ilvl 0
with `<w:ind w:left="397" w:hanging="113"/>`: Word puts the bullet at 14.2pt and the item's
text at 19.85pt, where docx4j had no list indent at all to work from, fell back to the
paragraph's tab stops and gave the label a width of **453.6pt** - the list text then ran off
the page and Word's two pages came out as four. Where the override states no indent the
abstract level's stands. 20 documents
of the three corpora carry a `w:lvlOverride/w:lvl` at all.

<a id="s28pstyle"></a>**A numbering level belongs to one paragraph style, and numbers only that style.**
The owner is the style the level's `w:pStyle` names (ECMA-376 17.9.24), else - where the
level names none - the **first paragraph style in styles.xml** whose own `w:numPr` names it.
Where the numbering reaches a paragraph through any *other* style's `w:numPr`, Word paints no
label at all and does not count the paragraph. Measured on `numbering-label-ilvl0`, whose
level 0 of numId 20 is linked to the style `NumLinked`: a paragraph using a second style which
carries the same `w:numPr` gets no number from Word, and the next paragraph of the list is
numbered 6 where docx4j had counted it and reached 7. Taken apart on
`numbering-linked-level-other-style`, `numbering-unlinked-level-claim` and
`numbering-shared-abstract-styles` (2026-10-18, goldens
in `docx4j-layout-fidelity/goldens/word`, the documents in core-tests' `LevelOwnerTest`):
the other style is unlabelled whether its `w:numPr` states `w:ilvl 0` or no `w:ilvl`, before
the owner's first paragraph as after it, and through a second `w:num` on the same
`w:abstractNum`; of two styles on a level that names none, the first in styles.xml numbers,
whatever the names, whichever the document uses first, and even when no paragraph uses it;
the owner is a level of the `w:abstractNum`, not of a `w:num`: a second style using its own
`w:num` over the same abstractNum is unlabelled, linked level or not, and even where that
`w:num` overrides the level with a `w:lvl` of its own (`w:lvlOverride`; the override's label is
never drawn, and Word's re-save writes the owner's `w:pStyle` into the override too);
a style which a level names but whose `w:numPr` names another level is read at its
`w:numPr`'s level (`w:ilvl`, else 0), not at the naming level as 17.9.24 has it, so it is
unlabelled where that level is another style's. A style based on the owner, a style at a level
nobody else carries, and a paragraph's **own** `w:numPr` (direct formatting is never
suppressed; the first probe's numId 22, linked to a style nothing uses, prints "1.") are
numbered. Word's re-save shows the model: it writes the owner into each level's `w:pStyle`,
takes the `w:numPr` out of every other style and writes the level's indent into it instead -
so **the unlabelled paragraph keeps the level's indent** (left 720 hanging 720: Word wraps the
probe's line at 36pt), the style's own `w:ind` over it as for a numbered paragraph
(`numbering-label-ilvl0`'s second style states `w:ind left 0 firstLine 0`, so its lines start at
the margin, x=72.0). `Emulator.levelStyleId` and `Emulator.styleLinkedElsewhere` (the owner
of a level naming no style since 17.3.4); the effective indent already carries the level's;
the FO writer tells direct and style numbering apart by whether the `w:numId` came from the
paragraph's own `w:pPr` (`XsltFOFunctions.numberFor`), and HTML already passed the direct
value.

<a id="s28effind"></a>**The label sits on the *effective* indent**, which style resolution
has built from the level's `w:ind`, the paragraph style's own and the paragraph's direct
formatting, in that order of precedence. The FO writer used the **level's** indent with the
paragraph's direct one over it, so a style stating a `w:ind` beside its `w:numPr` lost it:
measured on `numbering-label-ilvl0`, whose style carries both through `w:basedOn` as
`w:ind w:left="227" w:hanging="227"`, Word draws the label at x=72.0 and the wrapped line at
83.3 where docx4j used the level's 720/360 and drew them at 90.0 and 108.0.

It applies to a paragraph's **own** `w:numPr` as well. A gate which sent a direct `w:numPr`
to the level's indent instead was carried through several rounds of 17.1.0 because the
effective indent was wrong on two documents; the cause is
[the rule below](#s28lvlpstyleind) - `NumberingDefinitionsPart.getInd` read a *style-linked*
level's indent from the style it names rather than from the level, so a style the paragraph
does not use reached its effective indent. With that fixed the effective indent is right in
both, measured glyph by glyph: on a level whose own `w:ind` is 198/198 beside a `w:pStyle`
naming a List Bullet style whose `w:ind` is `left="0" firstLine="0"`, Word draws the bullets
at x=79.46 and docx4j now at 79.40, where the style's indent has no hanging indent at all,
so the label column fell back to the default tab stop and put the bullet at 13.05; and on a
level with no `w:ind` of its own, where the paragraph style's applies, Word puts the label at
27.12 and its text at 32.90 against our 27.25 and 32.90 exactly, where the level's (absent)
indent had given 13.05 and 34.35. The change moved four documents of the three corpora, two
of them 21pt of x closer to Word.

The paragraph's direct `w:ind` is merged over the result by `StyleUtil`/`Indent` attribute by
attribute, except that `w:firstLine` and `w:hanging` are one property, so a `w:ind` stating
only `w:left` leaves an inherited hanging indent exactly where it was - which is Word's own
rule, since its Paragraph dialog offers "Special: (none) / First line / Hanging" rather than
two boxes. `IndMergeTest` records it.

<a id="s28lvlpstyleind"></a>**A level's own `w:pPr/w:ind` is the level's indent**, and the
paragraph style its `w:pStyle` names does not supply one in its place (ECMA-376 17.9.24: a
`w:lvl/w:pPr` states the properties applied to a paragraph *at this level*; the `w:pStyle`
only links the level to a style). `NumberingDefinitionsPart.getIndFromLvl` read the linked
style first, which put that style's `w:ind` into every paragraph whose own `w:numPr` named
the numbering - measured above. Where the level states no indent of its own the linked
style's is still used, which is what this did from 2.7. `StyleLinkedLevelTest`.

**`w:numId 0` takes the level's `w:ind` with its label** (ECMA-376 17.9.18). That rule was
written for 17.1.0 and never fired: `StyleUtil.apply(NumPr, NumPr)` writes into the
destination object, so the inherited `w:numPr` it read to find the level had already become
the `w:numId 0`. On the probe, a paragraph switching its numbered style's numbering off
kept a 567-twip hanging indent Word does not draw.

<a id="s28rpr"></a>**A level's `w:rPr` formats the number alone** (ECMA-376 17.9.24); the
paragraph's text is formatted by the paragraph. docx4j wrote the level's rPr on the
`fo:list-item-body` as well as on the label, so a level `<w:b/>` made the whole paragraph
bold - measured on a real document, Word draws the number in Tahoma-Bold and the text after
it in Tahoma on one line, and reading the level's rPr for both cost that document 0.074 of
line parity. Only the label carries it now; the body keeps the **paragraph mark's** rPr,
which is what it had before any level rPr was read. Merging the two for the label is
unchanged - the level's, with the paragraph mark's applied over it, the font excepted (it
comes from the numbering, since anything else would change the bullet). The other order
was tried against the corpora and dropped: it cost three documents 0.002 to 0.065 of line
parity and two of them their page count, and gained nothing.

<a id="s28ind"></a>**A partial `w:ind` merges with the level's, attribute by attribute.**
A paragraph stating only `<w:ind w:right="22"/>` keeps the level's `w:left` and
`w:hanging`; the paragraph's own values win where it states them (`IndentRightTest`).
**Where the level has no hanging indent** the label's width does come from the paragraph's
tab stops, and there a `w:val="clear"` entry is not a stop at all - it removes an inherited
one (ECMA-376 17.3.1.37) - and `w:tabs` need not be in position order: the nearest stop past
the label is taken, cleared entries skipped.

<a id="s28lgl"></a>**`w:isLgl`** (Word's "Legal style numbering") displays the levels a
number **inherits** in decimal, whatever their own `w:numFmt`, at whatever level it is
stated; the level carrying it keeps its own format (Word's built-in Article/Section
numbering, whose ilvl 1 is `decimalZero` with `w:isLgl`, prints "Section 1.01" - the
`IsLglTest` docx). docx4j honoured it at ilvl 1 only, and rewrote `%1` alone: measured on a
document whose abstractNum carries `<w:isLgl/>` at ilvl 1, 2 and 3 with `w:lvlText`
`%1.%2.` and `%1.%2.%3.` over an `upperRoman` ilvl 0, Word prints "3.6.2." where docx4j
printed "III.6.2.", so every second- and third-level heading failed to match.

<a id="s28inline"></a>**A centred or right-aligned numbered paragraph** is laid out by Word
as **one line, number included**: the number, the `w:suff` separator, and the text are
centred (or right-aligned) together. An `fo:list-block` cannot do that - it puts the label
in a column of its own at the list's start-indent - so such a paragraph is written as a
plain `fo:block` with the number as an `fo:inline` at the head of it
(`XsltFOFunctions.createInlineLabel`), the block keeping the list's own geometry: it begins
at the level's number position (`w:left` less `w:hanging`) and its first line is not
indented again. The separator is `w:suff` (ECMA-376 17.9.29): a tab, which is an
`fo:leader` of the level's hanging width less the label's measured width, so that the text
starts at the level's text position; a space; or nothing.

Measured on three corpus documents. On a centred TOC entry in a 4920tw cell Word puts "1."
at x=**129.4** and the entry's text at **147.5** - 18.1pt apart, the level's 18pt hanging
indent - and the three entries' first lines all share one centre, 198.6, which is the
centre of the whole cell rather than of the cell less the list indent. docx4j put every
label at the cell's content edge, x=**90.0**, while centring the text alone: -39.4, -26.0
and -77.8pt on the three labels. On a right-aligned Cyrillic heading the label was
**152.1pt** left of Word's, and in a third document's table cell 5.2pt outside the page's
own left margin. Left-aligned and justified paragraphs keep the hanging-indent geometry,
where the label does stand at the list indent.

<a id="s28wide"></a>**A label wider than the hanging indent** does not overprint the text:
Word keeps the label's natural width and sends the text to the first tab stop past it (or,
per `w:suff`, one space past it, or straight after it). Measured on a document whose
paragraphs are `<w:ind w:left="40" w:hanging="6"/>` with a `<w:tab w:val="left"
w:pos="358"/>` and a `(%1)` label: Word draws "(" at x=56.66, "2" at 60.02, ")" at 65.54, a
space at 68.90 and the text's "M" at **72.98** - the 358tw stop - where our 0.3pt label
column produced "(M2i)tverpachtet". The label column
(`provisional-distance-between-starts`) is therefore the hanging indent only where the
label fits inside it; otherwise it is what `w:suff` says, on the same crude label-width
estimate the no-hanging case already used. 10 documents of the three corpora have a label
column under 5pt.

**That is the first line's alone** (17.3.9): the lines after it stay at `w:ind left`, the hanging
indent being the paragraph's whatever the label's width. Measured on the `list-label-width`
golden (Word for Windows; "Section 1 of the Annex" at 11pt in `w:ind left 720 hanging 360`): the
label at 90.05, the first line's text at 216.10 (the default stop at 2880) and the three lines
after it at **108.05**; and on a bench redline (a1899173ff, Word for Mac; a 14pt "5.1", 19.5pt
wide, in left 735 hanging 375): 88.80, 142.80, then **107.55**. docx4j had the whole body at the
stop, re-wrapped the paragraph (the probe was at 81% of Word's lines; the redline's next item
took a line more and its pages ran 24 to 60pt off). So where there is a hanging indent and the
suffix is a tab, the label column is the hanging indent and the body block's `text-indent`
carries the first line to the stop (`XsltFOFunctions.wideLabelFirstLineAdvance`). A `w:suff` of
space or nothing keeps the widened column (not measured with a second line).

**In a cell narrower than the stop** (round `labelcell`, 17.3.9: one-cell tables of 64 to 180pt
of text, labels of 18, 41 and 75pt of Arial 10, five indent shapes, modes 14 and 15; Word for
Mac, the same at both modes in all 90 pairs; Word for Windows staged, not yet run) the stop
stands:

- The tab goes to the next stop past the label - the 36pt grid from the cell's text edge, or
  the paragraph's own stop - **whether or not the stop is inside the cell**. (The real2 9838
  golden, Word for Windows, has an empty numbered paragraph's mark at a stop past its cell.)
- The first line takes as many characters of the first word as fit between the stop and the
  cell's right edge, and **one where none fits or the stop is past the edge**: `T` at the stop,
  outside the cell (and outside its clip: the glyph is in the PDF's text and not on the page),
  then `11a T11b` at `w:ind left`. The word is broken at the character; it does not go to the
  next line whole, though it would fit there.
- **A label wider than the cell stays on one line** ("Clause N18.10.1", 74.5pt, in 64pt), and
  the text still starts on that line at the next stop.

docx4j read the same in 150 of the 180 cases before any change: the stop past the edge and the
single character there are what its `text-indent` and the renderer already give. Of the other
30, 18 were a label wider than its cell, which wrapped at its space and put its second line
over the paragraph's; the label's block is now `wrap-option="no-wrap"`. Ten are the first word
where part of it fits after the stop (8pt of room for a 22.8pt token): Word breaks it after
the `T`, docx4j sets it whole over the cell's edge, since the emergency break
("The emergency break", below) waits for a word an inch over its measure; that is the renderer's, and is left
until Word for Windows has been read. Two are near-ties in the lines after (a line holding six
tokens in Word and five in docx4j, in 130pt).

*And it is unconditional*, `w:compat/w:doNotUseIndentAsNumberingTabStop` notwithstanding.
That flag ("Ignore Hanging Indent When Creating Tab Stop After Numbering") would send the
text to the first real stop past the label instead, and keying the rule on it was measured
over the three corpora in 17.1.0: **all eight documents it moved got worse and none
better** - 0.922 to 0.778 of Word's lines, 0.855 to 0.702, and six more losing 0.02 to
0.04 - so Word's own PDFs of them show the hanging indent standing. See
word-layout-settings.md §4(d).

<a id="s28numid0"></a>**`w:numId w:val="0"` takes the paragraph out of the list** (ECMA-376
17.9.18), so neither the label nor any inherited left, hanging or first-line indent applies:
only a `w:ind` stated with the `w:numId 0`, or below it. The right indent stays.
docx4j suppressed the label but kept the level's indent: measured on a heading styled with
a style whose numbering (numId 2, ilvl 5) carries a 57.6pt hanging indent and which is
overridden with `<w:numPr><w:ilvl w:val="0"/><w:numId w:val="0"/></w:numPr>` and
`<w:ind w:left="720"/>`, Word draws it at x=78.5..541.2 and docx4j drew the same 462pt of
text at 20.9..483.1 - exactly 57.6pt left, on ten paragraphs.

It is not only the level's. Measured on probe `numbering-off-style-ind` (modes 12 and 15
alike, 72pt margin, 523.3pt column end): a numbered style stating left 454 hanging 454 right
57, the level 340/340, is drawn at 72.0 on both lines and ends at 520.5; the same with
firstLine 227; with the `w:ind` on the style it is based on, left 720 hanging 360, at 72.0
and 523.4; with a `w:ind` of 900/200 on a style based on the numbered one, at 72.0. `w:numId 0`
in a style does the same (a style based on the numbered one, 72.0), and a `w:ind` in that same
style stands (left 300 hanging 100: 82.1 and 87.2). A direct left alone drops the hanging (87.2
on both lines), a direct hanging alone the left (61.9, 72.0), a direct firstLine likewise (82.1,
72.0). Until 17.3.6 only what equalled the level's went, so 2_Question's own 454/454 stayed in
corpus document 4083: its header row wrapped short and stood 10pt taller, and its "you" and
"your partner" heads stood 22.9pt left of Word's. Where the style's `w:numPr` names no list the
rule does not apply; a level with no `w:ind` of its own is not measured.

<a id="s28font"></a>**A level `w:rPr` which names no font** - Word writes
`<w:rFonts w:hint="default"/>`, which says only how to choose between fonts it does not
state - leaves the label in the paragraph's own font. Reading it as a font of its own reset
the label to the document default: measured, Word draws the whole line in Arial-BoldMT
where docx4j drew the label in Tinos-Bold beside an Arimo-Bold heading.

---

## 3. Paragraph spacing at the edges

Word combines space-before and space-after by "larger of". The rules below are about where
a space is kept or dropped; all are applied by the `WordLayoutFixups` pass over the
generated FO (`docx4j.convert.out.fo.wordLayoutFixups=false` skips them).

**Page top and section start.** Word applies a paragraph's space-before at the top of the
first page of a section; XSL-FO discards space at the start of a reference area, so it has
to be put back. At a section start the first paragraph's space-before is reduced by the
space-after of the previous section's last paragraph: measured, 36pt before, after 0 / 10 /
20pt of after, gives 36 / 26 / 16pt; 6pt before after 20pt of after gives 0.

**HTML auto spacing is the exception there.** `w:beforeAutospacing` is a margin, and a
margin collapses out at the top of the body: measured on a document whose first paragraph
carries it, every line of page 1 was exactly +14.0pt (Word 73.5 / 86.7 / 98.2 / 109.7 /
121.3 / 132.8, docx4j 87.5 / 100.7 / 112.2 / 123.7 / 135.2 / 146.7) and its 9 Word pages
were 10. An explicit `w:spacing w:before` is honoured at a flow start - that is what the
`spacing-page-top` probe measures, 36pt on the first paragraph of a document - so only the
automatic value is dropped. The first flow block carried a retained space-before in 17 of
99 documents of the long-document corpus.

**A numbered first paragraph too** (17.3.1). Such a paragraph is an `fo:list-block`, and the
rule looked for the first `fo:block`, which inside a list-block is the label's, so it never
found the paragraph's spacing (it sits on the item body's block until `fixLists` moves it to
the list-block). Measured on corpus document 12301, whose flow opens with a numbered TOC
Heading of 24pt before: Word's "1 Contents" is at y=129.1 and docx4j's was at 103.5; it is
now at 127.5, and the report's ten contents pages match Word's line for line. Scored: 2422
(a numbered heading at a section start) 0.956 to 0.988, 13383 a line.

<a id="s3markafter"></a>**The previous section's last paragraph is its break paragraph, rendered or
not (17.3.1).** An empty paragraph carrying a section break gets no block (Word gives it no line,
`SectionBreakParagraphMarkTest`), so the rule read the space-after of the block before it - or of nothing, where a
table ends the section. Measured on corpus document 13383, twelve sections: one ending in an empty
Normal paragraph (after 0) after BodyText (after 6) has Word's next numbered heading (before 12)
12pt down where docx4j gave 6, and one ending in an empty BodyText paragraph (after 6) after a
table has Word's next heading 6pt down where docx4j gave 12; the two now sit at Word's offsets
(84.9 and 78.9 against 87.2 and 81.2, the 2.3pt between them and Word another matter).
`ConversionSectionWrapperFactory` records the dropped paragraph's effective space-after on the
section, and the exporter passes it to the fixup on the `fo:flow` (`docx4j-mark-after`).
`SectionBreakParagraphMarkTest`.

**Contextual spacing.** `w:contextualSpacing` (ECMA-376 17.3.1.9) zeroes the gap between
two same-style paragraphs when **either** carries it, not only on the flagged paragraph's
side: a contextual paragraph followed by a non-contextual one of the same style with 12pt
before gets no gap.

<a id="s3ctxcontainer"></a>**Contextual spacing pairs paragraphs through a borders/shading
container.** The `Containerization` preprocess puts a run of paragraphs sharing a border or
shading into one wrapper block, and the pairing above read only the wrapper's first paragraph,
so every seam inside the wrapper, and the seam from its last paragraph to the paragraph after
it, kept its space. Measured on a corpus charter whose clauses are white-shaded contextual
paragraphs: Word's pitch between them is the bare 14.6pt line, ours 24.5 - the docDefaults
10pt after - at 91 seams, and Word's 17 pages were 18. Eight corpus documents hold 465
shaded or bordered contextual paragraphs. The container's paragraphs are now read in order,
nested containers too; `syncContainerSpacing` keeps the wrapper's own copies in step.

<a id="s3ctxdefault"></a>**Two paragraphs which state no `w:pStyle` are of the same
style** - the default paragraph style - so the rule pairs them. `docx4j:pstyle` is `""` for
such a paragraph and the comparison read `""` as "unknown" and skipped it, so a document
whose paragraphs are all plain Normal never got the rule at all. Measured on a planner whose
shaded Normal cells carry `w:contextualSpacing` against 10pt of docDefaults space-after:
Word's grid of baselines is 93.9 / 103.0 / 112.3 / 121.5 where ours split into 93.6 / 102.8 /
112.0 for columns 1, 3, 5 against 92.8 / 102.0 / 111.2 for 2 and 4 - **+9.9pt** - and 37
Word pages came out as 39.

<a id="s33"></a>**Hard page breaks.** Word breaks the page **at** the break: where a
`w:br w:type="page"` follows content in its own paragraph, what precedes it stays on the
page it is on and what follows opens the next. docx4j moved the break to the front of the
paragraph (`w:pageBreakBefore`, the `w:br` dropped), which took the text before it to the
next page as well: measured with `mutool draw -F trace` on a document whose cover picture
and page break share a paragraph, Word puts the 270x225pt picture on page 1
(`transform="270 0 0 225 162.65 347.59"`) and docx4j put it on page 2 at y=80.58, so every
line of page 2 sat 268.4pt low and 54 Word pages came out as 44. 21 of 99 documents of a
corpus of long real documents hold such a paragraph. The paragraph is split in two at the
break where **`w:compat/w:splitPgBreakAndParaMark`** ("Always Move Paragraph Mark to Page
after a Page Break") resolves on, which is what Word 365 was measured doing in every mode
and so is its default in every mode ([§1.6](#s16settings)); a document stating
`w:val="0"` takes the whole paragraph to the next page, as docx4j did to 17.0.5
(`convert/out/common/preprocess/PageBreak`). Because the two halves are one
paragraph nothing is doubled between them: the first keeps the space-before and loses the
space-after, the second the other way about, and the second takes neither the numbering
label - Word numbers the paragraph once - nor the first-line indent. A `w:sectPr` belongs
to the paragraph's end, so it goes with the second half.

Both of those - the split, and the plain `w:pageBreakBefore` conversion where the break
comes first - are done by a walk which visited the **body's own children only** until
17.1.0, so a paragraph inside a `w:sdt` (a table of contents, a cover page, any building
block) was missed and its break stayed nested in an `fo:inline`, where FOP ignores it.
Measured on a document whose contents control wraps two such paragraphs: FOP laid the
paragraph's 12pt space-before down on the **previous** page and the leading block-level
child ate its first-line indent - Word's page 2 heading at `y=97.0 x=72.0` against docx4j's
`85.1 / 89.8`, and every line of that page carried the -11.9. The walk now descends into
block-level content controls; it still does not descend into a **table**, where a page
break belongs to the table (below).

<a id="s33each"></a>**Every break costs a page boundary of its own.** Where two of them
are consecutive, what lies between them - nothing but a paragraph mark - is a page with
nothing on it. Measured on `page-empty`, where Word has 13 pages and docx4j had 11:
Word gives an empty page to two `w:br w:type="page"` in one paragraph, to two paragraphs
each holding one, and to an empty paragraph carrying a **typeless `w:sectPr`** followed by
a break-only paragraph - the section break opens the page, the break paragraph's mark is
the whole of it, and its own break opens the next. The paragraph is split at each of its
breaks now (`convert/out/common/preprocess/PageBreak` used to convert the first and leave
the rest nested in an `fo:inline`, where FOP ignores them), and
`WordLayoutFixups.mergePageBreakParagraphs` folds a break paragraph into what follows it
only where that is not itself an empty break paragraph, and - for the flow-opening case -
only where what follows does not break the page on its own account (a section whose first
paragraph holds a break with text after it is split in two, and the second half carries
the one page Word gives).

**A `w:pageBreakBefore` paragraph after a page break is not one of them**: it is already
at the top of a page and Word adds none for it (`page-empty`'s S6). Reading any
`break-before="page"` on the next block as a second break cost two spurious pages of
fourteen on a corpus document whose Heading 1 style carries `w:pageBreakBefore`, and one
of seven on another. **Nor is a numbered one** (17.3.1): a numbered paragraph is an
`fo:list-block`, which the fold had not accepted, so the break stayed on the empty block in
front of it - and where the numbered paragraph breaks the page itself (a heading whose style has
`w:pageBreakBefore`), that was two breaks and a page with nothing on it. Corpus document 13347
(mode 15) has a break-only paragraph and then "2. processen" in such a style: Word's page 4,
docx4j's empty page 4 and every page after it one late; now 14 pages, Word's 14, line parity
0.944 -> 0.995 (and 9031 to Word's 4 pages, 9838 +12 lines, 6380 +27, three more gaining a few).
A numbered paragraph which does not break takes the break as a block does, with no empty line
above it. <a id="s33markline"></a>**Except where the document states
`w:splitPgBreakAndParaMark`** (17.3.1; below compatibility mode 12 in 17.3.0, for a numbered
paragraph only). There the mark moved past the break keeps its line at the top of the next page,
with its space-after, above whatever follows, and the paragraph after it is no longer first on
its page, so its space-before counts. Measured on all six corpus documents which state the flag
and hold a break-only paragraph, each of whose next page Word starts that much lower than the
fold did: 11657 (mode 11) 23pt above its contents title (the Normal mark's 14pt line and its 9pt
after) and 24.7pt above a numbered Heading 1; 4899 46pt, a 1.5-spaced mark line above a heading
whose space-before then counts; 6693 (mode 14) 12pt; 13749 13pt; 10182 11.8pt; 4712 9.3pt. Where
the document does not state the flag the mode decides, as before: below 12 the mark keeps its
line (no corpus document of mode 11 leaves the flag unstated: Word writes it with the mode), from
12 it takes none (the page-top probes, modes 12, 14 and 15). Not where the paragraph after the mark
breaks the page itself: 13749, a break-only paragraph and then one opening with a break, has its
"Change history" on the next page 13pt down, not a page holding the mark alone.
`WordLayoutFixups.markKeepsLineAfterBreak`. Gate b158: 4899 +153 lines (0.924 to 0.985), 11657 +2,
13749 +1; the others' pages start at Word's offsets with no line moving.

One corpus document disagrees with the probe and has not been reconciled: its two
consecutive break-only paragraphs cost it a page Word does not give (Word's 22 pages
became 23), while its line parity rose from 0.613 to 0.682 on the same change. Over the
three corpora the rule is a clear gain - 97 more matched lines and +0.0010 mean parity on
that corpus, a page-count match gained on another, no document regressing - so it stands,
and what makes Word skip that one page is open.

<a id="s33line"></a>**The line the break ends is on the page before it, and the
paragraph mark sizes it.** A paragraph holding only a page break is a line - the one the
break character ends - and that line belongs to the page the paragraph is on, at its foot,
where it costs nothing visible; the break opens the next page. Where the page has no room
left for the line, it goes to the next page and the break to the one after, which is a
page with nothing on it. Measured on a 7-page corpus document whose break-only paragraph
carries the Title style's 28pt mark (`w:sz="56"`, on `w:line="240"`): its page 4 ends
17.5pt short of the margin - the last line box 735.9..756.1 of a 770.1pt body - the
34.18pt line does not fit, and Word's page 5 is empty with "Reference list" opening page
6. docx4j had folded the break paragraph into the paragraph after it (the paragraph after
took the break, and the empty block went), which loses the line, and lost that page: 7
Word pages came out as 6. A paragraph holding nothing but its break is now split there
like one with text before it (`convert/out/common/preprocess/PageBreak`, for the PDF
exporter's `PP_PDF_PAGEBREAK_PARAGRAPH_LINE` feature; property
`docx4j.convert.out.fo.wordLayout.pageBreakParagraphLine`): its empty first half is the
line, on this page, and its second half - the mark, on the next - is folded into what
follows as before. Only the first half is a line: giving the second one as well cost three
corpus documents a page each at breaks ending a text paragraph (`...в более старшем
возрасте.<w:br w:type="page"/>`), whose empty continuation is that same shape and which
Word gives no line and no page. And only a paragraph with nothing after its break: one
which opens with a break and goes on with text keeps its `w:pageBreakBefore` conversion,
since splitting it put the numbering label on the empty half (a numbered corpus document
fell from 0.97 to 0.70 of line parity). An 11pt mark's 13.43pt line would have fitted that
page by 0.6pt, which is why the shape had not shown before. The `page-break-line` probe (A, B)
carries the two marks against a page filled to 25.9pt of its foot. **Word confirms the
rule**: A (11pt mark) has no empty page and B (28pt mark) has one, its page 4 empty and
"B after" opening page 5; and the probe's C and D - an empty nextPage section-break
paragraph in the same place with the two marks - have no empty page either way, so the
section-break paragraph takes no line there (the 32-page cover page in §3 has another
cause). **The rule is nonetheless off by default** (`PageBreakParagraphLineTest` turns
it on): scored over the three corpora it gave that document its page and two others theirs
(a 7-page form and an 88-page report), but cost eight documents a page or more - each a
break-only paragraph at the foot of a page which docx4j had already filled a few points
fuller than Word, so that a line Word had room for tipped over into an empty page - and
one such document three pages. Word does move the line; what decides is that the line's
cost when our page is a few points too full is a page, where the density errors it rides
on are points. It should go on once those are down. **On since 17.3.1**, with
`tableTakesPageBreak` ([below](#s33table)): with continuous sections' own margins (CR-031) and
the end-of-document break ([§3.3](#s33docend)) Word's, the two together bring ten documents to
Word's page count and take three a page away, each of those already fuller than Word's page
before the break (gate b135).

<a id="s33table"></a>**The `pagebreak-paragraph-compat` probes (17.3.1) confirm it a third time and add
three things**, the same in modes 12, 14 and 15 (so these are not mode-15 rules, as ledger8 had
supposed). A break-only paragraph after a page filled to 1.9pt of its foot (case D) gives Word a
blank page - the line, then the break - and with 25.9pt left (E) none. A table after a
break-only paragraph (B) starts at the top of the next page, where docx4j keeps the paragraph's
line and space-after above it, 24.2pt; giving the break to the table is right by the probe and
brings 2703 and 6749 to Word's page count, but it was held off at first
(`docx4j.convert.out.fo.wordLayout.tableTakesPageBreak`, on since 17.3.1): the kept line was standing in for the
page-break line here (4994 loses a page without it) and, in 12802, for a continuous section's
own top margin, which Word applies from the page after the break and docx4j does not (34 corpus
documents have a continuous section changing the top or bottom margin). The page-break line,
re-gated with this batch's rules, still costs more than it gives (one document to Word's page
count, five a page away). And a break-only paragraph which ends the document (F) gives Word no
further page here, where `page-blank`'s, after a paragraph with 12pt after, does; the two
differ in nothing else measured, the one corpus document of the shape already matches, and the
rule above is left as it is. **F is settled (17.3.1, [below](#s33sect)):** Word changed between
builds. The five `document-end-break` probes (2026-10-06) give no further page in any of its
shapes, and `page-blank` re-cut the same day has 8 pages where its 2026-09-09 golden has 9, pages
1-8 within 0.25pt. docx4j had kept the page, and with the page-break line off, F's page count had
matched only because the probe was a page short before it. With the end-of-document break gone,
both rules on against both off (gate b135, CR-031 phase 1 and 2 in place): ten documents to Word's
page count (4372, 2703, 6115 in two corpora, F in modes 12, 14 and 15, `page-break-line` and the
four `page-top-space-before` probes) and three a page away - 8814, 11398 and 3493, each already
denser than Word before the break (8814 overflows its page 20 either way; 11398's page-2 table
ends 29pt below Word's; 3493 is a page over by page 12, and gets the blank page Word itself has
before its schedule). Their goldens are 2026-09-09 cuts. Both rules are on since 17.3.1.

A paragraph holding only a page break leaves no empty
line at the top of the new page. The next paragraph's space-before is dropped there where
**`w:compat/w:suppressSpBfAfterPgBrk`** ("Do Not Use Space Before On First Line After a
Page Break") resolves on, which is **from compatibility mode 15** where the document does
not state the flag, and kept below mode 15 ([§1.6](#s16settings)). The break moves to the next paragraph, or
to the next container which takes no space (a floating table or a picture already positioned
out of the flow, §6.8 and §9.1) - measured on `table-floating-anchor`, where the page of a
page-anchored table began with an empty line docx4j put 25.5pt above Word's first paragraph.
It does not move to a **table**: measured on a corpus document whose hard break is followed
by one, Word keeps that line, and dropping it lost a page of the nineteen.

<a id="s33cell"></a>**A `w:br w:type="page"` inside a table cell is ignored outright** -
wherever it stands, and however many of them there are. Word paginates on the paragraph
property, not on the break run. `page-break-in-cell` varies the position and the count one
at a time, each case a table of its own introduced by a paragraph: a single break at the
head of the first cell's first paragraph, two of them there, one in a later paragraph of
the cell, one in a cell which is not the first, and one in the second row. Word gives none
of them a page - every table shares a page with its introduction - and its seventh and
last page is the one the `w:pageBreakBefore` case opens. 17.1.0 had promoted a single head
break to the table, on the strength of two corpus documents whose page 1 had looked short,
and had eight pages (`WordLayoutFixups.dropPageBreaksInTableCells`). H10's two corpus
measurements the other way stand: their tables share page 1 with the paragraph above them
in Word, and both those documents gained Word's page count on the change. One document of
corpus 3 lost a page to it (Word's 19 against our 18) and is the residual; its break is
the only one in the document, and what replaces the page there is not established.

Whether a break run is a `w:br` or a paragraph property is not visible in the FO - both
are `break-before="page"` - and the nesting that used to tell them apart differs between
the two exporters, so `BrWriter` marks the block it writes for a `w:br`
(`WordLayoutFixups.HINT_BREAK_RUN`, stripped before FOP sees it).

<a id="s33sect"></a>**A page break at the end of a section costs no page.** Where the break
has nothing left in its section to move onto - the paragraph holding it and the
section-break paragraph are the last two, which is what a document whose every section ends
in a page break looks like - the section that follows opens a page anyway, and Word does not
add one for the break as well. Measured on `tab-toc-pageref`, whose third section ends that
way: Word's document is 6 pages and its fourth section opens page 4 at the top (its first
heading at y=84.3, the same as on every other page), where docx4j had a blank page 4
carrying nothing but the empty block the break had been moved onto, and 7 pages. At the end
of the **document** the page was taken to be Word's own - `page-blank` ends in a page break and
Word gave it a ninth page - so until 17.3.1 a break with no section after it kept its page
(`WordLayoutFixups.mergePageBreakParagraphs`). <a id="s33docend"></a>**From compatibility mode
12 it costs none there either (17.3.1):** the mark after the break is the document's last line, on
the page before it, and nothing follows to start another. Measured on the five `document-end-break`
probes (mode 15: one paragraph; the same with 12pt after; in a second, nextPage section; both; and a
section with an earlier break-only paragraph and text after it) and on the `pagebreak-paragraph`
probes' case F in modes 12, 14 and 15: Word ends each on its last page of text, where docx4j added
an empty one. `page-blank`'s ninth page was the Word build of 2026-09: re-cut on 2026-10-06 it has 8
pages, its old ninth page having held only the break-only paragraph's mark (in Aptos, the paragraph's
font), and corpus document 1372 says the same twice, its 2026-09-09 golden 2 pages and its 2026-10-04
golden (real-c2) 1. Of the goldens of the real corpora cut on 2026-09-09, two end in a page break and
were re-cut on 2026-10-06: 1372 now has Word's 1 page, and 11875, whose last paragraph is text and
then the break, still has 144 - the mark's own page, which a break after text gives the mark in its
paragraph (`w:splitPgBreakAndParaMark`), is kept, and docx4j keeps it too. Where the mark moved
past a break keeps a line on the next page - below mode 12, or where the document states
`w:splitPgBreakAndParaMark` - the break keeps its page ([above](#s33markline)). The blank page was not
`force-page-count`: docx4j writes `no-force` on every page-sequence already, and Word's own
`w:pgNumType w:start` restart (98 in that probe) costs no page either.

The rule was re-measured in 17.1.0 against the real documents which hold that shape, since
its page counts had been read as a regression. It is right, and the page count was the
coincidence: on a 26-page document with four such section ends, the **old** output was 26
pages with **four** blank pages (12, 22, 24 and 26) where Word has 26 pages with **one**
(page 26, the document's own end, which the rule keeps). The rule removes exactly the three
Word does not have; that document is now 23 pages because its content is three pages
shorter than Word's for unrelated reasons. A second document went 34 pages to 32 against
Word's 31, and a third kept Word's 56 exactly. 20 documents of the three corpora hold a
page break with nothing but a `w:sectPr` paragraph after it. (Word does emit genuinely
empty pages elsewhere - one 22-page document has two and one 56-page document six, none of
them at a section end - which §10 records.)

<a id="s33sectsplit"></a>**Nor does the paragraph the break ends (17.3.1, CR-031 D2).** Where the
section's last paragraph is text and then the break, `PageBreak` splits it at the break, and
its empty second half - a line of preserved space - is what is left in the section once the
rule above has taken the break off it. Kept, that line started a page of its own wherever the
page before was full: corpus document 9539's first sequence (A3) ends that way, its text 9pt
above the foot, and docx4j's page 2 was a second A3 page carrying nothing but the running
head, which Word does not have. Word gives no such line a page: the
`section-break-paragraph-foot` probe fills three pages to 1.95pt above the foot and ends each
with an empty section-break paragraph (the next section continuous, continuous on another page
size, nextPage), and in all three the next section's first line is at the very top of the next
page, 6 pages in all. docx4j has those 6 pages already, because it drops an empty section-break
paragraph itself (`ConversionSectionWrapperFactory`, since 17.0.5); the split half now goes the
same way, where it holds nothing. It was held back in 17.2.0 because 9539 lost a page
without gaining Word's two blank pages at its parity restarts ([§7](#s7parity)); with both it
has Word's 22 pages.

**A page break inside a table** belongs to the table, not to the paragraph: Word takes a
`w:pageBreakBefore` on the paragraph which opens the table, and ignores one anywhere else in
it. Measured on two documents: a mail-merge template with sixteen of them spread over the
rows of a single table is four pages in Word and was twelve here, the extra pages carrying
one line each; a report with one on the first paragraph of each of two tables is five pages
in Word, and is five only because those two breaks are taken. `WordLayoutFixups` moves an
opening break to the `fo:table` and drops the rest (FOP otherwise breaks the table wherever
it finds one in a cell). A nested table cannot carry the break - it would land inside the
outer table - so there it is dropped.
**A numbered paragraph opening the table is still the paragraph which opens it (17.3.1).** Its
break is on the block in its `fo:list-item-body`, and the first block the table holds is the
label's, so the walk had not reached it and the break was dropped. Measured on corpus document
545, whose numbered Heading1 paragraphs, each `w:pageBreakBefore`, open one-column tables: Word
starts "5 Purpose" on page 5, docx4j left it on page 4 and was a page short from there (ledger9
F2). The paragraph's `fo:list-block` now counts as the opening. Gate b151: 545's pages 1-6 are
Word's; it overshoots by two (43 against 41) where empty paragraphs before two of those tables,
on pages fuller than Word's, overflow to a page of their own before the table's break. The keeps
half of F2 needed nothing: FOP's list item passes its body block's keep-with-next out.
`PageBreakInTableCellTest`.

**HTML auto spacing.** `w:beforeAutospacing` / `w:afterAutospacing` is **14pt**, combined
by "larger of" like any other spacing, and honours `w:doNotUseHTMLParagraphAutoSpacing`. It
is dropped between consecutive list items (so a list gets 14pt before the first item and
after the last) and at the top and bottom of a table cell.

<a id="s3autolist"></a>**It is dropped between two items of *one* list, and each side by
itself** (17.3.9). Measured on the round tier2 (`word_tier2_probes.py` t2l01 to t2l04, Word
365 for Windows 2026-12-13, Word for Mac within 0.25pt; Normal (Web) items in 12pt Aptos at
single spacing, 14.65, between two exact 12pt paragraphs). Baselines from the page's top (the
paragraph before; the items; the paragraph after):

| probe | shape | Word | docx4j until 17.3.9 | docx4j 17.3.9 |
|---|---|---|---|---|
| t2l01 | two lists one after the other (two `w:numId`), two items each | 106.58; 134.21 148.85, 177.65 192.29; 219.19 | 106.20; 134.24 148.89, 163.54 178.19; 204.80 | 106.20; 134.24 148.89, 177.54 192.19; 218.80 |
| t2l02 | one list of four | 106.58; 134.21 148.85 163.49 178.13; 205.27 | 106.20; 134.24 148.89 163.54 178.19; 204.80 | unchanged |
| t2l03 | items with automatic space before and a stated 24pt after | 106.58; 134.21 172.85 211.51; 248.47 | 106.20; 134.24 172.89 211.54; 248.15 | unchanged |
| t2l04 | items with automatic space after only (before 0) | 106.58; 120.29 134.93 149.57; 176.45 | 106.20; 120.24 148.89 177.54; 204.15 | 106.20; 120.24 134.89 149.54; 176.15 |

- **Two lists**: the automatic 14pt stands between the first list's last item and the second's
  first, 28.80 apart where their own items are 14.64 (t2l01). docx4j dropped it between any
  two list items, whichever lists they were of.
- **A list is the abstract numbering its items count on** (round tier2l2,
  `word_tier2l2_probes.py`, Word 365 for Windows 2026-12-13; items' baselines, then the
  paragraph after): two `w:numId` over **one** `w:abstractNum`, whose count runs on 1 to 4,
  are one list - 134.21 148.85 163.49 178.13; 205.27 (ln01), and with automatic space after
  only 120.29 134.93 149.57 164.21; 191.33 (ln05); two abstract numberings are two - 134.21
  148.85, 177.65 192.29; 219.19 (ln03); and one `w:numId` at levels 0, 1, 1, 0 is one list
  (ln04, as ln01). **Word for Windows and Word for Mac part on a restart** (ln02: the second
  `w:num` with `w:lvlOverride/w:startOverride`, its labels 1, 2, 1, 2): Windows still sets one
  list, as ln01 to the hundredth; Mac sets two, 134.16 148.80, 177.60 192.24; 219.12 (it
  agrees with Windows within 0.05 on the other four; WD-014). **docx4j follows each target**:
  the key is the abstract numbering's id (`XsltFOFunctions.listKey`), and under the Mac target
  (`docx4j.convert.out.fo.target=mac`, or the conversion's own setting) the `w:num`'s
  with it where that num carries a `w:startOverride` at any level, so that ln02 is two lists
  there. It is within 0.15 of each item under both. (Its first build took the `w:numId`, which split ln01 and ln05; its second split
  at a restart, as Mac does.)
- **Each side by itself**: an automatic space after goes though the next item's space before
  is not automatic (t2l04), and an automatic space before goes beside a stated space after,
  which stays (t2l03: 38.64 = the line and 24pt). docx4j dropped the two only together.

`WordLayoutFixups.applyAutoSpacingBetweenListItems`; `ListAutoSpacingPdfTest`. In a table cell
the rule is still not applied ([§3.5](#s35autospacecell)).

An explicit `w:beforeAutospacing="0"` in direct formatting switches off the
`w:beforeAutospacing="1"` of the style the paragraph uses, and likewise for
`w:afterAutospacing`. That needs the attribute's three states - true, false, absent - which
XJC's `isBeforeAutospacing()` cannot report, since it returns a primitive `boolean`
(`org.docx4j.wml.AutospacingAccess` reads the field itself). Style resolution carried only
true until 17.1.0, so the override did nothing: measured on a document whose `NormalWeb`
style carries it and which overrides it on 20 paragraphs, 17 came out 14pt low - Word's
first divergence at y=171.4, docx4j's at 186.2, and the next gap 30.7pt against 58.9.

<a id="s35autospacecell"></a>**A list item in a cell keeps its auto spacing after, and
between items (17.2.0).** The rule above drops auto spacing at the top and bottom of a table
cell, which is measured for a plain paragraph. One corpus document disagreed: its `Data
Updated` cells hold bulleted paragraphs carrying
`<w:spacing w:before="100" w:beforeAutospacing="1" w:after="100" w:afterAutospacing="1"/>`
and Word's event-row pitch is **34.8pt** (Oct 13 at y=277.3, Oct 14 at 312.1) where ours was
21.5 - **-13.3pt per row** over about 100 rows, a page of its five. The discriminator is the
list: measured on `spacing-autospacing-cell-list`, which varies the cell's paragraph one
thing at a time, the row after a cell ending in an auto-spaced list item begins 14.6-14.8pt
below the item's last line whether or not an explicit `w:before`/`w:after` stands beside
the autospacing, two such items in one cell sit 14.3pt apart, and the row after a plain
auto-spaced paragraph follows at 1.2pt. At the *top* of the cell the item's line sits level
with a plain neighbour's, so nothing is kept before. `retainSpacingAtCellEdges` keeps the
after-space of a last block marked as a list item, and `applyAutoSpacingBetweenListItems`
no longer visits cells. (Between list items outside a cell the 14pt is still dropped, as
`spacing-autospacing-context` measured.)

<a id="s35"></a>**Table cells.** A paragraph's space-before applies at the cell top, and its
space-after at the cell bottom - **in every compatibility mode**. docx4j pinned the
space-after only from mode 15 until 17.1.0; measured on a mode-14 document whose cell
paragraphs carry `w:spacing w:before="60" w:after="60"` (3pt each), Word's row pitch is
119.6 -> 137.6 -> 155.6 = **18.0pt** = 3 + 11.5 + 3, where docx4j's was 110.7 -> 125.7 ->
139.2 (15.0 / 13.5, the space-before only) and the deficit grew to -25.4pt by y=360 on page
1, with x matching to 0.3pt throughout. Confirmed on a second mode-14 document, a
one-page form: Word's row baselines are 21.73 / 51.05 / 73.17 / 101.74 (pitches 29.3 /
22.1 / 28.6), docx4j's were 18.46 / 45.71 / 66.29 / 91.63 (27.25 / 20.6 / 25.3) and are
18.46 / 47.42 / 69.43 / 97.49 (28.96 / 22.0 / 28.1). 120 documents of the three corpora
are below mode 15 with a cell paragraph carrying `w:after`; a handful of them, whose rows
were the right height only because the space was missing, gain a page where their last
row now spills. XSL-FO drops space at the end of a
reference area, so `WordLayoutFixups` pins it there with
`space-after.conditionality="retain"` - unless `w:contextualSpacing` cancels it (next), whatever
**`w:compat/w:allowSpaceOfSameStyleInTable`** says: the compat-breaks probe
pair, identical but for that flag, renders identically in Word 365 (row pitch 13.7pt
either way), so the flag is resolved but ignored ([§1.6](#s16settings)).

<a id="s33ctxonesided"></a>**`w:contextualSpacing` takes away the flagged paragraph's own
part of the gap, and leaves its neighbour's.** Word composes the gap between two paragraphs
as the first's space after and what the second's space before exceeds it by, `after + max(0,
before - after)`; between two paragraphs of one style the first's flag removes the first
term and the second's the second. Measured (round ctx1, `word_ctx_onesided_probes.py`, Word
for Mac 16.115.3, 2026-12-14; a label line, A, B and a line after; Normal, 17pt lines;
baselines of A and B): A with 12pt after and no flag, B flagged: 108.24, 137.28 - A's 12pt
kept (cx01), also where B has 18pt before (cx08), where A is an empty paragraph (cx04),
where A's space is automatic, 14pt (cx07: 139.20), and where B is a table's first cell (cx05,
cx06). A flagged, B not: no gap (cx02: 125.28); with 18pt before on B, 6pt of it, 18 less
A's 12 (cx10: 131.28). Both flagged: no gap (cx03). The probes' label line, 8pt after and no
flag, keeps its 8pt before a flagged A. Two styles: untouched (cx09). Until 17.3.9 docx4j
dropped the whole gap when either paragraph had the flag (cx01: 125.20; a flagged A at
100.24, the label's 8pt gone), from one measurement - a flagged paragraph and then an
unflagged one of its style with 12pt before, no gap - which this rule gives too where the
first has 12pt after. Two bench documents showed it: an empty Normal paragraph before a
table whose first cell is flagged (12pt lost above the table) and an unflagged list item
with automatic space after before a flagged one (14pt lost). `ContextualSpacingOneSidedPdfTest`.
Word 365 for Windows agrees on all ten probes within 0.05pt (bridge round ctx1, 2026-12-14; the 0.02 to 0.05 is Windows' printer offset, MW-002).

<a id="s33ctxtable"></a>**`w:contextualSpacing` reads through a table's cells, in document
order, with each row's end mark as a paragraph.** A paragraph's neighbours are the paragraphs
before and after it in the document, cell boundaries or not: the paragraph before a table and
the first cell's first paragraph; a cell's last paragraph and the next cell's first; the row's
last paragraph and the row's end mark; that mark and the next row's first paragraph, or the
paragraph after the table. Two paragraphs either side of a table are not neighbours. Measured
(round tier2, `word_tier2_probes.py` t2c01 to t2c05, Word 365 for Windows 2026-12-13, Word for
Mac within 0.25pt): a paragraph in style B, a 2x2 table (single borders) whose cells hold two
paragraphs in style C, a paragraph in B, a reference line; Ctx and Ctx2 are 10pt before and
after, exact 12pt lines, contextual; NoCtx the same without it. Baselines, in points from the
page's top (before; r1c1 a, r1c2 a; r1 b; r2c1 a, r2c2 a; r2c1 b, r2c2 b; after; reference):

| probe | B, C | Word | docx4j until 17.3.9 | docx4j 17.3.9 |
|---|---|---|---|---|
| t2c01 | Ctx, Ctx | 125.57; 138.05, 138.05; 150.05; 182.69, 172.61; 194.69, 184.61; 217.27; 239.11 | 125.17; 147.67 both; 159.67; 192.17 both; 204.17 both; 226.67; 248.67 | below "before": 12.50, 12.50; 24.50; 57.00, 47.00; 69.00, 59.00; 91.50; 113.50 (Word 12.48, 12.48; 24.48; 57.12, 47.04; 69.12, 59.04; 91.70; 113.54) |
| t2c02 | NoCtx, NoCtx | 108.50; 141.17 both; 163.01; 195.65 both; 217.75 both; 250.15; 272.23 | within 0.5 | 108.20; 140.70 both; 162.70; 195.20 both; 217.20 both; 249.70; 271.70 |
| t2c03 | NoCtx, Ctx | 108.50; 141.17, 131.09; 153.17, 143.09; 175.73, 165.65; 187.73, 177.65; 210.31; 232.15 | 108.20; 140.70 both; 152.70; 185.20 both; 197.20 both; 229.70; 251.70 | 108.20; 140.70, 130.70; 152.70, 142.70; 175.20, 165.20; 187.20, 177.20; 209.70; 231.70 |
| t2c04 | Ctx, NoCtx | as t2c02 | r1 a 130.70 .. after 229.70 | as t2c02 |
| t2c05 | Ctx2, Ctx | as t2c03 | 130.70 .. 209.70 | as t2c03 |

So in t2c01 the first cell's first line is 12.48 below the paragraph before the table (the line
and the border: both spaces gone); the row's last cell keeps its space after and the next row's
first cell its space before (the row's end mark is between them: 32.64 from r1 b to r2c1 a),
where column 2, whose neighbour is column 1's last paragraph, starts **10.08 higher** - Word
does not level a row's cells here; and the paragraph after keeps its space before (22.58).
In t2c04 nothing is cancelled: until 17.3.9 docx4j passed over the table and paired the two
paragraphs round it, and read each cell by itself, its edges as boundaries.
(The 17.3.9 column is the test's render, on the build machine's fonts; t2c01 is given from its
paragraph before the table because its title line wraps in Word and with Word's faces - 125.17
in the fs76 gate render - and not there.)
`WordLayoutFixups.applyContextualSpacing`; `ContextualSpacingTablePdfTest`.

<a id="s33rowmark"></a>**The row's end mark is a paragraph of the style Normal, with no
flag of its own - Normal, not the document's default paragraph style.** Measured on the round
tier2rm (`word_tier2rm_probes.py`, Word for Mac and Word 365 for Windows 2026-12-13, the two
within 0.05pt of each other relative to the paragraph before the table; the same body as the
t2c probes, every spaced style 10pt before and after on exact 12pt lines). Baselines below
"Before the table.", Word (Mac) / docx4j 17.3.9 (the test's render):

| probe | shape | row 1 a (c1, c2) | row 2 a (c1, c2) | after the table | docx4j |
|---|---|---|---|---|---|
| rm01 | Normal contextual; cells unstated; NoCtx round the table | 32.40, 22.32 | **56.88, 56.88** | 91.44 | 32.50, 22.50; 57.00, 57.00; 91.50 |
| rm02 | the same, the cells stating `w:pStyle` Normal | as rm01 | as rm01 | as rm01 | as rm01 |
| rm03 | Normal contextual round the table, cells Ctx | 32.40, 22.32 | 66.96, 56.88 | **91.44** (12.48 below row 2's last line) | 32.50, 22.50; 67.00, 57.00; 91.50 |
| rm04 | default style Body (contextual), Normal plain and not default; cells unstated (Body) | 32.40, 22.32 | **66.96**, 56.88 | 101.52 | 32.50, 22.50; 67.00, 57.00; 101.50 |
| rm05 | Normal contextual and not default (Body is, plain); cells state Normal | 32.40, 22.32 | **56.88, 56.88** | 91.44 | as rm01 |
| rm06 | Normal spaced, not contextual; cells unstated, `w:contextualSpacing` on each paragraph | 32.40, 22.32 | **56.88, 56.88** | 91.44 | as rm01 |
| sp01 | one Ctx paragraph to a cell, 2x2; NoCtx round | 32.40, 22.32 | 54.96, 44.88 | 77.52 | 32.50, 22.50; 55.00, 45.00; 77.50 |
| sp02 | one Ctx paragraph to a cell, one column, three rows | 32.40 | 65.04, then 97.44 | 130.08 | 32.50; 65.00; 97.50; 130.00 |
| sp03 | Normal contextual, one unstated paragraph to a cell, one column | 32.40 | **44.88, then 57.36** | 79.92 | 32.50; 45.00; 57.50; 80.00 |
| sp04 | one Ctx paragraph to a cell, 2x2; Ctx round | 12.48, 12.48 | 44.88, 35.04 | 67.44 | 12.50, 12.50; 45.00, 35.00; 67.50 |

- With Normal contextual, a Normal paragraph loses its space against the mark on either side
  (rm01: row 2 starts 12.48 below row 1's last line, both columns; rm03: the paragraph after
  the table 12.48 below its last line), and stating the style changes nothing (rm02).
- The mark is **Normal, not the default style**: where a contextual Body is `w:default` and
  Normal is not, unstated paragraphs (Body) keep their space at the mark (rm04: row 2's first
  cell 22.56 below row 1), and where Normal is contextual and not the default, paragraphs
  stating Normal lose it (rm05). Word's re-save of both makes Normal `w:default="1"` again and
  writes `w:pStyle w:val="Body"` on the paragraphs which stated none: it honours the
  document's `w:default` for an unstated paragraph, and its own default - the row mark's - is
  Normal. Until this was measured docx4j compared the mark with the default style.
- The mark has no flag of its own, and the paragraph's suffices: rm06, the flag on the
  paragraphs only, as rm01.
- **One paragraph to a cell is no different**: of a contextual style which is not Normal it
  keeps its space at the mark and loses it against a neighbouring cell's paragraph of its style
  (sp01, sp02, sp04: one column keeps every space, pitch 32.4 to 32.64); of Normal it loses it
  (sp03: pitch 12.48). That is the planner measured earlier, whose cells hold one contextual
  Normal paragraph each against docDefaults `w:after="200"`: Word's row pitch is 10.1pt (the
  9.199pt line box plus `w:trHeight` 199) where docx4j's was 19.9pt - 37 Word pages came out as
  43; and the document whose cells end in a bulleted List Paragraph carrying
  `w:contextualSpacing` and `w:after="200"`, Word's row pitch 25.0pt where suppressing the
  space gave 19.9. (Until 17.3.9 these were read as "a cell's edges cancel the space of its
  only paragraph", whatever its style.)

**Normal is the style *named* Normal (`w:name`, not a custom style), whatever its id; an empty
paragraph and a floating table are no different.** Measured on the round tier2rm2
(`word_tier2rm2_probes.py`, Word for Mac and Word 365 for Windows 2026-12-13, within 0.05pt of
each other). Below "Before the table.", Word (Mac); docx4j 17.3.9 is within 0.15 of each:

| probe | shape | row 1 a (c1, c2) | row 2 a (c1, c2) | after the table |
|---|---|---|---|---|
| em01 | rm06 (the flag on the cells' paragraphs), each cell a line and an **empty** last paragraph | 32.40, 22.32 | 56.88, 56.88 | 91.44 |
| em02 | rm01 (Normal contextual), the same cells | 32.40, 22.32 | 56.88, 56.88 | 91.44 |
| em03 | em01, the empty paragraph's mark 6pt | as em02 | as em02 | as em02 |
| fl01 | rm01 in a **floating table** (`w:tblpPr`, anchored to the text, `tblpY` 0) | 32.40, 22.32 | 56.88, 56.88 | 91.44 |
| fl02 | rm06 in a floating table | as fl01 | as fl01 | as fl01 |
| nm01 | default style id `Standard` **named Normal**, contextual; cells unstated | 32.40, 22.32 | **56.88, 56.88** | 91.44 |
| nm02 | default style id `Normal` **named Plain**, contextual; cells unstated | 32.40, 22.32 | **66.96**, 56.88 | 101.52 |
| nm03 | id `Normal` named Plain, contextual, not default, stated by the cells; id `Standard` named Normal the default | 32.40, 22.32 | **66.96**, 56.88 | 101.52 |

- An empty contextual paragraph ending a cell takes its line and loses its space at the mark
  like any other (em01 to em03: row 2 is two 12pt lines and the border below row 1's first).
- A floating table's rows end in the same mark (fl01, fl02).
- The style with id `Standard` named Normal is the mark's (nm01); the one with id `Normal`
  named Plain is not (nm02, nm03: the row's last paragraph keeps its 10pt). Word's re-save says
  the same: in nm02 and nm03 it renames the style of id `Normal` named Plain to id `Plain`, a
  custom style, and writes a fresh built-in Normal (id and name Normal, `w:default`); in nm01
  it renames id `Standard` to id `Normal`. Where no style is named Normal, no paragraph is of
  the mark's style. (17.3.9's first build fell back on the id.)

A paragraph stating the default
style by name, or a style the document doesn't have, is of one style with one stating none
(`docx4j-pstyle-default`); `docx4j-pstyle-normal` says which paragraphs are Normal.
Unmeasured: a vertically merged cell's continuation paragraphs, and a nested table's last row
mark against the cell's next paragraph (read by the same rule); and the paragraphs before and
after a *floating* table, which docx4j still pairs with each other where the table has been
lifted out of the flow.

<a id="s33seam"></a>**Not built: a text-anchored floating table directly after a table.**
The seam of corpus 11398 (round tier2rm2, se01 to se04: a table whose cells end in an empty
contextual paragraph, then at once a floating table, `w:tblpPr w:vertAnchor="text"
w:tblpY="-218"`, then a paragraph). Mid-page (se01) Word draws the floating table *first*, at
the place it would have below the first table (its rows 71.04 and 83.52 below "Before the
table."), and the first table *below it* (96.48 to 131.04), the paragraph after at 165.60;
docx4j draws them in document order, the first table at 32.50 to 57.00, the floating one at
71.10 and 83.60 (the same place as Word's), the paragraph after at 106.10 - 59.5 above Word's.
Near the page's foot (se02, se03; and se04 without contextual spacing) Word leaves the first
table where it is and moves the floating table and the paragraph after to the next page, with
room for both on the first; docx4j keeps the floating table on the first page (se02 and se03 with
the paragraph after it, se04 the floating table alone). The first table's own lines agree
in those three (within 1.0), so this is the floating table's placement and not contextual
spacing: Word seems to place the floating table before the table above its anchor and to let
that table flow round it. It wants its own item.

<a id="s33rowtop"></a>**Levelling that space across the row was measured and not shipped.**
Word appears to start every cell of a row on the same baseline: on a label/value table whose
two cells of a row carry `w:spacing w:before="120"` and `w:before="60"`, Word puts `Client:`
and its value on one baseline, y=123.2, where the per-cell space put ours at 122.3 and 119.3
- the 3.0pt difference exactly - and the extractor then reads two lines where Word reads one.
Taking the row's largest retained space-before for every cell of it does fix that line, but
over the three corpora it wins one line on that document and loses **0.042 and 0.025 of line
parity** on two others whose cells differ by 3.95 and 2.65pt and where Word does *not* level
(a 1pt dead band, which removes the sub-point cases, does not save them). What decides it -
`w:trHeight`, `w:vAlign`, whether the cells' first paragraphs share a style - is not
established, so the per-cell space stands. 33 rows in 11 documents of the three corpora carry
differing retained space at a row's top.

**The paragraph a nested table forces.** OOXML requires a `w:p` after a `w:tbl` inside a
`w:tc`, and Word gives that one no line at all. Measured on a mode-14 header whose outer
row 1 holds three nested rows (baselines 23.5 / 33.8 / 43.9, pitch 10.2): Word's next outer
row starts at 54.7, 10.8pt later, with no room for an 11.5pt line, where docx4j went 43.7
-> 64.8. The header table then ended 28.9pt low and the body started 35.7 to 37.0pt low,
which turned Word's two pages into four. Only the *cell-final* paragraph that follows the
table: an empty paragraph anywhere else in a cell keeps its line, as [§2.5](#s25) says.

Word writes that paragraph with a **run** in it whose text is empty, so it reaches the FO
as a block holding an empty `fo:inline` (plus the preserved space the empty-line rule
above gives a block which would otherwise build no line area), and a blank test that
stopped at the first element child never fired on the shape the rule was written for.
Measured on `table-grid-edge-compat12`, whose P03 row holds a nested table in its left
cell: Word's next paragraph is at 283.3, 27.4pt below the nested row's baseline, where
docx4j went to 294.8 - one 11.5pt line and its spacing too many, after each of the probe's
two nested tables. Empty inline wrappers and whitespace-only text are now blank; a
graphic, a leader, a nested block or a positioned container is content, and the block
keeps its line.

**Borders as padding.** A paragraph's borders and shading are resolved through the style
hierarchy, not read only from its direct `w:pPr` (Word's default Title style has a bottom
border). A border's `w:space` - the gap between the text and the border - is the padding on
that side: measured, Word's Title with 4pt space and a 1pt border starts the next paragraph
5pt lower, and so does docx4j, to 0.1pt. PDF and HTML.

<a id="s3pbdr"></a>That is the rule **above and below**, and it holds inside a table cell
too. Measured on the `pbdr-space` probe (a 0.5pt border at `w:space` 0, 1 and 4pt, in the
flow and in a narrow cell): Word adds the border and the space above and below the
bordered paragraph, and between two consecutive paragraphs sharing a border, one border
and one space. docx4j's baselines track Word's to 0.1pt across each of the probe's three
groups; adjacent baselines wobble by up to 0.3pt in either direction, which is the
goldens' own rounding - Word draws a 0.5pt border 0.48pt wide. (A real document had
suggested Word adds nothing at all in a cell; it does.)

<a id="s3pbdrspace"></a>**A bordered paragraph's space-before and space-after lie outside the
border.** The borders/shading container is built from the paragraph's properties, spacing
included, and wraps the paragraph's own block, which carries the spacing too; between siblings
that costs nothing (larger-of), but a wrapper with a border puts its border and `w:space`
between its own space and the paragraph's, so the paragraph's copy was drawn a second time
inside the box. Measured on a corpus contract whose every clause is a bordered, numbered
paragraph with 6pt before and after: Word's pitch from the previous line to the clause is
19.0pt - the line, one 6, the border and its 1pt space - and docx4j's was 26.0, the 6 twice, at
173 seams; Word's 18 pages were 19. The `pbdr-space` probe above has no spacing on its bordered
paragraphs, which is why it measured the border to 0.1pt and never saw this. 64 corpus
documents hold 843 top- or bottom-bordered paragraphs, one of them 297.
`WordLayoutFixups.spacingOutsideBorders`: where a wrapper draws a top border the first block
inside it (an inner shading wrapper and what it holds; a numbered paragraph's list-block) loses
its space-before, where it draws a bottom border the last loses its space-after; the wrapper's
copies, kept in step by `syncContainerSpacing`, are drawn. Paragraphs sharing one box keep the
spacing between them. Property `docx4j.convert.out.fo.wordLayout.spacingOutsideBorders`.

A paragraph with a top or bottom border **and shading** is the borders wrapper, a shading
wrapper in it and the paragraph in that, all three built from the one paragraph. Until 17.3.8
the shading wrapper kept its copy of the spacing, inside the border: measured on a Word round
(j12-join-borders, U8b: 1.5pt top and bottom borders at `w:space` 1, a yellow fill, Normal's
10pt after), Word's pitch from the bordered line to the plain line after it is 27.9pt (the
15.4pt line, the border and its space, the 10pt) and its box is tight around the text;
docx4j's was 37.9, the 10pt a second time as a shaded band above the bottom border. A space
before was doubled the same way under a top border: a corpus report's headings (a box
border, shading, 16pt before and 6pt after) stand at y 88.3 at the top of a page in Word's
PDF with 23.0pt to the next line, and at 117.7 below a line; docx4j's were at 104.2 with 28.9
and at 172.3. None of the probes above has a top or
bottom border, shading and spacing on one paragraph. Now every block at that edge inside the
box loses the space, the shading wrapper included, and `syncContainerSpacing` reads the edge
paragraphs through the shading wrappers, so a shaded box takes its last paragraph's space-after
as an unshaded one does. The shapes first set by that rule were then measured, Word round
bdrshd1 (k01 to k03, 28 November 2026), and docx4j's lines are at Word's within its 0.24pt grid:
a shaded box whose paragraphs state different space-after takes the last one's (17.9 and 41.9
against Word's 18.0 and 42.0); between two paragraphs the larger of after and before, not the
sum; contextual spacing leaves none between two bordered or shaded paragraphs of a style, one
box; a numbered one is boxed from its label; in a table cell the last paragraph's space-after
stays inside the cell, below its border. docx4j's border padding for `w:space` 1 is 1.0pt above
and below where Word's is 1.20 and 0.96, about 0.2pt a box.

**Left and right borders cost no text width.** Word draws a paragraph's left and right
borders **outside** the text area and `w:space` widens that gap rather than narrowing the
text: measured on the same probe, the bordered paragraph's text starts at x=72.0 in the
flow and 77.8 in the cell for `w:space` 0, 1 and 4 alike - the same x as an unbordered
paragraph - and its right border is drawn 1.8pt past the cell's own content edge. FO puts
them outside too, for a block whose `start-indent` is inherited, so nothing had to change
here; what did break the probe was the **cell's** borders (§6.3).

<a id="s3multiline"></a>**A border of several lines is as wide as all of them (17.3.8).** `w:sz` names the width of
one line, not of the border: Word draws a double border at `w:sz` 6 as two 0.75pt lines with 0.75pt between, 2.25pt in
all, where docx4j gave the whole border 0.72pt, so every line after it stood 1.5pt high for each such edge (3pt for a
box), and a cell's text sat 0.75pt left of Word's. Measured on Word round bdrml1 (a shaded paragraph box and a one-cell
table in each of 25 line styles at `w:sz` 2, 6, 12 and 24). With w = `w:sz`/8, outside in: double w w w; triple five
w; thinThick/thickThin/thinThickThin SmallGap w with 0.75 lines and gaps (w .75 .75, .75 .75 w, .75 .75 w .75 .75);
MediumGap the same shapes with w/2 in place of 0.75; LargeGap 1.5 w .75, .75 w 1.5 and .75 w 1.5 w .75 (`w:sz` sets
the gap); threeDEmboss and threeDEngrave m w m, m = max(0.75, w/2), in light grey, dark grey and black;
dashDotStroked 3pt whatever its `w:sz`; the dotted and dashed styles, thick, outset and inset a single line of w.
Word **lays the border out at the exact sum** - across 173 cases the text moves by it to 0.05pt on average and 0.16pt
at most, which is Word's own rounding of a baseline; triple at `w:sz` 24 is laid out at 15.0pt and inked at 14.40 -
and **inks each line and gap on its 1/300 inch grid**, a part narrower than one cell taking one. The same widths hold
on a paragraph and on a table's borders, and a cell's text starts half the whole width plus the cell margin in.
`BorderLines` holds the table; the paragraph and table border properties write a style of several lines at its exact
sum, drawn as the nearest FO and CSS style (double for all of them - two lines and a gap, each a third; dashed for
dotDash, dotDotDash, dashSmallGap and dashDotStroked; ridge and groove for the 3-D ones), and a single line at its grid
width as before. On the round's cases, docx4j's mean pitch error against Word fell from 3.5pt to 0.6pt on paragraphs
and from 3.2 to 0.5pt on tables, and from 4.5 to 0.4pt on its inside borders and cell borders over a table's (the same
stacks; a double's lines break at a crossing so its gap stays open). The same round found Word **separating** a
table's borders where `w:tblCellSpacing` is 0 (§6.6, "A spacing of 0"). Left as they were: wave (3pt, but 3.8 at `w:sz` 12, which no `w:sz` rule explains)
and doubleWave (5.25pt), which no corpus document uses; run borders (`w:bdr`), not measured.

<a id="s3between"></a>**A `w:between` border is drawn between the paragraphs of its box (17.3.8).** Word draws it above
every paragraph of a run sharing the border but the first, below the space between them, with its `w:space` as padding
on both sides - below the paragraph above and above the paragraph's text - and the lines and width of a top border.
docx4j did not draw it, so every such paragraph stood the border and its two paddings high. Measured on Word round
bdrml1 (PBdouble-6, PBthinThickSmallGap-6: two shaded paragraphs with top, bottom and between borders at `w:space` 1,
Normal's 10pt after): the between border 10.8pt under the first paragraph's line box, 1.20 of padding to the second's
line top; docx4j's pitch for the pair was 4.3pt short and is 0.06. The borders wrapper carries the border as a hint
(`WordLayoutFixups.hintBetweenBorder`, from `createBlock`); `WordLayoutFixups.betweenBorders` gives each paragraph
block or list-block after the first, through the shading wrappers inside, the top border and padding, and the one
before it the bottom padding. Corpus document 3236, a title page whose fields are boxed with a rule between each:
47 lines closer to Word's, 19.9 to 0.2pt, none farther (its "Grupo" line was 20pt high). Property
`docx4j.convert.out.fo.wordLayout.betweenBorders`. Not HTML output.

<a id="s3exactwidth"></a>**A single line is laid out at its exact width too (17.3.8).** The same round: a `w:sz` 24
table is 0.22pt taller than the grid width makes it, a single line's pitch fitting `w:sz`/8 (sz 2 to 24: 5.49 against
5.5 exact and 5.28 on the grid). From 17.2.0 docx4j had written a single line as Word **inks** it, `w:sz`/8 truncated
to the 1/300 inch grid (`UnitsOfMeasurement.eighthsToGridPt`: 0.48 for `w:sz` 4, 0.72 for 6), measured then on the
bars of the `border-hanging` golden; but the FO has one width for drawing and layout, so every bordered line and row
stood 0.02 to 0.03pt short at the common sizes (0.12 at `w:sz` 24), which a long bordered table adds up.
`BorderLines.foWidthPt` now writes the exact width for every style. Gate b570: no probe's line parity moves, and the
tables' and boxes' lines come closer to Word's almost everywhere (`table-outer-border-stack`'s worst 1.38 to 0.30pt,
`table-outer-border-atleast` 1.67 to 0.23, `table-cellspacing-pitch` 0.89 to 0.29, `pbdr-group` 0.93 to 0.37);
corpus document 8940 reaches Word's layout (0.55 to 0.98, 585 of 594 paired lines closer, 32.1 to 0.7pt), 13383 +25
and +15; the losses are pages tipped on a knife edge (5320's last 10 lines onto a third page, 11657 -10 in 223
pages, 6761 -6). 27 movers, about 230 lines up and 37 down. The ink is 0.02pt wider than Word's at `w:sz` 4.

**Container wrappers.** Adjacent paragraphs sharing a border or shading are wrapped in one
block by the `Containerization` preprocess, and that wrapper is built from the **first**
paragraph's properties, its spacing included. Space is combined by "larger of", so the
duplicate normally costs nothing - but where a rule above removes a paragraph's spacing the
wrapper's copy survives and puts the gap back. Measured: a planner whose shaded cells carry
`w:contextualSpacing` against 10pt of docDefaults space-after had every row 9.5pt too tall
(Word's row pitch 36.5 -> 46.6 -> 57.1, docx4j's 35.7 -> 55.6 -> 75.3) and 37 Word pages
came out as 43. The wrapper's space-before and space-after now follow its first and last
paragraph.

<a id="s3contmargin"></a>**The wrapper must not write the `margin` shorthand where it has
spacing.** A shading container carries `margin-top="0in" margin-bottom="0in"` so that no
white strip appears between shaded paragraphs; the same element carries the paragraph's
`space-before`/`space-after`, and FOP 2.11 lets the shorthand win. Proved by running two
blocks through FOP: one with `margin-top="0in" space-before="30pt"
space-before.conditionality="retain"` renders at y=80.6, level with its sibling cell; the
identical block without `margin-top` renders at 122.6, exactly 30pt down. Measured on two
corpus documents of one template whose row-1 cells Word puts on baseline 145.3 and docx4j
put at 142.0: the -3.3pt grew to -14.0pt by y=695 and moved the closing paragraph off the
page Word's own `w:lastRenderedPageBreak` puts it on. The shorthand is now written only on
the side which has no space to lose.

<a id="s3contindent"></a>**The wrapper must not pass on its first paragraph's indents.**
`start-indent`, `end-indent` and `text-indent` are inherited XSL-FO properties, so every
later paragraph of the group which does not set its own was displaced by the first one's.
Measured: a shaded group opening with a `ListParagraph` (`w:ind w:left="1440"
w:hanging="360"`) put the body paragraphs after it at x=126.0..236.0 where Word draws them
at 72.0..182.3 - the same width, 54pt right (72 inherited less the 18pt text-indent) - on
eight such blocks in one document. The shading wrapper is reset to zero and the paragraphs
inside keep their own.

<a id="s3contkeeps"></a>**The wrapper must not pass on its first paragraph's keeps (17.3.1).**
A shading or border container took its first paragraph's `w:keepNext` and `w:keepLines` for the
whole group: `keep-together` on it held every paragraph of the group on one page, and
`keep-with-next` bound the last of them to what follows. Word keeps each paragraph by its own;
the group is only how it is drawn. Measured on the `shaded-group-keeps` probes (corpus document
1152): ten shaded paragraphs of about three lines after 236pt of a page, keepNext and keepLines
on the first - Word breaks the group after its third paragraph, docx4j moved all ten to page 2.
With the keeps on the fifth paragraph, or on none, the two already agreed. The paragraphs inside
keep their keeps, and FOP carries the last one's keep-with-next out of the container
(`BlockStackingLayoutManager`). Gate b144: 1152 7 to 6 pages (Word's 6), nothing worse.
`ShadingContainerTest`.

<a id="s3bdrrun"></a>**One box for a run of identically bordered paragraphs, whatever their
shading.** `Containerization` groups by border and then, *inside* that group, by shading,
which is the right nesting - but both wrappers are built from the same paragraph's
properties, so the inner one repeated the outer's top and bottom borders and their
`w:space` padding. With a 0.5pt border at `w:space="1"` that is 2 x (0.51 + 1) = **3.02pt
per shading change**. Measured on a planner whose cells hold three identically bordered
paragraphs in three different fills: Word's row pitch is 61.0 -> 70.1 -> 79.2, i.e. 9.1pt,
the bare Arial 8pt line box, so Word adds **nothing** at the shading change, where docx4j
went 61.3 -> 70.5 -> 82.7 and the drift reached +68pt by the foot of page 1; 16 Word pages
came out as 21, and are 16. The inner container now drops the border and padding the outer
one draws (its left and right borders stay, since those are drawn outside the text either
way and cost no width, above). A paragraph carrying both a border and shading of its own is
the same shape with one paragraph in it, and was 3.02pt too tall for the same reason. 33
documents of one corpus have a bordered wrapper directly wrapping another block.

<a id="s3bdrtable"></a>**A table ends the run (17.3.1).** Word draws a paragraph border around
paragraphs; a table after a bordered paragraph is outside its box, and a bordered paragraph
after the table opens a box of its own. `Containerization` closed a group only at a paragraph
with other borders, so a table went into the group the paragraph before it had opened: drawn
inside that paragraph's border, and inside a wrapper carrying the paragraph's keeps. Measured
on corpus document 13743, a `Heading2` with a bottom border before a 25-row table: the
wrapper's `keep-together` (the style's `w:keepLines`) could not hold a table of several pages,
so FOP moved heading and table to the next page, a 36-line gap where Word starts the table
under the heading. A table now closes the border and shading groups (HTML too, which shares
the preprocess). 13743 goes 0.7578 to 0.9558 (+493 lines) and to Word's 45 pages, 4083 +27,
5478 +7; a CV whose bordered `EDUCATION` heading tops a table has the table 1.48pt lower,
within 0.16pt of Word's, which pushes one empty paragraph off its page 1 (-1 line), and a
71-page document reaches Word's page count and page breaks from page 57 on, with ten fewer
lines paired in its densest table (b91 against b90).

**List items.** Space-before and space-after belong on the `fo:list-block`, not on the
block inside `fo:list-item-body` where FOP does not apply them - and so does a **hard page
break** inside the paragraph, for the same reason: FOP laid the list block's space-before
down on the page the break leaves. Measured on a document whose `Heading1` carries
`<w:spacing w:before="360" w:after="240"/>` and whose first run is `<w:br w:type="page"/>`:
Word's heading is at y=85.0 - the 56.7pt top margin plus 18pt of space-before plus its
ascent - where docx4j's block top was 56.75, the top margin exactly, and every line of that
page carried the -18.2. The `break-before` moves to the `fo:list-block`, which then needs
`space-before.conditionality="retain"`, since XSL-FO discards space at the start of a
reference area and [§3.3](#s33) is Word's rule here: space-before is honoured at the top of
a page after an *explicit* break (an automatic one never writes `break-before`).

<a id="s33listpbb"></a>Only after a **hard** break, though. A numbered heading whose page
break is its *style's* `w:pageBreakBefore` gets no space at the top of its page, in every
mode - the `w:pageBreakBefore` rule everywhere else in this section: measured on a mode-12
document whose `Titre1` carries `w:before="160"`, Word's chapter headings sit at y=94.8
where ours sat at 102.8, +8pt on every chapter page (cascading to +40.8 and +71.5 where a
line was pushed over); a mode-14 document +6.0 on six chapter pages, a mode-15 one +12.1.
17.1.0 retained the space for every list-item break. The two breaks arrive in the FO as the
same `break-before`, but a `w:br` at the head of a paragraph has become the paragraph's
*own* `w:pageBreakBefore` by then (the `PageBreak` preprocess), so the paragraph's own
`w:pageBreakBefore` is the mark of a hard break (`docx4j-break-direct`,
`WordLayoutFixups.listItemPageBreaks`) and the style's is not. A `w:pageBreakBefore` a
user applied directly to a numbered paragraph reads as a hard break too - the one shape
this cannot tell apart (one corpus document, nine paragraphs). The hard-break measurement
above is a mode-15 document: the space is kept after a hard break *inside* the paragraph
where `w:suppressSpBfAfterPgBrk` drops it after a break-only paragraph (above), so the
flag is not consulted for this case. A column break in a list item is always a hard one
(there is no paragraph property for it) and keeps its space: taking it away cost a
five-page corpus document 0.02 of line parity.

**Widow control.** `w:widowControl` off maps to `widows="1" orphans="1"`; on is the default
on both sides. Word's widow and orphan decisions match FOP's once the line breaking does
(`widow-orphan`).

<a id="s39"></a>**Keeping a paragraph's lines together.** `w:keepLines`, which every
built-in heading style sets, maps to `keep-together.within-page="always"` in FO and
`page-break-inside: avoid` in CSS. Without it a heading broken over two lines by a `w:br`
could straddle a page, because the `w:br` is a nested block, which ends FOP's line sequence
and put widow control out of reach (§10) until 17.3.1 (below).

<a id="s39brkeep"></a>**Widow control counts a paragraph's lines across its soft returns (17.3.1).**
Word's `w:widowControl` applies to all of a paragraph's lines, whatever ended them. FOP's
widows and orphans apply within one line sequence, and the nested `fo:block` docx4j writes for
a `w:br` divides the paragraph into several, so a break between them was always legal: a line
of text and a trailing `w:br` - two lines to Word, which widow control will not divide - was set
one line at the foot of a page and the empty one at the top of the next. Measured on corpus
document 2065, whose article entries each end in a `w:br`: Word takes such an entry to the next
page whole, where docx4j left its text at the foot, and the next page began 16pt high.
`WordLineLayoutManager.linesAcrossSoftReturns` counts the lines of the inline parts together
where every block-level part of the paragraph is a soft return's block, and allows a page break
before line *g* only where *g* is at least the orphans and at most the total less the widows,
between the parts as within them. On the XSLT pathway the break's block stood directly in the
paragraph's block, which FOP lays out as separate line managers, so it is wrapped in an
`fo:inline` as the visitor pathway writes it (`WordLayoutFixups.wrapLineBreakBlocks`). A
paragraph of soft returns alone keeps its own rule (`keep-together`, `keepBreakOnlyParagraph`).
Gate b161: 3955 to 1.0000, 2065 +8, 8985 +3, 13046 and 5625 +1, the `keep-chain-room` probes
in modes 14 and 15 0.8966 to 1.0000, nothing down. Property
`docx4j.convert.out.fo.wordLayout.widowsAcrossSoftReturns`. `WidowsAcrossSoftReturnsTest`.

<a id="s39keepchain"></a>**A keep Word cannot satisfy it drops; FOP overflows the page.**
`w:keepNext` becomes `keep-with-next.within-page="always"`, which FOP writes as a penalty
of `KnuthElement.INFINITE` between the two blocks. Where a whole run of paragraphs carries
it - a numbered clause list whose every item keeps with the next, which is how a contract
template is written - the breaker has no legal break anywhere in the run, and rather than
break it FOP puts the lot on one page and lets it run off the bottom. Measured on a
document with 88 `keep-with-next="always"`: **one page held 1,037 lines and ran to
y=7693.5 on a 792pt page**, where Word spreads that content over fourteen; a second, with
10,011 of them, ends 42 pages short of Word (Word's page 50 ends at y=521.7, ours at
675.2). Between them, **52 pages** - the largest single page deficit of the three corpora.

Word applies `w:keepNext` locally: the paragraph is kept with the next where the two fit
on a page together, and where they do not the keep is simply ignored at that point - the
heading stays with the first lines of its paragraph and the rest flows on. So the keep
chain is bounded (`WordFlowLayoutManager.boundKeepChains`, on the element list the flow
returns, after space resolution has turned the `BreakElement`s into penalties): where the
height accumulated since the last break the breaker may take is more than three times the
page's available BPD, the infinite penalties of that chain are reduced to a large but
finite one (900 against FOP's 1000). The breaker can then break inside the chain, and
because the penalty is still large it breaks there only where it must. Nothing changes for
a keep chain that fits, and that is every keep in a document Word lays out the same way.

**Three times the page, not one.** The height summed there is the flow's own element list,
where a table's rows are boxes beside the block that holds them and where line heights each
a little taller than Word's accumulate, so it over-estimates what the page must hold.
Measured on a 71-page document: its widest keep chain sums to 726859 against a 650900 body
- 12% over - and Word puts all 166 lines of it on one page; bounding that chain gave the
document a 72nd page and cost the corpus a page-exact document. At three times the page
that document and the 1037-line overflow above are both at Word's own page count exactly
(**45/45**, where the overflow gave 35), and 2.5x, 4x and 6x are each worse on one of the
two (46, 44 and 42 pages). Properties
`docx4j.convert.out.fo.wordLayout.boundKeepChains`, `...keepChainPenalty` and
`...keepChainTolerance`.

<a id="s39rowchain"></a>**A chain of table rows is bounded at the page itself (17.3.1).** Rows
are kept with the next row by the first cell's `w:keepNext` ([below](#s39rowkeep)). A table
whose every row keeps is one chain, and its height is the rows' own, not the over-estimate the
3x allows for. The `table-keeps` probe measures it (corpus document 7396's shape, P5a): 30
exact 30pt rows, each keeping with the next, with and without `w:cantSplit`, started two thirds
down a page. Word moves the table to a fresh page, fills it (rows 1-23) and breaks there, at
modes 12, 14 and 15 alike. Bounded at three pages, the 900pt chain stayed whole, and FOP ran it
off the bottom of the page: rows 27-30 and the paragraph after the table were not painted at
all. So a chain whose infinite penalties are all the table stepper's breaks between rows
(`WordFlowLayoutManager.isTableContent`) is bounded at one page; every other chain keeps the
3x. With that, all three modes' cases are on Word's pages. Property
`docx4j.convert.out.fo.wordLayout.keepChainRowTolerance` (1.0).

Measured over the three corpora and `real-c2` (b83 against b81h):
- **10730** +9 lines, at Word's 5 pages (it was 4): ledger7's "keeps out of cells".
- **1679** +2 lines.
- **13743** (class 2n) -22 lines and a page over Word's 45. It ran a row chain off its page
  22 (lowest line at 788pt on a 792pt page, the rest unpainted) and now does not. But FOP's
  total-fit breaker breaks the bounded chain earlier than Word: our pages 21-23 hold 95, 118
  and 114 lines against Word's 111, 129 and 62. Word fills the page and FOP balances.
- Nothing else moves; no class 2 document loses.

The same probe settles two other readings:
- `w:keepNext` in a cell is honoured at every compatibility mode (its K1, K2 and K5 match
  Word at 12, 14 and 15), unlike widow control ([§6.7](#s67split)).
- A paragraph keep chain longer than the room left on the page is broken where it stands,
  not moved to a fresh page: `keep-chain-overlong` at modes 14 and 15, chains of half a page
  to two and a half, matches docx4j in 9 of its 10 cases (the tenth one paragraph apart at one
  break).

<a id="s39rowkeep"></a>**A table row keeps with the next row, and the last row with the
paragraph after the table, where the first paragraph of the row's first cell has
`w:keepNext`.** Word has no row-level keep; the paragraph property does the work. Measured on
the `table-row-keepnext` probe (three-row tables of exact 30pt rows at the foot of a page
with room for one row): a row whose **first cell's** paragraph keeps and whose last cell's
does not is kept - the whole table opens the next page (R2), exactly as a row every paragraph
of which keeps (R1); a row whose **last cell's** paragraph keeps and whose first cell's does
not is not kept - its first row stays behind (R3); nor is a row whose first cell's *second*
paragraph keeps while its first does not, though every other paragraph of the row keeps (R4).
Applied to the last row it keeps the table with the paragraph after the table (R5), and a
one-row table holding a kept table and a keeping paragraph moves whole (R6). (Microsoft's own
guidance, "apply keep with next to the whole row", is the safe instruction, not the rule.)

docx4j writes each paragraph's keep on its `fo:block`, and between two rows FOP honours it:
the cell's last block's keep becomes the cell's (`TableCellLayoutManager`), the cells' the
step's (`TableStepper`), and the penalty between the rows is infinite. **At the last row it is
lost**: `TableContentLayoutManager` removes the break element after the last row group ("the
breaking after the table will be handled by TableLM"), and what the table's layout manager
then passes out is the last *row's* own `keep-with-next` (`RowGroupLayoutManager`), never its
cells'. So the table could break from the paragraph after it, and a nested table from the
rest of its cell.

Measured on a 311-page report of 1,183 tables and 10,188 `w:keepNext` - most of them six-row
tables every paragraph of which keeps with the next, the last row with the empty (or
line-break-only) paragraph after the table, each preceded by a heading without the keep.
Neither side ever broke inside such a table, and Word ends 46 pages on the orphaned heading
to leave the table whole on the next. docx4j gave the document 277 pages: our pages began
with the invisible paragraph Word had kept on the page before **22 times to Word's twice**,
and with the kept unit that much shorter (the table without its trailing 21.6 or 43.6pt) it
fit the space left at the foot of the page where Word's did not. Word pushed a unit to the
next page, leaving a median 110pt of the page unused, some 170 times to our 59; the 34 pages
are that slack (23 pages of it) and the units' own heights. `TableWriter` now marks the
`fo:table-row` `keep-with-next="always"` where the first block of its first cell carries it -
a numbered paragraph by its list body's block, a nested table by its own first row, so the
keep climbs through the cell of the table it sits in. Header rows are not marked. Property
`docx4j.convert.out.fo.tables.rowKeepWithNext`.

<a id="s39rowwhole"></a>**Such a row holding a nested table is kept whole (17.3.1)**, as
`w:cantSplit` keeps it. Measured on the `table-nested-rowsplit` probes (corpus document 12301;
mode 15): an outer row of a paragraph and a 20-row nested table, 280pt, starting with 152pt left
on the page. Without a keep Word splits the row there, as docx4j does (a); with `w:cantSplit` it
moves the row whole (c); with `w:keepNext` on the row's first paragraph it moves it whole too (d),
where docx4j split it. Only where the keep is a **paragraph's**: a row whose cell opens with the
nested table, keeping by that table's heading row, is not marked. Word moves those whole too -
12301's layout table, one report section per row - but where a run of them cannot fit a page it
breaks a keep between rows, while FOP, given each row kept whole, did not bound the chain
([above](#s39rowchain)) and ran 12301's page 146 72pt past the body (gate b144). Rows without a
nested table are unchanged; the probes measured none. `TableRowKeepTest`.

<a id="s3emptyadd"></a>**The report's heading seam, resolved.** Its 53.8pt from a table's last
row to the heading after it was read here for a day as an empty paragraph's space-after
*adding* to the heading's space-before, against the "larger of" rule above. Three probes said
otherwise - `spacing-empty-before` (larger-of after a text, an empty and a break-only
paragraph, and after a table), `table-nested-trailing` (the paragraph after a nested table gets
no line, the empty body paragraph keeps its line and its space-after, as docx4j draws them)
and `spacing-empty-heading` (larger-of whether the target is plain, numbered, keep-with-next,
spaced by its style, a Heading 3 clone, or after an empty paragraph spaced by its own style,
with or without `w:ind`; 9.4 to 9.9pt over the empty line in every case, 11.6 where the style's
line spacing makes the line taller). The paragraph before the report's headings is not empty:
it is a **single `w:br`** and nothing else, which Word draws as two lines - the row 21.6, two
11.15pt lines and the heading's 10 are 53.9. docx4j drew one: the leading-break rule of §4.3
gave a break which opens a paragraph its empty line only where something visible followed it,
so a paragraph of one break had the mark's line and not the one before the break (a paragraph
of two breaks was already right, the first break being followed by the second). It now opens
the paragraph whether or not anything follows. The probes' page-break seams were all
measured with `pdftotext` positions, the report's with the same tool over 152 instances.

<a id="s310"></a>**Space-after against a footnote area (open).** One measured data point,
not yet a rule docx4j applies: where a paragraph's last line would fit at the foot of a
page but its space-after would reach into the footnote area, Word declines that line (its
box fitted by 5pt without the 8pt space-after), and widow control then moves the line
before it as well. FOP discards space-after at any region end, so it keeps the line. The
`footnote-space-after` probe (24pt space-after against a footnote area, and against a plain
page bottom as a control) exists for this.

<a id="s311"></a>**The foot of a page, to the thousandth of a point (open; the renderer's).**
Word fits a paragraph's last line at the foot of a page by its single height - the leading a
line multiple adds and the space after hang over the margin (round `pagebottom`, 25 probes, both
Words, in 0.4pt steps) - and it adds the lines' heights up unrounded: round `footladder` (14
probes; Word for Mac, Word for Windows staged) steps the foot of the last line across the
bottom margin a twip at a time and then, holding the spacer, by the number of filler lines whose
heights are not whole twips (Arial 11 single is 12.6489pt, so each moves the foot 0.0011pt;
Normal's Arial 11 at `w:line` 259 with 8pt after, 0.0003). Word sets the line with its foot at
the margin (+0.0000, with the test line at an exact height) or 0.0005pt inside it, and carries it
at every step past the margin, the least of them +0.0001, +0.0006, +0.0010 and +0.0040 in the four
fine ladders on that side; one step, 0.0002 inside after three Normal lines, is carried. So its edge is zero and its arithmetic good to about 0.0005pt: no twip, device
dot or millipoint in it.

docx4j states a line's height in the FO to the millipoint and the renderer lays out in whole
millipoints, so each line is up to 0.0005pt out and a page of them several thousandths: Normal's
line, 13.650299pt, is laid at 13.650, and `footladder`'s fk13 is set by docx4j at all 27 steps
from +0.0001 to +0.0079 where Word carries; Arial 11 single, 12.648926, is laid at 12.649, and
fk08 is carried at -0.0005 where Word sets. Bench redline a1899173ff's page 6 is the case in a
document: its last paragraph's second line ends 0.002pt above the margin in docx4j (baseline
768.667, descent 2.331, margin 771.0), the millipoint heights from the table above to that line
sum 0.0048pt less than the exact ones, and Word carries the paragraph (two lines, widow control)
to page 7. A page's foot falls within a few thousandths of its margin about once in a thousand
pages or two, and no rule in docx4j can settle it: the renderer would have to carry the exact
heights' remainder down the page.

---

## 4. Line breaking and justification

Applied by the layout managers in `org.docx4j.fop.wordlayout`; all off with
`docx4j.convert.out.fo.wordLayout=false`.

### 4.1 Greedy breaking

Word breaks lines greedily (first fit): a line takes every word that fits and breaks at the
last opportunity before the first word that does not, with no look-ahead; a trailing space
hangs past the end of the line. FOP's Knuth-Plass algorithm optimises the whole paragraph,
so with identical fonts and widths the two break about a quarter of ragged-right lines
differently, and every later line and page moves. Because FOP exposes no first-fit option
(its breaking algorithm is a private inner class of `LineLayoutManager`), docx4j-export-fo
carries a copy of FOP 2.11's `LineLayoutManager` with a greedy loop. Measured: ragged prose
line parity 72% -> 100%, justified 63% -> 98%.

### 4.2 Space compression on justified lines

Word compresses a justified line's spaces - to about three quarters of their natural width,
the glyphs unchanged - to pull one more word onto the line, and does so **only from
compatibility mode 15**. Measured across the corpus goldens, 3,498 justified lines: in mode
15, 34 of 50 documents have lines whose spaces are down to 0.76 of their natural width; in
modes 11, 12 and 14, and in documents with no mode at all, not one line in 2,102 goes below
0.94, which is within the goldens' own rounding.

`docx4j.convert.out.fo.wordLayout.maxSpaceShrink` is the limit as a fraction of the spaces'
natural width; the default 0.24 is the value at which the justified probe breaks 98% of its
lines as Word does (0.20 gives 78%, 0.30 gives 74%). For a document below mode 15 docx4j
writes `docx4j:space-shrink="0"` on `fo:root` and the line manager caps the allowance with
it. Setting the property explicitly applies it to every document.

Being inside that cap is **not** enough. <a id="s42ratio"></a>**Word compresses only where
the compression is less than half the stretch the other line would take (17.3.1)**, each as a
fraction of its own line's natural space width. The `justified-compression-decision` probe
measures it: 159 two-line justified paragraphs, each built so that bringing the next word up
needs every space compressed by c and leaving it stretches the shorter line's spaces by s, on a
grid of c 3-24% against s 8-80%. The grid ran in Carlito, Liberation Sans and Liberation Serif
at 12pt (no 1/300-inch size rounding), with 6 to 36 spaces on the line, plus 1035's numbered
first lines. Word brought the word up exactly where c < s/2, in every face and whatever the
number of spaces; at exactly half it went both ways. The numbered lines follow the same rule,
measured after the tab. 17.1.0's rule - an alternative stretched by at least 30% - got 39 of
the 159 wrong both ways: it refused 3% against an 8% stretch, and it took 18% against 32%.
The ratio rule gets 155 right, and the 4 it misses are the knife edge. It also fits the eleven
corpus lines that set the old rule, among them refusals of 22.5% against 38.5% and 15.1%
against 16.1%. `docx4j.convert.out.fo.wordLayout.compressionToStretch` is the ratio (0.5; 0
turns it off). `docx4j.convert.out.fo.wordLayout.minStretchToCompress`, 17.1.0's rule, stays
as a floor under it, default 0 (it was 0.30). The cap stands: Word took 24.0% against an 80%
stretch, and batch 44 measured it refusing 25%.

<a id="s42tab"></a>**Only the spaces after the line's last tab are compressed, and counted
(17.3.1).** A tab reaches the line breaker as its leader's glue, and the compression was worked
out over it as if it were space: on a numbered paragraph's first line ("3.6<tab>To purchase...",
`w:ind left=567 hanging=567`, the tab about 12pt) that made the needed compression some 77% of
what the spaces alone took, inside the cap, where they were really compressed 26-31%. Word
measures after the tab, as the probe's numbered lines above say, and refused those lines. Corpus
document 1035: four first lines and their re-wraps, 0.961 to 0.991.

<a id="s42shiftreturn"></a>**A line that ends in a soft return is justified**
(`w:compat/w:doNotExpandShiftReturn`, 17.1.0). Word stretches the spaces of a line ending
in a `w:br` with no type, inside a `w:jc="both"` paragraph, exactly as it stretches any
other line of it - unless the document sets that flag, which is one of the seven the Word
2007 default block writes and which no Word 2010 or later document carries: 21 documents of
the three corpora state it and keep the old behaviour, and every other document gains the
rule ([settings §2](word-layout-settings.md)). docx4j had the flag-on behaviour hard-wired for
every document: `BrWriter` writes the break as a nested `fo:block`, so the line before it
is the last line of a line sequence, and FOP aligns a last line by `text-align-last`,
whose value for a justified block is `start`.

The paragraph's block is marked `docx4j:justify-soft-return` by the fixups - only where
its **only** block-level content is soft returns, so that a line before a positioned
picture or a text box is not justified as well - and `WordLineLayoutManager` justifies the
last line of each of its line sequences bar the paragraph's own last one. It has to be the
line manager rather than the FO, because `text-align-last` is inherited and there is no way
to address the anonymous block a nested `fo:block` splits a paragraph into; and it has to be
done when the sequence is closed rather than when it is broken, since FOP puts the
infinite-stretch filler glue of an unjustified last line in at `Paragraph.endSequence()`.
The two exporter pathways put the break in different places - a sibling of the paragraph's
content in the XSLT one, nested in the run's `fo:inline` in the visitor one - which is why
the rule is expressed twice: as the line manager's own `knuthParagraphs` split (visitor)
and as `WordBlockLayoutManager` telling the manager that a block follows it (XSLT).
`CompatFlagsTest` measures both. Property
`docx4j.convert.out.fo.wordLayout.justifySoftReturn`.

**Measured over the three corpora.** The rule marks **36 documents** and about 130
paragraphs, and the harness's own aggregate does not move at all - no document's page
count, line count or matched-line count changes (one corpus gains 4 matched lines, the
other two are identical) - because justifying a line changes where its glyphs sit and not
where it breaks. The measurement is therefore the lines' right edges against Word's:
**49 lines move, 46 of them closer to Word and not one further**, recovering **2,878pt of
x**. Two lines that had ended 57.6pt and 3.5pt short of Word's right edge now land within
0.4pt of it. The rule fires only where a paragraph's whole block-level content is soft
returns - one that also holds a positioned picture, a text box or a column break is left
alone - which is why 36 documents carry it and fewer lines move.

### 4.3 Break opportunities Word does not take

Word does not break after a solidus, where UAX #14 lets FOP break: a URL, or a pair of
words joined by a slash, goes whole to the next line. Word does not break a line at a tab
either.

Word does break **before** a word which begins with a solidus, where UAX #14 does not (rule
LB13 forbids a break before class SY), so FOP made the space and the slash-led word one
unbreakable unit: measured, an 84.2pt header cell holding "Roll Number /Registration
Number" was painted "Roll" and then a 93.5pt "Number /Registration" running 6pt outside the
table, where Word sets "Roll Number " and "/Registration ". FOP's elements for it are
`box("Number") box(" ") box("/")` - the space is a non-breaking box - so the line manager
puts a zero penalty after it (and relaxes the infinite penalty in the justified form).

<a id="s43punct"></a>**Word breaks at a space before `, . : ; ? !`** (17.3.1), where LB13 forbids a
break before classes IS and EX "even after spaces". Measured on `break-after-space-uax14`:
ragged paragraphs whose first line holds `... WORD` with a point to spare but not
`... WORD ,`; for each of space-comma, -period, -question mark, -colon, -semicolon and
-exclamation mark Word ends the line with WORD and starts the next with the punctuation,
where docx4j took WORD down with it (the probe 0.50 -> 1.0000). A space before an ellipsis
(class IN) or an opening bracket already broke, in both. `WordBreakOpportunities` turns the
pair table's (X, IS) and (X, EX) from a prohibited break into an indirect one - a break only
across spaces, so `WORD,` stays whole - for each class X that may break across spaces before a
letter at all, so LB14's `( ,` and a no-break space keep their hold. Closing brackets and SY
are unmeasured and left alone. ledger8 counted 69 lines of its 80 near misses in this shape.
<a id="s43prefix"></a>**Nor between a letter and a backslash** (17.2.0). FOP's pair table
(`LineBreakUtils`) is generated from a Unicode version before 8.0, whose LB24 added
`(AL|HL) × (PR|PO)` - no break between a letter and a prefix or postfix character - so FOP
breaks `Quejas|\Clientes`, `US|$100` and `a|+b`. Measured on a 311-page corpus document whose
category column holds `Quejas\Clientes\Minoristas`: Word's line holds the token whole, three
times over; ours set `Quejas\Clientes` and put `\Minoristas` on the next line. It was found by
[§6.3's sizer](#s63breaks), which measured the column to the broken token and made it 18.95pt
where the whole token gives 21.35 (Word: 21.55).

Unicode 8's whole rule was tried first and is **not** Word's: implemented for every PR and PO
character it cost two corpus templates 1.000 -> 0.9643 and 1.000 -> 0.9685, on
`$table.temps_ligne$` tokens whose trailing `$` **Word puts on a line of its own** - Word
breaks between a letter and a dollar sign, exactly as FOP's older table does. So the rule is
the backslash's alone; a currency sign, a plus, a per cent sign and the rest of PR and PO
are left as UAX #14 has them, as is a backslash after a colon (`C:|\Program`) or a digit,
there being no measurement of those.

All three rules are stated once, in `WordBreakOpportunities`, which the autofit column sizer
measures with as well ([§6.3](#s63breaks)), so the sizer and the line manager cannot disagree
about where a token may break.

A `w:br` which **opens** a paragraph gets a line of its own, as one which ends it does:
measured, Word's gap after a one-line paragraph followed by
`<w:p><w:r><w:br/></w:r><w:r>...` is 25.7pt - two 12.85pt lines - where ours was 13.1pt.

A literal U+00AD in a `w:t` is dropped from the FO: FOP does not break at a soft hyphen and
most fonts have no glyph for one, so it was painted as a notdef box in the middle of a
word. Word shows one only where it breaks the line there. A `w:br` at the end of a
paragraph gets the empty line Word gives it.

#### The emergency break: a word too long for any line (17.1.0)

When no legal break will do, Word breaks the word itself. UAX #14, which FOP follows,
offers no break inside `KONS_ADATOK_SZERZODO_ADATAI_TERM_SZEMELY_LAKCIM_VAROS` or a rule of
underscores, so FOP painted the whole of it however narrow the measure: over the three
corpora **1959 lines were painted outside their page in 73 documents**, against Word's 207
in 20 - and Word's are deliberate overhangs.

Measured on a corpus golden, an insurance template of long placeholder tokens in a 279pt
cell. Word does two things, in this order:

1. **The word gets a line of its own.** The line before
   `tartóval):ELSEENDIFIF_csak_az_uzembentartoval_THEN(megegyezik` ends at x=453.9 with 85pt
   of the measure unused; Word did not fill it with the word's head.
2. **Then the word is broken wherever the measure falls** - mid-token, at the character, and
   with no hyphen: `...THEN(m` to the cell edge at 538.8, then `egegyezik...` on the next
   line. `KONS_ADATOK_SZERZODO_ADATAI_TERM_SZEMEL` / `Y_SZUL_HELY,` is the same.

So a word wider than the whole measure is split into one glyph mapping per character with a
zero-width break between each pair, and the greedy loop may take one of those breaks only
once the line holds nothing but that word - which is what makes step 1 happen, since until
then the ordinary break before the word is the last one that fitted.

Three limits:

- A word may be **several boxes** - a punctuation-led token like `«${(entries.…`, or a URL,
  which FOP maps to a run of boxes joined by infinite penalties - and every splittable box
  in the run is broken, all of them marked as one word so that "only once the word has a
  line to itself" still means the whole word (17.2.0). Before that the rule required a
  word to be a single box and such tokens were never seen as over-long at all: one ran to
  x=623.0 on a 595.3pt page. A box whose mapping cannot be split is left whole but still
  counted as part of the word, so it does not block a break in its neighbours.
- A mapping which carries a **substituted glyph sequence** - a complex script, or an
  OpenType feature FOP applied - is left alone: such a word cannot be rebuilt from its
  characters and the fragments would render unshaped. (Inert on every corpus document the
  rule touches.)
- **The word must be over the measure by more than an inch.** The rule has to be
  conservative, because a word which does not fit is very often a measure *we* got wrong
  rather than a word Word breaks, and breaking it then hides the real defect and costs a
  line. Measured over every corpus document carrying the shape, each word that overflowed by
  less than an inch was one Word fitted or let overhang - `BALES` by 2.6pt and `'A'` by
  1.4pt in a certificate whose columns Word autofits a fraction wider than we do (that
  document scores 1.000 without the rule and 0.826 with a 1pt tolerance); `CANTIDAD` by 20pt
  in a cell whose text Word turns on its side, where our measure is the unrotated width;
  `Telecomunicaciones.` by 20pt in a table whose grid we still fit wrongly. The words Word
  does break overflow by 78 to 345pt. The `table-autofit` probe's 23.976pt column against a
  23.988pt word - 0.012pt - is the smallest of them.

Kerning and glyph positioning inside the word are lost, which is the price of breaking it;
the word's total width is preserved exactly (the residual goes on the last character).
`docx4j.convert.out.fo.wordLayout.emergencyBreak=false` turns the rule off.

**The inch is now known to be the single most valuable number left in this rule, and why it
cannot yet be lowered** (b2-batch28). At 8pt instead of 72 the mean line parity rises 0.8816
to 0.8879 on the 191-document corpus, 0.8496 to 0.8532 on the 156 and 0.8810 to 0.8836 on
the 102 long ones - 1013 more lines matched, the medians up on all three, the probes
byte-identical, the corpus's largest single deficit 0.626 to 0.738 and four documents up by
0.12 to 0.26. On an unbiased quarter of the first corpus it is monotone (0.8967 at 72pt,
0.9005 at 36, 0.9011 at 18, 0.9051 at 8, 0.9052 at 1) with four documents up and none down.

What stops it is three documents whose **page count** it breaks, and they break because the
measure it is handed is wrong, not because the word is long. Instrumented, the worst fires
**166 times into measures of 5.2pt and 23.2pt**, gaining 529 lines and five pages: a column
that narrow holds one character, so breaking into it shatters the word rather than wrapping
it. The documents the rule is *for* fire 3 to 21 times into measures of 36 to 268pt. Neither
an absolute threshold (36pt leaves two of the three page counts broken) nor a relative one
(the largest win overflows its measure by only 6.7%) separates them, because the difference
is not in the word - it is that we sized those columns wrongly, and that document is the one
the triage ledger names for the content-autofit defect. **Lower the tolerance to 8pt once
that is fixed**; `docx4j.convert.out.fo.wordLayout.emergencyBreakTolerance` sets it in
points, so it can be re-measured without a build.

**Inside a table cell the tolerance is one twip** (17.2.0, [§6.11](#s611)). A column that
narrow is not always one we sized wrongly: read against the `w:tblGrid` Word kept on
re-save, one corpus table's first column is 21.55pt in Word too, and Word shatters its word
down fifteen lines. The inch stays for body text, where a wrong measure still hides behind a
break; `docx4j.convert.out.fo.wordLayout.cellEmergencyBreakTolerance` sets the cell's, and
the general tolerance caps it.

<a id="s43join"></a>**A suppressed break inside a word is not the end of the word** (17.2.0).
Around a break opportunity inside a word - after a solidus, before a backslash - FOP builds
`box, penalty(INF), glue, penalty, glue, box`, and where the line manager has made that
penalty infinite ([above](#s43prefix)) the glue behind it is no break either (Knuth: a glue
breaks only after a box). The emergency break's word detection stopped at the glue, so
`Contactos\Chicos` in a 21pt column was split as **two** words, each with its own token, and
`emergencyUsable` - which lets a break inside a word be taken only once the word has a line
to itself - then refused every break inside the second half while the first half's last
character shared its line: the corpus column that sets every other line at two characters
painted `s\Chicos` on one line, overflowing. The same shape had been there since the solidus
rule (`Contactos/Chicos` painted `s` and then `/Chicos` whole); the backslash rule brought it
into a column narrow enough to show. The detection now runs on past the join - but only a
join whose penalty is one the line manager itself suppressed (it keeps them), so the halves
are one word and one token, and the token is broken at the cell's edge through the join -
`Contactos\Chi` / `cos\Grandes` in the 100pt test cell, as any other 23-character word is.
"Only that join" was measured, not assumed: FOP puts the same `penalty(INF), glue` before
other things - a non-breaking space in justified text, a list label's tab - and a first
version that ran on past any glue behind an infinite penalty merged a checklist's `1.`
with what followed it and broke it `1` / `.` (1.000 -> 0.906). What the fix does cost is
the certificate §6.11 names: its `M/TONS` used to paint `TONS` whole past the cell, which
read as Word's line, and is now broken `M/TON` / `S` as its 36pt column calls for (Word's
row is 56pt, the grid-versus-`w:tcW` case), 0.826 -> 0.739 - the width error shown as
lines, as §6.11 accepts.

Measured over the three corpora, the conservative rule takes the lines painted outside their
page from 1959 in 73 documents to 1915 in 70, against Word's 207 in 20. Most of what remains
is not this rule's to fix: it is text beside a picture whose wrap we do not narrow (E24), a
dropped `fo:float` (E27), an over-wide grid, and cells whose text Word turns on its side.
What it does buy is line parity where the token *is* the content: two documents of one corpus
go 0.500 -> 0.661 and 0.559 -> 0.701, and a third 0.579 -> 0.673.

### 4.4 Tab stops

Where a tab starts is not known when the FO is written, so a mid-line tab is an `fo:leader`
of no length which the line manager sizes when the greedy loop reaches it; the paragraph's
block carries the stops it needs (`docx4j:tabs`, as `pos:align:leader` in twips from the
left margin, plus `docx4j:tab-default` and `docx4j:tab-ind`).

The stops, measured against Word's PDFs:

- the paragraph's `w:tabs`, the numbering's tabs, and the implicit stop a hanging indent
  makes at the left indent - which **`w:compat/w:noTabHangInd`** ("Do Not Create Custom Tab
  Stop for Hanging Indent") removes, travelling to the line manager as
  `docx4j:no-tab-hang-ind` ([§1.6](#s16settings)); beyond the last of them a grid at
  `w:defaultTabStop` (720 twips where absent);
- **all measured from the left margin**, not from the paragraph's indent;
- a custom stop clears the default grid stops before it, and the grid resumes past the last
  custom stop;
- a stop exactly at the current x is not the next stop;
- <a id="s44merge"></a>**a paragraph's own `w:tabs` merge with the ones it inherits** from
  its style chain, rather than replacing them (ECMA-376 17.3.1.38), and a
  `<w:tab w:val="clear" w:pos="..."/>` **removes** the inherited stop at that position
  instead of being copied through as a stop of its own (17.3.1.37).

What each alignment does with the text between this tab and the next (or the paragraph's
end): **left** - the text starts on the stop; **right** - the text's end sits on the stop,
its trailing space hanging past it; **centre** - the text's middle sits on the stop;
**decimal** - its `w:decimalSymbol` (default `.`) sits on the stop, and text holding none
is right-aligned on it.

Word cannot move backwards: a stop the text has already passed, and a right or centre stop
whose text does not fit before it, advance nothing. A **left** stop beyond the paragraph's
right indent - but still inside the text column - is honoured, and the line runs into the
indent rather than wrapping.

`StyleUtil.apply(Tabs, Tabs)` did the opposite - `destination.getTab().clear()`, on the
reasoning that "tabs are relative to each other" - which lost the style's stops wherever a
paragraph added one of its own, and left every `clear` in the result as an ordinary stop.
Measured against Word 365: a paragraph declaring `clear 6804` and `left 6379` on a style
which declares `clear 284` and `left 6804, 7938, 9072` and `right 10348` has Word putting
the text after its third tab at x=**466.65** (stop 9072), where falling through to
`w:defaultTabStop` 709 put ours at 403.0, on 30 blocks of that document; another, whose
style declares left stops at 284 and 8930 and whose paragraph adds 5103 and 7655, has Word
painting `"1.<tab>Artikelbezogene Prüfpunkte ..."` as one line with the text at x=28.3..485.0
where ours jumped to 283.5..499.2, and is 28.4..484.8 now. 25 documents of the three corpora
add tabs to a style which already declares some.

<a id="s44break"></a>**A tab which can reach no stop breaks the line.** Beyond the end of
the **reference area** - the text column, or the table cell - there is no stop for a tab to
reach, and Word ends the line there: the content after the tab starts the next line, with
the tab measured again from that line's start. Measured on `tab-clamp-right`, whose left
stop at 9355 twips is 539.75pt from the page's left edge, 16.4pt past an A4 page's 523.35pt
text column: Word writes "left stop 9355:" on one line and "SHORT" on the next at x=72, and
between them is a line of its own carrying nothing but the tab (which reaches nothing from
the line's start either) - the paragraph's two visible lines are 22.6pt apart where its
pitch is 9.1, and the trace shows the tab's glyph on a baseline 12.1pt below the first, in
the tab run's own font (the run has no `w:rPr`, so Word draws it in the document default,
11pt against the paragraph's 8pt). docx4j ran the text into the margin instead, to
539.8..567.7. The same golden's **centre and right** lines do not break: such a stop is
clamped at the right indent instead ([below](#s44clamp)).

`tab-leader-trailing` measures where the tab lands after the break. Its third entry is
"Two trailing tabs and a number`<tab><tab>`12" against stops `360:left;540:left;851:left;
9000:right:dot`: the first tab reaches the dot stop and its dots end at 521.3, the second
can reach nothing (the next default stop past 522.0 is 540pt, and the column ends at 523.35)
and so breaks the line, and the "12" after it is drawn at **x=90.0** - not at the left
indent, but on the 360-twip stop (72 + 18) which the re-measured tab reaches from the start
of the new line. docx4j had broken a word earlier, before "number".

Four kinds of tab do **not** break the line, each measured on a corpus document the rule
first cost a page:

- a tab whose stop draws a **leader** fills to the end of the line instead. A prospectus
  whose table-of-contents entries sit in cells 443pt wide against a `12000:left:dot` stop
  150pt past the cell: Word draws every entry's dots to the cell's edge (x=651.0) on the
  entry's own line, and breaking there put the dots on a line of their own and cost a page
  of the 23.
- a tab with **nothing after it** takes a line of its own **in the flow** and none **in a
  header or footer**. Measured on the `tab-trailing-cell` probe: `Avance esperado del
  proyecto<tab>` (145pt of 12pt serif) in cells 149 and 169pt wide, whose next default stop
  (36pt grid from the cell's edge) is past the cell, is two lines tall in Word and one
  without the tab; in a 189pt cell, where the stop fits, one line. The 311-page report has
  that row 128 times (`Avances y Demora del Proyecto<tab>` in a 3458-twip column, two lines
  in Word, one in ours before this). The header case was measured first, on a corpus header
  whose paragraph is a picture and seven tabs, the last two of which reach nothing (the grid
  past the last custom stop is 14.5pt past the header's width): Word's header is shorter than
  one line of that paragraph, so it gives them no line; breaking there made the header 38pt
  taller and pushed the document onto a second page. Whether the header's exemption is the
  region or the picture is not separated; the rule follows the region. A header whose
  paragraph is a picture and seven tabs, the last two of which reach nothing (the grid past
  the last custom stop is 14.5pt past the header's width): Word's header is shorter than one
  line of that paragraph, so it gives them no line; breaking made the header 38pt taller and
  pushed the document onto a second page. Word *does* give a trailing tab a line in
  `tab-leader-trailing`, whose second trailing tab starts 1.35pt short of the line's end
  rather than on it - not enough of a difference to rest a rule on, so the probe keeps a
  13.2pt gap there.
- below compatibility mode 15, a tab reaching a **custom** left stop past its **cell's** edge
  (`docx4j:tab-past-cell`, on the renderer's hook `tab-past-cell`). Measured on
  `tab-trailing-narrow-cell`: `0<tab>` with a stop at 720 in a cell 13pt wide inside is one line
  at mode 12 and two at mode 15; in a cell 24pt wide inside the same; a stop of the default grid
  past the edge breaks at both modes. Corpus document 4083's date row was 11pt too tall for it.
  Mode 14 is not measured, nor the body (`tab-clamp-right` is mode 15).
  **Known limit, accepted (Jason, 5 November 2026):** text after such a tab is past the cell's
  edge. Word does not draw it, `0<tab>1`'s "1" being absent from its text layer; docx4j draws it,
  over the next cell (x 108 over a cell starting at 95.8). No corpus document has a custom stop
  past a cell with text after the tab, so the hiding is not built.
- where what precedes the tab **does not itself fit**, the ordinary break wins: the line
  breaks at the last opportunity that did and the tab is measured again on the line it lands
  on. Measured on a form whose cell holds `1.1<tab>Technische Freigabe erteilt<tab>o`, which
  Word breaks before "erteilt". Until 17.3.1 the line manager did so only where the break
  before the tab fitted; where it did not, it gave the break up, laid the tab out as if it
  reached a stop, and the text ran past the cell. Measured on the 311-page report: `Configuración de Avance del
  Proyecto<tab>` in a 162.7pt cell was drawn to 7.5pt past the cell's edge where Word breaks
  before "Proyecto"; its 128 such cells were 3 of its 4 missing pages and 300 lines. (The allowance an earlier tab's stop past the available
  width bought the line is not room for more text, so it does not count towards the fit.)

In the line manager: a tab whose stop lies past `lineWidth + endIndent` commits the line
before the tab's own Knuth elements, re-measures it, and - where it reaches nothing from
there either - commits again after it, so the tab has a line to itself. A line holding only
a tab takes its height from the block's font rather than from the leader's rule thickness
(which is a hairline; a form whose section rules are leader-only paragraphs was 12.7pt above
Word's lines at the top of its first page and is now 1.6pt below them).

<a id="s44clamp"></a>A **centre, right or decimal** stop beyond the right indent is **clamped**
instead, so that the text it aligns ends on the indent. Measured on a centred footer whose
stops are `4252:clear;8504:clear;9355:center` on a 595.35pt page with 56.7pt margins - a
481.95pt content width, and a centre stop at 467.75pt from the margin, so the centred text
would end 11.3pt past the content edge: Word draws **one** line filling the width, 56.7 to
538.6, where the unclamped tab overflowed and wrapped a fragment onto a second line (18 Word
pages against our 20, the footer region 18.4pt tall instead of 9.2). In the line manager:
`width = min(stop - x - alignedOffset, lineWidth - x - followingWidth)`, and a clamped tab does
not raise the overhang that lets a line run past the indent. A line holding a tab is **sized**
from the left indent whatever the paragraph's `w:jc` - the stop a tab reaches is the same one
it would reach on a left-aligned line - and the line, its tabs' widths counted in, is then
**aligned as a whole** by the `w:jc`. Measured: six consecutive tabs advance 216pt in Word,
where the former three-no-break-space stand-in advanced 54pt.

<a id="s44jc"></a>**Alignment.** Measured on the `tab-jc` probe (A4, Times New Roman 12pt,
1in margins: a 451.3pt line, centred on 297.65, ending at 523.35). A trailing tab after
87.7pt of text takes 20.3pt to reach the 180pt default stop, so the line is 108pt: Word
draws the text at 243.7..331.4 centred (the 108pt line centred on 297.65) and at
415.6..496.6 right-aligned (the 108pt line ending at 523.35). With a custom left stop at
6000 twips the line is 300pt whatever text it holds, and Word starts it at 147.7 centred
and 223.5 right-aligned. A leading
tab is a fixed leader inside the line and was already aligned with it; a mid-line tab is
sized from the left indent too, and the whole line is then aligned. A **justified**
paragraph is the exception: the tab absorbs the slack and Word lays the line out from the
start (x=72 in the probe). A stop that reaches past the available width fills the line, so
`w:jc` cannot move it any further - Word cannot move backwards.

docx4j drew every such line flush left before 17.1.0 (`tab-jc` max dx 372.4pt -> 0.36pt).
Three documents of a 40-document corpus slice have a centred or right-aligned paragraph
containing a tab.

**`w:compat/w:forgetLastTabAlignment`** ("Ignore Width of Last Tab Stop When Aligning
Paragraph If It Is Not Left Aligned") is exactly what would turn this rule off, and reading
it was measured and rejected in 17.1.0: the one corpus document which states it fell when
§4.4jc was switched off for it ([settings §4(e)](word-layout-settings.md)). The rule is
unconditional, and the `compat-breaks` probe pair carries the shape for a golden.

<a id="s44jcboth"></a>**...and the justified exception is narrower than that.** Word draws
the distinction at what follows the **last** tab. Where a tab is the last thing on the line,
or the words after it do not reach the end, the tab absorbs the slack and the line is laid
out from the start - which is the `tab-jc` probe, whose trailing tab Word leaves at x=72.
Where text *follows* the tab, Word justifies that text to the right indent as it would on
any other line: measured on a numbered clause reading `1.1.<tab>Настоящий договор ...` in a
`w:jc="both"` paragraph, the words and the tab position are ours exactly (both put the text
at the same x) and Word stretches the spaces to **x1=560.1** where the start-aligned line
stopped at 530.8 - **29.3pt of stretch lost**, on every such line of the document. The
stretch is FOP's, applied to every stretchable area of the line, so the line manager keeps
`JUSTIFY` only where nothing stretchable sits *before* the last tab - which is the ordinary
shape, a label or a number and then the tab; otherwise the tab's settled width would no
longer put the text on its stop. **784 blocks in 83 documents of the three corpora carry
both a tab and `w:jc="both"`.**

<a id="s44leader"></a>**Leaders.** `w:leader` `dot` and `middleDot` draw dots (FOP repeats
the font's own dot, as Word does; a dotted rule does not match); `hyphen`, `underscore` and
`heavy` draw a rule; anything else nothing. The leader a tab draws is the leader of **the
stop it reaches**, which is settled at layout time like the width. Until 17.1.0 the n-th
tab of a paragraph took the leader of the n-th stop, which is right only where the tabs and
the stops correspond one to one: a table of contents whose stops are
`360:left;540:left;851:left;9990:right:dot` gives its one-tab entries ("Foreword" then the
page number) the *first* stop's leader, so Word's dots ran the width of the page and ours
painted nothing - 150 such lines in one corpus document, and the class covers at least
seven of 157. The trailing-tab shape (`…<w:tab/><w:t/><w:tab/>`) is the same defect from
the other end: the tab that reaches the dot stop is the first of the two.

Since the FO cannot know which stop a tab will reach, it asks FOP for the **paragraph's**
leader - the first of its stops that draws one - and the line manager settles each tab
against the stop it resolved: it keeps that area, blanks it where the stop has no leader,
or, in the rare paragraph mixing dot and rule stops, builds the other kind
(`LBP.setLeaderPattern`). `docx4j:tabs` on the block, which carries every stop's leader, is
the single source of truth.

<a id="s44phase"></a>**Where the dots start.** Word's leader dots sit on a **grid fixed to
the reference area**, not on the end of the text: a leader holds exactly the whole grid
cells which fall inside its tab, so it opens with a blank of between nothing and one dot and
ends the same distance short of the stop. Measured on `tab-leader-trailing` and
`tab-leader-resolved`, whose dots step 3.121pt: all seven leader runs across the two
documents begin and end on one grid anchored at the 72.02pt left margin, to within the
0.05pt the PDF's own rounding allows, and every run's dot count is exactly the cells inside
it. So Word writes "1. Scope ....." where docx4j wrote "1. Scope.....".

`leader-alignment="reference-area"` is what XSL FO offers for this and docx4j writes it, but
FOP 2.11 reads the property in its RTF renderer alone (§10) and begins each leader's dots at
the leader's own left edge. The phase is therefore applied in the line manager: a dot
leader's area becomes a blank of `(-x) mod period` followed by FOP's own repeating area
(`LBP.PhasedLeaderArea`; `period` is the `FilledArea`'s unit width, and `x` the tab's start
from the left margin). The dots then land within 0.1pt of Word's on the corpus TOC lines
measured. A **rule** leader is continuous and has no phase.

**A leading tab** - one before any visible content on the line - is instead an `fo:leader`
of fixed length to the next stop, computed at FO-generation time, so code blocks and
hanging first lines indent as Word indents them. A fixed-length leader does not set
`text-align-last="justify"`; only a stretching one needs it.

**...but only where the stop it reaches is a left one** (17.1.0). A fixed leader of the
stop's own offset lays a right stop out as a left one: the text after the tab *begins* on
the stop where Word makes it *end* there. Measured on a corpus footer whose only content is
`<w:tab w:val="right" w:pos="9356"/>` then "Page 1 von 2": Word ends that text at x=540.3,
and the 467.8pt leader began it at 539.8, 46pt past the margin. It went unnoticed while such
a line merely overflowed; the [rule above](#s44break) that a tab which can reach no stop
breaks the line turned the overflow into a wrap and cost a footer line on every page of
three documents. A leading tab reaching a centre, right or decimal stop therefore takes the
ordinary zero-length `docx4j:tab` leader and the line manager settles it, exactly as it does
for such a stop anywhere else in the line. The hanging indent's implicit stop and the
default grid are left stops, so a second leading tab landing on the grid keeps its fixed
leader. 325 blocks in 60 documents of the three corpora carry a right, centre or decimal
stop in a block which is not itself right-aligned.

**Table-of-contents entries** (first stop right-aligned with a dot leader) keep the
stretching leader and `text-align-last="justify"` they have always had: their stop is the
right margin, and a stretching leader absorbs the width an unresolved
`fo:page-number-citation` loses when it resolves.

**A leading tab is not an entry's tab** (17.3.1). A paragraph whose style has that shape
but whose tab comes first - nothing but tabs and fields before it - reaches the stop a walk
from the line's start finds, which is exact there, and is laid out against it like any other
tab. Measured on corpus document 7235, whose check-box paragraphs (`FORMCHECKBOX<tab>text`)
are in such a style hanging 284 twips: Word sends the tab to the hanging indent's stop and
starts the text there, where the stretching leader started every line 14.2pt to the left and
stretched its last line across the column (line parity 0.65 to 0.83). On the visitor pathway
the field's code had counted as text before the tab (`XsltCommonFunctions.paragraphLeaves`
returned `w:instrText`, which is never drawn; the XSLT pathway counts `w:t` alone). The
document comes out a page longer than before, 17 against Word's 15: with its text where
Word's is, its cells are seen to be about 3pt narrower than Word's, the grid of a percentage
table below mode 15, which the old leader had masked.

<a id="s44tocstop"></a>**...but the leader ends on the entry's own stop, not on the
paragraph's right indent** (17.1.0). `text-align-last="justify"` stretches to the block's
end-indent; Word stretches to the stop the tab reaches, and where that stop lies outside
the text column Word lets the entry overhang the margin. Measured on an A4 document with
72pt margins - a right edge at x=523.35 - whose `TOC1` style declares
`<w:tab w:val="right" w:leader="dot" w:pos="9350"/>` (x=539.5): all **308** of Word's entry
lines end at 539.6 where ours ended at 523.3, and being 16.2pt short of Word's measure six
entries took two lines where Word takes one. The block's `end-indent` is set to
`text column - stop`, clamped at the page edge, and only ever *outwards*: the stop tested is
the paragraph's **first**, and where it lies well inside the text column a later stop - or
the right indent - is what the entry's tab reaches. (Pulling the end-indent in fired on 72
blocks of one corpus document and cost it 0.025 of line parity.) **9 documents of the three
corpora declare a TOC stop more than 2pt from their text column**; in the rest the stop is
the right edge and nothing changes.

<a id="s44toc"></a>Its one cost is the phase above: a stretching leader's width is settled
by FOP's justification, after the line manager has been and gone, so its dots begin on the
text where Word's begin on the grid. 18 documents of the three corpora and about 797
lines carry the shape. Since 17.1.0 moves the page number's width to the tab itself
([below](#s44pageref)), such an entry can go through the ordinary resolved-tab path
instead - and get the phase with it -
and `docx4j.convert.out.fo.wordLayout.tocStretchingLeader=false` does that.
**Measured, the two are a wash**, which is why the stretching leader is still the default.
On the corpus document with the most of them, Word's first dot on five consecutive
entries is at 132.05 / 126.77 / 248.26 / 190.15 / 142.61; the stretching leader puts it at
132.45 / 126.07 / 249.59 / 190.92 / 143.24 (mean error 0.77pt) and the resolved tab at
132.00 / 127.00 / 247.00 / 189.50 / 144.50 (0.82pt). Line parity did not move on any of
the four documents holding the most of them (0.8494, 0.7651 and 0.9212 unchanged, 0.9240
to 0.9220). What those lines had been losing was not the geometry but the harness pairing
them on their exact dot count, which its leader-run normalisation now settles.

<a id="s44pageref"></a>**A page number is put on its stop, whatever FOP measured it as.**
Every other right, centre or decimal stop whose text holds a page reference used to land
short, because FOP measures an unresolved `fo:page-number-citation` as the placeholder
`MMM` (`AbstractPageNumberCitationLayoutManager`, fop-core 2.6 to 2.11) and the line
manager subtracted that width from the tab. Measured against Word's PDF of a 311-page
document (stops `1320:left;9350:right:dot`, DejaVu Sans 8pt): Word puts the number's right
edge on the stop, 539.74pt, on every line, where ours ended 529.0 - 10.7pt short, which is
`MMM` 20.71pt against "61" 10.18pt; another document was 25pt short on 53 lines, and 37 of
the 236 corpus documents with placed tabs have the shape. Word's rule is that the width a
page number gives up when it resolves belongs to **the tab**, not to the line's right end,
so the line manager pairs such a tab with the number that follows it and widens the tab by
exactly what the number loses when FOP resolves it (`TabPageNumberWidth`, a `Resolvable`
registered beside FOP's own; the tab's notification also puts back what the number's took
off the line). FOP's own redistribution could not do it: it applies a variation factor to a
justified line's stretchable areas, and a tab of a settled width on a start-aligned line has
neither.

<a id="s44missingbm"></a>**A reference whose bookmark is gone prints Word's error text**
(17.3.1; 17.1.0 to 17.3.0 kept the cached result). Editing routinely leaves fields pointing at
bookmarks the document no longer has: one corpus document emits 150 `PAGEREF` fields and 683
`REF` fields and holds not one bookmark. Word's PDF export re-evaluates `REF` and `PAGEREF`,
and for such a field prints **"Error! Bookmark not defined."** (`PAGEREF`, a table of
contents' page numbers among them) or **"Error! Reference source not found."** (`REF`).
Measured over the four corpora: every one of the ~1,000 such fields in 12 documents, whatever
the field cached - 6761's cached result is already Word's Slovak error text, and Word's PDF
prints the English one. The language is that of the Word which evaluates the field, not the
document's: the corpora's cached error strings follow the author's Word (a Russian document
caching the English text, a document whose default language is English caching the Slovak),
and our English Word printed English throughout. The text takes the field result's formatting
(capitals from a `TOC1` style with `w:caps`) with **bold toggled**: next to a bold entry the
error is regular, next to a regular one bold. docx4j writes the English strings
(`docx4j.convert.out.fo.fieldErrors`, `en`; `cached` for the 17.3.0 behaviour), matching
names as Word does, ignoring case, in every story. HTML output keeps the cached result.

Where the bookmark is present a reference is made as before. Where it is not, the cached
result had been kept since 17.1.0 for want of a target: an `fo:page-number-citation` whose
`ref-id` is never emitted is painted as **nothing at all** by FOP, so all 150 numbers had
vanished (and the entries' dots with them, since the line ended early). Scored: that
document (8695) +1,336 lines, 0.774 to 0.974, its error strings Word's to the count (150 and
624), and 174 to 180 pages against Word's 179 - the one over an older front-matter offset;
eight more documents up, none down. A form field's own bookmark lies inside its field, which
docx4j's preprocessing collapses, so the bookmarks are read from the document as loaded.

<a id="s44tocbreak"></a>**A contents entry breaks before its page number's tab (17.3.1).** Where
the number does not fit after the entry's text, Word takes the tab down with it, and the dots run
on the next line from the indent to the number. Measured on corpus document 11657's 222 pages of
`toc 2` entries (`4.46<tab>Constante «...type»<tab>65`): Word sets "4.46 Constante
«comptabiliteTiers.operationTiers.paramTypeFacturationImputation.type»" and then "...... 65", and
an entry whose token does not fit after "Constante" as "4.43 Constante", the token, "...... 63".
FOP allows no break before an `fo:leader` (a box, then an infinite penalty), so docx4j broke inside
the text - the token went down to join the number - or, where token and number fitted no line
together, set the number against the token past the margin with no dots ("«...type»63").
`XsltFOFunctions.tabToFO` now writes a zero-width space before the stretching leader: a break the
first-fit line manager takes only when the number does not fit, and which FOP leaves out of the
text area. The number it is measured against is the shape of the page number, not FOP's
placeholder: `FldSimpleWriter` puts the shape of the number the `PAGEREF` last held on the
citation (`docx4j:placeholder`, "00" for "60", a roman number as it stands), and
`WordPageNumberCitationLayoutManager` measures an unresolved citation by it. Against "000" (18pt
in Times 12, where "60" is 12) entry 4.38, whose token ends 14.6pt short of the stop, went to
three lines where Word fits its "60" after the token. Gate b157: 11657 +42 lines (FOP's
overflowing-line warnings on it 27 to 3), 6416 +19, nothing else moved.
`docx4j.convert.out.fo.wordLayout.tocBreakBeforeTab`. `TocBreakBeforeTabTest`,
`PageNumberCitationWidthTest`, `PagerefMissingBookmarkTest`.

A right `w:ptab` is resolved as a right tab stop at the end of the line, by the same line
manager. With `wordLayout=false` no stops are written, and a mid-line tab keeps the
three-space stand-in.

### 4.7 Automatic hyphenation

Off unless the document asks for it: `w:settings/w:autoHyphenation`. A paragraph whose
effective `w:pPr` carries `w:suppressAutoHyphens` is never hyphenated. The rules the line
manager then applies, all of them Word's:

- **A word that does not fit is hyphenated**, at the **last** hyphenation point that fits
  (greedy, like the line breaking itself).
- **`w:consecutiveHyphenLimit`** caps how many lines in a row may end in a hyphen; 0, and
  the absent case, mean no limit. Counted within a paragraph, which is as far as one line
  manager sees.
- **`w:doNotHyphenateCaps`** leaves a word written entirely in capitals whole. Applied
  where the whole word is known, so no hyphenation point is inserted in it at all.
- The **last line** of a paragraph cannot end in a hyphen, because the greedy loop's last
  break is the paragraph's own forced break. Word has no rule against hyphenating the
  *second to last* line, and neither does this.

<a id="s47zone"></a>**The hyphenation zone does not fire.** `w:hyphenationZone` is
documented as the largest gap Word tolerates at a line end before it hyphenates, and
docx4j applied it that way until 17.1.0. Measured against Word 365's goldens for the
`hyphenation` (zone 360 twips = 18pt) and `hyphenation-zone` (zone 720 = 36pt) probes,
which hold the same prose: Word's line breaks are **identical** in the two documents
except where `w:consecutiveHyphenLimit=2` or `w:doNotHyphenateCaps` - the other two
settings the second probe carries - explains the difference, and Word hyphenated lines
whose gap without the hyphen was 16.71pt to 34.09pt, well inside the 36pt zone. So the
zone never decided anything. Enforcing it cost 12 of the 13 first divergences in probe 2
and 1 of the 5 in probe 1 (line parity 47% and 83%).

The plumbing stays: `docx4j:hyphenation-zone` still travels on `fo:root`, and
`docx4j.convert.out.fo.wordLayout.hyphenationZone=true` restores the 17.0.5 behaviour.
Its default, where the element is absent, is Word's UI default of 0.25 inch (360 twips)
in US measurements - 0.75 cm in metric ones; all four corpus documents that switch
hyphenation on carry `w:hyphenationZone w:val="425"` explicitly, and ECMA-376 17.15.1.44
gives no default.

<a id="s47shrink"></a>**Two space-compression limits.** §4.2's `maxSpaceShrink` is what
Word pays to pull a **whole word** onto a justified line (measured at up to 20.5% on
these goldens, and 0.24 is the corpus default). It pays much less to take a longer
**hyphenation fragment** - the piece of the word that stays on the line - when it is
hyphenating anyway: fitted to the goldens' 124 lines with exact glyph widths, Word
accepted fragments costing 1.2% and 6.0% of the line's spaces and rejected 13.5%, 14.5%,
22.0% and 25.6%. `docx4j.convert.out.fo.wordLayout.maxHyphenSpaceShrink` is that limit,
default **0.10**; it is capped by `maxSpaceShrink` like everything else. It accounted for
3 of the 5 first divergences in probe 1.

<a id="s47caps"></a>**Pattern lookup folds case badly.** FOP's `Hyphenator` matches the
patterns through the pattern file's own class table, which is lossy for a word written in
capitals: with fop-hyph's en patterns, APPROPRIATIONS came back AP-PRO-PRIATIONS where
Word breaks it APPROPRI-ATIONS, and DEPARTMENTS gained a spurious DEPARTMEN-TS. The word
is lowercased before the lookup (the offsets are unchanged, and a mapping that changed
the length is discarded so they stay valid), so capitals break where the same word in
lower case breaks.

**Minimum letters either side.** Word's are 2 before the hyphen and 3 after
(de-scribes, re-sponsibilities, ex-ceeded in the goldens). FOP's
`hyphenation-remain-character-count` / `-push-character-count` default to 2/2, which is
what docx4j leaves them at: raising the push count to 3 would lose breaks Word takes.

**Where this leaves the probes.** 121 of Word's 124 lines (`hyphenation` 95% line parity
from 83%, `hyphenation-zone` 100% from 47%), and the same line breaks in both, as Word has
them. The residual is one dictionary difference at the end of `hyphenation`, which costs
the three lines after it: Word breaks TRANSFOR-MATION where the en patterns give
TRANSFORMA-TION.

**Patterns.** FOP hyphenates from TeX pattern files, and neither FOP nor docx4j ships any:
without them nothing is hyphenated, whatever the document says. The usual source is
`net.sf.offo:fop-hyph`, which is not under the Apache licence, so an application that
wants hyphenated output adds it (or its own patterns) to its own classpath. It is a
test-scope dependency of docx4j-export-fo and a dependency of the layout-fidelity harness,
and of no published docx4j module.

**Language.** FOP chooses patterns by the block's `language` and `country` properties,
which docx4j has always written from the paragraph's effective `w:lang`
(`org.docx4j.model.properties.run.Lang`). Two limitations follow: Word chooses per run,
while FOP reads its hyphenation properties from the block, so a paragraph mixing languages
is hyphenated in the paragraph's own; and a `w:lang` carried only by the paragraph mark
never reaches the effective `rPr`, because `StyleUtil.isEmpty(RPr)` does not count
`w:lang`.

**Word needs a dictionary too.** Measured: of the four corpus documents which set
`w:autoHyphenation` (de-AT, de-DE, sl-SI, pt-BR), Word 365 on the English reference
machine hyphenated not one word - the only hyphens at its line ends are hyphens the text
itself contains. Word hyphenates only where the proofing tools for the run's language are
installed, which the docx does not record; docx4j hyphenates wherever it has patterns.

`docx4j.convert.out.fo.hyphenate` overrides the document either way: `true` hyphenates
every paragraph that does not suppress hyphenation (what the property did from 8.3.3), and
`false` hyphenates nothing. Unset, the document decides.

Probes: `hyphenation` (zone 360, no limit) and `hyphenation-zone` (zone 720, limit 2,
`w:doNotHyphenateCaps`), the same prose in both; both have Word 365 goldens.

### 4.5 Runs of spaces

Word renders every space of a run of spaces; documents use them to line things up,
typically after tabs (measured on one line, eight spaces drawn as one ended 21pt short of
Word). The paragraph's `fo:block` carries `white-space-collapse="false"`. It must go on the
block, not on the `fo:inline` holding the spaces: FOP's `XMLWhiteSpaceHandler` reads the
property from the nearest ancestor `fo:block`.

`white-space-treatment` stays at its default (`ignore-if-surrounding-linefeed`) on a
paragraph whose content does not begin with whitespace, which is both what makes this safe
and what Word does - FOP then drops glue at the start and end of every line, so a run of
spaces at a line end hangs there and the wrapped line starts flush. Measured with FOP 2.11:
a run of n spaces becomes a single glue n space widths wide, so it cannot break in the
middle and is discarded whole at a line boundary. (The unwanted indent after a line wrap
which had ruled this out before came from `white-space-treatment="preserve"`, which used
always to be set with it, not from the collapse setting.)

<a id="s45lead"></a>**Whitespace the paragraph starts with is a different matter**, and
turning collapsing off is not enough for it: FOP's `XMLWhiteSpaceHandler` treats the start
of a block, and the position after a nested block (which is what a `w:br` becomes), as
"after a linefeed", so the default treatment *deletes* those characters. Word paints them.
Measured: a run whose `w:t` is `xml:space="preserve"` with eighteen leading spaces at 13pt
Times New Roman started 58.8pt left of Word's line, and five leading spaces in a
right-aligned cell cost 19.96pt - Word right-aligns the text *and its leading spaces* on
the content edge. This applies to a paragraph whose only
in-flow content is spaces as well (typically one which also anchors a text box): Word
gives it a line, and FOP built none, since the spaces were gone before layout.

<a id="s45nbsp"></a>**But not with `white-space-treatment="preserve"`**, which docx4j set
on the block until 17.1.0: it also keeps the space that falls at a **line-break
opportunity**, so every wrapped line starts one space to the right of Word's, and on a
justified line that space is stretched too. Measured on a document whose first body
paragraph is justified and begins with ten literal spaces, Word's continuation lines all
start at x=113.3 where ours ran 119.0 / 117.0 / 117.9 / 120.0 - a spread of up to 4.6pt, on
92 of that document's 142 matched runs of lines and on six documents of the long-document
corpus. Isolated on the same block in a probe FO: `preserve` buys the ten leading spaces
(x0 144.7 against Word's 146.9, the default's 113.3) and costs one space, 2.8-3.0pt, at
every wrap. An `fo:inline` carrying the property instead is not honoured - FOP reads it
from the nearest ancestor block, as above - so the **leading whitespace itself** becomes an
`fo:leader` of exactly its measured width, which is what a leading tab already is (§4.4):
it reserves the width, is not a break opportunity, and the block goes back on the default
treatment. `WordLayoutFixups.leadingWhitespaceLeader` does it, rather than the block writer,
because the block's `font-family` is not settled until that writer returns. Where the width
cannot be measured - no font, no size, or whitespace other than plain spaces - the property
stands, which is what 17.0.5 did.

A leader also keeps the PDF's **text layer** as Word's is. No-break spaces were tried first
and reproduce the geometry exactly - the painted lines are identical to the point - but they
are glyphs, so the extracted text gains five or eight leading spaces that Word's PDF does
not have, which the harness scores as a line that does not match. The empty-paragraph
placeholder of [§2.5](#s25), whose whole in-flow content is one space, keeps `preserve`:
that space is the line, not an indent.

**And it must not be inherited.** `white-space-treatment` is an inherited property which
FOP reads from the nearest ancestor `fo:block`, so it has to be on the paragraph's block -
but where that block is a *container*, a paragraph whose objects have been lifted into
positioned `fo:block-container`s (an anchored picture, a text box), every block inside
those containers inherits it and keeps its own leading whitespace. Measured: one paragraph
enclosing forty positioned text boxes moved every continuation line inside them from
x=72.0 to 74.2 - one 8pt Arimo space, 0.2778 em - and the narrower measure re-broke the
text; 174 such blocks in 53 of 156 corpus documents. `WordLayoutFixups` puts each
out-of-flow child of such a block back on the XSL-FO default, which stops the inheritance
without moving the placeholder off the block that needs it. The same applies to the
empty-paragraph placeholder of [§2.5](#s25).

<a id="s45br"></a>**After a `w:br` in the same run (17.3.1).** A soft return is written as an
`fo:block` inside the run's `fo:inline`, and FOP collapses the whitespace of whatever follows that
nested block within the same inline, whatever the paragraph block says (its whitespace handler
takes its rules from the current block, which the nested one has become). Measured on corpus
document 7733: bullet items run together in one `w:t` after a break, 27 to 91 spaces apart; Word
draws every space, so they overhang the 333pt cell and the next item starts a line, where docx4j
joined the two with one space - 164 lines, and a page. `WordLayoutFixups.splitInlinesAtLineBreaks`
ends the run's inline, and its ancestors' up to the paragraph, at the break, and puts what follows
in copies of them (without their `id`). 7733: 26 to 27 pages (Word's 27), 0.862 to 0.950.
`WordLayoutFixupsTest`.

### 4.6 Character spacing (`w:spacing` on a run) and scaling (`w:w`)

Word adds the expansion after **every** character, spaces included, which is also how FOP
renders it. The problem is how FOP *measures* it: FOP 2.11's complex-script text path
(`GlyphMapping.processWordMapping`, taken for every embedded OpenType font with GSUB/GPOS
tables, i.e. all of docx4j's) leaves the letter spaces out of a word's width when breaking
lines, while its plain path (`processWordNoMapping`) counts `wordLength - 1` plus one for a
following non-space break character. So expanded text overflowed the right margin -
measured 95pt over at 3pt spacing, and one word too many in Word's Title style at 0.25pt -
and condensed text stopped short.

FOP's *word space* is wrong the other way: `SpaceVal.makeWordSpacing` adds the letter space
to it **twice** (its own TODO says "Adding 2 letter spaces here is not 100% correct"), so
every space in a letter-spaced run is measured one letter space too wide. Measured on a
corpus document at Times New Roman 11pt whose space runs carry `w:spacing w:val="19"`
(0.95pt): the natural space is 2.75pt, Word's advance 3.87 and ours was 4.65 = 2.75 + 2 x
0.95; over 620 such runs a 447.4pt line came out 458.5pt. FOP's *painting* already follows
Word here (`addMappingAreas` sets the word-space adjust to
`wordSpaceIPD - spaceCharIPD - 2 x letterSpace`), so the correction goes on the glyph
mapping - which is what both the Knuth element and the text area's width come from - and
leaves FOP's `wordSpaceIPD` alone.

With that corrected, Word's own rule holds on both sides: **one character space after every
character, the word's last and the spaces included**. Measured on the `spacing-char` golden,
Times New Roman 12pt, `w:spacing w:val="20"` (1pt): "expanded" advances 6.228 6.948 7.068
6.228 6.948 7.068 6.228 7.068 - the final "d" is 6.0 + 1.068 - and the space after it is
3.0 + 0.948. So the line manager brings both of FOP's paths (the complex one, which counts
none, and the plain one, which counts `wordLength - 1`) to `wordLength`. Until 17.1.0 it
used the plain path's count, which was right only while the doubled word space made up the
difference. Line parity on the probe 29% -> 79%, `kern-title` 93% -> 100%; a corpus
document of 620 letter-spaced space runs went 0.39 -> 0.98. Upstream FOP report candidate
(two: `SpaceVal.makeWordSpacing` and `GlyphMapping.processWordMapping`).

**What is left on `spacing-char` (64%) is not the letter-space count.** Glyph by glyph
against the golden, the count is confirmed on both a word's last character and a space -
at 3pt spacing the golden's space advance is 5.988 (3.0 + one space) and ours is 6.000, and
a 6.0pt glyph advances 8.988 against our 9.000. The residual is a **sub-font-unit
difference in the advances themselves**, about 0.0075pt per character, and it is *not*
proportional to the spacing: at 0.25pt spacing the line is 0.6pt wider than Word's and at
3pt it is 0.5pt wider, while the unspaced control lines match to 0.2pt. Word's glyph
positions are exact multiples of one font unit (0.012pt at 12pt), so Word rounds each
advance while FOP accumulates exact fractions, and Word's *measure* rounds the other way
from its painting: on the 1pt paragraph Word ends line 2 at 469.8 with "of", refusing
"dividing", which by the golden's own advances would end at 522.68 against a text column
of 451.32 + 72 = 523.32 - Word is 0.64pt short of taking a word we take, and one word
lost cascades through the rest of the paragraph (the probe's whole 36%). Making this match
means reproducing Word's per-character rounding in the measure, which touches every line of
every document rather than letter-spaced text; it is not attempted here.

<a id="s46w"></a>**`w:w`, character scaling** (ECMA-376 17.3.2.43) multiplies the run's
glyph advances by a percentage. Neither XSL-FO nor FOP can scale text horizontally: there
is no property for it, `font-stretch` is CSS and picks a different face rather than
scaling one, and scaling only the *measurement* would leave FOP painting glyphs wider than
the space reserved for them. What can be reproduced exactly is the effect that matters for
layout, the run's total advance, so the difference is spread over the run's characters as
`letter-spacing`, which FOP both measures and renders: the glyphs keep their shape, the
words fall where Word puts them and the lines break where Word breaks them. The amount is
measured rather than estimated - each span's natural width is taken from the font FOP will
use (`org.docx4j.fonts.TextMeasurer`) and the letter space is
`width x (w/100 - 1) / characters` - and it is applied in `RunFontSelector`, so both
pathways get it.

**A run carrying both `w:spacing` and `w:w` gets both.** They share the one XSL-FO
property, and `letter-spacing` is *inherited*: the run's own `fo:inline` carries the
character spacing and the per-font selection inline inside it carries the scaling, so the
inner value simply replaced the outer one. Measured on a document whose every run carries
`w:w="94"` and a `w:spacing`, and whose FO read `<inline letter-spacing="-0.2pt"><inline
docx4j:font="Arial" letter-spacing="-0.244pt">`: "All payments should be made by cash or
Cheque." is 57.1..294.7 = **237.6pt** in Word and was 57.0..302.7 = 245.7 - **+8.1pt**,
which is 0.2pt over the line's 38 characters; it is 57.0..296.0 now. `RunFontSelector`
marks a span whose letter-spacing is scaling alone and `WordLayoutFixups.combineLetterSpacing`
adds the nearest ancestor's to it; a value the exporter merely repeats on a nested inline
carries no mark and is left alone. 4325 nested pairs in 22 documents of the three corpora.

Measured on a document of 186 scaled runs (`w:w` 102/103/105) whose font mapping is exact
(Arial->Arimo, Times->Tinos, Courier->Cousine), so that `w:w` is the whole error: the
median width ratio of our lines to Word's over twenty long matched lines was 0.9516, e.g.
a line Word draws 72.5..520.3 (447.8pt) came out 72.4..497.2 (424.8pt); it scores 0.746 ->
0.937 of Word's lines. Programmatically, a 94% run's painted line is now 94% of its natural
width to within 2%.

---

## 5. Fonts

### 5.1 Substitution order

For a font the machine does not have, docx4j chooses in this order:

1. **Metric-compatible clone**, from `Mapper.addMetricallyCompatibleSubstitutes`: Calibri,
   Calibri Light, Cambria, Arial, Times New Roman, Courier New, Tahoma, Verdana, Comic Sans
   MS, Trebuchet MS, Segoe UI, Segoe UI Light, Arial Black, Gadugi, Helvetica, Helvetica
   Neue, Georgia, Garamond, Book Antiqua, Palatino Linotype, Bookman Old Style, Arial
   Narrow, Century Gothic, Consolas, Lucida Console.
2. **The document's own `w:altName`**, from `word/fontTable.xml` (ECMA-376 17.8.3.1, "the
   name of an alternate font which shall be used if the font specified is not available").
   That is the author's answer to a missing font, and it is what Word uses; the alternate
   is resolved as any document font is - itself if the machine has it, else its own metric
   clone. Measured on a document whose Normal style is
   `<w:rFonts w:ascii="HelveticaNeue LT 55 Roman"/>` with
   `<w:altName w:val="Times New Roman"/>`: Word's PDF embeds **TimesNewRomanPSMT** where
   docx4j's FO said `font-family="Arimo Regular+noliga"` **2194 times** - the theme's
   `minorHAnsi` - so our lines measured 1.0721 x Word's over 140 matched lines and the
   document's line parity was 0.242, the corpus's second worst; it is 0.759 now, with 26
   pages against Word's 29 where it had been 32. 142 documents of the three corpora name a
   font carrying a `w:altName`. It also supplies the line metrics (§2.7), since Word is
   using the alternate font outright. `docx4j.fonts.altName.enabled=false` skips this step.
3. **Class-based**: whatever is left unmapped takes a font of its own class (sans, serif,
   monospace) from the classes and candidate lists in `FontSubstitutions.xml`.
3a. **Which theme font a run resolves to** is decided by
   **`w:settings/w:themeFontLang`**: a `w:rFonts` naming `minorHAnsi`, `minorEastAsia` or
   `minorBidi` is resolved against the theme through the language that setting names
   (`org.docx4j.model.PropertyResolver`), before any of the substitution above applies.
4. **Glyph-aware, per script**: the run font selector then picks, per script segment of the
   text, a font that can actually render it - preferring the document font's class, caching
   the choice per (font, script), and warning once per font and script rather than once per
   glyph (`org.docx4j.fonts.FontFallback`).

<a id="s51cover"></a>Step 4 applies to a step-1 substitute too. A metric clone is chosen
for its advance widths, and several of them carry the Latin alphabet alone: Caladea, which
stands in for Cambria, has neither Greek nor Cyrillic (`fc-query`:
`20-7e a0-161 164-17f 192 1fa-1ff 218-21b 237 2c6-2c7 ...`). Until 17.1.0 the coverage check
skipped Greek and Cyrillic outright, on the assumption that any conventional stand-in
covers them, so step 1's choice was never questioned. Measured on a 68-page Greek document
set in Cambria: **48% of the glyphs docx4j painted were notdef** and its line parity was
0.072, the worst of a 103-document corpus, while Carlito - already loaded for the same
document's Calibri - covers both scripts. The check now runs for every script but Latin,
Common and Inherited, so the clone renders what it can and the rest falls through to a face
that can draw it (Greek Cambria reaches Tinos here, a serif with Greek; the residual is the
width difference, and the document goes to 0.248 with Word's page count within 3 of ours).

Without the last two, an unmapped font fell back to the document's default font whatever
the script, so Georgian, Ethiopic or CJK text came out as notdef boxes even on a machine
that had a font for it, and a sans came out in a Times clone or the other way about. Line
heights always come from the **document** font's metrics (§2.7), whichever physical font
renders it.

### 5.2 Measured advance-width comparisons

Line breaking cares about advance widths, so substitutes were chosen by measuring them
against the real font:

| Document font | Substitute | Measured |
| --- | --- | --- |
| Century Gothic | URW Gothic Book (URW base 35) | identical to the unit over 6,743 characters (0.00%); Nimbus Sans +3.13%, Arimo and Liberation Sans +3.00%, DejaVu Sans +7.22%, Noto Sans -2.11%, Carlito -14.24%. URW Gothic Demi likewise matches Century Gothic Bold. |
| Arial Narrow | Liberation Sans Narrow, else Nimbus Sans Narrow | Nimbus Sans Narrow agrees with Arial Narrow to within one unit per 1000 over letters, digits and punctuation (0.02% mean, bold likewise), against 14% for Carlito and 22% for Arimo. |
| Segoe UI Light | Source Sans 3 (Arimo as last resort) | Arimo is systematically 11.8% wider on letters, so every line breaks early; Source Sans 3 has no systematic bias (+0.4% mean signed). Neither is a metric clone. |
| Consolas, Lucida Console | Cousine, else Liberation Mono | The stand-ins advance 0.6em to Consolas's 0.55em, so code lines longer than about 97 characters at 8pt wrap where Word's did not. Line heights still follow Consolas's own metrics. |
| Cambria | Caladea | Left as it is: Caladea is 3.9% narrower on the regular face and 2.8% on the bold, and no installed face is closer. |
| Verdana | DejaVu Sans (Arimo as last resort) | Verdana is much wider than Arial: measured on real documents' lines whose text matches Word's exactly, Word's Verdana lines are 1.141 x our Arimo ones, and a 14% narrow font re-breaks every line. DejaVu Sans is 1.14 x Arimo over a mixed Latin sample. Tahoma stays on Arimo: on an all-Tahoma document the median ratio is 1.006. |
| Arial Black | Noto Sans Black (Arimo as last resort) | Arial Black is far heavier and wider than Arial: a centred Arial Black title Word draws 281.2pt wide came out 247.9pt on the same centre in Arimo - Word/ours 1.134 - where Noto Sans Black measures 1.1122 x Arimo over a mixed Latin sample. |
| Tw Cen MT | Arimo | A geometric sans with no entry at all, so it fell through to the *serif* default: on a document where every y and x matched Word to 0.3pt its labels were 3-4% narrow. Arimo is 1.0605 x Tinos, so the residual is about 2%. |
| Comic Sans MS | Noto Sans (DejaVu Sans, then Arimo) | Word's Comic Sans lines are 1.153 x our Carlito ones (the class-based fallback reached Carlito); Noto Sans is 1.15 x Carlito. |
| Georgia, Book Antiqua, Palatino Linotype | P052, URW's Palladio (Tinos as last resort) | Word's Book Antiqua lines are 1.087-1.114 x our Tinos ones and its Georgia lines 1.076-1.112 x; P052 is 1.09 x Tinos. P052 is in the URW base 35 (ghostscript-fonts). |

Each of these falls back through the choice it replaced, so a machine with only the
Liberation jar behaves as before.

**Sylfaen** (a Georgian face) rendered wide through the glyph-aware pass's DejaVu Serif:
measured, our Georgian lines are 8.6% wider than Word's (a line Word ends at x=525.5 ran to
546.6, 21pt past its right edge) and over 82 exact-match lines of a second document the
ratio Word/ours is 0.876. **DejaVu Serif Condensed** measures 0.900 - the only
Georgian-covering face within 3%, where Noto Serif Georgian is 0.999 of DejaVu Serif, i.e.
no better - so `FontFallback` carries it as a measured per-(font, script) preference,
consulted before the class defaults. Sylfaen's *Cyrillic* has no such answer here: Caladea
measures closest to it (1.0288 against Tinos's 1.041) but has no Cyrillic at all, so Tinos
stands and the residual is 4%.

<a id="s52measurednochange"></a>**Three substitutions were re-measured in 17.1.0 and left
as they are.** Each had been reported from a single corpus line, and the aggregate does not
bear it out. **Tahoma** stays on Arimo: over five Tahoma documents of two corpora, pairing
lines whose extracted width our own render reproduces from Arimo's advance widths (so the
line is purely Arimo) and comparing Word's, the ratio Word/Arimo is 1.0016 / 1.0079 /
0.9830 / 0.9935 / 1.0005 - a median of 1.000, where DejaVu Sans Condensed is +2.2 to +2.9%
off and Carlito -7 to -9%. **Trebuchet MS** likewise: 1.0147 over 21 such lines, against
DejaVu Sans Condensed's +1.0% error - not enough to move. **Times New Roman CYR** measures
1.0007 against Tinos over 41 lines of the document it was reported on, i.e. the current
substitution is exact; the wide line there is the paragraph mark's `w:sz` reaching the run (&sect;2.5).

**Cambria's Greek** did need one, and it is a consequence of the "only for the characters
it can draw" rule above: Caladea, Cambria's metric twin in Latin, has no Greek at all, so
Greek fell through to the document default serif. Over 27 lines of a Greek document whose
geometry is otherwise ours to 0.4pt, Word's Cambria-Bold is **1.0834 x Tinos-Bold**; of the
installed Greek-covering serifs **P052** (URW's Palladio) measures 1.0281 - 5.1% short,
against Tinos's 7.7% - and Noto Serif 1.1574 (+6.8%), C059 1.1706, DejaVu Serif 1.3643.
`FontFallback` therefore prefers P052 for Cambria's Greek, beside the Sylfaen/Georgian
entry; where it is not installed the order falls through to what it was. That document went
from 0.250 to 0.483 of line parity and from 64 pages to Word's 68.

Some fonts are deliberately **left unmapped**, each measured over the corpus to be better
off with the document default than with any available stand-in: condensed faces generally,
Lato, PostScript-style names (a name no system has a family for, so Word does not resolve
it either), a name whose only clue is that it ends in "Sans" or "Serif", and Arial Narrow
where neither of its twins is installed.

<a id="s52faces"></a>**All four faces of a substitute family are declared, not just the
regular one.** `MicrosoftFontsRegistry`, which is how docx4j finds a family's bold and
italic files, knows only Microsoft's own families - so for every substitute above, and for
Carlito, Caladea and the Liberation and URW families, the bold and italic faces came back
null and `FopConfigUtil` declared the family as the regular file with
`simulate-style="true"`. FOP then synthesised the bold by re-stroking the regular glyphs:
the ink looked bold, but every advance width was the regular face's. Measured against
Word's own PDFs of five corpus documents, bold text came out 11-18% narrow ("Partita IVA"
42.2pt against Word's 49.6, "Dato da sincronizzare" 86.9 against 97.1) while the regular
weight of the same documents measured 0.9996 of Word's, and a centred Verdana title was
240.0pt against Word's 270.7 - it is 269.8 now, and the PDF embeds `DejaVuSans-Bold` where
before it held only `DejaVuSans`. The faces are found by the family's own name ("DejaVu
Sans" + " Bold", "Carlito Regular" -> "Carlito" + " Bold") and, failing that, by file name,
since a whole URW family reports one name and is told apart only by its file
(P052-Roman.otf -> P052-Bold.otf). Both are exact lookups in the maps font discovery built,
so a family which really has no such face still gets none - and the `+noliga` and `+kern`
twins follow, because each declaration gets its own.

<a id="s5nokia"></a>**Held back: a substitute for the one unresolved corporate face.**
`addFirstAvailableSubstitute("Nokia Pure Text", "Source Sans 3", "Source Sans Pro",
"Arimo Regular", "Liberation Sans")` - Segoe UI Light's substitute, and the family is a
humanist sans by its own `w:family="swiss"` and panose serif-style 11 - was measured on the
one corpus document that uses it. It draws the document in the right class instead of base-14
Times and moves its page count towards Word's (63 of Word's 87 to 65), and its body lines are
closer (Word's title line is 266.9pt, base-14 Times 274.4, Source Sans 269.9), but its
headings are further out (115.2 against Times' 120.6 and Source Sans' 104.6) and it cost that
document 0.045 of line parity - the whole of the batch's fall on that corpus. Without a
measurement of Nokia Pure's own advances there is nothing to choose the substitute by, so it
waits for one; the entry and its measurements are recorded in `Mapper`.

### 5.3 Families whose faces all report one name

In the URW base 35, URW Gothic Book, Demi, Book Oblique and Demi Oblique all call
themselves "URW Gothic", and FOP's font detection reports each as upright weight 400, so
nothing but the file name tells them apart and the family registered whichever file the
file system handed over last. On one machine "URW Gothic" resolved to URWGothic-DemiOblique,
"Nimbus Roman" to NimbusRoman-BoldItalic, "Nimbus Mono PS" to NimbusMonoPS-BoldItalic and
"C059" to C059-BdIta - a bold italic 3.5% wide of the face it stood in for. Font discovery
now keeps the plainest face of such a family; naming a font file explicitly still gets
exactly that file.

### 5.4 Kerning

Word kerns a run **only** when `w:kern` is present and its threshold (in half-points) is at
or below the run's size (ECMA-376 17.3.2.19); its default template sets `w:kern` only on
the Title style. FOP kerns per font, so it kerned everything - and a kerned line is a
fraction of a point shorter, so a word Word wraps stayed on the line and every later line
moved.

docx4j declares each font unkerned, and a second time as `<name>+kern` with kerning on (FOP
embeds a declared font only when it is used, so a document with no kerned runs pays
nothing); `RunFontSelector.isKerned` sends the runs Word kerns to the twin, and
`PhysicalFonts.get` ignores the suffix so line metrics resolve to the same font.

Word also kerns pairs involving the **space** glyph - in Liberation Serif `A ` is -50/1000
em, ` A` -60, and likewise `T `, `Y `, `V `, `W ` - which FOP skips because its spaces are
glue. Such a space is wrapped in an inline whose `word-spacing` carries the pair value, so
it stays a break opportunity.

Measured on `kern-title`: kerned lines within 0.13pt of Word's width (they had been 3-5pt
wider), unkerned lines identical, and the same line breaks for every threshold case (28 at
12pt not kerned, 24 at 12pt and 28 at 14pt kerned, a Title style with a 12pt direct size
not kerned). Four long-prose probes went from 88-94% to 100% line parity.
`docx4j.convert.out.fo.kerning=true` kerns everything, as before 17.0.5.

### 5.5 Ligatures

Word applies no standard OpenType ligature unless the run asks for one (`w14:ligatures`).
FOP applies GSUB `liga` to every font that has it. In Calibri, and in its metric twin
Carlito, that turns `ti` and `tt` into ligature glyphs which have no cmap entry of their
own, so FOP mints a private-use code point and the PDF's `ToUnicode` maps the ligature to
U+E000: the ink lands in the right place, but the text cannot be extracted, searched or
read by a screen reader.

FOP 2.11 has no per-run, per-script or per-feature switch for this (§10). What does work
per declaration is `encoding-mode="single-byte"`, which loads the font as a simple TrueType
font - one implementing neither `Substitutable` nor `Positionable`, so no OpenType feature
is applied to it at all. docx4j declares each TrueType font a second time that way, under
the family name plus `+noliga`, and sends runs of **Latin** text which ask for neither
ligatures nor kerning to it.

The restriction to Latin is measured: a single-byte font chains 256-glyph encodings for
whatever its primary encoding does not hold, and a whole non-Latin alphabet then loses
characters from the PDF's text layer (the ink stays right). A run which asks for ligatures
keeps the ordinary declaration; a CFF/OpenType font gets no twin either, since FOP would
then misdescribe it in the PDF as TrueType.

Side effect: this also stops FOP kerning those runs from the font's GPOS table, which
`kerning=false` could not - FOP's `kerning` attribute governs only the legacy `kern` table,
and a font like Carlito has none. `docx4j.convert.out.fo.ligatures=true` restores FOP's
behaviour. `w14:ligatures` survives style resolution, so a character or paragraph style can
ask for ligatures.

<a id="s55ccmp"></a>**...nor any glyph composition in Latin, Greek or Cyrillic text (17.3.1).** On
the docx4j FO renderer a run asking for no ligatures takes `fox:gsub-features="-liga"`
(`RunFontSelector`), and a span of it which is Latin, Greek or Cyrillic with no combining mark
of its own takes `-ccmp` as well. Cambria's `ccmp` for those scripts decomposes every
precomposed letter - é into e and a combining acute, its lookup 10, with nothing recomposing
them - and FOP, applying it, put the mark ahead of its letter in the PDF: corpus document 2065's
running head "Médiafigyelés" copied out as "Ḿediafigyeĺes", on every page. Word's PDF has the
precomposed glyph, so Word composes nothing there. The ink changes at the accents, to the
precomposed glyph Word draws in place of the base and a mark placed by GPOS: at 300 dpi 8371's
page 4 differs by about 12,300 pixels, 6693's page 2 by 181, 2065's page 3 by anti-aliasing
only. Over the four corpora 7 documents' text layers carried combining marks Word's do not,
every one in Cambria (8371's Greek 7,799 of them, 6693's French 769, 6195 175, 2065 107, and
three with a few); all now carry none, and gate b160 moved no line and no page (the harness's
extraction, PDFBox sorting glyphs by position, had paired the decomposed text already). A span
with a combining mark keeps `ccmp`, which places the mark - painted ahead of its base, which
FOP's mark-to-base positioning needs (fop/CR-016 §7, reviewed by the fork session 2026-10-07).
`docx4j.convert.out.fo.simpleScriptCcmp=true` keeps `ccmp` everywhere.
`LigatureSuppressionTest`, `GsubFeaturesTest`.

### 5.6 Declaring fonts to FOP

Two rules, both of which showed up as FOP logging `Font ... not found. Substituting with
any` and quietly setting text in a default font:

- **Every font actually used must be declared**, not only the fonts the document's runs
  name: a font reached only through a paragraph mark, an empty paragraph, a style or a
  fallback was missing. The run font selector registers each physical font it uses, and the
  configuration built before the FO existed is topped up with the fonts chosen during
  conversion.
- **Entries for one font file must be merged.** Configuration entries keyed by
  `@embed-url` meant two document fonts sharing a file (Times New Roman and Tinos, or
  several unmapped fonts sharing a substitute) lost the first one's font-triplet. Entries
  for a file are merged, triplets and all, in both the main pass and the late fallback
  pass.

Over the corpus that removed all 55 warnings about document fonts; what remains are FOP's
own missing bold base-14 Symbol and ZapfDingbats.

<a id="s56noitalic"></a>**A font Word has no italic face for is sheared, not set in its substitute's
italic (17.3.1).** Word's Aptos Light has no italic face: it draws the italic by shearing the upright
face 0.3333 (FOP's own shear). Measured on `fonts-light-bold-italic` and `fonts-aptos-light-italic`
(Word's italic is Aptos-Light sheared, and its italic paragraphs wrap line for line as its upright
ones), and against the golden VM's Office cloud fonts, which hold Aptos Light upright only. docx4j
drew the metric clone's real Akasia Light Italic, 0.3% narrower, and the 16pt italic paragraph wrapped
differently from line 6. `Mapper.addNoItalicFaceAliases`, the last mapping pass, gives such a font a
`+noitalic` alias of its mapped file (`PhysicalFont.noItalicFaceAlias`, as `+nobold` does for a font
with no bold face) for which no italic or bold italic face is found, so FOP shears the regular face;
the list (`Mapper.NO_ITALIC_FACE_IN_WORD`) holds only fonts measured so: Aptos Light. The probe comes to
Word's every line (0.8966 to 1.0000); no corpus document uses Aptos Light. Property
`docx4j.fonts.Mapper.noItalicFaceAliases`.

<a id="s56bolditalic"></a>**Bold italic in a family with an italic face but no bold one is the italic
face, stroked (17.3.1).** Word draws Calibri Light's bold italic in Calibri-LightItalic, unsheared, with
its synthetic-bold stroke of 1/35 em - measured on `fonts-light-bold-italic` at 8 to 36pt, and on corpus
document 2065's "Összeállítás:" - where `FopConfigUtil` declared it on the regular file for FOP to shear
0.3333 and stroke. Declared on the italic file, FOP sheared it a second time (Enterprise CR-001 §6.6 item
46), so the change waits on a renderer that shears only an upright face and strokes at 1/35 em (fork
CR-021, capability `simulate-style-per-face`; upstream FOP-3356): with it, `FopConfigUtil` declares
(family, italic, bold) on the italic file with `simulate-style`, and `renderedFace`, which the table
sizer measures in, answers the italic face. Gated on fork r15 (b178): nothing moved; 2065's run is
Word's face, slant and stroke. Property `docx4j.fonts.fop.util.FopConfigUtil.boldItalicOnItalicFace`.

### 5.7 Spans, scripts and symbols

FOP kerns and letter-spaces within a span, not across two, so how text is split into
`fo:inline`s matters. Consecutive characters of one script that [MS-OI29500] 17.3.2.26 does
not list - Georgian, Armenian, Ethiopic, Tibetan, Mongolian, Greek Extended - share a span;
each used to start one of its own, so such a word was one span per letter. General
Punctuation (U+2000-U+218F, and likewise U+2C00-U+2EFF) always stays in the run's own font;
symbol substitution applies to U+2190-U+2BFF.

The Wingdings 0xD8 bullet maps to the Dingbats U+27A2, as Word's own PDF output shows, and
not to U+2B9A, the "equilateral" arrowhead Unicode 7.0 added; its up, down and left
counterparts keep U+2B99, U+2B9B and U+2B98. Wingdings 0xFC is **U+2713** CHECK MARK for
the same reason, not U+2714 HEAVY CHECK MARK: measured on a document whose bullet is that
character, the drawn widths agree to 0.1pt either way (Word 90.0..213.9, docx4j
90.0..213.8) and only the PDF's text layer differed, so every one of those lines failed to
match.

<a id="s57lvlsym"></a>**A numbering label's own symbol.** `RunFontSelector.fontSelector`
maps a character of a symbol font to its Unicode equivalent and draws it in the substitute
font that has the glyph - the same thing it does for a `w:sym` run - which is why most
bullets stated as a symbol code point are already right (a Wingdings 0xF0A7 comes out
U+25AA in Noto Sans Symbols 2). It is reached through the run's `w:rFonts/@w:hAnsi`,
though, and a numbering label's font comes from the level's `w:rPr`, which does not always
survive to it. Where it does not, the private-use code point reaches FOP unmapped, no
installed face can draw it, the label falls back to the paragraph's own text font and FOP
paints its `NOT_FOUND` glyph, `#`: measured, Word's PDF has U+F0A8 in `SymbolMT` at
x=144.05..297.82 where ours had `#` in Arimo at 144.00..297.54 - the geometry agrees and the
glyph does not. **923 lines of 116 of the three corpora's 449 documents** carried such a `#`,
and Word's own PDFs have none of them.

`XsltFOFunctions.symbolLabelFallback` maps a label which is **still** in the private-use area
after run font selection - which is exactly the case the symbol path did not take - and gives
it the substitute font, checked for the glyph first (`PhysicalFonts.getSymbolFont` and the two
Wingdings ones, which is what `w:sym` uses). Applying `SymbolMapper` to every such
`w:lvlText` *ahead* of run font selection - 17.1.0's first reading of the fix - was measured
over the three corpora and is much worse: it bypasses the mapping that works, turning correct
U+25AA labels into the missing-symbol box, and cost **0.025 of mean line parity on each
corpus over 111 documents with none improved**. The fallback as shipped fixed 109 of real2's
383 excess `#` lines and moved no document's score by 0.005 either way (real1 +21 matched
lines with one document +0.076, real2 +14, real3 exactly unchanged).

<a id="s57realsymbolfont"></a>**The real symbol font, where the machine has it.** Everything
above maps a Symbol, Wingdings, Wingdings 2, Wingdings 3 or Webdings character to a Unicode
replacement and draws that in a substitute face - a glyph of another design at another
width: on a corpus CV's Symbol `arrowdblright` bullet Word's glyph is 0.987 em and the
substitute's 0.838 ([the label measurement](#s57lvlsym) above). Since 17.3.1 that is the
path for a machine which lacks the font, which most do. Where the font is **installed** (or
embedded in the document) - the face mapped for the name is symbol-encoded, a (3,0) cmap with
its glyphs at U+F020-U+F0FF, which is `PhysicalFonts.getSymbolEncodedFace` - a run in it
(`RunFontSelector.symbolRun`), a `w:sym` in it (`SymbolWriter`) and a numbering label in it
(`symbolLabelFallback`) are drawn in that font with the document's own code points, no
replacement, on both pathways; `FontsAnalysis` then grades the font EXACT as it grades any
installed font, and the fidelity harness's class column reads such a document as class 2
rather than 3a. The code point sent to the renderer is always the private-use form, whatever
the document wrote (Word writes U+F0xx; VBA writes the byte; issue 632's Windows-1252
characters translate to it): measured on the five Windows faces, every one maps
U+F020-U+F0FF, and Wingdings 2, Wingdings 3 and Webdings map the 8-bit alias of none of them
(their cmap segments have no range offset, so the loader's experimental 0xF0xx -> 0xxx
mapping never fires), and it is the code point Word's own PDF carries in its text layer,
which is what the harness's bullet normalisation keys on. A character the installed font has
no glyph for (Symbol 0x7F) takes the mapped path in a stretch of its own. HTML is unchanged:
a font on the converting machine does not help the reader's browser, and the replacement is a
character any browser's fonts have. Measured on the three corpora and the second-corpus
probes with the Windows VM's faces supplied (`-Dfidelity.fonts`, b85v against b84v) and, as
the control, with the default font set (b85a against b83-rowkeep): the control moved nothing,
and with the faces the first reading moved 35 documents, every one of them the PDF's **text
layer** - Word's ToUnicode gives a Symbol 0x2D as U+2212 and a Wingdings 0x71 as U+2751, the
very replacements `SymbolMapper` holds, where the renderer's gives the font's own code point
(U+F071) or its 8-bit alias (U+002D) by cmap segment - and not its layout. The harness's
extractor now reads a symbol-font glyph through `SymbolMapper` on both sides
(`PdfLayoutExtractor.glyphText`); re-scored so (b85vs against b84vs), 48 documents moved
from class 3a to class 2, class 2 lost one line in one 51-page document (a bulleted line in
a two-column cell, whose pieces now match Word's own), four documents improved, and the one
other mover (a `w:sym`-only cell line 4.4pt above Word's baseline) is the next rule.

<a id="s57symline"></a>**A `w:sym` in the real font takes Word's line height (17.3.1).** A run
in the real face gets Word's line height for the face on its span, as every run does
([§2.4](#24-a-lines-height-comes-from-the-runs-on-it)); the `SymbolWriter` span for a `w:sym`
had a font-family alone, so the line manager took the line from the renderer's metrics for
the face. Wingdings' OS/2 table has a descender above the baseline (sTypoDescender +420 of
2048, a sign error: hhea and usWinDescent say 432 below), which FOP accepts because the box
still fits the em (Enterprise CR-001 §6.6 item 40). Measured on corpus document 5975, a
column of smileys after an empty paragraph: the smiley line came out 7.131pt tall with its
baseline 5.646pt down, where Word's is the face's win metrics, 12.21pt and 9.89pt.
`RunFontSelector.symbolLineHeight` now gives the span the line height a run in the face
gets, from the run's effective size and the paragraph's spacing. 5975 goes 0.9709 to
1.0000, 13118 +10 lines, two documents +1, nothing down (b89 against b87). The XSLT
pathway's `w:sym` is unmarshalled alone, without its run, and keeps the old behaviour.

<a id="s57tounicode"></a>**The real face's text layer (17.3.1).** The real face is
symbol-encoded, so the document's characters reach it as the private-use code points its cmap
holds, and the PDF's ToUnicode CMap gave those back: a smiley copied out of the PDF was
U+F04A, a bullet U+F0B7. Word's PDF has the Unicode equivalent where it knows one (U+263A for
the smiley; U+F04B, the neutral face, it leaves as is). `FopConfigUtil.declareToUnicode`
writes a `<to-unicode code-point="F04A" unicode="263A"/>` for every character `SymbolMapper`
knows (outside the BMP too: U+1F610 for the neutral face) on each declaration of the face
chosen as the real Symbol, Wingdings, Wingdings 2, Wingdings 3 or Webdings, and the docx4j FO
renderer puts them in the CMap (capability `to-unicode-map`, fork CR-014); Apache FOP reads
only a font's triplets and passes over them. Glyphs, widths and layout are untouched: on
5975 every glyph of the page sits where it did, and its text layer reads U+263A and U+1F610
where it read U+F04A and U+F04B. Property `docx4j.fonts.fop.util.FopConfigUtil.to-unicode`.

<a id="s57symbolrange"></a>**The symbol range needs a fallback chain, not one Windows face.**
`RunFontSelector`'s U+2190-U+2BFF branch asked the run's own font for the glyph and, where
it lacked it, asked exactly one substitute - `Segoe UI Symbol`, which is what Word 2016
uses and which no Linux or macOS box has. Failing that it called no `fontAction` at all, so
the character took whatever font the span already carried, **and the span carried no
`font-family` for the glyph-coverage pass to work on** - `glyphFallback` returns at once
without one. FOP then painted its `NOT_FOUND` glyph, `#`. The second half of the same gap
is that every code point of those blocks - Arrows, Mathematical Operators, Box Drawing,
Geometric Shapes, Miscellaneous Symbols, Dingbats, Braille - is
`Character.UnicodeScript.COMMON`, which `FontFallback.needsCoverage` treats as always
covered, so the coverage pass would have skipped them even with a family to work from.

Both halves are fixed since 17.1.0: the branch names the run's own font whatever happens,
`needsCoverage` is true for a symbol code point, and the coverage pass groups the symbol
blocks under a class of their own (`FontFallback.isSymbol` / `coverageGroupOf`) rather than
under COMMON. The class matters twice: it gets the range its own measured candidate order -
`Segoe UI Symbol`, then Noto Sans Symbols 2, Noto Sans Symbols, Symbola, DejaVu Sans,
FreeSerif, which is the order `PhysicalFonts.getWDingsFont` already picks a symbol-font
bullet by, so an arrow in a text font and the same arrow in a Wingdings bullet are drawn by
the same face - and it stops the space after a symbol being dragged into the symbol font
with it (a *shared* COMMON character follows whatever precedes it, which is right for a
space inside a Georgian phrase and wrong for the space after an arrow). Where nothing
installed covers the character the span is left as it was, with one warning, exactly as for
any other script.

Measured over the 449 renders of the three corpora, the excess `#` in our PDFs against
Word's - Word's own PDFs have none - fell from **93 / 180 / 157, 430 in 39 documents**, to
**93 / 139 / 81, 313 in 26 documents**. What is left is a different cause on each corpus
and not this range: fullwidth CJK punctuation (U+FF0C, U+FF1A, U+3002), the soft hyphen
U+00AD, and private-use code points a symbol font's own `w:sym` did not reach - the first
corpus's 93 are all of those and did not move at all.

`w:caps` and `w:smallCaps` have no XSL-FO equivalent (`text-transform` and `font-variant`
are CSS), so the text itself is upper-cased, in the run's `w:lang`, since Turkish and
Lithuanian case differently; for small caps the originally lower-case stretches go in an
inline at 80% of the size. HTML gets `text-transform` / `font-variant`.

<a id="s57smallcapsline"></a>**Word scales a small-caps run's glyphs, not its line.** FOP
takes a line's ascent from the areas on it, so where that 80% inline is a block's **only**
content the line came out 80% high and the block's own `docx4j:baseline` could not win
against a measurable smaller area. Measured on a letterhead whose CONTACT block is nothing
but a small-caps run, Word puts it and the two cells beside it on one baseline (123.2) where
docx4j split the row into 120.3 / 122.0 / 122.0. The span now carries `docx4j:small-caps`
naming what it was scaled by (`RunFontSelector.HINT_SMALL_CAPS`, promoted by
`WordLayoutFixups.lineBoxAttributes`) and `WordLineLayoutManager` reads its height at the
size the run declares. Scaling the height rather than skipping the area keeps a line correct
where a small-caps run shares it with others (`SmallCapsLineHeightTest`).

### 5.8 Word for Mac's fonts (round fonts3)

Measured on Word for Mac 16.115.3 (macOS 26.4.1) with the probe set
`docx4j-layout-fidelity/tools/word_font_probes.py` (28 documents, 726 probes; the answers are
in the generator's head). Word for Windows has not been asked the same questions, so where
nothing says "Mac target" both targets follow these numbers.

**An absent face** (no usable `w:altName`) is drawn in **Cambria** where its fontTable entry
says `w:family="roman"` or the name has no entry at all, else in **Calibri** - every other
family, and an entry with none. `w:pitch` and `w:panose1` are not read (every family by every
pitch, 19 panose values, three document defaults): a `modern` entry of fixed pitch is Calibri,
not Courier New. Nor is the name read: "Qzxa Mono" with no entry is Cambria (docx4j had a
monospaced stand-in), and a CSS list as the name (`"Calibri", Arial, sans-serif`, which HTML
converters write into `w:rFonts`) is one unknown name, Cambria, not a list.
`Mapper.wordDefaultFor`, `FontFallback.classFromName`;
`MapperPrecedenceTest.anAbsentFaceIsCambriaOrCalibriByItsFamilyAlone`.

**A cloud family is not an absent face.** Word downloads a family of Office's cloud font
catalogue when a run names it, whatever the entry's `w:altName` says, and its PDF has the face
itself: Roboto in ten bench documents, Open Sans, Source Sans Pro, Segoe UI; bench 5203829c7a's
Roboto has `w:altName="Times New Roman"` and is Roboto, on Roboto's line (14.08pt at 12pt).
And **a list written as the name names its first family, as written**: `Roboto, sans-serif`
is Roboto (bench 1cd4f9ee6c, Word for Mac and for Windows), while `"Calibri", Arial,
sans-serif` is the absent-face rule's Cambria - its first item is `"Calibri"` with the
quotation marks, a font nobody has. So where docx4j lacks the file it draws a stand-in of the
face's own class, by the PANOSE the catalogue gives it (`word-for-mac-cloud-families.txt`:
family, class): sans Arial's, serif Times New Roman's, mono Courier New's, script or
decorative Calibri's; where the catalogue's PANOSE says nothing (Roboto's is 2 0 0 0 ..) what
docx4j's own names know (Roboto a sans; not a guess from "Sans" in a name), else the later
passes. `Mapper.addCloudFamilySubstitutes`, only for a name no earlier pass has mapped (Calibri
stays Carlito), before the altName pass under the Mac target and after it under the Windows
target - Word for Windows' PDF of real 5478, whose Open Sans has altName Times New Roman, has
no Open Sans in it; `CloudFamilyStandInTest`. Left as they were, each measured on gate x802
with the class stand-in (Linux, Word for Windows' PDFs, line parity): Gill Sans MT in Arimo
for the document default's Carlito (ndb dd9c48af48 0.9375 to 0.8036, a3e81bfee9 0.9348 to
0.8938), Haettenschweiler (real 5427 0.963 to 0.9167), Agency FB (real2 11807); East Asian
families and those docx4j gives no Latin class on purpose (MS Mincho is "monospaced" by the
catalogue's PANOSE, and drew a Japanese document's Latin in Cousine). Gate x800 (Linux, Word for Windows' PDFs) had
1cd4f9ee6c at 1.0 in Arimo and 0.5 in Cambria. Left as they were, measured: Lato (§5.1) and
Source Sans Pro, a narrow face no stand-in fits (bench 9dade723b7: mean 0.23pt from Word's
lines in Calibri, 10.2 in Arial; 8f05cb9991: 11.2 in Cambria, 12.5 in Arial, 23.6 in
Calibri). One oracle PDF disagrees about the line: b7f325bd51's Noto Sans (altName Arial) is
on Arial's line (17.28pt at 15pt) beside Lato on its own - the probe round saw the same on the
run in which Word was fetching Noto Sans, and Noto Sans's own line (probe fb09, 27.36pt at
20pt) once it was cached.

**Substitutes by name.** Two absent fonts are not drawn by the family rule: **Stencil Std**
(decorative, charset 4D) is drawn in **Impact** - the same entry under another name is
Calibri, so it is the name - and **Kaiti TC** (auto, charset 88) in **Microsoft JhengHei**,
its Latin too, on JhengHei's line (34.56pt at 20pt, 1.3 x its box, §2.7).
`Mapper.addWordNameSubstitutes` runs after the `w:altName` pass and before any guess; the line
alias is registered even where the machine lacks the substitute. Kaiti TC's own name, 楷體-繁,
is the same font (bench 61e555c547 names both, and Word's PDF is JhengHei throughout). That
document also has a line grid (`w:docGrid` lines, 18pt): its 12pt JhengHei lines are 20.76pt,
the face's own 1.3 x 15.96, and its 16pt heading 27.7 - **an East Asian line taller than the
grid's pitch keeps its height** and does not take a second grid line
(`WordLayoutFixups.snapLinesToGrid`). (Myriad Pro is drawn in Segoe UI, which Word for Mac
fetches from Office's cloud fonts; drawing cloud faces is undecided.)

**A symbol the face lacks** (U+2190-U+2BFF; a bullet's U+25CF). The level's font Noto Sans
Symbols with `w:altName="Calibri"`: **Calibri**. Word lacks the font and draws the alternate;
docx4j has a Noto Sans Symbols of its own (the symbol font jar), which has no U+25CF, and went
on to Segoe UI Symbol, 1.55pt a line taller. So the document's alternate is asked first, under
both targets. An absent face with no entry, so Cambria, which has no U+25CF: **Times New
Roman**; under the Mac target a serif face's missing symbol is Times New Roman's (Word for
Windows: Segoe UI Symbol, §5.7, unchanged). `RunFontSelector.wordSymbolFace`;
`WordNameSubstituteTest`. Not built: Word draws that bullet regular where the paragraph mark
is bold or italic (fb10-fb12); docx4j gives the label the mark's weight and slant.

**The single line, Mac target** (`docx4j.convert.out.fo.target=mac`). Word for Mac's line is
the **hhea box of the file it draws**, `(ascender - descender + lineGap) / unitsPerEm`, never
the OS/2 usWin box of §2.7. Probes lm, 41 families, per em:

| family | Word for Mac | hhea + gap | usWin |
|---|---|---|---|
| Palatino | 1.1008 | 1.1001 | 1.6562 |
| Book Antiqua (all styles) | 1.2058 | 1.2056 | 1.2427 |
| Baskerville (bold, italic) | 1.1458 (1.1533, 1.1283) | 1.1440 (1.1514, 1.1270) | 1.3052 |
| Geneva, Monaco | 1.3333 | 1.3335 | 1.1743, 1.6436 |
| Hoefler Text | 1.0008 | 1.0000 | 1.2500 |
| Arial | 1.1483 | 1.1499 | 1.1172 (1.1499 with external leading) |
| Calibri, Aptos | 1.2208 | 1.2207 | 1.2207, 1.2847 |

Where the usWin box is no taller than the hhea box with its gap the two rules agree, which is
every body face Office ships - those keep the Windows target's metrics exactly, baseline
included. Exceptions: **Times New Roman** (and "Times", drawn in it) 1.15, macOS's file (gap 87)
and not Word's own copy (gap 0, 1.107); **Helvetica 1.20 where the run names it** (hhea 1.000;
drawn through `w:altName` its line is the 1.000); **Baskerville Old Face** 1.153;
**Microsoft JhengHei** 1.3 x its box. Unmeasured and left as the Windows target has them:
USE_TYPO_METRICS and East Asian families, and Britannic Bold, Mistral, Stencil and Wide Latin
(an hhea box of exactly the em, the shape of the two exceptions). Bold and italic faces take
the regular's box where the family is read from a table (Baskerville's differ by 0.02 em).

`WordLineMetrics.forMac(family)` makes the name the line is asked for under; it travels in the
`docx4j:font` hint, so the line box pass, `WordLayoutFixups` and the renderer's line layout
need not know the target. The numbers: the hhea fields of `word-line-metrics.properties`, and
`word-for-mac-line-metrics.properties` (the hhea tables of the 301 families of Word for Mac and
macOS the first lacks), so that Geneva's line is Geneva's where another face draws it.

**Whose line** (`RunFontSelector.lineMetricsFamily`): (1) the family named, where Word for Mac
has it (its own folder or macOS's); (2) the family the *run* names where Word for Mac fetches
it from Office's cloud fonts (`word-for-mac-cloud-families.txt`, 1,318 names from its
catalogue) and the table has its line - the bench oracle's PDFs embed Segoe UI, Open Sans,
Source Sans Pro, Roboto and Lato where runs name them; (3) else the face drawn - an absent font
which is not a cloud one, and a cloud one reached only through `w:altName` (Myriad Pro, altName
Segoe UI: Arial, on Arial's line). Drawing the cloud faces themselves is not built: docx4j
draws a substitute on the right line. `MacLineBoxTest`, `SubstituteFaceLineBoxTest`.

**A fallback run** (probes ca: Arabic at 20pt in a font with none). Word for Mac draws Aptos's
and Verdana's Arabic in Arial, Cambria's, Georgia's and Times New Roman's in Times New Roman,
and **the line is the drawn face's**: 23.04pt in every one of them, where Aptos's own line is
24.4 and Cambria's 23.4. Under the Mac target the stretch the coverage pass moves to another
face takes that face's line where it is one of Word for Mac's (`RunFontSelector.
fallbackLineFamily`); the Windows target keeps the document font's. The face: an absent font
whose entry says roman (drawn in Cambria) falls back to Times New Roman - the class is that of
the face drawn, where the name gives none (`FontFallback.arabicFallbackFamily`, both targets);
an absent swiss one is Calibri, which has Arabic; **Helvetica falls back to Times New Roman**
(Mac target: its PANOSE is zeros, so Word sees no sans in it); Geeza Pro draws its own Arabic
on its own line (27.12) - docx4j cannot read that file yet and draws a stand-in, on Geeza
Pro's line. `MacFallbackRunTest`. Bench 5d848a2e1c (Arabic in Aptos): every one of its 26
lines on Word's baseline, where its last was 4.8pt low.

**Complex script** (probes cs, ce, cl, cd; both targets, measured on the Mac). A `w:rtl` or
`w:cs` run, Arabic or Latin, takes `w:bCs`, `w:iCs` and `w:szCs` alone; Arabic in a run with
neither takes `w:b`, `w:i` and `w:sz`, in a bidi paragraph too. **Where nothing states
`w:szCs`** (run, styles, document defaults) a complex-script run is **10pt**, whatever `w:sz`
says: `w:sz` 40 alone is drawn at 10.08, 11.52pt a line. **An empty paragraph's mark** takes
the cs *face* only where the mark says `w:rtl` or `w:cs` (ascii Arial, cs Calibri, 20pt: three
lines of 24.4 against 23.0), and `w:szCs` in any `w:bidi` paragraph. **A list label in a
`w:bidi` paragraph** takes the cs set, whatever the item's text: a level saying ascii Arial,
cs Courier New, `w:b`, `w:sz` 40 has a 12pt regular Courier New number there and a 20pt bold
Arial one in a left-to-right paragraph. Digits stay as typed in every run.
`ComplexScriptFormatting` (`size`, `markAsDrawn`, `labelAsDrawn`), which
`XsltFOFunctions.createListBlock` and `createInlineLabel` ask; `ComplexScriptFormattingTest`.
Not built: Word draws an rtl run's Arabic upright where `w:iCs` alone is on (cs05; docx4j
draws Arial Italic), and the full stop of a bidi label's "1." in the ascii face (cl05, cl09:
Courier New Bold and Arial Bold; docx4j's label is one face, its line 2.2pt short).

---

## 6. Tables

### 6.1 Where the table sits

Normally the table's grid edge sits at the text margin + `w:tblInd`, and the first column's
text one left cell margin further right. **Below compatibility mode 15** - Word 2010's
layout engine and the ones before it - it is the first column's *text* that lands on the
text margin + `w:tblInd`, so the grid edge is one left cell margin further back.

Measured with `table-indent-compat14` / `-compat15`: the first cell's text at 72.0 / 72.0 /
77.3pt for no `w:tblInd`, `w:tblInd` 0 and `w:tblInd` 108 in mode 14, and at 77.8 / 77.8 /
83.1pt in mode 15. **Modes 11 and 12 take the shift too**: measured with
`table-grid-edge-compat12` and `-compat11` (`w:tblInd` 108, at the top level with Word's
default cell margins and with the table's own `w:tblCellMar` 108, and nested in a cell),
Word's first cell text is at 77.3pt in both modes, exactly where mode 14 puts it and 5.8pt
left of where mode 15 would. 17.1.0 briefly restricted the shift to mode 14 alone, on the
strength of the corpus document in the next paragraph, and those two goldens settled it.

**The shift is unconditional in every mode below 15**, whatever the sign of `w:tblInd`
and whether or not the table has one. Measured on `table-grid-edge-signed-compat12`, a
72pt text margin and Word's default cell margins: Word's first cell text is at 66.5pt for
`w:tblInd` -108, at 54.0 for -360, and at 72.0 for no `w:tblInd` at all - fixed layout and
autofit alike - which is margin + `w:tblInd` exactly, so the grid edge is
margin + `w:tblInd` - one cell margin throughout. Modes 14 and 15 of the same probe match
what was already implemented. 17.1.0 briefly capped the shift at `min(shift, max(0,
tblInd))` below mode 14, which put those three at 72.3 / 59.7 / 77.7.

<a id="s61autofit"></a>**A content-autofit table's grid is one cell margin wider than the
text column at each end**, because below mode 15 it is the cell *content* that spans the
column. That is the corpus document the cap was taken from - mode 12, `w:tblW` auto,
every `w:tcW` auto, `w:tcMar` 41 twips, first row a single `w:gridSpan="3"` cell holding a
centred paragraph. On a 70.85..524.45pt text column Word draws the table's borders
68.66..526.78, so the cell content runs exactly 70.85..524.45 and the centred paragraph
lands on 297.65pt, the column's own centre; sizing the grid to the column instead centred
it on 292.25 and cost the document two of Word's fifteen pages. The autofit pass adds the
two cell margins to the width it distributes (`AbstractTableWriter.autofitGridAllowanceTwips`,
zero for HTML), and the centre then comes out right whatever the cell margin is.

**The margin the shift is measured with is the first cell's own**: `w:tcMar/w:left` where
it has one, else `w:tblCellMar/w:left`, else Word's default 108. In the document above
the cells carry `w:tcMar w:left="41"` (2.05pt) while the table declares no `w:tblCellMar`,
and Word's grid sits 2.19pt outside the column at each end, not 5.4.

<a id="s61nested"></a>**A nested table takes no shift either.** Word puts the grid edge of
a table inside a `w:tc` on the containing cell's **content** edge, and adds the nested
table's own cell margin on top of that. Measured on a mode-14 first-page header (page
margin 28.35pt, outer `w:tblInd` 108, cell margin 108 both levels): Word's clip for the
nested table runs from 33.9 = 28.35 + 5.4, and its first cell's text is at 39.1, where
docx4j drew it at 34.0 - one cell margin left, on every cell of every nested table. The
outer table of the same document matched Word exactly, which is what proves the rule is
about nesting and not about the mode; `table-grid-edge-compat12` says the same at mode 12,
where Word's nested cell text is at 83.1 = the containing cell's content edge (77.4) plus
one cell margin. Whether a table is nested is not known where the indent is computed - in
the XSLT pathway the `w:tbl` reaching the table writer was unmarshalled on its own, so it
has no parent - so the shift is stamped on the `fo:table` and
`WordLayoutFixups.nestedTableGridEdge` gives it back to the tables that turn out to be
inside an `fo:table-cell`.

A `w:jc="center"` table wider than the text column is **centred by Word, overhanging both
margins**; its start-indent is the negative half of the overflow.

**A centred table narrower than the column is centred too.** `w:tblPr/w:jc="center"`
centres a table whatever its width; the rule used to fire only where the table was
*wider* than the text column, so a narrower one fell through to `start-indent` 0 and sat
at the left margin. Measured on a corpus document whose centred 5690-twip table sits on a
9638-twip column: Word draws its label "1" at x=174.3 and ours was at 75.7, 99pt out; it
is at 179.8 now.

### 6.2 Cell margins

Word applies default cell margins of 0.08in (108 twips) left and right when neither the
table nor its style sets any - a document need not define a "Normal Table" style, and
docx4j's own default styles part does not. Measured: cell text starts at the border centre
+ half the border width + 5.4pt. Applies to HTML output too.

<a id="s62tcmar"></a>A cell's **own** `w:tcMar` overrides the table's `w:tblCellMar`, and
the content-autofit sizer ([§6.3](#63-autofit-column-widths)) reads it too (17.1.0): where
a table sets `w:tblCellMar` 0 left and right and every cell overrides with `w:tcMar` 30
twips, the columns were sized to the bare text width and the cell writer then emitted 1.5pt
of padding each side - so the very line that sized the column no longer fitted. Measured
against Word: a cell whose one line is 68.9pt wide got a 68.95pt column and a 65.95pt
measure and broke in two, where Word keeps it on one line (70.8..149.5), and the accumulated
extra lines put that document's `medianDy` at -41.0. Where the cell states one side only,
the other comes from the table's pair. **10 documents of the three corpora.**

<a id="s62grid"></a>**Top and bottom margins are on Word's 1/600-inch grid (17.3.1).** Down
the row Word lays a cell margin out as a whole number of 1/600 inch (0.12pt): 28 twips are
12 units, 1.44pt. Measured on corpus document 11657 (2,393 rows of one Calibri 11 line,
`w:tblCellMar` top and bottom 28, a 0.5pt border): Word's row is 140 units, 16.80pt
(13.44 + 2 x 1.44 + 0.48), where docx4j's was 16.69 with the margins in millimetres to two
decimals (0.49mm = 1.389pt), and by each page's foot docx4j had fitted a row more than Word.
`AbstractCellMargin.formatFoTwips` now writes top and bottom on the grid: 11657 is at
Word's 222 pages (+179 lines), 7147 +5, nothing worse on class 2 but one line in a document
already a row out of step (b87 against b85vs, the Windows faces supplied, no probe moved).
**Left and right are not on it.** The default 108-twip margin is 5.414pt in millimetres
and 5.40 on the grid; moving all four sides (b86m) gained 11398 65 lines and 8814 11, but
cost 6380 140 lines and a page, 9888 15, and the `table-cell-pct` probe its exact match -
whatever Word fits a cell's lines against, it is not that exact margin. Exact points on all
four sides were worse still (-74 lines). HTML's CSS keeps millimetres.

### 6.3 Autofit column widths

Word's default table layout sizes columns from their content, and honours `w:tblGrid` only
for fixed layout (`w:tblLayout="fixed"`) or when every cell has a preferred width. Its
widths match the classic HTML automatic table layout: minimum = the widest word plus the
cell margins, maximum = the unwrapped content, a `w:tcW` fixes its column, then the maxima
if they fit, the minima if they do not, otherwise the slack shared in proportion to
(max - min).

`org.docx4j.model.table.AutofitLayout` implements it, and the FO table writer measures each
cell's *converted* content with `org.docx4j.fonts.TextMeasurer` (glyph widths from the font
FOP will use, unkerned, as Word measures). Measured against Word: 34.9 / 65.9pt for columns
Word gave 34.3 / 65.5pt of 451.3pt.

**Pictures count.** A cell holding nothing but a picture is measured at the picture's
width; measuring only text collapsed such a cell to its margins, and where every `w:tcW` is
auto the columns that did hold text then took the whole width and wrapped one word per
line.

<a id="s63grid"></a>**`w:tcW` is a preferred width, and the grid outranks it.** Word honours the
`w:tblGrid` when every cell has a preferred width, and a row's `w:tcW` need neither
describe every column nor agree with the grid - Word keeps the grid it cached and treats
the cell widths as a hint. docx4j's autofit pass read the condition per *cell* rather than
per *column*, and gave a column whose cells state a `w:tcW` exactly that width, so a table
whose row 1 was stale or partial was laid out on row 1. Measured on a landscape report
whose table is `w:tblW 14580 dxa` with a grid summing to the same 729pt while row 1's
`w:tcW` sum to 404.4pt: Word's page-3 cell clips run `43.9..81.9 | 82.6..128.2 |
128.9..182.0 | 182.4..235.5 | 236.2..327.7 | 328.4..772.3` = **728.4pt, the grid**, on a
769.9pt column (so no over-wide clamp is involved), where docx4j wrote
`width="404.4pt"` and wrapped every cell - "11:30 PM" became "11:30" + "PM", and Word's
249 lines came out as 320. The grid now wins wherever it describes every column of the
widest row and either every column has a preferred width, or the table states an absolute
`w:tblW` which the grid sums to within 1%. A row-1 `w:tcW` sum differing from the grid by
more than a tenth occurs in **45 documents** of the three corpora; the one measured above
went from 0.534 to 0.795 of Word's lines, and two more of that corpus from 0.914 to 0.986
and from 0.758 to 0.864.

The second clause used to require that **at least one cell declare a width**, and that was
wrong (17.2.0): the cells of a table written for its grid are commonly all `w:tcW auto`,
and the precondition sent exactly those tables to the content pass. Measured on a corpus
document whose `w:tblW` is `8691 dxa` - 434.55pt, which is the grid exactly - with every
cell auto: the content pass gave 73.6 / 40.9 / 242.35 / 77.7pt against the grid's 79.2 /
47.65 / 222.4 / 85.3, and its `Booked By:` label does not fit a 40.9pt column where Word's
47.65pt holds it. That document goes **0.829 to 0.991**. The shape - an absolute `w:tblW`
the grid sums to, every cell auto - is 12 documents and 35 tables of the three corpora, and
over all three the change is +128 lines matched, the medians up on all three, one page count
recovered (a table that took four pages of Word's three now takes three) and one lost, and
no document down. A table which states no width of its own and has all-auto cells was still
left to the content-based pass and §6.4's widening; since 17.3.1 it keeps its grid too
(below).

<a id="s63autogrid"></a>**A table of auto width with all-auto cells keeps a grid that holds
its content (17.3.1).** Such a table's `w:tblGrid` is Word's own autofit of its content, cached
when Word last saved the document: of the 46 such tables in the three corpora (layout not
fixed), Word's re-save left 45 grids exactly as they were. docx4j's content pass is a model of
that autofit, and where the two differ Word draws its grid. `AbstractTableWriter.autoGridWidths`
lays the table out on the grid, with three qualifications, each measured:

- **The grid must be an autofit of the content.** A column narrower than its content's
  minimum (2% and a twip allowed) is no autofit of that content: it is a generator's grid,
  which Word recomputes on open (the `table-grid-over-measure` probe's 3000/3000/3026 twips
  against tokens wider than that), and the content pass takes it as before. So is a column far
  wider than its widest content, since Word's autofit of a table with no `w:tblW` gives a
  column no more than that (two 1500-twip columns holding "one" and "two", a generated
  fixture of `TableWidthTest`). "Far" is measured: of the corpora's auto/auto tables 11
  columns are wider than docx4j's measure of their widest content, nine by 58 twips exactly
  and none by more than 103 - an offset in the measurement, not another layout - and
  refusing them at 2% cost three documents a few lines each (b94), so the bound is 2% and 150
  twips.
- **A grid wider than the text column is left to the page fit** (§6.5), whose rules let an
  autofit grid overhang the margin as Word does (14924). Taking it as content-sized instead
  squeezed it to the column and gave back 14924's gain (-27 lines) and two others'.
- **The columns are content-sized**, so a line Word keeps whole is not re-broken by the
  border width FOP charges the cell (`WordLayoutFixups.cellLineWidth`), and a column a hair
  short of the widest content docx4j measured in it - by a point and half a per cent at most
  - is given that width, room allowing: Word sized it for that content on one line, and
  docx4j's glyph widths run a fraction over Word's. On the bare grid three probes lost a line
  each (`pbdr-space` 57.95pt against the content pass's 58.05, `table-autofit-wrap` 211.9
  against 212.1, `table-cell-measure` 387.4 against 387.5, the last a line 0.02pt over).

Measured (b93 against b89, the Windows faces supplied, with §3's table-ends-the-border-run
rule): class 2 +748 lines, 2564 and 10224 from 0.77 and 0.79 to Word's every line, 14924 0.818
to 0.967, 7639 +67 lines and Word's page count, 8814 +44, 7951 +12, 14776 +11; probes two up,
none down. On the original documents rather than Word's re-saves (autoGrid on against off,
the 20 documents concerned) the effect is the same but for 14776, the one table Word's re-save
changed, so the rule does not depend on the scoring basis. Property
`docx4j.convert.out.fo.tables.autoGrid` (`false` sizes such a table from its content, as
17.3.0 did).

<a id="s63pctcells"></a>**A `w:tcW` in `pct` is a preferred width, exactly as a `dxa` one
is** (17.2.0). Reading only `dxa` left a `pct` table with *no* column preferences at all: it
failed the "every column has a preferred width" test above, fell through to the content pass,
and was laid out on its content rather than on the grid Word cached. `w:tblW pct` with
`w:tcW pct` is **61 documents and 661 tables** of the three corpora. A percentage is of the
table's own width (fiftieths of a per cent), so it needs the table to state one. Measured over
all three corpora: mean line parity 0.8826 to 0.8844, 0.8511 to 0.8523 and 0.8816 to 0.8841,
**+1183 lines matched**, the medians up on all three, `parity >= 0.98` net +1, and **twelve
documents up against one down** - one long document goes 0.914 to 0.981 with its page count
landing exactly on Word's 161, and another 0.804 to 0.929. It is read per cell, as `dxa` is;
requiring the cells to describe every column removes the one document it costs - a table whose
rows are mostly `gridSpan` cells, which declares two of its nine columns and whose other seven
are better content-sized (0.989 to 0.940) - but gives back two of the five it wins on that
corpus, which is a wash, and would treat `pct` more strictly than `dxa` for no reason the
documents support.

**The `table-cell-pct` probe, and why a generated probe cannot answer this.** The probe
(17.2.0) was built to ask which wins when the grid and the cells disagree. Each table is
`w:tblW 5000 pct` = 451.3pt and states its proportions twice; column 1's width by each reading,
against Word:

| case | grid says | cells say | **Word** |
|---|---|---|---|
| P1 grid 66.5% against cells 25% | 300.1pt | 112.8pt | **113.0pt** |
| P2 the two agree (control) | 112.8pt | 112.8pt | **113.0pt** |
| P3 cells state 20% + 40%, summing to 60% | 225.7pt | 90.3pt | **150.7pt** = 33.4% |
| P4 grid 50% against cells 25.92% | 225.7pt | 117.0pt | **117.1pt** |
| P5 the same disagreement stated in `dxa` | 300.0pt | 112.8pt | **113.2pt** |

Read literally that says the cells beat the grid in either unit, and that cells whose
percentages do not add up are scaled to fill the table. Implemented, it takes the probe from
43% to 100% - and costs an unbiased quarter of the 191-document corpus **0.8967 to 0.8771**,
seven documents down against one up.

The reason is that **the probe's `w:tblGrid` carries no authority**. A `w:tblGrid` in a
Word-authored autofit table is Word's own cached layout, so it is what Word draws; a grid this
harness generated is whatever the generator wrote, and Word recomputes from the cells on open.
So the probe measures "what Word does with a grid it did not write", which is not the corpus's
question. The corpus counter-example is direct: a `w:tblW 5000 pct` table whose writable width
(9638tw) its grid sums to - the probe's shape exactly - asks for 13.78% of column 1 where the
grid says 19.41%, and **Word draws the grid's**, the opposite of P1. It is not a compatibility
setting: that document and the probe are both `compatibilityMode 15`. Content does not explain
it either - the column's content fits the smaller width.

So the change above deliberately leaves the grid winning where the two disagree, and any future
probe about a grid must either use `w:tblLayout fixed` (which Word does not recompute) or be
round-tripped through Word before it can be read as evidence.

**Resolved by round-tripping both, 2026-09-09.** `WordGoldenRunner`'s third directory has Word
re-save each document, and a `w:tblGrid` Word writes back *is* Word's layout in twips, so this
no longer has to be inferred from a page image.

On the probe - whose grid Word did not write - Word **recomputes from the cells**, in either
unit, normalising percentages which do not add up: P1's grid of 66.5/33.5 comes back
25.0/75.0 against cells of 25/75, P3's cells of 20% and 40% come back 33.3/66.7, P4 comes back
25.92/74.08 exactly as its cells state, and P5, stated in `dxa`, comes back 25.0/75.0. That is
the page geometry above, confirmed in the file.

On the 191-document corpus, 18 documents and 36 of 727 tables had their grid rewritten, and the
split is by unit: where the cells are **`pct`**, Word's new grid matches the **cells** - the
table this section was written from goes from a cached 15.38% for column 8 to Word's 25.90%,
against the cells' 25.92% - and where they are **`dxa`** it matches the **old grid**, 3 of 4.

The reconciliation is that a grid in a Word-authored document is Word's own cached layout from
a previous session, which Word keeps; a grid this harness generated is not, so Word recomputes.
Hence the rule as it stands - the grid is authoritative, and a `pct` `w:tcW` informs the content
pass rather than overruling it. It is still not universal: one corpus table's `pct` cells
disagree with its grid and Word kept the grid, and what decides that case is open.

**The resaved grid is ground truth for every table**, which is the measurement to build on:
comparing docx4j's computed columns against it over all 727 corpus tables and 145 probe tables
gives the autofit sizer a per-table error in twips instead of a proxy read off a page. The
`table-grid-pct` probe now carries Word's answer for grids deliberately 33% over and under the
column (6000+6000 comes back 4448+4569; 3000+3000 comes back 4671+4346), including the
`w:tblLayout fixed` twins, which Word refits too - and the refit is **not** uniform
(x0.741 against x0.762), which is J28's question answered in Word's own numbers.

**Column-spanning cells.** Non-spanning cells size their columns first; a spanning cell
widens the columns it spans only when their sum falls short of what it needs, sharing by
flexibility. Word kept 31 / 385 / 30pt outer columns under two two-column spans, where
splitting the span's width evenly gave the outer columns +25pt.

<a id="s63fit"></a>**The line a content-sized column holds.** A column Word's autofit pass
sized holds its widest cell content on one line, because that content is what set the
width, and Word's fit test there does not take the cell's borders off. Measured on
`table-autofit-wrap` P04: Word's columns are 127.2 / 137.8 / 148.6pt (grid line to grid
line), the widest content in each is 116.2 / 126.8 / 137.5pt, the cell margins are 5.4 +
5.4, the first cell's text starts at the grid line + 5.4 with no border allowance, and
each of those lines is drawn whole with a fifth of a point to spare. FOP subtracts the
borders from the cell's content width as well (half of each
collapsed border, all of a separate one), so exactly the lines that sized the columns were
re-broken: all three columns of that probe wrapped, and in `pbdr-space` a cell holding
47.1pt of text in a 47.1pt column came out on two lines. `WordLayoutFixups.cellLineWidth`
gives the border allowance back as a smaller **end** padding, so the text's start - the
grid edge plus half the border plus the left cell margin (§6.2) - does not move, and the
content may reach as far past the right cell margin as Word lets it. Probe line parity 88%
-> 100% and 75% -> 100%.

<a id="s63collapsed"></a>**A collapsed border costs a cell's text measure nothing** - in a
grid-sized cell as much as in a content-sized one. `table-cell-measure` is the
measurement: every table holds one line in a column that line's own advance sized (the
advance rounded up to a whole twip, plus two twips, plus the two 108-twip cell margins),
and its three rows give the end cell margin back nothing, half the border width and the
whole border width, so the rung the wrapping stops at says what was charged. Word wraps
**no** row of the collapsed 0.5, 1.5 and 3pt tables - and its text simply starts half a
border further in and runs half a border past the right cell margin, its three tables
opening at x=77.8 / 78.3 / 79.0 and closing at 454.0 / 454.5 / 455.2, the same 376.2pt
line shifted. FOP's half-of-each-border charge wrapped the first row of the 0.5pt table
and the first two of the others. That settles H12 against the reading `table-fixed` and
`table-cellspacing` had suggested; their lines had no slack at all, so all they said was
that *something* was charged.

<a id="s63neighbour"></a>**Nor does the neighbour's** (17.3.1). The border FOP charges a cell is
the collapsed one, the wider of the cell's own and its neighbour's, and docx4j had given back
only the cell's own. Measured on `table-cell-measure-neighbour` (two fixed columns, lines at
the nominal measure less and more 0.24, 0.48 and 0.72pt): a right cell with no left border,
beside a left cell with a 1pt right border, keeps the lines 0.24 and 0.48pt over its nominal
measure in Word, which docx4j wrapped, charging half the neighbour's border; the reverse
pairing, both 1pt, none and table borders all round already matched. `cellLineWidth` gives
back half of the wider of the two on each side, a border styled none counting nothing, and
not in a table with a row-spanning cell, whose rows' sibling cells are not their columns'.
The probe 0.96 -> 1.0000; corpus document 13743's cells had been 0.48pt narrow on this account,
and it gains 71 lines (0.956 -> 0.984), 9444 goes to 1.0000; two documents lose a line or three
(5478, 11807), a cell's line now held whole by the 0.36pt half of a neighbour's 0.72pt border
that Word breaks - a knife edge our glyph widths decide.

With **separate** borders (`w:tblCellSpacing`, §6.6) Word charges what FOP charges: the
same probe's three cell-spacing tables wrap all three rows in Word and here alike, which
is two whole border widths. Nothing is given back there.

<a id="s63guard"></a>**No allowance is held back.** Until 17.1.0 a tenth of a point was,
where the width came from the grid, because FOP's line measure ran that much narrow - its
glyph advances were truncated to 1/1000 em rather than rounded, which on a 30-character
line of 12pt Liberation Serif loses 0.13pt and on a 74-character one 0.27pt. They are
rounded now ([§10](#s10advances)), and with the whole allowance given back `table-fixed`,
`table-cellspacing` and `table-cell-measure` all keep exactly the lines Word keeps: with
the guard still in place the rounded measure broke three of `table-cell-measure`'s lines
Word does not break (100% -> 97%), and without it all three probes are at 100%.

A content-sized column also carries **two twips of slack**
(`AbstractTableWriter.COLUMN_SLACK_TWIPS`), because the cell margin the FO writer emits is
rounded to `1.91mm` = 5.4152pt where Word's is 5.4: without it the line the column exists
to hold broke in two in all three of that probe's content-autofit tables, 0.03pt short.
The FO table writer stamps `docx4j-content-sized` on the `fo:table` for the fixup to read.

<a id="s63face"></a>**Bold and italic cell text is measured in the face it is set in.**
`RunFontSelector` writes the regular face's name as `font-family` for all four faces of a
family, and `font-weight` / `font-style` say which one; until 17.2.0 the sizer read only
the family, so every bold cell was measured in the regular face. `FopConfigUtil` declares
the family's bold, italic and bold-italic files to FOP under that one name, so the face
FOP draws is a settled question, and `FopConfigUtil.renderedFace` answers it the way the
declaration and FOP's own lookup do: the mapper's bold (or italic) face where the family
has one, else the regular file - which is also what FOP draws then, re-stroked when
`simulate-style` is on and weight-matched when it is off, with the regular advances either
way; bold italic is that face, or the italic, or (with `simulate-style` on and one of the
two faces missing) the regular - the italic, where the family has an italic face and no bold one
and the renderer simulates per face ([§5.6](#s56bolditalic)). Measured at 8pt: a two-word heading is 88.0pt in Verdana
Bold, which Word used, 89.1 in DejaVu Sans Bold, which FOP draws it in, and 79.6 in
DejaVu Sans - the width the column was being sized to. In one corpus document a label
column Word gives 172.9pt was given 163.9, and the 9pt went to the neighbouring column,
whose text then stayed on one line where Word wraps it, 64 times. A family without the
face is measured, as it is drawn, in the regular one, so nothing is measured narrower than
before. The probes are unchanged by it (none sets a heading in bold), and the effect on
the real-document corpora is small: the bold most of their tables carry comes from
`w:tblStylePr` conditional formatting, which docx4j did not yet apply, so there was no
bold on the span for the sizer to see. (It applies it since 17.2.0, §6.10.)

<a id="s63breaks"></a>**A column's minimum is measured at the line manager's break
opportunities, not at white space** (17.2.0). The measurement must agree with the engine
that will lay the text out - the principle [the face rule above](#s63face) rests on - and
the sizer took a column's minimum to be its widest white-space-delimited token, where the
line manager breaks inside a token wherever UAX #14 lets it and Word's solidus rules (§4.3)
allow. Measured on a corpus template: a 117-character URL, which Word breaks after its `?`
and after the hyphens in its query string and the line manager breaks at the same places,
was measured whole. Its column was sized to it - **286.25pt where Word's re-saved grid gives
216.3** - and the width it took starved the four columns beside it: 40.9 / 36.6 / 46.3 /
43.55pt against Word's 50.45 / 44.3 / 72.7 / 77.35, the last of them a `Conclusions` column
whose text then broke a letter to a line. The document was 24 pages against Word's 15.

`WordBreakOpportunities` states the opportunities once for both users. They are FOP's own:
`LineBreakStatus`, the table-driven UAX #14 implementation FOP's text managers consult
character by character, consulted the same way, so the two cannot drift; plus the
adjustments the line manager makes for Word, which now go through the same predicates - no
break after a solidus, none between a letter and a backslash, and a break before a
solidus-led word after a space (§4.3). Consecutive
text nodes are one text, as they are one `FOText` to FOP, and a unit may run across two
`fo:inline`s, because FOP's text managers cannot break at the seam of two (a fresh
`LineBreakStatus` for each, and no break opportunity at the end of a word); a trailing
space is the one thing that breaks there, as FOP gives the whitespace ending an `FOText` a
break unconditionally. A run of ordinary spaces before a break is dropped from the unit,
as FOP drops that glue at the line end and, with the default `white-space-treatment`, the
next line starts flush; a space no break separates from what follows - the one before a lone
solidus, which FOP sets as a non-breaking box - is counted. So a URL is measured to its `?`
and its hyphens (but not after a hyphen digits follow, LB25's `HY × NU`, nor at a dot, nor
after a solidus), a hyphenated compound to its hyphens, a run of ideographs to one
character, and a plain word is what it was.

Two things the line manager also does are deliberately **not** opportunities for the sizer:

- **Hyphenation.** FOP inserts hyphenation points only where the block asks for them, and
  whether Word lets automatic hyphenation narrow a column is unmeasured: the four corpus
  documents which set `w:autoHyphenation` were laid out by a reference machine with no
  proofing tools for their languages (§4.7), so their goldens and re-saved grids say nothing
  about it, and the harness scores with hyphenation off. The minimum stays the whole word,
  so a column is never narrower than its text needs with hyphenation off; a document that
  does hyphenate then has a column at least as wide as it needs, never one it must
  hyphenate to fit.
- **The emergency break** (§4.3, §6.11). Inside a cell a word wider than its measure is
  now broken at whatever character reaches the edge, so in principle every minimum could
  fall to one character. That is a consequence of the width, not an input to it - Word's
  minimum is its own break opportunities, and its columns are squeezed below them only
  when the table does not fit (§6.5) - so the break does not feed back: the sizer reads the
  FO, and the emergency break lives in the line manager's own pass over the Knuth
  sequence, after the columns exist.

**What measuring at the layout's opportunities showed about the layout.** Built on UAX #14
alone (plus the solidus rules), the sizer was line for line on the probes and the first two
corpora, and the 311-page document fell 0.9115 -> 0.8869 (277 -> 279 pages): its 36-column
table's first column went 21.4 -> 18.95pt against Word's 21.55, because its widest content
is `Quejas\Clientes\Mayoristas` and FOP's pair table breaks before each backslash - which the
line manager had always done in that column, and Word does not ([§4.3](#s43prefix)). With
the whole-word measurement the sizer had been *right by accident* there, disagreeing with
the layout it fed. The backslash rule was added to `WordBreakOpportunities`, for the line
manager and the sizer alike, and the measurement repeated - twice, since the first attempt
took Unicode 8's whole LB24 and the first corpus said Word breaks before a `$` (§4.3); what
is reported below is the backslash-only build. One place the layout and Word still differ, and the sizer follows the layout: a word
split across two runs at a break opportunity - `foo-` in one `fo:inline`, `bar` in the next -
cannot break at the seam in FOP, while Word breaks after the hyphen. And the solidus-led
predicate is now the text's rather than the mapping's, so `/123` after a space is a
solidus-led word for the line manager too, where until 17.2.0 it read the character after
the mapping and, UAX #14 keeping the solidus with the digits, did not break there.

**Measured**, against the shortfall build, probes and corpora, sequentially - the sizer at
the line manager's opportunities, the backslash rule, and the emergency break's join fix
together, since each was found by the one before it and each was re-measured on all four
sets (four runs in all; the intermediate ones are in [§4.3](#s43prefix) and
[§4.3](#s43join)). The 36 probes and the 76 on the share are line for line what they were,
in every run. The first corpus gains **+59 lines matched** (35985 -> 36044 of 40339), mean
line parity 0.8916 -> 0.8923 and one more document at or above 0.98 (52 -> 53), twelve
documents up and none down. The second gains **+111 lines** (56168 -> 56279 of 71789),
the template **0.4130 -> 0.4779 and 24 -> 19 pages** against Word's 15, its URL column now
203.55pt (Word 216.3) and the columns beside it 60.95 / 53.75 / 69.95 / 65.4 (Word 50.45 /
44.3 / 72.7 / 77.35); its mean is 0.8562 -> 0.8561, which is the certificate's four lines
([§4.3](#s43join)) against seven documents up. The third gains **+63 lines** (171349 ->
171412 of 186262), 0.8915 -> 0.8922, and one more page count equal (64 -> 65), nine
documents up and one down; the 311-page document is 0.9115 -> 0.9118 at 277 pages, its
36-column table's first column 21.4pt as before (Word 21.55). The backslash-only run's
nine-line fall on this corpus (171349 -> 171340: the 311-page document -35 on the
`s\Chicos` overflow above, a 47-page document +26) was the emergency-break interaction,
and does not survive its fix. `docx4j.convert.out.fo.tables.minimumAtBreakOpportunities=false`
restores the white-space measurement.

**The direct check.** `ColumnError` against Word's re-saved grids: the first corpus
unchanged, the second 127,241 -> 125,211 twips (the tables Word rewrote 75,463 -> 73,463),
the third 372,825 -> 371,409, no table worse. `ShortfallFit`: the content-shortfall population
is untouched (none of its seven tables holds a breakable token), and on the grid-refit
population - which holds the URL table - the shipped squeeze rule's per-column error against
Word's grid goes **0.0525 -> 0.0307** and 3,770 -> 1,634 twips, with plain proportion to the
minima 0.0601 -> 0.0290: the new minima are the closer ones.

**The one document down on the third corpus was measured, and is not a defect.** It went
0.8228 -> 0.8173 (six lines of 887) and is a lesson plan whose resources column holds YouTube
and owlcation URLs, which the emergency break now sets as `http://www.youtube.com/watc` /
`h?v=...`. Word's PDF sets them at exactly those characters - `watc|h?v=`, `S|cience-Fair-`
`Project-Which-`, `wat|ch?v=`, `lea|rning_cultures.pdf` - because the column is a
`w:tblLayout fixed` grid column of 3119 twips which Word draws at its stated width (its
nested table overhangs the text column by 7%, and its rule centres in Word's PDF are the grid
to a twip), so no share of a shortfall is involved and the concern that §6.5's squeeze had
given the column less than its widest breakable unit does not arise. Set against the golden
line by line, the new render matches eight URL lines the old one did not and loses two
(`BEST/GREAT/GOOD/` | `AVERAGE/EFFORT`, where Word's emergency break falls after the third
solidus and ours before it - a width a fraction of a character apart); the scoreboard's six
are the LCS re-pairing rows whose cells moved by a point. Nor is there a population to fit a
floor to: of the seven content-shortfall tables in the corpora (§6.5) none holds a breakable
token. Whether Word breaks between a letter and `+`, `%` or a currency sign other than `$`
remains unmeasured (it does before `$`, it does not before `\`). A word split across two
runs at a break opportunity is [§10](#s10inlineseam).

<a id="s6hidemark"></a>**`w:hideMark`: the cell mark's height is ignored when the row is
sized** (ECMA-376 17.4.23). Word writes it on every cell of a table it imports from HTML, and
an empty row of such cells is then as tall as its margins and borders alone. Measured on the
`table-hidemark` probe (cell margins 15 twips, 12pt marks): three empty rows with the flag are
8.4pt together, 2.8 each, and the same rows with 6pt marks are identical, so the mark's size
plays no part; with 15 twips of cell spacing 5pt each; without the flag a full 13.8pt line
each; a cell holding text with the flag is unchanged. A corpus letter template's three empty
rows are 25.9pt in Word (its own margins, spacing and borders) and were 41.4 in docx4j, at
four places in each of two documents, each a page too long; 107 corpus documents carry the flag
on 13,977 cells, 1,792 of them empty. `TableWriter` takes the cell's last paragraph's block
out of the cell where it paints nothing, so the row is sized by padding and borders; earlier
empty paragraphs keep their lines, only the mark is hidden. Property
`docx4j.convert.out.fo.tables.hideMark`.

<a id="s63stalegrid"></a>**A grid the cells' preferences contradict, and how Word lays a
table out on its `w:tcW`** (17.2.0). The certificate §6.11 names - the one document the
break-opportunity measurement above cost - is a seven-column autofit table (`w:tblW auto`)
every cell of which states a `dxa` width, 2116 / 1125 / 1126 / 2236 / 1951 / 948 / 948
twips, on a `w:tblGrid` of 1603 / 1863 / 721 / 1702 / 423 / 1773 / 925. docx4j drew the grid,
[as above](#s63grid), and its `BALES` column was 721 twips; Word's PDF draws that cell 51.4pt
wide, and its rule centres - 72.26 / 161.11 / 206.50 / 257.88 / 357.74 / 434.83 / 473.71 /
522.94pt - are **1777 / 908 / 1028 / 1997 / 1542 / 778 / 985** twips, the same on every row,
which is the grid Word wrote back on re-save (1778 / 905 / 1027 / 1998 / 1540 / 776 / 986)
to within the width of a rule. That is neither the grid nor the row's own widths (which sum
to 10450 on a 9020-twip column). The working hypothesis had been that Word lays such a row
out on its own `w:tcW`, so that a table's rows need not share one geometry - which, as FO
fixes `fo:table-column` widths for the whole table, would have meant synthesising a grid from
the union of every row's boundaries. It was measured first, over the three corpora and the
probes re-saved by Word (the harness's `RowGridDiff`, 5,866 tables in 406 documents):

- **1,474 tables in 91 documents** have a row whose `dxa` `w:tcW` disagree with the grid
  columns they cover by more than max(10 twips, 1%); in 1,458 of them every such row does,
  in 6 exactly one row (5 documents) and in 10 some rows. Among the disagreeing rows the
  boundaries are one geometry in 1,435 tables and several in 39 (32 documents).
- **Word drew the grid in 1,443 of the 1,474** (75 documents) and rewrote 31 (22 documents),
  29 of them with the same column count. It changed the count in **two** tables of the 1,474,
  and neither is a union of its rows' boundaries: a row is never laid out on its own widths
  while another row of the same table is laid out on different ones. **One geometry per
  table, always** - so nothing here needs per-row column geometry, and no row of any table
  in the corpora has more cells than its grid has columns.
- Neither the size of the disagreement (Word keeps grids a row's widths differ from by 121%
  and rewrites ones they differ from by under 1%) nor a content minimum wider than its
  column (kept 19 such grids, rewrote 4, against 1,748 kept and 45 rewritten where the minima
  fit) says which grids Word rewrites.

What does say what Word *draws*, in either case, is the layout rule. Fitted on the
certificate with docx4j's own content minima (877 / 320 / 766 / 1363 / 443 / 320 / 987, cell
margins in): **each column's maximum is its `w:tcW` - or its content minimum where that is
wider - and its minimum is its content minimum, and the classic auto layout of the [first
paragraph of this section](#63-autofit-column-widths) applies**: the preferences where they
fit, otherwise each column's minimum plus a share of the slack in proportion to what its
preference is above its minimum. That gives **1777 / 905 / 1028 / 1997 / 1539 / 776 / 987** -
within a twip of Word on every column, the `M/TONS` column widened past its 948 to the 987
its one word needs. The reading docx4j's `distribute` had used for a preferred column, a
*fixed* width (which is right where the preferences fit, since then the rule gives each column
exactly its preference), leaves that column at 948 and is 0.5% out elsewhere.
`AutofitLayout.distributePreferredAsMaximum` is the rule. Applied to **every** autofit table
of the corpora and probes whose columns all carry a preference - 1,699 tables, the grids Word
kept and the ones it rewrote alike - it reproduces Word's re-saved grid within 1% on 1,644
and within 5% on 1,662, with our minima as input. A kept grid is Word's own earlier answer to
the same rule, which is why the rule and the grid agree there; where they do not (24 kept
grids), it is the minima that differ - a column Word gives 2883 twips where our widest word
measures 1872, an e-mail address measured as one 171pt token in a column Word sets at 77pt.
The tables with a mix of preferred and auto columns are too few to settle (22; the fixed
reading is within 1% of Word on 5, this one on 1), so `distribute` keeps the fixed reading for
them.

**Why the rule does not simply replace the grid.** A grid Word kept is exact, and the rule
with our minima is not, so the question is only *when* the grid is not Word's layout. The
loose test - lay the table out on the rule wherever the rule and the grid differ by more than
2% - was scored on the same data: it fires on 10 rewritten grids (9 documents) of which it
fixes 6 (docx4j's columns 3.4% / 5.1% / 30% / 4.0% / 46% / 129% out, the rule under 0.2%) and
worsens 3 (0.4% -> 26%, 1.9% -> 16%, 0.3% -> 6.8%), and on **9 grids Word keeps** in 8
documents, three of them at 1.000 of Word's lines today, where it would move a column by 2%
to 65%. Net negative, and not shipped. The test that ships reads the *shape*: a `w:tcW` is a
column's maximum, so a grid column can exceed its preference only where the content forces it,
and **a grid column more than 1.2 times its preference, in a column whose measured minimum is
no wider than that preference, is a grid Word did not make from these cells**
(`AbstractTableWriter.gridContradictsPreferences`, `STALE_GRID_EXCESS`). Over the same 1,474
disagreeing tables it fires on none Word kept - the nearest kept grid has a column 11% over
its preference - and on three tables in three documents, in each of which Word's re-saved grid
is the rule's layout within 0.2% and the grid docx4j drew was 30%, 46% and 129% out on a
column. It applies to a table every cell of which states a width, of auto width, not nested,
and only where the grid fits the width available: an over-wide grid keeps §6.5's measured
rules. `docx4j.convert.out.fo.tables.refitStaleGrid=false` restores the grid.

**Measured** (b34-tcw against the break-opportunity build, probes and the three corpora,
hyphenation off as the baselines were): the 36 probes and the 76 on the share are line for
line what they were. The first corpus gains 8 lines matched (36044 -> 36052 of 40339), mean
line parity 0.8923 -> 0.8926, one document up (0.8438 -> 0.9063, the 30% column) and none
down; the second gains 19 lines (56279 -> 56298 of 71789), 0.8561 -> **0.8579**, median
0.9182 -> 0.9184 and one more document at or above 0.98 (28 -> 29): the certificate
**0.7391 -> 1.0000** and the 46% table's document 0.8590 -> 0.8820, nothing down; the third
is unchanged to the line. No page count moves. Three documents, exactly the three the
predicate names.

### 6.4 Widening to the preferred width

A preferred table width (`w:tblW` in dxa, or as a percentage of the text column) wider than
the columns sized from their content widens them until the table is that wide. The
proportions are the columns' **content** where every cell is auto-width - measured, content
of 67.4 and 74.1pt in a 400pt table gave Word 190.7 and 209.3pt - and the **`w:tblGrid`**
where any cell declares a width of its own (a `w:tcW` in `pct` is the common case): Word
lays such a table out on its grid however little content a column holds. A column with an
absolute `w:tcW` keeps it and the rest share what is left; `w:tblLayout="fixed"` uses the
grid as it stands.

**The declared-width case is a probe artefact (re-read 2026-09-11).** Where any cell
declares a width the grid is authoritative from 8 Sep (§6.3; a `pct` `w:tcW` is a preferred
width since a98854400), so no widening reaches such a table, and the measurement behind "in
the grid's proportions" was the `table-indent-compat14/15` goldens, whose 154pt grid under a
400pt `w:tblW` the harness generated - a grid Word did not write and refits on open, the trap
§6.3 records for `table-cell-pct`. In Word-written documents the shape does not occur: of the
three corpora's 1,280 tables with an absolute `w:tblW`, none is more than 2% wider than its
grid (446 documents, 5,146 tables), because Word writes the grid to the width it laid the
table out at. `TableWidthTest.declaredWidthsWidenOnTheGrid` now pins the grid. The all-auto
widening above stands, and `table-grid-overwide-auto` (2026-09-11) shows it running past the
text column at the stated width: all-auto tables whose dxa `w:tblW` is 1.7%, 10% and 29% wider
than the column are drawn at exactly that width, the 29% table's first two columns 398.8pt
against 306.4 in the `w:tblW`-less control, shared by content.

### 6.5 Over-wide tables

Widths **docx4j chooses for itself** are scaled down to the text column, since an autofit
pass sizing columns to a `w:tblW` wider than the column could run a table off the page
(117pt past the edge on one document, where Word kept it inside).

<a id="s65squeeze"></a>**Word squeezes a content-autofit table below its minima too** (measured
17.2.0, against the hypothesis that it keeps such columns at their minima and lets the table
overhang, which would have made the scaling ours alone). A 36-column corpus table whose
content minima sum to 26,129 twips has a `w:tblGrid` Word wrote and kept on re-save summing
to **9,356** - the 9,360-twip text column - so Word squeezes it into the column exactly as
`fitToAvailableWidth` does, and breaks the words inside ([§6.11](#s611)). Not scaling
(`docx4j.convert.out.fo.tables.scaleContentAutofit=false`) ran that table off the page again
and gave back the whole of the document's gain from the cell break, 0.8462 -> 0.7953; over
the three corpora it moved the same-page-count figure +1, +1, 0 and lines matched +32, -14,
-838 against scaling. Kept as a property so the measurement can be repeated. Where the
proportional squeeze and Word's part company is the **distribution**: Word's kept grid gives
that table's first column 431 twips, the next 34 columns 255 and then 254, and the last 271 -
the 431 holds `Categorizador / Período`, the 255s `sep.` and `2012`, the 271 `Totales` -
which is far flatter than proportion to the minima, and a template of `${...}` tokens beside
prose gained six pages under the cell break because its token columns were squeezed as hard
as its prose ones.

<a id="s65shortfall"></a>**How Word shares a shortfall: the cell margins are a fixed cost, and
only the text is squeezed** (17.2.0). Derived from Word's re-saved grids rather than guessed
at: `docx4j.convert.out.fo.wordLayout.dumpAutofit` has the column sizer write what it measured
for every table - the per-column content minima, maxima, preferred widths and floors - and the
harness's `ShortfallFit` joins those records to the `w:tblGrid` Word wrote for the same table and
keeps the tables whose minima exceed the width Word gave them. **The population is tiny.** Of
the 5,740 tables paired with a Word grid across the probes and the three corpora, the sizer
measured 4,276 and sized 1,275 from their content; of those, **7 multi-column tables in 4
documents** have minima that do not fit (plus 414 single-column ones, 411 of them the same
document's nested table measured two twips over its cell, which is noise), and a further **6
autofit tables in 3 documents** have a cached grid Word rewrote narrower than their minima - the
template document above is 4 of the 6. So no rule can be worth more than those documents, and
the earlier "divide equally" attempt failed because it was fitted to two tables, one of which
(the token template) is a grid-refit case its rule never reached.

The decisive table is the 36-column one, because it has three distinct column classes. With
docx4j's measurements - minima of 2672 twips for column 1, 664 for the next 34 and 881 for the
last, 216 twips of cell margins on each (the table style's 108 + 108) - and Word's 9350 to
share, *proportional to the minima* gives 987 / 237 / 315 and an equal division 260 each, where
Word wrote **431 / 255,254 / 271**. Take the margins out first and the numbers fall into place:
the text minima are 2454 / 446 / 663, the text space is 9350 - 36 x 216 = 1574, and sharing
that in proportion to the text gives 211 / 38 / 57, which with the margins back is
**427 / 254 / 273** - within 1% of Word on every column. (Word's twelve 255s and then 254s are
34 equal shares of 8648 rounded by largest remainder, and `AutofitLayout.squeeze` rounds the
same way.) On the table of a text column beside a picture, Word keeps the picture's 403 twips
of the 1198 and breaks the text into what is left: a picture is a floor too, so the FO cell
measurer now reports the widest picture with the minimum and maximum, and a column's floor is
its margins plus that. The rule is the **floor-plus-proportional** hybrid, with the floor
measured rather than fitted.

Scored on shares (the total is the page fit's business) against Word's grid, per column
|ours / Word's - 1|; "within" counts tables whose worst column is inside the band:

| rule | content shortfall, 7 tables: col mean / table median / within 1% / 5% | grid refit, 6 tables: col mean / table median / within 1% / 5% |
|---|---|---|
| proportional to the minima | 0.181 / 0.224 / 2 / 2 | 0.060 / 0.001 / 4 / 4 |
| proportional to the grid (17.1.0, grid refit) | - | 0.169 / 0.194 / 1 / 2 |
| equal | 0.246 / 0.366 / 1 / 1 | 0.250 / 0.228 / 2 / 2 |
| equal, a column below its share takes its max | 0.122 / 0.032 / 3 / 3 | 0.193 / 0.113 / 2 / 2 |
| minima ^ 0.5 | 0.124 / 0.070 / 1 / 2 | 0.113 / 0.104 / 2 / 2 |
| minima ^ 0.8 | 0.140 / 0.163 / 1 / 2 | 0.061 / 0.043 / 2 / 3 |
| floor = 1/4 of the equal share, remainder by (min - floor) | 0.161 / 0.200 / 2 / 2 | 0.043 / 0.002 / 3 / 4 |
| **floor = margins + picture, remainder by (min - floor)** | **0.106 / 0.002 / 4 / 4** | **0.053 / 0.002 / 3 / 4** |

The three content tables the rule misses are not distribution errors but measurement ones,
and the same on the grid side: one column holds a 117-character URL, which Word breaks after
its slashes and docx4j measures whole, so Word's minimum there is a third of ours; another is
a `pct` table whose second column Word gives a third of the width we measure as its minimum;
and two five-column tables of the same document have minima Word plainly measured differently
(it gives one column more than our *maximum*). Where the measurements agree - the 36-column
table, and on the grid side five equal token columns (Word: five equal), an eight-column one
(within 1%) and four of the five columns of another (within 1.6%) - the rule holds. On the
grid side plain proportion to the minima is the same rule to within the margins' share of
those minima (12%), which is why it lands one more table inside 1% there while the floor rule
has the lower mean; the 36-column table, where the margins are a third of the minima, is what
decides between them, by 2.3x on its first column. The powers and the fractional floors are
the rule's competitors only because they approximate it: a fixed floor is a power below one
for every column, and the fraction that fits best is the one closest to the margins' share of
the minima. Simpler rules were preferred wherever they were close, and none is.

What the rule reaches (both are properties, so either can be switched off to repeat the
measurement):

* `docx4j.convert.out.fo.tables.shortfallByText` (default `true`): a content-sized table whose
  minima do not fit is squeezed by `AutofitLayout.squeeze` in `fitToAvailableWidth`. `false`
  scales every column in proportion, as 17.1.0 did.
* `docx4j.convert.out.fo.tables.refitGridByContent` (default `true`): an autofit table whose
  cached grid is beyond `GRID_OVERHANG_LIMIT`, and whose measured minima do not fit the column
  either, is laid out on those minima squeezed - Word re-runs its autofit on such a table, and
  the grid population above is its answer - rather than on the grid scaled: the template's
  five equal token columns, which the scaled grid gave 113 / 69 / 96 / 70 / 105pt, come back
  equal. `false` scales the grid, as 17.1.0 did. A grid whose minima *do* fit is still scaled;
  content-sizing those was measured and rejected (candidate F, 17.2.0: too wide far more often
  than not).

**Squeezing a `pct` table into its percentage was measured and set aside.** The page fit
exempts a `pct` table ([above](#s65pct)), so one whose minima do not fit the percentage width
overhangs at its minima, where Word's grid is exactly the percentage (the 311-page document's
two-column `pct` table: minima 9355, Word 9350). Squeezing it in the content pass instead was
right on that total and wrong on two documents: a 43-page mode-12 document whose only table
states `w:tblW 5000 pct` on an 8504-twip text column with 60-twip cell margins has a grid
Word wrote of **4312 + 4312 = 8624** - the text column plus one pair of its cell margins, the
grid-edge shift of [§6.1](#s61autofit) applied to a percentage - so the squeeze into 8504 was
1.4% narrow and cost it a page (0.9493 -> 0.9293, 43 -> 44 pages against Word's 43); and a
twelve-column `pct` table whose grid Word kept, with six columns preferred and six auto,
was squeezed by the text where Word's cache gives the preferred columns their widths in
full and the auto ones as little as 7 twips (one line lost). It did win one document, a
31-page one whose single-column `pct` tables hold text wider than the percentage (0.9766 ->
0.9868), but over the corpora it was lines matched -1 on the first and the same-page-count
figure 64 -> 63 on the third, so it does not ship; the 43-page document says the `pct`
resolution below mode 15 is what to fix first.

Measured against the cell-break build, probes and corpora, sequentially: the 36 probes are
line for line what they were, and so are the 40 newer table probes on the share, with the
rule on and off; the first corpus is unchanged to the line; the second gains **+159 lines
matched** (56009 -> 56168 of 71789) and 0.8554 -> 0.8562 of mean line parity, all of it the
template document, **0.2950 -> 0.4130** - its page-1 token table is now Word's, column for
column - though its page count goes 21 -> 24 against Word's 15, because the URL table above
now gives its URL column 286pt (Word: 216) and starves the `Conclusions` column beside it
to 44pt (Word: 77), which breaks `Pas soumis à Audit` a letter to a line; that is the
measurement residual, not the rule - the sizer split at white space only, where Word and the
line manager both break that URL after its `?` and its hyphens - and it is what
[§6.3's break-opportunity measurement](#s63breaks) then fixed (24 -> 19 pages). The third corpus
gains **+1088 lines** (170261 -> 171349 of 186262) and 0.8909 -> 0.8915, again one
document: the 311-page one goes **0.8462 -> 0.9115** and 271 -> 277 pages against Word's
311, its 36-column table's first column now 21.35pt against Word's 21.55 (it was 49.35).
No aggregate figure falls, no document moves down, and no probe loses a line.

A table's **own `w:tblGrid`** is left alone even when it is wider than the text column:
measured over the corpus, Word draws tables whose grid is 3% to 19% wider than the text
column overhanging the right margin, at their grid width, and fitting them cost line parity
on eight documents.

<a id="s65pct"></a>**A `w:tblW` in `pct` is a width Word gives the table exactly**, and the
`w:tblGrid` is scaled to it - the percentage wins over the grid, where an absolute
`w:tblW` does not. Measured on `table-grid-pct`, whose text column is 9026 twips:

* `w:tblW 5000 pct`, `w:tblLayout="fixed"`, grid 4614+4614 = 9228 (2.2% over): Word's two
  columns are 224.98 and 225.22pt, the grid scaled by 9026/9228. The twin whose grid is
  3000+3000 = 6000 comes out at the same two widths, the grid scaled **up** by 1.504.
  docx4j used the grid as it stood in both, so the first table's cells were 6pt wide of
  Word's and the second's 75pt narrow, which broke three extra lines.
* `w:tblW 6000 pct` - 120% - is drawn 541.2pt wide, from the left margin to x=613.2 on a
  523.2pt column. docx4j clamped it to the column.
* `w:tblW 5000 pct` with `w:tblInd 720` is the full 9026 twips wide **starting at the
  indent**, overhanging the right margin by the indent: the percentage is of the text
  column, not of what the indent leaves of it.
* An autofit table with auto cells keeps Word's content-based distribution *within* that
  width (the 120% table's two columns are 254.0 and 286.2pt, the same 0.888 ratio as
  ours), so only the total is the percentage's.

<a id="s65pctbase"></a>**Below compatibility mode 15 the percentage is of the column widened by a
cell margin at each end** (17.3.1) - the grid edge of §6.1, which the grid check had used since
17.2.0 - where in mode 15 it is of the column. Measured on the `table-grid-pct-autofit-compat12`,
`-14` and `-15` probes (autofit tables, `w:tblW` in pct, two cells each with a left- and a
right-aligned tag): in modes 12 and 14 alike a 5000 pct table puts its cells' content from the
left margin to the right, the table 462.2pt across with Word's default 108-twip margins (451.3 +
10.8), 471.3 with 200-twip ones, and a 4000 pct table 80% of the widened 462.1; Word's re-save
writes those grids (4621+4622 twips on a 9026-twip column). docx4j laid the autofit pass out to
the column and scaled Word's grid down to it, 451.3pt, both now on the widened base
(`AbstractTableWriter.widenedPercentageWidth`); every content edge is within 0.3pt of Word's.
Mode 15 is unchanged and matched already. Scored with the break at a space before punctuation
(§4.3): 37 documents up and none down, among them 7235 +105 lines (its four 25% columns had
each been 2.5pt narrow), 3229 to Word's 11 pages and 7733 +46; class 2's documents at 0.98 or
better 243 -> 246.

<a id="s65degenerate"></a>**A percentage which resolves to less than one pair of Word's default
cell margins is not a width** (17.2.0). One corpus document states `w:tblW w:w="1"
w:type="pct"` - 0.02% of the text column, 1.9 twips - on a five-row table with a
`w:tblCellMar` of 0. Word draws the table full width, its `Personal Protective Equipment`
on one line; docx4j scaled the grid to the percentage and drew four 0.05pt columns, painting
that text across the page, and once a word wider than its cell is broken ([§6.11](#s611))
the document gained a page of one-letter lines. The floor is 216 twips (10.8pt), Word's
default margins rather than the table's own, which are zero there. It is chosen from the
corpora: of their **1,855** `pct` table widths the next-smallest is in the 30-39% band
(then two at 80-89%, 47 at 90-99%, 1,798 at 100-109% and two above), so the floor - under 3%
of any text column - fires on that one value alone. `preferredTableWidthTwips` returns "no
preferred width" for it, so the table is laid out as one that states none: content autofit,
no scaling of its grid to the percentage, no percentage exemption from the page fit.
Measured on top of the cell break: probes byte-identical, the first two corpora unchanged to
the line, and on the third that one document 0.9286 -> **0.9857** and 6 -> 5 pages, Word's
count - same page count 63 -> 64, lines matched 170253 -> 170261, median 0.9286 -> 0.9293,
mean 0.8903 -> 0.8909, documents at or above 0.98 21 -> 22 - with nothing else moved.

`AbstractTableWriter.scaleGridToPercentageWidth` scales the grid, and
`fitToAvailableWidth` no longer clamps a **percentage**-width table's autofit columns to
the column. An absolute `w:tblW` buys no such exemption - one corpus table whose
`w:tblW` asks for 117pt more than the column is kept inside it by Word - so only `pct`
overhangs. Paginated output only; in HTML the percentage is the browser's. The probe went
from 86% to 98% of Word's lines; what is left is a prose line Word breaks and FOP keeps,
by 0.1pt of the same truncated advances §10 records.

<a id="s65nestedcontainer"></a>**A nested table's container is the cell it sits in, not the
page.** The percentage above is of the text column only for a table in the flow; a table
nested in a `w:tc` gets its width from that cell, and autofits into it. docx4j resolved
both against the section's text column whatever the table was in, so a nested table came
out as wide as the page however narrow its cell - one table in a 4647-twip cell was given
12753 twips.

Measured against the `w:tblGrid` Word itself wrote when it re-saved the three corpora, over
their **631 nested tables in 37 documents** (`ColumnError`, as [above](#s65fixedpct)):

* **438 state a `w:tblW` in `pct`.** Word's saved grid is *(the containing cell, less that
  cell's margins)* × the percentage in **all 438** to within 1%. The cell width on its own
  matches 424 of them and the cell less a flat 216 twips only 12, so the margins are the
  cell's own and not a constant.
* **141 state an absolute `w:tblW`,** and Word keeps the width stated in 133 of them - in
  20 the grid Word wrote is **wider than the cell the table is in**. An absolute width is
  therefore not resolved against the container at all, exactly as it is not resolved
  against the text column ([§6.5](#s65pct)); such a table is left to overhang its cell.
* The remaining **52** have no preferred width of their own. For those the cell is the
  autofit *target* rather than the answer, the same role the text column plays in
  [§6.3](#s63grid), and none of the grid-edge allowance of [§6.1](#s61autofit) is added to
  it: a nested table's grid is not shifted off its container's edge either
  ([§6.1](#s61nested)).

The container is the cell's width taken from the **enclosing** table's `w:tblGrid` - the
cell's position in its row, after any `w:gridBefore`, expanded by its `w:gridSpan` - less
that cell's margins (its own `w:tcMar` where the table declares none, else the enclosing
table's `w:tblCellMar`, else Word's 108+108), falling back to the cell's own `dxa` `w:tcW`
where the grid does not describe it. `AbstractTableWriter.containingCellWidthTwips` finds
it by following the `w:tbl`'s JAXB parent pointers up to the cell, which means **only the
visitor pathway can answer it**: in the XSLT pathway the `w:tbl` reaching the writer was
unmarshalled from the DOM on its own and has no parent, and keeps the page-based
behaviour, as does any table whose container cannot be worked out.

Over the four sets this takes the total column error from 625767 to 565088 twips, of which
60427 of the 60679 is nested tables (280293 -> 219866); no table's error rises, and the
nested tables docx4j sizes wider than the cell they are in fall from 36 to 22, the
remainder being the absolute-width case Word overhangs too. **Line parity barely moves**:
the probe report is line for line what it was, no document of the three corpora changes by
the 0.02 the scoreboard reports on, no page count moves, and the only aggregate that moves
at all is one corpus's matched lines, 55656 -> 55675 of 71789. That is expected rather than
disappointing - the documents this corrects are grids of one character per cell, which
cannot wrap at any width, so the whole of that error was free. It is a correctness fix
these corpora have no way to reward; see the harness README on why a twip of column error
is not a cost.

<a id="s65fixedpct"></a>**Under `w:tblLayout="fixed"` the grid is the layout, and the
percentage is not resolved against anything.** Measured against the `w:tblGrid` Word itself
wrote when it re-saved the three corpora (the harness's `ColumnError`, which compares the
`fo:table-column` widths docx4j emits against Word's own grid in twips): of the 215
top-level tables stating a `pct` `w:tblW` under a fixed layout, Word's saved grid is the
authored one in **213** and the percentage width in 2. That holds in both directions - 108
of the 110 whose grid is **wider** than the percentage asks for, and all 10 of those whose
grid is narrower - and Word rewrote only 8 of the corpora's 1442 fixed-layout tables of any
width. Scaling such a grid was one of the largest single errors left: one landscape
document's three tables state 98% of a 20978-twip text column against a 6693-twip grid
their cells repeat in `dxa`, and docx4j drew them 3.07 times too wide - 13865 twips a table,
51 rows of prose left unwrapped, `medianDy` -118.9pt. Standing aside for the grid took that
document from 0.6928 to 0.8807 of Word's lines, with nothing else on that corpus moving.

This is the one place `table-grid-pct` and the real documents part company, and the probe is
the side which cannot be believed on it: P7's and P8's grids are the harness's own, so Word
has no cached layout to keep and falls back to the `w:tblW` - the trap the harness README
records about any question asked of a grid Word did not write. A grid Word wrote is a layout
Word keeps; nothing in the file tells the two apart, so this follows the documents. The cost
is measured and accepted: `table-grid-pct` goes from 100% to 92% of Word's lines (P7, whose
grid is 2.2% over, is refitted by Word), and one 11-page corpus document goes 0.9265 ->
0.9060 while its `medianDy` improves from 10.54pt to -0.07pt.

That exemption is unconditional only for a table which states a width of its own - a
`w:tblW` in `dxa` or `pct`, or `w:tblLayout="fixed"`. For an **autofit** table (`w:tblW`
absent or `auto`, layout not fixed) the grid is only the layout Word cached the last time it
laid the table out, and Word recomputes it against the page it is on now: measured, autofit
grids 1.35 to 2.7 times the text column are drawn by Word *inside* it (one 956.45pt grid on
a 453.6pt column came out 505.3pt wide), while docx4j painted half that document past the
page edge and lost 7 of Word's 15 pages. Such a grid is scaled to the column. **`w:compat/w:growAutofit`** ("Allow Tables to
AutoFit Into Page Margins") is the flag that would switch that off, and reading it was
measured and rejected in 17.1.0: the two corpus documents which state it have Word 365
fitting their grids to the column anyway, and honouring the flag cost them 0.948 -> 0.248
and 0.930 -> 0.842 of Word's lines ([settings §4(e)](word-layout-settings.md)). The
`compat-tables` probe pair carries the shape for a golden. The cut is at
**1.25** (`AbstractTableWriter.GRID_OVERHANG_LIMIT`), above the 19% Word was measured
overhanging and below the narrowest refitted case: fitting autofit grids only 1-2% over
re-broke cells Word does not break, and cost line parity on two documents.

Two corpus measurements of **grid-sized** tables disagree, which the rule above does not
yet account for: a 29%-over grid with `w:tblInd` −1300 is honoured in full and overhangs
both margins (Word's cell clips run 7.0..589.85 on a 595.35pt page), while a 1.7%-over
grid with `w:tblInd` 0 is fitted into the text column (day columns 140.6 / 133.1 / 146.2 /
141.2 / 132.8 summing to 693.8 against a 697.95pt column). The working hypothesis is that
Word clamps an over-wide grid only where the author has not deliberately indented the
table out of the column. The `table-grid-overwide` probe - the same grid 1.7%, 10% and 29%
over the column, each at `w:tblInd` 0 and −1300, autofit and fixed layout, every `w:tcW`
in dxa - is that measurement; nothing has been changed here. Its Word golden has since
arrived, and docx4j matches it on every line of all nine pages, so the rule above covers
the shapes the probe holds and the disagreement is elsewhere.

<a id="s65borders"></a>**`w:tblBorders` is resolved per cell.** Its `top`, `bottom`, `left`
and `right` describe the table's **outer** edge and `insideH`/`insideV` the rules **between**
cells (ECMA-376 17.4.39); the cell's own `w:tcBorders` overrides both. docx4j applied the
outer definition to every cell whenever `insideH` or `insideV` existed, which looks right
only where the two agree. Measured on a table whose outer borders are `nil` and whose
`insideV` is `single sz="18" color="FFFFFF"`: `mutool draw -F trace` on Word's PDF shows a
white 2.25pt rule between the columns (`fill_path x=186.1..188.2 y=251.6..278.0`) and every
one of our cells came out `border-*-style="none"`. 39 documents of the three corpora, 403
tables; the document this was measured on went from 0.17 to 0.93 of Word's lines.

### 6.6 `w:tblCellSpacing`

Word puts a whole gap (2 x the spacing) between adjacent cells and between the table edge and
the outer cells: a table of n cells is n cells and n + 1 gaps. So an interior cell is its grid
column less one gap (`gridCol - 2 x spacing`) and a cell on the table's edge one and a half
(`gridCol - 3 x spacing`; a lone column, two). FO's separate-border model puts one gap per
column and half a gap at each edge. Padding on the `fo:table` makes the edge gap whole, and
only a column on an edge gives up the spacing, once for each edge it touches
(`TableWriter.applyColumnCustomAttributes`).

<a id="s66pitch"></a>**Measured on `table-cellspacing-pitch` (17.3.1):** six fixed 1500-twip
columns, spacing of 28 and 72 twips, on `w:tblPr`, on every `w:trPr`, or both (Word lays the
three out alike), modes 14 and 15. Word's re-saved grid is `1548/1476/1476/1476/1476/1548` for
72 twips: interior columns 1500 - spacing/3, edge columns 1500 + 2 x spacing/3, summing to
the same 9000. Its cells' content edges keep that pitch (73.8pt). Until 17.3.1 docx4j took the
spacing off every column (the rule above was read on a two-column probe, both columns outer),
so every interior column was a spacing narrow, 14.4pt short by the sixth at 72 twips. Pitch and
widths now match Word to 0.1pt.

**And the table's border and padding go inside the indent.** They lie outside the content edge
`start-indent` places, so FOP hung them into the margin. From 15 the cells go in by the spacing
and half the table's left border; below 15 Word sets the first cell's text on the margin (§6.1),
so the table goes out by the spacing and the border as well as by the cell margin
(`TableWriter.cellSpacingIndentTwips`). docx4j's first text had been 1.73 and 3.85pt left of
Word's at 15 and 1.87 and 4.07pt right of it at 14; all four are now within 0.1pt.

**The gap is charged against a grid width, not against a content-autofit one.** FOP's
separate border model takes one gap per column where Word takes a whole gap and half of each
outer one, so docx4j gives the extra half back by taking the spacing off each column - which
is right for a grid width, since Word's grid includes the gaps. A content-autofit width is
built from the measured content plus `w:tblCellMar` and never had a gap in it, so taking one
out charged the spacing a second time. Measured on a letterhead with `w:tblW auto`,
`<w:tblCellSpacing w:w="15"/>`, `w:tblCellMar` 15 twips and one 2799-twip grid column: the
autofit width 2736tw (136.8pt) became a 136.05pt column and, less the cell's own 0.75pt of
padding either side, a 134.57pt measure, where the cell's line needs 135.3pt and is one line
in Word (377.4..512.5); 136.8 less the 1.5pt of `border-separation` is exactly Word's 135.3.
`TableWriter.applyColumnCustomAttributes` now takes the gap off only where the columns are
not content-sized (`CellSpacingAutofitTest`).

<a id="s66zero"></a>**A spacing of 0 still separates the borders (17.3.8).** Word draws a table's border and every
cell's border on their own wherever the table states `<w:tblCellSpacing w:w="0" w:type="dxa"/>` (the form HTML-made
tables carry): edge to edge, each taking its space, a cell's left border overlapping half the table's. Measured on Word
round bdrml1 (ml03: two-row, three-cell tables bordered outset `w:sz` 6 on the table and its cells, and inset `w:sz` 8,
at spacing 0; the same outset table without `w:tblCellSpacing` collapses, one 0.72pt line an edge): its six horizontal
borders stack where docx4j, reading 0 as no spacing, collapsed them into three, 2.3 and 3.2pt short; separated, outset
and inset are drawn in 3-D (the colour on top and left, half of it on bottom and right), collapsed as plain lines. A 0
of `w:type` **auto** is no spacing: Word collapses corpus documents 12363's and 10528's tables of that form, one line at
each shared edge, and separating them cost 12363 283 lines in a first gate (b567). Word round **bdrcs1** then measured
every way of stating it (two-row tables, single `w:sz` 8, with table and cell borders, cell borders alone and table
borders alone): **only type dxa, or no type** (Word's save writes dxa), is a spacing, at any `w:w` including 0; type
auto, nil and pct are no spacing **at 0 and at 15 alike**, drawn exactly as a table with none; and a dxa 0 stated on
each `w:trPr` alone separates as one on the table does (Word's save copies it to `w:tblPr`).
`AbstractTableWriterModel.getCellSpacingTwips` reads it so (the table's, else its rows' where every row states one),
and the FO and HTML writers separate the borders at it, with the indent of a spacing above 0 (the spacing, 0, and
half the table's left border). On bdrcs1's 27 comparable tables docx4j's pitch error against Word is now 0.17pt on
average (2.04 before; at most 0.40). The probe's pitch is now within
0.1 and 0.3pt of Word's (text x +0.2 and +0.4; the table's own left border straddles the margin where Word's starts on
it, FOP not overlapping the cells' borders on the table's). Gate b568: 7733 +86 (766 moved lines closer to Word's,
none farther), 7320 +6 twice, 5478 +4 and +5, 13321 +1; 4025 -6, whose lines break apart from Word's throughout
(0.72, a page long, before it). 529 tables in 16 corpus documents state a 0 of type dxa, 21 in 3 of type auto.

### 6.7 Rows

- A `w:tr` with nothing of its own to write - every cell continuing a vertical merge, or no
  `w:tc` at all - is drawn by Word as part of the merged cell. docx4j drops the row,
  shortens the merges that covered it by a row, and gives its height to the row above. (FOP
  rejects an empty `fo:table-row`: the content model is `table-cell+`.)
- `w:gridAfter` and `w:gridBefore` do not remove a column from the row they apply to.
- Where `w:tblGrid` declares fewer `w:gridCol` than a row has cells, the grid follows the
  widest row, as Word does; an added column takes the cell's own width, else an equal share
  of what is left of the table's width.
- **A cell which produced no block gets an empty one.** `fo:table-cell`'s content model is
  `marker* (%block;)+`, and FOP fails the whole export with "fo:table-cell is missing child
  elements" where a cell holds none. A cell whose every paragraph is hidden text produces
  none - [§9.3](#93-hidden-text)'s rule that such a paragraph leaves no line is right in the
  flow but empties the cell. Word prints the row with the cell empty, its height coming from
  the other cells, which is what an empty `fo:block` gives (it generates no line, so no
  height). One document of a 103-document corpus has eleven such cells and lost its whole
  export to them.

<a id="s67split"></a>**Below compatibility mode 15, a row is divided inside a cell paragraph at any
line (17.3.1).** Word applies neither widow control nor `w:keepLines` to a paragraph in a
table cell there, so a row breaks across the page wherever the page ends, and only
`w:cantSplit` keeps it whole. The `table-rowsplit-3` probe measured it in five documents
(modes 11, 12, 14 and 15, and 11 again with a corpus document's fifteen Word 2003
compatibility flags). Each holds rows of a two-line and a three-line cell paragraph, with the
page bottom one or two lines into the row. At modes 11, 12 and 14 Word divides the
paragraphs 1+1, 1+2 and 2+1, with `w:widowControl` absent, stated on, and with `w:keepLines`
alike. At mode 15 it moves the row whole, as FOP's default widows and orphans of 2 do. Body
paragraphs keep widow control at every mode, and the flags change nothing. So below 15
`WordLayoutFixups.splitCellParagraphsBelowMode15` gives a cell's paragraphs widows and
orphans of 1, and takes off the keep-together that `w:keepLines` (or the break-only
paragraph rule, which stands for widow control) put on them. Paragraphs inside a cell's
`fo:block-container` are left alone: a cell clipped to an exact row height, or one turned by
`w:textDirection`, cannot be divided across pages anyway. Given widows of 1 there, FOP
re-breaks the paragraph inside the container (corpus documents 7924 and 4255 lost 0.043 and
0.012 when the cell itself carried the value). Corpus document 11657 (mode 11) splits 37 of
its 200 page boundaries this way. Property
`docx4j.convert.out.fo.wordLayout.splitCellParagraphsBelowMode15`.

<a id="s67continuation"></a>**A divided cell continues from the top (17.3.1).** Word sets the
later part of a cell broken across pages at the top of its part of the row, whatever the
cell's `w:vAlign`; only the first part keeps its alignment. Measured on `table-rowsplit-3`
variant F (every cell `w:vAlign="bottom"`): on the continuation page the three cells'
remaining lines share one baseline (y=86.53), where FOP, applying `display-align="after"` to
every area the cell generates, set a one-line continuation on the longest cell's last line,
14pt lower. XSL cannot say it, so on the docx4j FO renderer (capability
`continuation-display-align`, fork CR-013) `WordLayoutFixups.continuationFromTop` writes
`fox:continuation-display-align="before"` on every centred or bottom-aligned cell. Gated on
the renderer's snapshot: nothing moved with the attribute off; with it on, ten documents and
probes moved and none went down (13102 +12 lines, 11741 +4, 11657 +3, the four
`table-rowsplit-3` modes to Word's every line). On Apache FOP nothing is written. Property
`docx4j.convert.out.fo.wordLayout.continuationFromTop`.

<a id="s68"></a>**Exact row heights.** `w:trHeight` with `w:hRule="exact"`: Word keeps the
row at that height and lets the text overflow over the rows below, where FOP treats the
height as a minimum and grows the row. docx4j clips the cell content to the exact height
(an `fo:block-container` with `overflow="hidden"`), so the rows below sit where Word puts
them; the overflowing text is clipped rather than drawn over them.

**Word's exact height is the whole row, borders included.** FOP reads `height` on an
`fo:table-row` as the cell's *content* height and advances to the next row by that plus
the border it charges the cell - half of each collapsed border, all of a separate one - so
every exact row came out half a point too tall for a 0.5pt border. `WordLayoutFixups`
takes that allowance off the row's `height` as well as off the clipping container.
Measured on `page-blank`, whose first section is 32 rows of `w:trHeight w:val="400"
w:hRule="exact"` (20pt): Word's row pitch is 20.0 (baselines 617.5 / 637.6 / 657.5 /
677.5) and docx4j's was 20.5 (630.3 / 650.8 / 671.3), 16pt over the page; FOP's area tree
put the rows 20500 millipoints apart for a 20000mp content height, and 20000mp apart once
the height was 19500mp. The same half point was the residual of `table-rowheight`, whose
two exact rows were 30.5 and 10.5pt against Word's 30.1 and 10.0 (probe line parity 89% ->
100%). `w:hRule="atLeast"` rows are not touched: Word's atLeast pitch tracks docx4j's to
0.1pt on the same probe.

<a id="s67outer"></a>**A table's outer top and bottom borders stand outside its rows (17.3.1).** FOP's
collapsing border model keeps half of each outer border inside the table and lets the other half
spill over the block before (and after) it; Word stacks the whole width outside the content.
Measured on `table-outer-border-stack` (two auto-height rows of one exact 14pt line between exact
14pt lines, single borders at sz 4, 8, 12 and 24, with and without inside borders): Word's baseline
gaps are 14 + w above the first row and below the last (16.80 and 17.04 at sz 24), docx4j's were
14 + w/2 (15.44), so every bordered table was one border width short; corpus document 9919, with
sz 6 borders, was 0.33-0.37pt short above and below each table.
`WordLayoutFixups.outerBordersOutsideTables` puts such a table in an `fo:block` padded by half the
outer border at each edge - the widest of the table's border and the cells' at that edge - and moves
the table's breaks, keeps and spaces to it, so the table and its border start lower together and a
page break still falls before the padding (padding on the `fo:table` itself is ignored in the
collapsing model, and `space-before` would be resolved against the space-after before it). The
probe's gaps come to 16.88 / 16.88 / 16.88 at sz 24, within 0.2pt of Word's; corpus document 6115
comes to Word's 7 pages (page parity 0.44 to 0.92) and 1258 to its 2. Not at an edge whose row
is exact (above): Word's exact height includes the borders. A row at least a height is padded as an
auto-height one: measured on `table-outer-border-atleast`, Word adds the whole of the top, inside
and bottom borders outside the rows whether the minimum governs (rows at least 20pt holding a 14pt
line: 63.14 before to after at sz 24, 14 + 20 + 20 + 3 x 3) or the line does. Not a table in the
separate model ([§6.6](#66-wtblcellspacing)).
`WordFlowLayoutManager` leaves space resolution's position-less auxiliary penalties - the padded
block has two - out of a keep chain: counted, a table whose rows keep together and with the next
became a mixed chain, bounded at three pages rather than one, and ran off the page (corpus document
10730, 181 words lost). Property `docx4j.convert.out.fo.wordLayout.tableOuterBorders`.

<a id="s69"></a>
### 6.8 Floating tables

A table with `w:tblPr/w:tblpPr` is a frame: Word gives it a position of its own and flows
the surrounding text around it.

**Horizontally** the frame is the page for `horzAnchor="page"` and the text column
otherwise, and the table's **grid edge** goes at `tblpX` within it, or where `tblpXSpec`
says (`left`/`inside`, `center`, `right`/`outside`). Measured on `table-floating` (mode 15,
72pt margins, `horzAnchor="margin" tblpX=4500`): Word's first cell text is at 302.7pt =
72 + 225 + one 5.4pt cell margin, so in mode 15 the grid edge is at margin + `tblpX`; below
mode 15 it is one cell margin left of that (see below). Measured on a real cover page
(`horzAnchor="margin" tblpXSpec="center"`, a 450.05pt table on a 594pt page with no
margins): Word's first cell text is at 77.8 = (594 - 450.05)/2 + 5.4. This applies to every
floating table, whether or not it is taken out of the flow; before 17.1.0 the probe's table
sat at the margin, 225pt left of Word's.

**Below mode 15 `w:tblpX` places the cell text, not the grid.** Measured on probe `table-floating-x` (modes 12 and 14 alike):
at `tblpX` 74.2pt the text stands at 74.2 and the left rule at 68.4, one cell margin to the left; with 10.8pt cell margins 74.2
and 63.1; a `w:tblInd` is added (566 twips: 102.5 and 96.8), where mode 15 ignores it; the anchor's own indent changes nothing.
Word's re-save drops that `w:tblInd`, so only the original file shows it, and drops a `tblpX` of 0: no `w:tblpX` is 0 (probe
`float-foot-edges` at mode 12: the text on the margin). A grid that stands left of the column stands out of the float's wrapper by that
much, which keeps the band Word keeps clear (the strip beside it at 469.8, where it was 5.1pt right). `tblpXSpec`, `w:jc` and bidi
tables below mode 15 are not measured, nor one with no `w:tblpX` on the page; `tblpXSpec` now is, below.

**`tblpXSpec` below mode 15.** Probe `table-floating-xspec`, a 150pt table in a 451.3pt column, text x at mode 12 against 15:
`left` is a `tblpX` of 0, the text on the frame's edge (72.0, 77.8; of the page 0.0, 5.8). `center` is the grid centred at both
(228.1, the frame the column, the page or the text; 233.6 with 10.8pt cell margins), half a `w:tblInd` added below mode 15 (242.3
with 566, 228.1 at mode 15). `right` stands one cell margin further out (384.4, 378.6). `inside` and `outside` are not measured.
A float of `center` used to get the cell margin back as a nested table does, so 4083's C.2 options stood 6.1pt right of Word's.
A table placed by `right` of the page, too wide for the band, stays in the flow without that margin: 450.8, Word's 456.4.
Word's re-save drops `tblpXSpec="left"`, so the same probe measures no `tblpX` on the page: the frame's edge, 0.0 and 5.8, where
docx4j keeps the edge `applyStartIndent` gave it (82.8, 77.6). No corpus document has that shape, so nothing is built for it.

**Vertically** Word measures the position from the page (`vertAnchor="page"`), from the
margin box (`vertAnchor="margin"`, or any `tblpYSpec`) or - the default, and 136 of the 152
`w:tblpPr` of the corpora - from the paragraph the table is anchored to
(`vertAnchor="text"`), which is the paragraph the `w:tbl` precedes. The three are
reproduced differently.

**Anchored to the text**: an `fo:float` at that paragraph, at the edge of the column the
table is nearer, with the text flowing past it. Measured on `table-floating` (a 200pt table
at `horzAnchor="margin" tblpX=4500 tblpY=1440` in a 451.3pt column): Word's anchor paragraph
begins at y=111.7 and the table's top edge is at 183.7 = 111.7 + 72 (`tblpY`), its first
cell text at 302.7; that paragraph's own lines run the full width above the table and the
next paragraph's stop at 285.8, one `w:leftFromText` (9pt) short of it. docx4j laid the
table out in the flow, taking the whole column width and pushing everything after it 102pt
down the page.

FOP gives a float the ipd of its content and ignores the padding of the block inside it -
measured, a right float's `padding-right` does not move the table and its `padding-left`
pushes it past the margin - so the float holds a **one-row table whose columns are the gap
to the text, the table, and what is left of the column**, which reserves exactly the band
Word keeps clear and puts the table at its `tblpX` within it. FOP anchors a side float to a
line and drops one which has none, so the float goes inside the anchor paragraph rather than
at flow level.

<a id="s68tblpy"></a>**`tblpY` is padding above the table inside the float, and it lands.**
Measured on `table-floating` (`tblpY=1440`, 72pt): Word's "float a" cell line is at y=186.8
and docx4j's at **186.6**. What FOP will not do is leave the lines *above* it full width:
it anchors the float at the line it sits at, so the padding narrows those lines too - Word's
first five lines of the anchor paragraph run the full width to x=516 and end at y=169.5,
where ours are cut to x=280 from the paragraph's first line. That is the whole of the
probe's residual, and it is §10's float-anchoring limitation, not the offset.

Left in the flow, where the text follows the table rather than running beside it: a table
filling more than 60% of the column (nothing useful fits beside it; measured on a CV built
out of twelve floating tables, one of them 73% of the column, where Word puts the next table
below it and FOP fitted it into the rest of the band, costing a page), one whose horizontal
position falls outside the text column, and one in a section of more than one column, since
FOP drops a float from a multi-column region silently. A table in a **cell**, a header, a
footer or a footnote is left in the flow too: FOP implements no float under an `fo:table`
and paints nothing at all for one (§10). And on Apache FOP a float which a line break inside a run
*follows* is declined, since that combination threw FOP's `TraitSetter.setVisibility` NPE
before FOP-3348 (§10); one corpus document's 219.6pt rubric table was left in the flow for
that reason alone, at a cost of 168.3pt on every line after it. The docx4j renderer floats
it (CR-032 phase 1), where its offset allows.
`docx4j.convert.out.fo.tables.float=false` leaves every one of them in the flow.

The horizontal position the band is measured from is the table's **unshifted** grid edge:
below mode 15 §6.1 has already moved the grid edge back by one left cell margin, which is
about the grid rather than about where Word puts the frame, so a table with no `w:tblpX`
arrived at −108 twips and was declined the float outright.

**Anchored to the page or the margin box**: an absolutely positioned `fo:block-container`
(the anchored-picture machinery, §9.1), which takes no space in the flow. `tblpY` is
measured to the table's top edge: measured, a table with `vertAnchor="page" tblpY=3136`
(156.8pt) has Word's first cell line at y=167.6. Where the docx states a `tblpYSpec` the
table's height is not known before layout, so the container is the whole frame with
`display-align` on it: measured, a cover table with `tblpYSpec="bottom"` and no
`w:vertAnchor` on an A4 page with a 70.9pt bottom margin has its last line at y=765.4, i.e.
its bottom edge on the **bottom margin**, so the frame for a `tblpYSpec` without
`vertAnchor="page"` is the margin box.

Nothing flows beside a positioned container, so where the flow needs the band the table is
drawn in, the two are drawn on top of each other. Three shapes are positioned: a
table which **opens its section's flow** (the cover page, the letterhead); one which
**opens a page** - everything before it on the page is empty, back to a hard break - and is
narrow enough (60% of the column) for text to fit beside it; and, since 17.1.0, one which
content **precedes** whose band is reserved in the flow ([below](#s68reserve)). Measured on
`table-floating-anchor`, whose page-anchored tables each follow a page break: Word puts the
paragraph after the table at the top of the page (y=83.1) and the table at its anchor
(168.3 for `tblpY=3136`, 697.4 for `tblpYSpec="bottom"`, 390.4 for `tblpYSpec="center"` on
the page), where docx4j left the table in the flow at 108.9 and the paragraph below it at
192.4. A full-width table which opens a page stays in the flow: measured on a corpus letter
whose page-anchored table (`tblpY=1891`, 97% of the column) has Word's next table below it
at y=257.6, positioning ours drew the two on top of each other and cost 0.08 of line parity.
A page-anchored table **mid-page** stays in the flow for the same reason - measured, Word
floats a narrow one beside the text (probe page 6: the table at y=225.9 x=368.5, the lines
beside it stopping at 339.6), which a container cannot do and a float cannot be put at an
absolute y.

<a id="s68reserve"></a>**A table which content precedes can be positioned with its band
reserved.** The reason it could not was that the flow closing over it drew the two on top
of each other; §9.5's `w:wrap` trick fixes exactly that - an invisible copy of the table
left where it was (in an `fo:block` with `visibility="hidden"`: the area keeps its size and
paints nothing) reserves the height in the flow, so what follows is pushed down while the table
itself goes to its anchor. **FOP honours `visibility` on `fo:block` only** (17.3.1; Enterprise
CR-001 §6.6 item 43): it is not inherited there, and until 17.3.1 the copy was the `fo:table`
itself marked hidden, which FOP drew in full - corpus document 5075's table appeared twice, at its
anchor and in the flow, and 13544's band copy stood in the flow over the body text. The copy now
goes inside a hidden block (`WordLayoutFixups.hidden`), which takes over its keeps and breaks;
gate b140: the duplicates gone, nothing else moving but the lines they had matched. It is right only where the flow has **not already passed** the
table's anchor; where the anchor is above the flow, Word draws the table over ground the
flow has already covered and the reservation is pure error. The fixups cannot know where
the flow has reached, and the measured cut is the anchor's own place on the page:

* a corpus letterhead whose table is anchored at `tblpY=15027` - 751.4pt down an 841.9pt
  page, with 16 paragraphs before it and the letter's body after it - goes from **0.645 to
  0.839** of Word's lines;
* three anchored in the top quarter fall: 203.3pt of a 792pt page 0.933 to 0.853, 66.7pt
  of a 1190.7pt page 0.830 to 0.801, and 94.6pt of an 841.9pt page 0.839 to 0.833.

So the band is reserved only for a table anchored in the **lower half of the page** by a
`tblpY` of its own. A **narrow** table is left in the flow whatever its anchor: Word runs
the text beside it, and reserving the whole band pushes down text Word keeps level -
measured on `table-floating-anchor`, whose page 6 has a narrow table beside the text,
reserving its band cost the probe 0.84 to 0.83 of Word's lines. So is one placed by a
`tblpYSpec`, which gives the frame rather than the table's top edge - the height is not
known before layout, so where the band falls is guesswork, and the one corpus table of
that shape with content before it lost a line.

Two more corpus documents gain lines they were losing under the positioned table
(candidate lines 108 to 151 and 43 to 52, at unchanged parity).
`docx4j.convert.out.fo.tables.reserveBand=false` leaves every such table in the flow, as
17.0.5 did.

A positioned table keeps its columns, cell margins and borders; its own `start-indent` is
reset, because the container (or the float's one-row table) carries the position.
`docx4j.convert.out.fo.tables.position=false` lays every table out in the flow, as 17.0.5
did.

`leftFromText` and `rightFromText` are the gaps the float leaves; `topFromText` and
`bottomFromText` are not used, and nothing wraps beside a *positioned* table (§10).

<a id="s68inflow"></a>**17.3.2 (CR-032 phase 1), measured on nine probes against Word 365.** What the probes
settled: a table as wide as the column laid out in the flow *is* Word's layout to within a point - the
paragraphs after it, empty or not, come below it (the "empty paragraphs behind a floating table" reading
of the corpus was of tables narrower than the column); `tblpY` is measured from the top of the anchor
paragraph's block including its space-before, and the lines that fit in the gap are laid full width
above the table; text runs down both sides of a float and takes any room at all; two floats on one
anchor sit side by side with the text between them; a negative offset pulls the table into the
preceding paragraph; a table taller than its page splits where FOP splits it, and
`doNotBreakWrappedTables` changes nothing. Four rules follow:

- **The offset of a table in the flow** (`WordLayoutFixups.inFlowOffset`): a text-anchored table left
  in the flow keeps its `tblpY`. The empty paragraphs after it whose line pitch and spacing fit in the
  gap are moved above it, and the rest of the gap is a spacer `fo:block-container` before the table
  (a spacer, not `space-before`, because FOP resolves a space against the previous paragraph's
  space-after where Word's offset adds to it: probe `table-floating-wide-empties` case 2, 8pt after +
  6pt offset). Where a text paragraph follows, Word fills the rest of the gap with its lines, which
  docx4j cannot split, so only the gap's remainder modulo that paragraph's line pitch is kept and the
  text after lands where Word's does (`-wide-anchor-text` case 2: 312.5 against Word's 313.6;
  `-wide-empties`: 304.7/461.5 against 305.7/462.7). A negative `tblpY` of up to a line and a half is a
  negative space-before, FOP's pull-up over the text before being Word's result for a small offset
  (11398: +35 lines, its pages to Word's); a larger one is not applied, since the pull-up is then over
  whole paragraphs (3653's -580pt lost 100 lines) where Word wraps the preceding lines below the table
  (CR-032 phase 3).
- **Room beside, not 60%, on the docx4j renderer**: with `side-float-edges` a table wider than 60% of
  the column floats too when `column - width - leftFromText - rightFromText` is at least 2in
  (`TableWriter.FLOAT_MIN_ROOM`). Word puts single words in a 41pt sliver (`-offset-sides` case 3), but
  FOP overflows a word that does not fit its narrowed line where Word moves it below, so narrower
  rooms cost lines (gate b182: 6705's 36pt and 54pt slivers -9, 1616's 22pt -11, 9832's 142pt -11).
  Apache FOP keeps the 60% rule.
- **The line-break anchor floats** on the docx4j renderer from 2.11-docx4j.5 (`side-float-edges`): the
  `TraitSetter.setVisibility` NPE the decline guarded against is fixed there (fop/CR-011), and Word
  floats such a table as any other (`-br-anchor` case 1: 267.5, docx4j 266.8, was 337.3). Guarded
  until the fork's `float-offset`: with an offset of more than a line and a half the table stays in
  the flow (4083's 51pt offset at the page's left cut the question above it into a column beside).
- **Two floating tables on one anchor** share the paragraph, each at its side (`-pair` case 1); the
  first used to be left in the flow because its next sibling was the second table.
- **No `vertAnchor` is the margin box**, not the text (`table-floating-anchor` case 5: Word at
  y = 72 + 100), taken where the positioned container reserves its band (the lower half of the
  page, `s68reserve`); in the upper half the text-anchored treatment stands, since an unreserved
  container ran its following text under the table (3387, 7490).

**On a renderer with `float-offset`** (fork CR-023, 2.11-docx4j.6) the float's band starts at the
offset: docx4j writes `fox:float-offset` = `tblpY` on the float with no padding inside it, and the lines
above the table keep the full width (`table-floating` 0.6875 → 0.9792, its table at 183.5 against
Word's 184.5; the four `-offset-sides` tables at Word's y). Across a floated table Word applies the
previous paragraph's space-after and the anchor's space-before both (not "larger of": they are not
adjacent in document order), so the anchor's space-before is forced to the sum and the offset grown by
the space-after. A pair of floats on one anchor keeps the padding (the renderer throws on two offset
floats), and the 2in rule stays: the renderer's `float-overflow-below` was measured inert for the sliver
documents. Left to the fork: the pair, an offset float near a page's foot (carried past the page's end,
split from its anchor: 4083, 3640), and text on both sides of a float (§6.6 item 10).

<a id="s68gapwords"></a>**What fits in the room beside a float, measured 2026-11-02** (probe `float-gap-words`, Word 365,
mode 15, A4; five cases, one a page). Word fills the room beside a float **word by word, whatever its width**,
and **never breaks a word there**: the first word that does not fit takes the rest of its paragraph **below
the float**, full width, and the room under the last word that fitted stays empty.

- Beside a text-anchored table leaving 60pt, `P02 anchor / a an as at be / by do go he / ... / us we` go in
  the room (x 464.1, seven lines), and `INTERNATIONALISATIONS` (about 150pt) starts the first line below the
  table (y 389.4, x 72), the paragraph continuing full width from there.
- Leaving 24pt: the paragraph's label `P05` (about 21pt) goes in the room, and the next word, `anchor`, goes
  below the table with the rest. So "any room at all" holds down to a word's width.
- Beside a page-anchored table at page y 3in leaving 24pt (real3 14_es-DO_tbl_4253's shape): after a
  full-width line, `in` goes in the room and `reprehenderit` below the table with the rest.
- A word wider than the column goes below the float too, and is broken there at the column's width
  (`ABCD...ABCD` 448.9pt, then `EFGH...J a an ...`).
- Beside a square-wrapped picture leaving 60pt: as beside the table, the long word below the picture
  (y 260.2, the picture's foot).

docx4j today (renderer r54, b307): beside a page-anchored table and beside a picture, Word mode breaks the
word in the room (`repr / ehen / derit / ...` down case 3's 24pt; `INTERNAT / IONALISA / TIONS` beside the
picture), where Word moves it below; and a text-anchored table wider than 60% of the column
(`TableWriter.FLOAT_MAX_SHARE`) is left in the flow, so nothing goes beside it (cases 1, 2, 4), where Word
sets what fits. The first is the renderer's emergency break measured against the room beside the float
(fop/CR-031 r52 measured it against the column, which with CR-023's mark is Word's rule; reverted in r53
for want of this evidence); the second is docx4j's.

<a id="s68gaptables"></a>**A table beside a float, measured 2026-11-02** (probe `float-gap-tables`, Word 365, mode 15, A4; a
text-anchored floating table at the left margin leaving 144pt, a one-line anchor paragraph, then the table). Word
treats a table as it treats a word: **one that fits the room goes beside the float, one that does not goes below it**.
- A 100pt table goes beside (x 385.6, the float's right edge plus its 9pt `rightFromText` and the cell margin), the
  anchor and the paragraph after it beside too.
- A 200pt table goes below the float (y 431.6, x 77.8), whether its width is a fixed `w:tblW` with fixed columns, a
  fixed `w:tblW` with percentage cells, or a percentage `w:tblW` (44%); the paragraph after it follows it, full width.
- Beside a page-anchored table at the top margin, the same: a 200pt table below it.
- A second text-anchored floating table is positioned at its own anchor whatever is there: Word drew it over the first
  (y 132.5, x 77.8, inside the first float's rows), no `w:tblOverlap` being given, and set the paragraph after it beside
  both.

docx4j today keeps a float of 66% of the column with 135pt beside it in the flow (TableWriter's 2in bound), so the
anchor and the 100pt table go below it, where Word sets them beside. Floating it (step 2, b310) put the next 200pt
table into the room, narrowed, where Word puts it below (9832, 1616, 6705, 4083: register 0e8f94f). The fork's
`blockWiderThanRoomBesideFloat` (fop/CR-024 §11.20) is this rule for obstacles only.

### 6.9 `w:textDirection`: cells whose text Word turns on its side

`w:tcPr/w:textDirection` `btLr` turns the cell's text 90° anticlockwise
(`reference-orientation="90"`) and `tbRl` turns it clockwise (`-90`). The
`fo:block-container` that carries `reference-orientation` is a **reference area**, and a
reference area turned 90° has to be given *both* of its dimensions: without them FOP
gives the rotated area an inline-progression-dimension of 0 and its viewport a
block-progression-dimension of 0 (area tree: `<block ipd="0" bpd="28800"
is-reference-area="true">` inside `<block ipd="28800" bpd="0" is-viewport-area="true">`),
so the text is set on a line of no measure, takes no width in the cell and is painted past
the page edge. Measured on a corpus certificate whose stub column is `btLr`: Word's first
line at y=53.5 x=99.9..494.8, ours at y=76.1 x=**323.5..672.7** on a 595.3pt page, with the
rows inflated to match.

The two properties are stated in the container's *own* (rotated) frame, and FOP swaps them
onto the viewport - `inline-progression-dimension` becomes the viewport's height and
`block-progression-dimension` its width in the cell. So:

* **`block-progression-dimension` = the cell's content width**: its grid width (its own
  column plus the ones a `w:gridSpan` covers) less the cell margins.
* **`inline-progression-dimension` = how tall the cell is**: the row's `w:trHeight` where
  it states one, and otherwise the cell's *minimum* content width - its longest unbreakable
  unit, the height the rotated text can always be wrapped into - capped at the page's text
  height, which no row can exceed. How tall Word actually makes an auto row depends on how
  many rotated lines the cell's width takes, which is not known before layout; the two
  bounds are that minimum and the whole content on one line, and the minimum measures
  better. Taking the whole content inflates every row whose text Word wraps: where a
  `w:trHeight` is stated it took two documents from 17 pages to 22 and from 39 to 42 (Word
  draws those rows at exactly the stated 148.55pt and 119.5pt), and where none is stated it
  cost a third 0.883 -> 0.878 against 0.884 for the minimum.

Corpus: 15 documents, 160 rotated cells. Five improve - 0.711 -> 0.747, 0.749 -> 0.773,
0.628 -> 0.647, 0.883 -> 0.884, 0.827 -> 0.830 - and two fall a line each, 0.941 -> 0.940
and 0.813 -> 0.807, on rows whose final height Word decides differently from either bound.

<a id="s610"></a>
### 6.10 Table styles: conditional formatting (`w:tblStylePr`)

A table style carries much of its appearance in its *conditions* - the bold of a header
row or first column, the shading of a band, the borders of the last row - and until 17.2.0
docx4j applied none of it (issue #546): `ParagraphStylesInTableFix` folded only the style's
own `w:pPr`/`w:rPr` into the paragraphs of a table, the writers took only its table-wide
`w:tblPr`/`w:trPr`/`w:tcPr`, and `PropertyFactory` warned "TODO" at the list. Word's
built-in `PlainTable1` is almost entirely conditional (`firstRow` and `firstCol` bold, a
repeating header, shaded odd bands). Measured on one 311-page corpus document using it for
724 tables: Word renders **9,245 lines bold, docx4j 837**; bold is 11-13% wider, so **Word
wraps 320 table rows we fit on one line**; Word repeats the header of every table and we
repeat none; Word 311 pages, docx4j 269. 30 of the 446 corpus documents use a table style
with a conditional `w:rPr`.

**Which conditions a cell is under** (`org.docx4j.model.table.TableStyleConditions`):

- **`w:tblLook` gates everything.** Read from the six attributes where any is present, else
  from the legacy `w:val` bitmask (0x0020 firstRow, 0x0040 lastRow, 0x0080 firstColumn,
  0x0100 lastColumn, 0x0200 noHBand, 0x0400 noVBand); absent altogether, Word's own default
  `04A0`. Of the corpora's 5,802 `w:tblLook`, 4,007 are `04A0`, 811 `0000` (which is *both
  bandings on* and nothing else), 432 `01E0`; 91 of the 369 documents with tables carry
  only the bitmask. The one document whose tables have no `w:tblLook` uses no table style,
  so the default has no corpus measurement behind it.
- **`w:cnfStyle` is Word's cache, split by axis.** Over the corpora Word writes the *row*
  bits (`firstRow`, `lastRow`, `oddHBand`/`evenHBand`) on the `w:tr` and again on each
  `w:p`, the *column* bits (`firstColumn`, `lastColumn`, `oddVBand`/`evenVBand`) on the
  `w:tc`, and never a corner bit: all 5,308 cell caches are column bits, all 3,392 row
  caches and 1,737 non-empty paragraph caches are row bits (`100000000000`,
  `000000100000`, `010000000000`), and 1,485 paragraphs carry `000000000000`. So the row's
  cache decides the row axis, the cell's the column axis, a paragraph's bits join whichever
  axis they name, an axis with no cache is computed from the position, and the corners are
  derived (`nwCell` = firstRow and firstCol, etc). A cache is still gated by the look, so
  a stale one cannot switch on a format the table has turned off.
- **Band arithmetic**, where there is no cache: bands count from the first row (column)
  which has no condition of its own - with `firstRow` on, row 1 is the first `band1Horz` -
  in steps of `w:tblStyleRowBandSize` / `w:tblStyleColBandSize`, and a last row or column
  with its own condition is left out of the bands. **A size stated nowhere bands nothing**
  (17.3.1): Word bands no row of a table whose style chain and own `w:tblPr` state no
  `w:tblStyleRowBandSize`, whatever the look and the style's band conditions say, and a
  size the table states alone is enough (probes `tables-banding-merged-row`,
  `tables-banding-band-size`; Word's re-save writes no band bit). docx4j assumed 1 until
  17.3.1. The columns follow the same rule (probe `tables-banding-col-band-size`). No corpus
  table is affected: all 823
  under a banded style state their sizes, as Word's own styles do. A row whose every cell
  continues a vertical merge still counts for the bands after it (the same probe). A cell spanning several
  columns is placed by its first column and is in the last column where its span reaches it.
- **Precedence** (ECMA-376-1 §17.7.6): `wholeTable`, `band1Vert`, `band2Vert`, `band1Horz`,
  `band2Horz`, `firstCol`, `lastCol`, `firstRow`, `lastRow`, `nwCell`, `neCell`, `swCell`,
  `seCell`, later overriding earlier - and the lot below the paragraph's own style and
  below direct formatting.
- **Inheritance.** A table style `w:basedOn` another inherits its conditions *per
  condition*: `StyleUtil.apply(List<CTTblStylePr>, ...)` used to replace the whole list
  when the child had any, so a child restating one condition lost every other one. The
  corpus document above also has a custom style based on `PlainTable1` which restates
  `firstRow` as `<w:b w:val="0"/>` and keeps its parent's `w:tblHeader` and bands. Two
  more inheritance gaps went with it: `StyleUtil.apply(Style, Style)` never carried
  `w:trPr` for a table style, and `apply(TrPr, TrPr)` returned a null or empty destination
  untouched, so no style's `w:trPr` ever reached the effective style.

**Where the paragraph properties are applied: `PropertyResolver`, given the paragraph's
table context** (17.3.1, CR-030). Until 17.3.1 a preprocess applied them, because the
resolver was handed a `w:pPr` and knew nothing of the table around it. `ParagraphStylesInTableFix`
walked the document with the table on a stack. It gave each table paragraph a synthetic
paragraph style per *(paragraph style, table style, applicable conditions)*, such as
`Normal-PlainTable1-firstCol-firstRow-nwCell-BR`, composed between the table style's own
properties and the paragraph style's chain. That rewrite had defects of its own: a
style-numbered paragraph in a cell lost its number, a text box in a cell took the cell's
formatting, and STYLEREF missed a heading in a cell (CR-030 §2). Now:

- **One reading of the table.** `org.docx4j.model.table.TableContext` reads a table once:
  the table style it resolves to, the look, the band sizes, each row's index and each
  cell's grid column. `forParagraph` gives a paragraph's `CellContext`. The resolver's
  overloads which take one compose four levels: `docDefaults`; the table level (the style's
  own `w:pPr`/`w:rPr`, then the applicable conditions in precedence order); the paragraph
  style's chain; direct formatting. The toggle properties combine across the table and
  paragraph-style levels (ECMA-376-1 §17.7.3).
- **The FO visitor pathway** (the default) resolves each table paragraph in its context.
  The conversion context tracks the tables as the visitor walks them, and no preprocess
  runs. A text box, a note rendered at its reference, and a header or footer each start with
  no table:
  - Word gives a text box anchored in a cell none of the table's formatting (probe
    `tables-textbox-in-cell`);
  - Word keeps a note referenced from a cell plain (`tables-footnote-in-cell`). XSL-FO
    inheritance carried the cell's bold and italic into the note's blocks until 17.3.1
    ([§8](#8-footnotes)).
- **The HTML pathways and the FO XSLT pathway** keep the synthetic styles, since a style id
  is a CSS class there. `ParagraphStylesInTableFix` asks the resolver for each id
  (`styleIdFor`, made unique where two pairs would generate the same name) and for the
  style's content (`syntheticStyle`), so nothing composes the table level a second way.
  `sourceStyleOf` gives numbering and STYLEREF the document's own style back.
- **Which table style applies is decided by name** (probes `tables-normal-table-text`,
  `tables-named-normal-table`, `tables-renamed-default-margins`). A style *named* "Normal
  Table" is Word's built-in (108 twips left and right, nothing to text), whether or not it
  is the default, and the walk up a chain ends there. The `w:default` table style applies to
  a table naming no style, whatever its name, as written and with nothing beneath it. Until
  17.3.1 `getEffectiveTableStyle` went by the default style's id.
- **[MS-DOCX]'s `overrideTableStyleFontSizeAndJustification` exception** (the default
  paragraph style's 12pt and left justification give way to the table style's) applies
  below compatibility mode 15 where the setting is not on; a document stating no mode is
  mode 12. It never applies in mode 15, where Word 365 ignores a stated `0` and re-saves it
  as `1` (probes `tables-compat-size-jc*`). Until 17.3.1 docx4j applied it in every mode,
  and the preprocess wrote `1` into the exporter's settings.

**The row and cell properties go through the writers.** `AbstractTableWriterModel` takes
each row's and cell's conditions from the same `TableContext` (17.3.1). Until then it
computed its own and counted the rows it writes, so a row whose every cell continues a
vertical merge, which the written table drops, moved the bands after it by one: a cell's
shading came from one band and its text from the other. `AbstractTableWriter` applies the
matching entries' `w:trPr` (before the row's own) and `w:tblPr`/`w:tcPr` (after the
table's own borders, before the cell's own `w:tcPr`). A `w:tblHeader` under `firstRow` makes the row a header
row - `fo:table-header`, repeated on every page, `thead` in HTML - unless a cell of it
spans into the body, which FOP rejects, or it is the last row. **Conditional borders are
those of the condition's region**, resolved onto a cell as the table's own `w:tblBorders`
are (§6.5): `top`/`bottom`/`left`/`right` on the edges which lie on the region's edges,
`insideH`/`insideV` on the ones which face another cell of the region - the first row, the
first column, the rows of a band, one corner cell. Word's built-in styles are written for
that reading: Light List's `firstRow` states `left`, `right` and `insideV="nil"`, the header
one box with no rules between its cells, and its `band1Horz` states `top` and `bottom` with
`insideV="nil"`, a row ruled above and below; read per cell, every header cell would get a
left and a right rule.

**Measured**, phase 1 (the paragraph properties alone), against the baseline which has the
bold-face column sizer (§6.3): probes unchanged (none uses a conditional table style);
batch 1 lines matched 35108 -> 35117 and mean line parity 0.8844 -> 0.8848, one document
0.8333 -> 0.8889, none down; batch 2 55682 -> 55696, mean 0.8526 unchanged; batch 3
168938 -> 169065, mean 0.8861 -> 0.8862; no document moved beyond the 0.02 floor in
batches 2 and 3. The 311-page document goes 0.7866 -> 0.7941 (13126 -> 13251 matched
lines) and is still 269 pages. That the bold reaches the runs is checked directly: its FO
carries `font-weight="bold"` on 5,893 cell blocks where it carried it on none, and counting
the lines of the three PDFs by the face they are set in (mutool), Word's has 10,196 bold
lines of 18,762, ours had 1,242 and now has 7,360. The bold lines Word has and we do not are
almost all one-character fragments (`2`, `1`, `.`, `e`, `o` - 288, 272, 272, 149, 98 of them)
and headings which pair with a differently broken line of ours: Word breaks a bold word
character by character in a column too narrow for it (§4), which is the separate defect
that holds the page count, not a run the bold failed to reach. The 42 extra lines are that
document's bold rewrapping within its columns; `ColumnError` on its content-autofit tables
is mixed, 343 tables closer to Word's grid (-61,847 tw) and 376 further (+120,314 tw), the
bold first column now measured in DejaVu Sans Bold where Word measured Verdana Bold.
`ColumnError` is unchanged on the probes and batch 1, moves one batch-2 table (252 -> 216
twips), and on batch 3 it is the document above alone: within 1% of Word's grid 3,029 ->
3,136 of 3,772 tables, within 5% 3,442 -> 3,352.

**Phases 2 and 3** (the row and cell properties, on top of phase 1): probes unchanged; batch 1
unchanged to the line; batch 2 lines matched 55696 -> 55704, mean 0.8526 -> 0.8527; batch 3
169065 -> 169191, mean 0.8862 -> 0.8866, median 0.9245 -> 0.9246, one document 0.9022 ->
0.9446 and none down. The 311-page document goes 0.7941 -> 0.7946 and **269 -> 270 pages**:
every one of its 727 PlainTable1-family tables now repeats its header (318 top-level and 409
nested), its shaded cells go 89 -> 6,722, and the +129 candidate lines are the repeated
headers. `ColumnError` does not move, as row and cell properties change no column. The page
count Word reaches (311) is held by the narrow-column character breaking above, which is a
separate change.

<a id="s611"></a>
### 6.11 A word wider than its cell

Word breaks a word as soon as it exceeds the cell it is in, at whatever character reaches
the edge, with no hyphen. Measured on a 311-page corpus document: a table whose `w:tblGrid`
Word wrote and kept on re-save - 431 twips then 35 columns of 255 - has Word drawing the
first column 21.55pt wide, about 10.75pt of content after the cell margins, and breaking
`Categorizador/Período` down 15 lines, `C / at / e / g / or / iz / a / d / or / / / P / er /
ío / d / o`, a 157pt header row; the 255-twip columns hold one character a line (`s / e / p
/ .`). That table takes Word 8.4 pages. We set the word on one line, in the 39pt of content
our 49.35pt column gives it, running to x=559 where the text column ends at 540 - text
printed past the right margin - and the narrow columns' text across their neighbours: 2.3
pages, and 2,059 of the document's 3,571 unmatched reference lines were those one-character
lines.

FOP offers no break inside a word at all (§10), and until 17.2.0 docx4j's own emergency
break (§4.3) waited for an inch of overrun before splitting one - the inch that keeps a
measure *we* got wrong from hiding behind a break, and which here kept a 31pt overrun
whole. **A block set directly in a table cell now has a tolerance of one twip** - Word's own
unit of layout, and below the disagreement between the column sizer's width and FOP's (the
`table-autofit` probe's 23.976pt column holds a 23.988pt word Word set on one line). The
word is split into one glyph mapping per character by the line manager, exactly as in body
text: **no character is added to the text**, so nothing reaches the PDF's text layer, and
Word's first step - the word gets a line of its own - is kept. A rotated cell (§6.9, whose
measure is a row height we only bound), a positioned frame or text box in a cell and a
footnote keep the inch, as does body text: a long word in a narrow section column is the
same defect, but the inch's reason still stands there and it wants measuring on its own.
`docx4j.convert.out.fo.wordLayout.cellEmergencyBreakTolerance` sets the tolerance in points;
72 is 17.1.0's behaviour.

**Zero-width spaces were the alternative, and were measured, not taken.** XSL-FO has no
`word-break: break-all`; a U+200B between the characters of an over-wide word is the one
break opportunity the FO itself can carry (docx4j writes one before a page number, and
`FldSimpleWriter` one in a field result), and FOP 2.11 treats it as a break, not a glyph:
`TextLayoutManager.addSpaces` adds every space to the text area *except* a zero-width one.
Verified on a rendered PDF - a narrow-column table with the word laced with U+200B, and a
body paragraph with the same, extracted with PDFBox, `mutool draw -F txt` and `pdftotext`:
**no U+200B in any of the three extractions**, no character of the general-punctuation block
at all, the body word extracted as `Categorizador` and the cell word as its lines `Cat / ego
/ riza / dor`, and no missing-glyph warning from FOP. So the character is safe for
copy-paste, search and a screen reader. It was not used because the line manager's split
already does the same without putting a character into the text stream that the author did
not write, and because a break opportunity the FO carries is an ordinary one: FOP fills the
line before the word with the word's head, where Word (and the line manager) give the word a
line of its own first. With Word layout off (`docx4j.convert.out.fo.wordLayout=false`)
neither exists and the word overflows as FOP paints it.

**Measured** (b31-wordbreak against the same build with the inch; three corpora, probes
byte-identical): mean line parity 0.8848 -> **0.8916**, 0.8527 -> **0.8554** and 0.8866 ->
**0.8903**; medians 0.9273 -> 0.9298, 0.9144 -> 0.9182, 0.9246 -> 0.9286; lines matched
35117 -> 35985, 55704 -> 56009 and 169191 -> 170253 (+2,235); 21 documents up, five of them
to 1.000 and one 0.6257 -> 0.9628 with its page count 23 -> 25, Word's. The 311-page
document goes 0.7946 -> **0.8462** and 270 -> 271 pages: the narrow columns' characters now
break as Word's do, but its first column is still our 49.35pt against the 21.55pt of the grid
Word kept, so its header is two lines where Word's is fifteen - that is the grid (§6.3), not
the break, and is measured on its own.

**What it costs, and what was measured against it.** The same-page-count figure falls on
two corpora, 119 -> 117 and 65 -> 63 (and rises 164 -> 166 on the first), and nine
documents lose line parity. Instrumented - the line manager logs every break with its
measure and overrun at debug - the losses are of two kinds, and neither is marginal.

Four documents break words 0.1 to 2.2pt over their columns. The certificate §4.3 names goes
1.000 -> 0.826 on `BALES` (Carlito 11pt, 27.39pt in a 25.23pt content measure, 8.6% over)
and `'A'` (11.23pt in 10.33, 8.8%), and Word's own PDF says why: it sets `BALES` at
x 211.8..239.4, inside a 56.3pt cell laid out on the row's own `w:tcW` (1126 twips), where
we lay the row on the table's `w:tblGrid` and give that cell the grid's 721-twip column,
36.05pt at x 245.3. That is §6.3's grid-versus-`w:tcW` choice - right over the corpus, wrong
for this row - and a break tolerance is not the instrument for it. The other five break
words 5 to 60pt over columns we size far narrower than Word does: a template of `${...}`
placeholder tokens beside prose, whose tables we squeeze from 19,000-24,000 twips into
9,072, goes 15 to 21 pages (0.3083 -> 0.2950); a five-page document gains a page on three
words 42-51pt wide broken into a column we collapsed to 0.2pt (0.9286 either way, page
parity 93% -> 16%); a one-page document becomes two on words 6.8-64.6pt over; and two whose
line parity *rises* overshoot the page count, 8/8 -> 8/10 at 0.7690 -> 0.8477 and 85/85 ->
85/86 at 0.8738 -> 0.8828. These are column errors the break now shows as lines, where
before it showed them as text painted over the next cell.

Five ways of not paying were measured, each on the probes (byte-identical in every case) and
the three corpora, against the same build with the inch:

| corpus | run | same page count | lines matched | median | mean | >= 0.98 |
| --- | --- | --- | --- | --- | --- | --- |
| 191 docs | the inch (before) | 164 | 35117 | 0.9273 | 0.8848 | 50 |
| | **a twip** | 166 | **35985** | 0.9298 | 0.8916 | 52 |
| | a twip or 2% of the measure | 165 | 35893 | 0.9298 | 0.8916 | 52 |
| | 2pt | 165 | 35916 | 0.9318 | **0.8920** | **53** |
| | 3pt | 164 | 35559 | 0.9318 | 0.8911 | 53 |
| | a twip, but not in a table we scaled to the page | 166 | 36005 | 0.9318 | 0.8919 | 52 |
| | a twip, and no scaling of content-autofit tables | **167** | **36017** | **0.9333** | **0.8920** | 52 |
| 156 docs | the inch (before) | **119** | 55704 | 0.9144 | 0.8527 | 28 |
| | a twip | 117 | **56009** | 0.9182 | 0.8554 | 28 |
| | a twip or 2% | 117 | 56011 | 0.9182 | 0.8554 | 28 |
| | 2pt | 117 | 55954 | 0.9182 | 0.8555 | 28 |
| | 3pt | 117 | 55966 | **0.9184** | **0.8561** | **29** |
| | not in a scaled table | 118 | 55997 | 0.9182 | 0.8548 | 28 |
| | no scaling | 118 | 55995 | 0.9182 | 0.8553 | 28 |
| 102 docs | the inch (before) | **65** | 169191 | 0.9246 | 0.8866 | 21 |
| | a twip | 63 | 170253 | 0.9286 | **0.8903** | 21 |
| | a twip or 2% | 63 | **170265** | 0.9286 | 0.8903 | 21 |
| | 2pt | 63 | 170265 | 0.9286 | 0.8903 | 21 |
| | 3pt | 63 | 170259 | 0.9286 | 0.8901 | 21 |
| | not in a scaled table | 63 | 169406 | 0.9286 | 0.8897 | 21 |
| | no scaling | 63 | 169415 | 0.9286 | 0.8898 | 21 |

The certificate: 1.000 before; 0.8261 at a twip, at 2% and under both table rules; 0.9130 at
2pt; 1.000 at 3pt. The 311-page document: 0.7946 and 270 pages before; 0.8462 / 271 at a
twip, 2%, 2pt and 3pt; **0.7952 / 270 and 0.7953 / 269 under the two table rules.**

- **A tolerance recovers no page count**, because the words those documents break are 5 to
  60pt over. 3pt recovers the certificate by hiding an 8.6% column error behind the
  threshold, and pays 426 lines and both page counts gained on the first corpus for it.
- **Both table rules recover the template's 15 pages** - its tables are scaled - **and both
  give back the whole of the 311-page document's gain**, because its table is scaled too:
  content minima of 26,129 twips into the 9,360-twip text column. And there Word's kept
  `w:tblGrid` sums to **9,356**: Word squeezes that table below its minima exactly as we do,
  and breaks the words. "We do not break a word to fit a width we invented" fails because
  Word invents the same width; "leave a content pass's columns at their minima and let the
  table overhang" fails because Word does not. The certificate is untouched by either, its
  columns being its own grid. (§6.5 has the scaling measurement.)

So the twip stands alone. `docx4j.convert.out.fo.wordLayout.cellEmergencyBreakToleranceRatio`
and `docx4j.convert.out.fo.tables.scaleContentAutofit` remain as properties so that the two
measurements can be repeated without a build. What would recover the page counts is the
columns: the row a `w:tcW` lays out where the grid does not, the column collapsed to 0.2pt,
and how Word shares a shortfall among columns when the content cannot fit (§6.5).

**Why it ships with the same-page-count figure down.** Page-count equality is a binary, and
cannot tell a table that genuinely grew from a line that spilled past the bottom, so the nine
documents whose page count moved (five lost equality, three gained it, one moved without
either) were read line by line against Word's PDF. Across the nine, **1,158 of the 1,655
lines the break adds exist in Word's own PDF**: the break is not inventing lines on its own
account. The largest gain is a 25-page document that goes 0.6257 -> 0.9628 and 23 -> 25
pages, Word's count, on 469 new lines every one of which is in Word's PDF, its per-page line
counts now tracking Word's page for page on 20 of the 25 - Word breaks the same word on its
repeated header on every page, 4.2pt over the cell. Two of the five lost page counts are
line-level improvements: an 8-page document goes 0.7690 -> 0.8477 (39 of its 53 new lines are
Word's; its two extra pages are near-empty, on a document whose first page already held 12
lines to Word's 52), and an 85-page one 0.8738 -> 0.8828 (47 of 64 new lines Word's; the 86th
page is 33 lines accumulated over 85). One document is genuinely worse, by 0.013: the 15-page
template above, 15 -> 21 pages, whose eight tables we squeeze from 19,000-24,000 twips into
9,072 so that 140 of its 520 breaks fall into cells 3 to 5pt wide, where Word's refit gives
near-equal columns. The other two expose width bugs rather than cause them: a one-page
document whose placeholders Word draws several to a line in a cell we make 103-150pt wide,
and a five-page one whose table states `w:tblW w:w="1" w:type="pct"` - 0.02% of the column,
which Word ignores and we honoured, scaling its grid to four 0.05pt columns (guarded since,
[§6.5](#s65degenerate)). And of the three
gained page counts, two are Word's layout reached (the 25-page document above and a 4-page
one whose `${…}` placeholder Word shatters in an 11.4pt cell exactly as we now do) and one
is an artefact, a 2-page document whose second page is one spilled line in Word and one line
pushed by two invented ones in ours (a ~2% column error). What the figure measures, then, is
this: a hidden width error used to paint its text over the next cell and off the page, which
a line-matching metric reads as fewer, longer, wrong lines and a page count that happens to
agree; the break turns it into lines on the page, which reads worse on the count and better
on paper. Accepted on that basis, with the width errors it exposes recorded above.

---

## 7. Sections, columns, headers and footers

**The paragraph that carries the section break** belongs to the section it *ends*, not to
the next one; at the head of the next section it rendered as an empty line at the top of
that section's first page (in HTML output too). Where such a paragraph is **empty**, Word
gives it no line at all - the mark is all it is. An empty block at the end of a section's
flow cost a line height at every mid-page break, and where it did not fit made FOP start a
page carrying only the running header. A paragraph with content of its own is still
rendered, as is one which is all the section has (a flow with no block is invalid FO); the
section break still decides the next page master.

<a id="s7pgsz"></a>**A continuous section break which changes the page size or the
orientation starts a page.** Word promotes such a break to a page break and gives each part
its own page, and a `fo:page-sequence` carries one page master, so the two parts cannot be
merged. Measured on a 22-page document whose first four `w:sectPr` are `w:type="continuous"`
and whose first three declare `<w:pgSz w:w="23814" w:h="16840" w:orient="landscape"/>` - A3
landscape - against a final A4: Word's page 1 is 1190.6 x 841.9pt with its content at
x=76.6..396.3, where docx4j merged the whole continuous run onto one master, the **last**
part's A4 won, page 1 came out 841.7 x 595.5 and the content ran to x=881.9 - 40pt past our
own page edge, one column overprinting another. Such a break now ends the section instead,
and sections whose page size agrees are merged as before. The section after the break owns
the page it starts, and shows its own headers and footers there ([below](#s7conthf); until
17.3.1 it kept the section before's, which this paragraph said Word keeps). `ConversionSectionWrapperFactory.insertPageBreak`
(which already detected the change, and inserted a `w:pageBreakBefore` on the wrong
paragraph - the last of the section rather than the first of the next - which did nothing on
a shared master). **A change of the margins or the header/footer distance alone is not
promoted (re-measured 17.2.0).** The `section-continuous-geometry` probe seemed to show Word
starting a page for a 2in top margin, a bottom-margin-and-footer change and a
footer-distance change in mode 15, but its first section's page size differs from the rest
by a twip (this rule), and its 3-line paragraphs let widow/orphan control account for the
other two pages; tried on the corpora, four mode-15 documents whose continuous sections vary
their top and bottom margins on one page (a one-page flyer of eleven sections went to 9)
said no. What the probe does show is that a 2in left margin continues on the page it falls
on, its lines moving to x=144.1, and a mode-12 letter shows the page a continuous section
begins on keeping the previous section's footer distance (its last line at y=529 under
`w:footer="5811"`) and the next page taking the new one (762) - which one page master
cannot express, so a merged run still takes its last part's geometry. A 29-page mode-15
proposal whose last section says `w:top="1417"` against `w:top="0"` has a last page Word
alone gives, and is unexplained. That document's page 1 is now 1190.7 x 842.0 and its line parity 0.6494 ->
0.6928; a second document's page count reached Word's. Corpus: 7 documents carry the shape,
2 of them where it changes the output.

<a id="s7startspage"></a>**A continuous section whose first paragraph breaks the page is
its own page-sequence.** Where the block opening the section is a paragraph carrying
`w:pageBreakBefore` - its own or its style's - or a table whose first paragraph does
([§3.3](#s33)), Word starts a page there whatever the break's type says, so the break is a
next-page break as far as layout goes: the section is not merged into the sequence before
it, and keeps its own page master, page numbering and headers instead of having them
approximated by a spanning block and indents (below). Measured on a 179-page mode-12
document whose body section - continuous, `w:pgNumType w:start="1"`, opened by a
`Heading 1` whose style breaks before - was merged into the roman-numbered front matter's
sequence: its folios ran 7, 8, 9... for Word's viii, 1, 2..., 179 footer lines, and the
heading's own break was lost to the spanning block ([§10](#10-known-fop-defects-and-limitations)).
A break-only paragraph does not count: Word puts its mark on the page the section break
opens and the break makes another ([§3.3](#s33each)), which merging reproduces.
`ConversionSectionWrapperFactory.startsPage`. Three corpus documents carry the shape. The
header/footer extent pre-pass measures a trimmed copy of the document (four filler
paragraphs per section), and the page masters it measures must be the ones the real pass
builds: its fillers now open with a page break wherever the document's section does
(`FOPAreaTreeHelper.trimContent`) - without that the pre-pass merged where the document did
not, named its masters differently, and the real masters kept the half-page defaults:
the 179-page document came out as 1,429 pages.

**A merged sequence numbers its pages as its first part does.** The sequence is built on
the `w:sectPr` which ends it, so its `w:pgNumType` was the last part's, and a section which
restarts the numbering and then runs into a continuous section lost the restart. The start
and the format now come from the first part to declare them; the sequence's own section,
which is the last, still supplies whatever no earlier part did
(`ConversionSectionWrapperFactory.usePartPageNumbering`).

**Continuous sections with different column counts.** XSL-FO fixes the column count on the
page master, so a run of continuous sections has to share one. The page-sequence takes the
**largest** count, and each narrower part is wrapped in a container both FO exporters
render as `fo:block span="all"`. FOP balances the columns before such a block, which is
what Word does at a continuous break (a next-page break balances neither side). Sections
whose counts agree are untouched. The common case is a stretch of two-column text inside a
one-column document; taking the last section's count put everything before it into two
columns.

A spanning block is a reference area of its own, so XSL-FO drops the space at its end and
the **last paragraph of the narrower part loses its space-after** (and the first block of the
columns after it its space-before). Until 17.3.1 nothing here put it back. Measured on a document whose one-column opening runs into a continuous
two-column section: the 10pt of docDefaults `w:after="200"` on the last block before the
break goes missing, Word's third line at y=290.5 against docx4j's 280.3, and every line
after it carries the -10.2. Two ways of restoring it were measured and both were dropped:
`space-after.conditionality="retain"` on that block keeps the space at *every*
reference-area end, the foot of a page included, where Word drops it - it moved a second
document's later pages by 17.7pt and cost it 0.20 of line parity - and the space-after on
the spanning block itself, which is where it belongs, is discarded by FOP as well
(measured: no change at all). See [§10](#10-known-fop-defects-and-limitations).

<a id="s7spanspace"></a>**Since 17.3.1 the two spaces at the boundary are retained**
(`WordLayoutFixups.retainSpaceAtSpanBoundaries`): `space-after.conditionality="retain"` on the
spanning block's last paragraph and `space-before.conditionality="retain"` on the first block
after it, where columns follow. That is the first attempt above, narrowed to the boundary on
both sides (ledger4's E21 proposal, never tried before); on today's code the cost the first
attempt measured at a page foot did not appear. Not where the narrower part ends in a
paragraph whose runs paint nothing: corpus documents 13459 and 8695 end it with the paragraph
holding an INDEX field's code and the section break, to which Word gives neither a line nor
its space-after (docx4j still draws that paragraph's line, a separate defect, 21pt on 13459).
An empty paragraph there does keep its space. Gate b165 against b161: 177 0.636 to 1.000 (+44
lines), 10495 +24, 79 +10, 9454 +7 in two corpora, 9539 and 3236 +1; 6116 -5, whose
boundaries are now within 1.3pt of Word's where they were 4 to 10pt off, the loss being its
columns balancing differently; no probe moved. (b163, retaining on every blank last block,
also cost 13459 -5 and 8695 -1; b164, retaining on none, lost 177, 79 and 9454.) The history
and every gate are in the Enterprise fidelity register, `causes/span-boundary-space.md`.
Property `docx4j.convert.out.fo.wordLayout.retainSpanBoundarySpace`.

<a id="s7onecol"></a>**A section declaring a single `w:col` uses that column's width**,
whether it is narrower *or wider* than the margin box. The narrow half took a 60-page
corpus document from 0.557 to 0.951 (its margin box is 451.45pt and its
`<w:col w:w="8640"/>` 432pt: Word centres on 288 where ours centred on 297.7). The wide
half is measured on a 595.35pt page with 72pt margins - a 451.35pt margin box - whose
`<w:cols w:equalWidth="0"><w:col w:w="9560"/>` declares **478pt**: Word centres a heading
on x=311.15 where ours was 297.5, and ends a right-tabbed line at 535.4 against our 508.0,
a flat **-27.4 = 550 - 522.6**, so Word's page 2 was absorbed into our page 1. Word lets
the section overhang the right margin; docx4j clamps the overhang at the page edge. A
difference under 1% of the margin box is Word's own rounding of a full-width column and is
ignored, and §7's unequal-columns table is built only for several `w:col` children.
**14 documents of the three corpora.**

<a id="s73"></a>**The column gap** comes from the columns' own `w:cols/w:col/@w:space` where
`w:cols` has `w:col` children; `w:cols/@w:space` is the equal-columns value only. With
columns of different widths the container's value is commonly nothing like the real gap -
measured, 7.7pt where the real gap was 51.25pt - so every line in the section broke
differently. Where a run of continuous sections is merged, the count and the gap come from
the same section - and where several parts have the sequence's count but not the same gap,
from the gap with the **most text across the parts sharing it**, since that is where most
of the lines are laid out. It used to be the sequence's own section whenever that had the
count: measured on a mode-15 document whose two-column training text (`w:space="284"`) is
followed in the same sequence by a five-line two-column section at `w:space="708"`, the
master took 35.4pt, the columns came out 244pt for Word's 255, and the text overflowed onto
extra pages (4 of Word's 7 matched). Summed over the parts, not the single largest one: a
six-page document alternating ten short two-column parts at `w:space="146"` with two longer
ones at 428 lost 0.26 of line parity to the largest part's gap, and is right on the summed
one (`ConversionSectionWrapperFactory.useWinningPartCols`).

**Columns of different widths.** XSL-FO's region-body columns are all the same width, so a
section with `w:cols/@w:equalWidth="0"` and `w:col` children of different widths is
rendered as a **one-row `fo:table` whose cells are the columns**, a spacer column carrying
each `w:col/@w:space`; the page-sequence is then single-column for that stretch. Measured on
a certificate whose columns are 157 and 318pt with a 24pt gap: Word's second column starts
at x=232.2, where equal columns put ours at 312.5 and every line in it broke differently.
A table cannot flow content from one column into the next, so where the document itself
says where the columns divide - a `w:br w:type="column"` per boundary - that is where they
are divided. Word divides the paragraph the break is *in*: what precedes the break ends the
column and what follows it opens the next - measured on a letterhead whose address block is
one paragraph with the break in the middle of it, where Word puts the text after the break
at the top of column 2 (y=79.5, x=397.4).

The half that opens the next column takes a line **even when the break ends the paragraph
and nothing is left of it but its mark**, and the paragraph's space-after goes with that
mark: measured on `columns-unequal`, whose break ends its paragraph, Word starts column 2 at
y=183.4, 19.4pt below column 1's 164.0 - one 13.4pt line plus the paragraph's 6pt
space-after - and starts the next section 13.9pt below column 1's last line, i.e. with no
space-after there at all. The two halves are one paragraph, so its space-after goes with the
half that ends it, set to zero on the other rather than removed (removed, the style's own
spacing - 10pt in Word's default style - would apply instead). Its space-before stays on
both halves, which is where Word puts it: taking it off the second half cost four corpus
documents 2 to 6 points of line parity each.

**Without a column break** Word balances the columns itself, and the division is estimated:
each word's advance is taken as half its font size per character, the words are filled
greedily into each column's measure, and the split is the first word at which column one is
no shorter than column two - Word gives the odd line to the first column. What the estimate
has to get right is the *ratio* of the columns' capacities, which is the ratio of their
measures whatever the per-character figure is. Measured on `columns-unequal`, whose third
section is one paragraph in columns of 157 and 318pt: Word gives each column eight lines,
dividing the paragraph inside itself ("... quis nostrud" ends column 1), and so does docx4j,
one word short of Word's division. A paragraph is divided only where every one of its runs
is plain text; a stretch holding a table, a break of its own, or more content than fits the
page is left to the region body, whose balancing can do what a one-row table cannot
(`Balance.java`). Before 17.1.0 every such section was.

Columns within 5% of each other (4716/4715, 4680/4860 in the corpora) are Word's own
rounding of equal columns and are left to the region body.
`org.docx4j.convert.out.common.wrappers.UnequalColumns` builds the table.

**On a renderer with `column-widths`** (fork CR-026, 2.11-docx4j.6) a stretch the table cannot
take - longer than a page, or holding a table or a break of its own - is laid by the region body
at the section's widths: `LayoutMasterSetBuilder.markColumnWidths` writes `fox:column-widths`
(a length per column) and `fox:column-gaps` (one per pair) on the master's `fo:region-body` where
they sum to the writable width within a point, the count is the master's `column-count` and the
columns differ by more than 5%; `column-count` and `column-gap` stay, so Apache FOP lays equal
columns from the same FO. Measured on the fork's r24 (gate b211 against b209): 10598, a CV in
125.45 / 51.25 / 360.8pt columns over eight pages, 0.2128 to 0.7527 and 10 pages to 9 (Word 8),
its right column at Word's x=210; 6116 0.6366 to 0.6773 at Word's 5 pages; nothing else moved.
Written on every unequal section instead (b210), the short stretches the table had right lost
(13753 and 1432 from 1.0) since the renderer does not balance unequal columns before a
`span="all"` block yet (the fork's phase B), and near-equal columns holding a table wider than
either overflowed the body (11126 -73): hence the routing. Two limits: a run of continuous
sections is one page-sequence with one master, so it carries one set of widths (6116's nine
divisions get the one of the section the sequence was built from); and 10598's last page is
three blank paragraphs at a column foot which Word fits and our list overshoots by 3.9pt, open.

With the renderer's `column-balancing` (fork CR-026 phase B: unequal columns balanced before a
`span="all"` block by trial) the 5% rule is lifted and near-equal widths are written as well: on r27
(gate b215 against b214) 11126 0.9560 to 1.0000, 6116 0.6773 to 0.8663 and 394 0.4798 to 0.7688, all at
Word's page counts, nothing else moving; without the balancing those widths had cost 11126 a page
(b210). 6116's explicit column breaks leave its own stretches unbalanced, as Word leaves them.

<a id="s73equal"></a>**A column break in columns of equal width**, which the region body
lays out, is the same rule and is taken the same way: the paragraph is divided at the break
(`ConversionSectionWrapperFactory` via `ColumnBreaks`, only for a section whose `w:cols`
declares more than one column), the half which follows it carries the break, and the FO
exporter turns that into `break-before="column"` on its block
(`WordLayoutFixups.columnBreaks`, which also gives the half a line where the break ended
the paragraph). The spacing is the divided paragraph's above: the space-after goes with the
half which ends it and the space-before stays on both. Until 17.1.0 the break was emitted
as an ordinary line break and the column was never taken at all.

Where the section has **one** column there is nowhere to break to, so the break stays the
line break docx4j has always made of it; a break with content before it in its block is one
docx4j did not divide, and is left alone as well.

Two things had to be fixed for FOP to take it. `WordFlowLayoutManager` moves each
paragraph's trailing leading-glue behind the break possibility that follows it (§2.3);
where that possibility is a **forced** break which *ends* the element list - which is how a
break between two blocks reaches the flow - the glue after it makes FOP's
`ElementListUtils.endsWithForcedBreak` false, `AbstractBreaker` does not end the block
sequence, and the break is silently dropped. A forced break discards glue at the start of
the column it opens anyway, so the glue is now removed rather than moved, which is the same
thing on the page and leaves the list ending in the break. Measured on a two-column corpus
document: Word's column 2 opens with "Epsum factorial" at x=315.4, where ours carried on in
column 1 at x=72.0 and spilled Word's one page onto two. (Stock FOP took the break; only
docx4j's line-and-flow managers lost it, and only for a block carrying
`docx4j:line-box` - i.e. every block docx4j writes.)

<a id="s74"></a>**Margins of merged sections.** A page master can carry only one set of
margins, so a merged run of continuous sections takes the **first** section's `w:pgMar`, as
Word starts the page, and the difference is added to the indents of the paragraphs and
tables of each part that differs. Taking the last section's margins laid the earlier content
out 2 to 8pt out of place; the text now starts within 0.03pt of Word's x. An
`fo:block-container` carrying the indents would be tidier, but a block-container in a
multi-column flow makes FOP throw when it balances the last page's columns.

A part's measure is the region body less its own indents, whatever the region body is, so
which section's margins the masters carry does not move any line - except for the one thing
an indent cannot move, the **columns**, which the region body bounds. Where the merged run
still has a multi-column part (one whose columns are equal, since unequal ones are now a
table), the masters take that part's **left and right** margins instead. 17.1.0 did this
only where that part's text column was the *wider*; a narrower one is just as wrong.
Measured on a 20-page document whose section 1 is one column at 72pt margins and whose
continuous section 2 is two columns at 85.05pt: built on section 1's 72pt, FOP divided a
468pt region into two 216pt columns where Word divides its own 441.9pt region into two of
202.95, and the parts' 13.05pt indents then came off *each column* rather than once off the
page - column 2 opened at x=337.1 against Word's 324.1, on a 187.7pt measure against
202.95, and every line of the two-column run re-wrapped. Built on 85.05pt, column 2 opens
at **324.0** on a 202.6pt measure, and the document gains 19 matched lines.

Only the left and right margins. The **top, bottom, header and footer** distances stay the
first part's, because that is the section Word starts the page with and a page master has
one before-edge: no part can carry a vertical difference as an indent the way it carries a
horizontal one. Until 17.2.0 the whole `w:pgMar` came from the reference part, which pushed
one document's first page 14.1pt down the page for a column change that moved no line at
all, and left two others 7 to 7.65pt low.

What the horizontal half does move, and an indent cannot reach, is the running **header and
footer**: they are regions of the page master, not blocks of a part's flow. Measured on a
document whose one two-column part has a 19.3pt right margin against the first section's
23.8pt, the right-aligned page number moved from Word's x=559.0..571.5 to 563.5..576.0 and
cost the document 5 of its 567 matched lines. Giving the header and footer the reference
part's inverse indent would close that; it is not done yet.

A negative `end-indent` given to a table this way used to be inherited by every paragraph in
every cell, which then ran that far past the cell's edge; `fo:table-body` now resets
`end-indent` as well as `start-indent`.

<a id="s75"></a>**Vertical alignment of a section.** `w:sectPr/w:vAlign` - Word's Page Setup
"Vertical alignment" - is `display-align` on `fo:region-body`: `center` for `center`,
`after` for `bottom`, nothing for `top`. It
costs nothing on a full page, so it applies to the whole section as Word applies it.
Measured on a 179-page specification whose title section carries
`<w:vAlign w:val="center"/>`: every line of page 1 was 112.5pt above Word's (Word's first
line at y=275.9, docx4j's at 163.4), and is now within 6pt.

<a id="s75both"></a>**`both` is vertical justification, and FO has no property for it.**
Word keeps the first block at the top of the text area and the last at its bottom, sharing
the slack between the blocks. Measured on `section-valign-bottom`, whose three `both`
sections Word opens at y=83.1 - the same as an unaligned section - and closes at 743.7 and
767.5, the bottom margin: with `display-align="center"` docx4j put the first paragraph
384.8 and the last 465.8, up to 302pt out on every line. The top is the half of it FO can
express, so `both` now takes the region's default alignment; the residual is the spread
between the blocks, and reproducing it needs FOP.

<a id="s75after"></a>**An aligned section counts its last paragraph's `space-after`** as
part of the block it aligns. `space-after.conditionality` defaults to `discard` at the end
of a reference area, so FOP dropped it and put the last line on the bottom margin. The
probe pairs a last paragraph carrying 24pt of space-after with a control carrying none:
Word's two bottom-aligned pages close at y=743.7 and 767.5, 23.8pt apart, where docx4j put
both at 767.4, and its centre-aligned pair is 11.8pt apart, half of the same 24pt. The
other end does not: a bottom-aligned section whose **first** paragraph carries 24pt of
space-before closes where the control does. `WordLayoutFixups.retainSpaceAfterInAlignedFlow`
marks the last block of an aligned flow `retain`; the probe's median dy went from 7.77 to
-0.01.

<a id="s75tbl"></a>**Where the section's last block is a table**, Word's aligned content
also holds the empty paragraph a table must be followed by. docx4j drops a paragraph whose
only content is the `w:sectPr` - Word gives it no line anywhere else, and adding one at the
end of an unaligned flow only pushes the flow's last line off the page - so since 17.1.0 it
is kept for a vertically aligned section whose content ends with a `w:tbl`, and nowhere
else (`ConversionSectionWrapperFactory.closesAlignedTable`). On the probe's three table
sections Word closed 15.69pt above us and 7.67pt on the centred one; with the paragraph's
line back, 2.26 and 0.95. The `both` section does not move, since vertical justification
takes the region's default alignment (above). What is left is that our empty block is
13.4pt tall where Word's line is 15.7.

<a id="s7gutter"></a>**The gutter.** `w:pgMar/@w:gutter` is the binding margin, and Word
adds it to the **left** margin - to the top with `w:settings/w:gutterAtTop`, and to the
right of an even page where `w:mirrorMargins` is set. `PageDimensions.getWritableWidthTwips()`
already subtracts it, so until 17.1.0 the text column was the right width and started in the
wrong place: measured on a document with `w:pgMar w:left="851" w:gutter="567"`, Word puts
every portrait line at **x=70.9** (851 + 567 twips) where docx4j's was at 42.5, -28.35pt on
all 222 pages. Two documents of the three corpora set a gutter.

<a id="s7gutterland"></a>**A landscape section takes no gutter at all.** The same document
is the measurement, since its two `w:sectPr` both carry `w:gutter="567"`: in the landscape
one, whose `w:left` is 680 twips, Word puts the running head at x=49.7 and the table's grid
edge at 28.55 = 34.0 less one 5.4pt cell margin - i.e. on `w:left` itself. Adding the
gutter there put all 222 landscape pages 28.35pt right of Word's (our text ran 62.4..843.2
against Word's 34.1..804.2, past the 841.9pt page edge) *and* narrowed the writable width,
so the document's 100%-wide tables came out 737pt against Word's 765.35pt, the full
`w:tblGrid`. It is not moved to the top either: Word's table on that page begins at
y=52.85, above the 70.9pt a top gutter would give. `PageDimensions.getGutter()` therefore
returns 0 for a landscape section, and `getWritableWidthTwips()` reads it, so the two
cannot disagree.

<a id="s7col"></a>**A single narrow `w:col`.** Where `w:cols` declares exactly one `w:col`
narrower than the margin box, Word uses that width for the text. The unequal-columns table
above is built only for *several* `w:col` children, so a single narrow one fell through:
measured on a document whose margin box is 451.45pt and whose section says
`<w:cols w:space="720" w:equalWidth="0"><w:col w:w="8640"/>` (432pt), Word centres on
`72 + 216 = 288` against docx4j's 297.7 (**+9.7pt on every centred line**) and puts the
right edge at 504 against 523.45 (**+19.45pt on every right-aligned line**), over 58 pages;
the document's line parity went 0.557 to 0.910. A declared width within 1% of the margin
box is Word's own rounding of the full width and is ignored.

**Where the body starts.** Word starts the body at the top margin and moves it down only
where the header itself reaches further, i.e. `max(top margin, header distance + header
height)`. Using the header distance alone pushed the body down by `w:pgMar/@w:header` minus
`w:pgMar/@w:top` wherever the distance was larger and the header empty (13.9pt on every
line of one document). Header and footer extents come from an area-tree pre-pass
(`FOPAreaTreeHelper`), which is how their real heights are known - or, <a id="s7measured"></a>on
a docx4j FO renderer which measures them itself (capability `measured-region-extents`, fork
CR-018; CR-031 phase 5, 17.3.1), from that renderer: docx4j writes `fox:extent="measured"` on each
region that reserves space, the page master's margin at the header (footer) distance and the
body's at what the top (bottom) margin adds to it, and the renderer makes the body's margin the
larger of that and the region's height, which is Word's rule; the pre-pass is skipped. A region
that reserves nothing (no part or an invented one, the clamped empty footer of a merged run's
single master) is not asked and keeps its stated values, a footer's
content at its foot. A header or footer painting over a negative margin keeps the pre-pass for
the document, since only the pre-pass gives that region a height it does not reserve. A header
line holding only a STYLEREF gets a zero-length leader as a strut (`StyleRefMarkers`), since the
renderer measures with marker retrieval off. Gated on the four corpora and the probes (b137
against b136, the same build with the pre-pass forced): nothing moves; 2 of 1,902 masters'
extents differ by more than 0.5pt, both in 11868, whose footer the renderer puts within 0.5pt of
Word's where the pre-pass's copy had it 11pt high; render time -7.6%.
Property `docx4j.convert.out.fo.measuredRegionExtents`. Measured:
`page-first-even-odd-heights` - a three-line first-page header, a one-line even header, a
five-line odd header containing a picture, one-line odd and three-line even footers, six
pages - matches Word on 7 of 7 pages and 318 of 318 lines.

<a id="s7hfspace"></a>**A header's height includes its last paragraph's space-after.**
XSL-FO drops space at the end of a reference area, so the pre-pass measured one space-after
short and the body then started that much too high (and ended that much too low). Measured
on a document with `w:pgMar w:top="1440" w:header="709"` whose header and footer each hold
two paragraphs 10pt apart: our `region-before` extent was 58.867pt and `region-after`
32.362pt - 11.181 + 10 + 11.181 exactly, the middle 10 being the space between the two
blocks and the trailing one excluded. Word's first body line is at y=113.6 where docx4j's
was 102.3, and Word's footer line at 722.6 where docx4j's was 731.9: **20.6pt more body on
every one of 311 pages**. `WordLayoutFixups` now pins the last block of each
`fo:static-content` with `space-after.conditionality="retain"`, so the pre-pass measures
what Word measures; the space itself is invisible either way, since a static-content is
laid out from the region's top edge. 66 documents of the three corpora have a header or
footer whose last block carries a space-after.

<a id="s7nohdr"></a>**A header or footer the document does not have reserves nothing.**
Where `w:titlePg` or `w:evenAndOddHeaders` asks for a header or footer the document has no
part for, docx4j invents an empty one (`HeaderFooterPolicy.getDummyHeader`) so that the page
master has a region to hang the static-content on. Its one empty paragraph measured a line
box, and that line box was reserved: measured on a document with no header part and no
`w:headerReference` at all, `w:pgMar w:top="432"` (21.6pt) and `w:header="706"` (35.3pt),
Word's body top is `w:top` = 21.6 where ours was `35.3 + 13.799` = 49.1, and every line and
the logo came out **+26.5 to +27.5pt** low (Word's line 203.3 -> ours 229.8; the logo's
`mutool` ty 69.9 -> 97.4). Such a part now reserves nothing, on either side. 44 documents of
the three corpora have `w:header` greater than `w:pgMar/@w:top` and no `headerReference`.

<a id="s7emptyhf"></a>**A header or footer part with nothing in it reserves nothing
either.** The rule above is about the part docx4j invents; a *real* part holding only empty
paragraphs is the same to Word. Measured on a document with `w:pgMar w:top="510"` (25.5pt)
and `w:header="709"` (35.45pt) whose `header1.xml` is a single empty `w:p`: Word's body top
is 25.5 (first baseline 38.7) where ours was `35.45 + 13.428` = 48.88 (baseline 61.6),
**+22.9pt on every page**, and Word's last page-1 row fell onto our page 2. At the foot,
a document with `w:bottom="1418"` (70.9pt) and `w:footer="5811"` (**290.55pt**) whose two
footer parts are each one empty `w:p`: Word's body runs to 756.2 and paints nothing at 551,
where our `margin-bottom="290.55pt"` ended it at 551.4 and made **3 Word pages 5**.
`HeaderFooterPolicy.reservesNothing` decides it: **at most one paragraph**, and that
paragraph holding no non-blank `w:t`, drawing, `w:pict`, table, field or symbol. The
one-paragraph limit is measured too - a single empty `w:p` is what Word writes for a header
it has been given and then cleared, while *several* empty paragraphs are blank lines the
author put there and Word reserves them: on a two-empty-paragraph header with
`w:pgMar w:top="1417"` (70.85pt) and `w:header="708"` (35.4pt), Word's first body baseline
is 110.7, i.e. a body top of about 90.6 = 35.4 + the header's own ~55pt, where reserving
nothing put ours at 70.85 and every line 19.8pt above Word's. 7 documents of the three
corpora have `w:footer` greater than `w:pgMar/@w:bottom` with every footer part empty, and
70 have a header that is only empty paragraphs.

<a id="s7emptyhdr"></a>**Refuted at the head of the page too (17.3.1): an empty header part
reserves its distance and its line**, as an empty footer part does ([§7](#s7emptyftr)). The
header reading above does not hold: 6541's goldens, cut by two builds of Word, both put its first
baseline at 62, a body top of about 48.9 = 35.45 + 13.43, not 25.5. The
`header-empty-paragraph-compat12/14/15` probes (CR-001 batch 53) settle it in every mode:
`w:pgMar w:top="900"` (45pt), `w:header="720"` (36pt), `header1.xml` one empty `w:p` of 12pt
Liberation Serif at `w:line="276"` - Word's body top is 36 + 15.87 = 51.87 in modes 12, 14 and 15
alike, where docx4j, reserving nothing, started the body at the 45pt top margin.
`FOPAreaTreeHelper` asks `HeaderFooterPolicy.isAbsent` for the header as for the footer;
`reservesNothing` now says only that a part paints nothing, which a header over a negative top
margin still needs. Gate b143 against b142: 2600 +42 lines (real2; +29 in real-c2), 6541 +9 (+8),
2064 +1, nothing worse; of 65 corpus documents with such a part the rest have a top margin past
the header's reach. `EmptyHeaderPartTest`, `MeasuredRegionExtentsTest`.

<a id="s7emptyftr"></a>**Settled, and at the foot the rule is different (17.1.0).** The two
documents which disagreed with the paragraph above are the discriminator: an *empty footer
part* is not the same as **no** footer part. With no `footerReference` at all Word reserves
nothing, not even the distance - a document whose 44 `w:sectPr` say `w:bottom="0"` with
`w:footer="720"` runs its body to the foot of the A4 page. With a footer part which happens
to paint nothing, Word still stops the body at `w:footer`: measured on an A4 document whose
three footer parts are each a single empty `w:p`, with `w:pgMar w:bottom="274"` (13.7pt) and
`w:footer="720"` (36pt), Word's body ends at y=792.5 - the distance plus the empty footer's
own 13.43pt line - and puts the next, 12pt, block on the following page, where the bottom
margin alone (a body bottom of 828.25) kept it; our page 1 held content Word puts on two.
**Both the distance and the line are reserved (17.2.0)**: 17.1.0 had reserved the
distance alone, which that measurement does not support (805.95 would have kept the 12pt
block on page 1 too), and a landscape corpus document showed the difference - 612pt high,
`w:bottom="561"` (28pt), `w:footer="720"` (36pt), one empty Footer-style `w:p` in the part,
its body text ending at y=469 and eight empty 12.65pt paragraphs after it: Word puts them on
a second page, which a body bottom of 562 (612 - 36 - 13.8) explains and 576 (the distance
alone) does not, as 576 holds all eight. `EmptyFooterPartTest`.
The clamp the "reserves nothing" rule really needed was against an **absurd** `w:footer`:
the document it was measured on states `w:footer="5811"` (290.55pt, a third of an 841.95pt
page) and Word ignores it entirely, its last baselines 756.2 and 767.0 against a 70.9pt
bottom margin. So a footer distance past **a quarter of the page** is not honoured, and
otherwise an empty footer part holds the body off at `w:footer`. **That clamp is in
question (17.2.0)**: re-read page by page, the document it was measured on is a 4-page letter
of two *continuous* sections - a letterhead section saying `w:footer="5811"` and, from a
few lines down page 1, a second saying 709 - and Word ends its pages 1 and 2 at y=531 and
529, which is 841.95 - 290.55 - the empty footer's line, and only page 3 at 762. The 5811
is honoured on the pages the first section's geometry governs, and the 756.2 / 767.0
baselines read as "ignored" are page 3's, the second section's. Which pages a continuous
section's geometry governs was the open question; the letter answers it for itself - Word
continues on the page and gives each page the section in force at its start, so page 2
keeps the 5811 - which one page master cannot express ([§7](#s7pgsz)). So the clamp stood
as the lesser error for a run merged onto one master, and that letter is one page short of
Word's four. **Since 17.3.1 the distance is honoured whatever its size** - CR-031 confirmed the
reading (a page takes the vertical margins of the section owning its first line,
[§7](#s7pagemasters)), and the `section-continuous-geometry` golden's S3, 290.55pt over an empty
footer part, ends its own pages at 508.9 - **except on the one master of a merged run whose
parts' vertical margins differ and which has no part masters** (Apache FOP, or a renderer
without `page-master-by-content`), where it would end every page of the run high and the clamp
stays the lesser error. With part masters each section's distance is on the pages it owns.
`EmptyFooterPartTest`, `PageMasterByContentTest`.
`HeaderFooterPolicy.isAbsent` tells the two cases apart. Until 17.3.1 the head of the page
kept the rule above, an empty part reserving neither the distance nor a line box; it follows
the foot now ([§7](#s7emptyhdr)). **15 documents of the three corpora have an empty
footer part.**

<a id="s7emptyspacing"></a>**Where an empty part reserves, its paragraphs' spacing is
reserved too (17.3.1).** 17.1.0 retained a header's or footer's edge spacing
([§7](#s7hfspace), [§7](#s7hfspacebefore)) only where the region drew something, so an empty
part that reserves its lines - several empty header paragraphs ([§7](#s7emptyhf)), any empty
footer part (above) - lost its first paragraph's space-before and its last one's space-after.
Corpus document 4117 says Word keeps both. Its first-page header is two empty paragraphs, the
first `w:before="709"`, under `w:pgMar w:top="1701"` (85.05pt) and `w:header="720"`: Word's
body top is 112.4, the distance + 35.45 + the two lines, where ours was the margin, 85.8. Its
footer is one empty paragraph `w:after="709"`: Word's body bottom is 750.3, where ours was
785.2. So every page carried 35pt more body than Word's, and the first page 61pt more - 83 pages
to Word's 88. The guard
is gone from `retainSpacingAtStaticContentEnd`. Two cases must still not reserve:
- a part the document does not have ([§7](#s7nohdr)): `HeaderFooterPolicy`'s invented part
  now carries a 0/0 paragraph rather than one taking the docDefaults' space-after, which is
  what the guard had been protecting (the 44-section document above);
- a paragraph emptied only because the extent pre-pass took its floating drawing out
  ([the next paragraph](#s7hfanchor)): `FOPAreaTreeHelper` drops its edge spacing there, as
  the guard did.

Measured over the three corpora: 4117 0.9613 -> 0.9655 and 86 pages (Word's 88), its body
top 112.5 and bottom 750.3; 1820 0.9883 -> 0.9942; 4957 one page more (64 to Word's 60), its
front matter now on Word's three pages; no other document and no probe moves.
`EmptyFooterPartTest`.

<a id="s7hfanchor"></a>**An anchored drawing in a header or footer does not make it
taller.** Word positions a floating object out of the flow and sizes the region on its
in-flow paragraphs; we laid the picture out in the flow and charged its height to the
region. Measured on a header whose one paragraph holds only a `wrapSquare` anchor, with
`w:pgMar w:top="1394"` (69.7pt) and `w:header="283"` (14.15pt): Word's body top is 69.7
where our `region-before extent="90.453pt"` put it at 104.6 - **+34.7pt on every line**,
and the tail spilled onto a second page holding nothing but the footer. A header holding
one `wrapTopAndBottom` picture 54.35pt tall came out as `extent="114.054pt"`, exactly
**+54.5pt**, and 3 Word pages became 4. The extent pre-pass therefore takes floating
drawings out of the header and footer paragraphs it measures
(`FOPAreaTreeHelper.dropFloatingDrawingsFromHeadersFooters`, on the pre-pass's own copy -
the real render still paints and positions the picture). Only a paragraph of the header or
footer *itself*, not one in a table it holds: a cell's height is the row's, and doing it
everywhere shortened letterhead tables Word does size around (measured: -0.043 and a page
on one document, -0.022 on another). `docx4j.convert.out.fo.headerExtent.ignoreFloatingObjects=false`
restores 17.0.5's behaviour.
**Since 17.3.1 the real render lays such a picture out as Word does, too** (CR-031 phase 5): in
a header or footer paragraph of its own whose only content is floating pictures (the paragraphs
the pre-pass empties), a picture that would have reserved its height - a top-and-bottom wrap, or
a square, tight or through wrap wider than 60% of the measure - is absolutely positioned in a
zero-height container at its offsets, as a picture that does not wrap is
(`WordLayoutFixups.anchorImage`), so it is drawn where it was and the text after it is laid out
as though it were not there. Measured on corpus document 17, a header of a 54pt
`wrapTopAndBottom` logo and then a paragraph of text: Word's text is at y=77.5, beside the logo,
where docx4j painted it at 131.9 below it (17 to line parity 1.0000; 12363 to Word's 15 pages of
16, +37 lines). It is what lets a renderer measuring the real header (below) agree with the
pre-pass, which never saw the picture.

<a id="s7hfspacebefore"></a>**The first paragraph of a header or footer keeps its
space-before.** `space-before.conditionality` defaults to `discard` at the start of a
reference area, the mirror of [§7's space-after rule](#s7hfspace), so FOP dropped it where
Word applies it. Measured on a header whose first block carries `w:before="66"` (3.3pt) and
whose baseline is 8.004pt, with `w:header="426"` (21.3pt): Word's first header baseline is
`21.3 + 3.3 + 8.004` = **32.6** exactly, where ours was 28.3 - **-4.3pt on all 16 pages**;
a second document, whose header style carries `w:before="153"` (7.65pt), has Word at 59.5
against our 50.9. It is pinned only where that first block actually paints something: in
the pre-pass a header whose only content is a floating drawing is measured empty (above),
and retaining the placeholder's space there put a document's spurious second page back.
59 static-contents in 25 documents of the three corpora carry it.

<a id="s7hfautobefore"></a>**But a header's first paragraph loses HTML auto spacing before
(17.3.9).** `w:beforeAutospacing` on the first paragraph of a header goes, as it does on the
document's first paragraph ([§3](#3-paragraph-spacing-at-the-edges)); a stated `w:before` stays, as above.
Measured on the round header-spacing (Word 365 for Windows and for Mac, 2026-12-13,
`word_page_probes.py`): a header of one Normal (Web) paragraph has its baseline at **46.58**,
where the Normal control's is (whs02 against whs01), and so has one whose first of two
paragraphs is Normal (Web) (whs04, whs06); the body under the two-paragraph headers is at 28.34
and 31.94 below the top margin. docx4j kept the 14pt: 60.67, and the body at 42.28 and 45.96.
The auto spacing *between* a header's paragraphs counts (whs04's second baseline at 75.38,
28.8 below its first; whs05, auto on the second only, 77.78), and so does the last
paragraph's auto space after, in the header's height. An empty Normal (Web) header paragraph
leaves the body where it was (whs03: 11.3). A footer's first paragraph is left alone: its
baseline is the same either way, the footer being set up from the page's foot (whs09: Word
789.36, ours 789.12, against the control's 792.96 and 792.80).
`WordLayoutFixups.retainSpacingAtStaticContentEnd`.

<a id="s7hfcontextual"></a>**`w:contextualSpacing` applies in headers and footers
(17.3.9).** Two paragraphs of one style with 10pt before and after, in a header: their
baselines are **17.04** apart with `w:contextualSpacing` (whs07: 56.66 and 73.70, the body at
28.58 below the margin) and 27.12 without (whs08: 56.66 and 83.78, the body at 38.66); the
first's space before and the last's space after stay. In a footer the same (whs11: 774.24
and 791.04; ours 773.83 and 790.80, Word's footer pitch being 16.80 to its header's 17.04).
Until 17.3.9 `applyContextualSpacing` read the body's flows, the columns' spans and the table
cells only, and whs07 was drawn as whs08 (83.64, the body 10pt low).

<a id="s7hfpageshape"></a>**From mode 15 a footer's wrapped shape placed on the page: three
passes, the body ending by the second and the footer's text set by the third (17.3.9).**
Word lays a header's or footer's lines round a shape it wraps (top and bottom, or square and
too wide for text beside it) as it does the body's: a line which meets the shape's band goes
below it. A footer is set up from its foot, so a line pushed down makes the footer taller,
which moves its top up, which changes which lines meet the band - and Word does not settle
that. With h(T) the height the footer's lines come to when laid down from a top T: T0 is the
body's foot by the margin, T1 = the footer's foot - h(T0), T2 = the footer's foot - h(T1).
**The body ends at T1** (at the band's top, where the band lies across that), and **the
footer's lines are where the pass from T2 puts them** - which can be above the body's foot,
over its last lines, or below the footer's own foot.

Measured on the round regionshape (`word_region_shape_probes.py`, Word for Mac and for Windows, 2026-12-14;
A4, the footer's foot at 806.5, the margin's at 769.9, 14.65pt lines, a rectangle 451pt
wide), the body's foot and the footer's baselines, Word / docx4j:

| probe | shape | body's foot | footer's line(s) |
|---|---|---|---|
| rf01 | square, 760 to the footer's foot | 755.3 / 755.3 | 751.92, above the shape / 751.87 |
| rf02 | the same, two footer paragraphs | 740.6 / 740.6 | 737.28, 751.92 / 737.22, 751.87 |
| rf03 | wrapped top and bottom | as rf01 | as rf01 |
| rf04 | not wrapped | 769.9 / 769.9 | 803.04 / 803.12 |
| rf05 | square, 780 to the footer's foot | below 761.3 / 755.3 | 817.68, below the shape / 817.77 |
| rf07 | square, 740 to 790 | 740.0 / 740.0 | 801.36 / 801.27 |
| rf08 | rf01 with 9pt above the shape | 751.0 / 751.0 | 817.68 / 817.77 |
| rf09 | square, 100pt wide | 769.9 / 769.9 | 803.04 / 803.12 |
| rf10 | square, 760 to the page's foot | above 741.3 / 719.9 | off the page / off the page |

(rf01: h(769.9) = 806.5 + 14.65 - 769.9 = 51.25, so T1 = 755.25; from there the line meets
the shape again, h = 65.9, T2 = 740.6, where it is clear: drawn from 740.6, over the body's
last 14.65pt. rf05: from T1 the line is clear, so T2 = 791.85, where it meets the shape and
goes below it.) A bench document, reduced in twelve variants, agrees: a group from 756.35 to
its footer's foot (828.95), the margin's foot 752.1, a 14.49pt line: the body to 737.6 (a
line at 731.28 set, one at 746.16 carried); two footer paragraphs, 723.1; the group 40pt
higher, its top, 716.35; not wrapped, removed, or 10pt lower, the margin's. The last fixes
what "meets" is: a line from 752.1 clears a shape from 766.35 by its text (13.43pt, the
font's single line) where its 14.49pt of line spacing would not. All twelve end their pages
where Word's do (699.12 / 691.68 / 729.60 / 701.04 for the document; docx4j had 746.16 /
740.16 / 725.52 / 667.20 on a page fewer, and has 699.12 / 691.44 / 729.60 / 700.80).

docx4j (`WordLayoutFixups.regionBandOnPage`) gives the footer the height which ends the body
there and sets each of its paragraphs at its place in a positioned container, a line to a
paragraph; only where the renderer measures the regions' extents. **A header's** shape
placed on the page is as one placed against its paragraph at that height
(`regionBand`), the header's lines below it and the body below them: rh01 to rh06, header
line and first body baseline, Word 76.56 and 116.40 (a shape from 35.4 to 65.4; top and
bottom the same), 46.56 and 108.24 (not wrapped), 81.36 and 120.96 (20 to 70), 46.56 and
126.24 (55 to 90, below the header's line: the body below the shape), 76.56 / 91.44 and
131.04 (two paragraphs); docx4j within 0.12 of each. Not: a shape wholly above the body's
foot (rf06: an obstacle in the body, [below](#s7hfobstacle)), one placed against the margin,
below mode 15 (the body's edge alone moves,
above), and Apache FOP's extent pre-pass, which leaves such a drawing out. Word for Windows (the C2255)
sets and carries every step of the sixteen probes as Word for Mac does. `RegionWrappedShapesFoTest`.

<a id="s7hfobstacle"></a>**A header's or footer's wrapped shape in the body's area is an
obstacle to the body's lines, on every page (17.3.9: written for a renderer which does not
exist yet).** Word lays the body's lines round it exactly as round the same shape anchored
in the body and placed at the same spot: a line whose box meets its band (the shape grown by
its distances above and below) is set at the band's foot, or beside it where it is wrapped
square, tight or through and leaves room; the region's own text is as without it. It holds
for a shape placed on the page, against its paragraph or against the margin, wrapped top and
bottom, square, tight or through, in modes 12, 14 and 15; not wrapped, the lines run under
it.

Measured (A4, margins 72, header and footer at 35.4, Aptos 12 single: 14.65pt lines, a
baseline 11.28 below its line's top). Round regionshape's rf06, **Word for Mac and Word for
Windows alike**: a footer's shape from 720 to 750, the column's width, square; on each page
a body line whose foot is at 720.0 is set (baseline 716.64) and one whose foot is at 720.4
is at the shape's foot (761.28, its top at 750.0); the footer's line at 803.04, as without
the shape. Round regionobst (`word_region_obstacle_probes.py`, **Word for Mac alone**,
2026-12-14; staged for Windows, not run), a shape from 400 to 450, the body's baselines:

| probe | shape | body's lines | docx4j at 7acd34e4f |
|---|---|---|---|
| ro05 | a footer's, not wrapped | 386.64, 401.28 .. under it | the same (386.55, 401.19) |
| ro01, 02, 04 | a footer's: square 451.3 wide; top and bottom; top and bottom 100 wide | 386.64, then 461.28 | under it, as ro05 |
| ro08 | ro01, 9pt above and below | 386.64, then 470.40 | under it |
| ro03, 06, 07 | a footer's: square, tight, through, 100 wide at the left | 401.28 to 459.84 from x 181.0, 474.48 from 72 | under it |
| ro16 | a footer's, square, 100 wide at x 250 | 401.28 to 459.84 in two segments, to 241 and from 359.0 | under it |
| ro09, 10, 19 | ro01's, ro03's, ro16's shape anchored in the body | as ro01, ro03, ro16 to 0.01 | as Word: 386.55 / 461.27; x 181.00; 359.00 |
| ro11, 12, 20 | a header's: square wide, square narrow, top and bottom narrow | as ro01, ro03, ro01 | ro11: the whole body below the shape, from 461.27 on every page, three pages for two |
| ro13 | a footer's, 391.85 above its paragraph | band 400 to 450: 388.80, then 461.28 | under it |
| ro14 | a header's, 364.6 below its paragraph | as ro01 | as ro11 |
| ro15 | a footer's, 328 below the top margin | as ro01 | under it |
| ro17 | ro01 in mode 14 | as ro01 | under it |
| ro18 | a footer's, square, 100 wide, 750 to 790 | lines to 738.24; the next, which would be beside it, carried | 752.75 set, under it |

A footer's narrow square shape which reaches into the footer (rf09, 760 to the footer's
foot; both Words) has the body's last lines beside it, from x 181.0, down to the margin's
foot. ro18's last paragraph is three lines at full width and four beside the shape: Word
sets two and carries the rest, which is one full line on the next page, so the break was
decided on the narrowed lines.

docx4j cannot do this alone: an obstacle belongs to the page its anchor lands on, and a
region's shape is on every page, which only the renderer knows. So
`WordLayoutFixups.regionObstacle` writes the shape positioned where it was, taking no room
in its region, with `fox:wrap`, its sides and its distances, as a page-anchored shape in the
body carries them - only for a renderer reporting the capability `region-shape-obstacles`
(the fork's CR-048 "design B"; in no fork drop yet), and only where
`docx4j.convert.out.fo.wrapPageAnchored` is not false. Which shapes: a header's whose band
begins at or below the body's top (the margin's, or the header's text's foot where lower), a
footer's whose band ends at or above the body's foot, and a square one narrow enough for
text beside it lying across that edge. A wide band across the edge moves the edge, as above.
Until a renderer has it, docx4j's output is as before: a footer's such shape is drawn over
the body's lines, and from mode 15 a header's below its lines still has its band reserved in
the header, which puts the whole body below it (ro11, ro14). Not: a shape in a table cell; a
region holding a table. Not measured: Windows for regionobst; a header's shape across the
body's foot and a footer's across its top; a multi-column section.
`RegionWrappedShapesFoTest`.

<a id="s7hftblstyle"></a>**A table in a header or footer takes its table style's `w:pPr`
and `w:rPr`,** as one in the body does. ECMA-376 puts the table style's paragraph and run
properties above `docDefaults` and below the paragraph style, which is what
`ParagraphStylesInTableFix` (the `pp.common.tbl-p-style-fix` preprocessing step) builds a
synthetic style for - but it only ever walked the main document part.

Since 17.3.1 (CR-030) the resolver composes the table level, and the FO visitor resolves a
header's table paragraphs in context with no preprocess ([§6.10](#610-table-styles-conditional-formatting-wtblstylepr)).
Two settings govern the table level. **`w:compatSetting overrideTableStyleFontSizeAndJustification`**
(which Word 2010 and later write on every save, 293 documents of the three corpora) decides,
below compatibility mode 15 only, whether the default paragraph style's size and `w:jc`
override the table style's (§6.10). `PropertyResolver.appliesTableStyleSizeJcException`
reads it, and `PStyle11PtInTableOverrideFalseTest` / `PStyle12PtInTableGridOverride*Test`
measure it.
**`w:compat/w:useWord2002TableStyleRules`** ("Emulate Word 2002 Table Style Rules") would
switch the whole step off - Word 2002 did not put a table style's `w:pPr` and `w:rPr` above
`docDefaults` at all - and reading it was measured and rejected in 17.1.0. Three mode-11
corpus documents carry a Word-2003 compat block, one without the flag and two with it, and
Word 365's own PDFs of all three apply the table style's properties: skipping this step for
them cost 0.951 -> 0.105 (with eleven of fifty pages), 0.948 -> 0.248 and 0.930 -> 0.842 of
Word's lines ([settings §4(e)](word-layout-settings.md)). The `compat-tables` probe pair
carries the shape for a golden. Measured on a
document whose header table uses `TableGridLight`
(`<w:pPr><w:spacing w:after="0" w:line="240" w:lineRule="auto"/></w:pPr>`) and whose
paragraphs have no `w:pStyle`: Word's four baselines in the row-spanning cell are 104.2 /
116.9 / 129.4 / 142.1 - a pitch of **12.7pt**, the line box alone - where ours were 147.0 /
167.7 / 188.3 / 208.9, a pitch of 20.7 = 12.649 + 8, because `docDefaults`' `w:after="200"`
survived on all 16 header paragraphs. That is 128pt of drift and a
`region-before extent="341.265pt"`, now 215.0. 152 documents of the three corpora use a
table style which carries a `w:pPr/w:spacing`.

<a id="s7extfail"></a>**If the pre-pass fails, the extents fall back to nothing**, not to
the half-page values it starts from. `LayoutMasterSetBuilder` seeds each region with half
the page height and replaces it from the area tree; when the pre-pass threw, the seed
survived and the body became a strip a couple of lines high. Measured: one document renders
**35 pages for Word's 3**, its FO saying `<region-before extent="396.0pt"/>` and
`<region-after extent="396.0pt"/>` on a 792pt page with no header or footer part at all, so
each page held two or three lines at y=366.7. The cause was its
`styles.xml/docDefaults/rPrDefault/rPr` carrying `<w:vanish/>` - every run in the document,
the pre-pass's own filler paragraphs included, is hidden text - which produced an empty
`<fo:flow/>`, invalid FO. Both halves are fixed: the filler runs override `w:vanish`, and an
`fo:flow` or `fo:static-content` with nothing in it gets one empty `fo:block`, as an empty
`fo:table-cell` already did.

<a id="s7negmar"></a>**A negative `w:pgMar/@w:top`** means "the body starts |top| from the
page edge whatever the header does": Word lets the header overlap the text rather than
pushing it down. Measured on a document with `w:top="-312"` (-15.6pt) and `w:header="709"`:
Word's body top is 15.55pt where `max(top, header + header height)` put docx4j's at 49.25 -
**+33.7pt** on the table header, on page 2 and on each of six pictures (Word
82.1/117.1/155.8/195.0/259.9/305.0, docx4j 115.8/150.8/189.8/229.3/294.5/346.6), and 8 Word
pages came out as 14. A second document, `w:top="-993"` (-49.65pt), was **+97.5pt**
throughout and 16 Word pages came out as 21; both are page-exact now. `w:bottom` is the
mirror of it.

<a id="s7pagefield"></a>**`PAGE` in a header or footer must be live.** Word commonly writes
the field's `w:fldChar begin`, `w:instrText` and `w:fldChar separate` in **one run** - and
inside a `w:sdt` when it comes from the "Page Numbers (Bottom of Page)" building block.
`FieldsCombiner` looked at one `w:fldChar` per run, so it saw the BEGIN and never the
SEPARATE, the field was never combined into a `w:fldSimple`, and its runs were emitted as
the *cached result*: the FO held no `fo:page-number` at all. Measured: a 76-page document
printed "Página 73 de 76" on all 76 pages where Word prints 2 ... 76, and a 23-page one
printed "1" on all 23 - one wrong line on every page. Such a run is now split into one run
per item (which renders identically) before the combiner sees it. 52 documents of the three
corpora have a header or footer `PAGE` field and no `fo:page-number`.

A `NUMPAGES` in any section but the last becomes an `fo:page-number-citation-last` naming a
**later** page-sequence, which FOP cannot resolve while it lays that section out, so it
painted nothing: Word's header `"2 di 78"` (`x=479.5..506.9`) against our `"2 di"`
(486.1..499.9). Such a document now takes the 2-pass path, which resolves the count from
the area tree first, as it already did for `SECTIONPAGES`. 17 documents of the three
corpora.

**Where the body ends** is the mirror of it: the bottom margin, pulled up only where the
footer reaches further, i.e. `max(bottom margin, footer distance + footer height)`. Where
the section has **no footer part** there is nothing to reserve and the footer distance
alone must not shorten the body. Measured on a document whose 44 `w:sectPr` all say
`w:pgMar w:bottom="0" w:footer="720"` and which has no `footerReference` (nor any
`headerReference`): Word's body runs to the foot of the A4 page, 841.9pt, and puts each
section's last line - a hand-made "Pagina N Van 22" - at y=827.3 to 828.2, while docx4j
reserved the 36pt footer distance and ended the body at 805.9. Twenty-one of the 22
sections spilled that one line onto a page of its own for that reason alone: Word's 24
pages came out as 44, and are 26 now.

**A complex field with no `w:fldChar w:fldCharType="separate"` has no result**
(ECMA-376 17.16.18: the result is what lies between the separate and the end), so Word
paints nothing for it - everything from the begin to the end is field instruction. For an
`IF` field that is how Word writes a conditional block of a footer,
`IF { PAGE } = { NUMPAGES } "…" ""`, with the true branch - which may be a whole table -
sitting in `w:instrText`. We kept the structure, so the operands' own `PAGE` and
`NUMPAGES` fields (which *do* have a separate, so FieldsCombiner turns them into live
fields) were painted, and the true branch's table reserved its height. Measured against
Word 365 on an 8-page document whose footer is exactly that: Word's footer is the page
number alone ("1/8" at y=811.2) and ours had a stray "19" at y=724.4 and a
`region-after extent="112.251pt"` against Word's ~47 - 65pt of body lost on every page,
which is the 6 missing lines and the 9th page (9 pages -> Word's 8).

The whole span therefore goes, paragraph marks apart. Restricted to `IF` deliberately:
measured over the 435 corpus documents, a field with no separate is most often `PAGE`
(24 occurrences in 21 documents), `FORMCHECKBOX`, `MERGEFIELD` or `XE` - all of which we
do render and Word renders too once it updates the field on print. Only `IF` carries its
branches in the instruction, so only `IF` loses content by being kept (10 occurrences in
3 documents). Property `docx4j.convert.out.fields.dropResultlessIf`.

<a id="s7formfield"></a>**A legacy form field paints what its `w:ffData` says, not its field
result.** `FORMDROPDOWN`, `FORMTEXT` and `FORMCHECKBOX` keep their state in the `w:ffData`
of their `w:fldChar w:fldCharType="begin"`, which neither FO pathway nor HTML read at all;
both emit nothing for a `w:fldChar`, so a drop-down came out as the empty `fo:inline` of
its bookmark. Measured against Word 365 on a document whose drop-down offers four
honorifics with no `w:result`, and whose `separate` is immediately followed by its `end`:
Word paints the first of them, so its line runs 297.7..413.6 where ours began at 302.7
and ended at 378.3 - the whole entry, 35.3pt of it, missing. The
selected entry is `w:ddList/w:result` as a zero-based index into the `w:listEntry` list,
0 where there is none (ECMA-376 17.16.20); a `FORMTEXT` with nothing typed into it paints
its `w:textInput/w:default`, and one with a result keeps the result, which is what the
user typed. A `FieldsCombiner` step writes the value out as the field's result run, ahead
of the pass which combines complex fields to `w:fldSimple`, and synthesises a `separate`
where the field has none (17.16.18 puts the result between the separate and the end).
Property `docx4j.convert.out.fields.formFieldResults`; HTML gains it too. Over the three
corpora there are 4 such drop-downs in 2 documents, and no `FORMTEXT` whose default is
unused - 61 of the 288 carry one and every one of those already has a result.

<a id="s7formcheckbox"></a>*A checkbox is drawn, not written.* Word does not draw one with a glyph: every
`FORMCHECKBOX` in its PDF is a **stroked square path** and the text layer has nothing where it sits, so writing a
`☐` or `☒` would put a character on the line that Word's line does not have. Measured on probe
`formcheckbox-metrics` (Arial and Times New Roman alike, modes 12 and 15 alike, 7 to 36pt), at a size *s*, the field's
first run's or its `w:size`: the side is 1.15*s* - 2.45, the 0.72pt line drawn on those edges, 0.98 from the line's
position; what follows starts 2.4 past the side; the foot is 0.219*s* - 1.42 below the baseline. Each is within 0.25pt,
Word's values falling on a grid of 0.24pt. `w:checked`, else `w:default`, adds both diagonals, a 0.48pt line running
0.24 past the far corner. The stroke takes the run's colour. A box the size of its run lifts neither its line nor a
table row, and the field's runs do not count towards the line. `FormCheckBoxes` turns the field into a `w:fldSimple`
carrying those values and `FldSimpleWriter` draws it as an inline SVG; a tab after it is laid out from where it ends
(`WordLayoutFixups.tabsAfterCheckBoxes`) but it is no text, so a tab after it is still a leading tab. An exact size above
the run lifts Word's line as a glyph of that size would; docx4j's rises less. HTML output draws nothing.

*The condition is not evaluated, and does not need to be.* The branch Word chooses on all
but the last page of these documents is the empty one, and neither branch could be
painted conditionally anyway: FOP resolves `fo:page-number` at layout time, long after
the FO is written, so an `IF` whose operand is `PAGE` cannot be decided per page (§10).

<a id="s7pgnumfmt"></a>**`w:pgNumType/@w:fmt` is the section's page number format**, and
becomes `format=` on the `fo:page-sequence` - which it never did where the section's `PAGE`
fields carried a `\*` switch that names no number format. The switch collector recorded the
empty value of a bare `PAGE`, and the `MERGEFORMAT` of `PAGE \* MERGEFORMAT`, and either,
being non-null, masked the section's own format. Measured against Word 365 on a document
declaring `<w:pgNumType w:fmt="upperRoman"/>` whose two footers hold exactly those two
fields: Word's footer prints `I`, `II`, ... on all 25 pages where ours printed `1`, `2`, ...
- essentially that document's whole parity loss. `MERGEFORMAT` and `CHARFORMAT` say what to
do with the field's *character* formatting when it is updated and name no number format, so
neither overrides `w:pgNumType/@w:fmt`; a switch which does name one still wins. The
`lowerRoman` / `upperRoman` / `lowerLetter` / `upperLetter` / Thai / Devanagari / full-width
/ leading-zero mappings were already in `FormattingSwitchHelper`, and the same format is
what the two-pass `NUMPAGES` literal and the glyph-selection sample use.
**9 documents of the three corpora.**

**A `DOCPROPERTY` keeps the result the document cached.** Word does not re-evaluate one when
it opens or prints a document - only an explicit update changes it - so where the property
and the cached result have diverged, the cached text is what a reader of Word's own PDF
sees. Measured on a document whose `docProps/custom.xml` says `invoice_nr=1018` and
`mwst-nr=CHE-258.324.254` while `document.xml` caches `10518` and `CHE-XXX.xxx.xxx.xxx`:
Word prints the cached text on all three of the lines involved, and printing the evaluated
one was that document's whole parity loss. Property
`docx4j.convert.out.fields.docPropertyCachedResult`; a field with no cached result at all is
still evaluated. **8 documents of the three corpora.**

<a id="s7storedfields"></a>**Which fields Word evaluates without a field update - all of the
ones docx4j evaluates.** Measured by cutting the three corpora through Word twice, with and
without the field update, and reading the re-saved files: `PAGE`, `NUMPAGES` and
`SECTIONPAGES` are painted from Word's pagination either way (a 14-page document whose header
field stores one number prints "Page 1" to "Page 14" with the update off); so is `PAGEREF`,
every entry of a table of contents (a TOC whose 17 entries all store "3" prints 3, 4, 4, 4, 5,
5, ...; one storing 3 3 3 4 5 5 7 9 10 prints 5 5 5 6 7 7 9 11 12; the update-on cut paints
the same numbers); `PRINTDATE` is painted from the clock either way (a footer storing
`00. XXX. 0000` prints the day's date); and `DATE` and `TIME` are rewritten whenever Word
opens the document (the re-saved files carry the day's date in body and footer alike, update
or no update). So the fields docx4j evaluates are exactly the fields Word evaluates at print,
and the "field floor" of a comparison against a no-update golden is not a floor: a TOC page
number we get wrong is a page we broke in a different place, which is layout. Painting a
`PAGEREF` stored instead was measured, and it is a bet on the file's staleness, not a rule: the
TOC probe 0.98 -> 0.93 (its stored numbers are placeholders), two documents of corpus 3 storing
one number for every entry 0.98 -> 0.90 and 0.98 -> 0.91, and two documents of corpus 1 whose
stored numbers happened to be fresh *up* by 0.05 and 0.09 - because on those our pagination
drifts from Word's and the stale-looking number was the right one. Mean parity 0.8913 -> 0.8920,
0.8721 -> 0.8713, 0.9034 -> 0.9029 over the three corpora, which is the layout drift the TOC
line was measuring, moved from one place to another. The one thing worth a switch is the date, since what a
file stores is the day Word last touched it and what a Word PDF paints is the day of the cut,
so docx4j's clock matches neither on any other day: property
`docx4j.convert.out.fields.dateCachedResult` (default `false`, the clock, as always) paints a
`DATE` or `TIME` as the file stores it, which is the reference's date when the reference was
cut from that file, and which makes a conversion reproducible. A field with no stored result
at all is still evaluated. One thing no switch can reach, for the record: a `FILENAME` in a
footer, which Word paints as the name of the temporary file it converted (a different one on
every cut, 8 documents). A `STYLEREF` in a header or footer, which Word evaluates per page,
is evaluated per page too since 17.2.0 (below); one in the body is painted stored.

<a id="s7styleref"></a>**`STYLEREF` in a running header or footer is evaluated page by
page.** Word paints the text of the first paragraph of the named style on the page, or of
the nearest one before it where the page has none (the last on the page with `\l`; the
paragraph's number with `\n`, `\r` or `\w`); docx4j painted the stored result - whatever
page the author last saved on - on every page. XSL-FO has exactly this: an `fo:marker` on
each paragraph of the style and an `fo:retrieve-marker` in the static content, whose
`retrieve-position="first-starting-within-page"` takes the page's first marker and, where
the page has none, the last one before it, `retrieve-boundary="document"` letting that reach
back across page-sequences - probed with FOP 2.11: a page with no heading, and a second
page-sequence, both retrieve the heading before them. The marker's text inherits its
formatting from the retrieve point, so the field's own run formatting applies, as
`\* MERGEFORMAT` intends. The style is named as Word writes it - the name, with its aliases
(`"Heading 1,h1,Level 1 Topic Heading"`), quoted or not, or an outline level (`STYLEREF 1`
is "heading 1") - and matched case-insensitively against the styles' names, aliases and ids;
a name no paragraph style has leaves the stored result alone. Measured on the 179-page
document of [§7](#s7startspage), whose running header carries `STYLEREF "Unnumbered
Heading"` and `STYLEREF "Heading 1"`: the stored "Introduction" was painted on some 167
pages where Word shows the chapter the page is in. Five corpus documents carry the shape.
`FldSimpleWriter` writes the retrieve-marker; `StyleRefMarkers.apply` puts the markers on the
flow's blocks of that style (never in static content, which XSL-FO forbids, nor in a
footnote, which Word does not search - a text box or a floating table on the page counts,
as it does for Word: a cover title in a table cell's text box is what one document's running
header shows on every later page; a heading's own footnote is left out of its text), reading the
paragraph-style hint, so it is one of the `WordLayoutFixups` and needs them on; and the
header/footer extent pre-pass, whose body is filler, measures the stored result instead, so
that a header line holding only the field still measures as a line. The space in front of
the field survives as it does in front of a page number (a zero-width space after it, below):
"Extarct Tool - HLD 1.1" had come out "HLD1.1". Not done: `\p` ("above"/"below"), `\t`
(suppress non-delimiter characters), and the formatting switches other than `MERGEFORMAT`.
<a id="s7pagemasters"></a>**A page takes the vertical margins of the section owning its first line (17.3.1,
CR-031 D1).** docx4j merges a run of continuous sections into one page-sequence, whose page
master carried the first part's top and bottom margins and header and footer distances on every
page. Word gives each page those of the section that owns its first line, and a section starting
mid-page changes nothing until the next page: measured on the `continuous-margins-vertical`
probes (S1 72/72pt and 36/36pt distances, S2 144/36 and 18/18, S3 back to 72/72, in modes 14
and 15 alike: page 2, where S2 starts, is S1's; page 3 has S2's header at y=18 and its first
line at 152.5; page 5, where S3 starts, is still S2's), on `continuous-margins-at-top` (a section
starting at a page top owns that page) and on `section-continuous-geometry`. XSL-FO chooses a
page master by position, parity and blankness only, so the docx4j FO renderer chooses it by
content instead (fork CR-017, `fox:page-sequence-master-reference`). `ConversionSectionWrapperFactory`
tags each merged part at which the vertical margins change (`XSLT_Part`); `LayoutMasterSetBuilder`
writes a page-sequence-master per distinct set (`s<n>-p<m>`), the page-sequence's own masters
with that part's vertical margins, the same width, columns and region names, and no first-page
alternative; `FOPAreaTreeHelper` gives them the extents measured for the page-sequence's own
masters, the static content being the same; `WordLayoutFixups.pageMastersByContent` puts the
attribute on the part's first in-flow block-level FO. **Each part's own headers and footers**
(CR-031 phase 3): a part whose own - its own `w:headerReference`s, the rest inherited from the part
before, as Word inherits - are not the page-sequence's gets masters with region names of its own
(`-p<m>`) and its own static content, and a first-page master where its own `w:titlePg` makes one,
which the renderer uses only on a page the part's first line opens; the extent pre-pass gives each
continuous section a page so that these masters are measured. **A continuous restart** (fork
CR-017.2): the restarting part's marker carries `fox:page-number-restart` - the page it starts on
prints its owner's number, its count beginning there - and, with `w:evenAndOddHeaders`,
`fox:page-number-restart-parity="keep"`, since Word keeps every folio's parity the physical page's
in such a document and so moves the count to the next page where the start number's parity is not
the start page's (probes P3, P6, P7: 1, 2, 2, 3 without odd and even headers; 1, 2, 1, 2, 3 and 1,
2, 3, 4, 5 with them). The merged page-sequence's own `initial-page-number` is then its first
part's restart only. Gated by
`docx4j.convert.out.fo.wordLayout.pageMasterByContent`; on Apache FOP, or a docx4j FO renderer
without the capability, nothing changes.

<a id="s7conthf"></a>**A page's headers and footers are those of the section it begins
in.** A continuous section beginning mid-page therefore shows the previous section's,
whatever `w:headerReference`/`w:footerReference` it declares itself - honouring those
unconditionally was measured and cost six corpus documents up to 0.20 of line parity, every
one a section beginning mid-page or an empty tail - and docx4j's one page-sequence per run
of merged sections keeps inheriting there. But a continuous section which begins a page of
its own ([above](#s7startspage)) shows its own: measured on the 179-page document, whose
body section is continuous, breaks the page and declares its own running header, Word
paints it on every body page, where docx4j painted the front matter's on all 170 of them
(`HeaderFooterPolicy`, told so by the section factory). So does one after a continuous break
which changes the page size ([§7](#s7pgsz)), since 17.3.1: the `section-break-paragraph-foot`
probe's case B is a continuous section on A4 landscape after an A4 portrait one, each with its
own default header, and Word's landscape page carries the landscape section's, where docx4j's
carried the portrait one's. CR-031's probes read the rule whole: a page takes its header and
footer text, its header and footer distances and its top and bottom margins from the section
which owns its first line - and its first-page header only where that section's first line opens
the page (a continuous section starting mid-page never prints its own). Within a merged run of
continuous sections docx4j does so where the FO renderer chooses page masters by content
([§7](#s7pagemasters), 17.3.1); elsewhere the run keeps its first section's.


**A `DATE`, `TIME` or `PRINTDATE` field is formatted in the document's own language**
(`w:docDefaults/w:rPrDefault/w:rPr/w:lang`), not in the platform default. Measured on two
Turkish documents whose `DATE` carries `\@ "d MMMM yyyy"`: Word prints `6 Eylül 2026`
(270.1..325.1) where ours printed `7 September 2026` (256.5..338.8). An abbreviated month
name (`MMM`) loses the trailing period CLDR gives it in several languages, since the format
string is where Word's punctuation comes from - a German `dd". "MMM". "yyyy` came out
`07. Sep.. 2026` otherwise. Word's own abbreviations are not always CLDR's (Word's German
September is `Sep`, CLDR's `Sept`), which is a residual.

**`w:pgNumType/@w:start` and the odd/even page masters.** XSL 1.1 §6.4.5 makes
`initial-page-number` a positive integer and FOP clamps anything smaller, so a section
whose `sectPr` says `<w:pgNumType w:start="0"/>` - Word's usual way of writing a cover
page that is "page 0" so the first numbered page is 1 - lays out as folio 1 where Word
calls it page 0, and every `odd-or-even` alternative after it selects the wrong master.
The alternatives are therefore built with ODD and EVEN swapped from such a section on
(and the swap carries into the sections that follow, since their numbering continues).
Measured against Word 365 on a document with `w:evenAndOddHeaders`, an even header of no
`w:jc` and a right-aligned default one: Word's page 2 header is right-aligned at
x=430.3..524.7 and ours was the even one at 70.9..162.9, page 3 the mirror image; it is
now 432.4..524.4. Property `docx4j.convert.out.fo.pgNumType.oddEvenParityFix`.

*The printed number cannot be repaired the same way*: `fo:page-number` is formatted by
FOP from the folio it clamped, and nothing in XSL-FO offsets it, so a `PAGE` field in
such a section still prints one too high (§10). The two-pass literal that carries
`NUMPAGES` is one value for a whole section, and `PAGE` differs on every page of it.

<a id="s7pagezero"></a>**On the docx4j FO renderer, page 0 is page 0 (17.3.1).** The fork
honours `initial-page-number="0"` where the user agent allows it (capability
`page-number-zero`, fork CR-012; it also writes page 0's PDF label, which crashed FOP).
`FORendererApacheFOP` turns that on for both passes, and with it the parity swap above is
not made, since the folio is Word's number. Measured on the six corpus documents that start
at 0: 13347 0.8981 -> 0.9444, 6083 0.9207 -> 0.9627, 4899 0.8983 -> 0.9267 (71 lines, its
TOC and footers), 6251 0.9740 -> 0.9760; 278 and 2189 do not move, nor does anything else in
the three corpora or the probes. On Apache FOP, or a renderer without the hook, the swap
and the one-high number stand. All six start their first section at 0; what Word does with
0 on a later section is unmeasured.

<a id="s7parity"></a>**A restarted folio takes its section's parity, and costs a blank page only
with different odd and even headers** (17.3.1). Measured on `page-number-restart-parity` and
its `-eo` twin: eight one-page sections, nextPage restarting at 7, 7 and 8, oddPage at 3 and
4, evenPage at 5 and 6.
* An oddPage section restarting at an even number, or an evenPage one at an odd, starts on
  the next number of its parity: 4 prints 5 and 5 prints 6, in both.
* Without `w:evenAndOddHeaders` Word inserts **no** blank page for a restart, whatever the
  break type: 8 pages, folios 1 7 7 8 3 5 6 6. docx4j forced a blank page around a
  restarting oddPage or evenPage section, 10 pages, and on corpus document 8695 (two oddPage
  sections restarting at 3) a page 2 Word does not have.
* With it Word inserts one wherever a restarted folio would repeat the parity of the page
  before it - 7 after 1, 7 after 7, 5 after 3, 6 after 6 - 12 pages, which is XSL-FO's
  `force-page-count="auto"` against the next sequence's `initial-page-number`, and docx4j
  does so for all three break types. For a **nextPage** one it is behind
  `docx4j.convert.out.fo.wordLayout.restartParityBlankPage`, **on by default since 17.3.1**
  (CR-031 phase 1): FOP decides the parity from its own folios, which follow Word's only
  where docx4j paginates the sections as Word does. Corpus document 9539 - the one corpus
  document with evenAndOddHeaders and restarts, three nextPage sections restarting at 7 -
  went from a page short of Word to two over with it on alone, because docx4j also gave its
  first sequence a page Word does not: the empty second half of a split page-break
  paragraph ending the sequence ([§3.3](#s33sect), now removed). With both it has
  Word's 22 pages. The probe is at Word's 12 pages (10 with the property off).
* Where the numbering **continues**, an oddPage or evenPage section's blank page is as
  before (`end-on-even` / `end-on-odd`), in either kind of document: `page-blank` (no
  evenAndOddHeaders) has Word's blank page 5 for a second evenPage section after folio 4.

`XsltFOFunctions.getForcePageCount` and `initialPageNumber`, both pathways.

**`w:settings/w:mirrorMargins`.** Word calls `w:pgMar/@w:left` the *inside* margin and
`@w:right` the *outside* one, so on an even (left-hand) page they swap - and so does the
binding edge `@w:gutter` widens. Every page master that is not already chosen by page
parity therefore gains a mirrored twin for the even pages. The twin is a copy of the
finished master, taken *after* the extent pre-pass so that it carries the measured header
and footer extents, and it keeps the same region names, so one `fo:static-content` serves
both. (Built before the pre-pass it would have no measurement of its own: the pre-pass
renders one page per section, so a master only an even page uses is never exercised and
keeps the dummy half-page extent - measured, three corpus documents came out as an export
exception when the twin was made by a JAXB round-trip copy, which the XSL-FO model's
non-root page masters do not survive either.) Measured against Word 365 on a 42-page
document whose three `sectPr` all say `w:left="2268" w:right="1418"`: Word's even pages
start at x=70.8 and ours at 113.4 - 42.6pt out on half the document; they are at 70.9
now. 4 documents of the three corpora. Property
`docx4j.convert.out.fo.mirrorMargins`.

**A space in front of a page number.** FOP treats the end of an `fo:inline` as a place
where a trailing space can be collapsed away, so `<w:t xml:space="preserve">Seite </w:t>`
followed by a `PAGE` field lost its space: Word's "Seite ii" runs 526.1..547.6 = 21.5pt
and ours read "Seiteii" at 527.6..547.4 = 19.8, exactly the 1.81pt an 8pt Carlito space
is. A zero-width space after it - the workaround FldSimpleWriter already uses at the
other end of an `fo:page-number-citation-last` - keeps it. A no-break space keeps it too
and measures the same, but it *is* the text: a footer that already had its space came out
as `"Page\u00a01 / 3"`, which is not what Word wrote (0.82 -> 0.77 on that document
before the zero-width space replaced it).

---

## 8. Footnotes

- **Notes are found by `w:id`, not by position.** Word numbers its separator `w:id="-1"`
  and its continuation separator `w:id="0"`, so the note with `w:id` 1 sits at position 2:
  fetching by position rendered the note *before* the one the reference pointed at.
- **Layout as Word's**: the note's paragraphs go directly in the footnote body, with the
  number (`w:footnoteRef`) inline in the first of them - not a list-block with an 18pt
  hanging indent and 6pt after each note.
- **The separator** is Word's 2in 0.6pt rule, vertically centred in a line of the separator
  note's own font, not a full-width 0.5pt leader.
- **Note numbers take their formatting from their runs alone**: Word's FootnoteReference /
  EndnoteReference styles are what make them superscripts, so raising and shrinking them
  unconditionally double-applied it. The endnote loop skips separators by type as well as
  by id.
- **Endnotes print only where there are some, once, at the end** (17.3.1,
  `XsltFOFunctions.endnotesHere`, both pathways). Word prints nothing for an endnotes part
  holding only its separators, continuation separator or continuation notice, and by default
  (`w:endnotePr/w:pos` docEnd) prints the notes once, after the document's last paragraph;
  only `sectEnd` puts them at each section's end. docx4j wrote its "Endnotes" heading wherever
  an endnotes part existed, and at the end of every section: 10 documents of the four corpora
  printed a heading Word does not (6251 at the end of each of its two sections, its front
  matter's last page then too full for the break paragraph after it), and 8695, with two
  endnotes and six sections, printed it twice. Gates b129/b131: 6625 3 to 2 pages and 11657
  221 to 222 (+248 lines), both Word's, nothing else moving.
- **A note's formatting is its own** (17.3.1, CR-030 D10). Word lays a note out the same
  whatever the paragraph it is referenced from looks like: probe `tables-footnote-in-cell`
  has notes referenced from a bold italic cell, an italic cell and a plain paragraph, and
  Word sets all three upright and regular. docx4j writes the `fo:footnote-body` where the
  note is referenced, inside the referencing paragraph's `fo:block` and run's `fo:inline`.
  XSL-FO inheritance therefore carried into the note every inheritable property those
  stated and the note's own blocks left unstated, which made the notes bold italic and
  italic. The body now resets those properties to their initial values: weight, style,
  colour, decoration, letter and word spacing, alignment, indents, hyphenation, visibility,
  keeps, and white-space and linefeed treatment. It leaves alone the ones every block
  states, and `line-height-shift-adjustment`, which `fo:root` sets for the whole document.
  Scored: eight corpus documents improve and none regresses; `14_pl-PL_sdt_num_tbl_1587`
  goes 0.8863 -> 0.9691.
- **A note cited from a list item is printed** (17.3.1). A list item whose lines are spaced
  over single has leading to drop at the foot of a page (§2.3), and
  `WordListItemLayoutManager` takes it out of the item's last Knuth box. That box is FOP's
  `KnuthBlockBox`, which carries the notes cited on its lines to the page breaker, and the
  plain box put in its place lost them, bodies and all: corpus document 2451, whose list
  items are at 1.5 lines, lacked the five notes cited from them, 7396 three of three, 4899
  one. The shortened box is now a `KnuthBlockBox` with the same notes.

Measured: `footnotes` at 98% line parity; on `page-header-footnotes`, headers, footers,
footnote lines and the separator rule all within 0.5pt of Word's. The one remaining miss on
that probe is the space-after rule of [§3.10](#s310).

---

## 9. Pictures and text boxes

### 9.1 Anchored pictures

A `wp:anchor` picture is placed from its own geometry rather than rendered inline at the
end of its paragraph:

| `wp:wrap` | Rendered as |
| --- | --- |
| square, tight, through | an `fo:float` at the nearer edge, padded so the picture sits where Word puts it (text on the other side only); see [where no float is possible, and where none is wanted](#s91nofloat) |
| topAndBottom | a block-container as tall as the picture, at the paragraph's top |
| none (behind or in front of text) | an absolutely positioned block-container that takes no space |
| position relative to page or margins | fixed on the page, no wrapping |
| any wrap, with `@behindDoc="1"` | positioned and taking no space: the wrap is not applied |

<a id="s91behind"></a>**`wp:anchor/@behindDoc="1"` displaces nothing** (17.1.0): Word draws
the picture behind the text, the wrap element is not applied, and nothing is reserved.
Measured on a document whose 155.25pt logo carries `wrapSquare` and `behindDoc="1"`: Word
puts the caption beside it at x=**85.0** where the float put ours at 249.3 - +164.3 =
155.25 plus its 9.0pt `distL`/`distR` - and the float also moved a whole block from above
the table to below it, everything after it +92.6pt. **9 documents of the three corpora.**

Measured: all four probe pictures within 0.3pt of Word's position. Word flows text down
**both** sides of a picture in the middle of a column; XSL-FO's floats are single-sided, so
that case is not reproducible.

FOP details worth knowing if you touch this: a picture's block needs `font-size` 0.1pt and
`line-height` 0 to sit on its container's top; `space-before` inside a float is discarded;
a block-container inside a right float lands at the left edge, so a plain `fo:block` is
used. `docx4j.convert.out.fo.pictures.float=false` lays these pictures out in the flow
instead; see §10 for why you might want that.

<a id="s91nofloat"></a>**Where there is no float to be had** - a table cell, a header or
footer, a footnote, a multi-column region - a wrapped picture takes the text box's
treatment ([§9.2](#92-text-boxes)) rather than reserving its height: narrower than 60% of
its measure it is positioned where Word puts it and takes no space, wider than that it
reserves its height as a top-and-bottom wrap does - except in a multi-column region, where
it is positioned whatever its width ([below](#s91cols)). The measure is the containing cell's
content width in a cell (Word measures a `relativeFrom="column"` offset from the cell
there) and the section's text column otherwise. FOP does not implement floats in a table
at all - it logs "the following feature isn't implemented by Apache FOP, yet: fo:float
(on fo:table)" and paints nothing - so the alternative was the reservation, and where a
cell held two wrapped pictures the two reservations stacked. Measured on a corpus cover
page whose cell holds a 495.95 x 98.55pt banner at (0.25, 0) and a 108 x 19.5pt logo at
(1.5, 10.6): Word draws them **overlapping**, at x=56.7 y=70.85 and x=58.2 y=81.45 from
the page's top left, and makes the row as tall as the lower of the two plus the
paragraph's own line; docx4j stacked 98.55 + 30.1pt and every line of the page was 28.0pt
low, 57 pages against Word's 56. With the rule, the logo lands within 0.05pt of Word and
the page counts agree. 28 such containers sit in table cells across 15 documents of a
103-document corpus, 15 of them narrow enough to be positioned.

An absolutely positioned container is placed relative to its own zero-height wrapper (an
`fo:block-container` is a reference area), so the wrappers which take no space go ahead of
those which reserve height at the head of the paragraph; with the reservation first the
logo above came out at 179.9 rather than 81.5, one reserved height low.

<a id="s91indent"></a>**A paragraph which begins with such a wrapper keeps its first-line
indent.** The wrapper is block-level, so FOP puts the inline content after it into an
anonymous block, which starts at the block's `start-indent` whatever `text-indent` says.
Measured on a corpus document whose "Dear Sir," paragraph is
`<w:ind w:left="60" w:firstLine="360"/>` (3pt + 18pt) and begins with a `w:pict`: our FO
carried both properties and Word drew the text at x=**21.1** where we drew it at **3.0**.
The indent is now reserved by an `fo:leader` of exactly its width at the head of the inline
content - which is what a leading tab and leading whitespace already are ([§4.4](#44-tab-stops),
[§4.5](#45-runs-of-spaces)) - and the property is taken off the block, so the lines after
the first are not indented too. A hanging indent (a negative `text-indent`) is left alone:
there is nothing to reserve, and FOP puts the first line at the start-indent, which is where
Word puts it.

<a id="s91tall"></a>**A picture taller than the page's body is positioned, not reserved** (17.3.1):
Word sets its paragraph's line at the top of the page and draws the picture overflowing both
margins, at its offset. Reserving its height as a top-and-bottom (or wide square) wrap does, FOP
could not place the block-container on any page: corpus document 4957's 787.2pt wrapSquare class
diagram, 69.6pt above its paragraph on a 697.5pt body, which Word draws once on page 54, came out
over pages 56 and 57 with FOP's "region-body exceeds its viewport" twice. Capping the reservation at
the body's height still pushed the paragraph's own line onto a page of its own, so the picture takes
the zero-height treatment of a picture that does not wrap (`WordLayoutFixups.bodyHeightPt` reads the
body's height off the page master). Gate b142: 4957 63 to 62 pages (Word's 60), its two body events
gone, nothing else moving. `TallAnchoredPictureTest`.

<a id="s91cols"></a>**In a multi-column region a wrapped object is always positioned**,
whatever its width, and so is a text box. FOP paints nothing at all for an `fo:float` in a
multi-column region - neither the picture nor an indent beside it - and the alternative,
reserving the height at the anchor, is charged to the column the *anchor* is in, which is
Word's column only when the object is in that column, and even then Word wraps beside it
rather than below it. Measured: a landscape two-column document (columns 360.675pt) whose
87.75 x 48pt `wrapTight` logo was given to `fo:float` has one picture in its PDF where
`mutool draw -F trace` counts two in Word's, and whose 340.15 x 246.75pt picture anchored
406.0pt from the margin - i.e. in column 2 - reserved 278.4pt at the head of column 1,
putting the title at y=323.0 against Word's 37.0. Positioned, both land where Word draws
them (the second at x=448.5 in column 2) and the title stays at the top. On a portrait
two-column page whose 186.75pt text box sits in a 213pt column, reserving its height cost a
page and took line parity from 0.478 to 0.087. The **column** width, not the section's text
column, is also what a `relativeFrom="column"` offset is measured within, and an object
whose horizontal position is at or past it belongs to a later column, so it reserves
nothing where it is anchored. `WordLayoutFixups.columnCount`/`columnWidthPt` read the
`column-count` and `column-gap` of the page master the object's page-sequence names.

**A picture which leaves no room beside it is not floated**, even in the main flow. Word
wraps beside a picture as long as any measure is left, and it is a **wide** measure that
is left: measured on a corpus document's page 2, a 348pt `wrapSquare` picture on a 453.55pt
column (77%) has Word running seven lines down the 105.65pt beside it. But where the
picture is as wide as the column there is nothing to wrap, and Word puts the text below it,
which is what the flow does anyway - measured on a document whose two full-page pictures
(550.1 x 708.6pt and 497.4 x 648.1pt on a 459.9pt column) Word gives a page each: floated,
FOP anchored both to a line near the foot of one page and drew them on top of each other
past the page edge, and Word's five pages were three. So a picture over **90%** of its
measure reserves its height instead. Of the 70 picture floats of the three corpora, 13 are
that wide, in 8 documents - and they are also the floats FOP's two float defects (§10) bite
on. (The 60% cut above, which decides between positioning and reserving where no float is
possible, is a different question: neither of those reproduces the wrap at all, and 60% is
where the smaller error changes over - §9.2.)

**A picture fills the frame the document declares.** Word draws a picture at its
`wp:extent` (or the VML shape's `width`/`height`) whatever the stored bitmap's own aspect
ratio - a crop (`a:srcRect`) or a deliberate stretch makes the two differ. XSL-FO's
default `scaling` is `uniform`, so with both `content-width` and `content-height` given
FOP scales by the smaller factor and leaves the rest of the frame empty: measured on a
document whose 4:3 photographs are cropped to 1.9:1, Word draws one 492.71 x 259.85pt and
FOP drew it 346.49 x 259.87, so two pictures Word fits on a page needed a page each. The
graphic therefore carries `scaling="non-uniform"`. **Limitation**: the crop itself is not
reproduced - the picture is stretched into the frame rather than cropped to it, which is
the same geometry and the wrong content. 651 of the 1737 pictures of a 103-document corpus
(50 of its documents), 55 of 435 and 22 of 79 in the two others, declare an extent whose
aspect differs from the bitmap's by more than 2%.

**A VML picture** (`w:pict/v:shape` holding a `v:imagedata`) whose shape style says
`position:absolute` is placed the same way, from the same shape properties a VML text box
uses (§9.2). Word writes an absolutely positioned picture exactly as it writes a text box;
docx4j rendered every VML picture inline at the end of its paragraph, which took a line the
picture does not take. Measured: a first-page header with a 66pt picture at
`position:absolute` plus ten right-aligned address lines had Word's first header line at
y=34.3 x=510.5 and docx4j's at y=94.3 x=255.1 - 60pt down and off its alignment - and the
header's measured extent (§7) was 203.4pt against Word's ~111. A picture whose shape states
no position is still laid out in the line, as Word lays it out.

**An embedded object** (`w:object` holding the same `v:shape`/`v:imagedata`) is drawn as its
preview picture, by that same path: Word draws an Equation Editor or MathType equation, an
embedded workbook or Visio drawing, or an object shown as an icon, as the picture stored for
it, never as a placeholder or a label. So the preview's size comes from the VML style, a
`position:absolute` shape is anchored as above, and a metafile preview - which is what Word
writes for an equation - is drawn by the metafile renderer (§9.4). Until 17.1.0 neither FO
exporter matched `w:object` at all, so an object's preview was simply dropped; the same
preview inside a `w:pict` rendered, which is what hid it. Where the object carries no
`v:imagedata`, nothing is emitted.

### 9.2 Text boxes

Both VML text boxes (`w:pict/v:shape/v:textbox`) and DrawingML shape text
(`w:drawing/wp:anchor|wp:inline/.../wps:wsp/wps:txbx/w:txbxContent`) are rendered, through
the same anchoring path as pictures. A VML box takes its position from the `v:shape` style
(`mso-position-horizontal(-relative)`, `mso-position-vertical(-relative)`, `margin-left`,
`margin-top`, `width`, `height`), its `v:textbox` insets as padding, and its border unless
the shape is `stroked="f"`; a DrawingML shape takes the anchor's own geometry and its
`wps:bodyPr` insets; a shape inside `mc:AlternateContent` renders the fallback.

**A text box is laid out from its own edges, and nothing in it is paginated.** Its blocks
would otherwise inherit the anchoring paragraph's `text-align` and indents, which are about
the paragraph rather than the box: measured on a 222-page letter whose letterhead is a VML
box anchored in a right-aligned cell paragraph, Word starts all seven of the box's lines at
x=346.0 where each of ours was right-aligned inside the box, from 312.4 to 438.9. And Word
paginates nothing inside a box - it is a frame, not part of the flow - while FOP, given
`break-before="page"` inside an absolutely positioned container, paints only the **last**
container of a run of them: measured on three boxes in zero-height wrappers, only the third
was drawn, and without the breaks all three were. A 335-page mail merge of 2345 boxes, every
paragraph of which carries `w:pageBreakBefore`, came out with one line a page against Word's
nine - 3167 reference lines against our 335, line parity 0.101, and 0.974 once the
pagination properties are stripped. So the positioned container resets `text-align`,
`text-indent` and the indents, and `break-*` and `keep-*` are dropped from everything inside
it; a paragraph of the box which states its own `w:jc` keeps it, since that goes on its own
block.

<a id="s92inset"></a>**The inset puts the text inside the shape.** Word's `width`/`height`
are the shape, and its text starts one inset in from them. Down the page that is padding on
the positioned `fo:block-container`, whose content box is the shape less the top and bottom
insets. Across the line it cannot be: FOP measures a block-container's children from its
*content* rectangle and their inherited `start-indent` is 0 there, so a `padding-left` was
thrown away - and `resetTextBox` writing an explicit `start-indent="0pt"` on that same
container made sure of it (XSL-FO 1.1 §5.3.2: an explicit `start-indent` *replaces*
"inherited + padding-start + border-start-width"). Measured against Word 365 on a timetable
laid out in five VML text boxes: Word's text starts at x=**86.4** with the shape clipped at
79.2 - the 7.2pt default inset - where ours started at 79.0, and the same **-7.4pt** on
boxes 4 (Word 506.8 / ours 499.3) and 5 (Word 642.4 / ours 634.9); it is 506.5 and 642.0
now. It is also why a *centred* line in such a box sat 7.2pt left of Word's - the content
rectangle was the right width but began in the wrong place. So across the line the
container's `width` is the shape less the **end** inset (which stays padding, and which FOP
does take off the measure), the **start** inset is `start-indent`, and `resetTextBox` no
longer overwrites either. The measure is unchanged: 297.9 - 7.2 - 7.2 = 283.5. 694
absolutely positioned containers carrying padding, in 40 documents of the three corpora.

<a id="s92stroke"></a>**The text is also set in by half the stroke, on every side (17.3.1).**
The `textbox-inset-stroke-list` probe has twelve 240pt boxes: VML `v:shape` text boxes
unstroked, at VML's default 0.75pt, at .5, 3 and 6pt, with inset 0 and with a wider inset, and
DrawingML boxes with no line and with 0.75, 3 and 6pt lines. Word's text starts at the inset
plus half the stroke in every one: x0 from the box edge is 7.24 unstroked, 7.67 at 0.75pt,
8.75 at 3pt, 10.26 at 6pt, 0.45 at inset 0 and 0.75pt, and 15.95 at inset 14.4pt and 3pt. The
DrawingML boxes match these to 0.05pt, and the right and top edges move by the same half
stroke. docx4j set the text at the inset alone, so a stroked box's measure was a stroke too
wide: corpus document 7046's 3pt box fits a word Word does not on its third line, and its
118 lines re-wrap from there. `FOTextBoxes.withStroke` adds half the stroke to each inset:
the VML `strokeweight` (0 for `stroked="f"`, 0.75pt when absent), or the `a:ln` `w`.

<a id="s92indent"></a>**An indent inside a box is measured from the box's text area (17.3.1).**
The container's start inset is its `start-indent`, which the box's paragraphs inherit. But a
paragraph with an indent of its own - a list item, `w:ind w:left` - writes an explicit
`start-indent`, which XSL-FO measures from the container's edge, so it replaced the inset
instead of adding to it. On the probe, Word's list labels sit at the text area's edge and a
`w:ind w:left="720"` paragraph 36pt in from it; ours were the inset further left. On corpus
documents 5123, 7046 and 6614 every list paragraph in a box re-wrapped on that 7.2pt. So
`WordLayoutFixups.textBoxStartIndents` moves every numeric `start-indent` inside the
container in by the inset. It does not reach inside a nested container, whose own
`start-indent` is moved, nor inside a table.

<a id="s92top"></a>**Down the box, the text starts one top inset (and half a stroke) below the
box's top (17.3.1).** FOP places an absolutely positioned container's `top` at its *content*
edge and draws its padding and border outward. So the top inset, which is the container's
`padding-top`, never moved the text down: our first baselines were the box top + 11.20 in all
twelve boxes of `textbox-inset-stroke-list`, where Word's are the box top + `padding-top` +
11.15. Paragraph-anchored boxes were the same (corpus document 7046: Word 107.78, ours
102.75). `anchorTextBox` therefore places `top` at the anchor offset plus `padding-top`. The
probe's boxes now match Word's to 0.1pt. Measured over the three corpora (b81): +61 lines,
14 documents up (5123 +30, 4994 +7, 11256 +6, 11783 +5). 4083 loses 15. Its boxes sit in
table-cell paragraphs, anchored relative to the paragraph, and our vertical origin for those
was already about 10pt below Word's, so the correct inset takes them further off. That is
the vertical origin of text-relative boxes in cells (ledger4's M22), still open.

<a id="s92boxfollows"></a>**A box goes with its paragraph, and its text starts at its top
(17.3.6).** FOP may break between two block-level children, so a box's zero-height wrapper could
stay at a page's foot while its paragraph's first line went over: `vml-box-page-top`'s K9, Word's
box beside its line on the next page. The wrapper now keeps with what follows it in the block; in
a paragraph with no text the keep becomes the paragraph's, and the paragraph goes over. A tall box
left at the foot ran off the page, drawn past its edge where a text extraction does not see it:
561's three captions at y 981.8 on a page 842 high, 1616's seven lines at 728.7 on one of 612. They
now stand within 0.2pt of Word's, and 101.0pt below the paragraph before, Word's 101.1. 3229's
"Spider" pair is on Word's page. What Word does with a box whose anchor really is too low for it
is not measured. And `display-align` is inherited, so a box in a
cell of `w:vAlign` bottom or center set its text at the box's foot or middle: Word's X in 4083's
"you" heads stands the same distance from the anchor whatever the box's height, docx4j's 5.9 to
8.2pt, and in one row of 3229 two boxes 5.05pt apart by `margin-top` stood 10.1pt apart. A box
states `display-align` before. Its own `v-text-anchor` is not read.

<a id="s92besidefloat"></a>**A box beside a floating table (17.3.6).** Where the box's paragraph
stands beside a float on the start side, the box's horizontal reference decides. Measured on
`vml-box-float-edge`, margin-left 29.4pt, a float 204pt wide: relative to the text the box moves
with its line at mode 12 (305.6) and stays on the column at mode 15 (101.8); relative to the margin
it stands at 101.8 and to the page at 29.8 at both; beside a float on the right nothing moves.
`fox:x-reference="column"` says which (hook `box-x-from-column`); mode 14 is not measured, nor a
DrawingML box. And a paragraph kept with the one above, wholly past a float's foot, is no longer
set beside it: the float's end edge may fall at that keep (the renderer's CR-038; 4083's B.3).

<a id="s92pagetop"></a>**A box in the paragraph opening a page hangs from the page's top (17.3.6).**
It is the same rule as below: the box hangs from its paragraph's top. What FO discards of the
space-before at a page's top cannot be known when the FO is written, so `fox:top-space` states what
`top` stepped back over and the renderer gives back what the block did not keep, only where it
opens the column (hook `box-top-space`). Measured on `vml-box-page-top`, margin-top 10pt, 18pt
before: Word's box text at 91.7 in every case, with its line at 99.4 (the document's first
paragraph), 81.4 (a natural break, a w:br page), 82.8 under a top border, 89.3 (a section).
4083's B.7, 17.9pt high before.

<a id="s92spacebefore"></a>**A VML box relative to the text is measured from above its
paragraph's space-before (17.3.1).** Measured on `vml-box-anchor-space-before`: boxes at
`margin-top` 0, -1.2 and 10pt in paragraphs with space-before 0, 6 and 18pt, in the body and
as a table cell's only paragraph. In all eighteen cases Word's box-to-anchor baseline offset
falls by exactly the space-before, so Word measures the box from the paragraph's top
*before* its space-before; docx4j's wrapper sits in the paragraph's block, after the space,
and its boxes were 6 and 18pt low. `WordLayoutFixups.anchorTextBox` now places such a box
the paragraph's `space-before` higher (all eighteen within 0.14pt). Only the document's own
VML: where the VML is a DrawingML shape's `mc:Fallback`, Word lays out the Choice, and a
DrawingML shape `relativeFrom="paragraph"` is measured from *after* the space-before
(corpus document 9775, a 14pt space-before, where Word's box sits on our old reading). The
FO writer knows which it is from the shape's parents (`McSelection.isOwnContent`), so the
XSLT pathway, whose VML is unmarshalled alone, keeps the old reading. Boxes relative to the
line, and DrawingML shapes, are unchanged. This is ledger4's M22 for VML. With &#xa7;6.6's
cell-spacing pitch, measured together (b98 against b95, the Windows faces supplied): 4083
+21 lines in both its copies and Word's 11 pages, 10493 to Word's every line, 14236 +2,
13046 +1, nothing down; the probe 0.80 to 1.0000.

<a id="s92negx"></a>**A negative horizontal offset is honoured**, not clamped to the column
edge: Word draws such a box out into the margin. Measured on a landscape planner whose box
is anchored at -41.0pt, Word's box content rect is 31.0..1141.7 - its border rect starting
48.2pt left of the column - where ours started at 72.0, a constant **+41.0pt** on every line
of the page.

**A text box is never given to `fo:float`**, whatever its wrapping style: a float discards
the box's position, which is the one thing the docx states exactly, and FOP's side floats
are unreliable (§10). Instead, a box in front of or behind the text, and a wrapped box
narrower than 60% of the column, is positioned where Word puts it and takes no space; a
wider wrapped box reserves its height at its paragraph. The 60% rule is measured: Word
flows text beside a narrow box, and a page built from several such boxes would otherwise
cost a page each. **Limitation** (Apache FOP): text does not flow beside a text box.

<a id="s92band"></a>**17.3.2, on the docx4j renderer: a wide wrapped box with room beside it is
positioned, and its band kept clear by a float** (`WordLayoutFixups.textBesideBand`; fidelity
register cause `textbox-wide-no-text-beside`). Only the narrow half of the 60% rule had been measured;
the probes `vml-box-beside-portrait` and `-landscape` (Word run 2026-10-07) set a paragraph's heading
beside a 20pt box of 68% or 80% of the column in all six cases (baseline 83.30, where docx4j had it
below the box at 103.20), and corpus document 561 wraps 13 lines into the 175pt left of a 318pt figure
box. So a box Word wraps square, tight or through, of 60% of the column or more, with at least 72pt
beside it after its wrap distance (`TEXT_BESIDE_MIN_PT`; Word measured beside an 81pt gap, narrower
gaps not measured), in a paragraph with text of its own, is positioned like a narrow one and an empty
`fo:float` at the head of its paragraph, on the side away from the room (the larger side's, FOP's floats
being one-sided where Word fills both), from the box's wrap edge to the column's edge and as tall as the
box's offset, height and bottom wrap distance, keeps the band clear. The float holds a sized
block-container inside an `fo:block` (Apache main since FOP-3331 puts a float whose own child is a
block-container in the flow). Only on a renderer with `side-float-edges` (2.11-docx4j.5): Apache FOP's
floats narrowed one line too many and threw on a table (§6.6 items 44, 45; gates b167, b172). **A table
whose anchor paragraph follows the box's** goes below the box in Word: on a renderer with
`clear-after-side-float` (fork CR-022) the table's wrapper block gets `clear` on the band's side and
starts at the band's foot, full width (10855's rubric table at 146.8 against Word's 148.2, its heading at
71.0 against 72.3; FOP had drawn the table over the box); without the capability the band is withheld
where a table follows, the box reserving its height as before. The probes then match Word line for
line (Pa's heading at x 388.0 against 388.7).

**A wrapped box placed from its paragraph is kept on its page** (rounds floats0, floats1 and phase1,
`docx4j-layout-fidelity/tools/word_float_probes.py`, Word for Windows and Word for Mac alike, 2026-12-15;
an A4 page whose body ends at 769.9 and whose paper ends at 841.9; the fork's fop/CR-096 sections 12, 14
and 15). In mode 15 every such box whose foot would pass the body's foot is moved up to end on it, each
on its own, whether it crosses the foot (fz04: written at 699.9 to 799.9, drawn at 669.9 to 769.9),
crosses the paper or lies wholly past it (fz06, fz144); its anchor stays on its page, unless the anchor's
own line falls in the moved band, when the paragraph and its box go to the next page together (fz09,
fz69, fz80, fz81). In modes 12 and 14 only a box past the paper's edge is moved, to end on it (fz72,
fz165: 741.9 to 841.9); one past the body's foot but short of the paper stays, drawn across the foot, the
lines stopping above its top (fz11, fz162 to fz164); one wholly between the two is ignored (fz167). A
page-placed box, an unwrapped one, a floating table and a frame are not moved (fz174, fz10, fz12, fz86,
fz87). On a renderer with `obstacle-keep-on-page` (fork fop/CR-100, docx4j-fo-renderer 2.12-docx4j.5)
docx4j marks a paragraph-placed box it writes as an anchored band (`docx4j:anchored-band="word"`,
fop/CR-050) whose band clears the column, top and bottom or square with under 18pt on each side, with
`docx4j:keep-on-page`, `body` from mode 15 and `paper` below it, and writes as such a band, with nothing
reserved in the flow (`docx4j.convert.out.fo.floats.wideBoxAsObstacle`, on by default there): a wide
square text box with no room beside it which is its paragraph's one positioned box, which had reserved
its offset and height (fz04 with text in its box: four pages, the box on page 2 and its anchor on page 3,
for Word's two; beside other boxes in its paragraph it stays reserved: 6614, bench 49fe5bd42a); and a picture, shape or
top and bottom box no taller than the body whose offset with its height passes the body's height, which
had been drawn where that landed, unwrapped. A marked box's top is the docx's offset, with no
`fox:top-space`: the renderer's band steps back over the anchor's space-before itself (fz153 to fz158).
A box in a table cell, a list item, a header or footer or a multi-column section is as before. Without
the capability nothing is written and nothing changes. Not measured: a mode below 12 (written `paper`),
a VML box, and allowOverlap="0".

**A box with room for text beside it** follows the same rule in Word (fz71, fz84, fz143, fz144, fz161: the
box moved up, the lines beside it), and is kept so too, by
`docx4j.convert.out.fo.floats.narrowBoxAsObstacle` (on by default): a square picture or shape, the obstacle
already, is then marked; a narrow square text box, which carries no wrap at all (the page's lines run
through it: fz71 and fz84 with text in the box, Word's lines beside it from x 181 and 231), becomes that
obstacle; and so does a wide one with room beside it which reserves its height. It was off while
docx4j-fo-renderer r157 didn't lay these out as Word does, which the corpus gate of 2026-12-15 (x826
against x824) showed: (1) a narrow moved band whose anchor's own line lies in it keeps its anchor on the
page, where Word takes the paragraph and its box to the next (probe `float-foot-crossing`, cases 4 and
6: a 242 by 240 picture at offset 0 under an anchor whose line would be at 576 to 590, Word's on page 8
at 72 to 312, the anchor's line at 83.1 beside it; r157 moves it up to 530 to 770 on page 7 and sets the
anchor beside it at 587.2); (2) a band is left where its holder first lay when the holder ends a line or
a page away, and wraps nothing where the box is drawn (561: the band armed at 565 on page 14, the box
drawn at 280 on page 15, the 13 lines Word sets beside it at full width; 7923 and 559dcf675c a line
off; 2823 a picture 153pt low); (3) an empty anchor paragraph's line set between side-by-side bands
takes the paragraph's other boxes with it (11783: a box 581pt right). The fork's items, released in
2.12-docx4j.5: on it the gate of 2026-12-17 (x908/x909 against x906/x907) moved seven documents, all up
(561, 7923, 6614, 7046, 4994, bench 49fe5bd42a and 559dcf675c), and none down; 11783 is unmoved. `false`
writes these boxes as before.

### 9.3 Hidden text

`w:vanish` renders nothing and takes no space, as Word prints it; a paragraph whose runs
and paragraph mark are all hidden leaves no line at all. Word's "print hidden text" is an
application printing option rather than part of the docx, so it is the docx4j property
`docx4j.convert.out.printHiddenText` (default `false`). PDF and HTML.

### 9.4 A picture FOP cannot paint

Word draws every picture. FOP paints only the formats it has a loader for, and when it has
none it drops the viewport with the picture, so the space Word gives it collapses and
everything below moves up the page. Two kinds hit that: **EMF** (FOP can size it from the
metafile header but there is no EMF loader for PDF output) and **bytes that are no image at
all** - Word stores the web server's error page as the picture part when a linked picture
cannot be fetched, and one document of a 157-document corpus held eighteen of those.

From 17.1.0 a WMF, EMF or EMF+ is not handed to FOP as a graphic at all: docx4j replays its
GDI records itself and puts the result in an `fo:instream-foreign-object` as SVG, which FOP
paints (CR-011). What follows is therefore the fallback, reached by a metafile the renderer
cannot parse and by bytes that are no image.

Such a picture is pointed at a transparent 1x1 PNG (a `data:` URI, which FOP resolves) and
given `scaling="non-uniform"`, so the extent the document declares is reserved exactly -
which is what the layout needs - and one line is logged for the document rather than an
error per picture. Where
`docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage.ImageMagickExecutable`
names a converter, the metafile is converted to PNG and painted instead.

The formats FOP does paint, with what docx4j already depends on (xmlgraphics-commons, the
JDK's ImageIO, Batik): PNG, JPEG - baseline, progressive and CMYK alike, since FOP passes
JPEG through to the PDF unchanged - GIF, BMP, TIFF, EPS, SVG and WMF (Batik's loader). No
extra ImageIO plugin is needed for any of them; measured, not assumed. A palette TIFF with
LZW compression is the one gap: the JDK's own TIFF reader throws
`UnsupportedOperationException` from `TIFFImageReader.readRaster` on it, which fails the
whole export; the TwelveMonkeys `imageio-tiff` plugin on the classpath reads it.

<a id="s95"></a>
### 9.5 `w:framePr`, Word's positioned text frames

A paragraph carrying `w:pPr/w:framePr` (ECMA-376 17.3.1.11) is not in the flow: Word puts
it in a box `w:w` wide at `w:x` / `w:y` measured from whatever `w:hAnchor` / `w:vAnchor`
name, and flows the body text past it. docx4j laid such a paragraph out where it fell.
53 documents of the three corpora carry 1,238 frames; it is the first divergence in four
of them and the whole of two.

**Frames anchored to the page or to the margin are positioned**, through the same
machinery an anchored picture uses (§9.1): a zero-height wrapper holding an
`fo:block-container` with `absolute-position="fixed"`, `left` and `top` in page
coordinates - `w:x` where `w:hAnchor="page"`, the text margin plus `w:x` otherwise; `w:y`
where `w:vAnchor="page"`, the top margin plus `w:y` for `w:vAnchor="margin"` - `width` from
`w:w` (the rest of the measure where it is 0 or absent) and `height` from `w:h` where
`w:hRule="exact"`. **Consecutive paragraphs carrying the same `w:framePr` are one frame**,
as Word treats them, and go into one container.

Measured against Word's own PDFs:

* `w:w=2926 w:h=748 w:hRule=exact w:vAnchor=page w:hAnchor=page w:x=8563 w:y=1702` on a
  68.05pt page margin: Word draws the frame's text at x=428.3 y=95.3, i.e. its box at
  428.15 / 85.1 from the page's top left corner - `w:x` and `w:y` exactly - where docx4j
  drew it in the flow at x=68.1 y=81.2.
* A document of 25 such frames went from 0.824 to 0.960 of Word's lines, and from 5 pages
  to Word's 4.

<a id="s95float"></a>**A `w:vAnchor="text"` frame is an `fo:float`.** Word draws it at its
anchor paragraph's own position offset by `w:x`/`w:y`, and flows the text that follows
*beside* it, `w:hSpace`/`w:vSpace` away - which is the float route §9.1 uses for a picture
Word wraps text around and §6.8 for a text-anchored floating table, with the same
construction: FOP gives a float the ipd of its content and ignores the padding of the
block inside it, so the float holds a **one-row table whose columns are the offset from
the column edge, the frame's `w:w`, and the gap to the text**, which reserves exactly the
band Word keeps clear and puts the frame at `w:x` within it. `w:y` is padding above the
frame inside the float and `w:vSpace` padding below it. FOP anchors a side float to a line
and drops one which has none, so the float goes inside the first block after the frame -
the paragraph that now begins where the framed paragraph was, which is what Word measures
`w:y` from.

Measured on a corpus cover whose page margins are all 0 and whose frame is
`w:framePr w:w=5281 w:hAnchor=text w:x=1441 w:y=3177` (264.05pt at 72.05pt into a 595.25pt
column, 158.85pt below the flow position): Word's text is at (72.0, 169.5), where docx4j
had it at (0.0, 10.5). The document went **0.727 to 0.864** of Word's lines.

**Left in the flow**, which is what every text-anchored frame did before 17.1.0:

* a frame with **no `w:w`** at all, which fills the rest of the measure, so nothing runs
  beside it. That is the shape of all 499 frames of the document that is this rule's acid
  test (0.954 of Word's lines in the flow, 0.573 in a container of its own width, 0.954
  still with this rule), and of 4 more frames in three other documents;
* one over **60%** of the column, where nothing useful fits beside it - §6.8's cut,
  measured there;
* `w:wrap="notBeside"` or `"none"`, which say no text may run beside the frame: in the
  flow the frame already reserves its own band (386 of the corpora's 1,238 frames);
* one whose band falls **outside the column** - measured, two corpus documents put a frame
  at `w:x=8545 w:w=2581` in a 9751-twip column and at `w:x=9633 w:w=2086` in a 10392-twip
  one, i.e. hanging into the right margin, which a float cannot do;
* one in a **table cell**, a header, a footer, a footnote or a multi-column region, and one
  inside a borders/shading container: FOP lays out no side float in any of those and paints
  nothing at all for one (§10). Nine frames of one corpus document are in cells;
* one which an `fo:block` inside an `fo:inline` **follows** - a line break inside a run -
  since that combination threw in FOP before FOP-3348 (§10);
* one with no following block for the float to anchor to.

Of the corpora's 716 text-anchored frames that may have text beside them, 41 in 14
documents state a `w:w` narrow enough to be floated at all, and 18 floats in one document
survive every test above. Over the three corpora (449 documents) one document changes and
none falls; the 60 probe goldens are unchanged.

**A shaded frame, and an exact height** (17.3.9; round floats1's fz87, Word for Windows and for Mac,
2026-12-15). A shaded frame's paragraphs stand in the block their shading put round them, so the
paragraph the float anchors to is that block's next sibling; looked for after the framed paragraph
itself there was none, and the frame stayed in the flow, a line high, its `w:y` unused. And a frame with
`w:hRule="exact"` is `w:h` high, its shading filling it, as a page-anchored one's is. fz87:
`<w:framePr w:w="3000" w:h="2800" w:hRule="exact" w:hSpace="180" w:wrap="around" w:vAnchor="text"
w:hAnchor="margin" w:y="2000"/>` before a paragraph whose top is at 576.0: Word's fill is at 676.0 to
816.2, across the body's foot at 769.9 (a frame isn't moved up onto its page), the seven lines from 675.3
to the foot beside it from x 231.2, and page 2 at full width. docx4j had drawn it at 575.9 to 590.5, in
the flow. **Known limit:** the float is now the right size at the right offset, but where it would cross
the page's foot the renderer takes it and its anchor paragraph to the next page (fz87 itself: the
anchor's line at page 2's top for Word's 587.4 on page 1). There the frame is 100 below its anchor's
top and 140 high, its text 11.3 below its top and the lines beside it from x 231.0, as Word's are on
page 1; its fill is the frame's 150 wide, where Word's is 1.4 wider on each side (70.6 to 223.5).

**`w:dropCap`** is a frame of the same kind: the framed paragraph *is* the cap - Word puts
the paragraph's first character(s) in a frame of their own and runs the first `w:lines`
lines of the paragraph that follows beside it. Word writes the enlarged size into the run
itself (`w:sz`), so nothing computes a font size here; what is reproduced is the band,
which is `w:lines` lines of the following paragraph's pitch by the cap's own advance width
(measured from the physical font, as §4.4's tab widths are). `w:dropCap="drop"` sets the
cap into the text, so it is a float at the start edge; `"margin"` hangs it in the margin,
which is a positioned container at the column's left edge less the cap's width, taking no
space. **Not measured against a Word golden**: no document of the three corpora carries a
`w:dropCap` at all and no probe has a golden for one, so this is the rule as ECMA-376
17.3.1.11 states it and as Word's own markup implies, not a measurement. It changes no
corpus document.

<a id="s95align"></a>**A frame aligned to the bottom (`w:yAlign="bottom"`) is set at the foot
of the page or of the margin - the margin where it states no `w:vAnchor` - and a frame with no
width is placed by its `w:xAlign` as wide as its text** (17.3.9). Measured on the round tier2
(`word_tier2_probes.py` t2f01 to t2f05, Word 365 for Windows 2026-12-13, Word for Mac within
0.25pt; A4, 72pt margins, Normal Aptos 12 at 1.16 lines with 8pt after). Baselines and x from
the page's top left:

| probe | frame | Word | docx4j until 17.3.9 | docx4j 17.3.9 |
|---|---|---|---|---|
| t2f01 | `w:w="2268" w:hSpace="180" w:wrap="around" w:hAnchor="page" w:x="8971" w:yAlign="bottom"`, no `w:vAnchor`, between two body paragraphs | frame at x 448.73, 739.42 / 756.46; the paragraphs round it 125.33 / 150.29 | in the flow at x 72: 150.17, the next paragraph 175.14 | x 448.55, 739.23 / 756.20; 125.20 / 150.17 |
| t2f02 | the same frame in a footer, then a plain footer paragraph | frame 756.46 at x 448.73; the paragraph 792.96 | in the flow: 767.83 / 792.80 | 756.20 at x 448.55; 792.80 |
| t2f03 | footer: `w:wrap="around" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right"`, then a plain paragraph | both on 792.96, the frame's text from x 418.01 to the right margin | in the flow, at the left: 767.83 / 792.80 | both on 792.80, the frame's text ending at 523.29 |
| t2f04 | body: `w:wrap="none" w:vAnchor="page" w:hAnchor="margin" w:xAlign="center" w:yAlign="bottom"` | 828.48, from x 211.99 (centred on 297.64); the body 108.26 / 133.25 | **at the top of the page**, 11.27, from x 297.65 | 828.20, centred on 297.65; 108.24 / 133.20 |
| t2f05 | t2f01's frame, its first two paragraphs empty | 722.38 / 739.42 / 756.46 at x 448.73; the body 108.26 / 133.25 | in the flow | 722.26 / 739.23 / 756.20; 108.24 / 133.20 |

- **Bottom is the frame's foot on the foot of what it is anchored to, its last paragraph's
  space after counted**: t2f04's baseline is 13.44 above the A4 page's foot (841.92), the
  paragraph's 5.70 below its baseline and its 8pt after; t2f01's last is 13.46 above the bottom
  margin (769.92). docx4j had only the top for every `w:yAlign`, which drew t2f04's frame at
  the top of the page.
- **With no `w:vAnchor`, bottom is the margin's** (t2f01, t2f02, t2f05; Word's re-save writes
  none either), where an offset frame with none is anchored to the text (above). In a footer
  the frame is at the same place, out of the footer, whose other paragraph sits where a
  one-line footer's does. The body's paragraphs follow one another as if the frame were not
  there. Top and center with no anchor are not measured and stay text-anchored.
- **A frame with no `w:w` aligned by `w:xAlign`** is its text's width: centred, t2f04's text is
  centred between the margins, where docx4j started it at their centre.
- **A footer's text-anchored frame with no width is set on the next paragraph's line**
  (t2f03), as Word's page-number frame is (CR-099 phase 1, `pageNumberFrameOnNextLine`), whose
  rule was held to frames holding a page number until a frame of text was measured.
- <a id="s95hfshapes"></a>**So is one with a width, and one with a `w:y`** (CR-099 phase 6,
  round frshapes, `word_frame_shapes_probes.py`, Word 365 for Windows 2026-12-13, Word for Mac
  within 0.24pt). `w:w="1440"`: a box 72pt wide at the right, on the next paragraph's line,
  its text wrapped inside it and running on below without adding to the footer (fs01: 792.96
  and 810.00 at x 451.37, the next paragraph 792.96; docx4j 792.80 and 809.77 at 451.30, where
  it had left the frame in the flow, 767.83); in a header the same (hs02: 46.58 and 63.62, the
  body at 83.30; docx4j's header had been two lines and the body at 96.60). `w:y`: that far
  from the next paragraph's line (fs02, 360: 810.96; fs03, -360: 774.96; docx4j 810.80 and
  774.80). The frame's text at another size has its line's top on the next line's (fs04, 16pt:
  796.80; fs05, 8pt: 789.12). **A frame of two paragraphs is not set beside anything**: Word
  draws it in the flow at the left (fs09: 743.02, 768.00, then 792.96), and so does docx4j.
  **The next paragraph's lines go round a frame which wraps** (`w:wrap` around, auto, tight or
  through; fs06, a long next paragraph: Word's footer is three lines, 759.10 / 776.16 /
  792.96, the frame beside the first, lines 1 and 2 ending short of it at 415.75 and 380.80,
  where the unnarrowed paragraph is two lines). The frame encloses its paragraph's spacing:
  its band is its line and its space after (16.97 + 8pt), which is why the second line is
  narrowed too. docx4j marks the frame's container for the renderer (`fox:wrap="square"`, both
  sides, the frame's `w:vSpace` and `w:hSpace` as distances, no width where the frame states
  none) and keeps the space after on the frame's block (retained), where the renderer lays
  static content's lines round a marked container (capability `static-content-wrap`,
  fop/CR-087): three lines, 758.86 / 775.83 / 792.80. On a renderer without it (the released
  2.12-docx4j.3, Apache FOP) nothing is marked: the footer is two lines, the frame over the
  first. `w:wrap="none"` is not marked (fs12: the text runs under the frame); **no `w:wrap` is
  around** (round frshapes2, `word_frame_shapes2_probes.py`, Word 365 for Windows 2026-12-14,
  fn02: as fs06). `w:hSpace` keeps the lines that much further from the frame (fh01, 360:
  line 1 ends at 393.49; docx4j 393.84), `w:vSpace` moves nothing here (fv01, fv02), and a
  header does the same, growing downward (hs03: 46.58 / 63.62 / 80.66, the body at 105.62;
  docx4j 46.67 / 63.64 / 80.60 and 105.57). **The frame's space before is inside the frame**:
  its text is that far below the frame's top, the next paragraph's lines where they were
  (`w:before="240"`: fb01's frame text at 771.12 beside lines at 759.10 / 776.16 / 792.96,
  fb02's at 804.96 beside 792.96; docx4j 770.86 and 804.80, on any renderer; it had dropped
  the space). **`w:wrap="notBeside"` is a band of its own** above the next paragraph, the
  frame's line and its space after, at the frame's `w:xAlign`, the paragraph at full width
  below (fn01: the frame at 751.18 on the right, the paragraph 776.16 / 792.96; docx4j leaves
  the frame's paragraph in the flow, aligned: 750.86, 775.83 / 792.80, on any renderer).
  **The frame is measured from the next paragraph's top, which is its top border's**: a
  corpus document's centred page-number frame (`w:y="1"`) before an empty paragraph with a
  0.5pt dashed top border 1pt from its text has Word's number at 805.66, 1.5pt above where
  the line's top puts it (docx4j 807.15, now 805.65). Not measured: a `w:y` on a notBeside
  frame, the next paragraph's own space before, Word for Mac for frshapes2 (CR-099 phase 6,
  steps 2 and 3). `FrameShapesPdfTest`.

The container of a frame aligned to the bottom or the centre is the whole of what it is
aligned in - the page, or the page between its margins - with `display-align` placing the
paragraphs in it, since the frame's height is not known before layout (a floating table
aligned on the page is placed the same way, §6.8). **Not built, for that reason: the page's
lines are not wrapped round such a frame** (`w:wrap="around"`; the obstacle would be the whole
container) - they run on under it, where Word keeps `w:hSpace` clear beside it; nor is t2f03's
next paragraph wrapped round its frame. Center is built with bottom and not measured.
`w:yAlign="inside"`/`"outside"`, `w:xAlign` on a frame with a width in a header or footer, and
`w:anchorLock` are as they were. `FramePlacementPdfTest`.

`w:yAlign="inline"` keeps the paragraph in the flow.

**The frame Word applies is the effective one.** A paragraph style may carry a
`w:framePr`, and each of its attributes inherits on its own: a paragraph stating only
`w:framePr w:w="3600"` keeps the anchors and the `w:x`/`w:y` its style gives. Measured on
a corpus letterhead whose `Adresse` style carries
`w:framePr w:w=3629 w:h=2427 w:vAnchor=page w:hAnchor=page w:x=1362 w:y=2042` while its
four address paragraphs carry only `w:framePr w:w=3600 w:wrap=notBeside`: Word draws them
as one frame at (68.1, 102.1) - the style's `w:x`/`w:y` - 180pt (the paragraph's `w:w`)
wide, its lines at y=112.3 / 125.1 / 137.6. Two core defects hid this: `StyleUtil`'s
`apply(CTFramePr, CTFramePr)` took `w:wrap`, the two anchors, the two aligns, `w:hRule`
and `w:dropCap` from the more specific frame *unconditionally*, clearing whatever the
style gave whenever the paragraph's frame omitted them; and `PropertyResolver`'s
`hasDirectPPrFormatting` did not count `w:framePr` at all, so a paragraph whose only
direct formatting was a frame never reached `applyPPr` and lost it.

**`w:wrap` decides whether the flow keeps the frame's band.** `notBeside` and `none` let
no text run beside the frame, so Word's flow steps over it and resumes below; `auto` (the
default), `around`, `tight` and `through` let text run beside it, and the flow keeps
nothing. The band is reproduced by leaving an invisible copy of the frame's own blocks
where they were (a hidden `fo:block` keeps its size and paints nothing; anything other than a
block is copied inside one, since FOP honours `visibility` on blocks only, [§6.8](#s68reserve)),
which reserves exactly the height the frame occupies - `w:h` cannot, since
`w:hRule="auto"` is the common case. What Word skips is the **union** of the bands, not
the sum of the heights: the letterhead sets its frames out in pairs at `w:y=3743` and
`w:y=4821` and Word steps over each pair once, so a frame whose top is not below the last
one reserved in the same flow reserves nothing (reserving both put the body text 58pt too
low; reserving neither put it 125pt too high, against Word's first body line at y=310.2).
On that document the reservation is worth 0.548 -> 0.645 of Word's lines, which is where
the frames-in-the-flow layout it replaces already stood.

**On by default** since 17.1.0 (`docx4j.convert.out.fo.frames.position=false` turns it
off). Three corpus documents change and none falls: 0.804 to 0.873, 0.824 to 0.960 and
Word's page count, 0.840 to 0.848. The letterhead kept its 20 of Word's 31 lines either
way while its frames moved to where Word draws them - median dy 58.2 to 22.4 - and its
residual was its page-anchored table, which the floating-table pass then declined to
position because content precedes it; §6.8's reserved band takes that document to
**0.839**. The nesting defect 17.0.5 reported was the
borders/shading container:
`Containerization` builds it from its *first* paragraph's `pPr`, so the frame hint landed
on both the container and the paragraph inside it, the container was positioned and then
the paragraph was positioned again inside it, dragging the container's other, unframed,
paragraphs to the frame's x. The hint is no longer written on such a container.

---

## 10. Known FOP defects and limitations

Worked around here, and worth knowing about:

- **Letter-spacing is left out of the measured width** on FOP's complex-script text path
  (`GlyphMapping.processWordMapping`) while still being rendered, so expanded text
  overflows and condensed text stops short. The line manager restores Word's count
  (§4.6). Upstream report candidate.
- **The letter space is added to the word space twice.** `SpaceVal.makeWordSpacing` does
  `space.plus(letterSpacing.getSpace().mult(2))`, with a TODO saying it is not right, so
  every space in a letter-spaced run is measured one letter space too wide while
  `addMappingAreas` paints it one letter space narrower than it measured it. Measured: a
  2.75pt space in a run carrying `w:spacing w:val="19"` was laid out at 4.65pt where Word
  advances 3.87. The line manager corrects the glyph mapping (§4.6). Upstream report
  candidate.
- **A break before a solidus is prohibited.** FOP follows UAX #14 rule LB13 (no break
  before class SY); Word breaks there, so the space and the slash-led word after it were
  one unbreakable unit (§4.3). Worked around in the line manager.
- **`encoding-mode="single-byte"` misdescribes a CFF font.** It is what suppresses FOP's
  unconditional `liga`/`ccmp`/`locl` (§5.5), but FOP forces such a font to
  `FontType.TRUETYPE`: measured, declaring an `.otf` substitute this way does suppress the
  ligatures and does extract, but the PDF holds `/Subtype /TrueType` with the `OTTO` file
  in a `/FontFile2` stream, which only lenient readers draw. So a CFF-flavoured substitute
  (URW's Nimbus Sans Narrow for Arial Narrow, Source Sans 3 for Segoe UI Light) still gets
  FOP's ligatures, and its text layer carries U+FB01 or an unmapped private-use code
  point. Not worked around; the fix belongs upstream.
- **`initial-page-number` is clamped to 1.** XSL 1.1 §6.4.5 makes it a positive integer,
  so `<w:pgNumType w:start="0"/>` cannot be reproduced: the section's folios all run one
  too high and a `PAGE` field in it prints one too high with them. The `odd-or-even`
  master alternatives are swapped to compensate for the *parity* (§7), which is what
  costs whole-page geometry; the printed number is one character and stays wrong. Nothing
  in XSL-FO offsets `fo:page-number`, and the two-pass literal that carries `NUMPAGES`
  cannot carry `PAGE`, which differs on every page of a section. **Fixed on the docx4j FO
  renderer** from the release carrying fork CR-012 (capability `page-number-zero`,
  [§7](#s7pagezero)); Enterprise CR-001 §6.6 item 38.
- **`display-align` does not count the flow's last block's `space-after`**, which Word
  does (§7). `space-after.conditionality="retain"` on that block is the fix, and is what
  docx4j now writes; before it, zeroing a 10pt `space-after` on the last block of a
  centred flow moved the page not at all (first line y=281.7 before and after, against
  Word's 275.9), which had been read as evidence that Word did not count it either.
<a id="s10advances"></a>
- **Glyph advances are truncated to 1/1000 em, not rounded**, so every line FOP measures
  is up to about 0.1% narrow, and a line Word breaks by a hair is kept.
  `OpenFont.convertTTFUnit2PDFUnit` computes `(n / upem) * 1000 + ((n % upem) * 1000) /
  upem`, integer division throughout. Measured on 12pt Liberation Serif (2048 units per
  em): "incididunt ut labore et dolore" is 139.295pt by the font's own metrics and
  139.164 by FOP's, and a 74-character line is 376.559 against 376.284.

  **Word measures with the font's exact advances**, which is the measurement that settles
  it. Word's own PDF of `line-auto` writes rounded widths in `/Widths` (Liberation
  Serif's `e` is 443.85 units of 2048 and Word writes 444, `i` 277.83 and it writes 278,
  `L` 610.84 and it writes 611 - all of which FOP wrote one lower) and then corrects the
  accumulated position with `TJ` adjustments, so the glyph positions are recoverable:
  over the ragged lines of `line-auto` and `break-ragged`, Word's advance for a whole
  line tracks the exact metric sum to 0.003 - 0.13pt over 70 to 84 characters, where
  truncation is 0.31 - 0.39pt short of it. Rounding is unbiased where truncation loses
  half a unit per glyph.

  **Fixed since 17.1.0**, in both copies. docx4j's own copy of that code rounds, so
  `TextMeasurer` and the table autofit pass measure as Word does; FOP loads its fonts
  with its own copy, so `org.docx4j.fop.fonts.WordGlyphWidths` corrects the width table
  of each font FOP loads, from the same font file read through docx4j's
  (`org.docx4j.fonts.GlyphAdvances`). The correction goes in at the one place both the
  line measure and the `/Widths` the PDF renderer writes read from, so the text layer
  stays consistent with the glyph positions: after it, the `/Widths` docx4j writes for
  Liberation Serif are Word's own. `WordWidthsFontCollection` (a copy of FOP's
  `CustomFontCollection`) registers a `LazyFont` which applies it when the font is first
  loaded, so a font the document never uses is never read;
  `docx4j.convert.out.fo.glyphWidths.round=false` turns it off. A font embedded in the
  docx is corrected too. Upstream report candidate: one expression in `OpenFont`.
<a id="s10ansiwidths"></a>
- **A simple font's width table is built from the wrong encoding vector.**
  `OpenFont.initAnsiWidths` keys the 256-entry table off `Glyphs.WINANSI_ENCODING`, which is
  Adobe's *original PostScript* WinAnsi vector: its code 96 is `quoteleft` and its 0x98
  `asciitilde`, where the `/WinAnsiEncoding` FOP declares in the PDF - and which
  `CodePointMapping` uses to decide which code to emit, and which the viewer reads a code by
  - has `grave` and `tilde`. Because `initAnsiWidths` indexes by unicode, U+2018's advance
  lands at both 0x60 and 0x91 and U+0060's is never stored at all, so the viewer paints
  `grave` at `quoteleft`'s width. Measured over the 449 renders of the three corpora,
  **1403 of the 2514 embedded simple-font width arrays hold quoteleft's advance at code 96**
  (Carlito 42/1000 em out, Arimo 111, Caladea -70, DejaVu 183, Noto Sans 106) and nearly all
  hold asciitilde's at 0x98 (Arimo 251 out, Tinos 208, DejaVu 338, Caladea 399); Word's own
  PDFs write the real glyph's advance in both. Those two are the only live disagreements -
  the rest of the two tables agree, and the eight codes where they do not are codes nothing
  maps to. **Fixed since 17.1.0**: `WordGlyphWidths` writes the advance of the character the
  *declared* encoding gives each code, whether or not FOP's value is a truncation of it, for
  `WinAnsiEncoding`, `StandardEncoding` and `MacRomanEncoding`; a symbol-encoded or custom
  font keeps the truncation-only rule, since there docx4j's glyph lookup and FOP's may not
  agree on the glyph. What it costs on real documents is small: only 4 of the 449 paint a
  grave or a small tilde at all (25 and 23 occurrences), and there the line is 0.46 to 1.10pt
  out, up to 4.3% of a short line - enough to tip a knife-edge break, not enough to move a
  batch mean. What it fixes outright is the `/Widths` docx4j writes. Upstream report
  candidate, with the advance rounding above.

  What it moved: the aggregates rose on all three corpora (mean line parity 0.8781 ->
  0.8801, 0.8421 -> 0.8477 and 0.8738 -> 0.8802; lines matching Word exactly 86.6 ->
  86.8%, 76.3 -> 77.0% and 88.5 -> 90.0%), 37 documents improved and 5 fell, and
  §6.3's `MEASURE_GUARD_PT` went with it.
- **An infeasible `keep-with-next` chain overflows the page rather than breaking.** FOP's
  `BlockStackingLayoutManager.addInBetweenBreak` writes a keep as a penalty of
  `KnuthElement.INFINITE`, and the breaking algorithm has no rule for a run of them longer
  than a page: it puts the whole run on one page and lets it overrun (measured, 1,037 lines
  to y=7693.5 on a 792pt page). Word drops a keep it cannot satisfy. Worked around in
  docx4j's flow manager ([§3](#s39keepchain)). Upstream report candidate.
- **`fo:inline-container` is not implemented**, so there is no way to put a box of a given
  block-progression dimension in a line - which is what Word's legacy form-field checkbox
  is (a stroked square, [§7](#s7formcheckbox)).
- **A word has no intra-word break at all** (§4.3), so a token wider than the measure
  overruns the column instead of breaking where Word breaks it: measured, Word breaks
  `Categorizador/Período` down 15 lines in a 21.55pt column where we set it on one line
  running to x=559 on a text column that ends at 540. Worked around by splitting such a
  word into per-character glyph mappings in the line manager - an inch past the measure in
  body text, one twip in a table cell ([§6.11](#s611), 17.2.0). The costs, so they are on
  the record: the split loses the word's kerning and glyph positioning; a measure we got
  wrong is hidden behind a break instead of showing as an overrun, which is why body text
  keeps the inch and why nine corpus documents whose columns we size narrow lost line
  parity when cells went to a twip - and the five ways of not paying that were measured
  (§6.11: a 2% band, 2pt and 3pt floors, no break in a table we scaled, no scaling) recover
  no page count without giving the gain back, because the words those documents break are
  5-60pt over columns we size wrongly, and the certificate that goes 1.000 -> 0.826 is a
  row Word lays out on its `w:tcW` where we use the grid (§6.3); and with Word layout off
  nothing breaks at all. The cell rule ships with the same-page-count figure down by two
  documents on two corpora, and that is accepted: read line by line, 1,158 of the 1,655
  lines it adds across the nine documents whose page count moved are in Word's own PDF, and
  the losses are width errors that used to paint their text over the next cell and off the
  page - which a line-matching metric reads as fewer wrong lines and a count that happens
  to agree, and paper reads as worse (§6.11). The
  zero-width space (U+200B) was measured as the alternative and not taken - verified
  invisible to PDFBox, mutool and pdftotext, no missing glyph, the word extracting whole
  (§6.11) - because it would put a character into the text that the author did not write,
  and a break the FO carries cannot give the word a line of its own first. **All of this
  goes when FOP grows an emergency break of its own**; only the line-of-its-own rule would
  stay.
<a id="s10inlineseam"></a>
- **The break after a hyphen ending an `fo:inline` is flagged like a hyphenation point, and
  so is never taken with hyphenation off.** Each `FOText` gets its own `LineBreakStatus`,
  and UAX #14 decides a break *before* a character from the pair it makes with the one
  before it, so the text managers never see the opportunity after a hyphen that ends one
  inline. The line manager does: joining two boxes from consecutive inlines
  (`Paragraph.addALetterSpace` → `TextLayoutManager.addALetterSpaceTo`), a text ending in
  one of `BREAK_CHARS` (`-` and `/`) gets `new KnuthPenalty(0, KnuthPenalty.FLAGGED_PENALTY,
  true, ...)` after it - "the last character could be used as a line break" - which is the
  element a hyphenation point gets, and `BreakingAlgorithm.findBreakingPoints` runs with
  `NO_FLAGGED_PENALTIES` whenever the block does not hyphenate, so the penalty is never a
  legal break; with hyphenation on it would be, after a solidus as well. Inside one text the
  penalty after a hyphen is unflagged and always legal. So `<fo:inline>aaaa
  bbbb-</fo:inline><fo:inline>cccc dddd</fo:inline>` on a 62pt measure lays out as `aaaa` /
  `bbbb-cccc` / `dddd`, where the same text in one inline (and, since the second text then
  holds the hyphen, `<fo:inline>aaaa bbbb</fo:inline><fo:inline>-cccc dddd</fo:inline>`)
  gives `aaaa bbbb-` / `cccc dddd` (FOP 2.11, area tree). Word breaks after the hyphen
  whichever run it is in, and never after the solidus (§4.3). A `w:r` boundary falls inside
  a hyphenated word wherever an author edited one half of it, so the seam is common and the
  cost is small: over the FO docx4j emits for the three corpora, 608 such seams in 128
  documents, at 107 of which Word's PDF breaks the line (31 documents), and at 45 of those
  ours did not - 17 documents, one to nine lines each, about 0.015% of the corpora's
  reference lines. **Worked around** in the line manager (17.2.0,
  `WordLineLayoutManager.seamBreaks`, `docx4j.convert.out.fo.wordLayout.seamBreak=false`
  turns it off): where two word boxes from different text managers meet with nothing between
  them but what FOP puts inside a word, `WordBreakOpportunities.breakAtSeam` decides the
  pair as it would inside one text - the flagged penalty after a hyphen is unflagged, the
  one after a solidus made infinite (and recorded as a suppressed break for the emergency
  break), and a seam FOP gave no penalty at all, such as after an en dash, gets a zero one -
  **for a run ending in a hyphen or dash only**. Deciding *every* pair the table allows was
  measured first and costs two documents: Word keeps `4፡30` (an Ethiopic word space, class
  BA, between digits) and a mail-merge `$${{...}}` token whole where the pair table breaks
  after the `፡` and between the two `$` (0.4627 -> 0.3881 and 0.9570 -> 0.9355), so a seam
  at any other character stays as FOP has it. A space on either side is left to FOP.
  **Measured** (b34-seam against the stale-grid build, probes and the three corpora,
  hyphenation off): the 36 probes and the 76 on the share line for line what they were; the
  first corpus +119 lines matched (36052 -> 36171 of 40339), mean line parity 0.8926 ->
  0.8937, median 0.9298 -> 0.9318, at-or-above-0.98 53 -> 54, four documents up and none
  down; the second +115 lines (56298 -> 56413), 0.8579 -> 0.8589, median 0.9184 -> 0.9227,
  29 -> 30 at or above 0.98, one document up (0.8971 -> 0.9412); the third +143 lines
  (171412 -> 171555), 0.8922 -> 0.8929, 22 -> 23, one up (0.9741 -> 0.9975, a 336-page
  document). **One aggregate falls**: the first corpus's same-page-count, 166 -> 165, on a
  22-page document that goes 0.9896 -> 0.9942 and 22 -> 23 pages - its `Маш-ч/ед.` header
  cell now breaks at the `-` where Word, whose column is wider, holds it whole, and the
  taller header row spills a page. That is a column width the break exposes rather than a
  break Word does not make (§6.11's shape), and it is the reason this is recorded here
  rather than assumed accepted. Upstream report candidate: an unflagged penalty for a `-` at the seam,
  none for a `/`.
- **An empty `fo:inline` carrying a `font-size` sizes the line.** FOP builds an empty
  inline area of that size and takes the line's height from it, so a bookmark anchor
  given a size of its own makes the line taller. Only elements that paint text are
  pinned (§2.4).
- **`padding-left` on a positioned `fo:block-container` does not offset its children**
  (`padding-right` is subtracted), and `end-indent` likewise, so a text box's start inset
  has to be `start-indent` and only its end inset can be padding (§9.2).
- **`fo:float` throws.** A side float of any height followed by content that overflows the
  page (a table row taller than the space left, say) makes FOP throw
  `java.util.NoSuchElementException` from `LMiter.next` under
  `PageBreaker.handleFloatLayout`, and the export fails. Minimal case: one `fo:float` with
  a block in it, then a table whose row does not fit. Anchored pictures with
  square/tight/through wrapping are the only floats docx4j emits;
  `docx4j.convert.out.fo.pictures.float=false` avoids them. The default stays `true`
  because the wrapping is right far more often than the defect bites.
- **`fo:float` plus a block inside an inline throws.** A float nested in an `fo:block`
  sharing a flow with an `fo:block` nested in an `fo:inline` makes FOP throw
  `NullPointerException` from `TraitSetter.setVisibility`, called with the null
  `curBlockArea` of a `BlockLayoutManager` that produced no area; the export fails.
  A block inside an inline is how the visitor pathway emits a line break inside a run, so
  the combination is common: three documents of a 157-document corpus failed on it.
  Minimal case: `<fo:block><fo:float float="right"><fo:block/></fo:float><fo:inline>
  <fo:block>x</fo:block></fo:inline></fo:block>`. Fixed in the docx4j renderer from
  2.11-docx4j.4 (fop/CR-011) and in Apache FOP 2.12 (FOP-3348). From 17.1.0 to 17.3.6
  `WordLayoutFixups` moved such a float to be a direct child of `fo:flow`, but there its
  picture was not drawn (Enterprise CR-001 §6.6 items 36 and 66; the pictures came back in 6
  corpus documents at gate b422). From 17.3.7 the float
  stays in its paragraph.
- **`fo:float` plus a line that has to break beside it throws.** FOP 2.11's
  `LineLayoutManager$LineBreakingAlgorithm.updateData2` (line 403) reads
  `curChildLM.getFObj()` without checking `curChildLM`, which is null on the float
  re-layout pass under `PageBreaker.handleFloatLayout`, so a line broken in what is left
  beside a wide float throws `NullPointerException` and the export fails. It takes a side
  float, a following block mixing block-level and inline children - which is what an
  anchored picture or text box lifted into a positioned container beside a run of text
  produces - and a line that overflows; two documents of a 103-document corpus were lost to
  it. Plain FOP 2.11 throws the same on the same FO, so it is upstream, but the copy of
  `LineLayoutManager` docx4j carries (§4.1) has the null check, and the block it guards only
  reports the overflow. Upstream report candidate: one null check.
- **`fo:float` is not implemented inside a table.** FOP logs "the following feature isn't
  implemented by Apache FOP, yet: fo:float (on fo:table)" and paints nothing at all - not
  the float's content, not an indent - for a float anywhere under an `fo:table`, so a
  wrapped picture in a cell is positioned or reserved instead ([§9.1](#s91nofloat)).
- **A float holding a table renders nothing at flow level**, and a float with no line to
  anchor to is dropped: a float which is a direct child of `fo:flow` and holds an
  `fo:table` produces no area at all, silently (measured, same minimal case with a table in
  the float). So a floating table's float goes inside the paragraph it is anchored to, as
  every float now does.
- **A `break-before` on the first block inside a `span="all"` block is lost**: FOP changes
  span at the block and never takes the break on the child which opens it, so the chapter
  heading opening the narrower part of a merged continuous run started mid-page (measured on
  the 179-page document of [§7](#s7startspage): "1. Scope" at y=380 where Word starts the
  page with it, every page after it one off). The same fragment with the break on the
  spanning block itself gives the heading its page, so `WordLayoutFixups.spanWrapperBreaks`
  moves it there.
- **A block-container in a multi-column flow** makes FOP throw when it balances the last
  page's columns, which is why merged sections carry their margin differences as indents
  ([§7](#s74)).
- **Space at a `span="all"` boundary is discarded**, on the spanning block as well as on
  the last block inside it, so the space-after Word draws where a one-column stretch runs
  into a continuous multi-column section is lost (measured, 10pt on one document, §7). The
  only lever XSL-FO offers is `space-after.conditionality="retain"`, which keeps the space
  at the foot of every page too where it is applied generally; since 17.3.1 it is applied to
  the boundary's two blocks only, which gates clean ([§7](#s7spanspace)).
- **`advanced="false"` on a font declaration is parsed and then discarded** on the PDF path
  (`LazyFont`), so it cannot be used to switch OpenType features off. Reported upstream.
- **No per-run, per-script or per-feature GSUB switch**: the features are a private static
  list in `DefaultScriptProcessor`, and the renderer's complex-scripts option turns off
  Arabic and Indic shaping as well. Hence the `+noliga` declaration (§5.5).
- **`ToUnicode` maps one character per CID**, so a ligature glyph with no cmap entry cannot
  be mapped back to the characters it stands for.
- **`leader-alignment` is ignored** outside the RTF renderer, so a dot leader's dots start
  at the leader's own left edge rather than on the grid Word puts them on. docx4j writes the
  property and applies the phase itself, in the line manager ([§4.4](#s44phase)).

Limitations that remain in docx4j's output:

- **Unequal column widths** are a one-row table ([§7](#s73)), which fixes the widths but
  cannot flow content from one column into the next: where the document does not divide
  itself with a `w:br w:type="column"` the division is estimated from the text's width
  rather than laid out, and a stretch that does not fit the page is left as equal columns.
- **Text does not flow beside a text box** (§9.2), nor down both sides of a picture in the
  middle of a column (§9.1).
- **Right and dot-leader tab stops** still cost line parity in documents full of
  tables of contents: `docx4j:tab` leaders whose resolved stop is right-aligned or carries
  a dot leader are the largest remaining item of the long-document corpus (a zero-length
  leader appears in 64 of 99 of its documents, and a `right` or `decimal` stop in 26).
  The stops themselves are resolved (§4.4); what is not settled is where the residual
  comes from - measured cases include a table-of-contents line 26pt short of Word's, an
  after-tab fragment laid out on a line of its own, and a line running past the page edge -
  and no rule has been derived for them yet.
- **Page references in tabbed text**: FOP measures an unresolved
  `fo:page-number-citation` as an `MMM` placeholder, and its own redistribution can give
  the difference back only on a justified line. Worked around since 17.1.0 by moving the
  width to the tab when the citation resolves ([§4.4](#s44pageref)); upstream report
  candidate (the placeholder is a fixed private constant, and `resolveIDRef` notifies the
  line but nothing that could re-place the text).
- **Widow control across a `w:br`**: a `w:br` is a nested block, which ends FOP's line
  sequence, so a paragraph without `w:keepLines` can still be split there where Word's
  widow control would not ([§3](#s39)).
- **Space-after against a footnote area** is not yet applied as Word applies it
  ([§3](#s310)).
- **Floating tables** (`w:tblpPr`, [§6.8](#s69)): the horizontal position is always
  applied, and so is `tblpY` - the table lands within 0.2pt of Word's y on the
  `table-floating` probe ([§6.8](#s68tblpy)). What FOP will not do is leave the lines
  *above* the offset full width: it anchors a float to the line it sits at, where Word's
  frame starts `tblpY` below the top of the anchor paragraph, so those lines are narrowed
  where Word leaves them full (`tblpY` is within 15pt of zero for 103 of the 132
  text-anchored tables of the corpora which state one, and the probe's 72pt costs it two
  points of parity). Word runs text down both
  sides of a frame; an `fo:float` is single-sided.
  A table anchored to the **page or the margin box** is positioned only where it opens its
  section or opens a page and is narrow; positioned mid-page it would be drawn over the
  content Word puts below it, and mid-page Word wraps text beside it, which a positioned
  container cannot do. `topFromText`/`bottomFromText` are ignored. From 17.3.2 the
  in-flow table keeps its offset, a wider table floats with 2in of room, and a line-break anchor
  floats on the docx4j renderer ([§6.8](#s68inflow)).
- **Exact-height rows clip** their overflowing content rather than drawing it over the rows
  below ([§6](#s68)).
- **A picture's crop** (`a:srcRect`) is not applied: the picture is stretched into the
  frame the docx declares rather than cropped to it ([§9.1](#91-anchored-pictures)). The
  geometry is Word's, the content is not.
- **Pages carrying only a picture.** The eight documents a long-document corpus reported
  as differing only in page count were each checked for a page with nothing on it, with
  `mutool draw -F trace`: **not one page of either PDF, Word's or docx4j's, is empty** -
  every page the text-based triage called blank carries a picture. What those documents
  have is a picture drawn at the wrong size (fixed, [§9.1](#91-anchored-pictures)) or
  vertical drift accumulated further up, and no page-break rule was found to be wrong
  there. That is about **those eight documents**, and not a statement about Word: a wider
  sweep found Word emitting genuinely empty pages (no text, no image, no path) in two
  documents of a 103-document corpus - six in one of 56 pages and two in one of 22, none
  of them at a section end ([§3.3](#s33sect)), and none of which docx4j emits. What
  produces them is not yet pinned. The `page-blank` probe carries the shapes that could
  not be settled from the
  corpus - a document ending in a page break, a `nextPage` section break after a
  page-filling table, and `oddPage`/`evenPage` sections whose page already has the parity
  asked for - and awaits a Word golden. docx4j today emits a page for the trailing break
  and a filler for the parity break; whether Word does is what the probe measures.

---

## 11. Tracked changes, as Word prints them with markup

<a id="s11revisions"></a>Measured on Word for Windows 16.0.20326.20440 (bridge round gold-n11) and Word for Mac
16.115.3, on the 17 probes `revision-mark-*`, each opened in a newly launched Word with All Markup
and the revisions inline (CR-100 §3.9 has the figures; the probes are fixtures in
docx4j-export-fo-tests, `revision-marks/`). Where the tracked changes are drawn - the markup view,
the default - docx4j follows these rules under two options, `docx4j.convert.out.fo.revisions.colour`
and `docx4j.convert.out.fo.revisions.changeBars`.

- **The change bar is black, 0.72pt wide, and stands against the page's margin.** Its left edge is
  the lesser of 36pt and half the left margin outside the text: 18, 36, 72 and 108pt for margins of
  0.5, 1, 1.5 and 2in. A change in an indented paragraph, a table cell, an indented table, a second
  column, a footnote, a header or a footer has its bar at that same x.
- **On facing pages it is on the outside.** With `w:mirrorMargins` or `w:evenAndOddHeaders` an odd
  page's bar is right of the text, by the same rule on the right margin (Word for Windows 0.24pt
  further out than Word for Mac), and an even page's on the left.
- **It is as tall as the changed lines, the paragraph's space before and after included,** and bars
  of lines that touch are one bar: a changed paragraph's lines, changed paragraphs one after the
  other, changed rows of a table. A change inside a paragraph bars only the lines it is on.
- **Which lines:** one with inserted, deleted or moved text; the last line of a paragraph whose mark
  is inserted, deleted or moved; the lines of an inserted or deleted row or cell. A comment brings
  none. **A formatting change brings one on Word for Mac and none on Word for Windows**; docx4j
  follows the conversion's target (`docx4j.convert.out.fo.target`).
- **By author, an insertion or a deletion is in its author's ink,** an insertion underlined once and
  a deletion struck through once; the run's own colour gives way. The inks are Word's palette of 20
  in the order a newly launched Word meets the authors: the main document's revision authors in body
  order (a lone author D13438, then 0078D4, 5C2E91, 498205, CC3595 ...), then the comments' authors,
  then the other parts' revision authors; an author with no name is grey 605E5C and takes no slot.
  The comment balloons take the same inks, so a balloon and its author's marks agree
  (`org.docx4j.model.revisions.AuthorInks`).
- **Moved text is green, 2C6234, on Word for Windows, whoever moved it**: struck through twice where
  it was, underlined twice where it went. Under the `mac` target it takes its author's ink (Word for
  Mac draws a move in the colour its insertions take). FOP draws one rule, not two.
- **Word for Mac 16.115.3 drew every author's marks in one colour, B5082E,** in these probes; its
  balloons took the palette. Not followed: whether that is the build's rule or that machine's
  preference isn't known, and the earlier Word for Mac PDFs measured drew author inks.

How it is drawn: the preprocess step `RevisionsAsRuns` gives each revised run its ink and leaves a
marker at each change's start and end; the markers reach the FO as empty
`<fo:wrapper id="docx4j-revision-..." docx4j:anchor="true"/>`, the renderer reports each one's page
and line, and `ChangeBars` writes each page's bars as fixed containers in its overlay
(`docx4j-overlay-<page>`), so the body's layout is the one without them. On a renderer that reports
the lines of marked inlines (the docx4j FO renderer from r143, capability `anchor-lines`) there is no
marker in the FO at all: each change is `docx4j:change="<n>"` on its runs' inlines (a paragraph
mark's `docx4j:change-mark` on its block), the renderer reports every line a change is on, and the
bars follow a change over a page break and a header's change onto every page. Without that
capability the markers stand: a change over a page break is barred beside its first and last lines
only (report code `render.revisions.bar_partial`), and a header's or footer's bar is drawn on the
first page that shows it.

- **Underlines and strikethroughs are the font's.** Word puts an underline's top at the font's
  underline position and a strikethrough at its strikeout position, each as thick as the font says
  (12pt Liberation Serif: 0.72pt under the baseline and 2.40 above, 0.48 thick on 300 dpi dots).
  Where the renderer has the capability `decoration-rules` docx4j asks for them
  (`docx4j:decoration-rules="font"` on the root), and for two rules on a run whose decoration is a
  double one (`docx4j:text-decoration-style="double"`: a double strike, a double underline, and so
  moved text). `docx4j.convert.out.fo.decorationRules=renderer` keeps the renderer's own.

---

## Appendix: the `docx4j:` attributes

Written on the generated FO in the namespace `http://docx4j.org/fop/word-layout`, only when
Word layout is on, and read by the layout managers:

| Attribute | On | Meaning |
| --- | --- | --- |
| `docx4j:line-box` | paragraph block | the text box of a line (§2.1) |
| `docx4j:baseline` | paragraph block | the baseline within it (ascent + external leading) |
| `docx4j:line-rule` | paragraph block | `auto`, `exact` or `atLeast` (`w:lineRule`) |
| `docx4j:font` | run span | the document font, for per-run line sizing (§2.7) |
| `docx4j:label-ascent` | list item body block | the label's ascent (§2.8) |
| `docx4j:tabs`, `docx4j:tab-default`, `docx4j:tab-ind` | paragraph block | the resolved tab stops (§4.4) |
| `docx4j:tab` | `fo:leader` | this leader is a tab, to be sized during layout |
| `docx4j:space-shrink` | `fo:root` | `0` below compatibility mode 15 (§4.2) |
| `docx4j:tab-past-cell` | `fo:root` | `true` below compatibility mode 15: a tab may reach a custom left stop past its cell's edge (§4.4) |
| `fox:x-reference` | absolute `fo:block-container` | `column`: its x takes no float's intrusion (§9.2) |
| `fox:top-space` | absolute `fo:block-container` | the space-before its `top` stepped back over (§9.2) |
| `docx4j:hyphenation-zone` | `fo:root` | `w:hyphenationZone` in twips (§4.7) |
| `docx4j:hyphen-limit` | `fo:root` | `w:consecutiveHyphenLimit`, where it is not 0 |
| `docx4j:hyphenate-caps` | `fo:root` | `false` for `w:doNotHyphenateCaps` |
| `docx4j:no-tab-hang-ind` | `fo:root` | `true` for `w:compat/w:noTabHangInd` (§4.4) |
| `docx4j:justify-soft-return` | paragraph block | its soft returns end a justified line ([§4.2](#s42shiftreturn)) |

`WordLayoutFixups` also stamps hints of its own, without a namespace prefix (Xalan drops
the declaration when it copies a fragment in the XSLT pathway), and strips every one of
them before the FO reaches FOP; two on an `fo:table` are `docx4j-content-sized` (the
columns came from the content-based autofit pass, §6.3) and `docx4j-grid-shift` (the cell
margin the mode-14 grid edge was moved back by, [§6.1](#s61nested)).
