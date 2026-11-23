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
package org.docx4j.chart.render.smartart.layout;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.docx4j.XmlUtils;
import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.dml.diagram.CTCxn;
import org.docx4j.dml.diagram.CTCxnList;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTDiagramDefinition;
import org.docx4j.dml.diagram.CTElemPropSet;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram.STCxnType;
import org.docx4j.dml.diagram.STPtType;
import org.docx4j.dml.diagram2008.CTDrawing;

/**
 * What Word saves beside a SmartArt diagram once it has laid it out, written for one docx4j made
 * (CR-082 phase 5, D10): its presentation model in its data model, and its drawing cache, so that a
 * reader that draws only the cache (LibreOffice, a viewer, an earlier docx4j) draws it too.
 *
 * <p>Into the data model, as Word's save of docx4j's own Hier2Level and Vertical Process Pair writes
 * them (phase 0's sa50 and sa51; findings, phase 5 §2):</p>
 * <ul>
 * <li>a {@code parTrans} and a {@code sibTrans} point for each parent connection that names none,
 * the connection naming them;</li>
 * <li>the layout definition's unnamed elements named, as Word names them ({@link #namedAsWord});</li>
 * <li>a presentation point for each layout node instance, in tree order: its {@code presName}, the
 * point it is placed for as {@code presAssocID}, its style label, index and count
 * ({@link StyleLabels}; a node with no label only {@code presStyleCnt="0"}), and its layout node's
 * {@code varLst}, as the definition states it, as {@code presLayoutVars};</li>
 * <li>a {@code presOf} connection from each point an instance presents to its presentation point,
 * {@code srcOrd} the presentation's place among that point's, {@code destOrd} the point's among the
 * instance's, where the instance has a geometry (the root presents the doc;
 * {@link StyleLabels#presented}); a {@code presParOf} connection from
 * each instance's presentation point to each of its children's, {@code srcOrd} the child's
 * place.</li>
 * </ul>
 * <p>The cache is {@link SmartArtDrawing}'s, each shape's modelId its presentation point's. The data
 * model's other points and connections are kept as they are, but that a parent connection with no
 * modelId is given one, and one whose transition ids name no transition point (an absent one reads
 * as "0") names the new ones. The ids written are GUIDs, unique in the data model, fixed by its doc
 * point and layout (the same data and layout give the same ids; two diagrams alike share them, as
 * modelIds are a data part's own). The transition points carry an empty {@code prSet}, where
 * Word's also carry an empty {@code spPr} and text. A data model whose content point has no parent
 * connection, or more than one, is declined.</p>
 */
public final class SmartArtCache {

	/** The cache written, or why not. */
	public static final class Written {
		/** The drawing cache; null where declined. */
		public final CTDrawing drawing;
		/**
		 * The layout definition as Word names it ({@link #namedAsWord}), which the presentation points'
		 * names are of: the layout part's content from now on; null where declined.
		 */
		public final CTDiagramDefinition layout;
		/** null where written, else why not. */
		public final String declined;

		Written(CTDrawing drawing, CTDiagramDefinition layout, String declined) {
			this.drawing = drawing;
			this.layout = layout;
			this.declined = declined;
		}

		Written(String declined) {
			this(null, null, declined);
		}
	}

	private SmartArtCache() {
	}

	/**
	 * Lays {@code data} out with {@code def} in a frame of {@code wPt} by {@code hPt} points, its text
	 * fitted with {@code measure}, and on success writes its presentation model into {@code data} and
	 * gives its drawing cache, painted with {@code styles}. {@code data} is changed only on success.
	 *
	 * @param replacePresentation whether presentation points the data model holds (made by docx4j's
	 *            own earlier SmartArt code) are replaced; else such a data model is declined, its
	 *            presentation points being Word's or another producer's
	 */
	public static Written write(CTDataModel data, CTDiagramDefinition def, double wPt, double hPt, SmartArtLayout.TextMeasure measure,
			SmartArtDrawing.Styles styles, boolean replacePresentation) {
		if (data == null || data.getPtLst() == null || def == null) {
			return new Written(data == null || data.getPtLst() == null ? "no data model" : "no layout definition");
		}
		CTPt doc = null;
		boolean presentation = false;
		for (CTPt pt : data.getPtLst().getPt()) {
			if (pt.getType() == STPtType.DOC && doc == null) {
				doc = pt;
			}
			presentation |= pt.getType() == STPtType.PRES;
		}
		if (doc == null || doc.getModelId() == null) {
			return new Written("its data model has no doc point");
		}
		if (presentation && !replacePresentation) {
			return new Written("its data model has presentation points already");
		}
		String parents = parents(data);
		if (parents != null) {
			return new Written(parents);
		}
		CTDataModel work = (CTDataModel) XmlUtils.deepCopy(data);
		if (work.getCxnLst() == null) {
			work.setCxnLst(new CTCxnList());
		}
		Ids ids = new Ids(doc.getModelId() + "|" + def.getUniqueId(), work);
		if (presentation) {
			work.getPtLst().getPt().removeIf(pt -> pt.getType() == STPtType.PRES);
			work.getCxnLst().getCxn().removeIf(c -> c.getType() == STCxnType.PRES_OF || c.getType() == STCxnType.PRES_PAR_OF);
		}
		addTransitions(work, ids);
		CTDiagramDefinition named = namedAsWord(def);
		SmartArtLayout.Result r = SmartArtLayout.layout(work, named, wPt, hPt, measure);
		if (r.declined != null) {
			return new Written("the engine declined it (" + r.declined + ")");
		}
		if (r.root == null || r.shapes.isEmpty()) {
			return new Written("the engine laid out no shapes");
		}
		Map<LayoutNode, String> presIds = addPresentation(work, r.root, def.getUniqueId(), ids);
		CTDrawing drawing = SmartArtDrawing.of(r, styles, presIds);
		data.setPtLst(work.getPtLst());
		data.setCxnLst(work.getCxnLst());
		return new Written(drawing, named, null);
	}

	/**
	 * A copy of the definition with its unnamed elements named as Word names them when it reads it
	 * (and writes them when it saves): each {@code layoutNode}, {@code choose}, {@code if},
	 * {@code else} and {@code forEach} with no name, in document order, {@code Name0}, {@code Name1},
	 * and so on, a named one taking no number; a {@code choose} with no {@code else} given an empty
	 * one, numbered after its {@code if}s. As Word's saves of sa50 and sa51 name their glox layouts.
	 */
	static CTDiagramDefinition namedAsWord(CTDiagramDefinition def) {
		// the copy keeps absent attributes absent (it copies fields); the "#1" round's empty attributes came from the
		// engine's reads through the generated list getters (LayoutDefinition reads them as written now)
		CTDiagramDefinition copy = (CTDiagramDefinition) XmlUtils.deepCopy(def);
		if (copy.getLayoutNode() != null) {
			name(copy.getLayoutNode(), new int[1]);
		}
		return copy;
	}

	private static void name(Object o, int[] n) {
		if (o instanceof org.docx4j.dml.diagram.CTLayoutNode) {
			org.docx4j.dml.diagram.CTLayoutNode l = (org.docx4j.dml.diagram.CTLayoutNode) o;
			if (l.getName() == null || l.getName().isEmpty()) {
				l.setName("Name" + n[0]++);
			}
			for (Object c : l.getAlgOrShapeOrPresOf()) {
				name(c, n);
			}
		} else if (o instanceof org.docx4j.dml.diagram.CTForEach) {
			org.docx4j.dml.diagram.CTForEach f = (org.docx4j.dml.diagram.CTForEach) o;
			if (f.getName() == null || f.getName().isEmpty()) {
				f.setName("Name" + n[0]++);
			}
			for (Object c : f.getAlgOrShapeOrPresOf()) {
				name(c, n);
			}
		} else if (o instanceof org.docx4j.dml.diagram.CTChoose) {
			org.docx4j.dml.diagram.CTChoose ch = (org.docx4j.dml.diagram.CTChoose) o;
			if (ch.getName() == null || ch.getName().isEmpty()) {
				ch.setName("Name" + n[0]++);
			}
			for (org.docx4j.dml.diagram.CTWhen w : ch.getIf()) {
				if (w.getName() == null || w.getName().isEmpty()) {
					w.setName("Name" + n[0]++);
				}
				for (Object c : w.getAlgOrShapeOrPresOf()) {
					name(c, n);
				}
			}
			if (ch.getElse() == null) {
				ch.setElse(new org.docx4j.dml.diagram.CTOtherwise());
			}
			org.docx4j.dml.diagram.CTOtherwise e = ch.getElse();
			if (e.getName() == null || e.getName().isEmpty()) {
				e.setName("Name" + n[0]++);
			}
			for (Object c : e.getAlgOrShapeOrPresOf()) {
				name(c, n);
			}
		}
	}

	/**
	 * Why the data model's tree isn't one to write a model for: a content point with no parent
	 * connection, or with more than one (the engine places the first under the doc, and takes the
	 * second's last, with transitions of its own); else null.
	 */
	private static String parents(CTDataModel data) {
		Map<String, Integer> count = new HashMap<>();
		if (data.getCxnLst() != null) {
			for (CTCxn c : data.getCxnLst().getCxn()) {
				if (c.getType() == null || c.getType() == STCxnType.PAR_OF) {
					count.merge(c.getDestId(), 1, Integer::sum);
				}
			}
		}
		for (CTPt pt : data.getPtLst().getPt()) {
			STPtType t = pt.getType() == null ? STPtType.NODE : pt.getType();
			if (t != STPtType.NODE && t != STPtType.ASST) {
				continue;
			}
			int n = count.getOrDefault(pt.getModelId(), 0);
			if (n != 1) {
				return "its point " + pt.getModelId() + " has " + (n == 0 ? "no parent connection" : n + " parent connections");
			}
		}
		return null;
	}

	/** A parTrans and a sibTrans point for each parent connection naming none, as Word adds them at save. */
	private static void addTransitions(CTDataModel work, Ids ids) {
		Map<String, STPtType> points = new HashMap<>();
		for (CTPt pt : work.getPtLst().getPt()) {
			points.put(pt.getModelId(), pt.getType() == null ? STPtType.NODE : pt.getType());
		}
		for (CTCxn c : work.getCxnLst().getCxn()) {
			if (c.getType() != null && c.getType() != STCxnType.PAR_OF) {
				continue;
			}
			if (c.getModelId() == null) {
				c.setModelId(ids.next());
			}
			// an absent id reads as "0", the schema's default (often the doc's own id): only a transition point counts
			if (points.get(c.getParTransId()) != STPtType.PAR_TRANS) {
				c.setParTransId(transition(work, c, STPtType.PAR_TRANS, ids));
			}
			if (points.get(c.getSibTransId()) != STPtType.SIB_TRANS) {
				c.setSibTransId(transition(work, c, STPtType.SIB_TRANS, ids));
			}
		}
	}

	private static String transition(CTDataModel work, CTCxn c, STPtType type, Ids ids) {
		CTPt pt = new CTPt();
		pt.setModelId(ids.next());
		pt.setType(type);
		pt.setCxnId(c.getModelId());
		pt.setPrSet(new CTElemPropSet());
		work.getPtLst().getPt().add(pt);
		return pt.getModelId();
	}

	/** The presentation points and their connections; each instance's presentation point's id. */
	private static Map<LayoutNode, String> addPresentation(CTDataModel work, LayoutNode root, String layoutId, Ids ids) {
		Map<LayoutNode, String> presIds = new IdentityHashMap<>();
		Map<LayoutNode, StyleLabels.Label> labels = StyleLabels.of(root);
		List<LayoutNode> nodes = root.flatten();
		for (LayoutNode n : nodes) {
			String id = ids.next();
			presIds.put(n, id);
			CTPt pt = new CTPt();
			pt.setModelId(id);
			pt.setType(STPtType.PRES);
			CTElemPropSet ps = new CTElemPropSet();
			ps.setPresAssocID(n.point.id);
			ps.setPresName(n.name);
			StyleLabels.Label l = labels.get(n);
			if (l != null && l.name != null) {
				ps.setPresStyleLbl(l.name);
				ps.setPresStyleIdx(l.idx);
			}
			ps.setPresStyleCnt(l == null || l.name == null ? 0 : l.cnt);
			if (n.varLst != null) {
				ps.setPresLayoutVars(XmlUtils.deepCopy(n.varLst));
			}
			pt.setPrSet(ps);
			work.getPtLst().getPt().add(pt);
		}
		Map<String, Integer> presentations = new HashMap<>();
		for (LayoutNode n : nodes) {
			List<Point> shown = StyleLabels.presented(n);
			for (int k = 0; k < shown.size(); k++) {
				Point p = shown.get(k);
				int so = presentations.merge(p.id, 1, Integer::sum) - 1;
				work.getCxnLst().getCxn().add(cxn(ids.next(), STCxnType.PRES_OF, p.id, presIds.get(n), so, k, layoutId));
			}
		}
		for (LayoutNode n : nodes) {
			for (int k = 0; k < n.children.size(); k++) {
				work.getCxnLst().getCxn().add(cxn(ids.next(), STCxnType.PRES_PAR_OF, presIds.get(n), presIds.get(n.children.get(k)), k, 0, layoutId));
			}
		}
		return presIds;
	}

	private static CTCxn cxn(String id, STCxnType type, String src, String dest, long srcOrd, long destOrd, String presId) {
		CTCxn c = new CTCxn();
		c.setModelId(id);
		c.setType(type);
		c.setSrcId(src);
		c.setDestId(dest);
		c.setSrcOrd(srcOrd);
		c.setDestOrd(destOrd);
		c.setPresId(presId);
		return c;
	}

	/** GUIDs as Word writes them, fixed by a seed and distinct from the data model's own ids. */
	private static final class Ids {
		private final String seed;
		private final Set<String> taken = new HashSet<>();
		private int n;

		Ids(String seed, CTDataModel data) {
			this.seed = seed;
			for (CTPt pt : data.getPtLst().getPt()) {
				taken.add(pt.getModelId());
			}
			if (data.getCxnLst() != null) {
				for (CTCxn c : data.getCxnLst().getCxn()) {
					taken.add(c.getModelId());
				}
			}
		}

		String next() {
			String id;
			do {
				id = "{" + UUID.nameUUIDFromBytes((seed + "|" + n++).getBytes(StandardCharsets.UTF_8)).toString().toUpperCase() + "}";
			} while (!taken.add(id));
			return id;
		}
	}
}
