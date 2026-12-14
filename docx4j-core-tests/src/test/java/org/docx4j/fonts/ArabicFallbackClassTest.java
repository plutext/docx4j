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

import org.docx4j.fonts.FontFallback.FontClass;
import org.docx4j.fonts.foray.font.format.Panose;
import org.junit.Test;

/**
 * Arabic in a face with no Arabic glyphs is drawn by Word in Arial for a sans face and Times New Roman for a serif
 * one (CR-085; {@link FontFallback#selectCovering}).  The rule named a bench document whose face is Aptos (convert_1000
 * 5d848a2e1c: Word for Mac draws its Arabic in ArialMT) and did not reach it: Aptos has no class by its name or in
 * FontSubstitutions.xml, so the class was unknown and the Arabic went to the first covering face of the sweep, SF
 * Arabic on that Mac.  The class is now the face's own, by its PANOSE, where the name says nothing.
 *
 * @since 17.3.9
 */
public class ArabicFallbackClassTest {

	/** OS/2 PANOSE of the faces, as their files have them. */
	private static final byte[] APTOS = { 2, 11, 0, 4, 2, 2, 2, 2, 2, 4 };
	private static final byte[] TIMES_NEW_ROMAN = { 2, 2, 6, 3, 5, 4, 5, 2, 3, 4 };
	private static final byte[] COURIER_NEW = { 2, 7, 3, 9, 2, 2, 5, 2, 4, 4 };
	private static final byte[] WINGDINGS = { 5, 0, 0, 0, 0, 0, 0, 0, 0, 0 };
	private static final byte[] ANY = { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 };

	@Test
	public void classFromPanose() {
		assertEquals(FontClass.SANS, FontFallback.classFromPanose(Panose.forceInstance(APTOS)));
		assertEquals(FontClass.SERIF, FontFallback.classFromPanose(Panose.forceInstance(TIMES_NEW_ROMAN)));
		assertEquals(FontClass.MONO, FontFallback.classFromPanose(Panose.forceInstance(COURIER_NEW)));
		assertEquals(FontClass.UNKNOWN, FontFallback.classFromPanose(Panose.forceInstance(WINGDINGS)));
		assertEquals(FontClass.UNKNOWN, FontFallback.classFromPanose(Panose.forceInstance(ANY)));
		assertEquals(FontClass.UNKNOWN, FontFallback.classFromPanose(null));
	}

	/** Aptos's name gives no class, which is what kept the rule from the document it was written for. */
	@Test
	public void aptosHasNoClassByName() {
		assertEquals(FontClass.UNKNOWN, FontFallback.classOf("Aptos"));
	}

	@Test
	public void theFacesOwnClassWhereTheNameSaysNothing() {
		new IdentityPlusMapper(); // discovery
		PhysicalFont sans = PhysicalFonts.get("Arimo Regular"), serif = PhysicalFonts.get("Tinos Regular");
		assertNotNull("Arimo Regular (docx4j-export-fo-fonts-croscore)", sans);
		assertNotNull("Tinos Regular (docx4j-export-fo-fonts-croscore)", serif);
		// a name nothing knows, on a machine which has a face of that name
		assertEquals(FontClass.SANS, FontFallback.arabicFallbackClass("Aptos", FontClass.UNKNOWN, sans));
		assertEquals(FontClass.SERIF, FontFallback.arabicFallbackClass("Aptos", FontClass.UNKNOWN, serif));
		// no such face here: unknown still, and the order is what it was
		assertEquals(FontClass.UNKNOWN, FontFallback.arabicFallbackClass("Aptos", FontClass.UNKNOWN, null));
		// a class by name stands, whatever the face
		assertEquals(FontClass.SERIF, FontFallback.arabicFallbackClass("Cambria", FontClass.SERIF, sans));
		// a face FontSubstitutions.xml leaves without a class on purpose (a symbol face) stays without
		assertEquals(FontClass.UNKNOWN, FontFallback.arabicFallbackClass("Wingdings", FontFallback.classOf("Wingdings"), sans));
	}
}
