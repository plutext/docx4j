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
package org.docx4j.openpackaging.packages;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.P;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.docx4j.wml.Styles.LatentStyles.LsdException;
import org.junit.Test;

/**
 * Restricting formatting to named styles ({@code ProtectDocument.restrictFormatting}): a style that isn't allowed but
 * that the document uses is kept and locked, the rest removed.  {@code MainDocumentPart.getStylesInUse} gives style
 * ids, and until 17.3.8 they were looked up as names, so a style in use whose id isn't its name (Heading1,
 * "heading 1") was removed while the document still named it, and its latent style exception stayed locked.
 */
public class ProtectRestrictFormattingTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** Normal, Heading1 ("heading 1", which the body uses), Heading2 ("heading 2") and Title (unused) */
	private static WordprocessingMLPackage pkg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getStyleDefinitionsPart().setJaxbElement((Styles) XmlUtils.unmarshalString(
				"<w:styles " + W + "><w:latentStyles>"
				+ "<w:lsdException w:name=\"Normal\"/><w:lsdException w:name=\"heading 1\"/>"
				+ "<w:lsdException w:name=\"heading 2\"/><w:lsdException w:name=\"Title\"/></w:latentStyles>"
				+ "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Heading2\"><w:name w:val=\"heading 2\"/></w:style>"
				+ "<w:style w:type=\"paragraph\" w:styleId=\"Title\"><w:name w:val=\"Title\"/></w:style>"
				+ "</w:styles>"));
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(
				"<w:p " + W + "><w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr><w:r><w:t>A heading</w:t></w:r></w:p>"));
		return pkg;
	}

	private static List<Style> styles(WordprocessingMLPackage pkg) {
		return pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle();
	}

	private static List<String> ids(WordprocessingMLPackage pkg) {
		return styles(pkg).stream().map(Style::getStyleId).collect(Collectors.toList());
	}

	private static LsdException lsd(WordprocessingMLPackage pkg, String name) {
		for (LsdException e : pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getLatentStyles().getLsdException()) {
			if (name.equals(e.getName())) return e;
		}
		throw new AssertionError(name);
	}

	private static boolean locked(Style s) {
		return s.getLocked() != null && s.getLocked().isVal();
	}

	/** Usages kept: Heading1, in use and not allowed, is kept and locked; its latent exception is unlocked */
	@Test public void aStyleInUseIsKeptAndLocked() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		new ProtectDocument(pkg).restrictFormatting(new ArrayList<>(Arrays.asList("heading 2")), false, false, false, false);
		assertEquals(Arrays.asList("Normal", "Heading1", "Heading2"), ids(pkg));
		assertTrue("Heading1 locked", locked(styles(pkg).get(1)));
		assertFalse("Heading2 (allowed) not locked", locked(styles(pkg).get(2)));
		assertEquals("the body still names Heading1", "Heading1",
				((P) pkg.getMainDocumentPart().getContent().get(0)).getPPr().getPStyle().getVal());
		assertEquals(Boolean.FALSE, lsd(pkg, "heading 1").isLocked());
		assertEquals(Boolean.FALSE, lsd(pkg, "heading 1").isSemiHidden());
		assertEquals(Boolean.FALSE, lsd(pkg, "heading 2").isLocked());
		assertEquals("Title, unused and not allowed, stays locked", Boolean.TRUE, lsd(pkg, "Title").isLocked());
	}

	/** Usages removed: the paragraph loses its style, and the style is still kept and locked, as Word does */
	@Test public void usagesRemovedTheStyleStillKept() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		new ProtectDocument(pkg).restrictFormatting(new ArrayList<>(Arrays.asList("heading 2")), true, false, false, false);
		assertNull(((P) pkg.getMainDocumentPart().getContent().get(0)).getPPr().getPStyle());
		assertEquals(Arrays.asList("Normal", "Heading1", "Heading2"), ids(pkg));
		assertTrue("Heading1 locked", locked(styles(pkg).get(1)));
	}

	/** A caller giving the styles in use by name, as only names were matched before 17.3.8, gets what it got */
	@Test public void namesInUseStillMatch() throws Exception {
		WordprocessingMLPackage pkg = pkg();
		StyleDefinitionsPart sdp = pkg.getMainDocumentPart().getStyleDefinitionsPart();
		sdp.protectRestrictFormatting(new ArrayList<>(Collections.singletonList("heading 2")), false,
				new HashSet<>(Collections.singletonList("heading 1")));
		assertEquals(Arrays.asList("Normal", "Heading1", "Heading2"), ids(pkg));
		assertTrue("Heading1 locked", locked(styles(pkg).get(1)));
		assertEquals(Boolean.FALSE, lsd(pkg, "heading 1").isLocked());
	}
}
