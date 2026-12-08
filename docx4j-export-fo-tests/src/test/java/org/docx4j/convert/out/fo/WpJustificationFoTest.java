/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.wml.BooleanDefaultTrue;
import org.junit.Test;
import org.w3c.dom.Element;

/**
 * w:wpJustification (17.3.9) reaches the FO renderer as docx4j:wp-justification on fo:root, carrying the allowance,
 * for a document below mode 15 and only where the renderer has the capability (fork fop/CR-071); never at mode 15,
 * where the flag changes nothing in Word, nor without the flag.
 */
public class WpJustificationFoTest {

	private static WordprocessingMLPackage pkg(int mode, boolean wp) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		DocumentSettingsPart dsp = pkg.getMainDocumentPart().getDocumentSettingsPart(true);
		dsp.setWordCompatSetting("compatibilityMode", Integer.toString(mode));
		if (wp) {
			if (dsp.getContents().getCompat() == null) {
				dsp.getContents().setCompat(org.docx4j.jaxb.Context.getWmlObjectFactory().createCTCompat());
			}
			dsp.getContents().getCompat().setWpJustification(new BooleanDefaultTrue());
		}
		pkg.getMainDocumentPart().addParagraphOfText("Justified text.");
		return pkg;
	}

	private static String attribute(WordprocessingMLPackage pkg) throws Exception {
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, Docx4J.FLAG_NONE);
		Element root = XmlUtils.getNewDocumentBuilder()
				.parse(new java.io.ByteArrayInputStream(baos.toByteArray())).getDocumentElement();
		String ns = root.lookupNamespaceURI("docx4j");
		return ns == null ? "" : root.getAttributeNS(ns, "wp-justification");
	}

	@Test
	public void writtenBelowMode15WhereTheRendererCanTakeIt() throws Exception {
		String a = attribute(pkg(14, true));
		if (FopCapabilities.has(FopCapabilities.Capability.WP_JUSTIFICATION)) {
			assertEquals(WordLayoutFixups.wpJustificationAllowance(), a);
			assertEquals("18.9pt", a);
		} else {
			assertEquals("an older renderer gets no attribute", "", a);
		}
	}

	@Test
	public void neverAtMode15NorWithoutTheFlag() throws Exception {
		assertEquals("", attribute(pkg(15, true)));
		assertEquals("", attribute(pkg(14, false)));
		assertFalse(attribute(pkg(12, false)).length() > 0);
	}
}
