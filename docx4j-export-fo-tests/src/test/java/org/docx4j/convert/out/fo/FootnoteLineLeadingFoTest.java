/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;
import org.w3c.dom.Element;

/**
 * Word's rule for a page's last line above a footnote area (17.3.9): in mode 15 it fits the line by its whole height,
 * the leading its line spacing adds below the text counted; in modes 11 and 14 by its text (bridge rounds gold-f4,
 * gold-w14, gold-w18).  It reaches the FO renderer as docx4j:footnote-line-leading="true" on fo:root, from mode 15 and
 * only where the renderer has the capability (fork fop/CR-078).
 */
public class FootnoteLineLeadingFoTest {

	private static String attribute(int mode) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setWordCompatSetting("compatibilityMode",
				Integer.toString(mode));
		pkg.getMainDocumentPart().addParagraphOfText("A line.");
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, Docx4J.FLAG_NONE);
		Element root = XmlUtils.getNewDocumentBuilder()
				.parse(new java.io.ByteArrayInputStream(baos.toByteArray())).getDocumentElement();
		String ns = root.lookupNamespaceURI("docx4j");
		return ns == null ? "" : root.getAttributeNS(ns, WordLayoutFixups.FOOTNOTE_LINE_LEADING_ATTRIBUTE);
	}

	@Test
	public void writtenAtMode15WhereTheRendererCanTakeIt() throws Exception {
		String expected = FopCapabilities.has(FopCapabilities.Capability.FOOTNOTE_LINE_LEADING) ? "true" : "";
		assertEquals("mode 15", expected, attribute(15));
	}

	@Test
	public void neverBelowMode15() throws Exception {
		assertEquals("mode 14", "", attribute(14));
		assertEquals("mode 12", "", attribute(12));
	}
}
