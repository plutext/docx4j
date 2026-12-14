# CR-100: comment balloons in PDF output, as Word prints them with markup

Status: ACCEPTED 2026-12-11; phases 2a to 3 built, the exits of 2b, 2c and 3 met 2026-12-12 (2b's with one known
exception, §5), landing with the fork's 2.12-docx4j.4 release; phase 5 (the `mac` target) built 2026-12-12, its exit met (gate x715, §5); phase 6 to come; phase 7 (revision marks in the author's ink, change bars; D14, D15 decided) proposed 2026-12-13, measured (gold-n11, §3.9) and built 2026-12-14; with the fork's r143 (fop/CR-088) the bars are placed with no marker in the text, over page breaks and on every page of a header's (§6 item 7). Accepted 2026-12-11 (Jason: "CR-100 D3 comments only but advise if Word includes deleted table cells or rows.  others
as recommended"): D1 (a), D2 (a), D3 (a) with the cells question answered (§3.2a), D4 (a), D5 (a) sized first, D6 (a),
D7 (a). Phase 1 started 2026-12-11 (Jason: "Merge the 7 moved documents' goldens into the corpus, then start  The
Windows probe round (CR-100 phase 1)"): bridge round gold-n2 ordered 13:35 AEDT, superseded by gold-n3 (§6); gold-n3 ran and is read (§3.5); the set ndb-commented is written. D7
re-decided 2026-12-11 (Jason: "yes, D7: Windows by default, Mac's rule by choice"): Word for Windows' rules by default,
Word for Mac's by a property (§4, §7). D5 sized by the fork session,
(a) about 2 to 2.5 days; building it is Jason's word (§7). Reviewed 2026-12-11 by Fable (§10; Jason: "write the review into CR-100
 with the corrections and the phase split; ask the fork session to size"): ready with changes; §4 to §8 revised, phase 2
split into 2a to 2c; D8 to D13 decided as recommended (Jason 2026-12-11: "CR 100 decisions  as recommended"); the fork asked to size the hooks D8 and D9
need (sized 2026-12-11: D5, D8 and D9 together 5.5 to 6.5 days as one fork CR, §7). Jason, 2026-12-11: "the fork
build needs a CR, written by you or it, then reviewed by fable before implementation": the fork session drafted it
(fop/CR-082, bd5e5bc66); Fable reviewed it the same day (ready with changes, no blocking finding), and the fork revised
it in answer (6fce6e977: ten §9 decisions, about 7 to 8 days); Jason decided them in the fork session the same day
("CR-082 decisions as recommended"), and drop 1 (the transform and the pane) is being built. The work that
doesn't depend on the fork started 2026-12-11 (Jason: "get started on the parts of  CR-100 which don't  depend on the
fork in the order you recommend"): first the de-scaled reading of Word's goldens and today's baseline, done (§5),
which also showed Word scaling each section by its own geometry (§3.5); then D13's probe round, bridge round gold-n7,
ran and read (§3.5); then the docx4j side's logic, unit-tested: which comments, labels, threads and colours; the
geometry per target and section; the placement (§4); then phase 2a's docx4j side, gated on the fork's drop 1 (r132,
runs x682 and x683): passed (§6), landing when drop 1 is in a fork release. D10 first in part,
Jason 2026-12-11: "D10 we regard the Macs missing comments as a defect, so don't replicate that aspect": both targets draw every referenced comment. Proposed 2026-12-11 (Jason: "draft the CR. ask ts-editor about comment balloons,
since it ran a number of probes to pin down the behaviour"). Phase 0's census is done (§2). Jason, the same day: "either
core-ts or ts-editor probed comments, not ballons, and did it extensively". So the comment probes are core-ts's and
ts-editor's (threads, the resolved flag, anchors, how Word resolves comments under tracked changes; §3.3); balloons were
measured by neurotic_docx_bench and its engine jubarte-redlines on Word for Mac (§3.2, from the bench session's summary
the same day); ts-editor confirmed it never probed balloons.

## 1. Why

On 8 December the neurotic_docx_bench convert_1000 set became a fidelity corpus (ndb), and 128 of its 1,000
documents were set aside: every one that holds a comment (a `w:commentReference` or `w:commentRangeStart`). Jason:
"separate the commented documents. we'll score them if/when we add support for comment balloons to our pdf output."
They sit on the VM share at `fidelity\ndb\commented`, with `ndb\split.tsv`. None is on r7910, and none has a Word
golden of ours.

A comment changes Word's printed page, not just a margin: when Word prints or exports with markup and a page holds a
balloon, the page's content is scaled down and a markup pane is drawn down its right side (§3.2). So a commented
document's lines can't be compared with Word's until docx4j draws the same pane, and the 128 have no score.

docx4j's PDF output draws nothing of a comment today: no reference mark, no highlight of the commented range, no
balloon, no pane. The comments part is read only by the pre-passes that walk every story (`Containerization`,
`TouchingTables`), and `commentRangeStart`, `commentRangeEnd` and `commentReference` are skipped. Tracked changes, by
contrast, are drawn inline as Word's markup view draws them (insertions underlined, deletions struck through in their
own run's font, 17.3.9), so the page Word prints with markup is the page docx4j would need beside the pane.

## 2. The 128 documents (phase 0's census, 2026-12-11)

Read from the files' XML on the share (a scan of `word/document.xml`, `comments.xml`, `commentsExtended.xml` and
`settings.xml`, 2026-12-11):

- **Only 121 of the 128 hold a comment** (the bench session's check, confirmed here 2026-12-11): the 7
  `tracking_without_comments` documents have no comment, no `w:commentReference` and no range; they carry left-over
  comment parts (`commentsExtended`, `commentsIds`, `people`) and were set aside by mistake on 2026-12-08. **Moved
  2026-12-11** (Jason: "move those 7"; the portfolio's all-clear the same day) from `ndb\commented` to `ndb\corpus`,
  now 879 and 121; `split.tsv` group `commented` to `cut` and comments 1 to 0 for each (the old copy kept as
  `split.tsv.bak-2026-12-11`). Their Word goldens were cut by bridge round gold-n1 (Jason: "you can do the WordGoldenRunner
  - as the bridge?"; 13:16, golden.ps1 7d70062a, Word 16.0.20326.20440, markup inline, fields off) and merged into
  `goldens-nofields` and `resaved-nofields`, on the share and on r7910, with a merge line in each manifest (Jason: "Merge the
  7 moved documents' goldens into the corpus"): 879 documents, goldens and re-saves. Checks: 008e54e6e2 the same as its
  2026-12-08 golden glyph for glyph, the controls the same as gold-w21's; 010cd893de (Cyrillic charset CC) differs from its
  2026-12-08 golden, a WD-012 candidate the 7 can't share (they use Arial, Cambria and Courier New only).
  The 7: `451b3b3460_sample_document_word_repair_of_our_output_iter2`, `60b1d43132_eigenpal_docx_editor_suggesting_mixed_edits_2`,
  `d27102bf04_sample_document_afterword_repaired_word_repaired__vs__f4fa801783_..._redline_17d83e255a`,
  `e871d6f4c9_sample_document_word_repair_of_our_output_word_r__vs__11856e25f6_..._redline_486822a083`,
  `eac167172d_file_143__vs__fd4aefa551_file_144_redline_d4b3b91c87`, `ee628c2f6a_file_146__vs__7d92b42353_file_147_redline_279f46cf54`,
  `f4fa801783_sample_document_really_repaired_word_repaired`. The figures below are of the 121 unless said.
- **Comments:** 508 in all, median 2 a document, 90th percentile 8, at most 17. 53 documents hold 115 replies
  (`w15:paraIdParent`), 6 hold 11 resolved comments (`w15:done="1"`), 11 comments have more than one paragraph.
- **Comment text:** a document's comments hold 37 characters at the median and 137 at the 90th percentile; the
  longest single comment is 487 characters. Most balloons are one or two lines.
- **Tracked changes alongside:** 98 documents have insertions or deletions (9,232 and 10,384 marks), 83 have
  formatting changes (1,294: `rPrChange`, `pPrChange` and the table and section kinds). In Word's default markup
  view a formatting change gets a balloon too ("Formatted: Font: Bold"; ts-editor saw it in Word 15, §3.3).
- **Page geometry:** 118 Letter, 9 A4, 1 with no `w:pgSz`; all portrait; right margins 1in at the median, at most
  1.25in. 757 pages at the bench's count, median 3, at most 109.
- **Compatibility mode:** 87 mode 15, 33 mode 12, 7 mode 14, 1 none.
- **Kind:** 99 are compare redlines (`__vs__`), the rest authored or converted. The bench's states: 96
  `with_comments_tracking`, 25 `with_comments_clean`, 7 `tracking_without_comments` (which hold comments all the
  same).
- **How many Word draws balloons for** (the bench session, 2026-12-11): of the bench's 122 `with_comments_*` documents
  (the 128 less the 7 `tracking_without_comments`, plus the one `with_comments_clean` that holds none), Word for Mac's
  PDF shows the pane on 93. The other 29 hold comments but no live one (§3.2), and print as without markup. The
  bench's list of both groups (by docx sha256, with Word for Mac's count of "Commented [" labels; kept at
  `~/claude-scratch-archive/docx4j/cr100/convert_1000_comment_panes.tsv`, sha256 7d6df30e8f0693ea...) joined to the 128
  by hash: 93 pane (345 balloons in Word for Mac's PDFs), 28 no pane, and the 7 with no comment above. The bench's
  one other no-pane row is the `with_comments_clean` document with no comment, in the 872. So 93 of the 121 depend on
  balloons, and 28 are a ready control for liveness.

## 3. What Word does

### 3.1 Markup is the application's state, not the document's

Whether Word draws balloons at all is a view setting of the application, not of the file: `ShowRevisionsAndComments`,
`RevisionsFilter.Markup`, `RevisionsView`, `MarkupMode` and the print option `PrintRevisions`. docx4j's own Word
runner hides markup for that reason ("Word paints comment balloons into its PDF according to how the application was
last left, not according to the document", `docx4j-portfolio/docs/office_output_methods.md`), and an earlier golden
cut was spoilt by six documents whose balloons appeared because the VM had been left showing markup (Enterprise CR-001,
fidelity batch 1, cuts b35 and b36). The bench's Word for Mac PDFs show markup throughout: tracked changes inline, comments in balloons. So a
docx4j that draws balloons has to be asked to (§5, D2), and the goldens for the 128 have to be cut with markup set
explicitly.

### 3.2 Measured on Word for Mac 16.x, by neurotic_docx_bench and jubarte-redlines

Sources: the bench's `scripts/comment_balloons_0929` and formula archive (the bench is AGPL-3.0: cited, not copied);
and jubarte-redlines (public, Apache-2.0, (c) 2026 Jandira Technologies, LLC; read by the bench session at main
ffa545f15e84, 2026-12-11): `docs/WORD_COMMENT_BALLOONS.md` (liveness only) and the constants in
`crates/jubarte-render/src/convert/pdf.rs` (`MarkupChrome`, `markup_chrome`), `comments.rs` (`paint_comment_balloons`,
`balloon_tint`) and `mod.rs` (when the pane appears). jubarte's values are fitted to Word for Mac's PDFs: hypotheses for
Windows, not facts about it. Lengths below are on paper unless said; font sizes are in page units (they shrink by `k`).

**Which comments get a balloon** (liveness; Word for Mac 16.114, 2026-09-29, round 6 on 2026-10-03; 151 of 151
bench documents with comments): when (1) the body references it (`w:commentReference`); (2) its `w:commentRangeEnd`, if
any, is live: inside a `w:p` with content before it in that paragraph (text, `w:delText`, a drawing, `w:pict`, an
object, `w:sym`, a tab, another comment's reference) or with its own `w:commentRangeStart` before it there; and (3) for a
reply, its parent gets one. A range end at body or cell level, or first in its paragraph, is dead: no balloon for the
comment or its replies. Not significant: where the reference sits, the settings, content types, relationships, the
comments parts, the styles. Word's own compare keeps the source's range-end layout, so its redlines often have dead
ends.

**What brings the pane:** a live comment anywhere in the document puts the pane and the scale on **every page**
(document-wide); no live comment, no pane and no scale (612pt Letter stays 612pt of content). Inserted or deleted table
cells bring the pane too; ordinary insertions, deletions and formatting changes don't (120 such documents kept the full
page), with Word's balloon option set to show revisions inline, the bench's oracle's setting. On one day when Word had
been left in balloons mode it drew "Formatted:" and "Deleted:" balloons on 262 of 275 redlines, none before: the bench
set those exports aside. Comments placed at the end bring no pane.

**The scale and the page:**
- The paper keeps its size (Letter 612x792; Word's A4 is 595.2x841.92, 2480x3508 px at 300 dpi, not the twips'
  595.3). The content is scaled and the pane drawn inside the paper.
- `k = floor(300·(W − 8.64)/(W − mr + 265.68))/300`, a whole number of 1/300 steps (`W` the paper width, `mr` the right
  margin, in pt). Fitted to 410 corpus PDFs over 14 geometries: every scale, 12 of 14 tops; Letter with a 70.9pt and
  A4 with an 89.85pt right margin come out one unit off, so jubarte keeps a measured table (paper in 300-dpi px, right
  margin in px -> k in 300ths / top in px): A4 2480x3508: 189->215/494, 236->218/476, 300->223/452, 319->224/444,
  354->226/430, 374->228/422, 501->237/367; A4 at 2479 wide: 302->223/451; Letter 2550x3300: 225->219/443,
  295->224/417, 300->224/416, 375->229/388, 450->235/358; landscape A4 3508x2480: 300->241/244. Letter with 1in
  margins is 317 of the 410.
- The content transform is `k 0 0 k 0.96 ty cm`: scaled from x 0.96pt; its top where the exact fit (before the floor)
  centres the page, 0.54pt lower, snapped down to the 0.24pt (1/300in) grid.
- The pane: filled grey 0.949, 257.3pt wide in page units (x `k` on paper), from 9.15pt past the text's right edge,
  as tall as the scaled page.
- The bench's scorer is pixel-sharp: Word's own page moved 0.25pt scores 0.72 against itself.

**Placement:**
- A box's top sits on the top of its commented line; where the balloon above reaches lower, it goes 0.717pt below that
  one instead.
- Order: down the page, then left to right along a line.
- Replies are labelled "3R2" (thread 3, reply 2) and follow their thread; a reply gets a balloon only when its parent
  does (`w15:paraIdParent` in `commentsExtended.xml`, matched to the parent's last `w14:paraId`).
- A resolved comment (`w15:done="1"`) is faded: the stroke takes the tint, the fill 16% of the tint toward white, the
  text grey #BFBFBF.
- The page foot: no rule in jubarte; balloons keep stacking down. Unmeasured.

**The box:**
- From 16.67pt right of the pane's left edge to 3.4pt short of its right edge; corner radius 2.4pt; stroke 0.358pt
  in the author's ink, filled with the author's tint.
- Text inset 3.4pt each side. The label "Commented [<initials><n>]: " in bold, then the comment's text. Size: the
  BalloonText style's, else 9pt; the label in BalloonText's face (Times New Roman where unset), the text in the
  document's default face. The first line's top 2.67pt under the box top, lines 1.236 x size apart, the box 4.31pt
  taller than its lines. Greedy wrapping by word; a line's trailing space takes no width.
- Author inks and their tints (466 balloons, 152 documents): D13438 (248,220,221); 0078D4 (213,237,255); 5C2E91
  (234,223,244); 498205 (236,253,215); CC3595 (247,221,237); 4E6AED (217,223,251); 6D5700 (255,247,213); CF0F1F
  (252,216,219); 394146 (232,235,236); 0B6A0B (217,251,217); any other ink blended 16% toward white.
- Which author gets which ink: not found. For revisions Word's "by author" slot follows the order within the Word
  session and can't be reproduced; comments are presumably the same. Unmeasured.

**The connector and the range:**
- The connector is dotted in the author's ink: square dots 0.5376pt long every 1.0752pt (`[dot dot] 0 d`), width
  0.179pt. First leg from the end of the commented text along the bottom of its line to 3.5pt left of the pane;
  second, straight from there to the box's left edge, 4.6pt below the box top.
- The commented text is tinted with its box's tint, and bracketed in the author's ink: a 0.179pt stroke down each
  end, 0.09pt outside the tint, with 0.18pt serifs pointing in.

### 3.2a Deleted table cells and rows on Windows (read 2026-12-11, for D3)

Jason asked whether Word includes deleted table cells or rows. Read from docx4j's own Windows goldens of the ndb
corpus (Word 365 16.0.20326.20318, 2026-12-08, markup inline as the goldens' script sets it), which are Word's prints
with markup:
- **Deleted cells: yes, balloons and the pane.** One corpus document has `w:cellDel` (32328b55db
  `..._addition_removal_redline_r`, 6 marks): its golden's page 4 has the grey pane down the right, the page's
  content scaled down, and three "Deleted Cells" balloons with dotted connectors to the table, though no comment is
  live. So the 879 hold one document whose golden carries a pane docx4j doesn't draw. One commented document has
  `w:cellDel` too (115fc72278_r2_03_drop_blocks_30-42).
- **Rows: no.** Tracked row insertions (`w:trPr/w:ins`) in 99 corpus documents and deletions (`w:trPr/w:del`) in 123,
  about 4,200 marks: no golden shows a balloon label or a pane.
- **Inserted cells (`w:cellIns`):** in no document of either set; unmeasured. Phase 1 probes it.
- **Corrected by phase 1 (gold-n3, §3.5):** a plain `w:cellIns` or `w:cellDel` (probes cell-ins, cell-del) brings no
  balloon and no pane, and Word's re-save keeps the mark. Both documents above carry `w:tcPrChange` with their
  deleted cells (32328b55db: on each of them; 115fc72278: 4, with a `w:trPrChange` and a `w:tblPrChange`), and
  gold-n3 shows 115fc72278's three "Deleted Cells" balloons again. Which of the two brings them is not settled: a
  probe pair would (deleted cells with a `w:tcPrChange`; a `w:tcPrChange` alone). Under D3 (comments only) it
  concerns these 2 documents.
- This agrees with jubarte's Word for Mac note (inserted or deleted cells bring the pane, §3.2).

### 3.3 Comments as core-ts and ts-editor probed them

Not balloons, but what a balloon shows depends on them:

- **The parts and threads** (core-ts CR-002 §3.8): `comments.xml` holds each comment (id, author, initials, date, its
  paragraphs, the first opening with an `annotationRef` run); `commentsExtended.xml` (w15) holds, per comment, `done`
  and, for a reply, `paraIdParent`, which is how threads form; `commentsIds` (durable ids), `people` and
  `commentsExtensible` (UTC dates) beside them. **To check:** core-ts keys a `commentEx` entry by its comment's first
  paragraph's `w14:paraId`, the bench matches a reply's parent by the parent's last one (§3.2). The two agree for a
  one-paragraph comment; 11 comments of the 121 have more than one paragraph.
- **Word 15's threads and resolution** (ts-editor ED-005 notes 12.21 to 12.33, Jason's checks in Word 15 and Word 2010,
  2026-09-29 and 30): threads are flat (a reply to a reply joins the thread), and `done` is per comment (a resolved
  thread's reply isn't greyed); a compatibility-mode save keeps it, a conversion clears it. So a faded balloon follows
  its own comment's `done` (§3.2).
- **Comments under resolved revisions** (core-ts CR-002 §54, the port of docx4j CR-043 §15; Jason's measurements in Word
  365 on 2026-10-21 and docx4j's probes U21 to U23): a comment whose range an Accept All or Reject All empties goes
  whole, markers, reference and entry. It matters to balloons only where docx4j prints a resolved view (accepted or
  rejected) with comments; with markup shown, every comment is drawn as it stands.
- **A formatting change's balloon** (ts-editor, Word 15, by eye, 2026-09-30; `fixtures/review/session-notes.md`
  section 5, ED-005 note 12.33 item 4): in All Markup "Formatted: Font: Bold", its balloon and change bar still drawn
  under the Original view: Word's balloons mode (D3 (b)).
- **Fixtures for phase 1:** ts-editor's `fixtures/review/` (Word's saves of comments in a `w:ins`, comment ids,
  threads) and core-ts's check 32 (`fixtures/revisions/check32/`) are comment documents Word has already handled.

### 3.4 Not measured on Windows

Superseded by §3.5. Before phase 1, nothing above had been measured on Word for Windows, which is docx4j's golden
basis (Word 365 on the VM, WordGoldenRunner). For the uncommented documents the two agreed where checked: the ndb
pilot's 20 Windows goldens placed page edges as the bench's Mac PDFs do (2026-12-08).

### 3.5 Measured on Word for Windows (phase 1, bridge round gold-n3, 2026-12-11)

Word 365 build 20440 on the VM, golden.ps1 7d70062a, markup inline, fields not updated. It covered the 27 probes
`comment-balloon-*` and the 118 commented documents; the controls match gold-w21's glyph for glyph. Read through
`mutool trace`, so the fills, strokes and text were all modelled. Lengths are on paper unless said; "page units" are
the document's points before the scale. Results are archived at `~/claude-scratch-archive/docx4j/gold-n3-results/`.

**Liveness differs from the Mac: every referenced comment gets a balloon.**
- dead-body: the range ends at body level. Word's re-save moves the end to the start of the next paragraph.
- dead-first: the range end is first in its paragraph.
- reply-dead-parent: a reply whose parent is dead.
- ref-only and empty-range.
All of these are drawn. Each balloon of a dead range stands on the line of its reference.

In the 118 there are 501 balloons for 501 `w:commentReference`s, where the bench's Mac PDFs of the same files have 338.
- Every one of the 118 has the pane. The Mac gives 90 of them a pane and 28 none.
- None of the 118 has a formatting or insertion balloon.

So, on the Windows basis (D6), D7's rule is (b), not the Mac's (a). It goes back to Jason (§7).

**What brings the pane:**
- Any comment brings it; none (probe none) leaves the page at full size, as on the Mac.
- With markup inline, tracked rows (rows), a run formatting change (format-change) and plain inserted or deleted
  cells bring none (§3.2a, corrected).

**The scale:**
- `k = floor(300·W/(W − mr + P))/300`, with P anywhere in (264.31, 265.23], for example 265, and W and mr in pt.
- This fits all 10 geometries in the round:
  - Letter with right margins of 36, 54, 70.9, 72, 90 and 108pt: 218, 223, 227, 228, 233 and 238/300;
  - A4 with 72 and 89.85pt: 226 and 231/300 (an 11900x16840 page with 72.45pt: 226/300);
  - A4 landscape with 72pt: 244/300.
- The Mac's law gives Letter with 1in margins 224/300, against Windows' 228/300.
- k is read from the pane's height: the scaled page plus 0.25pt, which is steadier than the text's sizes.

**The translation:**
- The content starts at x ≈ 0 (0.004 to 0.007), not 0.96 as on the Mac.
- Its top is on the 1/300in grid and depends on the paper and the right margin only; the top, bottom and left margins
  don't move it.
- Measured tops, in 1/300in px:
  - Letter: 451, 425, 399, 398, 369 and 339 for the right margins above;
  - A4: 432 (72pt), 431 (the 11900 page) and 401 (89.85pt);
  - A4 landscape: 232;
  - Letter landscape with a 36pt right margin: 287 (from the 118, below).
- They lie within 2.5px of centring the floored scale. A candidate law fits all 10:
  `floor((Hpx − Hpx·W/(W − mr + 268.25))/2 − 2.44)`, with W, H and mr from the twips and Hpx the paper's height in
  px. It is unconfirmed: two constants fitted to 10 points. Until more geometries confirm it, a measured table is
  the safe course, as jubarte keeps for the Mac.

**The pane:**
- Filled grey 0.949, as tall as the scaled page.
- 259.55 page units wide; the Mac's is 257.3.
- It runs from W − mr + 7.16 to W − mr + 266.7 in page units, so it passes the paper's right edge by up to 1.1pt.

**The balloon:**
- **The box:**
  - x from W − mr + 31.2 to W − mr + 264.1 in page units (434.11 to 611.09 on Letter with 1in margins);
  - stroke 0.36, filled with the tint; text inset 3.27;
  - its top on the top of the commented line, where the range's tint starts (as on the Mac). **Corrected 2026-12-11
    (phase 2b, below):** on the line where the range *ends*, which a one-line range can't tell apart;
  - stacked boxes 1.1 apart (one-line boxes 12.41 tall; on the Mac, 0.717).
- **The label:**
  - "Commented [<initials><n>]: " in BalloonText's face, bold.
  - Where BalloonText is unset, the face is Segoe UI, not Times New Roman as on the Mac.
  - A reply's label is "[<initials><n>R<parent's n>]", for example [BP2R1] and [BP4R3].
- **The text:**
  - The comment's text is in the document's default face (Aptos here), at the label's size.
  - Sizes are not exactly k times the style's: Segoe UI 9pt is drawn at 6.936, Arial 11pt at 8.4.
  - Lines are 1.211 × size apart (Mac 1.236).
  - A comment's paragraphs continue in one box, and a 500-character comment wrapped to 12 lines, untruncated.
- **Inks:** the first four authors in document order took D13438, 0078D4, 5C2E91 and 498205 with the Mac's tints:
  the same palette, in the same order.
- **A resolved comment** has stroke (243,203,204), fill (253,247,247) and text grey 0.749, as on the Mac.
- **Threads** are keyed by the comment's last paragraph's `w14:paraId`:
  - thread-key-last's reply is labelled [BP2R1];
  - thread-key-first's, keyed by the first paragraph, is [BP2], a comment of its own, and Word's re-save rewrites
    the key to the last paragraph and drops the link.
  This settles §3.3's question: last, as the bench found.
- **The connector:**
  - dotted (0.192 on, 0.192 off), 0.192 wide;
  - first leg along the bottom of the commented line from the range's end to 1.83 left of the pane;
  - second leg from there to the box's left edge, 4.56 below the box top (Mac: 3.5 and 4.6);
  - stacked balloons' connectors all start from the line.
- **The page foot** (bridge round gold-n4, 2026-12-11; Jason: "test what happens to balloons that don't fit before the
  page foot"). The probes are 8 of `comment-foot-*`. Letter with 1in margins, 43 one-line body paragraphs a page,
  comments' text in numbered tokens. Controls as gold-w21's. Archived at
  `~/claude-scratch-archive/docx4j/gold-n4-results/`. What Word for Windows does:
  - **No balloon goes to another page.** A balloon stays on its anchor's page, whatever the room. Page 2 is empty in
    foot-5x8 and huge-top, and in foot-5x8-next-busy page 2's own balloons stand at their anchors as usual.
  - **The band:** a stack is kept within the text area's band, the top margin to the bottom margin, give or take
    1.9 page units (paper y 148.8 to 644.2 on this page).
  - **Moved up:** when balloons stacked down from their anchors would pass the band's foot, the stack is pushed up
    until its last box ends there, and keeps its full text.
    - foot-5x8: five 8-line balloons for lines 39 to 43 run from y 327.5 to 644.2, the first 266pt above its anchor.
    - foot-1x40: one 40-line balloon on line 41 runs from 322.9 to 644.2.
  - **Shortened:** when the stack still doesn't fit with its top at the band's top, balloons from the end of the
    stack are cut to one line, the label and as many words as fit. A small white box with a black 0.192 stroke,
    11.1 x 8.6, holds "..." in Segoe UI 9pt (scaled) at the box's right end.
    - line-30: 30 one-line comments on line 22; the first 11 stand whole above the anchor (from 148.8), the other
      19 are cut, from the anchor's line down to 644.2.
  - **A balloon taller than the band** is cut to the band, with the same "..." box at its foot.
    - huge-top: about 120 lines on line 1 run from the anchor's top (150.3) to 638.7, showing 425 of 840 tokens.
  - **Past the band:** when even one-line balloons don't fit the band, the stack takes the page's height.
    - every-line-3: 43 three-line comments, one a line, are all cut to one line and run from 98.1 to 677.0, nearly
      the pane's full height (95.5 to 697.7).
    - What happens beyond the page's height (more than about 44 one-line balloons on a page) is not measured.
  - **Connectors** of a moved or cut stack all start from their anchors' lines and fan out to their boxes.
  For docx4j (D4): placement needs the band, the push up, the cut from the end with the "..." box, and the fall-back
  to the page's height. The first layout's area tree gives what each step needs: anchors' pages and lines, and the
  balloons' heights from their text.

**The 118 read page by page** (2026-12-11, the de-scaled reading of §5; Jason, 16:37: "get started on the parts of
CR-100 which don't depend on the fork in the order you recommend"). `docx4j-layout-fidelity/tools/markup_pane.py`
read every page of gold-n3's 118 goldens against each document's sections:
- **Every page has the pane:** 694 of 694, including a document's pages with no balloon of their own.
- **k is the law on every page:** 694 of 694.
- **Balloons:** 501 labels for 501 `w:commentReference`s, equal in each of the 118.
- **Word scales each section by its own geometry.** 30 of the 118 mix geometries in one document, and each page's
  `k` and top are the law's and the table's for one of the document's sections:
  - 26 have a Letter landscape page among portrait ones; that page takes 232/300 where its portrait pages take 223;
  - 29e129626a is A4 portrait, landscape, portrait: 226 and 244;
  - the rest mix right margins on one paper (54, 72 and 90pt; one has a page at 108pt and 108 at 90).
  Pages are matched to sections by paper size for the orientation mixes, and by right margin alone for the others,
  so the mixes on one paper aren't checked page by page. A page that holds two sections (a continuous break between
  margins) isn't among them; it stays for the probe round (§6, phase 4).
- **An eleventh geometry, and the candidate top law fails on it.** Letter landscape with a 36pt right margin (the
  26 documents' landscape page): k 232/300, the law's, and top 287px, where the candidate law gives 286. The
  measured table gains the row. A refit fits all 11 (P anywhere from 266.23 to 267.84, for example
  `floor((Hpx − Hpx·W/(W − mr + 267))/2 − 0.55)`), but that is still two constants fitted to 11 points, so the table
  stays the safe course and a geometry outside it gets a ConversionReport entry.
- The tops on the 1/300in grid read 0.08 to 0.13px below the grid line on every page; the pane starts just under
  the content's top.

**Bridge round gold-n7: D13's probe round** (2026-12-11; Jason, the same day: "get started on the parts of  CR-100
which don't  depend on the fork in the order you recommend", and D13 as decided). 41 probes `comment-d13-*`
(`Corpus.commentD13Probe`), markup inline, fields not updated, golden.ps1 7d70062a, Word 20440, one Word for the job;
17:09 to 17:13, clean. The controls match gold-w21's glyph for glyph. Archived at
`~/claude-scratch-archive/docx4j/gold-n7-results/`.
- **The scale, in Word's pixels.** k = floor(300·Wpx/(Wpx − mrpx + 1101))/300, with the paper's width and the right
  margin in 300 dpi pixels, rounded (Word's A4 is 2480px, 595.2pt). It holds on all 21 geometries now seen (the 118's
  11 and 10 new: A3, A5, Legal, Tabloid, Letter with 18 and 144pt, A4 with 36 and 108pt, Letter and A4 landscape).
  The points law of §3.5 can't: A4 landscape with a 36pt margin takes 236/300, and no P gives that and A4 with 89.85pt
  at once.
- **The top has no law yet.** The 21 measured tops:
  - Letter: 476, 451, 425, 399, 398, 369, 339, 275px for right margins 18, 36, 54, 70.9, 72, 90, 108, 144pt;
  - A4: 489, 432, 401, 369 for 36, 72, 89.85, 108pt (11900x16840 with 72.45: 431);
  - A4 landscape: 266 (36pt), 232 (72); Letter landscape: 287 (36), 251 (72);
  - A5 393, Legal 506, A3 466, Tabloid 503 (72pt).
  They scatter about ±2px around centring the scaled page, and no law of the forms tried fits all 21. The refit law
  floor((Hpx − Hpx·W/(W − mr + 267))/2 − 0.55) is exact on 19 and 1px off on 2. So the table is the rule, and a
  geometry outside it takes that law with a ConversionReport entry (0.24pt at most where the 21 are a guide).
- **A page holding two sections** takes the first's k and top (sect-continuous-narrow and -wide, both ways), and the
  next page, which starts in the second section, takes the second's (218 and 228): a page is scaled by the section
  owning its first line. A paper change at a section break takes the new paper's (sect-nextpage-a4).
- **Mirror margins, gutters, gutterAtTop:** none moves k, the top or the pane. Every page takes the section's
  `w:right`, an even page of mirrored margins included, so the pane stays where it is and the gap to the text grows.
- **Columns and right-to-left:** nothing changes. The pane stays on the right for a bidi section in Hebrew, and the
  connector runs from the range's end to it as usual.
- **Comments outside the main story get no balloon.** A comment in the header, the footer, a footnote, or a text box
  (written in the drawing's Choice branch only) is drawn nowhere and takes no number: the body's comment beside it is
  [AP1]. Word's re-saves drop those comments altogether. Over deleted text, over inserted text, and with the reference
  itself deleted, the comment gets its balloon.
- **More than a page of one-line balloons** (many-60, many-90): when the one-line stack doesn't fit the band, it runs
  down from 3.41 page units (every-line-3's start) one box under another, past the paper's foot. Word draws a box
  while its top is on the paper and its text while its top is within the pane: 52 boxes, 45 with text, in both. The
  other 8 and 38 are drawn nowhere. So §3.5's "takes the page's height" was the same rule seen with 43 balloons.
- **The range's tint** covers the font's single-spaced height from the line's top, not the line box: 13.92 page units
  for 12pt Liberation Serif at 1.15 and at double spacing alike; 27.6 where a 24pt run is on the line; the full line
  box only under exact spacing (24.0 for exact 24pt).
- **The balloon text's size** is BalloonText's, rounded to Word's 1/300in grid, then scaled: 9pt -> 38px -> 6.936 on
  paper; 14pt -> 10.584; 7pt -> 5.304 (Arial 11pt -> 46px -> 8.4). CommentText's size and the document default's change
  nothing.
- **Inks follow the Word session, on Windows too.** The job's one Word met Bob (a deletion) before Alice in its first
  document, and Alice was 0078D4 (slot 2) in every later probe, even alone. In ink-order (comments.xml Bob, Carol,
  Alice, Dave; the body Alice, Carol, Bob, Dave) the inks went Bob D13438, Alice 0078D4, Carol 498205, Dave CC3595,
  slot 3 having gone to an author I can't place. So a golden's inks depend on the documents the same Word opened
  before it, as WD-012's fonts do. docx4j assigns them as a fresh Word would. Whether a fresh Word gives revision
  authors their slots before comment authors, or takes the body's order, is open; it needs a one-document job.
  The numbering does follow the body: ink-order's labels are [AP1] [CP2] [BP3] [DP4].
- **"Deleted Cells" and "Inserted Cells"** balloons (and the pane) come with a `w:cellDel` or `w:cellIns` that has a
  `w:tcPrChange` beside it; a `w:tcPrChange` alone brings neither, and gold-n3's plain cellDel and cellIns brought
  neither. The boxes are in their own colours (stroke EF70BC for deleted, 70B7ED for inserted), labelled in Segoe UI
  Bold at 6.84.

**Balloon lines by face (bridge round gold-n8, 2026-12-12; Jason: "do the word probe").** 18 probes `comment-stack-*`
(Corpus.commentStackProbe): three pages, each with a stack on its first line of 24 one-line balloons, 12 of about two
lines and 6 of about five. They vary the document defaults' face (Aptos, Calibri, Times New Roman, Arial, Cambria) on
Letter and A4, BalloonText's face (Arial, Times New Roman, Tahoma 8pt) over Aptos or Calibri, where the text's face
comes from (Normal, CommentText, the comment's runs) and the comment runs' size. Word 20440; the controls match
gold-n7's glyph for glyph. Read with `stackread.py` and fitted with `fit.py` (archived in
`~/claude-scratch-archive/docx4j/cr100/step2c-n8/`). In page units, at BalloonText's own size S (9pt, not the 9.12
drawn; Tahoma's 8):
- **The first line** is the greater of the label's ascent and the text's (each with its face's external leading:
  Word's usWin box, or the typo box for Aptos), plus the text's descent. The label's descent never counts: Segoe UI
  over Times New Roman makes a shorter box than over Calibri, and an Arial, Times New Roman or Tahoma label over
  Calibri or Aptos adds nothing to the text's own line.
- **Later lines** are the text face's single line at S: Calibri and Aptos 1.2207 S (8.349 on paper at k 0.76), Times
  New Roman and Arial 1.1499 S, Cambria 1.1724 S. 2c's "1.204 x the size drawn" was this for Aptos.
- **The pitch** is 5.515 plus those lines: the mean over all 42 stacks, sd 0.011 (5.500 to 5.546), on Letter and A4
  alike. One-line stacks give 5.500 to 5.509, and longer balloons about 0.005 more a line. The box is the pitch less
  the gap. Letter draws 4.03 plus the lines, with gaps of 1.12 on paper. A4 at k 226 draws 4.27 plus the lines, its
  gap that much shorter: 0.93, as on the 118's A4 pages (32 gaps). The tops don't depend on it.
- **Whole units:** every gap and box height is a whole number of 1/300in units in page units, before the scale. Gaps
  are 6 on Letter at k 228 and 5 on A4 at k 226 (7 and 6 where the rounding falls so). Identical one-line boxes
  alternate 67 and 68 on Letter (68 and 69 on A4), positions rounded from a fractional pitch. Whether the gap is 6 or
  5 depends on the printer's grid: on a 600 dpi printer, Letter and A4 draw the same gap (gold-p1, below).
- **One-line boxes on Letter:** Segoe UI over Aptos 12.380, over Calibri 12.279 (the 118's 12.30), over Times New
  Roman 11.952, over Arial 11.860, over Cambria 11.966. An Arial or Times New Roman label over either 11.409; Tahoma
  8pt over Calibri 10.775.
- **The first baseline** stands 2.22 below the box's top plus the first line's ascent (mean). It goes with the text's
  face, the same on both papers: Aptos and Arial 2.11, Calibri and Times New Roman 2.28, Cambria 2.33.
- **The text's face is the comment's:** CommentText's, through its chain to Normal and the document's defaults (from-
  normal and from-commenttext are Calibri over Aptos defaults), and a run's own (from-run). Its size stays
  BalloonText's: runs at 16pt are drawn at 6.936 like the rest (run-size).

**The printer (bridge round gold-p1, 2026-12-12; Jason: "yes and yes", to a round that cuts these probes on another
printer).**
- **The cuts:**
  - gold-n8's 18 stack probes and gold-n4's 8 foot probes, byte for byte, cut again with Microsoft Print to PDF as
    Windows' default printer. It is 600 dpi, against the C2255's 300, and its default paper is Letter.
  - 14 body probes with markup off, cut on both printers.
  - The C2255 was then restored. gold-n8's controls matched glyph for glyph. Word 20440.
- **Tools:** `pane.py`, `footcmp.py` and `stackread.py`, archived in `~/claude-scratch-archive/docx4j/cr100/printer/`.

Word lays the markup out in page units, which the printer doesn't change, and draws it on the printer's grid:
- **The same on both printers:**
  - every box's lines;
  - in the foot probes, the boxes, the words and the "..." boxes (line-30's 30 balloons, 19 of them cut);
  - the stacks' tops in page units, within 0.21 across all 756 boxes;
  - the one-line pitch (17.63 page units), the line pitch and the first baseline.
- **The scale** is a whole number of the printer's pixels.
  - Letter with 1in margins takes 455/600 (0.7583) on Print to PDF, where the C2255 takes 228/300 (456/600).
  - A4 with 72pt takes 452/600, which is the C2255's 226/300.
  - §3.5's law, `floor(300·Wpx/(Wpx − mrpx + 1101))/300`, would give 456 for Letter at 600 dpi, with its 1101
    doubled to 2202. Both pages need the constant in (2210.5, 2224.4] at 600 dpi.
  - So §3.5's table of 21 geometries holds for the C2255 only.
  - Near the band's foot, the smaller scale draws boxes up to 1.5 higher on paper.
- **The text's drawn size** is BalloonText's, rounded to the printer's pixels: 9pt is drawn at 9.0 (75px at 600),
  where the C2255 draws 9.12 (38px). The layout still uses 9.
- **The gap is the printer's rounding.**
  - Print to PDF: 0.84 on paper on both papers (sd 0.04; 507 gaps on Letter, 195 on A4).
  - The C2255: 1.12 on Letter and 0.94 on A4.
  - The box bottoms move with the gap; the tops don't.
- **The body text, outside this CR, for the fidelity work:**
  - Print to PDF matches the Apeos (600 dpi, the September cuts) to 0.03pt on all 19,151 words.
  - Against the C2255, every line breaks at the same word, and no line moves 0.5pt or more.
  - Font sizes and the page's width are in the printer's pixels too: A4 is 595.32 at 600 dpi, and 595.2 or 595.44
    at 300.
  - Two of the 14 probes end in a paragraph that holds only a page break. Both now gain a blank last page, on both
    printers, which the October cuts don't have. It comes from Word's build, not the printer. The October cuts were
    on 2609; Microsoft has since rolled Windows 10 back to 2608, where such a document ends on a blank page (bridge
    round gold-b1; the Enterprise fidelity register's lead of 2026-12-12).

**Balloon text in mixed faces and forms (bridge round gold-n9, 2026-12-12; Jason: "Bugs + full run model
(Recommended)", after Fable's code review, and "Run all 13" at the VM).**
- **The probes:** 13 `comment-mix-*` (Corpus.commentMixProbe). Letter, Times New Roman defaults, Segoe UI 9pt labels
  except where stated. Each probe has a stack of six three-paragraph balloons and a stack of twelve one-paragraph
  balloons.
- **The run:** Word 20440 on the C2255. The controls match gold-n8's and gold-p1's glyph for glyph.
- **Tools:** `stackread.py`, `pane.py` and `footcmp.py`, archived in `~/claude-scratch-archive/docx4j/cr100/printer/`
  and `step2c-n8/`.

What Word does:
- **A line is as tall as the faces on it: the greatest ascent and the greatest descent, at the style's size.**
  - A Verdana word on the second or last line raises that line only, by Verdana's ascent over Times New Roman's:
    8.37 on paper from the line above, where Times New Roman alone gives 7.85. The box grows 0.49.
  - On the first line, the Segoe UI label is the taller anyway, so a Verdana word there changes nothing.
  - verdana-115 (115a9fa36c's shape: a Tahoma 8pt label, every run Verdana at 12pt) pitches its lines at exactly
    Verdana's single line at 8pt, 7.392 on paper.
- **A paragraph mark's face doesn't count on a line with text** (mark: Verdana marks, Times New Roman text, the
  same boxes as plain text).
- **A w:br breaks the line.** A field draws its result, not its instruction.
- **Localised style ids:** Word finds the comment styles by their names. Kommentartext (Cambria) and Sprechblasentext
  (Tahoma 8pt) are drawn as CommentText and BalloonText would be.
- **A tab is drawn 5.34 on paper,** where a space is 1.82 and the next default stop would be further. Its rule is
  open; docx4j draws a tab as a space.
- **A long token breaks by character:** 150 characters without a space take three lines after the line holding
  "C2.1".
- **Right-to-left text:** a Hebrew comment in a bidi paragraph is set right to left, with the label at the line's
  right. Its runs are drawn at the comment text style's complex-script size (10pt; 7.68 on paper), not
  BalloonText's 9pt, and its lines are 8.88 on paper apart. Not modelled.
- **Right margins of 4in and 5in** (rm-288, rm-360), past the scale law's range, which would give k over 1:
  - Word draws the page at full size: k 1, with the content at the paper's top-left.
  - The pane runs from 7.08 into the margin to 0.24 past the paper's right edge, and the boxes widen with it: 24.02
    inside the pane, to 609.36 on Letter, 2.64 short of the paper's edge (2.88 short of the pane's).
  - docx4j holds k at 1 and reports it (`render.comments.scale_clamped`). Since 2026-12-12 it widens the boxes to 2.64
    short of the page's edge too (§6, phase 5's second follow-up). Whether Word lays a balloon's text out wider there
    is unmeasured: the probes' lines are short.

**Inks, tints and the faded form, read off gold-n3's PDFs of the 118 (2026-12-12, phase 3's audit; tools
`~/claude-scratch-archive/docx4j/cr100/step3/`).** Colours in Windows' own HLS, whose channels run 0 to 240
(`ColorRGBToHLS`, `ColorHLSToRGB`):
- **A tint is its ink at lightness 220,** the hue and saturation kept: all 17 inks seen, exactly.
- **The faded form** moves a colour's lightness three quarters of the way to 240, rounded down:
  L' = floor(L + (240 − L) · 3/4). The hue and saturation are kept. This is exact for every faded colour seen, 21 in
  all: the box's stroke (the ink) and fill (the tint), black text (BFBFBF), and a run's own colour (0563C1 to
  B3D8FD). The connector fades with the box. The brackets keep the full ink.
- **A run's colour is drawn in the balloon:** a Hyperlink-styled run in 0563C1, a run in 222222.
- **Inks Word for Windows draws** beyond the 10 of §3.2: 750B1C, 005B70, B146C2, 69797E, 881798, 5D5A58, 7160E8,
  CA5010 (that last read from its faded form alone), and the empty author's 605E5C (below). gold-n10 gave their order.
- **Who takes a slot.** The 118 ran in 6 Words, each opening its documents in turn. Replaying each Word's documents:
  - counting the revisions' authors with the comments' in body order, the first slot is D13438 on 83 of 83
    balloons;
  - counting comment authors alone, it is D13438 on 52 and 0078D4 on 14.
  So a revision's author takes a slot. The later slots don't settle that way, because the order within a document
  isn't known. gold-n10 settled it (below).
- **The empty author** takes 605E5C, with the tint EAEAEA, in 5 documents across 2 Words, at different slot counts:
  a fixed ink, not a slot.
- **"Name [2]"** (Word's suffix for a second identity under one name, as its people part shows) takes Name's ink: in
  409867707c, Emma Kelley and Emma Kelley [2]; in ed0aa93b58, Arthur Souza Rodrigues [2] took the ink Arthur Souza
  Rodrigues had in that Word. Both have a people part; without one it is an author of its own (gold-n10).
- **A range ending straight after a table** keeps its "[" and its tint, from its start to the table's end, though
  its balloon stands on its start (cell-to-body, cell-to-next-first, cell-to-next-after-bookmark,
  before-to-body-after-table). Over a reply's range, the dead parent's tint is drawn (cell-to-body-reply).
- **Resolved threads** in the 118 have every comment resolved (d2b26d3d09: 6 of 6). A thread resolved in part is
  for gold-n10.

**Inks, threads and runs in a fresh Word (bridge round gold-n10, 2026-12-12; Jason: "Gaps + probe round
(Recommended)").**
- **The round:** 7 probes `comment-ink-*` (`Corpus.commentInkProbe`), each a job of its own, so each opened in a fresh
  Word. Word 20440 on the C2255; 16:30 to 16:39 AEDT. The controls match gold-n9's glyph for glyph.
- **Tools:** read with `n10read.py` and `audit3.py` (`~/claude-scratch-archive/docx4j/cr100/step3/`). Results are archived at
  `~/claude-scratch-archive/docx4j/gold-n10-results/`.

What Word does:
- **The palette** (palette, 30 authors): 20 inks, then the first again. D13438, 0078D4, 5C2E91, 498205, CC3595,
  7160E8, 038387, 6D5700, CF0F1F, 4E6AED, B146C2, 394146, 0B6A0B, CA5010, 750B1C, 5D5A58, 881798, 69797E, 005B70,
  8E562E. It parts from the Mac's (§3.2) at the sixth. Each tint is its ink at lightness 220: 21 inks now, exact.
- **The slots** (revisions, part-order):
  - The main document's revision authors come first, in body order: insertion, deletion and formatting authors took
    slots 1 to 4, a comment's author written before the fourth's insertion included.
  - The comment authors come next, in the comments part's order, not the body's: comments.xml listing Carol, Bob,
    Alice gave Carol D13438 and Alice 5C2E91. The labels still follow the body's references ([AP1] for Alice).
  - In the body, the inline revision marks are drawn in their authors' inks too (D13438, 0078D4, 498205). docx4j's
    inline marks (17.3.9) are blue and red: outside this CR.
- **Names** (names, names-people):
  - The empty author takes 605E5C and no slot.
  - Without a people part, every spelling is an author of its own: "Erin Probe [2]", "Finn Probe [3]" and
    "erin probe" each took a slot.
  - With one, a name less its " [n]" suffix, in any case, is one author's: all three took the first spelling's ink.
  - A spelling in another case still used up a slot: Gail Probe, met after "erin probe", took the 4th ink, not the
    3rd. That rule is fitted to this one probe.
- **A thread is resolved by its first comment** (resolved-mix):
  - A resolved parent fades its open reply.
  - A resolved reply under an open parent is drawn open.
  - So a reply's own flag counts for nothing.
- **Runs in the balloon** (resolved-mix):
  - **Colour:** each run's colour is drawn, a theme colour through the document's theme. The Hyperlink style
    (`w:themeColor="hyperlink"`, value 0563C1) drew 467886, the probe's theme's.
  - **Underline:** drawn, in the run's colour.
  - **Highlight:** drawn, and not faded.
  - **Resolved:** faded by the same rule: FF0000 to FFBFBF, 467886 to CDDFE4, 00B050 to AAFFD0. That makes 24 faded
    colours, all exact.
- **Overlapping tints** (overlap) are drawn as a stack:
  - A range starting where another's tint shows leaves that tint.
  - Any range's end shows the tint of the latest-started range still open.
  - Ranges starting at one place are taken in the comments' order.
  - Three ranges nested: the outer's tint shows to the innermost's end, then the middle's, then the outer's.
  - Two crossing: the first's, then the second's after the first ends.
  - A resolved range around an open one: the faded outer tint throughout.
- **A reply is drawn over its parent's range** (overlap d): its brackets and its connector are the parent's, though
  its own range runs further.
- **Word's re-save** writes comments.xml in the body's order and leaves a case variant out of the people part. So a
  re-save's inks can differ from its original's golden, and these probes are compared against their originals.

### 3.6 Word for Mac 16.115.3 on the same probes (2026-12-11)

Jason: "see what Word on the Mac does with some same documents".

**The run:**
- **Probes:** gold-n3's 27 and gold-n4's 8, byte-identical. These are purpose-built inputs; corpus documents never
  go to the Mac (`word_for_mac_automation.md` §7).
- **Machine and driver:** Word for Mac 16.115.3 (16.115.26112915), driven over ssh by docx4j's own exporter
  `mac_pdf_batch.py`. Bundle `mac-cr100.tar.gz`, sha256 58622841824931c4985f920cc9826d9ab5c3cd33be36dd5da81a64af31ffae8e.
- **Per document:** open; set the window's view as the Windows goldens set theirs (revisions and comments shown, final,
  revisions inline); save as PDF. Word read the settings back as set.
- **Result:** 35 of 35 PDFs, 14:45 to 14:46 AEDT. Archived at `~/claude-scratch-archive/docx4j/cr100-mac-run1/`.
- **Font:** the Mac has no Liberation Serif, so the body is set in Times New Roman. Line breaks differ slightly; none
  of the readings below depends on them.

**As on Windows (§3.5):**
- **Liveness:** every referenced comment gets a balloon. That includes dead-body, dead-first and reply-dead-parent.
  So §3.2's liveness rule is not reproduced on 16.115.3 for these shapes, though it fitted 151 of 151 of the bench's
  documents on 16.114.
  - **What may explain it:** the corpus documents the bench drew without a pane have a different shape from these
    probes. Their ranges start inside a table cell and end at body level after the table. 04a44a5b5d and
    df097720f7 both do this, with a reply on the dead parent. The probes' dead ranges only end between paragraphs.
  - **Settling it** needs a further probe set, run on both Macs' and Windows' Word: ranges across a table.
- **No pane:** none, rows and format-change get no pane.
- **Threads:** replies are keyed by the last paragraph's paraId.
- **Resolved comments:** faded, with text grey 0.749.
- **Balloon text:** the label is bold in BalloonText's face, and the comment's text is in the document's default face.
- **Page foot:** the same push-up to the text area's band and the same cutting to one line. foot-5x8: five whole
  balloons, 327.6 to 639.0.

**Unlike Windows:**
- **Scale and position:** §3.2's laws hold, and the measured tops match jubarte's table.
  - Letter: 215, 224 and 229/300 for right margins of 0.5, 1 and 1.25in, with tops 469, 416 and 388px.
  - A4: 223/300, top 452px.
  - A4 landscape: 241/300, top 244px.
  - The content starts at x 0.96.
  - The pane is exactly k·H tall.
- **The pane:** 259.4 page units wide, not the 257.3 §3.2 gives (193.71 on paper on Letter at 224/300), and it ends
  inside the paper (x 603.07).
- **Plain inserted or deleted cells** (cell-ins, cell-del) bring the pane and a balloon, "Inserted Cells" (ink 70B7ED)
  or "Deleted Cells" (EF70BC), from a mark at the cell. Windows brings neither. (Corrected 2026-12-12: first read as
  the pane with no balloon, as §3.2 says.) D3 (a) leaves these out on both targets.
- **The label's face:** where BalloonText is unset, Times New Roman, as §3.2 says; Windows uses Segoe UI.
- **A reply's label:** "[BP1R2]" (the thread's number, R, the place in the thread); Windows writes "[BP2R1]"
  (its own number, R, the parent's).
- **Inks:** in authors, the first author took 498205, then CC3595, 7160E8 and 038387. Windows, with a fresh Word for
  each job, gave D13438, 0078D4, 5C2E91 and 498205. The Mac's Word was not fresh (earlier runs had other authors), so
  this fits §3.2's finding that ink slots follow the Word session. Tints are the inks' as on Windows.
- **Cut balloons are kept:**
  - Each cut balloon ends "... [n]". The PDF then gains pages, A4 (the Mac's own paper, not the document's Letter),
    one entry for each cut comment: "Page 1: [n] Commented [AP30]", the author, the date ("11/12/2026 00:00:00",
    the stored UTC time in the Mac's d/m/y locale), and the comment's full text.
  - every-line-3 gains 5 pages, line-30 2, and huge-top 2 (its balloon cut at 425 of 840 tokens on page 1, as on
    Windows).
  - Windows draws "..." and loses the rest.
  - The numbering follows the cutting: in line-30 [1] is AP30, the stack's end; in every-line-3, where all are cut,
    [1] is AP1.

### 3.7 Ranges across a table, on both (2026-12-11)

Jason: "then do the follow-up tests for comment ranges that cross a table, run on Windows and the Mac".

**The runs.** 11 probes, `comment-table-*` (`Corpus.commentTableProbe`), ran:
- on Windows as bridge round gold-n5 (Word 16.0.20326.20440, controls as gold-w21's);
- on the Mac as cr100-mac-run2 (Word for Mac 16.115.3; bundle sha256 3c352650a2654704e4ee01d1c2e39eafc11dfab525f474f5377b3d1c49d6a70c).
Archived at `~/claude-scratch-archive/docx4j/gold-n5-results/` and `cr100-mac-run2/`.

| Probe: where the range starts and ends | Windows | Mac |
|---|---|---|
| cell-to-body: a cell; body level after the table | balloon | **none, no pane** |
| cell-to-body-reply: the same, with a reply | both | **none, no pane** |
| corpus-shape: the corpus documents' shape (shaded row, a reply, a page break after the references) | both | **none, no pane** |
| before-to-body-after-table: before the table; body level after it | balloon | **none, no pane** |
| cell-to-next-first: a cell; first in the paragraph after the table | balloon | **none, no pane** |
| cell-to-next-after-bookmark: a cell; after only a bookmark start in that paragraph | balloon | **none, no pane** |
| cell-to-next-text: a cell; after text in the paragraph after the table | balloon | balloon |
| before-to-cell: before the table; in a cell after text | balloon | balloon |
| before-to-cell-level: before the table; at cell level after the cell's paragraph | balloon | balloon |
| cell-to-cell: one cell; the next | balloon | balloon |
| body-control: a paragraph; body level between paragraphs, no table | balloon | balloon |

**The rules:**
- **Windows:** every referenced comment gets a balloon (§3.5 holds).
- **The Mac:** a comment whose range ends straight after a table gets none, and neither do its replies. "Straight
  after" means with nothing between the table's end and the range's end but other range or bookmark starts: at body
  level, or first in the next paragraph. A document whose only comments are of this kind gets no pane.

**What this settles:**
- §3.2's Mac liveness rule held for the bench's documents (151 of 151) because their dead ends follow tables:
  04a44a5b5d and df097720f7 are corpus-shape.
- Read as "a range end at body level, or first in its paragraph, is dead", the rule is too broad. A dead end that
  doesn't follow a table is drawn: body-control here, and gold-n3's dead-body and dead-first on 16.115.3.
- So the `mac` target (D7) would have taken this narrower rule, not §3.2's wording. Superseded by D10: the Mac's
  missing comments are a defect (WD-013), and docx4j draws them on both targets.
- **On Windows,** Word's re-save moves a body-level end after the table to the start of the next paragraph
  (cell-to-body, before-to-body-after-table, corpus-shape).

**Checked against the corpus** (2026-12-11, scratchpad `cr100/macrule.py`):
- **The rule:** no balloon for a range that ends straight after a table, nor for a reply to such a comment (replies
  matched through the last paragraph's paraId).
- **Agreement:** it predicts the bench's Mac label count exactly for 117 of the 118 commented documents: 340
  predicted against 338 counted. Windows draws all 501.
- **The one miss, bf8e56b2fc_r3_keep_4_5_296_297:**
  - Comment 296 and its reply 297 get no balloon on the bench's Mac, though no table precedes the end.
  - The range runs from mid-paragraph in a ListBullet paragraph to body level after that paragraph, and the
    reference opens a Heading1 paragraph.
  - It is the corpus's only range ending at body level between two paragraphs. The probe body-control, of that
    kind, is drawn on 16.115.3.
  - So either the build (the bench's 16.114/16.115.1 against 16.115.3) or something in that shape decides it.
  - **Probed 2026-12-11** (Jason: "run the probe copying bf8e56b2fc's shape on both platforms"): 8 probes,
    `comment-shape-*` (`Corpus.commentShapeProbe`), each changing one thing from the shape (made-up words):
    - exact; exact-no-reply; exact-not-last; plain-p1 (not a list item); plain-ref (not a heading);
    - whole-p1 (the ranges start at the paragraph's start); minimal-last; body-control.
    - Windows: bridge round gold-n6, Word 16.0.20326.20440, controls as gold-w21's.
    - Mac: run cr100-mac-run3, Word for Mac 16.115.3; bundle sha256
      284cccd11960c4a01fdb3f2346ffdbfedea7ae8defd038ebe22eab185ad73703; 15:58:39 to 15:58:52 AEDT.
    - **Both draw every comment in all 8, with the pane:** [AP1] and the reply, labelled per platform ([AP2R1] on
      Windows, [AP1R2] on the Mac).
  - **So the shape alone doesn't decide it on 16.115.3.** What remains is the build (the bench's 16.114 or 16.115.1
    against 16.115.3), or something in the real document the copy left out: the tracked move just before, the
    comments' other parts (commentsIds, commentsExtensible, people), the document's styles and settings. Only the
    document itself, or a copy of it with its text replaced, run on the Mac, would tell. A copy of a corpus
    document is Jason's call under the Mac rules (purpose-built inputs only).
  - **The document itself, text replaced, on the Mac** (2026-12-11; Jason: "run the text-replaced copy of bf8e56b2fc
    on the Mac - use our anonymizer?"):
    - **The copy:** made by docx4j's anonymiser (`AnonymizeCli`, STRICT: clean, verified, no leaks). It is identical
      to the original in its body's structure tokens: paragraphs, tables, the comment markers, moves and
      insertions, list and heading styles. Its commentsExtended links are the same.
    - **What changed:** the text is scrambled, the author is "Author 1", and the customXml parts are removed.
    - **The run:** cr100-mac-run4; Word for Mac 16.115.3; bundle sha256
      6087aa7dfbf521dbccb4b5beae2225498d2062d89554fb81cd178056b6823120; 16:02:10 to 16:02:12 AEDT.
    - **Result:** it draws comment 296 and its reply 297. Comments 4 and 5, whose range ends straight after a table,
      get none, as the rule says.
    - **So the miss is the Mac's build, as far as can be told.** The bench's PDF, from 16.114 or 16.115.1, drew
      neither 296 nor 297. 16.115.3 draws both, in a copy that differs only in text, names and customXml.
    - **What this suggests:** the bench's broader wording ("at body level, or first in its paragraph") may well have
      been the earlier build's rule. On 16.115.3 only an end straight after a table is dead. Of the 118 commented
      documents, only bf8e56b2fc tells the two apart.
    - The `mac` target doesn't replicate either build's rule (D10): the missing comments are WD-013, a defect.
- **Deleted cells with a `w:tcPrChange`:** the bench's Mac PDF of 32328b55db has the same three "Deleted Cells"
  balloons as Windows, so both draw them. Plain cell marks differ (Mac: the pane only; Windows: nothing; §3.6).

### 3.8 Word for Mac against Windows, phase 5's audit (2026-12-12)

Jason, 2026-12-12: "do phase 5". Read with `~/claude-scratch-archive/docx4j/cr100/step5/` (`mread.py` reads either
Word's PDF into page units, the Mac's stroke widths through its transform; `mcompare.py`, `geo.py`, `inks.py`,
`appx.py`).

**The runs:**
- Mac runs 1 to 3 (§3.6, §3.7): the 54 probes.
- **Mac run 5** (Jason: "Yes, run them (Recommended)"; Word for Mac 16.115.3; bundle sha256
  d68b5f18b24f5a48b3ed81d57321f6ed9b8745e6fde29ffa4db14dc836193fd7):
  - gold-n7's 41, gold-n8's 18 and gold-n9's 13 probes, 17:25 to 17:27 AEDT, in the Word that had been running since
    2026-12-04. It reported 115 unnamed windows, so the driver wouldn't quit it.
  - gold-n10's 7, 17:44 AEDT, each in a newly launched Word (Jason: "yes, quit Word on the Mac").
- **Mac runs 6 and 7:** the appended pages' probes, `comment-appendix-*` (`Corpus.commentAppendixProbe`, Mac only;
  Jason: "Yes, run them (Recommended)"), 17:49 and 17:51 AEDT, each in one newly launched Word. Run 7 re-ran threads
  and dates with their comments under test two lines long: the Mac cuts only a balloon longer than a line, so run 6's
  one-line ones weren't cut. Bundles: run 6 sha256 8a3b207240ad3a81805de8a1004de16c7c578ec1f5cadf40805838f85fc55ba3,
  run 7 c1933b1bf7391a02807e4eb6bc035c333dc80eaca2003c83ed5bba6e51b8d42d.
- Archived at `~/claude-scratch-archive/docx4j/cr100-mac-run5/` to `-run7/`.

**The layout is Windows'.** In page units, 1462 boxes over the 54 and gold-n7 to gold-n9 against Windows' goldens:
- the same lines in 1448 (the other 14 are in many-60 and many-90, below);
- the box's left within 0.03; the first baseline and the line pitch the same, median differences under 0.01 (gold-n8's
  faces included; the cut boxes and balloontext-unset's Times New Roman label apart);
- the top above its anchor line's baseline, the stack's pitch, the band, the push-up and the cuts the same (tops
  within 0.23).

**The drawing differs** (page units; the Mac draws on a grid of 0.24 page units, 1/300in before the scale):
- the box's corners 6.00 (Windows 2.88), its right edge 257.04 (256.89), its stroke 0.48;
- the box 0.47 taller at its foot on Letter, 0.23 on A4, its gap below that much less, so the pitch is Windows';
- the connector 0.24 wide, dashed 0.72 on and 0.72 off (Windows 0.253 and 0.253), its knee 2.28 left of the pane
  and 6.12 below the box's top (2.41 and 6.00);
- the brackets one path each, the bar half a unit outside the tint, with serifs one unit by one at the foot and one by
  two at the head (Windows: separate strokes, serifs 0.47);
- the cut box reads "... [n]" in BalloonText's face at its size (9.0), as wide as its text (left at 229.44 for one
  digit, 224.64 for two), 11.76 tall (Windows' "..." box 11.28);
- the label's face where BalloonText is unset: Times New Roman (§3.6);
- a reply's label: the thread's number, R, its place in the thread ([BP1R2]; §3.6).

**The page's geometry:**
- **The scale:** §3.2's law holds on all 13 geometries seen, gold-n7's A3, A5, Legal, Tabloid and landscapes
  included.
- **The top:** jubarte's law is one 1/300in unit off on 5 of them, so it takes a measured table, as Windows' does:
  A3 241/487, A4 landscape with 0.5in 233/277, A4 with 1.5in 233/390, A4 with 0.5in 213/509, Letter with 0.25in
  210/493.
- **The content's x isn't a constant 0.96.** It is `0.24 · floor(14 · (300 − k300) / k300)` on all 13 scales:
  - 1.44 at 201 and 210;
  - 1.20 at 213 and 215;
  - 0.96 at 223 to 233;
  - 0.72 at 238 to 246;
  - 0 at 296.
  Letter with a 0.5in right margin and A4 landscape, both among the 54, are two that differ from 0.96.
- **Past the law's range** (gold-n9's rm-288 and rm-360):
  - the Mac holds the scale at `floor(300 · (W − 8.16) / W)`, 296/300 on Letter, not Windows' 1;
  - the content at x 0, its top by jubarte's law with that scale (24 units);
  - the pane from its usual left (W − mr + 6.96 on Letter) to the scaled page's right edge, the boxes widened with
    it to 2.64 short of that edge in page units: 2539 units, 609.36, on Letter, where Windows' end too.
- **The pane's width** is 259.4 page units from 29.4 units into the margin, its right edge rounded to the grid:
  `round((W − mr)·300/72 + 29.4 + 259.4/0.24)` units. That is 1081 units from its left (`ceil(... + 29)`) on 16 of
  the 17 geometries seen, and 1080 on A5, whose (W − mr)·300/72 is 1448.125 (1478 to 2558 units). The four fractions
  seen (0, 0.125, 0.417, 0.917) allow that constant anywhere from 1110.08 to 1110.37; 259.4 wide gives 1110.23.
- **A page holding two sections,** as on Windows (§3.5): the first section's scale on the page holding both, the
  second's on the next page, which starts in it (sect-continuous-narrow 224 then 215, -wide 215 then 224).
- **Mirror margins and gutters,** as on Windows: every page takes the section's `w:right` (mirror and mirror-gutter).
- **More than about 44 one-line balloons** (gold-n7's many-60 and many-90): the Mac draws every box, with its text,
  down past the pane's foot to the paper's; Windows draws a box's text only within the pane and stops at the paper's
  foot. The Mac's "[n]" there pairs up crosswise (AP43 [44], AP44 [43]).

**Inks are Windows'.** gold-n10's 7 probes, each in a newly launched Word: every box's stroke, fill and text colour
on the Mac is Windows' (74 boxes). That covers the 30-author palette, revision authors' slots, the people part's
names, the fades by thread and run colours. So the Mac's palette is Windows' 20 inks; jubarte's list of 10 (§3.2) was
the inks seen, not an order. Only the labels differ, as the Mac numbers threads.

**The appended pages** (§3.6; the probes of gold-n4 and gold-n7 and runs 6 and 7):
- **Which comments:** one entry for each cut balloon. A balloon of one line is never cut, so it gets none (nor an
  empty comment).
- **Paper:** A4 portrait, 1in margins, whatever the document's paper, orientation and margins (a4 and
  landscape-margins).
- **Order and numbering:**
  - page by page, and on each page from the stack's end upwards: line-30's [1] is AP30;
  - n runs on across pages: pages' second stack starts at [20], headed "Page 2:".
- **An entry:**
  - **The heading** is a paragraph in BalloonText's face, bold, at its size snapped (Segoe UI 9.12; Arial 10pt gives
    10.08). It reads "Page p: [n] Commented [label]", then the author on a centre tab at the text's middle, then the
    date on a right tab at the margin.
  - **The heading's box:** shaded with the author's tint and bordered in their ink, 0.48 at the top and left, 1.44 at
    the right and foot (a shadowed border). A resolved comment isn't faded there.
  - **The date** reads dd/mm/yyyy hh:mm:00: the stored time with no time-zone conversion, the seconds always 00, a
    time without a zone printed as stored; no w:date, none.
  - **The label:** with no initials, "Commented [16]".
  - **The text:** the comment's paragraphs as they are formatted, at their own sizes snapped (CommentText's 10pt is
    10.08 and Arial 12pt is 12.00; the 14pt run is 13.92; bold, italic, Courier New), from 16.8 below the heading's
    baseline.
  - **The spacer:** an empty paragraph in BalloonText's face at 4.56, then the next entry 12.0 lower.
- **Long entries:** an entry splits across pages, and an entry longer than a page carries on (huge-top, long).
- **Inks** follow the Word session's slots, as the balloons' do.

### 3.9 Revision marks and change bars, on both (phase 7; bridge round gold-n11 and run mac-run1, 2026-12-14)

**The round** (Jason: "start building CR-100 phase 7"):
- 17 probes `revision-mark-*` (`Corpus.revisionMarkProbe`), each a job of its own, so each opened in a newly launched
  Word. Letter, 1in margins, Liberation Serif 12pt at 1.15 lines, every case a labelled line.
- **Windows:** bridge round gold-n11, Word 16.0.20326.20440, golden.ps1, markup inline, fields not updated, the C2255
  at 300 dpi. Probes 01 to 13 from its second run (-r2), 14 to 17 from its third (-r3); the controls are gold-n10's.
  Results: `~/claude-scratch-archive/docx4j/gold-n11-results/`.
- **Mac:** Word for Mac 16.115.3, all 17, each in a newly launched Word, `mac_pdf_batch.py`'s view (revisions and
  comments shown, final, revisions inline). Results: `~/claude-scratch-archive/docx4j/cr100-p7-probes/mac-run1/out/`.
- **Tools:** `p7read.py` (each line's runs by colour, every path that isn't white), `cmp.py` (Word's bars and inks
  against a render's) and `sametext.py`, in `~/claude-scratch-archive/docx4j/cr100-p7-probes/tools/`; the reads in
  `read/`.
- Windows' positions carry its device offset (MW-002: +0.024pt right, about +0.012 down, 0.03% a line); the Mac's are
  on its 0.24pt grid. Lengths below are the Mac's where the two agree to that.

**The change bar** (the same on both Words unless said):
- **Colour and width:** black, 0.72pt wide, whoever made the change and however many authors changed the line
  (authors-three's L7, three authors: one black bar).
- **x, against the page's margin:** the bar's left edge is the lesser of 36pt and half the margin outside the text.
  | left margin | bar's left edge | probe |
  |---|---|---|
  | 36 (0.5in) | 18.00 | bars-margins S1; bars-mirror's page 2 |
  | 72 (1in) | 36.00 | every 1in probe; bars-margins S3 (landscape) |
  | 108 (1.5in) | 72.00 | bars-facing's page 2 |
  | 144 (2in) | 108.00 | bars-margins S2 |
- **Always the page's margin, never the text's own edge:** a paragraph indented an inch (bars B5), one hanging half an
  inch into the margin (B6, its text starting at the bar), set right (B13), a table's cell and an indented table's
  (table A, D), the second of two columns (bars-columns C2, C3), a footnote, a header and a footer (bars-parts) all
  have their bar at the page's 36.00.
- **Facing pages:** where the document has `w:mirrorMargins` (bars-mirror) or `w:evenAndOddHeaders` (bars-facing), the
  bar is on the page's outside: on pages 1 and 3 right of the text, its left edge half the 0.5in right margin past the
  text's edge (576 + 18 = 594.00 on the Mac, 594.24 on Windows), and on page 2 in the left margin by the rule above.
  With neither setting every page's bar is on the left (bars-page-break, bars-margins).
- **Extent:** each changed line's own height: 15.84 for a 12pt line at 1.15 (97.92 to 113.76 for the line whose
  baseline is at 109.2: the line's top to the next line's top), 14.40 for the footnote's single line, a 24pt line's
  and a double-spaced line's whole height (bars B7, B8).
  - **The paragraph's space after and before are inside it:** the header's changed line, with 10pt after, has a bar
    25.92 tall (35.28 to 61.20), though the change isn't the last thing on the line; bars' B3 and B4, 10pt apart, share
    one bar, and so do B13 and B14, 24pt apart by B14's space before. A changed first line's space before with an
    unchanged paragraph above it is not measured (taken as covered).
  - **Lines that touch share a bar:** lone's L1 and L2 one bar of 31.68; marks' M0 to M5 one of 95.28; bars' B3 to B9
    one of 158.64 (15.84 + 10, 15.84 + 10, 15.84, 15.84, a 24pt line, a double-spaced line, 15.84).
  - **A change inside a paragraph bars its own lines only:** bars' B1, the second line of five: one line; B2, an
    insertion from the second line to the fourth: those three.
  - **Over a page break** (bars-page-break's PB1, nine lines): to the foot of the last line on page 1 (637.44 to
    716.64, five lines) and from the top of page 2's first (72.00 to 135.36, four).
  - **In a table** consecutive changed rows share a bar across the rules between them (table A's inserted row,
    deleted row and two rows with changed cells: one bar).
- **Which lines get one:**
  - a line with inserted, deleted or moved text;
  - the last line of a paragraph whose mark is deleted (marks M5, bars B9) or inserted (M6), and an inserted empty
    paragraph's own line (B10); the paragraph the deleted mark joins has none;
  - the lines of an inserted or deleted row, and the row of an inserted or deleted cell (table B, C);
  - **a formatting change: on the Mac, yes; on Windows, no** (lone-format's bold run and centred paragraph: the Mac
    one bar over both lines, Windows nothing; the same in bars B11 and B12, marks M8 and M9, authors-three's L3,
    empty-author's L3);
  - a comment: none on either (with-comments' L2 to L4).
- **On a page scaled for the pane** (with-comments; table, whose inserted and deleted cells bring the pane) the bar
  is scaled with the page: Windows 27.36 and 0.552 wide (36 x 0.76), the Mac 27.84 and 0.538 (0.96 + 36 x 0.7467).

**The marks' ink on Windows:**
- **Inserted and deleted text** are in their author's ink, an insertion underlined once (a 0.48pt rule, its top 0.72 under
  the baseline) and a deletion struck through once (0.48pt, its top 2.40 above it).
  - A run's own colour gives way (marks M7: a green run inserted or deleted is in the ink).
  - A run already underlined, inserted, has one underline; a run already struck through, deleted, one strike.
- **Moved text is green, 2C6234, whoever moved it** (marks M3, M4, M12, M13, Rev Two's, beside its 0078D4
  insertions): moved away, struck through twice (two 0.48pt rules, their tops 2.88 and 1.92 above the baseline); moved in,
  underlined twice (two 0.24pt rules, their tops 0.48 and 1.68 below it).
- **A paragraph mark's** revision colours only the mark (a space glyph in the ink); nothing is drawn.
- **A formatting change** changes no colour and adds no decoration: the run is bold, the paragraph centred.
- **Inserted and deleted rows:** their text in the ink, underlined or struck; no shading.
- **Inserted and deleted cells:** no shading and no ink in the text; a square about 2.2pt in the cell's top left
  corner (70B7ED inserted, EF70BC deleted), a balloon in the pane in that colour reading "Inserted Cells" or "Deleted
  Cells", and the page scaled for the pane (§3.2a). Both Words.

**The slots on Windows** (each probe in a newly launched Word):
| probe | what it holds | inks |
|---|---|---|
| lone | one author's insertion and deletion | D13438 |
| lone-del | one author, a deletion only | D13438 |
| lone-format | one author, formatting only | no ink drawn |
| authors-two | A deletes, then B inserts | A D13438, B 0078D4 |
| authors-three | A inserts, B deletes, C makes a run bold, then inserts | A D13438, B 0078D4, C 5C2E91 |
| authors-parts | the body's two, a header's, a footer's, a footnote's | Body One D13438, Body Two 0078D4, Head Author 5C2E91, Foot Author 498205, Note Author CC3595 |
| with-comments | Alice inserts and comments, Bob comments, Carol comments then inserts, Dave deletes | marks: Alice D13438, Carol 0078D4, Dave 5C2E91; balloons: Alice D13438, Bob 498205, Carol 0078D4 |
| empty-author | the author "", then Named One | "" 605E5C, Named One D13438 |
- So: a lone author takes the first slot, whatever its change; the body's authors come in body order; the other
  parts' authors come after the body's (header, footer, footnotes: also the order the main part relates them, which
  the probe doesn't tell apart); a comment's author who revises nothing comes after the revision authors, and a
  person's balloon and marks share one ink; the empty author is 605E5C and takes no slot.
- Not measured: whether another part's revision author comes before a comment's author (docx4j: after).

**Word for Mac 16.115.3's marks are all one colour, B5082E:** every author's insertions and deletions, the moves and
the empty author's, in all 17 probes (and in run 5's copy of gold-n10's revisions probe), while its balloons in the
same PDFs take Windows' inks by slot (with-comments: D13438, 498205, 0078D4). Its decorations are Windows' (an
insertion's rule 1.20 under the baseline, a deletion's 3.12 above; moves struck through twice, tops 3.60 and 2.64
above, and underlined twice, 0.72 and 1.92 below). The
bench's oracle, Word for Mac 16.114, drew revision marks in author inks (§6 item 7). Whether 16.115.3's one colour is
its build's rule or that Mac's Track Changes preference isn't known: to read from its preferences.

**Windows against the Mac, as figures** (for the disparities register):
| what | Windows | Mac |
|---|---|---|
| a bar beside a formatting-only change | none | drawn (lone-format: 97.92 to 129.60) |
| a bar on the right of a facing page (text edge 576, margin 36) | 594.24 | 594.00 |
| a bar on a landscape page | 36.000, 0.744 wide | 36.00, 0.72 |
| the marks' ink | by author: D13438, 0078D4, 5C2E91, ...; "" 605E5C | B5082E, every author |
| moved text | 2C6234 | B5082E |
| an insertion's underline, its top below the baseline | 0.72 | 1.20 |
| a deletion's strike, its top above the baseline | 2.40 | 3.12 |
| moved text's double strike, tops above the baseline | 2.88, 1.92 | 3.60, 2.64 |
| moved text's double underline, tops below the baseline | 0.48, 1.68 | 0.72, 1.92 |
| the bar on a page scaled for the pane | 27.36, 0.552 wide | 27.84, 0.538 wide (each its own page scale) |

## 4. What docx4j would do

**Scope:** PDF via FO, on request (D2). HTML output is not in scope (D1). The model, text extraction and the
other outputs are untouched.

**The page, scaled, with the pane** (on every page, where the document has a comment that gets a balloon: every
referenced comment by default, §3.5; for the `mac` target, §3.7's rule):
- The layout of the body doesn't change: Word scales the whole page's content by `k` and keeps every line where it
  was. So docx4j lays the document out exactly as now, and the pane is drawn beside it.
- How the scale is drawn is the open technical question (D5): FOP has no page scale. Either the fork scales a page's
  content in its PDF painter (a page-master extension), or docx4j lays each page out on a wider page-master (the
  page's width plus the pane's, over `k`) and the PDF is scaled to the paper after rendering. The first keeps one
  layout; the second needs no fork change but rewrites the PDF.

**Balloons placed where the anchors fell** (D4, as revised after the review, §10):
- **Anchors.** A balloon's top is the top of the line where its range ends, and its connector runs from there (corrected
  2026-12-11; first written as the line where the tint starts, §6's 2b record). A dead range or a reference-only
  comment takes Word's place for it (§6, 2b). So each comment needs
  three markers in the FO: start, end and reference. Both conversion routes must emit them (the XSLT and visitor routes
  drop comment markers today), from one common writer, as bookmarkStart has.
- **Where the anchors fell.** docx4j's existing passes give no anchor's y:
  - `FOPAreaTreeHelper` measures region extents only, and is skipped altogether where the fork measures them;
  - `calcResults` counts pages only;
  - `org.docx4j.model.pagination.Paginate` gives an id's page and nothing more.
  So the fork reports each anchor marker's page, x and line top and bottom through a user-agent callback, as the
  text-effect painter already reports runs and lines (D8).
- **The balloons' heights.** They come from a measuring layout of the balloons alone: a separate FO with each balloon
  as a block at the box's inner width, read line by line. It can't be appended to the main FO, because
  `FopPlaceholderLookup` requires one page sequence for each section. Its sizes are Word's measured ones, not `k`
  times the style's (§3.5: 9pt Segoe UI drawn at 6.936, 11pt Arial at 8.4).
- **Placement** is then arithmetic on those facts, page by page, following §3.5's rules
  (`org.docx4j.convert.out.fo.comments.BalloonPlacement`, unit-tested against gold-n4's and gold-n7's pages):
  - stack down from the anchors, then along a line left to right;
  - keep within the text area's band;
  - push up;
  - cut to one line from the stack's end, with the "..." box;
  - cut a balloon taller than the band;
  - where even one-line balloons don't fit, run down from near the page's top, drawing a box while its top is on the
    paper and its text while within the pane.
- **Carriers.** A pushed-up or cut stack belongs to its page, and a page can lie wholly inside one split paragraph or
  row with no block of its own. So the balloons are per-page overlay content keyed by the page's index, which the fork
  draws under the page's transform (D8).
- **Which layout.** The anchors must come from a layout with the real page counts: for a NUMPAGES document the first
  pass writes "00", which can break lines differently. So such a document takes three layouts. Balloons never move
  the body, so no fixed-point loop is needed. That is checked: every anchor's page in the final layout must equal the
  measured one, or a ConversionReport entry is written.
- **The range's tint** is `background-color` on the range's fo:inline runs, drawn under the text line by line (the
  fork session's suggestion, 2026-12-11). An overlay would be drawn over the text and would need every line's extent.
  It was measured in Word mode on two ndb documents with a tint on every inline: every glyph identical. Word's tint
  covers the font's single-spaced height from the line's top, and the line box only under exact spacing (gold-n7): so
  an inline background in FOP, which covers the inline's own height, is close for single-size lines and needs the
  line's tallest font where sizes mix. The brackets and connectors are overlays, their
  ends from the anchors; never inline borders, which would move lines.
- **Liveness:** every referenced comment gets a balloon, for both targets (§3.5). The Mac drops a comment whose
  range ends straight after a table, and its replies (§3.7). That is a Word defect (WD-013), not replicated (D10;
  Jason 2026-12-11: "D10 we regard the Macs missing comments as a defect, so don't replicate that aspect"). A document with no referenced comment gets no pane and no scale.
- **Scope of anchors:** the main story only, body text and table cells. Word draws no balloon for a comment in a
  header, footer, footnote or text box, and drops it on re-save (gold-n7); docx4j draws none and writes a
  ConversionReport entry. Ranges over deleted or inserted text, and a deleted reference, get their balloons.

**The pane.** The fork draws it from the page's transform attribute, since it is a function of `k`, the paper's width
and the right margin (D9). The alternative is a fixed block-container written after `WordLayoutFixups.apply`, in
every page master. It can't go in region-before: a section without a header has none, headers are written into several
masters, the fixups read the header's static content, and the header and footer pre-pass copies the comments part.

**Geometry** (`org.docx4j.convert.out.fo.comments.MarkupGeometry`, unit-tested against the 21 geometries and the Mac's
probes). The scale is the pixel law (§3.5, gold-n7), taken per section from the section's own paper and `w:right`; a
page holding two sections takes the first's, and a page starting in a later one of a run of continuous sections takes
that one's: where balloons are drawn, each such part has page masters of its own, chosen by the content a page starts
with (§6, phase 5's second follow-up). The top is the measured table (21 geometries), else the approximate law
with a ConversionReport entry. Mirror margins, gutters, columns and right-to-left change nothing (gold-n7).

**What a balloon holds** (which comments, labels, threads, inks: `org.docx4j.convert.out.fo.comments.CommentBalloons`,
unit-tested against gold-n3's probes and the Mac's run):
- the label ("Commented [initials#]", and its reply form, which differs by target: §3.6);
- the comment's paragraphs, in the comments part's formatting at Word's measured sizes (§3.5);
- the author's colour and tint;
- the connector, and the range's tint and brackets;
- the faded form when resolved.
Formatting-change balloons ("Formatted: ...") are out of scope (D3 (a)).

**Switch:** `docx4j.convert.out.fo.comments` (D2): `none`, as today, by default; `balloons` draws them.
- It gets a per-conversion setter as well as the property, since `Docx4jProperties` is JVM-wide.
- Balloons are drawn in the markup view only (D11). `FOSettings.setView(ACCEPTED|ORIGINAL)` leaves them out.
- On stock FOP, without the fork's capability, `balloons` draws nothing and writes a ConversionReport entry (D12).

**Target** (D7): `docx4j.convert.out.fo.target` (renamed 2026-12-13 from `docx4j.convert.out.fo.comments.target`, before release, since it also switches fork fop/CR-085's paint grid; Jason: "yes switch to the general docx4j.convert.out.fo.target cleaner name - do it now?"; `FOSettings.setTarget`), `windows` by default or `mac`, as
`docx4j.diff.target` chooses which Word's Compare a redline follows. It also gets a setter on the conversion's settings.
The target chooses the measured rules, each from its own round:
- **liveness:** not a difference docx4j draws: both targets draw every referenced comment. The Mac's missing
  comments are WD-013, a defect (D10);
- **the scale law:** Windows `floor(300·W/(W − mr + 265))/300`; the Mac's `(W − 8.64)/(W − mr + 265.68)`;
- **the content's x and its top:** Windows' table in §3.5; the Mac's law for x and its table and law for the top
  (§3.2, §3.8);
- **past the law's range:** Windows' full-size page; the Mac's scale held at 296/300 on Letter (§3.8); on both, the
  boxes widened to 2.64 short of the page's right edge;
- **the pane:** 259.55 page units on Windows; on the Mac from `ceil((W − mr)·300/72 + 29)` of its grid units to
  `round((W − mr)·300/72 + 1110.23)`, 1081 units (259.44), A5's 1080 (§3.8);
- **the label's fallback face:** Segoe UI or Times New Roman;
- **the drawing:** the box's corners, stroke and foot, the connector, the brackets and the cut box (§3.8); the Mac
  places balloons as Windows does;
- **the cut balloons' text:** lost on Windows; on the Mac numbered "... [n]" and listed on appended pages (§3.8).
A value that is neither logs a warning and is taken as `windows`.
- The default is scored against ndb-commented (Windows goldens).
- `mac` is checked against the 54 probes measured on Word for Mac 16.115.3 (§3.6, §3.7), not the bench's PDFs, which
  come from another build (bf8e56b2fc, §3.7).
- The Mac's missing comments (WD-013) aren't replicated (D10). Its appended pages for cut balloons are drawn (D10
  re-decided 2026-12-12), their paper and date's format as properties: `docx4j.convert.out.fo.comments.mac.paper`
  (`A4`, the default, or `Letter`) and `docx4j.convert.out.fo.comments.mac.dateFormat` (a `java.time` pattern,
  `dd/MM/yyyy HH:mm:'00'` by default).
- The `mac` target is phase 5 (§6).

## 5. Gates and acceptance

Revised after the review (§10). "Phase 2's gain over today's docx4j" was nearly empty as a criterion: an unscaled
page against a scaled golden scores close to nothing. Each part of phase 2 has its own exit criterion instead.

- **2a, the transform and the pane:**
  - `k` and the top exact on 118 of 118, read from the pane's rectangle;
  - body lines of the 118 identical with balloons off and on once de-scaled (0 movers);
  - the 879 and the four corpora byte-stable with the switch off, and with it on for documents without comments.
- **2b, balloons away from the page's foot** (tolerance decided 2026-12-12, Jason: "yes, 0.5pt as recommended"):
  - **The anchor line** of a balloon is the body line holding the end of its comment's range. It is read off the
    dotted connector in each PDF, Word's and docx4j's: the connector starts on that line's bottom and meets the box
    4.56 below its top. It matches Word's where its bottom is within 0.5pt of Word's and its text is the same.
  - **Page:** every balloon is on Word's page wherever its anchor line is on Word's page in docx4j's PDF.
  - **Top:** a box's top, less its anchor line's baseline, is within 0.5pt of Word's on paper. It's judged wherever its
    own anchor line matches Word's, and so do the anchor lines of every box above it in its stack (boxes under 3pt
    apart). Relative to the anchor line, decided 2026-12-12 (Jason: "For 115a9fa36c, (a) judge each balloon's top
    relative to its anchor line's baseline"), so that a body offset under the anchor match isn't carried into the
    box. Until then the absolute top was judged.
  - Other balloons are counted, not judged: theirs are body causes, which belong to the fidelity register. In a stack
    pushed up from the band's foot a body line below can move a box too; such a failure is read, not excused.
  - 0.5pt is about three of Word's 1/300in units on paper (0.18 each at k 0.76). Word snaps its boxes to those units
    and docx4j places them exactly. Longer balloons run about 0.005 a line short (§6, 2c's follow-up). On the 118
    with the body line matching, the boxes are within 0.5 or off by a whole balloon line; nothing lies between.
  - Labels, inks and tints as §3.5; both conversion routes.
  - The check is `exit2b.py` (`~/claude-scratch-archive/docx4j/cr100/tools/`, with `balloonread.py`: Word's PDF
    directory, docx4j's). On gate x701's renders:

    | | Page: judged | on Word's page | Top: judged | within 0.5pt |
    |---|---|---|---|---|
    | the 118 | 475 | 475 | 381 | 379 |
    | the 54 probes | 167 | 167 | 158 | 158 |

    Gate x703 (after the code review, §11) gives the same counts. The 118 have two misses:
    - **29e129626a's WW2R1 (+8.23), a known exception** (Jason, 2026-12-12: "fix 115a9fa36c and name 29e129626a as
      a known exception"). The balloon above it wraps to four lines where Word's has three. Word's balloon glyphs
      advance about 0.9% narrower than the font's, a device-grid knife-edge (portfolio `docs/word_device_grid.md`).
      `exit2b.py` lists it apart.
    - **115a9fa36c's LB(HW-N2C5 (-0.55) is a body cause, not the balloon's.**
      - Its page's body lines are 0.50 to 0.63pt high in docx4j.
      - Its anchor line's bottom is 0.41 high, within the rule's 0.5, so the rule judges the box.
      - The box stands on its line as Word's does: 9.29 above the line's baseline, against Word's 9.24.
      - Until 2026-12-12 this miss was put down to a run's own face (a Verdana run in a Times New Roman comment).
        The run model now draws that face, with the balloon's line pitch 7.48 on paper where Word's is 7.58 and was
        7.08, and this box didn't move.

    At c158f2fc3, before gold-n8's line model, it judges 371 boxes and 56 fail.
  - **Judged relative to the anchor line, as the rule now reads** (`exit2b.py`; `--abs` gives the absolute top):
    - gate x703: on the 118, 380 of 381 tops within 0.5, the other the known exception; on the 54 probes, 158 of
      158;
    - at c158f2fc3 it judges 371 and 74 fail, where the absolute top failed 55. The relative rule is the stricter:
      a box's own error no longer cancels against its line's.
  - **2b's exit is met** (2026-12-12, gate x703), with 29e129626a's WW2R1 the one known exception.
- **2c, the page's foot:** the gold-n4 probes' push-up, cut, "..." box and fall-back states, exactly.
- **3, replies and resolved comments** (decided 2026-12-12, Jason: "Yes, as proposed (Recommended)"), on the gate's
  renders of the 118 and the 54 probes:
  - **Labels:** every balloon on Word's page carries Word's label, a reply's included.
  - **Threads:** the boxes run down each page in Word's order, on every page whose balloons are all on Word's page.
  - **Colours, exactly** (0 of 255 in each channel): each box's stroke and fill, its connector, its label's colour and
    each of its runs' (faded when resolved), and each bracket's and tint's.
    - In the 118, each document's inks are first matched to Word's one to one. Which ink an author gets there
      depends on the documents the same Word opened before (§3.5, gold-n7), which docx4j can't know.
    - On the probes cut in a fresh Word, the inks themselves are exact.
  - **Off:** with balloons off, everything identical to the previous gate.
  - The check is `audit3b.py` (`~/claude-scratch-archive/docx4j/cr100/step3/`), with `hls.py`, Windows' integer HLS;
    `audit3.py` for the inks themselves. As with 2b, a balloon is judged where it is on Word's page.
  - **3's exit is met** (2026-12-12, gate x711):
    - **Labels:** the 118's 498 balloons on Word's page carry Word's labels, 108 replies among them; so do the 54's 168.
    - **Threads:** the boxes' order is Word's on every page.
    - **Colours, the 118:**
      - each document's inks match Word's one to one, both ways;
      - every box, connector, label and run colour is Word's under that match;
      - brackets 907 of 913;
      - tints the same on every page.
      The 6 other brackets, and the tints with them, are on the pages the body moves (970fd9303f's page 107,
      d16179a60b's page 4), which 2b doesn't judge either.
    - **Colours, the 54:** under the same match, brackets 330 of 330 and no colour differs. Raw, 166 of 168 inks are
      Word's. The other 2 (cell-to-body-reply and corpus-shape, Bob 5C2E91) were the 5th and 11th documents in gold-n5's
      one Word, whose session had used a slot.
    - **gold-n10's 7 probes,** cut in a fresh Word each and rendered from their originals: all 74 balloons exact, inks
      included.
    - **Off:** identical to x702 everywhere (x710).
- **5, the `mac` target** (decided 2026-12-12, Jason: "Yes, as proposed (Recommended)"), judged on the 54 probes against
  Word for Mac 16.115.3's PDFs (Mac runs 1 to 3), with docx4j rendering them with `target=mac` at the gate:
  - **Geometry:** `k`, the content's top and x, and the pane, exact on every page where both draw a pane.
  - **Page and top:** every balloon on the Mac's page, its top within 0.5pt of the Mac's relative to its anchor line's
    baseline (2b's rule, the Mac's body read as it is: Times New Roman where the probes ask for Liberation Serif).
  - **Lines and labels:** each box's lines and label as the Mac's, its reply labels ([BP1R2]) and fallback face
    included.
  - **The foot:** the foot probes' states exactly (2c's rule), the cut boxes and their numbers included.
  - **The drawing** within 0.05pt on paper: the box's corners, stroke and height, the connector's dash, width and
    knee, the brackets' ends.
  - **Colours** exact, once each author's ink is matched to the Mac's one to one (the Mac's Word in runs 1 to 3 had
    met other authors first).
  - **Windows unchanged:** with `target=windows`, and with balloons off, identical to gates x711 and x710.
  - **Excepted:** the 7 pages where the Mac drops comments (WD-013, D10), and the Mac's "Inserted Cells" and
    "Deleted Cells" balloons (D3 (a), §3.6).
  - **Heights amended** (2026-12-12, Jason: "Yes, one unit (Recommended)"): the box's and the cut box's heights are
    judged to one of the Mac's grid units (0.18pt on paper), not 0.05pt. The Mac rounds each box's top and foot to its
    grid separately, from positions inside Word that docx4j can't know to a fraction of a unit: on the dev render, 106
    of 160 boxes and 18 of 63 cut boxes were within 0.05, every other one a unit taller or shorter, both ways about
    equally.
  - **The appended pages** (decided 2026-12-12, Jason: "Yes, as proposed (Recommended)"), on 12 probes: runs 6 and 7's
    7, gold-n4's line-30, every-line-3 and huge-top, gold-n7's many-60 and many-90. Each entry is on the Mac's page,
    with its heading and text, and its heading within 0.5pt of the Mac's. comment-appendix-styles drifts 0.3pt an
    entry, a known difference: the Mac's line for Arial is shorter than the face's metrics give.
  - The check is `exit5.py` with `colours5.py`, and `appxcmp.py` for the appended pages
    (`~/claude-scratch-archive/docx4j/cr100/step5/`).
  - **5's exit is met** (2026-12-12, gate x714/x715's `target=mac` renders, fs67):
    - **the 54:** geometry exact on 54 of 54 pages; lines and labels 160 of 160; tops 160 of 160; knees 160 of 160;
      the drawing 160 of 160; the cut boxes' text and numbers 63 of 63; no colour differs (320 pairs). Only cell-ins
      and cell-del differ, excepted;
    - **the appended pages:** 353 of 353 entries on the Mac's page with its heading and text, 339 within 0.5pt, the
      other 14 comment-appendix-styles' Arial drift;
    - **Windows unchanged:** x714 (off) and x715 (on) identical to x712 and x713, themselves identical to x710 and
      x711, everywhere, events equal.
- **Probes:** phase 1's Windows rounds (gold-n3, gold-n4, gold-n5, gold-n6) are kept as the regression set
  (`docx4j-layout-fidelity` `Corpus.java`).
- **Known misses, listed up front:**
  - 32328b55db (in the 879) and 115fc72278 (in the 118) carry "Deleted Cells" balloons that D3 (a) leaves out (Word
    draws them where a cellDel or cellIns has a tcPrChange beside it, gold-n7);
  - inks where the golden's Word had met other authors first (§3.5, gold-n7): balloons' colours are checked only on
    documents whose golden ran first in its Word, or by author order within the document;
  - the 3 held documents have no golden.
- **Reading:** the pane runs up to 1.1pt past the paper on Windows, so readers must model the content stream. stext
  doesn't see off-page text.
- **The de-scaled reading (built 2026-12-11).** The harness reads a page with the pane back in the document's units
  (`docx4j-layout-fidelity` `extract/MarkupPane`, `-Dfidelity.descale`, on by default): `k` and the top from the
  pane's rectangle, the page read under the inverse transform, and the markup left out (the pane and everything
  right of it, connectors, the range's brackets and tint). The brackets have to go: each is a vertical stroke a
  line tall, which the extractor reads as a table rule and splits the line at. A resolved comment's brackets keep
  the author's ink while its balloon fades, so inks are read off the brackets' shape as well as the balloons. The
  same reading serves 2a's "0 movers" (docx4j's own pane, read back, against its render without). The per-page
  checks (k, the top, balloons by their labels) are `tools/markup_pane.py`, over mutool trace (1.28; r7910's 1.23
  writes malformed trace XML, so it runs here).
- **Baseline, today's docx4j against Word's goldens read de-scaled** (r7910 run x681, fs50 on fork r131,
  2026-12-11):
  - ndb-commented, Word's re-saves: mean line parity 0.9616, median 1.0000, 74 of 118 at 0.98 or more, lines
    matched 21235 of 22093, the same page count 114 of 118, the median document's median dy 0.17pt. Read as
    printed, the same renders score 0.7833 (24 at 0.98 or more, median dy 17.67pt).
  - the originals: 0.9612, 73 at 0.98 or more.
  - the 54 Windows probes (gold-n3 to gold-n6): every line paired, 1399 of 1399, within 0.37pt.
  - The lowest documents part from Word on ordinary body lines (the eigenpal header line the 879 share), not on
    the markup.
  - Control: the four corpora's and the probes' scoreboards byte-identical to x680's; in the ndb 879 only
    32328b55db changed, the one golden there with a pane ("Deleted Cells"), 0.9949 to 1.0000.
- **Office check:** not needed; nothing in the docx changes.

## 6. Phases

0. **Census:** done (§2).
1. **Word's rule on Windows** (a bridge round, Jason's word, D6): probes for the liveness rule, the pane and scale over
   Letter and A4 and three right margins, one to many balloons a page (stacking, the page foot), replies, resolved,
   long and multi-paragraph comments, author colours, formatting-change balloons; and the 128 cut with markup shown.
   Read against the bench's Mac laws (§3.2).
   **Ordered 2026-12-11 as bridge round gold-n2** (markup inline, fields not updated, golden.ps1 7d70062a; control set
   gold-n2-control, gold-w25-control's two documents):
   - 27 probes, `comment-balloon-*` (`Corpus.commentBalloonProbe`, Letter with 1in margins and Liberation Serif unless
     named): liveness (live-text, dead-body, dead-first, ref-only, empty-range, reply-live, reply-dead-parent); the
     scale and pane (scale-letter-r720 and -r1800, scale-a4, scale-a4-landscape, and none, with no comment); stacking
     (stack-line, stack-lines, stack-foot, long, multi-para); threads and style (resolved, authors, thread-key-first
     and -last, balloontext-arial and -unset); tracked changes with no comment, for D3 (cell-ins, cell-del, rows,
     format-change). Each comment's commentsExtended entry is keyed by its last paragraph's w14:paraId, as Word
     writes it, except in thread-key-first, keyed by the first (§3.3's question).
   - 118 of the 121 commented documents, in WD-012's four groups (113, split in two jobs, then 2, 1 and 2), each its
     own Word. Three are held for a ruling after the screen: 18eb110b3b… and ab85c77154 (file_115) carry embedded
     workbooks and .bin media, 2b328caeee… a linked (external) picture.
   **Superseded the same day by gold-n3.** The portfolio's screen held gold-n2 (nothing reached the VM) for two
   flags mine had missed: four documents carry an Office add-in (web-extension task pane parts), and 902a69f0e4 embeds
   12 fonts (WD-012's unmeasured case). Jason, in the portfolio session: "make a folder somewhere called CorpusAddIns
   and copy those 4 to it, then have docx4j remove the addin parts from the originals.  after that, we can run the 4."
   The originals are kept in fidelity\ndb\CorpusAddIns. docx4j removed each one's taskpanes relationship, the parts and
   their two content types; 22 of the other 25 parts are byte-identical, and docx4j re-serialized document.xml.rels
   with the same relationships. split.tsv carries the new hashes (names kept). gold-n3 stages the same 27 probes and
   118 documents, with 902a69f0e4 in a Word of its own.
   **Read 2026-12-11 (§3.5); the set ndb-commented written:**
   - on the share, `fidelity\ndb\commented\goldens-nofields` and `resaved-nofields` beside the 121 documents;
   - on r7910, `~/fidelity-ndb/commented/{corpus,goldens-nofields,resaved-nofields}` with SHA256SUMS.
   Both are verified. Each holds 118 documents: the 3 held ones have no golden, so r7910's corpus leaves them out.
   The manifests are merged from the 6 jobs, with a note of the round.
   **Further rounds the same day:**
   - gold-n4: the page's foot (§3.5);
   - gold-n5 and Mac run 2: ranges across a table (§3.7);
   - gold-n6 and Mac runs 3 and 4: bf8e56b2fc's shape and its anonymised copy (§3.7);
   - Mac run 1: the same 35 probes (§3.6).
2. **The balloons on Windows** (the review's split, §10). The fork's hooks come first (D5, D8, D9: the transform, the
   anchor callback, the per-page overlay and the pane), with a control of 0 movers.
   - **2a, the transform and the pane:** the switch and its setter, the attribute on each page master, the pane;
     exit as §5. **docx4j's side built 2026-12-11, ahead of the fork's drop 1** (`CommentMarkup`): the property
     `docx4j.convert.out.fo.comments` and `FOSettings.setComments`, the target and `setCommentsTarget`; the
     capabilities `page-paint-transform`, `anchor-positions` and `page-overlays` in `FopCapabilities`; each section's
     masters get `docx4j:paint-transform` and `docx4j:markup-pane` from `MarkupGeometry` where balloons are asked,
     the view is markup, the main story references a comment and the renderer has the capability; on Apache FOP a
     report entry `render.comments.no_renderer`, and outside the measured tops `render.comments.top_approximate`.
     Off, the FO is unchanged. `CommentMarkupFoTest` (both routes).
     **Gated 2026-12-11 on fork drop r132** (fop/CR-082 drop 1, branch CR-082-markup-page 61add624e; r7910 runs x682
     and x683, classes fs51 = docx4j 84d7df988). §5's exit for 2a holds:
     - **k and the top** read from docx4j's own pane follow the law and the table on all 694 pages of the 118; against
       Word's pane on the 692 pages both have, k and the top are identical, and the rectangles agree within 0.15pt
       (A4: Word's paper is 595.2pt, the twips' 595.3).
     - **The body**, read de-scaled, is unchanged on 116 of the 118 with balloons on against off. Two rise
       (115a9fa36c 0.8723 to 1.0000, 37c6c62345 +1 line), where text runs past the pane's left edge: the reader
       leaves out everything from there rightwards, on Word's side always and now on docx4j's too. Word and the fork
       both paint the pane first, under the text, so this is the reading made symmetric, not the body moving. The 54
       Windows probes pair 1399 of 1399, as before.
     - **Off**, the four corpora, the probes, n, o and the 118 score byte for byte as x681 (o as o680: o681's three
       documents were the 12-thread race), events alike.
     - **On, over the corpora** (x683): no row changes; the 11 corpus documents with comments (8 in real, 3 in c2)
       carry the transform and score as before, read de-scaled against goldens cut without markup; one probe with a
       comment, numbering-stories, moves its median dy 0.02 to 0.03 (the matrix FOP writes, read back).
     - No `markupPageAttributeIgnored` events. 2a lands when drop 1 is merged into a fork release (Jason's).
   - **2b, anchors and balloons away from the page's foot:**
     - the anchor markers from one common writer on both routes. **Written 2026-12-11** (`CommentMarkers`): an
       empty `fo:wrapper` with `docx4j:anchor="true"` (fop/CR-082 decision 9 (b)) at each referenced comment's range
       start (`docx4j-comment-<id>-start`), end (`-end`) and reference (`-ref`), where balloons are drawn and the
       renderer has `anchor-positions`; not in a note, a text box or a field's instruction, and not among a
       table's rows (a marker there threw the table writer's rows out: the next row's content was lost, caught by
       the test). Once the FO is written, before anything parses it, the word-layout prefix is bound on the root
       (the XSLT route's copies keep the attribute and drop its declaration), and an end or reference marker after
       its paragraph's closing white space is moved before it (the review's S4). Off, the FO is unchanged.
       `CommentMarkersFoTest` (both routes), `CommentMarkersMoveTest`.
       **Gated on fork drop r133** (fop/CR-082 drop 2, 2026-12-11, r7910 x684 and x685): markers off, byte-identical
       to x682 everywhere, events equal; markers on, lines moved in 6 documents. One cause was docx4j's: a marker
       among blocks (a range ending between paragraphs) is a zero-height block, and one before a keep-with-next
       heading moved it 9.6pt; so no marker is left among blocks (an end or reference removed, the range being dead
       and anchored by its reference; a start moved to the next block's first line). The rest are the fork's,
       reported to it: a space directly before a marker loses its width in Word mode ("relationships.Facilitating",
       nine preserved spaces in a deleted run), and an end marker moved before a paragraph's closing space re-broke
       a justified paragraph. The fork found the cause in Apache's `XMLWhiteSpaceHandler` (r131 drops those spaces
       too, before any id-only wrapper) and fixed it in drop r134 (18b5de515).
       **Re-gated on r134** (x687 markers off, x688 balloons on; docx4j 8e4714055): off, identical to x684
       everywhere, events equal; on, the 118 and the 54 probes identical to the balloons-on run without markers
       (cn682on, pr682on), the corpora and ndb unchanged, about 1440 markers in the 118's FOs. The only new events
       are `render.comments.top_approximate`, for three corpus geometries outside the measured tops. The anchors
       are neutral;
     - the measuring layout for balloon heights;
     - the placement and overlays;
     - the third layout for NUMPAGES documents, with its invariant check;
     - anchors in body text and table cells only;
     exit as §5 (0.5pt relative to the anchor line, decided 2026-12-12): **met** at f4b9d9bc5 (gate x703), 29e129626a's
     WW2R1 a known exception.
     **Built 2026-12-11** (Jason, 20:55: "continue CR-100 and chase the 12-thread FO race"), `BalloonOverlays` and
     `AnchorPositions`; in `FORendererApacheFOP.render`, after the page-count pass:
       - a layout of the document to nowhere reports each marker's page and line (the fork's listener, set
         reflectively). It runs with the real page counts, so a NUMPAGES document takes three layouts.
       - a layout of the balloons alone reports each one's height: one block a balloon, a page each, at the box's
         text width.
       - each page's balloons are placed (`BalloonPlacement`) and written as its overlay,
         `<fo:static-content flow-name="docx4j-overlay-<page index>">` before the flow: one SVG for the boxes,
         connectors and brackets, and a fixed container for each balloon's text.
       - each range's inlines take the balloon's tint as `background-color`.
       - the final render reports the markers again, and any on another page than measured gets
         `render.comments.anchor_moved`.
       - the label and text faces are added to the FOP configuration where the document doesn't use them (Segoe UI).

       What the probes showed while building it, read against gold-n3 to gold-n7's 54 Windows probes and the 118's
       connectors (`tools`: the connector's leg read back to the bracket it leaves from):
       - **The box stands on the line where the range ends**, not where its tint starts, and the connector leaves from
         the end, on whatever page: in the 118, 389 connectors leave from a "]", 82 from a "[" (the ranges ending
         straight after a table, below). shape-exact's range runs from line 225.82 to 237.87; its box is at 237.86;
         the 118's 1072677c3a comment 68, from page 3 to page 4, stands on page 4. §3.5 and §4 corrected.
       - **An end at body level after a paragraph, or first in its paragraph** (even after a reference), is ended by
         Word at the end of the paragraph before: dead-body, dead-first, reply-dead-parent, shape-body-control,
         table-body-control. So `CommentMarkers` moves such an end there.
       - **A range ending straight after a table is dead**, and its balloon stands on its start. That is §3.7's Mac
         rule on Windows too: nothing between the table's end and the range's end but bookmark and range starts. So the
         end marker is removed:
         - at body level after a table (cell-to-body; cell-to-next-first, whose end Word's re-save leaves there);
         - first in the paragraph after a table, behind only a bookmark start (cell-to-next-after-bookmark; the 118's
           1072677c3a comment 67, a heading after a table).
         With another comment's reference before it, the end stays where it is, and the balloon stands on its own line
         (corpus-shape; 1072677c3a comment 68). An end between two cells (before-to-cell-level) takes the cell
         before's line in Word; done in the follow-ups below.
       - **A reply stands at its own end.** Where it shares a line with its thread, it stacks under the thread's
         earlier balloons, whatever the references' order (reply-dead-parent, shape-exact).
       - **The box's padding is constant on paper,** 4.02 whatever the scale. Its lines are 1.202 x the balloon's size,
         and the label's baseline sits at half the padding plus the size below the box's top:
         - 12.36 and 8.93 for Segoe UI 9pt at k 0.76;
         - 10.85 and 7.59 for Tahoma 8pt at 0.753 (the 118's e9d5410452, where a padding constant in page units drew
           each box 1.4pt tall). This model gives 11.19 there: a single size, one-line boxes only, so not separable
           further.
       - **The measuring layouts report nothing:** FOP's warnings come from the final layout alone (gate x691 had them
         twice).
       - **Constants** (on paper, k 0.76):
         - lines 1.202 x the size (long: 8.337), not the body's 1.22 for Aptos;
         - a one-line box 12.36: Word's are 12.21 to 12.41 on its device grid, and with 12.41 line-30 keeps one
           balloon fewer whole;
         - the text's right limit 0.8 inside the box: Word's advances are about 0.9% narrower than the font's, and
           foot-5x8 fits nine tokens a line where the font's advances fit eight.
       - **The tint's height.** FOP's inline background covers the inline's own height: 8.29 on paper, against Word's
         10.58, the font's single-spaced height. So each tinted inline is padded: above, to the line's top (the
         paragraph's `docx4j:baseline` less FOP's ascender for the run's font); below, to the single-spaced height
         (`WordLineMetrics`). Not under exact spacing.
         - Padding an inline moves no line: all 54 probes' bodies are identical with it.
         - live-text's tint becomes 182.04 to 192.61, against Word's 182.04 to 192.62.
         - Over the probes, 155 tints paired, median top -0.06 and bottom -0.22.

       **Gate x690/x691** (r7910, fs55 = the first build, fork r134):
       - Balloons off (x690) against x689: identical everywhere, events equal.
       - Balloons on (x691) against x688 (markers only): every scoreboard identical, read de-scaled (the four corpora,
         the probes, n, o, the 118, the 54). The balloons, tints and moved ends move no body line.
       - Events: only a line's overflow logged twice per commented document. That was the measuring layout; it is now
         quiet.

       **Gate x692/x693** (fs56, the build as committed): balloons off (x692) against x690, and on (x693) against x691,
       identical everywhere; x693's events equal x688's; no anchor moved, none unplaced.

       **Read against Word, x693's renders**, by label, page by page (`cmp118.py`; tools archived
       `~/claude-scratch-archive/docx4j/cr100/step2b/`):
       - **The 118:** 498 of 501 balloons on Word's page; the other 3 are pagination (970fd9303f's page 107 against
         108). Tops: 330 within 0.3pt, 418 within 1, 440 within 3, median -0.05.
       - **The 54 probes:** 168 of 168 on Word's page; 148 within 1pt, 167 within 3.
       - **The XSLT route:** the same as the visitor's on the 54.
       - **The probes' misses** are sub-1.3pt stack drifts from Word's device-grid box heights (12.21 to 12.41),
         line-30's stack 1.1 low and every-line-3's, plus before-to-cell-level.
       - **The 118's larger misses** are in a handful of documents (d16179a60b, 66dcec3e49, 1672057675, 0edc50c464,
         3539cf2404, df68cbafb7, d2b26d3d09), read in the follow-ups below.
       Tests: `BalloonOverlaysTest`, `CommentMarkersMoveTest`, `CommentMarkersFoTest`.

       **Follow-ups: the 118's misses and an end between cells** (2026-12-11; Jason, 22:15: "let's work through those
       3 items still open"). Each document read against Word's golden, a box's offset set against the body's beside
       it:
       - **An end before its start stands on its end.** An empty range opening its paragraph (66dcec3e49, twice, and
         1672057675, AS1 and AS2R1: start, start, end, reference, end, then the text) has its ends moved to the
         paragraph before, so they come before the starts. Word's boxes stand on that line, the connector leaves
         from its end, and the "[" stays on the next line. docx4j stood such a balloon on its start (+29).
       - **A run's space is content.** A range holding a single inserted space (64bdd3aded, faa7c6b110, comment 2) is
         live, its box on its own line: the end-first rule had counted the space as nothing, which the first rule
         then showed (-5.9). White space directly in a block, an empty paragraph's filler, still is nothing.
       - **An empty paragraph in a comment is a line of its balloon** (0edc50c464's AS3 and AS9, 115a9fa36c's C2:
         Word's boxes a line taller, and the balloons under them lower). It was written as a lone zero-width space,
         which gives FOP no line; now a no-break space.
       - **An end between two cells** ends on the last line of the cell before (gold-n5's before-to-cell-level):
         both routes write its marker at the end of that cell's last paragraph (`CommentMarkers.endsAfterCell`, the
         XSLT's `w:p` template). -20.14 becomes -0.10.
       - **The rest are the body's**, each box as far off as the body beside it: d16179a60b (bullets with
         `w:beforeAutospacing` alone: Word drops it between the items, docx4j keeps the 14pt, a page more),
         0edc50c464's +8 (a code line's trailing spaces wrap, H20), 3539cf2404 twice, df68cbafb7 (a list item's
         continuation lines indented), 37c6c62345, 3fcadf4761, 838af02d11, d93f1dafca, f71a12ee23 and 26ccb443f6.
       - **Open on the balloons' side:** 29e129626a's RG1 breaks a word earlier than Word (a 1.9pt knife-edge of the
         0.8 right limit); e9d5410452's Tahoma 8pt stack drifts (the padding model above); Times New Roman's line
         (2c, below).
       The 118 then: 498 of 501 on Word's page; tops 337 within 0.3pt, 426 within 1, 450 within 3. The 54: 168 on
       Word's page, before-to-cell-level now among the close ones; otherwise identical.
       **Gate x694/x695** (fs57, fork r134): balloons off identical to x692 everywhere, events equal; on identical to
       x693 (read de-scaled), events equal, no anchor moved or unplaced.
       Tests: `BalloonOverlaysTest` (+2), `CommentMarkersMoveTest` (+2).
   - **2c, the page's foot:** the band, push-up, cut with the "..." box, and the fall-back; exit as §5.
     **Built 2026-12-11** (the third of Jason's "those 3 items"). 2b's placement already had the band, the push-up,
     the cut and the fall-back, so every foot probe's balloon stood on Word's page within 1.5pt; what was missing was
     the cut balloons' text and "..." box, and the constants the stacks show. Read on gold-n4's foot probes:
     - **A cut balloon draws the words of its kept lines only.** Its text was the whole comment clipped by its
       container: the hidden lines stayed in the page's text, and FOP warned of each overflow (63 in the probes).
       The measuring layout now carries an anchor before each paragraph and each word after white space, the
       renderer reports their lines, and a cut balloon is written with the words of its kept lines (`Plan.kept`).
       Every token drawn in huge-top (425 of 840), every-line-3 (181) and line-30 (153) is Word's.
     - **The "..." box stands at the balloon's foot and right edge:** 599.98 to 611.09 on a box ending at 611.09,
       its bottom the box's. Its "..." is the label's face at the style's own size (6.84 on paper: 9pt, not the
       device grid's 9.12), centred by the face's Windows metrics, its baseline 7.11 below the box's top.
     - **The constants, re-read on the stacks** (means; a box's height varies 12.21 to 12.41 on Word's grid):
       - a balloon line 8.351 on paper at 6.936, 1.204 x the size (from the 7-line and 38-line boxes against the
         one-line), where 2b had 1.202;
       - a one-line box 12.367, where 2b had 12.36;
       - a gap of 1.12 between boxes (means 1.115 to 1.126), where 2b had 1.1.
       One-line pitch 13.487 against Word's 13.489, two-line 21.838 against 21.845, a 7-line box 62.473 against
       62.472. The line is taken as a share of the text font's single line (1.204 against Aptos's 1.2207), so Times
       New Roman's is 1.134 and Cambria's 1.156, nearer the 118's (1.13 to 1.15, 1.156 to 1.160) than 1.204.
     The 54: 168 on Word's page, 159 within 0.3pt (104 before), all 168 within 1 (149); no overflow. The 118: 422
     within 1pt (426), 449 within 3 (450); the tops' median error 0.12 (0.13), their mean 0.29 (0.27); heights
     closer (mean error 0.77 from 0.81). The cost is in long stacks of one-line Calibri balloons, where Word's
     one-line box averages 12.30 and its pitch 13.40 (gold-n4's Aptos: 12.367 and 13.489). Unmeasured: the first
     line may take the deeper of the label's descent and the text's (Aptos 0.2817 em, Calibri 0.2686), which predicts
     Calibri's box at 12.276; a probe round would settle it (stacks of one-line balloons in Calibri, Aptos and Times
     New Roman, on Letter and A4).
     **Gate x696/x697** (fs58, fork r134): balloons off identical to x694 everywhere, events equal; on identical to
     x695 (read de-scaled), events equal, no anchor moved or unplaced, and the probes' overflows gone (63 to 0).
     Tests: `BalloonOverlaysTest` (+3), `BalloonPlacementTest` (the one-line box at Word's mean).
     **2c's exit (§5) is met:** on all eight foot probes each page's boxes, which of them are cut, and the words drawn
     are Word's, every box within 1pt (fits, foot-1x40, foot-5x8 and its two variants, huge-top, line-30,
     every-line-3).
     **Follow-up, 2026-12-12: lines by face** (bridge round gold-n8, §3.5; Jason: "do the word probe"). The line model
     is now §3.5's:
     - the first line is the greater ascent plus the text's descent;
     - the others are the text face's single line at BalloonText's own size;
     - the pitch's pad is 5.500 (`PITCH_PAD`), less the placement's gap: the one-line stacks' value (§3.5's 5.515 is
       the mean over every length, and longer balloons run 0.005 a line more, left out);
     - the band reaches 8 of Word's 1/300in units (1.92) past the margins, where it was 1.9;
     - the first baseline is 2.22 (`FIRST_BASELINE`) below the box's top plus the first line's ascent.

     The pad and the band are set by gold-n4's line-30. Its 30 balloons, 11 whole and 19 cut to a line, fill the band
     to the unit: 292 to 3008 of Word's units (70.13 to 721.96 page units). With a pad of 5.515 the stack came out
     0.44 too tall and an eleventh balloon was cut, putting the 11 whole ones 8pt low (gate x698/x699).

     These replace `PAD_PAPER`, `SINGLE_SHARE` and `BASELINE`. The label's fo:inline takes half the text's
     line-height, so the fork's Word line mode, which counts every run's descent, takes nothing from it. The text's face
     is CommentText's (its chain to Normal and the defaults), where it was the defaults'. In the 118, 58 documents name
     a face in Normal or CommentText, not always a different one: 41 in Normal, 25 in CommentText, some in both. 3
     name one in the comments' runs.
     On gold-n8's re-saves the box tops are within 0.25 of Word's, from-run aside (mean error 0.29 with it, 2.39
     before; the Calibri stack ended 1.86 low and an Arial label's 21.7). The first baseline's mean error went from
     0.28 to 0.08.
     The 118: 440 box tops within 0.3pt, 459 within 1 and 467 within 3 (334, 422 and 449 at c158f2fc3), 498 of 501 on
     Word's page as before.
     The 54 probes: all 168 within 0.3 (159), and the eight foot probes draw Word's words and "..." boxes exactly, so
     2c's exit still holds.
     Left open:
     - a run's own face (from-run, and the 118's 115a9fa36c): built 2026-12-12, below;
     - A4's taller box and shorter gap: 5 units where Letter's is 6 (§3.5). The bottoms are 0.18 short on paper and
       the tops unaffected. gold-p1 shows the cause is the printer's grid (§3.5), so no geometry round is needed.
       Matching it means rounding the box edges to the golden printer's pixels. That would also take the one-unit
       alternation out of the per-box error;
     - the baseline's dependence on the face.

     **Gate x700/x701** (fs60, fork r134), with x698/x699 (the 5.515 pad) between:
     - balloons off: identical to x698 everywhere (x698 to x696), events equal;
     - balloons on: identical to x699 (read de-scaled), events equal, no anchor moved or unplaced, no overflow.

     Maven: export-fo 168 and export-fo-tests 1316 pass. Tests: `BalloonOverlaysTest` (+1: eight label and text
     pairs' one-line pitch against Word's, within 0.02).

     **Follow-up, 2026-12-12: the code review's fixes and the run model** (§11; Jason: "let's have fable review the
     code, then depending on that fix 115a9fa36c and name 29e129626a as a known exception", then "Bugs + full run
     model (Recommended)"). Measured by bridge round gold-n9 (§3.5).
     - **Balloon text in runs, by face.**
       - Each comment paragraph is read into spans by document font: each run's own face through its paragraph's
         style, its character style and its direct formatting, and each character's script slot. This is
         `RunFontSelector.documentFontFor`, as the body's runs are chosen.
       - Each span is an inline in its face, with its single line as its line-height and `docx4j:font` naming it. The
         fork's Word line mode then makes each line the greatest ascent and descent of the faces on it, as gold-n9
         measured.
       - The measuring layout reports a marker at each word and each span. A balloon's lines are read from those:
         - each line's height comes from the faces starting a segment on it;
         - a word broken across lines (a URL) carries its face onto the lines it runs over, counted from the gap to
           the next line reported and to the block's foot.
         The first line's text ascent, under the label's, is per balloon.
       - The size stays BalloonText's (§3.5, gold-n8's run-size).
     - **The text Word shows:**
       - w:t only: a field's instruction, w:delText and runs in w:del or w:moveFrom are left out;
       - a w:br or w:cr breaks the line (`linefeed-treatment="preserve"`);
       - a tab is a space (Word's tab is open, §3.5);
       - paragraphs in a comment's tables and content controls are read.
     - **Localised styles:** BalloonText and CommentText are found by Word's names (`Balloon Text`, `annotation text`),
       then by the English ids.
     - **Failures cost the balloons, not the document.** The renderer's balloon block is in a try/catch, with a
       `render.comments.not_placed` entry. An anchor reported as a block uses its top, and one with no position gets
       no balloon and an entry.
     - **The tint** stays out of a footnote's body, a float and an absolutely positioned container inside the range.
     - **The scale is held to 1** past the law's range (k over 1, or a denominator not above 0). That's then Word's
       full-size page, per gold-n9's rm-288 and rm-360: the content at the paper's top, the pane to its edge, and an
       entry `render.comments.scale_clamped`. The boxes keep their width where Word widens them.
     - **`target=mac` takes Windows' rules,** with an entry `render.comments.target_unbuilt`, until phase 5.
     - **`TextMeasurer`** checks a glyph under the typeface's lock for a font that isn't multi-byte.

     **Results:**
     - gold-n9's probes rendered with these classes: every box but the Hebrew probe's has Word's lines. Heights are
       within 0.16 on paper and the stacks end within 0.18; rm-288 and rm-360's tops are within 0.15.
     - On the 118 (dev render against x701): 13 boxes change, 11 of them nearer Word's. The 2 further are
       26ccb443f6's, 0.08, on a page whose body is 10pt off. The 115a9fa36c Verdana balloon's line pitch is 7.48 on
       paper (Word's 7.58, before 7.08). §5's 2b counts are unchanged: 475 of 475 on Word's page, 379 of 381 tops.
     - The 54 probes: no box moves.

     **Gate x702/x703** (fs61 = fs60 + these classes, javac 21; fork r134):
     - balloons off: identical to x700 everywhere, events equal;
     - balloons on: identical to x701 (read de-scaled), events equal, no anchor moved or unplaced, no overflow, no
       scale clamped.

     **Maven:** export-fo 176 and export-fo-tests 1316 pass; core-tests' `TextMeasurerThreadsTest` passes. Tests:
     - `BalloonOverlaysTest` +7: what a balloon draws; styles by name; segments; per-line heights; a broken word's
       lines; the tint and a footnote; anchors without a line;
     - `MarkupGeometryTest` +1: the clamp;
     - `CommentMarkupFoTest`'s Mac test is now `theMacTargetIsNotBuiltYet`.

     **Left open:** Word's tab width; right-to-left comments (§3.5); the boxes' width at k 1; §5's decision on 2b's
     top rule.
3. **Replies and resolved comments:** labels, threads keyed by the last paraId, the faded form; gate again.
   **Started 2026-12-12** (Jason: "do phase 3"). Most of it was built with phase 2b (`CommentBalloons`), so the first
   step was an audit: gate x703's renders against Word's PDFs, balloon by label (`audit3.py`, `audit3b.py`).
   - **Already Word's:**
     - every label on Word's page: 498 in the 118, 108 of them replies; all 168 in the 54, 11 of them replies. The 3
       others are on pages the body moves (970fd9303f, d16179a60b);
     - the threads, keyed by the last paragraph (thread-key-first and -last);
     - the order of boxes down every page;
     - the resolved probe's colours: box, connector, grey label and text, a faded tint, brackets in the full ink.
   - **Gaps:**
     - **The fade** was measured for two inks and guessed for the rest. Word's rule (§3.5) fits all 21 colours seen.
     - **The tint** is the ink at a fixed lightness (§3.5): a formula, where docx4j kept a table.
     - **Run colours:** Word draws each run's colour in the balloon (a hyperlink's 0563C1, 222222), faded when
       resolved (0563C1 to B3D8FD). docx4j drew every run black. 9 balloons in 3 of the 118.
     - **A range ending straight after a table** (dead, its balloon on its start): Word draws its "[" and tints it
       from its start to the table's end. docx4j drew neither: about 105 of the 118's 913 brackets, with their
       tints, and 5 probes (cell-to-body and the like). Where a reply's range lies over the dead parent's, the
       parent's tint is drawn (cell-to-body-reply).
     - **Inks:**
       - a revision's author takes a slot as a comment's does, in the body's order;
       - a comment with no author takes grey 605E5C, whatever the slots;
       - "Name [2]" takes Name's ink;
       - Word for Windows draws 9 inks beyond the 10 docx4j knew (§3.5).
       A fresh Word's order isn't known from the 118, which ran in Words that had opened other documents first.
   - **Exit:** as §5 (decided 2026-12-12).
   - **Bridge round gold-n10**, ordered 2026-12-12 (Jason: "Gaps + probe round (Recommended)"): 7 probes
     `comment-ink-*` (`Corpus.commentInkProbe`), each a job of its own so that each opens in a fresh Word:
     - palette: 30 authors;
     - revisions: revision and comment authors interleaved;
     - part-order: comments.xml's order against the body's;
     - names and names-people: the empty author, "Name [2]", "Name [3]" alone, case; the second with a people part;
     - resolved-mix: a resolved parent with an open reply and the reverse, and coloured runs (FF0000, Hyperlink,
       00B050 bold, auto, a yellow highlight), open and resolved;
     - overlap: nested, crossing, a shared start, a reply wider than its parent, a resolved range around an open
       one, three deep.
   - **Built 2026-12-12:** the measured gaps, then gold-n10's rules once it was read (§3.5).
     - **`CommentBalloons`:**
       - Windows' integer HLS (`toHls`, `fromHls`);
       - `tint` (lightness 220) and `fade` (three quarters of the way to 240) in place of the two-ink table and the
         guessed blend;
       - Windows' 20-ink palette (`PALETTE`; the Mac's 10 kept as `PALETTE_MAC`);
       - the slots as a fresh Word gives them: the main document's revision authors first, in body order
         (`BalloonOverlays.revisionAuthors`), then the comment authors in the comments part's order;
       - authors matched as the people part has them (`inkKey`): with one, the name less " [n]" in any case, a case
         variant using up a slot; without one, the name as written;
       - the empty author's 605E5C (`NO_AUTHOR_INK`), taking no slot;
       - a thread faded by its first comment's flag.
     - **Runs in balloon text:**
       - each span carries its run's colour, a theme colour resolved through the document's theme (`WordColors`),
         faded with a resolved thread; auto and none take the balloon's text colour;
       - its underline (`text-decoration`);
       - its highlight (`background-color`, never faded).
     - **Dead ranges:**
       - `CommentMarkers.deadEnd` turns a range's end straight after a table into a tint end
         (`docx4j-comment-<id>-tint`) at the end of the table's last block. It isn't an anchor.
       - `BalloonOverlays` draws the range's "[" and tints it from its start to there.
       - The balloon still stands on the start.
     - **Overlapping tints** as Word's stack (§3.5): one walk of the FO in document order, ranges starting together
       taken thread first, then in the balloons' order.
     - **A reply over its parent's range,** where the parent's is live: its brackets, connector and line are the
       parent's. Under a dead parent it keeps its own (corpus-shape).
     - **A picture in a range** is tinted too: its box, as Word does (the 118's 409867707c, a 96pt image).
   - **Read against Word** (dev renders on r7910, `audit3.py` and `audit3b.py`):
     - **gold-n10's 7 probes,** rendered from their originals (Word's re-saves reorder comments.xml):
       - every box's stroke, fill and connector, every label and run colour, every bracket and every tint is exactly
         Word's, the inks themselves included;
       - underline and highlight are drawn where Word draws them;
       - the one difference in the probes is the body's inline revision marks, outside this CR.
     - **The 54,** each document's inks matched to Word's: brackets 330 of 330; tints the same on every page; no
       colour differs.
     - **The 118,** inks matched:
       - brackets 907 of 913 (were 808), the 6 others on pages the body moves (970fd9303f, d16179a60b);
       - no run colour differs (9 before);
       - no document's inks conflict (21 conflicts before: the "Name [2]" authors);
       - tints the same on every page whose balloons are on Word's page.
     - 2b's exit still holds: 475 of 475 on Word's page; 380 of 381 tops, the other the known exception.
   - **Gate x710/x711** (r7910, fs65 = fs61 + the comments package, javac 21, fork r134):
     - balloons off (x710): identical to x702 everywhere, events equal;
     - balloons on (x711): identical to x703 everywhere (read de-scaled), events equal, no anchor moved or unplaced,
       no overflow in the 118 or the 54.
     Earlier runs of this phase were stopped as the code moved on: x704, x707 and x708. x706, balloons off on the first
     build, was identical to x702.
   - **Exit (§5): met** on x711.
   - **Tests:**
     - `CommentBalloonsTest` +7: the tint, the fade, names with and without a people part, the palette, revision
       authors first and the part's order, a thread's first comment deciding;
     - `BalloonOverlaysTest` +6: a dead range's bracket and tint, run colours and their fade, underline and highlight,
       overlapping tints, revision authors read from a package, a picture's tint;
     - `CommentMarkersMoveTest`: the tint end, both moves;
     - `CommentMarkersFoTest` +1: the tint end, both routes.
4. **A probe round for what is unmeasured** (D13), before anything is built on it. **Ran 2026-12-11 as bridge round
   gold-n7 and read (§3.5).** Left open: a fresh Word's ink order (a one-document job); a comment in a text box written
   in both branches; the band's and the fallback's constants on paper other than Letter with 1in margins. Asked:
   - a page holding two sections of different right margins (per-section `k` is shown by the 118, §3.5);
   - mirror margins and gutters;
   - columns, right-to-left text;
   - anchors in text boxes, footnotes, headers and footers, and deleted or inserted text;
   - more than about 44 one-line balloons a page.
   Then the phase that builds them.
5. **The `mac` target** (D10), after Windows passes its gate:
   - not liveness: the Mac's missing comments are a defect (WD-013), and every referenced comment is drawn on both
     targets;
   - the scale law and tops (§3.2, §3.6);
   - the pane's width, the label's face, reply labels and constants;
   - not the appended A4 pages;
   gated on the 54 probes from Word for Mac 16.115.3.
   **Started 2026-12-12** (Jason: "do phase 5"). The audit is §3.8; the exit (§5) decided the same day (Jason: "Yes,
   as proposed (Recommended)"); the appended pages built after all (D10, Jason: "Decision 1: (c)"). What it builds:
   - `target=mac` taken (no longer `render.comments.target_unbuilt`);
   - `MarkupGeometry`'s Mac geometry: the content's x by its law, the 5 measured tops, the scale held at 296/300
     past the law's range with the pane to the page's edge;
   - the Mac's palette is Windows' (`PALETTE_MAC` goes);
   - the drawing per target: corners, stroke, the box's foot (4.50 below its lines on the Mac), the connector, the
     brackets, the label's fallback face, the cut box "... [n]" and its numbers, and the text below the pane's foot
     where one-line balloons don't fit;
   - the appended pages, as a page sequence after the body, with their paper and the date's format as properties.

   **Built 2026-12-12:**
   - `CommentMarkup.target` takes `mac`; `render.comments.target_unbuilt` is gone.
   - `MarkupGeometry`: the Mac's x law (`macX`), its pane on the grid (`macPaneLeft`, 1081 units, k·H with H in
     Word's pixels), its 5 measured tops, and its scale held at `floor(300·(W − 8.16)/W)`.
   - `CommentBalloons`: the Mac's palette is `PALETTE`.
   - `BalloonOverlays.Decor`, Windows' and the Mac's drawing:
     - the Mac places as Windows does at k 0.76 and draws its box's foot 0.47 lower;
     - its top and foot on its grid;
     - its box and knee from `round((W − mr)·300/72 + 129)` and `+ 19` units;
     - its corners, stroke, connector and brackets;
     - a reply over its parent's range draws no brackets of its own (reply-live), and a reference alone draws "[]"
       there (ref-only).
   - The cut boxes "... [n]": numbered by anchor line down the page, along a line from its last balloon back, the
     numbers running on across pages (`number`).
   - A balloon's text below the pane's foot (`BalloonPlacement.Geometry.mac`).
   - `MacAppendix`, the appended pages.
   - Tests: `MacTargetTest` (new), `MarkupGeometryTest`'s Mac cases (x, pane, 296), and `CommentMarkupFoTest`'s
     `theMacTargetTakesTheMacsGeometry` (was `theMacTargetIsNotBuiltYet`).

   **Dev renders** (r7910, fs65d with the new classes), against the Mac's PDFs:
   - **the 54:** `exit5.py`:
     - geometry exact on 54 of 54 pages;
     - lines and labels 160 of 160; tops 160 of 160; knees 160 of 160;
     - the drawing 160 of 160 (heights to one unit);
     - cut boxes' text and numbers 63 of 63;
     - only cell-ins and cell-del differ, which D3 (a) excepts.
     `colours5.py`: no colour differs, 320 pairs under one match per document.
   - **The appended pages,** 12 probes, 353 entries (`appxcmp.py`): every entry on the Mac's page with its heading
     and text; 339 within 0.5pt, the other 14 comment-appendix-styles' Arial drift.

   **Gate x712/x713, then x714/x715** (r7910, fs66 then fs67 = the final classes; fork r134):
   - balloons off: identical to x710 everywhere (the four corpora, the probes, the 879 and its originals, the 118),
     events equal; balloons on, `target=windows`: identical to x711 everywhere, events equal; no anchor moved or
     unplaced, the same exception counts as x711 (font loading);
   - the `target=mac` renders: §5's exit is met.

   **The 72 later probes on the Mac** (gold-n7 to gold-n9, not in the exit; Mac run 5 against x715's `target=mac`
   renders): 1113 balloons; lines 1057, tops 1094, knees 1111. The differences, by probe:
   - rm-288 and rm-360: the Mac widens its boxes with the pane at its held scale, and docx4j doesn't (as on Windows);
   - comment-mix-hebrew (right-to-left text) and br-tab (the tab's width), open on Windows too (§6, 2c);
   - label-tahoma-calibri: an 8pt Tahoma label's lines;
   - sect-continuous-narrow and -wide: page 2, which starts in the second section, takes the second's scale in both
     Words, and docx4j gave it the first's, on both targets (corrected 2026-12-12: first read, and reported, as the
     Mac taking the second's on a page holding both);
   - mirror and mirror-gutter: 3 boxes each, docx4j's drawn outside the pane (the second follow-up, below); geo-a5:
     the pane 1080 units wide, not 1081; rtl-section: the body's first glyph (a reading artefact of right-to-left
     text);
   - many-60 and many-90: the boxes the Mac draws past the paper's foot, which docx4j doesn't (nothing to see).

   **Found, not changed (Windows):** Word draws a reference-only comment's "[]" at its reference on Windows too
   (gold-n3's ref-only), and docx4j's Windows render draws none. The fix would change the Windows renders, which
   this phase keeps identical. Jason, 2026-12-12: "yes, fix the Windows ref-only brackets as a follow-up". Only a
   document whose own XML has a reference with no range is affected: Word's re-save writes an empty range there, and
   none of the 118, the 879 or their re-saves has one; gold-n3's ref-only does.

   **The follow-up, built 2026-12-12:** a reference alone is drawn as "[]" there on both targets, as docx4j draws an
   empty range (`BalloonOverlays`, the reference-only branch no longer the Mac's alone;
   `BalloonOverlaysTest.aReferenceAloneIsBracketed`). gold-n3's ref-only, rendered from its original with
   `target=windows`: the "[" at 207.92 on paper, Word's at 207.96. Gate x716/x717 (fs68): identical to x714/x715
   everywhere, events equal, as expected (no scored set has a reference alone); the `target=mac` renders meet §5's
   exit as x715's did. Maven: export-fo 196, export-fo-tests 1317 pass.

   **Found, not changed:** on Windows, Word draws a range's "[" 0.07 outside its tint and its "]" 0.29 outside, and an
   empty range's two bars 0.36 apart (gold-n3's live-text, empty-range and ref-only); docx4j draws both on the
   tint's edges, so each "]" stands about 0.3pt left of Word's. Not in any exit so far; a change to it is Jason's
   word.

   **The second follow-up** (Jason, 2026-12-12: "fix those 2 things Found on the 72 later probes, outside the
   exit?"), built 2026-12-12:
   - **A page starting in a later continuous section** takes that section's scale, on both targets. docx4j lays a
     run of continuous sections out as one page-sequence, so where balloons are drawn a part of the run whose right
     margin differs now has page masters of its own, as one whose vertical margins differ has had since CR-031:
     - `ConversionSectionWrapperFactory.process(..., rightMarginParts)`, asked by `AbstractFOExporter.createWrappers`
       through `CommentMarkup.scalesPages`;
     - the masters chosen by the content a page starts with (fork CR-017);
     - each master takes its part's right margin, and the sequence's own take the first part's (a multi-column run's
       masters carry that part's margins, not the first's);
     - the measuring layout records each page's master (`ConfiguredPDFDocumentHandler.startPage`,
       `AnchorPositions.pageMaster`), and a page's balloons take that master's geometry.
     Without balloons nothing changes.
   - **The Mac's box x** comes from the right margin the scale was taken from, `docx4j:markup-right-margin` on each
     master, not the master's own margin. On mirrored margins it had taken the first master the sequence lists, the
     even pages' with the inside margin, and drawn every box outside the pane (mirror and mirror-gutter's 3 boxes
     each). Windows' box x comes from the pane and wasn't affected.
   - **Past the law's range** the box ends 2.64 short of the page's right edge on both targets (`Decor.boxRightX`).
     Its text is laid out at the usual width, which is unmeasured.
   - **The Mac's pane's right** is `round((W − mr)·300/72 + 29.4 + 259.4/0.24)` units
     (`MarkupGeometry.macPaneRight`): 1081 units, A5's 1080.
   - Tests: `BalloonOverlaysTest.aPageTakesItsOwnMastersGeometry` and `aHeldScaleWidensTheBox`,
     `MarkupGeometryTest.macPaneRightOnTheGrid`, `CommentMarkupFoTest.aContinuousRunsPartsEachTheirOwnScale`. Maven:
     export-fo 199, export-fo-tests 1318, core-tests 3497 pass.
   - **The 72 later probes on the Mac** (a render with these classes, against Mac run 5): the differences fall from
     125 to 76. Drawing 38 to 0, knees 2 to 0, geometry 4 to 1 (rtl-section's reading artefact), boxes 8 to 2
     (many-60 and many-90). sect-continuous, rm-288, rm-360, mirror, mirror-gutter and geo-a5 now match; what is left
     is above (the hebrew, br-tab and Tahoma lines, many-60 and many-90). The 54 still meet §5's exit.
   - **On Windows,** against gold-n7 and gold-n9: sect-continuous's page 2 at 218 and 228, as Word draws it; rm-288
     and rm-360's boxes end at 609.36, as Word's do.
   - **Gate x718/x719** (r7910, fs69; fork r134): balloons off identical to x716, and balloons on (`target=windows`)
     identical to x717, everywhere (the four corpora, the probes, the 879 and its originals, the 118, the CR-100
     probes), events equal and the same exception counts. None of the 118 has a continuous break that changes the
     right margin, and no scored document is past the law's range. The `target=mac` renders meet §5's exit as x717's
     did (the 54 and the appended pages), and the 72 later probes differ in 76 places as above.
6. **Hand-off** to the ports: none draws PDF, so a note only.
7. **Revision marks as Word prints them: author inks and change bars** (proposed 2026-12-13; Jason: "draft the
   phase for CR-100 with that option design"). Measured and built 2026-12-14, but for what needs the fork (below).
   - **Why:** docx4j draws an insertion blue and underlined and a deletion red and struck through, in every author's
     colour alike, and draws no change bars. Word, on Windows and on the Mac, draws both in the author's ink ("by
     author", Word's default) and puts a bar in the left margin beside each changed line (All Markup). The neurotic
     bench's triage (2026-12-13, 168 documents) put the colour at about 11 to 14 points a page on tracked pages whose
     lines agree with Word's, and a page whose only ink in Word is a bar scores 40; tracked-change colour was the
     first divergence of 9 of the 168 and a large part of about 20 more.
   - **What is already known** (§3.5, §3.8, gold-n10): the ink palette (20 inks, `CommentBalloons.PALETTE`) and the
     slots (the main document's revision authors first in body order, then comment authors in the comments part's
     order; the empty author 605E5C, no slot) are measured and built for the balloons; the inline marks take their
     author's ink from the same slots (gold-n10: D13438, 0078D4, 498205). Windows and the Mac share palette and rule,
     and both carry the slots across the documents one Word process opens (§3.5: gold-n7, gold-n5's 5th and 11th
     documents; §3.6: cr100-mac-run1). docx4j takes a newly launched Word's order, the deterministic choice. The
     bench's oracle shows what that is worth there (2026-12-13, MuPDF glyph colours on Word for Mac's PDFs): of 495
     single-revision-author documents only 121 (24%) draw their author in slot 1's D13438; 83 of 92 author names keep
     one slot across documents, and the most frequent names split over two or three, so its conversions ran in a few
     long-running Words that map names to slots in first-seen order. The bench's revision inks can't be reproduced from
     the document alone.
   - **The options** (D14, D15):
     - `docx4j.convert.out.fo.revisions.colour` = `fixed` (the code's default: today's blue insertions, red deletions,
       as drawn since 2009) or `byAuthor` (Word's palette and slots, shared with the balloons, so a balloon and its
       author's marks agree); the reference docx4j.properties in docx4j-samples-resources sets `byAuthor` (D14,
       decided);
     - `docx4j.convert.out.fo.revisions.changeBars` = `true` (the code's default and the reference docx4j.properties'),
       or `false`: Word's bar beside each changed line (D15, decided: a behaviour change, so a CHANGELOG "Behaviour
       changes" entry when built);
     - no preset: the three options (`comments`, `revisions.colour`, `revisions.changeBars`) are independent (D15).
   - **To measure first** (a probe round on both Words; the bridge round is Jason's word): the bar's x, width, colour and
     extent (per line, across a page break, in a table cell, in a header or footer, beside a formatting-only change,
     beside a deleted paragraph mark); which marks take the ink (inserted and deleted text, moved text's double
     underline and strike, deleted and inserted table cells and rows, a deleted paragraph mark's pilcrow where shown);
     whether a lone author always takes the first slot on both; the Mac's slot behaviour in a fresh Word.
   - **Measured 2026-12-14** (bridge round gold-n11 on Windows, run mac-run1 on the Mac; §3.9 has the figures):
     - **The bar:** black, 0.72pt, in the left margin, its left edge the lesser of 36pt and half the margin outside
       the text; on the outside of facing pages (mirror margins, or different odd and even headers); each changed
       line's height with its paragraph's space before and after, lines that touch sharing one; always against the
       page's margin (cells, indents, columns, notes, headers and footers alike).
     - **Which lines:** inserted, deleted and moved text; a revised paragraph mark's line; inserted and deleted rows
       and cells; a formatting change on the Mac only; a comment never.
     - **The inks on Windows:** insertions and deletions by author, from the balloons' palette and slots; moves green
       2C6234 whoever moved them, struck through or underlined twice; a lone author D13438; the other parts' authors
       after the body's; the empty author 605E5C.
     - **The Mac's marks** were all B5082E, every author's: its build's rule or that Mac's preference, not known.
   - **Built 2026-12-14** (Jason: "start building CR-100 phase 7"):
     - **The options,** each on its own: `docx4j.convert.out.fo.revisions.colour` (`FOSettings.setRevisionColour`),
       `fixed` in the code and `byAuthor` in the reference docx4j.properties;
       `docx4j.convert.out.fo.revisions.changeBars` (`FOSettings.setChangeBars`), `true` in both.
     - **The inks** are `org.docx4j.model.revisions.AuthorInks` (docx4j-core), which the balloons now draw from too
       (`CommentBalloons` kept its results): a fresh Word's slots, the main document's revision authors, then the
       comment authors, then the other parts' revision authors.
     - **The marks:** `RevisionsAsRuns`, the step that writes the revisions as runs, gives each run its author's ink
       where `byAuthor` is asked (features the FO exporter adds to its own copy: `PP_FO_REVISIONS_BY_AUTHOR`), and
       draws moves (green and doubled; under the `mac` target in their author's ink, as the Mac's moves take its
       insertions' colour). A `w:delText`'s own inline says `color="inherit"` there, `red` otherwise. With `fixed`,
       nothing changes.
     - **The bars:** the same step leaves a marker at each change's start and end (`PP_FO_CHANGE_BAR_MARKERS`: two
       `w:bookmarkEnd` of ids no bookmark has, from 0x40000000, even the start and odd the end; first built as
       `w:commentRangeStart` and `w:commentRangeEnd`, changed after gate x766, below), and at the start and
       end of each paragraph holding one (from 0x60000000, to tell its first and last lines); both routes write them
       as the comments' anchors are (`<fo:wrapper id="docx4j-revision-..." docx4j:anchor="true"/>`); a layout reports
       their lines (the balloons' own where there is one, so a document with both takes no extra layout; else one
       more); `ChangeBars` then puts each page's bars in its overlay as fixed containers 0.72pt wide. Under the `mac`
       target formatting changes are marked too; under `windows` a bar on the right is 0.24 further out.
     - **Without the fork's hooks** (Apache FOP) no marker is written and no bar drawn; with both options off the FO
       is byte for byte the one before (17 probes, both routes).
     - **The layout doesn't move:** the 17 probes' text is where it was with the bars on (every line's baseline and
       extent); in the FO the markers are all that is added, but for an empty changed paragraph's block, which also
       says `white-space-collapse="false"` and is drawn the same.
     - **Against Word** on the docx4j FO renderer (r142), 15 of the 17 probes (table and bars-page-break apart):
       - `windows`: the same bars as Word's, 50 of them; x within 0.05 (Windows' device offset); tops and bottoms
         within 0.36 (docx4j's lines are 15.869 apart, Word's 15.84; the footer's own place); every mark's ink Word's.
       - `mac`: the same bars as the Mac's, 48, the formatting changes' included; x exact; tops and bottoms within
         0.24. The inks are the palette's, not the Mac's B5082E.
     - **Gate x766 and what it changed** (2026-12-14; fs91 against x764, r142, the defaults: `fixed`, bars on; Jason:
       "yes" to fixing the page-count movers and re-gating):
       - **What the gate showed:** the corpora and the CR-100 probes unmoved; one probe down
         (cell-emergency-break-runs, 1.0 to 0.9583); the ndb's re-saves 76 changed, 21 down and 8 up; the commented
         set 33 changed, 7 down. The 17 probes' check (every line where it was) had not met these shapes.
       - **The cause:** the markers were elements in the paragraph's content, and rules that read the content's shape
         answered differently with them there:
         - the section wrappers took a `w:commentRangeStart` for content, so a section's closing empty paragraph, a
           change, was written where it is dropped (the ndb's 8545b37ca3 and 58d11506a5, 3 pages to 5);
         - an insertion holding its paragraph's closing page break had its end marker after the break, which the
           break's step made a block of its own on the next page;
         - an empty changed paragraph's block was written as one with content;
         - the visitor put a marker inside the inline of the run before it (its "current parent"), which kept an
           empty run's inline that is dropped otherwise (8ee210e927, lines 29pt lower);
         - the Word layout rules (`WordLayoutFixups`) ask whether a block is empty and what its first and last
           children are.
       - **The fixes:**
         - the markers are `w:bookmarkEnd` elements, which the conversion's rules already take for nothing
           (`RevisionsAsRuns.isMarker`);
         - no marker is left alone beyond a break: those after the paragraph's closing break go before it, those
           before its opening break after it (`RevisionsAsRuns.keepMarkersWithText`);
         - a paragraph whose content is markers only is written as the empty paragraph it is, the markers in front of
           its mark's space (`XsltFOFunctions.createBlockForPPr`, `ChangeBars.holdsOnlyMarkers`);
         - the visitor writes a marker between the paragraph's runs, as the XSLT does;
         - while the Word layout rules run, each marker is an XML comment in its place (`ChangeBars.hideMarkers`,
           `showMarkers`).
       - **What remains** (the changed documents rendered here, bars off against on; §5): no page-count change; the
         rest are in the renderer, with the FO the same but for the markers: a marker at a run seam inside a word
         changes where an emergency break falls in a cell a few characters wide (cell-emergency-break-runs; the ndb's
         aeb0ace263, a line more), line widths differ by a few hundredths of a point where a marker stands in justified
         or tabbed text, and one document's first page takes its anchored boxes where they went to the second
         (e1047ee31c). They go when the bars are placed from the renderer's reports of marked inlines' lines, with no
         marker element at all (fork fop/CR-088's `anchor-lines`).
     - **Without markers, on the fork's r143** (fop/CR-088, capabilities `anchor-lines` and `decoration-rules`;
       2026-12-14; Jason: "yes" to the marker-free design and to the font's decoration rules):
       - **Why:** after the fixes above, gate x768 still had four small downs in the ndb, the renderer reacting to
         an empty marker element (an emergency break in a narrow cell, a few line widths). An attribute moves
         nothing.
       - **What docx4j writes** where the renderer has `anchor-lines` (`ChangeBars.markersToAttributes`, once the FO
         is written and before the Word layout rules run): `docx4j:change="<n>"` on each run inline of change n;
         `docx4j:change-mark="<n>"` on the block of a paragraph with text whose mark is the change (its last line);
         `docx4j:change="<n>"` on the block of an empty changed paragraph; `docx4j:anchor="lines"`, and an id where
         it has none, on each block holding a change; and no marker. The markers are still how the exporter knows
         where a change is (the step and both routes are unchanged); they are turned into the attributes and
         removed. Without `anchor-lines` the markers stand, as before.
       - **The bars** are placed from the renderer's `change-line` reports (`ChangeBars.barsFromLines`): one for each
         line a change is on, wherever it is drawn, so a change over a page break or over columns has its every line,
         and a header's or a footer's change a bar on every page. A line that is its block's first or last on the
         page (from the block's own `line` reports) takes the block's part of the page, its space before or after.
       - **The layout pass stays.** The reports come while a layout is rendered, and the bars are content of the
         final render's FO (each page's overlay), so they need a layout before it: the balloons' own where there is
         one, else one more. Not avoidable without drawing the bars outside the FO.
       - **The decoration rules:** `docx4j:decoration-rules="font"` on the root where the renderer has
         `decoration-rules` (`DecorationRules`; `docx4j.convert.out.fo.decorationRules=renderer` for its own rules),
         both targets; `docx4j:text-decoration-style="double"` on a run whose every decoration is a double one
         (`w:dstrike`, `w:u w:val="double"`: moved text by author, and any other such run; `TextDecoration`).
       - **Checks on r143, here:**
         - the 17 probes: text unmoved with the bars on, and the FO with the bars on is the FO with them off but
           for the attributes; against Word, `windows` 53 bars, x within 0.05, tops and bottoms within 0.36; `mac`
           51, x exact, within 0.24; bars-page-break's PB1 now has its nine lines (637.42 to 716.76 and 72.00 to
           135.48; Word 637.63 to 716.86 and 72.03 to 135.41);
         - cell-emergency-break-runs lays out as with the bars off;
         - the 73 ndb re-saves the first gate changed: every one lays out as with the bars off (where 20 differed
           with the markers), and the FO is the bars-off FO but for the attributes in all but four, whose inline
           around runs with a `w:bdr` is nested differently (a marker stood between the runs when it was written);
         - the marks probe's rules: an insertion's underline from 0.72 under the baseline and a deletion's strike
           from 2.46 above (the font's, 0.576 thick; on Word's 300 dpi dots 0.72 and 2.40, 0.48, which
           `TextDecorationRulePdfTest` asserts under the device resolution and now passes); moved text's two rules.
     - **Not built, and why:**
       - **A change over a page break or over columns** (bars-page-break's PB1) is barred beside its first and its
         last line only, with a report entry (`render.revisions.bar_partial`): the renderer reports an id once, for
         its first area, so the lines between aren't known. Built on r143 (above); this is what remains on a renderer
         without `anchor-lines`.
       - **A header's or a footer's bar** is drawn on the first page that shows it only, for the same reason. Built
         on r143 (above).
       - **Inserted and deleted cells' squares and balloons,** and the page's scale for them (§3.2a, D3): so the
         table probe's bars are the right lines on an unscaled page.
       - **Double strike and double underline** are FO's single ones (FOP draws no double decoration): the colour is
         Word's, the second rule isn't drawn. Built on r143 (above).
       - **Unmeasured, so not marked:** changes in a text box; table, row, cell and section property changes
         (`w:tblPrChange` and the like); numbering changes; a changed line whose paragraph's rows are further apart
         than a rule (cell margins between changed rows).
       - **The page's parity** for facing pages is the page's place in the document, not its printed number.
     - **Tests:** `AuthorInksTest` (7) and `RevisionsAsRunsTest` +6 in docx4j-core-tests; `ChangeBarsTest` (10) in
       docx4j-export-fo, Word's figures as its constants; `RevisionMarksFoTest` (7) in docx4j-export-fo-tests, the 17
       probes as fixtures (`revision-marks/`), both routes.
   - **Where:** the inline marks in docx4j's FO (the deleted- and inserted-text writers; the colour from the slot map
     `CommentBalloons` builds, moved where both can use it); the bars as page overlays from the anchors' line extents,
     as the balloons' brackets are drawn (D8), so no layout changes.
   - **Exit:** with the options on, the probes' marks and bars at Word's (colour exact, bar position within 0.05pt);
     the bench's tracked pages whose lines agree rise towards their no-colour scores; with `changeBars=false` and
     `revisions.colour=fixed`, every render identical to today's (gate: balloons off and on, both targets); with the
     defaults, the gate's movers are the tracked documents' bars only.

## 7. Decisions for Jason

| # | Decision | Options | Recommendation |
|---|---|---|---|
| D1 | Which outputs | (a) PDF via FO only; (b) PDF and HTML | (a). The pane and scale are a page's; HTML has no page. HTML could list comments later if asked. **Decided as recommended, Jason 2026-12-11: "others as recommended"** |
| D2 | When balloons are drawn | (a) on request, a property, off by default; (b) always where a document has comments | (a): Word's own output depends on the application's view, not the document (§3.1), and today's users get none. `docx4j.convert.out.fo.comments=balloons`. **Decided as recommended, Jason 2026-12-11: "others as recommended"** |
| D3 | What goes in the pane | (a) comments only, with Word's balloon option pinned to show revisions inline (the bench's oracle); (b) comments and formatting changes ("Formatted: ..."), Word's balloons mode; (c) every change in balloons | (a): with revisions inline, ordinary insertions, deletions and formatting changes bring no balloon and no pane (120 bench documents), so only comments (and inserted or deleted table cells, to measure) do; docx4j draws the changes inline already. The goldens' script pins the option (§3.1). (b) later if asked. **Decided (a), Jason 2026-12-11, "comments only but advise if Word includes deleted table cells or rows": advised §3.2a, deleted cells yes (one corpus and one commented document), rows no, inserted cells unmeasured** |
| D4 | How balloons find their anchors | (a) two layouts: the first's area tree gives each anchor's page and y, the second draws the balloons; (b) a fork feature placing side notes at layout | (a): no fork change, docx4j already has the area-tree pre-pass, and the pane doesn't move the body. (b) only if (a) can't stack balloons as Word does. **Decided as recommended, Jason 2026-12-11: "others as recommended"** |
| D5 | How the page is scaled | (a) a fork page-master extension: the page's content painted under Word's transform `k 0 0 k 0.96 ty cm`; (b) a wider page laid out, the PDF scaled to the paper afterwards | Ask the fork session to size (a) first: it is one transform per page, on every page of the document (§3.2); (b) if (a) is large. Either keeps the body's layout. **Decided as recommended, Jason 2026-12-11: "others as recommended"**. **Sized 2026-12-11 by the fork session** (nothing built): (a) is about 2 to 2.5 days to build and hand over. A scratch IFRenderer overlay on r131 already draws it in PDF, IF XML and AT XML: `docx4j:paint-transform="k tx ty"` on each simple-page-master (Word's three numbers, lower-left origin), one IF group a page, so every line, link rectangle, bookmark destination and pattern matrix lands at Word's place within 0.0001pt, and an IF replay can't apply it twice. The pane is a fixed block-container in region-before's static content, the balloons fixed containers past the paper's edge, both drawn under the transform; layout is unchanged in either mode. Caveat for D4: a fixed container lands on the page where its carrier is laid out, so a reference on a later page of a split paragraph needs another carrier (a per-page marker is one candidate, untested). Against (b): rules that read the page's width would see a wider page, and every annotation would need moving. Building (a) is Jason's word; its gate is a control with 0 movers, then phase 2 writing the attribute. |
| D6 | The golden basis | (a) Word for Windows on the VM, markup set explicitly in the script (a bridge round for phase 1 and the 128's goldens); (b) the bench's Word for Mac PDFs | (a): it is every other corpus's basis (the ndb pilot's Windows page edges agreed with the bench's Mac PDFs, §3.4, but balloons are unchecked). The bench's laws (§3.2) are the hypotheses phase 1 tests. **Decided as recommended, Jason 2026-12-11: "others as recommended"** |
| D7 | Liveness | (a) Word's rule as the bench measured it (§3.2), checked on Windows; (b) every referenced comment gets a balloon | (a), if phase 1 confirms it on Windows: 99 of the 128 are compare redlines, where dead range ends are common. **Decided as recommended, Jason 2026-12-11: "others as recommended"**. **Phase 1 did not confirm it (§3.5):** Windows draws every referenced comment's balloon (501 of 501 in the 118; the Mac 338). On the Windows basis (D6) the rule is (b). **Re-decided 2026-12-11, Jason: "yes, D7: Windows by default, Mac's rule by choice"**: (b) by default; (a) with `docx4j.convert.out.fo.comments.target=mac`, which brings the Mac's other measured rules with it (§4). **Liveness narrowed by D10** (Jason 2026-12-11: "D10 we regard the Macs missing comments as a defect, so don't replicate that aspect"): the Mac's missing comments are WD-013, a defect, so both targets draw every referenced comment; the `mac` target keeps the Mac's other rules. |
| D8 | Fork hooks for placement (review B2, B3) | (a) the fork reports each anchor marker's page, x and line top and bottom through a user-agent callback, and accepts per-page overlay content keyed by page index; (b) docx4j derives y from FOP's area tree and carries the balloons in the FO | (a): nothing in docx4j yields an anchor's y; the area tree carries no absolute positions (inferred), so (b) would re-derive the renderer's arithmetic through cells, columns, spacing and footnotes; and a page inside one split paragraph has no block to carry its balloons. Sized with D5 (the fork session asked 2026-12-11). **Decided as recommended, Jason 2026-12-11: "CR 100 decisions  as recommended"** **Sized 2026-12-11 by the fork session** (nothing built; notes `~/fop-session-tools/2026-12-11-anchors-overlay/README.txt`): **hook 1, anchors, 1 to 1.5 days.** The marker is an empty `<fo:wrapper id>`: FOP gives it a zero-width area. Callback `FOUserAgent.setAnchorListener` reports id, page-index (0-based, IF's), page-sequence, x, line-top, line-bottom and baseline (pt, top-left origin, before the transform); a block-level id gives the block's top and bottom. It fires on render to PDF or IF (a null-stream IF render will do), not on an IF replay. Measured: lines identical with markers on, in FOP's layout and in Word mode on two ndb documents (147 and 77 markers); glyphs on a marker's line move sideways by up to 0.066pt. The measuring layout's balloon heights can come through the same callback. **Hook 2, overlays, 2.5 to 3 days, as FO, not a callback:** `<fo:static-content flow-name="docx4j-overlay-<page index>">` in the page-sequence holding that page, with fixed block-containers in page units. The fork lays it out at the page's end, as CR-018 measures headers, and draws it after the regions, inside D5's group. Since the overlay is the same FO the measuring layout measured, line breaks match by construction. Page index is a stable key for the same FO, fonts and settings. The overlay content takes role="artifact" for tagged PDF. **Together with D5 and D9: 5.5 to 6.5 days as one fork CR** (6 to 7.5 separately), or two drops: D5 with D9, then D8. Capabilities `page-paint-transform`, `anchor-positions`, `page-overlays` (the 45th to 47th), or one. D8 (b) not recommended even as a fallback: the AT XML has relative positions only. |
| D9 | Who draws the pane (review S2) | (a) the fork, from the page's transform attribute; (b) docx4j, a fixed container written after `WordLayoutFixups.apply` in every page master | (a): a section without a header has no region-before, headers are written per master, and the fixups and the header/footer pre-pass read that static content. **Decided as recommended, Jason 2026-12-11: "CR 100 decisions  as recommended"** **Sized 2026-12-11:** 0.5 day on top of D5, useless without it. A separate attribute, `docx4j:markup-pane="x y width height"` (pt, page units, top-left origin), filled grey 0.949 inside the page group before anything else. docx4j computes it per target and per section (W − mr + 7.16, the width, the 0.25pt extra on Windows), so Word's constants stay out of the fork. |
| D10 | The `mac` target's scope | (a) a later phase after Windows' gate: liveness, the scale and tops, pane width, label face, reply labels and constants, without the appended A4 pages, gated on the 54 probes from 16.115.3; (b) built with Windows in phase 2; (c) appended pages too | (a): the appended pages change the page count and depend on the Mac's paper and locale; the bench's PDFs are from another build. **Decided in part, Jason 2026-12-11: "D10 we regard the Macs missing comments as a defect, so don't replicate that aspect"**: the target does not replicate WD-013; every referenced comment is drawn. The rest of (a) (a later phase, without the appended pages) **decided as recommended, Jason 2026-12-11: "CR 100 decisions  as recommended"**. **The appended pages re-decided 2026-12-12, Jason: "Decision 1: (c)"**: the `mac` target draws the Mac's cut box, "... [n]", and appends the pages listing the cut comments, the paper and the date's format as properties, A4 and day/month/year by default as the Mac measured (§3.8). |
| D11 | Views | (a) balloons in the markup view only; (b) also with `FOSettings.setView(ACCEPTED or ORIGINAL)` | (a) at first: Word prints balloons with markup; CR-043 §15 removes comments whose range is emptied in the other views. **Decided as recommended, Jason 2026-12-11: "CR 100 decisions  as recommended"** |
| D12 | Stock FOP | (a) no balloons, with a ConversionReport entry; (b) D5's option (b), a wider page and the PDF scaled after, as a fallback | (a): (b) would be a second implementation of everything for a configuration the fidelity work doesn't use. **Decided as recommended, Jason 2026-12-11: "CR 100 decisions  as recommended"** |
| D13 | Unmeasured geometries and anchors (review S6) | (a) one probe round before the phase that builds them (§6 phase 4), with a ConversionReport entry and no balloon until then; (b) build on guesses | (a). **Decided as recommended, Jason 2026-12-11: "CR 100 decisions  as recommended"** |
| D14 | Revision mark colour (phase 7) | (a) an option, default `fixed` (today's blue and red), `byAuthor` Word's inks; (b) `byAuthor` by default | (a): today's output stays as it is for every caller; the markup preset switches it on where Word's print is wanted. **Decided 2026-12-13** (Jason: "keep fixed as the default in the code; byAuthor as the setting in our samples-resources docx4j.properties"): the code's default is `fixed`, as every release has drawn since 2009 (216271a7b, docx4j 2.2; all 98 tags); the reference `docx4j-samples-resources/src/main/resources/docx4j.properties` sets `docx4j.convert.out.fo.revisions.colour=byAuthor`, with a comment saying the code's default is `fixed`. |
| D15 | Change bars and the preset (phase 7) | (a) a change-bar option, default off, and `comments=balloons` with a target turning colour and bars on; (b) separate options only, no preset | (a): one setting for "as Word prints All Markup"; each part can still be set alone. **Decided 2026-12-13** (Jason: "i think the three separate options are clear. both the code default and the reference docx4j.properties should set changeBars=true"; the preset judged needless complexity): (b), three independent options (`comments`, `revisions.colour`, `revisions.changeBars`), no preset; `changeBars` is `true` in the code and in the reference docx4j.properties. Every PDF of a tracked document gains Word's bars, which docx4j never drew: a CHANGELOG "Behaviour changes" entry when built, `changeBars=false` the way back. |

## 8. Risks

- **Word's markup depends on the application's state** (§3.1): the goldens' script has to set every view option, or
  a cut is not reproducible. The runner's script gains the settings for this set only.
- **Mac and Windows differ** in the scale, the pane, liveness, labels and cut balloons (§3.5 to §3.7). They are
  measured, and the target property chooses between them (D7).
- **Balloons that don't fit a page** are measured (§3.5's page foot). Unmeasured: more than about 44 one-line
  balloons a page.
- **More layouts:**
  - a commented document with markup on takes a measuring layout for balloon heights and one more layout;
  - a NUMPAGES document takes three;
  - the anchor callback must agree with the final layout, which is checked.
- **Memory:** the anchor facts for a long document (a 109-page document is in the 118) are held per page. Read them
  through the callback, not a whole-document area tree.
- **The fork's hooks** (D8, D9) add to D5's 2 to 2.5 days. Until the fork session sizes them, phase 2's size is
  unknown.
- **Licence:** the bench is AGPL-3.0: cited only. jubarte-redlines is Apache-2.0 like docx4j: its fitted constants
  may be used with attribution (a NOTICE entry), but they are Word for Mac's; phase 1 checks them on Windows first.
- **Authors' inks:** Word assigns an author's colour by the order within its session (§3.2, §3.6).
  - With a fresh Word per job, Windows gave the palette in the order of first appearance of authors.
  - Whether that's the order of `comments.xml` or of the body is unsettled; one probe would tell.
- **The scorer's sharpness:** a 0.25pt shift of the whole page costs a pixel scorer 0.28; ours scores lines, so the
  scale's top and the 0.24pt grid matter less, but the scale `k` must be exact for line positions.

## 9. References

- neurotic_docx_bench: `scripts/comment_balloons_0929/README.md`; `scripts/formula_archive/README.md` (markup_pane_scale,
  comment_balloons); `scripts/word_balloon_spec.py`; the bench session's summary of jubarte's laws (2026-12-11).
- jubarte-redlines (Apache-2.0), main ffa545f15e84: `docs/WORD_COMMENT_BALLOONS.md`;
  `crates/jubarte-render/src/convert/{pdf,comments,mod}.rs`.
- docx4j-ts-editor: `docs/change-requests/ED-005-notes-comments.md` (12.21 to 12.49);
  `packages/editor-model/test/fixtures/review/session-notes.md` section 5; `docs/change-requests/ED-005-notes-e4g-hardening.md`
  note 12.33.
- docx4j-core-ts: `docs/change-requests/CR-002-content-api.md` §3.8, §38, §54; `fixtures/revisions/check32/`.
- docx4j CR-043 §15 (the comment rule under accepted and rejected revisions).
- docx4j-portfolio: `docs/office_output_methods.md` (markup hidden in the goldens' script).
- The ndb corpus: the 128 set aside 2026-12-08, `fidelity\ndb\commented` and `fidelity\ndb\split.tsv` on the VM share.

## 10. Review (Fable, 2026-12-11)

Jason: "have fable review the CR-100 design". This was a read-only review of §4 to §8 against §3's measurements and
docx4j's code (FORendererApacheFOP, AbstractFOExporter, AbstractPlaceholderLookup, FOPAreaTreeHelper,
LayoutMasterSetBuilder, WordLayoutFixups, FopCapabilities, docx2fo.xslt, Paginate and PaginationAreaTreeHandler,
AbstractVisitorExporterGenerator, AbstractConversionSettings).

**Verdict:** ready with changes. D5 (a) can be built as sized. Phase 2 as first written was not ready: three
mechanisms D4 relied on (balloon heights, an anchor's y, a per-page carrier) don't exist, and two probably need fork
hooks, so "D4 (a): no fork change" wasn't true in practice.

**Checked against the code** by docx4j-76 before this was written (✓):
- `FORendererApacheFOP` throws when FOP's page-sequence count differs from the sections';
- `AbstractPlaceholderLookup.FIRST_PASS_DUMMY_VALUE` is "00";
- `LayoutMasterSetBuilder` skips the area-tree pre-pass where the fork measures region extents;
- neither `docx2fo.xslt` nor the visitor route handles comment markers.

**Blocking, all addressed in §4:**
- **B1. Balloon heights aren't in the first layout.** The page-foot rules need them line by line, and balloon text
  isn't drawn at `k` times its style's size. Addressed by a measuring layout.
- **B2. Nothing yields an anchor's y.** Addressed by D8 (a), the fork's callback.
- **B3. The carrier is a page-level problem.** Addressed by D8 (a), per-page overlays.

**Significant:**
- **S1, the two layouts can differ:** NUMPAGES' "00", so three layouts and an invariant check (§4).
- **S2, the pane in region-before:** D9 (§4).
- **S3, three markers a comment:** start, end and reference (§4).
- **S4, both conversion routes:** one common writer (§4).
- **S5, the switch's setter, the views and stock FOP:** §4, D11, D12.
- **S6, geometry beyond the 10 measured and unmeasured anchors:** §4, §6 phase 4, D13.
- **S7, the gates:** explicit exit criteria per part (§5).

**Minor, corrected:**
- §4's Mac pane width: 259.4 measured, not 257.3;
- §4's liveness reference: §3.5 for the default;
- §6 phase 3 no longer lists formatting-change balloons, which D3 (a) excludes;
- §8's stale items on the Mac and the page foot;
- the ink-order question added to §8;
- the memory risk added to §8.
- D5's row keeps the Mac's `0.96` as measured on the Mac. Windows' x is about 0 (§3.5), so the transform takes the
  target's value.

**Gaps it named in §4**, now listed there or in §5:
- balloon sizes not `k` times the style's;
- the pane 0.25pt taller than the scaled page, and past the paper on Windows;
- the "..." box;
- connectors fanning out from moved stacks;
- stacking order along a line;
- multi-paragraph comments in one box;
- the thread key;
- Windows' reply label;
- the fall-back to the page's height;
- the range's tint and brackets.

## 11. Code review (Fable, 2026-12-12)

A read-only review of phases 2a to 2c's code by Claude Fable 5.2, run from this session. Jason: "let's have fable review
the code ... be sure to tell fable about the grid findings". Its findings, checked against the code, and what became of
them (§6, 2c's follow-up of 2026-12-12):

**Fixed:**
- a field's instruction drawn in the balloon (w:instrText is a Text too);
- the comment styles found by English id only (a localised Word's ids);
- a balloon failure (the measuring FO, a NaN anchor through `num()`) losing the whole PDF;
- the tint reaching a footnote's body or a float inside the range;
- the scale law unguarded past k 1 or a denominator of 0;
- `target=mac` selectable before phase 5;
- `TextMeasurer.hasChar` outside the typeface's lock for single-byte fonts;
- non-Latin text in the Latin face (now per character, through `RunFontSelector`; right-to-left layout still open).

**Built from its proposal:** the run model, with lines read from the measuring layout (§6). gold-n9 then measured
what it left as guesses: the per-line rule, a mark's face, w:br.

**Recorded, not built:**
- the band from a sequence's first master, where a title page's differs (no probe yet);
- a renderer with the transform but not the overlays drawing the pane without balloons and without an entry;
- the FO-dump path carrying markers;
- a comment taller than the measuring page;
- the root tag found by string search.

**On the printer's resolution:** hold the device as one value (dpi, the pane constant, the tops table, the snaps),
chosen once per conversion, so that no class holds a literal 300. This is for the planned re-cut on Microsoft Print to
PDF (portfolio `docs/word_device_grid.md`).

**§10's corrections landed:** B1 to B3 and S1 to S6, and the gaps §4 lists. Partly landed: S1's check compares pages,
not y; and §4's report entry for a comment outside the main story isn't written.
