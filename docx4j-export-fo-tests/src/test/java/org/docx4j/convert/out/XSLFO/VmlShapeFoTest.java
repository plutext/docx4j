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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.convert.out.fo.CapabilitySwitches;
import org.docx4j.wml.Document;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A VML shape drawn in the FO, by the visitor and the XSLT alike (CR-086 phase 2): each preset element and a
 * {@code v:shape}, in a {@code w:pict} or a {@code w:object}, positioned or in its line, as SVG; not a shape Word draws
 * nothing for. Phase 3: a text box's shape under its text, in its element's text rectangle; a picture's frame; a
 * horizontal rule.  The tests are of what docx4j writes for a renderer without the capabilities docx4j-fo-renderer
 * 2.12-docx4j.2 added; where one of those changes it, the test checks that too, switched on.
 */
public class VmlShapeFoTest {

	@Before
	public void withoutTheNewCapabilities() {
		CapabilitySwitches.noneOfThem();
	}

	@After
	public void reset() {
		CapabilitySwitches.reset();
	}

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\""
			+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\"";
	private static final String SVG_NS = "http://www.w3.org/2000/svg";
	private static final String FOX_NS = "http://xmlgraphics.apache.org/fop/extensions";
	private static final String SECT_PR = "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
			+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr>";

	/** Positioned on the page at (180, 252), 144 by 72pt */
	private static final String AT = "position:absolute;margin-left:180pt;margin-top:252pt;width:144pt;height:72pt;z-index:1;"
			+ "mso-position-horizontal-relative:page;mso-position-vertical-relative:page";

	private static String pict(String vml) {
		return "<w:p><w:r><w:pict>" + vml + "</w:pict></w:r></w:p>";
	}

	private static org.w3c.dom.Document fo(String body, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>" + body
				+ "<w:p><w:r><w:t>body text</w:t></w:r></w:p>" + SECT_PR + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	private static final int[] BOTH = { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL };

	private static String route(int flags) {
		return flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT";
	}

	private static int svgs(String body, int flags) throws Exception {
		return fo(body, flags).getElementsByTagNameNS(SVG_NS, "svg").getLength();
	}

	/** The colours the drawings fill with */
	private static java.util.Set<String> fills(org.w3c.dom.Document doc) {
		java.util.Set<String> out = new java.util.TreeSet<String>();
		NodeList all = doc.getElementsByTagNameNS(SVG_NS, "*");
		for (int i = 0; i < all.getLength(); i++) {
			String f = ((Element) all.item(i)).getAttribute("fill");
			if (f.startsWith("#") || f.startsWith("rgb")) out.add(f.toLowerCase(java.util.Locale.ROOT));
		}
		return out;
	}

	@Test
	public void eachPresetElementIsDrawn() throws Exception {
		String[] els = {
				"<v:rect style=\"" + AT + "\" fillcolor=\"#9DC3E6\"/>",
				"<v:roundrect style=\"" + AT + "\" arcsize=\".3\" fillcolor=\"#9DC3E6\"/>",
				"<v:oval style=\"" + AT + "\" fillcolor=\"#9DC3E6\"/>",
				// Word's own form of a line: from and to in the page's points, no width or height
				"<v:line style=\"position:absolute;z-index:1;mso-position-horizontal-relative:page;mso-position-vertical-relative:page\""
						+ " from=\"180pt,252pt\" to=\"324pt,324pt\"/>",
				"<v:polyline style=\"" + AT + "\" points=\"0,72pt,72pt,0,144pt,72pt\" filled=\"f\"/>",
				"<v:arc style=\"" + AT + "\" startAngle=\"0\" endAngle=\"90\" filled=\"f\"/>",
				"<v:curve style=\"" + AT + "\" from=\"0,72pt\" control1=\"36pt,0\" control2=\"108pt,0\" to=\"144pt,72pt\" filled=\"f\"/>",
				"<v:shape style=\"" + AT + "\" type=\"#_x0000_t5\" fillcolor=\"#9DC3E6\"/>",
				"<v:shape style=\"" + AT + "\" coordsize=\"21600,21600\" path=\"m0,21600l10800,0,21600,21600xe\"/>" };
		for (int flags : BOTH) {
			for (String el : els) assertEquals(route(flags) + ": " + el, 1, svgs(pict(el), flags));
		}
	}

	@Test
	public void aShapeInItsLineAndInAnObjectIsDrawn() throws Exception {
		for (int flags : BOTH) {
			assertEquals(route(flags) + ": inline", 1, svgs(pict("<v:oval style=\"width:72pt;height:36pt\" fillcolor=\"red\"/>"), flags));
			assertEquals(route(flags) + ": in a w:object", 1, svgs("<w:p><w:r><w:object w:dxaOrig=\"2880\" w:dyaOrig=\"1440\">"
					+ "<v:rect style=\"" + AT + "\" fillcolor=\"red\"/></w:object></w:r></w:p>", flags));
		}
	}

	@Test
	public void aBareLengthInItsStyleIsPixels() throws Exception {
		for (int flags : BOTH) {
			// width:144;height:72 is 108 by 54pt as Word draws it (phase 0's vs33-06); the drawing its stroke wider
			org.w3c.dom.Document doc = fo(pict("<v:rect style=\"position:absolute;margin-left:180pt;margin-top:252pt;width:144;height:72;"
					+ "mso-position-horizontal-relative:page;mso-position-vertical-relative:page\" fillcolor=\"red\"/>"), flags);
			Element ifo = (Element) doc.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", "instream-foreign-object").item(0);
			assertEquals(route(flags), "108.75pt", ifo.getAttribute("content-width"));
			assertEquals(route(flags), "54.75pt", ifo.getAttribute("content-height"));
		}
	}

	@Test
	public void itsPaintIsWords() throws Exception {
		for (int flags : BOTH) {
			// a cube: its fill and two of Word's faces (D13), lightenLess and darkenLess of 9DC3E6
			org.w3c.dom.Document doc = fo(pict("<v:shape style=\"" + AT + "\" type=\"#_x0000_t16\" fillcolor=\"#9DC3E6\"/>"), flags);
			java.util.Set<String> f = fills(doc);
			assertTrue(route(flags) + ": " + f, f.contains("#9dc3e6") || f.contains("rgb(157,195,230)"));
			assertTrue(route(flags) + ": " + f, f.contains("#b0cfeb") || f.contains("rgb(176,207,235)"));
			assertTrue(route(flags) + ": " + f, f.contains("#7e9db9") || f.contains("rgb(126,157,185)"));
		}
	}

	/**
	 * A v:imagedata that names no picture (an embosscolor alone, beside an emboss shadow: the load survey's form) leaves
	 * its element a shape, drawn (CR-086 findings 14.3); until 17.3.7 it was taken for a picture and nothing was drawn
	 */
	@Test
	public void anImagedataNamingNoPictureLeavesAShape() throws Exception {
		String[] els = {
				"<v:roundrect style=\"" + AT + "\" arcsize=\"10923f\" fillcolor=\"#f2f2f2\" stroked=\"f\">"
						+ "<v:imagedata embosscolor=\"shadow add(51)\"/><v:shadow on=\"t\" type=\"emboss\" color=\"lineOrFill darken(153)\""
						+ " color2=\"shadow add(102)\" offset=\"-1pt,-1pt\"/></v:roundrect>",
				"<v:rect style=\"" + AT + "\" fillcolor=\"#9DC3E6\"><v:imagedata o:title=\"\"/></v:rect>",
				"<v:shape style=\"" + AT + "\" type=\"#_x0000_t5\" fillcolor=\"#9DC3E6\"><v:imagedata o:title=\"\"/></v:shape>" };
		for (int flags : BOTH) {
			for (String el : els) assertEquals(route(flags) + ": " + el, 1, svgs(pict(el), flags));
			assertEquals(route(flags) + ": in a w:object", 1, svgs("<w:p><w:r><w:object>" + els[1] + "</w:object></w:r></w:p>", flags));
		}
	}

	@Test
	public void whatThisPhaseLeavesIsNotDrawnHere() throws Exception {
		for (int flags : BOTH) {
			// a type Word has none of, a shape with neither path nor type: nothing drawn
			assertEquals(route(flags) + ": no such type", 0, svgs(pict("<v:shape style=\"" + AT + "\" type=\"#_x0000_t9999\"/>"), flags));
			assertEquals(route(flags) + ": no geometry", 0, svgs(pict("<v:shape style=\"" + AT + "\"/>"), flags));
			// a host control's shell with no picture (D10)
			assertEquals(route(flags) + ": host control", 0, svgs(pict("<v:shapetype id=\"_x0000_t201\" coordsize=\"21600,21600\" o:spt=\"201\""
					+ " path=\"m,l,21600r21600,l21600,xe\"/><v:shape style=\"" + AT + "\" type=\"#_x0000_t201\"/>"), flags));
		}
	}

	// ------------------------------------------------------------------ phase 3

	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

	private static final String T202 = "<v:shapetype id=\"_x0000_t202\" coordsize=\"21600,21600\" o:spt=\"202\" path=\"m,l,21600r21600,l21600,xe\">"
			+ "<v:stroke joinstyle=\"miter\"/><v:path gradientshapeok=\"t\" o:connecttype=\"rect\"/></v:shapetype>";

	private static String textBox(String el, String attrs, String style) {
		return "<" + el + " style=\"" + style + "\" " + attrs + "><v:textbox><w:txbxContent><w:p><w:r><w:t>inside</w:t></w:r></w:p>"
				+ "</w:txbxContent></v:textbox></" + el + ">";
	}

	/** The text box's container: the block-container holding its text */
	private static Element textContainer(org.w3c.dom.Document doc) {
		NodeList all = doc.getElementsByTagNameNS(FO_NS, "block-container");
		Element found = null;
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getTextContent().contains("inside") && c.hasAttribute("start-indent") && !c.getAttribute("start-indent").equals("0pt")) found = c;
		}
		return found;
	}

	private static double pt(String v) {
		return Double.parseDouble(v.replace("pt", ""));
	}

	@Test
	public void aTextBoxsShapeIsDrawnUnderItsText() throws Exception {
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pict(T202 + textBox("v:shape", "type=\"#_x0000_t202\" fillcolor=\"#FFFF99\" strokecolor=\"red\" strokeweight=\"2pt\"", AT)), flags);
			Element c = textContainer(doc);
			assertTrue(route(flags) + ": the text box", c != null);
			// the drawing first, under the text, and no border of FOP's (setBorders, until 17.3.7)
			Element first = (Element) c.getElementsByTagNameNS(FO_NS, "block-container").item(0);
			assertEquals(route(flags), "absolute", first.getAttribute("absolute-position"));
			assertEquals(route(flags), 1, first.getElementsByTagNameNS(SVG_NS, "svg").getLength());
			assertEquals(route(flags), "", c.getAttribute("border-left-style"));
			java.util.Set<String> f = fills(doc);
			assertTrue(route(flags) + ": " + f, f.contains("#ffff99") || f.contains("rgb(255,255,153)"));
			// the text at the inset and half the stroke
			assertEquals(route(flags), 8.2, pt(c.getAttribute("start-indent")), 0.01);
			// neither filled nor stroked: nothing drawn
			doc = fo(pict(T202 + textBox("v:shape", "type=\"#_x0000_t202\" filled=\"f\" stroked=\"f\"", AT)), flags);
			assertEquals(route(flags) + ": not filled or stroked", 0, doc.getElementsByTagNameNS(SVG_NS, "svg").getLength());
		}
	}

	@Test
	public void aVerticalTextBoxsShapeIsTheBoxs() throws Exception {
		for (int flags : BOTH) {
			// layout-flow:vertical: the drawing in the unturned box, 144 by 72 (and a 1pt line's half), and the text turned in a
			// container of its own in it; FOP neither turns an absolute child of a turned container nor places it in the
			// unturned frame (cr086-phase3a's vs42 in docx4j's PDF)
			org.w3c.dom.Document doc = fo(pict(T202 + textBox("v:shape", "type=\"#_x0000_t202\" fillcolor=\"#FFFF99\" strokecolor=\"red\" strokeweight=\"1pt\"", AT)
					.replace("<v:textbox>", "<v:textbox style=\"layout-flow:vertical\">")), flags);
			Element svg = (Element) doc.getElementsByTagNameNS(SVG_NS, "svg").item(0);
			Element abs = (Element) svg.getParentNode().getParentNode().getParentNode();
			Element box = (Element) abs.getParentNode();
			assertEquals(route(flags), "", box.getAttribute("reference-orientation"));
			assertEquals(route(flags), 145, pt(abs.getAttribute("width")), 0.01);
			assertEquals(route(flags), 73, pt(abs.getAttribute("height")), 0.01);
			assertEquals(route(flags), -0.5, pt(abs.getAttribute("left")), 0.01);
			Element turned = null;
			NodeList in = box.getElementsByTagNameNS(FO_NS, "block-container");
			for (int i = 0; i < in.getLength(); i++) {
				if (((Element) in.item(i)).hasAttribute("reference-orientation")) turned = (Element) in.item(i);
			}
			assertTrue(route(flags) + ": the turned text", turned != null && turned.getTextContent().contains("inside"));
			assertEquals(route(flags), "-90", turned.getAttribute("reference-orientation"));
			// at the insets, the box's own (vs42: Word's text 4.6pt down and 8.5pt in from the right, at 2pt): the box padded
			// above by the inset and the line's half, the turned text placed in by them and not indented along its line
			assertEquals(route(flags), 3.6 + 0.5, pt(box.getAttribute("padding-top")), 0.01);
			assertEquals(route(flags), 7.2 + 0.5, pt(((Element) turned.getParentNode()).getAttribute("start-indent")), 0.01);
			assertEquals(route(flags), 0, pt(turned.getAttribute("start-indent")), 0.01);
		}
	}

	@Test
	public void aRoundedOrOvalTextBoxsTextIsInItsTextRectangle() throws Exception {
		for (int flags : BOTH) {
			// vs16-12: a v:roundrect of arcsize .3, 144 by 72, 2pt: the text 5.52pt further in, the radius on the box less the
			// insets (Word's 13.75 for the glyph); the XSLT took a v:roundrect's text box for no text box until 17.3.7
			org.w3c.dom.Document doc = fo(pict(textBox("v:roundrect", "arcsize=\".3\" fillcolor=\"#FFFF99\" strokecolor=\"red\" strokeweight=\"2pt\"", AT)), flags);
			Element c = textContainer(doc);
			assertTrue(route(flags) + ": the v:roundrect's text", c != null);
			assertEquals(route(flags), 13.72, pt(c.getAttribute("start-indent")), 0.03);
			assertEquals(route(flags), 1, c.getElementsByTagNameNS(SVG_NS, "svg").getLength());
			// vs16-13: a v:oval 144 by 100, the square inscribed in the box less the insets: 18.69pt in (Word's 18.72)
			doc = fo(pict(textBox("v:oval", "fillcolor=\"#FFFF99\" strokecolor=\"red\" strokeweight=\"2pt\"",
					AT.replace("height:72pt", "height:100pt"))), flags);
			c = textContainer(doc);
			assertTrue(route(flags) + ": the v:oval's text", c != null);
			assertEquals(route(flags), 8.2 + 18.69, pt(c.getAttribute("start-indent")), 0.03);
		}
	}

	private static final String T75 = "<v:shapetype id=\"_x0000_t75\" coordsize=\"21600,21600\" o:spt=\"75\" o:preferrelative=\"t\""
			+ " path=\"m@4@5l@4@11@9@11@9@5xe\" filled=\"f\" stroked=\"f\"><v:stroke joinstyle=\"miter\"/><v:formulas>"
			+ "<v:f eqn=\"if lineDrawn pixelLineWidth 0\"/><v:f eqn=\"sum @0 1 0\"/><v:f eqn=\"sum 0 0 @1\"/><v:f eqn=\"prod @2 1 2\"/>"
			+ "<v:f eqn=\"prod @3 21600 pixelWidth\"/><v:f eqn=\"prod @3 21600 pixelHeight\"/><v:f eqn=\"sum @0 0 1\"/><v:f eqn=\"prod @6 1 2\"/>"
			+ "<v:f eqn=\"prod @7 21600 pixelWidth\"/><v:f eqn=\"sum @8 21600 0\"/><v:f eqn=\"prod @7 21600 pixelHeight\"/>"
			+ "<v:f eqn=\"sum @10 21600 0\"/></v:formulas><v:path o:extrusionok=\"f\" gradientshapeok=\"t\" o:connecttype=\"rect\"/>"
			+ "</v:shapetype>";

	/** A package whose picture's relationship is rId-pic, with the body given */
	private static org.w3c.dom.Document foWithPicture(String body, int flags) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(24, 24, java.awt.image.BufferedImage.TYPE_INT_RGB);
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", png);
		org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage part
				= org.docx4j.openpackaging.parts.WordprocessingML.BinaryPartAbstractImage.createImagePart(pkg, png.toByteArray());
		String rel = part.getSourceRelationships().get(0).getId();
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS
				+ " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><w:body>" + body.replace("rId-pic", rel)
				+ "<w:p><w:r><w:t>body text</w:t></w:r></w:p>" + SECT_PR + "</w:body></w:document>"));
		FOSettings foSettings = Docx4J.createFOSettings();
		foSettings.setWmlPackage(pkg);
		foSettings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		Docx4J.toFO(foSettings, baos, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(baos.toByteArray()));
	}

	private static String picture(String style, String attrs) {
		return pict(T75 + "<v:shape style=\"" + style + "\" type=\"#_x0000_t75\" " + attrs + "><v:imagedata r:id=\"rId-pic\" o:title=\"\"/></v:shape>");
	}

	@Test
	public void aPicturesFrameIsDrawnWhereItsShapeIsStroked() throws Exception {
		String box = AT.replace("width:144pt;height:72pt", "width:100pt;height:100pt");
		for (int flags : BOTH) {
			// vs16-17: stroked="t", red 3pt: the frame over the picture, from -1.68 to 101.44
			org.w3c.dom.Document doc = foWithPicture(picture(box, "stroked=\"t\" strokecolor=\"red\" strokeweight=\"3pt\""), flags);
			NodeList svgs = doc.getElementsByTagNameNS(SVG_NS, "svg");
			assertEquals(route(flags) + ": the frame", 1, svgs.getLength());
			Element abs = (Element) svgs.item(0).getParentNode().getParentNode().getParentNode();
			assertEquals(route(flags), -3.18, pt(abs.getAttribute("left")), 0.01);
			assertEquals(route(flags), 106.12, pt(abs.getAttribute("width")), 0.01);
			// after the picture, so painted over it
			Element prev = (Element) abs.getPreviousSibling();
			assertEquals(route(flags), 1, prev.getElementsByTagNameNS(FO_NS, "external-graphic").getLength());
			// vs16-18: a strokecolor alone leaves the shapetype's stroked="f"
			doc = foWithPicture(picture(box, "strokecolor=\"red\" strokeweight=\"3pt\""), flags);
			assertEquals(route(flags) + ": no frame", 0, doc.getElementsByTagNameNS(SVG_NS, "svg").getLength());
			// in its line: Word draws no frame (cr086-phase3a's vs41), and the line is the unframed one's
			doc = foWithPicture(picture("width:100pt;height:100pt", "stroked=\"t\" strokecolor=\"red\" strokeweight=\"3pt\""), flags);
			Element g = (Element) doc.getElementsByTagNameNS(FO_NS, "external-graphic").item(0);
			assertEquals(route(flags), "", g.getAttribute("border-left-style"));
			assertEquals(route(flags) + ": no frame", 0, doc.getElementsByTagNameNS(SVG_NS, "svg").getLength());
		}
	}

	/**
	 * A picture held by a preset element (a Publisher-made v:rect, stroked="f", positioned) is drawn by the picture route
	 * as a v:shape's is (CR-086 findings 14.3: until 17.3.7 the route read only a v:shape, and the picture was lost)
	 */
	@Test
	public void aRectsPictureIsDrawn() throws Exception {
		String rect = pict("<v:rect style=\"" + AT + "\" filled=\"f\" stroked=\"f\"><v:imagedata r:id=\"rId-pic\" o:title=\"\"/></v:rect>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = foWithPicture(rect, flags);
			assertEquals(route(flags), 1, doc.getElementsByTagNameNS(FO_NS, "external-graphic").getLength());
		}
	}

	@Test
	public void aPictureInItsLineHasWord2003sBorders() throws Exception {
		for (int flags : BOTH) {
			// vs44-01: w10:border* single 24, red: drawn outside the picture, 2.88pt (3pt in Word's pixels)
			org.w3c.dom.Document doc = foWithPicture(pict(T75 + "<v:shape style=\"width:72pt;height:72pt\" type=\"#_x0000_t75\""
					+ " o:bordertopcolor=\"red\" o:borderleftcolor=\"red\"><v:imagedata r:id=\"rId-pic\" o:title=\"\"/>"
					+ "<w10:bordertop type=\"single\" width=\"24\"/><w10:borderleft type=\"single\" width=\"8\"/></v:shape>"), flags);
			Element g = (Element) doc.getElementsByTagNameNS(FO_NS, "external-graphic").item(0);
			assertEquals(route(flags), "solid", g.getAttribute("border-top-style"));
			assertEquals(route(flags), 2.88, pt(g.getAttribute("border-top-width")), 0.001);
			assertEquals(route(flags), "#FF0000", g.getAttribute("border-top-color").toUpperCase(java.util.Locale.ROOT));
			// vs44-03: 8 is 0.96pt
			assertEquals(route(flags), 0.96, pt(g.getAttribute("border-left-width")), 0.001);
			// a side not written isn't drawn (vs44-02)
			assertEquals(route(flags), "", g.getAttribute("border-bottom-style"));
			// positioned: none (vs44-04)
			doc = foWithPicture(pict(T75 + "<v:shape style=\"" + AT + "\" type=\"#_x0000_t75\" o:bordertopcolor=\"red\">"
					+ "<v:imagedata r:id=\"rId-pic\" o:title=\"\"/><w10:bordertop type=\"single\" width=\"24\"/></v:shape>"), flags);
			g = (Element) doc.getElementsByTagNameNS(FO_NS, "external-graphic").item(0);
			assertEquals(route(flags), "", g.getAttribute("border-top-style"));
		}
	}

	/** The rules' instream-foreign-objects */
	private static java.util.List<Element> ruleGraphics(org.w3c.dom.Document doc) {
		java.util.List<Element> out = new java.util.ArrayList<Element>();
		NodeList all = doc.getElementsByTagNameNS(FO_NS, "instream-foreign-object");
		for (int i = 0; i < all.getLength(); i++) out.add((Element) all.item(i));
		return out;
	}

	@Test
	public void aHorizontalRuleIsDrawnInItsLine() throws Exception {
		for (int flags : BOTH) {
			// vs17-01: Word's standard rule, the column's width (A4, 1 inch margins: 451.3pt, in Word's pixels 451.2), centred
			org.w3c.dom.Document doc = fo(pict("<v:rect style=\"width:0;height:1.5pt\" o:hralign=\"center\" o:hrstd=\"t\" o:hr=\"t\""
					+ " fillcolor=\"#a0a0a0\" stroked=\"f\"/>"), flags);
			java.util.List<Element> g = ruleGraphics(doc);
			assertEquals(route(flags), 1, g.size());
			assertEquals(route(flags), 451.2, pt(g.get(0).getAttribute("content-width")), 0.001);
			assertEquals(route(flags), 1.44, pt(g.get(0).getAttribute("content-height")), 0.001);
			assertEquals(route(flags), "center", ((Element) g.get(0).getParentNode()).getAttribute("text-align"));
			// the bevel: A0A0A0 and E3E3E3 lines over the fill
			java.util.Set<String> f = fills(doc);
			assertTrue(route(flags) + ": " + f, f.contains("#e3e3e3") || f.contains("rgb(227,227,227)"));
			// vs17-02 to -04, -07, -14: o:hrpct, the style's width not read, aligned; no o:hrstd, no bevel
			doc = fo(pict("<v:rect style=\"width:200pt;height:1.5pt\" o:hrpct=\"500\" o:hralign=\"right\" o:hr=\"t\" fillcolor=\"#a0a0a0\" stroked=\"f\"/>"), flags);
			g = ruleGraphics(doc);
			assertEquals(route(flags), 225.6, pt(g.get(0).getAttribute("content-width")), 0.001);
			assertEquals(route(flags), "end", ((Element) g.get(0).getParentNode()).getAttribute("text-align"));
			f = fills(doc);
			assertTrue(route(flags) + ": " + f, !f.contains("#e3e3e3") && !f.contains("rgb(227,227,227)"));
			// vs17-01's line: an 11pt paragraph at 1.15, its leading (2.01pt) above the rule (WordLayoutFixups.ruleLines)
			doc = fo("<w:p><w:pPr><w:spacing w:line=\"276\" w:lineRule=\"auto\"/><w:rPr><w:sz w:val=\"22\"/></w:rPr></w:pPr><w:r>"
					+ "<w:rPr><w:sz w:val=\"22\"/></w:rPr><w:pict><v:rect style=\"width:0;height:1.5pt\" o:hralign=\"center\" o:hrstd=\"t\" o:hr=\"t\""
					+ " fillcolor=\"#a0a0a0\" stroked=\"f\"/></w:pict></w:r></w:p>", flags);
			g = ruleGraphics(doc);
			double leading = pt(g.get(0).getAttribute("baseline-shift"));
			assertTrue(route(flags) + ": " + leading, leading < -1);
			// vs17-12: stroked (black 0.75pt), its foot the fill's, not the stroke's: down by the stroke's half too
			doc = fo("<w:p><w:pPr><w:spacing w:line=\"276\" w:lineRule=\"auto\"/><w:rPr><w:sz w:val=\"22\"/></w:rPr></w:pPr><w:r>"
					+ "<w:rPr><w:sz w:val=\"22\"/></w:rPr><w:pict><v:rect style=\"width:0;height:4pt\" o:hralign=\"center\" o:hrstd=\"t\" o:hr=\"t\""
					+ " fillcolor=\"#a0a0a0\"/></w:pict></w:r></w:p>", flags);
			g = ruleGraphics(doc);
			assertEquals(route(flags), leading - 0.375, pt(g.get(0).getAttribute("baseline-shift")), 0.002);
		}
	}

	// ------------------------------------------------------------------ phase 4

	/** A group positioned on the page at (180, 252), 200 by 100 pt, of 1,000 by 500 */
	private static String group(String members) {
		return "<v:group style=\"position:absolute;margin-left:180pt;margin-top:252pt;width:200pt;height:100pt;z-index:1;"
				+ "mso-position-horizontal-relative:page;mso-position-vertical-relative:page\" coordsize=\"1000,500\">" + members
				+ "</v:group>";
	}

	private static String boxed(String word, String style) {
		return "<v:shape style=\"position:absolute;" + style + "\" type=\"#_x0000_t202\" fillcolor=\"#FFFF99\" strokecolor=\"red\""
				+ " strokeweight=\"2pt\"><v:textbox><w:txbxContent><w:p><w:r><w:t>" + word + "</w:t></w:r></w:p></w:txbxContent>"
				+ "</v:textbox></v:shape>";
	}

	/** The block-container whose own text is this word's, at its innermost */
	private static Element holding(org.w3c.dom.Document doc, String word) {
		NodeList all = doc.getElementsByTagNameNS(FO_NS, "block-container");
		Element found = null;
		for (int i = 0; i < all.getLength(); i++) {
			Element c = (Element) all.item(i);
			if (c.getTextContent().trim().equals(word)) found = c;
		}
		return found;
	}

	/**
	 * vs18's forms: a group's shapes in one drawing, nested groups' too, and each text box's text in a container at its
	 * shape's box, set in by its inset and half its stroke (vs18-11: the text lost by both routes until phase 4)
	 */
	@Test
	public void aGroupIsOneDrawingWithItsTextBoxesText() throws Exception {
		String g = T202 + group("<v:rect style=\"position:absolute;left:0;top:0;width:100;height:100\" fillcolor=\"#9DC3E6\"/>"
				+ boxed("first", "left:100;top:100;width:800;height:150")
				+ "<v:group style=\"position:absolute;left:0;top:250;width:1000;height:250\" coordsize=\"100,100\">"
				+ boxed("second", "left:50;top:0;width:50;height:100") + "</v:group>");
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pict(g), flags);
			assertEquals(route(flags) + ": one drawing", 1, doc.getElementsByTagNameNS(SVG_NS, "svg").getLength());
			java.util.Set<String> f = fills(doc);
			assertTrue(route(flags) + ": " + f, f.contains("#9dc3e6") || f.contains("rgb(157,195,230)"));
			assertTrue(route(flags) + ": " + f, f.contains("#ffff99") || f.contains("rgb(255,255,153)"));
			Element first = holding(doc, "first");
			assertTrue(route(flags) + ": the first text box's text", first != null);
			// at (20, 20) in the group, 160 by 30, the text in by 7.2 and 3.6 and the 2pt line's half
			assertEquals(route(flags), "absolute", first.getAttribute("absolute-position"));
			assertEquals(route(flags), 20, pt(first.getAttribute("left")), 1e-6);
			assertEquals(route(flags), 20, pt(first.getAttribute("top")) - pt(first.getAttribute("padding-top")), 1e-6);
			assertEquals(route(flags), 8.2, pt(first.getAttribute("start-indent")), 1e-6);
			assertEquals(route(flags), 4.6, pt(first.getAttribute("padding-top")), 1e-6);
			// the inner group's: (100, 50) in the group, 100 by 50
			Element second = holding(doc, "second");
			assertTrue(route(flags) + ": the nested text box's text", second != null);
			assertEquals(route(flags), 100, pt(second.getAttribute("left")), 1e-6);
			assertEquals(route(flags), 50, pt(second.getAttribute("top")) - pt(second.getAttribute("padding-top")), 1e-6);
			// both in the group's container, after its drawing
			assertTrue(route(flags), first.getParentNode() == second.getParentNode());
			Element drawing = (Element) ((Element) first.getParentNode()).getElementsByTagNameNS(FO_NS, "block-container").item(0);
			assertEquals(route(flags), 1, drawing.getElementsByTagNameNS(SVG_NS, "svg").getLength());
		}
	}

	/** vs18-10: a group in a w:object is drawn as one in a w:pict; a group in its line is a drawing in its line */
	@Test
	public void aGroupInAnObjectAndInItsLine() throws Exception {
		String members = "<v:rect style=\"position:absolute;left:100;top:100;width:400;height:300\" fillcolor=\"red\"/>"
				+ "<v:oval style=\"position:absolute;left:500;top:100;width:400;height:300\" fillcolor=\"red\"/>";
		for (int flags : BOTH) {
			assertEquals(route(flags) + ": in a w:object", 1, svgs("<w:p><w:r><w:object w:dxaOrig=\"4000\" w:dyaOrig=\"2000\">"
					+ group(members) + "</w:object></w:r></w:p>", flags));
			org.w3c.dom.Document doc = fo(pict("<v:group style=\"width:200pt;height:100pt\" coordsize=\"1000,500\">" + members + "</v:group>"),
					flags);
			NodeList ifo = doc.getElementsByTagNameNS(FO_NS, "instream-foreign-object");
			assertEquals(route(flags) + ": inline", 1, ifo.getLength());
			// the drawing's bounds: the two shapes, 160 by 60 and the default 0.75pt line
			assertEquals(route(flags), 160.75, pt(((Element) ifo.item(0)).getAttribute("content-width")), 1e-6);
			for (org.w3c.dom.Node n = ifo.item(0).getParentNode(); n instanceof Element; n = n.getParentNode()) {
				assertEquals(route(flags) + ": in its line", "", ((Element) n).getAttribute("absolute-position"));
			}
		}
	}

	/** What Word draws nothing of draws nothing: a group of a host control's shell (D10) and a typeless, pathless shape */
	@Test
	public void aGroupOfNothingDrawnIsNothing() throws Exception {
		String g = group("<v:shapetype id=\"_x0000_t201\" coordsize=\"21600,21600\" o:spt=\"201\" path=\"m,l,21600r21600,l21600,xe\"/>"
				+ "<v:shape style=\"position:absolute;left:0;top:0;width:500;height:500\" type=\"#_x0000_t201\"/>"
				+ "<v:shape style=\"position:absolute;left:500;top:0;width:500;height:500\"/>");
		for (int flags : BOTH) assertEquals(route(flags), 0, svgs(pict(g), flags));
	}

	/**
	 * A group is wrapped by its own w10:wrap, as a VML text box is (TextBoxLayoutTest): 400 of the column's 451.3pt
	 * leave no room beside it, so the text clears it, its height reserved below its offset; unwrapped, it isn't
	 */
	@Test
	public void aGroupIsWrappedByItsOwnWrap() throws Exception {
		String g = "<v:group style=\"position:absolute;margin-left:100pt;margin-top:90pt;width:400pt;height:30pt;"
				+ "mso-position-horizontal:absolute;mso-position-horizontal-relative:text;mso-position-vertical:absolute;"
				+ "mso-position-vertical-relative:text\" coordsize=\"1000,500\"><v:rect style=\"position:absolute;left:0;top:0;width:1000;"
				+ "height:500\" fillcolor=\"red\"/>WRAP</v:group>";
		for (int flags : BOTH) {
			assertTrue(route(flags) + ": wrapped square", reserved(fo(pict(g.replace("WRAP", "<w10:wrap type=\"square\"/>")), flags)));
			assertTrue(route(flags) + ": not wrapped", !reserved(fo(pict(g.replace("WRAP", "")), flags)));
		}
	}

	/** Whether a container reserves the group's 30pt below its 90pt offset, holding its drawing there (CR-086 phase
	 *  4a: the box positioned in the reservation at its offset, not set in by it) */
	private static boolean reserved(org.w3c.dom.Document doc) {
		return reserved(doc, "120pt", "90pt");
	}

	private static boolean reserved(org.w3c.dom.Document doc, String height, String top) {
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, "block-container");
		for (int i = 0; i < nl.getLength(); i++) {
			Element el = (Element) nl.item(i);
			if (!height.equals(el.getAttribute("height")) || el.getElementsByTagNameNS(SVG_NS, "svg").getLength() != 1) continue;
			Element box = firstChildElement(el);
			if (box != null && "absolute".equals(box.getAttribute("absolute-position")) && top.equals(box.getAttribute("top"))) {
				return true;
			}
		}
		return false;
	}

	private static Element firstChildElement(Element el) {
		for (org.w3c.dom.Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	/**
	 * A box wrapped top and bottom whose vertical reference is a value Word's VML doesn't define (a load-survey
	 * document's mso-position-vertical-relative:paragraph, which docx4j reads as the page) is no obstacle, as before
	 * phase 4a: cleared at the page's top it took the page's first paragraphs below it, a page more, where what Word
	 * does with the value is unmeasured.  One relative to the page is, where the renderer has obstacles.
	 */
	@Test
	public void aTopAndBottomBoxOfAnUnknownReferenceIsNoObstacle() throws Exception {
		String style = "position:absolute;margin-left:0;margin-top:35pt;width:400pt;height:60pt;"
				+ "mso-position-horizontal-relative:text;mso-position-vertical-relative:REL";
		String wrap = "</v:shape>";
		for (int flags : BOTH) {
			String odd = pict(T202 + textBox("v:shape", "type=\"#_x0000_t202\"", style.replace("REL", "paragraph"))
					.replace(wrap, "<w10:wrap type=\"topAndBottom\"/>" + wrap));
			assertFalse(route(flags), XmlUtils.w3CDomNodeToString(fo(odd, flags)).contains("top-and-bottom"));
			if (!org.docx4j.convert.out.fo.FopCapabilities.has(org.docx4j.convert.out.fo.FopCapabilities.Capability.OBSTACLES_IN_THE_LINE)) continue;
			String page = odd.replace("vertical-relative:paragraph", "vertical-relative:page");
			assertTrue(route(flags), XmlUtils.w3CDomNodeToString(fo(page, flags)).contains("top-and-bottom"));
		}
	}

	/**
	 * Wrapped top and bottom, a box's wrap reaches the fixups as such, not as square (CR-086 phase 4a, findings 13.1):
	 * a narrow group at its paragraph's top, which Word clears every line from (p4a-22: 144pt wide as one across the
	 * column), reserves its height, where as square a box that narrow took none.
	 */
	@Test
	public void aNarrowGroupWrappedTopAndBottomReservesItsHeight() throws Exception {
		String g = "<v:group style=\"position:absolute;margin-left:0;margin-top:0;width:144pt;height:30pt;"
				+ "mso-position-horizontal-relative:text;mso-position-vertical-relative:text\" coordsize=\"1000,500\">"
				+ "<v:rect style=\"position:absolute;left:0;top:0;width:1000;height:500\" fillcolor=\"red\"/>WRAP</v:group>";
		for (int flags : BOTH) {
			assertTrue(route(flags) + ": top and bottom",
					reserved(fo(pict(g.replace("WRAP", "<w10:wrap type=\"topAndBottom\"/>")), flags), "30pt", "0pt"));
			assertFalse(route(flags) + ": square", reserved(fo(pict(g.replace("WRAP", "<w10:wrap type=\"square\"/>")), flags), "30pt", "0pt"));
			// the band runs on past the box by its distance below (p4a-47: mso-wrap-distance-bottom 12pt)
			String apart = g.replace("mso-position-vertical-relative:text", "mso-position-vertical-relative:text;mso-wrap-distance-bottom:12pt");
			assertTrue(route(flags) + ": distance below",
					reserved(fo(pict(apart.replace("WRAP", "<w10:wrap type=\"topAndBottom\"/>")), flags), "42pt", "0pt"));
			// with fop/CR-050's anchored bands (2.12-docx4j.2) the renderer makes the band: the box marked as one Word
			// places, wrapped top and bottom, its distance below the band's to run on by (marked where Word layout is on)
			if (!CapabilitySwitches.marksWritten()) continue;
			CapabilitySwitches.anchoredBand(true);
			Element band = markedBand(fo(pict(g.replace("WRAP", "<w10:wrap type=\"topAndBottom\"/>")), flags));
			assertNotNull(route(flags) + ": marked", band);
			assertEquals(route(flags), "30pt", band.getAttribute("height"));
			assertEquals(route(flags), "0pt 0pt 0pt 0pt", band.getAttributeNS(FOX_NS, "wrap-distances"));
			band = markedBand(fo(pict(apart.replace("WRAP", "<w10:wrap type=\"topAndBottom\"/>")), flags));
			assertNotNull(route(flags) + ": marked", band);
			assertEquals(route(flags) + ": distance below", "0pt 12pt 0pt 0pt", band.getAttributeNS(FOX_NS, "wrap-distances"));
			assertNull(route(flags) + ": square is no band", markedBand(fo(pict(g.replace("WRAP", "<w10:wrap type=\"square\"/>")), flags)));
			CapabilitySwitches.anchoredBand(false);
		}
	}

	/** The positioned container marked as a band Word places, wrapped top and bottom, or null */
	private static Element markedBand(org.w3c.dom.Document doc) {
		NodeList nl = doc.getElementsByTagNameNS(FO_NS, "block-container");
		for (int i = 0; i < nl.getLength(); i++) {
			Element el = (Element) nl.item(i);
			org.w3c.dom.NamedNodeMap m = el.getAttributes();
			for (int j = 0; j < m.getLength(); j++) {
				if ("anchored-band".equals(m.item(j).getLocalName()) && "word".equals(m.item(j).getNodeValue())
						&& "top-and-bottom".equals(el.getAttributeNS(FOX_NS, "wrap"))) return el;
			}
		}
		return null;
	}

	/**
	 * A v:line of no length with flat caps paints nothing, and no SVG is written for it: one of no width FOP scaled by
	 * NaN, which left its page unreadable (a load-survey document, its line in a text box in a group, phase 4)
	 */
	@Test
	public void aLineOfNoLengthWritesNoDrawing() throws Exception {
		String line = "<v:line style=\"position:absolute;z-index:1;mso-position-horizontal-relative:page;mso-position-vertical-relative:page\""
				+ " from=\"200pt,300pt\" to=\"200pt,300pt\" strokeweight=\"2pt\"/>";
		for (int flags : BOTH) {
			assertEquals(route(flags) + ": positioned", 0, svgs(pict(line), flags));
			assertEquals(route(flags) + ": in its line", 0, svgs(pict(line.replace("position:absolute;", "")), flags));
		}
	}

	/**
	 * A text box in a group is set in its element's text rectangle as one alone is (phase 3, FOShapes.vmlTextInsets): a
	 * v:oval's text in its inscribed square, taken of the box less the insets and the stroke's half
	 */
	@Test
	public void aTextBoxInAGroupIsInItsTextRectangle() throws Exception {
		String box = "<EL style=\"position:absolute;left:LEFT;top:0;width:500;height:500\" fillcolor=\"#FFFF99\"><v:textbox><w:txbxContent>"
				+ "<w:p><w:r><w:t>WORD</w:t></w:r></w:p></w:txbxContent></v:textbox></EL>";
		String g = group(box.replace("EL", "v:rect").replace("LEFT", "0").replace("WORD", "square")
				+ box.replace("EL", "v:oval").replace("LEFT", "500").replace("WORD", "round"));
		for (int flags : BOTH) {
			org.w3c.dom.Document doc = fo(pict(g), flags);
			// each 100 by 50pt; inside the 7.2 and 3.6pt insets and the 0.75pt line's half, 84.85 by 42.05
			Element square = holding(doc, "square"), round = holding(doc, "round");
			assertEquals(route(flags), 7.575, pt(square.getAttribute("start-indent")), 0.01);
			assertEquals(route(flags), 7.575 + 84.85 * 3163 / 21600, pt(round.getAttribute("start-indent")), 0.01);
		}
	}
}
