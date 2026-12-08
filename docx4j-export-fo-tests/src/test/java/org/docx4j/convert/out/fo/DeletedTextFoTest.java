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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.TreeMap;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.wml.Document;
import org.docx4j.wml.Styles;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Deleted text ({@code w:delText}) is set as its run's text is, struck through and red (17.3.9): the run's own
 * font, size, {@code w:caps} and {@code w:smallCaps}, and no ligatures, where it had been its text as it stood in
 * an inline of the colour and the strike-through, in the block's font - the paragraph mark's, where the whole
 * paragraph is deleted.  The inputs are the constructions of the fidelity probe markup-deleted-run-props: each
 * run once plain and once deleted, which must come out alike.  Both pathways.
 */
public class DeletedTextFoTest {

	private static final String NS = "xmlns:w=\"" + Namespaces.NS_WORD12 + "\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final String REV = " w:id=\"1\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"";

	private static final String SERIF = "<w:rFonts w:ascii=\"Liberation Serif\" w:hAnsi=\"Liberation Serif\"/>";
	private static final String SANS = "<w:rFonts w:ascii=\"Liberation Sans\" w:hAnsi=\"Liberation Sans\"/>";

	private static String run(String rPr, String element, String text) {
		return "<w:r>" + (rPr == null ? "" : "<w:rPr>" + rPr + "</w:rPr>") + "<w:" + element + " xml:space=\"preserve\">"
				+ text + "</w:" + element + "></w:r>";
	}

	private static String r(String rPr, String text) {
		return run(rPr, "t", text);
	}

	private static String del(String rPr, String text) {
		return "<w:del" + REV + ">" + run(rPr, "delText", text) + "</w:del>";
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		// the paragraphs' own font is Carlito, 12pt, as the probe's
		Styles styles = pkg.getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement();
		styles.setDocDefaults((org.docx4j.wml.DocDefaults) XmlUtils.unwrap(XmlUtils.unmarshalString(
				"<w:docDefaults " + NS + "><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Carlito\" w:hAnsi=\"Carlito\"/>"
				+ "<w:sz w:val=\"24\"/></w:rPr></w:rPrDefault></w:docDefaults>",
				org.docx4j.jaxb.Context.jc, org.docx4j.wml.DocDefaults.class)));
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString(
				"<w:document " + NS + "><w:body>" + body + "</w:body></w:document>"));
		FOSettings settings = Docx4J.createFOSettings();
		settings.setWmlPackage(pkg);
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(settings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	// ------------------------------------------------------------------ reading the FO

	/** The innermost inline holding exactly this text (ignoring case, which w:caps changes) */
	private static Element inlineOf(org.w3c.dom.Document fo, String text) {
		NodeList inlines = fo.getElementsByTagNameNS(FO, "inline");
		Element found = null;
		for (int i = 0; i < inlines.getLength(); i++) {
			Element e = (Element) inlines.item(i);
			if (e.getTextContent().equalsIgnoreCase(text)) found = e; // document order: the last is the innermost
		}
		assertNotNull("an inline holding \"" + text + "\"", found);
		return found;
	}

	/** An inherited property at this node: its own, else its nearest ancestor's up to the flow */
	private static String inherited(Node n, String attribute) {
		for (Node c = n; c instanceof Element && !"flow".equals(c.getLocalName()); c = c.getParentNode()) {
			if (((Element) c).hasAttribute(attribute)) return ((Element) c).getAttribute(attribute);
		}
		return "";
	}

	/** What sets the text: the font, the size, the weight, and what the selector declares on its inline */
	private static String setting(Element inline) {
		TreeMap<String, String> m = new TreeMap<String, String>();
		for (String a : new String[] { "font-family", "font-size", "font-weight", "font-style" }) m.put(a, inherited(inline, a));
		for (int i = 0; i < inline.getAttributes().getLength(); i++) {
			Node a = inline.getAttributes().item(i);
			if (a.getNodeName().startsWith("xmlns") || "color".equals(a.getNodeName())
					|| "text-decoration".equals(a.getNodeName()) || "id".equals(a.getNodeName())) continue;
			m.put(a.getNodeName(), a.getNodeValue());
		}
		return m.toString();
	}

	private static boolean struckAndRed(Element inline) {
		boolean struck = false;
		for (Node c = inline; c instanceof Element && !"block".equals(c.getLocalName()); c = c.getParentNode()) {
			if (((Element) c).getAttribute("text-decoration").contains("line-through")) struck = true;
		}
		String color = inherited(inline, "color");
		return struck && ("red".equalsIgnoreCase(color) || "#FF0000".equalsIgnoreCase(color));
	}

	/** The paragraph's inline holding this text, as elements and text below it */
	private static String pieces(Node n) {
		if (n instanceof org.w3c.dom.Text) return n.getNodeValue();
		StringBuilder sb = new StringBuilder();
		for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) {
			if (c instanceof Element) {
				sb.append('[').append(inherited(c, "font-size")).append(' ').append(pieces(c)).append(']');
			} else {
				sb.append(pieces(c));
			}
		}
		return sb.toString();
	}

	// ------------------------------------------------------------------ the cases

	/** D1 to D5: a run's deleted twin is set as the run is */
	private void aDeletedRunIsSetAsItsRun(int flags) throws Exception {
		String[][] cases = { { SERIF + "<w:b/>", "Serif bold run" }, { "<w:sz w:val=\"32\"/>", "sixteen point run" },
				{ "<w:caps/>", "caps run" }, { null, "office final fluffy" } };
		StringBuilder body = new StringBuilder();
		for (String[] c : cases) {
			body.append("<w:p>" + r(null, "plain ") + r(c[0], c[1] + " P") + r(null, " deleted ") + del(c[0], c[1] + " D")
					+ r(null, " end.") + "</w:p>");
		}
		org.w3c.dom.Document fo = fo(body.toString(), flags);
		for (String[] c : cases) {
			Element plain = inlineOf(fo, c[1] + " P");
			Element deleted = inlineOf(fo, c[1] + " D");
			assertEquals(c[1], setting(plain), setting(deleted));
			assertTrue(c[1] + ": struck through and red", struckAndRed(deleted));
			assertFalse(c[1], struckAndRed(plain));
		}
		// what that says, case by case: the run's face, not the paragraph's
		Element serif = inlineOf(fo, "Serif bold run D");
		assertFalse("not the paragraph's font: " + setting(serif),
				inherited(serif, "font-family").equals(inherited(inlineOf(fo, "plain "), "font-family")));
		assertEquals("16.0pt", inherited(inlineOf(fo, "sixteen point run D"), "font-size").replace("16pt", "16.0pt"));
		assertEquals("in capitals, as its run says", "CAPS RUN D", inlineOf(fo, "caps run D").getTextContent());
	}

	@Test
	public void aDeletedRunIsSetAsItsRunVisitor() throws Exception {
		aDeletedRunIsSetAsItsRun(Docx4J.FLAG_NONE);
	}

	@Test
	public void aDeletedRunIsSetAsItsRunXslt() throws Exception {
		aDeletedRunIsSetAsItsRun(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** D4: small caps, whose lower case the selector sets smaller: the same pieces, deleted or not */
	private void deletedSmallCaps(int flags) throws Exception {
		org.w3c.dom.Document fo = fo("<w:p>" + r("<w:smallCaps/>", "Small Caps") + "</w:p><w:p>"
				+ del("<w:smallCaps/>", "Small Caps") + "</w:p>", flags);
		NodeList blocks = fo.getElementsByTagNameNS(FO, "flow").item(0).getChildNodes();
		String plain = null, deleted = null;
		for (int i = 0; i < blocks.getLength(); i++) {
			if (!(blocks.item(i) instanceof Element) || !blocks.item(i).getTextContent().equalsIgnoreCase("Small Caps")) continue;
			if (plain == null) plain = pieces(blocks.item(i)); else deleted = pieces(blocks.item(i));
		}
		assertNotNull(plain);
		assertNotNull(deleted);
		assertTrue("the plain run is set in capitals of two sizes: " + plain, plain.contains("MALL"));
		// the deleted one has the inline of its mark more
		assertEquals(plain.replaceAll("[\\[\\]]", "").replaceAll("\\S+pt ", ""),
				deleted.replaceAll("[\\[\\]]", "").replaceAll("\\S+pt ", ""));
		assertTrue("and its lower case smaller too: " + deleted, deleted.contains("MALL") && sizes(deleted) >= 2);
	}

	private static int sizes(String pieces) {
		java.util.Set<String> sizes = new java.util.HashSet<String>();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[(\\S+pt|%\\S*|\\S+%) ").matcher(pieces);
		while (m.find()) sizes.add(m.group(1));
		return sizes.size();
	}

	@Test
	public void deletedSmallCapsVisitor() throws Exception {
		deletedSmallCaps(Docx4J.FLAG_NONE);
	}

	@Test
	public void deletedSmallCapsXslt() throws Exception {
		deletedSmallCaps(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** D6, D7: a paragraph wholly deleted is set in its runs' font, whatever its mark's is */
	private void aDeletedParagraphIsSetInItsRunsFont(int flags) throws Exception {
		String mark = "<w:pPr><w:rPr>" + SANS + "<w:sz w:val=\"40\"/><w:del" + REV + "/></w:rPr></w:pPr>";
		org.w3c.dom.Document fo = fo("<w:p>" + r(SERIF, "live paragraph") + "</w:p>"
				+ "<w:p>" + mark + del(SERIF, "deleted paragraph") + "</w:p>", flags);
		Element live = inlineOf(fo, "live paragraph");
		Element deleted = inlineOf(fo, "deleted paragraph");
		assertEquals(setting(live), setting(deleted));
		assertEquals("12.0pt", inherited(deleted, "font-size").replace("12pt", "12.0pt"));
		assertTrue(struckAndRed(deleted));
	}

	@Test
	public void aDeletedParagraphIsSetInItsRunsFontVisitor() throws Exception {
		aDeletedParagraphIsSetInItsRunsFont(Docx4J.FLAG_NONE);
	}

	@Test
	public void aDeletedParagraphIsSetInItsRunsFontXslt() throws Exception {
		aDeletedParagraphIsSetInItsRunsFont(Docx4J.FLAG_EXPORT_PREFER_XSL);
	}

	/** Deleted text which no w:del holds (not what Word writes) is still struck, and set as its run */
	@Test
	public void deletedTextOutsideADeletion() throws Exception {
		org.w3c.dom.Document fo = fo("<w:p>" + r(SERIF, "live") + run(SERIF, "delText", "stray") + "</w:p>", Docx4J.FLAG_NONE);
		assertEquals(setting(inlineOf(fo, "live")), setting(inlineOf(fo, "stray")));
		assertTrue(struckAndRed(inlineOf(fo, "stray")));
	}

	/** A deleted field's code is not drawn */
	@Test
	public void aDeletedFieldsCodeIsNotDrawn() throws Exception {
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			org.w3c.dom.Document fo = fo("<w:p>" + r(null, "before ") + "<w:del" + REV + "><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
					+ "<w:r><w:delInstrText xml:space=\"preserve\"> DOCPROPERTY Unknown </w:delInstrText></w:r>"
					+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + run(null, "delText", "stored")
					+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:del>" + r(null, " after") + "</w:p>", flags);
			String text = fo.getElementsByTagNameNS(FO, "flow").item(0).getTextContent().replace("​", "");
			assertEquals("before stored after", text.trim());
		}
	}
}
