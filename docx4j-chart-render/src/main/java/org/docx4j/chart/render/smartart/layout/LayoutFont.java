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
    src/core/diagram/engine/layout-font.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: the candidate font size is a field of the node.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.docx4j.chart.render.smartart.layout.LayoutNode.Deferred;

/**
 * The font size a node lays out at while a text-driven font search is running: the size the
 * search fixed for it, or one its deferred font constraints derive from another node's.
 */
final class LayoutFont {

	private LayoutFont() {
	}

	private static final double SECONDARY_SCALE = 0.78;

	/**
	 * The font size variable a node's text is sized by: secFontSz where its primFontSz is defined from its own
	 * secFontSz, or where nothing gives it a primFontSz (a constraint or a rule reaching it) and something gives it a
	 * secFontSz (Radial List's childNode, its secFontSz 65 and its secFontSz rule down to 5: the spoke's descendants'
	 * text fitted by it, as Word fits it, not shown at 0.78 of a primFontSz it doesn't have); else primFontSz.
	 */
	static String sizingVariable(LayoutNode node) {
		for (Deferred d : node.deferred) {
			if ("primFontSz".equals(d.type) && "secFontSz".equals(d.refType) && d.ref == node) {
				return "secFontSz";
			}
		}
		if (!sized(node, "primFontSz") && sized(node, "secFontSz")) {
			return "secFontSz";
		}
		return "primFontSz";
	}

	/**
	 * Whether a constraint (a value, a bound, or one deferred to another size) or a rule gives the node this font size;
	 * a secFontSz defined from the node's own primFontSz (Vertical Box List's childText) doesn't count as one
	 */
	private static boolean sized(LayoutNode node, String type) {
		if (node.values.containsKey(type) || node.maxValues.containsKey(type) || node.minValues.containsKey(type)) {
			return true;
		}
		for (Deferred d : node.deferred) {
			if (type.equals(d.type) && !(d.ref == node && "primFontSz".equals(d.refType))) {
				return true;
			}
		}
		return !TextFit.ruleFloors(node, type).isEmpty();
	}

	static Double of(LayoutNode node) {
		return of(node, Collections.newSetFromMap(new IdentityHashMap<>()));
	}

	private static Double of(LayoutNode node, Set<LayoutNode> seen) {
		if (node.forcedFontPt != null) {
			return node.forcedFontPt;
		}
		if (!seen.add(node)) {
			return null;
		}
		String variable = sizingVariable(node);
		for (Deferred d : node.deferred) {
			if (!d.type.equals(variable) || d.ref == node || !Constraints.FONT_TYPES.contains(d.refType)) {
				continue;
			}
			if (!"none".equals(d.op) && !"equ".equals(d.op)) {
				continue;
			}
			Double base = ref(d.ref, d.refType, seen);
			if (base != null) {
				return base * d.fact;
			}
		}
		return null;
	}

	static Double ref(LayoutNode ref, String refType) {
		return ref(ref, refType, Collections.newSetFromMap(new IdentityHashMap<>()));
	}

	private static Double ref(LayoutNode ref, String refType, Set<LayoutNode> seen) {
		Double size = of(ref, seen);
		if (size == null) {
			return null;
		}
		if ("secFontSz".equals(refType) && "primFontSz".equals(sizingVariable(ref))) {
			return (double) Math.max(1, Math.round(size * SECONDARY_SCALE));
		}
		return size;
	}
}
