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
import org.docx4j.model.revisions.AuthorInks;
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
 * it was, with no mark, unless the marks are drawn by author ({@link Options}, CR-100 phase 7).  Bookmarks, range markers and content controls inside a revision stay, in place.</p>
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

	/**
	 * The ids of the markers written where a change bar's lines are found ({@link Options#markers}), this or greater:
	 * a {@code w:bookmarkEnd} before and another after what a revision held (an even id the start, the next odd one
	 * the end), or an end alone at the end of a paragraph whose mark is revised.  A bookmark's end, because the
	 * conversion's rules already take one for nothing: a paragraph holding only such ends is as empty, and as much
	 * only-a-page-break, as it was (a {@code w:commentRangeStart}, the markers' first form, was content to the section
	 * wrappers: gate x766).  No bookmark has such an id, and no start names it.
	 */
	public static final int MARKER_ID_BASE = 0x40000000;

	/**
	 * The ids of the markers at the start and the end of a paragraph that holds a change's marker, this or greater:
	 * they say which lines are the paragraph's first and last, whose bars take in the paragraph's space before and
	 * after.
	 */
	public static final int PARAGRAPH_MARKER_ID_BASE = 0x60000000;

	/**
	 * How this conversion draws its tracked changes (docx4j CR-100 phase 7).  With none, as every release drew them:
	 * insertions blue and underlined, deletions red and struck through, moves unmarked, no markers.
	 *
	 * @since 17.3.9
	 */
	public static final class Options {

		/** Each author's ink, where the marks are drawn "by author" as Word prints them; null for the fixed colours. */
		public AuthorInks inks;

		/**
		 * Moved text in its author's ink (Word for Mac draws a move in the colour its insertions take); else Word for
		 * Windows' green, whoever moved it.  Read only where {@link #inks} is set.
		 */
		public boolean movesInAuthorInk;

		/** Whether each change's place is marked, for the bars beside its lines. */
		public boolean markers;

		/** Whether a formatting change (a run's {@code w:rPrChange}, a paragraph's {@code w:pPrChange}) is marked too:
		 *  Word for Mac draws a bar beside one, Word for Windows none. */
		public boolean formattingMarkers;

		private int next = MARKER_ID_BASE;
		private int nextParagraph = PARAGRAPH_MARKER_ID_BASE;

		/** The options the conversion's features ask for, or null where they ask for none. */
		public static Options of(java.util.Set<String> features, WordprocessingMLPackage wmlPackage) {
			if (features == null) return null;
			boolean byAuthor = features.contains(org.docx4j.convert.out.ConversionFeatures.PP_FO_REVISIONS_BY_AUTHOR);
			boolean markers = features.contains(org.docx4j.convert.out.ConversionFeatures.PP_FO_CHANGE_BAR_MARKERS);
			if (!byAuthor && !markers) return null;
			boolean mac = features.contains(org.docx4j.convert.out.ConversionFeatures.PP_FO_REVISIONS_AS_WORD_FOR_MAC);
			Options o = new Options();
			if (byAuthor) o.inks = AuthorInks.of(wmlPackage);
			o.movesInAuthorInk = mac;
			o.markers = markers;
			o.formattingMarkers = markers && mac;
			return o;
		}
	}

	private enum Revision { NONE, INSERTED, DELETED, MOVED_FROM, MOVED_TO }

	/** A revision and who made it. */
	private static final class State {
		static final State NONE = new State(Revision.NONE, null);
		final Revision revision;
		final String author;
		State(Revision revision, String author) {
			this.revision = revision;
			this.author = author;
		}
	}

	/** A revision nested deeper than this is left as it is (none is, in a document Word wrote) */
	private static final int MAX_DEPTH = 32;

	public static void process(WordprocessingMLPackage wmlPackage) {
		process(wmlPackage, (Options) null);
	}

	/**
	 * As {@link #process(WordprocessingMLPackage)}, drawn and marked as {@code options} ask.
	 *
	 * @since 17.3.9
	 */
	public static void process(WordprocessingMLPackage wmlPackage, final Options options) {
		final int[] count = new int[1];
		// CR-021: ALL - rewrites the exporter's copy, so the revisions go in every branch
		TraversalUtil.visit(wmlPackage, false, new TraversalUtilVisitor<P>() {
			@Override
			public void apply(P p) {
				count[0] += process(p, options);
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
		return process(p, null);
	}

	/**
	 * As {@link #process(P)}, drawn and marked as {@code options} ask.
	 *
	 * @since 17.3.9
	 */
	public static int process(P p, Options options) {
		if (p == null) return 0;
		int marked = options == null ? 0 : options.next;
		int n = unwrap(p.getContent(), p, State.NONE, 0, options);
		if (options != null && options.markers) {
			markParagraph(p, options);
			if (options.next != marked) {
				// the paragraph's own extent, for its first and last lines
				int id = options.nextParagraph++;
				Object start = marker(true, id), end = marker(false, id);
				((Child) XmlUtils.unwrap(start)).setParent(p);
				((Child) XmlUtils.unwrap(end)).setParent(p);
				p.getContent().add(0, start);
				p.getContent().add(endOfText(p), end);
				keepMarkersWithText(p.getContent());
			}
		}
		return n;
	}

	private static int unwrap(List<Object> content, Object container, State state, int depth, Options options) {
		if (content == null || depth > MAX_DEPTH) return 0;
		int n = 0;
		for (int i = 0; i < content.size(); i++) {
			Object o = content.get(i);
			Object v = XmlUtils.unwrap(o);
			List<Object> held = heldBy(v);
			if (held != null) {
				// what it holds, its own revisions gone first, in its place
				List<Object> items = new ArrayList<Object>(held);
				n += 1 + unwrap(items, container, within(state, stateOf(o, v)), depth + 1, options);
				if (options != null && options.markers && state.revision == Revision.NONE) {
					// the outermost revision's place, for the bar beside its lines
					int id = options.next++;
					items.add(0, marker(true, id));
					items.add(marker(false, id));
				}
				content.remove(i);
				content.addAll(i, items);
				for (Object item : items) {
					Object iv = XmlUtils.unwrap(item);
					if (iv instanceof Child) ((Child) iv).setParent(container);
				}
				i += items.size() - 1;
			} else if (v instanceof R) {
				fieldCodeOf((R) v);
				mark((R) v, state, options);
				if (options != null && options.formattingMarkers && state.revision == Revision.NONE
						&& ((R) v).getRPr() != null && ((R) v).getRPr().getRPrChange() != null) {
					int id = options.next++;
					Object start = marker(true, id), end = marker(false, id);
					((Child) XmlUtils.unwrap(start)).setParent(container);
					((Child) XmlUtils.unwrap(end)).setParent(container);
					content.add(i, start);
					content.add(i + 2, end);
					i += 2;
				}
			} else if (v instanceof SdtRun) {
				if (((SdtRun) v).getSdtContent() != null) {
					n += unwrap(((SdtRun) v).getSdtContent().getContent(), ((SdtRun) v).getSdtContent(), state, depth + 1,
							options);
				}
			} else if (v instanceof ContentAccessor) {
				// a hyperlink, a simple field, a smart tag, custom XML
				n += unwrap(((ContentAccessor) v).getContent(), v, state, depth + 1, options);
			}
		}
		return n;
	}

	/**
	 * A marker of a change's place: the start or the end of the range {@code id} (a number from
	 * {@link #MARKER_ID_BASE} or from {@link #PARAGRAPH_MARKER_ID_BASE}), as a {@code w:bookmarkEnd} whose id is
	 * {@link #markerId}.
	 */
	private static Object marker(boolean start, int id) {
		org.docx4j.wml.CTMarkupRange m = Context.getWmlObjectFactory().createCTMarkupRange();
		m.setId(java.math.BigInteger.valueOf(markerId(start, id)));
		return Context.getWmlObjectFactory().createPBookmarkEnd(m);
	}

	/** The id of the start (even) or end (odd) marker of range {@code id}. */
	static int markerId(boolean start, int id) {
		int base = id >= PARAGRAPH_MARKER_ID_BASE ? PARAGRAPH_MARKER_ID_BASE : MARKER_ID_BASE;
		return base + 2 * (id - base) + (start ? 0 : 1);
	}

	/**
	 * Whether the object (as it is in a paragraph's content, or unwrapped) is one of this step's markers: a
	 * {@code w:bookmarkEnd} with an id from {@link #MARKER_ID_BASE}.
	 */
	public static boolean isMarker(Object o) {
		if (o instanceof JAXBElement && !"bookmarkEnd".equals(((JAXBElement<?>) o).getName().getLocalPart())) return false;
		Object v = XmlUtils.unwrap(o);
		if (v == null || v.getClass() != org.docx4j.wml.CTMarkupRange.class) return false;
		java.math.BigInteger id = ((org.docx4j.wml.CTMarkupRange) v).getId();
		return id != null && id.bitLength() < 32 && id.intValue() >= MARKER_ID_BASE;
	}

	/**
	 * The paragraph's own changes marked, for their bars: a mark inserted, deleted or moved (Word draws the bar beside
	 * the paragraph's last line: gold-n11's marks M5 and M6, bars B9 and B10), by an end marker after its content; a
	 * paragraph in an inserted or deleted row, or in an inserted, deleted or merged cell, whole; and, where formatting
	 * changes are marked, one whose {@code w:pPr} holds a {@code w:pPrChange}, whole.
	 */
	private static void markParagraph(P p, Options options) {
		boolean whole = false, mark = false;
		org.docx4j.wml.PPr pPr = p.getPPr();
		if (pPr != null) {
			org.docx4j.wml.ParaRPr m = pPr.getRPr();
			mark = m != null && (m.getIns() != null || m.getDel() != null || m.getMoveFrom() != null || m.getMoveTo() != null);
			whole = options.formattingMarkers && pPr.getPPrChange() != null;
		}
		Object parent = p.getParent();
		if (parent instanceof org.docx4j.wml.Tc) {
			org.docx4j.wml.Tc tc = (org.docx4j.wml.Tc) parent;
			org.docx4j.wml.TcPr tcPr = tc.getTcPr();
			if (tcPr != null && (tcPr.getCellIns() != null || tcPr.getCellDel() != null || tcPr.getCellMerge() != null)) {
				whole = true;
			}
			if (tc.getParent() instanceof org.docx4j.wml.Tr) {
				org.docx4j.wml.TrPr trPr = ((org.docx4j.wml.Tr) tc.getParent()).getTrPr();
				if (trPr != null && (trPr.getIns() != null || trPr.getDel() != null)) whole = true;
			}
		}
		if (!whole && !mark) return;
		int id = options.next++;
		if (whole) {
			Object start = marker(true, id);
			((Child) XmlUtils.unwrap(start)).setParent(p);
			p.getContent().add(0, start);
		}
		Object end = marker(false, id);
		((Child) XmlUtils.unwrap(end)).setParent(p);
		p.getContent().add(endOfText(p), end);
	}

	/**
	 * Where a marker of the paragraph's end goes: after its content, but before a page or column break that closes
	 * it.  The break's step ({@link PageBreak}) moves what follows a break to a block of its own, and a marker alone
	 * there would be a line the paragraph doesn't have.
	 */
	private static int endOfText(P p) {
		List<Object> content = p.getContent();
		int at = content.size();
		for (int i = content.size(); i > 0; i--) {
			Object v = XmlUtils.unwrap(content.get(i - 1));
			if (v instanceof R && onlyBreaks((R) v)) {
				at = i - 1;
				continue;
			}
			if (isMarker(content.get(i - 1))) continue; // one of ours
			break;
		}
		return at;
	}

	/**
	 * No marker left alone beyond a break: the markers after the paragraph's last break, where nothing else follows
	 * it, go before the break (the run of breaks that closes the paragraph), and those before its first break, where
	 * nothing else precedes it, go after.  An insertion or deletion that holds the paragraph's closing page break has
	 * its end marker after the break, and the break's step ({@link PageBreak}) would make that marker a block of its
	 * own on the next page: a line the paragraph doesn't have (gate x766: the ndb's 8545b37ca3 and 58d11506a5, a page
	 * more).
	 */
	private static void keepMarkersWithText(List<Object> content) {
		// the tail: the markers and breaks that close the paragraph, the markers first
		int from = content.size();
		boolean breaks = false;
		while (from > 0 && (isMarker(content.get(from - 1)) || isBreakRun(content.get(from - 1)))) {
			breaks |= isBreakRun(content.get(from - 1));
			from--;
		}
		if (breaks) reorder(content, from, content.size(), true);
		if (from == 0) return; // nothing but markers and breaks
		// the head: the markers and breaks that open it, the breaks first
		int to = 0;
		breaks = false;
		while (to < content.size() && (isMarker(content.get(to)) || isBreakRun(content.get(to)))) {
			breaks |= isBreakRun(content.get(to));
			to++;
		}
		if (breaks) reorder(content, 0, to, false);
	}

	/** The stretch's markers and its other items, each kind in its order: the markers first, or last. */
	private static void reorder(List<Object> content, int from, int to, boolean markersFirst) {
		List<Object> markers = new ArrayList<Object>(), others = new ArrayList<Object>();
		for (Object o : content.subList(from, to)) (isMarker(o) ? markers : others).add(o);
		List<Object> ordered = new ArrayList<Object>(markersFirst ? markers : others);
		ordered.addAll(markersFirst ? others : markers);
		for (int i = 0; i < ordered.size(); i++) content.set(from + i, ordered.get(i));
	}

	private static boolean isBreakRun(Object o) {
		Object v = XmlUtils.unwrap(o);
		return v instanceof R && onlyBreaks((R) v);
	}

	/** Whether the run holds a page or column break and nothing drawn. */
	private static boolean onlyBreaks(R r) {
		boolean found = false;
		for (Object c : r.getContent()) {
			Object v = XmlUtils.unwrap(c);
			if (v instanceof org.docx4j.wml.Br && (((org.docx4j.wml.Br) v).getType() == org.docx4j.wml.STBrType.PAGE
					|| ((org.docx4j.wml.Br) v).getType() == org.docx4j.wml.STBrType.COLUMN)) {
				found = true;
			} else if (!(v instanceof org.docx4j.wml.R.LastRenderedPageBreak)) {
				return false;
			}
		}
		return found;
	}

	/** What a revision element holds; null for anything else */
	private static List<Object> heldBy(Object v) {
		if (v instanceof RunIns) return ((RunIns) v).getCustomXmlOrSmartTagOrSdt();
		if (v instanceof RunDel) return ((RunDel) v).getCustomXmlOrSmartTagOrSdt();
		if (v instanceof RunTrackChange) return ((RunTrackChange) v).getAccOrBarOrBox();
		return null;
	}

	private static State stateOf(Object o, Object v) {
		String author = v instanceof org.docx4j.wml.CTTrackChange ? ((org.docx4j.wml.CTTrackChange) v).getAuthor() : null;
		if (v instanceof RunIns) return new State(Revision.INSERTED, author);
		if (v instanceof RunDel) return new State(Revision.DELETED, author);
		String name = o instanceof JAXBElement ? ((JAXBElement<?>) o).getName().getLocalPart() : null;
		if ("ins".equals(name)) return new State(Revision.INSERTED, author);
		if ("del".equals(name)) return new State(Revision.DELETED, author);
		if ("moveFrom".equals(name)) return new State(Revision.MOVED_FROM, author);
		if ("moveTo".equals(name)) return new State(Revision.MOVED_TO, author);
		return State.NONE;
	}

	/** A revision inside another: deleted wins (text inserted by one author and deleted by the next is struck) */
	private static State within(State outer, State inner) {
		if (outer.revision == Revision.DELETED) return outer;
		if (inner.revision == Revision.DELETED) return inner;
		return inner.revision == Revision.NONE ? outer : inner;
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

	/**
	 * The run drawn as its revision.  With the fixed colours, as before: an insertion blue and underlined, a deletion
	 * red and struck through, a move as it was.  By author, as Word prints them (gold-n11's marks): an insertion in
	 * its author's ink, underlined once (a run already underlined keeps its own line, a run's own colour gives way); a
	 * deletion in its author's ink, struck through once; text moved away struck through twice and text moved in
	 * underlined twice, in Word for Windows' green whoever moved them, or their author's ink.
	 */
	private static void mark(R r, State state, Options options) {
		Revision revision = state.revision;
		if (revision == Revision.NONE) return;
		AuthorInks inks = options == null ? null : options.inks;
		boolean moved = revision == Revision.MOVED_FROM || revision == Revision.MOVED_TO;
		if (moved && inks == null) return; // drawn as it was, with no mark
		RPr rPr = r.getRPr();
		if (rPr == null) {
			rPr = Context.getWmlObjectFactory().createRPr();
			r.setRPr(rPr);
			rPr.setParent(r);
		}
		Color color = Context.getWmlObjectFactory().createColor();
		if (inks == null) {
			color.setVal(revision == Revision.INSERTED ? INSERTED_COLOR : DELETED_COLOR);
		} else if (moved && !options.movesInAuthorInk) {
			color.setVal(String.format("%06X", AuthorInks.MOVED));
		} else {
			color.setVal(inks.hex(state.author));
		}
		rPr.setColor(color);
		if (revision == Revision.INSERTED) {
			if (rPr.getU() == null || rPr.getU().getVal() == null || rPr.getU().getVal() == UnderlineEnumeration.NONE) {
				U u = Context.getWmlObjectFactory().createU();
				u.setVal(UnderlineEnumeration.SINGLE);
				rPr.setU(u);
			}
		} else if (revision == Revision.DELETED) {
			rPr.setStrike(new BooleanDefaultTrue());
		} else if (revision == Revision.MOVED_FROM) {
			rPr.setStrike(null);
			rPr.setDstrike(new BooleanDefaultTrue());
		} else {
			U u = Context.getWmlObjectFactory().createU();
			u.setVal(UnderlineEnumeration.DOUBLE);
			rPr.setU(u);
		}
	}
}
