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
    src/core/diagram/engine/engine.ts, render-filter.ts and shape-transform.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0. Changed by Plutext: the
    result is the list of shapes the diagram draws, in points, not ooxml's rendered nodes;
    engine-to-result.ts's moveWith merge (move-with-merge.ts) isn't ported yet, so a hidden
    text carrier Word doesn't cache is listed as a shape.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;

/**
 * Lays a SmartArt diagram out from its own layout definition and data, as Word would cache it in a
 * drawing part (CR-082 phase 4). The spike: geometry only, no text fit.
 */
public final class SmartArtLayout {

	/** A shape the diagram draws, in points from the frame's top left. */
	public static final class Shape {
		public final String layoutNode;
		/** The preset geometry. */
		public final String preset;
		public final double x;
		public final double y;
		public final double w;
		public final double h;
		/** Degrees clockwise. */
		public final double rot;
		/** The presented text, paragraphs joined by newlines. */
		public final String text;
		final int order;

		Shape(String layoutNode, String preset, double x, double y, double w, double h, double rot, String text,
				int order) {
			this.layoutNode = layoutNode;
			this.preset = preset;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.rot = rot;
			this.text = text;
			this.order = order;
		}

		@Override
		public String toString() {
			return String.format("%s %s [%.4f %.4f %.4f %.4f] rot=%.1f '%s'", layoutNode, preset, x, y, w, h, rot,
					text.replace('\n', '|'));
		}
	}

	/** The result: the shapes, or the reason the engine declined. */
	public static final class Result {
		public final List<Shape> shapes;
		/** null when laid out, else why not. */
		public final String declined;

		Result(List<Shape> shapes, String declined) {
			this.shapes = shapes;
			this.declined = declined;
		}
	}

	private SmartArtLayout() {
	}

	/** Lay out {@code data} with {@code layout} in a frame of {@code w} x {@code h} points. */
	public static Result layout(CTDataModel data, CTDiagramDefinition layout, double w, double h) {
		LayoutDefinition def = LayoutDefinition.of(layout);
		if (def == null) {
			return new Result(Collections.emptyList(), "no layout node");
		}
		DataModel model = DataModel.of(data);
		String dir = null;
		if (model.doc.source != null && model.doc.source.getPrSet() != null) {
			String d = LayoutDefinition.variables(model.doc.source.getPrSet().getPresLayoutVars()).get("dir");
			dir = "rev".equals(d) ? "rev" : null;
		}
		LayoutNode root = PresentationTree.build(def, model.doc, dir);
		if (root == null) {
			return new Result(Collections.emptyList(), "empty tree");
		}
		for (LayoutNode n : root.flatten()) {
			if (!LayoutDriver.SUPPORTED.contains(n.algType())) {
				return new Result(Collections.emptyList(), "algorithm " + n.algType());
			}
		}
		LayoutDriver.layoutTree(root, w, h);
		List<Shape> shapes = new ArrayList<>();
		for (LayoutNode n : root.flatten()) {
			Shape s = shape(n);
			if (s != null) {
				shapes.add(s);
			}
		}
		return new Result(shapes, null);
	}

	private static Shape shape(LayoutNode n) {
		if (n.shape == null || n.shape.type == null || n.box == null) {
			return null;
		}
		// a connector between hand-moved nodes that meet is cached with no length
		boolean conn = "conn".equals(n.algType());
		if (!(n.box.h > 0) || !(n.box.w > 0 || (conn && n.box.w == 0))) {
			return null;
		}
		String text = text(n);
		String preset;
		if ("conn".equals(n.algType())) {
			preset = AlgConnector.preset(n);
			if (preset == null) {
				return null;
			}
		} else {
			if (n.shape.hideGeom && text.trim().isEmpty()) {
				return null;
			}
			preset = n.shape.type;
		}
		double rotation = (((n.shape.rot + n.rotation) % 360) + 360) % 360;
		Box box = n.box;
		long quarter = Math.round(n.shape.rot / 90);
		if (Math.abs(quarter) % 2 == 1 && Math.abs(n.shape.rot - quarter * 90) < 1e-6) {
			double cx = box.x + box.w / 2;
			double cy = box.y + box.h / 2;
			return new Shape(n.name, preset, cx - box.h / 2, cy - box.w / 2, box.h, box.w, rotation, text, n.order);
		}
		return new Shape(n.name, preset, box.x, box.y, box.w, box.h, rotation, text, n.order);
	}

	/** The text a node presents: each presented content point's paragraphs. */
	static String text(LayoutNode n) {
		StringBuilder sb = new StringBuilder();
		for (Point p : n.presOf) {
			if (p.source == null || p.source.getT() == null) {
				continue;
			}
			String t = text(p.source.getT());
			if (!t.isEmpty()) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(t);
			}
		}
		return sb.toString();
	}

	private static String text(CTTextBody body) {
		StringBuilder sb = new StringBuilder();
		for (CTTextParagraph p : body.getP()) {
			StringBuilder para = new StringBuilder();
			for (Object o : p.getEGTextRun()) {
				Object v = o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
				if (v instanceof CTRegularTextRun && ((CTRegularTextRun) v).getT() != null) {
					para.append(((CTRegularTextRun) v).getT());
				}
			}
			if (para.length() > 0) {
				if (sb.length() > 0) {
					sb.append('\n');
				}
				sb.append(para);
			}
		}
		return sb.toString();
	}
}
