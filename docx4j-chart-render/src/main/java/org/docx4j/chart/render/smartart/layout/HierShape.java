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
    src/core/diagram/engine/hier-shape.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * The outline a measured hierarchy subtree occupies: every drawn node's rectangle, relative to the
 * subtree's origin, and its head (its own top node's rectangle, which siblings align and parents
 * centre on). Siblings pack by these outlines, not by bounding boxes, so a hanging child juts
 * beside the empty space under the next sibling without widening its row.
 */
final class HierShape {

	/** One drawn rectangle; node is the part it places. */
	static final class Rect {
		final LayoutNode node;
		final double x;
		final double y;
		final double w;
		final double h;
		/** Whether it only places its node, and isn't part of the outline (a part a hand scale shrank). */
		final boolean placeOnly;

		Rect(LayoutNode node, double x, double y, double w, double h) {
			this(node, x, y, w, h, false);
		}

		Rect(LayoutNode node, double x, double y, double w, double h, boolean placeOnly) {
			this.node = node;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.placeOnly = placeOnly;
		}

		Box box() {
			return new Box(x, y, w, h);
		}
	}

	final List<Rect> rects;
	final Box head;

	HierShape(List<Rect> rects, Box head) {
		this.rects = rects;
		this.head = head;
	}

	HierShape shift(double dx, double dy) {
		List<Rect> out = new ArrayList<>(rects.size());
		for (Rect r : rects) {
			out.add(new Rect(r.node, r.x + dx, r.y + dy, r.w, r.h, r.placeOnly));
		}
		return new HierShape(out, new Box(head.x + dx, head.y + dy, head.w, head.h));
	}

	Box bounds() {
		return boundsOfRects(rects);
	}

	static Box boundsOfRects(List<Rect> rects) {
		List<Box> boxes = new ArrayList<>(rects.size());
		for (Rect r : rects) {
			if (!r.placeOnly) {
				boxes.add(r.box());
			}
		}
		return boundsOf(boxes);
	}

	static Box boundsOf(List<Box> boxes) {
		double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
		double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
		for (Box r : boxes) {
			x0 = Math.min(x0, r.x);
			y0 = Math.min(y0, r.y);
			x1 = Math.max(x1, r.x + r.w);
			y1 = Math.max(y1, r.y + r.h);
		}
		return boxes.isEmpty() ? new Box(0, 0, 0, 0) : new Box(x0, y0, x1 - x0, y1 - y0);
	}

	/**
	 * The smallest shift along the packing axis that keeps every rectangle of next at least gap
	 * beyond every rectangle of placed it overlaps across that axis; -infinity where none overlaps.
	 */
	static double packOffset(List<Rect> placed, List<Rect> next, double gap, boolean vertical) {
		double offset = Double.NEGATIVE_INFINITY;
		for (Rect a : placed) {
			for (Rect b : next) {
				if (a.placeOnly || b.placeOnly) {
					continue;
				}
				boolean overlaps = vertical ? a.x < b.x + b.w - 1e-9 && b.x < a.x + a.w - 1e-9
						: a.y < b.y + b.h - 1e-9 && b.y < a.y + a.h - 1e-9;
				if (!overlaps) {
					continue;
				}
				offset = Math.max(offset, vertical ? a.y + a.h + gap - b.y : a.x + a.w + gap - b.x);
			}
		}
		return offset;
	}
}
