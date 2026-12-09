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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.P;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * A line break that clears floating objects ({@code w:br w:clear="all|left|right"}) splits its paragraph's block: what
 * follows it goes into a continuation block carrying {@code clear} (WordLayoutFixups.clearBreaks, 17.3.9; ndb
 * a4a4ad540d, bridge round gold-w17).
 */
public class BreakClearTest {

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";

	/** For each top-level block in the flow holding text, its clear attribute and its text (a no-break space as ~) */
	private static List<String> blocks(String pInner, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		P p = (P) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:p xmlns:w=\"" + W + "\">" + pInner + "</w:p>"));
		pkg.getMainDocumentPart().getContent().add(p);
		pkg.getMainDocumentPart().addParagraphOfText("Next paragraph");
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		Element root = XmlUtils.getNewDocumentBuilder()
				.parse(new java.io.ByteArrayInputStream(baos.toByteArray())).getDocumentElement();
		Element flow = (Element) root.getElementsByTagNameNS(FO, "flow").item(0);
		List<String> out = new ArrayList<>();
		collect(flow, out);
		return out;
	}

	private static void collect(Element parent, List<String> out) {
		NodeList kids = parent.getChildNodes();
		for (int i = 0; i < kids.getLength(); i++) {
			Node n = kids.item(i);
			if (!(n instanceof Element)) continue;
			Element e = (Element) n;
			if (!FO.equals(e.getNamespaceURI())) continue;
			if ("block".equals(e.getLocalName())) {
				String t = e.getTextContent().replace(' ', '~').replace("\n", "").trim();
				if (t.length() > 0) out.add(e.getAttribute("clear") + ":" + t);
			} else if ("wrapper".equals(e.getLocalName()) || "block-container".equals(e.getLocalName())) {
				collect(e, out);
			}
		}
	}

	private static String run(String text) {
		return "<w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r>";
	}

	private static String br(String clear) {
		return "<w:r><w:br" + (clear == null ? "" : " w:clear=\"" + clear + "\"") + "/></w:r>";
	}

	private static void bothPaths(String pInner, String expected) throws Exception {
		assertEquals("visitor", expected, blocks(pInner, Docx4J.FLAG_EXPORT_PREFER_NONXSL).toString());
		assertEquals("XSLT", expected, blocks(pInner, Docx4J.FLAG_EXPORT_PREFER_XSL).toString());
	}

	@Test
	public void midParagraphClearAllSplitsTheParagraph() throws Exception {
		bothPaths(run("Before the break") + br("all") + run("after the break"),
				"[:Before the break, both:after the break, :Next paragraph]");
	}

	@Test
	public void trailingClearAllMovesTheEmptyLineBelow() throws Exception {
		bothPaths(run("Before the break") + br("all"), "[:Before the break, both:~, :Next paragraph]");
	}

	@Test
	public void rightClearsTheEndSide() throws Exception {
		bothPaths(run("A") + br("right") + run("B"), "[:A, end:B, :Next paragraph]");
	}

	/** gold-w17 K2: in Word a clear="left" break clears nothing */
	@Test
	public void leftClearsNothing() throws Exception {
		bothPaths(run("A") + br("left") + run("B"), "[:AB, :Next paragraph]");
	}

	@Test
	public void aPlainBreakStaysInItsParagraph() throws Exception {
		bothPaths(run("A") + br(null) + run("B"), "[:AB, :Next paragraph]");
		bothPaths(run("A") + br("none") + run("B"), "[:AB, :Next paragraph]");
	}
}
