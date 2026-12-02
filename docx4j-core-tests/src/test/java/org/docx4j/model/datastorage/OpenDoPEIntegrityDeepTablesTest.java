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
package org.docx4j.model.datastorage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.junit.Test;

/**
 * The integrity step of a bind (OpenDoPEIntegrity) takes time in proportion to the document on tables nested in
 * tables: its stylesheet writes each cell and each content control once, as it converts it, where it used to convert
 * each into a variable, look at it and copy it out, so that content was copied once for every cell around it (tables
 * 100 deep took 4 s, and the time went up with the cube of the depth).  And what it writes is what it wrote: a cell
 * ends with a paragraph, a control left with nothing is given one, a control in a row holds a cell.
 */
public class OpenDoPEIntegrityDeepTablesTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\"";

	private static String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>" + content
				+ "</w:sdtContent></w:sdt>";
	}

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String table(String cells) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr>" + cells + "</w:tr></w:tbl>";
	}

	private static String cell(String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	/** Tables nested this deep, each cell ending with a paragraph; in the innermost, controls, one of them empty */
	private static String nested(int depth) {
		String inner = sdt("od:xpath=x1", p("BOUND")) + sdt("od:condition=c1", p("COND")) + sdt("od:condition=c2", "")
				+ sdt("plain", p("PLAIN"));
		for (int i = 0; i < depth; i++) inner = table(cell(inner)) + "<w:p/>";
		return inner;
	}

	private static WordprocessingMLPackage document(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	/** The body after the integrity step, as XML without the namespace declarations */
	private static String made(String body) throws Exception {
		final WordprocessingMLPackage pkg = document(body);
		return BoundedRun.completes("OpenDoPEIntegrity", () -> {
			new OpenDoPEIntegrity().process(pkg);
			String xml = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getJaxbElement(), true, false);
			xml = xml.substring(xml.indexOf("<w:body>") + "<w:body>".length(), xml.lastIndexOf("</w:body>"));
			return xml.replaceAll(" xmlns:[a-zA-Z0-9]+=\"[^\"]*\"", "");
		}, BoundedRun.DEFAULT_TIMEOUT_MS);
	}

	private static int count(String xml, String s) {
		int n = 0;
		for (int i = xml.indexOf(s); i >= 0; i = xml.indexOf(s, i + 1)) n++;
		return n;
	}

	/** The quickest of a few runs on tables nested this deep, in milliseconds */
	private static long quickest(int depth) throws Exception {
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 5; i++) {
			final WordprocessingMLPackage pkg = document(nested(depth));
			long start = System.nanoTime();
			BoundedRun.completes("OpenDoPEIntegrity, " + depth + " deep", () -> {
				new OpenDoPEIntegrity().process(pkg);
				return null;
			}, BoundedRun.DEFAULT_TIMEOUT_MS);
			best = Math.min(best, (System.nanoTime() - start) / 1_000_000);
		}
		return best;
	}

	// ------------------------------------------------------------------ depth

	/** Tables 80 deep: every table and control still there, the empty control given its paragraph */
	@Test
	public void tablesNestedDeeplyAreLeftAsTheyAre() throws Exception {
		String xml = made(nested(80));
		assertEquals(80, count(xml, "<w:tbl>"));
		assertEquals(80, count(xml, "<w:tc>"));
		assertEquals(4, count(xml, "<w:sdt>"));
		assertTrue(xml.contains("BOUND") && xml.contains("COND") && xml.contains("PLAIN"));
		// the 80 paragraphs the cells end with, and the one the empty control is given
		assertEquals(xml, 81, count(xml, "<w:p/>"));
		assertTrue(xml, xml.contains("<w:sdtContent><w:p/></w:sdtContent>"));
	}

	/**
	 * Four times the depth is not much more than four times the work: 80 deep takes less than ten times 20 deep.
	 * (Converted into a variable and copied out at each cell, it was some fourteen times and more: 1.9 s for 80 deep.)
	 */
	@Test
	public void theTimeGoesUpWithTheDocumentNotWithThePowerOfItsDepth() throws Exception {
		quickest(20); // the stylesheet compiled, the classes loaded
		long shallow = quickest(20);
		long deep = quickest(80);
		assertTrue("tables 20 deep " + shallow + " ms, 80 deep " + deep + " ms", deep <= 10 * Math.max(shallow, 30));
	}

	// ------------------------------------------------------------------ what is written

	/** A cell which ends with a paragraph, directly or in a control, gets no paragraph more */
	@Test
	public void aCellWhichEndsWithAParagraphIsLeftAsItIs() throws Exception {
		String[] cells = { p("A"), sdt("od:xpath=x1", p("A")), sdt("plain", sdt("plain", p("A"))), table(cell(p("INNER"))) + p("A"),
				"<w:customXml w:element=\"e\">" + p("A") + "</w:customXml>" };
		for (String content : cells) {
			String xml = made(table(cell(content)));
			assertEquals(content + " -> " + xml, 0, count(xml, "<w:p/>"));
		}
	}

	/** A cell which doesn't end with a paragraph is given one; a control left with nothing is given one itself */
	@Test
	public void aCellOrAControlWithoutItsParagraphIsGivenOne() throws Exception {
		// a table last, bare or in a control: the cell is given a paragraph after it
		for (String content : new String[] { "", table(cell(p("INNER"))), sdt("plain", table(cell(p("INNER")))),
				p("A") + "<w:customXml w:element=\"e\">" + table(cell(p("INNER"))) + "</w:customXml>" }) {
			String xml = made(table(cell(content)));
			String outer = xml.substring(0, xml.lastIndexOf("</w:tc>"));
			assertTrue(content + " -> " + xml, outer.endsWith("<w:p/>"));
			assertEquals(content + " -> " + xml, 1, count(xml, "<w:p/>"));
		}
		// a control with nothing in it is given a paragraph, which is then what the cell ends with
		String xml = made(table(cell(p("A") + sdt("od:condition=c1", ""))));
		assertEquals(xml, 1, count(xml, "<w:p/>"));
		assertTrue(xml, xml.contains("<w:sdtContent><w:p/></w:sdtContent></w:sdt></w:tc>"));
		// at the body's level too
		xml = made(sdt("od:condition=c1", ""));
		assertTrue(xml, xml.contains("<w:sdtContent><w:p/></w:sdtContent>"));
	}

	/** A control around cells keeps them; one in a row which holds no cell is given one, wherever it stands */
	@Test
	public void aControlInARowHoldsACell() throws Exception {
		String xml = made(table(sdt("od:condition=c1", cell(p("KEPT")))));
		assertEquals(xml, 1, count(xml, "<w:tc>"));
		assertTrue(xml, xml.contains("KEPT"));
		assertEquals(xml, 0, count(xml, "<w:p/>"));

		xml = made(table(cell(p("FIRST")) + sdt("od:condition=c1", "")));
		assertEquals(xml, 2, count(xml, "<w:tc>"));
		assertTrue(xml, xml.contains("<w:sdtContent><w:tc><w:p/></w:tc></w:sdtContent>"));

		// a control around a control which holds no cell: the inner one is given the cell, the outer keeps it
		xml = made(table(cell(p("FIRST")) + sdt("od:repeat=r1", sdt("od:condition=c1", ""))));
		assertEquals(xml, 2, count(xml, "<w:tc>"));
		assertEquals(xml, 2, count(xml, "<w:sdt>"));
		assertEquals(xml, 1, count(xml, "<w:p/>"));
	}

	/**
	 * A control whose only content is a comment's range mark: the first of an id is kept, and the control with it;
	 * one whose mark was met before is dropped, and the control, left with nothing, is given a paragraph.
	 */
	@Test
	public void aControlLeftWithNothingWhenItsCommentMarkIsDropped() throws Exception {
		String mark = "<w:commentRangeStart w:id=\"5\"/>";
		String xml = made(table(cell(p("A") + sdt("plain", mark) + p("B"))));
		assertEquals(xml, 1, count(xml, "<w:commentRangeStart"));
		assertEquals(xml, 0, count(xml, "<w:p/>"));

		xml = made(mark + table(cell(p("A") + sdt("plain", mark))));
		assertEquals("the second mark of the id is dropped: " + xml, 1, count(xml, "<w:commentRangeStart"));
		assertTrue(xml, xml.contains("<w:sdtContent><w:p/></w:sdtContent></w:sdt></w:tc>"));
		assertEquals(xml, 1, count(xml, "<w:p/>"));
	}
}
