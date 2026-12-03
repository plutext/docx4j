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
		StringBuilder b = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid>");
		for (int k = 0; k < 3; k++) b.append("<w:gridCol w:w=\"" + width + "\"/>");
		b.append("</w:tblGrid>");
		for (String r : rows) b.append(r);
		return b.append("</w:tbl>").toString();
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
	 * Two tables with a word in common but little else are not paired (below the pairing threshold): the older deleted
	 * whole, the newer inserted whole, not one table with every row deleted and inserted.
	 */
	@Test public void tablesSharingAWordAreNotPaired() throws Exception {
		List<String> older = new ArrayList<String>(), newer = new ArrayList<String>();
		older.add(row("the alpha", "bravo", "charlie"));
		older.add(row("delta", "echo", "foxtrot"));
		older.add(row("oscar", "papa", "quebec"));
		newer.add(row("the golf", "hotel", "india"));
		newer.add(row("juliet", "kilo", "lima"));
		newer.add(row("romeo", "sierra", "tango"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 2, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(6, rows.size());
		int inserted = 0, deleted = 0;
		for (String r : rows) {
			if (r.matches(ROW_INSERTED)) inserted++;
			if (r.matches(ROW_DELETED)) deleted++;
		}
		assertEquals(out, 3, inserted);
		assertEquals(out, 3, deleted);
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
	 * A row given another cell: not paired with its older version, whose cells differ in number (paired cell by cell,
	 * the row would be wider than either document once accepted or rejected); the older row deleted whole and the newer
	 * inserted whole.
	 */
	@Test public void aRowGivenACellIsReplacedWhole() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(60, row("Item 60 description", "quantity60 units", "price60 dollars", "delivered"));
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertTrue(rows.get(60), rows.get(60).matches(ROW_INSERTED) && rows.get(60).contains(">delivered</w:t>"));
		assertTrue(rows.get(61), rows.get(61).matches(ROW_DELETED) && rows.get(61).contains(">Item 60 description</w:delText>"));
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
	 * else marked.  (The table's, rows' and cells' properties are written as the newer's, as a matched table's always
	 * were, so a property in one document only never makes the rows beside it be diffed as text.)
	 */
	@Test public void aGridChangedAndARowInsertedAtTheTop() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.add(0, row("Heading", "Quantity", "Price"));
		Body n = body(table(3500, newer)), o = body(table(older));
		String out = redline(n, o);
		assertEquals(out, 1, count(out, "<w:tbl[ >]"));
		assertEquals(out, 1, count(out, "<w:tblGrid[ >]"));
		assertTrue(out, out.contains("<w:gridCol w:w=\"3500\"/>") && !out.contains("<w:gridCol w:w=\"3000\"/>"));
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
	 * common), not with the empty row, which is deleted whole.  (An empty row's likeness to a row with words is set at
	 * the pairing threshold, so a row sharing words wins.)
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
	 * A row given a cell, between bookmarks: the row is not paired (as many cells are needed), and the stretch holding
	 * it, bookmarks and all, is written whole, never diffed as tokens (which could insert a cell in a matched row).
	 */
	@Test public void aRowGivenACellBetweenBookmarks() throws Exception {
		List<String> older = schedule(150), newer = schedule(150);
		newer.set(60, "<w:bookmarkStart w:id=\"1\" w:name=\"row60\"/>"
				+ row("Item 60 description", "quantity60 units", "price60 dollars", "delivered") + "<w:bookmarkEnd w:id=\"1\"/>");
		Body n = body(table(newer)), o = body(table(older));
		String out = redline(n, o);
		assertTrue(out, out.contains("bookmarkStart"));
		List<String> rows = rows(out);
		assertEquals(151, rows.size());
		assertTrue(rows.get(60), rows.get(60).matches(ROW_INSERTED) && rows.get(60).contains(">delivered</w:t>"));
		assertTrue(rows.get(61), rows.get(61).matches(ROW_DELETED));
		assertEquals(out, 4, count(rows.get(60), "<w:tc[ >]"));
		assertEquals(out, 3, count(rows.get(61), "<w:tc[ >]"));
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
}
