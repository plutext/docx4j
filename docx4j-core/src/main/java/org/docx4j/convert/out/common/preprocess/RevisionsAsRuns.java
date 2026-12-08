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
package org.docx4j.convert.out.common.preprocess;

import java.util.ArrayList;
import java.util.List;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McMode;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.TraversalUtilVisitor;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.Color;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RunDel;
import org.docx4j.wml.RunIns;
import org.docx4j.wml.RunTrackChange;
import org.docx4j.wml.SdtRun;
import org.docx4j.wml.Text;
import org.docx4j.wml.U;
import org.docx4j.wml.UnderlineEnumeration;
import org.jvnet.jaxb.lang.Child;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A paragraph's revisions as plain runs, for a conversion which draws the document with its markup inline: in the
 * export's working copy each {@code w:ins}, {@code w:del}, {@code w:moveFrom} and {@code w:moveTo} in a paragraph
 * is replaced by what it holds, an inserted run marked by its formatting (blue, underlined) and a deleted one by
 * its (red, struck through), which is how the exporters drew them.
 *
 * <p>The revision elements ({@link RunIns}, {@link RunDel}, {@link RunTrackChange}) are not
 * {@link ContentAccessor}s, and the code which reads a paragraph reads its runs, hyperlinks, fields and content
 * controls: so what a revision held was drawn but not read.  Measured on a cut of Word compare documents (40
 * documents, 26 of them compares; about 810 unmatched lines and 3 pages in 12 documents):</p>
 * <ul>
 * <li>a field inside a revision, or one whose begin, instruction and result are in several, was never combined
 * ({@link FieldsCombiner} reads the paragraph's own runs), so its stored result was printed where Word prints
 * the page number, the page of a bookmark, a heading's text: {@code PAGE} in {@code w:ins}, and in
 * {@code w:del} with {@code w:delInstrText}, which Word prints live and struck through; {@code PAGEREF} and
 * {@code STYLEREF} in a compare's contents and running headers;</li>
 * <li>a tab inside a revision was in no leaf index
 * ({@link org.docx4j.convert.out.common.XsltCommonFunctions#paragraphLeaves}), so a contents line's first tab
 * drew the dot leader;</li>
 * <li>a page break inside a revision was not moved to its block ({@link PageBreak}) and FOP ignores one in an
 * inline: Word breaks the page there;</li>
 * <li>a line break inside {@code w:ins} was a block in an inline in an inline, which cost a line of the font's
 * height (pitch 28.97pt against Word's 17.07pt).</li>
 * </ul>
 *
 * <p>A deleted {@code PAGE} field's {@code w:delInstrText} becomes {@code w:instrText}, so that the field is read
 * as one (its result stays {@code w:delText}); any other deleted field prints its stored result, as in Word.
 * Deleted wins where a run is both inserted and deleted.  Moved text is drawn as
 * it was, with no mark.  Bookmarks, range markers and content controls inside a revision stay, in place.</p>
 *
 * <p>For the export's copy only ({@code PP_COMMON_DEEP_COPY}): it rewrites the paragraphs.  Not run where the
 * tracked changes are accepted or rejected for the conversion, which leaves no revision.  The numbering of a
 * paragraph whose mark is inserted, deleted or moved is not this step's: the mark's revision is in its
 * {@code w:pPr}, which is left as it is.</p>
 *
 * @since 17.3.9
 */
public class RevisionsAsRuns {

	private static Logger log = LoggerFactory.getLogger(RevisionsAsRuns.class);

	/** The colour an inserted run is drawn in, as the exporters drew a {@code w:ins}: blue */
	public static final String INSERTED_COLOR = "0000FF";

	/** The colour a deleted run is drawn in, as the exporters drew a {@code w:delText}: red */
	public static final String DELETED_COLOR = "FF0000";

	private enum Revision { NONE, INSERTED, DELETED }

	/** A revision nested deeper than this is left as it is (none is, in a document Word wrote) */
	private static final int MAX_DEPTH = 32;

	public static void process(WordprocessingMLPackage wmlPackage) {
		final int[] count = new int[1];
		// CR-021: ALL - rewrites the exporter's copy, so the revisions go in every branch
		TraversalUtil.visit(wmlPackage, false, new TraversalUtilVisitor<P>() {
			@Override
			public void apply(P p) {
				count[0] += process(p);
			}
		}, McMode.ALL);
		if (log.isDebugEnabled()) log.debug(count[0] + " revisions written as runs");
	}

	/**
	 * Replaces the paragraph's revisions by their runs.
	 *
	 * @return how many revision elements went
	 */
	public static int process(P p) {
		if (p == null) return 0;
		return unwrap(p.getContent(), p, Revision.NONE, 0);
	}

	private static int unwrap(List<Object> content, Object container, Revision revision, int depth) {
		if (content == null || depth > MAX_DEPTH) return 0;
		int n = 0;
		for (int i = 0; i < content.size(); i++) {
			Object o = content.get(i);
			Object v = XmlUtils.unwrap(o);
			List<Object> held = heldBy(v);
			if (held != null) {
				// what it holds, its own revisions gone first, in its place
				List<Object> items = new ArrayList<Object>(held);
				n += 1 + unwrap(items, container, within(revision, revisionOf(o, v)), depth + 1);
				content.remove(i);
				content.addAll(i, items);
				for (Object item : items) {
					Object iv = XmlUtils.unwrap(item);
					if (iv instanceof Child) ((Child) iv).setParent(container);
				}
				i += items.size() - 1;
			} else if (v instanceof R) {
				fieldCodeOf((R) v);
				mark((R) v, revision);
			} else if (v instanceof SdtRun) {
				if (((SdtRun) v).getSdtContent() != null) {
					n += unwrap(((SdtRun) v).getSdtContent().getContent(), ((SdtRun) v).getSdtContent(), revision, depth + 1);
				}
			} else if (v instanceof ContentAccessor) {
				// a hyperlink, a simple field, a smart tag, custom XML
				n += unwrap(((ContentAccessor) v).getContent(), v, revision, depth + 1);
			}
		}
		return n;
	}

	/** What a revision element holds; null for anything else */
	private static List<Object> heldBy(Object v) {
		if (v instanceof RunIns) return ((RunIns) v).getCustomXmlOrSmartTagOrSdt();
		if (v instanceof RunDel) return ((RunDel) v).getCustomXmlOrSmartTagOrSdt();
		if (v instanceof RunTrackChange) return ((RunTrackChange) v).getAccOrBarOrBox();
		return null;
	}

	private static Revision revisionOf(Object o, Object v) {
		if (v instanceof RunIns) return Revision.INSERTED;
		if (v instanceof RunDel) return Revision.DELETED;
		String name = o instanceof JAXBElement ? ((JAXBElement<?>) o).getName().getLocalPart() : null;
		if ("ins".equals(name)) return Revision.INSERTED;
		if ("del".equals(name)) return Revision.DELETED;
		return Revision.NONE; // moved from, moved to: drawn as it was, with no mark
	}

	/** A revision inside another: deleted wins (text inserted by one author and deleted by the next is struck) */
	private static Revision within(Revision outer, Revision inner) {
		if (outer == Revision.DELETED || inner == Revision.DELETED) return Revision.DELETED;
		return inner == Revision.NONE ? outer : inner;
	}

	/**
	 * A deleted {@code PAGE} field's code is a code: {@code w:delInstrText} as {@code w:instrText}, which the
	 * fields' readers read, so that the field is the live one Word prints.  Any other deleted field keeps
	 * {@code w:delInstrText}, is combined by nothing, and prints its stored result, as Word does: measured (probe
	 * markup-field-in-revision, Word 16.0.20326.20318, markup inline), a deleted {@code PAGE} prints each page's
	 * number, a deleted {@code PAGEREF} its stored result (99 for the bookmark's page 3, which the live and the
	 * inserted one print), a deleted {@code DOCPROPERTY} its stored result as a live one does.
	 */
	private static void fieldCodeOf(R r) {
		List<Object> content = r.getContent();
		for (int i = 0; i < content.size(); i++) {
			Object c = content.get(i);
			if (c instanceof JAXBElement && "delInstrText".equals(((JAXBElement<?>) c).getName().getLocalPart())
					&& ((JAXBElement<?>) c).getValue() instanceof Text
					&& isPageField(((Text) ((JAXBElement<?>) c).getValue()).getValue())) {
				content.set(i, Context.getWmlObjectFactory().createRInstrText((Text) ((JAXBElement<?>) c).getValue()));
			}
		}
	}

	/** Whether the code, whole in its run, names the PAGE field */
	private static boolean isPageField(String code) {
		if (code == null) return false;
		String[] words = code.trim().split("\\s+", 2);
		return "PAGE".equalsIgnoreCase(words[0]);
	}

	private static void mark(R r, Revision revision) {
		if (revision == Revision.NONE) return;
		RPr rPr = r.getRPr();
		if (rPr == null) {
			rPr = Context.getWmlObjectFactory().createRPr();
			r.setRPr(rPr);
			rPr.setParent(r);
		}
		Color color = Context.getWmlObjectFactory().createColor();
		color.setVal(revision == Revision.INSERTED ? INSERTED_COLOR : DELETED_COLOR);
		rPr.setColor(color);
		if (revision == Revision.INSERTED) {
			if (rPr.getU() == null || rPr.getU().getVal() == null || rPr.getU().getVal() == UnderlineEnumeration.NONE) {
				U u = Context.getWmlObjectFactory().createU();
				u.setVal(UnderlineEnumeration.SINGLE);
				rPr.setU(u);
			}
		} else {
			rPr.setStrike(new BooleanDefaultTrue());
		}
	}
}
