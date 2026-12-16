CHANGELOG
=========


Version 17.3.9
===============

Release date
------------

[]


Contributors to this release
----------------------------

Jason Harrop

arthrod (#709)

Claude Opus 5.5

Claude Fable 5.2


Changes in Version 17.3.9
--------------------------

### Behaviour changes
- PDF output of a document with tracked changes (the markup view, on the docx4j FO renderer) now has Word's change bar in the margin beside each changed line; `docx4j.convert.out.fo.revisions.changeBars=false` (or `FOSettings.setChangeBars(false)`) draws none, as before (CR-100).
- Where a docx states no document defaults (no styles part, or no `w:rPrDefault` / `w:pPrDefault`), PDF and HTML output now use Word 365's: 12 pt, 8 pt after, 1.16 lines, the theme's minor font (Aptos with no theme part). An element that is present but empty is unchanged (CR-085).
- A table in a docx with no table style at all (or no styles part) has cell margins of 10 twips left and right, as Word gives it, where it had Normal Table's 108 (CR-085).
- East Asian and right-to-left text set in a theme font (`minorEastAsia`, `minorBidi` and the major ones, which are also Word's defaults where a docx states none) now takes the Office theme's face for the document's `w:themeFontLang` where the docx has no theme part, as Word draws it (Yu Mincho, DengXian, Malgun Gothic, PMingLiU; Arial for Arabic and Hebrew under an Arabic or Hebrew bidi language); such a slot was empty and the text took a fallback face. Where `w:themeFontLang` names no East Asian language, new property `docx4j.fonts.defaultEastAsiaLanguage` (ja-JP unless set) chooses it, with a theme part too; a right-to-left or complex-script run whose theme font is empty is set in Times New Roman (CR-085).
- A PDF or HTML render no longer adds a styles part to a docx that has none; `MainDocumentPart.getPropertyResolver()` adds nothing until a style is activated through it (`activateStyle`), which adds the part. Other code that needs the part calls `getStyleDefinitionsPart(true)`.

### Styles
- Where no paragraph style is marked `w:default`, the default is the one named Normal (unless it is a custom style), as in Word; a `w:pStyle` naming a character or table style, or no style, gives the default paragraph style (CR-085).
- A table style named "Normal Table" with `w:customStyle="1"` applies as written; only a non-custom one is Word's built-in (108 twips). A table naming no style, where there is no default table style and no built-in Normal Table, has 10 twip cell margins.

### Table of contents
- Updating a TOC no longer gives each heading a new hidden `_Toc` bookmark every time, keeping the old ones: a heading keeps the bookmark the TOC being updated cites, its name and id. As in Word's "Update entire table", obsolete `_Toc` bookmarks, another TOC's, and bookmarks of other names are left alone (issue 708).
- A table of figures (`\c`) bookmarks its captions in the document; its entries cited a bookmark that was put in a copy of the caption, not the caption itself.
- New sample `BookmarksTocUnusedDeleter` removes the `_Toc` bookmarks nothing in the document cites, such as those an earlier docx4j left, or Word leaves when a TOC is deleted.

### PDF output
- A section's page border (`w:pgBorders`) is drawn, as Word draws it: every line style as its lines and gaps (the 3-D ones in their shades), from the text or the page's edge, around a header and footer unless the settings say not, on the pages `w:display` names, in front of or behind the text (`w:zOrder`); on the docx4j FO renderer, a continuous section's border on the pages its text starts. Art borders and the two waves are not drawn, and are reported as left out (`render.pageborder.unsupported`: a strict conversion stops on it); dot-dash styles are drawn dashed (`render.pageborder.approximate`). `docx4j.convert.out.fo.pageBorders=false` draws none, as before (CR-101).
- A font named 微软雅黑 is Microsoft YaHei: a header naming it so was drawn in a fallback face though the machine had the font.
- macOS's own faces which have no Microsoft-platform character map (Helvetica, Helvetica Neue, Times, Courier, Geneva, Monaco, Menlo, Lucida Grande, Futura, Gill Sans and more: 159 faces on macOS 26) are read, where each was "The font does not have a Unicode cmap table"; a document in Geneva was drawn in Arial on a Mac, one in Helvetica in Arimo. They are registered only where the FO renderer on the classpath loads such a font (Apache FOP to 2.11 does not, and would fail the conversion); new property `docx4j.fonts.PhysicalFonts.unicodePlatformCmap` (`true`/`false`) decides instead. macOS's Times and Courier stay unread: Word for Mac draws those two names in Times New Roman and Courier New. A font cache written by an earlier docx4j is discarded once.
- A numbering tab's leader is drawn in Arial (or its metric clone) in every document, as Word draws it; it kept the label's face unless the document itself named Arial.
- Arabic in Aptos (or any face whose name says nothing of its class) with no Arabic glyphs is drawn in Arial, or Times New Roman for a serif face, where the machine has them, as Word draws it: the class is read from the face itself. On a Mac it was SF Arabic, its words scattered along the line.
- Under the Mac target, the digits of a run with no `w:rtl` or `w:cs` in a right-to-left paragraph of an Arabic document stay as typed, as Word for Mac draws them: `docx4j.MicrosoftWindows.Region.Format.Numbers.NativeDigits` (a Windows setting; `National` by default) made them Arabic-Indic. The Windows target is unchanged.
- Under the Mac target (`docx4j.convert.out.fo.target=mac`) a single line is as tall as Word for Mac makes it: the font file's hhea box (ascender, descender and line gap), where Word for Windows takes the OS/2 usWin box. Palatino is 1.10 em (was 1.66), Book Antiqua 1.206 (1.243), Baskerville 1.146 (1.31); Geneva, Monaco, Avenir, Helvetica Neue, Didot, Hoefler Text and macOS's other faces have their own line whatever face draws them; a run naming Helvetica is 1.2 em (was Arial's 1.15). Arial, Times New Roman, Calibri, Aptos, Cambria and Office's other body faces do not move. The Windows target is unchanged.
- Under the Mac target, text drawn in a fallback face because the run's font lacks its script (Arabic in Aptos, drawn in Arial) takes the line of the face drawn (Arial's 23.0pt at 20pt, where it had Aptos's 24.4), as Word for Mac sets it. Arabic in a font no table knows takes Times New Roman or Arial by the class of the face the font is drawn in (an absent serif: Times New Roman, where it was the machine's first covering face), and under the Mac target Arabic in Helvetica is drawn in Times New Roman.
- Under the Mac target a font the run names keeps its own line where Word for Mac has it or downloads it from Office's cloud fonts (Segoe UI, Open Sans, Source Sans Pro, Roboto ...), whatever face docx4j draws it in; a line takes the height of the face drawn only where the font is one Word for Mac substitutes: an absent font that is not a cloud one, or one reached through `w:altName` (Myriad Pro with altName Segoe UI: Arial's line, 12.65pt at 11pt).
- Under the Mac target a font name written as a CSS list with a `w:altName` ("Helvetica, Arial, sans-serif", altName Helvetica) takes the alternate's line, as Word for Mac does: Helvetica's 1.0 em, not the 1.2 em of Helvetica named by the run.
- A line may break after an inline picture where a word follows it directly, as Word breaks it: a picture as wide as the text with a heading after it had the heading's first letter beside the picture, past the right margin, and the rest of the word on the next line.
- A floating table that opens its page is put where Word puts it: a negative `w:tblpY` takes it (and the page) up into the top margin, as far as the margin goes, where the offset was dropped; and a page-anchored table's offset is measured from the foot of a header taller than the top margin, where the stated margin made it as much too low.
- A header's or footer's wrapped shape placed on the page (compatibility mode 15): the region's own text keeps clear of it and the body ends where Word ends it - under a footer whose shape reaches its foot, a line or more short of the margin, where the body ran to the margin; a header's text goes below its shape, and the body below that.
- Tracked changes as Word prints them: `docx4j.convert.out.fo.revisions.colour=byAuthor` (or `FOSettings.setRevisionColour`) draws each author's insertions and deletions in that author's ink, Word's palette and order, and moved text struck through or underlined twice; the default, `fixed`, is the blue and red of every release. The change bars follow Word's place, width and extent, on the outside of facing pages (CR-100).
- Underlines and strikethroughs are placed and weighted from the font, as Word draws them, and a double strikethrough or double underline is drawn double, on a docx4j FO renderer that can (capability `decoration-rules`); `docx4j.convert.out.fo.decorationRules=renderer` for the renderer's own rule (CR-100).
- New property `docx4j.convert.out.fo.deviceResolution` (dots an inch; unset is 300): the device Word is taken to draw on. Word for Windows draws text at its size to the nearest dot of its default printer and inks a border in whole dots (10pt is 10.08 at 300 dpi and 9.96 at 600; a 3pt border 2.88 and 3.00); set to 300 or 600 (what Microsoft Print to PDF and most Windows machines are), a renderer with a paint grid paints the page on that device's dots. It moves no line: Word's line heights do not follow the printer, so `docx4j.fonts.wordLineMetrics.deviceGrid` is deprecated. `UnitsOfMeasurement.eighthsToGridPt` follows it. A tab leader's dots step on the device's dots as Word's do (Times New Roman 11: 2.88 pt at 300 dpi, 2.76 at 600; under the Mac target on no grid), on a renderer with `leader-grid`.
- Automatic (HTML) paragraph spacing in lists: it is kept between two different lists that follow one another, and dropped between the items of one list on each side by itself (an automatic space after beside a space before of 0 was kept, 14 pt between every two items), as Word sets them. Under the Mac target a list whose numbering restarts is a list of its own, as Word for Mac sets it; Word for Windows runs it on.
- A line of exact spacing has its baseline 0.8 of the way down it, whatever the face, as Word sets it; it was placed by the face's ascent and descent (Aptos 0.4 to 1.1 pt high, Courier New up to 2.4).
- A section's line grid (`w:docGrid` of type `lines` or `linesAndChars`) is honoured: lines of automatic or at-least spacing are set on the grid's pitch, their text in the middle of the line, as Word sets them (in table cells where the document sets `w:adjustLineHeightInTable`). Paragraph spacing given in lines (`w:beforeLines`, `w:afterLines`) is used where it is above 0, a line being 12 pt or the grid's pitch; the point values were always used.
- Text frames (`w:framePr`): one aligned to the bottom (`w:yAlign="bottom"`) is set at the foot of the page or of the margin (the margin where it states no `w:vAnchor`), where it was drawn at the top of the page or left in the flow; one with no width is placed by its `w:xAlign` as wide as its text; and a footer's or header's text-anchored frame of text is set on the next paragraph's line, as its page-number frame is, also where it states a width (its text wrapping inside) or a `w:y`; and on an FO renderer with `static-content-wrap` (docx4j-fo-renderer after 2.12-docx4j.3) the next paragraph's lines are narrowed beside such a frame where its `w:wrap` lets text beside it, as Word narrows them. Such a frame's paragraph keeps its space before inside the frame, one with `w:wrap="notBeside"` is a band of its own above the next paragraph, and the frame is measured from that paragraph's top border where it has one (CR-099). Text is not yet wrapped round a bottom-aligned frame.
- A line holding only a line break is as tall as the break's run makes it (taller or shorter than the paragraph's lines), and a paragraph holding only spaces, or only a line break, has the line of its paragraph mark, not of the run holding the spaces or the break, as Word sets them.
- `w:contextualSpacing` removes only the flagged paragraph's own spacing against a neighbour of its style: an unflagged paragraph before a flagged one keeps its space after, and an unflagged one after a flagged one keeps what its space before exceeds that paragraph's space after by, as Word lays them out; the whole gap was dropped when either had the flag.
- `w:contextualSpacing` reads through a table's cells as Word does: the paragraph before a table and the first cell's first paragraph, and a cell's last paragraph and the next cell's first, lose the space between them where they share a style; a row's last paragraph keeps its space unless its style is Normal (the style of the row's end mark, whichever style is the default); paragraphs either side of a table are no longer paired with each other.
- Headers and footers: `w:contextualSpacing` applies between their paragraphs, and a header's first paragraph loses its automatic space before (`w:beforeAutospacing`), as Word lays them out; the body under such a header no longer starts 10 or 14 pt low.
- A docx with no default paragraph style (its Normal not marked `w:default`) no longer loses the text of table-cell paragraphs that name no style, where the table's style formats text, the compatibility mode is below 15 and the document defaults state a size (CR-085).
- A font the document embeds, on a machine that hasn't installed it, is now measured where the PDF layout needs a width or a line height: a drop cap set in it floats beside its paragraph, where it was left on a line of its own, and list-label gaps, line boxes and table columns are measured in it rather than falling back (issue 709).
- Lines are laid out with each glyph's exact advance, as Word measures them (FOP rounded every advance to 1/1000 em, a few hundredths of a point over a line, either way), and a table cell's text measure is Word's, the column less its two margins (it was 0.024pt short). A line Word keeps whole by a hair is kept whole. Fonts with TrueType outlines; `docx4j.convert.out.fo.glyphWidths.exact=false` keeps the rounded advances.
- A document that prints its page count (NUMPAGES, SECTIONPAGES) counts the pages of the layout it prints: the first of the two rendering passes set the document in other fonts, and could print "Page N of 310" on a 311-page PDF.
- Tracked changes: what an insertion, deletion or move holds is read as part of its paragraph. A field inside one (PAGE, NUMPAGES, PAGEREF, STYLEREF) prints its value, not its stored result, as Word does; a page break inside one breaks the page; a line break no longer costs an extra line; a tab is positioned as a tab.
- Deleted text is set in its own run's font, size, caps and small caps, struck through, as Word draws it; it took the paragraph's font. The font report counts faces used only in deleted text.
- A STYLEREF in a header or footer naming a character style shows, page by page, the first text in that style on the page (`\l`: the last), or the last before it, as Word does; it printed its stored result on every page.
- A picture's wrap distance written as a small negative in unsigned form (4294967294) no longer pushes text 338,186pt away: a wrap distance is read as the signed value it is, and a negative one is none, as Word treats it.
- A fixed-layout table whose cells agree with one another and with the table's width on widths its grid doesn't have (a generator's stale `w:tblGrid`) is laid out on its cells, as Word does; with cell spacing, the columns are the cells and their spacing. A cell narrower than its margins keeps the grid.
- A large CMYK JPEG (as print workflows write them, with an embedded profile) is converted to RGB in one pass when PDF output resamples it, a few times faster than before: a 19-megapixel picture took 3.2 s each time it was drawn, now 0.7 s. Documents with such pictures render in a quarter of the time (one corpus document 43 s to 9 s).
- A table row that may not split (`w:cantSplit`) and is taller than the page is set as Word sets it below compatibility mode 15: whole, on a fresh page, running past the paper's edge (Word loses what falls beyond it); `docx4j.convert.out.fo.wordLayout.contentLoss=keep` divides it over pages instead. Either is logged. Needs docx4j-fo-renderer 2.12-docx4j.4.
- A table's repeated header row (`w:tblHeader`) is never divided between pages, even without `w:cantSplit`: one that doesn't fit at a page's foot moves whole to the next, as Word moves it, and one taller than the page is set as a row that may not split is. `docx4j.convert.out.fo.tables.headerRowKeptWhole=false` leaves header rows as before.
- A line break that clears floating objects (`w:br w:clear="all"` or `"right"`) sets what follows it below them, as Word does; the clear was ignored. `w:clear="left"` clears nothing, in Word as here. Needs docx4j-fo-renderer 2.12-docx4j.4.
- A paragraph holding only floating pictures before a line break keeps the line that break ends, as in Word; the line was lost, and everything after it sat a line high.
- In compatibility mode 15, a page's last line above its footnotes must fit by its whole height, the space its line spacing adds included, as Word fits it; below mode 15 by its text alone, as before. Needs docx4j-fo-renderer 2.12-docx4j.4.
- A table cell whose text is turned on its side (`w:textDirection`) and merged down several rows, or set in a row its neighbouring cells make tall, has its text set along the rows' height as Word does; it was measured by its own row's stated height, so the text broke a few letters, or a glyph, a line.
- A floating table whose anchor paragraph keeps its lines together (`w:keepLines`, as a heading does) splits at the page's foot as Word splits it; the anchor's keep had held the whole table together and moved it to the next page.
- Documents with Word's WordPerfect justification option (`w:wpJustification`) below compatibility mode 15 keep a justified line's last word where Word does (a line may run over by 3.9% of its width), squeezing letters as well as spaces; and a justified line may compress its spaces to 75% of their width, Word's floor (it was 75.5%). Both need docx4j-fo-renderer 2.12-docx4j.4.
- Touching tables (a table followed at once by another) are laid out as Word lays them out: as one table, the first's header rows repeated over the rest, one border between them and one grid uniting their columns, unless their style, floating position, direction or layout differ. A table whose rows inserted by tracked change read another layout than the rest is split there, as Word splits it. `docx4j.convert.out.joinTouchingTables=false` turns this off (CR-098).
- A fixed-layout table whose grid, cell widths and table width disagree (as a document compare leaves them, or two touching tables at different indents) is laid out on the columns Word draws. Each column is as wide as the cells ending on it need; a cell narrower than its margins is widened; the whole is narrowed or widened to the table's width. Until now such a table was drawn on its grid as written, which could be pages out. HTML output too. Tables with percentage widths are left as written. `docx4j.convert.out.resolveFixedGrids=false` turns this off.
- A page-anchored floating table too tall to fit below its position starts on the next page at that position and runs on over the pages after, as Word lays it out; it had stayed where its anchor fell, mid-page. `docx4j.convert.out.fo.tables.tallToNextPage=false` keeps it there (CR-032).
- The empty paragraphs after a floating table that leaves room beside it, where the table stays in the flow, lie beside it as in Word instead of below it (6705 to Word's pages; CR-032).
- A page number in Word's own page-number frame in a header or footer (what Insert Page Number writes: a `w:framePr` anchored to the text) is set on the next paragraph's line at the frame's position, as Word sets it, and takes no height; it had a line of its own at the left, which made a footer a line taller and the body a line shorter on every page (CR-099).
- A header's or footer's DOCPROPERTY, TITLE, SECTION, formula and IF fields print their values, as Word evaluates them there on every page; they printed what the file stored. A property the document lacks prints Word's "Error! Unknown document property name." and is reported. A field over PAGE or NUMPAGES keeps its stored result, as does a date property or a statistic such as `Pages` (Word writes those itself). PDF and HTML; `docx4j.convert.out.fields.headerFooterEvaluated=false` writes them as stored (CR-099).
- A page-anchored floating table that is tall by what its cells hold (wrapping paragraphs, bulleted lists, spacing), rather than by its rows' stated heights, is found too tall for its page and starts the next page at its position, as Word lays it out; it was taken to fit, and drawn where it stood with the page's text pushed off it (CR-032).
- A floating table that a document compare left with rows kept and inserted by turns is split there, as Word splits it on opening the document, into tables at the same position, each on its own cells' columns; Word places them as page-anchored tables are placed, and draws touching ones anchored to the text over one another. A tracked change of a table's properties alone, which Word drops on opening, no longer splits a table (CR-032).
- Where a table row splits at a page's foot, the last paragraph kept on the page must fit with its space after, as Word lays it out; the line went on the page if its text fitted, a line more than Word's (CR-032).
- Conversions on several threads at once measure text correctly. They shared each font, and measuring a character recorded it in the font's subset without a lock, so a conversion could read another character's width (wrong table columns, letter-spacing or tab leaders) or skip a table's autofit or a floating table altogether. Since 17.0.5.
- A table's own outer border no longer draws over a cell's border on the table's edge: where the table states a double border and each cell a single one, the cells' single rules are drawn, as in Word; the table's double frame was drawn and pushed the text down. A row starting or ending with empty grid columns (`gridBefore`, `gridAfter`) takes the outer border on its outermost cells.
- A picture positioned on the page goes to the page its paragraph's first line goes to; where that line moved to the next page, the picture could be drawn on the page before, over another.
- Arabic text in a font with no Arabic glyphs is drawn in Arial (a sans-serif font) or Times New Roman (a serif one) where the machine has them, as Word substitutes; another installed Arabic face was taken first (SF Arabic on a Mac).
- A `w:cr` that ends or opens a paragraph has the empty line a `w:br` has there, as Word draws it; a heading ending in one was a line short.
- In a table cell, a paragraph holding only page breaks (which Word ignores there) keeps its empty line; it had no height, and the cell's text started a line high.
- A list label wider than its hanging indent, followed by a tab: only the first line's text moves to the next tab stop; the lines after it stay at the left indent, as Word sets them (the whole paragraph had moved to the stop).
- A list label wider than its table cell stays on one line, as Word draws it; it had wrapped at a space, its second line over the paragraph's.
- A paragraph's line-spacing multiple is applied to each of its lines as Word applies it, whichever run a line takes its size from: a 1.15 paragraph mostly in superscript had every line at 1.77 (the multiple read back as line height over line box). Needs docx4j-fo-renderer 2.12-docx4j.4.
- A paragraph at more than single line spacing which holds an inline picture among its text no longer has the spacing multiplied by the picture's height: the line after the picture's is an ordinary line below it, as in Word (it was 9 pt too low under a 72 pt picture at 1.15 lines, 61 pt at double spacing). Needs docx4j-fo-renderer 2.12-docx4j.4.
- A wrapped picture or shape anchored in a paragraph with space before it is placed where Word places it, on the docx4j FO renderer: it stood that space too high (the space-before was stepped back over twice).
- A wrapped picture, shape or text box placed from its paragraph, with no room for text beside it, is kept on its page as Word keeps it: moved up to end on the body's foot in mode 15, on the paper's edge below it, its anchor staying where it is; a wide square text box is an obstacle the lines go below, as a shape is. Needs docx4j-fo-renderer 2.12-docx4j.5 (`obstacle-keep-on-page`); `docx4j.convert.out.fo.floats.wideBoxAsObstacle=false` turns the box part off; a box with room for text beside it is kept so too (`narrowBoxAsObstacle=false` leaves it as before).
- A shaded text frame anchored to the text (`w:framePr w:vAnchor="text"`, text allowed beside it) is placed at its `w:y` with its exact height; it had stayed in the flow, a line high.
- A shape or text box with a relative size (`wp14:sizeRelH`, `sizeRelV`: a share of the page, the margin box or a margin) is drawn at that size, not its stored extent; a share written as a percentage ("40%") is read, where it was 0.
- A text box that resizes to fit its text (`a:spAutoFit`) and is stored taller than its text is drawn as tall as its text, its last paragraph's space after included, as Word draws it; it was only ever grown.
- A wrapped picture, shape or text box running past the paper's right edge is moved left onto the paper, as Word moves it (not past the paper's left edge); it was drawn where placed, off the paper.
- A wrapped picture placed above its paragraph and starting in the side margin keeps only the part that reaches into the text from the paragraph's lines (for a tight or through wrap, its outline's part); its whole width was kept clear, so the lines beside it started too far in.
- A paragraph's leading spaces after an anchored picture or shape are kept, as Word keeps them; they were dropped.
- A paragraph of inline pictures whose last tabs wrap to a second line gives that line a text line's height, as Word does; it took the pictures' height, and everything after it stood that much too low.
- A page-anchored text frame whose paragraphs share a border takes the border with it; an empty bordered box was left in the text, pushing it down.
- A floating table nested in a table cell is placed its offset below the cell's top, the cell's paragraphs that fit above it there, as Word places it; it was drawn at the cell's top.
- Empty paragraphs after a floating table lie beside it whatever their indents, as Word lays them; indents that left them too little room put them below the table.
- Pictures, shapes and text boxes anchored in one paragraph are painted in Word's order (those behind the text first, then by `relativeHeight`); they were painted in reverse, so a header's background band hid the text boxes on it.
- A picture, shape or text box that Word wraps square in a header's or footer's table cell has the cell's text laid round it, as Word lays it, on a renderer that lays static content's lines round a marked container (docx4j-fo-renderer's `static-content-wrap`); the text ran under it.
- Two floating tables in a table cell, the second at the right, are set side by side at the cell's top, as Word sets them; the second was set below the first, and past the cell's edge.
- From compatibility mode 15, a picture or shape in a header or footer that Word wraps square, with room beside it, has the header's or footer's text laid round it, as Word lays it, on a renderer that does that (docx4j-fo-renderer's `region-lines-wrap`); the text ran under it.
- A justified line takes its next word only where its spaces would stretch at most 25%, measured on the glyphs' exact advances, as Word does; the renderer's rounded widths had a word fit, or not fit, by a hair. Needs docx4j-fo-renderer 2.12-docx4j.4 (`exact-advances`).
- Tracked changes: the number of a list paragraph whose mark is inserted is drawn in the revision's ink and underlined, and one whose mark is deleted struck through, as Word draws them; it was drawn as the list level has it.
- Tracked changes by author, `target=mac`: moved text is green, as Word for Mac draws it (as on Windows); it took its author's ink.
- Tracked changes: a PAGE, NUMPAGES or SECTIONPAGES field in an insertion keeps its own colour and isn't underlined, and in a header or footer a deleted PAGE or NUMPAGES prints the page and the page count, in its own colour, struck through, as Word draws them; the number took the revision's ink and line from the text around it, and a deleted NUMPAGES printed its stored count ("Page 5 of 2").
- Tracked changes: a deleted PAGE, NUMPAGES or SECTIONPAGES field in the body, and a deleted SECTIONPAGES anywhere, prints its stored result as deleted text, as Word does; a deleted PAGE in the body printed the page it fell on.
- A shape filled with a CMYK JPEG picture draws the picture; it was left empty.

### HTML output
- Touching tables are written as one `table` where Word draws them as one, as for PDF: one grid uniting their columns, the first's header rows in `thead` and the second's borders on its own cells. The same property turns this off (CR-098).
- A table's outer border is written on its edge cells only, as for PDF, so a cell's own border there is the one drawn.

### Markdown
- Importing Markdown, two tables in a row get an empty paragraph between them, its mark hidden as Word's own HTML import writes it, so no empty line shows. Word read them as one table, since they share a style (CR-098).

### Other
- `PropertyResolver` no longer throws `ConcurrentModificationException` when a style is added, holding the styles list's monitor, while another thread first gets the package's resolver.
- The Getting Started guide's HTML is no longer in `docs/`; it is published at https://www.docx4java.org/docx4j/Docx4j_GettingStarted.html (the docx, Markdown and PDF stay).

### Fonts
- A CJK font a document names natively (`ＭＳ 明朝`, `ＭＳ ゴシック`) takes Word's line height for it, as under its English name (MS Mincho, MS Gothic); its lines were the substitute face's own height in PDF output.
- New property `docx4j.fonts.PhysicalFonts.additionalDirectories`, off by default: further directories to find fonts in, such as Word for Mac's own (its Calibri, Cambria and Aptos are inside the application, where docx4j doesn't look). Licensing of fonts that come with an application is yours to check; see its documentation.
- Font discovery is deterministic. A family found in more than one place (docx4j's font jars, installed copies, a variable font) takes all its faces from one source: the one with the most of the four faces Word uses, then docx4j's jars before installed copies (`docx4j.fonts.preferInstalled=true` reverses that), then by path; each such family is logged at INFO. Until now which copy was used turned on the order the file system listed its folders in, so one document could render differently on two machines with the same fonts, and a family could mix copies.
- Of several faces registered under one name, the plainest is chosen by the face's own style and weight, and Adobe's `-It` files (Source Sans 3 Italic) are recognised as italic: Source Sans 3, a stand-in for Segoe UI, was set in its italic.
- A right-to-left or complex-script run (`w:rtl` or `w:cs`) is drawn at `w:szCs`, with `w:bCs` and `w:iCs`, in PDF and HTML output, and an empty right-to-left paragraph is as tall as its mark's `w:szCs`; these were not read, and such text took `w:sz`, `w:b` and `w:i`.
- Complex script, as Word draws it: a right-to-left or complex-script run (`w:rtl` or `w:cs`) is 10 pt where nothing states `w:szCs` (the run, its styles or the document defaults), whatever `w:sz` says; an empty paragraph whose mark says `w:rtl` or `w:cs` has the line of the mark's complex-script font; and a list label in a right-to-left (`w:bidi`) paragraph is drawn with the complex-script font, `w:szCs` and `w:bCs` of its level or mark. Measured on Word for Mac.
- A font the machine lacks and no table knows is set in Cambria where its fontTable entry says `w:family="roman"` or it has no entry, else in Calibri, as Word draws it: `w:pitch` and `w:panose1` are not read, so a `modern` entry is Calibri whatever its pitch (it was Courier New, 28% wider), as is a name with "Mono" in it (it was a monospaced stand-in); a list of families written as the name (`"Calibri", Arial, sans-serif`) is one name, not a list. Measured on Word for Mac.
- A font Word downloads from Office's cloud fonts (Roboto, Open Sans, Georgia Pro and the rest of its catalogue) is not a font it cannot find: where the machine lacks the file it is drawn in a stand-in of the face's own class (Arial's for a sans, Times New Roman's for a serif, Courier New's for a monospaced face, Calibri's for a script or decorative one), and not in Cambria or Calibri by its fontTable entry; under the Mac target (the property `docx4j.convert.out.fo.target`) whatever its `w:altName` says, under the Windows target after the `w:altName`. A list of families written as the name (`Roboto, sans-serif`) names its first family, as Word reads it. Left as they were, measured: Lato, Source Sans Pro, Gill Sans MT, Haettenschweiler and Agency FB (narrow or condensed faces no stand-in of their class is closer to), East Asian and complex-script families, and a family whose class the catalogue does not give and docx4j's own names do not know.
- Word's own substitutes for two font names, where the machine lacks the font: Stencil Std is drawn in Impact and Kaiti TC (also under its own name, 楷體-繁) in Microsoft JhengHei (its Latin too, on JhengHei's line), as Word for Mac draws them (`Mapper.addWordNameSubstitutes`); both were Calibri. On a section's line grid, a line of an East Asian face taller than the grid's pitch keeps its height, where it took a second grid line.
- A symbol (U+2190 to U+2BFF, such as a bullet's U+25CF) the font's face lacks is drawn in the font's `w:altName` face where that has it (a bullet in Noto Sans Symbols with altName Calibri: Calibri), and under the Mac target a serif face's is drawn in Times New Roman, as Word for Mac draws them; both were Segoe UI Symbol, whose line is taller.


### Bump deps

    org.docx4j:docx4j-fo-renderer ................................   2.12-docx4j.3 -> 2.12-docx4j.5

Version 17.3.8
===============

Release date
------------

6 December 2026


Contributors to this release
----------------------------

Jason Harrop

Nicolas Velin (NSV) (#705)

lbindels (#706, #707)

ai-github (#378)

baudinseb (#141)

Claude Opus 5.5

Claude Fable 5.2


Changes in Version 17.3.8
--------------------------

### Bump deps

    org.docx4j:docx4j-fo-renderer ................................   2.12-docx4j.2 -> 2.12-docx4j.3
    org.docx4j.org.apache:xalan-interpretive, xalan-serializer ...   11.0.1 -> 11.0.2
    com.google.guava:guava (docx4j-documents4j-local, -remote) ...   32.0.1-jre -> 33.8.0-jre (GHSA-xxph-c9ww-hj94)

### Headline
- **Document comparison as Word compares** (docx4j-diffx, CR-096). Paragraphs are paired as Word pairs them, tables compared row by row and cell by cell, words and punctuation marked as Word marks them, and moved text written as a move (`w:moveFrom`/`w:moveTo`), as Word's Compare writes it with Moves on. Inserted and deleted content (notes, embedded objects, charts, SmartArt, equations) is kept whole, so accepting or rejecting the changes keeps it, and defects that made Word refuse a redline are fixed. A compare that fails throws. New: `Differencer.setCompareMoves`, `Differencer.setCompareTarget(CompareTarget.MAC)` (Word for Mac's redline) and `Differencer.addComposedParts`.
- **A document that lost its whole PDF or HTML now converts** (CR-089). What fails to convert (a paragraph, table, content control or drawing, a preprocess step) is left out and reported, the rest converted: new property `docx4j.convert.out.errorHandling` (`best-effort`, the default, or `strict`) and `FOSettings`/`HTMLSettings.getReport()`. Dozens of the causes are fixed too, found in real documents: a page size or margin with a value missing, default styles with no name, unreadable SmartArt caches, metafile bitmaps, paragraphs of thousands of line breaks, relationship cycles, linked pictures fetched with no timeout.
- **Read as Word reads it** (CR-089): measures written as universal measures (`10mm`, `12pt`), `xsi:nil` ignored, a strict document's `start`/`end` tabs and borders, a part named but missing from the zip (loaded with no content, saved without it), a footer saved with a header's root, a main part at the package's root, and content nested up to 512 elements deep (the limit was 256).
- **Fields' numbers and dates as Word writes them** (CR-089): a numeric picture's sections, its `#` and its sign; the document's own decimal and list separators; a formula's decimals; a date's day and month names in the field's own language.
- **PDF layout**: paragraph and table borders as wide as Word lays them out, and `w:between` drawn; a paragraph whose mark is hidden runs on into the next, as Word sets a run-in heading (CR-092); pictures and text boxes anchored to a paragraph placed and clipped as Word places them (#705); on macOS, a font family's bold and italic faces found (CR-093, CR-094). The docx4j FO renderer is 2.12-docx4j.3, with the fork's fixes fop/CR-055 to CR-069.

### Behaviour changes
- Fields: a numeric picture's `#` with no digit is a space and a negative sign comes before the first digit; numbers are read and written in the document's own symbols (`docx4j.Fields.Numbers.Symbols` overrides them); a formula with no picture has its operands' decimals; a field marked `w:dirty` is evaluated, not painted from its cached result.
- PDF output: a linked picture (`a:blip r:link`) is not fetched unless `docx4j.convert.out.images.fetchLinked=true`; a picture positioned from its paragraph is measured from the paragraph's top; a coloured metafile bitmap drawn with SRCAND over nothing is drawn nearly black, as Word draws it.
- Data binding: an `od:RptPosCon`'s `position()` and `last()` count only the repeat instances which are shown, so a list whose last item is hidden no longer ends with its separator (CR-097). A bind.xslt of your own keeps the old count unless it calls `BindingTraverserXSLT.repeatPositionConditionHolds`.
- Text model and inspector: a table cell's text is read in its table's context, and the inspector reads properties through `PropertyResolver` (CR-050).
- docx4j-core no longer carries its repackaged subset of Guava (`org.docx4j.com.google.common`), nor depends on checker-qual or error_prone_annotations: user code which imports that subset should be changed to depend on Guava.

### Data binding
- Without the reverter, a repeat item whose conditions are all false leaves no empty paragraph (issue 707), and a bound url holding `&` or `<` becomes a hyperlink (PR 378).

### Other
- A consolidated mail merge makes one section for each record, not one more (PR 141).
- One `PropertyResolver` shared by threads finds a style added while another thread resolves; add it holding the styles list's monitor.
- `ProtectDocument.restrictFormatting` keeps and locks a style in use whose id isn't its name; `TrackedChanges` accepts and rejects two moves sharing one range; `[Content_Types].xml` lists only the parts a save writes.


See https://github.com/plutext/docx4j/blob/0b115cc95a7adeed3b646aaa004ba251cc836d20/CHANGELOG.md for details.


Version 17.3.7
===============

Release date
------------

28 November 2026


Contributors to this release
----------------------------

durbacken (#704)

Jason Harrop

lbindels (#703)

Claude Opus 5.5, Fable 5.1, 5.2


Changes in Version 17.3.7
--------------------------

### Bump deps

    org.docx4j:docx4j-fo-renderer ................   2.12-docx4j.1 -> 2.12-docx4j.2
    org.docx4j.org.apache:xalan-interpretive .....   11.0.0 -> 11.0.1
    org.docx4j.org.apache:xalan-serializer .......   11.0.0 -> 11.0.1

### Headline
- **DrawingML and VML shapes, WordArt and SmartArt are drawn in PDF and HTML output, as Word draws them**: shapes, groups and canvases with their text; pictures' effects, frames, 3-D and colour adjustments; text effects; VML shapes, text boxes, groups and WordArt; SmartArt from the drawing Word saves with it, or laid out on 99 of Word's 176 layouts. Drawing needs docx4j-chart-render on the classpath; what isn't drawn as Word draws it is logged with a code (`render.*`). CR-080 to CR-086, CR-090.
- On the docx4j FO renderer 2.12-docx4j.2 (the default), drawings also wrap and are placed as Word places them: text on both sides of a square-wrapped picture, top-and-bottom wraps, header and footer shapes, watermarks against the margin, text effects on body text.
- `docx4j.jaxb.mc.preferChoice` now defaults to `wps wpg wpc`, so a shape's DrawingML is drawn rather than its VML fallback (HTML too); set it empty for the old behaviour.
- New API: `org.docx4j.model.shapes` (`ShapeGeometry`, `ShapeText`, `VmlShapes`, `VmlGeometry`, `WordArtText`), docx4j-chart-render's `ShapeDrawer` and `Effects`, and `DiagramCache.write`, which gives a SmartArt diagram docx4j made the drawing Word saves with it.

### PDF output
- various improvements in addition to those above

### Reading documents
- A document with emoji loads on the fast path: Word's `mc:AlternateContent` in an emoji run's properties had forced the slow path (10x on a large document) and a warning per run. The schema admits it in run properties, and the load resolves it as Word does (the first Choice Word understands, else the Fallback; docx4j had taken the Fallback). CR-091.
- A SmartArt's drawing part reads as its drawing. **API change:** `DiagramDrawingPart` is now `JaxbDmlPart<CTDrawing>` (`org.docx4j.dml.diagram2008`); its `getJaxbElement()` had thrown `ClassCastException` (CR-082).

### Traversal
- `TraversalUtil`'s reflective fallback walks a class's first list of child elements in schema order, never a list-valued attribute (whose empty list was saved as `attr=""`); the pick had changed between JVM starts. Issue 704.

### Data binding
- Binding is faster on data with many repeated items: an XPath no longer builds a fresh model of the whole custom XML part each time (a 619-line invoice: 33 s to 13 s). After changing a part's DOM in place, call its `discardCacheXPathObject()`. Issue 703.
- An XPath whose prefix is bound to a namespace URI not starting with a letter (SharePoint's GUID namespaces) works; it had thrown. Issue 105.

### Anonymiser
- A field instruction Word splits across runs (`w:instrText`) is scrubbed as one; an argument in a later run had been kept as if it were the field's keyword (an `XE` index entry's text survived).
- A section's header and footer references are kept; every one had been removed, leaving the headers and footers unreferenced and no page with any.


See https://github.com/plutext/docx4j/blob/394cf02c81e0ce4a85c6da4e8de602ec81f34101/CHANGELOG.md for details.


Version 17.3.6
===============

Release date
------------

8 November 2026


Contributors to this release
----------------------------

Jason Harrop

Claude Opus 5.5

Claude Fable 5.1


Changes in Version 17.3.6
--------------------------

### Bump deps

    org.docx4j:docx4j-fo-renderer ................   2.11-docx4j.8 -> 2.12-docx4j.1
    org.apache.xmlgraphics:batik-* ...............   1.19 -> 1.20
    org.apache.xmlgraphics:xmlgraphics-commons ...   2.11 -> 2.12

### PDF output
- The FO renderer moves to the Apache FOP 2.12 line (docx4j-fo-renderer 2.12-docx4j.1), and Word-style layout now lives in the renderer itself.
- Floating tables and text boxes are placed as Word places them.
- Bordered paragraphs, `w:numId 0` indents, hanging indents beside anchored objects, and rows that keep with the next follow Word's rules.
- Legacy check boxes (`FORMCHECKBOX`) are now drawn (`PP_PDF_FORM_CHECKBOXES`, on by default).
- A WMF or EMF picture holding Chinese, Japanese or Korean text no longer breaks PDF output.

### Loading
- **Behaviour change:** a package Word opens only through its repair prompt is now refused, naming the problem:
  - duplicate zip entries
  - more than one main document relationship
  - a relationships part in the wrong namespace
  - an `External` main relationship beside an internal one

  `RepairMode.WORD` (`docx4j.openpackaging.load.repair=word`) reads such packages as Word's repair does, and `RepairMode.ALL` adds docx4j's own repairs. `OpcPackage.getLoadFindings()` reports what was repaired.
- A damaged part no longer aborts the load. A broken relationships part keeps what precedes the break (a save is refused unless repairing), and a broken custom XML store reads as absent.
- Unusual main-part shapes read as Word reads them: `mc:AlternateContent` or another element as a part's root, a child given twice (joined or merged), and an undeclared `mc:Ignorable` prefix.
- **API note:** with the new `load(File|InputStream, LoadOptions)` overloads, a literal `null` as `Docx4J.load`'s second argument needs a cast.

### Reading documents
- A `w:br` outside a run is read as Word reads it, with all the text kept.
- An element Word doesn't know no longer loses what it holds.
- An unmodelled extension in a content control's properties no longer leaves the document unread.

### A main document part that could not be read
- PDF, HTML and text output now name the part and the reason, instead of a `NullPointerException` or empty text.

### Text extraction
- Under `fields: update`, a property field with no value reads as Word's does, and a LISTNUM in a header, footer or note keeps its stored result.
- A styles, numbering or settings part that can't be read is read as absent and reported (`part.not_read`).
- New `default_language` option for casing All Caps text, and `profile: word-text` writes list labels.

### Saving
- A save gives each paragraph and table row a unique `w14:paraId` where one is missing or repeated (`docx4j.save.paraIds=false` turns it off).
- `w:stylePaneFormatFilter` keeps all its attributes. **API change:** `CTSettings.getStylePaneFormatFilter()` now returns `CTStylePaneFilter`.
- `mc:AlternateContent` follows Word: with no Choice Word understands and no Fallback, neither branch shows, and the understood-namespace set is now the one Word was measured to use.

### Markdown
- New `setAddressComments(true)` writes each block's address before it as an HTML comment.

### Java 25
- docx4j sets its own XML element-depth limit (256, `docx4j.xml.maxElementDepth`). Java 25's default of 100 made deeply nested documents unreadable.

See https://github.com/plutext/docx4j/blob/df0e4177bde6f406ddd505fadf38c626e633cce7/CHANGELOG.md for details



Version 17.3.5
===============

Release date
------------

1 November 2026

Contributors to this release
----------------------------

Jason Harrop

Cristian Vat (#702)

berse2212 (#701)

Claude Fable 5.1

Claude Opus 5.5


Changes in Version 17.3.5
--------------------------

**Bump deps**

   commons-codec:commons-codec ......................... 1.19.0 -> 1.23.0
   org.apache.commons:commons-collections4 .............   4.5.0 -> 4.6.0
   org.apache.commons:commons-lang3 .................... 3.20.0 -> 3.21.0
   org.slf4j:slf4j-api ................................. 2.0.18 -> 2.0.20
   org.slf4j:jcl-over-slf4j ............................ 2.0.18 -> 2.0.20

**Fields as Word computes them** (CR-067). One field evaluator now sits behind FieldUpdater, mail merge, text
extraction and PDF/HTML output, and covers most of Word's fields, each checked against Word 365:
- dates and document information, REF and NOTEREF, formulas (`=`), IF, COMPARE and SET;
- LISTNUM, AUTONUM and SYMBOL, NUMWORDS, FILENAME and more.

FieldUpdater updates every field it can, as Word's Update All does, and leaves locked fields alone. Mail merge
handles SKIPIF, NEXT/NEXTIF, MERGEREC/MERGESEQ, ASK and FILLIN, and fills ADDRESSBLOCK and GREETINGLINE. An
INDEX can be generated from the document's XE entries. A package can carry its own time zone for the dates
it shows.

**Text extraction closer to what the page shows** (CR-069, CR-070).
- All Caps text comes out in capitals, as Word displays it.
- A drop cap is joined to its word.
- Markdown writes superscripts and subscripts as `<sup>`/`<sub>`.
- The `word-text` profile reproduces Word's own Save As plain text.
- Tracked-change and comment dates are the author's local time, as Word shows them.
- A host reading embedded objects itself can choose which ones the text includes.
- The inspector writes a readable Markdown report (`InspectionReport`). It also flags numbers the plain text
  fuses together (`1.3161.335`), and attribute values Word would read differently from how they're stored.

**Content control data binding** (CR-054, CR-058, CR-063).
- Placeholders follow Word: they are kept, and taken from the glossary.
- Dates are formatted as Word formats them.
- A stale `storeItemID` is repaired as Word repairs it.
- A binding's own prefix mappings are respected.

**Safer with untrusted documents** (CR-056, CR-057).
- Script links (`javascript:`) are no longer written as links in HTML, PDF or Markdown.
- Style IDs are escaped in HTML's CSS.
- An altChunk's HTML no longer fetches remote or local resources.

**PDF and HTML output.**
- The FO renderer is 2.11-docx4j.8: thin borders show in Okular and Evince, and SVG external references are
  refused.
- Fixes for symbol-font bullets drawn as `#` (#701), line breaks in footnotes, borders inside content
  controls, pictures with shadows, and spacing where a section changes its number of columns.
- A font cache that can't be written no longer breaks every PDF conversion.
- HTML draws underline styles, Word's highlight colours and `<sup>`/`<sub>` elements, and gives
  tracked-change dates in the author's local time.
- Chartex charts in xlsx files have their size again.

**Manual redline to tracked changes** (CR-068). `ManualRedline.toTrackedChanges` turns text struck through by
hand into real tracked deletions, so Accept All and Reject All work on it. Optionally, underlined or coloured
text becomes tracked insertions. It is opt-in, and `preview` shows what it would do first.

**Read and written as Word does** (CR-059 to CR-066).
- On/off values such as `w:val="off"` (which Apache POI writes) were read as on; they are now read as Word
  reads them. Colour names, and decimal or out-of-range numbers, are handled likewise; out-of-range values
  are reported with a warning.
- A part that couldn't be read is no longer silently replaced by an empty one when you edit it.
- Adding a run, table or property object in the wrong place now fails at once, with a message saying where
  it belongs, instead of producing a file Word calls unreadable.

**Upgrade notes.**
- An altChunk's HTML no longer fetches what it refers to; `docx4j.altchunk.html.fetch=true` restores that.
- Setting `docx4j.model.datastorage.BindingHandler.dateTimeZone` alone no longer converts a bound date; use
  `setBoundDatesConvertedAsWord(true)`.
- `createImageInline` now escapes its alt text itself: pass the text as is.
- `FieldUpdater` updates more field types than before; `FieldUpdater.only(names)` narrows it.
- `TblFactory.createTable` rejects a cell width over 32767 twips.

Plus many smaller fixes (#78, #236, #244, #256, #277, #572, #585, #634, #697).

See https://github.com/plutext/docx4j/blob/4a10eed5b40b0bc5c56382738d7e4d672b537ada/CHANGELOG.md for details



Version 17.3.4
===============

Release date
------------

22 October 2026


Contributors to this release
----------------------------

Jason Harrop

Claude Opus 5.5

Claude Fable 5.1


Changes in Version 17.3.4
--------------------------

**Text model and inspector** (CR-046, CR-050).
- A new package, `org.docx4j.model.text`, gives a document's text in accepted, original or CriticMarkup views, paying
  special attention to the areas which trip up other extraction systems (which include bound content controls,
  `altChunk`s, and `mc:AlternateContent`). `TextUtils` is deprecated in its favour. Markdown export now writes the text
  model, and HTML export marks tracked changes.
- The inspector reports where a document's text diverges from what a person sees: white or tiny text, glyph swaps,
  hidden content in HTML chunks, and the text pictures draw, with counts an extraction can carry in its metadata.

**Alternate content read as Word reads it** (CR-051, CR-052, CR-049). Block, row and cell level `mc:AlternateContent`
is admitted everywhere the schema allows and resolved on load as Word does, or kept whole in `preserve` mode
(`docx4j.jaxb.mc.onLoad`), which will become the default at 17.4.0.

**HTML chunks as Word reads them** (CR-053). HTML, XHTML and MHT chunks are parsed by jsoup with the CSS Word applies
and written without the XML declaration Word refuses. The text model and the converter read them through
ImportXHTML, and the inspector reports what their styles hide.

**Packaging.** `docx4j-bundle` gains diffx, digsig and markdown. A second fat jar, `docx4j-bundle-extras`, carries PDF output. The zip distributions end at 17.3.3.

Plus miscellaneous fixes.

See https://github.com/plutext/docx4j/blob/7ee783b729c56488062b52fefc10d1651e7f1f3e/CHANGELOG.md for details


Version 17.3.3
===============

Release date
------------

16 October 2026


Contributors to this release
----------------------------

Jason Harrop

Claude Opus 5.5


Changes in Version 17.3.3
--------------------------

Chart support - creating/editing/rendering - in xlsx/docx/pptx; see https://github.com/plutext/docx4j/blob/VERSION_17_3_3/docs/Docx4j_GettingStarted.md#charts

org.docx4j.model.revisions.TrackedChanges: list, accept and reject tracked changes in every story.
See https://github.com/plutext/docx4j/blob/VERSION_17_3_3/docs/Docx4j_GettingStarted.md#tracked-changes-accept-and-reject

PDF via XSL FO improvements; uses docx4j-fo-renderer 2.11-docx4j.7 (was .6)

Miscellaneous:

- docx4j-export-fo-fonts-theme2023 adds Intos Narrow, a metric clone of Aptos Narrow (Excel 365's
  body font), which mapped to Arimo before. 

- New docx4j.properties setting docx4j.dcterms.write (default false): true sets dcterms:modified
  to the current time on save, and dcterms:created on a new document. 

- New org.docx4j.model.color: theme colours resolved as Office draws them - DrawingML colours and
  transforms, WordprocessingML theme attributes, SpreadsheetML theme/tint/indexed

- The legacy PDF converter is gone: docx4j-legacy-service is no longer released (17.3.2 is its
  last version), and Docx4J.pdfViaLegacyConverter() and EXPORT_LEGACY_CONVERTER_DETECTED are
  removed; for PDF use docx4j-export-fo, documents4j or Microsoft Graph, and for a TOC's page
  numbers docx4j-export-fo. 

- docx4j-digsig: BouncyCastle 1.78.1 to 1.86

For more details, see https://github.com/plutext/docx4j/blob/62d1b2fd2f131c65dc60ed323714f44771e3e0a3/CHANGELOG.md


Version 17.3.2
===============

Release date
------------

9 October 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5.1 and Opus 5.5


Changes in Version 17.3.2
--------------------------

Digital signatures (new module docx4j-digsig, formerly Plutext DigSig):

- Sign a docx, pptx or xlsx (XML-DSig, XAdES-EPES or XAdES-T, SHA-256 by default) so that
  Word, Excel and PowerPoint report a valid signature; validate signatures made by Office
  or by docx4j. 
- Documentation: docs/docx4j_DigitalSignatures.docx (the user guide: signing, visible
  signatures in Word and Excel, validation, trust checking, limitations, test certificates)
  and docs/DigitalSignatures.md (the per-format support statement and what was checked in
  Office).
- docx4j-core: a part class that lives in another module is now found through the
  PartProvider service (org.docx4j.openpackaging.parts.PartProvider, uses/provides) instead
  of Class.forName; docx4j-digsig provides the signature parts.  The module-info also
  declares `uses` for MetafileSvgProvider, without which that lookup failed on the module
  path.

PDF via XSL FO:

- docx4j-fo-renderer 2.11-docx4j.6 (was .5): the hooks the rules of this release need, including
  for section columns of unequal width
  
- for other improvements, see  https://github.com/plutext/docx4j/blob/8faf6e356c399b077890f34251d17746c88442d4/CHANGELOG.md
  

Version 17.3.1
===============

Release date
------------

7 October 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5.1 and Opus 5.5


Changes in Version 17.3.1
--------------------------

Property resolution:

- PropertyResolver applies a table style, and the conditional formats a paragraph is under

PDF and HTML output table formatting improvements, including:

PDF via XSL FO: numerous formatting improvements, some available only via 
docx4j-fo-renderer 2.11-docx4j.5

- On a docx4j FO renderer that measures header and footer heights itself (capability
  measured-region-extents, fork CR-018), docx4j asks it to and skips its own pre-pass over the
  headers and footers, about 7% faster
  (docx4j.convert.out.fo.measuredRegionExtents=false keeps the pre-pass).

- A REF or PAGEREF field whose bookmark the document no longer has prints Word's error text, as
  Word's PDF export does ("Error! Bookmark not defined.", "Error! Reference source not found."),
  where it kept the result the field cached (docx4j.convert.out.fo.fieldErrors=cached for that).

PDF output through the XSLT pathway (FLAG_EXPORT_PREFER_XSL) works again on the docx4j FO
  renderer: its FO left the fox namespace of fox:gsub-features undeclared, and the export failed
  (17.3.0).

Miscellaneous other improvements.  For details, please see https://github.com/plutext/docx4j/blob/2de765a77c9c5ef51c33e45e802f8fb8e2dc1272/CHANGELOG.md


Version 17.3.0
===============

Release date
------------

2 October 2026

Contributors to this release
----------------------------

Jason Harrop
Claude Fable 5.1, with Opus 5.5 

Changes in Version 17.3.0
--------------------------


New org.docx4j.fonts.FontEmbedder:
- embeds a TrueType font file in a docx as Word does
  (obfuscated part, the w:font entry with the w:sig Word needs before it draws in an
  embedded font, w:embedTrueTypeFonts).

- subsets : EmbedPolicy AS_WORD (the default:
  a subset when w:saveSubsetFonts is set and fewer than 32 distinct characters of the face
  are used, else the whole font), WHOLE and SUBSET. 

PDF via XSL FO:

- docx4j-export-fo now depends on the docx4j FO renderer (org.docx4j:docx4j-fo-renderer,
  2.11-docx4j.2 on Maven Central since 2 October 2026) in place of Apache FOP 2.11, which
  stays supported: exclude the renderer and add Apache's fop to go back
  (docx4j-export-fo/README.md has the recipe).

- PDFs are a fraction of their 17.2.x size on the docx4j FO renderer: every font is now
  subset. (On Apache FOP nothing changes.) 

- Cropped pictures are drawn cropped, as Word draws them (a:srcRect, v:imagedata's crop)
  
- Pictures are resampled as Word's PDF export resamples them (above 300 ppi at the size shown,
  to 200 ppi; JPEGs re-encoded at quality 75), so a PDF with large pictures is much smaller.
  docx4j.convert.out.fo.images.resolution property (word, document, high-fidelity, or a ppi) or
  FOSettings.setImageResolution changes it. 

New org.docx4j.model.images.CompressPictures: Word's Compress Pictures on the docx package itself.


Version 17.2.1
===============

Release date
------------

26 September 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5.1, with Opus 5 on the Getting Started assessment.


Changes in Version 17.2.1
--------------------------

Anonymiser (org.docx4j.anon, CR-019):

- The anonymiser is now part of docx4j-core; com.thedeanda:lorem is gone. 
  docx4j-docx-anon is no longer released (17.2.0 is its last version); depend on docx4j-core instead.
  The CLI is java -cp ... org.docx4j.anon.AnonymizeCli.

- pptx and xlsx are supported. 

PDF via XSL FO:

- The docx4j FO renderer, org.docx4j:docx4j-fo-renderer (an upstream-tracking fork of
  Apache FOP 2.11 with the fixes docx4j has found in FOP and the hooks for the Word layout
  rules), is released: 2.11-docx4j.1 on Maven Central. 
  
  No compelling reason to switch yet though; Apache FOP 2.11 stays the default
  dependency of docx4j-export-fo; the switch is planned for 17.3.0. 
  
  To use the fork now,
  depend on org.docx4j:docx4j-fo-renderer-core:2.11-docx4j.1 in place of
  org.apache.xmlgraphics:fop and exclude Apache's fop from docx4j-export-fo (the two must
  never share a classpath; FopCapabilities warns when they do). docx4j-export-fo/README.md has the recipe.


The 17.2.0 warning "N byte(s) after the zip end of central directory record" fired on
  every package larger than 64K, because the count was wrong. Diagnostic only: no
  package was altered either way.

  
Various other improvements and fixes; for details, see https://github.com/plutext/docx4j/blob/1779e60d2b46723179b84141d71b0c8166194055/CHANGELOG.md



Version 17.2.0
===============

Release date
------------

21 September 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5.1 supervising Opus 5.


Changes in Version 17.2.0
--------------------------

For details, see https://github.com/plutext/docx4j/commit/409aade38ed5b9854415131ffe0d47bdbe5522ef

Markup compatibility :

- TraversalUtil visits ONE branch of each mc:AlternateContent by default - the branch
  docx4j draws - so a Word 2010+ text box's paragraphs are visited once, not once as
  the wps shape and again as its VML fallback. A walk that edits the tree asks for
  every branch with the new McMode.ALL (a constructor and visit overload, or
  CallbackImpl.setMcMode).
  This is the one behaviour change a user's own callback can notice; a callback that
  edits must opt in.
  
- The selection rule lives in one place, org.docx4j.jaxb.McSelection

- The default preference stays the Fallback

- Load keeps mc:AlternateContent wherever Word writes it. The load-time preprocessor now resolves the
  element only for a parent it does not keep, with a warning naming the parent.

Packaging:

- A package docx4j creates is a Word 365 document to Word: its settings part carries
  compatibilityMode 15 and the five other compat settings Word 365 writes for a new
  document (overrideTableStyleFontSizeAndJustification, enableOpenTypeFeatures,
  doNotFlipMirrorIndents, differentiateMultirowTableHeaders,
  useWord2013TrackBottomHyphenation), in Word's order. Until now only the first of those
  was written and no mode, so Word opened the document in compatibility mode as a Word
  2007 document, with that mode's layout rules. Any theme year is consistent with mode 15.
  DocumentSettingsPart.setCompatibilityMode and setCompatSettingsAsWord365 are public.

- WordprocessingMLPackage.createPackage adds a theme part, as Word does for every
  document it creates: its own document defaults reference the theme fonts, and until
  now there was nothing for them to resolve against. Which theme is
  docx4j.fonts.defaultTheme's to say.

Pagination (CR-012):

- New org.docx4j.model.pagination.Paginate: lays the document out with FOP (docx4j-export-fo
  on the classpath) and reports which page each paragraph of the main document part starts
  on, keyed by w14:paraId (PaginationMap); paginate() also rewrites the document's
  w:lastRenderedPageBreak markers at paragraph boundaries, as Word records its last
  rendering, assigning paraIds where missing. 
- markers inside paragraphs that span pages, at the character where the new page
  begins (the run split there, as Word does); PaginateSettings.lineBreaks (default on)
  turns it off. The offsets come from run anchors the exporter writes ("r-" + paraId +
  "-" + the run's offset in the paragraph's text, on its fo:inline).  

List numbering: refactored and extended

OpenDoPE XHTML binding:

- Spec working draft published; see https://github.com/plutext/docx4j/tree/VERSION_17_1_1/docs
- The XHTML importer's FormattingOption for runs, paragraphs and tables can be set in
  docx4j.properties (docx4j.model.datastorage.BindingTraverser.XHTML.RunFormatting,
  .ParagraphFormatting, .TableFormatting); binding previously always ran with the
  importer's default.  Under CLASS_TO_STYLE_ONLY the CSS wrapper derived from the content
  control's rPr/pPr is no longer generated.  Fonts need docx4j-ImportXHTML 17.3.4+.
- BindingHandler.setXHTMLImporterCustomizer: a hook invoked on each XHTMLImporterImpl
  immediately before convert, for any other importer setting, per content control.

Schema improvements, including the Excel 2010 and 2013 extensions of [MS-XLSX])

HTML export improvements 

Markdown export improvements

Fonts:

- New optional jar docx4j-export-fo-fonts-theme2023 carries Akasia and Intos Display, OFL
  clones of Aptos and Aptos Display drawn to their metrics; use this if you
  can't install Microsoft's Aptos font download 

- The Office theme docx4j supplies to a document with no theme part is now Word 365's
  Aptos Display / Aptos, not Office 2007's Cambria / Calibri; docx4j.fonts.defaultTheme
  takes 2023 (the default), 2013 or 2007. 
    
- Every jar on the classpath with a fonts/ folder is discovered, not only the first;
  on a headless deployment - the stock ubuntu, debian, fedora and alpine images ship no font
  files at all, so the jars are the whole supply - Times New Roman, Arial and Courier New (or
  Calibri and Cambria) have no metric substitute.
  
- HTML: a run's span names the document font first, then the family of the physical font this
  machine mapped it to, then the generic class - font-family: 'Calibri','Carlito',sans-serif; -
  as Word's own HTML and every browser stack expect, and never nothing: the reader's browser is
  not on the server.  
  
- IdentityPlusMapper (the default) is the mapper to use everywhere, Windows or not: measured on
  three real-document corpora in six font environments it is ahead of BestMatchingMapper in every
  one.  BestMatchingMapper is kept for compatibility; the samples and the Getting Started guide,
  which recommended it for Linux, now say so.
  
FontsAnalysis:

- FontsAnalysis.usage(pkg) says what a document uses each font for - characters and runs by
  script and by face, over the body, headers, footers, notes and comments - by asking the
  selector which font each character goes to.
  
- FontsAnalysis.analyse(pkg) reports, per font the document uses and in order of the text it
  carries: what it is used for, what docx4j draws it with and why, a grade (EXACT, NEAR, CLASS
  or NONE), what the font table says about the machine that saved the document (embedded;
  w:panose1 and w:sig, which Word reads off the font file; a name-only or w:notTrueType entry,
  which says it had no such font; or no entry at all), and what to do about it - which font to
  install, or which clone and which docx4j font jar or distribution package carries it.  As
  text, as JSON, and from a command line: java org.docx4j.fonts.FontsAnalysis in.docx
  [--jars-only] [--json].  FontEnvironment asks the same of another deployment's fonts: this
  machine's, the docx4j font jars alone (issue #695), or a directory's.
  
- A conversion via XSL FO says what it made of the document's fonts, once: one line per
  document font naming what it is drawn in, how close that is and what to do about it - INFO
  where the font itself, its embedded form or a metric clone draws it, WARN otherwise with the
  action in the line.  docx4j.fonts.report.log=summary (the default) | full | off.  
  
PDF via XSL FO:

- Two FO renderers are supported: Apache FOP 2.11 (the default dependency, unchanged) and
  a new docx4j FO renderer, org.docx4j:docx4j-fo-renderer, an upstream-tracking fork of
  Apache FOP 2.11 carrying the fixes docx4j found in FOP (not yet released). 
  FopCapabilities probes which is present, logs one line naming it.
  
- Layout improvements

Property resolution improvements

Other improvements and fixes, including:

- docx4j now deletes the image files a conversion writes to java.io.tmpdir (where it put
  one per picture per run, and never removed it); for HTML and fo output, which point at
  those files, they are registered with File.deleteOnExit() instead. Images written to an
  imageDirPath you named are untouched. New property
  docx4j.convert.out.images.deleteTemporary (default true) opts out.
  

Version 17.1.0
===============

Release date
------------

7 September 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5.1 supervising Opus 5.

Changes in Version 17.1.0
--------------------------

Labeled 17.1.0 because:

- New public surfaces: 
  - two new exported packages (org.docx4j.org.apache.poi.hwmf and .hemf), MetafileRenderer, the parts' toSVG/toPNG API, 
  - Docx4J.updateToc and FLAG_EXPORT_UPDATE_TOC
  - CompatibilityOptions. 
- Dependency changes: wmf2svg is gone from docx4j-core; batik-svggen and batik-gvt are added to docx4j-export-fo; the module descriptors changed accordingly. 
- Substantial improvements to PDF via XSL FO, including default behaviour changes

Further substantial improvements to PDF via XSL FO - far too many to itemise here, but
includes tab support and better handling of text boxes etc etc.  Each rule, with the
Word measurement behind it, is in docx4j-export-fo/docs/word-layout-rules.md; the
document settings it depends on are in docx4j-export-fo/docs/word-layout-settings.md.
Every rule which changes the default output has an opt-out property, documented in
docx4j-samples-resources/src/main/resources/docx4j.properties and in
word-layout-rules.md section 1.5.
Many fixes in other parts of docx4j to achieve this.

Apache POI 5.5.1's HWMF/HEMF (WMF/EMF/EMF+ parsing and Graphics2D rendering) repackaged
into org.docx4j.org.apache.poi.{hwmf,hemf}, and wired into the PDF and HTML output (CR-011
phases 1 and 2)
- docx4j wmf2svg dependency is dropped

WMF, EMF and EMF+ pictures are now drawn, in pure Java, as vectors: docx4j replays the
metafile's GDI records (repackaged Apache POI HWMF/HEMF) onto Batik's SVGGraphics2D and puts
the SVG in an fo:instream-foreign-object.  Their text stays text in the PDF, so an equation
or chart preview is searchable.  Inline, anchored and VML w:pict pictures alike; the
ImageMagick and transparent-placeholder fallbacks now apply only to a metafile the
renderer cannot draw (CR-011 phase 2)
- FOP could not paint SVG at all: batik-gvt was excluded from docx4j-export-fo's
dependencies, so an fo:instream-foreign-object holding SVG came out blank.  Restored
- an embedded object's preview picture (w:object/v:shape/v:imagedata - an Equation Editor or
MathType equation, an embedded workbook or Visio drawing, an OLE icon) is now rendered, as
Word draws it.  Neither FO exporter matched w:object before, so the preview was dropped
unless the document wrapped it in w:pict; the HTML exporters gain it too (CR-011)

HTML output:
- WMF, EMF and EMF+ pictures are now drawn: as an inline <svg> where the image handler
embeds images in the document (a data URI handler, and docx4j-export-fo is on the classpath
for the SVG generator), otherwise as a PNG put through that same handler.  Until now the
<img src> named the .wmf/.emf, which no browser shows (CR-011 phase 2)

Other:
- loading: malformed nesting (a w:r or a w:p directly inside a w:r) now *splits* the outer
run rather than flattening its content into it, so each nested run keeps its own w:rPr and
the lone-space runs between words survive
- loading: the zip-bomb guard's FileTooLargeException (total uncompressed size over
docx4j.openpackaging.package.MAX_UNCOMPRESSED_SIZE.unzip.error) is no longer wrapped as "Error
processing zip file (is it a zip file?)", which hid the cause: a real 668KB docx whose EMF images
unpack to 95MB trips the 50MB default
- Docx4J facade: Docx4J.updateToc(pkg[, skipPageNumbering]) updates a document's table of
contents in place (returning false if it has none), and Docx4J.FLAG_EXPORT_UPDATE_TOC does
it as part of toPDF/toFO (with page numbers) or toHTML (without)



Version 17.0.5
===============

Release date
------------

5 September 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5.1

Changes in Version 17.0.5
--------------------------

Build:
- docx4j now builds on Microsoft Windows (in addition to Linux, OSX)

PDF via XSL FO - layout now follows Word's rules by default:
- line breaking, line height and placement, tab stops, paragraph spacing at page, section
and table-cell edges, footnotes, list labels, tables, columns and kerning now follow the
rules Word applies, measured against Word 365.  docx4j.convert.out.fo.wordLayout=false
restores plain FOP layout; docx4j.convert.out.fo.wordLayoutFixups=false skips only the Word
spacing rules applied to the generated FO 
- custom FOP layout managers (package org.docx4j.fop.wordlayout, see
its README-word-layout.md)
- hidden text (w:vanish) is not rendered and takes no space, as Word prints it; set
docx4j.convert.out.printHiddenText=true to render it (PDF and HTML).  New
DocumentSettingsPart.getCompatibilityMode()

Fonts (PDF):
- Consolas and Lucida Console are monospaced now (Cousine or Liberation Mono), instead of
falling back to a proportional font in which nothing aligned
- substitutes added for Tahoma, Verdana, Trebuchet MS, Segoe UI (and Light), Arial Black,
Gadugi, Helvetica (and Neue), Georgia, Garamond, Book Antiqua, Palatino Linotype, Bookman Old
Style, Calibri Light, Arial Narrow and Century Gothic, each chosen by measuring advance widths
- a font with no metric-compatible clone takes a substitute of its own class, and the run
font selector picks, per script, one which can render the text (new FontFallback); a script
the fallback lacked came out as boxes
- a font docx4j used was not always declared to FOP, which then set that text in a default
font ("Font ... not found. Substituting with any"); and a family whose faces all report one
name (URW Gothic, Nimbus Roman) could resolve to a bold italic

docx4j-export-fo on the module path:
- xml-apis:xml-apis:1.4.01, pulled in through batik-dom, duplicates the JDK's javax.xml,
org.w3c.dom and org.xml.sax packages, so --add-modules ALL-MODULE-PATH failed with a
ResolutionException (split package against java.xml) unless the consumer dropped that
jar.  Excluded now (not needed on Java 11+); output is identical.

Table of contents page numbers (TocGenerator.updateToc / generateToc):
- page numbers were read from FOP's page viewport key ("P95"), which is only sequential
while FOP never lays a page out twice; with the Word layout managers FOP restarts pages, so
a contents entry could say 95 for page 5.  The key is now resolved to the viewport's page
number (the formatted number where it is numeric, as Word shows it) once the whole area
tree is read, since the links are the contents entries themselves, met before the pages
they point to.

Math:
- tracked changes inside equations no longer lose content (issue 348):
Word wraps math run content in w:ins/w:del inside m:r, which the JAXB model rejected - the
wrapper AND its m:t were silently dropped at load, so a load/save round trip emptied the
equation.  Modelled now (new wml CT_MathRunTrackChange); MathML/HTML/PDF/LaTeX output
shows the accepted-revisions view (ins included, del excluded; rendering deletions is
deferred).  See docs/developer/change-requests/CR-010-math-tracked-changes.md


Version 17.0.4
===============

Release date
------------

2 September 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5, Opus 4.8

Changes in Version 17.0.4
--------------------------

OpenDoPE:
- the default binding traverser is now BindingTraverserNonXSLT (fastest in benchmarks; feature
parity with the XSLT pathway as of this release).  To restore the previous default, set
docx4j.model.datastorage.BindingHandler.Implementation=BindingTraverserXSLT
- od:RptPosCon now evaluates positions per repeat occurrence, so the same repeat control can be
used twice in one paragraph; expanded repeats are tagged with a new od:RptOcc param (issue 690)
- a binding inside a repeat can now address a specific item of the repeated collection using a
position function predicate at the repeat step, eg .../ranks[last()]/rank (discussion 691);
a numeric predicate (eg [1]) still means the current instance
- cloned xpath ids now include the repeat occurrence, so two occurrences of the same repeat
control no longer overwrite each other's entries in the xpaths part (which mis-bound the
earlier occurrence where the copies' bindings had been edited to differ)
- OpenDoPEHandler's StAX preprocessing path now recurses into replacement content, so nested
constructs (eg a condition inside an expanded repeat, or nested repeats) are processed as they
are in the default path; previously a false condition inside a repeat leaked its content
- OpenDoPEReverter: two occurrences of the same repeat whose expansions are immediately adjacent
(eg copy-pasted repeat rows in a table) are no longer merged on revert (uses od:RptOcc); a repeat
instance whose template control can't be found is now left alone instead of nulling content
- BindingTraverserNonXSLT and BindingTraverserStAX now implement od:RptPosCon (previously only
the default BindingTraverserXSLT did), and now bind run-level sdts whose content is runs directly;
SdtStAXHandler handles sdts in hdr/ftr/footnote/endnote, no longer NPEs on unknown contexts,
and its element context stack is now per-instance (was static, so shared across threads)
- BindingTraverserNonXSLT/StAX text binding now routes through ValueInserterPlainText like the
XSLT pathway: the sdtPr's w:rPr is applied to generated runs (was lost), an empty result restores
the placeholder, a custom inserter set via BindingHandler.setValueInserterPlainText is honoured,
and tbl/tr-shaped bound sdts are rebuilt (were silently left unbound); date (w:date) and
checkbox (w14:checkbox) content controls are now bound too (previously XSLT-pathway only);
picture binding now preserves the authored drawing where it contains an a:blip (just the image
rel is replaced), and od:Handler=picture (incl. width=) is supported; XHTML import
(od:ContentType=application/xhtml+xml, via ImportXHTML or altChunk fallback) and Flat OPC
injection (od:progid=Word.Document) are now supported too; sdtPr hygiene matches the XSLT
pathway (hyperlink content strips w:dataBinding/w:text for Word 2007, restored placeholders get
w:showingPlcHdr for RemovalHandler, w:placeholder stripped), and the XPath result cache is now
used by all implementations; see docs/developer/change-requests/CR-001-binding-traverser-parity.md

Security:
- OpenDoPEHandler now rejects a cyclic or dangling OpenDoPE condition graph (a <conditionref>
referencing its own condition directly or transitively) with a Docx4JException, instead of
recursing until a StackOverflowError killed the binding thread; DoS via a crafted .docx bound by
Docx4J.bind() (GHSA-qw8x-rxfh-9qqq)

PDF and HTML export:
- the default export pathway (FLAG_NONE) is now the visitor (non-XSLT) implementation, for both
docx->PDF (via XSL-FO) and docx->HTML; it reached feature parity with the XSLT pathway in this
release (see the FO/HTML exporter parity change requests).  To restore the previous default, pass
Docx4J.FLAG_EXPORT_PREFER_XSL to toPDF/toFO/toHTML
- the non-XSLT FO/HTML exporter no longer logs "Need to handle org.docx4j.wml.Drawing" for every
image (the w:drawing wrapper is now matched as a no-op, as w:tr/w:tc already were); output is
unchanged, and a spurious debug-only "NOT IMPLEMENTED" node next to each image is gone
- docx->HTML now emits equations as native MathML out of the box — on BOTH the visitor (default)
and the XSLT pathways — via a new Apache-licensed Java converter
(org.docx4j.convert.out.mathml.OmmlToMathML), no longer requiring Microsoft's non-redistributable
OMML2MML.XSL.  On an unsupported construct it falls back to the equation's text.  (The XSLT
pathway calls it through XsltHTMLFunctions.convertMathML; to use OMML2MML.XSL instead, see the
comments in docx2xhtml-core.xslt.)  See docs/developer/change-requests/CR-007-math-omml-mathml.md
- docx->PDF (via XSL-FO) now renders equations too: the exporters emit the OmmlToMathML MathML in
fo:instream-foreign-object, rendered by the jeuclid-fop plugin (a new ~540 KB Apache-2.0 dependency
of docx4j-export-fo; the rest of its tree is already present).  Works on both FO pathways; if the
jeuclid jars are excluded, equations fall back to text rather than failing.  See
docs/developer/change-requests/CR-008-math-pdf-fo.md

New module docx4j-markdown:
- markdown import (markdown->docx: real heading/quote/code styles, real numbering, GFM tables,
real footnotes, task lists, YAML front matter; no HTML detour) and export (docx->markdown,
CommonMark+GFM, incl image extraction and a tracked-changes option); remote images are never
fetched.  Facade hooks Docx4J.fromMarkdown/toMarkdown (docx4j-markdown must be on the classpath).
See docs/developer/change-requests/CR-005-markdown-import-export.md and the module README
- TeX math: $...$ / $$...$$ (and \(..\), block \[..\]) translated to native OMML equations in
both directions, for a published LaTeX subset (frac, scripts, sqrt, sum/int with limits,
left/right delimiters, text/mathrm, aligned, matrix/pmatrix/bmatrix, boxed, accents,
underbrace/overbrace, overset/underset, greek + common symbols).
Equations outside the subset never disappear: they fall back whole to their literal source and
are reported via an issue listener.  See docs/developer/change-requests/CR-006-markdown-math.md
- export: effective-rPr baselines are now cached per paragraph style and runs without their own
rPr skip property resolution entirely (a 1MB document exports ~2.5x faster)
- imported tables now carry explicit equal gridCol widths (split of the section's writable
width), so they render via the PDF/HTML pathways (see the AbstractTableWriter fix)

docx4j-bundle:
- the shaded ("fat") jar now actually contains the JAXB runtime: docx4j-JAXB-ReferenceImpl was
declared test scope, so the fat jar carried the jakarta.xml.bind API but no implementation, and
standalone use failed (eg "Couldn't get [Content_Types].xml from ZipFile"); stray module-info
descriptors are now also excluded from the shade

PDF/HTML output, tables:
- a w:gridCol with no w:w (legal; Word tolerates it) NPE'd AbstractTableWriter.createColumns,
so the whole table was silently dropped ("Cannot convert org.docx4j.wml.Tbl") by both PDF
pathways and HTML; a missing width is now treated like the no-tblGrid case
- ParagraphStylesInTableFix no longer clobbers the document's overrideTableStyleFontSizeAnd
Justification compat setting before reading it: it captured the live CTCompatSetting, then wrote
"1" into that same object, so a document that set the flag to 0 lost table-style font-size/
justification primacy in tables (eg a 12pt Normal wrongly beat a table style's size)

Fields:
- DateFormatInferencer now accepts ISO 8601 input (yyyy-MM-dd, yyyy-MM-dd HH:mm:ss, and the
'T' date-time forms) in both locale modes — what programmatic callers send first
- a \@ date switch on a value in no recognised date format NPE'd in DateFormat.format; per the
spec the switch now has no effect (value passes through unchanged, with a warning)

Packaging:
- new ImageJpegXrPart for JPEG XR / HD Photo (.wdp, image/vnd.ms-photo): Word writes such parts
itself (the pre-effects original of an edited picture) and keeps an inserted .wdp as-is; these
loaded as plain BinaryPart with an ERROR logged (issues 560, 693)

RelationshipsPart:
- adding n relationships was O(n^2) (two full scans of the existing rels per add, in getNextId
and addRelationship); occupied ids are now tracked in a set guarded by the live list's identity
and size, so list-level mutations are still detected.  Measured: importing a document with
20k hyperlinks dropped from ~3.9s to ~50ms.  If you renumber EXISTING rel ids in place, call
resetIdAllocator() (as before); it also invalidates the cache

PropertyResolver:
- a style added to the styles part after the PropertyResolver was constructed is now found
(previously it was silently invisible to style resolution); new refresh() method for picking up
a modified or removed style

PDF/HTML output:
- General Punctuation (curly quotes, dashes, the ellipsis etc, U+2000-U+218F, and likewise
U+2C00-U+2EFF) now always stays in the run's own font; previously, where the font lacked (or
couldn't be checked for) the glyph, it was set in a symbol font.  Symbol substitution still
applies to the symbol blocks U+2190-U+2BFF (arrows, dingbats, misc symbols etc)

PDF output, visitor pathway (the new default; explicitly Docx4J.FLAG_EXPORT_PREFER_NONXSL):
- content which the visitor exporter silently dropped is now output: w:softHyphen,
w:noBreakHyphen, w:cr, right-aligned w:ptab, and deleted text (w:delText, marked red
strike-through as in the XSLT pathway); inserted text (w:ins) is now marked blue underlined;
force-page-count is now set on each page-sequence (no unexpected blank pages before an
odd/even-page section starts), and the docx4j.convert.out.fo.hyphenate property is honoured
- paragraph borders and shading are now rendered by the visitor exporter: the border/shading
containers created by the Containerization preprocess were traversed transparently, so paragraph
top/bottom borders were always dropped (left/right were kept, which looked worse), merged shading
lost its margin fix (white strips between shaded paragraphs), and run borders (w:bdr on adjacent
runs) disappeared
- footnotes and endnotes are now rendered by the visitor exporter (previously the reference marks
AND the note bodies were silently dropped): fo:footnote with the note body at the page bottom plus
the separator rule, superscript endnote references, and the Endnotes block at the end of the flow
- the visitor exporter now builds paragraph blocks with the same code as the XSLT pathway, fixing
several drifted-copy defects: empty paragraphs no longer collapse to zero height (and take the
paragraph mark's font), paragraph-mark w:sz contributes to line height, list items get the same
fo:list-block structure and attribute placement, and tab leaders/spaces are rendered in the run's
font rather than the renderer default; an image inside a hyperlink no longer NPEs (visitor
pathways, PDF and HTML)
- visitor pathways (PDF and HTML) now render only the mc:Fallback of an mc:AlternateContent, as
the XSLT pathways do (previously both the Choice and the Fallback were traversed); a textbox
hosted in v:rect (or any other VML shape) is now found, and VML with neither textbox nor image
(eg a v:rect o:hr horizontal rule) no longer NPEs the conversion
- PDF output (both exporters): a wrapped VML textbox whose style has no
mso-position-vertical-relative no longer NPEs in FOPictWriterFloatUsed (the VML default, "text",
now applies), so simple inline textboxes render instead of producing nothing
- with the above, the visitor exporter reaches feature parity with the XSLT exporter, and
generates FO roughly an order of magnitude faster in benchmarks; it is now the default (see
"PDF and HTML export" above; Docx4J.FLAG_EXPORT_PREFER_XSL restores the XSLT pathway).
See docs/developer/change-requests/CR-002-fo-exporter-parity.md

HTML output, visitor pathway (the new default; explicitly Docx4J.FLAG_EXPORT_PREFER_NONXSL):
- run spans are now inside their p element again (a 17.0.1 regression put them next to it)
- content which the visitor exporter silently dropped is now output: w:softHyphen,
w:noBreakHyphen, w:cr, and deleted text (w:delText, marked span class="del"); inserted and moved
text (w:ins/w:moveTo/w:moveFrom) is now marked with the ins/del spans as in the XSLT pathway,
and the move range markers no longer emit stray anchors
- the visitor exporter now builds paragraphs and runs with the same code as the XSLT pathway,
fixing several drifted-copy defects: paragraphs always get their style-tree class (previously
only with direct pStyle), style-based numbering and numbering indentation are honoured, empty
paragraphs no longer collapse (nbsp), a w:p in an HTML_ELEMENT list sdt becomes an li, run spans
are composed rather than nested (rPr css + font selection + default character style class in one
span, adjacent identical spans merged), and the mapTo=id bookmark contract works
- sdts now dispatch through SdtWriter in the visitor pathway, so tag handlers registered via
SdtWriter.registerTagHandler (TagSingleBox borders/shading divs, SdtToListSdtTagHandler ol/ul
lists, custom handlers) apply there too; previously they were silently ignored under
FLAG_EXPORT_PREFER_NONXSL
- footnotes and endnotes are now rendered by the visitor exporter (previously the reference marks
AND the note bodies were silently dropped): numbered references with bidirectional anchors, and
the footnotes/endnotes divs at the end of the body
- the visitor exporter now honours userBodyTop/userBodyTail (well-formed markup), emits the XHTML
doctype and the docx4j.Convert.Out.HTML.OutputMethodXML choice, and shares the XSLT pathway's
<head> builder; a document containing a VML textbox no longer fails the whole conversion
(WRONG_DOCUMENT_ERR)
- both HTML pathways: div.footer now gets its print CSS when the document has a footer but no
header (hasDefaultFooter was computed from hasDefaultHeader in both copies of the head builder)
- with the above, the HTML visitor exporter reaches feature parity with the XSLT exporter, and
generates HTML roughly an order of magnitude faster in benchmarks; it is now the default (see
"PDF and HTML export" above; Docx4J.FLAG_EXPORT_PREFER_XSL restores the XSLT pathway).
See docs/developer/change-requests/CR-003-html-exporter-parity.md

HTML output, XSLT pathway:
- w:noBreakHyphen now outputs the actual U+2011 non-breaking hyphen; previously the character
reached the output double-escaped, as the literal text &amp;#8209;


Version 17.0.3
===============

Release date
------------

18 August 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Opus 5

Changes in Version 17.0.3
--------------------------

PDF/HTML output:
- a PAGE, NUMPAGES or SECTIONPAGES field is now rendered in the font which applies to it. 
- digit-based non-Latin page number formats are now honoured: w:pgNumType w:fmt of thaiNumbers,
hindiNumbers, decimalFullWidth(2) and decimalZero now yield the corresponding digits (previously
all fell back to Latin "1, 2, 3")

Font selection improvements

Font memory management improvements
- loaded Typefaces are no longer retained for the life of the JVM.  They are now held only in
GlyphCheck's cache (weak keys, soft values), not also on PhysicalFont
- our copy of FOP's MultiByteFont no longer loads glyph bounding boxes at all. 


Version 17.0.2
===============

Release date
------------

27 July 2026

Contributors to this release
----------------------------

Jason Harrop

Claude Opus 5

Changes in Version 17.0.2
--------------------------

Dependencies:
- org.glassfish.jaxb (jaxb-runtime, jaxb-core, txw2) versions are now managed in the parent pom, so
our modules no longer resolve different versions of them, which was a dependency convergence error
for consumers.
- flatten-maven-plugin 1.7.3 -> 1.8.0. Earlier versions ignored our exclusions when writing the
published poms, so those poms declared dependencies we deliberately exclude: commons-logging (we use
jcl-over-slf4j), and batik-gvt and batik-extension in docx4j-export-fo.
- MOXy on the module path: docx4j-copy and docx4j-generated-objects now exclude
org.glassfish.jaxb:jaxb-core, so it no longer reaches you via our published poms. It defeated the
exclusion docx4j-core has had since 17.0.0, because our poms list transitive dependencies directly.
com.sun.xml.bind:jaxb-core, which MOXy needs, contains the same packages, so with both present a
consumer resolving all modules (eg --add-modules ALL-MODULE-PATH, jlink, jpackage) failed at
startup with "java.lang.module.ResolutionException: Modules com.sun.xml.bind.core and
org.glassfish.jaxb.core export package org.glassfish.jaxb.core.v2.runtime.unmarshaller". Building
docx4j from source was never affected. 

With the above, what you resolve from our published poms now matches what we resolve when building.

Fonts:
- variable fonts (eg Fedora's google-noto-vf NotoSans[wght].ttf) no longer fail to load with an
AssertionError from GlyphPositioningTable.DeviceTable. The GPOS anchor reader was measuring device
table offsets from the wrong origin, so it read garbage; only visible when running with -ea.
See issue 686.
- one unreadable font file no longer aborts discovery of all remaining fonts; it is logged (with its
name, as WARN) and skipped.  See issue 686.


Version 17.0.1  (use 17.0.2 instead)
===============

Release date
------------

24 July 2026


Contributors to this release
----------------------------

Jason Harrop

Claude Fable 5

Changes in Version 17.0.1
--------------------------

New CONTRIBUTIONS.md policy, covering AI assisted contributions, please read.

New CLAUDE.md file: Claude Code automatically reads this at the start of a session to pick up project-specific context — things like coding conventions, architecture notes, commands to run tests/builds, and other instructions — so you don't have to repeat them every time.

Deep copy: fixes a 17.0.0 regression in the generated copyTo methods, which left the target's
content list uninitialised, so deep copying a non-empty math run (CTR) threw a NullPointerException.
This broke PDF/FO conversion of documents containing equations.  See issue 681.

Image conversion:  obsolete property (starting with "org.") removed, use docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage.ImageMagickExecutable.
Now defaults to no conversion.  Set the property to your executable if you want to handle these images.  See issue 675.

docx4j-diffx: 
- the bundled com.topologi.diffx fork (Artistic License) is replaced by its actively maintained
descendant, org.pageseeder.diffx:pso-diffx 1.3.4 (Apache License v2), used as a Maven dependency.
- w:ins/w:del dates are now formatted in UTC (previously JVM default timezone, mislabelled with a 'Z' suffix).

HTML output: 
- base64 encoded images were supported already, but now made neater and improved with new DataUriConversionImageHandler. Issue 685.
- new CidConversionImageHandler for HTML destined for email (cid: references + collected images to attach); see ConvertOutHtmlToEmail sample. Issue 685.
- ListsToContentControls: avoid NPE on invalid negative w:ilvl.  See PR 683.

Dependencies: docx4j no longer uses commons-codec directly (java.util.Base64 instead, issue 685); the jar
remains as a transitive dependency, since commons-compress's module-info requires it.

Fields: 
- FieldUpdater (DOCPROPERTY/DOCVARIABLE) now handles a field instruction split across several
w:instrText fragments, as Word produces when a spelling/grammar marker, rsid boundary or formatting change
falls inside the instruction.  See issue 645.
- FieldsPreprocessor.canonicalise run formatting (w:rPr).  See issue 667.
- FieldRef.getFldName no longer throws IndexOutOfBoundsException for a complex field with empty or
whitespace-only w:instrText (Word can produce these).  See issue 682.

PDF/FO output: 
- mixed right-to-left and left-to-right text (eg Arabic with embedded English words) in a
w:bidi paragraph is now ordered correctly. See issue 660.
-characters in the Indic (Devanagari, Bengali, Gurmukhi, Gujarati, Oriya, Tamil, Telugu,
Kannada, Malayalam, Sinhala), Khmer, Thai, Lao and Myanmar Unicode ranges are now formatted with the
cs (or cstheme) font, as Word does. See issues 666 (Khmer) and 622 (Hindi, Telugu).  Note that correct shaping also depends
on the font: with FOP 2.11 the Noto fonts (Noto Sans Khmer, Noto Sans Devanagari, Noto Sans Telugu) shape
correctly, but not eg the legacy Khmer OS fonts

Conversion output preprocessing (PDF/FO, HTML) no longer mutates the input package:
ParagraphStylesInTableFix modifies the styles part, the settings part and the document, but these
weren't listed for PartialDeepCopy, so the changes leaked into the input package and were persisted
if you saved it afterwards.  See issue 650.

Bumped deps:
org.apache.pdfbox:fontbox ............................. 3.0.7 -> 3.0.8
net.arnx:wmf2svg .................................... 0.9.11 -> 0.10.6
com.sun.xml.bind:jaxb-xjc ............................. 4.0.8 -> 4.0.9 [MOXy]
org.glassfish.jaxb:jaxb-core .......................... 4.0.8 -> 4.0.9 [Eclipse JAXB (aka Reference Implementation)]
org.glassfish.jaxb:jaxb-runtime ....................... 4.0.8 -> 4.0.9

Version 17.0.0
===============

Release date
------------

29 June 2026


Contributors to this release
----------------------------

Buck Cronk, on behalf of Oracle Corporation

Jason Harrop

Changes in Version 17.0.0
--------------------------

Faster XmlUtils.deepCopy implementation

Generate OpenXML Objects at build time (docx4j-generated-objects/target/generated-sources/xjc)

See further https://github.com/plutext/docx4j/pull/676

Note API changes: old methods `getEGBlockLevelElts`, `getParagraphContent`, `getRunContent` have been replaced with `getContent`; `ArrayListWml`, `ArrayListDml`, `ArrayListVml`, and `ArrayListMce` have been replaced by a single `ArrayListDocx4j` class; `org.jvnet.jaxb2_commons.ppp.Child` is now `org.jvnet.jaxb.lang.Child`

Configurable font cache location. Fixes #677

Embedded fonts are supposed to be obfuscated, but some producers (eg Google Docs)
don't do that.  New property docx4j.fonts.embedded.obfuscate controls whether docx4j obfuscates them
if/when FontTablePart's processEmbeddings() is invoked.


Version 11.5.14
===============

Release date
------------

2 June 2026


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.5.14
--------------------------

PDF via FO: in multi-threaded environments, support use of a single FopFactory, configuring
fonts on a per-document basis, or a new FopFactory per export (if you prefer).

Security update (important where system accepts untrusted documents): Detect malformed documents 
containing cyclic styles.  Property docx4j.openpackaging.exceptions.CyclicStylesException.throw 
controls whether the detector throws an exception or not.

Note: Docx4j Enterprise users will need to upgrade to Docx4j Enterprise v 11.5.14 to use
this version.

Version 11.5.13
===============

Release date
------------

13 May 2026


Contributors to this release
----------------------------

GaoSSR
Jason Harrop
matthiaso

Changes in Version 11.5.13
--------------------------

PDF via FO: improved handling of temp files created from embedded fonts for multi-threaded environments.  
The only docx4j.openpackaging.parts.WordprocessingML.ObfuscatedFontPart property which now has any effect is tmpFontDir. 
Files are now not deleted until exit, unless you explicitly invoke FontTablePart's deleteEmbeddedFontTempFiles().

Misc fixes:
- Fields: respect uppercase date formatting switches for days and years (#671)
- Don't overwrite WordCompatSetting (#668)
- Reduce StAX warning noise (#673)

Bump deps:
- commons-codec:commons-codec ......................... 1.21.0 -> 1.22.0
- commons-io:commons-io ............................... 2.21.0 -> 2.22.0
- org.slf4j:slf4j-api ................................. 2.0.17 -> 2.0.18
- org.slf4j:jcl-over-slf4j ............................ 2.0.17 -> 2.0.18

Reference Impl
- org.glassfish.jaxb:jaxb-core .......................... 4.0.6 -> 4.0.8
- org.glassfish.jaxb:jaxb-runtime ....................... 4.0.6 -> 4.0.8

MOXy
- com.sun.xml.bind:jaxb-xjc ............................. 4.0.6 -> 4.0.8
- org.eclipse.persistence:org.eclipse.persistence.moxy .. 4.0.4 -> 4.0.9
 
 
Version 11.5.12
===============

Release date
------------

7 April 2026


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.5.12
--------------------------

FORMTEXT fields: Support merging data into them; better, converting to data-bound content controls.

OpenDoPE XHTML importing. New property docx4j.model.datastorage.BindingTraverser.XHTML.**PrioritiseRPr**.
Everything in the SDT rPr is applied.  (Selecting the SDT in Word and applying direct formatting is the easiest way to configure the SDT rPr).
This setting determines whether the rPr or direct XHTML formatting have priority.
Set to true if you don't control the XHTML formatting and you want its
appearance harmonised with the docx.  Defaults to false.
Existing property docx4j.model.datastorage.BindingTraverser.XHTML.Block.rStyle.Adopt is deprecated.

Bump fontbox to 3.0.7.


Version 11.5.11
===============

Release date
------------

7 March 2026


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.5.11
--------------------------

OLE handling:
- change default, so OleObjectBinaryPart is compressed by default on save for reduced file sizes.
  If you need the old behaviour (eg for playing WMV files in 32-bit Powerpoint 2010), 
  then set new property docx4j.openpackaging.io3.stores.ZipPartStore.shouldCompress.OleObjectBinaryPart=false
- refresh of POI poifs code 

Import "Strict" docx|pptx|xlsx - correct font size handling; sectPr pgSz pgMar cols points to twips

Mechanism to allow the user to supplement the standard MicrosoftFonts.xml with additional entries

Bump certain deps 

Various bug fixes

Version 11.5.10
===============

(version 11.5.10 is identical to v11.5.11 and to be treated as a skipped release; the 2 releases were made using nexus-staging-maven-plugin from the same sources)

Release date
------------

7 March 2026


Version 11.5.9  
===============

Release date
------------

21 December 2025


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.5.9
--------------------------

Import "Strict" docx|pptx|xlsx

PDF via XSL FO output, more font enhancements:
- distribute metrically compatible substitute fonts for Calibri, Cambria, Times New Roman etc
  (Windows users may wish to exclude these) and map them automatically
- update font file ingestion code from Apache Fop
- miscellaneous fixes

Bump deps to address CVEs in documents4j, MOXy deps


Version 11.5.8  (export-fo font enhancements) 
===============

Release date
------------

5 December 2025


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.5.8
--------------------------

PDF via XSL FO output: 
- discover fonts in jars in /fonts dir (configurable)
- distribute symbol substitute fonts in a docx4j-export-fo-fonts-symbol jar
- Windows: discover user-specific fonts (AppData\Local\Microsoft\Windows\Fonts)
- change default for docx4j.fonts.fop.util.FopConfigUtil.simulate-style to true, to make font config easier


Version 11.5.7  (minor release) 
===============

Release date
------------

17 November 2025


Contributors to this release
----------------------------

Jason Harrop
matthiaso
RangerMak

Changes in Version 11.5.7
--------------------------

PDF via XSL FO output again: symbol/bullet fixes

OpenDoPE: allow use of XPath 2 boolean semantics (org.opendope.conditions.Xpathref.XPathBoolean=cast2), and provide ability to circumvent strict type checking where a boolean is being compared to a string by casting the string (org.docx4j.openpackaging.parts.XmlPart.xpath2.typechecking=cast2). Requires Saxon 8.5 or later.

Other minor fixes, including:
- Setting unmarshaller listener on binder working again with JPMS (ReferenceImpl only)
- diffx namespace handling

Bump dependencies:

	commons-codec:commons-codec ......................... 1.19.0 -> 1.20.0
	commons-io:commons-io ............................... 2.20.0 -> 2.21.0
	org.apache.commons:commons-lang3 .................... 3.18.0 -> 3.20.0
	org.apache.pdfbox:fontbox ............................. 3.0.5 -> 3.0.6
	org.checkerframework:checker-qual ................... 3.51.0 -> 3.52.0
	
	org.glassfish.jaxb:jaxb-core .......................... 4.0.5 -> 4.0.6 (JAXB Reference Impl)
	org.glassfish.jaxb:jaxb-runtime ....................... 4.0.5 -> 4.0.6
	
	com.sun.xml.bind:jaxb-xjc ............................. 4.0.5 -> 4.0.6 (MOXy)	


Version 11.5.6  (minor release; some security tweaks) 
===============

Release date
------------

6 October 2025


Contributors to this release
----------------------------

benht-nps
Jason Harrop

Changes in Version 11.5.6
--------------------------

Note that if you are processing files > 50MB in size, you will need to set properties docx4j.openpackaging.package.MAX_UNCOMPRESSED_SIZE.unzip.error and docx4j.openpackaging.parts.MAX_BYTES.unzip.error to larger values.

PDF via XSL FO output: map symbol font characters to UTF-8; specify font to use for these on Linux and Windows systems.  OSX is a TODO.

Support bullet symbols in HTML output.

Fields - fix StackOverflowError where instruction contains nested fields.

Some build and security tweaks:-

pom.xml in released jars is created with flatten-maven-plugin, now with flattenDependencyMode set to all.  This pulls up both direct and transitive dependencies, and uses exclusions, so that in effect there are no transitive dependencies.

Zip bomb defenses: default for docx4j.openpackaging.parts.MAX_BYTES.unzip.error changed from disabled to 50 MB.
Additional settings introduced: 
- MAX_UNCOMPRESSED_SIZE for the entire file (defaults to 50MB); 
- MAX_RATIO, which triggers on a suspect compression ratio (defaults to 500); only checked when reading from a File (not InputStream).

StaX XMLInputFactory configuration refactored (noted because configuring this is central to secure operation).

Load a non-password protected docx File using Commons Compress as a file (ZipFile), rather than as a ZipArchiveInputStream, since  the former can read the ZIP archive's central directory (located at the end of the file).




Version 11.5.5 (minor release) 
===============

Release date
------------

18 September 2025


Contributors to this release
----------------------------

benht-nps
dickyiu2025
tom0709
Jason Harrop


Changes in Version 11.5.5
--------------------------

Bump commons-lang to 3.18.0 addressing https://www.cve.org/CVERecord?id=CVE-2025-48924
Addresses https://github.com/plutext/docx4j/security/dependabot/19 and fixes #625

Bump dependencies:

	com.thoughtworks.qdox:qdox ............................ 1.12 -> 1.12.1
	commons-codec:commons-codec ......................... 1.17.0 -> 1.19.0
	commons-io:commons-io ............................... 2.16.1 -> 2.20.0
	jakarta.xml.bind:jakarta.xml.bind-api ................ 4.0.2 -> 4.0.4
	org.apache.commons:commons-compress ................. 1.27.1 -> 1.28.0
	org.apache.pdfbox:fontbox ............................ 3.0.3 -> 3.0.5
	org.checkerframework:checker-qual ................... 3.42.0 -> 3.51.0
	org.slf4j:jcl-over-slf4j ............................ 2.0.13 -> 2.0.17
	org.slf4j:slf4j-api ................................. 2.0.13 -> 2.0.17
	jakarta.mail:jakarta.mail-api .......... ............. 2.1.0 -> 2.1.3 (MOXy)	

New property org.opendope.conditions.Xpathref.XPathBoolean; Set this to true to convert to boolean using XPath conversion rules.
If false, Java's rules will be used.  A key difference is how strings are handled.  Be aware that XPath's rules treat any non-empty string
as true!  Defaults to false, matching previous behaviour.

HTML output: map symbol font characters to UTF-8 for display in web browser

TOC: handle a TOC which is not in a content control.

docx4j-diffx: update for JPMS

Miscellaneous minor enhancements/bug fixes - see https://github.com/plutext/docx4j/commits/VERSION_11_5_5/



Version 11.5.4 (minor release) 
===============

Release date
------------

17 July 2025


Contributors to this release
----------------------------

Jason Harrop


Changes in Version 11.5.4
--------------------------

Support for Table of Figures (TOC C switch and SEQ field)

Fix various issues (535, 576, 619, 624)



Version 11.5.3  
===============

Release date
------------

7 May 2025


Contributors to this release
----------------------------

Ben Howell-Thomas

Jason Harrop

Nikolay Vorobev


Changes in Version 11.5.3
--------------------------

Migrate to FontBox 3 and use FOP 2.11  

OpenDoPE StAX option

Some bug fixes


Version 11.5.2   (fixes regression in 11.5.1) 
===============

Release date
------------

24 January 2025

Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.5.2
--------------------------

Fixes a StackOverflow error caused by PropertyResolver constructor indirectly calling itself, triggered by documents in which the Normal style's hierarchy includes numbering.

Fix for #603: getRPrChange in org.docx4j.wml.ParaRPr


Version 11.5.1  (recommended update on account of w16sdtfl)
===============

Release date
------------

28 Nov 2024


Contributors to this release
----------------------------

arunvc (#596 - handle whitespace in font name)

balajiasokkumar  (#601 - w16sdtfl)

devindan (#591 - Chinese numbering)

Jason Harrop

Changes in Version 11.5.1
--------------------------

Add xmlns:w16sdtfl="http://schemas.microsoft.com/office/word/2024/wordml/sdtformatlock".  w16sdtfl has started to show up in Word releases, despite not yet being specified in [MS-DOCX].  Word writes the w16sdtfl namespace prefix to @mc:Ignorable in the MDP, so Word requires the namespace to also be declared.

AcceptChanges: Mimic Word's table deletion behaviour

Numbering - fix NumStyleLink handling
Take NDP into account in applying indent

Avoid "Premature end of file" when using Binder with MOXy JAXB (and docx has no AlternateContent).

Bump commons-compress from 1.26.1 to 1.27.1

new interface PackageTransformer

Fix Chart*Parts constructor to be consistent with other Parts


Version 11.5.0  (Jakarta XML Binding 4.0)
===============

Release date
------------

21 July 2024


Contributors to this release
----------------------------

Jason Harrop

shushu888

sveale


Changes in Version 11.5.0
--------------------------

Jakarta XML Binding 4.0 implementation (compare 11.4.x, which used the 3.0 API). Both JAXB implementations (reference/glassfish, and MOXy) are providers of jakarta.xml.bind.JAXBContextFactory, so each can be automagically discovered and loaded using service-provider loading facilities as described in the spec.  The dep change from 3.0 to 4.0 API does not change docx4j at all, but makes integration easier with other jars which expect the 4.0 API (for example, Spring Boot 3.3.0).

Bump certain deps

New property docx4j...ObfuscatedFontPart.deleteFileOnFinalize which can be set to false to prevent temporary font files from being deleted in finalize


Version 11.4.11  (recommended update on account of w16du)
===============

Release date
------------

5 March 2024


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 11.4.11
--------------------------

Bump dependencies to address upstream security advisories in commons-compress and batik (used in export-fo).

Bump certain other deps



Version 11.4.10  (recommended update on account of w16du)
===============

Release date
------------

27 Feb 2024


Contributors to this release
----------------------------

Jason Harrop

ameramayreh  Amer Amayreh

h-huss


Changes in Version 11.4.10
--------------------------

http://schemas.microsoft.com/office/word/2023/wordml/word16du is new in [MS-DOCX] v19.0 of June 2023 and has now started to show up in Word releases.  See further  https://msopenspecs.azureedge.net/files/MS-DOCX/%5bMS-DOCX%5d-230616.pdf  Word writes the w16du namespace prefix to @mc:Ignorable in the MDP, so Word requires the namespace to also be declared.

Improve load/save performance

Bump dependencies

export--fo: don't require user to set up FOUserAgent

Miscellaneous small fixes


Version 11.4.9
==============

Release date
------------

15 Jan 2023


Contributors to this release
----------------------------

Jason Harrop

mayoATC

Changes in Version 11.4.9
-------------------------

Fixes #529 Converting multiple AltChunks may corrupt content list

Allow a docx containing a broken image (rel target=null case) to be loaded and saved.

pptx4j: Add various packages (primarily org.docx4j.com.microsoft.schemas.office.drawing sub packages) already present in docx4j Context.jc to jcPML



Version 11.4.8
==============

Release date
------------

9 Sept 2022

Changes in Version 11.4.8
-------------------------

Alter convertAltChunks interface:
- this method now does the conversion in situ (ie rather than cloning the pkg),
for efficiency (eg where the docx contains many altChunks including in its headers/footers).

- Now supports .mht altChunks (as produced by BIRT) via docx4j-ImportXHTML (v11.4.8)

- This method now does not convert docx altChunks.  Convert docx altChunks has always required the MergeDocx component
of Docx4j Enterprise; users wishing to convert docx altChunks should use that directly.

Some other minor changes; please see https://github.com/plutext/docx4j/commits/VERSION_11_4_8


Version 11.4.7
==============

Release date
------------

21 May 2022

Changes in Version 11.4.7 
-------------------------

New property docx4j.jaxb.preprocess.always, a list of parts to transform before unmarshalling is first attempted. Useful when you know your input docx always have issues owing to deficiencies in whatever application emitted them. Without this setting, the transformation does not happen until after an error is encountered (which is less efficient and results in log entries).

Set Docx4jUnmarshallerListener when preprocessing (fixes #474). When transforming during unmarshalling, use DOMResult instead of JAXBResult

Set Docx4jUnmarshallerListener via reflection when using binder.  Previously, there was no Docx4jUnmarshallerListener when a binder was used.

Bump MBassador to 1.3.2; see EventMonitoringDemo sample for how to monitor docx4j events 


Version 11.4.6
==============

Release date
------------

16 April 2022


Contributors to this release
----------------------------

Jason Harrop

Thor Åge Eldby

Changes in Version 11.4.6 
-------------------------

This release is primarily to support a docx4j-ImportXHTML 11.4.6 release,
by adding DrawingPropsIdTracker, which dispenses unique values for 
wp:docPr/@id (must be unique across all parts in a docx).

Other fixes:
Issue 501: chartEx adjust object model to match actual Word output (cx:axisId)
Issue 501: Correct encoding issue when writing version comment for non UTF-8 locale 


Version 11.4.5  (jakarta.xml.bind; parity with 8.3.4)
==============

Release date
------------

7 March 2022


Contributors to this release
----------------------------

Jason Harrop


Changes in Version 11.4.5 
-------------------------

Parity with 8.3.4￼

Uses jakarta.xml.bind, rather than javax.xml.bind (hence the 11.4.x numbering); if you have existing code which imports javax.xml.bind, you'll need to search/replace across your code base, replacing javax.xml.bind  with jakarta.xml.bind

Writes OSGi info to META-INF/MANIFEST.MF

From hereon, changes will generally be made to this branch first.  



Version 8.3.4  
==============

Release date
------------

3 March 2022


Contributors to this release
----------------------------

Jason Harrop


Significant Changes in Version 8.3.4
-------------------------

docx to PDF via XSL FO: Font configuration was ignored in 8.3.3, now fixed.

Use FOP 2.7



Version 8.3.3  
==============

Release date
------------

24 Feb 2022


Contributors to this release
----------------------------

Jason Harrop


Significant Changes in Version 8.3.3
-------------------------

Reworked FOP configuration:
- new property docx4j.convert.out.fo.hyphenate must be set to true for hyphenation to occur
- baseURI can be configured at docx4j.convert.out.fop.FopConfParser.defaultBaseURI; it now defaults to the current directory (".")
- you can set your own custom resource resolver if necessary 
You may need to make some minor changes to how it is invoked; see the example
at https://github.com/plutext/docx4j/blob/master/docx4j-samples-docx-export-fo/src/main/java/org/docx4j/samples/ConvertOutPDFviaXSLFO.java#L170

Reinstate Panose support, required for best matching font mapper to work correctly.  To use this, you'll first need to delete .docx4j/fop-fonts.cache to force docx4j to re-read the fonts

Bump various deps



Version 11.3.2  parity with 8.3.2
==============
￼
Release date
------------
￼
4 Dec 2021
￼
￼
Contributors to this release
----------------------------
￼
Jason Harrop
￼
￼
Changes in Version 11.3.2 
-------------------------

Parity with 8.3.2￼

Repackages fop-events to satisfy JPMS



Version 8.3.2  
==============

Release date
------------

2 Dec 2021


Contributors to this release
----------------------------

Jason Harrop
Dheeraj3reddy 
vdkuil 


Significant Changes in Version 8.3.2 
-------------------------

ChartEx (eg the newish statistical, hierarchy and combo charts) changes so Word can open output, fixes #481 

When saving as zip, STORE don't DEFLATE certain binary parts

PDF via FO: bump FOP from 2.5 to 2.6

PDF via documents4j: support pptx to pdf

Address various security alerts


Version 8.3.1  
==============

Release date
------------

12 July 2021


Contributors to this release
----------------------------

Jason Harrop


Changes in Version 8.3.1 
-------------------------

Fix known regressions in v8.3.0

Concurrency fix in NamespacePrefixMapper (most obvious with MOXy); fixes #464

PDF via FO: Output hyphenate, language and country attributes to support hyphenation in PDF output

Move legacy PDF converter out of docx4j-core, reducing core deps



Version 8.3.0  new deps:  fontbox and fop-events
==============

Release date
------------

31 May 2021


Contributors to this release
----------------------------

Jason Harrop
mayangsong


Changes in Version 8.3.0 
-------------------------

PDF via FO: Update font discovery to FOP as of 18 Dec 2020

Where bold/italic font variations are not available, use fop's simulate-style to  generate bold and oblique looking glyphs for PDF output.

Support rPr spacing in PDF and HTML output, XHTML import.

Rework FlatOpcXmlCreator to prevent marshaller elevating namespace decs to the package element.  Fixes #444

Bump commons-compress to 1.20; fop to 2.5



Version 11.2.9  namespaces required in documents created using recent Word updates; parity with 8.2.9
==============
￼
Release date
------------
￼
18 April 2021
￼
￼
Contributors to this release
----------------------------
￼
Dingfu.Ye (jdkcn)
Jason Harrop
￼
￼
Changes in Version 11.2.9 
-------------------------
￼
http://schemas.microsoft.com/office/word/2020/wordml/sdtdatahash is new in [MS-DOCX] v15.0 of 22 March. Word writes this namespace prefix to @mc:Ignorable in the MDP, for example, "w14 w15 w16se w16cid w16 w16cex w16sdtdh wp14", so Word requires the namespace to also be declared.

￼
￼
Version 11.2.8
==============

Release date
------------

7 January 2021

Changes in Version 11.2.8
-------------------------

Cumulative update for parity 8.2.8


Version 8.2.8   minor release
==============

Release date
------------

5 January 2021

Contributors to this release
----------------------------

Jason Harrop

Changes in Version 8.2.8
-------------------------

Microsoft Word: Dedicated part for template command group (wne:tcg), which contains customizations for keyboard shortcuts and toolbars


Version 8.2.7  for pptx4j users
==============

Release date
------------

14 December 2020

Contributors to this release
----------------------------

Jason Harrop

Guillermo

Yavuz Tas


Changes in Version 8.2.7
-------------------------

Zip loading optimisation: Avoid using streams where entry size is known

Fix issue in unmarshalString(String str, JAXBContext jc, Class declaredType) introduced by XXE fixes in 8.2.1 mostly affecting pptx

Emojis: specify fallback font in docx4j.properties property docx4j.fonts.RunFontSelector.EmojiFont 



Version 8.2.6  minor release
==============

Release date
------------

7 December 2020

Contributors to this release
----------------------------

Jason Harrop

Changes in Version 8.2.6
-------------------------

PDF via FOP with docx embedded fonts: bug fix for case where temp extracted fonts were deleted too early.

XHTML to docx: CSS font-size bug fix

OpenDoPE image injection: tag width=n|auto to specify max width (eg 10500) or let BPAI work out the scaling (ported from 11.1.8)


Version 11.2.5  
==============

Release date
------------

18 Nov 2020

Changes in Version 11.2.5
-------------------------

Cumulative update for parity 8.2.4

Note: this release is labelled 11.2.5, since 11.x
has since June 2020 contained a feature OpenDoPE image injection: tag width=n|auto 
which isn't in 8.2.4 (but has now been ported and will be in an 8.2.5 or 8.2.6)

Limitations:
- The docx4j-documents4j-* sub-projects don't have a module-info.java until https://github.com/documents4j/documents4j/issues/108 is addressed
- The docx4j-conversion-via-microsoft-graph sub-project doesn't have a module-info.java


Version 8.2.4  minor release
==============

Release date
------------

13 November 2020

Contributors to this release
----------------------------

Jason Harrop

Significant Changes in Version 8.2.4
-------------------------

docx4j toc generation: p-level rPr rFont or sz should take priority over doc default setting

xlsx4j: Worksheet retain  xr:uid, so MOXy writes the xr namespace, 
works around https://stackoverflow.com/questions/64778237/moxy-missing-namespace-for-content-in-xmlanyelementlax-true-object



Version 8.2.3  
==============

Release date
------------

4 September 2020

Contributors to this release
----------------------------

Jason Harrop


Significant Changes in Version 8.2.3
-------------------------

Support for docx/pptx/slsx conversion to PDF via Microsoft's cloud (Microsoft Graph)
 


Version 8.2.2  minor release
==============

Release date
------------

25 August 2020


Contributors to this release
----------------------------

Jason Harrop


Significant Changes in Version 8.2.2
-------------------------

FieldUpdater support for docvars (docprops are already supported)

Update OSGI stuff for current release. Confirmed working in karaf 4.2.6 with docx4j-JAXB-Internal on Java 8.



Version 8.2.1  
==============

Release date
------------

16 July 2020


Contributors to this release
----------------------------

Jason Harrop


Significant Changes in Version 8.2.1
-------------------------

Traverse into 2010/wordprocessingShape txbxContent
XXE avoid StreamSource in various places
OpenDoPE XHTML support: where Import XHTML is not on classpath, insert an altChunk (ie rely on Word to process the XHTML)



Version 11.1.8  
==============

Release date
------------

10 June 2020

Changes in Version 11.1.8 
-------------------------

OpenDoPE image injection: tag width=n|auto to specify max width (eg 10500) or let BPAI work out the scaling


Version 8.2.0  
==============

Release date
------------

2 June 2020

Contributors to this release
----------------------------

Jason Harrop

Significant Changes in Version 8.2.0
-------------------------

New sub-projects to facilitate the use of documents4j
to drive Microsoft Word (running locally or remotely),
for PDF export, TOC update, and import of RTF, binary .doc
and HTML.

For examples, see docx4j-samples-documents4j-local 
(or -remote).



Version 11.1.7  
==============

Release date
------------

25 May 2020

Changes in Version 11.1.7 
-------------------------

Incorporates changes from 8.1.4 to 8.1.7



Version 8.1.7  minor release (to align with 11.1.7)
==============

Release date
------------

25 May 2020


Contributors to this release
----------------------------

Jason Harrop

Significant Changes in Version 8.1.7 
-------------------------

OpenDoPE: fix handling of count>0 when OpenDoPEHandler.ENABLE_XPATH_CACHE

docx4j-export-fo
------------

Move to FOP 2.4

Support VertAlign direct rPr formatting 



Version 8.1.6  minor release
==============

Release date
------------

7 April 2020


Contributors to this release
----------------------------

Jason Harrop

Changes in Version 8.1.6 
-------------------------

Improve efficiency of package clone

pptx4j
------

SaveSlides provides the ability to save selected slides only; partialClone can use this to make a clone of a PresentationMLPackage, but with just those slides

xlsx4j
------

xlsx revision namespaces; fixes #389

Support importing flat OPC XML representing a spreadsheet



Version 8.1.5  namespaces required in documents created using recent Word updates
==============

Release date
------------

26 February 2020


Contributors to this release
----------------------------

Jason Harrop

R Cambell

Wussup

Changes in Version 8.1.5 
-------------------------

Add mappings for w16 and w16cid.  Fixes 381.

JAXB: Remove dep on java-api 2.3.1, since that depends on javax.activation:javax.activation-api.  The 2.3.2 version which we want is jakarta.xml.bind:jakarta.xml.bind-api which depends on jakarta.activation

NamespacePrefixMapperUtils.tryRIforRelationshipsPart: Fix typo

MergeField: support multiple newline characters

For more, please see https://github.com/plutext/docx4j/commits/master

 

Version 8.1.4 minor release
==============

Release date
------------

23 December 2019


Contributors to this release
----------------------------

Jason Harrop


Changes in Version 8.1.4 
-------------------------

Dedicated part CommentsIdsPart for w16cid:commentsIds

Enhance ArrayListWml to handle parent in other methods; make JAXBElements transparent when matching objects 

export-FO: revert white-space-treatment="preserve"; white-space-collapse="false" because it causes unwanted formatting issues

xlsx4j
------

Enhance ArrayListSml to handle parent in other methods; make JAXBElements transparent when matching objects 



Version 8.1.3 minor release
==============

Release date
------------

29 August 2019


Contributors to this release
----------------------------

Jason Harrop


Changes in Version 8.1.3 
-------------------------

Port changes in 11.1.3 (as to which see below) back to 8.1.x 



Version 11.1.3 minor release
==============

Release date
------------

28 August 2019

Overview 
--------

11.1.3 is a JPMS modularised release.  


Contributors to this release
----------------------------

Jason Harrop


Changes in Version 11.1.3 
-------------------------

improved diagnostics for XML factories

handle newline chars in createParagraphOfText

OpenDoPE: access resources in org.docx4j.model.datastorage (Widen opens in module-info)

FieldUpdater patch (#343)

pptx4j
------

Improve API for adding slide notes

Bugfix: HandoutMasterPart part name must start with '/' 



Version 11.1.2 
==============

Release date
------------

5 August 2019

Overview 
--------

11.1.2 is a JPMS modularised release.  It incorporates changes made in 8.1.1 and 8.1.2 (ie changes since 11.1.0 was released)


Contributors to this release
----------------------------

Jason Harrop

ChilamYan


Notable Changes in Version 11.1.2 
---------------------------------

Widen opens in pptx4j/xlsx4j module-info

Bugfix: synchronize access to namespacePrefixMapper to avoid "namespacePrefixMapper is null" in multithreaded scenarios

Bugfix: specify UTF-8 in MainDocumentPartFilterOutputStream

Support for embedded True Type Fonts. (Up until now, we only supported obfuscated embeddings)

xlsx4j
------

Bugfix: Correct jcSML spreadsheetDrawing package name

Support mc:alternateContent in Workbook part (ie instead of dropping it)



Version 8.1.2 minor release 
=============

Release date
------------

31 July 2019


Contributors to this release
----------------------------
	
Jason Harrop


Notable Changes in Version 8.1.2 
---------------------------------

Bugfix: synchronize access to namespacePrefixMapper to avoid "namespacePrefixMapper is null" in multithreaded scenarios



Version 8.1.1 minor release 
=============

Release date
------------

29 June 2019


Contributors to this release
----------------------------

ChilamYan 
	
Jason Harrop


Notable Changes in Version 8.1.1 
---------------------------------

Bugfix: specify UTF-8 in MainDocumentPartFilterOutputStream

Support for embedded True Type Fonts. (Up until now, we only supported obfuscated embeddings)


xlsx4j
------

Bugfix: Correct jcSML spreadsheetDrawing package name

Support mc:alternateContent in Workbook part (ie instead of dropping it)



Version 11.1.0 
==============

Release date
------------

2 June 2019


Contributors to this release
----------------------------

Jason Harrop


Notable Changes in Version 11.1.0 
---------------------------------

11.1.0 is our first JPMS modularised release, so the jars contain module-info.class entries.

The module names correspond to our Maven modules: 

	org.docx4j.openxml_objects 
	org.docx4j.openxml_objects_pml 
	org.docx4j.openxml_objects_sml 
	
	org.docx4j.core 
	
	org.docx4j.JAXB_MOXy 
	org.docx4j.JAXB_ReferenceImpl 

We require named modules:

    docx4j_xalan_serializer
    docx4j_xalan_interpretive
	org.slf4j
	
(Other dependencies generally aren't JPMS-ready, so they go on the classpath in the "unnamed" module.)	

11.1.0 is compiled with Java 12, targeting Java 11.

jackson-databind dep bumped to 2.9.9.

In other respects this release is the same as v8.1.0, except that docx4j-export-fo 
is temporarily omitted since Maven compiler doesn't like FOP 2.3's avalon dependency.  
When FOP 2.4 is released, we should be able to include it again.



Version 8.1.0 
=============

Release date
------------

21 May 2019


Contributors to this release
----------------------------

Jason Harrop


Notable Changes in Version 8.1.0 
---------------------------------

Update [MS-PPTX] and [MS-ODRAWXML] content models with latest schemas.

Implement child in dml

Re-packaged subset of Guava to shave 2.4MB off deps size 

StyleTree handles default table style (used by MergeDocx)

docx4j
------

Support adding altChunk at specified index

VariablePrepare: make settings configurable

Move anon out of core to a dedicated Maven module

pptx4j
------

support mc:AlternateContent in slide shape tree

Implement child in pml



Version 8.0.0 
=============

Release date
------------

21 April 2019


Contributors to this release
----------------------------

Jason Harrop


Notable Changes in Version 8.0.0 
---------------------------------

Minimum supported Java version is 8.0

docx4j 8 should be easier to deploy in complex environments such as OSGi, JBoss EAP etc.

docx4j is now a Maven multi-module project.  To use it via Maven, add just one of docx4j-JAXB-Internal, docx4j-JAXB-MOXy,
or docx4j-JAXB-ReferenceImpl dependencies. 

Various dependencies were updated (some of which require Java 1.8)

OpenDoPE support for XPath 2.0, 3.0 (requires Saxon)

Uses repackaged and mavenized Xalan; see https://github.com/plutext/xalan-j/tree/Plutext_Java8_Repackaged_Docx4j



Version 6.1.2 minor release 
=============

Release date
------------

27 February 2019


Contributors to this release
----------------------------

Jason Harrop

rmanitz


Notable Changes in Version 6.1.2 
---------------------------------

Fix for #340 Field handling NumberExtractor, handle group separator '.' (eg German) correctly.

New property docx4j.Fields.Numbers.JavaStylePercentHandling which if set to true multiplies the value by hundred.  
For example, formatting 0.33 with "\\# ##%" would yield 33%.

Fix for #344 (NPE in TraversalUtil in graphicData)
Fix for #346 (relating to Fields)

xlsx4j
------

Convenience method to access ThemePart


Version 6.1.1 
=============

Release date
------------

21 January 2019


Contributors to this release
----------------------------

Jason Harrop


Notable Changes in Version 6.1.1 
---------------------------------

vml and mc lists are now of type ArrayListVml|Mce respecitvely, in which parent object is automatically set correctly
(as is done for wml objects)

TraversalUtil replaceChildren: support replacing in a bare List object.

OpenDoPE removal handler: new option ALL_BUT_PLACEHOLDERS_CONTENT, 
Ordinarily, if an SDT contains XML but no real content, that XML is also removed.  
Choose this option if you want to keep placeholder XML (but remove the SDT).



Version 6.1.0 
=============

Release date
------------

15 December 2018

Contributors to this release
----------------------------

https://github.com/adolbin

Jason Harrop

https://github.com/Lood

Mioara

https://github.com/P2EQgf

https://github.com/verkhovin



Notable Changes in Version 6.1.0 
---------------------------------

IMPORTANT: Force namespaces used in mc:choice to be declared top-level. If 
they aren't there, Word can't open the docx.

mc:Ignorable: support attribute in footnotes/endnotes, numbering, styles 
(already supported in main and headers/footers) 

w14 namespace handling improvements: Don't drop these attributes in mc-preprocessor.xslt; 
Support w14:EG_RPrOpenType elements

PDF Converter now defaults to localhost endpoint to avoid information leakage.
(controlled by docx4j property com.plutext.converter.URL)
The localhost endpoint will only work if you download and install the converter there! 
If you choose to use converter-eval.plutext.com, please only use it for light testing purposes.

BookmarksIntegrity checking now part of docx4j proper; used before ToC updating

AttachTemplate now part of docx4j proper; method cloneAs

OpenDoPE finisher: optional step in which formatting can be applied
(this is often neater than using conditional content controls just for formatting)

OpenDoPE RemovalHandler: new Quantifier.ALL_BUT_PLACEHOLDERS (ie remove content controls, 
but keep any placeholders inserted where there is empty content), ability to specify 
Quantifier via docx4j.properties; also ability to substitute your own RemovalHandler.xslt.

OpenDoPE: simplified component processing model [requires Enterprise]:
 1. components don't have to be at the top paragraph level of the content tree,
 BUT:
 2. component processing is now done before condition/repeat processing
 3. component processing is not recursive anymore
 4. components typically use the "main" answer file
component processing is OFF by default
Enable it with property "docx4j.model.datastorage.OpenDoPEHandlerComponents.enabled"


Version 6.0.1 
=============

Release date
------------

3 August 2018

Contributors to this release
----------------------------

Jason Harrop

Notable Changes in Version 6.0.1 
---------------------------------

In many cases v6.0.0 release writes <?xml version="1.0" ?> omitting encoding "UTF-8".
This release corrects that, and is recommended for this reason.


Version 6.0.0 (NOT RECOMMENDED)
=============

Release date
------------

22 July 2018

Contributors to this release
----------------------------

ewanmellor (NationalBI)

Jason Harrop


Notable Changes in Version 6.0.0 
---------------------------------

Docx4j 6.x will be the last series supporting Java 6.  
(docx4j 7.x, when released, will require Java 7+) 

New dependency commons-compress used for zip/unzip.  Most other
deps updated to last version supporting Java 6.

Support for Java 9 and 10 (see notes in README for use in Eclipse)
- Maven profiles for java 9 and 10 
- Maven pom now specifies source & target 1.6 (previously 1.5)

Preserve mc:AlternateContent in a run. Previously, this would have caused mc-preprocessor 
to be invoked, selecting one of the pieces of content.

Object model for wps http://schemas.microsoft.com/office/word/2010/wordprocessingShape

Content Control databinding (and OpenDoPE)
- UpdateXmlFromDocumentSurface: Copy content control content back to the custom XML part, like Microsoft Word does for a content control
 which has a w:databinding element
- improvements to migration (from eg VariableReplace)
- better support for binding standardised Answers format
- various other improvement

Write docx4j version as XML comment in MainDocument part.

New properties docx4j.openpackaging.parts.MAX_BYTES.unzip.error and docx4j.openpackaging.parts.MAX_BYTES.unmarshal.error which can be 
set to positive values to have docx4j throw a PartTooLarge exception 
if a part is larger than the set value. 



Version 3.3.7  minor release
=============

Release date
------------

25 March 2018

Contributors to this release
----------------------------

Jason Harrop


Notable Changes in Version 3.3.7 
---------------------------------

OpenDoPE: handle w15:databinding; FlatOPC processing fixes; component handling fixes

PDF Converter (commercial, not export-FO) defaults to https (port 443)

IBM JAXB detection improvements

various other fixes



Version 3.3.6  minor release
=============

Release date
------------

7 October 2017

Contributors to this release
----------------------------

ai-github

Exandra

Jason Harrop

whisper2shade


Notable Changes in Version 3.3.6 
---------------------------------

@XmlRootElement on webextension and taskpanes

OpenDoPE performance enhancements:  pre-calculate repeat counts and simple conditions for substantial time saving in ODH step

JAXB representation of c14 (http://schemas.microsoft.com/office/drawing/2007/8/2/chart) from odrawxml/chart20070802.xsd

OpenDoPE: bind date sdt

JaxbXmlPart new method transform(Templates xslt, Map<String, Object> transformParameters, Result result)

xlsx4j
------

Chartsheetpart



Version 3.3.5  minor release
=============

Release date
------------

30 June 2017


Notable Changes in Version 3.3.5 
---------------------------------

Support w16cid (commentsIds); see https://msdn.microsoft.com/en-us/library/mt791826(v=office.12).aspx
(without this, document created in Word 2016 with recent updates, then saved by docx4j, couldn't be re-opened in Word) 

Support w15symex (long hex replacement for symbol char); see https://msdn.microsoft.com/en-us/library/mt459331(v=office.12).aspx

IBM Unmarshaller (usually used in WebSphere v7+) workaround for "errors limit exceeded" (same as Oracle JAXB)



Version 3.3.4  minor release
=============

Release date
------------

15 June 2017

Contributors to this release
----------------------------

Danilo Zagatto

Greg Kinman

Jason Harrop


Notable Changes in Version 3.3.4 
---------------------------------

BinaryPartAbstractImage: ImageMagick executable name fetched from Docx4jProperties.getProperty("org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage.ImageMagickExecutable", "imconvert")
and workaround for file URL issue on Windows

Parent handling: convenience for user SdtPr set parent (same for SdtContent, now an interface); 

mc-preprocessor.xslt: more Google Docs fixes

samples/BookmarksDuplicateCheck: Check also the ends; option to remediate (ie remove broken ones)

OpenDoPE fixes/enhancements:
#234  convert #STRING to NodeList
#235  complex XPaths
count-type conditions in repeats: perform enhancement in non-oda case

other bugfixes:
#175 HTML output: conversion to nested <ul> or <ol>
#164 Reset error counter, this time for IBM's JAXB (in Websphere inc 8.5.5.11)

xlsx4j
------

fix to support Apple iCloud Numbers (set reference attribute on cell)

loading .pptx and .xlsx files from InputStream


Version 3.3.3  minor release
=============

Release date
------------

7 February 2017

Contributors to this release
----------------------------

Ashton Batty

Jason Harrop

Notable Changes in Version 3.3.3 
---------------------------------

Minor modifications to support use on Android; see https://github.com/plutext/AndroidDocxToHtml

Several bugfixes, including:
- Handle non-English speaking locales in XmlPart.cachedXPathGetString (used in OpenDoPE content control data binding)
- Regression in xpathtracker histgram namespace handling (issue #230)
 

xlsx4j
------

Convenience method for cell to access its WorksheetPart; WorksheetPart to get WorkbookPart.

Cell content extraction - formatted (using modified Apache POI code)



Version 3.3.2  minor release
=============

Release date
------------

20 December 2016


Contributors to this release
----------------------------

Jason Harrop


Notable Changes in Version 3.3.2 
---------------------------------

JAXBXmlPart pipe methods, which enable you to process using StAX or SAX
(avoiding JAXB overhead);  see VariableReplaceStAX for an example

JAXB content model for web extensions

Various bugfixes, including:
- fix for OpenDoPE complex conditions (broken by 3.3.1)
- fix for IllegalArgumentException: local part cannot be "null" when creating a QName


Version 3.3.1  minor release
=============

Release date
------------

16 August 2016


Contributors to this release
----------------------------

https://github.com/ai-github

Jason Harrop


Notable Changes in Version 3.3.1
---------------------------------

Contents lists are now of type ArrayListWml, in which parent is automatically set correctly

org.docx4j.anon: new package which converts a docx to lorem ipsum latin, and removes
other sensitive info, so the docx can safely be shared eg for tech support.  
For this to work, you'll need to add a new dependency: http://search.maven.org/#artifactdetails%7Ccom.thedeanda%7Clorem%7C2.0%7Cjar
 
OpenDoPE: Two separate performance optimizations which substantially speed up large XML binding jobs.  By traversing the XML data, manually calculate and cache XPaths (tested with 500,000 entries).  Our strategy is to try the cache first (if enabled), then if there is a cache miss, use org.apache.xpath.CachedXPathAPI (the second optimization - CachedXPathAPI  is quicker than default javax.xml.xpath.XPath implementations)

Dedicated parts for w15 CommentsExtended and People

Support anchor attributes wp14:anchorId and wp14:editId; children wp14:sizeRelH, wp14:sizeRelV

Support w:bdo and w:dir from ECMA 376 4ed

workaround for MOXy issue triggering pre-processing from binder: http://stackoverflow.com/questions/37225221/moxy-validationevents-triggered-by-unmarshaller-but-not-binder

JAXB event handler: make shouldContinue false by default, mc Content pre-processing works in MOXy (for unmarshalling anyway, as distinct from binder)

unmarshall input stream: do mc pre-processing if necessary

New property docx4j.jaxb.marshal.canonicalize:
Whether to canonicalize during marshalling (defaults to false);
this is for aesthetic purposes: the Sun/Oracle JAXB reference implementation
writes a lot of unnecessary namespaces (each one in the JAXB context?).


Dependency Changes
------------------

Added com.thedeanda:lorem:jar:2.0; only required if you want to use org.docx4j.anon (see above)
 


Version 3.3.0
=============

Release date
------------

21 April 2016


Contributors to this release
----------------------------

https://github.com/crherman7

https://github.com/increatum

https://github.com/jerryorr

https://github.com/MaciejDobrowolski

https://github.com/pwarncke

https://github.com/rasmusfaber

https://github.com/tfcporciuncula

Jason Harrop

Notable Changes - PDF
---------------------

XSL FO based PDF output moved to new/separate project docx4j-export-fo; default PDF converter 
changed from XSL FO + Apache FOP to Plutext's PDF Converter. The instance at
converter-eval.plutext.com is used by default, but you can (and should!) alter it to your own
instance, by setting docx4j property, eg:

com.plutext.converter.URL=http://converter-eval.plutext.com:80/v1/00000000-0000-0000-0000-000000000000/convert

See further http://www.plutext.com/m/index.php/products-docx-to-pdf.html

If you want to use the existing XSL FO + Apache FOP PDF Conversion, just add docx4j-export-fo (+ deps) to your classpath.  These jars are in the zip file, in dir optional/export-fo  docx4j will detect that they are present, and revert to the FO based conversion.

Notable Changes - Other
-----------------------

Document protection (read only, track revisions etc) for docx/pptx/xlsx, with or without password. 
NB: Digital signature support is in Enterprise Ed. 
See further https://github.com/plutext/docx4j/blob/VERSION_3_3_0/src/main/java/org/docx4j/openpackaging/packages/ProtectionSettings.java and ProtectDocument.java

docx table of contents (TOC) generation and update migrated from Enterpise Ed.  See org.docx4j.toc and the Toc* samples. The layout model in Plutext's PDF Converter (see above) will be used to calculate page numbers, unless docx4j-export-fo (+ deps) is on your path

Workaround for JAXB behaviour change (for recent releases of JAXB, mcPreprocessor only worked the first 10 times);
see/subscribe to https://github.com/gf-metro/jaxb/issues/22

Xalan <= 2.7.2 can't handle astral characters: see/vote for https://issues.apache.org/jira/browse/XALANJ-2419
So:
(i)  workaround this when serializing XML
(ii) optionally workaround this when we use Xalan for XSLT, controlled by docx4j.properties docx4j.xalan.XALANJ-2419.workaround=true|false
[Comment: When will Xalan make a release which fixes this issue? This code will be removed if they do.]

RunFontSelector: basic support for Unicode astral characters

Performance improvement: property docx4j.openpackaging.parts.JaxbXmlPartXPathAware.binder.eager.* allows us to avoid unmarshalling via DOM

Handle McIgnorableNamespaces within NamespacePrefixMapper classes

XJC generated code for word/2010/wordprocessingDrawing

Repackage portions of org.apache.poi (mainly poifs) as org.docx4j.org.apache.poi
(and remove dependency on poi-scratchpad; remove Doc import since poi.hwpf dep is now absent)

Repackage santuario c14n (org.apache.xml.security) as org.docx4j.org.apache.xml.security. 
[Comment: Useful for c14n, but not essential to docx4j, so may yet be removed. Opinions welcome]

Avoid adding virtual styles to docx representing DocDefaults; this is now internal to StyleTree



Dependency Changes (relative to 3.2.x)
------------------

Removed: jaxb-xmldsig-core, poi-scratchpad, commons-lang

Added: 

		<dependency>
			<groupId>org.apache.commons</groupId>
			<artifactId>commons-lang3</artifactId>
			<version>3.4</version>
		</dependency>

Moved FOP/batik jars to separate project docx4j-export-fo

Bumped most deps to most recent available (except MOXy, where bumped to most recent compiled for Java 6)



Version 3.2.2  minor release
=============

Release date
------------

4 Sept 2015


Contributors to this release
----------------------------

https://github.com/sgrachov

Jason Harrop


Notable Changes in Version 3.2.2
---------------------------------

guard against XML Enternal Entity Injection attacks for some additional cases (the main cases were addressed in v3.2.0)

tune down certain logging

temp embedded font handling improvements (sgrachov, jharrop)

PDF (FO via XSL): insert blank page to honour sectPr/w:type oddPage|evenPage set on the following section

databinding/OpenDoPE: 

- support w14 checkbox, w15:repeatingSection

- property docx4j.model.datastorage.BindingHandler.Implementation (which defaults to BindingTraverserXSLT)
 
- ODH minor performance optimization

(X)HTML output: use ul|ol list items, if feature PP_HTML_COLLECT_LISTS is set and SdtToListSdtTagHandler is registered.

xlsx4j
------

Variable replacement in xlsx4j

pptx4j
------

Ensure VML namespace is declared on key parts



Version 3.2.1  minor release
=============

Release date
------------

3 October 2014


Contributors to this release
----------------------------

https://github.com/baudinseb/docx4j

Jason Harrop


Notable Changes in Version 3.2.1
---------------------------------

MailMergerWithNext (baudinseb): supports NEXT, useful for mailing labels

OpenDoPE: bookmark ID management

pkg Load classes: getSourceRelationships().add(r) for additional source rel 

Improvements to diffx (still not production ready though)

PresentationML/FontDataPart

Expose Base.partName, so MergeDocx v1.6.6 can use this docx4j





Version 3.2.0 
=============


Release date
------------

26 August 2014


Contributors to this release
----------------------------

BobFleischman
apixandru
Jason Harrop
Sven Jacobi 


Dependency changes
------------------

31mb1c1646 Add new dependency com.google.guava

Minimum Java version is Java 6 (since guava and ambassador are compiled for that)


Notable Changes in Version 3.2.0
---------------------------------

d150d9c7f6 *Security fix*  Configure DocumentBuilderFactory to disallow doctype declaration etc. (reported by Sven Jacobi)

FO/PDF output: miscellaneous improvements, including:

   header/footer height calculation
   Support for table row w:cantsplit property   
   ParagraphStylesInTableFix enhancements
   support FOP config font substitutions
   formatting of list item label   
   generally use per class logging, since this makes it easier to see where the message is generated 
   Add GlyphCheck; improve support for Arial Unicode MS 
   For Wingding etc symbols, use hAnsi font ; https://github.com/plutext/docx4j/issues/118 
   PDF events
   PDF (non XLST): support nested tables
   Workaround for missing space before fo:page-number-citation-last in FOP 1.1 output
   FO support for ptab align right 
   Create a suitable ConversionSectionWrapper, when continuous sectPr encountered, by using header/footer details from the previous sectPr
   Where appropriate (ie different page size), insert a page break
   Support css line-height 
   In HTML|FO\PDF output, ensure tblPr is not null - Try to behave gracefully if broken style is encountered (ie missing @w:type or @w:styleId) 
   w:br in FO output: Handling of vertical space 

31m0c0e45d *API change*  getContents now throws Docx4JException, instead of returning null in the case of error. 


New docx4j.properties
---------------------

	# PDF output; ability to specify font substitutions.  See src/samples/_resources
	# Avoid using both this and fontMapper.getFontMappings() for the same fonts!
	#docx4j.fonts.fop.util.FopConfigUtil.substitutions=fop-substitutions.xml
	
	# Defaults to org/docx4j/fonts/microsoft/MicrosoftFonts.xml
	# which is contained in the docx4j jar
	# If you need to override it in order to provide different file names for
	# one or more fonts, start by extracting and editing a copy of the existing file
	docx4j.fonts.microsoft.MicrosoftFonts=org/docx4j/fonts/microsoft/MicrosoftFonts.xml
	
	# In XHTML import, span/@style='background-color:red;' would usually become w:rPr/w:shd/@w:fill="ff0000"
	# Set this to true to use w:highlight instead 
	#docx4j.model.properties.PropertyFactory.createPropertyFromCssName.background-color.useHighlightInRPr=false
		
	# Defaults to org/docx4j/jaxb/mc-preprocessor.xslt
	docx4j.jaxb.JaxbValidationEventHandler=custom-preprocessor.xslt
	
	# The styles part content used by WordprocessingMLPackage createPackage
	# and by getStyleDefinitionsPart(true) where the styles part is null
	docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart.DefaultStyles=org/docx4j/openpackaging/parts/WordprocessingML/styles.xml
	
	# Used to try to activate a style (PropertyResolver.activateStyle) which isn't defined in the styles part
	docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart.KnownStyles=org/docx4j/openpackaging/parts/WordprocessingML/KnownStyles.xml
	
	docx4j.openpackaging.parts.WordprocessingML.FontTablePart.DefaultFonts=org/docx4j/openpackaging/parts/WordprocessingML/fontTable.xml
	
	docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart.DefaultNumbering=org/docx4j/openpackaging/parts/WordprocessingML/numbering.xml
	
	# Embedded Fonts - extract to dir
	# By default, docx4j will extract embedded fonts to dir 
	# ~/.docx4all/temporary embedded fonts
	# (creating it if necessary).
	#docx4j.openpackaging.parts.WordprocessingML.ObfuscatedFontPart.tmpFontDir=c:\\temp
	
	# .. placeholder to use instead of "Click here to enter text" 
	# Defaults to OpenDoPE/placeholder.xml, and if nothing is there,
	# will fallback to org/docx4j/model/datastorage/placeholder.xml (which is in the docx4j jar)
	#docx4j.model.datastorage.placeholder=OpenDoPE/placeholder.xml	
	# What is new is that you can override that location (ie so you don't have to create an OpenDoPE folder)
   
Pptx4j
------

d1b60a96e7 pptx4j: dedicated parts for slide comments 

b452e79852 Support for opening pptm/potx/potm files

Other Changes (non-exhaustive)
------------------------------

8e640dafb7 dedicated parts for VbaProjectSignature

9d714432db partName is now private; has getter/setter

e66884b830 Create rels part name dynamically
   
31mff84cf0  DocumentModel: use SectPrFinder to find the sectPr (which means it will now find sectPr inside content controls) 

31m0700196  preset Shape definitions

31mfbef8b9 Map font names case-insensitive, since Word treats w:rFonts attribute values case-insensitive.

31mfa767f6 RPr and ParaRPr inherit from RPrAbstract

31m7c9dd58 signature line attributes: add namespace; fixes https://github.com/plutext/docx4j/issues/121 

31m543713f Support for part representing userShapes added to a chart

31m265ee8b fixed code that generates textId (BobFleischman)

31m9a8b75c BinaryPart: Tidy up code and remove soft reference ByteBuffer. 

Import XHTML

    31m85b7a4d  In XHTML import, span/@style='background-color:red;' would usually become w:rPr/w:shd/@w:fill="ff0000" Now you can configure it to use w:highlight instead

    31m810ed9b LineSpacing: handle the CSS default 'normal' sensibly when importing 

31mdbf7dee StyleUtil: changes to isEmpty and apply semantics for Style objects
 
31m3845825 StyleUtil changes: - change to isEmpty semantics for Integer, BigInteger so that a value of 0 is not treated as empty (since otherwise eg spaceAfter 0 isn't applied) - pPr includes sectPr, so add PARTIAL implementation of areEqual and apply for sectPr

31mea22fb6  make jc final. it's used in a lot of places but only assigned once. (apixandru)

31m8edaddf For Oracle Java 8, use com.sun.org.apache.xerces.internal.jaxp.SAXParserFactoryImpl and com.sun.org.apache.xerces.internal.jaxp.DocumentBuilderFactoryImpl

31mdf84571 Workaround for Microsoft SQLServer Reporting Service (SSRS) 2012, which generates invalid docx 

31mf0fbd9f User can override org/docx4j/jaxb/mc-preprocessor.xslt with an xslt on their classpath named custom-preprocessor.xslt




Version 3.1.0 
=============


Release date
------------

23 April 2014


Dependency changes
------------------

mbassador 1.1.10 jar; see http://www.docx4java.org/forums/docx-java-f6/nightly-20140403-requires-mbassador-jar-t1852.html



Notable Changes in Version 3.1.0
---------------------------------

Events infrastructure, allowing a listener to subscribe to track progress of time consuming tasks (eg PDF output).
See for example https://github.com/plutext/docx4j/blob/master/src/samples/docx4j/org/docx4j/samples/EventMonitoringDemo.java

FO/PDF output: suitable room for header/footer


Other Changes (non-exhaustive)
------------------------------

Part remove - new method
VbaDataPart - namespace qualify attributes  

Fonts on Mac OSX - avoid NPE

docx Binding fixes for case where OpenDoPE parts are not present

docx fix for non-conformant Google Docs docx

docx PDF (and XSL FO) output 
- TOC dot leader tabs
- soft return reduce vertical space 
- computed style improvements for p in table
- Arabic numbering
- Arabic/Hebrew output: w:pPr/w:bidi and w:rPr/w:rtl handling
- Support bidiVisual property, to layout columns in rtl order for eg Hebrew
- Chinese improvements

pptx
- slides: use UTF-8, irrespective of default encoding

xlsx
- add bookViews/workbookView to workbook to ensure Excel 2010 doesn't crash when printing



Version 3.0.1
=============


Release date
------------

8 Feb 2014

Contributors to this release
----------------------------

David Becker
Jason Harrop
Anton Reshetnikov (batonez)
Dirk Rewoo


Notable Changes in Version 3.0.1
---------------------------------

OpenDoPE - Handle escaped Flat OPC ie bind rich text content (tag contains 'od:progid=Word.Document') 

Other Changes (non-exhaustive)
------------------------------

PDF/FO output - basic implementation of textbox handling (dependent on support in FO renderer)

61ea5a2 - FieldsPreprocessor ignore empty w:instrText elements
5a21b10 - Fields: handle nested p, eg w:p//v:textbox//w:p
e726d4d - MailMerger: handle quoted field name (containing spaces)
0057b7b - text box handling in MailMerge (David Becker)

56227b3 - OpenDoPE.  New  CustomXmlDataStoragePartSelector to identify the XML part being replaced
c672b1f - Renumber bookmarks in repeats
01203b6 - placeholder.xml - user can override with OpenDoPE/placeholder.xml
06a8f02 - od:Handler=Picture processes a rich text control containing an image
1525482 - OpenDoPE org.docx4j.model.datastorage.BindingTraverser.XHTML.Block.rStyle.Adopt option to automatcially apply linked paragraph style to bound escaped XHTML

cf9a517 - VML shape interfaces
87ac08f - use default font size of 10pt (same as Word)

5c297e1 - List numbering emulator - fix for lower lettering (batonez)

ba59b54 - xlsx4j getWorksheet(int index)
ab59e6c - xlsx4j ExternalLinkPart

7ee0ab5 - pptx4j getSlide(int index)
86f5ebb - pptx4j SlidePart marshal mc:AlternateContent 

1491394 - mc:AlternateContent JAXB model

ba560ca - Support Google AppEngine (GAE)

dd51255 - RunFontSelector bug fixes




Version 3.0.0
=============


Release date
------------

26 Nov 2013

Contributors to this release
----------------------------

ai
azerolo
bezda
EthanTsui
hpeng
Jason Harrop
jlesquembre
jeffbeard
fmmfonseca
meletis
pnml
Tinne
tj09
tstirrat
vollewijn
zluspai


Notable Changes in Version 3.0.0
---------------------------------

Logging: Use slf4j instead of log4j
 Move XHTML Import stuff into a separate project, to get rid of dependency on LGPL library.
Sample code has moved to src/samples
Docx4j facade (contributed by Alberto)
Extensive rearchitecting of PDF and HTML export (contributed by Alberto)
PDF output enhancements, especially tables (contributed by Alberto)
PDF and HTML output, without using XSLT (proof of concept)
PDF and HTML output use rFont font selection for different unicode ranges
Support for switching to/from MOXy as your JAXB implementation
PartStore interface: save a docx/pptx unzipped 
Use FOP 1.1 for PDF output, or optionally something more recent
Generate org.docx4j.math from ECMA 376 2ed
Update SML to ECMA 376 4ed transitional 
MERGEFIELD and DOCPROPERTY field improvements, including formatting switches
Support XPath operations on all docx, pptx and xlsx xml parts
Support for portions of [MS-DOCX] (w14,w15 namespace support)
Update pml to ECMA 376 2ed
 

Other Changes (non-exhaustive)
------------------------------

1045e36 - OpenDoPE pictures: reuse template picture (if present), for size, positioning etc

6724f06 - Make build compatible with Java 7 (alberto) 

c018431 - Images: Make configurable whether GC is performed prior to temp file deletion

d0e0bfe - Data binding: where XPath returned is empty, add placeholder content (workaround for some patch levels of Word 2010 x86 where multiline is true)

0bf7610 - BinaryPart getBytes() method 

1ca228f - a table without rows or a row without cells produces invalid fo (alberto)

59b03a9 - OpenDoPE: Take Word styles into account in importing XHTML 
e276493 - Support using a customised WriterRegistry 

98e88d7 - Binding: if FLAG_BIND_INSERT_XML is not set, allow null XML data

eddec90 - Convenience methods to add and remove slides 
23c42e5 - User friendly get/setContents methods (more intuitive than get/setJaxbElement) 
4f9ed48 - userData is Map<String, Object>
0485568 - Support custom ID on <img element 
2e1ec6c - HTML via XSLT: enable use of user defined ConversionHTMLStyleElementHandler (and script handler) 

26ca4f1 - New method NumberingDefinitionsPart resolveLinkedAbstractNum which updates abstract list definitions which have w:numStyleLink 

aa3ff88 - doc defaults style: - setup once only - make sure this is done before fontsInUse() 
          - fix regression in PropertyResolver (documentDefaultPPr, documentDefaultRPr) 

68ddc14 - improvements to finding sdt context (block, inline etc)

f8d3303 - differencing: add some common required namespaces 

afa87e3 - ThemeOverridePart

090b367 - Bugfix: retain picture control 

aa52ce2 - getBinder() create binder in case where user has manually set jaxbElement

b56ccb6 - new method getDefaultTableStyle() 

5e08f16 - fix for duplicate FORMTEXT results 

5f0a4aa - Package for classes which find specific objects via traversal 

f2bb6b4 - 2.8.1.8 remove <w:highlight w:val="lightGray"/>, if present

641d032 - Ensure table integrity in face of sdt removal 

4401138 - Convenient getGlossaryDocumentPart() 

8d14ba3 - Ability to specify what CSS font-size 'medium' is in points 

763aa09 - add extra processing option to remove SDTs bound to an empty/non-existing/void XML location which would otherwise prompt the user for data upon opening the file in Word. 

df64bd5 - MERGEFIELD multiline output (tokenises on the newline character, the carriage-return character, and the form-feed character)
696dbe3 - Ability to convert MERGEFIELD to FORMTEXT, so output can be edited when editing is restricted to fields (from 2.8.1.7)

f70a80e - HTML output: Basic support for images in header Fixes Issue 10 

63489de - Simple support for \* MERGEFORMAT 

ee744d6 - RemovalHandler: For od:resultRepeatZero or od:resultConditionFalse, remove the content as well. 

07730b9 - table cell shading from background color

6fc31ea - Workaround for OpenXML SDK 2.0, which writes Target="/word/document.xml" 

863f31a - w:tc integrity, nested table case
99fe79b - Move minimiseContentOfSdtCell (previously eventuallyEmptyList) to OpenDoPEIntegrity, and handle case where there is no nested table. 

7a69cd9 - Fix for xml:space being dropped in return from BindingTraverserXSLT 
5509360 - A content control with SdtPr w:dataBinding and w:text which contains a w:hyperlink will prevent Word 2007 from opening the docx, 
          so if there is a w:hyperlink, remove w:dataBinding and w:text (if present).

6cd99a7 - Update RemovalHandler to handle BINDING_RESULT_CONDITION_FALSE and BINDING_RESULT_RPTD_ZERO 
e1f1dca - OpenDoPEReverter - initial implementation 

e3cc9e4 - Get rid of BINDING_ROLE_RPT_INSTANCE = "od:RptInst"  entirely, because it became redundant after introducing 
          "od:RptPosCon" processing (conditional inclusion dependant on position in repeat), which requires each entry 
          (ie including the original) to have the same tag (od:rptd).

c3d8c66 - Improved diagnostics for case where XPath returns empty result set 
5f7af4b - BindingHyperlinkResolver, which can be overridden if you want to customise hyperlink handling. 
          You can override what is recognised as a URL, and how that is converted into a hyperlink. 
11f8607 - Fix NPE in conjunction with almost empty documents (tinne)
7b26726 - Added conversion support for some css properties (ai-github)

6180c8f - throw InputIntegrityException if not found 

6be807b - Workaround for Word 2010 not displaying all spaces where you have multiple FORMTEXT in a single run 

7eb5b5e - Only canonicalise the fields we're able to update: namely MAILMERGE and DOCPROPERTY 

c78d336 - Field canonicalisaton: better support for nested fields 

ca573ae - field canonicalisation: missing separator case - bug fix 

ea1d741 - There can be more than one style which isn't basedOn another, so don't make such a style the root of the hierarchy.  
          Instead, a child of root. 

9e806af - Use type of main part to create pkg

793fdd7 - Fix for ClassCastException in eventuallyEmptyList, where SdtCell contains another SdtCell 

6c9870f - Option to retain instrText in output of MERGEFIELD processing. 

130ff05 - FieldsPreprocessor - minor refactor (extract method) 

6f442cf - VBADataPart now has JAXB representation; VbaProjectBinaryPart now extends OleObjectBinaryPart. 
          VBADataPart works for a docm; I haven't seen an xlsm with a VBADataPart, so will have to wait til one turns up to get this right. 

e49e436 - XSDs from S-OFFMACRO2] 

ec53dab - Use Hyperlink model/writer in HTML output. 

0866667 - Ensure tables meet XSL FO requirements (table body present, and all header rows precede body rows). 
79ad93f - Check for "continue" as a vmerge value in cells, otherwise rowspan might not be calculated properly. (TJ09)

5eb0d35 - update to diffx-0.7.4 (BSI)

d72e3e4 - use decimalSymbol specified in document settings part 

a584bbd - Ensure there is just a single run between SEPARATE and END

df9afd6 - Import Word 2003 XML. Proof of concept. 

88e2134 - new Docx4jProperties: docx4j.javax.xml.parsers.DocumentBuilderFactory.donotset,
           docx4j.javax.xml.parsers.SAXParserFactory.donotset 

0c43b5b - EmbeddedPackagePart new method extractPackage() 

193165b - CTM: Recognise OleObjectBinaryPart 
          OleObjectBinaryPart: display OLE Directory to output stream 

120183f - Cambria in headings is by virtue of theme major font; follow that logic.

63c61bf - simplifying AlternativeFormatInputPart with better use of enum (zluspai) 

a947e6e - Header|Footer part, Styles, Numbering now extends JaxbXmlPartXPathAware 
 
8908a82 - VerticalAlignment css value "super" 

ec6c723 - Bug fix: Change content type for mht to "message/rfc822" (Zoltan Luspai) 

7c258e0 - Support XPath operations on all pptx JaxbPmlParts

38340ac - new method List<JAXBAssociation> getJAXBAssociationsForXPath 
          existing getJAXBNodesViaXPath now throws XPathBinderAssociationIsPartialException

3b88e64 - xlsx getJAXBNodesViaXPath

83f2b4f - Workaround for Powerpoint 2010 bug reading AlternateContent element.
7127794 - bug fix: XSL FO doesn't like font color #auto 
0d1feb4 - FieldUpdater: new class which can update field values (currently DOCPROPERTY) only independent of PDF output. 

4071a24 - HTML output: honour indentation specified in numbering. 

2bfe95a - PDF numbering first line indentation now works  

96fb0d2 - Numbering first line indent: basic support 

8993259 - BigInteger apply: still use source if its zero. We need to honour things like <w:ind w:firstLine="0" /> 

3f34e12 - Numbering in PDF output: get hanging indents right. 

93e87a1 - page-numbering: only specify initial-page-number on fo:page-sequence if start number is specified in sectPr.

0de7c01 - Inherit default header or footer from previous section if this section doesn't have one, 
          irrespective of whether this section has a first page header/footer. 
1876991 - Fix for org.apache.fop.fo.pagination.PageProductionException: Subsequences exhausted in page-sequence-master 
          which occurred where a sectPr contained a first page header or footer only. 

49bdfdb - FOP configuration changed after FOP 1.1.  Our FOP configuration now supports FOP before or after 1.1. 
          This means you can use FOP 1.1 to get around FOP's page-break-before bug. 

3a2128e - Workaround for org.apache.fop.fo.ValidationException: "fo:flow" is missing child elements. 
          Required content model: marker* (%block;)+ which occurs if a docx contains a single p containing a sectPr, 
          or consecutive p each containing sectPr.

aa16a2c - Implement java:org.docx4j.convert.out.Converter.getFootnote 
4d5039d - Sketch of line spacing conversion 

545f3f0 - field formatting unit tests. 
1e5cf3f - Specify character style on each run 

d279d80 - Set spacing in documentDefaultPPr
           - in HTML via XSL output, use that; also get default p style ID properly. 
          - propertyresolver: call createVirtualStylesForDocDefaults() instead of duplicating code 
c2129ec - Follow spec rules for when formatting switches apply (outline). 
b67a875 - numbering formatting switch 
81d3952 - DOCPROPERTY processing in PDF output. 
71f7f94 - JAXB model for coverpage properties 
d12aaa1 - Fix getJAXBNodesViaXPath v3 NPE for v3 

206399d - Fields - bug fix in canonicalisation of instrText (merge multiple); and add FieldDiagnostics sample. 

d777360 - CT_TblLook from transitional 4ed; fixes https://github.com/plutext/docx4j/issues/53

1b49869 - XHTML content controls - use cc rPr + rPr derived from CSS EXCEPT default font color and default 11pt. 

6712f6f - Honour rPr provided in escaped XHTML's SdtContent, unless overridden in the CSS. 

7c65db6 - Experimental VariableReplace method (avoid unnecessary unmarshal/marshal steps) 

6eeb0ad - w3CDomNodeToString: emit XML! 

4aa0860 - traverse w:object/w:control 

16680f9 - Find Calibri etc on Mac OSX 

be607ea - Bugfix: preserve PPr in MERGEFIELD processing

003e5c5 - Correct semantics for parent/child 

1c1190f - Fix for issue 46 (POI uses default .xml content type to identify pkg) 
ded7bbd - NotesSlidePart support 
5f354f3 - CxCy support for SldSz 

054090e - Handle sectPr within content control 

db062c6 - Handle continuous sections properly 

db4a839 - Alberto Zerolo patch of 22 January, including support for evenAndOddHeaders flag. 

68d88b4 - When there is no mc:Fallback, remove the mc:AlternateContent entirely (rather than hoping for the best with mc:Choice[1]).  
          See http://www.docx4java.org/forums/topic1326.html 

6a9b61a - Apply patch contributed at http://www.docx4java.org/forums/docx-java-f6/xhtml-docx-npe-during-loading-image-with-wrong-url-t1333.html 

3f3bf5c - (X)HTML output - whether this is well formed XML or not is now configurable in docx4j.properties 

8422e3c - Alberto Zerolo's header/footer contrib 

3a48581 - Update SML to ECMA 376 4ed transitional (with support for xml:space in Shared Strings part) 

53d785d - Support xml:space in shared strings table. This was missing from the XSD; 
          but its absence causes files Excel can't open! 

8cc41a2 - xpathDate - support StandardisedAnswersPart. 

c31cdb2 - NonXSLT: support for hyperlinks

9c04408 - Support for nested tables

565403a - PDF output: ignore bookmark between table rows, so table processing works. 

4e442a0 - Remove old LoadFromZipFile.

1717906 - Lazy unmarshalling

392821e - Separate the loading of a package, from its physical store 

2088538 - Context: display manifest from JAXB jar mc-pre: ignore attributes 
          ConvertOutPDF: workaround for FOP bug where first P has page break before.

0a871e4 - bug in public static boolean isEmpty(BooleanDefaultTrue booleanDefaultTrue), pointed out by hpeng 

0cb3c68 - XSLFOExporterNonXSLT is a Proof of concept of generating XSL FO without using Xalan/XSLT.  
          This approach is faster and less memory intensive.

305b3b8 - interface CustomXmlPart implemented by CustomXmlDataStoragePart and JaxbCustomXmlDataStoragePart.  
          customXmlDataStorageParts collection is now Map<String, CustomXmlPart> 

1948858 - Preserve mc:AlternateContent in a pptx slide's p:controls 

5f52ecd - table handling improvements, contributed by Alberto Zerolo

d480a83 - Notes regarding FOP r1356646 (after FOP 1.1), in which FopFactory.newInstance() was replaced with FopFactory.newInstance(URI) 

72d061b - Fix for cases where getParent is broken, so it can be used in traverse

daf2570 - Mechanism to allow a dev to associate arbitrary data with a package or part. 

7e62425 - Call setPartShortcut, even if this part has been encountered already 
          (since for pptx, more than 1 slide typically use the same layout part) 

9e0590a - For break-before false, set value to auto in XSL FO output. 

01d31ba - Support for converting MERGEFIELD to data bound content controls.
2b1b408 - Convert a docx containing variables ${--} to bound content controls. 
c7384bd - Convert variable replacement templates to OpenDoPE content control databound template. 

5f587bd - Bug fix: mc-preprocessing for XLSX (ie other than Context.jc) 

afd9610 - Helpful error message if your JAXBElement is null 

d963e2a - OpenDoPE optional standardised answer file format. 
14d7df9 - Support for switching to/from MOXy as your JAXB implementation

9e5cf5f - Generate org.docx4j.math from ECMA 376 2ed, to address ST_OnOff issue. 
          (see http://stackoverflow.com/questions/10811078/xmldirectmapping-no-conversion-value-provided ) 

5a43e01 - bookmarkEnd, moveFromRangeEnd, moveToRangeEnd  all use CT_MarkupRange. wml.xsd contained a proposed change, 
          so that only bookmarkEnd does, but corresponding org.docx4j.wml was never generated. So comment out this change  
          until such time as we're ready to run XJC. 

be02784 - data constraints
6e79bf0 - FOP 1.1 
f57d41e - Remove od:rptd 
5c0c945 - Handle case where pPr.getNumPr().getNumId() is null 
e393fc5 - Added sample program to edit an embedded chart in a PowerPoint presentation (jeffbeard)
a5e7ca8 - Added XmlRootElement annotation that was causing an Exception when attempting to write an Excel spreadsheet
          to a disk file. In this use case, the spreadsheet was embedded in a PowerPoint slide as the backing store for a chart. 
5997616 - Update pml to ECMA 376 2ed. Want this for its revised CT_Control. Closing https://github.com/plutext/docx4j/issues/13 
0ea48f4 - expose getStyleById method 
9ae0190 - Improvements to numId/ilvl identification 
389af95 - VML text box: avoid possible NPE 
dff682d - header/footer documentation & test cases 
e8eecf8 - Code refactored Handle top position with and without header
9121390 - Header and footer keep the layout as applied after PDF conversion
da8f9c5 - Merge pull request #33 from jlesquembre/upstream #[32m(12 months ago)#
fa71a43 - First approach to improve margin transformation from docx to pdf 
85455e6 - Preserve the formatting of the rest of the paragraph content. 
1868a04 - Bug (in 2.8.1) fix: tr/tc finder, don't look in nested table.
30ebd56 - refresh the document model, so it can know about headers/footers added programmatically #[32m(12 months ago)#
c497c45 - skip external relationships in RelationshipsPart.getRel() (fmmfonseca)
c16344f - TraversalUtil: traverse into hyperlink in Anchor and Inline
417c377 - Prevent malformed uri exception when supplying a file path with no protocol. Fixes #26 (tstirrat)
61af02f - support table row height in PDF output



Version 2.8.1
=============

Release date
------------

30 September 2012

Contributors to this release
----------------------------

Jason Harrop
Olivier 'olabrosse'  
sgrachov
bezda
tstirrat
Nanocom
dmole

Notable Changes in Version 2.8.1
---------------------------------

improvements to XHTML import
support for OpenDoPE complex conditions 


pptx4j
------

b6c12c8 - make getSlideLayoutOrMasterId public  
c8f6b33 - addSlideIdListEntry(SlidePart slidePart, AddPartBehaviour mode) 


content control databinding (OpenDoPE) changes
----------------------------------------------

128853a - support for OpenDoPE complex conditions 
8675678 - OpenDoPE od:RptPosCon bugfix 
68fb8bc - Databinding for date content controls  
dd3ed9a - Distinguish repeat instances, so "and" between repeat items still works when a repeat is re-used. 
049ebe9 - Support for od:RptPosCon (retain/delete a content control sensitive to position in a repeat)  
6a19661 - Make merge sample work where OpenDoPE parts aren't present; add sample data  
 

Other Changes (non-exhaustive)
------------------------------

13070d5 - XSL FO PDF output Support for w:customXml
7148124 - HTML non XSLT Use \u2022 for bullet  
d68261a - Get the part from whatever package its rp thinks owns it (useful for MergePPtx) 
d0deb52 – HTML table output: find tc nested in other content  
8bdc83f - HTML table output: Improved approach to finding tr, tc\
4872d98 – XHTML import: rudimentary support for table borders off  
c9a1a35 - Bugfix in picture content control binding, contributed by Olivier 'olabrosse' 
c7acf15 - New method performMerge(WordprocessingMLPackage input, Map<DataFieldName, String> data, boolean processHeadersAndFooters 
80ea26f - Fix for https://github.com/plutext/docx4j/issues/11 Don't attempt to normalise image extension. 
8009929 - Support for MailMerge into headers/footers  
08ec3f1 - Basic support for EastAsian (eg Chinese) fonts (eg SimSun) in PDF output.  
0b943b7 - Fix for class cast exception in JAXB which resulted from implementing ContentAccessor interface on EndnotesPart and FootnotesPart.  Those parts no longer implement that interface.  
c889549 - Possibility of doing the binding step, without using XSLT
59abc02 - Sketch of TextDirection (WIP).  
eac9a9f - Prefix mappings for OpenDoPE answers, XForms, XML events, and XSD  
a0c898a – HTML non XSLT Add a method for exporting a specific block level content object; and getCss() 
19086e4 - workaround to support color:# as in <span style="color:#ff000"> 
cc29ed0 - docx4jexception instead of npe when attempting to load bad zip file  
cb01aa3 - diff doesn't work for 5000+ elements 
afd9a70 - utf-8 in font names 
031d9ec - Made CTTxbxContent implement ContentAccessor 
940cfba - FldChar support for TraversalUtils  
20bdafd - better cell margins for pdf  
932843c - first-line indent support for pdf  
ebaadc7 - Fixed NullPointerException when (invalid) numbering overrides are set to override a non-existent numbering definition. 
83d6e8a - Handle paragraph space before and after in HtmlExporterNG2 output 
eb2b366 - Save existing System.getProperty("javax.xml.transform.TransformerFactory") and restore.  
57404de - Move choice of DocumentBuilderFactory from XmlPart, to XmlUtils. This and SAXParserFactory is now configurable via docx4j.properties. 
b91e4f1 - SAXParserFactory can be read from docx4j.properties 
1066a9e – XHTML import fixes in course of importing several pages from Wikipedia: - nested tables (insert empty p; hack to fix hierarchy) - hyperlink inAlreadyProcessed - lax table next cell null 
9c3ffd0 - Fixed handling of special characters (bullet, non-breaking space) by avoiding use of character entities.  Instead, use UTF-8 characters in Java extensions (ie \u...) 
523823c - Use DOMResult, so we can use part.unmarshal, which should create a binder where possible  
d4fa494 - Support base 64 encoded image in data URI 
18fdf42 - Word for Mac 2010 doesn't set title  
b29b9cd - Configurable regex, to limit to common fonts in order to avoid java.lang.OutOfMemoryError: Java heap space  
3ae1448 - Footnote/Endnote parts implement ContentAccessor  
c2dc9cb - Improvements to XHTML import (tables)  



Version 2.8.0
=============

** docx4j source code is now on GitHub. Our SVN repository is obsolete. **

Release date
------------

24 May 2012

Contributors to this release
----------------------------

Jeromy Evans
Jason Harrop
Arnaud Kleinpeter
Pierre
Tinne

Notable Changes in Version 2.8.0
---------------------------------

XHTML import

org.docx4j.samples reviewed

svg JAXB content model moved to its own project on Github, and uploaded to Maven Central 
svg JAXB content model moved to its own project on Github, and uploaded to Maven Central 

[1727] Field processing infrastructure, and [1732] MERGEFIELD processing

HTML export option without using Xalan/XSLT

xlsx4j
------

40056bc - Convenience method getSharedStrings() 

pptx4j
------

89be7a1 - Add XPath support to SlidePart 

OpenDoPE changes
----------------

Support binding/import of escaped XHTML content

[1763] Support pictures in repeats (for this, a picture content control must have an od:xpath tag)
469e126 - Make XHTML work in a repeat 

Other Changes (non-exhaustive)
------------------------------

[1729] Improved approach to determining appropriate NamespacePrefixMapper
[1736] Headers/footers: Work around for class cast exception in BinderImpl.unmarshal
[1741] Add element name="compatSetting" and type="CT_CompatSetting" from ECMA-376 2ed to wml, so Word 2010 can detect docx as native
[1745] Numbering: Support w:startOverride
[1746] Numbering: Support for DECIMAL_ZERO (01, 02, 03 ..) and basic support for "Legal" numbering
[1747] Numbering: w:isLgl
[1751] XPath-aware deep copy
[1754] Improvements to indentation (direct indent values are given priority over values in numbering, which in turn is given priority over values in styles), plus associated unit tests.
[1758] For Oracle's Java 1.7, System.setProperty("javax.xml.parsers.SAXParserFactory", "com.sun.org.apache.xerces.internal.jaxp.SAXParserFactoryImpl");
[1760] Convert first line and hanging indent to CSS (using text-indent). 
[1762] For superscript, FO property corrected to "super"
[1764] Traverse to DML pictures
[1767] Improvements to bestmatching font mapper
[1774] Open a .potx file (powerpoint template)
[1775] Interfaces for dml.chart
[1776] Internal hyperlinks sample
[1777] Convenience method to create hyperlink to bookmark, plus example of use
[1778] Read docx4j.properties for page size & margins
[1779] Fix for getAllAppenders issues (slf4j)
[1784] XmlSignature part, which uses JAXB representation of xmldsig-core, contained in separate project
33b2ab1 - Support reading a password protected docx (which is a compound file)
4a6604a - Add Eclipse project configuration 
887b5ac - Introduce abstract class JaxbXmlPartXPathAware, which MDP, header/footer etc extend
1b75487 - XmlPart: Use a document builder, even if Xerces (Apache's or Sun's) is not available
e1b616e - Create VbaDataPart and VbaProjectBinaryPart
54f2fad - AltChunk handling improvements 

Version 2.7.1 
=============

r1601-

Release date
------------

14 October 2011

Contributors to this release
----------------------------

Albert Aymerich
alberto
Antoine
Jason Harrop
y.rolland

Notable Changes in Version 2.7.1
---------------------------------

Preparation for including docx4j in Maven Central

[1605-1610] mc:AlternateContent preprocessor, allowing graceful degradation of Word 2010 specific content

[1604] docx4j.properties, supports configuration of default page size, margins, orientation; also ability to set some of the doc props metadata (Application & AppVersion; dc.creator & dc.lastModifiedBy).

[1631, 1637] HtmlExporterNG2,(Pdf)Conversion, SvgExporter: storing any images is delegated to a
ConversionImageHandler that may be passed as a conversion parameter. Default implementation: DefaultConversionImageHandler

VFS stuff moved to docx4j-extras

OpenDoPE changes
----------------

[1639] Change static OpenDoPEHandler design to instance-based design, with objective of making it thread-safe.

[1645] When binding, create hyperlinks out of text containing http://

[1653] Handle unwrapping correctly in ShallowTraversor, so JAXBElements stay wrapped, and we don't risk a marshalling exception for any which don't have an @XmlRootElement annotation.

[1658] Word can only resolve an XPath binding which results in an element (as opposed to a boolean, integer, string or node-set). OpenDoPE processing can handle these other results types (some of them anyway).
Up until now, that processing was done in OpenDoPEHandler. Now it is done in BindingHandler and bind.xslt, for consistency with how normal Word XPath bindings are handled by docx4j.

[1662] Bind picture correctly where parent is another content control.

Other Changes (non-exhaustive)
------------------------------

[1613] Header and footer parts use XPath binder

[1679-80] create image part directly from file

Version 2.7.0 
=============

Release date
------------

8 July 2011

Contributors to this release
----------------------------

alberto
amdonov
azeloro
Dave Brown
Jason Harrop
Marcel
Patrick Linskey
ppa_waw
Richard
Tinne

Notable Changes in Version 2.7.0
---------------------------------

Improvements to Maven build

ContentAccessor interface

AlteredParts: identify parts in this pkg which are new or altered; Patcher 
which adds new or altered parts.

Support for .glox SmartArt package (/src/glox/) 

JAXB RI 2.2.3 compatibilty

OpenDoPE improvements (see below) 

xlsx4j
------

[1455] Support for Spreadsheet Comments.

[1494] Detect /xl/workbook.xml as WorkbookPart, rather than DefaultXmlPart.  
Add convenience method getWorkbookPart

pptx4j
------

[1539] Better support for slide size.

[1549] Convenience method to get MainPresentationPart

OpenDoPE changes
----------------

[1339] OpenDoPEHandler: Pre-processing step evaluates an od:xpath which doesn't have a corresponding w:databinding.  
This is designed to handle an XPath expression which evaluates to a boolean or number, rather than a node.

[1389] Generalise applyBindings, so that it should work on not just a DocumentPart, but also a header or footer part.

[1390] Act on databinding for content controls of type picture.

[1423] Support w:multiLine data binding.

[1441] scale image based on content control size

[1449] Handle a databinding which points to Core or Extended Properties, or CoverPage props.

[1453] Traverse into text box.  Handle content control in text box.  

[1506] Process Header and Footer parts as well.

[1547] Tinne's patch of 20 June, which takes the Jan-Willem van den Broeks XPath grammar and builds it into a rewriting parser that enhances xpath expressions just the way that is needed. Thus, all xpath 1.0 expressions can be used.

Other Changes (non-exhaustive)
------------------------------

Various PDF & HTML output improvements

Tuning of log levels; removal of some System.out.println

[1333] Fix for image part naming.

[1344] UnitsOfMeasurement, fix for Germany, where they use a comma as decimal separator instead of a point.  Solves issue in FOP

[1352] Rework header/footer model to take account of "same as previous" and whether first page header/footer is active or not.

[1356] Code cleanup: remove old approaches to HTML generation.

[1358] Allow for user-defined handlers to prepare HTML output depending on the value of an sdt tag.

[1396] docx4j is not dependent on Xerces (other than in XmlPart), but Websphere (presumably using IBM JDK) doesn't have Sun's Xerces implementation, so use real Xerces if it is on the class path

[1412] Add XPath support to header part.

[1416] coarser grained ways to tokenize text when
diffx turns XML into a stream of events. The current diffx stuff creates
a token for every word, and on large documents, the diff algorithms become
unwieldy in terms of memory usage/time. Coarser text splitting makes fewer
events.

[1432] interface to getSdtPr
[1437] SdtElement interface; CTCustomXmlElement interface

[1461] VML generated classes, based on ECMA 376 1ed (rather than earlier draft).  

[1470] Make docx4j compatible with JAXB RI 2.2.3 unmarshalling

[1479] extension to TraversalUtil, which allows you to define the tag you are interested in as a generic of the visitor class.

[1480] StyleUtil: styles areEqual, isEmpty, apply

[1481] Bugfix: Handle internal HYPERLINK 

[1487] MetafilePart to extend BPAI, so WMF images can be added.

[1492] Support for http://schemas.openxmlformats.org/officeDocument/2006/bibliography

[1536] Support for common paper sizes.

[1537] Knowledge of "well known" margin settings.

[1556] Native support for bitmap (bmp) images

[1569] Configure log4j automatically if necessary; paves the way for all System.out.println to be removed.

Version 2.6.0
=============

Release date
------------

18 Nov 2010

Contributors to this release
----------------------------

Jason Harrop

Major Changes in Version 2.6.0
------------------------------

OpenDoPE ("Open Document Processing Ecosystem") v2.2 implementation for generating documents using repeats, conditionals and component inclusion.
Implementation now lives in model/datastorage package.

TraversalUtil class, which makes it easy to find things in the main document part (an alternative to XPath), and optionally, do something to them

Dependency cleanup, now uses FOP 1.0, and standard Xalan 2.7.1

Other Changes (non-exhaustive)
------------------------------

[1177] PDF output: set margins in layout masters; make room in region body margins for header & footer; set header & footer extents manually
[1182] Support for page number field <w:fldSimple w:instr=" PAGE   \* MERGEFORMAT ">
[1196] Ensure docx4j can be built using either ant or maven, with only one of the JAXB implementations (Java 6 or RI) required
[1212] Basic support for paragraph shading and borders in PDF and HTML output.
[1217] Bug fix: image part naming
[1220] If there is w:pPr/w:pStyle, we must honour any rPr in the pStyle (reinstate code commented out months ago)
[1231] Use official xmlgraphics-commons-1.4
[1232] Make it possible to run certain samples from the command line.
[1234] Use FOP 1.0.; Include source code for fop-fonts, as org.docx4j.fonts.fop. Move panose to org.docx4j.fonts.foray
[1235] Include @sub-font in FOP config; this is required for TTC
[1238] Use standard Xalan 2.7.1 instead of our patched version; remove references to DTMNodeProxy
[1262] Use style0 as default para style for docx from OO
[1270] Support full justification in XSL FO
[1273] HTML output: when test="contains(./w:sdtPr/w:tag/@w:val, '@class=collapse')" allow the sdt to Collapse.
[1295] Methods to check whether partname is already in use.
[1302] Pass Relationship to newPartForContentType so AlternativeFormatInputPart can be detected.
[1306] EmbeddedPackagePart
[1307] OpcPackage: don't create props parts, merely because user has asked for one. CorePart: set JAXB context correctly. Rels part: relId generation altered

pptx4j changes
--------------

[1179] Basic support for images in pptx svg in html output
[1180] Alter slide to html/svg api, to make it more obvious you are processing a slide, and doing so one at a time.
Only show text box with a red dash border if debug level logging is enabled.
[1185] Support Word 2003 page numbers in PDF output. ie <w:fldChar w:fldCharType="begin"/> <w:instrText xml:space="preserve">PAGE  </w:instrText>
<w:fldChar w:fldCharType="end"/>
[1198] Method for creating a slide; don't do that when creating package.

Version 2.5.0
=============

Release date
------------

15 July 2010

Contributors to this release
----------------------------

Jason Harrop

Major Changes in Version 2.5.0
------------------------------

[1152] XPath query which returns live JAXB objects
[1158] Content control pre-processing for conditionals, repeats.
[1167/8] PDF conversion via HTML or iText moved from main source tree;
       iText, xhtmlrenderer and pdf-renderer dependencies removed.

Other Changes
-------------

[1152] Content control data binding xpath namespace stuff integrated into NamespacePrefixMappings.
[1164] SaveToZip: .xml extension implies save as Flat OPC instead
[1164] XmlUtils.unwrap

Version 2.4.0
=============

Release date
------------

9 July 2010

Contributors to this release
----------------------------

Jason Harrop

Major Changes in Version 2.4.0
------------------------------

[1135] PDF via XSL FO: header/footer support for more than 1 section
[1134] JAXB representation of XSL FO

Other Changes
-------------

[1140] Try harder to delete add image temp file
[1139] HTML, PDF: highlight wholly unimplemented features, only if debug-level logging is enabled.
[1131] Enhancements to XSL FO output
[1130] Support for .dotx and .dotm
[1129] Fix instances of "Two classes have the same XML type name -- Use .. @XmlType namespace to assign different names to them."
[1127] PDF output: Handle images in headers/footers
[1126] MetafileEmfPart now extends BinaryPartAbstractImage, so EMF images can be added to the docx.
[1125] Add @XmlRootElement to CT_MarkupRange, indicating it is bookmarkEnd.
XSD: create new types CT_MoveFrom|ToRangeEnd, so elements moveFrom|ToRangeEnd don't get confused with bookmarkEnd. TODO: havn't run xjc on this new xsd.
[1121] Support for 4 SmartArt parts.
[1120] XML parts which we don't specifically know how to handle: load these as xml parts (previously they were loaded as binary parts).
[1107] When creating image part names in BPAI, use the generated relId as the image name.
[1102] Support for ActiveX parts.  Previously the Xml part was being represented as binary, and hence encoded in output.
[1098] Support image of type anchor, not just inline.
[1078] Support for WMF (but not EMF, yet) as SVG in HTML output.

pptx4j changes
--------------

[1088] SVG output: Paragraphs of large text in a box with a border, need a reduced top-margin.
[1087] Basic character formatting in SVG output
[1085] Convert line to SVG
[1083] JAXB representation of SVG 1.1

Version 2.3.0
=============

Release date
------------

17 Feb 2010

Contributors to this release
----------------------------

Jason Harrop
Holger Schlegel

Major Changes in Version 2.3.0
------------------------------

[1044] pptx4j
[1041] More complete DML, generated from TC45 1.0 final, using dml__ROOT.xsd 
[ 956] Basic implementation of styled tables in xsl fo.  More work needed on border conflict resolution.
[ 949] Table styles in HTML NG2 output; borders, shading, vertical alignment
[ 943] Added DocumentModel. DocumentModel is a list of SectionWrappers; a SectionWrapper has a HeaderFooterPolicy, PageDimensions and sectPr.
HeaderFooterPolicy moved to new package, as there will be 1 per SectionWrapper.
[ 923] introduce model/Property, to handle property conversion to CSS, and to XSL FO, more cleanly.
Adds conversion from CSS.      
[ 912] HtmlExporterNG2, which uses new StyleTree to take advantage of CSS cascade/priority rules to apply effective styles.

Other Changes
-------------

[1050] Renamed Package -> OpcPackage
[1039] Original dml-* from EcmaTC45 OOXML v1.0 final
[1036] Original pml-* from EcmaTC45 OOXML v1.0 final 
[1024] Footnotes in PDF via XSL FO.
[1015] Support for footnotes and endnotes in HTML.
[1008] added docs/Docx4j_GettingStarted
[1003] Remove dom4j stuff
[ 997] Basic support for list indentation in PDF via XSL FO
[ 990] Updated fop jar to include support for wingdings and other TrueType fonts with symbol character maps (patched with fop r891181 of 20091216)
[ 983] Support for adding linked (as opposed to embedded) images.
[ 979] Basic support in pdf via XSL FO, and HTML NG2, for bookmarks, hyperlink, symbols, w:pict.
[ 977] PDF via XSL FO: basic support for paragraph numbering
[ 975] JCR: Methods to get content as string (workaround for ALFCOM-3049)
[ 974] Handle w:t[@xml:space='preserve'] in NG2
[ 962] Example: CopyPart.
[ 962] New method setPartName(PartName newName), which is useful if you want to rename a part.
[ 960] Mechanism for passing state during the conversion process
[ 955] altChunk
[ 932] DocPropsCustomPart: When setting property, overwrite existing property with same name.
[ 930] Converter infrastructure can be used for incoming conversions (eg HTML table to w:tbl)
[ 928] Model interface: remove Converter arg from build method 
[ 925] Regenerated classes from wml.xsd, having added EG_MathContent back in to EG_RunLevelElements
[ 924] New method Context.getWmlObjectFactory(); we only need one instance of the ObjectFactory..
[ 922] new UnitsOfMeasurement class
[ 909] LoadFromZipFile can conserve memory by not loading the contents of binary parts
[ 905] Modify load method to also support loading a Flat OPC .xml file
[ 903] Bug fix in revised deepCopy method: use JAXBContext parameter properly

Version 2.2.2
=============

Release date
------------

17 Sept 2009

Contributors to this release
----------------------------

Jason Harrop
Holger Schlegel

Major Changes in Version 2.2.2
------------------------------

[888] Generate classes from shared-math.xsd

[885] JAXB representation for VML (eg as used when a document containing embedded images is 
      saved as docx from Word 2003).      

Other Changes
-------------

[895] There are no dom4j parts anymore.  Parts which aren't JAXB XML parts now extend new XmlPart, 
      which uses JAXP instead of dom4j.  The use of dom4j is deprecated, and all references to it
      will be removed in docx4j v3.

[894] Explicitly specify class loader when loading JAXBContext. Prevents versions of JBOSS from
      trying to use a different class loader.
      
[893] Replace deepCopy methods with Holger's contribution of 9 Sept.

[887] Apply Holger Schlegel's patch adding a generic parameter for the JaxbElement property.      

[886] SaveToJCR will create folders from path segments as required (at least for Alfresco; 
      for other implementations, TODO ensure '/' is not encoded!)  
      
[883] NamespacePrefixMappings stores the mappings in a single location, and is sufficient for xpath.      

Version 2.2.1
=============

Release date
------------

24 Aug 2009

Contributors to this release
----------------------------

Jason Harrop
Adam Schmideg

Major Changes
-------------

[869] NamespacePrefixMappers which work with Java 6 (ie if you don't have JAXB in your endorsed dir, 
      or can't (eg Java Web Start)).  

Other Changes (not exhaustive)
-------------

[871] Get rid of System.out.println (mostly).

[870] Avoid returning null DocumentFragment from getNumberXmlNode extension, since this causes 
      Xalan to produce a stack trace
      
[867] Use Java's xerces.internal instead of Crimson in CustomXmlDataStorageImpl  

[865] Don't get value of attributes when passing table contents to Converter.toNode; 
      Attributes on <w:tr w:rsidR="00E54D1F" w:rsidRPr="00A84EA1"> screws output.

[864] ImmutablePropertyResolver, contributed by Adam Schmideg.    

Version 2.2.0
=============

Release date
------------

28 July 2009

Contributors to this release
----------------------------

Serge Grachov
Jason Harrop
Adam Schmideg
Leigh

Major Changes
-------------

CustomXml applyBindings works (to proof of concept level)

Differencing improvements

Table model and Converter interface.  Use of this table model in HtmlExporterNG, 
to support merged cells. Contributed by Adam Schmideg. 

New class PropertyResolver [757], which works out the actual properties which apply to a paragraph or a run.

Header/footer support 

PDF via XSL FO or iText (in addition to existing support for via HTML)

"Next Generation" HTML Exporter, which only needs the main document part as input, and 
which takes advantage of docx4j's knowledge of the document (via extension functions) 
so that most of the logic is done in Java (as opposed to xslt).

Improvements to font handling/substitution (inc auto-detect option)

Image insertion convenience methods

Other Changes (not exhaustive)
-------------

[856] Start of work on NamespacePrefixMappers which work with Java 6 (ie if you don't have JAXB 
      in your endorsed dir, or can't (eg Java Web Start)). [Not finished until v2.2.1!]

[854] Remove ContentTypeManager interface; replace it with implementation.
      ContentTypeManager: change semantics of isContentTypeRegistered, so that it means 
      'is *default* content type registered'.
      
[847] Relativise file URLs for images, based on contribution by Leigh;
      Only relativise path if its not the tmpdir, because the tmp dir is used for pdf output      

[841] Updated createImgE10 extension function to point to class org.docx4j.model.images.WordXmlPicture.  
      Reported and fix suggested by Leigh
      
[816] Bug fix: Close image files properly; patch contributed by Serge Grachov

[815] Store/retrieve key/value pairs in sdtPr/tag

[808] Text extraction

[799] If no directory for saving images is specified, embed the image using a data: URI

[784] LoadFromZipFileNG, suports reading from an input stream

[776] Renamed package out.xmlPackage to out.FlatOpcXml
      Renamed XmlPackageCreator to FlatOpcXmlCreator
      
[771] Renamed XmlPackageImporter to FlatOpcXmlImporter

[697] Remove fop-fonts; to be replaced with a complete fop jar

[650] Convenience method to restart numbering

[633] Add a createImagePart signature which allows you to specify the source part of the image part's rel, 
      so that the image can be added to eg a header.
      
[625] Add an HtmlSetting 'conditionalComments' which defaults to turning these off in the style sheet, 
      since FlyingSaucer PDF Renderer renders <![if!supportMisalignedColumns]><![endif]> verbatim, and there 
      have been reports of Xerces SAX parser not liking these:

[607] Make it easy for a part to have its own NamespacePrefixMapper. (eg for relationships part, 
      we want the rels namespace to be the default namespace)

Version 2.1.0
=============

Release date
------------

11 Nov 2008

Contributors to this release
----------------------------

Jason Harrop
Manimala Kumar

Major Changes
-------------

Use docx 2 html XSLT from OpenXMLViewer (OpenXMLViewer XSLT 11089, as downloaded 9 Oct 2008), 
with support for numbering, image handling, hyperlinks  

Other Changes (not exhaustive)
-------------

[563] Specialised parts for some image types (rather than just treating them as BinaryPart).

[560] Create <img> element for E2.0 images

[559] Basic support for resolving a hyperlink by reference to the rels part, using an XSLT 
      extension function.
      
[558] Use docx 2 html XSLT from OpenXMLViewer.     

[547] getParts() method contributed by Manimala Kumar

[539] VBA parts

[532] RelationshipsPart is now a JAXB part.  

[529] Differencing improvements 

Version 2.0
=============

Release date
------------

21 July 2008

Major Changes
-------------

Support for Flat OPC XML file format

Binary doc import proof of concept (using POI)

Support for <w:drawing> element

Differencing
