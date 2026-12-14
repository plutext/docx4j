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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Complex-script text is drawn at {@code w:szCs}, with {@code w:bCs} and {@code w:iCs}: a run with {@code w:rtl}
 * or {@code w:cs} on, and the paragraph mark of a right-to-left paragraph, which sizes an empty paragraph's line.
 *
 * <p>Until 17.3.9 {@code w:szCs}, {@code w:bCs} and {@code w:iCs} were not read, and all text took {@code w:sz},
 * {@code w:b} and {@code w:i}.  Measured on Word for Mac's PDF of a bench document (convert_1000 b8eddffd09),
 * whose markup the fixture repeats in a document of its own: a centred title, a {@code w:rtl} run with no
 * {@code w:sz} and {@code w:szCs w:val="48"}, is 24pt in Word and was the document default's 10pt here; and an
 * empty {@code w:bidi} paragraph whose mark says Arial, {@code w:sz} 20 and {@code w:szCs} 32 is a line of
 * 18.4pt in Word, Arial 16pt's, where it was Arial 10pt's 11.5pt, which put every line under it on the page
 * 6.9pt too high.</p>
 *
 * @since 17.3.9
 */
public class ComplexScriptSizeTest extends AbstractXSLFOTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	/** Word: the rtl title's size, w:szCs 48 and no w:sz. */
	private static final double WORD_RTL_TITLE_PT = 24;
	/** Word: the line of the empty bidi paragraph whose mark is Arial, w:sz 20, w:szCs 32. */
	private static final double WORD_EMPTY_BIDI_LINE_PT = 18.4;
	/** Arial 24pt at single spacing: Word's line, 1.149 em */
	private static final double WORD_RTL_TITLE_LINE_PT = 27.6;
	/** Word: the line of an empty paragraph in Arial 10pt, which is what docx4j gave the one above. */
	private static final double WORD_ARIAL_10_LINE_PT = 11.5;

	private static final String ARIAL = "<w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/>";

	/** single line spacing, as the bench document's paragraphs have */
	private static final String SINGLE = "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/>";

	private static final String BODY =
			"<w:document " + W + "><w:body>"
			// the title: rtl, no w:sz, w:szCs 48
			+ "<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr><w:r><w:rPr>" + ARIAL
			+ "<w:b/><w:bCs/><w:szCs w:val=\"48\"/><w:rtl/></w:rPr><w:t>الأثمان</w:t></w:r></w:p>"
			// Latin text with the same sizes stated: w:sz
			+ "<w:p><w:r><w:rPr>" + ARIAL + "<w:sz w:val=\"20\"/><w:szCs w:val=\"48\"/></w:rPr><w:t>latin</w:t></w:r></w:p>"
			// w:cs on Latin text: the complex-script set, upright and regular
			+ "<w:p><w:r><w:rPr>" + ARIAL
			+ "<w:b/><w:bCs w:val=\"0\"/><w:i/><w:iCs w:val=\"0\"/><w:sz w:val=\"20\"/><w:szCs w:val=\"36\"/><w:cs/></w:rPr><w:t>csrun</w:t></w:r></w:p>"
			// the empty right-to-left paragraph, its mark without w:rtl
			+ "<w:p><w:pPr><w:bidi/>" + SINGLE + "<w:rPr>" + ARIAL + "<w:sz w:val=\"20\"/><w:szCs w:val=\"32\"/></w:rPr></w:pPr></w:p>"
			+ "<w:p><w:r><w:t>between</w:t></w:r></w:p>"
			// and a left-to-right one with the same mark
			+ "<w:p><w:pPr>" + SINGLE + "<w:rPr>" + ARIAL + "<w:sz w:val=\"20\"/><w:szCs w:val=\"32\"/></w:rPr></w:pPr></w:p>"
			+ "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/>"
			+ "</w:sectPr></w:body></w:document>";

	private org.w3c.dom.Document fo(int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document)XmlUtils.unmarshalString(BODY));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setOpcPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return w3cDomDocumentFromByteArray(baos.toByteArray());
	}

	/** the innermost fo:inline holding this text */
	private static Element inline(org.w3c.dom.Document doc, String text) {
		NodeList inlines = doc.getElementsByTagNameNS(FO, "inline");
		Element found = null;
		for (int i = 0; i < inlines.getLength(); i++) {
			Element in = (Element) inlines.item(i);
			if (text.equals(in.getTextContent())) found = in;
		}
		assertNotNull("no inline for " + text, found);
		return found;
	}

	/** an attribute as the text inherits it: the nearest ancestor-or-self that states it */
	private static String inherited(Element el, String name) {
		for (Node n = el; n instanceof Element; n = n.getParentNode()) {
			if (((Element) n).hasAttribute(name)) return ((Element) n).getAttribute(name);
		}
		return "";
	}

	private static double pt(String v) {
		return Double.parseDouble(v.substring(0, v.length() - 2));
	}

	/** the n'th fo:block in the flow whose text is only whitespace */
	private static Element emptyBlock(org.w3c.dom.Document doc, int n) {
		NodeList blocks = doc.getElementsByTagNameNS(FO, "block");
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			if (b.getElementsByTagNameNS(FO, "block").getLength() > 0) continue;
			String t = b.getTextContent();
			if (t != null && t.length() > 0 && t.trim().isEmpty() && n-- == 0) return b;
		}
		throw new AssertionError("no empty paragraph block");
	}

	private void check(int flags) throws Exception {
		org.w3c.dom.Document doc = fo(flags);

		Element title = inline(doc, "الأثمان");
		assertEquals("the rtl title is drawn at w:szCs", WORD_RTL_TITLE_PT, pt(inherited(title, "font-size")), 0.001);
		assertEquals("bold", inherited(title, "font-weight"));
		/* and its line is sized for the 24pt it is drawn at (RunFontSelector's line spec takes the complex-script set
		 * too): Arial 24pt single, Word's 1.149 em, 27.6pt; it took w:sz, and a 24pt title stood in a 10pt line box */
		Element titleBlock = (Element) title.getParentNode();
		while (!"block".equals(titleBlock.getLocalName())) titleBlock = (Element) titleBlock.getParentNode();
		assertEquals("the title's line, for its 24pt: " + XmlUtils.w3CDomNodeToString(titleBlock),
				WORD_RTL_TITLE_LINE_PT, pt(titleBlock.getAttributeNS("http://docx4j.org/fop/word-layout", "line-box")), 0.1);

		Element latin = inline(doc, "latin");
		assertEquals("Latin text keeps w:sz", 10, pt(inherited(latin, "font-size")), 0.001);

		Element cs = inline(doc, "csrun");
		assertEquals("a w:cs run is drawn at w:szCs", 18, pt(inherited(cs, "font-size")), 0.001);
		assertEquals("w:bCs, not w:b", "normal", inherited(cs, "font-weight"));
		assertEquals("w:iCs, not w:i", "normal", inherited(cs, "font-style"));

		Element bidi = emptyBlock(doc, 0);
		assertEquals("an empty right-to-left paragraph is sized by its mark's w:szCs: "
				+ XmlUtils.w3CDomNodeToString(bidi), 16, pt(bidi.getAttribute("font-size")), 0.001);
		assertEquals(WORD_EMPTY_BIDI_LINE_PT, pt(bidi.getAttribute("line-height")), 0.05);

		Element ltr = emptyBlock(doc, 1);
		assertEquals("an empty left-to-right paragraph by its mark's w:sz: "
				+ XmlUtils.w3CDomNodeToString(ltr), 10, pt(ltr.getAttribute("font-size")), 0.001);
		assertEquals(WORD_ARIAL_10_LINE_PT, pt(ltr.getAttribute("line-height")), 0.05);
	}

	@Test
	public void complexScriptSizesVisitor() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		check(Docx4J.FLAG_NONE);
	}

	@Test
	public void complexScriptSizesXslt() throws Exception {
		org.docx4j.convert.out.fo.WordLayoutOn.assume(); // CR-071 D7: Word layout is the renderer's
		check(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}
}
