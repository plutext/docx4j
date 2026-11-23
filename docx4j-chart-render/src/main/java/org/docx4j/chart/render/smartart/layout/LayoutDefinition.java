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
    src/core/diagram/engine/layout-def-types.ts and layout-def-parse.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext:
    read from docx4j's JAXB dgm:layoutDef (org.docx4j.dml.diagram) instead of XML text.

 */
package org.docx4j.chart.render.smartart.layout;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.dml.diagram.CTAdj;
import org.docx4j.dml.diagram.CTAlgorithm;
import org.docx4j.dml.diagram.CTBulletEnabled;
import org.docx4j.dml.diagram.CTChoose;
import org.docx4j.dml.diagram.CTConstraint;
import org.docx4j.dml.diagram.CTConstraints;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram.CTForEach;
import org.docx4j.dml.diagram.CTLayoutNode;
import org.docx4j.dml.diagram.CTLayoutVariablePropertySet;
import org.docx4j.dml.diagram.CTNumericRule;
import org.docx4j.dml.diagram.CTParameter;
import org.docx4j.dml.diagram.CTPresentationOf;
import org.docx4j.dml.diagram.CTRules;
import org.docx4j.dml.diagram.CTShape;
import org.docx4j.dml.diagram.CTWhen;
import org.docx4j.dml.diagram.STAxisType;
import org.docx4j.dml.diagram.STElementType;

/**
 * A layout definition (ECMA-376 Part 1, 21.4.2) as the layout engine executes it: every layout node,
 * forEach and choose branch with its statements in document order, attribute defaults applied.
 */
final class LayoutDefinition {

	final String uniqueId;
	final LayoutNodeDef root;
	/** Every named forEach, for {@code ref}. */
	final Map<String, ForEach> forEachByName;

	private LayoutDefinition(String uniqueId, LayoutNodeDef root, Map<String, ForEach> forEachByName) {
		this.uniqueId = uniqueId;
		this.root = root;
		this.forEachByName = forEachByName;
	}

	/** The iterator attributes shared by forEach, presOf and if. */
	static final class Iterator {
		final List<String> axis;
		final List<String> ptType;
		final List<Boolean> hideLastTrans;
		final List<Integer> st;
		final List<Integer> cnt;
		final List<Integer> step;

		Iterator(List<String> axis, List<String> ptType, List<Boolean> hideLastTrans, List<Integer> st,
				List<Integer> cnt, List<Integer> step) {
			this.axis = axis;
			this.ptType = ptType;
			this.hideLastTrans = hideLastTrans;
			this.st = st;
			this.cnt = cnt;
			this.step = step;
		}

		/** The first {@code n} steps. */
		Iterator prefix(int n) {
			return new Iterator(head(axis, n), head(ptType, n), head(hideLastTrans, n), head(st, n), head(cnt, n),
					head(step, n));
		}

		private static <T> List<T> head(List<T> list, int n) {
			return list.subList(0, Math.min(n, list.size()));
		}
	}

	static final class Algorithm {
		final String type;
		final Map<String, String> params;

		Algorithm(String type, Map<String, String> params) {
			this.type = type;
			this.params = params;
		}

		String param(String name) {
			return params.get(name);
		}
	}

	static final class Shape {
		/** null for none. */
		final String type;
		final double rot;
		final int zOrderOff;
		final boolean hideGeom;
		final boolean lkTxEntry;
		final boolean blipPhldr;
		final Map<Integer, Double> adj;

		Shape(String type, double rot, int zOrderOff, boolean hideGeom, boolean lkTxEntry, boolean blipPhldr,
				Map<Integer, Double> adj) {
			this.type = type;
			this.rot = rot;
			this.zOrderOff = zOrderOff;
			this.hideGeom = hideGeom;
			this.lkTxEntry = lkTxEntry;
			this.blipPhldr = blipPhldr;
			this.adj = adj;
		}
	}

	/** A constraint, ECMA defaults applied; lengths in millimetres as written. */
	static final class Constraint {
		final String type;
		final String rel;
		final String forName;
		final String ptType;
		final String refType;
		final String refFor;
		final String refForName;
		final String refPtType;
		/** none, equ, gte or lte. */
		final String op;
		final double val;
		/** Whether val was written: an op="equ" without one only links values. */
		final boolean hasVal;
		final double fact;

		Constraint(String type, String rel, String forName, String ptType, String refType, String refFor,
				String refForName, String refPtType, String op, double val, boolean hasVal, double fact) {
			this.type = type;
			this.rel = rel;
			this.forName = forName;
			this.ptType = ptType;
			this.refType = refType;
			this.refFor = refFor;
			this.refForName = refForName;
			this.refPtType = refPtType;
			this.op = op;
			this.val = val;
			this.hasVal = hasVal;
			this.fact = fact;
		}
	}

	/** A rule; NaN marks an absent value. */
	static final class Rule {
		final String type;
		final String rel;
		final String forName;
		final String ptType;
		final double val;
		final double fact;
		final double max;

		Rule(String type, String rel, String forName, String ptType, double val, double fact, double max) {
			this.type = type;
			this.rel = rel;
			this.forName = forName;
			this.ptType = ptType;
			this.val = val;
			this.fact = fact;
			this.max = max;
		}
	}

	static final class Condition {
		final Iterator iterator;
		final String func;
		final String arg;
		final String op;
		final String val;

		Condition(Iterator iterator, String func, String arg, String op, String val) {
			this.iterator = iterator;
			this.func = func;
			this.arg = arg;
			this.op = op;
			this.val = val;
		}
	}

	/** A statement inside a layout node, forEach or branch. */
	abstract static class Statement {
	}

	static final class LayoutNodeDef extends Statement {
		final String name;
		final String styleLbl;
		/** b or t. */
		final String chOrder;
		final String moveWith;
		final List<Statement> body = new ArrayList<>();

		LayoutNodeDef(String name, String styleLbl, String chOrder, String moveWith) {
			this.name = name;
			this.styleLbl = styleLbl;
			this.chOrder = chOrder;
			this.moveWith = moveWith;
		}
	}

	static final class ForEach extends Statement {
		final String name;
		final String ref;
		final Iterator iterator;
		final List<Statement> body = new ArrayList<>();

		ForEach(String name, String ref, Iterator iterator) {
			this.name = name;
			this.ref = ref;
			this.iterator = iterator;
		}
	}

	static final class Branch {
		/** null for the else branch. */
		final Condition condition;
		final List<Statement> body = new ArrayList<>();

		Branch(Condition condition) {
			this.condition = condition;
		}
	}

	static final class Choose extends Statement {
		final List<Branch> branches = new ArrayList<>();
	}

	static final class AlgStatement extends Statement {
		final Algorithm alg;

		AlgStatement(Algorithm alg) {
			this.alg = alg;
		}
	}

	static final class ShapeStatement extends Statement {
		final Shape shape;

		ShapeStatement(Shape shape) {
			this.shape = shape;
		}
	}

	static final class PresOfStatement extends Statement {
		final Iterator iterator;

		PresOfStatement(Iterator iterator) {
			this.iterator = iterator;
		}
	}

	static final class ConstraintsStatement extends Statement {
		final List<Constraint> constraints;

		ConstraintsStatement(List<Constraint> constraints) {
			this.constraints = constraints;
		}
	}

	static final class RulesStatement extends Statement {
		final List<Rule> rules;

		RulesStatement(List<Rule> rules) {
			this.rules = rules;
		}
	}

	static final class VarsStatement extends Statement {
		final Map<String, String> vars;
		/** The varLst as the definition states it: a presentation point's presLayoutVars (CR-082 phase 5). */
		final CTLayoutVariablePropertySet source;

		VarsStatement(Map<String, String> vars, CTLayoutVariablePropertySet source) {
			this.vars = vars;
			this.source = source;
		}
	}

	// ---- parsing from JAXB

	/** The definition, or null when it has no root layout node. */
	static LayoutDefinition of(CTDiagramDefinition def) {
		if (def == null || def.getLayoutNode() == null) {
			return null;
		}
		Map<String, ForEach> named = new HashMap<>();
		LayoutNodeDef root = layoutNode(def.getLayoutNode(), named);
		return new LayoutDefinition(def.getUniqueId(), root, named);
	}

	private static LayoutNodeDef layoutNode(CTLayoutNode node, Map<String, ForEach> named) {
		LayoutNodeDef out = new LayoutNodeDef(node.getName() == null ? "" : node.getName(),
				emptyToNull(node.getStyleLbl()),
				node.getChOrder() != null && "t".equals(node.getChOrder().value()) ? "t" : "b",
				emptyToNull(node.getMoveWith()));
		body(node.getAlgOrShapeOrPresOf(), out.body, named);
		return out;
	}

	private static void body(List<Object> items, List<Statement> out, Map<String, ForEach> named) {
		for (Object item : items) {
			Object o = item instanceof JAXBElement ? ((JAXBElement<?>) item).getValue() : item;
			Statement s = statement(o, named);
			if (s != null) {
				out.add(s);
			}
		}
	}

	private static Statement statement(Object o, Map<String, ForEach> named) {
		if (o instanceof CTLayoutNode) {
			return layoutNode((CTLayoutNode) o, named);
		}
		if (o instanceof CTForEach) {
			CTForEach f = (CTForEach) o;
			ForEach forEach = new ForEach(emptyToNull(f.getName()), emptyToNull(f.getRef()),
					iterator(f));
			body(f.getAlgOrShapeOrPresOf(), forEach.body, named);
			if (forEach.name != null) {
				named.put(forEach.name, forEach);
			}
			return forEach;
		}
		if (o instanceof CTChoose) {
			CTChoose c = (CTChoose) o;
			Choose choose = new Choose();
			for (CTWhen when : c.getIf()) {
				Branch b = new Branch(new Condition(
						iterator(when),
						when.getFunc() == null ? "cnt" : when.getFunc().value(), when.getArg(),
						when.getOp() == null ? "equ" : when.getOp().value(),
						when.getVal() == null ? "" : when.getVal()));
				body(when.getAlgOrShapeOrPresOf(), b.body, named);
				choose.branches.add(b);
			}
			if (c.getElse() != null) {
				Branch b = new Branch(null);
				body(c.getElse().getAlgOrShapeOrPresOf(), b.body, named);
				choose.branches.add(b);
			}
			return choose;
		}
		if (o instanceof CTAlgorithm) {
			CTAlgorithm a = (CTAlgorithm) o;
			Map<String, String> params = new LinkedHashMap<>();
			for (CTParameter p : a.getParam()) {
				if (p.getType() != null) {
					params.put(p.getType().value(), p.getVal() == null ? "" : p.getVal());
				}
			}
			return new AlgStatement(new Algorithm(a.getType() == null ? "sp" : a.getType().value(), params));
		}
		if (o instanceof CTShape) {
			CTShape s = (CTShape) o;
			Map<Integer, Double> adj = new HashMap<>();
			if (s.getAdjLst() != null) {
				for (CTAdj a : s.getAdjLst().getAdj()) {
					adj.put((int) a.getIdx(), a.getVal());
				}
			}
			String type = s.getType();
			return new ShapeStatement(new Shape(type == null || "none".equals(type) ? null : type, s.getRot(),
					s.getZOrderOff(), s.isHideGeom(), s.isLkTxEntry(), s.isBlipPhldr(), adj));
		}
		if (o instanceof CTPresentationOf) {
			CTPresentationOf p = (CTPresentationOf) o;
			return new PresOfStatement(
					iterator(p));
		}
		if (o instanceof CTConstraints) {
			List<Constraint> list = new ArrayList<>();
			for (CTConstraint c : ((CTConstraints) o).getConstr()) {
				list.add(constraint(c));
			}
			return new ConstraintsStatement(list);
		}
		if (o instanceof CTRules) {
			List<Rule> list = new ArrayList<>();
			for (CTNumericRule r : ((CTRules) o).getRule()) {
				list.add(new Rule(r.getType() == null ? "none" : r.getType().value(),
						r.getFor() == null ? "self" : r.getFor().value(), emptyToNull(r.getForName()),
						r.getPtType() == null ? "all" : r.getPtType().value(), r.getVal(), r.getFact(), r.getMax()));
			}
			return new RulesStatement(list);
		}
		if (o instanceof CTLayoutVariablePropertySet) {
			return new VarsStatement(variables((CTLayoutVariablePropertySet) o), (CTLayoutVariablePropertySet) o);
		}
		return null;
	}

	/** A variable list as name to value (an element without val reads as its schema default). */
	static Map<String, String> variables(CTLayoutVariablePropertySet v) {
		Map<String, String> vars = new HashMap<>();
		if (v == null) {
			return vars;
		}
		if (v.getOrgChart() != null) {
			vars.put("orgChart", v.getOrgChart().isVal() ? "1" : "0");
		}
		if (v.getChMax() != null) {
			vars.put("chMax", String.valueOf(v.getChMax().getVal()));
		}
		if (v.getChPref() != null) {
			vars.put("chPref", String.valueOf(v.getChPref().getVal()));
		}
		CTBulletEnabled bullet = v.getBulletEnabled();
		if (bullet != null) {
			vars.put("bulletEnabled", bullet.isVal() ? "1" : "0");
		}
		if (v.getDir() != null) {
			vars.put("dir", v.getDir().getVal() == null ? "norm" : v.getDir().getVal().value());
		}
		if (v.getHierBranch() != null) {
			vars.put("hierBranch", v.getHierBranch().getVal() == null ? "std" : v.getHierBranch().getVal().value());
		}
		if (v.getAnimOne() != null) {
			vars.put("animOne", v.getAnimOne().getVal() == null ? "one" : v.getAnimOne().getVal().value());
		}
		if (v.getAnimLvl() != null) {
			vars.put("animLvl", v.getAnimLvl().getVal() == null ? "none" : v.getAnimLvl().getVal().value());
		}
		if (v.getResizeHandles() != null) {
			vars.put("resizeHandles",
					v.getResizeHandles().getVal() == null ? "rel" : v.getResizeHandles().getVal().value());
		}
		return vars;
	}

	private static Constraint constraint(CTConstraint c) {
		String op = c.getOp() == null ? "none" : c.getOp().value();
		if (!"equ".equals(op) && !"gte".equals(op) && !"lte".equals(op)) {
			op = "none";
		}
		Double raw = rawVal(c);
		return new Constraint(c.getType() == null ? "none" : c.getType().value(), c.getFor().value(),
				emptyToNull(c.getForName()), c.getPtType().value(), c.getRefType().value(), c.getRefFor().value(),
				emptyToNull(c.getRefForName()), c.getRefPtType().value(), op, raw == null ? 0 : raw, raw != null,
				c.getFact());
	}

	private static final Field VAL = valField();

	private static Field valField() {
		try {
			Field f = CTConstraint.class.getDeclaredField("val");
			f.setAccessible(true);
			return f;
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	/** The val attribute as written, or null when absent (its getter can't tell absent from 0). */
	private static Double rawVal(CTConstraint c) {
		if (VAL != null) {
			try {
				return (Double) VAL.get(c);
			} catch (ReflectiveOperationException | RuntimeException e) {
				// fall through
			}
		}
		// only if reflection fails: an explicit val="0" then reads as absent
		return c.getVal() == 0 ? null : c.getVal();
	}

	/**
	 * The iterator attributes of a forEach, if or presOf, read as written: their generated getters make an empty list of
	 * an absent attribute, which JAXB then writes as {@code attr=""}, so that laying a diagram out would change its
	 * layout definition (Word, given such a definition, saves it as a copy of its own, its uniqueId with "#1": CR-082
	 * phase 5's round).
	 */
	@SuppressWarnings("unchecked")
	private static Iterator iterator(Object o) {
		return iterator((List<STAxisType>) raw(o, "axis"), (List<STElementType>) raw(o, "ptType"), (List<Boolean>) raw(o, "hideLastTrans"),
				(List<Integer>) raw(o, "st"), (List<Long>) raw(o, "cnt"), (List<Integer>) raw(o, "step"));
	}

	private static final Map<String, Field> LISTS = new java.util.concurrent.ConcurrentHashMap<>();

	/** A list attribute's field as it stands, an absent one an empty list (not stored); by its getter if reflection fails. */
	private static List<?> raw(Object o, String name) {
		try {
			Field f = LISTS.computeIfAbsent(o.getClass().getName() + "." + name, k -> {
				try {
					Field x = o.getClass().getDeclaredField(name);
					x.setAccessible(true);
					return x;
				} catch (ReflectiveOperationException | RuntimeException e) {
					throw new IllegalStateException(e);
				}
			});
			List<?> v = (List<?>) f.get(o);
			return v == null ? Collections.emptyList() : v;
		} catch (ReflectiveOperationException | RuntimeException e) {
			try {
				return (List<?>) o.getClass().getMethod("get" + Character.toUpperCase(name.charAt(0)) + name.substring(1)).invoke(o);
			} catch (ReflectiveOperationException e2) {
				return Collections.emptyList();
			}
		}
	}

	private static Iterator iterator(List<STAxisType> axis, List<STElementType> ptType, List<Boolean> hideLastTrans,
			List<Integer> st, List<Long> cnt, List<Integer> step) {
		List<String> axes = new ArrayList<>();
		for (STAxisType a : axis) {
			axes.add(a.value());
		}
		List<String> types = new ArrayList<>();
		for (STElementType t : ptType) {
			types.add(t.value());
		}
		List<Integer> counts = new ArrayList<>();
		for (Long n : cnt) {
			counts.add(n.intValue());
		}
		return new Iterator(Collections.unmodifiableList(axes), Collections.unmodifiableList(types),
				new ArrayList<>(hideLastTrans), new ArrayList<>(st), counts, new ArrayList<>(step));
	}

	private static String emptyToNull(String s) {
		return s == null || s.isEmpty() ? null : s;
	}
}
