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
package org.docx4j.convert.out.html;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.common.preprocess.TouchingTables;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Document;
import org.docx4j.wml.Style;
import org.junit.After;
import org.junit.Test;

/**
 * Touching tables in the HTML output (CR-098 phase 2): a table followed at once by another is written as one
 * {@code table} where Word draws them as one, as for PDF. The join itself is {@code TouchingTablesTest}'s; this checks
 * that each HTML writer draws what it writes: one table for a joined pair and two for a pair Word keeps apart, A's
 * header row in {@code thead} and B's own header row in the body, B's borders on B's cells only, and the cells a row
 * leaves empty on the joined grid. Both HTML writers.
 */
public class HtmlTouchingTablesTest {

	private static final String W = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\"";

	private static final String BORDERS = "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:bottom w:val=\"single\" w:sz=\"4\" "
			+ "w:space=\"0\" w:color=\"000000\"/><w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:insideV w:val=\"single\" w:sz=\"4\" "
			+ "w:space=\"0\" w:color=\"000000\"/></w:tblBorders>";

	private static final int[] HALVES = { 4513, 4513 };

	@After
	public void reset() {
		Docx4jProperties.setProperty(TouchingTables.PROPERTY, true);
	}

	// ---------------------------------------------------------------- building the cases

	/** No style unless one is given, 9026 fixed (or the width given), single borders unless left out. */
	private static String tblPr(String style, String width, boolean borders) {
		return "<w:tblPr>" + (style == null ? "" : "<w:tblStyle w:val=\"" + style + "\"/>")
				+ "<w:tblW w:w=\"" + width + "\" w:type=\"dxa\"/>" + (borders ? BORDERS : "")
				+ "<w:tblLayout w:type=\"fixed\"/></w:tblPr>";
	}

	/** A table whose cells hold "name rN cN"; the first headerRows rows are w:tblHeader. */
	private static String tbl(String name, String tblPr, int[] grid, int rows, int headerRows) {
		StringBuilder sb = new StringBuilder("<w:tbl>").append(tblPr).append("<w:tblGrid>");
		for (int g : grid) sb.append("<w:gridCol w:w=\"").append(g).append("\"/>");
		sb.append("</w:tblGrid>");
		for (int r = 1; r <= rows; r++) {
			sb.append("<w:tr>").append(r <= headerRows ? "<w:trPr><w:tblHeader/></w:trPr>" : "");
			for (int c = 0; c < grid.length; c++) {
				sb.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(grid[c]).append("\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>")
						.append(name).append("_r").append(r).append("_c").append(c + 1).append("</w:t></w:r></w:p></w:tc>");
			}
			sb.append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	private static String a() {
		return tbl("A", tblPr(null, "9026", true), HALVES, 2, 0);
	}

	private static String html(String blocks, int flag) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body><w:p/>" + blocks + "<w:p/></w:body></w:document>"));
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((Style) XmlUtils.unmarshalString(
				"<w:style " + W + " w:type=\"table\" w:styleId=\"TouchGrid\"><w:name w:val=\"Touch Grid\"/>"
				+ "<w:tblPr>" + BORDERS + "</w:tblPr></w:style>"));
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, out, flag);
		String html = out.toString("UTF-8");
		return html.substring(html.indexOf("<body"));
	}

	private static int count(String body, String regex) {
		Matcher m = Pattern.compile(regex).matcher(body);
		int n = 0;
		while (m.find()) n++;
		return n;
	}

	private static int tables(String body) {
		return count(body, "<table[ >]");
	}

	/** The start tag of the cell holding the token. */
	private static String cellTag(String body, String token) {
		int at = body.indexOf(token);
		assertTrue(token + " in " + body, at >= 0);
		int td = Math.max(body.lastIndexOf("<td", at), body.lastIndexOf("<th", at));
		return body.substring(td, body.indexOf('>', td) + 1);
	}

	/** The cells of the row holding the token, as start tags. */
	private static String rowOf(String body, String token) {
		int at = body.indexOf(token);
		assertTrue(token + " in " + body, at >= 0);
		int tr = body.lastIndexOf("<tr", at);
		return body.substring(tr, body.indexOf("</tr>", at));
	}

	// ---------------------------------------------------------------- the cases, each writer

	private static void joinedPairIsOneTable(String writer, int flag) throws Exception {
		String body = html(a() + tbl("B", tblPr(null, "9026", true), HALVES, 2, 0), flag);
		assertEquals(writer + ": " + body, 1, tables(body));
		assertTrue(writer + ": A's rows then B's: " + body, body.indexOf("A_r2_c2") < body.indexOf("B_r1_c1"));
		assertEquals(writer + ": 4 rows: " + body, 4, count(body, "<tr[ >]"));
	}

	private static void pairKeptApart(String writer, int flag) throws Exception {
		// another table style: Word keeps them apart (gold-w19 style)
		String body = html(a() + tbl("B", tblPr("TouchGrid", "9026", true), HALVES, 2, 0), flag);
		assertEquals(writer + ": " + body, 2, tables(body));
	}

	private static void propertyOff(String writer, int flag) throws Exception {
		Docx4jProperties.setProperty(TouchingTables.PROPERTY, false);
		String body = html(a() + tbl("B", tblPr(null, "9026", true), HALVES, 2, 0), flag);
		assertEquals(writer + ": " + body, 2, tables(body));
	}

	private static void headerRowsInThead(String writer, int flag) throws Exception {
		String body = html(tbl("A", tblPr(null, "9026", true), HALVES, 2, 1)
				+ tbl("B", tblPr(null, "9026", true), HALVES, 2, 1), flag);
		assertEquals(writer + ": " + body, 1, tables(body));
		assertEquals(writer + ": one thead: " + body, 1, count(body, "<thead[ >]"));
		String thead = body.substring(body.indexOf("<thead"), body.indexOf("</thead>"));
		assertTrue(writer + ": A's header row in thead: " + thead, thead.contains("A_r1_c1"));
		assertFalse(writer + ": A's body row not in thead: " + thead, thead.contains("A_r2_c1"));
		assertFalse(writer + ": B's header row, not among the table's first, in the body: " + thead, thead.contains("B_r1_c1"));
		assertTrue(writer + ": B's header row written: " + body, body.contains("B_r1_c1"));
	}

	private static void bsBordersOnBsCells(String writer, int flag) throws Exception {
		// B states no borders: none on its rows (w:tblPrEx), A's single on A's
		String body = html(a() + tbl("B", tblPr(null, "9026", false), HALVES, 2, 0), flag);
		assertEquals(writer + ": " + body, 1, tables(body));
		String aCell = cellTag(body, "A_r2_c1"), bCell = cellTag(body, "B_r2_c1");
		assertTrue(writer + ": A's cell bordered: " + aCell, aCell.matches(".*border-left-style: ?solid.*"));
		assertTrue(writer + ": B's cell not: " + bCell, bCell.matches(".*border-left-style: ?none.*"));
		assertFalse(writer + ": B's cell not: " + bCell, bCell.contains("solid"));
	}

	private static void joinedGridLeavesCellsEmpty(String writer, int flag) throws Exception {
		// B 3500+3500 (gold-w19b jc-narrow's widths) under A's halves: the grid 3500, 1013, 2487, 2026
		String body = html(a() + tbl("B", tblPr(null, "7000", true), new int[] { 3500, 3500 }, 2, 0), flag);
		assertEquals(writer + ": " + body, 1, tables(body));
		assertEquals(writer + ": the joined grid's columns: " + body, 4, count(body, "<col[ >/]"));
		String aRow = rowOf(body, "A_r1_c1");
		assertEquals(writer + ": A's row, 2 cells over 4 columns: " + aRow, 2, count(aRow, "<td[ >]"));
		assertTrue(writer + ": A's first cell spans 2: " + aRow, cellTag(body, "A_r1_c1").contains("colspan=\"2\""));
		String bRow = rowOf(body, "B_r1_c1");
		assertEquals(writer + ": B's row, its 2 cells and the one it leaves after: " + bRow, 3, count(bRow, "<td[ >]"));
		assertTrue(writer + ": B's second cell spans 2: " + bRow, cellTag(body, "B_r1_c2").contains("colspan=\"2\""));
		String after = bRow.substring(bRow.lastIndexOf("<td"));
		assertTrue(writer + ": the cell B leaves, unbordered and unshaded: " + after,
				after.matches("(?s)<td[^>]*border: ?none;[^>]*background-color: ?transparent;.*"));
	}

	@Test
	public void theXslWriterJoinsTouchingTables() throws Exception {
		joinedPairIsOneTable("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterJoinsTouchingTables() throws Exception {
		joinedPairIsOneTable("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterKeepsAPairApart() throws Exception {
		pairKeptApart("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterKeepsAPairApart() throws Exception {
		pairKeptApart("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterJoinsNothingWhenTurnedOff() throws Exception {
		propertyOff("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterJoinsNothingWhenTurnedOff() throws Exception {
		propertyOff("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterHeadsTheJoinedTableWithAsHeaderRow() throws Exception {
		headerRowsInThead("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterHeadsTheJoinedTableWithAsHeaderRow() throws Exception {
		headerRowsInThead("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterDrawsBsBordersOnBsCells() throws Exception {
		bsBordersOnBsCells("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterDrawsBsBordersOnBsCells() throws Exception {
		bsBordersOnBsCells("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterDrawsTheJoinedGrid() throws Exception {
		joinedGridLeavesCellsEmpty("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterDrawsTheJoinedGrid() throws Exception {
		joinedGridLeavesCellsEmpty("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}
}
