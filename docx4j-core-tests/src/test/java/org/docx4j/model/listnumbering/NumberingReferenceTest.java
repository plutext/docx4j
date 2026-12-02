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
package org.docx4j.model.listnumbering;

import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ErrorHandling;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Numbering;
import org.docx4j.wml.Styles;
import org.junit.Test;

/**
 * Numbering that names what isn't there: the paragraph is converted (strict error handling, so that a paragraph
 * left out fails the test), its numbering as far as it is defined.
 */
public class NumberingReferenceTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	private static String lvl0() {
		return "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/>"
				+ "<w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr></w:lvl>";
	}

	private static String para(String text, int numId) {
		return "<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"" + numId + "\"/></w:numPr></w:pPr>"
				+ "<w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static WordprocessingMLPackage pkg(String extraStyles, String numbering, String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		Styles styles = pkg.getMainDocumentPart().getStyleDefinitionsPart(true).getJaxbElement();
		if (extraStyles != null) {
			Styles extra = (Styles) XmlUtils.unmarshalString("<w:styles " + W + ">" + extraStyles + "</w:styles>");
			styles.getStyle().addAll(extra.getStyle());
		}
		NumberingDefinitionsPart ndp = new NumberingDefinitionsPart();
		ndp.setJaxbElement((Numbering) XmlUtils.unmarshalString("<w:numbering " + W + ">" + numbering + "</w:numbering>"));
		pkg.getMainDocumentPart().addTargetPart(ndp);
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "<w:p><w:r><w:t>AFTER</w:t></w:r></w:p></w:body></w:document>"));
		return pkg;
	}

	private static String html(WordprocessingMLPackage pkg) throws Exception {
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		settings.setErrorHandling(ErrorHandling.STRICT);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, out, Docx4J.FLAG_EXPORT_PREFER_NONXSL);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	/** w:numStyleLink names a numbering style whose w:numId has no w:num: the list has no levels; the text stays. */
	@Test
	public void aNumberingStyleNamingNoNum() throws Exception {
		String style = "<w:style w:type=\"numbering\" w:styleId=\"LS\"><w:name w:val=\"LS\"/>"
				+ "<w:pPr><w:numPr><w:numId w:val=\"99\"/></w:numPr></w:pPr></w:style>";
		String numbering = "<w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"multilevel\"/>"
				+ "<w:numStyleLink w:val=\"LS\"/></w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num>";
		String html = html(pkg(style, numbering, para("DANGLING", 1)));
		assertTrue(html, html.contains("DANGLING") && html.contains("AFTER"));
	}

	/**
	 * A list whose w:abstractNum is a w:numStyleLink to a numbering style: numbered from the linked levels, and the
	 * w:abstractNum left as it is, by the reading and by a save after it.
	 */
	@Test
	public void readingALinkedListLeavesItsAbstractNumAsItIs() throws Exception {
		String style = "<w:style w:type=\"numbering\" w:styleId=\"LS\"><w:name w:val=\"LS\"/>"
				+ "<w:pPr><w:numPr><w:numId w:val=\"2\"/></w:numPr></w:pPr></w:style>";
		String numbering = "<w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"multilevel\"/>"
				+ "<w:numStyleLink w:val=\"LS\"/></w:abstractNum>"
				+ "<w:abstractNum w:abstractNumId=\"2\"><w:multiLevelType w:val=\"multilevel\"/>"
				+ "<w:styleLink w:val=\"LS\"/>" + lvl0() + "</w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/></w:num>"
				+ "<w:num w:numId=\"2\"><w:abstractNumId w:val=\"2\"/></w:num>";
		WordprocessingMLPackage pkg = pkg(style, numbering, para("LINKED", 1));
		String html = html(pkg);
		assertTrue(html, html.contains("LINKED") && html.contains("1."));

		NumberingDefinitionsPart ndp = pkg.getMainDocumentPart().getNumberingDefinitionsPart();
		ndp.getInstanceListDefinitions();
		org.junit.Assert.assertEquals(0, ndp.getJaxbElement().getAbstractNum().get(0).getLvl().size());

		ByteArrayOutputStream saved = new ByteArrayOutputStream();
		pkg.save(saved);
		WordprocessingMLPackage again = WordprocessingMLPackage.load(new java.io.ByteArrayInputStream(saved.toByteArray()));
		org.junit.Assert.assertEquals(0, again.getMainDocumentPart().getNumberingDefinitionsPart().getJaxbElement()
				.getAbstractNum().get(0).getLvl().size());
	}

	/** w:startOverride for a level the w:abstractNum doesn't define: ignored; the other lists as they are. */
	@Test
	public void aStartOverrideForALevelTheListLacks() throws Exception {
		String numbering = "<w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"multilevel\"/>" + lvl0()
				+ "</w:abstractNum>"
				+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"1\"/>"
				+ "<w:lvlOverride w:ilvl=\"0\"><w:startOverride w:val=\"5\"/></w:lvlOverride>"
				+ "<w:lvlOverride w:ilvl=\"7\"><w:startOverride w:val=\"3\"/></w:lvlOverride></w:num>"
				+ "<w:num w:numId=\"2\"><w:abstractNumId w:val=\"1\"/></w:num>";
		String html = html(pkg(null, numbering, para("FIRST", 1) + para("SECOND", 2)));
		assertTrue(html, html.contains("FIRST") && html.contains("SECOND") && html.contains("AFTER"));
		// list 1's own start override still applies
		assertTrue(html, html.contains("5."));
	}
}
