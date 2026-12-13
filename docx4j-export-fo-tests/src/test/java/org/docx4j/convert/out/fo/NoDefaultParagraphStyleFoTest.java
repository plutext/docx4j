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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * A package with no default paragraph style keeps its text (CR-085): a styles part with no {@code w:docDefaults}
 * whose Normal style is not marked {@code w:default="1"}, as one producer of the bench's documents writes it, and a
 * table whose cells' paragraphs name no style.  With Word's paragraph defaults standing in for the absent
 * {@code w:pPrDefault}, such a cell paragraph has a "paragraph style" to give way in a table, the document defaults
 * themselves, and no style id to look up: every one of them came out as an empty block, and the PDF lost four fifths
 * of its words.  The same body is rendered with no styles part at all, and with a default Normal, for comparison.
 */
public class NoDefaultParagraphStyleFoTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };

	private static final String[] TEXTS = { "Before the table", "Row heading one", "Plain cell one", "Styled cell two",
			"Marked in a plain cell", "Listed in a cell", "After the table" };

	private static final String BODY =
			"<w:p><w:r><w:t>Before the table</w:t></w:r></w:p>"
			+ "<w:tbl><w:tblPr><w:tblStyle w:val=\"Grid\"/><w:tblW w:w=\"9026\" w:type=\"dxa\"/></w:tblPr>"
			+ "<w:tblGrid><w:gridCol w:w=\"4513\"/><w:gridCol w:w=\"4513\"/></w:tblGrid>"
			+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>"
			+ "<w:p><w:r><w:rPr><w:rStyle w:val=\"row-heading\"/></w:rPr><w:t>Row heading one</w:t></w:r></w:p></w:tc>"
			+ "<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>"
			+ "<w:p><w:r><w:t>Plain cell one</w:t></w:r></w:p></w:tc></w:tr>"
			+ "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>"
			+ "<w:p><w:pPr><w:pStyle w:val=\"Normal\"/></w:pPr><w:r><w:t>Styled cell two</w:t></w:r></w:p></w:tc>"
			+ "<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>"
			+ "<w:p><w:pPr><w:jc w:val=\"right\"/></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t>Marked in a plain cell</w:t></w:r></w:p>"
			+ "<w:p><w:pPr><w:ind w:left=\"360\"/></w:pPr><w:r><w:t>Listed in a cell</w:t></w:r></w:p></w:tc></w:tr>"
			+ "</w:tbl>"
			+ "<w:p><w:r><w:t>After the table</w:t></w:r></w:p>";

	private static final String CHARACTER_AND_TABLE_STYLES =
			"<w:style w:type=\"character\" w:styleId=\"row-heading\"><w:name w:val=\"row-heading\"/><w:rPr><w:b/></w:rPr></w:style>"
			+ "<w:style w:type=\"table\" w:styleId=\"Grid\"><w:name w:val=\"Grid\"/><w:pPr><w:spacing w:after=\"0\"/></w:pPr>"
			+ "<w:rPr><w:color w:val=\"333333\"/></w:rPr><w:tblPr><w:tblBorders>"
			+ "<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "</w:tblBorders></w:tblPr></w:style>";

	/** The bench documents' form: no w:docDefaults, and a Normal which is not the default */
	static final String STYLES_NORMAL_NOT_DEFAULT = "<w:styles " + W + ">"
			+ "<w:style w:type=\"paragraph\" w:styleId=\"Normal\" w:customStyle=\"false\"><w:name w:val=\"Normal\"/>"
			+ "<w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\"/><w:sz w:val=\"22\"/></w:rPr></w:style>"
			+ CHARACTER_AND_TABLE_STYLES + "</w:styles>";

	/** .. with w:docDefaults present but empty */
	static final String STYLES_NORMAL_NOT_DEFAULT_EMPTY_DEFAULTS = STYLES_NORMAL_NOT_DEFAULT.replace("<w:style w:type=\"paragraph\"",
			"<w:docDefaults><w:rPrDefault/><w:pPrDefault/></w:docDefaults><w:style w:type=\"paragraph\"");

	/** .. with a size stated: the same loss, before CR-085 */
	static final String STYLES_NORMAL_NOT_DEFAULT_SIZE_STATED = STYLES_NORMAL_NOT_DEFAULT.replace("<w:style w:type=\"paragraph\"",
			"<w:docDefaults><w:rPrDefault><w:rPr><w:sz w:val=\"22\"/></w:rPr></w:rPrDefault><w:pPrDefault/></w:docDefaults><w:style w:type=\"paragraph\"");

	/** .. and with no paragraph style at all */
	static final String STYLES_NO_PARAGRAPH_STYLE = "<w:styles " + W + ">" + CHARACTER_AND_TABLE_STYLES + "</w:styles>";

	/** The control: Normal is the default */
	static final String STYLES_NORMAL_DEFAULT = STYLES_NORMAL_NOT_DEFAULT.replace("w:customStyle=\"false\"", "w:default=\"1\"");

	/**
	 * @param styles the styles part's XML; null for a package with no styles part
	 */
	static WordprocessingMLPackage pkg(String styles) throws Exception {
		return pkg(styles, 12);
	}

	/** The modes each form is rendered at: 12, where the size exception applies, and 15, where it doesn't */
	private static final int[] MODES = { 12, 15 };

	static WordprocessingMLPackage pkg(String styles, int mode) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + BODY + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr></w:body></w:document>"));
		// compatibility mode 12: under [MS-DOCX]'s size exception a paragraph's style gives way to its table's, and
		// the resolver asks what the paragraph's style resolves to; the bench documents state their mode outside
		// w:compat, where it isn't read, so they are mode 12 too
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setJaxbElement((org.docx4j.wml.CTSettings) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<w:settings " + W + "><w:compat><w:compatSetting w:name=\"compatibilityMode\""
				+ " w:uri=\"http://schemas.microsoft.com/office/word\" w:val=\"" + mode + "\"/></w:compat></w:settings>")));
		StyleDefinitionsPart part = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		if (styles == null) {
			pkg.getMainDocumentPart().getRelationshipsPart().removePart(part.getPartName());
		} else {
			part.setJaxbElement((Styles) XmlUtils.unmarshalString(styles));
		}
		// through a save and a load, so that the package is as a loaded one is
		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		pkg.save(saved);
		WordprocessingMLPackage loaded = WordprocessingMLPackage.load(new ByteArrayInputStream(saved.toByteArray()));
		assertEquals(styles == null, loaded.getMainDocumentPart().getStyleDefinitionsPart() == null);
		return loaded;
	}

	private static final String[] NAMES = { "Normal not the default, no docDefaults", "Normal not the default, empty docDefaults",
			"Normal not the default, docDefaults stating a size", "no paragraph style", "Normal the default", "no styles part" };
	private static final String[] FORMS = { STYLES_NORMAL_NOT_DEFAULT, STYLES_NORMAL_NOT_DEFAULT_EMPTY_DEFAULTS,
			STYLES_NORMAL_NOT_DEFAULT_SIZE_STATED, STYLES_NO_PARAGRAPH_STYLE, STYLES_NORMAL_DEFAULT, null };

	private static String fo(WordprocessingMLPackage pkg, int flags) throws Exception {
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return out.toString("UTF-8");
	}

	@Test
	public void everyParagraphsTextReachesTheFo() throws Exception {
		for (int i = 0; i < FORMS.length; i++) {
			for (int flags : ROUTES) {
				for (int mode : MODES) {
					String fo = fo(pkg(FORMS[i], mode), flags);
					for (String text : TEXTS) {
						assertTrue(NAMES[i] + ", mode " + mode + ", route " + flags + ": \"" + text + "\" lost from the FO", fo.contains(text));
					}
				}
			}
		}
	}

	@Test
	public void everyParagraphsTextReachesThePdf() throws Exception {
		for (int i = 0; i < FORMS.length; i++) {
			WordprocessingMLPackage pkg = pkg(FORMS[i]);
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toPDF(pkg, out);
			String text;
			try (PDDocument doc = Loader.loadPDF(out.toByteArray())) {
				text = new PDFTextStripper().getText(doc);
			}
			for (String t : TEXTS) {
				assertTrue(NAMES[i] + ": \"" + t + "\" lost from the PDF: " + text, text.contains(t));
			}
			if (FORMS[i] == null) assertNull(pkg.getMainDocumentPart().getStyleDefinitionsPart());
		}
	}

	@Test
	public void everyParagraphsTextReachesTheHtml() throws Exception {
		for (int i = 0; i < FORMS.length; i++) {
			for (int flags : ROUTES) {
				HTMLSettings settings = Docx4J.createHTMLSettings();
				settings.setOpcPackage(pkg(FORMS[i]));
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toHTML(settings, out, flags);
				String html = out.toString("UTF-8");
				for (String text : TEXTS) {
					assertTrue(NAMES[i] + ", route " + flags + ": \"" + text + "\" lost from the HTML", html.contains(text));
				}
			}
		}
	}
}
