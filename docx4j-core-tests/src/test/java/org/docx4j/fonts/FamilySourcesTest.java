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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Which copy of a font family discovery registers, where there are several
 * ({@link PhysicalFonts.FamilySources}, 17.3.9): one source per family, the one with the
 * most of the four faces Word uses, docx4j's jars before installed fonts unless
 * {@code docx4j.fonts.preferInstalled}, then by path; whatever the order the files are
 * found in.  Carlito is in docx4j-export-fo-fonts-crosextra, a test dependency here; copies
 * of its faces stand in for installed ones.
 */
public class FamilySourcesTest {

	private static final String[] FACES = { "Carlito-Regular", "Carlito-Bold", "Carlito-Italic", "Carlito-BoldItalic" };

	private static File root;
	/** docx4j's own Carlito: the crosextra jar, or its folder in a reactor build */
	private static String bundled;

	@BeforeClass
	public static void jarFontsAndCopies() throws Exception {
		PhysicalFonts.discoverJarFonts();
		assertNotNull("no Carlito from docx4j-export-fo-fonts-crosextra", PhysicalFonts.get("Carlito Regular"));
		bundled = folderOf("Carlito Regular");
		root = Files.createTempDirectory("familysources").toFile();
		root.deleteOnExit();
	}

	/** A folder holding copies of these Carlito faces, out of the jar. */
	private static File folder(String name, String... faces) throws Exception {
		File dir = new File(root, name);
		dir.mkdirs();
		dir.deleteOnExit();
		for (String face : faces) {
			File f = new File(dir, face + ".ttf");
			try (InputStream in = FamilySourcesTest.class.getResourceAsStream("/fonts/Carlito/" + face + ".ttf")) {
				assertNotNull("no " + face + " on the classpath", in);
				Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			f.deleteOnExit();
		}
		return dir;
	}

	private static void add(File dir) throws Exception {
		File[] files = dir.listFiles();
		for (File f : files) PhysicalFonts.addPhysicalFont(f.toURI());
	}

	private static String folderOf(String face) {
		PhysicalFont pf = PhysicalFonts.get(face);
		assertNotNull(face, pf);
		String u = pf.getEmbeddedURI().toString();
		return u.substring(0, u.lastIndexOf('/'));
	}

	@Test
	public void oneSourcePerFamilyJarsFirstThenInstalledByCompletenessAndPath() throws Exception {

		// installed copies, one partial, found partial first: docx4j's own copy keeps all four faces
		File partial = folder("b-partial", "Carlito-Regular", "Carlito-Bold");
		File whole2 = folder("a2-whole", FACES);
		File whole1 = folder("a1-whole", FACES);
		add(partial);
		add(whole2);
		add(whole1);
		for (String face : new String[] { "Carlito Regular", "Carlito Bold", "Carlito Italic", "Carlito Bold Italic" }) {
			assertEquals(face + " is not docx4j's own", bundled, folderOf(face));
		}
		String line = null;
		for (String l : PhysicalFonts.familySources()) if (l.startsWith("Font family Carlito:")) line = l;
		assertNotNull("no report line for Carlito: " + PhysicalFonts.familySources(), line);
		assertTrue(line, line.contains("using " + bundled + " "));
		assertTrue(line, line.contains("not " + whole1.toURI().toString().replaceAll("/$", "")));
		assertTrue(line, line.contains("2 of the four"));

		// the installed copies first: the complete one first by path, not the partial one found first
		System.setProperty(PhysicalFonts.PREFER_INSTALLED, "true");
		try {
			add(folder("c-trigger", "Carlito-Italic")); // a new source makes the family choose again
			String want = whole1.toURI().toString().replaceAll("/$", "");
			for (String face : new String[] { "Carlito Regular", "Carlito Bold", "Carlito Italic", "Carlito Bold Italic" }) {
				assertEquals(face, want, folderOf(face));
			}
		} finally {
			System.clearProperty(PhysicalFonts.PREFER_INSTALLED);
		}
	}

	private static final String[] STYLES = { "Regular", "Bold", "Italic", "Bold Italic" };

	/** A folder holding faces of a family with these names: Carlito's, renamed. */
	private static File renamed(String name, String family, String typographic, String... styles) throws Exception {
		File dir = new File(root, name);
		dir.mkdirs();
		dir.deleteOnExit();
		for (String style : styles) {
			byte[] font;
			try (InputStream in = FamilySourcesTest.class.getResourceAsStream(
					"/fonts/Carlito/Carlito-" + style.replace("Condensed", "").replace(" ", "") + ".ttf")) {
				font = in.readAllBytes();
			}
			// the regular face's full name is the family's, as Arial's and Aptos's are; its PostScript name
			// is Arial's shape (ArialMT), or for Famtwo Aptos's (Aptos)
			// (in a folder "...-regular", it says Regular, as Carlito's does)
			String full = style.equals("Regular") && !name.endsWith("-regular") ? family : family + " " + style;
			java.util.TreeMap<Integer, String> names = new java.util.TreeMap<>();
			names.put(1, family);
			names.put(2, style);
			names.put(4, full);
			names.put(6, family.replace(" ", "") + (style.equals("Regular") ? (family.startsWith("Famtwo") ? "" : "MT") : "-" + style.replace(" ", "")));
			if (typographic != null) names.put(16, typographic);
			File f = new File(dir, (family + "-" + style).replace(" ", "") + ".ttf");
			Files.write(f.toPath(), rename(font, names));
			f.deleteOnExit();
		}
		return dir;
	}

	/** The font with a name table of these names, appended, in place of its own. */
	private static byte[] rename(byte[] font, java.util.SortedMap<Integer, String> names) {
		java.io.ByteArrayOutputStream strings = new java.io.ByteArrayOutputStream();
		java.nio.ByteBuffer table = java.nio.ByteBuffer.allocate(4096);
		table.putShort((short) 0).putShort((short) names.size()).putShort((short) (6 + 12 * names.size()));
		for (java.util.Map.Entry<Integer, String> n : names.entrySet()) {
			byte[] b = n.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_16BE);
			table.putShort((short) 3).putShort((short) 1).putShort((short) 0x409).putShort(n.getKey().shortValue())
					.putShort((short) b.length).putShort((short) strings.size());
			strings.write(b, 0, b.length);
		}
		table.put(strings.toByteArray());
		int at = (font.length + 3) & ~3;
		byte[] out = java.util.Arrays.copyOf(font, at + ((table.position() + 3) & ~3));
		System.arraycopy(table.array(), 0, out, at, table.position());
		java.nio.ByteBuffer directory = java.nio.ByteBuffer.wrap(out);
		int tables = directory.getShort(4);
		for (int i = 0; i < tables; i++) {
			int entry = 12 + 16 * i;
			if (directory.getInt(entry) == 0x6e616d65) { // name
				directory.putInt(entry + 8, at);
				directory.putInt(entry + 12, table.position());
			}
		}
		return out;
	}

	private static String uri(File dir) {
		return dir.toURI().toString().replaceAll("/$", "");
	}

	/** Arial Narrow's typographic family name is Arial: a folder with it and not Arial (Office's
	 *  private fonts) took Arial's bold and italic away. */
	@Test
	public void aNarrowFamilyIsNotACopyOfItsTypographicFamily() throws Exception {
		File narrow = renamed("d1-narrow", "Famone Narrow", "Famone", STYLES);
		File both = renamed("d2-both", "Famone", null, STYLES);
		renamed("d2-both", "Famone Narrow", "Famone", STYLES);
		add(narrow);
		add(both);
		PhysicalFont regular = PhysicalFonts.get("Famone");
		assertNotNull(regular);
		assertEquals(PhysicalFonts.get("Famone Bold"), PhysicalFonts.getBoldForm(regular));
		for (String face : new String[] { "Famone", "Famone Bold", "Famone Italic", "Famone Bold Italic" }) {
			assertEquals(face, uri(both), folderOf(face));
		}
		for (String style : new String[] { "", " Bold", " Italic", " Bold Italic" }) {
			assertEquals(uri(narrow), folderOf("Famone Narrow" + style));
		}
	}

	/** Office's cloud fonts: Aptos and Aptos Display, each in its own folder. */
	@Test
	public void aDisplayFamilyInTheNextFolderIsRegistered() throws Exception {
		File text = renamed("e1-text", "Famtwo", null, STYLES);
		File display = renamed("e2-display", "Famtwo Display", "Famtwo", "Regular");
		add(text);
		add(display);
		assertEquals(uri(text), folderOf("Famtwo"));
		assertEquals(uri(display), folderOf("Famtwo Display"));
	}

	/** Office's private fonts have Segoe UI Semilight, and Windows that and its italic: neither is one of the four
	 *  faces, and the italic was lost. */
	@Test
	public void aFaceTheChosenFolderHasNoneOfComesFromTheNext() throws Exception {
		File office = renamed("g1-office", "Famfour Light", "Famfour", "Regular");
		File windows = renamed("g2-windows", "Famfour Light", "Famfour", "Regular", "Italic");
		add(office);
		add(windows);
		assertEquals(uri(office), folderOf("Famfour Light"));
		assertEquals(uri(windows), folderOf("Famfour Light Italic"));
		assertEquals(PhysicalFonts.get("Famfour Light Italic"), PhysicalFonts.getItalicForm(PhysicalFonts.get("Famfour Light")));
		String line = null;
		for (String l : PhysicalFonts.familySources()) if (l.startsWith("Font family Famfour Light:")) line = l;
		assertTrue(line, line.contains("its 1 more from " + uri(windows)));
	}

	/** A family with more than the four in it (Noto Sans Sinhala UI): its Condensed Bold isn't its Bold. */
	@Test
	public void anotherBoldOfTheFamilyIsNotItsBold() throws Exception {
		File part = renamed("i1-part", "Famsix", null, "Regular", "Condensed Bold");
		File whole = renamed("i2-whole", "Famsix", null, "Regular", "Bold", "Condensed Bold");
		add(part);
		add(whole);
		for (String face : new String[] { "Famsix", "Famsix Bold", "Famsix Condensed Bold" }) {
			assertEquals(face, uri(whole), folderOf(face));
		}
	}

	/** Two copies of a family which name its regular face differently are still two copies: one is used. */
	@Test
	public void theSameFaceByAnotherNameIsNotTakenToo() throws Exception {
		File first = renamed("h1-regular", "Famfive", null, STYLES);
		File second = renamed("h2-plain", "Famfive", null, STYLES);
		add(first);
		add(second);
		assertEquals(uri(first), folderOf("Famfive Regular"));
		assertTrue(PhysicalFonts.get("Famfive") == null);
	}

	/** The regular face, whose full name is the family's (arial.ttf), comes from the same folder as the others. */
	@Test
	public void theRegularFaceIsChosenWithItsFamily() throws Exception {
		File partial = renamed("f1-partial", "Famthree", null, "Regular", "Italic");
		File whole = renamed("f2-whole", "Famthree", null, STYLES);
		add(partial);
		add(whole);
		for (String face : new String[] { "Famthree", "Famthree Bold", "Famthree Italic", "Famthree Bold Italic" }) {
			assertEquals(face, uri(whole), folderOf(face));
		}
	}
}
