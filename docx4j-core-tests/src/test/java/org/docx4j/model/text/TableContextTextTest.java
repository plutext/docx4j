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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * The text model reads a table cell's run properties in the cell's table context (17.3.8; Jason, 2026-12-01: "pass the
 * cell context"): the table style's own run properties and its conditional formats, toggles combined with the paragraph
 * style's (ECMA-376-1 17.7.3), as {@code PropertyResolver} resolves them for the PDF and HTML output.  Before, the
 * text model passed no table context, so a table style's run properties played no part in what it printed.
 */
public class TableContextTextTest {

	private static final String STYLES_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml";
	private static final String STYLES_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles";

	private static WordprocessingMLPackage doc(String styles, String tblStyle, String rows) throws Exception {
		return MiniDocx.body("<w:p><w:r><w:t>BEFORE</w:t></w:r></w:p>"
				+ "<w:tbl><w:tblPr><w:tblStyle w:val=\"" + tblStyle + "\"/><w:tblW w:w=\"0\" w:type=\"auto\"/>"
				+ "<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"1\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3000\"/></w:tblGrid>" + rows + "</w:tbl>"
				+ "<w:p><w:r><w:t>AFTER</w:t></w:r></w:p>")
				.part("styles.xml", STYLES_TYPE, STYLES_REL, "rIdStyles",
						"<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:styles " + MiniDocx.NS + ">"
								+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
								+ styles + "</w:styles>")
				.load();
	}

	private static String row(String text) {
		return "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>" + text + "</w:t></w:r></w:p></w:tc></w:tr>";
	}

	private static String text(WordprocessingMLPackage pkg) {
		return PlainText.of(Texts.of(pkg, new TextOptions()));
	}

	/** A table style's header row format hides its text (w:vanish): the header row's text is not printed. */
	@Test
	public void aHeaderRowHiddenByTheTableStyle() throws Exception {
		WordprocessingMLPackage pkg = doc("<w:style w:type=\"table\" w:styleId=\"HideHead\"><w:name w:val=\"HideHead\"/>"
				+ "<w:tblStylePr w:type=\"firstRow\"><w:rPr><w:vanish/></w:rPr></w:tblStylePr></w:style>",
				"HideHead", row("HEADTEXT") + row("BODYTEXT"));
		String text = text(pkg);
		assertTrue(text, text.contains("BODYTEXT"));
		assertFalse(text, text.contains("HEADTEXT"));
		assertTrue(text, text.contains("BEFORE") && text.contains("AFTER"));
	}

	/** A table style's caps: the cell's text printed in capitals, as Word shows it (WD REQ-607). */
	@Test
	public void capsFromTheTableStyle() throws Exception {
		WordprocessingMLPackage pkg = doc("<w:style w:type=\"table\" w:styleId=\"Caps\"><w:name w:val=\"Caps\"/>"
				+ "<w:rPr><w:caps/></w:rPr></w:style>",
				"Caps", row("lower"));
		String text = text(pkg);
		assertTrue(text, text.contains("LOWER"));
		assertFalse(text, text.contains("lower"));
	}

	/** w:vanish is a toggle: the table style's and the paragraph style's cancel, and the text shows. */
	@Test
	public void theTableStylesToggleCancelsTheParagraphStyles() throws Exception {
		WordprocessingMLPackage pkg = doc("<w:style w:type=\"table\" w:styleId=\"Hid\"><w:name w:val=\"Hid\"/>"
				+ "<w:rPr><w:vanish/></w:rPr></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"HidP\"><w:name w:val=\"HidP\"/><w:rPr><w:vanish/></w:rPr></w:style>",
				"Hid", "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>"
						+ "<w:p><w:pPr><w:pStyle w:val=\"HidP\"/></w:pPr><w:r><w:t>BOTHSTYLES</w:t></w:r></w:p>"
						+ "<w:p><w:r><w:t>TABLEONLY</w:t></w:r></w:p></w:tc></w:tr>");
		String text = text(pkg);
		assertTrue(text, text.contains("BOTHSTYLES"));
		assertFalse(text, text.contains("TABLEONLY"));
	}

	/** A text box in a cell is a story of its own: the table style doesn't reach its text (its anchoring run is
	 *  made visible directly, since a hidden anchor hides the box). */
	@Test
	public void aTextBoxInACellIsOutsideTheTable() throws Exception {
		WordprocessingMLPackage pkg = doc("<w:style w:type=\"table\" w:styleId=\"Hid\"><w:name w:val=\"Hid\"/>"
				+ "<w:rPr><w:vanish/></w:rPr></w:style>",
				"Hid", "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>INCELL</w:t></w:r>"
						+ "<w:r><w:rPr><w:vanish w:val=\"0\"/></w:rPr><w:pict><v:shape style=\"width:100pt;height:50pt\"><v:textbox><w:txbxContent>"
						+ "<w:p><w:r><w:t>INBOX</w:t></w:r></w:p></w:txbxContent></v:textbox></v:shape></w:pict></w:r></w:p></w:tc></w:tr>");
		String text = text(pkg);
		assertFalse(text, text.contains("INCELL"));
		assertTrue(text, text.contains("INBOX"));
	}
}
