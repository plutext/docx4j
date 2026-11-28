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
import org.docx4j.convert.out.common.HiddenText;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Style;
import org.junit.After;
import org.junit.Test;

/**
 * Hidden text (w:vanish) in the HTML output, as Word 365 prints it (probe mcvanish1, mv02-marks-styles, measured
 * 2026-11-28): a run with no w:rPr of its own is hidden by its paragraph style's w:vanish, and a paragraph whose
 * runs and whose mark are all hidden leaves no line, where one whose mark is not hidden leaves an empty line. Until
 * 17.3.7 the paragraph style's w:vanish was not applied to such a run, and every paragraph of hidden runs was
 * written as a p holding a no-break space, its mark hidden or not. Both HTML writers.
 */
public class HtmlHiddenTextTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String HIDDEN_RUN = "<w:r><w:rPr><w:vanish/></w:rPr><w:t>%s</w:t></w:r>";

	private static final String[] PARAGRAPHS = {
		"<w:p><w:r><w:t>T_FIRST</w:t></w:r></w:p>",
		// its runs and its mark hidden: no line
		"<w:p><w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr>" + String.format(HIDDEN_RUN, "T_MARK_HIDDEN") + "</w:p>",
		"<w:p><w:r><w:t>T_SECOND</w:t></w:r></w:p>",
		// its runs hidden, its mark not: an empty line
		"<w:p><w:pPr><w:rPr><w:noProof/></w:rPr></w:pPr>" + String.format(HIDDEN_RUN, "T_MARK_SHOWN") + "</w:p>",
		"<w:p><w:r><w:t>T_THIRD</w:t></w:r></w:p>",
		// hidden by its paragraph style, the run with no w:rPr: no line
		"<w:p><w:pPr><w:pStyle w:val=\"ParaHidden\"/></w:pPr><w:r><w:t>T_STYLE_HIDDEN</w:t></w:r></w:p>",
		"<w:p><w:r><w:t>T_FOURTH</w:t></w:r></w:p>",
		// in that style, a run which says it is not hidden is shown
		"<w:p><w:pPr><w:pStyle w:val=\"ParaHidden\"/></w:pPr><w:r><w:t>T_STYLE_PART</w:t></w:r>"
				+ "<w:r><w:rPr><w:vanish w:val=\"0\"/></w:rPr><w:t>T_STYLE_SHOWN</w:t></w:r></w:p>",
		"<w:p><w:r><w:t>T_LAST</w:t></w:r></w:p>" };

	@After
	public void reset() {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, false);
	}

	private static String body(int flag) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((Style) XmlUtils.unmarshalString(
				"<w:style " + W + " w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"ParaHidden\"><w:name w:val=\"Para Hidden\"/>"
				+ "<w:basedOn w:val=\"Normal\"/><w:rPr><w:vanish/></w:rPr></w:style>"));
		for (String p : PARAGRAPHS) {
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(p.replaceFirst("<w:p>", "<w:p " + W + ">")));
		}
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, out, flag);
		String html = out.toString("UTF-8");
		return html.substring(html.indexOf("<body"));
	}

	/** How many p elements stand between the paragraphs holding the two tokens. */
	private static int paragraphsBetween(String body, String before, String after) {
		int from = body.indexOf(before), to = body.indexOf(after);
		assertTrue(before + " and " + after + " in " + body, from >= 0 && to > from);
		Matcher m = Pattern.compile("<p[ >]").matcher(body.substring(from, to));
		int n = 0;
		while (m.find()) n++;
		return n - 1; // less the p of the token after
	}

	/** Whether the two tokens are in one p. */
	private static boolean sameParagraph(String body, String before, String after) {
		return paragraphsBetween(body, before, after) < 0;
	}

	private static void hiddenAsWordPrintsIt(String writer, String body) {
		for (String hidden : new String[] { "T_MARK_HIDDEN", "T_MARK_SHOWN", "T_STYLE_HIDDEN", "T_STYLE_PART" }) {
			assertFalse(writer + ": " + hidden + " written: " + body, body.contains(hidden));
		}
		assertTrue(writer + ": a run which says it is not hidden: " + body, body.contains("T_STYLE_SHOWN"));
		assertEquals(writer + ": runs and mark hidden: " + body, 0, paragraphsBetween(body, "T_FIRST", "T_SECOND"));
		assertEquals(writer + ": runs hidden, mark not: " + body, 1, paragraphsBetween(body, "T_SECOND", "T_THIRD"));
		assertEquals(writer + ": hidden by the paragraph style: " + body, 0, paragraphsBetween(body, "T_THIRD", "T_FOURTH"));
		// a shown run in the hidden style: its mark hidden by the style too, it runs on into the last (CR-092)
		assertEquals(writer + ": a shown run in the hidden style: " + body, 0, paragraphsBetween(body, "T_FOURTH", "T_STYLE_SHOWN"));
		assertTrue(writer + ": joined to the last: " + body, sameParagraph(body, "T_STYLE_SHOWN", "T_LAST"));
	}

	private static void printed(String writer, int flag) throws Exception {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, true);
		String body = body(flag);
		for (String token : new String[] { "T_MARK_HIDDEN", "T_MARK_SHOWN", "T_STYLE_HIDDEN", "T_STYLE_PART", "T_STYLE_SHOWN" }) {
			assertTrue(writer + ": " + token + " with printHiddenText: " + body, body.contains(token));
		}
	}

	private static final String HIDDEN_MARK = "<w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr>";
	private static final String NUMBERED = "<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr>";

	private static String html(WordprocessingMLPackage pkg, int flag) throws Exception {
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, out, flag);
		String html = out.toString("UTF-8");
		return html.substring(html.indexOf("<body"));
	}

	/**
	 * The last paragraph of a table cell keeps its line though wholly hidden, so a cell keeps at least one; a wholly
	 * hidden paragraph before it leaves none. Word 365, probe hidepara1 (h01-cells, T2 to T5), 2026-11-28.
	 */
	private static void aCellsLastParagraphKeepsItsLine(String writer, int flag) throws Exception {
		String[] cells = {
			"<w:p><w:r><w:t>C_ONE</w:t></w:r></w:p><w:p>" + HIDDEN_MARK + String.format(HIDDEN_RUN, "C_HIDDEN_LAST") + "</w:p>",
			"<w:p>" + HIDDEN_MARK + String.format(HIDDEN_RUN, "C_HIDDEN_ONLY") + "</w:p>",
			"<w:p><w:r><w:t>C_THREE</w:t></w:r></w:p><w:p>" + HIDDEN_MARK + "</w:p>",
			"<w:p>" + HIDDEN_MARK + String.format(HIDDEN_RUN, "C_HIDDEN_FIRST") + "</w:p><w:p><w:r><w:t>C_FOUR</w:t></w:r></w:p>" };
		int[] paragraphs = { 2, 1, 2, 1 };
		StringBuilder tbl = new StringBuilder("<w:tbl " + W + "><w:tblPr><w:tblW w:w=\"4000\" w:type=\"dxa\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid>");
		for (String cell : cells) {
			tbl.append("<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4000\" w:type=\"dxa\"/></w:tcPr>").append(cell).append("</w:tc></w:tr>");
		}
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(tbl.append("</w:tbl>").toString()));
		String body = html(pkg, flag);
		assertFalse(writer + ": hidden text written: " + body, body.contains("C_HIDDEN"));
		String[] tds = body.split("<td[ >]");
		assertEquals(writer + ": " + body, cells.length + 1, tds.length);
		for (int i = 0; i < cells.length; i++) {
			Matcher m = Pattern.compile("<p[ >]").matcher(tds[i + 1]);
			int n = 0;
			while (m.find()) n++;
			assertEquals(writer + ": paragraphs in cell " + i + ": " + body, paragraphs[i], n);
		}
	}

	/**
	 * A wholly hidden numbered paragraph uses up its number: the item after it is 3. Word 365, probe hidepara1
	 * (h02-numbered, L2), 2026-11-28.
	 */
	private static void aHiddenItemUsesUpItsNumber(String writer, int flag) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp = new org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart();
		pkg.getMainDocumentPart().addTargetPart(ndp);
		ndp.setJaxbElement((org.docx4j.wml.Numbering) XmlUtils.unmarshalString("<w:numbering " + W + "><w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"singleLevel\"/>"
				+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/></w:lvl></w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>"));
		String[] items = {
			"<w:p " + W + "><w:pPr>" + NUMBERED + "</w:pPr><w:r><w:t>N_A</w:t></w:r></w:p>",
			"<w:p " + W + "><w:pPr>" + NUMBERED + "<w:rPr><w:vanish/></w:rPr></w:pPr>" + String.format(HIDDEN_RUN, "N_HIDDEN") + "</w:p>",
			"<w:p " + W + "><w:pPr>" + NUMBERED + "</w:pPr><w:r><w:t>N_C</w:t></w:r></w:p>" };
		for (String item : items) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(item));
		String body = html(pkg, flag);
		assertFalse(writer + ": " + body, body.contains("N_HIDDEN"));
		assertTrue(writer + ": the first item is 1: " + body, Pattern.compile(">1\\.</span>(<span[^>]*>)*N_A").matcher(body).find());
		assertTrue(writer + ": the item after the hidden one is 3: " + body, Pattern.compile(">3\\.</span>(<span[^>]*>)*N_C").matcher(body).find());
		assertFalse(writer + ": the hidden item's label written: " + body, body.contains(">2.</span>"));
	}

	private static String run(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String para(String pPr, String markRPr, String runs) {
		return "<w:p " + W + "><w:pPr>" + pPr + (markRPr.isEmpty() ? "" : "<w:rPr>" + markRPr + "</w:rPr>") + "</w:pPr>" + runs + "</w:p>";
	}

	/**
	 * A paragraph whose mark is hidden runs on into the next, a chain into all of them, a run-in heading (Word's style
	 * separator: w:vanish and w:specVanish on the mark) into its text, which keeps its own look; not into a table.
	 * The joined line takes the first's label, and the second uses up its number. Word 365, round hidepara2 (j01, j02,
	 * j03, j06), 28 November 2026 (CR-092).
	 */
	private static void aHiddenMarkJoins(String writer, int flag) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle().add((Style) XmlUtils.unmarshalString(
				"<w:style " + W + " w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"ProbeRunIn\"><w:name w:val=\"ProbeRunIn\"/>"
				+ "<w:basedOn w:val=\"Normal\"/><w:rPr><w:b/><w:color w:val=\"FF0000\"/><w:sz w:val=\"28\"/></w:rPr></w:style>"));
		org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp = new org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart();
		pkg.getMainDocumentPart().addTargetPart(ndp);
		ndp.setJaxbElement((org.docx4j.wml.Numbering) XmlUtils.unmarshalString("<w:numbering " + W + "><w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"singleLevel\"/>"
				+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/></w:lvl></w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>"));
		String hide = "<w:vanish/>";
		String[] blocks = {
			para("", "", run("J_BEFORE")),
			para("", hide, run("J1_A")), para("", "", run("J1_B")),
			para("", hide, run("J3_A")), para("", hide, run("J3_B")), para("", "", run("J3_C")),
			para("<w:pStyle w:val=\"ProbeRunIn\"/>", hide + "<w:specVanish/>", run("S1_HEAD")), para("", "", run("S1_BODY")),
			para(NUMBERED, "", run("K1_A")), para(NUMBERED, hide, run("K1_B")), para(NUMBERED, "", run("K1_C")), para(NUMBERED, "", run("K1_D")),
			para("", hide, run("E1_A")),
			"<w:tbl " + W + "><w:tblPr/><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc>"
					+ para("", hide, run("C_A")).replace(" " + W, "") + para("", "", run("C_B")).replace(" " + W, "") + "</w:tc></w:tr></w:tbl>",
			para("", "", run("J_AFTER")) };
		for (String b : blocks) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(b));
		String body = html(pkg, flag);
		assertTrue(writer + ": " + body, sameParagraph(body, "J1_A", "J1_B"));
		assertTrue(writer + ": " + body, sameParagraph(body, "J3_A", "J3_C"));
		assertTrue(writer + ": " + body, sameParagraph(body, "S1_HEAD", "S1_BODY"));
		assertTrue(writer + ": " + body, sameParagraph(body, "K1_B", "K1_C"));
		assertTrue(writer + ": " + body, sameParagraph(body, "C_A", "C_B"));
		assertFalse(writer + ": not into a table: " + body, sameParagraph(body, "E1_A", "C_A"));
		assertTrue(writer + ": the joined line takes b's label: " + body, Pattern.compile(">2\\.</span>(<span[^>]*>)*K1_B").matcher(body).find());
		assertTrue(writer + ": c uses up its number: " + body, Pattern.compile(">4\\.</span>(<span[^>]*>)*K1_D").matcher(body).find());
		assertFalse(writer + ": c's label: " + body, body.contains(">3.</span>"));
		// the body text moved into the heading's paragraph doesn't take its bold
		Matcher m = Pattern.compile("<span([^>]*)>S1_BODY").matcher(body);
		assertTrue(writer + ": " + body, m.find());
		assertTrue(writer + ": the moved run's look: " + m.group(1), m.group(1).contains("font-weight: normal"));
	}

	/**
	 * A numbered paragraph joined to the one before it, and ending its table cell, still uses up its number: the item
	 * after the table is 4. Word 365, round hidepara4 (j09, U4), 28 November 2026 (CR-092).
	 */
	private static void aJoinedItemEndingItsCellIsCounted(String writer, int flag) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart ndp = new org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart();
		pkg.getMainDocumentPart().addTargetPart(ndp);
		ndp.setJaxbElement((org.docx4j.wml.Numbering) XmlUtils.unmarshalString("<w:numbering " + W + "><w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"singleLevel\"/>"
				+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/></w:lvl></w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num></w:numbering>"));
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:tbl " + W + "><w:tblPr/><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:tc>"
				+ "<w:p><w:pPr>" + NUMBERED + "</w:pPr><w:r><w:t>U4_A</w:t></w:r></w:p>"
				+ "<w:p><w:pPr>" + NUMBERED + "<w:rPr><w:vanish/></w:rPr></w:pPr><w:r><w:t>U4_B</w:t></w:r></w:p>"
				+ "<w:p><w:pPr>" + NUMBERED + "</w:pPr><w:r><w:t>U4_C</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"));
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(para(NUMBERED, "", run("U4_D"))));
		String body = html(pkg, flag);
		assertTrue(writer + ": " + body, sameParagraph(body, "U4_B", "U4_C") || Pattern.compile("U4_B(</span>)?(<span[^>]*>)*U4_C").matcher(body).find());
		assertTrue(writer + ": the item after the table is 4: " + body, Pattern.compile(">4\\.</span>(<span[^>]*>)*U4_D").matcher(body).find());
		String td = body.substring(body.indexOf("<td"), body.indexOf("</td>"));
		Matcher m = Pattern.compile("<(p|li)[ >]").matcher(td);
		int n = 0;
		while (m.find()) n++;
		assertEquals(writer + ": two lines in the cell: " + td, 2, n);
	}

	@Test
	public void theXslWriterCountsAJoinedItemEndingItsCell() throws Exception {
		aJoinedItemEndingItsCellIsCounted("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterCountsAJoinedItemEndingItsCell() throws Exception {
		aJoinedItemEndingItsCellIsCounted("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	/** With printHiddenText the marks are drawn, and nothing is joined. */
	private static void printedMarksJoinNothing(String writer, int flag) throws Exception {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, true);
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(para("", "<w:vanish/>", run("P_A"))));
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(para("", "", run("P_B"))));
		String body = html(pkg, flag);
		assertEquals(writer + ": " + body, 0, paragraphsBetween(body, "P_A", "P_B"));
	}

	@Test
	public void theXslWriterJoinsAtAHiddenMark() throws Exception {
		aHiddenMarkJoins("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterJoinsAtAHiddenMark() throws Exception {
		aHiddenMarkJoins("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterJoinsNothingWhenHiddenTextIsPrinted() throws Exception {
		printedMarksJoinNothing("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterJoinsNothingWhenHiddenTextIsPrinted() throws Exception {
		printedMarksJoinNothing("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterKeepsACellsLastParagraph() throws Exception {
		aCellsLastParagraphKeepsItsLine("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterKeepsACellsLastParagraph() throws Exception {
		aCellsLastParagraphKeepsItsLine("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterCountsAHiddenItem() throws Exception {
		aHiddenItemUsesUpItsNumber("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterCountsAHiddenItem() throws Exception {
		aHiddenItemUsesUpItsNumber("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}

	@Test
	public void theXslWriterHidesAsWordPrints() throws Exception {
		hiddenAsWordPrintsIt("XSL", body(Docx4J.FLAG_EXPORT_PREFER_XSL));
	}

	@Test
	public void theNonXslWriterHidesAsWordPrints() throws Exception {
		hiddenAsWordPrintsIt("NonXSL", body(Docx4J.FLAG_EXPORT_PREFER_NONXSL));
	}

	@Test
	public void theXslWriterPrintsHiddenTextWhenAsked() throws Exception {
		printed("XSL", Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void theNonXslWriterPrintsHiddenTextWhenAsked() throws Exception {
		printed("NonXSL", Docx4J.FLAG_EXPORT_PREFER_NONXSL);
	}
}
