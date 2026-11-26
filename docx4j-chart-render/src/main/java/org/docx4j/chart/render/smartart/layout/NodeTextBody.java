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

import org.docx4j.XmlUtils;
import org.docx4j.dml.CTRegularTextRun;
import org.docx4j.dml.CTTextBody;
import org.docx4j.dml.CTTextBodyProperties;
import org.docx4j.dml.CTTextCharBullet;
import org.docx4j.dml.CTTextCharacterProperties;
import org.docx4j.dml.CTTextListStyle;
import org.docx4j.dml.CTTextNoAutofit;
import org.docx4j.dml.CTTextNoBullet;
import org.docx4j.dml.CTTextParagraph;
import org.docx4j.dml.CTTextParagraphProperties;
import org.docx4j.dml.CTTextSpacing;
import org.docx4j.dml.CTTextSpacingPercent;
import org.docx4j.dml.STTextAlignType;
import org.docx4j.dml.STTextAnchoringType;
import org.docx4j.dml.STTextVerticalType;
import org.docx4j.dml.STTextWrappingType;
import org.docx4j.dml.TextFont;

/**
 * The text body Word caches for a node's text at a size (CR-082 phase 4 findings §13.2, from the
 * gallery's 1,370 cached paragraphs): the node's own paragraphs at level 0, no bullet, line
 * spacing lnSpPar (90%), space after lnSpAfParP (35%); a bullet paragraph at level 1, a "•" in Arial, line
 * spacing lnSpCh (90%), space after lnSpAfChP (15%), at the secondary size, hanging from a margin of 4.5 pt
 * to 22.5 pt by its size; a tab stop of 3.5 times the size; the body's insets the node's margins.
 */
final class NodeTextBody {

	private NodeTextBody() {
	}

	private static final int EMU_PER_PT = 12700;

	/** A bullet paragraph's margin (points) by its size: 4.5 pt steps, measured to 47 pt. */
	static double bulletMargin(int sizePt) {
		if (sizePt <= 11) {
			return 4.5;
		}
		if (sizePt <= 15) {
			return 9;
		}
		if (sizePt <= 19) {
			return 13.5;
		}
		if (sizePt <= 27) {
			return 18;
		}
		return 22.5;
	}

	/**
	 * The body for {@code text} at {@code sizePt}, with insets {@code margins} (points: l, t, r, b),
	 * anchored at {@code anchor} (t, ctr or b).
	 */
	static CTTextBody of(NodeText text, int sizePt, double[] margins, String anchor) {
		return of(text, sizePt, margins, anchor, false);
	}

	/**
	 * As {@link #of(NodeText, int, double[], String)}; {@code measuring} builds the body Word fits the text by rather
	 * than the one it caches: an empty placeholder's paragraph holds its prompt (phldrT) as a run at the paragraph's
	 * size, where the cache holds the paragraph empty (Word's round cr082-fit8, Bullet Timeline: 15 and 11 with the
	 * gallery's prompts, 20 and 15 without; CR-082 phase 8 findings 8.1).
	 */
	static CTTextBody of(NodeText text, int sizePt, double[] margins, String anchor, boolean measuring) {
		CTTextBody body = new CTTextBody();
		CTTextBodyProperties bp = new CTTextBodyProperties();
		bp.setSpcFirstLastPara(false);
		bp.setVert(STTextVerticalType.HORZ);
		bp.setWrap(STTextWrappingType.SQUARE);
		bp.setLIns(emu(margins[0]));
		bp.setTIns(emu(margins[1]));
		bp.setRIns(emu(margins[2]));
		bp.setBIns(emu(margins[3]));
		bp.setNumCol(1);
		bp.setSpcCol(1270);
		bp.setAnchor(STTextAnchoringType.fromValue(anchor));
		bp.setAnchorCtr(false);
		bp.setNoAutofit(new CTTextNoAutofit());
		body.setBodyPr(bp);
		body.setLstStyle(new CTTextListStyle());
		for (NodeText.Paragraph p : text.paragraphs) {
			boolean bullet = text.isBullet(p);
			// a custom shape's other paragraphs at the unfitted size whatever their level (NodeText.UNFITTED_PT)
			int size = text.customShape() ? NodeText.UNFITTED_PT : text.size(p, sizePt);
			CTTextParagraphProperties pp = new CTTextParagraphProperties();
			pp.setLvl(bullet ? 1 : 0);
			int marL = bullet ? emu(bulletMargin(size)) : 0;
			pp.setMarL(marL);
			pp.setIndent(-marL);
			pp.setAlgn(bullet ? STTextAlignType.L : STTextAlignType.CTR);
			pp.setDefTabSz(emu(3.5 * size));
			pp.setLnSpc(percent(bullet ? text.lineSpacingChild : text.lineSpacingParent));
			pp.setSpcBef(percent(0));
			pp.setSpcAft(percent(bullet ? text.spaceAfterChild : text.spaceAfterParent));
			if (bullet) {
				TextFont font = new TextFont();
				font.setTypeface("Arial");
				pp.setBuFont(font);
				CTTextCharBullet c = new CTTextCharBullet();
				c.setChar("•");
				pp.setBuChar(c);
			} else {
				pp.setBuNone(new CTTextNoBullet());
			}
			// the data paragraph's default run properties, cached as they are (bold titles: Word's round cr082-fit8)
			if (p.defRPr != null) {
				pp.setDefRPr((CTTextCharacterProperties) XmlUtils.deepCopy(p.defRPr));
			}
			CTTextParagraph para = new CTTextParagraph();
			para.setPPr(pp);
			// the data's runs, their formatting kept, at the size (a custom one's own size kept)
			for (CTRegularTextRun source : p.runs) {
				CTRegularTextRun run = new CTRegularTextRun();
				CTTextCharacterProperties rPr = source.getRPr() == null ? new CTTextCharacterProperties()
						: (CTTextCharacterProperties) XmlUtils.deepCopy(source.getRPr());
				if (rPr.getLang() == null) {
					rPr.setLang("en-US");
				}
				if (!p.custom || rPr.getSz() == null) {
					rPr.setSz(size * 100);
				}
				rPr.setKern(1200);
				run.setRPr(rPr);
				run.setT(source.getT());
				para.getEGTextRun().add(run);
			}
			if (measuring && p.prompt != null && p.runs.isEmpty()) {
				CTRegularTextRun run = new CTRegularTextRun();
				CTTextCharacterProperties rPr = new CTTextCharacterProperties();
				rPr.setLang("en-US");
				rPr.setSz(size * 100);
				rPr.setKern(1200);
				run.setRPr(rPr);
				run.setT(p.prompt);
				para.getEGTextRun().add(run);
			} else if (p.runs.isEmpty()) {
				CTTextCharacterProperties end = new CTTextCharacterProperties();
				end.setLang("en-US");
				end.setSz(size * 100);
				end.setKern(1200);
				para.setEndParaRPr(end);
			}
			body.getP().add(para);
		}
		return body;
	}

	private static int emu(double pt) {
		return (int) Math.round(pt * EMU_PER_PT);
	}

	private static CTTextSpacing percent(double pct) {
		CTTextSpacing s = new CTTextSpacing();
		CTTextSpacingPercent p = new CTTextSpacingPercent();
		p.setVal((int) Math.round(pct * 1000));
		s.setSpcPct(p);
		return s;
	}
}
