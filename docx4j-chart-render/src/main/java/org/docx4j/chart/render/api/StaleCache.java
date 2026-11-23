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
package org.docx4j.chart.render.api;

import java.util.HashSet;
import java.util.Set;

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.diagram.CTDataModel;
import org.docx4j.dml.diagram.CTPt;
import org.docx4j.dml.diagram.STPtType;
import org.docx4j.dml.diagram2008.CTDrawing;
import org.docx4j.dml.diagram2008.CTGroupShape;
import org.docx4j.dml.diagram2008.CTShape;

/**
 * CR-082 D4's stale-cache check: a drawing cache is stale where a {@code node} or {@code asst} point's text in the
 * data model isn't a paragraph of the cache (each compared trimmed, run by run), or a shape's modelId is no point of
 * the data. Phase 0's rule (findings §2, §3): quiet
 * on all 229 gallery files PowerPoint saved, on the planted probes it flags sa40's changed text and sa42's shared
 * drawing part and nothing else; in the load survey it flags 6 documents, 9 diagrams. Word never draws the cache it is
 * given (it lays every diagram out again at open: sa40 drew the data's changed text).
 */
final class StaleCache {

	private StaleCache() {
	}

	/**
	 * Why the cache is stale, or null: the first data text it lacks; or, D4's model-id half, a shape whose modelId is no
	 * point of the data (quiet on the gallery's and the survey's 3,904 cached shapes and on phase 0's whole sample of
	 * 413 documents; it finds sa41, a data model with no node beside a cache of three shapes).
	 */
	static String check(CTDataModel data, CTDrawing drawing) {
		if (data == null || data.getPtLst() == null || drawing == null || drawing.getSpTree() == null) {
			return null;
		}
		Set<String> ids = new HashSet<>();
		for (CTPt pt : data.getPtLst().getPt()) {
			if (pt.getModelId() != null) {
				ids.add(pt.getModelId());
			}
		}
		Set<String> cached = new HashSet<>();
		String unknown = collect(drawing.getSpTree(), cached, ids);
		if (unknown != null) {
			return "its cache's shape " + unknown + " is no point of its data";
		}
		for (CTPt pt : data.getPtLst().getPt()) {
			STPtType type = pt.getType() == null ? STPtType.NODE : pt.getType();
			if ((type != STPtType.NODE && type != STPtType.ASST) || pt.getT() == null) {
				continue;
			}
			for (CTTextParagraph p : pt.getT().getP()) {
				String t = text(p);
				if (!t.isEmpty() && !cached.contains(t)) {
					return "its data's text \"" + (t.length() > 40 ? t.substring(0, 40) + "..." : t) + "\" isn't in its cache";
				}
			}
		}
		return null;
	}

	/** The cache's paragraph texts into {@code out}; the first shape whose modelId isn't among {@code ids}, or null. */
	private static String collect(CTGroupShape g, Set<String> out, Set<String> ids) {
		String unknown = null;
		for (Object o : g.getSpOrGrpSp()) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof CTGroupShape) {
				String u = collect((CTGroupShape) v, out, ids);
				unknown = unknown != null ? unknown : u;
			} else if (v instanceof CTShape) {
				String id = ((CTShape) v).getModelId();
				if (unknown == null && id != null && !ids.contains(id)) {
					unknown = id;
				}
				CTTextBody tb = ((CTShape) v).getTxBody();
				if (tb != null) {
					for (CTTextParagraph p : tb.getP()) {
						String t = text(p);
						if (!t.isEmpty()) {
							out.add(t);
						}
					}
				}
			}
		}
		return unknown;
	}

	/**
	 * Whether the cache holds no shape at all: an empty shape tree, beside a full data model in the load survey (13 of
	 * the 524 diagram references in phase 0's sample of 413 documents, counted over every host part).
	 */
	static boolean holdsNoShape(CTDrawing drawing) {
		return drawing.getSpTree() == null || !anyShape(drawing.getSpTree());
	}

	private static boolean anyShape(CTGroupShape g) {
		for (Object o : g.getSpOrGrpSp()) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof CTShape || (v instanceof CTGroupShape && anyShape((CTGroupShape) v))) {
				return true;
			}
		}
		return false;
	}

	/** Whether the data model has a node or assistant point. */
	static boolean hasNodes(CTDataModel data) {
		if (data == null || data.getPtLst() == null) {
			return false;
		}
		for (CTPt pt : data.getPtLst().getPt()) {
			STPtType type = pt.getType() == null ? STPtType.NODE : pt.getType();
			if (type == STPtType.NODE || type == STPtType.ASST) {
				return true;
			}
		}
		return false;
	}

	private static String text(CTTextParagraph p) {
		StringBuilder sb = new StringBuilder();
		for (Object r : p.getEGTextRun()) {
			Object v = XmlUtils.unwrap(r);
			if (v instanceof CTRegularTextRun && ((CTRegularTextRun) v).getT() != null) {
				sb.append(((CTRegularTextRun) v).getT());
			}
		}
		return sb.toString().trim();
	}
}
