# CR-100: comment balloons in PDF output, as Word prints them with markup

Status: PROPOSED 2026-12-11 (Jason: "draft the CR. ask ts-editor about comment balloons, since it ran a number of
probes to pin down the behaviour"). D1 to D7 (§7) await him. Phase 0's census is done (§2). The probes Jason
remembered turn out to be neurotic_docx_bench's, not ts-editor's: ts-editor never probed balloons (its reply,
2026-12-11), the bench measured them on Word for Mac in late September and early October (§3.2).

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

- **Comments:** 508 in all, median 2 a document, 90th percentile 8, at most 17. One document has none in
  `comments.xml` (its marks only). 54 documents hold 117 replies (`w15:paraIdParent`), 6 hold 11 resolved comments
  (`w15:done="1"`), 11 comments have more than one paragraph.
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

### 3.2 Measured by neurotic_docx_bench, Word for Mac 16.x (cited, not copied: the bench is AGPL-3.0)

- **Which comments get a balloon** (`scripts/comment_balloons_0929`, rounds 1 to 6, 2026-09-29 to 10-03): a comment
  gets one when the body references it, and its `w:commentRangeEnd`, if any, is live: inside a paragraph with
  content before it (text, deleted text, a drawing, an object, a symbol, a tab, another comment's reference), or with
  its own range start before it in that paragraph; and, for a reply, when its parent gets one. A range end at body
  level (between paragraphs, after `</w:tbl>`) or first in its paragraph is dead: no balloon for that comment or its
  replies. The rule predicts Word's balloon count for 151 of 151 bench documents with comments. Word's own compare
  keeps the source's range-end layout, so its redlines often have dead ends, and no balloon.
- **No live balloon on a page, no pane:** the page is drawn as without markup (612pt wide for Letter).
- **The page scale and the pane** (`scripts/formula_archive/README.md`, markup_pane_scale, fitted 2026-10-03 over 14
  geometries and validated on 410 corpus PDFs): with a pane, the page's content is scaled by
  `k = floor(300·(W − 8.64)/(W − mr + 265.68))/300` (`W` the page width, `mr` its right margin, in points), and the
  pane is 257.3pt wide, starting 9.15pt past the text's right edge ("from x=0.96"), its top "placed by the exact fit
  half-grid down" (the archive's words). The paper keeps its size.
- **Balloon geometry** (`scripts/word_balloon_spec.py`, harvested from every corpus comment PDF): a grey pane fill
  (0.949); rounded boxes filled in a tint of the author's colour, labelled "Commented [initials#]"; a dashed connector
  in the author's colour from the anchor to the box's left edge; the commented range tinted; text insets, font sizes
  scaled with `k`, line pitch and stacking gaps measured per balloon. Resolved comments faded. The laws are written up
  in jubarte-redlines' `docs/WORD_COMMENT_BALLOONS.md`, which is not on this machine: asked of the bench session
  2026-12-11; §3.2 is to be completed from its answer.

### 3.3 Seen elsewhere

- ts-editor, Word 15, by eye (2026-09-30, Jason's session; `docx4j-ts-editor` `fixtures/review/session-notes.md`
  section 5, ED-005 note 12.33 item 4): a formatting change shows in All Markup as a balloon, "Formatted: Font:
  Bold", and its balloon and change bar stay drawn under the Original view.

### 3.4 Not measured on Windows

Nothing above has been measured on Word for Windows, which is docx4j's golden basis (Word 365 on the VM, WordGoldenRunner).
For the uncommented documents the two agreed where checked: the ndb pilot's 20 Windows goldens placed page edges as the
bench's Mac PDFs do (2026-12-08). Balloons are unchecked. Phase 1 measures Windows before anything is built: the liveness rule, the scale law and pane, a balloon's box, text and connector, the stacking of balloons and
what happens to those that don't fit a page, replies, resolved comments, and formatting-change balloons.

## 4. What docx4j would do

**Scope:** PDF via FO, on request (D2). HTML output is not in scope (D1). The model, text extraction and the
other outputs are untouched.

**The page, scaled, with the pane** (on a page with a live balloon):
- The layout of the body doesn't change: Word scales the whole page's content by `k` and keeps every line where it
  was. So docx4j lays the document out exactly as now, and the pane is drawn beside it.
- How the scale is drawn is the open technical question (D5): FOP has no page scale. Either the fork scales a page's
  content in its PDF painter (a page-master extension), or docx4j lays each page out on a wider page-master (the
  page's width plus the pane's, over `k`) and the PDF is scaled to the paper after rendering. The first keeps one
  layout; the second needs no fork change but rewrites the PDF.

**Balloons placed where the anchors fell** (D4):
- A balloon's top follows its anchor's line, and balloons stack downwards so as not to overlap, so placing them needs
  the anchor's position on its page: a layout fact.
- docx4j already lays a document out twice where it must (NUMPAGES documents, and the header and footer extents'
  area-tree pre-pass, `FOPAreaTreeHelper`). Since the pane doesn't move the body, the first layout's area tree gives
  every anchor's page and y (an `id` on each comment's reference), and the balloons go onto those pages in the
  second, as absolutely positioned containers in the pane. No fork change; one more layout for a commented document
  with markup on.
- Liveness (§3.2) decides which comments get one; a page with none gets no pane.

**What a balloon holds:** the label ("Commented [initials#]" and its reply form), the comment's paragraphs in the
comments part's formatting scaled by `k`, the author's colour and tint, the connector and the range's tint, faded
when resolved. Formatting-change balloons ("Formatted: ...") are D3.

**Switch:** `docx4j.convert.out.fo.comments` (D2): `none`, as today, by default; `balloons` draws them.

## 5. Gates and acceptance

- **A new fidelity set, ndb-commented:** the 128 on r7910, with Word goldens cut on the VM with markup shown
  explicitly (D6), scored with balloons on. Its baseline is today's docx4j (no balloons), so phase 2's gain is the
  measure; the 872 and the four corpora must not move (balloons off is the default).
- **Probes:** phase 1's Windows round, kept as the regression set (`docx4j-layout-fidelity` `Corpus.java`).
- **Office check:** not needed; nothing in the docx changes.

## 6. Phases

0. **Census:** done (§2).
1. **Word's rule on Windows** (a bridge round, Jason's word, D6): probes for the liveness rule, the pane and scale over
   Letter and A4 and three right margins, one to many balloons a page (stacking, the page foot), replies, resolved,
   long and multi-paragraph comments, author colours, formatting-change balloons; and the 128 cut with markup shown.
   Read against the bench's Mac laws (§3.2).
2. **The pane, the scale and comment balloons** in PDF via FO, on the switch; the two-layout placement (§4); gate on
   ndb-commented, the 872 and the corpora unchanged.
3. **Replies, resolved comments and formatting-change balloons**, as D3 decides; gate again.
4. **Hand-off** to the ports: none draws PDF, so a note only.

## 7. Decisions for Jason

| # | Decision | Options | Recommendation |
|---|---|---|---|
| D1 | Which outputs | (a) PDF via FO only; (b) PDF and HTML | (a). The pane and scale are a page's; HTML has no page. HTML could list comments later if asked |
| D2 | When balloons are drawn | (a) on request, a property, off by default; (b) always where a document has comments | (a): Word's own output depends on the application's view, not the document (§3.1), and today's users get none. `docx4j.convert.out.fo.comments=balloons` |
| D3 | What goes in the pane | (a) comments only; (b) comments and formatting changes ("Formatted: ..."); (c) every change in balloons (Word's "Show revisions in balloons") | (b) if phase 1 shows Word's default print does it (ts-editor saw it on screen in Word 15), since 83 of the 128 have formatting changes; else (a). Not (c): insertions and deletions stay inline, as docx4j draws them now and as the bench's PDFs show them |
| D4 | How balloons find their anchors | (a) two layouts: the first's area tree gives each anchor's page and y, the second draws the balloons; (b) a fork feature placing side notes at layout | (a): no fork change, docx4j already has the area-tree pre-pass, and the pane doesn't move the body. (b) only if (a) can't stack balloons as Word does |
| D5 | How the page is scaled | (a) a fork page-master extension scaling the page's content when painting; (b) a wider page laid out, the PDF scaled to the paper afterwards | Ask the fork session to size (a) first; (b) if (a) is large. Either keeps the body's layout |
| D6 | The golden basis | (a) Word for Windows on the VM, markup set explicitly in the script (a bridge round for phase 1 and the 128's goldens); (b) the bench's Word for Mac PDFs | (a): it is every other corpus's basis, and the Mac's page edges differ. The bench's laws (§3.2) are the hypotheses phase 1 tests |
| D7 | Liveness | (a) Word's rule as the bench measured it (§3.2), checked on Windows; (b) every referenced comment gets a balloon | (a), if phase 1 confirms it on Windows: 99 of the 128 are compare redlines, where dead range ends are common |

## 8. Risks

- **Word's markup depends on the application's state** (§3.1): the goldens' script has to set every view option, or
  a cut is not reproducible. The runner's script gains the settings for this set only.
- **Mac and Windows may differ** in the scale, the pane and balloon layout: phase 1 decides; nothing is built on the
  Mac's numbers alone.
- **Balloons that don't fit a page** (many comments near a page's foot): Word's behaviour there is unmeasured; it
  may push them down, carry them over or clip them.
- **Two layouts** cost a commented document a second render with markup on; NUMPAGES documents already pay that.
- **Licence:** the bench and jubarte-redlines are AGPL-3.0. docx4j cites their measurements; no code comes across.

## 9. References

- neurotic_docx_bench: `scripts/comment_balloons_0929/README.md`; `scripts/formula_archive/README.md` (markup_pane_scale,
  comment_balloons); `scripts/word_balloon_spec.py`.
- docx4j-ts-editor: `packages/editor-model/test/fixtures/review/session-notes.md` section 5;
  `docs/change-requests/ED-005-notes-e4g-hardening.md` note 12.33.
- docx4j-portfolio: `docs/office_output_methods.md` (markup hidden in the goldens' script).
- The ndb corpus: the 128 set aside 2026-12-08, `fidelity\ndb\commented` and `fidelity\ndb\split.tsv` on the VM share.
