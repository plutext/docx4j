# CR-090 notes: the layouts not laid out with no cache, at 705e00cb4

Generated 2026-11-26 from CR-082's regression gate at its thirteenth step (23 sets, the engine as at fab18926d and
705e00cb4; `layout_table.py` and a ranking over the gate's `gallery.tsv`). 78 of the gallery's 176 layouts aren't on
`allowed-layouts.txt`. Ordered by the load survey's cacheless sample first (what real documents use), then by the
gallery's worst instance. **Gallery worst** is the largest box distance, in pt, of any gallery instance (PowerPoint's
caches, which are Word's: CR-082 phase 8 U19); **missing** marks a cached shape the engine draws none of. The other
columns are `layout_table.py`'s (an instance passes with every box and every text size within 1 pt).

| Layout | uniqueId | Category | Gallery worst (pt) | Missing shapes | Gallery pass | Word's rounds | Round misses | Survey cacheless | In sample |
|---|---|---|---|---|---|---|---|---|---|
| Basic Radial | radial1 | relationship | 1.6 |  | 0/1 (0 exact) | 11/48 (0 exact) | gallery 1, mv 4, rad 22, st3 11 | 4/9 (0 exact) | 9 |
| Vertical Chevron List | chevron2 | process | 81.0 |  | 0/1 (0 exact) | - | gallery 1 | 0/4 (0 exact) | 4 |
| Labeled Hierarchy | hierarchy6 | hierarchy | 0.0 |  | 1/1 (0 exact) | 14/18 (0 exact) | lab 4 | 2/3 (0 exact) | 3 |
| Diverging Radial | radial5 | relationship | 15.9 |  | 0/1 (0 exact) | - | gallery 1 | 0/3 (0 exact) | 3 |
| Multidirectional Cycle | cycle7 | cycle | 70.2 |  | 0/1 (0 exact) | 0/4 (0 exact) | gallery 1, cyc 4 | 0/3 (0 exact) | 3 |
| Alternating Flow | hProcess4 | process | 15.6 |  | 0/1 (0 exact) | 0/3 (0 exact) | gallery 1, cyc 3 | 0/2 (0 exact) | 2 |
| Counterbalance Arrows | arrow3 | relationship | 56.0 |  | 0/1 (0 exact) | - | gallery 1 | 0/2 (0 exact) | 2 |
| Converging Radial | radial4 | relationship | 125.8 |  | 0/1 (0 exact) | - | gallery 1 | 0/2 (0 exact) | 2 |
| Table Hierarchy | hierarchy4 | hierarchy | 348.2 |  | 0/3 (0 exact) | - | gallery 3 | 0/2 (0 exact) | 2 |
| Repeating Bending Process | bProcess3 | process | 0.0 | yes | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Continuous Cycle | cycle3 | cycle | 0.0 |  | 3/3 (0 exact) | 5/7 (0 exact) | cyc 2 | 1/2 (0 exact) | 1 |
| Block Cycle | cycle5 | cycle | 0.1 |  | 1/1 (0 exact) | 7/8 (0 exact) | cyc 1 | 1/1 (0 exact) | 1 |
| Basic Chevron Process | chevron1 | process | 2.9 |  | 2/3 (1 exact) | - | gallery 1 | 1/1 (1 exact) | 1 |
| Circular Bending Process | bProcess2 | process | 13.5 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Diverging Arrows | arrow1 | relationship | 15.8 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Continuous Block Process | hProcess9 | process | 22.0 |  | 0/3 (0 exact) | - | gallery 3 | 0/1 (0 exact) | 1 |
| Pyramid List | pyramid2 | pyramid | 28.0 |  | 0/3 (0 exact) | - | gallery 3 | 0/1 (0 exact) | 1 |
| Name and Title Organization Chart | NameandTitleOrganizationalChart | hierarchy | 30.0 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Detailed Process | hProcess7 | process | 123.6 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Stacked Venn | venn2 | relationship | 200.0 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Step Down Process | StepDownProcess | process | 213.2 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Continuous Arrow Process | hProcess3 | process | 482.1 |  | 0/1 (0 exact) | - | gallery 1 | 0/1 (0 exact) | 1 |
| Horizontal Labeled Hierarchy | hierarchy5 | hierarchy | 0.0 |  | 1/1 (1 exact) | 7/8 (6 exact) | lab 1 | - | - |
| Picture Frame | Picture Frame | picture | 1.2 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Snapshot Picture List | SnapshotPictureList | picture | 1.9 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Bending Picture Caption | BendingPictureCaption | picture | 2.9 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Circle Picture Hierarchy | CirclePictureHierarchy | hierarchy | 3.6 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Picture Accent List | hList2 | list | 4.0 |  | 0/3 (0 exact) | - | gallery 3 | - | - |
| Nested Target | target2 | relationship | 4.7 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Equation | equation1 | relationship | 5.1 |  | 0/3 (0 exact) | - | gallery 3 | - | - |
| Vertical Bracket List | BracketList | list | 5.2 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Vertical Curved List | VerticalCurvedList | list | 5.5 | yes | 0/1 (0 exact) | - | gallery 1 | - | - |
| Alternating Hexagons | AlternatingHexagons | list | 5.9 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Bullet Timeline Inverted | BulletTimelineInverted | process | 8.0 |  | 0/1 (0 exact) | 0/5 (0 exact) | gallery 1, fit8 5 | - | - |
| Titled Picture Blocks | TitledPictureBlocks | picture | 9.3 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Title Picture Lineup | TitlePictureLineup | picture | 9.4 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Picture Strips | PictureStrips | list | 11.4 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Lined List | LinedList | hierarchy | 12.2 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Target List | target3 | relationship | 13.0 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Pie Process | PieProcess | list | 13.7 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Picture Grid | PictureGrid | picture | 14.9 |  | 0/3 (0 exact) | - | gallery 3 | - | - |
| Converging Arrows | arrow5 | relationship | 15.8 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Alternating Picture Blocks | AlternatingPictureBlocks | picture | 18.8 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Bending Picture Blocks | BendingPictureBlocks | picture | 21.3 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Radial Venn | radial3 | relationship | 23.4 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Meet The Team | MeetTheTeam | meettheteam | 32.3 |  | 2/3 (2 exact) | - | gallery 1 | - | - |
| Titled Picture Accent List | PictureAccentList | picture | 33.1 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Gear | gear1 | relationship | 35.2 |  | 1/2 (1 exact) | 3/6 (3 exact) | gallery 1, cyc 3 | - | - |
| Sub-Step Process | SubStepProcess | process | 40.4 | yes | 0/1 (0 exact) | - | gallery 1 | - | - |
| Horizontal Action List | HorizontalActionList | textcard | 59.0 | yes | 0/1 (0 exact) | - | gallery 1 | - | - |
| Vertical Circle List | VerticalCircleList | list | 61.8 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Numbered Title List | NumberedTitleList | textcard | 62.1 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Random to Result Process | RandomtoResultProcess | process | 67.8 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Increasing Circle Process | IncreasingCircleProcess | list | 71.3 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Numbered Card List | NumberedTitleCardList | textcard | 76.6 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Half Circle Organization Chart | HalfCircleOrganizationChart | hierarchy | 78.7 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Text Card Short Line | TextCardShortLine | textcard | 81.9 |  | 2/3 (2 exact) | - | gallery 1 | - | - |
| Circle Process | CircleProcess | process | 87.8 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Circle Accent Timeline | CircleAccentTimeline | process | 103.3 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Vertical Picture Accent List | vList3 | list | 106.7 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Chevron List | lProcess3 | process | 108.0 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Vertical Accent List | VerticalAccentList | list | 132.6 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Circular Picture Callout | CircularPictureCallout | picture | 133.3 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Picture Lineup | PictureLineup | picture | 133.3 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Stacked List | hList9 | list | 137.7 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Descending Process | DescendingProcess | process | 159.2 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Square Accent List | SquareAccentList | list | 165.5 |  | 0/3 (0 exact) | - | gallery 3 | - | - |
| Accented Picture | AccentedPicture | picture | 171.7 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Radial Cluster | RadialCluster | relationship | 187.7 | yes | 0/1 (0 exact) | - | gallery 1 | - | - |
| Numbered Linear Arrow Process | NumberedLinearArrowProcess | process | 216.5 | yes | 0/1 (0 exact) | - | gallery 1 | - | - |
| Picture Accent Blocks | PictureAccentBlocks | picture | 219.6 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Step Up Process | StepUpProcess | process | 260.6 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Spiral Picture | SpiralPicture | picture | 260.8 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Balance | balance1 | relationship | 320.0 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Accent Process | process3 | process | 323.9 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Varying Width List | VaryingWidthList | list | 425.2 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Arrow Ribbon | arrow6 | relationship | 435.5 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
| Architecture Layout | architecture | hierarchy | 436.6 |  | 0/1 (0 exact) | - | gallery 1 | - | - |
