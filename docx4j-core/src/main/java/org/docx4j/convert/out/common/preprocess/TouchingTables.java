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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

import javax.xml.namespace.QName;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.Docx4jProperties;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.com.microsoft.schemas.office.word.x2010.wordprocessingShape.CTWordprocessingShape;
import org.docx4j.jaxb.Context;
import org.docx4j.jaxb.McMode;
import org.docx4j.mce.AlternateContent;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.openpackaging.parts.WordprocessingML.EndnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FootnotesPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.CTCustomXmlBlock;
import org.docx4j.wml.CTCustomXmlCell;
import org.docx4j.wml.CTCustomXmlElement;
import org.docx4j.wml.CTCustomXmlRow;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.CTObject;
import org.docx4j.wml.CTSdtCell;
import org.docx4j.wml.CTSdtRow;
import org.docx4j.wml.CTShd;
import org.docx4j.wml.CTTblCellMar;
import org.docx4j.wml.CTTblLayoutType;
import org.docx4j.wml.CTTblPPr;
import org.docx4j.wml.CTTblPrBase;
import org.docx4j.wml.CTTblPrEx;
import org.docx4j.wml.CTTrPrBase;
import org.docx4j.wml.CTTxbxContent;
import org.docx4j.wml.Comments;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.Drawing;
import org.docx4j.wml.Jc;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.Pict;
import org.docx4j.wml.R;
import org.docx4j.wml.STShd;
import org.docx4j.wml.STTblLayoutType;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SdtContent;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblBorders;
import org.docx4j.wml.TblGrid;
import org.docx4j.wml.TblGridCol;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.Tc;
import org.docx4j.wml.TcPr;
import org.docx4j.wml.TcPrInner;
import org.docx4j.wml.Text;
import org.docx4j.wml.Tr;
import org.docx4j.wml.TrPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Touching tables joined as Word joins them: the export's working copy gets one table where the document has a table
 * followed at once by another ({@code </w:tbl><w:tbl>}), wherever Word would draw them as one (CR-098).
 *
 * <p>Measured in Word 365 (CR-098 &#xa7;2.1 and &#xa7;2.2: a census of ndb's 122 touching pairs read against Word's
 * re-saves, and the 30 probes of bridge round gold-w19, 9 December 2026). Rule R3: tables that touch - siblings in
 * one story, cell or content control, with nothing between them but bookmarks - are one table, unless</p>
 * <ul>
 * <li>their table style differs (no style is the default table style);</li>
 * <li>their floating position ({@code w:tblpPr}) differs, one floating and the other not;</li>
 * <li>one is right to left ({@code w:bidiVisual}) and the other not;</li>
 * <li>their layout ({@code w:tblLayout}) differs, where a table that states none but has a tracked change of its
 *   properties ({@code w:tblPrChange}) takes the old one's (5fbd8a7228: Word's re-save writes it in);</li>
 * <li>or each has a tracked change of its properties of its own.</li>
 * </ul>
 * <p>A content control around one of them, or a paragraph between them, keeps them apart; so it does here, since
 * neither is then a sibling of the other. Widths, alignment, indentation, borders, cell margins and spacing,
 * shading, {@code w:tblLook}, the caption and description never keep tables apart.</p>
 *
 * <p>The joined table is drawn as Word draws it: A's properties for the whole; one grid uniting both tables'
 * column boundaries, each table from the joined table's left edge (Word places B by neither its indentation nor its
 * alignment: gold-w19 ind, gold-w19b ind-autofit and jc-narrow) or, for fixed tables that {@link FixedTableGrids}
 * then resolves as Word does, B's columns at B's indentation from A's with no width before them, as Word's re-save
 * has them; every row re-spanned onto it with
 * {@code w:gridBefore} and {@code w:gridAfter} where it starts or ends inside it, so that each table's cells keep
 * their own widths and Word's sliver columns appear where their boundaries differ by a little; B's borders, cell
 * margins, spacing, look and alignment (where they differ from A's) as {@code w:tblPrEx} on B's rows, and B's shading
 * on its cells;
 * one border between the tables, not two; A's header rows repeated over B's rows, and B's own {@code w:tblHeader}
 * rows plain, since only a table's first rows head it. Word's re-save drops a bookmark between the tables; here it
 * goes to the start of B's first paragraph, where a link to it still lands.</p>
 *
 * <p>The rule is Word's at row level (CR-098 &#xa7;2.3): rows are one table while they agree in those properties, so
 * Word also splits a table, where its rows read two layouts: a table that states no {@code w:tblLayout} takes its
 * tracked change's old one (fixed) for the rows that have old properties, those carrying a tracked change of their
 * own or a cell's properties; its other rows, inserted ones among them, are autofit. That layout is written in here,
 * and such a table split where its rows change between the two, as Word's re-saves write them (00f467c010,
 * 5fbd8a7228; round rowsplit-w1).</p>
 *
 * <p>Runs before the tracked changes are accepted, rejected or drawn (Word decides on the document as it stands,
 * deleted rows and all) and after the {@code mc:AlternateContent} is resolved. A pair whose rows don't fit their
 * grid, or a table with no grid, is left as it is. With {@code docx4j.convert.out.joinTouchingTables=false} nothing
 * is joined (CR-098 D3).</p>
 *
 * <p>For the export's copy only (the steps' {@code PP_COMMON_DEEP_COPY}): it rewrites the tables it joins.</p>
 *
 * @since 17.3.9
 */
public class TouchingTables {

	private static final Logger log = LoggerFactory.getLogger(TouchingTables.class);

	/** The property that turns the join off (CR-098 D3): {@value}, default true. */
	public static final String PROPERTY = "docx4j.convert.out.joinTouchingTables";

	private static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

	private static final ObjectFactory F = Context.getWmlObjectFactory();

	/** How deep the walk goes into cells, content controls and text boxes. */
	private static final int MAX_DEPTH = 64;

	/** Joins every run of touching tables that Word draws as one, in the package's body, headers, footers, notes and
	 *  comments, their cells, content controls and text boxes.
	 *  @return how many tables were joined to the one before them */
	public static int process(WordprocessingMLPackage wmlPackage) {
		if (wmlPackage == null || !Docx4jProperties.getProperty(PROPERTY, true)) return 0;
		TouchingTables t = new TouchingTables(wmlPackage);
		try {
			t.all(wmlPackage.getMainDocumentPart());
		} catch (RuntimeException e) {
			log.warn("Touching tables not joined: " + e.getMessage(), e);
		}
		if ((t.joins > 0 || t.splits > 0) && log.isDebugEnabled()) {
			log.debug("Joined " + t.joins + " touching tables; split " + t.splits + " where a table's rows have two layouts");
		}
		return t.joins;
	}

	/** Every table of the package, in the stories and in the order this step walks them (a table before the tables in
	 *  its cells), handed to a visitor; nothing is joined.  For {@link FixedTableGrids}. */
	static void forEachTable(WordprocessingMLPackage wmlPackage, java.util.function.Consumer<Tbl> visitor) {
		if (wmlPackage == null || visitor == null) return;
		TouchingTables t = new TouchingTables(wmlPackage);
		t.visitor = visitor;
		t.all(wmlPackage.getMainDocumentPart());
	}

	private final Map<String, Style> styles = new HashMap<String, Style>();
	private final String defaultTableStyle;
	/** Where set, the walk hands each table to it and joins nothing ({@link #forEachTable}). */
	private java.util.function.Consumer<Tbl> visitor;
	private int joins;
	private int splits;
	/** Lone tracked table changes dropped (dropsLoneChange). */
	private int dropped;

	private TouchingTables(WordprocessingMLPackage wmlPackage) {
		// the styles the resolver is over: the package's, or docx4j's defaults held apart (CR-085 D3 (c))
		StyleDefinitionsPart sdp = wmlPackage.getMainDocumentPart() == null ? null
				: wmlPackage.getMainDocumentPart().getStylesForReading();
		String dflt = null;
		if (sdp != null && sdp.getJaxbElement() != null) {
			for (Style s : sdp.getJaxbElement().getStyle()) {
				if (s.getStyleId() != null) styles.put(s.getStyleId(), s);
			}
			try {
				Style d = sdp.getDefaultTableStyle();
				dflt = d == null ? null : d.getStyleId();
			} catch (RuntimeException e) {
				log.debug("No default table style: " + e.getMessage());
			}
		}
		defaultTableStyle = dflt;
	}

	// ---------------------------------------------------------------- stories

	private void all(MainDocumentPart main) {
		if (main == null) return;
		if (main.getJaxbElement() != null && main.getJaxbElement().getBody() != null) {
			blocks(main.getJaxbElement().getBody().getContent(), 0);
		}
		RelationshipsPart rels = main.getRelationshipsPart(false);
		if (rels == null) return;
		for (Relationship rel : rels.getRelationships().getRelationship()) {
			Object part = rels.getPart(rel);
			if (part instanceof HeaderPart && ((HeaderPart) part).getJaxbElement() != null) {
				blocks(((HeaderPart) part).getJaxbElement().getContent(), 0);
			} else if (part instanceof FooterPart && ((FooterPart) part).getJaxbElement() != null) {
				blocks(((FooterPart) part).getJaxbElement().getContent(), 0);
			} else if (part instanceof FootnotesPart && ((FootnotesPart) part).getJaxbElement() != null) {
				for (CTFtnEdn note : ((FootnotesPart) part).getJaxbElement().getFootnote()) blocks(note.getContent(), 0);
			} else if (part instanceof EndnotesPart && ((EndnotesPart) part).getJaxbElement() != null) {
				for (CTFtnEdn note : ((EndnotesPart) part).getJaxbElement().getEndnote()) blocks(note.getContent(), 0);
			} else if (part instanceof CommentsPart && ((CommentsPart) part).getJaxbElement() != null) {
				for (Comments.Comment c : ((CommentsPart) part).getJaxbElement().getComment()) blocks(c.getContent(), 0);
			}
		}
	}

	/** One list of block-level content: its touching tables joined, then the stories inside it walked. */
	private void blocks(List<Object> list, int depth) {
		if (list == null || depth > MAX_DEPTH) return;
		if (visitor == null) joinIn(list);
		for (Object o : new ArrayList<Object>(list)) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tbl) {
				if (visitor != null) visitor.accept((Tbl) u);
				rows(((Tbl) u).getContent(), depth);
			} else if (u instanceof SdtBlock || u instanceof CTCustomXmlBlock) {
				blocks(contentOf(u), depth + 1);
			} else if (u instanceof P) {
				inline(((P) u).getContent(), depth);
			}
		}
	}

	private void rows(List<Object> content, int depth) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tr) {
				cells(((Tr) u).getContent(), depth);
			} else if (u instanceof CTSdtRow || u instanceof CTCustomXmlRow) {
				rows(contentOf(u), depth);
			}
		}
	}

	private void cells(List<Object> content, int depth) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tc) {
				blocks(((Tc) u).getContent(), depth + 1);
			} else if (u instanceof CTSdtCell || u instanceof CTCustomXmlCell) {
				cells(contentOf(u), depth);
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

	/** The text boxes in a paragraph's drawings are stories of their own. */
	private void inline(List<Object> content, int depth) {
		if (depth > MAX_DEPTH) return;
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof R) {
				for (Object c : ((R) u).getContent()) {
					Object v = XmlUtils.unwrap(c);
					if (v instanceof Drawing || v instanceof Pict || v instanceof CTObject || v instanceof AlternateContent) {
						shapes(v, depth, 0);
					}
				}
			} else if (u instanceof ContentAccessor) {
				inline(((ContentAccessor) u).getContent(), depth + 1);
			} else if (u instanceof SdtElement || u instanceof CTCustomXmlElement) {
				inline(contentOf(u), depth + 1);
			}
		}
	}

	private void shapes(Object o, int depth, int level) {
		if (level > MAX_DEPTH || o == null) return;
		Object u = XmlUtils.unwrap(o);
		CTTxbxContent box = textBoxOf(u);
		if (box != null) {
			blocks(box.getContent(), depth + 1);
			return;
		}
		if (u instanceof Text || u instanceof P) return;
		List<Object> children = TraversalUtil.getChildrenImpl(u, McMode.ALL);
		if (children != null) {
			for (Object c : children) shapes(c, depth, level + 1);
		}
	}

	private static CTTxbxContent textBoxOf(Object u) {
		if (u instanceof org.docx4j.vml.CTTextbox) return ((org.docx4j.vml.CTTextbox) u).getTxbxContent();
		CTWordprocessingShape wsp = null;
		if (u instanceof CTWordprocessingShape) wsp = (CTWordprocessingShape) u;
		else if (u instanceof org.docx4j.dml.GraphicData) wsp = ((org.docx4j.dml.GraphicData) u).getWordprocessingShape();
		return wsp == null || wsp.getTxbx() == null ? null : wsp.getTxbx().getTxbxContent();
	}

	// ---------------------------------------------------------------- which tables join

	/** Joins, in one list of blocks, each table with those that touch it and that Word joins to it; first, each
	 *  table whose rows Word reads with two layouts is split where they change. */
	private void joinIn(List<Object> list) {
		for (int i = 0; i < list.size(); i++) {
			Tbl t = tblAt(list, i);
			if (t == null) continue;
			if (dropsLoneChange(t)) dropped++;
			List<Tbl> parts = layoutParts(t);
			if (parts.size() > 1) {
				// the first part is the table itself, in its own wrapper
				for (int k = 1; k < parts.size(); k++) list.add(i + k, wrapLike(parts.get(k)));
				splits += parts.size() - 1;
				i += parts.size() - 1;
			}
		}
		for (int i = 0; i < list.size(); i++) {
			Tbl a = tblAt(list, i);
			if (a == null) continue;
			TblPr prev = a.getTblPr(); // the decision is between neighbours as the document has them
			for (int j = next(list, i); j > i; j = next(list, i)) {
				Tbl b = tblAt(list, j);
				if (b == null) break;
				String why = apartBecause(prev, b.getTblPr());
				if (why != null) {
					if (log.isDebugEnabled()) log.debug("Touching tables kept apart: " + why + " differs");
					break;
				}
				List<Object> between = new ArrayList<Object>(list.subList(i + 1, j));
				TblPr bProps = b.getTblPr();
				if (!join(a, b, between)) break;
				for (int k = j; k > i; k--) list.remove(k);
				joins++;
				prev = bProps; // for B's neighbour: B's own, though its rows have gone into A
			}
		}
	}

	private static Tbl tblAt(List<Object> list, int i) {
		Object u = XmlUtils.unwrap(list.get(i));
		return u instanceof Tbl ? (Tbl) u : null;
	}

	/** The next block after i, past bookmarks (gold-w19 bookmark: joined); -1 at the list's end. */
	private static int next(List<Object> list, int i) {
		int k = i + 1;
		while (k < list.size() && isBookmark(list.get(k))) k++;
		return k < list.size() ? k : -1;
	}

	private static boolean isBookmark(Object o) {
		if (!(o instanceof JAXBElement)) return false;
		String name = ((JAXBElement<?>) o).getName().getLocalPart();
		return "bookmarkStart".equals(name) || "bookmarkEnd".equals(name);
	}

	/** Why Word keeps two touching tables with these properties apart (R3), or null where it joins them. */
	String apartBecause(TblPr pa, TblPr pb) {
		if (!Objects.equals(styleId(pa), styleId(pb))) return "tblStyle";
		if (!sameFloat(pa == null ? null : pa.getTblpPr(), pb == null ? null : pb.getTblpPr())) return "tblpPr";
		if (isOn(pa == null ? null : pa.getBidiVisual()) != isOn(pb == null ? null : pb.getBidiVisual())) return "bidiVisual";
		if (layout(pa) != layout(pb)) return "tblLayout";
		if (pa != null && pa.getTblPrChange() != null && pb != null && pb.getTblPrChange() != null) return "tblPrChange";
		return null;
	}

	private String styleId(TblPr p) {
		if (p != null && p.getTblStyle() != null && p.getTblStyle().getVal() != null
				&& !p.getTblStyle().getVal().isEmpty()) {
			return p.getTblStyle().getVal();
		}
		return defaultTableStyle;
	}

	private static boolean sameFloat(CTTblPPr a, CTTblPPr b) {
		if (a == null || b == null) return a == b;
		return Objects.equals(a.getLeftFromText(), b.getLeftFromText())
				&& Objects.equals(a.getRightFromText(), b.getRightFromText())
				&& Objects.equals(a.getTopFromText(), b.getTopFromText())
				&& Objects.equals(a.getBottomFromText(), b.getBottomFromText())
				&& Objects.equals(a.getVertAnchor(), b.getVertAnchor())
				&& Objects.equals(a.getHorzAnchor(), b.getHorzAnchor())
				&& Objects.equals(a.getTblpXSpec(), b.getTblpXSpec())
				&& Objects.equals(a.getTblpX(), b.getTblpX())
				&& Objects.equals(a.getTblpYSpec(), b.getTblpYSpec())
				&& Objects.equals(a.getTblpY(), b.getTblpY());
	}

	/** A table's layout as Word reads it: its own, or where it states none, its tracked change's old one. */
	static STTblLayoutType layout(TblPr p) {
		CTTblLayoutType l = p == null ? null : p.getTblLayout();
		if (l == null && p != null && p.getTblPrChange() != null && p.getTblPrChange().getTblPr() != null) {
			l = p.getTblPrChange().getTblPr().getTblLayout();
		}
		return l != null && l.getType() == STTblLayoutType.FIXED ? STTblLayoutType.FIXED : STTblLayoutType.AUTOFIT;
	}

	private static boolean isOn(BooleanDefaultTrue b) {
		return b != null && b.isVal();
	}

	// ---------------------------------------------------------------- a table's rows with two layouts

	/**
	 * A table whose {@code w:tblPr} states no layout but whose tracked change's old one is fixed: Word reads fixed the
	 * rows that have old properties, those carrying a tracked change of their own properties or of a cell's
	 * ({@link #hasOldProperties}), and autofit the others, inserted, deleted or plain (CR-098 &#xa7;2.3: the rule at
	 * row level gives Word's re-save's table count for all 872 ndb documents; 00f467c010, 5fbd8a7228).  Word draws the
	 * two as separate tables, and its re-save writes them so: the fixed rows with {@code w:tblLayout} fixed written in
	 * and the tracked change kept, the others without either.  So here: the layout written in, and the table split
	 * where its rows change between the two.  Until 17.3.10 the split was between inserted rows and the rest, which
	 * agrees on a compare's tables, where every row not inserted carries a {@code w:trPrChange}, but not elsewhere
	 * (core-ts's tt-0b-split, 2026-12-21: a plain row after the changed one autofit; round rowsplit-w1).  Rows in a
	 * row-level content control or custom XML keep the table whole.  A floating table splits too, each part with the
	 * table's {@code w:tblpPr}, as Word's re-save writes it (bridge round gold-w24, 2026-12-11: four tables at the one
	 * position, text- and page-anchored alike); the export places them as Word does (CR-032 phase 6).  Until 17.3.9's
	 * CR-032 step 3 a floating table was left whole: docx4j drew its parts at one position, one over another, on one
	 * page (ec4df76243: 7 pages where Word has 8; CR-098 &#xa7;4.1).
	 * @return the table (its layout written in where Word reads it from the old one), or the parts it splits into
	 */
	private static List<Tbl> layoutParts(Tbl t) {
		List<Tbl> one = Collections.singletonList(t);
		TblPr p = t.getTblPr();
		if (p == null || p.getTblLayout() != null || p.getTblPrChange() == null
				|| p.getTblPrChange().getTblPr() == null) {
			return one;
		}
		CTTblLayoutType old = p.getTblPrChange().getTblPr().getTblLayout();
		if (old == null || old.getType() != STTblLayoutType.FIXED) return one;
		// the rows, each with the markup before it; fixed (it has old properties) or not
		List<List<Object>> groups = new ArrayList<List<Object>>();
		List<Boolean> fixed = new ArrayList<Boolean>();
		List<Object> pending = new ArrayList<Object>();
		for (Object o : t.getContent()) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof CTSdtRow || u instanceof CTCustomXmlRow) {
				p.setTblLayout(XmlUtils.deepCopy(old));
				return one;
			}
			pending.add(o);
			if (!(u instanceof Tr)) continue;
			boolean f = hasOldProperties((Tr) u);
			if (groups.isEmpty() || fixed.get(fixed.size() - 1) != f) {
				groups.add(new ArrayList<Object>());
				fixed.add(f);
			}
			groups.get(groups.size() - 1).addAll(pending);
			pending.clear();
		}
		if (groups.isEmpty()) return one;
		groups.get(groups.size() - 1).addAll(pending); // markup after the last row
		if (groups.size() == 1) {
			if (fixed.get(0)) p.setTblLayout(XmlUtils.deepCopy(old));
			return one;
		}
		List<Tbl> parts = new ArrayList<Tbl>();
		boolean regrid = cellsFillWidth(t, rowsOf(t)); // read before the rows are shared out
		TblPr pristine = XmlUtils.deepCopy(p); // each part's from the table's as it was
		TblGrid pristineGrid = t.getTblGrid() == null ? null : XmlUtils.deepCopy(t.getTblGrid());
		for (int g = 0; g < groups.size(); g++) {
			Tbl part = g == 0 ? t : F.createTbl();
			if (g > 0) {
				part.setTblPr(XmlUtils.deepCopy(pristine));
				if (pristineGrid != null) part.setTblGrid(XmlUtils.deepCopy(pristineGrid));
			}
			if (fixed.get(g)) {
				part.getTblPr().setTblLayout(XmlUtils.deepCopy(old));
			} else {
				// as Word's re-save writes it (rowsplit-w1): neither the layout nor the tracked changes, the grid's too
				part.getTblPr().setTblPrChange(null);
				part.getTblPr().setTblLayout(null);
				if (part.getTblGrid() != null) part.getTblGrid().setTblGridChange(null);
			}
			parts.add(part);
		}
		// each part's rows; the first part keeps t's own list, emptied of the others' rows
		List<Object> content = t.getContent();
		content.clear();
		content.addAll(groups.get(0));
		for (int g = 1; g < groups.size(); g++) parts.get(g).getContent().addAll(groups.get(g));
		if (regrid) for (Tbl part : parts) regridFromCells(part);
		return parts;
	}

	/**
	 * A part of a table split where its rows' layouts change, its grid as Word's re-save writes it: where every row's
	 * cells have widths in twips that fill the table's width, the grid is their boundaries, every row's united; each cell spans
	 * the columns it covers; and no row starts or ends inside the grid, the {@code w:gridBefore} and
	 * {@code w:gridAfter} (and their widths) a compare's merged grid left on its rows gone.  Measured on ec4df76243's
	 * re-save (2026-12-11): the compare's table, grid 1004 2607 5209 2981 2959, its kept rows' cells 1075 3870 8190 1625
	 * with a {@code w:gridAfter} of 5395, becomes four tables on 1075 3870 8190 1625 (the first on 1075 13685), every
	 * row's slot gone.  On the merged grid docx4j set each part's cells narrower and its rows taller than Word's (the
	 * split original 158 lines against the re-save's 242).  Only where every row of the table, before the split, has
	 * cells that fill its width ({@link #cellsFillWidth}): where some don't, Word's re-save keeps a merged grid for the
	 * parts, which {@link FixedTableGrids} resolves (aeb0ace263, rows of 10116 and 10951 in a 10116 table: re-gridded
	 * from its cells, 323 lines fell to 232, gate x669).  A part whose cells don't fill its width, or state no width
	 * in twips, keeps its grid.
	 * @since 17.3.9 (CR-032 phase 6, step 3)
	 */
	/** Whether every row's cells have widths in twips that fill the table's width (to 2 twips). */
	private static boolean cellsFillWidth(Tbl t, List<Row> rows) {
		TblPr p = t.getTblPr();
		if (p == null || p.getTblW() == null || p.getTblW().getW() == null || !TblWidth.TYPE_DXA.equals(p.getTblW().getType())) {
			return false;
		}
		long width = p.getTblW().getW().longValue();
		if (width <= 0 || rows.isEmpty()) return false;
		for (Row r : rows) {
			if (r.cells.isEmpty()) return false;
			long sum = 0;
			for (Tc tc : r.cells) {
				TblWidth w = tc.getTcPr() == null ? null : tc.getTcPr().getTcW();
				if (w == null || w.getW() == null || !TblWidth.TYPE_DXA.equals(w.getType()) || w.getW().longValue() <= 0) return false;
				sum += w.getW().longValue();
			}
			if (Math.abs(sum - width) > 2) return false;
		}
		return true;
	}

	private static void regridFromCells(Tbl part) {
		TblPr p = part.getTblPr();
		if (p == null || p.getTblW() == null || p.getTblW().getW() == null || !TblWidth.TYPE_DXA.equals(p.getTblW().getType())) {
			return;
		}
		long width = p.getTblW().getW().longValue();
		if (width <= 0 || part.getTblGrid() == null) return;
		List<Row> rows = rowsOf(part);
		if (rows.isEmpty()) return;
		java.util.TreeSet<Long> bounds = new java.util.TreeSet<Long>();
		List<long[]> rowBounds = new ArrayList<long[]>();
		for (Row r : rows) {
			if (r.cells.isEmpty()) return;
			long[] b = new long[r.cells.size() + 1];
			int i = 1;
			for (Tc tc : r.cells) {
				TblWidth w = tc.getTcPr() == null ? null : tc.getTcPr().getTcW();
				if (w == null || w.getW() == null || !TblWidth.TYPE_DXA.equals(w.getType()) || w.getW().longValue() <= 0) return;
				b[i] = b[i - 1] + w.getW().longValue();
				i++;
			}
			if (Math.abs(b[b.length - 1] - width) > 2) return; // the cells don't fill the table
			rowBounds.add(b);
		}
		for (long[] b : rowBounds) {
			for (int i = 0; i < b.length - 1; i++) bounds.add(b[i]);
		}
		bounds.add(width);
		List<Long> union = new ArrayList<Long>(bounds);
		List<TblGridCol> cols = part.getTblGrid().getGridCol();
		cols.clear();
		for (int k = 1; k < union.size(); k++) {
			TblGridCol c = F.createTblGridCol();
			c.setW(BigInteger.valueOf(union.get(k) - union.get(k - 1)));
			cols.add(c);
		}
		for (int r = 0; r < rows.size(); r++) {
			long[] b = rowBounds.get(r);
			b[b.length - 1] = width;
			List<Tc> cells = rows.get(r).cells;
			for (int i = 0; i < cells.size(); i++) {
				int from = Collections.binarySearch(union, b[i]);
				int to = Collections.binarySearch(union, b[i + 1]);
				setSpan(cells.get(i), Math.max(1, to - from));
			}
			setGrid(rows.get(r).tr, 0, 0, 0, 0);
		}
	}

	/**
	 * Word drops, on opening a document, a tracked change of a table's properties ({@code w:tblPrChange}) where the
	 * table carries fewer than two of the tracked changes a compare writes with it: of its grid
	 * ({@code w:tblGridChange}), of a row ({@code w:trPrChange}), of a cell ({@code w:tcPrChange}).  Its re-save has
	 * no tracked change.  Measured: bridge round gold-w24 (2026-12-11, probe tblpr-only: the old layout fixed, the
	 * table stating none, one table and autofit; the compare's markup, or it without any one of the three, splits into
	 * four); gold-w19's tracked-old and tracked-deleted; core-ts's Office JS rounds tt-b12 and td-07 (2026-12-21/22: a
	 * table stating fixed whose old properties state no layout, the change dropped before any edit, and two such
	 * touching tables joined).  Whether one of the three is enough is not measured, nor met in ndb, whose 45
	 * compare-shaped tables carry the grid's and the cells' at the least.  So here: the tracked change dropped, as Word
	 * drops it, before the table's layout and its neighbours are read.  Until 17.3.10 only one whose old layout was
	 * fixed, in a table stating none, was dropped, so two touching tables each with such a change were kept apart.
	 * @return whether it was dropped
	 * @since 17.3.9 (CR-032 phase 6, step 3)
	 */
	static boolean dropsLoneChange(Tbl t) {
		TblPr p = t.getTblPr();
		if (p == null || p.getTblPrChange() == null) return false;
		if (structureChanges(t) >= 2) return false;
		p.setTblPrChange(null);
		return true;
	}

	/** How many of the three a table carries: a tracked change of its grid, of one of its rows, of one of its cells. */
	private static int structureChanges(Tbl t) {
		boolean grid = t.getTblGrid() != null && t.getTblGrid().getTblGridChange() != null;
		boolean row = false, cell = false;
		for (Row r : rowsOf(t)) {
			if (r.tr.getTrPr() != null && r.tr.getTrPr().getTrPrChange() != null) row = true;
			for (Tc tc : r.cells) {
				if (tc.getTcPr() != null && tc.getTcPr().getTcPrChange() != null) cell = true;
			}
		}
		return (grid ? 1 : 0) + (row ? 1 : 0) + (cell ? 1 : 0);
	}

	/**
	 * Whether Word gives a row its table's old properties: where it carries a tracked change of its own properties
	 * ({@code w:trPrChange}) or of one of its cells' ({@code w:tcPrChange}), whether or not it is inserted or deleted
	 * (round rowsplit-w1, 2026-12-22: a deleted row with neither autofit, with a row change fixed; one cell's change
	 * enough; an inserted row with a row change fixed; core-ts's tt-0b-split, 2026-12-21: plain rows autofit).
	 */
	private static boolean hasOldProperties(Tr tr) {
		if (tr.getTrPr() != null && tr.getTrPr().getTrPrChange() != null) return true;
		List<Tc> cells = new ArrayList<Tc>();
		collectCells(tr.getContent(), cells);
		for (Tc tc : cells) {
			if (tc.getTcPr() != null && tc.getTcPr().getTcPrChange() != null) return true;
		}
		return false;
	}

	/** A new table for a block list, as a w:tbl element. */
	private static Object wrapLike(Tbl t) {
		return F.createCTFtnEdnTbl(t);
	}

	// ---------------------------------------------------------------- the join

	/** A row and its cells, each cell's first grid column in its own table's grid. */
	private static final class Row {
		final Tr tr;
		final List<Tc> cells = new ArrayList<Tc>();
		int gridBefore;
		Row(Tr tr) { this.tr = tr; }
		int columns() {
			int n = gridBefore;
			for (Tc tc : cells) n += span(tc);
			return n;
		}
	}

	/**
	 * B's rows into A, on one grid.
	 * @param between the bookmarks between the two tables
	 * @return false where the tables can't be put on one grid (no grid, or rows that don't fit theirs): left apart
	 */
	private boolean join(Tbl a, Tbl b, List<Object> between) {
		long[] ga = grid(a), gb = grid(b);
		if (ga.length == 0 || gb.length == 0) return false;
		List<Row> rowsA = rowsOf(a), rowsB = rowsOf(b);
		for (Row r : rowsA) if (r.columns() > ga.length) return false;
		for (Row r : rowsB) if (r.columns() > gb.length) return false;
		if (a.getTblPr() == null) a.setTblPr(F.createTblPr());
		TblPr pa = a.getTblPr(), pb = b.getTblPr() == null ? F.createTblPr() : b.getTblPr();

		// Word places B by neither its indentation nor its alignment (gold-w19 ind, gold-w19b ind-autofit and
		// jc-narrow: B drawn within 0.3pt of A's left edge), but its re-save has the grid of B's columns at B's
		// indentation from A's: A's rows w:gridAfter with w:wAfter the overhang, B's rows w:gridBefore with no
		// width. Fixed tables are put on that grid, for FixedTableGrids to resolve as Word does (ind: 4181, 4181,
		// 664 where Word wrote 6, 4178, 4178, 664; B's first column from the left edge, both narrowed by the
		// indentation). Otherwise each table from the joined table's left edge.
		long[] ba = boundaries(0, ga), bb = boundaries(indentOver(a, b), gb);
		TreeSet<Long> all = new TreeSet<Long>();
		for (long x : ba) all.add(x);
		for (long x : bb) all.add(x);
		List<Long> union = new ArrayList<Long>(all);

		respan(rowsA, ba, union);
		respan(rowsB, bb, union);

		TblGrid g = a.getTblGrid();
		if (g == null) {
			g = F.createTblGrid();
			a.setTblGrid(g);
		}
		g.getGridCol().clear();
		for (int k = 0; k + 1 < union.size(); k++) {
			TblGridCol col = F.createTblGridCol();
			col.setW(BigInteger.valueOf(union.get(k + 1) - union.get(k)));
			g.getGridCol().add(col);
		}
		exceptions(pa, pb, rowsB);
		if (pa.getTblCaption() == null && pb.getTblCaption() != null) pa.setTblCaption(pb.getTblCaption());
		if (pa.getTblDescription() == null && pb.getTblDescription() != null) pa.setTblDescription(pb.getTblDescription());
		headerRowsPlain(rowsA, rowsB);

		// the bookmarks between them: to the start of B's first paragraph
		P first = firstParagraph(rowsB);
		if (first != null) {
			first.getContent().addAll(0, between);
		} else {
			a.getContent().addAll(between);
		}
		for (Object o : new ArrayList<Object>(b.getContent())) a.getContent().add(o);
		b.getContent().clear();
		return true;
	}

	private static long[] grid(Tbl t) {
		if (t.getTblGrid() == null) return new long[0];
		List<TblGridCol> cols = t.getTblGrid().getGridCol();
		long[] g = new long[cols.size()];
		for (int i = 0; i < g.length; i++) {
			BigInteger w = cols.get(i).getW();
			g[i] = w == null ? 0 : w.longValue();
		}
		return g;
	}


	/** How far right of A's left edge B's is by their indentations, in twips, where the pair is one
	 *  {@link FixedTableGrids} will resolve (both fixed, readable, the step on) and B's is the further right; else 0. */
	private static long indentOver(Tbl a, Tbl b) {
		if (!FixedTableGrids.enabled()) return 0;
		if (layout(a.getTblPr()) != STTblLayoutType.FIXED || layout(b.getTblPr()) != STTblLayoutType.FIXED) return 0;
		if (!FixedTableGrids.readableAlone(a) || !FixedTableGrids.readableAlone(b)) return 0;
		return Math.max(0, indent(b.getTblPr()) - indent(a.getTblPr()));
	}

	private static long indent(TblPr p) {
		TblWidth ind = p == null ? null : p.getTblInd();
		if (ind == null || ind.getW() == null) return 0;
		return ind.getType() == null || TblWidth.TYPE_DXA.equals(ind.getType()) ? ind.getW().longValue() : 0;
	}

	private static long[] boundaries(long x, long[] g) {
		long[] b = new long[g.length + 1];
		b[0] = x;
		for (int i = 0; i < g.length; i++) b[i + 1] = b[i] + g[i];
		return b;
	}




	private static List<Row> rowsOf(Tbl t) {
		List<Row> rows = new ArrayList<Row>();
		collectRows(t.getContent(), rows);
		return rows;
	}

	private static void collectRows(List<Object> content, List<Row> rows) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tr) {
				Row r = new Row((Tr) u);
				r.gridBefore = gridValue((Tr) u, "gridBefore");
				collectCells(((Tr) u).getContent(), r.cells);
				rows.add(r);
			} else if (u instanceof CTSdtRow || u instanceof CTCustomXmlRow) {
				collectRows(contentOf(u), rows);
			}
		}
	}

	private static void collectCells(List<Object> content, List<Tc> cells) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tc) {
				cells.add((Tc) u);
			} else if (u instanceof CTSdtCell || u instanceof CTCustomXmlCell) {
				collectCells(contentOf(u), cells);
			}
		}
	}

	private static int span(Tc tc) {
		TcPr p = tc.getTcPr();
		if (p == null || p.getGridSpan() == null || p.getGridSpan().getVal() == null) return 1;
		return Math.max(1, p.getGridSpan().getVal().intValue());
	}

	private static int gridValue(Tr tr, String name) {
		TrPr p = tr.getTrPr();
		if (p == null) return 0;
		for (JAXBElement<?> e : p.getCnfStyleOrDivIdOrGridBefore()) {
			if (!name.equals(e.getName().getLocalPart())) continue;
			Object v = e.getValue();
			BigInteger n = v instanceof CTTrPrBase.GridBefore ? ((CTTrPrBase.GridBefore) v).getVal()
					: v instanceof CTTrPrBase.GridAfter ? ((CTTrPrBase.GridAfter) v).getVal() : null;
			return n == null ? 0 : n.intValue();
		}
		return 0;
	}

	/** Each row's cells re-spanned onto the union grid, with gridBefore and gridAfter (and their widths) where the
	 *  row starts or ends inside it. */
	private static void respan(List<Row> rows, long[] own, List<Long> union) {
		int last = union.size() - 1;
		for (Row r : rows) {
			if (r.cells.isEmpty()) continue;
			int col = r.gridBefore;
			int before = Collections.binarySearch(union, own[col]);
			for (Tc tc : r.cells) {
				int s = span(tc);
				int from = Collections.binarySearch(union, own[col]);
				int to = Collections.binarySearch(union, own[col + s]);
				setSpan(tc, Math.max(1, to - from));
				col += s;
			}
			int end = Collections.binarySearch(union, own[col]);
			// the width before is the row's own within its table: none for B's rows at B's indentation (written 0,
			// where Word's re-save writes none, so that FixedTableGrids reads no width from the grid)
			setGrid(r.tr, before, own[r.gridBefore] - own[0], last - end, union.get(last) - own[col]);
		}
	}

	private static void setSpan(Tc tc, int span) {
		if (span <= 1) {
			if (tc.getTcPr() != null) tc.getTcPr().setGridSpan(null);
			return;
		}
		if (tc.getTcPr() == null) tc.setTcPr(F.createTcPr());
		TcPrInner.GridSpan gs = F.createTcPrInnerGridSpan();
		gs.setVal(BigInteger.valueOf(span));
		tc.getTcPr().setGridSpan(gs);
	}

	private static void setGrid(Tr tr, int gridBefore, long wBefore, int gridAfter, long wAfter) {
		TrPr p = tr.getTrPr();
		if (p == null) {
			if (gridBefore == 0 && gridAfter == 0) return;
			p = F.createTrPr();
			tr.setTrPr(p);
		}
		List<JAXBElement<?>> list = p.getCnfStyleOrDivIdOrGridBefore();
		for (int i = list.size() - 1; i >= 0; i--) {
			String n = list.get(i).getName().getLocalPart();
			if ("gridBefore".equals(n) || "gridAfter".equals(n) || "wBefore".equals(n) || "wAfter".equals(n)) list.remove(i);
		}
		int at = 0;
		if (gridBefore > 0) {
			CTTrPrBase.GridBefore gb = F.createCTTrPrBaseGridBefore();
			gb.setVal(BigInteger.valueOf(gridBefore));
			list.add(at++, F.createCTTrPrBaseGridBefore(gb));
		}
		if (gridAfter > 0) {
			CTTrPrBase.GridAfter ga = F.createCTTrPrBaseGridAfter();
			ga.setVal(BigInteger.valueOf(gridAfter));
			list.add(at++, F.createCTTrPrBaseGridAfter(ga));
		}
		if (gridBefore > 0) list.add(at++, F.createCTTrPrBaseWBefore(dxa(wBefore)));
		if (gridAfter > 0) list.add(at++, F.createCTTrPrBaseWAfter(dxa(wAfter)));
	}

	private static TblWidth dxa(long w) {
		TblWidth t = F.createTblWidth();
		t.setW(BigInteger.valueOf(w));
		t.setType(TblWidth.TYPE_DXA);
		return t;
	}

	// ---------------------------------------------------------------- B's own properties

	/**
	 * B's properties that differ from A's, kept for B's rows as Word's re-save keeps them (gold-w19): borders, cell
	 * margins, cell spacing and look as {@code w:tblPrEx} (a row's own exception stays), shading on B's cells (the
	 * table writers paint a table's shading cell by cell, and read none from {@code w:tblPrEx}).  Where A states one
	 * directly and B none, B's comes from their (shared) table style.
	 */
	private void exceptions(TblPr pa, TblPr pb, List<Row> rowsB) {
		String style = styleId(pb);
		TblBorders borders = differs(pa.getTblBorders(), pb.getTblBorders(), "tblBorders", TblBorders.class)
				? bordersFor(pb.getTblBorders(), pa.getTblBorders(), style) : null;
		CTTblCellMar mar = differs(pa.getTblCellMar(), pb.getTblCellMar(), "tblCellMar", CTTblCellMar.class)
				? marginsFor(pb.getTblCellMar(), pa.getTblCellMar(), style) : null;
		TblWidth spacing = differs(pa.getTblCellSpacing(), pb.getTblCellSpacing(), "tblCellSpacing", TblWidth.class)
				? (pb.getTblCellSpacing() != null ? pb.getTblCellSpacing() : orStyle(styleTblPr(style, "tblCellSpacing"), dxa(0)))
				: null;
		org.docx4j.wml.CTTblLook look = differs(pa.getTblLook(), pb.getTblLook(), "tblLook", org.docx4j.wml.CTTblLook.class)
				? pb.getTblLook() : null;
		// written as Word writes it (gold-w19 jc, gold-w19b jc-narrow), though Word draws B's rows where the grid puts
		// them, not aligned by it
		Jc jc = differs(pa.getJc(), pb.getJc(), "jc", Jc.class) ? pb.getJc() : null;
		CTShd shd = differs(pa.getShd(), pb.getShd(), "shd", CTShd.class)
				? (pb.getShd() != null ? pb.getShd() : orStyle(styleTblPr(style, "shd"), clearShd())) : null;
		if (borders == null && mar == null && spacing == null && look == null && jc == null && shd == null) return;
		for (Row r : rowsB) {
			if (borders != null || mar != null || spacing != null || look != null || jc != null) {
				CTTblPrEx ex = r.tr.getTblPrEx();
				if (ex == null) {
					ex = F.createCTTblPrEx();
					r.tr.setTblPrEx(ex);
				}
				if (borders != null && ex.getTblBorders() == null) ex.setTblBorders(XmlUtils.deepCopy(borders));
				if (mar != null && ex.getTblCellMar() == null) ex.setTblCellMar(XmlUtils.deepCopy(mar));
				if (spacing != null && ex.getTblCellSpacing() == null) ex.setTblCellSpacing(XmlUtils.deepCopy(spacing));
				if (look != null && ex.getTblLook() == null) ex.setTblLook(XmlUtils.deepCopy(look));
				if (jc != null && ex.getJc() == null) ex.setJc(XmlUtils.deepCopy(jc));
			}
			if (shd != null) {
				for (Tc tc : r.cells) {
					if (tc.getTcPr() == null) tc.setTcPr(F.createTcPr());
					if (tc.getTcPr().getShd() == null) tc.getTcPr().setShd(XmlUtils.deepCopy(shd));
				}
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static <T> T orStyle(Object fromStyle, T otherwise) {
		return fromStyle == null ? otherwise : (T) fromStyle;
	}

	private static CTShd clearShd() {
		CTShd s = F.createCTShd();
		s.setVal(STShd.CLEAR);
		s.setColor("auto");
		s.setFill("auto");
		return s;
	}

	/** B's borders, side by side: its own where it states one, else (where A states that side) its style's, or none. */
	private TblBorders bordersFor(TblBorders own, TblBorders a, String style) {
		TblBorders fromStyle = (TblBorders) styleTblPr(style, "tblBorders");
		TblBorders t = F.createTblBorders();
		t.setTop(side(own == null ? null : own.getTop(), a == null ? null : a.getTop(), fromStyle == null ? null : fromStyle.getTop()));
		t.setLeft(side(own == null ? null : own.getLeft(), a == null ? null : a.getLeft(), fromStyle == null ? null : fromStyle.getLeft()));
		t.setBottom(side(own == null ? null : own.getBottom(), a == null ? null : a.getBottom(), fromStyle == null ? null : fromStyle.getBottom()));
		t.setRight(side(own == null ? null : own.getRight(), a == null ? null : a.getRight(), fromStyle == null ? null : fromStyle.getRight()));
		t.setInsideH(side(own == null ? null : own.getInsideH(), a == null ? null : a.getInsideH(), fromStyle == null ? null : fromStyle.getInsideH()));
		t.setInsideV(side(own == null ? null : own.getInsideV(), a == null ? null : a.getInsideV(), fromStyle == null ? null : fromStyle.getInsideV()));
		return t;
	}

	private static CTBorder side(CTBorder own, CTBorder a, CTBorder fromStyle) {
		if (own != null) return own;
		if (a == null) return null; // A says nothing: the style's stands for both
		if (fromStyle != null) return fromStyle;
		CTBorder none = F.createCTBorder(); // as Word's re-save writes it (gold-w19 borders)
		none.setVal(org.docx4j.wml.STBorder.NONE);
		none.setSz(BigInteger.ZERO);
		none.setSpace(BigInteger.ZERO);
		none.setColor("auto");
		return none;
	}

	/** B's cell margins, side by side as its borders; Word's defaults (0, 108, 0, 108) under the style's. */
	private CTTblCellMar marginsFor(CTTblCellMar own, CTTblCellMar a, String style) {
		CTTblCellMar fromStyle = (CTTblCellMar) styleTblPr(style, "tblCellMar");
		CTTblCellMar m = F.createCTTblCellMar();
		m.setTop(margin(own == null ? null : own.getTop(), a == null ? null : a.getTop(), fromStyle == null ? null : fromStyle.getTop(), 0));
		m.setLeft(margin(own == null ? null : own.getLeft(), a == null ? null : a.getLeft(), fromStyle == null ? null : fromStyle.getLeft(), 108));
		m.setBottom(margin(own == null ? null : own.getBottom(), a == null ? null : a.getBottom(), fromStyle == null ? null : fromStyle.getBottom(), 0));
		m.setRight(margin(own == null ? null : own.getRight(), a == null ? null : a.getRight(), fromStyle == null ? null : fromStyle.getRight(), 108));
		return m;
	}

	private static TblWidth margin(TblWidth own, TblWidth a, TblWidth fromStyle, long dflt) {
		if (own != null) return own;
		if (a == null) return null;
		return fromStyle != null ? fromStyle : dxa(dflt);
	}

	/** A table property from a table style or the styles it is based on. */
	private Object styleTblPr(String styleId, String name) {
		java.util.Set<String> seen = new java.util.HashSet<String>();
		String id = styleId;
		while (id != null && seen.add(id)) {
			Style s = styles.get(id);
			if (s == null) return null;
			CTTblPrBase p = s.getTblPr();
			if (p != null) {
				Object v = "tblBorders".equals(name) ? p.getTblBorders() : "tblCellMar".equals(name) ? p.getTblCellMar()
						: "tblCellSpacing".equals(name) ? p.getTblCellSpacing() : "shd".equals(name) ? p.getShd() : null;
				if (v != null) return v;
			}
			id = s.getBasedOn() == null ? null : s.getBasedOn().getVal();
		}
		return null;
	}

	/** Whether two properties differ, compared as the XML they write. */
	private static <T> boolean differs(T a, T b, String name, Class<T> type) {
		if (a == null || b == null) return a != b;
		return !xml(a, name, type).equals(xml(b, name, type));
	}

	private static <T> String xml(T o, String name, Class<T> type) {
		return XmlUtils.marshaltoString(new JAXBElement<T>(new QName(W, name), type, o), true, false);
	}

	/** B's w:tblHeader rows: plain in the joined table, unless every row before them heads it too (only a table's
	 *  first rows head it). */
	private static void headerRowsPlain(List<Row> rowsA, List<Row> rowsB) {
		boolean leading = true;
		for (Row r : rowsA) leading = leading && isHeader(r.tr);
		for (Row r : rowsB) {
			if (leading && isHeader(r.tr)) continue;
			leading = false;
			TrPr p = r.tr.getTrPr();
			if (p == null) continue;
			List<JAXBElement<?>> list = p.getCnfStyleOrDivIdOrGridBefore();
			for (int i = list.size() - 1; i >= 0; i--) {
				if ("tblHeader".equals(list.get(i).getName().getLocalPart())) list.remove(i);
			}
		}
	}

	private static boolean isHeader(Tr tr) {
		TrPr p = tr.getTrPr();
		if (p == null) return false;
		for (JAXBElement<?> e : p.getCnfStyleOrDivIdOrGridBefore()) {
			if ("tblHeader".equals(e.getName().getLocalPart())) {
				Object v = e.getValue();
				return !(v instanceof BooleanDefaultTrue) || ((BooleanDefaultTrue) v).isVal();
			}
		}
		return false;
	}

	private static P firstParagraph(List<Row> rows) {
		for (Row r : rows) {
			for (Tc tc : r.cells) {
				for (Object o : tc.getContent()) {
					Object u = XmlUtils.unwrap(o);
					if (u instanceof P) return (P) u;
				}
			}
		}
		return null;
	}
}
