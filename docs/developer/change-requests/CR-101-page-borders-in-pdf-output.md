# CR-101: Page borders (`w:pgBorders`) in PDF output

Status: ACCEPTED 2026-12-15, D1 to D6 as recommended (Jason: "CR-101 decisions as recommended. commit then
implement."). Proposed 2026-12-13 (Jason, of the bench's tier-1 items 4 and 5: "schedule these as well"). Word's side
is measured (rounds page-borders, wpb01 to wpb12, and page-borders-cont, wpc01 to wpc09, §1); the population is counted
(§4). Phases in §5; decisions in §6.1. 2026-12-15: phase 1 BUILT (§3.1; gate x810/x811 PASS, 0 movers); phase 0's
round page-borders-2 (58 probes, ordered the same day, D6) READ (§1.1); phase 2 BUILT on it (§3.1; gate x814/x815
PASS, 0 movers); both at 3d13f85f0. Phase 3 (art borders) DEFERRED (Jason, 2026-12-15: "Phase 3, art borders is
deferred"); art borders stay reported as left out. Left over: the Mac's wpb10 to wpb12 singly (phase 0's last item).

## 0. Summary

A section's `w:pgBorders` draws a border around each of its pages. docx4j reads none: the element is bound
(`SectPr.getPgBorders()`), and nothing in docx4j-core or docx4j-export-fo calls it, so a PDF has no page border at
all. 47,158 of the load survey's 3.24 million documents (1.45%) have one (§4).

This CR draws them in the PDF: the plain and compound line borders as Word places them (§1's rules), on the pages
`w:display` names, in front of or behind the text as `w:zOrder` says. It can be done in standard XSL-FO, without the
FO renderer fork (§3). Art borders (15% of the documents with a border) are the open question (D1).

## 1. What Word does (measured)

Round page-borders, 2026-12-13: 12 probes from `docx4j-layout-fidelity/tools/word_page_probes.py` (set page-borders;
`--read <pdf dir>` prints each PDF's filled and stroked rectangles on page 1, in points from the page's top left).
Word for Windows 16.0.20326.20440 (`~/claude-scratch-archive/docx4j/page-borders-results/`) and Word for Mac 16.115.3
(`~/claude-scratch-archive/docx4j/wpg-mac/out/`). Every probe is A4 (595.3 by 841.9 pt) with margins of 72 pt and
header and footer distances of 35.4 pt, and unless noted its border is single, `w:sz` 4 (0.5 pt), `w:space` 24, black,
on all four sides. The rectangles below are Word for Windows'; x0 y0 x1 y1.

| Probe | `w:pgBorders` | Left rule | Top rule | Right rule | Bottom rule |
|---|---|---|---|---|---|
| wpb01 | offsetFrom text (the default) | 47.54 48.02 48.02 794.16 | 48.02 47.54 547.41 48.02 | 547.42 48.02 547.90 794.16 | 48.02 794.16 547.41 794.64 |
| wpb02 | offsetFrom page | 24.00 24.48 24.48 817.68 | 24.48 24.00 570.94 24.48 | 570.94 24.48 571.42 817.68 | 24.48 817.68 570.94 818.16 |
| wpb03 | offsetFrom text, space 4 | 67.46 67.94 67.94 774.24 | 67.94 67.46 527.49 67.94 | 527.50 67.94 527.98 774.24 | 67.94 774.24 527.49 774.72 |
| wpb06 | display firstPage (two pages) | as wpb01, on page 1 only | | | |
| wpb07 | display notFirstPage (two pages) | as wpb01, on page 2 only | | | |
| wpb08 | offsetFrom text, with a header and a footer | 47.54 11.28 48.02 830.64 | 48.02 10.80 547.41 11.28 | 547.42 11.28 547.90 830.64 | 48.02 830.64 547.41 831.12 |
| wpb09 | as wpb08, with `w:bordersDoNotSurroundHeader` and `w:bordersDoNotSurroundFooter` | as wpb01 | | | |
| wpb10 | top and bottom only | none | 72.02 47.54 523.41 48.02 | none | 72.02 794.16 523.41 794.64 |
| wpb12 | offsetFrom page, zOrder back | as wpb02, painted before the text | | | |

Each corner is a square of the rules' width, drawn on its own (twice), so a border of four sides is 12 rectangles.

The rules these give:

- **offsetFrom text** (the default, and what an absent attribute means): each rule's inner edge is `w:space` outside
  the text area, so its outer edge is at margin − space − width (wpb01: 72 − 24 − 0.48 = 47.52; wpb03: 72 − 4 − 0.48
  = 67.52). The horizontal rules run between the vertical ones.
- **offsetFrom page**: each rule's outer edge is `w:space` from the page's edge (wpb02: 24.00; the right rule's outer
  edge at 595.3 − 24 = 571.3; the bottom's at 841.9 − 24 = 817.9).
- **The header and the footer are surrounded** under offsetFrom text where the section has them: the top rule is
  measured from the header distance, not the top margin (wpb08: outer edge at 10.80, which is 35.4 − 24 − 0.48), and
  the bottom rule from the footer distance (831.12, which is 841.9 − 35.4 + 24 + 0.48). The left and right rules stay
  where they were, and grow to meet them. `w:bordersDoNotSurroundHeader` and `w:bordersDoNotSurroundFooter` (in the
  settings part) put the top and bottom rules back at the margins (wpb09 is wpb01). wpb01 has no header or footer
  part, and its rules are at the margins. Not measured: a header taller than its distance allows (which moves the
  body down), one of the two settings alone, and whether an empty header part counts.
- **`w:display`**: firstPage draws the border on the section's first page only (wpb06: page 2 has no path), and
  notFirstPage on every page but the first (wpb07: page 1 has none).
- **Fewer than four sides**: a top and a bottom rule alone span the text width, margin to margin (wpb10: 72.02 to
  523.41), not the width a boxed border would have.
- **double** (wpb04: `w:sz` 24, 3 pt, space 12): three bands of 2.88 pt, at 51.38, 54.26 and 57.14, the inner edge at
  60.02 (72 − 12). So `w:sz` is one line's width, and the border is three times it; each band is a filled rectangle
  (the middle one's colour was not read).
- **dashed** (wpb05: `w:sz` 12, 1.5 pt, red, space 12): stroked lines 1.44 wide whose centres are at 59.30 and
  536.14, so the inner edge is at 60.02 again. On Windows the dashes are stroked paths; the Mac draws filled pieces,
  not compared in detail.
- **An art border** (wpb11: apples, `w:sz` 20, space 24) is drawn as vectors: 504 filled paths on the page, in tiles
  about 20 pt square (the first at 28.08 to 48.02, the next to 68.66), the outer edge at 28.08 (72 − 24 − 20). So an
  art border's `w:sz` is its width in points, not eighths.
- **`w:zOrder`**: the default (front) paints the border after the page's text; back paints it first (wpb12: the 12
  rectangles come before the first glyph in the page's content, where wpb02's come after the last).
- **The two Words agree** on wpb01 to wpb09 within 0.24 pt (the Mac's rules at 47.52, 24.00, 67.44 and 10.80, on its
  0.24 pt grid). **Word for Mac crashed at wpb10** in the round's batch, so there is no Mac result for wpb10, wpb11
  or wpb12; whether wpb10 itself crashes it was not isolated.

Not measured: the compound line styles (thinThickSmallGap and the rest, 34% of the population, §4), `triple`,
`wave`, the 3D styles, `w:shadow` and `w:frame` on a side, a different border on each side, borders in a section
with columns, a landscape page, and a border whose space is larger than the margin allows.

**Sections sharing a page** (round page-borders-cont, 2026-12-15, 9 probes, set page-borders-cont of
`word_page_probes.py`; Word for Mac 16.115.3 and Word for Windows 16.0.20326.20440 on the C2255 alike, every page's
rectangles within 0.24 pt; Jason: "measure a continuous section break in mid-page,
where two sections share a page and Word draws the border of the section the page starts in. does it draw that for
the whole page?"). Yes:
- **A page shows the border of the section its first line belongs to, over the whole page** (wpc01: page 1 has the
  first section's border from 48.00 to 793.92 and none of the second's, though the second takes most of the page;
  wpc02 and wpc03 the same with one section unbordered).
- **At that section's own margins** (wpc04: the second section's lines on page 1 are already set at its 144 pt
  margins, and page 1's border is still at the first section's 72).
- **A section that begins and ends within a page shows its border nowhere** (wpc05: the middle of three). A page
  that starts in a later section takes that section's (wpc09: page 2 in the second, page 3 in the third).
- **`w:display` counts the page a section begins on as its first page**, even though that page shows another
  section's border: a continuous section's `firstPage` border is drawn on no page (wpc06), its `notFirstPage` border
  from the next page on (wpc07).
- The control (wpc08, the second section from a new page) is as wpb06/wpb07 predict.

### 1.1 The rest of the rule (round page-borders-2, 2026-12-15)

58 probes, wpd01 to wpd61 (`word_page_probes.py` set page-borders-2), Word for Windows 16.0.20326.20440 on the
C2255, all silent (`~/claude-scratch-archive/docx4j/cr101-page-borders-2/`). wpb01's page unless noted.

- **Every compound line style's bands are a paragraph border's** (`BorderLines.parts`, round bdrml1) at `w:sz` 6 and
  36 alike: thinThick/thickThin Small, Medium and LargeGap, the three thinThickThin, triple, double; each band inked
  in whole dots (a medium gap of 0.375 is one dot, 0.24), the gaps white. A 3-D style is three bands, but its outer
  ones stop at 1.5pt: wpd22 (`w:sz` 36) inks 1.44, where `max(0.75, w/2)` gives 2.25. (BorderLines was measured to
  `w:sz` 24, where the two agree; a paragraph border's 3-D at `w:sz` 36 is worth a check.)
- **The bands are laid from the top and from the left on every side**, not from the outside in: a thinThickSmallGap's
  thick line is outside on the top and left and inside on the bottom and right (wpd02); an emboss's colour is
  outermost on the top and left and its darkest shade on the bottom and right (wpd21).
- **A corner is an L of each band whenever the two sides have as many bands**, band k meeting band k whatever their
  widths (wpd02: the thick top meets the thin right). Two sides of different bands: the horizontal side runs across
  the corner (wpd40, single top on a double left).
- **3-D shades**: the colour and two shades of it, its HSL lightness times 0.44 and 0.35 (4472C4 gives 1C3058 and
  162747, within 2 of 255 a channel; one colour measured). Emboss: the colour first (top and left outermost);
  engrave: the darkest first.
- **outset and inset** are one plain band in the colour on every side (wpd34, wpd35). **thick** is single (wpd26).
  **dotted** is w on, w off; **dashed** 3w on, w off (wpd36 as wpb05); **dotDash** 3w, w, w, w; **dotDotDash** 3w
  and two dots (wpd29, wpd30), all stroked. **dashSmallGap, dashDotStroked, wave and doubleWave are tiles of a
  picture** (wpd28, wpd31 to wpd33), not paths.
- **w:shadow** doubles the right and bottom lines, a second band outside them (wpd41, single); on the top and left it
  draws nothing; a corner turns it only where both sides have it.
- **Surrounding**: each `bordersDoNotSurround` setting acts on its own side alone (wpd44, wpd45); an empty header part
  is surrounded (wpd46); a header with no footer surrounds the header only (wpd47); a title page with no first
  header surrounds nothing on its first page (wpd61). A header taller than its distance: surrounded, the top rule
  stays at the header distance (wpd42); **not surrounded, it follows the body down** (wpd43: 136.37, the body's top
  less the space).
- **offsetFrom page, a side with no side beside it runs to the page's edge** (wpd53, wpd54, wpd56); from the text, to
  the text's edge (wpd55, as wpb10).
- Landscape (wpd48, wpd49) and two columns (wpd50) change nothing; mirrored margins mirror the rules (wpd57's page 2);
  a gutter is margin (wpd58: the left rule 36pt further in); a space past the margin from the page is drawn inside
  the text (wpd59); from the text, off the page, Word draws nothing (wpd60).
- **zOrder** with a shaded paragraph across the rules: front paints the border after the shading, back before it
  (wpd51, wpd52).

The gate of §5 (each form over 1% of the population measured) is met: every line style is measured.

## 2. What docx4j does

Nothing is drawn. Every probe's PDF at 83795c2a8 has no path on the page besides its text (`--read` prints none for
all 12). `org.docx4j.wml.SectPr.PgBorders` is in the object model, and a load and save keeps it; the only mentions
in docx4j-core are two commented-out lines (`StyleUtil`, `OpenDoPEHandlerComponents`). The HTML output draws none
either, and this CR leaves HTML alone: a page border has no meaning in a continuous HTML page.

The settings `w:bordersDoNotSurroundHeader` and `w:bordersDoNotSurroundFooter` are bound (`CTSettings`), and unread.

## 3. The change: a design for XSL-FO

A page border is page furniture: the same rectangles on every page of a section (or on its first, or on all but its
first), at positions fixed from the page's edges. That is what a region's static content is for.

- **Where it is drawn.** For each section, a `fo:block-container` with `absolute-position="fixed"` (positioned from
  the page, whatever region it is in) holding the rules, added to the static content of a region the section's pages
  have. docx4j already places page-fixed containers this way (`WordLayoutFixups` uses them for page-anchored boxes
  and frames; `FOPictWriterNoWrapImpl` for pictures), and a fixed container takes no room in its region, so the
  header's and footer's measured heights are not changed by it.
- **The rules themselves**: one container per side (and per corner), each a filled or bordered box at §1's
  coordinates, which docx4j works out from the section's page size, margins, header and footer distances, the
  border's `w:space` and width, `w:offsetFrom` and the two settings. Single, thick, double, dotted and dashed map to
  FO border styles (`solid`, `double`, `dotted`, `dashed`); a double's three bands can also be drawn as two filled
  boxes, which keeps Word's proportions exactly (FOP's own `double` splits the width in thirds too, to be checked in
  phase 1). The compound styles (thinThick and so on) are drawn as their bands, once their proportions are measured
  (phase 2).
- **`w:display`.** docx4j's page masters can already distinguish a section's first page (`LayoutMasterSetBuilder`'s
  `<section>-firstpage` master, with its own region names) from the rest, as a title page needs. firstPage and notFirstPage put the border's
  container in the first-page master's static content or in the others'. A section with a `w:display` other than
  allPages and no title page is given a first-page master whose header and footer are the default ones, so that the
  two sets of pages can differ in the border alone.
- **`w:zOrder`.** FOP is believed to paint a page's regions in a fixed order: region-before, then region-start,
  region-body, region-end and region-after (its renderer's page loop; not verified for this draft). If so, a
  container in the header's static content is painted before the body's text (back), and one in the footer's after
  it (front). That is FOP's behaviour, not a promise of XSL-FO, so phase 1 opens with a check of it on both
  renderers (released FOP and the fork), with a border over a shaded paragraph. If it does not hold, one of the two
  orders is all that can be drawn in standard FO, and the other falls to D3.
- **Sections with no header or footer part.** The container needs a region and a static content to be in. Whether
  docx4j's page masters give a section with no header or footer part those regions was not checked for this draft;
  if they don't, such a section gets them for its border, with a zero extent. Phase 1 also checks that a region
  whose only content is a fixed container reserves no room (`retainSpacingAtStaticContentEnd` and the extent
  pre-pass).
- **What it does not need: the fork.** The fork's capabilities that touch a page as a whole
  (`FopCapabilities.PAGE_OVERLAYS`, CR-100's per-page static content; `PAGE_PAINT_TRANSFORM`;
  `PAGE_MASTER_BY_CONTENT`) are for content that differs page by page or that depends on where the text fell. A page
  border depends on neither. So the design is plain XSL-FO 1.1, and works with released Apache FOP as with the fork.
  Two things FO does not allow, and why they are not the design: a border on `fo:region-body` (XSL-FO 1.1 requires a
  region's border and padding to be 0, and FOP rejects it under strict validation), and a border on
  `fo:simple-page-master` (it has no border properties). One case needs the fork: a continuous section break in
  mid-page, where two sections share a page. Word draws the border of the section the page starts in, over the
  whole page, at that section's margins (§1, round page-borders-cont). With `PAGE_MASTER_BY_CONTENT` the fork already
  picks masters by the section owning a page's first line, which is that rule, so a border carried by the master
  follows it. Without it, the merged run takes its first section's border on every page (wpc01's pages 2 and 3 would
  have the first section's border where Word has the second's). `w:display` within a merged run: a continuous
  section's first page is the page it begins on, so its `firstPage` border is drawn nowhere and its `notFirstPage`
  border from its second page (wpc06, wpc07).
- **Art borders**: D1.
- **The conversion's report.** A border that is not drawn (an art border, if D1 says so; a line style not yet
  built) is reported once per section, with a code of its own (`render.pageborder.unsupported`, the style named), as
  the exporters report other content they leave out.

### 3.1 As built (phase 1, 2026-12-15)

`org.docx4j.convert.out.fo.PageBorders` (docx4j-export-fo), with two departures from §3, both in its favour:

- **The regions are the side ones, not the header's and footer's.** FOP's paint order, checked first (D3) on Apache
  FOP 2.12 and the fork (2.12-docx4j.3) alike with a fixed container in each region over a shaded paragraph, is
  before, start, body, end, after (`AbstractRenderer.renderPageAreas`; the fork's `IFRenderer` adds its overlay
  after them). So a master that shows a border gets an `fo:region-start` (zOrder back) or `fo:region-end` (front),
  extent 0, named `docx4j-pgborder-<master>`, whose static content holds the border's fixed containers. Neither is
  the header's or the footer's region, so their measured extents (the pre-pass, or the fork's `fox:extent`) never see
  it (§7's second risk is gone), and a section with no header or footer part needs no region made for it. The one
  difference from Word: a back border is painted after the header's text (region-before comes first); Word paints
  it before everything. A border meets a header's text only under offsetFrom page with a small space.
- **Each band is inked in whole device dots**, at least one, from the edge the border is placed by (the inner one
  under offsetFrom text, the outer under offsetFrom page), as Word inks a paragraph border (`DeviceResolution`;
  300 dpi unless set; Word for Mac's 300 under the mac target): 0.48 for `w:sz` 4, 2.88 for 24. With the exact
  widths wpb04's outer edge was 0.36pt out. A page border takes no room, so nothing is placed by its exact width.

The rest is §1's rule and §3's design: the rules between the sides beside them and each corner on its own (an L of
each band of a double, its middle band white, as wpb04; a dashed side's corner a solid square, as wpb05); a side
with no side beside it runs to the text's edge; dotted and dashed as an FO border on a 0-thick fixed container
(FOP draws a fixed container's border outside its content rectangle, so the rectangle sits at the rule's far edge);
`w:display` by masters, a section with no first-page master given a first-page twin of each master it has (a copy
after the extents are fixed, so it keeps its master's measured extents and region names; `<master>-first`,
`page-position="first"`, ahead of the others); the header and footer surrounded where the page's master has a header
(footer) part, unless `w:bordersDoNotSurroundHeader` (Footer).

Sections sharing a page: where the renderer picks a page's masters by its content (`PAGE_MASTER_BY_CONTENT`), a merged
continuous section whose border differs from the part before's has masters of its own
(`ConversionSectionWrapperFactory`'s `borderParts`, as CR-100's `rightMarginParts`; under offsetFrom text its left
and right margins count too), and its masters carry its own border at its own margins
(`ConversionSectionWrapper.getPartSectPrs()`; the run's own masters take its first part's,
`getFirstPartSectPr()`). A part's `firstPage` border is drawn only on a page its first line opens, so in mid-page
nowhere (wpc06), and `notFirstPage` on every page it owns (wpc07). Under Apache FOP a merged run shows its first
section's border throughout (checked: wpc01's three pages all A's).

**Phase 2** (the same day, on §1.1): every line style as its bands, laid from the top and left (so reversed on the
bottom and right), the 3-D styles in the colour and its two shades, a corner band by band where the sides have as
many bands; outset and inset as one band; dotDash, dotDotDash, dashSmallGap and dashDotStroked as FO's dashed;
`w:shadow` on a single line's right and bottom; offsetFrom page's missing sides to the page's edge; a title page's
invented first header not surrounded (`HeaderFooterPolicy.isAbsent`).

**Reported**, once per section per conversion: what is not drawn, the art borders (D1) and the two waves, as content
left out, `render.pageborder.unsupported` (Jason, 2026-12-15, §6.1: a strict conversion stops on it); what is drawn
other than Word draws it, the dot-dash styles drawn dashed and a shadow on a side of several lines,
`render.pageborder.approximate`.

**Known limits**: a back border is painted after the header's text; not surrounded, a header taller than its distance
leaves the top rule at the margin where Word moves it down with the body (wpd43; the body's top is the renderer's
measurement where it measures extents); the 3-D shades rest on one colour; the waves are not drawn; Word for Windows'
right and bottom rules a dot further out (below).

`docx4j.convert.out.fo.pageBorders=false` draws none.

**Tests** (`PageBordersPdfTest`, docx4j-export-fo-tests, the rounds' own inputs as fixtures, 30 tests): each of
Word's rectangles matched by one of ours within 0.3pt, in its colour (within 3 of 255 a channel), and no other, for
wpb01 to wpb05, wpb08 to wpb10, wpb12, wpc01 to wpc09 and 31 of page-borders-2's (the compound and 3-D styles, thick,
outset, dotted, per side, shadow, surrounding, page edges, landscape, mirrored margins, gutter, title page); display
by page (wpb06, wpb07, both routes); zOrder by paint order (wpb02 front, wpb12 back); wpb11's art and wpd32's wave
reported as left out; wpb08's glyphs where they are with the border off, to 0.001pt. The
constants are Word for Mac's where the Mac ran the probe: **Word for Windows draws its right and bottom rules one
dot further out** (+0.22 and +0.24 against the Mac, which agrees with it to 0.02 elsewhere; wpb03's bottom inner edge
67.68pt from the foot, the Mac's 67.92, the rule's 68.0), its printer's rectangles rather than the rule, and against
those two rules we are 0.26 to 0.34pt out. Both Words' A4 page is 595.2 by 841.92 (whole dots); ours 595.3 by 841.9.

## 4. Population

The load survey (all 256 shards, 3,242,806 documents; counts and sha256s only,
`~/claude-scratch-archive/docx4j/cr101-survey/`, 2026-12-13, the main document part read for `w:pgBorders`):

| | Documents | |
|---|---|---|
| a `w:pgBorders` with at least one side | 47,158 | 1.45% |
| a `w:pgBorders` with no side (or all nil) | 1,928 | not drawn by Word |

Of the 47,158:

| Kind | Documents | |
|---|---|---|
| single or thick only | 23,876 | 50.6% |
| another line style (some sides may be single) | 16,013 | 34.0% |
| an art border only | 7,254 | 15.4% |
| art and line mixed | 15 | |

- **Line styles** (documents using each): single 23,967; thinThickSmallGap 3,580; thickThinSmallGap 3,345; double
  3,020; thickThinMediumGap 1,664; threeDEngrave 1,288; threeDEmboss 1,239; triple 1,088; thinThickThinSmallGap
  1,077; thinThickMediumGap 973; thinThickThinMediumGap 827; doubleWave 591; dashDotStroked 431; the LargeGap
  three 1,080 together; dotted 326; dashSmallGap 312; dotDash 280; dotDotDash 241; dashed 148; wave 85; outset 82;
  inset 67.
- **Sides**: all four in 45,436 (96.3%); bottom only 1,021; the rest under 160 each.
- **`w:offsetFrom`**: page in 44,065 (93.4%); text (stated or by default) in 3,115.
- **`w:display`**: all pages 43,195; firstPage 3,801 (8.1%); notFirstPage 301.
- **`w:zOrder`**: front (stated or by default) 46,711; back 449 (1.0%).
- **Settings**: both `bordersDoNotSurround` flags in 1,514; the header's alone 83; the footer's alone 46. They
  matter only under offsetFrom text.
- **Producers**: Word 45,482, Word for Mac 1,064, Outlook 177, Word for the web 121; LibreOffice and WPS Office a
  few hundred between them.

So single lines from the page's edge on every page, in front, are the bulk; the compound line styles are a third;
art is a sixth.

This is item 5 of the bench's tier-1 list.

## 5. Phases

- **Phase 0: what's left of Word's rule** (a Word round, page-borders-2, from `word_page_probes.py` extended). DONE
  2026-12-15 (§1.1; the Mac's wpb10 to wpb12 singly not run).
  - The compound line styles' bands and gaps at two widths each (thinThickSmallGap, thickThinSmallGap,
    thickThinMediumGap, thinThickMediumGap, the two thinThickThin, the LargeGap three), triple, and the two 3D
    styles (which of their rules is dark).
  - A different style and width on each side; `w:shadow`.
  - A header taller than its distance; one `bordersDoNotSurround` setting alone; an empty header part.
  - A landscape page; two columns. (A continuous section in mid-page: measured 2026-12-15, §1.)
  - A border behind a shaded paragraph (zOrder front and back), for phase 1's paint-order check.
  - The Mac: wpb10, wpb11 and wpb12 run singly, to find which one crashes it.
  - Gate: each form in §4's list with over 1% of the population has a measured rule.
- **Phase 1: single, thick, double, dotted and dashed** (single and thick alone are 50.6% of the documents). BUILT
  2026-12-15 (§3.1).
  - FOP's region paint order checked first (§3).
  - The geometry of §1: offsetFrom page and text, the header and footer surrounded or not, fewer than four sides,
    `w:display` by page masters, `w:zOrder` by region.
  - Tests: the wpb probes as fixtures in docx4j-export-fo-tests, each rule's rectangle read from the PDF and held to
    Word's within 0.3 pt; a first-page and a not-first-page case by page; no change to any header's or footer's
    measured height.
  - A fidelity gate, expecting 0 movers in text (the border takes no room).
- **Phase 2: the compound line styles**, as phase 0 measured them, each drawn as its bands. BUILT 2026-12-15
  (§3.1).
- **Phase 3: art borders**, as D1 decides. DEFERRED 2026-12-15 (Jason: "Phase 3, art borders is deferred"), with D1's
  choice between (b) and (c) open; the names are counted (§6.1).
- **Phase 4: hand-offs and CHANGELOG.** The ports draw no pages; the rule goes to the portfolio for the record.
  CHANGELOG at 3d13f85f0; the rule sent to the portfolio 2026-12-15 (§1, §1.1).

## 6. Decisions for Jason

- **D1. Art borders** (7,269 documents, 15%). Word draws each of its named art borders (some 160) from artwork of its own,
  as vectors; docx4j has none of that artwork, and it is Microsoft's.
  - (a) Skip, and report it (`render.pageborder.unsupported`, the border's name). The page is as it is today.
    **Recommended** for phases 1 and 2: it is honest, and costs nothing.
  - (b) A plain-line stand-in: a single rule of the art border's width (or a fixed 0.75 pt) at the art border's
    outer and inner edges. A reader sees that the page is bordered; it is not what Word drew.
  - (c) Draw them: artwork made for docx4j (SVG tiles, repeated and scaled as phase 0 measures Word's tiling), a
    few of the commonest first. The survey can say which names matter; it is days of drawing for each handful.
  - Recommended: (a) now, and count the names in the survey (a ten-minute pass) before deciding between (b) and
    (c) for phase 3.
- **D2. Does it need the fork.** No (§3): standard XSL-FO, so it works with released Apache FOP.
  **Recommended: build it in docx4j-export-fo alone**, and leave the mid-page continuous section to the fork's
  `PAGE_MASTER_BY_CONTENT`, where the fork is the renderer.
- **D3. `w:zOrder`** (back in 449 documents, 1%). By region paint order (header's static content for back, footer's
  for front), if phase 1's check finds FOP's order as expected. If it does not:
  - (a) draw every border in front, and note back as a known limit; **recommended** in that case;
  - (b) a fork capability for painting a static content behind the body.
- **D4. `w:display` by page masters.** A section with firstPage or notFirstPage and no title page gets a
  first-page master it would not otherwise have (§3). **Recommended: yes**; the alternative is to draw such a border
  on every page, which is wrong on 4,102 documents (8.7%).
- **D5. The line styles of phase 2.** Draw each compound style as its measured bands, or map them all to `double`
  (or `solid`) at the border's width.
  - (a) Measured bands. **Recommended**: they are a third of the population, and bands are filled boxes, which is
    the easy part.
  - (b) `double` for all of them until someone asks.
- **D6. Order of work.** Phase 1 before phase 0's round is back (phase 1 needs none of it, bar the paint-order
  probe, which is docx4j's own), or wait for it. **Recommended: start phase 1 on the say-so, and order the round at
  the same time.**

### 6.1 Decided

Jason, 2026-12-15: "CR-101 decisions as recommended. commit then implement."
- **D1 (a):** an art border is not drawn and is reported (`render.pageborder.unsupported`, the border's name), for
  phases 1 and 2. The names are counted in the survey before (b) or (c) is decided for phase 3.
  Counted 2026-12-15 (`~/claude-scratch-archive/docx4j/cr101-survey/art-names.txt`, counts only): 162 names in the
  7,269 documents. basicWideMidline 1,128 and twistedLines1 888 are 27.7% of them together; then pencils 269,
  twistedLines2 238, cornerTriangles 227, pushPinNote1 207; the top 15 are 57.6%, and 32 names have 47 documents or
  more. The two at the top are plain geometric patterns, so (c) for those two alone would reach over a quarter.
- **D2:** built in docx4j-export-fo alone, in standard XSL-FO. The mid-page continuous section is left to the fork's
  `PAGE_MASTER_BY_CONTENT` where the fork is the renderer (both Words measured, §1).
- **D3:** `w:zOrder` by region paint order (back in the header's static content, front in the footer's), if phase 1's
  check finds FOP's order as expected; if not, (a): every border in front, back noted as a known limit.
- **D4:** yes, a first-page master for `w:display` firstPage and notFirstPage where the section has no title page.
- **D5 (a):** the compound styles drawn as their measured bands (phase 2).
- **D6:** phase 1 starts now; phase 0's Word round (page-borders-2) is ordered at the same time.
- **Phase 3 deferred** (Jason, 2026-12-15: "Phase 3, art borders is deferred"): D1 stays at (a), art borders not
  drawn and reported as left out, until it is taken up.
- **Reporting** (Jason, 2026-12-15, during phase 2: "If Unsupported art-border sections are dropped from the output,
  they should be reported as 'left out'."): a border not drawn (an art border, a wave) is content left out,
  `render.pageborder.unsupported` (in `ConversionReport`'s left-out codes), so a strict conversion stops on it; a
  border drawn other than as Word draws it is `render.pageborder.approximate`, not left out.

## 7. Risks

- **FOP's paint order** is not specified by XSL-FO; a later FOP could change it. The test of D3's case would catch
  it.
- **A fixed container in a region that is otherwise empty** could be measured as content by the header and footer
  extent pre-pass, and move the body. Gone as built: the border is in the side regions (§3.1), and wpb08's text is
  where it is without the border.
- **Page geometry docx4j already gets wrong** (a header taller than its distance, mirrored margins, gutters) would
  put the border where docx4j thinks the margins are. The border is placed from the same numbers the page masters
  use, so it is at least consistent with the page it is on.
- **Word for Mac's crash** on the round means three probes have one Word's numbers only.

## 8. Effort

Phase 0 half a day and a Word round. Phase 1 one to two days. Phase 2 one day after the round. Phase 3 as D1
decides: nothing for (a), half a day for (b), open-ended for (c).
