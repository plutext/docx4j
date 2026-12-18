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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.RemovalHandler.Quantifier;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.BoundedRun;
import org.junit.Test;

/**
 * Removing content controls from tables nested in tables takes time in proportion to the document: the stylesheet
 * writes each cell and row once, as it converts it, where it used to convert each into a variable, look at it and
 * copy it out, so that content was copied once for every cell and row around it (tables 100 deep took 5.7 s, and the
 * time went up with the cube of the depth).  And what it writes is what it wrote: the cell rule (a cell ends with a
 * paragraph, a row has a cell) on each thing a cell can end with.
 */
public class RemovalHandlerDeepTablesTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"";

	private static String sdt(String tag, String content) {
		return "<w:sdt><w:sdtPr><w:tag w:val=\"" + tag + "\"/><w:id w:val=\"7\"/></w:sdtPr><w:sdtContent>" + content
				+ "</w:sdtContent></w:sdt>";
	}

	private static String p(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String table(String cellContent) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid>"
				+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr>" + cellContent + "</w:tc></w:tr></w:tbl>";
	}

	/** Tables nested this deep, each cell ending with a paragraph; in the innermost, controls of each kind */
	private static String nested(int depth) {
		String inner = sdt("od:xpath=x1", p("BOUND")) + sdt("od:condition=c1", p("COND"))
				+ sdt("od:resultConditionFalse=c2", p("GONE")) + sdt("plain", p("PLAIN"));
		for (int i = 0; i < depth; i++) inner = table(inner) + "<w:p/>";
		return inner;
	}

	private static WordprocessingMLPackage document(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	/** The body after the controls are removed, as XML without the namespace declarations */
	private static String removed(String body, final Quantifier quantifier) throws Exception {
		final WordprocessingMLPackage pkg = document(body);
		return BoundedRun.completes("removeSDTs", () -> {
			new RemovalHandler().removeSDTs(pkg, quantifier);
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

	/** The quickest of a few removals from tables nested this deep, in milliseconds */
	private static long quickest(int depth) throws Exception {
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 5; i++) {
			final WordprocessingMLPackage pkg = document(nested(depth));
			long start = System.nanoTime();
			BoundedRun.completes("removeSDTs, " + depth + " deep", () -> {
				new RemovalHandler().removeSDTs(pkg, Quantifier.ALL);
				return null;
			}, BoundedRun.DEFAULT_TIMEOUT_MS);
			best = Math.min(best, (System.nanoTime() - start) / 1_000_000);
		}
		return best;
	}

	// ------------------------------------------------------------------ depth

	/** Tables 80 deep: every table still there, the controls gone as at any depth */
	@Test
	public void theControlsAreRemovedFromTablesNestedDeeply() throws Exception {
		String xml = removed(nested(80), Quantifier.ALL);
		assertEquals(80, count(xml, "<w:tbl>"));
		assertEquals(80, count(xml, "<w:tc>"));
		assertEquals(0, count(xml, "<w:sdt>"));
		assertTrue(xml.contains("BOUND") && xml.contains("COND") && xml.contains("PLAIN"));
		assertFalse("the content of a condition which didn't hold goes with it", xml.contains("GONE"));
	}

	/**
	 * Four times the depth is not much more than four times the work: 80 deep takes less than ten times 20 deep.
	 * (Converted into a variable and copied out at each cell and row, it was some forty times: 2.9 s for 80 deep.)
	 */
	@Test
	public void theTimeGoesUpWithTheDocumentNotWithThePowerOfItsDepth() throws Exception {
		quickest(20); // the stylesheet compiled, the classes loaded
		long shallow = quickest(20);
		long deep = quickest(80);
		assertTrue("tables 20 deep " + shallow + " ms, 80 deep " + deep + " ms", deep <= 10 * Math.max(shallow, 30));
	}

	// ------------------------------------------------------------------ what a cell ends with

	/** A cell which ends with a paragraph, directly or in a control which stays or goes, gets no paragraph more */
	@Test
	public void aCellWhichEndsWithAParagraphIsLeftAsItIs() throws Exception {
		String[] cells = { p("A"), sdt("od:xpath=x1", p("A")), sdt("plain", p("A")), table(p("INNER")) + p("A"),
				"<w:customXml w:element=\"e\">" + p("A") + "</w:customXml>", p("A") + sdt("od:resultConditionFalse=c1", p("GONE")) };
		for (String cell : cells) {
			for (Quantifier q : new Quantifier[] { Quantifier.ALL, Quantifier.DEFAULT }) {
				String xml = removed(table(cell), q);
				String outer = xml.substring(0, xml.lastIndexOf("</w:tc>"));
				assertEquals(q + ": " + cell + " -> " + xml, 0, count(xml, "<w:p/>"));
				assertTrue(q + ": " + cell + " -> " + xml, outer.endsWith("</w:p>") || outer.endsWith("</w:sdt>") || outer.endsWith("</w:customXml>"));
			}
		}
	}

	/** A cell which would end with something else, or with nothing, is given a paragraph to end with */
	@Test
	public void aCellWhichWouldNotEndWithAParagraphIsGivenOne() throws Exception {
		String[] cells = {
				"",                                                      // nothing
				table(p("INNER")),                                       // a table
				sdt("od:resultConditionFalse=c1", p("GONE")),            // a control which goes with its content
				sdt("od:xpath=x1", "<w:p><w:r><w:t></w:t></w:r></w:p>"), // a bound control with no text: likewise
				p("A") + sdt("od:condition=c1", table(p("INNER"))),      // a control which goes, leaving a table last
				sdt("od:condition=c1", ""),                              // a control which goes, leaving nothing
				"<w:customXml w:element=\"e\">" + table(p("INNER")) + "</w:customXml>" };
		for (String cell : cells) {
			String xml = removed(table(cell), Quantifier.ALL);
			String outer = xml.substring(0, xml.lastIndexOf("</w:tc>"));
			assertTrue(cell + " -> " + xml, outer.endsWith("<w:p/>"));
			assertEquals(cell + " -> " + xml, 1, count(xml, "<w:p/>"));
		}
	}

	/** A row left with no cell goes; one whose cell was in a control which went keeps a cell */
	@Test
	public void aRowKeepsACellOrGoes() throws Exception {
		String rowOfNoCells = "<w:tbl><w:tblPr/><w:tr><w:trPr/></w:tr><w:tr><w:tc>" + p("KEPT") + "</w:tc></w:tr></w:tbl>";
		String xml = removed(rowOfNoCells, Quantifier.ALL);
		assertEquals(xml, 1, count(xml, "<w:tr>"));
		assertTrue(xml, xml.contains("KEPT"));

		String cellInAControlWhichGoes = "<w:tbl><w:tblPr/><w:tr>" + sdt("od:resultConditionFalse=c1", "<w:tc>" + p("GONE") + "</w:tc>")
				+ "</w:tr></w:tbl>";
		xml = removed(cellInAControlWhichGoes, Quantifier.ALL);
		assertEquals(xml, 1, count(xml, "<w:tr>"));
		assertEquals(xml, 1, count(xml, "<w:tc>"));
		assertFalse(xml, xml.contains("GONE"));
	}

	private static String cell(int width, String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	/**
	 * A control which goes leaves each cell of its row, emptied, its tcPr kept, wherever it stands in the control
	 * (17.3.10; one cell, with the first's tcPr, stood for them all): not a nested table's cells, and nothing where
	 * the control holds rows
	 */
	@Test
	public void aControlWhichGoesLeavesEachOfItsCells() throws Exception {
		String cells = cell(700, p("GONE1")) + sdt("plain", cell(800, p("GONE2")))
				+ cell(900, table(p("INNER")) + "<w:p/>");
		String xml = removed("<w:tbl><w:tblPr/><w:tr>" + cell(1000, p("A")) + sdt("od:resultConditionFalse=c1", cells)
				+ "</w:tr></w:tbl>", Quantifier.ALL);
		assertFalse(xml, xml.contains("GONE") || xml.contains("INNER"));
		String row = xml.substring(xml.indexOf("<w:tr>"), xml.indexOf("</w:tr>"));
		assertEquals(xml, 4, count(row, "<w:tc>"));
		assertTrue(xml, row.indexOf("w:w=\"1000\"") < row.indexOf("w:w=\"700\"")
				&& row.indexOf("w:w=\"700\"") < row.indexOf("w:w=\"800\"") && row.indexOf("w:w=\"800\"") < row.indexOf("w:w=\"900\""));

		String rowsInAControlWhichGoes = "<w:tbl><w:tblPr/>" + sdt("od:resultRepeatZero=r1", "<w:tr>" + cell(700, p("GONE")) + "</w:tr>")
				+ "<w:tr>" + cell(1000, p("KEPT")) + "</w:tr></w:tbl>";
		xml = removed(rowsInAControlWhichGoes, Quantifier.ALL);
		assertEquals(xml, 1, count(xml, "<w:tr>"));
		assertEquals(xml, 1, count(xml, "<w:tc>"));
		assertTrue(xml, xml.contains("KEPT") && !xml.contains("GONE"));
	}
}
