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
package org.docx4j.model.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.XmlUtils;
import org.docx4j.model.revisions.TrackedChange;
import org.docx4j.model.revisions.TrackedChangeFilter;
import org.docx4j.model.revisions.TrackedChanges;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A field with only some of its marks or its code tracked as deleted (CR-046 section 15, WD REQ-409): Word deletes it
 * whole where its begin or its end is, and Accept All leaves nothing of it (round wd116, 31 December 2026).
 */
public class PartlyDeletedFieldTest {

	private static int id = 10;

	private static String tracked(String kind, String author, String content) {
		return "<w:" + kind + " w:id=\"" + (id++) + "\" w:author=\"" + author + "\" w:date=\"2025-01-02T03:04:00Z\">" + content + "</w:" + kind + ">";
	}

	private static String del(String... runs) {
		return tracked("del", "A", String.join("", runs));
	}

	private static String ch(String type) {
		return "<w:r><w:fldChar w:fldCharType=\"" + type + "\"/></w:r>";
	}

	private static String code(String s) {
		return "<w:r><w:instrText xml:space=\"preserve\">" + s + "</w:instrText></w:r>";
	}

	private static String dcode(String s) {
		return code(s).replace("instrText", "delInstrText");
	}

	private static String t(String s) {
		return "<w:r><w:t xml:space=\"preserve\">" + s + "</w:t></w:r>";
	}

	private static String dt(String s) {
		return "<w:r><w:delText xml:space=\"preserve\">" + s + "</w:delText></w:r>";
	}

	private static final String B = ch("begin"), S = ch("separate"), E = ch("end");
	private static final String CODE_LEFT = del(B, dcode(" REF tab1 ")) + code("\\* MERGEFORMAT ") + del(S, dt("Table 1"), E);
	private static final String END_DELETED = B + code(" REF tab1 ") + S + t("Table 1") + del(E);
	private static final String BEGIN_DELETED = del(B) + code(" REF tab1 ") + S + t("Table 1") + E;
	private static final String CODE_PART_DELETED = B + code(" REF tab1 ") + del(dcode("\\* MERGEFORMAT ")) + S + t("Table 1") + E;

	private static WordprocessingMLPackage load(String field) throws Exception {
		return MiniDocx.body("<w:p>" + t("to ") + field + t("and") + "</w:p><w:p>" + t("last") + "</w:p>").load();
	}

	private static String view(String field, TextView view) throws Exception {
		return PlainText.of(Texts.of(load(field), TextOptions.of(view)));
	}

	private static String xml(WordprocessingMLPackage pkg) {
		return XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
	}

	/** Accepted, the document has nothing of the field, whatever is left in the views agrees, and rejected it has the field. */
	private static void goes(String field) throws Exception {
		WordprocessingMLPackage pkg = load(field);
		TrackedChanges.acceptAll(pkg);
		String xml = xml(pkg);
		assertFalse(xml, xml.contains("instrText") || xml.contains("fldChar") || xml.contains("Table 1") || xml.contains("<w:del"));
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
		assertEquals("to and\nlast\n", view(field, TextView.ACCEPTED));
		assertEquals("to {--Table 1--}and\nlast\n", view(field, TextView.MARKUP));
		stays(field, false);
	}

	private static void stays(String field, boolean accept) throws Exception {
		WordprocessingMLPackage pkg = load(field);
		if (accept) TrackedChanges.acceptAll(pkg);
		else TrackedChanges.rejectAll(pkg);
		String xml = xml(pkg);
		assertEquals(xml, 4, xml.split("<w:fldChar ").length);
		assertTrue(xml, xml.contains(" REF tab1 ") && !xml.contains("delInstrText") && !xml.contains("<w:del"));
		assertEquals("to Table 1and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
		assertEquals("to Table 1and\nlast\n", view(field, accept ? TextView.ACCEPTED : TextView.ORIGINAL));
	}

	@Test public void codeThatWasNotDeletedGoesWithItsField() throws Exception {
		goes(CODE_LEFT);
	}

	@Test public void aFieldWhoseEndIsDeletedGoesWhole() throws Exception {
		goes(END_DELETED);
	}

	@Test public void aFieldWhoseBeginIsDeletedGoesWhole() throws Exception {
		goes(BEGIN_DELETED);
	}

	@Test public void aFieldWithPartOfItsCodeDeletedStays() throws Exception {
		stays(CODE_PART_DELETED, true);
		stays(CODE_PART_DELETED, false);
	}

	/** What else is in a run with the field's begin stays; a link in the field, all of whose content went, does not. */
	@Test public void onlyTheFieldGoes() throws Exception {
		String run = "<w:r><w:t xml:space=\"preserve\">x </w:t><w:fldChar w:fldCharType=\"begin\"/><w:instrText> REF a </w:instrText></w:r>";
		String field = run + S + "<w:hyperlink w:anchor=\"a\">" + t("Table 1") + "</w:hyperlink>" + del(E, dt(" y"));
		WordprocessingMLPackage pkg = load(field);
		TrackedChanges.acceptAll(pkg);
		String xml = xml(pkg);
		assertFalse(xml, xml.contains("<w:hyperlink") || xml.contains("instrText") || xml.contains("fldChar"));
		assertEquals("to x and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
		assertEquals("to x and\nlast\n", view(field, TextView.ACCEPTED));
	}

	/** One deletion accepted on its own, or one author's, takes the field too. */
	@Test public void oneChangeAcceptedTakesTheField() throws Exception {
		WordprocessingMLPackage pkg = load(END_DELETED);
		for (TrackedChange change : TrackedChanges.in(pkg)) change.accept();
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
		pkg = load(tracked("ins", "B", t("new ")) + BEGIN_DELETED);
		assertEquals(1, TrackedChanges.acceptAll(pkg, new TrackedChangeFilter().authors("A")));
		String xml = xml(pkg);
		assertTrue(xml, xml.contains("<w:ins ") && !xml.contains("instrText") && !xml.contains("Table 1"));
	}

	private static final String CENTRE = "<w:pPr><w:jc w:val=\"center\"/></w:pPr>", RIGHT = "<w:pPr><w:jc w:val=\"right\"/></w:pPr>";

	/** Accepted: one paragraph, right-aligned, with nothing of the field; each view reads as its resolved copy. */
	private static void goesOver(String body) throws Exception {
		body = "<w:p>" + CENTRE + t("to ") + body + t("and") + "</w:p><w:p>" + t("last") + "</w:p>";
		WordprocessingMLPackage pkg = MiniDocx.body(body).load();
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ACCEPTED))));
		String original = PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ORIGINAL)));
		TrackedChanges.acceptAll(pkg);
		String xml = xml(pkg);
		assertFalse(xml, xml.contains("instrText") || xml.contains("fldChar") || xml.contains("<w:del") || xml.contains("<w:tbl>"));
		assertTrue(xml, xml.contains("\"right\"") && !xml.contains("\"center\""));
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
		pkg = MiniDocx.body(body).load();
		TrackedChanges.rejectAll(pkg);
		xml = xml(pkg);
		assertTrue(xml, xml.contains("\"right\"") && xml.contains("\"center\"") && !xml.contains("<w:del"));
		assertEquals(xml, 4, xml.split("<w:fldChar ").length);
		assertEquals(original, PlainText.of(Texts.of(pkg, new TextOptions())));
	}

	private static final String NEXT = "</w:p><w:p>" + RIGHT;

	/** Rounds cr043-mp1 and cr043-mf1: over paragraphs the field goes whole too, and what is either side of it is one paragraph. */
	@Test public void aFieldOverParagraphsGoesWholeAndJoinsWhatIsEitherSide() throws Exception {
		String code = " MERGEFIELD Name ";
		goesOver(del(B) + code(code) + S + t("one") + NEXT + t("two") + E); // the begin alone
		goesOver(B + code(code) + S + t("one") + NEXT + t("two") + del(E)); // the end alone
		goesOver(del(B, dcode(code), S) + t("one") + "</w:p><w:p>" + t("middle") + NEXT + t("two") + del(E));
		goesOver(del(B, dcode(code)) + code("\\* MERGEFORMAT ") + del(S, dt("one")) + NEXT + del(dt("two"), E)); // a real document's
	}

	private static final String TABLE = "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc><w:p>" + t("cell") + "</w:p></w:tc></w:tr></w:tbl>";
	private static final String MARK_DELETED = "<w:pPr><w:rPr><w:del w:id=\"6\" w:author=\"A\" w:date=\"2025-01-02T03:04:00Z\"/></w:rPr></w:pPr>";

	/** Round core-ts-field-spans: a section break, a table or a control inside the field goes with it. */
	@Test public void whatIsInsideAFieldOverParagraphsGoesWithIt() throws Exception {
		String open = B + code(" QUOTE \"k\" ") + S + t("one");
		goesOver(open + "</w:p>" + TABLE + "<w:p>" + RIGHT + t("two") + del(E));
		goesOver(open + "</w:p><w:sdt><w:sdtContent><w:p>" + t("held") + "</w:p></w:sdtContent></w:sdt><w:p>" + RIGHT + t("two") + del(E));
		goesOver(open + "</w:p><w:p><w:pPr><w:sectPr/></w:pPr>" + t("section") + NEXT + t("two") + del(E));
		// a deleted mark before the table is not judged by the table, which goes
		goesOver(open + "</w:p><w:p>" + MARK_DELETED + del(dt("gone")) + "</w:p>" + TABLE + "<w:p>" + RIGHT + t("two") + del(E));
		goesOver(open + "</w:p><w:p>" + MARK_DELETED + t("text") + "</w:p>" + TABLE + "<w:p>" + RIGHT + t("two") + del(E));
	}

	/** The same round: a contents table in its control, only its last end deleted, keeps its heading and one empty paragraph. */
	@Test public void aContentsTableWithItsEndDeletedLosesItsEntries() throws Exception {
		String entry = t("first") + B + code(" PAGEREF spot ") + S + t("1") + E;
		String body = "<w:sdt><w:sdtContent><w:p>" + t("Contents") + "</w:p><w:p>" + B + code(" TOC \\o ") + S + entry + "</w:p><w:p>" + entry + "</w:p><w:p>" + del(E)
				+ "</w:p></w:sdtContent></w:sdt><w:p>" + t("last") + "</w:p>";
		WordprocessingMLPackage pkg = MiniDocx.body(body).load();
		String accepted = PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ACCEPTED)));
		TrackedChanges.acceptAll(pkg);
		String xml = xml(pkg);
		assertFalse(xml, xml.contains("first") || xml.contains("fldChar") || xml.contains("instrText"));
		assertEquals(xml, 4, xml.split("<w:p>|<w:p/>").length); // the heading, the empty one, and the one after
		assertEquals(PlainText.of(Texts.of(pkg, new TextOptions())), accepted);
	}

	/** The paragraph mark inside deleted as well: joined once, not twice. */
	@Test public void aFieldOverParagraphsWithTheMarkBetweenDeleted() throws Exception {
		String mark = "<w:pPr><w:rPr><w:del w:id=\"5\" w:author=\"A\" w:date=\"2025-01-02T03:04:00Z\"/></w:rPr></w:pPr>";
		String body = "<w:p>" + mark + t("to ") + del(B, dcode(" REF a "), S, dt("one")) + "</w:p><w:p>" + t("two") + del(E) + t("and") + "</w:p><w:p>" + t("last") + "</w:p>";
		WordprocessingMLPackage pkg = MiniDocx.body(body).load();
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, TextOptions.of(TextView.ACCEPTED))));
		TrackedChanges.acceptAll(pkg);
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
		// one change at a time, in the document's order
		pkg = MiniDocx.body(body).load();
		while (!TrackedChanges.in(pkg).isEmpty()) TrackedChanges.in(pkg).get(0).accept();
		assertEquals("to and\nlast\n", PlainText.of(Texts.of(pkg, new TextOptions())));
	}
}
