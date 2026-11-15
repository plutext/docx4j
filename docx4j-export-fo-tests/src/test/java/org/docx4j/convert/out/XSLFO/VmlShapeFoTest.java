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
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.Document;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * A VML shape drawn in the FO, by the visitor and the XSLT alike (CR-086 phase 2): each preset element and a
 * {@code v:shape}, in a {@code w:pict} or a {@code w:object}, positioned or in its line, as SVG; not a horizontal rule
 * (phase 3), a text box's shape (phase 3) nor a shape Word draws nothing for.
 */
public class VmlShapeFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\""
			+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\"";
	private static final String SVG_NS = "http://www.w3.org/2000/svg";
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

	@Test
	public void whatThisPhaseLeavesIsNotDrawnHere() throws Exception {
		for (int flags : BOTH) {
			// a horizontal rule (phase 3), a type Word has none of, a shape with neither path nor type: nothing drawn
			// (as Word writes one, width 0 and o:hrpct, and one with a width and a stroke, which would be drawn as a rectangle)
			assertEquals(route(flags) + ": o:hr", 0, svgs(pict("<v:rect style=\"width:0;height:1.5pt\" o:hr=\"t\" o:hrstd=\"t\" fillcolor=\"#a0a0a0\" stroked=\"f\"/>"), flags));
			assertEquals(route(flags) + ": o:hr", 0, svgs(pict("<v:rect style=\"width:144pt;height:3pt\" o:hr=\"t\" o:hrpct=\"500\" fillcolor=\"red\"/>"), flags));
			assertEquals(route(flags) + ": no such type", 0, svgs(pict("<v:shape style=\"" + AT + "\" type=\"#_x0000_t9999\"/>"), flags));
			assertEquals(route(flags) + ": no geometry", 0, svgs(pict("<v:shape style=\"" + AT + "\"/>"), flags));
			// a host control's shell with no picture (D10)
			assertEquals(route(flags) + ": host control", 0, svgs(pict("<v:shapetype id=\"_x0000_t201\" coordsize=\"21600,21600\" o:spt=\"201\""
					+ " path=\"m,l,21600r21600,l21600,xe\"/><v:shape style=\"" + AT + "\" type=\"#_x0000_t201\"/>"), flags));
		}
	}
}
