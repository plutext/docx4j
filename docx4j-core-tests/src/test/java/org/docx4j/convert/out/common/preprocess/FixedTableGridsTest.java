/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.

    docx4j is licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.

    You may obtain a copy of the License at

        http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

 */
package org.docx4j.convert.out.common.preprocess;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionFeatures;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.CTTrPrBase;
import org.docx4j.wml.Document;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblGridCol;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.After;
import org.junit.Test;

/**
 * A fixed table's grid resolved as Word resolves it (FixedTableGrids; the fidelity register's cause
 * fixed-table-conflicting-grid), against Word 365's re-saves and PDFs of the probes table-fixed-conflicting-grid
 * (bridge round gold-w2), table-compare-merged-grid (gold-w5), touching-tables-&lt;variant&gt; (gold-w19) and
 * fixed-grid-source, -union, -rowlen and -shrink (gold-w20).  The
 * tables are re-typed from the probes' structure: widths and spans only.
 *
 * <p>A row is written as in the probes' reader: {@code b1} or {@code b1=1000} a w:gridBefore (and its w:wBefore),
 * cells as {@code tcW} or {@code tcW:span} ({@code -} states no width, {@code 1809%} a percentage), {@code a2} or
 * {@code a2=720} a w:gridAfter (and its w:wAfter).</p>
 */
public class FixedTableGridsTest {

	private static final String W = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\"";

	private static final String DXA_10116 = "<w:tblW w:w=\"10116\" w:type=\"dxa\"/>";
	private static final String FIXED = "<w:tblLayout w:type=\"fixed\"/>";

	/** How far, in twips a column, the rule may be from Word's re-saved grid: 4 on the probes (rounding; one column
	 *  under spanning cells only, 148 for Word's 151). */
	private static final long WORD = 4;

	@After
	public void reset() {
		Docx4jProperties.setProperty(FixedTableGrids.PROPERTY, true);
		Docx4jProperties.setProperty(TouchingTables.PROPERTY, true);
	}

	// ---------------------------------------------------------------- building the cases

	private static String tbl(String tblPr, int[] grid, String... rows) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>").append(tblPr).append("</w:tblPr><w:tblGrid>");
		for (int g : grid) sb.append("<w:gridCol w:w=\"").append(g).append("\"/>");
		sb.append("</w:tblGrid>");
		for (String row : rows) {
			StringBuilder trPr = new StringBuilder(), widths = new StringBuilder(), cells = new StringBuilder();
			for (String tok : row.trim().split("\\s+")) {
				if (tok.startsWith("b") || tok.startsWith("a")) {
					String name = tok.startsWith("b") ? "Before" : "After";
					String[] p = tok.substring(1).split("=");
					trPr.append("<w:grid").append(name).append(" w:val=\"").append(p[0]).append("\"/>");
					if (p.length > 1) {
						boolean pct = p[1].endsWith("%");
						widths.append("<w:w").append(name).append(" w:w=\"").append(pct ? p[1].substring(0, p[1].length() - 1) : p[1])
								.append("\" w:type=\"").append(pct ? "pct" : "dxa").append("\"/>");
					}
					continue;
				}
				String[] p = tok.split(":");
				cells.append("<w:tc><w:tcPr>");
				if (!"-".equals(p[0])) {
					boolean pct = p[0].endsWith("%");
					cells.append("<w:tcW w:w=\"").append(pct ? p[0].substring(0, p[0].length() - 1) : p[0])
							.append("\" w:type=\"").append(pct ? "pct" : "dxa").append("\"/>");
				}
				if (p.length > 1) cells.append("<w:gridSpan w:val=\"").append(p[1]).append("\"/>");
				cells.append("</w:tcPr><w:p><w:r><w:t>x</w:t></w:r></w:p></w:tc>");
			}
			sb.append("<w:tr>");
			if (trPr.length() > 0) sb.append("<w:trPr>").append(trPr).append(widths).append("</w:trPr>");
			sb.append(cells).append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	private static WordprocessingMLPackage pkg(String blocks) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body><w:p/>" + blocks + "<w:p/></w:body></w:document>"));
		return pkg;
	}

	private static Tbl first(List<Object> blocks) {
		for (Object o : blocks) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tbl) return (Tbl) u;
		}
		return null;
	}

	/** The table after the step, which must have rewritten it. */
	private static Tbl resolved(String table) throws Exception {
		WordprocessingMLPackage pkg = pkg(table);
		assertEquals("tables rewritten", 1, FixedTableGrids.process(pkg));
		return first(pkg.getMainDocumentPart().getContent());
	}

	/** The step leaves the table exactly as it is. */
	private static void untouched(String table) throws Exception {
		WordprocessingMLPackage pkg = pkg(table);
		String before = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
		assertEquals("tables rewritten", 0, FixedTableGrids.process(pkg));
		assertEquals(before, XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false));
	}

	private static List<Long> grid(Tbl t) {
		List<Long> g = new ArrayList<Long>();
		for (TblGridCol c : t.getTblGrid().getGridCol()) g.add(c.getW().longValue());
		return g;
	}

	private static void assertGrid(long tolerance, Tbl t, long... word) {
		List<Long> g = grid(t);
		assertEquals("columns in " + g, word.length, g.size());
		long sum = 0, wordSum = 0;
		for (int i = 0; i < word.length; i++) {
			assertTrue("column " + i + " of " + g + ": Word's is " + word[i], Math.abs(g.get(i) - word[i]) <= tolerance);
			sum += g.get(i);
			wordSum += word[i];
		}
		assertEquals("the grid's sum", wordSum, sum);
	}

	private static List<Tr> rows(Tbl t) {
		List<Tr> rows = new ArrayList<Tr>();
		for (Object o : t.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tr) rows.add((Tr) u);
		}
		return rows;
	}

	/** A row as Word's re-save shows it: gridBefore, the cells' spans, gridAfter, as "b|s,s|a". */
	private static String shape(Tr tr) {
		StringBuilder sb = new StringBuilder();
		sb.append(gridValue(tr, "gridBefore")).append('|');
		boolean first = true;
		for (Object o : tr.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (!(u instanceof Tc)) continue;
			Tc tc = (Tc) u;
			if (!first) sb.append(',');
			first = false;
			sb.append(tc.getTcPr() == null || tc.getTcPr().getGridSpan() == null ? 1 : tc.getTcPr().getGridSpan().getVal().intValue());
		}
		return sb.append('|').append(gridValue(tr, "gridAfter")).toString();
	}

	private static int gridValue(Tr tr, String name) {
		if (tr.getTrPr() == null) return 0;
		for (JAXBElement<?> e : tr.getTrPr().getCnfStyleOrDivIdOrGridBefore()) {
			if (!name.equals(e.getName().getLocalPart())) continue;
			Object v = e.getValue();
			BigInteger n = v instanceof CTTrPrBase.GridBefore ? ((CTTrPrBase.GridBefore) v).getVal()
					: ((CTTrPrBase.GridAfter) v).getVal();
			return n.intValue();
		}
		return 0;
	}

	private static boolean has(Tr tr, String name) {
		if (tr.getTrPr() == null) return false;
		for (JAXBElement<?> e : tr.getTrPr().getCnfStyleOrDivIdOrGridBefore()) {
			if (name.equals(e.getName().getLocalPart())) return true;
		}
		return false;
	}

	/** The widths a row's cells are drawn at on the table's grid. */
	private static List<Long> drawn(Tbl t, Tr tr) {
		List<Long> g = grid(t), out = new ArrayList<Long>();
		int c = gridValue(tr, "gridBefore");
		for (Object o : tr.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (!(u instanceof Tc)) continue;
			Tc tc = (Tc) u;
			int s = tc.getTcPr() == null || tc.getTcPr().getGridSpan() == null ? 1 : tc.getTcPr().getGridSpan().getVal().intValue();
			long w = 0;
			for (int k = c; k < c + s; k++) w += g.get(k);
			out.add(w);
			c += s;
		}
		return out;
	}

	// ---------------------------------------------------------------- table-fixed-conflicting-grid (gold-w2)

	/** Case a: cells of 2000 / 5000 / 3116 over a grid of 3 x 3372. Word's re-save: 2000, 5000, 3116. */
	@Test
	public void cellsOverAnEvenGrid() throws Exception {
		Tbl t = resolved(tbl(DXA_10116 + FIXED, new int[] { 3372, 3372, 3372 }, "2000 5000 3116"));
		assertEquals(Arrays.asList(2000L, 5000L, 3116L), grid(t));
	}

	/** Case b: cells of 3 x 3372 over a grid 1.6 times the table's width. Word's re-save: 3 x 3372. */
	@Test
	public void gridWiderThanTheTable() throws Exception {
		Tbl t = resolved(tbl(DXA_10116 + FIXED, new int[] { 5396, 5396, 5396 }, "3372 3372 3372"));
		assertEquals(Arrays.asList(3372L, 3372L, 3372L), grid(t));
	}

	/** Case c: a row whose w:wBefore (1000) and w:wAfter (2000) are less than the columns they stand for. Word's
	 *  re-save keeps the grid and the row: nothing to do. */
	@Test
	public void widthsBeforeAndAfterLessThanTheirColumns() throws Exception {
		untouched(tbl(DXA_10116 + FIXED, new int[] { 2529, 2529, 2529, 2529 }, "2529 2529 2529 2529",
				"b1=1000 2529 2529 a1=2000", "7587:3 2529"));
	}

	// ---------------------------------------------------------------- table-compare-merged-grid (gold-w5)

	private static final String[] COMPARE_1 = { "2977:3 992 1418 982 984 964 964 835 835", "2977 992 1418 982 984 964:4 964 835" };

	/** The first table's two rows, whose cells sum to 13490 in a table of 10116, here on a grid of the second row's
	 *  cells. Word's grid for them (the probe's, and Word's re-save of it): 2127, 758, 1052, 758, 1052, 751, 752,
	 *  739, 739, 739, 649 - each column 236 and 0.636 of what its cell has above that. */
	@Test
	public void rowsWiderThanTheTable() throws Exception {
		Tbl t = resolved(tbl(DXA_10116 + FIXED, new int[] { 2977, 992, 1418, 992, 1418, 982, 984, 964, 964, 964, 835 }, COMPARE_1));
		assertGrid(WORD, t, 2127, 758, 1052, 758, 1052, 751, 752, 739, 739, 739, 649);
		assertEquals("0|3,1,1,1,1,1,1,1,1|0", shape(rows(t).get(0)));
		assertEquals("0|1,1,1,1,1,4,1,1|0", shape(rows(t).get(1)));
	}

	private static final int[] COMPARE_2_GRID = { 5, 247, 123, 124, 247, 247, 1134, 992, 850, 284, 708, 284, 708, 1205, 2089,
			2185, 984, 1966, 964, 835 };

	private static final String[] COMPARE_2 = { "2977:9 992:2 1418:2 982 984:2 964 964:2 835",
			"2977:11 992:2 1418 982:2 984 964 964 835", "b1 988:5 1134 992 1134:2 992:2 4002:3 a5",
			"b1 2977 992 1418 982 984 964 964 835:2 835:2 835:3 a5" };

	/** The second table (aeb0ace263's table 3, as Word's re-save of that document has it): a compare's merged grid of
	 *  20 columns summing to 16181 in a table of 10116, two rows of the newer table and two of the older, which leave
	 *  a column before and five after. Word's re-save of the probe: 16 columns, the spans below, w:gridAfter 4. */
	@Test
	public void compareMergedGrid() throws Exception {
		Tbl t = resolved(tbl(DXA_10116 + FIXED, COMPARE_2_GRID, COMPARE_2));
		assertGrid(WORD, t, 1183, 497, 644, 493, 495, 547, 498, 547, 498, 151, 645, 901, 495, 488, 488, 1546);
		assertEquals("0|7,1,2,1,1,1,2,1|0", shape(rows(t).get(0)));
		assertEquals("0|8,2,1,1,1,1,1,1|0", shape(rows(t).get(1)));
		assertEquals("0|5,1,1,1,1,3|4", shape(rows(t).get(2)));
		assertEquals("0|1,1,1,1,1,1,1,1,1,3|4", shape(rows(t).get(3)));
		// the 5-twip column before the older rows is no column: their w:gridBefore goes
		assertTrue(!has(rows(t).get(2), "gridBefore"));
		// Word's PDF of aeb0ace263 draws the older table's first row (the third here) 3309, 543, 499, 543, 499 and
		// 1719 twips wide, read off the rules between its cells (to 10 twips): within 1.3pt of these
		long[] pdf = { 3309, 543, 499, 543, 499, 1719 };
		List<Long> ours = drawn(t, rows(t).get(2));
		for (int i = 0; i < pdf.length; i++) {
			assertTrue("cell " + i + " of " + ours, Math.abs(ours.get(i) - pdf[i]) <= 26);
		}
	}

	private static final int[] COMPARE_3_GRID = { 5, 489, 5, 489, 5, 1129, 5, 987, 5, 1129, 5, 987, 5, 2198, 5, 959, 5, 830, 5 };

	private static final String[] COMPARE_3 = { "b1 2977:2 992:2 1418:2 982:2 984:2 964:2 964:4 835:2",
			"b1 2977:4 992:2 1418:2 982:2 984:2 964:2 964:2 835:2", "b1 988:4 1134:2 992:2 1134:2 992:2 4002:6",
			"2977:2 992:2 1418:2 982:2 984:2 964:2 964:4 835:2 a1", "2977:4 992:2 1418:2 982:2 984:2 964:2 964:2 835:2 a1" };

	/** The third table (aeb0ace263's table 5): 5-twip columns between the real ones, summing to 9247 in a table of
	 *  10116, every cell spanning one of each. Word's re-save: 9 columns, no sliver, no row before or after. Word's
	 *  PDF of aeb0ace263 draws the older row 3060, 1109, 1114, 897, 798, 3145. */
	@Test
	public void compareSlivers() throws Exception {
		Tbl t = resolved(tbl(DXA_10116 + FIXED, COMPARE_3_GRID, COMPARE_3));
		assertGrid(WORD, t, 2263, 795, 1110, 1110, 900, 795, 774, 774, 1595);
		assertEquals("0|1,1,1,1,1,1,2,1|0", shape(rows(t).get(0)));
		assertEquals("0|2,1,1,1,1,1,1,1|0", shape(rows(t).get(1)));
		assertEquals("0|2,1,1,1,1,3|0", shape(rows(t).get(2)));
		assertEquals("0|1,1,1,1,1,1,2,1|0", shape(rows(t).get(3)));
		assertEquals("0|2,1,1,1,1,1,1,1|0", shape(rows(t).get(4)));
		assertTrue(!has(rows(t).get(3), "gridAfter"));
		long[] pdf = { 3060, 1109, 1114, 897, 798, 3145 };
		List<Long> ours = drawn(t, rows(t).get(2));
		for (int i = 0; i < pdf.length; i++) {
			assertTrue("cell " + i + " of " + ours, Math.abs(ours.get(i) - pdf[i]) <= 10);
		}
	}

	// ---------------------------------------------------------------- Word's re-saves are left alone

	/** Word's re-saves of the three compare tables: the rule gives each its own grid back (to 4 twips), so the step
	 *  changes nothing in a document Word has saved. */
	@Test
	public void wordsResavesOfTheCompareTablesUntouched() throws Exception {
		untouched(tbl(DXA_10116 + FIXED, new int[] { 2127, 758, 1052, 758, 1052, 751, 752, 739, 739, 739, 649 }, COMPARE_1));
		untouched(tbl(DXA_10116 + FIXED, new int[] { 1183, 497, 644, 493, 495, 547, 498, 547, 498, 151, 645, 901, 495, 488, 488, 1546 },
				"2977:7 992 1418:2 982 984 964 964:2 835", "2977:8 992:2 1418 982 984 964 964 835",
				"988:5 1134 992 1134 992 4002:3 a4=6934", "2977 992 1418 982 984 964 964 835 835 835:3 a4=6934"));
		untouched(tbl(DXA_10116 + FIXED, new int[] { 2263, 795, 1110, 1110, 900, 795, 774, 774, 1595 },
				"2977 992 1418 982 984 964 964:2 835", "2977:2 992 1418 982 984 964 964 835", "988:2 1134 992 1134 992 4002:3",
				"2977 992 1418 982 984 964 964:2 835", "2977:2 992 1418 982 984 964 964 835"));
	}

	/** Word's re-saves of the joined touching tables (gold-w19): ind, with its 6-twip column before B's rows;
	 *  tracked-deleted; width; grid-shift, with its 113-twip column. */
	@Test
	public void wordsResavesOfTheJoinedTablesUntouched() throws Exception {
		String w9026 = "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>" + FIXED;
		untouched(tbl(w9026, new int[] { 6, 4178, 4178, 664 }, "4513:2 4513 a1=720", "b1 4513 4513:2"));
		untouched(tbl(w9026, new int[] { 4457, 4457, 112 }, "4513 4513 a1=113", "4513 4513:2"));
		untouched(tbl(w9026, new int[] { 3500, 1013, 2487, 2026 }, "4513:2 4513:2", "3500 3500:2 a1=2026"));
		untouched(tbl(w9026, new int[] { 4400, 113, 4513 }, "4513:2 4513", "4400 4626:2"));
	}

	/** A table whose cells repeat its grid, which fits its width: not touched, a 5-twip column and all. */
	@Test
	public void agreeingTableUntouched() throws Exception {
		untouched(tbl(DXA_10116 + FIXED, new int[] { 5, 5053, 5058 }, "5058:2 5058", "b1 5053 5058"));
		untouched(tbl("<w:tblW w:w=\"0\" w:type=\"auto\"/>" + FIXED, new int[] { 3000, 3000 }, "3000 3000", "- 3000"));
	}

	// ---------------------------------------------------------------- the fixed-grid probes (gold-w20)

	private static final String DXA_9026 = "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>";

	private static void word(int[] grid, String[] rows, long... wordsGrid) throws Exception {
		assertGrid(WORD, resolved(tbl(DXA_9026 + FIXED, grid, rows)), wordsGrid);
	}

	private static String[] r(String... rows) {
		return rows;
	}

	/** fixed-grid-source: where the widths come from. Cells short of the table's width are widened to it alike,
	 *  cells over it narrowed, whatever the grid says; rows that disagree share columns. */
	@Test
	public void source() throws Exception {
		word(new int[] { 3009, 3009, 3008 }, r("2000 3000 2000"), 2579, 3868, 2579);
		// Word's 3008, 3009, 3009 is this grid to a twip: nothing to do
		untouched(tbl(DXA_9026 + FIXED, new int[] { 3009, 3009, 3008 }, "4000 4000 4000"));
		word(new int[] { 4000, 4000, 4000 }, r("4000 4000 4000"), 3008, 3009, 3009);
		word(new int[] { 3009, 3009, 3008 }, r("2000 5000 2026", "5000 2000 2026"), 3737, 3737, 1552);
		// cells that agree with a grid short of the table's width are the writers' to widen (Word: 2579, 3868, 2579),
		// as they did before this step; and a table of no stated width keeps its 12000 (Word's re-save too)
		untouched(tbl(DXA_9026 + FIXED, new int[] { 2000, 3000, 2000 }, "2000 3000 2000"));
		untouched(tbl(DXA_9026 + FIXED, new int[] { 2000, 3000, 2000 }, "- - -"));
		untouched(tbl("<w:tblW w:w=\"0\" w:type=\"auto\"/>" + FIXED, new int[] { 4000, 4000, 4000 }, "4000 4000 4000"));
	}

	/** fixed-grid-union: rows whose edges differ. On a grid that has both rows' edges nothing changes, however narrow
	 *  the column between them (Word's re-saves keep slivers of 6, 20, 57, 113 and 200 twips); on a grid of two
	 *  columns the rows share them. */
	@Test
	public void union() throws Exception {
		untouched(tbl(DXA_9026 + FIXED, new int[] { 3000, 1513, 4513 }, "4513:2 4513", "3000 6026:2"));
		for (int sliver : new int[] { 6, 20, 57, 113, 200 }) {
			untouched(tbl(DXA_9026 + FIXED, new int[] { 4513 - sliver, sliver, 4513 }, "4513:2 4513",
					(4513 - sliver) + " " + (4513 + sliver) + ":2"));
		}
		word(new int[] { 4513, 4513 }, r("4513 4513", "3000 6026"), 3870, 5156);
		word(new int[] { 4513, 4513 }, r("4513 4513", "4400 4626"), 4457, 4569);
		// rows 20 twips apart: Word's 4503, 4523 is within the 15 twips a column at which a grid is left alone
		untouched(tbl(DXA_9026 + FIXED, new int[] { 4513, 4513 }, "4513 4513", "4493 4533"));
	}

	/** fixed-grid-rowlen: rows longer and shorter than the table, and their widths before and after. */
	@Test
	public void rowLengths() throws Exception {
		word(new int[] { 4513, 4513, 1000 }, r("4513 4513 a1", "4513 5513:2"), 4065, 4065, 896);
		word(new int[] { 4513, 4513 }, r("4513 4513", "4513 5513"), 4065, 4961);
		// a short row among full ones is not stretched
		untouched(tbl(DXA_9026 + FIXED, new int[] { 4513, 4513 }, "4513 4513", "4513 3513"));
		word(new int[] { 720, 3793, 720, 3793, 720 }, r("4513:2 4513:2 a1=720", "b1=720 4513:2 4513:2"), 668, 3511, 668, 3514, 665);
		untouched(tbl("<w:tblW w:w=\"9746\" w:type=\"dxa\"/>" + FIXED, new int[] { 720, 3793, 720, 3793, 720 },
				"4513:2 4513:2 a1=720", "b1=720 4513:2 4513:2"));
		word(new int[] { 113, 4400, 113, 4400, 113 }, r("4513:2 4513:2 a1=113", "b1=113 4513:2 4513:2"), 111, 4345, 112, 4346, 112);
		// a w:gridAfter of no stated width has its grid columns' (Word's re-save writes it in: 5058); a stated one
		// narrower than the columns leaves them be
		word(new int[] { 2529, 2529, 2529, 2529 }, r("2529 2529 2529 2529", "2529 2529 a2", "2529 2529 a2=1000"), 2257, 2257, 2256, 2256);
		word(new int[] { 2529, 2529, 2529, 2529 }, r("2529 2529 2529 2529", "b1 2529 2529 2529", "b1=500 2529 2529 2529"),
				2257, 2257, 2256, 2256);
	}

	/** fixed-grid-shrink: a table narrowed to its width. Each column keeps 236 (the cell margins and 20) and gives up
	 *  the same share of the rest; a cell of less than that is raised to it first. */
	@Test
	public void shrink() throws Exception {
		word(new int[] { 3500, 3500, 3500 }, r("3500 3500 3500"), 3008, 3009, 3009);
		word(new int[] { 5000, 5000, 5000 }, r("5000 5000 5000"), 3008, 3009, 3009);
		word(new int[] { 300, 4513, 4513, 1000 }, r("300 4513 4513 1000"), 292, 3920, 3920, 894);
		word(new int[] { 100, 4000, 4000, 2000 }, r("100 4000 4000 2000"), 236, 3510, 3510, 1770);
		word(new int[] { 100, 100, 100, 9026 }, r("100 100 100 9026"), 236, 236, 236, 8318);
		// the two middle columns are no cell's alone: the cell over them shares its minimum between them
		word(new int[] { 3000, 2000, 1000, 4000 }, r("3000 3000:2 4000", "5000:2 5000:2"), 2711, 1809, 901, 3605);
	}

	// ---------------------------------------------------------------- real documents' shapes

	private static String narrowCells(int[] grid) {
		// three cells with the style's margins of 108 and 108, five of 80 twips with margins of 75 and 120
		String t = tbl("<w:tblW w:w=\"11170\" w:type=\"dxa\"/>" + FIXED, grid, "1120 1400 8250 80 80 80 80 80");
		return t.replace("<w:tcW w:w=\"80\" w:type=\"dxa\"/>", "<w:tcW w:w=\"80\" w:type=\"dxa\"/><w:tcMar>"
				+ "<w:left w:w=\"75\" w:type=\"dxa\"/><w:right w:w=\"120\" w:type=\"dxa\"/></w:tcMar>");
	}

	/** A table of real3's 14_de-DE_num_tbl_299, as Word saved it: cells of 1120, 1400, 8250 and five of 80 twips whose
	 *  own margins are 75 and 120, summing to the table's 11170, on Word's grid of 1061, 1322, 7712 and five of 215
	 *  (the narrow cells raised to 75 + 120 + 20, the others narrowed above 236). The rule gives that grid from any
	 *  other, and so leaves Word's alone. */
	@Test
	public void cellsNarrowerThanTheirMargins() throws Exception {
		assertGrid(2, resolved(narrowCells(new int[] { 1120, 1400, 8250, 80, 80, 80, 80, 80 })), 1061, 1322, 7712, 215, 215, 215, 215, 215);
		untouched(narrowCells(new int[] { 1061, 1322, 7712, 215, 215, 215, 215, 215 }));
	}

	/** 6fffde4ae2, in Word's re-save: a table of no stated width whose four cells of 14142 need more than Word's
	 *  widest table (22 inches); Word's grid cuts the last columns short (14142, 14142, 3263, 128). Left as it is. */
	@Test
	public void widerThanWordsWidestTableUntouched() throws Exception {
		untouched(tbl("<w:tblW w:w=\"0\" w:type=\"auto\"/>" + FIXED, new int[] { 14142, 14142, 3263, 128 }, "14142 14142 14142 14142"));
		untouched(tbl("<w:tblW w:w=\"0\" w:type=\"auto\"/>" + FIXED, new int[] { 2802, 11340, 11340, 6193 }, "2802 11340 11340 11340"));
	}

	// ---------------------------------------------------------------- touching tables, joined then resolved (gold-w19)

	private static String half(String tblPr, String del) {
		String t = tbl(tblPr, new int[] { 4513, 4513 }, "4513 4513", "4513 4513");
		return del == null ? t : t.replace("<w:tr>", "<w:tr><w:trPr>" + del + "</w:trPr>");
	}

	private static Tbl joinedAndResolved(String blocks) throws Exception {
		WordprocessingMLPackage pkg = pkg(blocks);
		assertEquals("tables joined", 1, TouchingTables.process(pkg));
		FixedTableGrids.process(pkg);
		return first(pkg.getMainDocumentPart().getContent());
	}

	/** ind: A and B fixed, 9026, two columns of 4513, B indented 720. Word's re-save: 6, 4178, 4178, 664, A's rows
	 *  w:gridAfter 1, B's last cell over two columns; its PDF draws A's rules at 0, 4188 and 8366 and B's at 5, 4188
	 *  and 9028 (border centres). The rule has no 6-twip column before B's rows (not explained), so 4181, 4181, 664. */
	@Test
	public void touchingIndented() throws Exception {
		String w9026 = "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>";
		Tbl t = joinedAndResolved(half(w9026 + FIXED, null) + half(w9026 + "<w:tblInd w:w=\"720\" w:type=\"dxa\"/>" + FIXED, null));
		assertEquals(Arrays.asList(4181L, 4181L, 664L), grid(t));
		assertEquals("0|1,1|1", shape(rows(t).get(0)));
		assertEquals("0|1,2|0", shape(rows(t).get(2)));
		assertTrue(!has(rows(t).get(2), "wBefore"));
	}

	/** tracked-deleted: B's rows deleted, B indented 113 with no width of its own. Word's re-save: 4457, 4457, 112. */
	@Test
	public void touchingIndentedALittle() throws Exception {
		Tbl t = joinedAndResolved(half("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>" + FIXED, null)
				+ half("<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblInd w:w=\"113\" w:type=\"dxa\"/>" + FIXED,
						"<w:del w:id=\"9\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"/>"));
		assertEquals(Arrays.asList(4457L, 4457L, 112L), grid(t));
		assertEquals("0|1,1|1", shape(rows(t).get(0)));
		assertEquals("0|1,2|0", shape(rows(t).get(2)));
	}

	/** width: B 7000 wide. The joined grid is Word's re-save's already (3500, 1013, 2487, 2026): nothing to resolve. */
	@Test
	public void touchingNarrowerLeftAsJoined() throws Exception {
		WordprocessingMLPackage pkg = pkg(half("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>" + FIXED, null)
				+ tbl("<w:tblW w:w=\"7000\" w:type=\"dxa\"/>" + FIXED, new int[] { 3500, 3500 }, "3500 3500"));
		assertEquals(1, TouchingTables.process(pkg));
		assertEquals(0, FixedTableGrids.process(pkg));
		assertEquals(Arrays.asList(3500L, 1013L, 2487L, 2026L), grid(first(pkg.getMainDocumentPart().getContent())));
	}

	// ---------------------------------------------------------------- left as written

	private static final int[] OVER = { 5396, 5396, 5396 };

	/** A percentage anywhere in the table's widths: the open case (5fbd8a7228), left as written. */
	@Test
	public void percentagesSkipped() throws Exception {
		untouched(tbl("<w:tblW w:w=\"5000\" w:type=\"pct\"/>" + FIXED, OVER, "3372 3372 3372"));
		untouched(tbl(DXA_10116 + FIXED, OVER, "3372 1667% 3372"));
		untouched(tbl(DXA_10116 + FIXED, new int[] { 5396, 5396, 5396, 100 }, "3372 3372 3372 a1=500%"));
		untouched(tbl(DXA_10116 + FIXED, new int[] { 100, 5396, 5396, 5396 }, "b1=500% 3372 3372 3372"));
	}

	@Test
	public void autofitFloatingSpacedAndUnreadableSkipped() throws Exception {
		untouched(tbl(DXA_10116, OVER, "3372 3372 3372"));
		untouched(tbl(DXA_10116 + "<w:tblLayout w:type=\"autofit\"/>", OVER, "3372 3372 3372"));
		untouched(tbl("<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"text\" w:tblpY=\"1\"/>" + DXA_10116
				+ FIXED, OVER, "3372 3372 3372"));
		untouched(tbl(DXA_10116 + "<w:tblCellSpacing w:w=\"50\" w:type=\"dxa\"/>" + FIXED, OVER, "3372 3372 3372"));
		// a row longer than the grid
		untouched(tbl(DXA_10116 + FIXED, OVER, "3372 3372 3372 3372"));
		// no grid
		untouched(tbl(DXA_10116 + FIXED, new int[0], "3372 3372 3372"));
	}

	@Test
	public void propertyOff() throws Exception {
		Docx4jProperties.setProperty(FixedTableGrids.PROPERTY, false);
		untouched(tbl(DXA_10116 + FIXED, OVER, "3372 3372 3372"));
		// and touching tables are then joined from the left edge, B's indentation not on the grid
		WordprocessingMLPackage pkg = pkg(half("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>" + FIXED, null)
				+ half("<w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblInd w:w=\"720\" w:type=\"dxa\"/>" + FIXED, null));
		assertEquals(1, TouchingTables.process(pkg));
		assertEquals(Arrays.asList(4513L, 4513L), grid(first(pkg.getMainDocumentPart().getContent())));
	}

	// ---------------------------------------------------------------- which tables, where

	/** The layout from the table's style counts. */
	@Test
	public void fixedByItsStyle() throws Exception {
		WordprocessingMLPackage pkg = pkg(tbl("<w:tblStyle w:val=\"FixedGrid\"/>" + DXA_10116, OVER, "3372 3372 3372"));
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((Style) XmlUtils.unmarshalString(
				"<w:style " + W + " w:type=\"table\" w:styleId=\"FixedGrid\"><w:name w:val=\"Fixed Grid\"/>"
				+ "<w:tblPr>" + FIXED + "</w:tblPr></w:style>"));
		assertEquals(1, FixedTableGrids.process(pkg));
		assertEquals(Arrays.asList(3372L, 3372L, 3372L), grid(first(pkg.getMainDocumentPart().getContent())));
	}

	/** A table in a cell, and one in a header. */
	@Test
	public void everyStory() throws Exception {
		String inner = tbl("<w:tblW w:w=\"3000\" w:type=\"dxa\"/>" + FIXED, new int[] { 4000, 4000 }, "1000 2000");
		String outer = tbl(DXA_10116 + FIXED, new int[] { 5058, 5058 }, "5058 5058")
				.replace("<w:p><w:r><w:t>x</w:t></w:r></w:p></w:tc></w:tr>", inner + "<w:p/></w:tc></w:tr>");
		WordprocessingMLPackage pkg = pkg(outer);
		HeaderPart header = new HeaderPart();
		header.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + W + ">"
				+ tbl(DXA_10116 + FIXED, OVER, "3372 3372 3372") + "<w:p/></w:hdr>"));
		Relationship rel = pkg.getMainDocumentPart().addTargetPart(header);
		assertTrue(rel != null);
		assertEquals(2, FixedTableGrids.process(pkg));
		Tbl t = first(pkg.getMainDocumentPart().getContent());
		assertEquals(Arrays.asList(5058L, 5058L), grid(t));
		Tc last = (Tc) XmlUtils.unwrap(rows(t).get(0).getContent().get(1));
		assertEquals(Arrays.asList(1000L, 2000L), grid(first(last.getContent())));
		assertEquals(Arrays.asList(3372L, 3372L, 3372L), grid(first(header.getJaxbElement().getContent())));
	}

	/** The step runs right after the touching tables are joined, for PDF and for HTML. */
	@Test
	public void inTheDefaultFeatures() {
		for (String[] features : new String[][] { ConversionFeatures.DEFAULT_PDF_FEATURES, ConversionFeatures.DEFAULT_HTML_FEATURES }) {
			List<String> f = Arrays.asList(features);
			assertEquals(f.indexOf(ConversionFeatures.PP_COMMON_JOIN_TOUCHING_TABLES) + 1,
					f.indexOf(ConversionFeatures.PP_COMMON_RESOLVE_FIXED_GRIDS));
		}
	}
}
