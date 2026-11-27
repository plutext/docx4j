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

	private static void hiddenAsWordPrintsIt(String writer, String body) {
		for (String hidden : new String[] { "T_MARK_HIDDEN", "T_MARK_SHOWN", "T_STYLE_HIDDEN", "T_STYLE_PART" }) {
			assertFalse(writer + ": " + hidden + " written: " + body, body.contains(hidden));
		}
		assertTrue(writer + ": a run which says it is not hidden: " + body, body.contains("T_STYLE_SHOWN"));
		assertEquals(writer + ": runs and mark hidden: " + body, 0, paragraphsBetween(body, "T_FIRST", "T_SECOND"));
		assertEquals(writer + ": runs hidden, mark not: " + body, 1, paragraphsBetween(body, "T_SECOND", "T_THIRD"));
		assertEquals(writer + ": hidden by the paragraph style: " + body, 0, paragraphsBetween(body, "T_THIRD", "T_FOURTH"));
		assertEquals(writer + ": a shown run in the hidden style: " + body, 1, paragraphsBetween(body, "T_FOURTH", "T_LAST"));
	}

	private static void printed(String writer, int flag) throws Exception {
		Docx4jProperties.setProperty(HiddenText.PROPERTY_NAME, true);
		String body = body(flag);
		for (String token : new String[] { "T_MARK_HIDDEN", "T_MARK_SHOWN", "T_STYLE_HIDDEN", "T_STYLE_PART", "T_STYLE_SHOWN" }) {
			assertTrue(writer + ": " + token + " with printHiddenText: " + body, body.contains(token));
		}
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
