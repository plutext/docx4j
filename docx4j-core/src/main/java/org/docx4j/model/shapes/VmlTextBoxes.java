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
package org.docx4j.model.shapes;

import java.awt.geom.Rectangle2D;

import org.docx4j.vml.CTTextbox;
import org.docx4j.vml.VmlShapeElements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where a VML text box's text is set in its shape, for the PDF and HTML outputs alike: its {@code v:textbox}'s
 * {@code inset} (Word's default 7.2, 3.6, 7.2 and 3.6 pt), half its stroke (17.3.1) and its element's text rectangle (a
 * {@code v:roundrect}'s, a {@code v:oval}'s, a shapetype's {@code textboxrect}: CR-086 phase 3). Lifted from
 * docx4j-export-fo's FOTextBoxes and FOShapes for HTML (CR-086 phase 5), which now call it.
 *
 * <p>Lengths are l, t, r, b, in points.</p>
 *
 * @since 17.3.7
 */
public final class VmlTextBoxes {

	private static final Logger log = LoggerFactory.getLogger(VmlTextBoxes.class);

	/** Word's default text box insets ({@code v:textbox/@inset}), in points: left, top, right, bottom */
	private static final double[] DEFAULT_INSET = { 7.2, 3.6, 7.2, 3.6 };

	private VmlTextBoxes() {}

	/** Word's default text box insets, l t r b, in points: a copy */
	public static double[] defaultInset() {
		return DEFAULT_INSET.clone();
	}

	/**
	 * The {@code v:textbox/@inset} ("0,0,0,0", "1mm,2pt,,") in points, or null for Word's default; a part left out is
	 * Word's default's, a bare number points.
	 */
	public static double[] inset(String inset) {
		if (inset == null || inset.trim().length() == 0) return null;
		String[] parts = inset.split(",", -1);
		double[] result = defaultInset();
		for (int i = 0; i < 4 && i < parts.length; i++) {
			String v = parts[i].trim();
			if (v.length() > 0) result[i] = measure(v, result[i]);
		}
		return result;
	}

	/** A measurement (pt, in, mm, cm, pc, px or bare points) in points */
	private static double measure(String v, double fallback) {
		try {
			if (v.endsWith("pt")) return Double.parseDouble(v.substring(0, v.length() - 2));
			if (v.endsWith("in")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 72;
			if (v.endsWith("mm")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 72 / 25.4;
			if (v.endsWith("cm")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 720 / 25.4;
			if (v.endsWith("pc")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 12;
			if (v.endsWith("px")) return Double.parseDouble(v.substring(0, v.length() - 2)) * 0.75;
			return Double.parseDouble(v);
		} catch (NumberFormatException e) {
			log.debug("Not a length: " + v);
			return fallback;
		}
	}

	/**
	 * The insets with half the stroke added to each, as Word sets a stroked text box's text (17.3.1)
	 *
	 * @param inset as {@link #inset(String)} gives it: null for Word's default
	 * @param strokePt the stroke's width in points, 0 for none
	 * @return {@code inset} itself where there is no stroke
	 */
	public static double[] withStroke(double[] inset, double strokePt) {
		if (strokePt <= 0) return inset;
		double[] in = (inset == null ? DEFAULT_INSET : inset).clone();
		for (int i = 0; i < in.length; i++) in[i] += strokePt / 2;
		return in;
	}

	/**
	 * A VML shape's stroke width in points: 0 where it says {@code stroked="f"}, its {@code strokeweight} where it gives
	 * one (a bare number EMU, as Word reads it: CR-086 D11, {@link VmlShapes#strokeWeight(String, double)}), and VML's
	 * default of 0.75 pt otherwise
	 */
	public static double strokePt(VmlShapeElements shape) {
		if (!(shape instanceof org.docx4j.vml.VmlAllShapeAttributes)) return 0.75;
		org.docx4j.vml.VmlAllShapeAttributes a = (org.docx4j.vml.VmlAllShapeAttributes) shape;
		org.docx4j.vml.STTrueFalse stroked = a.getStroked();
		if (stroked != null && (stroked.equals(org.docx4j.vml.STTrueFalse.F) || stroked.equals(org.docx4j.vml.STTrueFalse.FALSE))) {
			return 0;
		}
		return VmlShapes.strokeWeight(a.getStrokeweight(), 0.75);
	}

	/**
	 * The insets with the element's text rectangle's added (CR-086 phase 3), the geometry evaluated in the box inside
	 * the insets, w by h the shape's box
	 *
	 * @param in the insets with the stroke's half, l t r b
	 * @return the insets with the text rectangle's, or {@code in} where it is the box or there is no room
	 */
	public static double[] textInsets(VmlShapes.Resolved r, double[] in, double w, double h) {
		if (r == null || in == null) return in;
		double iw = w - in[0] - in[2], ih = h - in[1] - in[3];
		if (!(iw > 0) || !(ih > 0)) return in;
		try {
			ShapeOutlines o = r.outlines(iw, ih);
			if (o.getProblem() != null || o.getTextRectangle() == null) return in;
			Rectangle2D t = o.getTextRectangle();
			double[] add = { t.getMinX(), t.getMinY(), iw - t.getMaxX(), ih - t.getMaxY() };
			double[] out = in.clone();
			boolean any = false;
			for (int i = 0; i < 4; i++) {
				double a = Math.max(0, Math.min(add[i], i % 2 == 0 ? iw : ih));
				if (a > 1e-6) any = true;
				out[i] += a;
			}
			return any ? out : in;
		} catch (RuntimeException x) {
			return in;
		}
	}

	/**
	 * Where the text box's text is set in its shape, w by h: its inset, half its stroke, its text rectangle
	 * ({@link #inset}, {@link #withStroke}, {@link #textInsets})
	 *
	 * @param r the element read with its shapetype, or null
	 */
	public static double[] insets(VmlShapeElements e, CTTextbox box, VmlShapes.Resolved r, double w, double h) {
		double[] in = withStroke(inset(box == null ? null : box.getInset()), strokePt(e));
		return textInsets(r, in == null ? defaultInset() : in, w, h);
	}

	/** A VML element's text box with content ({@code w:txbxContent}), or null */
	public static CTTextbox textBox(VmlShapeElements e) {
		if (e == null || e.getEGShapeElements() == null) return null;
		for (jakarta.xml.bind.JAXBElement<?> j : e.getEGShapeElements()) {
			if (j.getValue() instanceof CTTextbox) {
				CTTextbox t = (CTTextbox) j.getValue();
				return t.getTxbxContent() == null ? null : t;
			}
		}
		return null;
	}
}
