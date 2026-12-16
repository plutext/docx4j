# Copyright 2026, Plutext Pty Ltd.
# This file is part of docx4j.
"""The round floats0: what Word does with a positioned float where the fork's CR on floating objects (a draft,
"CR-096: a positioned float as Word lays it") has a rule read from one document, a contradiction, or nothing.  Its §7
lists nine groups; the probes are grouped the same way (the tsv's first word after the id).

A4, margins 72 (the body 72 to 769.9, the column 72 to 523.3), mode 15 unless the note says 14; group 9 is Letter
landscape with margins of 36.  Aptos 12, single (14.65 pt lines), no spacing.  The label is one exact line of 20 pt, so
the first body paragraph's top is at 92.0.  A shape is a filled rectangle (FFE699), a floating table's cells are
shaded (the first BDD7EE, a second F8CBAD), a frame's paragraphs are shaded E2EFDA: the reader finds each by its fill.

What Word for Mac answered (2026-12-15, one fresh Word a probe), and Word for Windows the same day (16.0.20326.20440,
the C2255, through the bridge): the SAME for every one of the 79 probes.  Each line is on the same page at the same
baseline to 0.3 pt and the same start to 0.25 pt, each shape, picture, frame and table at the same place to 0.25 pt
(a shape to 0.01), so the numbers below are both Words'.  y is from the page's top; a line is given by its baseline
(a line's top is 11.3 above it).  What Windows adds:
  - its re-save of fz34 holds ONE w:tbl of six rows where the probe has two: the join is made on open, in the model
  - its re-saves keep every wp:anchor as written (positions, wraps, polygons, layoutInCell 0 in fz27 and fz29, with a
    VML fallback added), every w:framePr, w:tblOverlap, and fz52's w:pict; from a w:tblpPr they drop what is the
    default (tblpX 0, tblpY 0, distances of 0, horzAnchor text, tblpXSpec left)
  - fz43 to fz48 carry one ArialMT glyph on page 1: a space, the page-break paragraph's break, on that paragraph's
    line (367.1 in fz43, a line below "After1"'s last).  The Mac draws nothing there.  It moves nothing

1. A full-width square box at a paragraph offset (anchor at 92.0 unless said; the box 100 tall)
  fz01, fz02  400 below (492 to 592)          drawn there; lines to 484.1, the next at 603.4; with two lines after the
                                              anchor they follow it at 117.8 and 132.5: the flow isn't held
  fz03  its foot on the body foot             669.9 to 769.9; lines to 660.0, the rest on page 2
  fz04, fz05  30 past the foot                moved up to 669.9 to 769.9 (its foot on the body foot), text or none
  fz06  its top past the foot (792 to 892)    the same: 669.9 to 769.9
  fz07, fz08  the register's probe D: anchor at 458.2, 360 below, 129.35 tall
                                              640.55 to 769.9 on the anchor's page; the anchor stays; lines to 630.7
  fz68  anchor at 648.6, 40 below             669.9 to 769.9; the anchor's line (660.0) stays above it
  fz69  anchor at 663.3, 30 below             the anchor opens page 2 (83.3), the box 30 below it (102 to 202)
  fz09  anchor at 677.9, 20 below             the same: page 2, the box at 92 to 192
      so the box is moved up to the body's foot, and a line which then meets its band goes below it as any line
      does: where that is the anchor's own line the anchor takes the next page, and the box is placed from it there
  fz70  fz04, top and bottom                  as fz04
  fz71  fz04, 100 wide                        as fz04 (669.9 to 769.9), lines beside it from x 181 to 762.5
  fz10  fz04, not wrapped                     not moved: 699.9 to 799.9, lines under it to 762.5
  fz12  fz04 placed from the page             not moved: 699.9 to 799.9; lines to 689.3, the rest on page 2
  fz11  fz04, mode 14                         not moved: 699.9 to 799.9; lines to 689.3
  fz72  fz06, mode 14                         moved up to the PAPER's foot: 741.9 to 841.9; lines to 733.2
2. A page-anchored frame (200 wide, its lines 14.65)
  fz13  at 300, to 593                        there; body lines beside it from x 281
  fz14  at 600, to 805 (past the body foot)   there, across the bottom margin; not moved
  fz15  at 600, to 893 (past the paper)       moved up to end on the paper's foot: 548.9 to 841.9
  fz16  at 300, 1025 tall                     from the paper's top (0.0); its lines 1 to 58 drawn, the rest cut
3. In a cell (the cell's top 106.6, its text from x 72.7; no cell margins in these tables)
  fz17  square shape 60 x 60, left, long text 107.15 to 167.15; five lines beside it from x 141.7 (its right + 9), the
                                              sixth (191.8) at full width
  fz18  the same, right                       237.4 to 297.4; five lines to x 228.4 at most
  fz19  the same, one short line              the row ends at the shape's foot (the next row's text at 179.0)
  fz20, fz21  a floating table (3 rows, 44.9) four lines beside it (from x 142.2; to 228 at the right), then full
  fz22  shape in the third paragraph, +20     185.74 (the paragraph's top 165.74 + 20); the paragraph's first line full
                                              width above it, five lines beside it
  fz23  the same, -20                         145.74: the second paragraph's lines (147.8, 162.5) wrap beside it too
  fz24, fz25  a floating table, tblpY +20, -20   186.2 and 146.2: as the shape
  fz26, fz27  shape at 100, 150 from the page, layoutInCell 1 and 0, mode 15
                                              both in the cell: x 172.5 (the cell's left + 100), y 257.15 (its top +
                                              150); the row grows to its foot (297.15)
  fz28  layoutInCell 1, mode 14               as mode 15
  fz29  layoutInCell 0, mode 14               on the page at 100, 150 (to 190); the whole table starts below it, 190.1
  fz73  a row from 634 with 29 lines, no shape   splits: lines to 763.0, the rest on page 2
  fz74  with a shape 60 x 60 above the foot   splits the same, five lines beside the shape
  fz30  with a shape 60 x 200 (across the foot)  the whole row moves to page 2 (the shape 72.5 to 272.5)
  fz32  with a shape 80 below, across the foot   the whole row moves to page 2 (the shape 152.5 to 232.5)
  fz31  with a floating table of 12 rows      the nested table splits (8 rows on page 1, 4 on page 2); the cell's
                                              paragraph, its anchor, starts on page 2 beside the last four rows
4. Two floating tables (100 wide, 3 rows; text-anchored at 136.6 unless said)
  fz33  left and right, one anchor            side by side, the anchor's lines between them (x 173.0 to 418.4)
  fz34  one w:tblpPr, adjacent                ONE table of six rows (136.6 to 227.3): Word joins them
  fz35  the second at tblpX 20                overlap: the second at x 92.4, the same y; text from x 193
  fz75  fz35, horzAnchor text, 9 pt distances overlap, as fz35
  fz36  fz35, w:tblOverlap never              the second moved right, clear of the first: x 174.0; text from x 274.5
  fz37  one w:tblpPr, a paragraph between     overlap: each at its own anchor's top (136.6 and 151.2)
  fz38  page-anchored at 200, one position    overlap, the second over the first
  fz39  fz38, never                           the second moved right: x 174.0
  fz40  in a cell, left and right             side by side, the cell's text between them (x 142.2 to 228)
  fz41  in a cell, the second at tblpX 20     NOT overlapped: the second at x 151.7 (the first's right + 9 + 9)
  fz42  fz41, never                           as fz41
5. A negative tblpY (the table 2 rows, 30.7; page 1 mid-page after "Before", page 2 on the page's first paragraph)
  fz43  150 wide, -30                         p1: its top at 193.9 = 30 above where the anchor's top would be with
                                              no table (223.8); "Before" wraps beside it and takes a line more, so
                                              the anchor is at 238.5 and the table is 44.6 above it.  p2: 42.0 to
                                              72.7 in the top margin; the anchor's first line beside it (x 223)
  fz44  150 wide, -90                         p1: 133.9 (223.8 - 90); p2: 0.0 to 30.7, at the paper's top
  fz45  full width, -30                       p1: 193.9; "Before": six lines above it, three below (from 235.9); p2:
                                              42.0, the anchor's first line at 84.0 (the table's foot 72.7)
  fz46  full width, -90                       p1: 133.9; two lines above it; p2: 0.0 to 30.7
  fz47, fz48  two columns                     the same in the column: 360.2 and 300.2 on p1 (30 and 90 above the
                                              anchor's place with no table), 42.0 and 0.0 on p2
6. A header (at 35.4)
  fz49  four centred lines, a shape 100 x 40 from the first (35.4 to 75.4)
                                              lines 1 to 3 centred in the room beside it (x 181 to 523.3); line 4
                                              centred in the column; the body follows the fourth line (94.0)
  fz50  the shape 445 wide, 9 above and below all four lines below it: the first at 95.8 (its top 84.4 = 75.4 + 9)
  fz51  the shape in line 3, 20 above its top  44.7 to 84.7: all four lines beside it, lines 1 and 2 too
  fz52  a VML picture with w10:wrap square in a header's cell
                                              wrapped: three lines beside it from x 141.7 (its right + 9)
  fz53  fz52 as a DrawingML shape             as fz52, line for line
7. Four empty paragraphs after a table 96 tall which leaves room beside it (the table's foot 203.0)
  fz54, fz76, fz77, fz78, fz79  5, 8, 11, 12, 13 pt   below the table: the text after them at 273.1
  fz55, fz56  20, 40 pt                       beside it: the text after them at 214.3, straight below the table
  fz57, fz58  20 and 40 pt, the empties indented 36   beside it, as fz55
  fz59  a square shape leaving 5 pt           below it (272.6)
8. A polygon 120 x 120 (x 237.65 to 357.65, y 150 to 270) beside exact lines of 14 pt
  fz60  a diamond, tight                      the text at its right starts 9 pt from the polygon's widest point
                                              over the line's band: 318.65, 332.65, .. 366.65 (the band holding the
                                              diamond's middle), .. 316.65: 14 pt a line, the diamond's slope
  fz61  the diamond, through                  as fz60, line for line
  fz62, fz63  an L (the notch top right), tight and through
                                              306.65 (the left arm's right + 9) for the lines above the notch's foot
                                              (210), 366.65 from the line whose band holds it; the two alike
  fz64  the diamond, text at the left only    no text at its right
9. Letter landscape, a page-anchored table at tblpY 114, rows of exactly 30 pt (the body 36 to 576)
  fz65  14 rows                               114.0 to 534.5
  fz66  16 rows (to 594)                      114.0 on its anchor's page: 15 rows there, the 16th at 36 on page 2
  fz67  19 rows                               the same: 15 rows, then 4
      the table is not raised, and (the flow above its tblpY) it does not go to the next page whole: it splits

The round floats1 (CASES1, fz80 to fz140; Word for Mac, 2026-12-15): the probes A to J which an independent review of
the draft asked for, less what floats0 answered, and floats0's open items.  Word for Windows the same day
(16.0.20326.20440, the C2255, through the bridge): the SAME for every one of the 61 probes - each page count, each
line's text, on the same page at the same baseline to 0.30 pt and the same start to 0.26 pt, each shape to 0.24 pt -
so the numbers below are both Words'.  Its re-saves, as floats0's: a VML fallback added to each shape, and fz127 and
fz130 hold ONE w:tbl where the probe has two (joined on open; fz130's tracked rows stay tracked); fz131 and fz132,
which Word draws apart, stay two.  The inline view (golden, fz125, fz126, fz130) places every word as the save does.

A. The foot rule again: an object 140 tall whose foot would be 46 past the body's foot (769.9)
  fz82, fz83  full-width box 100 and 266 below its anchor   moved up to 629.9 to 769.9; the anchor (587.3; 421.2)
                                              and the lines that fit above the box stay
  fz80  the box at its anchor's top (0 below) the anchor takes page 2: the box 72 to 212, the anchor's line below it
                                              (223.2)
  fz81  20 below                              the anchor takes page 2 (83.3), the box 92 to 232
  fz84, fz85  fz82 as a box 150 wide, and as a square picture 150 x 140
                                              as fz82: 629.9 to 769.9, lines beside it from x 231
  fz86  fz82 as a text-anchored table         NOT moved: its top at 675.8 (the anchor's place 575.9 + 100); it splits
                                              at the foot (4 rows, then 3 on page 2), and its anchor's line is on
                                              page 2 beside the last rows (83.3, from x 223)
  fz87  fz82 as a text-anchored frame         NOT moved: 675.8 to 816.0, across the bottom margin; the anchor stays
  fz88  fz83 with a one-line footer           as fz83
  fz89  bottom margin 14 pt, a four-line footer (the footer's top, the measured foot, 747.9; the stated 827.9)
                                              moved up to the MEASURED foot: 607.9 to 747.9
B. A nested floating table (100 wide, tblpY 39) in a cell whose top is 209.7 (the page's top margin 72)
  fz90, fz91  after P1 and P2; vertAnchor page, margin   both from the CELL's top: 248.6 (209.7 + 39); P3, its
                                              anchor (top 239.0), has all its lines beside it
  fz92  vertAnchor text                       from its anchor P3's top: 278.0 (239.0 + 39); P3's first two lines
                                              above it at full width
  fz93, fz94, fz95  the table first in the cell   248.6 for all three (the cell's top is its anchor's); P3's first
                                              two lines in the gap above it, at full width
  fz96, fz97  239 wide (11 pt beside)         248.6; the lines that fit above it are above, the rest below it
C. A table in the flow after a band
  fz98, fz99  after a paragraph holding a square picture 150 x 100 (106.65 to 206.65), tables 100 and 200 wide
                                              BESIDE the picture, at x 231.1 (its right + 9), under the anchor's line
  fz100  after a floating table leaving 144, 100 wide   beside it, at x 380.9
  fz101  the same, 200 wide                   below it (203.8), at the margin
  fz102 .. fz105  the four in a cell          as in the body
D. The least room for an empty paragraph (four empties after an object 112 tall; one room a page)
  fz106  a table; 13 to 19 pt (its border's edge leaves 12.6 to 18.6)   below at 13 to 18, beside at 19
  fz107  the same, the empties' marks 20 pt   the same
  fz108  a square picture with no distance; 13 to 19 pt   below at 13 to 17, beside at 18 and 19
  fz109  the same, 20 pt marks                the same
      so an empty paragraph needs 18 pt from the object's edge, as a word does; its size does not matter
floats0's open items
  fz110, fz111  fz35 with w:tblOverlap never on the first only, the second only
                                              either moves the second right, clear of the first (x 174.0)
  fz112  a header shape 300 x 40; line 1 short, line 2 a word 250 wide, lines 3 and 4 short
                                              line 1 beside it (x 381); line 2 below its foot (86.6); lines 3 and
                                              4 follow line 2, below (101.3, 115.9)
  fz113  the L, tight, text at the right only 306.65 in the notch's four lines, then 366.65
  fz114  text at the left only                no text at its right
  fz115  fz30 at mode 14                      as mode 15: the whole row on page 2
  fz116  fz31 at mode 14                      as mode 15
  fz117  fz32 at mode 14                      NOT as mode 15: the row splits at the foot, and the shape is moved up
                                              to end there (689.4 to 769.4, not 714.5 to 794.5), lines beside it
  fz118  fz16 after five body lines           fz16's 20 pt was this generator's label: narrowed by the frame it
                                              takes a second exact line of 20 pt.  Nothing of Word's
E. A table's tblpY against a header that moves the body's top to 100.65 (stated top margin 72)
  fz119  vertAnchor page, tblpY 46            45.8 to 76.8, over the header's lines; first in its section and after
                                              a break-only paragraph alike
  fz120  page, 120                            120.0; the anchor's first line (111.8) above it
  fz121, fz122  vertAnchor unstated, 46 and 120   117.8 and 192.0: from the STATED top margin (72), not from the
                                              body's top as the header left it
F. fz65 and fz66 again
  fz123, fz124  under a header of three lines (the body from 62)   114.0 as before; 15 rows, the 16th at 61.9 on
                                              page 2
  fz125, fz126  every row a tracked insertion as fz65 and fz66
G. The pair again
  fz127  full width, one w:tblpPr, adjacent   joined into one table, as fz34
  fz130  fz34, the second's rows tracked insertions   joined all the same
  fz128  full width, an empty paragraph between   one below the other: the first's anchor (the empty) is below it,
                                              and the second is at its own anchor's top below that (197.0)
  fz129  100 wide, an empty paragraph between overlap, as fz37 (136.6 and 151.2)
  fz131, fz132  adjacent, tblpY 0 and 20, 100 wide and full width   not joined: the second over the first, 20 lower
H. Paint order (rasters, 144 dpi)
  fz133, fz134  a behindDoc picture and a white box in front, over a later shaded paragraph and shaded cell
                                              the shading covers the picture (no grey where they meet; the picture
                                              shows above the shading, under the text there); the white box covers
                                              shading and text
  fz135  the body's two over the header's text   both cover it: no glyph shows in the picture or the box
  fz136  red then blue in front, red's relativeHeight the higher   red on top
  fz137  the same behindDoc, in a header      red on top; the body's text over both
I. A band moved by its own wrap: a picture 40 above its paragraph, the paragraph before taking a line more beside it
  fz138  in a cell                            the picture stays 40 above where its paragraph would be without it
                                              (111.1 = 151.1 - 40); the paragraph is at 165.8
  fz139  in a header                          the same: 39.35 = 79.35 - 40; the paragraph at 94.0
J. fz140  a header's picture mid-column, 150 at each side
                                              three lines in two segments (72 to 213, from 382.3), then full width

The round phase1 (CASES2, fz141 to fz185; Word for Mac, one fresh Word a probe, and Word for Windows (16.0.20326.20440,
the C2255, through the bridge), 2026-12-15): the probes P1 to P6 which the fork's CR-096 phase 1 (Word's move up, the
deferral narrowed to the anchor's line meeting the moved band) asked for.  The SAME on both for every one of the 45
probes - each page count, each line's text, on the same page at the same baseline to 0.30 pt and the same start to
0.22 pt, each shape and each table's shading to 0.22 pt - so the numbers below are both Words'.  Every shape here is
allowOverlap 1; allowOverlap 0 is not probed.  Windows' re-saves keep every offset as written (a moved box's move is
not saved) and add a VML fallback; in mode 12 (fz162 to fz167) its save raised the Compatibility Checker (shapes
converted; the bridge pressed Continue) and the shapes are VML alone, at the written offsets.  The PDFs come from a
fresh open.  What this round changed from the fork's list: P1 (c)'s "100pt boxes" are 100 wide and 60 tall (100 tall
would overlap at 70 apart; full width at 0 below is fz80), and fz142, fz146 are added; P2 holds the anchor's line at
fz68's place (the spacing taken literally puts it in the moved band, fz69) with the box 40 + space-before below, and
adds the controls fz153 to fz158; P3 adds fz160, fz161; P4's "100 past the foot, short of the paper" can't be with a
bottom margin of 72, so 10, 40 and 70, and "between" is added; P5's band is page-placed (a paragraph's box would move
up in mode 15), its kept paragraph six break-ended segments (natural text wrapped within 4 pt of the edge), and it
adds fz178 to fz180; P6 adds fz184, fz185 (as asked, rq01's band lies wholly in the note's area).
P1. Several square boxes in one paragraph near the foot (the anchor's line at 660.0 unless said)
  fz141  full width, 60 tall, 20 and 90 below the anchor (at 648.6)
                                              the upper stays (668.6 to 728.6); the lower (to 798.6) is moved up to
                                              709.9 to 769.9, over the upper; no line after the anchor on page 1
  fz142  the same from 619.3, the lower only 5 past the foot (to 774.9)
                                              the upper stays (644.9 to 704.9); the lower to 709.9 to 769.9
  fz143  150 x 100, left and right, 18.7 and 38.7 past the foot
                                              both to 669.9 to 769.9; seven lines between them from x 231.0 (674.6 to
                                              762.5)
  fz144  four 100 x 60 at the left, 0, 70, 140, 210 below the anchor (663.3)
                                              the first (fits) stays at 663.3 to 723.3; the second (across the foot),
                                              third (across the paper's edge) and fourth (wholly past the paper) are
                                              each moved to 709.9 to 769.9, one over another; the anchor's line (674.6)
                                              and six lines to 762.5 beside them from x 181.0
  fz145, fz146  full width, 60 tall, 100 and 280 below the anchor (469.4); the run order reversed in fz146
                                              the same: the first stays (558.2 to 618.2), the second to 709.9 to
                                              769.9; lines to 542.6, then from 629.5 to 702.7
      so every box whose foot would pass the body's foot is moved up to end on it, each on its own, whatever the run
      order; a box that fits stays, and a moved box may cover it; the anchor, its line above the moved bands, stays
P2. The anchor's space-before (0, 20, 40) and the space-after of the line before it (0, 12): fz68's box (full width,
    100 tall), 40 + space-before below the anchor paragraph's top
  fz147 .. fz152  the anchor's line top held at 648.6   669.9 to 769.9 in all six: the body's foot; the anchor stays
  fz153 .. fz158  the same at 355.7 (the box fits)   395.67 in all six: the offset counts from the top of the
                                              anchor's space-before, not from its line, and not from the space-after
                                              before it
      so a moved box ends on the body's foot whatever its anchor's spacing: bench 63db0bebfc's 20 pt is not Word's
  with an after of 12 and a before of 20 or 40 (fz151, fz152, fz157, fz158) the gap between the two paragraphs is the
      before alone (20, 40; fz156: 12 with no before), not the sum: the anchor's line 12 higher than this generator
      placed it (355.0, not 367.0; 647.8 and 648.0, where P01 then fits above the band, 662.6).  The larger of the two,
      or the before: no probe has an after larger than a before
P3. What follows a moved box (fz68's anchor): a table of five rows, then a paragraph
  fz159  the box moved to 669.9 to 769.9      the table whole on page 2 (from 72.5), the paragraph after it
  fz160  the box 66 tall, moved to 703.9 to 769.9   the table from the anchor's foot: r1, r2 on page 1 (663.8 to
                                              693.6), r3 to r5 opening page 2: the band's top is the table's foot
  fz161  the box 100 wide (669.9 to 769.9), the table 300 wide   beside it, x 181.4 to 481.0, all five rows from the
                                              anchor's foot (663.8, above the band's top) to 739.0; the paragraph after
                                              it (three lines there, two of which fit) to page 2 whole, by its widow
                                              control
P4. Modes 12 and 14 (the same, line for line): fz11's box (the anchor at 92.0, full width, 100 tall)
  fz162 .. fz164, fz168 .. fz170  its foot 10, 40, 70 past the body's foot, short of the paper
                                              not moved (679.9 to 779.9, 709.9 to 809.9, 739.9 to 839.9); lines to
                                              674.6, 703.9, 733.2, above its top, the rest on page 2
  fz165, fz166, fz171, fz172  its foot 10, 40 past the paper's edge
                                              moved up to the paper's foot: 741.9 to 841.9; lines to 733.2
  fz167, fz173  60 tall, 775 to 835: between the two feet   not moved; lines to 762.5, as with no box
      so in modes 12 and 14 only the paper's edge stops a box (fz11, fz72), where mode 15 stops it at the body's foot
P5. A paragraph with w:keepLines from 680 (six lines at full width, twelve beside the band) and a band 100 wide
  fz174, fz176  the band page-placed, 682 to 800, from the first line; modes 15 and 14
                                              the paragraph moved whole to page 2, at full width (from 83.3); page 1
                                              ends at 660.0; the band stays on page 1
  fz175, fz177  a w:keepNext heading line before it   the heading goes with it (83.3, the paragraph from 97.9)
  fz178, fz179  the box anchored in the kept paragraph, 2 below its top; modes 15 and 14
                                              the paragraph and its box to page 2 together, the box at 74 to 192 (in
                                              mode 15 not moved up on page 1 first); its lines beside it from x 181,
                                              K5's second and K6 at full width below it
  fz180  fz174 without w:keepLines            six lines beside the band from x 181 (to 764.4), then the rest on page 2
P6. A footnote beside rq01's band (word_region_obstacle_probes.py's label and body: twenty paragraphs of three lines,
    widows on; the shape 100 x 40 at the left, page-placed; the note's lines Aptos 12 single, cited at P05's end)
  fz181  no note                              as rq01: lines to 738.2, P15's third carried to page 2
  fz182, fz183  a note of 3 and 10 lines, the shape at 750 to 790
                                              the note's area starts at its separator's line: 711.3 and 608.8, the
                                              body's foot less a line of 14.65 for the separator and each note line
                                              (its rule at 718.3, 615.8); the body's lines stop there, so none is
                                              beside the shape: page 1 ends at 664.8 (P14's three lines need 0.8 more,
                                              and widows carry it whole) and at 577.0.  The note is not set round the
                                              shape: its lines 2, 3 and 9, 10 run through it from x 72
  fz184  fz182, the shape at 691.3 to 731.3 (across 711.3)
                                              P14's second line beside it (694.1, from x 181.0), the last on page 1;
                                              P14 breaks two and two, page 2 opening with its third at full width
  fz185  fz183, the shape at 588.75 to 628.75 (across 608.8)
                                              one line would fit beside it, so widows carry P12 whole: page 1 ends at
                                              577.0, no line beside it
      the note's first line meets the raised shape's foot (fz184, fz185) and is not set beside it either

The round phase1b (CASES3, fz186 to fz237; run 2026-12-15, Word for Mac and Word for Windows (16.0.20326.20440, the
C2255), read below): what docx4j's side of the fork's CR-096
phase 1 left open.  A4 as above unless said; every box is a text box holding one line ("Box text.", from its left +
7.2), filled FFE699, placed from the first body paragraph ("ANCHOR line.", its top 92.0).  The tsv gives each probe's
expected readings after its note (the label holds one line).
Q1. A box wider than the room to the paper's right edge (bench 854e54d0d4: a text box 793 wide, positionH column align
    left, square, mode 15, on Letter; Word draws it from x 0, docx4j from 72).  A square text box 100 tall, 200 below
    its anchor (292 to 392), its left on the left margin (72) by three forms.  Its x0 under each reading: kept; (a) a
    box wider than the paper to 0; (b) moved left until its right edge is on the paper (595.3), not past its left
    edge; (c) any box past the paper to 0; (d) its right edge onto the right margin (523.3); (e) its right edge on the
    paper whatever.  With its left on the left margin a box past the paper by more than that margin IS wider than the
    paper (72 + w - 595.3 > 72 where w > 595.3), so that slot holds 610 (the least) and the bench's 793.  The lines
    run to 279.1, then from 403.4, in every reading (no room beside the box)
      width         500 (to 572)   543.3 (20 past)   573.3 (50 past)   610 (paper + 14.7)   793
      kept          72             72                72                72                   72
      (a)           72             72                72                0                    0
      (b)           72             52                22                0                    0
      (c)           72             0                 0                 0                    0
      (d)           23.3           0                 0                 0                    0
      (e)           72             52                22                -14.7                -197.7
  fz186 .. fz190  positionH column, align left (the bench's form), mode 15
  fz191 .. fz195  the same, mode 14
  fz196 .. fz200  positionH column, posOffset 0
  fz201 .. fz205  positionH page, posOffset 72
  fz206  the bench's geometry on Letter (612 wide): 793 x 140.5, column, align left: kept 72, (a) to (d) 0, (e) -181;
         lines to 279.1, then from 443.9
  fz207, fz208  fz187 and fz190 wrapNone: whether the rule is a wrapped box's alone (lines under it at full width)
Q2. A VML text box at the body's foot, mode 15 (the fork's F5, corpus 5123): v:shape of the type 202 with a v:textbox,
    150 x 100, margin-left 72 from the page, margin-top from its paragraph (mso-position-vertical-relative:text),
    w10:wrap square: 5123's form, without its o:gfxdata.  Each with its DrawingML twin (a wps text box, positionH page
    72, positionV paragraph, wrapSquare, the same distances).  Read the box's top (its fill, its line of text) and the
    first line set beside it (from x 231), as box / line; page 1's last line is 762.5 (747.9 under the footer) in
    every reading, nothing lies below the box on its page, and page 2 opens at 83.3
  fz209, fz210  667.9 to 767.9, 2 above the foot (control)   stays: 667.9 / 674.6
  fz211, fz212  672.4 to 772.4, 2.5 past        moved to the foot 669.9 / 674.6; not moved 672.4 / 674.6
  fz213, fz214  679.9 to 779.9, 10 past         669.9 / 674.6; not moved 679.9 / 689.3
  fz215, fz216  689.9 to 789.9, 20 past (V1)    669.9 / 674.6; not moved 689.9 / 689.3
  fz217, fz218  709.9 to 809.9, 40 past         669.9 / 674.6; not moved 709.9 / 718.6
  fz219, fz220  792 to 892, wholly past (fz06)  to the body's foot 669.9 / 674.6; to the paper's 741.9 / 747.9; not
                                                moved 792 / none beside
  fz221, fz222  fz215 with 5123's distances, 3.6 above and below (every earlier probe's are 0): the box's foot on the
                body's foot 669.9 / 674.6; its band's foot (+3.6) 666.3 / 660.0; not moved 689.9 / 689.3
  under a footer of two lines at 52.7 from the paper's foot: its top 759.9, 10 above the stated foot, its first
  baseline 771.2, 1.3 below it (5123's footer: its top 775.29, 9.96 above the stated foot 785.25; the page number's
  baseline 790.1, 4.85 below it)
  fz223, fz224  665 to 765, between the feet (5123's box: 777.85 between 775.29 and 785.25)
                                                to the raised foot 659.9 / 660.0; not moved (the stated foot not
                                                crossed) 665 / 674.6
  fz225, fz226  689.9 to 789.9, past both (V3)  raised 659.9 / 660.0; stated 669.9 / 674.6; not moved 689.9 / 689.3
  mode 14 (V4)
  fz227, fz228  fz215, fz216                    not moved (the paper's rule, fz11) 689.9 / 689.3; the body's foot
                                                669.9 / 674.6
  fz229         fz219                           to the paper's foot (fz72) 741.9 / 747.9; the body's 669.9 / 674.6;
                                                not moved 792 / none
Q3. Below mode 12 (corpus 7923 is mode 11; docx4j writes keep-on-page="paper" for them, unmeasured, and reads no
    compatibilityMode as 12): phase1's key boxes (full width, 100 tall) at mode 11 (fz230 to fz233) and with no
    w:compat at all (fz234 to fz237: package()'s mode None, its settings part empty).  The box and the last line above
    it, as mode 15 | as modes 12 and 14 | not moved
  fz230, fz234  fz04's, 699.9 to 799.9          669.9, lines to 660.0 | 699.9, 689.3 | the same
  fz231, fz235  fz06's, 792 to 892              669.9, 660.0 | 741.9, 733.2 | 792, 762.5
  fz232, fz236  fz162's, 679.9 to 779.9         669.9, 660.0 | 679.9, 674.6 | the same
  fz233, fz237  fz165's, 751.9 to 851.9         669.9, 660.0 | 741.9, 733.2 | 751.9, 747.9
Read (both Words alike but where said; Windows' baselines 0.2 lower throughout, as in every round):
  Q1  (b): a wrapped box past the paper's right edge is moved left until its right edge is on the paper, and not past
      its left edge: x0 72, 52, 22, 0, 0 for the five widths, in all four forms (fz186 to fz205) and on Letter (fz206,
      0, the bench's).  Not a wrapNone box: fz207, fz208 at 72, past the paper (to 615.3, 865).
  Q2  Word moves a VML box up as it moves a DrawingML one, in mode 15 at every crossing (fz211 to fz222), to the
      raised foot under the footer (fz223 to fz226: 759.9, the footer's top, for a box crossing either foot); in mode
      14 not short of the paper (fz227, fz228: 689.9) and to the paper's foot past it (fz229).  The VML box moved ends
      short of the foot it is moved to: 1.0 on the Mac in every case (768.9, 758.9, 840.9); on Windows 0.6 (fz211,
      fz213, fz217: 769.3), 1.1 (fz215, fz221, fz225: 768.8, 758.8), 1.0 (fz219, fz229), 0.5 (fz223: 759.4, page 1
      then 48 lines for the Mac's 49).  Unmoved, VML and DrawingML are alike (fz209, fz210; fz227, fz228).  The
      DrawingML box moved ends on the foot (769.9, 759.9).  fz222, DrawingML with 3.6 above and below: the box on the
      foot, lines beside from 679.9, above to 665.3.
  Q3  Mode 11 and no compatibilityMode keep modes 12 and 14's rule: a box short of the paper stays (fz230, fz232,
      fz234, fz236: 699.9, 679.9), one past it ends on the paper's edge (fz231, fz233, fz235, fz237: 741.9 to 841.9).
      Word's save of fz234 to fz237 writes compatibilityMode 12.

The round sizes1 (CASES4, fz238 to fz264; run 2026-12-16, Word for Mac, read below): a text box's size where it
isn't its stored extent (corpus ndb badc3ff7cc: a Simple Text Box stored 185.9 x 110.6, drawn by Word 258 x 30, with
wp14:sizeRelH 40% of the margin box written "40%", sizeRelV 20%, a:spAutoFit), and the round phase1b's Q1 rule for
what it didn't hold.  A4, 72 margins; each box at x 72, its top 132 (40 below the first body paragraph's), wrapNone,
150 x 100 as stored, filled FFE699, a 0.5 outline, one SINGLE line ("Box text.") unless said.  Read: the fill's box
  fz238  spAutoFit, one line              132 to 154.35: shrunk round its line (insets 7.2, outline 0.5, line 14.65)
  fz239  spAutoFit, three lines           132 to 183.65: shrunk, 3 lines
  fz240  spAutoFit, stored 10             132 to 154.35: grown (issue 705's rule)
  fz241, fz242  noAutofit; no autofit element         100: as stored
  fz243, fz244  sizeRelH margin 40000; "40%"          180.5 wide (72 to 252.5): both forms
  fz245  sizeRelH page 40000              238.1 wide
  fz246 .. fz249  sizeRelH left, right, inside, outside margin 50000    36 wide each
  fz250  sizeRelH page 0 (Word's usual form)          150: as stored
  fz251, fz252  sizeRelV margin, page 20000           139.6, 168.4 high
  fz253 .. fz256  sizeRelV top, bottom, inside, outside margin 50000    36 high each
  fz257  sizeRelV margin 20000 + spAutoFit            154.35: its text's height, not 20%
  fz258  sizeRelH margin 40000 + spAutoFit            180.5 x 22.35
  fz259  badc3ff7cc's form (Letter landscape, column centre, 40% / 20% written as percentages, spAutoFit, its text in
         Normal: 8 after, line 1.16)     x 266.4 to 525.6 (259.2, centred in 72..720), 121.05 to 153.7 (32.65: its
         insets, outline, line and its paragraph's 8 after)
  fz260, fz261  a picture 543.3 wide, square / wrapNone          x0 52 / 72: as a text box
  fz262  a VML text box 543.3 wide, square                       x0 51.3 (0.7 left of the rule's 52)
  fz263  fz187 with an effect extent of 20 at its right          x0 32: extent and effect on the paper
  fz264  fz187 wrapped top and bottom                            x0 52: as square

The rounds footslack1 and footslack2 (CASES5 fz265 to fz296, CASES6 fz297 to fz309; run 2026-12-16, Word for Mac,
asked by the fork for fop/CR-102): corpus real 11783's page 1, whose "Week 1" VML box (114.95 x 523.5, 9 below its
paragraph's top, square, 3.6 above and below) ends 2.27 past the footer's top and is left there by Word, moved up by the
fork's keep-on-page.  11783's geometry with purpose-built text: A4 landscape, margins 227 (left 284), header 170 and
footer 57 (twips), a header of two Calibri 11 lines (the body from 35.36), a footer of two (its top 565.59, the PAGE
baseline 576.2).  The box's foot d past the footer's top (B: past the stated foot, 583.95, no footer).  Read:
  footslack1, the anchor the page's first paragraph, the box 9 below its top (44.36), in its first line (to 50.0):
    A1 (11783's form: the anchor the first section's only paragraph, carrying its sectPr), A2 (three paragraphs after,
    one section), A3 (DrawingML), A4 (a second box beside, 11783's Text Box 4): not moved at d -0.5 to 3.0, every form;
    B (no footer): not moved at d 0.5 to 2.5 past the stated foot (phase1b's fz211, 2.5 past it, was moved)
  footslack2:
    fz297 .. fz299  as A2, d 5, 10, 20               not moved (44.36 to 585.61 at d 20)
    fz300, fz301  offset 0 (its top the anchor's)    not moved
    fz302, fz303  offset 20 (its top 55.36, below the anchor's first line)  moved up: fz302 to 51.59..564.34 (VML 1.25
                  short of the foot), fz303 to 50.00..565.25: not above the anchor's first line's foot (50.0)
    fz304, fz305  offset 9, the anchor the page's second paragraph (top 50.0)  the anchor and its box to page 2
    fz306 .. fz308  100 high, far below its anchor (phase1b's form)  moved up: VML to 564.59, DrawingML to 565.59
    fz309  fz303 in DrawingML                        moved up to 50.39..565.59, on the foot
  So: a box crossing the foot is moved up to end on it, but not above its anchor's first line's foot; one that can't be
  moved enough (its top in that line already) takes its anchor to the next page, unless the anchor is the page's
  first paragraph, when it stays where placed, past the foot (11783).  The section break, the box's height and a box
  beside it don't matter.
  Word for Windows (16.0.20326.20440, the C2255, bridge 2026-12-16 07:42 to 08:00; all 45 silent) agrees on every
  probe's rule: the same boxes moved, the same not, fz304 and fz305's anchors on page 2; its boxes 0.01 higher and its
  PAGE baseline 576.5 (the Mac's 576.2).  Five differ by under a point, all VML: at offset 0 drawn 0.74 lower (fz300,
  fz301: 36.10); moved, 0.5 to 0.76 lower (fz302 52.35 to 565.10, 0.49 short of the foot; fz303 stopped at 50.50 where
  the Mac's at 50.00, the lines' pitch the same; fz306 465.10 to 565.10).  DrawingML is the same on both (fz309 50.40 to
  565.60).

The round celltable1 (CASES7, fz310 to fz319; run 2026-12-16, Word for Mac; plan step 2, fop CR-096 §8's 1d80defeab): a
floating table (two rows, shaded BDD7EE, 214 wide in a cell whose text is 214.25) heading the second row's first cell of
an outer 2x2 table, three one-line paragraphs after it in the cell.  The second row's top 122.88 (fz311's table).  Read:
  fz311, fz312, fz310, fz313  vertAnchor page, tblpY 0, 10, 39.05, 80     the table's top 122.88, 132.72, 161.76, 202.8:
                the cell's top plus tblpY; the paragraphs that fit wholly above it there (none, none, two, three: 133.7,
                148.3 at 39), the rest below it (203.3); the row grown round it
  fz314, fz315  vertAnchor margin, text, tblpY 39.05                       as page (161.76): in a cell all three are the cell
  fz316  page 39.05, 120 wide (room beside)       161.76; lines 1 and 2 above, line 3 beside it (x 193.22, 163.0)
  fz317  page 39.05, a paragraph before it in the cell                    161.76: still from the cell's top; that paragraph and
                line 1 above, lines 2 and 3 below
  fz318  horzAnchor page tblpX 0                  x 72.96 (margin: 73.2): from the cell, not the page's edge
  fz319  no tblOverlap                           as fz310

The round regionwrap1 (CASES8, fz320 to fz330; 2026-12-16, Word for Mac, and Word for Windows through the bridge, the
SAME to 0.30 pt on every line and 0.00 on every shape; for the fork's fop/CR-103, decision 11): mode 15, A4, margins
72, header and footer 35.4 from the paper's edges.  Read:
  P1, three header lines "L<k> tab Centre <k> tab R<k>", a centre stop at 297.65 and a right one at 523.3:
  fz320  no picture                              "Centre" 275.58 to 319.71 (centred on 297.65), "R" to 523.30
  fz321  a square picture 100 x 40 in line 1     L1 to L3 from 181.00 (its right + 9); the stops as fz320: from the
                                                 margin, not the segment's start
  fz322  the picture 260 wide (to 332; text from 341; the centre stop under it)
                                                 46.6 "L1" at 341, "Centre 1" to the RIGHT stop (523.29): the stop
                                                 under the picture skipped; 61.4 "R1" alone at the right stop (its tab
                                                 found none left, so wrapped); 90.7, below the picture, "R2" centred on
                                                 297.65 (the first stop from the line's start); the body 29.3 lower
  P9, a square shape 100 wide at page x 260:
  fz323, fz324  header, from the page (y 40 to 90) and from its paragraph (the same place)
                                                 identical: lines 46.6, 61.4 and 90.7 in two segments, 72 to 250.6 |
                                                 369.00 to 519.3; the end of a paragraph in the left alone
  fz325, fz326  footer, from the page (765 to 800) and from its first paragraph (713.96 to 748.96)
                                                 the footer's text wraps round it at its place, both sides, the same
  P10, a picture 151.3 x 40 mid-column (222 to 373.3), segments 72 to 213 and 382.3 to 523.3:
  fz327  one long centred paragraph               each segment centres its own text (on 142.50 and 452.80); below the
                                                 picture one line centred on the column (297.65)
  fz328  four short centred lines                 lines 1 to 3 in the left segment alone, centred in it (108.27 to
                                                 176.73); line 4, below, on the column
  fz329  one paragraph of 14 words               the left segment filled, then the right, each centred
  fz330  fz327 in the body                        as fz327

The round celltable2 (CASES9, fz331 to fz339; 2026-12-16, Word for Mac, and Word for Windows through the bridge, the
SAME to 0.12 pt on every line and 0.22 on every fill; fop/CR-103 decision 4's trial for bench 689964b1d8): in one cell
of a one-column table 451.3 wide, A (197.25, a 63 pt row, BDD7EE, vertAnchor text alone) then B (197.25, two lines,
F8CBAD, vertAnchor text, tblpXSpec right, tblpYSpec center), then an empty paragraph.  Read:
  fz331  689964b1d8's form                       side by side at the anchor's top: A 73.20 to 270.00, B 325.92 to
                                                 522.48, both from 107.76; the row's foot 171.12 (A's); the empty
                                                 paragraph adds nothing
  fz332, fz333, fz334  tblpYSpec top, bottom, none   identical to fz331: tblpYSpec does nothing here
  fz335  B alone                                 325.92 to 522.48 at 107.76; the row to its foot (138.48)
  fz336  three paragraphs after the pair         laid in the gap between them, from 270.47 (A's right): "Cell line" /
                                                 "1." on two lines, 118.3 to 177.1; the row's foot 180.96
  fz337  B of six lines (to 198.00)              the row to B's foot (199.20)
  fz338  the pair in the body                    the same: side by side, "After the pair." in the gap from 270.25
  fz339  B first                                 as fz331

The rounds wordtop1 (CASES10, fz340 to fz369) and wordtop2 (CASES11, fz370 to fz384) (2026-12-16, Word for Mac, and
Word for Windows through the bridge, the SAME to 0.48 pt on every line and 0.3 on every drawing; fop/CR-104 section
8.1, on Jason's order in the fork's session): lines at an auto multiple (1.15, 1.5, 2; Aptos 12, single 14.648) beside a
right drawing 150 wide (373.3 to 523.3), the test paragraph's third line's box top d below its foot.  Read:
  B (wordtop1, fz355 to fz369: a shape at the top of the line before, square both sides; a band in docx4j) and
  C (wordtop2, fz370 to fz384: the same wrapped on one side, wrapText left; an fo:float in docx4j), alike:
      d -0.5 (the control)                       line 3 narrowed (to 345.67)
      d 0.5, 1, 2, 3                             line 3 full width (to 503.63), at 1.15 (153.80), 1.5 (169.20), 2 (191.30)
      so Word tests the line's box top (its text at the top, the multiple's extra below it), at every multiple, at
      a float's foot and a band's alike
  A (wordtop1, fz340 to fz354: a picture from 20 above its paragraph): Word placed it 40 above its paragraph (its top
      88.85 where the paragraph's is 128.85, a one-line paragraph before it), so its foot fell 2.7 to 6.2 clear of the
      test line: no reading of the boundary (unmeasured why)

usage: word_float_probes.py <staging dir> [floats1|phase1|phase1b|sizes1|footslack1|footslack2|celltable1|regionwrap1|celltable2|wordtop1|wordtop2]
           (writes <staging>/<set>/<file>/, <set>.sha256, <set>.order.txt, and <set>.tsv beside this file; the set
           is floats0 unless named)
       word_float_probes.py --flat <dir> [floats1|phase1|phase1b|sizes1|footslack1|footslack2|celltable1|regionwrap1|celltable2|wordtop1|wordtop2]   the docx files alone, for a Word for Mac batch
       word_float_probes.py --raster <pdf> <page> <x0> <y0> <x1> <y1>   the colours of a box's pixels, as shares
       word_float_probes.py --read <pdf dir> [names]
           per probe and page: every text line (baseline, each segment's x extent, the text's start), every fill
           that is not white (colour, box), every picture, and the box of the strokes of each colour"""
import hashlib, json, os, re, subprocess, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from word_defaults_probes import DECL, W, R, REL, CT_MAIN, CT_STYLES, CT_SETTINGS, CT_THEME, THEMES, styles
import word_tier2_probes as T
import word_region_obstacle_probes as RO
from word_tier2_probes import para, t

HERE = os.path.dirname(os.path.abspath(__file__))
SET = 'floats0'
CT_HEADER = 'application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml'
MARGIN, COL, TOP, FOOT = 72.0, 451.3, 92.0, 769.9
LINE = 12 * 1.220703125
SINGLE = '<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/>'
EXACT14 = '<w:spacing w:before="0" w:after="0" w:line="280" w:lineRule="exact"/>'
LABEL = '<w:spacing w:before="0" w:after="0" w:line="400" w:lineRule="exact"/>'
CENTRE = SINGLE + '<w:jc w:val="center"/>'
A4 = ('<w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" '
      'w:header="708" w:footer="708" w:gutter="0"/>')
A4_2COL = A4 + '<w:cols w:num="2" w:space="720"/>'
LETTER_LAND = ('<w:pgSz w:w="15840" w:h="12240" w:orient="landscape"/><w:pgMar w:top="720" w:right="720" '
               'w:bottom="720" w:left="720" w:header="360" w:footer="360" w:gutter="0"/>')
NS = ('xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" '
      'xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" '
      'xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"')
NS_VML = ('xmlns:v="urn:schemas-microsoft-com:vml" xmlns:o="urn:schemas-microsoft-com:office:office" '
          'xmlns:w10="urn:schemas-microsoft-com:office:word"')
LONG = T.LONG
BLUE, ORANGE = 'BDD7EE', 'F8CBAD'
DIAMOND = [(10800, 0), (21600, 10800), (10800, 21600), (0, 10800)]
ELL = [(0, 0), (10800, 0), (10800, 10800), (21600, 10800), (21600, 21600), (0, 21600)]      # prst "corner"


def emu(pt):
    return round(pt * 12700)


def tw(pt):
    return round(pt * 20)


def polygon(points):
    return ('<wp:wrapPolygon edited="0">' + f'<wp:start x="{points[0][0]}" y="{points[0][1]}"/>'
            + ''.join(f'<wp:lineTo x="{x}" y="{y}"/>' for x, y in points[1:] + points[:1]) + '</wp:wrapPolygon>')


def shape(n, wrap='square', x=MARGIN, y=0.0, w=COL, h=100.0, h_from='page', v_from='paragraph', align=None,
          dist_tb=0.0, lic=1, side='bothSides', prst='rect', poly=None, fill='FFE699', behind=0, rel=None, text=None):
    """A filled shape: its left `x` from `h_from` (or aligned `align`), its top `y` from `v_from`; 9 pt of distance
    at its sides, `dist_tb` above and below; a text box holding one line of `text` where given (Word's default
    insets, 7.2 at the sides and 3.6 above and below)"""
    if text is not None:
        return shape(n, wrap, x, y, w, h, h_from, v_from, align, dist_tb, lic, side, prst, poly, fill, behind, rel).replace(
            '<wps:cNvSpPr/>', '<wps:cNvSpPr txBox="1"/>').replace(f'name="Shape {n}"', f'name="Text Box {n}"').replace(
            '<wps:bodyPr/>', f'<wps:txbx><w:txbxContent>{para(t(text), SINGLE)}</w:txbxContent></wps:txbx>'
            '<wps:bodyPr rot="0" vert="horz" wrap="square" lIns="91440" tIns="45720" rIns="91440" bIns="45720" '
            'anchor="t" anchorCtr="0"><a:noAutofit/></wps:bodyPr>')
    poly = polygon(poly or [(0, 0), (0, 21600), (21600, 21600), (21600, 0)])
    wraps = {'square': f'<wp:wrapSquare wrapText="{side}"/>', 'topAndBottom': '<wp:wrapTopAndBottom/>',
             'none': '<wp:wrapNone/>', 'tight': f'<wp:wrapTight wrapText="{side}">{poly}</wp:wrapTight>',
             'through': f'<wp:wrapThrough wrapText="{side}">{poly}</wp:wrapThrough>'}
    pos_h = f'<wp:align>{align}</wp:align>' if align else f'<wp:posOffset>{emu(x)}</wp:posOffset>'
    return (f'<w:r><w:drawing {NS}><wp:anchor distT="{emu(dist_tb)}" distB="{emu(dist_tb)}" distL="114300" '
            f'distR="114300" simplePos="0" relativeHeight="{rel or f"2516593{n:02d}"}" behindDoc="{behind}" locked="0" '
            f'layoutInCell="{lic}" allowOverlap="1"><wp:simplePos x="0" y="0"/>'
            f'<wp:positionH relativeFrom="{h_from}">{pos_h}</wp:positionH>'
            f'<wp:positionV relativeFrom="{v_from}"><wp:posOffset>{emu(y)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{emu(w)}" cy="{emu(h)}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>{wraps[wrap]}'
            f'<wp:docPr id="{n}" name="Shape {n}"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData '
            'uri="http://schemas.microsoft.com/office/word/2010/wordprocessingShape"><wps:wsp><wps:cNvSpPr/><wps:spPr>'
            f'<a:xfrm><a:off x="0" y="0"/><a:ext cx="{emu(w)}" cy="{emu(h)}"/></a:xfrm><a:prstGeom prst="{prst}">'
            f'<a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val="{fill}"/></a:solidFill><a:ln w="6350"><a:solidFill>'
            '<a:srgbClr val="7F6000"/></a:solidFill></a:ln></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic>'
            '</wp:anchor></w:drawing></w:r>')


VML_PICTURE = (
    f'<w:r><w:pict {NS_VML}><v:shapetype id="_x0000_t75" coordsize="21600,21600" o:spt="75" o:preferrelative="t" '
    'path="m@4@5l@4@11@9@11@9@5xe" filled="f" stroked="f"><v:stroke joinstyle="miter"/><v:formulas>'
    '<v:f eqn="if lineDrawn pixelLineWidth 0"/><v:f eqn="sum @0 1 0"/><v:f eqn="sum 0 0 @1"/><v:f eqn="prod @2 1 2"/>'
    '<v:f eqn="prod @3 21600 pixelWidth"/><v:f eqn="prod @3 21600 pixelHeight"/><v:f eqn="sum @0 0 1"/>'
    '<v:f eqn="prod @6 1 2"/><v:f eqn="prod @7 21600 pixelWidth"/><v:f eqn="sum @8 21600 0"/>'
    '<v:f eqn="prod @7 21600 pixelHeight"/><v:f eqn="sum @10 21600 0"/></v:formulas>'
    '<v:path o:extrusionok="f" gradientshapeok="t" o:connecttype="rect"/><o:lock v:ext="edit" aspectratio="t"/>'
    '</v:shapetype><v:shape id="vmlPicture1" type="#_x0000_t75" style="position:absolute;margin-left:0;margin-top:0;'
    'width:60pt;height:40pt;z-index:251659264;mso-position-horizontal-relative:text;'
    'mso-position-vertical-relative:text"><v:imagedata r:id="rIdImg" o:title=""/><w10:wrap type="square"/>'
    '</v:shape></w:pict></w:r>')


def picture(n, wrap='square', x=MARGIN, y=0.0, w=150.0, h=140.0, h_from='page', v_from='paragraph', dist_lr=9.0,
            behind=0, side='bothSides'):
    """An anchored picture (the part's rIdImg, mid-grey), placed as shape() places its rectangle"""
    wraps = {'square': f'<wp:wrapSquare wrapText="{side}"/>', 'none': '<wp:wrapNone/>'}
    return (f'<w:r><w:drawing {NS} xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">'
            f'<wp:anchor distT="0" distB="0" distL="{emu(dist_lr)}" distR="{emu(dist_lr)}" simplePos="0" '
            f'relativeHeight="{251659264 + n}" behindDoc="{behind}" locked="0" layoutInCell="1" allowOverlap="1">'
            f'<wp:simplePos x="0" y="0"/><wp:positionH relativeFrom="{h_from}"><wp:posOffset>{emu(x)}</wp:posOffset>'
            f'</wp:positionH><wp:positionV relativeFrom="{v_from}"><wp:posOffset>{emu(y)}</wp:posOffset></wp:positionV>'
            f'<wp:extent cx="{emu(w)}" cy="{emu(h)}"/><wp:effectExtent l="0" t="0" r="0" b="0"/>{wraps[wrap]}'
            f'<wp:docPr id="{n}" name="Picture {n}"/><wp:cNvGraphicFramePr/><a:graphic><a:graphicData '
            'uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr>'
            f'<pic:cNvPr id="{n}" name="grey.png"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="rIdImg"/>'
            '<a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/>'
            f'<a:ext cx="{emu(w)}" cy="{emu(h)}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>'
            '</pic:pic></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>')


def lines(prefix, n, first=1):
    """n paragraphs of one line"""
    return ''.join(para(t(f'{prefix}{k:02d} one line of text.'), SINGLE) for k in range(first, first + n))


def borders(colour='000000'):
    return '<w:tblBorders>' + ''.join(f'<w:{e} w:val="single" w:sz="4" w:space="0" w:color="{colour}"/>' for e in (
        'top', 'left', 'bottom', 'right', 'insideH', 'insideV')) + '</w:tblBorders>'


def ftable(texts, width, fill=BLUE, overlap=None, row_h=None, ins=False, **tblp):
    """A floating table of one column, `width` pt, a row for each text, its cells shaded `fill`; tblp is the
    w:tblpPr (tblpX and tblpY in pt; the distances from the text 0 unless given)"""
    at = {'leftFromText': 0, 'rightFromText': 0, 'vertAnchor': 'text', 'horzAnchor': 'margin'}
    at.update(tblp)
    at = {k: v for k, v in at.items() if v is not None}
    for k in ('tblpX', 'tblpY', 'leftFromText', 'rightFromText'):
        if k in at:
            at[k] = tw(at[k])
    trpr = f'<w:trPr><w:trHeight w:val="{tw(row_h)}" w:hRule="exact"/></w:trPr>' if row_h else ''
    if ins:         # every row a tracked insertion, its text too
        mark = '<w:ins w:id="{}" w:author="Probe" w:date="2026-12-01T00:00:00Z"{}>'
        trpr = '<w:trPr>' + (f'<w:trHeight w:val="{tw(row_h)}" w:hRule="exact"/>' if row_h else '') + '@INS@</w:trPr>'
        rows = ''.join(
            '<w:tr>' + trpr.replace('@INS@', mark.format(900 + 2 * k, '/'))
            + f'<w:tc><w:tcPr><w:tcW w:w="{tw(width)}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" '
            f'w:fill="{fill}"/></w:tcPr>' + para(mark.format(901 + 2 * k, '') + t(x) + '</w:ins>', SINGLE)
            + '</w:tc></w:tr>' for k, x in enumerate(texts))
    return ('<w:tbl><w:tblPr><w:tblpPr ' + ' '.join(f'w:{k}="{v}"' for k, v in at.items()) + '/>'
            + (f'<w:tblOverlap w:val="{overlap}"/>' if overlap else '')
            + f'<w:tblW w:w="{tw(width)}" w:type="dxa"/>{borders()}<w:tblLayout w:type="fixed"/></w:tblPr>'
            f'<w:tblGrid><w:gridCol w:w="{tw(width)}"/></w:tblGrid>'
            + (rows if ins else ''.join(
                f'<w:tr>{trpr}<w:tc><w:tcPr><w:tcW w:w="{tw(width)}" w:type="dxa"/><w:shd w:val="clear" '
                f'w:color="auto" w:fill="{fill}"/></w:tcPr>{para(t(x), SINGLE)}</w:tc></w:tr>' for x in texts))
            + '</w:tbl>')


def cell_table(a, before=0):
    """`before` one-line paragraphs, "Before the table.", a table of two columns (225.65 pt) and two rows whose
    first cell holds `a`, "After the table." """
    rows = [[a, para(t('B1'), SINGLE)], [para(t('A2 next row.'), SINGLE), para(t('B2'), SINGLE)]]
    return (lines('F', before) + para(t('Before the table.'), SINGLE) + T.table(rows)
            + para(t('After the table.'), SINGLE))


def package(path, pid, note, body_xml, mode=15, sect=A4, header=None, picture=False, footer=None, label=True,
            doc_picture=False):
    """A docx of Word 365's default styles and theme at a compatibility mode (no w:compat at all where `mode` is
    None: the settings part is then empty): the label (one exact line of 20 pt), the body, one section; `header` is
    the default header's content, `picture` gives it a grey PNG as rIdImg, `doc_picture` gives the body one; `footer`
    is the default footer's content; no label where `label` is False"""
    assert len(note) < 84, note
    ct = [f'<Override PartName="/word/document.xml" ContentType="{CT_MAIN}"/>',
          f'<Override PartName="/word/styles.xml" ContentType="{CT_STYLES}"/>',
          f'<Override PartName="/word/settings.xml" ContentType="{CT_SETTINGS}"/>',
          f'<Override PartName="/word/theme/theme1.xml" ContentType="{CT_THEME}"/>']
    rels = [f'<Relationship Id="rId1" Type="{REL}styles" Target="styles.xml"/>',
            f'<Relationship Id="rId2" Type="{REL}settings" Target="settings.xml"/>',
            f'<Relationship Id="rId3" Type="{REL}theme" Target="theme/theme1.xml"/>']
    refs = ''
    if header is not None:
        ct.append(f'<Override PartName="/word/header1.xml" ContentType="{CT_HEADER}"/>')
        rels.append(f'<Relationship Id="rId4" Type="{REL}header" Target="header1.xml"/>')
        refs = '<w:headerReference w:type="default" r:id="rId4"/>'
    if footer is not None:
        ct.append(f'<Override PartName="/word/footer1.xml" ContentType="{T.CT_FOOTER}"/>')
        rels.append(f'<Relationship Id="rId5" Type="{REL}footer" Target="footer1.xml"/>')
        refs += '<w:footerReference w:type="default" r:id="rId5"/>'
    if doc_picture:
        rels.append(f'<Relationship Id="rIdImg" Type="{REL}image" Target="media/grey.png"/>')
    doc = (f'{DECL}<w:document xmlns:w="{W}" xmlns:r="{R}"><w:body>' + (para(t(f'{pid}: {note}'), LABEL) if label else '') + body_xml
           + f'<w:sectPr>{refs}{sect}</w:sectPr></w:body></w:document>')
    settings = (f'{DECL}<w:settings xmlns:w="{W}">' + ('' if mode is None else (
                f'<w:compat><w:compatSetting w:name="compatibilityMode" '
                f'w:uri="http://schemas.microsoft.com/office/word" w:val="{mode}"/></w:compat>')) + '</w:settings>')
    relationships = DECL + '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">'
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 15, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data if isinstance(data, bytes) else data.encode('utf-8'))
        entry('[Content_Types].xml', DECL + '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">'
              '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
              '<Default Extension="xml" ContentType="application/xml"/>'
              + ('<Default Extension="png" ContentType="image/png"/>' if picture or doc_picture else '') + ''.join(ct) + '</Types>')
        entry('_rels/.rels', relationships
              + f'<Relationship Id="rId1" Type="{REL}officeDocument" Target="word/document.xml"/></Relationships>')
        entry('word/document.xml', doc)
        entry('word/_rels/document.xml.rels', relationships + ''.join(rels) + '</Relationships>')
        entry('word/styles.xml', styles('word365'))
        entry('word/settings.xml', settings)
        entry('word/theme/theme1.xml', open(os.path.join(THEMES, 'theme-2023.xml'), encoding='utf-8').read())
        if header is not None:
            entry('word/header1.xml', f'{DECL}<w:hdr xmlns:w="{W}" xmlns:r="{R}">{header}</w:hdr>')
            if picture:
                entry('word/_rels/header1.xml.rels', relationships
                      + f'<Relationship Id="rIdImg" Type="{REL}image" Target="media/grey.png"/></Relationships>')
                entry('word/media/grey.png', T.png_grey())
        if footer is not None:
            entry('word/footer1.xml', f'{DECL}<w:ftr xmlns:w="{W}" xmlns:r="{R}">{footer}</w:ftr>')
        if doc_picture and not (header is not None and picture):
            entry('word/media/grey.png', T.png_grey())


CASES, CASES1, CASES2, CASES3, CASES4, CASES5 = [], [], [], [], [], []      # floats0, floats1, phase1, phase1b, sizes1, footslack1: name, note,
INTO = [CASES]                                      # writer), package's keywords
EXPECT = {}         # a probe's expected readings, which the tsv gives after its note (the label holds one line)


def case(name, note, body_xml, expect=None, **kw):
    INTO[0].append((name, note, body_xml, kw))
    if expect:
        EXPECT[name] = expect


# ---- group 1 (rules 5, 6): a full-width square box at a paragraph offset, against the body's foot (769.9)
def box(n, offset, text=True, before=0, after=55, **kw):
    """`before` lines, the anchor's line (the box `offset` below its top), then `after` lines, or two"""
    kw.setdefault('h', 100.0)
    return (lines('F', before) + para(shape(n, y=offset, **kw) + t('ANCHOR line.'), SINGLE)
            + lines('P', after if text else 2))


case('fz01-box-short-text', 'box: full width, square, 400 below its anchor (492 to 592); text after',
     box(1, 400.0))
case('fz02-box-short-notext', 'box: as fz01, two lines after the anchor', box(2, 400.0, text=False))
case('fz03-box-atfoot-text', 'box: 577.9 below its anchor: its foot on the body foot (769.9); text after',
     box(3, 577.9))
case('fz04-box-past-text', 'box: 607.9 below its anchor: 30 past the body foot (699.9 to 799.9); text after',
     box(4, 607.9))
case('fz05-box-past-notext', 'box: as fz04, two lines after the anchor', box(5, 607.9, text=False))
case('fz06-box-beyond-text', 'box: 700 below its anchor: its top past the body foot (792 to 892); text after',
     box(6, 700.0))
case('fz07-box-d-notext', 'box: anchor at 458.2 after 25 lines; 360 below it, 129.35 tall (818 to 948)',
     box(7, 360.0, text=False, before=25, h=129.35))
case('fz08-box-d-text', 'box: as fz07, 30 lines after the anchor', box(8, 360.0, before=25, after=30, h=129.35))
case('fz09-box-low-anchor', 'box: anchor at 677.9 after 40 lines; 20 below it, 100 tall (698 to 798)',
     box(9, 20.0, before=40, after=10))
case('fz10-box-past-none', 'box: as fz04, wrapNone', box(10, 607.9, wrap='none'))
case('fz11-box-past-mode14', 'box: as fz04, mode 14', box(11, 607.9), mode=14)
case('fz12-box-past-page', 'box: as fz04 placed from the page (699.9 to 799.9), not its paragraph',
     box(12, 699.9, v_from='page'))


# ---- group 2 (rule 6): a page-anchored frame taller than the room below it
def frame(n, y, v='page'):
    ppr = (f'<w:framePr w:w="4000" w:hSpace="180" w:wrap="around" w:vAnchor="{v}" w:hAnchor="margin" '
           f'w:y="{tw(y)}"/><w:shd w:val="clear" w:color="auto" w:fill="E2EFDA"/>{SINGLE}')
    return ''.join(para(t(f'Frame line {k:02d}'), ppr) for k in range(1, n + 1)) + lines('P', 60)


case('fz13-frame-fits', 'frame: 200 wide, page-anchored at 300, 20 lines (to 593): control', frame(20, 300.0))
case('fz14-frame-past-body', 'frame: page-anchored at 600, 14 lines (to 805): past the body foot, on the paper',
     frame(14, 600.0))
case('fz15-frame-past-paper', 'frame: page-anchored at 600, 20 lines (to 893): past the paper foot (841.9)',
     frame(20, 600.0))
case('fz16-frame-taller-than-page', 'frame: page-anchored at 300, 70 lines (1025 pt): taller than the paper',
     frame(70, 300.0))

# ---- group 3 (Enterprise CR-001 item 114, P1 to P5): an object anchored in a cell
A_LONG = 'A1 ' + LONG + ' ' + LONG
IN_CELL = dict(h_from='column', x=0.0, w=60.0, h=60.0)
case('fz17-cell-shape-left-long', 'cell: square shape 60 x 60 at the left of its first paragraph; long text',
     cell_table(para(shape(17, **IN_CELL) + t(A_LONG), SINGLE)))
case('fz18-cell-shape-right-long', 'cell: as fz17, the shape aligned right',
     cell_table(para(shape(18, align='right', **IN_CELL) + t(A_LONG), SINGLE)))
case('fz19-cell-shape-left-short', 'cell: as fz17, the text one short line',
     cell_table(para(shape(19, **IN_CELL) + t('A1 short.'), SINGLE)))
NESTED = dict(horzAnchor='text', leftFromText=9, rightFromText=9)
T3 = ['t1', 't2', 't3']
case('fz20-cell-table-left-long', 'cell: floating table 60 wide, 3 rows, left, before the long paragraph',
     cell_table(ftable(T3, 60, tblpXSpec='left', tblpY=0, **NESTED) + para(t(A_LONG), SINGLE)))
case('fz21-cell-table-right-long', 'cell: as fz20, the table at the right',
     cell_table(ftable(T3, 60, tblpXSpec='right', tblpY=0, **NESTED) + para(t(A_LONG), SINGLE)))


def five(third_run='', before_third=''):
    """A cell's five paragraphs of two lines; the third takes a run, or a table before it"""
    return ''.join((before_third if k == 3 else '') + para((third_run if k == 3 else '') + t(f'C{k} {LONG[:66]}'),
                                                            SINGLE) for k in range(1, 6))


case('fz22-cell-shape-third-down', 'cell: shape 60 x 60 anchored in the third paragraph, 20 below its top',
     cell_table(five(shape(22, y=20.0, **IN_CELL))))
case('fz23-cell-shape-third-up', 'cell: shape 60 x 60 anchored in the third paragraph, 20 above its top',
     cell_table(five(shape(23, y=-20.0, **IN_CELL))))
case('fz24-cell-table-third-down', 'cell: floating table before the third paragraph, tblpY 20',
     cell_table(five(before_third=ftable(T3, 60, tblpXSpec='left', tblpY=20, **NESTED))))
case('fz25-cell-table-third-up', 'cell: floating table before the third paragraph, tblpY -20',
     cell_table(five(before_third=ftable(T3, 60, tblpXSpec='left', tblpY=-20, **NESTED))))
ON_PAGE = dict(h_from='page', x=100.0, v_from='page', y=150.0, w=60.0, h=40.0)
for n, lic, mode in ((26, 1, 15), (27, 0, 15), (28, 1, 14), (29, 0, 14)):
    case(f'fz{n}-cell-lic{lic}-mode{mode}',
         f'cell: shape at 100, 150 from the page, layoutInCell {lic}, mode {mode}',
         cell_table(para(shape(n, lic=lic, **ON_PAGE) + t(A_LONG), SINGLE)), mode=mode)
A_SPLIT = 'A1 ' + ' '.join([LONG] * 6)
case('fz30-cell-split-shape-tall', 'cell: row from 648.6 runs past the foot; shape 60 x 200 in its paragraph',
     cell_table(para(shape(30, h_from='column', x=0.0, w=60.0, h=200.0) + t(A_SPLIT), SINGLE), before=36))
case('fz31-cell-split-table-tall', 'cell: as fz30, a floating table of twelve rows for the shape',
     cell_table(ftable([f't{k:02d}' for k in range(1, 13)], 60, tblpXSpec='left', tblpY=0, **NESTED)
                + para(t(A_SPLIT), SINGLE), before=36))
case('fz32-cell-split-shape-straddle', 'cell: as fz30, the shape 60 x 80, 80 below its paragraph (729 to 809)',
     cell_table(para(shape(32, h_from='column', x=0.0, w=60.0, h=80.0, y=80.0) + t(A_SPLIT), SINGLE), before=36))


# ---- group 4 (rules 21 to 24): two floating tables, in the body and in a cell; w:tblOverlap
def pair(first, second, between=''):
    return (para(t('Before. ' + LONG), SINGLE) + first + between + second
            + para(t('Anchor. ' + ' '.join([LONG] * 3)), SINGLE) + para(t('After. ' + LONG), SINGLE))


AB = (['a1', 'a2', 'a3'], ['b1', 'b2', 'b3'])
case('fz33-pair-opposite', 'pair: two text-anchored tables 100 wide on one anchor, left and right',
     pair(ftable(AB[0], 100, tblpXSpec='left', tblpY=0), ftable(AB[1], 100, ORANGE, tblpXSpec='right', tblpY=0)))
case('fz34-pair-same-identical', 'pair: both at the left with one w:tblpPr (tblpX 0, tblpY 0), adjacent',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, tblpX=0, tblpY=0)))
case('fz35-pair-same-x20', 'pair: both at the left, the second at tblpX 20 (across the first)',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, tblpX=20, tblpY=0)))
case('fz36-pair-same-x20-never', 'pair: as fz35, w:tblOverlap never on both',
     pair(ftable(AB[0], 100, overlap='never', tblpX=0, tblpY=0),
          ftable(AB[1], 100, ORANGE, overlap='never', tblpX=20, tblpY=0)))
MID = para(t('Mid.'), SINGLE)
case('fz37-pair-same-para-between', 'pair: one w:tblpPr, a one-line paragraph between the two tables',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, tblpX=0, tblpY=0), MID))
PAGE200 = dict(vertAnchor='page', tblpX=0, tblpY=200)
case('fz38-pair-page', 'pair: page-anchored at 200, one position, a paragraph between (rule 22)',
     pair(ftable(AB[0], 100, **PAGE200), ftable(AB[1], 100, ORANGE, **PAGE200), MID))
case('fz39-pair-page-never', 'pair: as fz38, w:tblOverlap never on both',
     pair(ftable(AB[0], 100, overlap='never', **PAGE200), ftable(AB[1], 100, ORANGE, overlap='never', **PAGE200),
          MID))
case('fz40-pair-cell-opposite', 'pair: in a cell, two tables 60 wide, left and right, then the long paragraph',
     cell_table(ftable(AB[0], 60, tblpXSpec='left', tblpY=0, **NESTED)
                + ftable(AB[1], 60, ORANGE, tblpXSpec='right', tblpY=0, **NESTED) + para(t(A_LONG), SINGLE)))
case('fz41-pair-cell-same-x20', 'pair: in a cell, both at the left, the second at tblpX 20',
     cell_table(ftable(AB[0], 60, tblpX=0, tblpY=0, **NESTED) + ftable(AB[1], 60, ORANGE, tblpX=20, tblpY=0, **NESTED)
                + para(t(A_LONG), SINGLE)))
case('fz42-pair-cell-same-x20-never', 'pair: as fz41, w:tblOverlap never on both',
     cell_table(ftable(AB[0], 60, overlap='never', tblpX=0, tblpY=0, **NESTED)
                + ftable(AB[1], 60, ORANGE, overlap='never', tblpX=20, tblpY=0, **NESTED) + para(t(A_LONG), SINGLE)))


# ---- group 5 (rule 2): a negative tblpY, mid-page (page 1) and on a page's first paragraph (page 2)
def negative(width, y):
    def half(k):
        return (ftable([f'n{k}a', f'n{k}b'], width, tblpX=0, tblpY=y)
                + para(t(f'Anchor{k}. ' + LONG + ' ' + LONG), SINGLE) + para(t(f'After{k}. ' + LONG), SINGLE))
    return (para(t('Before. ' + ' '.join([LONG] * 4)), SINGLE) + half(1)
            + '<w:p><w:r><w:br w:type="page"/></w:r></w:p>' + half(2))


case('fz43-neg-narrow-30', 'negative: table 150 wide, tblpY -30; page 2: on the page\'s first paragraph',
     negative(150, -30))
case('fz44-neg-narrow-90', 'negative: table 150 wide, tblpY -90; page 2: on the page\'s first paragraph',
     negative(150, -90))
case('fz45-neg-full-30', 'negative: table as wide as the column, tblpY -30; page 2: first paragraph',
     negative(COL, -30))
case('fz46-neg-full-90', 'negative: table as wide as the column, tblpY -90; page 2: first paragraph',
     negative(COL, -90))
case('fz47-neg-2col-narrow-30', 'negative: two columns (207.65), table 100 wide, tblpY -30',
     negative(100, -30), sect=A4_2COL)
case('fz48-neg-2col-full-90', 'negative: two columns, table as wide as its column, tblpY -90',
     negative(207.65, -90), sect=A4_2COL)


# ---- group 6 (rule 19): a header's own lines round its own shape; VML in a header's cell
def header(*runs_at, n=4):
    """n centred lines; runs_at maps a line's number to the run its paragraph opens with"""
    at = dict(runs_at)
    return ''.join(para(at.get(k, '') + t(f'Header line {k}'), CENTRE) for k in range(1, n + 1))


def header_cell(run, picture=False):
    rows = [[para(run + t('Header cell. ' + LONG), SINGLE), para(t('HB'), SINGLE)]]
    return T.table(rows) + para(t('Header after its table.'), SINGLE)


H_NARROW = dict(x=MARGIN, w=100.0, h=40.0)
case('fz49-header-span', 'header: four centred lines, a square shape 100 x 40 at the left from the first',
     lines('P', 5), header=header((1, shape(49, **H_NARROW))))
case('fz50-header-noroom', 'header: as fz49, the shape 445 wide (no room beside), 9 above and below',
     lines('P', 5), header=header((1, shape(50, x=MARGIN, w=445.0, h=40.0, dist_tb=9.0))))
case('fz51-header-above', 'header: the shape anchored in the third line, 20 above its top',
     lines('P', 5), header=header((3, shape(51, y=-20.0, **H_NARROW))))
case('fz52-header-vml-cell', 'header: a VML picture 60 x 40 with w10:wrap square in a cell of its table',
     lines('P', 5), header=header_cell(VML_PICTURE), picture=True)
case('fz53-header-dml-cell', 'header: fz52 with a DrawingML square shape for the VML picture',
     lines('P', 5), header=header_cell(shape(53, h_from='column', x=0.0, w=60.0, h=40.0)))


# ---- group 7 (rule 8): empty paragraphs beside a float that leaves 5, 20 and 40 pt
def empties(room, indent=0, as_shape=None):
    """A floating table of six exact rows of 16 pt at the left, leaving `room`; four empty paragraphs (the first
    its anchor), then a word too long for any of the rooms"""
    ppr = SINGLE + (f'<w:ind w:left="{tw(indent)}"/>' if indent else '')
    if as_shape:
        first = para(shape(as_shape, x=MARGIN, w=COL - room - 9, h=96.0), ppr)
        table = ''
    else:
        first = para('', ppr)
        table = ftable([f'e{k}' for k in range(1, 7)], COL - room, row_h=16, tblpX=0, tblpY=0)
    return (para(t('Before.'), SINGLE) + table + first + para('', ppr) * 3
            + para(t('Afterwordsafterwordsafterwords and the text after it.'), SINGLE) + para(t('Last.'), SINGLE))


case('fz54-empties-room5', 'empties: four beside a table 96 tall that leaves 5 pt', empties(5))
case('fz55-empties-room20', 'empties: four beside a table that leaves 20 pt', empties(20))
case('fz56-empties-room40', 'empties: four beside a table that leaves 40 pt', empties(40))
case('fz57-empties-room20-indent', 'empties: as fz55, the empties indented 36 pt', empties(20, indent=36))
case('fz58-empties-room40-indent', 'empties: as fz56, the empties indented 36 pt', empties(40, indent=36))
case('fz59-empties-shape-room5', 'empties: as fz54 beside a square shape (9 pt at its side, then 5)',
     empties(5, as_shape=59))


# ---- group 8 (rule 10): tight and through round a polygon, beside exact lines of 14 pt
def poly_body(n, wrap, prst, poly, side='bothSides'):
    s = shape(n, wrap, x=MARGIN + (COL - 120) / 2, y=150.0, v_from='page', w=120.0, h=120.0, prst=prst, poly=poly,
              side=side)
    return ''.join(para((s if k == 1 else '') + t(f'Q{k:02d} {LONG} {LONG[:60]}'), EXACT14) for k in range(1, 15))


case('fz60-poly-diamond-tight', 'polygon: a diamond 120 x 120 mid-column from 150, tight, both sides',
     poly_body(60, 'tight', 'diamond', DIAMOND))
case('fz61-poly-diamond-through', 'polygon: as fz60, through', poly_body(61, 'through', 'diamond', DIAMOND))
case('fz62-poly-ell-tight', 'polygon: an L (left arm, foot arm; the notch top right), tight, both sides',
     poly_body(62, 'tight', 'corner', ELL))
case('fz63-poly-ell-through', 'polygon: as fz62, through', poly_body(63, 'through', 'corner', ELL))
case('fz64-poly-diamond-tight-left', 'polygon: as fz60, text at the left only',
     poly_body(64, 'tight', 'diamond', DIAMOND, side='left'))


# ---- group 9: a tall page-anchored table at tblpY 114 on a landscape page (the body 36 to 576)
def tall(rows):
    return (para(t('Before the table.'), SINGLE)
            + ftable([f'R{k:02d}' for k in range(1, rows + 1)], 600, row_h=30, vertAnchor='page', tblpXSpec='center',
                     tblpY=114)
            + ''.join(para(t(f'S{k:02d} {LONG}'), SINGLE) for k in range(1, 4)))


case('fz65-tall-fits', 'tall: Letter landscape, page-anchored at 114, 14 rows of 30 (to 534): control',
     tall(14), sect=LETTER_LAND)
case('fz66-tall-past-foot', 'tall: 16 rows of 30 (to 594): 18 past the body foot (576)', tall(16), sect=LETTER_LAND)
case('fz67-tall-past-body', 'tall: 19 rows of 30 (570): taller than the body (540)', tall(19), sect=LETTER_LAND)


# ---- a second pass, asked by the first one's answers (Word for Mac, 2026-12-15)
# group 1: fz09's anchor went to the next page with its box; fz04's box moved up only when wrapped, mode 15, and
# placed from its paragraph
case('fz68-box-anchor-clear', 'box: anchor at 648.6; 40 below it (689 to 789): 669.9 would clear its line',
     box(68, 40.0, before=38, after=10))
case('fz69-box-anchor-in-band', 'box: anchor at 663.3; 30 below it (693 to 793): 669.9 is in its line',
     box(69, 30.0, before=39, after=10))
case('fz70-box-past-topbottom', 'box: as fz04, wrapTopAndBottom', box(70, 607.9, wrap='topAndBottom'))
case('fz71-box-past-narrow', 'box: as fz04, 100 wide at the left', box(71, 607.9, w=100.0))
case('fz72-box-beyond-mode14', 'box: as fz06, mode 14', box(72, 700.0), mode=14)
# group 3: fz30 and fz32 moved the whole row to the next page
case('fz73-cell-split-control', 'cell: as fz30 with no shape', cell_table(para(t(A_SPLIT), SINGLE), before=36))
case('fz74-cell-split-shape-above', 'cell: as fz30, the shape 60 x 60 (649 to 709, above the foot)',
     cell_table(para(shape(74, **IN_CELL) + t(A_SPLIT), SINGLE), before=36))
# group 4: fz41's second table stood beside the first with no w:tblOverlap; its w:tblpPr in the body
case('fz75-pair-same-x20-text9', 'pair: as fz35 with fz41\'s w:tblpPr (horzAnchor text, 9 pt from the text)',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0, **NESTED), ftable(AB[1], 100, ORANGE, tblpX=20, tblpY=0, **NESTED)))
# group 7: the empties were below at 5 pt and beside at 20
case('fz76-empties-room8', 'empties: four beside a table that leaves 8 pt', empties(8))
case('fz77-empties-room11', 'empties: four beside a table that leaves 11 pt', empties(11))
case('fz78-empties-room12', 'empties: four beside a table that leaves 12 pt', empties(12))
case('fz79-empties-room13', 'empties: four beside a table that leaves 13 pt', empties(13))


# ==== the round floats1 (2026-12-15): the probes A to J which the independent review of the draft asked for, less
# what floats0 answered, and floats0's own open items
INTO[0] = CASES1
BREAK = '<w:p><w:r><w:br w:type="page"/></w:r></w:p>'


def down_to(top, start=TOP, run=''):
    """One-line paragraphs, then an empty one of an exact height, so that the next paragraph's top is `top`; the
    first line holds `run`"""
    n = int((top - start - 15) // LINE)
    head = lines('F', n) if not run else para(run + t('F01 one line of text.'), SINGLE) + lines('F', n - 1, first=2)
    return head + para('', f'<w:spacing w:before="0" w:after="0" w:line="{tw(top - start - n * LINE)}" '
                           'w:lineRule="exact"/>')


def one_cell(content, width=250.0):
    """A table of one cell"""
    return (f'<w:tbl><w:tblPr><w:tblW w:w="{tw(width)}" w:type="dxa"/>{borders()}<w:tblLayout w:type="fixed"/>'
            f'</w:tblPr><w:tblGrid><w:gridCol w:w="{tw(width)}"/></w:tblGrid><w:tr><w:tc><w:tcPr>'
            f'<w:tcW w:w="{tw(width)}" w:type="dxa"/></w:tcPr>{content}</w:tc></w:tr></w:tbl>')


def intable(width):
    """A table in the flow: one column, three rows, shaded orange"""
    return (f'<w:tbl><w:tblPr><w:tblW w:w="{tw(width)}" w:type="dxa"/>{borders()}<w:tblLayout w:type="fixed"/>'
            f'</w:tblPr><w:tblGrid><w:gridCol w:w="{tw(width)}"/></w:tblGrid>'
            + ''.join(f'<w:tr><w:tc><w:tcPr><w:tcW w:w="{tw(width)}" w:type="dxa"/><w:shd w:val="clear" '
                      f'w:color="auto" w:fill="{ORANGE}"/></w:tcPr>{para(t(x), SINGLE)}</w:tc></w:tr>'
                      for x in ('i1', 'i2', 'i3')) + '</w:tbl>')


# ---- A (rule 6): an object 140 tall whose foot would be 46 past the foot, by its offset from its anchor
def foot(n, offset, kind='box', body_foot=FOOT):
    head = down_to(body_foot + 46 - 140 - offset)
    anchor = para(t('ANCHOR line.'), SINGLE)
    if kind == 'box':
        anchor = para(shape(n, y=offset, h=140.0) + t('ANCHOR line.'), SINGLE)
    elif kind == 'narrow':
        anchor = para(shape(n, y=offset, h=140.0, w=150.0) + t('ANCHOR line.'), SINGLE)
    elif kind == 'picture':
        anchor = para(picture(n, y=offset) + t('ANCHOR line.'), SINGLE)
    elif kind == 'table':
        head += ftable([f't{k}' for k in range(1, 8)], 150, row_h=20, tblpX=0, tblpY=offset)
    elif kind == 'frame':
        head += para(t('Frame.'), f'<w:framePr w:w="3000" w:h="2800" w:hRule="exact" w:hSpace="180" w:wrap="around" '
                                   f'w:vAnchor="text" w:hAnchor="margin" w:y="{tw(offset)}"/><w:shd w:val="clear" '
                                   f'w:color="auto" w:fill="E2EFDA"/>{SINGLE}')
    return head + anchor + lines('P', 20)


for n, off in ((80, 0), (81, 20), (82, 100), (83, 266)):
    case(f'fz{n}-foot-box-{off}', f'foot: full-width square box 140 tall, {off} below its anchor at {675.9 - off:.1f}',
         foot(n, off))
case('fz84-foot-narrow-100', 'foot: as fz82, the box 150 wide at the left', foot(84, 100, 'narrow'))
case('fz85-foot-picture-100', 'foot: as fz82, a square picture 150 x 140 at the left', foot(85, 100, 'picture'),
     doc_picture=True)
case('fz86-foot-table-100', 'foot: as fz82, a text-anchored table 150 wide, 7 rows of 20, tblpY 100',
     foot(86, 100, 'table'))
case('fz87-foot-frame-100', 'foot: as fz82, a text-anchored frame 150 wide, exactly 140, y 100',
     foot(87, 100, 'frame'))
FOOTER1 = para(t('Footer line 1'), SINGLE)
FOOTER4 = ''.join(para(t(f'Footer line {k}'), SINGLE) for k in range(1, 5))
case('fz88-foot-box-footer1', 'foot: fz83 (266 below its anchor) with a one-line footer; bottom margin 72',
     foot(88, 266), footer=FOOTER1)
case('fz89-foot-box-footer4', 'foot: bottom margin 14, a four-line footer (body foot 747.9); box to 793.9',
     foot(89, 266, body_foot=747.9), footer=FOOTER4, sect=A4.replace('w:bottom="1440"', 'w:bottom="280"'))


# ---- B (rule 15): a nested floating table's origin: the page, the margin or the text, in a cell
def nested_origin(v, first=False, width=100.0):
    nest = ftable(T3, width, vertAnchor=v, tblpX=0, tblpY=39)
    p3 = para(t('P3 ' + LONG + ' ' + LONG[:30]), SINGLE)
    cell = nest + p3 if first else para(t('P1 short.'), SINGLE) + para(t('P2 short.'), SINGLE) + nest + p3
    return lines('F', 8) + one_cell(cell) + para(t('After the table.'), SINGLE)


for n, v in ((90, 'page'), (91, 'margin'), (92, 'text')):
    case(f'fz{n}-nested-{v}', f'nested: cell 250 wide; P1, P2, a table 100 wide (vertAnchor {v}, tblpY 39), P3',
         nested_origin(v))
for n, v in ((93, 'page'), (94, 'margin'), (95, 'text')):
    case(f'fz{n}-nested-first-{v}', f'nested: the table first in its cell (vertAnchor {v}, tblpY 39), then P3',
         nested_origin(v, first=True))
case('fz96-nested-page-239', 'nested: as fz90, the table 239 wide', nested_origin('page', width=239.0))
case('fz97-nested-first-page-239', 'nested: as fz93, the table 239 wide', nested_origin('page', True, 239.0))


# ---- C (rule 13): a table in the flow right after a band
def beside(n, kind, width, in_cell=False):
    if kind == 'picture':
        at = dict(h_from='column', x=0.0) if in_cell else {}
        head = para(picture(n, w=150.0, h=100.0, **at) + t('Anchor.'), SINGLE)
    else:
        head = ftable([f'e{k}' for k in range(1, 7)], COL - 144, row_h=16, tblpX=0, tblpY=0) + para(t('Anchor.'), SINGLE)
    content = head + intable(width) + para(t('After. ' + LONG), SINGLE)
    if in_cell:
        content = one_cell(content, COL) + para(t('After the cell.'), SINGLE)
    return para(t('Before.'), SINGLE) + content


n = 98
for in_cell in (False, True):
    for kind, what in (('picture', 'a square picture 150 x 100'),
                       ('table', 'a floating table leaving 144')):
        for width in (100, 200):
            case(f'fz{n}-beside-{"cell-" if in_cell else ""}{kind}-{width}',
                 f'beside: {"in a cell, " if in_cell else ""}{what}; then a table {width} wide',
                 beside(n, kind, width, in_cell), doc_picture=kind == 'picture')
            n += 1


# ---- D (rule 8): the least room for an empty paragraph, 13 to 19 pt, a page for each
def threshold(kind, size):
    ppr = SINGLE + ('' if size == 12 else f'<w:rPr>{T.sz(size * 2)}</w:rPr>')
    pages = []
    for room in range(13, 20):
        if kind == 'table':
            first = ftable([f'e{k}' for k in range(1, 8)], COL - room, row_h=16, tblpX=0, tblpY=0) + para('', ppr)
        else:
            first = para(picture(room, w=COL - room, h=112.0, dist_lr=0.0), ppr)
        pages.append(para(t(f'Room {room}.'), SINGLE) + first + para('', ppr) * 3
                     + para(t('Afterwordsafterwordsafterwords and the text after it.'), SINGLE))
    return BREAK.join(pages)


n = 106
for kind in ('table', 'picture'):
    for size in (12, 20):
        case(f'fz{n}-room-{kind}-{size}pt',
             f'room: four empties ({size} pt) beside a {kind} 112 tall leaving 13 to 19, a page each',
             threshold(kind, size), doc_picture=kind == 'picture')
        n += 1

# ---- floats0's own open items
case('fz110-pair-never-first', 'pair: as fz35 (the second at tblpX 20), w:tblOverlap never on the first only',
     pair(ftable(AB[0], 100, overlap='never', tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, tblpX=20, tblpY=0)))
case('fz111-pair-never-second', 'pair: as fz35, w:tblOverlap never on the second only',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, overlap='never', tblpX=20, tblpY=0)))
case('fz112-header-some-noroom', 'header: a shape 300 x 40 at the left; its second line a word 250 wide',
     lines('P', 5),
     header=''.join(para((shape(112, x=MARGIN, w=300.0, h=40.0) if k == 1 else '') + t(
         'Headerwordheaderwordheaderwordheaderword' if k == 2 else f'Header line {k}'), SINGLE) for k in range(1, 5)))
case('fz113-poly-ell-tight-right', 'polygon: as fz62 (the L, tight), text at the right only',
     poly_body(113, 'tight', 'corner', ELL, side='right'))
case('fz114-poly-ell-tight-left', 'polygon: as fz62, text at the left only',
     poly_body(114, 'tight', 'corner', ELL, side='left'))
case('fz115-cell-split-shape-tall-mode14', 'cell: fz30 (shape 60 x 200 in a row across the foot), mode 14',
     cell_table(para(shape(115, h_from='column', x=0.0, w=60.0, h=200.0) + t(A_SPLIT), SINGLE), before=36), mode=14)
case('fz116-cell-split-table-tall-mode14', 'cell: fz31 (a floating table of twelve rows), mode 14',
     cell_table(ftable([f't{k:02d}' for k in range(1, 13)], 60, tblpXSpec='left', tblpY=0, **NESTED)
                + para(t(A_SPLIT), SINGLE), before=36), mode=14)
case('fz117-cell-split-shape-straddle-mode14', 'cell: fz32 (shape 60 x 80, 80 below its paragraph), mode 14',
     cell_table(para(shape(117, h_from='column', x=0.0, w=60.0, h=80.0, y=80.0) + t(A_SPLIT), SINGLE), before=36),
     mode=14)
case('fz118-frame-taller-after-five', 'frame: fz16 (page-anchored at 300, 70 lines) after five body lines',
     lines('B', 5) + frame(70, 300.0))

# ---- E (rule 4): a page-anchored table's tblpY above the measured body top (a header of three lines to 100.65);
# page 1: first in its section; page 2: after a break-only paragraph.  The label is the header's first line
TALL_HEADER = A4.replace('w:header="708"', 'w:header="1134"')


def above_body(y, v):
    def half(k):
        return (ftable([f'p{k}a', f'p{k}b'], 300, vertAnchor=v, tblpX=0, tblpY=y)
                + para(t(f'Anchor{k}. ' + LONG), SINGLE) + para(t(f'After{k}. ' + LONG), SINGLE))
    return half(1) + BREAK + half(2)


n = 119
for v in ('page', None):
    for y in (46, 120):
        name = f'fz{n}-above-{v or "unstated"}-{y}'
        note = f'above: header to 100.65; vertAnchor {v or "unstated"}, tblpY {y}; p2: after a break'
        case(name, note, above_body(y, v), sect=TALL_HEADER, label=False,
             header=para(t(f'fz{n}: {note}'), SINGLE) + para(t('Header line 2'), SINGLE) + para(t('Header line 3'), SINGLE))
        n += 1


# ---- F (group 9): the tall page-anchored table with a header, and its rows tracked insertions
def tall1(rows, ins=False):
    return (para(t('Before the table.'), SINGLE)
            + ftable([f'R{k:02d}' for k in range(1, rows + 1)], 600, row_h=30, ins=ins, vertAnchor='page',
                     tblpXSpec='center', tblpY=114)
            + ''.join(para(t(f'S{k:02d} {LONG}'), SINGLE) for k in range(1, 4)))


HEADER3 = ''.join(para(t(f'Header line {k}'), SINGLE) for k in range(1, 4))
case('fz123-tall-header-fits', 'tall: fz65 (14 rows) under a header of three lines (the body from 62)',
     tall1(14), sect=LETTER_LAND, header=HEADER3)
case('fz124-tall-header-past-foot', 'tall: fz66 (16 rows) under a header of three lines', tall1(16),
     sect=LETTER_LAND, header=HEADER3)
case('fz125-tall-tracked-fits', 'tall: fz65 (14 rows), every row a tracked insertion', tall1(14, True),
     sect=LETTER_LAND)
case('fz126-tall-tracked-past-foot', 'tall: fz66 (16 rows), every row a tracked insertion', tall1(16, True),
     sect=LETTER_LAND)

# ---- G (rules 22 to 24): the pair again: full width, tracked rows, an empty paragraph between, tblpY differing
EMPTY = para('', SINGLE)
case('fz127-pair-full-identical', 'pair: two full-width tables, one w:tblpPr, adjacent',
     pair(ftable(AB[0], COL, tblpX=0, tblpY=0), ftable(AB[1], COL, ORANGE, tblpX=0, tblpY=0)))
case('fz128-pair-full-empty-between', 'pair: as fz127, an empty paragraph between the two',
     pair(ftable(AB[0], COL, tblpX=0, tblpY=0), ftable(AB[1], COL, ORANGE, tblpX=0, tblpY=0), EMPTY))
case('fz129-pair-empty-between', 'pair: as fz37 (100 wide, one w:tblpPr), the paragraph between empty',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, tblpX=0, tblpY=0), EMPTY))
case('fz130-pair-identical-tracked', 'pair: as fz34 (adjacent, one w:tblpPr), the second\'s rows tracked insertions',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, ins=True, tblpX=0, tblpY=0)))
case('fz131-pair-y20', 'pair: adjacent, 100 wide, tblpX 0 both; tblpY 0 and 20',
     pair(ftable(AB[0], 100, tblpX=0, tblpY=0), ftable(AB[1], 100, ORANGE, tblpX=0, tblpY=20)))
case('fz132-pair-full-y20', 'pair: as fz131, full width', pair(ftable(AB[0], COL, tblpX=0, tblpY=0),
                                                              ftable(AB[1], COL, ORANGE, tblpX=0, tblpY=20)))

# ---- H (paint order): a behindDoc picture (x 100 to 200) and a white box in front (x 300 to 400), neither wrapped
YELLOW = '<w:shd w:val="clear" w:color="auto" w:fill="FFFF00"/>'


def over(top, height=70.0):
    return (picture(1, 'none', x=100.0, y=top, w=100.0, h=height, v_from='page', behind=1)
            + shape(2, 'none', x=300.0, y=top, w=100.0, h=height, v_from='page', fill='FFFFFF'))


case('fz133-paint-shaded-paragraph', 'paint: over a later shaded paragraph (135.9 to 194.5); objects 130 to 200',
     para(over(130.0) + t('Anchor.'), SINGLE) + lines('P', 2) + para(t(LONG + ' ' + LONG), YELLOW + SINGLE)
     + lines('Q', 3), doc_picture=True)
case('fz134-paint-shaded-cell', 'paint: over a later table\'s shaded cells (from 136); objects 130 to 200',
     para(over(130.0) + t('Anchor.'), SINGLE) + lines('P', 2)
     + f'<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/>{borders()}</w:tblPr><w:tblGrid><w:gridCol w:w="9026"/>'
     f'</w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w="9026" w:type="dxa"/>{YELLOW}</w:tcPr>'
     + para(t(LONG + ' ' + LONG), SINGLE) + '</w:tc></w:tr></w:tbl>' + lines('Q', 3), doc_picture=True)
case('fz135-paint-header-text', 'paint: the body\'s objects (30 to 100) over the header\'s text',
     para(over(30.0) + t('Anchor.'), SINGLE) + lines('P', 2), doc_picture=True,
     header=para(t(LONG + ' ' + LONG), SINGLE))
RED_BLUE = dict(wrap='none', v_from='page', w=100.0, h=100.0)


def reversed_heights(behind):
    return (shape(1, x=100.0, y=150.0, fill='FF0000', rel=251660000, behind=behind, **RED_BLUE)
            + shape(2, x=150.0, y=200.0, fill='0000FF', rel=251650000, behind=behind, **RED_BLUE))


case('fz136-paint-heights-front', 'paint: red then blue, in front; red\'s relativeHeight the higher',
     para(reversed_heights(0) + t('Anchor.'), SINGLE) + lines('P', 2))
case('fz137-paint-heights-behind-header', 'paint: a header\'s red then blue, behindDoc; red\'s height the higher',
     lines('P', 12), header=para(reversed_heights(1) + t('Header line 1'), SINGLE))

# ---- I: a band moved by its own wrap: a square picture 40 above its paragraph, where the paragraph before it
# takes a line more beside it
I_PIC = dict(w=60.0, h=60.0, y=-40.0)
case('fz138-own-wrap-cell', 'own wrap: in a cell, a picture 60 x 60 anchored in C3, 40 above its top',
     cell_table(para(t('C1 short.'), SINGLE) + para(t('C2 ' + LONG[:80]), SINGLE)
                + para(picture(138, h_from='column', x=0.0, **I_PIC) + t('C3 ' + LONG[:66]), SINGLE)
                + para(t('C4 ' + LONG[:66]), SINGLE)), doc_picture=True)
case('fz139-own-wrap-header', 'own wrap: in a header, a picture 60 x 60 anchored in H3, 40 above its top',
     lines('P', 5), picture=True,
     header=para(t('H1 short.'), SINGLE) + para(t('H2 ' + LONG[:168]), SINGLE)
     + para(picture(139, **I_PIC) + t('H3 ' + LONG[:66]), SINGLE) + para(t('H4 ' + LONG[:66]), SINGLE))
# ---- J: both sides in a region
case('fz140-header-both-sides', 'header: a square picture 151.3 x 40 mid-column, 150 at each side',
     lines('P', 5), picture=True,
     header=para(picture(140, x=MARGIN + 150, w=COL - 300, h=40.0) + t('Header. ' + LONG + ' ' + LONG), SINGLE))


# ==== the round phase1 (2026-12-15): what the fork's CR-096 phase 1 (Word's move up; the deferral narrowed to the
# anchor's line meeting the moved band) asked of Word first: P1 several boxes in one paragraph near the foot, P2 the
# anchor's spacing against the move up, P3 what follows a moved box, P4 the trigger in modes 12 and 14, P5 a kept
# paragraph beside a band at the foot, P6 a footnote beside rq01's band
INTO[0] = CASES2
AFTER_K = [TOP + k * LINE for k in range(60)]       # the top of the anchor after k one-line paragraphs


def spacing(before=0.0, after=0.0):
    return f'<w:spacing w:before="{tw(before)}" w:after="{tw(after)}" w:line="240" w:lineRule="auto"/>'


# ---- P1: several square boxes in one paragraph near the foot (full width unless said; the fork defers one box)
def several(before, boxes, after=20):
    """`before` lines, the anchor's line holding a box for each of `boxes` (shape()'s keywords), `after` lines"""
    return (lines('F', before) + para(''.join(shape(k, **kw) for k, kw in enumerate(boxes, 1)) + t('ANCHOR line.'),
                                      SINGLE) + lines('P', after))


case('fz141-several-stacked', 'several: anchor at 648.6; 60 tall, 20 and 90 below it (the second to 798.6)',
     several(38, [dict(y=20.0, h=60.0), dict(y=90.0, h=60.0)]))
case('fz142-several-stacked-5', 'several: anchor at 619.3; 60 tall, 25.56 and 95.56 below (the second to 774.9)',
     several(36, [dict(y=25.56, h=60.0), dict(y=95.56, h=60.0)]))
case('fz143-several-side-by-side', 'several: anchor at 648.6; 150 x 100, at the left 40 below, at the right 60 below',
     several(38, [dict(w=150.0, y=40.0), dict(x=MARGIN + COL - 150, w=150.0, y=60.0)]))
case('fz144-several-four', 'several: anchor at 663.3; four 100 x 60 at the left, 0, 70, 140 and 210 below it',
     several(39, [dict(w=100.0, h=60.0, y=70.0 * k) for k in range(4)]))
case('fz145-several-one-above', 'several: anchor at 458.2; 60 tall, 100 below (fits) and 280 below (to 798.2)',
     several(25, [dict(y=100.0, h=60.0), dict(y=280.0, h=60.0)]))
case('fz146-several-one-above-rev', 'several: as fz145, the box across the foot first in the paragraph',
     several(25, [dict(y=280.0, h=60.0), dict(y=100.0, h=60.0)]))


# ---- P2: the anchor's space-before, and the space-after of the line before it, against the move up (fz68's box)
def spaced(n, line_top, before, after):
    """The line before the anchor (`after` below it) and the anchor (`before` above it), placed so that the anchor's
    line top is `line_top`; fz68's box (full width, 100 tall) 40 + `before` below the anchor paragraph's top: 40
    below the line's top where the offset counts from the space-before's top, 40 + `before` where from the line's"""
    return (down_to(line_top - before - after - LINE) + para(t('BEFORE line.'), spacing(after=after))
            + para(shape(n, y=40.0 + before) + t('ANCHOR line.'), spacing(before=before)) + lines('P', 20))


n = 147
for kind, line_top in (('moved', AFTER_K[38]), ('fits', AFTER_K[18])):
    for after in (0, 12):
        for before in (0, 20, 40):
            case(f'fz{n}-space-{kind}-b{before}-a{after}',
                 f'space: anchor line {line_top:.1f}, before {before}, the previous line\'s after {after}; '
                 f'box {40 + before} below', spaced(n, line_top, before, after))
            n += 1


# ---- P3: what follows a box moved up: a table of five rows, then a paragraph (bench 49fe5bd42a)
def table5(width):
    """A table in the flow: one column `width` wide, five rows, shaded orange"""
    return (f'<w:tbl><w:tblPr><w:tblW w:w="{tw(width)}" w:type="dxa"/>{borders()}<w:tblLayout w:type="fixed"/>'
            f'</w:tblPr><w:tblGrid><w:gridCol w:w="{tw(width)}"/></w:tblGrid>'
            + ''.join(f'<w:tr><w:tc><w:tcPr><w:tcW w:w="{tw(width)}" w:type="dxa"/><w:shd w:val="clear" '
                      f'w:color="auto" w:fill="{ORANGE}"/></w:tcPr>{para(t(x), SINGLE)}</w:tc></w:tr>'
                      for x in ('r1', 'r2', 'r3', 'r4', 'r5')) + '</w:tbl>')


def follows(n, h, offset, w=COL, table_w=COL):
    """fz68's anchor (648.6) and a box `w` x `h`, `offset` below it; then the table and a paragraph"""
    return (lines('F', 38) + para(shape(n, y=offset, w=w, h=h) + t('ANCHOR line.'), SINGLE) + table5(table_w)
            + para(t('AFTER the table. ' + LONG), SINGLE) + lines('P', 10))


case('fz159-follows-table', 'follows: fz68 (the box moved up to 669.9), then a table of five rows, a paragraph',
     follows(159, 100.0, 40.0))
case('fz160-follows-table-room', 'follows: as fz159, the box 66 tall, 100 below (to 703.9 moved: two rows\' room)',
     follows(160, 66.0, 100.0))
case('fz161-follows-narrow-table-300', 'follows: as fz159, the box 100 wide, the table 300 wide (fits beside it)',
     follows(161, 100.0, 40.0, w=100.0, table_w=300.0))

# ---- P4: the trigger in modes 12 and 14: fz11's box (anchor at 92.0, full width, 100 tall), its foot past the
# body's foot short of the paper, past the paper's edge; and a box 60 tall wholly between the body's foot and the
# paper's (fz11 at mode 14: not moved; fz72: moved to the paper's foot)
n = 162
for mode in (12, 14):
    for what, offset, h, note in (
            ('past-10', 587.9, 100.0, 'its foot 10 past the body\'s foot (679.9 to 779.9)'),
            ('past-40', 617.9, 100.0, 'its foot 40 past the body\'s foot (709.9 to 809.9)'),
            ('past-70', 647.9, 100.0, 'its foot 70 past the body\'s foot (739.9 to 839.9)'),
            ('paper-10', 659.9, 100.0, 'its foot 10 past the paper\'s edge (751.9 to 851.9)'),
            ('paper-40', 689.9, 100.0, 'its foot 40 past the paper\'s edge (781.9 to 881.9)'),
            ('between', 683.0, 60.0, '60 tall, between the two feet (775 to 835)')):
        case(f'fz{n}-mode{mode}-{what}', f'mode {mode}: fz11\'s box, {note}', box(n, offset, h=h), mode=mode)
        n += 1

# ---- P5: a paragraph with w:keepLines beside a band 100 wide across the foot: six segments of 401 pt, one line
# each at full width, two each beside the band (the column 342.3 there); its top at 680, so that its six full-width
# lines end at 767.9, above the foot
SEGMENTS = [f'K{k} ' + ' '.join(LONG.split()[:17]) for k in range(1, 7)]
KEEP_BAND = dict(w=100.0, h=118.0)                  # 682 to 800 on the page, or 2 below the kept paragraph's top


def kept(n, heading=False, keep=True, own=False):
    """The band page-placed (682 to 800) and anchored in the first line, or (`own`) anchored in the kept paragraph;
    a w:keepNext heading line before the kept paragraph (`heading`); w:keepLines on it (`keep`)"""
    band = shape(n, v_from='page', y=682.0, **KEEP_BAND)
    body = ''.join(('<w:r><w:br/></w:r>' if k else '') + t(s) for k, s in enumerate(SEGMENTS))
    p = para((shape(n, y=2.0, **KEEP_BAND) if own else '') + body, ('<w:keepLines/>' if keep else '') + SINGLE)
    head = down_to(680.0 - LINE if heading else 680.0, run='' if own else band)
    if heading:
        head += para(t('HEADING kept with the next.'), '<w:keepNext/>' + SINGLE)
    return head + p + lines('P', 15)


n = 174
for mode in (15, 14):
    case(f'fz{n}-kept-band-mode{mode}', f'kept: keepLines from 680 (6 lines; 12 beside the band, 682 to 800); '
         f'mode {mode}', kept(n), mode=mode)
    case(f'fz{n + 1}-kept-heading-mode{mode}', f'kept: fz{n}, a keepNext heading line before it (665.35); mode {mode}',
         kept(n + 1, heading=True), mode=mode)
    n += 2
for mode in (15, 14):
    case(f'fz{n}-kept-own-box-mode{mode}', f'kept: fz174, the box anchored in the kept paragraph, 2 below its top; '
         f'mode {mode}', kept(n, own=True), mode=mode)
    n += 1
case('fz180-unkept-band-mode15', 'kept: fz174 without w:keepLines (control)', kept(180, keep=False))

# ---- P6: a footnote beside rq01's band: word_region_obstacle_probes.py's rq01 (twenty paragraphs of three lines,
# widows on, under that generator's label; a square shape 100 x 40 at the left, page-placed at 750 to 790, anchored
# in P01), and a footnote of 3 or 10 one-line paragraphs (Aptos 12 single, as the body) cited at P05's end
CT_FOOTNOTES = 'application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml'


def add_footnote(path, k):
    """Gives a package a footnote of k one-line paragraphs cited at the end of P05, and the two separators as Word
    writes them (settings list them in w:footnotePr, before w:compat)"""
    def sep(kind, i):
        return (f'<w:footnote w:type="{kind}" w:id="{i}"><w:p><w:pPr>{SINGLE}</w:pPr><w:r><w:{kind}/></w:r></w:p>'
                '</w:footnote>')
    sup = '<w:rPr><w:vertAlign w:val="superscript"/></w:rPr>'
    note = ''.join(para((f'<w:r>{sup}<w:footnoteRef/></w:r>' + t(f' Note line 1 of {k}.')) if j == 1
                        else t(f'Note line {j} of {k}.'), SINGLE) for j in range(1, k + 1))
    with zipfile.ZipFile(path) as z:
        parts = [(i.filename, z.read(i.filename)) for i in z.infolist()]
    with zipfile.ZipFile(path, 'w') as z:
        def entry(name, data):
            i = zipfile.ZipInfo(name, (2026, 12, 15, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(i, data if isinstance(data, bytes) else data.encode('utf-8'))
        for name, data in parts:
            x = data.decode('utf-8') if name.endswith(('.xml', '.rels')) else data
            if name == '[Content_Types].xml':
                x = x.replace('</Types>', '<Override PartName="/word/footnotes.xml" '
                                          f'ContentType="{CT_FOOTNOTES}"/></Types>')
            elif name == 'word/_rels/document.xml.rels':
                x = x.replace('</Relationships>', f'<Relationship Id="rIdFn" Type="{REL}footnotes" '
                                                  'Target="footnotes.xml"/></Relationships>')
            elif name == 'word/settings.xml':
                assert x.count('<w:compat>') == 1
                x = x.replace('<w:compat>', '<w:footnotePr><w:footnote w:id="-1"/><w:footnote w:id="0"/></w:footnotePr>'
                                            '<w:compat>')
            elif name == 'word/document.xml':
                at = x.index('</w:p>', x.index('>P05 '))
                x = x[:at] + f'<w:r>{sup}<w:footnoteReference w:id="1"/></w:r>' + x[at:]
            entry(name, x)
        entry('word/footnotes.xml', f'{DECL}<w:footnotes xmlns:w="{W}" xmlns:r="{R}">{sep("separator", -1)}'
              f'{sep("continuationSeparator", 0)}<w:footnote w:id="1">{note}</w:footnote></w:footnotes>')


def noted(n, k, top=750.0):
    """rq01 with its shape's top at `top`, and a footnote of k lines (none where k is 0)"""
    def write_noted(f, pid, note):
        RO.w_plain(RO.B, RO.shape(n, 'square', top=top, height=40.0, width=100.0))(f, pid, note)
        if k:
            add_footnote(f, k)
    return write_noted


# the measured foot the note should leave: the body's foot less the separator's line and the note's lines
RAISED = {k: FOOT - (k + 1) * LINE for k in (3, 10)}
case('fz181-note-none', 'note: rq01 (a shape 100 x 40 at 750 to 790, anchored in P01), no note (control)',
     noted(1, 0))
case('fz182-note-3', 'note: rq01, a footnote of three lines cited at the end of P05', noted(1, 3))
case('fz183-note-10', 'note: rq01, a footnote of ten lines cited at the end of P05', noted(1, 10))
case('fz184-note-3-raised', f'note: fz182, the shape {RAISED[3] - 20:.1f} to {RAISED[3] + 20:.1f} (across '
     f'{RAISED[3]:.1f}, the foot it leaves)', noted(1, 3, RAISED[3] - 20))
case('fz185-note-10-raised', f'note: fz183, the shape {RAISED[10] - 20:.1f} to {RAISED[10] + 20:.1f} (across '
     f'{RAISED[10]:.1f})', noted(1, 10, RAISED[10] - 20))

# ==== the round phase1b (2026-12-15): what docx4j's side of the fork's CR-096 phase 1 left open (its build agent's
# notes, F5; bench 854e54d0d4; corpus 7923): Q1 a box wider than the room to the paper's right edge, Q2 a VML text box
# at the body's foot, Q3 compatibility modes below 12
INTO[0] = CASES3
PAPER_W = 595.3                                     # A4's width (11906 twips)
LETTER = ('<w:pgSz w:w="12240" w:h="15840"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" '
          'w:header="720" w:footer="720" w:gutter="0"/>')
ASCENT = 11.35                                      # a body line's baseline below its top


def baseline(k):
    """The baseline of the k-th one-line paragraph after (k = 0: the paragraph at) the first body paragraph's top"""
    return TOP + k * LINE + ASCENT


def beside(band_top, foot=FOOT):
    """The baseline of the first line a band from `band_top` meets (set beside it), or None if none on the page"""
    k = int((band_top - TOP) // LINE)
    return baseline(k) if TOP + (k + 1) * LINE <= foot else None


def above(top, foot=FOOT):
    """The baseline of the last line set above a full-width band from `top` (or at the foot)"""
    return baseline(min(int((top - TOP) // LINE) - 1, int((foot - TOP) // LINE) - 1))


def vml_box(n, y, x=MARGIN, w=150.0, h=100.0, dist_tb=0.0, fill='FFE699', text='Box text.'):
    """A VML text box as Word 2003 wrote one (corpus 5123's form, without its o:gfxdata): v:shape of the type 202,
    its left `x` from the page and its top `y` from its paragraph, wrapped square, 9 pt at its sides and `dist_tb`
    above and below, holding one line of `text` in a v:textbox (VML's default insets, as DrawingML's)"""
    return (f'<w:r><w:pict {NS_VML}><v:shapetype id="_x0000_t202" coordsize="21600,21600" o:spt="202" '
            'path="m,l,21600r21600,l21600,xe"><v:stroke joinstyle="miter"/><v:path gradientshapeok="t" '
            f'o:connecttype="rect"/></v:shapetype><v:shape id="Text Box {n}" o:spid="_x0000_s{1025 + n}" '
            f'type="#_x0000_t202" style="position:absolute;margin-left:{x:g}pt;margin-top:{y:g}pt;width:{w:g}pt;'
            f'height:{h:g}pt;z-index:{251659264 + n};visibility:visible;mso-wrap-style:square;'
            f'mso-wrap-distance-left:9pt;mso-wrap-distance-top:{dist_tb:g}pt;mso-wrap-distance-right:9pt;'
            f'mso-wrap-distance-bottom:{dist_tb:g}pt;mso-position-horizontal:absolute;'
            'mso-position-horizontal-relative:page;mso-position-vertical:absolute;mso-position-vertical-relative:text;'
            f'v-text-anchor:top" fillcolor="#{fill}" strokecolor="#7F6000" strokeweight=".5pt"><v:textbox>'
            f'<w:txbxContent>{para(t(text), SINGLE)}</w:txbxContent></v:textbox><w10:wrap type="square" '
            'anchorx="page"/></v:shape></w:pict></w:r>')


# ---- Q1 (bench 854e54d0d4: a text box 793 wide, column align left, square, on a Letter page, drawn by Word from x 0,
# by docx4j from 72): a text box 100 tall, 200 below the first body paragraph's top (292 to 392), as wide as below
Q1_WIDTHS = ((500.0, 'to 572, on the paper'), (543.3, '20 past the paper'), (573.3, '50 past the paper'),
             (610.0, 'paper + 14.7'), (793.0, 'the bench'))
Q1_FORMS = {'colalign': ('col align left', dict(h_from='column', align='left')),
            'coloffset': ('col offset 0', dict(h_from='column', x=0.0)),
            'page72': ('page offset 72', dict(h_from='page', x=MARGIN))}


def q1_readings(w, paper=PAPER_W, left=MARGIN, right=MARGIN):
    """The box's left under each reading of Word's rule"""
    return {'kept': left, 'a': 0.0 if w > paper else left, 'b': max(0.0, min(left, paper - w)),
            'c': 0.0 if left + w > paper else left, 'd': max(0.0, min(left, paper - right - w)),
            'e': min(left, paper - w)}


def q1_expect(w, h=100.0, paper=PAPER_W, wrap='square'):
    r = q1_readings(w, paper)
    return ('x0 of the box (its text from x0 + 7.2) kept where placed: %.1f; (a) only a box wider than the paper to '
            '0: %.1f; (b) moved left until its right edge is on the paper, not past its left: %.1f; (c) any box past '
            'the paper to 0: %.1f; (d) its right edge onto the right margin: %.1f; (e) its right edge on the paper '
            'whatever: %.1f. ' % (r['kept'], r['a'], r['b'], r['c'], r['d'], r['e'])
            + ('Lines under it at full width, every reading' if wrap == 'none' else
               'Lines to %.1f, then from %.1f, every reading (no room beside it)' % (above(292.0), 292.0 + h + ASCENT)))


def q1_note(form, w, where, paper=PAPER_W):
    r = q1_readings(w, paper)
    xs = sorted({round(v, 1) for v in r.values()}, reverse=True)
    return f'offpaper: {form}; box {w:g} wide ({where}): x0 ' + ', '.join(f'{v:g}' for v in xs)


def q1_body(n, w, h=100.0, wrap='square', **pos):
    return para(shape(n, wrap=wrap, y=200.0, w=w, h=h, text='Box text.', **pos) + t('ANCHOR line.'), SINGLE) + lines(
        'P', 40)


n = 186
for key, mode in (('colalign', 15), ('colalign', 14), ('coloffset', 15), ('page72', 15)):
    form, pos = Q1_FORMS[key]
    for w, where in Q1_WIDTHS:
        case(f'fz{n}-offpaper-{key}-{w:.0f}' + ('-mode14' if mode == 14 else ''),
             q1_note(form + (', mode 14' if mode == 14 else ''), w, where), q1_body(n, w, **pos),
             expect=q1_expect(w), mode=mode)
        n += 1
case('fz206-offpaper-letter-793', q1_note('Letter, col align left', 793.0, '140.5 tall, bench', 612.0),
     q1_body(206, 793.0, h=140.5, **Q1_FORMS['colalign'][1]), expect=q1_expect(793.0, 140.5, 612.0), sect=LETTER)
for n, w in ((207, 543.3), (208, 793.0)):
    case(f'fz{n}-offpaper-colalign-{w:.0f}-wrapnone', q1_note('col align left, wrapNone', w, 'not wrapped'),
         q1_body(n, w, wrap='none', **Q1_FORMS['colalign'][1]), expect=q1_expect(w, wrap='none'))


# ---- Q2 (F5, corpus 5123): a text box 150 x 100 at the left margin, placed from the first body paragraph (92.0),
# wrapped square, as VML and as its DrawingML twin; its top and the first line set beside it (from x 231)
FOOTER2 = para(t('Footer line 1'), SINGLE) + para(t('Footer line 2'), SINGLE)
FOOTER_AT = 52.7                                     # the footer distance that puts a two-line footer's top at 759.9
RAISED_FOOT = round(841.9 - FOOTER_AT - 2 * LINE, 2)


def q2_body(kind, n, top, dist_tb=0.0):
    run = (vml_box(n, top - TOP, dist_tb=dist_tb) if kind == 'vml' else
           shape(n, x=MARGIN, y=top - TOP, w=150.0, h=100.0, dist_tb=dist_tb, text='Box text.'))
    return para(run + t('ANCHOR line.'), SINGLE) + lines('P', 55)


def q2_expect(readings, dist_tb=0.0, foot=FOOT):
    """`readings`: (what, the box's top); each with the first line beside the band"""
    def one(what, top):
        b = beside(top - dist_tb, foot)
        return f'{what} {top:.1f} to {top + 100:.1f}, first line beside it ' + (f'{b:.1f}' if b else 'none')
    return ('; '.join(one(*r) for r in readings) + f'. Page 1\'s last line {above(10000, foot):.1f} in each, no line '
            'below the box on its page; page 2 from 83.3')


def q2_case(n, kind, name, top, readings, note_tail, dist_tb=0.0, foot=FOOT, **kw):
    what = 'VML' if kind == 'vml' else 'DrawingML'
    case(f'fz{n}-vmlfoot-{kind}-{name}', f'vmlfoot: {what} 150x100 at {top:g}-{top + 100:g}{note_tail}',
         q2_body(kind, n, top, dist_tb), expect=q2_expect(readings, dist_tb, foot), **kw)


n = 209
for name, top, tail in (('above-2', 667.9, ' (2 above 769.9): stays'),
                        ('past-2p5', 672.4, ': top 669.9 moved, 672.4 not'),
                        ('past-10', 679.9, ': top 669.9 moved, 679.9 not'),
                        ('past-20', 689.9, ': top 669.9 moved, 689.9 not'),
                        ('past-40', 709.9, ': top 669.9 moved, 709.9 not'),
                        ('beyond', 792.0, ': 669.9 body, 741.9 paper, 792 not')):
    readings = ([('stays:', top)] if top + 100 <= FOOT else
                [('moved to the body\'s foot:', FOOT - 100), ('not moved:', top)])
    if top >= FOOT:
        readings.insert(1, ('moved to the paper\'s foot:', 841.9 - 100))
    for kind in ('vml', 'dml'):
        q2_case(n, kind, name, top, readings, tail)
        n += 1
for kind in ('vml', 'dml'):         # 5123's distances: does the box's foot or its band's land on the body's foot?
    q2_case(n, kind, 'dist-past-20', 689.9, [('its foot on the body\'s foot:', FOOT - 100),
                                             ('its band\'s foot (+3.6) on it:', FOOT - 103.6), ('not moved:', 689.9)],
            ', 3.6 above, below: 669.9 | 666.3 | 689.9', dist_tb=3.6)
    n += 1
# a two-line footer whose top (759.9) is 10 above the stated foot, its first baseline (771.2) just below it: 5123's
# footer (its top 775.29, 9.96 above the stated foot 785.25; the page number's baseline at 790.1, 4.85 below)
FOOTER_SECT = A4.replace('w:footer="708"', f'w:footer="{tw(FOOTER_AT)}"')
for name, top, tail in (('footer-between', 665.0, ', footer to 759.9: 659.9 raised, 665 not'),
                        ('footer-past-20', 689.9, ', footer: 659.9 raised | 669.9 | 689.9')):
    readings = [('moved to the raised foot (%.1f):' % RAISED_FOOT, RAISED_FOOT - 100)]
    readings += ([('not moved (it ends above the stated foot):', top)] if top + 100 <= FOOT else
                 [('moved to the stated foot:', FOOT - 100), ('not moved:', top)])
    for kind in ('vml', 'dml'):
        q2_case(n, kind, name, top, readings, tail, foot=RAISED_FOOT, footer=FOOTER2, sect=FOOTER_SECT)
        n += 1
for kind, name, top, tail, readings in (
        ('vml', 'past-20-mode14', 689.9, ', mode 14: 689.9 not, 669.9 body',
         [('not moved (the paper\'s rule):', 689.9), ('moved to the body\'s foot:', FOOT - 100)]),
        ('dml', 'past-20-mode14', 689.9, ', mode 14: 689.9 not, 669.9 body',
         [('not moved (the paper\'s rule, fz11):', 689.9), ('moved to the body\'s foot:', FOOT - 100)]),
        ('vml', 'beyond-mode14', 792.0, ', mode 14: 741.9 paper, 669.9 body, 792',
         [('moved to the paper\'s foot (fz72):', 741.9), ('moved to the body\'s foot:', FOOT - 100),
          ('not moved:', 792.0)])):
    q2_case(n, kind, name, top, readings, tail, mode=14)
    n += 1


# ---- Q3 (corpus 7923 is mode 11; docx4j reads no compatibilityMode as 12): phase1's key boxes (full width, 100 tall,
# placed from the first body paragraph) at mode 11 and with no w:compat at all
def q3_expect(top):
    """The box and the last line above it: as mode 15 (the body's foot), as modes 12 and 14 (the paper's), not moved"""
    paper = 841.9 - 100 if top + 100 > 841.9 else top
    return '; '.join(f'{what} {y:.1f} to {y + 100:.1f}, lines to {above(y):.1f}' for what, y in (
        ('as mode 15 (moved to the body\'s foot):', FOOT - 100), ('as modes 12 and 14:', paper), ('not moved:', top)))


n = 230
for mode in (11, None):
    for form, top, what in (('fz04', 699.9, 'past-30'), ('fz06', 792.0, 'beyond'), ('fz162', 679.9, 'past-10'),
                            ('fz165', 751.9, 'paper-10')):
        m = f'mode {mode}' if mode else 'no mode'
        note = {'past-30': '30 past the foot, 699.9-799.9: 669.9 | 699.9',
                'beyond': 'wholly past, 792-892: 669.9 | 741.9 | 792',
                'past-10': '10 past the foot, 679.9-779.9: 669.9 | 679.9',
                'paper-10': '10 past paper, 751.9-851.9: 669.9 | 741.9 | 751.9'}[what]
        case(f'fz{n}-lowmode-{"mode11" if mode else "nomode"}-{what}', f'lowmode: {m}, {form}\'s box, {note}',
             box(n, top - TOP), expect=q3_expect(top), mode=mode)
        n += 1

# ==== the round sizes1 (2026-12-16): a text box's size where it isn't its stored extent (corpus ndb badc3ff7cc, whose
# Simple Text Box is stored 185.9 x 110.6 and drawn by Word 258 x 30: wp14:sizeRelH 40% of the margin, a:spAutoFit),
# and the round phase1b's Q1 rule for what it didn't hold (a picture, a VML box, an effect extent, top and bottom)
INTO[0] = CASES4
NS_WP14 = 'xmlns:wp14="http://schemas.microsoft.com/office/word/2010/wordprocessingDrawing"'
BODY_H = 841.9 - 2 * MARGIN                         # A4's margin box: 451.3 x 697.9


def sized(xml, rel_h=None, rel_v=None, fit=None, paras=1, ppr=SINGLE, effect_r=0.0):
    """A shape()'s text box (or a picture()) with wp14:sizeRelH and sizeRelV (relativeFrom, pct as written: '40000'
    or '40%'), its autofit (`fit`: 'sp' a:spAutoFit, 'none' neither element; else a:noAutofit), `paras` paragraphs of
    one line in `ppr`, and an effect extent of `effect_r` at its right"""
    if fit == 'sp':
        xml = xml.replace('<a:noAutofit/>', '<a:spAutoFit/>')
    elif fit == 'none':
        xml = xml.replace('<a:noAutofit/>', '')
    if paras != 1 or ppr != SINGLE:
        xml = re.sub(r'<w:txbxContent>.*</w:txbxContent>', '<w:txbxContent>' + ''.join(
            para(t(f'Box line {k}.' if paras > 1 else 'Box text.'), ppr) for k in range(1, paras + 1))
            + '</w:txbxContent>', xml)
    if effect_r:
        xml = xml.replace('<wp:effectExtent l="0" t="0" r="0" b="0"/>', f'<wp:effectExtent l="0" t="0" r="{emu(effect_r)}" b="0"/>')
    rel = ''
    if rel_h:
        rel += f'<wp14:sizeRelH relativeFrom="{rel_h[0]}"><wp14:pctWidth>{rel_h[1]}</wp14:pctWidth></wp14:sizeRelH>'
    if rel_v:
        rel += f'<wp14:sizeRelV relativeFrom="{rel_v[0]}"><wp14:pctHeight>{rel_v[1]}</wp14:pctHeight></wp14:sizeRelV>'
    if rel:
        xml = xml.replace('<w:drawing ', f'<w:drawing {NS_WP14} ').replace('</wp:anchor>', rel + '</wp:anchor>')
    return xml


def sbody(n, box_xml):
    """The box (wrapNone unless said) 40 below the first body paragraph's top (132), its left at 72; lines after"""
    return para(box_xml + t('ANCHOR line.'), SINGLE) + lines('P', 30)


def s_case(n, what, note, expect, w=150.0, h=100.0, wrap='none', sect=A4, **kw):
    case(f'fz{n}-{what}', f'sizes: {note}', sbody(n, sized(shape(n, wrap=wrap, y=40.0, w=w, h=h, text='Box text.'),
                                                            **kw)), expect=expect, sect=sect)


ONE = 7.2 + LINE                                    # a box of one SINGLE line, its insets 3.6 above and below
n = 238
for what, note, expect, kw in (
        ('autofit-tall-1', 'spAutoFit, stored 150x100, one line', 'shrunk to its line: %.1f tall; kept: 100' % ONE,
         dict(fit='sp')),
        ('autofit-tall-3', 'spAutoFit, stored 150x100, three lines',
         'shrunk: %.1f; kept: 100' % (7.2 + 3 * LINE), dict(fit='sp', paras=3)),
        ('autofit-low-1', 'spAutoFit, stored 150x10, one line (control: grows)', 'grown: %.1f' % ONE,
         dict(fit='sp', h=10.0)),
        ('noautofit-tall', 'noAutofit, stored 150x100, one line (control)', '150 x 100', {}),
        ('nofit-tall', 'no autofit element, stored 150x100, one line', '150 x 100 (the schema\'s default)',
         dict(fit='none')),
        ('relh-margin-int', 'sizeRelH margin 40000, stored 150x100',
         'width 40%% of the margin box: %.1f; stored: 150' % (0.4 * COL), dict(rel_h=('margin', '40000'))),
        ('relh-margin-pct', 'sizeRelH margin "40%", stored 150x100 (badc3ff7cc\'s form)',
         'width %.1f; stored: 150' % (0.4 * COL), dict(rel_h=('margin', '40%'))),
        ('relh-page', 'sizeRelH page 40000, stored 150x100', 'width %.1f; stored: 150' % (0.4 * PAPER_W),
         dict(rel_h=('page', '40000'))),
        ('relh-leftmargin', 'sizeRelH leftMargin 50000', 'width 36; stored: 150', dict(rel_h=('leftMargin', '50000'))),
        ('relh-rightmargin', 'sizeRelH rightMargin 50000', 'width 36; stored: 150', dict(rel_h=('rightMargin', '50000'))),
        ('relh-insidemargin', 'sizeRelH insideMargin 50000', 'width 36; stored: 150',
         dict(rel_h=('insideMargin', '50000'))),
        ('relh-outsidemargin', 'sizeRelH outsideMargin 50000', 'width 36; stored: 150',
         dict(rel_h=('outsideMargin', '50000'))),
        ('relh-zero', 'sizeRelH page 0, stored 150x100 (Word\'s usual form)', '150 x 100', dict(rel_h=('page', '0'))),
        ('relv-margin', 'sizeRelV margin 20000, stored 150x100', 'height 20%% of the margin box: %.1f; stored: 100'
         % (0.2 * BODY_H), dict(rel_v=('margin', '20000'))),
        ('relv-page', 'sizeRelV page 20000', 'height %.1f; stored: 100' % (0.2 * 841.9), dict(rel_v=('page', '20000'))),
        ('relv-topmargin', 'sizeRelV topMargin 50000', 'height 36; stored: 100', dict(rel_v=('topMargin', '50000'))),
        ('relv-bottommargin', 'sizeRelV bottomMargin 50000', 'height 36; stored: 100',
         dict(rel_v=('bottomMargin', '50000'))),
        ('relv-insidemargin', 'sizeRelV insideMargin 50000', 'height 36 (top or bottom); stored: 100',
         dict(rel_v=('insideMargin', '50000'))),
        ('relv-outsidemargin', 'sizeRelV outsideMargin 50000', 'height 36; stored: 100',
         dict(rel_v=('outsideMargin', '50000'))),
        ('relv-autofit', 'sizeRelV margin 20000 + spAutoFit, one line',
         'its line: %.1f; 20%%: %.1f; stored: 100' % (ONE, 0.2 * BODY_H), dict(rel_v=('margin', '20000'), fit='sp')),
        ('relh-autofit', 'sizeRelH margin 40000 + spAutoFit, one line',
         '%.1f x %.1f; stored 150 x 100' % (0.4 * COL, ONE), dict(rel_h=('margin', '40000'), fit='sp'))):
    s_case(n, what, note, expect, **kw)
    n += 1
# badc3ff7cc's box: Letter landscape, column centre, square, 40% x 20% of the margin box, spAutoFit, its text in Normal
case('fz259-badc-form', 'sizes: badc3ff7cc\'s: Letter landscape, col centre, 40%/20% margin, spAutoFit',
     para(t('Before the box.'), SINGLE) + para(sized(shape(259, wrap='square', y=14.4, w=185.9, h=110.6, h_from='column',
                                                          align='center', text='Box text.'),
                                                    rel_h=('margin', '40%'), rel_v=('margin', '20%'), fit='sp', ppr='')
                                              + t('ANCHOR line.'), SINGLE) + lines('P', 30),
     expect='259.2 wide (40% of 648) at x 266.4 (centred in 72..720), as tall as its Normal line and insets; stored '
            '185.9 x 110.6 at x 302.0', sect=LETTER_LAND.replace('720"', '1440"').replace('w:header="360" w:footer="360"',
                                                                                         'w:header="720" w:footer="720"'))
# Q1 for what the round phase1b didn't hold: 543.3 wide (20 past the paper's edge at 72): (b) moves it to 52
case('fz260-offpaper-picture-543', 'offpaper: a picture, col align left, square, 543.3 wide: x0 72, 52',
     para(picture(260, wrap='square', y=200.0, w=543.3, h=100.0, x=0.0, h_from='column') + t('ANCHOR line.'), SINGLE)
     + lines('P', 40), expect='x0 52 (the text box\'s rule); kept: 72', doc_picture=True)
case('fz261-offpaper-picture-543-wrapnone', 'offpaper: the picture of fz260 wrapNone: x0 72',
     para(picture(261, wrap='none', y=200.0, w=543.3, h=100.0, x=0.0, h_from='column') + t('ANCHOR line.'), SINGLE)
     + lines('P', 40), expect='x0 72, past the paper (as fz207)', doc_picture=True)
case('fz262-offpaper-vml-543', 'offpaper: a VML text box at 72 from the page, square, 543.3 wide: x0 72, 52',
     para(vml_box(262, 200.0, w=543.3) + t('ANCHOR line.'), SINGLE) + lines('P', 40),
     expect='x0 52 (as DrawingML); kept: 72')
case('fz263-offpaper-effect-543', 'offpaper: fz187 with an effect extent of 20 at its right: x0 52, 32, 72',
     q1_body(263, 543.3, **Q1_FORMS['colalign'][1]).replace(
         '<wp:effectExtent l="0" t="0" r="0" b="0"/>', f'<wp:effectExtent l="0" t="0" r="{emu(20)}" b="0"/>'),
     expect='x0 52 (its extent onto the paper); 32 (extent and effect onto it); kept 72')
case('fz264-offpaper-tab-543', 'offpaper: fz187 wrapped top and bottom: x0 52, 72',
     q1_body(264, 543.3, wrap='topAndBottom', **Q1_FORMS['colalign'][1]),
     expect='x0 52 (as square); kept: 72')

# ==== the round footslack1 (2026-12-16, asked by the fork for fop/CR-102): corpus real 11783's page 1 loses its lines
# under docx4j's narrow marking because the fork moves its "Week 1" VML box (114.95 x 523.5, 9 below its paragraph,
# square, 3.6 above and below) up by 2.27, its foot that far past a raised foot (the footer's top), where Word leaves it.
# The round phase1b moved a box 2.5 past (fz211) and 5 past a raised foot (fz223), so: is there a slack below 2.5, or
# does 11783's form matter (its anchor the section's only paragraph, carrying the section's sectPr; a box nearly the
# body's height; a second box beside it)?  11783's geometry, its text purpose-built: A4 landscape, margins 227 (left
# 284), header 170 and footer 57 (twips); a header of two Calibri 11 lines (the body from 35.36) and a footer of two
# (a right-aligned PAGE field and an empty paragraph: its top 565.59, 18.36 above the stated foot 583.95).
INTO[0] = CASES5
LAND = ('<w:pgSz w:w="16838" w:h="11906" w:orient="landscape"/><w:pgMar w:top="227" w:right="227" w:bottom="227" '
        'w:left="284" w:header="170" w:footer="57" w:gutter="0"/>')
CAL11 = '<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/><w:sz w:val="22"/><w:szCs w:val="22"/>'
HF_PPR = f'<w:spacing w:before="0" w:after="0" w:line="240" w:lineRule="auto"/><w:rPr>{CAL11}</w:rPr>'
HEAD2 = (f'<w:p><w:pPr>{HF_PPR}</w:pPr><w:r><w:rPr>{CAL11}</w:rPr><w:t>Header line 1</w:t></w:r></w:p>'
         f'<w:p><w:pPr>{HF_PPR}</w:pPr></w:p>')
FOOT2 = (f'<w:p><w:pPr>{HF_PPR.replace("<w:rPr>", "<w:jc w:val=\"right\"/><w:rPr>")}</w:pPr>'
         f'<w:r><w:rPr>{CAL11}</w:rPr><w:fldChar w:fldCharType="begin"/></w:r><w:r><w:rPr>{CAL11}</w:rPr>'
         '<w:instrText xml:space="preserve"> PAGE </w:instrText></w:r><w:r><w:rPr>' + CAL11
         + '</w:rPr><w:fldChar w:fldCharType="separate"/></w:r><w:r><w:rPr>' + CAL11 + '</w:rPr><w:t>1</w:t></w:r>'
         '<w:r><w:rPr>' + CAL11 + f'</w:rPr><w:fldChar w:fldCharType="end"/></w:r></w:p><w:p><w:pPr>{HF_PPR}</w:pPr></w:p>')
C11 = 11 * 1.220703125                              # a Calibri 11 line (13.43)
BODY_TOP = 170 / 20 + 2 * C11                       # the header's foot, below the top margin (11.35): 35.36
FOOT_TOP = 11906 / 20 - 57 / 20 - 2 * C11           # the footer's top: 565.59
STATED_FOOT = 11906 / 20 - 227 / 20                 # 583.95
BOX_TOP = BODY_TOP + 9.0                            # 44.36, as Word draws 11783's Week 1 (44.4)
BOX_X = 284 / 20 + 213.05                           # 11783's Week 1, from the page


def slack_body(n, foot, d, form, footer=True):
    """The anchor paragraph holding a box whose foot is `d` past `foot`; form A1 (the anchor the first section's only
    paragraph, carrying its sectPr; a second section after, as 11783), A2 (three paragraphs after it, one section), A3
    (A1 with a DrawingML box), A4 (A1 with a second box beside it, 11783's Text Box 4, not crossing)"""
    h = foot + d - BOX_TOP
    box = (shape(n, wrap='square', x=BOX_X, y=9.0, w=114.95, h=h, dist_tb=3.6, text='Box text.') if form == 'A3'
           else vml_box(n, 9.0, x=BOX_X, w=114.95, h=h, dist_tb=3.6))
    if form == 'A4':
        box += vml_box(n + 500, 9.35, x=284 / 20 + 455.5, w=116.4, h=464.9, dist_tb=3.6, fill='BDD7EE')
    refs = ('<w:headerReference w:type="default" r:id="rId4"/>'
            + ('<w:footerReference w:type="default" r:id="rId5"/>' if footer else ''))
    if form == 'A2':
        return para(box + t('ANCHOR line.'), SINGLE) + lines('P', 3)
    return (f'<w:p><w:pPr>{SINGLE}<w:sectPr>{refs}{LAND}</w:sectPr></w:pPr>{box}<w:r><w:t>ANCHOR line.</w:t></w:r>'
            '</w:p>' + para(t('The next section.'), SINGLE))


def slack_expect(foot, d, what):
    top, h = BOX_TOP, foot + d - BOX_TOP
    return (f'{what}; the box {top:.2f} to {top + h:.2f} ({d:g} past {foot:.2f}): not moved {top:.2f}; moved to end on '
            f'it {top - max(d, 0):.2f}. Read: its fill, the footer\'s PAGE baseline, lines beside it (A2)')


n = 265
for form, what in (('A1', 'A1 11783\'s form'), ('A2', 'A2 three paragraphs after'), ('A3', 'A3 DrawingML'),
                   ('A4', 'A4 a second box beside')):
    for d in ((1.0, 2.0, 3.0) if form == 'A4' else (-0.5, 0.0, 0.5, 1.0, 1.5, 2.0, 2.5, 3.0)):
        sect = LAND if form == 'A2' else A4                 # A1, A3, A4: the second section A4 portrait, as 11783
        case(f'fz{n}-footslack-{form.lower()}-d{d:+.1f}'.replace('+', 'p').replace('-d-', '-dm'),
             f'footslack: {what}, box foot {d:g} past the footer top', slack_body(n, FOOT_TOP, d, form),
             expect=slack_expect(FOOT_TOP, d, what), sect=sect, header=HEAD2, footer=FOOT2, label=False)
        n += 1
for d in (0.5, 1.0, 1.5, 2.0, 2.5):                         # B: no footer, the stated foot (fz209 2 clear, fz211 2.5 past)
    case(f'fz{n}-footslack-b-d{d:+.1f}'.replace('+', 'p'), f'footslack: B no footer, box foot {d:g} past the stated foot',
         slack_body(n, STATED_FOOT, d, 'A1', footer=False),
         expect=slack_expect(STATED_FOOT, d, 'B no footer'), sect=A4, header=HEAD2, label=False)
    n += 1

# ==== the round footslack2 (2026-12-16): footslack1 found no box moved, up to 3 past the footer's top and 2.5 past the
# stated foot, where phase1b's fz211 (2.5 past the stated foot) was moved; so which of 11783's traits keeps it?  The
# same page and header and footer; one section; VML unless said; the box's foot d past the footer's top (565.59).
CASES6 = []
INTO[0] = CASES6


def slack2_body(n, before, offset, h, kind='vml'):
    """`before` one-line paragraphs, then the anchor holding a box `offset` below its top and `h` high, three after"""
    box = (shape(n, wrap='square', x=BOX_X, y=offset, w=114.95, h=h, dist_tb=3.6, text='Box text.') if kind == 'dml'
           else vml_box(n, offset, x=BOX_X, w=114.95, h=h, dist_tb=3.6))
    return lines('F', before) + para(box + t('ANCHOR line.'), SINGLE) + lines('P', 3)


n = 297
for what, before, offset, short, kind, ds in (
        ('tall-off9', 0, 9.0, False, 'vml', (5.0, 10.0, 20.0)),       # 11783's form, further past
        ('tall-off0', 0, 0.0, False, 'vml', (2.5, 5.0)),              # its top on the anchor's top
        ('tall-off20', 0, 20.0, False, 'vml', (2.5, 5.0)),            # its top below the anchor's first line (to 50.0)
        ('tall-second', 1, 9.0, False, 'vml', (2.5, 5.0)),            # the anchor the page's second paragraph
        ('short-far', 0, None, True, 'vml', (2.5, 5.0)),              # 100 high, far below its anchor (phase1b's form)
        ('short-far-dml', 0, None, True, 'dml', (2.5,)),
        ('tall-off20-dml', 0, 20.0, False, 'dml', (5.0,))):
    for d in ds:
        anchor_top = BODY_TOP + before * LINE
        if short:
            h = 100.0
            off = FOOT_TOP + d - h - anchor_top
        else:
            off = offset
            h = FOOT_TOP + d - (anchor_top + off)
        top = anchor_top + off
        case(f'fz{n}-footslack2-{what}-d{d:g}', f'footslack2: {what}, foot {d:g} past the footer top ({kind})',
             slack2_body(n, before, off, h, kind),
             expect=f'box {top:.2f} to {top + h:.2f}: not moved {top:.2f}; moved to end on the footer top {top - d:.2f}',
             sect=LAND, header=HEAD2, footer=FOOT2, label=False)
        n += 1

# ==== the round celltable1 (2026-12-16, plan step 2, CR-096 §8's 1d80defeab): a floating table nested in a table cell,
# anchored to the page (tblpY 39.05, horzAnchor margin, tblOverlap never), the cell's first content, its paragraphs
# after it; Word draws them above the table, which starts 39 below the cell's top, where docx4j put the table at the
# cell's top and the paragraphs below it.  An outer table of two columns (225.65 each, Word's 5.4 cell margins: a
# cell's text 214.25 wide), its second row's first cell holding the nested table (shaded BDD7EE, two rows) and three
# one-line paragraphs; the first row and the paragraph before the table fixed, so the second row's top is known.
CASES7 = []
INTO[0] = CASES7


def cell_case_body(nested, before_in_cell=False):
    """'Before the table.', an outer 2x2 table whose second row's first cell holds `nested` and three paragraphs (one
    before it where said), 'After the table.' and lines after"""
    cell = ((para(t('Cell before.'), SINGLE) if before_in_cell else '') + nested
            + para(t('Cell line 1.'), SINGLE) + para(t('Cell line 2.'), SINGLE) + para(t('Cell line 3.'), SINGLE))
    rows = [[para(t('A1 first row.'), SINGLE), para(t('B1'), SINGLE)], [cell, para(t('B2'), SINGLE)]]
    return para(t('Before the table.'), SINGLE) + T.table(rows) + para(t('After the table.'), SINGLE) + lines('P', 5)


n = 310
for what, note, kw, width, extra in (
        ('page39', 'vertAnchor page, tblpY 39 (1d80defeab\'s), full width', dict(vertAnchor='page', tblpY=39.05), 214.0, {}),
        ('page0', 'vertAnchor page, tblpY 0', dict(vertAnchor='page', tblpY=0.0), 214.0, {}),
        ('page10', 'vertAnchor page, tblpY 10 (under a line)', dict(vertAnchor='page', tblpY=10.0), 214.0, {}),
        ('page80', 'vertAnchor page, tblpY 80 (five lines)', dict(vertAnchor='page', tblpY=80.0), 214.0, {}),
        ('margin39', 'vertAnchor margin, tblpY 39', dict(vertAnchor='margin', tblpY=39.05), 214.0, {}),
        ('text39', 'vertAnchor text, tblpY 39 (control)', dict(vertAnchor='text', tblpY=39.05), 214.0, {}),
        ('page39-narrow', 'vertAnchor page, tblpY 39, 120 wide (room beside)', dict(vertAnchor='page', tblpY=39.05), 120.0, {}),
        ('page39-after', 'vertAnchor page, tblpY 39, a paragraph before it in the cell', dict(vertAnchor='page', tblpY=39.05),
         214.0, dict(before_in_cell=True)),
        ('page39-hpage', 'vertAnchor page, tblpY 39, horzAnchor page tblpX 0', dict(vertAnchor='page', tblpY=39.05,
                                                                               horzAnchor='page', tblpX=0.0), 214.0, {}),
        ('page39-overlap', 'vertAnchor page, tblpY 39, no tblOverlap', dict(vertAnchor='page', tblpY=39.05), 214.0,
         dict(overlap_default=True))):
    overlap = None if extra.get('overlap_default') else 'never'
    nested = ftable(['Nested row one.', 'Nested row two.'], width, overlap=overlap, **kw)
    case(f'fz{n}-celltable-{what}', f'celltable: {note}', cell_case_body(nested, extra.get('before_in_cell', False)),
         expect='the nested table\'s top (its fill) against the second row\'s top (the outer borders); the cell\'s lines '
                'above or below it; the row\'s height')
    n += 1

# ==== the round regionwrap1 (2026-12-16, for the fork's fop/CR-103, decision 11, before CR-096 phase 2's build): P1 tab
# stops beside a header picture, P9 a page-anchored shape over a header's or a footer's text, P10 centred text in the
# two segments round a mid-column header picture (from round floats1's J, fz140).  Mode 15, A4, margins 72, the header
# and footer 35.4 from the paper's edges.
CASES8 = []
INTO[0] = CASES8
TABS = '<w:tabs><w:tab w:val="center" w:pos="4513"/><w:tab w:val="right" w:pos="9026"/></w:tabs>'
TAB = '<w:r><w:tab/></w:r>'


def tabbed(k, run=''):
    """a header paragraph: 'L<k>', a centre stop at 225.65 from the margin, 'Centre <k>', a right stop at 451.3, 'R<k>'"""
    return para(run + t(f'L{k}') + TAB + t(f'Centre {k}') + TAB + t(f'R{k}'), SINGLE + TABS)


for n, what, note, w in ((320, 'p1-control', 'P1: three tabbed header lines, no picture (the stops)', None),
                         (321, 'p1-pic100', 'P1: a square picture 100 x 40 at the margin, in the first', 100.0),
                         (322, 'p1-pic260', 'P1: the picture 260 wide, the centre stop (297.65) under it', 260.0)):
    first = picture(n, x=MARGIN, w=w, h=40.0) if w else ''
    case(f'fz{n}-regionwrap-{what}', note, lines('P', 5), picture=bool(w),
         header=tabbed(1, first) + tabbed(2) + tabbed(3),
         expect='each tab\'s text x per line: from the margin, under the picture or skipped')

H9 = ''.join(para(t(f'H{k} ' + LONG[:150]), SINGLE) for k in range(1, 5))
F9 = ''.join(para(t(f'F{k} ' + LONG[:150]), SINGLE) for k in range(1, 4))
for n, what, note, where, v_from, y in (
        (323, 'p9-header-page', 'P9: a square shape 100 x 50 at page 260, 40 over four header paragraphs', 'header', 'page', 40.0),
        (324, 'p9-header-para', 'P9: as fz323, from its paragraph (4.6 below it)', 'header', 'paragraph', 4.6),
        (325, 'p9-footer-page', 'P9: a square shape 100 x 35 at page 260, 765 over three footer paragraphs', 'footer', 'page', 765.0),
        (326, 'p9-footer-para', 'P9: as fz325, from the first footer paragraph (y 10)', 'footer', 'paragraph', 10.0)):
    h = 50.0 if where == 'header' else 35.0
    s = shape(n, x=260.0, y=y, w=100.0, h=h, v_from=v_from, rel=str(251659264 + n))
    region = (H9 if where == 'header' else F9)
    first, rest = region.split('</w:pPr>', 1)
    region = first + '</w:pPr>' + s + rest
    kw = dict(header=region) if where == 'header' else dict(footer=region)
    case(f'fz{n}-regionwrap-{what}', note, lines('P', 5), **kw,
         expect='the region\'s lines\' x and y: wrapped round the shape (both sides) or under it')

P10_PIC = dict(x=MARGIN + 150, w=COL - 300, h=40.0)
case('fz327-regionwrap-p10-centre-long', 'P10: fz140 centred: one long paragraph round the picture',
     lines('P', 5), picture=True,
     header=para(picture(327, **P10_PIC) + t('Header. ' + LONG + ' ' + LONG), CENTRE),
     expect='the words\' x per line: each segment centred on its own, or one centred line')
case('fz328-regionwrap-p10-centre-short', 'P10: four short centred header lines, the picture in the first',
     lines('P', 5), picture=True, header=header((1, picture(328, **P10_PIC))),
     expect='each short line: in a segment centred in it, or centred on the column')
case('fz329-regionwrap-p10-centre-mid', 'P10: one centred paragraph of 14 words round the picture',
     lines('P', 5), picture=True,
     header=para(picture(329, **P10_PIC) + t('Header words one two three four five six seven eight nine ten eleven twelve.'),
                 CENTRE),
     expect='where the words go: the left segment first, both, and each centred how')
case('fz330-regionwrap-p10-body', 'P10: fz327 in the body (control)',
     para(picture(330, **P10_PIC) + t('Body. ' + LONG + ' ' + LONG), CENTRE) + lines('P', 3), doc_picture=True,
     expect='as fz327, in the body')

# ==== the round celltable2 (2026-12-16, fop/CR-103 decision 4's trial for bench 689964b1d8): two floating tables in one
# table cell, side by side, as 689964b1d8's header: A (197.25 wide, a row of exactly 63 standing in for its logo,
# shaded BDD7EE) with w:tblpPr vertAnchor text and nothing else, then B (197.25 wide, two lines, shaded F8CBAD) with
# vertAnchor text, tblpXSpec right and tblpYSpec center; then an empty paragraph.  Word sets B beside A, centred on it,
# where docx4j stacks B below A.  What is B centred on, and what do top, bottom and no tblpYSpec do; B alone; text
# after; B taller; the body.  An outer table of one column, 451.3 wide (its cell's text 440.5 from x 77.4), with
# 'Before the table.' above.
CASES9 = []
INTO[0] = CASES9


def pair_table(texts, fill, rows_h=None, **spec):
    """689964b1d8's form: a floating table 197.25 wide with w:tblpPr vertAnchor text and `spec` (tblpXSpec, tblpYSpec)"""
    return ftable(texts, 197.25, fill=fill, row_h=rows_h, leftFromText=None, rightFromText=None, horzAnchor=None, **spec)


A_TABLE = pair_table(['A logo stand-in.'], BLUE, rows_h=63.0)
B_LINES = ['Newsletter', '29th August 2025']


def b_table(ys='center', lines=None):
    spec = dict(tblpXSpec='right')
    if ys:
        spec['tblpYSpec'] = ys
    return pair_table(lines or B_LINES, ORANGE, **spec)


def outer(cell_xml):
    """'Before the table.', a one-column table 451.3 wide holding `cell_xml`, 'After the table.', five lines"""
    return (para(t('Before the table.'), SINGLE) + '<w:tbl><w:tblPr><w:tblW w:w="9026" w:type="dxa"/>' + borders()
            + '<w:tblLayout w:type="fixed"/></w:tblPr><w:tblGrid><w:gridCol w:w="9026"/></w:tblGrid><w:tr><w:tc>'
            '<w:tcPr><w:tcW w:w="9026" w:type="dxa"/></w:tcPr>' + cell_xml + '</w:tc></w:tr></w:tbl>'
            + para(t('After the table.'), SINGLE) + lines('P', 5))


EMPTY = para('', SINGLE)
PAIR_EXPECT = 'A\'s fill (BDD7EE) and B\'s (F8CBAD): x and y; the row\'s foot (the outer borders); the lines after'
for n, what, note, body in (
        (331, 'center', 'A, then B right and centre (689964b1d8\'s form), an empty paragraph', outer(A_TABLE + b_table() + EMPTY)),
        (332, 'top', 'as fz331, B\'s tblpYSpec top', outer(A_TABLE + b_table('top') + EMPTY)),
        (333, 'bottom', 'as fz331, B\'s tblpYSpec bottom', outer(A_TABLE + b_table('bottom') + EMPTY)),
        (334, 'noyspec', 'as fz331, B with no tblpYSpec', outer(A_TABLE + b_table(None) + EMPTY)),
        (335, 'b-alone', 'B alone in the cell (right, centre), an empty paragraph', outer(b_table() + EMPTY)),
        (336, 'text-after', 'as fz331, three one-line paragraphs after B', outer(A_TABLE + b_table()
            + para(t('Cell line 1.'), SINGLE) + para(t('Cell line 2.'), SINGLE) + para(t('Cell line 3.'), SINGLE))),
        (337, 'tall-b', 'as fz331, B of six lines (taller than A)', outer(A_TABLE + b_table(lines=[f'B line {k}' for k in range(1, 7)])
            + EMPTY)),
        (338, 'body', 'as fz331 in the body, not in a cell', para(t('Before the pair.'), SINGLE) + A_TABLE + b_table() + EMPTY
            + para(t('After the pair.'), SINGLE) + lines('P', 5)),
        (339, 'b-first', 'B (right, centre) then A, an empty paragraph', outer(b_table() + A_TABLE + EMPTY))):
    case(f'fz{n}-celltable2-{what}', f'celltable2: {note}', body, expect=PAIR_EXPECT)

# ==== the round wordtop1 (2026-12-16, fop/CR-104 section 8.1, Jason's order in the fork's session): where Word takes a
# line spaced by an auto multiple to start, against a wrapped drawing's foot: its box's top (the fix's reading, the
# multiple's extra below the text) or higher.  Lines at 1.15, 1.5 and 2 (Aptos 12, single 14.648); the tested line's top
# d below the foot (0.5, 1, 2, 3; -0.5 the control, which must be narrowed).  A: a right picture 150 wide, square, from
# 20 above its paragraph (d94268aa8a's form, a float's foot in docx4j); B: a right shape 150 wide, square, at the top of
# the one-line paragraph before (a band's foot).  Read: each line full width or narrowed, and its baseline.
CASES10 = []
INTO[0] = CASES10
RIGHT_X = MARGIN + COL - 150.0                       # 373.3: the drawing's right edge on the column's


def spaced_line(m):
    return f'<w:spacing w:before="0" w:after="0" w:line="{round(240 * m)}" w:lineRule="auto"/>'


def long_text(n):
    return t(f'T{n} ' + ' '.join([LONG] * 2))


n = 340
for what, kind in (('a', 'picture'), ('b', 'shape')):
    for m in (1.15, 1.5, 2.0):
        pitch = 12 * 1.220703125 * m
        for d in (-0.5, 0.5, 1.0, 2.0, 3.0):
            sp = spaced_line(m)
            if kind == 'picture':
                # its top 20 above the test paragraph, its foot d above that paragraph's third line's top
                h = 20.0 + 2 * pitch - d
                body = (para(t('Before the picture\'s paragraph.'), sp)
                        + para(picture(n, x=RIGHT_X, y=-20.0, w=150.0, h=h) + long_text(n), sp) + lines('P', 3))
                note = f'{what}: picture from 20 above, line 3 at {m:g}, its top {d:g} below the foot'
                doc_pic = True
            else:
                # at the top of the one-line paragraph before, its foot d above the test paragraph's third line's top
                h = 3 * pitch - d
                body = (para(shape(n, x=RIGHT_X, y=0.0, w=150.0, h=h, rel=str(251659264 + n)) + t('The shape\'s paragraph.'), sp)
                        + para(long_text(n), sp) + lines('P', 3))
                note = f'{what}: shape in the line before, line 3 at {m:g}, its top {d:g} below the foot'
                doc_pic = False
            dtag = ('m' if d < 0 else '') + str(int(round(abs(d) * 10)))     # tenths: 0.5 as 5, -0.5 as m5
            case(f'fz{n}-wordtop1-{what}-m{round(m * 100)}-d{dtag}', note, body, doc_picture=doc_pic,
                 expect=f'the test paragraph\'s line 3: full width or narrowed (to 364.3), its baseline; foot {h:.2f} '
                        'from the drawing\'s top')
            n += 1

# ==== the round wordtop2 (2026-12-16, fop/CR-104 section 8.1's float's foot): wordtop1's set B with the shape wrapped on
# one side (wrapText left, text on its left), which docx4j writes as an fo:float, where both sides is an anchored band;
# wordtop1's set A, a picture from 20 above its paragraph, was placed by Word 40 above it, its foot clear of the window.
CASES11 = []
INTO[0] = CASES11
n = 370
for m in (1.15, 1.5, 2.0):
    pitch = 12 * 1.220703125 * m
    for d in (-0.5, 0.5, 1.0, 2.0, 3.0):
        sp = spaced_line(m)
        h = 3 * pitch - d
        body = (para(shape(n, x=RIGHT_X, y=0.0, w=150.0, h=h, side='left', rel=str(251659264 + n)) + t('The shape\'s paragraph.'), sp)
                + para(long_text(n), sp) + lines('P', 3))
        dtag = ('m' if d < 0 else '') + str(int(round(abs(d) * 10)))
        case(f'fz{n}-wordtop2-c-m{round(m * 100)}-d{dtag}', f'c: one-sided shape in the line before, line 3 at {m:g}, top {d:g} below',
             body, expect=f'the test paragraph\'s line 3: full width or narrowed (to 364.3), its baseline; foot {h:.2f} below '
                          'the shape\'s paragraph\'s top')
        n += 1

SETS ={SET: CASES, 'floats1': CASES1, 'phase1': CASES2, 'phase1b': CASES3, 'sizes1': CASES4, 'footslack1': CASES5,
       'footslack2': CASES6, 'celltable1': CASES7, 'regionwrap1': CASES8, 'celltable2': CASES9, 'wordtop1': CASES10,
       'wordtop2': CASES11}


def write(f, name, note, body_xml, kw):
    """The probe's docx: package()'s, or its own writer's"""
    if callable(body_xml):
        body_xml(f, name.split('-')[0], note)
    else:
        package(f, name.split('-')[0], note, body_xml, **kw)


def flat(out, which=SET):
    os.makedirs(out, exist_ok=True)
    for name, note, body_xml, kw in SETS[which]:
        write(os.path.join(out, name + '.docx'), name, note, body_xml, kw)
    print(len(SETS[which]), 'files in', out)


def build(staging, SET=SET):
    if os.path.exists(os.path.join(staging, SET)):
        sys.exit(f'{SET} already staged in {staging}: a staged set is never changed (stage a new round instead)')
    sums, order, manifest = [], [], ['set\tfile\tnote\n']
    for name, note, body_xml, kw in SETS[SET]:
        d = os.path.join(staging, SET, name)
        os.makedirs(d, exist_ok=True)
        f = os.path.join(d, name + '.docx')
        write(f, name, note, body_xml, kw)
        j = os.path.join(d, 'job.json')
        with open(j, 'w', newline='') as out:
            json.dump({'verb': 'save', 'input': name + '.docx', 'timeoutSeconds': 300, 'formats': ['docx', 'pdf']}, out)
        for x in (j, f):
            sums.append(f'{hashlib.sha256(open(x, "rb").read()).hexdigest()}  {SET}/{name}/{os.path.basename(x)}\n')
        order.append(name + '\n')
        manifest.append(f'{SET}\t{name}\t{note}' + (f' | expect: {EXPECT[name]}' if name in EXPECT else '') + '\n')
    open(os.path.join(staging, SET + '.sha256'), 'w', newline='').writelines(sums)
    open(os.path.join(staging, SET + '.order.txt'), 'w', newline='').writelines(order)
    open(os.path.join(HERE, SET + '.tsv'), 'w', newline='').writelines(manifest)
    print(SET, len(order), 'files')


# ---- reading Word's PDFs
def pdf_lines(pdf):
    """Per page, every text line as (baseline, [(x0, x1, text) for each segment]); a gap of 8 pt parts segments"""
    st = subprocess.run(['mutool', 'draw', '-q', '-F', 'stext', '-o', '-', pdf], capture_output=True, text=True).stdout
    pages = []
    for page in re.split(r'<page ', st)[1:]:
        rows = {}
        for tag in re.findall(r'<char ([^>]*)>', page):
            c = dict(re.findall(r'(\w+)="([^"]*)"', tag))
            if 'quad' not in c or not c.get('c', '').strip():
                continue
            q = [float(v) for v in c['quad'].split()]
            rows.setdefault(round(float(c['y']), 1), []).append((min(q[0::2]), max(q[0::2]), c['c']))
        out = []
        for y in sorted(rows):
            segs = []
            for x0, x1, ch in sorted(rows[y]):
                if segs and x0 - segs[-1][1] < 8:
                    segs[-1] = (segs[-1][0], max(x1, segs[-1][1]), segs[-1][2] + (' ' if x0 - segs[-1][1] > 1.5 else '') + ch)
                else:
                    segs.append((x0, x1, ch))
            out.append((y, segs))
        pages.append(out)
    return pages


def pdf_marks(pdf):
    """Per page: fills that are not white as (colour, x0, y0, x1, y1), pictures, and the box of each colour's strokes"""
    tr = subprocess.run(['mutool', 'draw', '-q', '-F', 'trace', '-o', '-', pdf], capture_output=True, text=True).stdout
    pages = []
    for page in re.split(r'<page ', tr)[1:]:
        fills, strokes, hlines = [], {}, []
        for kind, attrs, inner in re.findall(r'<(fill_path|stroke_path)([^>]*)>(.*?)</\1>', page, re.S):
            a = dict(re.findall(r'(\w+)="([^"]*)"', attrs))
            m = [float(v) for v in a.get('transform', '1 0 0 1 0 0').split()]
            pts = []
            for tag in re.findall(r'<(?:moveto|lineto|curveto) ([^>]*)/>', inner):
                d = dict(re.findall(r'(\w+)="([^"]*)"', tag))
                for sx, sy in (('x', 'y'), ('x1', 'y1'), ('x2', 'y2'), ('x3', 'y3')):
                    if sx in d:
                        x, y = float(d[sx]), float(d[sy])
                        pts.append((m[0] * x + m[2] * y + m[4], m[1] * x + m[3] * y + m[5]))
            if not pts:
                continue
            b = (min(p[0] for p in pts), min(p[1] for p in pts), max(p[0] for p in pts), max(p[1] for p in pts))
            colour = a.get('color', '')
            if kind == 'fill_path':
                if colour not in ('1', '1 1 1'):
                    fills.append((colour,) + b)
            else:
                o = strokes.get(colour)
                strokes[colour] = b if not o else (min(o[0], b[0]), min(o[1], b[1]), max(o[2], b[2]), max(o[3], b[3]))
                if b[3] - b[1] < 0.6 and b[2] - b[0] > 5:
                    hlines.append((round(b[1], 1), round(b[0], 1), round(b[2], 1), colour))
        images = []
        for attrs in re.findall(r'<fill_image([^>]*)>', page):
            a = dict(re.findall(r'(\w+)="([^"]*)"', attrs))
            m = [float(v) for v in a.get('transform', '1 0 0 1 0 0').split()]
            xs = [m[4], m[4] + m[0], m[4] + m[2], m[4] + m[0] + m[2]]
            ys = [m[5], m[5] + m[1], m[5] + m[3], m[5] + m[1] + m[3]]
            images.append((min(xs), min(ys), max(xs), max(ys)))
        pages.append((fills, images, strokes, sorted(set(hlines))))
    return pages


def raster(pdf, page, box, show=True):
    """The colours of a page's pixels in a box (x0 y0 x1 y1, pt) at 144 dpi, as shares: dark (a glyph or a rule),
    grey (the picture), yellow (shading), white, red, blue, other"""
    raw = subprocess.run(['pdftoppm', '-r', '144', '-f', str(page), '-l', str(page), pdf], capture_output=True).stdout
    m = re.match(rb'P6\s+(\d+)\s+(\d+)\s+255\s', raw)
    w, h, data = int(m.group(1)), int(m.group(2)), raw[m.end():]
    seen = {}
    for py in range(round(box[1] * 2), round(box[3] * 2)):
        for px in range(round(box[0] * 2), round(box[2] * 2)):
            r, g, b = data[3 * (py * w + px):3 * (py * w + px) + 3]
            k = ('dark' if max(r, g, b) < 70 else 'white' if min(r, g, b) > 240 else
                 'grey' if abs(r - 128) < 25 and abs(g - 128) < 25 and abs(b - 128) < 25 else
                 'yellow' if r > 200 and g > 200 and b < 90 else 'red' if r > 200 and g < 90 and b < 90 else
                 'blue' if b > 200 and r < 90 and g < 90 else 'other')
            seen[k] = seen.get(k, 0) + 1
    n = sum(seen.values())
    out = {k: round(100 * v / n, 1) for k, v in sorted(seen.items(), key=lambda kv: -kv[1])}
    if show:
        print(os.path.basename(pdf), 'page', page, box, out)
    return out


def read(pdf_dir, names):
    for f in sorted(x for x in os.listdir(pdf_dir) if x.endswith('.pdf') and not x.startswith('._')):
        if names and not any(f.startswith(n) for n in names):
            continue
        pdf = os.path.join(pdf_dir, f)
        text, marks = pdf_lines(pdf), pdf_marks(pdf)
        print(f'== {f}: {len(text)} pages')
        for p, rows in enumerate(text, 1):
            fills, images, strokes, hlines = marks[p - 1] if p <= len(marks) else ([], [], {}, [])
            print(f'  page {p}')
            merged = {}
            for colour, x0, y0, x1, y1 in fills:
                o = merged.get(colour)
                merged[colour] = (x0, y0, x1, y1, 1) if not o else (
                    min(o[0], x0), min(o[1], y0), max(o[2], x1), max(o[3], y1), o[4] + 1)
            for colour, (x0, y0, x1, y1, k) in merged.items():
                print(f'     fill {colour:<18} x {x0:7.2f} .. {x1:7.2f}  y {y0:7.2f} .. {y1:7.2f}  ({k})')
            for x0, y0, x1, y1 in images:
                print(f'     picture               x {x0:7.2f} .. {x1:7.2f}  y {y0:7.2f} .. {y1:7.2f}')
            for colour, (x0, y0, x1, y1) in strokes.items():
                print(f'     strokes {colour:<15} x {x0:7.2f} .. {x1:7.2f}  y {y0:7.2f} .. {y1:7.2f}')
            if hlines:
                print('     rules at y ' + ' '.join(f'{y}' for y in sorted(set(h[0] for h in hlines))))
            for y, segs in rows:
                print(f'     {y:7.2f}  ' + '  |  '.join(f'x {x0:6.2f} .. {x1:6.2f} {s[:22]!r}' for x0, x1, s in segs))


if __name__ == '__main__':
    if sys.argv[1] == '--read':
        read(sys.argv[2], sys.argv[3:])
    elif sys.argv[1] == '--flat':
        flat(*sys.argv[2:4])
    elif sys.argv[1] == '--raster':
        raster(sys.argv[2], int(sys.argv[3]), [float(v) for v in sys.argv[4:8]])
    else:
        build(*sys.argv[1:3])
