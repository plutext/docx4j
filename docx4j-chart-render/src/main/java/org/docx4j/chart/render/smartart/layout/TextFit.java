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

    Translated into Java from ChristopherVR/ooxml (https://github.com/ChristopherVR/ooxml),
    src/core/diagram/engine/text-fit.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: the text is measured as the body Word caches for it
    (NodeTextBody), laid out by chart-render's text layout, in the text box Word caches
    (dsp:txXfrm); a margin stated as another margin follows it at the size (Trapezoid List);
    the rule's floor is rounded up to the whole point.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Deferred;
import org.docx4j.dml.CTTextBody;

/**
 * One node's text fit (ECMA-376 Part 1, 21.4.2): a tx node's primFontSz constraint is the size it
 * starts at, and a primFontSz rule lets it shrink, down to the rule's val, until its text fits its
 * text box. Whole points, largest first. Sizes shared across nodes are FontGroups'.
 */
final class TextFit {

	private TextFit() {
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(TextFit.class);

	/** The size a text node with no primFontSz constraint starts at. */
	static final int DEFAULT_START_PT = 65;

	private static final int ABSOLUTE_FLOOR_PT = 1;

	/**
	 * The inset of a side a node states no margin for, as a multiple of its size (ooxml, from
	 * PowerPoint: Ascending Picture Accent Process's desTx, Basic Target's labels).
	 */
	static final double DEFAULT_MARGIN_FACTOR = 0.56;

	/**
	 * What Word wants beyond our text block for the text to fit (Word's round cr082-fit: 1 to 5
	 * paragraphs and a bulleted child at 13 to 48 pt, frames 0.25 pt below to 0.08 pt above our block).
	 * Word's own threshold is within -0.01 to +0.02 pt of our block, varying with the size (its
	 * rounding, not found); with 0.0075 pt 265 of the 282 diagrams take Word's size, against 247 with none.
	 * Any margin between 0.005 and 0.01 pt scores alike (the frames step by 0.005 pt): the plateau's middle.
	 */
	static final double FIT_MARGIN_PT = 0.0075;

	private static final String[] SIDES = { "lMarg", "tMarg", "rMarg", "bMarg" };

	/** A node's whole-point start and floor. */
	static final class Bounds {
		final int start;
		final int floor;

		Bounds(int start, int floor) {
			this.start = start;
			this.floor = floor;
		}
	}

	static List<Double> ruleFloors(LayoutNode node, String type) {
		List<Double> floors = new ArrayList<>();
		collect(node, node, "self", type, floors);
		if (node.parent != null) {
			collect(node.parent, node, "ch", type, floors);
		}
		for (LayoutNode anc = node.parent; anc != null; anc = anc.parent) {
			collect(anc, node, "des", type, floors);
		}
		return floors;
	}

	private static void collect(LayoutNode declaring, LayoutNode node, String rel, String type, List<Double> out) {
		for (Rule r : declaring.rules) {
			if (!r.type.equals(type) || !r.rel.equals(rel)) {
				continue;
			}
			if (r.forName != null && !r.forName.equals(node.name)) {
				continue;
			}
			if (Double.isFinite(r.val)) {
				out.add(r.val);
			}
		}
	}

	/**
	 * The node's start (its primFontSz constraint, capped by a literal lte bound) and its floor (the
	 * lowest primFontSz rule reaching it; with none, the text isn't shrunk). A size a font search
	 * chose is both.
	 */
	static Bounds bounds(LayoutNode node) {
		Double searched = LayoutFont.of(node);
		if (searched != null) {
			int fixed = Math.max(ABSOLUTE_FLOOR_PT, (int) Math.floor(searched + 1e-9));
			return new Bounds(fixed, fixed);
		}
		String variable = LayoutFont.sizingVariable(node);
		Double declared = node.values.get(variable);
		Double cap = node.maxValues.get(variable);
		double start = declared != null && declared > 0 ? declared : DEFAULT_START_PT;
		if (cap != null && cap > 0) {
			start = Math.min(start, cap);
		}
		if (node.ruleCapPt != null) {
			start = Math.min(start, node.ruleCapPt);
		}
		int s = Math.max(ABSOLUTE_FLOOR_PT, (int) Math.floor(start + 1e-9));
		List<Double> floors = ruleFloors(node, variable);
		// sized by its secFontSz with no rule for it, a node shrinks by its primFontSz rule (Numbered Dots Vertical's
		// descText: secFontSz 14, primFontSz from it, its rule primFontSz down to 7; Word's 11, phase 8). The floor is
		// taken as stated: measured with the primFontSz at fact 1 of the secFontSz only
		if (floors.isEmpty() && "secFontSz".equals(variable)) {
			floors = ruleFloors(node, "primFontSz");
		}
		int floor = s;
		if (!floors.isEmpty()) {
			double min = Double.MAX_VALUE;
			for (double f : floors) {
				min = Math.min(min, f);
			}
			floor = Math.max(ABSOLUTE_FLOOR_PT, (int) Math.ceil(min - 1e-9));
		}
		return new Bounds(s, Math.min(floor, s));
	}

	/**
	 * The insets (points: l, t, r, b) at {@code sizePt}: a margin that reads a font size scales with
	 * it (another node's, through {@code refSize}: Circle Arrow Process's children inset 0.05 of
	 * their parent's size), a literal one is fixed, an unstated one 0.56 of the size.
	 */
	static double[] margins(LayoutNode node, int sizePt, Function<LayoutNode, Integer> refSize) {
		double[] out = new double[4];
		for (int i = 0; i < 4; i++) {
			out[i] = margin(node, SIDES[i], sizePt, refSize, 0);
		}
		return out;
	}

	/** One side's inset at {@code sizePt} (see {@link #margins}); a margin from a margin follows it. */
	private static double margin(LayoutNode node, String side, int sizePt, Function<LayoutNode, Integer> refSize, int depth) {
		Deferred deferred = null;
		for (Deferred d : node.deferred) {
			if (d.type.equals(side) && (Constraints.FONT_TYPES.contains(d.refType)
					|| depth < 4 && Constraints.MARGIN_TYPES.contains(d.refType))) {
				deferred = d;
				break;
			}
		}
		if (deferred != null) {
			Integer other = deferred.ref == node || refSize == null ? null : refSize.apply(deferred.ref);
			int base = other != null ? other : sizePt;
			if (Constraints.MARGIN_TYPES.contains(deferred.refType)) {
				return deferred.fact * margin(deferred.ref, deferred.refType, base, refSize, depth + 1);
			}
			// a secFontSz margin on a node sized by primFontSz reads its secondary size
			boolean secondary = "secFontSz".equals(deferred.refType)
					&& "primFontSz".equals(LayoutFont.sizingVariable(deferred.ref));
			return deferred.fact * (secondary ? Math.max(1, Math.round(base * NodeText.DESCENDANT_SCALE)) : base);
		}
		Double v = node.values.get(side);
		return v != null ? v : DEFAULT_MARGIN_FACTOR * sizePt;
	}

	/** Where the body is anchored: the tx algorithm's txAnchorVert (t, mid, b; default mid). */
	static String anchor(LayoutNode node) {
		String v = node.alg.param("txAnchorVert");
		return "t".equals(v) ? "t" : "b".equals(v) ? "b" : "ctr";
	}

	/** The body Word would cache for {@code text} on {@code node} at {@code sizePt}. */
	static CTTextBody body(LayoutNode node, NodeText text, int sizePt, Function<LayoutNode, Integer> refSize) {
		return NodeTextBody.of(text, sizePt, margins(node, sizePt, refSize), anchor(node));
	}

	/**
	 * The body Word measures {@code text} by at {@code sizePt}: the cached one, an empty placeholder's paragraph holding
	 * its prompt ({@link NodeTextBody#of(NodeText, int, double[], String, boolean)}).
	 */
	static CTTextBody measured(LayoutNode node, NodeText text, int sizePt, Function<LayoutNode, Integer> refSize) {
		return NodeTextBody.of(text, sizePt, margins(node, sizePt, refSize), anchor(node), true);
	}

	/** Whether {@code text} fits a w x h text box at {@code sizePt}: no line overflows, the block fits. */
	static boolean fitsAt(LayoutNode node, NodeText text, int sizePt, double w, double h, SmartArtLayout.TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		if (measure == null) {
			return true;
		}
		double[] m = measure.measure(measured(node, text, sizePt, refSize), w, h);
		if (m == null) {
			return true;
		}
		boolean fits = m[2] > 0 && m[3] > 0 && m[1] == 0 && m[0] + FIT_MARGIN_PT <= m[3];
		if (log.isDebugEnabled()) {
			log.debug(String.format(java.util.Locale.ROOT, "fit %s %dpt in %.3fx%.3f: inner %.3fx%.3f, block %.3f, slack %.3f%s -> %s", node.name,
					sizePt, w, h, m[2], m[3], m[0], m.length > 5 ? m[5] : Double.NaN, m[1] != 0 ? " overflow" : "", fits));
		}
		return fits;
	}

	/** The largest whole point in [floor, start] at which the text fits (the floor where none does). */
	static int fit(LayoutNode node, NodeText text, Bounds bounds, double w, double h, SmartArtLayout.TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		for (int size = bounds.start; size > bounds.floor; size--) {
			if (fitsAt(node, text, size, w, h, measure, refSize)) {
				return size;
			}
		}
		return bounds.floor;
	}
}
