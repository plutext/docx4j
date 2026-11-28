/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.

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
package org.docx4j.convert.out.common;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.model.PropertyResolver;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SdtContentBlock;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hidden text: {@code w:vanish} on a run's effective run properties.
 *
 * <p>Word does not print hidden text (unless the user turns on the "print hidden
 * text" printing option, which lives in the application, not in the docx - hence
 * the docx4j property here), and it takes no space: a paragraph whose runs and
 * paragraph mark are all hidden produces no line at all.  Until 17.0.5 docx4j
 * rendered it, which moved everything after it down the page.</p>
 *
 * <p>Set {@code docx4j.convert.out.printHiddenText=true} to render it anyway.</p>
 *
 * @since 17.0.5
 */
public class HiddenText {

	private static final Logger log = LoggerFactory.getLogger(HiddenText.class);

	/** The docx4j property standing in for Word's "print hidden text" printing option. */
	public static final String PROPERTY_NAME = "docx4j.convert.out.printHiddenText";

	private HiddenText() {}

	/** Whether hidden text is to be rendered; false (as Word prints) unless the
	 *  {@value #PROPERTY_NAME} property says otherwise. */
	public static boolean isPrinted() {
		return Docx4jProperties.getProperty(PROPERTY_NAME, false);
	}

	/** Whether these <em>effective</em> run properties are hidden. */
	public static boolean isHidden(RPr effectiveRPr) {
		return effectiveRPr != null
				&& effectiveRPr.getVanish() != null
				&& effectiveRPr.getVanish().isVal();
	}

	/**
	 * Whether a run with these direct properties is hidden, and so is not to be
	 * rendered.  Resolves the effective run properties (the run style, the
	 * paragraph style and the document defaults can all carry w:vanish).
	 */
	public static boolean isHiddenRun(PropertyResolver propertyResolver, PPr pPrDirect, RPr rPrDirect) {
		return isHiddenRun(propertyResolver, pPrDirect, rPrDirect, null);
	}

	/**
	 * As {@link #isHiddenRun(PropertyResolver, PPr, RPr)}, for a run in a table cell: the
	 * table style can carry w:vanish too.
	 * @param cellContext the paragraph's table context, or null (CR-030)
	 * @since 17.3.1
	 */
	public static boolean isHiddenRun(PropertyResolver propertyResolver, PPr pPrDirect, RPr rPrDirect,
			org.docx4j.model.table.CellContext cellContext) {
		if (propertyResolver == null || isPrinted()) return false;
		try {
			return isHidden(propertyResolver.getEffectiveRPr(rPrDirect, pPrDirect, cellContext));
		} catch (Exception e) {
			log.warn("Couldn't resolve effective rPr for w:vanish: " + e.getMessage());
			return false;
		}
	}

	/**
	 * Whether this paragraph is the last of its table cell: nothing but markup (a bookmark's
	 * end, say) follows it there, through a block-level content control round it as well.
	 * Such a paragraph keeps its line though its runs and its mark are all hidden, so a cell
	 * keeps at least one line (Word 365, probe hidepara1, 2026-11-28: a cell of one wholly
	 * hidden paragraph is one line high, and a wholly hidden paragraph after a visible one
	 * adds a line, where one before it adds none).  The stylesheets say the same of a w:p
	 * in XPath.
	 *
	 * @since 17.3.7
	 */
	public static boolean endsCell(P p) {
		Object child = p;
		Object parent = p.getParent();
		while (parent instanceof ContentAccessor) {
			boolean after = false;
			for (Object o : ((ContentAccessor) parent).getContent()) {
				Object block = XmlUtils.unwrap(o);
				if (block == child) {
					after = true;
				} else if (after && (block instanceof P || block instanceof Tbl || block instanceof SdtBlock)) {
					return false;
				}
			}
			if (!after) return false; // not where its parent pointer says
			if (parent instanceof Tc) return true;
			if (!(parent instanceof SdtContentBlock)) return false;
			child = ((SdtContentBlock) parent).getParent();
			if (!(child instanceof SdtBlock)) return false;
			parent = ((SdtBlock) child).getParent();
		}
		return false;
	}

	/**
	 * Whether a paragraph whose content converted to nothing (every run hidden, or
	 * no runs at all) is itself to disappear: that is so when its paragraph mark is
	 * hidden too, since then Word leaves no line behind.  A paragraph with a visible
	 * mark still occupies a line, even with all of its text hidden; so does the last
	 * paragraph of a table cell ({@link #endsCell}), which the caller excepts.
	 *
	 * @param rPrParagraphMark the <em>effective</em> run properties of the paragraph mark
	 */
	public static boolean isHiddenParagraph(RPr rPrParagraphMark) {
		return !isPrinted() && isHidden(rPrParagraphMark);
	}
}
