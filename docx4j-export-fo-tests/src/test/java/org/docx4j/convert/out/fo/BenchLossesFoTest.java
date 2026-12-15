/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  docx4j is licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Three causes found in the neurotic_docx_bench convert_1000 losses (17.3.9, 2026-12-13), each as the FO they
 * concern: a table's own border no longer written on the table in the collapsed model (the cells carry it, theirs
 * overriding it); a page-positioned picture's holder kept with its paragraph's first line; the paragraph's auto
 * multiple stated on the block for the line manager. Both pathways.
 */
public class BenchLossesFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" "
			+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" "
			+ "xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String DOCX4J = "http://docx4j.org/fop/word-layout";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };

	private static org.w3c.dom.Document fo(WordprocessingMLPackage pkg, String body, int flags) throws Exception {
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + NS + "><w:body>" + body
				+ "<w:sectPr><w:pgSz w:w=\"12240\" w:h=\"15840\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(settings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		return fo(WordprocessingMLPackage.createPackage(), body, flags);
	}

	private static Element first(org.w3c.dom.Document doc, String local) {
		NodeList l = doc.getElementsByTagNameNS(FO, local);
		assertTrue("an fo:" + local, l.getLength() > 0);
		return (Element) l.item(0);
	}

	// ------------------------------------------------------------------ a table's own border

	private static final String SINGLE = "w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"auto\"";
	private static final String DOUBLE = "w:val=\"double\" w:sz=\"6\" w:space=\"0\" w:color=\"auto\"";

	private static String cell(String borders, String text) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/>" + borders + "</w:tcPr><w:p><w:r><w:t>" + text
				+ "</w:t></w:r></w:p></w:tc>";
	}

	private static String table(String tblPrExtra, String tblBorders, String rows, int cols) {
		StringBuilder grid = new StringBuilder("<w:tblGrid>");
		for (int i = 0; i < cols; i++) grid.append("<w:gridCol w:w=\"3000\"/>");
		return "<w:tbl><w:tblPr><w:tblW w:w=\"" + 3000 * cols + "\" w:type=\"dxa\"/>" + tblPrExtra + tblBorders
				+ "<w:tblLayout w:type=\"fixed\"/></w:tblPr>" + grid + "</w:tblGrid>" + rows + "</w:tbl><w:p/>";
	}

	/** f7bf118807's shape: the table's border double on its four sides, every cell's single on all of its own */
	@Test
	public void theCellsBorderNotTheTablesOnTheTablesEdge() throws Exception {
		String tc = "<w:tcBorders><w:top " + SINGLE + "/><w:left " + SINGLE + "/><w:bottom " + SINGLE + "/><w:right "
				+ SINGLE + "/></w:tcBorders>";
		String body = table("", "<w:tblBorders><w:top " + DOUBLE + "/><w:left " + DOUBLE + "/><w:bottom " + DOUBLE
				+ "/><w:right " + DOUBLE + "/></w:tblBorders>",
				"<w:tr>" + cell(tc, "a") + cell(tc, "b") + "</w:tr><w:tr>" + cell(tc, "c") + cell(tc, "d") + "</w:tr>", 2);
		for (int route : ROUTES) {
			org.w3c.dom.Document doc = fo(body, route);
			Element table = first(doc, "table");
			for (String side : new String[] { "top", "bottom", "left", "right" }) {
				String style = table.getAttribute("border-" + side + "-style");
				assertTrue("route " + route + ": no " + side + " border on the table, " + style,
						style.length() == 0 || "none".equals(style));
			}
			NodeList cells = doc.getElementsByTagNameNS(FO, "table-cell");
			assertEquals(4, cells.getLength());
			for (int i = 0; i < cells.getLength(); i++) {
				Element c = (Element) cells.item(i);
				for (String side : new String[] { "top", "bottom", "left", "right" }) {
					assertEquals("route " + route + " cell " + i + " " + side, "solid", c.getAttribute("border-" + side + "-style"));
				}
			}
		}
	}

	/** Where a cell states nothing for an edge, the table's border is still drawn there, now from the cell */
	@Test
	public void theTablesBorderStillOnCellsThatStateNone() throws Exception {
		String body = table("", "<w:tblBorders><w:top " + DOUBLE + "/><w:left " + DOUBLE + "/><w:bottom " + DOUBLE
				+ "/><w:right " + DOUBLE + "/><w:insideH " + SINGLE + "/><w:insideV " + SINGLE + "/></w:tblBorders>",
				"<w:tr>" + cell("", "a") + cell("", "b") + "</w:tr><w:tr>" + cell("", "c") + cell("", "d") + "</w:tr>", 2);
		for (int route : ROUTES) {
			org.w3c.dom.Document doc = fo(body, route);
			NodeList cells = doc.getElementsByTagNameNS(FO, "table-cell");
			Element a = (Element) cells.item(0), d = (Element) cells.item(3);
			assertEquals("route " + route, "double", a.getAttribute("border-top-style"));
			assertEquals("route " + route, "double", a.getAttribute("border-left-style"));
			assertEquals("route " + route, "solid", a.getAttribute("border-right-style"));
			assertEquals("route " + route, "double", d.getAttribute("border-bottom-style"));
			assertEquals("route " + route, "double", d.getAttribute("border-right-style"));
			assertEquals("route " + route, "solid", d.getAttribute("border-top-style"));
		}
	}

	/** A row that starts one grid column in (w:gridBefore): its first cell is the row's outermost, and takes the
	 *  table's left border, not insideV, now that the table itself draws none */
	@Test
	public void aRowsFirstRealCellTakesTheLeftBorder() throws Exception {
		String thick = "w:val=\"single\" w:sz=\"18\" w:space=\"0\" w:color=\"auto\"";
		String body = table("", "<w:tblBorders><w:top " + thick + "/><w:left " + thick + "/><w:bottom " + thick
				+ "/><w:right " + thick + "/><w:insideH " + SINGLE + "/><w:insideV " + SINGLE + "/></w:tblBorders>",
				"<w:tr>" + cell("", "a") + cell("", "b") + cell("", "c") + "</w:tr>"
				+ "<w:tr><w:trPr><w:gridBefore w:val=\"1\"/><w:wBefore w:w=\"3000\" w:type=\"dxa\"/></w:trPr>"
				+ cell("", "d") + cell("", "e") + "</w:tr>", 3);
		for (int route : ROUTES) {
			org.w3c.dom.Document doc = fo(body, route);
			Element d = null;
			NodeList cells = doc.getElementsByTagNameNS(FO, "table-cell");
			for (int i = 0; i < cells.getLength(); i++) {
				if ("d".equals(cells.item(i).getTextContent().trim())) d = (Element) cells.item(i);
			}
			assertNotNull(d);
			assertEquals("route " + route, "2.25pt", d.getAttribute("border-left-width"));
		}
	}

	/** The separate model keeps the table's border: it is the frame outside the spaced cells */
	@Test
	public void theSeparateModelKeepsTheTablesBorder() throws Exception {
		String body = table("<w:tblCellSpacing w:w=\"40\" w:type=\"dxa\"/>", "<w:tblBorders><w:top " + DOUBLE
				+ "/><w:left " + DOUBLE + "/><w:bottom " + DOUBLE + "/><w:right " + DOUBLE + "/></w:tblBorders>",
				"<w:tr>" + cell("", "a") + cell("", "b") + "</w:tr>", 2);
		for (int route : ROUTES) {
			Element table = first(fo(body, route), "table");
			assertEquals("route " + route, "double", table.getAttribute("border-top-style"));
		}
	}

	// ------------------------------------------------------------------ the paragraph's auto multiple

	private static String para(String spacing, String runs) {
		return "<w:p><w:pPr>" + spacing + "</w:pPr>" + runs + "</w:p>";
	}

	private static String run(String rPr, String text) {
		return "<w:r><w:rPr><w:rFonts w:ascii=\"Carlito\" w:hAnsi=\"Carlito\"/><w:sz w:val=\"22\"/>" + rPr
				+ "</w:rPr><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static Element blockWith(org.w3c.dom.Document doc, String text) {
		NodeList blocks = doc.getElementsByTagNameNS(FO, "block");
		Element found = null;
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			if (b.getTextContent().contains(text)) found = b; // the innermost
		}
		assertNotNull(text, found);
		return found;
	}

	/** c5b63f5273's shape: a 1.15 paragraph most of whose text is superscript.  The multiple is the paragraph's,
	 *  whichever run the block takes its size from */
	@Test
	public void theParagraphsMultipleOnTheBlock() throws Exception {
		WordLayoutOn.assume();
		String body = para("<w:spacing w:after=\"200\" w:line=\"276\" w:lineRule=\"auto\"/>",
				run("", "Plain ") + run("<w:vertAlign w:val=\"superscript\"/>", "superscript is most of this paragraph"))
				+ para("<w:spacing w:line=\"240\" w:lineRule=\"auto\"/>", run("", "Single."))
				+ para("<w:spacing w:line=\"360\" w:lineRule=\"exact\"/>", run("", "Exact."))
				+ para("<w:spacing w:line=\"216\" w:lineRule=\"auto\"/>", run("", "Tight."));
		for (int route : ROUTES) {
			org.w3c.dom.Document doc = fo(body, route);
			assertEquals("route " + route, "1.15", blockWith(doc, "superscript is most").getAttributeNS(DOCX4J, "line-multiple"));
			assertEquals("route " + route, "1", blockWith(doc, "Single.").getAttributeNS(DOCX4J, "line-multiple"));
			assertEquals("route " + route, "", blockWith(doc, "Exact.").getAttributeNS(DOCX4J, "line-multiple"));
			// below 1 the block's line-height is its box already: stated as 1
			assertEquals("route " + route, "1", blockWith(doc, "Tight.").getAttributeNS(DOCX4J, "line-multiple"));
		}
	}

	// ------------------------------------------------------------------ a page-positioned picture

	/** 30aaf19677's shape: a picture square-wrapped, aligned to the margin's top.  Its holder goes with the
	 *  paragraph's first line */
	@Test
	public void aPagePositionedPicturesHolderKeepsWithItsParagraph() throws Exception {
		WordLayoutOn.assume();
		for (int route : ROUTES) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(20, 20, java.awt.image.BufferedImage.TYPE_INT_RGB);
			ByteArrayOutputStream png = new ByteArrayOutputStream();
			javax.imageio.ImageIO.write(img, "png", png);
			BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png.toByteArray());
			String rId = part.getSourceRelationships().get(0).getId();
			String anchor = "<w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\" "
					+ "relativeHeight=\"251658240\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
					+ "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"margin\"><wp:align>left</wp:align></wp:positionH>"
					+ "<wp:positionV relativeFrom=\"margin\"><wp:align>top</wp:align></wp:positionV>"
					+ "<wp:extent cx=\"1270000\" cy=\"1270000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
					+ "<wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"1\" name=\"Picture 1\"/><wp:cNvGraphicFramePr/>"
					+ "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:pic>"
					+ "<pic:nvPicPr><pic:cNvPr id=\"1\" name=\"p.png\"/><pic:cNvPicPr/></pic:nvPicPr>"
					+ "<pic:blipFill><a:blip r:embed=\"" + rId + "\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
					+ "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1270000\" cy=\"1270000\"/></a:xfrm>"
					+ "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic>"
					+ "</wp:anchor></w:drawing></w:r>";
			org.w3c.dom.Document doc = fo(pkg, "<w:p>" + anchor + "<w:r><w:t>Dit bouwt druk op.</w:t></w:r></w:p>", route);
			Element fixed = null;
			NodeList containers = doc.getElementsByTagNameNS(FO, "block-container");
			for (int i = 0; i < containers.getLength(); i++) {
				Element e = (Element) containers.item(i);
				if ("fixed".equals(e.getAttribute("absolute-position"))) fixed = e;
			}
			assertNotNull("route " + route + ": a page-positioned container", fixed);
			Element holder = (Element) fixed.getParentNode();
			assertEquals("route " + route, "always", holder.getAttribute("keep-with-next.within-page"));
			assertEquals("route " + route, "always", holder.getAttribute("keep-with-next.within-column"));
		}
	}
}
