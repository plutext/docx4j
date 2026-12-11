# docx4j-layout-fidelity

Harness for measuring how closely docx4j's XSL-FO/PDF output matches Word's
page layout (Enterprise CR-001, Phase 0). Not in the reactor; not deployed.

Pipeline:

1. `generate` writes a corpus of small probe documents, each isolating one
   layout rule (`org.docx4j.fidelity.corpus.Corpus`). Every paragraph starts
   with a label (`P01 `, `P02 `, ...) so lines can be attributed.
2. Reference PDFs ("goldens") are produced by Word on the Windows VM with
   `WordGoldenRunner` (documents4j-local), together with a manifest.
3. `render` produces docx4j+FOP PDFs (and the intermediate `.fo`) for the
   same corpus on Linux.
4. `compare` pairs up the text lines of each PDF pair (longest common
   subsequence on line text), reports line-break and page-break parity and
   baseline/x deltas, rasterises both and counts differing ink pixels, and
   writes an HTML report with side-by-side pages and a red/blue overlay.
5. `score` does 1-4 without the images over a large corpus of real documents,
   writing a CSV scoreboard and a delta against a previous one (see below).

## Build and run

```bash
# upstream modules must be installed at the current ${revision} first.
# Use `clean`: the XJC plugin only checks xsd/ROOT.xsd for staleness, so after a pull
# that changed an imported schema (xsd/wml/wml.xsd etc.) an incremental build keeps
# the old generated classes and docx4j-core fails with "cannot find symbol".
mvn clean install -DskipTests -Dgpg.skip=true -pl docx4j-export-fo,docx4j-documents4j-local,docx4j-JAXB-ReferenceImpl -am
# then this module (not in the reactor, so build it from its directory);
# packaging also copies the runtime dependencies to target/lib.
# (No -o on a machine that has not built this module before: the dependency plugin
# has to be downloaded once.)
cd docx4j-layout-fidelity && mvn -Dgpg.skip=true -DskipTests package

CP="target/classes:target/lib/*"
# The renderer is the docx4j FO renderer, as docx4j-export-fo's (CR-020; the harness's default
# was Apache FOP until 2026-11-28: delete a target/lib built before then, it holds Apache FOP).
# Apache FOP instead: `mvn -Dgpg.skip=true -DskipTests -Papache-fop package` copies its jars to
# target/lib-apache, so both classpaths exist side by side; scoreboard.txt's "renderer" line
# says which. (docx4j-export-fo need not be rebuilt: the harness declares the renderer.) A gate
# of the fork's development snapshot names it: -Dfo.renderer.version=2.12-docx4j.3-SNAPSHOT.
#   CP="target/classes:target/lib-apache/*"
java -cp "$CP" org.docx4j.fidelity.Fidelity generate  target/corpus
java -cp "$CP" org.docx4j.fidelity.Fidelity run       target/corpus /path/to/goldens target/report [dpi]
# -Dfidelity.only=footnotes,image-anchored restricts render/compare/run to those probes
```

On Windows the separator is `;`: `-cp "target\classes;target\lib\*"`. (Do not put the
classpath in an environment variable via `set /p`: it truncates at 1023 characters.)

On the Windows VM (Word installed, and the corpus fonts installed as system
fonts: Liberation Serif and Liberation Sans from `docx4j-export-fo-fonts-liberation`,
Carlito from `docx4j-export-fo-fonts-crosextra`, and DejaVu Sans, which is not in
any docx4j font module; use the host's `/usr/share/fonts/TTF/DejaVuSans*.ttf`):

```
java -cp "%CP%" org.docx4j.fidelity.golden.WordGoldenRunner <sharedFolder>\corpus <sharedFolder>\goldens
```

`-Dfidelity.updateFields=true|false` decides whether Word updates the document's fields as it
converts, which decides what the set *is*; see "Cutting a golden set" below, and read the
`fieldUpdate=` line of a set's manifest before trusting it as a reference.

Commit the goldens and `golden-manifest.properties` together. Regenerate them
only when the corpus changes or Word on the VM is updated.

## Having Word save the docx too

Give the runner a third directory and it also opens each document in Word and saves
it back as a docx there:

```
java -cp "%CP%" org.docx4j.fidelity.golden.WordGoldenRunner <shared>\corpus <shared>\goldens <shared>\resaved
```

The probe set in use since September 2026 is the fields-off one, goldens and resaves
together (the share is `X:\fidelity` on the VM; the runner skips a document whose PDF is
already in the golden directory, so a new probe is cut on its own):

```
java -Dfidelity.updateFields=false -cp "%CP%" org.docx4j.fidelity.golden.WordGoldenRunner X:\fidelity\corpus X:\fidelity\goldens-nofields X:\fidelity\resaved-nofields
```

The PDF says where Word *put* the text; the resaved docx says what Word *computed*,
and some questions can only be answered by the second. The `w:tblGrid` is the case
that forced this. In a Word-authored autofit table the grid is Word's own cached
layout, so where the grid and the cells disagree the grid is what Word draws - but in
a document this harness generated, the grid is whatever the generator wrote and Word
recomputes it on open. **A probe's grid therefore proves nothing about what Word does
with a grid until Word has written one**, which cost this project a wrong conclusion:
`table-cell-pct` says the cells beat the grid, implementing that took the probe from
43% to 100%, and it cost a quarter of the real-document corpus 0.8967 to 0.8771 of
mean line parity.

Word recomputes more than tables - the section's `w:sectPr`, style and numbering
normalisation, field results, fonts it substitutes - so the resaved corpus is worth
having for any "what does Word actually compute here" question, and a diff against the
original is a measurement in twips rather than one read off a page image.

The resave is checked *before* the PDF's own skip, so it can be added to a golden set
that is already cut without `--force` re-cutting every PDF. The golden PDF is always
made from the **original** docx: rendering Word's own output would be measuring Word
against Word.

The runner disables documents4j's PowerPoint bridge, because it converts nothing but
docx and PowerPoint has to run in the foreground: a PowerPoint first-run or activation
dialog stops the run before Word has been asked anything, and looks exactly like a hang.
`-Dpptx4j.documents4j.MicrosoftPowerpointBridge.enabled=true` puts it back. Each document
is named before it is handed to Word (`[2/194] resaving <id> (18 KB)`), so a stall says
which one, and a document Word refuses is named, recorded in the manifest with its whole
cause chain, and stepped over rather than ending the run.

**The resave goes through the same mechanism as the golden PDF**, which succeeds on every
document in the corpus: docx4j loads the package and documents4j saves it to a local temp
file for Word to open. Handing Word the corpus file instead - `updateDocx(File, ...)` -
fails on most of the corpus with `ConversionInputException: The input file seems to be
corrupt` (documents4j's report of `Documents.Open` returning an empty handle), identically
on every retry, whether the file is on the share or copied to a local disk first, and while
the very same document converts to PDF without complaint.

Nothing else separates the two paths. The content parts are **byte-identical** between a
corpus file and docx4j's re-save of it - `document.xml`, `styles.xml`, `settings.xml`, the
media - and the three package-metadata parts (`[Content_Types].xml` and the two `.rels`)
differ only in attribute order. So this is not docx4j repairing a broken document, and the
cause is still unknown; `-Dfidelity.resaveOriginalBytes=true` hands Word a local copy of
the file itself, for anyone who wants to chase it.

It does mean Word is shown docx4j's re-save rather than the corpus bytes - but so is the
golden PDF, so the two are consistent, and docx4j's save marshals the `w:tblGrid` it read
without recomputing it, which is what `GridDiff` asks about.

**Which means the goldens are Word's rendering of docx4j's re-save, not of the corpus
file.** `WordGoldenRunner` loads the docx with docx4j and passes the *package*, and
`Documents4jLocalServices.export(pkg, ...)` calls `Docx4J.save` into a temp file before
Word sees it. For comparing layout that is arguably the fairer reference - both sides
start from the same XML - but it does mean a defect in docx4j's *save* path is baked into
the reference and can never be scored against. Left as it is, because changing it would
invalidate every number measured so far; worth knowing before trusting a golden on a
question about what docx4j writes.

Two things to know before reading a diff. Word rewrites a great deal that is not a
computation - `w:rsid`s, attribute order, `w:proofState`, its own `w:compat` block - so
diff the elements you are asking about rather than the file. And **the resave does not
carry Word's updated field results**, although the PDF does. An earlier version of this
note said the opposite - that because the resave goes through the same conversion script
as the PDF, a ToC-updating `word_convert.vbs` would update the fields in the resaved docx
too. Verified, it does not: the re-saved `document.xml` holds the same stored results as
the original - a 179-page corpus document whose golden PDF prints `Error! Bookmark not
defined.` on every line of its table of contents has none of that string in either file,
and the stored `NUMPAGES` result is unchanged in every corpus document that has one. The
field update is done to the document Word converts, and what it saves back is the stored
result. So the field floor (a document's stored results against Word's recomputed ones)
is still there on the re-saved basis, and a question about what Word computed for a field
has to be asked of the PDF.

`GridDiff` reads the table half of it, and is the direct way to ask what Word thinks a
column should be:

```bash
java -cp "$CP" org.docx4j.fidelity.golden.GridDiff <corpusDir> <resavedDir>
```

It prints one line per table whose grid Word rewrote, the widths before and after and
the per-column ratio, then how many documents and tables were affected. A table Word
leaves alone is one whose grid it agrees with.

`CompatDiff` does the same for `w:compat`, and it cuts two ways:

```bash
java -cp "$CP" org.docx4j.fidelity.golden.CompatDiff <corpusDir> <resavedDir>
```

**As a check on every measurement made from a golden.** The settings-sensitivity table
in `docx4j-export-fo/docs/word-layout-settings.md` assumes the document Word laid out is
the document we read. If Word changes `compatibilityMode` on open, or drops a flag, then
the golden PDF was produced under settings which are not the ones in the docx, and a rule
keyed on the declared flag was measured against the wrong thing. Such a document is called
out by name.

**And as Word's own mode defaults, measured rather than inferred.** Where Word *adds* a
flag the document did not state, it has written down the value it was already using -
which is exactly what that table records as MODE-DEFAULTED and has so far had to take
from the specification. Grouped by the mode the document declared, the additions are that
table, derived from Word rather than from the spec. Reflection over `CTCompat`'s getters
means a flag nobody has thought about yet is still reported.

`ColumnError` turns the same comparison into a number:

```bash
java -cp "$CP" org.docx4j.fidelity.golden.ColumnError <corpusDir> <resavedDir> [out.csv]
```

`GridDiff` says *whether* Word rewrote a grid; this says how far docx4j's own answer is
from Word's. The reference is the resaved document's `w:tblGrid` — what Word computed,
in twips — and the candidate is the `fo:table-column` set docx4j produces for the same
table, read out of an in-process render of the **original** to XSL-FO. Neither side is a
rendering, so it measures the column sizer on its own: no fonts, no FOP, no page.

Tables are paired by index, Word's in document order against ours in FO pre-order, with
the same `ClassFinder` traversal `GridDiff` uses so nested tables line up. A document
whose two counts differ is skipped whole rather than compared out of step (a table in a
header, a footnote or a text box is in the FO but not in the main document part), and the
wrapper tables `WordLayoutFixups` builds around a floating table or an image are not
counted — only the table writer puts `column-number` on a column, which is how they are
told apart. It reports each table's per-column ratio, `maxAbsRatioErr` and total twip
error, worst first, then an aggregate split by whether Word kept the declared grid: where
it did, an error is docx4j declining to use a grid Word was happy with; where it did not,
it is one sizer against the other. The optional CSV lets two runs be diffed.

**What a number from it is, and is not.** A grid Word kept is a real reference - checked
against the table's container it is consistent with it, a nested table's kept grid being
the containing cell's width (or that less one pair of cell margins) and a top-level one
the section's text column or the percentage of it the table asks for. What a kept grid
does *not* license is reading the twips as a cost. **Column error in twips is close to
uncorrelated with the line parity a document loses**: joined to the `b28-l1b` scoreboards
over 350 documents, Pearson r between a document's kept-grid error and its line-parity
deficit is 0.05. Three reasons, all measured:

- **A column only costs lines if its content can wrap.** One corpus document is a form of
  nested digit boxes - one character per cell - and carries 39,888 tw of error over 22
  tables at line parity 0.9286. Its cells cannot wrap at any width, so the whole of that
  error is free. (docx4j is genuinely wrong there - it resolves a nested table's
  `w:tblW pct` against the page rather than the containing cell - but that document is the
  wrong place to look for what fixing it would be worth.)
- **`maxAbsRatioErr` is a ratio, so a hairline column dominates it.** One table scores 29.6
  on a 7-twip column while the table as a whole is 781 tw out. Rank by `sumAbsDiffTwips`;
  use `maxAbsRatioErr` only to see the *shape* of a disagreement.
- **The aggregate is dominated by single documents.** 45% of all the column error over the
  three real-document corpora is one document, and 705 of the 719 tables in the largest
  single error class are that same document. A rule inferred from the totals is often a
  rule inferred from one author's template; count the documents a class spans before
  believing it.

So use it to say *which sizing rule* docx4j has wrong and over how many documents, and go
to the scoreboard - never to this CSV - for what fixing it is worth.

`ShortfallFit` goes one step further in, for the tables Word had to *squeeze*:

```bash
java -cp "$CP" org.docx4j.fidelity.golden.ShortfallFit out.csv <corpusDir> <resavedDir> [<corpusDir> <resavedDir> ...]
```

`ColumnError` sees only what docx4j chose; this sees what the column sizer *saw*. It renders
each document with `docx4j.convert.out.fo.wordLayout.dumpAutofit` set, which has
`AbstractTableWriter` append one record per table - the per-column content minima, maxima,
preferred widths and floors (cell margins plus any picture) it measured, the width it fitted
them into, and what it chose - joins each record to the Word grid `ColumnError` pairs it with
(by the final widths, which are the `fo:table-column` widths in twips exactly), and keeps the
tables whose measured minima exceed the width Word gave the table. Two populations come out:
the tables docx4j's content pass sized, and the autofit tables whose cached grid Word rewrote
narrower on re-save. Over both it scores a list of candidate distribution rules - proportional
to the minima, equal, powers of the minima, floor-plus-proportional, `AutofitLayout.squeeze` -
on *shares*, so the total (which the page fit decides) does not enter, and prints per rule
the per-column and per-table error against Word's grid and how many tables land within 1% and
5%. The dump property costs nothing when unset and changes no output when set; the CSV holds
both populations so a new rule can be tried without re-rendering. The finding it was built
for is in `docx4j-export-fo/docs/word-layout-rules.md` §6.5: the population is tiny (seven
multi-column tables in four documents, and six in three), and Word keeps each column's cell
margins whole and squeezes only the text.

`-Dfidelity.allTablesCsv=<file>` has `ShortfallFit` also write every table it paired and
joined - shortfall or not - with the sizer's inputs beside Word's grid and whether Word
rewrote it, so a question about the whole population (does a candidate rule reproduce the
grids Word *kept*?) can be asked of one CSV without rendering again.

`RowGridDiff` asks about the rows rather than the table:

```bash
java -cp "$CP" org.docx4j.fidelity.golden.RowGridDiff out.csv <corpusDir> <resavedDir> [<corpusDir> <resavedDir> ...]
```

A row's `w:tcW` need not agree with the `w:tblGrid`, and the question was whether Word then
lays that row out on its own widths - which would give a table more than one column geometry,
and XSL-FO none of the means to draw it. For every table it computes each row's boundaries
from its `dxa` `w:tcW` (with `w:gridBefore`/`w:wBefore` and the spans) against the grid
columns the cells cover, counts the rows that disagree (by more than max(10 twips, 1%)) and
the distinct geometries among them, and reads what Word drew off the re-saved grid - which
has one geometry per table, so a row laid out on its own widths would show as a grid of more
columns carrying the union of the rows' boundaries. Word's grid is compared, as a set of
interior boundaries, with the declared grid, the widest disagreeing row, the union of the rows
and the row's widths scaled to Word's total, by Hausdorff distance in twips. The finding is in
`word-layout-rules.md` §6.3: 1,474 of 5,866 tables have a disagreeing row, Word draws the grid
for 1,443 of them, and it changed a grid's column count in two - one geometry per table,
always.

## Cutting a golden set: with or without Word's field update

**The goldens cut so far were cut with Word's field update ON.** Measured, not inferred: rendering
one corpus file through Word with `-Dfidelity.updateFields=true` reproduces its existing golden
*exactly* - same 22 pages, same 1,242 lines - while the same file with no field update differs by
583 lines over 20 of its 22 pages. (That measurement also answered the older question: Word's
rendering is invariant under its own re-save, and the re-save was never the variable.)

What follows from it is the whole of the field floor. Word's PDF holds the results it recomputed
as it converted; both the corpus file and Word's re-save of it hold the results the author stored
(the resave does not carry the update - see "Having Word save the docx too"). So every
field-bearing document in the corpora - a TOC, a `PAGEREF`, a `NUMPAGES`, a `REF` whose bookmark
is gone - is scored against reference text docx4j does not produce and should not be expected to.
Cut the set with the update **off** and both sides render the stored result, so what is left in
the comparison is layout.

`WordGoldenRunner` therefore takes the same switch `ResaveInvariance` does, resolved by the one
shared helper (`ConversionScript`) so the two cannot drift:

```
java -cp "target\classes;target\lib\*" -Dfidelity.updateFields=false ^
  org.docx4j.fidelity.golden.WordGoldenRunner ^
  X:\fidelity\real2\corpus X:\fidelity\real2\goldens-nofields X:\fidelity\real2\resaved-nofields
```

New directories rather than overwriting: the existing set survives for comparison, and nothing is
lost if the run is interrupted (a run resumes, skipping the PDFs already cut).

- `-Dfidelity.updateFields=false` - a script written into the goldens directory, so the script
  that cut the set sits beside it: documents4j's own `word_convert.vbs` (an open, a save and a
  close, touching no field) plus the markup handling below.
- `-Dfidelity.updateFields=true` - a field-updating script: the one named by
  `-Dfidelity.fieldUpdateScript=<path>`, or, failing that, one written into the goldens directory
  (the same text plus an update of every story range's fields and every TOC; see the
  `ResaveInvariance` section for why it is not the sample script from `docx4j-samples-resources`).
- Left unset, the machine's own configuration decides - `docx4j.properties`, under
  `com.documents4j.conversion.msoffice.word_convert.vbs` - and the run prints what that resolved
  to. Only in that case does the missing-`docx4j.properties` warning appear; once the switch is
  given, the configuration is decided and the warning would be noise.

What has to stay constant for the goldens to be a fixed target - the printer, Word's build, the
fonts and the rest - and how each is held and recorded is in **GOLDEN-ENVIRONMENT.md**.

Either way the run prints the mode and the script path at startup and writes them into
`golden-manifest.properties`:

```
docx4j=17.3.1-SNAPSHOT (docx4j-core-17.3.1-SNAPSHOT.jar, sha256:...)
fieldUpdate=off
markup=off
wordConvertScript=X:\fidelity\real2\goldens-nofields\word_convert-nofields.vbs
pdfExportCall=Document.SaveAs <pdf>, 17 (wdFormatPDF), False, "", False: no export options passed, Word's own in force; not added to Word's recent files
connectedExperiences=on (HKCU\Software\Microsoft\Office\16.0\Common\Privacy\DisconnectedState=0)
proofingLanguages=lcid 1033,3081 (HKLM\SOFTWARE\Microsoft\Shared Tools\Proofing Tools\1.0\Override)
printer=FX DocuPrint C2255 PCL 6, 300x300 dpi (Win32_Printer)
printerDriver=FX DocuPrint C2255 PCL 6, version ..., dated ..., by ..., v3 driver (Get-PrinterDriver)
printerPage=A4 595.4 x 841.7pt, hard margins left ... top ... right ... bottom ... pt (System.Drawing.Printing)
word=16.0.... (Click-to-Run, Current Channel 492350f6-..., x64); winword.exe 16.0....
```

and, at the end of the run, after `fonts=`:

```
fontFile.Calibri=sha256:..., 1688720 bytes, C:\Windows\Fonts\calibri.ttf
fontFile.TimesNewRomanPSMT=sha256:..., 1155040 bytes, C:\Windows\Fonts\times.ttf
pdfExport=PDF 1.7, producer Microsoft® Word for Microsoft 365, tagged, bookmarks, not PDF/A, every font embedded
```

The last two are the machine's own state, and they decide a golden as much as the script
does (`MachineState`). **Connected experiences** decide whether Office's cloud fonts
counted as installed: measured on one document, with the setting off Word set Aptos in
Calibri and produced a 27-page PDF, and with it on Word set the body in Aptos and
produced a different 27-page PDF whose every line broke elsewhere — both are Word's
output and only the second is Word's layout of the document's fonts. **The proofing
languages** decide hyphenation, which is why the corpora are scored with
`-Dfidelity.hyphenate=false`. Both are read from the Windows registry; an operator can
state either instead, with `-Dfidelity.connectedExperiences=on|off|unknown` and
`-Dfidelity.proofingLanguages=<list>`, and an explicit property wins. Neither reading
ever fails a run: what cannot be read is recorded as `unknown`, with the reason.

**The default printer** decides more than it should: Word sets each font size in whole device
pixels of the default printer, so the size it writes into the PDF is the nominal size rounded
to 1/dpi inch (10pt is 10.08 at 300 dpi, 9.96 at 600), and line widths move with it; and a
printer can move the page itself, for reasons not yet known (an HP at 600 dpi set 11875's header
and body 31.2pt lower than another 600-dpi printer did, and took 152 pages to 144, though its
hard margins are 8.4pt, inside the document's 18pt; ledger9 §8). So the printer, its driver and
its default page (the paper and its four hard margins) are recorded, with **Word's build**. The goldens are cut with the FX DocuPrint C2255 as the default printer
(300 dpi), on which the three corpora were cut in September; a re-cut of every set against
Microsoft Print to PDF is planned. Each of these can be stated instead, with
`-Dfidelity.printer`, `-Dfidelity.printerDriver`, `-Dfidelity.printerPage` and `-Dfidelity.word`.

The faces each PDF embeds go in as `<id>.fonts=` whether this run cut the PDF or found it
already there, so that a set always says what its reference was drawn with. **The files behind
them** go in by SHA-256 at the end of the run (`fontFile.<face>=`, found by PostScript name in
Windows', the per-user, Office's cloud-font and Office's private font folders, every match
listed; `-Dfidelity.fontDirs` names other folders), since a face name does not say which release
of the font drew it. **What the export did** goes in as `pdfExport=`, read off the PDFs (version,
producer, tagged, bookmarks, PDF/A, fonts not embedded): the script's `SaveAs <pdf>, 17` passes
no export options, so the PDFs are the only witness to the ones Word applied. The corpus
goldens of 2026-09-05 predate that line, which is why the `class` column reads the PDFs
itself.

and, when a third directory is given, into a `resaved-manifest.properties` beside the re-saved
documents - which travel separately, and to which the mode matters for the same reason. **A
golden set now says how it was cut**, which is the point: the set that existed before this line
did not, and it took a pair of `ResaveInvariance` runs to find out.

Score the new set against the new re-save, and re-cut the baseline with it: a scoreboard made
against goldens with the field update on is not comparable with one made against goldens without,
because the reference text itself changed. Two bases, two baselines.

### The review markup: the script decides it, not the machine

Word paints comment balloons (and tracked changes) into a PDF according to the *application's*
"display for review" state, not the document's - so a set cut on a machine where someone last
looked at a document with markup showing holds `Commented [X1]: ...` in its text layer beside
the body lines, and the page scaled to make room for the margin. That was found the expensive
way: a re-cut of corpus 1 printed balloons for every one of its eight commented documents
(corpora 2 and 3 have none, and were untouched), every line of those documents moved, and the
ten rows that moved were first read as a field effect.

**Both generated scripts now turn the markup display off before converting**, whatever the
machine happens to be set to: `ActiveWindow.View.ShowRevisionsAndComments = False`, the view's
`RevisionsFilter.Markup` to none, and the document's `PrintRevisions` (the print dialog's "print
markup"), each guarded so a document with no window costs nothing. The conversion itself stays
`SaveAs ... 17`, as documents4j's own script does, so a set cut this way is on the same footing as
the sets already cut. `-Dfidelity.showMarkup=true` leaves the display alone (a golden with
balloons cannot be matched by docx4j, which draws none, so this is for measuring the balloons
themselves); the manifest records which, as `markup=off|on`, or `markup=as-scripted` where a
script this harness did not write is in charge. Re-cutting a contaminated set is the same
command as cutting it; only the rows of documents that have a `comments.xml` can change.

### What the update actually changes, and what else a re-cut can change

Measured on the three corpora, cut both ways four days apart. The text of only 35 of 449 Word PDFs
differs between the two cuts at all, and almost none of the difference is a field the update
reached:

- `PAGE`, `NUMPAGES`, `SECTIONPAGES` and `PAGEREF` are painted from Word's pagination either way
  (a table of contents whose entries all store "3" prints 3, 4, 4, 5, ... with the update off, and
  the same numbers with it on), `PRINTDATE` from the clock either way, and `DATE` and `TIME` are
  rewritten whenever Word opens the file (the re-saved documents carry the cut's date in body and
  footer, update or no update). A `FILENAME` in a footer is painted as the name of the temporary
  file documents4j handed Word - different on every cut, and matched by neither cut nor docx4j.
  What the update *does* change is the text of a regenerated table of contents (its leaders and
  entries, not its numbers) and a `SAVEDATE`. So the "field floor" is not a floor: the fields
  docx4j evaluates are the fields Word evaluates at print, and a TOC page number we get wrong is
  a page we broke somewhere else, which is layout.
- The other thing a re-cut can change is **the fonts on the VM, and nobody installs them: Word
  fetches them itself.** Office's cloud fonts and Windows' on-demand supplemental fonts arrive
  when a document that asks for them is opened on a machine that is online, so the first cut of
  a corpus is what changes the environment for the second. Measured: two cuts four days apart
  embed Calibri and Ebrima in one and Lato and Nyala in the other, both documents having asked
  for Lato and Nyala all along and neither embedding a font, and each reflows completely; 18
  documents changed a face between the cuts (most of them the balloon font, which the markup
  handling above now keeps out). **A golden set therefore records its fonts**: the runner writes
  `<id>.fonts=` (the distinct faces its PDF embeds, subset prefixes stripped, sorted, `; ` between
  them since 17.3.9: Word names a styled face with a comma, `Poppins,Bold`) beside
  each document's manifest lines, a run-level `fonts=` over the whole set so two manifests diff
  at a glance, and `fontsChangedSincePreviousRun=n/m` against the record already in the
  manifest, printing `FONTS MOVED <id>` as it goes; `ResaveInvariance` compares the faces of the
  golden and its fresh cut before it compares a line, and says `FONTS DIFFER` first, since that
  is then the explanation. A corpus meant to be stable over months wants Office's optional
  connected experiences turned off (File > Options > Trust Center > Privacy Options), or the
  machine kept offline while it cuts. A grep for `Commented [` over a set shows one cut before
  the markup handling existed.

The date is the one field worth a switch: what the file stores is the day Word last touched it,
what the golden paints is the day of the cut, and docx4j's clock matches neither on any other
day. `-Ddocx4j.convert.out.fields.dateCachedResult=true` paints a `DATE` or `TIME` as the
re-saved file stores it, which is the golden's date; it leaves everything else evaluated. Painting
a `PAGEREF` stored was tried and measured, and is what a stale file looks like (`tab-toc-pageref`
0.98 -> 0.93): the harness renders TOC page numbers live, as Word does. See word-layout-rules.md §7.

## Hyphenation patterns (licence note)

FOP ships no hyphenation patterns, so the `hyphenation` and `hyphenation-zone`
probes would render unhyphenated without them. This module therefore depends on
`net.sf.offo:fop-hyph`, which is **not** under the Apache licence (the OFFO
distribution is under the LaTeX Project Public Licence, together with the
licences of the individual TeX pattern files). That is acceptable here because
this harness is not in the reactor and is never deployed; it is a test-scope
dependency of docx4j-export-fo for the same reason, and a dependency of no
published docx4j module.

Because the patterns are here, the real-document corpus now hyphenates the four
documents that set `w:autoHyphenation` (de-AT, de-DE, sl-SI, pt-BR), while Word
on the reference VM hyphenated none of them - it needs the proofing tools for the
text's language installed, and the English machine had none. That costs those
documents line parity and shows up in `score` as a regression which is an
artefact of the reference, not of the layout. Re-golden them on a VM with the
German proofing tools before reading it as one, or drop this dependency while
scoring.

Note that `target/lib` is only added to, never cleaned, by `copy-dependencies`:
after a version bump it holds both versions of every docx4j jar and the old one
may win on the wildcard classpath. Delete the stale ones (or `target/lib`
itself) after a bump.

A stand-in reference for plumbing checks (never the target):

```bash
soffice --headless --convert-to pdf --outdir target/goldens-lo target/corpus/*.docx
```

## What to score: the re-saved docx, not the corpus file

**Score docx4j's rendering of the docx Word itself wrote.** The question the harness exists to
answer is whether docx4j lays out a Word-produced document the way Word lays it out; that a
third-party corpus file also renders well is a bonus, not the test. `score` takes the corpus
directory as an argument, so this is a matter of pointing it at the `resaved` directory beside
the goldens rather than at `corpus`:

```bash
java -cp "$CP" -Dfidelity.hyphenate=false org.docx4j.fidelity.Fidelity score \
    <shared>/real2/resaved <shared>/real2/goldens <outDir> <baseline.csv>
```

What follows from it is that Word's re-save normalises styles, numbering, the `w:tblGrid` and
`w:compat`, which removes docx4j's *interpretation of ambiguous input* from the comparison and
leaves the layout engine on its own. The corollary is that a defect which only bites on
unnormalised input no longer shows up, so a finding of that kind is worth recording where it
will not be lost.

What does **not** follow - and an earlier draft of this section said it did - is that the field
floor goes away. The re-save does not carry Word's updated field results: the re-saved
`document.xml` holds the same stored results as the original (see "Having Word save the docx
too" for the verification), so a TOC or a `NUMPAGES` that the document stored stale is still
scored against the value Word recomputed for the PDF, on this basis as on the old one.

One asymmetry to know about: the golden PDF was cut from docx4j's re-save of the **original** (see
"Having Word save the docx too"), while the `resaved` docx is Word's save of that same package. The
two are very close but not literally the same bytes, so a discrepancy that looks like it comes from
that gap rather than from layout is a reason to re-cut the goldens from the re-saved files with
`WordGoldenRunner`, not a reason to chase it in the exporter.

### The b35-resaved baseline, and what the change of basis was worth

Every baseline up to b34 scored the corpus file and is void on this basis. `b35-resaved` is the new
zero: the re-saved documents against the same goldens, with the NBSP and line-number normalisations
below in, hyphenation off for the corpora (their goldens were cut without proofing tools) and as the
document asks for the probes (theirs were not - `-Dfidelity.hyphenate=false` on the probes wrecks the
two hyphenation probes, 0.95 and 1.00 to 0.25 and 0.30, and is an artefact of the flag, not of the
basis). The three documents Word refused to re-save have no row.

| | scored | same page count | lines matched | median | mean | >= 0.98 |
| --- | --- | --- | --- | --- | --- | --- |
| corpus 1 | 191 | 167 (87.4%) | 36317/40339 (90.0%) | 0.9318 | 0.8958 | 57 |
| corpus 2 | 156 | 120 (76.9%) | 60860/71695 (84.9%) | 0.9231 | 0.8721 | 29 |
| corpus 3 | 102 | 67 (65.7%) | 172191/186225 (92.5%) | 0.9293 | 0.9034 | 24 |
| probes | 76 | 75 (98.7%) | 4581/4670 (98.1%) | 1.0000 | 0.9784 | 64 |

What the basis alone was worth - the same documents, the same harness, the corpus file rendered
against the re-saved one (`rescore` of the b34-seam renders against `score` of the re-saved files,
so the extractor is the same on both sides):

| | same page count | lines matched | mean parity | >= 0.98 | moved > 0.02 |
| --- | --- | --- | --- | --- | --- |
| corpus 1 | 165 -> 167 | 36216 -> 36317 | 0.8947 -> 0.8958 | 54 -> 57 | 7 up, 3 down |
| corpus 2 | 117 -> 120 | 60328 -> 60860 | 0.8691 -> 0.8721 | 30 -> 29 | 6 up, 5 down |
| corpus 3 | 65 -> 67 | 171852 -> 172191 | 0.9015 -> 0.9034 | 24 -> 24 | 3 up, 1 down |
| probes | 76 -> 75 | 4526 -> 4581 | 0.9695 -> 0.9784 | 58 -> 64 | 5 up, 1 down |

So the change of basis is worth about +0.001 to +0.003 of mean parity and one to three page counts
per corpus - small in aggregate, and that is the finding: most of the gap to Word is layout, not our
reading of the input. It is not uniform, though, and the documents that moved are the list of places
where the input was being mis-read rather than mis-laid-out. Sixteen documents rose by more than
0.02 (up to +0.36 on one whose page count went 19 to 16 against Word's 15, and +0.15 on one that
went 51 to 54 pages against Word's 54): re-saved, their `w:tblGrid`, numbering and compatibility
settings are Word's, and our rendering of Word's version is closer. Nine fell (up to -0.11 on a
one-page table document, and one that was 1.0000 on the corpus file and is 0.9427 on the re-save):
those are the documents where Word's normalisation exposes a rule we get wrong on *normalised*
input while an accident of the original hid it, and they are the ones to look at next. Among the
probes, `table-cell-pct` goes 0.53 to 1.00 - the grid Word wrote is the one it draws, exactly the
finding "Having Word save the docx too" was built on - and `table-floating-anchor` loses a page.

For the two normalisations that shipped with it, measured on their own over the old renders, see
`-Dfidelity.nbspNormalise` and `-Dfidelity.lineNumberNormalise` under "How a line is extracted and
paired". Together they were worth corpus 1 0.8937 -> 0.8947, corpus 2 0.8589 -> 0.8691 and corpus 3
0.8929 -> 0.9015 of mean parity, almost all of it the two line-numbered documents, with no document
down and no line lost anywhere but the number-only lines those two drop from the reference.

## Is Word's rendering invariant under its own re-save? (`ResaveInvariance`)

Two questions this harness cannot answer from what it has already measured, and one tool
that answers both. It runs on the Windows VM, because it needs Word:

```
java -cp "%CP%" org.docx4j.fidelity.golden.ResaveInvariance <docxDir> <goldensDir> <outDir> [count | --only=<id>[,<id>...]] [--force] [--no-word]
```

**Question one: is `PDF(original)` the same as `PDF(resaved)`?** Word normalises a document as
it loads it - styles, numbering, the autofit grid, `w:compat` - and it writes both the PDF and
the re-saved docx out of that one in-memory model, so the two renderings ought to be the same
pages. They had better be: the harness now scores docx4j's rendering of the **re-saved** file
against goldens cut from the **original** (see "Having Word save the docx too"), which is only
like-for-like if Word's rendering is invariant under its own round trip. If it is, nothing has
to be re-cut. If it is not, then whatever differs is something Word computes at render time and
does not persist into the docx - which is worth knowing precisely, because a docx4j render can
only work from what was persisted.

**Question two: what does Word do with fields here?** The goldens carry Word's recomputed field
results if the conversion script updated them - and, measured with this tool, they do: see
"Cutting a golden set: with or without Word's field update"; the docx on both bases carries the stored ones
(the resave does *not* carry the updated results - see the same section). The visible form of
that gap is field-error text: one corpus document has lost its bookmarks, so its golden is full
of `Error! Reference source not found.` - about 1,160 lines of it - which appears nowhere in the
docx and can never match. So the tool counts the field-error lines on each side and says whether
they agree.

It picks a handful of documents (five, or `count`) that have both an `<id>.docx` in `docxDir` and
an `<id>.pdf` in `goldensDir`, **by size**: the smallest, the largest and an even spread of ranks
between, printed with the reason each was picked. Alphabetical order carries no information about
a document, so the first five of it can easily be five short ones, and a one-page document cannot
show a page break moving.

**`docxDir` is the re-saved directory for the question and the corpus directory for the control**,
and `--only=<id>[,<id>...]` (or the ids as positional arguments) names the documents outright
instead of sampling. Use it whenever the two bases are being compared: size sampling is
deterministic but *not* comparable across bases, because Word's re-save changes a document's size
and so its rank, and the first control run therefore picked five different documents from the run
it was meant to control - the document that differed was never controlled at all. Running one
named document from `corpus` and from `resaved` against the same golden settles it: if the corpus
rendering is identical and the re-saved one differs, the re-save is the variable.

Two values in a PDF belong to the run rather than to the document, and both are masked on both
sides before the comparison - and reported, because silently dropping content is worse than
saying what was dropped. One is documents4j's temp file name: the package is saved to
`docx_<random>.docx` before Word is given it, so a `FILENAME` field prints a different name in
every PDF ever cut, and one of the first run's two "differences" was nothing but that (plus a
`DATE` field). The other is the date itself, collapsed by the extractor's own normalisation, the
same one `score` relies on - so `-Dfidelity.dateNormalise=false` will make a `DATE` field read as
a divergence, and the run says so when it is set.

Each PDF is cut by the route `WordGoldenRunner` uses - docx4j loads the package and documents4j
hands Word a temp file, because handing Word the corpus file itself fails on most of the corpus -
into `outDir`. Each document is named before Word is given it, so a stall says which one, and a
document Word refuses is stepped over rather than ending the run. A PDF already in `outDir` is
kept unless `--force`; `--no-word` skips the conversion and just re-reads a finished run, which
works on a machine with no Word.

Reading the output. Per document, either

```
  <id>: identical - 24 pages, 1204 lines
```

or the three things that differ, from the coarsest in: page count, the pages whose line count
differs, and the first line that differs with its page, y and text on each side. Then the same
document scored the way `score` scores it (`LayoutComparison` over `PdfLayoutExtractor`'s lines,
which is literally the scoreboard's own comparison), so a document that is *not* identical is
described in the numbers the scoreboard uses. Then the field-error census for that document.
Finally a total per question: how many documents rendered identically, and whether the two sides
agreed about field errors.

A run also warns, loudly, when there is **no `docx4j.properties` on the classpath**. That matters
more than it looks: the field-updating conversion script is named in `docx4j.properties`, so
without it the tool reports "documents4j's default script (no field update)" and Word updates
nothing - which may not be how the goldens were cut, and would make any field difference the run
reports an artefact of the run. Put a directory holding `docx4j.properties` first on the
classpath (`-cp "conf;target\classes;target\lib\*"`), or name the script with
`-Dfidelity.fieldUpdateScript=`.

**A field error is not by itself evidence that Word updated anything**, which is why the two
outcomes are counted apart. Where both sides carry the *same* errors they are the document's own:
an error string the author saved as the stored result, which every renderer prints because it is
what the docx says - one control document showed fifteen of them on both sides with no field
update configured at all. Where the golden carries *more*, a field update recomputed them when it
was cut, and the reference is showing text the docx does not contain, which docx4j can never
match: the document whose golden holds some 770 of them against stored results that are not
errors is that case. "The document is broken" and "the reference is wrong" are opposite findings,
so the run reports them as two numbers.

Two limits on the field census, both stated in its output. A line carrying an error string is
counted once, so an error that wrapped onto a second line counts once and not twice; and only the
English and French wordings are matched exactly (`Error! Reference source not found.`,
`Error! Bookmark not defined.`, `Erreur ! Source du renvoi introuvable.`,
`Erreur ! Signet non défini.`). A line in another language is counted separately as a *marker*,
on the `Error!` / `Erreur !` / `Fehler!` it opens with, which is weak evidence on its own - an
ordinary sentence can begin that way too.

### Turning the field update on and off

Which is the measurement that decides the field question, so the tool selects the conversion
script itself:

```
rem with Word's field update
java -cp "%CP%" -Dfidelity.updateFields=true  org.docx4j.fidelity.golden.ResaveInvariance <resaved> <goldens> <out>\fields-on 5
rem without it
java -cp "%CP%" -Dfidelity.updateFields=false org.docx4j.fidelity.golden.ResaveInvariance <resaved> <goldens> <out>\fields-off 5
```

Two PDFs of the same document, and the difference between them is exactly what Word's field
update does to the page. (Use two output directories: the PDF is named `<id>.pdf` in both.)
Every run prints which script it used, whichever way it was chosen.

The mechanism, because it has three traps in it:

- The script is `com.documents4j.conversion.msoffice.word_convert.vbs`, a **system** property.
  `Documents4jLocalServices` sets it from `docx4j.properties` if it is not already set, so
  a value in `docx4j.properties` is the fallback, not the winner: a system property beats it.
- documents4j materialises the conversion script **once**, in the bridge constructor
  (`AbstractMicrosoftOfficeBridge`), which is to say when the `LocalConverter` is built. So the
  choice has to be made before the first conversion and cannot be changed within a run - hence
  one mode per run and two runs to compare, rather than a flag per document.
- `-Dfidelity.updateFields=false` therefore cannot simply clear the property: `docx4j.properties`
  would put the configured script back. Instead a script is written into `outDir` and pointed at
  explicitly: documents4j's own `word_convert.vbs` - an open, a save and a close, touching no
  field - with the review-markup display turned off first (see "Cutting a golden set").

`-Dfidelity.updateFields=true` uses the script named by `-Dfidelity.fieldUpdateScript=<path>` if
you give one, and otherwise writes one into `outDir` - documents4j's default plus a field update.
Writing our own rather than using the sample in `docx4j-samples-resources` is deliberate: that
sample calls `wordDocument.TablesOfContents(1).Update` inside the `On Error Resume Next` block
that precedes its `Err` check, so **a document with no table of contents quits -2**, which
documents4j reports as `The input file seems to be corrupt`. The generated script updates every
story range's fields (the body, but also the headers, footers and footnotes, which
`Document.Fields` alone does not reach) and every TOC, then clears `Err`, so a document with
neither is converted rather than failed.

Leaving `fidelity.updateFields` unset changes nothing about the machine's configuration and
prints what that resolves to - which is itself worth running once, since **whether the goldens
were cut with a field-updating script has never been checked**, only assumed.

## Fonts read for their metrics only

Some layout decisions turn on the width of the document's own face rather than the
substitute's - which tab stop a numbering tab reaches being the case this was built for.
`docx4j.fonts.metricsOnly.dirs` names directories whose fonts docx4j **measures** and never
draws in; they are not discovered as physical fonts, so nothing on the page changes colour,
shape or class because of them.

```bash
java -Ddocx4j.fonts.metricsOnly.dirs="$S/../Fonts" -cp "$CP" org.docx4j.fidelity.Fidelity score ...
```

`$S/../Fonts` is the reference VM's own Windows font folder, which is the set Word laid the
goldens out in - so this is "measure the label the way the machine that cut the golden would
have". Only faces this machine has **not** got are consulted, so pointing it at a whole font
folder is safe: where docx4j has the face it draws in it and the measurement is already the
document's own.

Measured on a corpus CV (CR-001 batch 49 item 2): its level declares a Symbol
`arrowdblright` bullet, Word's glyph is 0.987 em = 218 twips at 11pt and ends past the
paragraph's 1548-twip stop, and the substitute this machine draws is 0.838 em = 184 twips and
ends 11 twips short of it, so the tab took a stop Word passes. 278 of the 451 corpus
documents declare Symbol or Wingdings on a numbering level, so this is not a one-document
rule; **the corpora must be scored with the same setting on both sides of a comparison**, or
the difference measures the property and not the change. Every `scoreboard.txt` therefore
carries a `metricsOnly fonts` line beside its `renderer` line, naming the directories or
`unset`, so a scoreboard says which measurement it is.

**A batch's gate is scored with it unset** - the shipped default, reproducible on any machine,
and what a user gets. A run with it set is a *supplement*, reported alongside for an item whose
rule measures a label or a face, and named as such.

## Scoring a real-document corpus

`run` is for the hand-built probes: it renders everything, stops at the first
exception, and writes an HTML report with page images. `score` is for a corpus of
hundreds of real documents, where some will fail and the question is not "what
does this one document do" but "did this change help across the corpus".

```bash
CP="target/classes:target/lib/*"
java -cp "$CP" org.docx4j.fidelity.Fidelity score <corpusDir> <refPdfDir> <outDir> [baseline.csv]
# -Dfidelity.timeoutSeconds=120  per-document conversion timeout (default 120)
# -Dfidelity.only=id,id          restricts the run to those documents
# -Dfidelity.threads=N           documents at once (default 12; 1 = sequential); see "Scoring in parallel" below
# -Dfidelity.long=include|skip|only  the corpusDir's long.txt documents: all (default), left out, alone
# -Dfidelity.longTimeoutSeconds=600  their timeout, always
```

**Long documents (17.3.9).** A corpus may list its long documents (100 Word pages or more) in `long.txt` beside
its docx files, one id a line, `#` starting a comment. A few of them find what only length shows (pagination rules;
small errors adding up over hundreds of rows), but as a group they held most of a gate's render time, its memory
(a gate's peak 15.5 GB against 5.3 GB without them, x642) and much of its noise. So a routine change is gated with
`-Dfidelity.long=skip` (r7910's `LONG=skip gate.sh ...`), and a change to pagination or line pitch, a renderer drop
or a release with them. Listed documents always get the longer timeout, so a busy machine cannot fail them.

Every `<id>.docx` in `corpusDir` that has an `<id>.pdf` in `refPdfDir` (the Word
PDF of the same basename) is rendered to `<outDir>/fop/<id>.pdf` (and `.fo`) and
compared against it. On one thread documents are done smallest first, so a run that is
cut short has still covered the most documents. A document that throws is one `error`
row and a document that hangs past the timeout is one `timeout` row; neither stops
the run. No page images and no per-document HTML report are produced — at this
scale the CSV is the report.

Outputs, in `outDir`:

- **`scoreboard.csv`** — one row per document, plus a final `TOTAL` row carrying
  the aggregate (its numeric columns are a convenience; the whole aggregate is
  also spelled out as text in that row's `firstDivergence` column, and reading a
  scoreboard back recomputes the aggregate from the document rows).
- **`scoreboard.txt`** — the aggregate, the delta if a baseline was given, then
  one line per document, worst line parity first.

Columns:

| column | meaning |
| --- | --- |
| `id` | the docx basename |
| `compatMode` | the leading number of the name (`12_...` → Word compatibility mode 12), blank if the name does not start with one |
| `sizeBytes` | size of the docx |
| `status` | `ok`, `error` (threw), `timeout` (no result in time), `noref` (no Word PDF, not scored) |
| `refPages` / `candPages` | page count, Word / docx4j |
| `refLines` / `candLines` | text lines extracted from each PDF |
| `lineParity` | reference lines that have an identical line in the candidate, 0-1 — the headline number |
| `pageParity` | matched lines that are also on the same page |
| `matched` | matched line count |
| `merged` | of `matched`, the pairs the merging pass formed by concatenation |
| `medianDy` / `maxDy` | candidate minus reference baseline, in points, over lines matched on the same page |
| `refPitch` / `candPitch` | each side's own line pitch: the median baseline gap between consecutive lines on a page, counting only pairs stacked one above the other. The cells of a table row are consecutive extracted lines too, and the gap between them is no line pitch, so they are left out — see `LayoutComparison.linePitch` |
| `firstDivergence` | the first line- or page-break difference |
| `error` | first line of the exception, for `error` / `timeout` rows |
| `class` | which class of layout rule this document can be evidence for — `2`, `2n`, `3a` or `3b`, empty on an unscored row. See "The class and the substituted share" below and `RULE-CLASSES.md` |
| `substShare` | the fraction of the document's text runs set in a substituted family, on whichever side is worse |
| `basis` | which docx was scored: `corpus` (the third-party file) or `resaved` (Word's own save of it). The two are not comparable |

### Scoring in parallel, and several corpora in one JVM

`-Dfidelity.threads=N` scores N documents at once: by default 12, where a gate stops getting
shorter on this 24-thread machine (see the measurements below); 1 is the sequential run, which
every scoreboard before 2026-11-01 came from.
Each document is still converted in its own thread named `fidelity-score-<id>`, under its
own timeout, and its row, its `classes.txt` line and its `timings.csv` line take the place
the sequential run gives them, so those files and `scoreboard.csv`/`.txt` do not depend on
the thread count; only the order of the log does. With more than one thread the process's
standard output and standard error are one stream, so that a progress line cannot cut an
event line in a log that takes both (events.py reads an event at the start of a line).

```bash
# the four corpora in one JVM, a log each, then the probes in their own (they are scored
# without -Dfidelity.hyphenate, and the docx4j properties are the JVM's)
java -Xmx14g -Dfidelity.threads=12 -Dfidelity.fonts=... -Dfidelity.hyphenate=false -cp "$CP" \
    org.docx4j.fidelity.Fidelity scoremany \
    ~/fidelity-real/score/bNEW.log ~/fidelity-real/resaved-nofields ~/fidelity-real/goldens-nofields \
        ~/fidelity-real/score/bNEW ~/fidelity-real/score/bOLD/scoreboard.csv \
    ~/fidelity-real2/score/bNEW.log ...   # five arguments per corpus; '-' for no baseline
```

`scoremany` puts every corpus's documents in one pool, so one corpus's long document runs
beside the others' documents rather than after them, and the JIT warms up once rather than
per corpus (it is most of the CPU of a corpus-sized run: a 75 s sequential run of real-c2
used 202 s of CPU, and through a 17 s run of it on 12 threads eight C2 compiler threads were
busy). Each corpus gets the files its own `score`
would write, its log included: what a document's conversion logs goes to the log of the
corpus it belongs to; the start-up lines (the font set's walk) are the JVM's own output.

- **`timings.csv`** (written by `score` and `scoremany`): per document, in the scoreboard's
  order, `ms` (the timed work, or the timeout) and its parts `renderMs`, `refExtractMs`,
  `candExtractMs`, `compareMs`, then `classMs` (the class reading, not timed). With more
  than one thread, documents are started longest first by the *baseline* run's
  `timings.csv` (documents it does not know first, largest first), else by size.
- **The layout cache.** Word's PDFs do not change between runs, so their extracted layouts
  are kept in `~/.cache/docx4j-fidelity/layouts` (`-Dfidelity.layoutCache=<dir>`, or `off`).
  An entry is found by the SHA-256 of the PDF's bytes, under a directory named for a
  fingerprint of the extractor's class files, PDFBox's version and every `fidelity.*`
  property except those that only steer a run, so a change to any of them misses the cache
  instead of reading a stale layout (and leaves the old directory, about 90 MB for the four
  corpora and the probes, to be deleted freely). It holds the goldens' text: like the corpus,
  it stays on this machine.
- **The timeout is wall time**, and a document under contention takes longer: 2.4 times
  as long at 12 threads, 3.1 at 16 (real-c2, 2026-11-01). A document near the timeout
  sequentially can time out in parallel, and shows as a status change in movers.py.

Measured 2026-11-01 on the i9-12900K (24 threads), b294's jars, all four corpora and the
probes; every run gave b294's scoreboards, `classes.txt` and per-document event counts:

| layout | wall |
| --- | --- |
| sequential, a JVM per corpus (b294) | 9.7 min |
| a JVM per corpus, 12 threads, cache cold / warm | 166 s / 135 s |
| `scoremany` + probes, 12 threads, baseline without / with `timings.csv` | 117 s / 90 s |

Past 12 threads the run does not get shorter (8: 76 s, 12: 69 s, 16: 70 s for the four
corpora): it is as long as real3's longest document, 47 s alone and about 69 s beside
the others, started first. Memory is set by that one document, not by the thread count:
12 GB live after a collection at 8 threads and at 16, so it needs `-Xmx14g` as it did
sequentially (in `-Xmx8g` it is an `OutOfMemoryError` row); the JVM's peak RSS was 11 to
15 GB.

### The class and the substituted share

A golden does not always measure the same thing. Where both machines had the document's
fonts it measures Word's layout of those fonts and a residue is docx4j's defect; where
docx4j lacks one it measures what the metrics table and the metric-compatible clones are
worth; and where **Word** lacked one the golden measures Word's own substitution, and is
no evidence about layout at all. `RULE-CLASSES.md` sets that out; the `class` column says
which case each document is, so that a rule is never gated on a mean taken over all of
them at once:

- **`2`** — Word embedded a face of its own for every family the document sets text in,
  and docx4j substituted none of them. This is the exporter's own number.
- **`2n`** — Word had them all; docx4j drew one or more in a near-metric clone or a
  measured stand-in (`Grade.NEAR`).
- **`3a`** — docx4j drew a family the document uses in a face of the same class, or in
  nothing (`Grade.CLASS` or `Grade.NONE`).
- **`3b`** — Word itself embedded another face for a family the document uses. It wins
  over `3a`: whatever docx4j did, the reference is already not the target. Reported,
  never gated on.

A symbol font (Symbol, Wingdings, Wingdings 2, Wingdings 3, Webdings) is graded `CLASS` on
the default font set, because docx4j draws its Unicode replacements in a substitute face, so
a document whose only substituted family is one of them is `3a` there; with the VM's own
faces supplied (`-Dfidelity.fonts`), docx4j since 17.3.1 draws the installed font itself,
with the document's code points, the grade is `EXACT`, and the same document is `2`.

Both sides are read at scoring time, per document. The Word side is the faces the golden
PDF embeds (`PdfFonts.faces`, subset tags stripped) against the families the document's
runs resolve to; the docx4j side is the grades `FontsAnalysis` reports for the render
that was just scored, so they are that render's own decisions and not a fresh guess. The
families come from docx4j's own use walk — `RunFontSelector.documentFontFor` per
character over the body, the headers and footers, the notes and the comments, with each
run's effective properties resolved by `PropertyResolver` — not from a reading of
`w:rFonts`. A face name in a PDF is the face's PostScript name with the style welded on
(`TimesNewRomanPS-BoldMT`), so the two are compared with letters and digits only and
either allowed to be a prefix of the other; a legacy code-page suffix
(`Times New Roman CYR`) is dropped first.

`scoreboard.txt` and the delta report the aggregate **per class** as well as per corpus,
which is what a batch gate reads: no loss on class 2, every class 3a mover explained, 3b
ignored. `classes.txt` beside them names, per document, the families Word did not embed
and the families docx4j substituted with their grades — which is where a re-cut list
comes from.

Both columns are additions: `readCsv` reads by name, so a scoreboard written before they
existed is still a valid baseline and reads with an empty class. `rescore` leaves them
empty, because it does not render and so has no mapper to ask.

The aggregate is: documents scored / errors / timeouts / no-reference; documents
with the same page count; lines matched over lines total; merged pairs; median and
mean line parity; and documents at line parity >= 0.98.

**Merged pairs** are the one thing in the score that is not a straight text match,
so the column exists to keep them visible. The two PDFs carry the same ink but
their extractions need not agree on where one line ends and the next begins - Word
sets a list bullet on its text's baseline and reads `• Physical access` as one
line where docx4j sets the bullet 4.15pt above at 9pt and reads it as two, and no
threshold applied to both sides can settle that, because the disagreement is
vertical and each side is internally consistent. So after the LCS a reference line
left unmatched is offered the two or three unmatched candidate lines whose texts
concatenate to it exactly, and vice versa, provided they are consecutive, on the
page the surrounding matches say this one landed on, start within 2pt of the same
x, and lie within half an em of one another vertically (a real line pitch is at
least 1.15 em, so two lines of one paragraph can never be merged into Word's one).
The pass can only add pairs, never remove them - measured over the three corpora
it lifted mean line parity 0.9061 → 0.9130, 0.8818 → 0.8890 and 0.9240 → 0.9317
with 46, 48 and 36 documents up and **none** down, and no reference-line,
candidate-line or page count moved. What it hides is the exporter defect
underneath: a label painted off its text's baseline is no longer counted twice by
line parity, and only the pair's `dy` still carries it. `merged` is how many pairs
a document's score rests on; `-Dfidelity.merge=false` restores the pairing without
it, and `-Dfidelity.mergeDump=true` prints every pair it forms.

`rescore` is `score` without the render:

```bash
java -cp "$CP" org.docx4j.fidelity.Fidelity rescore <corpusDir> <refPdfDir> <candPdfDir> <outDir> [baseline.csv]
```

`candPdfDir` is a previous run's `fop` directory, so a change to the extractor or the pairing
- a measuring change, not a rendering one - can be re-baselined on the very renders the
baseline was cut from, and its worth read on its own. That is how the two normalisations
below were separated from the change of basis they shipped with. A document with no
candidate PDF is one `error` row.

The loop for a layout change:

```bash
java -cp "$CP" org.docx4j.fidelity.Fidelity score corpus goldens target/score
cp target/score/scoreboard.csv target/baseline.csv     # keep the "before"
# ... make the layout change, rebuild docx4j-export-fo and this module ...
java -cp "$CP" org.docx4j.fidelity.Fidelity score corpus goldens target/score target/baseline.csv
```

The second run prints the aggregate before and after side by side, then every
document whose line parity moved by more than 0.02, or whose status or
page-count equality changed — regressions (biggest drop) first, then
improvements. Accept the change only if no aggregate figure falls and no
document regresses beyond that noise floor; a change that lifts the mean while
breaking a handful of documents needs those documents looked at individually
(`run` with `-Dfidelity.only=<id>` gives the page images).

### More class 2 documents: `FontRewrite`

`org.docx4j.fidelity.corpus.FontRewrite` makes copies of corpus documents whose fonts the two
machines do not draw alike, rewritten to faces both have, so that goldens cut from the copies
are class 2 (the layout fidelity plan, `../docx4j-portfolio/docs/layout_fidelity_plan.md`
section 4). It takes a baseline's `classes.txt` per corpus as its evidence:

```
java -cp "$CP" org.docx4j.fidelity.corpus.FontRewrite <baselineScoreDir> <outCorpusDir> ~/fidelity-real ~/fidelity-real2 ~/fidelity-real3
```

- **Which documents:** left-to-right European documents of class `2n`, `3a` or `3b`, made from
  Word's re-save, that substitute a font outside the Windows VM's common fonts (those are
  copied to the scoring machine instead; a document lacking only those is left alone), and every
  `3b` document.
- **Which fonts:** those substitutions, Word's missing fonts in a `3b` document, and whatever
  else `FontsAnalysis` does not grade EXACT in the document, bar the VM and symbol faces. Every
  other font is left exactly as it is.
- **What they become:** by metric twin where the name says which face it is (Calibri ->
  Carlito, Arial and Helvetica -> Liberation Sans, Times -> Liberation Serif, Courier ->
  Liberation Mono, PostScript and localised spellings included). A styled or PostScript
  spelling of a VM font becomes that font (`TrebuchetMS,Bold` -> Trebuchet MS); Caladea is not
  Cambria's twin. Otherwise the font table's `w:pitch` and `w:family` decide (fixed is mono,
  swiss and modern sans, roman serif), then the name; symbol faces go to DejaVu Sans.
- **Where:** every XML part under `word/`, as text rather than through JAXB, so nothing else
  in the package changes. That covers `w:rFonts`, DrawingML `typeface` (the theme's major,
  minor and script fonts included, matched through `CJKToEnglish` for the East Asian
  spellings), the font tables (a renamed entry loses its `w:altName`, and a second entry of
  one name is dropped), and VML `font-family`. Each copy is then searched for the old names.

`font-rewrite-manifest.tsv` records each copy's mapping. The first run (b74 evidence, 4 October
2026) made 107 copies, the share's `real-c2` group. `FontsAnalysis` then reports every font in
them as EXACT, a VM font or a symbol font.

## Colour probes and tools (CR-034)

Not layout: CR-034 (`docs/developer/change-requests/CR-034-theme-colours-resolved.md`) measures
how Office resolves colour references, so that docx4j's resolver can match it.

- `org.docx4j.fidelity.corpus.ThemeColourProbes <dir>` writes the probes (Word, PowerPoint and
  Excel files in the Office 2023 theme, each case a labelled shape, run, paragraph or cell) and
  `cases.tsv`, which says what each label's colour is written as.  They are not in `Corpus`'s
  probe list and are not scored.
- `tools/office-colours.ps1` (on the VM) opens each probe in its own application and exports a
  PDF into `goldens\`.
- `tools/office_colours.py CASES PROBE PDF` reads Office's PDF with `mutool trace`: for each
  label, the fill it sits in, the outline around that, the label's own colour, and thin rules
  near it (borders, underlines).
- `tools/theme_colour_scan.py DOCX...` counts the WordprocessingML theme colours in a corpus
  against the value Word wrote beside each, and with `--triples` and `--stale` writes the test
  vectors and the disagreements (counts and colours only: nothing from a document but, in
  `--stale`, a paragraph's first 40 characters, for finding it in Word's PDF).

The chart probes (`chart-box-*`, CR-035) are ordinary layout probes in `Corpus`; their charts are
copies of Word's default chart (`chart-template.docx`) with the title, axes and legend deleted, so
every scored line is the document's own.

## Chart render probes and tools (CR-037)

Not layout either: CR-037 (`docs/developer/change-requests/CR-037-charts-drawn-svg-png-pdf-html.md`)
draws charts, and measures Office's drawings of them as numbers.

- `org.docx4j.fidelity.corpus.ChartRenderProbes <dir>` writes the render probes (sets R1 to R10,
  each chart made by `ChartCreator` as an xlsx and a docx, R1's as a pptx too, every file of a
  probe in one theme) and `probes.tsv` (size, theme, the Excel gallery style R10 applies, where
  the chart sits on the PDF page).  The probes are on the share, `office_charts\cr037\probes`.
- `tools/office-chart-render-probes.ps1` (on the VM; `RUN.txt` beside the probes) has Excel dump
  each chart's layout from its object model (JSON) and export its picture, and Word and
  PowerPoint save theirs as PDF (and dump their own layout).
- `tools/chart_trace.py PDF --box x,y,w,h` reads a chart's region of a PDF (`mutool trace`): its
  lines of text (string, font, size, colour, baseline, centre) and its paths (colour, box, each
  subpath's box and vertices), in points from the chart's top left.
- `tools/chart_score.py` compares: `traces` (two readings: texts by string, parts by kind and
  colour), `layout` (an Office layout dump against a reading: titles, labels, legend entries,
  the plot area's inside, each point, the value axis's numbers), `raster` (a PNG against a PNG
  or a PDF's chart box), `baseline DIR` (Office against Office over a run: the tolerances), and
  `fixtures DIR OUT` (the oracle for the build, `docx4j-chart-render/src/test/resources/charts/render/`).  Office's
  object model reports elements from 4pt inside the chart's box (`ORIGIN`; CR-037 §11).
- `tools/chart_outputs.py --cp "$CP" --out DIR --fonts FONTDIR` is phase 3's gate: Office's own
  charts (the oracle's `office/`: Word's Insert Chart of each type, PowerPoint's) through docx4j's
  outputs (`org.docx4j.fidelity.corpus.ChartOutputs`: the docx through the PDF output by the
  visitor and by the XSLT, the pptx through the SVG-in-HTML output printed by headless Chrome),
  each chart read with `chart_trace.py` and held to CR-037 D4's tolerances against Word's or
  PowerPoint's PDF.  `FONTDIR` holds docx4j's font jars' files unzipped (`fonts/` of
  docx4j-export-fo-fonts-theme2023, -crosextra, -croscore), given to Chrome through fontconfig:
  the HTML's text is drawn in whatever fonts the browser has.  The classpath needs
  docx4j-chart-render; the docx's dates in format 14 are drawn in the VM's short date.

## JUnit

`FidelityTest` generates and renders the corpus unconditionally, and compares
against goldens when `-Ddocx4j.fidelity.golden=<dir>` (or the
`DOCX4J_FIDELITY_GOLDEN` environment variable) is set. No tolerances fail the
build yet. `ScoreboardTest` covers the `score` mode's CSV, aggregate and delta
arithmetic on synthetic comparison results, so it needs no documents.

## How a line is extracted and paired

Both PDFs go through the same PDFBox-based extractor
(`extract/PdfLayoutExtractor`), so anything it does is done to Word's PDF as
well as to docx4j's; four knobs are worth knowing about.

- **`-Dfidelity.wordGapEm=`** (default `0.25`) is how wide a gap between two
  glyphs, as a fraction of the font size, is read as a word space where the PDF
  has no space glyph. It was 0.15, which split words: Word's own PDF of one
  corpus document has a heading PDFBox read as `Inte ntion of the 5 week
  Program`, where `mutool draw -F stext` reads `Intention` with the glyphs
  running 12.75..54.91 contiguously. A space is never that narrow - an ordinary
  one is 0.25 to 0.28 em in these documents' fonts, and a justified line
  compresses one to about 0.19 em at worst - so 0.25 is below the narrowest
  space and above the widest intra-word gap measured. The same threshold is the
  median word gap the line splitter compares a wide gap against, so it also
  stops a tabbed line being split in two where Word's PDF keeps it whole.
  Measured over the goldens of five table-of-contents-heavy documents, it
  changes 0 / 2 / 0 / 4 / 24 lines.
- **`-Dfidelity.leaderNormalise=false`** turns off the leader-run
  normalisation in `PdfLayout.Line.key()`, which is what the LCS pairs on. Runs
  of three or more leader glyphs (`.`, `·`, `‧`, `_`), however spaced, collapse
  to one token together with the whitespace around them, so a dot leader whose
  dots differ by one still pairs: Word writes `duty ...... 5`, where its dots
  sit on the reference area's grid, and docx4j's start on the text, so the two
  extracted `duty ...... 5` and `duty......5` although the geometry agreed to
  0.2pt. Measured, it is worth +0.113, +0.031, +0.021, +0.017 and +0.014 of
  line parity on five documents.
- **`-Dfidelity.dateNormalise=false`** turns off the date/time normalisation in
  `PdfLayout.Line.key()`. A `DATE`, `CREATEDATE`, `PRINTDATE`, `SAVEDATE` or
  `TIME` field prints the day the PDF was made, so a golden cut on one day never
  pairs with a render made on the next: the line drifts out of the LCS, takes
  its neighbours with it, and the document's score falls by a line a day for
  reasons that have nothing to do with layout. A date - `05.09.2026`,
  `2026-09-05`, `9/5/2026`, `5 September 2026`, `5. September 2026`,
  `5 de septiembre de 2026`, `5 сентября 2026`, `September 5, 2026` - therefore
  collapses to one placeholder token, and a clock time (`14:05`, `14:05:32`,
  `2:05 PM`) to another. Month names cover the locales the corpora are written
  in; a year is four digits, or two where day and month are two digits each and
  in range - day first (`05.10.26`, Word's `dd.MM.yy`) or, with `/` or `-`, month
  first (`10/30/26`, en-US `MM/dd/yy`) - so a section number (`1.2.34`) or a money
  amount is not a date. (Until 2026-11-01 the two-digit year was day first only,
  and a document with an en-US `MM/dd/yy` footer scored 4 lines lower on a run
  made after the 12th of a month.) Both sides go through it, so nothing is hidden that is
  not equally hidden on Word's side, and the geometry of a paired line is still
  compared in full — a date we lay out in the wrong place is still counted
  against us.

  It touches **1111 of 71610 golden lines in 105 of 156 documents** on batch 2
  (1121 of 71818 in our renders), **503 of 40308 in 103 of 191** on batch 1
  (498 of 40048), and **12732 of 185685 in 73 of 102** on batch 3 (12686 of
  190751). Re-baselining the three corpora on it moved the aggregate very
  little, which is the point — it removes a drift rather than adding a score:
  batch 2 lines matched 54510 -> 54516 and mean parity 0.8393 -> 0.8394, batch 1
  34546 -> 34547 and 0.8751 -> 0.8752, batch 3 161321 -> 161430 and
  0.8644 -> 0.8649 (one document +0.030, `parity >= 0.98` 14 -> 15). Without it
  those numbers would have fallen again the next day.
- **`-Dfidelity.nbspNormalise=false`** turns off the folding of the three no-break
  spaces (U+00A0, U+2007, U+202F) to an ordinary space before a line's whitespace
  is collapsed. `\s+` is exactly the set `Character.isWhitespace` accepts, which
  excludes those three by definition, so a `1 000` written with the document's own
  U+00A0 on our side and with a plain space in Word's PDF read identically and never
  paired. It is done to both sides in the text assembly, so the reported text is the
  folded one too. Measured by `rescore` over the b34-seam renders: on the 95 corpus
  documents holding ten or more of them, mean parity 0.8351 -> 0.8478, +145 lines
  matched, ten documents up and none down, one of them 0.105 -> 0.947; 173 documents
  contain at least one.
- **`-Dfidelity.lineNumberNormalise=false`** keeps Word's **line numbers**
  (`w:lnNumType`) in the reference. **This one is a declared floor, not a
  measurement fix.** docx4j cannot render line numbering - there is no support for
  it, and XSL-FO and FOP have no facility for it - so a document that numbers its
  lines has a number in Word's margin on every line and nothing on ours; the
  extractor reads Word's number as a prefix on every line (or as a line of its own
  where the gap to the text is 20pt or more, and always on an empty paragraph), and
  not one line pairs. Dropping the numbers is the harness choosing not to count a
  defect it knows about. On each page the text's left edge is the leftmost ink that
  is not a leading run of one to three digits; a leading run whose glyphs lie wholly
  left of that edge is dropped from its line, and a number-only line there is
  dropped whole - but only where the page has at least two such lines, their numbers
  increase down the page and their right edges agree, which is what line numbers do
  (Word sets them flush right at a fixed distance from the text) and a column of
  data or a page of `1 Scope` entries does not. A heading that starts with a number
  sits at the edge, not left of it, and is untouched. Symmetric, as the rest are:
  ours never has a number to drop, but the same test runs on both sides. The two
  corpus documents that set it score **0.1661 and 0.1158 with the numbers counted,
  0.7386 and 0.9913 with them dropped** (b34-seam renders, `rescore`); the rest of
  the corpora is untouched by it. Anyone measuring what line-numbering support
  would be worth should switch it off first.
- **`-Dfidelity.rowTolerancePt=`** (default `3`, `0` turns it off) is how far
  apart two lines' baselines may be and still be read as one row, which is
  ordered left to right rather than by baseline. The comparison is an LCS over
  the line list in order, so a pair of lines the two PDFs put in the opposite
  order is a pair it cannot match, and it loses both. That happens wherever a
  label cell sits beside the text it labels: a `w:vAlign` label and the first
  line of the body column beside it are within a line of each other, and which
  has the smaller baseline is decided by a fraction of a point - Word puts one
  corpus document's `Assessment of student` 0.7pt *above* the `Diagnostic
  assessment: KWL chart` it labels and docx4j puts it 7.0pt *below*, so the
  strict baseline order disagrees although both renders paint the same row.
  Measured over eight label-heavy documents, 8086 reference lines: 6458 lines
  matched at 0, 6725 at 2pt, **6730 at 3pt**, 6722 at 4pt, 6686 at 5pt, 6738 at
  8pt (but median parity 0.8620 against 3pt's 0.8697), 6526 at 12pt, where a row
  starts swallowing the next line of a column. A column's line pitch is at
  least 9pt in the densest of those tables. Over the three corpora the change is
  worth +0.4 to +1.0% of matched lines and +0.004 to +0.007 of mean parity, with
  no page count moved (it is a measuring change, not a rendering one).
- **`-Dfidelity.minSplitPt=`** (default `20`, `0` turns it off) is how wide a
  gap must be before it can split a baseline into two lines at all. The other
  split tests are relative (0.7 em, three median word gaps), so a short tab gap
  splits a line whenever it is written as a real gap and does not when it is
  written as space glyphs, and Word and docx4j do not agree on which: Word's
  PDF writes the tab between a list label and its text as space glyphs, so
  `1. Introduction` is read as one line, where ours writes no glyph in the gap
  and it is read as two. It is nearly inert - four reference lines and one
  extra match out of 8086 on those eight documents - and kept only because the
  asymmetry it closes is systematic, and it can only merge, on both sides
  alike. The vertical-rule split (a real cell boundary) is not subject to it.

  Both ways of resolving that same asymmetry have now been measured over a
  whole corpus and neither pays, so **do not re-open it without new evidence**.
  Merging harder - raising this threshold - is inert: over an unbiased quarter
  of the 191-document corpus, mean line parity is 0.8967 at 20pt, 0.8973 at
  32pt and 0.8950 at 72pt, and turning the column-gutter rule off moves it by
  0.0001. Splitting instead - `-Dfidelity.inkGap=true`, below - wins big on the
  documents the hypothesis was written from and loses across the corpus.

- **`-Dfidelity.inkGap=`** (default `false`) measures the gap that decides a
  split from the last glyph that put *ink* on the page rather than from the
  last glyph of any kind, which is symmetric: a tab Word writes as a space
  glyph and one we write as nothing are then read alike. On the twelve
  documents the triage ledgers named for this it is a clear win (lines matched
  91.6% -> 93.2%, mean parity 0.9147 -> 0.9235, four documents to 1.0,
  including the one whose 278-against-362 line inflation motivated it, which
  becomes 362/362). Over the whole corpus it costs: reference lines
  40339 -> 41840, matched 35053 -> 36251, so the newly separated lines match at
  80% against the corpus's 86.9%, mean parity falls 0.8816 -> 0.8711 and 34
  documents fall against 22 that rise. The extra splits are real cell
  boundaries and the exposure is honest, but it moves the yardstick without
  improving the layout and breaks comparability with every earlier scoreboard.
  Kept, off, so the measurement can be repeated.

- **`-Dfidelity.clusterTolerancePt=`** (default `1`) is the floor on how far
  apart two glyphs' baselines may be and still be read as one line; the
  tolerance actually used is the larger of it and 0.3 em. It is **inert**,
  because 0.3 em already exceeds it for any body text: 1, 1.5 and 2pt score
  identically and 2.5pt and above are worse. Line-grouping instability at ~2pt
  was reported by all three corpora, and this is the measurement that says it
  is not the cause - the inflation is horizontal, and is `inkGap` above.

- **`-Dfidelity.columnGutterPt=`** (default `10`, `0` turns it off), with
  **`-Dfidelity.columnGutterLines=`** (`8`), **`-Dfidelity.columnSideFraction=`**
  (`0.3`) and **`-Dfidelity.columnBalance=`** (`0.6`), splits a line at the
  page's **column gutters**. The per-line tests cannot see a two-column page: a
  gap splits a baseline only where it is more than three times *that line's*
  median word gap, and a justified line's word gaps are stretched - on the page
  which motivated this, to 4.7pt against the same font's natural 2.5pt space -
  so the 51pt gutter between the columns is under three of them and the two
  columns are read as one line, where Word's PDF (whose two columns' baselines
  are a fraction of a point apart) reads them separately and every line of the
  page fails to match.

  The page's geometry says where the columns are without reference to any one
  line: a run of x that no glyph on the page puts ink in, at least 10pt wide,
  with at least 8 lines each side, each side spanning at least 0.3 of the page's
  ink and at least 0.6 of the other side's. It is measured from the same glyph
  boxes on both sides, so Word's PDF and ours find the same bands, and it can
  only ever split a line further - never merge two.

  Each guard earns its place. Without the *side fraction* the rule fires on
  every hanging indent (the band between a bullet and its text is 13pt wide and
  repeats on every line): two columns span about 0.47 of the page's ink each, a
  bullet column 0.01 and a label column 0.15, and without it the aggregate fell
  on all three corpora. Without the *balance* it fires where a narrow label
  column sits beside full-width prose (0.45-0.51), and there whether the band is
  clear on a given page is decided by one long line, so the two PDFs find it on
  different pages and the split is one-sided, which loses lines rather than
  winning them (-0.084 and -0.051 on two documents). Word's own columns are
  equal unless `w:cols/@w:equalWidth="0"`, and the measured pairs are 0.76 to
  0.99; the cost is that a genuinely unequal section (157/318pt is 0.49) is left
  to the per-line tests.

  Re-baselining the three corpora on it: mean parity 0.8802 -> **0.8812** on
  batch 1 and 0.8473 -> **0.8487** on batch 2, both with no page count moved,
  and 0.8808 -> 0.8802 on batch 3 - where the whole of the fall is one document
  whose render has four pages to Word's five, so the gutter on Word's page 5 has
  no counterpart in ours. Ten documents gained, up to +0.17 and +0.15; six lost.
- **An invisible rule is not a rule.** `PdfLayoutExtractor.verticalRuleBetween`
  splits a baseline cluster at a thin vertical box, which is how a table row is
  read as one line per cell on both sides. Word paints its cell borders as
  *filled* rectangles, so they arrive with a real width; FOP paints them as
  *strokes*, whose bounding box is zero-wide for a vertical line - so the width
  alone cannot tell a genuine border from one that paints nothing. The colour
  can: a document which collapses its cell boundaries had FOP stroke 52 of them
  a page in **6pt white on white paper**, where Word's PDF of the same page
  draws nothing at all, and every one split a row into one line per cell -
  7784 candidate lines against an unchanged golden's 222 pages became 15362.
  A box whose paint converts to RGB above 250/255 on every channel is therefore
  not a rule. Its visible neighbours, and the 364 grey 1pt strokes of another
  document's table, are unaffected; measured, one document gained 0.26 of line
  parity and one lost 0.07 (its rows now pair whole rather than cell by cell).

- **An em is the size a glyph was drawn at, not the size the `Tf` names.**
  `TextPosition.getFontSizeInPt()` is the `Tf` size scaled by the *text* matrix, and
  a PDF may put the scale in the *graphics* matrix instead: an SVG picture drawn
  through a scaled `Graphics2D` - a Windows metafile rendered by CR-011, which is how
  41 of the 449 corpus documents draw their diagrams - arrives as `/F5 0.25 Tf` under
  a CTM scaled by 72, so `getFontSizeInPt()` reads **0.0** where the glyph is painted
  at 18pt. Every em-relative rule above then degenerates - the word-gap test becomes
  "any gap at all" - and a diagram label extracts as `M A I S 2 I D M` against Word's
  `MAIS2IDM`: 170 unmatched lines in four documents of corpus 3 alone, on geometry
  the two renders agree on to within a point (ledger4 cause M13). The extractor
  therefore takes the larger of that and `getXScale()`, which is the same size read
  off the text *rendering* matrix and so carries the CTM. For ordinary text the two
  are equal to the last digit (measured on a corpus render: every body glyph reports
  `sizePt=14.0000 xscale=14.000`), so it changes nothing except where the nominal
  size is not the drawn one, and it runs on both sides. Worth, on the b61-labelascent
  renders: sum line parity **+0.4525 / +0.0853 / +0.1483** over the three corpora and the
  probes unchanged, with **16 documents down**, the worst by 0.031 - Word's own PDFs have
  scaled-matrix text too, so its reference line counts move by one or two as well, which
  is the symmetry doing its job rather than a defect exposed or hidden.

- **`-Dfidelity.descale=false`** reads a page with **Word's markup pane** as it is
  printed (`extract/MarkupPane`, docx4j CR-100). When Word for Windows prints with
  markup and a comment gets a balloon, every page's content is drawn already scaled
  by `k` (`floor(300 W / (W - mr + 265)) / 300`, 228/300 on Letter with 1in margins)
  with a grey pane down the right holding the balloons. No `cm` carries the scale,
  so against docx4j's render every line of such a golden is out of place. The
  extractor finds the pane (a grey 0.949 fill from right of the page's middle to the
  paper's edge, the scaled page's height plus about 0.2pt), reads `k` from its height
  and the content's top from its top, both on Word's 1/300 grid, and reads the page
  under the inverse transform, so glyphs and boxes come out in the document's units.
  It leaves out what the markup view added: everything from just left of the pane
  rightwards (balloons, labels, the connectors' second legs), thin strokes in a
  balloon's ink (the connectors' first legs, and the range's **brackets**, which are
  vertical strokes a line tall that would otherwise split the line as a table rule
  does) and fills in a balloon's tint (the range's highlight). A resolved comment's
  brackets keep the author's ink while its balloon is faded, so inks are also read
  off the brackets' shape: a vertical with a small serif at an end. A page without
  a pane, which is every page of docx4j's render and of every golden cut without
  comments, is read as before. The x681 control (2026-12-11) kept the four corpora's
  and the probes' scoreboards byte-identical; in the ndb set the one golden with a
  pane (32328b55db, Word's "Deleted Cells" balloons) went from 0.9949 to 1.0000. On
  the 118 commented ndb documents (Word's goldens with markup, CR-100's set
  ndb-commented) mean line parity is 0.9616 read this way and 0.7833 read as printed,
  the median line's dy 0.17pt against 17.67pt; CR-100's 54 Windows probes pair every
  line, within 0.37pt. The pane's `k` and offset are kept per page in
  `PdfLayout.pageMarkup`. `tools/markup_pane.py` reads the same pane from a PDF and
  checks `k` and the top against the law and CR-100's measured table, and counts the
  balloons. Word for Mac's pane (content at x 0.96, a scale off the 1/300 grid) is not
  modelled.

- **`-Dfidelity.window=false`** turns off the **windowed pass**, which is the one
  rule here that pairs lines out of document order; `-Dfidelity.windowPages=`
  (default `0`), `-Dfidelity.windowXPt=` (`2`) and `-Dfidelity.windowYPt=` (`3`) are
  its tolerances. The LCS is a longest *common subsequence*, so it already pairs as
  many lines as any monotone pairing can - but it cannot pair two lines the renders
  put in the opposite order, and one such pair costs two lines however identical they
  are. A document whose cells repeat short strings is where that bites: once the two
  sides differ by a page, only one occurrence of each repeated string can be bound
  and the rest are dropped, although every one of them is painted where Word paints
  it (`12_ru-RU_fields1_num_tbl_13383`: 177 of its 232 unmatched reference lines have
  an unmatched candidate line with the same text at the same x).

  After the LCS, then, each unmatched reference line is offered the unmatched
  candidate lines with the same text and takes the nearest one that is **in the very
  place it should be**: on the page the matched lines around it say this reference
  page landed on - a page map built from the LCS's own pairs, the median candidate
  page per reference page carried across pages that have none, so the window follows
  the real pagination - starting within 2pt of the same x, and on a baseline within
  3pt. At those tolerances the pair is the same line in the same place on the same
  page, differing only in which of the two the reading order reaches first: the same
  disagreement `rowTolerancePt` settles where it can see it. **Nothing that is laid
  out differently is rescued**, which is what makes it a matcher fix rather than a
  score.

  The looser windows were measured and rejected. A page of slack lets a running
  *page number* pair with the neighbouring page's - exactly the defect a document
  whose numbering is one out should be scored for (`12_en-US_fields1_num_tbl_4899`:
  121 lines rescued at one page of slack against 16 at none, 80 of them its page
  numbers). No baseline bound lets a line pair with a copy of itself 600pt up the
  same page (13383, 0.9462 against 0.9352). Worth, on the b61-labelascent renders:
  sum line parity **+0.4180 / +0.5884 / +0.3742** over the three corpora, **not one
  document down** (it can only add pairs), the probes unchanged to four decimal places.

All of these are measuring, not rendering: **re-baseline** (`rescore` the corpora
over the previous baseline's renders with the harness change alone) before scoring a
rendering change against them.

## Reading the report

- **line parity**: reference lines that have an identical line in the candidate.
  Below 100% means line breaks differ; fix that before reading dy.
- **page parity**: matched lines that are also on the same page.
- **dy / dx**: candidate minus reference baseline / start-x, in points, over
  lines matched on the same page. The median is the systematic offset, the max
  the worst case.
- **pixel diff**: differing ink pixels over the union of ink pixels, worst page.
- Overlay: red = reference only, blue = candidate only, black = both.
