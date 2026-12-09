/*
   Copyright 2026, Plutext Pty Ltd.

   This file is part of docx4j.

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
package org.docx4j.fonts.fop.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.docx4j.convert.out.fopconf.Fonts;
import org.docx4j.convert.out.fopconf.Fop;
import org.docx4j.fonts.IdentityPlusMapper;
import org.docx4j.fonts.Mapper;
import org.docx4j.fonts.PhysicalFont;
import org.docx4j.fonts.PhysicalFonts;
import org.docx4j.fonts.RunFontSelector;
import org.junit.Assume;
import org.junit.Test;

/**
 * A bold or italic variation's {@code <font>} entry carries the <b>variation face's own</b>
 * sub-font, not a style word and not the base face's.
 *
 * <p>FOP resolves sub-font as a face name within a TrueType collection (OpenFont.checkTTC) and
 * readFont throws where it names none.  Until 17.3.8 the simulate-style branch passed the
 * literal style word ({@code createVariant(pf, pfVariation, "italic", "italic", "normal")}), so
 * a .ttc family missing a bold or italic face - exactly what puts it in that branch - was
 * declared with sub-font="italic"/"bold" and FOP threw "Name does not exist in the TrueType
 * collection"; the other branch passed the base face's sub-font, under which a variation in the
 * same collection merged into the base declaration and its bold and italic triplets drew the
 * regular face.  Measured on macOS, 544 faces: 252 of 1,974 triplet-bearing entries carried
 * sub-font="italic" or "bold" (Avenir.ttc, NotoSansOriya.ttc, ... and the +kern/+noliga twins,
 * which copy it).</p>
 */
public class FopConfigVariantSubFontTest {

	/**
	 * The simulate-style branch, pinned to the Liberation faces every machine running this
	 * suite has (docx4j-export-fo-fonts-liberation is a test dependency): a +nobold alias has
	 * an italic form and no bold one, a +noitalic alias the reverse, so the two lines which
	 * passed the style word as the sub-font are both exercised.  The forms are registered on
	 * the Mapper, which prefers PhysicalFonts' answer and falls back to the registration -
	 * the same face either way, so the test does not turn on how this OS finds variation
	 * faces (on macOS the Microsoft registry names no mac file for Liberation, and
	 * PhysicalFonts.getItalicForm answers null).  The same face, but not always the same
	 * file: where the machine has Liberation installed too (Linux's
	 * /usr/share/fonts/liberation), PhysicalFonts may answer with its copy rather than the
	 * jar's, so the file is compared by name (2026-12-01).  Liberation ships as single-face
	 * .ttf, so the variation's own sub-font is null - any non-null value here is the bug.
	 */
	@Test
	public void aSimulatedFamilysVariantCarriesTheVariationFacesOwnSubFont() throws Exception {
		Mapper mapper = new IdentityPlusMapper(); // discovers the physical fonts
		PhysicalFont regular = firstOf("Liberation Sans");
		PhysicalFont italic = firstOf("Liberation Sans Italic");
		PhysicalFont bold = firstOf("Liberation Sans Bold");
		Assume.assumeTrue("Liberation Sans, Italic and Bold not all on the classpath",
				regular != null && italic != null && bold != null);
		try {
			FopConfigUtil.rendererCapabilitiesForTest(Collections.<String>emptySet());

			// an italic face and no bold one (as Calibri Light): the italic variant entry
			PhysicalFont noBold = regular.noBoldFaceAlias();
			mapper.put("Test Light", noBold);
			mapper.registerItalicForm(noBold.getName(), italic);
			Fonts.Font variant = entryWithTriplet(config(mapper, "Test Light"), noBold.getName(), "italic", "normal");
			assertNotNull("(" + noBold.getName() + ", italic, normal) not declared", variant);
			assertEquals("the italic face's file", fileName(italic.getEmbeddedURI().toString()), fileName(variant.getEmbedUrl()));
			assertEquals("the italic face's own sub-font", subFontOf(italic), variant.getSubFont());

			// a bold face and no italic one (as Aptos Light): the bold variant entry
			PhysicalFont noItalic = regular.noItalicFaceAlias();
			mapper.put("Test Upright", noItalic);
			mapper.registerBoldForm(noItalic.getName(), bold);
			variant = entryWithTriplet(config(mapper, "Test Upright"), noItalic.getName(), "normal", "bold");
			assertNotNull("(" + noItalic.getName() + ", normal, bold) not declared", variant);
			assertEquals("the bold face's file", fileName(bold.getEmbeddedURI().toString()), fileName(variant.getEmbedUrl()));
			assertEquals("the bold face's own sub-font", subFontOf(bold), variant.getSubFont());
		} finally {
			FopConfigUtil.rendererCapabilitiesForTest(null);
		}
	}

	/**
	 * Over every font this machine has: each entry's (embed-url, sub-font) names a face which
	 * exists - some discovered face, or a bold/italic/bold-italic form of one, is at that file
	 * under that sub-font - and each variation the mapper reports is declared from its own
	 * file under its own sub-font.  The first catches sub-font="italic"/"bold" (FOP throws on
	 * a collection); the second catches a variation declared under its base face's sub-font,
	 * under which a .ttc's bold triplet loads the regular face.
	 */
	@Test
	public void everySubFontNamesAFaceOfItsFileAndEveryVariationItsOwn() throws Exception {
		Mapper mapper = new IdentityPlusMapper();
		Assume.assumeTrue("no physical fonts on this machine", !PhysicalFonts.getPhysicalFonts().isEmpty());
		Set<String> inUse = new HashSet<String>();
		for (PhysicalFont pf : PhysicalFonts.getPhysicalFonts().values()) {
			mapper.put(pf.getName(), pf);
			inUse.add(pf.getName());
		}
		List<Fonts.Font> fonts = config(mapper, inUse.toArray(new String[0]));

		// every face a file holds, by file and sub-font
		Map<String, Set<String>> facesByUrl = new HashMap<String, Set<String>>();
		for (PhysicalFont pf : PhysicalFonts.getPhysicalFonts().values()) {
			addFace(facesByUrl, pf);
			addFace(facesByUrl, PhysicalFonts.getBoldForm(pf));
			addFace(facesByUrl, PhysicalFonts.getItalicForm(pf));
			addFace(facesByUrl, PhysicalFonts.getBoldItalicForm(pf));
		}
		int subFonts = 0;
		for (Fonts.Font f : fonts) {
			if (f.getSubFont() == null) continue;
			subFonts++;
			Set<String> faces = facesByUrl.get(f.getEmbedUrl());
			assertTrue(f.getEmbedUrl().replaceAll(".*/", "") + " declared with sub-font \"" + f.getSubFont()
					+ "\", which names no face of that file",
					faces != null && faces.contains(f.getSubFont()));
		}

		// each variation from its own file under its own sub-font
		int variations = 0;
		for (PhysicalFont pf : PhysicalFonts.getPhysicalFonts().values()) {
			if (pf.getEmbeddedURI() == null) continue;
			if (RunFontSelector.symbolFontName(pf.getName()) != null) continue; // facesFor redirects these
			PhysicalFont boldForm = mapper.getBoldForm(pf.getName(), pf);
			PhysicalFont italicForm = mapper.getItalicForm(pf.getName(), pf);
			variations += assertVariationDeclared(fonts, pf, italicForm, "italic", "normal");
			variations += assertVariationDeclared(fonts, pf, boldForm, "normal", "bold");
			if (boldForm != null && italicForm != null) {
				variations += assertVariationDeclared(fonts, pf,
						mapper.getBoldItalicForm(pf.getName(), pf), "italic", "bold");
			}
		}
		System.out.println("sub-fonts checked: " + subFonts + ", variations: " + variations
				+ " over " + fonts.size() + " entries");
	}

	/** 1 where the variation is declared as it must be; 0 where there is none to declare. */
	private static int assertVariationDeclared(List<Fonts.Font> fonts, PhysicalFont pf,
			PhysicalFont variation, String style, String weight) {
		if (variation == null || variation.getEmbeddedURI() == null) return 0;
		String url = variation.getEmbeddedURI().toString();
		String subFont = subFontOf(variation);
		for (Fonts.Font f : fonts) {
			if (!url.equals(f.getEmbedUrl())) continue;
			if (subFont == null ? f.getSubFont() != null : !subFont.equals(f.getSubFont())) continue;
			for (Fonts.Font.FontTriplet t : f.getFontTriplet()) {
				if (pf.getName().equals(t.getName()) && style.equals(t.getStyle()) && weight.equals(t.getWeight())) {
					return 1;
				}
			}
		}
		throw new AssertionError("(" + pf.getName() + ", " + style + ", " + weight + ") is not declared from "
				+ url.replaceAll(".*/", "") + " sub-font " + subFont + " (the " + variation.getName() + " face)");
	}

	private static void addFace(Map<String, Set<String>> facesByUrl, PhysicalFont pf) {
		if (pf == null || pf.getEmbeddedURI() == null) return;
		String url = pf.getEmbeddedURI().toString();
		Set<String> faces = facesByUrl.get(url);
		if (faces == null) {
			faces = new HashSet<String>();
			facesByUrl.put(url, faces);
		}
		if (subFontOf(pf) != null) faces.add(subFontOf(pf));
	}

	private static List<Fonts.Font> config(Mapper mapper, String... inUse) throws Exception {
		Fop fop = FopConfigUtil.createConfigurationObject(mapper,
				new HashSet<String>(java.util.Arrays.asList(inUse)));
		return fop.getRenderers().getRenderer().get(0).getFonts().getFont();
	}

	private static Fonts.Font entryWithTriplet(List<Fonts.Font> fonts, String name, String style, String weight) {
		for (Fonts.Font f : fonts) {
			for (Fonts.Font.FontTriplet t : f.getFontTriplet()) {
				if (name.equals(t.getName()) && style.equals(t.getStyle()) && weight.equals(t.getWeight())) {
					return f;
				}
			}
		}
		return null;
	}

	/** A font file's name, its folder dropped: the jar's copy of a face and the machine's are one */
	private static String fileName(String url) {
		return url == null ? null : url.replaceAll(".*/", "");
	}

	private static String subFontOf(PhysicalFont pf) {
		return pf.getEmbedFontInfo() == null ? null : pf.getEmbedFontInfo().getSubFontName();
	}

	private static PhysicalFont firstOf(String name) {
		PhysicalFont pf = PhysicalFonts.get(name);
		return pf != null ? pf : PhysicalFonts.get(name + " Regular");
	}
}
