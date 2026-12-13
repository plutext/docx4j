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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import org.docx4j.Docx4J;
import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.wml.Document;
import org.docx4j.wml.Ftr;
import org.docx4j.wml.Hdr;
import org.junit.After;
import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Word's page-number frame in a header or footer, on the next paragraph's line (CR-099 phase 1,
 * {@code WordLayoutFixups.pageNumberFrameOnNextLine}), in the shapes of gold-w22's footer-field-frame-* probes, where
 * Word sets the number on the text's line at the frame's x and adds no height for it.  The FO is read: the number in a
 * zero-height container at the start of the text's block, aligned as the frame is.
 */
public class PageNumberFrameFoTest {

	private static final String NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
			+ "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"";
	private static final String FO = "http://www.w3.org/1999/XSL/Format";
	private static final int[] ROUTES = { Docx4J.FLAG_EXPORT_PREFER_XSL, Docx4J.FLAG_EXPORT_PREFER_NONXSL };
	private static final String MEASURED = "docx4j.convert.out.fo.measuredRegionExtents";
	private static final String FRAMES = "docx4j.convert.out.fo.frames.position";

	@After
	public void reset() {
		Docx4jProperties.getProperties().remove(MEASURED);
		Docx4jProperties.getProperties().remove(FRAMES);
		CapabilitySwitches.staticContentWrap(null);
	}

	/** What Insert Page Number writes: the frame, then the PAGE field. */
	private static String framed(String framePr) {
		return "<w:p><w:pPr><w:pStyle w:val=\"Footer\"/>" + framePr + "</w:pPr>"
				+ "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> PAGE </w:instrText></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>1</w:t></w:r>"
				+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>";
	}

	private static String frameRight(String wrap) {
		return framed("<w:framePr w:wrap=\"" + wrap + "\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"right\" w:y=\"1\"/>");
	}

	private static final String TEXT = "<w:p><w:pPr><w:pStyle w:val=\"Footer\"/></w:pPr><w:r><w:t>the footer's text</w:t></w:r></w:p>";

	private static WordprocessingMLPackage pkg(String header, String footer, String body) throws Exception {
		WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
		String refs = "";
		if (header != null) {
			HeaderPart hp = new HeaderPart(new PartName("/word/header1.xml"));
			hp.setPackage(pkg);
			hp.setJaxbElement((Hdr) XmlUtils.unmarshalString("<w:hdr " + NS + ">" + header + "</w:hdr>",
					org.docx4j.jaxb.Context.jc, Hdr.class));
			refs += "<w:headerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(hp).getId() + "\"/>";
		}
		if (footer != null) {
			FooterPart fp = new FooterPart(new PartName("/word/footer1.xml"));
			fp.setPackage(pkg);
			fp.setJaxbElement((Ftr) XmlUtils.unmarshalString("<w:ftr " + NS + ">" + footer + "</w:ftr>",
					org.docx4j.jaxb.Context.jc, Ftr.class));
			refs += "<w:footerReference w:type=\"default\" r:id=\"" + pkg.getMainDocumentPart().addTargetPart(fp).getId() + "\"/>";
		}
		pkg.getMainDocumentPart().setJaxbElement((Document) XmlUtils.unmarshalString("<w:document " + NS + "><w:body>"
				+ (body == null ? "<w:p><w:r><w:t>body</w:t></w:r></w:p>" : body)
				+ "<w:sectPr>" + refs + "<w:pgSz w:w=\"12240\" w:h=\"15840\"/>"
				+ "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1152\" w:left=\"1440\" w:header=\"720\" w:footer=\"720\"/>"
				+ "</w:sectPr></w:body></w:document>"));
		return pkg;
	}

	private static org.w3c.dom.Document fo(String header, String footer, String body, int flags) throws Exception {
		Docx4jProperties.setProperty(MEASURED, "true"); // no extent pre-pass: the FO is all that is read
		FOSettings settings = Docx4J.createFOSettings();
		settings.setOpcPackage(pkg(header, footer, body));
		settings.setApacheFopMime(FOSettings.INTERNAL_FO_MIME);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Docx4J.toFO(settings, out, flags);
		return XmlUtils.getNewDocumentBuilder().parse(new ByteArrayInputStream(out.toByteArray()));
	}

	private static String route(int flags) {
		return flags == Docx4J.FLAG_EXPORT_PREFER_XSL ? "XSLT" : "visitor";
	}

	/** The one fo:page-number under a static content whose flow-name holds {@code region} ("before", "after"). */
	private static Element pageNumber(org.w3c.dom.Document fo, String region) {
		Element found = null;
		NodeList all = fo.getElementsByTagNameNS(FO, "page-number");
		for (int i = 0; i < all.getLength(); i++) {
			for (Node n = all.item(i); n instanceof Element; n = n.getParentNode()) {
				if (FO.equals(n.getNamespaceURI()) && "static-content".equals(n.getLocalName())
						&& ((Element) n).getAttribute("flow-name").contains(region)) {
					assertNull("one page number", found);
					found = (Element) all.item(i);
				}
			}
		}
		assertNotNull("a page number in the " + region + " region", found);
		return found;
	}

	/** The paragraph block the page number is in. */
	private static Element block(Element pageNumber) {
		Node n = pageNumber;
		while (n != null && !(FO.equals(n.getNamespaceURI()) && "block".equals(n.getLocalName()))) n = n.getParentNode();
		return (Element) n;
	}

	/** The absolutely positioned container holding the frame's block, or null where the frame was left in the flow. */
	private static Element abs(Element frameBlock) {
		Node p = frameBlock.getParentNode();
		if (p instanceof Element && "block-container".equals(p.getLocalName())
				&& "absolute".equals(((Element) p).getAttribute("absolute-position"))) {
			return (Element) p;
		}
		return null;
	}

	/** The zero-height wrapper round that container, or null where the frame was left in the flow. */
	private static Element holder(Element frameBlock) {
		Element abs = abs(frameBlock);
		if (abs == null) return null;
		Node w = abs.getParentNode();
		if (w instanceof Element && "block-container".equals(w.getLocalName()) && "0pt".equals(((Element) w).getAttribute("height"))) {
			return (Element) w;
		}
		return null;
	}

	private static String text(Node n) {
		return n.getTextContent().replace(' ', ' ').trim();
	}

	/** wrap none and around, xAlign right: the number at the start of the text's block, aligned to the end. */
	@Test
	public void rightFrameSharesTheTextsLine() throws Exception {
		for (int flags : ROUTES) {
			for (String wrap : new String[] { "none", "around" }) {
				Element frame = block(pageNumber(fo(null, frameRight(wrap) + TEXT, null, flags), "after"));
				Element holder = holder(frame);
				assertNotNull(route(flags) + " " + wrap + ": in a zero-height container", holder);
				assertEquals(route(flags), "visible", holder.getAttribute("overflow"));
				Element anchor = (Element) holder.getParentNode();
				assertEquals(route(flags) + " " + wrap + ": the container begins the text's block", holder,
						firstElement(anchor));
				assertTrue(route(flags) + ": the text's block", text(anchor).endsWith("the footer's text"));
				assertEquals(route(flags), "end", frame.getAttribute("text-align"));
				assertEquals(route(flags), "0pt", frame.getAttribute("start-indent"));
				assertEquals(route(flags), "0pt", frame.getAttribute("end-indent"));
				Element abs = abs(frame);
				// the form's w:y="1", a twentieth of a point (a w:y is the frame's offset from the line since CR-099 phase 6)
				assertEquals(route(flags) + ": at the wrapper's top", 0, WordLayoutFixups.lengthPt(abs.getAttribute("top")), 0.051);
				assertEquals(route(flags) + ": no width: the region's, page by page", "", abs.getAttribute("width"));
				assertEquals(route(flags), 0, WordLayoutFixups.lengthPt(abs.getAttribute("left")), 0.001);
				assertEquals(route(flags), 0, WordLayoutFixups.lengthPt(abs.getAttribute("right")), 0.001);
			}
		}
	}

	private static Element firstElement(Element el) {
		for (Node n = el.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element) return (Element) n;
		}
		return null;
	}

	/** xAlign center and left. */
	@Test
	public void centreAndLeft() throws Exception {
		for (int flags : ROUTES) {
			String centre = framed("<w:framePr w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"center\" w:y=\"1\"/>");
			Element frame = block(pageNumber(fo(null, centre + TEXT, null, flags), "after"));
			assertNotNull(route(flags), holder(frame));
			assertEquals(route(flags), "center", frame.getAttribute("text-align"));
			String left = framed("<w:framePr w:wrap=\"none\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"left\" w:y=\"1\"/>");
			frame = block(pageNumber(fo(null, left + TEXT, null, flags), "after"));
			assertNotNull(route(flags), holder(frame));
			assertEquals(route(flags), "start", frame.getAttribute("text-align"));
		}
	}

	/** hAnchor page, w:x 10599: the number starts 529.95pt from the page's left edge (the container at the page's). */
	@Test
	public void pageAnchoredX() throws Exception {
		for (int flags : ROUTES) {
			String px = framed("<w:framePr w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"page\" w:x=\"10599\" w:y=\"1\"/>");
			Element frame = block(pageNumber(fo(null, px + TEXT, null, flags), "after"));
			assertNotNull(route(flags), holder(frame));
			assertEquals(route(flags), "start", frame.getAttribute("text-align"));
			assertEquals(route(flags), 529.95, WordLayoutFixups.lengthPt(frame.getAttribute("start-indent")), 0.01);
			assertEquals(route(flags) + ": the page's left edge", -72, WordLayoutFixups.lengthPt(abs(frame).getAttribute("left")), 0.01);
			assertEquals(route(flags) + ": past the page's right edge by 72pt, room for the number",
					-144, WordLayoutFixups.lengthPt(abs(frame).getAttribute("right")), 0.01);
		}
	}

	/** The frame alone: the container takes its place, with nothing after it. */
	@Test
	public void frameAlone() throws Exception {
		for (int flags : ROUTES) {
			Element frame = block(pageNumber(fo(null, frameRight("none"), null, flags), "after"));
			Element holder = holder(frame);
			assertNotNull(route(flags), holder);
			assertEquals(route(flags) + ": straight in the static content", "static-content",
					holder.getParentNode().getLocalName());
		}
	}

	/** In a header, and inside a docPartObj content control, the same. */
	@Test
	public void headerAndContentControl() throws Exception {
		for (int flags : ROUTES) {
			Element frame = block(pageNumber(fo(frameRight("none") + TEXT, null, null, flags), "before"));
			assertNotNull(route(flags) + ": header", holder(frame));
			String sdt = "<w:sdt><w:sdtPr><w:docPartObj><w:docPartGallery w:val=\"Page Numbers (Bottom of Page)\"/>"
					+ "<w:docPartUnique/></w:docPartObj></w:sdtPr><w:sdtContent>" + frameRight("around") + TEXT
					+ "</w:sdtContent></w:sdt>";
			frame = block(pageNumber(fo(null, sdt, null, flags), "after"));
			assertNotNull(route(flags) + ": content control", holder(frame));
			assertEquals(route(flags), "end", frame.getAttribute("text-align"));
		}
	}

	/**
	 * A frame with a width, and one with a w:y, are set on the next paragraph's line too (CR-099 phase 6, D1 (a); round
	 * frshapes fs01 to fs03: FrameShapesPdfTest): a container of the frame's width, and one offset by its w:y.  Until
	 * then both stayed in the flow.  (A frame of two paragraphs still does: fs09, FrameShapesPdfTest.)
	 */
	@Test
	public void aWidthAndAnOffsetAreSetOnTheLineToo() throws Exception {
		for (int flags : ROUTES) {
			String wide = framed("<w:framePr w:w=\"1440\" w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"right\" w:y=\"1\"/>");
			Element frame = block(pageNumber(fo(null, wide + TEXT, null, flags), "after"));
			assertNotNull(route(flags) + ": w:w", holder(frame));
			assertEquals(route(flags) + ": the frame's width", 72, WordLayoutFixups.lengthPt(abs(frame).getAttribute("width")), 0.001);
			String low = framed("<w:framePr w:wrap=\"none\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"right\" w:y=\"400\"/>");
			frame = block(pageNumber(fo(null, low + TEXT, null, flags), "after"));
			assertNotNull(route(flags) + ": w:y 20pt", holder(frame));
			assertEquals(route(flags) + ": 20pt below the line", 20, WordLayoutFixups.lengthPt(abs(frame).getAttribute("top")), 0.001);
		}
	}

	/**
	 * A frame of text, no page number in it, is set on the next paragraph's line as the page-number form is (17.3.9;
	 * round tier2, t2f03: FramePlacementPdfTest).  Until then it stayed in the flow (CR-099 D1 (b)).
	 */
	@Test
	public void aFrameOfTextIsSetOnTheLineToo() throws Exception {
		for (int flags : ROUTES) {
			String words = "<w:p><w:pPr><w:pStyle w:val=\"Footer\"/><w:framePr w:wrap=\"around\" w:vAnchor=\"text\" "
					+ "w:hAnchor=\"margin\" w:xAlign=\"right\"/></w:pPr><w:r><w:t>framed words</w:t></w:r></w:p>";
			org.w3c.dom.Document fo = fo(null, words + TEXT, null, flags);
			NodeList containers = fo.getElementsByTagNameNS(FO, "block-container");
			boolean placed = false;
			for (int i = 0; i < containers.getLength(); i++) {
				Element c = (Element) containers.item(i);
				if (text(c).contains("framed words") && c.getAttribute("absolute-position").length() > 0) placed = true;
			}
			assertTrue(route(flags) + ": the frame of text in a positioned container", placed);
		}
	}

	private static final String FOX = "http://xmlgraphics.apache.org/fop/extensions";

	/** A frame of text with a space after (8pt), then the footer's text. */
	private static String words(String framePr) {
		return "<w:p><w:pPr><w:pStyle w:val=\"Footer\"/>" + framePr + "<w:spacing w:before=\"120\" w:after=\"160\"/></w:pPr>"
				+ "<w:r><w:t>framed words</w:t></w:r></w:p>";
	}

	/** The block of the frame of {@link #words}. */
	private static Element wordsBlock(org.w3c.dom.Document fo) {
		NodeList blocks = fo.getElementsByTagNameNS(FO, "block");
		Element found = null;
		for (int i = 0; i < blocks.getLength(); i++) {
			Element b = (Element) blocks.item(i);
			if (text(b).equals("framed words")) found = b;     // the innermost: the last in document order
		}
		assertNotNull("the frame's block", found);
		return found;
	}

	/**
	 * The next paragraph's lines go round a frame which wraps (CR-099 phase 6 step 2, fs06), on a renderer which lays
	 * static content's lines round a marked container (fop/CR-087, static-content-wrap): the frame's container carries
	 * fox:wrap square, both sides, its distances the frame's w:vSpace and w:hSpace, and no width where the frame states
	 * none; the frame's block keeps its space after, retained, which is part of the band in Word.  An absent w:wrap
	 * is around (round frshapes2, fn02).  w:wrap none is not marked (fs12), nor is a frame alone, nor anything without
	 * the capability.  The frame's block keeps its space before on any renderer (frshapes2, fb01 and fb02: the
	 * frame's text is that far down in the frame).
	 */
	@Test
	public void aWrappingFrameIsMarkedForTheRenderer() throws Exception {
		String right = "w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"right\"/>";
		for (int flags : ROUTES) {
			CapabilitySwitches.staticContentWrap(true);
			for (String wrap : new String[] { "around", "auto", "tight", "through" }) {
				Element frame = wordsBlock(fo(null, words("<w:framePr w:wrap=\"" + wrap + "\" " + right) + TEXT, null, flags));
				Element abs = abs(frame);
				assertNotNull(route(flags) + " " + wrap + ": placed", holder(frame));
				assertEquals(route(flags) + " " + wrap, "square", abs.getAttributeNS(FOX, "wrap"));
				assertEquals(route(flags) + " " + wrap, "both", abs.getAttributeNS(FOX, "wrap-sides"));
				assertEquals(route(flags) + " " + wrap, "0pt 0pt 0pt 0pt", abs.getAttributeNS(FOX, "wrap-distances"));
				assertEquals(route(flags) + " " + wrap + ": no width", "", abs.getAttribute("width"));
				assertEquals(route(flags) + " " + wrap + ": the space after", 8, WordLayoutFixups.lengthPt(frame.getAttribute("space-after")), 0.001);
				assertEquals(route(flags) + " " + wrap, "retain", frame.getAttribute("space-after.conditionality"));
				assertEquals(route(flags) + " " + wrap + ": the space before", 6, WordLayoutFixups.lengthPt(frame.getAttribute("space-before")), 0.001);
				assertEquals(route(flags) + " " + wrap, "retain", frame.getAttribute("space-before.conditionality"));
			}
			// no w:wrap: around
			Element absent = abs(wordsBlock(fo(null, words("<w:framePr " + right) + TEXT, null, flags)));
			assertEquals(route(flags) + ": no w:wrap", "square", absent.getAttributeNS(FOX, "wrap"));
			// its distances
			Element spaced = abs(wordsBlock(fo(null, words("<w:framePr w:hSpace=\"180\" w:vSpace=\"60\" w:wrap=\"around\" " + right) + TEXT, null, flags)));
			assertEquals(route(flags) + ": before after start end", "3pt 3pt 9pt 9pt", spaced.getAttributeNS(FOX, "wrap-distances"));
			// with a width: marked, the width stated
			Element wide = abs(wordsBlock(fo(null, words("<w:framePr w:w=\"1440\" w:wrap=\"around\" " + right) + TEXT, null, flags)));
			assertEquals(route(flags) + ": w:w", "square", wide.getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags) + ": w:w", 72, WordLayoutFixups.lengthPt(wide.getAttribute("width")), 0.001);
			// none: the text runs under it
			Element none = wordsBlock(fo(null, words("<w:framePr w:wrap=\"none\" " + right) + TEXT, null, flags));
			assertNotNull(route(flags) + " none: placed", holder(none));
			assertEquals(route(flags) + " none", "", abs(none).getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags) + " none", "", none.getAttribute("space-after"));
			// alone: no paragraph to lay round it
			Element alone = wordsBlock(fo(null, words("<w:framePr w:wrap=\"around\" " + right), null, flags));
			assertNotNull(route(flags) + " alone: placed", holder(alone));
			assertEquals(route(flags) + " alone", "", abs(alone).getAttributeNS(FOX, "wrap"));
			// without the capability: as it was
			CapabilitySwitches.staticContentWrap(false);
			Element old = wordsBlock(fo(null, words("<w:framePr w:wrap=\"around\" " + right) + TEXT, null, flags));
			assertNotNull(route(flags) + " no capability: placed", holder(old));
			assertEquals(route(flags) + " no capability", "", abs(old).getAttributeNS(FOX, "wrap"));
			assertEquals(route(flags) + " no capability", "", abs(old).getAttributeNS(FOX, "wrap-distances"));
			assertEquals(route(flags) + " no capability", "", old.getAttribute("space-after"));
			assertEquals(route(flags) + " no capability", "", old.getAttribute("space-after.conditionality"));
			assertEquals(route(flags) + " no capability: the space before", 6, WordLayoutFixups.lengthPt(old.getAttribute("space-before")), 0.001);
			assertEquals(route(flags) + " no capability", "retain", old.getAttribute("space-before.conditionality"));
		}
	}

	/**
	 * w:wrap notBeside (round frshapes2, fn01): the frame is a band of its own above the next paragraph, which is its
	 * paragraph in the flow with its spacing, at its place across the margins; no container, on any renderer.
	 */
	@Test
	public void aFrameWithNoTextBesideItStaysInTheFlow() throws Exception {
		for (int flags : ROUTES) {
			for (Boolean capability : new Boolean[] { Boolean.TRUE, Boolean.FALSE }) {
				CapabilitySwitches.staticContentWrap(capability);
				Element frame = wordsBlock(fo(null, words("<w:framePr w:wrap=\"notBeside\" w:vAnchor=\"text\" "
						+ "w:hAnchor=\"margin\" w:xAlign=\"right\"/>") + TEXT, null, flags));
				String which = route(flags) + " " + capability;
				assertNull(which + ": not positioned", abs(frame));
				assertEquals(which, "end", frame.getAttribute("text-align"));
				assertEquals(which + ": its space after", 8, WordLayoutFixups.lengthPt(frame.getAttribute("space-after")), 0.001);
				// and the footer's text is a block after it, not round it
				Node next = frame.getNextSibling();
				while (next != null && !(next instanceof Element)) next = next.getNextSibling();
				assertNotNull(which + ": the text's block follows", next);
				assertTrue(which, text(next).contains("the footer's text"));
			}
		}
	}

	/**
	 * The frame is measured from the next paragraph's top, which is its top border's where it has one: the container
	 * is that border and its space above the paragraph's line (a corpus document's centred page-number frame before
	 * an empty paragraph with a 0.5pt top border 1pt from its text: Word's number 1.5pt higher than the line's top
	 * puts it).
	 */
	@Test
	public void aboveTheNextParagraphsTopBorder() throws Exception {
		String bordered = "<w:p><w:pPr><w:pStyle w:val=\"Footer\"/><w:pBdr><w:top w:val=\"single\" w:sz=\"4\" w:space=\"1\" "
				+ "w:color=\"auto\"/></w:pBdr></w:pPr><w:r><w:t>the footer's text</w:t></w:r></w:p>";
		for (int flags : ROUTES) {
			Element number = block(pageNumber(fo(null, frameRight("around") + bordered, null, flags), "after"));
			assertNotNull(route(flags) + ": placed", holder(number));
			assertEquals(route(flags) + ": w:y 1 less the border's 0.5pt and its 1pt", 0.05 - 1.5,
					WordLayoutFixups.lengthPt(abs(number).getAttribute("top")), 0.011);
			// with no border: the w:y alone
			number = block(pageNumber(fo(null, frameRight("around") + TEXT, null, flags), "after"));
			assertEquals(route(flags) + ": no border", 0.05, WordLayoutFixups.lengthPt(abs(number).getAttribute("top")), 0.001);
		}
	}

	/** The same frame in the body is not a header's or footer's: unchanged. */
	@Test
	public void bodyFrameUnchanged() throws Exception {
		for (int flags : ROUTES) {
			org.w3c.dom.Document fo = fo(null, null, frameRight("none") + "<w:p><w:r><w:t>after</w:t></w:r></w:p>", flags);
			NodeList numbers = fo.getElementsByTagNameNS(FO, "page-number");
			assertEquals(route(flags), 1, numbers.getLength());
			assertNull(route(flags), holder(block((Element) numbers.item(0))));
		}
	}

	/** docx4j.convert.out.fo.frames.position=false: frames are not handled at all, this one included (CR-099 D7). */
	@Test
	public void offWithFrameHandling() throws Exception {
		Docx4jProperties.setProperty(FRAMES, "false");
		for (int flags : ROUTES) {
			assertNull(route(flags), holder(block(pageNumber(fo(null, frameRight("none") + TEXT, null, flags), "after"))));
		}
	}
}
