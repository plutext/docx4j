/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.model.images;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.docx4j.XmlUtils;
import org.docx4j.dml.wordprocessingDrawing.Anchor;
import org.docx4j.finders.ClassFinder;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;

/**
 * Where and how big Word draws an anchored drawing where that isn't its stored offset and extent: a wrapped one past
 * the paper's right edge moved onto it (rounds phase1b and sizes1), a relative size ({@code wp14:sizeRelH},
 * {@code sizeRelV}) as a share of its box (round sizes1), and that share read whether written as thousandths of a
 * percent, as Word writes it, or as a percentage, as some other producers do (corpus ndb badc3ff7cc).
 */
public class ShapeSizeAndPlaceTest {

	private static final double A4_W = 595.3;

	@Test
	public void aWrappedBoxPastThePaperIsMovedLeftOntoIt() {
		// the round phase1b: from 72 on A4, 500, 543.3, 573.3, 610 and 793 wide drawn from 72, 52, 22, 0 and 0
		double[][] widths = { { 500, 0 }, { 543.3, -20 }, { 573.3, -50 }, { 610, -72 }, { 793, -72 } };
		for (double[] c : widths) {
			assertEquals("square, " + c[0] + " wide", c[1], WordXmlPictureE20.ontoThePaper("square", 0, c[0], 0, 0, 72, A4_W), 0.01);
			assertEquals("top and bottom", c[1], WordXmlPictureE20.ontoThePaper("topAndBottom", 0, c[0], 0, 0, 72, A4_W), 0.01);
			assertEquals("not wrapped: where it is placed", 0, WordXmlPictureE20.ontoThePaper("none", 0, c[0], 0, 0, 72, A4_W), 0.01);
		}
		// its effect extent on the paper too (fz263: 20 at its right, from 32)
		assertEquals(-40, WordXmlPictureE20.ontoThePaper("square", 0, 543.3, 0, 20, 72, A4_W), 0.01);
		// one placed further left stays (no rule moves it right)
		assertEquals(-100, WordXmlPictureE20.ontoThePaper("square", -100, 793, 0, 0, 72, A4_W), 0.01);
	}

	private static PageDimensions a4() {
		PageDimensions pd = new PageDimensions();
		pd.getPgSz().setW(BigInteger.valueOf(11906));
		pd.getPgSz().setH(BigInteger.valueOf(16838));
		pd.setMargins(org.docx4j.model.structure.MarginsWellKnown.NORMAL);
		return pd;
	}

	private static Anchor anchor(String rel) throws Exception {
		return (Anchor) XmlUtils.unwrap(XmlUtils.unmarshalString("<wp:anchor"
				+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
				+ " xmlns:wp14=\"http://schemas.microsoft.com/office/word/2010/wordprocessingDrawing\""
				+ " distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\""
				+ " locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"1905000\" cy=\"1270000\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"Box\"/>" + rel
				+ "</wp:anchor>"));
	}

	private static String relH(String from, String pct) {
		return "<wp14:sizeRelH relativeFrom=\"" + from + "\"><wp14:pctWidth>" + pct + "</wp14:pctWidth></wp14:sizeRelH>";
	}

	private static String relV(String from, String pct) {
		return "<wp14:sizeRelV relativeFrom=\"" + from + "\"><wp14:pctHeight>" + pct + "</wp14:pctHeight></wp14:sizeRelV>";
	}

	@Test
	public void aRelativeSizeIsAShareOfItsBox() throws Exception {
		// A4 with 72pt margins (the round sizes1's page); NORMAL's margins are 1440 twips at every side
		PageDimensions pd = a4();
		double[] s = WordXmlPictureE20.relativeSize(anchor(relH("margin", "40000")), pd);
		assertEquals("40% of the margin box (451.3)", 180.52, s[0], 0.01);
		assertTrue("no height given", Double.isNaN(s[1]));
		assertEquals("40% of the page", 238.12, WordXmlPictureE20.relativeSize(anchor(relH("page", "40000")), pd)[0], 0.01);
		for (String m : new String[] { "leftMargin", "rightMargin", "insideMargin", "outsideMargin" }) {
			assertEquals(m, 36, WordXmlPictureE20.relativeSize(anchor(relH(m, "50000")), pd)[0], 0.01);
		}
		s = WordXmlPictureE20.relativeSize(anchor(relV("margin", "20000")), pd);
		assertTrue("no width given", Double.isNaN(s[0]));
		assertEquals("20% of the margin box's height (697.9)", 139.58, s[1], 0.01);
		assertEquals("20% of the page's", 168.38, WordXmlPictureE20.relativeSize(anchor(relV("page", "20000")), pd)[1], 0.01);
		for (String m : new String[] { "topMargin", "bottomMargin", "insideMargin", "outsideMargin" }) {
			assertEquals(m, 36, WordXmlPictureE20.relativeSize(anchor(relV(m, "50000")), pd)[1], 0.01);
		}
		// 0, the form Word writes for a shape of a fixed size, and none: the stored extent
		assertNull(WordXmlPictureE20.relativeSize(anchor(relH("page", "0") + relV("page", "0")), pd));
		assertNull(WordXmlPictureE20.relativeSize(anchor(""), pd));
	}

	/** A docx of one paragraph holding a text box whose relative size is written as percentages (badc3ff7cc's) */
	private static byte[] docx() throws Exception {
		String doc = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
				+ "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
				+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
				+ " xmlns:wp14=\"http://schemas.microsoft.com/office/word/2010/wordprocessingDrawing\""
				+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
				+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><w:body><w:p><w:r>"
				+ "<w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\""
				+ " behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"column\"><wp:align>center</wp:align></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"2360930\" cy=\"1404620\"/><wp:wrapSquare wrapText=\"bothSides\"/>"
				+ "<wp:docPr id=\"1\" name=\"Text Box 1\"/><a:graphic><a:graphicData"
				+ " uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp>"
				+ "<wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"2360930\" cy=\"1404620\"/>"
				+ "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></wps:spPr><wps:txbx><w:txbxContent><w:p><w:r>"
				+ "<w:t>Here is a text box.</w:t></w:r></w:p></w:txbxContent></wps:txbx><wps:bodyPr><a:spAutoFit/></wps:bodyPr>"
				+ "</wps:wsp></a:graphicData></a:graphic>" + relH("margin", "40%") + relV("margin", "20%")
				+ "</wp:anchor></w:drawing></w:r></w:p><w:sectPr/></w:body></w:document>";
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
			entry(zip, "[Content_Types].xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
					+ "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
					+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
					+ "<Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\""
					+ " ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
			entry(zip, "_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
					+ "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship"
					+ " Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\""
					+ " Target=\"word/document.xml\"/></Relationships>");
			entry(zip, "word/document.xml", doc);
		}
		return bytes.toByteArray();
	}

	private static void entry(ZipOutputStream zip, String name, String xml) throws Exception {
		zip.putNextEntry(new ZipEntry(name));
		zip.write(xml.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	@Test
	public void aShareWrittenAsAPercentageIsRead() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new ByteArrayInputStream(docx()));
		ClassFinder finder = new ClassFinder(Anchor.class);
		new org.docx4j.TraversalUtil(pkg.getMainDocumentPart().getContent(), finder);
		assertEquals("the text box", 1, finder.results.size());
		Anchor a = (Anchor) finder.results.get(0);
		assertEquals("40% as Word writes it in transitional: 40000", 40000, a.getSizeRelH().getPctWidth());
		assertEquals("20%", 20000, a.getSizeRelV().getPctHeight());
	}
}
