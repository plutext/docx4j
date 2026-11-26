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
    src/core/diagram/engine/node-text.ts and text-measure.ts (the paragraph model) at commit
    9ff78cf6a7c65dbeabb84a89a1099af4258decc7, Copyright 2025-present pptx-viewer contributors,
    licensed under the Apache License, Version 2.0. Changed by Plutext: a point's paragraphs are
    kept as paragraphs; the paragraphs are measured as the text body Word caches for them
    (NodeTextBody), not with PowerPoint's advance tables.

 */
package org.docx4j.chart.render.smartart.layout;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.chart.render.smartart.layout.DataModel.Point;
import org.docx4j.chart.render.smartart.layout.LayoutNode.Deferred;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextCharacterProperties;
import org.docx4j.dml.CTTextParagraph;

/**
 * The text one drawn node shows, as paragraphs. A node whose presOf ends on the point itself
 * (self, desOrSelf) shows that point's text as its own paragraphs and every other presented point
 * as a descendant; a node presenting only other points (a child-text box) shows them all alike.
 * The tx algorithm's parameters (ECMA-376 Part 1, 21.4.2) say which level is first drawn as a
 * bullet (stBulletLvl, 1-based, default 2, 0 none) and the space after a plain and a bullet
 * paragraph (lnSpAfParP, lnSpAfChP: percent, default 35 and 15) and their line spacing (lnSpPar, lnSpCh: percent,
 * default 90; Bubble Picture List's bullets at 15, Theme Picture Accent's title at 100, as Word caches them).
 */
final class NodeText {

	/** A descendant's size as a multiple of the node's own (54 of 56 cached pairs). */
	static final double DESCENDANT_SCALE = 0.78;

	static final class Paragraph {
		final String text;
		/** 1 for the node's own (or a child-text box's), 2 for a descendant */
		final int level;
		/** The data point's runs (their formatting is cached with the text), none for an empty one. */
		final List<CTRegularTextRun> runs;
		/** Its point is custom text (custT): its runs keep their sizes. */
		final boolean custom;
		/**
		 * An empty placeholder point's prompt (prSet phldr with phldrT, no text: the gallery's "Write a description of
		 * the significance of this event" under every Bullet Timeline event), which Word fits the body by while caching
		 * the paragraph empty (Word's round cr082-fit8: L1 15 and L2 11 with the prompts, 20 and 15 without them; CR-082
		 * phase 8 findings 8.1); null for any other paragraph.
		 */
		final String prompt;
		/**
		 * The data paragraph's own default run properties (a:pPr/a:defRPr: the gallery's bold titles, Bullet Timeline's
		 * and twenty more layouts' {@code <a:defRPr b="1"/>}, Small Dots' with a fill too), which Word caches in the
		 * paragraph as they are and measures the text by (Word's round cr082-fit8; CR-082 phase 8 findings 8.4); null
		 * where the data states none.
		 */
		final CTTextCharacterProperties defRPr;

		Paragraph(String text, int level, List<CTRegularTextRun> runs, boolean custom) {
			this(text, level, runs, custom, null, null);
		}

		Paragraph(String text, int level, List<CTRegularTextRun> runs, boolean custom, String prompt,
				CTTextCharacterProperties defRPr) {
			this.text = text;
			this.level = level;
			this.runs = runs;
			this.custom = custom;
			this.prompt = prompt;
			this.defRPr = defRPr;
		}
	}

	final List<Paragraph> paragraphs = new ArrayList<>();
	/** Whether the node shows its own point's text first. */
	boolean anchored;
	int bulletLevel = 2;
	double spaceAfterParent = 35;
	double spaceAfterChild = 15;
	double lineSpacingParent = 90;
	double lineSpacingChild = 90;
	double secondaryScale = DESCENDANT_SCALE;

	boolean isEmpty() {
		for (Paragraph p : paragraphs) {
			if (!p.text.trim().isEmpty()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * The size {@code font} lays this text out at: where every paragraph is custom text (custT)
	 * stating its size, the first run's (Word insets it by that size, not the searched one: its
	 * round cr082-vlist, 14 pt custom text inset 0.3 x 14 = 4.2 pt in a row sized by 65 pt), else
	 * {@code font} to the whole point below.
	 */
	int sizeAt(double font) {
		Integer own = customShape() ? ownSize(paragraphs.get(0)) : null;
		return own != null ? own : (int) Math.floor(font + 1e-9);
	}

	/**
	 * Whether the shape's text is custom: any paragraph of it is custom text (custT; its node's, round cr082-edit, or a
	 * child's alone, round cr082-open op06-07, where the node's paragraph is then cached at 36). Word then fits
	 * none of the shape's text and leaves it out of its size group: its custom paragraphs keep their runs' sizes and
	 * the others are cached at {@link #UNFITTED_PT} (Word's round cr082-edit: Framed Text Picture
	 * FramedTextPicture-02, the first item's node at 13 pt custom, its child bullet 36, the other two items fitted
	 * together at 30 for the 24 all three take unedited; Staggered Process vProcess5-03, "Node Four" 12 pt custom, its
	 * child bullet 36 in a 553 x 120 box, for 29 unedited). A body whose first paragraph isn't custom is fitted whole.
	 */
	boolean customShape() {
		for (Paragraph p : paragraphs) {
			if (p.custom) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The size a custom shape's first paragraph is cached at: {@code own}, the size its point's runs state, where the
	 * paragraph is custom, else {@link #UNFITTED_PT} (Word's round cr082-open, op06-07: Framed Text Picture's child at 9
	 * pt custom and its node not: the node at 36).
	 */
	double firstParagraphPt(double own) {
		return !paragraphs.isEmpty() && paragraphs.get(0).custom ? own : UNFITTED_PT;
	}

	/**
	 * The size a custom shape's paragraphs that aren't custom are cached at: 36 pt in both measured cases, a bullet
	 * paragraph each, under a custom node paragraph of 12 and 13 pt, in boxes of 153 x 95 and 553 x 120 pt (not a fit:
	 * neither box holds the bullet's text at 36). Two decks; a non-custom paragraph of the node's own level beside a
	 * custom one is unmeasured (phase 8 findings, section 13).
	 */
	static final int UNFITTED_PT = 36;

	/** A custom paragraph's own size: its first run's sz (points, rounded), or null. */
	static Integer ownSize(Paragraph p) {
		if (!p.custom) {
			return null;
		}
		for (CTRegularTextRun r : p.runs) {
			if (r.getRPr() != null && r.getRPr().getSz() != null) {
				return (int) Math.round(r.getRPr().getSz() / 100.0);
			}
		}
		return null;
	}

	boolean isBullet(Paragraph p) {
		return bulletLevel > 0 && p.level >= bulletLevel;
	}

	/** The paragraph's size at the node's size: a bullet or a descendant at the secondary size. */
	int size(Paragraph p, int sizePt) {
		return isBullet(p) || p.level >= 2 ? secondary(sizePt) : sizePt;
	}

	int secondary(int sizePt) {
		return (int) Math.max(1, Math.round(sizePt * secondaryScale));
	}

	/** Whether the node shows its own text and descendants under it. */
	boolean hasDescendants() {
		if (!anchored) {
			return false;
		}
		for (Paragraph p : paragraphs) {
			if (p.level >= 2) {
				return true;
			}
		}
		return false;
	}

	/**
	 * secFontSz as a multiple of the node's sizing size: 1 where the node is sized by secFontSz
	 * itself, the fact of its own secFontSz-from-primFontSz constraint (Vertical Box List's
	 * childText), else 0.78.
	 */
	private static double secondaryScale(LayoutNode node) {
		if ("secFontSz".equals(LayoutFont.sizingVariable(node))) {
			return 1;
		}
		for (Deferred d : node.deferred) {
			if ("secFontSz".equals(d.type) && "primFontSz".equals(d.refType) && d.ref == node && !"lte".equals(d.op)
					&& !"gte".equals(d.op)) {
				return d.fact;
			}
		}
		return DESCENDANT_SCALE;
	}

	/**
	 * The text {@code node} shows for {@code points} (its presented content points, in order, and
	 * any folded in); {@code fitNode} is the node whose sizing applies (a folded carrier, else the
	 * node). Null when there is none.
	 */
	static NodeText of(LayoutNode node, List<Point> points, LayoutNode fitNode) {
		if (points.isEmpty()) {
			return null;
		}
		NodeText t = new NodeText();
		t.anchored = node.presOfAnchored;
		t.bulletLevel = (int) param(node, "stBulletLvl", 2);
		t.spaceAfterParent = param(node, "lnSpAfParP", 35);
		t.spaceAfterChild = param(node, "lnSpAfChP", 15);
		t.lineSpacingParent = param(node, "lnSpPar", 90);
		t.lineSpacingChild = param(node, "lnSpCh", 90);
		t.secondaryScale = secondaryScale(fitNode);
		for (int i = 0; i < points.size(); i++) {
			int level = t.anchored && i > 0 ? 2 : 1;
			Point p = points.get(i);
			if (p.source == null) {
				continue;
			}
			boolean custom = p.source.getPrSet() != null && Boolean.TRUE.equals(p.source.getPrSet().isCustT());
			// a point without text is an empty paragraph: Word caches it, and it takes its line
			// (Basic Matrix's empty child: a bullet paragraph of its own; Bubble Picture List's transitions, round
			// cr082-fit8); an empty placeholder's first paragraph carries its prompt, which the fit measures
			String prompt = prompt(p);
			List<CTTextParagraph> paras = p.source.getT() == null ? java.util.Collections.emptyList() : p.source.getT().getP();
			if (paras.isEmpty()) {
				t.paragraphs.add(new Paragraph("", level, new ArrayList<>(), custom, prompt, null));
			}
			for (CTTextParagraph para : paras) {
				List<CTRegularTextRun> runs = runs(para);
				StringBuilder sb = new StringBuilder();
				for (CTRegularTextRun r : runs) {
					sb.append(r.getT());
				}
				CTTextCharacterProperties defRPr = para.getPPr() == null ? null : para.getPPr().getDefRPr();
				t.paragraphs.add(new Paragraph(sb.toString(), level, runs, custom, prompt, defRPr));
				prompt = null;
			}
		}
		return t.paragraphs.isEmpty() ? null : t;
	}

	/**
	 * The prompt an empty placeholder point is measured by: its prSet's phldrT where phldr is set and no paragraph of
	 * its text has a run with text; null otherwise.
	 */
	static String prompt(Point p) {
		if (p.source == null || p.source.getPrSet() == null || !Boolean.TRUE.equals(p.source.getPrSet().isPhldr())
				|| p.source.getPrSet().getPhldrT() == null || p.source.getPrSet().getPhldrT().isEmpty()) {
			return null;
		}
		if (p.source.getT() != null) {
			for (CTTextParagraph para : p.source.getT().getP()) {
				if (!runs(para).isEmpty()) {
					return null;
				}
			}
		}
		return p.source.getPrSet().getPhldrT();
	}

	private static double param(LayoutNode node, String name, double dflt) {
		String v = node.alg.param(name);
		if (v == null) {
			return dflt;
		}
		try {
			return Double.parseDouble(v);
		} catch (NumberFormatException e) {
			return dflt;
		}
	}

	/** A data paragraph's runs with text. */
	private static List<CTRegularTextRun> runs(CTTextParagraph p) {
		List<CTRegularTextRun> out = new ArrayList<>();
		for (Object o : p.getEGTextRun()) {
			Object v = o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
			if (v instanceof CTRegularTextRun && ((CTRegularTextRun) v).getT() != null) {
				out.add((CTRegularTextRun) v);
			}
		}
		return out;
	}
}
