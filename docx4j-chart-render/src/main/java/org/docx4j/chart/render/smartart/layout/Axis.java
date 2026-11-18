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
    src/core/diagram/engine/axis.ts and conditions.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.DataModel.PointType;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Condition;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Iterator;

/**
 * Iterators (forEach, presOf, if: ECMA-376 Part 1, 21.4.2) over the data model, and if's
 * conditions (21.4.7.29 ST_FunctionType). A multi-valued iterator applies its steps in turn,
 * each from every point the previous one selected.
 */
final class Axis {

	private Axis() {
	}

	private static void descendants(Point point, List<Point> out) {
		for (Point child : point.children) {
			out.add(child);
			descendants(child, out);
		}
	}

	private static Point rootOf(Point point) {
		Point p = point;
		while (p.parent != null) {
			p = p.parent;
		}
		return p;
	}

	/** Points on one axis from {@code point}, in document order. */
	static List<Point> axisPoints(Point point, String axis) {
		List<Point> out = new ArrayList<>();
		switch (axis) {
		case "self":
			out.add(point);
			return out;
		case "ch":
			out.addAll(point.children);
			return out;
		case "des":
			descendants(point, out);
			return out;
		case "desOrSelf":
			out.add(point);
			descendants(point, out);
			return out;
		case "par":
			if (point.parent != null) {
				out.add(point.parent);
			}
			return out;
		case "ancst":
		case "ancstOrSelf":
			if ("ancstOrSelf".equals(axis)) {
				out.add(point);
			}
			for (Point p = point.parent; p != null; p = p.parent) {
				out.add(p);
			}
			return out;
		case "followSib":
		case "precedSib": {
			List<Point> siblings = point.parent == null ? new ArrayList<>() : point.parent.children;
			int i = siblings.indexOf(point);
			if (i < 0) {
				return out;
			}
			// both stay in document order: the layouts reach the nearest preceding sibling with st="-1"
			out.addAll("followSib".equals(axis) ? siblings.subList(i + 1, siblings.size()) : siblings.subList(0, i));
			return out;
		}
		case "follow":
		case "preced": {
			List<Point> all = new ArrayList<>();
			Point root = rootOf(point);
			all.add(root);
			descendants(root, all);
			int i = all.indexOf(point);
			out.addAll("follow".equals(axis) ? all.subList(i + 1, all.size()) : all.subList(0, i));
			return out;
		}
		case "root":
			out.add(rootOf(point));
			return out;
		case "none":
			return out;
		default:
			out.add(point);
			return out;
		}
	}

	/** ST_ElementType; node covers assistants as well. */
	static boolean matches(Point point, String ptType) {
		switch (ptType == null ? "all" : ptType) {
		case "all":
			return true;
		case "node":
			return point.type == PointType.NODE || point.type == PointType.ASST;
		case "norm":
		case "nonAsst":
			return point.type == PointType.NODE;
		case "nonNorm":
			return point.type != PointType.NODE;
		case "asst":
			return point.type == PointType.ASST;
		case "doc":
			return point.type == PointType.DOC;
		case "parTrans":
			return point.type == PointType.PAR_TRANS;
		case "sibTrans":
			return point.type == PointType.SIB_TRANS;
		default:
			return false;
		}
	}

	private static final Set<String> SIBLING_AXES = new HashSet<>(
			Arrays.asList("ch", "des", "desOrSelf", "followSib", "precedSib", "follow", "preced"));

	private static boolean isLastSiblingTransition(Point point) {
		if (point.type != PointType.SIB_TRANS || point.parent == null) {
			return false;
		}
		List<Point> siblings = point.parent.children;
		for (int i = siblings.size() - 1; i >= 0; i--) {
			if (siblings.get(i).type == PointType.SIB_TRANS) {
				return siblings.get(i) == point;
			}
		}
		return false;
	}

	/** st/cnt/step: 1-based start, a negative start counts from the end. */
	static List<Point> window(List<Point> points, int st, int cnt, int step) {
		List<Point> out = new ArrayList<>();
		if (points.isEmpty()) {
			return out;
		}
		int stride = step == 0 ? 1 : step;
		int i = st > 0 ? st - 1 : st < 0 ? points.size() + st : 0;
		while (i >= 0 && i < points.size()) {
			out.add(points.get(i));
			if (cnt > 0 && out.size() >= cnt) {
				break;
			}
			i += stride;
		}
		return out;
	}

	private static <T> T at(List<T> list, int i, T fallback) {
		return i < list.size() ? list.get(i) : fallback;
	}

	private static List<Point> step(Point point, Iterator it, int step) {
		String axis = at(it.axis, step, "none");
		String ptType = at(it.ptType, step, it.ptType.isEmpty() ? "all" : it.ptType.get(it.ptType.size() - 1));
		// hideLastTrans hides a sibling run's trailing transition; an axis that doesn't enumerate
		// siblings re-selects a point already chosen and must not drop it
		boolean hideLast = at(it.hideLastTrans, step, true) && SIBLING_AXES.contains(axis);
		List<Point> points = new ArrayList<>();
		for (Point p : axisPoints(point, axis)) {
			if (matches(p, ptType) && !(hideLast && isLastSiblingTransition(p))) {
				points.add(p);
			}
		}
		return window(points, at(it.st, step, 1), at(it.cnt, step, 0), at(it.step, step, 1));
	}

	/**
	 * Every point an iterator selects from {@code point}. One with no axis selects nothing (a bare
	 * presOf), except that a ptType alone filters the point itself.
	 */
	static List<Point> iterate(Point point, Iterator it) {
		if (it.axis.isEmpty()) {
			List<Point> out = new ArrayList<>();
			if (!it.ptType.isEmpty() && matches(point, it.ptType.get(0))) {
				out.add(point);
			}
			return out;
		}
		List<Point> current = new ArrayList<>();
		current.add(point);
		for (int s = 0; s < it.axis.size(); s++) {
			Set<Point> next = new LinkedHashSet<>();
			for (Point from : current) {
				next.addAll(step(from, it, s));
			}
			current = new ArrayList<>(next);
		}
		return current;
	}

	// ---- conditions

	private static final Map<String, String> VARIABLE_DEFAULTS = new HashMap<>();
	static {
		VARIABLE_DEFAULTS.put("dir", "norm");
		VARIABLE_DEFAULTS.put("hierBranch", "std");
		VARIABLE_DEFAULTS.put("chMax", "-1");
		VARIABLE_DEFAULTS.put("chPref", "-1");
		VARIABLE_DEFAULTS.put("bulletEnabled", "0");
		VARIABLE_DEFAULTS.put("orgChart", "0");
		VARIABLE_DEFAULTS.put("animLvl", "none");
		VARIABLE_DEFAULTS.put("animOne", "one");
		VARIABLE_DEFAULTS.put("resizeHandles", "rel");
	}

	static int depth(Point point) {
		int d = 0;
		for (Point p = point.parent; p != null; p = p.parent) {
			d++;
		}
		return d;
	}

	private static int maxDepth(Point point, Iterator it) {
		int last = it.axis.size() - 1;
		List<Point> origins = new ArrayList<>();
		if (it.axis.size() <= 1) {
			origins.add(point);
		} else {
			origins = iterate(point, it.prefix(it.axis.size() - 1));
		}
		int best = 0;
		for (Point origin : origins) {
			int base = depth(origin);
			String ptType = at(it.ptType, last, "all");
			List<Point> candidates = new ArrayList<>();
			for (Point p : axisPoints(origin, at(it.axis, last, "self"))) {
				if (matches(p, ptType)) {
					candidates.add(p);
				}
			}
			for (Point c : window(candidates, at(it.st, last, 1), at(it.cnt, last, 0), at(it.step, last, 1))) {
				best = Math.max(best, depth(c) - base);
			}
		}
		return best;
	}

	private static Object functionValue(Condition c, Point point, Function<String, String> lookup) {
		Iterator it = c.iterator;
		String ptType = it.ptType.isEmpty() ? "all" : it.ptType.get(it.ptType.size() - 1);
		switch (c.func) {
		case "cnt":
			return (double) iterate(point, it).size();
		case "pos":
		case "revPos":
		case "posEven":
		case "posOdd": {
			List<Point> selected = it.axis.isEmpty() ? Arrays.asList(point) : iterate(point, it);
			if (selected.isEmpty()) {
				return null;
			}
			Point target = selected.get(0);
			List<Point> siblings = new ArrayList<>();
			for (Point p : target.parent == null ? Arrays.asList(target) : target.parent.children) {
				if (matches(p, "all".equals(ptType) ? elementType(target) : ptType)) {
					siblings.add(p);
				}
			}
			int pos = siblings.indexOf(target) + 1;
			switch (c.func) {
			case "pos":
				return (double) pos;
			case "revPos":
				return (double) (siblings.size() - pos + 1);
			case "posEven":
				return pos % 2 == 0 ? 1.0 : 0.0;
			default:
				return pos % 2 == 1 ? 1.0 : 0.0;
			}
		}
		case "depth": {
			List<Point> selected = it.axis.isEmpty() ? Arrays.asList(point) : iterate(point, it);
			return selected.isEmpty() ? 0.0 : (double) depth(selected.get(0));
		}
		case "maxDepth":
			return (double) maxDepth(point, it);
		case "var": {
			String arg = c.arg == null ? "" : c.arg;
			String v = lookup.apply(arg);
			return v != null ? v : VARIABLE_DEFAULTS.get(arg);
		}
		default:
			return null;
		}
	}

	/** A point's type as its ST_ElementType name (so a node's siblings include assistants). */
	private static String elementType(Point p) {
		switch (p.type) {
		case ASST:
			return "asst";
		case DOC:
			return "doc";
		case PAR_TRANS:
			return "parTrans";
		case SIB_TRANS:
			return "sibTrans";
		default:
			return "node";
		}
	}

	private static Object normalise(Object v) {
		if ("true".equals(v)) {
			return "1";
		}
		if ("false".equals(v)) {
			return "0";
		}
		return v;
	}

	private static Double number(Object v) {
		if (v instanceof Double) {
			return (Double) v;
		}
		try {
			String s = String.valueOf(v).trim();
			return s.isEmpty() ? null : Double.valueOf(s);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static boolean compare(Object left, String op, String right) {
		Double l = number(left);
		Double r = right.isEmpty() ? null : number(right);
		int cmp;
		if (l != null && r != null) {
			cmp = Double.compare(l, r);
		} else {
			cmp = String.valueOf(left).compareTo(right);
		}
		switch (op) {
		case "equ":
			return cmp == 0;
		case "neq":
			return cmp != 0;
		case "gt":
			return cmp > 0;
		case "lt":
			return cmp < 0;
		case "gte":
			return cmp >= 0;
		case "lte":
			return cmp <= 0;
		default:
			return false;
		}
	}

	/** An if for {@code point}; a function that can't be evaluated is false. */
	static boolean evaluate(Condition c, Point point, Function<String, String> lookup) {
		Object value = functionValue(c, point, lookup);
		if (value == null) {
			return false;
		}
		String expected = "var".equals(c.func) ? String.valueOf(normalise(c.val)) : c.val;
		return compare(normalise(value), c.op, expected);
	}
}
