/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.

   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
 */
package org.docx4j.convert.out.mathml;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.math.CTAcc;
import org.docx4j.math.CTBar;
import org.docx4j.math.CTBorderBox;
import org.docx4j.math.CTBox;
import org.docx4j.math.CTCtrlPr;
import org.docx4j.math.CTD;
import org.docx4j.math.CTEqArr;
import org.docx4j.math.CTF;
import org.docx4j.math.CTGroupChr;
import org.docx4j.math.CTLimLow;
import org.docx4j.math.CTLimUpp;
import org.docx4j.math.CTM;
import org.docx4j.math.CTMR;
import org.docx4j.math.CTNary;
import org.docx4j.math.CTOMath;
import org.docx4j.math.CTOMathArg;
import org.docx4j.math.CTOMathPara;
import org.docx4j.math.CTPhant;
import org.docx4j.math.CTR;
import org.docx4j.math.CTRPR;
import org.docx4j.math.CTRad;
import org.docx4j.math.CTSPre;
import org.docx4j.math.CTSSub;
import org.docx4j.math.CTSSubSup;
import org.docx4j.math.CTSSup;
import org.docx4j.math.CTText;
import org.docx4j.math.STFType;
import org.docx4j.math.STLimLoc;
import org.docx4j.math.STScript;
import org.docx4j.math.STStyle;
import org.docx4j.math.STTopBot;
import org.docx4j.model.revisions.AuthorInks;
import org.docx4j.model.text.TextView;
import org.docx4j.wml.CTTrackChange;
import org.docx4j.wml.RunDel;
import org.docx4j.wml.RunIns;
import org.docx4j.wml.RunTrackChange;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Converts Word OMML ({@code org.docx4j.math}) to Presentation MathML, natively
 * in Java — no XSLT, so no dependency on Microsoft's non-redistributable
 * {@code OMML2MML.XSL}. Clean-room from ECMA-376 §22.1 and the W3C MathML spec;
 * see docs/developer/change-requests/CR-007-math-omml-mathml.md.
 *
 * <p>Output is a W3C DOM (or string) in the MathML namespace. Styles are emitted
 * as {@code mathvariant} attributes (Word itself uses the Mathematical
 * Alphanumeric Symbols block; the two render identically). Constructs outside the
 * supported subset raise {@link MathConversionException} so the caller can fall
 * back rather than fail the whole document.</p>
 *
 * <p>Not thread-safe: create one instance per conversion (or per thread).</p>
 *
 * @since 17.0.4
 */
public class OmmlToMathML {

	public static final String MML_NS = "http://www.w3.org/1998/Math/MathML";

	private Document doc;

	/** The conversion's revision view (accepted unless the caller sets another; markup only via configure/setView). */
	private TextView view = TextView.ACCEPTED;

	/** Each author's ink where revisions are drawn by author; null for the fixed colours. */
	private AuthorInks inks;

	/** Whether moved text/math takes its author's ink rather than Word's green ({@link AuthorInks#MOVED}). */
	private boolean movesInAuthorInk;

	/** Whether marks are CSS classes on the tokens (HTML routes) rather than MathML menclose/mathcolor (FO). */
	private boolean html;

	/** An enclosing tracked change around the whole equation (w:ins/w:del/move), or NONE. */
	private Revision enclosing = Revision.NONE;
	private String enclosingAuthor;

	// ---------------------------------------------------------------- public

	public OmmlToMathML() {
	}

	public OmmlToMathML(TextView view) {
		setView(view);
	}

	public OmmlToMathML(TextView view, AuthorInks inks) {
		setView(view);
		setAuthorInks(inks);
	}

	/** The revision view to read the equation in: accepted (the default), original or markup. */
	public OmmlToMathML setView(TextView view) {
		this.view = view == null ? TextView.ACCEPTED : view;
		return this;
	}

	/** Draw revisions in their authors' inks (AuthorInks), or with the fixed colours when null. */
	public OmmlToMathML setAuthorInks(AuthorInks inks) {
		this.inks = inks;
		return this;
	}

	/** Draw moved math in its author's ink (byAuthor) rather than Word's green ({@link AuthorInks#MOVED}). */
	public OmmlToMathML setMovesInAuthorInk(boolean movesInAuthorInk) {
		this.movesInAuthorInk = movesInAuthorInk;
		return this;
	}

	/**
	 * Draw revision marks as CSS classes ({@code .del}/{@code .ins}) on the MathML tokens and
	 * release no {@code mathcolor} or {@code menclose}, for the HTML routes; the FO route keeps
	 * the MathML marks.
	 */
	public OmmlToMathML setHtml(boolean html) {
		this.html = html;
		return this;
	}

	/**
	 * Render the whole equation as enclosed by a tracked change: an outer w:del (deletion) or w:ins
	 * (insertion), by {@code author}.  In markup an insertion is drawn in the revision colour alone
	 * and a deletion struck through in it; in the accepted and original views it is hidden or shown
	 * plain by the revision type.  Combined with revisions inside the equation, a deletion wins and
	 * no mark is doubled.
	 */
	public OmmlToMathML setEnclosingRevision(boolean deletion, String author) {
		this.enclosing = deletion ? Revision.DELETED : Revision.INSERTED;
		this.enclosingAuthor = author;
		return this;
	}

	/**
	 * Set this converter to a conversion's revision view, and for the FO route its authors' inks
	 * where {@code docx4j.convert.out.fo.revisions.colour} (or {@code FOSettings#setRevisionColour})
	 * is {@code byAuthor}, from the original package {@code pkg}.  The HTML routes leave revision
	 * colours to their stylesheet.
	 */
	public OmmlToMathML configure(org.docx4j.convert.out.AbstractConversionSettings settings,
			org.docx4j.openpackaging.packages.WordprocessingMLPackage pkg) {
		if (settings == null) {
			return this;
		}
		setView(settings.getView());
		if (settings instanceof org.docx4j.convert.out.FOSettings) {
			String colour = ((org.docx4j.convert.out.FOSettings) settings).getRevisionColour();
			if (colour == null) {
				colour = org.docx4j.Docx4jProperties.getProperty(
						"docx4j.convert.out.fo.revisions.colour", "fixed");
			}
			String value = colour == null ? "fixed" : colour.trim().toLowerCase(java.util.Locale.ROOT);
			if ("byauthor".equals(value)) {
				setAuthorInks(org.docx4j.model.revisions.AuthorInks.of(pkg));
			}
		}
		return this;
	}

	public Document toMathMLDocument(CTOMath oMath) throws MathConversionException {
		newDoc();
		Element math = math(false);
		if (enclosing != Revision.NONE) {
			appendEnclosedElements(math, oMath.getEGOMathElements(), enclosing, enclosingAuthor);
		} else {
			appendElements(math, oMath.getEGOMathElements());
		}
		doc.appendChild(math);
		return doc;
	}

	public Document toMathMLDocument(CTOMathPara oMathPara) throws MathConversionException {
		newDoc();
		Element math = math(true);
		if (enclosing != Revision.NONE) {
			List<Object> elements = new ArrayList<Object>();
			for (CTOMath oMath : oMathPara.getOMath()) {
				elements.addAll(oMath.getEGOMathElements());
			}
			appendEnclosedElements(math, elements, enclosing, enclosingAuthor);
		} else {
			for (CTOMath oMath : oMathPara.getOMath()) {
				appendElements(math, oMath.getEGOMathElements());
			}
		}
		doc.appendChild(math);
		return doc;
	}

	public String toMathMLString(CTOMath oMath) throws MathConversionException {
		return serialize(toMathMLDocument(oMath));
	}

	public String toMathMLString(CTOMathPara oMathPara) throws MathConversionException {
		return serialize(toMathMLDocument(oMathPara));
	}

	// ------------------------------------------------------------- dispatch

	private enum Revision { NONE, INSERTED, DELETED, MOVED_FROM, MOVED_TO }

	private static final class RunSegment {
		final Revision revision;
		final String author;
		CTRPR rPr;
		final StringBuilder text = new StringBuilder();

		RunSegment(Revision revision, String author) {
			this.revision = revision;
			this.author = author;
		}
	}

	/**
	 * Renders elements inside an enclosing revision, as if each element inside held that revision:
	 * each run gets its own mark, each structure marks its own symbols, and an inner deletion wins.
	 */
	private void appendEnclosedElements(Element parent, List<Object> elements,
			Revision outer, String outerAuthor) throws MathConversionException {
		Revision previousRevision = enclosing;
		String previousAuthor = enclosingAuthor;
		enclosing = outer;
		enclosingAuthor = outerAuthor;
		try {
			appendElements(parent, elements);
		} finally {
			enclosing = previousRevision;
			enclosingAuthor = previousAuthor;
		}
	}

	private void appendElements(Element parent, List<Object> elements)
			throws MathConversionException {
		for (Object o : elements) {
			Object u = unwrap(o);
			if (isRevisionWrapper(o, u)) {
				appendRevisionWrapper(parent, o, u);
				continue;
			}
			if (isMarker(u)) {
				continue;
			}
			if (u instanceof CTR) {
				appendRun(parent, (CTR) u);
				continue;
			}
			CTCtrlPr ctrlPr = ctrlPrOf(u);
			Revision own = revisionOf(ctrlPr);
			// inserted and then deleted: gone from the original view (inserted) and the accepted one (deleted)
			if (hidden(enclosing) || hidden(own)
					|| (insertedThenDeleted(ctrlPr) && hidden(Revision.INSERTED))) {
				continue;
			}
			Resolved res = combine(enclosing, enclosingAuthor, own, authorOf(ctrlPr, own));
			appendStructure(parent, u, view == TextView.MARKUP ? res.revision : Revision.NONE,
					res.author);
		}
	}

	/**
	 * A mark with no content of its own, which an equation may hold among its elements and Word draws nothing for: a
	 * bookmark's, a comment's, a move's or a custom XML range's start or end ({@code CT_Markup} and its kinds), a
	 * permission's start or end, a proofing error.  Before 17.3.10 one made the converter throw, and the equation was
	 * drawn as plain text.  The revision wrappers, which hold content, are {@code CT_Markup} too, and are not marks.
	 */
	private static boolean isMarker(Object u) {
		if (u instanceof RunIns || u instanceof RunDel || u instanceof RunTrackChange) {
			return false;
		}
		return u instanceof org.docx4j.wml.CTMarkup || u instanceof org.docx4j.wml.CTPerm
				|| u instanceof org.docx4j.wml.CommentRangeStart || u instanceof org.docx4j.wml.CommentRangeEnd
				|| u instanceof org.docx4j.wml.ProofErr;
	}

	private static boolean isRevisionWrapper(Object o, Object u) {
		if (u instanceof RunIns || u instanceof RunDel || u instanceof RunTrackChange) {
			return true;
		}
		if (o instanceof JAXBElement) {
			String name = ((JAXBElement<?>) o).getName().getLocalPart();
			return "ins".equals(name) || "del".equals(name)
					|| "moveTo".equals(name) || "moveFrom".equals(name);
		}
		return false;
	}

	private void appendRevisionWrapper(Element parent, Object o, Object u)
			throws MathConversionException {
		Revision revision = wrapperRevision(o, u);
		if (revision == Revision.NONE) {
			return;
		}
		if (hidden(enclosing) || hidden(revision)) {
			return;
		}
		String author = u instanceof CTTrackChange ? ((CTTrackChange) u).getAuthor() : null;
		Resolved res = combine(enclosing, enclosingAuthor, revision, author);
		List<Object> content = wrapperContent(u);
		if (content == null) {
			return;
		}
		appendEnclosedElements(parent, content, res.revision, res.author);
	}

	private static Revision wrapperRevision(Object o, Object u) {
		if (u instanceof RunIns) {
			return Revision.INSERTED;
		}
		if (u instanceof RunDel) {
			return Revision.DELETED;
		}
		if (!(u instanceof RunTrackChange) || !(o instanceof JAXBElement)) {
			return Revision.NONE;
		}
		String name = ((JAXBElement<?>) o).getName().getLocalPart();
		if ("moveTo".equals(name)) {
			return Revision.MOVED_TO;
		}
		if ("moveFrom".equals(name)) {
			return Revision.MOVED_FROM;
		}
		if ("ins".equals(name)) {
			return Revision.INSERTED;
		}
		if ("del".equals(name)) {
			return Revision.DELETED;
		}
		return Revision.NONE;
	}

	private static List<Object> wrapperContent(Object u) {
		if (u instanceof RunIns) {
			return ((RunIns) u).getCustomXmlOrSmartTagOrSdt();
		}
		if (u instanceof RunDel) {
			return ((RunDel) u).getCustomXmlOrSmartTagOrSdt();
		}
		if (u instanceof RunTrackChange) {
			return ((RunTrackChange) u).getAccOrBarOrBox();
		}
		return null;
	}

	/** A revision resolved against an enclosing one: a deletion wins, else the inner revision, else the outer. */
	private static final class Resolved {
		final Revision revision;
		final String author;
		Resolved(Revision revision, String author) {
			this.revision = revision;
			this.author = author;
		}
	}

	private static Resolved combine(Revision outer, String outerAuthor, Revision inner, String innerAuthor) {
		if (outer == Revision.DELETED) {
			return new Resolved(outer, outerAuthor);
		}
		if (inner == Revision.DELETED) {
			return new Resolved(inner, innerAuthor);
		}
		if (inner != Revision.NONE) {
			return new Resolved(inner, innerAuthor);
		}
		return new Resolved(outer, outerAuthor);
	}

	/** Renders a non-run math element, marking only its own symbols for {@code mark}. */
	private void appendStructure(Element parent, Object u, Revision mark, String author)
			throws MathConversionException {
		if (u instanceof CTF) {
			appendFraction(parent, (CTF) u, mark, author);
		} else if (u instanceof CTRad) {
			appendRadical(parent, (CTRad) u, mark, author);
		} else if (u instanceof CTSSub) {
			CTSSub s = (CTSSub) u;
			script(parent, "msub", s.getE(), s.getSub(), null);
		} else if (u instanceof CTSSup) {
			CTSSup s = (CTSSup) u;
			script(parent, "msup", s.getE(), null, s.getSup());
		} else if (u instanceof CTSSubSup) {
			CTSSubSup s = (CTSSubSup) u;
			script(parent, "msubsup", s.getE(), s.getSub(), s.getSup());
		} else if (u instanceof CTNary) {
			appendNary(parent, (CTNary) u, mark, author);
		} else if (u instanceof CTD) {
			appendDelimiter(parent, (CTD) u, mark, author);
		} else if (u instanceof CTM) {
			appendMatrix(parent, (CTM) u);
		} else if (u instanceof CTEqArr) {
			appendEqArr(parent, (CTEqArr) u);
		} else if (u instanceof CTSPre) {
			appendPreScript(parent, (CTSPre) u);
		} else if (u instanceof CTAcc) {
			appendAccent(parent, (CTAcc) u, mark, author);
		} else if (u instanceof CTBar) {
			appendBar(parent, (CTBar) u, mark, author);
		} else if (u instanceof CTLimLow) {
			CTLimLow l = (CTLimLow) u;
			script2(parent, "munder", l.getE(), l.getLim());
		} else if (u instanceof CTLimUpp) {
			CTLimUpp l = (CTLimUpp) u;
			script2(parent, "mover", l.getE(), l.getLim());
		} else if (u instanceof CTGroupChr) {
			appendGroupChr(parent, (CTGroupChr) u, mark, author);
		} else if (u instanceof CTPhant) {
			Element mphantom = el("mphantom");
			appendFlat(mphantom, ((CTPhant) u).getE());
			parent.appendChild(mphantom);
		} else if (u instanceof CTBox) {
			// transparent grouping; render contents inline
			appendFlat(parent, ((CTBox) u).getE());
		} else if (u instanceof CTBorderBox) {
			Element menclose = el("menclose");
			menclose.setAttribute("notation", "box");
			appendFlat(menclose, ((CTBorderBox) u).getE());
			parent.appendChild(menclose);
		} else if (u instanceof org.docx4j.math.CTFunc) {
			appendFunc(parent, (org.docx4j.math.CTFunc) u, mark, author);
		} else if (u instanceof CTOMath) {
			appendElements(parent, ((CTOMath) u).getEGOMathElements());
		} else {
			throw new MathConversionException(
					"unsupported OMML element " + u.getClass().getSimpleName());
		}
	}

	/** The m:ctrlPr of a math structure, or null for a run/argument or a structure without one. */
	private static CTCtrlPr ctrlPrOf(Object u) {
		if (u instanceof CTF) {
			return ((CTF) u).getFPr() == null ? null : ((CTF) u).getFPr().getCtrlPr();
		} else if (u instanceof CTRad) {
			return ((CTRad) u).getRadPr() == null ? null : ((CTRad) u).getRadPr().getCtrlPr();
		} else if (u instanceof CTSSub) {
			return ((CTSSub) u).getSSubPr() == null ? null : ((CTSSub) u).getSSubPr().getCtrlPr();
		} else if (u instanceof CTSSup) {
			return ((CTSSup) u).getSSupPr() == null ? null : ((CTSSup) u).getSSupPr().getCtrlPr();
		} else if (u instanceof CTSSubSup) {
			return ((CTSSubSup) u).getSSubSupPr() == null ? null : ((CTSSubSup) u).getSSubSupPr().getCtrlPr();
		} else if (u instanceof CTNary) {
			return ((CTNary) u).getNaryPr() == null ? null : ((CTNary) u).getNaryPr().getCtrlPr();
		} else if (u instanceof CTD) {
			return ((CTD) u).getDPr() == null ? null : ((CTD) u).getDPr().getCtrlPr();
		} else if (u instanceof CTM) {
			return ((CTM) u).getMPr() == null ? null : ((CTM) u).getMPr().getCtrlPr();
		} else if (u instanceof CTEqArr) {
			return ((CTEqArr) u).getEqArrPr() == null ? null : ((CTEqArr) u).getEqArrPr().getCtrlPr();
		} else if (u instanceof CTSPre) {
			return ((CTSPre) u).getSPrePr() == null ? null : ((CTSPre) u).getSPrePr().getCtrlPr();
		} else if (u instanceof CTAcc) {
			return ((CTAcc) u).getAccPr() == null ? null : ((CTAcc) u).getAccPr().getCtrlPr();
		} else if (u instanceof CTBar) {
			return ((CTBar) u).getBarPr() == null ? null : ((CTBar) u).getBarPr().getCtrlPr();
		} else if (u instanceof CTLimLow) {
			return ((CTLimLow) u).getLimLowPr() == null ? null : ((CTLimLow) u).getLimLowPr().getCtrlPr();
		} else if (u instanceof CTLimUpp) {
			return ((CTLimUpp) u).getLimUppPr() == null ? null : ((CTLimUpp) u).getLimUppPr().getCtrlPr();
		} else if (u instanceof CTGroupChr) {
			return ((CTGroupChr) u).getGroupChrPr() == null ? null : ((CTGroupChr) u).getGroupChrPr().getCtrlPr();
		} else if (u instanceof CTPhant) {
			return ((CTPhant) u).getPhantPr() == null ? null : ((CTPhant) u).getPhantPr().getCtrlPr();
		} else if (u instanceof CTBox) {
			return ((CTBox) u).getBoxPr() == null ? null : ((CTBox) u).getBoxPr().getCtrlPr();
		} else if (u instanceof CTBorderBox) {
			return ((CTBorderBox) u).getBorderBoxPr() == null ? null : ((CTBorderBox) u).getBorderBoxPr().getCtrlPr();
		} else if (u instanceof org.docx4j.math.CTFunc) {
			return ((org.docx4j.math.CTFunc) u).getFuncPr() == null ? null
					: ((org.docx4j.math.CTFunc) u).getFuncPr().getCtrlPr();
		}
		return null;
	}

	/** A structure's own revision; one inserted and then deleted by another author is the deletion (round mathrev-w2). */
	private static Revision revisionOf(CTCtrlPr ctrlPr) {
		if (ctrlPr == null) {
			return Revision.NONE;
		}
		if (ctrlPr.getDel() != null || insertedThenDeleted(ctrlPr)) {
			return Revision.DELETED;
		}
		if (ctrlPr.getIns() != null) {
			return Revision.INSERTED;
		}
		return Revision.NONE;
	}

	/** Whether the structure's {@code w:ins} holds a {@code w:del}: inserted, then deleted by another author. */
	private static boolean insertedThenDeleted(CTCtrlPr ctrlPr) {
		return ctrlPr != null && ctrlPr.getIns() != null && ctrlPr.getIns().getDel() != null;
	}

	private static String authorOf(CTCtrlPr ctrlPr, Revision revision) {
		if (ctrlPr == null) {
			return null;
		}
		org.docx4j.wml.CTRPrChange change = revision == Revision.DELETED
				? (ctrlPr.getDel() != null ? ctrlPr.getDel() : insertedThenDeleted(ctrlPr) ? ctrlPr.getIns().getDel() : null)
				: revision == Revision.INSERTED ? ctrlPr.getIns() : null;
		return change == null ? null : change.getAuthor();
	}

	private boolean hidden(Revision revision) {
		return (view == TextView.ACCEPTED
				&& (revision == Revision.DELETED || revision == Revision.MOVED_FROM))
				|| (view == TextView.ORIGINAL
				&& (revision == Revision.INSERTED || revision == Revision.MOVED_TO));
	}

	private static Revision revisionOfWrapper(Object o) {
		if (!(o instanceof JAXBElement)) {
			return Revision.NONE;
		}
		String name = ((JAXBElement<?>) o).getName().getLocalPart();
		if ("ins".equals(name)) {
			return Revision.INSERTED;
		}
		if ("del".equals(name)) {
			return Revision.DELETED;
		}
		return Revision.NONE;
	}

	// ------------------------------------------------------------------ run

	private void appendRun(Element parent, CTR r) {
		List<RunSegment> segments = new ArrayList<RunSegment>();
		collectRunContent(r.getContent(), segments);
		for (RunSegment segment : segments) {
			String s = segment.text.toString();
			if (s.isEmpty() || hidden(enclosing) || hidden(segment.revision)) {
				continue;
			}
			Resolved res = combine(enclosing, enclosingAuthor, segment.revision, segment.author);
			if (html) {
				appendTokens(parent, s, segment.rPr, cssClass(res.revision));
			} else if (marks(res.revision)) {
				Element content = el("mrow");
				appendTokens(content, s, segment.rPr, null);
				appendMark(parent, res.revision, res.author, content);
			} else {
				appendTokens(parent, s, segment.rPr, null);
			}
		}
	}

	private void appendTokens(Element parent, String s, CTRPR rPr, String cssClass) {
		// normal (non-italic) text: a literal string, not tokenised maths
		if (rPr != null && rPr.getNor() != null) {
			Element mtext = el("mtext");
			if (cssClass != null) {
				mtext.setAttribute("class", cssClass);
			}
			mtext.appendChild(doc.createTextNode(s));
			parent.appendChild(mtext);
			return;
		}

		String variant = mathvariant(rPr);
		int i = 0;
		while (i < s.length()) {
			char c = s.charAt(i);
			Element token;
			if (isDigit(c)) {
				int j = i;
				while (j < s.length() && isDigit(s.charAt(j))) {
					j++;
				}
				token = el("mn");
				token.appendChild(doc.createTextNode(s.substring(i, j)));
				i = j;
			} else {
				// a code point, not a char: a mathematical alphanumeric (U+1D400 to U+1D7FF, 𝑥, 𝐀) is a surrogate pair,
				// and its two halves had been written as two tokens, each a lone surrogate, which the FO serializer writes
				// as a character reference XML forbids (&#55349;): the whole PDF was lost (CR-089 round 2, class M)
				int cp = s.codePointAt(i);
				token = el(Character.isLetter(cp) ? "mi" : "mo");
				token.appendChild(doc.createTextNode(new String(Character.toChars(cp))));
				i += Character.charCount(cp);
			}
			if (variant != null) {
				token.setAttribute("mathvariant", variant);
			}
			if (cssClass != null) {
				token.setAttribute("class", cssClass);
			}
			parent.appendChild(token);
		}
	}

	/**
	 * Collects the run's content in order, seeing through tracked-changes wrappers
	 * (CR-010 / issue 348), according to the conversion's revision view: markup keeps and
	 * marks both w:ins and w:del, accepted keeps w:ins only, original keeps w:del only.
	 * The run's {@code m:rPr}, which Word writes outside its wrappers, holds for every piece.
	 */
	private void collectRunContent(List<Object> content, List<RunSegment> out) {
		collectRunContent(content, Revision.NONE, null, out);
		CTRPR first = null;
		for (RunSegment segment : out) {
			if (segment.rPr != null) {
				first = segment.rPr;
				break;
			}
		}
		for (RunSegment segment : out) {
			if (segment.rPr == null) {
				segment.rPr = first;
			}
		}
	}

	/**
	 * Collects {@code content} held by a wrapper of revision {@code outer} (NONE at the run's own level).  A wrapper
	 * inside a wrapper is read by its own kind: Word's {@code <m:r><w:ins><w:del>}, inserted math another author
	 * deleted (round mathrev-w1), is hidden in the accepted view by its deletion and in the original by its
	 * insertion, and in markup drawn as the two combine, the deletion winning.  Pieces of one revision and author
	 * next to each other are one segment.
	 */
	private void collectRunContent(List<Object> content, Revision outer, String outerAuthor,
			List<RunSegment> out) {
		for (Object o : content) {
			Object u = unwrap(o);
			if (u instanceof org.docx4j.wml.CTMathRunTrackChange) {
				Revision revision = revisionOfWrapper(o);
				if (hidden(revision)) {
					continue;
				}
				org.docx4j.wml.CTMathRunTrackChange change = (org.docx4j.wml.CTMathRunTrackChange) u;
				Revision mark = outer;
				String author = outerAuthor;
				if (view == TextView.MARKUP && revision != Revision.NONE) {
					Resolved res = combine(outer, outerAuthor, revision, change.getAuthor());
					mark = res.revision;
					author = res.author;
				}
				collectRunContent(change.getRest(), mark, author, out);
			} else {
				collectIntoItem(u, segmentFor(out, outer, outerAuthor));
			}
		}
		// other run content (breaks etc.) is dropped by collectIntoItem
	}

	/** The last segment where it has this revision and author, else a new one. */
	private static RunSegment segmentFor(List<RunSegment> out, Revision revision, String author) {
		RunSegment last = out.isEmpty() ? null : out.get(out.size() - 1);
		if (last != null && last.revision == revision && java.util.Objects.equals(last.author, author)) {
			return last;
		}
		RunSegment segment = new RunSegment(revision, author);
		out.add(segment);
		return segment;
	}

	private static void collectIntoItem(Object u, RunSegment segment) {
		if (u instanceof CTRPR) {
			if (segment.rPr == null) {
				segment.rPr = (CTRPR) u;
			}
		} else if (u instanceof CTText) {
			segment.text.append(((CTText) u).getValue());
		} else if (u instanceof org.docx4j.wml.Text) {
			segment.text.append(((org.docx4j.wml.Text) u).getValue());
		}
	}

	/** Whether {@code revision} is drawn in the markup view (moves are unmarked with the fixed colours in FO). */
	private boolean marks(Revision revision) {
		if (view != TextView.MARKUP || revision == Revision.NONE) {
			return false;
		}
		if (html) {
			return true;
		}
		return !((revision == Revision.MOVED_FROM || revision == Revision.MOVED_TO) && inks == null);
	}

	/** The HTML stylesheet class for a revision mark, or null when it is not drawn in markup. */
	private String cssClass(Revision revision) {
		if (view != TextView.MARKUP || revision == Revision.NONE) {
			return null;
		}
		return revision == Revision.INSERTED || revision == Revision.MOVED_TO ? "ins" : "del";
	}

	/**
	 * Applies a revision's mark to rendered MathML: an insertion is colour alone; a deletion
	 * is a horizontal strike; a move away is a double strike and a move here colour alone;
	 * with the fixed colours a move is unmarked.  Each run is marked separately so a
	 * superscript, numerator or denominator gets its own strike at its own height.
	 */
	private void appendMark(Element parent, Revision revision, String author, Element content) {
		String colour = colour(revision, author);
		if (revision == Revision.INSERTED || revision == Revision.MOVED_TO) {
			content.setAttribute("mathcolor", colour);
			parent.appendChild(content);
			return;
		}
		if (revision == Revision.MOVED_FROM) {
			Element outer = strikeElement(colour);
			Element inner = strikeElement(null);
			inner.appendChild(content);
			outer.appendChild(inner);
			parent.appendChild(outer);
			return;
		}
		Element menclose = strikeElement(colour);
		menclose.appendChild(content);
		parent.appendChild(menclose);
	}

	/** A horizontal-strike menclose with the given colour (none inherits), as MathML. */
	private Element strikeElement(String colour) {
		Element menclose = el("menclose");
		menclose.setAttribute("notation", "horizontalstrike");
		if (colour != null) {
			menclose.setAttribute("mathcolor", colour);
		}
		return menclose;
	}

	/** The colour a mark draws in, as #RRGGBB; for moves Word's green unless drawn in the author's ink. */
	private String colour(Revision revision, String author) {
		if (revision == Revision.MOVED_FROM || revision == Revision.MOVED_TO) {
			if (inks != null && movesInAuthorInk) {
				return "#" + inks.hex(author);
			}
			return String.format("#%06X", AuthorInks.MOVED);
		}
		if (inks != null) {
			return "#" + inks.hex(author);
		}
		return revision == Revision.INSERTED ? "#0000FF" : "#FF0000";
	}

	/** Marks a structure's own symbol element: colour alone, or struck for a deletion/move away. */
	private Element ownSymbol(Element symbol, Revision mark, String author) {
		if (!marks(mark)) {
			return symbol;
		}
		if (html) {
			String cssClass = cssClass(mark);
			if (cssClass != null) {
				symbol.setAttribute("class", cssClass);
			}
			return symbol;
		}
		String colour = colour(mark, author);
		if (mark == Revision.DELETED || mark == Revision.MOVED_FROM) {
			Element outer = strikeElement(colour);
			Element inner = mark == Revision.MOVED_FROM ? strikeElement(null) : null;
			if (inner != null) {
				inner.appendChild(symbol);
				outer.appendChild(inner);
			} else {
				outer.appendChild(symbol);
			}
			return outer;
		}
		symbol.setAttribute("mathcolor", colour);
		return symbol;
	}

	/**
	 * Marks a structure element whose own symbol is drawn by its layout (the fraction bar, the
	 * radical sign) by colour alone, returning the node to append.  Word colours just that symbol,
	 * and for a deletion strikes it (round mathrev-w1); a strike along a fraction bar is the bar
	 * itself, and MathML can't confine one to a radical sign, so a strike around the structure
	 * would cross its arguments, which keep their own revisions.  In FO the arguments are given
	 * the default black ({@link #defaultBlack}); in HTML the stylesheet's {@code .del-sym} and
	 * {@code .ins-sym} rules reset them.
	 */
	private Element ownStructure(Element structure, Revision mark, String author) {
		if (!marks(mark)) {
			return structure;
		}
		if (html) {
			String cssClass = cssClass(mark);
			if (cssClass != null) {
				structure.setAttribute("class", cssClass + "-sym");
			}
			return structure;
		}
		structure.setAttribute("mathcolor", colour(mark, author));
		return structure;
	}

	/** The default colour of unmarked argument content inside a marked structure (none in HTML). */
	private String defaultBlack(Revision mark) {
		if (html) {
			return null;
		}
		return marks(mark) ? "#000000" : null;
	}

	private static boolean isDigit(char c) {
		return c >= '0' && c <= '9';
	}

	/** OMML run style/script → MathML mathvariant, or null for the default. */
	private static String mathvariant(CTRPR rPr) {
		STScript scr = (rPr != null && rPr.getScr() != null) ? rPr.getScr().getVal() : null;
		STStyle sty = (rPr != null && rPr.getSty() != null) ? rPr.getSty().getVal() : null;
		boolean bold = sty == STStyle.B || sty == STStyle.BI;
		boolean italic = sty == STStyle.I || sty == STStyle.BI;
		if (scr != null) {
			switch (scr) {
			case SCRIPT:        return bold ? "bold-script" : "script";
			case FRAKTUR:       return bold ? "bold-fraktur" : "fraktur";
			case DOUBLE_STRUCK: return "double-struck";
			case MONOSPACE:     return "monospace";
			case SANS_SERIF:
				if (bold && italic) return "sans-serif-bold-italic";
				if (bold)           return "bold-sans-serif";
				if (italic)         return "sans-serif-italic";
				return "sans-serif";
			case ROMAN:
			default:
				break; // fall through to sty handling
			}
		}
		if (sty == STStyle.P)  return "normal";
		if (sty == STStyle.B)  return "bold";
		if (sty == STStyle.BI) return "bold-italic";
		// STStyle.I (and unset) is the default for an identifier — no attribute
		return null;
	}

	// ----------------------------------------------------------- structures

	private void appendFraction(Element parent, CTF f, Revision mark, String author)
			throws MathConversionException {
		STFType type = (f.getFPr() != null && f.getFPr().getType() != null)
				? f.getFPr().getType().getVal() : null;
		if (type == STFType.LIN) {
			// linear fraction a/b: the slash is the structure's own symbol
			Element mrow = el("mrow");
			appendArg(mrow, f.getNum());
			Element slash = el("mo");
			slash.appendChild(doc.createTextNode("/"));
			mrow.appendChild(ownSymbol(slash, mark, author));
			appendArg(mrow, f.getDen());
			parent.appendChild(mrow);
			return;
		}
		Element mfrac = el("mfrac");
		if (type == STFType.SKW) {
			mfrac.setAttribute("bevelled", "true");
		} else if (type == STFType.NO_BAR) {
			mfrac.setAttribute("linethickness", "0");
		}
		String black = defaultBlack(mark);
		appendArg(mfrac, f.getNum(), black);
		appendArg(mfrac, f.getDen(), black);
		parent.appendChild(ownStructure(mfrac, mark, author));
	}

	private void appendRadical(Element parent, CTRad rad, Revision mark, String author)
			throws MathConversionException {
		boolean degHidden = rad.getRadPr() != null && rad.getRadPr().getDegHide() != null;
		String black = defaultBlack(mark);
		if (!degHidden && hasContent(rad.getDeg())) {
			Element mroot = el("mroot");
			appendArg(mroot, rad.getE(), black);     // base
			appendArg(mroot, rad.getDeg(), black);   // index
			parent.appendChild(ownStructure(mroot, mark, author));
		} else {
			Element msqrt = el("msqrt");
			appendFlat(msqrt, rad.getE(), black);
			parent.appendChild(ownStructure(msqrt, mark, author));
		}
	}

	private void script(Element parent, String tag, CTOMathArg base, CTOMathArg sub, CTOMathArg sup)
			throws MathConversionException {
		Element e = el(tag);
		appendArg(e, base);
		if (sub != null) {
			appendArg(e, sub);
		}
		if (sup != null) {
			appendArg(e, sup);
		}
		parent.appendChild(e);
	}

	private void script2(Element parent, String tag, CTOMathArg base, CTOMathArg script)
			throws MathConversionException {
		Element e = el(tag);
		appendArg(e, base);
		appendArg(e, script);
		parent.appendChild(e);
	}

	private void appendNary(Element parent, CTNary nary, Revision mark, String author)
			throws MathConversionException {
		String chr = (nary.getNaryPr() != null && nary.getNaryPr().getChr() != null)
				? nary.getNaryPr().getChr().getVal() : "∫"; // OMML default: integral
		boolean subHidden = nary.getNaryPr() != null && nary.getNaryPr().getSubHide() != null;
		boolean supHidden = nary.getNaryPr() != null && nary.getNaryPr().getSupHide() != null;
		boolean hasSub = !subHidden && hasContent(nary.getSub());
		boolean hasSup = !supHidden && hasContent(nary.getSup());

		STLimLoc limLoc = (nary.getNaryPr() != null && nary.getNaryPr().getLimLoc() != null)
				? nary.getNaryPr().getLimLoc().getVal() : null;
		boolean underOver = limLoc == STLimLoc.UND_OVR
				|| (limLoc == null && !isIntegral(chr));

		Element op = el("mo");
		op.appendChild(doc.createTextNode(chr));
		op = ownSymbol(op, mark, author);

		Element wrapper;
		if (hasSub && hasSup) {
			wrapper = el(underOver ? "munderover" : "msubsup");
			wrapper.appendChild(op);
			appendArg(wrapper, nary.getSub());
			appendArg(wrapper, nary.getSup());
		} else if (hasSup) {
			wrapper = el(underOver ? "mover" : "msup");
			wrapper.appendChild(op);
			appendArg(wrapper, nary.getSup());
		} else if (hasSub) {
			wrapper = el(underOver ? "munder" : "msub");
			wrapper.appendChild(op);
			appendArg(wrapper, nary.getSub());
		} else {
			wrapper = op;
		}

		Element mrow = el("mrow");
		mrow.appendChild(wrapper);
		if (nary.getE() != null) {
			appendFlat(mrow, nary.getE());
		}
		parent.appendChild(mrow);
	}

	private static boolean isIntegral(String chr) {
		return chr != null && chr.length() == 1
				&& chr.charAt(0) >= '∫' && chr.charAt(0) <= '∳';
	}

	private void appendDelimiter(Element parent, CTD d, Revision mark, String author)
			throws MathConversionException {
		String beg = (d.getDPr() != null && d.getDPr().getBegChr() != null)
				? d.getDPr().getBegChr().getVal() : "(";
		String end = (d.getDPr() != null && d.getDPr().getEndChr() != null)
				? d.getDPr().getEndChr().getVal() : ")";
		String sep = (d.getDPr() != null && d.getDPr().getSepChr() != null)
				? d.getDPr().getSepChr().getVal() : null;

		Element mrow = el("mrow");
		if (beg != null && !beg.isEmpty()) {
			mrow.appendChild(ownSymbol(fence(beg), mark, author));
		}
		boolean first = true;
		for (CTOMathArg arg : d.getE()) {
			if (!first && sep != null && !sep.isEmpty()) {
				mrow.appendChild(ownSymbol(fence(sep), mark, author));
			}
			first = false;
			appendArg(mrow, arg);
		}
		if (end != null && !end.isEmpty()) {
			mrow.appendChild(ownSymbol(fence(end), mark, author));
		}
		parent.appendChild(mrow);
	}

	private Element fence(String chr) {
		Element mo = el("mo");
		mo.appendChild(doc.createTextNode(chr));
		return mo;
	}

	private void appendMatrix(Element parent, CTM m) throws MathConversionException {
		Element mtable = el("mtable");
		for (CTMR row : m.getMr()) {
			Element mtr = el("mtr");
			for (CTOMathArg cell : row.getE()) {
				Element mtd = el("mtd");
				appendFlat(mtd, cell);
				mtr.appendChild(mtd);
			}
			mtable.appendChild(mtr);
		}
		parent.appendChild(mtable);
	}

	private void appendEqArr(Element parent, CTEqArr eqArr) throws MathConversionException {
		Element mtable = el("mtable");
		for (CTOMathArg row : eqArr.getE()) {
			Element mtr = el("mtr");
			Element mtd = el("mtd");
			appendFlat(mtd, row);
			mtr.appendChild(mtd);
			mtable.appendChild(mtr);
		}
		parent.appendChild(mtable);
	}

	private void appendPreScript(Element parent, CTSPre spre) throws MathConversionException {
		Element mm = el("mmultiscripts");
		appendArg(mm, spre.getE());          // base
		mm.appendChild(el("mprescripts"));
		scriptOrNone(mm, spre.getSub());     // pre-subscript
		scriptOrNone(mm, spre.getSup());     // pre-superscript
		parent.appendChild(mm);
	}

	private void scriptOrNone(Element parent, CTOMathArg arg) throws MathConversionException {
		if (hasContent(arg)) {
			appendArg(parent, arg);
		} else {
			parent.appendChild(el("none"));
		}
	}

	private void appendAccent(Element parent, CTAcc acc, Revision mark, String author)
			throws MathConversionException {
		String chr = (acc.getAccPr() != null && acc.getAccPr().getChr() != null)
				? acc.getAccPr().getChr().getVal() : "̂"; // default: combining circumflex
		Element mover = el("mover");
		mover.setAttribute("accent", "true");
		appendArg(mover, acc.getE());
		Element mo = el("mo");
		mo.appendChild(doc.createTextNode(chr));
		mover.appendChild(ownSymbol(mo, mark, author));
		parent.appendChild(mover);
	}

	private void appendBar(Element parent, CTBar bar, Revision mark, String author)
			throws MathConversionException {
		boolean top = bar.getBarPr() != null && bar.getBarPr().getPos() != null
				&& bar.getBarPr().getPos().getVal() == STTopBot.TOP;
		Element e = el(top ? "mover" : "munder");
		e.setAttribute("accent", "true");
		appendArg(e, bar.getE());
		Element mo = el("mo");
		mo.appendChild(doc.createTextNode(top ? "‾" : "_")); // overline / low line
		mo.setAttribute("stretchy", "true");
		e.appendChild(ownSymbol(mo, mark, author));
		parent.appendChild(e);
	}

	/** Function application: name, U+2061 APPLY FUNCTION, argument. */
	private void appendFunc(Element parent, org.docx4j.math.CTFunc fn, Revision mark,
			String author) throws MathConversionException {
		Element mrow = el("mrow");
		appendFlat(mrow, fn.getFName());
		Element apply = el("mo");
		apply.appendChild(doc.createTextNode("⁡"));
		mrow.appendChild(ownSymbol(apply, mark, author));
		appendArg(mrow, fn.getE());
		parent.appendChild(mrow);
	}

	private void appendGroupChr(Element parent, CTGroupChr gc, Revision mark, String author)
			throws MathConversionException {
		String chr = (gc.getGroupChrPr() != null && gc.getGroupChrPr().getChr() != null)
				? gc.getGroupChrPr().getChr().getVal() : "⏟"; // default: bottom brace
		boolean top = gc.getGroupChrPr() != null && gc.getGroupChrPr().getPos() != null
				&& gc.getGroupChrPr().getPos().getVal() == STTopBot.TOP;
		Element e = el(top ? "mover" : "munder");
		appendArg(e, gc.getE());
		Element mo = el("mo");
		mo.appendChild(doc.createTextNode(chr));
		mo.setAttribute("stretchy", "true");
		e.appendChild(ownSymbol(mo, mark, author));
		parent.appendChild(e);
	}

	// ------------------------------------------------------------------ args

	/** Render an argument as exactly one child of {@code parent} (wrapping in
	 *  {@code <mrow>} unless it produces exactly one element). */
	private void appendArg(Element parent, CTOMathArg arg) throws MathConversionException {
		appendArg(parent, arg, null);
	}

	/** As {@link #appendArg(Element, CTOMathArg)}, with a default colour (keeping the wrapper). */
	private void appendArg(Element parent, CTOMathArg arg, String colour)
			throws MathConversionException {
		Element mrow = el("mrow");
		if (colour != null) {
			mrow.setAttribute("mathcolor", colour);
		}
		if (arg != null) {
			appendElements(mrow, arg.getEGOMathElements());
		}
		if (colour == null && mrow.getChildNodes().getLength() == 1) {
			parent.appendChild(mrow.getFirstChild()); // moves the single child
		} else {
			parent.appendChild(mrow); // 0 or >1 children stay wrapped
		}
	}

	/** Render an argument's elements directly into {@code parent} (an implicit
	 *  mrow context such as msqrt, mtd, or an n-ary operand). */
	private void appendFlat(Element parent, CTOMathArg arg) throws MathConversionException {
		appendFlat(parent, arg, null);
	}

	/** As {@link #appendFlat(Element, CTOMathArg)}, with a default colour in a wrapper mrow. */
	private void appendFlat(Element parent, CTOMathArg arg, String colour)
			throws MathConversionException {
		if (arg == null) {
			return;
		}
		if (colour == null) {
			appendElements(parent, arg.getEGOMathElements());
			return;
		}
		Element mrow = el("mrow");
		mrow.setAttribute("mathcolor", colour);
		appendElements(mrow, arg.getEGOMathElements());
		parent.appendChild(mrow);
	}

	private static boolean hasContent(CTOMathArg arg) {
		return arg != null && !arg.getEGOMathElements().isEmpty();
	}

	// ------------------------------------------------------------------ dom

	private void newDoc() throws MathConversionException {
		try {
			DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
			dbf.setNamespaceAware(true);
			doc = dbf.newDocumentBuilder().newDocument();
		} catch (Exception e) {
			throw new MathConversionException("could not create DOM document", e);
		}
	}

	private Element math(boolean display) {
		Element math = el("math");
		if (display) {
			math.setAttribute("display", "block");
		}
		return math;
	}

	private Element el(String name) {
		return doc.createElementNS(MML_NS, name);
	}

	private static Object unwrap(Object o) {
		return (o instanceof JAXBElement) ? ((JAXBElement<?>) o).getValue() : o;
	}

	private static String serialize(Document doc) throws MathConversionException {
		try {
			Transformer t = TransformerFactory.newInstance().newTransformer();
			t.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
			StringWriter sw = new StringWriter();
			t.transform(new DOMSource(doc), new StreamResult(sw));
			return sw.toString();
		} catch (Exception e) {
			throw new MathConversionException("could not serialise MathML", e);
		}
	}
}
