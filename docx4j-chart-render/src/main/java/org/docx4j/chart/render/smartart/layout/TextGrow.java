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
    src/core/diagram/engine/text-grow.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: the text is measured as the body Word caches for it.

 */
package org.docx4j.chart.render.smartart.layout;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;

/**
 * Text-driven sizing (ECMA-376 Part 1, 21.4.2): a tx node a rule lets grow (dgm:rule type="h"
 * val="INF") is as tall as its constraints make it or as its text needs at the size the layout is
 * being built around, whichever is more (Vertical Bullet List's parentText, 0.52 x primFontSz
 * until a label wraps). Only inside a font search, where the node's size is known.
 */
final class TextGrow {

	private TextGrow() {
	}

	/** Beyond the text block, what a grown box holds: em. */
	static final double GROW_SLACK_EM = 0.04;

	/** Whether a rule reaching {@code node} lets its {@code type} grow without bound. */
	static boolean canGrow(LayoutNode node, String type) {
		if (unbounded(node, node, "self", type)) {
			return true;
		}
		if (node.parent != null && unbounded(node.parent, node, "ch", type)) {
			return true;
		}
		for (LayoutNode anc = node.parent; anc != null; anc = anc.parent) {
			if (unbounded(anc, node, "des", type)) {
				return true;
			}
		}
		return false;
	}

	private static boolean unbounded(LayoutNode declaring, LayoutNode node, String rel, String type) {
		for (Rule r : declaring.rules) {
			if (r.type.equals(type) && r.rel.equals(rel) && (r.forName == null || r.forName.equals(node.name))
					&& r.val == Double.POSITIVE_INFINITY) {
				return true;
			}
		}
		return false;
	}

	/** The height {@code node}'s text needs at width w, or null (no size yet, no text, a word too wide). */
	static Double needHeight(LayoutNode node, double w, double h) {
		return needHeight(node, w, h, true);
	}

	/** As above; without {@code slack}, the text's height and insets alone. */
	static Double needHeight(LayoutNode node, double w, double h, boolean slack) {
		LayoutContext context = LayoutContext.of(node);
		Double font = LayoutFont.of(node);
		if (context == null || context.measure == null || font == null || !(w > 0)) {
			return null;
		}
		NodeText text = context.textOf(node);
		if (text == null) {
			return null;
		}
		int size = text.sizeAt(font);
		double[] margins = TextFit.margins(node, size, ref -> {
			Double f = LayoutFont.of(ref);
			return f == null ? null : (int) Math.floor(f + 1e-9);
		});
		double height = Math.max(h, 1e-3);
		for (int i = 0; i < 12; i++) {
			double[] box = SmartArtLayout.textRectSize(node, w, height);
			// measured as the fit measures it (an empty placeholder by its prompt): not measured in a grown node
			double[] m = context.measure.measure(NodeTextBody.of(text, size, margins, TextFit.anchor(node), true), box[0], 1e6);
			if (m == null || m[1] != 0) {
				return null;
			}
			double need = m[0] + (slack ? GROW_SLACK_EM * size : 0) + margins[1] + margins[3];
			if (box[1] >= need - 1e-6) {
				return height;
			}
			height += need - box[1];
		}
		return height;
	}

	/** A w x h size grown to fit the node's text where its rules allow: {w, h}. */
	static double[] grown(LayoutNode node, double w, double h) {
		double gh = h;
		if (node.growFloorH != null && node.growFloorH > gh) {
			gh = node.growFloorH;
		}
		if (canGrow(node, "h")) {
			// a hand-scaled node grows so that its scaled box holds the text, with no slack: Vertical Bullet List's
			// parentText at custScaleY 70 % grows to 94.80 for the 66.36 (45.36 of text and 21 of insets at 35 pt) its
			// scaled box holds (Word's round cr082-edit vList2-05; round cr082-open op09-02 to -05 and -08: 43, 35, 26,
			// 40, 45 pt at 90, 70, 50 %, all rows 70 %, and 70 % in a 600 pt frame)
			double cs = AlgLinear.custScale(node, false);
			// a hand scale on a row of custom text (custT) scales the row its text grew, the scaled row no longer holding the
			// text: Vertical Bullet List's parents custom at 60 pt in rows of 114.24, the first at custScaleY 70 % 79.97 and
			// the children at 24 pt for 16 in the room it frees (Word's round cr082-open3, r04-02 and -04)
			LayoutContext context = LayoutContext.of(node);
			NodeText text = context == null ? null : context.textOf(node);
			if (text != null && text.customShape()) {
				cs = 1;
			}
			// the text's own need (from no height), over the scale: the floor a search recorded is the unscaled box already
			Double need = cs > 0 && cs != 1 ? needHeight(node, w, 1e-3, false) : needHeight(node, w, gh);
			if (need != null && cs > 0 && cs != 1) {
				need = need / cs;
			}
			if (need != null && need > gh) {
				gh = need;
			}
		}
		return new double[] { w, gh };
	}
}
