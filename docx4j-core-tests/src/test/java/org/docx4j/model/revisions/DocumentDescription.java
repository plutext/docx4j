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
package org.docx4j.model.revisions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.math.CTCtrlPr;
import org.docx4j.math.CTR;
import org.docx4j.mce.AlternateContent;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTBookmark;
import org.docx4j.wml.CTFtnEdn;
import org.docx4j.wml.CTFtnEdnRef;
import org.docx4j.wml.CTMathRunTrackChange;
import org.docx4j.wml.CTRel;
import org.docx4j.wml.CTTrackChange;
import org.docx4j.wml.CTTxbxContent;
import org.docx4j.wml.CommentRangeEnd;
import org.docx4j.wml.CommentRangeStart;
import org.docx4j.wml.Comments;
import org.docx4j.wml.P;
import org.docx4j.wml.PPr;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.R;
import org.docx4j.wml.RPr;
import org.docx4j.wml.STFtnEdn;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;

/**
 * A document described for comparison with Word's saves (CR-043 section 3.5): each story's
 * paragraphs - style, alignment, indent, list, the mark's revision - with their text in runs of one
 * formatting and one revision (adjacent runs merged, since Word resplits runs on save); tables with
 * their table, row and cell properties, notes, comments, text boxes, equations, bookmarks, and each
 * section's properties and effective headers and footers. What Word's save normalises does not
 * show: ids, dates, rsids, field codes (a field is its result, so an accepted HYPERLINK field and
 * Word's {@code w:hyperlink} read alike), whether a section's header reference is explicit or
 * inherited, the order of comments, list numbers, empty headers, footers and notes parts, and the
 * defaults Word writes out (a table's {@code w:tblLook}, a cell's {@code w:tcW} auto 0, a section's
 * {@code w:cols w:space="720"}, a row's {@code w:tblPrEx} repeating the table or holding zero top
 * and bottom cell margins).
 */
public final class DocumentDescription {

	private final StringBuilder out = new StringBuilder();
	/** Whether table, row, cell and section properties and their records ({@code *PrChange}) show. */
	private final boolean records;

	private DocumentDescription(boolean records) {
		this.records = records;
	}

	public static String of(WordprocessingMLPackage pkg) {
		return of(pkg, true);
	}

	public static String of(WordprocessingMLPackage pkg, boolean records) {
		DocumentDescription d = new DocumentDescription(records);
		d.describe(pkg);
		return d.out.toString();
	}

	private void describe(WordprocessingMLPackage pkg) {
		MainDocumentPart main = pkg.getMainDocumentPart();
		line(0, "== main");
		blocks(main.getJaxbElement().getBody().getContent(), 0);
		if (main.getFootnotesPart() != null && hasNotes(main.getFootnotesPart().getJaxbElement().getFootnote())) {
			line(0, "== footnotes");
			for (CTFtnEdn note : main.getFootnotesPart().getJaxbElement().getFootnote()) {
				if (note.getType() != null && note.getType() != STFtnEdn.NORMAL) continue;
				line(1, "-- note");
				blocks(note.getContent(), 1);
			}
		}
		if (main.getEndNotesPart() != null && hasNotes(main.getEndNotesPart().getJaxbElement().getEndnote())) {
			line(0, "== endnotes");
			for (CTFtnEdn note : main.getEndNotesPart().getJaxbElement().getEndnote()) {
				if (note.getType() != null && note.getType() != STFtnEdn.NORMAL) continue;
				line(1, "-- note");
				blocks(note.getContent(), 1);
			}
		}
		if (main.getCommentsPart() != null) {
			line(0, "== comments");
			// Word writes the comments in the order of their anchors: compared as a sorted set
			List<String> comments = new ArrayList<String>();
			for (Comments.Comment c : main.getCommentsPart().getJaxbElement().getComment()) {
				DocumentDescription inner = new DocumentDescription(records);
				inner.numIds = numIds;
				inner.line(1, "-- comment by " + c.getAuthor());
				inner.blocks(c.getContent(), 1);
				comments.add(inner.out.toString());
			}
			java.util.Collections.sort(comments);
			for (String c : comments) out.append(c);
		}
		headersAndFooters(pkg, main);
		int images = 0;
		for (Part part : pkg.getParts().getParts().values()) {
			if (part instanceof BinaryPart && part.getContentType() != null && part.getContentType().startsWith("image/")) images++;
		}
		line(0, "== image parts: " + images);
		// a dropped section's headers and footers go with it (C06, D7); the empty ones Word's save adds do not count
		int headers = 0, footers = 0;
		for (Part part : pkg.getParts().getParts().values()) {
			if (part instanceof HeaderPart && !empty(((HeaderPart) part).getJaxbElement().getContent())) headers++;
			if (part instanceof FooterPart && !empty(((FooterPart) part).getJaxbElement().getContent())) footers++;
		}
		line(0, "== header parts: " + headers + ", footer parts: " + footers);
	}

	private static boolean hasNotes(List<CTFtnEdn> notes) {
		for (CTFtnEdn note : notes) if (note.getType() == null || note.getType() == STFtnEdn.NORMAL) return true;
		return false;
	}

	/** True when a header or footer says nothing: Word's save writes empty ones for every section of a document with none. */
	private static boolean empty(List<Object> items) {
		for (Object o : items) {
			Object v = unwrap(o);
			if (!(v instanceof P)) return false;
			if (!((P) v).getContent().isEmpty()) {
				List<Seg> segs = new ArrayList<Seg>();
				new DocumentDescription(false).runLevel(((P) v).getContent(), "", segs);
				if (!segs.isEmpty()) return false;
			}
		}
		return true;
	}

	/** Each section's effective header and footer of each type, inherited references resolved as Word does. */
	private void headersAndFooters(WordprocessingMLPackage pkg, MainDocumentPart main) {
		List<SectPr> sections = new ArrayList<SectPr>();
		for (Object o : main.getJaxbElement().getBody().getContent()) {
			Object v = unwrap(o);
			if (v instanceof P && ((P) v).getPPr() != null && ((P) v).getPPr().getSectPr() != null) sections.add(((P) v).getPPr().getSectPr());
		}
		if (main.getJaxbElement().getBody().getSectPr() != null) sections.add(main.getJaxbElement().getBody().getSectPr());
		RelationshipsPart rels = main.getRelationshipsPart();
		Map<String, Part> effective = new LinkedHashMap<String, Part>();
		int n = 0;
		for (SectPr sectPr : sections) {
			n++;
			for (CTRel ref : sectPr.getEGHdrFtrReferences()) {
				String kind = (ref instanceof org.docx4j.wml.HeaderReference ? "header " : "footer ")
						+ (ref instanceof org.docx4j.wml.HeaderReference ? ((org.docx4j.wml.HeaderReference) ref).getType()
								: ((org.docx4j.wml.FooterReference) ref).getType());
				effective.put(kind, rels.getPart(ref.getId()));
			}
			if (records) {
				line(0, "== section " + n + (sectPr.getSectPrChange() != null ? " sectPrChange" : "") + " ["
						+ props(sectPr, SectPr.class, "sectPr", SECTION_SKIP).replace("<w:cols w:space=\"720\">", "") + "]");
			}
			for (Map.Entry<String, Part> e : effective.entrySet()) {
				Part part = e.getValue();
				List<Object> content = part instanceof HeaderPart ? ((HeaderPart) part).getJaxbElement().getContent()
						: part instanceof FooterPart ? ((FooterPart) part).getJaxbElement().getContent() : new ArrayList<Object>();
				if (empty(content)) continue;
				line(0, "== section " + n + " " + e.getKey().toLowerCase());
				blocks(content, 1);
			}
		}
	}

	private void line(int depth, String s) {
		for (int i = 0; i < depth; i++) out.append("  ");
		out.append(s).append('\n');
	}

	private static Object unwrap(Object o) {
		return o instanceof JAXBElement ? ((JAXBElement<?>) o).getValue() : o;
	}

	private static String name(Object o) {
		return Trees.name(o);
	}

	// --- blocks --------------------------------------------------------------------------------

	private void blocks(List<Object> items, int depth) {
		for (Object o : items) {
			Object v = unwrap(o);
			if (v instanceof P) paragraph((P) v, depth);
			else if (v instanceof Tbl) table((Tbl) v, depth);
			else if (v instanceof org.docx4j.wml.SdtBlock) {
				line(depth, "SDT");
				blocks(((org.docx4j.wml.SdtBlock) v).getSdtContent().getContent(), depth + 1);
			} else if (Trees.revisionOf(o) != null || name(o).endsWith("RangeStart") || name(o).endsWith("RangeEnd")
					|| "bookmarkStart".equals(name(o)) || "bookmarkEnd".equals(name(o))) {
				List<Seg> segs = new ArrayList<Seg>();
				runLevel(java.util.Collections.singletonList(o), "", segs);
				line(depth, "BLOCK-LEVEL " + render(segs));
			} else if (Trees.blockItems(v) != null) {
				line(depth, v.getClass().getSimpleName());
				blocks(Trees.blockItems(v), depth + 1);
			}
		}
	}

	/** Word's save writes a w:tblLook where a table has none: not compared. */
	private static final java.util.Set<String> TABLE_SKIP = set("tblPrChange", "tblLook");
	private static final java.util.Set<String> ROW_SKIP = set("ins", "del", "trPrChange");
	private static final java.util.Set<String> EX_SKIP = set("tblPrExChange");
	private static final java.util.Set<String> CELL_SKIP = set("tcPrChange");
	private static final java.util.Set<String> SECTION_SKIP = set("headerReference", "footerReference", "sectPrChange");

	private static java.util.Set<String> set(String... names) {
		return new java.util.HashSet<String>(java.util.Arrays.asList(names));
	}

	/** Properties as canonical XML, the WordprocessingML namespace shortened. */
	private static String props(Object value, Class<?> type, String local, java.util.Set<String> skip) {
		return Props.canonical(value, type, local, skip).replace("{" + Trees.W_NS + "}", "w:");
	}

	/**
	 * A row's w:tblPrEx, without what Word's save drops: a member the table's w:tblPr says the same,
	 * and cell margins of 0 above and below, the default (C23, C25).
	 */
	private static String exceptions(Tr tr, Tbl tbl) {
		if (tr.getTblPrEx() == null) return "";
		StringBuilder out = new StringBuilder();
		try {
			org.w3c.dom.Element ex = dom(tr.getTblPrEx(), org.docx4j.wml.CTTblPrEx.class, "tblPrEx");
			org.w3c.dom.Element tblPr = dom(tbl.getTblPr(), org.docx4j.wml.TblPr.class, "tblPr");
			for (org.w3c.dom.Node c = ex.getFirstChild(); c != null; c = c.getNextSibling()) {
				if (c.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE || EX_SKIP.contains(c.getLocalName())) continue;
				StringBuilder mine = new StringBuilder();
				Props.inner((org.w3c.dom.Element) c, null, mine);
				boolean same = false;
				for (org.w3c.dom.Node t = tblPr == null ? null : tblPr.getFirstChild(); t != null; t = t.getNextSibling()) {
					if (t.getNodeType() != org.w3c.dom.Node.ELEMENT_NODE || !t.getLocalName().equals(c.getLocalName())) continue;
					StringBuilder theirs = new StringBuilder();
					Props.inner((org.w3c.dom.Element) t, null, theirs);
					same = mine.toString().equals(theirs.toString());
				}
				String text = mine.toString().replace("{" + Trees.W_NS + "}", "w:");
				if (same || ("tblCellMar".equals(c.getLocalName())
						&& text.equals("<w:top w:type=\"dxa\" w:w=\"0\"><w:bottom w:type=\"dxa\" w:w=\"0\">"))) continue;
				out.append("<w:").append(c.getLocalName()).append(text).append('>');
			}
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		return out.toString();
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static org.w3c.dom.Element dom(Object value, Class<?> type, String local) throws Exception {
		if (value == null) return null;
		jakarta.xml.bind.Marshaller m = org.docx4j.jaxb.Context.jc.createMarshaller();
		org.w3c.dom.Document doc = org.docx4j.XmlUtils.getNewDocumentBuilder().newDocument();
		m.marshal(new JAXBElement(new javax.xml.namespace.QName(Trees.W_NS, local), type, value), doc);
		return doc.getDocumentElement();
	}

	private void table(Tbl tbl, int depth) {
		String head = "TABLE";
		if (records) {
			if (Tables.hasRecords(tbl)) head += " records";
			head += " tblPr[" + props(tbl.getTblPr(), org.docx4j.wml.TblPr.class, "tblPr", TABLE_SKIP) + "] grid[";
			if (tbl.getTblGrid() != null) for (org.docx4j.wml.TblGridCol col : tbl.getTblGrid().getGridCol()) head += col.getW() + " ";
			head = head.trim() + "]";
		}
		line(depth, head);
		for (Lister.Row row : Lister.rowsOf(tbl)) {
			Tr tr = row.tr;
			String rev = "";
			if (tr.getTrPr() != null && tr.getTrPr().getIns() != null) rev += " ins(" + tr.getTrPr().getIns().getAuthor() + ")";
			if (tr.getTrPr() != null && tr.getTrPr().getDel() != null) rev += " del(" + tr.getTrPr().getDel().getAuthor() + ")";
			if (records) {
				if (Tables.inChange(tr)) rev += " records";
				rev += " trPr[" + props(tr.getTrPr(), org.docx4j.wml.TrPr.class, "trPr", ROW_SKIP) + "]";
				String ex = exceptions(tr, tbl);
				if (!ex.isEmpty()) rev += " tblPrEx[" + ex + "]";
			}
			line(depth + 1, "ROW" + rev);
			for (Lister.Row cell : Lister.cellsOf(tr)) {
				Tc tc = (Tc) unwrap(cell.item);
				// Word's save writes w:tcW auto 0 where a cell has no width
				String props = records ? " tcPr[" + props(tc.getTcPr(), org.docx4j.wml.TcPr.class, "tcPr", CELL_SKIP)
						.replace("<w:tcW w:type=\"auto\" w:w=\"0\">", "") + "]" : "";
				line(depth + 2, "CELL" + props);
				blocks(tc.getContent(), depth + 3);
			}
		}
	}

	private void paragraph(P p, int depth) {
		StringBuilder props = new StringBuilder("P");
		PPr pPr = p.getPPr();
		if (pPr != null) {
			if (pPr.getPStyle() != null) props.append(" style=").append(pPr.getPStyle().getVal());
			if (pPr.getJc() != null) props.append(" jc=").append(pPr.getJc().getVal());
			if (pPr.getInd() != null) {
				org.docx4j.wml.PPrBase.Ind ind = pPr.getInd();
				props.append(" ind=").append(ind.getLeft()).append('/').append(ind.getRight()).append('/')
						.append(ind.getHanging()).append('/').append(ind.getFirstLine());
			}
			if (pPr.getNumPr() != null) {
				props.append(" num=").append(pPr.getNumPr().getNumId() == null ? null : numId(pPr.getNumPr().getNumId().getVal()))
						.append('/').append(pPr.getNumPr().getIlvl() == null ? null : pPr.getNumPr().getIlvl().getVal());
			}
			if (pPr.getPPrChange() != null) props.append(" pPrChange(").append(pPr.getPPrChange().getAuthor()).append(')');
			if (pPr.getSectPr() != null) props.append(" sect");
			ParaRPr rPr = pPr.getRPr();
			if (rPr != null) {
				mark(props, "ins", rPr.getIns());
				mark(props, "del", rPr.getDel());
				mark(props, "moveFrom", rPr.getMoveFrom());
				mark(props, "moveTo", rPr.getMoveTo());
				if (rPr.getRPrChange() != null) props.append(" mark-rPrChange(").append(rPr.getRPrChange().getAuthor()).append(')');
			}
		}
		List<Seg> segs = new ArrayList<Seg>();
		runLevel(p.getContent(), "", segs);
		line(depth, props + " | " + render(segs));
	}

	/** Word renumbers lists on save: a list is named by the order it first appears in. */
	private Map<java.math.BigInteger, Integer> numIds = new LinkedHashMap<java.math.BigInteger, Integer>();

	private String numId(java.math.BigInteger id) {
		if (id == null || id.signum() == 0) return String.valueOf(id);
		Integer n = numIds.get(id);
		if (n == null) numIds.put(id, n = numIds.size() + 1);
		return "#" + n;
	}

	private static void mark(StringBuilder props, String what, CTTrackChange change) {
		if (change != null) props.append(" mark-").append(what).append('(').append(change.getAuthor()).append(')');
	}

	// --- run level -----------------------------------------------------------------------------

	/** A piece of text (or a marker) with its formatting and the revisions around it. */
	private static final class Seg {
		String text;
		final String format;
		final String context;
		final boolean marker;
		Seg(String text, String format, String context, boolean marker) {
			this.text = text;
			this.format = format;
			this.context = context;
			this.marker = marker;
		}
	}

	private static String render(List<Seg> segs) {
		segs = endsBeforeReferences(segs);
		List<Seg> merged = new ArrayList<Seg>();
		for (Seg s : segs) {
			Seg last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
			if (last != null && !s.marker && !last.marker && last.format.equals(s.format) && last.context.equals(s.context)) {
				last.text += s.text;
			} else {
				merged.add(new Seg(s.text, s.format, s.context, s.marker));
			}
		}
		StringBuilder out = new StringBuilder();
		for (Seg s : merged) {
			if (s.marker) out.append(s.text);
			else out.append('\u00ab').append(s.text.replace("\t", "\\t").replace("\n", "\\n")).append('\u00bb').append(s.format).append(s.context.isEmpty() ? "" : "[" + s.context + "]");
		}
		return out.toString();
	}

	/**
	 * Comment range ends and references standing together, ends first: Word 365 saves each reply's
	 * reference after its own range's end (end, reference, end, reference) where the source and Word 2010
	 * have the ends together (CR-043 section 15, {@code review-for-word-word365-rejected}), which says
	 * nothing about the comments.
	 */
	private static List<Seg> endsBeforeReferences(List<Seg> segs) {
		List<Seg> out = new ArrayList<Seg>(segs);
		int i = 0;
		while (i < out.size()) {
			int j = i;
			while (j < out.size() && out.get(j).marker && (out.get(j).text.equals("c\u2046") || out.get(j).text.equals("\u2045cref\u2046"))) j++;
			if (j - i > 1) {
				List<Seg> ends = new ArrayList<Seg>(), refs = new ArrayList<Seg>();
				for (Seg x : out.subList(i, j)) (x.text.equals("c\u2046") ? ends : refs).add(x);
				List<Seg> run = new ArrayList<Seg>(ends);
				run.addAll(refs);
				for (int k = 0; k < run.size(); k++) out.set(i + k, run.get(k));
			}
			i = Math.max(j, i + 1);
		}
		return out;
	}

	private void runLevel(List<Object> items, String context, List<Seg> out) {
		for (Object o : items) {
			Object v = unwrap(o);
			String n = name(o);
			Trees.Revision rev = Trees.revisionOf(o);
			if (rev != null) {
				CTTrackChange tc = (CTTrackChange) v;
				String c = (context.isEmpty() ? "" : context + ">") + rev.name().toLowerCase() + "(" + tc.getAuthor() + ")";
				runLevel(Trees.runItems(v), c, out);
				continue;
			}
			if (v instanceof R) {
				run((R) v, context, out);
				continue;
			}
			if (v instanceof CommentRangeStart) { out.add(new Seg("\u2045c", "", "", true)); continue; }
			if (v instanceof CommentRangeEnd) { out.add(new Seg("c\u2046", "", "", true)); continue; }
			if ("bookmarkStart".equals(n)) {
				String bn = ((CTBookmark) v).getName();
				if (bn != null && !bn.startsWith("_")) out.add(new Seg("\u2045b:" + bn, "", "", true));
				continue;
			}
			if ("bookmarkEnd".equals(n)) continue; // ids only: a start without its end shows as the start alone
			if (n.startsWith("moveFromRange") || n.startsWith("moveToRange") || n.startsWith("customXml")) {
				out.add(new Seg("\u2045" + n + "\u2046", "", "", true));
				continue;
			}
			if (v instanceof org.docx4j.wml.SdtRun) {
				out.add(new Seg("\u2045sdt", "", "", true));
				runLevel(((org.docx4j.wml.SdtRun) v).getSdtContent().getContent(), context, out);
				out.add(new Seg("sdt\u2046", "", "", true));
				continue;
			}
			if (Lister.isMath(v)) {
				out.add(new Seg("\u2045math:" + math(v, context) + "\u2046", "", "", true));
				continue;
			}
			List<Object> nested = Trees.runItems(v);
			if (nested != null) runLevel(nested, context, out);
		}
	}

	private void run(R r, String context, List<Seg> out) {
		String format = format(r.getRPr());
		for (Object o : r.getContent()) {
			Object v = unwrap(o);
			String n = name(o);
			String t = Trees.itemText(o);
			if (t != null) {
				out.add(new Seg(t, format, context, false));
			} else if (v instanceof CTFtnEdnRef) {
				out.add(new Seg("\u2045" + ("footnoteReference".equals(n) ? "fn" : "en") + "\u2046", "", context, true));
			} else if (v instanceof R.CommentReference) {
				out.add(new Seg("\u2045cref\u2046", "", context, true));
			} else if (v instanceof org.docx4j.wml.Drawing || v instanceof org.docx4j.wml.Pict || v instanceof AlternateContent
					|| v instanceof org.docx4j.wml.CTObject) {
				out.add(new Seg("\u2045" + drawing(v) + "\u2046", "", context, true));
			}
		}
	}

	/** A drawing: a picture, or the text boxes in it (every branch's). */
	private String drawing(Object v) {
		StringBuilder s = new StringBuilder();
		List<CTTxbxContent> boxes = new ArrayList<CTTxbxContent>();
		boolean[] picture = { false };
		Trees.walk(v, new Trees.Visitor() {
			@Override boolean enter(Object value, Object item) {
				if (value instanceof CTTxbxContent) { boxes.add((CTTxbxContent) value); return false; }
				if (value instanceof org.docx4j.dml.CTBlip || value instanceof org.docx4j.vml.CTImageData) picture[0] = true;
				return true;
			}
		});
		if (boxes.isEmpty()) return picture[0] ? "img" : "drawing";
		for (CTTxbxContent box : boxes) {
			DocumentDescription inner = new DocumentDescription(records);
			inner.blocks(box.getContent(), 0);
			s.append("txbx{").append(inner.out.toString().trim().replace("\n", " / ")).append('}');
		}
		return s.toString();
	}

	/** An m:r's content: its text, and each w:ins/w:del in it as [name(author):text], one nested in another inside it. */
	private static void mathRun(java.util.List<Object> items, StringBuilder s) {
		for (Object c : items) {
			Object cv = unwrap(c);
			if (cv instanceof CTMathRunTrackChange) {
				s.append('[').append(name(c)).append('(').append(((CTMathRunTrackChange) cv).getAuthor()).append("):");
				mathRun(((CTMathRunTrackChange) cv).getRest(), s);
				s.append(']');
			} else {
				String t = Trees.itemText(c);
				if (t != null) s.append(t);
			}
		}
	}

	/** An equation: its text, structures by name, and the revisions in it. */
	private String math(Object root, String context) {
		StringBuilder s = new StringBuilder();
		Trees.walk(root, new Trees.Visitor() {
			@Override boolean enter(Object value, Object item) {
				if (value instanceof CTR) {
					mathRun(((CTR) value).getContent(), s);
					return false;
				}
				if (value instanceof CTCtrlPr) {
					CTCtrlPr cp = (CTCtrlPr) value;
					if (cp.getIns() != null) s.append("[struct-ins]");
					if (cp.getDel() != null) s.append("[struct-del]");
					return false;
				}
				if (item instanceof JAXBElement && value.getClass().getPackage() == CTR.class.getPackage()) {
					String n = ((JAXBElement<?>) item).getName().getLocalPart();
					if (!n.equals("r") && !n.equals("oMath") && !n.endsWith("Pr")) s.append(n).append(':');
				}
				return true;
			}
		});
		return s.toString();
	}

	private static String format(RPr rPr) {
		if (rPr == null) return "";
		StringBuilder s = new StringBuilder();
		if (rPr.getRStyle() != null) s.append(" rStyle=").append(rPr.getRStyle().getVal());
		on(s, "b", rPr.getB());
		on(s, "i", rPr.getI());
		on(s, "strike", rPr.getStrike());
		on(s, "dstrike", rPr.getDstrike());
		on(s, "caps", rPr.getCaps());
		on(s, "smallCaps", rPr.getSmallCaps());
		on(s, "vanish", rPr.getVanish());
		if (rPr.getU() != null && rPr.getU().getVal() != null) s.append(" u=").append(rPr.getU().getVal().value());
		if (rPr.getColor() != null) s.append(" color=").append(rPr.getColor().getVal());
		if (rPr.getSz() != null) s.append(" sz=").append(rPr.getSz().getVal());
		if (rPr.getHighlight() != null) s.append(" highlight=").append(rPr.getHighlight().getVal());
		if (rPr.getVertAlign() != null) s.append(" vertAlign=").append(rPr.getVertAlign().getVal());
		if (rPr.getRPrChange() != null) s.append(" rPrChange(").append(rPr.getRPrChange().getAuthor()).append(')');
		return s.length() == 0 ? "" : "{" + s.toString().trim() + "}";
	}

	private static void on(StringBuilder s, String name, BooleanDefaultTrue b) {
		if (b != null && b.isVal()) s.append(' ').append(name);
	}
}
