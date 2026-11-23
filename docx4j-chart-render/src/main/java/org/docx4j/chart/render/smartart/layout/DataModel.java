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
    src/core/diagram/engine/data-points.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: built from docx4j's JAXB dgm:dataModel, its parOf
    connections and its presentation points' recorded variables.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.docx4j.dml.diagram.CTCxn;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram.STCxnType;
import org.docx4j.dml.diagram.STPtType;

/**
 * The semantic data model the layout engine walks: the doc point, every content point (node or
 * asst) and, under a parent, each child connection's parTrans, the child, then its sibTrans, in
 * srcOrd order. Presentation points are Word's cached output and are not walked; only the
 * variables Word recorded on them for a layout node instance are kept.
 */
final class DataModel {

	enum PointType {
		DOC, NODE, ASST, PAR_TRANS, SIB_TRANS
	}

	static final class Point {
		final String id;
		final PointType type;
		/** The data model's point, for a content point. */
		final CTPt source;
		Point parent;
		final List<Point> children = new ArrayList<>();
		/** Variables recorded on presentation points, by layout node name. */
		final Map<String, Map<String, String>> varsByName = new HashMap<>();
		/** The presentation point's properties (its hand edits), by layout node name. */
		final Map<String, org.docx4j.dml.diagram.CTElemPropSet> presByName = new HashMap<>();
		/** The presentation point itself (its modelId, its spPr: Word's cache of the shape), by layout node name. */
		final Map<String, CTPt> presPtByName = new HashMap<>();

		Point(String id, PointType type, CTPt source) {
			this.id = id;
			this.type = type;
			this.source = source;
		}

		boolean isContent() {
			return type == PointType.NODE || type == PointType.ASST;
		}

		@Override
		public String toString() {
			return type + ":" + id;
		}
	}

	final Point doc;
	final Map<String, Point> byId;

	private DataModel(Point doc, Map<String, Point> byId) {
		this.doc = doc;
		this.byId = byId;
	}

	static DataModel of(CTDataModel model) {
		List<CTPt> pts = model.getPtLst() == null ? new ArrayList<>() : model.getPtLst().getPt();
		List<CTCxn> cxns = model.getCxnLst() == null ? new ArrayList<>() : model.getCxnLst().getCxn();

		Map<String, CTPt> byModelId = new LinkedHashMap<>();
		for (CTPt pt : pts) {
			byModelId.put(pt.getModelId(), pt);
		}
		Point doc = null;
		Map<String, Point> byId = new HashMap<>();
		List<Point> content = new ArrayList<>();
		for (CTPt pt : pts) {
			STPtType t = pt.getType() == null ? STPtType.NODE : pt.getType();
			if (t == STPtType.DOC && doc == null) {
				doc = new Point(pt.getModelId(), PointType.DOC, pt);
				byId.put(doc.id, doc);
			} else if (t == STPtType.NODE || t == STPtType.ASST) {
				Point p = new Point(pt.getModelId(), t == STPtType.ASST ? PointType.ASST : PointType.NODE, pt);
				byId.put(p.id, p);
				content.add(p);
			}
		}
		if (doc == null) {
			doc = new Point("__doc__", PointType.DOC, null);
			byId.put(doc.id, doc);
		}

		// each content point's parOf connection (the last one wins, as a map would)
		Map<String, CTCxn> cxnByChild = new HashMap<>();
		for (CTCxn cxn : cxns) {
			if (cxn.getType() == STCxnType.PAR_OF && byId.containsKey(cxn.getDestId())
					&& byId.get(cxn.getDestId()).isContent()) {
				cxnByChild.put(cxn.getDestId(), cxn);
			}
		}

		// group children by parent, ordered by srcOrd then list order
		Map<Point, List<Point>> grouped = new LinkedHashMap<>();
		Map<Point, Long> order = new HashMap<>();
		Map<Point, Integer> index = new HashMap<>();
		for (int i = 0; i < content.size(); i++) {
			Point p = content.get(i);
			CTCxn cxn = cxnByChild.get(p.id);
			Point parent = cxn == null ? doc : byId.getOrDefault(cxn.getSrcId(), doc);
			if (parent == p) {
				parent = doc;
			}
			grouped.computeIfAbsent(parent, k -> new ArrayList<>()).add(p);
			order.put(p, cxn == null ? i : cxn.getSrcOrd()); // an absent srcOrd reads as 0 (JAXB)
			index.put(p, i);
		}
		for (Map.Entry<Point, List<Point>> e : grouped.entrySet()) {
			Point parent = e.getKey();
			List<Point> list = e.getValue();
			list.sort((a, b) -> {
				int c = Long.compare(order.get(a), order.get(b));
				return c != 0 ? c : Integer.compare(index.get(a), index.get(b));
			});
			for (Point p : list) {
				CTCxn cxn = cxnByChild.get(p.id);
				// an absent id reads as "0" (the schema's default), which may be the doc's or a node's own id:
				// a transition id counts only where it names a transition point
				String par = cxn != null && isTransition(byModelId.get(cxn.getParTransId()), STPtType.PAR_TRANS) ? cxn.getParTransId() : p.id + "#parTrans";
				String sib = cxn != null && isTransition(byModelId.get(cxn.getSibTransId()), STPtType.SIB_TRANS) ? cxn.getSibTransId() : p.id + "#sibTrans";
				Point parTrans = new Point(par, PointType.PAR_TRANS, byModelId.get(par));
				Point sibTrans = new Point(sib, PointType.SIB_TRANS, byModelId.get(sib));
				parTrans.parent = parent;
				sibTrans.parent = parent;
				p.parent = parent;
				parent.children.add(parTrans);
				parent.children.add(p);
				parent.children.add(sibTrans);
				byId.put(parTrans.id, parTrans);
				byId.put(sibTrans.id, sibTrans);
			}
		}

		// variables Word recorded on presentation points (a per-node hierBranch, say)
		Map<String, CTPt> presById = new LinkedHashMap<>();
		for (CTPt pt : pts) {
			if (pt.getType() == STPtType.PRES) {
				presById.put(pt.getModelId(), pt);
			}
		}
		for (CTCxn cxn : cxns) {
			if (cxn.getType() != STCxnType.PRES_OF) {
				continue;
			}
			Point data = byId.get(cxn.getSrcId());
			CTPt pres = presById.get(cxn.getDestId());
			recordVars(data, pres);
		}
		for (CTPt pres : presById.values()) {
			if (pres.getPrSet() != null && pres.getPrSet().getPresAssocID() != null) {
				recordVars(byId.get(pres.getPrSet().getPresAssocID()), pres);
			}
		}
		return new DataModel(doc, byId);
	}

	private static boolean isTransition(CTPt pt, STPtType type) {
		return pt != null && pt.getType() == type;
	}

	private static void recordVars(Point data, CTPt pres) {
		if (data == null || pres == null || pres.getPrSet() == null || pres.getPrSet().getPresName() == null) {
			return;
		}
		data.presByName.put(pres.getPrSet().getPresName(), pres.getPrSet());
		data.presPtByName.put(pres.getPrSet().getPresName(), pres);
		if (pres.getPrSet().getPresLayoutVars() == null) {
			return;
		}
		Map<String, String> vars = LayoutDefinition.variables(pres.getPrSet().getPresLayoutVars());
		if (!vars.isEmpty()) {
			data.varsByName.put(pres.getPrSet().getPresName(), vars);
		}
	}
}
