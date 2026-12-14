/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  docx4j is licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.fonts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeSet;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.After;
import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * A font whose only character map is a Unicode-platform cmap subtable (macOS's Helvetica, Times,
 * Courier, Geneva ...) is registered by docx4j only where the FO renderer on the classpath can
 * load it: Apache FOP 2.11 cannot ("Unsupported TrueType font: No Unicode or Symbol cmap table"),
 * and a conversion which handed it one failed with "Exception exporting package".
 *
 * <p>The first test holds whichever renderer is here; the second needs macOS's own faces and
 * says so loudly where it is skipped.</p>
 */
public class UnicodePlatformCmapRendererTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@After
	public void unset() {
		Docx4jProperties.getProperties().remove(PhysicalFonts.UNICODE_PLATFORM_CMAP);
		PhysicalFonts.rendererReadsUnicodePlatformCmap = null;
		PhysicalFonts.rendererRefusals = 0;
	}

	/** One of the classpath's TrueType faces with its Microsoft-platform cmap records relabelled as
	 *  Unicode-platform ones, (3,1) -> (0,3) and (3,10) -> (0,4): what macOS's Helvetica looks like. */
	private File unicodePlatformOnlyFont() throws Exception {
		new IdentityPlusMapper(); // discovery
		PhysicalFont source = null;
		for (String name : new String[] { "Arimo", "Arimo Regular", "Liberation Sans", "Carlito", "Carlito Regular" }) {
			PhysicalFont pf = PhysicalFonts.get(name);
			if (pf != null && pf.getEmbeddedURI().toString().toLowerCase().endsWith(".ttf")) { source = pf; break; }
		}
		Assume.assumeTrue("none of docx4j's font jars is on the classpath", source != null);
		byte[] font;
		try (InputStream is = source.getEmbeddedURI().toURL().openStream()) {
			font = is.readAllBytes();
		}
		ByteBuffer b = ByteBuffer.wrap(font);
		int cmap = -1;
		int tables = b.getShort(4) & 0xffff;
		for (int i = 0; i < tables; i++) {
			byte[] tag = new byte[4];
			for (int k = 0; k < 4; k++) tag[k] = b.get(12 + 16 * i + k);
			if ("cmap".equals(new String(tag, StandardCharsets.US_ASCII))) cmap = b.getInt(12 + 16 * i + 8);
		}
		assertTrue(cmap > 0);
		int records = b.getShort(cmap + 2) & 0xffff;
		int relabelled = 0;
		for (int i = 0; i < records; i++) {
			int at = cmap + 4 + 8 * i;
			if (b.getShort(at) == 3) {
				b.putShort(at, (short) 0);
				b.putShort(at + 2, (short) (b.getShort(at + 2) == 10 ? 4 : 3));
				relabelled++;
			}
		}
		assertTrue(relabelled > 0);
		File f = new File(tmp.getRoot(), "unicode-platform.ttf");
		Files.write(f.toPath(), font);
		return f;
	}

	/** Whether the FO renderer's own reader loads the font: what its OFFontLoader does. */
	private static boolean rendererReads(File font) throws Exception {
		try (InputStream in = new FileInputStream(font)) {
			org.apache.fop.fonts.truetype.FontFileReader reader = new org.apache.fop.fonts.truetype.FontFileReader(in);
			String header = org.apache.fop.fonts.truetype.OFFontLoader.readHeader(reader);
			return new org.apache.fop.fonts.truetype.TTFFile(false, false).readFont(reader, header, (String) null);
		} catch (java.io.IOException e) {
			return false;
		}
	}

	@Test
	public void registeredExactlyWhereTheRendererReadsIt() throws Exception {
		File font = unicodePlatformOnlyFont();
		boolean reads = rendererReads(font);
		System.out.println("UnicodePlatformCmapRendererTest: the FO renderer on the classpath "
				+ (reads ? "reads" : "cannot read") + " a font with only a Unicode-platform cmap subtable");
		assertEquals("docx4j registers such a font where the renderer loads it, and nowhere else",
				reads, !PhysicalFonts.getPhysicalFont(null, font.toURI()).isEmpty());
		if (reads) assertEquals(Boolean.TRUE, PhysicalFonts.rendererReadsUnicodePlatformCmap);
	}

	@Test
	public void macOSFacesDrawnWhereTheRendererReadsThem() throws Exception {
		boolean mac = System.getProperty("os.name", "").startsWith("Mac")
				&& new File("/System/Library/Fonts/Helvetica.ttc").exists()
				&& new File("/System/Library/Fonts/Geneva.ttf").exists();
		if (!mac) {
			System.err.println("\n*** SKIPPED: UnicodePlatformCmapRendererTest.macOSFacesDrawnWhereTheRendererReadsThem"
					+ " needs macOS's own Helvetica and Geneva (/System/Library/Fonts); this is not a Mac."
					+ " The Helvetica/Geneva-in-PDF check has NOT run. ***\n");
		}
		Assume.assumeTrue("needs macOS's own Helvetica and Geneva: not run on this machine", mac);

		new IdentityPlusMapper(); // discovery
		boolean registered = PhysicalFonts.get("Helvetica") != null;
		assertEquals("Geneva goes with Helvetica: both have only a Unicode-platform cmap subtable",
				registered, PhysicalFonts.get("Geneva") != null);

		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		for (String face : new String[] { "Helvetica", "Geneva", "Times", "Courier" }) {
			pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
					"<w:p xmlns:w=\"" + W + "\"><w:r><w:rPr><w:rFonts w:ascii=\"" + face + "\" w:hAnsi=\"" + face
					+ "\"/></w:rPr><w:t>The quick brown fox in " + face + "</w:t></w:r></w:p>"));
		}
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, Docx4J.FLAG_NONE); // until 17.3.9's gate: "Exception exporting package"

		Set<String> faces = new TreeSet<String>();
		try (PDDocument doc = Loader.loadPDF(out.toByteArray())) {
			for (PDPage page : doc.getPages()) {
				for (org.apache.pdfbox.cos.COSName n : page.getResources().getFontNames()) {
					faces.add(page.getResources().getFont(n).getName().replaceFirst("^[A-Z]{6}\\+", ""));
				}
			}
		}
		System.out.println("UnicodePlatformCmapRendererTest: Helvetica and Geneva "
				+ (registered ? "registered" : "not registered (the renderer cannot read them)") + "; PDF fonts " + faces);
		if (registered) {
			assertTrue("Helvetica drawn in Helvetica: " + faces, faces.contains("Helvetica"));
			assertTrue("Geneva drawn in Geneva: " + faces, faces.contains("Geneva"));
		} else {
			assertFalse("no Helvetica without a renderer which reads it: " + faces, faces.contains("Helvetica"));
		}
		for (String face : faces) {
			assertFalse("Times and Courier are drawn in Times New Roman and Courier New, as Word for Mac draws them: " + faces,
					face.startsWith("Times-") || face.equals("Courier") || face.startsWith("Courier-"));
		}
	}
}
