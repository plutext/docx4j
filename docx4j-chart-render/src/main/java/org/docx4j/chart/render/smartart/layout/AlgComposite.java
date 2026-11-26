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
    src/core/diagram/engine/alg-composite.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.Map;

import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;

/**
 * The composite algorithm (ECMA-376 Part 1, 21.4.2): each child placed by its own l, t, r, b, w, h,
 * ctrX, ctrY (and the *Off offsets) from the composite's top left. A size nothing fixes is the
 * composite's own, a position nothing fixes the origin.
 */
final class AlgComposite {

	private AlgComposite() {
	}

	private static double axis(Map<String, Double> v, double size, String near, String far, String center) {
		Double start = v.get(near);
		if (start != null) {
			return start;
		}
		Double end = v.get(far);
		if (end != null) {
			return end - size;
		}
		Double mid = v.get(center);
		if (mid != null) {
			return mid - size / 2;
		}
		return 0;
	}

	private static double size(Map<String, Double> v, double preferred, boolean hasOwn, String near, String far,
			String center) {
		if (hasOwn) {
			return preferred;
		}
		Double start = v.get(near);
		Double end = v.get(far);
		if (start != null && end != null) {
			return end - start;
		}
		Double mid = v.get(center);
		if (mid != null && start != null) {
			return (mid - start) * 2;
		}
		if (mid != null && end != null) {
			return (end - mid) * 2;
		}
		return preferred;
	}

	private static double get(Map<String, Double> v, String k) {
		Double d = v.get(k);
		return d == null ? 0 : d;
	}

	static void childBoxes(LayoutNode node, Box box) {
		java.util.Map<String, Box[]> scaled = new java.util.HashMap<>();
		for (LayoutNode child : node.children) {
			boolean hasW = child.values.containsKey("w");
			boolean hasH = child.values.containsKey("h");
			double[] preferred = LayoutDriver.preferredSize(child, box.w, box.h);
			// a literal size inside a snake's cell scales as the snake was fitted (Vertical Bending
			// Process's 1 mm dummyConnPt, the connectors' ends: 1.215 pt at its 0.4287)
			if (node.hierScale != 1) {
				for (LayoutDefinition.Constraint c : child.constraints) {
					if (LayoutDriver.isSelfSizeConstraint(c) && "none".equals(c.refType) && "none".equals(c.op) && c.hasVal) {
						preferred["w".equals(c.type) ? 0 : 1] *= node.hierScale;
					}
				}
			}
			Map<String, Double> v = child.values;
			double w = size(v, preferred[0], hasW || v.containsKey("w"), "l", "r", "ctrX") + get(v, "wOff");
			double h = size(v, preferred[1], hasH || v.containsKey("h"), "t", "b", "ctrY") + get(v, "hOff");
			// a child placed by its r (b) alone moves by its rOff (bOff) as one placed by its l moves by its lOff: Cycle
			// Matrix's quadrant1 and quadrant4 at r = 0.5w with rOff = -0.01w, 4 pt left of where the engine put them, and
			// quadrant1 and quadrant2 by their bOff 4 pt up, at every count and frame measured (Word's round cr082-open3,
			// r05-01 to -09: 650 x 400, 400 x 400, 800 x 400, 650 x 650, one to four quadrants filled)
			double l = axis(v, w, "l", "r", "ctrX") + get(v, "lOff") + get(v, "ctrXOff")
					+ (v.containsKey("l") || v.containsKey("ctrX") ? 0 : get(v, "rOff"));
			double t = axis(v, h, "t", "b", "ctrY") + get(v, "tOff") + get(v, "ctrYOff")
					+ (v.containsKey("t") || v.containsKey("ctrY") ? 0 : get(v, "bOff"));
			child.box = new Box(box.x + l, box.y + t, w, h);
		}
		squeeze(node, box);
		for (LayoutNode child : node.children) {
			Box before = child.box;
			handScale(child);
			if (child.box != before) {
				scaled.put(child.name, new Box[] { before, child.box });
			}
		}
		// a node moving with a hand-scaled sibling: one inside it keeps its place on it, scaled with
		// it (Organization Chart's rootConnector in rootText: the hanging line leaves 0.1 of the
		// scaled width in); one reaching outside it moves as its top left does, its offset kept
		// (Hierarchy's background behind its text). Both scale as it does. Two layouts measured.
		// in a snake's cell the other parts stay where they sit in it (Vertical Bending Process's
		// connector points, moveWith its node: round cr082-step3 s1-09 to -11)
		boolean snakeCell = node.parent != null && "snake".equals(node.parent.algType());
		for (LayoutNode child : node.children) {
			String with = follows(child);
			Box[] t = with == null || snakeCell ? null : scaled.get(with);
			if (t == null || child.box == null || t[0].w <= 0 || t[0].h <= 0) {
				continue;
			}
			double fx = t[1].w / t[0].w, fy = t[1].h / t[0].h;
			Box b = child.box;
			boolean within = b.x >= t[0].x - 1e-9 && b.y >= t[0].y - 1e-9 && b.x + b.w <= t[0].x + t[0].w + 1e-9
					&& b.y + b.h <= t[0].y + t[0].h + 1e-9;
			// following by its constraints alone (no moveWith): only from inside the sibling, and not where it has a
			// hand scale of its own (Basic Pyramid's levelTx, the one measured; review)
			if (child.moveWith == null && (!within || AlgLinear.custScale(child, true) != 1 || AlgLinear.custScale(child, false) != 1)) {
				continue;
			}
			child.box = within
					? new Box(t[1].x + (b.x - t[0].x) * fx, t[1].y + (b.y - t[0].y) * fy, b.w * fx, b.h * fy)
					: new Box(b.x + t[1].x - t[0].x, b.y + t[1].y - t[0].y, b.w * fx, b.h * fy);
		}
	}

	/**
	 * Children reaching past the composite's right or bottom edge are squeezed back along that axis: every position
	 * from the composite's origin and every size along the axis by w over the farthest right (h over the farthest
	 * bottom), the other axis as it was (Bullet Timeline: each event's L1 and L2 at DropPin's r, 0.16h, and 0.83w wide,
	 * 7 pt past the composite at 650 x 400; Word's L1 is 210.08 pt for the stated 215.75, its ConnectLine 0.01h x the
	 * same 0.9737, the composites themselves where the lin put them: Word's round cr082-fit8 at 400 to 700 pt wide and 2
	 * to 8 nodes, 0.8696 to 0.9905; Bullet Timeline Inverted's ConnectorPoint 8.32 pt below its composite, 0.974659 along
	 * y alone). Measured past the right and the bottom edge; a child reaching past the left or top edge is left where its
	 * constraints put it, the bounding box aligned afterwards as before (Word scales the Inverted layout's ConnectorPoint
	 * above its composite by 0.950238 and centres the content, a factor not read: CR-082 phase 8 findings 8.2). Before
	 * the hand scales, which are the data's, not the layout's (not measured together). Not along an axis the composite
	 * or a child may grow along (a rule of INF: Horizontal Bullet List's composite, parTx and desTx, whose text makes
	 * the item taller than the lin's h and the lin then takes it; the survey's s82-21f1a076c3-02, exact before).
	 */
	static void squeeze(LayoutNode node, Box frame) {
		if (node.parent == null || !"lin".equals(node.parent.algType())) {
			return;
		}
		double right = 0, bottom = 0;
		boolean growsW = TextGrow.canGrow(node, "w"), growsH = TextGrow.canGrow(node, "h");
		for (LayoutNode child : node.children) {
			if (child.box != null) {
				right = Math.max(right, child.box.x + child.box.w - frame.x);
				bottom = Math.max(bottom, child.box.y + child.box.h - frame.y);
			}
			growsW |= TextGrow.canGrow(child, "w");
			growsH |= TextGrow.canGrow(child, "h");
		}
		double sx = !growsW && frame.w > 0 && right > frame.w + 1e-9 ? frame.w / right : 1;
		double sy = !growsH && frame.h > 0 && bottom > frame.h + 1e-9 ? frame.h / bottom : 1;
		if (sx == 1 && sy == 1) {
			return;
		}
		for (LayoutNode child : node.children) {
			Box b = child.box;
			if (b != null) {
				child.box = new Box(frame.x + (b.x - frame.x) * sx, frame.y + (b.y - frame.y) * sy, b.w * sx, b.h * sy);
			}
		}
	}

	private static final java.util.Set<String> POSITIONS = new java.util.HashSet<>(
			java.util.Arrays.asList("l", "t", "r", "b", "ctrX", "ctrY"));

	/**
	 * The sibling a child moves and scales with by hand edits: its moveWith, or, with none, the one sibling every
	 * constraint placing it reads (Basic Pyramid's levelTx, at level's ctrX and ctrY: Word's text box follows the
	 * level's custScaleX/Y and custLinFactX/Y, Word's rounds cr082-step3 p1-02 to p1-04 and cr082-moves m4-other-10,
	 * -11; CR-082 phase 8). A child placed by its own values, or from more than one sibling, follows none. One that
	 * follows by its constraints alone takes the sibling's scale only from inside it and with no scale of its own
	 * (childBoxes), and its move only with no move of its own (handMoves).
	 */
	static String follows(LayoutNode child) {
		if (child.moveWith != null || child.parent == null) {
			return child.moveWith;
		}
		String ref = null;
		for (LayoutDefinition.Constraint c : child.parent.constraints) {
			if (!"ch".equals(c.rel) || !POSITIONS.contains(c.type) || c.forName != null && !c.forName.equals(child.name)) {
				continue;
			}
			// one placing every child (no forName) places this one too: it isn't one sibling's alone (review)
			if (c.forName == null) {
				return null;
			}
			if (!"ch".equals(c.refFor) || c.refForName == null || c.refForName.equals(child.name)
					|| ref != null && !ref.equals(c.refForName)) {
				return null;
			}
			ref = c.refForName;
		}
		return ref;
	}

	/**
	 * A child's custScaleX / custScaleY (ECMA-376 Part 1, 21.4.3.7): its box scaled about its centre
	 * (Organization Chart's report, Word's round cr082-step3, h1).
	 */
	static void handScale(LayoutNode child) {
		double sx = AlgLinear.custScale(child, true);
		double sy = AlgLinear.custScale(child, false);
		// a connector's hand edits apply to the box its routing gives it (AlgConnector), not to the box its composite
		// states, which sizes its arrow head and stem (Segmented Cycle's arrowWedge at custScaleY 150 %: 566.40 tall
		// with the stem and head as they were; Word's round cr082-open, op05)
		if (sx == 1 && sy == 1 || "conn".equals(child.algType())) {
			return;
		}
		Box b = child.box;
		double w = b.w * sx, h = b.h * sy;
		child.laidOut = b;
		child.box = new Box(b.x + (b.w - w) / 2, b.y + (b.h - h) / 2, w, h);
	}

	/**
	 * The algorithms whose children a hand move moves by their own size: a composite's, a snake's
	 * (Basic Block List, round cr082-moves, m4: held at the frame's right edge too), a hierRoot's
	 * (Horizontal Hierarchy's text, m3), a hierChild's that are plain shapes (Hierarchy List's
	 * childText, round cr082-hlist, h2). A cycle's children don't move (Basic Cycle, m4); a lin's
	 * have their own rule.
	 */
	private static final java.util.Set<String> MOVED_BY_OWN_SIZE = new java.util.HashSet<>(
			java.util.Arrays.asList("composite", "snake", "hierRoot", "hierChild"));

	/**
	 * custLinFactX / Y and custLinFactNeighborX / Y on a composite's or a snake's children
	 * (ECMA-376 Part 1, 21.4.3.7), applied once the whole diagram is laid out: the child moves by
	 * the fraction of its own width (X) or height (Y) before any hand scale, both forms alike, and
	 * stays inside the diagram's frame; the siblings that move with it follow by as much. Nothing
	 * is laid out again: in a hierarchy the node leaves its subtree, its neighbours and its manager where they were
	 * (Organization Chart and Hierarchy, Word's round cr082-step3, h2 and h3). A hand-scaled node
	 * moves by its unscaled size, and the frame holds it on every side (round cr082-moves, m1).
	 * A lin's children have their own rule ({@link AlgLinear}).
	 */
	static void handMoves(LayoutNode root) {
		Box frame = root.box;
		if (frame == null) {
			return;
		}
		for (LayoutNode node : root.flatten()) {
			if (node.parent == null || !MOVED_BY_OWN_SIZE.contains(node.parent.algType()) || node.box == null) {
				continue;
			}
			double[] d = handMove(node, frame);
			if (d == null) {
				continue;
			}
			shift(node, d[0], d[1]);
			for (LayoutNode sibling : node.parent.children) {
				// a node following by its constraints alone, moved by hand itself, moves by its own edit only (vList4's
				// box and img, each moved: the survey's s82-420c436a4d-01)
				if (sibling != node && node.name != null && node.name.equals(follows(sibling))
						&& (sibling.moveWith != null || handMove(sibling, frame) == null)) {
					shift(sibling, d[0], d[1]);
				}
			}
		}
	}

	/** The child's move {dx, dy} by its own custLinFact* edits, held to the frame; null for none. */
	private static double[] handMove(LayoutNode node, Box frame) {
		org.docx4j.dml.diagram.CTElemPropSet pr = node.point.presByName.get(node.name);
		if (pr == null) {
			return null;
		}
		double fx = factor(pr.getCustLinFactX()) + factor(pr.getCustLinFactNeighborX());
		double fy = factor(pr.getCustLinFactY()) + factor(pr.getCustLinFactNeighborY());
		if (fx == 0 && fy == 0) {
			return null;
		}
		Box b = node.box;
		double w = b.w / AlgLinear.custScale(node, true);
		double h = b.h / AlgLinear.custScale(node, false);
		// the frame holds the move, never pulls the node back in: one already past the frame's edge (hand-scaled out of
		// it) moved further out stays where it is (Opposing Ideas' arrows at 146 and 163 % with custLinFactX -36 and 56 %
		// and custLinFactNeighborX -100 and 100 %: 20.03 and 24.16 pt past the frame's sides, unmoved; Word's round
		// cr082-edit, OpposingIdeas-02)
		double x = Math.max(Math.min(frame.x, b.x), Math.min(b.x + fx * w, Math.max(frame.x + frame.w - b.w, b.x)));
		double y = Math.max(Math.min(frame.y, b.y), Math.min(b.y + fy * h, Math.max(frame.y + frame.h - b.h, b.y)));
		return new double[] { x - b.x, y - b.y };
	}

	private static double factor(Integer v) {
		return v == null ? 0 : v / 100000.0;
	}

	private static void shift(LayoutNode node, double dx, double dy) {
		for (LayoutNode n : node.flatten()) {
			if (n.box != null) {
				n.box.x += dx;
				n.box.y += dy;
				n.handShift = n.handShift == null ? new double[] { dx, dy }
						: new double[] { n.handShift[0] + dx, n.handShift[1] + dy };
			}
		}
	}

	static double alignStart(double free, String align, String start, String end) {
		if (start.equals(align)) {
			return 0;
		}
		if (end.equals(align)) {
			return free;
		}
		return free / 2;
	}

	/** The bounds of a composite's children laid out in its box (their values kept), or null for none. */
	private static Box contentBounds(LayoutNode comp) {
		return contentBounds(comp, false);
	}

	/** As above; {@code arranged}: after the composite has aligned its children as it will. */
	private static Box contentBounds(LayoutNode comp, boolean arranged) {
		java.util.List<LayoutNode> nodes = comp.flatten();
		java.util.List<Map<String, Double>> saved = new java.util.ArrayList<>();
		for (LayoutNode n : nodes) {
			saved.add(new java.util.HashMap<>(n.values));
		}
		Box box = comp.box;
		Box frame = frame(comp, box);
		LayoutDriver.evaluateWithReference(comp, frame.w, frame.h);
		childBoxes(comp, frame);
		if (arranged) {
			align(comp, frame);
		}
		java.util.List<Box> boxes = new java.util.ArrayList<>();
		for (LayoutNode c : comp.children) {
			if (c.box != null && c.box.w > 0 && c.box.h > 0) {
				Box b = c.box;
				if (arranged && "composite".equals(c.algType()) && !c.children.isEmpty()) {
					// as align counted it: a child aligning nothing by its content (Cycle Matrix's child1group in the children
					// composite, child1 at 150 %: 40.30..609.70 with the placeholder, as much past the box on both sides)
					boolean freeX = "none".equals(c.alg.param("horzAlign")), freeY = "none".equals(c.alg.param("vertAlign"));
					Box content = freeX || freeY ? contentBounds(c) : null;
					if (content != null) {
						b = new Box(freeX ? content.x : b.x, freeY ? content.y : b.y, freeX ? content.w : b.w, freeY ? content.h : b.h);
					}
				}
				boxes.add(b);
			}
		}
		for (int i = 0; i < nodes.size(); i++) {
			nodes.get(i).values.clear();
			nodes.get(i).values.putAll(saved.get(i));
		}
		comp.box = box;
		return boxes.isEmpty() ? null : HierShape.boundsOf(boxes);
	}

	/** The whole node, or with an ar parameter the largest box of that aspect that fits, aligned. */
	static Box frame(LayoutNode node, Box box) {
		double ratio;
		try {
			String ar = node.alg.param("ar");
			ratio = ar == null ? Double.NaN : Double.parseDouble(ar);
		} catch (NumberFormatException e) {
			ratio = Double.NaN;
		}
		if (!(ratio > 0) || Double.isInfinite(ratio) || box.w <= 0 || box.h <= 0) {
			return box;
		}
		double w = Math.min(box.w, box.h * ratio);
		double h = w / ratio;
		return new Box(box.x + alignStart(box.w - w, node.alg.param("horzAlign"), "l", "r"),
				box.y + alignStart(box.h - h, node.alg.param("vertAlign"), "t", "b"), w, h);
	}

	static void arrange(LayoutNode node) {
		Box box = node.box;
		if (box == null) {
			return;
		}
		Box frame = frame(node, box);
		if (frame != box) {
			LayoutDriver.evaluateWithReference(node, frame.w, frame.h);
		}
		childBoxes(node, frame);
		align(node, frame);
	}

	/**
	 * After the subtree is laid out, for a composite holding a lin that holds a hierarchy (Labeled
	 * Hierarchy, round cr082-step3, l1, its only measured case): align what the children draw, not
	 * their boxes, which fill the frame (the tree fitted smaller than its lin, a band list that
	 * draws nothing). Not wider: a lin of dots whose text is hidden geometry would be dragged to
	 * centre the dots (Numbered Dots, Small Dots, Bullet Timeline).
	 */
	static void alignDrawn(LayoutNode node) {
		Box frame = node.box == null ? null : frame(node, node.box);
		if (frame == null) {
			return;
		}
		java.util.List<Box> drawn = new java.util.ArrayList<>();
		boolean container = false;
		for (LayoutNode c : node.children) {
			container |= "lin".equals(c.algType()) && AlgLinear.holdsHierarchy(c);
			for (LayoutNode n : c.flatten()) {
				boolean draws = n.shape != null && n.shape.type != null && !n.shape.hideGeom
						&& !"conn".equals(n.algType());
				if (draws && n.box != null && n.box.w > 0 && n.box.h > 0) {
					drawn.add(n.box);
				}
			}
		}
		if (!container || drawn.isEmpty()) {
			return;
		}
		Box b = HierShape.boundsOf(drawn);
		String horz = node.alg.param("horzAlign");
		String vert = node.alg.param("vertAlign");
		double dx = "none".equals(horz) ? 0 : frame.x + alignStart(frame.w - b.w, horz, "l", "r") - b.x;
		double dy = "none".equals(vert) ? 0 : frame.y + alignStart(frame.h - b.h, vert, "t", "b") - b.y;
		if (Math.abs(dx) < 1e-9 && Math.abs(dy) < 1e-9) {
			return;
		}
		for (LayoutNode c : node.children) {
			for (LayoutNode n : c.flatten()) {
				if (n.box != null) {
					n.box.x += dx;
					n.box.y += dy;
				}
			}
		}
	}

	/**
	 * The children's bounding box aligned in the frame (centred unless none). Where a descendant is hand-scaled, a
	 * composite child counts by what its own children take, laid out in its box, not by its box: Upward Arrow's arrow at
	 * custScaleY 70 % (60..340 of 400) beside arrowDiagram3, a composite the whole frame high whose bullets and text
	 * reach 101..400: Word centres 60..400, everything 30 pt up (round cr082-edit, arrow2-04), and past the frame too
	 * (round cr082-open, op03). Unedited, a composite child's box stands (a lin's always: Numbered Dots' hidden text
	 * would drag its dots).
	 */
	private static void align(LayoutNode node, Box frame) {
		double left = Double.POSITIVE_INFINITY, top = Double.POSITIVE_INFINITY;
		double right = Double.NEGATIVE_INFINITY, bottom = Double.NEGATIVE_INFINITY;
		boolean any = false;
		// at the root, and in a nested composite too: Cycle Matrix's children composite, whose child1group (aligning
		// nothing) holds child1 at custScaleX 150 % reaching 49.4 pt past the composite's left: Word centres the content
		// with the placeholder, everything 24.7 pt right; child3 past its right with four nodes, 24.7 left (Word's round
		// cr082-open3, r05-12 and -13)
		boolean edited = AlgLinear.handScaledPart(node);
		if (node.slot != null) {
			// in the slot its parts' scaled extent takes, where the run or snake holding it gave one: Framed Text Picture's
			// cell, its ParentText at custScaleX 150 % reaching 23.76 pt past the cell: the Image stays at the cell's left
			// (round cr082-edit, FramedTextPicture-03); Vertical Picture List's comp, its img at 150 % reaching 20 pt left
			// of the row, which is its slot: the parts 10 pt right (vList4-04)
			frame = node.slot;
		}
		for (LayoutNode c : node.children) {
			if (c.box == null) {
				continue;
			}
			Box b = c.box;
			if (edited && "composite".equals(c.algType()) && !c.children.isEmpty()) {
				// its content in full, past its box too, along an axis it doesn't align its own children on (horzAlign /
				// vertAlign none: Upward Arrow's arrowDiagram3, its last text box at custScaleX 200 % reaching 11 pt past
				// the frame's right: everything 8 pt left; Word's round cr082-open, op03-02 and -03); its box where it
				// aligns them (Titled Matrix's matrix, its tile4 at 120 or 150 % past the frame: nothing moves; round
				// cr082-edit matrix1-04, round cr082-open op04)
				Box content = contentBounds(c);
				boolean freeX = "none".equals(c.alg.param("horzAlign")), freeY = "none".equals(c.alg.param("vertAlign"));
				if (content != null && (freeX || freeY)) {
					b = new Box(freeX ? content.x : b.x, freeY ? content.y : b.y, freeX ? content.w : b.w, freeY ? content.h : b.h);
				}
				// along an axis it aligns its own children on, at the root: its box and what its children take once it has
				// aligned them, a hand-scaled part past the box counting. Phased Process's middleComposite, its circ1 at
				// custScaleY 150 % reaching 13.1 pt above everything else: Word centres 15.70..371.18, everything 6.56 pt down;
				// at 200 % 19.09 down, the circle past the frame at both ends and nothing shrunk; at custScaleX 150 % 0.60 left
				// (Word's round cr082-open4, s02-02 to -04). A composite that centres its own content about its box (Cycle
				// Matrix's circle, by its placeholder) adds as much on both sides and moves nothing here.
				if (node.parent == null && !(freeX && freeY)) {
					Box arranged = contentBounds(c, true);
					if (arranged != null) {
						double x0 = freeX ? b.x : Math.min(b.x, arranged.x), x1 = freeX ? b.x + b.w : Math.max(b.x + b.w, arranged.x + arranged.w);
						double y0 = freeY ? b.y : Math.min(b.y, arranged.y), y1 = freeY ? b.y + b.h : Math.max(b.y + b.h, arranged.y + arranged.h);
						b = new Box(x0, y0, x1 - x0, y1 - y0);
					}
				}
			}
			any = true;
			left = Math.min(left, b.x);
			top = Math.min(top, b.y);
			right = Math.max(right, b.x + b.w);
			bottom = Math.max(bottom, b.y + b.h);
		}
		if (!any) {
			return;
		}
		String horz = node.alg.param("horzAlign");
		String vert = node.alg.param("vertAlign");
		double dx = "none".equals(horz) ? 0 : frame.x + alignStart(frame.w - (right - left), horz, "l", "r") - left;
		double dy = "none".equals(vert) ? 0 : frame.y + alignStart(frame.h - (bottom - top), vert, "t", "b") - top;
		if (Math.abs(dx) < 1e-9 && Math.abs(dy) < 1e-9) {
			return;
		}
		for (LayoutNode c : node.children) {
			if (c.box != null) {
				c.box.x += dx;
				c.box.y += dy;
			}
		}
		if (edited && node.parent != null && Math.abs(dy) > 1e-9) {
			movedPastFrame(node, top, bottom, dy);
		}
	}

	/**
	 * A nested composite keeping an aspect (an ar parameter) whose hand-scaled content reached past the frame's top or
	 * bottom, and which centred that content by moving it: the root records the move, and the diagram is laid out again
	 * in a frame smaller by frame / (frame + the move), centred (SmartArtLayout.layout). Cycle Matrix's circle (ar 1), its
	 * quadrant1 at custScaleY 150 % reaching 20.50 pt above the circle and the frame: the content 10.25 down, and Word's
	 * whole diagram 400 / 410.25 of itself (round cr082-open3 r05-11, -14); at 200 % 63.80 above, 400 / 431.90; quadrant3
	 * downward the same within 0.1 pt; child1 at custScaleY 150 % in the children composite (ar 1.3), 400 / 416 (round
	 * cr082-open4, s01-02 to -04 and -07). What decides, from round cr082-open5:
	 * <ul>
	 * <li>the nested composite's aspect, not the root's: Titled Matrix's matrix keeps none and its tiles, carried 10 and
	 * 25 pt past the frame's top by tile4 at custScaleY 120 and 150 %, stay their size, under the gallery's root and
	 * under one given an ar (t02-02, -04, -05); Cycle Matrix under a root with its ar removed is still laid out again
	 * (t01-05);</li>
	 * <li>the scaled content past the frame before the composite centres it, not what is carried past it after: under
	 * the root with no ar the circle is 320 pt of the 400, quadrant1 at 150 % reaches 16.40 above the circle and stays
	 * 23.60 inside the frame: 8.20 down and nothing laid out again (t01-04); at 200 % it reaches 11.04 past the frame,
	 * the content moves 25.52 and the diagram is 400 / 425.7 of itself, nothing carried past the frame (t01-05). The same
	 * edits in a 400 x 400 frame stay inside it (round cr082-open4 s01-11);</li>
	 * <li>vertical only: quadrant1 at custScaleX 200 % 2.9 and 2.2 pt past the frame's left in frames 400 and 300 pt wide
	 * moves the content and shrinks nothing (round cr082-open4 s01-10, round cr082-open5 t01-08).</li>
	 * </ul>
	 * A composite that doesn't move its content records nothing (Phased Process's middleComposite, its circ1 the
	 * composite's size: s02-04).
	 */
	private static void movedPastFrame(LayoutNode node, double top, double bottom, double dy) {
		LayoutNode root = node;
		while (root.parent != null) {
			root = root.parent;
		}
		if (root.box == null || node.alg.param("ar") == null) {
			return;
		}
		if (top < root.box.y - 1e-6 || bottom > root.box.y + root.box.h + 1e-6) {
			root.pastFrame = Math.max(root.pastFrame, Math.abs(dy));
		}
	}
}
