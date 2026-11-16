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
package org.docx4j.chart.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.HTMLSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * VML in the HTML output, by the visitor and the XSLT alike (CR-086 phase 5, D7): a shape, a text box, a group, a
 * horizontal rule and a picture's frame drawn as the PDF draws them, in a box in its line as a DrawingML shape is; a
 * text box's text over its drawing, set in as in the PDF, as phrasing content. Until 17.3.7 all of it was lost in HTML,
 * text boxes' text included.
 */
public class VmlShapeHtmlTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\""
			+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\""
			+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";
	private static final String SVG_NS = "http://www.w3.org/2000/svg";
	private static final int[] BOTH = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String para(String text) {
		return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
	}

	private static String pict(String vml) {
		return "<w:p><w:r><w:t xml:space=\"preserve\">before </w:t></w:r><w:r><w:pict>" + vml
				+ "</w:pict></w:r><w:r><w:t xml:space=\"preserve\"> after</w:t></w:r></w:p>";
	}

	private static org.w3c.dom.Document html(WordprocessingMLPackage pkg, String body, int flags) throws Exception {
		pkg.getMainDocumentPart().setJaxbElement((org.docx4j.wml.Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + body
				+ "</w:body></w:document>"));
		HTMLSettings settings = Docx4J.createHTMLSettings();
		settings.setOpcPackage(pkg);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toHTML(settings, baos, flags);
		String html = baos.toString("UTF-8").replaceFirst("<!DOCTYPE[^>]*>", "");
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(html.getBytes("UTF-8")));
	}

	private static org.w3c.dom.Document html(String body, int flags) throws Exception {
		return html(WordprocessingMLPackage.createPackage(), body, flags);
	}

	private static List<Element> byClass(org.w3c.dom.Document doc, String cls) {
		List<Element> out = new ArrayList<Element>();
		NodeList nl = doc.getElementsByTagName("*");
		for (int i = 0; i < nl.getLength(); i++) {
			Element e = (Element) nl.item(i);
			if (cls.equals(e.getAttribute("class"))) out.add(e);
		}
		return out;
	}

	private static List<Element> svgs(Element e) {
		List<Element> out = new ArrayList<Element>();
		NodeList nl = e.getElementsByTagNameNS(SVG_NS, "svg");
		for (int i = 0; i < nl.getLength(); i++) out.add((Element) nl.item(i));
		return out;
	}

	private static String style(Element e, String property) {
		for (String d : e.getAttribute("style").split(";")) {
			int c = d.indexOf(':');
			if (c > 0 && d.substring(0, c).trim().equals(property)) return d.substring(c + 1).trim();
		}
		return null;
	}

	private static double pt(String v) {
		return Double.parseDouble(v.replace("pt", ""));
	}

	private static String flagName(int flags) {
		return flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT";
	}

	private static boolean paints(Element svg) {
		NodeList nl = svg.getElementsByTagNameNS(SVG_NS, "path");
		return nl.getLength() > 0;
	}

	/** Its text, once, in the document */
	private static void once(org.w3c.dom.Document doc, String text, String route) {
		String all = doc.getDocumentElement().getTextContent();
		assertTrue(route + ": " + text, all.contains(text));
		assertEquals(route + ": once, " + text, all.indexOf(text), all.lastIndexOf(text));
	}

	/** A v:rect, filled and stroked: a box of its size in its paragraph, its drawing in it, an image */
	@Test
	public void aRectIsDrawnInItsLine() throws Exception {
		String body = pict("<v:rect style=\"width:144pt;height:72pt\" fillcolor=\"red\" strokeweight=\"1pt\"/>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			Element box = boxes.get(0);
			assertEquals(flagName(flags), "inline-block", style(box, "display"));
			assertEquals(flagName(flags), 144, pt(style(box, "width")), 1e-6);
			assertEquals(flagName(flags), 72, pt(style(box, "height")), 1e-6);
			assertEquals(flagName(flags) + ": in its paragraph", "p", box.getParentNode().getLocalName());
			assertEquals(flagName(flags), "img", box.getAttribute("role"));
			Element svg = svgs(box).get(0);
			assertEquals(flagName(flags), "0 0 144 72", svg.getAttribute("viewBox"));
			assertEquals(flagName(flags), "visible", svg.getAttribute("overflow"));
			assertTrue(flagName(flags), paints(svg));
			assertTrue(flagName(flags), XmlUtils.w3CDomNodeToString(svg).contains("fill=\"red\""));
		}
	}

	/** A positioned v:shape with a shapetype is drawn in its line too, as a DrawingML shape is in HTML */
	@Test
	public void aPositionedShapeIsDrawnInItsLine() throws Exception {
		String body = pict("<v:shapetype id=\"_x0000_t4\" coordsize=\"21600,21600\" o:spt=\"4\" path=\"m10800,l,10800,10800,21600,21600,10800xe\">"
				+ "<v:stroke joinstyle=\"miter\"/><v:path gradientshapeok=\"t\" o:connecttype=\"rect\" textboxrect=\"5400,5400,16200,16200\"/></v:shapetype>"
				+ "<v:shape id=\"d\" type=\"#_x0000_t4\" style=\"position:absolute;margin-left:100pt;margin-top:20pt;width:100pt;height:50pt;"
				+ "z-index:1\" fillcolor=\"#00b050\"><w10:wrap type=\"square\"/></v:shape>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			assertEquals(flagName(flags), 100, pt(style(boxes.get(0), "width")), 1e-6);
			assertTrue(flagName(flags), paints(svgs(boxes.get(0)).get(0)));
		}
	}

	/** A v:line from and to, with no width or height: its box what it paints */
	@Test
	public void aLineIsItsBounds() throws Exception {
		String body = pict("<v:line style=\"position:absolute;z-index:1\" from=\"10pt,10pt\" to=\"110pt,10pt\" strokeweight=\"2pt\"/>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			Element box = boxes.get(0);
			assertTrue(flagName(flags) + ": " + style(box, "width"), pt(style(box, "width")) >= 100);
			assertTrue(flagName(flags) + ": " + style(box, "height"), pt(style(box, "height")) >= 2 - 1e-6);
			Element svg = svgs(box).get(0);
			assertTrue(flagName(flags), svg.getAttribute("viewBox").startsWith("10 "));
		}
	}

	/**
	 * A VML text box: its shape (a v:roundrect) drawn under its text, the text over it set in by Word's default inset,
	 * half its 0.75 pt stroke and the roundrect's text rectangle, as phrasing content, once
	 */
	@Test
	public void aTextBoxsTextIsOverItsDrawing() throws Exception {
		String body = pict("<v:roundrect style=\"position:absolute;margin-left:0;margin-top:0;width:200pt;height:100pt;z-index:1\""
				+ " arcsize=\"10923f\" fillcolor=\"yellow\"><v:textbox><w:txbxContent>" + para("IN THE BOX") + para("SECOND LINE")
				+ "</w:txbxContent></v:textbox><w10:wrap type=\"square\"/></v:roundrect>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			Element box = boxes.get(0);
			assertEquals(flagName(flags), 200, pt(style(box, "width")), 1e-6);
			assertEquals(flagName(flags) + ": text is no image", "", box.getAttribute("role"));
			assertEquals(flagName(flags) + ": in its paragraph", "p", box.getParentNode().getLocalName());
			assertTrue(flagName(flags), paints(svgs(box).get(0)));
			List<Element> texts = byClass(doc, "docx4j-shape-text");
			assertEquals(flagName(flags), 1, texts.size());
			Element t = texts.get(0);
			assertTrue(flagName(flags), t.getTextContent().contains("IN THE BOX"));
			assertTrue(flagName(flags), t.getTextContent().indexOf("IN THE BOX") < t.getTextContent().indexOf("SECOND LINE"));
			once(doc, "IN THE BOX", flagName(flags));
			once(doc, "SECOND LINE", flagName(flags));
			assertEquals(flagName(flags), 0, box.getElementsByTagName("p").getLength());
			// the inset and half the stroke (7.2 + 0.375, 3.6 + 0.375), then the roundrect's text rectangle: its corners a
			// sixth of the shorter side, the text set in some 5 pt more
			String[] pad = style(t, "padding").split(" ");
			assertTrue(flagName(flags) + ": " + pad[3], pt(pad[3]) > 7.575 + 3);
			assertTrue(flagName(flags) + ": " + pad[0], pt(pad[0]) > 3.975 + 3);
			assertEquals(flagName(flags), "flex-start", style(t, "justify-content"));
		}
	}

	/** A text box with no stroke and an inset of its own: set in by the inset alone, the box's text rectangle the box */
	@Test
	public void aTextBoxsInsetIsItsOwn() throws Exception {
		String body = pict("<v:shape style=\"width:200pt;height:100pt\" type=\"#_x0000_t202\" stroked=\"f\">"
				+ "<v:textbox inset=\"1pt,2pt,3pt,4pt\"><w:txbxContent>" + para("INSET") + "</w:txbxContent></v:textbox></v:shape>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			Element t = byClass(doc, "docx4j-shape-text").get(0);
			assertEquals(flagName(flags), "2pt 3pt 4pt 1pt", style(t, "padding"));
			once(doc, "INSET", flagName(flags));
		}
	}

	/**
	 * A VML group: one box of the group's size, its shapes in one drawing, each text box's text at its member's box in
	 * the group's coordinates, in document order, nested groups' too, once each
	 */
	@Test
	public void aGroupsTextBoxesAreAtTheirBoxes() throws Exception {
		String body = pict("<v:group style=\"position:absolute;margin-left:0;margin-top:0;width:200pt;height:100pt;z-index:1\""
				+ " coordsize=\"2000,1000\">"
				+ "<v:rect style=\"position:absolute;left:0;top:0;width:2000;height:1000\" fillcolor=\"#ddd\"/>"
				+ "<v:rect style=\"position:absolute;left:0;top:0;width:1000;height:500\"><v:textbox><w:txbxContent>" + para("FIRST BOX")
				+ "</w:txbxContent></v:textbox></v:rect>"
				+ "<v:group style=\"position:absolute;left:1000;top:500;width:1000;height:500\" coordsize=\"100,100\">"
				+ "<v:oval style=\"position:absolute;left:0;top:0;width:100;height:100\"><v:textbox><w:txbxContent>" + para("NESTED BOX")
				+ "</w:txbxContent></v:textbox></v:oval></v:group>"
				+ "<w10:wrap type=\"square\"/></v:group>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			Element box = boxes.get(0);
			assertEquals(flagName(flags), 200, pt(style(box, "width")), 1e-6);
			assertEquals(flagName(flags), 100, pt(style(box, "height")), 1e-6);
			assertEquals(flagName(flags) + ": one drawing", 1, svgs(box).size());
			assertTrue(flagName(flags), paints(svgs(box).get(0)));
			List<Element> texts = byClass(doc, "docx4j-shape-text");
			assertEquals(flagName(flags), 2, texts.size());
			assertTrue(flagName(flags), texts.get(0).getTextContent().contains("FIRST BOX"));
			assertTrue(flagName(flags), texts.get(1).getTextContent().contains("NESTED BOX"));
			assertEquals(flagName(flags), 0, pt(style(texts.get(0), "left")), 1e-6);
			assertEquals(flagName(flags), 100, pt(style(texts.get(0), "width")), 1e-6);
			assertEquals(flagName(flags), 100, pt(style(texts.get(1), "left")), 1e-6);
			assertEquals(flagName(flags), 50, pt(style(texts.get(1), "top")), 1e-6);
			assertEquals(flagName(flags), 100, pt(style(texts.get(1), "width")), 1e-6);
			once(doc, "FIRST BOX", flagName(flags));
			once(doc, "NESTED BOX", flagName(flags));
		}
	}

	/** A group in a w:object is drawn as in a w:pict */
	@Test
	public void aGroupInAnObjectIsDrawn() throws Exception {
		String body = "<w:p><w:r><w:object><v:group style=\"width:100pt;height:50pt\" coordsize=\"100,50\">"
				+ "<v:rect style=\"position:absolute;left:0;top:0;width:100;height:50\" fillcolor=\"blue\"><v:textbox><w:txbxContent>"
				+ para("IN THE OBJECT") + "</w:txbxContent></v:textbox></v:rect></v:group></w:object></w:r></w:p>";
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			assertEquals(flagName(flags), 1, byClass(doc, "docx4j-shape").size());
			once(doc, "IN THE OBJECT", flagName(flags));
		}
	}

	/**
	 * A horizontal rule: a block of its own in its paragraph, the rule half the column wide ({@code o:hrpct="500"}),
	 * centred, bevelled (Word's standard rule)
	 */
	@Test
	public void aHorizontalRuleIsHalfTheColumnCentred() throws Exception {
		String body = "<w:p><w:r><w:pict><v:rect style=\"width:0;height:1.5pt\" o:hralign=\"center\" o:hrstd=\"t\" o:hr=\"t\""
				+ " o:hrpct=\"500\" fillcolor=\"#a0a0a0\" stroked=\"f\"/></w:pict></w:r></w:p>";
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		double col = pkg.getDocumentModel().getSections().get(0).getPageDimensions().getWritableWidthTwips() / 20d;
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(pkg, body, flags);
			List<Element> rules = byClass(doc, "docx4j-shape-rule");
			assertEquals(flagName(flags), 1, rules.size());
			Element rule = rules.get(0);
			assertEquals(flagName(flags), "block", style(rule, "display"));
			assertEquals(flagName(flags), "center", style(rule, "text-align"));
			Element box = byClass(doc, "docx4j-shape").get(0);
			assertEquals(flagName(flags), "separator", box.getAttribute("role"));
			// in Word's pixels of 1/300 inch
			assertEquals(flagName(flags), col / 2, pt(style(box, "width")), 0.25);
			assertTrue(flagName(flags), paints(svgs(box).get(0)));
		}
	}

	/** A VML picture whose shape is stroked: the picture, and its frame drawn over it, in a box of the picture's size */
	@Test
	public void aStrokedPicturesFrameIsOverIt() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", png);
		BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png.toByteArray());
		String rel = part.getSourceRelationships().get(0).getId();
		String framed = "<w:p><w:r><w:pict><v:shape style=\"width:100pt;height:100pt\" type=\"#_x0000_t75\" stroked=\"t\""
				+ " strokecolor=\"red\" strokeweight=\"3pt\"><v:imagedata r:id=\"" + rel + "\" o:title=\"\"/></v:shape></w:pict></w:r></w:p>";
		String plain = framed.replace(" stroked=\"t\"", "");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(pkg, framed, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			Element box = boxes.get(0);
			assertEquals(flagName(flags), 100, pt(style(box, "width")), 1e-6);
			assertEquals(flagName(flags), 1, box.getElementsByTagName("img").getLength());
			Element svg = svgs(box).get(0);
			assertTrue(flagName(flags) + ": the frame after the picture",
					box.getElementsByTagName("img").item(0).compareDocumentPosition(svg) == Node.DOCUMENT_POSITION_FOLLOWING);
			assertTrue(flagName(flags), paints(svg));
			// not stroked (spt 75's stroked="f"): the picture alone, as before
			org.w3c.dom.Document doc2 = html(pkg, plain, flags);
			assertTrue(flagName(flags), byClass(doc2, "docx4j-shape").isEmpty());
			assertEquals(flagName(flags), 1, doc2.getElementsByTagName("img").getLength());
		}
	}

	/** A shape that paints nothing ({@code filled="f" stroked="f"}) writes nothing */
	@Test
	public void aShapeThatPaintsNothingWritesNothing() throws Exception {
		String body = pict("<v:rect style=\"width:144pt;height:72pt\" filled=\"f\" stroked=\"f\"/>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			assertTrue(flagName(flags), byClass(doc, "docx4j-shape").isEmpty());
			once(doc, "before", flagName(flags));
			once(doc, "after", flagName(flags));
		}
	}

	/** VML WordArt: Word's shapetype 136 (plain text), "ARTWORK" */
	private static final String WORDART = "<v:shapetype id=\"_x0000_t136\" coordsize=\"21600,21600\" o:spt=\"136\" adj=\"10800\" path=\"m@7,l@8,m@5,21600l@6,21600e\">"
				+ "<v:formulas><v:f eqn=\"sum #0 0 10800\"/><v:f eqn=\"prod #0 2 1\"/><v:f eqn=\"sum 21600 0 @1\"/><v:f eqn=\"sum 0 0 @2\"/>"
				+ "<v:f eqn=\"sum 21600 0 @3\"/><v:f eqn=\"if @0 @3 0\"/><v:f eqn=\"if @0 21600 @1\"/><v:f eqn=\"if @0 0 @2\"/>"
				+ "<v:f eqn=\"if @0 @4 21600\"/><v:f eqn=\"mid @5 @6\"/><v:f eqn=\"mid @8 @5\"/><v:f eqn=\"mid @7 @8\"/><v:f eqn=\"mid @6 @7\"/>"
				+ "<v:f eqn=\"sum @6 0 @5\"/></v:formulas><v:path textpathok=\"t\" o:connecttype=\"custom\"/>"
				+ "<v:textpath on=\"t\" fitshape=\"t\"/></v:shapetype>"
				+ "<v:shape type=\"#_x0000_t136\" style=\"width:150pt;height:40pt\" fillcolor=\"black\">"
				+ "<v:textpath style=\"font-family:&quot;Arial&quot;\" string=\"ARTWORK\"/></v:shape>";

	/** VML WordArt stays WordArt's (CR-083 phase 4): drawn, not a shape with text */
	@Test
	public void wordArtIsStillWordArt() throws Exception {
		String body = pict(WORDART);
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			assertEquals(flagName(flags), "ARTWORK", boxes.get(0).getAttribute("aria-label"));
			assertTrue(flagName(flags), byClass(doc, "docx4j-shape-text").isEmpty());
		}
	}

	/** The rest of the paragraph is kept round the box */
	@Test
	public void theParagraphsTextIsKept() throws Exception {
		String body = pict("<v:oval style=\"width:50pt;height:50pt\" fillcolor=\"blue\"/>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			once(doc, "before", flagName(flags));
			once(doc, "after", flagName(flags));
			assertFalse(flagName(flags), byClass(doc, "docx4j-shape").isEmpty());
			assertNotNull(flagName(flags), svgs(byClass(doc, "docx4j-shape").get(0)).get(0));
		}
	}

	/** VML WordArt in a w:object is drawn by both routes */
	@Test
	public void wordArtInAnObjectIsDrawn() throws Exception {
		String body = "<w:p><w:r><w:object>" + WORDART + "</w:object></w:r></w:p>";
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			List<Element> boxes = byClass(doc, "docx4j-shape");
			assertEquals(flagName(flags), 1, boxes.size());
			assertEquals(flagName(flags), "ARTWORK", boxes.get(0).getAttribute("aria-label"));
		}
	}

	/**
	 * A v:imagedata that names no picture leaves its element a shape, drawn, not the picture route's "[null img]"
	 * (CR-086 findings 14.3)
	 */
	@Test
	public void anImagedataNamingNoPictureLeavesAShape() throws Exception {
		String body = pict("<v:roundrect style=\"position:absolute;margin-left:270pt;margin-top:117pt;width:25.5pt;height:25.5pt;z-index:-1\""
				+ " arcsize=\"10923f\" fillcolor=\"#f2f2f2\" stroked=\"f\"><v:imagedata embosscolor=\"shadow add(51)\"/>"
				+ "<v:shadow on=\"t\" type=\"emboss\" color=\"lineOrFill darken(153)\" color2=\"shadow add(102)\" offset=\"-1pt,-1pt\"/>"
				+ "</v:roundrect>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			assertEquals(flagName(flags), 1, byClass(doc, "docx4j-shape").size());
			assertFalse(flagName(flags), doc.getDocumentElement().getTextContent().contains("null img"));
		}
	}

	/** A w:pict holding only a v:shapetype (beside a w:object that uses it) writes nothing, as Word draws nothing */
	@Test
	public void aShapetypeAloneWritesNothing() throws Exception {
		String body = pict("<v:shapetype id=\"_x0000_t75\" coordsize=\"21600,21600\" o:spt=\"75\" path=\"m@4@5l@4@11@9@11@9@5xe\""
				+ " filled=\"f\" stroked=\"f\"/>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(body, flags);
			assertFalse(flagName(flags), doc.getDocumentElement().getTextContent().contains("null img"));
			assertTrue(flagName(flags), byClass(doc, "docx4j-shape").isEmpty());
			once(doc, "before", flagName(flags));
		}
	}

	/**
	 * A positioned VML picture is in its line, as every drawing in HTML is: its img keeps the shape's width, height and
	 * visibility, and none of its position, margins, z-index or mso-* (until 17.3.7 it stood at its margins from whatever
	 * box held it)
	 */
	@Test
	public void aPositionedPictureIsInItsLine() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", png);
		BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png.toByteArray());
		String rel = part.getSourceRelationships().get(0).getId();
		String body = "<w:p><w:r><w:pict><v:shape style=\"position:absolute;margin-left:180pt;margin-top:252pt;width:100pt;height:50pt;"
				+ "z-index:1;mso-position-horizontal-relative:page;mso-position-vertical-relative:page\" type=\"#_x0000_t75\">"
				+ "<v:imagedata r:id=\"" + rel + "\" o:title=\"\"/></v:shape></w:pict></w:r></w:p>";
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(pkg, body, flags);
			NodeList imgs = doc.getElementsByTagName("img");
			assertEquals(flagName(flags), 1, imgs.getLength());
			assertEquals(flagName(flags), "width:100pt;height:50pt", ((Element) imgs.item(0)).getAttribute("style"));
		}
	}

	/** A picture held by a v:rect is the picture route's, as a v:shape's is: an img (CR-086 findings 14.3) */
	@Test
	public void aRectsPictureIsAnImg() throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", png);
		BinaryPartAbstractImage part = BinaryPartAbstractImage.createImagePart(pkg, png.toByteArray());
		String rel = part.getSourceRelationships().get(0).getId();
		String body = "<w:p><w:r><w:pict><v:rect style=\"position:absolute;margin-left:507pt;margin-top:342pt;width:68.5pt;height:117pt;"
				+ "z-index:1;mso-position-vertical-relative:page\" filled=\"f\" stroked=\"f\"><v:fill color2=\"#212120\"/>"
				+ "<v:imagedata r:id=\"" + rel + "\" o:title=\"x\"/></v:rect></w:pict></w:r></w:p>";
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = html(pkg, body, flags);
			assertEquals(flagName(flags), 1, doc.getElementsByTagName("img").getLength());
			assertEquals(flagName(flags), "width:68.5pt;height:117pt", ((Element) doc.getElementsByTagName("img").item(0)).getAttribute("style"));
			assertFalse(flagName(flags), doc.getDocumentElement().getTextContent().contains("null img"));
		}
	}
}
