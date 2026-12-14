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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import org.docx4j.Docx4jProperties;
import org.docx4j.fonts.fop.fonts.EmbedFontInfo;
import org.docx4j.fonts.fop.fonts.autodetect.FontInfoFinder;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Fonts whose only character map is a Unicode-platform (platform 0) cmap subtable, as many of
 * macOS's own faces have: Helvetica, Helvetica Neue, Times, Courier, Geneva, Monaco, Menlo.
 * docx4j's font reader refused them until 17.3.9 ("The font does not have a Unicode cmap
 * table"), so on a Mac a document in Helvetica was drawn in Arimo and one in Geneva in Arial,
 * where Word for Mac draws Helvetica and Geneva.
 *
 * <p>Machine-independent: the font is the probe font of the text-extraction tests with its
 * Microsoft-platform cmap record relabelled, which is what those faces look like to a reader.</p>
 */
public class UnicodePlatformCmapTest {

	private static final String PROBE = "text-extraction/support/inspect-fonts/inspect-probe-word.ttf";

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@After
	public void unset() {
		Docx4jProperties.getProperties().remove(PhysicalFonts.UNICODE_PLATFORM_CMAP);
		PhysicalFonts.rendererReadsUnicodePlatformCmap = null;
		PhysicalFonts.rendererRefusals = 0;
	}

	/** The probe font with every Microsoft-platform cmap record made a Unicode-platform one:
	 *  (3,1) -> (0,3), (3,10) -> (0,4).  The subtables are untouched. */
	static byte[] unicodePlatformOnly(byte[] font) {
		byte[] out = font.clone();
		ByteBuffer b = ByteBuffer.wrap(out);
		int cmap = tableOffset(b, "cmap");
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
		assertTrue("the probe font has a Microsoft-platform cmap record to relabel", relabelled > 0);
		return out;
	}

	private static int tableDirectoryEntry(ByteBuffer b, String tag) {
		int tables = b.getShort(4) & 0xffff;
		for (int i = 0; i < tables; i++) {
			int at = 12 + 16 * i;
			byte[] t = new byte[4];
			for (int k = 0; k < 4; k++) t[k] = b.get(at + k);
			if (tag.equals(new String(t, StandardCharsets.US_ASCII))) return at;
		}
		throw new AssertionError("no " + tag + " table in the probe font");
	}

	private static int tableOffset(ByteBuffer b, String tag) {
		return b.getInt(tableDirectoryEntry(b, tag) + 8);
	}

	private File write(String name, byte[] font) throws Exception {
		File f = new File(tmp.getRoot(), name);
		Files.write(f.toPath(), font);
		return f;
	}

	private byte[] probe() throws Exception {
		try (InputStream is = getClass().getClassLoader().getResourceAsStream(PROBE)) {
			assertNotNull(PROBE, is);
			return is.readAllBytes();
		}
	}

	private static EmbedFontInfo[] read(File font) {
		return new FontInfoFinder().find(font.toURI(), PhysicalFonts.fontResolver(), null);
	}

	@Test
	public void theReaderReadsAFontWithOnlyAUnicodePlatformCmap() throws Exception {
		EmbedFontInfo[] plain = read(write("plain.ttf", probe()));
		assertNotNull(plain);
		assertFalse("a font with a Microsoft-platform subtable is not flagged", plain[0].isUnicodePlatformCmapOnly());

		EmbedFontInfo[] infos = read(write("unicode-platform.ttf", unicodePlatformOnly(probe())));
		assertNotNull("read, where until 17.3.9 it was 'The font does not have a Unicode cmap table'", infos);
		assertEquals(1, infos.length);
		assertTrue("and flagged, since Apache FOP cannot load it", infos[0].isUnicodePlatformCmapOnly());
		assertEquals("the same face", plain[0].getPostScriptName(), infos[0].getPostScriptName());
	}

	@Test
	public void bitmapOnlyFacesAreStillRefused() throws Exception {
		// Apple Color Emoji: a Unicode-platform cmap and its glyphs in sbix.  Here the probe
		// font's gasp table is relabelled sbix, which is all the reader looks at.
		byte[] font = unicodePlatformOnly(probe());
		ByteBuffer b = ByteBuffer.wrap(font);
		b.position(tableDirectoryEntry(b, "gasp"));
		b.put("sbix".getBytes(StandardCharsets.US_ASCII));
		assertNull("no FO renderer draws sbix bitmaps", read(write("bitmaps.ttf", font)));
	}

	@Test
	public void registeredWhereThePropertySaysSo() throws Exception {
		File font = write("unicode-platform.ttf", unicodePlatformOnly(probe()));

		Docx4jProperties.setProperty(PhysicalFonts.UNICODE_PLATFORM_CMAP, "true");
		List<PhysicalFont> faces = PhysicalFonts.getPhysicalFont(null, font.toURI());
		assertEquals(1, faces.size());
		assertEquals("Inspect Probe Word", faces.get(0).getName());

		Docx4jProperties.setProperty(PhysicalFonts.UNICODE_PLATFORM_CMAP, "false");
		assertTrue("left out, as before 17.3.9: an FO renderer which cannot load the font would fail the conversion",
				PhysicalFonts.getPhysicalFont(null, font.toURI()).isEmpty());
	}

	@Test
	public void unsetTheRendererOnTheClasspathDecides() throws Exception {
		File font = write("unicode-platform.ttf", unicodePlatformOnly(probe()));
		boolean fop;
		try {
			Class.forName("org.apache.fop.fonts.truetype.TTFFile");
			fop = true;
		} catch (ClassNotFoundException e) {
			fop = false;
		}
		List<PhysicalFont> faces = PhysicalFonts.getPhysicalFont(null, font.toURI());
		if (!fop) {
			assertEquals("no FO renderer here, so nothing can fail to load it", 1, faces.size());
			assertEquals(Boolean.TRUE, PhysicalFonts.rendererReadsUnicodePlatformCmap);
		}
		// with a renderer on the classpath its own reader was asked: UnicodePlatformCmapRendererTest
		// (docx4j-export-fo-tests) checks the answer against that reader
	}

	@Test
	public void macOSTimesAndCourierArePassedOver() {
		// Word for Mac draws a document's "Times" in Times New Roman (13 bench documents of 13) and its
		// "Courier" in Courier New, though macOS has both families; so their faces are not registered
		for (String face : new String[] { "Times Roman", "Times Bold", "Times Italic", "Times Bold Italic",
				"Courier", "Courier Bold", "Courier Oblique", "Courier Bold Oblique" }) {
			assertTrue(face, PhysicalFonts.wordPassesOver(face));
		}
		for (String face : new String[] { "Times New Roman", "Times New Roman Bold", "Courier New",
				"Courier New Bold Italic", "Helvetica", "Helvetica Neue", "Geneva", "Timeshift", "Couriers" }) {
			assertFalse(face, PhysicalFonts.wordPassesOver(face));
		}
	}

	@Test
	public void aPlainFaceByAnotherWordBeforeTheBold() throws Exception {
		new IdentityPlusMapper(); // discovery
		File light = write("light.ttf", probe());
		PhysicalFont lightFace = PhysicalFonts.getPhysicalFont(null, light.toURI()).get(0);
		PhysicalFont any = anyFace();
		PhysicalFonts.put("Docx4j Plainword Light", lightFace);
		PhysicalFonts.put("Docx4j Plainword Bold", any);
		PhysicalFonts.put("Docx4j Lightonly Light", lightFace);
		try {
			IdentityPlusMapper m = new IdentityPlusMapper();
			m.populateFontMappings(new HashSet<String>(Arrays.asList("Docx4j Plainword", "Docx4j Lightonly")), null);
			assertSame("the family's light face, not its bold (Noteworthy Light / Noteworthy Bold)",
					lightFace, m.get("Docx4j Plainword"));
			assertNull("only where a bold or italic face would have been the answer: nothing was, so nothing is",
					m.get("Docx4j Lightonly"));
		} finally {
			PhysicalFonts.getPhysicalFonts().remove("docx4j plainword light");
			PhysicalFonts.getPhysicalFonts().remove("docx4j plainword bold");
			PhysicalFonts.getPhysicalFonts().remove("docx4j lightonly light");
		}
	}

	private PhysicalFont anyFace() throws Exception {
		return PhysicalFonts.getPhysicalFont(null, write("any.ttf", probe()).toURI()).get(0);
	}
}
