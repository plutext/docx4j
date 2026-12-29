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
package org.docx4j.model.datastorage;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.TraversalUtil;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.McMode;
import org.docx4j.mce.AlternateContent;
import org.docx4j.wml.CTAltChunk;
import org.docx4j.wml.CTSdtCell;
import org.docx4j.wml.CTSdtRow;
import org.docx4j.wml.P;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SdtPr;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;

import jakarta.xml.bind.JAXBElement;

/**
 * Whether a content control linked to one value stands round the place of more than one: a table row, several cells, a table
 * of more than one cell, a table and a paragraph, a cell holding a table, or other content controls. Word reads a document with one only through a
 * repair, which writes the value and deletes the rest (Word 365, docx4j-python's rounds cr049-w0, cr049-w2 and cr014-nc). So
 * binding leaves the control as it is, and binds those inside it, and the text model reads its stored text (CR-106, CR-072).
 * Binding does the same where an OpenDoPE tag alone states the link: Word doesn't act on that, but the text would be lost alike.
 *
 * <p>Round one paragraph, several paragraphs, one cell or a table of one cell a control has one value's place.
 *
 * <p>For docx4j's own use.
 *
 * @since 17.3.10
 */
public final class LinkedPlace {

	/** The parameters of an OpenDoPE tag which states structure: a control with one isn't content of its own. */
	private static final String[] STRUCTURE = { "od:condition", "od:repeat", "od:rptd", "od:RptPosCon", "od:component",
			"od:resultConditionFalse", "od:resultRepeatZero" };

	/** Rows outside a table, cells, tables, and paragraphs or altChunks beside them, not looking inside a cell. */
	private int rows, cells, tables, others;
	private final boolean controls, onlyAControl;
	/** Whether a cell holds a table. */
	private boolean nestedTable;

	private LinkedPlace(List<Object> content) {
		count(content, false);
		controls = holdsControl(content);
		Object first = first(content);
		onlyAControl = (first instanceof SdtBlock || first instanceof CTSdtRow || first instanceof CTSdtCell) && rows + cells + tables == 0
				&& directParagraphs(content) == 0;
	}

	/**
	 * Whether a control is linked to a value, by a {@code w:dataBinding}, a {@code w15:dataBinding} or an OpenDoPE tag alone, and
	 * stands round more than one value's place. One its tag links to XHTML or a Word document may take the place of
	 * anything but a table row (or, with a {@code w:dataBinding} too, which Word acts on, several cells).
	 */
	public static boolean holdsMoreThanOneValue(SdtElement sdt) {
		if (!isLinkedToAValue(sdt)) return false;
		LinkedPlace p = new LinkedPlace(sdt.getSdtContent().getContent());
		if (sdt instanceof CTSdtRow) return true;
		if (isRichByTag(tag(sdt))) return p.rows > 0 || (p.cells > 1 && p.tables == 0 && sdt.getSdtPr().getDataBinding() != null);
		return p.controls || p.onlyAControl || p.nestedTable || p.rows > 0 || p.cells > 1 || (p.tables > 0 && (p.cells != 1 || p.others > 0));
	}

	/** Whether a control holds other controls, those which only state OpenDoPE structure aside, or nothing but a control. */
	public static boolean holdsControls(SdtElement sdt) {
		if (sdt.getSdtContent() == null) return false;
		LinkedPlace p = new LinkedPlace(sdt.getSdtContent().getContent());
		return p.controls || p.onlyAControl;
	}

	/** Whether a control holds nothing but another: Word's repair then leaves the inner one, where otherwise it leaves the outer. */
	public static boolean holdsOnlyAControl(SdtElement sdt) {
		return sdt.getSdtContent() != null && new LinkedPlace(sdt.getSdtContent().getContent()).onlyAControl;
	}

	/** Not a repeating section, which stands round rows by design, nor an od:RptPosCon, whose link is a condition on position. */
	private static boolean isLinkedToAValue(SdtElement sdt) {
		SdtPr sdtPr = sdt.getSdtPr();
		if (sdtPr == null || sdt.getSdtContent() == null) return false;
		String tag = tag(sdt);
		if (tag.contains(OpenDoPEHandler.BINDING_ROLE_RPT_POS_CON)) return false;
		if (sdtPr.getDataBinding() == null) return tag.contains(OpenDoPEHandler.BINDING_ROLE_XPATH) && !isStructure(tag) && !tag.contains("od:Handler=picture");
		for (Object o : sdtPr.getRPrOrAliasOrLock()) {
			if (o instanceof JAXBElement) {
				String name = ((JAXBElement<?>) o).getName().getLocalPart();
				if (name.equals("repeatingSection") || name.equals("repeatingSectionItem")) return false;
			}
		}
		return true;
	}

	/** Whether a tag links its control to XHTML or to a Word document. */
	static boolean isRichByTag(String tag) {
		return tag != null && (tag.contains("od:ContentType=application/xhtml+xml") || tag.contains("od:progid=Word.Document"));
	}

	/** Whether a tag states OpenDoPE structure, and no value. */
	public static boolean isStructure(String tag) {
		if (tag == null) return false;
		for (String s : STRUCTURE) if (tag.contains(s)) return true;
		return false;
	}

	private static String tag(SdtElement sdt) {
		SdtPr pr = sdt.getSdtPr();
		return pr == null || pr.getTag() == null || pr.getTag().getVal() == null ? "" : pr.getTag().getVal();
	}

	private void count(List<Object> content, boolean inTable) {
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof Tr) {
				if (!inTable) rows++;
				count(((Tr) v).getContent(), true);
			} else if (v instanceof Tc) {
				cells++;
				nestedTable |= holdsTable(((Tc) v).getContent());
			} else if (v instanceof Tbl) {
				tables++;
				count(((Tbl) v).getContent(), true);
			} else if (v instanceof P || v instanceof CTAltChunk) {
				others++;
			} else if (v instanceof SdtElement) {
				if (((SdtElement) v).getSdtContent() != null) count(((SdtElement) v).getSdtContent().getContent(), inTable);
			} else if (v instanceof AlternateContent) {
				// its branches are versions of one thing: the one with most counts
				int[] before = { rows, cells, tables, others }, most = before.clone();
				for (List<Object> branch : branches((AlternateContent) v)) {
					rows = before[0]; cells = before[1]; tables = before[2]; others = before[3];
					count(branch, inTable);
					most[0] = Math.max(most[0], rows);
					most[1] = Math.max(most[1], cells);
					most[2] = Math.max(most[2], tables);
					most[3] = Math.max(most[3], others);
				}
				rows = most[0]; cells = most[1]; tables = most[2]; others = most[3];
			}
		}
	}

	private static boolean holdsTable(List<Object> content) {
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof Tbl) return true;
			if (v instanceof SdtElement && ((SdtElement) v).getSdtContent() != null && holdsTable(((SdtElement) v).getSdtContent().getContent())) return true;
			if (v instanceof AlternateContent) {
				for (List<Object> branch : branches((AlternateContent) v)) if (holdsTable(branch)) return true;
			}
		}
		return false;
	}

	private static List<List<Object>> branches(AlternateContent ac) {
		List<List<Object>> branches = new ArrayList<List<Object>>();
		for (AlternateContent.Choice c : ac.getChoice()) branches.add(c.getAny());
		if (ac.getFallback() != null) branches.add(ac.getFallback().getAny());
		return branches;
	}

	private static int directParagraphs(List<Object> content) {
		int n = 0;
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (v instanceof P || v instanceof CTAltChunk || v instanceof AlternateContent) n++;
		}
		return n;
	}

	/** The first paragraph, table, row, cell or control of a control's content, past any bookmark or other marker; null where there is none. */
	private static Object first(List<Object> content) {
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			if (isPlace(v)) return v;
		}
		return null;
	}

	/** Whether an object is a block, a row, a cell, a control round one, or an mc:AlternateContent. */
	static boolean isPlace(Object v) {
		return v instanceof P || v instanceof Tbl || v instanceof Tr || v instanceof Tc || v instanceof SdtBlock || v instanceof CTSdtRow
				|| v instanceof CTSdtCell || v instanceof AlternateContent;
	}

	/** Whether there is a control anywhere in the content but those which only state OpenDoPE structure. */
	private static boolean holdsControl(List<Object> content) {
		final boolean[] found = new boolean[1];
		CallbackImpl finder = new CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof SdtElement && !isStructure(tag((SdtElement) o))) found[0] = true;
				return null;
			}

			@Override
			public boolean shouldTraverse(Object o) {
				return !found[0];
			}
		};
		new TraversalUtil(content, finder, McMode.ALL);
		return found[0];
	}
}
