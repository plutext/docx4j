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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.CTTrPrBase;
import org.docx4j.wml.Document;
import org.docx4j.wml.Hdr;
import org.docx4j.wml.P;
import org.docx4j.wml.STBorder;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblGridCol;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.junit.After;
import org.junit.Test;

/**
 * Touching tables joined as Word joins them (CR-098), on the cases of bridge round gold-w19 (Word 365, 9 December
 * 2026; CR-098 &#xa7;2.2): which pairs the step joins, and the joined table's grid, spans and row exceptions, against
 * Word's re-saves of the probes touching-tables-&lt;variant&gt;. Each case is two tables A and B, 2 rows by 2
 * columns, 9026 twips fixed with single borders, B (or the pair) changed in one thing.
 */
public class TouchingTablesTest {

	private static final String W = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\"";

	private static final String BORDERS = "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:bottom w:val=\"single\" w:sz=\"4\" "
			+ "w:space=\"0\" w:color=\"000000\"/><w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:insideV w:val=\"single\" w:sz=\"4\" "
			+ "w:space=\"0\" w:color=\"000000\"/></w:tblBorders>";

	private static final String LOOK = "<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"1\" "
			+ "w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"1\"/>";

	private static final String FLOAT = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"text\" "
			+ "w:tblpY=\"1\"/>";

	private static final String CHANGE = "<w:tblPrChange w:id=\"%d\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"><w:tblPr>"
			+ "<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblInd w:w=\"113\" w:type=\"dxa\"/>" + BORDERS
			+ "<w:tblLayout w:type=\"fixed\"/>" + LOOK + "</w:tblPr></w:tblPrChange>";

	@After
	public void reset() {
		Docx4jProperties.setProperty(TouchingTables.PROPERTY, true);
	}

	// ---------------------------------------------------------------- building the cases

	/** A table's w:tblPr from its parts, in schema order: style, float, bidi, width, jc, spacing, indent, borders,
	 *  shading, layout, margins, look, caption, change; null leaves one out. */
	private static String tblPr(String style, String tblpPr, String bidi, String width, String jc, String spacing,
			String ind, String borders, String shd, String layout, String cellMar, String look, String caption,
			String change) {
		StringBuilder sb = new StringBuilder("<w:tblPr>");
		for (String s : new String[] { style, tblpPr, bidi, width, jc, spacing, ind, borders, shd, layout, cellMar, look,
				caption, change }) {
			if (s != null) sb.append(s);
		}
		return sb.append("</w:tblPr>").toString();
	}

	/** The base: no style, 9026 fixed, single borders, look 04A0. */
	private static String base() {
		return tblPr(null, null, null, "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>", null, null, null, BORDERS, null,
				"<w:tblLayout w:type=\"fixed\"/>", null, LOOK, null, null);
	}

	private static String tbl(String name, String tblPr, int[] grid, int rows, String trPr) {
		StringBuilder sb = new StringBuilder("<w:tbl>").append(tblPr).append("<w:tblGrid>");
		for (int g : grid) sb.append("<w:gridCol w:w=\"").append(g).append("\"/>");
		sb.append("</w:tblGrid>");
		for (int r = 1; r <= rows; r++) {
			sb.append("<w:tr>").append(trPr == null ? "" : "<w:trPr>" + trPr + "</w:trPr>");
			for (int c = 0; c < grid.length; c++) {
				sb.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(grid[c]).append("\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>")
						.append(name).append(" r").append(r).append(" c").append(c + 1).append("</w:t></w:r></w:p></w:tc>");
			}
			sb.append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	private static final int[] HALVES = { 4513, 4513 };

	private static String a() {
		return tbl("A", base(), HALVES, 2, null);
	}

	private static String b(String tblPr) {
		return tbl("B", tblPr, HALVES, 2, null);
	}

	private static WordprocessingMLPackage pkg(String blocks) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body><w:p/>" + blocks + "<w:p/></w:body></w:document>"));
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((Style) XmlUtils.unmarshalString(
				"<w:style " + W + " w:type=\"table\" w:styleId=\"TouchGrid\"><w:name w:val=\"Touch Grid\"/>"
				+ "<w:tblPr>" + BORDERS + "</w:tblPr></w:style>"));
		return pkg;
	}

	private static List<Tbl> tables(List<Object> blocks) {
		List<Tbl> out = new ArrayList<Tbl>();
		for (Object o : blocks) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tbl) out.add((Tbl) u);
		}
		return out;
	}

	private static List<Tbl> body(WordprocessingMLPackage pkg) {
		return tables(pkg.getMainDocumentPart().getContent());
	}

	private static List<Tbl> joined(String blocks, int expectTables) throws Exception {
		WordprocessingMLPackage pkg = pkg(blocks);
		TouchingTables.process(pkg);
		List<Tbl> t = body(pkg);
		assertEquals("tables after the step", expectTables, t.size());
		return t;
	}

	private static List<Long> grid(Tbl t) {
		List<Long> g = new ArrayList<Long>();
		for (TblGridCol c : t.getTblGrid().getGridCol()) g.add(c.getW().longValue());
		return g;
	}

	private static List<Tr> rows(Tbl t) {
		List<Tr> rows = new ArrayList<Tr>();
		for (Object o : t.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tr) rows.add((Tr) u);
		}
		return rows;
	}

	/** A row as Word's re-save would show it: gridBefore, the cells' spans, gridAfter, as "b|s,s|a". */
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

	private static boolean isHeader(Tr tr) {
		if (tr.getTrPr() == null) return false;
		for (JAXBElement<?> e : tr.getTrPr().getCnfStyleOrDivIdOrGridBefore()) {
			if ("tblHeader".equals(e.getName().getLocalPart())) return true;
		}
		return false;
	}

	private static String text(Object o) {
		final StringBuilder sb = new StringBuilder();
		new org.docx4j.TraversalUtil(o, new org.docx4j.TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object x) {
				if (x instanceof org.docx4j.wml.Text) sb.append(((org.docx4j.wml.Text) x).getValue());
				return null;
			}
		});
		return sb.toString();
	}

	// ---------------------------------------------------------------- joined (gold-w19)

	@Test
	public void same() throws Exception {
		Tbl t = joined(a() + b(base()), 1).get(0);
		assertEquals(4, rows(t).size());
		assertEquals(Arrays.asList(4513L, 4513L), grid(t));
		assertEquals("A r1 c1A r1 c2A r2 c1A r2 c2B r1 c1B r1 c2B r2 c1B r2 c2", text(t));
	}

	@Test
	public void styleSame() throws Exception {
		String styled = base().replace("<w:tblPr>", "<w:tblPr><w:tblStyle w:val=\"TouchGrid\"/>");
		joined(tbl("A", styled, HALVES, 2, null) + b(styled), 1);
	}

	/** Widths, alignment, indentation, look, caption, shading, overlap: none keeps tables apart. */
	@Test
	public void exceptionsJoin() throws Exception {
		for (String[] change : new String[][] {
				{ "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>", "<w:tblW w:w=\"5000\" w:type=\"pct\"/>" },
				{ "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>", "<w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:jc w:val=\"center\"/>" },
				{ LOOK, "<w:tblLook w:val=\"0000\" w:firstRow=\"0\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"0\"/>" },
				{ LOOK, LOOK + "<w:tblCaption w:val=\"Table B\"/>" },
				{ "<w:tblLayout", "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"D9D9D9\"/><w:tblLayout" },
				{ "<w:tblPr>", "<w:tblPr><w:tblOverlap w:val=\"never\"/>" } }) {
			joined(a() + b(base().replace(change[0], change[1])), 1);
		}
	}

	@Test
	public void captionFromB() throws Exception {
		Tbl t = joined(a() + b(base().replace(LOOK, LOOK + "<w:tblCaption w:val=\"Table B\"/>")), 1).get(0);
		assertEquals("Table B", t.getTblPr().getTblCaption().getVal());
	}

	@Test
	public void floatSame() throws Exception {
		String floating = base().replace("<w:tblPr>", "<w:tblPr>" + FLOAT);
		Tbl t = joined(tbl("A", floating, HALVES, 2, null) + b(floating), 1).get(0);
		assertNotNull(t.getTblPr().getTblpPr());
	}

	@Test
	public void bookmarkBetween() throws Exception {
		Tbl t = joined(a() + "<w:bookmarkStart w:id=\"7\" w:name=\"between\"/><w:bookmarkEnd w:id=\"7\"/>" + b(base()), 1).get(0);
		// Word's re-save drops it; here it lands at the start of B's first paragraph
		Tc b1 = (Tc) XmlUtils.unwrap(rows(t).get(2).getContent().get(0));
		P p = (P) b1.getContent().get(0);
		assertEquals("bookmarkStart", ((JAXBElement<?>) p.getContent().get(0)).getName().getLocalPart());
		assertEquals("bookmarkEnd", ((JAXBElement<?>) p.getContent().get(1)).getName().getLocalPart());
	}

	@Test
	public void runOfThree() throws Exception {
		Tbl t = joined(a() + b(base()) + tbl("C", base(), HALVES, 2, null), 1).get(0);
		assertEquals(6, rows(t).size());
	}

	// ---------------------------------------------------------------- kept apart (gold-w19, R3)

	@Test
	public void style() throws Exception {
		joined(a() + b(base().replace("<w:tblPr>", "<w:tblPr><w:tblStyle w:val=\"TouchGrid\"/>")), 2);
	}

	@Test
	public void layout() throws Exception {
		joined(a() + b(base().replace("<w:tblLayout w:type=\"fixed\"/>", "")), 2);
	}

	@Test
	public void bidi() throws Exception {
		joined(a() + b(base().replace("<w:tblW", "<w:bidiVisual/><w:tblW")), 2);
	}

	@Test
	public void floatOne() throws Exception {
		joined(a() + b(base().replace("<w:tblPr>", "<w:tblPr>" + FLOAT)), 2);
	}

	@Test
	public void sdtAroundB() throws Exception {
		Tbl t = joined(a() + "<w:sdt><w:sdtPr><w:id w:val=\"98001\"/></w:sdtPr><w:sdtContent>" + b(base())
				+ "</w:sdtContent></w:sdt>", 1).get(0);
		assertEquals("A alone; B still in its content control", 2, rows(t).size());
	}

	@Test
	public void paragraphBetween() throws Exception {
		joined(a() + "<w:p/>" + b(base()), 2);
	}

	/** A, B (another style), C (A's): B keeps them all apart, the decision made between neighbours. */
	@Test
	public void runBrokenInTheMiddle() throws Exception {
		joined(a() + b(base().replace("<w:tblPr>", "<w:tblPr><w:tblStyle w:val=\"TouchGrid\"/>"))
				+ tbl("C", base(), HALVES, 2, null), 3);
	}

	// ---------------------------------------------------------------- tracked changes (census, gold-w19)

	/** A with a tracked change of its properties, B none, current properties alike: joined (tracked-old). */
	@Test
	public void trackedOld() throws Exception {
		joined(tbl("A", base().replace("</w:tblPr>", String.format(CHANGE, 1) + "</w:tblPr>"), HALVES, 2, null) + b(base()), 1);
	}

	/** Each with its own, as a compare writes it (with its grid's and cells' changes, which Word keeps): kept apart
	 *  (61e3967518, 29379c07bf). */
	@Test
	public void bothChanged() throws Exception {
		joined(compared(tbl("A", base().replace("</w:tblPr>", String.format(CHANGE, 1) + "</w:tblPr>"), HALVES, 2, null))
				+ compared(b(base().replace("</w:tblPr>", String.format(CHANGE, 2) + "</w:tblPr>"))), 2);
	}

	/**
	 * Each with its own change alone, its old properties stating no layout: Word drops both changes on open, and joins
	 * the tables (core-ts's Office JS round core-ts-touching-tables-delete, 2026-12-22, td-07: no change in Word's model
	 * before any edit; the paragraph between deleted, one table).  Until 17.3.10 only a change whose old layout was
	 * fixed was dropped, and these two were kept apart.
	 */
	@Test
	public void loneChangesDroppedAndJoined() throws Exception {
		String change = "<w:tblPrChange w:id=\"%d\" w:author=\"Probe\" w:date=\"2026-12-22T00:00:00Z\"><w:tblPr>"
				+ "<w:tblW w:w=\"9000\" w:type=\"dxa\"/>" + BORDERS + LOOK + "</w:tblPr></w:tblPrChange>";
		Tbl t = joined(tbl("A", base().replace("</w:tblPr>", String.format(change, 1) + "</w:tblPr>"), HALVES, 2, null)
				+ b(base().replace("</w:tblPr>", String.format(change, 2) + "</w:tblPr>")), 1).get(0);
		assertNull("dropped", t.getTblPr().getTblPrChange());
		assertEquals(org.docx4j.wml.STTblLayoutType.FIXED, t.getTblPr().getTblLayout().getType());
		assertEquals(4, rows(t).size());
	}

	/** 5fbd8a7228's shape: A states no layout but its old one is fixed, B fixed with deleted rows: joined. */
	@Test
	public void layoutFromOld() throws Exception {
		String aPr = base().replace("<w:tblLayout w:type=\"fixed\"/>", "").replace("</w:tblPr>", String.format(CHANGE, 1) + "</w:tblPr>");
		String bPr = base().replace("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>",
				"<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblInd w:w=\"113\" w:type=\"dxa\"/>");
		joined(compared(tbl("A", aPr, HALVES, 2, null))
				+ tbl("B", bPr, HALVES, 2, "<w:del w:id=\"9\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"/>"), 1);
		Tbl alone = (Tbl) XmlUtils.unwrap(XmlUtils.unmarshalString(tbl("A", aPr, HALVES, 1, null).replace("<w:tbl>", "<w:tbl " + W + ">")));
		assertEquals(org.docx4j.wml.STTblLayoutType.FIXED, TouchingTables.layout(alone.getTblPr()));
	}

	// ---------------------------------------------------------------- a table's rows with two layouts (§2.3)

	private static String noLayoutChanged(int id) {
		return base().replace("<w:tblLayout w:type=\"fixed\"/>", "").replace("</w:tblPr>", String.format(CHANGE, id) + "</w:tblPr>");
	}

	private static final String INS = "<w:ins w:id=\"%d\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"/>";

	/** A table as a compare writes it: a tracked change of its grid, and of each cell (gold-w24's compare probe; ndb's 45
	 *  such tables carry these two at the least).  {@code grid}, {@code cells}: which to add. */
	private static String compared(String tbl, boolean grid, boolean cells) {
		String out = tbl;
		if (grid) out = out.replace("</w:tblGrid>", "<w:tblGridChange w:id=\"90\"><w:tblGrid><w:gridCol w:w=\"4680\"/>"
				+ "<w:gridCol w:w=\"4680\"/></w:tblGrid></w:tblGridChange></w:tblGrid>");
		if (cells) out = out.replace("w:type=\"dxa\"/></w:tcPr>", "w:type=\"dxa\"/><w:tcPrChange w:id=\"91\" w:author=\"Probe\" "
				+ "w:date=\"2026-12-08T00:00:00Z\"><w:tcPr><w:tcW w:w=\"4680\" w:type=\"dxa\"/></w:tcPr></w:tcPrChange></w:tcPr>");
		return out;
	}

	private static String compared(String tbl) {
		return compared(tbl, true, true);
	}

	/** Rows of a second table's rows spliced into the first, before its end. */
	private static String withRows(String first, String rowsFrom) {
		return first.substring(0, first.length() - "</w:tbl>".length()) + rowsFrom.substring(rowsFrom.indexOf("<w:tr>"));
	}

	/** No layout of its own, the old one fixed: Word reads it fixed and its re-save writes it in. */
	@Test
	public void layoutWrittenIn() throws Exception {
		Tbl t = joined(compared(tbl("A", noLayoutChanged(1), HALVES, 2, null)), 1).get(0);
		assertEquals(org.docx4j.wml.STTblLayoutType.FIXED, t.getTblPr().getTblLayout().getType());
		assertNotNull(t.getTblPr().getTblPrChange());
	}

	/** Its last rows inserted: two tables, the inserted rows autofit and without the tracked change (00f467c010). */
	@Test
	public void splitAtInsertedRows() throws Exception {
		String rows = compared(tbl("A", noLayoutChanged(1), HALVES, 2, null));
		String inserted = tbl("X", base(), HALVES, 2, String.format(INS, 5));
		List<Tbl> t = joined(withRows(rows, inserted), 2);
		assertEquals(2, rows(t.get(0)).size());
		assertEquals(org.docx4j.wml.STTblLayoutType.FIXED, t.get(0).getTblPr().getTblLayout().getType());
		assertNotNull(t.get(0).getTblPr().getTblPrChange());
		assertEquals(2, rows(t.get(1)).size());
		assertNull(t.get(1).getTblPr().getTblLayout());
		assertNull(t.get(1).getTblPr().getTblPrChange());
		assertEquals("X r1 c1X r1 c2X r2 c1X r2 c2", text(t.get(1)));
		assertEquals(Arrays.asList(4513L, 4513L), grid(t.get(1)));
	}

	/** A floating table splits too, each part at the table's position (gold-w24: four tables at the one position,
	 *  text- and page-anchored alike; CR-032 phase 6 step 3).  Until then it was left whole. */
	@Test
	public void floatingSplits() throws Exception {
		String rows = compared(tbl("A", noLayoutChanged(1).replace("<w:tblPr>", "<w:tblPr>" + FLOAT), HALVES, 2, null));
		String inserted = tbl("X", base(), HALVES, 2, String.format(INS, 5));
		List<Tbl> t = joined(withRows(rows, inserted), 2);
		for (Tbl part : t) assertNotNull("each part floats where the table did", part.getTblPr().getTblpPr());
		assertEquals(org.docx4j.wml.STTblLayoutType.FIXED, t.get(0).getTblPr().getTblLayout().getType());
		assertNull(t.get(1).getTblPr().getTblLayout());
	}

	/** A tracked change of the table's properties alone (no tracked change of its grid, rows or cells): Word drops it
	 *  on open and keeps one table, autofit (gold-w24 tblpr-only). */
	@Test
	public void loneChangeDropped() throws Exception {
		String rows = tbl("A", noLayoutChanged(1), HALVES, 2, null);
		String inserted = tbl("X", base(), HALVES, 2, String.format(INS, 5));
		Tbl t = joined(withRows(rows, inserted), 1).get(0);
		assertNull("dropped", t.getTblPr().getTblPrChange());
		assertNull("autofit", t.getTblPr().getTblLayout());
		assertEquals(4, rows(t).size());
		// and with no inserted rows, nothing written in
		t = joined(tbl("A", noLayoutChanged(2), HALVES, 2, null), 1).get(0);
		assertNull(t.getTblPr().getTblPrChange());
		assertNull(t.getTblPr().getTblLayout());
	}

	/** ec4df76243's shape: a compare's merged grid (1004 2607 5209 2981 2959), the kept rows' cells 1075 3870 8190 1625
	 *  with a w:gridAfter of 5395, the inserted rows' 8190 spanning two of the grid's columns.  Each part is re-gridded
	 *  from its cells, as Word's re-save writes it: 1075 3870 8190 1625, every cell one column, no row's slot. */
	@Test
	public void splitPartsRegriddedFromCells() throws Exception {
		String grid = "<w:tblGrid><w:gridCol w:w=\"1004\"/><w:gridCol w:w=\"2607\"/><w:gridCol w:w=\"5209\"/>"
				+ "<w:gridCol w:w=\"2981\"/><w:gridCol w:w=\"2959\"/><w:tblGridChange w:id=\"90\"><w:tblGrid>"
				+ "<w:gridCol w:w=\"14760\"/></w:tblGrid></w:tblGridChange></w:tblGrid>";
		String change = "<w:tcPrChange w:id=\"91\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"><w:tcPr>"
				+ "<w:tcW w:w=\"1140\" w:type=\"dxa\"/></w:tcPr></w:tcPrChange>";
		StringBuilder sb = new StringBuilder("<w:tbl>").append(noLayoutChanged(1).replace("w:w=\"9026\"", "w:w=\"14760\""))
				.append(grid);
		String[] kinds = { "K", "K", "I", "I" };
		for (int r = 0; r < kinds.length; r++) {
			boolean ins = "I".equals(kinds[r]);
			sb.append("<w:tr><w:trPr>").append(ins ? String.format(INS, 20 + r)
					: "<w:gridAfter w:val=\"1\"/><w:wAfter w:w=\"5395\" w:type=\"dxa\"/>").append("</w:trPr>");
			int[] w = { 1075, 3870, 8190, 1625 };
			for (int c = 0; c < w.length; c++) {
				sb.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(w[c]).append("\" w:type=\"dxa\"/>")
						.append(ins && c == 2 ? "<w:gridSpan w:val=\"2\"/>" : "").append(ins ? "" : change)
						.append("</w:tcPr><w:p><w:r><w:t>").append(kinds[r]).append(r).append(c).append("</w:t></w:r></w:p></w:tc>");
			}
			sb.append("</w:tr>");
		}
		List<Tbl> t = joined(sb.append("</w:tbl>").toString(), 2);
		for (Tbl part : t) {
			assertEquals(Arrays.asList(1075L, 3870L, 8190L, 1625L), grid(part));
			for (Tr tr : rows(part)) {
				assertEquals("no slot after", 0, gridValue(tr, "gridAfter"));
				assertEquals("every cell one column", "0|1,1,1,1|0", shape(tr));
			}
		}
	}

	/** Any two of the three are enough (gold-w24 no-gridchange, no-trprchange, no-tcprchange: each splits). */
	@Test
	public void twoOfThreeSplit() throws Exception {
		String inserted = tbl("X", base(), HALVES, 2, String.format(INS, 5));
		String trPrChange = "<w:trPrChange w:id=\"92\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"><w:trPr>"
				+ "<w:trHeight w:val=\"300\"/></w:trPr></w:trPrChange>";
		joined(withRows(compared(tbl("A", noLayoutChanged(1), HALVES, 2, null), true, true), inserted), 2);
		joined(withRows(compared(tbl("A", noLayoutChanged(1), HALVES, 2, trPrChange), true, false), inserted), 2);
		joined(withRows(compared(tbl("A", noLayoutChanged(1), HALVES, 2, trPrChange), false, true), inserted), 2);
		// one alone (not measured; not met in ndb): treated as Word treats none, the change dropped
		joined(withRows(compared(tbl("A", noLayoutChanged(1), HALVES, 2, null), true, false), inserted), 1);
	}

	/**
	 * A table of no layout, its old one fixed, a tracked change of its grid, and rows of the kinds given: K plain, I
	 * inserted, D deleted, then r for a w:trPrChange, c for every cell's w:tcPrChange, c1 for the first cell's.
	 */
	private static String rowsOfKinds(String kinds) {
		StringBuilder sb = new StringBuilder("<w:tbl>").append(noLayoutChanged(1)).append("<w:tblGrid><w:gridCol w:w=\"4513\"/>"
				+ "<w:gridCol w:w=\"4513\"/><w:tblGridChange w:id=\"90\"><w:tblGrid><w:gridCol w:w=\"4680\"/><w:gridCol w:w=\"4680\"/>"
				+ "</w:tblGrid></w:tblGridChange></w:tblGrid>");
		String rev = " w:author=\"Probe\" w:date=\"2026-12-22T00:00:00Z\"";
		int r = 0, id = 100;
		for (String k : kinds.split(" ")) {
			r++;
			sb.append("<w:tr><w:trPr>");
			if (k.startsWith("I")) sb.append("<w:ins w:id=\"").append(id++).append("\"").append(rev).append("/>");
			if (k.startsWith("D")) sb.append("<w:del w:id=\"").append(id++).append("\"").append(rev).append("/>");
			if (k.substring(1).contains("r")) sb.append("<w:trPrChange w:id=\"").append(id++).append("\"").append(rev)
					.append("><w:trPr><w:trHeight w:val=\"300\"/></w:trPr></w:trPrChange>");
			sb.append("</w:trPr>");
			int changed = k.endsWith("c1") ? 1 : k.endsWith("c") ? 2 : 0;
			for (int c = 1; c <= 2; c++) {
				sb.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/>");
				if (c <= changed) sb.append("<w:tcPrChange w:id=\"").append(id++).append("\"").append(rev)
						.append("><w:tcPr><w:tcW w:w=\"4680\" w:type=\"dxa\"/></w:tcPr></w:tcPrChange>");
				sb.append("</w:tcPr><w:p><w:r><w:t>r").append(r).append("</w:t></w:r></w:p></w:tc>");
			}
			sb.append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	/** Each part as F (fixed, the tracked changes of its properties and grid kept) or A (autofit, none of the three),
	 *  with its rows' count. */
	private static String parts(List<Tbl> tables) {
		StringBuilder sb = new StringBuilder();
		for (Tbl t : tables) {
			boolean fixed = t.getTblPr().getTblLayout() != null;
			if (fixed) {
				assertEquals(org.docx4j.wml.STTblLayoutType.FIXED, t.getTblPr().getTblLayout().getType());
				assertNotNull(t.getTblPr().getTblPrChange());
				assertNotNull(t.getTblGrid().getTblGridChange());
			} else {
				assertNull(t.getTblPr().getTblPrChange());
				assertNull("Word's re-save drops the grid's change too", t.getTblGrid().getTblGridChange());
			}
			sb.append(sb.length() == 0 ? "" : " ").append(fixed ? 'F' : 'A').append(rows(t).size());
		}
		return sb.toString();
	}

	/**
	 * Word gives the old layout to the rows carrying a tracked change of their own properties or a cell's, and to no
	 * other, whether inserted, deleted or plain: Word's re-saves in round rowsplit-w1 (2026-12-22; T0 is core-ts's
	 * tt-0b-split, 2026-12-21).  Until 17.3.10 docx4j split between inserted rows and the rest: T0 was three tables.
	 */
	@Test
	public void splitWhereOldPropertiesChange() throws Exception {
		String[][] cases = {
			{ "Krc1 K I I K", "F1 A4" }, // T0: plain rows autofit, as inserted ones are
			{ "Kr D Kr", "F1 A1 F1" }, // T1: a deleted row with no change of its own autofit
			{ "I Dr I", "A1 F1 A1" }, // T2: a deleted row with a row change fixed
			{ "K Kc1 K", "A1 F1 A1" }, // T3: one cell's change enough, no row's anywhere
			{ "K Kc K", "A1 F1 A1" }, // T4
			{ "K Kr Kr K", "A1 F2 A1" }, // T5: plain rows first
			{ "Kr Ir Kr", "F3" }, // T6: an inserted row with a row change fixed: one table
		};
		for (String[] c : cases) {
			WordprocessingMLPackage pkg = pkg(rowsOfKinds(c[0]));
			TouchingTables.process(pkg);
			assertEquals(c[0], c[1], parts(body(pkg)));
		}
	}

	/** The same table's state only (the layout stated): one table, as gold-w19b split-inserted asks. */
	@Test
	public void noSplitWhereLayoutStated() throws Exception {
		String rows = tbl("A", base().replace("</w:tblPr>", String.format(CHANGE, 1) + "</w:tblPr>"), HALVES, 2, null);
		String inserted = tbl("X", base(), HALVES, 2, String.format(INS, 5));
		joined(rows.substring(0, rows.length() - "</w:tbl>".length()) + inserted.substring(inserted.indexOf("<w:tr>")), 1);
	}

	// ---------------------------------------------------------------- the joined grid (Word's re-saves, gold-w19)

	@Test
	public void gridShift() throws Exception {
		Tbl t = joined(a() + tbl("B", base(), new int[] { 4400, 4626 }, 2, null), 1).get(0);
		assertEquals(Arrays.asList(4400L, 113L, 4513L), grid(t));
		assertEquals("0|2,1|0", shape(rows(t).get(0)));
		assertEquals("0|1,2|0", shape(rows(t).get(2)));
	}

	@Test
	public void gridCols() throws Exception {
		Tbl t = joined(a() + tbl("B", base(), new int[] { 3000, 3000, 3026 }, 2, null), 1).get(0);
		assertEquals(Arrays.asList(3000L, 1513L, 1487L, 3026L), grid(t));
		assertEquals("0|2,2|0", shape(rows(t).get(0)));
		assertEquals("0|1,2,1|0", shape(rows(t).get(2)));
	}

	@Test
	public void width() throws Exception {
		Tbl t = joined(a() + tbl("B", base().replace("w:w=\"9026\"", "w:w=\"7000\""), new int[] { 3500, 3500 }, 2, null), 1).get(0);
		assertEquals(Arrays.asList(3500L, 1013L, 2487L, 2026L), grid(t));
		assertEquals("0|2,2|0", shape(rows(t).get(0)));
		assertEquals("0|1,2|1", shape(rows(t).get(2)));
	}

	/** B indented 720: the grid of Word's re-save (gold-w19 ind: A's rows w:gridAfter 1 with w:wAfter 720, B's rows
	 *  w:gridBefore 1 with no width), B's columns at B's indentation from A's, before the columns are resolved: the
	 *  boundaries 0, 720, 4513, 5233, 9026, 9746. B's w:wBefore is written 0, so that FixedTableGrids, which resolves
	 *  this grid to Word's (FixedTableGridsTest.touchingIndented), reads no width for it. */
	@Test
	public void indent() throws Exception {
		Tbl t = joined(a() + b(base().replace("<w:tblBorders>", "<w:tblInd w:w=\"720\" w:type=\"dxa\"/><w:tblBorders>")), 1).get(0);
		assertEquals(Arrays.asList(720L, 3793L, 720L, 3793L, 720L), grid(t));
		assertEquals("0|2,2|1", shape(rows(t).get(0)));
		assertEquals("1|2,2|0", shape(rows(t).get(2)));
		assertNull(t.getTblPr().getTblInd());
	}

	/** Autofit tables (gold-w19b ind-autofit: B drawn at A's left edge, 0.0pt) are not FixedTableGrids's to resolve:
	 *  B from the joined table's left edge, on A's grid, as before. */
	@Test
	public void indentAutofit() throws Exception {
		String auto = base().replace("<w:tblLayout w:type=\"fixed\"/>", "");
		Tbl t = joined(tbl("A", auto, HALVES, 2, null)
				+ b(auto.replace("<w:tblBorders>", "<w:tblInd w:w=\"720\" w:type=\"dxa\"/><w:tblBorders>")), 1).get(0);
		assertEquals(Arrays.asList(4513L, 4513L), grid(t));
		assertEquals("0|1,1|0", shape(rows(t).get(2)));
	}

	/** B narrower and centred: at the left of the grid, as the width case, its alignment a row exception (gold-w19b
	 *  jc-narrow: Word draws it at the left). */
	@Test
	public void jcNarrow() throws Exception {
		Tbl t = joined(a() + tbl("B", base().replace("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>",
				"<w:tblW w:w=\"7000\" w:type=\"dxa\"/><w:jc w:val=\"center\"/>"), new int[] { 3500, 3500 }, 2, null), 1).get(0);
		assertEquals(Arrays.asList(3500L, 1013L, 2487L, 2026L), grid(t));
		assertEquals("0|1,2|1", shape(rows(t).get(2)));
		assertEquals(org.docx4j.wml.JcEnumeration.CENTER, rows(t).get(2).getTblPrEx().getJc().getVal());
	}

	// ---------------------------------------------------------------- B's own properties (gold-w19)

	@Test
	public void bordersAsExceptions() throws Exception {
		Tbl t = joined(a() + b(base().replace(BORDERS, "")), 1).get(0);
		assertNull(rows(t).get(0).getTblPrEx());
		org.docx4j.wml.TblBorders ex = rows(t).get(2).getTblPrEx().getTblBorders();
		assertEquals(STBorder.NONE, ex.getTop().getVal());
		assertEquals(STBorder.NONE, ex.getInsideV().getVal());
	}

	@Test
	public void cellMarginsAsExceptions() throws Exception {
		Tbl t = joined(a() + b(base().replace(LOOK, "<w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"0\" "
				+ "w:type=\"dxa\"/></w:tblCellMar>" + LOOK)), 1).get(0);
		org.docx4j.wml.CTTblCellMar m = rows(t).get(3).getTblPrEx().getTblCellMar();
		assertEquals(0, m.getLeft().getW().intValue());
		assertEquals(0, m.getRight().getW().intValue());
		assertNull("A states none: the style's stands for both", m.getTop());
	}

	@Test
	public void cellSpacingAsException() throws Exception {
		Tbl t = joined(a() + b(base().replace("<w:tblBorders>", "<w:tblCellSpacing w:w=\"40\" w:type=\"dxa\"/><w:tblBorders>")), 1).get(0);
		assertEquals(40, rows(t).get(2).getTblPrEx().getTblCellSpacing().getW().intValue());
	}

	@Test
	public void shadingOnBsCells() throws Exception {
		Tbl t = joined(a() + b(base().replace("<w:tblLayout", "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"D9D9D9\"/><w:tblLayout")), 1).get(0);
		Tc b1 = (Tc) XmlUtils.unwrap(rows(t).get(2).getContent().get(0));
		assertEquals("D9D9D9", b1.getTcPr().getShd().getFill());
		Tc a1 = (Tc) XmlUtils.unwrap(rows(t).get(0).getContent().get(0));
		assertNull(a1.getTcPr().getShd());
	}

	// ---------------------------------------------------------------- header rows (gold-w19 header, header-style)

	@Test
	public void headerRepeatsOverB() throws Exception {
		Tbl t = joined(tbl("A", base(), HALVES, 1, "<w:tblHeader/>") + tbl("B", base(), HALVES, 70, null), 1).get(0);
		assertEquals(71, rows(t).size());
		assertTrue(isHeader(rows(t).get(0)));
	}

	/** B's own header row is plain once it is not among the table's first rows. */
	@Test
	public void bsHeaderRowPlain() throws Exception {
		Tbl t = joined(a() + tbl("B", base(), HALVES, 3, "<w:tblHeader/>"), 1).get(0);
		for (Tr tr : rows(t)) assertTrue(!isHeader(tr));
	}

	@Test
	public void headerRunContinues() throws Exception {
		Tbl t = joined(tbl("A", base(), HALVES, 1, "<w:tblHeader/>") + tbl("B", base(), HALVES, 1, "<w:tblHeader/>")
				+ tbl("C", base(), HALVES, 2, null), 1).get(0);
		assertTrue(isHeader(rows(t).get(0)));
		assertTrue("A's header and B's, the table's first rows", isHeader(rows(t).get(1)));
	}

	// ---------------------------------------------------------------- stories (gold-w19 cell, header-part)

	@Test
	public void inACell() throws Exception {
		String inner = a() + b(base());
		List<Tbl> outer = joined("<w:tbl>" + base() + "<w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid><w:tr><w:tc><w:tcPr>"
				+ "<w:tcW w:w=\"9026\" w:type=\"dxa\"/></w:tcPr><w:p/>" + inner + "<w:p/></w:tc></w:tr></w:tbl>", 1);
		Tc cell = (Tc) XmlUtils.unwrap(rows(outer.get(0)).get(0).getContent().get(0));
		assertEquals(1, tables(cell.getContent()).size());
	}

	@Test
	public void inAHeader() throws Exception {
		WordprocessingMLPackage pkg = pkg("");
		HeaderPart hp = new HeaderPart();
		hp.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + W + ">" + a() + b(base()) + "<w:p/></w:hdr>"));
		Relationship rel = pkg.getMainDocumentPart().addTargetPart(hp);
		assertNotNull(rel);
		TouchingTables.process(pkg);
		assertEquals(1, tables(hp.getJaxbElement().getContent()).size());
	}

	// ---------------------------------------------------------------- the switch (CR-098 D3)

	@Test
	public void propertyOff() throws Exception {
		Docx4jProperties.setProperty(TouchingTables.PROPERTY, false);
		joined(a() + b(base()), 2);
	}
}
