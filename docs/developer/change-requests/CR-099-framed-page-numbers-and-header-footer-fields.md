# CR-099: framed page numbers and header and footer fields, as Word lays them out

Status: PHASE 6 BUILT 2026-12-14: step 1 DONE 2026-12-13 (D1 (a): frames with a width or a w:y; round frshapes); step 2 (fs06, lines narrowed beside a wrapping frame) BUILT in docx4j 2026-12-14, in effect on a renderer with static-content-wrap (fop/CR-087, drop r142), so it WAITS on that renderer's release (§7); step 3 DONE 2026-12-14 (round frshapes2: the frame's space before, no w:wrap, notBeside; the next paragraph's top border, from the gate x758/x759). Phases 1 to 5 DONE 2026-12-11 (phase 5's note acknowledged by both ports, no port work). Phase 1 (framed page numbers) DONE 2026-12-11, gate x664 PASS (§7). D2 to D6 DECIDED
2026-12-11 (Jason: "D2 to D6 as recommended; do phase 3"): phase 2's census done, its round dropped; phase 3 DONE
2026-12-11 (gate x680: 1210 +22, ndb up in 3, nothing down; §7); phase 4 closed as known limits (D4 over PAGE, D5, D6); phase 5's note sent to the ports 2026-12-11,
both acknowledged the same day (§7). Phase 1 started 2026-12-10 20:57 AEDT (Jason: "D7 as revised; start phase 1"). Proposed
2026-12-10. Jason's order, given in the docx4j-portfolio session at about 20:30 AEDT and relayed here,
when asked what to fix first after the gold-w22 probe round: "Framed pages, then field evaluation". Asked in this session
to "open a CR for framed page numbers plus the header/footer rule; please include this context about the Word's
differential treatment" (§2). Phase 0 (Word's rule) is done: gold-w22. D1 decided 2026-12-10 20:44 AEDT (Jason: "D1 as
recommended"): (b). D7 decided 20:57 (Jason: "D7 as revised"): one property, for the fields only. D2 to D6 decided
2026-12-11 as revised on phase 2's census (§6, §7).

## 1. Background

The maturity model's interaction matrices (2026-12-10) ranked Footers × Fields as the cell with the most unmatched lines
behind it and nothing measured: 5,076 lines in the corpora's documents with both, 10,552 in ndb's, interactions −0.04 and
−0.03 (correlational: the lines are the documents', not the cell's). Jason ordered a probe round on it ("Both, footers
first"): gold-w22, 21 probes `footer-field-*` (docx4j-layout-fidelity `Corpus.footerFieldProbe`, `Doc.addFooterContent`),
read 2026-12-10 against docx4j x659 on r7910, Word 16.0.20326.20440. Its controls matched gold-w21's glyph for glyph.

It found three wrong rules, each now a cause in the fidelity register (Enterprise):

- **framed-footer-page:** a page number in Word's own page-number frame is set on its own line (§3);
- **hdrftr-field-stored-result** and **formula-field-numpages:** fields in a header or footer are printed as stored,
  where Word evaluates them on each page (§2, §4);
- **page-number-format-per-field:** a PAGE field's own number format is lost to its section's (§4.3).

One thing it did not find: "Page X of Y" (six variants) matches Word, and the old reading that NUMPAGES was measured as
"MMM" (ledger H14) no longer reproduces.

## 2. Word evaluates a header's or footer's fields on every page, and a body's only on update

This is the difference the CR rests on. docx4j applies one rule in every part, Word's rule for the body.

**The body: Word prints what the file stores, until the field is updated.**

- DOCPROPERTY: a corpus invoice whose `docProps/custom.xml` says `invoice_nr=1018` while `document.xml` stores 10518.
  Word printed the stored text on all three lines involved (docx4j 17.1.0, `docPropertyCachedResult`).
- CR-067 round 8, by hand (Jason, 2026-10-29): Word's open leaves every field as stored unless the document holds a DATE,
  TIME or SAVEDATE. The user and document-information fields show their stored values until F9 (cases 20 to 22).
- Word's PDF, fields off (CR-067 round 8): where the document holds a PAGE, NUMPAGES, SECTION, SECTIONPAGES, PRINTDATE,
  REF or SEQ field, the print runs one update pass. In that pass every IF whose operands are literal or update
  themselves is recomputed. DOCPROPERTY, TITLE and formulas stay as stored. CR-067 D3 records that docx4j's writer does
  not imitate this pass, a named departure.
- Not measured: a formula or IF over PAGE in the body, under the goldens' settings.

**A header or footer: Word evaluates every field each time it lays out a page, with field updates off** (gold-w22):

- `DOCPROPERTY Title`, `TITLE`, `DOCPROPERTY Company` (app) and `DOCPROPERTY ProbeProp` (custom) print the package's
  values on every page; each stores `STORED`. A property the package lacks prints "Error! Unknown document property
  name." Word does that whatever the field stores.
- `SECTION` prints 1; it stores `S`.
- Formulas and IFs are evaluated page by page:
  - `{ = { PAGE } + 10 }`: 11, 12, 13;
  - `{ = { NUMPAGES } - { PAGE } }`: 2, 1, 0;
  - `{ = { NUMPAGES } - Skip }`, where Skip is a bookmark holding 1: 2 (9405's form);
  - `{ IF { PAGE } = { NUMPAGES } "End of document" "Continued" }`: Continued, Continued, End of document;
  - an IF whose text holds `{ = { PAGE } + 1 }`: "Turn to page 2", "Turn to page 3", "Last page".
- Each PAGE takes its own number format: `\* roman` i, `\* ALPHABETIC` A, `\* Ordinal` 1st, `\* CardText` one,
  `\# "00"` 01. A PAGE with no switch takes the section's `w:pgNumType/@w:fmt`.

**Word's re-save is not the reference for this rule.** Its re-save of footer-field-docprop keeps `STORED` in all five
fields, while its PDF prints the properties. Its re-save of footer-field-calc-formula has rewritten the formulas and
their nested NUMPAGES from a page count of 2: NUMPAGES 2, the formulas 1, 11, 1, 1. Word's PDF of the same document
runs to 3 pages. So the rule is read from Word's PDFs. And because the fidelity corpora are re-saves, their headers and
footers still hold stored results that Word's PDFs do not print, so the corpus gate sees this rule.

**docx4j: one rule for every part.**

- `AbstractFldSimpleWriter.CachedElseEvaluatedHandler` (`AbstractFldSimpleWriter.java:159`) prints the stored result where
  there is one and the field is not `w:dirty`, and evaluates only where nothing is stored. It covers `=`, IF, TITLE,
  SECTION and the other CR-067 fields.
- `DocPropertyHandler` (line 381) does the same under `docx4j.convert.out.fields.docPropertyCachedResult` (default
  true). A missing property gets the stored result and a warning.
- Neither looks at the part, and the PDF and HTML writers share both.
- docx4j's header and footer exceptions are these:
  - STYLEREF becomes an `fo:retrieve-marker` (`FldSimpleWriter.java:83`, 17.2.0);
  - LISTNUM and AUTONUM keep their stored result (CR-067 D27);
  - PAGE, NUMPAGES and SECTIONPAGES are FO page numbers in every part.
- `FieldsCombiner` drops a resultless IF in every part (17.1.0), and it flattens a nested field to its stored result
  (CR-067 D17).

## 3. Framed page numbers

Word's Insert Page Number writes this frame on the PAGE paragraph:

```xml
<w:framePr w:wrap="none" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right" w:y="1"/>
```

The header's or footer's text paragraph follows it.

**Word's rule** (gold-w22, nine framed variants and a control; Letter, a 57.6pt bottom margin, a 36pt footer, exact 14pt
body lines): a frame anchored to the text takes no line of its own.

- **Placement:** the number is set on the next paragraph's line (y 756.2, the footer's only line), at the frame's x:
  - `xAlign="right"` at 534.2, so its right edge is on the margin;
  - `center` at 303.0;
  - `hAnchor="page" w:x="10599"` at 530.1;
  - `left` at 72.
- **Wrap and wrappers:** `wrap="around"` and `"none"` give the same result, and so does the frame inside a docPartObj
  `w:sdt` ("Page Numbers (Bottom of Page)").
- **In a header:** the number goes on the header's first line.
- **Effect on the body:** the footer is one line, so 47 body lines fit a page.
- **Two lines of text after the frame:** the number shares the first one. The lines break as docx4j breaks them, so
  whether `wrap="around"` narrows them beside the frame is not shown.
- **`none`/`left`:** the number and the text overprint at x 72.
- **The frame alone,** with no paragraph after it: the number sits at y 769.9, a line below where a footer line sits.
  The footer's extent does not count it, so the body keeps 47 lines.

**docx4j** writes every framed variant as a plain block.

- `WordLayoutFixups.positionFrames` sends a text-anchored frame to `floatFrame`. That method leaves in the flow a frame
  with no `w:w`, a frame with `wrap="none"`, and any frame in a header or footer, because FOP lays out no side float in a
  static content.
- The number gets a line of its own at x 72, a line above the text (742.2 and 756.0).
- The footer is a line taller and the body a line shorter (46 lines, the last at 715.8 against Word's 730.0).
- In the header variant the text is 15.7pt lower.

## 4. The fields

### 4.1 Evaluated when docx4j writes the FO

These fields' values do not depend on the page:

- DOCPROPERTY, TITLE and the other document-information fields;
- SECTION (`FieldContext` already knows the section);
- a formula or IF over constants, bookmarks or such fields.

In a header or footer docx4j can evaluate them when it writes the FO, through CR-067's evaluators, as Word does. Its
current rule stays in the body.

### 4.2 Depending on the page count or the page

- **Over NUMPAGES alone** (`{ = { NUMPAGES } - Skip }`, `{ IF { NUMPAGES } > 1 ... }`): one value per document.
  SECTIONPAGES gives one value per section. docx4j can know either only after a layout.
- **Over PAGE** (`{ = { PAGE } + 10 }`, `{ IF { PAGE } = { NUMPAGES } ... }`): one value per page. docx4j writes a
  header or footer once per section, as static content, and FO 1.1 has no arithmetic on `fo:page-number`. Of the IF
  forms, three conditions map onto FO's `page-position` masters:
  - PAGE = 1: `first`;
  - PAGE = NUMPAGES: `last`;
  - PAGE > 1: `rest`.

  docx4j already uses `first` for `w:titlePg`.

### 4.3 Number formats per field

An `fo:page-number` takes its format from its `fo:page-sequence`, so docx4j writes one format per section:
`PageNumberInformation.getPageFormat()`. That is the section's `w:pgNumType/@w:fmt`, unless a PAGE field's `\*` switch
names a number format, and then the last PAGE collected wins. In gold-w22's footer-field-calc-pgnumtype the section is
upperRoman from 4, and one `PAGE \* Arabic` turned the plain PAGE's IV into 4. FO 1.1 has no format on the page number
itself, and the XSLT 1.0 format tokens have no Ordinal or CardText.

## 5. Approach

**Frames (PDF via FO).**
- **Which frames:** in a header's or footer's static content, a frame anchored to the text that is followed by a
  paragraph. Anchored to the text means `w:vAnchor="text"`, or no `w:vAnchor`, which positionFrame already reads as
  text. A drop cap is excluded.
- **The container:** the frame's paragraph or paragraphs go into a zero-height `fo:block-container` (`height="0pt"`,
  `overflow="visible"`), the wrapper positionFrame already uses, at the frame's place.
- **Its x:** from `w:xAlign` or `w:x` against `w:hAnchor`. `margin` means the region's measure; `page` means the page's
  edge, measured from the region's start.
- **Its y:** `w:y` is a drop.
- **What follows from that:**
  - the next paragraph starts at the same top, so the number sits on its first line;
  - the region's extent does not count the frame. That holds whether the fork's renderer measures the extent or
    docx4j's header and footer pre-pass does (`LayoutMasterSetBuilder`, `FOPAreaTreeHelper.calculateHFExtents`).
- **Baselines** agree where the two lines' first-line ascents do, as in Word's own form (one style for both). Phase 1
  measures the other case.
- **The frame alone** goes a line below the region's last line, outside its extent, as measured.
- **Where:** a branch in `positionFrames`, before `floatFrame`.

**Fields evaluated when docx4j writes the FO (PDF and HTML).**
- **Which fields:** in a `HeaderPart` or `FooterPart`, the CACHED_ELSE_EVALUATED fields and DOCPROPERTY are evaluated
  instead of printed as stored, where §4.1 says they can be.
- **Errors:** an unknown property prints Word's error text (D3).
- **Nested fields:** `FieldsCombiner` flattens a nested field to its stored result. In a header or footer the outer
  field needs its nested fields evaluated too, inside out, as `FieldUpdater` does them (CR-067 D17). So the combined
  field keeps its nested instructions there.
- **What it reaches:** HTML writes each section's default header and footer once, and gets the same evaluation.
- **The pre-pass:** the header and footer pre-pass writes through the same writers, so an evaluated value that wraps,
  such as 1210's error text, is measured as it is printed.

**Layout-dependent forms and formats (§4.2, §4.3).**
- **Arithmetic and formats:** FO 1.1 has nothing for them, so both need either a first layout for the page count or the
  fork. One fork extension could serve both: a page number with its own format and an expression over the page and the
  last page, resolved where FOP resolves `fo:page-number-citation-last` (D4, D6).
- **IF over PAGE:** the three forms in §4.2 could map onto `page-position` masters, each with its branch's static
  content (D5). Phase 2's census says how often each form appears.

**Switches** (D7, decided): `docx4j.convert.out.fields.headerFooterEvaluated` (default true) for the fields; it governs
headers and footers, `docPropertyCachedResult` the body. The frames have none of their own: `frames.position` covers them.

## 6. Decisions for Jason

| # | Decision | Options | Recommendation |
|---|---|---|---|
| D1 | Which frames phase 1 sets on the next line | (a) every frame in a header or footer anchored to the text; (b) Word's page-number form only: no `w:w`, a small `w:y`, a field inside | (b) in phase 1, where gold-w22 measured it; (a) once phase 2's probes of the other shapes agree. **Decided (b), Jason 2026-12-10: "D1 as recommended"** **Decided (a), Jason 2026-12-13** ("(a) as recommended", and "CR-099 D1: let's also fix fs06"), on the round frshapes: phase 6. |
| D2 | Which fields a header or footer evaluates | (a) every field CR-067's evaluator computes, since Word evaluates every field there; (b) only those gold-w22 measured: DOCPROPERTY, TITLE, SECTION, `=`, IF | **(b). Revised 2026-12-11 on the census (§7):** headers and footers hold little beyond the measured set. DATE and TIME are already evaluated in every part; MERGEFIELD, DOCVARIABLE, SET, PAGEREF and the rest appear in one to four documents each. So (a) would add unmeasured rules (FILENAME and USERNAME differ from Word's anyway) for nothing the census shows, and the fields need no more probing. Was: (a), once phase 2's round had measured the rest. **Decided as recommended, Jason 2026-12-11: "D2 to D6 as recommended"** |
| D3 | A field that fails in a header or footer | (a) Word's error text ("Error! Unknown document property name."); (b) the stored result, CR-067 D5 | (a): it is what Word prints, and what moves 1210's lines (the error text wraps in a header cell, and the body is 21 to 23pt lower). **Confirmed 2026-12-11, with a conversion-report warning naming the property,** so a caller can find it, as CR-089's reports do. The census finds the case in 1210 alone among the corpora. **Decided as recommended, Jason 2026-12-11: "D2 to D6 as recommended"** |
| D4 | Formulas over NUMPAGES, SECTIONPAGES or PAGE | (a) a fork extension: a page expression resolved at layout; (b) a first layout for the page count (covers NUMPAGES only, at a second render's cost); (c) leave them stored | **Revised 2026-12-11 on the census:** over PAGE, (c): none in the corpora or ndb, so no fork extension. Over NUMPAGES alone, 9405 is the only document (`= { NUMPAGES } - Ignore`, three footers): (b) through the two-pass render docx4j already has, with no new pass and no fork. Since 76235a13c the first pass counts the pages in the conversion's own fonts, and the second prints them through placeholders, each in its field's format. In phase 3 if it fits the placeholder lookup, else (c), a known limit. Was: decide on the census. **Decided as recommended, Jason 2026-12-11: "D2 to D6 as recommended"** |
| D5 | IF over PAGE | (a) `page-position` masters for PAGE = 1, PAGE = NUMPAGES and PAGE > 1; (c) leave them stored | **(c), a known limit. Revised 2026-12-11:** the census finds one document, 14067, whose last page alone prints an address block. `page-position` masters would multiply the masters and their extents for that one. Was: (a) if more than a handful. **Decided as recommended, Jason 2026-12-11: "D2 to D6 as recommended"** |
| D6 | Number formats per field | (a) the fork extension of D4 (a), a format on the page number itself; (b) docx4j alone: the sequence keeps the section's format unless every PAGE in its headers and footers names the same switch; (c) leave as is | **(c), a known limit. Revised 2026-12-11:** 29 of the 31 documents whose PAGE names a format name their section's own (`\* Arabic` in a decimal section). In the two that don't (14067, 373), (b) would trade one wrong number for another, and a sequence's format also numbers the PAGEREFs into it (373 has 24). Was: (b) now, (a) with D4 (a). **Decided as recommended, Jason 2026-12-11: "D2 to D6 as recommended"** |
| D7 | Switches | (a) a property per rule, default on: `docx4j.convert.out.fo.frames.headerFooterOnLine` and `docx4j.convert.out.fields.headerFooterEvaluated`; (b) none; (c) revised: one property, `docx4j.convert.out.fields.headerFooterEvaluated` (default true), for the fields only | (c). The frames are a layout fix that changes no text, and `docx4j.convert.out.fo.frames.position=false` already turns them off with the rest of frame handling (`positionFrames` returns at once). The fields change the printed text, a user may rely on a stored result their document's properties don't hold, and `docPropertyCachedResult` (default true) needs a stated precedence in headers and footers. **Decided (c), Jason 2026-12-10: "D7 as revised"** |

D1, later (2026-12-13, tier-2 item 3; Jason: "work on the tier 2 issues in the order suggested"): the round tier2's
t2f03 measured a footer frame of text (`w:wrap="around" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right"`, no page
number) on the next paragraph's line, as the page-number form is, in Word for Windows and for Mac. The rule no longer
asks for a page number inside the frame; its other conditions stand (one paragraph, no `w:w`, a `w:y` of at most a
point, not in a cell, a block after it). `docx4j-export-fo/docs/word-layout-rules.md` 9.5 (s95align).

## 7. Phases

0. **Word's rule: done** 2026-12-10, gold-w22 (§2, §3). The probes are in docx4j-layout-fidelity's `Corpus.java` and
   `Doc.java`, not yet committed.
1. **Framed page numbers: done** 2026-12-11. PDF via FO, per D1.
   - **The rule:** `WordLayoutFixups.pageNumberFrameOnNextLine`. In a header or footer, Word's page-number frame goes
     into an absolutely positioned container, inside a zero-height wrapper at the start of the next block.
     - A margin-anchored frame's container takes no width of its own, so FOP gives it the region's width, page by page.
     - A page-anchored frame's container takes the margins of the page master its page-sequence uses.
     - With no block after it, the wrapper takes the frame's place.
   - **Tests:** `PageNumberFrameFoTest`, 8 tests, both conversion routes, in gold-w22's shapes. export-fo-tests 1290, no
     failures.
   - **Gate x664** on r7910 (fs29: fs26, docx4j 7cc1faefb, with only `WordLayoutFixups.class` replaced; fork r131 = .4
     at f3b9c1f3a), against x661:
     - **Corpora:** +51 lines in 5 documents, none down: 1214 +22 (27 pages to Word's 25, page parity 0.07 to 0.96),
       3236 +17, 6195 +7, 8518 +4, 4055 +1. The probes corpus (366): no differences. Events equal.
     - **ndb re-saves:** +127 in 6 documents (5c1db01eb9 +68, 3faf9e000d +24, e11fc429b2 +14 to 1.0000, 12d245d664,
       e3d87c5d40 +8, 3a0f2e4a57 +5). **Originals:** +119 in 5.
     - **One loss: 689072d58f, −20** in both sets. Its footer and page geometry are now Word's: the number at 743.8
       against Word's 744.1, where x661 had 730.4, and its pages match Word line for line through page 26. On page 27
       a deleted paragraph mark leaves 27.6pt where Word leaves 37.7pt, which x661's body, 2.87pt short, had cancelled.
       That predates this change and is unchanged by it; recorded in the register.
     - **gold-w22's frame probes:** all nine at Word's lines, the number within 0.2pt of Word's. The control and
       gold-w23's header probes are unchanged.
   - **Two earlier tries:**
     - x662 placed the number in the zero-height container's own flow. Same layout, but FOP reported the overflow on
       every page it was drawn on (bcov +63).
     - x663 gave the absolute container the first section's margins: 1214's later sections, with other margins, set
       the number 7.8pt off (+8 against +22).
2. **Census and a second round.**
   - **The census:** over the three corpora and ndb's originals, the frames in headers and footers (their shapes) and
     the fields there (kinds, nesting over PAGE and NUMPAGES, and where the stored result differs from Word's text).
     **Done 2026-12-11** (Jason: "CR-099 please confirm your recommendations for decisions D2 to D6 in light of what
     we've learnt"; on r7910, the corpora's re-saves and ndb's originals, header and footer parts only):
     - **Frames:** Word's page-number form, phase 1's: 30 corpus documents, 27 ndb. Other shapes: a page-number frame
       with `w:w` in 3 corpus documents; text frames in 3 corpus and 14 ndb documents.
     - **Page numbers:** PAGE, NUMPAGES or SECTIONPAGES in 193 corpus documents and 208 ndb.
     - **Document-information fields** (DOCPROPERTY, TITLE and their kind): in 12 corpus and 17 ndb documents. The
       stored result is the package's value in 10 and 11 of them. DOCPROPERTY names a property the package lacks in
       1210 alone (six fields); ndb's three such readings are a built-in name (LastSavedTime) and a switch before the
       name, not missing properties. A stored result that differs from the property: 1 corpus document and 3 ndb
       (some by the date's format alone).
     - **Formulas and IFs:** `=` or IF over constants in 470 (`= /2`) and 2 ndb documents. Over NUMPAGES: 9405 alone.
       Over PAGE: none. IF over PAGE: 14067 alone (`IF { PAGE } = { NUMPAGES }`, an address block on the last page).
     - **Other fields:** SECTION none. DATE and TIME (11 and 8 documents) are already evaluated in every part.
       MERGEFIELD in 4, and DOCVARIABLE, SET, PAGEREF, HYPERLINK and INCLUDEPICTURE in one each.
     - **Number switches on PAGE:** 31 documents. 29 name their section's own format; 14067 (`\* Arabic` on one
       footer's PAGE, plain PAGE in two more, an upperRoman section) and 373 (`\* roman` and `\* Arabic` in two
       footers, no `w:pgNumType`, 24 PAGEREFs) don't.
     - **What it leaves the round:** under the revised D2 the fields need no more probing, and under D5 (c) FOP's
       `last` isn't needed. Only the frame shapes would remain (D1 (a)), in 6 corpus and 14 ndb documents.
   - **The round: dropped** with D2 to D6 (Jason 2026-12-11: "D2 to D6 as recommended; do phase 3"). The other frame
     shapes stay as they are (D1 (b)).
   - **The bridge round:**
     - frame shapes gold-w22 did not cover: a `w:w`, a large `w:y`, a frame of text, a frame whose font differs from
       the next paragraph's, `wrap="around"` beside long text, and margin- and page-anchored frames in a footer;
     - the remaining fields in a header and a footer;
     - the same fields in the body as the control, a formula over PAGE among them;
     - FOP's `last` master, tried on a probe.
3. **Fields evaluated when docx4j writes the FO in headers and footers,** PDF and HTML, per D2 and D3. Tests come from
   gold-w22's docprop and calc probes, and the gate as phase 1's. **Done 2026-12-11** (Jason: "D2 to D6 as recommended; do
   phase 3").
   - **The writer** (`AbstractFldSimpleWriter`): in a `HeaderPart` or `FooterPart` (the conversion's current part), a
     DOCPROPERTY, TITLE, SECTION, `=` or IF is evaluated rather than written as stored, unless it is locked
     (`headerFooterEvaluates`). A property the package lacks writes what Word writes (`FieldEvaluators.evaluateOrAbsent`,
     now public): an unknown DOCPROPERTY's "Error! Unknown document property name.", reported as
     `render.field.unknown_property` (nothing left out), and an empty TITLE.
   - **Kept as stored** (`storedInHeaderFooter`), found by the gates: a DOCPROPERTY of a statistic Word computes itself
     (`Pages`, `Words`, `Characters`, `CharactersWithSpaces`, `Lines`, `Paragraphs`, `TotalEditingTime`; real-c2 13459's
     footer printed "of 1" from app.xml where Word prints "of 30", x677); and of a date property (its value as stored is
     ISO 8601), which Word writes in the machine's locale and time zone, with or without a picture, where the evaluator
     gives it raw or applies a picture wrongly (ndb 1ba087fe62's LastSavedTime, 5fbd8a7228's StartDate, x677, x678).
   - **The combiner** (`FieldsCombiner.combineHeadersAndFooters`, before the package-wide pass): a header's or footer's
     nested DOCPROPERTY, TITLE, `=` or IF folds into its outer field evaluated, not as stored. An outer field over PAGE,
     NUMPAGES, SECTIONPAGES (or another field docx4j can't evaluate before layout), over a kept-stored DOCPROPERTY, or
     with its own `w:fldLock` is locked, so that the writer keeps its stored result (D4, D5). Word stores a nested
     result as `w:instrText`, so a nested field's stored text isn't to hand there: 5fbd8a7228's IF over
     `DOCPROPERTY RegisteredDate` printed the raw date until the outer was locked (x679).
   - **Switch** (D7): `docx4j.convert.out.fields.headerFooterEvaluated`, default true; documented in
     docx4j-samples-resources' docx4j.properties.
   - **Tests:** `HeaderFooterFieldsTest` (export-fo-tests, 8, both routes): gold-w22's docprop shapes evaluated, a nested
     DOCPROPERTY inside a formula, the unknown property's text and its report, SECTION, fields over PAGE, NUMPAGES and
     a date kept stored, a live statistic kept stored, the switch.
   - **Gates on r7910, each against x676 (fs46 on r131):**
     - x677 (fs47, the rule alone): 1210 +22, ndb 1944b72130 +5, af2ea13761 +84; down 13459 -28, ndb 5fbd8a7228 -115,
       1ba087fe62 -4, b27a2ff1ad -6 (statistics and dates).
     - x678 (fs48, statistics and dates as evaluated kept stored): 13459, 1ba087fe62, b27a2ff1ad back; 5fbd8a7228 -115.
     - x679 (fs49, dates by the property's raw value): 5fbd8a7228 still -115 (the nested date through its IF).
     - **x680 (fs50, as committed):** the corpora: 1210 +22 (159 to 181 of 189, line parity 0.84 to 0.96), nothing else;
       the probes unchanged; ndb's re-saves and originals alike up in 3 (1944b72130 +5 to 1.0000, 5fbd8a7228 +5,
       af2ea13761 +84), none down; events equal.
   - **gold-w22's probes** rendered with fs50: footer-field-docprop now Word's line for line ("Title: Probe Title; TITLE:
     Probe Title", "Company: Probe Company; custom: LIVE", "Missing: Error! Unknown document property name.", within
     0.2pt); the calc probes as before, their fields over PAGE and NUMPAGES stored (D4, D5).
   - **Not done** (D4): 9405's `= { NUMPAGES } - Ignore` keeps its stored result, a known limit. Its stored total is
     right unless the page count changed after Word last updated it.
4. **Layout-dependent forms and formats,** per D4 to D6. **Closed 2026-12-11 as known limits** by D4 to D6: no formula
   over PAGE in the corpora or ndb; IF over PAGE in 14067 alone; per-field formats in 14067 and 373. 9405's formula over
   NUMPAGES goes with phase 3 if it fits the two-pass placeholders. A fork extension is a fork CR, on Jason's word, filed through
   the fork session.
5. **A note to the ports.** Their text models print a header's stored result. The rule tells them Word's displayed value
   differs there. No port work is expected. **Sent 2026-12-11** (Jason: "send the ports their note (phase 5)") to
   docx4j-core-ts and docx4j-python. Each got:
   - Word's rule (§2, gold-w22 on the bridge share);
   - what docx4j's PDF and HTML output now do, and what they keep stored;
   - that docx4j's model and text extraction are unchanged: stored by default, and `fields: update` (REQ-506) as before;
   - the vectors: `HeaderFooterFieldsTest` and gold-w22's footer-field probes.
   **Both acknowledged 2026-12-11, no port work.**
   - **core-ts:** no PDF or HTML output; `fields: 'update'` not yet built (it will follow docx4j's model); no header access
     in its Word shim. Noted for the day it gains one: whether Office JS's `Paragraph.text` on a header gives the stored
     result or Word's display, a bridge round then.
   - **docx4j-python:** no PDF or HTML output; its model and `fields: update` unchanged, consistent with its CR-034.
   - **docx4j-python's open point, on docx4j's side, not measured:** the word-text profile (REQ-1002,
     `TextOptions.WORD_TEXT`) includes headers and footers with `fields: cached`. If Word's Save As plain text writes a
     header's fields as Word displays them, the profile differs from Word on gold-w22's cases: a stale DOCPROPERTY, a
     missing property, TITLE, SECTION, `=` and IF. The behaviour model's text-save rounds (§7.11, §7.12) were of body
     fields; its "stale PAGE number" accident hints that the text save writes a header's PAGE as stored, but says nothing
     of the rest. Word's text save of gold-w22's footer-field-docprop and -calc probes would settle it: a bridge round,
     Jason's word. Until then the profile stays as it is, and the Python port's `options.py` follows docx4j.

### Phase 6: D1 (a), the remaining frame shapes (2026-12-13)

Jason, 2026-12-13, on the round tier2's t2f03 having moved the rule past the page-number form: "Keep it and run the
dropped round for the remaining shapes, then decide on (a)"; and on the round's readings: (a) as recommended, and
"CR-099 D1: let's also fix fs06".

**The round frshapes** (`docx4j-layout-fidelity/tools/word_frame_shapes_probes.py`; Word 365 for Windows, Word for Mac
within 0.24pt; A4, 72pt margins, header and footer 35.4, Normal Aptos 12). Unless stated the frame is `<w:framePr
w:wrap="around" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right"/>` holding "Footer: framed text.", followed by a
plain paragraph. Baselines from the page's top; x is where the frame's text starts:

| probe | shape | Word: frame; the next paragraph | docx4j before phase 6 | after step 1 |
|---|---|---|---|---|
| fs01 | `w:w="1440"` | 792.96 and 810.00 at x 451.37 (wrapped in 72pt); 792.96 | in the flow: 767.83 at 72; 792.80 | 792.80 and 809.77 at 451.30; 792.80 |
| fs02 | `w:y="360"` | 810.96; 792.96 | in the flow: 767.83; 792.80 | 810.80; 792.80 |
| fs03 | `w:y="-360"` | 774.96; 792.96 | in the flow: 767.83; 792.80 | 774.80; 792.80 |
| fs04 | the frame's text 16pt | 796.80; 792.96 | 796.55; 792.80 | the same |
| fs05 | the frame's text 8pt | 789.12; 792.96 | 789.04; 792.80 | the same |
| fs06 | a long next paragraph | 759.10 at 422.09, beside the next paragraph's first line; its lines 759.10, 776.16, 792.96 | 775.83, over the first of two lines (775.83, 792.80) | the same: step 2 |
| fs07 | `w:vAnchor="margin" w:y="0"` | 83.30 (the margin's top); 792.96 | 83.27; 792.80 (positioned) | the same |
| fs08 | `w:vAnchor="page" w:y="16000"` | 811.44; 792.96 | 811.27; 792.80 (positioned) | the same |
| fs09 | a frame of two paragraphs | in the flow at the left: 743.02, 768.00; 792.96 | 742.86, 767.83; 792.80 (in the flow) | the same |
| fs10 | the frame alone | 817.92 | 817.77 | the same |
| fs11 | `w:hAnchor="page" w:x="8971"`, no xAlign | 792.96 at 448.73; 792.96 | 792.80 at 448.55 | the same |
| fs12 | `w:wrap="none" w:xAlign="center"` | 792.96 at 247.06; 792.96 | 792.80 at 246.94 | the same |
| hs01 | in a header | 46.58 at 417.29; 46.58; the body 83.30 | 46.67 at 417.20; 46.67 | the same |
| hs02 | in a header, `w:w="1440"` | 46.58 and 63.62 at 451.37; 46.58; the body 83.30 | in the flow: 46.67; 71.64; the body 96.60 | 46.67 and 63.64 at 451.30; 46.67; 83.27 |

**Step 1, done** (D1 (a)): `WordLayoutFixups.pageNumberFrameOnNextLine` takes a frame with a `w:w` (a box that wide
at its place across what it is aligned in, the text wrapped inside by the paragraph's own alignment, running on below
the line without adding to the region's height) and with any `w:y` (the container's offset from the next paragraph's
line). Kept: one paragraph (fs09 shows Word does not set a two-paragraph frame beside anything), not in a table cell,
a block or nothing after it. `FrameShapesPdfTest`, the 14 probes as fixtures, fs06 ignored until step 2. Not measured:
a frame with both a width and a `w:y`, a table after the frame, Word for Mac from fs07 on.

**Step 2, fs06: built in docx4j 2026-12-14, waiting on fop/CR-087's release** (Jason, 2026-12-14: go; his standing
preference since tier-2 item 5: no docx4j-side workaround for what is the line manager's). docx4j could not say it in
FO: a side float is not laid out in static content, the renderer's obstacles (`fox:wrap`, fop/CR-024) were read in the
body's flow only, and its region-wrapped shapes (fop/CR-048) move the body's edge, not the region's own lines. The
hand-off below went to the fork, which built it as fop/CR-087 (drop r142, core `dd8090d45`; capability
`static-content-wrap`, its 49th hook).

- *What Word does* (fs06): the frame is as wide as its text (101.5pt: "Footer: framed text." from x 422.09 to the
  right margin, 523.6) at the top of the next paragraph; that paragraph's first line is laid in what is left beside it
  (its last glyph ends at 415.75; 418.19 with the trailing space) and so is its second (380.80; 383.15), and the third
  is free (288.19). The frame encloses its
  paragraph's spacing (the fork's finding): its band is its line and its space after, 16.97 + 8 = 24.97pt (Normal's
  `w:after="160"`), which is why line 2 is narrowed too. So the footer is three lines (759.10, 776.16, 792.96) where
  the unnarrowed paragraph is two, and, being a footer, it grows upward.
- *What docx4j writes* (`WordLayoutFixups.pageNumberFrameOnNextLine`, where `FopCapabilities` reports
  `STATIC_CONTENT_WRAP`; `docx4j.convert.out.fo.wrapPageAnchored=false` turns it off with the body's obstacles): on
  step 1's absolutely positioned `fo:block-container` (in the zero-height holder which is the first child of the next
  paragraph's `fo:block`), `fox:wrap="square" fox:wrap-sides="both" fox:wrap-distances="<vSpace> <vSpace> <hSpace>
  <hSpace>"`, the values a body frame gets; no width where the frame states none (the renderer measures a width-less
  container from its laid-out lines); and the frame's block keeps its `space-after`, with
  `space-after.conditionality="retain"`. Marked where `w:wrap` is around, auto, tight or through; not for none (fs12:
  Word lays the text under it); not where the frame is alone (fs10: no paragraph to lay round it). Without the
  capability nothing is written and the FO is step 1's.
- *Of the 14 probes* nine are marked (fs01 to fs06, fs11, hs01, hs02): the FO docx4j writes for each is, attribute for
  attribute, the hand-marked FO the fork checked (`~/claude-scratch-archive/docx4j/frshapes-fo-for-fork/*.marked.fo`)
  plus the space after on the frame's block. fs07 to fs09 have no positioned container of this shape, fs10 is alone,
  fs12 is `w:wrap="none"`.
- *Measured on r142* (a local render, Carlito for Aptos; not the r7910 gate): fs06's footer three lines, 758.86 /
  775.83 / 792.80 (Word 759.10 / 776.16 / 792.96), the frame on the first, lines 1 and 2 ending short of the frame
  (422.94 and 395.48, the frame from 425.42), line 3 free; the other 13 probes where step 1 left them, each baseline
  within 0.25pt of Word's (the largest fs04's frame, 796.55 against 796.80). The fork, with the gate's faces and the
  same FO made by hand, measured the three lines breaking on Word's words: ends 416.31 / 381.07 / 288.29 against Word's
  418.19 / 383.15 / 288.19 (as the fork reports them).
- *Check*: `FrameShapesPdfTest.besideALongNextParagraph`, which runs where the renderer has the capability
  (`Assume`): the frame and the first line at 759.10, the second at 776.16, the third at 792.96, within 0.35pt. On the
  released 2.12-docx4j.3 it is skipped; it passes with r142's core jar (and r141's events and util) in place of the
  released three on the module's test classpath. `PageNumberFrameFoTest.aWrappingFrameIsMarkedForTheRenderer` reads
  the FO with the capability switched on and off (`CapabilitySwitches.staticContentWrap`).
- *Not measured in step 2* (step 3's round frshapes2 then measured the first four): the frame paragraph's **space
  before**; `w:hSpace` and `w:vSpace` on a header's or footer's frame; `w:wrap="notBeside"` and an absent `w:wrap`
  there; fs06's shape in a header. Still not measured: Word's own gap between a narrowed
  line and the frame (fs06's first line ends 6.3pt short of it, 3.9 with its trailing space, which the next word's width explains); a frame with a width, or a `w:y`, beside a paragraph of more
  than one line; a table after the frame; Word for Mac from fs07 on. Corpus documents: a page-number frame with
  `w:wrap="around"` beside footer text of more than one line now narrows that text on such a renderer.

**Step 3, the gate and the round frshapes2** (2026-12-14; Jason: go).

*The gate* (x758/x759, fs87 on r142, against x756/x757): probes unchanged, events equal, three corpus documents moved,
each with a page-number frame in its footers and a Footer paragraph after it. Rendered here with the gate's faces
(`~/fidelity-fonts/vm-common`) on r142, on r141 (no capability) and on 2.12-docx4j.3: the three draw the same text at
the same places on all three renderers, so the marking of step 2 moves none of them; what moved them is step 1, which
places a frame with a `w:y` of more than a twip (and applies the `w:y`).

| document | frame | before phase 6 | now | Word |
|---|---|---|---|---|
| 4055 | `hAnchor="page" w:x="16282" w:y="105"` | in the flow, the number at 568.89, x 820.0 | 584.49, x 814.1 | 584.64, x 814.3 |
| 8132 | `hAnchor="page" w:x="10599" w:y="48"` | in the flow at the left, 812.83, x 70.9, the footer a line taller | 825.36, x 530.0 | 825.60, x 530.1 |
| 1214 | `xAlign="center" w:y="1"` | 807.10 (the `w:y` not applied) | 807.15, then 805.65 with the border counted (below) | 805.66 |

- 4055 improved (0.9891 to 1.0000) and stays.
- 8132 dropped (0.9801 to 0.9772) though its footer is now Word's: the body is 0.9pt taller, as Word's is (its last
  line on page 5 at 804.00, Word 804.24, before 803.13), and with that a two-line paragraph ("6. ...") fits at the foot
  of page 7 where Word, whose lines on that page are 20pt lower than docx4j's for other reasons, carries it over.
  Page 1 has two lines more than Word's before and after. Not the frame's; nothing changed for it.
- 1214 dropped (0.9675 to 0.9477) with no line of its body moving: the page number went from 1.44 to 1.49pt below
  Word's on all 25 pages, the `w:y="1"` now applied. The 1.5pt is the next paragraph's top border (Footer style: 0.5pt
  dashed, 1pt from the text): **Word measures the frame from the next paragraph's top, which is its top border's**,
  the line being below the border and its space; docx4j measured from the line. Fixed: the container's top is less the
  anchor paragraph's top border and padding (`topBorderAndPadding(borderOwner(anchor))`, as a text-relative box is
  measured). The number is at 805.65 (805.70 on page 1), Word 805.66; nothing else on its pages moves, nor on 8132's
  or 4055's.

*Round frshapes2* (`docx4j-layout-fidelity/tools/word_frame_shapes2_probes.py`, `frshapes2.tsv`; Word 365 for Windows,
2026-12-14): fs06's shape with one change. Baselines; docx4j on r142 with the gate's faces (a local render, not the
gate):

| probe | change | Word | docx4j before step 3 | now |
|---|---|---|---|---|
| fb01 | the frame's paragraph `w:before="240"`, long next | frame 771.12; lines 759.10 / 776.16 / 792.96 | frame 758.86 | 770.86; 758.86 / 775.83 / 792.80 |
| fb02 | the same, short next | frame 804.96; 792.96 | frame 792.80 | 804.80; 792.80 |
| fh01 | `w:hSpace="360"` | 759.10 / 776.16 / 792.96, line 1 ending 393.49 | 758.86 / 775.83 / 792.80, 393.84 | the same |
| fv01 | `w:vSpace="360"`, long next | as fs06 | as fs06 | the same |
| fv02 | `w:vSpace="360"`, short next | 792.96, 792.96 | 792.80, 792.80 | the same |
| fn01 | `w:wrap="notBeside"` | frame 751.18 at the right; the paragraph's full-width lines 776.16 / 792.96 | frame over line 1 of two, 775.83 | 750.86; 775.83 / 792.80 |
| fn02 | no `w:wrap` | as fs06 | not marked: two lines, 775.83 / 792.80 | 758.86 / 775.83 / 792.80 |
| hs03 | fs06 in a header | 46.58 / 63.62 / 80.66, the body 105.62 | 46.67 / 63.64 / 80.60, 105.57 | the same |
| hs04 | hs03 with `w:hSpace="360"` | the same baselines, line 2 ending 384.16 | 46.67 / 63.64 / 80.60 | the same |

- **The frame's space before** is inside the frame: its text is that far below the frame's top, and the next
  paragraph's lines are where they were (fb01, fb02). docx4j keeps `space-before` on the frame's block, retained, on
  any renderer (it had dropped it).
- **No `w:wrap` is around** (fn02): marked.
- **`w:wrap="notBeside"`** (fn01): the frame is a band of its own above the next paragraph, its line and its space
  after (25.0pt), at its `w:xAlign`; the paragraph runs its full width below. docx4j leaves the frame's paragraph in the
  flow with its spacing and gives it the frame's alignment, which needs nothing of the renderer. With a width, or
  against the page, it goes to the frame handling of the body (`inFlowFrame`), as before phase 6.
- `w:hSpace`, `w:vSpace` and the header (fh01, fv01, fv02, hs03, hs04) were right as step 2 wrote them.
- The round frshapes (14) on r142 with the gate's faces: each baseline within 0.33pt of Word's (the largest fs06's
  second line), fs06 breaking on Word's words (ends 416.31 / 381.07 / 288.29; Word 415.75 / 380.80 / 288.19).
- `FrameShapesPdfTest`: the nine as fixtures (fb02, fv02 and fn01 on any renderer; the other six where the renderer
  has static-content-wrap). `PageNumberFrameFoTest`: the space before, no `w:wrap`, notBeside, the top border.
- *Not measured*: a `w:y` on a notBeside frame; notBeside with a width or against the page in a header or footer; the
  next paragraph's own space before (whether the frame is measured from above it); a border on the frame's own
  paragraph apart from the next one's (1214's has both, of the one style); the anchor's left or right border; Word for
  Mac for the whole of frshapes2.

## 8. Risks

- **The zero-height container in static content.** FOP may report the overflow, and the extent measure must not count
  the frame. Phase 1's tests check both.
- **Baselines.** Where the frame's line and the next paragraph's differ in ascent, the number may sit off the text's
  baseline. Phase 2's probe measures it.
- **Evaluating changes output.** A user's document whose header stores a stale value will print the live one, as Word
  does. That is intended, and the D7 switch restores the old output. Where docx4j's evaluator and Word's differ (date
  pictures, property types), the gate shows it.
- **Page-position masters multiply the masters** (first, last, odd and even together). Each needs its extent from the
  pre-pass, and a one-page document is both first and last. FOP's support for `last` has its own limits.
- **The corpus gate's basis.** It is Word's re-saves, whose headers and footers keep stored results that Word's PDFs do
  not print (§2). The movers there are real, but the size of the effect on originals is read from ndb.
