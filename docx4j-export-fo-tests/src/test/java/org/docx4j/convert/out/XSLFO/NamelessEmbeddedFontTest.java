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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.docx4j.Docx4J;
import org.docx4j.fonts.FontEmbedder;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Fonts;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.Text;
import org.junit.Test;

/**
 * A document's embedded font is drawn though the font file has no name of its own (the conversion failed with a
 * NullPointerException in FOP), or the font table names it in fewer than three characters (it was drawn in
 * Times-Roman).
 */
public class NamelessEmbeddedFontTest {

	/** This font with no family and no full name (name IDs 1, 4 and 16 taken out), as LucidaGrande.ttc's
	 *  .LucidaGrandeUI is; its PostScript name is kept. */
	static byte[] nameless(byte[] font) {
		byte[] out = font.clone();
		java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(out);
		for (int i = 0; i < b.getShort(4); i++) {
			int entry = 12 + 16 * i;
			if (b.getInt(entry) != 0x6e616d65) continue; // name
			int table = b.getInt(entry + 8);
			for (int r = 0; r < b.getShort(table + 2); r++) {
				int id = table + 6 + 12 * r + 6;
				short n = b.getShort(id);
				if (n == 1 || n == 4 || n == 16) b.putShort(id, (short) 300); // a font's own, which nothing reads
			}
		}
		return out;
	}

	private static byte[] carlito() throws Exception {
		try (InputStream in = NamelessEmbeddedFontTest.class.getResourceAsStream("/fonts/Carlito/Carlito-Regular.ttf")) {
			assertNotNull("no Carlito on the classpath", in);
			return in.readAllBytes();
		}
	}

	/** The font a paragraph in the embedded font is drawn in */
	private static String drawnIn(byte[] font, String name) throws Exception {
		ObjectFactory f = Context.getWmlObjectFactory();
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		RFonts rFonts = f.createRFonts();
		rFonts.setAscii(name);
		rFonts.setHAnsi(name);
		RPr rPr = f.createRPr();
		rPr.setRFonts(rFonts);
		Text text = f.createText();
		text.setValue("Hamburgefons");
		R r = f.createR();
		r.setRPr(rPr);
		r.getContent().add(text);
		P p = f.createP();
		p.getContent().add(r);
		pkg.getMainDocumentPart().addObject(p);
		FontEmbedder.embed(pkg, font, "Placeholder", FontEmbedder.Style.REGULAR);
		for (Fonts.Font entry : pkg.getMainDocumentPart().getFontTablePart().getJaxbElement().getFont()) {
			if ("Placeholder".equals(entry.getName())) entry.setName(name);
		}
		ByteArrayOutputStream docx = new ByteArrayOutputStream();
		pkg.save(docx);
		pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx.toByteArray()));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toPDF(pkg, out);
		StringBuilder names = new StringBuilder();
		try (PDDocument pdf = Loader.loadPDF(out.toByteArray())) {
			PDResources resources = pdf.getPage(0).getResources();
			for (COSName key : resources.getFontNames()) {
				names.append(resources.getFont(key).getName().replaceFirst("^[A-Z]{6}\\+", "")).append(' ');
			}
		}
		return names.toString().trim();
	}

	@Test
	public void aFontWithNoName() throws Exception {
		assertEquals("Carlito-Regular", drawnIn(nameless(carlito()), "My Font"));
	}

	@Test
	public void aFontWithAShortName() throws Exception {
		assertEquals("Carlito-Regular", drawnIn(carlito(), "Xy"));
		assertEquals("Carlito-Regular", drawnIn(nameless(carlito()), "X"));
	}
}
