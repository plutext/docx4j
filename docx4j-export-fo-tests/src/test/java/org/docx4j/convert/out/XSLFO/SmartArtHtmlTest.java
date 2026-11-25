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
package org.docx4j.convert.out.XSLFO;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * CR-082 phase 3: a SmartArt diagram in the HTML output, by both routes, drawn as the PDF draws it (docx4j-chart-render's
 * ShapeSvgDrawer, on this module's classpath): a box of its extent in its line holding an inline svg, its shapes and
 * their text from its drawing cache; one with no cache its data's text as a list, cut off at the extent. Until 17.3.7
 * a diagram was nothing at all in HTML. The fixtures are {@link SmartArtFoTest}'s.
 */
public class SmartArtHtmlTest {

	private static final String SVG = "http://www.w3.org/2000/svg";
	private static final int[] PATHWAYS = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String pathway(int flags) {
		return (flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT") + ": ";
	}

	private static org.w3c.dom.Document html(WordprocessingMLPackage pkg, int flags) throws Exception {
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, baos, flags);
		// docx4j's parser refuses a DOCTYPE, as it should; the HTML's is dropped to read the rest
		String html = baos.toString("UTF-8").replaceFirst("<!DOCTYPE[^>]*>", "");
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(html.getBytes("UTF-8")));
	}

	/** The diagrams' boxes: elements whose class has docx4j-smartart */
	private static List<Element> boxes(org.w3c.dom.Document doc) {
		List<Element> out = new ArrayList<Element>();
		NodeList nl = doc.getElementsByTagName("*");
		for (int i = 0; i < nl.getLength(); i++) {
			Element e = (Element) nl.item(i);
			if (Arrays.asList(e.getAttribute("class").split("\\s+")).contains("docx4j-smartart")) out.add(e);
		}
		return out;
	}

	/** The one diagram's box: 200 by 100pt, a figure named as the docPr names it */
	private static Element box(org.w3c.dom.Document doc, int flags) {
		List<Element> boxes = boxes(doc);
		assertEquals(pathway(flags), 1, boxes.size());
		Element box = boxes.get(0);
		assertTrue(pathway(flags) + box.getAttribute("class"), box.getAttribute("class").contains("docx4j-shape"));
		String style = box.getAttribute("style");
		assertTrue(pathway(flags) + style, style.contains("width:200pt") && style.contains("height:100pt"));
		assertEquals(pathway(flags), "figure", box.getAttribute("role"));
		assertEquals(pathway(flags), "Diagram 1", box.getAttribute("aria-label"));
		return box;
	}

	private static Element svg(Element box) {
		NodeList nl = box.getElementsByTagNameNS(SVG, "svg");
		return nl.getLength() == 0 ? null : (Element) nl.item(0);
	}

	/** The cache's shapes and text in the box, where the PDF draws them; what it paints past the extent shows */
	@Test
	public void theCacheIsDrawnInTheDiagramsBox() throws Exception {
		for (int flags : PATHWAYS) {
			org.w3c.dom.Document doc = html(SmartArtFoTest.doc(true), flags);
			Element svg = svg(box(doc, flags));
			assertNotNull(pathway(flags), svg);
			assertEquals(pathway(flags), "0 0 200 100", svg.getAttribute("viewBox"));
			assertEquals(pathway(flags), "visible", svg.getAttribute("overflow"));
			String f = SmartArtFoTest.fills(svg);
			assertTrue(pathway(flags) + f, f.contains("#1f4e79") && f.contains("#c00000"));
			// the blue box at 0, 0 to 100, 50 as in the PDF (the SVG's frame is the extent's, from its canvas)
			double[] blue = SmartArtFoTest.box(svg, "#1f4e79");
			assertEquals(pathway(flags), 0, blue[0], 0.01);
			assertEquals(pathway(flags), 100, blue[2], 0.01);
			// its text, as SVG text a reader can find
			Map<String, double[]> texts = SmartArtFoTest.texts(svg);
			assertTrue(pathway(flags) + texts.keySet(), texts.containsKey("Alpha"));
			// in its line, between the paragraphs before and after it
			String all = doc.getDocumentElement().getTextContent();
			int before = all.indexOf("BEFORE"), alpha = all.indexOf("Alpha"), after = all.indexOf("AFTER");
			assertTrue(pathway(flags) + all, before >= 0 && before < alpha && alpha < after);
		}
	}

	/** A diagram with no cache: its data's text as a list (D1), cut off at its extent */
	@Test
	public void aDiagramWithNoCacheShowsItsTextAsAList() throws Exception {
		for (int flags : PATHWAYS) {
			Element svg = svg(box(html(SmartArtFoTest.doc(false, true), flags), flags));
			assertNotNull(pathway(flags), svg);
			assertEquals(pathway(flags), "hidden", svg.getAttribute("overflow"));
			Map<String, double[]> texts = SmartArtFoTest.texts(svg);
			assertEquals(pathway(flags) + texts.keySet(), Arrays.asList("One", "Two", "Three"), new ArrayList<String>(texts.keySet()));
			assertEquals(pathway(flags), 18, texts.get("Two")[0] - texts.get("One")[0], 0.01);
		}
	}

	/** One with no cache and no text keeps its box, empty, as the PDF keeps its extent */
	@Test
	public void aDiagramWithNoCacheAndNoTextKeepsItsBoxEmpty() throws Exception {
		for (int flags : PATHWAYS) {
			assertNull(pathway(flags), svg(box(html(SmartArtFoTest.doc(false), flags), flags)));
		}
	}

	/** BEFORE, the paragraph p (a diagram's, perhaps changed), AFTER */
	private static WordprocessingMLPackage docOf(WordprocessingMLPackage pkg, String... ps) throws Exception {
		pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("BEFORE the diagram."));
		for (String p : ps) pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(p));
		pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("AFTER the diagram."));
		return pkg;
	}

	/** Two diagrams on a page: each svg's ids its own, prefixed by its docPr id */
	@Test
	public void twoDiagramsIdsDontCollide() throws Exception {
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			org.w3c.dom.Document doc = html(docOf(pkg, SmartArtFoTest.diagram(pkg, pkg.getMainDocumentPart(), 1, true),
					SmartArtFoTest.diagram(pkg, pkg.getMainDocumentPart(), 2, true)), flags);
			List<Element> boxes = boxes(doc);
			assertEquals(pathway(flags), 2, boxes.size());
			java.util.Set<String> ids = new java.util.HashSet<String>();
			int n = 0;
			for (Element b : boxes) {
				NodeList all = b.getElementsByTagName("*");
				for (int i = 0; i < all.getLength(); i++) {
					String id = ((Element) all.item(i)).getAttribute("id");
					if (id.isEmpty()) continue;
					n++;
					assertTrue(pathway(flags) + id, ids.add(id));
				}
			}
			assertTrue(pathway(flags) + ids, n >= 2);
		}
	}

	/** A run that holds text and the diagram: the box survives the run's spans being merged, its role and label kept */
	@Test
	public void aDiagramInARunWithTextKeepsItsBox() throws Exception {
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			String p = SmartArtFoTest.diagram(pkg, pkg.getMainDocumentPart(), 1, true)
					.replace("<w:r><w:drawing>", "<w:r><w:t xml:space=\"preserve\">Text before </w:t><w:drawing>")
					.replace("</w:drawing></w:r>", "</w:drawing><w:t xml:space=\"preserve\"> text after</w:t></w:r>");
			org.w3c.dom.Document doc = html(docOf(pkg, p), flags);
			assertNotNull(pathway(flags), svg(box(doc, flags)));
			String all = doc.getDocumentElement().getTextContent();
			int before = all.indexOf("Text before"), alpha = all.indexOf("Alpha"), after = all.indexOf("text after");
			assertTrue(pathway(flags) + all, before >= 0 && before < alpha && alpha < after);
		}
	}

	/** Its label is its docPr's description where there is one */
	@Test
	public void itsLabelIsItsDescription() throws Exception {
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			String p = SmartArtFoTest.diagram(pkg, pkg.getMainDocumentPart(), 1, true).replace("name=\"Diagram 1\"/>",
					"name=\"Diagram 1\" descr=\"The three steps\"/>");
			List<Element> boxes = boxes(html(docOf(pkg, p), flags));
			assertEquals(pathway(flags), 1, boxes.size());
			assertEquals(pathway(flags), "The three steps", boxes.get(0).getAttribute("aria-label"));
		}
	}

	/** A broken package (its data part not there) keeps its box, empty, and the conversion goes on */
	@Test
	public void aBrokenDiagramKeepsItsBoxEmpty() throws Exception {
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			String p = SmartArtFoTest.diagram(pkg, pkg.getMainDocumentPart(), 1, true).replaceFirst("r:dm=\"[^\"]*\"", "r:dm=\"rIdNowhere\"");
			org.w3c.dom.Document doc = html(docOf(pkg, p), flags);
			assertNull(pathway(flags), svg(box(doc, flags)));
			assertTrue(pathway(flags), doc.getDocumentElement().getTextContent().contains("AFTER"));
		}
	}

	/** With no ShapeDrawer (no docx4j-chart-render), the box is kept, empty */
	@Test
	public void withNoDrawerTheBoxIsKeptEmpty() throws Exception {
		org.docx4j.model.shapes.ShapeDrawer drawer = org.docx4j.model.shapes.ShapeDrawer.getDrawer();
		assertNotNull(drawer);
		org.docx4j.model.shapes.ShapeDrawer.setDrawer(null);
		try {
			for (int flags : PATHWAYS) {
				assertNull(pathway(flags), svg(box(html(SmartArtFoTest.doc(true), flags), flags)));
			}
		} finally {
			org.docx4j.model.shapes.ShapeDrawer.setDrawer(drawer);
		}
	}

	/** A footnote's diagram: its parts the footnotes part's relationships, the notes part current (phase 1 §4a) */
	@Test
	public void aFootnotesDiagramIsDrawn() throws Exception {
		String w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
		for (int flags : PATHWAYS) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart mdp = pkg.getMainDocumentPart();
			org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart fp = new org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart();
			fp.setJaxbElement((org.docx4j.wml.CTFootnotes) XmlUtils.unwrap(XmlUtils.unmarshalString("<w:footnotes xmlns:w=\"" + w + "\">"
					+ "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote>"
					+ "<w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"
					+ "</w:footnotes>")));
			mdp.addTargetPart(fp);
			org.docx4j.wml.CTFtnEdn note = (org.docx4j.wml.CTFtnEdn) XmlUtils.unwrap(XmlUtils.unmarshalString(
					"<w:footnote xmlns:w=\"" + w + "\" w:id=\"1\"><w:p><w:r><w:footnoteRef/></w:r></w:p></w:footnote>",
					org.docx4j.jaxb.Context.jc, org.docx4j.wml.CTFtnEdn.class));
			note.getContent().add(XmlUtils.unmarshalString(SmartArtFoTest.diagram(pkg, fp, 1, true)));
			fp.getJaxbElement().getFootnote().add(note);
			mdp.getContent().add(XmlUtils.unmarshalString("<w:p xmlns:w=\"" + w + "\"><w:r><w:t>Body.</w:t></w:r><w:r><w:footnoteReference w:id=\"1\"/></w:r></w:p>"));
			Element svg = svg(box(html(pkg, flags), flags));
			assertNotNull(pathway(flags), svg);
			assertTrue(pathway(flags), SmartArtFoTest.fills(svg).contains("#1f4e79"));
		}
	}

	/** The doc's inline as a wp:anchor, column and paragraph +0, with this wrap */
	private static WordprocessingMLPackage anchored(boolean cached, String wrap) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String p = SmartArtFoTest.diagram(pkg, pkg.getMainDocumentPart(), 1, cached);
		p = p.replace("<wp:inline ", "<wp:anchor simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\" ")
				.replace("<wp:extent ", "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset></wp:positionH>"
						+ "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV><wp:extent ")
				.replace("<wp:docPr ", wrap + "<wp:docPr ").replace("</wp:inline>", "</wp:anchor>");
		pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("BEFORE the diagram."));
		pkg.getMainDocumentPart().getContent().add(XmlUtils.unmarshalString(p));
		pkg.getMainDocumentPart().getContent().add(pkg.getMainDocumentPart().createParagraphOfText("AFTER the diagram."));
		return pkg;
	}

	/** An anchored diagram is drawn in its box as an inline one is; one with no wrap that paints nothing is left out */
	@Test
	public void anAnchoredDiagramIsDrawnAndAnEmptyOneWithNoWrapLeftOut() throws Exception {
		for (int flags : PATHWAYS) {
			Element svg = svg(box(html(anchored(true, "<wp:wrapSquare wrapText=\"bothSides\"/>"), flags), flags));
			assertNotNull(pathway(flags), svg);
			assertTrue(pathway(flags), SmartArtFoTest.texts(svg).containsKey("Alpha"));
			assertNotNull(pathway(flags), svg(box(html(anchored(true, "<wp:wrapNone/>"), flags), flags)));
			assertEquals(pathway(flags), 0, boxes(html(anchored(false, "<wp:wrapNone/>"), flags)).size());
		}
	}

	/** A diagram in a locked canvas (CR-082 phase 6): the canvas's box drawn, its diagram and its text in it, by both routes */
	@Test
	public void aLockedCanvassDiagramIsDrawnByBothRoutes() throws Exception {
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
			org.w3c.dom.Document doc = html(docOf(pkg, SmartArtFoTest.lockedCanvas(pkg, pkg.getMainDocumentPart(), 1)), flags);
			List<Element> shapes = new java.util.ArrayList<Element>();
			NodeList all = doc.getElementsByTagName("*");
			for (int i = 0; i < all.getLength(); i++) {
				Element e = (Element) all.item(i);
				if (e.getAttribute("class").contains("docx4j-shape")) shapes.add(e);
			}
			assertEquals(pathway(flags), 1, shapes.size());
			NodeList svgs = shapes.get(0).getElementsByTagNameNS("http://www.w3.org/2000/svg", "svg");
			assertTrue(pathway(flags), svgs.getLength() > 0);
			Element svg = (Element) svgs.item(0);
			assertTrue(pathway(flags) + SmartArtFoTest.fills(svg), SmartArtFoTest.fills(svg).contains("#1f4e79"));
			Map<String, double[]> texts = SmartArtFoTest.texts(svg);
			assertTrue(pathway(flags) + texts.keySet(), texts.containsKey("Alpha") && texts.containsKey("Gamma"));
		}
	}
}
