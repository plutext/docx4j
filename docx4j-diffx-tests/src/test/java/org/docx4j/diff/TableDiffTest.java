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
package org.docx4j.diff;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.stream.StreamResult;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Body;
import org.docx4j.wml.CTSdtRow;
import org.docx4j.wml.Document;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblGridCol;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.junit.Test;

/**
 * A table in both documents is compared row by row and cell by cell (CR-096 phase 3): rows aligned by their content,
 * a row in one document only inserted or deleted whole, a cell's content diffed as a body's is.  Until then a table
 * was one item of the body: a changed cell made the whole table a changed range, and a table over 5,000 tokens was
 * written deleted and reinserted.  Each case also round-trips: accepting all changes gives the newer document, and
 * rejecting them the older, paragraph by paragraph with each paragraph's table depth and the table's rows and cells.
 */
public class TableDiffTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static String p(String text) {
		return text.isEmpty() ? "<w:p/>" : "<w:p><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r></w:p>";
	}

	private static String cell(int width, String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	private static String row(String... cells) {
		return widthRow(3000, cells);
	}

	/** A row whose cells are this wide */
	private static String widthRow(int width, String... cells) {
		StringBuilder b = new StringBuilder("<w:tr>");
		for (String c : cells) b.append(cell(width, c.startsWith("<") ? c : p(c)));
		return b.append("</w:tr>").toString();
	}

	private static String table(List<String> rows) {
		return table(3000, rows);
	}

	/** A table of three columns this wide */
	private static String table(int width, List<String> rows) {
		return table(3, width, rows);
	}

	/** A table of this many columns, each this wide */
	private static String table(int columns, int width, List<String> rows) {
		StringBuilder b = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid>");
		for (int k = 0; k < columns; k++) b.append("<w:gridCol w:w=\"" + width + "\"/>");
		b.append("</w:tblGrid>");
		for (String r : rows) b.append(r);
		return b.append("</w:tbl>").toString();
	}

	/** A table of these rows, each a row of its cells' texts, every cell this wide, the grid as many columns */
	private static String grid(int width, String[]... rows) {
		List<String> rs = new ArrayList<String>();
		for (String[] r : rows) rs.add(widthRow(width, r));
		return table(rows[0].length, width, rs);
	}

	/** Cells of words found nowhere else: row r's cell c is "r{r}c{c}x r{r}c{c}y", with this tag */
	private static String[] cellsOf(String tag, int r, int cells) {
		String[] out = new String[cells];
		for (int c = 0; c < cells; c++) out[c] = tag + r + "c" + c + "x " + tag + r + "c" + c + "y";
		return out;
	}

	/** Row i of a schedule: three cells of words found in no other row */
	private static String scheduleRow(int i) {
		return row("Item " + i + " description", "quantity" + i + " units", "price" + i + " dollars");
	}

	/** A schedule of n rows, over 5,000 tokens from about 120 */
	private static List<String> schedule(int n) {
		List<String> rows = new ArrayList<String>();
		for (int i = 0; i < n; i++) rows.add(scheduleRow(i));
		return rows;
	}

	/** A body: a paragraph, the content, and two more paragraphs (so the body is split into its children) */
	private static Body body(String content) throws Exception {
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + p("Schedule 1") + content
				+ p("Signed by the parties.") + p("End of schedule.") + "</w:body></w:document>")).getBody();
	}

	private static Body bare(String content) throws Exception {
		return ((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + content
				+ "</w:body></w:document>")).getBody();
	}

	private static String redline(Body newer, Body older) {
		StringWriter sw = new StringWriter();
		new Differencer().diff(newer, older, new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		return sw.toString();
	}

	private static WordprocessingMLPackage asPackage(String redline) throws Exception {
		String xml = redline.substring(redline.indexOf("<w:body"));
		xml = xml.replaceFirst("<w:body[^>]*>", "<w:body>");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + ">" + xml + "</w:document>"));
		return pkg;
	}

	/**
	 * Each non-empty paragraph's text with its table depth, and each row's and cell's end (a row in a content control
	 * included), and a cell which doesn't end with a paragraph, as Word needs, marked as such
	 */
	static List<String> describe(List<Object> content, int depth, List<String> out) {
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof P) {
				String text = text((P) v);
				if (!text.isEmpty()) out.add(depth + ":" + text);
			} else if (v instanceof Tbl) {
				rows(((Tbl) v).getContent(), depth + 1, out);
			}
		}
		return out;
	}

	private static void rows(List<Object> content, int depth, List<String> out) {
		for (Object r : content) {
			Object rv = XmlUtils.unwrap(r);
			if (rv instanceof CTSdtRow) {
				rows(((CTSdtRow) rv).getSdtContent().getContent(), depth, out);
			}
			if (!(rv instanceof Tr)) continue;
			for (Object c : ((Tr) rv).getContent()) {
				Object cv = XmlUtils.unwrap(c);
				if (!(cv instanceof Tc)) continue;
				List<Object> blocks = ((Tc) cv).getContent();
				describe(blocks, depth, out);
				if (blocks.isEmpty() || !(XmlUtils.unwrap(blocks.get(blocks.size() - 1)) instanceof P)) {
					out.add(depth + ":a cell not ending with a paragraph");
				}
				out.add(depth + ":</tc>");
			}
			out.add(depth + ":</tr>");
		}
	}

	private static String text(P p) {
		StringBuilder s = new StringBuilder();
		for (Object item : p.getContent()) {
			Object iv = XmlUtils.unwrap(item);
			if (!(iv instanceof R)) continue;
			for (Object c : ((R) iv).getContent()) {
				Object cv = XmlUtils.unwrap(c);
				if (!(cv instanceof Text)) continue;
				if (c instanceof JAXBElement && !"t".equals(((JAXBElement<?>) c).getName().getLocalPart())) continue;
				s.append(((Text) cv).getValue());
			}
		}
		return s.toString();
	}

	private static List<String> describe(Body body) {
		return describe(body.getContent(), 0, new ArrayList<String>());
	}

	/** Accepting all the redline's changes gives the newer, rejecting them the older */
	private static void roundTrips(String redline, Body newer, Body older) throws Exception {
		WordprocessingMLPackage accepted = asPackage(redline);
		TrackedChanges.acceptAll(accepted);
		assertEquals("accept all", describe(newer), describe(accepted.getMainDocumentPart().getJaxbElement().getBody()));
		WordprocessingMLPackage rejected = asPackage(redline);
		TrackedChanges.rejectAll(rejected);
		assertEquals("reject all", describe(older), describe(rejected.getMainDocumentPart().getJaxbElement().getBody()));
	}

	/** The first table, once all the redline's changes are accepted (true) or rejected */
	private static Tbl resolvedTable(String redline, boolean accept) throws Exception {
		WordprocessingMLPackage pkg = asPackage(redline);
		if (accept) TrackedChanges.acceptAll(pkg);
		else TrackedChanges.rejectAll(pkg);
		for (Object o : pkg.getMainDocumentPart().getJaxbElement().getBody().getContent()) {
			if (XmlUtils.unwrap(o) instanceof Tbl) return (Tbl) XmlUtils.unwrap(o);
		}
		throw new AssertionError("no table");
	}

	/** The first table's grid, its columns' widths, once the changes are accepted (true) or rejected */
	private static List<String> grid(String redline, boolean accept) throws Exception {
		List<String> out = new ArrayList<String>();
		for (TblGridCol c : resolvedTable(redline, accept).getTblGrid().getGridCol()) out.add(String.valueOf(c.getW()));
		return out;
	}

	/** A row's cells' spans (1 where none is given) in the first table, once the changes are accepted or rejected */
	private static List<Integer> spans(String redline, boolean accept, int row) throws Exception {
		List<Integer> out = new ArrayList<Integer>();
		Tr tr = (Tr) XmlUtils.unwrap(resolvedTable(redline, accept).getContent().get(row));
		for (Object c : tr.getContent()) {
			Object cv = XmlUtils.unwrap(c);
			if (!(cv instanceof Tc)) continue;
			Tc tc = (Tc) cv;
			out.add(tc.getTcPr() == null || tc.getTcPr().getGridSpan() == null ? 1 : tc.getTcPr().getGridSpan().getVal().intValue());
		}
		return out;
	}

	/** The widths of a grid of this many columns, each this wide */
	private static List<String> widths(int columns, int width) {
		List<String> out = new ArrayList<String>();
		for (int k = 0; k < columns; k++) out.add(String.valueOf(width));
		return out;
	}

	/** A row's cells as the redline writes them */
	private static List<String> cells(String row) {
		List<String> out = new ArrayList<String>();
		Matcher m = Pattern.compile("<w:tc[ >].*?</w:tc>", Pattern.DOTALL).matcher(row);
		while (m.find()) out.add(m.group());
		return out;
	}

	private static int count(String s, String regex) {
		Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(s);
		int n = 0;
		while (m.find()) n++;
		return n;
	}

	private static List<String> rows(String redline) {
		List<String> out = new ArrayList<String>();
		Matcher m = Pattern.compile("<w:tr[ >].*?</w:tr>", Pattern.DOTALL).matcher(redline);
		while (m.find()) out.add(m.group());
		return out;
	}

	private static final String ROW_INSERTED = "(?s)<w:tr[^>]*>\\s*<w:trPr[^>]*>(?:(?!</w:trPr>).)*<w:ins .*";
	private static final String ROW_DELETED = "(?s)<w:tr[^>]*>\\s*<w:trPr[^>]*>(?:(?!</w:trPr>).)*<w:del .*";

	/**
	 * A row inserted in a table over 5,000 tokens: that row is inserted, as a row, and nothing else is marked.  On the
	 * old code the table was one changed range over the fallback's size: the newer table inserted whole and the older
	 * deleted whole, the table twice in the redline.
	 */
	@Test public void aRowInsertedInALargeTableIsThatRowAlone() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.add(75, row("Item new description", "quantityX units", "priceX dollars"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		for (int i = 0; i < rows.size(); i++) {
			assertEquals("row " + i, i == 75, rows.get(i).matches(ROW_INSERTED));
		}
		assertTrue(rows.get(75).contains(">Item new description</w:t>"));
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/** A row deleted from a table over 5,000 tokens: that row is deleted, as a row, and nothing else is marked */
	@Test public void aRowDeletedFromALargeTableIsThatRowAlone() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.remove(40);
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(150, rows.size());
		for (int i = 0; i < rows.size(); i++) {
			assertEquals("row " + i, i == 40, rows.get(i).matches(ROW_DELETED));
		}
		assertTrue(rows.get(40).contains(">Item 40 description</w:delText>"));
		assertEquals(out, 0, count(out, "<w:ins "));
		roundTrips(out, n, o);
	}

	/** A word changed in one cell of a table over 5,000 tokens: one deletion and one insertion, in that cell */
	@Test public void aWordChangedInALargeTableIsMarkedInItsCell() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(99, row("Item 99 description", "quantity99 units", "price99 euros"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		assertEquals(out, 1, count(out, "<w:ins "));
		assertEquals(out, 1, count(out, "<w:del "));
		String changed = rows(out).get(99);
		assertTrue(changed, changed.contains(">euros</w:t>") && changed.contains(">dollars</w:delText>"));
		assertFalse(changed, changed.matches(ROW_INSERTED) || changed.matches(ROW_DELETED));
		roundTrips(out, n, o);
	}

	/**
	 * A row inserted beside an edited row: the new row is inserted whole and the edited one is paired with its older
	 * version and marked word by word (Word, CR-096 section 3.1: a row inserted is a row; a cell edit is marked inside
	 * the cell).
	 */
	@Test public void aRowInsertedBesideAnEditedRow() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(20, row("Item 20 revised description", "quantity20 units", "price20 dollars"));
		newer.add(20, row("Freight", "one consignment", "at cost"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertTrue(rows.get(20), rows.get(20).matches(ROW_INSERTED) && rows.get(20).contains(">Freight</w:t>"));
		assertFalse(rows.get(21), rows.get(21).matches(ROW_INSERTED) || rows.get(21).matches(ROW_DELETED));
		assertTrue(rows.get(21), rows.get(21).matches("(?s).*<w:ins [^>]*>\\s*<w:r>.*revised.*"));
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/** A word changed in a table nested in a large table's cell: marked in the nested table's cell */
	@Test public void aNestedTableIsDiffedInside() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		String inner = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"1000\"/>"
				+ "<w:gridCol w:w=\"1000\"/></w:tblGrid>" + row("first inner", "second inner") + row("third inner", "%s")
				+ "</w:tbl>" + p("");
		older.set(10, row("Item 10 description", String.format(inner, "fourth inner"), "price10 dollars"));
		newer.set(10, row("Item 10 description", String.format(inner, "fourth changed"), "price10 dollars"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 2, count(out, "<w:tbl[ >]"));
		assertEquals(out, 1, count(out, "<w:ins "));
		assertEquals(out, 1, count(out, "<w:del "));
		assertTrue(out, out.contains(">changed</w:t>") && out.contains(">inner</w:delText>"));
		roundTrips(out, n, o);
	}

	/**
	 * An edited paragraph beside an edited table, in one changed range: the table is paired with its older version and
	 * diffed inside, and the paragraph diffed apart from it, so no text of the paragraph is aligned into the table.
	 */
	@Test public void aTableIsPairedApartFromAnEditedParagraph() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(3, row("Item 3 description", "quantity3 units", "price3 pounds"));
		Body n = body(p("The prices below are fixed for the term.") + table(newer));
		Body o = body(p("The prices below may change during the term.") + table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		Matcher table = Pattern.compile("<w:tbl[ >].*?</w:tbl>", Pattern.DOTALL).matcher(out);
		assertTrue(out, table.find());
		String inTable = table.group();
		assertEquals(inTable, 1, count(inTable, "<w:ins "));
		assertEquals(inTable, 1, count(inTable, "<w:del "));
		assertTrue(inTable, inTable.contains(">pounds</w:t>") && inTable.contains(">dollars</w:delText>"));
		roundTrips(out, n, o);
	}

	/**
	 * Two tables in one place with a word in common and nothing else: paired, as Word pairs a table with the older one
	 * where it stands even with nothing in common (CR-096 section 3.3), each row with the row in its place and the words
	 * replaced in each cell, no row inserted or deleted.  Until D8 they were below the pairing threshold (0.15): the
	 * older table deleted whole and the newer inserted whole.
	 */
	@Test public void tablesInOnePlaceArePairedRowByRow() throws Exception {
		List<String> older = new ArrayList<String>(), newer = new ArrayList<String>();
		older.add(row("the alpha", "bravo", "charlie"));
		older.add(row("delta", "echo", "foxtrot"));
		older.add(row("oscar", "papa", "quebec"));
		newer.add(row("the golf", "hotel", "india"));
		newer.add(row("juliet", "kilo", "lima"));
		newer.add(row("romeo", "sierra", "tango"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(3, rows.size());
		for (String r : rows) assertFalse(r, r.matches(ROW_INSERTED) || r.matches(ROW_DELETED));
		assertTrue(rows.get(1), rows.get(1).contains(">kilo</w:t>") && rows.get(1).contains(">echo</w:delText>"));
		roundTrips(out, n, o);
	}

	/** An empty cell filled in: still one cell, its text inserted, the row neither inserted nor deleted */
	@Test public void anEmptyCellFilledIsOneCell() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		older.set(2, row("Item 2 description", "", "price2 dollars"));
		newer.set(2, row("Item 2 description", "quantity2 units", "price2 dollars"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(3, count(rows.get(2), "<w:tc[ >]"));
		assertFalse(rows.get(2), rows.get(2).matches(ROW_INSERTED) || rows.get(2).matches(ROW_DELETED));
		assertTrue(rows.get(2), rows.get(2).matches("(?s).*<w:ins [^>]*>\\s*<w:r>.*quantity2.*"));
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/** A body which is one table (no split into children before phase 3): the table is diffed inside */
	@Test public void aBodyOfOneTableIsDiffedInside() throws Exception {
		List<String> older = schedule(30), newer = schedule(30);
		newer.add(12, row("Item new description", "quantityX units", "priceX dollars"));
		Body n = bare(table(newer)), o = bare(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(31, rows.size());
		for (int i = 0; i < rows.size(); i++) {
			assertEquals("row " + i, i == 12, rows.get(i).matches(ROW_INSERTED));
		}
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * A row given another cell: paired with its older version, as Word pairs it (CR-096 section 3.3), its three cells as
	 * they were and the fourth inserted, w:cellIns, its text inserted.  Until D8 rows were paired only with as many
	 * cells: the older row deleted whole and the newer inserted whole.
	 */
	@Test public void aRowGivenACellHasItInserted() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(60, row("Item 60 description", "quantity60 units", "price60 dollars", "delivered"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(150, rows.size());
		String given = rows.get(60);
		assertFalse(given, given.matches(ROW_INSERTED) || given.matches(ROW_DELETED));
		List<String> cells = cells(given);
		assertEquals(given, 4, cells.size());
		for (int c = 0; c < 3; c++) assertFalse(cells.get(c), cells.get(c).contains("<w:ins ") || cells.get(c).contains("<w:cellIns"));
		assertTrue(cells.get(3), cells.get(3).contains("<w:cellIns ") && cells.get(3).matches("(?s).*<w:ins [^>]*>\\s*<w:r>.*delivered.*"));
		assertEquals(out, 1, count(out, "<w:cellIns "));
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * A row of empty cells, its middle one filled: one row, its cells paired by position (an LCS on cells could match
	 * the identical empty cells across columns), the text inserted in the middle cell.
	 */
	@Test public void anEmptyRowFilledInIsOneRow() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		older.set(30, row("", "", ""));
		newer.set(30, row("", "filled in", ""));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(150, rows.size());
		String filled = rows.get(30);
		assertFalse(filled, filled.matches(ROW_INSERTED) || filled.matches(ROW_DELETED));
		assertEquals(filled, 3, count(filled, "<w:tc[ >]"));
		List<String> cells = new ArrayList<String>();
		Matcher m = Pattern.compile("<w:tc[ >].*?</w:tc>", Pattern.DOTALL).matcher(filled);
		while (m.find()) cells.add(m.group());
		assertFalse(cells.get(0), cells.get(0).contains("<w:ins "));
		assertTrue(cells.get(1), cells.get(1).contains("filled"));
		assertFalse(cells.get(2), cells.get(2).contains("<w:ins "));
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * The columns made wider and a row inserted at the top: one table, the newer's grid, the new row inserted and nothing
	 * else marked.  A grid's widths alone are the newer's, as a table's, row's and cell's properties are, unrecorded
	 * (only a grid gaining or losing columns records the older); so a property in one document only never makes the
	 * rows beside it be diffed as text.
	 */
	@Test public void aGridChangedAndARowInsertedAtTheTop() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.add(0, row("Heading", "Quantity", "Price"));
		Body n = body(table(3500, newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		assertEquals(out, 0, count(out, "<w:tblGridChange "));
		assertEquals(widths(3, 3500), grid(out, true));
		assertEquals(widths(3, 3500), grid(out, false));
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		for (int i = 0; i < rows.size(); i++) {
			assertEquals("row " + i, i == 0, rows.get(i).matches(ROW_INSERTED));
		}
		assertEquals(out, 0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * Every row changed (its cells' widths) and one inserted, 1,500 rows: no row is equal to its older version, so all
	 * are one changed range; each is paired with its older version and the new one inserted whole, in good time.
	 */
	@Test(timeout = 120000) public void everyRowChangedAndOneInserted() throws Exception {
		List<String> older = new ArrayList<String>(), newer = new ArrayList<String>();
		for (int i = 0; i < 1500; i++) {
			older.add(widthRow(3000, "Item " + i + " description", "quantity" + i + " units", "price" + i + " dollars"));
			newer.add(widthRow(3200, "Item " + i + " description", "quantity" + i + " units", "price" + i + " dollars"));
		}
		newer.add(700, widthRow(3200, "Item new description", "quantityX units", "priceX dollars"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(1501, rows.size());
		for (int i = 0; i < rows.size(); i++) {
			if (i == 700 != rows.get(i).matches(ROW_INSERTED)) {
				throw new AssertionError("row " + i + ": " + rows.get(i));
			}
		}
		assertEquals(0, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/** Two rows swapped: one kept, the other deleted where it was and inserted where it is */
	@Test public void rowsSwapped() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(10, scheduleRow(11));
		newer.set(11, scheduleRow(10));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		int inserted = 0, deleted = 0;
		for (String r : rows) {
			if (r.matches(ROW_INSERTED)) inserted++;
			if (r.matches(ROW_DELETED)) deleted++;
		}
		assertEquals(out, 1, inserted);
		assertEquals(out, 1, deleted);
		roundTrips(out, n, o);
	}

	/**
	 * A row in a content control, a word in it changed: the control is not descended into (phase 3), so the row is
	 * diffed as before, and the table round-trips.
	 */
	@Test public void aRowInAContentControlRoundTrips() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		String control = "<w:sdt><w:sdtPr><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>%s</w:sdtContent></w:sdt>";
		older.set(5, String.format(control, scheduleRow(5)));
		newer.set(5, String.format(control, row("Item 5 description", "quantity5 units", "price5 cents")));
		newer.set(90, row("Item 90 description", "quantity90 units", "price90 cents"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		assertEquals(out, 2, count(out, "<w:ins "));
		assertEquals(out, 2, count(out, "<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * Above the most candidate pairs to weigh, rows are first anchored by an LCS on their words: 200 rows, every row's
	 * cells made wider (so no row is equal to its older version), a word changed in 40 of them (a stretch between
	 * anchors itself above the limit, paired by position), and a row inserted.  Each row is paired with its older
	 * version, the changed words marked in their cells, the new row inserted whole.
	 */
	@Test public void aLargeRangeIsAnchoredByItsWords() throws Exception {
		long was = Docx4jDriver.mostCandidates;
		Docx4jDriver.mostCandidates = 1000;
		try {
			List<String> older = new ArrayList<String>(), newer = new ArrayList<String>();
			for (int i = 0; i < 200; i++) {
				older.add(widthRow(3000, "Item " + i + " description", "quantity" + i + " units", "price" + i + " dollars"));
				newer.add(widthRow(3200, "Item " + i + " description", "quantity" + i + " units",
						"price" + i + (i >= 50 && i < 90 ? " euros" : " dollars")));
			}
			newer.add(120, widthRow(3200, "Item new description", "quantityX units", "priceX dollars"));
			Body n = body(table(newer)), o = body(table(older));
			String out = redline(n, o);
			List<String> rows = rows(out);
			assertEquals(201, rows.size());
			for (int i = 0; i < rows.size(); i++) {
				assertEquals("row " + i, i == 120, rows.get(i).matches(ROW_INSERTED));
				assertFalse("row " + i, rows.get(i).matches(ROW_DELETED));
			}
			assertEquals(out, 40, count(out, ">euros</w:t>"));
			assertEquals(out, 40, count(out, ">dollars</w:delText>"));
			roundTrips(out, n, o);
		} finally {
			Docx4jDriver.mostCandidates = was;
		}
	}

	/**
	 * An empty row deleted beside a row edited: the edited row is paired with its older version (their words in
	 * common), not with the empty row, which is deleted whole.  (An empty row is not like a row with words at all, so
	 * the row sharing words is paired first.)
	 */
	@Test public void anEmptyRowDeletedBesideAnEditedRow() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		older.add(30, row("", "", ""));
		newer.set(30, row("Item 30 summary", "quantity30 units", "price30 euros"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertTrue(rows.get(30), rows.get(30).matches(ROW_DELETED) && !rows.get(30).contains("Item"));
		String edited = rows.get(31);
		assertFalse(edited, edited.matches(ROW_INSERTED) || edited.matches(ROW_DELETED));
		assertTrue(edited, edited.contains(">summary</w:t>") && edited.contains(">description</w:delText>"));
		roundTrips(out, n, o);
	}

	/**
	 * A row given a cell, between bookmarks: the row paired and the cell inserted (w:cellIns), the bookmarks kept; the
	 * row is never diffed as tokens with the bookmarks (which could insert a cell in another row).
	 */
	@Test public void aRowGivenACellBetweenBookmarks() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(60, "<w:bookmarkStart w:id=\"1\" w:name=\"row60\"/>"
				+ row("Item 60 description", "quantity60 units", "price60 dollars", "delivered") + "<w:bookmarkEnd w:id=\"1\"/>");
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertTrue(out, out.contains("bookmarkStart"));
		List<String> rows = rows(out);
		assertEquals(150, rows.size());
		String given = rows.get(60);
		assertFalse(given, given.matches(ROW_INSERTED) || given.matches(ROW_DELETED));
		assertEquals(given, 4, cells(given).size());
		assertTrue(given, cells(given).get(3).contains("<w:cellIns ") && given.contains(">delivered</w:t>"));
		assertEquals(out, 1, count(out, "<w:cellIns "));
		roundTrips(out, n, o);
	}

	/**
	 * Through Docx4jDriver directly (the Differencer's copies hold no row attribute): a paired row's attribute is the
	 * newer's, with no diffx marker left in the redline; and a namespace used only in an older row, deleted, before
	 * another changed row, is declared where it is used, so the raw difference parses.
	 */
	@Test public void aPairedRowsAttributeAndAnOlderOnlyNamespace() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(3, scheduleRow(3).replaceFirst("<w:tr>", "<w:tr w:rsidR=\"00AA0000\">"));
		older.set(3, scheduleRow(3).replaceFirst("<w:tr>", "<w:tr w:rsidR=\"00BB0000\">"));
		older.add(7, row("<w:p xmlns:zz=\"urn:example:zz\" zz:mark=\"1\"><w:r><w:t>marked</w:t></w:r></w:p>", "two", "three"));
		newer.set(9, row("Item 9 description", "quantity9 units", "price9 euros"));
		String w = "<w:body " + NS + ">" + p("Schedule 1") + "%s" + p("Signed by the parties.") + p("End of schedule.") + "</w:body>";
		javax.xml.parsers.DocumentBuilderFactory f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
		f.setNamespaceAware(true);
		org.w3c.dom.Element n = f.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(
				String.format(w, table(newer))))).getDocumentElement();
		org.w3c.dom.Element o = f.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(
				String.format(w, table(older))))).getDocumentElement();
		StringWriter raw = new StringWriter();
		Docx4jDriver.diff(n, o, raw);
		f.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(raw.toString())));
		StringWriter sw = new StringWriter();
		new Differencer().toWML(raw.toString(), new StreamResult(sw), "test", GoldenOutputTest.fixedDate(), null, null);
		String out = sw.toString();
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertTrue(rows.get(3), rows.get(3).contains("w:rsidR=\"00AA0000\"") && !rows.get(3).contains("00BB0000"));
		assertFalse(rows.get(3), rows.get(3).matches(ROW_INSERTED) || rows.get(3).matches(ROW_DELETED));
		assertTrue(rows.get(7), rows.get(7).matches(ROW_DELETED) && rows.get(7).contains(">marked</w:delText>"));
		assertTrue(rows.get(10), rows.get(10).contains(">euros</w:t>"));
		assertFalse(out, Pattern.compile(" (?:ins|del|dfx):[A-Za-z]+=\"").matcher(out).find());
	}

	// --- CR-096 section 3.3 (Word's round on rows), D8: rows, tables and cells paired as Word pairs them -------------

	/** A row rewritten, nothing in common, in a table of as many rows: paired with the row in its place, as Word does */
	@Test public void aRowWithNothingInCommonIsPairedInItsPlace() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(40, row("Entirely other wording", "shares nothing", "with its predecessor"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(150, rows.size());
		for (String r : rows) assertFalse(r, r.matches(ROW_INSERTED) || r.matches(ROW_DELETED));
		assertTrue(rows.get(40), rows.get(40).contains("predecessor</w:t>") && rows.get(40).contains("dollars</w:delText>"));
		roundTrips(out, n, o);
	}

	/**
	 * A new row inserted before a row keeping one word of ten (10%): the new row inserted, the other paired with its
	 * older version for that word, as Word pairs it (it pairs a row keeping 2 of 20 so; the threshold was 0.15).
	 */
	@Test public void aRowKeepingAWordBesideAnInsertedRowIsPaired() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		older.set(40, row("ant bee cat", "dog elk fox", "gnu hen ibis jay"));
		newer.set(40, row("ant kiwi lark", "mole newt owl", "pig quail rat seal"));
		newer.add(40, row("yak zebu", "aardvark", "bison"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertTrue(rows.get(40), rows.get(40).matches(ROW_INSERTED) && rows.get(40).contains(">yak zebu</w:t>"));
		assertFalse(rows.get(41), rows.get(41).matches(ROW_INSERTED) || rows.get(41).matches(ROW_DELETED));
		assertTrue(rows.get(41), rows.get(41).contains("jay</w:delText>") && rows.get(41).contains("seal</w:t>"));
		assertEquals(out, 0, count(out, "<w:trPr[^>]*>(?:(?!</w:trPr>).)*<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * A new row inserted before a row keeping none of its words: nothing in common, so by position, as Word pairs them:
	 * the older row with the first of the two (the new one), the second inserted.
	 */
	@Test public void nothingInCommonBesideAnInsertedRowIsPairedFirstWithFirst() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		older.set(40, row("ant bee cat", "dog elk fox", "gnu hen ibis jay"));
		newer.set(40, row("kiwi lark", "mole newt owl", "pig quail rat seal"));
		newer.add(40, row("yak zebu", "aardvark", "bison"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertFalse(rows.get(40), rows.get(40).matches(ROW_INSERTED) || rows.get(40).matches(ROW_DELETED));
		assertTrue(rows.get(40), rows.get(40).contains("zebu</w:t>") && rows.get(40).contains("cat</w:delText>"));
		assertTrue(rows.get(41), rows.get(41).matches(ROW_INSERTED) && rows.get(41).contains("seal</w:t>"));
		assertEquals(out, 0, count(out, "<w:trPr[^>]*>(?:(?!</w:trPr>).)*<w:del "));
		roundTrips(out, n, o);
	}

	/** Three rows to five, every word rewritten: one table, the first three paired by position, the last two inserted */
	@Test public void threeRowsToFiveAllRewritten() throws Exception {
		Body o = body(grid(3000, cellsOf("old", 0, 3), cellsOf("old", 1, 3), cellsOf("old", 2, 3)));
		Body n = body(grid(3000, cellsOf("new", 0, 3), cellsOf("new", 1, 3), cellsOf("new", 2, 3), cellsOf("new", 3, 3),
				cellsOf("new", 4, 3)));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(5, rows.size());
		for (int i = 0; i < 5; i++) {
			assertEquals("row " + i, i >= 3, rows.get(i).matches(ROW_INSERTED));
			assertFalse("row " + i, rows.get(i).matches(ROW_DELETED));
		}
		assertTrue(rows.get(2), rows.get(2).contains("new2c1y</w:t>") && rows.get(2).contains("old2c1y</w:delText>"));
		roundTrips(out, n, o);
	}

	/**
	 * A column inserted in the middle: every row paired, the new cell w:cellIns in its column and its text inserted, the
	 * others as they were; the grid the newer's, the older's in a w:tblGridChange, each cell's older width in a
	 * w:tcPrChange, so that rejecting restores the older table (Word, CR-096 section 3.3).
	 */
	@Test public void aColumnInsertedInTheMiddle() throws Exception {
		String[][] older = new String[4][], newer = new String[4][];
		for (int r = 0; r < 4; r++) {
			older[r] = cellsOf("cell", r, 4);
			newer[r] = new String[] { older[r][0], older[r][1], "added" + r, older[r][2], older[r][3] };
		}
		Body n = body(grid(1800, newer)), o = body(grid(2250, older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(4, rows.size());
		for (int r = 0; r < 4; r++) {
			List<String> cells = cells(rows.get(r));
			assertEquals(rows.get(r), 5, cells.size());
			for (int c = 0; c < 5; c++) {
				assertEquals("row " + r + " cell " + c, c == 2, cells.get(c).contains("<w:cellIns "));
				assertEquals("row " + r + " cell " + c, c == 2, cells.get(c).contains("<w:ins "));
				assertEquals("row " + r + " cell " + c, c != 2, cells.get(c).contains("<w:tcPrChange "));
			}
			assertTrue(cells.get(2), cells.get(2).contains(">added" + r + "</w:t>"));
		}
		assertEquals(out, 0, count(out, "<w:del "));
		assertEquals(out, 1, count(out, "<w:tblGridChange "));
		roundTrips(out, n, o);
		assertEquals(widths(5, 1800), grid(out, true));
		assertEquals(java.util.Arrays.asList(1, 1, 1, 1, 1), spans(out, true, 1));
		assertEquals(widths(4, 2250), grid(out, false));
		assertEquals(java.util.Arrays.asList(1, 1, 1, 1), spans(out, false, 1));
	}

	/**
	 * A column deleted from the middle: every row paired, the cell w:cellDel in its column and its text deleted; the
	 * grid keeps the deleted column while its deletion is tracked, the older's in a w:tblGridChange.  Rejecting gives the
	 * older table exactly.  Accepting gives the newer's rows and cells, the cell before each deleted one spanning its
	 * column (docx4j-core's Tables.removeCell, Word's rule: Word's own redline of this, accepted, comes out the same).
	 */
	@Test public void aColumnDeletedFromTheMiddle() throws Exception {
		String[][] older = new String[4][], newer = new String[4][];
		for (int r = 0; r < 4; r++) {
			older[r] = cellsOf("cell", r, 5);
			newer[r] = new String[] { older[r][0], older[r][1], older[r][3], older[r][4] };
		}
		Body n = body(grid(2250, newer)), o = body(grid(1800, older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(4, rows.size());
		for (int r = 0; r < 4; r++) {
			List<String> cells = cells(rows.get(r));
			assertEquals(rows.get(r), 5, cells.size());
			for (int c = 0; c < 5; c++) {
				assertEquals("row " + r + " cell " + c, c == 2, cells.get(c).contains("<w:cellDel "));
			}
			assertTrue(cells.get(2), cells.get(2).contains("cell" + r + "c2y</w:delText>"));
		}
		assertEquals(out, 0, count(out, "<w:ins "));
		roundTrips(out, n, o);
		assertEquals(java.util.Arrays.asList("2250", "2250", "1800", "2250", "2250"), grid(out, true));
		assertEquals(java.util.Arrays.asList(1, 2, 1, 1), spans(out, true, 1));
		assertEquals(widths(5, 1800), grid(out, false));
		assertEquals(java.util.Arrays.asList(1, 1, 1, 1, 1), spans(out, false, 1));
	}

	/**
	 * Two cells merged (the newer's spanning two columns, holding both texts): the merged cell paired with the first,
	 * the second's text inserted into it, the second w:cellDel; its older span and width in a w:tcPrChange.  Accepting
	 * gives a row of three cells, the second spanning two columns; rejecting, four of one column each (Word, section
	 * 3.3).
	 */
	@Test public void twoCellsMerged() throws Exception {
		String[][] older = new String[4][];
		for (int r = 0; r < 4; r++) older[r] = cellsOf("cell", r, 4);
		List<String> newer = new ArrayList<String>();
		for (int r = 0; r < 4; r++) {
			if (r != 2) {
				newer.add(widthRow(2250, older[r]));
			} else {
				newer.add("<w:tr>" + cell(2250, p(older[r][0])) + "<w:tc><w:tcPr><w:tcW w:w=\"4500\" w:type=\"dxa\"/><w:gridSpan w:val=\"2\"/></w:tcPr>"
						+ p(older[r][1] + " " + older[r][2]) + "</w:tc>" + cell(2250, p(older[r][3])) + "</w:tr>");
			}
		}
		Body n = body(table(4, 2250, newer)), o = body(grid(2250, older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(4, rows.size());
		List<String> cells = cells(rows.get(2));
		assertEquals(rows.get(2), 4, cells.size());
		assertTrue(cells.get(1), cells.get(1).contains("<w:tcPrChange ") && cells.get(1).contains("cell2c2y</w:t>"));
		assertTrue(cells.get(2), cells.get(2).contains("<w:cellDel ") && cells.get(2).contains("cell2c2y</w:delText>"));
		roundTrips(out, n, o);
		assertEquals(java.util.Arrays.asList(1, 2, 1), spans(out, true, 2));
		assertEquals(java.util.Arrays.asList(1, 1, 1, 1), spans(out, false, 2));
	}

	/**
	 * A table of two columns replaced by one of four, no word in common: paired (Word pairs a table where it stands, of
	 * whatever shape), each row's two cells paired with the older two by position, the other two w:cellIns.
	 */
	@Test public void twoColumnsReplacedByFourWithNothingInCommon() throws Exception {
		Body o = body(grid(4500, cellsOf("old", 0, 2), cellsOf("old", 1, 2), cellsOf("old", 2, 2)));
		Body n = body(grid(2250, cellsOf("new", 0, 4), cellsOf("new", 1, 4), cellsOf("new", 2, 4)));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(3, rows.size());
		for (int r = 0; r < 3; r++) {
			assertFalse(rows.get(r), rows.get(r).matches(ROW_INSERTED) || rows.get(r).matches(ROW_DELETED));
			List<String> cells = cells(rows.get(r));
			assertEquals(rows.get(r), 4, cells.size());
			for (int c = 0; c < 4; c++) assertEquals("row " + r + " cell " + c, c >= 2, cells.get(c).contains("<w:cellIns "));
			assertTrue(cells.get(1), cells.get(1).contains("old" + r + "c1y</w:delText>"));
		}
		roundTrips(out, n, o);
		assertEquals(widths(4, 2250), grid(out, true));
		assertEquals(java.util.Arrays.asList(1, 1, 1, 1), spans(out, true, 0));
		assertEquals(widths(2, 4500), grid(out, false));
		assertEquals(java.util.Arrays.asList(1, 1), spans(out, false, 0));
	}

	/**
	 * A row with properties of its own (it can't split; a header row) given a cell: rejecting the changes keeps them, as
	 * the row records them with its cells' (rejecting clears a recorded row's properties it has no record of).  And the
	 * rows of a table whose cells only changed width record nothing, so keep theirs too.
	 */
	@Test public void aRowsOwnPropertiesSurviveRejecting() throws Exception {
		List<String> older = schedule(20), newer = schedule(20);
		String props = "<w:trPr><w:cantSplit/><w:tblHeader/></w:trPr>";
		older.set(0, scheduleRow(0).replaceFirst("<w:tr>", "<w:tr>" + props));
		newer.set(0, row("Item 0 description", "quantity0 units", "price0 dollars", "delivered").replaceFirst("<w:tr>", "<w:tr>" + props));
		for (int i = 1; i < 20; i++) {
			older.set(i, widthRow(3000, "Item " + i + " description", "quantity" + i + " units", "price" + i + " dollars").replaceFirst("<w:tr>", "<w:tr>" + props));
			newer.set(i, widthRow(3100, "Item " + i + " description", "quantity" + i + " units", "price" + i + " dollars").replaceFirst("<w:tr>", "<w:tr>" + props));
		}
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		roundTrips(out, n, o);
		WordprocessingMLPackage rejected = asPackage(out);
		TrackedChanges.rejectAll(rejected);
		List<String> rows = rows(XmlUtils.marshaltoString(rejected.getMainDocumentPart().getJaxbElement(), true, false));
		assertEquals(20, rows.size());
		for (int i = 0; i < 20; i++) {
			assertTrue("row " + i + ": " + rows.get(i), rows.get(i).contains("cantSplit") && rows.get(i).contains("tblHeader"));
		}
	}

	/**
	 * Two unrelated tables far apart in one changed stretch (a new table after rewritten paragraphs, an old one before
	 * others): not paired, as they don't stand in the same place (Word pairs tables with nothing in common between the
	 * same neighbours, as far as measured), so the stretch isn't split around them.  Each table is deleted or inserted
	 * whole, and the paragraphs between are paired and diffed (CR-096 phase 4; until then the stretch was one diffx
	 * run); it round-trips.
	 */
	@Test public void tablesFarApartInOneStretchRoundTrip() throws Exception {
		String older = grid(3000, cellsOf("old", 0, 3), cellsOf("old", 1, 3)) + p("First older paragraph here.")
				+ p("Second older paragraph here.");
		String newer = p("First newer paragraph now.") + p("Second newer paragraph now.")
				+ grid(3000, cellsOf("new", 0, 3), cellsOf("new", 1, 3));
		Body n = body(newer), o = body(older);
		String out = redline(n, o);
		assertTrue(out, out.contains(">newer</w:t>") && out.contains(">older</w:delText>") && out.contains(">Second </w:t>"));
		assertEquals(out, 2, count(out, "<w:trPr[^>]*>\\s*<w:ins "));
		assertEquals(out, 2, count(out, "<w:trPr[^>]*>\\s*<w:del "));
		roundTrips(out, n, o);
	}

	/**
	 * A table of five rows every word rewritten, but one word of a newer row also in a different older row: each row
	 * still paired with the one in its place (as many pairs as can be, the stray word too weak to anchor a crossing
	 * pair), not four rows deleted and four inserted.
	 */
	@Test public void aStrayWordDoesNotCrossThePairing() throws Exception {
		String[][] older = new String[5][], newer = new String[5][];
		for (int r = 0; r < 5; r++) {
			older[r] = new String[] { "old" + r + "a old" + r + "b old" + r + "c old" + r + "d", "old" + r + "e old" + r + "f old" + r + "g", "old" + r + "h old" + r + "i old" + r + "j" };
			newer[r] = new String[] { "new" + r + "a new" + r + "b new" + r + "c new" + r + "d", "new" + r + "e new" + r + "f new" + r + "g", "new" + r + "h new" + r + "i new" + r + "j" };
		}
		newer[0][2] = "new0h new0i old4j"; // a word of the older last row
		Body n = body(grid(3000, newer)), o = body(grid(3000, older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(out, 5, rows.size());
		for (String r : rows) assertFalse(r, r.matches(ROW_INSERTED) || r.matches(ROW_DELETED));
		roundTrips(out, n, o);
	}

	/**
	 * A row with a cell in a content control, given another cell: its cells aren't aligned (diffCells sees only the
	 * row's own w:tc), so the row is paired only with as many cells, and is otherwise replaced whole, as before.
	 */
	@Test public void aRowWithACellInAControlGivenACellIsReplacedWhole() throws Exception {
		List<String> older = schedule(30), newer = schedule(30);
		String sdtCell = "<w:sdt><w:sdtPr><w:id w:val=\"9\"/></w:sdtPr><w:sdtContent>" + cell(3000, p("quantity12 units")) + "</w:sdtContent></w:sdt>";
		older.set(12, "<w:tr>" + cell(3000, p("Item 12 description")) + sdtCell + cell(3000, p("price12 dollars")) + "</w:tr>");
		newer.set(12, "<w:tr>" + cell(3000, p("Item 12 description")) + sdtCell + cell(3000, p("price12 dollars")) + cell(3000, p("delivered")) + "</w:tr>");
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(out, 31, rows.size());
		assertTrue(rows.get(12), rows.get(12).matches(ROW_INSERTED) || rows.get(12).matches(ROW_DELETED));
		assertEquals(out, 0, count(out, "<w:cellIns "));
		roundTrips(out, n, o);
	}

	/**
	 * A cell split in two, the other rows' cells spanning its two columns (the grid gains a column): every row records
	 * its older cells, so rejecting the changes gives the older rows, every cell one column, not the newer's spans in
	 * the older grid; accepting gives the newer's.
	 */
	@Test public void aCellSplitInTwo() throws Exception {
		String[][] older = new String[4][];
		for (int r = 0; r < 4; r++) older[r] = cellsOf("cell", r, 4);
		List<String> newer = new ArrayList<String>();
		for (int r = 0; r < 4; r++) {
			if (r == 2) {
				newer.add("<w:tr>" + cell(2250, p(older[r][0])) + cell(2250, p(older[r][1])) + cell(1125, p("cell2c2x"))
						+ cell(1125, p("cell2c2y")) + cell(2250, p(older[r][3])) + "</w:tr>");
			} else {
				newer.add("<w:tr>" + cell(2250, p(older[r][0])) + cell(2250, p(older[r][1]))
						+ "<w:tc><w:tcPr><w:tcW w:w=\"2250\" w:type=\"dxa\"/><w:gridSpan w:val=\"2\"/></w:tcPr>" + p(older[r][2]) + "</w:tc>"
						+ cell(2250, p(older[r][3])) + "</w:tr>");
			}
		}
		String newerTable = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2250\"/>"
				+ "<w:gridCol w:w=\"2250\"/><w:gridCol w:w=\"1125\"/><w:gridCol w:w=\"1125\"/><w:gridCol w:w=\"2250\"/></w:tblGrid>";
		for (String r : newer) newerTable += r;
		Body n = body(newerTable + "</w:tbl>"), o = body(grid(2250, older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(4, rows.size());
		assertEquals(rows.get(2), 5, cells(rows.get(2)).size());
		assertEquals(out, 1, count(out, "<w:cellIns "));
		roundTrips(out, n, o);
		assertEquals(java.util.Arrays.asList("2250", "2250", "1125", "1125", "2250"), grid(out, true));
		assertEquals(java.util.Arrays.asList(1, 1, 2, 1), spans(out, true, 0));
		assertEquals(java.util.Arrays.asList(1, 1, 1, 1, 1), spans(out, true, 2));
		assertEquals(widths(4, 2250), grid(out, false));
		for (int r = 0; r < 4; r++) assertEquals("row " + r, java.util.Arrays.asList(1, 1, 1, 1), spans(out, false, r));
	}

	/**
	 * A column inserted in a table whose cells have no properties at all: each paired cell still records (an empty
	 * set), so that rejecting the changes doesn't leave the cell before the inserted one spanning its column.
	 */
	@Test public void aColumnInsertedAmongCellsWithoutProperties() throws Exception {
		StringBuilder o = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid>");
		StringBuilder n = new StringBuilder(o);
		for (int c = 0; c < 4; c++) o.append("<w:gridCol w:w=\"2250\"/>");
		for (int c = 0; c < 5; c++) n.append("<w:gridCol w:w=\"1800\"/>");
		o.append("</w:tblGrid>");
		n.append("</w:tblGrid>");
		for (int r = 0; r < 3; r++) {
			String[] cs = cellsOf("bare", r, 4);
			o.append("<w:tr>");
			n.append("<w:tr>");
			for (int c = 0; c < 4; c++) {
				o.append("<w:tc>" + p(cs[c]) + "</w:tc>");
				if (c == 2) n.append("<w:tc>" + p("added" + r) + "</w:tc>");
				n.append("<w:tc>" + p(cs[c]) + "</w:tc>");
			}
			o.append("</w:tr>");
			n.append("</w:tr>");
		}
		Body nb = body(n + "</w:tbl>"), ob = body(o + "</w:tbl>");
		String out = redline(nb, ob);
		assertEquals(out, 3, count(out, "<w:cellIns "));
		roundTrips(out, nb, ob);
		assertEquals(widths(4, 2250), grid(out, false));
		for (int r = 0; r < 3; r++) assertEquals("row " + r, java.util.Arrays.asList(1, 1, 1, 1), spans(out, false, r));
		for (int r = 0; r < 3; r++) assertEquals("row " + r, java.util.Arrays.asList(1, 1, 1, 1, 1), spans(out, true, r));
	}

	/**
	 * A column deleted and the first row deleted too: the grid is laid out along a row in both documents, not along the
	 * deleted row (whose every cell is deleted), so it keeps the one deleted column, five in all.
	 */
	@Test public void aColumnAndTheFirstRowDeleted() throws Exception {
		String[][] older = new String[4][], newer = new String[3][];
		for (int r = 0; r < 4; r++) older[r] = cellsOf("cell", r, 5);
		for (int r = 1; r < 4; r++) newer[r - 1] = new String[] { older[r][0], older[r][1], older[r][3], older[r][4] };
		Body n = body(grid(2250, newer)), o = body(grid(1800, older));
		String out = redline(n, o);
		List<String> rows = rows(out);
		assertEquals(4, rows.size());
		assertTrue(rows.get(0), rows.get(0).matches(ROW_DELETED));
		Matcher g = Pattern.compile("<w:tblGrid>(.*?)</w:tblGrid>", Pattern.DOTALL).matcher(out);
		assertTrue(out, g.find());
		assertEquals(g.group(1), 5, count(g.group(1).replaceAll("(?s)<w:tblGridChange.*", ""), "<w:gridCol "));
		roundTrips(out, n, o);
		assertEquals(widths(5, 1800), grid(out, false));
	}

	/**
	 * Two older tables and one newer, a changed paragraph between, nothing in common: the newer table pairs with the one
	 * as far from the stretch's end (the last), and the other is deleted whole.
	 */
	@Test public void aTablePairsWithTheOneAsFarFromTheEnd() throws Exception {
		String t0 = grid(3000, cellsOf("first", 0, 3), cellsOf("first", 1, 3));
		String t = grid(3000, cellsOf("old", 0, 3), cellsOf("old", 1, 3));
		String tn = grid(3000, cellsOf("new", 0, 3), cellsOf("new", 1, 3));
		Body n = body(p("A newer paragraph between.") + tn), o = body(t0 + p("An older paragraph between.") + t);
		String out = redline(n, o);
		assertEquals(out, 2, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(out, 4, rows.size());
		assertTrue(rows.get(0), rows.get(0).matches(ROW_DELETED) && rows.get(0).contains("first0c0x"));
		assertTrue(rows.get(1), rows.get(1).matches(ROW_DELETED));
		assertFalse(rows.get(2), rows.get(2).matches(ROW_INSERTED) || rows.get(2).matches(ROW_DELETED));
		assertTrue(rows.get(2), rows.get(2).contains("new0c0y</w:t>") && rows.get(2).contains("old0c0y</w:delText>"));
		roundTrips(out, n, o);
	}
}
