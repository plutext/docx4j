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

import java.awt.Shape;
import java.awt.geom.FlatteningPathIterator;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * CR-080 phase 1's outline measure, shared by {@link ShapeGeometryTest} and {@link VmlGeometryWordTest}: Word's paths as
 * the oracles write them ({@code M x y}, {@code L}, {@code C}, {@code Z}), and the farthest a point of one drawing is
 * from the other's.
 */
final class OutlineMeasure {

	private OutlineMeasure() {}

	static Path2D.Double path(String s) {
		Path2D.Double p = new Path2D.Double();
		String[] t = s.trim().split(" ");
		for (int i = 0; i < t.length; ) {
			switch (t[i++]) {
				case "M": p.moveTo(d(t[i++]), d(t[i++])); break;
				case "L": p.lineTo(d(t[i++]), d(t[i++])); break;
				case "C": p.curveTo(d(t[i++]), d(t[i++]), d(t[i++]), d(t[i++]), d(t[i++]), d(t[i++])); break;
				case "Z": p.closePath(); break;
				default: throw new IllegalArgumentException(s);
			}
		}
		return p;
	}

	static double d(String s) {
		return Double.parseDouble(s);
	}

	/** The farthest a point of either drawing is from the other's, in points: fills as regions' edges, strokes as lines. */
	static double distance(List<? extends Shape> word, List<? extends Shape> ours, boolean fill) {
		List<double[]> a = segments(word, fill), b = segments(ours, fill);
		if (a.isEmpty() && b.isEmpty()) return 0;
		if (a.isEmpty() || b.isEmpty()) return Double.POSITIVE_INFINITY;
		return Math.max(directed(a, b), directed(b, a));
	}

	private static List<double[]> segments(List<? extends Shape> shapes, boolean closeEach) {
		List<double[]> segs = new ArrayList<double[]>();
		double[] c = new double[6];
		for (Shape s : shapes) {
			double sx = 0, sy = 0, px = 0, py = 0;
			boolean open = false;
			for (PathIterator it = new FlatteningPathIterator(s.getPathIterator(null), 0.002, 16); !it.isDone(); it.next()) {
				switch (it.currentSegment(c)) {
					case PathIterator.SEG_MOVETO:
						if (open && closeEach) segs.add(new double[] { px, py, sx, sy });
						sx = px = c[0];
						sy = py = c[1];
						segs.add(new double[] { px, py, px, py });
						open = true;
						break;
					case PathIterator.SEG_LINETO:
						segs.add(new double[] { px, py, c[0], c[1] });
						px = c[0];
						py = c[1];
						break;
					case PathIterator.SEG_CLOSE:
						segs.add(new double[] { px, py, sx, sy });
						px = sx;
						py = sy;
						open = false;
						break;
					default:
						break;
				}
			}
			if (open && closeEach) segs.add(new double[] { px, py, sx, sy });
		}
		return segs;
	}

	static List<Path2D.Double> withArea(List<Path2D.Double> paths) {
		List<Path2D.Double> kept = new ArrayList<Path2D.Double>();
		for (Path2D.Double p : paths) if (area(p) > 1e-6) kept.add(p);
		return kept;
	}

	/** The sum of the subpaths' areas, each taken as closed, in square points. */
	private static double area(Shape s) {
		double total = 0, sub = 0, sx = 0, sy = 0, px = 0, py = 0;
		double[] c = new double[6];
		for (PathIterator it = new FlatteningPathIterator(s.getPathIterator(null), 0.002, 16); !it.isDone(); it.next()) {
			int t = it.currentSegment(c);
			if (t == PathIterator.SEG_MOVETO) {
				total += Math.abs(sub + (px * sy - sx * py)) / 2;
				sub = 0;
				sx = px = c[0];
				sy = py = c[1];
			} else if (t == PathIterator.SEG_LINETO) {
				sub += px * c[1] - c[0] * py;
				px = c[0];
				py = c[1];
			}
		}
		return total + Math.abs(sub + (px * sy - sx * py)) / 2;
	}

	/** The farthest a point on {@code from} is from {@code to}, sampled every 0.2 pt. */
	private static double directed(List<double[]> from, List<double[]> to) {
		Grid near = new Grid(to);
		double worst = 0;
		for (double[] s : from) {
			double len = Math.hypot(s[2] - s[0], s[3] - s[1]);
			int n = Math.max(1, (int) Math.ceil(len / 0.2));
			for (int i = 0; i <= n; i++) {
				double x = s[0] + (s[2] - s[0]) * i / n, y = s[1] + (s[3] - s[1]) * i / n;
				worst = Math.max(worst, near.distance(x, y, to));
			}
		}
		return worst;
	}

	/**
	 * Segments in cells of {@link #CELL} pt, each cut into pieces no longer than a cell. Any segment within a cell of a
	 * point has a piece in the 3 by 3 cells around it, so a distance up to a cell is exact from those; past that, every
	 * segment is measured.
	 */
	private static final class Grid {
		static final double CELL = 0.5;
		final Map<Long, List<double[]>> cells = new java.util.HashMap<Long, List<double[]>>();

		Grid(List<double[]> segs) {
			for (double[] t : segs) {
				int pieces = Math.max(1, (int) Math.ceil(Math.hypot(t[2] - t[0], t[3] - t[1]) / CELL));
				for (int i = 0; i < pieces; i++) {
					double x0 = t[0] + (t[2] - t[0]) * i / pieces, y0 = t[1] + (t[3] - t[1]) * i / pieces;
					double x1 = t[0] + (t[2] - t[0]) * (i + 1) / pieces, y1 = t[1] + (t[3] - t[1]) * (i + 1) / pieces;
					double[] piece = { x0, y0, x1, y1 };
					for (int cx = cell(Math.min(x0, x1)); cx <= cell(Math.max(x0, x1)); cx++) {
						for (int cy = cell(Math.min(y0, y1)); cy <= cell(Math.max(y0, y1)); cy++) {
							cells.computeIfAbsent(key(cx, cy), k -> new ArrayList<double[]>()).add(piece);
						}
					}
				}
			}
		}

		static int cell(double v) {
			return (int) Math.floor(v / CELL);
		}

		static long key(int cx, int cy) {
			return ((long) cx << 32) ^ (cy & 0xffffffffL);
		}

		double distance(double x, double y, List<double[]> all) {
			double best = Double.POSITIVE_INFINITY;
			int cx = cell(x), cy = cell(y);
			for (int i = cx - 1; i <= cx + 1; i++) {
				for (int j = cy - 1; j <= cy + 1; j++) {
					List<double[]> in = cells.get(key(i, j));
					if (in != null) for (double[] t : in) best = Math.min(best, toSegment(x, y, t));
				}
			}
			if (best <= CELL) return best;
			for (double[] t : all) best = Math.min(best, toSegment(x, y, t));
			return best;
		}
	}

	private static double toSegment(double x, double y, double[] t) {
		double dx = t[2] - t[0], dy = t[3] - t[1], l2 = dx * dx + dy * dy;
		double u = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - t[0]) * dx + (y - t[1]) * dy) / l2));
		return Math.hypot(x - (t[0] + u * dx), y - (t[1] + u * dy));
	}
}
