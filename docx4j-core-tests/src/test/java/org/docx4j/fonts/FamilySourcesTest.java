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
}
