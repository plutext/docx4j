/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.convert.out.fo.comments.CommentMarkup;
import org.docx4j.jaxb.Context;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.wml.Comments;
import org.docx4j.wml.SectPr;
import org.junit.After;
import org.junit.Test;

/**
 * Word's markup page in the FO (docx4j CR-100 phase 2a): with balloons asked for, on the docx4j FO renderer, each page
 * master carries the content's scale and the pane, from Word's measured geometry; otherwise the FO is as before.
 */
public class CommentMarkupFoTest {

	private static final String W = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

	/** The renderer's probe sets the hints the first time it runs, so it runs before any test sets its own. */
	@org.junit.BeforeClass
	public static void probeFirst() {
		FopCapabilities.get();
	}

	@After
	public void restore() {
		RendererHints.set(Collections.<String>emptySet());
	}

	/** Letter with 1in margins (or A4 for a second section), a paragraph with a comment on two words. */
	private static WordprocessingMLPackage pkg(boolean withComment, boolean secondSectionA4) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		SectPr sectPr = pkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		sectPr.getPgSz().setW(BigInteger.valueOf(12240));
		sectPr.getPgSz().setH(BigInteger.valueOf(15840));
		sectPr.getPgSz().setCode(null);
		SectPr.PgMar m = sectPr.getPgMar();
		m.setTop(BigInteger.valueOf(1440)); m.setBottom(BigInteger.valueOf(1440));
		m.setLeft(BigInteger.valueOf(1440)); m.setRight(BigInteger.valueOf(1440));
		String p = withComment
				? "<w:p " + W + "><w:r><w:t xml:space=\"preserve\">A comment on </w:t></w:r><w:commentRangeStart w:id=\"1\"/>"
						+ "<w:r><w:t>these words</w:t></w:r><w:commentRangeEnd w:id=\"1\"/><w:r><w:commentReference w:id=\"1\"/></w:r>"
						+ "<w:r><w:t xml:space=\"preserve\"> in a line.</w:t></w:r></w:p>"
				: "<w:p " + W + "><w:r><w:t>No comment here.</w:t></w:r></w:p>";
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(p));
		if (secondSectionA4) {
			SectPr first = XmlUtils.deepCopy(sectPr);
			org.docx4j.wml.P brk = Context.getWmlObjectFactory().createP();
			org.docx4j.wml.PPr ppr = Context.getWmlObjectFactory().createPPr();
			ppr.setSectPr(first);
			brk.setPPr(ppr);
			pkg.getMainDocumentPart().getContent().add(brk);
			sectPr.getPgSz().setW(BigInteger.valueOf(11906));
			sectPr.getPgSz().setH(BigInteger.valueOf(16838));
			pkg.getMainDocumentPart().addParagraphOfText("On A4.");
		}
		if (withComment) {
			CommentsPart cp = new CommentsPart();
			Object o = XmlUtils.unmarshalString("<w:comments " + W + "><w:comment w:id=\"1\" w:author=\"Alice Probe\" w:initials=\"AP\">"
					+ "<w:p><w:r><w:t>A live comment.</w:t></w:r></w:p></w:comment></w:comments>");
			cp.setJaxbElement((Comments) XmlUtils.unwrap(o));
			pkg.getMainDocumentPart().addTargetPart(cp);
		}
		return pkg;
	}

	private static String fo(FOSettings settings, WordprocessingMLPackage pkg, int flags) throws Exception {
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream os = new ByteArrayOutputStream();
		Docx4J.toFO(settings, os, flags);
		return os.toString("UTF-8");
	}

	private static FOSettings balloons() {
		FOSettings s = Docx4J.createFOSettings();
		s.setComments("balloons");
		return s;
	}

	private static String attr(String fo, String master, String name) {
		Matcher m = Pattern.compile("<(?:fo:)?simple-page-master[^>]*master-name=\"" + master + "\"[^>]*>").matcher(fo);
		if (!m.find()) return null;
		Matcher a = Pattern.compile("docx4j:" + name + "=\"([^\"]*)\"").matcher(m.group());
		return a.find() ? a.group(1) : null;
	}

	private static boolean reported(FOSettings s, String code) {
		ConversionReport r = s.getReport();
		if (r == null) return false;
		for (ConversionReport.Entry e : r.getEntries()) if (code.equals(e.getCode())) return true;
		return false;
	}

	@Test
	public void offByDefault() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		String fo = fo(Docx4J.createFOSettings(), pkg(true, false), Docx4J.FLAG_NONE);
		assertFalse(fo, fo.contains("paint-transform"));
		assertFalse(fo.contains("markup-pane"));
	}

	@Test
	public void onApacheFopNothingIsDrawnAndTheReportSaysSo() throws Exception {
		FOSettings s = balloons();
		String fo = fo(s, pkg(true, false), Docx4J.FLAG_NONE);
		assertFalse(fo, fo.contains("paint-transform"));
		assertTrue("reported", reported(s, CommentMarkup.NO_RENDERER));
	}

	@Test
	public void theScaleAndThePaneOnEveryMasterBothRoutes() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		for (int flags : new int[] { Docx4J.FLAG_EXPORT_PREFER_NONXSL, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String fo = fo(balloons(), pkg(true, false), flags);
			// Word for Windows, Letter, 1in margins: k 228/300, the content's top at 398/300in (CR-100 §3.5)
			assertEquals(fo, "0.76 0 94.56", attr(fo, "s1-simple", "paint-transform"));
			assertEquals("547.16 0.03947368 259.54 792.25", attr(fo, "s1-simple", "markup-pane"));
		}
	}

	@Test
	public void eachSectionItsOwnGeometry() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		String fo = fo(balloons(), pkg(true, true), Docx4J.FLAG_NONE);
		assertEquals("0.76 0 94.56", attr(fo, "s1-simple", "paint-transform"));
		// A4, 1in margins: 226/300, top 432px: 841.9 - 0.75333 * 841.9 - 103.68
		String a4 = attr(fo, "s2-simple", "paint-transform");
		assertTrue(fo, a4 != null && a4.startsWith("0.75333333 0 "));
		assertEquals(841.9 - (226 / 300.0) * 841.9 - 103.68, Double.parseDouble(a4.split(" ")[2]), 1e-6);
	}

	/** The mac target (CR-100 phase 5): Word for Mac's scale, content x and top: Letter, 1in margins, k 0 0 k 0.96 100.8. */
	@Test
	public void theMacTargetTakesTheMacsGeometry() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		FOSettings s = balloons();
		s.setTarget("mac");
		String fo = fo(s, pkg(true, false), Docx4J.FLAG_NONE);
		String t = attr(fo, "s1-simple", "paint-transform");
		assertTrue(fo, t != null && t.startsWith("0.74666667 0.96 "));
		assertEquals(100.8, Double.parseDouble(t.split(" ")[2]), 1e-6);
	}

	/**
	 * A run of continuous sections whose right margins differ (gold-n7's sect-continuous-narrow): Word scales a page by
	 * the section owning its first line, so the second part has page masters of its own with its scale, chosen by the
	 * content a page starts with; the sequence's own take the first part's. Without balloons a part differing only in
	 * its right margin has none, as before (CR-100 §3.5).
	 */
	@Test
	public void aContinuousRunsPartsEachTheirOwnScale() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		Docx4jProperties.setProperty(PAGE_MASTER_BY_CONTENT, "true");
		try {
			String fo = fo(balloons(), continuous(), Docx4J.FLAG_NONE);
			assertEquals(fo, "0.76 0 94.56", attr(fo, "s1-simple", "paint-transform"));
			assertEquals("72pt", attr(fo, "s1-simple", "markup-right-margin"));
			// Letter with 36pt: 218/300, the top 451px
			assertEquals(fo, "0.72666667 0 108.24", attr(fo, "s1-p2-simple", "paint-transform"));
			assertEquals("36pt", attr(fo, "s1-p2-simple", "markup-right-margin"));
			fo = fo(Docx4J.createFOSettings(), continuous(), Docx4J.FLAG_NONE);
			assertFalse(fo, fo.contains("s1-p2"));
		} finally {
			Docx4jProperties.getProperties().remove(PAGE_MASTER_BY_CONTENT);
		}
	}

	private static final String PAGE_MASTER_BY_CONTENT = "docx4j.convert.out.fo.wordLayout.pageMasterByContent";

	/** Letter, the commented paragraph at a 1in right margin, then a continuous section at 0.5in. */
	private static WordprocessingMLPackage continuous() throws Exception {
		WordprocessingMLPackage pkg = pkg(true, false);
		SectPr sectPr = pkg.getMainDocumentPart().getJaxbElement().getBody().getSectPr();
		SectPr first = XmlUtils.deepCopy(sectPr);
		org.docx4j.wml.P brk = Context.getWmlObjectFactory().createP();
		org.docx4j.wml.PPr ppr = Context.getWmlObjectFactory().createPPr();
		ppr.setSectPr(first);
		brk.setPPr(ppr);
		pkg.getMainDocumentPart().getContent().add(brk);
		SectPr.Type type = Context.getWmlObjectFactory().createSectPrType();
		type.setVal("continuous");
		sectPr.setType(type);
		sectPr.getPgMar().setRight(BigInteger.valueOf(720));
		pkg.getMainDocumentPart().addParagraphOfText("Section two, at 0.5in.");
		return pkg;
	}

	/** Word for Mac's paint grid (fork fop/CR-085): under the mac target on every master, comments or not; not under
	 *  windows, nor where the renderer lacks the capability. */
	@Test
	public void theMacTargetPaintsOnTheGrid() throws Exception {
		RendererHints.set(Arrays.asList("paint-grid"));
		FOSettings mac = Docx4J.createFOSettings();
		mac.setTarget("mac");
		String fo = fo(mac, pkg(false, true), Docx4J.FLAG_NONE);
		assertEquals(fo, "0.24pt", attr(fo, "s1-simple", "paint-grid"));
		assertEquals("0.24pt", attr(fo, "s2-simple", "paint-grid"));
		fo = fo(Docx4J.createFOSettings(), pkg(false, false), Docx4J.FLAG_NONE);
		assertFalse(fo, fo.contains("paint-grid"));
		RendererHints.set(Collections.<String>emptySet());
		mac = Docx4J.createFOSettings();
		mac.setTarget("mac");
		fo = fo(mac, pkg(false, false), Docx4J.FLAG_NONE);
		assertFalse(fo, fo.contains("paint-grid"));
	}

	@Test
	public void noneInTheAcceptedViewOrWithoutAComment() throws Exception {
		RendererHints.set(Arrays.asList("page-paint-transform"));
		FOSettings s = balloons();
		s.setView(TextView.ACCEPTED);
		String fo = fo(s, pkg(true, false), Docx4J.FLAG_NONE);
		assertFalse(fo.contains("paint-transform"));
		fo = fo(balloons(), pkg(false, false), Docx4J.FLAG_NONE);
		assertFalse(fo.contains("paint-transform"));
	}
}
