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
package org.docx4j.jaxb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Text;
import org.junit.Test;

/**
 * CR-089 phase 9 (round 6's AR, and the CR's U19 and U20): {@code xsi:nil} is hidden from JAXB as a part is read, on
 * every element, as Word ignores it.  The cases are Word round cr089-nil1's (n00 to n09: the attribute on one element
 * that still holds its content, a marker in that content; each of Word's PDFs and saves the control's) and the xn
 * probes' (a {@code w:t} empty or holding text).  Each route a part is read by: StAX (the default), the binder (eager),
 * the mc preprocessor, and a caller's DOM (left as it was).
 */
public class XsiNilTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String NS = "xmlns:w=\"" + W + "\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" "
			+ "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"";
	private static final String NIL = " xsi:nil=\"true\"";
	private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
	private static final String CTP = "application/vnd.openxmlformats-officedocument.wordprocessingml.";
	private static final String RELT = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/";

	private static final String[] NILS = {null, "p", "r", "sdt", "tbl", "tr", "tc", "style", "comment", "hdr", "t"};

	@Test
	public void everyElementReadsAsWithoutTheMark() throws Exception {
		for (String nil : NILS) assertCase(nil, load(docx(nil, "")), "StAX");
	}

	@Test
	public void theBinderRoute() throws Exception {
		String key = "docx4j.openpackaging.parts.JaxbXmlPartXPathAware.binder.eager.MainDocumentPart";
		boolean before = Docx4jProperties.getProperty(key, false);
		Docx4jProperties.setProperty(key, true);
		try {
			for (String nil : NILS) {
				WordprocessingMLPackage pkg = load(docx(nil, ""));
				assertCase(nil, pkg, "binder");
				assertNotNull("a binder", pkg.getMainDocumentPart().getBinder());
			}
		} finally {
			Docx4jProperties.setProperty(key, before);
		}
	}

	@Test
	public void theMcPreprocessorRoute() throws Exception {
		String key = "docx4j.jaxb.preprocess.always";
		String before = Docx4jProperties.getProperty(key);
		Docx4jProperties.setProperty(key, "MainDocumentPart,StyleDefinitionsPart,CommentsPart,HeaderPart");
		try {
			for (String nil : NILS) assertCase(nil, load(docx(nil, "")), "mc preprocessor");
		} finally {
			if (before == null) Docx4jProperties.getProperties().remove(key); else Docx4jProperties.setProperty(key, before);
		}
	}

	/**
	 * A caller's DOM: read as without the mark.  An XPath-aware part's binder takes the DOM as its own, as it takes
	 * McBranchSdt's renaming, so the mark is gone from it, as from the JAXB tree; a plain part's unmarshal of a DOM puts
	 * the mark back after ({@link XsiNil#restore}).
	 */
	@Test
	public void aCallersDom() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		MainDocumentPart mdp = pkg.getMainDocumentPart();
		org.w3c.dom.Document dom = parse(documentXml("D", "t", ""));
		assertEquals(1, count(dom, "nil"));
		mdp.unmarshal(dom.getDocumentElement());
		String text = text(mdp);
		assertTrue(text, text.contains("D_TTEXT a text"));
		assertEquals("the binder's DOM, as its tree", 0, count(dom, "nil"));

		org.w3c.dom.Document again = parse(documentXml("D", "tbl", ""));
		List<XsiNil.Removed> removed = XsiNil.strip(again);
		assertEquals(1, removed.size());
		assertEquals(0, count(again, "nil"));
		XsiNil.restore(removed);
		assertEquals(1, count(again, "nil"));
		assertEquals("true", ((org.w3c.dom.Element) again.getElementsByTagNameNS(W, "tbl").item(0)).getAttributeNS(XsiNil.XSI_NS, "nil"));
	}

	private static org.w3c.dom.Document parse(String xml) throws Exception {
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
	}

	/** Apache POI's {@code <w:t xsi:nil="true"/>} (round 6's AR): an empty text, as Word reads it (U19), not null */
	@Test
	public void anEmptyNilTextIsAnEmptyText() throws Exception {
		String body = "<w:p><w:r><w:t xml:space=\"preserve\">BEFORE </w:t></w:r><w:r><w:t xsi:nil=\"true\"/></w:r>"
				+ "<w:r><w:t xml:space=\"preserve\"> AFTER</w:t></w:r></w:p>";
		WordprocessingMLPackage pkg = load(docx(null, body));
		org.docx4j.wml.P p = null;
		for (Object o : pkg.getMainDocumentPart().getContent()) {
			if (o instanceof org.docx4j.wml.P && XmlUtils.marshaltoString(o).contains("BEFORE")) p = (org.docx4j.wml.P) o;
		}
		assertNotNull(p);
		int nulls = 0, empties = 0;
		for (Object o : p.getContent()) {
			if (!(o instanceof org.docx4j.wml.R)) continue;
			for (Object rc : ((org.docx4j.wml.R) o).getContent()) {
				if (!(rc instanceof JAXBElement)) continue;
				JAXBElement<?> j = (JAXBElement<?>) rc;
				if (j.isNil() || j.getValue() == null) nulls++;
				else if (j.getValue() instanceof Text && (((Text) j.getValue()).getValue() == null || ((Text) j.getValue()).getValue().isEmpty())) empties++;
			}
		}
		assertEquals("no text of null", 0, nulls);
		assertEquals("the empty text", 1, empties);
	}

	// ---------------------------------------------------------------------------------------------------------------

	private static void assertCase(String nil, WordprocessingMLPackage pkg, String route) throws Exception {
		String c = nil == null ? "N00" : "N" + nil.toUpperCase();
		String where = route + ", xsi:nil on " + (nil == null ? "nothing" : nil) + ": ";
		String body = text(pkg.getMainDocumentPart());
		for (String marker : new String[] {"_FIRST", "_PTEXT", "_RBEFORE", "_RTEXT", "_RAFTER", "_SDTTEXT", "_TBLTEXT", "_CELL12",
				"_TRTEXT", "_ROW2B", "_TCTEXT", "_STYLETEXT", "_COMMENTED", "_TTEXT", "_LAST"}) {
			assertTrue(where + c + marker + " in " + body, body.contains(c + marker));
		}
		String styles = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement());
		assertTrue(where + "the style and its bold: " + styles, styles.contains("NilStyle") && styles.contains("<w:b/>"));
		String comments = XmlUtils.marshaltoString(pkg.getMainDocumentPart().getCommentsPart().getJaxbElement());
		assertTrue(where + "the comment's text", comments.contains(c + "_COMMENTTEXT"));
		JaxbXmlPart<?> header = (JaxbXmlPart<?>) pkg.getMainDocumentPart().getRelationshipsPart().getPart("rId2");
		assertTrue(where + "the header's text", XmlUtils.marshaltoString(header.getJaxbElement()).contains(c + "_HEADERTEXT"));
		// a save writes no xsi:nil, as Word's doesn't
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.save(pkg, out);
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
			for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
				String xml = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
				assertFalse(where + e.getName() + " saved with xsi:nil", xml.contains(":nil="));
			}
		}
	}

	private static String text(MainDocumentPart mdp) {
		return XmlUtils.marshaltoString(mdp.getJaxbElement());
	}

	private static int count(org.w3c.dom.Document dom, String local) {
		int n = 0;
		org.w3c.dom.NodeList all = dom.getElementsByTagNameNS("*", "*");
		for (int i = 0; i < all.getLength(); i++) {
			if (((org.w3c.dom.Element) all.item(i)).hasAttributeNS(XsiNil.XSI_NS, local)) n++;
		}
		return n;
	}

	private static WordprocessingMLPackage load(byte[] docx) throws Exception {
		return WordprocessingMLPackage.load(new ByteArrayInputStream(docx));
	}

	/** Round cr089-nil1's document, xsi:nil on the element named (null: the control), and more body after */
	private static String documentXml(String c, String nil, String more) {
		String tc1 = tc(c + "_TBLTEXT a table", false, c), tc2 = tc(c + "_CELL12", false, c);
		String tblPr = "<w:tblPr><w:tblW w:w=\"6000\" w:type=\"dxa\"/></w:tblPr>";
		String grid = "<w:tblGrid><w:gridCol w:w=\"3000\"/><w:gridCol w:w=\"3000\"/></w:tblGrid>";
		StringBuilder b = new StringBuilder();
		b.append(p(c + "_FIRST the first paragraph", ""));
		b.append(p(c + "_PTEXT a paragraph", a(nil, "p")));
		b.append("<w:p>" + t(c + "_RBEFORE ") + "<w:r" + a(nil, "r") + "><w:t xml:space=\"preserve\">" + c + "_RTEXT a run </w:t></w:r>"
				+ t(" " + c + "_RAFTER") + "</w:p>");
		b.append("<w:sdt" + a(nil, "sdt") + "><w:sdtPr><w:alias w:val=\"NilSdt\"/><w:id w:val=\"1234\"/></w:sdtPr><w:sdtContent>"
				+ p(c + "_SDTTEXT a content control", "") + "</w:sdtContent></w:sdt>");
		b.append("<w:tbl" + a(nil, "tbl") + ">" + tblPr + grid + "<w:tr>" + tc1 + tc2 + "</w:tr></w:tbl>");
		b.append(p(c + "_BETWEEN", ""));
		b.append("<w:tbl>" + tblPr + grid + "<w:tr>" + tc(c + "_ROW1", false, c) + tc(c + "_ROW1B", false, c) + "</w:tr><w:tr"
				+ a(nil, "tr") + ">" + tc(c + "_TRTEXT a row", false, c) + tc(c + "_ROW2B", false, c) + "</w:tr></w:tbl>");
		b.append(p(c + "_BETWEEN2", ""));
		b.append("<w:tbl>" + tblPr + grid + "<w:tr>" + tc(c + "_CELL1", false, c) + tc(c + "_TCTEXT a cell", "tc".equals(nil), c)
				+ "</w:tr></w:tbl>");
		b.append("<w:p><w:pPr><w:pStyle w:val=\"NilStyle\"/></w:pPr>" + t(c + "_STYLETEXT a styled paragraph") + "</w:p>");
		b.append("<w:p><w:commentRangeStart w:id=\"0\"/>" + t(c + "_COMMENTED a commented paragraph")
				+ "<w:commentRangeEnd w:id=\"0\"/><w:r><w:commentReference w:id=\"0\"/></w:r></w:p>");
		b.append("<w:p><w:r><w:t xml:space=\"preserve\"" + a(nil, "t") + ">" + c + "_TTEXT a text</w:t></w:r></w:p>");
		b.append(more);
		b.append(p(c + "_LAST the last paragraph", ""));
		String sect = "<w:sectPr><w:headerReference w:type=\"default\" r:id=\"rId2\"/><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>";
		return XML + "<w:document " + NS + "><w:body>" + b + sect + "</w:body></w:document>";
	}

	/** The package of round cr089-nil1, xsi:nil on the element named (null: the control) */
	static byte[] docx(String nil, String more) throws Exception {
		String c = nil == null ? "N00" : "N" + nil.toUpperCase();
		String styles = XML + "<w:styles " + NS + "><w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/>"
				+ "</w:style><w:style w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"NilStyle\"" + a(nil, "style") + "><w:name w:val=\"NilStyle\"/>"
				+ "<w:basedOn w:val=\"Normal\"/><w:rPr><w:b/><w:color w:val=\"FF0000\"/><w:sz w:val=\"40\"/></w:rPr></w:style></w:styles>";
		String comments = XML + "<w:comments " + NS + "><w:comment w:id=\"0\" w:author=\"Probe\" w:initials=\"P\"" + a(nil, "comment") + ">"
				+ p(c + "_COMMENTTEXT the comment", "") + "</w:comment></w:comments>";
		String header = XML + "<w:hdr " + NS + a(nil, "hdr") + ">" + p(c + "_HEADERTEXT the header", "") + "</w:hdr>";
		String ct = XML + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
				+ "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
				+ "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
				+ "<Override PartName=\"/word/document.xml\" ContentType=\"" + CTP + "document.main+xml\"/>"
				+ "<Override PartName=\"/word/styles.xml\" ContentType=\"" + CTP + "styles+xml\"/>"
				+ "<Override PartName=\"/word/comments.xml\" ContentType=\"" + CTP + "comments+xml\"/>"
				+ "<Override PartName=\"/word/header1.xml\" ContentType=\"" + CTP + "header+xml\"/></Types>";
		String rels = XML + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
				+ "<Relationship Id=\"rId1\" Type=\"" + Namespaces.DOCUMENT + "\" Target=\"word/document.xml\"/></Relationships>";
		String docRels = XML + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
				+ "<Relationship Id=\"rId1\" Type=\"" + RELT + "styles\" Target=\"styles.xml\"/>"
				+ "<Relationship Id=\"rId2\" Type=\"" + RELT + "header\" Target=\"header1.xml\"/>"
				+ "<Relationship Id=\"rId3\" Type=\"" + RELT + "comments\" Target=\"comments.xml\"/></Relationships>";
		String[][] files = {{"[Content_Types].xml", ct}, {"_rels/.rels", rels}, {"word/document.xml", documentXml(c, nil, more)},
				{"word/_rels/document.xml.rels", docRels}, {"word/styles.xml", styles}, {"word/comments.xml", comments},
				{"word/header1.xml", header}};
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			for (String[] f : files) {
				zip.putNextEntry(new ZipEntry(f[0]));
				zip.write(f[1].getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	private static String a(String nil, String k) {
		return k.equals(nil) ? NIL : "";
	}

	private static String t(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String p(String text, String attrs) {
		return "<w:p" + attrs + ">" + t(text) + "</w:p>";
	}

	private static String tc(String text, boolean nil, String c) {
		return "<w:tc" + (nil ? NIL : "") + "><w:tcPr><w:tcW w:w=\"3000\" w:type=\"dxa\"/></w:tcPr>" + p(text, "") + "</w:tc>";
	}
}
