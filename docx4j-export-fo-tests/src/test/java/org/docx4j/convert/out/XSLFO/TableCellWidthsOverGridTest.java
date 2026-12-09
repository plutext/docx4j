/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.writer.AbstractTableWriter;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A fixed-layout table whose cells agree with one another and with the table's
 * {@code w:tblW} on widths its {@code w:tblGrid} does not have is laid out on the cells, as
 * Word lays it out: measured on Word's PDF of the table-fixed-conflicting-grid probe
 * ({@code w:tblW} 10116, mode 15; its cases a, b and c).  With cell spacing the columns
 * are the cells and their spacing (the table-cellspacing-autofit-compat probes' fixed
 * tables).  The grid stands where the rows
 * disagree with one another (a Word compare's merged grid), where the cells repeat it, in
 * an autofit table, in a table nested in a cell, and with
 * {@code docx4j.convert.out.fo.tables.refitStaleGrid=false}.  Both FO pathways.
 */
public class TableCellWidthsOverGridTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

	/** A4 portrait with 1in margins: a 9026 twip (451.3pt) text column. */
	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>";

	private static final int[] FLAGS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static final String FIXED = "<w:tblLayout w:type=\"fixed\"/>";

	private static String pathway(int flags) {
		return flags == Docx4J.FLAG_NONE ? "visitor: " : "XSLT: ";
	}

	/** A cell of the given width in twips, spanning {@code span} grid columns. */
	private static String cell(int tcW, int span) {
		return "<w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"" + tcW + "\"/>"
				+ (span > 1 ? "<w:gridSpan w:val=\"" + span + "\"/>" : "") + "</w:tcPr>"
				+ "<w:p><w:r><w:t>c</w:t></w:r></w:p></w:tc>";
	}

	private static String row(String trPr, String... cells) {
		return "<w:tr>" + (trPr == null ? "" : "<w:trPr>" + trPr + "</w:trPr>") + String.join("", cells) + "</w:tr>";
	}

	/** A row of single-column cells. */
	private static String row(int... tcW) {
		StringBuilder sb = new StringBuilder("<w:tr>");
		for (int w : tcW) sb.append(cell(w, 1));
		return sb.append("</w:tr>").toString();
	}

	private static String table(int tblW, String layout, int[] grid, String... rows) {
		return table("<w:tblW w:w=\"" + tblW + "\" w:type=\"dxa\"/>" + layout, grid, rows);
	}

	/** w:tblW auto and a cell spacing of 50 twips. */
	private static final String SPACED = "<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblCellSpacing w:w=\"50\" w:type=\"dxa\"/>";

	private static String table(String tblPr, int[] grid, String... rows) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>" + tblPr + "</w:tblPr><w:tblGrid>");
		for (int g : grid) sb.append("<w:gridCol w:w=\"" + g + "\"/>");
		return sb.append("</w:tblGrid>").append(String.join("", rows)).append("</w:tbl>").toString();
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart().setWordCompatSetting("compatibilityMode", "15");
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "<w:p/>" + SECT_PR + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new java.io.ByteArrayInputStream(baos.toByteArray()));
	}

	/** The n-th fo:table's column widths in twips (0 the first table, 1 one nested in it). */
	private static double[] columns(String body, int flags, int n) throws Exception {
		NodeList tables = fo(body, flags).getElementsByTagNameNS(FO_NS, "table");
		assertTrue("fo:table " + n, tables.getLength() > n);
		java.util.List<Double> out = new java.util.ArrayList<>();
		for (org.w3c.dom.Node c = tables.item(n).getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof Element && "table-column".equals(c.getLocalName())) {
				out.add(twips(((Element) c).getAttribute("column-width")));
			}
		}
		double[] a = new double[out.size()];
		for (int i = 0; i < a.length; i++) a[i] = out.get(i);
		return a;
	}

	private static double twips(String length) {
		double v = Double.parseDouble(length.substring(0, length.length() - 2));
		if (length.endsWith("pt")) return v * 20;
		if (length.endsWith("in")) return v * 1440;
		if (length.endsWith("mm")) return v * 1440 / 25.4;
		throw new IllegalArgumentException(length);
	}

	private static void assertColumns(String message, double[] expected, double[] actual) {
		assertEquals(message + ": columns", expected.length, actual.length);
		for (int i = 0; i < expected.length; i++) {
			assertEquals(message + ": column " + (i + 1), expected[i], actual[i], 1.5);
		}
	}

	/** Case a: the grid sums to the table's width and the cells divide it otherwise.  Cells
	 *  of 2000 / 5000 / 3116 over a grid of 3 x 3372: Word's rules at 72.3, 172.4, 422.3
	 *  and 578.4pt (100.1 / 249.9 / 156.1pt).  docx4j drew 3 x 168.6pt. */
	@Test
	public void theCellsDivideTheWidthNotTheGrid() throws Exception {
		String body = table(10116, FIXED, new int[] { 3372, 3372, 3372 }, row(2000, 5000, 3116), row(2000, 5000, 3116));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 2000, 5000, 3116 }, columns(body, flags, 0));
		}
	}

	/** Case b: a grid 1.6 times the table's width, the cells summing to the width.  Cells of
	 *  3 x 3372 over a grid of 3 x 5396: Word's rules at 72.3, 241.1, 409.6 and 578.4pt.
	 *  docx4j drew 3 x 269.8pt, the third column off the page. */
	@Test
	public void aGridWiderThanTheCellsAndTheWidthGivesWay() throws Exception {
		String body = table(10116, FIXED, new int[] { 5396, 5396, 5396 }, row(3372, 3372, 3372), row(3372, 3372, 3372));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 3372, 3372, 3372 }, columns(body, flags, 0));
		}
	}

	/** A cell narrower than its margins (80 twips beside margins of 75 + 120): Word raises such a column to its
	 *  margins and about 20 (FixedTableGrids) and takes the rest from the others, as its re-saved grid says, so the grid
	 *  stands (real3's 14_de-DE_num_tbl_299, whose re-save has 1061 / 1322 / 7712 / 5 x 215 under cells of 1120 / 1400
	 *  / 8250 / 5 x 80, the 80s with those margins).  @since 17.3.9 */
	@Test
	public void aCellNarrowerThanItsMarginsKeepsTheGrid() throws Exception {
		int[] grid = { 1061, 1322, 7712, 215, 215, 215, 215, 215 };
		String narrow = "<w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"80\"/><w:tcMar><w:left w:w=\"75\" w:type=\"dxa\"/>"
				+ "<w:right w:w=\"120\" w:type=\"dxa\"/></w:tcMar></w:tcPr><w:p><w:r><w:t>c</w:t></w:r></w:p></w:tc>";
		String r = row(null, cell(1120, 1), cell(1400, 1), cell(8250, 1), narrow, narrow, narrow, narrow, narrow);
		String body = table(11170, FIXED, grid, r, r);
		double[] expected = new double[grid.length];
		for (int i = 0; i < grid.length; i++) expected[i] = grid[i];
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), expected, columns(body, flags, 0));
		}
	}

	/** A spanning cell that is the sum of its columns agrees with them. */
	@Test
	public void aSpanningCellThatSumsItsColumnsAgrees() throws Exception {
		String body = table(10116, FIXED, new int[] { 3372, 3372, 3372 }, row(2000, 5000, 3116),
				row(null, cell(7000, 2), cell(3116, 1)));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 2000, 5000, 3116 }, columns(body, flags, 0));
		}
	}

	/** Case c: rows of w:gridBefore / w:gridAfter and of a w:gridSpan whose cells repeat the
	 *  grid are drawn on the grid; the w:wBefore of 1000 and w:wAfter of 2000 move nothing
	 *  (Word's second row starts at 198.8pt, the second column's edge). */
	@Test
	public void cellsOnTheGridKeepIt() throws Exception {
		String body = table(10116, FIXED, new int[] { 2529, 2529, 2529, 2529 }, row(2529, 2529, 2529, 2529),
				row("<w:gridBefore w:val=\"1\"/><w:gridAfter w:val=\"1\"/><w:wBefore w:w=\"1000\" w:type=\"dxa\"/>"
						+ "<w:wAfter w:w=\"2000\" w:type=\"dxa\"/>", cell(2529, 1), cell(2529, 1)),
				row(null, cell(7587, 3), cell(2529, 1)));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 2529, 2529, 2529, 2529 }, columns(body, flags, 0));
		}
	}

	/** Rows that disagree with one another - the grid a Word compare merges from two tables - are laid out on shared
	 *  edges from their cells, narrowed to the table's width above each cell's minimum (FixedTableGrids; gold-w20's
	 *  fixed-grid-source s7, rows of 2000/5000/2026 and 5000/2000/2026 on 9026: Word's 3737, 3737, 1552).  Until
	 *  17.3.9 the grid as written. */
	@Test
	public void rowsThatDisagreeAreLaidOutOnTheirCells() throws Exception {
		String body = table(10116, FIXED, new int[] { 3372, 3372, 3372 }, row(2000, 5000, 3116), row(5000, 2000, 3116));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 3848, 3848, 2420 }, columns(body, flags, 0));
		}
	}

	/** A grid edge no cell ends on is no column (FixedTableGrids: table-compare-merged-grid's second table, 20 columns
	 *  re-saved as 16), and cells that sum to the table's width are its columns (case a): the spanning cell's 7000 and
	 *  the 3116.  Until 17.3.9 the grid as written. */
	@Test
	public void aGridEdgeNoCellEndsOnIsDropped() throws Exception {
		String body = table(10116, FIXED, new int[] { 3372, 3372, 3372 }, row(null, cell(7000, 2), cell(3116, 1)));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 7000, 3116 }, columns(body, flags, 0));
		}
	}

	/** Cells that do not sum to the table's width are another rule's
	 *  (TableStatedWidthTest): here the grid agrees with the width and stands. */
	@Test
	public void cellsOffTheTablesWidthAreNotThisRules() throws Exception {
		String body = table(10116, FIXED, new int[] { 3372, 3372, 3372 }, row(2000, 2000, 2000));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 3372, 3372, 3372 }, columns(body, flags, 0));
		}
	}

	/** A table nested in a cell is resolved as a table in the body (FixedTableGrids): cells summing to its width are
	 *  its columns, as case a.  Not measured nested; until 17.3.9 the grid, which was thought to answer to its
	 *  container. */
	@Test
	public void aNestedTableIsLaidOutOnItsCells() throws Exception {
		String inner = table(6000, FIXED, new int[] { 3000, 3000 }, row(2000, 4000));
		String body = "<w:tbl><w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"9026\"/>"
				+ "</w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:type=\"dxa\" w:w=\"9026\"/></w:tcPr><w:p/>" + inner
				+ "<w:p/></w:tc></w:tr></w:tbl>";
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 2000, 4000 }, columns(body, flags, 1));
		}
	}

	/** With cell spacing a cell's w:tcW is the cell alone: Word's column is the cell and
	 *  twice the spacing, and the spacing again in the first and last columns.  Fixed tables
	 *  of auto width, spacing 50, three cells of 2858 over a grid of 3 x 2858: Word re-saves
	 *  3008 / 2958 / 3008 in modes 12, 14 and 15 (the cells' text 147.9pt apart).  In the FO
	 *  the first and last columns are the grid's less one spacing, the table's edge being
	 *  the fo:table's own: 3 x 2958, where the grid as written gave 2808 / 2858 / 2808. */
	@Test
	public void cellSpacingIsAddedToTheCells() throws Exception {
		String body = table(SPACED + FIXED, new int[] { 2858, 2858, 2858 }, row(2858, 2858, 2858), row(2858, 2858, 2858));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 2958, 2958, 2958 }, columns(body, flags, 0));
		}
	}

	/** The same over the measure (three cells of 3129 on a 9026-twip column): a fixed
	 *  table is not narrowed, Word's grid 3279 / 3229 / 3279. */
	@Test
	public void aFixedSpacedTableOverTheMeasureIsNotNarrowed() throws Exception {
		String body = table(SPACED + FIXED, new int[] { 3129, 3129, 3129 }, row(3129, 3129, 3129));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 3229, 3229, 3229 }, columns(body, flags, 0));
		}
	}

	/** Word's own grid for such a table - the cells and their spacing - stands. */
	@Test
	public void aSpacedGridWordWroteStands() throws Exception {
		String body = table(SPACED + FIXED, new int[] { 3008, 2958, 3008 }, row(2858, 2858, 2858));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags), new double[] { 2958, 2958, 2958 }, columns(body, flags, 0));
		}
	}

	/** Not measured with a spanning cell or a stated table width: the grid. */
	@Test
	public void aSpacedTableWithASpanOrAWidthKeepsItsGrid() throws Exception {
		String spanned = table(SPACED + FIXED, new int[] { 2858, 2858, 2858 }, row(2858, 2858, 2858),
				row(null, cell(5816, 2), cell(2858, 1)));
		String stated = table("<w:tblW w:w=\"8574\" w:type=\"dxa\"/><w:tblCellSpacing w:w=\"50\" w:type=\"dxa\"/>" + FIXED,
				new int[] { 2858, 2858, 2858 }, row(2858, 2858, 2858));
		for (int flags : FLAGS) {
			assertColumns(pathway(flags) + "span", new double[] { 2808, 2858, 2808 }, columns(spanned, flags, 0));
			assertColumns(pathway(flags) + "width", new double[] { 2808, 2858, 2808 }, columns(stated, flags, 0));
		}
	}

	/** docx4j.convert.out.fo.tables.refitStaleGrid=false draws the grid as written. */
	@Test
	public void theSwitchKeepsTheGrid() throws Exception {
		String body = table(10116, FIXED, new int[] { 3372, 3372, 3372 }, row(2000, 5000, 3116));
		Docx4jProperties.setProperty(AbstractTableWriter.REFIT_STALE_GRID, false);
		try {
			for (int flags : FLAGS) {
				assertColumns(pathway(flags), new double[] { 3372, 3372, 3372 }, columns(body, flags, 0));
			}
		} finally {
			Docx4jProperties.setProperty(AbstractTableWriter.REFIT_STALE_GRID, true);
		}
	}
}
