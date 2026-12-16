package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The DOM-level rules in WordLayoutFixups, on hand-written FO.  Each test is of a renderer without the capabilities
 *  docx4j-fo-renderer 2.12-docx4j.2 added unless it switches one on (as the fop/CR-050 tests do the anchored bands). */
public class WordLayoutFixupsTest {

	@Before
	public void withoutTheNewCapabilities() {
		CapabilitySwitches.noneOfThem();
	}

	@After
	public void reset() {
		CapabilitySwitches.reset();
	}

	private static final String NS = "xmlns:fo=\"http://www.w3.org/1999/XSL/Format\"";

	private static String flow(String blocks) {
		return "<fo:root " + NS + "><fo:page-sequence><fo:flow flow-name=\"xsl-region-body\">" + blocks
				+ "</fo:flow></fo:page-sequence></fo:root>";
	}

	/**
	 * An FO that is not well-formed fails with its own error (17.3.6): it was returned unchanged,
	 * and FOP then failed on its first hint attribute ("docx4j-baseline"), which hid the cause.
	 */
	@Test
	public void foThatIsNotXmlFailsWithTheParseError() {
		try {
			WordLayoutFixups.apply(flow("<fo:block docx4j-baseline=\"10pt\">a&#0;b</fo:block>"), 15);
			org.junit.Assert.fail("expected IllegalArgumentException");
		} catch (IllegalArgumentException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().startsWith("The FO document is not well-formed XML"));
		}
	}

	/**
	 * Every formatting object whose content is {@code (%block;)+} is given an empty block where nothing is left in it:
	 * FOP fails the whole export otherwise.  CR-089 round 2, classes K and L (17.3.8): a text box's or a rotated cell's
	 * {@code fo:block-container}, a list item's body.
	 */
	@Test
	public void anEmptyBlockOnlyContainerIsGivenABlock() {
		String out = WordLayoutFixups.apply(flow("<fo:block>before</fo:block>"
				+ "<fo:block-container absolute-position=\"absolute\" top=\"10pt\" left=\"10pt\" width=\"50pt\" height=\"20pt\"/>"
				+ "<fo:list-block><fo:list-item><fo:list-item-label end-indent=\"label-end()\"><fo:block>11.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body start-indent=\"body-start()\"/></fo:list-item></fo:list-block>"
				+ "<fo:block>after</fo:block>"), 15);
		assertFalse(out, out.contains("<fo:block-container absolute-position=\"absolute\" top=\"10pt\" left=\"10pt\" width=\"50pt\" height=\"20pt\"/>"));
		assertTrue(out, out.matches("(?s).*<fo:block-container[^>]*absolute-position[^>]*><fo:block/></fo:block-container>.*"));
		assertTrue(out, out.matches("(?s).*<fo:list-item-body[^>]*><fo:block/></fo:list-item-body>.*"));
	}

	@Test
	public void pageBreakParagraphMergedIntoNextBlock_mode15() {
		String in = flow("<fo:block space-before=\"0pt\">one</fo:block>"
				+ "<fo:block break-before=\"page\" white-space-treatment=\"preserve\"> </fo:block>"
				+ "<fo:block space-before=\"36pt\">two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse("empty page-break block still present", out.contains("preserve"));
		assertTrue("break not moved to the next block", out.contains("break-before=\"page\""));
		assertTrue(out.contains(">two<"));
		assertFalse("mode 15 must not keep the space-before after a hard break", out.contains("space-before.conditionality=\"retain\" space-before=\"36pt\"")
				|| out.replace(" ", "").contains("space-before=\"36pt\"space-before.conditionality=\"retain\""));
	}

	/**
	 * Consecutive page breaks each cost a page, so a break paragraph followed by another
	 * empty one keeps its own (page-empty: Word 13 pages, docx4j had 11).
	 */
	@Test
	public void consecutiveBreakParagraphsEachKeepAPage() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\"/>"
				+ "<fo:block break-before=\"page\"/>"
				+ "<fo:block>two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("two page boundaries", 2, count(out, "break-before=\"page\""));
	}

	/**
	 * But a w:pageBreakBefore paragraph after a page break is already at the top of a
	 * page and Word adds none for it: only an <em>empty</em> break block counts as a
	 * second break.
	 */
	@Test
	public void pageBreakBeforeParagraphAfterABreakCostsNoPage() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\"/>"
				+ "<fo:block break-before=\"page\">a heading whose style breaks before</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
	}

	private static String listBlock(String breakBefore, String text) {
		return "<fo:list-block" + breakBefore + "><fo:list-item>"
				+ "<fo:list-item-label end-indent=\"label-end()\"><fo:block>2.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body start-indent=\"body-start()\"><fo:block>" + text + "</fo:block></fo:list-item-body>"
				+ "</fo:list-item></fo:list-block>";
	}

	/** The same for a numbered heading, which is an fo:list-block: corpus document 13347 had
	 *  a break-only paragraph and then "2. processen" in a style breaking before, and an empty
	 *  page between, which Word does not have.  @since 17.3.1 */
	@Test
	public void pageBreakBeforeListBlockAfterABreakCostsNoPage() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\" white-space-treatment=\"preserve\"> </fo:block>"
				+ listBlock(" break-before=\"page\"", "a numbered heading whose style breaks before"));
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
		assertFalse("the empty break block is gone", out.contains("white-space-treatment=\"preserve\"> </fo:block>"));
	}

	/** And a numbered paragraph which does not break takes the break, with no empty line
	 *  above it: the mark Word moves past the break takes no line there.  @since 17.3.1 */
	@Test
	public void aListBlockAfterABreakTakesIt() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\"/>"
				+ listBlock("", "a numbered paragraph"));
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
		int brk = out.indexOf("break-before=\"page\"");
		assertTrue("on the list-block", out.lastIndexOf("<fo:list-block", brk) > out.lastIndexOf("<fo:block>one", brk));
	}

	/** In compatibility mode 11 the mark keeps its line above a numbered paragraph (corpus
	 *  document 11657), so the empty block stays and keeps the break.  @since 17.3.1 */
	@Test
	public void aListBlockAfterABreakInMode11LeavesTheMarksLine() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\"/>"
				+ listBlock("", "a numbered paragraph"));
		String out = WordLayoutFixups.apply(in, 11);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
		int brk = out.indexOf("break-before=\"page\"");
		assertTrue("on the empty block, before the list-block", brk < out.indexOf("<fo:list-block"));
	}

	/** A paragraph after a break-only paragraph takes the break where the mark takes no line
	 *  (mode 15, the flag unstated).  @since 17.3.1 */
	@Test
	public void aBlockAfterABreakTakesIt() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\" space-after=\"9pt\" white-space-treatment=\"preserve\"> </fo:block>"
				+ "<fo:block>Table des mati\u00e8res</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
		assertFalse("the mark's block is gone", out.contains("space-after=\"9pt\""));
	}

	/** Where the mark takes a line at the top of the next page - mode 11 (corpus document
	 *  11657, its contents title 23pt down: the Normal mark's 14pt line and 9pt after) - the
	 *  empty block keeps the break and its line.  @since 17.3.1 */
	@Test
	public void aBlockAfterABreakInMode11LeavesTheMarksLine() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\" space-after=\"9pt\"/>"
				+ "<fo:block>Table des mati\u00e8res</fo:block>");
		String out = WordLayoutFixups.apply(in, 11);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
		int brk = out.indexOf("break-before=\"page\"");
		assertTrue("on the mark's block, before the title", brk < out.indexOf("Table des"));
		assertTrue("which has a line to give: " + out, out.contains("white-space-treatment=\"preserve\""));
	}

	/** ...and in any mode where the document states w:splitPgBreakAndParaMark (corpus
	 *  document 6693, mode 14).  @since 17.3.1 */
	@Test
	public void aBlockAfterABreakWhereTheFlagIsStatedLeavesTheMarksLine() throws Exception {
		org.docx4j.openpackaging.packages.WordprocessingMLPackage pkg
				= org.docx4j.openpackaging.packages.WordprocessingMLPackage.createPackage();
		org.docx4j.wml.CTSettings settings = pkg.getMainDocumentPart().getDocumentSettingsPart().getJaxbElement();
		if (settings.getCompat() == null) settings.setCompat(new org.docx4j.wml.CTCompat());
		settings.getCompat().setSplitPgBreakAndParaMark(new org.docx4j.wml.BooleanDefaultTrue());
		org.docx4j.model.CompatibilityOptions compat = org.docx4j.model.CompatibilityOptions.of(pkg);
		assertTrue("mode 15", compat.mode() == 15);
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\" space-after=\"9pt\" white-space-treatment=\"preserve\"> </fo:block>"
				+ "<fo:block>ANNEXE I</fo:block>");
		String out = WordLayoutFixups.apply(in, compat, null);
		int brk = out.indexOf("break-before=\"page\"");
		assertTrue("the break stays on the mark's block: " + out, brk >= 0 && brk < out.indexOf("ANNEXE"));
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
	}

	/** Where a one-column stretch (a span="all" wrapper) meets the columns after it, the
	 *  space-after of its last paragraph and the space-before of the first block after it are
	 *  kept, as Word keeps them: FOP discards space at a span boundary (E21; corpus document
	 *  177, every column-2 line 29.7pt high).  @since 17.3.1 */
	@Test
	public void spaceAtASpanBoundaryIsRetained() {
		String in = flow("<fo:block span=\"all\"><fo:block>Title</fo:block>"
				+ "<fo:block space-after=\"8pt\" white-space-treatment=\"preserve\"> </fo:block></fo:block>"
				+ "<fo:block space-before=\"4.3pt\">In columns</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("the wrapper's last space-after: " + out, out.contains("space-after=\"8pt\" space-after.conditionality=\"retain\"")
				|| out.contains("space-after.conditionality=\"retain\" space-after=\"8pt\""));
		// the before (4.3pt) is the smaller of the two: Word spaces the pair by the larger, so it goes
		// (2026-10-29, the Enterprise licence: 12pt after and 12pt before gave Word 12, us 24)
		assertTrue("the next block's space-before, the smaller, dropped: " + out, out.contains("space-before=\"0pt\""));
		assertFalse(out, out.contains("space-before.conditionality=\"retain\""));
		// the larger before keeps its excess over the after
		String in2 = flow("<fo:block span=\"all\"><fo:block>Title</fo:block>"
				+ "<fo:block space-after=\"8pt\" white-space-treatment=\"preserve\"> </fo:block></fo:block>"
				+ "<fo:block space-before=\"12pt\">In columns</fo:block>");
		String out2 = WordLayoutFixups.apply(in2, 15);
		assertTrue("the excess retained: " + out2, out2.contains("space-before=\"4pt\"") && out2.contains("space-before.conditionality=\"retain\""));
		// an empty break paragraph Word does not draw still spaces the pair (the span-boundary probe, 2026-10-30):
		// 12 after, the paragraph's 0/0, 12 before: 12 + 12 = 24, so 12 retained on the first block
		String in3 = flow("<fo:block span=\"all\" docx4j-span-mark-before=\"0pt\" docx4j-span-mark-after=\"0pt\"><fo:block>Title</fo:block>"
				+ "<fo:block space-after=\"12pt\">END</fo:block></fo:block>"
				+ "<fo:block space-before=\"12pt\">In columns</fo:block>");
		String out3 = WordLayoutFixups.apply(in3, 15);
		assertTrue("0/0 mark: " + out3, out3.contains("space-before=\"12pt\" space-before.conditionality=\"retain\"") || out3.contains("space-before.conditionality=\"retain\" space-before=\"12pt\""));
		assertFalse("the hints are consumed: " + out3, out3.contains("docx4j-span-mark"));
		// the same with the paragraph's own 12/12: they overlap, 12 in all
		String in4 = in3.replace("docx4j-span-mark-before=\"0pt\" docx4j-span-mark-after=\"0pt\"", "docx4j-span-mark-before=\"12pt\" docx4j-span-mark-after=\"12pt\"");
		String out4 = WordLayoutFixups.apply(in4, 15);
		assertTrue("12/12 mark: " + out4, out4.contains("space-before=\"0pt\""));
	}

	/** ...but not where the wrapper ends in a paragraph whose runs paint nothing - an INDEX
	 *  field's code with the section break, to which Word gives neither a line nor its space
	 *  (corpus documents 13459, 8695).  @since 17.3.1 */
	@Test
	public void aFieldCodeParagraphEndingASpanKeepsNoSpace() {
		String in = flow("<fo:block span=\"all\"><fo:block>Index</fo:block>"
				+ "<fo:block space-after=\"10pt\" white-space-treatment=\"preserve\"><fo:inline> </fo:inline></fo:block></fo:block>"
				+ "<fo:block>#</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse("no retain on the field-code paragraph: " + out, out.contains("space-after.conditionality=\"retain\""));
	}

	private static String border(String edge, String w) {
		return " border-" + edge + "-style=\"solid\" border-" + edge + "-width=\"" + w + "\" border-" + edge + "-color=\"#000000\"";
	}

	private static String borderedTable(String tableAttrs, String row1Attrs, String cellTop, String row2Attrs, String cellBottom) {
		return "<fo:table border-collapse=\"collapse\" table-layout=\"fixed\" width=\"200pt\"" + tableAttrs + ">"
				+ "<fo:table-column column-width=\"200pt\"/><fo:table-body>"
				+ "<fo:table-row" + row1Attrs + "><fo:table-cell" + border("top", cellTop) + "><fo:block>row 1</fo:block></fo:table-cell></fo:table-row>"
				+ "<fo:table-row" + row2Attrs + "><fo:table-cell" + border("bottom", cellBottom) + "><fo:block>row 2</fo:block></fo:table-cell></fo:table-row>"
				+ "</fo:table-body></fo:table>";
	}

	/** Word stacks the whole of a table's outer top and bottom borders outside its rows, FOP's
	 *  collapsing model half: the table goes in a block padded by half of each, so it and its
	 *  border start that much lower (the table-outer-border-stack probe; corpus 9919).  The
	 *  table's page break moves to the block, ahead of the padding.  @since 17.3.1 */
	@Test
	public void aBorderedTableStandsInABlockPaddedByHalfItsOuterBorders() {
		String in = flow("<fo:block>before</fo:block>"
				+ borderedTable(border("top", "2.88pt") + border("bottom", "2.88pt") + " break-before=\"page\"", "", "2.88pt", "", "2.88pt")
				+ "<fo:block>after</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		int table = out.indexOf("<fo:table ");
		String block = out.substring(out.lastIndexOf("<fo:block ", table), table);
		assertTrue("a padded block around the table, with its break: " + out, block.endsWith(">")
				&& block.contains("padding-top=\"1.44pt\"") && block.contains("padding-bottom=\"1.44pt\"")
				&& block.contains("break-before=\"page\""));
		assertEquals("one break, on the block: " + out, 1, count(out, "break-before=\"page\""));
		assertTrue("the table closes the block: " + out, out.contains("</fo:table></fo:block><fo:block>after"));
	}

	/** The collapsed width is the widest of the table's border and its cells', at each edge.
	 *  @since 17.3.1 */
	@Test
	public void theOuterBorderIsTheWiderOfTableAndCell() {
		String out = WordLayoutFixups.apply(flow(borderedTable(border("top", "0.5pt") + border("bottom", "1pt"), "", "1.5pt", "", "0.5pt")), 15);
		assertTrue("top: the cell's 1.5pt; bottom: the table's 1pt: " + out,
				out.contains("padding-top=\"0.75pt\"") && out.contains("padding-bottom=\"0.5pt\""));
	}

	/** An exact row's height is the whole row, borders included, in Word, and FOP's pitch
	 *  already agrees: no padding at that edge; an at-least row is padded.  @since 17.3.1 */
	@Test
	public void anExactRowTakesNoPaddingAtItsEdge() {
		String out = WordLayoutFixups.apply(flow(borderedTable(border("top", "1pt") + border("bottom", "1pt"),
				" docx4j-row-exact=\"20pt\"", "1pt", "", "1pt")), 15);
		assertFalse("no top padding over an exact first row: " + out, out.contains("padding-top=\"0.5pt\""));
		assertTrue("the auto last row's: " + out, out.contains("padding-bottom=\"0.5pt\""));
		// a row at least a height is padded as an auto-height one is (table-outer-border-atleast)
		out = WordLayoutFixups.apply(flow(borderedTable(border("top", "1pt") + border("bottom", "1pt"),
				"", "1pt", " height=\"15pt\"", "1pt")), 15);
		assertTrue("the auto first row's: " + out, out.contains("padding-top=\"0.5pt\""));
		assertTrue("the at-least last row's: " + out, out.contains("padding-bottom=\"0.5pt\""));
	}

	/** A table in the separate model keeps its borders inside it, and one with no border
	 *  drawn at either edge is left where it is.  @since 17.3.1 */
	@Test
	public void separateAndBorderlessTablesAreLeftAlone() {
		String separate = flow(borderedTable(border("top", "1pt") + border("bottom", "1pt"), "", "1pt", "", "1pt")
				.replace("border-collapse=\"collapse\"", "border-collapse=\"separate\""));
		assertFalse(WordLayoutFixups.apply(separate, 15).contains("padding-top"));
		String none = flow(borderedTable("", "", "0pt", "", "0pt").replace("solid", "none"));
		assertFalse(WordLayoutFixups.apply(none, 15).contains("padding-"));
	}

	/** A break-only paragraph ending the document gives Word no further page from mode 12:
	 *  the mark after the break is the document's last line, on the page before it (the five
	 *  document-end-break probes in mode 15, and the pagebreak-paragraph probes' case F in
	 *  modes 12, 14 and 15).  The break goes, and the empty block with it.  @since 17.3.1 */
	@Test
	public void aBreakEndingTheDocumentCostsNoPage() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\" white-space-treatment=\"preserve\"> </fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("no page boundary", 0, count(out, "break-before=\"page\""));
		assertFalse("the empty break block is gone", out.contains("white-space-treatment=\"preserve\"> </fo:block>"));
		assertTrue(out.contains(">one<"));
	}

	/** Below mode 12 Word gives the mark moved past a break a line on the next page (corpus
	 *  document 11657), so a break ending the document keeps its page.  @since 17.3.1 */
	@Test
	public void aBreakEndingTheDocumentInMode11KeepsItsPage() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\" white-space-treatment=\"preserve\"> </fo:block>");
		String out = WordLayoutFixups.apply(in, 11);
		assertEquals("one page boundary", 1, count(out, "break-before=\"page\""));
	}

	/** A break paragraph which opens the flow keeps its page: the section break has
	 *  already started one, so the break makes another. */
	@Test
	public void breakParagraphOpeningAFlowKeepsItsPage() {
		String in = flow("<fo:block break-before=\"page\"/><fo:block>two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("two page boundaries", 2, count(out, "break-before=\"page\""));
	}

	/**
	 * A picture-only paragraph's line is the picture, plus (multiple - 1) x the
	 * paragraph font's natural pitch - not (multiple - 1) x the picture (&#xa7;2.4).
	 * Measured on picture-header-cell: an 11pt paragraph (pitch 13.428pt) at
	 * w:line=276 auto with a 24pt picture has a 26.0pt line, not 24.0 and not 27.6.
	 */
	@Test
	public void pictureLineTakesTheMultiplesOwnLeading() {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		String in = flow("<fo:block docx4j-pstyle=\"\" docx4j-linebox=\"13.428pt\""
				+ " docx4j-baseline=\"10.474pt\" docx4j-linerule=\"auto\" line-height=\"15.442pt\">"
				+ "<fo:external-graphic content-height=\"24pt\" content-width=\"60pt\" src=\"x.png\"/>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		// the line box is the picture (that is what says the line has no descent)
		assertTrue("line box is not the picture: " + out, out.contains("line-box=\"24pt\""));
		// and the line-height carries the picture plus 0.15 x 13.428 = 26.01pt
		assertTrue("the multiple's own leading was not added: " + out,
				out.contains("line-height=\"26.014pt\"") || out.contains("line-height=\"26.01pt\""));
	}

	/** A single-spaced picture-only paragraph gets no leading at all. */
	@Test
	public void singleSpacedPictureLineTakesNoLeading() {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		String in = flow("<fo:block docx4j-pstyle=\"\" docx4j-linebox=\"13.428pt\""
				+ " docx4j-baseline=\"10.474pt\" docx4j-linerule=\"auto\" line-height=\"13.428pt\">"
				+ "<fo:external-graphic content-height=\"24pt\" content-width=\"60pt\" src=\"x.png\"/>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue(out.contains("line-box=\"24pt\""));
		assertTrue("the line-height was raised: " + out, out.contains("line-height=\"13.428pt\""));
	}

	/**
	 * The paragraph a page break moves onto is first on its page and loses its
	 * space-before, in every compatibility mode.  Until 17.2.0 this asserted the
	 * opposite below mode 15, on the reading that w:suppressSpBfAfterPgBrk decided it;
	 * the four page-top-space-before goldens (CR-001 batch 43, M30) are identical across
	 * modes 12, 14 and 15 and with the flag stated, and Word drops the space in all of
	 * them - the heading's first line lands 2.16pt below an ordinary one, which is its
	 * border and the border's space, not 24pt of space-before.
	 */
	@Test
	public void pageBreakParagraphLosesSpaceBefore_everyMode() {
		String in = flow("<fo:block>one</fo:block>"
				+ "<fo:block break-before=\"page\"> </fo:block>"
				+ "<fo:block space-before=\"36pt\">two</fo:block>");
		for (int mode : new int[] { 12, 14, 15 }) {
			String out = WordLayoutFixups.apply(in, mode);
			assertTrue("mode " + mode + ": the break moved onto the next block: " + out,
					out.contains("break-before=\"page\"") && out.contains(">two<"));
			assertEquals("mode " + mode + ": nothing retains space-before after the break: "
					+ out, 0, count(out, "space-before.conditionality=\"retain\""));
		}
	}

	@Test
	public void firstBlockOfFlowRetainsSpaceBefore() {
		String in = flow("<fo:block space-before=\"36pt\">one</fo:block><fo:block space-before=\"36pt\">two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("only the first block", 1, count(out, "space-before.conditionality=\"retain\""));
		assertTrue(out.indexOf("retain") < out.indexOf(">one<"));
	}

	@Test
	public void firstBlockInsideBidiContainerIsFound() {
		String in = flow("<fo:block-container writing-mode=\"rl-tb\"><fo:block space-before=\"12pt\">x</fo:block></fo:block-container>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue(out.contains("space-before.conditionality=\"retain\""));
	}

	@Test
	public void tableCellEdges() {
		String cell = "<fo:table " + NS + "><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block space-before=\"12pt\" space-after=\"6pt\">a</fo:block>"
				+ "<fo:block space-before=\"12pt\" space-after=\"6pt\">b</fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>";
		String out15 = WordLayoutFixups.apply(flow(cell), 15);
		assertEquals(1, count(out15, "space-before.conditionality=\"retain\""));
		assertEquals(1, count(out15, "space-after.conditionality=\"retain\""));
		String out14 = WordLayoutFixups.apply(flow(cell), 14);
		assertEquals(1, count(out14, "space-before.conditionality=\"retain\""));
		// Word keeps a cell's last paragraph's space-after below mode 15 too: measured on
		// a mode-14 document whose cell paragraphs carry w:before=60 w:after=60, Word's
		// row pitch is 3 + 11.5 + 3 = 18.0pt where ours was 15.0.  @since 17.1.0
		assertEquals("bottom spacing in cells applies below mode 15 too", 1,
				count(out14, "space-after.conditionality=\"retain\""));
	}

		@Test
	public void contextualSpacingBetweenSameStyle() {
		String in = flow("<fo:block docx4j-pstyle=\"A\" docx4j-contextual=\"1\" space-before=\"12pt\" space-after=\"12pt\">one</fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\" docx4j-contextual=\"1\" space-before=\"12pt\" space-after=\"12pt\">two</fo:block>"
				+ "<fo:block docx4j-pstyle=\"B\" space-before=\"12pt\" space-after=\"12pt\">three</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse("hints must be stripped", out.contains("docx4j-pstyle"));
		int one = out.indexOf(">one<"), two = out.indexOf(">two<"), three = out.indexOf(">three<");
		String b1 = out.substring(out.lastIndexOf("<fo:block", one), one);
		String b2 = out.substring(out.lastIndexOf("<fo:block", two), two);
		String b3 = out.substring(out.lastIndexOf("<fo:block", three), three);
		assertTrue("one: after suppressed (two has the same style)", b1.contains("space-after=\"0pt\""));
		assertTrue("two: before suppressed", b2.contains("space-before=\"0pt\""));
		assertTrue("two: after kept (three differs)", b2.contains("space-after=\"12pt\""));
		assertTrue("three untouched", b3.contains("space-before=\"12pt\"") && b3.contains("space-after=\"12pt\""));
	}

		@Test
	public void contextualSpacingEitherSide() {
		String in = flow("<fo:block docx4j-pstyle=\"A\" docx4j-contextual=\"1\" space-after=\"12pt\">one</fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\" space-before=\"12pt\">two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		int two = out.indexOf(">two<");
		assertTrue("neighbour's before dropped too", out.substring(out.lastIndexOf("<fo:block", two), two).contains("space-before=\"0pt\""));
	}

	@Test
	public void sectionStartSubtractsPreviousSpaceAfter() {
		String in = "<fo:root " + NS + ">"
				+ "<fo:page-sequence><fo:flow flow-name=\"xsl-region-body\"><fo:block space-before=\"36pt\">a</fo:block><fo:block space-after=\"10pt\">sect</fo:block></fo:flow></fo:page-sequence>"
				+ "<fo:page-sequence><fo:flow flow-name=\"xsl-region-body\"><fo:block space-before=\"36pt\">b</fo:block><fo:block space-after=\"20pt\">sect</fo:block></fo:flow></fo:page-sequence>"
				+ "<fo:page-sequence><fo:flow flow-name=\"xsl-region-body\"><fo:block space-before=\"6pt\">c</fo:block></fo:flow></fo:page-sequence>"
				+ "</fo:root>";
		String out = WordLayoutFixups.apply(in, 15);
		String a = out.substring(out.lastIndexOf("<fo:block", out.indexOf(">a<")), out.indexOf(">a<"));
		String b = out.substring(out.lastIndexOf("<fo:block", out.indexOf(">b<")), out.indexOf(">b<"));
		String c = out.substring(out.lastIndexOf("<fo:block", out.indexOf(">c<")), out.indexOf(">c<"));
		assertTrue("first page: full 36pt", a.contains("space-before=\"36pt\"") && a.contains("retain"));
		assertTrue("36 - 10 = 26", b.contains("space-before=\"26pt\"") && b.contains("retain"));
		assertTrue("6 - 20 -> 0", c.contains("space-before=\"0pt\"") && !c.contains("retain"));
	}

	@Test
	public void autoSpacingDroppedBetweenListItemsAndAtCellEdges() {
		String item = "<fo:list-block><fo:list-item><fo:list-item-label><fo:block>1.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body><fo:block docx4j-pstyle=\"N\" docx4j-list=\"1\" docx4j-autospacing=\"ba\" line-height=\"13.8pt\" space-before=\"14pt\" space-after=\"14pt\">%s</fo:block></fo:list-item-body></fo:list-item></fo:list-block>";
		String in = flow("<fo:block docx4j-pstyle=\"N\">plain</fo:block>" + String.format(item, "i1") + String.format(item, "i2") + "<fo:block docx4j-pstyle=\"N\">after</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		// spacing moved to the list-blocks: first keeps 14 before, 0 after; second 0 before, 14 after
		int i1 = out.indexOf(">i1<"), i2 = out.indexOf(">i2<");
		String lb1 = out.substring(out.lastIndexOf("<fo:list-block", i1), out.indexOf(">", out.lastIndexOf("<fo:list-block", i1)));
		String lb2 = out.substring(out.lastIndexOf("<fo:list-block", i2), out.indexOf(">", out.lastIndexOf("<fo:list-block", i2)));
		assertTrue(lb1, lb1.contains("space-before=\"14pt\"") && lb1.contains("space-after=\"0pt\""));
		assertTrue(lb2, lb2.contains("space-before=\"0pt\"") && lb2.contains("space-after=\"14pt\""));
		assertTrue("label block gets the body's line-height", out.contains("<fo:block line-height=\"13.8pt\">1.</fo:block>"));

		String cell = "<fo:table><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block docx4j-autospacing=\"ba\" space-before=\"14pt\" space-after=\"14pt\">c1</fo:block>"
				+ "<fo:block docx4j-autospacing=\"ba\" space-before=\"14pt\" space-after=\"14pt\">c2</fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>";
		out = WordLayoutFixups.apply(flow(cell), 15);
		String c1 = out.substring(out.lastIndexOf("<fo:block", out.indexOf(">c1<")), out.indexOf(">c1<"));
		String c2 = out.substring(out.lastIndexOf("<fo:block", out.indexOf(">c2<")), out.indexOf(">c2<"));
		assertTrue(c1, c1.contains("space-before=\"0pt\"") && c1.contains("space-after=\"14pt\"") && !c1.contains("retain"));
		assertTrue(c2, c2.contains("space-after=\"0pt\"") && c2.contains("space-before=\"14pt\""));
	}

		@Test
	public void exactRowsClipTheirCells() {
		String in = flow("<fo:table><fo:table-body>"
				+ "<fo:table-row height=\"10pt\" docx4j-row-exact=\"10pt\"><fo:table-cell padding-top=\"1pt\"><fo:block>a</fo:block><fo:block>b</fo:block></fo:table-cell></fo:table-row>"
				+ "<fo:table-row height=\"30pt\"><fo:table-cell><fo:block>c</fo:block></fo:table-cell></fo:table-row>"
				+ "</fo:table-body></fo:table>");
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse(out.contains("docx4j-row-exact"));
		assertEquals("only the exact row is wrapped", 1, count(out, "<fo:block-container"));
		assertTrue(out.contains("block-progression-dimension=\"9pt\"") && out.contains("overflow=\"hidden\""));
		assertTrue("both blocks inside the container", out.indexOf("<fo:block-container") < out.indexOf(">a<") && out.indexOf(">b<") < out.indexOf("</fo:block-container>"));
	}

	/**
	 * Word's exact row height is the whole row, borders included, where FOP reads
	 * {@code height} as the cell's content height and adds the border it charges the
	 * cell on top - half of each collapsed border, all of a separate one.  So the
	 * height comes down by that allowance.  @since 17.1.0
	 */
	@Test
	public void exactRowHeightAllowsForTheBorderFopAdds() {
		String collapsed = flow("<fo:table border-collapse=\"collapse\"><fo:table-body>"
				+ "<fo:table-row height=\"20pt\" docx4j-row-exact=\"20pt\">"
				+ "<fo:table-cell border-top-width=\"0.5pt\" border-bottom-width=\"0.5pt\">"
				+ "<fo:block>a</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>");
		String out = WordLayoutFixups.apply(collapsed, 15);
		assertTrue(out, out.contains("height=\"19.5pt\""));
		assertTrue(out, out.contains("block-progression-dimension=\"19.5pt\""));

		String separate = flow("<fo:table border-collapse=\"separate\"><fo:table-body>"
				+ "<fo:table-row height=\"20pt\" docx4j-row-exact=\"20pt\">"
				+ "<fo:table-cell border-top-width=\"0.5pt\" border-bottom-width=\"0.5pt\" padding-top=\"1pt\">"
				+ "<fo:block>a</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>");
		out = WordLayoutFixups.apply(separate, 15);
		assertTrue(out, out.contains("height=\"19pt\""));
		assertTrue(out, out.contains("block-progression-dimension=\"18pt\""));
	}

	@Test
	public void zeroSpaceNeedsNoRetain() {
		String in = flow("<fo:block space-before=\"0in\">one</fo:block>");
		assertFalse(WordLayoutFixups.apply(in, 15).contains("retain"));
	}

	/** Where the renderer has fox:continuation-display-align (fork CR-013), a centred or
	 *  bottom-aligned cell's later parts are laid out from the top, as Word lays them out;
	 *  a top-aligned cell needs nothing, and without the hook nothing is written.
	 *  @since 17.3.1 */
	@Test
	public void brokenCellsContinueFromTheTop() throws Exception {
		String fo = flow("<fo:table><fo:table-body><fo:table-row>"
				+ "<fo:table-cell display-align=\"after\"><fo:block>a</fo:block></fo:table-cell>"
				+ "<fo:table-cell display-align=\"center\"><fo:block>b</fo:block></fo:table-cell>"
				+ "<fo:table-cell display-align=\"before\"><fo:block>c</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>");
		String fox = org.docx4j.fonts.RunFontSelector.FOX_NS;

		org.w3c.dom.Document doc = parse(fo);
		WordLayoutFixups.continuationFromTop(doc, true);
		org.w3c.dom.NodeList cells = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "table-cell");
		assertEquals("after", "before", ((org.w3c.dom.Element) cells.item(0)).getAttributeNS(fox, "continuation-display-align"));
		assertEquals("center", "before", ((org.w3c.dom.Element) cells.item(1)).getAttributeNS(fox, "continuation-display-align"));
		assertFalse("before", ((org.w3c.dom.Element) cells.item(2)).hasAttributeNS(fox, "continuation-display-align"));

		doc = parse(fo);
		WordLayoutFixups.continuationFromTop(doc, false);
		cells = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "table-cell");
		assertFalse("no hook", ((org.w3c.dom.Element) cells.item(0)).hasAttributeNS(fox, "continuation-display-align"));
	}

	/**
	 * A numbered paragraph opening the document keeps its space-before, as a plain one does:
	 * its spacing is on the item body's block until fixLists moves it to the list-block, and
	 * the retain has to travel with it.  Corpus document 12301 (a numbered TOC Heading, 24pt
	 * before): Word's first line at 129.1, docx4j's at 103.5.  @since 17.3.1
	 */
	@Test
	public void numberedFirstParagraphRetainsItsSpaceBefore() throws Exception {
		String in = flow("<fo:list-block provisional-distance-between-starts=\"21.6pt\"><fo:list-item>"
				+ "<fo:list-item-label end-indent=\"label-end()\"><fo:block>1</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body start-indent=\"body-start()\"><fo:block space-before=\"24pt\">Contents</fo:block>"
				+ "</fo:list-item-body></fo:list-item></fo:list-block>"
				+ "<fo:block space-before=\"12pt\">after</fo:block>");
		org.w3c.dom.Document doc = parse(WordLayoutFixups.apply(in, 15));
		org.w3c.dom.Element listBlock = (org.w3c.dom.Element) doc.getElementsByTagNameNS(
				"http://www.w3.org/1999/XSL/Format", "list-block").item(0);
		assertEquals("24pt", listBlock.getAttribute("space-before"));
		assertEquals("retain", listBlock.getAttribute("space-before.conditionality"));
	}

	/**
	 * The collapsed border FOP charges a cell is the wider of its own and its neighbour's, so
	 * that is what cellLineWidth gives back: table-cell-measure-neighbour's right cell, with no
	 * left border of its own beside a 1pt one, keeps Word's measure (17.3.1).  Each side gives
	 * its own half back since 17.3.3 (CR-044 phase 3): the right cell's from its start.
	 */
	@Test
	public void aNeighboursCollapsedBorderIsGivenBack() throws Exception {
		String cell = "<fo:table-cell padding-left=\"5.4pt\" padding-right=\"5.4pt\" %s><fo:block>x</fo:block></fo:table-cell>";
		String fo = flow("<fo:table border-collapse=\"collapse\"><fo:table-body><fo:table-row>"
				+ String.format(cell, "border-right-style=\"solid\" border-right-width=\"1pt\"")
				+ String.format(cell, "border-left-style=\"none\" border-left-width=\"0.48pt\"")
				+ "</fo:table-row></fo:table-body></fo:table>");
		org.w3c.dom.Document doc = parse(fo);
		WordLayoutFixups.cellLineWidth(doc);
		org.w3c.dom.NodeList cells = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "table-cell");
		org.w3c.dom.Element left = (org.w3c.dom.Element) cells.item(0), right = (org.w3c.dom.Element) cells.item(1);
		assertEquals("its own 1pt", "4.9pt", left.getAttribute("padding-right"));
		assertEquals("no border at its start", "5.4pt", left.getAttribute("padding-left"));
		assertEquals("the neighbour's 1pt, its own being none", "4.9pt", right.getAttribute("padding-left"));
		assertEquals("no border at its end", "5.4pt", right.getAttribute("padding-right"));
	}

	/**
	 * Word's cell text is at the grid line plus the larger of the cell margin and half the
	 * collapsed border, so the padding is that less the half FOP adds: probe
	 * table-border-geometry (CR-044 phase 3), 3pt borders with Word's 5.4pt margins (case 3)
	 * and with none (case 11); at the table's edge the table's border counts.
	 */
	@Test
	public void aCellsPaddingIsTheLargerOfItsMarginAndHalfItsBorderLessHalfTheBorder() throws Exception {
		String cell = "<fo:table-cell padding-left=\"%1$s\" padding-right=\"%1$s\" border-left-style=\"solid\""
				+ " border-left-width=\"3pt\" border-right-style=\"solid\" border-right-width=\"3pt\"><fo:block>x</fo:block></fo:table-cell>";
		String fo = flow("<fo:table border-collapse=\"collapse\"><fo:table-body><fo:table-row>"
				+ String.format(cell, "5.4pt") + String.format(cell, "0pt")
				+ "</fo:table-row></fo:table-body></fo:table>"
				+ "<fo:table border-collapse=\"collapse\" border-left-style=\"solid\" border-left-width=\"6pt\">"
				+ "<fo:table-body><fo:table-row>" + String.format(cell, "5.4pt")
				+ "</fo:table-row></fo:table-body></fo:table>");
		org.w3c.dom.Document doc = parse(fo);
		WordLayoutFixups.cellLineWidth(doc);
		org.w3c.dom.NodeList cells = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "table-cell");
		org.w3c.dom.Element margins = (org.w3c.dom.Element) cells.item(0), none = (org.w3c.dom.Element) cells.item(1),
				edge = (org.w3c.dom.Element) cells.item(2);
		assertEquals("5.4 - 1.5", "3.9pt", margins.getAttribute("padding-left"));
		assertEquals("5.4 - 1.5", "3.9pt", margins.getAttribute("padding-right"));
		assertEquals("half the border is the text's inset", "0pt", none.getAttribute("padding-left"));
		assertEquals("half the border is the text's inset", "0pt", none.getAttribute("padding-right"));
		assertEquals("the table's 6pt: 5.4 - 3", "2.4pt", edge.getAttribute("padding-left"));
	}

	/**
	 * Where Word puts a table's grid (CR-044 phase 3, probe table-border-geometry): in mode 15
	 * its left border starts at the position, so the table moves right by half that border
	 * (a right-aligned one left by half its right border); below 15 the first column's text
	 * is at the position, so the table goes out further only by what half the border exceeds
	 * the cell margin by, and a nested one not at all.  A centred table has no edge stamped.
	 */
	@Test
	public void aTableMovesSoItsBordersAreWhereWordDrawsThem() throws Exception {
		String table = "<fo:table border-collapse=\"collapse\" start-indent=\"%1$s\" docx4j-border-edge=\"%2$s\""
				+ " border-left-style=\"solid\" border-left-width=\"3pt\" border-right-style=\"solid\""
				+ " border-right-width=\"1pt\"><fo:table-body><fo:table-row>"
				+ "<fo:table-cell padding-left=\"%3$s\" padding-right=\"%3$s\" border-left-style=\"solid\""
				+ " border-left-width=\"3pt\">%4$s</fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		String nested = String.format(table, "0pt", "text", "0pt", "<fo:block>nested</fo:block>");
		String fo = flow(String.format(table, "36pt", "start", "5.4pt", "<fo:block>x</fo:block>")
				+ String.format(table, "100pt", "end", "5.4pt", "<fo:block>x</fo:block>")
				+ String.format(table, "-5.4pt", "text", "5.4pt", "<fo:block>x</fo:block>")
				+ String.format(table, "0pt", "text", "0pt", nested)
				+ String.format(table, "10pt", "", "5.4pt", "<fo:block>x</fo:block>"));
		org.w3c.dom.Document doc = parse(fo);
		WordLayoutFixups.tableBorderEdges(doc);
		org.w3c.dom.NodeList tables = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "table");
		java.util.function.IntFunction<String> indent = i -> ((org.w3c.dom.Element) tables.item(i)).getAttribute("start-indent");
		assertEquals("mode 15: + half the 3pt left border", "37.5pt", indent.apply(0));
		assertEquals("mode 15, right aligned: - half the 1pt right border", "99.5pt", indent.apply(1));
		assertEquals("below 15: the margin is the wider, no move", "-5.4pt", indent.apply(2));
		assertEquals("below 15, no margin: out by half the border", "-1.5pt", indent.apply(3));
		assertEquals("nested below 15: its grid is its cell's content edge", "0pt", indent.apply(4));
		assertEquals("centred: no edge stamped", "10pt", indent.apply(5));
		for (int i = 0; i < tables.getLength(); i++) {
			assertEquals("the hint must not reach FOP", "",
					((org.w3c.dom.Element) tables.item(i)).getAttribute("docx4j-border-edge"));
		}
	}

	private static org.w3c.dom.Document parse(String fo) throws Exception {
		return org.docx4j.XmlUtils.getNewDocumentBuilder().parse(
				new org.xml.sax.InputSource(new java.io.StringReader(fo)));
	}

	private static int count(String s, String sub) {
		int n = 0, i = 0;
		while ((i = s.indexOf(sub, i)) >= 0) { n++; i += sub.length(); }
		return n;
	}

	// ---- Phase 4: superscripts and anchored pictures

	@Test
	public void rootDisregardsBaselineShifts() {
		String out = WordLayoutFixups.apply(flow("<fo:block>x</fo:block>"), 15);
		assertTrue(out.contains("line-height-shift-adjustment=\"disregard-shifts\""));
	}

	private static String anchored(String kind, String x, String y, String extra) {
		return "<fo:block docx4j-pstyle=\"\" space-before=\"6pt\"><fo:inline>text</fo:inline>"
				+ "<fo:inline><fo:external-graphic src=\"x.png\" content-width=\"113px\" content-height=\"85px\""
				+ " docx4j-anchor=\"" + kind + "\" docx4j-anchor-w=\"113.39\" docx4j-anchor-h=\"85.04\""
				+ " docx4j-anchor-x=\"" + x + "\" docx4j-anchor-y=\"" + y + "\" docx4j-anchor-dist=\"9 9 0 0\""
				+ " docx4j-anchor-col=\"451.3\" docx4j-anchor-ml=\"72\"" + extra + "/></fo:inline></fo:block>";
	}

	@Test
	public void squareWrapAtTheRightMarginBecomesARightFloat() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "337.91", "p:0", "")), 15);
		assertTrue("no float", out.contains("float=\"right\""));
		// the float is the paragraph block's first child, before the text
		assertTrue(out.indexOf("<fo:float") < out.indexOf(">text<"));
		// wrap distance on the text side; nothing between the picture and the margin
		assertTrue(out.contains("padding-left=\"9pt\""));
		assertTrue(out.contains("padding-right=\"0pt\""));
		// the picture at its extent, in a block whose font cannot move it
		assertTrue(out.contains("content-width=\"113.39pt\""));
		assertTrue(out.contains("font-size=\"0.1pt\"") && out.contains("line-height=\"0pt\""));
		assertFalse("hints not stripped", out.contains("docx4j-anchor"));
	}

	@Test
	public void squareWrapNearTheLeftEdgeBecomesALeftFloatPaddedToItsOffset() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "72", "p:36", "")), 15);
		assertTrue(out.contains("float=\"left\""));
		assertTrue("offset from the column edge", out.contains("padding-left=\"72pt\""));
		assertTrue("wrap distance on the text side", out.contains("padding-right=\"9pt\""));
		// the vertical offset: the float's own on a renderer with float-offset (fork CR-023,
		// 2.11-docx4j.6), else padding inside the float
		if (org.docx4j.convert.out.fo.FopCapabilities.has(
				org.docx4j.convert.out.fo.FopCapabilities.Capability.FLOAT_OFFSET)) {
			assertTrue("vertical offset from the paragraph top", out.contains("float-offset=\"36pt\""));
			assertFalse(out.contains("padding-top=\"36pt\""));
		} else {
			assertTrue("vertical offset from the paragraph top", out.contains("padding-top=\"36pt\""));
		}
	}

	/** Word's wrap takes a square object's effect extent (CR-080 phase 4's wrap probes: the text beside at 226.18 with
	 *  r = 1pt, 225.22 with none): the float's padding on the text side and below grows by it.  @since 17.3.7 */
	@Test
	public void theEffectExtentWidensTheWrap() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "72", "p:36", " docx4j-anchor-effect=\"0 0 1 1\"")), 15);
		assertTrue(out, out.contains("float=\"left\""));
		assertTrue(out, out.contains("padding-right=\"10pt\""));
		assertTrue(out, out.contains("padding-bottom=\"1pt\""));
		assertFalse("hints stripped", out.contains("docx4j-anchor"));
	}

	/** Word's wrap starts distT above a square picture (the probes' second line, ending within those 3.6pt, beside it):
	 *  the float starts there, the picture padded down to its offset, on a renderer with float-offset.  @since 17.3.7 */
	@Test
	public void theFloatStartsDistTAboveThePicture() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "72", "p:24", "").replace("docx4j-anchor-dist=\"9 9 0 0\"",
				"docx4j-anchor-dist=\"9 9 3.6 0\"")), 15);
		if (org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.FLOAT_OFFSET)) {
			assertTrue(out, out.contains("float-offset=\"20.4pt\""));
			assertTrue(out, out.contains("padding-top=\"3.6pt\""));
		} else {
			assertTrue(out, out.contains("padding-top=\"24pt\""));
		}
	}

	/** A square picture above its paragraph's top (4253's logo at -22.85pt) is drawn at its offset, out of the flow,
	 *  and an empty float holds the band below the paragraph's top: 85.04 - 22.85pt.  @since 17.3.7 */
	@Test
	public void aSquarePictureAboveItsParagraphIsPositionedItsBandBelowFloated() throws Exception {
		String out = WordLayoutFixups.apply(flow(anchored("square", "72", "p:-22.85", "")), 15);
		org.w3c.dom.Document d = parse(out);
		org.w3c.dom.Element g = (org.w3c.dom.Element) d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "external-graphic").item(0);
		org.w3c.dom.Element abs = (org.w3c.dom.Element) g.getParentNode().getParentNode();
		assertEquals("absolute", abs.getAttribute("absolute-position"));
		assertEquals("-22.85pt", abs.getAttribute("top"));
		org.w3c.dom.Element fl = (org.w3c.dom.Element) d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "float").item(0);
		assertTrue(out, fl != null);
		assertEquals(0, fl.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "external-graphic").getLength());
		assertTrue(out, out.contains("height=\"62.19pt\""));
	}

	/** The float of a picture above its paragraph's top covers what of it reaches into the column: one starting in the
	 *  left margin reserved its whole width from the column's edge.  Wrapped tight, what of its polygon lies in the band
	 *  below the paragraph's top, at its widest: corpus ndb 559dcf675c's logo (90.75 x 89.25 at -57.05, 65.85 above its
	 *  paragraph, tight round a diamond), whose title Word starts at 92.6, 11.5 into the column and the 9pt distance.
	 *  One wholly in the margin, its distance too, reserves nothing.  @since 17.3.9 */
	@Test
	public void aPictureAboveItsParagraphFromTheMarginFloatsWhatReachesTheColumn() throws Exception {
		String square = WordLayoutFixups.apply(flow(anchored("square", "-57.05", "p:-65.85", "")
				.replace("docx4j-anchor-w=\"113.39\" docx4j-anchor-h=\"85.04\"", "docx4j-anchor-w=\"90.75\" docx4j-anchor-h=\"89.25\"")), 15);
		assertTrue(square, square.contains("float=\"left\""));
		assertTrue("the rectangle's reach, 90.75 - 57.05: " + square, square.contains("width=\"33.7pt\""));
		String diamond = " docx4j-anchor-wrap=\"tight\" docx4j-anchor-polygon=\"11068 0 0 10165 0 11254 8569 21418 10354 21418"
				+ " 21421 11254 21421 10165 12853 0 11068 0\"";
		String tight = WordLayoutFixups.apply(flow(anchored("square", "-57.05", "p:-65.85", diamond)
				.replace("docx4j-anchor-w=\"113.39\" docx4j-anchor-h=\"85.04\"", "docx4j-anchor-w=\"90.75\" docx4j-anchor-h=\"89.25\"")), 15);
		assertTrue("the diamond's reach at the paragraph's top: " + tight, tight.contains("width=\"11.53pt\""));
		assertTrue(tight, tight.contains("height=\"23.4pt\"") && tight.contains("padding-right=\"9pt\""));
		assertFalse("hints not stripped", tight.contains("docx4j-anchor"));
		String outside = WordLayoutFixups.apply(flow(anchored("square", "-70", "p:-20", "")
				.replace("docx4j-anchor-w=\"113.39\"", "docx4j-anchor-w=\"50\"")), 15);
		assertFalse("wholly in the margin, its distance too: " + outside, outside.contains("<fo:float"));
	}

	/** Whitespace after an anchored drawing opens the line: the drawing is taken out of it (559dcf675c's title, ten
	 *  spaces after its two drawings, which Word keeps); after an inline picture it doesn't.  @since 17.3.9 */
	@Test
	public void leadingSpacesAfterAnAnchoredDrawingAreTheLinesFirst() throws Exception {
		String fo = "<fo:block " + NS + "><fo:inline><fo:external-graphic src=\"x.png\"%s/></fo:inline>"
				+ "<fo:inline>          General</fo:inline></fo:block>";
		assertTrue(XsltFOFunctions.startsWithWhitespace(parse(String.format(fo, " docx4j-anchor=\"square\"")).getDocumentElement()));
		assertFalse(XsltFOFunctions.startsWithWhitespace(parse(String.format(fo, "")).getDocumentElement()));
	}

	@Test
	public void aPolygonsExtentOverPartOfItsHeight() {
		String diamond = "10800 0 21600 10800 10800 21600 0 10800";
		double[] all = WordLayoutFixups.polygonExtent(diamond, 100, 100, 0, 100);
		assertEquals(0, all[0], 1e-9);
		assertEquals(100, all[1], 1e-9);
		double[] lower = WordLayoutFixups.polygonExtent(diamond, 100, 100, 75, 100);
		assertEquals("at its widest in the range, the range's top", 25, lower[0], 1e-9);
		assertEquals(75, lower[1], 1e-9);
		assertNull(WordLayoutFixups.polygonExtent("", 100, 100, 0, 100));
		assertNull(WordLayoutFixups.polygonExtent(diamond, 100, 100, 120, 140));
	}

	/** Below mode 15 a header's picture above its paragraph's top keeps reserving its whole band at the paragraph's top,
	 *  as before 17.3.7: a header is sized by what is in it (7733's logos, mode 14: 110 lines fewer with the band cut,
	 *  gate b407).  From mode 15 Word leaves it at its offset and the header's lines go below its foot (p4c-07, p4d-06):
	 *  positioned there, and the band below the paragraph's top reserved (CR-086 phase 4c). */
	@Test
	public void aHeaderPictureAboveItsParagraphKeepsItsBand() {
		String fo = "<fo:root " + NS + "><fo:page-sequence><fo:static-content flow-name=\"xsl-region-before\">"
				+ anchored("topAndBottom", "72", "p:-10", "") + "</fo:static-content><fo:flow flow-name=\"xsl-region-body\">"
				+ "<fo:block>body</fo:block></fo:flow></fo:page-sequence></fo:root>";
		String out = WordLayoutFixups.apply(fo, 14);
		assertFalse(out, out.contains("absolute-position"));
		assertTrue(out, out.contains("height=\"85.04pt\""));
		String mode15 = WordLayoutFixups.apply(fo, 15);
		assertTrue(mode15, mode15.contains("absolute-position=\"absolute\""));
		assertTrue(mode15, mode15.contains(" top=\"-10pt\""));
		assertTrue(mode15, mode15.contains("height=\"75.04pt\""));
		assertTrue("the band before the text: " + mode15, mode15.indexOf("height=\"75.04pt\"") < mode15.indexOf(">text<"));
	}

	/** Two top-and-bottom pictures in one paragraph keep sharing one band (bandWith), though lines would fit above
	 *  each: the lines-above rule is for a picture alone in its paragraph.  @since 17.3.7 */
	@Test
	public void twoTopAndBottomPicturesKeepTheirSharedBand() throws Exception {
		String one = anchored("topAndBottom", "72", "p:24", "");
		String g1 = one.substring(one.indexOf("<fo:external-graphic"), one.indexOf("/></fo:inline></fo:block>") + 2);
		String g2 = g1.replace("docx4j-anchor-x=\"72\"", "docx4j-anchor-x=\"300\"").replace("p:24", "p:30");
		String fo = flow("<fo:block docx4j-pstyle=\"\" line-height=\"11.5pt\"><fo:inline>text</fo:inline><fo:inline>" + g1 + g2
				+ "</fo:inline></fo:block>");
		org.w3c.dom.Document d = parse(WordLayoutFixups.apply(fo, 15));
		org.w3c.dom.Element para = (org.w3c.dom.Element) d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "flow").item(0).getFirstChild();
		int bands = 0;
		for (org.w3c.dom.Node n = para.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof org.w3c.dom.Element && "block-container".equals(n.getLocalName())
					&& !"0pt".equals(((org.w3c.dom.Element) n).getAttribute("height"))) bands++;
		}
		assertEquals("one shared band", 1, bands);
	}

	/** Top and bottom, 24pt below the top of a paragraph of 11.5pt lines: the picture drawn at its offset, and the band
	 *  at the paragraph's top shorter by the two lines Word keeps above it, 24 + 85.04 - 23pt.  Without the fork's
	 *  obstacles, which clear the band instead (CR-086 phase 4a).  @since 17.3.7 */
	@Test
	public void topAndBottomLeavesRoomForTheLinesAboveIt() {
		String out = withObstacles(false, flow(anchored("topAndBottom", "168.96", "p:24", "")
				.replace("<fo:block docx4j-pstyle=\"\" space-before=\"6pt\">", "<fo:block docx4j-pstyle=\"\" space-before=\"6pt\" line-height=\"11.5pt\">")));
		assertFalse(out, out.contains("fo:float"));
		assertTrue(out, out.contains("top=\"24pt\"") && out.contains("left=\"168.96pt\""));
		assertTrue(out, out.contains("height=\"86.04pt\""));
	}

	@Test
	public void topAndBottomWrapIsABlockContainerAsTallAsThePicture() {
		String out = WordLayoutFixups.apply(flow(anchored("topAndBottom", "168.96", "p:0", "")), 15);
		assertFalse(out.contains("fo:float"));
		assertTrue(out.contains("height=\"85.04pt\""));
		assertTrue("centred by its offset", out.contains("start-indent=\"168.96pt\""));
		assertTrue(out.indexOf("<fo:block-container") < out.indexOf(">text<"));
	}

	@Test
	public void noWrapIsAbsolutelyPositionedFromTheParagraphTop() {
		String out = WordLayoutFixups.apply(flow(anchored("none", "72", "p:0", " docx4j-anchor-behind=\"1\"")), 15);
		assertTrue(out.contains("absolute-position=\"absolute\""));
		assertTrue(out.contains("height=\"0pt\""));
		assertTrue(out.contains("left=\"72pt\"") && out.contains("top=\"0pt\""));
	}

	@Test
	public void pageRelativePositionIsFixedOnThePage() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "72", "page:100", "")), 15);
		assertFalse("cannot wrap around a page-positioned picture", out.contains("fo:float"));
		assertTrue(out.contains("absolute-position=\"fixed\""));
		assertTrue("left from the page edge", out.contains("left=\"144pt\"") && out.contains("top=\"100pt\""));
	}

	/**
	 * FOP throws on a side float followed by content that overflows the page
	 * (NoSuchElementException in LMiter.next), so docx4j.convert.out.fo.pictures
	 * .float=false lays wrapped pictures out in the flow instead.
	 */
	@Test
	public void picturesFloatPropertyOffLaysThemOutTopAndBottom() {
		String was = org.docx4j.Docx4jProperties.getProperties()
				.getProperty(FOConversionContext.FLOAT_PROPERTY);
		try {
			org.docx4j.Docx4jProperties.setProperty(FOConversionContext.FLOAT_PROPERTY, false);
			String out = WordLayoutFixups.apply(flow(anchored("square", "337.91", "p:0", "")), 15);
			assertFalse("no float when the property is off", out.contains("fo:float"));
			assertTrue(out.contains("<fo:block-container") && out.contains("height=\"85.04pt\""));
		} finally {
			if (was==null) {
				org.docx4j.Docx4jProperties.getProperties().remove(FOConversionContext.FLOAT_PROPERTY);
			} else {
				org.docx4j.Docx4jProperties.setProperty(FOConversionContext.FLOAT_PROPERTY, was);
			}
		}
		// and back on by default
		assertTrue(WordLayoutFixups.apply(flow(anchored("square", "337.91", "p:0", "")), 15)
				.contains("float=\"right\""));
	}

	/** A cell of the given column width holding one square-wrapped picture. */
	private static String cellWithPicture(String columnWidth, String pictureWidth) {
		return "<fo:table " + NS + " width=\"" + columnWidth + "\">"
				+ "<fo:table-column column-width=\"" + columnWidth + "\"/><fo:table-body><fo:table-row>"
				+ "<fo:table-cell>"
				+ anchored("square", "0", "p:0", "").replace("docx4j-anchor-w=\"113.39\"",
						"docx4j-anchor-w=\"" + pictureWidth + "\"")
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>";
	}

	/**
	 * FOP does not implement fo:float in a table ("fo:float (on fo:table)") and paints
	 * nothing for one, so a wrapped picture in a cell takes the text box's treatment
	 * (&#xa7;9.2): narrower than 60% of the cell it is positioned and takes no space.
	 */
	@Test
	public void narrowWrappedPictureInATableCellIsPositioned() {
		String out = WordLayoutFixups.apply(flow(cellWithPicture("300pt", "113.39")), 15);
		assertFalse("FOP has no floats inside tables", out.contains("fo:float"));
		assertTrue("positioned where Word puts it: " + out, out.contains("absolute-position=\"absolute\""));
		assertTrue("and taking no space", out.contains("height=\"0pt\""));
	}

	/** Wider than 60% of the cell, nothing fits beside it, so it reserves its height. */
	@Test
	public void wideWrappedPictureInATableCellReservesItsHeight() {
		String out = WordLayoutFixups.apply(flow(cellWithPicture("150pt", "113.39")), 15);
		assertFalse("FOP has no floats inside tables", out.contains("fo:float"));
		assertFalse("not positioned: " + out, out.contains("absolute-position"));
		assertTrue(out.contains("<fo:block-container") && out.contains("height=\"85.04pt\""));
	}

	/**
	 * A picture which leaves no room beside it - over 90% of the column - is not
	 * floated: Word puts the text below it, and FOP otherwise anchors the float to a
	 * line and paints the picture over the page edge (measured on a document whose two
	 * full-page pictures Word gives a page each, and which came out drawn on top of
	 * each other at the foot of one page).  A picture which does leave room is still
	 * floated: Word wraps beside a 348pt picture on a 453.55pt column.
	 */
	@Test
	public void aPictureFillingTheColumnIsNotFloated() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "0", "p:0", "")
				.replace("docx4j-anchor-w=\"113.39\"", "docx4j-anchor-w=\"440\"")), 15);
		assertFalse("440pt of a 451.3pt column: " + out, out.contains("fo:float"));
		assertTrue(out.contains("<fo:block-container") && out.contains("height=\"85.04pt\""));
	}

	@Test
	public void aPictureWhichLeavesRoomBesideItIsStillFloated() {
		String out = WordLayoutFixups.apply(flow(anchored("square", "0", "p:0", "")
				.replace("docx4j-anchor-w=\"113.39\"", "docx4j-anchor-w=\"348\"")), 15);
		assertTrue("348pt of a 451.3pt column, which Word wraps beside: " + out,
				out.contains("fo:float"));
	}

	/** With no column widths to read, the section's text column is the measure. */
	@Test
	public void pictureInACellWithNoColumnWidthsUsesTheTextColumn() {
		String cell = "<fo:table " + NS + "><fo:table-body><fo:table-row><fo:table-cell>"
				+ anchored("square", "0", "p:0", "").replace("docx4j-anchor-w=\"113.39\"",
						"docx4j-anchor-w=\"400\"")
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>";
		String out = WordLayoutFixups.apply(flow(cell), 15);
		assertFalse("400pt is 89% of the 451.3pt column: " + out, out.contains("absolute-position"));
	}

	@Test
	public void hintsStrippedWhenNoParagraphBlockIsFound() {
		String in = flow("<fo:block><fo:external-graphic src=\"x.png\" docx4j-anchor=\"square\" docx4j-anchor-w=\"10\""
				+ " docx4j-anchor-h=\"10\" docx4j-anchor-x=\"0\" docx4j-anchor-y=\"p:0\" docx4j-anchor-dist=\"0 0 0 0\""
				+ " docx4j-anchor-col=\"400\" docx4j-anchor-ml=\"72\"/></fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse(out.contains("docx4j-anchor"));
		assertFalse(out.contains("fo:float"));
	}

	// ---- Word's line box (org.docx4j.fop.wordlayout is part of docx4j-export-fo, on by default)

	@Test
	public void lineBoxHintsBecomeNamespacedAttributes() {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		String in = flow("<fo:block docx4j-pstyle=\"\" line-height=\"27.6pt\" docx4j-linebox=\"13.8pt\" docx4j-baseline=\"11.2pt\" docx4j-linerule=\"auto\">x</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue(out.contains("xmlns:docx4j=\"http://docx4j.org/fop/word-layout\""));
		assertTrue(out.contains("docx4j:line-box=\"13.8pt\""));
		assertTrue(out.contains("docx4j:baseline=\"11.2pt\""));
		assertTrue(out.contains("docx4j:line-rule=\"auto\""));
		assertFalse("hints not stripped", out.contains("docx4j-linebox") || out.contains("docx4j-baseline"));
	}

	@Test
	public void lineBoxHintsDroppedWhenWordLayoutIsOff() {
		org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wordLayout", "false");
		try {
			String in = flow("<fo:block docx4j-pstyle=\"\" line-height=\"27.6pt\" docx4j-linebox=\"13.8pt\" docx4j-baseline=\"11.2pt\" docx4j-linerule=\"auto\">x</fo:block>");
			String out = WordLayoutFixups.apply(in, 15);
			assertFalse("FOP would reject the attributes without the ElementMapping", out.contains("docx4j:"));
			assertFalse(out.contains("docx4j-linebox"));
		} finally {
			org.docx4j.Docx4jProperties.setProperty("docx4j.convert.out.fo.wordLayout", "true");
		}
	}

	// ---- page breaks in list items (§3.3)

	private static String listItem(String bodyBlock) {
		return "<fo:list-block space-before=\"8pt\"><fo:list-item><fo:list-item-label><fo:block>1.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body>" + bodyBlock + "</fo:list-item-body></fo:list-item></fo:list-block>";
	}

	/** A hard break (w:br at the head of the paragraph, which arrives as the paragraph's own
	 *  w:pageBreakBefore) moves to the list-block and keeps the item's space-before at the
	 *  top of the page: Word measured at the top margin + 18pt + ascent. */
	@Test
	public void hardBreakInAListItemMovesToTheListBlockAndKeepsItsSpace() {
		String in = flow("<fo:block>one</fo:block>"
				+ listItem("<fo:block docx4j-pstyle=\"Heading1\" docx4j-list=\"1\" docx4j-break-direct=\"1\" break-before=\"page\">heading</fo:block>"));
		String out = WordLayoutFixups.apply(in, 15);
		String lb = out.substring(out.indexOf("<fo:list-block"), out.indexOf(">", out.indexOf("<fo:list-block")));
		assertTrue("break not moved to the list-block: " + lb, lb.contains("break-before=\"page\""));
		assertTrue("space-before not retained after a hard break: " + lb, lb.contains("space-before.conditionality=\"retain\""));
		assertEquals("the break must not stay on the inner block too", 1, count(out, "break-before=\"page\""));
		assertFalse("hint must not reach FOP", out.contains("docx4j-break-direct"));
	}

	/** A style's w:pageBreakBefore is not a hard break: the break still moves to the
	 *  list-block, but the space-before is discarded at the top of the page, as Word does
	 *  in every mode (mode-12 chapter headings at y=94.8 where ours sat at 102.8). */
	@Test
	public void styleBreakInAListItemGetsNoSpaceAtThePageTop() {
		String in = flow("<fo:block>one</fo:block>"
				+ listItem("<fo:block docx4j-pstyle=\"Heading1\" docx4j-list=\"1\" break-before=\"page\">heading</fo:block>"));
		String out = WordLayoutFixups.apply(in, 12);
		String lb = out.substring(out.indexOf("<fo:list-block"), out.indexOf(">", out.indexOf("<fo:list-block")));
		assertTrue("break not moved to the list-block: " + lb, lb.contains("break-before=\"page\""));
		assertFalse("a style's break must not retain the space: " + lb, lb.contains("space-before.conditionality=\"retain\""));
	}

	/** A column break is always a hard break (there is no paragraph property for one),
	 *  and keeps the item's space at the top of its column. */
	@Test
	public void columnBreakInAListItemKeepsItsSpace() {
		String in = flow("<fo:block>one</fo:block>"
				+ listItem("<fo:block docx4j-pstyle=\"Heading1\" docx4j-list=\"1\" break-before=\"column\">heading</fo:block>"));
		String out = WordLayoutFixups.apply(in, 15);
		String lb = out.substring(out.indexOf("<fo:list-block"), out.indexOf(">", out.indexOf("<fo:list-block")));
		assertTrue(lb, lb.contains("break-before=\"column\"") && lb.contains("space-before.conditionality=\"retain\""));
	}

	// ---- STYLEREF markers (§7)

	/** A retrieve-marker in the header asks for markers on every flow block of that
	 *  style: text markers, and label markers for the \n form; never in static content. */
	@Test
	public void styleRefMarkersOnEveryBlockOfTheStyle() {
		String in = "<fo:root " + NS + "><fo:page-sequence>"
				+ "<fo:static-content flow-name=\"xsl-region-before\"><fo:block docx4j-pstyle=\"Heading1\">"
				+ "<fo:inline><fo:retrieve-marker retrieve-class-name=\"docx4j-styleref-Heading1\" retrieve-position=\"first-starting-within-page\" retrieve-boundary=\"document\"/></fo:inline>"
				+ "<fo:retrieve-marker retrieve-class-name=\"docx4j-styleref-Heading1-n\" retrieve-position=\"first-starting-within-page\" retrieve-boundary=\"document\"/>"
				+ "</fo:block></fo:static-content>"
				+ "<fo:flow flow-name=\"xsl-region-body\">"
				+ "<fo:block docx4j-pstyle=\"Heading1\"><fo:inline>Scope</fo:inline><fo:footnote><fo:inline>1</fo:inline><fo:footnote-body><fo:block>note</fo:block></fo:footnote-body></fo:footnote></fo:block>"
				+ "<fo:block docx4j-pstyle=\"Normal\">body</fo:block>"
				+ "<fo:list-block><fo:list-item><fo:list-item-label><fo:block>2.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body><fo:block docx4j-pstyle=\"Heading1\" docx4j-list=\"1\">Terms</fo:block></fo:list-item-body></fo:list-item></fo:list-block>"
				+ "</fo:flow></fo:page-sequence></fo:root>";
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("two text markers and two label markers", 4, count(out, "<fo:marker "));
		assertTrue(out.contains("marker-class-name=\"docx4j-styleref-Heading1\">Scope</fo:marker>"));
		assertTrue("the footnote's text is not the heading's: " + out, !out.contains("Scope note"));
		assertTrue(out.contains("marker-class-name=\"docx4j-styleref-Heading1\">Terms</fo:marker>"));
		assertTrue("the label marker carries the number", out.contains("marker-class-name=\"docx4j-styleref-Heading1-n\">2.</fo:marker>"));
		assertTrue("an unnumbered heading has an empty label marker", out.contains("marker-class-name=\"docx4j-styleref-Heading1-n\"/>")
				|| out.contains("marker-class-name=\"docx4j-styleref-Heading1-n\"></fo:marker>"));
		assertTrue("no marker in the static content", out.indexOf("<fo:marker ") > out.indexOf("</fo:static-content>"));
		assertTrue("the marker must be the block's initial child",
				out.contains("<fo:block><fo:marker ") || out.contains("<fo:block docx4j-list") || out.indexOf("<fo:marker ") < out.indexOf("Scope"));
		assertFalse("no hint left for FOP", out.contains("docx4j-pstyle"));
	}

	/** A cover title in a text box in a table cell is what Word's STYLEREF finds; only
	 *  static content and footnotes are out of bounds. */
	@Test
	public void styleRefMarkerInATextBoxInACell() {
		String in = "<fo:root " + NS + "><fo:page-sequence>"
				+ "<fo:static-content flow-name=\"xsl-region-before\"><fo:block>"
				+ "<fo:retrieve-marker retrieve-class-name=\"docx4j-styleref-Title1frontpage\" retrieve-position=\"first-starting-within-page\" retrieve-boundary=\"document\"/>"
				+ "</fo:block></fo:static-content>"
				+ "<fo:flow flow-name=\"xsl-region-body\">"
				+ "<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block-container>"
				+ "<fo:block docx4j-pstyle=\"Title1frontpage\">Release Notes</fo:block>"
				+ "</fo:block-container></fo:table-cell></fo:table-row></fo:table-body></fo:table>"
				+ "<fo:block docx4j-pstyle=\"Normal\">body<fo:footnote><fo:inline>1</fo:inline><fo:footnote-body>"
				+ "<fo:block docx4j-pstyle=\"Title1frontpage\">not this</fo:block></fo:footnote-body></fo:footnote></fo:block>"
				+ "</fo:flow></fo:page-sequence></fo:root>";
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("the title in the cell's text box, not the footnote's", 1, count(out, "<fo:marker "));
		assertTrue(out.contains("marker-class-name=\"docx4j-styleref-Title1frontpage\">Release Notes</fo:marker>"));
	}

	/** The space in front of the field survives, as it does in front of a page number. */
	@Test
	public void spaceBeforeAStyleRefSurvives() {
		String in = "<fo:root " + NS + "><fo:page-sequence>"
				+ "<fo:static-content flow-name=\"xsl-region-before\"><fo:block>"
				+ "<fo:inline>Extarct Tool - HLD </fo:inline><fo:inline><fo:retrieve-marker retrieve-class-name=\"docx4j-styleref-Document_Version_Number\" retrieve-position=\"first-starting-within-page\" retrieve-boundary=\"document\"/></fo:inline>"
				+ "</fo:block></fo:static-content>"
				+ "<fo:flow flow-name=\"xsl-region-body\"><fo:block docx4j-pstyle=\"Document_Version_Number\">1.1</fo:block></fo:flow></fo:page-sequence></fo:root>";
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("zero-width space after the trailing space: " + out, out.contains("HLD \u200b</fo:inline>"));
	}

	// ---- columns and span-all parts (merged continuous sections)

	/** FOP loses a break-before on the first block inside a span="all" wrapper (the
	 *  narrower part of a merged continuous run, §7): a chapter heading which opens such
	 *  a part started mid-page.  The break moves onto the wrapper, where FOP takes it. */
	@Test
	public void aBreakOnTheFirstBlockOfASpanWrapperMovesToTheWrapper() {
		String in = flow("<fo:block>two columns</fo:block>"
				+ "<fo:block span=\"all\">"
				+ "<fo:block break-before=\"page\">1. Scope</fo:block>"
				+ "<fo:block>body</fo:block>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 12);
		int w = out.indexOf("span=\"all\"");
		String wrapper = out.substring(out.lastIndexOf("<fo:block", w), out.indexOf(">", w));
		assertTrue("break not on the wrapper: " + wrapper, wrapper.contains("break-before=\"page\""));
		assertEquals("one break in all", 1, count(out, "break-before=\"page\""));
		assertTrue(out.contains(">1. Scope<"));
	}

	/** The same where the part opens with a numbered heading, whose break
	 *  listItemPageBreaks has just moved onto its fo:list-block. */
	@Test
	public void aListBlockBreakAtTheHeadOfASpanWrapperMovesToTheWrapper() {
		String in = flow("<fo:block>two columns</fo:block>"
				+ "<fo:block span=\"all\">"
				+ listItem("<fo:block docx4j-pstyle=\"Heading1\" docx4j-list=\"1\" break-before=\"page\">Scope</fo:block>")
				+ "<fo:block>body</fo:block>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 12);
		int w = out.indexOf("span=\"all\"");
		String wrapper = out.substring(out.lastIndexOf("<fo:block", w), out.indexOf(">", w));
		assertTrue("break not on the wrapper: " + wrapper, wrapper.contains("break-before=\"page\""));
		assertEquals("one break in all", 1, count(out, "break-before=\"page\""));
	}


	@Test
	public void paragraphsInsideASpanAllBlockAreNeighbours() {
		String in = flow("<fo:block span=\"all\">"
				+ "<fo:block docx4j-pstyle=\"ListParagraph\" docx4j-contextual=\"1\" space-after=\"10pt\">a</fo:block>"
				+ "<fo:block docx4j-pstyle=\"ListParagraph\" docx4j-contextual=\"1\" space-after=\"10pt\">b</fo:block>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("contextual spacing not applied inside the span block", out.contains("space-after=\"0pt\">a<"));
	}

	/** A list label's ascent joins the item's first line (CR-001 §6.10): a Symbol
	 *  bullet (ascent 11.06pt at 11pt) on Calibri (10.47 + 2.95) makes the label
	 *  block a 14.01pt box on an 11.06pt baseline, with the text line's 2.01pt of
	 *  leading; the body block learns the label's ascent for the line manager. */
	@Test
	public void listLabelAscentJoinsTheFirstLine() throws Exception {
		String body = "<fo:block docx4j-linebox=\"13.428pt\" docx4j-baseline=\"10.474pt\" docx4j-linerule=\"auto\""
				+ " font-family=\"Carlito Regular\" font-size=\"11pt\" line-height=\"15.442pt\">text</fo:block>";
		String in = flow("<fo:list-block><fo:list-item>"
				+ "<fo:list-item-label font-size=\"11pt\"><fo:block font-family=\"DejaVu Serif\" docx4j-font=\"Symbol\" line-height=\"15.497pt\">\u2022</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body>" + body + "</fo:list-item-body>"
				+ "</fo:list-item></fo:list-block>");
		org.w3c.dom.Document doc = org.docx4j.XmlUtils.getNewDocumentBuilder().parse(
				new org.xml.sax.InputSource(new java.io.StringReader(in)));
		WordLayoutFixups.listLabelLines(doc);
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		org.w3c.dom.Element label = (org.w3c.dom.Element) blocks.item(0);
		org.w3c.dom.Element text = (org.w3c.dom.Element) blocks.item(1);
		assertEquals("14.01pt", label.getAttribute(WordLayoutFixups.HINT_LINE_BOX));
		assertEquals("11.06pt", label.getAttribute(WordLayoutFixups.HINT_BASELINE));
		assertEquals("auto", label.getAttribute(WordLayoutFixups.HINT_LINE_RULE));
		assertEquals("16.03pt", label.getAttribute("line-height"));
		assertEquals("11.06pt", text.getAttribute(WordLayoutFixups.HINT_LABEL_ASCENT));

		// a Courier New "o" (ascent 9.16pt) does not raise Calibri's line, and its
		// descent (3.30pt, more than Calibri's) is not counted either
		in = flow("<fo:list-block><fo:list-item>"
				+ "<fo:list-item-label font-size=\"11pt\"><fo:block font-family=\"Cousine\" docx4j-font=\"Courier New\" line-height=\"14.33pt\">o</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body>" + body + "</fo:list-item-body>"
				+ "</fo:list-item></fo:list-block>");
		doc = org.docx4j.XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(in)));
		WordLayoutFixups.listLabelLines(doc);
		blocks = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		label = (org.w3c.dom.Element) blocks.item(0);
		assertEquals("13.43pt", label.getAttribute(WordLayoutFixups.HINT_LINE_BOX));
		assertEquals("10.47pt", label.getAttribute(WordLayoutFixups.HINT_BASELINE));
		assertEquals("15.44pt", label.getAttribute("line-height"));

		// through apply(): the hints become the extension's attributes or are stripped, never left as-is
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse(out.contains("docx4j-label-ascent"));
		assertFalse(out.contains("docx4j-font"));
	}

	/** A w:br's block ends its run's inline, and its ancestors' up to the paragraph; what
	 *  follows goes into copies of them (without their id), so that FOP keeps its spaces
	 *  (7733, ledger9 part B §5).  @since 17.3.1 */
	@Test
	public void textAfterALineBreakIsInInlinesOfItsOwn() throws Exception {
		String in = flow("<fo:block white-space-collapse=\"false\">"
				+ "<fo:inline id=\"run1\" font-size=\"8pt\"><fo:inline font-family=\"Arimo\">before"
				+ "<fo:block line-height=\"0pt\"/>after    spaces</fo:inline></fo:inline></fo:block>");
		org.w3c.dom.Document doc = org.docx4j.XmlUtils.getNewDocumentBuilder().parse(
				new org.xml.sax.InputSource(new java.io.StringReader(in)));
		WordLayoutFixups.splitInlinesAtLineBreaks(doc);
		org.w3c.dom.Element p = (org.w3c.dom.Element) doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block").item(0);
		java.util.List<org.w3c.dom.Element> outer = new java.util.ArrayList<org.w3c.dom.Element>();
		for (org.w3c.dom.Node n = p.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof org.w3c.dom.Element) outer.add((org.w3c.dom.Element) n);
		}
		assertEquals("two runs at the paragraph's level", 2, outer.size());
		assertEquals("the first keeps its id", "run1", outer.get(0).getAttribute("id"));
		assertEquals("the copy has none", "", outer.get(1).getAttribute("id"));
		assertEquals("the copy keeps the run's size", "8pt", outer.get(1).getAttribute("font-size"));
		assertEquals("the first ends with the break", "block",
				outer.get(0).getFirstChild().getLastChild().getLocalName());
		assertEquals("before", outer.get(0).getTextContent());
		assertEquals("after    spaces", outer.get(1).getTextContent());
		assertEquals("Arimo", ((org.w3c.dom.Element) outer.get(1).getFirstChild()).getAttribute("font-family"));

		// a break with nothing after it leaves the run alone
		in = flow("<fo:block><fo:inline>text<fo:block line-height=\"0pt\"/></fo:inline></fo:block>");
		doc = org.docx4j.XmlUtils.getNewDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(in)));
		WordLayoutFixups.splitInlinesAtLineBreaks(doc);
		assertEquals(1, doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "inline").getLength());
	}

	/** Under an auto multiple below 1 the label is cut as the text is (CR-001 batch 53,
	 *  list-label-line-multiplier, 3493): Liberation Serif 11pt at w:line="180", whose line
	 *  applyLineBoxHints cuts to a 9.487pt box on a 7.108pt baseline, 3.162pt off the top.
	 *  The label "1." in the same font no longer stands its whole 10.27pt ascent over that
	 *  baseline: its line is the text's, and the line manager learns the cut ascent. */
	@Test
	public void listLabelIsCutWithItsLineBelowSingleSpacing() throws Exception {
		String in = flow("<fo:list-block><fo:list-item>"
				+ "<fo:list-item-label font-size=\"11pt\"><fo:block font-family=\"Liberation Serif\" docx4j-font=\"Times New Roman\" line-height=\"12.65pt\">1.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body><fo:block docx4j-linebox=\"9.487pt\" docx4j-baseline=\"7.108pt\" docx4j-linerule=\"auto\""
				+ " docx4j-autocut=\"3.162\" font-family=\"Liberation Serif\" font-size=\"11pt\" line-height=\"9.487pt\">text</fo:block>"
				+ "</fo:list-item-body></fo:list-item></fo:list-block>");
		org.w3c.dom.Document doc = org.docx4j.XmlUtils.getNewDocumentBuilder().parse(
				new org.xml.sax.InputSource(new java.io.StringReader(in)));
		WordLayoutFixups.listLabelLines(doc);
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		org.w3c.dom.Element label = (org.w3c.dom.Element) blocks.item(0);
		org.w3c.dom.Element text = (org.w3c.dom.Element) blocks.item(1);
		assertEquals("9.49pt", label.getAttribute(WordLayoutFixups.HINT_LINE_BOX));
		assertEquals("7.11pt", label.getAttribute(WordLayoutFixups.HINT_BASELINE));
		assertEquals("9.49pt", label.getAttribute("line-height"));
		assertEquals("7.11pt", text.getAttribute(WordLayoutFixups.HINT_LABEL_ASCENT));

		String out = WordLayoutFixups.apply(in, 15);
		assertFalse(out.contains("docx4j-autocut"));
	}

	/**
	 * Word gives every paragraph a line at the paragraph mark's font and size, whatever
	 * its runs came to.  A paragraph whose runs produced no inline content - an empty
	 * w:t, or a run holding only an anchored picture, which is lifted into a positioned
	 * container - reached FOP as a block with nothing to put on a line, so it took no
	 * height at all.  Measured: three table spacer rows each holding one paragraph with
	 * an empty w:t lost 33.7pt of Word's row height, and a paragraph holding only a
	 * wrapNone anchored picture cost its whole 15.44pt line.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void aParagraphWithNoInlineContentStillGetsALine() {
		String in = flow("<fo:block docx4j-pstyle=\"A\">one</fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\"><fo:inline><fo:inline font-family=\"Tinos\"/></fo:inline></fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\"><fo:block-container height=\"0pt\"><fo:block>x</fo:block></fo:block-container>"
				+ "<fo:inline/></fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\">two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("both empty paragraphs get the preserved space", 2,
				count(out, "white-space-treatment=\"preserve\""));
	}

	/** A paragraph which does produce content is left alone. */
	@Test
	public void aParagraphWithContentIsNotGivenAnExtraSpace() {
		String in = flow("<fo:block docx4j-pstyle=\"A\"><fo:inline>text</fo:inline></fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\"><fo:inline><fo:external-graphic src=\"x.png\"/></fo:inline></fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\"><fo:inline> </fo:inline></fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\"><fo:inline><fo:leader/></fo:inline></fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals(0, count(out, "white-space-treatment=\"preserve\""));
	}

	/**
	 * Inside a table, Word applies w:pageBreakBefore to the table: a break on the
	 * paragraph that opens the table starts the table on a new page, one anywhere else
	 * in it is ignored.  FOP breaks the table wherever it finds a break-before in a
	 * cell: a mail-merge template with sixteen of them spread over one table's rows
	 * came out as twelve pages against Word's four, while a report with one on the
	 * first paragraph of each of two tables has Word's five pages only because those
	 * two breaks are taken.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void pageBreakBeforeInATableAppliesToTheTable() {
		String table = "<fo:table " + NS + "><fo:table-body>"
				+ "<fo:table-row><fo:table-cell>"
				+ "<fo:block docx4j-pstyle=\"A\" break-before=\"page\">first</fo:block>"
				+ "</fo:table-cell></fo:table-row>"
				+ "<fo:table-row><fo:table-cell>"
				+ "<fo:block docx4j-pstyle=\"A\" break-before=\"page\">later</fo:block>"
				+ "</fo:table-cell></fo:table-row>"
				+ "</fo:table-body></fo:table>";
		String out = WordLayoutFixups.apply(flow("<fo:block docx4j-pstyle=\"A\">before</fo:block>" + table), 15);
		assertEquals("the opening break moves to the table, the later one goes", 1,
				count(out, "break-before=\"page\""));
		assertTrue("the break must be on the fo:table",
				out.indexOf("break-before=\"page\"") < out.indexOf("<fo:table-body"));
		assertTrue(out.indexOf("break-before=\"page\"") > out.indexOf(">before<"));
	}

	/**
	 * A borders/shading container (Containerization) is built from its first paragraph's
	 * properties, spacing included.  Space is combined by "larger of", so that normally
	 * costs nothing - but where contextual spacing zeroes the paragraph's space-after,
	 * the wrapper's copy puts the gap back.  Measured: a planner whose shaded cells
	 * carry w:contextualSpacing with 10pt of docDefaults space-after had every row 9.5pt
	 * too tall, and 37 Word pages came out as 43.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void containerWrapperFollowsItsParagraphsSpacing() {
		String wrapper = "<fo:block background-color=\"#eeeeee\" space-before=\"10pt\" space-after=\"10pt\">"
				+ "<fo:block docx4j-pstyle=\"A\" docx4j-contextual=\"1\" space-before=\"10pt\" space-after=\"10pt\">%s</fo:block>"
				+ "</fo:block>";
		String out = WordLayoutFixups.apply(flow(String.format(wrapper, "one") + String.format(wrapper, "two")), 15);

		int second = out.indexOf("<fo:block background-color", 1 + out.indexOf("<fo:block background-color"));
		String first = out.substring(out.indexOf("<fo:block background-color"), second);
		assertTrue("the wrapper keeps the first paragraph's space-before: " + first,
				first.contains("space-before=\"10pt\""));
		assertTrue("the wrapper must not keep a space-after the fixups removed: " + first,
				first.contains("space-after=\"0pt\""));
		String last = out.substring(second, out.indexOf("</fo:flow>"));
		assertTrue("nor a space-before: " + last, last.contains("space-before=\"0pt\""));
		assertTrue("but the last paragraph's space-after stands: " + last, last.contains("space-after=\"10pt\""));
	}

	// ------------------------------------------------------------------- empty cell

	/**
	 * An fo:table-cell must hold at least one block (content model
	 * marker* (%block;)+); FOP fails the whole export with "fo:table-cell is missing
	 * child elements" where it holds none.  A cell whose every paragraph is hidden text
	 * produces none - Word prints the row with the cell empty, its height coming from
	 * the other cells.  One document of a 103-document corpus has eleven such cells and
	 * lost its whole export to them.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void anEmptyCellGetsABlock() {
		String table = "<fo:table " + NS + "><fo:table-body><fo:table-row>"
				+ "<fo:table-cell><fo:block>hello</fo:block></fo:table-cell>"
				+ "<fo:table-cell display-align=\"center\" padding-left=\"2.03mm\"/>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		String out = WordLayoutFixups.apply(flow(table), 15);
		assertFalse("the empty cell is still empty: " + out, out.contains("padding-left=\"2.03mm\"/>"));
		assertEquals("one block per cell", 2, count(out, "<fo:block"));
	}

	@Test
	public void aCellHoldingOnlyAContainerIsLeftAlone() {
		String table = "<fo:table " + NS + "><fo:table-body><fo:table-row>"
				+ "<fo:table-cell><fo:block-container><fo:block>x</fo:block></fo:block-container></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		String out = WordLayoutFixups.apply(flow(table), 15);
		assertEquals("a block-container is a %block; nothing to add", 1, count(out, "<fo:block>"));
	}

	// ------------------------------------------------------------------- text boxes

	/** An absolutely positioned text box, as FOTextBoxes writes it before the fixups. */
	private static String textBox(String blocks) {
		return "<fo:block " + NS + " text-align=\"right\" start-indent=\"20pt\" docx4j-pstyle=\"A\">"
				+ "<fo:block-container docx4j-anchor=\"none\" docx4j-anchor-w=\"180pt\""
				+ " docx4j-anchor-h=\"30pt\" docx4j-anchor-x=\"100pt\" docx4j-anchor-col=\"451pt\""
				+ " docx4j-anchor-ml=\"72pt\" docx4j-anchor-y=\"para:90pt\">"
				+ blocks + "</fo:block-container></fo:block>";
	}

	/**
	 * Word lays a text box out from the box's own edges: its paragraphs inherit neither
	 * the anchoring paragraph's w:jc nor its indents.  Measured on a 222-page letter
	 * whose letterhead box is anchored in a right-aligned cell paragraph: Word starts
	 * all seven of its lines at x=346.0, where ours ran from 312.4 to 438.9.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void aTextBoxDoesNotInheritTheParagraphsAlignment() {
		String out = WordLayoutFixups.apply(flow(textBox("<fo:block>Service de l'informatique</fo:block>")), 15);
		int box = out.indexOf("absolute-position");
		assertTrue("the box was not positioned: " + out, box > 0);
		String container = out.substring(out.lastIndexOf("<fo:block-container", box), out.indexOf('>', box));
		assertTrue("the box must reset text-align: " + container, container.contains("text-align=\"start\""));
		// the box keeps its own inset as start-indent (the hand-written FO here declares
		// none, so it is 0pt); what must not survive is the paragraph's text-indent
		assertTrue("and the indents: " + container, container.contains("text-indent=\"0pt\""));
	}

	/**
	 * Word paginates nothing inside a text box.  FOP, given break-before="page" inside
	 * an absolutely positioned container, paints only the last container of a run of
	 * them: measured on three boxes in zero-height wrappers, only the third was drawn,
	 * and without the breaks all three were.  A 335-page mail merge of 2345 boxes, every
	 * paragraph carrying w:pageBreakBefore, came out with one line a page against Word's
	 * nine.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void aTextBoxIsNotPaginated() {
		String out = WordLayoutFixups.apply(flow(
				textBox("<fo:block break-before=\"page\" keep-with-next.within-page=\"always\">x</fo:block>")), 15);
		assertFalse("a page break inside a text box loses the box: " + out, out.contains("break-before"));
		// the wrapper outside the box keeps with its line (probe vml-box-page-top's K9); nothing inside does
		String inside = out.substring(out.indexOf("absolute-position"));
		assertFalse(out, inside.contains("keep-with-next"));
	}

	/** What fork CR-038's hooks are told, by the box's reference and the mode.  @since 17.3.6 */
	private static String withBoxHooks(boolean on, String href, String y, int mode) {
		String box = "<fo:block " + NS + " docx4j-pstyle=\"A\" space-before=\"18pt\">"
				+ "<fo:block-container docx4j-anchor=\"none\" docx4j-anchor-w=\"60pt\""
				+ " docx4j-anchor-h=\"30pt\" docx4j-anchor-x=\"29.4pt\" docx4j-anchor-col=\"451pt\""
				+ " docx4j-anchor-ml=\"72pt\" docx4j-anchor-y=\"" + y + "\" docx4j-anchor-href=\"" + href + "\">"
				+ "<fo:block>x</fo:block></fo:block-container>the line</fo:block>";
		WordLayoutFixups.boxAndTabHooksForTest = on;
		try {
			return WordLayoutFixups.apply(flow(box), mode);
		} finally {
			WordLayoutFixups.boxAndTabHooksForTest = null;
		}
	}

	@Test
	public void aBoxSaysWhatItsXIsRelativeTo() {
		final String COLUMN = "x-reference=\"column\"";
		assertTrue("margin, at any mode", withBoxHooks(true, "margin", "t:10pt", 12).contains(COLUMN));
		assertTrue("page, at any mode", withBoxHooks(true, "page", "t:10pt", 12).contains(COLUMN));
		assertTrue("text from mode 15", withBoxHooks(true, "text", "t:10pt", 15).contains(COLUMN));
		assertFalse("text below it moves with its line", withBoxHooks(true, "text", "t:10pt", 12).contains(COLUMN));
		assertFalse("not without the hook", withBoxHooks(false, "margin", "t:10pt", 15).contains(COLUMN));
	}

	@Test
	public void aBoxSaysTheSpaceItsTopStepsBackOver() {
		assertTrue(withBoxHooks(true, "text", "t:10pt", 15).contains("top-space=\"18pt\""));
		assertFalse("measured from after the space", withBoxHooks(true, "text", "p:10pt", 15).contains("top-space"));
		assertFalse("not without the hook", withBoxHooks(false, "text", "t:10pt", 15).contains("top-space"));
	}

	@Test
	public void aTabMayPassACellBelowMode15() {
		final String ROOT = "tab-past-cell=\"true\"";
		assertTrue(withBoxHooks(true, "text", "t:10pt", 12).contains(ROOT));
		assertFalse(withBoxHooks(true, "text", "t:10pt", 15).contains(ROOT));
		assertFalse("not without the hook", withBoxHooks(false, "text", "t:10pt", 12).contains(ROOT));
	}

	// ------------------------------------------------------------------- flow start

	/**
	 * HTML auto spacing (w:beforeAutospacing) is a margin, and a margin collapses out at
	 * the top of the body: measured on a document whose first paragraph carries it,
	 * every line of page 1 was exactly +14.0pt (Word 73.5 / 86.7 / 98.2, docx4j 87.5 /
	 * 100.7 / 112.2).  An explicit w:spacing w:before is honoured there - the
	 * spacing-page-top probe measured 36pt on the first paragraph of a document - so
	 * only the automatic value goes.
	 *
	 * @since 17.1.0
	 */
	@Test
	public void autoSpaceBeforeGoesAtTheStartOfAFlow() {
		String out = WordLayoutFixups.apply(flow(
				"<fo:block docx4j-pstyle=\"A\" docx4j-autospacing=\"ba\" space-before=\"14pt\" space-after=\"14pt\">one</fo:block>"
				+ "<fo:block docx4j-pstyle=\"A\" docx4j-autospacing=\"ba\" space-before=\"14pt\">two</fo:block>"), 15);
		String first = out.substring(out.indexOf("<fo:block", out.indexOf("<fo:flow")), out.indexOf(">one<"));
		assertTrue("auto space-before must go at the top of the flow: " + first,
				first.contains("space-before=\"0pt\""));
		assertFalse("and must not be retained: " + first, first.contains("conditionality"));
	}

	@Test
	public void anExplicitSpaceBeforeIsStillRetainedAtTheStartOfAFlow() {
		String out = WordLayoutFixups.apply(flow(
				"<fo:block docx4j-pstyle=\"A\" space-before=\"36pt\">one</fo:block>"), 15);
		assertTrue(out.contains("space-before.conditionality=\"retain\""));
	}

	// ------------------------------------------------------------------- floats

	private static final String MASTERS =
			"<fo:layout-master-set><fo:simple-page-master master-name=\"m\" page-width=\"595.3pt\""
			+ " page-height=\"841.9pt\" margin-left=\"85.05pt\" margin-right=\"85.05pt\">"
			+ "<fo:region-body column-count=\"1\" margin-left=\"0mm\" margin-right=\"0mm\"/>"
			+ "</fo:simple-page-master></fo:layout-master-set>";

	/** A whole page-sequence, so that the fixups can work out the measure (425.2pt). */
	private static String page(String blocks) {
		return "<fo:root " + NS + ">" + MASTERS
				+ "<fo:page-sequence master-reference=\"m\"><fo:flow flow-name=\"xsl-region-body\">"
				+ blocks + "</fo:flow></fo:page-sequence></fo:root>";
	}

	/** FOP renders a float holding an fo:table at flow level as nothing at all
	 *  (measured), so such a float is never moved there. */
	@Test
	public void aFloatHoldingATableIsNeverHoisted() {
		String out = WordLayoutFixups.apply(page(
				"<fo:block><fo:float float=\"left\"><fo:block>"
				+ "<fo:table width=\"460pt\"><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block>x</fo:block></fo:table-cell></fo:table-row></fo:table-body></fo:table>"
				+ "</fo:block></fo:float></fo:block>"
				+ "<fo:block><fo:inline><fo:block>y</fo:block></fo:inline></fo:block>"), 15);
		assertFalse("a float holding a table renders nothing at flow level: " + out,
				out.contains("<fo:flow flow-name=\"xsl-region-body\"><fo:float"));
	}

	/** Hoisting a float to flow level must never take it out of the cell, header or
	 *  footnote it belongs to - it would be painted somewhere else entirely. */
	@Test
	public void aFloatInACellIsNeverHoistedOutOfIt() {
		String out = WordLayoutFixups.apply(page(
				"<fo:table><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block><fo:float float=\"left\"><fo:block>f</fo:block></fo:float></fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>"
				+ "<fo:block><fo:inline><fo:block>y</fo:block></fo:inline></fo:block>"), 15);
		assertTrue("the float must stay inside the cell: " + out,
				out.indexOf("<fo:float") > out.indexOf("<fo:table-cell"));
		assertFalse(out.contains("<fo:flow flow-name=\"xsl-region-body\"><fo:float"));
	}

	// ------------------------------------------------------------ 17.1.0, b2-batch20

	/**
	 * A space leader (a tab, or the leader leadingWhitespaceLeader writes) and an
	 * anchored picture are not on the paragraph's line, so a paragraph which also holds
	 * one inline picture is still a picture-only line.  Measured: a body paragraph of
	 * [anchored 62.25pt logo][1.7pt tab][inline 25.5pt logo] has Word's first baseline
	 * 25.5pt below the top margin, where ours was 29.2 - the picture plus the run's
	 * descent and line gap.
	 */
	@Test
	public void aTabAndAnAnchoredPictureDoNotSpoilAPictureOnlyLine() {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		String in = flow("<fo:block docx4j-pstyle=\"\" line-height=\"10.349pt\">"
				+ "<fo:external-graphic docx4j-anchor=\"none\" content-height=\"62.25pt\" content-width=\"40pt\" src=\"a.png\"/>"
				+ "<fo:leader leader-pattern=\"space\" leader-length=\"1.7pt\"/>"
				+ "<fo:inline id=\"bm\"/>"
				+ "<fo:inline font-size=\"13.0pt\"><fo:external-graphic content-height=\"25.5pt\" content-width=\"123.13pt\" src=\"b.jpeg\"/></fo:inline>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("the inline picture must size the line: " + out, out.contains("line-box=\"25.5pt\""));
	}

	/** A picture-only paragraph whose trailing tabs wrap past the column: the wrapped tabs go to a line of their own
	 *  with the paragraph's text line metrics and its space after; the picture line keeps the picture's (corpus ndb
	 *  d5f6c20be1: Word's paragraph a picture line and a text line, docx4j's two picture lines, the page 61.9pt low).
	 *  With one tab, which reaches its stop, nothing is split.  @since 17.3.9 */
	@Test
	public void trailingTabsThatWrapPastAPictureLineAreATextLine() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume();
		String para = "<fo:block docx4j-pstyle=\"\" line-height=\"18.513pt\" docx4j-linebox=\"16.099pt\""
				+ " docx4j-baseline=\"13.07pt\" docx4j-linerule=\"auto\" docx4j-linemultiple=\"1.15\" space-after=\"10pt\""
				+ " docx4j-tabs=\"\" docx4j-tab-default=\"720\" docx4j-tab-ind=\"0:0\" font-size=\"14pt\">"
				+ "<fo:inline><fo:leader leader-pattern=\"space\" leader-length=\"36pt\"/></fo:inline>"
				+ "<fo:inline><fo:external-graphic content-height=\"78pt\" content-width=\"150pt\" src=\"a.png\"/></fo:inline>"
				+ "<fo:inline><fo:external-graphic content-height=\"74.25pt\" content-width=\"204pt\" src=\"b.png\"/></fo:inline>"
				+ "%s</fo:block>";
		String tab = "<fo:inline><fo:leader leader-length=\"0pt\" leader-pattern=\"space\" docx4j-tab=\"1\"/></fo:inline>";
		org.w3c.dom.Document d = parse(WordLayoutFixups.apply(page(String.format(para, tab + tab)), 15));
		org.w3c.dom.NodeList blocks = d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		assertEquals("the picture line and the tab's line", 2, blocks.getLength());
		org.w3c.dom.Element pictures = (org.w3c.dom.Element) blocks.item(0), tabs = (org.w3c.dom.Element) blocks.item(1);
		assertEquals("78pt", pictures.getAttribute("docx4j:line-box"));
		assertEquals("", pictures.getAttribute("space-after"));
		assertEquals(2, pictures.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "external-graphic").getLength());
		assertEquals("16.099pt", tabs.getAttribute("docx4j:line-box"));
		assertEquals("18.513pt", tabs.getAttribute("line-height"));
		assertEquals("10pt", tabs.getAttribute("space-after"));
		assertEquals("always", tabs.getAttribute("keep-with-previous.within-page"));
		assertEquals("the second tab, which can't reach a stop", 1,
				tabs.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "leader").getLength());
		d = parse(WordLayoutFixups.apply(page(String.format(para, tab)), 15));
		assertEquals("one tab reaches its stop (396): one line", 1,
				d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block").getLength());
	}

	/** A dot leader does paint, so it still disqualifies the line. */
	@Test
	public void aDotLeaderStillDisqualifiesAPictureLine() {
		String in = flow("<fo:block docx4j-pstyle=\"\" line-height=\"10.349pt\">"
				+ "<fo:leader leader-pattern=\"dots\" leader-length=\"20pt\"/>"
				+ "<fo:external-graphic content-height=\"25.5pt\" content-width=\"123pt\" src=\"b.jpeg\"/>"
				+ "</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertFalse("a painting leader is on the line: " + out, out.contains("line-box=\"25.5pt\""));
	}

	/**
	 * letter-spacing is inherited, so the per-font inline's value (w:w character
	 * scaling) must be the sum of it and the run's own (w:spacing), not a replacement.
	 * Measured: a run of w:w="94" plus a w:spacing of -0.2pt ran 8.1pt long over a
	 * 38-character line.
	 */
	@Test
	public void letterSpacingOfNestedInlinesIsCumulative() {
		String in = flow("<fo:block docx4j-pstyle=\"\"><fo:inline letter-spacing=\"-0.2pt\">"
				+ "<fo:inline docx4j-font=\"Arial\" docx4j-scaled-spacing=\"1\""
				+ " letter-spacing=\"-0.244pt\">All</fo:inline>"
				+ "</fo:inline></fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("the two must combine: " + out, out.contains("letter-spacing=\"-0.444pt\""));
		assertFalse("the hint must be stripped: " + out, out.contains("docx4j-scaled-spacing"));

		// but a value the exporter repeats on a nested inline (the same w:spacing, no
		// w:w) carries no mark and must not be added to itself
		String same = flow("<fo:block docx4j-pstyle=\"\"><fo:inline letter-spacing=\"0.2pt\">"
				+ "<fo:inline docx4j-font=\"Arial\" letter-spacing=\"0.2pt\">All</fo:inline>"
				+ "</fo:inline></fo:block>");
		String outSame = WordLayoutFixups.apply(same, 15);
		assertFalse("an unmarked nested value must be left alone: " + outSame,
				outSame.contains("letter-spacing=\"0.4pt\""));
	}

	/**
	 * The same rule for a measured width factor (WidthFactors, CR-001 batch 42 item 3):
	 * it reaches the FO as the same marked letter-spacing that w:w does, so a Calibri
	 * Light run which also carries a w:spacing must end up with the sum.
	 */
	@Test
	public void aWidthFactorsLetterSpacingIsAddedToTheRunsOwnSpacing() {
		String in = flow("<fo:block docx4j-pstyle=\"\"><fo:inline letter-spacing=\"0.5pt\">"
				+ "<fo:inline docx4j-font=\"Calibri Light\" docx4j-scaled-spacing=\"1\""
				+ " letter-spacing=\"-0.069pt\">The quick brown fox</fo:inline>"
				+ "</fo:inline></fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("0.5 + (-0.069) = 0.431: " + out, out.contains("letter-spacing=\"0.431pt\""));
		assertFalse("the hint must be stripped: " + out, out.contains("docx4j-scaled-spacing"));
	}

	/** Word applies the first paragraph's space-before at the top of a header or
	 *  footer, where XSL-FO's default conditionality discards it. */
	@Test
	public void headerKeepsSpaceBeforeAtItsStart() {
		String in = "<fo:root " + NS + "><fo:page-sequence>"
				+ "<fo:static-content flow-name=\"xsl-region-before\">"
				+ "<fo:block space-before=\"3.3pt\" space-after=\"6pt\">Gezin</fo:block>"
				+ "</fo:static-content>"
				+ "<fo:flow flow-name=\"xsl-region-body\"><fo:block>b</fo:block></fo:flow>"
				+ "</fo:page-sequence></fo:root>";
		String out = WordLayoutFixups.apply(in, 15);
		assertEquals("space-before must be retained at the header's start", 1,
				count(out, "space-before.conditionality=\"retain\""));
		assertEquals(1, count(out, "space-after.conditionality=\"retain\""));
	}

	/** Two paragraphs which state no w:pStyle are both of the default style, so
	 *  w:contextualSpacing pairs them (the hint is "" for such a paragraph). */
	@Test
	public void contextualSpacingPairsTwoDefaultStyleParagraphs() {
		String in = flow("<fo:block docx4j-pstyle=\"\" docx4j-contextual=\"1\" space-after=\"10pt\">one</fo:block>"
				+ "<fo:block docx4j-pstyle=\"\" docx4j-contextual=\"1\" space-before=\"10pt\">two</fo:block>");
		String out = WordLayoutFixups.apply(in, 15);
		int one = out.indexOf(">one<"), two = out.indexOf(">two<");
		assertTrue("one: after suppressed", out.substring(out.lastIndexOf("<fo:block", one), one).contains("space-after=\"0pt\""));
		assertTrue("two: before suppressed", out.substring(out.lastIndexOf("<fo:block", two), two).contains("space-before=\"0pt\""));
	}

	/**
	 * A line holding only a line break is its run's height (round tier2, t2b01 and t2b02: BreakAndSpaceOnlyLinesPdfTest):
	 * the second of two contiguous breaks takes the paragraph's line-height scaled by its run's size; and where the
	 * break clears floats (w:clear="all"), so that its block goes and the paragraph is split there, the paragraph's
	 * own line takes that height and the continuation keeps the paragraph's (corpus real3 11257: an 11pt line and
	 * the 12pt mark's, where 17.3.9's first build drew two 12pt lines).
	 * @since 17.3.9
	 */
	@Test
	public void aLineHoldingOnlyABreakIsItsRunsHeight() {
		String para = "<fo:block docx4j-pstyle=\"\" docx4j-linerule=\"auto\" font-size=\"12pt\" line-height=\"20pt\">%s</fo:block>";
		String two = String.format(para, "text<fo:inline font-size=\"6pt\">"
				+ "<fo:block linefeed-treatment=\"preserve\" line-height=\"0pt\">\n</fo:block>"
				+ "<fo:block linefeed-treatment=\"preserve\">\n</fo:block></fo:inline>more");
		String out = WordLayoutFixups.apply(flow(two), 15);
		assertTrue("the second break's line is a 6pt run's, half the paragraph's: " + out, out.contains("line-height=\"10pt\""));
		assertTrue("the first break still adds nothing: " + out, out.contains("line-height=\"0pt\""));

		String clearing = String.format(para, "<fo:inline font-size=\"6pt\">"
				+ "<fo:block linefeed-treatment=\"preserve\" docx4j-break-clear=\"all\">\n</fo:block></fo:inline>\u00A0");
		out = WordLayoutFixups.apply(flow(clearing), 15);
		int rest = out.indexOf("clear=\"both\"");
		assertTrue("split at the clearing break: " + out, rest > 0);
		String first = out.substring(0, out.lastIndexOf("<fo:block", rest));
		String second = out.substring(out.lastIndexOf("<fo:block", rest));
		assertTrue("the break's line, the paragraph's now, is its run's: " + out, first.contains("line-height=\"10pt\""));
		assertTrue("the line after it is the paragraph's own: " + out, second.contains("line-height=\"20pt\""));
	}

	/**
	 * w:contextualSpacing pairs paragraphs in document order through a table's cells (round tier2, t2c01 to
	 * t2c05): the paragraph before a table with the first cell's first, a cell's last with the next cell's
	 * first, and the paragraphs either side of a table not with each other.
	 * @since 17.3.9
	 */
	@Test
	public void contextualSpacingThroughATablesCells() {
		String p = "<fo:block docx4j-pstyle=\"%s\" docx4j-contextual=\"1\" space-before=\"10pt\" space-after=\"10pt\">%s</fo:block>";
		String cell = "<fo:table-cell>" + p + p + "</fo:table-cell>";
		String table = "<fo:block><fo:table><fo:table-body>"
				+ "<fo:table-row>" + String.format(cell, "C", "r1c1a", "C", "r1c1b") + String.format(cell, "C", "r1c2a", "C", "r1c2b") + "</fo:table-row>"
				+ "<fo:table-row>" + String.format(cell, "C", "r2c1a", "C", "r2c1b") + String.format(cell, "C", "r2c2a", "C", "r2c2b") + "</fo:table-row>"
				+ "</fo:table-body></fo:table></fo:block>";
		// t2c01: all of one style
		String out = WordLayoutFixups.apply(flow(String.format(p, "C", "before") + table + String.format(p, "C", "after")), 15);
		assertEquals("before", "10pt/0pt", spaces(out, "before"));
		assertEquals("r1c1a", "0pt/0pt", spaces(out, "r1c1a"));
		assertEquals("r1c1b", "0pt/0pt", spaces(out, "r1c1b"));
		assertEquals("r1c2a", "0pt/0pt", spaces(out, "r1c2a"));
		assertEquals("r1c2b: the row's end mark follows", "0pt/10pt", spaces(out, "r1c2b"));
		assertEquals("r2c1a: the row's end mark precedes", "10pt/0pt", spaces(out, "r2c1a"));
		assertEquals("r2c2a", "0pt/0pt", spaces(out, "r2c2a"));
		assertEquals("r2c2b", "0pt/10pt", spaces(out, "r2c2b"));
		assertEquals("after", "10pt/10pt", spaces(out, "after"));
		// t2c05 (and t2c04, the styles the other way round): another style outside
		out = WordLayoutFixups.apply(flow(String.format(p, "B", "before") + table + String.format(p, "B", "after")), 15);
		assertEquals("before", "10pt/10pt", spaces(out, "before"));
		assertEquals("r1c1a", "10pt/0pt", spaces(out, "r1c1a"));
		assertEquals("r1c2a", "0pt/0pt", spaces(out, "r1c2a"));
		assertEquals("after: not the neighbour of the paragraph before the table", "10pt/10pt", spaces(out, "after"));
	}

	/** "space-before/space-after" of the block holding this text */
	private static String spaces(String fo, String text) {
		int t = fo.indexOf(">" + text + "<");
		String tag = fo.substring(fo.lastIndexOf("<fo:block", t), t);
		java.util.regex.Matcher b = java.util.regex.Pattern.compile("space-before=\"([^\"]*)\"").matcher(tag);
		java.util.regex.Matcher a = java.util.regex.Pattern.compile("space-after=\"([^\"]*)\"").matcher(tag);
		return (b.find() ? b.group(1) : "") + "/" + (a.find() ? a.group(1) : "");
	}

	/**
	 * A table row's end mark is a paragraph of the style Normal, the neighbour of the row's last paragraph
	 * (17.3.9; until then a cell's edges cancelled the space of the cell's only paragraph, whatever its style).
	 * A contextual paragraph of the default style loses its space after there - measured, a planner's rows of
	 * single Normal paragraphs at Word's 10.1pt pitch - and one of another style keeps it: measured, Word's row
	 * pitch 25.0pt where cells end in a List Paragraph, against the 19.9 suppressing it gave, and round tier2's
	 * t2c01.
	 */
	@Test
	public void contextualSpacingAtARowsEndMark() {
		String one = "<fo:table><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block docx4j-pstyle=\"%s\" %s docx4j-contextual=\"1\" space-before=\"10pt\" space-after=\"10pt\">only</fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>";
		String outOne = WordLayoutFixups.apply(flow(String.format(one, "", "")), 15);
		assertTrue("a contextual paragraph of the default style loses its space after: " + outOne,
				outOne.contains("space-after=\"0pt\""));
		outOne = WordLayoutFixups.apply(flow(String.format(one, "Normal", "docx4j-pstyle-default=\"1\" docx4j-pstyle-normal=\"1\"")), 15);
		assertTrue("Normal stated: " + outOne, outOne.contains("space-after=\"0pt\""));
		assertFalse("the hints are taken off: " + outOne, outOne.contains("docx4j-pstyle-"));
		// the mark is Normal, not the default paragraph style (round tier2rm, rm04 and rm05)
		outOne = WordLayoutFixups.apply(flow(String.format(one, "", "docx4j-pstyle-normal=\"0\"")), 15);
		assertTrue("of a default style which is not Normal: " + outOne, outOne.contains("space-after=\"10pt\""));
		outOne = WordLayoutFixups.apply(flow(String.format(one, "Normal", "docx4j-pstyle-normal=\"1\"")), 15);
		assertTrue("Normal, which is not the default style: " + outOne, outOne.contains("space-after=\"0pt\""));
		outOne = WordLayoutFixups.apply(flow(String.format(one, "L", "")), 15);
		assertTrue("one of another style keeps it: " + outOne, outOne.contains("space-after=\"10pt\""));

		String many = "<fo:table><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block docx4j-pstyle=\"L\" docx4j-contextual=\"1\" space-before=\"10pt\" space-after=\"10pt\">a</fo:block>"
				+ "<fo:block docx4j-pstyle=\"L\" docx4j-contextual=\"1\" space-before=\"10pt\" space-after=\"10pt\">b</fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>";
		String outMany = WordLayoutFixups.apply(flow(many), 15);
		int b = outMany.indexOf(">b<");
		String last = outMany.substring(outMany.lastIndexOf("<fo:block", b), b);
		assertTrue("the last of several keeps its space-after: " + last,
				last.contains("space-after=\"10pt\""));
	}

	/** A row of one cell paragraph, which w:keepLines marks keep-together, in a row
	 *  w:cantSplit marks the same. */
	private static String cellParagraphRow() {
		return flow("<fo:table><fo:table-body>"
				+ "<fo:table-row keep-together.within-page=\"always\"><fo:table-cell>"
				+ "<fo:block docx4j-pstyle=\"\" keep-together.within-page=\"always\">two lines</fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>");
	}

	/**
	 * Below compatibility mode 15 Word divides a row inside a cell paragraph at any line
	 * (table-rowsplit-3: modes 11, 12 and 14 split 1+1, 1+2 and 2+1 with widow control
	 * on and with w:keepLines), so the cell gets widows and orphans of 1 and its
	 * paragraphs lose keep-together; w:cantSplit's keep on the row stays.  @since 17.3.1
	 */
	@Test
	public void cellParagraphsSplitBelowMode15() {
		String out = WordLayoutFixups.apply(cellParagraphRow(), 14);
		assertTrue("paragraph widows", out.matches("(?s).*<fo:block[^>]*widows=\"1\".*"));
		assertTrue("paragraph orphans", out.matches("(?s).*<fo:block[^>]*orphans=\"1\".*"));
		assertFalse("keepLines kept on the cell paragraph",
				out.matches("(?s).*<fo:block[^>]*keep-together.within-page.*"));
		assertTrue("cantSplit lost from the row",
				out.matches("(?s).*<fo:table-row[^>]*keep-together.within-page=\"always\".*"));
	}

	/** Not inside a container (a cell clipped to an exact row height, a turned cell),
	 *  which cannot be divided across pages anyway.  @since 17.3.1 */
	@Test
	public void cellParagraphsInAContainerKeepTheirWidows() {
		String in = flow("<fo:table><fo:table-body><fo:table-row><fo:table-cell>"
				+ "<fo:block-container block-progression-dimension=\"12pt\" overflow=\"hidden\">"
				+ "<fo:block docx4j-pstyle=\"\">clipped</fo:block></fo:block-container>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table>");
		assertFalse(WordLayoutFixups.apply(in, 14).contains("widows"));
	}

	/** ...and from mode 15 they hold the paragraph together as Word does.  @since 17.3.1 */
	@Test
	public void cellParagraphsKeepTogetherFromMode15() {
		String out = WordLayoutFixups.apply(cellParagraphRow(), 15);
		assertFalse(out.contains("widows=\"1\""));
		assertTrue(out.matches("(?s).*<fo:block[^>]*keep-together.within-page=\"always\".*"));
	}

	/**
	 * An explicit start-indent in a text box is measured from the box's text area, as
	 * Word measures it (textbox-inset-stroke-list): moved in by the box's start inset;
	 * body-start() and the inherited start are left alone.  @since 17.3.1
	 */
	@Test
	public void textBoxStartIndentsAddTheInset() {
		String in = flow("<fo:block-container start-indent=\"8.7pt\" docx4j-textbox-start=\"8.7pt\">"
				+ "<fo:block docx4j-pstyle=\"\">plain</fo:block>"
				+ "<fo:list-block start-indent=\"0in\" provisional-distance-between-starts=\"18pt\">"
				+ "<fo:list-item><fo:list-item-label end-indent=\"label-end()\"><fo:block>1.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body start-indent=\"body-start()\"><fo:block>item</fo:block></fo:list-item-body>"
				+ "</fo:list-item></fo:list-block>"
				+ "<fo:block docx4j-pstyle=\"\" start-indent=\"36pt\">indented</fo:block>"
				+ "</fo:block-container>");
		String out = WordLayoutFixups.apply(in, 15);
		assertTrue("list-block", out.matches("(?s).*<fo:list-block[^>]*start-indent=\"8.7pt\".*"));
		assertTrue("indented paragraph", out.contains("start-indent=\"44.7pt\""));
		assertTrue("body-start() changed", out.contains("start-indent=\"body-start()\""));
		assertFalse("hint left", out.contains("docx4j-textbox-start"));
	}

	// ------------------------------------------------- CR-032 phase 5: fop/CR-024's obstacles

	/** On the obstacles renderer (without the line segments), the fixups' output; the switches restored after. */
	private static String withObstacles(boolean on, String fo) {
		return withObstacles(on, false, fo);
	}

	/** On the obstacles renderer, with or without fork CR-024 phase B's line segments. */
	private static String withObstacles(boolean on, boolean segments, String fo) {
		Boolean wasOn = WordLayoutFixups.obstaclesForTest, wasSegments = WordLayoutFixups.lineSegmentsForTest;
		Boolean wasKeep = WordLayoutFixups.keepOnPageForTest;
		WordLayoutFixups.obstaclesForTest = on;
		WordLayoutFixups.lineSegmentsForTest = segments;
		// these are the paths without fop/CR-100's keep-on-page, whichever renderer is on the classpath (withKeepOnPage)
		WordLayoutFixups.keepOnPageForTest = false;
		try {
			return WordLayoutFixups.apply(fo, 15);
		} finally {
			WordLayoutFixups.obstaclesForTest = wasOn;
			WordLayoutFixups.lineSegmentsForTest = wasSegments;
			WordLayoutFixups.keepOnPageForTest = wasKeep;
		}
	}

	/**
	 * A picture anchored in its paragraph and wrapped square on both sides, on the fork's line segments (CR-024
	 * phase B): an obstacle where Word puts it, at its offset from the paragraph, which the band's lines wrap round
	 * on both sides (Word's text on both sides of an object: CR-080-notes/bothsides-findings.md), its rectangle grown
	 * by its distances; not a side float.  @since 17.3.7
	 */
	@Test
	public void aParagraphAnchoredPictureWithTextOnBothSidesIsAnObstacleOnLineSegments() {
		String out = withObstacles(true, true, flow(anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"both\"")));
		assertTrue(out, out.contains("absolute-position=\"absolute\""));
		assertTrue(out, out.contains("top=\"12pt\""));
		assertTrue(out, out.contains("left=\"169pt\""));
		assertTrue(out, out.contains("fox:wrap=\"square\""));
		assertTrue(out, out.contains("fox:wrap-sides=\"both\""));
		assertTrue("before after start end", out.contains("fox:wrap-distances=\"0pt 0pt 9pt 9pt\""));
		assertFalse(out, out.contains("<fo:float"));
		assertFalse("hints stripped", out.contains("docx4j-anchor"));
		// no wrapText (bothSides, the schema's default) is the same
		assertTrue(withObstacles(true, true, flow(anchored("square", "169", "p:12", SQUARE))).contains("fox:wrap-sides=\"both\""));
	}

	private static final String SQUARE = " docx4j-anchor-wrap=\"square\"";

	// ------------------------------------------- fop/CR-050: anchored drawings placed as Word places them

	/** On the obstacles renderer with line segments, with or without fop/CR-050's anchored bands. */
	private static String withAnchoredBand(boolean on, String fo) {
		Boolean was = WordLayoutFixups.anchoredBandForTest;
		WordLayoutFixups.anchoredBandForTest = on;
		try {
			return withObstacles(true, true, fo);
		} finally {
			WordLayoutFixups.anchoredBandForTest = was;
		}
	}

	private static final String TOP_AND_BOTTOM = " docx4j-anchor-wrap=\"topAndBottom\"";

	/**
	 * On fop/CR-050's renderer a picture anchored in its paragraph and wrapped top and bottom is an obstacle at its
	 * offset, whatever the offset, marked as a band Word places (CR-001 section 6.6 items 78 and 79): an05's -30pt,
	 * which without the capability is placed by docx4j's own rules; the clamp is its stated effect top, not distT (c04).
	 */
	@Test
	public void aParagraphAnchoredTopAndBottomPictureIsAMarkedBand() {
		WordLayoutOn.assume();
		String fo = flow(anchored("topAndBottom", "0", "p:-30", TOP_AND_BOTTOM + " docx4j-anchor-effect=\"0 6 0 0\""));
		String out = withAnchoredBand(true, fo);
		assertTrue(out, out.contains("absolute-position=\"absolute\""));
		assertTrue(out, out.contains("top=\"-30pt\""));
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(out, out.contains("docx4j:anchored-band=\"word\""));
		assertTrue("the stated effect top, not distT (9)", out.contains("docx4j:top-clamp=\"6pt\""));
		assertFalse("hints stripped", out.contains("docx4j-anchor"));
		assertFalse("without the capability", withAnchoredBand(false, fo).contains("anchored-band"));
		// a negative stated top clamps at 0
		String neg = withAnchoredBand(true, flow(anchored("topAndBottom", "0", "p:0", TOP_AND_BOTTOM + " docx4j-anchor-effect=\"0 -4 0 0\"")));
		assertTrue(neg, neg.contains("docx4j:top-clamp=\"0pt\""));
	}

	/** allowOverlap="0" on its anchor is written on the band (fop/CR-050 section 16); nothing where it may overlap. */
	@Test
	public void aMarkedBandSaysWhereItsAnchorAllowsNoOverlap() {
		WordLayoutOn.assume();
		String out = withAnchoredBand(true, flow(anchored("topAndBottom", "0", "p:0", TOP_AND_BOTTOM + " docx4j-anchor-overlap=\"0\"")));
		assertTrue(out, out.contains("docx4j:allow-overlap=\"0\""));
		assertFalse("hint stripped", out.contains("docx4j-anchor-overlap"));
		assertFalse(withAnchoredBand(true, flow(anchored("topAndBottom", "0", "p:0", TOP_AND_BOTTOM))).contains("allow-overlap"));
		String page = withAnchoredBand(true, flow(anchored("topAndBottom", "0", "page:200", TOP_AND_BOTTOM + " docx4j-anchor-overlap=\"0\"")));
		assertTrue("page-relative too: " + page, page.contains("docx4j:allow-overlap=\"0\""));
		String off = withAnchoredBand(false, flow(anchored("topAndBottom", "0", "p:0", TOP_AND_BOTTOM + " docx4j-anchor-overlap=\"0\"")));
		assertFalse("without the capability: " + off, off.contains("allow-overlap"));
	}

	/** Square on both sides, on line segments, is marked too, keeping its square wrap; one side only is not. */
	@Test
	public void aParagraphAnchoredSquarePictureOnBothSidesIsAMarkedBand() {
		WordLayoutOn.assume();
		String out = withAnchoredBand(true, flow(anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"both\"")));
		assertTrue(out, out.contains("fox:wrap=\"square\""));
		assertTrue(out, out.contains("fox:wrap-sides=\"both\""));
		assertTrue(out, out.contains("docx4j:anchored-band=\"word\""));
		assertTrue(out, out.contains("docx4j:top-clamp=\"0pt\""));
		String left = withAnchoredBand(true, flow(anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"left\"")));
		assertFalse(left, left.contains("anchored-band"));
	}

	/** A page-relative band is marked without a clamp: Word places it where it says (an04). */
	@Test
	public void aPageAnchoredTopAndBottomPictureIsMarkedWithoutAClamp() {
		WordLayoutOn.assume();
		String out = withAnchoredBand(true, flow(anchored("topAndBottom", "0", "page:200", TOP_AND_BOTTOM)));
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(out, out.contains("docx4j:anchored-band=\"word\""));
		assertFalse(out, out.contains("top-clamp"));
	}

	/** Two drawings in a paragraph keep their document order, which the fork places them in (c08). */
	@Test
	public void aParagraphsMarkedBandsKeepDocumentOrder() {
		WordLayoutOn.assume();
		String two = "<fo:block docx4j-pstyle=\"\"><fo:inline>text</fo:inline>"
				+ "<fo:inline><fo:external-graphic src=\"first.png\" content-width=\"113px\" content-height=\"85px\""
				+ " docx4j-anchor=\"topAndBottom\" docx4j-anchor-w=\"113.39\" docx4j-anchor-h=\"85.04\" docx4j-anchor-x=\"0\""
				+ " docx4j-anchor-y=\"p:0\" docx4j-anchor-dist=\"0 0 0 0\" docx4j-anchor-col=\"451.3\" docx4j-anchor-ml=\"72\""
				+ TOP_AND_BOTTOM + "/></fo:inline>"
				+ "<fo:inline><fo:external-graphic src=\"between.png\" content-width=\"113px\" content-height=\"85px\""
				+ " docx4j-anchor=\"none\" docx4j-anchor-w=\"113.39\" docx4j-anchor-h=\"85.04\" docx4j-anchor-x=\"120\""
				+ " docx4j-anchor-y=\"p:40\" docx4j-anchor-dist=\"0 0 0 0\" docx4j-anchor-col=\"451.3\" docx4j-anchor-ml=\"72\"/></fo:inline>"
				+ "<fo:inline><fo:external-graphic src=\"second.png\" content-width=\"113px\" content-height=\"85px\""
				+ " docx4j-anchor=\"topAndBottom\" docx4j-anchor-w=\"113.39\" docx4j-anchor-h=\"85.04\" docx4j-anchor-x=\"240\""
				+ " docx4j-anchor-y=\"p:150\" docx4j-anchor-dist=\"0 0 0 0\" docx4j-anchor-col=\"451.3\" docx4j-anchor-ml=\"72\""
				+ TOP_AND_BOTTOM + "/></fo:inline></fo:block>";
		String out = withAnchoredBand(true, flow(two));
		assertEquals(out, 2, count(out, "docx4j:anchored-band=\"word\""));
		assertTrue("document order", out.indexOf("first.png") < out.indexOf("second.png"));
		assertTrue("the unmarked one placed too: " + out, out.contains("between.png"));
		assertTrue("both before the text", out.indexOf("second.png") < out.indexOf(">text<"));
	}

	/** A text box wrapped top and bottom is the obstacle at any offset on the capability, its band grown by its stated
	 *  effect extent above and below, clamped by its effect top (an09). */
	@Test
	public void aTopAndBottomBoxIsAMarkedBandWithItsEffectExtent() {
		WordLayoutOn.assume();
		String box = tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0").replace("docx4j-anchor-dist=",
				"docx4j-anchor-effect=\"0 20 0 4\" docx4j-anchor-dist=");
		String out = withAnchoredBand(true, flow(box));
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue("its effect top and bottom in the band", out.contains("fox:wrap-distances=\"23.85pt 0.15pt 0pt 0pt\""));
		assertTrue(out, out.contains("docx4j:anchored-band=\"word\""));
		assertTrue(out, out.contains("docx4j:top-clamp=\"20pt\""));
		assertFalse(out, out.contains("allow-overlap"));
		// allowOverlap="0" on its anchor is written on the box's band too
		String no = withAnchoredBand(true, flow(box.replace("docx4j-anchor-dist=", "docx4j-anchor-overlap=\"0\" docx4j-anchor-dist=")));
		assertTrue(no, no.contains("docx4j:allow-overlap=\"0\""));
		// without the capability, in its first line it reserves its height as before (p4a-20)
		assertFalse(withAnchoredBand(false, flow(box)).contains("fox:wrap"));
	}

	/** Not in a list item, where the fork's obstacles do not reach. */
	@Test
	public void aDrawingInAListItemIsNotMarked() {
		WordLayoutOn.assume();
		String out = withAnchoredBand(true, flow("<fo:list-block><fo:list-item><fo:list-item-label><fo:block/>"
				+ "</fo:list-item-label><fo:list-item-body>"
				+ anchored("topAndBottom", "0", "p:0", TOP_AND_BOTTOM) + "</fo:list-item-body></fo:list-item></fo:list-block>"));
		assertFalse(out, out.contains("anchored-band"));
		String page = withAnchoredBand(true, flow("<fo:list-block><fo:list-item><fo:list-item-label><fo:block/>"
				+ "</fo:list-item-label><fo:list-item-body>"
				+ anchored("topAndBottom", "0", "page:200", TOP_AND_BOTTOM) + "</fo:list-item-body></fo:list-item></fo:list-block>"));
		assertFalse("page-relative too: " + page, page.contains("anchored-band"));
	}

	// ------------------------------------------- CR-086 phase 4a: wrapped top and bottom (findings section 13)

	/** A text box wrapped as kind says, w wide and 100pt high, at y, in a paragraph of 13.44pt lines, with its inset as
	 *  FOTextBoxes.createContainer gives it (7.45pt in, 3.85pt down), then a paragraph after it */
	private static String tabBox(String kind, String w, String y, String dist) {
		return "<fo:block docx4j-pstyle=\"\" line-height=\"13.44pt\"><fo:inline>anchor</fo:inline>"
				+ "<fo:block-container docx4j-anchor=\"" + kind + "\" docx4j-anchor-w=\"" + w + "pt\" docx4j-anchor-h=\"100pt\""
				+ " docx4j-anchor-x=\"0pt\" docx4j-anchor-col=\"451.3pt\" docx4j-anchor-ml=\"72pt\" docx4j-anchor-y=\"" + y + "\""
				+ " docx4j-anchor-dist=\"" + dist + "\" start-indent=\"7.45pt\" padding-top=\"3.85pt\" padding-bottom=\"3.85pt\""
				+ " height=\"92.3pt\"><fo:block>box</fo:block></fo:block-container></fo:block><fo:block>after</fo:block>";
	}

	/** The container that holds the box (the box's parent), as the fixups' output has it */
	private static String holderOf(String out) {
		int box = out.indexOf("<fo:block>box");
		int open = out.lastIndexOf("<fo:block-container", out.lastIndexOf("<fo:block-container", box) - 1);
		return out.substring(open, out.indexOf('>', open) + 1);
	}

	/**
	 * Wrapped top and bottom and below its paragraph's first line, on the fork's obstacles a box is positioned where
	 * Word puts it and the lines that meet it go below it: Word keeps the anchor's line and the next above a box 30pt
	 * down (p4a-21).  The obstacle is the container from its content edge, so the band is asked for the top inset higher
	 * and the top inset shorter: its edges the box's border's (p4a-21's lines 3.1pt low without).
	 */
	@Test
	public void aTopAndBottomBoxBelowItsFirstLineIsAnObstacle() {
		String out = withObstacles(true, flow(tabBox("topAndBottom", "451.3", "t:30pt", "9 9 0 0")));
		assertTrue(out, out.contains("absolute-position=\"absolute\""));
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(out, out.contains("fox:wrap-distances=\"3.85pt -3.85pt 0pt 0pt\""));
		assertTrue(out, out.contains("top=\"33.85pt\""));
		assertFalse("reserved too", holderOf(out).contains("height=\"130pt\""));
		// its distances grow the band (p4a-47: 12pt above and below)
		String dist = withObstacles(true, flow(tabBox("topAndBottom", "451.3", "t:30pt", "9 9 12 12")));
		assertTrue(dist, dist.contains("fox:wrap-distances=\"15.85pt 8.15pt 0pt 0pt\""));
		// relative to the page too (p4a-26), fixed
		String page = withObstacles(true, flow(tabBox("topAndBottom", "451.3", "page:400pt", "9 9 0 0")));
		assertTrue(page, page.contains("absolute-position=\"fixed\""));
		assertTrue(page, page.contains("fox:wrap=\"top-and-bottom\""));
	}

	/**
	 * Where the band begins within the anchor's first line, that line and every one after go below it: the box
	 * reserves its height at the paragraph's top, positioned in the reservation where Word draws it.  On an obstacle
	 * the fork moved the box's holder, and the box, below its own band (p4a-20: 100pt low).
	 */
	@Test
	public void aTopAndBottomBoxInItsFirstLineReservesItsHeight() {
		String out = withObstacles(true, flow(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0")));
		assertFalse(out, out.contains("fox:wrap"));
		assertTrue(out, holderOf(out).contains("height=\"100pt\""));
		assertTrue(out, out.contains("top=\"3.85pt\""));
	}

	/**
	 * Without the obstacles a box wrapped top and bottom reserves its height at any width: Word clears the lines round
	 * a box 144pt wide as round one across the column (p4a-22); as square, one that narrow took no room.  The band
	 * runs on past the box by its distance below.
	 */
	@Test
	public void aNarrowTopAndBottomBoxReservesItsHeightWithoutObstacles() {
		String out = withObstacles(false, flow(tabBox("topAndBottom", "144", "t:30pt", "9 9 0 12")));
		assertTrue(out, holderOf(out).contains("height=\"142pt\""));
		assertTrue(out, out.contains("top=\"33.85pt\""));
		// as square it is positioned and takes no room, as before
		String square = withObstacles(false, flow(tabBox("square", "144", "t:30pt", "9 9 0 0")));
		assertTrue(square, holderOf(square).contains("height=\"0pt\""));
	}

	/**
	 * A box that reserves its height is drawn at its x, its text its inset in: in the flow the box's start-indent (its
	 * inset) moved the box and then its text again, the box 7.45pt right of Word's and its text 14.9 (findings 13.6:
	 * p4a-20, 79.45 for Word's 72.0).  Now it is positioned in the reservation as a box out of the flow is.
	 */
	@Test
	public void aReservedBoxIsAtItsXNotItsInset() {
		String out = withObstacles(false, flow(tabBox("square", "451.3", "t:30pt", "9 9 0 0")));
		assertTrue(out, holderOf(out).contains("height=\"130pt\""));
		assertTrue(out, out.contains("left=\"0pt\""));
		assertTrue(out, out.contains("absolute-position=\"absolute\""));
		assertTrue("the reservation not indented to x", holderOf(out).contains("start-indent=\"0pt\""));
	}

	/** A box too tall for what its offset leaves of the body keeps its reservation, obstacles or not: Word takes the
	 *  paragraph and the box to the next page, as the reservation does (p4a-24, 25: 200pt at the page's foot). */
	@Test
	public void aTopAndBottomBoxTallerThanTheBodyReservesItsHeight() {
		String out = withObstacles(true, page(tabBox("topAndBottom", "451.3", "t:800pt", "9 9 0 0")));
		assertFalse(out, out.contains("fox:wrap"));
		assertTrue(out, holderOf(out).contains("height=\"900pt\""));
	}

	/** In a header or footer top and bottom isn't the fork's obstacle (findings 13.2 to 13.4: below mode 15 Word's rule
	 *  is the region's extent's, phase 4b's regionPlace, below).  From mode 15 it is the body's rule in the region's
	 *  flow (regionBand; CR-086 phase 4c): 30pt down, the anchor's line stays above the box, which is positioned at its
	 *  offset, and the band is reserved after that line (130 - 13.44), before the next paragraph (p4d-07, 08). */
	@Test
	public void aTopAndBottomBoxInAMode15HeaderReservesItsBandBelowTheLineAbove() {
		String hdr = "<fo:root " + NS + "><fo:page-sequence><fo:static-content flow-name=\"xsl-region-before\">"
				+ tabBox("topAndBottom", "451.3", "t:30pt", "9 9 0 0") + "</fo:static-content>"
				+ "<fo:flow flow-name=\"xsl-region-body\"><fo:block>body</fo:block></fo:flow></fo:page-sequence></fo:root>";
		String out = withObstacles(true, hdr);
		assertFalse(out, out.contains("fox:wrap"));
		assertTrue(out, holderOf(out).contains("height=\"0pt\""));
		assertTrue(out, boxOf(out).contains("absolute-position=\"absolute\""));
		assertTrue(out, boxOf(out).contains(" top=\"33.85pt\""));
		assertTrue(out, out.contains("<fo:block-container end-indent=\"0pt\" height=\"116.56pt\" start-indent=\"0pt\">"
				+ "<fo:block font-size=\"0.1pt\" line-height=\"0pt\"/></fo:block-container><fo:block>after</fo:block>"));
	}

	/**
	 * A picture wrapped top and bottom below its paragraph's first line is an obstacle on the fork too: Word keeps the
	 * anchor's one line and the next paragraph's above a picture 30pt down, where the rule of the lines that fit above
	 * set the anchor's line under the band (p4a-32).  In the first line, that rule still.
	 */
	@Test
	public void aTopAndBottomPictureBelowItsFirstLineIsAnObstacle() {
		String in = flow(anchored("topAndBottom", "0", "p:30", "").replace("space-before=\"6pt\"", "line-height=\"13.44pt\""));
		String out = withObstacles(true, in);
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(out, out.contains("absolute-position=\"absolute\""));
		String first = withObstacles(true, flow(anchored("topAndBottom", "0", "p:0", "").replace("space-before=\"6pt\"", "line-height=\"13.44pt\"")));
		assertFalse(first, first.contains("fox:wrap"));
	}

	/** Without the line segments, or wrapped on one side only, it floats as before.  @since 17.3.7 */
	@Test
	public void aParagraphAnchoredPictureFloatsWithoutLineSegments() {
		String without = withObstacles(true, false, flow(anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"both\"")));
		assertTrue(without, without.contains("<fo:float"));
		assertFalse(without, without.contains("fox:wrap"));
		String oneSide = withObstacles(true, true, flow(anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"left\"")));
		assertTrue(oneSide, oneSide.contains("<fo:float"));
		assertFalse(oneSide, oneSide.contains("fox:wrap"));
		// wrapTight and wrapThrough go round a polygon, not measured on both sides
		String tight = withObstacles(true, true, flow(anchored("square", "169", "p:12", " docx4j-anchor-wrap=\"tight\" docx4j-anchor-sides=\"both\"")));
		assertTrue(tight, tight.contains("<fo:float"));
		// nor in a list item, which the fork's renderer can't yet lay out round one
		String listed = withObstacles(true, true, flow("<fo:list-block><fo:list-item><fo:list-item-label><fo:block>1.</fo:block></fo:list-item-label>"
				+ "<fo:list-item-body>" + anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"both\"")
				+ "</fo:list-item-body></fo:list-item></fo:list-block>"));
		assertFalse(listed, listed.contains("fox:wrap"));
		// the obstacles turned off (docx4j.convert.out.fo.wrapPageAnchored=false) turn the segments off too
		WordLayoutFixups.obstaclesForTest = false;
		try {
			assertFalse(WordLayoutFixups.lineSegments());
		} finally {
			WordLayoutFixups.obstaclesForTest = null;
		}
	}

	/**
	 * A page-anchored square-wrapped picture: on fop/CR-024's renderer its fixed container says
	 * the page's lines wrap round it, on the side its wrapText names, its rectangle grown by its
	 * distances (Word: the lines beside a picture at 373.3/200 stop at its left less distL,
	 * probe picture-page-square case 1).  @since 17.3.3
	 */
	@Test
	public void aPageAnchoredSquarePictureWrapsOnTheObstaclesRenderer() {
		String out = withObstacles(true, flow(anchored("square", "301.3", "page:200", " docx4j-anchor-sides=\"largest\"")));
		assertTrue(out, out.contains("absolute-position=\"fixed\""));
		assertTrue(out, out.contains("fox:wrap=\"square\""));
		assertTrue(out, out.contains("fox:wrap-sides=\"largest\""));
		assertTrue("before after start end", out.contains("fox:wrap-distances=\"0pt 0pt 9pt 9pt\""));
		assertFalse("hints stripped", out.contains("docx4j-anchor"));
	}

	@Test
	public void topAndBottomIsTopAndBottom() {
		String out = withObstacles(true, flow(anchored("topAndBottom", "301.3", "page:200", "")));
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertFalse(out.contains("fox:wrap-sides"));
	}

	/** Behind the text the wrap is still applied, as Word applies it to a picture behind the text relative to its
	 *  paragraph (CR-080 phase 4's wrap probes, fw10-13; ledger8's 8371 in mode 14; 17.3.7): against the page the same
	 *  is taken, unmeasured.  A renderer without the hook gets nothing. */
	@Test
	public void wrapBehindTheTextNoneWithoutTheHook() {
		assertTrue(withObstacles(true, flow(anchored("square", "301.3", "page:200", " docx4j-anchor-behind=\"1\""))).contains("fox:wrap=\"square\""));
		assertFalse(withObstacles(false, flow(anchored("square", "301.3", "page:200", ""))).contains("fox:wrap"));
		// relative to its paragraph a picture floats, as before
		String p = withObstacles(true, flow(anchored("square", "337.91", "p:0", "")));
		assertFalse(p.contains("fox:wrap"));
		assertTrue(p.contains("float=\"right\""));
	}

	/** Consecutive paragraphs with the same page-anchored w:framePr are one frame even where
	 *  paragraph shading put a block round the first of them (6603: "Hauspost-Code",
	 *  "Internal-Code" shaded, "&lt;HPC&gt;" not; Word stacks the three in one frame).
	 *  @since 17.3.3 */
	@Test
	public void aFrameRunsOnOutOfItsShadingBlock() throws Exception {
		String spec = "page:page:10003:3743:::1191:709:exact:notBeside::::";
		String out = WordLayoutFixups.apply(flow("<fo:block>before</fo:block>"
				+ "<fo:block background-color=\"#FFFFFF\">"
				+ "<fo:block docx4j-frame=\"" + spec + "\">one</fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\">two</fo:block></fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\">three</fo:block>"
				+ "<fo:block>after</fo:block>"), 15);
		org.w3c.dom.Document d = parse(out);
		org.w3c.dom.NodeList bcs = d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block-container");
		int fixed = 0;
		for (int i = 0; i < bcs.getLength(); i++) {
			org.w3c.dom.Element bc = (org.w3c.dom.Element) bcs.item(i);
			if (!"fixed".equals(bc.getAttribute("absolute-position"))) continue;
			fixed++;
			String text = bc.getTextContent();
			assertTrue(out, text.indexOf("one") < text.indexOf("two") && text.indexOf("two") < text.indexOf("three"));
		}
		assertEquals("one frame", 1, fixed);
	}

	/**
	 * A frame anchored to the text that lets no text beside it stays in the flow at its own width and height (Word's
	 * round cr050-frame f01: 200 x 100 exact, filled with its paragraph's shading), and the paragraph below it keeps only
	 * its share of the gap, max(0, 24 - 18): Word's next paragraph at the frame's foot + 6.  @since 17.3.7
	 */
	@Test
	public void aTextFrameNotBesideKeepsItsHeightInTheFlow() throws Exception {
		String spec = "margin:text:0:0:::4000:2000:exact:notBeside::::";
		String out = WordLayoutFixups.apply(flow("<fo:block space-after=\"18pt\">before</fo:block>"
				+ "<fo:block background-color=\"#FFFF99\"><fo:block docx4j-frame=\"" + spec + "\" background-color=\"#FFFF99\">"
				+ "frame</fo:block></fo:block>"
				+ "<fo:block space-before=\"24pt\">below</fo:block>"), 15);
		org.w3c.dom.Document d = parse(out);
		org.w3c.dom.NodeList bcs = d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block-container");
		assertEquals(out, 1, bcs.getLength());
		org.w3c.dom.Element frame = (org.w3c.dom.Element) bcs.item(0);
		assertEquals(out, "200pt", frame.getAttribute("width"));
		assertEquals(out, "100pt", frame.getAttribute("height"));
		assertEquals("the shading fills the frame", "#FFFF99", frame.getAttribute("background-color"));
		assertEquals("in the flow", "", frame.getAttribute("absolute-position"));
		assertEquals("the shading block moved in whole", "fo:flow", ((org.w3c.dom.Element) frame.getParentNode()).getTagName());
		assertTrue(out, out.contains("space-before=\"6pt\">below"));
		// at least or auto: its width, its text's height (no renderer honours a minimum in the flow)
		String atLeast = WordLayoutFixups.apply(flow("<fo:block docx4j-frame=\"margin:text:0:0:::4000:2000:atLeast:notBeside::::\">f</fo:block>"), 15);
		assertTrue(atLeast, atLeast.contains("width=\"200pt\""));
		assertFalse(atLeast, atLeast.contains("height=\"100pt\"") || atLeast.contains("minimum"));
		// neither a width nor an exact height: left a paragraph, as before
		String none = WordLayoutFixups.apply(flow("<fo:block space-after=\"18pt\">a</fo:block>"
				+ "<fo:block docx4j-frame=\"margin:text:0:0::right::2000:auto:notBeside::::\">f</fo:block>"
				+ "<fo:block space-before=\"24pt\">below</fo:block>"), 15);
		assertFalse(none, none.contains("block-container"));
		assertTrue(none, none.contains("space-before=\"24pt\">below"));
		// no width, exact: no offset across the column (its w:x or xAlign would put a box of no width at it)
		String noWidth = WordLayoutFixups.apply(flow("<fo:block docx4j-frame=\"margin:text:1440:0::::2000:exact:notBeside::::\">f</fo:block>"), 15);
		assertTrue(noWidth, noWidth.contains("height=\"100pt\""));
		assertTrue(noWidth, noWidth.matches("(?s).*<fo:block-container[^>]*start-indent=\"0pt\".*"));
		assertFalse(noWidth, noWidth.contains("width="));
		// a paragraph's indents inside the frame are kept; one stating none is at the frame's edge
		String ind = WordLayoutFixups.apply(flow("<fo:block docx4j-frame=\"margin:text:72:0:::4000:2000:exact:notBeside::::\""
				+ " start-indent=\"36pt\" keep-with-next=\"always\">f</fo:block>"
				+ "<fo:block docx4j-frame=\"margin:text:72:0:::4000:2000:exact:notBeside::::\">g</fo:block>"), 15);
		assertTrue("its w:x, 72 twips: " + ind, ind.matches("(?s).*<fo:block-container[^>]*start-indent=\"3\\.6pt\".*"));
		assertTrue(ind, ind.contains("start-indent=\"36pt\""));
		assertTrue(ind, ind.matches("(?s).*start-indent=\"0pt\"[^>]*>g<.*"));
		assertFalse("pagination dropped: " + ind, ind.contains("keep-with-next"));
		// no space after above it: the space before kept
		String noAfter = WordLayoutFixups.apply(flow("<fo:block>before</fo:block><fo:block docx4j-frame=\"" + spec + "\">f</fo:block>"
				+ "<fo:block space-before=\"24pt\">below</fo:block>"), 15);
		assertTrue(noAfter, noAfter.contains("space-before=\"24pt\">below"));
	}

	/** In a table cell Word does not position a frame: a text frame not beside stays as it was.  @since 17.3.7 */
	@Test
	public void aTextFrameNotBesideInACellIsLeftAlone() {
		String out = WordLayoutFixups.apply(flow("<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block space-after=\"18pt\">a</fo:block>"
				+ "<fo:block docx4j-frame=\"margin:text:0:0:::4000:2000:exact:notBeside::::\">f</fo:block>"
				+ "<fo:block space-before=\"24pt\">below</fo:block></fo:table-cell></fo:table-row></fo:table-body></fo:table>"), 15);
		assertFalse(out, out.contains("block-container"));
		assertTrue(out, out.contains("space-before=\"24pt\">below"));
	}

	/** A page-anchored frame is filled with the shading its paragraphs share (Word's round cr050-frame f02: 200 x 100,
	 *  where docx4j filled the paragraph's line); paragraphs shaded differently keep their own.  @since 17.3.7 */
	@Test
	public void aPageFrameIsFilledWithItsParagraphsShading() throws Exception {
		String spec = "page:page:720:2000:::4000:2000:exact:notBeside::::";
		String out = WordLayoutFixups.apply(flow("<fo:block>before</fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\" background-color=\"#FFFF99\">one</fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\" background-color=\"#FFFF99\">two</fo:block>"
				+ "<fo:block>after</fo:block>"), 15);
		assertTrue(out, out.matches("(?s).*<fo:block-container[^>]*absolute-position=\"fixed\"[^>]*background-color=\"#FFFF99\".*")
				|| out.matches("(?s).*<fo:block-container[^>]*background-color=\"#FFFF99\"[^>]*absolute-position=\"fixed\".*"));
		String mixed = WordLayoutFixups.apply(flow("<fo:block>before</fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\" background-color=\"#FFFF99\">one</fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\">two</fo:block>"
				+ "<fo:block>after</fo:block>"), 15);
		assertFalse(mixed, mixed.matches("(?s).*<fo:block-container[^>]*background-color.*"));
	}

	/** A w:h that w:hRule auto ignores does not split a frame (6603's "Our reference", h 567
	 *  from its style, and "&lt;Kurzzeichen HR&gt;", no h: one frame in Word); an exact one does.
	 *  @since 17.3.3 */
	@Test
	public void aFrameIgnoresTheHeightAutoIgnores() {
		String auto567 = "page:page:4242:4821:::2722:567:auto:notBeside::::";
		String autoNone = "page:page:4242:4821:::2722:::notBeside::::";
		String exact = "page:page:4242:4821:::2722:567:exact:notBeside::::";
		// an omitted hRule beside a w:h is atLeast: that height counts
		String atLeast567 = "page:page:4242:4821:::2722:567::notBeside::::";
		String atLeast600 = "page:page:4242:4821:::2722:600::notBeside::::";
		String[][] cases = { { auto567, autoNone, "1" }, { exact, autoNone, "2" },
				{ atLeast567, atLeast600, "2" }, { atLeast567, atLeast567.replace("567::", "567:atLeast:"), "1" } };
		for (String[] c : cases) {
			String out = WordLayoutFixups.apply(flow("<fo:block>before</fo:block>"
					+ "<fo:block docx4j-frame=\"" + c[0] + "\">one</fo:block>"
					+ "<fo:block docx4j-frame=\"" + c[1] + "\">two</fo:block>"
					+ "<fo:block>after</fo:block>"), 15);
			assertEquals(out, Integer.parseInt(c[2]), count(out, "absolute-position=\"fixed\""));
		}
	}

	/** A page-anchored frame whose paragraphs share a border goes into its container with the block that border put
	 *  round them, which no longer stands in the flow (corpus ndb 584d80b6b1: the empty bordered box left at the
	 *  column's top put the page's text 11.4pt below Word's).  @since 17.3.9 */
	@Test
	public void aPageAnchoredFrameTakesItsBorderBlockWithIt() throws Exception {
		String spec = "page:page:8634:721:::2880:2880:exact:around::187::";
		String in = flow("<fo:block border-top-style=\"solid\" border-top-width=\"0.75pt\" padding-top=\"1pt\""
				+ " space-after=\"8pt\"><fo:block docx4j-frame=\"" + spec + "\"> </fo:block>"
				+ "<fo:block docx4j-frame=\"" + spec + "\">For Clerk's Use Only</fo:block></fo:block>"
				+ "<fo:block>after</fo:block>");
		org.w3c.dom.Document d = parse(WordLayoutFixups.apply(in, 15));
		org.w3c.dom.Element abs = null;
		org.w3c.dom.NodeList containers = d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block-container");
		for (int i = 0; i < containers.getLength(); i++) {
			org.w3c.dom.Element c = (org.w3c.dom.Element) containers.item(i);
			if ("fixed".equals(c.getAttribute("absolute-position"))) abs = c;
		}
		assertTrue("positioned", abs != null);
		org.w3c.dom.Element bordered = (org.w3c.dom.Element) abs.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format",
				"block").item(0);
		assertEquals("the bordered block is in the frame", "solid", bordered.getAttribute("border-top-style"));
		assertTrue(bordered.getTextContent().contains("For Clerk"));
		org.w3c.dom.Element flow = (org.w3c.dom.Element) d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format",
				"flow").item(0);
		for (org.w3c.dom.Node n = flow.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof org.w3c.dom.Element) {
				assertFalse("no bordered block left in the flow",
						"solid".equals(((org.w3c.dom.Element) n).getAttribute("border-top-style")));
			}
		}
	}

	/** A page-anchored frame on the obstacles renderer goes round as Word's do (probe
	 *  frame-page-bands): notBeside a band of its own height (top-and-bottom), around beside it
	 *  (square), none no band at all; its spacing the distances, and no hidden band copy.  Without
	 *  the capability the copy as before, for notBeside alone.  @since 17.3.3 */
	@Test
	public void aPageAnchoredFrameIsAnObstacle() {
		String frame = "<fo:block docx4j-frame=\"page:page:1440:4000:::2926:::notBeside::180:120:\">framed</fo:block>"
				+ "<fo:block>after</fo:block>";
		String out = withObstacles(true, flow("<fo:block>before</fo:block>" + frame));
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(out, out.contains("fox:wrap-distances=\"6pt 6pt 9pt 9pt\""));
		assertFalse("the band is the renderer's, not a hidden copy's", out.contains("visibility=\"hidden\""));
		String beside = withObstacles(true, flow("<fo:block>before</fo:block>" + frame.replace("notBeside", "around")));
		assertTrue(beside, beside.contains("fox:wrap=\"square\""));
		assertTrue(beside, beside.contains("fox:wrap-sides=\"both\""));
		String over = withObstacles(true, flow("<fo:block>before</fo:block>" + frame.replace("notBeside", "none")));
		assertFalse("none: the frame lies over the text", over.contains("fox:wrap"));
		String old = withObstacles(false, flow("<fo:block>before</fo:block>" + frame));
		assertFalse(old.contains("fox:wrap"));
		assertTrue(old.contains("visibility=\"hidden\""));
		String oldNone = withObstacles(false, flow("<fo:block>before</fo:block>" + frame.replace("notBeside", "none")));
		assertFalse("none reserves no band (frame-page-bands case 10)", oldNone.contains("visibility=\"hidden\""));
	}

	/** A frame's w:h makes its container that high for exact, at least that high for atLeast,
	 *  stated or by default beside a w:h (frame-page-bands case 11), and nothing for auto.
	 *  @since 17.3.3 */
	@Test
	public void aFrameIsAsHighAsItsHeightRuleSays() {
		String[][] cases = { { "1820:exact", " height=\"91pt\"" }, { "1820:atLeast", "minimum=\"91pt\"" },
				{ "1820:", "minimum=\"91pt\"" }, { "1820:auto", null } };
		for (String[] c : cases) {
			String out = WordLayoutFixups.apply(flow("<fo:block>before</fo:block>"
					+ "<fo:block docx4j-frame=\"page:page:8540:2960:::2580:" + c[0] + ":around::::\">framed</fo:block>"
					+ "<fo:block>after</fo:block>"), 15);
			if (c[1] != null) {
				assertTrue(c[0] + ": " + out, out.contains(c[1]));
			} else {
				assertFalse(c[0] + ": " + out, out.contains("91pt"));
			}
		}
	}

	private static String pageTextBox(String x, String w, String beside) {
		return "<fo:block docx4j-pstyle=\"\"><fo:block-container docx4j-anchor=\"square\" docx4j-anchor-w=\"" + w + "pt\""
				+ " docx4j-anchor-h=\"62pt\" docx4j-anchor-x=\"" + x + "pt\" docx4j-anchor-col=\"451pt\""
				+ " docx4j-anchor-ml=\"72pt\" docx4j-anchor-y=\"page:20pt\" docx4j-anchor-dist=\"9 9 0 0\""
				+ " docx4j-textbox-beside=\"" + beside + "\"><fo:block>box</fo:block></fo:block-container></fo:block>"
				+ "<fo:block>after</fo:block>";
	}

	/** A page-anchored DrawingML text box wrapped both sides is an obstacle only where one side
	 *  has too little room for text: the renderer lays a band's lines on one side, and where Word's
	 *  text could use both gaps it runs under the box instead (9775: two boxes choosing different
	 *  sides left no room, the table under them moved down and right).  largest is one side in Word
	 *  too, and stays an obstacle.  @since 17.3.7 */
	@Test
	public void aPageTextBoxWithRoomOnBothSidesIsNoObstacle() {
		String both = withObstacles(true, flow(pageTextBox("100", "250", "9pt 9pt 0pt both")));
		assertTrue(both, both.contains("absolute-position=\"fixed\""));
		assertFalse("91 and 92pt either side: " + both, both.contains("fox:wrap"));
		String edge = withObstacles(true, flow(pageTextBox("20", "250", "9pt 9pt 0pt both")));
		assertTrue("11pt at the start: " + edge, edge.contains("fox:wrap-sides=\"both\""));
		assertTrue(edge, edge.contains("fox:wrap-distances=\"0pt 0pt 9pt 9pt\""));
		String justUnder = withObstacles(true, flow(pageTextBox("80", "250", "9pt 9pt 0pt both")));
		assertTrue("71pt at the start: " + justUnder, justUnder.contains("fox:wrap=\"square\""));
		String largest = withObstacles(true, flow(pageTextBox("100", "250", "9pt 9pt 0pt largest")));
		assertTrue(largest, largest.contains("fox:wrap-sides=\"largest\""));
		String off = withObstacles(false, flow(pageTextBox("20", "250", "9pt 9pt 0pt both")));
		assertFalse(off, off.contains("fox:wrap"));
	}

	/** A page-anchored table after content: positioned at its tblpY with the lines wrapped round
	 *  it, where it stayed in the flow (probe table-floating-page-after: Word places it at its
	 *  tblpY whatever precedes it).  @since 17.3.3 */
	@Test
	public void aPageAnchoredTableAfterContentIsPlacedOnTheObstaclesRenderer() {
		String table = "<fo:table docx4j-tblp-left=\"72pt\" docx4j-tblp-top=\"150pt\" docx4j-tblp-dist=\"0pt 0pt 9pt 9pt\">"
				+ "<fo:table-column column-width=\"440pt\"/><fo:table-body><fo:table-row><fo:table-cell><fo:block>cell</fo:block>"
				+ "</fo:table-cell></fo:table-row></fo:table-body></fo:table><fo:block>anchor</fo:block>";
		String out = withObstacles(true, flow("<fo:block>before</fo:block>" + table));
		assertTrue(out, out.contains("absolute-position=\"fixed\""));
		assertTrue(out, out.contains("top=\"150pt\""));
		assertTrue(out, out.contains("fox:wrap=\"square\""));
		assertTrue(out, out.contains("fox:wrap-distances=\"0pt 0pt 9pt 9pt\""));
		String old = withObstacles(false, flow("<fo:block>before</fo:block>" + table));
		assertFalse("in the upper half with content before it, left in the flow", old.contains("absolute-position"));
	}

	/** A page-anchored table that runs into the bottom margin but ends on its page is placed
	 *  whole on the obstacles renderer, with no hidden band copy (6603's footer table: Word
	 *  draws it there); one that runs off the page keeps the flow's band, since a positioned
	 *  container does not break across pages.  @since 17.3.3 */
	@Test
	public void aPageAnchoredTableIntoTheBottomMarginIsPlacedWhole() {
		String masters = "<fo:layout-master-set><fo:simple-page-master master-name=\"m\" page-width=\"595.3pt\""
				+ " page-height=\"841.9pt\" margin-top=\"36pt\" margin-bottom=\"36pt\">"
				+ "<fo:region-body margin-top=\"34.9pt\" margin-bottom=\"34.9pt\"/>"
				+ "</fo:simple-page-master></fo:layout-master-set>";
		String fits = "", runsOff = "";
		for (int r = 0; r < 4; r++) fits += "<fo:table-row height=\"18pt\"><fo:table-cell><fo:block>row</fo:block></fo:table-cell></fo:table-row>";
		for (int r = 0; r < 6; r++) runsOff += "<fo:table-row height=\"18pt\"><fo:table-cell><fo:block>row</fo:block></fo:table-cell></fo:table-row>";
		String before = "<fo:block>before</fo:block>";
		String[] outs = new String[2];
		String[] bodies = { fits, runsOff };
		for (int i = 0; i < 2; i++) {
			String table = "<fo:table docx4j-tblp-left=\"68pt\" docx4j-tblp-top=\"751.35pt\" docx4j-tblp-dist=\"0pt 0pt 9pt 9pt\">"
					+ "<fo:table-column column-width=\"490pt\"/><fo:table-body>" + bodies[i] + "</fo:table-body></fo:table>"
					+ "<fo:block>anchor</fo:block>";
			outs[i] = withObstacles(true, "<fo:root " + NS + ">" + masters
					+ "<fo:page-sequence master-reference=\"m\"><fo:flow flow-name=\"xsl-region-body\">"
					+ before + table + "</fo:flow></fo:page-sequence></fo:root>");
		}
		// 751.35 + 72 = 823.35: past the body's foot (771pt), on the page
		assertTrue(outs[0], outs[0].contains("fox:wrap=\"square\""));
		assertFalse(outs[0], outs[0].contains("visibility=\"hidden\""));
		// 751.35 + 108 = 859.35: off the page
		assertFalse(outs[1], outs[1].contains("fox:wrap"));
	}

	/** A text box's text is its own: neither the anchor paragraph's colour nor its weight nor
	 *  its slant, unless the box says so (corpus document 4083's check marks).  @since 17.3.6 */
	@Test
	public void aTextBoxTakesNoRunFormattingFromItsAnchor() throws Exception {
		String box = textBox("<fo:block docx4j-pstyle=\"\">X</fo:block>")
				.replace("docx4j-pstyle=\"A\">", "docx4j-pstyle=\"A\" color=\"#B60050\" font-weight=\"bold\" font-style=\"italic\">");
		org.w3c.dom.Document doc = parse(WordLayoutFixups.apply(flow(box), 12));
		org.w3c.dom.Element container = null;
		org.w3c.dom.NodeList all = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block-container");
		for (int i = 0; i < all.getLength(); i++) {
			org.w3c.dom.Element c = (org.w3c.dom.Element) all.item(i);
			if (c.getTextContent().trim().equals("X") && c.hasAttribute("color")) container = c;
		}
		assertEquals("#000000", container.getAttribute("color"));
		assertEquals("normal", container.getAttribute("font-weight"));
		assertEquals("normal", container.getAttribute("font-style"));
	}

	/** A floating table's text likewise.  @since 17.3.6 */
	@Test
	public void aFloatTakesNoRunFormattingFromItsAnchor() throws Exception {
		org.w3c.dom.Document doc = parse(flow("<fo:block color=\"#B60050\" font-weight=\"bold\"><fo:float float=\"left\">"
				+ "<fo:block>cell</fo:block></fo:float>text</fo:block>"));
		WordLayoutFixups.anchoredContentTakesNoRunFormatting(doc);
		org.w3c.dom.Element fl = (org.w3c.dom.Element) doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "float").item(0);
		assertEquals("#000000", fl.getAttribute("color"));
		assertEquals("normal", fl.getAttribute("font-weight"));
	}

	/** A box narrower than its insets: the text area is where the scaled insets meet, and the
	 *  container has a width, without which it took the column's (4083's B.3 mark).  @since 17.3.6 */
	@Test
	public void aBoxNarrowerThanItsInsets() throws Exception {
		org.w3c.dom.Document doc = parse(flow(""));
		org.w3c.dom.Element c = FOTextBoxes.createContainer(doc, "none", 3.55, 29.6, 29.4, "t:43.75pt", 451, 72, null);
		assertEquals("1.78pt", c.getAttribute("start-indent"));
		assertEquals("1.78pt", c.getAttribute("width"));
		assertEquals("1.78pt", c.getAttribute("padding-right"));
	}

	/** The first paragraph of a text box keeps its space-before, as in Word, where FO discards it
	 *  at the container's edge (corpus document 4083's check marks: 6pt high); the paragraphs after
	 *  it need nothing.  @since 17.3.6 */
	@Test
	public void aTextBoxKeepsItsFirstParagraphsSpaceBefore() throws Exception {
		org.w3c.dom.Document doc = parse(WordLayoutFixups.apply(flow(textBox(
				"<fo:block docx4j-pstyle=\"\" space-before=\"6pt\">first</fo:block>"
				+ "<fo:block docx4j-pstyle=\"\" space-before=\"6pt\">second</fo:block>")), 12));
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		org.w3c.dom.Element first = null, second = null;
		for (int i = 0; i < blocks.getLength(); i++) {
			org.w3c.dom.Element b = (org.w3c.dom.Element) blocks.item(i);
			if ("first".equals(b.getTextContent())) first = b;
			if ("second".equals(b.getTextContent())) second = b;
		}
		assertEquals("retain", first.getAttribute("space-before.conditionality"));
		assertEquals("", second.getAttribute("space-before.conditionality"));
	}

	/** A borders container is built from its first paragraph's properties, text-indent among
	 *  them, and has no text of its own.  Its paragraphs state their own, so it drops its copy,
	 *  and neither a paragraph that states none nor the float beside them takes it (4083's
	 *  question headings: a 13pt line above B.2, and the float's table 22.7pt left of Word's).
	 *  @since 17.3.6 */
	@Test
	public void aContainerHasNoTextIndent() throws Exception {
		org.w3c.dom.Document doc = parse(flow("<fo:block text-indent=\"-22.7pt\" border-top-style=\"solid\">"
				+ "<fo:float><fo:block>in the float</fo:block></fo:float>"
				+ "<fo:block docx4j-pstyle=\"Q\" text-indent=\"-22.7pt\">states its own</fo:block>"
				+ "<fo:block docx4j-pstyle=\"Q\">states none</fo:block>"
				+ "</fo:block>"));
		WordLayoutFixups.containersTakeNoTextIndent(doc);
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		assertFalse("the container", ((org.w3c.dom.Element)blocks.item(0)).hasAttribute("text-indent"));
		assertFalse("the float's block", ((org.w3c.dom.Element)blocks.item(1)).hasAttribute("text-indent"));
		assertEquals("-22.7pt", ((org.w3c.dom.Element)blocks.item(2)).getAttribute("text-indent"));
		assertFalse("states none", ((org.w3c.dom.Element)blocks.item(3)).hasAttribute("text-indent"));
	}

	/** What is not a container of paragraphs keeps its indent: a paragraph (even one holding a
	 *  block), and a block of blocks that are not paragraphs.  @since 17.3.6 */
	@Test
	public void onlyAContainerOfParagraphsGivesUpItsTextIndent() throws Exception {
		org.w3c.dom.Document doc = parse(flow("<fo:block docx4j-pstyle=\"Q\" text-indent=\"36pt\"><fo:block docx4j-pstyle=\"Q\">x</fo:block></fo:block>"
				+ "<fo:block text-indent=\"18pt\"><fo:block>no paragraph</fo:block></fo:block>"));
		WordLayoutFixups.containersTakeNoTextIndent(doc);
		org.w3c.dom.NodeList blocks = doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "block");
		assertEquals("36pt", ((org.w3c.dom.Element)blocks.item(0)).getAttribute("text-indent"));
		assertEquals("18pt", ((org.w3c.dom.Element)blocks.item(2)).getAttribute("text-indent"));
		assertFalse(((org.w3c.dom.Element)blocks.item(3)).hasAttribute("text-indent"));
	}

	// ------------------------------------------- CR-086 phase 4b: a header's or footer's wrapped shape (findings 13, 15)

	/** Word's page of rounds cr086-phase4a and 4b: A4, 72pt margins, the header and footer at 35.4pt. */
	private static String regions(String header, String footer) {
		return "<fo:root " + NS + "><fo:layout-master-set><fo:simple-page-master master-name=\"m\" page-width=\"595.3pt\""
				+ " page-height=\"841.9pt\" margin-top=\"35.4pt\" margin-bottom=\"35.4pt\" margin-left=\"72pt\" margin-right=\"72pt\">"
				+ "<fo:region-body margin-top=\"36.6pt\" margin-bottom=\"36.6pt\"/><fo:region-before extent=\"420pt\"/>"
				+ "<fo:region-after extent=\"420pt\"/></fo:simple-page-master></fo:layout-master-set>"
				+ "<fo:page-sequence master-reference=\"m\">"
				+ (header == null ? "" : "<fo:static-content flow-name=\"xsl-region-before\">" + header + "</fo:static-content>")
				+ (footer == null ? "" : "<fo:static-content flow-name=\"xsl-region-after\">" + footer + "</fo:static-content>")
				+ "<fo:flow flow-name=\"xsl-region-body\"><fo:block>body</fo:block></fo:flow></fo:page-sequence></fo:root>";
	}

	/** On fop/CR-048's renderer (region-wrapped-shapes) or not, in this compatibility mode. */
	private static String withRegionShapes(boolean on, String fo, int mode) {
		Boolean was = WordLayoutFixups.regionWrappedShapesForTest;
		WordLayoutFixups.regionWrappedShapesForTest = on;
		try {
			return WordLayoutFixups.apply(fo, mode);
		} finally {
			WordLayoutFixups.regionWrappedShapesForTest = was;
		}
	}

	/** The positioned container that holds the text box (the one with "box" in it). */
	private static String boxOf(String out) {
		int open = out.lastIndexOf("<fo:block-container", out.indexOf("<fo:block>box"));
		return out.substring(open, out.indexOf('>', open) + 1);
	}

	/**
	 * A header's box wrapped top and bottom or square, at the header's top: Word leaves the header's text where it would
	 * be and starts the body below the box's foot, its distance below included (p4a-10, 11, 44; p4b-03, 09).  On
	 * fop/CR-048's renderer the box is positioned, taking no room in the region, and marked; the renderer moves the
	 * body's edge.  Its distances are the box's own: the renderer's band is the container's allocation, its padding
	 * included.
	 */
	@Test
	public void aHeadersWrappedBoxIsPositionedAndMarked() {
		String out = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 12"), null), 12);
		String box = boxOf(out);
		assertTrue(box, box.contains("absolute-position=\"absolute\""));
		assertTrue(box, box.contains(" top=\"3.85pt\""));
		assertTrue(box, box.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue("before after start end: " + box, box.contains("fox:wrap-distances=\"0pt 12pt 9pt 9pt\""));
		assertTrue("no room in the region: " + out, holderOf(out).contains("height=\"0pt\""));
		assertFalse("hints stripped", out.contains("docx4j-anchor"));
		// square, on both sides (the renderer counts it where it leaves no room beside it)
		String square = boxOf(withRegionShapes(true, regions(tabBox("square", "451.3", "t:0pt", "9 9 0 0"), null), 12));
		assertTrue(square, square.contains("fox:wrap=\"square\""));
		assertTrue(square, square.contains("fox:wrap-sides=\"both\""));
		// its paragraph's lines before it count: the second of two header lines
		String second = withRegionShapes(true, regions("<fo:block line-height=\"13.44pt\">first</fo:block>"
				+ tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null), 12);
		assertTrue(second, boxOf(second).contains("fox:wrap"));
	}

	/** Without the renderer's hook, as before: top and bottom as square, column-wide, reserving its height in the
	 *  region (the header's text below it too). */
	@Test
	public void withoutRegionWrappedShapesAHeadersBoxIsAsBefore() {
		String out = withRegionShapes(false, regions(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null), 12);
		assertFalse(out, out.contains("fox:wrap"));
		assertTrue(out, holderOf(out).contains("height=\"100pt\""));
	}

	/**
	 * A header's band that doesn't reach the body's top: Word clears it as an obstacle on the page (p4b-04 to 08), which
	 * the region's extent can't say; the renderer wouldn't count it.  So the box is placed as before.  So is one whose
	 * paragraph comes after something docx4j can't measure (a table), and one in a table's cell (p4b-18, 19: Word doesn't
	 * move the body).
	 */
	@Test
	public void aHeadersBoxThatDoesNotReachTheBodyIsAsBefore() {
		// 35.4 + 44.6 = 80, below the body's top at 72
		String below = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:44.6pt", "9 9 0 0"), null), 12);
		assertFalse(below, below.contains("fox:wrap"));
		assertTrue(below, holderOf(below).contains("height=\"144.6pt\""));
		// with 12pt above, its band reaches 68: counted
		String reaching = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:44.6pt", "9 9 12 0"), null), 12);
		assertTrue(reaching, boxOf(reaching).contains("fox:wrap=\"top-and-bottom\""));
		String table = "<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block>t</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		String after = withRegionShapes(true, regions("<fo:block>" + table + "</fo:block>"
				+ tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null), 12);
		assertFalse(after, after.contains("fox:wrap"));
		String cell = withRegionShapes(true, regions(table.replace("<fo:block>t</fo:block>",
				tabBox("topAndBottom", "200", "t:0pt", "9 9 0 0")), null), 12);
		assertFalse(cell, cell.contains("fox:wrap"));
		// a picture in a cell too (it is out of the tree, in its holder, by the time it is placed)
		String pictureCell = withRegionShapes(true, regions(table.replace("<fo:block>t</fo:block>",
				anchored("topAndBottom", "0", "p:0", "")), null), 12);
		assertFalse(pictureCell, pictureCell.contains("fox:wrap"));
		// three header lines before it (40.32pt): at 75.72, below the body's top
		String line = "<fo:block line-height=\"13.44pt\">line</fo:block>";
		String lower = withRegionShapes(true, regions(line + line + line + tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null), 12);
		assertFalse(lower, lower.contains("fox:wrap"));
	}

	/** From mode 15 Word moves a header's text below a box wrapped top and bottom, as in the body (p4a-51, p4b-21,
	 *  p4d-02): not marked; positioned, its band reserved at its paragraph's top (regionBand; CR-086 phase 4c). */
	@Test
	public void aHeadersBoxFromMode15IsInTheHeadersFlow() {
		String out = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null), 15);
		assertFalse(out, out.contains("fox:wrap"));
		assertTrue(out, holderOf(out).contains("height=\"0pt\""));
		assertTrue(out, boxOf(out).contains(" top=\"3.85pt\""));
		assertTrue("the band before the anchor's text: " + out,
				out.indexOf("height=\"100pt\"") > 0 && out.indexOf("height=\"100pt\"") < out.indexOf(">anchor<"));
	}

	/** The empty block-container reserving this height, as the fixups write it ({@code emptyBox}). */
	private static String band(String h) {
		return "<fo:block-container end-indent=\"0pt\" height=\"" + h + "\" start-indent=\"0pt\">"
				+ "<fo:block font-size=\"0.1pt\" line-height=\"0pt\"/></fo:block-container>";
	}

	private static final String LINE = "<fo:block line-height=\"13.44pt\">line</fo:block>";

	/**
	 * From mode 15 the header's lines before a band stay above it and the rest go below it, as in the body (p4d-07, 08:
	 * 16pt down in the first of three lines, the first stays).  The band (the box 40pt down, 40 to 140) goes before the
	 * first block whose line would meet it: the anchor's line (to 13.44) and the next (to 26.88) end above it, the
	 * third (to 40.32) doesn't, so 140 - 26.88 before it.  Below every line (p4d-10; p4b-20), after the region's last:
	 * the body below the band.  Before a block it can't estimate (a table), whatever is left of the band.
	 */
	@Test
	public void aMode15HeadersBandGoesBeforeTheFirstLineItMeets() {
		String three = tabBox("topAndBottom", "451.3", "t:40pt", "9 9 0 0").replace("<fo:block>after</fo:block>", LINE + LINE);
		String out = withRegionShapes(true, regions(three, null), 15);
		assertTrue(out, out.contains(LINE + band("113.12pt") + LINE));
		assertTrue(out, boxOf(out).contains(" top=\"43.85pt\""));
		// below the region's text: after it
		String low = tabBox("topAndBottom", "451.3", "t:20pt", "9 9 0 0").replace("<fo:block>after</fo:block>", "");
		String end = withRegionShapes(true, regions(low, null), 15);
		assertTrue(end, end.contains(band("106.56pt") + "</fo:static-content>"));
		// a table next: before it
		String table = "<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block>t</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		String tbl = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:40pt", "9 9 0 0")
				.replace("<fo:block>after</fo:block>", "<fo:block line-height=\"13.44pt\">" + table + "</fo:block>"), null), 15);
		assertTrue(tbl, tbl.contains(band("126.56pt") + "<fo:block line-height=\"13.44pt\"><fo:table>"));
	}

	/** Where the band begins within a later line of a paragraph of several, docx4j can't split the paragraph: the band
	 *  at its top, shorter by the lines above it, which go below it instead (anchorImage's rule in the body).  A box
	 *  above the page stays there (p4c-07, p4d-06: Word's at -25), the lines below its foot. */
	@Test
	public void aMode15HeadersBandInALongParagraphIsAtItsTop() {
		StringBuilder x = new StringBuilder();
		for (int i = 0; i < 200; i++) x.append('x'); // 200 characters at 5.5pt: 3 lines of 451.3
		String out = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:16pt", "9 9 0 0")
				.replace(">anchor<", ">" + x + "<"), null), 15);
		assertTrue(out, out.indexOf(band("102.56pt")) > 0 && out.indexOf(band("102.56pt")) < out.indexOf(">xxx"));
		String above = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:-25pt", "9 9 0 0"), null), 15);
		assertTrue(above, boxOf(above).contains(" top=\"-21.15pt\""));
		assertTrue(above, boxOf(above).contains("absolute-position=\"absolute\""));
		assertTrue(above, above.indexOf(band("75pt")) > 0 && above.indexOf(band("75pt")) < above.indexOf(">anchor<"));
	}

	/** From mode 15: a narrow box wrapped top and bottom reserves its band as a wide one (p4d-05); square, narrow enough
	 *  for text beside it, it takes no room, as before (Word runs the header's text beside it, p4d-03, 04); square across
	 *  the column as top and bottom (p4d-01, 02).  A group, written as one not wrapped, by its hint (p4d-13).  Its
	 *  distances grow the band (p4d-11, 12).  One taller than the page's body is as before.  Mode 14 is mode 12's
	 *  (p4d-15): marked, no band. */
	@Test
	public void aMode15HeadersBandByWrapAndWidth() {
		String narrow = withRegionShapes(true, regions(tabBox("topAndBottom", "144", "t:0pt", "9 9 0 0"), null), 15);
		assertTrue(narrow, narrow.contains(band("100pt")));
		String square = withRegionShapes(true, regions(tabBox("square", "144", "t:0pt", "9 9 0 0"), null), 15);
		assertFalse(square, square.contains(band("100pt")));
		assertFalse(square, square.contains("fox:wrap"));
		String wide = withRegionShapes(true, regions(tabBox("square", "451.3", "t:0pt", "9 9 0 0"), null), 15);
		assertTrue(wide, wide.contains(band("100pt")));
		String group = withRegionShapes(true, regions(tabBox("none", "451.3", "t:0pt", "9 9 0 12")
				.replace("docx4j-anchor=\"none\"", "docx4j-anchor=\"none\" docx4j-anchor-region-wrap=\"topAndBottom\""), null), 15);
		assertTrue(group, group.contains(band("112pt")));
		// taller than the page's body (697.9): as before (corpus 12502's page-sized picture)
		String tall = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0")
				.replace("docx4j-anchor-h=\"100pt\"", "docx4j-anchor-h=\"700pt\""), null), 15);
		assertFalse(tall, tall.contains(band("700pt")));
		assertTrue(tall, tall.contains("height=\"700pt\"")); // the reservation of 17.1.0, in the box's holder
		String mode14 = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null), 14);
		assertTrue(mode14, mode14.contains("fox:wrap=\"top-and-bottom\""));
		assertFalse(mode14, mode14.contains(band("100pt")));
	}

	/** From mode 15, as before: a shape not wrapped; one in a header table's
	 *  cell; one in a static content other than the header or footer.  The distance above counts: a box 20pt down with
	 *  12pt above meets the first line, so its band (120) is at the paragraph's top; without it, after the line. */
	@Test
	public void aMode15HeadersBandIsNotFor() {
		String none = withRegionShapes(true, regions(tabBox("none", "451.3", "t:0pt", "9 9 0 0"), null), 15);
		assertFalse(none, none.contains(band("100pt")));
		// one placed on the page is as one placed against its paragraph at that height (17.3.9: the header's top is at
		// 35.4, so a box at 40 is 4.6 down its first paragraph, and its band, 104.6, is reserved at the paragraph's top)
		String page = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "page:40pt", "9 9 0 0"), null), 15);
		assertTrue("its band: " + page, page.contains(band("104.6pt")));
		String table = "<fo:table><fo:table-body><fo:table-row><fo:table-cell><fo:block>t</fo:block></fo:table-cell>"
				+ "</fo:table-row></fo:table-body></fo:table>";
		String cell = withRegionShapes(true, regions(table.replace("<fo:block>t</fo:block>",
				tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0")), null), 15);
		assertFalse(cell, cell.contains(band("100pt")));
		String separator = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:0pt", "9 9 0 0"), null)
				.replace("xsl-region-before", "xsl-footnote-separator"), 15);
		assertFalse(separator, separator.contains(band("100pt")));
		String above = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:20pt", "9 9 12 0"), null), 15);
		assertTrue(above, above.indexOf(band("120pt")) > 0 && above.indexOf(band("120pt")) < above.indexOf(">anchor<"));
		String without = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "t:20pt", "9 9 0 0"), null), 15);
		assertTrue(without, without.contains(band("106.56pt") + "<fo:block>after</fo:block>"));
	}

	/** From mode 15 a footer's box isn't moved up onto the page nor marked: its band reserved in the footer's flow, the
	 *  footer growing up (p4d-16, 17, 18). */
	@Test
	public void aMode15FootersBoxIsInTheFootersFlow() {
		String out = withRegionShapes(true, regions(null, tabBox("topAndBottom", "451.3", "t:0pt", "9 9 12 0")), 15);
		assertFalse(out, out.contains("fox:wrap"));
		assertTrue(out, boxOf(out).contains("absolute-position=\"absolute\""));
		assertTrue(out, boxOf(out).contains(" top=\"3.85pt\""));
		assertTrue(out, out.indexOf(band("100pt")) > 0 && out.indexOf(band("100pt")) < out.indexOf(">anchor<"));
	}

	/** A mode 15 header's DrawingML picture or shape (anchorImage): positioned at its offset, its band (with distB)
	 *  reserved before the paragraph's text (p4d-01, 12, 14); a narrow square one as before, taking no room. */
	@Test
	public void aMode15HeadersPictureReservesItsBand() {
		String pic = anchored("topAndBottom", "0", "p:0", "").replace("docx4j-anchor-dist=\"9 9 0 0\"", "docx4j-anchor-dist=\"9 9 0 12\"");
		String out = WordLayoutFixups.apply(regions(pic, null), 15);
		assertTrue(out, out.contains("absolute-position=\"absolute\""));
		assertTrue(out, out.indexOf(band("97.04pt")) > 0 && out.indexOf(band("97.04pt")) < out.indexOf(">text<"));
		String narrow = WordLayoutFixups.apply(regions(anchored("square", "0", "p:0", ""), null), 15);
		assertFalse(narrow, narrow.contains(band("85.04pt")));
	}

	/**
	 * A footer's wrapped box that would run off the page: Word moves it up onto it, its foot at the page's, and stops
	 * the body above its band (p4a-40, 41, 43; p4b-11 with 12pt above).  Fixed there, and marked.  One that fits below
	 * its paragraph stays there, absolute, marked where its band reaches the body's foot.
	 */
	@Test
	public void aFootersWrappedBoxIsMovedUpOntoThePageAndMarked() {
		// its paragraph's top a line above the region's foot (806.5), 793.06: 100pt from there runs off the page, so the
		// box is at 841.9 - 100 = 741.9
		String out = withRegionShapes(true, regions(null, tabBox("topAndBottom", "451.3", "t:0pt", "9 9 12 0")), 12);
		String box = boxOf(out);
		assertTrue(box, box.contains("absolute-position=\"fixed\""));
		assertTrue(box, box.contains(" top=\"745.75pt\""));
		assertTrue(box, box.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(box, box.contains("fox:wrap-distances=\"12pt 0pt 9pt 9pt\""));
		assertTrue(out, holderOf(out).contains("height=\"0pt\""));
		// 20pt high, 25pt above its paragraph (768.06): on the page, absolute, its band reaching above the body's foot (769.9)
		String fits = withRegionShapes(true, regions(null, tabBox("topAndBottom", "451.3", "t:-25pt", "9 9 0 0")
				.replace("docx4j-anchor-h=\"100pt\"", "docx4j-anchor-h=\"20pt\"")), 12);
		assertTrue(fits, boxOf(fits).contains("absolute-position=\"absolute\""));
		assertTrue(fits, boxOf(fits).contains(" top=\"-21.15pt\""));
		assertTrue(fits, boxOf(fits).contains("fox:wrap"));
		// 20pt above (773.06), it doesn't reach: as before; with 12pt above it does
		String clear = tabBox("topAndBottom", "451.3", "t:-20pt", "9 9 0 0").replace("docx4j-anchor-h=\"100pt\"", "docx4j-anchor-h=\"20pt\"");
		assertFalse(withRegionShapes(true, regions(null, clear), 12).contains("fox:wrap"));
		assertTrue(withRegionShapes(true, regions(null, clear.replace("9 9 0 0", "9 9 12 0")), 12).contains("fox:wrap"));
		// with a line after its paragraph, the paragraph is a line higher (759.62): it reaches
		assertTrue(withRegionShapes(true, regions(null, clear + "<fo:block line-height=\"13.44pt\">line</fo:block>"), 12)
				.contains("fox:wrap"));
	}

	/** A shape relative to the margin is placed by the renderer from the text's edge (fop/CR-045), which wouldn't count
	 *  it, and Word's in a header isn't measured: not marked.  Relative to the page, it is (fixed). */
	@Test
	public void aHeadersMarginRelativeBoxIsNotMarked() {
		String page = tabBox("topAndBottom", "451.3", "page:0pt", "9 9 0 0");
		String margin = withRegionShapes(true, regions(page.replace("docx4j-anchor-dist",
				"docx4j-anchor-margin-y=\"top 72 769.9\" docx4j-anchor-dist"), null), 12);
		assertFalse(margin, margin.contains("fox:wrap"));
		String out = withRegionShapes(true, regions(page, null), 12);
		assertTrue(out, boxOf(out).contains("absolute-position=\"fixed\""));
		assertTrue(out, boxOf(out).contains("fox:wrap=\"top-and-bottom\""));
		// above the page's top, moved down onto it (p4c-06: Word's at 0 for -25)
		String above = withRegionShapes(true, regions(tabBox("topAndBottom", "451.3", "page:-25pt", "9 9 0 0"), null), 12);
		assertTrue(above, boxOf(above).contains(" top=\"3.85pt\""));
	}

	/**
	 * A header's DrawingML picture or shape wrapped top and bottom (p4a-12; p4b-10, 13): positioned, as corpus 17's rule
	 * had it where its paragraph held nothing else, and now in a paragraph of text too, and marked.  Without the hook,
	 * as before.
	 */
	@Test
	public void aHeadersWrappedPictureIsPositionedAndMarked() throws Exception {
		String pic = anchored("topAndBottom", "0", "p:0", "").replace("docx4j-anchor-dist=\"9 9 0 0\"", "docx4j-anchor-dist=\"9 9 0 12\"");
		String out = withRegionShapes(true, regions(pic, null), 12);
		org.w3c.dom.Document d = parse(out);
		org.w3c.dom.Element g = (org.w3c.dom.Element) d.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "external-graphic").item(0);
		org.w3c.dom.Element abs = (org.w3c.dom.Element) g.getParentNode().getParentNode();
		assertEquals("absolute", abs.getAttribute("absolute-position"));
		assertEquals("top-and-bottom", abs.getAttributeNS("http://xmlgraphics.apache.org/fop/extensions", "wrap"));
		assertEquals("0pt 12pt 9pt 9pt", abs.getAttributeNS("http://xmlgraphics.apache.org/fop/extensions", "wrap-distances"));
		assertEquals("0pt", ((org.w3c.dom.Element) abs.getParentNode()).getAttribute("height"));
		// square: its sides
		String square = withRegionShapes(true, regions(anchored("square", "0", "p:0", SQUARE + " docx4j-anchor-sides=\"right\""), null), 12);
		assertTrue(square, square.contains("fox:wrap=\"square\""));
		assertTrue(square, square.contains("fox:wrap-sides=\"right\""));
		assertFalse(withRegionShapes(false, regions(pic, null), 12).contains("fox:wrap"));
		// above the page's top (35.4 - 40), moved down onto it, fixed at 0 (p4c-01, 05; corpus 12363)
		org.w3c.dom.Document above = parse(withRegionShapes(true, regions(anchored("topAndBottom", "0", "p:-40", ""), null), 12));
		org.w3c.dom.Element moved = (org.w3c.dom.Element) above.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "external-graphic")
				.item(0).getParentNode().getParentNode();
		assertEquals("fixed", moved.getAttribute("absolute-position"));
		assertEquals("0pt", moved.getAttribute("top"));
		// not wrapped: nothing (p4a-42, 45)
		assertFalse(withRegionShapes(true, regions(anchored("none", "0", "p:0", ""), null), 12).contains("fox:wrap"));
	}

	/** A header's or footer's shape wholly in the side margin moves no line (Word for Mac, round regionobst2): its box,
	 *  with its side distances, misses the column; one across the column's edge does not.  */
	@Test
	public void aShapeWhollyInTheMarginMissesTheColumn() {
		// a 451pt column from the 72pt margin: x 10 to 60 on the page is -62 to -12 from the column
		assertTrue(WordLayoutFixups.missesColumn(-62, 50, 0, 0, 451));
		assertTrue(WordLayoutFixups.missesColumn(-62, 50, 0, 12, 451));     // its distance stops at the column's start
		assertFalse(WordLayoutFixups.missesColumn(-62, 50, 0, 12.5, 451));  // a distance into the column counts
		assertFalse(WordLayoutFixups.missesColumn(-32, 100, 0, 0, 451));    // x 40 to 140: across the column's edge
		assertTrue(WordLayoutFixups.missesColumn(460, 40, 9, 0, 451));      // the right margin
		assertFalse(WordLayoutFixups.missesColumn(455, 40, 9, 0, 451));     // its distance reaches back in
		assertFalse(WordLayoutFixups.missesColumn(100, 100, 9, 9, 451));
	}

	// ------------------------------------------- fop/CR-100: a paragraph-placed box kept on its page

	/** On a renderer with obstacles, line segments and anchored bands, with or without fop/CR-100's keep-on-page, at
	 *  a compatibility mode; the switches restored after. */
	private static String withKeepOnPage(boolean on, int mode, String fo) {
		Boolean wasKeep = WordLayoutFixups.keepOnPageForTest, wasBand = WordLayoutFixups.anchoredBandForTest;
		Boolean wasOn = WordLayoutFixups.obstaclesForTest, wasSegments = WordLayoutFixups.lineSegmentsForTest;
		WordLayoutFixups.keepOnPageForTest = on;
		WordLayoutFixups.anchoredBandForTest = true;
		WordLayoutFixups.obstaclesForTest = true;
		WordLayoutFixups.lineSegmentsForTest = true;
		try {
			return WordLayoutFixups.apply(fo, mode);
		} finally {
			WordLayoutFixups.keepOnPageForTest = wasKeep;
			WordLayoutFixups.anchoredBandForTest = wasBand;
			WordLayoutFixups.obstaclesForTest = wasOn;
			WordLayoutFixups.lineSegmentsForTest = wasSegments;
		}
	}

	/** As {@link #withKeepOnPage} with the capability, and docx4j.convert.out.fo.floats.narrowBoxAsObstacle on (its
	 *  default since 17.3.9 on 2.12-docx4j.5): a box with room for text beside it is kept on its page too. */
	private static String withNarrow(int mode, String fo) {
		return withNarrow(true, mode, fo);
	}

	/** As {@link #withNarrow} with docx4j.convert.out.fo.floats.narrowBoxAsObstacle=false: such a box as before. */
	private static String withNarrowOff(int mode, String fo) {
		return withNarrow(false, mode, fo);
	}

	private static String withNarrow(boolean on, int mode, String fo) {
		org.docx4j.Docx4jProperties.setProperty(WordLayoutFixups.NARROW_BOX_AS_OBSTACLE, String.valueOf(on));
		try {
			return withKeepOnPage(true, mode, fo);
		} finally {
			org.docx4j.Docx4jProperties.getProperties().remove(WordLayoutFixups.NARROW_BOX_AS_OBSTACLE);
		}
	}

	/**
	 * A marked band placed from its paragraph names the foot Word keeps it on: the body's from mode 15, the paper's
	 * below it (rounds floats0, floats1 and phase1: fz04's box ends on the body's foot in mode 15; fz11's, mode 14,
	 * stays across it, and fz72's, past the paper, ends on the paper's edge; modes 12 and 14 alike).  Without the
	 * capability the output is what it was.  A square band, which leaves room for text beside it, is marked by
	 * docx4j.convert.out.fo.floats.narrowBoxAsObstacle, on by default (off, as before: r157 didn't keep that one as
	 * Word does, probe float-foot-crossing; 2.12-docx4j.5 does).
	 */
	@Test
	public void aParagraphPlacedBandNamesTheFootItIsKeptOn() {
		WordLayoutOn.assume();
		String[] fos = { flow(anchored("topAndBottom", "0", "p:30", TOP_AND_BOTTOM)),
				flow(tabBox("topAndBottom", "451.3", "t:30pt", "9 9 0 0")),
				flow(anchored("square", "169", "p:12", SQUARE + " docx4j-anchor-sides=\"both\"")) };
		for (int i = 0; i < fos.length; i++) {
			String fo = fos[i];
			boolean square = i == 2;
			String body = square ? withNarrow(15, fo) : withKeepOnPage(true, 15, fo);
			assertTrue(body, body.contains("docx4j:anchored-band=\"word\""));
			assertEquals(body, 1, count(body, "docx4j:keep-on-page=\"body\""));
			for (int mode : new int[] { 14, 12 }) {
				String paper = square ? withNarrow(mode, fo) : withKeepOnPage(true, mode, fo);
				assertEquals(mode + ": " + paper, 1, count(paper, "docx4j:keep-on-page=\"paper\""));
			}
			String without = withKeepOnPage(false, 15, fo);
			assertFalse(without, without.contains("keep-on-page"));
			assertEquals("the marker is the only difference", without, body.replace(" docx4j:keep-on-page=\"body\"", ""));
			assertEquals("as before the capability", withAnchoredBand(true, fo), without);
			if (square) {
				assertEquals("a square band is marked by default", body, withKeepOnPage(true, 15, fo));
				assertEquals("but not with narrowBoxAsObstacle off", without, withNarrowOff(15, fo));
			}
		}
	}

	/** A band placed from the page is never moved (fz174), so it isn't marked for it; nor is a box in a list item,
	 *  which isn't a marked band at all. */
	@Test
	public void aPagePlacedBandIsNotKeptOnItsPage() {
		WordLayoutOn.assume();
		String picture = withKeepOnPage(true, 15, flow(anchored("topAndBottom", "0", "page:200", TOP_AND_BOTTOM)));
		assertTrue(picture, picture.contains("docx4j:anchored-band=\"word\""));
		assertFalse(picture, picture.contains("keep-on-page"));
		String box = withKeepOnPage(true, 15, flow(tabBox("topAndBottom", "451.3", "page:400pt", "9 9 0 0")));
		assertTrue(box, box.contains("docx4j:anchored-band=\"word\""));
		assertFalse(box, box.contains("keep-on-page"));
		String item = withKeepOnPage(true, 15, flow("<fo:list-block><fo:list-item><fo:list-item-label><fo:block/>"
				+ "</fo:list-item-label><fo:list-item-body>"
				+ anchored("topAndBottom", "0", "p:0", TOP_AND_BOTTOM) + "</fo:list-item-body></fo:list-item></fo:list-block>"));
		assertFalse(item, item.contains("keep-on-page"));
	}

	/**
	 * A wide box wrapped square at a paragraph offset, where the renderer keeps a marked box on its page: positioned
	 * at its offset, taking no room, and a marked square obstacle, its band's edges the box's border's.  Without the
	 * capability, or with docx4j.convert.out.fo.floats.wideBoxAsObstacle=false, it reserves its offset and height.
	 */
	@Test
	public void aWideSquareBoxIsAKeptObstacle() {
		WordLayoutOn.assume();
		String fo = flow(tabBox("square", "451.3", "t:30pt", "9 9 0 0"));
		String out = withKeepOnPage(true, 15, fo);
		assertTrue(out, holderOf(out).contains("height=\"0pt\""));
		assertTrue(out, boxOf(out).contains("absolute-position=\"absolute\""));
		assertTrue(out, boxOf(out).contains(" top=\"33.85pt\""));
		assertTrue(out, boxOf(out).contains("fox:wrap=\"square\""));
		assertTrue(out, boxOf(out).contains("fox:wrap-sides=\"both\""));
		assertTrue(out, boxOf(out).contains("fox:wrap-distances=\"3.85pt -3.85pt 9pt 9pt\""));
		assertTrue(out, boxOf(out).contains("docx4j:anchored-band=\"word\""));
		assertTrue(out, boxOf(out).contains("docx4j:keep-on-page=\"body\""));
		assertTrue(withKeepOnPage(true, 14, fo).contains("docx4j:keep-on-page=\"paper\""));

		String without = withKeepOnPage(false, 15, fo);
		assertFalse(without, without.contains("fox:wrap"));
		assertTrue(without, holderOf(without).contains("height=\"130pt\""));
		org.docx4j.Docx4jProperties.setProperty(WordLayoutFixups.WIDE_BOX_AS_OBSTACLE, "false");
		try {
			assertEquals("the property turns it off", without, withKeepOnPage(true, 15, fo));
		} finally {
			org.docx4j.Docx4jProperties.getProperties().remove(WordLayoutFixups.WIDE_BOX_AS_OBSTACLE);
		}
	}

	/** The marked box's top is the docx's offset whatever its paragraph's space-before, with no fox:top-space: the
	 *  renderer's band steps back over the space itself (round phase1's P2, fz153 to fz158). */
	@Test
	public void aKeptSquareBoxIsAtItsOffsetWhateverTheSpaceBefore() {
		WordLayoutOn.assume();
		String fo = flow("<fo:block>before</fo:block>" + tabBox("square", "451.3", "t:30pt", "9 9 0 0")
				.replaceFirst("<fo:block docx4j-pstyle=\"\"", "<fo:block docx4j-pstyle=\"\" space-before=\"20pt\""));
		String out = withKeepOnPage(true, 15, fo);
		assertTrue(out, boxOf(out).contains("docx4j:keep-on-page=\"body\""));
		assertTrue(out, boxOf(out).contains(" top=\"33.85pt\""));
		assertFalse(out, out.contains("fox:top-space"));
		String narrow = withNarrow(15, fo.replace("docx4j-anchor-w=\"451.3pt\"",
				"docx4j-anchor-wrap=\"square\" docx4j-anchor-w=\"144pt\""));
		assertTrue(narrow, boxOf(narrow).contains("docx4j:keep-on-page=\"body\""));
		assertTrue(narrow, boxOf(narrow).contains(" top=\"33.85pt\""));
		assertFalse(narrow, narrow.contains("fox:top-space"));
	}

	/**
	 * A narrow box wrapped square has the page's lines beside it in Word, as a narrow shape has (fz71 and fz84 with
	 * text in the box: Word's lines in the band start right of it, at x 181 and 231).  With
	 * docx4j.convert.out.fo.floats.narrowBoxAsObstacle (on by default), where the renderer keeps a marked box on its
	 * page, it is the obstacle a shape is; elsewhere, and with the property off, it carries no wrap, as before.
	 */
	@Test
	public void aNarrowSquareBoxIsAnObstacleWhereTheRendererKeepsIt() {
		WordLayoutOn.assume();
		String fo = flow(tabBox("square", "144", "t:30pt", "9 9 0 0").replace("docx4j-anchor-dist=",
				"docx4j-anchor-wrap=\"square\" docx4j-textbox-beside=\"9pt 9pt 0pt both\" docx4j-anchor-dist="));
		String out = withNarrow(15, fo);
		assertFalse("hints stripped: " + out, out.contains("docx4j-anchor") || out.contains("docx4j-textbox"));
		assertTrue(out, holderOf(out).contains("height=\"0pt\""));
		assertTrue(out, boxOf(out).contains("fox:wrap=\"square\""));
		assertTrue(out, boxOf(out).contains("fox:wrap-sides=\"both\""));
		assertTrue(out, boxOf(out).contains("fox:wrap-distances=\"3.85pt -3.85pt 9pt 9pt\""));
		assertTrue(out, boxOf(out).contains("docx4j:anchored-band=\"word\""));
		assertTrue(out, boxOf(out).contains("docx4j:keep-on-page=\"body\""));
		String without = withKeepOnPage(false, 15, fo);
		assertFalse(without, without.contains("fox:wrap"));
		assertTrue(without, holderOf(without).contains("height=\"0pt\""));
		assertEquals("on by default", out, withKeepOnPage(true, 15, fo));
		assertEquals("as before with narrowBoxAsObstacle off", without, withNarrowOff(15, fo));
		// wrapped tight, or on one side only, it is as it was: neither is measured for a box
		for (String other : new String[] { fo.replace("docx4j-anchor-wrap=\"square\"", "docx4j-anchor-wrap=\"tight\""),
				fo.replace("0pt both", "0pt left") }) {
			assertEquals(withKeepOnPage(false, 15, other), withNarrow(15, other));
		}
		// relative to the page it is as it was
		String page = fo.replace("t:30pt", "page:400pt");
		assertEquals(withKeepOnPage(false, 15, page), withNarrow(15, page));
	}

	/**
	 * A wide square box with room for a line beside it (380 of 451.3, 62 beside it after its 9pt, too little for a float band) is the kept
	 * obstacle by narrowBoxAsObstacle, on by default; with it off it is written as before, reserving its height, and
	 * only the box that clears the column (18pt or less on each side) is.  Corpus 561's figure box, 310 wide with 175
	 * beside it: as the obstacle, r157 left its band on the page before its anchor's; 2.12-docx4j.5 doesn't.
	 */
	@Test
	public void aWideSquareBoxWithRoomBesideItIsAsBeforeWithTheSwitchOff() {
		WordLayoutOn.assume();
		String fo = flow(tabBox("square", "380", "t:30pt", "9 9 0 0"));
		String without = withKeepOnPage(false, 15, fo);
		assertEquals(without, withNarrowOff(15, fo));
		String narrow = withNarrow(15, fo);
		assertEquals("on by default", narrow, withKeepOnPage(true, 15, fo));
		assertTrue(narrow, boxOf(narrow).contains("fox:wrap=\"square\""));
		assertTrue(narrow, boxOf(narrow).contains("docx4j:keep-on-page=\"body\""));
		assertTrue(WordLayoutFixups.clearsColumn(0, 451.3, 9, 9, 451.3));
		assertTrue(WordLayoutFixups.clearsColumn(20, 420, 9, 9, 451.3));
		assertFalse(WordLayoutFixups.clearsColumn(0, 300, 9, 9, 451.3));
		assertFalse(WordLayoutFixups.clearsColumn(184.55, 310.43, 9, 9, 474.85));
	}

	/**
	 * A picture no taller than the body whose offset with its height passes the body's height stays the marked band
	 * where the renderer keeps it on its page, which moves it up to the foot (fz06: 700 under its anchor, drawn at
	 * 669.9 to 769.9); without the capability it is drawn where its offset lands, unwrapped, as before.
	 */
	@Test
	public void aPictureTooLowUnderItsAnchorStaysABandWhereTheRendererKeepsIt() {
		WordLayoutOn.assume();
		String fo = page(anchored("topAndBottom", "0", "p:800", TOP_AND_BOTTOM));
		String out = withKeepOnPage(true, 15, fo);
		assertTrue(out, out.contains("fox:wrap=\"top-and-bottom\""));
		assertTrue(out, out.contains("docx4j:keep-on-page=\"body\""));
		assertTrue(out, out.contains("top=\"800pt\""));
		String without = withKeepOnPage(false, 15, fo);
		assertFalse(without, without.contains("fox:wrap"));
		assertTrue(without, without.contains("top=\"800pt\""));
	}

	/**
	 * A text-anchored frame beside which text may run, its paragraph shaded: the paragraph it is anchored before is
	 * the next sibling of the block its shading put round it, so it is found, and the frame is the float at its
	 * {@code w:y}; and its exact height is the frame's, its shading filling it (round floats1's fz87: Word's fill 150 by
	 * 140, 100 below the next paragraph's top).  It had stayed in the flow, a line high.
	 */
	@Test
	public void aShadedTextAnchoredFrameIsFloatedAtItsOffsetAndExactHeight() {
		String spec = "margin:text:0:2000:::3000:2800:exact:around::180::";
		String out = WordLayoutFixups.apply(page("<fo:block>before</fo:block>"
				+ "<fo:block background-color=\"#E2EFDA\"><fo:block docx4j-frame=\"" + spec + "\" background-color=\"#E2EFDA\">"
				+ "Frame.</fo:block></fo:block><fo:block>anchor</fo:block>"), 15);
		assertTrue(out, out.contains("<fo:float"));
		assertTrue("in the paragraph after it: " + out, out.indexOf("<fo:float") < out.indexOf("Frame.")
				&& out.indexOf("Frame.") < out.indexOf("anchor"));
		assertTrue(out, out.contains("<fo:block-container background-color=\"#E2EFDA\" end-indent=\"0pt\" height=\"140pt\""));
		assertTrue(out, out.contains("fox:float-offset=\"100pt\"") || out.contains("padding-top=\"100pt\""));
		assertFalse("the emptied shading block is gone: " + out,
				out.contains("<fo:block background-color=\"#E2EFDA\"/>"));
		// no exact height: as tall as its text, as before
		String auto = WordLayoutFixups.apply(page("<fo:block docx4j-frame=\"margin:text:0:2000:::3000:::around::180::\">"
				+ "Frame.</fo:block><fo:block>anchor</fo:block>"), 15);
		assertTrue(auto, auto.contains("<fo:float"));
		assertFalse(auto, auto.contains("height=\"140pt\""));
	}
}
