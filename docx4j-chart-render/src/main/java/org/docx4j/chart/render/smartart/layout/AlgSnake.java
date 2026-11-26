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
    src/core/diagram/engine/alg-snake.ts and snake-rule-fit.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext: the
    grid is scaled by Word's bisection on the scale, where ooxml took the exact fit (CR-082
    phase 4, findings section 13.6).

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.chart.render.smartart.layout.DataModel.PointType;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Constraint;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The snake algorithm (ECMA-376 Part 1, 21.4.2): the node's content points fill a grid line by
 * line, each at the size its constraints gave it, the whole grid scaled uniformly to fit the node
 * (shrunk, never grown) by Word's bisection on the scale, as lin's ({@link AlgLinear#bisect}).
 *
 * <ul>
 * <li>The cells are the children other than transitions; a sibTrans child between two cells is a
 * spacer whose w (h for flowDir="col") is the gap along a line; the node's sp is the gap between
 * lines.</li>
 * <li>A line holds bkPtFixedVal cells for bkpt="fixed"; otherwise every line length is tried and
 * the one whose grid scales largest into the node wins (bkpt="bal" then evens the lines out).</li>
 * <li>flowDir picks the line's axis, contDir="revDir" reverses alternate lines, grDir the starting
 * corner, off="ctr" centres a short last line, horzAlign / vertAlign place the grid (centred by
 * default).</li>
 * <li>A rule that shrinks the cells, where they grow to their text (Meet the Team's w rule on
 * compNode), re-lays the grid at each width tried: a five-step bisection between the rule's val
 * and the cells' width, keeping the last width that fits, else the rule's val.</li>
 * </ul>
 */
final class AlgSnake {

	private AlgSnake() {
	}

	private static final Logger log = LoggerFactory.getLogger(AlgSnake.class);

	/** The rule-shrunk snake's bisection steps. */
	static final int PROBES = 5;

	static final class Metrics {
		final double cellW;
		final double cellH;
		/** The gap between cells along a line, and between lines. */
		final double along;
		final double across;
		/** The line length a rule fit settled on, or 0. */
		final int cols;

		Metrics(double cellW, double cellH, double along, double across, int cols) {
			this.cellW = cellW;
			this.cellH = cellH;
			this.along = along;
			this.across = across;
			this.cols = cols;
		}
	}

	private static boolean isSpacer(LayoutNode child) {
		return child.point.type == PointType.SIB_TRANS || child.point.type == PointType.PAR_TRANS;
	}

	/**
	 * A cell's size: what the snake's constraints gave it, completed by the cell's own self-scoped
	 * size constraints (Basic Bending Process's h = 0.6 w). A self-scoped literal doesn't override a
	 * size the parent gave (Bending Picture Accent List's w val="1" only fixes the aspect).
	 */
	private static double[] cellSize(LayoutNode cell, Box box) {
		boolean hasW = cell.values.containsKey("w");
		boolean hasH = cell.values.containsKey("h");
		for (Constraint c : cell.constraints) {
			if (!LayoutDriver.isSelfSizeConstraint(c)) {
				continue;
			}
			boolean literal = "none".equals(c.refType);
			if (literal && ("w".equals(c.type) ? hasW : hasH)) {
				continue;
			}
			Constraints.apply(cell, c);
		}
		Double w = cell.values.get("w");
		Double h = cell.values.get("h");
		double cw = w == null ? box.w : w;
		double ch = h == null ? box.h : h;
		// a composite cell with an aspect ratio takes the frame it draws (Picture Caption List's ar
		// 0.943 on h = 1.06 w: the pitch is that frame's width plus the gap)
		if ("composite".equals(cell.algType()) && cw > 0 && ch > 0) {
			Box frame = AlgComposite.frame(cell, new Box(0, 0, cw, ch));
			return new double[] { frame.w, frame.h };
		}
		return new double[] { cw, ch };
	}

	private static Metrics metricsOf(LayoutNode node, Box box, List<LayoutNode> cells, List<LayoutNode> spacers,
			boolean row) {
		double cellW = Double.NEGATIVE_INFINITY, cellH = Double.NEGATIVE_INFINITY;
		for (LayoutNode c : cells) {
			double[] s = cellSize(c, box);
			cellW = Math.max(cellW, s[0]);
			cellH = Math.max(cellH, s[1]);
		}
		// a spacer's own size, else 0; sibSp only where there is none
		double along = spacers.isEmpty() ? value(node, "sibSp", 0) : value(spacers.get(0), row ? "w" : "h", 0);
		return new Metrics(cellW, cellH, Math.max(0, along), Math.max(0, value(node, "sp", 0)), 0);
	}

	/** The rule fit's gap along a line: the spacer's size, else sibSp. */
	private static double alongGap(LayoutNode node, List<LayoutNode> spacers, boolean row) {
		if (!spacers.isEmpty()) {
			Double v = spacers.get(0).values.get(row ? "w" : "h");
			if (v != null) {
				return v;
			}
		}
		return value(node, "sibSp", 0);
	}

	private static double value(LayoutNode node, String type, double fallback) {
		Double v = node.values.get(type);
		return v == null ? fallback : v;
	}

	/** {cols, rows} of a grid of n cells in lines of lineLen. */
	private static int[] dimsFor(int lineLen, int n, boolean row) {
		int lines = Math.max(1, (int) Math.ceil(n / (double) lineLen));
		return row ? new int[] { lineLen, lines } : new int[] { lines, lineLen };
	}

	/** {w, h} of the grid. */
	private static double[] gridSize(int[] dims, Metrics m, boolean row) {
		int lineLen = row ? dims[0] : dims[1];
		int lines = row ? dims[1] : dims[0];
		double alongLen = lineLen * (row ? m.cellW : m.cellH) + (lineLen - 1) * m.along;
		double acrossLen = lines * (row ? m.cellH : m.cellW) + (lines - 1) * m.across;
		return row ? new double[] { alongLen, acrossLen } : new double[] { acrossLen, alongLen };
	}

	private static int[] chooseDims(LayoutNode node, int n, Metrics m, Box box, boolean row) {
		Double fixed = node.values.get("bkPtFixedVal");
		if (fixed == null) {
			try {
				String p = node.alg.param("bkPtFixedVal");
				fixed = p == null ? null : Double.valueOf(p);
			} catch (NumberFormatException e) {
				fixed = null;
			}
		}
		if ("fixed".equals(node.alg.param("bkpt")) && fixed != null && Double.isFinite(fixed) && fixed > 0) {
			return dimsFor((int) Math.min(n, Math.round(fixed)), n, row);
		}
		int[] best = dimsFor(n, n, row);
		double bestScale = Double.NEGATIVE_INFINITY;
		for (int lineLen = n; lineLen >= 1; lineLen--) {
			int[] dims = dimsFor(lineLen, n, row);
			double[] size = gridSize(dims, m, row);
			double scale = Math.min(box.w / Math.max(1e-9, size[0]), box.h / Math.max(1e-9, size[1]));
			if (scale > bestScale + 1e-9) {
				best = dims;
				bestScale = scale;
			}
		}
		if ("bal".equals(node.alg.param("bkpt"))) {
			int lines = row ? best[1] : best[0];
			return dimsFor((int) Math.ceil(n / (double) lines), n, row);
		}
		return best;
	}

	static void arrange(LayoutNode node) {
		Box box = node.box;
		List<LayoutNode> cells = new ArrayList<>();
		List<LayoutNode> spacers = new ArrayList<>();
		for (LayoutNode c : node.children) {
			(isSpacer(c) ? spacers : cells).add(c);
		}
		if (box == null || cells.isEmpty()) {
			return;
		}
		boolean row = !"col".equals(node.alg.param("flowDir"));
		Metrics ruled = fitByRule(node, box, cells, spacers, row);
		Metrics m = ruled != null ? ruled : metricsOf(node, box, cells, spacers, row);
		if (!(m.cellW > 0) || !(m.cellH > 0)) {
			return;
		}
		int n = cells.size();
		if (ruled == null && handScaled(cells) && !drawsSpacer(spacers)) {
			arrangeScaled(node, box, cells, spacers, m, row);
			return;
		}
		int[] dims = ruled != null ? dimsFor(ruled.cols, n, row) : chooseDims(node, n, m, box, row);
		double[] size = gridSize(dims, m, row);
		// shrink to fit, never grow (Text Card Short Line's four 0.22 W cards keep that width), by
		// Word's bisection on the scale (Basic Block List: 969/2048 of the reference width)
		double scale = AlgLinear.gridScale(Math.min(box.w / size[0], box.h / size[1]));
		double cw = m.cellW * scale;
		double ch = m.cellH * scale;
		double along = m.along * scale;
		double across = m.across * scale;
		double x0 = box.x + AlgComposite.alignStart(box.w - size[0] * scale, node.alg.param("horzAlign"), "l", "r");
		double y0 = box.y + AlgComposite.alignStart(box.h - size[1] * scale, node.alg.param("vertAlign"), "t", "b");
		int lineLen = row ? dims[0] : dims[1];
		String grDir = node.alg.param("grDir") == null ? "tL" : node.alg.param("grDir");
		boolean fromRight = "tR".equals(grDir) || "bR".equals(grDir);
		boolean fromBottom = "bL".equals(grDir) || "bR".equals(grDir);
		boolean reverseAlternate = "revDir".equals(node.alg.param("contDir"));
		boolean centreShort = "ctr".equals(node.alg.param("off"));
		if (log.isDebugEnabled()) {
			log.debug(String.format("snake %s dims=%dx%d cell=%.4fx%.4f gaps=%.4f/%.4f scale=%.6f%s", node.name,
					dims[0], dims[1], m.cellW, m.cellH, m.along, m.across, scale, ruled != null ? " ruled" : ""));
		}
		// a cell's parts hand-scaled past it: its slot along the line grows to their extent (partsHandExtent)
		double[][] parts = new double[n][];
		boolean plain = !reverseAlternate && !fromRight && !fromBottom;
		for (int i = 0; plain && i < n; i++) {
			parts[i] = AlgLinear.partsHandExtent(cells.get(i), cw, ch, row);
		}
		for (int i = 0; i < n; i++) {
			LayoutNode cell = cells.get(i);
			int line = i / lineLen;
			int inLine = Math.min(lineLen, n - line * lineLen);
			// a reversed line runs back from the far end of a full line, so a short last line hugs
			// that end (Basic Bending Process: Node Four under Node Three)
			boolean reversedLine = reverseAlternate && line % 2 == 1;
			int pos = reversedLine ? lineLen - 1 - (i % lineLen) : i % lineLen;
			double centre = centreShort ? (lineLen - inLine) / 2.0 : 0;
			double shortShift = reversedLine ? -centre : centre;
			double col = row ? pos + shortShift : line;
			double rowIdx = row ? line : pos + shortShift;
			if (fromRight) {
				col = dims[0] - 1 - col;
			}
			if (fromBottom) {
				rowIdx = dims[1] - 1 - rowIdx;
			}
			double gapX = row ? along : across;
			double gapY = row ? across : along;
			cell.box = new Box(x0 + col * (cw + gapX), y0 + rowIdx * (ch + gapY), cw, ch);
			double[] slot = grownSlot(parts, line, lineLen, n, pos, row ? cw : ch, node.alg.param(row ? "horzAlign" : "vertAlign"), row);
			cell.slot = null;
			if (slot != null) {
				if (row) {
					cell.box.x += slot[0];
				} else {
					cell.box.y += slot[0];
				}
				if ("composite".equals(cell.algType())) {
					// the cell aligns its parts in its slot (AlgComposite.align): Framed Text Picture's Image stays at the
					// cell's left, the slot having grown to the right
					cell.slot = row ? new Box(cell.box.x + slot[1], cell.box.y, slot[2], ch) : new Box(cell.box.x, cell.box.y + slot[1], cw, slot[2]);
				}
			}
			for (LayoutNode d : cell.flatten()) {
				d.hierScale = scale;
			}
		}
		for (LayoutNode s : spacers) {
			s.box = new Box(box.x, box.y, 0, 0);
		}
	}

	/**
	 * How far along its line a cell moves where a cell of the line holds hand-scaled parts reaching past it (Framed Text
	 * Picture, Word's round cr082-edit FramedTextPicture-03: the first item's ParentText at custScaleX 150 % reaches
	 * 23.76 pt past its cell; the second item of the row 23.74 further right, the row centred again so both items' cells
	 * move 11.87 outward, the second row as it was): the line's slots are each cell's size or its parts' extent, the
	 * cell at its slot's start less where its parts begin before it; the line placed by the snake's alignment (ctr
	 * unless l or r). Null where no cell of the line has such parts (the grid as it is). Measured on a left-to-right
	 * row from the top left; a reversed or right-to-left grid keeps its grid.
	 */
	private static double[] grownSlot(double[][] parts, int line, int lineLen, int n, int pos, double cellAlong, String align, boolean row) {
		int from = line * lineLen, to = Math.min(n, from + lineLen);
		boolean any = false;
		for (int j = from; j < to; j++) {
			any |= parts[j] != null;
		}
		if (!any) {
			return null;
		}
		double growth = 0, before = 0;
		for (int j = from; j < to; j++) {
			double slot = parts[j] == null ? cellAlong : Math.max(cellAlong, parts[j][1] - parts[j][0]);
			growth += slot - cellAlong;
			if (j - from < pos) {
				before += slot - cellAlong;
			}
		}
		double lo = parts[from + pos] == null ? 0 : Math.min(0, parts[from + pos][0]);
		double own = parts[from + pos] == null ? cellAlong : Math.max(cellAlong, parts[from + pos][1] - parts[from + pos][0]);
		double lineShift = AlgComposite.alignStart(-growth, align == null ? "ctr" : align, row ? "l" : "t", row ? "r" : "b");
		// {the cell's move, its slot's start from the cell, the slot's length}
		return new double[] { lineShift + before - lo, lo, own };
	}

	// ---- hand-scaled cells (Word's round cr082-step3, s1)

	/**
	 * Whether a transition between cells draws a shape that isn't a connector: the hand-scaled path
	 * places none, so it's taken only where they draw nothing or are connectors, routed later
	 * (Basic Block List; Vertical Bending Process's arrows).
	 */
	private static boolean drawsSpacer(List<LayoutNode> spacers) {
		for (LayoutNode s : spacers) {
			for (LayoutNode n : s.flatten()) {
				// a connector is routed once the cells have their boxes, so it isn't lost
				if (!"conn".equals(n.algType()) && n.shape != null && n.shape.type != null && !n.shape.hideGeom) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean handScaled(List<LayoutNode> cells) {
		for (LayoutNode c : cells) {
			if (cellScale(c, true) != 1 || cellScale(c, false) != 1) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A cell's hand scale: its own, else that of the child that fills it (Vertical Bending Process's
	 * node, sized w and h from its compNode, carries the edit: round cr082-step3, s1-09 to -11).
	 */
	static double cellScale(LayoutNode cell, boolean x) {
		double own = AlgLinear.custScale(cell, x);
		if (own != 1 || !"composite".equals(cell.algType())) {
			return own;
		}
		for (LayoutNode child : cell.children) {
			if (fills(cell, child, "w") && fills(cell, child, "h")) {
				double f = AlgLinear.custScale(child, x);
				if (f != 1) {
					return f;
				}
			}
		}
		return 1;
	}

	private static boolean fills(LayoutNode cell, LayoutNode child, String type) {
		for (Constraint c : cell.constraints) {
			if (type.equals(c.type) && type.equals(c.refType) && child.name.equals(c.forName) && "ch".equals(c.rel)
					&& c.fact == 1 && c.refForName == null) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Lines of cells at trial scale s: each cell's {w, h} hand-scaled, wrapped greedily; with
	 * bkpt="bal" (or "fixed") in lines of the length the unscaled grid takes, lineLen, as Word keeps
	 * Vertical Bending Process's two-and-one with every node 200% tall (s1-10).
	 */
	private static List<List<double[]>> flow(LayoutNode node, List<LayoutNode> cells, Metrics m, double s, double alongMax,
			boolean row, int lineLen) {
		if (lineLen <= 0) {
			return flow(cells, m, s, alongMax, row);
		}
		List<List<double[]>> lines = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++) {
			if (i % lineLen == 0) {
				lines.add(new ArrayList<>());
			}
			LayoutNode c = cells.get(i);
			lines.get(lines.size() - 1).add(new double[] { m.cellW * s * cellScale(c, true), m.cellH * s * cellScale(c, false) });
		}
		return lines;
	}

	private static List<List<double[]>> flow(List<LayoutNode> cells, Metrics m, double s, double alongMax, boolean row) {
		List<List<double[]>> lines = new ArrayList<>();
		List<double[]> line = new ArrayList<>();
		double used = 0;
		for (LayoutNode c : cells) {
			double w = m.cellW * s * cellScale(c, true), h = m.cellH * s * cellScale(c, false);
			double along = row ? w : h;
			double next = line.isEmpty() ? along : used + m.along * s + along;
			if (!line.isEmpty() && next > alongMax + 1e-9) {
				lines.add(line);
				line = new ArrayList<>();
				next = along;
			}
			line.add(new double[] { w, h });
			used = next;
		}
		lines.add(line);
		return lines;
	}

	private static double lineAcross(List<double[]> line, boolean row) {
		double t = 0;
		for (double[] c : line) {
			t = Math.max(t, row ? c[1] : c[0]);
		}
		return t;
	}

	private static double lineAlong(List<double[]> line, double gap, boolean row) {
		double t = gap * (line.size() - 1);
		for (double[] c : line) {
			t += row ? c[0] : c[1];
		}
		return t;
	}

	/**
	 * A snake with hand-scaled cells (Basic Block List, round cr082-step3, s1): the cells enter the
	 * flow at their scaled size, a line breaking where the next no longer fits; a line is as thick
	 * as its thickest cell, the cells centred across it; each line centred along the grid; the base
	 * size on the bisection grid of the largest that fits (Basic Block List with one node 150% wide:
	 * the same 969/2048, the node alone on its line; every node 120%: 818/2048; every node 150% tall:
	 * 663/2048; one node 150% tall: 787/2048).
	 */
	private static void arrangeScaled(LayoutNode node, Box box, List<LayoutNode> cells, List<LayoutNode> spacers,
			Metrics m, boolean row) {
		double alongMax = row ? box.w : box.h, acrossMax = row ? box.h : box.w;
		String bkpt = node.alg.param("bkpt");
		int[] dims = "bal".equals(bkpt) || "fixed".equals(bkpt) ? chooseDims(node, cells.size(), m, box, row) : null;
		int lineLen = dims == null ? 0 : row ? dims[0] : dims[1];
		double scale = AlgLinear.bisect(s -> {
			List<List<double[]>> lines = flow(node, cells, m, s, alongMax, row, lineLen);
			double across = m.across * s * (lines.size() - 1);
			for (List<double[]> l : lines) {
				across += lineAcross(l, row);
				if (lineAlong(l, m.along * s, row) > alongMax + 1e-9) {
					return false;
				}
			}
			return across <= acrossMax + 1e-9;
		});
		if (!(scale > 0)) {
			return;
		}
		List<List<double[]>> lines = flow(node, cells, m, scale, alongMax, row, lineLen);
		double gapAlong = m.along * scale, gapAcross = m.across * scale;
		double gridAlong = 0, gridAcross = gapAcross * (lines.size() - 1);
		for (List<double[]> l : lines) {
			gridAlong = Math.max(gridAlong, lineAlong(l, gapAlong, row));
			gridAcross += lineAcross(l, row);
		}
		double gridW = row ? gridAlong : gridAcross, gridH = row ? gridAcross : gridAlong;
		double x0 = box.x + AlgComposite.alignStart(box.w - gridW, node.alg.param("horzAlign"), "l", "r");
		double y0 = box.y + AlgComposite.alignStart(box.h - gridH, node.alg.param("vertAlign"), "t", "b");
		boolean reverseAlternate = "revDir".equals(node.alg.param("contDir"));
		boolean centreLines = "ctr".equals(node.alg.param("off"));
		int i = 0;
		double acrossAt = 0;
		for (int li = 0; li < lines.size(); li++) {
			List<double[]> l = lines.get(li);
			double thick = lineAcross(l, row);
			double len = lineAlong(l, gapAlong, row);
			boolean reversed = reverseAlternate && li % 2 == 1;
			// off="ctr" centres a line along the grid (Basic Block List); otherwise a line starts at its own end, and in
			// a revDir snake a short line hugs the end where the flow joins the next line: a reversed line's start, and a
			// forward line's end where a line follows (Basic Bending Process, its first node at custScaleX 150 % alone
			// on the first line, at the grid's right, 250.07..624.74; Word's round cr082-open, op12-02); a last forward
			// line keeps its own end (the survey's s82-2a3742a575-03)
			boolean last = li == lines.size() - 1;
			double alongAt = centreLines ? (gridAlong - len) / 2 : reversed || reverseAlternate && !last ? gridAlong - len : 0;
			for (int k = 0; k < l.size(); k++) {
				double[] c = l.get(reversed ? l.size() - 1 - k : k);
				LayoutNode cell = cells.get(i + (reversed ? l.size() - 1 - k : k));
				double cAlong = row ? c[0] : c[1], cAcross = row ? c[1] : c[0];
				double a = alongAt, b = acrossAt + (thick - cAcross) / 2;
				cell.box = row ? new Box(x0 + a, y0 + b, c[0], c[1]) : new Box(x0 + b, y0 + a, c[0], c[1]);
				// a composite cell whose filling child carries the edit keeps its base size, centred on
				// the slot, the child scaled about that centre to fill it and the cell's other parts
				// where they sit in it (Vertical Bending Process's connector points: s1-09 to -11)
				if (AlgLinear.custScale(cell, true) == 1 && AlgLinear.custScale(cell, false) == 1
						&& (cellScale(cell, true) != 1 || cellScale(cell, false) != 1)) {
					double bw = m.cellW * scale, bh = m.cellH * scale;
					Box slot = cell.box;
					cell.box = new Box(slot.x + (slot.w - bw) / 2, slot.y + (slot.h - bh) / 2, bw, bh);
				}
				for (LayoutNode d : cell.flatten()) {
					d.hierScale = scale;
				}
				alongAt += cAlong + gapAlong;
			}
			i += l.size();
			acrossAt += thick + gapAcross;
		}
		for (LayoutNode sp : spacers) {
			sp.box = new Box(box.x, box.y, 0, 0);
		}
	}

	// ---- a snake whose cells a rule shrinks (snake-rule-fit.ts)

	private static Rule sizeRule(LayoutNode node) {
		for (Rule r : node.rules) {
			if (("w".equals(r.type) || "h".equals(r.type)) && !"self".equals(r.rel) && Double.isFinite(r.val)
					&& r.val >= 0) {
				return r;
			}
		}
		return null;
	}

	/** Re-evaluate the node's constraints with the rule's targets held at value. */
	private static void evaluateAt(LayoutNode node, Box box, Rule rule, List<LayoutNode> targets, double value) {
		LayoutDriver.evaluateWithReference(node, box.w, box.h);
		for (LayoutNode t : targets) {
			t.values.put(rule.type, value);
		}
		for (Constraint c : node.constraints) {
			boolean setsTarget = c.type.equals(rule.type) && c.rel.equals(rule.rel)
					&& java.util.Objects.equals(c.forName, rule.forName);
			if (!setsTarget) {
				Constraints.apply(node, c);
			}
		}
		for (LayoutNode t : targets) {
			t.values.put(rule.type, value);
		}
	}

	/** How tall a growing cell's content stands at width w, its children placed by its constraints. */
	private static double contentHeight(LayoutNode cell, double w, double h) {
		if (!TextGrow.canGrow(cell, "h") || !"composite".equals(cell.algType())) {
			return h;
		}
		Map<String, Double> saved = new HashMap<>(cell.values);
		LayoutDriver.evaluateWithReference(cell, w, h);
		AlgComposite.childBoxes(cell, new Box(0, 0, w, h));
		double bottom = h;
		for (LayoutNode c : cell.children) {
			Box b = c.box;
			if (b != null && b.w > 0 && b.h > 0) {
				bottom = Math.max(bottom, b.y + b.h);
			}
		}
		cell.values.clear();
		cell.values.putAll(saved);
		return bottom;
	}

	private static Metrics measureRuled(LayoutNode node, Box box, List<LayoutNode> cells, List<LayoutNode> spacers,
			boolean row) {
		double cellW = Double.NEGATIVE_INFINITY, assignedH = Double.NEGATIVE_INFINITY;
		for (LayoutNode c : cells) {
			cellW = Math.max(cellW, value(c, "w", box.w));
			assignedH = Math.max(assignedH, value(c, "h", box.h));
		}
		double cellH = Double.NEGATIVE_INFINITY;
		for (LayoutNode c : cells) {
			cellH = Math.max(cellH, contentHeight(c, cellW, assignedH));
		}
		double along = Math.max(0, alongGap(node, spacers, row));
		double across = Math.max(0, value(node, "sp", 0));
		double lineLimit = row ? box.w : box.h;
		double cell = row ? cellW : cellH;
		int cols = (int) Math.max(1, Math.min(cells.size(), Math.floor((lineLimit + along + 1e-6) / (cell + along))));
		return new Metrics(cellW, cellH, along, across, cols);
	}

	private static boolean fits(Metrics fit, int n, Box box, boolean row) {
		int lines = (int) Math.ceil(n / (double) fit.cols);
		double lineLen = fit.cols * (row ? fit.cellW : fit.cellH) + (fit.cols - 1) * fit.along;
		double across = lines * (row ? fit.cellH : fit.cellW) + (lines - 1) * fit.across;
		return row ? lineLen <= box.w + 1e-6 && across <= box.h + 1e-6
				: lineLen <= box.h + 1e-6 && across <= box.w + 1e-6;
	}

	/**
	 * The cell size and line length a rule-shrunk snake settles on, or null where the node has no
	 * such rule or its cells don't grow. Measured by ooxml on the gallery's caches, EMU-exact: Meet
	 * the Team flat3 (3 cells from 100 mm: probes 75, 62.5, 68.75, 71.88, 73.44 mm, kept 73.44 mm),
	 * hier5 (4 cells, the fifth probe the first to fit) and hier8 (none fits: the rule's 50 mm).
	 */
	static Metrics fitByRule(LayoutNode node, Box box, List<LayoutNode> cells, List<LayoutNode> spacers,
			boolean row) {
		Rule rule = sizeRule(node);
		if (rule == null) {
			return null;
		}
		boolean grows = false;
		for (LayoutNode c : cells) {
			grows |= TextGrow.canGrow(c, "h");
		}
		if (!grows) {
			return null;
		}
		List<LayoutNode> targets = Constraints.related(node, rule.rel, rule.forName, rule.ptType);
		if (targets.isEmpty() || !cells.containsAll(targets)) {
			return null;
		}
		double start = Double.NEGATIVE_INFINITY;
		for (LayoutNode t : targets) {
			start = Math.max(start, value(t, rule.type, "w".equals(rule.type) ? box.w : box.h));
		}
		double floor = rule.val * Constraints.POINTS_PER_MM;
		evaluateAt(node, box, rule, targets, start);
		Metrics best = measureRuled(node, box, cells, spacers, row);
		if (fits(best, cells.size(), box, row) || !(start > floor)) {
			return best;
		}
		double lo = floor, hi = start;
		Double kept = null;
		for (int i = 0; i < PROBES; i++) {
			double mid = (lo + hi) / 2;
			evaluateAt(node, box, rule, targets, mid);
			if (fits(measureRuled(node, box, cells, spacers, row), cells.size(), box, row)) {
				kept = mid;
				lo = mid;
			} else {
				hi = mid;
			}
		}
		evaluateAt(node, box, rule, targets, kept != null ? kept : floor);
		return measureRuled(node, box, cells, spacers, row);
	}
}
