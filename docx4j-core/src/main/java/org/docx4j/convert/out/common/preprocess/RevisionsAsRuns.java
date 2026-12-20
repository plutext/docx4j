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
import org.docx4j.math.CTOMath;
import org.docx4j.math.CTOMathPara;
import org.docx4j.model.revisions.AuthorInks;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.utils.TraversalUtilVisitor;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.Color;
import org.docx4j.wml.CTTrackChange;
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
 * the page number, the page of a bookmark, a heading's text: {@code PAGE} in {@code w:ins}, and in a footer's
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
 * <p>In a header or footer a deleted {@code PAGE} or {@code NUMPAGES} field's {@code w:delInstrText} becomes
 * {@code w:instrText}, so that the field is read as one (its result stays {@code w:delText}); any other deleted
 * field, and every deleted field in the body, prints its stored result, as in Word ({@link #fieldCodeOf}).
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

		/** What resolves a run's formatting through its styles: for a page field's look in a revision ({@link #ownLook}) */
		public org.docx4j.model.PropertyResolver resolver;

		/**
		 * Moved text in its author's ink; else Word's green, whoever moved it, which both Words draw (Windows, gold-n11;
		 * the Mac, the neurotic bench's Word for Mac PDFs: all 13 of its tracked documents with moves draw them in
		 * 2C6234).  Off for both targets since 17.3.9's bench reading: a Word for Mac 16.115.3 which drew every mark in
		 * one colour had suggested the author's ink.  Read only where {@link #inks} is set.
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
			o.movesInAuthorInk = false;
			o.markers = markers;
			o.formattingMarkers = markers && mac;
			if (wmlPackage != null && wmlPackage.getMainDocumentPart() != null) {
				try {
					o.resolver = wmlPackage.getMainDocumentPart().getPropertyResolver();
				} catch (org.docx4j.openpackaging.exceptions.Docx4JException e) {
					log.debug("No property resolver for the PAGE fields' look in revisions: " + e);
				}
			}
			return o;
		}
	}

	private enum Revision { NONE, INSERTED, DELETED, MOVED_FROM, MOVED_TO }

	/** A revision and who made it. */
	private static final class State {
		static final State NONE = new State(Revision.NONE, null);
		final Revision revision;
		final String author;
		final CTTrackChange change;
		State(Revision revision, String author) {
			this(revision, author, null);
		}
		State(Revision revision, String author, CTTrackChange change) {
			this.revision = revision;
			this.author = author;
			this.change = change;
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
		final java.util.Set<P> headerFooter = headerFooterParagraphs(wmlPackage);
		// CR-021: ALL - rewrites the exporter's copy, so the revisions go in every branch
		TraversalUtil.visit(wmlPackage, false, new TraversalUtilVisitor<P>() {
			@Override
			public void apply(P p) {
				count[0] += process(p, options, headerFooter.contains(p));
			}
		}, McMode.ALL);
		if (log.isDebugEnabled()) log.debug(count[0] + " revisions written as runs");
	}

	/** The paragraphs of the package's header and footer parts, where Word evaluates a deleted PAGE or NUMPAGES */
	private static java.util.Set<P> headerFooterParagraphs(WordprocessingMLPackage wmlPackage) {
		final java.util.Set<P> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<P, Boolean>());
		if (wmlPackage == null || wmlPackage.getParts() == null) return out;
		for (org.docx4j.openpackaging.parts.Part part : wmlPackage.getParts().getParts().values()) {
			if (!(part instanceof org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart
					|| part instanceof org.docx4j.openpackaging.parts.WordprocessingML.FooterPart)) continue;
			Object root;
			try {
				root = ((org.docx4j.openpackaging.parts.JaxbXmlPart<?>) part).getJaxbElement();
			} catch (RuntimeException e) {
				log.debug(part.getPartName() + " not read for its paragraphs: " + e);
				continue;
			}
			if (root == null) continue;
			TraversalUtil.visit(root, new TraversalUtilVisitor<P>() {
				@Override
				public void apply(P p) {
					out.add(p);
				}
			}, McMode.ALL);
		}
		return out;
	}

	/** Whether the paragraph lies in a header or a footer, by its parents */
	private static boolean inHeaderOrFooter(P p) {
		Object o = p;
		for (int i = 0; i < 64 && o instanceof Child; i++) {
			o = ((Child) o).getParent();
			if (o instanceof org.docx4j.wml.Hdr || o instanceof org.docx4j.wml.Ftr) return true;
		}
		return false;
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
		return process(p, options, p != null && inHeaderOrFooter(p));
	}

	/**
	 * As {@link #process(P, Options)}, for a paragraph of a header or a footer, or not: there Word evaluates a deleted
	 * {@code PAGE} or {@code NUMPAGES} field ({@link #fieldCodeOf}).
	 *
	 * @since 17.3.9
	 */
	public static int process(P p, Options options, boolean headerFooter) {
		if (p == null) return 0;
		int marked = options == null ? 0 : options.next;
		// page fields in their own look where the changes are drawn as Word draws them; as before with no options
		java.util.Map<R, State> plain = options == null ? new java.util.IdentityHashMap<R, State>()
				: pageFieldRuns(p, headerFooter);
		int n = unwrap(p.getContent(), p, State.NONE, 0, options, plain, headerFooter);
		for (java.util.Map.Entry<R, State> e : plain.entrySet()) {
			if (e.getValue() != null) ownLook(e.getKey(), p, options, e.getValue());
		}
		markMark(p, options);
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

	private static int unwrap(List<Object> content, Object container, State state, int depth, Options options,
			java.util.Map<R, State> plain, boolean headerFooter) {
		if (content == null || depth > MAX_DEPTH) return 0;
		int n = 0;
		for (int i = 0; i < content.size(); i++) {
			Object o = content.get(i);
			Object v = XmlUtils.unwrap(o);
			List<Object> held = heldBy(v);
			if (held != null) {
				// what it holds, its own revisions gone first, in its place
				List<Object> items = new ArrayList<Object>(held);
				n += 1 + unwrap(items, container, within(state, stateOf(o, v)), depth + 1, options, plain, headerFooter);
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
				fieldCodeOf((R) v, headerFooter);
				if (!plain.containsKey(v)) mark((R) v, state, options);
				else if (state.revision != Revision.NONE) plain.put((R) v, state);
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
			} else if (v instanceof CTOMath || v instanceof CTOMathPara) {
				markMath(v, state);
			} else if (v instanceof SdtRun) {
				if (((SdtRun) v).getSdtContent() != null) {
					n += unwrap(((SdtRun) v).getSdtContent().getContent(), ((SdtRun) v).getSdtContent(), state, depth + 1,
							options, plain, headerFooter);
				}
			} else if (v instanceof ContentAccessor) {
				// a hyperlink, a simple field, a smart tag, custom XML
				n += unwrap(((ContentAccessor) v).getContent(), v, state, depth + 1, options, plain, headerFooter);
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
		String author = v instanceof CTTrackChange ? ((CTTrackChange) v).getAuthor() : null;
		CTTrackChange change = v instanceof CTTrackChange ? (CTTrackChange) v : null;
		if (v instanceof RunIns) return new State(Revision.INSERTED, author, change);
		if (v instanceof RunDel) return new State(Revision.DELETED, author, change);
		String name = o instanceof JAXBElement ? ((JAXBElement<?>) o).getName().getLocalPart() : null;
		if ("ins".equals(name)) return new State(Revision.INSERTED, author, change);
		if ("del".equals(name)) return new State(Revision.DELETED, author, change);
		if ("moveFrom".equals(name)) return new State(Revision.MOVED_FROM, author, change);
		if ("moveTo".equals(name)) return new State(Revision.MOVED_TO, author, change);
		return State.NONE;
	}

	/**
	 * An equation held by a revision is given a wrapper inside its {@code m:oMath} content, which
	 * {@link org.docx4j.convert.out.mathml.OmmlToMathML} reads as the enclosing revision.  A move
	 * keeps its own kind (a w:moveFrom or w:moveTo wrapper) rather than becoming a deletion or an
	 * insertion.  A paragraph-level wrapper holds the whole equation, which the FO writers read as
	 * a run; this keeps the revision on the equation itself.
	 */
	private static void markMath(Object v, State state) {
		if (state.revision == Revision.NONE) return;
		if (v instanceof CTOMath) {
			wrapMath((CTOMath) v, state);
		} else if (v instanceof CTOMathPara) {
			for (CTOMath oMath : ((CTOMathPara) v).getOMath()) {
				wrapMath(oMath, state);
			}
		}
	}

	private static void wrapMath(CTOMath oMath, State state) {
		List<Object> content = oMath.getEGOMathElements();
		if (content.isEmpty()) return;
		String author = state.author != null ? state.author
				: state.change != null ? state.change.getAuthor() : null;
		Object wrapper;
		List<Object> held;
		if (state.revision == Revision.MOVED_FROM || state.revision == Revision.MOVED_TO) {
			RunTrackChange move = Context.getWmlObjectFactory().createRunTrackChange();
			move.setAuthor(author);
			if (state.change != null) {
				move.setId(state.change.getId());
				move.setDate(state.change.getDate());
				move.setDateUtc(state.change.getDateUtc());
			}
			held = move.getAccOrBarOrBox();
			wrapper = state.revision == Revision.MOVED_FROM
					? Context.getWmlObjectFactory().createPMoveFrom(move)
					: Context.getWmlObjectFactory().createPMoveTo(move);
			if (move instanceof Child) ((Child) move).setParent(oMath);
		} else {
			boolean deleted = state.revision == Revision.DELETED;
			CTTrackChange change = deleted
					? Context.getWmlObjectFactory().createRunDel()
					: Context.getWmlObjectFactory().createRunIns();
			change.setAuthor(author);
			if (state.change != null) {
				change.setId(state.change.getId());
				change.setDate(state.change.getDate());
				change.setDateUtc(state.change.getDateUtc());
			}
			held = deleted
					? ((RunDel) change).getCustomXmlOrSmartTagOrSdt()
					: ((RunIns) change).getCustomXmlOrSmartTagOrSdt();
			wrapper = change;
		}
		List<Object> move = new ArrayList<Object>(content);
		content.clear();
		held.addAll(move);
		Object holder = wrapper instanceof JAXBElement ? ((JAXBElement<?>) wrapper).getValue() : wrapper;
		for (Object item : held) {
			Object iv = XmlUtils.unwrap(item);
			if (iv instanceof Child) ((Child) iv).setParent(holder);
		}
		if (wrapper instanceof Child) ((Child) wrapper).setParent(oMath);
		content.add(wrapper);
	}

	/**
	 * Whether a conversion with these preprocess features draws its tracked changes (this step runs), rather than
	 * accepting or rejecting them.
	 *
	 * @since 17.3.9
	 */
	public static boolean drawn(java.util.Set<String> features) {
		return features != null && features.contains(org.docx4j.convert.out.ConversionFeatures.PP_COMMON_REVISIONS_AS_RUNS)
				&& !features.contains(org.docx4j.convert.out.ConversionFeatures.PP_COMMON_ACCEPT_TRACKED_CHANGES)
				&& !features.contains(org.docx4j.convert.out.ConversionFeatures.PP_COMMON_REJECT_TRACKED_CHANGES);
	}

	/**
	 * The paragraph mark drawn as its revision, as a run of that revision is ({@link #mark}): its ink and its line
	 * written on the mark's {@code w:rPr}.  What reads them is the paragraph's number, which Word draws so: a numbered
	 * paragraph whose mark is inserted has its number in the author's ink and underlined, one whose mark is deleted
	 * has it struck through, over the numbering level's own colour (the neurotic bench's Word for Mac PDFs, 2026-12-16:
	 * 617c1284c9's inserted list, 048870ce18's deleted bullets).  An empty paragraph's mark is drawn as a space, which
	 * shows neither.  A mark both inserted and deleted is deleted, as {@link #within}.
	 */
	private static void markMark(P p, Options options) {
		org.docx4j.wml.PPr pPr = p.getPPr();
		org.docx4j.wml.ParaRPr m = pPr == null ? null : pPr.getRPr();
		if (m == null) return;
		State state;
		if (m.getDel() != null) state = new State(Revision.DELETED, m.getDel().getAuthor());
		else if (m.getMoveFrom() != null) state = new State(Revision.MOVED_FROM, m.getMoveFrom().getAuthor());
		else if (m.getIns() != null) state = new State(Revision.INSERTED, m.getIns().getAuthor());
		else if (m.getMoveTo() != null) state = new State(Revision.MOVED_TO, m.getMoveTo().getAuthor());
		else return;
		// drawn as a run would be, then its marks copied to the paragraph mark
		R r = Context.getWmlObjectFactory().createR();
		RPr rPr = Context.getWmlObjectFactory().createRPr();
		rPr.setColor(m.getColor());
		rPr.setU(m.getU());
		rPr.setStrike(m.getStrike());
		rPr.setDstrike(m.getDstrike());
		r.setRPr(rPr);
		mark(r, state, options);
		m.setColor(rPr.getColor());
		m.setU(rPr.getU());
		m.setStrike(rPr.getStrike());
		m.setDstrike(rPr.getDstrike());
	}

	/** The fields Word computes as it lays the page out: their number is its own, not one stored in the field */
	private static final java.util.Set<String> LAYOUT_FIELDS = java.util.Collections.unmodifiableSet(
			new java.util.HashSet<String>(java.util.Arrays.asList("PAGE", "NUMPAGES", "SECTIONPAGES")));

	/** Of {@link #LAYOUT_FIELDS}, those Word computes deleted too, in a header or footer ({@link #fieldCodeOf}) */
	private static final java.util.Set<String> LIVE_DELETED_IN_HEADER_FOOTER = java.util.Collections.unmodifiableSet(
			new java.util.HashSet<String>(java.util.Arrays.asList("PAGE", "NUMPAGES")));

	/**
	 * The runs of the paragraph's live {@code PAGE}, {@code NUMPAGES} and {@code SECTIONPAGES} fields, a complex
	 * field's from its begin to its end and a simple field's, which keep their own colour in a revision, and no
	 * underline: Word draws such a field's number in its run's colour, neither the revision's ink nor its underline,
	 * and a deleted one struck through in that colour ({@link #ownLook}); the text around it takes the revision's ink
	 * and line.  Live: an inserted field anywhere, and a deleted {@code PAGE} or {@code NUMPAGES} in a header or footer
	 * ({@link #fieldCodeOf}); a deleted field Word doesn't compute prints its stored result, drawn as the deleted text
	 * it is.  Measured: the neurotic bench's Word for Mac PDFs, 2026-12-16 (5569dce1b1's footer "Page - 1 -", 3890d0a960's
	 * deleted "Page 2 of 13"); probe pagecount-in-revision, 2026-12-17, Word for Mac 16.115.3 and Windows
	 * 16.0.20326.20440 alike (a green NUMPAGES run drawn green, struck green where deleted).  A run inside a field is in
	 * each field it is inside; a field the paragraph doesn't end is taken to its end.  Read only where the conversion
	 * gives options (by author, or the change bars): with none, the fixed colours mark a field's runs as before.
	 */
	@SuppressWarnings("unchecked")
	private static java.util.Map<R, State> pageFieldRuns(P p, boolean headerFooter) {
		java.util.Set<R> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<R, Boolean>());
		List<R> runs = new ArrayList<R>();
		collectRuns(p.getContent(), runs, out, 0);
		java.util.Deque<Object[]> open = new java.util.ArrayDeque<Object[]>(); // {runs, code, inCode, deleted code}
		for (R r : runs) {
			for (Object[] f : open) ((List<R>) f[0]).add(r);
			for (Object c : r.getContent()) {
				Object cv = XmlUtils.unwrap(c);
				if (cv instanceof org.docx4j.wml.FldChar && ((org.docx4j.wml.FldChar) cv).getFldCharType() != null) {
					switch (((org.docx4j.wml.FldChar) cv).getFldCharType()) {
					case BEGIN:
						List<R> fr = new ArrayList<R>();
						fr.add(r);
						open.push(new Object[] { fr, new StringBuilder(), Boolean.TRUE, Boolean.FALSE });
						break;
					case SEPARATE:
						if (!open.isEmpty()) open.peek()[2] = Boolean.FALSE;
						break;
					case END:
						if (!open.isEmpty()) {
							Object[] f = open.pop();
							if (live(f[1].toString(), (Boolean) f[3], headerFooter)) out.addAll((List<R>) f[0]);
						}
						break;
					default:
					}
				} else if (c instanceof JAXBElement && cv instanceof Text && !open.isEmpty()
						&& Boolean.TRUE.equals(open.peek()[2])) {
					String name = ((JAXBElement<?>) c).getName().getLocalPart();
					if ("instrText".equals(name) || "delInstrText".equals(name)) {
						((StringBuilder) open.peek()[1]).append(((Text) cv).getValue());
						if ("delInstrText".equals(name)) open.peek()[3] = Boolean.TRUE;
					}
				}
			}
		}
		for (Object[] f : open) if (live(f[1].toString(), (Boolean) f[3], headerFooter)) out.addAll((List<R>) f[0]);
		java.util.Map<R, State> map = new java.util.IdentityHashMap<R, State>();
		for (R r : out) map.put(r, null);
		return map;
	}

	/** Whether a field of this code is one Word computes, where it lies: deleted, only {@link #LIVE_DELETED_IN_HEADER_FOOTER}
	 *  in a header or footer */
	private static boolean live(String code, boolean deleted, boolean headerFooter) {
		String name = fieldName(code);
		if (!LAYOUT_FIELDS.contains(name)) return false;
		return !deleted || (headerFooter && LIVE_DELETED_IN_HEADER_FOOTER.contains(name));
	}

	/**
	 * A run of a live page field inside a revision ({@link #pageFieldRuns}) given its own look, stated: its colour as
	 * its styles resolve it (automatic where none says), its underline as it resolves (none where none says); deleted,
	 * struck through (moved away, twice), else its strike as it resolves.  The run around the field is drawn in the
	 * revision's ink and line, and the number would take them from it.  Where the conversion has no resolver (drawn in
	 * the fixed colours, with no change bars) the run is left as it is.  Moves are not measured: drawn as an insertion
	 * or a deletion is.
	 */
	private static void ownLook(R r, P p, Options options, State state) {
		if (options == null || options.resolver == null) return;
		RPr effective;
		try {
			effective = options.resolver.getEffectiveRPr(r.getRPr(), p.getPPr());
		} catch (Exception e) {
			log.debug("A PAGE field's run formatting wasn't resolved: " + e);
			return;
		}
		RPr rPr = r.getRPr();
		if (rPr == null) {
			rPr = Context.getWmlObjectFactory().createRPr();
			r.setRPr(rPr);
			rPr.setParent(r);
		}
		if (rPr.getColor() == null) {
			Color c;
			if (effective != null && effective.getColor() != null) {
				c = XmlUtils.deepCopy(effective.getColor());
			} else {
				c = Context.getWmlObjectFactory().createColor();
				c.setVal("auto");
			}
			rPr.setColor(c);
		}
		if (rPr.getU() == null) {
			U u;
			if (effective != null && effective.getU() != null) {
				u = XmlUtils.deepCopy(effective.getU());
			} else {
				u = Context.getWmlObjectFactory().createU();
				u.setVal(UnderlineEnumeration.NONE);
			}
			rPr.setU(u);
		}
		if (state.revision == Revision.DELETED) {
			rPr.setStrike(new BooleanDefaultTrue());
			rPr.setDstrike(off());
		} else if (state.revision == Revision.MOVED_FROM) {
			rPr.setStrike(off());
			rPr.setDstrike(new BooleanDefaultTrue());
		} else {
			if (rPr.getStrike() == null) rPr.setStrike(effective != null && effective.getStrike() != null
					? XmlUtils.deepCopy(effective.getStrike()) : off());
			if (rPr.getDstrike() == null) rPr.setDstrike(effective != null && effective.getDstrike() != null
					? XmlUtils.deepCopy(effective.getDstrike()) : off());
		}
	}

	private static BooleanDefaultTrue off() {
		BooleanDefaultTrue b = new BooleanDefaultTrue();
		b.setVal(Boolean.FALSE);
		return b;
	}

	/** The runs in document order, through revisions, controls, hyperlinks and fields; a simple page field's into
	 *  {@code page} (its code is never deleted) */
	private static void collectRuns(List<Object> content, List<R> runs, java.util.Set<R> page, int depth) {
		if (content == null || depth > MAX_DEPTH) return;
		for (Object o : content) {
			Object v = XmlUtils.unwrap(o);
			List<Object> held = heldBy(v);
			if (held != null) {
				collectRuns(held, runs, page, depth + 1);
			} else if (v instanceof R) {
				runs.add((R) v);
			} else if (v instanceof SdtRun) {
				if (((SdtRun) v).getSdtContent() != null) collectRuns(((SdtRun) v).getSdtContent().getContent(), runs, page, depth + 1);
			} else if (v instanceof org.docx4j.wml.CTSimpleField
					&& LAYOUT_FIELDS.contains(fieldName(((org.docx4j.wml.CTSimpleField) v).getInstr()))) {
				List<R> inner = new ArrayList<R>();
				collectRuns(((org.docx4j.wml.CTSimpleField) v).getContent(), inner, page, depth + 1);
				page.addAll(inner);
				runs.addAll(inner);
			} else if (v instanceof ContentAccessor) {
				collectRuns(((ContentAccessor) v).getContent(), runs, page, depth + 1);
			}
		}
	}

	/** A revision inside another: deleted wins (text inserted by one author and deleted by the next is struck) */
	private static State within(State outer, State inner) {
		if (outer.revision == Revision.DELETED) return outer;
		if (inner.revision == Revision.DELETED) return inner;
		return inner.revision == Revision.NONE ? outer : inner;
	}

	/**
	 * In a header or footer a deleted {@code PAGE} or {@code NUMPAGES} field's code is a code: {@code w:delInstrText}
	 * as {@code w:instrText}, which the fields' readers read, so that the field is the live one Word prints.  Any other
	 * deleted field, and every deleted field in the body, keeps {@code w:delInstrText}, is combined by nothing, and
	 * prints its stored result as deleted text, as Word does.  Measured: probe markup-field-in-revision (Word
	 * 16.0.20326.20318, markup inline): a footer's deleted {@code PAGE} prints each page's number, a deleted
	 * {@code PAGEREF} its stored result (99 for the bookmark's page 3, which the live and the inserted one print), a
	 * deleted {@code DOCPROPERTY} its stored result as a live one does; probe pagecount-in-revision (2026-12-17, Word for
	 * Mac 16.115.3 and Windows 16.0.20326.20440 alike; stored 77, 88, 66 on 5 pages): in a header or footer a deleted
	 * {@code PAGE} and {@code NUMPAGES} print the page and the count, a deleted {@code SECTIONPAGES} its stored 66; in
	 * the body each deleted one its stored result (the neurotic bench: "Page 3 of 4" on page 5 of 5).  Until 17.3.9's
	 * probe a deleted {@code PAGE} was read live everywhere, and a deleted {@code NUMPAGES} nowhere.
	 */
	private static void fieldCodeOf(R r, boolean headerFooter) {
		if (!headerFooter) return;
		List<Object> content = r.getContent();
		for (int i = 0; i < content.size(); i++) {
			Object c = content.get(i);
			if (c instanceof JAXBElement && "delInstrText".equals(((JAXBElement<?>) c).getName().getLocalPart())
					&& ((JAXBElement<?>) c).getValue() instanceof Text
					&& LIVE_DELETED_IN_HEADER_FOOTER.contains(fieldName(((Text) ((JAXBElement<?>) c).getValue()).getValue()))) {
				content.set(i, Context.getWmlObjectFactory().createRInstrText((Text) ((JAXBElement<?>) c).getValue()));
			}
		}
	}

	/** The field's name, the first word of its code (whole in its run), in capitals; "" for none */
	private static String fieldName(String code) {
		if (code == null) return "";
		return code.trim().split("\\s+", 2)[0].toUpperCase(java.util.Locale.ROOT);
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
