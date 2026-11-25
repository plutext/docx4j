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

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.docx4j.chart.render.smartart.layout.LayoutDefinition.Rule;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Box;
import org.docx4j.chart.render.smartart.layout.SmartArtLayout.Shape;
import org.docx4j.chart.render.smartart.layout.SmartArtLayout.TextMeasure;

/**
 * A rule list that grows a node between two font rules (ECMA-376 Part 1, 21.4.2.20: the rules are
 * tried in order). Basic Process's node states primFontSz 18, h fact 1.5, primFontSz 5, h INF;
 * Vertical Process's primFontSz 18, w fact 4, primFontSz 5. Where the text doesn't fit at 18 pt,
 * Word makes the node larger across the run before it shrinks the text below 18 (phase 5 findings
 * sections 12 to 16, Word's rounds cr082-scaleaxes, -grow, -scale, -handedits, -lin and -rulewalk 1
 * to 4).
 *
 * <p>The size rule's range is 32 steps from the node's size constraint's value to the rule's fact
 * times the constraint's reference: Basic Process's h = 0.6 w to 1.5 w, each step 0.9 w / 32 (3/64
 * of the ungrown height); Vertical Process's w = 1.8 h to 4 h, each 2.2 h / 32. One k for the nodes
 * of one name, the drawn size base x (1 + k step) x the hand scale across, the lin's fit unchanged.
 * Where no node is hand-scaled across the run, Word takes the largest size up to the first rule's
 * that some step holds, every node held to the run's box, at the fewest steps; a step past the box
 * is held to it (it fills the box). The text is then fitted in the grown box, 18 pt at most.</p>
 *
 * <p>Rows hand-scaled across (findings sections 14 to 16, rounds cr082-rulewalk2 to -4): where a
 * scaled node holds the text, or every node is scaled alike, the size is the largest up to the first
 * rule's whose text, at the drawn width, fits the node's height in the fill (its hand scale times the
 * box over the first node's) and which some step holds in the unscaled geometry (the text at the width
 * before the hand scale along, the height the constraint's; in a node scaled wider, at most the first
 * rule's size over its hand scale along, fitted); the step is that size's fewest. Where that size is
 * the first rule's, the drawn box at that step is read in the unscaled coordinates (in a node scaled
 * along below 1, the text at the unscaled width in the drawn height over custScaleX; else the drawn box
 * as it is) and the walk is redone for the size it holds there (so a taller box can take fewer steps),
 * unless that size is the first rule's (the drawn box holds the text at 18 x custScaleX; custScaleY at
 * least custScaleX fits the same rows; section 17). The text is then fitted in the drawn box. Two
 * one-step clauses, measured on both sides: the first rule's size
 * at one drawn step where the walk reached it ungrown (two are never taken), and one step that gains
 * nothing where the walk's size is above the drawn box's ungrown fit. Where the first node is scaled
 * and its text is short, the row grows for the first rule's size in the unscaled geometry, unbounded
 * by the box: drawn as it is where the first node's height stays within the box (the others then
 * stand past it), else every node is filled to its hand scale times the box; where a node reaches or
 * passes the box, the lin's fit then steps down 1023/1024 (measured, its cause open). Where another
 * node is scaled, its text short, the plain search.</p>
 *
 * <p>Rows every node scaled wider and shorter (custScaleX above 1, custScaleY below 1; sections 16 to
 * 18, rounds cr082-rulewalk4 to -6: 400 to 800 pt frames, custScaleY 0.7 to 0.95): the walk is for the
 * first rule's size over the hand scale along, in the walk's box (the unscaled width, the unscaled
 * height U_k); where it reaches that size ungrown, one step is taken where the drawn box at one step
 * holds a size more than ungrown, or where the ungrown drawn box holds more than the walk's box (and
 * none where the first rule's size is reached ungrown). At the row's step, where the drawn box
 * (custScaleY applied) holds more than the walk's box, the row is drawn at the unscaled height at that
 * step, custScaleY not applied, its text a point below the drawn box's fit (ten rows, four frames,
 * every one of the 30 measured rows of the kind agrees); else at the drawn box, its text the drawn
 * box's fit. Where the drawn box holds less than the walk's size, the walk is redone for what it holds,
 * as the collapse.</p>
 *
 * <p>The text of a hand-scaled row (section 19, round cr082-rulewalk7 with rounds -rulewalk3 to -6 and
 * the older sets; 188 of 189 rows with a node scaled along the run, custScaleX 1.05 to 1.5, the 30 rows
 * every node scaled wider and shorter among them): where the drawn box at the row's step holds more than
 * the box before the hand scales (the unscaled width, the unscaled height grown by the step, both held
 * to the run's box as the row is drawn), the text is a point below the drawn box's fit, 19 where that
 * would be 18 (18 is never written: 17 where the box holds 18, 19 where 19 or 20, 20 where 21, ..., 36
 * where 37); where the box before the hand scales holds the drawn fit too (three short lines bound by
 * the height; a node scaled narrower; no hand scale), the drawn fit. The comparison is the row's, not the
 * binding node's (rw12-wide-19: an unscaled node's 18 written 17 beside a node scaled wider). A grown row
 * alike, at its step (rw9-wide-15, rw12-wide-18 and -19). The rows drawn at the unscaled height above
 * are the same rule where the drawn box holds 16 to 18. Where the walk's box holds the first rule's size
 * ungrown and the drawn box more, the row is drawn as it is (rw21-wide-06: 20 over 18, custScaleY
 * applied, the text 19); the unscaled height ungrown is where the drawn box holds 18 exactly.</p>
 *
 * <p>Not converged (sections 15 to 19): the redo's mechanism beyond the unscaled coordinates, and its
 * knife edge (rw18-edge, rw22-edge: Word keeps the step where the text at 18 x custScaleX fits the drawn
 * box with 0.25 to 0.3 pt less room than our measure has it, 0.3 % of the text's height; left as
 * measured here; a label a character longer, rw22-edge-02, wraps to five lines at 18 at the unscaled
 * width in our measure and evidently four in Word's: a wrap difference, not the rule); the fill's
 * reference node where every node is scaled differently (one diagram); of the fonts, Word's text 0.3 %
 * wider than ours at a knife edge (rw20-font-06 and -10: 24 and 25 by a hair), custScaleX 2 and 3 and
 * rows scaled taller at custScaleY 1.1 to 1.5 (two below the fit: he3-process2-scale, sc2-process2-y),
 * and short labels at the size ceiling (56 to 65; gr2-every-y, gr4-x). The one step a row scaled wider
 * takes where the ungrown drawn box holds more than the walk's box gains nothing (rw2-scaley-19,
 * rw15-band-08): its mechanism is not read, nor why the scale across is dropped where the drawn box holds
 * more than the walk's box, nor why 18 is skipped. Unmeasured: custom-sized text (left as fitted); a row
 * whose text doesn't fit even at the last rule's size ungrown; a row scaled wider whose drawn box at the
 * step holds more than the first rule's size (the text is capped a point below the first rule's), or
 * whose walk's box and drawn box hold the first rule's size exactly ungrown.</p>
 */
final class RuleWalk {

	private RuleWalk() {
	}

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RuleWalk.class);

	/**
	 * The size rule's range is 32 steps from the constraint's value to the rule's fact times the
	 * constraint's reference (Basic Process: 0.6 w to 1.5 w; Vertical Process: 1.8 h to 4 h): no
	 * step past the 32nd (round cr082-rulewalk: k 31 taken, 34 and 39 never).
	 */
	private static final int MAX_STEPS = 32;

	/** A node's walk: the first font rule's size and a step (of the ungrown size across the lin). */
	static final class Walk {
		final int firstFloor;
		final double step;
		final boolean horizontal;

		Walk(int firstFloor, double step, boolean horizontal) {
			this.firstFloor = firstFloor;
			this.step = step;
			this.horizontal = horizontal;
		}
	}

	/**
	 * The walk {@code node}'s own rules state (a finite size fact across its lin between two font
	 * rules) and its size constraint across, or null.
	 */
	static Walk of(LayoutNode node) {
		LayoutNode lin = node.parent;
		if (!"tx".equals(node.algType()) || lin == null || !"lin".equals(lin.algType())) {
			return null;
		}
		boolean horizontal = horizontal(lin);
		String across = horizontal ? "h" : "w";
		String along = horizontal ? "w" : "h";
		Double first = null;
		Double fact = null;
		for (Rule r : node.rules) {
			if (!"self".equals(r.rel) || r.forName != null) {
				continue;
			}
			if ("primFontSz".equals(r.type) && Double.isFinite(r.val)) {
				if (first == null) {
					first = r.val;
				} else if (fact != null && r.val < first) {
					// the constraint the rule relaxes: across = constraintFact x along; the rule lets
					// it reach fact x along, in 32 steps
					Double c = sizeFact(node, across, along);
					return c != null && fact > c ? new Walk((int) Math.ceil(first - 1e-9), (fact / c - 1) / 32, horizontal) : null;
				}
			} else if (across.equals(r.type) && first != null && fact == null && Double.isNaN(r.val)
					&& Double.isFinite(r.fact) && r.fact > 1) {
				fact = r.fact;
			}
		}
		return null;
	}

	/**
	 * The fact of the constraint sizing {@code node} across the lin from its own size along it: its
	 * own ({@code h refType=w}, Basic Process; {@code w refType=h}, Vertical Process) or its parent's
	 * for it ({@code for=ch}, by name or point type, the reference the node itself); the own one
	 * first. A bound ({@code op} lte or gte) is not the size. Null without one.
	 */
	private static Double sizeFact(LayoutNode node, String across, String along) {
		for (LayoutDefinition.Constraint c : node.constraints) {
			if (sizes(c, across, along) && "self".equals(c.rel) && c.forName == null && "self".equals(c.refFor)) {
				return c.fact;
			}
		}
		for (LayoutDefinition.Constraint c : node.parent.constraints) {
			if (sizes(c, across, along) && "ch".equals(c.rel) && "ch".equals(c.refFor)
					&& (c.forName != null ? node.name.equals(c.forName) : !"all".equals(c.ptType) && Axis.matches(node.point, c.ptType))
					&& (c.refForName != null ? node.name.equals(c.refForName) : Axis.matches(node.point, c.refPtType))) {
				return c.fact;
			}
		}
		return null;
	}

	private static boolean sizes(LayoutDefinition.Constraint c, String across, String along) {
		return across.equals(c.type) && along.equals(c.refType) && ("none".equals(c.op) || "equ".equals(c.op))
				&& Double.isFinite(c.fact) && c.fact > 0;
	}

	private static boolean horizontal(LayoutNode lin) {
		String dir = lin.alg.param("linDir");
		return dir == null || "fromL".equals(dir) || "fromR".equals(dir);
	}

	private static final class Member {
		final Shape shape;
		final LayoutNode node;
		final NodeText text;
		/** The drawn size across the run before growth: base x the hand scale across. */
		final double drawn;
		/** The hand scale across the lin (custScaleY under a horizontal lin). */
		final double scaleY;
		/** The hand scale along the lin (custScaleX under a horizontal lin). */
		final double scaleX;
		/** The size across before growth and before the hand scale across: the constraint's value. */
		final double base;

		Member(Shape shape, NodeText text, double drawn, double scaleY, double scaleX) {
			this.shape = shape;
			this.node = shape.textNode;
			this.text = text;
			this.drawn = drawn;
			this.scaleY = scaleY;
			this.scaleX = scaleX;
			this.base = scaleY > 0 ? drawn / scaleY : drawn;
		}
	}

	/**
	 * Grow the nodes whose walk passes its first font rule; true where a node grew (the tree is then
	 * to be laid out and its text fitted again).
	 */
	static boolean grow(List<Shape> shapes, TextMeasure measure) {
		Map<LayoutNode, Integer> sizes = new IdentityHashMap<>();
		for (Shape s : shapes) {
			if (s.textNode != null && s.fontPt != null) {
				sizes.put(s.textNode, s.fontPt);
			}
		}
		Function<LayoutNode, Integer> refSize = sizes::get;
		// a row: the nodes of one name under one lin
		Map<LayoutNode, Map<String, List<Shape>>> rows = new LinkedHashMap<>();
		for (Shape s : shapes) {
			if (s.textNode != null && s.textNode == s.node && of(s.textNode) != null) {
				rows.computeIfAbsent(s.textNode.parent, x -> new LinkedHashMap<>())
						.computeIfAbsent(s.textNode.name, x -> new ArrayList<>()).add(s);
			}
		}
		boolean grew = false;
		for (Map<String, List<Shape>> byName : rows.values()) {
			for (List<Shape> row : byName.values()) {
				grew |= growRow(row, measure, refSize);
			}
		}
		return grew;
	}

	private static boolean growRow(List<Shape> row, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		LayoutNode first = row.get(0).textNode;
		Walk walk = of(first);
		LayoutNode lin = first.parent;
		Box frame = lin.slot != null ? lin.slot : lin.box;
		if (walk == null || frame == null) {
			return false;
		}
		// the run's box across the flow, as AlgLinear.arrange holds a node to it (a nested run's slot)
		double across = walk.horizontal ? frame.h : frame.w;
		int f0 = Integer.MAX_VALUE;
		List<Member> members = new ArrayList<>();
		for (Shape s : row) {
			if (s.customText || s.textNode.linCross == null || s.textNode.box == null) {
				return false;
			}
			NodeText text = s.fontPt == null ? null : NodeText.of(s.paramsNode, s.points, s.textNode);
			if (text == null || text.isEmpty()) {
				continue; // grows with its row, but has no text to hold
			}
			double sy = AlgLinear.custScale(s.textNode, !walk.horizontal);
			double sx = AlgLinear.custScale(s.textNode, walk.horizontal);
			double drawn = s.textNode.linCross;
			members.add(new Member(s, text, drawn, sy, sx));
			f0 = Math.min(f0, s.fontPt);
		}
		if (members.isEmpty()) {
			return false;
		}
		if (f0 >= walk.firstFloor) {
			// rule 1 holds. Where every node is scaled wider and shorter and the ungrown fit is the first rule's size
			// exactly, the row is drawn at the unscaled height, its hand scale across not applied, where the drawn box
			// holds more than the walk's box (round cr082-rulewalk4: rw2-scaley-16 to -18 = rw14-wide-28 to -30 at 650 x
			// 400; round -rulewalk5: rw15-band-09 at 650 x 300: the walk's box holds 16; a walk's box holding 18 is
			// unmeasured), its text a point below. A fit above the first rule's size is left as drawn, custScaleY
			// applied (rw15-band-10, 800 x 400: drawn at 98.09, the fit 22, Word's 21: a point below, belowWhereScaledHoldsMore).
			// Textless nodes take the growth too (unmeasured).
			boolean unscaledHeight = f0 == walk.firstFloor && scaledWider(members)
					&& walkBoxFit(members, walk, 0, walk.firstFloor, Double.POSITIVE_INFINITY, measure, refSize) < walk.firstFloor;
			if (unscaledHeight) {
				return unscaledHeight(row, walk, 0, walk.firstFloor - 1);
			}
			// the autofit of a hand-scaled row (round cr082-rulewalk7 with -3 to -6: 136 rows at custScaleX 1.05 to 1.5), both
			// boxes held to the run's as the row is drawn (rw20-font-11 to -16: 650 x 70 to 90, the node's 97.5 held to the frame)
			return belowWhereScaledHoldsMore(row, members, walk, 0, f0, across, measure, refSize);
		}
		for (Member m : members) {
			if (!fitsAt(m, f0, m.drawn, measure, refSize)) {
				return false; // nothing fits ungrown, not even the last rule's size: unmeasured
			}
		}
		// a row's hand scale is its members' (the nodes with text): a textless node scaled across grows
		// with its row, held to the box (unmeasured)
		boolean unscaled = true;
		boolean anyUnscaled = false;
		boolean scaledShort = true;
		for (Member m : members) {
			boolean one = Math.abs(m.scaleY - 1) < 1e-9;
			unscaled &= one;
			anyUnscaled |= one;
			if (!one && !fitsAt(m, walk.firstFloor, m.drawn, measure, refSize)) {
				scaledShort = false; // a hand-scaled node holds text that doesn't fit the first rule ungrown
			}
		}
		if (unscaled || anyUnscaled && scaledShort && Math.abs(members.get(0).scaleY - 1) < 1e-9) {
			// a node held to the box already: nothing grows
			if (!allowed(members, walk, 0, across)) {
				return false;
			}
			// no hand scale across (or the scaled nodes' text short and the first node unscaled: rw7-mixed
			// 05/06/13/14): the largest size up to the first rule's that some step holds, at the fewest
			// steps, each node held to the box (round cr082-rulewalk rw1 and rw3: the box's refusal leaves
			// the most it allows, an overshooting step fills it)
			for (int size = walk.firstFloor; size > f0; size--) {
				for (int k = 0; k <= MAX_STEPS; k++) {
					boolean all = true;
					for (Member m : members) {
						if (!fitsAt(m, size, Math.min(m.drawn * (1 + k * walk.step), across), measure, refSize)) {
							all = false;
							break;
						}
					}
					if (all) {
						if (log.isDebugEnabled()) {
							log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: fits ungrown at %d, reaches %d at k %d, box %.3f",
									first.name, f0, size, k, across));
						}
						// the row's boxes held to the run's (a node scaled wider: rw9-wide-15, rw12-wide-18 and -19 at 2 and 1 steps)
						return finish(row, members, walk, k, f0, across, measure, refSize);
					}
				}
			}
			// no step holds more (a node scaled wider whose text is bound by the width: rw14-wide-08, 16 for 17)
			return finish(row, members, walk, 0, f0, across, measure, refSize);
		}
		if (anyUnscaled && scaledShort) {
			// the first node hand-scaled across, its text short, the text in unscaled nodes (rounds
			// cr082-rulewalk rw4 and -rulewalk2 rw7-mixed): the first rule's size at its step in the unscaled
			// geometry, unbounded by the box; taken where the first node's drawn height at that step is
			// within the box, the other nodes then standing past it (rw4-04: 119 pt in 73); else the fill:
			// every node its hand scale times the box, the text fitted in it. The lin's fit is then one grid
			// step smaller where a node reaches or passes the box (lead 1; LayoutNode.ruleLinStep).
			Integer k = stepsUnscaled(members, walk, walk.firstFloor, Double.POSITIVE_INFINITY, measure, refSize);
			Member head = members.get(0);
			if (k != null && head.drawn * (1 + k * walk.step) <= across + 1e-6) {
				if (log.isDebugEnabled()) {
					log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: first node scaled, %d at k %d unheld, box %.3f",
							first.name, walk.firstFloor, k, across));
				}
				boolean past = false;
				for (Member m : members) {
					past |= m.drawn * (1 + k * walk.step) > across + 1e-6;
				}
				return k > 0 && apply(row, walk, k, true, past);
			}
			return fill(row, walk, across, 1);
		}
		// a hand-scaled node holds the text (every node scaled alike, or the scaled node the one whose
		// text binds; rounds cr082-scaleaxes pc1/pc3, -rulewalk rw2, -rulewalk2 rw6, rw7-long, rw7-mixed
		// 01/02/09/10, -rulewalk3 rw10): the size is the largest up to the first rule's whose text, at
		// the drawn width, fits the node's height in the fill (its hand scale times the box over the
		// first node's) and which some step holds in the unscaled geometry (the text at the unscaled
		// width, the height the constraint's); the step is that fewest one. Where the size is the first
		// rule's, the walk is then redone for the size the drawn box at that step holds (the collapse:
		// rw10-tall 04 to 11 and 23 to 34, rw6-14/15, rw7-long 05 to 08, rw4-mixed-15, pc3-tall-01, rw13
		// -alike 02 to 05 and 10 to 12), except where the drawn box holds the first rule's size scaled
		// along (below). The text is then fitted in the drawn box. Not measured, the spec's choices: the
		// size's step is searched unbounded by the box (it can only differ where a node's fill passes the
		// box) and the collapse's size in the drawn box unheld.
		// The fill's reference here is the first node with text (pc's rows have text in every node); the
		// fill drawn below takes an unscaled node as its reference where there is one (rw4-01).
		double refScale = members.get(0).scaleY;
		Integer fStar = null;
		int k1 = 0;
		for (int size = walk.firstFloor; size > f0; size--) {
			boolean inFill = true;
			for (Member m : members) {
				double fillH = refScale > 0 ? m.scaleY * across / refScale : across;
				if (!fitsAt(m, size, fillH, measure, refSize)) {
					inFill = false;
					break;
				}
			}
			if (!inFill) {
				continue;
			}
			Integer kk = stepsUnscaled(members, walk, size, Double.POSITIVE_INFINITY, measure, refSize);
			if (kk != null) {
				fStar = size;
				k1 = kk;
				break;
			}
		}
		int k = fStar == null ? 0 : k1;
		// the walk's size: the first rule's only where the drawn box at its step holds it, else that box's fit
		int fWalk = fStar == null ? f0 : fStar;
		if (fStar != null && fStar >= walk.firstFloor) {
			int f1 = f0;
			for (int size = walk.firstFloor; size > f0; size--) {
				boolean all = true;
				for (Member m : members) {
					all &= fitsAt(m, size, m.drawn * (1 + k1 * walk.step), measure, refSize);
				}
				if (all) {
					f1 = size;
					break;
				}
			}
			fWalk = f1;
			// the redo's size is read in the unscaled coordinates (round cr082-rulewalk5, rw15-band-01 to -04, with
			// rounds -rulewalk3 and -4): the drawn box at the walk's step is taken back into the unscaled node (in a
			// node hand-scaled along below 1, the text at the unscaled width in the height over custScaleX: box and
			// text shrunk alike; else the drawn box as it is), and the size it holds there, t2, is the walk's second
			// target. Where t2 reaches the first rule's size (the text at 18 x custScaleX fits the drawn box) the
			// step is kept: rw13-alike-01 (X 0.8 Y 0.9), -06, -07, rw6-05 to -09, rw10-tall-15 to -22, pc3-tall-02.
			// Else the walk is redone for t2: rw15-band-01 to -04 (X 0.8, Y 0.775 to 0.795: the drawn box at k 4 holds
			// 14, 14 / 0.8 = 17.5, t2 17, k 3, font 13, where §16's floor(18 x custScaleX) kept k 4 and the redo for 14
			// gave k 1); rw13-alike-02 to -05 and pc3-tall-01 (t2 15, k 0, then one step); every row with custScaleX 1
			// (t2 is the drawn fit, as before). "custScaleY at least custScaleX" fits every measured row too; the two
			// differ only where 18 x custScaleX fits the drawn box by a hair (Y between 0.7954 and 0.8 on
			// rw13-alike's deck), unmeasured. In a mixed row each member is read in its own coordinates (unmeasured).
			int t2 = f0;
			for (int size = walk.firstFloor; size > f0; size--) {
				boolean all = true;
				for (Member m : members) {
					all &= fitsAtDrawnUnscaled(m, walk, size, k1, measure, refSize);
				}
				if (all) {
					t2 = size;
					break;
				}
			}
			if (t2 < walk.firstFloor) {
				Integer k2 = stepsUnscaled(members, walk, t2, Double.POSITIVE_INFINITY, measure, refSize);
				if (k2 != null) {
					k = k2;
				}
			}
		}
		if (k == 0 && allowed(members, walk, 1, across)) {
			boolean one = fStar != null && fStar >= walk.firstFloor;
			for (Member m : members) {
				one &= fitsAt(m, walk.firstFloor, m.drawn * (1 + walk.step), measure, refSize);
			}
			if (one) {
				// the first rule holds unscaled and the drawn box misses it by one step: that step (rw2-scaley
				// 03 and 13, sc5-11; two steps are not taken, rw6-01 to 04)
				k = 1;
			} else if (fWalk > f0) {
				// the walk's size above the drawn box's ungrown fit: one step, gaining nothing (rw6-18/19,
				// pc1-03/06/09/11, rw7-long-01/04/08, rw10-tall 29 and 32 to 34, pc3-tall-01; none where they
				// agree: rw6-16/17, rw4-mixed-05, rw7-long-02). §14's clause tested the held box at the unscaled
				// width; this tests the fill at the drawn width (no measured row tells them apart)
				k = 1;
			} else if (scaledWider(members)) {
				// every node scaled wider and shorter, the walk's size fitting ungrown (round cr082-rulewalk6 with -5
				// and -1, the 650 x 400 deck at custScaleY 0.7 to 0.84 and 600 x 200): one step where the drawn box
				// at one step holds a size more than ungrown (Y 0.84 to 0.81: 18 over 17, the clause above; 0.79 to
				// 0.77: 17 over 16; 0.74 to 0.7: 16 or 15 over 15 or 14), or where the ungrown drawn box holds more
				// than the walk's box (Y 0.8: 17 over the walk box's 16, the step holding 17 still; 600 x 200: 16 over
				// 15, the step 16); none where neither (Y 0.76 and 0.75: 16, 16 and the walk's box 16). The step that
				// gains nothing is measured on two rows; its mechanism is not read.
				int d0 = drawnFit(members, walk, 0, walk.firstFloor, Double.POSITIVE_INFINITY, measure, refSize);
				if (drawnFit(members, walk, 1, walk.firstFloor, Double.POSITIVE_INFINITY, measure, refSize) > d0
						|| d0 > walkBoxFit(members, walk, 0, walk.firstFloor, Double.POSITIVE_INFINITY, measure, refSize)) {
					k = 1;
				}
			}
		}
		if (k > 0 && scaledWider(members)) {
			// the unscaled height at the row's step (rounds cr082-rulewalk5 and -6: rw15-band-13 and rw17-wide-01 to -03,
			// every node X 1.2 Y 0.81 to 0.84 at 650 x 400, the first rule's size reached at one step: drawn at the
			// unscaled height grown by that step, 92.70, font 17; rw15-band-06 and rw17-wide-14, X 1.2 Y 0.9 and 0.95 at
			// 480 x 200: k 11 for 15, the drawn box there holding 16 and 17, drawn at U_11 = 99.11 with 15 and 16;
			// rw17-wide-09 at 460 x 200: k 12, 16 held, U_12 with 15; rw17-wide-13 at 580 x 200: k 1, 16 held, U_1 with
			// 15): where the drawn box at the step holds more than the walk's box, the row is drawn at the unscaled
			// height, its text a point below the drawn box's fit. Where it holds the walk's size (rw15-band-07, rw17-wide
			// -12 and -15, rw14-wide-25 to -27) or less (the redo), the drawn box, its fit. A drawn box holding more than
			// the first rule's size at the step is unmeasured: the text is capped a point below the first rule's.
			int d = drawnFit(members, walk, k, walk.firstFloor + 1, Double.POSITIVE_INFINITY, measure, refSize);
			if (d > walkBoxFit(members, walk, k, walk.firstFloor + 1, Double.POSITIVE_INFINITY, measure, refSize)) {
				return unscaledHeight(row, walk, k, Math.min(d, walk.firstFloor) - 1);
			}
		}
		Member head = members.get(0);
		if (head.drawn * (1 + k * walk.step) > across + 1e-6) {
			// the first node's drawn height past the box: the row held so that it fills the box, the others
			// following it (pc2-cross-01: the third node, scaled larger, stands past the box)
			return fill(row, walk, across, anyUnscaled ? 1 : head.scaleY);
		}
		if (log.isDebugEnabled()) {
			log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: scaled row, fits ungrown at %d, fill-bounded walk %s at k %d, walk size %d, k %d, box %.3f",
					first.name, f0, fStar, k1, fWalk, k, across));
		}
		// the boxes unheld, as the walk searched them (the drawn box at the step is within the run's here)
		return finish(row, members, walk, k, f0, Double.POSITIVE_INFINITY, measure, refSize);
	}

	/**
	 * The row drawn at step {@code k} (grown where k is above 0), its text then a point below the drawn fit where the
	 * row is hand-scaled and the box before its hand scales holds less ({@link #belowWhereScaledHoldsMore}); true
	 * where the tree is to be laid out again. {@code f0} is the fit ungrown; {@code across} the run's box the drawn
	 * boxes are held to (infinite where unheld).
	 */
	private static boolean finish(List<Shape> row, List<Member> members, Walk walk, int k, int f0, double across, TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		boolean grew = k > 0 && apply(row, walk, k);
		// the fit the refit writes: ungrown the row's own, grown the drawn box's up to the first rule's size (apply's cap)
		int d = k == 0 ? f0 : drawnFit(members, walk, k, walk.firstFloor, across, measure, refSize);
		return belowWhereScaledHoldsMore(row, members, walk, k, d, across, measure, refSize) | grew;
	}

	/**
	 * Word's text in a hand-scaled row (findings section 19, round cr082-rulewalk7 with rounds -rulewalk3 to -6 and the
	 * older sets: 188 of 189 rows with a node hand-scaled along the run, custScaleX 1.05 to 1.5, and the 30 rows every
	 * node scaled wider and shorter): where the drawn box at the row's step holds more than the box before the hand
	 * scales (the unscaled width, the unscaled height grown by the step: the walk's box), the text is a point below
	 * the drawn box's fit, 19 where that would be 18 (18 is never written: 17 where the drawn box holds 18, 19 where
	 * it holds 19 or 20, 20 where 21, ... 36 where 37); where the box before the hand scales holds the drawn fit too
	 * (the text bound by the height in short lines, or a node scaled narrower or taller only along the box's slack
	 * side), the drawn fit stands. The comparison is the row's (every node's text in its box), not the binding
	 * node's own: rw12-wide-19's font is set by an unscaled node at 18 and written 17, its scaled neighbour's text
	 * holding 15 at the unscaled width. Caps the row's text at that size and returns true where the box before the
	 * hand scales holds less than {@code d}, the drawn fit at step {@code k}; else false (nothing changed).
	 */
	private static boolean belowWhereScaledHoldsMore(List<Shape> row, List<Member> members, Walk walk, int k, int d, double across,
			TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		if (d <= 1 || !handScaled(members) || walkBoxFit(members, walk, k, d, across, measure, refSize) >= d) {
			return false;
		}
		int cap = below(d);
		if (log.isDebugEnabled()) {
			log.debug(String.format(java.util.Locale.ROOT, "rule walk %s: hand-scaled row, the drawn box at k %d holds %d, the box before the hand scales less: %d",
					row.get(0).textNode.name, k, d, cap));
		}
		for (Shape s : row) {
			s.textNode.ruleCapPt = cap;
		}
		return true;
	}

	/**
	 * A point below {@code fit}, except 19 where the fit is 19: Word's size in a hand-scaled row whose drawn box
	 * holds more than the box before the hand scales never is 18 (rounds cr082-rulewalk3 to -7: 8 rows whose fit is
	 * 18 take 17, 21 whose fit is 19 take 19, 16 whose fit is 20 take 19).
	 */
	static int below(int fit) {
		return fit == 19 ? 19 : fit - 1;
	}

	/** Whether any member is hand-scaled along or across the lin (custScaleX or custScaleY not 1). */
	private static boolean handScaled(List<Member> members) {
		for (Member m : members) {
			if (Math.abs(m.scaleX - 1) > 1e-9 || Math.abs(m.scaleY - 1) > 1e-9) {
				return true;
			}
		}
		return false;
	}

	/** Whether every member is hand-scaled wider along the lin and shorter across it (custScaleX above 1, custScaleY below 1). */
	private static boolean scaledWider(List<Member> members) {
		for (Member m : members) {
			if (!(m.scaleX > 1 + 1e-9 && m.scaleY < 1 - 1e-9)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The largest size up to {@code cap} whose text fits every member's drawn box at step {@code k} (the hand scale
	 * across applied: base x custScaleY x the growth, held to {@code across}), or 0 where none down to the last rule's.
	 */
	private static int drawnFit(List<Member> members, Walk walk, int k, int cap, double across, TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		for (int size = cap; size > 0; size--) {
			boolean all = true;
			for (Member m : members) {
				all &= fitsAt(m, size, Math.min(m.drawn * (1 + k * walk.step), across), measure, refSize);
			}
			if (all) {
				return size;
			}
		}
		return 0;
	}

	/**
	 * The largest size up to {@code cap} whose text fits every member's walk box at step {@code k}: the unscaled
	 * width (before the hand scale along) and the unscaled height (the constraint's, grown by the step, held to
	 * {@code across}), the size itself (not the first rule's over the hand scale along, as the walk tests it: round
	 * cr082-rulewalk6, the box a row scaled wider is compared with); or 0.
	 */
	private static int walkBoxFit(List<Member> members, Walk walk, int k, int cap, double across, TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		for (int size = cap; size > 0; size--) {
			boolean all = true;
			for (Member m : members) {
				all &= fitsAtUnscaledWidth(m, size, Math.min(m.base * (1 + k * walk.step), across), measure, refSize);
			}
			if (all) {
				return size;
			}
		}
		return 0;
	}

	/**
	 * The unscaled height at step {@code k}: every node of the row grown by the step over its hand scale across
	 * (AlgLinear.arrange draws base x custScaleY x growth, held to the box), so that custScaleY is not applied; its
	 * text capped at {@code capPt}, a point below the drawn box's fit at the step (Word's font in every measured row,
	 * ten over four frames: 17 where the drawn box holds 18, rw2-scaley-16 to -18, rw15-band-09 and -13, rw17-wide-01
	 * to -03; 15 where it holds 16, rw15-band-06, rw17-wide-09 and -13; 16 where 17, rw17-wide-14: the autofit of a
	 * node scaled wider, sections 17 and 18); true.
	 */
	private static boolean unscaledHeight(List<Shape> row, Walk walk, int k, int capPt) {
		for (Shape s : row) {
			double sy = AlgLinear.custScale(s.textNode, !walk.horizontal);
			s.textNode.ruleGrowth = (1 + k * walk.step) / (sy > 0 ? sy : 1);
			s.textNode.ruleCapPt = capPt;
		}
		return true;
	}

	/**
	 * The fill: every node of the row drawn at its hand scale across times the box over the reference's
	 * scale ({@code refScale}: 1 where an unscaled node sets it, the first node's where every node is
	 * scaled), unheld; the lin's run one grid step smaller; its text capped at the first rule's size; true.
	 */
	private static boolean fill(List<Shape> row, Walk walk, double across, double refScale) {
		for (Shape s : row) {
			LayoutNode n = s.textNode;
			n.ruleFill = across / refScale;
			n.ruleUnheld = true;
			n.ruleCapPt = walk.firstFloor;
			n.parent.ruleLinStep = true;
		}
		return true;
	}

	/** Every node of the row grown by k steps, its text capped at the first rule's size; true. */
	private static boolean apply(List<Shape> row, Walk walk, int k) {
		return apply(row, walk, k, false, false);
	}

	/** As {@link #apply(List, Walk, int)}; {@code unheld} draws the growth past the box, {@code linStep} refits the lin one grid step smaller. */
	private static boolean apply(List<Shape> row, Walk walk, int k, boolean unheld, boolean linStep) {
		double g = 1 + k * walk.step;
		for (Shape s : row) {
			s.textNode.ruleGrowth = g;
			s.textNode.ruleCapPt = walk.firstFloor;
			s.textNode.ruleUnheld = unheld;
			if (linStep) {
				s.textNode.parent.ruleLinStep = true;
			}
		}
		return true;
	}

	/**
	 * The growth {@code from}'s nodes took, onto the same nodes of a tree built again ({@code to}):
	 * false where the trees differ (then nothing is carried).
	 */
	static boolean carry(LayoutNode from, LayoutNode to) {
		List<LayoutNode> a = from.flatten();
		List<LayoutNode> b = to.flatten();
		if (a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			if (!a.get(i).name.equals(b.get(i).name)) {
				return false;
			}
		}
		for (int i = 0; i < a.size(); i++) {
			b.get(i).ruleGrowth = a.get(i).ruleGrowth;
			b.get(i).ruleCapPt = a.get(i).ruleCapPt;
			b.get(i).ruleUnheld = a.get(i).ruleUnheld;
			b.get(i).ruleFill = a.get(i).ruleFill;
			b.get(i).ruleLinStep = a.get(i).ruleLinStep;
		}
		return true;
	}

	private static boolean allowed(List<Member> members, Walk walk, int k, double across) {
		for (Member m : members) {
			if (m.drawn * (1 + k * walk.step) > across + 1e-6) {
				return false;
			}
		}
		return true;
	}

	private static boolean fitsAt(Member m, int size, double across, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		boolean horizontal = m.node.parent == null || horizontal(m.node.parent);
		double[] tb = horizontal ? SmartArtLayout.textRectSize(m.node, m.node.box.w, across)
				: SmartArtLayout.textRectSize(m.node, across, m.node.box.h);
		return TextFit.fitsAt(m.node, m.text, size, tb[0], tb[1], measure, refSize);
	}

	/**
	 * As {@link #fitsAt}, in the unscaled geometry: the box along the lin before the hand scale along
	 * it (a node scaled wider too: round cr082-rulewalk4, rw2-knife-01/02 and rw14-wide-25 to -27),
	 * {@code acrossU} the size across before the hand scale across. In a node scaled wider the size
	 * tested is at most the first rule's over the hand scale along (floor(18 / custScaleX): the text
	 * at the first rule's size in the drawn node is that size in the unscaled one; rw14-wide-25 to -27
	 * take 15 pt's step at every custScaleY; fitted).
	 */
	private static boolean fitsAtUnscaled(Member m, Walk walk, int size, double acrossU, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		int at = m.scaleX > 1 + 1e-9 ? Math.min(size, (int) Math.floor(walk.firstFloor / m.scaleX + 1e-9)) : size;
		return fitsAtUnscaledWidth(m, at, acrossU, measure, refSize);
	}

	/** Whether {@code m}'s text at {@code size} itself fits the box at the unscaled width, {@code acrossU} across. */
	private static boolean fitsAtUnscaledWidth(Member m, int size, double acrossU, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		boolean horizontal = m.node.parent == null || horizontal(m.node.parent);
		double along = (horizontal ? m.node.box.w : m.node.box.h) / (m.scaleX > 0 ? m.scaleX : 1);
		double[] tb = horizontal ? SmartArtLayout.textRectSize(m.node, along, acrossU)
				: SmartArtLayout.textRectSize(m.node, acrossU, along);
		return TextFit.fitsAt(m.node, m.text, size, tb[0], tb[1], measure, refSize);
	}

	/**
	 * Whether {@code m}'s text at {@code size} fits the drawn box at step {@code k} taken into the unscaled
	 * coordinates: in a node hand-scaled along below 1, the text at the unscaled width in the drawn height over
	 * custScaleX (the box and the text shrunk alike: 18 here is 18 x custScaleX in the drawn node); else the drawn
	 * box as it is (a node scaled wider walks at the first rule's size over its scale already, {@link #fitsAtUnscaled}).
	 * Round cr082-rulewalk5, rw15-band-01 to -04.
	 */
	private static boolean fitsAtDrawnUnscaled(Member m, Walk walk, int size, int k, TextMeasure measure, Function<LayoutNode, Integer> refSize) {
		double drawn = m.drawn * (1 + k * walk.step);
		if (m.scaleX < 1 - 1e-9) {
			return fitsAtUnscaled(m, walk, size, drawn / m.scaleX, measure, refSize);
		}
		return fitsAt(m, size, drawn, measure, refSize);
	}

	/** The fewest steps at which every member's text fits at {@code size} in the unscaled geometry held to {@code across}, or null. */
	private static Integer stepsUnscaled(List<Member> members, Walk walk, int size, double across, TextMeasure measure,
			Function<LayoutNode, Integer> refSize) {
		for (int k = 0; k <= MAX_STEPS; k++) {
			boolean all = true;
			for (Member m : members) {
				if (!fitsAtUnscaled(m, walk, size, Math.min(m.base * (1 + k * walk.step), across), measure, refSize)) {
					all = false;
					break;
				}
			}
			if (all) {
				return k;
			}
		}
		return null;
	}
}
