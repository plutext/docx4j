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
package org.docx4j.fonts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Fonts;
import org.junit.Test;

/**
 * A font with no name, as macOS has for its own use: installed, it isn't registered; embedded in a document, it is
 * called what the font table calls it.  And an embedded font whose name there is shorter than a temporary file's
 * prefix may be.  The PDF side is docx4j-export-fo-tests' NamelessEmbeddedFontTest.
 */
public class NamelessFontTest {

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
		try (InputStream in = NamelessFontTest.class.getResourceAsStream("/fonts/Carlito/Carlito-Regular.ttf")) {
			assertNotNull("no Carlito on the classpath", in);
			return in.readAllBytes();
		}
	}

	@Test
	public void anInstalledOneIsNotRegistered() throws Exception {
		File f = File.createTempFile("nameless", ".ttf");
		f.deleteOnExit();
		Files.write(f.toPath(), nameless(carlito()));
		PhysicalFonts.addPhysicalFont(f.toURI());
		assertNull(PhysicalFonts.get(""));
		assertNull("a name which is only a suffix of ours", PhysicalFonts.get(PhysicalFont.NOBOLD_SUFFIX));
		assertFalse(PhysicalFonts.getPhysicalFonts().containsKey(""));
		for (PhysicalFont pf : PhysicalFonts.getPhysicalFonts().values()) {
			assertFalse(f.toURI().equals(pf.getEmbeddedURI()));
		}
	}

	private static PhysicalFont embedded(byte[] font, String name) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		FontEmbedder.embed(pkg, font, "Placeholder", FontEmbedder.Style.REGULAR);
		for (Fonts.Font f : pkg.getMainDocumentPart().getFontTablePart().getJaxbElement().getFont()) {
			if ("Placeholder".equals(f.getName())) f.setName(name);
		}
		// text in it, and the document saved and opened: a package's mapper reads its embedded fonts
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString("<w:p xmlns:w=\"" + FontsTestSupport.W + "\"><w:r><w:rPr>"
				+ "<w:rFonts w:ascii=\"" + name + "\" w:hAnsi=\"" + name + "\"/></w:rPr><w:t>x</w:t></w:r></w:p>"));
		ByteArrayOutputStream docx = new ByteArrayOutputStream();
		pkg.save(docx);
		pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx.toByteArray()));
		pkg.setFontMapper(new IdentityPlusMapper());
		return pkg.getFontMapper().get(name);
	}

	@Test
	public void anEmbeddedOneHasTheFontTablesName() throws Exception {
		PhysicalFont pf = embedded(nameless(carlito()), "My Font");
		assertNotNull(pf);
		assertEquals("My Font", pf.getName());
		assertEquals("My Font", pf.getEmbedFontInfo().getFontTriplets().get(0).getName());
		assertNull("not the machine's", PhysicalFonts.get("My Font"));
	}

	@Test
	public void anEmbeddedFontMayHaveAShortName() throws Exception {
		for (String name : new String[] { "X", "Xy" }) {
			PhysicalFont pf = embedded(carlito(), name);
			assertNotNull(name, pf);
			assertTrue(name, pf.getEmbeddedURI().toString().contains(name));
		}
		assertNull("nothing can ask for this one", embedded(nameless(carlito()), ""));
	}
}
