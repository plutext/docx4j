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

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.convert.out.common.HiddenText;
import org.docx4j.jaxb.McMode;
import org.docx4j.mce.AlternateContent;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.styles.PropertyCatalogue;
import org.docx4j.model.table.CellContext;
import org.docx4j.model.table.TableContext;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.Br;
import org.docx4j.wml.CTAltChunk;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.CTCustomXmlBlock;
import org.docx4j.wml.CTCustomXmlCell;
import org.docx4j.wml.CTCustomXmlElement;
import org.docx4j.wml.CTCustomXmlRow;
import org.docx4j.wml.CTEm;
import org.docx4j.wml.CTFramePr;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.CTFtnEdnRef;
import org.docx4j.wml.CTObject;
import org.docx4j.wml.CTSdtCell;
import org.docx4j.wml.CTSdtRow;
import org.docx4j.wml.CTShd;
import org.docx4j.wml.CTSignedHpsMeasure;
import org.docx4j.wml.CTSignedTwipsMeasure;
import org.docx4j.wml.CTTblStylePr;
import org.docx4j.wml.CTTextEffect;
import org.docx4j.wml.CTTextScale;
import org.docx4j.wml.CTTxbxContent;
import org.docx4j.wml.CTVerticalAlignRun;
import org.docx4j.wml.Color;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.DocDefaults;
import org.docx4j.wml.Drawing;
import org.docx4j.wml.Highlight;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.Pict;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RunDel;
import org.docx4j.wml.RunIns;
import org.docx4j.wml.STBorder;
import org.docx4j.wml.STEm;
import org.docx4j.wml.STShd;
import org.docx4j.wml.STTextEffect;
import org.docx4j.wml.STVerticalAlignRun;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SdtContent;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Styles;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.docx4j.wml.U;
import org.docx4j.wml.UnderlineEnumeration;
import org.jvnet.jaxb.lang.Child;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A paragraph whose mark is hidden text runs on into the next one, as Word sets it: the export's working copy gets
 * one paragraph where the document has two (CR-092).
 *
 * <p>Measured in Word 365 (rounds hidepara1 to hidepara3, 28 November 2026; CR-092 &#xa7;2.1): a paragraph whose
 * mark is hidden - by its own {@code w:rPr}, its paragraph style, a character style on the mark, or the defaults -
 * and which has something to show is set with the next paragraph as one. The joined paragraph has the first's
 * properties (alignment, indent, the space before, its numbering label) and the last's space after; each run keeps
 * its own formatting; and the second paragraph still uses up its number in its own list. A chain of such marks joins
 * them all. The join is made across a section break, out of a block-level content control, in headers
 * and notes; it is not made where the next block is a table or begins a page by {@code w:pageBreakBefore}, nor at a
 * story's end. {@code w:specVanish} (Word's style separator) changes nothing: {@code w:vanish} makes the join.</p>
 *
 * <p>Here: the second paragraph's content moves to the end of the first, its runs given as direct formatting
 * whatever their effective run properties lose or gain by the move from one paragraph style to another; the first
 * takes the second's space after; and the second, left empty with its mark hidden, is a wholly hidden paragraph,
 * which the exporters leave out and count (17.3.7, {@link HiddenText}). The last paragraph of a table cell is the
 * exception: a wholly hidden one keeps its line there, so it is removed instead, or where numbered, kept and followed by
 * an empty content control, so that it isn't the cell's last and its number is counted.</p>
 *
 * <p>Measured too (round hidepara4): the join is made into a block-level content control as out of one, in a
 * table cell and a text box, and between two paragraphs framed alike, not between a frame and a paragraph outside it;
 * a section break on the hidden mark goes, the section after it taking the properties of the one the mark ended;
 * the label is the first paragraph's, formatted by its mark; borders and shading are the first's; a run keeps its own
 * paragraph style's run properties, Times New Roman 10 where nothing names a font or a size. A paragraph whose
 * hidden mark meets a table or a frame, which it can't join, has no space after (hidepara2 E1, hidepara4 U3b).</p>
 *
 * <p>Not joined: a wholly hidden paragraph (its own rule, CR-092 D3); anything with
 * {@code docx4j.convert.out.printHiddenText=true}.</p>
 *
 * <p>For the export's copy only (the steps' {@code PP_COMMON_DEEP_COPY}): it rewrites the paragraphs it joins.</p>
 *
 * @since 17.3.8
 */
public class HiddenMarkJoin {

	private static final Logger log = LoggerFactory.getLogger(HiddenMarkJoin.class);

	/** Joins the paragraphs at every hidden paragraph mark in the package's body, headers, footers, footnotes,
	 *  endnotes and their text boxes.
	 *  @return how many paragraphs were joined to the one before them */
	public static int process(WordprocessingMLPackage wmlPackage) {
		if (HiddenText.isPrinted() || wmlPackage == null) return 0;
		HiddenMarkJoin join = new HiddenMarkJoin(wmlPackage);
		try {
			join.all(wmlPackage.getMainDocumentPart());
		} catch (RuntimeException e) {
			log.warn("Paragraphs not joined at hidden marks: " + e.getMessage(), e);
		}
		if (join.joins > 0 && log.isDebugEnabled()) log.debug("Joined " + join.joins + " paragraphs at hidden marks");
		return join.joins;
	}

	private final PropertyResolver resolver;
	/** Whether the defaults or a style carry w:vanish; where none does, only direct formatting hides. */
	private final boolean stylesHide;
	private final String defaultParagraphStyle;
	private final Map<List<Object>, Boolean> marks = new HashMap<List<Object>, Boolean>();
	private int joins;

	private HiddenMarkJoin(WordprocessingMLPackage wmlPackage) {
		PropertyResolver r = null;
		try {
			r = wmlPackage.getMainDocumentPart().getPropertyResolver();
		} catch (Exception e) {
			log.warn("No property resolver; direct formatting only: " + e.getMessage());
		}
		resolver = r;
		// the styles the resolver is over: the package's, or docx4j's defaults held apart (CR-085 D3 (c))
		StyleDefinitionsPart sdp = wmlPackage.getMainDocumentPart().getStylesForReading();
		stylesHide = resolver != null && sdp != null && stylesHide(sdp.getJaxbElement());
		Style dps = null;
		try {
			dps = sdp == null ? null : sdp.getDefaultParagraphStyle();
		} catch (RuntimeException e) {
			log.debug("No default paragraph style: " + e.getMessage());
		}
		defaultParagraphStyle = dps == null ? "Normal" : dps.getStyleId();
	}

	private static boolean stylesHide(Styles styles) {
		if (styles == null) return false;
		DocDefaults dd = styles.getDocDefaults();
		if (dd != null && dd.getRPrDefault() != null && hides(dd.getRPrDefault().getRPr())) return true;
		for (Style s : styles.getStyle()) {
			if (hides(s.getRPr())) return true;
			for (CTTblStylePr t : s.getTblStylePr()) {
				if (hides(t.getRPr())) return true;
			}
		}
		return false;
	}

	private static boolean hides(RPr rPr) {
		return rPr != null && isOn(rPr.getVanish());
	}

	private static boolean isOn(BooleanDefaultTrue b) {
		return b != null && b.isVal();
	}

	// ---------------------------------------------------------------- stories

	private void all(MainDocumentPart main) {
		if (main.getJaxbElement() != null && main.getJaxbElement().getBody() != null) {
			story(main.getJaxbElement().getBody().getContent(), null);
			mergeSections(main);
		}
		RelationshipsPart rels = main.getRelationshipsPart(false);
		if (rels == null) return;
		for (Relationship rel : rels.getRelationships().getRelationship()) {
			Object part = rels.getPart(rel);
			if (part instanceof HeaderPart && ((HeaderPart) part).getJaxbElement() != null) {
				story(((HeaderPart) part).getJaxbElement().getContent(), null);
			} else if (part instanceof FooterPart && ((FooterPart) part).getJaxbElement() != null) {
				story(((FooterPart) part).getJaxbElement().getContent(), null);
			} else if (part instanceof FootnotesPart && ((FootnotesPart) part).getJaxbElement() != null) {
				for (CTFtnEdn note : ((FootnotesPart) part).getJaxbElement().getFootnote()) story(note.getContent(), null);
			} else if (part instanceof EndnotesPart && ((EndnotesPart) part).getJaxbElement() != null) {
				for (CTFtnEdn note : ((EndnotesPart) part).getJaxbElement().getEndnote()) story(note.getContent(), null);
			}
		}
	}

	/**
	 * A table whose cells are joined in: its context made when first wanted, and shared by its cells.  A context is a
	 * walk of the whole table, and one made for each cell made the step quadratic in a table's cells: a table of
	 * 33,048 cells took the conversion past 300 s, where 17.3.7 took 16 s (CR-089 round 4, class Z).  The context
	 * reads the table's rows and cells, which no join changes (a join is within a cell's story), so one serves them
	 * all.
	 */
	private final class Table {
		final Tbl tbl;
		private TableContext context;

		Table(Tbl tbl) {
			this.tbl = tbl;
		}

		TableContext context() {
			if (context == null) context = resolver.tableContext(tbl);
			return context;
		}
	}

	/** Where a paragraph of a table cell is, for the resolver: its table's context, the cell's row and the cell. */
	private final class Cell {
		final Table table;
		final Tr tr;
		final Tc tc;

		Cell(Table table, Tr tr, Tc tc) {
			this.table = table;
			this.tr = tr;
			this.tc = tc;
		}

		CellContext of(P p) {
			return table.context().forParagraph(tr, tc, p.getPPr());
		}
	}

	/** A paragraph of a story, with the list holding it; or, with no paragraph, a block no join crosses. */
	private static final class Item {
		final P p;
		final List<Object> list;
		final Cell cell;
		/** The last paragraph of its table cell, as HiddenText.endsCell has it: nothing block-level after it in the
		 *  cell, through block-level content controls. */
		final boolean endsCell;

		Item(P p, List<Object> list, Cell cell, boolean endsCell) {
			this.p = p;
			this.list = list;
			this.cell = cell;
			this.endsCell = endsCell;
		}
	}

	private static final Item BARRIER = new Item(null, null, null, false);

	/** The body's paragraphs whose hidden mark carries a section break and joined the next (hidepara4 U2). */
	private final List<P> sectionBreaksJoined = new ArrayList<P>();

	/** One story (the body, a header, a note, a cell, a text box): its paragraphs in order, then the joins. */
	private void story(List<Object> blocks, Cell cell) {
		List<Item> items = new ArrayList<Item>();
		flatten(blocks, cell, items, cell != null);
		join(items);
	}

	/**
	 * @param endsCell whether this list ends a table cell: the cell's own, or a content control's that ends it
	 */
	private void flatten(List<Object> blocks, Cell cell, List<Item> items, boolean endsCell) {
		int last = -1; // the last block-level element (a paragraph, a table, a content control) in the list
		for (int i = 0; i < blocks.size(); i++) {
			Object u = XmlUtils.unwrap(blocks.get(i));
			if (u instanceof P || u instanceof Tbl || u instanceof SdtBlock) last = i;
		}
		for (int i = 0; i < blocks.size(); i++) {
			Object u = XmlUtils.unwrap(blocks.get(i));
			if (u instanceof P) {
				items.add(new Item((P) u, blocks, cell, endsCell && i == last));
				textBoxes((P) u);
			} else if (u instanceof Tbl) {
				items.add(BARRIER); // none into a table, or out of one (hidepara2 E1)
				rows(new Table((Tbl) u), ((Tbl) u).getContent());
			} else if (u instanceof SdtBlock || u instanceof CTCustomXmlBlock) {
				// into a content control, out of one and from one to the next (hidepara2 E6, hidepara4 U1)
				flatten(contentOf(u), cell, items, endsCell && i == last);
			} else if (u instanceof CTAltChunk || u instanceof AlternateContent) {
				items.add(BARRIER);
			}
			// anything else is markup (a bookmark, a permission, a proofing mark, a range), which draws nothing
		}
	}

	private void rows(Table table, List<Object> content) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tr) {
				cells(table, (Tr) u, ((Tr) u).getContent());
			} else if (u instanceof CTSdtRow || u instanceof CTCustomXmlRow) {
				rows(table, contentOf(u));
			}
		}
	}

	private void cells(Table table, Tr tr, List<Object> content) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tc) {
				story(((Tc) u).getContent(), new Cell(table, tr, (Tc) u));
			} else if (u instanceof CTSdtCell || u instanceof CTCustomXmlCell) {
				cells(table, tr, contentOf(u));
			}
		}
	}

	private static List<Object> contentOf(Object u) {
		if (u instanceof SdtElement) {
			SdtContent c = ((SdtElement) u).getSdtContent();
			return c == null ? new ArrayList<Object>() : c.getContent();
		}
		if (u instanceof CTCustomXmlElement) return ((CTCustomXmlElement) u).getContent();
		return new ArrayList<Object>();
	}

	/** The content of a paragraph's inline containers (hyperlink, field, content control, smart tag, revision). */
	private static List<Object> inlineContent(Object u) {
		if (u instanceof R) return null; // a run's content is not runs
		if (u instanceof ContentAccessor) return ((ContentAccessor) u).getContent();
		if (u instanceof SdtElement || u instanceof CTCustomXmlElement) return contentOf(u);
		if (u instanceof RunIns) return ((RunIns) u).getCustomXmlOrSmartTagOrSdt();
		if (u instanceof RunDel) return ((RunDel) u).getCustomXmlOrSmartTagOrSdt();
		return null;
	}

	/** The text boxes in a paragraph's drawings are stories of their own. */
	private void textBoxes(P p) {
		inline(p.getContent(), 0);
	}

	private void inline(List<Object> content, int depth) {
		if (depth > 32) return;
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof R) {
				for (Object c : ((R) u).getContent()) {
					Object v = XmlUtils.unwrap(c);
					if (v instanceof Drawing || v instanceof Pict || v instanceof CTObject || v instanceof AlternateContent) {
						shapes(v, 0);
					}
				}
			} else {
				List<Object> children = inlineContent(u);
				if (children != null) inline(children, depth + 1);
			}
		}
	}

	private void shapes(Object o, int depth) {
		if (depth > 64 || o == null) return;
		Object u = XmlUtils.unwrap(o);
		CTTxbxContent box = textBoxOf(u);
		if (box != null) {
			story(box.getContent(), null);
			return;
		}
		if (u instanceof Text || u instanceof P) return;
		List<Object> children = TraversalUtil.getChildrenImpl(u, McMode.ALL);
		if (children != null) {
			for (Object c : children) shapes(c, depth + 1);
		}
	}

	private static CTTxbxContent textBoxOf(Object u) {
		if (u instanceof org.docx4j.vml.CTTextbox) return ((org.docx4j.vml.CTTextbox) u).getTxbxContent();
		CTWordprocessingShape wsp = null;
		if (u instanceof CTWordprocessingShape) wsp = (CTWordprocessingShape) u;
		else if (u instanceof org.docx4j.dml.GraphicData) wsp = ((org.docx4j.dml.GraphicData) u).getWordprocessingShape();
		return wsp == null || wsp.getTxbx() == null ? null : wsp.getTxbx().getTxbxContent();
	}

	// ---------------------------------------------------------------- the join

	private void join(List<Item> items) {
		for (int i = 0; i < items.size(); i++) {
			Item first = items.get(i);
			if (first.p == null || !markHidden(first) || !showsSomething(first)) continue;
			CTFramePr frame = effectivePPr(first).getFramePr();

			Item tail = first;
			PPr tailPPr = null;
			boolean blocked = false; // stopped at a table or a frame, past a hidden mark
			int j = i + 1;
			while (j < items.size()) {
				Item next = items.get(j);
				if (next.p == null) { // a table
					blocked = true;
					break;
				}
				PPr nextPPr = effectivePPr(next);
				if (isOn(nextPPr.getPageBreakBefore())) break; // E4
				// a frame and a paragraph outside it don't join; two paragraphs in one frame do (hidepara4 U3)
				if (!framesAlike(frame, nextPPr.getFramePr())) {
					blocked = true;
					break;
				}
				// a section break on the hidden mark goes, the two sections one (hidepara4 U2)
				if (tail.p.getPPr() != null && tail.p.getPPr().getSectPr() != null && tail.cell == null) {
					sectionBreaksJoined.add(tail.p);
				}
				boolean chain = markHidden(next); // the next one's own mark, before it changes
				move(first, next);
				dispose(next, nextPPr);
				tail = next;
				tailPPr = nextPPr;
				joins++;
				j++;
				if (!chain) break;
			}
			if (blocked) {
				// The paragraph runs on, though what follows can't take it: it has no space after (hidepara2 E1, a
				// table next, 15.9 pt to the cell's text where a shown mark gives 25.9; hidepara4 U3b, a frame next,
				// 15.6 where a shown mark gives 25.5).
				noSpaceAfter(first);
			} else if (tailPPr != null) {
				spaceAfter(first, tailPPr);
			}
			i = j - 1;
		}
	}

	/** Whether a paragraph's mark is hidden: its effective run properties. */
	private boolean markHidden(Item item) {
		PPr pPr = item.p.getPPr();
		ParaRPr mark = pPr == null ? null : pPr.getRPr();
		if (mark != null && mark.getVanish() != null) return mark.getVanish().isVal(); // direct formatting decides
		if (!stylesHide) return false;
		CellContext cell = cellContext(item);
		List<Object> key = Arrays.<Object>asList(paragraphStyle(item.p),
				mark == null || mark.getRStyle() == null ? null : mark.getRStyle().getVal(),
				cell == null ? null : cell.getKey());
		Boolean hidden = marks.get(key);
		if (hidden == null) {
			try {
				hidden = HiddenText.isHidden(resolver.getEffectiveParagraphMarkRPr(pPr, cell));
			} catch (Exception e) {
				log.warn("Couldn't resolve a paragraph mark's w:vanish: " + e.getMessage());
				hidden = Boolean.FALSE;
			}
			marks.put(key, hidden);
		}
		return hidden;
	}

	private String paragraphStyle(P p) {
		PPr pPr = p.getPPr();
		String id = pPr == null || pPr.getPStyle() == null ? null : pPr.getPStyle().getVal();
		return id == null || id.isEmpty() ? defaultParagraphStyle : id;
	}

	private CellContext cellContext(Item item) {
		if (item.cell == null || resolver == null) return null;
		try {
			return item.cell.of(item.p);
		} catch (RuntimeException e) {
			log.debug("No cell context: " + e.getMessage());
			return null;
		}
	}

	private PPr effectivePPr(Item item) {
		if (resolver != null) {
			try {
				PPr pPr = resolver.getEffectivePPr(item.p.getPPr(), cellContext(item));
				if (pPr != null) return pPr;
			} catch (Exception e) {
				log.warn("Couldn't resolve paragraph properties: " + e.getMessage());
			}
		}
		return item.p.getPPr() == null ? new PPr() : item.p.getPPr();
	}

	private boolean runHidden(R run, Item item) {
		RPr rPr = run.getRPr();
		if (rPr != null && rPr.getVanish() != null) return rPr.getVanish().isVal();
		if (!stylesHide) return false;
		return HiddenText.isHiddenRun(resolver, item.p.getPPr(), rPr, cellContext(item));
	}

	/** Whether the paragraph draws anything: a run not hidden which has text, a tab, a break, a picture, a symbol,
	 *  a note reference; or an equation.  A paragraph with nothing to show and a hidden mark is wholly hidden, which
	 *  has its own rule (CR-092 D3). */
	private boolean showsSomething(Item item) {
		return showsSomething(item.p.getContent(), item, 0);
	}

	private boolean showsSomething(List<Object> content, Item item, int depth) {
		if (depth > 32) return false;
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof R) {
				if (hasMarks((R) u) && !runHidden((R) u, item)) return true;
			} else if (u instanceof org.docx4j.math.CTOMath || u instanceof org.docx4j.math.CTOMathPara) {
				return true;
			} else {
				List<Object> children = inlineContent(u);
				if (children != null && showsSomething(children, item, depth + 1)) return true;
			}
		}
		return false;
	}

	/** Whether a run holds something which, shown, is drawn (a field's code is not; deleted text is, struck through,
	 *  in the view the exporters draw by default). */
	private static boolean hasMarks(R run) {
		for (Object c : run.getContent()) {
			Object u = XmlUtils.unwrap(c);
			if (u instanceof Text) {
				String name = c instanceof JAXBElement ? ((JAXBElement<?>) c).getName().getLocalPart() : "t";
				String v = ((Text) u).getValue();
				if (("t".equals(name) || "delText".equals(name)) && v != null && !v.isEmpty()) return true;
			} else if (u instanceof R.Tab || u instanceof R.Ptab || u instanceof Br || u instanceof R.Cr
					|| u instanceof R.Sym || u instanceof R.NoBreakHyphen || u instanceof Drawing || u instanceof Pict
					|| u instanceof CTObject || u instanceof CTFtnEdnRef || u instanceof R.FootnoteRef
					|| u instanceof R.EndnoteRef || u instanceof R.PgNum || u instanceof AlternateContent) {
				return true;
			}
		}
		return false;
	}

	private static boolean framesAlike(CTFramePr a, CTFramePr b) {
		if (a == null || b == null) return a == b;
		return XmlUtils.marshaltoString(frameOnly(a), true, false).equals(XmlUtils.marshaltoString(frameOnly(b), true, false));
	}

	private static PPr frameOnly(CTFramePr frame) {
		PPr pPr = new PPr();
		pPr.setFramePr(frame);
		return pPr;
	}

	/**
	 * A section break on a hidden mark which joined its paragraph to the next goes, and the section it ended and the
	 * one after are one, with the first's properties: its w:sectPr takes the place of the next one, whatever that one
	 * said (hidepara4 U2, Word 365: past a hidden mark's break, a next-page, odd-page, landscape or two-column section
	 * after it began on no new page, in portrait, in one column). In document order, so a chain of them comes to the
	 * first's.
	 */
	private void mergeSections(MainDocumentPart main) {
		if (sectionBreaksJoined.isEmpty()) return;
		org.docx4j.wml.Body body = main.getJaxbElement().getBody();
		List<P> carriers = new ArrayList<P>();
		sectionCarriers(body.getContent(), carriers, 0);
		for (int k = 0; k < carriers.size(); k++) {
			P p = carriers.get(k);
			if (!sectionBreaksJoined.contains(p)) continue;
			SectPr sectPr = p.getPPr().getSectPr();
			p.getPPr().setSectPr(null);
			if (k + 1 < carriers.size()) {
				PPr into = carriers.get(k + 1).getPPr();
				sectPr.setParent(into);
				into.setSectPr(sectPr);
			} else {
				sectPr.setParent(body);
				body.setSectPr(sectPr);
			}
		}
	}

	/** The body's paragraphs carrying a w:sectPr, in document order (through content controls and custom XML). */
	private static void sectionCarriers(List<Object> blocks, List<P> out, int depth) {
		if (depth > 32) return;
		for (Object o : blocks) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof P) {
				if (((P) u).getPPr() != null && ((P) u).getPPr().getSectPr() != null) out.add((P) u);
			} else if (u instanceof SdtBlock || u instanceof CTCustomXmlBlock) {
				sectionCarriers(contentOf(u), out, depth + 1);
			}
		}
	}

	/** The next paragraph's content to the end of the first, its runs keeping their formatting. */
	private void move(Item first, Item next) {
		List<Object> moved = new ArrayList<Object>(next.p.getContent());
		next.p.getContent().clear();
		if (resolver != null && !paragraphStyle(first.p).equals(paragraphStyle(next.p))) {
			restyle(moved, first, next, cellContext(next), 0);
		}
		for (Object o : moved) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Child) ((Child) u).setParent(first.p);
		}
		first.p.getContent().addAll(moved);
	}

	private void restyle(List<Object> content, Item first, Item next, CellContext cell, int depth) {
		if (depth > 32) return;
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof R) {
				restyle((R) u, first.p.getPPr(), next.p.getPPr(), cell);
			} else {
				List<Object> children = inlineContent(u);
				if (children != null) restyle(children, first, next, cell, depth + 1);
			}
		}
	}

	/**
	 * A run's formatting comes partly from its paragraph's style, so a run moved into a paragraph of another style
	 * is given, as direct formatting, each property whose effective value the move would change: the value it had,
	 * or where it had none and the new paragraph's style gives one, the value of having none (off, automatic,
	 * 10pt, ...).  Its own rPr stays, and its character style.
	 */
	private void restyle(R run, PPr into, PPr from, CellContext cell) {
		RPr was, is;
		try {
			was = resolver.getEffectiveRPr(run.getRPr(), from, cell);
			is = resolver.getEffectiveRPr(run.getRPr(), into, cell);
		} catch (Exception e) {
			log.warn("A moved run's formatting not resolved: " + e.getMessage());
			return;
		}
		RPr direct = run.getRPr() == null ? new RPr() : run.getRPr();
		boolean changed = false;
		for (PropertyCatalogue.Property<Object, ?> property : PropertyCatalogue.RUN) {
			if (!property.isFormatting()) continue;
			changed |= "rFonts".equals(property.name()) ? restyleFonts(was, is, direct) : restyle(property, was, is, direct);
		}
		if (changed && run.getRPr() == null) {
			direct.setParent(run);
			run.setRPr(direct);
		}
	}

	private static <V> boolean restyle(PropertyCatalogue.Property<Object, V> property, RPr was, RPr is, RPr direct) {
		V before = property.get(was), after = property.get(is);
		boolean none = property.isEmpty(before);
		if (none && property.isEmpty(after)) return false;
		if (!none) {
			if (!property.isEmpty(after) && same(property, before, after)) return false;
			property.set(direct, XmlUtils.deepCopy(before));
			return true;
		}
		Object neutral = neutral(property.name(), property.type());
		if (neutral == null || !property.type().isInstance(neutral)) {
			if (log.isDebugEnabled()) log.debug("A moved run takes the new paragraph style's " + property.name());
			return false;
		}
		property.set(direct, property.type().cast(neutral));
		return true;
	}

	/**
	 * The fonts a moved run had, each of the four slots: the name or theme font it had, or, where nothing named one,
	 * Times New Roman, which is what Word sets where no font is named (hidepara4 U7a: a Normal of no fonts, moved into
	 * a Courier New heading's paragraph, stays Times New Roman 10; CR-085).
	 */
	private static boolean restyleFonts(RPr was, RPr is, RPr direct) {
		org.docx4j.wml.RFonts before = was.getRFonts(), after = is.getRFonts();
		if (before == null && after == null) return false;
		if (before != null && after != null && XmlUtils.marshaltoString(fontsOnly(before), true, false)
				.equals(XmlUtils.marshaltoString(fontsOnly(after), true, false))) return false;
		org.docx4j.wml.RFonts fonts = before == null ? new org.docx4j.wml.RFonts() : XmlUtils.deepCopy(before);
		if (fonts.getAscii() == null && fonts.getAsciiTheme() == null) fonts.setAscii(UNNAMED_FONT);
		if (fonts.getHAnsi() == null && fonts.getHAnsiTheme() == null) fonts.setHAnsi(UNNAMED_FONT);
		if (fonts.getCs() == null && fonts.getCstheme() == null) fonts.setCs(UNNAMED_FONT);
		if (fonts.getEastAsia() == null && fonts.getEastAsiaTheme() == null) fonts.setEastAsia(UNNAMED_FONT);
		fonts.setParent(direct);
		direct.setRFonts(fonts);
		return true;
	}

	private static final String UNNAMED_FONT = "Times New Roman";

	private static RPr fontsOnly(org.docx4j.wml.RFonts fonts) {
		RPr rPr = new RPr();
		rPr.setRFonts(fonts);
		return rPr;
	}

	private static <V> boolean same(PropertyCatalogue.Property<Object, V> property, V a, V b) {
		RPr x = new RPr(), y = new RPr();
		property.set(x, a);
		property.set(y, b);
		return XmlUtils.marshaltoString(x, true, false).equals(XmlUtils.marshaltoString(y, true, false));
	}

	/** What a run property is where nothing states it (ECMA-376-1 &#xa7;17.3.2); null for those left to the new
	 *  paragraph (language, w:snapToGrid, whose absence is on, and the rest). Fonts: {@link #restyleFonts}. */
	private static Object neutral(String name, Class<?> type) {
		if (type == BooleanDefaultTrue.class) {
			if ("snapToGrid".equals(name)) return null;
			BooleanDefaultTrue off = new BooleanDefaultTrue();
			off.setVal(false);
			return off;
		}
		switch (name) {
		case "color":
			Color color = new Color();
			color.setVal("auto");
			return color;
		case "sz":
		case "szCs":
			HpsMeasure sz = new HpsMeasure();
			sz.setVal(BigInteger.valueOf(20));
			return sz;
		case "kern":
			HpsMeasure kern = new HpsMeasure();
			kern.setVal(BigInteger.ZERO);
			return kern;
		case "position":
			CTSignedHpsMeasure position = new CTSignedHpsMeasure();
			position.setVal(BigInteger.ZERO);
			return position;
		case "spacing":
			CTSignedTwipsMeasure spacing = new CTSignedTwipsMeasure();
			spacing.setVal(BigInteger.ZERO);
			return spacing;
		case "w":
			CTTextScale w = new CTTextScale();
			w.setVal(100);
			return w;
		case "u":
			U u = new U();
			u.setVal(UnderlineEnumeration.NONE);
			return u;
		case "highlight":
			Highlight highlight = new Highlight();
			highlight.setVal("none");
			return highlight;
		case "vertAlign":
			CTVerticalAlignRun vertAlign = new CTVerticalAlignRun();
			vertAlign.setVal(STVerticalAlignRun.BASELINE);
			return vertAlign;
		case "shd":
			CTShd shd = new CTShd();
			shd.setVal(STShd.CLEAR);
			shd.setColor("auto");
			shd.setFill("auto");
			return shd;
		case "effect":
			CTTextEffect effect = new CTTextEffect();
			effect.setVal(STTextEffect.NONE);
			return effect;
		case "em":
			CTEm em = new CTEm();
			em.setVal(STEm.NONE);
			return em;
		case "bdr":
			CTBorder bdr = new CTBorder();
			bdr.setVal(STBorder.NONE);
			return bdr;
		default:
			return null;
		}
	}

	/**
	 * The joined paragraph's space after is the last one's (hidepara2 J2: the gap after fits B's 36pt, where A
	 * states 0).  Direct formatting on the first, so whatever its style says gives way.
	 */
	private static void spaceAfter(Item first, PPr lastEffective) {
		PPrBase.Spacing from = lastEffective.getSpacing();
		PPrBase.Spacing spacing = directSpacing(first);
		spacing.setAfter(from == null || from.getAfter() == null ? BigInteger.ZERO : from.getAfter());
		if (from != null && from.getAfterLines() != null) spacing.setAfterLines(from.getAfterLines());
		spacing.setAfterAutospacing(from != null && Boolean.TRUE.equals(from.isAfterAutospacing()));
	}

	/** No space after, whatever the paragraph's style says: a hidden mark whose paragraph met a table or a frame. */
	private static void noSpaceAfter(Item first) {
		PPrBase.Spacing spacing = directSpacing(first);
		spacing.setAfter(BigInteger.ZERO);
		spacing.setAfterLines(BigInteger.ZERO);
		spacing.setAfterAutospacing(false);
	}

	/** The paragraph's own w:spacing, made where it has none. */
	private static PPrBase.Spacing directSpacing(Item first) {
		PPr pPr = first.p.getPPr();
		if (pPr == null) {
			pPr = new PPr();
			pPr.setParent(first.p);
			first.p.setPPr(pPr);
		}
		PPrBase.Spacing spacing = pPr.getSpacing();
		if (spacing == null) {
			spacing = new PPrBase.Spacing();
			spacing.setParent(pPr);
			pPr.setSpacing(spacing);
		}
		return spacing;
	}

	/**
	 * The paragraph whose content went: left empty with its mark hidden, it is a wholly hidden paragraph, which
	 * draws nothing and uses up its number (hidepara2 K1: "4. K1 d" after the joined b and c).  A table cell's last
	 * paragraph keeps its line though wholly hidden (hidepara1 T2), so there it goes altogether; or, where it is
	 * numbered, stays and is followed by an empty block-level content control, which draws nothing and makes it no
	 * longer the cell's last, so that its number is still used up (hidepara4 U4: "4. U4a d" after the table).
	 */
	private static void dispose(Item next, PPr effective) {
		if (next.endsCell) {
			int at = -1;
			for (int k = 0; k < next.list.size(); k++) {
				if (XmlUtils.unwrap(next.list.get(k)) == next.p) {
					at = k;
					break;
				}
			}
			if (at >= 0 && !numbered(effective)) {
				next.list.remove(at);
				return;
			}
			if (at >= 0) {
				SdtBlock sentinel = new SdtBlock();
				sentinel.setSdtPr(new org.docx4j.wml.SdtPr());
				sentinel.setSdtContent(new org.docx4j.wml.SdtContentBlock());
				Object parent = next.p.getParent();
				if (parent != null) sentinel.setParent(parent);
				next.list.add(at + 1, sentinel);
			}
		}
		PPr pPr = next.p.getPPr();
		if (pPr == null) {
			pPr = new PPr();
			pPr.setParent(next.p);
			next.p.setPPr(pPr);
		}
		ParaRPr mark = pPr.getRPr();
		if (mark == null) {
			mark = new ParaRPr();
			mark.setParent(pPr);
			pPr.setRPr(mark);
		}
		mark.setVanish(new BooleanDefaultTrue());
	}

	private static boolean numbered(PPr effective) {
		PPrBase.NumPr numPr = effective == null ? null : effective.getNumPr();
		return numPr != null && numPr.getNumId() != null && numPr.getNumId().getVal() != null
				&& numPr.getNumId().getVal().signum() != 0;
	}
}
