/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Two floating tables in a table cell, A text-anchored with no offsets and then B at the right (tblpXSpec right), are
 * set side by side at the cell's top, as Word sets them whatever B's tblpYSpec (round celltable2, Word for Mac, fz331 to
 * fz339; bench 689964b1d8): one row of a layout table of three columns, A's, the gap and B's, the empty paragraph after
 * them in the gap.  B alone, or B not at the right, as before (17.3.9, fop/CR-103 decision 4's trial).
 */
public class CellTablePairFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String MEASURED = "docx4j.convert.out.fo.measuredRegionExtents";

	@After
	public void reset() {
		Docx4jProperties.getProperties().remove(MEASURED);
	}

	/** A floating table 197.25 wide holding `text`, its w:tblpPr `tblpPr`, its one cell shaded `fill`. */
	private static String floating(String tblpPr, String fill, String text) {
		return "<w:tbl><w:tblPr>" + tblpPr + "<w:tblW w:w=\"3945\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"3945\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w=\"3945\" w:type=\"dxa\"/>"
				+ "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"" + fill + "\"/></w:tcPr><w:p><w:r><w:t>" + text
				+ "</w:t></w:r></w:p></w:tc></w:tr></w:tbl>";
	}

	private static final String A = floating("<w:tblpPr w:vertAnchor=\"text\"/>", "BDD7EE", "Alpha");
	private static final String B = floating("<w:tblpPr w:vertAnchor=\"text\" w:tblpXSpec=\"right\" w:tblpYSpec=\"center\"/>",
			"F8CBAD", "Bravo");
	/** B centred, not at the right (and so not joined to A, as one with A's w:tblpPr would be) */
	private static final String B_CENTRE = floating("<w:tblpPr w:vertAnchor=\"text\" w:tblpXSpec=\"center\"/>", "F8CBAD",
			"Bravo");

	/** 'Before the table.', a one-column table 451.3 wide whose cell holds `cell`, 'After the table.' */
	private static String outer(String cell) {
		return "<w:p><w:r><w:t>Before the table.</w:t></w:r></w:p><w:tbl><w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/>"
				+ "<w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid><w:tr><w:tc>"
				+ "<w:tcPr><w:tcW w:w=\"9026\" w:type=\"dxa\"/></w:tcPr>" + cell + "</w:tc></w:tr></w:tbl>"
				+ "<w:p><w:r><w:t>After the table.</w:t></w:r></w:p>";
	}

	private static final String EMPTY = "<w:p/>";

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true");
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ body + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\""
				+ " w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\"/></w:sectPr></w:body></w:document>"));
		pkg.getMainDocumentPart().getDocumentSettingsPart(true).setCompatibilityMode(15);
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	/** The fo:table whose first cell's text is `text`. */
	private static Element table(org.w3c.dom.Document doc, String text) {
		NodeList all = doc.getElementsByTagNameNS(FO, "table");
		for (int i = 0; i < all.getLength(); i++) {
			Element t = (Element) all.item(i);
			NodeList cells = t.getElementsByTagNameNS(FO, "table-cell");
			if (cells.getLength() == 1 && cells.item(0).getTextContent().trim().equals(text)) return t;
		}
		return null;
	}

	private static Element ancestor(Node n, String name) {
		for (Node p = n.getParentNode(); p != null; p = p.getParentNode()) {
			if (p instanceof Element && FO.equals(p.getNamespaceURI()) && name.equals(p.getLocalName())) return (Element) p;
		}
		return null;
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	@Test
	public void aPairIsSetSideBySide() throws Exception {
		for (int flags : ROUTES) {
			org.w3c.dom.Document doc = fo(outer(A + B + EMPTY), flags);
			Element a = table(doc, "Alpha"), b = table(doc, "Bravo");
			assertNotNull(route(flags), a);
			assertNotNull(route(flags), b);
			Element rowA = ancestor(a, "table-row"), rowB = ancestor(b, "table-row");
			assertSame(route(flags) + ": one row holds both", rowA, rowB);
			Element layout = ancestor(rowA, "table");
			java.util.List<Element> columns = new java.util.ArrayList<Element>();
			for (Node n = layout.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element && "table-column".equals(n.getLocalName())) columns.add((Element) n);
			}
			assertEquals(route(flags), 3, columns.size());
			assertEquals(route(flags), "197.25pt", columns.get(2).getAttribute("column-width"));
			assertEquals(route(flags), "0pt", b.getAttribute("start-indent"));
			// three cells, A's, the gap holding the empty paragraph, B's
			java.util.List<Element> cells = new java.util.ArrayList<Element>();
			for (Node n = rowA.getFirstChild(); n != null; n = n.getNextSibling()) {
				if (n instanceof Element && "table-cell".equals(n.getLocalName())) cells.add((Element) n);
			}
			assertEquals(route(flags), 3, cells.size());
			assertSame(route(flags), cells.get(0), ancestor(a, "table-cell"));
			assertEquals(route(flags), "", cells.get(1).getTextContent().trim());
			assertNotNull(route(flags), cells.get(1).getElementsByTagNameNS(FO, "block").item(0));
		}
	}

	@Test
	public void bAloneAsBefore() throws Exception {
		for (int flags : ROUTES) {
			org.w3c.dom.Document doc = fo(outer(B + EMPTY), flags);
			Element b = table(doc, "Bravo");
			assertNotNull(route(flags), b);
			// in the outer cell itself, no layout table round it
			assertNull(route(flags), ancestor(ancestor(b, "table-cell"), "table-cell"));
		}
	}

	@Test
	public void notWhereBIsNotAtTheRight() throws Exception {
		for (int flags : ROUTES) {
			org.w3c.dom.Document doc = fo(outer(A + B_CENTRE + EMPTY), flags);
			Element a = table(doc, "Alpha"), b = table(doc, "Bravo");
			assertNotNull(route(flags), a);
			assertNotNull(route(flags), b);
			// each its own table in the outer cell, not one layout row
			Element cellA = ancestor(a, "table-cell"), cellB = ancestor(b, "table-cell");
			assertSame(route(flags), cellA, cellB);
			assertNull(route(flags), ancestor(cellA, "table-cell"));
		}
	}
}
