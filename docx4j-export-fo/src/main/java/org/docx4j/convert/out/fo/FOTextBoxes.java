/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.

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

import java.util.Map;

import org.docx4j.model.structure.PageDimensions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * The fo:block-container a text box's content is rendered in, and the geometry
 * hints WordLayoutFixups needs to place it where Word does.
 *
 * <p>A Word text box - VML (w:pict/v:shape/v:textbox) or DrawingML
 * (w:drawing/wp:anchor/../wps:wsp/wps:txbx) - is a positioned object: it carries
 * an explicit position relative to the paragraph, the column, the margin or the
 * page.  Until 17.0.5 the VML case was emitted as an fo:block-container with
 * position="absolute" (not an XSL-FO property; the FO 1.1 name is
 * absolute-position) and a top but no left, width or height, nested inside an
 * fo:inline - which is not block-level content - so FOP painted nothing at all
 * and letterheads built from text boxes were lost.  The DrawingML case never
 * reached the FO.</p>
 *
 * <p>Both now travel as hints on the container, which WordLayoutFixups turns
 * into the same absolutely positioned or space-reserving block-container it
 * builds for an anchored picture.  Unlike a picture, a wrapped text box is not
 * given to fo:float: a float discards the box's position (and FOP's side floats
 * are unreliable - see docx4j.convert.out.fo.pictures.float), so a wrapped box
 * reserves its height at the paragraph instead.  Text therefore does not flow
 * beside a text box.</p>
 *
 * @since 17.0.5
 */
public class FOTextBoxes {

	protected static Logger log = LoggerFactory.getLogger(FOTextBoxes.class);

	private static final String XSL_FO = "http://www.w3.org/1999/XSL/Format";

	/** Word's default text box insets (v:textbox/@inset), in points: left, top, right, bottom. */
	private static final double[] DEFAULT_INSET = { 7.2, 3.6, 7.2, 3.6 };

	private FOTextBoxes() {}

	/** Word's default text box insets, l t r b, in points: a copy.  @since 17.3.7 */
	static double[] defaultInset() {
		return DEFAULT_INSET.clone();
	}

	/** True where WordLayoutFixups will be run, so hints on the FO are removed again. */
	public static boolean isEnabled() {
		return WordLayoutFixups.isEnabled();
	}

	/**
	 * The container a text box's converted content goes in.  It carries the hints
	 * WordLayoutFixups reads (and removes).
	 *
	 * @param kind "none" (behind or in front of the text), "square" (any wrapping
	 *             style: the box reserves its height) or "inline"
	 */
	public static Element createContainer(Document doc, String kind, double w, double h,
			double x, String y, double col, double ml, double[] inset) {

		Element container = doc.createElementNS(XSL_FO, "fo:block-container");
		double[] in = (inset==null) ? DEFAULT_INSET : inset;
		/* A box narrower than its insets has no text area: Word sets the text from where the
		 * insets, scaled to fit, meet, the box's middle where they are equal.  Without a width
		 * the container took the column's.  Measured on one box, corpus document 4083's
		 * B.3 check mark, 3.55pt wide at x 71.9: Word's X starts at 73.7, ours was at 316.3.
		 * @since 17.3.6 */
		if (w > 0 && w <= in[0] + in[2]) {
			double scale = w / (in[0] + in[2]);
			in = new double[] { in[0] * scale, in[1], in[2] * scale, in[3] };
		}
		/* Word's width and height are the box and the text inside is inset from them.
		 * Down the block-progression direction the container's content box is that much
		 * smaller and the inset is padding, so its border box is Word's.  Across the
		 * line it cannot be: FOP measures a block-container's children from its
		 * *content* rectangle and their inherited start-indent is 0 there - it does not
		 * add the padding - so an inset expressed as padding-left was simply thrown
		 * away and every line began on the border edge.  Measured against Word 365 on a
		 * timetable of five VML boxes: Word's text starts at x=86.4 in a shape clipped
		 * at 79.2 (the 7.2pt inset), ours at 79.0, and the same -7.4pt on the other four
		 * boxes.  So across the line the width is Word's whole box and the inset is the
		 * indent, which leaves the same content measure (297.9 - 2 x 7.2 = 283.5) and
		 * starts it in the right place.  (The end inset stays padding: FOP does take
		 * padding-right off the measure, and taking it off twice - once as padding and
		 * again as end-indent - fitted a word too few on every line.)  @since 17.1.0 */
		if (w > in[2]) container.setAttribute("width", pt(w - in[2]));
		if (h > in[1] + in[3]) container.setAttribute("height", pt(h - in[1] - in[3]));
		container.setAttribute("overflow", "visible");
		if (in[1] > 0) container.setAttribute("padding-top", pt(in[1]));
		if (in[2] > 0) container.setAttribute("padding-right", pt(in[2]));
		if (in[3] > 0) container.setAttribute("padding-bottom", pt(in[3]));
		// indents are inherited and measured from the reference area, which the
		// container is: without this the content would be indented all over again
		container.setAttribute("start-indent", pt(Math.max(0, in[0])));
		container.setAttribute("end-indent", "0pt");
		// an explicit start-indent inside (a list, an indented paragraph) is measured from
		// the box's edge too, and has to be moved in by the same inset
		// (WordLayoutFixups.textBoxStartIndents)
		if (in[0] > 0) container.setAttribute(WordLayoutFixups.HINT_TEXTBOX_START, pt(in[0]));
		if (!"inline".equals(kind)) {
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR, kind);
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_W, pt(w));
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_H, pt(h));
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_X, pt(x));
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_Y, y);
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_COL, pt(col));
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_ML, pt(ml));
		}
		return container;
	}

	/** The least height a line of text takes, in pt: a line of a 1 pt font, the smallest Word sets. */
	static final double LEAST_LINE_PT = 1.0;

	/**
	 * Whether a box's text area, its height less its top and bottom insets, is too low for a line of any size.  Word
	 * draws such a box and none of its text, not even in its PDF's text layer (CR-089 phase 9, AP; Word round
	 * cr089-p9's p01 to p03, 0.45 pt inside, with and without the side insets and with 3,000 characters: the CR's
	 * U17).  The width does not decide: a box narrower than its insets has its text drawn (17.3.6, corpus document
	 * 4083's check marks, 3.55 pt wide and 22.4 pt high inside).  Where between a 1 pt line and a line of the box's own
	 * text Word stops drawing is unmeasured; a box with room for a 1 pt line keeps its text.  Until 17.3.8 docx4j wrote
	 * the text, which FOP set a character or two a line, the box grown to hold it (round 6's a326fce96a: 530,000
	 * characters, a timeout).  The caller leaves out a box's text only where its stored height holds (no autofit) and
	 * its lines run across it.
	 *
	 * @param h the box's height, pt
	 * @param inset l t r b, with the stroke's half, or null for Word's defaults
	 * @since 17.3.8
	 */
	public static boolean holdsNoLine(double h, double[] inset) {
		double[] in = (inset==null) ? DEFAULT_INSET : inset;
		return h - in[1] - in[3] < LEAST_LINE_PT;
	}

	/** No inset: a VML picture's box is the picture. */
	private static final double[] NO_INSET = { 0, 0, 0, 0 };

	/**
	 * A v:shape's @style as a property map ("position:absolute;margin-left:-2.85pt;...").
	 * A property with no value, or with more colons than one, is skipped rather than
	 * throwing.
	 *
	 * @since 17.1.0
	 */
	public static Map<String, String> parseStyle(String style) {
		Map<String, String> map = new java.util.HashMap<String, String>();
		if (style==null) return map;
		for (String entry : style.split(";")) {
			int colon = entry.indexOf(':');
			if (colon <= 0 || colon == entry.length()-1) continue;
			map.put(entry.substring(0, colon).trim(), entry.substring(colon+1).trim());
		}
		return map;
	}

	/**
	 * Whether a v:shape's @style says Word positions it rather than laying it out in
	 * the line ("position:absolute", which is what Word writes for every floating
	 * picture and text box).
	 *
	 * @since 17.1.0
	 */
	public static boolean isPositioned(Map<String, String> props) {
		return "absolute".equals(props.get("position"))
				&& !"char".equals(props.get("mso-position-horizontal-relative"));
	}

	/**
	 * The container an absolutely positioned VML <em>picture</em>
	 * (w:pict/v:shape/v:imagedata) goes in, so that it is placed where Word places it
	 * instead of taking a line in the flow.  Same geometry as a VML text box, with no
	 * inset: the shape's box is the picture.
	 *
	 * @since 17.1.0
	 */
	public static Element createVmlPictureContainer(Document doc, Map<String, String> props,
			String wrapType, PageDimensions pd) {
		return createVmlContainer(doc, props, wrapType, NO_INSET, pd);
	}

	/**
	 * The container for a VML text box, from the v:shape's @style properties
	 * (the same properties Word writes for an anchored picture, in CSS form).
	 */
	public static Element createVmlContainer(Document doc, Map<String, String> props,
			String wrapType, double[] inset, PageDimensions pd) {
		return createVmlContainer(doc, props, wrapType, inset, pd, null);
	}

	/**
	 * @param textboxStyle the {@code v:textbox}'s own {@code @style}, which is where Word
	 *        writes {@code layout-flow:vertical} - on the text box and not on the shape
	 *        (measured on four corpus documents; the shape's style carries the position and
	 *        the size).  Null where there is none.
	 * @since 17.2.0 (CR-001 batch 48 item 4)
	 */
	public static Element createVmlContainer(Document doc, Map<String, String> props,
			String wrapType, double[] inset, PageDimensions pd, String textboxStyle) {
		return createVmlContainer(doc, props, wrapType, inset, pd, textboxStyle, false);
	}

	/**
	 * @param ownVml whether the VML is the document's own rather than a DrawingML shape's
	 *        mc:Fallback ({@link org.docx4j.jaxb.McSelection#isOwnContent}): Word measures
	 *        the document's own text-relative VML box from its paragraph's top before the
	 *        paragraph's space-before (WordLayoutFixups.anchorTextBox), where a DrawingML
	 *        shape relative to the paragraph, which Word lays out in place of its Fallback,
	 *        is measured from after it.
	 * @since 17.3.1
	 */
	public static Element createVmlContainer(Document doc, Map<String, String> props,
			String wrapType, double[] inset, PageDimensions pd, String textboxStyle, boolean ownVml) {

		double w = pts(props.get("width"), 0);
		double h = pts(props.get("height"), 0);
		double marginLeft = pts(props.get("margin-left"), 0);
		double marginTop = pts(props.get("margin-top"), 0);

		double colW = pd.getWritableWidthTwips() / 20d;
		double pageW = pd.getPgSz().getW().doubleValue() / 20d;
		double pageH = pd.getPgSz().getH().doubleValue() / 20d;
		double mL = pd.getPgMar().getLeft().doubleValue() / 20d;
		double mR = pd.getPgMar().getRight().doubleValue() / 20d;
		double mT = pd.getPgMar().getTop().doubleValue() / 20d;
		double mB = pd.getPgMar().getBottom().doubleValue() / 20d;

		// horizontal: the reference box in column coordinates, then align or offset
		String relH = props.get("mso-position-horizontal-relative");
		double refLeft = 0, refRight = colW;
		if ("page".equals(relH)) {
			refLeft = -mL; refRight = pageW - mL;
		} else if ("left-margin-area".equals(relH) || "inner-margin-area".equals(relH)) {
			refLeft = -mL; refRight = 0;
		} else if ("right-margin-area".equals(relH) || "outer-margin-area".equals(relH)) {
			refLeft = colW; refRight = colW + mR;
		} // text, column, margin: the column
		String posH = props.get("mso-position-horizontal");
		double x;
		if ("center".equals(posH)) {
			x = (refLeft + refRight - w) / 2;
		} else if ("right".equals(posH) || "outside".equals(posH)) {
			x = refRight - w;
		} else if ("left".equals(posH) || "inside".equals(posH)) {
			x = refLeft;
		} else {
			x = refLeft + marginLeft; // absolute, or none given
		}

		// vertical: from the paragraph's top, or from the page's top
		String relV = props.get("mso-position-vertical-relative");
		String posV = props.get("mso-position-vertical");
		String y;
		String marginY = null;
		if (ownVml && (relV==null || "text".equals(relV))) {
			// from the paragraph's top before its space-before (WordLayoutFixups.anchorTextBox)
			y = "t:" + fmt(marginTop);
		} else if (relV==null || "text".equals(relV) || "line".equals(relV)) {
			y = "p:" + fmt(marginTop);
		} else {
			double refTop = 0, refBottom = pageH;
			if ("margin".equals(relV)) {
				refTop = mT; refBottom = pageH - mB;
			} else if ("top-margin-area".equals(relV) || "inner-margin-area".equals(relV)) {
				refTop = 0; refBottom = mT;
			} else if ("bottom-margin-area".equals(relV) || "outer-margin-area".equals(relV)) {
				refTop = pageH - mB; refBottom = pageH;
			}
			double py;
			if ("center".equals(posV)) {
				py = (refTop + refBottom - h) / 2;
			} else if ("bottom".equals(posV) || "outside".equals(posV)) {
				py = refBottom - h;
			} else if ("top".equals(posV) || "inside".equals(posV)) {
				py = refTop;
			} else {
				py = refTop + marginTop; // absolute, or none given
			}
			y = "page:" + fmt(py);
			/* Relative to the margin, Word measures from the body as laid out: below a header that runs past the top
			 * margin, above a footer that runs past the bottom one (cr083-phase4b-margin, CR-083-notes/
			 * phase4-findings.md section 11: a watermark centred +31.65, at the top and 100pt down +63.25, at the
			 * bottom 0, under a header 63.24 past the margin; with such a footer, centred -31.65 and at the bottom
			 * -63.25).  Which edge py was aligned to, and the box it was aligned in, for the renderer to shift by
			 * (WordLayoutFixups.marginY): the stated margins, which the page master can't carry where a header or
			 * footer distance exceeds its margin (corpus 1806: a footer at 36 over a bottom margin of 13.7).
			 * @since 17.3.7 */
			if ("margin".equals(relV)) {
				marginY = ("center".equals(posV) ? "center" : "bottom".equals(posV) || "outside".equals(posV) ? "bottom" : "top")
						+ " " + fmt(refTop) + " " + fmt(refBottom);
			}
		}

		/* Top and bottom clears the lines that meet the box where it is (CR-086 phase 4a), so where its vertical
		 * reference is a value Word's VML doesn't define it stays square, as before: a load-survey document's text box
		 * says mso-position-vertical-relative:paragraph (Word writes text), which docx4j reads as the page, and cleared
		 * there it took the page's first paragraphs below it (a page more); what Word does with it is unmeasured. */
		String kind = kind(wrapType);
		if ("topAndBottom".equals(kind) && relV != null && !KNOWN_VERTICAL_RELATIVE.contains(relV)) kind = "square";
		// a wrapped box past the paper's right edge, moved onto the paper as a DrawingML one (round sizes1, fz262)
		x = org.docx4j.model.images.WordXmlPictureE20.ontoThePaper(kind, x, w, 0, 0, mL, pageW);
		Element container = createContainer(doc, kind, w, h, x, y, colW, mL, inset);
		// what x is relative to, for a float beside it (WordLayoutFixups.anchorTextBox)
		if (ownVml) container.setAttribute(WordLayoutFixups.HINT_ANCHOR_HREF, relH == null ? "text" : relH);
		if (marginY != null && container.hasAttribute(WordLayoutFixups.HINT_ANCHOR_Y)) {
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_MARGIN_Y, marginY);
		}
		/* Square, tight and through let text run beside the box; the fixups keep its band
		 * clear when it is too wide to be positioned alone (WordLayoutFixups.textBesideBand).
		 * Word's VML defaults are 9pt left and right.  @since 17.3.1 */
		if ("square".equals(wrapType) || "tight".equals(wrapType) || "through".equals(wrapType)) {
			container.setAttribute(WordLayoutFixups.HINT_TEXTBOX_BESIDE,
					pt(pts(props.get("mso-wrap-distance-left"), 9)) + " "
					+ pt(pts(props.get("mso-wrap-distance-right"), 9)) + " "
					+ pt(pts(props.get("mso-wrap-distance-bottom"), 0)));
			// which of them, as a picture's anchor says (WordLayoutFixups.anchorTextBox's narrow box)  @since 17.3.9
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_WRAP, wrapType);
		}
		/* Top and bottom: the band the lines keep clear is the box grown by its distances above and below (0 where
		 * the style states none), in the form a DrawingML anchor's are (WordXmlPictureE20.HINT_ANCHOR_DIST: left,
		 * right, top, bottom in points).  CR-086 phase 4a.  @since 17.3.7 */
		if ("topAndBottom".equals(wrapType)) {
			container.setAttribute(org.docx4j.model.images.WordXmlPictureE20.HINT_ANCHOR_DIST,
					fmt(pts(props.get("mso-wrap-distance-left"), 9)) + " " + fmt(pts(props.get("mso-wrap-distance-right"), 9))
					+ " " + fmt(pts(props.get("mso-wrap-distance-top"), 0)) + " " + fmt(pts(props.get("mso-wrap-distance-bottom"), 0)));
		}
		Map<String, String> flow = parseStyle(textboxStyle);
		if (!flow.containsKey("layout-flow")) flow = props;
		applyLayoutFlow(container, flow, w, h, inset==null ? DEFAULT_INSET : inset);
		return container;
	}

	/**
	 * Where Word puts a VML shape anchored in a table cell, as
	 * WordXmlPictureE20.stampAnchorHints has it for a DrawingML anchor: measured from the
	 * cell ({@link WordLayoutFixups#HINT_ANCHOR_CELL}).  Measured on Word's PDF of a
	 * mode-15 document whose text box (the mc:Fallback docx4j draws, o:allowincell="f",
	 * margin-left 54.15pt relative to the text, margin-top 25.8pt relative to the page)
	 * Word draws at its cell's text + 54.15 and its top + 25.8.
	 *
	 * @param layoutInCell whether Word lays the shape out in its cell: in mode 15 always,
	 *        below it as o:allowincell says
	 * @since 17.3.3
	 */
	public static void stampCellPlacement(Element container, Map<String, String> props, boolean layoutInCell) {
		if (!layoutInCell || container == null || props == null) return;
		String relH = props.get("mso-position-horizontal-relative");
		String posH = props.get("mso-position-horizontal");
		String cellH = "-", cellV = "-";
		if (relH == null || "text".equals(relH) || "margin".equals(relH) || "page".equals(relH)) {
			String ref = "page".equals(relH) ? "edge:" : "text:";
			if ("center".equals(posH) || "right".equals(posH) || "left".equals(posH)
					|| "inside".equals(posH) || "outside".equals(posH)) {
				cellH = ref + "@" + posH;
			} else {
				cellH = ref + fmt(pts(props.get("margin-left"), 0));
			}
		}
		String relV = props.get("mso-position-vertical-relative");
		String posV = props.get("mso-position-vertical");
		if ("page".equals(relV) || "margin".equals(relV)) {
			// an alignment other than top needs the cell's height, which is not known
			if (posV == null || "absolute".equals(posV)) cellV = "top:" + fmt(pts(props.get("margin-top"), 0));
			else if ("top".equals(posV) || "inside".equals(posV)) cellV = "top:0";
		}
		if (!"-".equals(cellH) || !"-".equals(cellV)) {
			container.setAttribute(WordLayoutFixups.HINT_ANCHOR_CELL, cellH + " " + cellV);
		}
	}

	/**
	 * {@code layout-flow:vertical}: a text box whose text Word turns on its side, as it
	 * turns a table cell's for {@code w:textDirection}.  The line runs down the box's
	 * <b>height</b>, so that is the measure; {@code mso-layout-flow-alt:bottom-to-top}
	 * turns it the other way (Word's {@code btLr} against its {@code tbRl}).
	 *
	 * <p>Unimplemented before this: the box was laid out unrotated and its text measured
	 * along the box's <em>width</em>, which on a legend beside a corpus document's table
	 * is 16.5pt less a 7.2pt indent and a 7.2pt inset - 2.1pt, narrower than a character -
	 * so a 17-character label was set one character to a line, 15 lines of it, where Word
	 * lays it along the 93.75pt height in one.</p>
	 *
	 * <p>The rotation is an {@code fo:block-container}'s {@code reference-orientation},
	 * and a rotated reference area has to be given both of its dimensions or FOP lays its
	 * text on a line of no measure (the same trap as the rotated table cell -
	 * {@code TableWriter.interposeBlockContainer}).  They are stated in the container's
	 * own, rotated frame: the inline-progression-dimension is the box's height less the
	 * insets across it, and the block-progression-dimension its width less the insets
	 * along it.  {@code width} and {@code height} go, being the unrotated pair, and so do
	 * the indent and padding the horizontal case uses to place the first character - the
	 * insets are already taken off both dimensions here.</p>
	 *
	 * @since 17.2.0 (CR-001 batch 48 item 4)
	 */
	static void applyLayoutFlow(Element container, Map<String, String> props,
			double w, double h, double[] in) {

		if (container==null || props==null || !"vertical".equals(props.get("layout-flow"))) return;

		container.setAttribute("reference-orientation",
				"bottom-to-top".equals(props.get("mso-layout-flow-alt")) ? "90" : "-90");

		double ipd = h - in[1] - in[3];
		double bpd = w - in[0] - in[2];
		if (ipd > 0) container.setAttribute("inline-progression-dimension", pt(ipd));
		if (bpd > 0) container.setAttribute("block-progression-dimension", pt(bpd));

		container.removeAttribute("width");
		container.removeAttribute("height");
		container.removeAttribute("padding-top");
		container.removeAttribute("padding-right");
		container.removeAttribute("padding-bottom");
		container.setAttribute("start-indent", "0pt");
		container.setAttribute("end-indent", "0pt");
		container.removeAttribute(WordLayoutFixups.HINT_TEXTBOX_START);
	}

	/**
	 * A text box whose text runs down it ({@link #applyLayoutFlow}: the container turned a quarter) made an unturned box
	 * with the turned text in a block-container of its own in it (in one placing it at the start inset), the box set as a
	 * level one is ({@link #createContainer}: its width and height, the insets as padding and start-indent), the turned
	 * container filling its content (its
	 * {@code inline-progression-dimension} the box's height less the insets across it, its
	 * {@code block-progression-dimension} the width less those along it).
	 *
	 * <p>Word sets the text in by the insets at the box's own edges, as a level box's (cr086-phase3a's vs42: top to
	 * bottom, the first glyph 8.5 pt in from the box's right and 4.6 pt down, the inset and half a 2 pt line's 8.2 and
	 * 4.6 and the glyph's side; bottom to top, 8.5 in from the left and 4.5 up from the foot), where the turned container
	 * alone, which takes the insets off its dimensions but can't take them as its place, set it 7.6 pt right and 4.6 pt
	 * up of Word's top to bottom, 0.9 pt left of the box bottom to top (17.2.0 to 17.3.6). The drawing of the box goes in
	 * the unturned box too: FOP neither turns an absolutely positioned child of a turned container nor places it in the
	 * container's unturned frame (vs42 in docx4j's PDF with the drawing in the turned container: drawn 72 by 144, 16.4 pt
	 * left of its place top to bottom, 9.2 pt above it bottom to top).</p>
	 *
	 * @param in the insets with the stroke's half, l t r b, or null for Word's defaults
	 * @return the element the text goes in: the container where it isn't turned, else the turned container in it
	 * @since 17.3.7 (CR-086 phase 3)
	 */
	static Element turnedText(Document doc, Element container, double w, double h, double[] in) {
		if (container == null || !container.hasAttribute("reference-orientation")) return container;
		double[] i = in == null ? DEFAULT_INSET : in;
		if (w > 0 && w <= i[0] + i[2]) {
			double scale = w / (i[0] + i[2]);
			i = new double[] { i[0] * scale, i[1], i[2] * scale, i[3] };
		}
		Element text = doc.createElementNS(XSL_FO, "fo:block-container");
		for (String a : new String[] { "reference-orientation", "inline-progression-dimension", "block-progression-dimension" }) {
			if (container.hasAttribute(a)) text.setAttribute(a, container.getAttribute(a));
			container.removeAttribute(a);
		}
		text.setAttribute("start-indent", "0pt");
		text.setAttribute("end-indent", "0pt");
		/* placed at the inset by an unturned container round it: the turned container's own start-indent would be its
		 * text's too, inherited, and along the line in the turned frame (vs42: 8.2 pt down the box) */
		Element place = doc.createElementNS(XSL_FO, "fo:block-container");
		place.setAttribute("start-indent", pt(Math.max(0, i[0])));
		place.setAttribute("end-indent", "0pt");
		place.appendChild(text);
		// the box as a level one's (createContainer)
		if (w > i[2]) container.setAttribute("width", pt(w - i[2]));
		if (h > i[1] + i[3]) container.setAttribute("height", pt(h - i[1] - i[3]));
		if (i[1] > 0) container.setAttribute("padding-top", pt(i[1]));
		if (i[2] > 0) container.setAttribute("padding-right", pt(i[2]));
		if (i[3] > 0) container.setAttribute("padding-bottom", pt(i[3]));
		container.setAttribute("start-indent", pt(Math.max(0, i[0])));
		container.setAttribute("end-indent", "0pt");
		container.appendChild(place);
		return text;
	}

	/** The values of mso-position-vertical-relative Word's VML defines (and docx4j places by).  @since 17.3.7 */
	private static final java.util.Set<String> KNOWN_VERTICAL_RELATIVE = new java.util.HashSet<String>(java.util.Arrays.asList(
			"text", "line", "page", "margin", "top-margin-area", "bottom-margin-area", "inner-margin-area", "outer-margin-area"));

	/** Word's wrapping styles, as the fixups know them: none, topAndBottom (the lines that meet the box go below it,
	 *  CR-086 phase 4a), or square (square, tight and through: text beside it).  */
	private static String kind(String wrapType) {
		if ("none".equals(wrapType) || wrapType==null) return "none";
		return "topAndBottom".equals(wrapType) ? "topAndBottom" : "square";
	}

	/**
	 * The insets a box's text has once its stroke is counted: Word sets the text in by
	 * half the stroke as well as by the inset, on every side, for a VML and a DrawingML
	 * box alike.  Measured on the textbox-inset-stroke-list probe (CR-001 batch 50),
	 * text x0 from the box edge: 7.24 unstroked, 7.67 at VML's default 0.75pt, 8.75 at
	 * 3pt, 10.26 at 6pt; 0.45 at inset 0 and 0.75pt; 15.95 at inset 14.4pt and 3pt; the
	 * DrawingML boxes the same to 0.05pt, and the right and top edges likewise.  docx4j
	 * set the text at the inset alone, so a stroked box's measure was a stroke too wide
	 * (corpus documents 7046 and 4994 re-wrap on it).
	 *
	 * @param inset as {@link #inset(String)} gives it: null for Word's default
	 * @param strokePt the stroke's width in points, 0 for none
	 * @since 17.3.1
	 */
	public static double[] withStroke(double[] inset, double strokePt) {
		return org.docx4j.model.shapes.VmlTextBoxes.withStroke(inset, strokePt);
	}

	/** A VML shape's stroke width in points: 0 where it says stroked="f", its
	 *  strokeweight where it gives one (pt, or another CSS unit; a bare number is
	 *  EMU, as Word reads it: CR-086 D11, one reader,
	 *  {@link org.docx4j.model.shapes.VmlShapes#strokeWeight(String, double)}; until
	 *  17.3.7 a bare number under 100 was read as points), and VML's default of 0.75pt
	 *  otherwise.  @since 17.3.1 */
	public static double vmlStrokePt(org.docx4j.vml.VmlShapeElements shape) {
		return org.docx4j.model.shapes.VmlTextBoxes.strokePt(shape);
	}

	/** The v:textbox/@inset ("0,0,0,0", "1mm,2pt,,") in points, or null for Word's default. */
	public static double[] inset(String inset) {
		return org.docx4j.model.shapes.VmlTextBoxes.inset(inset);
	}

	/** A VML measurement (pt, in, mm, cm, pc, px or bare points) in points. */
	private static double measure(String v, double fallback) {
		try {
			if (v.endsWith("pt")) return Double.parseDouble(v.substring(0, v.length()-2));
			if (v.endsWith("in")) return Double.parseDouble(v.substring(0, v.length()-2)) * 72;
			if (v.endsWith("mm")) return Double.parseDouble(v.substring(0, v.length()-2)) * 72 / 25.4;
			if (v.endsWith("cm")) return Double.parseDouble(v.substring(0, v.length()-2)) * 720 / 25.4;
			if (v.endsWith("pc")) return Double.parseDouble(v.substring(0, v.length()-2)) * 12;
			if (v.endsWith("px")) return Double.parseDouble(v.substring(0, v.length()-2)) * 0.75;
			return Double.parseDouble(v);
		} catch (NumberFormatException e) {
			log.debug("Not a length: " + v);
			return fallback;
		}
	}

	static double pts(String v, double fallback) {
		return (v==null) ? fallback : measure(v.trim(), fallback);
	}

	static String pt(double v) {
		return fmt(v) + "pt";
	}

	static String fmt(double v) {
		String s = String.format(java.util.Locale.ROOT, "%.2f", v);
		if (s.endsWith("0")) s = s.substring(0, s.length()-1);
		if (s.endsWith("0")) s = s.substring(0, s.length()-1);
		if (s.endsWith(".")) s = s.substring(0, s.length()-1);
		if (s.equals("-0")) s = "0";
		return s;
	}
}
