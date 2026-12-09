package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Document;
import org.junit.Test;

/**
 * A <code>w:br</code> which <b>opens</b> a paragraph takes a line of its own, as one which
 * ends it does: the paragraph's text is on its second line.
 *
 * <p>Measured (CR-001 &#xa7;4.3): after a one-line paragraph, Word's gap before the text of
 * <code>&lt;w:p&gt;&lt;w:r&gt;&lt;w:br/&gt;&lt;/w:r&gt;&lt;w:r&gt;...</code> is 25.7pt -
 * two 12.85pt lines - where docx4j's was 13.1pt, so everything below it was 12.6pt high.</p>
 *
 * <p>So it does where an anchored picture comes before it (17.3.9, WordLayoutFixups.lineBeforeLeadingBreak; bridge
 * round gold-w17, br-clear K2: Word's two lines put the next paragraph at y=111.3, docx4j's one at 95.7).  Each such
 * case is measured against the same picture followed by text and then the break, whose two lines were right
 * already: the picture's own line area is in both totals.</p>
 *
 * @since 17.1.0
 */
public class LeadingBreakLineTest extends AbstractXSLFOTest {

	private static final String W = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""
			+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";

	/** The document; RID in the body becomes a new image part's relationship id */
	private static WordprocessingMLPackage pkg(String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		if (body.contains("RID")) {
			BufferedImage img = new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB);
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			ImageIO.write(img, "png", png);
			BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png.toByteArray());
			body = body.replace("RID", part.getSourceRelationships().get(0).getId());
		}
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + W + "><w:body>" + body + "</w:body></w:document>"));
		return pkg;
	}

	/** The height of the lines the flow produced, in millipoints.  A w:br is an
	 *  fo:block of no height, which FOP counts as a line but which draws none; only
	 *  the total tells whether Word's line is there. */
	private static int lineHeight(org.w3c.dom.Document areaTree) {
		org.w3c.dom.NodeList las = areaTree.getElementsByTagName("lineArea");
		int total = 0;
		for (int i = 0; i < las.getLength(); i++) {
			String bpda = ((org.w3c.dom.Element) las.item(i)).getAttribute("bpda");
			if (bpda.length() > 0) total += Integer.parseInt(bpda.trim());
		}
		return total;
	}

	private static final String BR = "<w:r><w:br/></w:r>";

	/** A square-wrapped picture, 100 x 50pt, anchored at the paragraph's top */
	private static final String ANCHOR = "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\""
			+ " simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
			+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
			+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>"
			+ "<wp:extent cx=\"1270000\" cy=\"635000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
			+ "<wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"1\" name=\"Picture 1\"/><wp:cNvGraphicFramePr/>"
			+ "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:pic>"
			+ "<pic:nvPicPr><pic:cNvPr id=\"1\" name=\"p.png\"/><pic:cNvPicPr/></pic:nvPicPr>"
			+ "<pic:blipFill><a:blip r:embed=\"RID\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
			+ "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1270000\" cy=\"635000\"/></a:xfrm>"
			+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic>"
			+ "</wp:anchor></w:drawing></w:r>";

	private void check(int flags) throws Exception {

		int plain = lineHeight(areaTree(pkg(
				"<w:p><w:r><w:t>first</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:t>second</w:t></w:r></w:p>"), flags));

		int leadingBreak = lineHeight(areaTree(pkg(
				"<w:p><w:r><w:t>first</w:t></w:r></w:p>"
				+ "<w:p><w:r><w:br/></w:r><w:r><w:t>second</w:t></w:r></w:p>"), flags));

		assertEquals("a leading w:br takes a line of its own",
				plain + plain / 2, leadingBreak);   // two lines become three
	}

	/** The picture, then the break, then text: the break's line as where text comes first */
	private void checkAfterPicture(int flags) throws Exception {
		int textFirst = lineHeight(areaTree(pkg(
				"<w:p>" + ANCHOR + "<w:r><w:t>a</w:t></w:r>" + BR + "<w:r><w:t>second</w:t></w:r></w:p>"), flags));
		int pictureOnly = lineHeight(areaTree(pkg(
				"<w:p>" + ANCHOR + BR + "<w:r><w:t>second</w:t></w:r></w:p>"), flags));
		assertEquals("a w:br after only an anchored picture takes a line of its own", textFirst, pictureOnly);
	}

	/** gold-w17 K2's shape: the picture, then a break ending the paragraph (two lines in Word) */
	private void checkTrailingAfterPicture(int flags) throws Exception {
		int textFirst = lineHeight(areaTree(pkg(
				"<w:p>" + ANCHOR + "<w:r><w:t>a</w:t></w:r>" + BR + "</w:p>"), flags));
		int pictureOnly = lineHeight(areaTree(pkg("<w:p>" + ANCHOR + BR + "</w:p>"), flags));
		assertEquals("a paragraph of an anchored picture and a w:br has two lines", textFirst, pictureOnly);
	}

	/** Without the fixup FOP gives the picture-then-break paragraph a line less: what the cases above measure */
	@Test
	public void withoutTheFixupTheLineIsLost() throws Exception {
		String key = "docx4j.convert.out.fo.wordLayout.lineBeforeLeadingBreak";
		org.docx4j.Docx4jProperties.setProperty(key, "false");
		try {
			for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
				int textFirst = lineHeight(areaTree(pkg(
						"<w:p>" + ANCHOR + "<w:r><w:t>a</w:t></w:r>" + BR + "<w:r><w:t>second</w:t></w:r></w:p>"), flags));
				int pictureOnly = lineHeight(areaTree(pkg(
						"<w:p>" + ANCHOR + BR + "<w:r><w:t>second</w:t></w:r></w:p>"), flags));
				org.junit.Assert.assertTrue("flags " + flags + ": " + pictureOnly + " < " + textFirst, pictureOnly < textFirst);
			}
		} finally {
			org.docx4j.Docx4jProperties.setProperty(key, "true");
		}
	}

	@Test
	public void visitorPathway() throws Exception {
		check(Docx4J.FLAG_NONE);
	}

	@Test
	public void xsltPathway() throws Exception {
		check(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void afterPictureVisitorPathway() throws Exception {
		checkAfterPicture(Docx4J.FLAG_NONE);
	}

	@Test
	public void afterPictureXsltPathway() throws Exception {
		checkAfterPicture(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	@Test
	public void trailingAfterPictureVisitorPathway() throws Exception {
		checkTrailingAfterPicture(Docx4J.FLAG_NONE);
	}

	@Test
	public void trailingAfterPictureXsltPathway() throws Exception {
		checkTrailingAfterPicture(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}
}
