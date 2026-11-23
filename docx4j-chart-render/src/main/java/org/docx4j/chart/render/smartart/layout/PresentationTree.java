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
    src/core/diagram/engine/pres-tree.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.List;
import java.util.Map;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.AlgStatement;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Branch;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Choose;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.ConstraintsStatement;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.ForEach;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.LayoutNodeDef;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.PresOfStatement;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.RulesStatement;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.ShapeStatement;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Statement;
import org.docx4j.chart.render.smartart.layout.LayoutDefinition.VarsStatement;

/**
 * Expands a layout definition over the data model into the presentation tree: forEach rebinds the
 * point in context, choose runs the first branch whose if holds, and a node's own statements
 * (those inside a choose included) configure the instance.
 */
final class PresentationTree {

	/** A bound on the depth of nesting, against a hostile definition. */
	static final int MAX_DEPTH = 96;
	/** A bound on the nodes of one tree, against hostile data. */
	static final int MAX_NODES = 100_000;

	private final LayoutDefinition def;
	/** The diagram's own dir (rev), or null. */
	private final String direction;
	private int counter;
	private int depth;

	private PresentationTree(LayoutDefinition def, String direction) {
		this.def = def;
		this.direction = direction;
	}

	/** The tree of {@code def} over the data rooted at {@code doc}, or null. */
	static LayoutNode build(LayoutDefinition def, Point doc, String direction) {
		return new PresentationTree(def, direction).node(def.root, doc, null);
	}

	private String variable(LayoutNode node, String name) {
		if ("dir".equals(name) && direction != null) {
			return direction;
		}
		for (LayoutNode n = node; n != null; n = n.parent) {
			String v = n.vars.get(name);
			if (v != null && !v.isEmpty()) {
				return v;
			}
		}
		return null;
	}

	private ForEach resolve(ForEach f) {
		if (f.ref == null) {
			return f;
		}
		ForEach named = def.forEachByName.get(f.ref);
		return named == null ? f : named;
	}

	private void walk(List<Statement> statements, Point point, LayoutNode node) {
		for (Statement s : statements) {
			if (s instanceof LayoutNodeDef) {
				LayoutNode child = node((LayoutNodeDef) s, point, node);
				if (child != null) {
					node.children.add(child);
				}
			} else if (s instanceof ForEach) {
				ForEach f = resolve((ForEach) s);
				if (depth > MAX_DEPTH) {
					continue;
				}
				depth++;
				for (Point next : Axis.iterate(point, f.iterator)) {
					if (counter >= MAX_NODES) {
						break;
					}
					walk(f.body, next, node);
				}
				depth--;
			} else if (s instanceof Choose) {
				for (Branch b : ((Choose) s).branches) {
					if (b.condition == null || Axis.evaluate(b.condition, point, name -> variable(node, name))) {
						walk(b.body, point, node);
						break;
					}
				}
			} else if (s instanceof AlgStatement) {
				node.alg = ((AlgStatement) s).alg;
			} else if (s instanceof ShapeStatement) {
				node.shape = ((ShapeStatement) s).shape;
			} else if (s instanceof PresOfStatement) {
				LayoutDefinition.Iterator it = ((PresOfStatement) s).iterator;
				node.presOf = Axis.iterate(point, it);
				node.hasPresOf = !it.axis.isEmpty();
				String last = it.axis.isEmpty() ? "" : it.axis.get(it.axis.size() - 1);
				node.presOfAnchored = last.toLowerCase().contains("self");
			} else if (s instanceof ConstraintsStatement) {
				node.constraints.addAll(((ConstraintsStatement) s).constraints);
			} else if (s instanceof RulesStatement) {
				node.rules.addAll(((RulesStatement) s).rules);
			} else if (s instanceof VarsStatement) {
				node.vars.putAll(((VarsStatement) s).vars);
				node.varLst = ((VarsStatement) s).source;
				node.vars.putAll(recorded(point, node.name));
			}
		}
	}

	/** The variables Word recorded for this instance, which override the definition's defaults. */
	private static Map<String, String> recorded(Point point, String name) {
		Map<String, String> v = point.varsByName.get(name);
		return v == null ? java.util.Collections.emptyMap() : v;
	}

	private LayoutNode node(LayoutNodeDef def, Point point, LayoutNode parent) {
		if (depth > MAX_DEPTH || counter >= MAX_NODES) {
			return null;
		}
		LayoutNode node = new LayoutNode(def.name, def.styleLbl, def.moveWith, point, parent, counter++);
		node.vars.putAll(recorded(point, def.name));
		depth++;
		walk(def.body, point, node);
		depth--;
		return node;
	}
}
