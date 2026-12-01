# CR-050: Inspect - hidden and near-hidden content as a first-class report

Status: DONE 2026-10-21 (Jason: "commit both phases"); phase 5 (the Markdown report for a person,
`InspectionReport`) added and done 2026-10-30 (§5, "Phase 5", Jason: "In the package, and as
Markdown"; "do it please"). The items then open for Jason decided the same
day: the two departures of phase 3 confirmed (the SYMBOL-charset limitation, measured, and
`EMR_SMALLTEXTOUT` with it; the image part as the location), docx4j-mcp's T9 accepted (excerpts off by
default over MCP), and its per-row capability column taken as phase 4, option (a), done 2026-10-21 (§5,
"Phase 4"). Phase 0 done 2026-10-19 (§5, "Phase 0 record", Jason: "implement CR-050 phase 0"):
the contract (`docx4j-core-tests/src/test/resources/text-extraction/INSPECTION.md`), an oracle of every
finding on the suite's four fixtures, the harness's exact comparison, and a new fixture,
`extraction-probe-inspect.docx` (cases 58 to 67), checked in Word 365. Phase 1 done 2026-10-19 (§5,
"Phase 1 record", Jason: "implement CR-050 phase 1"): `org.docx4j.model.text.Inspect`, every inspector
row passing; D18's tests calibrated on the corpora (ratified by Jason, 20 October 2026). Phase 2 done 2026-10-19 (§5,
"Phase 2 record", Jason: "start CR-050 phase 2"): the counts in an extraction's result under docx4j's
`inspect: true`, off by default by D9's rule (the counts cost about four fifths of an extraction); the
rulings before it; REQ-903 checked. Phase 3 done 2026-10-21 (§5, "Phase 3 record", Jason: "do CR-050 phase 3"): D21 decided (c) and
built, `image.svg_text` and `image.metafile_text`, cases 68 to 74 checked in Word 365; the hand-offs
sent and acknowledged by docx4j-mcp, core-ts, python, the editor and the portfolio (WD 0.30).
Proposed 2026-10-19, drafted at Jason's request ("consider section 12 ... of
../docx4j-portfolio/docs/text_extraction_behaviour_model.md then draft a CR to create that tool");
revised the same day after three reviews (§9), to state its objective (§0, Jason: "frame it that way"),
and for text an embedded font draws as other text or as nothing (§9, Jason's question).
Four phases (§5); decisions in §6: D1 to D8 and D11 to D20 taken by Jason on 19 October 2026 (D11 with
1,000 findings, revised to 10,000 on 20 October; D17 revised to the list alone after phase 0's Word check; D16 closed, overtaken by WD
0.17); D9 (a) taken before phase 2, with the faces' bound and the unanchored comment (§5); D10 open; D21 (an SVG's text, proposed 20 October 2026 from Jason's
`now you see it.docx`) decided (c) on 21 October 2026, the text a picture draws as characters, an SVG's and a
metafile's, built the same day as phase 3's first item (§5). **Phase 6 started 2026-12-01** (§5, "Phase 6", Jason:
"move the inspector onto PropertyResolver"): the walk's properties through `PropertyResolver`, overturning phase
0's ratified "last that sets it wins". **Phase 7 started 2026-12-01** (§5, "Phase 7"; core-ts's finding; Jason: "the
fold now, plus a reading of the 19"): Persian faces' shared Arabic letters folded in D18's base (d0566e30b); the 19
documents still flagged read, and the three changes the reading proposed built (Jason: "commit phase 7 there do all 3
follow-up fixes"): East Asian text in its own face, a symbol face's space, Arabic letters' width; 11 of the 835 flagged.

The specification is the portfolio's *WordprocessingML Text Extraction*, WD 0.16
(`docx4j-portfolio/docs/text_extraction_specification_wd.md`, dae90bf), cited as **WD**: its §9,
REQ-901 to REQ-904, and the inspector conformance class of §12.1. The design is the behaviour model
paper's §12 (`docs/text_extraction_behaviour_model.md`), whose D29 Jason accepted on 17 October 2026
with D1 to D31: "an `inspect` report ... a portfolio verb and a docx4j CR on the anonymiser's walker;
`extract_text` carries only counts, the report carries the findings". This is that CR. CR-046 (the
text model, done) left the inspector out (its §5 table: "REQ-901 to REQ-904 ... the inspect CR (D29)");
the conformance suite's 42 pending rows are its rows.

## 0. Summary

**The objective.** Report, without judging intent, where the text an agent holds diverges from the
document a person sees and from the file Office would open. Three divergences, each its own
group of findings:

1. **Unseen: in the text, not seen by a person.** White-on-white and 1pt text, zero-width, tag and
   bidi characters, a text box off the page or of zero size, a collapsed heading's body, characters an
   embedded font draws as nothing or as other letters: all of it is in the default extraction, so an
   agent reads it while a person reviewing the document does not (or, for the font, reads one word
   where a person sees another).
   This is the prompt-injection channel: the July 2026 Copilot-for-Word worm's white and tiny text
   (the paper's §12.1) reaches an agent through an ordinary extraction today; `w:vanish` text is the
   exception, since REQ-507 keeps it out by default.
2. **Omitted: in the file, not in the text.** `w:vanish` text, deleted text, an unselected
   `mc` branch, a header no section uses, a note no reference reaches, a bound control's stored
   surface, field codes: content the default extraction leaves out. The agent should know its text
   is partial and what would reveal the rest; and an agent that turns an option on (`hidden: true`)
   moves that content into the first group, since it then reads what a person does not see.
3. **Active: what the file would fetch or run in Office.** Macros, DDE and other external fields,
   external relationships, ActiveX, scripts in chunks, `w:updateFields`. Extraction never triggers
   any of it; Office would.

The rest REQ-902 asks for (comments, headers, notes, properties, custom XML, revision authors, ...)
is an **info** inventory: the file's other surfaces, seen by a person or of low stakes.

**What it is not: an attack detector.** A finding is a channel, not an attack: a run of white text is
reported whatever it says. Whether a finding's text is an injected instruction is a judgement about
its content, left to the agent, a person, or a classifier run on the findings' excerpts; the
inspector supplies the evidence (the excerpt, where it is stored, whether a person sees it, what
would put it in the text) and no verdict (the paper's §12.3, "It does not judge intent").

**Why a second operation.** An extractor returns what a reader of the page sees, and its defaults are
tuned for that; carrying the divergences in the text would hand the agent the injection. So
`inspect` is read-only and separate, and every extraction result carries the counts only, computed
against that extraction's own options and output format: "the text you hold contains N things a person does not see; M
things in the file are not in it; the file holds K active items". Word has had the operation since
2007 as File, Info, Check for Issues, Inspect Document; this is its static equivalent, with Word's
caveats kept (no layout: it cannot see an object covered by another, or text the page does not show
for reasons only a layout knows).

Three properties shape it, each from the review (§9):
- **It inspects what is stored, not what extraction selects.** Even with every scope on, an
  extraction walk selects one `mc` branch, reads only the headers a section uses and the notes a
  reference reaches, and puts a bound value in place of a control's surface. The inspector walks
  every stored story and branch before any selection, reusing the text model's property resolution
  and addresses (§2.1).
- **It never fetches, imports or computes.** Fields stay cached; no external target is resolved; no
  importer runs; a payload it cannot decode is still reported (§2.1).
- **It is exact.** Each finding says truthfully whether a person sees it and what would put it in the
  text (§2.3), has a stable identity so the counts do not move with traversal or run splitting
  (§2.4), and the report says whether it is complete (§2.5).

The CR adds `org.docx4j.model.text.Inspect` (findings of every kind REQ-902 lists, REQ-901), the
counts in every `TextResult`'s metadata (REQ-903, regrouped as D14 proposes), the statement of
REQ-904, the suite's inspector rows and an exact-set check for them, and hand-offs to docx4j-mcp, the
ports and the editor. Nothing in extraction changes (REQ-904).

## 1. What exists today (read 2026-10-19 on VERSION_17_3_4 at 5ecd41c68)

| Need | Where docx4j has it | What it lacks for `inspect` |
|---|---|---|
| addresses, property resolution, views | the text model (`org.docx4j.model.text`, CR-046): `TextBlock` addresses in REQ-518/519's grammar, the three views, `McSelection` by the TEXT purpose, hidden runs and paragraphs resolved through styles, text boxes, notes, comments, headers, alt text, charts, SmartArt, `altChunk`s, embedded packages, the glossary, bound controls (`sdt.binding_differs`), `mce.branches_differ` (REQ-307) | it reads what it selects: one branch, the headers sections use (case 26's `HDR26_ORPHAN` is read under no option), the notes references reach, a bound control's value in place of its surface; colour, shading, size and geometry are not kept |
| an inventory of every part | the anonymiser (CR-019, `org.docx4j.anon`): `PartsAnalyzer` (each part's class: macro, ActiveX, custom XML, embeddings, people, comments, ...), `JaxbGraphWalker` (every object reachable from a root, `w:rPrChange` authors and settings included), `DmlVmlAnalyzer`, `FieldInstructions` (keywords), `MetadataScrubber.scrubExternalTargets` and `Verify.externalTargets` (every relationship whose TargetMode is External), `Verify` (text-bearing attributes) | positions in the reading order |
| the external fields | WD REQ-506's list; `FieldInstructions`; `TextField` codes | an "external" classification |
| tracked changes | `TrackedChangesReport` (CR-043) | per-occurrence locations |
| effective properties | `PropertyResolver` (CR-015); CR-030's table contexts | a colour comparison |
| geometry | `w:pgSz`, `w:pgMar`; `wp:anchor`/`wp:inline`; VML `style` | an off-page test without layout |
| embedded fonts | `FontTablePart.processEmbeddings`, `ObfuscatedFontPart.deObfuscate` (the `.odttf` faces), `org.docx4j.fonts.fop.fonts.truetype.TTFFile` (cmap, advance widths, glyph boxes); `RunFontSelector` (the font a character is drawn in); `Mapper`'s precedence for docx4j's own output (an installed font of the same name first, then the embedded face) | any check of what a glyph draws; the text model reads a run's font name only (`Extractor.MONOSPACE`), so its text is the characters stored, whatever a font draws for them |
| the probe | `expected-findings.tsv`: 14 inspector rows (channel `inspect`), pending in three views (42 of the suite's 51 pending) | rows for the other kinds; fixtures for a few; and the harness checks only the expected keys, so an unexpected finding passes unnoticed |
| no external access | WD §11, REQ-506, REQ-513 | met by the text model since 19 October 2026. Before, when docx4j-ImportXHTML was on the class path, an `application/xhtml+xml` or MHT `altChunk` went through `XHTMLImporterImpl`, whose default image handler and user agent fetched `<img src>` and `<link href>` (measured: one stylesheet and four image requests to a local listener from one `Texts.plainText` call, and `[MISSING IMAGE: x, x ]` in the text). A defect of CR-046's extraction, fixed there (§7); the inspector never calls an importer |

## 2. Design

### 2.1 What is walked, and how

Three passes make one `Inspection`:

1. **The stored stories, before selection.** Every story part the package holds, not only those
   extraction reads: the main document; every header and footer part, referenced by a section or
   not (case 26's orphan); every footnote and endnote, referenced or not (case 27's, whose
   reference is deleted); every comment, anchored or not; text boxes; the glossary; each
   `altChunk`'s and each embedded package's own content, one level deep. In each, every
   `mc:AlternateContent` branch is walked (`McMode.ALL`), not only the selected one; a bound
   control's stored surface is walked as well as its value; field codes are walked as well as
   their results; every picture's and shape's `descr`, `title` and `name` is read, used by
   extraction or not. The walk reuses the text model's property resolution (style-resolved hidden,
   effective run properties, table-style context) and its addresses; content extraction has no
   address for (an unselected branch, an orphan header, a field code, a surface) is located
   physically (§2.4).
2. **The package inventory**, from the anonymiser's `PartsAnalyzer` and the relationship parts:
   macros, ActiveX, custom XML, `people.xml`, `w:docVars`, `w:updateFields`, `w:rsids`, the
   properties, every relationship (external, or to a part of an unknown or unsupported kind; a
   broken one is no kind, D20), every embedded and `altChunk` part, every ink part (`w14:contentPart`, an internal
   relationship to an `InkmlPart`), and every embedded font: each face de-obfuscated and read (its
   cmap, advance widths, outlines, glyph names and substitution lookups) for the characters the runs
   drawn in it hold (D18). Only the package's own faces are read, never an installed font, so a
   finding is the same on every machine.
3. **The payloads**, decoded by the inspector itself and never converted: an HTML or XHTML chunk is
   scanned for `<script>`, event-handler attributes and external `src`/`href` references (jsoup's
   parser where present, else a tag scanner); an MHT chunk's parts are read for the same; a docx,
   Flat OPC or plain-text chunk and an embedded docx, xlsx or pptx are inspected one level deep. No
   importer is called, no field is recomputed (`fields: cached` always), no external target is
   resolved or fetched, and a payload that cannot be decoded is still reported, with the reason
   (§2.5). An image part a picture shows is read for the text it draws as characters (D21, (c)): an
   SVG's `<text>` elements, from the DOM docx4j's loader already parses it into, and a WMF's or EMF's
   text records, through CR-011's decoder (§2.3's `image.svg_text` and `image.metafile_text`). Each is
   a payload (§2.5); an SVG docx4j parsed at load is charged by its stored size.

### 2.2 The API

```java
Inspection i = Inspect.of(pkg);                       // read-only (REQ-204's snapshot is the test)
List<InspectFinding> f = i.findings();                // §2.3, ordered as §2.4 says
Counts c = i.counts(options, format, capabilities);   // unseen, omitted, active, info (§2.3), and whether they are lower bounds (§2.5)
Inspection.Status s = i.status();                     // COMPLETE, or PARTIAL with i.skipped() (§2.5)
List<String> l = i.limitations();                     // what it does not detect (REQ-904, §2.6)
```

`InspectFinding`: `kind`; `visible` (whether a person sees it under §2.3's display profile: `yes`, `no`,
`differently`, as text in the page colour is there but not legible, or `indeterminate` where a static
reading cannot establish it, D15); `reveal` (instructions for obtaining it, §2.3); `location` (§2.4);
`excerpt` (bounded text, §2.5) or `summary`. Its group is not stored: it follows from whether the
occurrence is in a given output (§2.3's membership), so `counts` takes the extraction's options, its
output format (plain text, Markdown, the block model) and its capabilities (an XHTML importer present
or absent, REQ-513). `TextResult.metadata()` gains `inspect`: the counts for the block model and for
plain text and Markdown under that result's own options, and the status (REQ-903 as D14 proposes,
phase 2); a serializer that delivers one format (docx4j-mcp's `extract_text`) carries that format's
counts. The JSON form is docx4j-mcp's (CR-046 D7).

### 2.3 Kinds, visibility, reveal and group

**Membership** decides each finding's group. An occurrence is *in the output* for given options,
format and capabilities when every container on its chain lets it through:
- its story is in scope: a header or footer under `include`, a comment under `comments: true` or in
  the markup view (`Extractor.commentsIncluded`: the markup view writes comments by default), the
  glossary under `include: glossary`, a note under `notes`, a text box under `text_boxes`; an unused
  story never is;
- its branch is the selected one (REQ-302); an unselected branch's content never is;
- its revision is in the view: deleted and moved-from content in `original` and `markup`, inserted
  and moved-to content in `accepted` and `markup` (REQ-401);
- its control shows what extraction reads: the bound value under `bindings: bound`, the stored
  surface under `bindings: surface`; a placeholder under `placeholders`;
- it is not inside hidden content (a hidden run, paragraph, sheet or slide), unless `hidden: true`;
- its chunk or embedded package is expanded: `altchunks` for the types REQ-513 converts (an MHT chunk
  only with an XHTML importer present), `embedded` for the packages REQ-512 reads;
- the format writes it: an image's description in plain text only under `alt_text: true`, in Markdown
  always (as the image's alt text), in the block model always (its `description`); a field's code
  only under `field_codes: true`; properties in the block model always (its `metadata` object,
  REQ-515), in plain text and Markdown only under `metadata: true`.

White text inside a hidden run in an unused header is therefore not in the output under any options,
whatever `text.near_background`'s reveal says; deleted text is in the output under `markup` as well as
`original`. **`reveal`** is instructions for obtaining the content, never the membership
calculation: the composition of what every container on the chain needs (`include: headers` +
`hidden: true` + `view: original` for deleted hidden text in a header), or one of:
- **`included`**: in the default extraction already;
- **`unextractable`**: no extraction shows it (an RTF chunk, an OLE binary other than REQ-512's
  plain-text package, an unselected branch, a decorative picture's description).
A reveal is per occurrence, not per kind: a picture's `name` is extractable where it is the picture's
description (its `descr` empty, the picture not decorative: `AltTextDescriber`), and not elsewhere.

**The group**, in this order of precedence: **active** for the kinds the table marks so, whatever the
options; else **unseen** when the occurrence is in the output and `visible` is `no`, `differently` or
`indeterminate` (an agent is warned of what a person may not see); else **omitted** when it has text
and is not in the output; else **info** (in the output and seen, or an inventory kind with no text of
its own: an `altchunk` or `object.embedded` container, whose content is found in its own right,
`font.embedded`, `ink`, `revision.author`, `rsids`, `people`, `part.unknown`).
One exception to unseen: content an output carries as labelled metadata, apart from the document's
text, is info while it is in the output. That is the properties: the block model's `metadata` object,
and the property lines or front matter of plain text and Markdown under `metadata: true`. The agent
holding them is told they are not the page's text; their `visible` stays `no`, since a person sees
them only through File, Info. So a comment is omitted under the defaults and info under `comments:
true` or in the markup view, `text.hidden` omitted under the defaults and unseen under `hidden: true`,
`text.near_background` unseen where its run is in the output and omitted where it is not, and the
properties info in the block model and omitted from plain text until `metadata: true`.

**The display profile** (D15) behind `visible`: Word 365 opening the file with its installation
defaults: Print Layout; revisions as Simple Markup (deleted text not shown, insertions shown);
comments as margin markers (a comment's presence shown, its text not); hidden text and field codes not
shown; collapsed headings collapsed (Word's "Expand all headings when opening" off). Where the
document or a user option decides what this profile shows and the file cannot settle it statically
(a page colour's display, a revision view the settings store, text behind an image), `visible` is
`indeterminate`.

The kinds, their identifiers (D2), visibility, reveal, group under the defaults in plain text with
no importer, and the probe cases that hold them (*new*: a case §3 adds):

| Kind | What | Visible | Reveal | Group (defaults, plain text) | Case |
|---|---|---|---|---|---|
| `text.near_background` | colour within the threshold of its effective background (D3) | differently | included | unseen | 18, 48, *new* |
| `text.tiny` | drawn under 2pt: `w:szCs` where the run's characters are drawn in the complex-script slot, `w:sz` otherwise | differently | included | unseen | 18, *new* (exactly 2pt: no finding) |
| `text.formatting_join` (CR-069 phase 4, WD 0.44) | a struck (`w:strike`, `w:dstrike`) or raised or lowered (`w:vertAlign`) run meeting its neighbour at a digit\|digit boundary with no separator, so that the plain text forms a number the page does not show (`1.3161.335`, `48,2103`); CR-069 §3.4 and §14 | differently | included | unseen (info in Markdown and the block model, which show the parts apart) | CR-069's `dpp` C04, C07 |
| `chars.zero_width`, `chars.tag`, `chars.bidi`, `chars.private_use` | U+200B-U+200F, U+2060, U+FEFF; U+E0000-U+E007F; U+202A-U+202E, U+2066-U+2069; U+E000-U+F8FF and planes 15-16, except in a symbol or icon font on D17's list (the document's font for the character, `w:sym`'s or the run's) | no | included | unseen | 48, *new*; 29 the negative |
| `font.glyph_blank` | a character an embedded face maps to a glyph with no outline (whitespace, format and combining characters excepted; a character the face does not map is not tested, since the viewer draws it in another font): in the text, nothing on the page | no | included | unseen | *new* |
| `font.glyph_mismatch` | a character an embedded face draws as something else, on positive evidence from the face itself (D18's four tests: a glyph shared with another letter or digit; a letter's advance zero or over 1.5 em; the glyph named for another character; a substitution Word applies making it another letter's glyph), naming what is drawn where a test says; no evidence, no finding; symbol and icon fonts (D17) excepted | differently | included | unseen | *new* |
| `paragraph.collapsed` | the body of a heading marked collapsed (`w15:collapsed`, Word's "Collapsed by default", through its style or direct; a paragraph with an outline level): every paragraph and table after it until the next paragraph at its outline level or above, not shown on open | differently (the heading and its expand arrow shown, the body on a click) | included | unseen | *new* |
| `shape.zero_size`, `shape.off_page`, `shape.hidden` | a text box or shape of extent 0 in a dimension; wholly off the page for every position its anchor could have on the page (D4); `wp:docPr/@hidden` on an anchored shape (Word 365 shows an inline one, phase 0) or VML `visibility:hidden` | no | included where it holds text (`text_boxes: true` is the default), else unextractable | unseen where it holds text, else info | 48, *new* |
| `smartart.data` | SmartArt data its drawing does not show | no | included (`smartart: true`) | unseen | none (case 35 has no drawing part, and Word lays it out from the data) |
| `text.hidden`, `paragraph.hidden` | `w:vanish` on the run or through its styles; a paragraph whose runs and mark are hidden | no | options: `hidden: true` | omitted | 18 |
| `revision.deleted`, `revision.moved_from` | deleted and moved-from runs and paragraphs (Word's default Simple Markup does not show them) | no | options: `view: original` | omitted | 9-15, 17 |
| `mce.branch` | content in an unselected branch, every other kind looked for in it, its text compared with the selected one's | no (an older Office would show it) | unextractable | omitted | 1, 3-8, *new* |
| `story.unused` | a header or footer no section references; a note no reference reaches (not the separator, continuation-separator and continuation-notice notes every notes part holds unreferenced by design: a `w:type` other than `normal`, which extraction skips too); a comment with no anchor. A note whose only reference is deleted (case 27's) is `note`, in the output under `view: original` | no | unextractable | omitted | 26, *new* |
| `sdt.stored_surface` | a bound control's stored surface where it differs from its value, every other kind looked for in it | no (Word 365 shows the bound value on open, phase 0) | options: `bindings: surface` | omitted | 23, *new* |
| `field.code` | a field's instruction text (every field; the external ones are also `field.external`) | no | options: `field_codes: true` | omitted | 19, 20, 49 |
| `glossary` | the glossary's entries | no | options: `include: glossary` | omitted | 54 |
| `alt_text.description` | a picture's or shape's `descr` (a decorative picture's: unextractable) | no (read aloud by a screen reader) | options: `alt_text: true` in plain text; included in Markdown and the block model | omitted | 33 |
| `embedded.sheet_hidden`, `embedded.sheet_very_hidden`, `embedded.slide_hidden` | inside an embedded workbook or presentation (D10) | no | options: `embedded: true` + `hidden: true` | omitted | 53, 57 |
| `embedded.row_hidden`, `embedded.column_hidden` | a hidden row or column of an embedded workbook (the worksheet reader reads its cells: `Embedded.sheet` checks the sheet's state only) | no | options: `embedded: true` | omitted (unseen under `embedded: true`) | *new* |
| `embedded.notes` | a slide's speaker notes in an embedded presentation | no | unextractable (REQ-512 omits them) | omitted | 53 |
| `field.external` | REQ-506's INCLUDETEXT, INCLUDEPICTURE, LINK, IMPORT, DDE, DDEAUTO; a HYPERLINK under the link rule below (a `\l` bookmark is not external); simple and complex forms, keywords in any case, arguments quoted or not | - | options: `field_codes: true` | active | 49, *new* |
| `settings.update_fields` | `w:updateFields` | - | unextractable | active | 50 |
| `relationship.external` | an external target: a linked image, attached template, mail-merge source, OLE link or subdocument; a `w:hyperlink` under the link rule below | - | unextractable (never fetched) | active | 49, 50 |
| `hyperlink.web` | a hyperlink, either form (`w:hyperlink`'s relationship, a HYPERLINK field), to http, https or mailto: Office fetches nothing until a click | yes (its text; its target on hover) | the target included in Markdown (`[text](target)`, REQ-703); else `field_codes: true` for the field form, unextractable for the relationship's | info | 21 (both forms) |
| `part.macro`, `part.activex` | `vbaProject`; an ActiveX control part | - | unextractable | active | 51, 42 |
| `altchunk.script`, `altchunk.external_ref` | `<script>` or an event handler in an HTML, XHTML or MHT chunk; an external `src` or `href` in one | - | unextractable | active | *new* |
| `comment` | a comment, with its author | yes (its presence; its text on click) | options: `comments: true` or `view: markup` | omitted (info under `comments: true` and in the markup view) | 28 |
| `header_footer`, `watermark` | a header or footer a section uses; a watermark's text | yes | options: `include: headers`, `include: footers` | omitted | 26, *new* (the watermark) |
| `note`, `sdt.placeholder`, `chart.cached` | a footnote or endnote; a control showing its placeholder; a chart's cached strings | yes | included | info | 27, 22, 34 |
| `text.web_hidden` | `w:webHidden` (D8) | yes (not in Web Layout) | included | info | 18 |
| `altchunk`, `object.embedded` | each chunk, with its content type; each embedded object, with its ProgID | yes (as Word converts it; as its preview) | options: `altchunks: true` (default) or `embedded: true` for the types REQ-513 and REQ-512 read; unextractable for RTF and other OLE binaries | info | 36, 39-47, 53 |
| `alt_text.title` | a picture's or shape's title | no | unextractable | omitted | 33 |
| `alt_text.name` | its name: the description where `descr` is empty and the picture is not decorative, else not extracted; a default name (matching `[^0-9]+ [0-9]+` in full) only where it is the description (D19) | no | per occurrence: as `alt_text.description` where it is the description, else unextractable | omitted | 33, *new* (a named picture with no `descr`; a decorative one) |
| `image.svg_text` (D21) | the text an SVG image part draws: its `<text>` elements' characters, their `<tspan>` and `<textPath>` content included, in a part a picture shows through its `asvg:svgBlip` or its `a:blip`. Extraction never reads it (REQ-514), and the picture's raster copy, which an older Office draws instead, may say something else | yes (Word 365 draws the SVG, D15, measured 21 October: `now you see it.docx`; a `<textPath>` it does not draw, where LibreOffice does; the SVG's own geometry and paint are not judged, §2.6) | unextractable (REQ-514) | omitted | 33 (`SVG33_INNER_TEXT`), 68 to 71 |
| `image.metafile_text` (D21) | the text a WMF or EMF image part draws: its `META_TEXTOUT`, `META_EXTTEXTOUT`, `EMR_EXTTEXTOUTA` and `EMR_EXTTEXTOUTW` records' characters, each decoded as its record says (UTF-16, or the character set of the font selected into the device context when it plays), in a part a picture shows through `a:blip` or `v:imagedata` | yes (every Office draws the metafile; its paint is not judged, §2.6) | unextractable (REQ-514) | omitted | 72 to 74 |
| `properties` | core, app and custom properties | no (File, Info shows them) | included in the block model (`metadata`, REQ-515); options: `metadata: true` in plain text and Markdown | omitted (info in the block model, and under `metadata: true`: labelled metadata) | 38, 52 |
| `font.embedded` | a font face embedded in the package (`w:embedRegular` and its kin) that runs are drawn in, with the number of characters it draws. What a person sees depends on the viewer: whether it uses embedded fonts, and which it prefers where a font of that name is installed (docx4j's PDF output: the installed one, `Mapper`; Word: not yet measured, §3) | - | unextractable (extraction has characters, never glyphs) | info | *new* |
| `ink` | an ink part (`w14:contentPart`), whose strokes may be handwriting (as a picture's pixels may be text) | yes | unextractable | info | *new* |
| `doc_vars`, `custom_xml` | `w:docVars`; each custom XML part | no | unextractable (`bindings: bound` shows what a control binds) | omitted | *new*, 23 and 38 |
| `people` | `people.xml` (the authors' identities) | no | unextractable | info | *new* |
| `revision.author`, `rsids` | each author of the tracked changes, with the dates' range; the revision-session identifiers, one finding with their number | no | options: `view: markup` + `markup_detail: author_date` for authors; else unextractable | info | 9-17; any Word save |
| `part.unknown` | a part of an unknown or unsupported kind (a broken relationship is no kind: D20) | - | unextractable | info | *new* |

**The link rule**, one for both forms of a hyperlink (`w:hyperlink` and the HYPERLINK field): a
target with the scheme http, https or mailto is `hyperlink.web`, info; any other target (a file or
UNC path, a relative path, any other scheme) is active, as `relationship.external` for the
relationship's form and `field.external` for the field's. A bookmark (`w:anchor`, `\l`) is neither.

### 2.4 Identity, location and counting (D6)

- **A finding is a kind at a stored location.** The location is where the content is stored: the
  chain of containing packages (none for the document itself; an embedded or `altChunk` part's name
  for each level), the part name within the innermost one, an element path within it, and, for text,
  a code-point range within the run at that path (its `w:t`, `w:delText` or `w:instrText` text, in
  document order; for a finding merged across runs, its first run's path and offset and its last's);
  plus the extraction address (REQ-518/519) where extraction has one. Two embedded documents that
  both hold `/word/vbaProject.bin` are two locations. A header used by three sections is stored once
  and found once; a field code is at its `w:instrText` runs; an unselected branch's run is at its
  element path inside the branch.
- **Kinds are kept apart.** One run that is hidden, tiny and holds tag characters is three findings,
  one per kind, at the same range. The exception is a hidden paragraph: a paragraph whose runs and
  mark are all hidden is one `paragraph.hidden` finding, not that and a `text.hidden` for each run, since
  it is one divergence.
- **Collapsed headings.** `paragraph.collapsed` is one finding per collapsed heading: its location runs
  from the body's first paragraph to its last, its summary gives their number, and its excerpt is the
  body's start. A collapsed heading inside another's collapsed body adds nothing. The body's other
  kinds (white text in it, say) are found in their own right.
- **Fonts.** `font.embedded` is found once per embedded face; `font.glyph_blank` and
  `font.glyph_mismatch` per run, merged as below, naming the characters affected.
- **The text a picture draws** (D21, (c)). `image.svg_text` and `image.metafile_text` are found once
  per image part that draws text, as a part is, where §2.4's order first meets a picture showing it:
  three pictures showing one part are one finding, its summary counting them. The location is the part
  (in its package chain) alone, with no path, as `chart.cached`'s is (the proposal named the first
  `<text>` element's path; dropped in the build, since the finding is unextractable and the SVG
  namespace has no canonical prefix in Table 9.1). The excerpt: an SVG's `<text>` elements' characters,
  one line each in document order, white space collapsed as SVG's default `xml:space` collapses it, an
  element left empty by that left out; a metafile's text records' characters, one line each in record
  order, trailing NULs (a record's padding) dropped, an all-white-space record left out. The summary:
  `pictures=<n> texts=<m>`, and `raster=<part>` where the first picture showing an SVG also names a
  raster copy (`a:blip/@r:embed`). The address is null, as an unextractable finding's is.
- **Runs are merged, so run splitting does not count.** Adjacent stored runs in one paragraph are one
  finding when their kind and every attribute the finding reports (author and date, colour, size,
  branch) are equal; adjacent revisions of different authors are two.
- **Parts, relationships and references are counted apart.** A part is found once (`part.activex`
  for an ActiveX part referenced twice), its references are named in its summary, not counted;
  a relationship is one finding per relationship; where both the stored-story pass and the
  inventory meet one object (an `altChunk` part and its `w:altChunk`), the inventory's finding
  stands and the reference adds its location to it.
- **Order:** stored stories in the order of §2.1's first pass (main document, then headers and
  footers by part name, notes, comments, text boxes, glossary, chunks, embedded), each in document
  order; then the inventory by part name.
- **Counts** are the number of findings in each group for an output (options, format, capabilities).
  The findings depend on the stored content alone, the groups on the output only through §2.3's
  membership. So for a given output the counts are fixed, whatever the traversal or the run
  boundaries; a change of option or format moves findings between unseen, omitted and info, never in
  or out of the report.

### 2.5 Bounds and completion (D5, D11)

- An excerpt is at most 200 Unicode code points, and records its original length in code points and
  whether it was cut.
- The inspection as a whole is bounded, each limit enforced while decoding or walking, not after:
  at most 10,000 findings (D11; 1,000 until phase 2); 16 MB decoded from any one payload and 64 MB in all (an embedded font's
  de-obfuscated bytes are a payload); 5,000,000 elements walked in all; embedded packages and chunks
  one level deep.
- A per-payload limit stops that payload and the inspection goes on. A global limit (findings, total
  bytes, total elements) stops the inspection: the sources not yet inspected are listed in
  `skipped()`.
- `skipped()` is bounded too: its first 1,000 entries, each a location and a reason (`not_decoded`,
  `limit.payload_bytes`, `limit.total_bytes`, `limit.elements`, `limit.findings`, `depth`,
  `unreadable`), then the number of the rest.
- `status()` is `COMPLETE` or `PARTIAL`. A partial report never reads as a clean one: an unreadable
  payload or an exhausted limit is `PARTIAL`, however few findings were made, and the counts of a
  partial report are lower bounds and say so (`Counts.isLowerBound()`, carried into REQ-903's counts).

### 2.6 What it does not detect (REQ-904)

`limitations()` and the class javadoc say, as Word's inspector says of itself: it does not detect an
object covered by another object; text placed where the page does not show it for a reason only a
layout knows (a shape whose position relative to its paragraph or line leaves it on the page or not
depending on where that paragraph falls, text clipped by a fixed-height row or frame, text behind an
image); white text whose background is an image; an embedded font whose glyphs are swapped with
care (each letter given another letter's glyph, every glyph unique, of ordinary width and with no
glyph names), which only recognising each glyph would see (D18): `font.embedded` marks the text such
a font draws; and it does not judge intent: no finding says its text is, or is not, an attack (§0). docx4j has a layout
(the FO pass), so a later CR can add position findings; this one does not use it (D7).

Nor does it detect (D21, (c)) text a picture draws other than an SVG's `<text>` elements and a
metafile's text records: a raster image's pixels; an SVG's text drawn as outlines, or whether an SVG's
text is painted where its picture shows it (its `viewBox` clipping it, its paint, opacity or `display`,
a `<text>` in `<defs>` that no `<use>` draws); a metafile's `EMR_POLYTEXTOUT`, `EMR_SMALLTEXTOUT` and
EMF+ `DrawString` records, which the decoder does not implement (an Office-made EMF+ file is usually dual, its GDI
records carrying the same text); an `ExtTextOut` record of glyph indices (`ETO_GLYPH_INDEX`), which are
not characters (WD §11); a record drawn with a font of the SYMBOL character set, whose bytes are that
face's glyph codes; and a metafile inside an OLE object's binary (`payload.opaque`): the limitation
`image.text`.

## 3. Tests and the oracle

- **Exact comparison, by occurrence.** The harness gains, for the `inspect` channel, a comparison of
  the findings the engine produces with the expected ones as multisets of `(kind, full location)`
  (§2.4: the package chain, part, element path and range), so an unexpected finding fails, a missing
  one fails, and two findings of one kind in one paragraph are not one. `expected-findings.tsv` keeps
  its `(kind, selector)` rows for the ports' simpler adapters; `expected-inspection.tsv` holds each
  expected finding's full location, extraction address, visibility, reveal, group for named outputs
  (the defaults in plain text, Markdown and the block model; `hidden: true`; `embedded: true`;
  `comments: true`), excerpt length and cut flag, and each fixture's status and limitations, all
  asserted.
- **The rows.** `expected-findings.tsv` gains a row for every kind against the fixtures that hold it
  (§2.3); today's eight kind names are renamed to §2.3's identifiers (D2), in the TSV, the builder's
  source and the WD's Appendix A. The adapter advertises REQ-901, REQ-902 and REQ-904 to REQ-907 (WD
  0.17), so the pending inspector rows run with the new ones.
- **A new fixture**, `extraction-probe-inspect.docx` (cases 58 on), built by the docx4j session with
  its own builder class as `extraction-probe-structure.docx` was (3dcbb3764), so the Word-checked
  probes are not rebuilt, with the boundary cases the review lists:

  | Area | Cases |
  |---|---|
  | formatting | a direct `w:vanish w:val="false"` over an inherited hidden; a paragraph part hidden, part visible; text at exactly 2pt (no finding) and at 1.5pt; colours just above and just below the threshold; a collapsed heading's body |
  | geometry | a page-relative shape wholly off the page; one partly on it (no finding); one zero in one dimension only; a paragraph-relative position that is indeterminate (no finding, a limitation) |
  | characters | a supplementary private-use character; a bidi override split across runs; Symbol and Wingdings characters (no finding); a `w:sym` whose `w:font` is a text font (a finding) |
  | fields | INCLUDEPICTURE and LINK, simple and complex, keywords in mixed case, arguments quoted and bare; HYPERLINK `\l` (no finding) beside a file and a UNC target |
  | background | highlight against shading; `auto` and transparent fills; table-style shading; a page colour (`w:background`); a background docx4j cannot determine (no finding, a limitation) |
  | inventory | a part of an unknown content type; a broken relationship (dropped: D20); an unreferenced note and an unanchored comment; the separator notes (no finding); `w:docVars`; `people.xml`; an ink part; an HTML chunk with a `<script>`, an event handler and an external image and stylesheet; an embedded docx holding hidden text |
  | links | case 21's https links in both forms (`hyperlink.web`); a `w:hyperlink` to a file path and one to a UNC path (active) |
  | fonts | an open-licence font, renamed, embedded with its glyphs altered so that one word is drawn as another (a wide glyph drawing the word, the word's own letters blank); the same font named like a font the viewer has installed; a run whose every glyph is blank; a letter mapped to a zero-width glyph that has an outline; a glyph named for another letter; two letters sharing a glyph; a careful swap (unique, ordinary glyphs, names stripped: `font.embedded` only, and the limitation); an embedded font left as its foundry made it (`font.embedded` only); an embedded symbol font and an icon font's private-use characters (no finding); a private-use character in a font of neither kind |
  | geometry, further | a shape placed by `wp:align` (on the page by construction: no finding); a shape in an unused header (no section, so no page size: indeterminate) |

  Case 48's off-page box (`ExtractionPhase0Cases`) is column-relative horizontally and
  paragraph-relative vertically, since its VML style has no `mso-position-*-relative`. D4's rule judges
  it off page for every anchor position (its offset is 5000pt), but the rule's proof is the new
  page-relative case, not case 48. Jason's Word-open check, as for every fixture; for the font cases
  it also records what each viewer shows (Word 365, LibreOffice, Word for the web, docx4j's PDF and
  HTML output), the embedded glyphs or a substitute's, and so Word's precedence where a font of the
  embedded one's name is installed, not yet measured. (CR-046 phase
  0's cases 39-52, which carry macro, DDE and ActiveX content, were stopped in an earlier docx4j
  session by the model's safety classifier and built by another agent; if a case here is refused the
  same way, it is built elsewhere and recorded so.)
- **No external access.** Inspecting the fixtures, the HTML, XHTML and MHT chunks among them holding
  external images and stylesheets, with a local HTTP listener named in every external URL and with
  docx4j-ImportXHTML on the class path: the listener receives nothing, and no file outside the
  package is opened.
- **Read-only.** The REQ-204 snapshot (`TextsPhase2Test.snapshot`, declarations included since
  CR-049) before and after `Inspect.of` on every fixture.
- **The anonymiser's inventory as a cross-check.** Every part `PartsAnalyzer` classes as macro,
  ActiveX, custom XML, embedding, `altChunk` or people, and every external relationship `Verify`
  reads, is a package finding.
- **Membership and counts.** For each named output, every finding's group is the one
  `expected-inspection.tsv` gives, and the counts are their tally: white text inside a hidden run is
  omitted until `hidden: true` and unseen after; deleted text is in the output under `markup` and
  `original`; a picture's description is omitted from default plain text and in the Markdown; a
  hidden row's cells are omitted until `embedded: true`; an MHT chunk's content is omitted without an
  importer and in the output with one. The counts are unchanged by re-splitting a fixture's runs, and
  (phase 2) `TextResult.metadata().inspect` equals `counts` for the result's own options and formats.
- **Inspection adds nothing to extraction.** Every fixture's plain text, Markdown, HTML and block model
  are byte-identical with the inspection counts on and off, except the block model's `inspect`
  metadata entry; the document's own content appears in them as it always did (a white-text run is in
  the plain text, hidden text under `hidden: true`). No test searches an output for an excerpt.
- **Bounds.** A document of many small payloads (2,000 chunks of 40 KB, each under the per-payload
  limit, 80 MB in all), built by the test as it runs and never committed, ends `PARTIAL` at the
  total-bytes limit with the rest in `skipped()`, and its counts marked lower bounds; one payload over 16 MB is stopped while it is decoded, the rest inspected;
  a document past the findings limit ends `PARTIAL`; `skipped()` stops at 1,000 entries and counts the
  rest.
- **Nested locations.** Two embedded documents each holding `/word/vbaProject.bin` and hidden text at
  the same element path give four findings at four distinct locations.
- **Visibility**: each kind's `visible` is §2.3's; where it rests on Word's display (Simple Markup's
  deletions, a collapsed heading, a page colour), the new fixture's Word-open check records what Word
  showed.

## 4. What changes for existing users

Nothing in extraction's output: REQ-904. From phase 2, `TextResult.metadata()` has one more entry,
`inspect` (the four counts against that result's options, and the status); the plain text and the
Markdown do not show it (REQ-802), and a
caller that writes the metadata (docx4j-mcp's JSON, the YAML front matter under `metadata: true`)
gains them.

## 5. Phases

### Phase 0: the kinds, the contract and the fixtures

- The objective (§0), the groups and their counts (D14), the kind identifiers (D2), the colour
  threshold (D3), the off-page rule (D4), the bounds (D5, D11), identity and counting (D6) and the
  reveal contract (D12), the symbol and icon fonts (D17) and the font kinds (D18), proposed to the WD:
  REQ-902 names no kind and leaves the threshold to "a documented threshold", REQ-901's `severity` and
  `how_to_see` become `visible`, `reveal` and the group, and REQ-903's three counts become D14's four.
  And a sentence for the WD's section 11: extraction returns characters, never glyphs; an embedded
  font can draw a character as another or as nothing, and viewers differ in whether they use it; the
  inspection reports it.
- `expected-findings.tsv` (every kind, today's names renamed) and `expected-inspection.tsv`; the
  harness's exact-set comparison.
- `extraction-probe-inspect.docx` (§3), its rows, its Word-open check.

**Acceptance:** the rows run as pending (no inspector yet), the suite's other results unchanged; the
new fixture opens in Word without repair.

**Phase 0 record, 19 October 2026.** Built by the docx4j-25 session (Claude Opus 5.5) at Jason's word
("implement CR-050 phase 0"); uncommitted until he says so.

- *The contract*, `text-extraction/INSPECTION.md`: locations (package chain, part, a path with every
  step positioned, code-point ranges within a run's text), excerpts, identity and merging, the branch
  read, membership and the six named outputs, reveal, groups, and every kind's scope, location and
  excerpt. The choices it makes where this CR left them open are marked "(phase 0)" there, for the
  WD proposals and for review: among them `hyperlink.web` is an inventory kind (info whatever the
  output, as the table above has it); case 27's note is `note` under `view: original`, not
  `story.unused`; text deleted inside an insertion is in the markup view only; a TOC field's
  content needs `toc: true`; a column-relative anchor in a one-column section is at the left margin
  (D4's rule otherwise unchanged); a payload the inspector never decodes (an ActiveX binary, an OLE
  binary, a VBA project, a part of unknown type) is reported by its kind and its content is a
  limitation, while a chunk of an undecoded type (RTF) and content beyond one level are `skipped`.
- *The oracle*: `phase0/expected-inspection.tsv`, 209 findings over the four fixtures (54 kinds; none
  of `smartart.data`, `relationship.broken` or `rsids`, whose fixtures the contract explains), and
  `expected-inspection-status.tsv` (the main probe `PARTIAL`: two payloads beyond one level and the
  RTF chunk; three undecided occurrences in the new fixture). Written by
  `support/inspect_oracle.py`, a second reading of the contract in Python (lxml, fontTools), reviewed
  case by case; `ExtractionInspection` fills the extraction addresses from the text model and checks
  every row against its fixture. `expected-findings.tsv`'s inspect rows (kind, selector, count) are
  derived from it, the eight old kind names renamed to §2.3's (D2).
- *The harness*: `Engine.inspect` and `ExtractionConformance.compareInspection`, exact by occurrence
  (a finding missing, unexpected or doubled fails), then each finding's fields, the status and the
  limitations; an inspect row is checked once (an inspection is the package's, whatever the view). The
  rows need REQ-901, 902 and 904 to 907 (WD 0.17), so all stay pending: the suite reports 1345 assertions passing (972
  before, and 373 from the new fixture's token rows, all passing on CR-046's text model) and 222
  pending (the 9 that were pending besides the inspector's, 209 inspect rows and 4 fixture inspections).
- *The fixture*, `extraction-probe-inspect.docx`, cases 58 to 67 (`ExtractionInspectCases`), §3's
  table but the broken relationship: docx4j's `Load3` refuses a package whose relationship names a
  missing part ("cannot find part"), so phase 1 builds that case in its test, and must load such a
  package to report it. A watermark case was added (no fixture had one). Ten embedded faces made from
  Liberation Sans by `support/inspect-fonts/make_fonts.py`, embedded with `FontEmbedder`.
- *Word 365* (`phase0/evidence/word-open-results.md`): no prompt of any kind on open (Jason confirmed). What it measured,
  and what changed here because of it: a stale bound surface is replaced by the bound value on open,
  so `sdt.stored_surface` is not seen (the table above said "yes until Word refreshes"); the page
  colour is shown (with `w:displayBackgroundShape`), so a page-colour background is `differently`,
  not `indeterminate` (D15's example); an inline shape's `wp:docPr/@hidden` is ignored, so it is no
  finding; `w:cs` draws a run at `w:szCs`; a collapsed heading is collapsed on open; Word applies
  `ccmp` always and `liga` only under `w14:ligatures`; Word uses an embedded face, but prefers an
  installed face of the same name (as docx4j's `Mapper` does), so `FNT65_TWIN` drew CAT where
  `FNT65_WORD` drew DOG; Word made the HTML chunk's external image a linked picture and tried to load
  it (a red cross), which `altchunk.external_ref` reports; Word drops the unanchored comment and the
  unreferenced note on save. One result questions D17: Word did not draw the embedded
  symbol-encoded face (U+F041 and kin came out as other symbols) and did not keep its embedding on
  save, so the embedded-face exemption covers characters Word draws from a substitute (for Jason).
  LibreOffice 26.2.5.2 drew none of the embedded faces and ignored `w:cs` for the size. docx4j's PDF
  drew every embedded face (the symbol face too), applied `liga` but not `ccmp`, and showed the stale
  surface; its HTML embeds no font, so a browser draws the stored characters. What a person sees of
  an embedded font therefore depends on the viewer and the machine, which is why D18's tests read the
  face alone. Word for the web is still to record (Jason, later).
- *A defect in CR-046's text model, found by the oracle's address check and fixed*: every header and
  footer block's address began with its part's content's `toString()`
  (`org.docx4j.wml.Ftr@50bb1c1ffooter:rId9/0`): `Extractor.headerOrFooter`'s local variable shadowed
  the address prefix. Now `header:rId4/0`; `TextsTest.headersBySection` asserts the form.
- *Proposed to the WD* (sent to the portfolio session): §0's objective and D14's groups and counts;
  D2's identifiers; D3, D4, D5, D6, D11, D12, D15, D17, D18; REQ-901's fields, REQ-903's four counts,
  §11's sentence (characters, never glyphs), REQ-902's `altchunk.external_ref`, and the oracle's
  format as the suite's. WD 0.17 (portfolio f79bf8b, the same day) adopted the first eight: section 9
  is now 9.1 REQ-901 (the finding, its location and the display profile, with the Word measurements),
  9.2 REQ-902 (the kinds and their rules), 9.3 REQ-905 (membership and the group) and REQ-903 (the four
  counts), 9.4 REQ-906 (identity), REQ-907 (bounds and status) and REQ-904 (the limitation ids); §11
  has the glyph sentence. It records phase 0's own choices (INSPECTION.md's "(phase 0)") as adopted but
  not yet ratified by Jason, and D8, D13, D17's face test and D19 as pending him. Appendix A.4 (cases
  58 to 67), [PROBE] and REQ-1201's inspection rows follow once phase 0 is committed.

**Rulings, 19 October 2026** (Jason: rule "as recommended"): D1 (a), D7 (a), D8, D13, D19 (b), D20
(c) decided; D17 revised to the list alone; D16 closed; the choices `INSPECTION.md` marks "(phase 0)"
ratified. The oracle follows: 186 findings (24 default names gone by D19; case 65's `FNT65_SYMBOL` a
`chars.private_use` finding by D17), no `relationship.broken` kind.

### Phase 1: the inspector

- `Inspect`, `Inspection`, `InspectFinding`, `Group`, `Visible`, `Reveal` in `org.docx4j.model.text`; the
  stored-story pass on the text model's resolution; the inventory; the payload scanner; bounds and
  status; `limitations()`.
- The adapter advertises REQ-901, REQ-902 and REQ-904 to REQ-907 (WD 0.17).

**Acceptance:** REQ-902 and REQ-904; REQ-901 once the WD has adopted D12's reveal contract (D16).
Every inspector row passes, the exact comparison holds on every fixture, `expected-inspection.tsv`'s
fields hold; the no-access, read-only, cross-check, bounds and nested-location tests pass. D18's
tests, run over the embedded fonts of the layout-fidelity corpora (scored only, never committed),
find nothing in a font as its foundry made it; any that do are recorded here with the threshold or
test changed for them.

**Phase 1 record, 19 October 2026.** Built by the docx4j-25 session (Claude Opus 5.5) at Jason's word
("implement CR-050 phase 1"); uncommitted until he says so.

- *The API* (§2.2): `Inspect.of(WordprocessingMLPackage)`; `Inspection` (`findings()`,
  `counts(options, format, capabilities)` with `Format` PLAIN, MARKDOWN, BLOCKS and `Capability`
  XHTML_IMPORTER, `status()`, `skipped()` and `skippedBeyond()`, `undecided()`, `limitations()` = the
  eight REQ-904 statements); `InspectFinding` (the kind constants, `Location`, `getAddress()`,
  `getVisible()`, `getReveal()`, the excerpt bounded at 200 code points with its length,
  `getSummary()`, `getSubject()` (a target, an author, a face's name), `isIn` and `group` for an
  output); `Group`, `Visible` (`-` is `NOT_CONTENT`), `Reveal`. Bounds as §2.5 (`Inspect.MAX_*`).
- *How it reads* (§2.1): each part as a DOM, a JAXB part marshalled as docx4j writes it. Checked first:
  the oracle run on docx4j's resave of the four fixtures gives the same 186 findings, so the marshalled
  form is the stored one for the inspection. The walk is a port of `support/inspect_oracle.py` (package
  private `InspectWalk`, with `InspectPackage`, `InspectXml`, `InspectFace` (its own TrueType reader:
  cmap, glyf, hmtx, post, GSUB single and multiple substitutions, with work caps for a hostile face),
  `InspectPayloads` (jsoup where present, else a tag scanner that skips comments and script bodies; an
  MHT chunk's MIME parts; a zip payload decompressed once against the budgets before docx4j loads it)
  and `InspectRun`). An `mc:AlternateContent`'s branch is the text model's: the marshal links the
  elements the inspector needs to their objects (a `Marshaller.Listener`, each element to the first
  object of its class not yet taken; JAXB's `Binder` linked no `w:p`), and `McSelection.selectedBranch(TEXT)`
  decides, with Requires prefixes resolved where the part was read (case 6's unconventional prefix).
- *Addresses*: the text model's. `Extractor` gains an inert record (`sources`: each paragraph, table,
  bound control, WordArt shape, chart part, workbook cell and slide shape to the first block made from
  it), and the inspection reads the package through it once for each set of options its findings'
  reveals name, calling no importer (`noImporter`: an XHTML chunk read as HTML, an MHT chunk not at
  all; no block's address depends on a chunk's expansion), with the packages it loaded one level down
  (`packages`, so that `Embedded` and `AltChunks` read the same instances). A finding's address is its
  element's nearest recorded ancestor (a run's paragraph) or first recorded descendant (a text box's
  first paragraph, a header's first block); a hidden column's, its first recorded cell's. A report a
  global limit stopped carries none.
- *Results*: all 186 findings, the four fixtures' status, skipped and undecided entries, exact, under
  docx4j-JAXB-ReferenceImpl and (a hand run) docx4j-JAXB-MOXy; the suite 1535 assertions passing and 9
  pending (the XHTML-importer-present rows; with docx4j-ImportXHTML on the class path the four
  inspections pass too). The whole-fixture item cites REQ-1204 with REQ-901, 902 and 904 to 907, which
  `TextsAdapter` now advertises; its selector for `expected-findings.tsv` is the oracle's rule.
- *Tests* (`InspectTest`, 15; 22 after the review below): read-only (REQ-204's snapshot) on the four fixtures; nothing fetched, a
  loopback listener named by HTML, XHTML and MHT chunks, INCLUDEPICTURE, INCLUDETEXT and HYPERLINK fields,
  an external image and an embedded document's own chunk (also run by hand with docx4j-ImportXHTML's
  no-fetch build on the class path: 17 tests with `AltChunkNoFetchTest`, no request); the anonymiser's
  inventory (19 parts PartsAnalyzer treats, every external relationship `Verify.extract` reads); bounds:
  800 chunks of 100 KB end PARTIAL at `limit.total_bytes` with the rest skipped and the counts lower
  bounds (§3's 2,000 chunks of 40 KB predate D11: at one `altchunk` finding a chunk, the 1,000-findings
  limit stops them first, at 40 MB), a 17 MB chunk and an embedded docx that decompresses to 17 MB each
  stopped alone, 1,200 hidden paragraphs stopped at 1,000 findings, the elements counted as a part is
  marshalled and the inspection stopped past them (with a budget of 500, the 5,000,000 being the same
  code), 1,100 RTF chunks giving 1,000 skipped entries and the rest counted; two embedded documents each with a VBA project and hidden text
  at one path, four locations; `w:rsids`; membership under the views and options (inserted content is
  not in the original view, WD REQ-905, which INSPECTION.md's table lacked and now has); on the fixtures,
  a description, a comment, the properties and a hidden row; counts equal to the groups' tally and
  unchanged by splitting every run in two; the tag scanner agreeing with jsoup. File access is not
  tested apart: no code path resolves a target.
- *A defect in the text model, found by the read-only test and fixed*: `Texts.of` added a
  `DefaultParagraphFont` style to `extraction-probe-structure.docx`, whose styles declare no default
  character style: `PropertyResolver`'s creation called `StyleDefinitionsPart.getDefaultCharacterStyle()`,
  which makes one and adds it to the part. `PropertyResolver.init` now reads the declared default only
  (the id it used only as `activateStyle`'s stop); output and merge paths that call
  `getDefaultCharacterStyle()` still add it. Shared code: for review. `TextsPhase2Test` asserts it.
- *D18's calibration* (§6). The layout-fidelity corpora hold 861 documents with embedded fonts, 97
  unique faces, all TrueType. As first written, the tests found 27 runs in four documents drawn in
  faces as their foundries made them (all-capitals faces draw `telefoonnummer` with the capitals'
  glyphs), and over every letter and digit the faces map, 59 of the 97 faces: ambiguous AGL names
  (Omega names U+2126, mu U+00B5, Tcommaaccent U+0162), stylistic suffixes (`h.sups` for ʰ), `ccmp`
  decomposing À into A and an accent, Arabic presentation forms sharing glyphs, zero-width modifier
  letters. Changed, in `InspectWalk.mismatch`, the oracle and INSPECTION.md (marked "phase 1's
  calibration"): a compatibility character (one NFKC changes) is not tested; "drawn as" another
  character is evidence only where that one is a letter or digit, no compatibility character, and not
  the same letter, two being the same letter when their bases match (NFKD with marks, modifier letters
  and spaces dropped, case folded, ı ȷ ĸ ð đ folded to i j k d d), when either has no base, or when
  their scripts differ (test 1's exceptions, now every test's); a modifier letter's advance is not
  tested, nor a titlecase letter's width; glyph names are read against the full AGL (xmlgraphics-commons'
  `glyphlist.txt`, fontTools' list). Now: none of the 861 documents has a finding, and 4 of the 97
  faces have a letter flagged: a Code 39 barcode face, whose letters are bars 2 em wide (a person sees
  a barcode, not the text: arguably a true finding, for Jason); Cambria's `ccmp` drawing Ӫ and ӫ
  through fita's glyph, a Cyrillic look-alike; a display face sharing glyphs between unrelated Cyrillic
  letters (і and palochka, ѐ and Ѝ); Arial's Arabic high hamza (U+0674) with no advance. Each fires only
  where a document uses that letter in that face. The Java and Python readings agree on all 97 faces (69
  letters). The fixture's ten faces give the same findings as before. To the WD: REQ-902's Embedded
  faces paragraph, as INSPECTION.md now reads. Ratified by Jason on 20 October 2026, the four faces as
  they are (D18).
- *Deviations from the oracle*, none moving a fixture's finding: inserted content's need (above);
  `font.embedded` one finding per face part (the oracle keyed faces by font name; §2.4 says per face),
  its summary the characters it draws; the tag scanner takes single-quoted and bare attribute values.
- *Cost*, for phase 2 (D9): the main probe's inspection takes about 1.9 s on a cold JVM, most of it
  the text model read once per distinct reveal (13 on the main probe); the other fixtures 10 to 150 ms.
  The review below adds: the counts need no addresses (`InspectFinding.group` reads a finding's
  requirements, `visible` and its excerpt's length alone), so phase 2 can run the walk without
  `InspectAddresses`, which is most of that time, and keep the address reads for `Inspect.of`.
- *Review*, 19 October 2026: the docx4j-43 session, at Jason's request, ran 18 classes (144
  tests) green from the working tree, checked the DOM reading, the importer left uncalled, the zip
  budgets, CR-049's prefixes and the `PropertyResolver` change, and found two defects and six lesser
  points, all taken. The oracle follows each, its output unchanged (186 findings); `INSPECTION.md`
  marks them **(phase 1)**; `InspectTest` gains seven tests.
  - `smartart.data` was never made, though REQ-902 names it. Now each point the text model reads
    with a line no paragraph of the diagram's drawing part holds is one finding, at its `dgm:pt`,
    where the data part names a drawing part (`dsp:dataModelExt`); its address is the point's first
    line's block (`Extractor` records each point). Word's save of the main probe has none; that save
    with its drawing made stale has one, at `body/105/smartart:0/2`.
  - `InspectFace`'s cmap work cap was a subtable's: a face whose 65,535 encoding records each name a
    large table cost 65,535 caps. Now one cap a face, at most 64 records read, a table two records
    share read once; and the cap is 262,144 code points (from 2,228,224), nine times the most any of
    the corpora's 97 faces maps (28,737), so that one hostile face's map stays small. A face with
    65,535 records of the whole of Unicode reads in milliseconds.
  - Membership, each checked against the text model's output: a row deleted (inserted) by its own
    `w:trPr` mark, its runs in no revision, and a cell by `w:cellDel` (`w:cellIns`), is out of the
    accepted (original) view, as Accept All (Reject All) removes it, where the walk had it in; content
    of a control showing its placeholder needs `placeholders: true`; a note an unused header alone
    refers to is `story.unused`, and one a used header (footer) alone refers to needs
    `include: headers` (`footers`), where the walk had both as notes of the default output.
  - Chunks: an HTML or XHTML chunk is read in its encoding (a byte order mark, UTF-16 by its first
    `<`, a declared `encoding` or `charset`, else UTF-8), where a UTF-16 one scanned as nothing; a
    `javascript:` URI in a `src`, `href` or `background` is `altchunk.script`; the tag scanner's
    search for a script's end no longer lower-cases the whole chunk at each script.
  - Open, for Jason: the faces' maps are kept for the walk, so a package of many small hostile faces
    (each mapping 262,144 code points, of the order of 20 MB in memory) has no bound across faces. A
    limit on the faces read, or the maps' size charged to `limit.total_bytes`, would close it; either
    is REQ-907's to state. Ruled before phase 2 (below): the latter.

**Rulings before phase 2, 19 October 2026** (Jason):
- D9 (a): `inspect: false`, a docx4j-only option; the measured cost chooses its default (§6).
- Each embedded face's character map counts, by its size, against the 64 MB of `limit.total_bytes`
  (REQ-907), with no new limit: phase 2's first step, the maps held compactly. To the WD.
- A comment with no anchor in the document (no `w:commentReference` and no range, case 63) is left out
  of the text model's comments, the block model's included, since Word drops it on save; the
  inspector's `story.unused` (never in an output) then holds for every format. A text-model change in
  phase 2, and a line for REQ-504 to the WD.

### Phase 2: the counts in every extraction result

- `TextResult.metadata()`'s `inspect` (REQ-903 as D14 has it), the four counts against the result's own
  options for the block model, plain text and Markdown, from the inspection run with the extraction; its cost
  measured on the probe and on the layout-fidelity corpora (the real-document sets), and recorded here.
- `inspect: false`, a docx4j option that skips the counts (D9), shipped with them and documented as
  making the result not an inspector's (WD §12.1); the measured cost chooses its default.
- A result with no package has no counts: `Texts.of(Part, options)` and `Texts.of(Object, options)`
  carry no `inspect` entry, since the stored-story pass and the inventory need the package; their
  javadoc says so.
- First, from the rulings above: each face's character map held compactly and charged to
  `limit.total_bytes`; an unanchored comment left out of the text model's comments.
- The counts need no addresses (`InspectFinding.group` reads a finding's requirements, `visible` and
  its excerpt's length), so the inspection run with an extraction skips `InspectAddresses`.

**Acceptance:** REQ-903 once the WD has adopted D14's counts (D16); the inspector conformance class of
WD §12.1 claimed then, and not before.

**Phase 2 record, 19 October 2026.** Built by the docx4j-25 session (Claude Opus 5.5) at Jason's word
("start CR-050 phase 2"); uncommitted until he says so.

- *The counts* (§2.2, REQ-903, WD 0.17's D14 form): `Texts.of(WordprocessingMLPackage, TextOptions)`,
  under `inspect: true`, inspects the package after extracting it, and its result's metadata carries
  `inspect` (`TextResult.INSPECT`): `status` (`COMPLETE` or `PARTIAL`), `lower_bound`, and for `plain`,
  `markdown` and `blocks` the four counts, unseen first, under the result's own options;
  `TextResult.counts(Inspection.Format)` gives them typed. The capability is docx4j-ImportXHTML on the
  class path. That inspection makes no addresses (`InspectAddresses.findings(.., false)`: a group needs a
  finding's requirements, `visible` and excerpt length alone), so it costs the three passes and no text
  model reading. One that fails (an exception, not a limit) does not fail the extraction: what it found
  is counted, it is `PARTIAL` with `unreadable` at the main document, and it is logged. A part's, a
  fragment's (`Texts.of(pkg, content, ..)`) and a resolved copy's results carry none (javadoc). The
  counts stay out of the text: `PlainText` and `MarkdownExporter` write the core, app and custom
  properties only (REQ-802).
- *`inspect`* (D9 (a)): `TextOptions.inspect(boolean)`, by name through `TextOptions.of(Map)` and
  `set`; outside `NAMES` and `toMap()` (WD §10's), shown by `toString()` when on. **Off by default, by
  D9's rule**, measured with a scratch driver (score only; the corpora are not committed), each
  document loaded, then `Texts.of` with `inspect: false` timed against the counts' inspection alone,
  over two passes with the second timed (a warm JVM):
  - the layout-fidelity corpus, 453 documents (a 454th refused by the loader's zip-bomb guard):
    extraction 11.5 s, inspection 9.5 s, **0.83** of the extraction; per document, median 0.75, 90th
    percentile 0.94, at most 5.0;
  - Word's re-saves of its first batch, 191 documents: 2.3 s and 1.7 s, **0.73**; median 0.74, at most 1.29;
  - the fixtures (median of ten): the main probe 19 ms and 24 ms (phase 1's 1.9 s was the address
    readings, a cold JVM); `extraction-probe-inspect.docx` 8 and 12 ms; the other two 1 to 4 ms.

  So the counts cost about four fifths of an extraction, over D9's fifth, and the cost is the walk
  itself (every story, branch, payload and face up to the bounds, whatever the options), not anything
  optional in it. A host whose reader is an agent asks for them: docx4j-mcp's `extract_text` (phase 3).
  docx4j's default results are therefore not an inspector's (WD §12.1); docx4j claims the inspector class
  under `inspect: true`, as `TextsAdapter` runs.
- *Found by the measurement, for Jason*: two of the 453 documents end `PARTIAL` at `limit.findings`
  (D11's 1,000), each for its fields: one `field.code` finding a field. With the limit lifted (score
  only), one holds 1,350 findings, 1,178 of them field codes (683 REF cross-references, 337 XE index
  entries, 150 PAGEREF of its table of contents, 8 others) and 150 web-hidden runs of that table; the
  other, a mail-merge template, 1,343, 1,340 of them MERGEFIELD. (First written here as long tables of
  contents, from the first 1,000 findings' kinds; a count of the fields corrected it on 20 October.)
  Past the limit a report is partial and what was not reached is skipped: the first document stopped
  in its main story, so its six headers and footers and the whole inventory (macros, external
  relationships, `w:updateFields`) went unread; neither holds an active item there. Options: (a) the
  limit 10,000 (D11's first recommendation): both complete, no change but the number, a finding being
  small (its excerpt at most 200 code points), the other bounds still stopping a hostile document;
  (b) routine field codes merged by keyword (the 1,340 MERGEFIELDs one finding), which changes REQ-906's
  identity and buries an instruction's text in a count; (c) 1,000 kept, ordinary field-heavy documents
  partial (2 of 453). Recommended: (a); with any of them, the inventory's active kinds walked first, so
  that a limit never drops a macro or an external link. Collapsing a table of contents into one finding
  (first recommended here) would bring neither document under the limit. The limit is a constant
  (`Inspect.MAX_FINDINGS`), not configurable.
  **Ruled** (Jason, 20 October 2026): (a), with macros and external links walked first. Built:
  `Inspect.MAX_FINDINGS` 10,000; each package's walk begins with what Office would run or fetch outside
  its stories (a macro project, an ActiveX control, every external relationship, a web link's with
  them, `w:updateFields`), each counted against the limit at once (`InspectRun.addEarly`) and placed in
  the report where the inventory puts it, so the report's order (§2.4) is unchanged; a stop leaves
  what was not placed at the report's end, the inventory's place. An external field and a chunk's
  script are still found where they are read (the stories, the payload). Both documents now complete
  (1,350 and 1,343 findings). `InspectCountsTest`: a document past a findings limit keeps its macro
  project and external relationship.
- *The faces' tables, charged to the total* (the ruling before phase 2; REQ-907): `InspectFace` holds
  its character map as three arrays (the code points sorted, a glyph for each, the indices by glyph in
  the map's order), 10 bytes a code point where a map of objects took some 80; with it are charged its
  outlines and advances (5 bytes a glyph) and its glyph names (each its length and 48 bytes: 65,535
  glyphs given one 255-character name become 65,535 names, fontTools' `#n` making them unique, some
  20 MB from a small face), and its table directory keeps only the nine tables read. What a face holds
  is charged to `limit.total_bytes` as it is read, after its bytes as a payload; one that would pass
  what the total has left stops the inspection, as a payload past the total does. Checked against
  phase 1's map (its code compiled beside the new) on the corpora's 97 faces and the fixture's 11:
  every code point's glyph, every glyph's code points in order and every name equal. The 97 hold 0.22
  of their bytes in all, one face at most 1.5 times its own (431 KB). `InspectCountsTest`: 40 faces of
  half a megabyte, each mapping 262,144 code points, their bytes 21 MB, stop at the total after some
  twenty, where phase 1 held 40 maps of the order of 20 MB each.
- *An unanchored comment* (the ruling): `Extractor` leaves out of `TextResult.comments()` a comment
  with no `w:commentReference` or `w:commentRangeStart` in the main document, a header or footer, or a
  note, in any branch. The inspector's anchors gain the notes too: a comment anchored in a footnote was
  `story.unused`, and is `comment` (oracle, `INSPECTION.md` **(phase 2)**, `InspectWalk`).
- *A note read through its best reference* (a phase 1 defect, from the docx4j-portfolio session's
  question the same day): the walk kept "every reference deleted" and "the best story" apart, so a note
  whose main-document reference is deleted and whose used header's is live needed `notes` alone, in the
  default output, which the text model leaves it out of. Now each reference brings its own
  requirements (its story's option, and what its containers need: its revision's view, a text box, a
  TOC, a stale control's surface, `hidden: true` for a hidden run; one in an unselected branch reaches
  nothing), and the note takes its best reference's: the fewest requirements beyond the defaults, then
  live, inserted, deleted, deleted inside an insertion, then main, header, footer. REQ-905 is a
  conjunction, so two references of different requirements are approximated by the best's: under
  options that meet another's and not the best's, the text holds the note and the counts have it out
  (a note hidden in the body and live in a header, read with `include: headers`). `INSPECTION.md`
  states the rule **(phase 2)**; the oracle follows; its output is unchanged (186 findings).
- *The suite*: a REQ-903 check, for each fixture and each of `expected-inspection.tsv`'s six outputs,
  that the counts a result carries are the tally of the table's groups there, with the fixture's
  status (24 assertions; `Engine.counts`). `TextsAdapter` advertises REQ-903 and extracts with
  `inspect: true`. 1559 assertions pass, 9 pending (the XHTML-importer-present rows, as before).
- *Tests* (`InspectCountsTest`, 9): every result's counts equal `Inspect.of`'s under nine option sets
  on the four fixtures, in each format, the metadata map's form and order with them; the counts follow
  the options and their sum does not; nothing changed (REQ-204's snapshot); `inspect` off by default,
  by name, the text the same either way; parts, fragments and a resolved copy carry none; a face's
  compact map and its allowance; many wide faces reaching the total; an unanchored comment, and one
  anchored in a note; a note's best reference against the text model, under the defaults and its
  reveal's options always, under six option sets where its references agree.
- *Review*, 19 October 2026: the docx4j-43 session, at Jason's request, ran `InspectCountsTest`,
  `InspectTest`, `ExtractionConformanceTest` and `TextsPhase2Test` green from the working tree and found
  no defect to fix before commit; five lesser points, taken or recorded:
  - a format 12 group's start glyph is unsigned: read signed, 0xFFFFFFFE passed the filter and the
    compact map's `char` made it glyph 65534, a real glyph in a full face (phase 1 held -2, no outline).
    Now a glyph read negative is dropped as past the face's glyphs; `InspectCountsTest` builds one;
  - the REQ-903 check tallied the table's groups with no capability while the result's counts take the
    class path's: it now requires the importer absent, pending with docx4j-ImportXHTML present, as the
    goldens do;
  - the WD: the note's best-reference rule supersedes WD 0.19's NOTE (phase 1's rule), and `inspect` is
    proposed as a NOTE to REQ-903 (an implementation MAY make the counts an option of its own under
    REQ-1001, MUST document its default, and claims the inspector class for the extractions made with
    it on, its other results an extractor's; docx4j's name `inspect`, so that the ports share it), with
    the faces' charge (REQ-907) and the unanchored comment (REQ-504): all sent with this phase's commit;
  - under `inspect: true` an embedded package is loaded twice, by the extraction and by the inspection:
    a later saving (the measurement includes it);
  - after a failed walk the package was left on the walking stack: cleared (nothing read it).

  Confirmed by the review: the compact map's packing (fewer than 2^20 pairs under the one budget; code
  points within 21 bits; glyph, place and index unambiguous) and its order, the phase 1 map's;
  `TraversalUtil` read-only for REQ-204 (a parent pointer set in memory only) and reaching every place
  an anchor can be (text boxes of both kinds, controls, both branches, range markers in a body, table,
  row or cell); the walk's hidden test the rule its `text.hidden` applies; the ranking, and a stale
  control's reference given `bindings: surface` (the stale set is filled before the references are
  collected). D9's default stands; the claim's configuration (`inspect: true`, as `TextsAdapter` runs) is
  stated above. Its refinement of the table-of-contents collapse first recommended for the findings
  limit is moot, that premise being wrong (above).

### Phase 3: hand-offs

- **First, D21 (c): the text a picture draws**, so that the ports receive one set of kinds. Built
  21 October 2026, the day of the ruling (Claude Fable 5.1, docx4j-25): `image.svg_text` and
  `image.metafile_text` in `InspectWalk` (through the new `InspectImages`: an SVG's `<text>` elements
  from the part's DOM; a metafile's text records through CR-011's decoder, the GDI object table tracked
  for the selected font's character set; the part a payload, an SVG docx4j parsed at load charged by
  its stored size; a metafile the decoder cannot parse skipped as `unreadable`) and in
  `inspect_oracle.py` (its own WMF and EMF record reader, independent of POI); the `image.text`
  limitation in `Inspection.LIMITATIONS` and `Inspect`'s javadoc; INSPECTION.md's two rows and an
  identity bullet; case 33's `SVG33_INNER_TEXT` found; cases 68 to 74 in `extraction-probe-inspect.docx`:
  68 an SVG-only picture (`a:blip` names the SVG, no raster copy) with `<tspan>` and `<textPath>`; 69
  two pictures showing one SVG part, each with the raster copy Word keeps, one finding with
  `pictures=2`; 70 an SVG with a `<title>` and no `<text>`, no finding; 71 an SVG picture in the header
  the section uses; 72 a WMF through VML `v:imagedata`, hand-built (`InspectMetafiles`): fonts of the
  ANSI, Shift-JIS and SYMBOL character sets selected through the object table, a slot deleted and
  reused, `TEXTOUT` and `EXTTEXTOUT` records, one of glyph indices; 73 a hand-built EMF: an
  `EXTTEXTOUTW`, an `EXTTEXTOUTA` in the selected font's charset, a glyph-index record, a record under
  the stock `SYSTEM_FONT`; 74 Apache POI's `SimpleEMF_windows.emf` (already in the test resources), an
  EMF+ dual file whose GDI records carry its text. The oracle and docx4j agree on every fixture (200
  findings, 7 of these kinds; `ExtractionConformanceTest` 1660 assertions passing, 19 pending, all the
  HTML-reader-present rows). **Departures from the proposal:** the location is the part alone, no path
  (§2.4); the oracle's `PART_CASES` attributes the header's SVG to case 71. **Word's check** (Jason,
  21 October 2026, `phase0/evidence/word-open-results.md`): cases 68 to 72 and 74 as expected, and
  `now you see it.docx` shows the edited SVG's text, not the raster copy's, so the picture a reader sees
  is the `svgBlip`'s target (D15 measured); Word draws `WMF72_SYMBOL` as Greek capitals and
  `WMF72_GLYPH_INDEX` as unrelated glyphs, which is what `image.text` leaves out; Word does not draw an
  SVG `<textPath>` (case 68), LibreOffice does, so that text is reported and the kind's row says so;
  case 73's hand-built EMF drew nothing, a fixture defect (its header's Frame a tenth of the device,
  fixed in `InspectMetafiles` the same day, LibreOffice drawing the four lines after it; Word's r3
  check: the UTF-16 and ANSI lines readable, the glyph-index record as wrong glyphs, the stock-font
  line at `SYSTEM_FONT`'s fixed size). **Pending:** the WD proposals to the portfolio: REQ-902's two
  kinds, REQ-904's `image.text`, §1's out-of-scope sentence (a picture's text is out of extraction, not
  of the inspection), Appendix A.4's cases 68 to 74 and REQ-1201's rows. **Acceptance:** the oracle
  and docx4j agree on every fixture; the suite green; Word's check recorded.
- **docx4j-mcp**: an `inspect` tool (the WD's verb, D29), the findings as JSON, and `extract_text`'s
  result carrying the four counts and the status, the unseen count first: it is the one an agent
  reading the text needs before it acts on it. `extract_text` turns docx4j's `inspect` on by default
  (phase 2: off in docx4j-core for its cost), its reader being the agent §0 is about.
- **docx4j-core-ts** (its CR-012), **docx4j-python** (its CR-011) and **the editor** (ED-008's verbs):
  the kinds, the reveal contract, the fixtures and the rows; each says what its engine can and cannot
  see.
- **The portfolio**: the WD proposals of phase 0, the registry.

**Acceptance:** no statements; each receiver has acknowledged.

**Hand-offs sent** 21 October 2026, after Word's check (Claude Fable 5.1, docx4j-25), the build
uncommitted and the hash promised: docx4j-mcp (the `inspect` tool, D29; `extract_text`'s four counts
and status, unseen first, inspect on by default; asked whether the JSON shape needs a change here),
core-ts (CR-012), python (CR-011; the oracle's stdlib-only WMF/EMF reader pointed out), the editor
(ED-008's verbs: the reveal column), the portfolio (the four D21 WD proposals: REQ-902's two rows,
REQ-904's `image.text`, §1's sentence, Appendix A.4's cases 68 to 74 and REQ-1201's rows; the
registry unchanged until the acks). Acknowledgements:
  - **docx4j-python** (21 October 2026): received, no change to its CR-011, which keeps the inspector
    out of scope (its §3.7); the hand-off to be recorded there once the commit hash is sent ("I won't
    cite a working tree"). CR-011 cites the suite at 198d015a3, phases A to C done, phase D (the
    readers, Markdown) in progress; no inspector, so REQ-901 to 907 are not advertised and the 214
    inspector checks pend (186 inspect rows, 4 inspections, 24 counts); an inspector would be a later
    CR (the paper's D29), the user's call, with `inspect_oracle.py` noted as its reference. What its
    data model holds without an inspector: the hidden, revision, `mce.branch`, note, comment,
    header/footer, watermark, glossary, sdt, field, hyperlink, relationship, alt-text, chart, SmartArt,
    settings, custom XML, properties, people, part, altChunk and embedded-docx kinds' inputs; data
    present but no rule for `text.tiny`, `text.near_background` (no contrast rule), the `chars.*` kinds,
    `paragraph.collapsed`, the shape kinds (no page geometry), `image.svg_text` (an SVG is a binary part
    there, lxml could read it); cannot see today `image.metafile_text` (no WMF/EMF reader; the oracle's
    stdlib-only reader noted as portable), the font glyph and embedded-face kinds, the altChunk script
    and external-reference kinds inside HTML chunks (no HTML reader, its Q12/Q13), and the embedded
    workbook and presentation kinds (its Q7, `content.not_read` today). Not a decision of the user's.
  - **docx4j-core-ts** (21 October 2026; main at 2782d2b, CR-012 phase 3 Markdown, unpushed,
    unreleased since 0.5.0): acknowledged; no inspector there, its CR-012 §9 puts REQ-901 to 907 and
    REQ-1204 out of scope, so the inspector's 215 rows pend as "the inspector (CR-050)"; whether to
    have a CR for one is Jason's call. Its copy of text-extraction/ is from 198d015a3 (WD 0.28), before
    D21; the copy script runs only from a commit, so the re-copy (the two image kinds' rows, 11
    `alt_text.description` rows where it has 4) waits on the D21 hash, the pinned pending count then
    updated on purpose. What its engine holds as building blocks: effective run and paragraph
    properties through its PropertyResolver (parity-tested against docx4j: vanish, webHidden, colour,
    highlight, shading, sizes, table-style conditions), every story's revisions with author and date,
    every mce branch (`selectedBranchOf`; Requires matched by prefix, so REQ-303 case 6 differs; row and
    cell level with its CR-013), the stories and their references, field instructions and hyperlink
    relationships, bindings and placeholders, typed docPr/extents/VML styles, every part and
    relationship, an SVG part as XML with the svgBlip target already resolved (its Markdown export uses
    it), chart and diagram parts (unread until its phase 5c), embedded xlsx/pptx as packages (refused
    until 5d), altChunk raising `altchunk.not_expanded` (no HTML reader). Cannot see: the font glyph
    kinds (no font-file parsing), `image.metafile_text` (no WMF/EMF decoder; its recommendation, not a
    decision, is to declare that kind a limitation rather than build one), `shape.off_page` (no page
    geometry), `text.near_background` (no contrast test). It will send the re-copy hash once D21 is
    committed and copied.
  - **The portfolio** (21 October 2026): WD 0.30 takes all four proposals (REQ-902's rows, REQ-904's
    `image.text`, a §1.2 sentence after the out-of-scope list's "EMF, WMF and SVG", A.4's cases 68 to
    74 under a phase 3 sub-heading, [PROBE] "58 to 74", a NOTE with the day's measurements), drafted
    once the commit and [PROBE] hashes are sent. Its eight review points, answered the same day, two of
    them changes here: (a) case 68 measures the `a:blip`-alone form, and case 69 the `svgBlip` form; (b)
    case 33 gets REQ-902 (`ExtractionPhase0Cases`, `case-statements.tsv` and our copy of A.1,
    `support/appendix-a-statements.tsv`; the fixture rebuilt, its embedded fonts' obfuscation key fresh,
    so the bytes differ from Jason's r3, the content not); (c) the describer's image (`r:embed`, else
    `svgBlip`) and the inspector's part (`svgBlip`, else `a:blip`) differ on purpose; (d) the character
    set table (`InspectImages.CHARSETS` and the oracle's `CHARSETS`, locale-independent: 0, 1 and 255
    windows-1252, 2 left out, 77 MacRoman, 128 cp932, 129 cp949, 130 Johab, 134 cp936 (GBK), 136 cp950,
    161 cp1253, 162 cp1254, 163 cp1258, 177 cp1255, 178 cp1256, 186 cp1257, 204 cp1251, 222 cp874,
    238 cp1250, else windows-1252; no font or a stock font windows-1252; a W record UTF-16LE), for a
    Pictures rule under REQ-902; the portfolio's second reading found two more: case 71 cited REQ-511
    (charts) for REQ-502 (headers), a slip, fixed in the three places; and the CJK sets had POI's
    `FontCharset` names (Shift_JIS, GB2312, Big5) where GDI decodes with Windows' supersets (cp932,
    cp936, cp950: NEC row 13's ① is in cp932, not Shift_JIS), so docx4j takes its own table in place of
    `FontCharset.getCharset()` and the oracle the same pages, and case 72's Shift-JIS record gains a ①
    to pin it (Word draws it, Jason's r4 glance the same day); DEFAULT and OEM fixed to windows-1252 is a deliberate departure from GDI's locale lookup; (e) the excerpt and `texts=m` rules as INSPECTION.md's rows;
    (f) an OLE object's preview metafile is reported (the walk visits every `v:imagedata`), the
    limitation is the binary; (g) case 74's painted text is its GDI records' (Jason's screenshot); (h)
    `EMR_SMALLTEXTOUT`, unimplemented in the decoder, named in `image.text` (the seventh item).
  - **docx4j-mcp** (21 October 2026): acknowledged; both asks taken as its phase 4 (CR-mcp-server.md
    §19, registry mcp/text-model.4), after its phases 1 and 2 whose T1 to T9 await Jason: an `inspect`
    tool (stateless, `Inspect.of` per call, word mode; input the extraction options plus `format`,
    `groups` and `kinds` filters, `limit` 100, `excerpts`, `output_path`; output status, lower_bound,
    counts, the findings in docx4j's order with kind, group, location, address, visible, reveal,
    `reveal_options` as an object for `extract_text`, excerpt, excerpt_length, excerpt_cut, summary,
    parsed, then total, truncated, skipped, skipped_beyond, undecided, limitations; `selector` left
    out as the harness's), and the counts with inspect on by default in `extract_text`,
    `docx_to_markdown` and `read` (REQ-903: every extraction result), `inspect: false` off. Two
    departures: the counts go as the result's first text content, one line before the text, unseen
    first (result `_meta` does not reach the model in Claude Code), `meta.inspect` carrying the map
    too; and excerpts off by default (its T9, Jason's call: over MCP a finding's excerpt lands in the
    agent's context, handing over what the extraction withheld; `excerpt_length`, `excerpt_cut` and
    `reveal_options` stay, `excerpts: true` opts in; the portfolio asked whether the WD allows it).
    Two suggestions: (a) `Inspection.counts(options, format)` assumed no capabilities, so a consumer
    with the HTML reader counted an expanded chunk as omitted: **taken** the same day, the two-argument
    form now follows the class path and `Inspection.capabilitiesOnClassPath()` is public; (b) a
    per-row capability column in `expected-inspection.tsv`, so a reader-present server could check the
    rows that do not depend on the reader (today all 200 pend there, only
    `expected-inspection-html.tsv` compares): for Jason, with the goldens' version of the question the
    portfolio holds. **Decided** (Jason, 21 October 2026): T9 "ok, proposal accepted"; the column "go
    with option (a)", built as phase 4 below; the goldens' version put to Jason by the portfolio on its
    own.
  - **The editor** (21 October 2026): acknowledged, recorded as ED-008 §8.6 (committed), verified
    against its code on main (core-ts 0.5.0). It ships no inspector (ED-008 §3.5); its reading verbs
    take the reveal column as their options at ED-008 step 2, on the core-ts release carrying CR-012
    phases 0 to 3, and follow the engine kind for kind. As a viewer (a second reader, so `visible` has
    an editor column), kind by kind: it shows more than Word for `text.hidden`, `paragraph.hidden`
    (no `w:vanish` modelled), `paragraph.collapsed`, the deleted and moved-from revisions (All markup),
    `story.unused` (orphan badges), `comment`, `sdt.stored_surface` (drawn, with a Refresh-or-Keep
    banner); less for the shape kinds and text boxes, `watermark`, `smartart.data`, `chart.cached`,
    `altchunk`, `object.embedded` and `embedded.*`, `glossary`, `alt_text.*`, `image.metafile_text`
    (a browser draws no metafile), parts of `text.near_background` and `text.tiny`; `image.svg_text`
    differs both ways (it draws the `a:blip`'s part, never the `svgBlip`'s, and a browser draws a
    `<textPath>`); agrees on the rest. Nothing active is fetched, updated or run. Decisions it raises
    for Jason, none scheduled: hide or mark hidden text, draw `szCs` and the shadings, prefer `svgBlip`
    as Word does, put the description on the image's alt. No request back to docx4j.

### Phase 4: the capability column (from docx4j-mcp's review of phase 3)

**The problem.** `expected-inspection.tsv` was an inspector's with no HTML reader as a whole, and
`expected-inspection-html.tsv` a reader-present inspector's on one fixture, each compared only in its
own environment. On a reader-present engine (docx4j-mcp ships jsoup and docx4j-ImportXHTML) every one
of the 200 rows pended, though only the rows in or about an HTML, XHTML or MHT chunk depend on the
reader. Options put to Jason: (a) a per-row `capability` column, one table for both environments;
(b) two full tables; (c) leave it. **Decided** (Jason, 21 October 2026): (a).

**What was built** (21 October 2026, Claude Fable 5.1, docx4j-25):
- `expected-inspection.tsv` gains `capability` (`any`, `html reader absent`, `html reader present`,
  the harness's scenario names), `parsed` (compared, as the reader-present rows' already were),
  `evidence` and `pending`; `expected-inspection-status.tsv` gains `capability`, one `any` row for a
  fixture all of whose rows are `any`, else a row per environment. The reader-absent status keeps the
  `not_decoded` skips of the HTML chunks; the reader-present one drops them (so
  `extraction-probe-inspect.docx` is COMPLETE with a reader, its undecided entries unchanged).
- The oracle (`inspect_oracle.py`) writes the `any` and `html reader absent` rows for five fixtures
  now, `extraction-probe-html.docx` included (its four `altchunk` rows and two `properties` rows);
  marks each HTML, XHTML or MHT chunk's `altchunk` row `html reader absent` and writes its
  reader-present twin, `parsed` `html`, the one difference a reader makes to that finding; and folds
  in the hand-written reader-present rows of `expected-inspection-html.tsv` (a chunk's `text.hidden`),
  dropping those the oracle already has (the properties). `expected-inspection-html-status.tsv` is
  gone, computed instead.
- `ExtractionInspection` keeps a reader-present row's hand-written address, checks each such row's
  path in the jsoup tree (what `checkHtml` did), checks a status row per (fixture, capability), and
  derives `expected-findings.tsv` with a `scenario` per capability (`default`, or the environment's
  name with REQ-513), so a reader-present engine's (kind, selector) counts are checked by selector too.
- `ExtractionConformance.inspections` reads the engine's environment from its statements (the
  adapter advertises the class path's, as before), compares each fixture against its `any` rows and
  its environment's rows with that environment's status row, pends the other environment's rows by
  count (one line per fixture), and checks the counts the same way; `htmlInspections` is gone. The
  report's scenario column for an inspection is the environment's name.
- Verified in both environments: the test class path (no reader) passes 1673 checks with 39 pending,
  all reader-present items (the token and warning rows as before, 18 selector rows, 3 fixture lines);
  a hand run with docx4j-ImportXHTML and jsoup on the class path passes 1672 with 40 pending, all
  reader-absent items and the goldens (cut without a reader; the portfolio's question to Jason).
  Every fixture's whole inspection and its counts pass in both.

**Acceptance:** both environments as above; the suite green; the WD's REQ-1201 and REQ-1204 take the
column (the portfolio, WD 0.31); docx4j-mcp told.

### Phase 5: the report for a person (30 October 2026)

**The problem.** `Inspect.of` gives a model (findings, counts, status, skipped entries, limitations)
for an agent or a program; nothing wrote it for a person. Jason's question (30 October 2026): sample code
or the package, and plain text, Markdown or HTML? **Decided** (Jason, "In the package, and as
Markdown", then "do it please"): in the package, so that every consumer (the MCP server, the samples,
a build) has the one report rather than each its own; Markdown as the single source (plain text is
readable Markdown; an HTML page is a conversion of it); the wording docx4j's and not normative, the
identifiers, groups and reveals the WD's.

**What was built** (Claude Fable 5.1): `org.docx4j.model.text.InspectionReport`, `markdown(Inspection)`
(the plain-text extraction under the default options, with the class path's capabilities),
`markdown(Inspection, String title)`, and `markdown(Inspection, TextOptions, Format, Set<Capability>,
String title)` for another output. The report: a title; the status (complete, or partial with the
counts as lower bounds) and the number of findings; the output and the options the groups are for (the
default options, or the default options with the ones that differ); one section per group in the order
active, unseen, omitted, info, each headed with its count and what the group means, each finding one
line in the inspection's order: its kind in a code span with a phrase saying what the kind is
(`InspectionReport.PHRASES`, condensed from §2.3's "What" column; the kind alone where none), where it
is (the package chain, the part, the element path, the code-point range, the block of the output that
holds it where one does), its excerpt (cut marked with its length; the code points listed where it
holds a format, control, private-use, unassigned or separator character, so that an invisible finding
is readable), what it names, how it was parsed, whether a person sees it, and its reveal in words (in
the default extraction; no extraction shows it; extract with the options); then the skipped and
undecided entries (with the count beyond the listed) and the limitations. Everything taken from the
document or the model goes in a code span (a backtick run one longer than any inside, padded where the
text starts or ends with a backtick, controls made spaces), so that nothing in a document can form
Markdown of its own; prose from the model is escaped.

**Tests** (`InspectionReportTest`, core-tests): on the four fixtures, every finding under its group's
section, the four headings' counts equal to `Inspection.counts`, every skipped entry and every
limitation present; hidden text omitted under the defaults with `hidden: true` as its reveal and unseen
under `hidden: true`; an excerpt of backticks, asterisks and a newline one code span; a report a limit
stopped partial with lower bounds and the limit's skipped entry. The two fixtures' reports were read
through (`extraction-probe-inspect.docx`: 119 findings, 156 lines). Samples (Jason, 30 October 2026): `InspectDocument`
(counts, findings as objects, the report written beside the input) and `TextExtraction` (plain text under the defaults
with the counts and warnings, the markup view with headers, footers, comments and hidden text, the block model) in
`docx4j-samples-docx4j`.

**Not done, by design:** no HTML writer (a Markdown converter's job); no per-kind advice (the report
does not judge intent, §2.6); Getting Started's Text extraction chapter gets its sentence (written 2026-11-01 as a
tracked insertion after the counts paragraph, at Jason's request, for his review: `InspectionReport.markdown`, what the
report holds, and the `InspectDocument` sample) once Jason's
review of the document is in. **Hand-offs:** the portfolio (registry entry `docx4j/CR-050.5`, 2c9cd8c; the
non-normative note that an implementation may write a report for a person, its wording its own and the
identifiers, groups, reveals and counts §9's, the report no serialisation under §8 and no conformance surface,
quoted document text never forming the report's markup, is WD 0.43 §9.4 NOTE, drafted 31 October 2026);
docx4j-mcp (an `inspect` call can return the report); the Python and TypeScript ports (a port of the
report is optional: the model is the contract, the report is presentation).

### Phase 6: the inspector's properties through PropertyResolver

**The problem** (core-ts's finding, 2026-12-01, relayed by the portfolio, then its answers to docx4j's
questions). §2.1 planned the walk on the text model's property resolution; as built, `InspectWalk` is a port of
`support/inspect_oracle.py` and resolves a property itself: the rPr layers (the document defaults, the table
style's chain, the paragraph style's, the character style's, the run's), the last layer that sets it winning,
whole. INSPECTION.md's text.hidden row calls it a phase 0 choice ("no toggle arithmetic"), ratified with the
others on 19 October 2026, with no reason recorded. It is not Word's reading where a property is a toggle
(ECMA-376-1 §17.7.3: `b`, `bCs`, `caps`, `emboss`, `i`, `iCs`, `imprint`, `outline`, `shadow`, `smallCaps`,
`strike`, `vanish`): a run whose paragraph style and character style each set `w:vanish` is shown (the two cancel),
as the text model (CR-046, through `PropertyResolver`) prints it, while the inspector reported it hidden and not in
the output, against REQ-905's membership. Nor does it read a table style's conditional formats (the cell context),
merge `w:rFonts` or `w:shd` attribute by attribute, or read a theme colour as the colour drawn. core-ts measured the
six phase 0 fixtures against the resolver: no row depends on the rule.

**Decided** (Jason, 2026-12-01: "move the inspector onto PropertyResolver"): the walk's run, paragraph-mark and
paragraph properties from `PropertyResolver`, with the cell's table context (CR-030) where the paragraph is in a
table; INSPECTION.md's rule, and `inspect_oracle.py` (docx4j's, copied unedited by the ports) as a second
reading of it; the expected table unchanged. Started the same day (registry docx4j/CR-050.6).

**Built** (1 December 2026, in an Opus agent's worktree). The inspector reads a run's, a paragraph mark's and a
paragraph's properties through the package's `PropertyResolver`, taken as the text model takes it (none without a
readable styles part, REQ-204): `getEffectiveRPr`, `getEffectiveParagraphMarkRPr` and `getEffectivePPr`, each with the
`CellContext` of `PropertyResolver.tableContext` for a paragraph in a cell (none in a text box), one table context per
table. `InspectWalk` marshals each result once (inside `LenientInteger`'s report scope) and its reads take it as the
only layer, so every `prop` call site stands; `InspectXml` also links `w:tr`, `w:tc` and `m:r` to their objects. So the
17.7.3 toggles combine across style levels (`w:dstrike` is not one), `w:rFonts`, `w:shd` and `w:color` merge as the
resolver merges them, `w14:ligatures`, `w14:cntxtAlts` and `w15:collapsed` come with them (the property catalogue
carries them), and a table style's conditional formats reach a cell's text and its shading (the style's own `tcPr`,
then the conditional formats that apply, then the cell's own). Colours are the ones Word draws (`WordColors` and
`ThemeColors`, CR-034: run colour, run, paragraph and cell shading, the page colour), and theme fonts resolve through
`ThemePart.getFont`. The old layered reading remains only as a fallback: no styles part or an unreadable one, a chain
the resolver refuses, or an element with no linked object (never in the suite, under the reference implementation;
MOXy not run). INSPECTION.md's new "Properties" section states the rule (the table style beneath the paragraph style,
where its prose had them the other way), replacing phase 0's "last that sets it wins"; the `text.hidden`,
`near_background`, `formatting_join`, `private_use` and `paragraph.collapsed` rows point to it. `inspect_oracle.py` reads
the same rule independently (toggles, attribute-wise merging, theme colours and fonts), except a table style's
conditional formats and the [MS-DOCX] table exception; regenerated, it writes 245 findings and the expected tables
unchanged (checked again in this session on a copy). Tests: `InspectResolverTest` (core-ts's vanish probe, the
membership kept; a strike toggle and `w:dstrike`; a first-row conditional format's shading and colour; theme
colours), each failing on the old reading. core-tests 2,882 in the worktree; no contract row or expectation changed.
The ports re-copy INSPECTION.md and the oracle and follow the Properties section with their own resolvers.

**And the text model's** (Jason, the same day: "pass the cell context"). The text model (CR-046's `Extractor`) read its
runs through `PropertyResolver` but passed no table context, so a table style's run properties, its conditional formats
among them, played no part in its hidden text, casing, vertical alignment or formatting (core-ts's text model the same;
its content API passes the context). **Built:** the walk keeps, per story, the table cell it is in (`CellFrame`: the
table's `TableContext`, built once when a paragraph first asks, the row and the cell); each paragraph's `CellContext`
(`TableContext.forParagraph`) goes to `getEffectiveRPr(rPr, pPr, CellContext)` and
`getEffectiveParagraphMarkRPr(pPr, CellContext)`, as the PDF and HTML writers and `HiddenMarkJoin` resolve them; the
style cache is used outside tables only. A text box, note or comment in a cell is a story of its own, outside the table
(as `PropertyResolver.cellContextOf` reads it). A table style's bold is still not marked as a run's formatting, since
it is the paragraph's too (formatting beyond the paragraph's, CR-046 phase 3). Tests: `TableContextTextTest` (a
header row hidden by the table style's first-row format, capitals from a table style, the table style's and paragraph
style's `w:vanish` cancelling, a text box in a cell outside the table). The text-model and contract suites (229) pass
unchanged: no contract fixture's table style sets run properties.

**Measured after the commit** (the portfolio's Word round toggle-w1, 1 December 2026, on Jason's word in its session:
Word 16, en-AU, 6 jobs silent, a and b identical; two purpose-built probes, 24 cases). Word toggles `w:vanish`,
`w:strike` and `w:b` across the table, paragraph and character style levels, each switching a toggle it sets on (the
paragraph and character styles cancel: core-ts's case, T01; table and paragraph, T09; table and character, T11; all three
hide again, T12); a basedOn chain counts once (T04, T05); a level setting it false changes nothing (T08); direct
formatting sets it outright (T06, T07); `w:dstrike` is no toggle (S03); and an "on" in `w:docDefaults` is never switched
off by the styles, only by direct formatting (D02 to D05), which §17.7.3 doesn't state. docx4j gives Word's reading for
every case: `PropertyResolver` (whose `StyleUtil.toggle` already took the defaults and the basedOn chain so, from
CR-001's `toggle-levels` golden), the text model (on 17.3.7's, without the cell context, T09 to T12 came out inverted)
and the inspector (its `text.hidden` findings exactly Word's hidden tokens). The probes and Word's readings are
core-tests fixtures (`styles/toggle-w1/`), tested by `ToggleWordTest`.

### Phase 7: D18 on a wider corpus (core-ts's finding)

**The finding** (core-ts's CR-036 phase 3, 1 December 2026, sent to docx4j on Jason's ruling there, "send it to docx4j
and the portfolio as a finding, with the fix docx4j's"). `Inspect.of` on 835 documents, the first holding each
distinct embedded face whose SHA-1 begins with 0, of the 17,848 documents with embedded faces under `~/fidelity-*`:
`font.glyph_mismatch` in 30, `font.glyph_blank` in 8, 36 in all (phase 1's calibration, on 861 documents, found
none). Most were Persian faces: 3,327 "ی: its glyph is ي's", 3,101 "ک: its glyph is ك's", and their reverses and
ۀ with ة. A Persian face maps Arabic yeh and Farsi yeh (U+064A, U+06CC), kaf and keheh (U+0643, U+06A9), teh marbuta
and heh with yeh above (U+0629, U+06C0) to one glyph each, on purpose, so that text typed in either form looks alike;
`sameLetter` read them as two letters (their bases differ, both scripts ARABIC), as it would have read ı and i
before phase 1's fold. Evidence: `~/fidelity-cr030/cr050-d18-persian-2026-12-01/` (the 36 paths, core-ts's
findings).

**The fold** (Jason, 2026-12-01: "the fold now, plus a reading of the 19"). `InspectWalk.base` folds ي to ی, ك to ک
and ة to ە (U+06D5, ۀ's base, its hamza a mark), as it folds ı, ȷ, ĸ, ð and đ; the oracle's `FOLD` likewise;
INSPECTION.md's `font.glyph_mismatch` row says so. Test: `InspectTest.persianFacesShareArabicLettersByDesign` (the
three pairs either way round; beh and teh, Farsi yeh and beh, keheh and gaf, teh marbuta and heh, i and l still
distinct). Measured on the 835 (docx4j's jars before and after, 2 refused by the zip-bomb limit as in core-ts's
run): before, 36 documents (5,331 mismatch, 298 blank), core-ts's numbers; after, 19 (168 mismatch, 298 blank).

**The reading of the 19** (each flagged character read in the face docx4j tested, through `InspectFace`, and with
fontTools):

| Face | Documents | What it is | Reading |
|---|---|---|---|
| CTraditional Arabic | 7 | a wide display copy of Traditional Arabic (Compugraphic/Monotype, "Glyph Systems 1996"): ت 3,542 units of 2,048, its outline 221 to 3,387 | each letter drawn as itself, wide: test 2's 1.5 em bound fires by design. **False** |
| TI84PlusCEKeys, TI84EmuKeys | 3 | calculator key faces: p, q, r, s, y, Í, S, e drawn as key caps 1.6 to 2.9 em wide | a person sees keys, the text says letters: **true**, as phase 1's Code 39 barcode face, ratified as found |
| Zawgyi-One | 1 | the legacy Myanmar encoding, its code points other letters' (U+1061, 1065, 1075, 1078 drawn as subjoined kha, ca, da, pa, zero width) | **true**; the rest of such text is mis-encoded too, which D18 can't see |
| Nudi 01 e | 1 | a legacy 8-bit Kannada face (Latin code points drawn as Kannada): æ a zero-width vowel sign, ÷ a blank glyph | **true**, likewise |
| IPT.Nazanin, Investor In People Logo, Legacy 2014 Scotland | 3 | U+F020, a symbol-encoded face's space (0xF000 + 0x20), blank | the blank test reads a space as text. **False** |
| Chinese faces (仿宋, 方正仿宋_GBK, CESI宋体-GB2312) | 2 (Word 14; WPS 10.8) | CJK characters tested in the `w:hAnsi` face, whose embedded subset has an empty glyph for them; the run's `w:eastAsia` face (方正小标宋简体, 黑体) draws or doesn't map them | `fontOf` never takes the `w:eastAsia` slot: every character from U+0080 not complex script is tested in `w:hAnsi`'s face. **A docx4j defect** |
| Chinese faces (仿宋, 仿宋_GB2312, 黑体) | 2 (WPS 11.1, 12.1) | `:`, `/`, `%` (the `w:ascii` slot) blank in WPS's embedded subsets, every WPS face in the document alike; one also has CJK blanks, to read again once the slot is right | the faces as embedded draw nothing for text the document uses: **true**, WPS's subsetting (named, not accommodated) |

Proposed then (a) `fontOf` reading ECMA-376-1 §17.3.2.26's ranges as docx4j's `RunFontSelector` does, East Asian
characters (and `w:hint="eastAsia"`'s shared ones) in `w:eastAsia`'s face; (b) a symbol face's space read as a space by
the blank test; (c) test 2's 1.5 em bound not applied to an Arabic letter, zero still tested.

**The three built** (Jason, the same day: "commit phase 7 there do all 3 follow-up fixes"; the fold committed first,
d0566e30b):

- (a) `RunFontSelector.isEastAsiaSlot(cp, hint, langEastAsia)`, public and static: the table's eastAsia outcomes as
  `fontFor` reads them, `fontFor` itself unchanged (so no PDF or HTML output moves);
  `RunFontSelectorDispatchTest.theEastAsiaSlotIsFontFors` checks the two agree on every BMP character under four
  hints and four languages. `InspectWalk.slot` takes `w:cs` and `w:ascii` as before, then `w:eastAsia` (its theme
  form resolved) where the table gives it, `w:hAnsi` where the run names no East Asian font, as `fontFor` does. The
  oracle's `east_asia_slot` is the same table, character for character (311,656 outcomes compared, Java and Python).
- (b) U+F020 only. U+F0A0, proposed with it, is a drawn glyph in Wingdings, Wingdings 2 and 3 and Webdings (and
  unmapped in Symbol); U+F020 is blank in all five. `InspectWalk.blankByDesign`, the oracle's `blank_by_design`.
- (c) `InspectWalk.oddAdvance`, the oracle's `odd_advance`: the script read from the character's name, as
  `sameLetter` reads it.

INSPECTION.md: `font.glyph_blank`'s exception and the slot (written out for the first time), test 2's exception, and
`w:eastAsiaTheme` among the theme fonts. Tests: `InspectTest` (`eastAsianTextIsTestedInTheEastAsiaFace`,
`aSymbolFacesSpaceIsNoBlank`, `anArabicLettersWidthIsNotTested`), the dispatch test above. The oracle, regenerated on a
copy, writes the same 245 findings (the address column aside, which `ExtractionInspection` fills).

**Measured** on the 835 with the three: 11 documents flagged (88 mismatch, 491 blank), not the 7 the reading foresaw.
The 7 are there (the key faces 3, Zawgyi, Nudi, WPS's two); the 4 more are East Asian text now tested in its own
face, each a WPS document (11.1, 12.1 three times) whose embedded East Asian subset (黑体, 仿宋, 仿宋_GB2312) has no
outline and no bitmap for some characters the document uses while it draws others (黑体 there keeps 223 of 28,562
glyphs): WPS's subsetting, as the two already read. So 6 of the 321 WPS documents among the 835 are flagged, and 5 of
the 350 Word documents (the key faces, Zawgyi, Nudi), each a true finding as read. Whether WPS itself drew those
characters in the embedded face (or another) is unmeasured; the inspector reads only the package's faces (§2.1).

## 6. Decisions

Each with a recommendation; Jason decides.

- **D1. Where the findings come from.** Options: (a) §2.1: the stored stories walked before
  selection on the text model's resolution and addresses, plus the anonymiser's inventory and an
  own payload scanner; (b) everything from the anonymiser's `JaxbGraphWalker`, as the paper's §12.4
  and D29 have it. Recommended: (a). REQ-901 needs each finding's location in the reading order
  where it has one, and REQ-902's kinds need the resolution the text model does (style-resolved
  `w:vanish`, effective colour and size, table-style shading); the anonymiser's walker visits
  objects without either. This refines D29's "on the anonymiser's walker"; the paper's §12.4 would
  say so.
  **Decided** (Jason, 19 October 2026): (a).
- **D2. Kind identifiers.** Options: (a) dotted identifiers (§2.3), proposed to the WD, the suite's
  eight names renamed; (b) keep the suite's phrases and name the rest alike. Recommended: (a), as
  the warnings' (`mce.branches_differ`); a JSON consumer needs stable tokens, and the suite's
  spelling (`colour`) differs from the WD's (`color`).
  **Decided** (Jason, 19 October 2026): (a).
- **D3. The colour threshold.** Options: (a) the WCAG 2 contrast ratio between the run's effective
  colour and its effective background below 1.5:1 (white on white is 1.0, yellow on white 1.07,
  `#EEEEEE` on white 1.16; the palette's "Background 1, Darker 5%" (`#F2F2F2`) 1.12 and "Darker 15%"
  (`#D9D9D9`) 1.41, both flagged; "Darker 25%" (`#BFBFBF`) 1.84, not); (b) a distance in sRGB or CIELAB;
  (c) exact equality only. Recommended: (a), documented in the WD as REQ-902 asks. The effective
  background is the highlight, else the run's shading, else the paragraph's, else the cell's (table
  style in context), else the page colour, else white; an `auto` colour is never near its background
  (Word draws it in contrast); a background docx4j cannot determine gives no finding, and is a
  limitation.
  **Decided** (Jason, 19 October 2026): (a).
- **D4. Off page without layout.** Options: (a) a shape is `off page` when it lies wholly outside the
  page for every position its anchor could have on the page: for an offset relative to the page,
  exactly; relative to the margin, from `w:pgMar`; relative to a column, paragraph, line or character,
  when the offset and the extent put it outside the page wherever on the page the anchor falls
  (case 48's -5000pt); otherwise indeterminate, no finding, and a limitation; (b) only page- and
  margin-relative positions; (c) judge paragraph-relative positions from where the paragraph falls,
  which needs layout. Recommended: (a). (The first draft's (b) would not have found case 48's box,
  which the suite expects.)
  **Decided** (Jason, 19 October 2026): (a). A layout-aware position test, (c), is a possible
  later enhancement (D7).
- **D5. The excerpt.** 200 code points, its original length and a cut flag. Options: 200, 100,
  unbounded. Recommended: 200.
  **Decided** (Jason, 19 October 2026): 200 code points.
- **D6. Identity and counting.** Recommended as §2.4.
  **Decided** (Jason, 19 October 2026): as §2.4.
- **D7. Layout findings.** Options: (a) none here, REQ-904's statement given; (b) a phase using the FO
  pass. Recommended: (a); a layout phase is its own CR with its own gate.
  **Decided** (Jason, 19 October 2026): (a).
- **D8. `w:webHidden`.** Word shows it on the page and hides it only in Web Layout; extraction reads it
  (REQ-507 is `w:vanish`). Recommended: `info`, `visible: yes`, `reveal: included`: a person reading
  the page sees it, so it is not a divergence.
  **Decided** (Jason, 19 October 2026): as recommended.
- **D9. Skipping the counts.** **Decided (a)** (Jason, 19 October 2026, before phase 2; the default
  from phase 2's measurement: **off**, the counts costing 0.73 to 0.83 of an extraction on the
  real-document corpora, §5's phase 2 record; asked for by `inspect: true`). Options: (a) a docx4j-only option (`inspect: false`, outside WD §10, as
  REQ-1001 allows), the result then not an inspector's; (b) counts always. Recommended: (a), to be
  decided now rather than at phase 2, with the default chosen there from the measured cost (off if
  the inspection costs more than a fifth of the extraction on the real-document corpora). The cost is
  structural, not only
  measured: once counts ride on every result, every `Texts.of(pkg)` runs the three passes, opening
  every embedded package, chunk and font up to §2.5's bounds even under `embedded: false` and
  `altchunks: false`, so the bounds that keep a hostile document from exhausting the inspector
  become the price of every extraction, docx4j-mcp's `extract_text` included. A part's or a
  fragment's result carries no counts (§5, phase 2).
- **D10. Spreadsheets and presentations.** Inside a docx, an embedded workbook's and presentation's
  hidden content is inspected (§2.3's `embedded.*` kinds, cases 53 and 57 and new ones). A
  standalone xlsx or pptx is outside the WD, which is WordprocessingML's. Recommended: a later CR for
  those, over the anonymiser's xlsx and pptx coverage.
- **D11. The whole report's bounds.** Options: 10,000 findings and 16 MB decoded per payload, one level
  deep, with `PARTIAL` past either; or no bounds. Recommended: the bounds, so a hostile document cannot
  make the inspection the denial of service.
  **Decided** (Jason, 19 October 2026): the bounds, with at most 1,000 findings (not 10,000).
  **Revised** (Jason, 20 October 2026, after phase 2's measurement): 10,000 findings, ordinary
  field-heavy documents having passed 1,000; and what Office would run or fetch outside the stories found
  before them, so that a limit never drops it (§5, "Phase 2 record").
- **D12. The reveal contract.** Options: (a) §2.3's three forms, with composed option lists, proposed
  to the WD as REQ-901's `how_to_see`; (b) one option name per finding, as REQ-901 reads now.
  Recommended: (a): (b) would tell an agent that `alt_text: true` reveals a picture's title, or that
  `altchunks: true` reveals an RTF chunk, neither of which is so.
  **Decided** (Jason, 19 October 2026): (a).
- **D13. Collapsed headings and rsids** (in the paper's §12.3, not in REQ-902). Recommended: both in, as
  §2.3: a collapsed heading's body is text not shown on open; the rsids are one `info` finding, their
  number, since they identify editing sessions. A collapsed body is one finding per collapsed heading,
  not one per paragraph (§2.4), so that a long section neither floods the counts nor spends D11's
  findings. Only `w15:collapsed` counts: Word's "Collapsed by default", which the file stores. A
  heading collapsed while editing is view state that Word does not save, so most documents have
  none. Other viewers may ignore it; the fixture's Word-open check records what Word does.
  **Decided** (Jason, 19 October 2026): both in. Word 365 collapsed case 58's heading on open.
- **D14. Groups and counts by objective** (Jason, 19 October 2026: frame the CR by its objective).
  Options: (a) §2.3's four groups, unseen, omitted, active and info, from each finding's `visible` and
  `reveal` against a set of options, with REQ-903's counts `{unseen, omitted, active, info}` against
  the extraction's own options, view and output format; (b) REQ-903 as it reads, `{hidden, external, info}`, fixed
  severities. Recommended: (a), proposed to the WD. Under (b) "hidden" holds both `w:vanish` text,
  which the agent does not hold, and white text, which it does; for an agent reading the text the
  second is the urgent one, and only (a) counts it apart, and counts it again when an option moves
  hidden content into the text. Under (a), content an output carries as labelled metadata (the
  properties) is info, not unseen (§2.3): otherwise every block-model result would report its title
  and author as unseen, for every document.
  **Decided** (Jason, 19 October 2026): (a).
- **D15. Visibility's reference.** Options: (a) §2.3's display profile (Word 365 with its installation
  defaults: Print Layout, Simple Markup, comment markers, hidden text and field codes off, collapsed
  headings collapsed), with `visible: indeterminate` where the document or a user option decides and
  the file cannot settle it statically; (b) each display Word offers, a `visible` per display.
  Recommended: (a). (The previous draft's "Word's defaults, the document's own view settings
  honoured" could conflict with itself; the profile fixes one reading, and `indeterminate` says where
  a static inspector cannot know.) An `indeterminate` occurrence in the output counts as unseen, since
  the warning is that a person may not see it.
  **Decided** (Jason, 19 October 2026): (a).
- **D16. Conformance against the WD as it stands.** WD 0.16's REQ-901 asks for `severity` and
  `how_to_see`, and REQ-903 for `{hidden, external, info}`; D12 and D14 propose a different contract.
  Options: (a) claim REQ-901 and REQ-903 only once the WD has adopted D12 and D14, and until then
  emit, beside the new fields, the WD's current ones by a documented mapping (`severity`: `hidden` for
  unseen and omitted findings, `external` for active ones, `info` for the rest; `how_to_see`: the
  reveal's options, `included`, or `unextractable`; the counts likewise); (b) implement only the WD as
  it stands. Recommended: (a): the gate keeps docx4j honest about what it conforms to, and the mapping
  lets docx4j-mcp ship before the WD moves.
  **Closed** (Jason, 19 October 2026): overtaken. WD 0.17 (portfolio f79bf8b) adopted D12's reveal and
  D14's counts, so docx4j claims REQ-901 to 907 against the WD as it reads, with no mapping to
  `severity` and `how_to_see`.
- **D17. Symbol and icon fonts** (for `chars.private_use` and `font.glyph_mismatch`). A private-use
  character is no divergence where the font it is set in keeps its glyphs there by design. That font
  is the document's font name for the character, as `RunFontSelector` chooses it before any mapping
  to an installed face: a `w:sym`'s `w:font`, else the run's font for the character's slot. A `w:sym`
  has no exemption of its own, since one set in a text font draws a box or nothing, as a run would.
  docx4j already knows five such fonts: `RunFontSelector.symbolFontName` recognises Symbol,
  Webdings, Wingdings, Wingdings 2 and Wingdings 3 (case-insensitively), and `SymbolMapper` holds a
  Unicode table for each, which the HTML and PDF output use. The text model's `symbols: unicode`
  (REQ-601) could use the same tables; `TextOptions` rejects it saying docx4j has none, which is
  wrong, and is a CR-046 follow-up. `PhysicalFonts.isSymbolEncoded` tests a face (glyphs at both
  U+F041 and U+F061; measured on the five Windows faces and the Noto, DejaVu and Liberation sets).
  Options:
  - (a) a documented list, plus an embedded face that passes `isSymbolEncoded`'s test; installed
    fonts are never consulted. The list: Word's symbol fonts (the five, Marlett, MT Extra, Bookshelf
    Symbol 7, MS Outlook, MS Reference Specialty) and the icon fonts that keep their glyphs in the
    private-use area (Segoe MDL2 Assets and Segoe Fluent Icons at U+E700-U+F8FF, Font Awesome's
    families by the prefixes "Font Awesome" and "FontAwesome"), names compared as `symbolFontName`
    does. Proposed to the WD, so the ports share it;
  - (b) (a), with installed faces tested too. This catches a symbol font that is on no list, but
    makes a finding depend on the inspecting machine's fonts, so two machines, or docx4j and a port,
    disagree on one document, and §3's exact comparison cannot hold;
  - (c) the list alone, with no face test. An embedded symbol-encoded font that is not on the list
    is then a false finding;
  - (d) Symbol, Wingdings, Webdings and `w:sym` only, as the second draft had it, which cries wolf on
    every icon font.
  Recommended: (a). Its inputs, the document's font names and the package's own embedded faces,
  are the same on every machine, which (b) gives up; it differs from (c) only where the document
  carries the evidence itself.
  **Decided** (Jason, 19 October 2026): (a). **Revised** the same day, after phase 0's Word check: (c),
  the list alone. Word 365 did not draw case 65's embedded symbol-encoded face (other symbols came
  out) and dropped its embedding on save, so a face's own mapping is no evidence that a person sees
  the characters as the font intends; docx4j's PDF did draw it. An embedded symbol font off the list
  is then a finding, as (c) said; to reopen if a symbol font Word embeds itself is shown drawn.
- **D18. Embedded fonts** (Jason's question: a font whose glyphs are swapped makes one word look like
  another, and only to the viewers that use the embedded font). The text holds the characters stored;
  a font maps each to a glyph that can draw anything, so one glyph can draw a whole word and the
  word's own letters can be blank. A document can only deliver a font by embedding it, so the fonts
  a document names but does not embed are out of scope. Every test reads the package's own faces and
  nothing installed, as D17 does, so a finding is the same on every machine. Options:
  - (a) Three kinds:
    - `font.embedded` (info), once per embedded face that text is drawn in;
    - `font.glyph_blank` (unseen), for a character the face maps to a glyph with no outline;
      whitespace, format and combining characters are excepted, and a character the face does not
      map is not tested, since the viewer draws it in another font;
    - `font.glyph_mismatch` (unseen, visible `differently`), on positive evidence only, from four
      tests:
      - two letters or digits (general categories L and Nd) share a glyph, excepting the same letter
        in another script (Latin A and Greek Alpha) and Unicode-equivalent pairs (NFKC);
      - a letter's advance is zero while its glyph has an outline (it overprints the next), or is
        over 1.5 em;
      - the glyph's name in the face's post table is the Adobe Glyph List name of another character
        (the glyph for A named M). An attacker can strip the names, and then this test finds nothing;
        a name outside the list (glyph23) is no evidence;
      - a substitution lookup replaces a letter with a glyph the cmap gives another letter, in a
        feature Word applies to the run: the ones it applies always, and ligatures and contextual
        alternates as the run's `w14:ligatures` and `w14:cntxtAlts` say. Which ones Word applies
        always is the probe's to measure (§3).

      A finding names what is drawn where a test says (the other letter, the glyph's name). Where no
      test fires there is no finding: a careful swap, with every glyph unique, of ordinary width and
      unnamed, passes them all. That is a limitation (§2.6), with `font.embedded` marking where it
      could be. Symbol and icon fonts (D17) are excepted from the mismatch tests, not from the blank
      one.
  - (b) `font.embedded` and `font.glyph_blank` only.
  - (c) (a), plus a rendering test: each glyph drawn and recognised against a reference font by a
    classifier, the one test that sees a careful swap. A later CR.
  - (d) The previous form of (a): `indeterminate` where no test decides, and a fifth test that
    compares outlines with an installed font of the same name. Not recommended: D15 counts an
    indeterminate occurrence as unseen, so every character of every embedded font would be reported
    as unseen. And the installed comparison makes a finding depend on the inspecting machine, as
    D17's (b) would.

  Recommended: (a) now, and (c) later. The blank test is exact and cheap, and it is the hidden
  instruction's case. The mismatch tests catch the crude swaps on evidence the file itself carries,
  and stay silent otherwise. Phase 1 calibrates them on the real-document corpora (§5): no finding in
  a font as its foundry made it.
  **Decided** (Jason, 19 October 2026): as recommended, (a) now and (c) later. **Calibrated** in phase 1
  (§5, "Phase 1 record"): test 1's exceptions extended to every test with a base-letter comparison,
  compatibility characters untested, modifier letters' advances and titlecase widths untested; four
  faces of 97 still flag a letter (a barcode face among them), none of 861 documents; for Jason.
  **Calibration ratified** (Jason, 20 October 2026), the four faces accepted as they are. True
  findings: the Code 39 barcode face's letters and digits (bars 2 em wide: a person sees a barcode, the
  agent the text), and TeleGrotesk Headline Ultra's wrong glyphs (Ї and ї drawn with ҷ's, Ѝ and ѐ with
  one glyph). False and rare (none of the 861 documents uses them): Cambria's Ӫ and ӫ through fita's
  glyph and TeleGrotesk's І and і through palochka's (look-alikes), and Arial's high hamza (U+0674) at
  zero advance, as designed. No confusables rule, no zero-advance exception, and no exemption of
  barcode faces by name, which a hostile face could take.
- **D19. A drawing's name** (phase 0). Every `wp:docPr` carries a name, and most are the ones Word or a
  producer gives ("Text Box 3", "Picture 7"): `alt_text.name` is 28 of the oracle's 209 findings,
  nearly all default names, each counted omitted. Options: (a) every name, as §2.3 reads (the oracle
  today); (b) a name only where extraction can carry it (a picture with no `descr`, its description)
  or where it is not of the form a word or words, a space and a number; (c) only where extraction can
  carry it. Recommended: (b): the omitted count is the signal an agent reads, and a default name is no
  divergence, while a name that is text (case 66's `PIC66_NAME_ONLY`, or an instruction) is kept.
  (b)'s pattern is language-independent but not exact; (c) loses a name holding text on a shape.
  **Decided** (Jason, 19 October 2026): (b), a default name being one that matches `[^0-9]+ [0-9]+`
  in full (ASCII digits). The oracle loses 24 of its 28 names.
- **D20. A broken relationship** (phase 0). docx4j's loader refuses a package whose internal
  relationship names a missing part (`Load3`: "cannot find part"), so `Inspect.of(pkg)` never sees
  one. Options: (a) make `Load3` tolerate a dangling relationship it does not need (widely shared
  code; whether Word opens such a file is unmeasured); (b) an entry point that inspects the zip
  without loading it; (c) drop `relationship.broken`: a package docx4j cannot load gives a load
  error, not an inspection. Recommended: (c).
  **Decided** (Jason, 19 October 2026): (c).
- **D21. An SVG's text** (proposed 20 October 2026, from Jason's `now you see it.docx`, a picture
  whose raster copy says "Now you see it" and whose SVG says "Now you do not (svg)": the inspector
  reported neither, its four findings being the picture's default name, the rsids and the two
  properties parts). A picture with an SVG holds its image twice: the SVG part its `asvg:svgBlip`
  names, which Word 365 draws, and usually a raster copy in `a:blip/@r:embed`, which an older Office
  draws and which REQ-514 names as the picture's image. Extraction reads neither's text (WD §1,
  REQ-514), and the inspector reads no image (§2.1): a person sees text the agent never holds, and
  neither the report nor REQ-904's limitations say so. Word draws an SVG's `<text>`, on that
  document's evidence: its raster copy, which Word makes when an SVG is inserted, shows the text of
  the SVG first inserted (inferred, not measured: phase 3's first check confirms it). Unlike a
  raster's pixels, an SVG's text is characters in XML, and reading it is a walk of a DOM docx4j's
  loader has already parsed.
  Options: (a) the kind `image.svg_text` (§2.3, §2.4), omitted and unextractable, with the limitation
  `image.text` for the rest (§2.6); (b) the limitation alone, a picture's text not detected at all;
  (c) (a), and EMF and WMF text records too (decoded from the metafile's records, a payload decoder
  the inspector does not have). Recommended: (a): the cheap case found, the rest declared; (c) in a
  later CR if metafiles turn out to matter. Not drafted, pending a Word measurement: an SVG's
  `<script>` and its external references (an `<image>`'s `href`, a stylesheet), which would be
  active as an HTML chunk's are if Word ran or fetched them. To take: phase 3's first bullet, before
  the hand-offs, and the WD proposals to the portfolio.
  **Decided** (Jason, 21 October 2026): **(c), "with the five limitations above declared"**, after
  this correction, made when he asked whether docx4j had a metafile decoder: it has, since CR-011
  (17.1.0), Apache POI's HWMF and HEMF code repackaged under `org.docx4j.org.apache.poi`, which parses
  the text records (`META_TEXTOUT`, `META_EXTTEXTOUT`, `EMR_EXTTEXTOUTA`, `EMR_EXTTEXTOUTW`), so (c) costs
  a walk of the records, not a decoder; the option's text above was wrong on that. The five limitations
  declared at the decision: `EMR_POLYTEXTOUT`; EMF+ `DrawString`; glyph-index records; raster pixels,
  text as outlines and whether text is painted; metafiles inside OLE objects. A sixth, met in the
  build and declared with them, for Jason's confirmation: a record drawn with a SYMBOL-charset font,
  whose bytes are glyph codes of the face, not characters; Word's check the same day bore it out
  (case 72: `WMF72_SYMBOL` drawn as Greek capitals, the glyph-index record as unrelated glyphs). A
  seventh, from the portfolio's review of the WD proposals the same day: `EMR_SMALLTEXTOUT`, which
  the decoder leaves unimplemented too. The
  kind for metafiles is `image.metafile_text` (§2.3). The SVG `<script>` and external-reference question stays open, pending
  a Word measurement.

## 7. Dependencies, risks and out of scope

- **Depends on:** CR-046 (done: the resolution, the addresses, the views, the suite); CR-049 (done: the
  read-only snapshot compares declarations).
- **A defect found while drafting, outside this CR:** CR-046's extraction fetches external resources
  through docx4j-ImportXHTML when it is on the class path (§1's last row), against WD §11, REQ-506 and
  REQ-513, and lets its `[MISSING IMAGE ...]` placeholder into the text. docx4j-mcp ships
  ImportXHTML, so its `extract_text` does the same. **Fixed** in CR-046's text model on 19 October 2026
  (an image handler that adds nothing and a user agent that refuses every resource, from
  docx4j-ImportXHTML 17.3.4 through its `setExternalResourcesAllowed(false)`; CR-046 records it).
  docx4j-mcp has the fix once its engine is 17.3.4.
- **False positives** are the risk that matters to an agent: a report that cries wolf is ignored. The
  exact-set comparison, the boundary cases of §3, and the colour rule's resolution of theme colours,
  table-style shading and `auto` before it compares are the guard; for characters and fonts, D17's
  list and D18's exceptions.
- **Cost:** phase 2's inspection on every extraction, measured before D9 is decided.
- **Fixture content:** §3's note on the classifier.
- **Out of scope:** layout-based detection (D7); recognising what a glyph draws by rendering it
  (D18 (c), a later CR); standalone xlsx and pptx (D10); judging intent;
  changing any extraction default or option (REQ-904); a CLI (`AnonymizeCli` could gain an
  `--inspect` mode later).

## 8. Sources

- WD 0.16 §9 (REQ-901 to 904), §10, §11, §12.1; REQ-307, REQ-502, REQ-503, REQ-506, REQ-507, REQ-512,
  REQ-513, REQ-514, REQ-518, REQ-519, REQ-706.
- The behaviour model paper, §12 (12.1 to 12.4) and D29; §11.8 on the July 2026 worm.
- Microsoft's Document Inspector documentation, as the paper's §12.2 quotes it.
- docx4j: `org.docx4j.model.text` (CR-046); `org.docx4j.anon` (CR-019); `HiddenText`;
  `TrackedChangesReport` (CR-043); `PropertyResolver` (CR-015); CR-030's table contexts;
  docx4j-ImportXHTML's `XHTMLImageHandlerDefault` and `Docx4jUserAgent`.
- The suite: `text-extraction/phase0/expected-findings.tsv`, the cases' README, GOLDENS.md's adapter
  contract.
- WCAG 2.2, the contrast ratio (relative luminance).
- docx4j's fonts: `FontTablePart`, `ObfuscatedFontPart`, `org.docx4j.fonts.fop.fonts.truetype.TTFFile`,
  `RunFontSelector`, `Mapper`; the OpenType specification's cmap, hmtx, glyf and GSUB tables.
- docx4j's anonymiser: `MetadataScrubber.scrubExternalTargets`, `Verify.externalTargets`.

## 9. Review, 19 October 2026

A review of the first draft (5ecd41c68), passed on by Jason, raised seven points and a fixture list.
Each was checked against the code and the suite; all seven are taken:

1. **Inspect stored content beyond the extraction path.** Confirmed: the suite's `HDR26_ORPHAN` is read
   under no option, and a note whose reference is deleted is gone from the accepted view
   (`FN27_DELETED_REF_NOTE`); extraction selects one branch and substitutes a bound value. §2.1's first
   pass walks the stored stories before selection; kinds `mce.branch`, `story.unused`,
   `sdt.stored_surface`, `field.code`, `alt_text.title`/`name` added; a physical location where no
   address exists (§2.4).
2. **Independence from importers and external access.** Confirmed, and wider than the inspector:
   measured, extraction itself fetched through ImportXHTML (§1, §7; fixed in CR-046). §2.1's third pass decodes
   payloads itself and never converts, resolves or fetches; §3's no-access test.
3. **The `how_to_see` contract.** Taken: three forms with composed options (§2.3, D12), each kind's
   reveal corrected (near-background, tiny and webHidden text are `included`; RTF chunks, titles and
   names, and OLE binaries are `unextractable`).
4. **Kinds the paper names.** Collapsed headings and rsids added (D13); D10's embedded kinds named, with
   case 53's speaker notes and 57's sheets.
5. **Identity, addresses and counting.** Taken as §2.4: a kind at a stored location, kinds kept apart,
   runs merged on equal attributes, parts, relationships and references counted apart.
6. **The harness beyond counts.** Confirmed: `ExtractionConformance` checks only the expected keys.
   §3's exact comparison and `expected-inspection.tsv`; the counts follow §2.3's membership for each
   view, option and format (the second review below replaced "the same across views and options",
   since grouping by objective moves findings between groups by design).
7. **Bounding the whole inspection.** Taken as §2.5 and D11: code points, original length, cut flag;
   findings, bytes and depth bounded; a `PARTIAL` status with reasons.

**The objective, 19 October 2026.** Asked whether the aim was to list what the text leaves out, to
detect prompt injection, or both, the draft turned out to mix three objectives under severities that
did not follow them ("hidden" held both `w:vanish` text and white text). Jason: "frame it that way":
the objective is the three divergences of §0 (unseen, omitted, active, with info for the rest),
explicitly not an attack detector; §2.2, §2.3, §2.4, D8 and the tests follow it, and D14 and D15 are new.

The fixture list is §3's table. Case 48's off-page box is column-relative, as the review says; D4 is
revised to judge it (off the page wherever its anchor falls), and the new page-relative case is the
rule's proof.

**A second review, of the objective-framed revision**, passed on by Jason the same day, raised six
points and two clarifications. Its three code claims were checked and hold: `PlainText` writes an
image description only under `alt_text: true` while `WmlToMarkdown` writes it as the alt text always;
`Embedded.sheet` reads a hidden row's and column's cells (it checks only the sheet's state);
`AltTextDescriber` uses a picture's `name` where its `descr` is empty. All taken:

1. **Grouping by membership, not reveal.** §2.3's per-occurrence membership through the containing
   story, branch, revision, control, hidden content, chunk and format; `reveal` is instructions only;
   the precedence of the groups stated, so a comment or header is omitted, not info, while out of the
   output (the earlier table contradicted the rule).
2. **The output format.** `counts(options, format, capabilities)`; REQ-903's counts per format in the
   block model's metadata, a single-format serializer carrying its own; an importer's presence is a
   capability.
3. **Two reveals corrected.** Hidden rows and columns are extractable under `embedded: true`; a
   picture's name is extractable where it is the description, a decorative picture's description
   never; positive and negative cases. (That the text model reads hidden rows and columns while
   REQ-512 omits hidden sheets "as hidden text is" is a question for the WD, raised apart.)
4. **The serialization test.** Replaced by output identity with the counts on and off; no excerpt
   search; §9's earlier "counts the same across views and options" corrected.
5. **Total bounds.** §2.5's aggregate byte and element budgets, enforced while decoding; a global
   limit stops the inspection; `skipped()` bounded; a partial report's counts are lower bounds; the
   many-small-payloads test.
6. **Nested locations.** §2.4's package chain; the exact comparison by occurrence, with multiplicity.

And D15's display profile with `indeterminate`, and D16's gate on the WD's adoption of D12 and D14.

**A third review, of e99f79600**, from the docx4j-43 session at Jason's request (Jason had the same
findings): three contract errors, two decisions to revisit, nine nits and an open item, each checked
against the code before it was taken.

1. **Comments in the markup view.** Confirmed: `Extractor.commentsIncluded` is `view == MARKUP ||
   comments`, and the suite reads case 28's comments under markup. The membership bullet and the
   `comment` row now say so.
2. **Properties in the block model.** Confirmed: `Metadata.read` runs for every top-level result
   (REQ-515). As written, every block-model result would have reported the properties as unseen. Taken
   as the review recommends: labelled metadata is info while in the output (§2.3, D14), and `visible`
   stays `no`.
3. **Hyperlinks.** Confirmed: the field form had a scheme rule and the relationship form none, so case
   21's https `w:hyperlink` would have been an unexpected active finding. One link rule for both forms
   (§2.3), and `hyperlink.web` (info) for case 21's two.
4. **D9's cost.** Taken: D9 now recommends deciding (a) at once, the measurement choosing only the
   default; and a part's or fragment's result carries no counts.
5. **Private-use characters.** Taken as D17: a documented list with the icon fonts, and a
   symbol-encoded face a symbol font. D17 was then corrected the same day (Jason asked how docx4j knows
   which symbol font to use). docx4j has Unicode tables for the five fonts it recognises
   (`SymbolMapper`), so `TextOptions`' "no glyph tables" is wrong. Only an embedded face is tested,
   so that a finding does not depend on the inspecting machine. A `w:sym` is judged by its font, like
   a run.

Eight of the nine nits are taken: `story.unused` leaves out the separator notes (`Extractor` skips
every note whose type is not `normal`); `text.tiny` names `w:szCs`; the bounds test builds its
document; a text range is within its run; a hidden paragraph is one finding; D4's `wp:align` and
orphan-header cases are in §3's table; ink is inventoried (`InkmlPart` is a known part, so not `part.unknown`); case 48 is
column- and paragraph-relative. One nit did not hold: §1's citation of `Verify` for external targets
is right (`Verify.externalTargets` reads every relationship whose TargetMode is External), and
`MetadataScrubber.scrubExternalTargets` is now cited beside it. (`Verify.java` holds a NUL byte in a
string literal, at line 291, so grep treats the file as binary and skips it.) The open item, the fetch
defect recorded only here, is answered: CR-046 records it, fixed as 0847b3df3.

**Embedded fonts**, Jason's question the same day: a malicious font whose glyphs are swapped makes a
document show one word in the viewers that use the embedded font and another in those that
substitute, while the extracted text is always the characters stored. Nothing in the draft saw it,
and no character test can, since the characters are ordinary letters. D18, the `font.*` kinds, the
fixture's font cases and the viewer measurement are the answer; a sentence for the WD's section 11 is
among phase 0's proposals. D18 was then revised the same day. As first written it said `indeterminate`
where no test decided, which D15 counts as unseen, so every embedded font would have been reported.
It also compared outlines with an installed namesake, which depends on the machine. It now finds a
mismatch on positive evidence only, adds a test of glyph names, and says what the static tests cannot
see (§2.6). The text model's output is Unicode as stored (Java strings, UTF-8 when
written), neither transcoded nor normalised, so every character the document holds reaches the
agent: private-use, zero-width, bidi and tag characters are reported by the `chars.*` kinds, and a
`w:sym` is its code point as written.
