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
 * Word's rule for a w:cantSplit row taller than the page (17.3.9): below mode 15 it sets the row whole on a fresh page
 * and runs it past the paper's edge (probe table-cantsplit-taller-than-page-compat14, gold-w7), where mode 15 divides
 * it.  It reaches the FO renderer as docx4j:kept-row-overflow="true" on fo:root, below mode 15 and only where the
 * renderer has the capability (fork fop/CR-075); the renderer's contentLoss setting decides whether to follow it.
 */
public class KeptRowOverflowFoTest {

	private static String attribute(int mode) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setWordCompatSetting("compatibilityMode",
				Integer.toString(mode));
		pkg.getMainDocumentPart().addParagraphOfText("A row.");
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, Docx4J.FLAG_NONE);
		Element root = XmlUtils.getNewDocumentBuilder()
				.parse(new java.io.ByteArrayInputStream(baos.toByteArray())).getDocumentElement();
		String ns = root.lookupNamespaceURI("docx4j");
		return ns == null ? "" : root.getAttributeNS(ns, WordLayoutFixups.KEPT_ROW_OVERFLOW_ATTRIBUTE);
	}

	@Test
	public void writtenBelowMode15WhereTheRendererCanTakeIt() throws Exception {
		String expected = FopCapabilities.has(FopCapabilities.Capability.KEPT_ROW_OVERFLOW) ? "true" : "";
		assertEquals("mode 14", expected, attribute(14));
		assertEquals("mode 12, not measured for this rule, as mode 14", expected, attribute(12));
	}

	@Test
	public void neverAtMode15() throws Exception {
		assertEquals("", attribute(15));
	}
}
