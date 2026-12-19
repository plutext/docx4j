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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * A line may break after the whitespace a paragraph begins with.  Bench ndb ee7b597379..e91ecb9efa (Word for Mac,
 * markup inline): a 76.75pt cell holds an inserted Calibri 12 space and a deleted Arial 12 word 76.69pt wide; Word
 * leaves the space on the first line and sets the word on the second, from the cell's edge, so the row is three lines
 * high.  docx4j writes the leading space as a leader, which is no break opportunity, so the word stayed on the first
 * line, past the cell's edge, the row was a line short, and the page below it 13pt high.
 *
 * @since 17.3.10
 */
public class LeadingSpaceLineBreakPdfTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String ARIAL = "<w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/><w:sz w:val=\"24\"/></w:rPr>";
	private static final String CALIBRI = "<w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/><w:sz w:val=\"24\"/></w:rPr>";

	private static String paragraph(int rightIndent, String runs) {
		return "<w:p " + W + "><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/><w:ind w:right=\"" + rightIndent
				+ "\"/></w:pPr>" + runs + "</w:p>";
	}

	private static String revision(String name, String content) {
		return "<w:" + name + " w:id=\"1\" w:author=\"a\" w:date=\"2026-01-01T00:00:00Z\">" + content + "</w:" + name + ">";
	}

	/**
	 * Three paragraphs of a 76.75pt measure, each beginning with three spaces: a word which fits the measure (72pt
	 * in Arial 12) but not beside the spaces, in the spaces' run ("X"); the same with the spaces inserted in
	 * another font and the word deleted, as measured ("Q"); and a word which fits beside the spaces ("Z").
	 */
	private static WordprocessingMLPackage document() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		int textWidth = pkg.getDocumentModel().getSections().get(0).getPageDimensions().getWritableWidthTwips();
		int right = textWidth - 1535;
		List<Object> body = pkg.getMainDocumentPart().getContent();
		body.add(XmlUtils.unmarshalString(paragraph(right,
				"<w:r>" + ARIAL + "<w:t xml:space=\"preserve\">   Xylographical bold</w:t></w:r>")));
		body.add(XmlUtils.unmarshalString(paragraph(right,
				revision("ins", "<w:r>" + CALIBRI + "<w:t xml:space=\"preserve\">   </w:t></w:r>")
				+ revision("del", "<w:r>" + ARIAL + "<w:delText>Quadruplicate bold</w:delText></w:r>"))));
		body.add(XmlUtils.unmarshalString(paragraph(right,
				"<w:r>" + ARIAL + "<w:t xml:space=\"preserve\">   Zinc bold</w:t></w:r>")));
		return pkg;
	}

	private static TextPosition first(List<TextPosition> glyphs, String c) {
		for (TextPosition g : glyphs) {
			if (c.equals(g.getUnicode())) return g;
		}
		return null;
	}

	@Test
	public void theWordGoesToTheNextLineFromTheIndent() throws Exception {
		WordLayoutOn.assume(); // the leader is Word layout's
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String exporter = flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
			FOSettings settings = Docx4J.createFOSettings();
			settings.setOpcPackage(document());
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Docx4J.toFO(settings, out, flags);

			final List<TextPosition> glyphs = new ArrayList<TextPosition>();
			try (PDDocument doc = Loader.loadPDF(out.toByteArray())) {
				PDFTextStripper stripper = new PDFTextStripper() {
					@Override
					protected void writeString(String text, List<TextPosition> positions) throws IOException {
						glyphs.addAll(positions);
					}
				};
				stripper.getText(doc);
			}
			TextPosition x = first(glyphs, "X"), q = first(glyphs, "Q"), z = first(glyphs, "Z");
			assertNotNull(exporter + ": no X", x);
			assertNotNull(exporter + ": no Q", q);
			assertNotNull(exporter + ": no Z", z);
			// the word which does not fit beside the spaces starts a line, at the margin
			assertEquals(exporter + ": the word starts a line", 72.0, x.getXDirAdj(), 0.5);
			assertEquals(exporter + ": the deleted word starts a line", 72.0, q.getXDirAdj(), 0.5);
			// and the spaces keep the line before it: from X to Q are "bold" and the second paragraph's spaces, two
			// lines, one more than from Q to Z, which is "bold" alone
			double xToQ = q.getYDirAdj() - x.getYDirAdj(), qToZ = z.getYDirAdj() - q.getYDirAdj();
			assertTrue(exporter + ": the spaces have the first line to themselves: " + xToQ + " against " + qToZ,
					xToQ > qToZ + 8);
			// the word which fits stays beside its spaces
			assertTrue(exporter + ": the word which fits follows the spaces: " + z.getXDirAdj(), z.getXDirAdj() > 78.0);
		}
	}
}
