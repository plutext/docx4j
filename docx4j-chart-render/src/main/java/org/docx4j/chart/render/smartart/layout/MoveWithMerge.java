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
    src/core/diagram/engine/move-with-merge.ts at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer
    contributors, licensed under the Apache License, Version 2.0.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;

/**
 * dgm:layoutNode/@moveWith (ECMA-376 Part 1, 21.4.2.19) pairs a hidden text carrier with the
 * sibling shape whose geometry it tracks. Where the carrier presents everything the sibling does
 * (and perhaps more), Word draws one shape: the sibling's, with the carrier's text. Where it
 * presents different points (Detailed Process's demoted child), both are drawn.
 */
final class MoveWithMerge {

	/** Target layout node name to the extra points folded into it. */
	final Map<String, List<Point>> extraByTarget = new HashMap<>();
	/** Target layout node name to the carrier folded into it (the first): its box holds the text. */
	final Map<String, LayoutNode> carrierByTarget = new HashMap<>();
	/** Carriers folded into a target, not drawn themselves. */
	final Set<LayoutNode> suppressed = Collections.newSetFromMap(new IdentityHashMap<>());

	private MoveWithMerge() {
	}

	/** The content points a node presents text for, in presOf order. */
	static List<Point> sources(LayoutNode node) {
		List<Point> out = new ArrayList<>();
		for (Point p : node.presOf) {
			if (p.isContent() && !out.contains(p)) {
				out.add(p);
			}
		}
		return out;
	}

	/**
	 * A moveWith naming no sibling (Organization Chart's assistant names the manager's text): the
	 * tx sibling presenting exactly the carrier's points stands in.
	 */
	private static LayoutNode namesake(LayoutNode carrier, List<LayoutNode> siblings, List<Point> carrierIds) {
		for (LayoutNode s : siblings) {
			if (s == carrier || !"tx".equals(s.algType())) {
				continue;
			}
			List<Point> ids = sources(s);
			if (ids.size() == carrierIds.size() && carrierIds.containsAll(ids)) {
				return s;
			}
		}
		return null;
	}

	/** The merge of one sibling group (moveWith only pairs siblings). */
	static MoveWithMerge of(List<LayoutNode> siblings) {
		MoveWithMerge m = new MoveWithMerge();
		if (siblings.size() < 2) {
			return m;
		}
		Map<String, LayoutNode> byName = new LinkedHashMap<>();
		for (LayoutNode s : siblings) {
			byName.put(s.name, s);
		}
		for (LayoutNode sibling : siblings) {
			String targetName = sibling.moveWith;
			if (sibling.shape == null || !sibling.shape.hideGeom || targetName == null
					|| targetName.equals(sibling.name)) {
				continue;
			}
			List<Point> carrierIds = sources(sibling);
			LayoutNode target = byName.get(targetName);
			if (target == null) {
				target = namesake(sibling, siblings, carrierIds);
			}
			if (target == null) {
				continue;
			}
			List<Point> targetIds = sources(target);
			if (carrierIds.isEmpty() || !carrierIds.containsAll(targetIds)) {
				continue;
			}
			// the carrier covers the target's own points: drop it, folding in whatever it adds
			List<Point> extra = new ArrayList<>();
			for (Point p : carrierIds) {
				if (!targetIds.contains(p)) {
					extra.add(p);
				}
			}
			if (!extra.isEmpty()) {
				m.extraByTarget.computeIfAbsent(target.name, k -> new ArrayList<>()).addAll(extra);
			}
			m.suppressed.add(sibling);
			m.carrierByTarget.putIfAbsent(target.name, sibling);
		}
		return m;
	}
}
