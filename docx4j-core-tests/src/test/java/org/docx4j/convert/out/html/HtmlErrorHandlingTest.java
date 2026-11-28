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
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.convert.out.OutputIncompleteException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.junit.Test;

/**
 * CR-089 phase 3 (D1b): one control for PDF and HTML.  HTML's visitor writes a paragraph's element before its runs,
 * so a paragraph that fails part-way has written some of itself: best-effort takes that out too.  The paragraph is made
 * to fail by a font mapper that throws for one font once the conversion has started.
 */
public class HtmlErrorHandlingTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static final String BOOM = "Boom Font";

	private static final class FailingMapper extends org.docx4j.fonts.IdentityPlusMapper {
		boolean armed = false;
		FailingMapper() throws Exception {
			super();
		}
		@Override
		public org.docx4j.fonts.PhysicalFont get(String key) {
			if (armed && BOOM.equals(key)) throw new IllegalStateException("a font mapper that fails");
			return super.get(key);
		}
	}

	/** Its first run is converted, and written, before the second fails */
	private static final String FAILING_P = "<w:p><w:r><w:t xml:space=\"preserve\">PARTLY WRITTEN </w:t></w:r>"
			+ "<w:r><w:rPr><w:rFonts w:ascii=\"" + BOOM + "\" w:hAnsi=\"" + BOOM + "\"/></w:rPr><w:t>BOOM</w:t></w:r></w:p>";

	@Test
	public void bestEffortLeavesOutTheParagraphAndWhatItWrote() throws Exception {
		FailingMapper m = new FailingMapper();
		HTMLSettings s = settings(document(m, FAILING_P), null);
		m.armed = true;
		String html = html(s);
		assertTrue(html, html.contains("BEFORE the paragraph.") && html.contains("AFTER the paragraph."));
		assertFalse("what the paragraph wrote before it failed: " + html, html.contains("PARTLY WRITTEN"));
		assertFalse(html, html.contains("BOOM"));
		List<ConversionReport.Entry> out = s.getReport().getLeftOut();
		assertEquals(out.toString(), 1, out.size());
		assertEquals(ConversionReport.ELEMENT_FAILED, out.get(0).getCode());
		assertTrue(out.get(0).getDetail(), out.get(0).getDetail().startsWith("a paragraph (w:p) in /word/document.xml"));
	}

	@Test
	public void aParagraphInACellIsLeftOutNotItsTable() throws Exception {
		FailingMapper m = new FailingMapper();
		String tbl = "<w:tbl><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>"
				+ "<w:tr>" + tc(FAILING_P) + tc("<w:p><w:r><w:t>THE OTHER CELL</w:t></w:r></w:p>") + "</w:tr></w:tbl>";
		HTMLSettings s = settings(document(m, tbl), null);
		m.armed = true;
		String html = html(s);
		assertTrue(html, html.contains("THE OTHER CELL") && html.contains("AFTER the paragraph."));
		assertFalse(html, html.contains("PARTLY WRITTEN"));
		assertEquals("both cells", 2, html.split("<td", -1).length - 1);
		assertEquals(1, s.getReport().getLeftOut().size());
	}

	@Test
	public void strictWritesNoHtml() throws Exception {
		FailingMapper m = new FailingMapper();
		HTMLSettings s = settings(document(m, FAILING_P), ErrorHandling.STRICT);
		m.armed = true;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try {
			Docx4J.toHTML(s, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
			fail("strict, and a paragraph failed");
		} catch (Docx4JException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("render.element.failed: a paragraph (w:p)"));
			assertTrue(e.getCause() instanceof OutputIncompleteException);
			assertTrue(e.getCause().getCause() instanceof IllegalStateException);
		}
		assertEquals("none of it written", 0, out.size());
	}

	private static WordprocessingMLPackage document(FailingMapper m, String middle) throws Exception {
		WordprocessingMLPackage p = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = p.getMainDocumentPart();
		mdp.getContent().add(mdp.createParagraphOfText("BEFORE the paragraph."));
		mdp.getContent().add(XmlUtils.unmarshalString(middle.replaceFirst("<(w:[a-zA-Z]+)", "<$1 " + NS)));
		mdp.getContent().add(mdp.createParagraphOfText("AFTER the paragraph."));
		p.setFontMapper(m);
		return p;
	}

	private static String tc(String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	private static HTMLSettings settings(WordprocessingMLPackage p, ErrorHandling handling) throws Exception {
		HTMLSettings s = Docx4J.createHTMLSettings();
		s.setOpcPackage(p);
		s.setImageDirPath("");
		if (handling != null) s.setErrorHandling(handling);
		return s;
	}

	private static String html(HTMLSettings s) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(s, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}
}
