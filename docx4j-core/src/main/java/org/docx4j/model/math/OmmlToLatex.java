package org.docx4j.model.math;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.math.CTAcc;
import org.docx4j.math.CTBar;
import org.docx4j.math.CTBorderBox;
import org.docx4j.math.CTD;
import org.docx4j.math.CTEqArr;
import org.docx4j.math.CTF;
import org.docx4j.math.CTGroupChr;
import org.docx4j.math.CTLimLow;
import org.docx4j.math.CTM;
import org.docx4j.math.CTMR;
import org.docx4j.math.CTNary;
import org.docx4j.math.CTOMath;
import org.docx4j.math.CTOMathArg;
import org.docx4j.math.CTOMathPara;
import org.docx4j.math.CTR;
import org.docx4j.math.CTRPR;
import org.docx4j.math.CTRad;
import org.docx4j.math.CTSSub;
import org.docx4j.math.CTSSubSup;
import org.docx4j.math.CTSSup;
import org.docx4j.math.CTText;
import org.docx4j.math.STStyle;
import org.docx4j.math.STTopBot;

/**
 * OMML to LaTeX: the reverse of docx4j-markdown's {@code LatexToOmml}, for the
 * same subset. Anything outside it throws {@link OmmlMathException} (a reader
 * then flattens the equation to its text, with a warning).
 *
 * <p>The generated LaTeX is normalized: braced arguments ({@code U^{3}},
 * {@code \frac{1}{2}}), shortest symbol command on collisions ({@code \le}
 * not {@code \leq}), display math on one line.</p>
 *
 * <p>Moved from docx4j-markdown's {@code org.docx4j.markdown.math} to docx4j-core in 17.3.4
 * (CR-046 D3), so that the text model's plain text writes math as LaTeX (WD REQ-604); the
 * class left there forwards to this one for a release.</p>
 *
 * @since 17.3.4 (in docx4j-core)
 */
public class OmmlToLatex {

	/** Reverse symbol map: Unicode → shortest LaTeX command. */
	private static final Map<String, String> REVERSE_SYMBOLS = new HashMap<>();
	private static final Map<String, String> REVERSE_NARY = new HashMap<>();
	private static final Map<String, String> REVERSE_ACCENTS = new HashMap<>();

	static {
		for (Map.Entry<String, String> e : LatexSymbols.SYMBOLS.entrySet()) {
			String existing = REVERSE_SYMBOLS.get(e.getValue());
			if (existing == null || shorter(e.getKey(), existing)) {
				REVERSE_SYMBOLS.put(e.getValue(), e.getKey());
			}
		}
		for (Map.Entry<String, String> e : LatexSymbols.NARY.entrySet()) {
			String existing = REVERSE_NARY.get(e.getValue());
			if (existing == null || shorter(e.getKey(), existing)) {
				REVERSE_NARY.put(e.getValue(), e.getKey());
			}
		}
		REVERSE_ACCENTS.put("\u0302", "hat");
		REVERSE_ACCENTS.put("\u0303", "tilde");
		REVERSE_ACCENTS.put("\u0305", "bar");
		REVERSE_ACCENTS.put("\u20D7", "vec");
		REVERSE_ACCENTS.put("\u0307", "dot");
		REVERSE_ACCENTS.put("\u0308", "ddot");
		REVERSE_ACCENTS.put("\u030C", "check");
		REVERSE_ACCENTS.put("\u0306", "breve");
		REVERSE_ACCENTS.put("\u0301", "acute");
		REVERSE_ACCENTS.put("\u0300", "grave");
	}

	private static boolean shorter(String a, String b) {
		return a.length() < b.length()
				|| (a.length() == b.length() && a.compareTo(b) < 0);
	}

	/** Accumulates LaTeX, spacing commands from following letters. */
	private static final class LatexBuilder {
		private final StringBuilder sb = new StringBuilder();
		private boolean commandOpen; // last append was a \letters command

		void command(String name) {
			sb.append('\\').append(name);
			commandOpen = Character.isLetter(name.charAt(name.length() - 1));
		}
		void raw(String s) {
			if (s.isEmpty()) {
				return;
			}
			if (commandOpen && Character.isLetter(s.charAt(0))) {
				sb.append(' ');
			}
			sb.append(s);
			commandOpen = false;
		}
		@Override
		public String toString() {
			return sb.toString();
		}
	}

	/** By default an equation is read as Accept All leaves it: a {@code w:ins}'s content, not a {@code w:del}'s. */
	private Predicate<Object> keep = OmmlToLatex::accepted;

	private static boolean accepted(Object item) {
		Object v = item instanceof JAXBElement ? ((JAXBElement<?>) item).getValue() : item;
		if (v instanceof org.docx4j.wml.RunDel) return false;
		if (!(item instanceof JAXBElement)) return true;
		String name = ((JAXBElement<?>) item).getName().getLocalPart();
		if (v instanceof org.docx4j.wml.CTMathRunTrackChange && "del".equals(name)) return false;
		return !(v instanceof org.docx4j.wml.RunTrackChange && "moveFrom".equals(name));
	}

	/**
	 * Which members of the equation's lists to read: each math element, each piece of a run's
	 * content, each {@code w:ins} or {@code w:del} inside a run (a {@code JAXBElement} of
	 * {@code CTMathRunTrackChange}), and each {@code w:ins}, {@code w:del}, {@code w:moveFrom} or
	 * {@code w:moveTo} around math elements (since 17.3.10). By default everything but a
	 * {@code w:del}'s or a {@code w:moveFrom}'s content, which is the equation after Accept All; the
	 * text model gives the rule of its view (CR-046).
	 *
	 * @return this converter
	 * @since 17.3.4
	 */
	public OmmlToLatex keep(Predicate<Object> keep) {
		this.keep = keep == null ? OmmlToLatex::accepted : keep;
		return this;
	}

	public String convertOMath(CTOMath oMath) throws OmmlMathException {
		LatexBuilder builder = new LatexBuilder();
		elements(oMath.getEGOMathElements(), builder, false);
		return builder.toString().trim();
	}

	/** All the para's equations, joined (display math re-exports on one line). */
	public String convertOMathPara(CTOMathPara oMathPara) throws OmmlMathException {
		StringBuilder sb = new StringBuilder();
		for (CTOMath oMath : oMathPara.getOMath()) {
			if (sb.length() > 0) {
				sb.append(' ');
			}
			sb.append(convertOMath(oMath));
		}
		return sb.toString();
	}

	// ---------------------------------------------------------------- walk

	/**
	 * A mark with no content of its own, which an equation may hold among its elements: a bookmark's, a comment's, a
	 * move's or a custom XML range's start or end, a permission's start or end, a proofing error.  It adds nothing to
	 * the LaTeX; before 17.3.10 one made the conversion fail.  A {@code w:ins}, {@code w:del}, {@code w:moveFrom} or
	 * {@code w:moveTo} around math elements holds content, so it is not one.
	 */
	private static boolean isMarker(Object u) {
		if (u instanceof org.docx4j.wml.RunIns || u instanceof org.docx4j.wml.RunDel
				|| u instanceof org.docx4j.wml.RunTrackChange) {
			return false;
		}
		return u instanceof org.docx4j.wml.CTMarkup || u instanceof org.docx4j.wml.CTPerm
				|| u instanceof org.docx4j.wml.CommentRangeStart || u instanceof org.docx4j.wml.CommentRangeEnd
				|| u instanceof org.docx4j.wml.ProofErr;
	}

	/** The math elements a {@code w:ins}, {@code w:del}, {@code w:moveFrom} or {@code w:moveTo} holds; null for anything else. */
	private static List<Object> wrapperContent(Object u) {
		if (u instanceof org.docx4j.wml.RunIns) return ((org.docx4j.wml.RunIns) u).getCustomXmlOrSmartTagOrSdt();
		if (u instanceof org.docx4j.wml.RunDel) return ((org.docx4j.wml.RunDel) u).getCustomXmlOrSmartTagOrSdt();
		if (u instanceof org.docx4j.wml.RunTrackChange) return ((org.docx4j.wml.RunTrackChange) u).getAccOrBarOrBox();
		return null;
	}

	private void elements(List<Object> elements, LatexBuilder builder, boolean inEqArr)
			throws OmmlMathException {

		for (Object o : elements) {
			if (!keep.test(o)) {
				continue;
			}
			Object u = (o instanceof JAXBElement) ? ((JAXBElement<?>) o).getValue() : o;

			if (isMarker(u)) {
				continue;
			}
			List<Object> held = wrapperContent(u);
			if (held != null) {
				// a w:ins, w:del, w:moveFrom or w:moveTo around math elements, which keep let through
				elements(held, builder, inEqArr);
				continue;
			}
			if (u instanceof CTR) {
				run((CTR) u, builder, inEqArr);
			} else if (u instanceof CTF) {
				CTF f = (CTF) u;
				builder.command("frac");
				bracedArg(f.getNum(), builder);
				bracedArg(f.getDen(), builder);
			} else if (u instanceof CTSSub) {
				CTSSub s = (CTSSub) u;
				base(s.getE(), builder);
				builder.raw("_");
				bracedArg(s.getSub(), builder);
			} else if (u instanceof CTSSup) {
				CTSSup s = (CTSSup) u;
				base(s.getE(), builder);
				builder.raw("^");
				bracedArg(s.getSup(), builder);
			} else if (u instanceof CTSSubSup) {
				CTSSubSup s = (CTSSubSup) u;
				base(s.getE(), builder);
				builder.raw("_");
				bracedArg(s.getSub(), builder);
				builder.raw("^");
				bracedArg(s.getSup(), builder);
			} else if (u instanceof CTRad) {
				rad((CTRad) u, builder);
			} else if (u instanceof CTNary) {
				nary((CTNary) u, builder);
			} else if (u instanceof CTD) {
				delimited((CTD) u, builder);
			} else if (u instanceof CTEqArr) {
				eqArr((CTEqArr) u, builder);
			} else if (u instanceof CTM) {
				matrix("matrix", (CTM) u, builder);
			} else if (u instanceof CTGroupChr) {
				groupChr((CTGroupChr) u, builder);
			} else if (u instanceof CTLimLow) {
				CTLimLow limLow = (CTLimLow) u;
				builder.command("underset");
				bracedArg(limLow.getLim(), builder);
				bracedArg(limLow.getE(), builder);
			} else if (u instanceof CTBorderBox) {
				builder.command("boxed");
				bracedArg(((CTBorderBox) u).getE(), builder);
			} else if (u instanceof org.docx4j.math.CTLimUpp) {
				limUpp((org.docx4j.math.CTLimUpp) u, builder);
			} else if (u instanceof CTAcc) {
				acc((CTAcc) u, builder);
			} else if (u instanceof CTBar) {
				CTBar bar = (CTBar) u;
				boolean top = bar.getBarPr() != null && bar.getBarPr().getPos() != null
						&& bar.getBarPr().getPos().getVal() == STTopBot.TOP;
				builder.command(top ? "overline" : "underline");
				bracedArg(bar.getE(), builder);
			} else if (u instanceof CTOMath) {
				elements(((CTOMath) u).getEGOMathElements(), builder, inEqArr);
			} else {
				throw new OmmlMathException(
						"unsupported OMML element " + u.getClass().getSimpleName());
			}
		}
	}

	/** Collected run pieces; tracked-changes wrappers are resolved during
	 *  collection (CR-010 / issue 348): by default w:ins content included, w:del
	 *  content excluded — the accepted-revisions view of the equation ({@link #keep}). */
	private final class RunPieces {
		CTRPR rPr;
		org.docx4j.wml.RPr wmlRPr;
		final StringBuilder text = new StringBuilder();

		void collect(List<Object> content) {
			for (Object o : content) {
				if (!keep.test(o)) {
					continue;
				}
				Object u = (o instanceof JAXBElement) ? ((JAXBElement<?>) o).getValue() : o;
				if (u instanceof org.docx4j.wml.CTMathRunTrackChange) {
					collect(((org.docx4j.wml.CTMathRunTrackChange) u).getRest());
				} else if (u instanceof CTRPR) {
					if (rPr == null) {
						rPr = (CTRPR) u;
					}
				} else if (u instanceof org.docx4j.wml.RPr) {
					if (wmlRPr == null) {
						wmlRPr = (org.docx4j.wml.RPr) u;
					}
				} else if (u instanceof CTText) {
					text.append(((CTText) u).getValue());
				} else if (u instanceof org.docx4j.wml.Text) {
					text.append(((org.docx4j.wml.Text) u).getValue());
				}
				// other run content (breaks etc) is dropped
			}
		}
	}

	private void run(CTR r, LatexBuilder builder, boolean inEqArr) throws OmmlMathException {

		RunPieces pieces = new RunPieces();
		pieces.collect(r.getContent());
		CTRPR rPr = pieces.rPr;
		org.docx4j.wml.RPr wmlRPr = pieces.wmlRPr;
		String s = pieces.text.toString();
		if (s.isEmpty()) {
			return;
		}

		if (rPr != null && rPr.getNor() != null) {
			String command = "text";
			if (wmlRPr != null && wmlRPr.getB() != null && wmlRPr.getB().isVal()) {
				command = "textbf";
			} else if (wmlRPr != null && wmlRPr.getI() != null && wmlRPr.getI().isVal()) {
				command = "textit";
			}
			builder.command(command);
			builder.raw("{" + escapeText(s) + "}");
			return;
		}
		org.docx4j.math.STScript scr = (rPr != null && rPr.getScr() != null)
				? rPr.getScr().getVal() : null;
		if (scr != null) {
			switch (scr) {
			case SCRIPT: builder.command("mathcal"); break;
			case DOUBLE_STRUCK: builder.command("mathbb"); break;
			case FRAKTUR: builder.command("mathfrak"); break;
			default:
				throw new OmmlMathException("unsupported m:scr " + scr);
			}
			builder.raw("{" + escapeText(s) + "}");
			return;
		}
		STStyle sty = (rPr != null && rPr.getSty() != null) ? rPr.getSty().getVal() : null;
		if (sty == STStyle.P) {
			if (LatexSymbols.FUNCTION_NAMES.contains(s)) {
				builder.command(s);
			} else {
				builder.command("mathrm");
				builder.raw("{" + escapeText(s) + "}");
			}
			return;
		}
		if (sty == STStyle.B) {
			builder.command("mathbf");
			builder.raw("{" + escapeText(s) + "}");
			return;
		}
		if (sty == STStyle.I) {
			builder.command("mathit");
			builder.raw("{" + escapeText(s) + "}");
			return;
		}

		mathChars(s, builder, inEqArr);
	}

	private void mathChars(String s, LatexBuilder builder, boolean inEqArr) {
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			// combining long solidus overlay after a symbol = \not before it
			if (i + 1 < s.length() && s.charAt(i + 1) == '\u0338') {
				builder.command("not");
				i++; // consume the combining char; c is emitted below
			}
			String symbol = REVERSE_SYMBOLS.get(String.valueOf(c));
			if (symbol != null) {
				builder.command(symbol);
				continue;
			}
			switch (c) {
			case '\u2032': builder.raw("'"); break;
			case '\u2009': builder.command(","); break;
			case '\u2005': builder.command(";"); break;
			case '\u2003': builder.command("quad"); break;
			case '{': case '}': case '_': case '^': case '%': case '$': case '#':
				builder.raw("\\" + c);
				break;
			case '&':
				// inside an equation array '&' is the alignment mark
				builder.raw(inEqArr ? "&" : "\\&");
				break;
			case '\\':
				builder.command("backslash"); // not round-trippable; rare
				break;
			default:
				builder.raw(String.valueOf(c));
			}
		}
	}

	private static String escapeText(String s) {
		return s.replace("\\", "\\backslash ")
				.replace("{", "\\{").replace("}", "\\}")
				.replace("&", "\\&").replace("%", "\\%")
				.replace("$", "\\$").replace("#", "\\#")
				.replace("_", "\\_").replace("^", "\\^");
	}

	private void rad(CTRad rad, LatexBuilder builder) throws OmmlMathException {
		builder.command("sqrt");
		boolean degHidden = rad.getRadPr() != null && rad.getRadPr().getDegHide() != null;
		if (!degHidden && rad.getDeg() != null
				&& !rad.getDeg().getEGOMathElements().isEmpty()) {
			builder.raw("[");
			elements(rad.getDeg().getEGOMathElements(), builder, false);
			builder.raw("]");
		}
		bracedArg(rad.getE(), builder);
	}

	private void nary(CTNary nary, LatexBuilder builder) throws OmmlMathException {
		String chr = (nary.getNaryPr() != null && nary.getNaryPr().getChr() != null)
				? nary.getNaryPr().getChr().getVal() : "∫"; // OMML default
		String command = REVERSE_NARY.get(chr);
		if (command == null) {
			throw new OmmlMathException("unsupported n-ary operator " + chr);
		}
		builder.command(command);
		boolean subHidden = nary.getNaryPr() != null && nary.getNaryPr().getSubHide() != null;
		boolean supHidden = nary.getNaryPr() != null && nary.getNaryPr().getSupHide() != null;
		if (!subHidden && nary.getSub() != null) {
			builder.raw("_");
			bracedArg(nary.getSub(), builder);
		}
		if (!supHidden && nary.getSup() != null) {
			builder.raw("^");
			bracedArg(nary.getSup(), builder);
		}
		if (nary.getE() != null) {
			elements(nary.getE().getEGOMathElements(), builder, false);
		}
	}

	private void delimited(CTD d, LatexBuilder builder) throws OmmlMathException {
		String beg = (d.getDPr() != null && d.getDPr().getBegChr() != null)
				? d.getDPr().getBegChr().getVal() : "(";
		String end = (d.getDPr() != null && d.getDPr().getEndChr() != null)
				? d.getDPr().getEndChr().getVal() : ")";
		String sep = (d.getDPr() != null && d.getDPr().getSepChr() != null)
				? d.getDPr().getSepChr().getVal() : null;

		// a lone "{" holding a single equation array is \begin{cases}
		if ("{".equals(beg) && "".equals(end) && sep == null && d.getE().size() == 1
				&& d.getE().get(0).getEGOMathElements().size() == 1) {
			Object only = d.getE().get(0).getEGOMathElements().get(0);
			Object u = (only instanceof JAXBElement) ? ((JAXBElement<?>) only).getValue() : only;
			if (u instanceof CTEqArr) {
				rows("cases", (CTEqArr) u, builder);
				return;
			}
		}

		// () or [] holding a single matrix is \begin{pmatrix} / \begin{bmatrix}
		if (sep == null && d.getE().size() == 1
				&& d.getE().get(0).getEGOMathElements().size() == 1) {
			Object only = d.getE().get(0).getEGOMathElements().get(0);
			Object u = (only instanceof JAXBElement) ? ((JAXBElement<?>) only).getValue() : only;
			if (u instanceof CTM) {
				if ("(".equals(beg) && ")".equals(end)) {
					matrix("pmatrix", (CTM) u, builder);
					return;
				}
				if ("[".equals(beg) && "]".equals(end)) {
					matrix("bmatrix", (CTM) u, builder);
					return;
				}
			}
		}

		// plain round parens re-export bare (the importer makes m:d of those)
		if ("(".equals(beg) && ")".equals(end) && sep == null && d.getE().size() == 1) {
			builder.raw("(");
			elements(d.getE().get(0).getEGOMathElements(), builder, false);
			builder.raw(")");
			return;
		}

		builder.command("left");
		builder.raw(delimiterFor(beg));
		boolean first = true;
		for (CTOMathArg e : d.getE()) {
			if (!first) {
				builder.command("middle");
				builder.raw(delimiterFor(sep == null ? "∣" : sep));
			}
			first = false;
			elements(e.getEGOMathElements(), builder, false);
		}
		builder.command("right");
		builder.raw(delimiterFor(end));
	}

	private static String delimiterFor(String chr) {
		if (chr == null || chr.isEmpty()) {
			return ".";
		}
		switch (chr) {
		case "{": return "\\{";
		case "}": return "\\}";
		case "∣": return "|";
		case "‖": return "\\|";
		case "⟨": return "\\langle ";
		case "⟩": return "\\rangle ";
		case "⌊": return "\\lfloor ";
		case "⌋": return "\\rfloor ";
		case "⌈": return "\\lceil ";
		case "⌉": return "\\rceil ";
		default: return chr;
		}
	}

	private void eqArr(CTEqArr eqArr, LatexBuilder builder) throws OmmlMathException {
		rows("aligned", eqArr, builder);
	}

	private void rows(String environment, CTEqArr eqArr, LatexBuilder builder)
			throws OmmlMathException {
		builder.raw("\\begin{" + environment + "}");
		boolean first = true;
		for (CTOMathArg row : eqArr.getE()) {
			if (!first) {
				builder.raw(" \\\\ ");
			}
			first = false;
			elements(row.getEGOMathElements(), builder, true);
		}
		builder.raw("\\end{" + environment + "}");
	}

	/** Rows of &-separated cells: {@code \begin{matrix}a&b \\ c&d\end{matrix}}. */
	private void matrix(String environment, CTM m, LatexBuilder builder)
			throws OmmlMathException {
		builder.raw("\\begin{" + environment + "}");
		boolean firstRow = true;
		for (CTMR row : m.getMr()) {
			if (!firstRow) {
				builder.raw(" \\\\ ");
			}
			firstRow = false;
			boolean firstCell = true;
			for (CTOMathArg cell : row.getE()) {
				if (!firstCell) {
					builder.raw("&");
				}
				firstCell = false;
				elements(cell.getEGOMathElements(), builder, false);
			}
		}
		builder.raw("\\end{" + environment + "}");
	}

	private void groupChr(CTGroupChr groupChr, LatexBuilder builder) throws OmmlMathException {
		String chr = (groupChr.getGroupChrPr() != null && groupChr.getGroupChrPr().getChr() != null)
				? groupChr.getGroupChrPr().getChr().getVal() : "⏟"; // OMML default: bottom brace
		switch (chr) {
		case "⏟": case "︸":
			builder.command("underbrace");
			break;
		case "⏞": case "︷":
			builder.command("overbrace");
			break;
		default:
			throw new OmmlMathException("unsupported group character " + chr);
		}
		bracedArg(groupChr.getE(), builder);
	}

	/** Content above a base: {@code \xrightarrow} for arrows, else {@code \overset}. */
	private void limUpp(org.docx4j.math.CTLimUpp limUpp, LatexBuilder builder)
			throws OmmlMathException {
		String baseText = null;
		if (limUpp.getE() != null && limUpp.getE().getEGOMathElements().size() == 1) {
			Object only = limUpp.getE().getEGOMathElements().get(0);
			Object u = (only instanceof JAXBElement) ? ((JAXBElement<?>) only).getValue() : only;
			if (u instanceof CTR) {
				StringBuilder sb = new StringBuilder();
				for (Object rc : ((CTR) u).getContent()) {
					Object ru = (rc instanceof JAXBElement) ? ((JAXBElement<?>) rc).getValue() : rc;
					if (ru instanceof CTText) {
						sb.append(((CTText) ru).getValue());
					}
				}
				baseText = sb.toString();
			}
		}
		if ("⟶".equals(baseText) || "⟵".equals(baseText)) {
			builder.command("⟶".equals(baseText) ? "xrightarrow" : "xleftarrow");
			bracedArg(limUpp.getLim(), builder);
			return;
		}
		builder.command("overset");
		bracedArg(limUpp.getLim(), builder);
		bracedArg(limUpp.getE(), builder);
	}

	private void acc(CTAcc acc, LatexBuilder builder) throws OmmlMathException {
		String chr = (acc.getAccPr() != null && acc.getAccPr().getChr() != null)
				? acc.getAccPr().getChr().getVal() : "\u0302"; // OMML default is hat
		String command = REVERSE_ACCENTS.get(chr);
		if (command == null) {
			throw new OmmlMathException("unsupported accent " + chr);
		}
		builder.command(command);
		bracedArg(acc.getE(), builder);
	}

	// ---------------------------------------------------------------- args

	private void bracedArg(CTOMathArg arg, LatexBuilder builder) throws OmmlMathException {
		builder.raw("{");
		if (arg != null) {
			elements(arg.getEGOMathElements(), builder, false);
		}
		builder.raw("}");
	}

	/**
	 * A script base: a single-character plain run stays bare ({@code U^{3}});
	 * anything else is braced. The run is read as {@link #run} reads it, through a
	 * {@code w:ins}/{@code w:del} inside it and the view's {@link #keep}, so a base deleted under
	 * tracking reads alike in the original view and in a resolved copy ({@code mc^{2}}, not
	 * {@code m{c}^{2}}; core-ts check 57's equations, 2026-10-23).
	 */
	private void base(CTOMathArg arg, LatexBuilder builder) throws OmmlMathException {
		if (arg != null && arg.getEGOMathElements().size() == 1) {
			Object o = arg.getEGOMathElements().get(0);
			Object u = (o instanceof JAXBElement) ? ((JAXBElement<?>) o).getValue() : o;
			if (u instanceof CTD || u instanceof CTGroupChr) {
				// scripts bind to a (...) group — or to an underbrace,
				// whose label is its subscript — in LaTeX too: no braces
				elements(arg.getEGOMathElements(), builder, false);
				return;
			}
			if (u instanceof CTR && keep.test(o)) {
				RunPieces pieces = new RunPieces();
				pieces.collect(((CTR) u).getContent());
				boolean plain = pieces.rPr == null;
				String text = pieces.text.length() == 0 ? null : pieces.text.toString();
				if (plain && text != null && text.length() == 1
						&& !REVERSE_SYMBOLS.containsKey(text)
						&& "{}_^%$#&\\".indexOf(text.charAt(0)) < 0) {
					builder.raw(text);
					return;
				}
			}
		}
		bracedArg(arg, builder);
	}

}
