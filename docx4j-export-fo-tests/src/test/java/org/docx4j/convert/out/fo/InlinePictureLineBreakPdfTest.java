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
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.junit.Test;

/**
 * A line may break after an inline picture.  Bench convert_1000 b7f325bd51 (Word for Mac 16.115, and its re-run of
 * 2026-12-15): a heading opens with an inline picture as wide as the text column (468pt) and goes on "Step by step
 * instructions"; Word puts the picture on the first line and the words, whole, on the second.  FOP found no break
 * between the graphic and the word, so the first letter went onto the picture's line, past the right margin, and
 * the word was split.
 *
 * @since 17.3.9
 */
public class InlinePictureLineBreakPdfTest {

	private static byte[] png() throws Exception {
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1170, 200, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	/** A paragraph: a picture the width of the text column, then "Step by step instructions". */
	private static WordprocessingMLPackage document() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		int textWidth = pkg.getDocumentModel().getSections().get(0).getPageDimensions().getWritableWidthTwips();
		BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png());
		org.docx4j.dml.wordprocessingDrawing.Inline inline = part.createImageInline("p", "picture", 1, 2, textWidth, false);
		org.docx4j.wml.Drawing drawing = new org.docx4j.wml.Drawing();
		drawing.getAnchorOrInline().add(inline);
		org.docx4j.wml.R picture = new org.docx4j.wml.R();
		picture.getContent().add(drawing);
		org.docx4j.wml.P p = new org.docx4j.wml.P();
		p.getContent().add(picture);
		org.docx4j.wml.R text = new org.docx4j.wml.R();
		org.docx4j.wml.Text t = new org.docx4j.wml.Text();
		t.setValue("Step by step instructions");
		text.getContent().add(t);
		p.getContent().add(text);
		pkg.getMainDocumentPart().getContent().add(p);
		return pkg;
	}

	@Test
	public void theWordGoesWholeToTheNextLine() throws Exception {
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
			assertTrue(exporter + ": no text", glyphs.size() > 3);
			TextPosition s = glyphs.get(0), t = glyphs.get(1);
			assertEquals(exporter, "S", s.getUnicode());
			assertEquals(exporter + ": \"S\" and \"t\" on one line", t.getYDirAdj(), s.getYDirAdj(), 0.1);
			assertEquals(exporter + ": the word starts the line", 72.0, s.getXDirAdj(), 0.5);
		}
	}
}
