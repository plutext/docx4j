package org.docx4j.fidelity.corpus;

import static org.docx4j.fidelity.corpus.Doc.CARLITO;
import static org.docx4j.fidelity.corpus.Doc.DEJAVU;
import static org.docx4j.fidelity.corpus.Doc.SANS;
import static org.docx4j.fidelity.corpus.Doc.SERIF;
import static org.docx4j.fidelity.corpus.Doc.longProse;
import static org.docx4j.fidelity.corpus.Doc.prose;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.math.BigInteger;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.docx4j.Docx4J;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.Br;
import org.docx4j.wml.HdrFtrRef;
import org.docx4j.wml.JcEnumeration;
import org.docx4j.wml.P;
import org.docx4j.wml.Tc;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.R;
import org.docx4j.wml.STBrType;
import org.docx4j.wml.STLineSpacingRule;
import org.docx4j.wml.Tbl;

/**
 * The probe corpus. Each probe isolates one layout rule (or a small family of
 * related ones) so that a difference in the report points at a rule, not at a
 * document. Ids are stable: they name the golden PDFs.
 */
public final class Corpus {

	private static final org.docx4j.wml.ObjectFactory F = org.docx4j.jaxb.Context.getWmlObjectFactory();

	private static final List<Probe> PROBES = new ArrayList<>();

	// CR-016 fonts-* constants (declared before the static block that uses them)
	/** The sentence every fonts-* case sets, so widths compare across cases and probes. */
	private static final String FONTS_SENTENCE =
			"The quick brown fox jumps over the lazy dog while the farmer watches from the gate.";
	private static final String ARABIC_SENTENCE = "مرحبا بالعالم، هذا نص تجريبي قصير لقياس الخط.";
	private static final String HEBREW_SENTENCE = "שלום עולם, זהו משפט קצר לבדיקת הגופן.";
	private static final String CYRILLIC_GREEK_SENTENCE = "Привет, мир: это короткое предложение. Γειά σου κόσμε, αβγδ εζηθ.";
	private static final String LATIN1_SENTENCE = "café über façade naïve ñandú Ångström œuvre – ¿qué? ½ × ÷";
	/** The face 8132 is set in; Tinos is its metric clone on this machine.
	 *  @since 17.2.0 (CR-001 batch 48, the line-box-bold probe) */
	private static final String TIMES_NEW_ROMAN = "Times New Roman";

	/** Arial's and Times New Roman's PANOSE-1, as Word writes them in fontTable.xml. */
	private static final String PANOSE_ARIAL = "020B0604020202020204";
	/** Arial's PANOSE-1 with the weight digit 03 (light) in place of 06.  @since 17.2.0 */
	private static final String PANOSE_ARIAL_LIGHT = "020B0304020202020204";
	private static final String PANOSE_TIMES = "02020603050405020304";
	/** A real sans's w:sig: Liberation Sans's own OS/2 unicode and code-page ranges, read
	 *  from LiberationSans-Regular.ttf in docx4j-export-fo-fonts-liberation (its PANOSE is
	 *  PANOSE_ARIAL above, Liberation Sans being Arial's metric clone).  Word writes these
	 *  off the font file as it saves, which is what CR-017's authorHad reads. */
	private static final String SIG_LIBERATION_SANS =
			"w:usb0=\"E0000AFF\" w:usb1=\"500078FF\" w:usb2=\"00000021\" w:usb3=\"00000000\""
			+ " w:csb0=\"600001BF\" w:csb1=\"DFF70000\"";


	static {
		// ---------------------------------------------------------- spacing
		PROBES.add(new Probe("spacing-adjacent",
				"space-after of one paragraph meeting space-before of the next: 0/0, 12/0, 0/12, 12/12, 6/12, 12/6 pt", () -> {
			Doc d = Doc.create(15);
			int[][] combos = { {0, 0}, {240, 0}, {0, 240}, {240, 240}, {120, 240}, {240, 120} };
			for (int[] c : combos) {
				d.para("after=" + c[0] / 20 + "pt. " + prose(2)).after(c[0]).add();
				d.para("before=" + c[1] / 20 + "pt. " + prose(2, 3)).before(c[1]).add();
				d.para("plain. " + prose(1, 5)).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("spacing-contextual",
				"contextualSpacing between paragraphs of the same style, then a style change", () -> {
			Doc d = Doc.create(15);
			d.addParagraphStyle("ProbeBody", "Normal", ppr -> {
				PPrBase.Spacing sp = Doc.F.createPPrBaseSpacing();
				sp.setAfter(BigInteger.valueOf(240));
				sp.setBefore(BigInteger.valueOf(240));
				ppr.setSpacing(sp);
			});
			d.addParagraphStyle("ProbeOther", "Normal", ppr -> {
				PPrBase.Spacing sp = Doc.F.createPPrBaseSpacing();
				sp.setAfter(BigInteger.valueOf(240));
				ppr.setSpacing(sp);
			});
			// no direct spacing on these paragraphs: the style's 12pt before/after must apply
			for (int i = 0; i < 4; i++) {
				d.para("same style, contextual. " + prose(1, i)).style("ProbeBody").inheritSpacing().contextual().add();
			}
			d.para("other style. " + prose(1, 4)).style("ProbeOther").inheritSpacing().add();
			for (int i = 0; i < 3; i++) {
				d.para("same style, contextual again. " + prose(1, i + 5)).style("ProbeBody").inheritSpacing().contextual().add();
			}
			d.para("same style, NOT contextual. " + prose(1, 2)).style("ProbeBody").inheritSpacing().add();
			d.para("same style, NOT contextual. " + prose(1, 3)).style("ProbeBody").inheritSpacing().add();
			return d.pkg();
		}));

		PROBES.add(new Probe("spacing-autospacing",
				"beforeAutospacing/afterAutospacing (HTML auto spacing) in consecutive paragraphs", () -> {
			Doc d = Doc.create(15);
			d.para("plain. " + prose(1)).add();
			d.para("auto before+after. " + prose(1, 1)).autospacing(true, true).add();
			d.para("auto before+after. " + prose(1, 2)).autospacing(true, true).add();
			d.para("auto after only. " + prose(1, 3)).autospacing(false, true).add();
			d.para("auto before only. " + prose(1, 4)).autospacing(true, false).add();
			d.para("plain. " + prose(1, 5)).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("spacing-page-top",
				"space-before at top of page: hard page break, pageBreakBefore, section break, natural flow", () -> {
			Doc d = Doc.create(15);
			d.para("first paragraph of document, before=36pt. " + prose(2)).before(720).add();
			d.pageBreak();
			d.para("after hard page break, before=36pt. " + prose(2, 1)).before(720).add();
			d.para("pageBreakBefore, before=36pt. " + prose(2, 2)).before(720).pageBreakBefore().add();
			d.endSection("nextPage");
			d.para("first in new section, before=36pt. " + prose(2, 3)).before(720).add();
			// natural flow: many paragraphs with before=24pt so several land at a page top
			for (int i = 0; i < 40; i++) {
				d.para("natural flow, before=24pt. " + prose(1, i)).before(480).add();
			}
			return d.pkg();
		}));

				PROBES.add(new Probe("spacing-section-start",
				"space-before of the first paragraph after a next-page section break, with the section-break paragraph's space-after 0 / 10 / 20pt, and before smaller than that after", () -> {
			Doc d = Doc.create(15);
			d.para("section 1. " + prose(2)).add();
			d.endSection("nextPage", 0);
			d.para("after break para after=0, before=36pt. " + prose(2, 1)).before(720).add();
			d.endSection("nextPage", 200);
			d.para("after break para after=10pt, before=36pt. " + prose(2, 2)).before(720).add();
			d.endSection("nextPage", 400);
			d.para("after break para after=20pt, before=36pt. " + prose(2, 3)).before(720).add();
			d.endSection("nextPage", 400);
			d.para("after break para after=20pt, before=6pt. " + prose(2, 4)).before(120).add();
			d.endSection("nextPage", 0);
			d.para("after break para after=0, before=0. " + prose(2, 5)).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("spacing-autospacing-context",
				"HTML auto spacing between list items and inside a table cell", () -> {
			Doc d = Doc.create(15);
			d.para("plain. " + prose(1)).add();
			d.para("list item, auto before+after. " + prose(1, 1)).autospacing(true, true).listItem().add();
			d.para("list item, auto before+after. " + prose(1, 2)).autospacing(true, true).listItem().add();
			d.para("list item, auto before+after. " + prose(1, 3)).autospacing(true, true).listItem().add();
			d.para("plain after list. " + prose(1, 4)).add();
			Doc.Table t = new Doc.Table(4000, 4000).fixedLayout();
			org.docx4j.wml.Tr tr = Doc.F.createTr();
			for (int i = 0; i < 2; i++) {
				org.docx4j.wml.Tc tc = Doc.F.createTc();
				tc.getContent().add(d.para("cell auto before+after " + prose(1, i)).noLabel().autospacing(true, true).build());
				tc.getContent().add(d.para("second cell para, auto " + prose(1, i + 2)).noLabel().autospacing(true, true).build());
				tr.getContent().add(tc);
			}
			t.build().getContent().add(tr);
			d.add(t.build());
			d.para("plain after table. " + prose(1, 5)).add();
			return d.pkg();
		}));

		/*
		 * §3.5's "a cell disagrees, and is not settled": a corpus document whose cells hold
		 * bulleted paragraphs carrying w:before="100" w:beforeAutospacing="1" w:after="100"
		 * w:afterAutospacing="1" has Word event rows 34.8pt apart where ours are 21.5 -
		 * about a page of its five, and it is one page short of Word on b54.  Whether the
		 * discriminator is the list, the explicit w:before/w:after beside the autospacing,
		 * or neither is what the rows here vary one at a time: R1 the corpus shape, R2 the
		 * list item with autospacing alone, R3 a plain paragraph with autospacing and the
		 * explicit values, R4 two list items with autospacing, R5 a plain control.
		 */
		PROBES.add(new Probe("spacing-autospacing-cell-list",
				"HTML auto spacing on a bulleted paragraph inside a table cell, with and without "
				+ "explicit w:before/w:after beside it; a plain paragraph the same; two items; a "
				+ "control", () -> {
			Doc d = Doc.create(15);
			d.para("Rows vary the paragraph inside a fixed 2-column table cell. " + prose(1)).add();
			Doc.Table t = new Doc.Table(4000, 4000).fixedLayout();
			t.build().getContent().clear();
			for (int r = 1; r <= 5; r++) {
				org.docx4j.wml.Tr tr = Doc.F.createTr();
				org.docx4j.wml.Tc left = Doc.F.createTc();
				left.getContent().add(d.para("R" + r).noLabel().build());
				org.docx4j.wml.Tc right = Doc.F.createTc();
				switch (r) {
				case 1:
					right.getContent().add(d.para("list item, auto before+after, explicit 100/100. " + prose(1, 1))
							.noLabel().autospacing(true, true).before(100).after(100).listItem().build());
					break;
				case 2:
					right.getContent().add(d.para("list item, auto before+after only. " + prose(1, 2))
							.noLabel().autospacing(true, true).listItem().build());
					break;
				case 3:
					right.getContent().add(d.para("plain, auto before+after, explicit 100/100. " + prose(1, 3))
							.noLabel().autospacing(true, true).before(100).after(100).build());
					break;
				case 4:
					right.getContent().add(d.para("first of two list items, auto before+after, explicit 100/100. " + prose(1, 4))
							.noLabel().autospacing(true, true).before(100).after(100).listItem().build());
					right.getContent().add(d.para("second list item, the same. " + prose(1, 5))
							.noLabel().autospacing(true, true).before(100).after(100).listItem().build());
					break;
				default:
					right.getContent().add(d.para("plain control, no spacing. " + prose(1, 6)).noLabel().build());
				}
				tr.getContent().add(left);
				tr.getContent().add(right);
				t.build().getContent().add(tr);
			}
			d.add(t.build());
			d.para("after the table. " + prose(1, 7)).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("spacing-in-table",
				"paragraph space-before/after inside table cells (Word applies them at cell top and, since 2013, bottom)", () -> {
			Doc d = Doc.create(15);
			d.para("before table. " + prose(1)).add();
			Doc.Table t = new Doc.Table(4000, 4000).fixedLayout();
			t.row(SERIF, 24, false, "no spacing", "no spacing");
			d.add(t.build());
			d.para("between tables. " + prose(1, 1)).after(240).add();
			Doc.Table t2 = new Doc.Table(4000, 4000).fixedLayout();
			t2.build().getContent().clear();
			// cells whose single paragraph has before=12pt after=12pt
			org.docx4j.wml.Tr tr = Doc.F.createTr();
			for (int i = 0; i < 2; i++) {
				org.docx4j.wml.Tc tc = Doc.F.createTc();
				P p = d.para("cell before=after=12pt " + prose(1, i)).noLabel().before(240).after(240).build();
				tc.getContent().add(p);
				tr.getContent().add(tc);
			}
			t2.build().getContent().add(tr);
			d.add(t2.build());
			d.para("after table. " + prose(1, 2)).before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------- line height
		PROBES.add(new Probe("line-auto",
				"auto line spacing 1.0 / 1.08 / 1.15 / 1.5 / 2.0 in four fonts", () -> {
			Doc d = Doc.create(15);
			String[] fonts = { SERIF, CARLITO, SANS, DEJAVU };
			int[] sizes = { 24, 22, 20, 20 };
			int[] lines = { 240, 259, 276, 360, 480 };
			for (int f = 0; f < fonts.length; f++) {
				for (int l : lines) {
					d.para(fonts[f] + " " + sizes[f] / 2 + "pt line=" + l + " auto. " + prose(3, l % 8))
							.font(fonts[f], sizes[f]).line(l, STLineSpacingRule.AUTO).add();
				}
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("line-exact-atleast",
				"exact and atLeast line spacing, including exact smaller than the font (clipping)", () -> {
			Doc d = Doc.create(15);
			d.para("exact 12pt with 12pt font. " + prose(3)).line(240, STLineSpacingRule.EXACT).add();
			d.para("exact 9pt with 12pt font (clips). " + prose(3, 1)).line(180, STLineSpacingRule.EXACT).add();
			d.para("exact 24pt with 12pt font. " + prose(3, 2)).line(480, STLineSpacingRule.EXACT).add();
			d.para("atLeast 6pt with 12pt font (natural wins). " + prose(3, 3)).line(120, STLineSpacingRule.AT_LEAST).add();
			d.para("atLeast 20pt with 12pt font. " + prose(3, 4)).line(400, STLineSpacingRule.AT_LEAST).add();
			d.para("no w:line at all (inherits). " + prose(3, 5)).noLine().add();
			return d.pkg();
		}));

		PROBES.add(new Probe("line-mixed",
				"mixed run sizes in a line, superscript, and a large paragraph mark", () -> {
			Doc d = Doc.create(15);
			d.para("single-size control. " + prose(2)).add();
			d.para().text("small 10pt run, ").run("then a 24pt run, ", SERIF, 48, null)
					.run("then 10pt again. " + prose(2, 1), SERIF, 20, null).font(SERIF, 20).add();
			d.para().text("with superscript").run("2", SERIF, 24, Doc::superscript)
					.run(" continuing. " + prose(2, 2), SERIF, 24, null).add();
			d.para("paragraph mark is 36pt, runs are 12pt. " + prose(2, 3)).markSize(72).add();
			d.para("bold run inside. ").run("bold text " + prose(1, 4), SERIF, 24, Doc::bold).add();
			d.para("control again. " + prose(2, 5)).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------- line breaking
		PROBES.add(new Probe("break-justified",
				"justified prose in three fonts (line-break parity)", () -> {
			Doc d = Doc.create(15);
			String[] fonts = { SERIF, CARLITO, SANS };
			int[] sizes = { 24, 22, 20 };
			for (int f = 0; f < fonts.length; f++) {
				for (int i = 0; i < 4; i++) {
					d.para(prose(6, i * 2)).font(fonts[f], sizes[f]).jc(JcEnumeration.BOTH).after(120).add();
				}
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("break-ragged",
				"left-aligned prose in three fonts, with indents (line-break parity)", () -> {
			Doc d = Doc.create(15);
			String[] fonts = { SERIF, CARLITO, SANS };
			int[] sizes = { 24, 22, 20 };
			for (int f = 0; f < fonts.length; f++) {
				d.para(prose(6, 1)).font(fonts[f], sizes[f]).after(120).add();
				d.para(prose(6, 3)).font(fonts[f], sizes[f]).after(120).indent(720, 720, 0).add();
				d.para(prose(6, 5)).font(fonts[f], sizes[f]).after(120).indent(720, 0, 360).add();
			}
			return d.pkg();
		}));

		// ---------------------------------------------------------- hyphenation
		PROBES.add(new Probe("hyphenation",
				"automatic hyphenation, English, w:hyphenationZone 360 and no consecutive limit:"
				+ " justified and ragged prose of long words, narrow measures, a suppressAutoHyphens"
				+ " paragraph and a paragraph of capitals", () -> {
			Doc d = Doc.create(15);
			d.documentLanguage("en-US");
			d.hyphenation(true, 360, 0, false);
			// justified: Word hyphenates where the gap left by the next word exceeds the zone
			for (int i = 0; i < 5; i++) {
				d.para(longProse(2, i * 2)).lang("en-US").jc(JcEnumeration.BOTH).after(120).add();
			}
			// ragged right: the same rule, with no space compression to confuse it
			for (int i = 0; i < 5; i++) {
				d.para(longProse(2, i * 2 + 1)).lang("en-US").after(120).add();
			}
			// narrow measures, where a long word leaves a big gap on nearly every line
			for (int i = 0; i < 3; i++) {
				d.para(longProse(2, i)).lang("en-US").indent(2160, 0, 0).after(120).add();
			}
			d.para(longProse(2, 4)).lang("en-US").jc(JcEnumeration.BOTH).indent(2880, 0, 0).after(120).add();
			// small type, so a hyphenation point falls inside the zone more often
			d.para(longProse(3, 2)).lang("en-US").font(SERIF, 16).jc(JcEnumeration.BOTH).after(120).add();
			d.para(longProse(3, 5)).lang("en-US").font(SERIF, 16).after(120).add();
			// this paragraph alone is exempt
			d.para("suppressAutoHyphens. " + longProse(2, 3)).lang("en-US")
					.suppressAutoHyphens().jc(JcEnumeration.BOTH).after(120).add();
			// capitals: hyphenated here (the control for the doNotHyphenateCaps probe)
			d.para(longProse(2, 6).toUpperCase()).lang("en-US").jc(JcEnumeration.BOTH).after(120).add();
			d.para(longProse(2, 7)).lang("en-US").jc(JcEnumeration.BOTH).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("hyphenation-zone",
				"automatic hyphenation with w:hyphenationZone 720, w:consecutiveHyphenLimit 2 and"
				+ " w:doNotHyphenateCaps: the same prose as the hyphenation probe", () -> {
			Doc d = Doc.create(15);
			d.documentLanguage("en-US");
			d.hyphenation(true, 720, 2, true);
			for (int i = 0; i < 5; i++) {
				d.para(longProse(2, i * 2)).lang("en-US").jc(JcEnumeration.BOTH).after(120).add();
			}
			for (int i = 0; i < 5; i++) {
				d.para(longProse(2, i * 2 + 1)).lang("en-US").after(120).add();
			}
			for (int i = 0; i < 3; i++) {
				d.para(longProse(2, i)).lang("en-US").indent(2160, 0, 0).after(120).add();
			}
			d.para(longProse(2, 4)).lang("en-US").jc(JcEnumeration.BOTH).indent(2880, 0, 0).after(120).add();
			d.para(longProse(3, 2)).lang("en-US").font(SERIF, 16).jc(JcEnumeration.BOTH).after(120).add();
			d.para(longProse(3, 5)).lang("en-US").font(SERIF, 16).after(120).add();
			// all capitals: w:doNotHyphenateCaps leaves these words whole
			d.para(longProse(2, 6).toUpperCase()).lang("en-US").jc(JcEnumeration.BOTH).after(120).add();
			d.para(longProse(2, 7)).lang("en-US").jc(JcEnumeration.BOTH).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------- tables
		PROBES.add(new Probe("table-fixed",
				"fixed-layout tables: default borders, indent, thick borders, cell margins", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();
			d.add(new Doc.Table(2000, 3000, 4000).fixedLayout()
					.row(SERIF, 24, false, "a", "bb", "ccc")
					.row(SERIF, 24, false, prose(1), prose(1, 1), prose(1, 2)).build());
			d.para("indent 720. " + prose(1, 3)).before(240).after(240).add();
			d.add(new Doc.Table(3000, 3000).fixedLayout().indent(720)
					.row(SERIF, 24, false, "indented", "table").build());
			d.para("thick borders 3pt. " + prose(1, 4)).before(240).after(240).add();
			d.add(new Doc.Table(3000, 3000).fixedLayout().borders(24)
					.row(SERIF, 24, false, "thick", "borders")
					.row(SERIF, 24, false, prose(1, 5), "x").build());
			d.para("cell margins 144/72. " + prose(1, 6)).before(240).after(240).add();
			d.add(new Doc.Table(3000, 3000).fixedLayout().cellMargins(144, 72)
					.row(SERIF, 24, false, "margins", "here")
					.row(SERIF, 24, false, prose(1, 7), "y").build());
			d.para("after. " + prose(1, 7)).before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-autofit",
				"autofit tables: auto widths with short and long content, then a mix of dxa and auto cells", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();
			d.add(new Doc.Table(3000, 3000, 3000).autoWidth()
					.row(SERIF, 24, true, "short", "medium length cell", prose(2))
					.row(SERIF, 24, true, "a", "b", "c").build());
			d.para("mixed. " + prose(1, 1)).before(240).after(240).add();
			d.add(new Doc.Table(1500, 6000).autoWidth()
					.row(SERIF, 24, true, "fixed 1500?", prose(3))
					.row(SERIF, 24, false, "dxa", "dxa " + prose(1)).build());
			d.para("after. " + prose(1, 2)).before(240).add();
			return d.pkg();
		}));

				PROBES.add(new Probe("table-width",
				"autofit with w:tblW 50% (pct), 5000 twips (dxa) and auto: same auto-width cells in each", () -> {
			Doc d = Doc.create(15);
			String[][] rows = { { "short", "medium length cell", prose(2) }, { "a", "b", "c" } };
			for (String[] spec : new String[][] { { "2500", "pct" }, { "5000", "dxa" }, { "0", "auto" } }) {
				d.para("tblW " + spec[0] + " " + spec[1] + ". " + prose(1)).after(240).add();
				Doc.Table t = new Doc.Table(3000, 3000, 3000).tableWidth(Integer.parseInt(spec[0]), spec[1]);
				for (String[] r : rows) t.row(SERIF, 24, true, r);
				d.add(t.build());
			}
			d.para("after. " + prose(1, 1)).before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-span",
				"cells spanning columns (gridSpan) under autofit and under fixed layout", () -> {
			Doc d = Doc.create(15);
			d.para("autofit with spans. " + prose(1)).after(240).add();
			Doc.Table t = new Doc.Table(3000, 3000, 3000).autoWidth();
			t.rowOf(null, null, t.cell("spans two columns: " + prose(1, 2), SERIF, 24, 2, null), t.cell("third", SERIF, 24, 1, null));
			t.rowOf(null, null, t.cell("one", SERIF, 24, 1, null), t.cell("two " + prose(1, 3), SERIF, 24, 1, null), t.cell("three", SERIF, 24, 1, null));
			t.rowOf(null, null, t.cell("first", SERIF, 24, 1, null), t.cell("spans two: " + prose(1, 4), SERIF, 24, 2, null));
			d.add(t.build());
			d.para("fixed with spans. " + prose(1, 1)).before(240).after(240).add();
			Doc.Table f = new Doc.Table(2000, 3000, 4000).fixedLayout();
			f.rowOf(null, null, f.cell("spans two " + prose(1, 5), SERIF, 24, 2, 5000), f.cell("third " + prose(1, 6), SERIF, 24, 1, 4000));
			f.rowOf(null, null, f.cell("one", SERIF, 24, 1, 2000), f.cell("two", SERIF, 24, 1, 3000), f.cell("three", SERIF, 24, 1, 4000));
			d.add(f.build());
			d.para("after. " + prose(1, 7)).before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-nested",
				"a fixed 2-column table nested in the second cell of an autofit table", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();
			Doc.Table inner = new Doc.Table(1500, 1500).fixedLayout();
			inner.row(SERIF, 20, false, "in a", "in b").row(SERIF, 20, false, prose(1, 1), "x");
			Doc.Table outer = new Doc.Table(3000, 3000, 3000).autoWidth();
			outer.rowOf(null, null, outer.cell("outer left " + prose(1, 2), SERIF, 24, 1, null),
					outer.cellWith(inner.build(), "after nested", SERIF, 24),
					outer.cell("outer right", SERIF, 24, 1, null));
			d.add(outer.build());
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-floating",
				"a floating table (tblpPr, right of the margin, 1in down) with body text flowing beside it", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();
			Doc.Table t = new Doc.Table(2000, 2000).fixedLayout().floating(4500, 1440);
			t.row(SERIF, 24, false, "float a", "float b").row(SERIF, 24, false, prose(1, 1), "y");
			d.add(t.build());
			for (int i = 0; i < 6; i++) {
				d.para(prose(4, i + 2)).after(160).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("table-cellspacing",
				"tblCellSpacing 72 twips (separate borders) and default, same content", () -> {
			Doc d = Doc.create(15);
			d.para("cell spacing 72 twips. " + prose(1)).after(240).add();
			d.add(new Doc.Table(3000, 3000).fixedLayout().cellSpacing(72)
					.row(SERIF, 24, false, "spaced", "borders")
					.row(SERIF, 24, false, prose(1, 1), "z").build());
			d.para("no cell spacing. " + prose(1, 2)).before(240).after(240).add();
			d.add(new Doc.Table(3000, 3000).fixedLayout()
					.row(SERIF, 24, false, "collapsed", "borders")
					.row(SERIF, 24, false, prose(1, 1), "z").build());
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-rowheight",
				"trHeight atLeast 600 (bigger than one line), atLeast 100 (smaller), exact 600, exact 200 (smaller than the text)", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();
			Doc.Table t = new Doc.Table(4000, 4000).fixedLayout();
			t.rowOf(600, org.docx4j.wml.STHeightRule.AT_LEAST, t.cell("atLeast 600", SERIF, 24, 1, 4000), t.cell("one line", SERIF, 24, 1, 4000));
			t.rowOf(100, org.docx4j.wml.STHeightRule.AT_LEAST, t.cell("atLeast 100", SERIF, 24, 1, 4000), t.cell(prose(1, 1), SERIF, 24, 1, 4000));
			t.rowOf(600, org.docx4j.wml.STHeightRule.EXACT, t.cell("exact 600", SERIF, 24, 1, 4000), t.cell("one line", SERIF, 24, 1, 4000));
			t.rowOf(200, org.docx4j.wml.STHeightRule.EXACT, t.cell("exact 200 clips", SERIF, 24, 1, 4000), t.cell(prose(1, 2), SERIF, 24, 1, 4000));
			t.rowOf(null, null, t.cell("no height", SERIF, 24, 1, 4000), t.cell("one line", SERIF, 24, 1, 4000));
			d.add(t.build());
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------- page furniture
		PROBES.add(new Probe("page-header-footer",
				"one-line header/footer in section 1; four-line header in section 2; body pushed down", () -> {
			Doc d = Doc.create(15);
			d.addHeader(SANS, 20, "Section one header");
			d.addFooter(SANS, 20, "Section one footer");
			for (int i = 0; i < 12; i++) {
				d.para(prose(4, i)).after(160).add();
			}
			d.endSection("nextPage");
			d.addHeader(SANS, 20, "Section two header line 1", "line 2", "line 3", "line 4 (body must start below this)");
			d.addFooter(SANS, 20, "Section two footer line 1", "line 2");
			for (int i = 0; i < 12; i++) {
				d.para(prose(4, i + 3)).after(160).add();
			}
			return d.pkg();
		}));

				PROBES.add(new Probe("widow-orphan",
				"three-line paragraphs straddling page bottoms with widowControl on (section 1) and off (section 2)", () -> {
			Doc d = Doc.create(15);
			for (int i = 0; i < 34; i++) {
				d.para(prose(3, i)).add();
			}
			d.endSection("nextPage", 0);
			for (int i = 0; i < 34; i++) {
				d.para(prose(3, i + 1)).widowControl(false).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("page-first-even-odd",
				"different first-page header, even/odd headers and footers, over five pages", () -> {
			Doc d = Doc.create(15);
			d.addHeader(org.docx4j.wml.HdrFtrRef.FIRST, SANS, 20, "FIRST PAGE HEADER");
			d.addHeader(org.docx4j.wml.HdrFtrRef.EVEN, SANS, 20, "even page header");
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, SANS, 20, "odd page header");
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, SANS, 20, "odd footer");
			d.addFooter(org.docx4j.wml.HdrFtrRef.EVEN, SANS, 20, "even footer");
			for (int i = 0; i < 60; i++) {
				d.para(prose(3, i)).after(160).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("page-tall-header",
				"a 12-line header whose height exceeds the top margin (body must move down), and a 6-line footer", () -> {
			Doc d = Doc.create(15);
			String[] h = new String[12];
			for (int i = 0; i < 12; i++) h[i] = "tall header line " + (i + 1);
			d.addHeader(SANS, 20, h);
			d.addFooter(SANS, 20, "footer 1", "footer 2", "footer 3", "footer 4", "footer 5", "footer 6");
			for (int i = 0; i < 30; i++) {
				d.para(prose(3, i)).after(160).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("page-header-footnotes",
				"four-line header and two-line footer at 0.25in/0.75in distances, with footnotes in the flow (one near the page bottom)", () -> {
			Doc d = Doc.create(15);
			d.headerFooterDistance(360, 1080);
			d.addHeader(SANS, 20, "Header line 1", "Header line 2", "Header line 3", "Header line 4 (body starts below this)");
			d.addFooter(SANS, 20, "Footer line 1", "Footer line 2 (body ends above this)");
			d.para("first paragraph").run(d.footnoteRef("A short footnote.", SERIF, 20)).text(" " + prose(2)).after(160).add();
			d.para(prose(2, 1)).run(d.footnoteRef("A long footnote: " + prose(4, 2), SERIF, 20)).text(" " + prose(1, 3)).after(160).add();
			for (int i = 0; i < 24; i++) {
				Doc.Para p = d.para(prose(3, i + 2)).after(160);
				if (i % 5 == 4) p.run(d.footnoteRef("Footnote in the flow, paragraph " + i + ". " + prose(1, i), SERIF, 20));
				p.add();
			}
			d.finishFootnotes();
			return d.pkg();
		}));
		PROBES.add(new Probe("page-first-even-odd-heights",
				"first-page header of three lines, even header of one, odd header of five with a picture; one-line odd and three-line even footers; six pages", () -> {
			Doc d = Doc.create(15);
			d.addHeader(org.docx4j.wml.HdrFtrRef.FIRST, SANS, 20, "FIRST PAGE HEADER line 1", "first line 2", "first line 3");
			d.addHeader(org.docx4j.wml.HdrFtrRef.EVEN, SANS, 20, "even page header");
			java.util.List<org.docx4j.wml.P> odd = new java.util.ArrayList<>();
			odd.add(Doc.plainParagraph("odd page header line 1", SANS, 20));
			odd.add(Doc.plainParagraph("odd line 2", SANS, 20));
			odd.add(d.pictureParagraph(240, 60, 2160));
			odd.add(Doc.plainParagraph("odd line 4", SANS, 20));
			odd.add(Doc.plainParagraph("odd line 5 (body starts below this)", SANS, 20));
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, odd);
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, SANS, 20, "odd footer");
			d.addFooter(org.docx4j.wml.HdrFtrRef.EVEN, SANS, 20, "even footer line 1", "even footer line 2", "even footer line 3");
			for (int i = 0; i < 72; i++) {
				d.para(prose(3, i)).after(160).add();
			}
			return d.pkg();
		}));
		PROBES.add(new Probe("footnote-space-after",
				"paragraphs with 24pt space after ending against a footnote area (section 1) and against a plain page bottom (section 2, control): is the space after kept above the footnotes?", () -> {
			Doc d = Doc.create(15);
			for (int i = 0; i < 26; i++) {
				Doc.Para p = d.para(prose(2, i)).after(480);
				if (i % 4 == 0) p.run(d.footnoteRef("Note for paragraph " + i + ". " + prose(1, i), SERIF, 20));
				p.add();
			}
			d.endSection("nextPage", 0);
			for (int i = 0; i < 26; i++) {
				d.para(prose(2, i + 1)).after(480).add();
			}
			d.finishFootnotes();
			return d.pkg();
		}));
		PROBES.add(new Probe("page-landscape-margins",
				"section 1 A4 portrait 1in margins; section 2 A4 landscape with 0.5in/1.5in/0.75in/2in margins; section 3 Letter portrait 0.75in", () -> {
			Doc d = Doc.create(15);
			for (int i = 0; i < 6; i++) d.para(prose(3, i)).after(160).add();
			d.endSection("nextPage", 0);
			d.pageGeometry(16839, 11907, true, 720, 2160, 1080, 2880);
			for (int i = 0; i < 8; i++) d.para(prose(3, i + 2)).after(160).add();
			d.endSection("nextPage", 0);
			d.pageGeometry(12240, 15840, false, 1080, 1080, 1080, 1080);
			for (int i = 0; i < 8; i++) d.para(prose(3, i + 4)).after(160).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("footnotes",
				"short and long footnotes, several on one page, one near the page bottom", () -> {
			Doc d = Doc.create(15);
			d.para("first paragraph").run(d.footnoteRef("A short footnote.", SERIF, 20)).text(" " + prose(2)).after(160).add();
			d.para(prose(2, 1)).run(d.footnoteRef("A long footnote: " + prose(4, 2), SERIF, 20)).text(" " + prose(1, 3)).after(160).add();
			for (int i = 0; i < 20; i++) {
				Doc.Para p = d.para(prose(3, i + 2)).after(160);
				if (i % 6 == 5) p.run(d.footnoteRef("Footnote in the flow, paragraph " + i + ". " + prose(1, i), SERIF, 20));
				p.add();
			}
			d.finishFootnotes();
			return d.pkg();
		}));

		PROBES.add(new Probe("image-anchored",
				"anchored pictures: square wrap at the right margin, top-and-bottom wrap, behind text, and a square wrap at a left offset", () -> {
			Doc d = Doc.create(15);
			d.para("square wrap, right of margin. " + prose(1)).after(160).run(d.anchoredImage(200, 150, 1440000L, 1080000L, "square", "right", 0, 0)).add();
			for (int i = 0; i < 4; i++) d.para(prose(3, i + 1)).after(160).add();
			d.para("top and bottom wrap, centred. " + prose(1, 2)).after(160).run(d.anchoredImage(300, 100, 2160000L, 720000L, "topAndBottom", "center", 0, 0)).add();
			for (int i = 0; i < 3; i++) d.para(prose(3, i + 3)).after(160).add();
			d.para("behind text at a left offset. " + prose(1, 4)).after(160).run(d.anchoredImage(200, 100, 1440000L, 720000L, "none", null, 914400L, 0)).add();
			for (int i = 0; i < 3; i++) d.para(prose(3, i + 5)).after(160).add();
			d.para("square wrap at a left offset of 1in, 0.5in below the paragraph. " + prose(1, 6)).after(160).run(d.anchoredImage(150, 150, 1080000L, 1080000L, "square", null, 914400L, 457200L)).add();
			for (int i = 0; i < 4; i++) d.para(prose(3, i + 6)).after(160).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------- images
		PROBES.add(new Probe("kern-title",
				"kerning: w:kern at, above and below the run size, via the Title style, and none (control)", () -> {
			Doc d = Doc.create(15);
			String pairs = "AVAILABLE TAX WAYS To Yo Vo Wa Te Ty. Typography AWAY from the Valley; PAY VAT AT LA. "
					+ "Two Yachts, Toy Yaks, Wavy Tyres. ";
			d.para("no kern, 12pt (control). " + pairs + prose(2)).after(160).add();
			d.para().run("kern 28 at 28pt (kerns). " + pairs, SERIF, 56, Doc.kern(28)).after(160).add();
			d.para().run("kern 28 at 12pt (below threshold, no kern). " + pairs + prose(2, 1), SERIF, 24, Doc.kern(28)).after(160).add();
			d.para().run("kern 24 at 12pt (at threshold, kerns). " + pairs + prose(2, 2), SERIF, 24, Doc.kern(24)).after(160).add();
			d.para().run("kern 28 at 14pt (at threshold, kerns). " + pairs + prose(2, 3), SERIF, 28, Doc.kern(28)).after(160).add();
			d.para().run("kern 2 at 12pt, prose (kerns). " + prose(4, 4), SERIF, 24, Doc.kern(2)).after(160).add();
			d.para("Title style (kern 28 from the style). " + pairs).style("Title").add();
			d.para("no kern again (control). " + pairs + prose(2, 5)).after(160).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("spacing-char",
				"character spacing (w:spacing): expanded 0.25, 1 and 3pt, condensed 0.5pt, and a control; does the expansion apply to spaces?", () -> {
			Doc d = Doc.create(15);
			String pairs = "AVAILABLE TAX WAYS To Yo Vo Wa Te Ty. Two Yachts, Toy Yaks, Wavy Tyres. ";
			d.para("control, no spacing. " + pairs + prose(2)).after(160).add();
			d.para().run("expanded 0.25pt (w:spacing 5). " + pairs + prose(2, 1), SERIF, 24, Doc.charSpacing(5)).after(160).add();
			d.para().run("expanded 1pt (w:spacing 20). " + pairs + prose(2, 2), SERIF, 24, Doc.charSpacing(20)).after(160).add();
			d.para().run("expanded 3pt (w:spacing 60). " + pairs + prose(2, 3), SERIF, 24, Doc.charSpacing(60)).after(160).add();
			d.para().run("condensed 0.5pt (w:spacing -10). " + pairs + prose(2, 4), SERIF, 24, Doc.charSpacing(-10)).after(160).add();
			d.para("control again. " + pairs + prose(2, 5)).after(160).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("image-inline",
				"inline images: small in a line of text, and a wide one on its own", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();
			P p = d.para("text then image ").build();
			p.getContent().add(d.inlineImage(200, 80, 2160L)); // 1.5in wide (twips)
			p.getContent().add(Doc.run(" then text. " + prose(1, 1), SERIF, 24, null));
			d.add(p);
			d.para("wide image next. " + prose(1, 2)).before(240).after(240).add();
			P wide = d.para().noLabel().build();
			wide.getContent().add(d.inlineImage(600, 200, 8640L)); // 6in wide (twips)
			d.add(wide);
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------- table indent (N7 probe)
		PROBES.add(tableIndentProbe(15));
		PROBES.add(tableIndentProbe(14));

		PROBES.add(new Probe("ptab-right",
				"a right w:ptab in the header and in the body, and a paragraph with a right indent", () -> {
			Doc d = Doc.create(15);

			List<P> header = new ArrayList<>();
			P h = Doc.plainParagraph("left text", SANS, 20);
			h.getContent().add(rightPtab());
			h.getContent().add(Doc.run("right text", SANS, 20, null));
			header.add(h);
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, header);

			d.para("before the ptab paragraph. " + prose(1)).after(240).add();

			P body = d.para("body left").noLabel().build();
			body.getContent().add(rightPtab());
			body.getContent().add(Doc.run("body right", SERIF, 24, null));
			d.add(body);

			d.para("right indent 1440. " + prose(2, 1)).before(240).after(240).indent(0, 0, 0).add();
			P indented = d.para("this paragraph has w:ind right=1440. " + prose(2, 2)).noLabel().build();
			PPrBase.Ind ind = Doc.F.createPPrBaseInd();
			ind.setRight(BigInteger.valueOf(1440));
			indented.getPPr().setInd(ind);
			d.add(indented);

			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		// ------------------------------------- rules 17.0.5 added, to be re-measured

		/*
		 * §4.4 used to say "a line holding a tab is laid out from the left whatever the
		 * paragraph's w:jc".  Settled by this probe's golden: Word sizes the tabs as if
		 * the line began at the left indent, and then aligns the whole line - the tabs'
		 * widths counted in - by the w:jc; a justified line is laid out from the start.
		 * A leading tab, a mid-line tab and a trailing tab under each of centre, right
		 * and justified.
		 */
		PROBES.add(new Probe("tab-jc",
				"centre/right/justified paragraphs whose tab is leading, mid-line or trailing", () -> {
			Doc d = Doc.create(15);
			JcEnumeration[] alignments = { JcEnumeration.CENTER, JcEnumeration.RIGHT, JcEnumeration.BOTH };
			for (JcEnumeration jc : alignments) {
				String name = jc.value();
				d.para("no tab, " + name).jc(jc).after(120).add();
				d.para().noLabel().jc(jc).text("trailing tab, " + name).tab().after(120).add();
				d.para().noLabel().jc(jc).tab().text("leading tab, " + name).after(120).add();
				d.para().noLabel().jc(jc).text("mid ").tab().text("tab, " + name).after(120).add();
				d.para().noLabel().jc(jc).text("trailing tab with a stop, " + name)
						.tabStop(6000, org.docx4j.wml.STTabJc.LEFT).tab().after(240).add();
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		}));

		/*
		 * §3 says a border's w:space is the padding on that side (measured on Word's
		 * Title style: 4pt space, 1pt border, the next paragraph 5pt lower).  A real
		 * document had seemed to contradict that inside a table cell; this probe's
		 * golden says the vertical rule holds there too, and adds one: Word draws the
		 * left and right borders outside the text area, so neither they nor their
		 * w:space narrow the text.  Same paragraph in and out of a cell, at three
		 * w:space values.
		 */
		PROBES.add(new Probe("pbdr-space",
				"a 0.5pt paragraph border with w:space 0, 1 and 4pt, inside a table cell and outside", () -> {
			Doc d = Doc.create(15);
			for (int space : new int[] { 0, 1, 4 }) {
				d.para("border space " + space + "pt, in the flow").font(SANS, 16).borders(4, space).add();
				d.para("next paragraph, space " + space).font(SANS, 16).after(240).add();

				d.para("the same in a cell, space " + space).font(SANS, 16).after(120).add();
				Doc.Table t = new Doc.Table(4000, 4000).autoWidth();
				t.rowOf(null, null,
						t.cellOf(d.para().noLabel().font(SANS, 16).text("bordered " + space).borders(4, space).build(),
								 d.para().noLabel().font(SANS, 16).text("second line " + space).build()),
						t.cellOf(d.para().noLabel().font(SANS, 16).text("plain " + space).build(),
								 d.para().noLabel().font(SANS, 16).text("second line " + space).build()));
				d.add(t.build());
				d.para("after the table, space " + space).font(SANS, 16).before(240).after(240).add();
			}
			return d.pkg();
		}));

		/*
		 * §6.1's compat-14 table grid edge disagreed with two real mode-14 documents,
		 * whose first cell text sits at margin + w:tblInd + one left cell margin - the
		 * mode-15 geometry.  The table-indent-compat14/15 probes cover w:tblInd with
		 * Word's default cell margins; this pair adds an explicit w:tblCellMar (Word's
		 * own 108 twips, and a different 72) and a fixed layout, which are the other
		 * things those documents have.
		 */
		PROBES.add(gridEdgeProbe(14));
		PROBES.add(gridEdgeProbe(15));

		/*
		 * C7: our autofit column widths differ from Word's by enough to change where a
		 * cell wraps.  A 2-column autofit table whose cells hold long words gives the
		 * classic algorithm little slack to share, so a small difference in the minima
		 * or the maxima shows up as a different break.
		 */
		PROBES.add(new Probe("table-autofit-wrap",
				"2-column autofit tables of long words: where the column boundary falls decides the wrap", () -> {
			Doc d = Doc.create(15);
			d.para("before. " + prose(1)).after(240).add();

			d.para("long words both sides").before(240).after(120).add();
			d.add(new Doc.Table(4513, 4513).autoWidth()
					.row(SERIF, 24, true,
						"Teaching and learning sequence for the fortnight",
						"Differentiation and assessment opportunities considered")
					.row(SERIF, 24, true,
						"Comprehension strategies demonstrated",
						"Reflection")
					.build());

			d.para("one long word, one short").before(240).after(120).add();
			d.add(new Doc.Table(4513, 4513).autoWidth()
					.row(SERIF, 24, true,
						"Responsibilities",
						"The organisation's internationalisation programme covers " + prose(1))
					.row(SERIF, 24, true, "Owner", "Name")
					.build());

			d.para("three columns, mixed word lengths").before(240).after(120).add();
			d.add(new Doc.Table(3008, 3008, 3009).autoWidth()
					.row(SERIF, 24, true, "Monday", "Wednesday", "Friday")
					.row(SERIF, 24, true,
						"Reading comprehension",
						"Mathematics investigation",
						"Physical education and sport")
					.build());

			d.para("after. " + prose(1, 1)).before(240).add();
			return d.pkg();
		}));

		// ------------------------------------- b2 batch 3: floating tables, unequal columns

		/*
		 * C2: a floating table (w:tblpPr) whose position Word measures from the page or
		 * from the margin box.  One case per page, each with a paragraph after it, so
		 * the golden shows both where Word puts the table and what it does with the text
		 * that follows: 17.1.0 places such a table absolutely only where it opens the
		 * section, because Word wraps the following text around it and XSL-FO cannot.
		 * The existing table-floating probe covers the common w:vertAnchor="text" case.
		 */
		PROBES.add(new Probe("table-floating-anchor",
				"floating tables anchored to the page and to the margin box: tblpX/tblpY, "
				+ "tblpXSpec centre and right, tblpYSpec top/centre/bottom", () -> {
			Doc d = Doc.create(15);

			// 1. opens the flow, anchored to the page at 72pt / 144pt
			Doc.Table a = new Doc.Table(2600, 2600).fixedLayout()
					.floating("page", "page", 1440, null, 2880, null);
			a.row(SERIF, 24, false, "page anchor", "x 72 y 144").row(SERIF, 24, false, prose(1, 1), "b");
			d.add(a.build());
			d.para("text after a page-anchored table at 72/144. " + prose(2)).after(240).add();
			d.pageBreak();

			// 2. centred on the text column, 156.8pt down the page (a Word cover page)
			Doc.Table b = new Doc.Table(2600, 2600).fixedLayout()
					.floating("page", "margin", null, "center", 3136, null);
			b.row(SERIF, 24, false, "page anchor", "centred on the margin")
					.row(SERIF, 24, false, prose(1, 2), "b");
			d.add(b.build());
			d.para("text after a centred page-anchored table. " + prose(2, 1)).after(240).add();
			d.pageBreak();

			// 3. tblpYSpec: the bottom of the margin box, with no w:vertAnchor at all
			Doc.Table c = new Doc.Table(2600, 2600).fixedLayout()
					.floating(null, null, null, null, null, "bottom");
			c.row(SERIF, 24, false, "no anchor", "tblpYSpec bottom")
					.row(SERIF, 24, false, prose(1, 3), "b");
			d.add(c.build());
			d.para("text after a table at the bottom of the margin box. " + prose(2, 2)).after(240).add();
			d.pageBreak();

			// 4. tblpYSpec centre of the page, tblpXSpec right of the page
			Doc.Table e = new Doc.Table(2600, 2600).fixedLayout()
					.floating("page", "page", null, "right", null, "center");
			e.row(SERIF, 24, false, "page anchor", "right, centred")
					.row(SERIF, 24, false, prose(1, 4), "b");
			d.add(e.build());
			d.para("text after a table centred on the page. " + prose(2, 3)).after(240).add();
			d.pageBreak();

			// 5. the margin box as the frame, with offsets
			Doc.Table f = new Doc.Table(2600, 2600).fixedLayout()
					.floating("margin", "margin", 1000, null, 2000, null);
			f.row(SERIF, 24, false, "margin anchor", "x 50 y 100")
					.row(SERIF, 24, false, prose(1, 5), "b");
			d.add(f.build());
			d.para("text after a margin-anchored table at 50/100. " + prose(2, 4)).after(240).add();
			d.pageBreak();

			// 6. a narrow table with a lot of text after it: does Word flow text beside it?
			d.para("before the narrow table. " + prose(1, 6)).after(240).add();
			Doc.Table g = new Doc.Table(1600, 1600).fixedLayout()
					.floating("page", "margin", null, "right", 4320, null);
			g.row(SERIF, 20, false, "narrow", "table").row(SERIF, 20, false, "beside", "text");
			d.add(g.build());
			for (int i = 0; i < 5; i++) {
				d.para(prose(4, i + 7)).after(160).add();
			}
			return d.pkg();
		}));

		// ------------------------------------- CR-032 phase 0: floating tables as Word lays them

		/*
		 * CR-032 (docs/developer/change-requests/CR-032-floating-tables-as-word-lays-them.md).
		 * The corpora's floating tables are mostly full-width text-anchored tables with
		 * empty paragraphs after them, which Word lays BEHIND the table; today docx4j leaves
		 * a table wider than 60% of the column in the flow (the empties then stack below it)
		 * and drops its tblpY.  Eight probes, one Word run, one case a page: the band of a
		 * wide table and the empties behind it, the anchor paragraph's own text, the sides of
		 * a centred float, a negative offset, overlapping pairs, a floating table in a cell, a
		 * table taller than its page, and a line break or section break on the anchor.
		 */

		// A full-width (9026 twips = the A4 text width at 72pt margins) text-anchored table,
		// followed by empty paragraphs and then text.  Three cases: a tall table with few
		// empties (the deficit), a short table with many (the surplus), and a 36pt offset.
		PROBES.add(new Probe("table-floating-wide-empties",
				"full-width text-anchored floating tables (tblpY 0, 6pt, 36pt) followed by 3 or 8 empty "
				+ "paragraphs then text, one case a page; mode 15.  Read whether the empties sit in the "
				+ "table's band (the text after resumes at the table's foot + bottomFromText) or below it, "
				+ "and what the surplus empties cost", () -> {
			Doc d = Doc.create(15);
			int[][] cases = { { 6, 0, 3 }, { 2, 120, 8 }, { 6, 720, 8 } };
			for (int c = 0; c < cases.length; c++) {
				int rows = cases[c][0], y = cases[c][1], empties = cases[c][2];
				d.para("before case " + (c + 1) + ": " + rows + " rows, tblpY " + y + ", " + empties
						+ " empty paragraphs behind. " + prose(1, c)).after(160).add();
				Doc.Table t = new Doc.Table(4513, 4513).fixedLayout()
						.floating("text", "margin", 0, null, y, null);
				for (int r = 0; r < rows; r++) {
					t.row(SERIF, 24, false, "wide row " + (r + 1), prose(1, r));
				}
				d.add(t.build());
				for (int i = 0; i < empties; i++) d.emptyParagraph();
				d.para("after the empties. " + prose(3, c + 3)).after(160).add();
				d.para(prose(3, c + 6)).after(160).add();
				if (c < cases.length - 1) d.pageBreak();
			}
			return d.pkg();
		}));

		// The same wide table with a paragraph of text as its anchor: does the anchor
		// paragraph's text go below the table, does the offset count from the paragraph's
		// top (the lines above it full width), and does a 75% table get text beside it.
		PROBES.add(new Probe("table-floating-wide-anchor-text",
				"a full-width text-anchored floating table whose anchor paragraph holds five sentences "
				+ "(tblpY 0 and 30pt), and a 75%-wide one; one case a page; mode 15.  Read where the anchor "
				+ "paragraph's text goes (above the offset, below the table, beside a 75% table)", () -> {
			Doc d = Doc.create(15);
			int[][] cases = { { 4513, 0 }, { 4513, 600 }, { 3385, 0 } };
			for (int c = 0; c < cases.length; c++) {
				int half = cases[c][0], y = cases[c][1];
				d.para("before case " + (c + 1) + ": width " + (2 * half) + ", tblpY " + y + ". " + prose(1, c)).after(160).add();
				Doc.Table t = new Doc.Table(half, half).fixedLayout()
						.floating("text", "margin", 0, null, y, null);
				t.row(SERIF, 24, false, "anchor text", "case " + (c + 1))
						.row(SERIF, 24, false, prose(1, c), "b")
						.row(SERIF, 24, false, "third", prose(1, c + 1));
				d.add(t.build());
				d.para("anchor paragraph. " + prose(5, c + 2)).after(160).add();
				d.para("the paragraph after. " + prose(3, c + 7)).after(160).add();
				if (c < cases.length - 1) d.pageBreak();
			}
			return d.pkg();
		}));

		// The room beside a float (2 November 2026; docx4j CR-071 phase 3 and the fork's r52): what Word does with a
		// word too wide for the room beside a float - sets it below the float (CR-023's assumption, read from tables)
		// or breaks it beside the float (docx4j's emergency break) - and whether it puts any text in a 24pt gap
		// (real3 14_es-DO_tbl_4253: a page-anchored table leaving 23.75pt, where docx4j set a paragraph's fragments).
		PROBES.add(new Probe("float-gap-words",
				"the room beside a float, one case a page, mode 15: (1) a text-anchored floating table at the left margin "
				+ "leaving a 60pt gap, its anchor paragraph holding a word too wide for the gap; (2) a 24pt gap beside a "
				+ "text-anchored table, short words only; (3) the same gap beside a page-anchored table at page y 3in with "
				+ "text running down from above it; (4) case 1 with a word wider than the column; (5) a square-wrapped "
				+ "picture leaving 60pt, with case 1's word.  Read whether Word sets the long word in the gap (broken, or "
				+ "overflowing it) or below the float, and whether any text goes in a 24pt gap", () -> {
			Doc d = Doc.create(15);
			final String LONG = "INTERNATIONALISATIONS";                                  // ~150pt: > 60pt, < the column
			final String WIDER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".repeat(3) + "ABCDEFGHIJ";  // 88 capitals: > the column
			final String SHORT = "a an as at be by do go he if in is it me my no of on or so to up us we ";
			// the A4 column at 72pt margins is 9026 twips; a table's gap is the column less its width and rightFromText (180)
			int[][] gaps = { { 1, 1200 }, { 2, 480 } };
			for (int[] g : gaps) {
				int c = g[0], gap = g[1], half = (9026 - 180 - gap) / 2;
				d.para("case " + c + ": a " + gap / 20 + "pt gap beside a text-anchored table at the left margin. "
						+ prose(1, c)).after(160).add();
				Doc.Table t = new Doc.Table(half, half).fixedLayout().floating("text", "margin", 0, null, 0, null);
				for (int r = 0; r < 5; r++) t.row(SERIF, 24, false, "row " + (r + 1), prose(1, r + c));
				d.add(t.build());
				d.para("anchor " + (c == 1 ? SHORT + LONG + " " + SHORT : SHORT + SHORT + SHORT) + prose(2, c + 2))
						.after(160).add();
				d.para(prose(3, c + 3)).after(160).add();
				d.pageBreak();
			}
			// 3. 14_es-DO_tbl_4253's shape: page-anchored at the margin, page y 3in, leaving 24pt; text from the top
			d.para("case 3: a 24pt gap beside a page-anchored table at page y 3in. " + prose(2, 3)).after(160).add();
			Doc.Table t3 = new Doc.Table((9026 - 180 - 480) / 2, (9026 - 180 - 480) / 2).fixedLayout()
					.floating("page", "margin", 0, null, 4320, null);
			for (int r = 0; r < 5; r++) t3.row(SERIF, 24, false, "row " + (r + 1), prose(1, r + 3));
			d.add(t3.build());
			for (int i = 0; i < 6; i++) d.para((i == 0 ? "after the table in the flow. " : "") + SHORT + prose(2, i + 4)).after(160).add();
			d.pageBreak();
			// 4. case 1 with a word wider than the column
			d.para("case 4: a 60pt gap and a word wider than the column. " + prose(1, 4)).after(160).add();
			Doc.Table t4 = new Doc.Table((9026 - 180 - 1200) / 2, (9026 - 180 - 1200) / 2).fixedLayout()
					.floating("text", "margin", 0, null, 0, null);
			for (int r = 0; r < 5; r++) t4.row(SERIF, 24, false, "row " + (r + 1), prose(1, r + 4));
			d.add(t4.build());
			d.para("anchor " + SHORT + WIDER + " " + SHORT + prose(2, 6)).after(160).add();
			d.para(prose(3, 7)).after(160).add();
			d.pageBreak();
			// 5. a square-wrapped picture at the left margin leaving 60pt: 451.3 - 9 (distR) - 60 = 382.3pt
			d.para("case 5: a 60pt gap beside a square-wrapped picture; case 1's word. " + prose(1, 5)).after(160).add();
			R pic = d.positionedImage(300, 120, 4855210L, 1905000L, "square", "bothSides", 0L, 0L, 0L, 114300L,
					"margin", "left", 0L, "paragraph", null, 0L, 5);
			d.para().run(pic).text("anchor " + SHORT + LONG + " " + SHORT + prose(2, 8)).after(160).add();
			d.para(prose(3, 9)).after(160).add();
			return d.pkg();
		}));

		// A table beside a float (2 November 2026; docx4j's step 2 after the fork's r55, register 0e8f94f): floating every wide
		// text-anchored table lost lines in the documents whose next block is a table (9832, 1616, 6705, 4083), which the
		// renderer narrows into the room beside the float. Does Word set a table that fits the room beside the float, and one
		// that does not below it? The fork's rule (CR-024 section 11.20, obstacles only) reads the table's FO width, so a
		// fixed width with percentage columns, and a percentage width, are cases of their own.
		PROBES.add(new Probe("float-gap-tables",
				"a table after a text-anchored floating table at the left margin leaving 144pt, one case a page, mode 15: "
				+ "(1) a 100pt table (fits the room); (2) a 200pt table (does not); (3) w:tblW 200pt fixed with percentage "
				+ "cells; (4) w:tblW 44% with percentage cells; (5) a 200pt text-anchored floating table (real2 9832's "
				+ "shape); (6) a 200pt table beside a page-anchored table at the top margin leaving 144pt (an obstacle).  "
				+ "Read where Word puts each table: beside the float (x at the float's right plus 9pt) or below it, and "
				+ "where the paragraph after it goes", () -> {
			Doc d = Doc.create(15);
			final int ROOM = 2880, HALF = (9026 - 180 - ROOM) / 2;  // the float is 5966 twips; 144pt left beside it
			for (int c = 1; c <= 6; c++) {
				boolean page = c == 6;
				d.para("case " + c + ": a table after a " + (page ? "page" : "text") + "-anchored floating table leaving 144pt. "
						+ prose(1, c)).after(160).add();
				Doc.Table f = new Doc.Table(HALF, HALF).fixedLayout();
				f = page ? f.floating("margin", "margin", 0, null, 0, null) : f.floating("text", "margin", 0, null, 0, null);
				for (int r = 0; r < 5; r++) f.row(SERIF, 24, false, "float " + c + " row " + (r + 1), prose(1, r + c));
				d.add(f.build());
				d.para("anchor " + c + ".").after(160).add();
				Doc.Table t;
				switch (c) {
				case 1:  t = new Doc.Table(1000, 1000).fixedLayout().row(SERIF, 24, false, "T1 fits", "100pt"); break;
				case 3:  t = new Doc.Table(2000, 2000).tableWidth(4000, "dxa")
							.rowPct(SERIF, 24, new int[] { 2500, 2500 }, "T3 fixed 200pt", "pct cells"); break;
				case 4:  t = new Doc.Table(1986, 1985).tableWidth(2200, "pct")
							.rowPct(SERIF, 24, new int[] { 2500, 2500 }, "T4 table 44%", "pct cells"); break;
				case 5:  t = new Doc.Table(2000, 2000).fixedLayout().floating("text", "margin", 0, null, 0, null)
							.row(SERIF, 24, false, "T5 floating", "200pt"); break;
				default: t = new Doc.Table(2000, 2000).fixedLayout().row(SERIF, 24, false, "T" + c + " 200pt", "too wide"); break;
				}
				t.row(SERIF, 24, false, "T" + c + " row 2", "x");
				d.add(t.build());
				d.para("after the table " + c + ". " + prose(2, c + 3)).after(160).add();
				d.para(prose(3, c + 5)).after(160).add();
				if (c < 6) d.pageBreak();
			}
			return d.pkg();
		}));

		// A 40% table with an offset of 1in: centred (room both sides), at the left edge, and
		// at tblpX 1000 (unequal room).  Which side(s) Word uses, and the lines above the
		// offset full width.
		PROBES.add(new Probe("table-floating-offset-sides",
				"40%-wide text-anchored floating tables with tblpY 1in: centred on the margin box, at its "
				+ "left edge, at tblpX 1000, and centred again with 24pt of space-before on the anchor paragraph; "
				+ "a seven-sentence anchor paragraph and two more; one case a page; mode 15.  Read which side or "
				+ "sides the text runs down, that the lines above the offset are full width, and whether the "
				+ "offset counts from the paragraph's space-before or from its first line", () -> {
			Doc d = Doc.create(15);
			// case 4 = case 1 with 24pt of space-before on the anchor paragraph: is tblpY
			// measured from the paragraph's top including its space, or from its first line?
			String[] xSpec = { "center", null, null, "center" };
			Integer[] xTw = { null, 0, 1000, null };
			for (int c = 0; c < 4; c++) {
				d.para("before case " + (c + 1) + ". " + prose(1, c)).after(160).add();
				Doc.Table t = new Doc.Table(1805, 1805).fixedLayout()
						.floating("text", "margin", xTw[c], xSpec[c], 1440, null);
				t.row(SERIF, 24, false, "sides", "case " + (c + 1)).row(SERIF, 24, false, prose(1, c), "y");
				d.add(t.build());
				Doc.Para anchor = d.para("anchor paragraph. " + prose(7, c + 1)).after(160);
				if (c == 3) anchor.before(480);
				anchor.add();
				d.para(prose(4, c + 8)).after(160).add();
				d.para(prose(4, c + 12)).after(160).add();
				if (c < 3) d.pageBreak();
			}
			return d.pkg();
		}));

		// The fork's two probes for b317's renderer defects (Enterprise CR-001 section 6.6 item 8, 47f2aff; Jason, 3 November
		// 2026: "please make the probes"). A(b): an fo:float is one area and never splits, so a float taller than the page
		// loses the rows past the foot (6705). Does Word break a floating table taller than the page across pages, and does
		// the text after its anchor run beside it on the first page, on the second, or only below it? 6705's golden has 45pt
		// beside and nothing set there; cases 1, 2 and 4 leave 200pt, case 3 6705's 45pt with its 12.45pt offset.
		PROBES.add(new Probe("float-tall-beside",
				"text-anchored floating tables taller than the page (60 rows of exactly 16pt, 960pt), each case from a new "
				+ "page, mode 15: (1) at the left margin, tblpY 0, leaving 200pt beside; (2) tblpY 12.45pt (6705's offset), "
				+ "200pt; (3) tblpY 12.45pt leaving 45pt (6705's room); (4) case 1 at the right margin.  Read on which pages "
				+ "the rows fall (row labels), whether the table breaks across pages and where its rows resume, and whether "
				+ "the paragraphs after the anchor run beside the table on the first page, on the second, or only below it", () -> {
			Doc d = Doc.create(15);
			int[][] cases = { { 1, 4000, 0 }, { 2, 4000, 249 }, { 3, 900, 249 }, { 4, 4000, 0 } };
			for (int[] k : cases) {
				int c = k[0], room = k[1], y = k[2], half = (9026 - 180 - room) / 2;
				d.para("case " + c + ": a floating table taller than the page leaving " + room / 20 + "pt beside, tblpY "
						+ y + " twips. " + prose(1, c)).after(160).add();
				Doc.Table t = new Doc.Table(half, half).fixedLayout()
						.floating("text", "margin", c == 4 ? null : 0, c == 4 ? "right" : null, y, null);
				for (int r = 1; r <= 60; r++) {
					t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell("case " + c + " row " + r, SERIF, 20, 1, half),
							t.cell("r" + r, SERIF, 20, 1, half));
				}
				d.add(t.build());
				d.para("anchor " + c + ". " + prose(2, c)).after(160).add();
				for (int i = 1; i <= 24; i++) d.para("beside " + c + "." + i + " " + prose(2, c + i)).after(160).add();
				if (c < 4) d.pageBreak();
			}
			return d.pkg();
		}));

		// B: a table whose first row lies wholly above an offset float's top and whose second row crosses it (4083 page 2:
		// the date table after B.6's anchor; Word sets it below the options float, offset 47pt, and the fork sets it beside
		// the float or over it). Exact heights, so that the rows' places are known: the anchor paragraph (and case 2's
		// heading) one 14pt line with nothing before or after, the table's rows exactly 20pt. Case 4 is the control, its
		// first row crossing the float's top.
		PROBES.add(new Probe("float-top-crossing-table",
				"a table straight after the anchor of a text-anchored floating table at the right margin (150pt wide), its "
				+ "first row wholly above the float's top and its second crossing it, one case a page, mode 15: (1) a "
				+ "full-width table, tblpY 40pt (rows at 14-34pt and 34-54pt below the anchor's top); (2) a keep-with-next "
				+ "heading between the anchor and the table, tblpY 54pt (rows at 28-48pt and 48-68pt; 4083's shape); (3) "
				+ "case 1 with a 358.5pt table, as 4083's; (4) the control, tblpY 24pt, the first row crossing the top.  "
				+ "Read where Word sets each table (its first row above the float and the rest below, wholly below the "
				+ "float, or beside it) and where the paragraphs after it go", () -> {
			Doc d = Doc.create(15);
			int[][] cases = { { 1, 800, 0, 3008 }, { 2, 1080, 1, 3008 }, { 3, 800, 0, 2390 }, { 4, 480, 0, 3008 } };
			for (int[] k : cases) {
				int c = k[0], y = k[1], col = k[3];
				boolean heading = k[2] == 1;
				d.para("case " + c + ": a table whose " + (c == 4 ? "first" : "second") + " row crosses the top of a "
						+ "floating table, tblpY " + y / 20 + "pt" + (heading ? ", a keep-with-next heading before it" : "")
						+ ". " + prose(1, c)).after(160).add();
				Doc.Table f = new Doc.Table(1500, 1500).fixedLayout().floating("text", "margin", null, "right", y, null);
				for (int r = 1; r <= 4; r++) {
					f.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, f.cell("float " + c + "." + r, SERIF, 20, 1, 1500),
							f.cell("f" + r, SERIF, 20, 1, 1500));
				}
				d.add(f.build());
				d.para("anchor " + c + ".").line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				if (heading) d.para("heading " + c + ", kept with the table").keepNext().line(280, STLineSpacingRule.EXACT)
						.before(0).after(0).add();
				Doc.Table t = new Doc.Table(col, col, col).fixedLayout();
				for (int r = 1; r <= 6; r++) {
					t.rowOf(400, org.docx4j.wml.STHeightRule.EXACT, t.cell("T" + c + " row " + r, SERIF, 20, 1, col),
							t.cell("b" + r, SERIF, 20, 1, col), t.cell("c" + r, SERIF, 20, 1, col));
				}
				d.add(t.build());
				d.para("after the table " + c + ". " + prose(2, c + 3)).after(160).add();
				for (int i = 1; i <= 3; i++) d.para(prose(3, c + 5 + i)).after(160).add();
				if (c < 4) d.pageBreak();
			}
			return d.pkg();
		}));

		// A1's probe (the fork's question of 3 November 2026; Jason: "build that foot-crossing probe"): a float with no
		// offset that would fit an empty page but crosses the page's foot below its anchor. CR-023 moves an offset float
		// and its anchor to the next page (13419); a float taller than the page is split (table-floating-tall,
		// float-tall-beside); a picture with an offset is pulled up to end at the paper's edge (10747, register
		// anchor-at-page-foot). Does Word split a no-offset table here, move it with its anchor, or pull it up? A picture
		// cannot split. Each case fills its page with 36 exact 14pt lines, so the anchor's top is 504pt down the body
		// (y 576 on the page) and a 240pt float would end 46pt past the body's foot (y 770).
		PROBES.add(new Probe("float-foot-crossing",
				"floats with no offset that fit an empty page but cross the page's foot below their anchor (504pt down "
				+ "the body; each float 240pt, ending 46pt past the foot), one case a page, mode 15: (1) a text-anchored "
				+ "floating table at the left margin, tblpY 0, 15 rows of exactly 16pt, leaving 200pt beside; (2) case 1 "
				+ "at tblpY 1pt (CR-023's offset control); (3) case 1 full width; (4) a square-wrapped picture at the left "
				+ "margin, positionV paragraph offset 0, 242 x 240pt; (5) the same top and bottom; (6) case 4 at offset "
				+ "1pt.  Read where each float goes (split across the foot, moved to the next page with its anchor, or "
				+ "pulled up to end at the body's foot or the paper's edge), where its anchor's line and the text after "
				+ "it go, and for the table which rows fall on which page", () -> {
			Doc d = Doc.create(15);
			final int ROOM = 4000, HALF = (9026 - 180 - ROOM) / 2;
			String[] what = { null, "a no-offset floating table leaving 200pt beside", "the same at tblpY 1pt",
					"a no-offset full-width floating table", "a no-offset square-wrapped picture",
					"a no-offset top-and-bottom picture", "the square picture at offset 1pt" };
			for (int c = 1; c <= 6; c++) {
				d.para("case " + c + ": " + what[c] + " crossing the page's foot").line(280, STLineSpacingRule.EXACT)
						.before(0).after(0).add();
				for (int i = 1; i <= 35; i++) {
					d.para("filler " + c + "." + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				if (c <= 3) {
					int col = c == 3 ? 4513 : HALF;
					Doc.Table t = new Doc.Table(col, col).fixedLayout()
							.floating("text", "margin", 0, null, c == 2 ? 20 : 0, null);
					for (int r = 1; r <= 15; r++) {
						t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell("case " + c + " row " + r, SERIF, 20, 1, col),
								t.cell("r" + r, SERIF, 20, 1, col));
					}
					d.add(t.build());
					d.para("anchor " + c + ". " + prose(2, c)).after(160).add();
				} else {
					R pic = d.positionedImage(242, 240, 3073400L, 3048000L, c == 5 ? "topAndBottom" : "square", "bothSides",
							0L, 0L, 0L, 114300L, "margin", "left", 0L, "paragraph", null, c == 6 ? 12700L : 0L, 20 + c);
					d.para().run(pic).text("anchor " + c + ". " + prose(2, c)).after(160).add();
				}
				for (int i = 1; i <= 10; i++) d.para("after " + c + "." + i + " " + prose(2, c + i)).after(160).add();
				if (c < 6) d.pageBreak();
			}
			return d.pkg();
		}));

		// fop/CR-034's unmeasured case (the fork's request of 3 November 2026, from Jason): a floating table that splits
		// twice. float-foot-crossing and float-tall-beside split once, the anchor and what follows starting on the next
		// page beside the continuation; with a third page, does the anchor go to the second page or the last, is text set
		// beside the middle page, is the offset kept on page 1 only, and is a w:tblHeader row repeated at each split (CR-034
		// section 2 assumes the in-flow mechanism)? Each case puts the table's top 168pt down the body (12 exact 14pt lines);
		// on A4's 697.9pt body, 100 rows of exactly 16pt fall 33 on page 1, 43 on page 2 and 24 on page 3. The anchor's
		// words are numbered, so that each of its lines can be read wherever it lands, and enough text follows to run past
		// the table's end before the case's page break.
		PROBES.add(new Probe("float-three-pages",
				"text-anchored floating tables at the left margin that split twice (rows of exactly 16pt, leaving 200pt "
				+ "beside, the table's top 168pt down the body), each case from a new page, mode 15: (1) 100 rows (1600pt), "
				+ "tblpY 0; (2) tblpY 12pt; (3) row 1 a repeating header row (w:tblHeader); (4) 150 rows (2400pt), to a "
				+ "fourth page.  Read the first and last row on each page, whether the header row repeats, whether anything "
				+ "is set beside the table on page 1 and on the middle pages, on which page and at what x and y the anchor "
				+ "(words numbered) begins, and where the text after it goes full width", () -> {
			Doc d = Doc.create(15);
			final int ROOM = 4000, HALF = (9026 - 180 - ROOM) / 2;
			String[] what = { null, "100 rows, tblpY 0", "100 rows, tblpY 12pt", "100 rows, row 1 a repeating header row",
					"150 rows, tblpY 0" };
			for (int c = 1; c <= 4; c++) {
				d.para("case " + c + ": a floating table that splits twice, " + what[c]).line(280, STLineSpacingRule.EXACT)
						.before(0).after(0).add();
				for (int i = 1; i <= 11; i++) {
					d.para("filler " + c + "." + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				Doc.Table t = new Doc.Table(HALF, HALF).fixedLayout().floating("text", "margin", 0, null, c == 2 ? 240 : 0, null);
				for (int r = 1, rows = c == 4 ? 150 : 100; r <= rows; r++) {
					String label = c == 3 && r == 1 ? "case 3 header" : "case " + c + " row " + r;
					t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell(label, SERIF, 20, 1, HALF),
							t.cell(c == 3 && r == 1 ? "head" : "r" + r, SERIF, 20, 1, HALF));
				}
				Tbl tbl = t.build();
				if (c == 3) {
					org.docx4j.wml.Tr head = (org.docx4j.wml.Tr) tbl.getContent().get(0);
					head.getTrPr().getCnfStyleOrDivIdOrGridBefore().add(Doc.F.createCTTrPrBaseTblHeader(new BooleanDefaultTrue()));
				}
				d.add(tbl);
				StringBuilder words = new StringBuilder("anchor " + c + ":");
				for (int w = 1; w <= 40; w++) words.append(String.format(" %d.%02d", c, w));
				d.para(words.toString()).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				for (int i = 1; i <= 30; i++) {
					d.para("after " + c + "." + i + " " + prose(2, c + i)).line(280, STLineSpacingRule.EXACT).before(0).after(0)
							.add();
				}
				if (c < 4) d.pageBreak();
			}
			return d.pkg();
		}));

		/*
		 * keepnext-table-first-row (4083 at b328, 4 November 2026: Word moved its keepNext question heading "C.3" and
		 * the whole first row of the table after it, three lines with no w:cantSplit and no w:tblHeader, to the next
		 * page; docx4j kept the heading with the row's first line and split the row at the page's foot).  Each case
		 * starts a page with 47 exact 14pt lines (658pt), so that the heading's line (14pt) ends at 672pt of A4's 697.9pt
		 * body: one more 14pt line fits under it, two do not.  K1: the heading keepNext, the first row three exact 14pt
		 * lines; K2: the same without keepNext; K3: K1 with the first row w:cantSplit; K4: K1 with a one-line first row
		 * and the three lines in the second; K5: the heading keepNext before a three-line paragraph (no table).
		 * Read off: on which page the heading is and where the first row (or the paragraph) starts and breaks.
		 */
		PROBES.add(new Probe("keepnext-table-first-row",
				"a heading at a page's foot with room for one line under it, before a table or a paragraph, each case "
				+ "from a new page, mode 15: (1) keepNext, a three-line first row; (2) no keepNext; (3) keepNext, the row "
				+ "w:cantSplit; (4) keepNext, a one-line first row and a three-line second; (5) keepNext before a three-line "
				+ "paragraph.  Read the heading's page and where the first row's lines (or the paragraph's) fall", () -> {
			Doc d = Doc.create(15);
			for (int c = 1; c <= 5; c++) {
				for (int i = 1; i <= 47; i++) {
					d.para("K" + c + " filler " + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				Doc.Para heading = d.para("K" + c + " heading").line(280, STLineSpacingRule.EXACT).before(0).after(0);
				if (c != 2) heading.keepNext();
				heading.add();
				if (c == 5) {
					d.para("K5 paragraph line a, set long enough that it runs over three lines of the column at this size "
							+ "line b, and on into a third line so that the paragraph is three lines tall in all, line c")
							.line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				} else {
					Doc.Table t = new Doc.Table(4500, 4500).fixedLayout();
					String[][] rows = c == 4 ? new String[][] { { "K4 row 1 line a" }, { "K4 row 2 line a", "K4 row 2 line b", "K4 row 2 line c" } }
							: new String[][] { { "K" + c + " row 1 line a", "K" + c + " row 1 line b", "K" + c + " row 1 line c" }, { "K" + c + " row 2 line a" } };
					for (String[] lines : rows) {
						P[] ps = new P[lines.length];
						for (int k = 0; k < lines.length; k++) {
							ps[k] = d.para(lines[k]).noLabel().line(280, STLineSpacingRule.EXACT).before(0).after(0).build();
						}
						t.rowOf(null, null, t.cellOf(4500, null, ps), t.cell(lines[0].replace("line a", "beside"), SERIF, 24, 1, 4500));
					}
					Tbl tbl = t.build();
					if (c == 3) {
						org.docx4j.wml.Tr first = (org.docx4j.wml.Tr) tbl.getContent().get(0);
						if (first.getTrPr() == null) first.setTrPr(Doc.F.createTrPr());
						first.getTrPr().getCnfStyleOrDivIdOrGridBefore().add(Doc.F.createCTTrPrBaseCantSplit(new BooleanDefaultTrue()));
					}
					d.add(tbl);
				}
				d.para("K" + c + " after").line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				if (c < 5) d.pageBreak();
			}
			return d.pkg();
		}));

		// 13419's gap (CR-032 §4.3): a full-width table in the flow with a 120pt offset, its
		// anchor an empty paragraph, and text after the empties that does not fit the rest
		// of the gap whole.  Does Word fill the gap with that paragraph's lines (the rule
		// from -wide-anchor-text case 2 and 3229), with whole paragraphs only, or not at
		// all when a second float sits in the gap?
		PROBES.add(new Probe("table-floating-gap-text",
				"a full-width text-anchored floating table with tblpY 120pt and an empty anchor paragraph: "
				+ "case 1 three more empties then a seven-sentence paragraph; case 2 the same with a one-sentence "
				+ "paragraph before the long one; case 3 case 1 with a 40% floating table (tblpY 3pt, right) "
				+ "anchored to the first empty; case 4 the long paragraph directly after the anchor; one case a "
				+ "page; mode 15.  Read which lines Word lays in the gap above the wide table: the long "
				+ "paragraph's first lines, whole paragraphs only, or none beside the second float", () -> {
			Doc d = Doc.create(15);
			for (int c = 0; c < 4; c++) {
				d.para("before case " + (c + 1) + ". " + prose(1, c)).after(160).add();
				Doc.Table t = new Doc.Table(4513, 4513).fixedLayout()
						.floating("text", "margin", 0, null, 2400, null);
				t.row(SERIF, 24, false, "wide row 1", "case " + (c + 1))
						.row(SERIF, 24, false, prose(1, c), "b")
						.row(SERIF, 24, false, "third", prose(1, c + 1));
				d.add(t.build());
				d.emptyParagraph();   // the anchor
				if (c == 2) {
					Doc.Table f = new Doc.Table(1805, 1805).fixedLayout()
							.floating("text", "margin", null, "right", 60, null);
					f.row(SERIF, 24, false, "small", "float").row(SERIF, 24, false, prose(1, c + 5), "y");
					d.add(f.build());
				}
				if (c != 3) {
					d.emptyParagraph();
					d.emptyParagraph();
					d.emptyParagraph();
				}
				if (c == 1) d.para("one short sentence that fits the gap whole.").after(160).add();
				d.para("the long paragraph. " + prose(7, c + 1)).after(160).add();
				d.para(prose(3, c + 8)).after(160).add();
				if (c < 3) d.pageBreak();
			}
			return d.pkg();
		}));

		// ------------------------- CR-032 phase 4 and fop/CR-024 item 11: page-anchored objects

		/*
		 * CR-032 phase 4 (2026-10-15), from a user's letterhead (m1.docx) and corpus 1616 and
		 * 8362.  A page- or margin-anchored table is placed at its tblpY and Word runs the flow
		 * around it, below it where it is full width.  docx4j draws a section-opening one in a
		 * positioned container with the flow starting underneath it, and leaves one after
		 * content in the flow at whatever height the flow has reached.  One case a section, so
		 * that each opener really opens its page.  A4, 72pt margins: the body top is 72pt.
		 */
		PROBES.add(new Probe("table-floating-page-opener",
				"page- and margin-anchored full-width tables opening their section, one case a section; mode 15: "
				+ "1 tblpY 92pt (20pt below the body top) then a 7pt paragraph, an empty one and text; 2 tblpY 36pt "
				+ "(in the top margin) then an in-flow table; 3 margin-anchored tblpY 30pt; 4 a 40% page-anchored "
				+ "table at the right, tblpY 144pt, with text after; 5 a two-row table at tblpY 0 (its foot above the "
				+ "body top); 6 an opener after a page break, not a section break.  Read the table's y and where the "
				+ "flow resumes: above it in the gap, below its foot, or at the body top", () -> {
			Doc d = Doc.create(15);
			// 1. m1's first table: 20pt below the body top, a small paragraph that fits the gap
			Doc.Table a = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 1840, null);
			a.row(SERIF, 24, false, "opener 1", "tblpY 92pt").row(SERIF, 24, false, prose(1, 1), "b")
					.row(SERIF, 24, false, "third row", "c");
			d.add(a.build());
			d.para("small 7pt anchor").font(SERIF, 14).after(0).add();
			d.emptyParagraph();
			d.para("text after opener 1. " + prose(3, 2)).after(160).add();
			d.para(prose(3, 3)).after(160).add();
			d.endSection("nextPage");
			// 2. 1616's shape: the table in the top margin, an in-flow table after it
			Doc.Table b = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 720, null);
			b.row(SERIF, 24, false, "opener 2", "tblpY 36pt").row(SERIF, 24, false, prose(1, 4), "b")
					.row(SERIF, 24, false, "third row", "c");
			d.add(b.build());
			Doc.Table b2 = new Doc.Table(4513, 4513).fixedLayout();
			b2.row(SERIF, 24, false, "in-flow table", "after opener 2").row(SERIF, 24, false, "second row", "d");
			d.add(b2.build());
			d.para("text after the in-flow table. " + prose(3, 5)).after(160).add();
			d.endSection("nextPage");
			// 3. margin-anchored, 30pt below the margin
			Doc.Table c = new Doc.Table(4513, 4513).fixedLayout().floating("margin", "margin", 0, null, 600, null);
			c.row(SERIF, 24, false, "opener 3", "margin, tblpY 30pt").row(SERIF, 24, false, prose(1, 6), "b");
			d.add(c.build());
			d.para("anchor after opener 3. " + prose(4, 7)).after(160).add();
			d.para(prose(3, 8)).after(160).add();
			d.endSection("nextPage");
			// 4. a narrow opener at the right: text beside it, above it?
			Doc.Table e = new Doc.Table(1805, 1805).fixedLayout().floating("page", "margin", null, "right", 2880, null);
			e.row(SERIF, 20, false, "opener 4", "narrow").row(SERIF, 20, false, "tblpY", "144pt");
			d.add(e.build());
			for (int i = 0; i < 4; i++) d.para((i == 0 ? "anchor after opener 4. " : "") + prose(4, 9 + i)).after(160).add();
			d.endSection("nextPage");
			// 5. at the page's top edge, two rows: its foot is above the body top
			Doc.Table g = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 0, null);
			g.row(SERIF, 20, false, "opener 5", "tblpY 0").row(SERIF, 20, false, "second row", "e");
			d.add(g.build());
			d.para("anchor after opener 5. " + prose(3, 13)).after(160).add();
			d.para(prose(3, 14)).after(160).add();
			d.endSection("nextPage");
			// 6. after a page break rather than a section break (corpus 5893)
			d.para("the page before opener 6. " + prose(1, 15)).after(160).add();
			d.pageBreak();
			Doc.Table h = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 1840, null);
			h.row(SERIF, 24, false, "opener 6", "after a page break, tblpY 92pt").row(SERIF, 24, false, prose(1, 16), "b");
			d.add(h.build());
			d.para("anchor after opener 6. " + prose(3, 17)).after(160).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-floating-page-after",
				"page- and margin-anchored tables after content, one case a section; mode 15: 1 m1's pair (a "
				+ "page-anchored opener at 92pt, a 7pt and an empty paragraph, a second page-anchored table at "
				+ "200pt); 2 a full-width table at tblpY 300pt after two short paragraphs, its anchor a long "
				+ "paragraph; 3 a full-width table at tblpY 150pt after seven paragraphs (the flow past it); 4 case 3 "
				+ "with a 40% table at the right; 5 margin-anchored at 200pt after two short paragraphs.  Read the "
				+ "table's y, whether the anchor's lines fill the gap above it, and in 3 and 4 what Word does with "
				+ "the paragraphs before the table that its position covers", () -> {
			Doc d = Doc.create(15);
			// 1. m1's pair
			Doc.Table a = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 1840, null);
			a.row(SERIF, 24, false, "pair, first", "tblpY 92pt").row(SERIF, 24, false, prose(1, 1), "b")
					.row(SERIF, 24, false, "third row", "c");
			d.add(a.build());
			d.para("small 7pt anchor").font(SERIF, 14).after(0).add();
			d.emptyParagraph();
			Doc.Table b = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 4000, null);
			b.row(SERIF, 24, false, "pair, second", "tblpY 200pt").row(SERIF, 24, false, prose(1, 2), "b")
					.row(SERIF, 24, false, "third row", "c");
			d.add(b.build());
			d.para("anchor after the second table. " + prose(3, 3)).after(160).add();
			d.para(prose(3, 4)).after(160).add();
			d.endSection("nextPage");
			// 2. the anchor below the flow
			d.para("short one. " + prose(1, 5)).after(160).add();
			d.para("short two. " + prose(1, 6)).after(160).add();
			Doc.Table c = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 6000, null);
			c.row(SERIF, 24, false, "below the flow", "tblpY 300pt").row(SERIF, 24, false, prose(1, 7), "b");
			d.add(c.build());
			d.para("the long anchor paragraph. " + prose(8, 8)).after(160).add();
			d.para(prose(3, 9)).after(160).add();
			d.endSection("nextPage");
			// 3. the flow past the anchor, full width
			for (int i = 0; i < 7; i++) d.para((i == 0 ? "case 3, before the table. " : "") + prose(3, 10 + i)).after(160).add();
			Doc.Table e = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 3000, null);
			e.row(SERIF, 24, false, "flow past it", "tblpY 150pt").row(SERIF, 24, false, prose(1, 11), "b");
			d.add(e.build());
			d.para("anchor after the passed table. " + prose(3, 12)).after(160).add();
			d.endSection("nextPage");
			// 4. the same, narrow, at the right
			for (int i = 0; i < 7; i++) d.para((i == 0 ? "case 4, before the table. " : "") + prose(3, 10 + i)).after(160).add();
			Doc.Table g = new Doc.Table(1805, 1805).fixedLayout().floating("page", "margin", null, "right", 3000, null);
			g.row(SERIF, 20, false, "narrow, past", "tblpY 150pt").row(SERIF, 20, false, "b", "c");
			d.add(g.build());
			d.para("anchor after the passed narrow table. " + prose(3, 13)).after(160).add();
			d.endSection("nextPage");
			// 5. margin-anchored after content
			d.para("short one. " + prose(1, 14)).after(160).add();
			d.para("short two. " + prose(1, 15)).after(160).add();
			Doc.Table h = new Doc.Table(4513, 4513).fixedLayout().floating("margin", "margin", 0, null, 4000, null);
			h.row(SERIF, 24, false, "margin, after content", "tblpY 200pt").row(SERIF, 24, false, prose(1, 16), "b");
			d.add(h.build());
			d.para("anchor after the margin table. " + prose(6, 17)).after(160).add();
			return d.pkg();
		}));

		/*
		 * fop/CR-024 item 11 (the fork's "obstacles in the line", decision 3): a picture anchored
		 * to the page or the margin with square wrap, and the lines it covers.  What the fork needs
		 * from each case: the picture's rectangle, Word's line origins and widths beside and under
		 * it, and the wrap distances it was given.  One case a page; A4, 72pt margins (the column
		 * is 72 to 523.3); a numbered 150 x 100pt picture unless stated.
		 */
		PROBES.add(new Probe("picture-page-square",
				"page- and margin-anchored pictures with square wrap over paragraph text, one case a page; mode 15: "
				+ "1 page x 373.3 y 200 (flush with the right margin), both sides; 2 margin centred y 120; 3 margin "
				+ "x 100 y 120, largest; 4 the same, left only; 5 right only; 6 case 1 with distT 12 distB 18 distL 24 "
				+ "distR 6; 7 a full-width 451.3 x 80pt picture at page y 250; 8 case 1 top and bottom; 9 case 1 at "
				+ "page y 150 anchored in the seventh paragraph (the flow past it).  Read the picture's rectangle and "
				+ "the lines beside and below it", () -> {
			Doc d = Doc.create(15);
			final long W = 1905000L, H = 1270000L, D9 = 114300L;   // 150 x 100pt; 9pt
			Object[][] cases = {
					{ "1 page x 373.3 y 200, both sides", "square", "bothSides", 0L, 0L, D9, D9, "page", null, 4740910L, "page", 2540000L },
					{ "2 margin centred, margin y 120, both sides", "square", "bothSides", 0L, 0L, D9, D9, "margin", "center", 0L, "margin", 1524000L },
					{ "3 margin x 100 y 120, largest", "square", "largest", 0L, 0L, D9, D9, "margin", null, 1270000L, "margin", 1524000L },
					{ "4 margin x 100 y 120, left only", "square", "left", 0L, 0L, D9, D9, "margin", null, 1270000L, "margin", 1524000L },
					{ "5 margin x 100 y 120, right only", "square", "right", 0L, 0L, D9, D9, "margin", null, 1270000L, "margin", 1524000L },
					{ "6 case 1 with distT 12 distB 18 distL 24 distR 6", "square", "bothSides", 152400L, 228600L, 304800L, 76200L, "page", null, 4740910L, "page", 2540000L },
					{ "8 case 1, top and bottom", "topAndBottom", null, 0L, 0L, 0L, 0L, "page", null, 4740910L, "page", 2540000L } };
			for (Object[] c : cases) {
				int number = Integer.parseInt(((String) c[0]).split(" ")[0]);
				d.para("case " + c[0] + ". " + prose(1, number)).after(160).add();
				R pic = d.positionedImage(300, 200, W, H, (String) c[1], (String) c[2], (Long) c[3], (Long) c[4],
						(Long) c[5], (Long) c[6], (String) c[7], (String) c[8], (Long) c[9], (String) c[10], null,
						(Long) c[11], number);
				d.para().run(pic).text("the anchor paragraph. " + prose(3, number + 1)).after(160).add();
				for (int i = 0; i < 4; i++) d.para(prose(4, number + 2 + i)).after(160).add();
				d.pageBreak();
				if (number == 6) {
					// 7. a full-width picture: no room beside it
					d.para("case 7 a full-width 451.3 x 80pt picture at page y 250, both sides. " + prose(1, 20)).after(160).add();
					R wide = d.positionedImage(900, 160, 5731510L, 1016000L, "square", "bothSides", 0L, 0L, D9, D9,
							"margin", null, 0L, "page", null, 3175000L, 7);
					d.para().run(wide).text("the anchor paragraph. " + prose(3, 21)).after(160).add();
					for (int i = 0; i < 4; i++) d.para(prose(4, 22 + i)).after(160).add();
					d.pageBreak();
				}
			}
			// 9. the picture above where its anchor paragraph lands
			d.para("case 9 page x 373.3 y 150, anchored in the seventh paragraph. " + prose(2, 30)).after(160).add();
			for (int i = 0; i < 5; i++) d.para(prose(3, 31 + i)).after(160).add();
			R late = d.positionedImage(300, 200, W, H, "square", "bothSides", 0L, 0L, D9, D9,
					"page", null, 4740910L, "page", null, 1905000L, 9);
			d.para().run(late).text("the anchor paragraph, seventh on the page. " + prose(3, 36)).after(160).add();
			d.para(prose(3, 37)).after(160).add();
			return d.pkg();
		}));

		/*
		 * CR-032 phase 5's frames: where Word lays the body round page-anchored w:framePr frames.
		 * On corpus 6603 (a letterhead, frames 85pt to 276pt, anchored at the page's top) Word
		 * starts the body below the lowest frame; on 5218 (frames anchored at the page's top too,
		 * form rows at 553pt to 698pt) Word lays the body above the low ones.  A frame's band from
		 * its anchor to its foot ("below") fits the first, its own band (top-and-bottom) the second.
		 * Each case a page, its frame paragraphs first unless stated, the body prose after them.
		 */
		PROBES.add(new Probe("frame-page-bands",
				"page-anchored w:framePr frames and the body round them, one case a page (w:pageBreakBefore on "
				+ "its title line); mode 15, A4, 1in margins (body 72pt to 769.9pt).  Frames x 72pt w 200pt h 60pt "
				+ "exact w:wrap notBeside, their paragraphs straight after the title line, unless stated: 1 y 200; "
				+ "2 y 500; 3 y 110 (some 17pt below the title line); 4 two, y 150 and y 260 (a 70pt gap); 5 two "
				+ "overlapping, y 150 x 72 and y 190 x 300 (w 150); 6 y 200 hRule auto, three lines; 7 y 150 "
				+ "after the sixth body paragraph; 8 y 600 after the third; 9 w:wrap around; 10 w:wrap none; "
				+ "11 around on the right (x 427 w 129 y 148, h 91 no hRule); 12 vAnchor margin y 100 (172pt).  "
				+ "Read the body's lines above, beside, between and below the frames", () -> {
			Doc d = Doc.create(15);
			final int PT = 20;
			// {case, wrap, x, y, w, h, hRule, body paragraphs before it, vAnchor}
			Object[][] frames = {
					{ 1, "notBeside", 72, 200, 200, 60, "exact", 0, "page" },
					{ 2, "notBeside", 72, 500, 200, 60, "exact", 0, "page" },
					{ 3, "notBeside", 72, 110, 200, 60, "exact", 0, "page" },
					{ 4, "notBeside", 72, 150, 200, 40, "exact", 0, "page" },
					{ 4, "notBeside", 72, 260, 200, 40, "exact", 0, "page" },
					{ 5, "notBeside", 72, 150, 150, 60, "exact", 0, "page" },
					{ 5, "notBeside", 300, 190, 150, 60, "exact", 0, "page" },
					{ 6, "notBeside", 72, 200, 200, null, "auto", 0, "page" },
					{ 7, "notBeside", 72, 150, 200, 60, "exact", 6, "page" },
					{ 8, "notBeside", 72, 600, 200, 60, "exact", 3, "page" },
					{ 9, "around", 72, 200, 200, 60, "exact", 0, "page" },
					{ 10, "none", 72, 200, 200, 60, "exact", 0, "page" },
					{ 11, "around", 427, 148, 129, 91, null, 0, "page" },
					{ 12, "notBeside", 72, 100, 200, 60, "exact", 0, "margin" } };
			for (int c = 1; c <= 12; c++) {
				Doc.Para title = d.para("case " + c + ". " + prose(1, c)).after(160);
				if (c > 1) title.pageBreakBefore();
				title.add();
				for (int i = 0; i < 9; i++) {   // nine body paragraphs: the case fills most of its page
					for (Object[] fr : frames) {
						if ((Integer) fr[0] != c || (Integer) fr[7] != i) continue;
						Integer h = fr[5] == null ? null : (Integer) fr[5] * PT;
						String lines = c == 6 ? "frame " + c + " line one\nline two\nline three"
								: "frame " + c + " at y " + fr[3] + ", " + fr[1];
						for (String line : lines.split("\n")) {
							d.para(line).font(SERIF, 18)
									.frame((String) fr[1], "page", (String) fr[8], (Integer) fr[2] * PT,
											(Integer) fr[3] * PT, (Integer) fr[4] * PT, h, (String) fr[6])
									.add();
						}
					}
					d.para("p" + (i + 1) + " of case " + c + ". " + prose(3, c * 13 + i)).after(160).add();
				}
			}
			return d.pkg();
		}));

		/*
		 * CR-032 phase 5: what of a paragraph Word tests against a page-anchored table's top.  On
		 * m1.docx an empty paragraph after a letterhead's floating table, with a bottom border
		 * w:space 30, sits in the flow some 14pt above the table's top: its line fits there, its
		 * border space and rule do not, and Word lays the whole paragraph below the table (the rule
		 * under the table), where docx4j's line fits above and the rule crosses the table.
		 */
		PROBES.add(new Probe("table-floating-page-border-above",
				"a full-width page-anchored floating table with a paragraph after it in the document whose line "
				+ "fits in the gap above the table's top; mode 15, A4, 1in margins, every line exact 14pt, one case "
				+ "a page: a title and four lines end the flow at 142pt, the table at page y 158 (a 16pt gap) unless "
				+ "stated, then P, then four lines.  P: 1 bottom border sz 12 w:space 30 (m1's); 2 spacing after "
				+ "30pt; 3 plain; 4 bottom border w:space 0; 5 bottom border w:space 2; 6 spacing before 30pt; 7 "
				+ "empty, a bookmark only, bottom border w:space 30 (m1's exactly); 8 two lines, bottom border "
				+ "w:space 30, the table at y 172 (a 30pt gap); 9 bottom border w:space 30, the table at y 202 (a "
				+ "60pt gap); 10 spacing after 30pt, the table at y 202.  Read P's line, its rule and the first line "
				+ "after it against the table", () -> {
			Doc d = Doc.create(15);
			for (int c = 1; c <= 10; c++) {
				int tableY = c == 8 ? 172 : c >= 9 ? 202 : 158;
				Doc.Para title = d.para("case " + c + " title").line(280, STLineSpacingRule.EXACT).before(0).after(0);
				if (c > 1) title.pageBreakBefore();
				title.add();
				for (int i = 1; i <= 4; i++) {
					d.para("f" + i + " of case " + c).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, tableY * 20, null);
				for (int r = 1; r <= 3; r++) t.row(SERIF, 22, false, "table row " + r + " of case " + c, "at y " + tableY);
				d.add(t.build());
				String text = c == 8 ? "P of case " + c + ", two lines: " + prose(2, c) : c == 7 ? null : "P of case " + c;
				Doc.Para p = (text == null ? d.para() : d.para(text)).line(280, STLineSpacingRule.EXACT).before(0).after(0);
				if (c == 1 || c == 7 || c == 8 || c == 9) p.bottomBorder(12, 30);
				if (c == 2 || c == 10) p.after(600);
				if (c == 4) p.bottomBorder(12, 0);
				if (c == 5) p.bottomBorder(12, 2);
				if (c == 6) p.before(600);
				if (c == 7) p.noLabel().bookmark("_Hlk_case7");   // empty, as m1's: its rule and a1 show where it went
				p.add();
				for (int i = 1; i <= 4; i++) {
					d.para("a" + i + " after P of case " + c).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
			}
			return d.pkg();
		}));

		/*
		 * CR-032 phase 5, the second reading of a bordered paragraph above a band (CR-032 §4.5.3):
		 * whether the border's width counts with its w:space, and whether a longer paragraph's last
		 * line moves below the table alone or takes lines before it along (with widow control off,
		 * as in the first probe, which sets none, and on).
		 */
		PROBES.add(new Probe("table-floating-page-border-above-2",
				"a full-width page-anchored floating table with a bordered paragraph after it in the document "
				+ "whose lines fit in the gap above the table's top; mode 15, A4, 1in margins, every line exact "
				+ "14pt, one case a page: a title and four lines end the flow at 142pt, then the table, then P, "
				+ "then four lines.  1 to 3, one line, the table at y 158 (a 16pt gap): 1 bottom border sz 24 "
				+ "(3pt) w:space 0; 2 sz 12 w:space 1; 3 sz 4 w:space 1 (fits either way).  4 to 6, two lines, "
				+ "the table at y 172 (a 30pt gap): 4 sz 12 w:space 30, widow control off; 5 the same, on; 6 no "
				+ "border.  7 and 8, three lines, sz 12 w:space 30, the table at y 186 (a 44pt gap): 7 widow "
				+ "control off; 8 on.  Read P's lines, its rule and the first line after it against the table",
				() -> {
			Doc d = Doc.create(15);
			for (int c = 1; c <= 8; c++) {
				int tableY = c <= 3 ? 158 : c <= 6 ? 172 : 186;
				Doc.Para title = d.para("case " + c + " title").line(280, STLineSpacingRule.EXACT).before(0).after(0);
				if (c > 1) title.pageBreakBefore();
				title.add();
				for (int i = 1; i <= 4; i++) {
					d.para("f" + i + " of case " + c).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, tableY * 20, null);
				for (int r = 1; r <= 3; r++) t.row(SERIF, 22, false, "table row " + r + " of case " + c, "at y " + tableY);
				d.add(t.build());
				// some 88 characters a line: two lines end a quarter in, three half way
				String text = c <= 3 ? "P of case " + c
						: c <= 6 ? "P of case " + c + ", two lines: " + prose(1, 0)
						: "P of case " + c + ", three lines: " + prose(1, 0) + " " + prose(1, 2);
				Doc.Para p = d.para(text).line(280, STLineSpacingRule.EXACT).before(0).after(0);
				if (c == 1) p.bottomBorder(24, 0);
				if (c == 2) p.bottomBorder(12, 1);
				if (c == 3) p.bottomBorder(4, 1);
				if (c == 4 || c == 5 || c >= 7) p.bottomBorder(12, 30);
				if (c == 5 || c == 8) p.widowControl(true);
				p.add();
				for (int i = 1; i <= 4; i++) {
					d.para("a" + i + " after P of case " + c).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
			}
			return d.pkg();
		}));

		/*
		 * A floating picture in a table cell and the row's height: on a user's letterhead Word
		 * grows a one-line row to the foot of the logo in its second cell (behindDoc="1" beside
		 * wrapSquare, layoutInCell 1), where docx4j's zero-height wrapper leaves the row one line
		 * and the page's body 22pt high (register cause anchor-in-cell-from-page).  Which anchors
		 * grow a cell, and by what: the wrap, behindDoc, layoutInCell, an offset, distB, the cell
		 * margins, a cell already taller, the row's height rule; in mode 15 and mode 14.
		 */
		for (int mode : new int[] { 15, 14 }) {
			PROBES.add(new Probe(mode == 15 ? "anchor-in-cell-row-height" : "anchor-in-cell-row-height-compat14",
					"a one-row two-cell table (225.65pt cells, 0.5pt borders, no top or bottom cell margin) whose "
					+ "first cell holds one line and whose second holds an empty paragraph with a floating picture "
					+ "100 x 60pt (column-relative 10pt, paragraph-relative 0, distL/distR 9pt) unless stated; mode "
					+ mode + ", A4, 1in margins, every line exact 14pt, one case a page: a title line, the table, "
					+ "four lines after it.  1 wrapSquare; 2 wrapSquare behindDoc 1, margin-relative 20pt and "
					+ "page-relative 0 (the letterhead's logo); 3 wrapTopAndBottom; 4 wrapNone (in front); 5 wrapNone "
					+ "behindDoc 1 (behind); 6 wrapTight; 7 wrapSquare layoutInCell 0; 8 wrapNone layoutInCell 0; 9 "
					+ "wrapSquare 20pt below the paragraph; 10 wrapSquare distB 10pt; 11 wrapSquare, cell margins top "
					+ "and bottom 5pt; 12 wrapSquare, the first cell six lines (84pt, taller than the picture); 13 "
					+ "wrapSquare, the row exact 20pt; 14 wrapSquare, the row at least 20pt.  Read the row's bottom "
					+ "border, the picture's top and the first line after the table", () -> {
				Doc d = Doc.create(mode);
				for (int c = 1; c <= 14; c++) {
					Doc.Para title = d.para("case " + c + " title").line(280, STLineSpacingRule.EXACT);
					if (c > 1) title.pageBreakBefore();
					title.add();
					String wrap = c == 3 ? "topAndBottom" : c == 4 || c == 5 || c == 8 ? "none" : c == 6 ? "tight" : "square";
					boolean behind = c == 2 || c == 5;
					boolean inCell = c != 7 && c != 8;
					long emu = 12700;
					R pic = d.positionedImage(200, 120, 100 * emu, 60 * emu, wrap, "bothSides", behind, inCell,
							0, c == 10 ? 10 * emu : 0, 114300, 114300,
							c == 2 ? "margin" : "column", null, (c == 2 ? 20 : 10) * emu,
							c == 2 ? "page" : "paragraph", null, c == 9 ? 20 * emu : 0, c);
					Doc.Table t = new Doc.Table(4513, 4513).fixedLayout();
					if (c == 11) t.cellMargins(108, 100);
					java.util.List<P> first = new java.util.ArrayList<>();
					for (int i = 1; i <= (c == 12 ? 6 : 1); i++) {
						first.add(d.para("cell 1 line " + i + " of case " + c).line(280, STLineSpacingRule.EXACT).build());
					}
					P second = d.para().noLabel().line(280, STLineSpacingRule.EXACT).run(pic).build();
					Integer rowH = c == 13 || c == 14 ? 400 : null;
					org.docx4j.wml.STHeightRule rule = c == 13 ? org.docx4j.wml.STHeightRule.EXACT
							: c == 14 ? org.docx4j.wml.STHeightRule.AT_LEAST : null;
					t.rowOf(rowH, rule, t.cellOf(4513, null, first.toArray(new P[0])), t.cellOf(4513, null, second));
					d.add(t.build());
					for (int i = 1; i <= 4; i++) {
						d.para("a" + i + " after the table of case " + c).line(280, STLineSpacingRule.EXACT).add();
					}
				}
				return d.pkg();
			}));
		}

		/*
		 * CR-044 phase 2: where Word paints a table's borders against its grid.  On a user's letter
		 * Word drew each border beside its grid line - a vertical one to its right, a horizontal one
		 * below it, so the table's right and bottom borders lie outside the grid - where FOP centres
		 * a collapsed border on the line.  Widths, a double border, outer against inside, a nil
		 * inside, two widths meeting at one edge, an indented and a right-aligned table, no cell
		 * margins, and pictures flush with a cell's edges; in modes 15, 14, 12 (Word 2007) and
		 * 11 (Word 2003).
		 */
		for (int mode : new int[] { 15, 14, 12, 11 }) {
			PROBES.add(new Probe(mode == 15 ? "table-border-geometry" : "table-border-geometry-compat" + mode,
					"where Word paints a table's borders against its grid; mode " + mode + ", A4, 1in margins, "
					+ "every line exact 14pt, one case a page: a title line, then a three-column, two-row table of "
					+ "100pt columns whose cells hold one line each (case, row, column).  1 single 0.5pt (sz 4) all "
					+ "round and inside; 2 1.5pt; 3 3pt; 4 6pt; 5 double sz 4; 6 outer 3pt, inside 0.5pt; 7 outer "
					+ "1.5pt, inside nil; 8 0.5pt, with r1c1's right border and r2c2's left border 3pt (tcBorders); "
					+ "9 1.5pt, w:tblInd 36pt; 10 1.5pt, w:jc right; 11 3pt, no cell margins; 12 1.5pt, a 40 x 20pt "
					+ "floating picture (square, page-relative) flush with r1c3's top right and another with "
					+ "r2c1's top left.  Read each border's painted extent against its grid line, the text against "
					+ "the grid, the pictures against the borders", () -> {
				Doc d = Doc.create(mode);
				for (int c = 1; c <= 12; c++) {
					Doc.Para title = d.para("case " + c + " title").line(280, STLineSpacingRule.EXACT);
					if (c > 1) title.pageBreakBefore();
					title.add();
					int sz = c == 1 || c == 5 || c == 8 ? 4 : c == 2 || c == 7 || c == 9 || c == 10 || c == 12 ? 12
							: c == 4 ? 48 : 24;
					int insideSz = c == 6 ? 4 : c == 7 ? 0 : sz;
					org.docx4j.wml.STBorder val = c == 5 ? org.docx4j.wml.STBorder.DOUBLE : org.docx4j.wml.STBorder.SINGLE;
					Doc.Table t = new Doc.Table(2000, 2000, 2000).fixedLayout();
					org.docx4j.wml.TblBorders tb = F.createTblBorders();
					tb.setTop(tableBorder(val, sz));
					tb.setLeft(tableBorder(val, sz));
					tb.setBottom(tableBorder(val, sz));
					tb.setRight(tableBorder(val, sz));
					tb.setInsideH(tableBorder(val, insideSz));
					tb.setInsideV(tableBorder(val, insideSz));
					t.tblPr.setTblBorders(tb);
					if (c == 9) t.indent(720);
					if (c == 10) {
						org.docx4j.wml.Jc jc = F.createJc();
						jc.setVal(org.docx4j.wml.JcEnumeration.RIGHT);
						t.tblPr.setJc(jc);
					}
					if (c == 11) t.cellMargins(0, 0);
					for (int r = 1; r <= 2; r++) {
						org.docx4j.wml.Tc[] cells = new org.docx4j.wml.Tc[3];
						for (int k = 1; k <= 3; k++) {
							Doc.Para p = d.para("c" + c + " r" + r + "c" + k).noLabel().line(280, STLineSpacingRule.EXACT);
							if (c == 12 && ((r == 1 && k == 3) || (r == 2 && k == 1))) {
								long emu = 12700;
								p.run(d.positionedImage(80, 40, 40 * emu, 20 * emu, "square", "bothSides", false, true,
										0, 0, 0, 0, "page", k == 3 ? "right" : "left", 0, "page", null, 0, r));
							}
							cells[k - 1] = t.cellOf(2000, null, p.build());
						}
						if (c == 8 && r == 1) {
							org.docx4j.wml.TcPrInner.TcBorders b = F.createTcPrInnerTcBorders();
							b.setRight(tableBorder(val, 24));
							cells[0].getTcPr().setTcBorders(b);
						}
						if (c == 8 && r == 2) {
							org.docx4j.wml.TcPrInner.TcBorders b = F.createTcPrInnerTcBorders();
							b.setLeft(tableBorder(val, 24));
							cells[1].getTcPr().setTcBorders(b);
						}
						t.rowOf(null, null, cells);
					}
					d.add(t.build());
					for (int i = 1; i <= 2; i++) {
						d.para("a" + i + " after the table of case " + c).line(280, STLineSpacingRule.EXACT).add();
					}
				}
				return d.pkg();
			}));
		}

		// A negative offset: mid-page over the paragraph before, and on the first paragraph
		// of a page (into the top margin, or the previous page's space?).
		PROBES.add(new Probe("table-floating-negative",
				"a full-width text-anchored floating table with tblpY -30pt, anchored to a mid-page paragraph "
				+ "and to the first paragraph of page 2; mode 15.  Read where the table sits against the "
				+ "paragraph before it, and what happens at the top of a page", () -> {
			Doc d = Doc.create(15);
			d.para("P1 the paragraph before the table. " + prose(4, 0)).after(160).add();
			Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, -600, null);
			t.row(SERIF, 24, false, "negative", "mid-page").row(SERIF, 24, false, prose(1, 1), "b");
			d.add(t.build());
			d.para("anchor paragraph, mid-page. " + prose(4, 2)).after(160).add();
			d.para(prose(3, 6)).after(160).add();
			d.pageBreak();
			Doc.Table u = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, -600, null);
			u.row(SERIF, 24, false, "negative", "page top").row(SERIF, 24, false, prose(1, 3), "b");
			d.add(u.build());
			d.para("anchor paragraph, first on page 2. " + prose(4, 4)).after(160).add();
			d.para(prose(3, 8)).after(160).add();
			return d.pkg();
		}));

		// Pairs: two 44% tables on one anchor, left and right; two on the same side; and
		// 6705's shape, two full-width tables with three empties between them.
		PROBES.add(new Probe("table-floating-pair",
				"two 44%-wide text-anchored floating tables on one anchor paragraph, left and right, then "
				+ "both at the left; and two full-width ones with three empty paragraphs between (a corpus "
				+ "shape); one case a page; mode 15.  Read whether Word places them side by side, overlaps "
				+ "them, or stacks them", () -> {
			Doc d = Doc.create(15);
			// 1. left and right
			d.para("before case 1. " + prose(1, 0)).after(160).add();
			Doc.Table a = new Doc.Table(1000, 1000).fixedLayout().floating("text", "margin", 0, null, 0, null);
			a.row(SERIF, 24, false, "pair", "left").row(SERIF, 24, false, prose(1, 0), "a");
			d.add(a.build());
			Doc.Table b = new Doc.Table(1000, 1000).fixedLayout().floating("text", "margin", null, "right", 0, null);
			b.row(SERIF, 24, false, "pair", "right").row(SERIF, 24, false, prose(1, 1), "b");
			d.add(b.build());
			d.para("anchor of both. " + prose(6, 2)).after(160).add();
			d.para(prose(3, 8)).after(160).add();
			d.pageBreak();
			// 2. both at the left
			d.para("before case 2. " + prose(1, 1)).after(160).add();
			Doc.Table c = new Doc.Table(1000, 1000).fixedLayout().floating("text", "margin", 0, null, 0, null);
			c.row(SERIF, 24, false, "same side", "first").row(SERIF, 24, false, prose(1, 2), "c");
			d.add(c.build());
			Doc.Table e = new Doc.Table(1000, 1000).fixedLayout().floating("text", "margin", 0, null, 0, null);
			e.row(SERIF, 24, false, "same side", "second").row(SERIF, 24, false, prose(1, 3), "e");
			d.add(e.build());
			d.para("anchor of both. " + prose(6, 3)).after(160).add();
			d.para(prose(3, 9)).after(160).add();
			d.pageBreak();
			// 3. two full-width tables, three empties between
			d.para("before case 3. " + prose(1, 2)).after(160).add();
			Doc.Table f = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			f.row(SERIF, 24, false, "wide", "first").row(SERIF, 24, false, prose(1, 4), "f");
			d.add(f.build());
			for (int i = 0; i < 3; i++) d.emptyParagraph();
			Doc.Table g = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			g.row(SERIF, 24, false, "wide", "second").row(SERIF, 24, false, prose(1, 5), "g");
			d.add(g.build());
			for (int i = 0; i < 3; i++) d.emptyParagraph();
			d.para("after both. " + prose(4, 4)).after(160).add();
			return d.pkg();
		}));

		// 5936's shape: a one-cell floating table inside a cell, with six paragraphs of
		// text in the cell after it.
		PROBES.add(new Probe("table-floating-in-cell",
				"a one-cell text-anchored floating table (70.5pt wide, tblpX 0) nested in the single cell of "
				+ "a full-width table, followed in the cell by six two-sentence paragraphs; mode 15.  Read "
				+ "whether the cell's text wraps beside the nested table as it does in the body", () -> {
			Doc d = Doc.create(15);
			d.para("before the outer table. " + prose(1, 0)).after(160).add();
			Doc.Table outer = new Doc.Table(9026).fixedLayout();
			Doc.Table inner = new Doc.Table(1410).fixedLayout().floating("text", "margin", 0, null, 0, null);
			inner.row(SERIF, 24, false, "in cell");
			P[] ps = new P[6];
			for (int i = 0; i < 6; i++) ps[i] = d.para(prose(2, i + 1)).after(160).build();
			Tc tc = outer.cellOf(ps);
			tc.getContent().add(0, inner.build());
			outer.rowOf(null, null, tc);
			d.add(outer.build());
			d.para("after the outer table. " + prose(2, 7)).after(160).add();
			return d.pkg();
		}));

		// A text-anchored table taller than the room left on its page (anchored half-way
		// down), then a page-anchored one running past the page foot.
		PROBES.add(new Probe("table-floating-tall",
				"a 40-row full-width text-anchored floating table anchored half-way down page 1, and a "
				+ "40-row page-anchored one at tblpY 360pt; mode 15.  Read whether Word splits the table "
				+ "across pages (and how the text after it flows) or moves it whole", () -> {
			Doc d = Doc.create(15);
			for (int i = 0; i < 5; i++) d.para(prose(5, i)).after(160).add();
			Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			for (int r = 0; r < 40; r++) t.row(SERIF, 24, false, "tall row " + (r + 1), prose(1, r));
			d.add(t.build());
			d.para("anchor paragraph. " + prose(4, 5)).after(160).add();
			d.para(prose(4, 9)).after(160).add();
			d.pageBreak();
			d.para("page-anchored case. " + prose(2, 0)).after(160).add();
			Doc.Table u = new Doc.Table(4513, 4513).fixedLayout().floating("page", "margin", 0, null, 7200, null);
			for (int r = 0; r < 40; r++) u.row(SERIF, 24, false, "page row " + (r + 1), prose(1, r + 3));
			d.add(u.build());
			d.para("text after the page-anchored table. " + prose(4, 6)).after(160).add();
			return d.pkg();
		}));

		// The same tall text-anchored table with w:doNotBreakWrappedTables.
		PROBES.add(new Probe("table-floating-tall-nobreak",
				"the 40-row text-anchored floating table of table-floating-tall, with "
				+ "w:doNotBreakWrappedTables; mode 15.  Read whether the setting keeps the table whole", () -> {
			Doc d = Doc.create(15);
			d.compat("doNotBreakWrappedTables", true);
			for (int i = 0; i < 5; i++) d.para(prose(5, i)).after(160).add();
			Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			for (int r = 0; r < 40; r++) t.row(SERIF, 24, false, "tall row " + (r + 1), prose(1, r));
			d.add(t.build());
			d.para("anchor paragraph. " + prose(4, 5)).after(160).add();
			d.para(prose(4, 9)).after(160).add();
			return d.pkg();
		}));

		// 6293's shape: the anchor paragraph opens with a w:br; and an anchor paragraph
		// carrying the section's sectPr.
		PROBES.add(new Probe("table-floating-br-anchor",
				"a 40%-wide text-anchored floating table whose anchor paragraph opens with a w:br line break, "
				+ "and a full-width one whose anchor paragraph carries the sectPr of a continuous section; "
				+ "one case a page; mode 15.  Read where each table sits and how the text flows", () -> {
			Doc d = Doc.create(15);
			d.para("before case 1. " + prose(1, 0)).after(160).add();
			Doc.Table t = new Doc.Table(1805, 1805).fixedLayout().floating("text", "margin", 0, null, 0, null);
			t.row(SERIF, 24, false, "br anchor", "case 1").row(SERIF, 24, false, prose(1, 0), "a");
			d.add(t.build());
			d.para().noLabel().softReturn().text("anchor paragraph opening with a line break. " + prose(5, 1)).after(160).add();
			d.para(prose(3, 6)).after(160).add();
			d.pageBreak();
			d.para("before case 2. " + prose(1, 1)).after(160).add();
			Doc.Table u = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			u.row(SERIF, 24, false, "sectPr anchor", "case 2").row(SERIF, 24, false, prose(1, 2), "b");
			d.add(u.build());
			P last = d.para("anchor paragraph carrying the section break. " + prose(3, 3)).after(160).add();
			d.endSectionOn(last, "continuous");
			d.para("first paragraph of the next section. " + prose(4, 7)).after(160).add();
			return d.pkg();
		}));

		/*
		 * C6: a section whose w:cols declares columns of different widths, and a run of
		 * merged continuous sections whose w:pgMar differ by a lot.  17.1.0 renders an
		 * unequal-column stretch as a one-row table, split at the w:br w:type="column";
		 * this probe has the same stretch with the break and without it, and a following
		 * continuous section whose margins are 100pt wider, so the golden shows both what
		 * Word's column boundaries are and which margins it starts the page with.
		 */
		PROBES.add(new Probe("columns-unequal",
				"unequal w:cols (157 + 24 + 318pt) with and without a column break, "
				+ "between continuous sections whose w:pgMar differ by 100pt", () -> {
			Doc d = Doc.create(15);
			// section 1: one column, 152 / 186pt margins
			d.pageGeometry(11900, 16840, false, 1440, 3720, 1440, 3040);
			d.columns(new int[] { 5140 }, new int[] { 720 });
			d.para("Section 1, one column, wide margins. " + prose(2)).after(240).add();
			d.endSection("continuous");

			// section 2: two unequal columns, 51 / 45pt margins, divided by a column break
			d.pageGeometry(11900, 16840, false, 1440, 900, 1440, 1020);
			d.columns(new int[] { 3140, 6360 }, new int[] { 480, 0 });
			d.para("Column one of two unequal columns. " + prose(2, 1)).after(120).add();
			d.para("The last line of column one.").columnBreak().after(120).add();
			d.para("Column two, which is twice as wide. " + prose(3, 2)).after(120).add();
			d.endSection("continuous");

			// section 3: the same unequal columns with no column break at all
			d.pageGeometry(11900, 16840, false, 1440, 900, 1440, 1020);
			d.columns(new int[] { 3140, 6360 }, new int[] { 480, 0 });
			d.para("No column break here, so Word balances the two unequal columns itself. "
					+ prose(6, 3)).after(120).add();
			d.endSection("continuous");

			// section 4: one column again, back to the wide margins
			d.pageGeometry(11900, 16840, false, 1440, 3720, 1440, 3040);
			d.columns(new int[] { 5140 }, new int[] { 720 });
			d.para("Section 4, one column, wide margins again. " + prose(3, 4)).before(240).add();
			return d.pkg();
		}));

		// --------------------------------- b2 batch 8: over-wide grids, the grid edge
		//                                   below mode 14, and pages with nothing on them

		/*
		 * E4/E5: what Word does with a grid-sized table (w:tblW in dxa and every w:tcW in
		 * dxa) whose w:tblGrid is wider than the text column.  Two corpus measurements
		 * disagree - a 29%-over grid with w:tblInd -1300 is honoured in full and
		 * overhangs both margins, a 1.7%-over grid with w:tblInd 0 is fitted into the
		 * column - so the question is whether the cut is the size of the overhang or the
		 * indent.  One case a page, each with a paragraph after it whose lines show where
		 * the text column is.  The text column here is 9026 twips (A4, 1in margins).
		 */
		PROBES.add(new Probe("table-grid-overwide",
				"grid-sized tables (w:tblW and every w:tcW in dxa) whose w:tblGrid is 1.7%, 10% "
				+ "and 29% wider than the text column, at w:tblInd 0 and w:tblInd -1300, "
				+ "autofit and fixed layout", () -> {
			Doc d = Doc.create(15);
			int[][] grids = { { 2200, 3400, 3580 },    // 9180tw = 1.7% over
			                  { 2400, 3700, 3829 },    // 9929tw = 10% over
			                  { 2800, 4400, 4444 } };  // 11644tw = 29% over
			String[] over = { "1.7%", "10%", "29%" };
			int page = 0;
			for (int g = 0; g < grids.length; g++) {
				for (int variant = 0; variant < 3; variant++) {
					if (page++ > 0) d.pageBreak();
					// variant 0: tblInd 0; 1: tblInd -1300; 2: tblInd 0, fixed layout
					String what = over[g] + " over, w:tblInd " + (variant == 1 ? "-1300" : "0")
							+ (variant == 2 ? ", fixed layout" : "");
					d.para(what + ". " + prose(1, g)).after(240).add();
					Doc.Table t = new Doc.Table(grids[g]).indent(variant == 1 ? -1300 : 0);
					if (variant == 2) t.fixedLayout();
					t.row(SERIF, 20, false, "A " + over[g], "B " + over[g], "C " + over[g]);
					t.row(SERIF, 20, false, prose(1, g + 1), prose(1, g + 2), prose(1, g + 3));
					d.add(t.build());
					d.para("after the table. " + prose(2, g + 4)).before(240).add();
				}
			}
			return d.pkg();
		}));

		/*
		 * The all-auto twin of table-grid-overwide: the same grids, but every w:tcW auto
		 * and a w:tblW in dxa which is the grid's own sum, which since 17.2.0 makes the
		 * grid authoritative (§6.3, "a grid the table's own w:tblW sums to wins").  A
		 * 7 Sep unit test (TablePositionTest.fitToPage) had such a table - 12000 twips
		 * of grid on a 9026-twip column - clamped to the column, and the grid rule now
		 * draws it at 600pt; §6.5's corpus measurement has Word overhanging the margin
		 * for grids 3-19% wide, but with dxa cells.  Variants: tblInd 0, tblInd -1300,
		 * and w:tblW absent (an autofit table, whose grid Word recomputes).
		 */
		PROBES.add(new Probe("table-grid-overwide-auto",
				"the table-grid-overwide grids (1.7%, 10% and 29% wider than the text column) "
				+ "with every w:tcW auto: w:tblW in dxa equal to the grid's sum at w:tblInd 0 "
				+ "and -1300, and w:tblW absent", () -> {
			Doc d = Doc.create(15);
			int[][] grids = { { 2200, 3400, 3580 },    // 9180tw = 1.7% over
			                  { 2400, 3700, 3829 },    // 9929tw = 10% over
			                  { 2800, 4400, 4444 } };  // 11644tw = 29% over
			String[] over = { "1.7%", "10%", "29%" };
			int page = 0;
			for (int g = 0; g < grids.length; g++) {
				int sum = grids[g][0] + grids[g][1] + grids[g][2];
				for (int variant = 0; variant < 3; variant++) {
					if (page++ > 0) d.pageBreak();
					// variant 0: w:tblW = grid sum, tblInd 0; 1: the same at tblInd -1300;
					// 2: no w:tblW (autofit), tblInd 0
					String what = over[g] + " over, every w:tcW auto, "
							+ (variant == 2 ? "w:tblW absent" : "w:tblW " + sum + " dxa")
							+ ", w:tblInd " + (variant == 1 ? "-1300" : "0");
					d.para(what + ". " + prose(1, g)).after(240).add();
					Doc.Table t = new Doc.Table(grids[g]).indent(variant == 1 ? -1300 : 0);
					if (variant == 2) t.autoWidth(); else t.tableWidth(sum, "dxa");
					t.row(SERIF, 20, true, "A " + over[g], "B " + over[g], "C " + over[g]);
					t.row(SERIF, 20, true, prose(1, g + 1), prose(1, g + 2), prose(1, g + 3));
					d.add(t.build());
					d.para("after the table. " + prose(2, g + 4)).before(240).add();
				}
			}
			return d.pkg();
		}));

		/*
		 * §6.1's grid-edge shift is applied in compatibility mode 14 alone since 17.1.0,
		 * on the strength of one corpus document with no compatibilityMode setting at all
		 * (mode 12).  These two probes are the Word measurement for modes 12 and 11, and
		 * they carry the nested case (§6.1's nested rule was measured in mode 14 only).
		 */
		PROBES.add(gridEdgeNestedProbe(12));
		PROBES.add(gridEdgeNestedProbe(11));

		/*
		 * The shapes suspected of costing (or losing) a page where the content of the two
		 * documents otherwise agrees.  Each section is a page or two, and what matters in
		 * the golden is simply how many pages there are and which of them carry text.
		 */
		PROBES.add(new Probe("page-blank",
				"pages with nothing on them: a nextPage section break after a page-filling "
				+ "table, oddPage and evenPage breaks whose next page is already right, a "
				+ "paragraph holding only a page break, and a document ending in a page break", () -> {
			Doc d = Doc.create(15);

			// 1. a table 32 rows of exactly 20pt tall - 664pt of a 698pt body, so the
			//    page is full and nothing more can go on it - then a nextPage break
			d.para("Section 1 opens with a table which fills the page.").after(0).add();
			Doc.Table t = new Doc.Table(4500, 4500);
			for (int i = 0; i < 32; i++) {
				t.rowOf(400, org.docx4j.wml.STHeightRule.EXACT,
						t.cell("row " + (i + 1), SERIF, 24, 1, 4500),
						t.cell("value " + (i + 1), SERIF, 24, 1, 4500));
			}
			d.add(t.build());
			d.endSection("nextPage", 0);

			// 2. w:type oddPage and evenPage sections: does Word add a filler page where the
			//    page the section would open already has the parity asked for, and where it
			//    does not?  (Doc.endSection names the type of the section it opens.)
			d.para("Section 2, one page; the section after it is w:type oddPage.").after(0).add();
			d.endSection("oddPage", 0);
			d.para("Section 3, one page; the section after it is w:type evenPage.").after(0).add();
			d.endSection("evenPage", 0);
			d.para("Section 4, one page; the section after it is w:type evenPage again.").after(0).add();
			d.endSection("evenPage", 0);
			d.para("Section 5, one page; the section after it is a plain one.").after(0).add();
			d.endSection("nextPage", 0);
			// the last section is a plain one: the trailing break must not be confounded
			// with a parity filler
			d.sectPr().setType(null);

			// 3. a paragraph whose only content is a page break, mid-document (control)
			d.para("Section 6. The next paragraph holds nothing but a page break. "
					+ prose(2, 4)).after(240).add();
			d.pageBreak();
			d.para("After the page-break-only paragraph. " + prose(2, 5)).after(240).add();

			// 4. and the document ends with one: does Word add a page for it?
			d.para("The last paragraph with text on it. " + prose(2, 6)).after(240).add();
			d.pageBreak();
			return d.pkg();
		}));

		// --------------------------------- b2 batch 9: right and dot-leader tabs (E25)

		/*
		 * Which stop's leader a tab draws.  docx4j gave the n-th tab the n-th stop's
		 * leader until 17.1.0, which loses the dots of every table of contents entry
		 * whose tab count differs from its stop count; the rule the goldens are to
		 * confirm is that the leader is the one of the stop the tab REACHES.  The stops
		 * are a corpus TOC's (360/540/851 left with no leader, 9990 right with dots) and
		 * the lines differ in how many tabs they have and where they start.
		 */
		PROBES.add(new Probe("tab-leader-resolved",
				"one dot-leader stop (9000 right) behind three plain left stops, on lines with "
				+ "one, two and three tabs and on a line whose first tab already sits past the "
				+ "last left stop", () -> {
			Doc d = Doc.create(15);
			d.para("Table of contents entries; the only stop with a leader is the last.").after(240).add();
			// (a) a leading tab and text: the tab reaches the first left stop
			tocStops(d.para().noLabel()).tab().text("leading tab, then text").after(120).add();
			// (b) text, one tab, text: the tab passes 360/540/851 and reaches the dot stop
			tocStops(d.para().noLabel()).text("Foreword").tab().text("9").after(120).add();
			// (c) three fields as a numbered entry: "1." tab "Scope" tab "9"
			tocStops(d.para().noLabel()).text("1.").tab().text("Scope").tab().text("9").after(120).add();
			// (d) the first tab already sits past the last left stop
			tocStops(d.para().noLabel())
					.text("A first line long enough that its tab starts past the last left stop")
					.tab().text("10").after(120).add();
			// (e) two tabs where only the second reaches the dot stop
			tocStops(d.para().noLabel()).text("2.").tab().text("Terms and definitions").tab().text("11").after(240).add();
			d.para("after. " + prose(1)).add();
			return d.pkg();
		}));

		/*
		 * The trailing-tab class of the same signature: a corpus TOC entry ends
		 * <w:tab/><w:t/><w:tab/>, so the tab that reaches the dot stop is the FIRST of
		 * them and the second runs on to the next default stop, which has no leader.
		 */
		PROBES.add(new Probe("tab-leader-trailing",
				"paragraphs ending in a tab, and in two tabs with nothing after either, against "
				+ "a right dot-leader stop", () -> {
			Doc d = Doc.create(15);
			d.para("Entries whose tabs are trailing.").after(240).add();
			tocStops(d.para().noLabel()).text("Trailing tab, nothing after it").tab().after(120).add();
			tocStops(d.para().noLabel()).text("Two trailing tabs").tab().tab().after(120).add();
			tocStops(d.para().noLabel()).text("Two trailing tabs and a number").tab().tab().text("12").after(120).add();
			tocStops(d.para().noLabel()).tab().tab().after(240).add();
			d.para("after. " + prose(1)).add();
			return d.pkg();
		}));

		/*
		 * A table of contents whose page numbers are PAGEREF fields: FOP measures an
		 * unresolved fo:page-number-citation as the placeholder "MMM", so the number
		 * landed width("MMM") - width(number) short of the stop.  Page numbering starts
		 * at 98 in the second section, so the entries carry numbers of one, two and
		 * three digits.  The last entry points at a bookmark the document does not
		 * contain, which is what a TOC left behind by editing does: Word paints the
		 * cached result.
		 */
		PROBES.add(new Probe("tab-toc-pageref",
				"table of contents entries whose numbers are PAGEREF fields (1, 2 and 3 digits) "
				+ "against a 9020 right stop with dots, and one whose bookmark is gone", () -> {
			Doc d = Doc.create(15);
			d.para("Contents").font(SANS, 28).after(240).add();
			String[] headings = { "Scope", "Normative references", "Terms and definitions",
					"Requirements", "Test methods", "Marking and labelling" };
			for (int i = 0; i < headings.length; i++) {
				tocEntryStops(d.para().noLabel()).text(headings[i]).tab()
						.pageref("_Toc9000" + i, Integer.toString(i + 1)).after(0).add();
			}
			tocEntryStops(d.para().noLabel()).text("An entry whose bookmark has been deleted").tab()
					.pageref("_TocMissing", "42").after(240).add();

			// the headings themselves, one per page; the second section numbers its pages
			// from 98, so three of the entries above resolve to three digits
			for (int i = 0; i < 3; i++) {
				d.para(headings[i]).font(SANS, 26).bookmark("_Toc9000" + i).after(120).add();
				d.para(prose(6, i)).add();
				d.pageBreak();
			}
			d.endSection("nextPage", 0);
			d.pageNumberStart(98);
			for (int i = 3; i < headings.length; i++) {
				d.para(headings[i]).font(SANS, 26).bookmark("_Toc9000" + i).after(120).add();
				d.para(prose(6, i)).add();
				if (i < headings.length - 1) d.pageBreak();
			}
			return d.pkg();
		}));

		/*
		 * A centre or right stop whose text would run past the right indent.  §4.4 says
		 * a stop beyond the indent is still honoured and the line runs into it, which is
		 * measured for a LEFT stop; a corpus footer says Word clamps a centre stop so
		 * that the text ends on the indent instead of overflowing and wrapping.  The
		 * stops are that footer's (4252 clear, 8504 clear, 9355 centre) and the content
		 * is sized either side of the point at which the aligned text fills the width.
		 */
		PROBES.add(new Probe("tab-clamp-right",
				"centre and right stops close to and past the right indent, with text short "
				+ "enough to fit and long enough to overrun", () -> {
			Doc d = Doc.create(15);
			String[] texts = { "SHORT", "A MEDIUM LENGTH LINE OF TEXT",
					"A CONSIDERABLY LONGER LINE OF TEXT WHICH WOULD OVERRUN THE INDENT DE 20" };
			for (String text : texts) {
				d.para().noLabel().font(SANS, 16).jc(JcEnumeration.CENTER)
						.tabStop(4252, org.docx4j.wml.STTabJc.CLEAR)
						.tabStop(8504, org.docx4j.wml.STTabJc.CLEAR)
						.tabStop(9355, org.docx4j.wml.STTabJc.CENTER)
						.text("centre stop 9355: ").tab().text(text).after(120).add();
				d.para().noLabel().font(SANS, 16)
						.tabStop(9355, org.docx4j.wml.STTabJc.RIGHT)
						.text("right stop 9355: ").tab().text(text).after(120).add();
				d.para().noLabel().font(SANS, 16)
						.tabStop(9355, org.docx4j.wml.STTabJc.LEFT)
						.text("left stop 9355: ").tab().text(text).after(240).add();
			}
			d.para("after. " + prose(1)).add();
			return d.pkg();
		}));

		// --------------------------------- b2 batch 13 triage: PROBES ONLY.  Each of
		//                                   these five settles a rule the corpus suggests
		//                                   but no Word golden has yet answered; nothing
		//                                   is coded until the goldens are back.

		/*
		 * G9: §6.1's below-mode-15 grid edge is capped at min(shift, max(0, w:tblInd)), so
		 * the shift is cancelled where the indent is zero, absent or negative.  Two corpus
		 * measurements contradict that cap in opposite directions and 150 documents move
		 * with it, so Word decides:
		 *
		 *   (a) a NEGATIVE w:tblInd.  A mode-12 header table at w:tblInd -736 has Word's
		 *       grid edge at margin + tblInd - one cell margin: the shift is taken in
		 *       full, and the cap - which reads a signed indent and so caps at 0 - cancels
		 *       it (dx +5.7 with the width identical).  Here at -108 (one cell margin, the
		 *       cap's own boundary) and at -360.
		 *   (b) a FIXED-LAYOUT table with NO w:tblInd at all.  Word puts the first cell's
		 *       text on the page margin, i.e. it takes the shift exactly where the cap
		 *       forbids it (+5.5pt on every line of every table).  This contradicts the
		 *       document the cap was derived from, whose table is autofit, so the autofit
		 *       twin is on the page after each fixed one.
		 *
		 * Grid-sized throughout (w:tblW in dxa and every w:tcW in dxa), one case a page,
		 * with Word's default cell margins and with the table's own w:tblCellMar 108.  The
		 * mode-15 twin says whether any of it is mode-dependent at all.
		 */
		PROBES.add(gridEdgeSignedProbe(12));
		PROBES.add(gridEdgeSignedProbe(14));
		PROBES.add(gridEdgeSignedProbe(15));

		/*
		 * G7: where Word emits a page with nothing on it.  §10 long said that no page of
		 * either PDF is empty; one corpus document has six wholly empty pages (no text, no
		 * image, no path) and another a near-empty one, and until those shapes are
		 * measured §3.3's page-break rules rest on one probe.  Reading the two documents
		 * settles what the shapes are, and both are the opposite way round from the
		 * obvious guess:
		 *
		 *   - all six of the first document's empty pages are an empty paragraph carrying
		 *     a w:sectPr with NO w:type (so nextPage) followed by a paragraph whose only
		 *     content is w:br w:type="page".  The section break opens the page and the
		 *     break paragraph is the whole of it.  The same document has three other
		 *     break-only paragraphs which do NOT follow a section break, and none of them
		 *     costs a page - so it is the adjacency that matters, and that is S1 here.
		 *   - the second document's near-empty page is TWO consecutive w:br w:type="page"
		 *     runs at the head of a paragraph, inside a table cell (S2b).
		 *
		 * page-blank already carries the exact-row table then nextPage, the oddPage and
		 * evenPage parities, a page-break-only paragraph mid-document and a document
		 * ending in a page break; these are the other shapes.  Nothing carries a header or
		 * a footer until the last section, so an empty page here is wholly empty.
		 */
		PROBES.add(new Probe("page-empty",
				"the shapes Word gives a page of its own to: a sectPr with no w:type then a "
				+ "break-only paragraph, two page breaks in one paragraph and in a table "
				+ "cell, a page break then an empty paragraph then a nextPage break, a page "
				+ "break then a nextPage break, a page-filling table then w:pageBreakBefore, "
				+ "w:pageBreakBefore opening a nextPage section, and a last section holding "
				+ "only a header, a footer and an empty paragraph", () -> {
			Doc d = Doc.create(15);

			// S1 - the corpus shape, six times over in one document: an empty paragraph
			//      carrying a w:sectPr with no w:type, then a paragraph holding only a
			//      page break
			d.para("S1. An empty paragraph carrying a w:sectPr with no w:type follows, and "
					+ "then a paragraph whose only content is a page break. " + prose(1)).after(120).add();
			d.sectionBreakHere(null, 0);
			d.pageBreak();
			d.para("S1 after. " + prose(1, 1)).after(240).add();

			// S2 - two page breaks in one paragraph, and two break-only paragraphs
			d.para("S2. Two page breaks in one paragraph follow. " + prose(1, 2)).after(120).add();
			d.para().noLabel().pageBreakRun().pageBreakRun().add();
			d.para("S2 after. " + prose(1, 3)).after(240).add();

			d.para("S2a. Two paragraphs each holding one page break follow. "
					+ prose(1, 4)).after(120).add();
			d.pageBreak();
			d.pageBreak();
			d.para("S2a after. " + prose(1, 5)).after(240).add();

			// S2b - the second corpus document's shape: two page breaks at the head of a
			//       paragraph inside a table cell, before the cell's own content
			d.para("S2b. A one-row table whose first cell opens with two page breaks "
					+ "follows. " + prose(1, 6)).after(120).add();
			Doc.Table cellBreaks = new Doc.Table(4500, 4500);
			cellBreaks.rowOf(null, null,
					cellBreaks.cellOf(4500, null, d.para().noLabel()
							.pageBreakRun().pageBreakRun().text("S2b cell content").build()),
					cellBreaks.cellOf(4500, null, Doc.plainParagraph("S2b right cell", SERIF, 24)));
			d.add(cellBreaks.build());
			d.para("S2b after. " + prose(1, 7)).before(240).after(240).add();

			// S3 - a page break, an empty paragraph, then a nextPage section break: the
			//      corpus shape's mirror image
			d.para("S3. A page break, then an empty paragraph, then a nextPage section "
					+ "break. " + prose(1, 1)).after(120).add();
			d.pageBreak();
			d.emptyParagraph();
			d.sectionBreakHere("nextPage", 0);
			d.para("S3 after. " + prose(1, 2)).after(240).add();

			// S4 - a page break immediately followed by a nextPage section break
			d.para("S4. A page break, then a nextPage section break with nothing between "
					+ "them. " + prose(1, 3)).after(120).add();
			d.pageBreak();
			d.sectionBreakHere("nextPage", 0);
			d.para("S4 after. " + prose(1, 4)).after(240).add();

			// S5 - a table of exact rows filling the page, then w:pageBreakBefore
			//      (page-blank has the same table followed by a nextPage break)
			d.para("S5. A table of exact rows fills the rest of this page; the paragraph "
					+ "after it carries w:pageBreakBefore.").after(0).add();
			Doc.Table filler = new Doc.Table(4500, 4500);
			for (int i = 0; i < 31; i++) {
				filler.rowOf(400, org.docx4j.wml.STHeightRule.EXACT,
						filler.cell("S5 row " + (i + 1), SERIF, 24, 1, 4500),
						filler.cell("value " + (i + 1), SERIF, 24, 1, 4500));
			}
			d.add(filler.build());
			d.para("S5 after, on a page of its own by w:pageBreakBefore. " + prose(1, 5))
					.pageBreakBefore().after(240).add();

			// S6 - w:pageBreakBefore on the first paragraph of a nextPage section, which
			//      has opened a page already
			d.para("S6. A nextPage section break follows, and the first paragraph of the "
					+ "section it opens carries w:pageBreakBefore too. " + prose(1, 6)).after(120).add();
			d.sectionBreakHere("nextPage", 0);
			d.para("S6 after. This paragraph carries w:pageBreakBefore. " + prose(1, 7))
					.pageBreakBefore().after(240).add();

			// S7 - the trailing page whose body is empty: a last section holding nothing
			//      but a header, a footer and one empty paragraph (ledger class C, five
			//      documents, where our last page carries the running header alone)
			d.para("S7. The last section follows: it holds only a header, a footer and one "
					+ "empty paragraph, so its page has no body. " + prose(1)).after(120).add();
			d.sectionBreakHere("nextPage", 0);
			d.addHeader(SANS, 20, "S7 running header");
			d.addFooter(SANS, 20, "S7 running footer");
			d.emptyParagraph();
			return d.pkg();
		}));

		/*
		 * The line a page break ends is on the page before the break, and the paragraph
		 * mark sizes it: a 7-page corpus document whose break-only paragraph carries the
		 * Title style's 28pt mark ends its page 4 17.5pt short of the margin, and Word's
		 * page 5 is empty (the 34.18pt line went there, and the break opened page 6).
		 * docx4j had folded the break paragraph into what follows it, losing the line and
		 * the page.  A and B are that shape with an 11pt mark (fits) and a 28pt one (does
		 * not); C and D put an empty section-break paragraph in the same place, with the
		 * same two marks, since §3 records Word giving that paragraph no line at a
		 * continuous break and a 32-page cover page (14pt marks, 1pt from the margin)
		 * suggests it takes one at a nextPage break; E and F are the mid-page controls, a
		 * continuous section-break paragraph and a plain empty paragraph with 28pt marks
		 * between two prose paragraphs, so the line each takes can be read off the gap.
		 */
		PROBES.add(new Probe("page-break-line",
				"a page filled to 25.9pt of its foot by 28 exact 24pt lines, then a break-only "
				+ "paragraph whose mark is 11pt (A) or 28pt (B); the same page then an empty "
				+ "nextPage section-break paragraph with an 11pt (C) or 28pt (D) mark; and "
				+ "mid-page, a continuous section-break paragraph (E) and an empty paragraph "
				+ "(F) each with a 28pt mark", () -> {
			Doc d = Doc.create(15);
			String[] cases = { "A", "B", "C", "D" };
			int[] marks = { 22, 56, 22, 56 };
			for (int c = 0; c < cases.length; c++) {
				// 28 lines of exactly 24pt: 672pt of the A4 body's 697.9pt, 25.9pt left
				for (int i = 0; i < 28; i++) {
					String t = i == 0
							? cases[c] + ". 28 exact 24pt lines, then a " + (marks[c] / 2)
									+ "pt-mark " + (c < 2 ? "page-break" : "nextPage section-break")
									+ " paragraph"
							: cases[c] + " line " + (i + 1) + " of 28";
					d.para(t).noLabel().font(SERIF, 24).line(480, STLineSpacingRule.EXACT).add();
				}
				if (c < 2) {
					P brk = F.createP();
					PPr ppr = F.createPPr();
					PPrBase.Spacing sp = F.createPPrBaseSpacing();
					sp.setBefore(BigInteger.ZERO);
					sp.setAfter(BigInteger.ZERO);
					sp.setLine(BigInteger.valueOf(240));
					sp.setLineRule(STLineSpacingRule.AUTO);
					ppr.setSpacing(sp);
					brk.setPPr(ppr);
					R r = F.createR();
					Br br = F.createBr();
					br.setType(STBrType.PAGE);
					r.getContent().add(br);
					brk.getContent().add(r);
					markSize(brk, marks[c]);
					d.add(brk);
				} else {
					d.sectionBreakHere("nextPage", 0);
					P sect = (P) d.mdp().getContent().get(d.mdp().getContent().size() - 1);
					markSize(sect, marks[c]);
				}
				d.para(cases[c] + " after: the paragraph after the break. " + prose(1, c))
						.noLabel().font(SERIF, 24).after(240).add();
				d.pageBreak();
			}
			d.para("E. A continuous section-break paragraph with a 28pt mark follows this "
					+ "paragraph. " + prose(2, 4)).noLabel().font(SERIF, 24).after(240).add();
			d.sectionBreakHere("continuous", 0);
			markSize((P) d.mdp().getContent().get(d.mdp().getContent().size() - 1), 56);
			d.para("E after. " + prose(2, 5)).noLabel().font(SERIF, 24).after(240).add();
			d.para("F. An empty paragraph with a 28pt mark follows this paragraph. "
					+ prose(2, 6)).noLabel().font(SERIF, 24).after(240).add();
			markSize(d.emptyParagraph(), 56);
			d.para("F after. " + prose(2, 7)).noLabel().font(SERIF, 24).after(240).add();
			return d.pkg();
		}));

		/*
		 * Which pages take which geometry across a continuous section break that changes
		 * it.  A 29-page corpus document (w:top="0" then w:top="1417", both continuous)
		 * has a last page holding nothing but its footer, where docx4j runs the trailing
		 * paragraphs on with the page before; and a 4-page letter whose letterhead
		 * section says w:footer="5811" (290.55pt) and whose second, continuous, section
		 * says 709 ends its pages 1 and 2 at y=531 and 529 - the first section's footer
		 * distance plus its empty footer's line - and page 3 at 762, the second's, though
		 * the second section begins on page 1.  §7 had read that document's page 3 as
		 * Word ignoring an absurd footer distance, which FOPAreaTreeHelper still clamps.
		 * S1 to S5 change one thing at a time across a continuous break: the top margin,
		 * the footer distance with an empty footer part (5811, then 709), and the left
		 * margin; each part is more than a page long, so the page a change takes effect
		 * on can be read from where its lines fall.
		 */
		PROBES.add(new Probe("section-continuous-geometry",
				"five continuous sections each over a page long: S1 default margins; S2 a "
				+ "2in top margin; S3 w:footer=5811 with an empty footer part and w:bottom="
				+ "1418; S4 w:footer=709 with another empty footer part; S5 a 2in left margin",
				() -> {
			Doc d = Doc.create(15);
			for (int i = 0; i < 20; i++) d.para("S1 " + prose(2, i)).noLabel().font(SERIF, 24).after(160).add();
			d.endSection("continuous", 0);
			d.pageGeometry(11906, 16838, false, 2880, 1440, 1440, 1440);
			for (int i = 0; i < 20; i++) d.para("S2 " + prose(2, i + 3)).noLabel().font(SERIF, 24).after(160).add();
			d.endSection("continuous", 0);
			d.pageGeometry(11906, 16838, false, 1440, 1440, 1418, 1440);
			d.headerFooterDistance(708, 5811);
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.Collections.singletonList(F.createP()));
			for (int i = 0; i < 20; i++) d.para("S3 " + prose(2, i + 6)).noLabel().font(SERIF, 24).after(160).add();
			d.endSection("continuous", 0);
			d.headerFooterDistance(708, 709);
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.Collections.singletonList(F.createP()));
			for (int i = 0; i < 20; i++) d.para("S4 " + prose(2, i + 9)).noLabel().font(SERIF, 24).after(160).add();
			d.endSection("continuous", 0);
			d.pageGeometry(11906, 16838, false, 1440, 1440, 1440, 2880);
			for (int i = 0; i < 20; i++) d.para("S5 " + prose(2, i + 12)).noLabel().font(SERIF, 24).after(160).add();
			return d.pkg();
		}));

		/*
		 * b2-batch11 left a residual on two probe lines which is the leader's font size,
		 * and §4.4 says a line holding only a tab takes its height "from the block's
		 * font".  Word appears instead to size both the lone tab's line and its leader
		 * dots by the TAB RUN's own font - and a tab Word writes between two runs carries
		 * no w:rPr at all, so that font is whatever a bare run inherits (Word's own
		 * application default, Aptos 11.04pt, where the document declares nothing).  The
		 * paragraphs' text runs here are 8pt, so a tab sized by the paragraph and a tab
		 * sized by the application default are far apart.
		 *
		 * A, B, C are leader lines whose tab run carries no w:rPr, the paragraph's 8pt,
		 * and 14pt; D to H put a lone tab on a line of its own between two prose
		 * paragraphs, so its height can be read off the gap - G and H vary the paragraph
		 * mark's size against the tab run's, which is the other candidate (§2.5).  I and J
		 * are the inheritance case: a style saying 8pt in a document whose w:docDefaults
		 * say 11pt Carlito, with every run bare.
		 */
		PROBES.add(new Probe("tab-run-font",
				"a tab run with no w:rPr, with the paragraph's 8pt and with 14pt, on leader "
				+ "lines and on lines holding nothing but the tab; the paragraph mark's size "
				+ "against the tab run's; and a bare tab where w:docDefaults say 11pt and the "
				+ "style 8pt", () -> {
			Doc d = Doc.create(15);
			// the document defaults are 11pt Carlito and the style says 8pt: a bare run
			// takes one of them, and which one is I and J below
			d.documentDefaultRun(CARLITO, 22);
			d.addParagraphStyle("Small8", null, null, Doc.font(SERIF, 16));

			d.para("Tab runs at three sizes against a 9000 right stop with dots; every text "
					+ "run of A, B and C is 8pt. " + prose(1)).font(SERIF, 20).after(240).add();
			leaderStop(d.para().noLabel().font(SERIF, 16))
					.text("A. the tab run has no w:rPr").tab().text("9").after(120).add();
			leaderStop(d.para().noLabel().font(SERIF, 16))
					.text("B. the tab run carries 8pt").tab(SERIF, 16).text("9").after(120).add();
			leaderStop(d.para().noLabel().font(SERIF, 16))
					.text("C. the tab run carries 14pt").tab(SERIF, 28).text("9").after(240).add();

			d.para("D. A line holding nothing but a tab whose run has no w:rPr follows.")
					.font(SERIF, 20).after(0).add();
			leaderStop(d.para().noLabel().font(SERIF, 16)).tab().after(0).add();
			d.para("D after.").font(SERIF, 20).after(240).add();

			d.para("E. A line holding nothing but a tab whose run carries 8pt follows.")
					.font(SERIF, 20).after(0).add();
			leaderStop(d.para().noLabel().font(SERIF, 16)).tab(SERIF, 16).after(0).add();
			d.para("E after.").font(SERIF, 20).after(240).add();

			d.para("F. A line holding nothing but a tab whose run carries 14pt follows.")
					.font(SERIF, 20).after(0).add();
			leaderStop(d.para().noLabel().font(SERIF, 16)).tab(SERIF, 28).after(0).add();
			d.para("F after.").font(SERIF, 20).after(240).add();

			d.para("G. A lone tab run with no w:rPr, whose paragraph mark is 14pt, follows.")
					.font(SERIF, 20).after(0).add();
			leaderStop(d.para().noLabel().font(SERIF, 16)).markSize(28).tab().after(0).add();
			d.para("G after.").font(SERIF, 20).after(240).add();

			d.para("H. A lone 14pt tab run whose paragraph mark is 8pt follows.")
					.font(SERIF, 20).after(0).add();
			leaderStop(d.para().noLabel().font(SERIF, 16)).markSize(16).tab(SERIF, 28).after(0).add();
			d.para("H after.").font(SERIF, 20).after(240).add();

			d.para("I and J are styled Small8, which says 8pt, in a document whose "
					+ "w:docDefaults say 11pt Carlito; none of their runs carries a w:rPr.")
					.font(SERIF, 20).after(120).add();
			leaderStop(d.para().noLabel().style("Small8"))
					.bareText("I. bare runs and a bare tab").tab().bareText("9").after(120).add();
			d.para("J. A line holding nothing but a bare tab, styled Small8, follows.")
					.font(SERIF, 20).after(0).add();
			leaderStop(d.para().noLabel().style("Small8")).tab().after(0).add();
			d.para("J after.").font(SERIF, 20).after(240).add();

			d.para("after. " + prose(1, 1)).font(SERIF, 20).add();
			return d.pkg();
		}));

		/*
		 * b2-batch12's G2 fix (a picture-only paragraph's line box is max(existing,
		 * picture), the baseline at its foot and no descent) cost 10.3pt on a vertically
		 * centred header cell holding a small picture: the cell, and with it the header's
		 * measured extent and every page's body top, grew.  What Word does with such a
		 * cell has never been measured, so this is that measurement, with the same cell in
		 * the body as the control and the two line-spacing cases the rule cancels or keeps
		 * (a multiple, w:spacing line=276 lineRule=auto, and an exact line shorter than
		 * the picture).  The picture inside an italic run is the shape which produces an
		 * fo:inline, and so the line box the rule has to reckon with.
		 */
		PROBES.add(new Probe("picture-header-cell",
				"a 24pt inline picture in a table cell with w:vAlign center, in a header and "
				+ "in the body, alone in the cell and with text under it, against the same "
				+ "table with no w:vAlign; and picture-only paragraphs at line=276 auto, at "
				+ "an exact 12pt line, and inside an italic run", () -> {
			Doc d = Doc.create(15);

			d.para("Section 1. Its header holds a two-row table whose left cell is "
					+ "w:vAlign center and holds a 24pt inline picture; the table below is "
					+ "the same one in the body. " + prose(2)).after(240).add();
			d.add(pictureCellTable(d, "body1", "center"));
			d.para("after the body twin of the header's table. " + prose(2, 1)).before(240).after(240).add();
			d.addHeaderContent(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.Arrays.asList(
					(Object) Doc.plainParagraph("H1: the cells below are w:vAlign center", SANS, 16),
					pictureCellTable(d, "hdr1", "center"),
					Doc.plainParagraph("", SANS, 16)));
			d.sectionBreakHere("nextPage", 0);

			d.para("Section 2. The same header and the same body table, with no w:vAlign "
					+ "on any cell. " + prose(2, 2)).after(240).add();
			d.add(pictureCellTable(d, "body2", null));
			d.para("after the body twin. " + prose(2, 3)).before(240).after(240).add();
			d.addHeaderContent(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.Arrays.asList(
					(Object) Doc.plainParagraph("H2: the cells below carry no w:vAlign", SANS, 16),
					pictureCellTable(d, "hdr2", null),
					Doc.plainParagraph("", SANS, 16)));

			// the line-spacing cases the picture-only line box has to reckon with
			d.para("K. A picture-only paragraph at w:spacing line=276 lineRule=auto "
					+ "follows.").after(0).add();
			d.para().noLabel().line(276, STLineSpacingRule.AUTO).run(d.inlineImage(200, 80, 1200))
					.after(0).add();
			d.para("K after.").after(240).add();

			d.para("L. A picture-only paragraph at an exact 12pt line follows; the picture "
					+ "is 24pt tall.").after(0).add();
			d.para().noLabel().line(240, STLineSpacingRule.EXACT).run(d.inlineImage(200, 80, 1200))
					.after(0).add();
			d.para("L after.").after(240).add();

			d.para("M. A picture-only paragraph whose picture sits inside an italic run, at "
					+ "line=276 lineRule=auto, follows.").after(0).add();
			d.para().noLabel().line(276, STLineSpacingRule.AUTO)
					.run(italic(d.inlineImage(200, 80, 1200))).after(0).add();
			d.para("M after. " + prose(2, 4)).after(240).add();
			return d.pkg();
		}));

		/*
		 * G17: a corpus cover's background picture is page-anchored at wp:positionH
		 * posOffset -5353685 (-421.55pt) and positionV -1244600 (-98.0pt) with a
		 * 656.3 x 797.0pt extent, and Word draws it at (-34.8, 0.0) - clamped to the page -
		 * where we draw it at the raw offsets, which puts the inline logo below it 161.8pt
		 * above our body top and costs the document ten of Word's forty-five pages.  Where
		 * Word starts clamping, and whether the clamp depends on the picture's size, has
		 * never been measured.  One case a page: a small negative offset, a larger one, the
		 * corpus's own, and the corpus's own offsets under a small picture.
		 */
		PROBES.add(new Probe("picture-anchor-negative",
				"page-anchored pictures at negative wp:positionH/V offsets - -9pt, -50pt, "
				+ "the corpus cover's -421.55/-98.0pt, and a small picture at the same - one "
				+ "per page, with body text to measure the clamp against", () -> {
			Doc d = Doc.create(15);
			long[][] offsets = {
					{ -114300L, -114300L },     // -9pt and -9pt: just off the page
					{ -635000L, -635000L },     // -50pt and -50pt
					{ -5353685L, -1244600L } }; // -421.55pt and -98.0pt: the corpus cover's
			String[] what = { "-9pt / -9pt", "-50pt / -50pt", "-421.55pt / -98.0pt" };
			for (int i = 0; i < offsets.length; i++) {
				if (i > 0) d.pageBreak();
				d.para("Page " + (i + 1) + ": a page-anchored 656.3 x 797.0pt picture "
						+ "behind the text at wp:positionH/V " + what[i] + " from the page's "
						+ "top left corner. " + prose(2, i)).after(240).add();
				d.para().noLabel()
						.run(d.pageAnchoredImage(240, 291, 8335010L, 10121900L, offsets[i][0], offsets[i][1]))
						.after(240).add();
				d.para("Body text on the same page, so the clamp can be read off these "
						+ "lines. " + prose(3, i + 1)).add();
			}
			d.pageBreak();
			d.para("Page 4: a 200 x 150pt page-anchored picture at the same -421.55pt / "
					+ "-98.0pt, which is more than its own width off the page. "
					+ prose(2, 3)).after(240).add();
			d.para().noLabel()
					.run(d.pageAnchoredImage(200, 150, 2540000L, 1905000L, -5353685L, -1244600L))
					.after(240).add();
			d.para("Body text on the same page. " + prose(3, 4)).add();
			return d.pkg();
		}));

		// --------------------------------- b2 batch 23 triage: PROBES ONLY.  Each of
		//                                   these five settles a rule the corpora suggest
		//                                   but no Word golden has yet answered; nothing
		//                                   is coded until the goldens are back.

		/*
		 * H12: does Word charge a cell's border against the text measure, and when?  The
		 * question has two contradictory answers on the record.
		 *
		 *   - §6.3's content-sized cell rule gives the border allowance back for a
		 *     content-sized column only, and WordLayoutFixups.cellLineWidth's javadoc
		 *     records the OPPOSITE measurement for a grid-sized one, from the table-fixed
		 *     and table-cellspacing goldens: a 150pt column with 5.4pt margins broke a
		 *     139.2pt line, which fits in 150 - 10.8 but not in that less the 0.5pt
		 *     border.  Those probes' lines had NO slack at all, so they say only that
		 *     something was charged - not half a border against a whole one.
		 *   - H12 says the opposite for grid-sized tables and now has seven corpus
		 *     measurements: a corpus document (our 122.27 against a 122.65pt string Word
		 *     keeps on one line in 122.5), a corpus document (72 - 10.83 - 0.5 =
		 *     60.67 against Word's 61.17 and a 61.3pt string), a corpus document (13
		 *     pages became 14), and four more in ledger4, of which a corpus document
		 *     is a direct measurement of the offset rather than an inference: our text
		 *     starts at x=38.7 where Word's starts at 37.9, the 0.8pt being the cell
		 *     margin plus half the left border.
		 *
		 * So the golden has to separate four hypotheses, and the corpus cannot.  A cell
		 * has two borders in the inline direction, and what FOP charges is a share of
		 * EACH of them - half of a collapsed one, all of a separate one - so its charge is
		 * one whole border width for a collapsed cell and two for a separate one.
		 *
		 * The trick which makes that readable is that all three rows of a table hold the
		 * SAME line - so one column serves them all - and differ only in the cell's own
		 * w:tcMar on the END side.  The column is the line's measured advance rounded up
		 * to a whole twip, plus two twips of slack, plus the two 108-twip margins, so with
		 * nothing charged the line fits with a tenth of a point to spare.  Row 2 gives its
		 * right margin back half a border width, row 3 a whole one; the left margin never
		 * moves, so all three lines start at the same x and only the measure changes.  The
		 * line ends in a word which has nowhere to go but a second line, so each row is
		 * one line or two, and the rung the wrapping stops at is the answer:
		 *
		 *      charged against the measure                        R1  R2  R3
		 *      nothing (H12, and §6.3 for a content-sized column)  1   1   1
		 *      half a border width                                 2   1   1
		 *      one border width (FOP's collapsed cell)             2   2   1
		 *      two border widths (FOP's separate cell)             2   2   2
		 *
		 * Half a border is 5, 15 and 30 twips for the three widths, against two twips of
		 * slack; only the 0.5pt table's row 2 is decided by as little as 0.15pt, so the
		 * 1.5 and 3pt tables are the ones to read where the two disagree.  T0 is the
		 * borderless control, which must read 1/1/1 whatever the answer.
		 *
		 * 17.1.0 renders 1/1/1 for T0, 2/1/1 for T1 (the 0.5pt tight rung), 2/2/1 for T2
		 * and T3, and 2/2/2 for the three w:tblCellSpacing tables - FOP's charge exactly.
		 *
		 * Row 1 of every table also answers the second half of H12 on its own, without any
		 * line counting: a corpus document's measurement is where the text STARTS, so
		 * the golden's first glyph x against the table's left border says whether Word put
		 * it on the grid edge plus the cell margin, or on that plus half the border (§6.2).
		 *
		 * The grid-sized tables are w:tblLayout fixed with w:tcW in dxa, so the column is
		 * the grid and nothing refits (whether Word refits a declared width at all is
		 * table-grid-pct's question).  The three content-autofit tables (w:tblW auto,
		 * w:tcW auto) should hold their line whatever the answer, since the content is
		 * what sized the column, so they are read the other way: the right border's x says
		 * whether Word's content-preferred width is the line's advance plus the two
		 * margins, or that plus the border.  17.1.0 wraps them all the same: cellLineWidth
		 * does give the allowance back (padding-right 4.91pt against 5.4), but our own
		 * autofit pass sizes the column 0.4pt narrower than the line's measured advance,
		 * which is a second thing for the golden to settle.
		 *
		 * One table a page, and the line is measured from the installed Liberation Serif,
		 * so the column is exact rather than estimated.
		 */
		PROBES.add(new Probe("table-cell-measure",
				"one line whose advance exactly fills the column less the cell margins, in "
				+ "cells whose own w:tcMar gives back nothing, half a border and a whole "
				+ "border on the end side: grid-sized (w:tblLayout fixed, w:tcW dxa) with "
				+ "collapsed and with separate (w:tblCellSpacing 72) borders of 0.5, 1.5 "
				+ "and 3pt, a borderless control, and content-autofit twins whose width is "
				+ "read off the border positions", () -> {
			Doc d = Doc.create(15);
			// the line every cell holds; the "TnRm " tag is the same width in every cell
			// (Liberation Serif's digits are tabular), so one column serves all three rows
			final String sentence = "The quick brown fox jumps over the lazy dog while the farmer watches.";
			final int[] eighths = { 4, 12, 24 };          // 0.5, 1.5 and 3pt borders
			int table = 0;

			d.para("Every table below holds the same line, whose advance in 12pt Liberation "
					+ "Serif was measured from the font itself. The column is that advance "
					+ "rounded up to a whole twip, plus two twips, plus the two 108-twip "
					+ "cell margins, so the line fits with a tenth of a point to spare when "
					+ "nothing else is charged against the measure. Row 2 of each table "
					+ "gives its right cell margin back half the border width, row 3 the "
					+ "whole border width; the left margin never moves, so all three lines "
					+ "start at the same place. A row which wraps has had that much charged "
					+ "against it. " + prose(1)).after(240).add();

			// T0: the borderless control - 1/1/1 under every hypothesis
			d.para("Table T" + table + ": w:tblBorders none, so nothing can be charged. All "
					+ "three rows must hold their line on one line. "
					+ prose(1, 1)).after(240).add();
			d.add(measureTable("T" + table, sentence, 0, 0, false, true));
			d.para("after T" + table + ". " + prose(1, 2)).before(240).add();
			table++;

			// T1..T3: grid-sized, collapsed borders
			for (int i = 0; i < eighths.length; i++) {
				d.pageBreak();
				d.para("Table T" + table + ": grid-sized (w:tblLayout fixed, w:tcW in dxa), "
						+ "collapsed borders of " + (eighths[i] / 8.0) + "pt. Row 1 wraps if "
						+ "anything at all is charged against the measure, row 2 if more "
						+ "than half a border width is, row 3 if more than a whole one is. "
						+ prose(1, i)).after(240).add();
				d.add(measureTable("T" + table, sentence, eighths[i], 0, false, false));
				d.para("after T" + table + ". " + prose(1, i + 1)).before(240).add();
				table++;
			}

			// T4..T6: grid-sized, separate borders (w:tblCellSpacing), where FOP charges
			// the whole border rather than half of it
			for (int i = 0; i < eighths.length; i++) {
				d.pageBreak();
				d.para("Table T" + table + ": the same, with w:tblCellSpacing 72 - Word's "
						+ "separate-borders model - and borders of " + (eighths[i] / 8.0)
						+ "pt. " + prose(1, i + 2)).after(240).add();
				d.add(measureTable("T" + table, sentence, eighths[i], 72, false, false));
				d.para("after T" + table + ". " + prose(1, i + 3)).before(240).add();
				table++;
			}

			// T7..T9: content-autofit twins, read off the border positions
			for (int i = 0; i < eighths.length; i++) {
				d.pageBreak();
				d.para("Table T" + table + ": content-autofit (w:tblW auto, every w:tcW "
						+ "auto), borders of " + (eighths[i] / 8.0) + "pt. An autofit column "
						+ "is sized to the content which set it, so Word should hold this "
						+ "line whole however much it charges; what the golden gives is the "
						+ "right border's position, and so whether Word's content-preferred "
						+ "width is the line's advance plus the two margins, or that plus "
						+ "the border. "
						+ prose(1, i + 4)).after(240).add();
				d.add(measureTable("T" + table, sentence, eighths[i], 0, true, false));
				d.para("after T" + table + ". " + prose(1, i + 5)).before(240).add();
				table++;
			}
			return d.pkg();
		}));

		/*
		 * J27 against E37, which the ledger calls exact opposites, so neither may be
		 * implemented before Word answers both.
		 *
		 *   - J27 (a corpus document, a corpus document): Word paints NO label
		 *     for a w:pStyle-linked level at ilvl 0 and still uses the level's indent for
		 *     the text.  Verified glyph by glyph: Word's heading is "Entity ed EOS
		 *     Solutions" at x=85.0 with no number, and 85.0 - 56.7 = 28.35pt = the level's
		 *     w:ind w:left 567, while the paragraph's style says w:ind w:left 0
		 *     w:firstLine 0, which we honoured, painting a "1" at 56.7.  Its ilvl 1
		 *     matches us exactly, so whatever it is is specific to the linked ilvl 0.
		 *     9838 has two w:num sharing one abstractNum, which the ledger names as a
		 *     likely trigger.
		 *   - E37 (a corpus document): the paragraph style's own w:ind - which arrives
		 *     through w:basedOn, on the same style that holds the w:numPr - beats the
		 *     level's, and Word does paint the label.  Word's bullet is at 46.8 with its
		 *     continuation at 58.1 (the style's 227tw hanging indent); we render 64.8 /
		 *     82.8 from the level's 720/360.
		 *
		 * Three numbering definitions, each with its own recognisable level-0 indent so
		 * the golden says which one Word used:
		 *
		 *   numId 20 - level 0 carries w:pStyle "NumLinked" and w:ind left 567 hanging 567
		 *   numId 21 - no w:pStyle link on any level; w:ind left 720 hanging 360
		 *   numId 22 - level 0 carries w:pStyle "NumUnused", a style which exists but
		 *              which no paragraph uses; w:ind left 1080 hanging 540
		 *   numId 23 - a second w:num over abstractNum 20, so that abstract definition is
		 *              shared by two instances (9838's shape)
		 *
		 * Each case is one paragraph long enough to wrap, so the golden shows both where
		 * the label sits and where the second line starts, and each is introduced by a
		 * prose paragraph naming it.
		 */
		PROBES.add(new Probe("numbering-label-ilvl0",
				"a numbering definition linked to a paragraph style against direct w:numPr: "
				+ "with and without the paragraph's own w:ind, with and without w:ilvl, a "
				+ "style whose w:ind and w:numPr arrive through w:basedOn, a style stating "
				+ "w:ind left 0 firstLine 0, a level whose w:pStyle names a style the "
				+ "paragraph does not use, two w:num sharing one abstractNum, and w:numId 0 "
				+ "on a numbered style", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"20\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, "NumLinked", 567, 567)
					+ Doc.decimalLevel(1, null, 1134, 567)
					+ "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"21\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, null, 720, 360)
					+ Doc.decimalLevel(1, null, 1440, 360)
					+ "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"22\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, "NumUnused", 1080, 540)
					+ Doc.decimalLevel(1, null, 2160, 540)
					+ "</w:abstractNum>"
					+ "<w:num w:numId=\"20\"><w:abstractNumId w:val=\"20\"/></w:num>"
					+ "<w:num w:numId=\"21\"><w:abstractNumId w:val=\"21\"/></w:num>"
					+ "<w:num w:numId=\"22\"><w:abstractNumId w:val=\"22\"/></w:num>"
					+ "<w:num w:numId=\"23\"><w:abstractNumId w:val=\"20\"/></w:num>");

			// the numbered style: w:numPr naming numId 20 and NO w:ilvl, which is the
			// shape Word writes for a style linked to a list
			d.addParagraphStyle("NumLinked", "Normal", ppr -> ppr.setNumPr(numPr(20)));
			// J27's shape: the same, and the style states w:ind left 0 firstLine 0, which
			// is what Word ignored in favour of the level's 567
			d.addParagraphStyle("NumLinkedInd0", "Normal", ppr -> {
				ppr.setNumPr(numPr(20));
				PPrBase.Ind ind = Doc.F.createPPrBaseInd();
				ind.setLeft(BigInteger.ZERO);
				ind.setFirstLine(BigInteger.ZERO);
				ppr.setInd(ind);
			});
			// E37's shape: a base style holding BOTH the w:numPr and a w:ind of 227/227,
			// and the style the paragraph actually uses derived from it
			d.addParagraphStyle("NumBase", "Normal", ppr -> {
				ppr.setNumPr(numPr(21));
				PPrBase.Ind ind = Doc.F.createPPrBaseInd();
				ind.setLeft(BigInteger.valueOf(227));
				ind.setHanging(BigInteger.valueOf(227));
				ppr.setInd(ind);
			});
			d.addParagraphStyle("NumDerived", "NumBase", ppr -> { });
			// a plain style for the direct-numPr cases, and the style numId 22's level 0
			// links to but nothing uses
			d.addParagraphStyle("NumPlain", "Normal", ppr -> { });
			d.addParagraphStyle("NumUnused", "Normal", ppr -> { });

			String tail = " This paragraph is long enough to wrap, so the golden shows where "
					+ "its second line starts as well as where its first one does. " + prose(1);
			int n = 0;

			String[][] cases = {
				{ "w:pStyle NumLinked, whose w:numPr names numId 20 with no w:ilvl; the "
					+ "paragraph carries no w:numPr and no w:ind of its own. The level's "
					+ "indent is 567 left, 567 hanging" },
				{ "the same style, and a direct w:numPr naming numId 20 with w:ilvl 0" },
				{ "the same style, and a direct w:numPr naming numId 20 with NO w:ilvl "
					+ "at all" },
				{ "the same style, and the paragraph's own w:ind left 1440 hanging 360, "
					+ "against the level's 567/567" },
				{ "the same style, a direct w:numPr with w:ilvl 0, and the paragraph's "
					+ "own w:ind left 1440 hanging 360" },
				{ "w:pStyle NumLinkedInd0: the same numbered style, but the STYLE states "
					+ "w:ind left 0 firstLine 0. This is J27's shape, where Word ignored "
					+ "the style's indent, used the level's 567, and painted no label" },
				{ "w:pStyle NumDerived, based on NumBase, which holds both the w:numPr "
					+ "(numId 21, whose level 0 is not style-linked) and w:ind left 227 "
					+ "hanging 227. This is E37's shape, where Word used the style's "
					+ "indent rather than the level's 720/360" },
				{ "an unnumbered style and a direct w:numPr naming numId 21, whose levels "
					+ "carry no w:pStyle link at all, with w:ilvl 0" },
				{ "the same, with the paragraph's own w:ind left 1440 hanging 360" },
				{ "an unnumbered style and a direct w:numPr naming numId 22, whose level 0 "
					+ "carries a w:pStyle link to NumUnused - a style which exists but "
					+ "which this paragraph does not use" },
				{ "w:pStyle NumLinked and a direct w:numPr naming numId 23, a second w:num "
					+ "over the same abstractNum 20 the style's own numId 20 names, so one "
					+ "abstract definition is shared by two instances" },
				{ "w:pStyle NumLinked with a direct w:numPr naming w:numId 0 and no "
					+ "w:ilvl, which is how Word switches a numbered style's numbering off" },
				{ "the same, with w:ilvl 0 written alongside the w:numId 0" },
				{ "w:pStyle NumLinked, no direct w:numPr, and the paragraph's own w:ind "
					+ "left 0 hanging 0 - an indent which overrides the level's without "
					+ "moving anything" },
			};
			for (String[] c : cases) {
				n++;
				d.para("N" + n + ": " + c[0] + ". " + prose(1, n))
						.before(n == 1 ? 0 : 240).after(120).add();
				Doc.Para p = d.para("N" + n + "." + tail).inheritSpacing();
				switch (n) {
					case 1: p.style("NumLinked"); break;
					case 2: p.style("NumLinked").numPr(20, 0); break;
					case 3: p.style("NumLinked").numPr(20, null); break;
					case 4: p.style("NumLinked").indent(1440, 0, 360); break;
					case 5: p.style("NumLinked").numPr(20, 0).indent(1440, 0, 360); break;
					case 6: p.style("NumLinkedInd0"); break;
					case 7: p.style("NumDerived"); break;
					case 8: p.style("NumPlain").numPr(21, 0); break;
					case 9: p.style("NumPlain").numPr(21, 0).indent(1440, 0, 360); break;
					case 10: p.style("NumPlain").numPr(22, 0); break;
					case 11: p.style("NumLinked").numPr(23, 0); break;
					case 12: p.style("NumLinked").numPr(0, null); break;
					case 13: p.style("NumLinked").numPr(0, 0); break;
					default: p.style("NumLinked").indent(0, 0, 0); break;
				}
				p.add();
			}
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		/*
		 * CR-014's probe set (docs/developer/change-requests/CR-014-list-numbering-model.md,
		 * "Are the comments accurate?").  Each probe prints labels only - one short
		 * paragraph per item - so the golden's text layer is the answer.  numId 1 is
		 * left alone (Doc.listItem's default); these use 10 and up.
		 */
		PROBES.add(new Probe("numbering-shared-abstract",
				"two w:num over one w:abstractNum with no overrides, three items each, "
				+ "interleaved A A B B A B: one sequence 1-6 in document order if the counter "
				+ "belongs to the abstract list, 1 2 1 2 3 3 if to the w:num", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(abstractDecimal(10) + num(10, 10) + num(11, 10));
			d.para("w:num 10 and w:num 11 both name abstractNum 10; the items below are "
					+ "in the order A A B B A B.").after(120).add();
			int[] order = { 10, 10, 11, 11, 10, 11 };
			for (int numId : order) {
				d.para("item of list " + (numId == 10 ? "A (w:num 10)" : "B (w:num 11)")).numPr(numId, 0).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-numstylelink-separate",
				"a numbering style ProbeList (w:num 20 over abstractNum 20, whose w:styleLink "
				+ "names it) and abstractNum 21 carrying w:numStyleLink to it, used through w:num "
				+ "21: three items of 20, three of 21, three of 20 again - Y 1 2 3, X 1 2 3, Y 4 5 6 "
				+ "if the numStyleLink list counts separately, 1-9 if it is the same list", () -> {
			Doc d = Doc.create(15);
			d.addNumberingStyle("ProbeList", 20);
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"20\"><w:multiLevelType w:val=\"multilevel\"/>"
					+ "<w:styleLink w:val=\"ProbeList\"/>"
					+ Doc.decimalLevel(0, null, 720, 360) + Doc.decimalLevel(1, null, 1440, 360)
					+ "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"21\"><w:multiLevelType w:val=\"multilevel\"/>"
					+ "<w:numStyleLink w:val=\"ProbeList\"/>"
					+ "</w:abstractNum>"
					+ num(20, 20) + num(21, 21));
			d.para("abstractNum 20 is the numbering style's own list (w:styleLink ProbeList, "
					+ "w:num 20); abstractNum 21 has only a w:numStyleLink to that style "
					+ "(w:num 21).").after(120).add();
			for (int k = 1; k <= 3; k++) d.para("item, w:num 20 (Y)").numPr(20, 0).add();
			for (int k = 1; k <= 3; k++) d.para("item, w:num 21 (X, via numStyleLink)").numPr(21, 0).add();
			for (int k = 1; k <= 3; k++) d.para("item, w:num 20 again (Y)").numPr(20, 0).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-override-rpr",
				"label run properties from a w:lvlOverride: abstract level 0 with no w:rPr and "
				+ "w:num 30's override level carrying w:b + w:sz 36 (bold 18pt label, 12pt text?); "
				+ "then abstract level 0 with w:rPr w:i and the same override (bold italic = merged, "
				+ "bold only = the override replaces the abstract's rPr)", () -> {
			Doc d = Doc.create(15);
			String overrideLvl = "<w:lvlOverride w:ilvl=\"0\"><w:lvl w:ilvl=\"0\">"
					+ "<w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/>"
					+ "<w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr>"
					+ "<w:rPr><w:b/><w:sz w:val=\"36\"/></w:rPr>"
					+ "</w:lvl></w:lvlOverride>";
			d.numberingXml(
					abstractDecimal(30)
					+ "<w:abstractNum w:abstractNumId=\"31\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
					+ "<w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr><w:rPr><w:i/></w:rPr></w:lvl>"
					+ "</w:abstractNum>"
					+ "<w:num w:numId=\"30\"><w:abstractNumId w:val=\"30\"/>" + overrideLvl + "</w:num>"
					+ "<w:num w:numId=\"31\"><w:abstractNumId w:val=\"31\"/>" + overrideLvl + "</w:num>");
			d.para("w:num 30: abstract level 0 has no w:rPr; the override level says w:b and "
					+ "w:sz 36. The text runs are regular 12pt.").after(120).add();
			for (int k = 1; k <= 3; k++) d.para("regular text, w:num 30").numPr(30, 0).add();
			d.para("w:num 31: abstract level 0 says w:i; the override level says w:b and "
					+ "w:sz 36.").before(240).after(120).add();
			for (int k = 1; k <= 3; k++) d.para("regular text, w:num 31").numPr(31, 0).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-level-pstyle-in-ppr",
				"a level whose w:pPr carries a w:pStyle (LevelStyle) but which has no w:lvl/w:pStyle: "
				+ "used by direct w:numPr from a paragraph of OtherStyle (is the label painted, and "
				+ "indented by the level?), then by a LevelStyle paragraph with no w:numPr (does the "
				+ "w:pPr/w:pStyle link the style to the list?); a plain level as the control", () -> {
			Doc d = Doc.create(15);
			d.addParagraphStyle("LevelStyle", "Normal", ppr -> { });
			d.addParagraphStyle("OtherStyle", "Normal", ppr -> { });
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"40\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
					+ "<w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:pStyle w:val=\"LevelStyle\"/><w:ind w:left=\"1080\" w:hanging=\"540\"/></w:pPr></w:lvl>"
					+ "</w:abstractNum>"
					+ abstractDecimal(41)
					+ num(40, 40) + num(41, 41));
			d.para("abstractNum 40's level 0 has w:pPr/w:pStyle LevelStyle and w:ind left 1080 "
					+ "hanging 540, and no w:lvl/w:pStyle; abstractNum 41 is plain (720/360).")
					.style("OtherStyle").after(120).add();
			for (int k = 1; k <= 3; k++) d.para("OtherStyle, direct w:numPr 40").style("OtherStyle").numPr(40, 0).add();
			d.para("LevelStyle paragraphs with no w:numPr:").style("OtherStyle").before(240).after(120).add();
			for (int k = 1; k <= 3; k++) d.para("LevelStyle, no w:numPr").style("LevelStyle").add();
			d.para("Control: OtherStyle with direct w:numPr 41.").style("OtherStyle").before(240).after(120).add();
			for (int k = 1; k <= 3; k++) d.para("OtherStyle, direct w:numPr 41").style("OtherStyle").numPr(41, 0).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-level-vs-style-indent",
				"a style-linked level stating only w:hanging 360 with the style stating only w:left "
				+ "1440 (IndStyleA), then the reverse (IndStyleB): the label and text x positions say "
				+ "whether the level's w:ind and the style's combine attribute by attribute or one "
				+ "replaces the other as a block; the second item of each wraps", () -> {
			Doc d = Doc.create(15);
			d.addParagraphStyle("IndStyleA", "Normal", ppr -> {
				ppr.setNumPr(numPr(50));
				PPrBase.Ind ind = Doc.F.createPPrBaseInd();
				ind.setLeft(BigInteger.valueOf(1440));
				ppr.setInd(ind);
			});
			d.addParagraphStyle("IndStyleB", "Normal", ppr -> {
				ppr.setNumPr(numPr(51));
				PPrBase.Ind ind = Doc.F.createPPrBaseInd();
				ind.setHanging(BigInteger.valueOf(360));
				ppr.setInd(ind);
			});
			d.addParagraphStyle("IndPlain", "Normal", ppr -> { });
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"50\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
					+ "<w:pStyle w:val=\"IndStyleA\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:hanging=\"360\"/></w:pPr></w:lvl>"
					+ "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"51\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
					+ "<w:pStyle w:val=\"IndStyleB\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"1440\"/></w:pPr></w:lvl>"
					+ "</w:abstractNum>"
					+ num(50, 50) + num(51, 51));
			String wrap = "This item is long enough to wrap onto a second line, so the golden "
					+ "shows the continuation indent as well as the label and first-line positions.";
			d.para("IndStyleA: the level says w:hanging 360 only; the style says w:left 1440 only.")
					.style("IndPlain").after(120).add();
			d.para("IndStyleA item").style("IndStyleA").add();
			d.para(wrap).style("IndStyleA").add();
			d.para("IndStyleA item").style("IndStyleA").add();
			d.para("IndStyleB: the level says w:left 1440 only; the style says w:hanging 360 only.")
					.style("IndPlain").before(240).after(120).add();
			d.para("IndStyleB item").style("IndStyleB").add();
			d.para(wrap).style("IndStyleB").add();
			d.para("IndStyleB item").style("IndStyleB").add();
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-default-style-numbered",
				"the w:default=1 paragraph style carries w:numPr (w:num 60): three paragraphs "
				+ "with no w:pStyle at all - are they numbered? - and a control paragraph of a "
				+ "style based on nothing", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(abstractDecimal(60) + num(60, 60));
			org.docx4j.wml.Style normal = d.mdp().getStyleDefinitionsPart().getDefaultParagraphStyle();
			if (normal.getPPr() == null) normal.setPPr(Doc.F.createPPr());
			normal.getPPr().setNumPr(numPr(60));
			d.addParagraphStyle("Unlinked", null, ppr -> { });
			d.para("The default paragraph style (" + normal.getStyleId() + ") carries w:numPr 60. "
					+ "The next three paragraphs have no w:pStyle; this one and the last use "
					+ "Unlinked, a style based on nothing.").style("Unlinked").after(120).add();
			for (int k = 1; k <= 3; k++) d.para("no w:pStyle").add();
			d.para("Unlinked control").style("Unlinked").before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-stories",
				"one w:num (70) numbering three items in each story: body, default header, "
				+ "default footer, two footnotes, an endnote, a comment, a text box, then three "
				+ "more body items - which stories restart at 1, and does the body continue "
				+ "past the notes? (the comment's labels are visible only in Word, not the PDF)", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(abstractDecimal(70) + num(70, 70));
			d.para("Every numbered paragraph in this document uses w:num 70.").after(120).add();
			for (int k = 1; k <= 3; k++) d.para("body item").numPr(70, 0).add();
			d.para("Two footnotes")
					.run(d.footnoteRef(items(d, "footnote one item")))
					.run(Doc.run(" and", SERIF, 24, null))
					.run(d.footnoteRef(items(d, "footnote two item")))
					.before(240).add();
			d.para("An endnote").run(d.endnoteRef(items(d, "endnote item"))).add();
			d.para("A comment").run(d.commentRef(items(d, "comment item"))).add();
			d.para("A text box: ").run(d.textBox(5000, 1800, items(d, "text box item"))).add();
			for (int k = 1; k <= 3; k++) d.para("body item after the notes").numPr(70, 0).add();
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, items(d, "header item"));
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, items(d, "footer item"));
			d.finishFootnotes();
			d.finishEndnotes();
			d.finishComments();
			return d.pkg();
		}));

		PROBES.add(new Probe("numbering-lvlrestart",
				"w:lvlRestart on level 2 of a three-level list: w:val 0 in list A (never restarts) "
				+ "and w:val 1 in list B; each list walks the levels 0 1 2 2 1 2 0 2, labels "
				+ "%1. / %1.%2. / %1.%2.%3.", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(restartAbstract(80, 0) + restartAbstract(81, 1) + num(80, 80) + num(81, 81));
			int[] walk = { 0, 1, 2, 2, 1, 2, 0, 2 };
			d.para("List A (w:num 80): level 2 carries w:lvlRestart w:val 0.").after(120).add();
			for (int ilvl : walk) d.para("list A, level " + ilvl).numPr(80, ilvl).add();
			d.para("List B (w:num 81): level 2 carries w:lvlRestart w:val 1.").before(240).after(120).add();
			for (int ilvl : walk) d.para("list B, level " + ilvl).numPr(81, ilvl).add();
			return d.pkg();
		}));

		/*
		 * Is it right that a level linked to one paragraph style (w:lvl/w:pStyle) numbers no
		 * paragraph of another style carrying the same w:numPr?  numbering-label-ilvl0 says
		 * so for one case only, a second style with no w:ilvl and a w:ind of its own, so this
		 * probe takes the rule apart (Jason, 2026-10-18; CR-046 phase 3, WD REQ-510).  Every
		 * label names its list, level and counter, so the golden's text layer is the answer:
		 * abstractNum 100 is list A, level 0 linked to LinkA, level 1 linked to nothing,
		 * level 2 linked to LinkL2, level 3 to LinkL3 (labels A0-n .. A3-n); abstractNum 102
		 * is list C, linked to nothing (C0-n).  w:num 100 and 101 are both on abstractNum 100;
		 * w:num 102 on 102.  A LinkA paragraph follows each case, so its counter says whether
		 * the case was counted.  No paragraph or style states a w:ind.
		 */
		PROBES.add(new Probe("numbering-linked-level-other-style",
				"list A's level 0 is linked (w:lvl/w:pStyle) to LinkA, level 1 to nothing, levels 2 and "
				+ "3 to LinkL2 and LinkL3; list C to nothing.  Does a style other than LinkA carrying "
				+ "list A's w:numPr get a label: with no w:ilvl, with w:ilvl 0, before LinkA's first "
				+ "use, through a second w:num, at the unlinked level 1; does one based on LinkA; does "
				+ "a style named by level 2 or 3 but whose w:numPr says level 0 (or none) take that "
				+ "level; does direct w:numPr apply; is an unlabelled paragraph counted (the next LinkA "
				+ "label says); control: two styles sharing list C", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(linkedAbstract(100, "A", "LinkA", null, "LinkL2", "LinkL3")
					+ linkedAbstract(102, "C", null, null, null, null)
					+ num(100, 100) + num(101, 100) + num(102, 102));
			d.addParagraphStyle("LinkA", "Normal", ppr -> ppr.setNumPr(numPrOf(100, null)));
			d.addParagraphStyle("OtherNoIlvl", "Normal", ppr -> ppr.setNumPr(numPrOf(100, null)));
			d.addParagraphStyle("OtherIlvl0", "Normal", ppr -> ppr.setNumPr(numPrOf(100, 0)));
			d.addParagraphStyle("OtherIlvl1", "Normal", ppr -> ppr.setNumPr(numPrOf(100, 1)));
			d.addParagraphStyle("DerivedA", "LinkA", ppr -> { });
			d.addParagraphStyle("OtherInst", "Normal", ppr -> ppr.setNumPr(numPrOf(101, null)));
			d.addParagraphStyle("LinkL2", "Normal", ppr -> ppr.setNumPr(numPrOf(100, 0)));
			d.addParagraphStyle("LinkL3", "Normal", ppr -> ppr.setNumPr(numPrOf(100, null)));
			d.addParagraphStyle("FirstC", "Normal", ppr -> ppr.setNumPr(numPrOf(102, null)));
			d.addParagraphStyle("SecondC", "Normal", ppr -> ppr.setNumPr(numPrOf(102, null)));
			d.addParagraphStyle("Plain", "Normal", ppr -> { });

			d.para("Labels: A0-n is list A level 0 (linked to LinkA), A1-n level 1 (unlinked), "
					+ "A2-n level 2 (LinkL2), A3-n level 3 (LinkL3); C0-n list C (unlinked).")
					.style("Plain").after(120).add();
			String[][] cases = {
				{ "OtherNoIlvl", "OtherNoIlvl (w:num 100, no ilvl), before any LinkA" },
				{ "LinkA", "LinkA" },
				{ "OtherNoIlvl", "OtherNoIlvl (w:num 100, no ilvl)" },
				{ "LinkA", "LinkA" },
				{ "OtherIlvl0", "OtherIlvl0 (w:num 100, ilvl 0)" },
				{ "LinkA", "LinkA" },
				{ "OtherIlvl1", "OtherIlvl1 (w:num 100, ilvl 1, level 1 unlinked)" },
				{ "LinkA", "LinkA" },
				{ "DerivedA", "DerivedA (based on LinkA, no w:numPr of its own)" },
				{ "LinkA", "LinkA" },
				{ "OtherInst", "OtherInst (w:num 101, a second w:num on list A)" },
				{ "LinkA", "LinkA" },
				{ "LinkL2", "LinkL2 (w:num 100, ilvl 0; level 2 names it)" },
				{ "LinkA", "LinkA" },
				{ "LinkL3", "LinkL3 (w:num 100, no ilvl; level 3 names it)" },
				{ "LinkA", "LinkA" },
				{ "Plain", "Plain, direct w:numPr 100 ilvl 0" },
				{ "OtherNoIlvl", "OtherNoIlvl, direct w:numPr 100 ilvl 0" },
				{ "OtherNoIlvl", "OtherNoIlvl, direct w:numPr 100, no ilvl" },
				{ "LinkA", "LinkA" },
				{ "FirstC", "FirstC (w:num 102, no ilvl)" },
				{ "SecondC", "SecondC (w:num 102, no ilvl)" },
				{ "FirstC", "FirstC (w:num 102, no ilvl)" },
				{ "LinkA", "LinkA" },
			};
			for (String[] c : cases) {
				Doc.Para p = d.para(c[1]).style(c[0]);
				if (c[1].contains("direct w:numPr 100 ilvl 0")) p.numPr(100, 0);
				else if (c[1].contains("direct w:numPr 100, no ilvl")) p.numPr(100, null);
				p.add();
			}
			return d.pkg();
		}));

		/*
		 * numbering-linked-level-other-style's answer (Word 2026-10-18): a level belongs to one
		 * paragraph style.  Word wrote w:pStyle FirstC into list C's unlinked level 0, took
		 * w:numPr out of SecondC, and gave SecondC's paragraph no label and no count.  Which
		 * style claims a level that names none?  FirstC was first in styles.xml, first in the
		 * document and first by name, so here each list puts its two styles in a different
		 * order (styles.xml order is the order they are added):
		 *
		 *   list D: styles.xml DZebra, DAlpha; the document uses DAlpha first
		 *   list E: styles.xml EAlpha, EZebra; the document uses EZebra first
		 *   list F: styles.xml FZebra, FAlpha; the document uses FZebra first
		 *
		 * so the owners read off the labels are, for (D, E, F): first by name (Alpha, Alpha,
		 * Alpha); first in styles.xml (Zebra, Alpha, Zebra); last in styles.xml (Alpha, Zebra,
		 * Alpha); first used (Alpha, Zebra, Zebra); last used (Zebra, Alpha, Alpha).  List G's
		 * first style in styles.xml and by name is used by no paragraph.  List H's HDerived is
		 * based on HBase and carries the same w:numPr itself.  List I's second style holds a
		 * paragraph that wraps, so the golden shows whether a style that lost the level keeps
		 * the level's indent (left 720 hanging 720: second line at 36pt) as the resave says.
		 * List J is Jason's case: level 0 linked to JLinked, and two styles, OtherIlvl1 and
		 * OtherIlvl1B, each carrying w:ilvl 1 of it, level 1 naming no style (styles.xml and
		 * name order OtherIlvl1 first; the document uses OtherIlvl1B first, and no level 0
		 * paragraph comes between them, so level 1's counter runs on if both are numbered).
		 */
		PROBES.add(new Probe("numbering-unlinked-level-claim",
				"two paragraph styles carry one list whose levels name no style (w:lvl/w:pStyle "
				+ "absent): which style does Word give the level to - first or last by name, in "
				+ "styles.xml or in the document (lists D, E, F order their styles differently), a "
				+ "style no paragraph uses (G), a style based on the other one (H) - and does the "
				+ "other style's paragraph keep the level's indent (I, a wrapping paragraph); J: two "
				+ "styles carrying w:ilvl 1 of a list whose level 0 is linked to a third", () -> {
			Doc d = Doc.create(15);
			StringBuilder nx = new StringBuilder();
			String[] lists = { "D", "E", "F", "G", "H", "I" };
			for (int k = 0; k < lists.length; k++) nx.append(linkedAbstract(110 + k, lists[k], new String[1]));
			// list J (Jason's case): level 0 linked to JLinked, level 1 to nothing
			nx.append(linkedAbstract(116, "J", "JLinked", null));
			for (int k = 0; k <= lists.length; k++) nx.append(num(110 + k, 110 + k));
			d.numberingXml(nx.toString());
			String[][] styles = {
				{ "DZebra", "110" }, { "DAlpha", "110" },
				{ "EAlpha", "111" }, { "EZebra", "111" },
				{ "FZebra", "112" }, { "FAlpha", "112" },
				{ "GAlphaUnused", "113" }, { "GZebra", "113" },
				{ "HBase", "114" }, { "HDerived", "114" },
				{ "IOwner", "115" }, { "IOther", "115" },
				{ "JLinked", "116" }, { "OtherIlvl1", "116", "1" }, { "OtherIlvl1B", "116", "1" },
			};
			for (String[] s : styles) {
				int numId = Integer.parseInt(s[1]);
				Integer ilvl = s.length > 2 ? Integer.valueOf(s[2]) : null;
				d.addParagraphStyle(s[0], s[0].equals("HDerived") ? "HBase" : "Normal",
						ppr -> ppr.setNumPr(numPrOf(numId, ilvl)));
			}
			d.addParagraphStyle("Plain", "Normal", ppr -> { });

			d.para("Labels: D0-n is list D, E0-n list E, and so on; each list's two styles carry "
					+ "its w:numPr with no w:ilvl, and none of its levels names a style.")
					.style("Plain").after(120).add();
			String[] order = {
				"DAlpha", "DZebra", "DAlpha", "DZebra",
				"EZebra", "EAlpha", "EZebra", "EAlpha",
				"FZebra", "FAlpha", "FZebra", "FAlpha",
				"GZebra", "GZebra",
				"HBase", "HDerived", "HBase", "HDerived",
				"IOwner", "IOther", "IOwner",
				"JLinked", "OtherIlvl1B", "OtherIlvl1", "OtherIlvl1B", "OtherIlvl1",
			};
			for (String s : order) {
				String text = s;
				if (s.equals("HDerived")) text += " (based on HBase, the same w:numPr)";
				if (s.startsWith("OtherIlvl1")) text += " (w:num 116, ilvl 1; level 1 names no style)";
				if (s.equals("GZebra")) text += " (GAlphaUnused, first in styles.xml, is used by no paragraph)";
				if (s.equals("IOther")) text += ". This paragraph is long enough to wrap, so the golden "
						+ "shows where its second line starts: at the margin, or at 36pt, the level's indent.";
				d.para(text).style(s).add();
			}
			return d.pkg();
		}));

		/*
		 * Jason, 2026-10-18: a level belongs to one paragraph style - but a level of what?  In
		 * numbering-linked-level-other-style a style using its own w:num over list A's
		 * abstractNum (OtherInst) lost the label to LinkA, whose w:pStyle the abstract level
		 * carries.  Two cases left: a level that names no style, carried by two styles through
		 * two w:num on one abstractNum (list K: KFirst on w:num 120, KSecond on 121, both over
		 * abstractNum 120); and the same where the second w:num overrides the level with a
		 * w:lvl of its own (list L: LFirst on w:num 122, LSecond on 123, whose w:lvlOverride
		 * replaces level 0 with labels M0-n).  If the owner is per abstract level, the second
		 * style's paragraphs are unlabelled; if per w:num, both styles number (sharing one
		 * counter, as CR-014 P1 has two w:num share one, or not).  An M label says the
		 * override level is drawn.
		 */
		PROBES.add(new Probe("numbering-shared-abstract-styles",
				"two styles each with its own w:num over one abstractNum, at a level naming no style: "
				+ "list K plain w:num 120 and 121; list L w:num 122 and 123, 123 overriding level 0 with "
				+ "a w:lvl of its own (labels M0-n) - is the second style's paragraph labelled, and on "
				+ "which counter?", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(linkedAbstract(120, "K", new String[1])
					+ linkedAbstract(122, "L", new String[1])
					+ num(120, 120) + num(121, 120) + num(122, 122)
					+ "<w:num w:numId=\"123\"><w:abstractNumId w:val=\"122\"/>"
					+ "<w:lvlOverride w:ilvl=\"0\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/>"
					+ "<w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"M0-%1\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"720\" w:hanging=\"720\"/></w:pPr></w:lvl></w:lvlOverride></w:num>");
			d.addParagraphStyle("KFirst", "Normal", ppr -> ppr.setNumPr(numPrOf(120, null)));
			d.addParagraphStyle("KSecond", "Normal", ppr -> ppr.setNumPr(numPrOf(121, null)));
			d.addParagraphStyle("LFirst", "Normal", ppr -> ppr.setNumPr(numPrOf(122, null)));
			d.addParagraphStyle("LSecond", "Normal", ppr -> ppr.setNumPr(numPrOf(123, null)));
			d.addParagraphStyle("Plain", "Normal", ppr -> { });

			d.para("Labels: K0-n is list K (abstractNum 120, through w:num 120 or 121); L0-n is list L "
					+ "(abstractNum 122, through w:num 122); M0-n is w:num 123's overriding level 0 on list L.")
					.style("Plain").after(120).add();
			String[][] cases = {
				{ "KFirst", "KFirst (w:num 120)" }, { "KSecond", "KSecond (w:num 121, same abstractNum)" },
				{ "KFirst", "KFirst (w:num 120)" }, { "KSecond", "KSecond (w:num 121, same abstractNum)" },
				{ "LFirst", "LFirst (w:num 122)" }, { "LSecond", "LSecond (w:num 123, overriding level 0)" },
				{ "LFirst", "LFirst (w:num 122)" }, { "LSecond", "LSecond (w:num 123, overriding level 0)" },
			};
			for (String[] c : cases) d.para(c[1]).style(c[0]).add();
			return d.pkg();
		}));

		/*
		 * CR-015's probe set (docs/developer/change-requests/CR-015-property-resolution.md,
		 * "Are the comments accurate?").  Style resolution: unless a case says otherwise the
		 * runs carry no w:rPr of their own and the paragraphs no direct w:spacing, so what a
		 * paragraph inherits is the whole answer; the case letters are in the text.
		 */
		PROBES.add(new Probe("styles-default-pstyle",
				"docDefaults Carlito 11pt; Normal (the w:default=1 paragraph style) w:rPr Liberation "
				+ "Serif 14pt; style H Liberation Sans 20pt; character style S w:b only.  (a) no "
				+ "w:pStyle, run without w:rPr; (b) w:pStyle Normal; (c) no w:pStyle, run with w:b "
				+ "only; (d) w:pStyle names a style that does not exist; (e) H, run w:rStyle S; "
				+ "(f) H, run w:rStyle DefaultParagraphFont; (g) H, run without w:rPr - does Normal's "
				+ "14pt Serif reach (a), (c) and (d), and H's 20pt Sans reach (e) and (f)?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			Doc.font(SERIF, 28).accept(styleRPr(d, "Normal"));
			d.addParagraphStyle("H", "Normal", ppr -> { }, Doc.font(SANS, 40));
			addCharacterStyle(d, "S", Doc::bold);
			stylesPara(d, null, "(a) no w:pStyle, a run with no w:rPr. " + prose(2, 1));
			stylesPara(d, "Normal", "(b) w:pStyle Normal, a run with no w:rPr. " + prose(2, 2));
			d.para().noLabel().inheritSpacing().bareText("(c) no w:pStyle, a run with w:b only: ")
					.run(bareRun("bold " + prose(2, 3), Doc::bold)).add();
			stylesPara(d, "Missing", "(d) w:pStyle Missing, no such style. " + prose(2, 4));
			d.para().noLabel().inheritSpacing().style("H").bareText("(e) H, a run with w:rStyle S: ")
					.run(bareRun("styled " + prose(2, 5), rStyle("S"))).add();
			d.para().noLabel().inheritSpacing().style("H")
					.bareText("(f) H, a run with w:rStyle DefaultParagraphFont: ")
					.run(bareRun("styled " + prose(2, 6), rStyle("DefaultParagraphFont"))).add();
			stylesPara(d, "H", "(g) H, a run with no w:rPr. " + prose(2, 7));
			return d.pkg();
		}));

		PROBES.add(new Probe("styles-linerule",
				"style X states w:spacing w:line 480 w:lineRule exact (24pt lines).  Paragraphs in X: "
				+ "(a) no direct w:spacing; (b) direct w:spacing stating only w:after 0; (c) direct "
				+ "w:spacing stating only w:line 240 - does (b) keep the exact 24pt pitch (the lineRule "
				+ "is inherited) and does (c) go to single auto (a w:line without a w:lineRule means "
				+ "auto)?", () -> {
			Doc d = Doc.create(15);
			d.addParagraphStyle("X", "Normal", ppr -> {
				PPrBase.Spacing sp = Doc.F.createPPrBaseSpacing();
				sp.setLine(BigInteger.valueOf(480));
				sp.setLineRule(STLineSpacingRule.EXACT);
				ppr.setSpacing(sp);
			});
			stylesPara(d, "X", "(a) X, no direct w:spacing. " + prose(4, 1));
			PPrBase.Spacing after0 = Doc.F.createPPrBaseSpacing();
			after0.setAfter(BigInteger.ZERO);
			stylesPara(d, "X", "(b) X, direct w:spacing w:after 0 only. " + prose(4, 2)).getPPr().setSpacing(after0);
			PPrBase.Spacing line240 = Doc.F.createPPrBaseSpacing();
			line240.setLine(BigInteger.valueOf(240));
			stylesPara(d, "X", "(c) X, direct w:spacing w:line 240 only. " + prose(4, 3)).getPPr().setSpacing(line240);
			return d.pkg();
		}));

		PROBES.add(new Probe("styles-numpr-ilvl-only",
				"a two-level list (w:num 90: %1. at 720/360, %1.%2. at 1440/360); style L carries "
				+ "w:numPr numId 90 ilvl 0; L2 is based on L and carries a w:numPr of w:ilvl 1 only.  "
				+ "(a) L; (b) L with a direct w:numPr of w:ilvl 1 only; (c) L with a direct w:numPr of "
				+ "w:numId 90 only; (d) L2; (e) L with a direct w:numPr of both (numId 90, ilvl 1), the "
				+ "control - do (b) and (d) take level 1 (x.y.) and does (c) stay at level 0?", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(twoLevelAbstract(90) + num(90, 90));
			d.addParagraphStyle("L", "Normal", ppr -> ppr.setNumPr(numPrOf(90, 0)));
			d.addParagraphStyle("L2", "L", ppr -> ppr.setNumPr(numPrOf(null, 1)));
			d.para("Style L numbers with w:num 90 at level 0; L2, based on L, states w:ilvl 1 only.")
					.after(120).add();
			stylesPara(d, "L", "(a) L");
			stylesPara(d, "L", "(b) L, direct w:numPr of w:ilvl 1 only").getPPr().setNumPr(numPrOf(null, 1));
			stylesPara(d, "L", "(c) L, direct w:numPr of w:numId 90 only").getPPr().setNumPr(numPrOf(90, null));
			stylesPara(d, "L2", "(d) L2");
			stylesPara(d, "L", "(e) L, direct w:numPr numId 90 ilvl 1 (control)").getPPr().setNumPr(numPrOf(90, 1));
			return d.pkg();
		}));

		PROBES.add(new Probe("styles-table-default",
				"the w:default=1 table style (TableNormal) given w:tblCellMar left 300 (15pt) instead "
				+ "of 108.  Three one-row tables: (a) no w:tblStyle; (b) w:tblStyle Custom, a table style "
				+ "with no w:basedOn and no cell margins; (c) w:tblStyle Grid2, based on TableNormal - "
				+ "where does each first cell's text start: margin + 15pt (Table Normal applies), + 5.4pt "
				+ "(Word's built-in default), or + 0?", () -> {
			Doc d = Doc.create(15);
			org.docx4j.wml.Style tn = d.mdp().getStyleDefinitionsPart().getDefaultTableStyle();
			tn.getTblPr().getTblCellMar().getLeft().setW(BigInteger.valueOf(300));
			addTableStyle(d, "Custom", null);
			addTableStyle(d, "Grid2", tn.getStyleId());
			d.para("(a) no w:tblStyle").after(120).add();
			d.add(new Doc.Table(4000, 4000).row(SERIF, 24, false, "a1 first cell", "a2").build());
			d.para("(b) w:tblStyle Custom, no w:basedOn").before(240).after(120).add();
			Tbl b = new Doc.Table(4000, 4000).row(SERIF, 24, false, "b1 first cell", "b2").build();
			tableStyle(b, "Custom");
			d.add(b);
			d.para("(c) w:tblStyle Grid2, based on " + tn.getStyleId()).before(240).after(120).add();
			Tbl c = new Doc.Table(4000, 4000).row(SERIF, 24, false, "c1 first cell", "c2").build();
			tableStyle(c, "Grid2");
			d.add(c);
			return d.pkg();
		}));

		PROBES.add(new Probe("styles-no-size-anywhere",
				"no w:sz anywhere: docDefaults state w:rFonts Carlito but no w:sz, Normal has no "
				+ "w:rPr.  (a) a paragraph whose run has no w:rPr; then the same text in explicit "
				+ "(b) 10pt, (c) 11pt and (d) 12pt runs - which of them does (a) match (docx4j assumes "
				+ "10pt)?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			org.docx4j.wml.RPr dd = d.mdp().getStyleDefinitionsPart().getJaxbElement()
					.getDocDefaults().getRPrDefault().getRPr();
			dd.setSz(null);
			dd.setSzCs(null);
			stylesPara(d, null, "(a) no size anywhere. " + prose(3, 1));
			d.para().noLabel().inheritSpacing().run("(b) explicit 10pt. " + prose(3, 1), CARLITO, 20, null).add();
			d.para().noLabel().inheritSpacing().run("(c) explicit 11pt. " + prose(3, 1), CARLITO, 22, null).add();
			d.para().noLabel().inheritSpacing().run("(d) explicit 12pt. " + prose(3, 1), CARLITO, 24, null).add();
			return d.pkg();
		}));


		/*
		 * CR-030's probe set (docs/developer/change-requests/CR-030-table-conditions-in-the-resolver.md,
		 * section 5).  What a table style gives the paragraphs of its table: the runs in the
		 * cells carry no w:rPr and the paragraphs no direct w:spacing, so a cell's text shows what
		 * the styles give it and nothing else; the case letters are in the text.  Every table has
		 * direct single borders and w:tblLook 0620 (first row on, everything else off), so the
		 * first row is the only region a condition can name.
		 */
		PROBES.add(new Probe("tables-normal-table-text",
				"the w:default=1 table style, named Normal Table, given w:rPr Liberation Sans 20pt and "
				+ "w:pPr w:spacing w:after 600 (30pt); docDefaults Liberation Serif 12pt.  Three tables, "
				+ "two paragraphs per cell: (a) no w:tblStyle; (b) w:tblStyle Grid2, based on the default "
				+ "table style; (c) w:tblStyle Custom, no w:basedOn - is any cell's text 20pt Sans, and "
				+ "are its paragraphs 30pt apart (does Word apply the document's Normal Table text "
				+ "properties)?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			org.docx4j.wml.Style tn = d.mdp().getStyleDefinitionsPart().getDefaultTableStyle();
			styleName(tn, "Normal Table");
			Doc.font(SANS, 40).accept(rPrOf(tn));
			pPrOf(tn).setSpacing(spacingAfter(600));
			addTableStyle(d, "Grid2", tn.getStyleId());
			addTableStyle(d, "Custom", null);
			String[] cases = { "(a) no w:tblStyle", "(b) w:tblStyle Grid2, based on " + tn.getStyleId(),
					"(c) w:tblStyle Custom, no w:basedOn" };
			String[] styles = { null, "Grid2", "Custom" };
			for (int k = 0; k < 3; k++) {
				d.para(cases[k]).before(k == 0 ? 0 : 240).after(120).add();
				Tbl t = tablesProbeTable(styles[k], 1, 4500, 4500);
				String letter = cases[k].substring(0, 3);
				cellAdd(t, 0, 0, tablesPara(d, null, letter + " first paragraph"),
						tablesPara(d, null, letter + " second paragraph"));
				cellAdd(t, 0, 1, tablesPara(d, null, letter + " other cell"));
				d.add(t);
			}
			stylesPara(d, null, "(d) a body paragraph after the tables, the 12pt Serif control");
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-named-normal-table",
				"which table style Word ignores, by name or by being the default: the w:default=1 table "
				+ "style renamed My Default, and a second table style OtherNormal (not the default) named "
				+ "Normal Table; both give w:rPr Liberation Sans 20pt; docDefaults Liberation Serif 12pt.  "
				+ "Tables: (a) w:tblStyle OtherNormal; (b) no w:tblStyle; (c) w:tblStyle Grid2, based on "
				+ "the default - which cells are 20pt Sans?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			org.docx4j.wml.Style tn = d.mdp().getStyleDefinitionsPart().getDefaultTableStyle();
			styleName(tn, "My Default");
			Doc.font(SANS, 40).accept(rPrOf(tn));
			addTableStyle(d, "OtherNormal", null);
			org.docx4j.wml.Style other = d.mdp().getStyleDefinitionsPart().getStyleById("OtherNormal");
			styleName(other, "Normal Table");
			Doc.font(SANS, 40).accept(rPrOf(other));
			addTableStyle(d, "Grid2", tn.getStyleId());
			String[] cases = { "(a) w:tblStyle OtherNormal, named Normal Table, not the default",
					"(b) no w:tblStyle: the default table style, named My Default",
					"(c) w:tblStyle Grid2, based on the default table style" };
			String[] styles = { "OtherNormal", null, "Grid2" };
			for (int k = 0; k < 3; k++) {
				d.para(cases[k]).before(k == 0 ? 0 : 240).after(120).add();
				Tbl t = tablesProbeTable(styles[k], 1, 4500, 4500);
				String letter = cases[k].substring(0, 3);
				cellAdd(t, 0, 0, tablesPara(d, null, letter + " cell text"));
				cellAdd(t, 0, 1, tablesPara(d, null, letter + " other cell"));
				d.add(t);
			}
			stylesPara(d, null, "(d) a body paragraph after the tables, the 12pt Serif control");
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-textbox-in-cell",
				"a table style giving the whole table w:sz 32 (16pt) and its firstRow condition w:b; "
				+ "docDefaults Liberation Serif 12pt.  Header row: (a) cell text, (b) a text box anchored "
				+ "in the cell (mc:AlternateContent, wps and VML alike); body row: (c) cell text, (d) a "
				+ "text box; after the table (e) a text box, the control - is the text inside (b) and (d) "
				+ "16pt, bold, or 12pt regular like (e)?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			addTableStyle(d, "ProbeBox", null);
			org.docx4j.wml.Style box = d.mdp().getStyleDefinitionsPart().getStyleById("ProbeBox");
			Doc.font(SERIF, 32).accept(rPrOf(box));
			addTableStyleCondition(d, "ProbeBox", org.docx4j.wml.STTblStyleOverrideType.FIRST_ROW, Doc::bold);
			Tbl t = tablesProbeTable("ProbeBox", 2, 9000);
			cellAdd(t, 0, 0, tablesPara(d, null, "(a) header row cell text"),
					boxPara(d, "(b) the box anchored here: ", "(b) text in a box in the header row"));
			cellAdd(t, 1, 0, tablesPara(d, null, "(c) body row cell text"),
					boxPara(d, "(d) the box anchored here: ", "(d) text in a box in a body row"));
			d.add(t);
			d.add(boxPara(d, "(e) the box anchored here, outside the table: ", "(e) text in a box outside any table"));
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-numbered-in-cell",
				"paragraph style ProbeListNumber numbers through its own w:numPr (w:num 95, no w:ilvl), "
				+ "and level 0 of w:num 95 names it back with w:pStyle, as Word's built-in List Number "
				+ "does.  (a), (b) in the body; (c) header row and (d) body row of a table whose style "
				+ "makes the first row bold; (e), (f) in the body; (g) in a table naming no style; (h) in "
				+ "the body - are (c) and (d) numbered, and is (h) 8. (docx4j 17.3.0: (c) and (d) "
				+ "unnumbered, (h) 6.)?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			d.numberingXml("<w:abstractNum w:abstractNumId=\"95\"><w:multiLevelType w:val=\"singleLevel\"/>"
					+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>"
					+ "<w:pStyle w:val=\"ProbeListNumber\"/><w:lvlText w:val=\"%1.\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr></w:lvl></w:abstractNum>"
					+ num(95, 95));
			d.addParagraphStyle("ProbeListNumber", "Normal", ppr -> ppr.setNumPr(numPrOf(95, null)));
			addTableStyle(d, "ProbeHeader", null);
			addTableStyleCondition(d, "ProbeHeader", org.docx4j.wml.STTblStyleOverrideType.FIRST_ROW, Doc::bold);
			stylesPara(d, "ProbeListNumber", "(a) body item");
			stylesPara(d, "ProbeListNumber", "(b) body item");
			Tbl t = tablesProbeTable("ProbeHeader", 2, 9000);
			cellAdd(t, 0, 0, tablesPara(d, "ProbeListNumber", "(c) item in the header row"));
			cellAdd(t, 1, 0, tablesPara(d, "ProbeListNumber", "(d) item in a body row"));
			d.add(t);
			stylesPara(d, "ProbeListNumber", "(e) body item after the table");
			stylesPara(d, "ProbeListNumber", "(f) body item");
			Tbl plain = tablesProbeTable(null, 1, 9000);
			cellAdd(plain, 0, 0, tablesPara(d, "ProbeListNumber", "(g) item in a table naming no style"));
			d.add(plain);
			stylesPara(d, "ProbeListNumber", "(h) body item, the last");
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-compat-size-jc",
				"[MS-DOCX] overrideTableStyleFontSizeAndJustification OFF; Normal states Liberation Serif "
				+ "12pt and w:jc left.  Table style ProbeCompat: whole table w:sz 18 (9pt) w:jc right; "
				+ "firstRow condition w:sz 28 (14pt) w:jc center.  Header and body row, three columns: "
				+ "(a) Normal; (b) ProbeA, based on ProbeB (w:sz 20, 10pt) based on Normal, stating no "
				+ "size; (c) ProbeC, based on Normal, stating w:sz 32 (16pt) - what size and alignment "
				+ "does each cell's text take (does the 12pt-and-left exception cover the condition, and "
				+ "the inherited (b))?", () -> compatSizeJcProbe(15, "0")));

		PROBES.add(new Probe("tables-compat-size-jc-on",
				"the same as tables-compat-size-jc with overrideTableStyleFontSizeAndJustification ON "
				+ "(ECMA-376's own order): expected (a) 12pt left, (b) 10pt left, (c) 16pt left in both "
				+ "rows", () -> compatSizeJcProbe(15, "1")));

		/*
		 * CR-030's follow-up probes (section 5.2), after Word's goldens for the six above:
		 * T6, whether Word 365 applies the [MS-DOCX] 12pt-and-left exception at all below
		 * mode 15 (and in mode 15 with the setting absent); T7, what lies under a default
		 * table style not named "Normal Table"; T8, whether a table style reaches a footnote
		 * referenced from one of its cells.
		 */
		PROBES.add(new Probe("tables-compat-size-jc-mode12",
				"tables-compat-size-jc as Word 2007 writes it: no compatibilityMode and no "
				+ "overrideTableStyleFontSizeAndJustification (no w:compatSetting at all) - does Word 365 "
				+ "apply the 12pt-and-left exception: (a) 14pt centred in the header and 9pt right in the "
				+ "body, and (b), (c) centred and right; or ECMA-376's order, everything left at 12, 10 and "
				+ "16pt?", () -> compatSizeJcProbe(null, null)));

		PROBES.add(new Probe("tables-compat-size-jc-mode14",
				"tables-compat-size-jc in compatibilityMode 14, the setting absent - the same question "
				+ "as -mode12", () -> compatSizeJcProbe(14, null)));

		PROBES.add(new Probe("tables-compat-size-jc-absent",
				"tables-compat-size-jc in compatibilityMode 15 with the setting absent rather than stated "
				+ "0 (docx4j takes absent as 0) - expected as the stated 0: ECMA-376's order", () -> compatSizeJcProbe(15, null)));

		PROBES.add(new Probe("tables-renamed-default-margins",
				"the w:default=1 table style renamed My Default and given w:tblCellMar left and right 300 "
				+ "(15pt).  Tables: (a) no w:tblStyle; (b) Grid2, based on My Default; (c) Custom, no "
				+ "w:basedOn - where does each first cell's text start: 15pt in (the default applies as "
				+ "written), 5.4pt (Word's built-in Normal Table underneath), or 0?", () -> renamedDefaultProbe(true)));

		PROBES.add(new Probe("tables-renamed-default-nomargins",
				"the same, My Default stating no w:tblCellMar at all - 0 (nothing beneath it) or 5.4pt "
				+ "(the built-in beneath it)?", () -> renamedDefaultProbe(false)));

		PROBES.add(new Probe("tables-footnote-in-cell",
				"a table style giving the whole table w:i and w:sz 32, and its firstRow condition w:b.  "
				+ "Footnotes referenced from (a) a header-row cell, (b) a body-row cell and (c) a body "
				+ "paragraph after the table; each note's run states Liberation Serif 10pt - are the three "
				+ "notes alike, upright and regular, or do (a) and (b) take the italic (and (a) the bold) "
				+ "of the cell they are referenced from?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			addTableStyle(d, "ProbeNotes", null);
			org.docx4j.wml.Style ts = d.mdp().getStyleDefinitionsPart().getStyleById("ProbeNotes");
			Doc.font(SERIF, 32).accept(rPrOf(ts));
			rPrOf(ts).setI(Doc.F.createBooleanDefaultTrue());
			addTableStyleCondition(d, "ProbeNotes", org.docx4j.wml.STTblStyleOverrideType.FIRST_ROW, Doc::bold);
			Tbl t = tablesProbeTable("ProbeNotes", 2, 9000);
			cellAdd(t, 0, 0, d.para().noLabel().inheritSpacing().bareText("(a) header-row cell, its note here")
					.run(d.footnoteRef("(a) the note referenced from the header row", SERIF, 20)).build());
			cellAdd(t, 1, 0, d.para().noLabel().inheritSpacing().bareText("(b) body-row cell, its note here")
					.run(d.footnoteRef("(b) the note referenced from a body row", SERIF, 20)).build());
			d.add(t);
			d.para().noLabel().inheritSpacing().bareText("(c) a body paragraph, its note here")
					.run(d.footnoteRef("(c) the note referenced from the body", SERIF, 20)).add();
			d.finishFootnotes();
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-banding-merged-row",
				"a table style whose band1Horz condition gives bold text and grey shading, and whose "
				+ "firstRow gives italic; w:tblLook firstRow and row banding on, no w:cnfStyle anywhere.  "
				+ "(a) Six rows, the third's every cell continuing the second's vertical merge; (b) the "
				+ "control, that row keeping one cell of its own.  In (b) rows 2, 4 and 6 are the first "
				+ "band (bold, shaded).  In (a), are rows 4 and 6 bold and shaded (the merged row counts, as "
				+ "docx4j counts it since 17.3.1), or row 5 (it does not)?  CR-030 phase 4.", () -> {
			/* Word's golden (2026-10-04) bands NO row of either table, not even the control's:
			 * its re-save writes firstRow's w:cnfStyle on row 1 and no band bit anywhere.  The
			 * style states no w:tblStyleRowBandSize (Word's own banded styles always do), so the
			 * merged-row question is asked again by tables-banding-band-size, which also asks
			 * whether that absence is the reason. */
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			addBandsProbeStyle(d, "ProbeBands", null);
			d.para("(a) row 3 continues row 2's merge in every cell").after(120).add();
			d.add(bandsProbeTable("a", "ProbeBands", true, null));
			d.para("(b) the control: row 3 keeps a cell of its own").before(240).after(120).add();
			d.add(bandsProbeTable("b", "ProbeBands", false, null));
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-banding-band-size",
				"tables-banding-merged-row's question asked again, since Word banded nothing there: "
				+ "its style states no w:tblStyleRowBandSize.  ProbeBands1 is that style stating 1; "
				+ "ProbeBands states none.  (a) ProbeBands1, row 3 continuing row 2's merge in every "
				+ "cell; (b) ProbeBands1, the control; (c) ProbeBands, the control - banded at all?; (d) "
				+ "ProbeBands with the table's own w:tblStyleRowBandSize 1, the control - is the table's "
				+ "enough?  Banded rows are bold and shaded; the first row italic.  In (b) rows 2, 4 "
				+ "and 6 are the first band; in (a), rows 4 and 6 (the merged row counts) or row 5?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			addBandsProbeStyle(d, "ProbeBands1", Integer.valueOf(1));
			addBandsProbeStyle(d, "ProbeBands", null);
			d.para("(a) ProbeBands1 (band size 1): row 3 continues row 2's merge in every cell").after(120).add();
			d.add(bandsProbeTable("a", "ProbeBands1", true, null));
			d.para("(b) ProbeBands1: the control").before(240).after(120).add();
			d.add(bandsProbeTable("b", "ProbeBands1", false, null));
			d.para("(c) ProbeBands (no band size): the control").before(240).after(120).add();
			d.add(bandsProbeTable("c", "ProbeBands", false, null));
			d.para("(d) ProbeBands, the table stating band size 1: the control").before(240).after(120).add();
			d.add(bandsProbeTable("d", "ProbeBands", false, Integer.valueOf(1)));
			return d.pkg();
		}));

		PROBES.add(new Probe("tables-banding-col-band-size",
				"tables-banding-band-size's question for the columns: does a style stating no "
				+ "w:tblStyleColBandSize band its columns?  band1Vert gives bold text and grey shading, "
				+ "firstCol italic; w:tblLook first column and column banding on, nothing else.  Six "
				+ "columns, two rows.  (a) ProbeColBands1, the style stating 1; (b) ProbeColBands, "
				+ "stating none; (c) ProbeColBands with the table's own w:tblStyleColBandSize 1.  In (a) "
				+ "columns 2, 4 and 6 are the first band - and in (b)?  CR-030 D11.", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			addBandProbeStyle(d, "ProbeColBands1", org.docx4j.wml.STTblStyleOverrideType.FIRST_COL,
					org.docx4j.wml.STTblStyleOverrideType.BAND_1_VERT, null, Integer.valueOf(1));
			addBandProbeStyle(d, "ProbeColBands", org.docx4j.wml.STTblStyleOverrideType.FIRST_COL,
					org.docx4j.wml.STTblStyleOverrideType.BAND_1_VERT, null, null);
			d.para("(a) ProbeColBands1 (column band size 1)").after(120).add();
			d.add(colBandsProbeTable("a", "ProbeColBands1", null));
			d.para("(b) ProbeColBands (no column band size)").before(240).after(120).add();
			d.add(colBandsProbeTable("b", "ProbeColBands", null));
			d.para("(c) ProbeColBands, the table stating column band size 1").before(240).after(120).add();
			d.add(colBandsProbeTable("c", "ProbeColBands", Integer.valueOf(1)));
			return d.pkg();
		}));

		// ------------------------------------------------------------- CR-001 batch 50
		//                                   ledger7's three questions for one Word run:
		//                                   rows split in cells, text box insets, and
		//                                   the justified compression decision

		/*
		 * table-rowsplit-3 (ledger7 section 3 item 1).  On corpus document 11657, at
		 * compatibility mode 11, Word breaks the page inside two- and three-line cell
		 * paragraphs, 1+1 and 1+2, which widow control forbids.  The document sets nothing
		 * to allow it: no w:cantSplit, no w:keepLines, and no w:widowControl anywhere in
		 * the package, which Word reads as on (32 corpus documents write w:val="0" to turn
		 * it off).  probes47's table-rowsplit (mode 15, one three-line paragraph per row)
		 * never divided a row.  So one of these holds:
		 *   - Word does not apply widow control inside a table cell at mode 11;
		 *   - it does not apply it at all below some mode;
		 *   - one of 11657's Word 2003 compatibility flags switches it off.
		 * The mode is a document property, so this is five documents: modes 11, 12, 14
		 * and 15, and mode 11 again with 11657's fifteen w:compat flags.
		 *
		 * Each document has sixteen variants, each on a page of its own (its first filler
		 * paragraph is w:pageBreakBefore).  Every line in them is an exact 14pt line, and
		 * the tables have no borders and no top or bottom cell margin, so a row is exactly
		 * its lines and the page bottom (A4, 1in margins: a 697.9pt body) can be put
		 * where wanted.  Fillers and a spacer line bring the table's top to where the page
		 * bottom falls half way through line 2 of the third three-line row (the "1"
		 * variants: one line of that row fits) or half way through its line 3 (the "2"
		 * variants: two fit).  A row is a tag cell ("C1 r3"), a cell whose paragraph
		 * wraps to two lines, and a cell whose paragraph wraps to three, every break at
		 * least 3pt from the measure either way.
		 *
		 *   A  w:widowControl absent everywhere (11657's shape)
		 *   B  w:widowControl w:val="false" on every cell paragraph
		 *   C  w:widowControl, on, on every cell paragraph
		 *   D  A with w:cantSplit on every row
		 *   E  A with w:keepLines on every cell paragraph
		 *   F  A in 11657's row shape: a repeated header row (w:tblHeader), every cell
		 *      w:vAlign bottom, and the tag cell's text in two one-line paragraphs
		 *   G  no table: a body paragraph of two lines (G1, one fits) or three (G2, one
		 *      fits; G3, two fit), w:widowControl absent
		 *   H  G1 with w:widowControl on
		 *
		 * Read off each golden: which page each line of the straddling row or paragraph
		 * lands on (1+1, 1+2, 2+1, or the whole row moved).
		 */
		PROBES.add(rowSplit3Probe(11, false));
		PROBES.add(rowSplit3Probe(11, true));
		PROBES.add(rowSplit3Probe(12, false));
		PROBES.add(rowSplit3Probe(14, false));
		PROBES.add(rowSplit3Probe(15, false));

		/*
		 * keeplines-first-row (4083's C.3, 4 November 2026).  Word moves C.3, a keepNext question heading, and the whole
		 * first row of the table after it to the next page, where docx4j sets the heading and the row's first line at the
		 * page's foot.  keepnext-table-first-row (mode 15) showed that the heading's keepNext alone does not do it: Word
		 * divides a splittable first row there as docx4j does.  4083 is mode 12; every one of its paragraphs is w:keepLines
		 * (its Normal style), and the row's cells are keepNext question paragraphs of two lines made by w:br.  Below mode
		 * 15 docx4j takes a cell paragraph's keep-together off (splitCellParagraphsBelowMode15), because table-rowsplit-3
		 * saw Word divide rows whose cell paragraphs were w:keepLines at modes 11, 12 and 14: a table's third row, its
		 * lines wrapped, no keepNext anywhere.  Which of 4083's differences keeps its row whole?  Each case from a new page,
		 * every line an exact 14pt, a row of two cells each a two-line paragraph (both made the same way, its properties
		 * on both; as in 4083, where all five cells run to a second line: docx4j's renderer will not break a row after a
		 * step at which a keepNext cell ends), then a one-line row; the page's foot leaves room for one line of the
		 * straddling row:
		 *   C1  4083's shape: heading keepNext; the cells keepNext and keepLines; the two lines by w:br
		 *   C2  C1, the cells keepLines only          C3  C1, the cells keepNext only
		 *   C4  C1, the cells neither                  C5  C1 without the heading's keepNext
		 *   C6  C1 with the two lines wrapped
		 *   C7  no heading: the table's first row straddles, its cells keepLines, the lines wrapped (table-rowsplit-3's
		 *       E, but the first row)
		 *   C8  C7 with the lines by w:br
		 *   C9  C2 with a one-line first row: the straddling row is the second
		 * At mode 12 (4083's) and mode 15.  Read off: which page each case's heading and each line of its rows land on.
		 */
		PROBES.add(keepLinesFirstRowProbe(12));
		PROBES.add(keepLinesFirstRowProbe(15));
		PROBES.add(autospacingAfterTableProbe(12));
		PROBES.add(autospacingAfterTableProbe(15));
		PROBES.add(floatFootEmptiesProbe());
		PROBES.add(floatFootEdgesProbe(12));
		PROBES.add(floatFootEdgesProbe(15));
		PROBES.add(formCheckBoxProbe(12));
		PROBES.add(formCheckBoxProbe(15));
		PROBES.add(floatingTableXProbe(12));
		PROBES.add(floatingTableXProbe(14));
		PROBES.add(floatingTableXProbe(15));
		PROBES.add(numberingOffStyleIndProbe(12));
		PROBES.add(numberingOffStyleIndProbe(15));
		PROBES.add(tabTrailingNarrowCellProbe(12));
		PROBES.add(tabTrailingNarrowCellProbe(15));
		PROBES.add(floatingTableXSpecProbe(12));
		PROBES.add(floatingTableXSpecProbe(15));
		PROBES.add(boxPageTopProbe(12));
		PROBES.add(boxPageTopProbe(15));
		PROBES.add(boxFloatEdgeProbe(12));
		PROBES.add(boxFloatEdgeProbe(15));

		/*
		 * pbdr-group (4083, 4 November 2026): which adjacent bordered paragraphs Word draws in one box.  docx4j's
		 * Containerization grouped them by the top and bottom borders' w:val alone until 17.3.6, which groups them by every
		 * border setting and by the indents: 4083's three question paragraphs, one style's top border, are three boxes in
		 * Word where the right indent (114 against 57) or the border's w:space (3 against 1) differs.  The right indent and
		 * w:space are seen there; the rest of the rule is not.  Ten pairs, each two paragraphs with a 0.5pt box on all four
		 * sides, 1pt off the text, the second differing from the first in one property: G1 nothing; G2 the right indent
		 * (18pt); G3 the left indent (18pt); G4 a hanging indent (both left 18pt); G5 a first-line indent; G6 the border's
		 * width (1.5pt); G7 its w:space (4pt); G8 its colour; G9 the second's space-before (12pt); G10 another paragraph
		 * style (BoxA, BoxB: both Normal's, nothing set).  Read off: one box round the pair, or two.
		 */
		PROBES.add(new Probe("pbdr-group",
				"pairs of adjacent paragraphs with a 0.5pt box on all four sides, the second differing in one property: G1 "
				+ "none; G2 right indent; G3 left indent; G4 hanging indent; G5 first-line indent; G6 border width; G7 "
				+ "border w:space; G8 border colour; G9 space-before; G10 paragraph style; mode 15.  Read whether Word draws "
				+ "one box round each pair or two", () -> {
			Doc d = Doc.create(15);
			d.addParagraphStyle("BoxA", "Normal", ppr -> { });
			d.addParagraphStyle("BoxB", "Normal", ppr -> { });
			String[] what = { null, "nothing differs", "the right indent", "the left indent", "a hanging indent",
					"a first-line indent", "the border's width", "the border's space", "the border's colour",
					"the space before", "the paragraph style" };
			for (int g = 1; g <= 10; g++) {
				d.para("G" + g + ": the second paragraph differs in " + what[g]).before(240).after(120).add();
				for (int k = 0; k < 2; k++) {
					boolean second = k == 1;
					Doc.Para p = d.para("G" + g + (second ? " second" : " first") + " paragraph, " + prose(1, g + k))
							.before(g == 9 && second ? 240 : 0).after(0).borders(4, 1);
					if (g == 2) p.indent(0, 0, 0);
					if (g == 3) p.indent(second ? 360 : 0, 0, 0);
					if (g == 4) p.indent(360, 0, second ? 360 : 0);
					if (g == 5) p.indent(0, second ? 360 : 0, 0);
					if (g == 10) p.style(second ? "BoxB" : "BoxA");
					P built = p.build();
					PPrBase.PBdr bdr = built.getPPr().getPBdr();
					if (g == 2 && second) built.getPPr().getInd().setRight(BigInteger.valueOf(360));
					if (second && (g == 6 || g == 7 || g == 8)) {
						for (org.docx4j.wml.CTBorder b : new org.docx4j.wml.CTBorder[] { bdr.getTop(), bdr.getLeft(), bdr.getBottom(), bdr.getRight() }) {
							if (g == 6) b.setSz(BigInteger.valueOf(12));
							if (g == 7) b.setSpace(BigInteger.valueOf(4));
							if (g == 8) b.setColor("C50059");
						}
					}
					d.add(built);
				}
			}
			return d.pkg();
		}));

		/*
		 * textbox-inset-stroke-list (ledger7 section 3 item 2).  Two readings, from four
		 * corpus documents, both about where a text box's text area starts:
		 *   - Word insets a VML box's text by half its stroke: text origins Word minus
		 *     ours +0.42pt and +0.41 at VML's default 0.75pt stroke (5123, 4994), and
		 *     +1.38 at strokeweight 3pt (7046), whose measure is 3pt narrower in Word;
		 *   - a list paragraph in a box loses the box's inset in our render: the list's
		 *     start-indent replaces the container's 7.2pt where Word adds the two (5123,
		 *     7046, 6614: labels 7.2pt to 8.8pt left of Word's).
		 * Neither is settled for strokes the corpus does not have, for a box whose inset
		 * is 0 or not the default, or for a DrawingML box, whose a:ln may or may not be
		 * charged the same way.
		 *
		 * Twelve boxes, four to a page, every one 240 x 340pt, positioned against the
		 * page (50pt or 305pt from its left edge, 70pt or 450pt from its top), unfilled,
		 * each holding the same six paragraphs in Liberation Serif 12pt:
		 *   1. a one-line heading naming the box;
		 *   2. a justified paragraph (its lines' x0 and x1 give the text area);
		 *   3. a list item at w:ind left 360 hanging 360;
		 *   4. a list item at left 720 hanging 360;
		 *   5. a plain paragraph at w:ind left 720, the control for 4;
		 *   6. a right-aligned one-word line.
		 * The boxes:
		 *   - S0, S1, S2, S3, S6: VML v:shape text boxes (the four corpus documents' own
		 *     shape, type #_x0000_t202), default inset, stroked="f" / no stroke
		 *     attributes (VML's default 0.75pt) / strokeweight .5pt (5123's) / 3pt
		 *     (7046's) / 6pt;
		 *   - I0, I3: inset="0,0,0,0" at the default stroke and at 3pt;
		 *   - IW: inset 14.4pt,7.2pt,14.4pt,7.2pt at 3pt;
		 *   - D0, D1, D3, D6: DrawingML wps text boxes (mc:AlternateContent with a VML
		 *     fallback of the same stroke, as Word writes them), default insets, a:ln
		 *     with a:noFill, and w 9525 (0.75pt), 38100 (3pt) and 76200 (6pt).
		 * Read off the golden, per box: the heading's x0 and baseline against the box's
		 * edge, the justified lines' x1, the list labels' x and their text's x, and the
		 * plain indented paragraph's x.
		 */
		PROBES.add(new Probe("textbox-inset-stroke-list",
				"twelve unfilled 240 x 340pt text boxes, four to a page, each holding a heading, a "
				+ "justified paragraph, list items at w:ind 360/360 and 720/360, a plain paragraph "
				+ "at left 720 and a right-aligned word, Liberation Serif 12pt.  VML v:shape "
				+ "(type 202) boxes stroked=\"f\", with no stroke attributes (0.75pt), and at "
				+ "strokeweight .5, 3 and 6pt; inset 0 at the default stroke and at 3pt; inset "
				+ "14.4/7.2pt at 3pt; DrawingML wps boxes with a:ln noFill, 0.75, 3 and 6pt.  "
				+ "Read where each box's text starts and ends: is half the stroke charged, and "
				+ "does a list's indent add to the box's inset?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			d.numberingXml("<w:abstractNum w:abstractNumId=\"30\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, null, 360, 360) + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"31\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, null, 720, 360) + "</w:abstractNum>"
					+ num(30, 30) + num(31, 31));
			String[][] boxes = {
				// tag, kind, stroke (VML attributes, or a:ln w in EMU), inset, what
				{ "S0", "vml", "stroked=\"f\"", null, "VML, stroked f" },
				{ "S1", "vml", "", null, "VML, default stroke" },
				{ "S2", "vml", "strokeweight=\".5pt\"", null, "VML, stroke .5pt" },
				{ "S3", "vml", "strokeweight=\"3pt\"", null, "VML, stroke 3pt" },
				{ "S6", "vml", "strokeweight=\"6pt\"", null, "VML, stroke 6pt" },
				{ "I0", "vml", "", "0,0,0,0", "VML, inset 0" },
				{ "I3", "vml", "strokeweight=\"3pt\"", "0,0,0,0", "VML, inset 0, stroke 3pt" },
				{ "IW", "vml", "strokeweight=\"3pt\"", "14.4pt,7.2pt,14.4pt,7.2pt",
						"VML, inset 14.4/7.2, 3pt" },
				{ "D0", "dml", null, null, "DrawingML, no line" },
				{ "D1", "dml", "9525", null, "DrawingML, line 0.75pt" },
				{ "D3", "dml", "38100", null, "DrawingML, line 3pt" },
				{ "D6", "dml", "76200", null, "DrawingML, line 6pt" },
			};
			int[][] at = { { 50, 70 }, { 305, 70 }, { 50, 450 }, { 305, 450 } };
			for (int page = 0; page < 3; page++) {
				StringBuilder runs = new StringBuilder();
				for (int i = 0; i < 4; i++) {
					String[] b = boxes[4 * page + i];
					int n = 4 * page + i + 1;
					String content = insetBoxContent(d, b[0], b[4]);
					runs.append("vml".equals(b[1])
							? "<w:r><w:pict>" + (n == 1 ? Corpus.SHAPETYPE_202 : "")
									+ vmlInsetBox(n, at[i][0], at[i][1], b[2], b[3], content) + "</w:pict></w:r>"
							: wpsInsetBox(n, at[i][0], at[i][1], b[2], content));
				}
				// the anchor paragraph holds the boxes and no text, which would print under the first
				d.add((P) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(
						"<w:p " + Corpus.BOX_NAMESPACES + "><w:pPr>" + (page > 0 ? "<w:pageBreakBefore/>" : "")
						+ "</w:pPr>" + runs + "</w:p>")));
			}
			return d.pkg();
		}));

		/*
		 * justified-compression-decision (ledger7 section 3 item 7).  When does Word
		 * compress a justified line's spaces to bring the next word up, rather than
		 * stretch them to leave it down?  Say bringing it up needs every space c short of
		 * the face's own space, and leaving it stretches every space by s (both as
		 * fractions of that space).  Eight measured (c, s) pairs from 1035, 2580 and 6083,
		 * and three from section 4.2:
		 *   - Word compressed at (2.4, 22), (3.1, 18.2), (5.8, 18.8) and (10, 32) per cent;
		 *   - it refused at (20.4, 40.4), (21.3, 35), (23.7, 28.6), (32, 87), (22.5, 38.5),
		 *     (15.1, 16.1) and (13.3, 12.8).
		 * Two rules fit all eleven: c <= s/2, or a flat cap near 12%.  batch 44's
		 * justification-crossover brought a word up at c = 19.9% when its alternative was
		 * stretched over 200%, which a flat 12% cap does not allow.  docx4j's rule (c <=
		 * 24% and s >= 30%) gets seven of the eight wrong, and on 1035's numbered first
		 * lines it compresses 31%, beyond its own cap.
		 *
		 * So this is a grid: c of 3, 6, 9, 12, 15, 18, 21 and 24 per cent against s of 8,
		 * 16, 24, 32, 48 and 80, in three faces at 12pt:
		 *   - Carlito (C), the Calibri clone of 2580;
		 *   - Liberation Sans (S), the Arial clone of 1035;
		 *   - Liberation Serif (T), the Times clone of 6083.
		 * 12pt is 50/300 inch, so Word's 1/300-inch size grid (11pt drawn as 11.04)
		 * changes no advance.
		 *
		 * Each case is a two-line w:jc="both" paragraph on a 468pt measure (US Letter,
		 * 1in margins), w:suppressAutoHyphens, under a small marker line that states it.
		 * Its first line is k + 1 words with k spaces, measured off the installed faces
		 * with Doc.advancePoints; the line's last word and the next word are built letter
		 * by letter, with no f anywhere, so nothing ligates.  c depends only on k, s and
		 * the next word, so k is picked (between 6 and 36, the next word about three
		 * spaces wide) as the one whose buildable next word lands nearest; the first line
		 * is built a point short and the paragraph's w:ind w:right takes up the rest, so
		 * s is exact to a twip.  Built, c is within 0.3% of the grid in 152 of the 159
		 * cases and 0.8% in all; the marker states what was built.
		 *
		 * Two further series:
		 *   - K: (9, 20), (12, 25) and (15, 32) in Carlito at k = 12, 20 and 32, which
		 *     says whether the rule is per space or per line;
		 *   - L: 1035's numbered shape in Liberation Sans (w:ind left 567 hanging 567, a
		 *     label, a tab, the text from 28.35pt), which is where docx4j went past its
		 *     cap.
		 * Read off each case: did the next word come up onto line 1?
		 */
		PROBES.add(new Probe("justified-compression-decision",
				"when Word compresses a justified line's spaces to bring the next word up: "
				+ "two-line w:jc=\"both\" paragraphs on a 468pt measure, each built so that "
				+ "bringing its next word up needs every space compressed by c and leaving it "
				+ "stretches them by s (fractions of the face's own space).  c 3..24% by 3 "
				+ "against s 8, 16, 24, 32, 48 and 80%, in Carlito, Liberation Sans and "
				+ "Liberation Serif 12pt; three (c, s) pairs at k = 12, 20 and 32 spaces; and "
				+ "1035's numbered first line (left 567 hanging 567).  The marker above each "
				+ "case states its c, s, k and the w:ind w:right that sets s.  Read off each: "
				+ "did the next word come up?",
				() -> {
			Doc d = Doc.create(15);
			// US Letter, 1 inch margins: a measure of exactly 468.0pt
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SANS, 24);
			d.numberingXml("<w:abstractNum w:abstractNumId=\"40\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, null, 567, 567) + "</w:abstractNum>" + num(40, 40));
			int[] cs = { 3, 6, 9, 12, 15, 18, 21, 24 };
			int[] ss = { 8, 16, 24, 32, 48, 80 };
			String[][] faces = { { "C", CARLITO }, { "S", SANS }, { "T", SERIF } };
			for (String[] face : faces) {
				for (int c : cs) {
					for (int s : ss) {
						compressionCase(d, face[0], face[1], c, s, null, false);
					}
				}
			}
			int[][] perLine = { { 9, 20 }, { 12, 25 }, { 15, 32 } };
			for (int[] cs2 : perLine) {
				for (int k : new int[] { 12, 20, 32 }) {
					compressionCase(d, "K", CARLITO, cs2[0], cs2[1], k, false);
				}
			}
			int[][] labelled = { { 6, 16 }, { 9, 24 }, { 12, 32 }, { 18, 48 }, { 24, 80 }, { 32, 87 } };
			for (int[] cs2 : labelled) {
				compressionCase(d, "L", SANS, cs2[0], cs2[1], null, true);
			}
			return d.pkg();
		}));

		// ------------------------------------------------------------- CR-001 batch 51
		//                                   keeps in tables and chains, a grid wider than
		//                                   the measure, an orphan in a page-spanning cell

		/*
		 * table-keeps-compat12/14/15 (ledger7 section 3 item 4).  Batch 50 found that below
		 * compatibility mode 15 Word applies neither widow control nor w:keepLines in a table
		 * cell.  The keeps that cost 7396 and 10730 (both mode 14) are w:keepNext in cells, and
		 * table-row-keepnext was cut at mode 15 only.  So this asks the same questions per mode,
		 * one document per mode, a case to a page.
		 *   K1, K2, K5: table-row-keepnext's R1, R2 and R5 - keepNext on every paragraph of
		 *     rows one and two (K1), on the first cell's only (K2), on every paragraph of every
		 *     row with a paragraph after the table (K5) - after a filler table sized so that
		 *     one 30pt row fits at the foot of the page (K5: three rows, but not the paragraph
		 *     after them).
		 *   K7: 7396's P5a.  30 exact 30pt rows, every row w:cantSplit and the first cell's
		 *     paragraph keepNext - a 900pt chain - started about two thirds down a page.
		 *   K8: K7 without w:cantSplit.  K9: K7 without keepNext, the control.
		 * Read off the golden: on which page each row's tag ("K7 r12") lands.
		 */
		PROBES.add(tableKeepsProbe(12));
		PROBES.add(tableKeepsProbe(14));
		PROBES.add(tableKeepsProbe(15));

		/*
		 * keep-chain-overlong-compat14/15 (ledger7 item 4).  On 7396 Word moves a keepNext
		 * chain of about 2.3 pages to a fresh page and then breaks inside it, where FOP breaks
		 * it in place; docx4j bounds a keep chain at three pages (boundKeepChains).  Each case
		 * starts a page with exact 24pt fillers to two thirds down it, then a chain of
		 * three-sentence paragraphs each w:keepNext but the last:
		 *   C05, C15, C25: chains of about half a page, one and a half pages and two and a half;
		 *   C15W: C15 with widow control off (7396's style);
		 *   C15S: C15 with the keepNext on a paragraph style rather than on each paragraph.
		 * Read off: the page each chain's first paragraph lands on, and where Word breaks
		 * inside the chain.
		 */
		PROBES.add(keepChainProbe(14));
		PROBES.add(keepChainProbe(15));

		/*
		 * table-grid-over-measure (ledger7 item 3; 14924 and 13886).  Word kept an autofit
		 * grid wider than the measure, the table overhanging the right margin, where docx4j
		 * clamps it to the measure.  A grid this harness writes is recomputed by Word on open,
		 * so here the width comes from the content: three columns, each holding one
		 * unbreakable token of Liberation Serif digits (6pt each at 12pt), whose widths add up
		 * to 102%, 106% and 110% of the 451.3pt measure (A4, 1in margins, mode 14), so that
		 * Word's own autofit needs that width.  w:tblW auto and every cell auto; a full-width
		 * row of justified prose spans the three columns.  Each table has a twin stating
		 * w:tblW 100% (5000 pct).
		 * Read off: the x of each column's first glyph and the spanning row's x0 and x1.
		 */
		PROBES.add(new Probe("table-grid-over-measure",
				"autofit tables (w:tblW auto, every cell auto) whose content - one unbreakable "
				+ "token of digits per cell - adds up to 102%, 106% and 110% of the 451.3pt "
				+ "measure, each with a full-width row of justified prose spanning its three "
				+ "columns, and a twin of each stating w:tblW 100%; mode 14.  Does Word keep the "
				+ "grid wider than the measure, the table overhanging the margin?", () -> {
			Doc d = Doc.create(14);
			final int advTw = Doc.advanceTwipsCeil("0", SERIF, 24); // 120: 6pt a digit
			final int measureTw = 9026;
			for (int pct : new int[] { 102, 106, 110 }) {
				for (boolean stated : new boolean[] { false, true }) {
					String tag = "G" + pct + (stated ? "s" : "");
					d.para(tag + ": three cells whose tokens add up to " + pct + "% of the measure"
							+ (stated ? ", w:tblW 100%" : ", w:tblW auto")).before(240).after(120).add();
					// token widths 30% / 30% / 40% of pct% of the measure, less each cell's margins
					int total = measureTw * pct / 100;
					int[] share = { total * 30 / 100, total * 30 / 100, total * 40 / 100 };
					String[] tokens = new String[3];
					for (int c = 0; c < 3; c++) {
						int digits = Math.max(2, (share[c] - 216) / advTw);
						StringBuilder sb = new StringBuilder();
						for (int k = 0; k < digits; k++) sb.append((char) ('0' + (k % 10)));
						tokens[c] = sb.toString();
					}
					Doc.Table t = new Doc.Table(3000, 3000, 3026);
					if (stated) t.tableWidth(5000, "pct"); else t.autoWidth();
					t.rowOf(null, null, t.cell(tokens[0], SERIF, 24, 1, null),
							t.cell(tokens[1], SERIF, 24, 1, null), t.cell(tokens[2], SERIF, 24, 1, null));
					P spanning = d.para(tag + " spanning row. " + prose(2, pct)).noLabel()
							.jc(JcEnumeration.BOTH).build();
					org.docx4j.wml.Tc tc = t.cell("", SERIF, 24, 3, null);
					tc.getContent().clear();
					tc.getContent().add(spanning);
					t.rowOf(null, null, tc);
					d.add(t.build());
				}
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		}));

		/*
		 * widow-orphan-cell (ledger7 item 4; 7639, mode 15).  FOP leaves the one-line start of
		 * a paragraph at the foot of a page inside a cell that spans pages, where Word moves
		 * it; at mode 15 a cell keeps widow control (table-rowsplit-3), so this is about a
		 * paragraph among many in one page-spanning cell.  The widow-orphan probe's 34
		 * three-line paragraphs, inside the second cell of a one-row two-column table (1600 /
		 * 7400 twips); section 1 widow control absent, section 2 w:widowControl off.
		 * Read off: the lines of each paragraph on each side of every page boundary.
		 */
		PROBES.add(new Probe("widow-orphan-cell",
				"the widow-orphan probe's three-line paragraphs inside the second cell of a "
				+ "one-row table spanning pages: section 1 widow control absent, section 2 off; "
				+ "mode 15.  Does a paragraph's single line stay at a page foot inside the cell?",
				() -> {
			Doc d = Doc.create(15);
			for (int section = 0; section < 2; section++) {
				boolean off = section == 1;
				Doc.Table t = new Doc.Table(1600, 7400);
				P[] ps = new P[34];
				for (int i = 0; i < ps.length; i++) {
					Doc.Para p = d.para("W" + section + " " + String.format("%02d", i + 1) + ". "
							+ prose(3, i + section)).noLabel();
					if (off) p.widowControl(false);
					ps[i] = p.build();
				}
				t.rowOf(null, null, t.cell("W" + section + " tag", SERIF, 24, 1, 1600), t.cellOf(7400, null, ps));
				d.add(t.build());
				d.para("after the table of section " + (section + 1)).add();
				if (section == 0) d.endSection("nextPage", 0);
			}
			return d.pkg();
		}));

		/*
		 * table-cellspacing-pitch-compat14/15 (batch 51, corpus document 4083).  4083's form
		 * table states w:tblCellSpacing 28 twips on w:tblPr and on every w:trPr; across its
		 * date-of-birth row (one digit per cell, ~20 columns) our cells drift 1.4pt a column
		 * from Word's, and a wrap that follows pushes every row below down 11pt.  Our FO uses
		 * the separate-border model (border-separation = 2 x the spacing, each column the grid
		 * less one spacing; word-layout-rules §6.6), which table-cellspacing (2 columns, 72tw
		 * on w:tblPr only, mode 15) found right.  What differs in 4083: the spacing on the
		 * rows too, mode 14, many columns.  Six fixed 1500-twip columns, each cell a
		 * left-aligned tag and a right-aligned one, so both content edges show:
		 *   P28/P72: w:tblCellSpacing 28 / 72 on w:tblPr only;
		 *   R28/R72: on every w:trPr only;
		 *   B28/B72: on both.
		 * Read off: each cell's left tag x0 and right tag x1, i.e. Word's pitch and widths.
		 */
		PROBES.add(cellSpacingPitchProbe(14));
		PROBES.add(cellSpacingPitchProbe(15));

		/*
		 * vml-box-anchor-space-before (batch 51, M22; 4083, 9775, 7042).  A text-relative VML
		 * box (mso-position-vertical-relative:text) is placed margin-top below its anchor
		 * paragraph.  On 4083 our box text sits ~3pt low against the same row's label where
		 * the anchor paragraph has 3pt of space-before, and level where it has none: Word
		 * seems to measure from the paragraph's top BEFORE its space-before, docx4j after it.
		 * But 9775 (body, 14pt before) matches, and 7042 (cell, 12pt, a tall inline image) is
		 * 3.1pt the other way.  Each case: a paragraph of text with space-before 0, 6 or
		 * 18pt holding a 20pt-tall v:rect text box (inset 0) at margin-top 0, -1.2 or 10pt;
		 * in the body (B), and as the only paragraph of a table cell (C).
		 * Read off: the box text's baseline minus its anchor paragraph's text baseline.
		 */
		PROBES.add(new Probe("vml-box-anchor-space-before",
				"text-relative VML text boxes (mso-position-vertical-relative:text, inset 0) at "
				+ "margin-top 0, -1.2 and 10pt, anchored in paragraphs with space-before 0, 6 and "
				+ "18pt, in the body (B) and as a table cell's only paragraph (C); mode 15.  Read "
				+ "the box text's baseline minus its anchor paragraph's text baseline: is a box "
				+ "measured from the paragraph's top before or after its space-before?", () -> {
			Doc d = Doc.create(15);
			int[] befores = { 0, 120, 360 };
			String[] tops = { "0", "-1.2pt", "10pt" };
			int n = 0;
			for (int b : befores) {
				for (String top : tops) {
					String tag = "B" + (b / 20) + "m" + top.replace("pt", "").replace("-", "n").replace(".", "");
					n++;
					d.para(tag + " filler, an ordinary line before the anchor").after(0).add();
					String style = "position:absolute;margin-left:250pt;margin-top:" + top
							+ ";width:150pt;height:20pt;z-index:" + n
							+ ";mso-position-horizontal-relative:text;mso-position-vertical-relative:text";
					// 36pt after: the box (up to 10pt down, 20pt tall) clears the next case's line
					d.para(tag + " anchor").before(b).after(720).run(d.vmlRect(style, tag + " box text")).add();
				}
			}
			d.para("after the body cases").before(240).add();
			Doc.Table t = new Doc.Table(4500, 4500).fixedLayout();
			for (int b : befores) {
				for (String top : tops) {
					String tag = "C" + (b / 20) + "m" + top.replace("pt", "").replace("-", "n").replace(".", "");
					n++;
					// inside the 225pt first cell, clear of the anchor text and of the next cell
					String style = "position:absolute;margin-left:95pt;margin-top:" + top
							+ ";width:120pt;height:20pt;z-index:" + n
							+ ";mso-position-horizontal-relative:text;mso-position-vertical-relative:text";
					P anchor = d.para(tag + " anchor").noLabel().before(b).after(0)
							.run(d.vmlRect(style, tag + " box text")).build();
					t.rowOf(800, org.docx4j.wml.STHeightRule.AT_LEAST, t.cellOf(4500, null, anchor),
							t.cell(tag + " beside", SERIF, 24, 1, 4500));
				}
			}
			d.add(t.build());
			d.para("after the table").before(240).add();
			return d.pkg();
		}));

		/*
		 * vml-box-anchor-reference (4083 at b328, 4 November 2026: its check marks, VML text boxes anchored in the
		 * question headings, sit 5 to 12pt off their labels).  docx4j places a text-relative box margin-top below its
		 * anchor paragraph's top before the paragraph's space-before (vml-box-anchor-space-before, above).  What that
		 * probe did not vary, and 4083's boxes differ in: the vertical-relative left out (B.3's box) or stated as text
		 * (B.6's); a top border on the anchor (B.6's heading; docx4j wraps a bordered paragraph in a box that takes its
		 * space-before); the previous paragraph's space-after (6pt before 4083's headings), which Word may add to the
		 * anchor's 18pt space-before where FOP keeps the larger.  Body cases R{t,n}B{0,1}A{0,6}: relative text or none,
		 * no border or a 1pt top border 1pt off the text, the previous paragraph's space-after 0 or 6pt; the anchor's
		 * space-before 18pt, the box at margin-top 10pt.  Cell cases (the anchor a table cell's only paragraph) C{t,n}S{0,6}:
		 * relative text or none, space-before 0 or 6pt.  And 4083's own shape twice (E): a bold heading (18pt before, 6pt
		 * after, keepNext), its box at margin-top 43.75pt over the first cell of the table that follows (that cell's
		 * paragraph 6pt before), relative none (B.3's) and relative text with a top border (B.6's).
		 * Read off: the box text's baseline minus its anchor paragraph's text baseline; for E, minus the label's.
		 */
		PROBES.add(new Probe("vml-box-anchor-reference",
				"text-relative VML text boxes (margin-top 10pt) in paragraphs with 18pt of space-before: the "
				+ "vertical-relative stated (text) or left out, a 1pt top border or none, the previous paragraph's "
				+ "space-after 0 or 6pt (R...); as a table cell's only paragraph, space-before 0 or 6pt (C...); and 4083's "
				+ "check-mark shape (E: a heading's box at 43.75pt over the next table's first cell, relative none, then "
				+ "text with a top border); mode 15.  Read the box text's baseline minus its anchor's text baseline (E: "
				+ "minus the label's)", () -> {
			Doc d = Doc.create(15);
			int n = 0;
			for (String rel : new String[] { "t", "n" }) {
				for (int border = 0; border <= 1; border++) {
					for (int after : new int[] { 0, 120 }) {
						String tag = "R" + rel + "B" + border + "A" + (after / 20);
						n++;
						d.para(tag + " filler, the line before the anchor").before(0).after(after).add();
						String style = "position:absolute;margin-left:250pt;margin-top:10pt;width:150pt;height:20pt;z-index:" + n
								+ ";mso-position-horizontal-relative:text"
								+ ("t".equals(rel) ? ";mso-position-vertical-relative:text" : "");
						Doc.Para anchor = d.para(tag + " anchor").before(360).after(720).run(d.vmlRect(style, tag + " box text"));
						if (border == 1) anchor.topBorder(8, 1);
						anchor.add();
					}
				}
			}
			d.para("after the body cases").before(240).add();
			Doc.Table t = new Doc.Table(4500, 4500).fixedLayout();
			for (String rel : new String[] { "t", "n" }) {
				for (int before : new int[] { 0, 120 }) {
					String tag = "C" + rel + "S" + (before / 20);
					n++;
					String style = "position:absolute;margin-left:95pt;margin-top:10pt;width:120pt;height:20pt;z-index:" + n
							+ ";mso-position-horizontal-relative:text"
							+ ("t".equals(rel) ? ";mso-position-vertical-relative:text" : "");
					P anchor = d.para(tag + " anchor").noLabel().before(before).after(0)
							.run(d.vmlRect(style, tag + " box text")).build();
					t.rowOf(800, org.docx4j.wml.STHeightRule.AT_LEAST, t.cellOf(4500, null, anchor),
							t.cell(tag + " beside", SERIF, 24, 1, 4500));
				}
			}
			d.add(t.build());
			d.para("after the cell cases").before(240).add();
			for (String rel : new String[] { "n", "t" }) {
				String tag = "E" + rel;
				n++;
				d.para(tag + " filler, the paragraph before the heading").before(0).after(120).add();
				String style = "position:absolute;left:0;text-align:left;margin-left:23.4pt;margin-top:43.75pt;width:13.8pt;"
						+ "height:26.3pt;z-index:" + n + ";mso-position-horizontal-relative:text"
						+ ("t".equals(rel) ? ";mso-position-vertical-relative:text" : "");
				Doc.Para heading = d.para(tag + " heading, how was this sold to you?").before(360).after(120).keepNext()
						.run(d.vmlRect(style, "X"));
				if ("t".equals(rel)) heading.topBorder(8, 1);
				heading.add();
				Doc.Table options = new Doc.Table(600, 8400).fixedLayout();
				P box = d.para("").noLabel().before(120).after(0).build();
				P label = d.para(tag + " label, during a meeting").noLabel().before(120).after(0).build();
				options.rowOf(null, null, options.cellOf(600, null, box), options.cellOf(8400, null, label));
				d.add(options.build());
				d.para(tag + " after the options").before(240).add();
			}
			return d.pkg();
		}));

		// CR-001 batch 52 (ledger8 §5, ~/fidelity-real3/triage/ledger8.md): probes first, one Word run
		PROBES.add(pagebreakParagraphProbe(12));
		PROBES.add(pagebreakParagraphProbe(14));
		PROBES.add(pagebreakParagraphProbe(15));
		PROBES.add(folioParityProbe(false));
		PROBES.add(folioParityProbe(true));
		PROBES.add(sizeChangeBreakProbe());
		PROBES.add(sdtTagsProbe());
		PROBES.add(pctAutofitGridProbe(12));
		PROBES.add(pctAutofitGridProbe(14));
		PROBES.add(pctAutofitGridProbe(15));
		PROBES.add(cellNeighbourBorderProbe());
		PROBES.add(compressionCapProbe());
		for (String variant : new String[] { "alone", "preset", "preset-without", "none" }) {
			PROBES.add(wpJustificationProbe(variant, 14));
		}
		PROBES.add(wpJustificationProbe("alone", 15));
		PROBES.add(wpCapacityProbe(14));
		PROBES.add(wpCapacityProbe(12));
		PROBES.add(wpMeasureProbe());
		for (String v : new String[] { "last", "next", "kept", "tall" }) PROBES.add(floatEmptyAnchorProbe(v));
		for (String v : new String[] { "last", "next", "kept", "tall" }) PROBES.add(floatEmptyAnchorProbe(v, true));
		for (String v : new String[] { "keeplines", "bare" }) PROBES.add(floatAnchorKeepLinesProbe(v));
		PROBES.add(floatAnchorSpaceBeforeProbe());
		PROBES.add(compareMergedGridProbe());
		for (int mode : new int[] { 12, 14, 15 }) PROBES.add(cellSpacingAutofitWidthProbe(mode));
		PROBES.add(cellSpacingBorderlessProbe());
		PROBES.add(cantSplitAutoHeaderProbe(15));
		for (int mode : new int[] { 12, 14 }) PROBES.add(cantSplitAutoHeaderProbe(mode));
		for (int mode : new int[] { 14, 15 }) PROBES.add(cantSplitMixedHeaderProbe(mode));
		for (int mode : new int[] { 14, 15 }) PROBES.add(cantSplitTallerThanPageProbe(mode));
		for (int mode : new int[] { 14, 15 }) PROBES.add(headingBeforeTallTableProbe(mode));
		for (String spacing : new String[] { "auto480", "auto240", "exact28" }) PROBES.add(footnoteFitLineExtentProbe(spacing));
		for (int mode : new int[] { 14, 15 }) PROBES.add(rowSplitLeadingProbe(mode));
		PROBES.add(quoteBracketBreakProbe());
		PROBES.add(wrapSquarePairParagraphProbe());
		for (String shape : new String[] { "br-auto480", "br-auto360", "wrap-auto480", "wrap-auto360", "lines-auto360" })
			PROBES.add(footnoteFitInsideParagraphProbe(shape));
		PROBES.add(footnoteCitedLaterProbe());
		PROBES.add(footnoteFitTallNotesProbe());
		PROBES.add(wrapSquarePairEmptyAnchorProbe());
		PROBES.add(breakClearProbe());
		for (int mode : new int[] { 15, 14 }) PROBES.add(headerRowAtFootProbe(mode));
		PROBES.add(conflictingGridProbe());
		for (String v : touchingVariants()) PROBES.add(touchingTablesProbe(v));
		for (String g : fixedGridGroups()) PROBES.add(fixedGridProbe(g));
		for (String v : floatPageVariants()) PROBES.add(floatPageProbe(v));
		for (String v : footerFieldVariants()) PROBES.add(footerFieldProbe(v));
		for (String v : headerTableVariants()) PROBES.add(headerTableProbe(v));
		for (String v : floatSplitVariants()) PROBES.add(floatSplitProbe(v));
		for (String v : rowSplitSpaceVariants()) PROBES.add(rowSplitSpaceProbe(v));
		for (String v : commentBalloonVariants()) PROBES.add(commentBalloonProbe(v));
		for (String v : commentFootVariants()) PROBES.add(commentFootProbe(v));
		for (String v : commentStackVariants()) PROBES.add(commentStackProbe(v));
		for (String v : commentMixVariants()) PROBES.add(commentMixProbe(v));
		for (String v : commentInkVariants()) PROBES.add(commentInkProbe(v));
		for (String v : revisionMarkVariants()) PROBES.add(revisionMarkProbe(v));
		for (String v : commentAppendixVariants()) PROBES.add(commentAppendixProbe(v));
		for (String v : commentTableVariants()) PROBES.add(commentTableProbe(v));
		for (String v : commentShapeVariants()) PROBES.add(commentShapeProbe(v));
		for (String v : commentD13Variants()) PROBES.add(commentD13Probe(v));
		PROBES.add(emergencyBreakRunsProbe());
		PROBES.add(cellIndentProbe());
		for (int mode : new int[] { 12, 14, 15 }) PROBES.add(cellSpacingAutofitProbe(mode));
		PROBES.add(cantSplitTallHeaderProbe());
		PROBES.add(compressionFloorProbe());
		PROBES.add(stylerefCharacterProbe());
		// cut with -Dfidelity.showMarkup=inline into their own set (X:\fidelity\markup), not the probe set
		PROBES.add(markupFieldProbe());
		PROBES.add(markupBreakProbe());
		PROBES.add(markupTabProbe());
		PROBES.add(markupNumberingProbe(12));
		PROBES.add(markupNumberingProbe(15));
		PROBES.add(markupDeletedPropsProbe());
		PROBES.add(headerAloneReductionProbe(14));
		PROBES.add(headerAloneReductionProbe(15));
		PROBES.add(keepChainRoomProbe(14));
		PROBES.add(keepChainRoomProbe(15));
		PROBES.add(ccmpTextLayerProbe());
		PROBES.add(breakAtSpaceProbe());

		// CR-031 phase 0 (docs/developer/change-requests/CR-031-continuous-sections-paginated-as-word.md §5)
		PROBES.add(continuousMarginsProbe(15));
		PROBES.add(continuousMarginsProbe(14));
		PROBES.add(continuousMarginsAtTopProbe());
		PROBES.add(continuousRestartProbe());
		PROBES.add(continuousTitlePgProbe());
		PROBES.add(sectionBreakParagraphFootProbe());
		PROBES.add(continuousRestartEvenOddProbe(false));   // P6, the CR-031 review's finding 4
		PROBES.add(continuousRestartEvenOddProbe(true));
		PROBES.add(continuousRestartEvenOddProbe("continuous-restart-evenodd-start2", 40, 2, false));   // P7
		PROBES.add(continuousRestartEvenOddProbe("continuous-restart-evenodd-start2-mirror", 40, 2, true));
		PROBES.add(continuousRestartEvenOddProbe("continuous-restart-evenodd-oddstart", 15, 1, false));
		// CR-035 phase 0: a chart keeps its box (one Word run)
		PROBES.add(chartBoxInlineProbe());
		PROBES.add(chartBoxFloatingProbe());
		PROBES.add(chartBoxPlacesProbe());
		for (char v = 'a'; v <= 'e'; v++) PROBES.add(documentEndBreakProbe(v));   // case F (rules §3.3)
		// CR-001 batch 53 (ledger9 §5): one Word run
		PROBES.add(fontSizeGridProbe("serif", SERIF));
		PROBES.add(fontSizeGridProbe("sans", SANS));
		PROBES.add(fontSizeGridProbe("carlito", CARLITO));
		for (int mode : new int[] { 12, 14, 15 }) PROBES.add(headerEmptyParagraphCompatProbe(mode));
		PROBES.add(tableHeaderOverflowProbe(false));
		PROBES.add(tableHeaderOverflowProbe(true));
		for (char v = 'a'; v <= 'd'; v++) PROBES.add(tableNestedRowsplitProbe(v));
		PROBES.add(ommlInlineLineBoxProbe());
		for (String v : new String[] { "2", "6", "20", "heading", "break" }) PROBES.add(trailingEmptiesOverflowProbe(v));
		for (String v : new String[] { "2", "4", "6", "4-cantsplit", "4-header" }) PROBES.add(keepNextTableFirstRowProbe(v));
		PROBES.add(tableNormalStyleRprProbe(12));
		PROBES.add(tableNormalStyleRprProbe(15));
		PROBES.add(tableStyleSizeTriggerProbe('a'));   // ledger9 §9: what in TableGrid sets 1912's tables at docDefaults
		PROBES.add(tableStyleSizeTriggerProbe('b'));
		PROBES.add(vmlBoxBesideProbe(false));   // ledger9 §9 follow-ups: 10855
		PROBES.add(vmlBoxBesideProbe(true));
		PROBES.add(tableOuterBorderStackProbe());   // 9919
		PROBES.add(tableOuterBorderAtLeastProbe());
		PROBES.add(tableOuterBorderCellMarginProbe()); // 11657
		PROBES.add(actualTextClustersProbe());   // fop/CR-019: the text a reader should get per cluster
		for (String v : new String[] { "first", "middle", "none" }) PROBES.add(shadedGroupKeepsProbe(v));
		PROBES.add(listLabelLineMultiplierProbe());
		PROBES.add(lineBoxBoldRunProbe());
		for (char v = 'a'; v <= 'c'; v++) PROBES.add(sectionFinalEmptyNextPageProbe(v));
		PROBES.add(breakAtDoubleSpaceProbe());

		/*
		 * CR-016's probe set (docs/developer/change-requests/CR-016-font-selection-and-mapping.md,
		 * "Are the comments accurate?").  Font selection and mapping: which of a run's four
		 * fonts (w:ascii, w:hAnsi, w:eastAsia, w:cs) formats each character, and what Word
		 * does with a font the machine lacks.  Every case sets the same sentence, so the
		 * golden's text layer (widths, pdffonts) decides; the case letters are in the text
		 * and the runs carry no label.
		 */
		PROBES.add(new Probe("fonts-cs-off",
				"docDefaults Carlito 11pt with w:cs Courier New; character style CsOn stating w:cs.  Runs of one "
				+ "sentence: (a) w:cs (control: the cs font, Courier New); (b) w:cs w:val=0; (c) w:rStyle CsOn "
				+ "with a direct w:cs w:val=0; (d) w:rtl w:val=0; (e) w:rtl on Latin text; (f) w:cs on Arabic "
				+ "text (control) - which of (b)-(e) are set in Carlito, i.e. is a false value off?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			docDefaultsRFonts(d).setCs("Courier New");
			addCharacterStyle(d, "CsOn", csOn());
			fontsPara(d, "(a) w:cs: ", FONTS_SENTENCE, csOn());
			fontsPara(d, "(b) w:cs w:val=0: ", FONTS_SENTENCE, csOff());
			fontsPara(d, "(c) w:rStyle CsOn, direct w:cs w:val=0: ", FONTS_SENTENCE, rStyle("CsOn").andThen(csOff()));
			fontsPara(d, "(d) w:rtl w:val=0: ", FONTS_SENTENCE, rtlOff());
			fontsPara(d, "(e) w:rtl: ", FONTS_SENTENCE, rtlOn());
			fontsPara(d, "(f) w:cs, Arabic: ", ARABIC_SENTENCE, csOn());
			fontsPara(d, "(g) nothing, the control: ", FONTS_SENTENCE, null);
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-space-cjk",
				"ascii/hAnsi Carlito 12pt, eastAsia MS Gothic.  (a) '日本 語 ' repeated: does the space between "
				+ "two CJK words take the ascii font (Carlito's 0.226em space) or the East Asian one (MS Gothic's "
				+ "half em)?  (b) the same with w:hint eastAsia; (c) digits and an ideographic comma between CJK; "
				+ "(d) a Latin word's trailing space before CJK; (e) Carlito only, the control", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 24);
			fontsPara(d, "(a) ", "日本 語 ".repeat(8), rFonts(null, null, null, "MS Gothic", null));
			fontsPara(d, "(b) hint eastAsia: ", "日本 語 ".repeat(8), rFonts(null, null, null, "MS Gothic", org.docx4j.wml.STHint.EAST_ASIA));
			fontsPara(d, "(c) ", "日本2013年、語 ".repeat(6), rFonts(null, null, null, "MS Gothic", null));
			fontsPara(d, "(d) ", "abc 日本 def ".repeat(6), rFonts(null, null, null, "MS Gothic", null));
			fontsPara(d, "(e) control: ", "abc def ".repeat(8), null);
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-hebrew-no-cs",
				"docDefaults w:ascii Liberation Sans, w:hAnsi DejaVu Sans, w:cs Liberation Serif, 12pt - three "
				+ "faces which all have Hebrew.  Hebrew text (a) with no w:cs and no w:rtl; (b) w:rtl; (c) w:cs; "
				+ "Arabic text (d) with neither, (e) w:cs; (f) Latin, the control - which slot draws (a) and (d): "
				+ "the ascii font ([MS-OI29500]'s table), the cs font (as the Indic ranges), or something else?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SANS, 24);
			docDefaultsRFonts(d).setHAnsi(DEJAVU);
			docDefaultsRFonts(d).setCs(SERIF);
			fontsPara(d, "(a) Hebrew, nothing: ", HEBREW_SENTENCE, null);
			fontsPara(d, "(b) Hebrew, w:rtl: ", HEBREW_SENTENCE, rtlOn());
			fontsPara(d, "(c) Hebrew, w:cs: ", HEBREW_SENTENCE, csOn());
			fontsPara(d, "(d) Arabic, nothing: ", ARABIC_SENTENCE, null);
			fontsPara(d, "(e) Arabic, w:cs: ", ARABIC_SENTENCE, csOn());
			fontsPara(d, "(f) Latin, the control: ", FONTS_SENTENCE, null);
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-theme-lang",
				"w:themeFontLang w:val et-EE (Estonian); docDefaults name the theme fonts (minorHAnsi); the theme's "
				+ "minor Latin font is Carlito and it carries Office's script list (Ethi Nyala, Beng Vrinda, ...).  "
				+ "(a) a paragraph of prose; (b) the same with w:lang et-EE on the run - Carlito, or Nyala (docx4j "
				+ "maps 'et' to the Ethiopic script because 'eth' contains it)?", () -> {
			Doc d = Doc.create(15);
			themePart(d, CARLITO, CARLITO);
			themeFontLang(d, "et-EE");
			fontsPara(d, "(a) theme font, no w:lang: ", FONTS_SENTENCE + " " + prose(2, 1), null);
			fontsPara(d, "(b) theme font, w:lang et-EE: ", FONTS_SENTENCE + " " + prose(2, 2),
					rpr -> rpr.setLang(Doc.language("et-EE")));
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-unresolvable",
				"docDefaults Liberation Serif 11pt.  Runs in made-up families no machine has, differing only in "
				+ "their fontTable entry: (a) no entry; (b) w:family swiss, Arial's w:panose1, w:charset 00; (c) "
				+ "w:family roman, Times New Roman's panose; (d) w:altName Arial; (e) w:altName naming another "
				+ "absent family with no entry; (f) w:altName naming an absent family whose own entry says swiss + "
				+ "Arial's panose; (g) as (b) with Cyrillic and Greek text; (h) Liberation Serif, the control - "
				+ "which face draws each (pdffonts): the document default, the UI font, a panose/family match, the "
				+ "altName, or the altName's class; and does (g) change face per character?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 22);
			fontTable(d,
					fontEntry("Docx4j Probe B", "swiss", PANOSE_ARIAL, null)
					+ fontEntry("Docx4j Probe C", "roman", PANOSE_TIMES, null)
					+ fontEntry("Docx4j Probe D", null, null, "Arial")
					+ fontEntry("Docx4j Probe E", null, null, "Docx4j Probe X")
					+ fontEntry("Docx4j Probe F", null, null, "Docx4j Probe Y")
					+ fontEntry("Docx4j Probe Y", "swiss", PANOSE_ARIAL, null));
			fontsPara(d, "(a) no fontTable entry: ", FONTS_SENTENCE, allFour("Docx4j Probe A"));
			fontsPara(d, "(b) swiss, Arial panose: ", FONTS_SENTENCE, allFour("Docx4j Probe B"));
			fontsPara(d, "(c) roman, Times panose: ", FONTS_SENTENCE, allFour("Docx4j Probe C"));
			fontsPara(d, "(d) altName Arial: ", FONTS_SENTENCE, allFour("Docx4j Probe D"));
			fontsPara(d, "(e) altName absent, no entry: ", FONTS_SENTENCE, allFour("Docx4j Probe E"));
			fontsPara(d, "(f) altName absent, swiss entry: ", FONTS_SENTENCE, allFour("Docx4j Probe F"));
			fontsPara(d, "(g) as (b), Cyrillic and Greek: ", CYRILLIC_GREEK_SENTENCE, allFour("Docx4j Probe B"));
			fontsPara(d, "(h) Liberation Serif, the control: ", FONTS_SENTENCE, allFour(SERIF));
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-missing-slots",
				"docDefaults with no w:rFonts at all (11pt), and no theme part.  (a) a run with no w:rPr; (b) a run "
				+ "naming w:asciiTheme/w:hAnsiTheme minorHAnsi AND w:ascii/w:hAnsi Liberation Sans; (c) a run with "
				+ "w:ascii Liberation Sans only, text with é ü ñ (the hAnsi range); (d) a run with w:hAnsi Liberation "
				+ "Sans only, ASCII text; (e) Liberation Sans in all four slots, the control - Word's built-in "
				+ "default font, its theme when the document has none, and its fallback for an empty slot", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 22);
			docDefaultsRPr(d).setRFonts(null);
			fontsPara(d, "(a) no w:rFonts anywhere: ", FONTS_SENTENCE, null);
			fontsPara(d, "(b) theme refs and explicit Liberation Sans, no theme part: ", FONTS_SENTENCE, rpr -> {
				org.docx4j.wml.RFonts rf = Doc.F.createRFonts();
				rf.setAsciiTheme(org.docx4j.wml.STTheme.MINOR_H_ANSI);
				rf.setHAnsiTheme(org.docx4j.wml.STTheme.MINOR_H_ANSI);
				rf.setAscii(SANS);
				rf.setHAnsi(SANS);
				rpr.setRFonts(rf);
			});
			fontsPara(d, "(c) w:ascii only, hAnsi-range text: ", LATIN1_SENTENCE, rFonts(SANS, null, null, null, null));
			fontsPara(d, "(d) w:hAnsi only, ASCII text: ", FONTS_SENTENCE, rFonts(null, SANS, null, null, null));
			fontsPara(d, "(e) Liberation Sans, the control: ", FONTS_SENTENCE, allFour(SANS));
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-light-bold",
				"the same sentence in (a) Calibri Light 11pt; (b) Calibri 11pt; (c) Calibri Light with w:b; (d) "
				+ "Calibri with w:b - the Light face's advances against the regular's (CR-001 ledger4 M1: expect "
				+ "about 0.975), and which face Word's PDF names for (c), Calibri Light with synthetic bold or "
				+ "Calibri Bold (M2)", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			d.para().noLabel().inheritSpacing().bareText("(a) Calibri Light: ").run(FONTS_SENTENCE, "Calibri Light", 22, null).add();
			d.para().noLabel().inheritSpacing().bareText("(b) Calibri: ").run(FONTS_SENTENCE, "Calibri", 22, null).add();
			d.para().noLabel().inheritSpacing().bareText("(c) Calibri Light, w:b: ").run(FONTS_SENTENCE, "Calibri Light", 22, Doc::bold).add();
			d.para().noLabel().inheritSpacing().bareText("(d) Calibri, w:b: ").run(FONTS_SENTENCE, "Calibri", 22, Doc::bold).add();
			return d.pkg();
		}));

		/* fonts-light-bold-italic (2065; CR-001 §6.6 item 46).  Word draws bold italic in a family with an
		 * italic face but no bold one (Calibri Light) as the italic face with a synthetic bold: stroked at
		 * 1/35 em and spread about 0.4% on 2065's 13pt runs; docx4j draws the regular face, FOP-sheared.
		 * To pin the rule: the same sample in Calibri Light regular, italic, bold and bold italic at 8, 11,
		 * 13, 16, 22 and 36pt; Aptos Light italic and bold italic at 11 and 22pt; Calibri (real bold
		 * faces) the control.  Read per line: the face Word's PDF names, the stroke width, and each
		 * glyph's x - bold italic against italic, and bold against regular, advance by advance.
		 * @since 17.3.1 */
		PROBES.add(new Probe("fonts-light-bold-italic",
				"one sample per line, a label in Carlito then the sample: Calibri Light regular (R), italic (I), bold"
				+ " (B) and bold italic (BI) at 8, 11, 13, 16, 22 and 36pt; Aptos Light I and BI at 11 and 22pt;"
				+ " Calibri I and BI at 11 and 22pt (real faces, the control).  Read the face, the stroke width and"
				+ " each glyph's x: Word's synthetic bold of an italic face, its widening per glyph and per size", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 18);
			final String sample = "\u00d6ssze\u00e1ll\u00edt\u00e1s Hamburgefons";
			java.util.function.Consumer<org.docx4j.wml.RPr> boldItalic = rpr -> { Doc.bold(rpr); Doc.italic(rpr); };
			for (int pt : new int[] { 8, 11, 13, 16, 22, 36 }) {
				d.para().noLabel().after(0).bareText("R" + pt + " ").run(sample, "Calibri Light", pt * 2, null).add();
				d.para().noLabel().after(0).bareText("I" + pt + " ").run(sample, "Calibri Light", pt * 2, Doc::italic).add();
				d.para().noLabel().after(0).bareText("B" + pt + " ").run(sample, "Calibri Light", pt * 2, Doc::bold).add();
				d.para().noLabel().after(120).bareText("BI" + pt + " ").run(sample, "Calibri Light", pt * 2, boldItalic).add();
			}
			for (String font : new String[] { "Aptos Light", "Calibri" }) {
				String tag = font.startsWith("Aptos") ? "AL" : "C";
				for (int pt : new int[] { 11, 22 }) {
					d.para().noLabel().after(0).bareText(tag + "I" + pt + " ").run(sample, font, pt * 2, Doc::italic).add();
					d.para().noLabel().after(120).bareText(tag + "BI" + pt + " ").run(sample, font, pt * 2, boldItalic).add();
				}
			}
			return d.pkg();
		}));

		/* fonts-aptos-light-italic (register cause aptos-light-italic-synthetic).  Word has no italic face for
		 * Aptos Light: fonts-light-bold-italic showed its italic drawn as Aptos-Light sheared 0.3333, where
		 * docx4j draws the metric clone's real Akasia Light Italic, 0.3% narrower on that sample.  No corpus
		 * document uses Aptos Light, so this is the fix's only measure: the same six-sentence paragraph in
		 * Aptos Light regular, italic and bold italic at 11pt and regular and italic at 16pt, and in Aptos
		 * regular and italic (a real italic face), the control.  If Word shears the upright face, its
		 * italic paragraphs wrap line for line as its regular ones do.  @since 17.3.1 */
		PROBES.add(new Probe("fonts-aptos-light-italic",
				"the same six-sentence paragraph, a label in Carlito then the text: Aptos Light regular (LR),"
				+ " italic (LI) and bold italic (LBI) at 11pt, LR and LI at 16pt; Aptos regular (AR) and italic (AI)"
				+ " at 11pt, the control.  Read each paragraph's line breaks and the face and shear Word's PDF names:"
				+ " a sheared upright italic wraps as the upright text does", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			final String text = Doc.prose(6, 0);
			java.util.function.Consumer<org.docx4j.wml.RPr> boldItalic = rpr -> { Doc.bold(rpr); Doc.italic(rpr); };
			Object[][] cases = {
				{ "LR11 ", "Aptos Light", 22, null }, { "LI11 ", "Aptos Light", 22, (java.util.function.Consumer<org.docx4j.wml.RPr>) Doc::italic },
				{ "LBI11 ", "Aptos Light", 22, boldItalic },
				{ "LR16 ", "Aptos Light", 32, null }, { "LI16 ", "Aptos Light", 32, (java.util.function.Consumer<org.docx4j.wml.RPr>) Doc::italic },
				{ "AR11 ", "Aptos", 22, null }, { "AI11 ", "Aptos", 22, (java.util.function.Consumer<org.docx4j.wml.RPr>) Doc::italic } };
			for (Object[] c : cases) {
				@SuppressWarnings("unchecked")
				java.util.function.Consumer<org.docx4j.wml.RPr> styling = (java.util.function.Consumer<org.docx4j.wml.RPr>) c[3];
				d.para().noLabel().after(200).bareText((String) c[0]).run(text, (String) c[1], (Integer) c[2], styling).add();
			}
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-symbol-and-emoji",
				"docDefaults Carlito 12pt.  (a) w:rFonts 'symbol' (lower case) with 'abgdpw'; (b) 'wingdings' "
				+ "(lower case) with U+F0FC U+F0FE U+F0A7; (c) an emoji in Carlito; (d) an arrow, a shadowed "
				+ "square and a check mark (U+2190-U+2BFF) in Carlito; (e) 'Symbol' and (f) 'Wingdings' in title "
				+ "case, the controls - is the symbol-font name case-insensitive, and which face draws the emoji "
				+ "and the symbols Carlito lacks?", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 24);
			fontsPara(d, "(a) 'symbol': ", "abgdpw", rFonts("symbol", "symbol", null, null, null));
			fontsPara(d, "(b) 'wingdings': ", "", rFonts("wingdings", "wingdings", null, null, null));
			fontsPara(d, "(c) emoji: ", "a😀b 😀😀 c", null);
			fontsPara(d, "(d) symbols: ", "a→b ❑ c ✔ d", null);
			fontsPara(d, "(e) 'Symbol': ", "abgdpw", rFonts("Symbol", "Symbol", null, null, null));
			fontsPara(d, "(f) 'Wingdings': ", "", rFonts("Wingdings", "Wingdings", null, null, null));
			return d.pkg();
		}));

		/* ---------------------------------------------------------- CR-017 phase 5
		 *
		 * Two candidate clones to measure before either enters font-substitutes.xml, and
		 * the one measurement the authorHad inference still needs.  "Metric-compatible"
		 * on a project page is a claim, not a measurement (P052's own comment records
		 * why), so each face is set beside a face Word itself will draw on the VM -
		 * Carlito - which calibrates the golden's size grid: batch 42's method note
		 * measured Word's Carlito against TextMeasurer's at the nominal size to 0.04%,
		 * and reading the size off the PDF instead makes a candidate up to 1% too wide.
		 */

		PROBES.add(new Probe("fonts-segoe-ui",
				"the same sentence in (a) Segoe UI 11pt; (b) Segoe UI with w:b; (c) Segoe UI with w:i; (d) Segoe "
				+ "UI Light; (e) Carlito, the control Word draws itself (the size calibration) - Word's pen "
				+ "advances for each face, to measure Selawik (Microsoft's own open metric-compatible "
				+ "replacement for Segoe UI, OFL) against them.  docx4j sends Segoe UI to Arimo today and Segoe "
				+ "UI Light to Source Sans (CR-017 gap 7)", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			d.para().noLabel().inheritSpacing().bareText("(a) Segoe UI: ").run(FONTS_SENTENCE, "Segoe UI", 22, null).add();
			d.para().noLabel().inheritSpacing().bareText("(b) Segoe UI, w:b: ").run(FONTS_SENTENCE, "Segoe UI", 22, Doc::bold).add();
			d.para().noLabel().inheritSpacing().bareText("(c) Segoe UI, w:i: ").run(FONTS_SENTENCE, "Segoe UI", 22, Doc::italic).add();
			d.para().noLabel().inheritSpacing().bareText("(d) Segoe UI Light: ").run(FONTS_SENTENCE, "Segoe UI Light", 22, null).add();
			d.para().noLabel().inheritSpacing().bareText("(e) Carlito, the control: ").run(FONTS_SENTENCE, CARLITO, 22, null).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-georgia",
				"the same sentence in (a) Georgia 11pt; (b) Georgia with w:b; (c) Georgia with w:i; (d) Carlito, "
				+ "the control Word draws itself (the size calibration) - Word's pen advances for each face, to "
				+ "measure Gelasio (metric-compatible with Georgia by its own description, OFL) against them.  "
				+ "docx4j sends Georgia to P052 today, measured at 1.09x Tinos against Word's 1.076-1.112x", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(CARLITO, 22);
			d.para().noLabel().inheritSpacing().bareText("(a) Georgia: ").run(FONTS_SENTENCE, "Georgia", 22, null).add();
			d.para().noLabel().inheritSpacing().bareText("(b) Georgia, w:b: ").run(FONTS_SENTENCE, "Georgia", 22, Doc::bold).add();
			d.para().noLabel().inheritSpacing().bareText("(c) Georgia, w:i: ").run(FONTS_SENTENCE, "Georgia", 22, Doc::italic).add();
			d.para().noLabel().inheritSpacing().bareText("(d) Carlito, the control: ").run(FONTS_SENTENCE, CARLITO, 22, null).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("fonts-author-had",
				"docDefaults Liberation Serif 11pt.  The same sentence in two made-up families no machine has, "
				+ "differing only in their fontTable entry: (a) a bare w:font entry, name and nothing else; (b) an "
				+ "entry carrying w:family swiss, w:charset and the w:panose1 and w:sig of a real sans (Liberation "
				+ "Sans's own OS/2 values); (c) Liberation Serif, the control - does Word's substitution at render "
				+ "time differ between the two, i.e. does Word read the entry when it lacks the font?  CR-017's "
				+ "authorHad field infers from exactly that evidence, and turns its action round for a name-only "
				+ "entry", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 22);
			fontTable(d,
					bareFontEntry("Docx4j Probe NameOnly")
					+ signedFontEntry("Docx4j Probe Signed", "swiss", PANOSE_ARIAL, SIG_LIBERATION_SANS));
			fontsPara(d, "(a) name-only entry: ", FONTS_SENTENCE, allFour("Docx4j Probe NameOnly"));
			fontsPara(d, "(b) panose and sig: ", FONTS_SENTENCE, allFour("Docx4j Probe Signed"));
			fontsPara(d, "(c) Liberation Serif, the control: ", FONTS_SENTENCE, allFour(SERIF));
			return d.pkg();
		}));

		/*
		 * E4/E5's remaining clause: what a w:tblW of type pct means when the w:tblGrid
		 * disagrees with it.  §6.5's exemption for a table stating a width of its own is
		 * unconditional, and a corpus document confirms it for pct - w:tblW 5000
		 * pct with a 492.7pt grid on a 481.9pt column, and Word honours the grid, every
		 * column edge a uniform 1.026x ours, while we clamp.  What no golden says is what
		 * the pct itself then means: whether the grid is scaled to it at all, what happens
		 * when the pct is over 100, whether the pct is taken of the text column or of the
		 * column less a w:tblInd, and whether w:tblLayout fixed changes any of it.
		 *
		 * The last two tables are J28's half: a CONTENT-autofit table (w:tblW auto) whose
		 * grid is 1.47% wider than the text column - the ledger measured Word refitting
		 * such a grid by x0.9855, i.e. exactly down to the column, and §6.5's cut is at
		 * 1.25, so we leave it alone.  P10 has auto cells and P11 the grid-sized twin,
		 * which says whether the refit depends on the cells declaring widths.
		 *
		 * The text column is 9026 twips (A4 less two 1-inch margins). Each cell holds
		 * prose, so the width Word gave the column can be read off where the lines wrap as
		 * well as off the borders. One table a page.
		 */
		/*
		 * L1: which of the two does Word lay a pct table out on when they disagree - the
		 * w:tblGrid, or the cells' own w:tcW in pct?  The dxa answer is settled and is the
		 * grid (a stale row 1 loses to it, measured on a landscape report), and the shipped
		 * gate reads it that way for every unit.  Two corpus measurements say the pct
		 * answer is the opposite: one table's w:tblW is 5000 pct with a grid which, scaled
		 * to the 523.3pt the pct asks for, gives column 8 = 80.7pt, while the widest row's
		 * w:tcW of 1296/5000 gives 135.6pt - and Word measures about 133.4 (gridline
		 * 426.5 to 559.9).  A second has every cell at exactly the grid's proportions and
		 * so cannot tell them apart.  This probe puts the two readings 187pt apart.
		 */
		PROBES.add(new Probe("table-cell-pct",
				"a w:tblW 5000 pct table whose cells declare w:tcW in pct which disagree "
				+ "with the w:tblGrid: the grid and the cells as the layout are 187pt "
				+ "apart on P1, agree on P2, and P3 asks what Word does when the cells' "
				+ "percentages sum to less than 5000; P4 is the corpus shape, a grid which "
				+ "sums to the table width against cells which do not share its "
				+ "proportions, and P5 asks whether dxa cells behave as pct ones do", () -> {
			Doc d = Doc.create(15);
			d.para("The text column of this page is 9026 twips, so a w:tblW of 5000 pct is "
					+ "9026 twips = 451.3pt wide. Each table below states its column "
					+ "proportions twice - once in the w:tblGrid and once in the cells' "
					+ "w:tcW - and the two disagree except on P2. Read column 1's right "
					+ "gridline to see which Word used. " + prose(1)).after(240).add();

			// gridA, gridB, pctA, pctB (pct = fiftieths of a per cent of the table width),
			// or dxaA/dxaB where pct is 0
			int[][] cases = {
				{ 6000, 3026, 1250, 3750 },  // grid 66.5/33.5 against cells 25/75: 187pt apart
				{ 2256, 6770, 1250, 3750 },  // control: the two agree, column 1 = 112.8pt
				{ 4513, 4513, 1000, 2000 },  // the cells sum to 60 per cent: is the rest used?
				{ 4513, 4513, 1296, 3704 },  // the corpus shape: grid 50/50, cells 25.92/74.08
			};
			for (int i = 0; i < cases.length; i++) {
				int[] c = cases[i];
				if (i > 0) d.pageBreak();
				double gridPc = 100.0 * c[0] / (c[0] + c[1]);
				d.para("Table P" + (i + 1) + ": w:tblGrid " + c[0] + "+" + c[1]
						+ " (column 1 is " + Math.round(gridPc * 10) / 10.0 + " per cent = "
						+ Math.round(451.3 * gridPc) / 100.0 + "pt of the table), cells "
						+ "w:tcW " + c[2] + " and " + c[3] + " pct (column 1 is "
						+ (c[2] / 50.0) + " per cent = " + Math.round(451.3 * c[2] / 50.0) / 100.0
						+ "pt). " + prose(1, i)).after(240).add();
				Doc.Table t = new Doc.Table(c[0], c[1]);
				t.tableWidth(5000, "pct");
				t.rowPct(SERIF, 24, new int[] { c[2], c[3] },
						"P" + (i + 1) + " left. " + prose(1, i + 1),
						"P" + (i + 1) + " right. " + prose(1, i + 2));
				d.add(t.build());
				d.para("after P" + (i + 1) + ". " + prose(1, i + 3)).before(240).add();
			}

			// P5: the same disagreement stated in dxa rather than pct
			d.pageBreak();
			d.para("Table P5: w:tblGrid 6000+3026 against cells w:tcW 2256 and 6770 dxa - "
					+ "the same disagreement as P1, stated in dxa. If Word answers P1 with "
					+ "the cells and P5 with the grid, the unit is what decides it. "
					+ prose(1, 5)).after(240).add();
			Doc.Table t5 = new Doc.Table(6000, 3026);
			t5.tableWidth(5000, "pct");
			t5.rowDxa(SERIF, 24, new int[] { 2256, 6770 },
					"P5 left. " + prose(1, 6), "P5 right. " + prose(1, 7));
			d.add(t5.build());
			d.para("after P5. " + prose(1, 8)).before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("table-grid-pct",
				"w:tblW of type pct at 100, 120 and 80 per cent against a w:tblGrid which "
				+ "does not sum to it (2.2 per cent over, 33 per cent over, 33 per cent "
				+ "under), autofit and w:tblLayout fixed, with and without w:tblInd; and a "
				+ "content-autofit grid 1.47 per cent wider than the text column, with auto "
				+ "and with dxa cells", () -> {
			Doc d = Doc.create(15);
			d.para("The text column of this page is 9026 twips. Each table below declares a "
					+ "w:tblW in pct (fiftieths of a per cent) and a w:tblGrid which may or "
					+ "may not sum to the width that pct asks for; the prose in the cells "
					+ "shows where the columns actually ended up. " + prose(1)).after(240).add();

			// pct, gridA, gridB, fixed?, tblInd (-1 = none)
			int[][] cases = {
				{ 5000, 4513, 4513, 0, -1 },   // the grid sums to the pct width exactly
				{ 5000, 4614, 4614, 0, -1 },   // 2.2% over, 2422's shape
				{ 5000, 6000, 6000, 0, -1 },   // 33% over
				{ 5000, 3000, 3000, 0, -1 },   // 33% under
				{ 6000, 4513, 4513, 0, -1 },   // 120%: wider than the text column
				{ 4000, 4513, 4513, 0, -1 },   // 80%
				{ 5000, 4614, 4614, 1, -1 },   // 2.2% over, fixed layout
				{ 5000, 3000, 3000, 1, -1 },   // 33% under, fixed layout
				{ 5000, 4513, 4513, 0, 720 },  // is the pct of the column, or of the rest?
				{ 5000, 4513, 4513, 1, 720 },
			};
			for (int i = 0; i < cases.length; i++) {
				int[] c = cases[i];
				if (i > 0) d.pageBreak();
				d.para("Table P" + (i + 1) + ": w:tblW " + c[0] + " pct (" + (c[0] / 50.0)
						+ " per cent of 9026 = " + Math.round(9026.0 * c[0] / 5000.0)
						+ " twips), w:tblGrid " + c[1] + "+" + c[2] + " = " + (c[1] + c[2])
						+ ", " + (c[3] == 1 ? "w:tblLayout fixed" : "autofit")
						+ (c[4] < 0 ? ", no w:tblInd" : ", w:tblInd " + c[4]) + ". "
						+ prose(1, i)).after(240).add();
				Doc.Table t = new Doc.Table(c[1], c[2]);
				t.tableWidth(c[0], "pct");
				if (c[3] == 1) t.fixedLayout();
				if (c[4] >= 0) t.indent(c[4]);
				t.row(SERIF, 24, true,
						"P" + (i + 1) + " left. " + prose(1, i + 1),
						"P" + (i + 1) + " right. " + prose(1, i + 2));
				d.add(t.build());
				d.para("after P" + (i + 1) + ". " + prose(1, i + 3)).before(240).add();
			}

			// P11, P12: J28 - a content-autofit grid 1.47% wider than the text column
			for (int auto = 1; auto >= 0; auto--) {
				int p = auto == 1 ? 11 : 12;
				d.pageBreak();
				d.para("Table P" + p + ": w:tblW auto with a w:tblGrid of 4580+4579 = 9159, "
						+ "which is 1.47 per cent wider than the 9026-twip text column, and "
						+ "every w:tcW " + (auto == 1 ? "auto" : "in dxa")
						+ ". The ledger measured Word refitting such a grid by 0.9855, "
						+ "which is exactly down to the column. " + prose(1, auto)).after(240).add();
				Doc.Table t = new Doc.Table(4580, 4579).autoWidth();
				t.row(SERIF, 24, auto == 1,
						"P" + p + " left. " + prose(1, auto + 1),
						"P" + p + " right. " + prose(1, auto + 2));
				d.add(t.build());
				d.para("after P" + p + ". " + prose(1, auto + 3)).before(240).add();
			}
			return d.pkg();
		}));

		/*
		 * The open question af866704e left, which §3.3's s33cell states as the narrower
		 * reading rather than as a measurement: a single w:br w:type="page" at the head of
		 * a cell's first paragraph opens the table on a new page (measured on a corpus
		 * document, twice), but page-empty's two consecutive breaks in the same position
		 * were ignored.  H10 says the opposite of the first half outright - "Word never
		 * paginates on a hard break inside a table cell" - on a corpus document, whose
		 * page 1 carries both the introducing paragraph and the table, and
		 * a corpus document; two corpus-3 documents point the other way.  17 documents
		 * of the three corpora hold the shape.
		 *
		 * So the position and the count are varied one at a time, each case a table of its
		 * own on a page of its own with prose before it.  Where Word honours a break the
		 * case's table lands one page later than ours does, so the page counts themselves
		 * are part of the measurement.
		 */
		PROBES.add(new Probe("page-break-in-cell",
				"a page break at the head of a cell's first paragraph, two of them, one in a "
				+ "later paragraph of the cell, one in a cell which is not the first, one in "
				+ "the second row, and w:pageBreakBefore on the cell's first paragraph", () -> {
			Doc d = Doc.create(15);
			d.para("Each case below is a two-column table on a page of its own, introduced "
					+ "by a paragraph like this one. Where Word gives the break inside the "
					+ "cell effect, the table opens on the page after its introduction; "
					+ "where Word ignores it, the two share a page. " + prose(1)).after(240).add();

			// B1: one page break at the head of the first cell's first paragraph
			d.para("B1: a single w:br w:type=page at the head of the first paragraph of the "
					+ "first cell. " + prose(1, 1)).after(240).add();
			Doc.Table b1 = new Doc.Table(4500, 4500);
			b1.rowOf(null, null,
					b1.cellOf(4500, null, d.para().noLabel().pageBreakRun().text("B1 cell one").build()),
					b1.cellOf(4500, null, Doc.plainParagraph("B1 cell two", SERIF, 24)));
			b1.rowOf(null, null,
					b1.cellOf(4500, null, Doc.plainParagraph("B1 row two, cell one", SERIF, 24)),
					b1.cellOf(4500, null, Doc.plainParagraph("B1 row two, cell two", SERIF, 24)));
			d.add(b1.build());
			d.para("after B1. " + prose(1, 2)).before(240).add();

			// B2: two consecutive page breaks in the same position (page-empty's S2b)
			d.pageBreak();
			d.para("B2: two consecutive w:br w:type=page at the head of the first paragraph "
					+ "of the first cell. " + prose(1, 3)).after(240).add();
			Doc.Table b2 = new Doc.Table(4500, 4500);
			b2.rowOf(null, null,
					b2.cellOf(4500, null, d.para().noLabel().pageBreakRun().pageBreakRun()
							.text("B2 cell one").build()),
					b2.cellOf(4500, null, Doc.plainParagraph("B2 cell two", SERIF, 24)));
			b2.rowOf(null, null,
					b2.cellOf(4500, null, Doc.plainParagraph("B2 row two, cell one", SERIF, 24)),
					b2.cellOf(4500, null, Doc.plainParagraph("B2 row two, cell two", SERIF, 24)));
			d.add(b2.build());
			d.para("after B2. " + prose(1, 4)).before(240).add();

			// B3: one break in the cell's SECOND paragraph
			d.pageBreak();
			d.para("B3: one w:br w:type=page at the head of the SECOND paragraph of the "
					+ "first cell. " + prose(1, 5)).after(240).add();
			Doc.Table b3 = new Doc.Table(4500, 4500);
			b3.rowOf(null, null,
					b3.cellOf(4500, null,
							Doc.plainParagraph("B3 cell one, first paragraph", SERIF, 24),
							d.para().noLabel().pageBreakRun()
									.text("B3 cell one, second paragraph").build()),
					b3.cellOf(4500, null, Doc.plainParagraph("B3 cell two", SERIF, 24)));
			d.add(b3.build());
			d.para("after B3. " + prose(1, 6)).before(240).add();

			// B4: one break at the head of the SECOND cell of the first row
			d.pageBreak();
			d.para("B4: one w:br w:type=page at the head of the first paragraph of the "
					+ "SECOND cell of the first row. " + prose(1, 7)).after(240).add();
			Doc.Table b4 = new Doc.Table(4500, 4500);
			b4.rowOf(null, null,
					b4.cellOf(4500, null, Doc.plainParagraph("B4 cell one", SERIF, 24)),
					b4.cellOf(4500, null, d.para().noLabel().pageBreakRun().text("B4 cell two").build()));
			d.add(b4.build());
			d.para("after B4. " + prose(1)).before(240).add();

			// B5: one break at the head of the first cell of the SECOND row
			d.pageBreak();
			d.para("B5: one w:br w:type=page at the head of the first paragraph of the "
					+ "first cell of the SECOND row, so the table has already begun. "
					+ prose(1, 1)).after(240).add();
			Doc.Table b5 = new Doc.Table(4500, 4500);
			b5.rowOf(null, null,
					b5.cellOf(4500, null, Doc.plainParagraph("B5 row one, cell one", SERIF, 24)),
					b5.cellOf(4500, null, Doc.plainParagraph("B5 row one, cell two", SERIF, 24)));
			b5.rowOf(null, null,
					b5.cellOf(4500, null, d.para().noLabel().pageBreakRun()
							.text("B5 row two, cell one").build()),
					b5.cellOf(4500, null, Doc.plainParagraph("B5 row two, cell two", SERIF, 24)));
			d.add(b5.build());
			d.para("after B5. " + prose(1, 2)).before(240).add();

			// B6: w:pageBreakBefore on the first cell's first paragraph
			d.pageBreak();
			d.para("B6: w:pageBreakBefore on the first paragraph of the first cell, rather "
					+ "than a break run. " + prose(1, 3)).after(240).add();
			Doc.Table b6 = new Doc.Table(4500, 4500);
			b6.rowOf(null, null,
					b6.cellOf(4500, null, d.para().noLabel().pageBreakBefore()
							.text("B6 cell one").build()),
					b6.cellOf(4500, null, Doc.plainParagraph("B6 cell two", SERIF, 24)));
			b6.rowOf(null, null,
					b6.cellOf(4500, null, Doc.plainParagraph("B6 row two, cell one", SERIF, 24)),
					b6.cellOf(4500, null, Doc.plainParagraph("B6 row two, cell two", SERIF, 24)));
			d.add(b6.build());
			d.para("after B6. " + prose(1, 4)).before(240).add();
			return d.pkg();
		}));

		/*
		 * Word's row-level keep.  Word has no keep property for a table row; the
		 * paragraphs' w:keepNext does the work, and applied to every paragraph of a row it
		 * keeps the row with the next row (Microsoft's guidance: within a table, keep with
		 * next works only when applied to the whole row), while on the last row it keeps
		 * the table with the paragraph after it.  Measured on a 311-page report whose
		 * 1,183 tables carry it on every paragraph (word-layout-rules.md §3), which says
		 * nothing about a row only SOME of whose paragraphs keep, or which paragraph of
		 * the row Word consults.  CUT 2026-09-10: R1 kept, R2 KEPT, R3 split, R4 split,
		 * R5 and R6 whole - the FIRST paragraph of the FIRST cell decides, alone.
		 * Each case is a three-row table of exact 30pt rows on a
		 * page of its own, after a filler table of exact 20pt rows sized so that one row
		 * of the case's table fits at the foot of the page and two do not: where Word
		 * keeps the row, the whole table opens the next page; where it does not, the
		 * first row stays.  R4 and R5 leave room for the whole table but not for the
		 * paragraph after it.
		 */
		PROBES.add(new Probe("table-row-keepnext",
				"w:keepNext on every paragraph of a row, on the first cell's only, on the last "
				+ "cell's only, on the second paragraph of a cell only; on the last row, with a "
				+ "paragraph after the table; and on a table nested in a one-row table", () -> {
			Doc d = Doc.create(15);
			String[] ids = {"R1", "R2", "R3", "R4", "R5", "R6"};
			// one line each (the generator prefixes a label): the filler below is sized
			// against a one-line introduction; a second line eats the room one row needs
			String[] what = {
				"R1: keepNext on every paragraph of rows one and two.",
				"R2: keepNext on the first cell's paragraph only, rows one and two.",
				"R3: keepNext on the last cell's paragraph only, rows one and two.",
				"R4: cell one has two paragraphs, only the second keeps; cell two keeps.",
				"R5: keepNext on every paragraph of every row; a paragraph follows.",
				"R6: R5's table nested in a one-row table, then a keepNext paragraph."
			};
			// A4, 1in margins: 698pt of body.  The intro paragraph is one line of 12pt
			// serif with 240 twips after (about 26pt); 32 filler rows of 20pt leave about
			// 32pt: one 30pt row fits, two do not.  R5/R6: 29 rows leave about 92pt: three
			// rows (90pt) fit, a line after them does not.  (Rendered through docx4j: R1
			// whole on the next page, R2 and R3 split after row one, R5 and R6 whole.)
			int[] fillerRows = {32, 32, 32, 32, 29, 29};
			for (int c = 0; c < ids.length; c++) {
				if (c > 0) d.pageBreak();
				d.para(what[c]).after(240).add();
				Doc.Table filler = new Doc.Table(4500, 4500);
				for (int i = 0; i < fillerRows[c]; i++) {
					filler.rowOf(400, org.docx4j.wml.STHeightRule.EXACT,
							filler.cell(ids[c] + " filler " + (i + 1), SERIF, 24, 1, 4500),
							filler.cell("value " + (i + 1), SERIF, 24, 1, 4500));
				}
				d.add(filler.build());
				Doc.Table t = new Doc.Table(4500, 4500);
				for (int r = 1; r <= 3; r++) {
					boolean keepRow = r < 3 || c >= 4; // R5/R6: the last row keeps too
					boolean first, last;
					switch (c) {
						case 1: first = keepRow; last = false; break;   // R2
						case 2: first = false; last = keepRow; break;   // R3
						default: first = keepRow; last = keepRow;       // R1, R4, R5, R6
					}
					org.docx4j.wml.P[] firstCell;
					if (c == 3) {
						firstCell = new org.docx4j.wml.P[] {
							d.para().noLabel().text(ids[c] + " row " + r + " first paragraph").build(),
							(first ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text(ids[c] + " row " + r + " second paragraph").build() };
					} else {
						firstCell = new org.docx4j.wml.P[] {
							(first ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text(ids[c] + " row " + r + " cell one").build() };
					}
					t.rowOf(600, org.docx4j.wml.STHeightRule.EXACT,
							t.cellOf(4500, null, firstCell),
							t.cellOf(4500, null, (last ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text(ids[c] + " row " + r + " cell two").build()));
				}
				if (c == 5) {
					Doc.Table outer = new Doc.Table(9000);
					org.docx4j.wml.Tc tc = outer.cellOf(9000, null, d.para().noLabel().keepNext().build());
					tc.getContent().add(0, t.build());
					outer.rowOf(null, null, tc);
					d.add(outer.build());
				} else {
					d.add(t.build());
				}
				d.para(ids[c] + " after the table. " + prose(1, c + 1)).after(0).add();
			}
			return d.pkg();
		}));

		/*
		 * Two seams of the 311-page report the rules doc (§3) cannot yet explain, each
		 * measured there on more than a hundred instances of one structure and nowhere
		 * else, so each needs a control before it can be a rule.
		 *
		 * 1. An EMPTY paragraph (Normal, 10pt after) between a table and a heading with
		 *    10pt before: Word's gap is the row, 11.3, 10 AND 10 - the two spaces add -
		 *    where "larger of" (§3) predicts one 10.  A paragraph of two w:br before the
		 *    same heading shows larger-of.  Cases: text paragraph (after 200) then before
		 *    200; empty paragraph then before 200; a two-w:br paragraph then before 200;
		 *    and the report's own shape, table, empty paragraph, heading.
		 * 2. A trailing tab in a table cell: "Avances y Demora del Proyecto<tab>" in a
		 *    3458-twip column is two lines in Word (the second holds only the tab; §4.4
		 *    says a tab reaching nothing takes no line, measured on a header) and one in
		 *    docx4j; "Configuración de Avance del Proyecto<tab>" wraps its last word.
		 *    Three column widths bracket the text's width, with and without the tab.
		 *    (First cut at 2200-3000 twips wrapped the text at every width; re-cut at
		 *    3200-4000.  First cut of the spacing probe with 200 after against 200 before
		 *    showed larger-of after a text, an empty and a br-only paragraph, but could
		 *    not separate the models for the table cases; re-cut with 400 after.)
		 *    CUT 2 (2026-09-10): spacing - larger-of in every case, 20pt (an empty
		 *    paragraph, and one after a table, keep their space-after; nothing adds).
		 *    Tab - at 3200 and 3600 twips the rows with the tab are two lines, without it
		 *    one; at 4000 (the stop fits) one line: a trailing tab past the cell takes a
		 *    line.  Rules doc §3 (open) and §4.4.
		 */
		PROBES.add(new Probe("spacing-empty-before",
				"20pt space-after of an empty paragraph, of a text paragraph and of a w:br-only "
				+ "paragraph against the 10pt space-before of the paragraph after it, and a "
				+ "table followed by an empty paragraph and a spaced paragraph", () -> {
			Doc d = Doc.create(15);
			d.para("S1: a text paragraph with 400 twips after, then a paragraph with 200 before. "
					+ prose(1)).after(400).add();
			d.para("S1 spaced paragraph. " + prose(1, 1)).before(200).after(400).add();
			d.para("S2: an EMPTY paragraph with 400 after follows this one, then a paragraph "
					+ "with 200 before.").after(400).add();
			d.para().noLabel().after(400).add();
			d.para("S2 spaced paragraph. " + prose(1, 2)).before(200).after(400).add();
			d.para("S3: a paragraph of two w:br and nothing else follows, then a paragraph "
					+ "with 200 before.").after(400).add();
			d.para().noLabel().softReturn().softReturn().after(400).add();
			d.para("S3 spaced paragraph. " + prose(1, 3)).before(200).after(400).add();
			d.para("S4: a one-row table, an empty paragraph with 400 after, then a paragraph "
					+ "with 200 before.").after(400).add();
			Doc.Table t = new Doc.Table(4500, 4500);
			t.rowOf(null, null,
					t.cellOf(4500, null, Doc.plainParagraph("S4 cell one", SERIF, 24)),
					t.cellOf(4500, null, Doc.plainParagraph("S4 cell two", SERIF, 24)));
			d.add(t.build());
			d.para().noLabel().after(400).add();
			d.para("S4 spaced paragraph. " + prose(1, 4)).before(200).after(400).add();
			d.para("S5: control, the table then the spaced paragraph directly.").after(400).add();
			Doc.Table t2 = new Doc.Table(4500, 4500);
			t2.rowOf(null, null,
					t2.cellOf(4500, null, Doc.plainParagraph("S5 cell one", SERIF, 24)),
					t2.cellOf(4500, null, Doc.plainParagraph("S5 cell two", SERIF, 24)));
			d.add(t2.build());
			d.para("S5 spaced paragraph. " + prose(1, 5)).before(200).after(400).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("tab-trailing-cell",
				"a cell whose paragraph ends in a tab, at three column widths bracketing the "
				+ "text's width, and the same text without the tab", () -> {
			Doc d = Doc.create(15);
			d.para("Each table below has one column of the stated width and a second of the "
					+ "rest. Rows one to three end their text in a tab; rows four to six are "
					+ "the same text without it. Where Word gives the trailing tab a line, the "
					+ "row is two lines tall.").after(240).add();
			int[] widths = {3200, 3600, 4000}; // the 12pt text is about 154pt: wraps, fits with no room for a tab, fits with a stop
			for (int w : widths) {
				d.para("T" + w + ": first column " + w + " twips.").after(120).add();
				Doc.Table t = new Doc.Table(w, 9000 - w);
				for (int r = 0; r < 2; r++) {
					boolean tab = r == 0;
					Doc.Para p1 = d.para().noLabel().text("Avance esperado del proyecto");
					if (tab) p1 = p1.tab();
					Doc.Para p2 = d.para().noLabel().text("Demora proyectada del control");
					if (tab) p2 = p2.tab();
					t.rowOf(null, null, t.cellOf(w, null, p1.build()),
							t.cellOf(9000 - w, null, Doc.plainParagraph(tab ? "with tab" : "no tab", SERIF, 24)));
					t.rowOf(null, null, t.cellOf(w, null, p2.build()),
							t.cellOf(9000 - w, null, Doc.plainParagraph(tab ? "with tab" : "no tab", SERIF, 24)));
				}
				d.add(t.build());
				d.para("after T" + w + ".").before(120).after(240).add();
			}
			return d.pkg();
		}));

		/*
		 * The paragraph after a nested table.  A cell whose last content is a table must
		 * end with a paragraph; docx4j drops it (WordLayoutFixups.dropParagraphAfterNestedTable,
		 * measured on a corpus document where Word gives it no line).  The 311-page report
		 * (rules doc §3, open) says otherwise for its shape: outer one-row table, nested
		 * table whose every paragraph keeps with next, an EMPTY trailing paragraph with
		 * w:keepNext, then an empty body paragraph, then a numbered keep-with-next heading
		 * with 10pt before - Word's gap from the last row's text to the heading's is 53.8pt,
		 * which reads as the row (21.2), TWO bare 11.15pt lines and the heading's 10, where
		 * docx4j draws one line and one 10.  The spacing-empty-before probe rules the
		 * spacing model out (larger-of everywhere), so the question is which paragraphs get
		 * a line and which get their space-after.  Spacing values are distinct - the
		 * trailing paragraph 20pt after, the body's empty paragraph 30pt after, the spaced
		 * paragraph 10pt before - so every combination decodes from the gap.
		 */
		PROBES.add(new Probe("table-nested-trailing",
				"a one-row table holding a nested table and its trailing paragraph (empty, "
				+ "empty with w:keepNext, with text), with and without an empty body paragraph "
				+ "after the outer table, before a paragraph with space-before; and a plain "
				+ "table control", () -> {
			Doc d = Doc.create(15);
			d.para("Each case: a one-row table (no cell margins) holding a two-row table, "
					+ "then what the case says, then a paragraph with 200 twips before. "
					+ "Trailing paragraphs have 400 after; an empty body paragraph 600 after.")
					.after(240).add();
			String[] what = {
				"N1: trailing paragraph empty, no keepNext; spaced paragraph directly after the outer table.",
				"N2: trailing paragraph empty WITH keepNext; spaced paragraph directly after.",
				"N3: trailing paragraph empty, no keepNext; then an EMPTY body paragraph, then the spaced paragraph.",
				"N4: the report's shape: nested rows and trailing paragraph all keepNext; empty body paragraph; spaced keepNext paragraph.",
				"N5: trailing paragraph holds text; spaced paragraph directly after.",
				"N6: control: a plain two-row table (no nesting), empty body paragraph, spaced paragraph."
			};
			for (int c = 0; c < what.length; c++) {
				d.para(what[c]).after(240).add();
				boolean kn = c == 1 || c == 3;
				Doc.Table t = new Doc.Table(4000, 4000);
				for (int r = 1; r <= 2; r++) {
					t.rowOf(null, null,
							t.cellOf(4000, null, (c == 3 ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text("N" + (c + 1) + " row " + r + " cell one").build()),
							t.cellOf(4000, null, (c == 3 ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text("N" + (c + 1) + " row " + r + " cell two").build()));
				}
				if (c == 5) {
					d.add(t.build());
				} else {
					Doc.Table outer = new Doc.Table(9000);
					outer.cellMargins(0, 0);
					Doc.Para trailing = d.para().noLabel().after(400);
					if (kn) trailing = trailing.keepNext();
					if (c == 4) trailing = trailing.text("N5 trailing text");
					org.docx4j.wml.Tc tc = outer.cellOf(9000, null, trailing.build());
					tc.getContent().add(0, t.build());
					outer.rowOf(null, null, tc);
					d.add(outer.build());
				}
				if (c == 2 || c == 3 || c == 5) d.para().noLabel().after(600).add();
				Doc.Para spaced = d.para("N" + (c + 1) + " spaced paragraph. " + prose(1, c + 1)).before(200).after(240);
				if (c == 3) spaced = spaced.keepNext();
				spaced.add();
			}
			return d.pkg();
		}));

		/*
		 * The 311-page report's heading seam, one property at a time.  table-nested-trailing
		 * settled that the paragraph after the nested table gets no line and the empty body
		 * paragraph keeps its line and its 10pt after; spacing-empty-before settled that
		 * space-after and space-before combine by larger-of after an empty paragraph.  The
		 * report's gap from the empty paragraph to its numbered, keep-with-next Heading 3
		 * (200 before from the style, line 271 auto) is nonetheless the empty paragraph's
		 * after AND the heading's before, 20 not 10.  Each case below is a one-row table,
		 * an empty paragraph with 200 after, then the target paragraph with 200 before; the
		 * cases add the heading's properties one at a time.  Gap over the empty line: 10 is
		 * larger-of, 20 is additive.  CUT (2026-09-10): 9.4-9.9 in every case (11.6 for
		 * E6/E7, whose style line spacing makes the empty line taller) - larger-of
		 * throughout; the report's paragraph turned out to be a single w:br, two lines
		 * in Word, which docx4j had drawn as one (rules doc §3, §4.3).
		 */
		PROBES.add(new Probe("spacing-empty-heading",
				"an empty paragraph with 200 after before a paragraph with 200 before which is, "
				+ "in turn, plain; numbered; keep-with-next; spaced by its style; a Heading 3 "
				+ "clone (numbered, keep-with-next, style spacing, line 271); and that clone "
				+ "after an empty paragraph whose own spacing comes from a style", () -> {
			Doc d = Doc.create(15);
			d.addParagraphStyle("SpacedHead", "Normal", ppr -> {
				org.docx4j.wml.PPrBase.Spacing sp = new org.docx4j.wml.PPrBase.Spacing();
				sp.setBefore(java.math.BigInteger.valueOf(200)); sp.setAfter(java.math.BigInteger.ZERO);
				sp.setLine(java.math.BigInteger.valueOf(271)); sp.setLineRule(org.docx4j.wml.STLineSpacingRule.AUTO);
				ppr.setSpacing(sp);
			});
			d.addParagraphStyle("Head3Clone", "Normal", ppr -> {
				org.docx4j.wml.PPrBase.Spacing sp = new org.docx4j.wml.PPrBase.Spacing();
				sp.setBefore(java.math.BigInteger.valueOf(200)); sp.setAfter(java.math.BigInteger.ZERO);
				sp.setLine(java.math.BigInteger.valueOf(271)); sp.setLineRule(org.docx4j.wml.STLineSpacingRule.AUTO);
				ppr.setSpacing(sp);
				ppr.setKeepNext(new org.docx4j.wml.BooleanDefaultTrue());
				org.docx4j.wml.PPrBase.NumPr numPr = new org.docx4j.wml.PPrBase.NumPr();
				org.docx4j.wml.PPrBase.NumPr.Ilvl ilvl = new org.docx4j.wml.PPrBase.NumPr.Ilvl();
				ilvl.setVal(java.math.BigInteger.ZERO); numPr.setIlvl(ilvl);
				org.docx4j.wml.PPrBase.NumPr.NumId numId = new org.docx4j.wml.PPrBase.NumPr.NumId();
				numId.setVal(java.math.BigInteger.ONE); numPr.setNumId(numId);
				ppr.setNumPr(numPr);
			});
			d.addParagraphStyle("EmptyAfter", "Normal", ppr -> {
				org.docx4j.wml.PPrBase.Spacing sp = new org.docx4j.wml.PPrBase.Spacing();
				sp.setAfter(java.math.BigInteger.valueOf(200)); sp.setLine(java.math.BigInteger.valueOf(276));
				sp.setLineRule(org.docx4j.wml.STLineSpacingRule.AUTO);
				ppr.setSpacing(sp);
			});
			d.para("Each case: a one-row table, an empty paragraph with 200 twips after, then "
					+ "the target paragraph with 200 before. The gap over the empty line is 10pt "
					+ "where the spaces combine by larger-of and 20pt where they add.").after(240).add();
			String[] what = {
				"E1: the target is a plain paragraph, 200 before direct.",
				"E2: the target is numbered (w:numPr), 200 before direct.",
				"E3: the target has w:keepNext, 200 before direct.",
				"E4: the target's 200 before and line 271 come from its style.",
				"E5: the target is a Heading 3 clone: style spacing, w:keepNext, numbered.",
				"E6: E5 after an empty paragraph whose 200 after comes from ITS style.",
				"E7: E6 with w:ind left and right 29 on the empty paragraph."
			};
			for (int c = 0; c < what.length; c++) {
				if (c == 5) d.pageBreak(); // E6 and E7 on a page of their own: no seam may straddle a page
				d.para(what[c]).after(240).add();
				Doc.Table t = new Doc.Table(4000, 4000);
				t.rowOf(null, null,
						t.cellOf(4000, null, Doc.plainParagraph("E" + (c + 1) + " cell one", SERIF, 24)),
						t.cellOf(4000, null, Doc.plainParagraph("E" + (c + 1) + " cell two", SERIF, 24)));
				d.add(t.build());
				Doc.Para empty = d.para().noLabel();
				if (c >= 5) empty = empty.style("EmptyAfter").inheritSpacing(); else empty = empty.after(200);
				if (c == 6) empty = empty.indent(29, 0, 0);
				empty.add();
				Doc.Para target = d.para("E" + (c + 1) + " target paragraph. " + prose(1, c + 1)).after(240);
				switch (c) {
					case 0: target = target.before(200); break;
					case 1: target = target.before(200).listItem(); break;
					case 2: target = target.before(200).keepNext(); break;
					case 3: target = target.style("SpacedHead").inheritSpacing(); break;
					default: target = target.style("Head3Clone").inheritSpacing().noIndent();
				}
				target.add();
			}
			return d.pkg();
		}));

		/*
		 * w:hideMark: "ignore the end-of-cell mark when sizing the row" (ECMA-376
		 * 17.4.23).  107 corpus documents carry it on 13,977 cells, 1,792 of them empty,
		 * and docx4j ignores it, so an empty row is a full line tall.  Measured on a
		 * corpus letter template (Times New Roman 12pt marks, tblCellMar 15 all round,
		 * tblCellSpacing 15): three consecutive empty hideMark rows are 25.9pt in Word,
		 * 8.6 each, against our 41.4.  What that 8.6 is made of - margins, spacing, a
		 * minimum, or a fraction of the mark's line - is what this probe separates.
		 * CUT (2026-09-10): M1 three empty hideMark rows 8.4pt together (2.8 each), M4 with
		 * 6pt marks identical, M2 with cell spacing 5pt each, M3/M5 controls a full line
		 * each, M6 text cells unchanged: the mark takes no line at all.  Rules doc §6.
		 */
		PROBES.add(new Probe("table-hidemark",
				"empty rows whose cells carry w:hideMark, with and without cell spacing, at 12pt "
				+ "and 6pt marks, beside the same rows without the flag; and a hideMark cell "
				+ "holding text", () -> {
			Doc d = Doc.create(15);
			d.para("Each table below: a text row, three empty rows, a text row. Where the cells "
					+ "carry w:hideMark Word ignores the cell mark's height when sizing the row.")
					.after(240).add();
			String[][] cases = {
				{"M1", "hideMark, no cell spacing, 12pt marks", "1", "0", "24"},
				{"M2", "hideMark, cell spacing 15, 12pt marks", "1", "15", "24"},
				{"M3", "no hideMark, no cell spacing, 12pt marks (control)", "0", "0", "24"},
				{"M4", "hideMark, no cell spacing, 6pt marks", "1", "0", "12"},
				{"M5", "no hideMark, cell spacing 15, 12pt marks (control)", "0", "15", "24"}
			};
			for (String[] c : cases) {
				boolean hide = c[2].equals("1"); int spacing = Integer.parseInt(c[3]); int sz = Integer.parseInt(c[4]);
				d.para(c[0] + ": " + c[1] + ".").before(240).after(120).add();
				Doc.Table t = new Doc.Table(4500, 4500);
				if (spacing > 0) t.cellSpacing(spacing);
				t.cellMargins(15, 15);
				for (int r = 0; r < 5; r++) {
					boolean text = r == 0 || r == 4;
					org.docx4j.wml.Tc[] tcs = new org.docx4j.wml.Tc[2];
					for (int k = 0; k < 2; k++) {
						Doc.Para p = d.para().noLabel().after(0).noLine().markSize(sz);
						if (text) p = p.text(c[0] + (r == 0 ? " top row" : " bottom row") + " cell " + (k + 1));
						tcs[k] = t.cellOf(4500, null, p.build());
						if (hide) tcs[k].getTcPr().setHideMark(new org.docx4j.wml.BooleanDefaultTrue());
					}
					t.rowOf(null, null, tcs);
				}
				d.add(t.build());
			}
			d.para("M6: a hideMark cell holding text beside an empty hideMark cell, no spacing, "
					+ "12pt marks.").before(240).after(120).add();
			Doc.Table t6 = new Doc.Table(4500, 4500);
			t6.cellMargins(15, 15);
			for (int r = 0; r < 3; r++) {
				org.docx4j.wml.Tc a = t6.cellOf(4500, null, d.para().noLabel().after(0).noLine().markSize(24).text("M6 row " + (r + 1) + " text").build());
				org.docx4j.wml.Tc b = t6.cellOf(4500, null, d.para().noLabel().after(0).noLine().markSize(24).build());
				a.getTcPr().setHideMark(new org.docx4j.wml.BooleanDefaultTrue());
				b.getTcPr().setHideMark(new org.docx4j.wml.BooleanDefaultTrue());
				t6.rowOf(null, null, a, b);
			}
			d.add(t6.build());
			d.para("after the tables. " + prose(1)).before(240).add();
			return d.pkg();
		}));

		/*
		 * J14: what a section's w:vAlign counts as the block it aligns.  §7's s75 makes
		 * w:vAlign a display-align on fo:region-body, and a corpus document's
		 * centred title section is then a uniform +5.9pt low over every line, with an
		 * identical block height (316.6 against 316.9): its last block is
		 * space-after="10pt" and FOP counts that 10pt inside the aligned content where
		 * Word appears not to.  Whether Word counts it has never been measured.
		 *
		 * Each alignment gets three sections: one whose last block is a paragraph with
		 * 24pt space-after, a control whose last paragraph has none - so the 24pt can be
		 * read as a difference rather than against an absolute - and one whose last block
		 * is a table.  The first two carry the w:sectPr on the spaced paragraph itself,
		 * which is where Word puts it and which keeps that paragraph the section's last
		 * block; a table cannot carry a w:sectPr, so the table sections end in the empty
		 * paragraph Word requires after a table, which has no spacing of its own.
		 *
		 * Every section is short, so the alignment has somewhere to move the content to.
		 */
		PROBES.add(new Probe("section-valign-bottom",
				"w:vAlign bottom, center, both and top on short sections whose last "
				+ "paragraph has 24pt space-after, on controls whose last paragraph has "
				+ "none, and on sections whose last block is a table; plus a bottom-aligned "
				+ "section whose first paragraph has 24pt space-before", () -> {
			Doc d = Doc.create(15);
			String[] aligns = { "bottom", "center", "both", "top" };
			int s = 0;
			for (String a : aligns) {
				// (i) the last block is a paragraph with 24pt space-after, and it carries
				//     the w:sectPr itself
				s++;
				d.verticalAlignment(a);
				d.para("V" + s + ": this section is w:vAlign " + a + " and its last block is "
						+ "a paragraph whose w:spacing w:after is 24pt. "
						+ prose(2, s)).after(240).add();
				P last = d.para("V" + s + " last paragraph, w:after 24pt. " + prose(1, s))
						.after(480).add();
				d.endSectionOn(last, "nextPage");

				// (ii) the control: the same section with no space-after at all
				s++;
				d.verticalAlignment(a);
				d.para("V" + s + ": the control for V" + (s - 1) + " - w:vAlign " + a
						+ ", and its last paragraph has no space-after at all. "
						+ prose(2, s)).after(240).add();
				P lastCtl = d.para("V" + s + " last paragraph, w:after 0. " + prose(1, s))
						.after(0).add();
				d.endSectionOn(lastCtl, "nextPage");

				// (iii) the last block is a table, followed by the empty paragraph Word
				//       requires after one; that paragraph carries the w:sectPr
				s++;
				d.verticalAlignment(a);
				d.para("V" + s + ": w:vAlign " + a + " again, and this section's last block "
						+ "is a table rather than a paragraph. The empty paragraph Word "
						+ "requires after a table follows it, and carries the w:sectPr. "
						+ prose(2, s)).after(240).add();
				Doc.Table t = new Doc.Table(4500, 4500);
				t.row(SERIF, 24, false, "V" + s + " row one, left", "V" + s + " row one, right");
				t.row(SERIF, 24, false, "V" + s + " row two, left", "V" + s + " row two, right");
				d.add(t.build());
				d.endSection("nextPage", 0);
			}
			// (iv) the other end of the same question: does a bottom-aligned section count
			//      its FIRST block's space-before?
			s++;
			d.verticalAlignment("bottom");
			d.para("V" + s + ": w:vAlign bottom, and this section's FIRST paragraph carries "
					+ "24pt space-before rather than its last carrying space-after. "
					+ prose(2, s)).before(480).after(240).add();
			P lastBefore = d.para("V" + s + " last paragraph, no spacing. " + prose(1, s))
					.after(0).add();
			d.endSectionOn(lastBefore, "nextPage");

			// the document's last section, where the w:vAlign is on the body sectPr rather
			// than on a break paragraph
			s++;
			d.verticalAlignment("bottom");
			d.para("V" + s + ": the document's last section, w:vAlign bottom, so the "
					+ "w:vAlign is on the body sectPr. " + prose(2, s)).after(240).add();
			d.para("V" + s + " last paragraph, w:after 24pt. " + prose(1, s)).after(480).add();
			return d.pkg();
		}));

		/* How much of a collapsed top border Word reserves above the first row's
		 * content.  A collapsed border is centred on the boundary it draws, so FOP
		 * charges half of it to each of the two cells it separates - and at the top of a
		 * table the outer half falls outside the table, leaving ~0 reserved.  Two
		 * independent measurements of real documents disagree on the amount (one a flat
		 * 2 x half the width, one 1.3 x it), which is why nothing is shipped for it: page
		 * 1's first four baselines here settle it.
		 *
		 * A: one 0.5pt border, the table the very first block of the body - the plain
		 *    case, and the one FOP under-reserves most visibly.
		 * B: the same table after a paragraph - is the top of the body special at all?
		 * C: two tables stacked with nothing between them, so their bottom and top
		 *    borders coincide; and the second one's row-1 baseline says whether Word
		 *    reserves one border there or two.
		 * D: an outer 0.5pt-bordered table whose first cell opens with a nested table
		 *    carrying its own 0.5pt borders - two coincident borders in the other
		 *    arrangement.
		 * E: the same as A at 1pt (sz 8), so the reserve can be read as a proportion of
		 *    the border width rather than as a constant. */
		PROBES.add(new Probe("table-first-row-border",
				"a collapsed 0.5pt table border at the very top of the body, the same "
				+ "after a paragraph, two tables stacked, a nested table's border on the "
				+ "outer one's, and a 1pt border", () -> {
			Doc d = Doc.create(15);

			// A: the table is the first block of the body
			Doc.Table a = new Doc.Table(4000, 4000).fixedLayout().borders(4);
			a.row(SERIF, 24, false, "A1 top of body sz4", "A1 right");
			a.row(SERIF, 24, false, "A2 second row", "A2 right");
			d.add(a.build());
			d.para("A after the table. " + prose(1)).before(240).after(240).add();

			// B: a paragraph first, then the same table
			d.pageBreak();
			d.para("B before the table, one line. " + prose(1, 1)).after(240).add();
			Doc.Table b = new Doc.Table(4000, 4000).fixedLayout().borders(4);
			b.row(SERIF, 24, false, "B1 after a paragraph", "B1 right");
			b.row(SERIF, 24, false, "B2 second row", "B2 right");
			d.add(b.build());
			d.para("B after the table. " + prose(1, 2)).before(240).add();

			// C: two tables stacked, their borders coincident
			d.pageBreak();
			Doc.Table c1 = new Doc.Table(4000, 4000).fixedLayout().borders(4);
			c1.row(SERIF, 24, false, "C1 upper table", "C1 right");
			c1.row(SERIF, 24, false, "C2 upper second", "C2 right");
			d.add(c1.build());
			Doc.Table c2 = new Doc.Table(4000, 4000).fixedLayout().borders(4);
			c2.row(SERIF, 24, false, "C3 lower table", "C3 right");
			c2.row(SERIF, 24, false, "C4 lower second", "C4 right");
			d.add(c2.build());
			d.para("C after the tables. " + prose(1, 3)).before(240).add();

			// D: a nested table's top border on the outer table's own
			d.pageBreak();
			Doc.Table inner = new Doc.Table(1800, 1800).fixedLayout().borders(4);
			inner.row(SERIF, 24, false, "D1 nested", "D1 right");
			inner.row(SERIF, 24, false, "D2 nested", "D2 right");
			Doc.Table outer = new Doc.Table(4000, 4000).fixedLayout().borders(4);
			outer.rowOf(null, null,
					outer.cellWith(inner.build(), "D3 after the nested table", SERIF, 24),
					outer.cell("D3 outer right", SERIF, 24, 1, 4000));
			outer.row(SERIF, 24, false, "D4 outer second row", "D4 right");
			d.add(outer.build());
			d.para("D after the table. " + prose(1, 4)).before(240).add();

			// E: the same as A, at twice the border width
			d.pageBreak();
			Doc.Table e = new Doc.Table(4000, 4000).fixedLayout().borders(8);
			e.row(SERIF, 24, false, "E1 sz8 border", "E1 right");
			e.row(SERIF, 24, false, "E2 second row", "E2 right");
			d.add(e.build());
			d.para("E after the table. " + prose(1, 5)).before(240).add();

			return d.pkg();
		}));
	}


	/**
	 * §6.1's grid edge where the cap min(shift, max(0, w:tblInd)) and the corpus
	 * disagree: a grid-sized table at a negative w:tblInd, and a fixed-layout table with
	 * no w:tblInd at all beside its autofit twin, each with Word's default cell margins
	 * and with the table's own w:tblCellMar 108, one case a page.
	 */
	private static Probe gridEdgeSignedProbe(int compatMode) {
		return new Probe("table-grid-edge-signed-compat" + compatMode,
				"grid-sized tables at w:tblInd -108 and -360, and a table with no w:tblInd "
				+ "fixed and autofit, with default and with 108-twip cell margins, "
				+ "compatibilityMode " + compatMode, () -> {
			Doc d = Doc.create(compatMode);
			int page = 0;
			// (a) a negative w:tblInd, which the signed cap cancels the shift for
			for (int ind : new int[] { -108, -360 }) {
				for (int mar = 0; mar < 2; mar++) {
					if (page++ > 0) d.pageBreak();
					d.para("w:tblInd " + ind + ", "
							+ (mar == 0 ? "Word's default cell margins" : "w:tblCellMar 108")
							+ ". The lines of this paragraph start on the text margin. "
							+ prose(2, page)).after(240).add();
					Doc.Table t = new Doc.Table(4000, 4000).indent(ind);
					if (mar == 1) t.cellMargins(108, 0);
					t.row(SERIF, 24, false, "IND" + ind + (mar == 1 ? " margin 108" : ""), "right");
					d.add(t.build());
					d.para("after the table. " + prose(1, page)).before(240).add();
				}
			}
			// (b) no w:tblInd at all, fixed layout and autofit
			for (int fixed = 1; fixed >= 0; fixed--) {
				for (int mar = 0; mar < 2; mar++) {
					d.pageBreak();
					d.para("no w:tblInd at all, " + (fixed == 1 ? "w:tblLayout fixed" : "autofit")
							+ ", " + (mar == 0 ? "Word's default cell margins" : "w:tblCellMar 108")
							+ ". " + prose(2, page)).after(240).add();
					Doc.Table t = new Doc.Table(4000, 4000);
					if (fixed == 1) t.fixedLayout();
					if (mar == 1) t.cellMargins(108, 0);
					t.row(SERIF, 24, false, (fixed == 1 ? "FIXED" : "AUTOFIT")
							+ (mar == 1 ? " margin 108" : ""), "right");
					d.add(t.build());
					d.para("after the table. " + prose(1, page)).before(240).add();
					page++;
				}
			}
			return d.pkg();
		});
	}

	/** One right stop at the right margin with a dot leader, which is what makes a lone
	 *  tab visible: the dots it draws are as tall as the tab's own font. */
	private static Doc.Para leaderStop(Doc.Para p) {
		return p.tabStop(9000, org.docx4j.wml.STTabJc.RIGHT, org.docx4j.wml.STTabTlc.DOT);
	}

	/**
	 * A two-row table whose left cell holds a 24pt inline picture: in row A the picture
	 * cell is the taller of the two, in row B the text cell is, and the picture cell also
	 * holds a line of text.  {@code vAlign} is written on every cell ("center"), or on
	 * none when null.
	 */
	private static Tbl pictureCellTable(Doc d, String tag, String vAlign) throws Exception {
		Doc.Table t = new Doc.Table(3000, 6000);
		P picOnly = Doc.plainParagraph("", SERIF, 20);
		picOnly.getContent().clear();
		picOnly.getContent().add(d.inlineImage(200, 80, 1200));
		t.rowOf(null, null,
				t.cellOf(3000, vAlign, picOnly),
				t.cellOf(6000, vAlign,
						Doc.plainParagraph(tag + " A: one line beside a 24pt picture", SERIF, 20)));
		P picAndText = Doc.plainParagraph("", SERIF, 20);
		picAndText.getContent().clear();
		picAndText.getContent().add(d.inlineImage(200, 80, 1200));
		t.rowOf(null, null,
				t.cellOf(3000, vAlign, picAndText,
						Doc.plainParagraph(tag + " B: text under the picture", SERIF, 20)),
				t.cellOf(6000, vAlign,
						Doc.plainParagraph(tag + " B line 1", SERIF, 20),
						Doc.plainParagraph(tag + " B line 2", SERIF, 20),
						Doc.plainParagraph(tag + " B line 3", SERIF, 20),
						Doc.plainParagraph(tag + " B line 4", SERIF, 20)));
		return t.build();
	}

	/** The run in italics, which is what makes the FO exporter wrap the picture in an
	 *  fo:inline and so give its block a line box of its own. */
	private static org.docx4j.wml.R italic(org.docx4j.wml.R r) {
		org.docx4j.wml.RPr rpr = Doc.F.createRPr();
		rpr.setI(new org.docx4j.wml.BooleanDefaultTrue());
		r.setRPr(rpr);
		return r;
	}
	/**
	 * §6.1's grid edge below mode 14: w:tblInd 108 with Word's default cell margins and
	 * with the table's own, at the top level and nested in a cell.  Since 17.1.0 the
	 * shift is applied in mode 14 alone, which no Word golden has confirmed for the older
	 * modes (§6.1); this is that measurement.
	 */
	private static Probe gridEdgeNestedProbe(int compatMode) {
		return new Probe("table-grid-edge-compat" + compatMode,
				"w:tblInd 108 with default and with 108-twip cell margins, top-level and "
				+ "nested in a cell, compatibilityMode " + compatMode, () -> {
			Doc d = Doc.create(compatMode);

			d.para("top level, default cell margins. " + prose(1)).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(108)
					.row(SERIF, 24, true, "default margins", "right").build());

			d.para("top level, w:tblCellMar 108. " + prose(1, 1)).before(240).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(108).cellMargins(108, 0)
					.row(SERIF, 24, true, "cellMar 108", "right").build());

			d.para("nested, both levels default margins. " + prose(1, 2)).before(240).after(240).add();
			Doc.Table outer = new Doc.Table(4000, 4000).indent(108);
			Tbl inner = new Doc.Table(1800, 1800)
					.row(SERIF, 24, true, "nested A", "nested B").build();
			outer.rowOf(null, null, outer.cellWith(inner, "", SERIF, 24),
					outer.cell("outer right", SERIF, 24, 1, null));
			d.add(outer.build());

			d.para("nested, w:tblCellMar 108 on both. " + prose(1, 3)).before(240).after(240).add();
			Doc.Table outer2 = new Doc.Table(4000, 4000).indent(108).cellMargins(108, 0);
			Tbl inner2 = new Doc.Table(1800, 1800).cellMargins(108, 0)
					.row(SERIF, 24, true, "nested C", "nested D").build();
			outer2.rowOf(null, null, outer2.cellWith(inner2, "", SERIF, 24),
					outer2.cell("outer right", SERIF, 24, 1, null));
			d.add(outer2.build());

			d.para("after. " + prose(1, 4)).before(240).add();
			return d.pkg();
		});
	}

	/** A corpus table of contents' stops: three plain left stops and a right stop with a
	 *  dot leader at the right margin.  The corpus TOC's own right stop is 9990 twips;
	 *  this page's content is 9026 wide, so the stop is 9000 - a stop past the right
	 *  indent is the tab-clamp-right probe's question, not this one's. */
	private static Doc.Para tocStops(Doc.Para p) {
		return p.tabStop(360, org.docx4j.wml.STTabJc.LEFT)
				.tabStop(540, org.docx4j.wml.STTabJc.LEFT)
				.tabStop(851, org.docx4j.wml.STTabJc.LEFT)
				.tabStop(9000, org.docx4j.wml.STTabJc.RIGHT, org.docx4j.wml.STTabTlc.DOT);
	}

	/** Another corpus table of contents' stops: one left stop and a right dot stop at the
	 *  right margin (the corpus's own are 1320 and 9350, on a Letter-width page whose
	 *  content edge is 540pt). */
	private static Doc.Para tocEntryStops(Doc.Para p) {
		return p.tabStop(1320, org.docx4j.wml.STTabJc.LEFT)
				.tabStop(9020, org.docx4j.wml.STTabJc.RIGHT, org.docx4j.wml.STTabTlc.DOT);
	}

	/**
	 * Where Word puts an autofit table's grid edge when the table declares its own
	 * cell margins, under one compatibility mode.  §6.1's rule (below mode 15 the
	 * first column's text lands on the margin + w:tblInd; from mode 15 the grid edge
	 * does) was measured with Word's default margins only.
	 */
	private static Probe gridEdgeProbe(int compatMode) {
		return new Probe("table-grid-edge-compat" + compatMode,
				"w:tblInd 108 with default, 108 and 72 twip cell margins, autofit and fixed,"
				+ " compatibilityMode " + compatMode, () -> {
			Doc d = Doc.create(compatMode);
			d.para("default cell margins. " + prose(1)).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(108)
					.row(SERIF, 24, true, "default margins", "right").build());

			d.para("w:tblCellMar 108. " + prose(1, 1)).before(240).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(108).cellMargins(108, 0)
					.row(SERIF, 24, true, "cellMar 108", "right").build());

			d.para("w:tblCellMar 72. " + prose(1, 2)).before(240).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(108).cellMargins(72, 0)
					.row(SERIF, 24, true, "cellMar 72", "right").build());

			d.para("fixed layout, w:tblCellMar 108. " + prose(1, 3)).before(240).after(240).add();
			d.add(new Doc.Table(4000, 4000).fixedLayout().indent(108).cellMargins(108, 0)
					.row(SERIF, 24, false, "fixed cellMar 108", "right").build());

			d.para("after. " + prose(1, 4)).before(240).add();
			return d.pkg();
		});
	}

	/** A run holding a right w:ptab relative to the margin. */
	private static org.docx4j.wml.R rightPtab() {
		org.docx4j.wml.R r = Doc.F.createR();
		org.docx4j.wml.R.Ptab ptab = Doc.F.createRPtab();
		ptab.setAlignment(org.docx4j.wml.STPTabAlignment.RIGHT);
		ptab.setRelativeTo(org.docx4j.wml.STPTabRelativeTo.MARGIN);
		ptab.setLeader(org.docx4j.wml.STPTabLeader.NONE);
		r.getContent().add(ptab);
		return r;
	}

	/**
	 * Where Word puts the grid edge of an autofit table: with no w:tblInd at all,
	 * with w:tblInd 0, and with w:tblInd 108, under one compatibility mode.  Word's
	 * default cell margins apply (no w:tblCellMar), so the difference between the
	 * cases is the whole question.
	 */
	private static Probe tableIndentProbe(int compatMode) {
		return new Probe("table-indent-compat" + compatMode,
				"autofit 2-column tables with no w:tblInd, w:tblInd 0 and w:tblInd 108,"
				+ " default cell margins, compatibilityMode " + compatMode, () -> {
			Doc d = Doc.create(compatMode);
			d.para("no w:tblInd. " + prose(1)).after(240).add();
			d.add(new Doc.Table(4000, 4000)
					.row(SERIF, 24, true, "no tblInd left", "no tblInd right").build());
			d.para("w:tblInd 0. " + prose(1, 1)).before(240).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(0)
					.row(SERIF, 24, true, "tblInd 0 left", "tblInd 0 right").build());
			d.para("w:tblInd 108. " + prose(1, 2)).before(240).after(240).add();
			d.add(new Doc.Table(4000, 4000).indent(108)
					.row(SERIF, 24, true, "tblInd 108 left", "tblInd 108 right").build());
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		});
	}

	/** A w:numPr naming {@code numId} and no w:ilvl at all - the shape Word writes on a
	 *  paragraph style linked to a list. */
	/** A three-level decimal w:abstractNum, Word's usual indents, no rPr and no style links. */
	private static String abstractDecimal(int abstractNumId) {
		return "<w:abstractNum w:abstractNumId=\"" + abstractNumId + "\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
				+ Doc.decimalLevel(0, null, 720, 360)
				+ Doc.decimalLevel(1, null, 1440, 360)
				+ Doc.decimalLevel(2, null, 2160, 360)
				+ "</w:abstractNum>";
	}

	/** A four-level list for numbering-linked-level-other-style: labels {@code <list><ilvl>-<n>}
	 *  (A0-1, A1-1 ..), so the label names the list, the level and the counter; each level
	 *  linked by {@code w:pStyle} to the style given for it, or to none where null; indents
	 *  720 a level, hanging 720. */
	private static String linkedAbstract(int abstractNumId, String list, String... links) {
		StringBuilder sb = new StringBuilder("<w:abstractNum w:abstractNumId=\"" + abstractNumId
				+ "\"><w:multiLevelType w:val=\"multilevel\"/>");
		for (int ilvl = 0; ilvl < links.length; ilvl++) {
			sb.append("<w:lvl w:ilvl=\"" + ilvl + "\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>");
			if (links[ilvl] != null) sb.append("<w:pStyle w:val=\"" + links[ilvl] + "\"/>");
			sb.append("<w:lvlText w:val=\"" + list + ilvl + "-%" + (ilvl + 1) + "\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"" + (720 + 720 * ilvl) + "\" w:hanging=\"720\"/></w:pPr></w:lvl>");
		}
		return sb.append("</w:abstractNum>").toString();
	}

	/** A w:num with no overrides. */
	private static String num(int numId, int abstractNumId) {
		return "<w:num w:numId=\"" + numId + "\"><w:abstractNumId w:val=\"" + abstractNumId + "\"/></w:num>";
	}

	/** A three-level list whose labels show every counter (%1. / %1.%2. / %1.%2.%3.) and
	 *  whose level 2 carries {@code w:lvlRestart} with the given value. */
	private static String restartAbstract(int abstractNumId, int lvlRestart) {
		StringBuilder sb = new StringBuilder("<w:abstractNum w:abstractNumId=\"" + abstractNumId
				+ "\"><w:multiLevelType w:val=\"multilevel\"/>");
		String[] text = { "%1.", "%1.%2.", "%1.%2.%3." };
		for (int ilvl = 0; ilvl < 3; ilvl++) {
			sb.append("<w:lvl w:ilvl=\"" + ilvl + "\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/>");
			if (ilvl == 2) sb.append("<w:lvlRestart w:val=\"" + lvlRestart + "\"/>");
			sb.append("<w:lvlText w:val=\"" + text[ilvl] + "\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"" + (720 + 720 * ilvl) + "\" w:hanging=\"720\"/></w:pPr></w:lvl>");
		}
		return sb.append("</w:abstractNum>").toString();
	}

	/** Three one-line numbered paragraphs (w:num 70, level 0) for the stories probe. */
	private static List<P> items(Doc d, String text) throws Exception {
		List<P> list = new ArrayList<>();
		for (int k = 1; k <= 3; k++) list.add(d.para(text).numPr(70, 0).build());
		return list;
	}

	// ---------------------------------------------------------------- CR-015 styles-* helpers

	/** The w:rPr of a style in the styles part, created if the style has none. */
	private static org.docx4j.wml.RPr styleRPr(Doc d, String styleId) {
		org.docx4j.wml.Style s = d.mdp().getStyleDefinitionsPart().getStyleById(styleId);
		if (s.getRPr() == null) s.setRPr(Doc.F.createRPr());
		return s.getRPr();
	}

	/** A character style based on DefaultParagraphFont with the given run properties. */
	private static void addCharacterStyle(Doc d, String styleId, java.util.function.Consumer<org.docx4j.wml.RPr> rPrCustomiser) {
		org.docx4j.wml.Style s = Doc.F.createStyle();
		s.setType("character");
		s.setStyleId(styleId);
		org.docx4j.wml.Style.Name n = Doc.F.createStyleName();
		n.setVal(styleId);
		s.setName(n);
		org.docx4j.wml.Style.BasedOn b = Doc.F.createStyleBasedOn();
		b.setVal("DefaultParagraphFont");
		s.setBasedOn(b);
		org.docx4j.wml.RPr rpr = Doc.F.createRPr();
		rPrCustomiser.accept(rpr);
		s.setRPr(rpr);
		d.mdp().getStyleDefinitionsPart().getJaxbElement().getStyle().add(s);
	}

	/** A table style stating only w:tblInd 0 (so it is not empty), optionally based on another. */
	private static void addTableStyle(Doc d, String styleId, String basedOn) {
		org.docx4j.wml.Style s = Doc.F.createStyle();
		s.setType("table");
		s.setStyleId(styleId);
		org.docx4j.wml.Style.Name n = Doc.F.createStyleName();
		n.setVal(styleId);
		s.setName(n);
		if (basedOn != null) {
			org.docx4j.wml.Style.BasedOn b = Doc.F.createStyleBasedOn();
			b.setVal(basedOn);
			s.setBasedOn(b);
		}
		org.docx4j.wml.CTTblPrBase tblPr = Doc.F.createCTTblPrBase();
		org.docx4j.wml.TblWidth ind = Doc.F.createTblWidth();
		ind.setW(BigInteger.ZERO);
		ind.setType("dxa");
		tblPr.setTblInd(ind);
		s.setTblPr(tblPr);
		d.mdp().getStyleDefinitionsPart().getJaxbElement().getStyle().add(s);
	}

	/** A {@code w:tblStylePr} conditional format on an existing table style: the run
	 *  properties the style applies to the cells of that region only (firstCol, firstRow,
	 *  ...).  This is the level 14924's spurious weight comes from.
	 *  @since 17.2.0 (CR-001 batch 48, the toggle-levels probe) */
	private static void addTableStyleCondition(Doc d, String styleId,
			org.docx4j.wml.STTblStyleOverrideType type,
			java.util.function.Consumer<org.docx4j.wml.RPr> rPrCustomiser) {
		org.docx4j.wml.Style s = d.mdp().getStyleDefinitionsPart().getStyleById(styleId);
		org.docx4j.wml.CTTblStylePr cond = Doc.F.createCTTblStylePr();
		cond.setType(type);
		org.docx4j.wml.RPr rpr = Doc.F.createRPr();
		rPrCustomiser.accept(rpr);
		cond.setRPr(rpr);
		s.getTblStylePr().add(cond);
	}

	private static void tableStyle(Tbl tbl, String styleId) {
		org.docx4j.wml.CTTblPrBase.TblStyle ts = Doc.F.createCTTblPrBaseTblStyle();
		ts.setVal(styleId);
		tbl.getTblPr().setTblStyle(ts);
	}

	/** A run carrying exactly the run properties the customiser sets, and no w:rPr at all when it is null. */
	private static R bareRun(String text, java.util.function.Consumer<org.docx4j.wml.RPr> customiser) {
		R r = Doc.F.createR();
		if (customiser != null) {
			org.docx4j.wml.RPr rpr = Doc.F.createRPr();
			customiser.accept(rpr);
			r.setRPr(rpr);
		}
		org.docx4j.wml.Text t = Doc.F.createText();
		t.setValue(text);
		t.setSpace("preserve");
		r.getContent().add(t);
		return r;
	}

	private static java.util.function.Consumer<org.docx4j.wml.RPr> rStyle(String styleId) {
		return rpr -> {
			org.docx4j.wml.RStyle rs = Doc.F.createRStyle();
			rs.setVal(styleId);
			rpr.setRStyle(rs);
		};
	}

	/** One w:rPr-less run, no direct w:spacing, no list label, in the given style (none when null). */
	private static P stylesPara(Doc d, String pStyle, String text) {
		Doc.Para para = d.para().noLabel().inheritSpacing().bareText(text);
		if (pStyle != null) para.style(pStyle);
		return para.add();
	}

	/** A w:numPr stating whichever of w:numId and w:ilvl is not null. */
	private static PPrBase.NumPr numPrOf(Integer numId, Integer ilvl) {
		PPrBase.NumPr np = Doc.F.createPPrBaseNumPr();
		if (ilvl != null) {
			PPrBase.NumPr.Ilvl lvl = Doc.F.createPPrBaseNumPrIlvl();
			lvl.setVal(BigInteger.valueOf(ilvl));
			np.setIlvl(lvl);
		}
		if (numId != null) {
			PPrBase.NumPr.NumId id = Doc.F.createPPrBaseNumPrNumId();
			id.setVal(BigInteger.valueOf(numId));
			np.setNumId(id);
		}
		return np;
	}

	/** A two-level decimal list: %1. at 720/360 and %1.%2. at 1440/360. */
	private static String twoLevelAbstract(int abstractNumId) {
		return "<w:abstractNum w:abstractNumId=\"" + abstractNumId + "\"><w:multiLevelType w:val=\"multilevel\"/>"
				+ "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.\"/>"
				+ "<w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr></w:lvl>"
				+ "<w:lvl w:ilvl=\"1\"><w:start w:val=\"1\"/><w:numFmt w:val=\"decimal\"/><w:lvlText w:val=\"%1.%2.\"/>"
				+ "<w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"1440\" w:hanging=\"360\"/></w:pPr></w:lvl>"
				+ "</w:abstractNum>";
	}

	private static PPrBase.NumPr numPr(int numId) {
		PPrBase.NumPr np = Doc.F.createPPrBaseNumPr();
		PPrBase.NumPr.NumId id = Doc.F.createPPrBaseNumPrNumId();
		id.setVal(BigInteger.valueOf(numId));
		np.setNumId(id);
		return np;
	}


	// ---------------------------------------------------------------- CR-030 tables-* helpers

	/** A table of rows x widths.length empty cells (cellAdd fills them), naming styleId (none
	 *  when null), with direct single borders and w:tblLook 0620: first row on, the last row,
	 *  both columns and both bandings off.  Written as XML so that nothing in it formats text. */
	private static Tbl tablesProbeTable(String styleId, int rows, int... widths) throws Exception {
		StringBuilder x = new StringBuilder("<w:tbl xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:tblPr>");
		if (styleId != null) x.append("<w:tblStyle w:val=\"").append(styleId).append("\"/>");
		x.append("<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblBorders>");
		for (String side : new String[] { "top", "left", "bottom", "right", "insideH", "insideV" }) {
			x.append("<w:").append(side).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>");
		}
		x.append("</w:tblBorders><w:tblLook w:val=\"0620\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" "
				+ "w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"1\"/></w:tblPr><w:tblGrid>");
		for (int w : widths) x.append("<w:gridCol w:w=\"").append(w).append("\"/>");
		x.append("</w:tblGrid>");
		for (int r = 0; r < rows; r++) {
			x.append("<w:tr>");
			for (int w : widths) {
				x.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(w).append("\" w:type=\"dxa\"/></w:tcPr></w:tc>");
			}
			x.append("</w:tr>");
		}
		x.append("</w:tbl>");
		return (Tbl) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(x.toString()));
	}

	/** The banding probes' table style: band1Horz bold with grey shading, firstRow italic,
	 *  and w:tblStyleRowBandSize where rowBandSize is given. */
	private static void addBandsProbeStyle(Doc d, String styleId, Integer rowBandSize) {
		addBandProbeStyle(d, styleId, org.docx4j.wml.STTblStyleOverrideType.FIRST_ROW,
				org.docx4j.wml.STTblStyleOverrideType.BAND_1_HORZ, rowBandSize, null);
	}

	/** A banding probe's table style: the band condition bold with grey shading, the first
	 *  condition italic, and the band sizes where given. */
	private static void addBandProbeStyle(Doc d, String styleId, org.docx4j.wml.STTblStyleOverrideType first,
			org.docx4j.wml.STTblStyleOverrideType band, Integer rowBandSize, Integer colBandSize) {
		addTableStyle(d, styleId, null);
		addTableStyleCondition(d, styleId, first, rpr -> rpr.setI(Doc.F.createBooleanDefaultTrue()));
		addTableStyleCondition(d, styleId, band, Doc::bold);
		org.docx4j.wml.Style ts = d.mdp().getStyleDefinitionsPart().getStyleById(styleId);
		for (org.docx4j.wml.CTTblStylePr cond : ts.getTblStylePr()) {
			if (cond.getType() == band) {
				org.docx4j.wml.TcPr tcPr = Doc.F.createTcPr();
				org.docx4j.wml.CTShd shd = Doc.F.createCTShd();
				shd.setVal(org.docx4j.wml.STShd.CLEAR);
				shd.setColor("auto");
				shd.setFill("D9D9D9");
				tcPr.setShd(shd);
				cond.setTcPr(tcPr);
			}
		}
		if (rowBandSize != null) {
			org.docx4j.wml.CTTblPrBase.TblStyleRowBandSize size = Doc.F.createCTTblPrBaseTblStyleRowBandSize();
			size.setVal(BigInteger.valueOf(rowBandSize.intValue()));
			ts.getTblPr().setTblStyleRowBandSize(size);
		}
		if (colBandSize != null) {
			org.docx4j.wml.CTTblPrBase.TblStyleColBandSize size = Doc.F.createCTTblPrBaseTblStyleColBandSize();
			size.setVal(BigInteger.valueOf(colBandSize.intValue()));
			ts.getTblPr().setTblStyleColBandSize(size);
		}
	}

	/** tables-banding-col-band-size's table: two rows of six cells under the style,
	 *  w:tblLook with the first column and column banding on and nothing else, the table's own
	 *  w:tblStyleColBandSize where colBandSize is given.  No w:cnfStyle. */
	private static Tbl colBandsProbeTable(String letter, String styleId, Integer colBandSize) throws Exception {
		StringBuilder x = new StringBuilder("<w:tbl xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:tblPr>"
				+ "<w:tblStyle w:val=\"" + styleId + "\"/>"
				+ (colBandSize == null ? "" : "<w:tblStyleColBandSize w:val=\"" + colBandSize + "\"/>")
				+ "<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblBorders>");
		for (String side : new String[] { "top", "left", "bottom", "right", "insideH", "insideV" }) {
			x.append("<w:").append(side).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>");
		}
		x.append("</w:tblBorders><w:tblLook w:val=\"0280\" w:firstRow=\"0\" w:lastRow=\"0\" w:firstColumn=\"1\" "
				+ "w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"0\"/></w:tblPr><w:tblGrid>");
		for (int c = 1; c <= 6; c++) x.append("<w:gridCol w:w=\"1500\"/>");
		x.append("</w:tblGrid>");
		for (int r = 1; r <= 2; r++) {
			x.append("<w:tr>");
			for (int c = 1; c <= 6; c++) {
				x.append("<w:tc><w:tcPr><w:tcW w:w=\"1500\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>(")
						.append(letter).append(") c").append(c).append("</w:t></w:r></w:p></w:tc>");
			}
			x.append("</w:tr>");
		}
		x.append("</w:tbl>");
		return (Tbl) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(x.toString()));
	}

	/** The banding probes' table: six rows of two cells under the style, w:tblLook with the
	 *  first row and row banding on and nothing else; rows 2 and 3 merged vertically in the
	 *  first column, and in the second too where fullyMerged, which leaves row 3 no cell of
	 *  its own; the table's own w:tblStyleRowBandSize where rowBandSize is given.  No
	 *  w:cnfStyle, so Word places the bands itself. */
	private static Tbl bandsProbeTable(String letter, String styleId, boolean fullyMerged, Integer rowBandSize) throws Exception {
		StringBuilder x = new StringBuilder("<w:tbl xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:tblPr>"
				+ "<w:tblStyle w:val=\"" + styleId + "\"/>"
				+ (rowBandSize == null ? "" : "<w:tblStyleRowBandSize w:val=\"" + rowBandSize + "\"/>")
				+ "<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblBorders>");
		for (String side : new String[] { "top", "left", "bottom", "right", "insideH", "insideV" }) {
			x.append("<w:").append(side).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>");
		}
		x.append("</w:tblBorders><w:tblLook w:val=\"0420\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" "
				+ "w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"1\"/></w:tblPr>"
				+ "<w:tblGrid><w:gridCol w:w=\"4500\"/><w:gridCol w:w=\"4500\"/></w:tblGrid>");
		for (int r = 1; r <= 6; r++) {
			x.append("<w:tr>");
			for (int c = 1; c <= 2; c++) {
				boolean merged = c == 1 || fullyMerged;
				String vMerge = !merged || (r != 2 && r != 3) ? "" : (r == 2 ? "<w:vMerge w:val=\"restart\"/>" : "<w:vMerge/>");
				String text = (r == 3 && merged) ? "" : "(" + letter + ") row " + r + (r == 2 && merged ? ", merged down" : "");
				x.append("<w:tc><w:tcPr><w:tcW w:w=\"4500\" w:type=\"dxa\"/>").append(vMerge).append("</w:tcPr><w:p>");
				if (text.length() > 0) x.append("<w:r><w:t>").append(text).append("</w:t></w:r>");
				x.append("</w:p></w:tc>");
			}
			x.append("</w:tr>");
		}
		x.append("</w:tbl>");
		return (Tbl) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(x.toString()));
	}

	/** Appends the paragraphs to the cell at row r, column c. */
	private static void cellAdd(Tbl tbl, int r, int c, P... ps) {
		org.docx4j.wml.Tr tr = (org.docx4j.wml.Tr) org.docx4j.XmlUtils.unwrap(tbl.getContent().get(r));
		org.docx4j.wml.Tc tc = (org.docx4j.wml.Tc) org.docx4j.XmlUtils.unwrap(tr.getContent().get(c));
		for (P p : ps) tc.getContent().add(p);
	}

	/** stylesPara's paragraph, built but not added to the body. */
	private static P tablesPara(Doc d, String pStyle, String text) {
		Doc.Para para = d.para().noLabel().inheritSpacing().bareText(text);
		if (pStyle != null) para.style(pStyle);
		return para.build();
	}

	/** A paragraph of text with a text box anchored after it, the box holding one plain paragraph. */
	private static P boxPara(Doc d, String text, String boxText) throws Exception {
		List<P> inside = new ArrayList<>();
		inside.add(tablesPara(d, null, boxText));
		String xml = Doc.paragraphsXml(inside);
		return d.para().noLabel().inheritSpacing().bareText(text).run(d.textBox(4500, 900, xml, xml)).build();
	}

	private static org.docx4j.wml.RPr rPrOf(org.docx4j.wml.Style s) {
		if (s.getRPr() == null) s.setRPr(Doc.F.createRPr());
		return s.getRPr();
	}

	private static org.docx4j.wml.PPr pPrOf(org.docx4j.wml.Style s) {
		if (s.getPPr() == null) s.setPPr(Doc.F.createPPr());
		return s.getPPr();
	}

	private static void styleName(org.docx4j.wml.Style s, String name) {
		org.docx4j.wml.Style.Name n = Doc.F.createStyleName();
		n.setVal(name);
		s.setName(n);
	}

	private static PPrBase.Spacing spacingAfter(int twips) {
		PPrBase.Spacing sp = Doc.F.createPPrBaseSpacing();
		sp.setAfter(BigInteger.valueOf(twips));
		return sp;
	}

	private static org.docx4j.wml.Jc jc(org.docx4j.wml.JcEnumeration val) {
		org.docx4j.wml.Jc jc = Doc.F.createJc();
		jc.setVal(val);
		return jc;
	}

	/** tables-renamed-default-margins and -nomargins: the default table style renamed My
	 *  Default, with cell margins of 300 or none, under three tables. */
	private static WordprocessingMLPackage renamedDefaultProbe(boolean margins300) throws Exception {
		Doc d = Doc.create(15);
		d.documentDefaultRun(SERIF, 24);
		org.docx4j.wml.Style tn = d.mdp().getStyleDefinitionsPart().getDefaultTableStyle();
		styleName(tn, "My Default");
		if (margins300) {
			tn.getTblPr().getTblCellMar().getLeft().setW(BigInteger.valueOf(300));
			tn.getTblPr().getTblCellMar().getRight().setW(BigInteger.valueOf(300));
		} else {
			tn.getTblPr().setTblCellMar(null);
		}
		addTableStyle(d, "Grid2", tn.getStyleId());
		addTableStyle(d, "Custom", null);
		String[] cases = { "(a) no w:tblStyle: the default, My Default",
				"(b) w:tblStyle Grid2, based on My Default", "(c) w:tblStyle Custom, no w:basedOn" };
		String[] styles = { null, "Grid2", "Custom" };
		for (int k = 0; k < 3; k++) {
			d.para(cases[k]).before(k == 0 ? 0 : 240).after(120).add();
			Tbl t = tablesProbeTable(styles[k], 1, 4500, 4500);
			String letter = cases[k].substring(0, 3);
			cellAdd(t, 0, 0, tablesPara(d, null, letter + " first cell"));
			cellAdd(t, 0, 1, tablesPara(d, null, letter + " second cell"));
			d.add(t);
		}
		return d.pkg();
	}

	/** tables-compat-size-jc and its twins: the same document but for the compatibility mode
	 *  (null: none at all, as Word 2007 writes it) and the setting (null: absent). */
	private static WordprocessingMLPackage compatSizeJcProbe(Integer mode, String setting) throws Exception {
		Doc d = Doc.create(mode == null ? 12 : mode.intValue());
		d.documentDefaultRun(SERIF, 24);
		/* Word 2007 (mode null) writes no compat setting at all, not even the compatibilityMode
		 * Doc.create(12) states; and where the setting is to be absent, the one Doc.create
		 * keeps for modes 14 and 15 goes.  (Until the harness fix of 2026-10-04 this also had
		 * to take out the second compatibilityMode Doc.create left, so the documents on the
		 * share differ from a regeneration in compat settings the question does not touch:
		 * -mode14 carries Word 2013's two, -absent states its mode last, and
		 * tables-compat-size-jc and -on state mode 15 twice.) */
		org.docx4j.wml.CTCompat compat = d.mdp().getDocumentSettingsPart().getContents().getCompat();
		if (mode == null) {
			if (compat != null) compat.getCompatSetting().clear();
		} else if (setting == null && compat != null) {
			compat.getCompatSetting().removeIf(cs -> "overrideTableStyleFontSizeAndJustification".equals(cs.getName()));
		}
		if (setting != null) {
			d.mdp().getDocumentSettingsPart().setWordCompatSetting(
					"overrideTableStyleFontSizeAndJustification", setting);
		}
		org.docx4j.wml.Style normal = d.mdp().getStyleDefinitionsPart().getStyleById("Normal");
		Doc.font(SERIF, 24).accept(rPrOf(normal));
		pPrOf(normal).setJc(jc(org.docx4j.wml.JcEnumeration.LEFT));
		d.addParagraphStyle("ProbeB", "Normal", ppr -> { }, Doc.font(SERIF, 20));
		d.addParagraphStyle("ProbeA", "ProbeB", ppr -> { });
		d.addParagraphStyle("ProbeC", "Normal", ppr -> { }, Doc.font(SERIF, 32));
		addTableStyle(d, "ProbeCompat", null);
		org.docx4j.wml.Style ts = d.mdp().getStyleDefinitionsPart().getStyleById("ProbeCompat");
		Doc.font(SERIF, 18).accept(rPrOf(ts));
		pPrOf(ts).setJc(jc(org.docx4j.wml.JcEnumeration.RIGHT));
		addTableStyleCondition(d, "ProbeCompat", org.docx4j.wml.STTblStyleOverrideType.FIRST_ROW, Doc.font(SERIF, 28));
		for (org.docx4j.wml.CTTblStylePr cond : ts.getTblStylePr()) {
			if (cond.getType() == org.docx4j.wml.STTblStyleOverrideType.FIRST_ROW) {
				org.docx4j.wml.PPr ppr = Doc.F.createPPr();
				ppr.setJc(jc(org.docx4j.wml.JcEnumeration.CENTER));
				cond.setPPr(ppr);
			}
		}
		String label = setting == null ? "absent" : ("1".equals(setting) ? "ON" : "OFF");
		String modeText = mode == null ? ", no compatibilityMode (Word 2007)"
				: (mode.intValue() != 15 || setting == null ? ", compatibilityMode " + mode : "");
		d.para("overrideTableStyleFontSizeAndJustification " + label + modeText
				+ "; the first row is the header").after(120).add();
		Tbl t = tablesProbeTable("ProbeCompat", 2, 3000, 3000, 3000);
		String[] row = { "header", "body" };
		for (int r = 0; r < 2; r++) {
			cellAdd(t, r, 0, tablesPara(d, null, "(a) " + row[r]));
			cellAdd(t, r, 1, tablesPara(d, "ProbeA", "(b) " + row[r]));
			cellAdd(t, r, 2, tablesPara(d, "ProbeC", "(c) " + row[r]));
		}
		d.add(t);
		stylesPara(d, null, "(d) a body paragraph, the 12pt control");
		return d.pkg();
	}

	// ---------------------------------------------------------------- CR-016 fonts-* helpers

	private static org.docx4j.wml.RPr docDefaultsRPr(Doc d) {
		return d.mdp().getStyleDefinitionsPart().getJaxbElement().getDocDefaults().getRPrDefault().getRPr();
	}

	private static org.docx4j.wml.RFonts docDefaultsRFonts(Doc d) {
		org.docx4j.wml.RPr rpr = docDefaultsRPr(d);
		if (rpr.getRFonts() == null) rpr.setRFonts(Doc.F.createRFonts());
		return rpr.getRFonts();
	}

	/** One paragraph: a lead-in run with no w:rPr (the document default font), then the text in a run
	 *  carrying exactly what the customiser sets (no w:rPr at all when it is null). */
	private static P fontsPara(Doc d, String lead, String text, java.util.function.Consumer<org.docx4j.wml.RPr> customiser) {
		return d.para().noLabel().inheritSpacing().bareText(lead).run(bareRun(text, customiser)).add();
	}

	/** A w:rFonts stating whichever slots are not null (the rest are inherited), and the hint. */
	private static java.util.function.Consumer<org.docx4j.wml.RPr> rFonts(String ascii, String hAnsi, String cs,
			String eastAsia, org.docx4j.wml.STHint hint) {
		return rpr -> {
			org.docx4j.wml.RFonts rf = Doc.F.createRFonts();
			if (ascii != null) rf.setAscii(ascii);
			if (hAnsi != null) rf.setHAnsi(hAnsi);
			if (cs != null) rf.setCs(cs);
			if (eastAsia != null) rf.setEastAsia(eastAsia);
			if (hint != null) rf.setHint(hint);
			rpr.setRFonts(rf);
		};
	}

	private static java.util.function.Consumer<org.docx4j.wml.RPr> allFour(String font) {
		return rFonts(font, font, font, font, null);
	}

	private static org.docx4j.wml.BooleanDefaultTrue flag(boolean on) {
		org.docx4j.wml.BooleanDefaultTrue b = new org.docx4j.wml.BooleanDefaultTrue();
		if (!on) b.setVal(false);
		return b;
	}

	private static java.util.function.Consumer<org.docx4j.wml.RPr> csOn() { return rpr -> rpr.setCs(flag(true)); }
	private static java.util.function.Consumer<org.docx4j.wml.RPr> csOff() { return rpr -> rpr.setCs(flag(false)); }
	private static java.util.function.Consumer<org.docx4j.wml.RPr> rtlOn() { return rpr -> rpr.setRtl(flag(true)); }
	private static java.util.function.Consumer<org.docx4j.wml.RPr> rtlOff() { return rpr -> rpr.setRtl(flag(false)); }

	/** w:themeFontLang in the settings part. */
	private static void themeFontLang(Doc d, String val) throws Exception {
		org.docx4j.wml.CTLanguage l = Doc.F.createCTLanguage();
		l.setVal(val);
		d.mdp().getDocumentSettingsPart().getContents().setThemeFontLang(l);
	}

	/** A fontTable part holding exactly these w:font entries (the document otherwise has none). */
	private static void fontTable(Doc d, String fontEntries) throws Exception {
		org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart ftp =
				new org.docx4j.openpackaging.parts.WordprocessingML.FontTablePart();
		ftp.setJaxbElement((org.docx4j.wml.Fonts) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(
				"<w:fonts xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
				+ fontEntries + "</w:fonts>")));
		d.mdp().addTargetPart(ftp);
	}

	/** One w:font entry, as Word writes them: charset 00, variable pitch, and whichever of family, panose
	 *  and altName are given. */
	private static String fontEntry(String name, String family, String panose, String altName) {
		StringBuilder sb = new StringBuilder("<w:font w:name=\"" + name + "\">");
		if (altName != null) sb.append("<w:altName w:val=\"" + altName + "\"/>");
		if (panose != null) sb.append("<w:panose1 w:val=\"" + panose + "\"/>");
		sb.append("<w:charset w:val=\"00\"/>");
		if (family != null) sb.append("<w:family w:val=\"" + family + "\"/>");
		sb.append("<w:pitch w:val=\"variable\"/></w:font>");
		return sb.toString();
	}

	/** A w:font entry with nothing but the name - what Word writes for a font the saving
	 *  machine did not have (CR-017's authorHad: UNLIKELY). */
	private static String bareFontEntry(String name) {
		return "<w:font w:name=\"" + name + "\"/>";
	}

	/** A w:font entry as Word writes one for a font the saving machine <em>has</em>: the
	 *  family, the charset, and the w:panose1 and w:sig it reads off the font file. */
	private static String signedFontEntry(String name, String family, String panose, String sig) {
		return "<w:font w:name=\"" + name + "\">"
				+ "<w:panose1 w:val=\"" + panose + "\"/>"
				+ "<w:charset w:val=\"00\"/>"
				+ "<w:family w:val=\"" + family + "\"/>"
				+ "<w:pitch w:val=\"variable\"/>"
				+ "<w:sig " + sig + "/></w:font>";
	}

	/** A theme part whose font scheme names these Latin faces and carries Office's own per-script
	 *  list (from a Word 365 resave: what a document's theme part says for Ethi, Beng, ...). */
	private static void themePart(Doc d, String minorLatin, String majorLatin) throws Exception {
		String scripts = "<a:font script=\"Jpan\" typeface=\"游明朝\"/><a:font script=\"Hang\" typeface=\"맑은 고딕\"/>"
				+ "<a:font script=\"Hans\" typeface=\"等线\"/><a:font script=\"Hant\" typeface=\"新細明體\"/>"
				+ "<a:font script=\"Arab\" typeface=\"Arial\"/><a:font script=\"Hebr\" typeface=\"Arial\"/>"
				+ "<a:font script=\"Thai\" typeface=\"Cordia New\"/><a:font script=\"Ethi\" typeface=\"Nyala\"/>"
				+ "<a:font script=\"Beng\" typeface=\"Vrinda\"/><a:font script=\"Gujr\" typeface=\"Shruti\"/>"
				+ "<a:font script=\"Khmr\" typeface=\"DaunPenh\"/><a:font script=\"Knda\" typeface=\"Tunga\"/>"
				+ "<a:font script=\"Guru\" typeface=\"Raavi\"/><a:font script=\"Cans\" typeface=\"Euphemia\"/>"
				+ "<a:font script=\"Cher\" typeface=\"Plantagenet Cherokee\"/><a:font script=\"Yiii\" typeface=\"Microsoft Yi Baiti\"/>"
				+ "<a:font script=\"Tibt\" typeface=\"Microsoft Himalaya\"/><a:font script=\"Thaa\" typeface=\"MV Boli\"/>"
				+ "<a:font script=\"Deva\" typeface=\"Mangal\"/><a:font script=\"Telu\" typeface=\"Gautami\"/>"
				+ "<a:font script=\"Taml\" typeface=\"Latha\"/><a:font script=\"Syrc\" typeface=\"Estrangelo Edessa\"/>"
				+ "<a:font script=\"Orya\" typeface=\"Kalinga\"/><a:font script=\"Mlym\" typeface=\"Kartika\"/>"
				+ "<a:font script=\"Laoo\" typeface=\"DokChampa\"/><a:font script=\"Sinh\" typeface=\"Iskoola Pota\"/>"
				+ "<a:font script=\"Mong\" typeface=\"Mongolian Baiti\"/><a:font script=\"Viet\" typeface=\"Arial\"/>"
				+ "<a:font script=\"Uigh\" typeface=\"Microsoft Uighur\"/><a:font script=\"Geor\" typeface=\"Sylfaen\"/>"
				+ "<a:font script=\"Armn\" typeface=\"Arial\"/>";
		String fill = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>";
		String ln = "<a:ln w=\"9525\">" + fill + "</a:ln>";
		String xml = "<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"Office\"><a:themeElements>"
				+ "<a:clrScheme name=\"Office\"><a:dk1><a:sysClr val=\"windowText\" lastClr=\"000000\"/></a:dk1>"
				+ "<a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1><a:dk2><a:srgbClr val=\"1F497D\"/></a:dk2>"
				+ "<a:lt2><a:srgbClr val=\"EEECE1\"/></a:lt2><a:accent1><a:srgbClr val=\"4F81BD\"/></a:accent1>"
				+ "<a:accent2><a:srgbClr val=\"C0504D\"/></a:accent2><a:accent3><a:srgbClr val=\"9BBB59\"/></a:accent3>"
				+ "<a:accent4><a:srgbClr val=\"8064A2\"/></a:accent4><a:accent5><a:srgbClr val=\"4BACC6\"/></a:accent5>"
				+ "<a:accent6><a:srgbClr val=\"F79646\"/></a:accent6><a:hlink><a:srgbClr val=\"0000FF\"/></a:hlink>"
				+ "<a:folHlink><a:srgbClr val=\"800080\"/></a:folHlink></a:clrScheme>"
				+ "<a:fontScheme name=\"Office\">"
				+ "<a:majorFont><a:latin typeface=\"" + majorLatin + "\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/>" + scripts + "</a:majorFont>"
				+ "<a:minorFont><a:latin typeface=\"" + minorLatin + "\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/>" + scripts + "</a:minorFont>"
				+ "</a:fontScheme>"
				+ "<a:fmtScheme name=\"Office\"><a:fillStyleLst>" + fill + fill + fill + "</a:fillStyleLst>"
				+ "<a:lnStyleLst>" + ln + ln + ln + "</a:lnStyleLst>"
				+ "<a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle>"
				+ "<a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>"
				+ "<a:bgFillStyleLst>" + fill + fill + fill + "</a:bgFillStyleLst></a:fmtScheme>"
				+ "</a:themeElements></a:theme>";
		org.docx4j.openpackaging.parts.ThemePart tp = new org.docx4j.openpackaging.parts.ThemePart();
		tp.setJaxbElement((org.docx4j.dml.Theme) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(xml)));
		d.mdp().addTargetPart(tp);
	}

	/**
	 * One table of {@code table-cell-measure}.  Three rows hold the same measured line in
	 * a column exactly wide enough for it (its advance rounded up to a whole twip, plus
	 * two twips of slack, plus the two 108-twip cell margins) and differ only in how much
	 * of the cell's own <b>end</b> margin they give back: nothing, half the border, the
	 * whole border.  The start margin never moves, so all three lines begin at the same x
	 * and only the measure changes, and the row which wraps says what Word charged.
	 *
	 * <p>A content-autofit table cannot wrap, so it gets one row and is read off its
	 * border positions instead.
	 */
	private static Tbl measureTable(String tag, String sentence, int eighthsOfPoint,
			int cellSpacingTwips, boolean autofit, boolean noBorders) {
		int borderTwips = eighthsOfPoint * 5 / 2;   // eighths of a point -> twips
		int advance = Doc.advanceTwipsCeil(tag + "R1 " + sentence, SERIF, 24);
		int col = advance + 2 + 216;
		Doc.Table t = new Doc.Table(col);
		if (autofit) {
			t.autoWidth();
		} else {
			t.fixedLayout();
		}
		t.cellMargins(108, 0);
		if (noBorders) {
			t.noBorders();
		} else {
			t.borders(eighthsOfPoint);
		}
		if (cellSpacingTwips > 0) t.cellSpacing(cellSpacingTwips);
		int rows = autofit ? 1 : 3;
		for (int r = 1; r <= rows; r++) {
			int give = r == 1 ? 0 : (r == 2 ? borderTwips / 2 : borderTwips);
			org.docx4j.wml.Tc tc = t.cellOf(autofit ? null : col, null,
					Doc.plainParagraph(tag + "R" + r + " " + sentence, SERIF, 24));
			Doc.Table.tcMargins(tc, 108, 108 - give);
			t.rowOf(null, null, tc);
		}
		return t.build();
	}

	// ------------------------------------------------- w:compat, one family per flag group
	//
	// Every w:compat flag is document-level, so a probe pair is two otherwise identical
	// documents: the plain one states nothing (and so takes its compatibility mode's
	// default) and the "-set" twin states the flag(s) explicitly.  What the goldens have
	// to show is whether Word's own layout differs between the two.

	/** Justified prose whose lines end in a soft return (w:br with no type). */
	private static WordprocessingMLPackage shiftReturn(int mode, Boolean flag) throws Exception {
		Doc d = Doc.create(mode);
		if (flag != null) d.compat("doNotExpandShiftReturn", flag.booleanValue());
		d.para("P01 doNotExpandShiftReturn = " + (flag == null ? "absent" : flag)
				+ ", compatibilityMode " + mode).add();
		// two full lines then a soft return, three times: what is measured is the right
		// edge of each line that ends at the break
		for (int i = 0; i < 3; i++) {
			d.para().jc(JcEnumeration.BOTH)
					.text("P0" + (i + 2) + " " + longProse(3, i))
					.softReturn()
					.text(longProse(3, i + 4))
					.softReturn()
					.text(prose(1, i + 8))
					.add();
		}
		// a control: the same prose with no soft return in it at all
		d.para("P05 control " + longProse(6, 2)).jc(JcEnumeration.BOTH).add();
		// and one whose break falls where the line is nearly full anyway
		d.para().jc(JcEnumeration.BOTH).text("P06 " + prose(1)).softReturn()
				.text(longProse(4, 1)).add();
		return d.pkg();
	}

	/** A numbered paragraph with a hanging indent and a later tab stop. */
	private static WordprocessingMLPackage numberingTab(int mode, Boolean flags) throws Exception {
		Doc d = Doc.create(mode);
		if (flags != null) {
			d.compat("doNotUseIndentAsNumberingTabStop", flags.booleanValue());
			d.compat("noTabHangInd", flags.booleanValue());
		}
		d.para("P01 doNotUseIndentAsNumberingTabStop / noTabHangInd = "
				+ (flags == null ? "absent" : flags) + ", compatibilityMode " + mode).add();
		d.numberingXml(
				"<w:abstractNum w:abstractNumId=\"70\">"
				+ Doc.decimalLevel(0, null, 720, 360)
				+ "</w:abstractNum>"
				+ "<w:num w:numId=\"70\"><w:abstractNumId w:val=\"70\"/></w:num>");
		for (int i = 0; i < 3; i++) {
			d.para().numPr(70, 0)
					.tabStop(2880, org.docx4j.wml.STTabJc.LEFT)
					.text("P0" + (i + 2) + " label text")
					.tab()
					.text("after the tab " + prose(1, i))
					.add();
		}
		// a hanging indent with no numbering at all: noTabHangInd's own case
		for (int i = 0; i < 2; i++) {
			d.para().indent(1440, 0, 720)
					.tabStop(2880, org.docx4j.wml.STTabJc.LEFT)
					.text("P0" + (i + 5) + " hanging")
					.tab()
					.text("after the tab " + prose(1, i + 3))
					.add();
		}
		return d.pkg();
	}

	/** One over-wide autofit table, one grid-versus-w:tcW table, and one styled table. */
	private static WordprocessingMLPackage compatTables(int mode, Boolean flags) throws Exception {
		Doc d = Doc.create(mode);
		if (flags != null) {
			d.compat("growAutofit", flags.booleanValue());
			d.compat("doNotAutofitConstrainedTables", flags.booleanValue());
			d.compat("layoutRawTableWidth", flags.booleanValue());
			d.compat("useWord2002TableStyleRules", flags.booleanValue());
		}
		d.para("P01 growAutofit / doNotAutofitConstrainedTables / layoutRawTableWidth / "
				+ "useWord2002TableStyleRules = " + (flags == null ? "absent" : flags)
				+ ", compatibilityMode " + mode).add();
		// T1: an autofit table whose own grid is far wider than the text column
		Doc.Table wide = new Doc.Table(4600, 4600, 4600).autoWidth().borders(4);
		wide.row(SERIF, 20, false, "T1C1 " + prose(1), "T1C2 " + prose(1, 1), "T1C3 " + prose(1, 2));
		wide.row(SERIF, 20, false, "T1C1 " + prose(1, 3), "T1C2 " + prose(1, 4), "T1C3 " + prose(1, 5));
		d.add(wide.build());
		d.para("P02 between the tables").add();
		// T2: a grid the row's w:tcW disagree with
		Doc.Table grid = new Doc.Table(3000, 3000, 3000).tableWidth(9000, "dxa").borders(4);
		grid.rowOf(null, null,
				grid.cell("T2C1 " + prose(1), SERIF, 20, 1, 1200),
				grid.cell("T2C2 " + prose(1, 1), SERIF, 20, 1, 1200),
				grid.cell("T2C3 " + prose(1, 2), SERIF, 20, 1, 1200));
		grid.rowOf(null, null,
				grid.cell("T2C1 " + prose(1, 3), SERIF, 20, 1, 3000),
				grid.cell("T2C2 " + prose(1, 4), SERIF, 20, 1, 3000),
				grid.cell("T2C3 " + prose(1, 5), SERIF, 20, 1, 3000));
		d.add(grid.build());
		return d.pkg();
	}

	/** Page breaks, a tab on a right-aligned line, and contextual paragraphs in cells. */
	private static WordprocessingMLPackage compatBreaks(int mode, Boolean flags) throws Exception {
		Doc d = Doc.create(mode);
		if (flags != null) {
			d.compat("splitPgBreakAndParaMark", flags.booleanValue());
			d.compat("suppressSpBfAfterPgBrk", flags.booleanValue());
			d.compat("forgetLastTabAlignment", flags.booleanValue());
			d.compat("allowSpaceOfSameStyleInTable", flags.booleanValue());
		}
		d.para("P01 splitPgBreakAndParaMark / suppressSpBfAfterPgBrk / forgetLastTabAlignment / "
				+ "allowSpaceOfSameStyleInTable = " + (flags == null ? "absent" : flags)
				+ ", compatibilityMode " + mode).add();
		// splitPgBreakAndParaMark: content before the break in the same paragraph
		d.para().text("P02 before the break " + prose(2)).pageBreakRun()
				.text("P02 after the break " + prose(2, 2)).add();
		// suppressSpBfAfterPgBrk: a break-only paragraph then 24pt of space-before
		d.para().pageBreakRun().add();
		d.para("P03 24pt of space-before at the top of the page " + prose(1, 4)).before(480).add();
		// forgetLastTabAlignment: a right-aligned and a centred line ending in a tab
		d.para().jc(JcEnumeration.RIGHT).text("P04 right ").tab().add();
		d.para().jc(JcEnumeration.CENTER).text("P05 centre ").tab().add();
		d.para().jc(JcEnumeration.RIGHT).tabStop(6000, org.docx4j.wml.STTabJc.LEFT)
				.text("P06 right, custom stop ").tab().text("tail").add();
		// allowSpaceOfSameStyleInTable: one contextual paragraph per cell, against
		// space-after that the cell edge would otherwise cancel
		Doc.Table t = new Doc.Table(2400, 2400).borders(4);
		for (int r = 0; r < 3; r++) {
			t.rowOf(null, null,
					t.cellOf(Doc.plainParagraph("T1R" + (r + 1) + "C1", SERIF, 20)),
					t.cellOf(Doc.plainParagraph("T1R" + (r + 1) + "C2", SERIF, 20)));
		}
		org.docx4j.wml.Tbl tbl = t.build();
		contextualCells(tbl);
		d.add(tbl);
		return d.pkg();
	}

	/** Gives every paragraph of every cell w:contextualSpacing and 10pt of space-after. */
	private static void contextualCells(org.docx4j.wml.Tbl tbl) {
		for (Object ro : tbl.getContent()) {
			org.docx4j.wml.Tr tr = (org.docx4j.wml.Tr) org.docx4j.XmlUtils.unwrap(ro);
			for (Object co : tr.getContent()) {
				Object u = org.docx4j.XmlUtils.unwrap(co);
				if (!(u instanceof org.docx4j.wml.Tc)) continue;
				for (Object po : ((org.docx4j.wml.Tc) u).getContent()) {
					Object pu = org.docx4j.XmlUtils.unwrap(po);
					if (!(pu instanceof org.docx4j.wml.P)) continue;
					org.docx4j.wml.P p = (org.docx4j.wml.P) pu;
					if (p.getPPr() == null) p.setPPr(Doc.F.createPPr());
					p.getPPr().setContextualSpacing(new org.docx4j.wml.BooleanDefaultTrue());
					PPrBase.Spacing sp = Doc.F.createPPrBaseSpacing();
					sp.setAfter(BigInteger.valueOf(200));
					p.getPPr().setSpacing(sp);
				}
			}
		}
	}

	static {
		PROBES.add(new Probe("compat-shift-return",
				"justified paragraphs ending in a soft return, mode 15, w:doNotExpandShiftReturn absent",
				() -> shiftReturn(15, null)));
		PROBES.add(new Probe("compat-shift-return-set",
				"the same, with w:doNotExpandShiftReturn stated",
				() -> shiftReturn(15, Boolean.TRUE)));

		PROBES.add(new Probe("compat-numbering-tab",
				"a numbered hanging indent and a later tab stop, mode 15, the two flags absent",
				() -> numberingTab(15, null)));
		PROBES.add(new Probe("compat-numbering-tab-set",
				"the same, with w:doNotUseIndentAsNumberingTabStop and w:noTabHangInd stated",
				() -> numberingTab(15, Boolean.TRUE)));
		PROBES.add(new Probe("compat-numbering-tab-compat12",
				"the same, mode 12, the two flags absent",
				() -> numberingTab(12, null)));

		PROBES.add(new Probe("compat-tables",
				"an over-wide autofit grid and a grid the w:tcW disagree with, mode 15, the table flags absent",
				() -> compatTables(15, null)));
		PROBES.add(new Probe("compat-tables-set",
				"the same, with w:growAutofit, w:doNotAutofitConstrainedTables, w:layoutRawTableWidth and w:useWord2002TableStyleRules stated",
				() -> compatTables(15, Boolean.TRUE)));

		PROBES.add(new Probe("compat-breaks",
				"a split page break, space-before after a break, tabs on aligned lines and contextual cells, mode 15, the flags absent",
				() -> compatBreaks(15, null)));
		PROBES.add(new Probe("compat-breaks-set",
				"the same, with w:splitPgBreakAndParaMark, w:suppressSpBfAfterPgBrk, w:forgetLastTabAlignment and w:allowSpaceOfSameStyleInTable stated",
				() -> compatBreaks(15, Boolean.TRUE)));
	}

	// ------------------------------------------------- CR-001 batch 43 probes

	/**
	 * A right tab stop with a dot leader at the right margin of the A4 body
	 * (595.3 - 144 = 451.3pt = 9026 twips), which is what a table-of-contents entry
	 * carries.
	 */
	private static org.docx4j.wml.Tabs dotLeaderTabs() {
		org.docx4j.wml.Tabs tabs = F.createTabs();
		org.docx4j.wml.CTTabStop stop = F.createCTTabStop();
		stop.setPos(BigInteger.valueOf(9026));
		stop.setVal(org.docx4j.wml.STTabJc.RIGHT);
		stop.setLeader(org.docx4j.wml.STTabTlc.DOT);
		tabs.getTab().add(stop);
		return tabs;
	}

	/** The w:spacing every frame-stacking entry carries: no before/after, w:line="276"
	 *  auto (1.15 lines, which is where our 14.04pt pitch at 10pt Carlito comes from:
	 *  10 x 1.2207 x 1.15). */
	private static PPrBase.Spacing frameEntrySpacing() {
		PPrBase.Spacing sp = F.createPPrBaseSpacing();
		sp.setBefore(BigInteger.ZERO);
		sp.setAfter(BigInteger.ZERO);
		sp.setLine(BigInteger.valueOf(276));
		sp.setLineRule(STLineSpacingRule.AUTO);
		return sp;
	}

	/** One block of the frame-stacking probes: a lead-in paragraph, six dot-leader entries
	 *  in {@code styleId}, and a trailing paragraph.  {@code perParagraph}, where it is
	 *  not null, writes a frame on each entry itself over whatever the style says. */
	private static void frameStackingBlock(Doc d, String tag, String styleId,
			java.util.function.Consumer<Doc.Para> perParagraph) {
		d.para(tag + ". lead-in paragraph, not framed, before the six entries. " + prose(1))
				.font(SERIF, 24).add();
		for (int i = 1; i <= 6; i++) {
			Doc.Para p = d.para().style(styleId).inheritSpacing().font(CARLITO, 20)
					.text(tag + " entry " + i + " of six, and a dot leader follows this text")
					.tab().text(String.valueOf(i + 2));
			if (perParagraph != null) perParagraph.accept(p);
			p.add();
		}
		d.para(tag + ". trailing paragraph, not framed, after the six entries. " + prose(1, 3))
				.font(SERIF, 24).add();
	}

	/** The two entry styles both frame-stacking probes use: {@code ProbeFrameEntry} carries
	 *  the style-level frame, {@code ProbeFlowEntry} is the same style without one. */
	private static Doc frameStackingDoc() throws Exception {
		Doc d = Doc.create(15);
		d.addParagraphStyle("ProbeFrameEntry", "Normal", ppr -> {
			ppr.setSpacing(frameEntrySpacing());
			ppr.setTabs(dotLeaderTabs());
			styleFrame(ppr);
		}, Doc.font(CARLITO, 20));
		d.addParagraphStyle("ProbeFlowEntry", "Normal", ppr -> {
			ppr.setSpacing(frameEntrySpacing());
			ppr.setTabs(dotLeaderTabs());
		}, Doc.font(CARLITO, 20));
		return d;
	}

	// ------------------------------- CR-001 batch 43: the East Asian line box

	/** The Latin sentence every fonts-cjk-linebox case sets, long enough to wrap to about
	 *  five lines at 10pt in the A4 text column, and the same in every case so the pitch
	 *  and the wrap are comparable across the faces. */
	private static final String CJK_LATIN_TEXT = longProse(6, 0);

	/** A short Japanese string, for the case which has to have East Asian text present. */
	private static final String CJK_WORD = "日本語のテキスト";

	/** The eight faces: seven East Asian, then Calibri as the control Word draws itself.
	 *  These are Windows/Office faces, so unlike the rest of this corpus they are not
	 *  installed on the Linux side - our render substitutes, and the question is Word's. */
	private static final String[] CJK_FACES = {
		"Meiryo", "Yu Gothic", "MS Gothic", "MS Mincho", "SimSun",
		"Malgun Gothic", "Microsoft JhengHei", "Calibri"
	};

	/** The two-line Calibri paragraph which separates two cases, so each case's own
	 *  baseline pitch can be read without its neighbours. */
	private static void cjkSeparator(Doc d, int n) {
		d.para("--- separator " + n + ", Calibri 10pt. " + prose(2, n))
				.noLabel().font("Calibri", 20).line(240, STLineSpacingRule.AUTO).add();
	}

	/** The style-level frame of a corpus document's table-of-contents style. */
	private static void styleFrame(PPr ppr) {
		Doc.framePr(ppr, 180, "around", "text", "text", "center", 1);
		Doc.suppressOverlap(ppr);
	}

	/** The frame that document's TOC paragraphs each write over that style: no hSpace,
	 *  wrap auto, anchored to the margin, left, inline vertically, and suppressOverlap
	 *  turned off.  Note there is no w:hAnchor and no w:y. */
	private static void paragraphFrame(Doc.Para p) {
		p.framePr(0, "auto", null, "margin", "left", null, "inline").suppressOverlap(false);
	}

	/** Its vertical half alone: wrap auto, vAnchor margin, yAlign inline. */
	private static void paragraphFrameVerticalOnly(Doc.Para p) {
		p.framePr(null, "auto", null, "margin", null, null, "inline");
	}

	/** A paragraph whose only content is one {@code w:br w:type="page"}, with a paragraph
	 *  mark of the given size in half-points and no space before or after. */
	private static P breakOnlyParagraph(int markHalfPts) {
		P brk = F.createP();
		PPr ppr = F.createPPr();
		PPrBase.Spacing sp = F.createPPrBaseSpacing();
		sp.setBefore(BigInteger.ZERO);
		sp.setAfter(BigInteger.ZERO);
		sp.setLine(BigInteger.valueOf(240));
		sp.setLineRule(STLineSpacingRule.AUTO);
		ppr.setSpacing(sp);
		brk.setPPr(ppr);
		R r = F.createR();
		Br br = F.createBr();
		br.setType(STBrType.PAGE);
		r.getContent().add(br);
		brk.getContent().add(r);
		markSize(brk, markHalfPts);
		return brk;
	}

	/** The paragraph whose space-before is in question: 24pt of {@code w:before} and a
	 *  1pt {@code w:pBdr} with {@code w:space="1"}, the shape three corpus documents
	 *  carry on the heading that opens a page. */
	private static void spaceBeforeHeading(Doc d, String tag, String where) {
		d.para(tag + ". heading, w:before=24pt and a 1pt w:pBdr: " + where)
				.font(SERIF, 24).before(480).borders(8, 1).add();
	}

	/** n paragraphs of one exact 24pt line each, to fill a page to a known remainder. */
	private static void exactLines(Doc d, String tag, int n, String firstText) {
		for (int i = 0; i < n; i++) {
			d.para(i == 0 ? tag + ". " + firstText : tag + " line " + (i + 1) + " of " + n)
					.noLabel().font(SERIF, 24).line(480, STLineSpacingRule.EXACT).add();
		}
	}

	private static WordprocessingMLPackage pageTopSpaceBefore(int mode, Boolean suppressSpBfAfterPgBrk)
			throws Exception {
		Doc d = Doc.create(mode);
		if (suppressSpBfAfterPgBrk != null) {
			d.compat("suppressSpBfAfterPgBrk", suppressSpBfAfterPgBrk.booleanValue());
		}
		// A: the control - the same heading mid-page, where the space-before certainly applies
		d.para("A. the paragraph before the mid-page control heading. " + prose(2)).font(SERIF, 24).add();
		spaceBeforeHeading(d, "A", "mid-page, the control");
		d.para("A after. " + prose(2, 1)).font(SERIF, 24).add();

		// B: a page top reached by an explicit w:br w:type="page"
		d.pageBreak();
		spaceBeforeHeading(d, "B", "first on a page opened by an explicit page break");
		d.para("B after. " + prose(2, 2)).font(SERIF, 24).add();

		// C: a page top reached by flow - 29 exact 24pt lines leave 1.9pt of the
		// A4 body's 697.9, so the heading cannot fit and starts the next page itself
		d.pageBreak();
		exactLines(d, "C", 29, "29 exact 24pt lines fill this page to 1.9pt of its foot");
		spaceBeforeHeading(d, "C", "first on a page reached by flow, no break before it");
		d.para("C after. " + prose(2, 3)).font(SERIF, 24).add();

		// D and E: the break-only paragraph's own line, at a page filled to 25.9pt of
		// its foot, with an 11pt mark (fits in the remainder) and a 28pt one (does not)
		for (int c = 0; c < 2; c++) {
			String tag = c == 0 ? "D" : "E";
			int mark = c == 0 ? 22 : 56;
			d.pageBreak();
			exactLines(d, tag, 28, "28 exact 24pt lines, then a break-only paragraph with a "
					+ (mark / 2) + "pt mark");
			d.add(breakOnlyParagraph(mark));
			d.para(tag + " after: a plain paragraph, no space-before. " + prose(1, c))
					.noLabel().font(SERIF, 24).add();
		}

		// F: both at once - the page filled to 25.9pt, an 11pt-mark break-only
		// paragraph, and then the heading, which is the shape the corpus carries
		d.pageBreak();
		exactLines(d, "F", 28, "28 exact 24pt lines, then an 11pt-mark break-only paragraph "
				+ "and then the heading");
		d.add(breakOnlyParagraph(22));
		spaceBeforeHeading(d, "F", "after a break-only paragraph at a filled page");
		d.para("F after. " + prose(2, 5)).font(SERIF, 24).add();
		return d.pkg();
	}

	// --------------------------- CR-001 batch 44: the justification crossover

	/**
	 * The justification-crossover cases: id, spaces on the first line, the fraction of a
	 * nominal word space aimed at, the fraction the case actually comes to, the first
	 * line's glyph width in points, the first line, and the word after it.
	 *
	 * <p>Every number was computed with {@code org.docx4j.fonts.TextMeasurer} on Carlito
	 * at 11pt, which is the face and the size the reference VM draws itself, so they are
	 * Word's own advances: nominal space 2.4860pt, measure 468.0pt, and
	 * {@code fraction = (468 - g1 - next) / ((spaces + 1) x 2.4860)}.  The words which
	 * are not ordinary English are built letter by letter to a wanted advance, which is
	 * why they are nonsense; no sequence any font ligates (ff, fi, fl) occurs anywhere.
	 * For C60, C120 and N the fourth column is the <em>stretch</em> the line takes when
	 * the next word - 70.048pt, beyond any compression - stays where it is.
	 */
	private static final String[][] JUST_CASES = {
		{ "A5", "12", "0.95", "0.9511", "394.262", "known output engine before margin further width column narrow never printed shorter limem", "limomom" },
		{ "A10", "12", "0.90", "0.9014", "392.865", "known engine output before margin further width narrow shorter never printed column lilewo", "rilibemum" },
		{ "A15", "12", "0.85", "0.8497", "391.523", "engine known before output margin further width narrow shorter never printed space lililililile", "rilimemum" },
		{ "A20", "12", "0.80", "0.8010", "390.104", "engine before known output margin width narrow further never printed shorter space tigomo", "lumumumo" },
		{ "A25", "12", "0.75", "0.7500", "403.766", "margin output further known narrow engine before shorter printed width handed column lilicum", "lililawem" },
		{ "A30", "12", "0.70", "0.7010", "402.347", "margin output further engine known narrow before shorter printed width column spacing womo", "limomom" },
		{ "A35", "12", "0.65", "0.6492", "401.016", "output margin known further engine before narrow shorter width handed printed never gumum", "rilibemum" },
		{ "A40", "12", "0.60", "0.5999", "399.597", "output margin known engine further before narrow shorter width printed column never sumum", "rilimemum" },
		{ "A50", "12", "0.50", "0.5015", "399.784", "output margin known engine further before narrow shorter width column printed never lilitamo", "lumumumo" },
		{ "B5", "5", "0.95", "0.9502", "413.831", "accommodated consideration characteristically typographical internationalization lililililisumom", "lililawem" },
		{ "B10", "5", "0.90", "0.9000", "411.576", "accommodated consideration characteristically typographical internationalization lilililililibomo", "limomom" },
		{ "B15", "5", "0.85", "0.8499", "409.321", "accommodated consideration characteristically typographical responsibility lisumumumumum", "rilibemum" },
		{ "B20", "5", "0.80", "0.8005", "407.044", "accommodated consideration characteristically typographical responsibility wamemumumum", "rilimemum" },
		{ "B25", "5", "0.75", "0.7496", "404.811", "accommodated consideration characteristically typographical responsibility limemomomomo", "lumumumo" },
		{ "B30", "5", "0.70", "0.7002", "417.560", "accommodated characteristically consideration typographical internationalization liwumumumu", "lililawem" },
		{ "B35", "5", "0.65", "0.6493", "415.316", "accommodated characteristically consideration typographical internationalization rililimumumu", "limomom" },
		{ "B40", "5", "0.60", "0.5999", "413.050", "accommodated consideration characteristically typographical internationalization lililililiremum", "rilibemum" },
		{ "B50", "5", "0.50", "0.4996", "411.532", "accommodated consideration characteristically typographical internationalization liwemomom", "rilimemum" },
		{ "C60", "12", "1.60", "1.6012", "420.233", "narrow shorter further printed margin column output handed spacing known amount engine temom", "lililamemumum" },
		{ "C120", "12", "2.20", "2.2008", "402.347", "margin output further engine known narrow before shorter printed width column spacing womo", "lililamemumum" },
		{ "N", "12", "1.05", "1.0499", "436.678", "spacing handed column printed amount shorter narrow decided further adjusted before margin lawomo", "lililamemumum" },
	};

	// ------------------------ CR-001 batch 44 step 4: the list label's baseline (M10)

	/** Enough text that every list-label-baseline item runs to two lines, so the item's
	 *  first-line pitch and its second's can be read apart. */
	private static final String LABEL_ITEM_TEXT = longProse(1, 0);

	/** The Symbol face's bullet, which is where Word draws a w:numFmt="bullet" label from
	 *  unless the level says otherwise: U+F0B7, in the Private Use Area, written as a code
	 *  point because the character itself does not survive a source file. */
	private static final String SYMBOL_BULLET = String.valueOf((char) 0xF0B7);

	/** A bullet in a face both machines have, so its box can be compared with Symbol's. */
	private static final String PLAIN_BULLET = String.valueOf((char) 0x2022);

	/**
	 * The list-label-baseline cases: the w:abstractNum / w:num id, the level's
	 * {@code w:numFmt}, its {@code w:lvlText}, the level's own {@code w:rPr} (empty where
	 * the case is about not having one), the lead-in line, and the case letter.
	 */
	private static final String[][] LABEL_CASES = {
		{ "50", "decimal", "%1.", "",
			"(A) the label in the very font and size of the text: the level carries no w:rPr, "
			+ "so the label is Carlito 11pt like the item", "A" },
		{ "51", "decimal", "%1.",
			"<w:rPr><w:rFonts w:ascii=\"Liberation Serif\" w:hAnsi=\"Liberation Serif\"/></w:rPr>",
			"(B) the level's w:rPr names Liberation Serif, the same size: a different ascent, "
			+ "the same 11pt", "B" },
		{ "52", "decimal", "%1.", "<w:rPr><w:sz w:val=\"32\"/><w:szCs w:val=\"32\"/></w:rPr>",
			"(C) the level's own w:rPr w:sz=\"32\": a 16pt label on 11pt text", "C" },
		{ "53", "decimal", "%1.", "<w:rPr><w:sz w:val=\"16\"/><w:szCs w:val=\"16\"/></w:rPr>",
			"(D) the level's own w:rPr w:sz=\"16\": an 8pt label on 11pt text", "D" },
		{ "54", "bullet", SYMBOL_BULLET,
			"<w:rPr><w:rFonts w:ascii=\"Symbol\" w:hAnsi=\"Symbol\" w:hint=\"default\"/></w:rPr>",
			"(E) a Symbol bullet, the corpus's own shape: w:numFmt=\"bullet\" and the level's "
			+ "w:rFonts naming Symbol", "E" },
		{ "55", "bullet", PLAIN_BULLET,
			"<w:rPr><w:rFonts w:ascii=\"DejaVu Sans\" w:hAnsi=\"DejaVu Sans\"/></w:rPr>",
			"(F) the same bullet in DejaVu Sans, which both machines have, so the label's box "
			+ "can be compared with Symbol's", "F" },
	};

	/**
	 * The justification-crossover-2 cases: the same columns as {@link #JUST_CASES}, at a
	 * 2% grid through the band the first probe left open.
	 *
	 * <p>The first probe put Word's floor between 0.8010 (accepted) and 0.7500 (refused)
	 * and ours in the same band, so the two are not yet separated - and the corpus
	 * document the item came from shows Word accepting a space of 0.749 x nominal by the
	 * same ink-gap reading the probe uses, which is inside the band.  P is 12 spaces and
	 * Q is 5, as before; R is about 20, where the same fraction costs the line 1.6 times
	 * what it costs 12 spaces, so that "per space" can be tested over a 4:1 range rather
	 * than 2.4:1.
	 */
	private static final String[][] JUST_CASES_2 = {
		{ "P78x12", "12", "0.78", "0.7803", "399.784", "output margin known engine further before narrow shorter width printed column never lilitamo", "limomom" },
		{ "P76x12", "12", "0.76", "0.7612", "397.397", "output known margin engine before further narrow width column shorter never spacing ligomo", "rilibemum" },
		{ "P74x12", "12", "0.74", "0.7398", "395.076", "output known engine margin before further width handed narrow never column shorter wemu", "rilimemum" },
		{ "P72x12", "12", "0.72", "0.7214", "392.678", "engine known output before margin further width narrow shorter never printed column rilililili", "lumumumo" },
		{ "Q78x5", "5", "0.78", "0.7806", "416.361", "accommodated characteristically consideration typographical internationalization liliwamomom", "lililawem" },
		{ "Q76x5", "5", "0.76", "0.7607", "413.655", "accommodated consideration characteristically typographical internationalization lilicumomom", "limomom" },
		{ "Q74x5", "5", "0.74", "0.7400", "410.960", "accommodated consideration characteristically typographical internationalization lilililililigumo", "rilibemum" },
		{ "Q72x5", "5", "0.72", "0.7201", "408.243", "accommodated consideration characteristically typographical responsibility litamumumomom", "rilimemum" },
		{ "R78x20", "20", "0.78", "0.7797", "375.287", "text that two may one and with line right see use each run after but the page set must we lewu", "lumumumo" },
		{ "R76x20", "20", "0.76", "0.7586", "388.399", "that may text with two one right and each line after use page run see must but word the given lire", "lililawem" },
		{ "R74x20", "20", "0.74", "0.7401", "386.364", "that may text two with one right and line each use after run page see must but word the set litam", "limomom" },
	};

	/** What follows the next word, so that every case is two lines and the second is the
	 *  paragraph's last - which w:jc="both" does not justify. */
	private static final String JUST_TAIL = "and the rest of this case sits on the second line.";

	static {
		/*
		 * Framed-paragraph stacking.  A corpus document's table-of-contents style carries
		 * w:framePr together with w:suppressOverlap, so every one of its body paragraphs
		 * is a text frame; Word's baseline pitch between consecutive entries is 22.3-22.6pt
		 * at 10pt where ours is 14.04 (= 10pt x Carlito's 1.2207 x the style's w:line="276"
		 * auto, i.e. single spacing at 1.15 lines and no frame at all), and the document
		 * runs to 87 Word pages against our 62.  Whether consecutive paragraphs carrying
		 * the same w:framePr are ONE frame - which is what the exporter's WordLayoutFixups
		 * assumes, per its comment - or a stack of frames each positioned by its own w:y
		 * against the one before, is what decides that pitch, and only Word can say.
		 * A is the frame in the style, B the same entries with no frame (the control, which
		 * must give 14.04), C the same w:framePr and w:suppressOverlap written on each
		 * paragraph instead of on the style.
		 */
		PROBES.add(new Probe("frame-stacking",
				"six consecutive dot-leader entries, 10pt Carlito, w:spacing w:line=\"276\" auto: "
				+ "(A) in a style carrying w:framePr w:hSpace=\"180\" w:wrap=\"around\" "
				+ "w:hAnchor=\"text\" w:vAnchor=\"text\" w:xAlign=\"center\" w:y=\"1\" and "
				+ "w:suppressOverlap; (B) in the same style without the frame, the control; "
				+ "(C) with that w:framePr and w:suppressOverlap on each paragraph rather than "
				+ "on the style - what is Word's baseline pitch between consecutive framed "
				+ "paragraphs, and are six same-frame paragraphs one frame or six?", () -> {
			Doc d = frameStackingDoc();
			frameStackingBlock(d, "A", "ProbeFrameEntry", null);
			d.pageBreak();
			frameStackingBlock(d, "B", "ProbeFlowEntry", null);
			d.pageBreak();
			frameStackingBlock(d, "C", "ProbeFlowEntry", p -> {
				p.framePr(180, "around", "text", "text", "center", 1).suppressOverlap();
			});
			return d.pkg();
		}));

		/*
		 * Where an East Asian font's line box comes from.  frame-stacking and
		 * frame-stacking-2 between them ruled out w:framePr as the cause of a corpus
		 * document's 22.4pt pitch at 10pt: Word's pitch is 14.04 for every frame shape
		 * those two probes ask about, identical to the unframed control, so no form of
		 * w:framePr changes the pitch.  What is left is the font.  That document's entries
		 * are Meiryo at 10pt with w:line="276" auto and Word's pitch is 22.44 = 1.95 em;
		 * its other entries are Yu Gothic at the same spacing and Word's pitch is 19.2 =
		 * 1.67 em.  Meiryo's usWin line box is 1.5000 and Yu Gothic's 1.287, so both
		 * measured pitches are 1.30 x the usWin box on two independent fonts - which
		 * suggests Word gives an East Asian font a line box larger than usWin.  That is a
		 * hypothesis to measure, not a rule, and it wants more than two faces before any
		 * formula is believed.
		 *
		 * (a) and (b) separate the line multiplier from the box: single against the 1.15
		 * the corpus document uses.  (a) states w:line="240" auto explicitly rather than
		 * omitting w:line, because this corpus's docDefaults already carry w:line="276"
		 * auto - an omitted w:line would inherit that and (a) would be (b).  (c) separates
		 * "the face is in the Latin slot" from "East Asian text is present", which is the
		 * other way round Word could be choosing the box.
		 */
		PROBES.add(new Probe("fonts-cjk-linebox",
				"where an East Asian font's line box comes from: for each of Meiryo, Yu Gothic, "
				+ "MS Gothic, MS Mincho, SimSun, Malgun Gothic, Microsoft JhengHei and Calibri "
				+ "(the control), one paragraph of about five wrapped lines of the same Latin "
				+ "sentence with the face in w:rFonts ascii/hAnsi/eastAsia/cs at 10pt, (a) at "
				+ "w:spacing w:line=\"240\" w:lineRule=\"auto\" (single - stated, because this "
				+ "corpus's docDefaults carry 276) and (b) at w:line=\"276\" auto; then, for "
				+ "Meiryo and Yu Gothic only, (c) the same with Calibri in ascii/hAnsi and the "
				+ "face in w:eastAsia alone, with a short Japanese string in the run, so that "
				+ "\"the face is in the Latin slot\" and \"East Asian text is present\" are "
				+ "separated.  A two-line Calibri paragraph between cases.  These are Windows "
				+ "faces: the Linux side substitutes, and the question is Word's pitch", () -> {
			Doc d = Doc.create(15);
			int sep = 0;
			for (String face : CJK_FACES) {
				d.para("(a) " + face + " 10pt, single (w:line=240 auto). " + CJK_LATIN_TEXT)
						.noLabel().font(face, 20).line(240, STLineSpacingRule.AUTO).add();
				cjkSeparator(d, ++sep);
				d.para("(b) " + face + " 10pt, w:line=276 auto. " + CJK_LATIN_TEXT)
						.noLabel().font(face, 20).line(276, STLineSpacingRule.AUTO).add();
				cjkSeparator(d, ++sep);
			}
			for (final String face : new String[] { "Meiryo", "Yu Gothic" }) {
				d.para().noLabel().font("Calibri", 20).line(276, STLineSpacingRule.AUTO)
						.run("(c) Calibri in ascii/hAnsi, " + face + " in w:eastAsia, w:line=276 "
								+ "auto, East Asian text present: " + CJK_WORD + " " + CJK_LATIN_TEXT,
								"Calibri", 20, rpr -> rpr.getRFonts().setEastAsia(face))
						.add();
				cjkSeparator(d, ++sep);
			}
			return d.pkg();
		}));

		/*
		 * frame-stacking answered its own question and refuted the reading behind it:
		 * Word's pitch between six paragraphs sharing the style's w:framePr is 14.04,
		 * line for line identical to the unframed control, so consecutive same-frame
		 * paragraphs are ONE frame drawn in the flow and that style-level frame is not
		 * where the corpus document's 22.4pt pitch comes from.  What its TOC paragraphs
		 * actually carry is a frame of their own OVER the style's - w:framePr w:hSpace="0"
		 * w:wrap="auto" w:vAnchor="margin" w:xAlign="left" w:yAlign="inline" with no
		 * w:hAnchor and no w:y, and w:suppressOverlap w:val="false" - and nothing at all
		 * between consecutive entries.  D is that merge (the paragraph frame over a style
		 * frame), E the paragraph frame alone, F its vertical half alone (wrap auto,
		 * vAnchor margin, yAlign inline), and N repeats the unframed control so the pitch
		 * can be read off this one document.
		 */
		PROBES.add(new Probe("frame-stacking-2",
				"the same six dot-leader entries, 10pt Carlito, w:line=\"276\" auto, with the "
				+ "frame a corpus document's TOC paragraphs write over their style: (D) "
				+ "w:framePr w:hSpace=\"0\" w:wrap=\"auto\" w:vAnchor=\"margin\" w:xAlign=\"left\" "
				+ "w:yAlign=\"inline\" and w:suppressOverlap w:val=\"false\" on each paragraph, "
				+ "in a style which itself carries w:framePr w:hSpace=\"180\" w:wrap=\"around\" "
				+ "w:hAnchor=\"text\" w:vAnchor=\"text\" w:xAlign=\"center\" w:y=\"1\" and "
				+ "w:suppressOverlap - the merge Word computes; (E) the same paragraph frame "
				+ "where the style carries none; (F) only w:framePr w:wrap=\"auto\" "
				+ "w:vAnchor=\"margin\" w:yAlign=\"inline\" per paragraph; (N) no frame "
				+ "anywhere, the control repeated from frame-stacking's B (pitch 14.04)", () -> {
			Doc d = frameStackingDoc();
			frameStackingBlock(d, "D", "ProbeFrameEntry", Corpus::paragraphFrame);
			d.pageBreak();
			frameStackingBlock(d, "E", "ProbeFlowEntry", Corpus::paragraphFrame);
			d.pageBreak();
			frameStackingBlock(d, "F", "ProbeFlowEntry", Corpus::paragraphFrameVerticalOnly);
			d.pageBreak();
			frameStackingBlock(d, "N", "ProbeFlowEntry", null);
			return d.pkg();
		}));

		/*
		 * Space-before at a page top, in both directions, together with the break-only
		 * paragraph's own line.  Three corpus documents in modes 12 and 14, none of which
		 * states w:suppressSpBfAfterPgBrk, show Word SUPPRESSING a paragraph's w:before at
		 * a page top the document reached by an explicit w:br w:type="page"; a fourth, in
		 * mode 15 with no page break anywhere, shows Word APPLYING it at a page top reached
		 * by flow.  We do the opposite in both, and one of the four also shows the
		 * break-only paragraph taking a line Word does not give it - the same paragraph
		 * batch 39's PP_PDF_PAGEBREAK_PARAGRAPH_LINE gives a line to, seen from the other
		 * side, which is why D and E repeat that probe's A/B here: both sides of the one
		 * paragraph have to be read off one document.  A is the mid-page control, B the
		 * break-reached page top, C the flow-reached page top, D and E the break-only
		 * paragraph's line with an 11pt and a 28pt mark, F both rules at once.
		 */
		String pageTopDesc =
				"space-before at a page top and the break-only paragraph's own line: (A) a "
				+ "heading with w:spacing w:before=\"480\" and a 1pt w:pBdr mid-page, the "
				+ "control; (B) the same heading first on a page opened by an explicit "
				+ "w:br w:type=\"page\"; (C) the same heading first on a page reached by flow "
				+ "(29 exact 24pt lines fill the page before it to 1.9pt); (D, E) a page "
				+ "filled to 25.9pt of its foot then a break-only paragraph whose mark is "
				+ "11pt (fits the remainder) or 28pt (does not); (F) both at once - a filled "
				+ "page, an 11pt-mark break-only paragraph, then the heading";
		PROBES.add(new Probe("page-top-space-before",
				pageTopDesc + ", mode 15, w:suppressSpBfAfterPgBrk absent",
				() -> pageTopSpaceBefore(15, null)));
		PROBES.add(new Probe("page-top-space-before-compat14",
				pageTopDesc + ", mode 14, w:suppressSpBfAfterPgBrk absent",
				() -> pageTopSpaceBefore(14, null)));
		PROBES.add(new Probe("page-top-space-before-compat12",
				pageTopDesc + ", mode 12, w:suppressSpBfAfterPgBrk absent",
				() -> pageTopSpaceBefore(12, null)));
		PROBES.add(new Probe("page-top-space-before-set",
				pageTopDesc + ", mode 15, with w:suppressSpBfAfterPgBrk stated - what the flag "
				+ "itself does, which is what a rule gated on it has to be gated against",
				() -> pageTopSpaceBefore(15, Boolean.TRUE)));

		/*
		 * The justification crossover: how far Word will compress a line's word spaces to
		 * bring the next word up, and whether it will refuse a stretch.
		 *
		 * Word compresses where FOP stretches.  The one corpus measurement (document 2331)
		 * is a single point: Word set 15 words with 14 spaces
		 * compressed to 2.29pt = 0.749 x nominal rather than push a 37.5pt word over,
		 * where we set 14 words with 13 spaces at 5.33pt = 1.744 x nominal.  A rule needs
		 * two numbers only Word can give - the smallest fraction of a nominal space Word
		 * will accept, and whether the stretch side has a limit of its own - so every case
		 * here is built to need one stated fraction and nothing else.
		 *
		 * Each case is one w:jc="both" paragraph of two lines, Carlito 11pt on a 468pt
		 * measure (US Letter, 1 inch margins), preceded by an unjustified marker line
		 * naming it.  Carlito is the face the reference VM draws itself - batch 42's
		 * calibration - so the advances below are Word's own.  Nominal space = 2.4860pt;
		 * no sequence any font ligates (ff, fi, fl) appears in any case, and every
		 * paragraph carries w:suppressAutoHyphens.
		 *
		 * A case's first line is S+1 words of glyph width g1, and its next word has an
		 * advance chosen so that pulling that word up needs each of the S+1 spaces at
		 * exactly the stated fraction of nominal: fraction = (468 - g1 - next) / ((S+1) x
		 * 2.4860).  The words that are not in the pool are built letter by letter with
		 * TextMeasurer on Carlito at 11pt to hit that advance, which is why they are
		 * nonsense; the fractions below are what they actually come to, computed the same
		 * way, and every one is within 0.0012 of its target.
		 *
		 * A5..A50 have S = 12 spaces, B5..B50 have S = 5, because the per-space shrink is
		 * what Word is expected to limit: the same fraction costs 12 spaces 4.5 times what
		 * it costs 5.  What a case gives up if Word does NOT pull the word up is the hole
		 * that word leaves, spread over the spaces that remain: 2.15 to 2.61 x nominal in
		 * the A cases and 4.06 to 5.08 x in the B cases, which is inherent - a word which
		 * nearly fits leaves nearly its own width behind - and is why A and B together say
		 * whether Word is weighing the shrink against that alternative or applying a floor
		 * to the shrink alone.  The A series is the discriminating one; if Word compresses
		 * throughout B it has told us it weighs.
		 *
		 * C60 and C120 ask the stretch question: their next word is 70.05pt and cannot be
		 * brought up at any compression (it would need a negative space), so Word must
		 * justify the line as it stands, stretching its 12 spaces to 3.98pt (1.60 x
		 * nominal) and 5.47pt (2.20 x).  If Word ever refuses a stretch - hyphenating, or
		 * compressing to take the word after all - these are where it shows.  N is the
		 * control: the same 70.05pt word, but the line needs only 1.05 x nominal, so no
		 * decision arises.
		 *
		 * What to read off Word's PDF, per case: whether the next word is on line 1, and
		 * the pen advance between the words of line 1 (mutool stext), which is the space
		 * width Word chose.  The smallest fraction among the cases whose word came up is
		 * the crossover; the largest stretch Word sets without balking is the stretch
		 * limit.
		 */
		PROBES.add(new Probe("justification-crossover",
				"how far Word compresses a justified line's word spaces to bring the next "
				+ "word up, and whether it refuses a stretch: 21 two-line w:jc=\"both\" "
				+ "paragraphs, Carlito 11pt on a 468pt measure (US Letter, 1in margins), "
				+ "w:suppressAutoHyphens, nominal space 2.4860pt.  A5..A50 have 12 spaces on "
				+ "the first line and B5..B50 have 5; in each, the next word's advance is "
				+ "built so that pulling it up needs every space at 0.95, 0.90, 0.85, 0.80, "
				+ "0.75, 0.70, 0.65, 0.60 or 0.50 of nominal and nothing else (the fraction "
				+ "Word was measured accepting on a corpus document is 0.749).  C60 and C120 "
				+ "put a 70.05pt word beyond any compression so the line must be justified "
				+ "by stretching its spaces to 1.60 and 2.20 x nominal - does Word ever "
				+ "refuse a stretch?  N is the control, 1.05 x, no decision to make.  Read "
				+ "off each case: did the next word come up, and what space width did Word set",
				() -> {
			Doc d = Doc.create(15);
			// US Letter, 1 inch margins: a measure of exactly 468.0pt
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			for (String[] c : JUST_CASES) {
				boolean shrink = c[0].charAt(0) == 'A' || c[0].charAt(0) == 'B';
				d.para("case " + c[0] + ": " + c[1] + " spaces, first line " + c[4] + "pt, "
						+ (shrink ? "bringing \"" + c[6] + "\" up needs each of " + (Integer.parseInt(c[1]) + 1)
								+ " spaces at " + c[3] + " x nominal"
								: "\"" + c[6] + "\" cannot come up; the line stretches its " + c[1]
										+ " spaces to " + c[3] + " x nominal"))
						.noLabel().font(SANS, 16).add();
				d.para(c[5] + " " + c[6] + " " + JUST_TAIL)
						.noLabel().font(CARLITO, 22).jc(JcEnumeration.BOTH)
						.suppressAutoHyphens().add();
			}
			return d.pkg();
		}));

		/*
		 * M10: where a list label's baseline sits against the first line of the item it
		 * labels, and what the label's own font and size do to it.
		 *
		 * Measured over four corpus documents (their goldens and our b67-batch43 renders):
		 * Word puts the label on the item's first-line baseline in 100%, 98%, 95% and 100%
		 * of the labels it paints, and where we do not the offset is the label font's own
		 * ascent showing through - 4.15pt above the text in one document (a bullet
		 * substituted to DejaVu Serif, and also where label and text are the same face and
		 * size), 0.90pt below in another (a 10pt label on 9pt text), 1.01pt below in a
		 * third.  So the rule looks like "one baseline, whatever the label's own font
		 * says", and batch 40's rule (557730871: a taller label grows the line by what its
		 * ascent exceeds the text's, without the auto multiple) is about the line's height,
		 * not about where in it the label sits.
		 *
		 * What the corpus cannot separate is the height half from the baseline half: every
		 * corpus case has a label within a point or two of its text's size, so "the label
		 * sits on the line's baseline" and "the label sits on its own font's baseline, and
		 * the two agree because the fonts are alike" both fit.  These cases pull them
		 * apart, and they also say whether the ITEM'S FIRST LINE moves when the label is
		 * much taller - which is batch 40's rule seen from the other side.
		 *
		 * A is the control: the label in the very font and size of the text, nothing to
		 * choose.  B changes the face and not the size (Liberation Serif's ascent share is
		 * larger than Carlito's, so a label on its own metrics sits higher).  C and D
		 * change the size, up to 16pt and down to 8pt, through the level's own w:rPr w:sz -
		 * the property ledger4 names.  E is the corpus's own shape, a Symbol bullet, which
		 * Word draws from a face whose ascent is nothing like the text's; F is the same
		 * shape in a face both machines have, so the width and the box can be compared.
		 * Every item runs to two lines, and a plain paragraph of the same size sits between
		 * the cases, so the item's first-line pitch, its second line's, and the gap to the
		 * next item can all be read off one page.
		 */
		PROBES.add(new Probe("list-label-baseline",
				"where a list label's baseline sits against the first line of its item, and "
				+ "what the label's own font and size do to it: six w:numPr lists of two "
				+ "two-line items each, text Carlito 11pt throughout, label (A) in the very "
				+ "font and size of the text - no w:rPr on the level; (B) the level's w:rPr "
				+ "naming Liberation Serif at the same size; (C) the level's own w:rPr "
				+ "w:sz=\"32\" (16pt label on 11pt text); (D) w:sz=\"16\" (8pt); (E) a "
				+ "Symbol bullet, w:numFmt=\"bullet\" with the level's w:rFonts naming "
				+ "Symbol; (F) the same bullet in DejaVu Sans, which both machines have.  "
				+ "A plain Carlito 11pt paragraph separates the cases.  Read off each: the "
				+ "label's baseline against the item's first-line baseline, the item's "
				+ "first-line pitch against its second's, and the gap to the next item",
				() -> {
			Doc d = Doc.create(15);
			StringBuilder nums = new StringBuilder();
			for (String[] c : LABEL_CASES) {
				nums.append("<w:abstractNum w:abstractNumId=\"").append(c[0]).append("\">")
						.append("<w:multiLevelType w:val=\"hybridMultilevel\"/>")
						.append("<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/>")
						.append("<w:numFmt w:val=\"").append(c[1]).append("\"/>")
						.append("<w:lvlText w:val=\"").append(c[2]).append("\"/>")
						.append("<w:lvlJc w:val=\"left\"/>")
						.append("<w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr>")
						.append(c[3])
						.append("</w:lvl></w:abstractNum>")
						.append(num(Integer.parseInt(c[0]), Integer.parseInt(c[0])));
			}
			d.numberingXml(nums.toString());
			for (String[] c : LABEL_CASES) {
				d.para(c[4]).noLabel().font(SANS, 16).after(60).add();
				for (int k = 1; k <= 2; k++) {
					d.para("Item " + k + " of case " + c[5] + ". " + LABEL_ITEM_TEXT)
							.noLabel().font(CARLITO, 22).numPr(Integer.parseInt(c[0]), 0).add();
				}
				d.para("A plain Carlito 11pt paragraph, no list. " + prose(1, 4))
						.noLabel().font(CARLITO, 22).before(120).after(120).add();
			}
			return d.pkg();
		}));

		/*
		 * The justification crossover, finer.  justification-crossover put Word's floor
		 * between 0.8010 and 0.7500 of a nominal word space - it brought the next word up
		 * at 0.8010 and left it at 0.7500, for 12 spaces and for 5 alike - and docx4j made
		 * the same choice in all 21 of its cases, so the two floors are known only to lie
		 * in the same 5% band.  Word took a 5.00 x stretch rather than compress to 0.7496
		 * (case B25), so it is a floor and not a judgement weighing the alternative.
		 *
		 * This one is a 2% grid through that band: 0.78, 0.76, 0.74 and 0.72.  P is 12
		 * spaces and Q is 5, as before, and R is about 20 - the same fraction costs a
		 * 20-space line 1.6 times what it costs a 12-space one, so "the floor is per
		 * space" is tested over a 4:1 range of lines rather than 2.4:1.  Everything else
		 * is justification-crossover's: Carlito 11pt on a 468pt measure (US Letter, 1in
		 * margins), w:jc="both", w:suppressAutoHyphens, nominal space 2.4860pt, no
		 * sequence any font ligates, and every fraction computed with TextMeasurer on
		 * Carlito at 11pt and stated in the marker line.
		 */
		PROBES.add(new Probe("justification-crossover-2",
				"the justification crossover at a 2 per cent grid through the band the "
				+ "first probe left open (Word brought the word up at 0.8010 and left it at "
				+ "0.7500): eleven two-line w:jc=\"both\" paragraphs, Carlito 11pt on a "
				+ "468pt measure (US Letter, 1in margins), w:suppressAutoHyphens, nominal "
				+ "space 2.4860pt.  P78x12..P72x12 have 12 spaces on the first line, "
				+ "Q78x5..Q72x5 have 5 and R78x20..R74x20 have about 20; in each, the next "
				+ "word's advance is built so that pulling it up needs every space at 0.78, "
				+ "0.76, 0.74 or 0.72 of nominal and nothing else.  Read off each case: did "
				+ "the next word come up, and what space width did Word set",
				() -> {
			Doc d = Doc.create(15);
			// US Letter, 1 inch margins: a measure of exactly 468.0pt
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			for (String[] c : JUST_CASES_2) {
				d.para("case " + c[0] + ": " + c[1] + " spaces, first line " + c[4] + "pt, "
						+ "bringing \"" + c[6] + "\" up needs each of "
						+ (Integer.parseInt(c[1]) + 1) + " spaces at " + c[3] + " x nominal")
						.noLabel().font(SANS, 16).add();
				d.para(c[5] + " " + c[6] + " " + JUST_TAIL)
						.noLabel().font(CARLITO, 22).jc(JcEnumeration.BOTH)
						.suppressAutoHyphens().add();
			}
			return d.pkg();
		}));

		/*
		 * What each w:leader kind draws, and what a tab leaves in the PDF's text layer
		 * (CR-001 batch 45).  Word's PDF was measured on corpus documents only: a tab is
		 * one space glyph of the tab's advance, a leader run has a space at each end, an
		 * underscore or hyphen leader is a run of that character on the entry's own
		 * baseline, and a dot leader opens with a gap of less than one dot.  The probe
		 * puts every kind (none, dot, middleDot, hyphen, underscore, heavy) on a left
		 * stop mid-line, on a right stop before a number (the contents-entry shape), and
		 * from the margin (a leading tab); then a form's fill-in lines (a trailing tab to
		 * an underscore stop, and two on one line); then a tab of almost no advance,
		 * against a ladder of stops every 20 twips, with and without a leader.  Read
		 * off the golden: the character each kind writes and where its glyphs sit; the
		 * width of the space Word writes for the tab, including one under a quarter em;
		 * and whether a heavy leader is a character or a drawn line.
		 */
		PROBES.add(new Probe("tab-leader-kinds",
				"each w:leader kind on a left stop, a right stop and from the margin; form "
				+ "fill-in lines; and a tab of almost no advance, with and without a leader",
				() -> {
			Doc d = Doc.create(15);
			d.para("Each leader kind on a left stop at 4500, on a right stop at 9000 before a "
					+ "number, and from the margin.").after(240).add();
			org.docx4j.wml.STTabTlc[] kinds = {
					org.docx4j.wml.STTabTlc.NONE, org.docx4j.wml.STTabTlc.DOT,
					org.docx4j.wml.STTabTlc.MIDDLE_DOT, org.docx4j.wml.STTabTlc.HYPHEN,
					org.docx4j.wml.STTabTlc.UNDERSCORE, org.docx4j.wml.STTabTlc.HEAVY };
			for (org.docx4j.wml.STTabTlc kind : kinds) {
				String name = kind.value();
				d.para("left " + name).tabStop(4500, org.docx4j.wml.STTabJc.LEFT, kind)
						.tab().text("after " + name).after(60).add();
				d.para("right " + name).tabStop(9000, org.docx4j.wml.STTabJc.RIGHT, kind)
						.tab().text("12").after(60).add();
				d.para().noLabel().tabStop(4500, org.docx4j.wml.STTabJc.LEFT, kind)
						.tab().text("leading " + name).after(180).add();
			}
			d.para("A form's fill-in lines: a trailing tab to an underscore stop, and two "
					+ "on one line.").before(240).after(120).add();
			d.para("Name:").tabStop(9000, org.docx4j.wml.STTabJc.RIGHT, org.docx4j.wml.STTabTlc.UNDERSCORE)
					.tab().after(60).add();
			d.para("Name:").tabStop(4500, org.docx4j.wml.STTabJc.LEFT, org.docx4j.wml.STTabTlc.UNDERSCORE)
					.tabStop(9000, org.docx4j.wml.STTabJc.RIGHT, org.docx4j.wml.STTabTlc.UNDERSCORE)
					.tab().text("Date:").tab().after(60).add();
			d.para("Signed:").tabStop(9000, org.docx4j.wml.STTabJc.RIGHT, org.docx4j.wml.STTabTlc.DOT)
					.tab().after(180).add();
			d.para("A tab of almost no advance: left stops every 20 twips from 880 to 1240, "
					+ "so the tab reaches the first stop past the text, at most 1pt on, whatever "
					+ "the label's width.").before(240).after(120).add();
			Doc.Para ladder = d.para("tiny");
			for (int pos = 880; pos <= 1240; pos += 20) {
				ladder.tabStop(pos, org.docx4j.wml.STTabJc.LEFT);
			}
			ladder.tab().text("after a tab of almost no advance").after(60).add();
			Doc.Para dotted = d.para("tiny");
			for (int pos = 880; pos <= 1240; pos += 20) {
				dotted.tabStop(pos, org.docx4j.wml.STTabJc.LEFT, org.docx4j.wml.STTabTlc.DOT);
			}
			dotted.tab().text("after a dot leader of almost no advance").after(60).add();
			Doc.Para lined = d.para("tiny");
			for (int pos = 880; pos <= 1240; pos += 20) {
				lined.tabStop(pos, org.docx4j.wml.STTabJc.LEFT, org.docx4j.wml.STTabTlc.UNDERSCORE);
			}
			lined.tab().text("after an underscore leader of almost no advance").after(240).add();
			d.para("after. " + prose(1)).add();
			return d.pkg();
		}));
		/*
		 * P5a (ledger6 section 5 item 8): a table our render puts wholly on one page where
		 * Word breaks it.  Corpus document 2451's page 58 carries 439 lines to y=1750.71 on
		 * a 792pt page where Word uses three pages, and 13743's page 22 carries 246 to
		 * y=1701.5.  Neither docx has w:cantSplit and neither has w:tblpPr: the FO is a
		 * plain fo:table whose table-rows each carry a height= taken from w:trHeight, so
		 * what has to be settled is which of the four shapes below FOP will not break, and
		 * what Word does with each of them.
		 *
		 * One document, four tables in sequence.  Each is preceded by twenty filler
		 * paragraphs of exact 24pt lines - 480pt of the 697.9pt body (A4, 1in margins) - so
		 * every table starts a little over two thirds of the way down its page with about
		 * 218pt left, and a page break before each filler gives each variant a page of its
		 * own to start on:
		 *
		 *   A  30 rows carrying w:trHeight 800 and NO w:hRule, which is 2451's shape: 40pt
		 *      rows, taller than their own two lines of content, so the height is what binds
		 *   B  the same 30 rows with no w:trHeight at all
		 *   C  ten rows, of which row 6 holds sixty one-line paragraphs - one row whose own
		 *      content (828pt) is taller than the whole page body
		 *   D  A again, with w:cantSplit on every row
		 *
		 * Every row's first cell names its variant and row number ("A r07"), so the row a
		 * page break falls on can be read off any extractor, and every other row's second
		 * cell holds a sentence two lines long, so a row Word divides shows one of its
		 * lines on each page.  Read off the golden: which row each page break falls on, and
		 * whether Word ever splits inside a row.
		 */
		PROBES.add(new Probe("table-rowsplit",
				"a 30-row table started two thirds of the way down its page, in four "
				+ "variants: rows carrying w:trHeight 800 with no w:hRule, the same rows "
				+ "with no w:trHeight at all, a ten-row table one of whose rows is taller "
				+ "than the page body, and the first variant with w:cantSplit on every row",
				() -> {
			Doc d = Doc.create(15);
			d.para("Four tables, each started two thirds of the way down a page of its own "
					+ "by twenty filler paragraphs of exact 24pt lines. Every row's first "
					+ "cell names its variant and row number, so the row a page break falls "
					+ "on can be read off the text layer.").after(240).add();
			String[] names = { "A", "B", "C", "D" };
			for (int v = 0; v < names.length; v++) {
				String name = names[v];
				d.pageBreak();
				for (int i = 1; i <= 20; i++) {
					d.para(name + " filler " + String.format("%02d", i) + " of 20, an exact "
							+ "24pt line; twenty of them fill 480pt of the 697.9pt body")
							.line(480, STLineSpacingRule.EXACT).add();
				}
				Doc.Table t = new Doc.Table(1600, 7400).fixedLayout();
				int rows = "C".equals(name) ? 10 : 30;
				Integer height = ("B".equals(name) || "C".equals(name)) ? null : 800;
				for (int r = 1; r <= rows; r++) {
					String tag = name + " r" + String.format("%02d", r);
					if ("C".equals(name) && r == 6) {
						// the one row taller than the page body: sixty one-line paragraphs,
						// 828pt of content against a 697.9pt body
						P[] tall = new P[60];
						for (int k = 0; k < tall.length; k++) {
							tall[k] = Doc.plainParagraph(tag + " tall line "
									+ String.format("%02d", k + 1) + " of 60", SERIF, 24);
						}
						t.rowOf(null, null, t.cell(tag, SERIF, 24, 1, 1600),
								t.cellOf(7400, null, tall));
					} else {
						t.rowOf(height, null, t.cell(tag, SERIF, 24, 1, 1600),
								t.cell(tag + ": this cell holds a sentence which is long "
										+ "enough to take two lines in a column 370 points "
										+ "wide, so a row which Word divides shows one of "
										+ "its lines on each page.", SERIF, 24, 1, 7400));
					}
				}
				Tbl tbl = t.build();
				if ("D".equals(name)) cantSplitEveryRow(tbl);
				d.add(tbl);
				d.para("after table " + name + ". " + prose(1, v)).before(240).add();
			}
			return d.pkg();
		}));

		/*
		 * P5a recut (ledger6 section 5 item 8).  The first probe settled nothing.  Its
		 * variant A declared w:trHeight 800 - 40pt - against 41.76pt of content, so the
		 * height never bound and A was a copy of B; and w:trHeight, w:cantSplit and a row
		 * taller than the whole body all paginated identically on both sides, to 0.73pt
		 * over 548 lines.  What corpus documents 2451 and 13743 do that the first probe
		 * did not test is a declared row height LARGER than the row's own content, a table
		 * whose TOTAL height rather than one row's decides, and a table nested one level
		 * inside another table's cell - a fo:table inside a table-cell being the one
		 * container FOP will not break.
		 *
		 * One document, five variants, each on a page of its own.  Every row carries the
		 * first probe's own content, unchanged so that its height stays the measured
		 * 41.76pt (a tag cell, "A r07", and a sentence three lines long), and declares
		 * w:trHeight 1200 = 60pt, half as tall again as that content, so this time the
		 * height is what binds:
		 *
		 *   A  30 rows, w:trHeight 1200 with NO w:hRule (which is Word's atLeast)
		 *   B  the same 30 rows with w:hRule="atLeast" stated
		 *   C  the same 30 rows with w:hRule="exact"
		 *   D  18 rows - the count the corpus tables carry - started at the PAGE TOP, so
		 *      that the table's total height, 1080pt against a 697.9pt body, decides
		 *   E  30 such rows nested in the single cell of a one-cell outer table, which is
		 *      the shape 2451 and 13743 may have; the outer table declares zero cell
		 *      margins so the nested table's columns are variant A's exactly
		 *
		 * A, B, C and E are each preceded by twenty filler paragraphs of exact 24pt lines
		 * - 480pt of the 697.9pt body - so each starts a little over two thirds of the way
		 * down its page with about 218pt left, exactly where the first probe's tables
		 * started; D follows its page break with nothing at all.  (The page break's own
		 * empty paragraph takes a line at the top of the new page in Word always, and in
		 * our render only where a table rather than a paragraph follows it - our exporter
		 * folds the break onto the next block when it can - which is about 25pt.  It
		 * changes no row here: every variant puts the same row on the same page with the
		 * lead-in and without it, the tightest margin being D's 7pt.)  Read off the
		 * golden: which row each page break falls on, how tall Word makes a row under each
		 * w:hRule, and whether Word divides the nested table at all.
		 */
		PROBES.add(new Probe("table-rowsplit-2",
				"rows declaring w:trHeight 1200 - half as tall again as their own content "
				+ "- with no w:hRule, with w:hRule=\"atLeast\" and with w:hRule=\"exact\", "
				+ "an 18-row table of the same rows started at the page top, and 30 of them "
				+ "nested in the single cell of a one-cell table", () -> {
			Doc d = Doc.create(15);
			d.para("Five tables whose rows all declare w:trHeight 1200 - 60pt - over 41.76pt "
					+ "of content. Every row's first cell names its variant and row number, "
					+ "so the row a page break falls on can be read off the text layer.")
					.after(240).add();
			String[] names = { "A", "B", "C", "D", "E" };
			for (int v = 0; v < names.length; v++) {
				String name = names[v];
				org.docx4j.wml.STHeightRule rule = "B".equals(name) ? org.docx4j.wml.STHeightRule.AT_LEAST
						: "C".equals(name) ? org.docx4j.wml.STHeightRule.EXACT : null;
				int rows = "D".equals(name) ? 18 : 30;
				d.pageBreak();
				// D starts at the page top; the others two thirds of the way down it
				if (!"D".equals(name)) {
					for (int i = 1; i <= 20; i++) {
						d.para(name + " filler " + String.format("%02d", i) + " of 20, an exact "
								+ "24pt line; twenty of them fill 480pt of the 697.9pt body")
								.line(480, STLineSpacingRule.EXACT).add();
					}
				}
				Doc.Table t = new Doc.Table(1600, 7400).fixedLayout();
				for (int r = 1; r <= rows; r++) {
					String tag = name + " r" + String.format("%02d", r);
					t.rowOf(1200, rule, t.cell(tag, SERIF, 24, 1, 1600),
							t.cell(tag + ": this cell holds a sentence which is long "
									+ "enough to take two lines in a column 370 points "
									+ "wide, so a row which Word divides shows one of "
									+ "its lines on each page.", SERIF, 24, 1, 7400));
				}
				if ("E".equals(name)) {
					Doc.Table outer = new Doc.Table(9000).fixedLayout().cellMargins(0, 0);
					outer.rowOf(null, null, outer.cellWith(9000, t.build(),
							"E after the nested table", SERIF, 24));
					d.add(outer.build());
				} else {
					d.add(t.build());
				}
				d.para("after table " + name + ". " + prose(1, v)).before(240).add();
			}
			return d.pkg();
		}));

		/*
		 * P10 (ledger6 section 5 item 9): which of w:tblGrid and the row's own w:tcW Word
		 * lays a table out on.  Corpus 4025's description column is 106.7pt against Word's
		 * 183.7 and starts 40.7pt to the right, and takes 38 lines where Word takes 19;
		 * 2564's letterhead cell is 37.75pt too narrow and 37.75pt too far right; 5528's
		 * left column is 355pt against Word's 255.  gridIsAuthoritative (0a457a177) keys on
		 * exactly this, and on the compatibility mode, so the four configurations are cut
		 * at modes 12, 14 and 15 - and since the mode is a document property, that is three
		 * probe documents (the pattern table-indent-compat14/15 and table-grid-edge-compat*
		 * already use).
		 *
		 * Each document holds four tables, one to a page, over a 9026-twip text column:
		 *
		 *   A  w:tblGrid 2000/3000/4000 and every row-1 w:tcW the same
		 *   B  the same grid, row 1's w:tcW 4000/3000/2000 - the same sum, the opposite
		 *      proportions, so whichever of the two Word uses is unmistakable
		 *   C  the same grid, row 1's first cell w:tcW auto and the other two in dxa
		 *   D  w:tblW auto over a grid of 2800/4400/4444 = 11644 twips, 29% wider than the
		 *      text column, every row-1 w:tcW the grid's own
		 *
		 * Row 2 of every table declares w:tcW auto, so the golden also says whether a later
		 * row follows the grid or follows row 1.  Each cell's text opens with a label
		 * naming the table and the column ("B c2"), so each column's left edge is the x of
		 * a first glyph and its width is the gap to the next one.
		 */
		PROBES.add(tableGridVsTcwProbe(12));
		PROBES.add(tableGridVsTcwProbe(14));
		PROBES.add(tableGridVsTcwProbe(15));

		/*
		 * The overlong unbreakable token, both halves (ledger6 section 5 item 10, ledger
		 * seed 2 and P4).  Word breaks KAP_DUCTLENGTH_FEEDER_KOPA INSIDE the token in a
		 * 205pt cell - "...KAP_DUCTLE" then "NGTH_FEEDER_KOPA" - where we set the whole of
		 * it on one 140.4pt line; and on 11657 Word fits a 481.7pt token on one line where
		 * we break before it.  So the two halves are opposite, and neither may be
		 * implemented until Word has answered both measures.
		 *
		 * The tokens are built out of the font's own advances.  Every digit of Liberation
		 * Serif, and its underscore, has an advance of exactly 6.0pt at 12pt - 120 twips,
		 * measured off the installed face with Doc.advancePoints - and the digits are
		 * tabular, so a token of n digits is exactly 120n twips wide AND its characters can
		 * be counted in the extracted text, which a run of one repeated letter could not.
		 * The tokens are therefore cycles of "0123456789"; they are letters-digits-and-
		 * underscores tokens with no hyphen and no break opportunity in them.
		 *
		 * Two measures, each tested in the body and in a fixed-layout cell:
		 *
		 *   the body   A4 portrait with 1143-twip left and right margins: 9620 twips =
		 *              481.0pt exactly, 11657's measure
		 *   the cell   a one-column table, w:tblLayout fixed, w:tcW 4100 dxa, w:tblCellMar 0
		 *              and w:tblBorders none, so nothing at all is charged against the
		 *              measure and it is exactly 4100 twips = 205.0pt
		 *
		 * and four cases at each, the token paragraph carrying NO label (a label would move
		 * the token and is the one thing being measured here), introduced by a labelled
		 * paragraph of its own:
		 *
		 *   A  floor(measure/120) + 8 characters: 48pt longer than the measure
		 *   B  a measured lead run, then a token 3 characters longer than the space the
		 *      lead leaves on the line but far shorter than the measure
		 *   C  floor(measure/120) characters: 4080 twips in the cell and 9600 in the body,
		 *      20 twips - one point - inside the measure.  The longest token that fits
		 *   D  one character more: 4200 and 9720 twips, 100 twips - five points - over.
		 *      The shortest token that does not fit
		 *
		 * C and D bracket "exactly the measure" from both sides to within one character's
		 * advance, which is as close as a token of one alphabet can come: both measures
		 * happen to sit 20 twips above a multiple of 120, so the bracket is the same 1pt /
		 * 5pt at 205pt as at 481pt.  E is the corpus's own token, KAP_DUCTLENGTH_FEEDER_KOPA
		 * (200.67pt in this face at 12pt), in the same 4100-twip cell but with Word's
		 * default 108-twip cell margins, which leaves a measure of 194.2pt - the
		 * configuration in which Word broke it mid-token.
		 *
		 * Read off the golden: at each measure and in each container, where Word breaks -
		 * inside the token, before it, or nowhere, letting it overflow.
		 */
		PROBES.add(new Probe("break-longword",
				"a token of digits and underscores (120 twips a character in Liberation "
				+ "Serif 12pt) longer than the measure, longer than the space left on the "
				+ "line, one character inside the measure and one character over it, at a "
				+ "481.0pt body measure and in a 205.0pt fixed-layout cell, plus the corpus "
				+ "token KAP_DUCTLENGTH_FEEDER_KOPA in a cell whose measure is 194.2pt", () -> {
			Doc d = Doc.create(15);
			// A4 portrait, 1143-twip left and right margins: a body measure of exactly
			// 9620 twips = 481.0pt
			d.pageGeometry(11906, 16838, false, 1440, 1143, 1440, 1143);
			final int advTw = Doc.advanceTwipsCeil("0", SERIF, 24);      // 120, checked below
			if (advTw != 120) throw new IllegalStateException("Liberation Serif's digit advance "
					+ "is " + advTw + " twips, not the 120 this probe's token lengths are built on");
			final String lead = "B lead text, then the token: ";
			final int leadTw = Doc.advanceTwipsCeil(lead, SERIF, 24);
			final String corpusToken = "KAP_DUCTLENGTH_FEEDER_KOPA";

			d.para("Tokens of digits and underscores, every character of which is exactly "
					+ "120 twips wide in Liberation Serif at 12pt. The body's measure here "
					+ "is 9620 twips = 481.0pt exactly; the cells below are 4100 twips = "
					+ "205.0pt, with no cell margin and no border, so nothing is charged "
					+ "against their measure. Each token paragraph carries no label, "
					+ "because a label would move the token.").after(240).add();

			for (int part = 0; part < 2; part++) {
				final boolean body = part == 0;
				final int measure = body ? 9620 : 4100;
				final String where = body ? "BODY" : "CELL";
				final int fit = measure / advTw;
				if (!body) d.pageBreak();
				d.para(where + ": the measure is " + measure + " twips = " + (measure / 20.0)
						+ "pt, and " + fit + " characters of the token fill "
						+ (fit * advTw / 20.0) + "pt of it.").before(240).after(120).add();

				int[] lengths = { fit + 8, 0, fit, fit + 1 };
				String[] tags = { "A", "B", "C", "D" };
				String[] what = {
					"a token of " + (fit + 8) + " characters, " + ((fit + 8) * advTw / 20.0)
						+ "pt, which is " + (8 * advTw / 20.0) + "pt longer than the measure",
					"", // filled in below, once the lead is measured
					"a token of " + fit + " characters, " + (fit * advTw / 20.0) + "pt, "
						+ ((measure - fit * advTw) / 20.0) + "pt inside the measure: the "
						+ "longest token which fits",
					"a token of " + (fit + 1) + " characters, " + ((fit + 1) * advTw / 20.0)
						+ "pt, " + (((fit + 1) * advTw - measure) / 20.0) + "pt over the "
						+ "measure: the shortest token which does not fit" };
				int lenB = (measure - leadTw) / advTw + 3;
				lengths[1] = lenB;
				what[1] = "a lead run of " + (leadTw / 20.0) + "pt, then a token of " + lenB
						+ " characters, " + (lenB * advTw / 20.0) + "pt, which is longer "
						+ "than the " + ((measure - leadTw) / 20.0) + "pt the lead leaves on "
						+ "the line but shorter than the whole measure";
				for (int c = 0; c < tags.length; c++) {
					String token = digitToken(lengths[c]);
					d.para(where + "-" + tags[c] + ": " + what[c] + ".").after(60).add();
					Doc.Para tp = d.para().noLabel();
					if (c == 1) tp.text(lead);
					tp.text(token).after(180);
					if (body) {
						tp.add();
					} else {
						d.add(tokenCell(measure, true, tp.build()));
					}
				}
				if (!body) {
					d.para("CELL-E: the corpus's own token, " + corpusToken + ", which is "
							+ String.format("%.2f", Doc.advancePoints(corpusToken, SERIF, 24))
							+ "pt in this face, in the same 4100-twip cell but with Word's "
							+ "default 108-twip cell margins, so the measure is 194.2pt and "
							+ "the token does not fit. This is the corpus's own "
							+ "configuration.").after(60).add();
					d.add(tokenCell(measure, false, d.para().noLabel().text(corpusToken).build()));
					d.para("BODY-E: the same token in the body, where it fits with room to "
							+ "spare (the control).").before(180).after(60).add();
					d.para().noLabel().text(corpusToken).after(180).add();
				}
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		}));

		/*
		 * 7235's two blank pages (ledger6 section 5 item 11).  Our pages 3 and 8 carry 0
		 * and 1 lines; the document is a landscape assessment grid whose first section is
		 * portrait and holds a table far wider than the portrait column, and whose second
		 * section is landscape and continuous.  page-blank and page-empty carry every other
		 * shape that has been suspected of costing or losing a page; this is the one they
		 * do not, and it is cut at compatibility mode 14, which is 7235's.
		 *
		 * A continuous break which also changes the page size is the interesting half: Word
		 * cannot honour "continue on this page" and a new page size at once.  Read off the
		 * golden: which pages Word emits, whether any of them is blank, and which page the
		 * landscape section starts on.
		 */
		PROBES.add(new Probe("page-blank-landscape",
				"an A4 portrait section holding a table 14000 twips wide - well over its "
				+ "9026-twip column - followed by a landscape continuous section, at "
				+ "compatibilityMode 14", () -> {
			Doc d = Doc.create(14);
			d.para("S1. This section is A4 portrait and its text column is 9026 twips. The "
					+ "table below is 14000 twips wide, so it overhangs. " + prose(2)).after(240).add();
			Doc.Table t = new Doc.Table(3500, 3500, 3500, 3500).fixedLayout();
			t.row(SERIF, 20, false, "S1 c1 head", "S1 c2 head", "S1 c3 head", "S1 c4 head");
			for (int r = 1; r <= 6; r++) {
				t.row(SERIF, 20, false, "S1 r" + r + " c1", "S1 r" + r + " c2",
						"S1 r" + r + " c3", "S1 r" + r + " c4");
			}
			d.add(t.build());
			d.para("S1 after the wide table. " + prose(2, 1)).before(240).add();
			d.endSection("continuous", 0);
			// the landscape section, opened by a continuous break: A4 landscape, 1in margins
			d.pageGeometry(16838, 11906, true, 1440, 1440, 1440, 1440);
			for (int i = 0; i < 20; i++) {
				d.para("S2 landscape. " + prose(2, i)).after(160).add();
			}
			return d.pkg();
		}));

		/*
		 * The other half of ledger6 section 5 item 11: on 7235 we paint 173 dot-leader runs
		 * to Word's 42, and our hanging indent inside its cells is 55.86 against Word's
		 * 50.18.  The runs are numbering tabs - w:suff is a tab, the level's own w:pPr
		 * carries a tab stop with w:leader="dot" - and they are inside table cells, where
		 * the label sits so close to the stop that there is barely room for a dot.
		 *
		 * Three numbering definitions, each used once inside a cell and once in the body as
		 * its control.  The label "1." is 180 twips wide and level 0's w:ind is left 720
		 * hanging 360, so the label runs from 360 to 540:
		 *
		 *   numId 40  a left stop at 560 with w:leader="dot" - 20 twips, one point, of
		 *             advance past the label, which is less than one dot
		 *   numId 41  the same stop at 1000 - 23pt of advance, enough for a countable run
		 *             of dots
		 *   numId 42  no tab stop in the level at all (the control: the numbering tab then
		 *             runs to the level's own w:ind left)
		 *
		 * Read off the golden: whether Word paints a leader at a numbering tab inside a
		 * cell at all, how many dots it paints at each advance, and where the wrapped line
		 * of each paragraph starts.
		 */
		PROBES.add(new Probe("tab-leader-in-cell",
				"a w:numPr paragraph inside a table cell whose numbering level has a tab "
				+ "suffix and a w:leader=\"dot\" stop 20 twips past the label, the same at "
				+ "a 460-twip advance, and a level with no stop at all, each with the same "
				+ "paragraph in the body as its control", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"40\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ leaderLevel(0, 560, "dot") + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"41\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ leaderLevel(0, 1000, "dot") + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"42\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ leaderLevel(0, 0, null) + "</w:abstractNum>"
					+ "<w:num w:numId=\"40\"><w:abstractNumId w:val=\"40\"/></w:num>"
					+ "<w:num w:numId=\"41\"><w:abstractNumId w:val=\"41\"/></w:num>"
					+ "<w:num w:numId=\"42\"><w:abstractNumId w:val=\"42\"/></w:num>");
			String[] what = {
				"a dot leader on a stop at 560 twips, 20 twips past the end of the label",
				"a dot leader on a stop at 1000 twips, 460 twips past the end of the label",
				"no tab stop in the level at all" };
			for (int i = 0; i < what.length; i++) {
				int numId = 40 + i;
				d.para("L" + (i + 1) + ": w:numId " + numId + ", " + what[i] + ". The "
						+ "numbered paragraph is first inside a table cell and then in the "
						+ "body.").before(i == 0 ? 0 : 240).after(120).add();
				Doc.Table t = new Doc.Table(4500, 4500);
				t.rowOf(null, null,
						t.cellOf(4500, null, d.para("L" + (i + 1) + " in a cell: this "
								+ "paragraph is long enough to wrap, so the golden shows "
								+ "where its second line starts.").numPr(numId, 0).build()),
						t.cellOf(4500, null, Doc.plainParagraph("L" + (i + 1) + " right cell",
								SERIF, 24)));
				d.add(t.build());
				d.para("L" + (i + 1) + " in the body: this paragraph is long enough to wrap, "
						+ "so the golden shows where its second line starts.")
						.numPr(numId, 0).before(120).after(120).add();
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		}));

		/*
		 * The leader question proper (ledger6 section 5 item 11, second half), which the
		 * first probe could not reach.  Its honoured stop was at 560 twips over a label
		 * ending at 540, so the tab opened 1.78pt where a Liberation Serif period advances
		 * 3.0pt: Word painted no dot, we painted no dot, and nothing was learnt about a
		 * leader of countable length.  What the golden did settle is the stop's own rule -
		 * the numbering tab goes to the first of {the level's explicit stops, w:ind left}
		 * past the end of the label - so a stop which is to be used has to fall SHORT of
		 * w:ind left, and to be readable it has to open several points of advance.
		 *
		 * Two levels, each used once inside a table cell and once in the body as its
		 * control.  Both declare w:ind w:left="2880" w:hanging="2520", so the label "1."
		 * runs from 360 to 540 twips and the paragraph's own indent is at 2880:
		 *
		 *   numId 43  one left stop at 1440 with w:leader="dot" - past the label and 1440
		 *             twips short of w:ind left, so by the rule above it is the stop the
		 *             numbering tab uses, and it opens 900 twips = 45pt of advance, which
		 *             is fifteen periods of the 12pt face
		 *   numId 44  the same w:ind and no w:tabs at all: the numbering tab then runs to
		 *             w:ind left, 2340 twips = 117pt of advance, and no leader is due
		 *
		 * The cell is 7000 twips rather than the first probe's 4500, because a 2880-twip
		 * indent inside a 4500-twip cell would leave a wrapped line 70pt of measure and
		 * the wrap, not the leader, would be what the golden showed.  Read off the golden:
		 * how many dots Word paints over the 45pt advance, where the first glyph after the
		 * tab sits at each level, and whether a wide numbering tab with no stop paints
		 * anything at all.
		 */
		PROBES.add(new Probe("tab-leader-in-cell-2",
				"a w:numPr paragraph whose level declares w:ind left 2880 hanging 2520 and "
				+ "one w:leader=\"dot\" stop at 1440 twips - used, because it falls short "
				+ "of w:ind left, and 45pt wide - and the same level with no stop at all, "
				+ "each once inside a table cell and once in the body", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"43\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ leaderLevel(0, 1440, "dot", 2880, 2520) + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"44\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ leaderLevel(0, 0, null, 2880, 2520) + "</w:abstractNum>"
					+ "<w:num w:numId=\"43\"><w:abstractNumId w:val=\"43\"/></w:num>"
					+ "<w:num w:numId=\"44\"><w:abstractNumId w:val=\"44\"/></w:num>");
			String[] what = {
				"a dot leader on a stop at 1440 twips, 900 twips - 45 points - past the end "
						+ "of the label and 1440 twips short of w:ind left",
				"no tab stop in the level at all, so the numbering tab runs to w:ind left at "
						+ "2880 twips, 2340 twips of advance past the label" };
			for (int i = 0; i < what.length; i++) {
				int numId = 43 + i;
				d.para("L" + (i + 1) + ": w:numId " + numId + ", w:ind left 2880 hanging "
						+ "2520, " + what[i] + ". The numbered paragraph is first inside a "
						+ "table cell and then in the body.").before(i == 0 ? 0 : 240)
						.after(120).add();
				Doc.Table t = new Doc.Table(7000, 2000);
				t.rowOf(null, null,
						t.cellOf(7000, null, d.para("L" + (i + 1) + " in a cell: this "
								+ "paragraph is long enough to wrap, so the golden shows "
								+ "where its second line starts.").numPr(numId, 0).build()),
						t.cellOf(2000, null, Doc.plainParagraph("L" + (i + 1) + " right cell",
								SERIF, 24)));
				d.add(t.build());
				d.para("L" + (i + 1) + " in the body: this paragraph is long enough to wrap, "
						+ "so the golden shows where its second line starts.")
						.numPr(numId, 0).before(120).after(120).add();
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		}));

		/*
		 * 12363's first page (ledger6 section 5 item 12, first half): our body starts
		 * 25.48pt below Word's on page 1.  Its first-page header holds a picture taller
		 * than the w:header distance, and page-tall-header measures the same question for a
		 * header of twelve text lines only - never for a picture, and never on a w:titlePg
		 * first page, where the header which decides page 1 is not the one which decides
		 * page 2.
		 *
		 * The first-page header here holds a caption line and a picture 288pt tall against
		 * a w:header distance of 708 twips (35.4pt) and a top margin of 1440 (72pt), so the
		 * picture alone is four times the top margin.  The default header is one ordinary
		 * line, and the body runs to three pages, so page 2 is the control.  Read off the
		 * golden: where Word's body starts on page 1 and where on page 2.
		 */
		PROBES.add(new Probe("page-tall-header-image",
				"a w:titlePg first-page header holding a picture 288pt tall - far more than "
				+ "the 35.4pt w:header distance and the 72pt top margin - against an "
				+ "ordinary one-line default header on the pages after it", () -> {
			Doc d = Doc.create(15);
			d.addHeader(org.docx4j.wml.HdrFtrRef.FIRST, java.util.Arrays.asList(
					Doc.plainParagraph("HFIRST: the picture below is 72pt wide and 288pt "
							+ "tall; w:header is 708 twips and the top margin 1440", SANS, 16),
					d.pictureParagraph(100, 400, 1440)));
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, SANS, 20,
					"HDEFAULT: one ordinary header line");
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, SANS, 20, "footer");
			for (int i = 0; i < 40; i++) {
				d.para(prose(3, i)).after(160).add();
			}
			return d.pkg();
		}));

		/*
		 * 12363's footer (ledger6 section 5 item 12, second half): 133 of that document's
		 * unmatched lines come from a VML box in the footer at
		 * "margin-top:719.35pt; mso-position-vertical-relative:text", which Word puts off
		 * the page and simply does not draw, and which we paint.  The rule to be confirmed
		 * is that what falls wholly off the page is not painted at all.
		 *
		 * The footer holds three of the same shape: one at margin-top 900pt, which is more
		 * than the 842pt height of the whole A4 page and so cannot be on it wherever the
		 * footer's own line sits; one at the corpus's own margin-top 719.35pt, which is
		 * past the page's foot but not past its height, and which is the value that
		 * produced 12363's 133 lines; and one at margin-top -300pt, which is 300pt above
		 * the footer line and so squarely on the page.  The last is the control: it proves
		 * that Word does draw this shape when it is on the page, so that the absence of
		 * the other two means something.  All three are bare w:pict / v:rect - no
		 * mc:AlternateContent, no DrawingML twin - which is 12363's own shape, and each
		 * holds one line of text whose words appear nowhere else in the document.
		 *
		 * The distinction between 900 and 719.35 is not idle: on b70 our own render draws
		 * the -300pt shape and drops the 900pt one (FOP puts it past the page bottom and
		 * paints nothing), so the corpus's value is the one which has to be cut as well if
		 * the probe is to reproduce what 12363 does.  Read off the golden: whether Word's
		 * PDF carries any glyph of either off-page shape.
		 */
		PROBES.add(new Probe("footer-offpage-shape",
				"a footer holding three VML v:rect shapes with text in them, one at "
				+ "margin-top 900pt - more than the whole page's 842pt height - one at the "
				+ "corpus's own margin-top 719.35pt, and one at margin-top -300pt, on the "
				+ "page, as their control", () -> {
			Doc d = Doc.create(15);
			P off = Doc.plainParagraph("", SERIF, 20);
			off.getContent().clear();
			off.getContent().add(d.vmlRect(
					"position:absolute;margin-left:0;margin-top:900pt;width:300pt;height:40pt;"
					+ "z-index:1;mso-position-vertical-relative:text",
					"OFFPAGE shape text at margin-top 900pt"));
			P corpus = Doc.plainParagraph("", SERIF, 20);
			corpus.getContent().clear();
			corpus.getContent().add(d.vmlRect(
					"position:absolute;margin-left:0;margin-top:719.35pt;width:300pt;height:40pt;"
					+ "z-index:2;mso-position-vertical-relative:text",
					"CORPUSPAGE shape text at margin-top 719.35pt"));
			P on = Doc.plainParagraph("", SERIF, 20);
			on.getContent().clear();
			on.getContent().add(d.vmlRect(
					"position:absolute;margin-left:0;margin-top:-300pt;width:300pt;height:40pt;"
					+ "z-index:3;mso-position-vertical-relative:text",
					"ONPAGE shape text at margin-top -300pt"));
			d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.Arrays.asList(
					Doc.plainParagraph("FOOTER line", SANS, 20), off, corpus, on));
			d.para("The footer of every page holds three VML v:rect shapes, each with a line "
					+ "of text in it: one at margin-top 900pt, which is more than the "
					+ "page's whole 842pt height, one at the corpus's own margin-top "
					+ "719.35pt, and one at margin-top -300pt, which is on the page. "
					+ prose(2)).after(240).add();
			for (int i = 0; i < 30; i++) {
				d.para(prose(3, i)).after(160).add();
			}
			return d.pkg();
		}));
		/*
		 * Two anchored drawings sharing a band (CR-001 batch 46 item 3, section 3.6).  That
		 * batch built the reserving container which lets two wrapTopAndBottom anchors in one
		 * paragraph sit side by side instead of stacking, and read Word's own page for the
		 * pair it was aimed at - but three things it had to guess at are still guesses:
		 * whether Word aligns the two tops when their positionV offsets differ, what it does
		 * when the two boxes overlap in x or touch exactly at the boundary of the
		 * disjointness test, and whether a band can hold anchors from two different
		 * paragraphs.  One document, four cases, each on a 451.3pt column (A4, 1in margins).
		 *
		 *   (a) both fit: 200pt pictures at posOffset 0 and 240pt, positionV 10pt and 12pt -
		 *       deliberately unequal, which is the case the batch found Word does not align
		 *   (b) they overlap by 50pt: 200pt at 0 and 200pt at 150pt
		 *   (c) they touch exactly: 200pt at 0 and 200pt at 200pt
		 *   (d) the pair of (a) split over two paragraphs, one short text paragraph between
		 *
		 * positionH is relativeFrom="column" (not the "margin" the older anchor probes use),
		 * because a posOffset from the column is what the corpus documents carry.  Each
		 * picture is numbered in its own fill, so the two members of a pair are told apart
		 * in the page image as well as by their extents.  Read off the golden: the x and y
		 * of each picture, whether a pair shares a y or keeps its own offsets, how much
		 * vertical space the pair takes from the text after it, and for (d) whether Word
		 * still draws them side by side across the paragraph boundary.
		 */
		PROBES.add(new Probe("anchor-side-by-side",
				"two wp:anchor pictures with wrapTopAndBottom in one paragraph, positionH "
				+ "relativeFrom column and positionV relativeFrom paragraph, on a 451.3pt "
				+ "column: (a) 200pt at posOffset 0 and 200pt at 240pt, positionV 10pt and "
				+ "12pt (both fit, unequal tops); (b) the same at 0 and 150pt (they overlap "
				+ "by 50pt); (c) at 0 and 200pt (they touch exactly); (d) the pair of (a) "
				+ "anchored in two paragraphs with a short text paragraph between them - "
				+ "each picture's x and y, whether a pair shares a y or keeps its own "
				+ "offsets, what the text after it starts at, and whether a band crosses a "
				+ "paragraph boundary", () -> {
			Doc d = Doc.create(15);
			final long PT = 12700;   // EMU per point
			d.para("Four cases. Every picture is 200pt wide and 100pt tall, anchored with "
					+ "wrapTopAndBottom, positionH relativeFrom column and positionV "
					+ "relativeFrom paragraph, in a 451.3pt column. Each carries its own "
					+ "number. Read off each picture's x and y, whether the two members of "
					+ "a pair share a y, and where the text after them starts.")
					.after(240).add();

			d.para().noLabel()
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							0, 10 * PT, "column", 1))
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							240 * PT, 12 * PT, "column", 2))
					.text("(a) both fit: picture 1 at posOffset 0pt and picture 2 at 240pt, "
							+ "positionV 10pt and 12pt.").add();
			d.para("(a) after: the short text paragraph which follows case (a). " + prose(1, 0))
					.after(240).add();

			d.para().noLabel()
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							0, 10 * PT, "column", 3))
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							150 * PT, 12 * PT, "column", 4))
					.text("(b) they overlap by 50pt: picture 3 at posOffset 0pt and picture "
							+ "4 at 150pt, positionV 10pt and 12pt.").add();
			d.para("(b) after: the short text paragraph which follows case (b). " + prose(1, 1))
					.after(240).add();

			d.para().noLabel()
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							0, 10 * PT, "column", 5))
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							200 * PT, 12 * PT, "column", 6))
					.text("(c) they touch exactly: picture 5 at posOffset 0pt and picture 6 "
							+ "at 200pt, positionV 10pt and 12pt.").add();
			d.para("(c) after: the short text paragraph which follows case (c). " + prose(1, 2))
					.after(240).add();

			d.para().noLabel()
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							0, 10 * PT, "column", 7))
					.text("(d) first paragraph: picture 7 at posOffset 0pt, positionV 10pt.").add();
			d.para("(d) between: one short text paragraph, between the two anchored "
					+ "paragraphs. " + prose(1, 3)).add();
			d.para().noLabel()
					.run(d.anchoredImage(200, 100, 200 * PT, 100 * PT, "topAndBottom", null,
							240 * PT, 12 * PT, "column", 8))
					.text("(d) second paragraph: picture 8 at posOffset 240pt, positionV 12pt.").add();
			d.para("(d) after: the short text paragraph which follows case (d). " + prose(1, 4))
					.after(240).add();
			return d.pkg();
		}));

		/*
		 * Toggle properties at more than one level of the style hierarchy (ECMA-376-1
		 * 17.7.3; CR-001 batch 46 item 4, Step B).  StyleUtil.toggle now XORs the twelve,
		 * with two deliberate narrowings of the letter of the spec - an explicit false is
		 * applied rather than XORed, and an upper level which is silent about the property
		 * is no boundary at all, so the document defaults' true is not forced back on.  Both
		 * narrowings were chosen on argument: nothing in 449 corpus documents tells either
		 * of them from the letter, and its Javadoc says a probe settles them.  This is the
		 * probe, and it is two documents because w:docDefaults is a document property.
		 *
		 * toggle-levels, document defaults NOT bold:
		 *   1  a bold paragraph style with a run in a character style <w:b w:val="0"/>
		 *      (narrowing one: expect regular, which the letter would not give)
		 *   2  14924's own shape - a table style whose firstCol condition is w:b, a cell
		 *      with w:cnfStyle firstCol, a run in a character style which is also w:b
		 *      (two levels true: expect regular)
		 *   3  the same cell with a plain run (one level true: expect bold)
		 *   4  a bold paragraph style with a bold character style (two levels true)
		 *   5  the controls: a plain Normal paragraph, and the bold paragraph style alone
		 *
		 * toggle-levels-docdefaults, w:docDefaults rPr w:b:
		 *   6  a paragraph style <w:b w:val="0"/> with a plain run
		 *   7  the same with a run in a character style which is silent on the weight (it
		 *      sets only w:color) - narrowing two: expect the same as 6, where the letter
		 *      would make it bold
		 *   8  a bold paragraph style with a plain run (document defaults true, one style
		 *      level true)
		 *   9  the control: a Normal paragraph
		 *
		 * Every case's line says what it is and is a single run, so a line is wholly one
		 * weight.  Read off the goldens: which lines Word draws in the bold face.
		 */
		PROBES.add(new Probe("toggle-levels",
				"ECMA-376-1 17.7.3 toggle properties over levels of the style hierarchy, "
				+ "document defaults NOT bold: (1) a bold paragraph style with a run in a "
				+ "character style w:b w:val=0; (2) a table style whose firstCol condition "
				+ "is w:b, a cell with w:cnfStyle firstCol, and a run in a character style "
				+ "which is w:b (14924's shape); (3) the same cell with a plain run; (4) a "
				+ "bold paragraph style with a bold character style; (5) a plain Normal "
				+ "paragraph and the bold paragraph style alone, as controls - which lines "
				+ "does Word draw in the bold face", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			d.addParagraphStyle("ProbeBold", "Normal", ppr -> { }, Doc::bold);
			addCharacterStyle(d, "ProbeUnbold", rpr -> rpr.setB(flag(false)));
			addCharacterStyle(d, "ProbeStrong", Doc::bold);
			addTableStyle(d, "ProbeTableStyle", null);
			addTableStyleCondition(d, "ProbeTableStyle",
					org.docx4j.wml.STTblStyleOverrideType.FIRST_COL, Doc::bold);

			d.para("Document defaults are NOT bold. Every case below is one run, so each "
					+ "line is wholly one weight; the line says which case it is.")
					.after(240).add();

			d.para().noLabel().style("ProbeBold").run(bareRun(
					"case 1: paragraph style ProbeBold is w:b, the run is in character style "
					+ "ProbeUnbold which is w:b w:val=0 - one level true, one explicitly false",
					rStyle("ProbeUnbold"))).add();

			P case2 = d.para().noLabel().run(bareRun(
					"case 2: firstCol table-style condition w:b, run in character style "
					+ "ProbeStrong which is w:b - two levels true", rStyle("ProbeStrong"))).build();
			P case3 = d.para().noLabel().run(bareRun(
					"case 3: the same firstCol cell, a plain run - one level true", null)).build();
			P note2 = d.para().noLabel().run(bareRun(
					"case 2 note: this cell is not firstCol, so no condition applies to it", null)).build();
			P note3 = d.para().noLabel().run(bareRun(
					"case 3 note: this cell is not firstCol either", null)).build();
			Doc.Table t = new Doc.Table(4600, 4400).tblLook(false, false, true, false);
			t.rowOf(null, null,
					Doc.Table.cnfStyle(t.cellOf(4600, null, case2), "001000000000"),
					t.cellOf(4400, null, note2));
			t.rowOf(null, null,
					Doc.Table.cnfStyle(t.cellOf(4600, null, case3), "001000000000"),
					t.cellOf(4400, null, note3));
			Tbl tbl = t.build();
			tableStyle(tbl, "ProbeTableStyle");
			d.add(tbl);

			d.para().noLabel().style("ProbeBold").before(240).run(bareRun(
					"case 4: paragraph style ProbeBold is w:b and the run is in character "
					+ "style ProbeStrong which is w:b - two levels true", rStyle("ProbeStrong"))).add();
			d.para().noLabel().run(bareRun(
					"case 5a: Normal paragraph, plain run, no level states the weight - the "
					+ "regular control", null)).add();
			d.para().noLabel().style("ProbeBold").run(bareRun(
					"case 5b: paragraph style ProbeBold is w:b, plain run - the bold control",
					null)).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("toggle-levels-docdefaults",
				"ECMA-376-1 17.7.3 toggle properties with w:docDefaults rPr w:b: (6) a "
				+ "paragraph style w:b w:val=0 with a plain run; (7) the same with a run in "
				+ "a character style which is silent on the weight (it sets only w:color); "
				+ "(8) a bold paragraph style with a plain run - document defaults true and "
				+ "one style level true; (9) a Normal paragraph, as the control - which "
				+ "lines does Word draw in the bold face", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 24);
			Doc.bold(docDefaultsRPr(d));
			d.addParagraphStyle("ProbeUnbold", "Normal", ppr -> { }, rpr -> rpr.setB(flag(false)));
			d.addParagraphStyle("ProbeBold", "Normal", ppr -> { }, Doc::bold);
			addCharacterStyle(d, "ProbeColour", rpr -> {
				org.docx4j.wml.Color c = Doc.F.createColor();
				c.setVal("C00000");
				rpr.setColor(c);
			});

			d.para().noLabel().run(bareRun(
					"The document defaults are bold. Every case below is one run, so each "
					+ "line is wholly one weight; the line says which case it is.", null)).after(240).add();
			d.para().noLabel().style("ProbeUnbold").run(bareRun(
					"case 6: docDefaults bold, paragraph style ProbeUnbold is w:b w:val=0, "
					+ "plain run", null)).add();
			d.para().noLabel().style("ProbeUnbold").run(bareRun(
					"case 7: docDefaults bold, paragraph style ProbeUnbold is w:b w:val=0, "
					+ "run in character style ProbeColour which sets only w:color",
					rStyle("ProbeColour"))).add();
			d.para().noLabel().style("ProbeBold").run(bareRun(
					"case 8: docDefaults bold, paragraph style ProbeBold is w:b, plain run",
					null)).add();
			d.para().noLabel().run(bareRun(
					"case 9: docDefaults bold, Normal paragraph, plain run - the control",
					null)).add();
			return d.pkg();
		}));

		/*
		 * What the weight on a line does to its line box (CR-001 batch 46 Step A, section
		 * 5.4).  Corpus document 8132 is Times New Roman 9pt (Tinos on this machine), and
		 * its bold lines step 10.32pt baseline to baseline in Word where ours step 10.15pt -
		 * 0.17pt a line, which is enough to move an item from the bottom of one page to the
		 * top of the next five times in one document.  The 10.35pt step of its ordinary
		 * lines is not in dispute.  What is not known is which of the line's parts Word
		 * measures the box from: every run, the bold runs alone, or the paragraph mark, whose
		 * own w:b is what docx4j used to put on the body and no longer does.
		 *
		 * Five paragraphs at Times New Roman 9pt, then the same five at Calibri 11pt, each
		 * at least four lines, consecutive, w:line 240 auto with no space before or after,
		 * so both the step inside a paragraph and the step across its boundary are readable:
		 *
		 *   (a) every run regular, the paragraph mark silent on the weight
		 *   (b) every run bold, the paragraph mark bold
		 *   (c) runs of three words alternating bold and regular, so every line holds both
		 *   (d) every run regular, the paragraph mark <w:b/>        (against (a))
		 *   (e) every run bold, the paragraph mark <w:b w:val="0"/> (against (b))
		 *
		 * Every paragraph mark carries the paragraph's own w:rFonts and w:sz, so the only
		 * thing which varies between (a) and (d), and between (b) and (e), is the mark's
		 * weight.  Read off the golden: the baseline-to-baseline step within each paragraph
		 * and across each paragraph boundary, per case, at both sizes.
		 */
		PROBES.add(new Probe("line-box-bold",
				"the baseline-to-baseline step against the weight on the line, at Times New "
				+ "Roman 9pt and then Calibri 11pt, w:line 240 auto with no spacing: (a) "
				+ "every run regular; (b) every run bold; (c) three-word runs alternating "
				+ "bold and regular within every line; (d) regular runs under a bold "
				+ "paragraph mark; (e) bold runs under a w:b w:val=0 paragraph mark - the "
				+ "mark carries the paragraph's own font and size in every case, so only "
				+ "its weight varies (8132 reads Word 10.32pt for bold 9pt lines, ours "
				+ "10.15pt)", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(TIMES_NEW_ROMAN, 18);
			d.para("Five paragraphs at Times New Roman 9pt, then the same five at Calibri "
					+ "11pt. Each is at least four lines, single spaced, with no space "
					+ "before or after, so the step within a paragraph and the step across "
					+ "its boundary are both readable.").after(240).add();
			lineBoxCases(d, "9pt TNR", TIMES_NEW_ROMAN, 18);
			d.para("The same five cases at Calibri 11pt.").before(240).after(240).add();
			lineBoxCases(d, "11pt Calibri", "Calibri", 22);
			return d.pkg();
		}));

		/*
		 * A family no machine has, with a bold run in it (CR-001 batch 46 Step C, section
		 * 4.4b).  Corpus document 9919's theme names a minor Latin family neither Word's
		 * machine nor ours has; Word substituted Sylfaen and emitted it at FontWeight 400
		 * for the document's 1006 bold runs, with no bold resource of any kind, while the
		 * same PDF carries four other bold resources for families Word did have.  Two
		 * questions were left open there, and neither can be answered from that document:
		 * whether Word drops the weight for EVERY missing family or only on the last-resort
		 * path, and whether how the family is named changes it.
		 *
		 *   (a) "Plutext Probe Serif", named directly in w:rFonts, w:family roman with Times
		 *       New Roman's PANOSE-1 in the fontTable
		 *   (b) "Plutext Probe Sans", the same, w:family swiss with Arial's PANOSE-1
		 *   (c) "Plutext Probe Ghost", named directly, with NO fontTable entry at all
		 *   (d) "Plutext Probe Theme", the theme's minor Latin face, named by runs which
		 *       carry only w:asciiTheme/w:hAnsiTheme minorHAnsi - 9919's own shape.  Its
		 *       fontTable entry is (b)'s, so the only thing separating (b) from (d) is how
		 *       the run names the family
		 *
		 * Each case is a regular line, a bold line and a Calibri control line holding a
		 * regular and a bold run, so a case sits beside a family Word has.  Read off the
		 * golden's font resources: the face Word substitutes for each case, and whether the
		 * bold run gets a bold face or, as on 9919, weight 400.
		 */
		PROBES.add(new Probe("missing-family-weight",
				"two invented families no machine has, each with a regular and a bold run: "
				+ "(a) named directly in w:rFonts, w:family roman with Times New Roman's "
				+ "panose; (b) the same, w:family swiss with Arial's panose; (c) named "
				+ "directly with no w:fontTable entry at all; (d) the theme's minor Latin "
				+ "face, named by w:asciiTheme/w:hAnsiTheme minorHAnsi over (b)'s own "
				+ "fontTable entry (9919's shape); each case beside a Calibri control line "
				+ "of a regular and a bold run - which face does Word substitute, and does "
				+ "the bold run get a bold face or weight 400", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 22);
			fontTable(d,
					fontEntry("Plutext Probe Serif", "roman", PANOSE_TIMES, null)
					+ fontEntry("Plutext Probe Sans", "swiss", PANOSE_ARIAL, null)
					+ fontEntry("Plutext Probe Theme", "swiss", PANOSE_ARIAL, null));
			themePart(d, "Plutext Probe Theme", "Plutext Probe Theme");
			d.para("Four cases. Each is a regular line and a bold line in a family which "
					+ "exists on no machine, then a Calibri control line holding a regular "
					+ "run and a bold run.").after(240).add();
			missingFamilyCase(d, "(a)", "Plutext Probe Serif, w:rFonts, family roman",
					allFour("Plutext Probe Serif"));
			missingFamilyCase(d, "(b)", "Plutext Probe Sans, w:rFonts, family swiss",
					allFour("Plutext Probe Sans"));
			missingFamilyCase(d, "(c)", "Plutext Probe Ghost, w:rFonts, no fontTable entry",
					allFour("Plutext Probe Ghost"));
			missingFamilyCase(d, "(d)", "Plutext Probe Theme, minorHAnsi theme reference",
					rpr -> {
						org.docx4j.wml.RFonts rf = Doc.F.createRFonts();
						rf.setAsciiTheme(org.docx4j.wml.STTheme.MINOR_H_ANSI);
						rf.setHAnsiTheme(org.docx4j.wml.STTheme.MINOR_H_ANSI);
						rpr.setRFonts(rf);
					});
			return d.pkg();
		}));

		/*
		 * The numbering label's own width (CR-001 batch 47 item 5).  Until 17.2.0 docx4j
		 * estimated a label at 90 twips a character - 4.5pt, about a digit of an 11pt face -
		 * and that estimate decides the label column of a list block, the gap an inline label
		 * leaves before the text, and whether the numbering tab's stop falls past the end of
		 * the label.  It is wrong in both directions, so the three cases here are the two
		 * directions and a control:
		 *
		 *   numId 45  lvlText "Appendix %1" with w:suff space and w:ind left 0 hanging 0, in
		 *             a 20pt bold paragraph: the estimate gives ten characters plus a space,
		 *             990 twips, where the label is nearly twice that.  With the estimate the
		 *             label wrapped inside its own column ("Appendix" / "A") and the body was
		 *             set beside it
		 *   numId 46  lvlText "Section %1 of the Annex" at 11pt with w:ind left 720
		 *             hanging 360: the label is far wider than the hanging indent, so what follows it is decided
		 *             by w:suff (a tab here) rather than by the indent
		 *   numId 47  the control: "%1." at 11pt with the same left 720 hanging 360, where
		 *             the label fits the hanging indent comfortably
		 *
		 * Read off the golden: the x of the first glyph of the label and of the text after
		 * it, on each of the three paragraphs, and whether Word ever wraps a label inside its
		 * own column.
		 */
		PROBES.add(new Probe("list-label-width",
				"three numbered paragraphs whose labels are wide, wider than their hanging "
				+ "indent, and narrow: lvlText \"Appendix %1\" with w:suff space and no "
				+ "hanging indent in a 20pt bold paragraph, \"Section %1 of the Annex\" at "
				+ "11pt with w:ind left 720 hanging 360 - far wider than that indent - and "
				+ "\"%1.\" at 11pt as the control - the x of each label and of the text after "
				+ "it", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"45\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ labelLevel(0, "Appendix %1", "space", 0, 0, 40) + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"46\"><w:multiLevelType w:val=\"multilevel\"/>"
					+ labelLevel(0, "Section %1 of the Annex", "tab", 720, 360, 22) + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"47\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ labelLevel(0, "%1.", "tab", 720, 360, 22) + "</w:abstractNum>"
					+ "<w:num w:numId=\"45\"><w:abstractNumId w:val=\"45\"/></w:num>"
					+ "<w:num w:numId=\"46\"><w:abstractNumId w:val=\"46\"/></w:num>"
					+ "<w:num w:numId=\"47\"><w:abstractNumId w:val=\"47\"/></w:num>");

			d.para("Three numbered paragraphs, each with a label of a different width against "
					+ "its own indent. Read the x of each label and of the first glyph of the "
					+ "text after it.").after(240).add();

			d.para("L1: the label is \"Appendix A\" in 20pt bold with w:suff space and no "
					+ "hanging indent, so what follows the label is one space after it. "
					+ prose(1, 0))
					.font(SERIF, 40).numPr(45, 0).markSize(40)
					.markRPr(pr -> pr.setB(new org.docx4j.wml.BooleanDefaultTrue()))
					.before(120).after(120).add();

			d.para("L2: the label is \"Section 1 of the Annex\" at 11pt, far wider than the "
					+ "360-twip hanging indent, so w:suff decides what follows it. " + prose(1, 1))
					.numPr(46, 0).before(120).after(120).add();

			d.para("L3 control: the label is \"1.\" at 11pt, narrower than the 360-twip "
					+ "hanging indent. " + prose(1, 2))
					.numPr(47, 0).before(120).after(120).add();

			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		/*
		 * 9919's Sylfaen-400 path (CR-001 batch 47 close-out, the probes waiting for a
		 * golden; ledger6 Amendment D).  missing-family-weight settled that Word substitutes
		 * an absent family by its fontTable w:family and KEEPS the weight, via w:rFonts or the
		 * theme alike - so 9919, whose 1006 bold runs Word drew in Sylfaen at weight 400 with
		 * no bold resource at all, is a different path.  Its fontTable entry differs from the
		 * probe's case (d) in two things, and its family name is a third candidate:
		 *
		 *   (a) "Plutext Probe Alt", w:family swiss with Arial's panose, and a w:altName
		 *       naming a SECOND absent family, "Plutext Probe Alt Two"
		 *   (b) "Plutext Probe Thin", w:family swiss with a LIGHT panose - weight digit 03
		 *       (020B0304020202020204) where Arial's is 06
		 *   (c) "Plutext Probe Light", w:family swiss with Arial's panose, the family NAMED as
		 *       a light face
		 *   (d) all three at once, through the theme's minor Latin face as 9919 names it
		 *
		 * Each case is a regular line, a bold line and a Calibri control line.  Read off the
		 * golden's font resources: the face Word substitutes for each case and the weight
		 * its bold run gets - 700 with a bold resource, as missing-family-weight found, or
		 * 400 with none, as 9919's.
		 */
		PROBES.add(new Probe("missing-family-weight-2",
				"four more invented families, each with a regular and a bold run beside a "
				+ "Calibri control: (a) a fontTable w:altName naming a second absent family; "
				+ "(b) a light panose (weight digit 03); (c) a family named \"... Light\"; "
				+ "(d) all three through the theme's minor Latin face, 9919's route - which "
				+ "face does Word substitute, and does the bold run get a bold face or "
				+ "weight 400", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 22);
			fontTable(d,
					fontEntry("Plutext Probe Alt", "swiss", PANOSE_ARIAL, "Plutext Probe Alt Two")
					+ fontEntry("Plutext Probe Thin", "swiss", PANOSE_ARIAL_LIGHT, null)
					+ fontEntry("Plutext Probe Light", "swiss", PANOSE_ARIAL, null)
					+ fontEntry("Plutext Probe Theme Light", "swiss", PANOSE_ARIAL_LIGHT,
							"Plutext Probe Theme Light Two"));
			themePart(d, "Plutext Probe Theme Light", "Plutext Probe Theme Light");
			d.para("Four cases. Each is a regular line and a bold line in a family which "
					+ "exists on no machine, then a Calibri control line holding a regular "
					+ "run and a bold run.").after(240).add();
			missingFamilyCase(d, "(a)", "Plutext Probe Alt, w:altName to a second absent family",
					allFour("Plutext Probe Alt"));
			missingFamilyCase(d, "(b)", "Plutext Probe Thin, light panose 020B03",
					allFour("Plutext Probe Thin"));
			missingFamilyCase(d, "(c)", "Plutext Probe Light, a family named Light",
					allFour("Plutext Probe Light"));
			missingFamilyCase(d, "(d)", "Plutext Probe Theme Light, minorHAnsi theme reference "
					+ "with altName and light panose",
					rpr -> {
						org.docx4j.wml.RFonts rf = Doc.F.createRFonts();
						rf.setAsciiTheme(org.docx4j.wml.STTheme.MINOR_H_ANSI);
						rf.setHAnsiTheme(org.docx4j.wml.STTheme.MINOR_H_ANSI);
						rpr.setRFonts(rf);
					});
			return d.pkg();
		}));

		/*
		 * The USE_TYPO_METRICS rule (docx4j eb00c6be2).  Word lays Aptos out on its typo box
		 * (13.45pt at 11pt, measured), not its usWin box (14.13); Aptos' typo and hhea boxes
		 * are equal, so that measurement cannot say whether Word takes the TYPO box or the
		 * HHEA box for a font which sets the flag.  Bierstadt can: its Regular face sets the
		 * flag with sTypo 1520/-532/410 = 2462 against hhea 1802/-539/0 = 2341 and usWin
		 * 1802 + 539 = 2341, so at 11pt the typo rule gives 13.22pt a line and the hhea or
		 * usWin rule 12.57.  DokChampa sets the bit in an OS/2 table of VERSION 3, where the
		 * flag is not defined (typo 2754, hhea and usWin 3967 - 14.79pt against 21.31): does
		 * Word read the bit regardless of the version?  Aptos and Calibri are the controls.
		 *
		 * Twenty single-spaced lines in each face, w:line 240 auto, no spacing.  Read off
		 * the golden: the baseline step in each block.
		 */
		PROBES.add(new Probe("line-box-typo-metrics",
				"the baseline-to-baseline step of twenty single-spaced 11pt lines in "
				+ "Bierstadt (USE_TYPO_METRICS set; typo box 2462 of 2048 against hhea and "
				+ "usWin 2341: 13.22pt against 12.57), DokChampa (the bit set in an OS/2 "
				+ "version 3 table: typo 2754 against 3967), and the controls Aptos (typo = "
				+ "hhea 2500 against usWin 2631) and Calibri (no flag, 2500 either way)",
				() -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun("Calibri", 22);
			d.para("Four blocks of twenty single-spaced 11pt lines, one face each, with a "
					+ "spaced Calibri heading line before each: Bierstadt, DokChampa, Aptos, "
					+ "Calibri. Read the baseline step within each block.").after(240).add();
			String[][] faces = {
				{ "Bierstadt", "T1 Bierstadt 11pt: USE_TYPO_METRICS set, typo 2462 against hhea and usWin 2341" },
				{ "DokChampa", "T2 DokChampa 11pt: the bit set in an OS/2 version 3 table, typo 2754 against 3967" },
				{ "Aptos", "T3 Aptos 11pt: the flag set, typo and hhea both 2500 against usWin 2631" },
				{ "Calibri", "T4 Calibri 11pt: no flag, 2500 every way" } };
			for (String[] f : faces) {
				d.para(f[1]).before(240).after(120).add();
				for (int i = 0; i < 20; i++) {
					d.para(f[0] + " line " + (i + 1) + ": " + prose(1, i)).font(f[0], 22)
							.markRPr(markFont(f[0], 22, null)).add();
				}
			}
			return d.pkg();
		}));

		/*
		 * The numbering tab's dot leader takes its step from which face and size?  Item 5(b)
		 * gives the leader the PARAGRAPH's face and size, and tab-leader-in-cell-2 cannot
		 * separate that from "Arial at the label's size": Arial's period at the label's
		 * 11.04pt (3.069pt) and Liberation Serif's at the paragraph's 12pt (3.000pt) round
		 * to the same 13 grid cells, and the step is what decides the dot count.  So here the
		 * two sizes are far apart in both directions:
		 *
		 *   numId 48  the level's own w:rPr at 8pt under a 16pt paragraph
		 *   numId 49  the level's own w:rPr at 16pt under an 8pt paragraph
		 *   numId 50  the level's own w:rPr at 8pt, and the level's w:rFonts Arial, under a
		 *             16pt Times New Roman paragraph - the face and the size both differing
		 *
		 * Each once in the body, the stop at 1440 twips under w:ind left 2880 hanging 2520 as
		 * in tab-leader-in-cell-2.  Read off the golden: the dot count and step of each run.
		 */
		PROBES.add(new Probe("tab-leader-sizes",
				"the numbering tab's dot leader where the label's size differs from the "
				+ "paragraph's: the level's w:rPr at 8pt under a 16pt paragraph, at 16pt "
				+ "under an 8pt paragraph, and at 8pt Arial under a 16pt Times New Roman "
				+ "paragraph, each with a w:leader=\"dot\" stop at 1440 twips under w:ind "
				+ "left 2880 hanging 2520 - the dot count and step of each run", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(
					"<w:abstractNum w:abstractNumId=\"48\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ sizedLeaderLevel(0, 1440, "dot", 2880, 2520, 16, null) + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"49\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ sizedLeaderLevel(0, 1440, "dot", 2880, 2520, 32, null) + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"50\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ sizedLeaderLevel(0, 1440, "dot", 2880, 2520, 16, "Arial") + "</w:abstractNum>"
					+ "<w:num w:numId=\"48\"><w:abstractNumId w:val=\"48\"/></w:num>"
					+ "<w:num w:numId=\"49\"><w:abstractNumId w:val=\"49\"/></w:num>"
					+ "<w:num w:numId=\"50\"><w:abstractNumId w:val=\"50\"/></w:num>");
			d.para("Three numbered paragraphs whose label size differs from the paragraph's, "
					+ "each with a dot leader from the label to a stop at 1440 twips. Read the "
					+ "dot count and the step of each run.").after(240).add();
			d.para("S1: label 8pt, paragraph 16pt. " + prose(1, 0)).font(SERIF, 32)
					.numPr(48, 0).markRPr(markFont(SERIF, 32, null)).before(120).after(120).add();
			d.para("S2: label 16pt, paragraph 8pt. " + prose(1, 1)).font(SERIF, 16)
					.numPr(49, 0).markRPr(markFont(SERIF, 16, null)).before(120).after(120).add();
			d.para("S3: label 8pt Arial, paragraph 16pt Times New Roman. " + prose(1, 2))
					.font(TIMES_NEW_ROMAN, 32).numPr(50, 0)
					.markRPr(markFont(TIMES_NEW_ROMAN, 32, null)).before(120).after(120).add();
			d.para("after. " + prose(1, 3)).before(240).add();
			return d.pkg();
		}));

		/*
		 * The numbering tab's leader of a kind other than dot (item 5(b)'s unmeasured
		 * mapping): w:leader hyphen, underscore, heavy and middleDot on the level's own stop,
		 * which docx4j maps to leader-pattern="rule" for the first three as the paragraph-tab
		 * path does, and to dots for middleDot.  A rule leader has no repeating unit, so the
		 * layout manager reports nothing painted and keeps the w:suff space.  Read off the
		 * golden: what Word paints for each kind, from where to where, and whether a space
		 * glyph precedes it.
		 */
		PROBES.add(new Probe("numbering-leader-kinds",
				"the numbering tab's leader of each kind Word has - hyphen, underscore, heavy "
				+ "and middleDot - on a stop at 1440 twips under w:ind left 2880 hanging "
				+ "2520, each once in the body, with the dot kind as the control: what Word "
				+ "paints for each, from where to where", () -> {
			Doc d = Doc.create(15);
			String[] kinds = { "dot", "hyphen", "underscore", "heavy", "middleDot" };
			StringBuilder num = new StringBuilder();
			for (int i = 0; i < kinds.length; i++) {
				/* The level names the label's own face and size, so the label does not lean
				 * on the theme default.  It did, and the two machines answer it differently:
				 * the probe has no theme part, Word 365 gives such a document Aptos and
				 * docx4j's built-in Office theme gives Calibri, so Word drew the label in
				 * Aptos 11.04pt and we in Calibri's clone Carlito at 11.00 - 8.349pt wide
				 * against Word's 9.06.  That is 0.71pt of the leader's advance, and at this
				 * probe's 3.60pt step it decided whether the run held eleven characters or
				 * twelve: 43.199pt of room is 11.9997 steps and 43.22 is 12.006.  Aptos has
				 * no metric clone, so on a machine without it the count could not be Word's
				 * whatever the exporter did - the probe was measuring the theme default and
				 * the font substitution, not the leader.  Liberation Serif is on both
				 * machines.  (CR-001 batch 48 item 7; the golden wants re-cutting) */
				num.append("<w:abstractNum w:abstractNumId=\"" + (51 + i) + "\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
						+ sizedLeaderLevel(0, 1440, kinds[i], 2880, 2520, 22, "Liberation Serif")
						+ "</w:abstractNum>");
			}
			for (int i = 0; i < kinds.length; i++) {
				num.append("<w:num w:numId=\"" + (51 + i) + "\"><w:abstractNumId w:val=\"" + (51 + i) + "\"/></w:num>");
			}
			d.numberingXml(num.toString());
			d.para("Five numbered paragraphs, one leader kind each on the level's stop at "
					+ "1440 twips: dot as the control, then hyphen, underscore, heavy and "
					+ "middleDot. Read what is painted between the label and the text.")
					.after(240).add();
			for (int i = 0; i < kinds.length; i++) {
				d.para("K" + (i + 1) + " w:leader " + kinds[i] + ": " + prose(1, i))
						.numPr(51 + i, 0).before(120).after(120).add();
			}
			d.para("after. " + prose(1, 5)).before(240).add();
			return d.pkg();
		}));

		/*
		 * CR-001 batch 48 item 3.  The two break opportunities corpus document 5253
		 * measures, each with its control, on a narrow measure so that whether the break
		 * is taken decides the line.  UAX #14 rule LB25 keeps a hyphen with the digits
		 * after it, and Word breaks there; FOP's pair table, which predates Unicode 8.0's
		 * LB24, breaks between a letter and a per-cent sign, and Word does not.  Read off
		 * the golden: for each pair, which of the two lines the token's tail is on.
		 */
		PROBES.add(new Probe("break-opportunities",
				"a hyphen before digits and a per-cent sign after a letter, each against "
				+ "its control - a hyphen before letters, a per-cent sign after digits, an "
				+ "en dash and a solidus - straddling a 120.0pt measure: where Word breaks "
				+ "and where it does not", () -> {
			Doc d = Doc.create(15);
			// A4 portrait with 4753-twip side margins: a body measure of 2400 twips = 120.0pt
			d.pageGeometry(11906, 16838, false, 1440, 4753, 1440, 4753);
			final int measure = 2400;
			final int advTw = Doc.advanceTwipsCeil("0", SERIF, 24);   // 120, as break-longword
			if (advTw != 120) throw new IllegalStateException("Liberation Serif's digit advance "
					+ "is " + advTw + " twips, not the 120 this probe's padding is built on");

			d.para("Each pair below is a padding run of digits - every one exactly 120 twips "
					+ "wide in Liberation Serif at 12pt - then a token which straddles the "
					+ "2400-twip (120.0pt) measure. Read where the token's tail goes: on the "
					+ "first line, or the second.").after(240).add();

			// token, what it tests, and where the break under test is (0-based, before this
			// character); the pad is sized so the break under test sits past the measure
			String[][] cases = {
				{ "1997-05-12", "A", "a hyphen before digits: LB25 keeps them together and "
						+ "Word breaks after the hyphen", "5" },
				{ "alpha-beta", "B", "a hyphen before letters, the control: both break after "
						+ "the hyphen", "6" },
				{ "VAT% paid", "C", "a per-cent sign after a letter: FOP's pair table breaks "
						+ "before the sign and Word does not", "3" },
				{ "100% paid", "D", "a per-cent sign after digits, the control: neither "
						+ "breaks before the sign", "3" },
				{ "alpha–beta", "E", "an en dash, the control: class BA, both break "
						+ "after it", "6" },
				{ "alpha/beta", "F", "a solidus, the control: FOP breaks after it and Word "
						+ "does not (word-layout-rules 4.3)", "6" },
			};
			for (String[] c : cases) {
				String token = c[0];
				String tag = c[1];
				int at = Integer.parseInt(c[3]);
				// the head up to the break under test must fit and the tail must not: pad so
				// that the head ends 60 twips (half a digit) inside the measure
				int headTw = Doc.advanceTwipsCeil(token.substring(0, at), SERIF, 24);
				int spaceTw = Doc.advanceTwipsCeil(" ", SERIF, 24);
				int padChars = Math.max(1, (measure - headTw - spaceTw - 60) / advTw);
				String pad = digitToken(padChars);
				int startTw = padChars * advTw + spaceTw;
				d.para(tag + ": " + c[2] + ". The padding is " + padChars + " characters = "
						+ (padChars * advTw / 20.0) + "pt, so the token opens at "
						+ (startTw / 20.0) + "pt and the character under test would fall at "
						+ ((startTw + headTw) / 20.0) + "pt of the 120.0pt measure.")
						.after(60).add();
				d.para().noLabel().text(pad + " " + token).after(180).add();
			}
			d.para("after.").before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------------- CR-001 batch 48
		//                                   item 9: where a left paragraph border stands
		//                                   when the first line is hung out to its left

		PROBES.add(new Probe("border-hanging",
				"a left paragraph border against a hanging indent, a numbered paragraph "
				+ "and a w:firstLine control: whether Word stands the bar against the "
				+ "leftmost text edge or against w:ind left", () -> {
			Doc d = Doc.create(15);
			d.numberingXml("<w:abstractNum w:abstractNumId=\"70\">"
					+ "<w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, null, 1134, 1134)
					+ "</w:abstractNum>"
					+ "<w:num w:numId=\"70\"><w:abstractNumId w:val=\"70\"/></w:num>");

			// the bordered paragraphs are kept apart by an unbordered one, so that the
			// exporter's borders container does not merge them into one bar
			String tail = "This paragraph is long enough to wrap, so the golden shows the "
					+ "continuation lines' left edge as well as the first line's. "
					+ Doc.prose(2);

			d.para("Each bordered paragraph below carries a left w:pBdr of w:sz 18 "
					+ "(2.25pt) and w:space 8, and nothing on the other three sides. Read "
					+ "the bar's x against the paragraph's two text edges: the first "
					+ "line's and the continuation lines'.").after(240).add();

			d.para("A: w:ind left 1134 hanging 1134, so the first line starts at the "
					+ "margin and the lines after it 56.7pt in.").after(60).add();
			d.para(tail).indent(1134, 0, 1134).leftBorder(18, 8).after(180).add();

			d.para("B: the same indent from a numbering level (w:ind left 1134 hanging "
					+ "1134 on the level), so the label stands where A's first line "
					+ "does.").after(60).add();
			d.para(tail).numPr(70, 0).leftBorder(18, 8).after(180).add();

			d.para("C: w:ind left 1134 firstLine 567, the control: the first line is "
					+ "indented FORWARD, so w:ind left is the leftmost text edge.")
					.after(60).add();
			d.para(tail).indent(1134, 567, 0).leftBorder(18, 8).after(180).add();

			d.para("D: w:ind left 1134 and no first-line indent at all, the second "
					+ "control.").after(60).add();
			d.para(tail).indent(1134, 0, 0).leftBorder(18, 8).after(180).add();

			d.para("E: w:ind left 1134 hanging 1134 with w:space 0, so the bar has no "
					+ "gap to stand off by.").after(60).add();
			d.para(tail).indent(1134, 0, 1134).leftBorder(18, 0).after(180).add();

			d.para("after.").before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------------- CR-001 batch 48
		//                                   item 4: a VML text box whose text Word turns
		//                                   on its side, and the table cell that does it

		PROBES.add(new Probe("vml-textbox-vertical",
				"a VML v:rect text box of layout-flow:vertical, one of them with "
				+ "mso-layout-flow-alt:bottom-to-top, against a horizontal box of the same "
				+ "shape and a w:textDirection btLr table cell beside them: which way the "
				+ "text runs, what measure it is laid along, and where the first character "
				+ "stands", () -> {
			Doc d = Doc.create(15);

			// 1139's shape: a narrow tall legend beside a table, 16.5pt wide and 93.75pt
			// high, whose label is 17 characters long
			final String LABEL = "Vertical legend A";
			final String BOX = "position:absolute;margin-left:0;margin-top:%s;width:16.5pt;"
					+ "height:93.75pt;z-index:%d;mso-position-vertical-relative:text%s";

			d.para("Each box below is 16.5pt wide and 93.75pt high, so a horizontal line in "
					+ "it has 16.5pt of measure and a vertical one 93.75pt. Read which way "
					+ "the text runs and how many lines it takes.").after(240).add();

			d.para("A: layout-flow:vertical, which Word reads as its tbRl - the text runs "
					+ "down the box.").after(60).add();
			P a = Doc.plainParagraph("", SERIF, 20);
			a.getContent().clear();
			a.getContent().add(d.vmlRect(String.format(BOX, "0", 1, ""),
					"layout-flow:vertical", LABEL));
			d.add(a);
			d.para("A tail paragraph, so the box has a line to be anchored to.")
					.before(120).after(240).add();

			d.para("B: layout-flow:vertical with mso-layout-flow-alt:bottom-to-top, Word's "
					+ "btLr - the text runs up the box.").after(60).add();
			P b = Doc.plainParagraph("", SERIF, 20);
			b.getContent().clear();
			b.getContent().add(d.vmlRect(String.format(BOX, "0", 2, ""),
					"layout-flow:vertical;mso-layout-flow-alt:bottom-to-top",
					"Vertical legend B"));
			d.add(b);
			d.para("A tail paragraph, so the box has a line to be anchored to.")
					.before(120).after(240).add();

			d.para("C: the control, no layout-flow at all - the same box laid out across "
					+ "its 16.5pt width.").after(60).add();
			P c = Doc.plainParagraph("", SERIF, 20);
			c.getContent().clear();
			c.getContent().add(d.vmlRect(String.format(BOX, "0", 3, ""), "Horizontal C"));
			d.add(c);
			d.para("A tail paragraph, so the box has a line to be anchored to.")
					.before(120).after(240).add();

			d.para("D: the same rotation as a table asks for it, w:textDirection btLr in "
					+ "the first cell of a two-cell row 93.75pt (1875 twips) tall.")
					.after(60).add();
			Doc.Table t = new Doc.Table(330, 5000).fixedLayout().borders(4);
			t.rowOf(1875, org.docx4j.wml.STHeightRule.EXACT,
					Doc.Table.textDirection(t.cell("Vertical legend D", SERIF, 20, 1, 330), "btLr"),
					t.cell("The cell beside it, whose text is horizontal. " + Doc.prose(1),
							SERIF, 20, 1, 5000));
			d.add(t.build());

			d.para("after.").before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------------- CR-001 batch 49
		//                                   item 0b: the theme faces of a package that has
		//                                   no theme part at all.  docx4j's built-in Office
		//                                   theme is the pre-2024 one (Calibri / Cambria);
		//                                   Word 365's is Aptos / Aptos Display.  Which one
		//                                   Word actually draws here is what the golden says.

		PROBES.add(new Probe("theme-fonts-no-theme-part",
				"a package with NO theme part whose runs reference the theme faces - "
				+ "w:asciiTheme minorHAnsi (the body slot), majorHAnsi (the heading slot), "
				+ "and a run with no w:rFonts at all, so what resolves is the document "
				+ "defaults' own minorHAnsi reference - each as a line of digits and a line "
				+ "of lower-case letters at 11pt, against controls in an explicit Calibri "
				+ "and an explicit Cambria: WHICH FACE Word draws each line in, and what the "
				+ "line advances to", () -> {
			// createPackage puts a theme part in since 17.2.0; this probe's whole subject
			// is a package that has none, and its docx must stay the one Word's golden was
			// cut from
			Doc d = Doc.create(15).noThemePart();

			// the same two strings in every case, so the advances compare directly; the
			// paragraph label (P01, P02, ...) keeps each extracted line distinct
			final String DIGITS = "0123456789 0123456789 0123456789";
			final String LOWER = "abcdefghijklmnopqrstuvwxyz abcdefghijklmnopqrstuvwxyz";

			d.para("This package has no theme part. Each pair of lines below is one way of "
					+ "asking for a theme face, at 11pt: read the FACE the glyphs are drawn "
					+ "in and the advance of the whole line, against the two explicit "
					+ "controls at the end.").after(240).add();

			d.para("A: w:rFonts w:asciiTheme=\"minorHAnsi\" w:hAnsiTheme=\"minorHAnsi\", "
					+ "the body slot, with no explicit face.").after(60).add();
			d.para().font(SERIF, 22)
					.run(Doc.themeRun(DIGITS, org.docx4j.wml.STTheme.MINOR_H_ANSI, 22)).add();
			d.para().font(SERIF, 22)
					.run(Doc.themeRun(LOWER, org.docx4j.wml.STTheme.MINOR_H_ANSI, 22))
					.after(180).add();

			d.para("B: w:rFonts w:asciiTheme=\"majorHAnsi\" w:hAnsiTheme=\"majorHAnsi\", "
					+ "the heading slot.").after(60).add();
			d.para().font(SERIF, 22)
					.run(Doc.themeRun(DIGITS, org.docx4j.wml.STTheme.MAJOR_H_ANSI, 22)).add();
			d.para().font(SERIF, 22)
					.run(Doc.themeRun(LOWER, org.docx4j.wml.STTheme.MAJOR_H_ANSI, 22))
					.after(180).add();

			d.para("C: a run with no w:rPr at all, so its face and size come from the "
					+ "document defaults, whose w:rFonts is itself minorHAnsi and whose "
					+ "w:sz is 22.").after(60).add();
			d.para().font(SERIF, 22).bareText(DIGITS).add();
			d.para().font(SERIF, 22).bareText(LOWER).after(180).add();

			d.para("D: the control, an explicit w:ascii=\"Calibri\" at 11pt - what docx4j "
					+ "answers for the minorHAnsi slot of its built-in theme.")
					.after(60).add();
			d.para().font(SERIF, 22).run(DIGITS, "Calibri", 22, null).add();
			d.para().font(SERIF, 22).run(LOWER, "Calibri", 22, null).after(180).add();

			d.para("E: the second control, an explicit w:ascii=\"Cambria\" at 11pt - what "
					+ "docx4j answers for the majorHAnsi slot.").after(60).add();
			d.para().font(SERIF, 22).run(DIGITS, "Cambria", 22, null).add();
			d.para().font(SERIF, 22).run(LOWER, "Cambria", 22, null).after(180).add();

			d.para("after.").before(240).add();
			return d.pkg();
		}));


		// ---------------------------------------------------------------- CR-028 phase 1
		//                                   the Arabic ligature probe (CR-020 §8), generated:
		//                                   its font is EMBEDDED with FontEmbedder, where the
		//                                   hand-made original (make_probe.py, 2026-09-27)
		//                                   wrote an entry Word ignored (no w:sig).  Only
		//                                   registered when the font file is on this machine.

		File notoNaskh = new File(System.getProperty("fidelity.font.notoNaskhArabic",
				"/usr/share/fonts/noto/NotoNaskhArabic-Regular.ttf"));
		if (notoNaskh.isFile()) {
			PROBES.add(new Probe("ligatures-arabic",
					"w14:ligatures on Arabic w:cs runs: vowelled Allah (Noto liga), lillah (Noto dlig), bare "
					+ "Allah and a phrase, under absent/none/standard/contextual/discretional/standardContextual/all, "
					+ "in EMBEDDED Noto Naskh Arabic (FontEmbedder: obfuscated part, w:sig, w:embedTrueTypeFonts), "
					+ "Arial, Traditional Arabic and Arabic Typesetting, with a Calibri Latin control; the Latin "
					+ "rows say whether Word honours the setting at all, the Noto rows whether it applies it to "
					+ "Arabic, and the F0 rows draw in the embedded font only if the entry is one Word acts on", () -> {
				Doc d = Doc.create(15);
				d.documentDefaultRun("Calibri", 22);
				final String NOTO = "Noto Naskh Arabic";
				final String[] FONTS = { NOTO, "Arial", "Traditional Arabic", "Arabic Typesetting" };
				final org.docx4j.w14.STLigatures[] SETTINGS = { null, org.docx4j.w14.STLigatures.NONE,
						org.docx4j.w14.STLigatures.STANDARD, org.docx4j.w14.STLigatures.CONTEXTUAL,
						org.docx4j.w14.STLigatures.DISCRETIONAL, org.docx4j.w14.STLigatures.STANDARD_CONTEXTUAL,
						org.docx4j.w14.STLigatures.ALL };
				final String A = "\u0627\u0644\u0644\u0651\u0670\u0647";   // Allah, vowelled: Noto liga -> U+FDF2
				final String B = "\u0644\u0644\u0647";                       // lillah: Noto dlig
				final String C = "\u0627\u0644\u0644\u0647";                 // Allah, bare
				final String PHRASE = "\u0628\u0633\u0645 \u0627\u0644\u0644\u0647 \u0627\u0644\u0631\u062D\u0645\u0646 \u0627\u0644\u0631\u062D\u064A\u0645";
				final String LATIN = "office fi fl ffi ffl stick";

				org.docx4j.fonts.FontEmbedder.embed(d.pkg(), notoNaskh, NOTO, org.docx4j.fonts.FontEmbedder.Style.REGULAR);
				org.docx4j.wml.Fonts fonts = d.mdp().getFontTablePart().getContents();
				for (String f : new String[] { "Calibri", "Arial", "Traditional Arabic", "Arabic Typesetting" }) {
					org.docx4j.wml.Fonts.Font bare = new org.docx4j.wml.Fonts.Font();
					bare.setName(f);
					fonts.getFont().add(bare);
				}

				java.util.function.Function<org.docx4j.w14.STLigatures, java.util.function.Consumer<org.docx4j.wml.RPr>> lig = setting -> rpr -> {
					if (setting != null) {
						org.docx4j.w14.CTLigatures l = new org.docx4j.w14.CTLigatures();
						l.setVal(setting);
						rpr.setLigatures(l);
					}
				};
				d.para().noLabel().before(120).after(0).run("w14:ligatures Arabic probe. Each row: label \"F<font> S<setting>\", "
						+ "then the run. Texts: A=vowelled Allah (Noto liga), B=lillah (Noto dlig), C=bare Allah, then a phrase.",
						"Calibri", 16, null).add();
				for (int si = 0; si < SETTINGS.length; si++) {
					d.para().noLabel().before(120).after(0).run("L S" + si + " " + (SETTINGS[si] == null ? "absent" : SETTINGS[si].value())
							+ " Calibri", "Calibri", 16, null).add();
					d.para().noLabel().after(0).run(LATIN, "Calibri", 36, lig.apply(SETTINGS[si])).add();
				}
				for (int fi = 0; fi < FONTS.length; fi++) {
					for (int si = 0; si < SETTINGS.length; si++) {
						final org.docx4j.w14.STLigatures setting = SETTINGS[si];
						d.para().noLabel().before(120).after(0).run("F" + fi + " S" + si + " " + FONTS[fi] + " / "
								+ (setting == null ? "absent" : setting.value()), "Calibri", 16, null).add();
						P p = d.para().noLabel().after(0).run(A + " " + B + " " + C + " " + PHRASE, FONTS[fi], 36, rpr -> {
							rpr.setRtl(new BooleanDefaultTrue());
							org.docx4j.wml.HpsMeasure szCs = Doc.F.createHpsMeasure();
							szCs.setVal(BigInteger.valueOf(36));
							rpr.setSzCs(szCs);
							org.docx4j.wml.CTLanguage lang = Doc.F.createCTLanguage();
							lang.setBidi("ar-SA");
							rpr.setLang(lang);
							lig.apply(setting).accept(rpr);
						}).add();
						if (p.getPPr() == null) p.setPPr(Doc.F.createPPr());
						p.getPPr().setBidi(new BooleanDefaultTrue());
					}
				}
				return d.pkg();
			}));
		} else {
			System.err.println("ligatures-arabic not generated: no font at " + notoNaskh
					+ " (-Dfidelity.font.notoNaskhArabic=<path to NotoNaskhArabic-Regular.ttf>)");
		}

		// ---------------------------------------------------------------- CR-021 phase 0
		//                                   mc:AlternateContent: which branch Word draws, and
		//                                   what a list and a bound content control inside a
		//                                   text box do - measured with branches that DIFFER,
		//                                   so the drawn branch is read from the text itself

		PROBES.add(new Probe("mc-textbox-branches-numbered",
				"a text box written as mc:AlternateContent whose two branches DIFFER: the wps "
				+ "Choice holds two items of the body's list A (w:num 80) and one of a list B "
				+ "(w:num 81) seen nowhere else before it; the VML Fallback holds three of A and "
				+ "two of B; three body items of A before the box and three after, then one body "
				+ "item of B - which branch Word draws, what its items are numbered, and whether "
				+ "the body's count after the box is advanced by the box's paragraphs at all, "
				+ "once or twice (TraversalUtil visits both branches; numbering-stories says a "
				+ "text box is its own story)", () -> {
			Doc d = Doc.create(15);
			d.numberingXml(abstractDecimal(80) + num(80, 80) + abstractDecimal(81) + num(81, 81));
			d.para("Every numbered paragraph here is list A (w:num 80) unless it says list B "
					+ "(w:num 81). The text box's two branches differ, so the branch drawn is "
					+ "read from its text, and the body's count after the box from its labels.")
					.after(120).add();
			for (int k = 1; k <= 3; k++) d.para("body item of list A").numPr(80, 0).add();
			List<P> choice = new ArrayList<>();
			for (int k = 1; k <= 2; k++) choice.add(d.para("wps Choice item of list A").numPr(80, 0).build());
			choice.add(d.para("wps Choice item of list B").numPr(81, 0).build());
			List<P> fallback = new ArrayList<>();
			for (int k = 1; k <= 3; k++) fallback.add(d.para("VML Fallback item of list A").numPr(80, 0).build());
			for (int k = 1; k <= 2; k++) fallback.add(d.para("VML Fallback item of list B").numPr(81, 0).build());
			d.para("A text box whose branches differ: ")
					.run(d.textBox(5000, 2400, Doc.paragraphsXml(choice), Doc.paragraphsXml(fallback)))
					.before(120).after(120).add();
			for (int k = 1; k <= 3; k++) d.para("body item of list A after the box").numPr(80, 0).add();
			d.para("body item of list B after the box").numPr(81, 0).add();
			d.para("after.").before(240).add();
			return d.pkg();
		}));

		PROBES.add(new Probe("mc-textbox-branches-bound-sdt",
				"a custom XML part (root/name = FRESH NAME, root/box = FRESH BOX) and three "
				+ "plain-text content controls bound to it whose document text is STALE: one in "
				+ "the body, and one in each branch of a text box written as mc:AlternateContent "
				+ "(the wps Choice says STALE CHOICE, the VML Fallback STALE FALLBACK); then a "
				+ "control box with no binding whose branches say CHOICE TEXT and FALLBACK TEXT - "
				+ "which branch Word draws, whether it refreshes the bound text from the part, "
				+ "and (in Word's re-save) what it writes into the branch it did not draw", () -> {
			Doc d = Doc.create(15);
			String storeItemId = addCustomXml(d,
					"<root><name>FRESH NAME</name><box>FRESH BOX</box></root>");
			d.para("The custom XML part says FRESH; every bound control below says STALE in "
					+ "the document. Read which text Word shows, and in each text box which "
					+ "branch.").after(120).add();
			d.add(withInlineSdt(d.para("Body control, bound to root/name: ").build(),
					boundSdtXml("STALE NAME", "/root[1]/name[1]", storeItemId, 21001)));
			List<P> choice = new ArrayList<>();
			choice.add(withInlineSdt(d.para("wps Choice control, bound to root/box: ").build(),
					boundSdtXml("STALE CHOICE", "/root[1]/box[1]", storeItemId, 21002)));
			List<P> fallback = new ArrayList<>();
			fallback.add(withInlineSdt(d.para("VML Fallback control, bound to root/box: ").build(),
					boundSdtXml("STALE FALLBACK", "/root[1]/box[1]", storeItemId, 21003)));
			d.para("A text box whose branches each hold a bound control: ")
					.run(d.textBox(5000, 1200, Doc.paragraphsXml(choice), Doc.paragraphsXml(fallback)))
					.before(120).after(120).add();
			List<P> choice2 = new ArrayList<>();
			choice2.add(d.para("CHOICE TEXT, the wps branch, no binding").build());
			List<P> fallback2 = new ArrayList<>();
			fallback2.add(d.para("FALLBACK TEXT, the VML branch, no binding").build());
			d.para("The control box, no binding: ")
					.run(d.textBox(5000, 1200, Doc.paragraphsXml(choice2), Doc.paragraphsXml(fallback2)))
					.after(120).add();
			d.para("after.").before(240).add();
			return d.pkg();
		}));

		// ---------------------------------------------------------- astral characters (CR-020 P2-1)
		PROBES.add(new Probe("surrogate-pairs",
				"characters outside the BMP - an emoji (U+1F600) and a CJK Extension B ideograph"
				+ " (U+20000), each a surrogate pair in Java - at the end of a run, at the end of a"
				+ " paragraph, inside a right-to-left run beside Arabic, and where the pair falls on a"
				+ " font change: FOP's word scanner split a pair across word fragments when a bidi"
				+ " level or a per-character font change ended the word, and its surrogate test"
				+ " threw on a high surrogate in the last position (fork P2-1; Metanorma #39)", () -> {
			Doc d = Doc.create(15);
			String emoji = new String(Character.toChars(0x1F600));
			String extB = new String(Character.toChars(0x20000));
			// the pair in the last position of a run and of a paragraph
			d.para("An emoji ends this run " + emoji).after(120).add();
			d.para("An Extension B ideograph ends this paragraph " + extB).after(120).add();
			// a pair on each side of a font change, so per-character font selection ends a word there
			d.para("Font change on the pair: ").run(emoji + " and " + extB, SANS, 24, null)
					.text(" then serif " + emoji + " again").after(120).add();
			// inside a right-to-left run: the bidi level changes at the pair
			d.para("Right to left: ")
					.run("\u0645\u0631\u062D\u0628\u0627 " + emoji + " \u0628\u0643", SANS, 24, r -> {
						r.setRtl(new BooleanDefaultTrue());
					}).text(" and back to left to right " + emoji).after(120).add();
			// a run of pairs, so consecutive words are all astral
			d.para("Only pairs: ").run(emoji + emoji + " " + extB + extB + " " + emoji, SANS, 24, null)
					.after(120).add();
			d.para("after.").add();
			return d.pkg();
		}));

		// ------------------------------------- astral characters in bidi text (fop/CR-008, FOP-2918)
		PROBES.add(new Probe("surrogate-pairs-bidi",
				"characters outside the BMP where FOP resolves bidi levels: a right-to-left letter"
				+ " outside the BMP (Cypriot U+10826, class R) between Latin and inside Hebrew, whose"
				+ " low surrogate's level was never resolved (an InlineRun.split assertion under -ea,"
				+ " a reversed word without); an emoji FOP classes ON (U+1F44D) between two Hebrew"
				+ " words, where the unresolved placeholder cut the run of neutrals; U+263A, a BMP"
				+ " neutral, as the reference order; U+1F600, which FOP's table classes L (Enterprise"
				+ " CR-001 item 35), as the control; and the emoji case again in a right-to-left"
				+ " paragraph (fork fop/CR-008)", () -> {
			Doc d = Doc.create(15);
			String cypriot = new String(Character.toChars(0x10826));
			String thumbs = new String(Character.toChars(0x1F44D));
			String grin = new String(Character.toChars(0x1F600));
			String shalom = "\u05E9\u05DC\u05D5\u05DD", olam = "\u05E2\u05D5\u05DC\u05DD";
			// 1: an R letter outside the BMP, between Latin letters in one run, then inside Hebrew
			d.para("ab" + cypriot + "cd").after(120).add();
			d.para(shalom + " " + cypriot + " " + olam).after(120).add();
			// 2: an ON emoji outside the BMP between two Hebrew words (the placeholder's class)
			d.para(shalom + thumbs + " " + olam).after(120).add();
			// 3: the reference, a BMP neutral in the same place
			d.para(shalom + "\u263A " + olam).after(120).add();
			// 4: the control, an emoji FOP's table reads as L (unchanged by fop/CR-008)
			d.para(shalom + grin + " " + olam).after(120).add();
			// 5: case 2 again, in a right-to-left paragraph
			P rtl = d.para(shalom + thumbs + " " + olam).after(120).add();
			if (rtl.getPPr() == null) rtl.setPPr(Doc.F.createPPr());
			rtl.getPPr().setBidi(new BooleanDefaultTrue());
			d.para("after.").add();
			return d.pkg();
		}));

	}

	static {
		// The 2026-10-14 report of table alignment broken in 17.x, and widths right only in percent
		PROBES.addAll(TableAlignmentProbes.probes());
	}

	public static List<Probe> all() {
		return Collections.unmodifiableList(PROBES);
	}

	public static Probe byId(String id) {
		for (Probe p : PROBES) {
			if (p.id.equals(id)) return p;
		}
		return null;
	}

	/** Gives the paragraph mark (w:pPr/w:rPr) the given size in half-points; an empty
	 *  paragraph's line is sized by it.  @since 17.2.0 */
	private static P markSize(P p, int halfPts) {
		if (p.getPPr() == null) p.setPPr(F.createPPr());
		org.docx4j.wml.ParaRPr rpr = p.getPPr().getRPr() == null ? F.createParaRPr() : p.getPPr().getRPr();
		org.docx4j.wml.HpsMeasure sz = F.createHpsMeasure();
		sz.setVal(BigInteger.valueOf(halfPts));
		rpr.setSz(sz);
		rpr.setSzCs(sz);
		p.getPPr().setRPr(rpr);
		return p;
	}

	/** {@code w:cantSplit} on every row of a table: a row may not be divided across a page
	 *  boundary.  Written first in each w:trPr, which is where Word writes it.
	 *  @since 17.2.0 (CR-001 batch 47, the table-rowsplit probe) */
	private static Tbl cantSplitEveryRow(Tbl tbl) {
		for (Object o : tbl.getContent()) {
			if (!(o instanceof org.docx4j.wml.Tr)) continue;
			org.docx4j.wml.Tr tr = (org.docx4j.wml.Tr) o;
			if (tr.getTrPr() == null) tr.setTrPr(F.createTrPr());
			tr.getTrPr().getCnfStyleOrDivIdOrGridBefore().add(0,
					F.createCTTrPrBaseCantSplit(new org.docx4j.wml.BooleanDefaultTrue()));
		}
		return tbl;
	}

	/** The four grid-against-w:tcW configurations of ledger6's item 9, under one
	 *  compatibility mode: the mode is a document property, so each mode is its own
	 *  probe document (as table-indent-compat* and table-grid-edge-compat* already are).
	 *  @since 17.2.0 (CR-001 batch 47) */
	private static Probe tableGridVsTcwProbe(int compatMode) {
		return new Probe("table-grid-vs-tcw-compat" + compatMode,
				"a three-column table whose w:tblGrid and row-1 w:tcW agree, disagree "
				+ "(4000/3000/2000 against 2000/3000/4000), have one cell auto and the rest "
				+ "dxa, and a w:tblW auto table over a grid 29 per cent wider than the text "
				+ "column; row 2 of each is auto, compatibilityMode " + compatMode, () -> {
			Doc d = Doc.create(compatMode);
			int[] grid = { 2000, 3000, 4000 };
			int[] disagree = { 4000, 3000, 2000 };
			int[] wide = { 2800, 4400, 4444 };   // 11644 twips = 29% over the 9026 column

			d.para("Four tables, one to a page, at compatibilityMode " + compatMode + ". The "
					+ "text column is 9026 twips. Each cell's text opens with its table's "
					+ "letter and its column's number, so each column's left edge is the x "
					+ "of a first glyph.").after(240).add();

			for (int t = 0; t < 4; t++) {
				String name = String.valueOf((char) ('A' + t));
				d.pageBreak();
				d.para("Table " + name + ": " + gridCaseCaption(t) + ". " + prose(1, t))
						.after(240).add();
				Doc.Table tbl = new Doc.Table(t == 3 ? wide : grid);
				if (t == 3) tbl.autoWidth();
				switch (t) {
					case 0:
						tbl.rowDxa(SERIF, 24, grid, gridCell(name, 1), gridCell(name, 2), gridCell(name, 3));
						break;
					case 1:
						tbl.rowDxa(SERIF, 24, disagree, gridCell(name, 1), gridCell(name, 2), gridCell(name, 3));
						break;
					case 2:
						tbl.rowOf(null, null,
								tbl.cell(gridCell(name, 1), SERIF, 24, 1, null),   // w:tcW auto
								tbl.cell(gridCell(name, 2), SERIF, 24, 1, 3000),
								tbl.cell(gridCell(name, 3), SERIF, 24, 1, 4000));
						break;
					default:
						tbl.rowDxa(SERIF, 24, wide, gridCell(name, 1), gridCell(name, 2), gridCell(name, 3));
						break;
				}
				tbl.row(SERIF, 24, true, name + " r2 c1 auto", name + " r2 c2 auto", name + " r2 c3 auto");
				d.add(tbl.build());
				d.para("after table " + name + ". " + prose(1, t + 1)).before(240).add();
			}
			return d.pkg();
		});
	}

	/** What each table-grid-vs-tcw table declares, for its introducing paragraph. */
	private static String gridCaseCaption(int t) {
		switch (t) {
			case 0: return "w:tblGrid 2000/3000/4000 and every row-1 w:tcW the same";
			case 1: return "w:tblGrid 2000/3000/4000 with row 1's w:tcW 4000/3000/2000 - the "
					+ "same sum, the opposite proportions";
			case 2: return "w:tblGrid 2000/3000/4000 with row 1's first cell w:tcW auto and "
					+ "the other two 3000 and 4000 dxa";
			default: return "w:tblW auto over a grid of 2800/4400/4444 = 11644 twips, 29 per "
					+ "cent wider than the text column, every row-1 w:tcW the grid's own";
		}
	}

	/** A table-grid-vs-tcw cell's text: the label first, so the column's left edge is the
	 *  x of its first glyph, and enough after it to show where the column ends. */
	private static String gridCell(String table, int col) {
		return table + " c" + col + " left edge here; this text wraps.";
	}

	/** A token of {@code n} characters cycling through the ten digits: every digit of
	 *  Liberation Serif is 120 twips wide at 12pt and they are tabular, so the token's
	 *  advance is exactly 120n twips and its characters can still be counted in an
	 *  extracted line.  @since 17.2.0 (CR-001 batch 47, the break-longword probe) */
	private static String digitToken(int n) {
		StringBuilder sb = new StringBuilder(n);
		for (int i = 0; i < n; i++) sb.append((char) ('0' + i % 10));
		return sb.toString();
	}

	/** A one-column table holding one prepared paragraph, w:tblLayout fixed and
	 *  w:tblBorders none: with {@code zeroMargins} its cell's text measure is exactly
	 *  {@code twips}, and without it Word's default 108-twip cell margins are the only
	 *  thing charged against the measure.
	 *  @since 17.2.0 (CR-001 batch 47, the break-longword probe) */
	private static Tbl tokenCell(int twips, boolean zeroMargins, P content) {
		Doc.Table t = new Doc.Table(twips).fixedLayout().noBorders();
		if (zeroMargins) t.cellMargins(0, 0);
		t.rowOf(null, null, t.cellOf(twips, null, content));
		return t.build();
	}

	/** Level 0 of a decimal list whose w:suff is a tab and whose own w:pPr carries one
	 *  left tab stop at {@code stopTwips} with {@code leader} (or no w:tabs at all when
	 *  stopTwips is 0), over Word's own w:ind left 720 hanging 360 - so the label "1."
	 *  runs from 360 to 540 and the stop's advance past it is stopTwips - 540.
	 *  @since 17.2.0 (CR-001 batch 47, the tab-leader-in-cell probe) */
	private static String leaderLevel(int ilvl, int stopTwips, String leader) {
		return leaderLevel(ilvl, stopTwips, leader, 720, 360);
	}

	/** {@link #leaderLevel(int, int, String)} over an explicit w:ind: the label runs from
	 *  {@code leftTwips - hangingTwips} for its own width and the paragraph's indent is at
	 *  {@code leftTwips}, so a stop between the two is the one the numbering tab uses and
	 *  the advance it opens is measurable.  Element order follows CT_Lvl and
	 *  CT_PPrGeneral, which JAXB needs.
	 *  @since 17.2.0 (CR-001 batch 47, the tab-leader-in-cell-2 probe) */
	private static String leaderLevel(int ilvl, int stopTwips, String leader, int leftTwips,
			int hangingTwips) {
		return "<w:lvl w:ilvl=\"" + ilvl + "\">"
				+ "<w:start w:val=\"1\"/>"
				+ "<w:numFmt w:val=\"decimal\"/>"
				+ "<w:suff w:val=\"tab\"/>"
				+ "<w:lvlText w:val=\"%" + (ilvl + 1) + ".\"/>"
				+ "<w:lvlJc w:val=\"left\"/>"
				+ "<w:pPr>"
				+ (stopTwips <= 0 ? "" : "<w:tabs><w:tab w:val=\"left\" w:pos=\"" + stopTwips + "\""
						+ (leader == null ? "" : " w:leader=\"" + leader + "\"") + "/></w:tabs>")
				+ "<w:ind w:left=\"" + leftTwips + "\" w:hanging=\"" + hangingTwips + "\"/>"
				+ "</w:pPr></w:lvl>";
	}

	/** {@link #leaderLevel(int, int, String, int, int)} with the level's own {@code w:rPr}:
	 *  a size in half-points and, where {@code font} is not null, a {@code w:rFonts} - the
	 *  label's own face and size, against the paragraph's.
	 *  @since 17.2.0 (CR-001 batch 47 close-out, the tab-leader-sizes probe) */
	private static String sizedLeaderLevel(int ilvl, int stopTwips, String leader, int leftTwips,
			int hangingTwips, int halfPts, String font) {
		String lvl = leaderLevel(ilvl, stopTwips, leader, leftTwips, hangingTwips);
		String rpr = "<w:rPr>"
				+ (font == null ? "" : "<w:rFonts w:ascii=\"" + font + "\" w:hAnsi=\"" + font + "\" w:cs=\"" + font + "\"/>")
				+ "<w:sz w:val=\"" + halfPts + "\"/><w:szCs w:val=\"" + halfPts + "\"/></w:rPr>";
		return lvl.replace("</w:pPr></w:lvl>", "</w:pPr>" + rpr + "</w:lvl>");
	}


	// ------------------------------------------ CR-001 batch 48 probe helpers

	/** The paragraph mark's own w:rFonts and w:sz, and its weight when {@code bold} is not
	 *  null: a mark which does not carry the paragraph's font and size would size the line
	 *  box from the document defaults, which is not the thing being measured.
	 *  @since 17.2.0 (CR-001 batch 48, the line-box-bold probe) */
	private static java.util.function.Consumer<org.docx4j.wml.ParaRPr> markFont(String font,
			int halfPts, Boolean bold) {
		return rpr -> {
			org.docx4j.wml.RFonts rf = Doc.F.createRFonts();
			rf.setAscii(font);
			rf.setHAnsi(font);
			rf.setCs(font);
			rf.setEastAsia(font);
			rpr.setRFonts(rf);
			org.docx4j.wml.HpsMeasure sz = Doc.F.createHpsMeasure();
			sz.setVal(BigInteger.valueOf(halfPts));
			rpr.setSz(sz);
			rpr.setSzCs(sz);
			if (bold != null) rpr.setB(flag(bold.booleanValue()));
		};
	}

	/** The text split into runs of three words which alternate bold and regular, so that
	 *  every line of the paragraph holds both weights.
	 *  @since 17.2.0 (CR-001 batch 48, the line-box-bold probe) */
	private static Doc.Para alternatingWeights(Doc.Para p, String text, String font, int halfPts) {
		java.util.function.Consumer<org.docx4j.wml.RPr> b = Doc::bold;
		String[] words = text.split(" ");
		StringBuilder chunk = new StringBuilder();
		boolean boldChunk = true;
		for (int i = 0; i < words.length; i++) {
			chunk.append(words[i]).append(' ');
			if ((i + 1) % 3 == 0 || i == words.length - 1) {
				p.run(chunk.toString(), font, halfPts, boldChunk ? b : null);
				chunk.setLength(0);
				boldChunk = !boldChunk;
			}
		}
		return p;
	}

	/** The five line-box cases at one font and size, consecutive and unspaced.
	 *  @since 17.2.0 (CR-001 batch 48, the line-box-bold probe) */
	private static void lineBoxCases(Doc d, String tag, String font, int halfPts) {
		java.util.function.Consumer<org.docx4j.wml.RPr> b = Doc::bold;
		d.para().noLabel().font(font, halfPts).markRPr(markFont(font, halfPts, null))
				.text(tag + " (a) every run regular, mark silent on the weight: " + prose(6, 0)).add();
		d.para().noLabel().font(font, halfPts).markRPr(markFont(font, halfPts, Boolean.TRUE))
				.run(tag + " (b) every run bold, mark bold: " + prose(6, 1), font, halfPts, b).add();
		alternatingWeights(d.para().noLabel().font(font, halfPts)
				.markRPr(markFont(font, halfPts, null))
				.text(tag + " (c) three-word runs alternating bold and regular: "),
				prose(6, 2), font, halfPts).add();
		d.para().noLabel().font(font, halfPts).markRPr(markFont(font, halfPts, Boolean.TRUE))
				.text(tag + " (d) every run regular, mark w:b: " + prose(6, 3)).add();
		d.para().noLabel().font(font, halfPts).markRPr(markFont(font, halfPts, Boolean.FALSE))
				.run(tag + " (e) every run bold, mark w:b w:val=0: " + prose(6, 4), font, halfPts, b).add();
	}

	/** One case of missing-family-weight: a regular line and a bold line in the family the
	 *  customiser names, then a Calibri control line holding a regular and a bold run.
	 *  @since 17.2.0 (CR-001 batch 48) */
	private static void missingFamilyCase(Doc d, String label, String what,
			java.util.function.Consumer<org.docx4j.wml.RPr> fontRef) {
		d.para().noLabel().inheritSpacing()
				.run(bareRun(label + " regular, " + what + ": " + FONTS_SENTENCE, fontRef)).add();
		d.para().noLabel().inheritSpacing()
				.run(bareRun(label + " bold, " + what + ": " + FONTS_SENTENCE,
						fontRef.andThen(Doc::bold))).add();
		d.para().noLabel().inheritSpacing()
				.run(bareRun(label + " control, Calibri regular: " + FONTS_SENTENCE, allFour("Calibri")))
				.run(bareRun(" And " + label + " control, Calibri bold.",
						allFour("Calibri").andThen(Doc::bold))).add();
	}

	/** A numbering level with an explicit {@code w:lvlText}, {@code w:suff} and indent, and a
	 *  size (half-points) on the level's own {@code w:rPr} - the label's own face, which is
	 *  what its width is measured in.  Element order follows CT_Lvl and CT_PPrGeneral.
	 *  @since 17.2.0 (CR-001 batch 47, the list-label-width probe) */
	private static String labelLevel(int ilvl, String lvlText, String suff, int leftTwips,
			int hangingTwips, int halfPts) {
		return "<w:lvl w:ilvl=\"" + ilvl + "\">"
				+ "<w:start w:val=\"1\"/>"
				+ "<w:numFmt w:val=\"decimal\"/>"
				+ "<w:suff w:val=\"" + suff + "\"/>"
				+ "<w:lvlText w:val=\"" + lvlText + "\"/>"
				+ "<w:lvlJc w:val=\"left\"/>"
				+ "<w:pPr><w:ind w:left=\"" + leftTwips + "\""
				+ (hangingTwips > 0 ? " w:hanging=\"" + hangingTwips + "\"" : "") + "/></w:pPr>"
				+ "<w:rPr><w:sz w:val=\"" + halfPts + "\"/>"
				+ (halfPts >= 40 ? "<w:b/>" : "") + "</w:rPr>"
				+ "</w:lvl>";
	}

	// ---------------------------------------------------------------- CR-021 phase 0 helpers

	/** A custom XML data storage part holding this XML, with its itemProps part; returns the
	 *  store item id (fixed, so the probe's docx is reproducible).  @since 17.2.0 (CR-021 phase 0) */
	private static String addCustomXml(Doc d, String xml) throws Exception {
		org.docx4j.openpackaging.parts.CustomXmlDataStoragePart part =
				new org.docx4j.openpackaging.parts.CustomXmlDataStoragePart();
		org.docx4j.model.datastorage.CustomXmlDataStorage data =
				new org.docx4j.model.datastorage.CustomXmlDataStorageImpl();
		data.setDocument(org.docx4j.XmlUtils.getNewDocumentBuilder().parse(
				new org.xml.sax.InputSource(new java.io.StringReader(xml))));
		part.setData(data);
		d.mdp().addTargetPart(part,
				org.docx4j.openpackaging.parts.relationships.RelationshipsPart.AddPartBehaviour.RENAME_IF_NAME_EXISTS);
		org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart props =
				new org.docx4j.openpackaging.parts.CustomXmlDataStoragePropertiesPart();
		org.docx4j.customXmlProperties.DatastoreItem dsi =
				new org.docx4j.customXmlProperties.ObjectFactory().createDatastoreItem();
		String storeItemId = "{7C021000-0000-4000-8000-0000000C0021}";
		dsi.setItemID(storeItemId);
		props.setJaxbElement(dsi);
		part.addTargetPart(props);
		return storeItemId;
	}

	/** An inline plain-text content control (w:sdt with w:text) bound by w:dataBinding to
	 *  xpath in the custom XML part storeItemId, showing text.  @since 17.2.0 (CR-021 phase 0) */
	private static String boundSdtXml(String text, String xpath, String storeItemId, int id) {
		return "<w:sdt><w:sdtPr><w:id w:val=\"" + id + "\"/>"
				+ "<w:dataBinding w:xpath=\"" + xpath + "\" w:storeItemID=\"" + storeItemId + "\"/>"
				+ "<w:text/></w:sdtPr>"
				+ "<w:sdtContent><w:r><w:t xml:space=\"preserve\">" + text + "</w:t></w:r></w:sdtContent></w:sdt>";
	}

	/** The paragraph with this inline w:sdt appended to its content.  @since 17.2.0 (CR-021 phase 0) */
	private static P withInlineSdt(P p, String sdtXml) throws Exception {
		String xml = org.docx4j.XmlUtils.marshaltoString(p, true, false, org.docx4j.jaxb.Context.jc);
		if (!xml.contains("xmlns:w=")) {
			xml = xml.replaceFirst("<w:p(?=[ >])",
					"<w:p xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"");
		}
		int at = xml.lastIndexOf("</w:p>");
		xml = xml.substring(0, at) + sdtXml + xml.substring(at);
		Object o = org.docx4j.XmlUtils.unmarshalString(xml, org.docx4j.jaxb.Context.jc, P.class);
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		return (P) o;
	}

	// ---------------------------------------------------------------- CR-001 batch 50 helpers

	/** A4 with 1 inch margins: the body's height in twips (16838 - 2 x 1440).
	 *  @since 17.3.1 (CR-001 batch 50) */
	private static final int A4_BODY_TW = 13958;

	/** Every line of table-rowsplit-3 is exactly this tall: 14pt.  @since 17.3.1 */
	private static final int SPLIT_LINE_TW = 280;

	/** Corpus document 11657's w:compat flags besides its compatibility mode 11 (the Word
	 *  2003 set), by their {@link Doc#compat} names.  @since 17.3.1 (CR-001 batch 50) */
	private static final String[] FLAGS_11657 = { "useNormalStyleForList",
		"doNotUseIndentAsNumberingTabStop", "useAltKinsokuLineBreakRules",
		"allowSpaceOfSameStyleInTable", "doNotSuppressIndentation",
		"doNotAutofitConstrainedTables", "autofitToFirstFixedWidthCell", "underlineTabInNumList",
		"displayHangulFixedWidth", "splitPgBreakAndParaMark", "doNotVertAlignCellWithSp",
		"doNotBreakConstrainedForcedTable", "doNotVertAlignInTxbx", "useAnsiKerningPairs",
		"cachedColBalance" };

	/** One table-rowsplit-3 document, at one compatibility mode (and, for mode 11, with or
	 *  without 11657's w:compat flags).  @since 17.3.1 (CR-001 batch 50) */
	private static Probe rowSplit3Probe(int mode, boolean flags11657) {
		String what = "mode " + mode + (flags11657 ? " with corpus document 11657's fifteen w:compat flags" : "");
		return new Probe("table-rowsplit-3-compat" + mode + (flags11657 ? "-11657" : ""),
				"does Word divide a table row inside a two- or three-line cell paragraph (1+1, 1+2) "
				+ "where widow control forbids it, as it does on 11657 at mode 11?  At " + what
				+ ": rows of a tag cell, a two-line and a three-line cell paragraph, every line an "
				+ "exact 14pt, the page bottom half way through line 2 (one line fits) or line 3 "
				+ "(two fit) of the third row.  A w:widowControl absent, B w:val=\"false\", C on, "
				+ "D A + w:cantSplit, E A + w:keepLines, F A in 11657's row shape (w:tblHeader, "
				+ "w:vAlign bottom, a two-paragraph tag cell); G body paragraphs of two and three "
				+ "lines, widow control absent, H on.  A page each.  Read which page each line "
				+ "of the straddling row or paragraph lands on", () -> {
			Doc d = Doc.create(mode);
			if (flags11657) {
				for (String flag : FLAGS_11657) d.compat(flag, true);
			}
			d.para("table-rowsplit-3 at " + what + ". Sixteen variants follow, a page each; the "
					+ "page bottom falls inside the third three-line row of each table, or inside "
					+ "the body paragraph.").add();
			for (String v : new String[] { "A", "B", "C", "D", "E", "F" }) {
				for (int fit = 1; fit <= 2; fit++) {
					String tag = v + fit;
					// above the straddling row: F's one-line header row, then two rows of three lines
					int above = ("F".equals(v) ? SPLIT_LINE_TW : 0) + 2 * 3 * SPLIT_LINE_TW;
					fillTo(d, tag, A4_BODY_TW - above - (2 * fit + 1) * SPLIT_LINE_TW / 2);
					d.add(splitTable(tag, v));
					d.para(tag + " after the table").noLabel().line(SPLIT_LINE_TW, STLineSpacingRule.EXACT).add();
				}
			}
			// tag, lines, how many of them fit, widow control (null = absent)
			Object[][] body = { { "G1", 2, 1, null }, { "G2", 3, 1, null }, { "G3", 3, 2, null },
					{ "H1", 2, 1, Boolean.TRUE } };
			for (Object[] b : body) {
				String tag = (String) b[0];
				int fit = (Integer) b[2];
				fillTo(d, tag, A4_BODY_TW - (2 * fit + 1) * SPLIT_LINE_TW / 2);
				// A4 with 1in margins: a 451.3pt measure
				Doc.Para p = d.para(linesOf(tag + " body:", (Integer) b[1], fit + 5, SERIF, 24, 451.3))
						.noLabel().line(SPLIT_LINE_TW, STLineSpacingRule.EXACT);
				if (b[3] != null) p.widowControl((Boolean) b[3]);
				p.add();
				d.para(tag + " after the paragraph").noLabel().line(SPLIT_LINE_TW, STLineSpacingRule.EXACT).add();
			}
			return d.pkg();
		});
	}

	/*
	 * spacing-autospacing-after-table (corpus document 6293, 5 November 2026): Word applies none of the 14pt
	 * w:beforeAutospacing of the paragraph after a floating table where docx4j does, so 6293's page 1 runs 13.9pt low
	 * from there on (its first line after the table 169.7, Word's 155.8), and its flow past the body's foot.  With the
	 * 14pt taken out of the FO the page fits on r62, r64 and r65 alike.  What drops the space is the question: the table
	 * or only a floating one, the auto spacing or any space, the w:br that paragraph opens with, or the paragraph above
	 * it.  Each case a page: a label, the line above (A), what lies between, the paragraph under test (P), a plain line
	 * (Q).  A floating table lies 300pt below its anchor, clear of the lines read.  Read the gap from A to P against
	 * case 1's.
	 */
	private static Probe autospacingAfterTableProbe(int mode) {
		return new Probe("spacing-autospacing-after-table-compat" + mode,
				"at mode " + mode + ", does the paragraph after a table keep its HTML auto spacing, a case a page, A the line "
				+ "above, P the paragraph under test: (1) control, no table; (2) a floating table between, P auto before and "
				+ "after; (3) 2 with P opening with a w:br; (4) 6293's shape: A auto before, P w:before and w:after 100 beside "
				+ "the auto flags, opening with a w:br; (5) 2 with P auto before only; (6) 2 with P an explicit 14pt; (7) 2 "
				+ "with A auto after; (8) 7 with P plain; (9) an inline table between, P auto; (10) 9 with P an explicit 14pt; "
				+ "(11) 9 with A auto after, P plain; (12) 9 with A auto after, P auto; (13) no table, P anchoring a square "
				+ "picture; (14) a framed paragraph between; (15) 2 with the float at tblpY 0; (16) two floating tables between; "
				+ "(17) 2 with a plain paragraph between the table and P.  Read the gap from A to P", () -> {
			Doc d = Doc.create(mode);
			String[] what = { null, "control, no table", "a floating table, P auto", "as 2, P opens with a break",
					"6293's shape", "as 2, P auto before only", "as 2, P an explicit 14pt", "as 2, A auto after",
					"as 7, P plain", "an inline table, P auto", "as 9, P an explicit 14pt", "as 9, A auto after, P plain",
					"as 9, A auto after, P auto", "P anchors a square picture", "a framed paragraph, P auto",
					"as 2, the table at tblpY 0", "two floating tables", "as 2, a plain paragraph after the table" };
			for (int c = 1; c < what.length; c++) {
				d.para("case " + c + ": " + what[c]).noLabel().font(SERIF, 20).after(240).add();
				Doc.Para a = d.para("A line above, case " + c).noLabel().font(SERIF, 20);
				if (c == 4) a.before(100).autospacing(true, false);
				if (c == 7 || c == 8 || c == 11 || c == 12) a.autospacing(false, true);
				a.add();
				if (c == 2 || c == 3 || c == 4 || (c >= 5 && c <= 8) || c == 16 || c == 17) autospacingTable(d, c, 6000);
				if (c == 15) autospacingTable(d, c, 0);
				if (c == 16) autospacingTable(d, c, 8000);
				if (c >= 9 && c <= 12) autospacingTable(d, c, null);
				if (c == 14) d.para("framed " + c).noLabel().font(SERIF, 20).frame("around", "margin", "text", 6000, 0, 2000, null, null).add();
				if (c == 17) d.para("Z plain line, case " + c).noLabel().font(SERIF, 20).add();
				Doc.Para q = d.para().noLabel().font(SERIF, 20);
				if (c == 3 || c == 4) q.softReturn();
				if (c == 13) {
					q.run(d.positionedImage(40, 40, 508000L, 508000L, "square", "bothSides", 0L, 0L, 0L, 114300L, "margin", "left",
							0L, "paragraph", null, 3810000L, 40 + c));
				}
				q.text("P under test, case " + c);
				if (c == 4) q.before(100).after(100);
				if (c == 5) q.autospacing(true, false);
				else if (c == 6 || c == 10) q.before(280);
				else if (c == 8 || c == 11) { /* plain */ }
				else q.autospacing(true, true);
				q.add();
				d.para("Q plain line, case " + c).noLabel().font(SERIF, 20).add();
				if (c < what.length - 1) d.pageBreak();
			}
			return d.pkg();
		});
	}

	/** A two-column table for autospacingAfterTableProbe: floating at this tblpY, or inline where it is null. */
	private static void autospacingTable(Doc d, int c, Integer tblpY) {
		Doc.Table t = new Doc.Table(2000, 2000).fixedLayout();
		if (tblpY != null) t.floating("text", "margin", 0, null, tblpY, null);
		t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell("table " + c, SERIF, 20, 1, 2000), t.cell("cell", SERIF, 20, 1, 2000));
		d.add(t.build());
	}

	/*
	 * float-foot-empties (fop/CR-023 section 11's open item): do empty paragraphs beside a float fit a page's foot by the
	 * ordinary rule?  6293 keeps twelve there, in the strip beside a 56% wide floating table, and its fit looked like a
	 * rule of Word's own until its 13.9pt was found (spacing-autospacing-after-table); this checks that nothing else is
	 * left.  An empty paragraph draws no glyph, so each case ends with a visible line (AFTER): on the next page it opens
	 * the page if every empty fitted and stands 15.2pt lower for each that did not.  6293's page: A4 landscape, margins
	 * 56.7pt, a body of 481.9pt.  Ten paragraphs of Arial 8pt (a 9.2pt line, 6pt after), so the last line's foot is
	 * d points from the body's foot, d from -4 to +10.  Series: S empties beside the float, whose top is the first
	 * paragraph's and whose foot is 2pt above the body's, as 6293's table's is; N the same with no float, the control; V
	 * S with each paragraph holding a tag, which shows every y and whether an empty differs from a line of text; K S
	 * with 14pt of space before the first, the space a block keeps at a float's start edge, which r62 leaves out of the
	 * list beside the float and r64 counts: the case that decides between them.
	 */
	private static Probe floatFootEmptiesProbe() {
		return new Probe("float-foot-empties",
				"ten paragraphs of Arial 8pt, 6pt after, ending d points past the body's foot, d -4, -1, 1, 4, 10, a case a "
				+ "page, A4 landscape, mode 15: S empty, beside a floating table 56% wide; N empty, no table; V tagged E1 to "
				+ "E10, beside the table; K as S with 14pt before the first (d -4 to 4).  Read AFTER's page and y in each case",
				() -> {
			Doc d = Doc.create(15);
			d.pageGeometry(16838, 11906, true, 1134, 1134, 1134, 1134);
			int[] all = { -80, -20, 20, 80, 200 }, near = { -80, -20, 20, 80 };
			Object[][] series = { { "S", true, false, false, all }, { "N", false, false, false, all },
					{ "V", true, true, false, all }, { "K", true, false, true, near } };
			for (int s = 0; s < series.length; s++) {
				int[] ds = (int[]) series[s][4];
				for (int i = 0; i < ds.length; i++) {
					boolean last = s == series.length - 1 && i == ds.length - 1;
					footEmptiesCase(d, series[s][0] + (ds[i] < 0 ? "" : "+") + ds[i] / 20, (Boolean) series[s][1],
							(Boolean) series[s][2], (Boolean) series[s][3], ds[i], last);
				}
			}
			return d.pkg();
		});
	}

	/** One case of floatFootEmptiesProbe: dTwips the last paragraph's line past the body's foot (body 9638, its ten
	 *  paragraphs 2920 to that line's foot, the anchor's line 280). */
	private static void footEmptiesCase(Doc d, String tag, boolean beside, boolean visible, boolean keptSpace, int dTwips,
			boolean last) throws Exception {
		int spacer = 6438 + dTwips - (keptSpace ? 280 : 0);
		int top = 280 + spacer;
		if (beside) {
			Doc.Table t = new Doc.Table(7197, 986).fixedLayout().floating("text", "margin", 0, null, top, null);
			t.rowOf(9638 - 40 - top, org.docx4j.wml.STHeightRule.EXACT, t.cell("table " + tag, SERIF, 20, 1, 7197),
					t.cell("cell", SERIF, 20, 1, 986));
			d.add(t.build());
		}
		d.para("case " + tag).noLabel().font(SERIF, 20).line(280, STLineSpacingRule.EXACT).add();
		d.para("spacer " + tag).noLabel().font(SERIF, 20).line(spacer, STLineSpacingRule.EXACT).add();
		for (int i = 1; i <= 10; i++) {
			Doc.Para p = d.para().noLabel().font("Arial", 16).after(120).markRPr(markFont("Arial", 16, null));
			if (i == 1 && keptSpace) p.before(280);
			if (visible) p.text("E" + i);
			p.add();
		}
		d.para("AFTER " + tag).noLabel().font("Arial", 16).after(120).markRPr(markFont("Arial", 16, null)).add();
		if (!last) d.pageBreak();
	}

	/*
	 * formcheckbox-metrics (corpus document 4083, 5 November 2026): Word draws a legacy FORMCHECKBOX as a stroked square
	 * with nothing in the text layer, and sets the text after it past the box; docx4j draws nothing and gives it no
	 * advance (FieldsCombiner: "deliberately left alone", since "its advance needs an inline box FOP lacks", which
	 * fo:leader now gives).  4083's labels sit 11pt left of Word's, under the X marks drawn over the boxes.  863 fields in
	 * 16 corpus documents.  What is known is a range, side 7.44 to 11.28pt with the field's font size; the rule is the
	 * question, and it has to give the side, the advance, where the box sits on the line, what a checked box paints, and
	 * whether the box lifts the line.  Each line opens with the box, then its tag, so the tag's x less the margin is the
	 * advance; ab..cd lines have text on both sides.  A: w:sizeAuto, Arial at 7 to 36pt; B: the same in Times New Roman at
	 * four sizes; C: w:size exact, the run 10pt; D: checked (w:checked, w:default) at 10 and 18pt; E: text either side;
	 * F: rows of a table, 8.5pt, at least 15pt high (8785's rows are taller in Word): no box, a box, an exact box, a box
	 * with an 11pt paragraph mark.  Read the stroked squares' side and place, the tags' x, the line pitch, the rows' pitch.
	 */
	private static Probe formCheckBoxProbe(int mode) {
		return new Probe("formcheckbox-metrics-compat" + mode,
				"at mode " + mode + ", legacy FORMCHECKBOX fields, each line opening with the box then a tag: A w:sizeAuto, "
				+ "Arial 7 to 36pt; B the same, Times New Roman; C w:size exact in a 10pt run; D checked, by w:checked and "
				+ "by w:default; E text either side; F table rows of 8.5pt at least 15pt high: none, a box, an exact box, a "
				+ "box with an 11pt mark.  Read each square's side and place, the tag's x, the line pitch, the rows' pitch",
				() -> {
			Doc d = Doc.create(mode);
			final String AUTO = "<w:sizeAuto/><w:default w:val=\"0\"/>";
			double[] sizes = { 7, 8, 9, 9.5, 10, 10.5, 11, 12, 14, 16, 18, 20, 24, 36 };
			d.para("A: w:sizeAuto, Arial").noLabel().font(SERIF, 20).after(120).add();
			for (double pt : sizes) checkBoxLine(d, "Arial", (int) (pt * 2), AUTO, "A" + pt, null);
			d.pageBreak();
			d.para("B: w:sizeAuto, Times New Roman").noLabel().font(SERIF, 20).after(120).add();
			for (double pt : new double[] { 8, 10, 12, 18 }) checkBoxLine(d, "Times New Roman", (int) (pt * 2), AUTO, "B" + pt, null);
			d.para("C: w:size exact, the run 10pt").noLabel().font(SERIF, 20).before(240).after(120).add();
			for (int half : new int[] { 16, 20, 24, 40, 60 }) {
				checkBoxLine(d, "Arial", 20, "<w:size w:val=\"" + half + "\"/><w:default w:val=\"0\"/>", "C" + half, null);
			}
			d.para("D: checked").noLabel().font(SERIF, 20).before(240).after(120).add();
			for (int half : new int[] { 20, 36 }) {
				checkBoxLine(d, "Arial", half, "<w:sizeAuto/><w:default w:val=\"0\"/><w:checked/>", "Dchecked" + half, null);
				checkBoxLine(d, "Arial", half, "<w:sizeAuto/><w:default w:val=\"1\"/>", "Ddefault" + half, null);
			}
			d.para("E: text either side").noLabel().font(SERIF, 20).before(240).after(120).add();
			checkBoxLine(d, "Arial", 20, AUTO, "cd after the box", "ab");
			checkBoxLine(d, "Arial", 36, AUTO, "cd after the box", "ab");
			d.para("F: rows").noLabel().font(SERIF, 20).before(240).after(120).add();
			Doc.Table t = new Doc.Table(6000).fixedLayout();
			String[] rows = { "no box", "box", "exact box", "box and 11pt mark", "no box again" };
			for (int r = 0; r < rows.length; r++) {
				org.docx4j.wml.Tc tc = Doc.F.createTc();
				Doc.Para c = d.para().noLabel().font("Arial", 17);
				if (r == 1 || r == 3) checkBoxRuns(c, "Arial", 17, AUTO);
				if (r == 2) checkBoxRuns(c, "Arial", 17, "<w:size w:val=\"17\"/><w:default w:val=\"0\"/>");
				if (r == 3) c.markRPr(markFont("Arial", 22, null));
				tc.getContent().add(c.text("F" + r + " " + rows[r]).build());
				t.rowOf(300, org.docx4j.wml.STHeightRule.AT_LEAST, tc);
			}
			d.add(t.build());
			d.para("after the table").noLabel().font(SERIF, 20).add();
			return d.pkg();
		});
	}

	/** A line of formCheckBoxProbe: lead (if any), the box, the text; a 6pt space after. */
	private static void checkBoxLine(Doc d, String font, int halfPts, String checkBox, String text, String lead) throws Exception {
		Doc.Para p = d.para().noLabel().font(font, halfPts).after(120);
		if (lead != null) p.text(lead);
		checkBoxRuns(p, font, halfPts, checkBox);
		p.text(text).add();
	}

	/** A FORMCHECKBOX as Word writes it: begin with its w:ffData, the instruction, separate, end. */
	private static void checkBoxRuns(Doc.Para p, String font, int halfPts, String checkBox) throws Exception {
		String rPr = "<w:rPr><w:rFonts w:ascii=\"" + font + "\" w:hAnsi=\"" + font + "\" w:cs=\"" + font + "\"/><w:sz w:val=\"" + halfPts
				+ "\"/><w:szCs w:val=\"" + halfPts + "\"/></w:rPr>";
		p.content(wmlRun(rPr + "<w:fldChar w:fldCharType=\"begin\"><w:ffData><w:name w:val=\"Check\"/><w:enabled/>"
				+ "<w:calcOnExit w:val=\"0\"/><w:checkBox>" + checkBox + "</w:checkBox></w:ffData></w:fldChar>"));
		p.content(wmlRun(rPr + "<w:instrText xml:space=\"preserve\"> FORMCHECKBOX </w:instrText>"));
		p.content(wmlRun(rPr + "<w:fldChar w:fldCharType=\"separate\"/>"));
		p.content(wmlRun(rPr + "<w:fldChar w:fldCharType=\"end\"/>"));
	}

	private static R wmlRun(String inner) throws Exception {
		return (R) org.docx4j.XmlUtils.unmarshalString("<w:r xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
				+ inner + "</w:r>");
	}

	/*
	 * table-floating-x (corpus document 4083, 5 November 2026): where a floating table's left edge stands below mode 15.
	 * TableWriter: "in mode 15 the left border starts at w:tblpX ... Below 15 the grid stays on the position (not
	 * measured)".  4083 is mode 12, and its two option tables stand about 10pt right of Word's, whose left border is near
	 * tblpX less the cell margin.  A case a page, the table one cell wide with its text T and the case's number, 15pt
	 * below its anchor: C1 horzAnchor page, tblpX 1484; C2 margin, 500; C3 text, 500; C4 as C1 with 10.8pt cell margins;
	 * C5 as C1 with no borders; C6 as C1 with a w:tblInd of 566; C7 as C1 anchored in a paragraph indented left 454
	 * hanging 454, 4083's shape.  Read the table's left rule and its text's x.
	 */
	private static Probe floatingTableXProbe(int mode) {
		return new Probe("table-floating-x-compat" + mode,
				"at mode " + mode + ", floating tables one cell wide, a case a page: C1 horzAnchor page, tblpX 1484; C2 margin "
				+ "500; C3 text 500; C4 C1 with 10.8pt cell margins; C5 C1 without borders; C6 C1 with a w:tblInd of 566; C7 C1 "
				+ "anchored in a paragraph with a hanging indent.  Read each table's left rule and its text's x", () -> {
			Doc d = Doc.create(mode);
			String[][] cases = { { "page", "1484" }, { "margin", "500" }, { "text", "500" }, { "page", "1484" },
					{ "page", "1484" }, { "page", "1484" }, { "page", "1484" } };
			for (int c = 1; c <= cases.length; c++) {
				d.para("case " + c + " " + cases[c - 1][0] + " " + cases[c - 1][1]).noLabel().font(SERIF, 20).after(240).add();
				Doc.Table t = new Doc.Table(3000).fixedLayout()
						.floating("text", cases[c - 1][0], Integer.parseInt(cases[c - 1][1]), null, 300, null);
				if (c == 4) t.cellMargins(216, 0);
				if (c == 5) t.noBorders(); else t.borders(4);
				if (c == 6) t.indent(566);
				t.row(SERIF, 20, false, "T" + c);
				d.add(t.build());
				Doc.Para anchorPara = d.para("anchor " + c).noLabel().font(SERIF, 20).after(240);
				if (c == 7) anchorPara.indent(454, 0, 454);
				anchorPara.add();
				for (int i = 1; i <= 4; i++) d.para("line " + c + "." + i).noLabel().font(SERIF, 20).add();
				if (c < cases.length) d.pageBreak();
			}
			return d.pkg();
		});
	}

	/*
	 * numbering-off-style-ind (4083's page 5 header row, its C.4 and its "you" and "your partner" heads, 5 November 2026).
	 * Those paragraphs are style 2_Question, whose w:numPr comes with its own w:ind left 454 hanging 454 right 57 (the level
	 * says 340/340), switched off by w:numId 0 on the paragraph or, for 3_tableHead, on the style.  Word draws no left indent
	 * and no hanging there, and keeps the right 57; docx4j keeps all three, taking off only what equals the level's, on a
	 * rule that says "a w:ind the style states itself survives", which no probe has tried.  N1 that style and w:numId 0; N2 a
	 * firstLine in place of the hanging; N3 no w:ind in the style; N4 the w:ind on the style it is based on; N5 on both; N6 a
	 * style with its own w:ind based on the numbered one; N7 w:numId 0 in a style based on the numbered one; N8 the same with
	 * its own w:ind; N9 to N13 N1 with a direct w:ind, of left and right, left, hanging, firstLine, right; N14 N7 with a direct
	 * left (4083's "your partner"); N15 N1 numbered, the control; N16 4083's C.4, a w:br then a tab, a left stop at 426; N17
	 * centred in table cells, 4083's header row; N18 a centred and a right aligned line ending in a space before a w:br,
	 * whose "how much " Word centres without the space, against the same with none.  Every paragraph but N16 to N18 twice,
	 * left and right aligned.  Read each line's x, and the right aligned copy's right end.
	 */
	private static Probe numberingOffStyleIndProbe(int mode) {
		return new Probe("numbering-off-style-ind-compat" + mode,
				"at mode " + mode + ", w:numId 0 over a numbered style which states its own w:ind (left 454 hanging 454 right "
				+ "57; the level 340/340): where that w:ind comes from, w:numId 0 on the paragraph or in a style, a direct "
				+ "w:ind of each kind, the shapes of corpus document 4083.  Read each line's x and, on the R copies, the right "
				+ "end", () -> {
			Doc d = Doc.create(mode);
			String[] linked = { "OffOwn", "OffFirst", "OffLevel", "OffOnBase", "OffOnBaseOwn", "OffNumBase" };
			StringBuilder num = new StringBuilder();
			for (int i = 0; i < linked.length; i++) {
				num.append("<w:abstractNum w:abstractNumId=\"").append(30 + i)
						.append("\"><w:multiLevelType w:val=\"hybridMultilevel\"/>")
						.append(Doc.decimalLevel(0, linked[i], 340, 340)).append("</w:abstractNum>");
			}
			for (int i = 0; i < linked.length; i++) {
				num.append("<w:num w:numId=\"").append(30 + i).append("\"><w:abstractNumId w:val=\"").append(30 + i)
						.append("\"/></w:num>");
			}
			d.numberingXml(num.toString());
			d.addParagraphStyle("OffOwn", "Normal", ppr -> { ppr.setNumPr(numPr(30)); ppr.setInd(styleInd(454, 57, null, 454)); });
			d.addParagraphStyle("OffFirst", "Normal", ppr -> { ppr.setNumPr(numPr(31)); ppr.setInd(styleInd(454, 57, 227, null)); });
			d.addParagraphStyle("OffLevel", "Normal", ppr -> ppr.setNumPr(numPr(32)));
			d.addParagraphStyle("OffBase", "Normal", ppr -> ppr.setInd(styleInd(720, null, null, 360)));
			d.addParagraphStyle("OffOnBase", "OffBase", ppr -> ppr.setNumPr(numPr(33)));
			d.addParagraphStyle("OffOnBaseOwn", "OffBase", ppr -> { ppr.setNumPr(numPr(34)); ppr.setInd(styleInd(454, 57, null, 454)); });
			d.addParagraphStyle("OffNumBase", "Normal", ppr -> { ppr.setNumPr(numPr(35)); ppr.setInd(styleInd(454, 57, null, 454)); });
			d.addParagraphStyle("OffDerivedInd", "OffNumBase", ppr -> ppr.setInd(styleInd(900, null, null, 200)));
			d.addParagraphStyle("OffSwitch", "OffOwn", ppr -> ppr.setNumPr(numPr(0)));
			d.addParagraphStyle("OffSwitchInd", "OffOwn", ppr -> { ppr.setNumPr(numPr(0)); ppr.setInd(styleInd(300, null, null, 100)); });
			// tag, style, w:numId 0 on the paragraph, direct left, right, firstLine, hanging
			Object[][] cases = {
				{ "N1", "OffOwn", true, null, null, null, null },
				{ "N2", "OffFirst", true, null, null, null, null },
				{ "N3", "OffLevel", true, null, null, null, null },
				{ "N4", "OffOnBase", true, null, null, null, null },
				{ "N5", "OffOnBaseOwn", true, null, null, null, null },
				{ "N6", "OffDerivedInd", true, null, null, null, null },
				{ "N7", "OffSwitch", false, null, null, null, null },
				{ "N8", "OffSwitchInd", false, null, null, null, null },
				{ "N9", "OffOwn", true, 300, 300, null, null },
				{ "N10", "OffOwn", true, 300, null, null, null },
				{ "N11", "OffOwn", true, null, null, null, 200 },
				{ "N12", "OffOwn", true, null, null, 200, null },
				{ "N13", "OffOwn", true, null, 300, null, null },
				{ "N14", "OffSwitch", false, 142, null, null, null },
				{ "N15", "OffOwn", false, null, null, null, null },
			};
			String tail = " wraps, so the golden shows where its second line starts as well as where its first one does. "
					+ prose(1);
			for (Object[] c : cases) {
				for (JcEnumeration jc : new JcEnumeration[] { JcEnumeration.LEFT, JcEnumeration.RIGHT }) {
					Doc.Para p = d.para(c[0] + (jc == JcEnumeration.LEFT ? "L" : "R") + tail).noLabel().font(SERIF, 20)
							.after(120).style((String) c[1]).jc(jc);
					if ((Boolean) c[2]) p.numPr(0, 0);
					if (c[3] != null || c[4] != null || c[5] != null || c[6] != null) {
						p.ind((Integer) c[3], (Integer) c[4], (Integer) c[5], (Integer) c[6]);
					}
					p.add();
				}
			}
			d.para("N16 first line, its break then a tab").noLabel().font(SERIF, 20).style("OffOwn").numPr(0, 0)
					.tabStop(426, org.docx4j.wml.STTabJc.LEFT).softReturn().tab().text("N16 after the tab").after(120).add();
			Doc.Table t = new Doc.Table(1701, 1417, 1418, 1417).fixedLayout();
			t.borders(4);
			t.rowOf(null, null,
					t.cellOf(1701, null, offCell(d, "N17a were they credit cards or loans?", null, null)),
					t.cellOf(1417, null, offCell(d, "N17b how much did you owe?", null, null)),
					t.cellOf(1418, null, offCell(d, "N17c when did you take them out?", -108, -108)),
					t.cellOf(1417, null, offCell(d, "N17d when did you pay them off?", -108, -2)));
			d.add(t.build());
			d.para("after the table").noLabel().font(SERIF, 20).before(240).add();
			for (JcEnumeration jc : new JcEnumeration[] { JcEnumeration.CENTER, JcEnumeration.RIGHT }) {
				d.para("N18 a space before the break ").noLabel().font(SERIF, 20).jc(jc).softReturn().text("N18 and before the mark ")
						.after(120).add();
				d.para("N18 no space before the break").noLabel().font(SERIF, 20).jc(jc).softReturn().text("N18 nor before the mark")
						.after(120).add();
			}
			return d.pkg();
		});
	}

	/** A w:ind of the values given, null leaving an attribute out. */
	private static PPrBase.Ind styleInd(Integer left, Integer right, Integer firstLine, Integer hanging) {
		PPrBase.Ind ind = Doc.F.createPPrBaseInd();
		if (left != null) ind.setLeft(BigInteger.valueOf(left));
		if (right != null) ind.setRight(BigInteger.valueOf(right));
		if (firstLine != null) ind.setFirstLine(BigInteger.valueOf(firstLine));
		if (hanging != null) ind.setHanging(BigInteger.valueOf(hanging));
		return ind;
	}

	/** N17's cell: OffOwn, centred, w:numId 0, 9.5pt, 6pt before. */
	private static P offCell(Doc d, String text, Integer left, Integer right) throws Exception {
		Doc.Para p = d.para(text).noLabel().font(SANS, 19).before(120).style("OffOwn").numPr(0, 0).jc(JcEnumeration.CENTER);
		if (left != null || right != null) p.ind(left, right, null, null);
		return p.build();
	}

	/*
	 * tab-trailing-narrow-cell (4083's page 1, 5 November 2026: its date of birth row stands 11pt taller than Word's, one
	 * cell's "0<tab>" taking a second line).  tab-trailing-cell measured, at mode 15, that a tab with nothing after it whose
	 * stop is past the cell takes a line of its own; 4083, mode 12, has a stop of 720 in a cell 13pt wide inside, and Word
	 * gives it one line.  Mode or shape: one table a case, its first column of the width stated, its first row the case and
	 * its second a marker.  T1 4083's cell, width 477, a left stop at 720, "0" and the tab at 9.5pt; T2 no stop, the default
	 * grid; T3 something after the tab; T4 no tab; T5 to T7 tab-trailing-cell's text in its three widths; T8 width 1000, the
	 * stop reachable; T9 width 700, 12pt short of it.  B1 the body, a line ending past the last stop inside the column, then
	 * a tab.  Read the pitch from each case's row to its marker's, and from B1 to the line after it.
	 */
	private static Probe tabTrailingNarrowCellProbe(int mode) {
		return new Probe("tab-trailing-narrow-cell-compat" + mode,
				"at mode " + mode + ", a paragraph ending in a tab that can reach no stop: in cells narrower than the stop (4083's "
				+ "date row), tab-trailing-cell's text, and in the body.  Read the pitch from each case's row to its marker's",
				() -> {
			Doc d = Doc.create(mode);
			final String LONG = "Avance esperado del proyecto";
			// tag, column, text, the stop, a tab, text after it
			Object[][] cases = {
				{ "T1", 477, "0", true, true, null },
				{ "T2", 477, "0", false, true, null },
				{ "T3", 477, "0", true, true, "1" },
				{ "T4", 477, "0", true, false, null },
				{ "T5", 3200, LONG, false, true, null },
				{ "T6", 3600, LONG, false, true, null },
				{ "T7", 4000, LONG, false, true, null },
				{ "T8", 1000, "0", true, true, null },
				{ "T9", 700, "0", true, true, null },
			};
			for (Object[] c : cases) {
				int w = (Integer) c[1];
				Doc.Para p = d.para().noLabel().font("Arial", 20).before(60).after(60).text((String) c[2]);
				if ((Boolean) c[3]) p.tabStop(720, org.docx4j.wml.STTabJc.LEFT);
				if ((Boolean) c[4]) p.tab("Arial", 19);
				if (c[5] != null) p.text((String) c[5]);
				Doc.Table t = new Doc.Table(w, 9000 - w).fixedLayout();
				t.borders(4);
				t.rowOf(null, null, t.cellOf(w, null, p.build()),
						t.cellOf(9000 - w, null, d.para(c[0] + " row").noLabel().font("Arial", 20).before(60).after(60).build()));
				t.rowOf(null, null, t.cellOf(w, null, d.para("x").noLabel().font("Arial", 20).before(60).after(60).build()),
						t.cellOf(9000 - w, null, d.para(c[0] + " marker").noLabel().font("Arial", 20).before(60).after(60).build()));
				d.add(t.build());
				d.para().noLabel().font("Arial", 12).add();
			}
			StringBuilder ns = new StringBuilder("B1 ");
			for (int i = 0; i < 77; i++) ns.append('n');
			d.para(ns.toString()).noLabel().font("Arial", 20).tab("Arial", 20).add();
			d.para("B1 next").noLabel().font("Arial", 20).add();
			return d.pkg();
		});
	}

	/*
	 * table-floating-xspec (4083's page 4, 5 November 2026: its C.2 options, a float at w:tblpXSpec center, horzAnchor margin,
	 * at mode 12, stand 6.1pt right of Word's).  table-floating-x measured a numeric w:tblpX; TableWriter keeps the mode 15
	 * reading for w:tblpXSpec, "not measured".  A case a page, one cell wide but X11: X1 to X3 center, left, right of the
	 * margin; X4 to X6 of the page; X7 center, text; X8 X1 with 10.8pt cell margins; X9 X1 with a w:tblCellSpacing of 11; X10
	 * X1 with a w:tblInd of 566; X11 4083's, two columns of 9079 and 521, cell spacing 11, no borders.  Read each table's left
	 * rule, right rule and text x.
	 */
	private static Probe floatingTableXSpecProbe(int mode) {
		return new Probe("table-floating-xspec-compat" + mode,
				"at mode " + mode + ", floating tables placed by w:tblpXSpec, a case a page: center, left and right of the margin "
				+ "and of the page, center of the text, cell margins, cell spacing, a w:tblInd, and 4083's shape.  Read each "
				+ "table's left and right rules and its text's x", () -> {
			Doc d = Doc.create(mode);
			String[][] cases = { { "center", "margin" }, { "left", "margin" }, { "right", "margin" }, { "center", "page" },
					{ "left", "page" }, { "right", "page" }, { "center", "text" }, { "center", "margin" },
					{ "center", "margin" }, { "center", "margin" }, { "center", "margin" } };
			for (int c = 1; c <= cases.length; c++) {
				d.para("case " + c + " " + cases[c - 1][0] + " " + cases[c - 1][1]).noLabel().font(SERIF, 20).after(240).add();
				Doc.Table t = (c == 11 ? new Doc.Table(9079, 521) : new Doc.Table(3000)).fixedLayout()
						.floating("text", cases[c - 1][1], null, cases[c - 1][0], 300, null);
				if (c == 8) t.cellMargins(216, 0);
				if (c == 9 || c == 11) t.cellSpacing(11);
				if (c == 10) t.indent(566);
				if (c == 11) t.noBorders(); else t.borders(4);
				if (c == 11) t.row(SERIF, 20, false, "X" + c, "r"); else t.row(SERIF, 20, false, "X" + c);
				d.add(t.build());
				d.para("anchor " + c).noLabel().font(SERIF, 20).after(240).add();
				for (int i = 1; i <= 4; i++) d.para("line " + c + "." + i).noLabel().font(SERIF, 20).add();
				if (c < cases.length) d.pageBreak();
			}
			return d.pkg();
		});
	}

	/*
	 * vml-box-page-top (4083's page 3, 5 November 2026: B.7's mark, a text-relative VML box at margin-top 13.1pt in the first
	 * paragraph of the page, stands 18pt lower in Word than vml-box-anchor-reference's rule puts it, 18pt being the
	 * paragraph's space-before, which Word keeps above the line).  A case a page, the box at margin-top 10pt, the anchor 18pt
	 * before.  K0 the document's first paragraph; K1 to K4 pushed over by the page's foot, from lines of 20pt exactly: K1
	 * relative text, K2 relative none, K3 after a 6pt space-after, K4 a 1pt top border; K5 4083's, exact lines of 13pt, keepNext,
	 * 6pt after, a top border, the line before it 6pt after, margin-top 13.1pt; K6 w:pageBreakBefore; K7 a w:br page in the
	 * paragraph before; K8 a next-page section; K9 as K1 with no space-before, an exact line of 20pt so that it still goes over; K10 as K1, the anchor second on its page.
	 * Read the box text's baseline less its anchor's.
	 */
	private static Probe boxPageTopProbe(int mode) {
		return new Probe("vml-box-page-top-compat" + mode,
				"at mode " + mode + ", text-relative VML boxes in a paragraph that opens a page, 18pt of space-before: the "
				+ "document's first, pushed over by the foot (relative text, none, after a space-after, under a top border, "
				+ "4083's shape), w:pageBreakBefore, a page break, a section, no space-before, second on the page.  Read the box "
				+ "text's baseline less its anchor's", () -> {
			Doc d = Doc.create(mode);
			boxAnchor(d, "K0", "t", 360, false, 10).add();
			d.para("K0 after").noLabel().font(SERIF, 20).add();
			String[] natural = { "K1", "K2", "K3", "K4", "K5", "K9", "K10" };
			for (String tag : natural) {
				pageOfLines(d, tag, "K3".equals(tag) || "K5".equals(tag) ? 120 : 0);
				if ("K10".equals(tag)) d.para("K10 opens the page").noLabel().font(SERIF, 20).line(400, STLineSpacingRule.EXACT).add();
				Doc.Para a;
				switch (tag) {
					case "K2": a = boxAnchor(d, tag, "n", 360, false, 10); break;
					case "K4": a = boxAnchor(d, tag, "t", 360, true, 10); break;
					case "K5": a = boxAnchor(d, tag, "t", 360, true, 13.1).after(120).keepNext()
							.line(260, STLineSpacingRule.EXACT); break;
					case "K9": a = boxAnchor(d, tag, "t", 0, false, 10).line(400, STLineSpacingRule.EXACT); break;
					default: a = boxAnchor(d, tag, "t", 360, false, 10);
				}
				a.add();
				d.para(tag + " after").noLabel().font(SERIF, 20).add();
			}
			d.pageBreak();
			boxAnchor(d, "K6", "t", 360, false, 10).pageBreakBefore().add();
			d.para("K6 after").noLabel().font(SERIF, 20).add();
			d.para("K7 the paragraph with the break").noLabel().font(SERIF, 20).pageBreakRun().add();
			boxAnchor(d, "K7", "t", 360, false, 10).add();
			d.para("K7 after").noLabel().font(SERIF, 20).add();
			d.endSection("nextPage");
			boxAnchor(d, "K8", "t", 360, false, 10).add();
			d.para("K8 after").noLabel().font(SERIF, 20).add();
			return d.pkg();
		});
	}

	/** A page's worth of 20pt lines from a new page, leaving less room than an anchor needs. */
	private static void pageOfLines(Doc d, String tag, int lastAfter) throws Exception {
		for (int i = 1; i <= 34; i++) {
			Doc.Para p = d.para(tag + " line " + i).noLabel().font(SERIF, 20).line(400, STLineSpacingRule.EXACT);
			if (i == 1) p.pageBreakBefore();
			if (i == 34) p.after(lastAfter);
			p.add();
		}
	}

	/** An anchor paragraph with its VML box, margin-left 250pt. */
	private static Doc.Para boxAnchor(Doc d, String tag, String rel, int before, boolean border, double marginTop)
			throws Exception {
		String style = "position:absolute;margin-left:250pt;margin-top:" + marginTop + "pt;width:150pt;height:30pt;z-index:1"
				+ ";mso-position-horizontal-relative:text" + ("t".equals(rel) ? ";mso-position-vertical-relative:text" : "");
		Doc.Para a = d.para(tag + " anchor").noLabel().font(SANS, 20).before(before).run(d.vmlRect(style, tag + " box"));
		if (border) a.topBorder(4, 1);
		return a;
	}

	/*
	 * vml-box-float-edge (4083's page 2, 5 November 2026: B.3's mark stands 232pt right of Word's, the width of B.2's floating
	 * table, whose foot lies in B.3's space-before; B.3's text stands at the margin, in Word and in docx4j).  How far a float
	 * moves a box anchored in a paragraph beside it or just past it is not measured.  A case a page: a table at the
	 * margin 200pt wide and 30pt high, its anchor one exact line of 20pt, then the paragraph holding the box, 18pt before, its
	 * box at margin-left 29.4pt, margin-top 30pt.  E1 the float's foot 10pt below the anchor line, 8pt above the text, 4083's;
	 * E2 taller, its foot 10pt below the text, so the paragraph stands beside it; E3 as E2 with the box horizontally relative
	 * to the margin; E4 to the page; E5 as E2 with the table on the right; E6 as E1 with no space-before, the float's foot
	 * in the line.  Read the box text's x, and the x of the paragraph holding it.
	 */
	private static Probe boxFloatEdgeProbe(int mode) {
		return new Probe("vml-box-float-edge-compat" + mode,
				"at mode " + mode + ", a VML box in a paragraph just past a floating table's foot, in its space-before, 4083's "
				+ "shape, and in a paragraph beside the table, by the box's horizontal reference and the table's side.  Read the "
				+ "box text's x and its paragraph's", () -> {
			Doc d = Doc.create(mode);
			// tag, table height in twips, horzAnchor margin tblpX, the box's reference, the paragraph's space-before
			Object[][] cases = {
				{ "E1", 600, 0, "text", 360 },
				{ "E2", 1200, 0, "text", 360 },
				{ "E3", 1200, 0, "margin", 360 },
				{ "E4", 1200, 0, "page", 360 },
				{ "E5", 1200, 5026, "text", 360 },
				{ "E6", 600, 0, "text", 0 },
			};
			for (int c = 0; c < cases.length; c++) {
				String tag = (String) cases[c][0];
				if (c > 0) d.pageBreak();
				d.para(tag + " first line").noLabel().font(SERIF, 20).after(240).add();
				Doc.Table t = new Doc.Table(4000).fixedLayout().floating((Integer) cases[c][2], 1);
				t.borders(4);
				t.rowOf((Integer) cases[c][1], org.docx4j.wml.STHeightRule.EXACT,
						t.cellOf(4000, null, d.para(tag + " float").noLabel().font(SERIF, 20).build()));
				d.add(t.build());
				d.para(tag + " anchor").noLabel().font(SERIF, 20).line(400, STLineSpacingRule.EXACT).add();
				String style = "position:absolute;margin-left:29.4pt;margin-top:30pt;width:60pt;height:30pt;z-index:1"
						+ ";mso-position-horizontal-relative:" + cases[c][3] + ";mso-position-vertical-relative:text";
				d.para(tag + " text").noLabel().font(SANS, 20).before((Integer) cases[c][4]).run(d.vmlRect(style, tag + " box")).add();
				for (int i = 1; i <= 4; i++) d.para(tag + " line " + i).noLabel().font(SERIF, 20).add();
			}
			return d.pkg();
		});
	}

	/*
	 * float-foot-edges (fop/CR-036's two unmeasured shapes, Jason's order of 5 November 2026): float-foot-empties measures an
	 * end edge taken before a box that would cross the page's foot; the fork also moves a line crossing the foot straight
	 * after a float's start edge, and keeps no space-before at such an edge.  Those are FOP's readings, no Word's.  Geometry
	 * as float-foot-empties: A4 landscape, margins 56.7pt, a body of 481.9pt, Arial 8pt lines of 9.2pt, the anchor's line 14pt,
	 * a spacer, a table 7197 + 986 wide, AFTER closing each case, a case from a new page.  d is the crossing line's foot past
	 * the body's foot.  Shape 1: F, G, H one line L, the float's top 3pt above (a 4pt gap above L, so that it falls in no line),
	 * level with and 2pt below L's top, its foot 6pt below L's top; W a paragraph wrapping to four lines, the third crossing,
	 * the float's top 1pt below that line's top, 5pt high (above it would be in the second line, where nothing can break);
	 * B the same with the lines made by w:br.  WN and BN have no float.  Shape 2: P as float-foot-empties' V with 6pt before
	 * in place of 6pt after, Q with no float; R as F with 6pt before on L and AFTER, RN with no float; X as P with the float's
	 * foot 2pt above E10's text top, so the end edge falls before E10, XN with no float.  Read each line's page, x and y.
	 */
	private static Probe floatFootEdgesProbe(int mode) {
		return new Probe("float-foot-edges-compat" + mode,
				"at mode " + mode + ", lines crossing a page's foot beside a float, d points past it, a case from a new page, A4 "
				+ "landscape: F, G, H one line, the float's top 3pt above, level with and 2pt below it; W a wrapped paragraph, "
				+ "its third line crossing; B the same by w:br; WN, BN no float; P ten lines with 6pt before; Q no float; R F "
				+ "with 6pt before; RN no float; X P with the float's foot above the last line; XN no float.  Read each line's "
				+ "page, x and y", () -> {
			Doc d = Doc.create(mode);
			d.pageGeometry(16838, 11906, true, 1134, 1134, 1134, 1134);
			int[] near = { -1, 1, 3 };
			java.util.List<Runnable> cases = new java.util.ArrayList<>();
			final int BODY = 9638, LINE = 184, ANCHOR = 280;
			String words = java.util.stream.IntStream.rangeClosed(1, 112).mapToObj(i -> String.format("W%03d", i))
					.collect(java.util.stream.Collectors.joining(" "));
			for (Object[] series : new Object[][] { { "F", -3 }, { "G", 0 }, { "H", 2 } }) {
				for (int p : near) {
					String tag = series[0] + (p < 0 ? "" : "+") + p;
					// F: a 4pt gap above L, so the float's top falls in no line
					int offset = (Integer) series[1], gap = offset < 0 ? 80 : 0;
					int spacer = BODY + p * 20 - LINE - ANCHOR - gap, top = ANCHOR + spacer + gap;
					cases.add(() -> {
						footEdgeHead(d, tag, spacer, gap, top + offset * 20, (6 - offset) * 20);
						footEdgeLine(d, "L " + tag, 0);
						footEdgeLine(d, "AFTER " + tag, 0);
					});
				}
			}
			for (String series : new String[] { "W", "WN", "B", "BN" }) {
				for (int p : near) {
					String tag = series + (p < 0 ? "" : "+") + p;
					boolean beside = !series.endsWith("N"), breaks = series.startsWith("B");
					int spacer = BODY + p * 20 - ANCHOR - 3 * LINE, third = ANCHOR + spacer + 2 * LINE;
					cases.add(() -> {
						// the float's top 1pt into the third line: in the second, nothing could break there
						footEdgeHead(d, tag, spacer, 0, beside ? third + 20 : -1, 100);
						Doc.Para para = d.para().noLabel().font("Arial", 16).markRPr(markFont("Arial", 16, null)).widowControl(true);
						if (breaks) {
							for (int i = 1; i <= 4; i++) {
								para.text("M" + i + " " + tag);
								if (i < 4) para.softReturn();
							}
						} else {
							para.text(tag + " " + words);
						}
						para.add();
						footEdgeLine(d, "AFTER " + tag, 0);
					});
				}
			}
			for (String series : new String[] { "P", "Q" }) {
				for (int p : new int[] { -4, -1, 1, 4, 10 }) {
					String tag = series + (p < 0 ? "" : "+") + p;
					int spacer = BODY + p * 20 - ANCHOR - 3040, top = ANCHOR + spacer;
					cases.add(() -> {
						footEdgeHead(d, tag, spacer, 0, "P".equals(series) ? top : -1, BODY - 40 - top);
						for (int i = 1; i <= 10; i++) footEdgeLine(d, "E" + i + " " + tag, 120);
						footEdgeLine(d, "AFTER " + tag, 120);
					});
				}
			}
			for (String series : new String[] { "R", "RN" }) {
				for (int p : near) {
					String tag = series + (p < 0 ? "" : "+") + p;
					int spacer = BODY + p * 20 - LINE - ANCHOR - 120, lineTop = ANCHOR + spacer + 120;
					cases.add(() -> {
						footEdgeHead(d, tag, spacer, 0, "R".equals(series) ? lineTop - 80 : -1, 200);
						footEdgeLine(d, "L " + tag, 120);
						footEdgeLine(d, "AFTER " + tag, 120);
					});
				}
			}
			for (String series : new String[] { "X", "XN" }) {
				for (int p : new int[] { -5, -3, -1, 1, 3 }) {
					String tag = series + (p < 0 ? "" : "+") + p;
					int spacer = BODY + p * 20 - ANCHOR - 3040, top = ANCHOR + spacer, lastTop = BODY + p * 20 - LINE;
					cases.add(() -> {
						footEdgeHead(d, tag, spacer, 0, "X".equals(series) ? top : -1, lastTop - 40 - top);
						for (int i = 1; i <= 10; i++) footEdgeLine(d, "E" + i + " " + tag, 120);
						footEdgeLine(d, "AFTER " + tag, 120);
					});
				}
			}
			for (int i = 0; i < cases.size(); i++) {
				cases.get(i).run();
				if (i < cases.size() - 1) d.pageBreak();
			}
			return d.pkg();
		});
	}

	/** The head of a float-foot-edges case: the float (where tblpY is not negative), the anchor's line and the spacer. */
	private static void footEdgeHead(Doc d, String tag, int spacer, int spacerAfter, int tblpY, int heightTwips) {
		if (tblpY >= 0) {
			Doc.Table t = new Doc.Table(7197, 986).fixedLayout().floating("text", "margin", 0, null, tblpY, null);
			t.rowOf(heightTwips, org.docx4j.wml.STHeightRule.EXACT, t.cell("table " + tag, SERIF, 6, 1, 7197), t.cell("c", SERIF, 6, 1, 986));
			d.add(t.build());
		}
		d.para("case " + tag).noLabel().font(SERIF, 20).line(280, STLineSpacingRule.EXACT).add();
		d.para("spacer " + tag).noLabel().font(SERIF, 20).line(spacer, STLineSpacingRule.EXACT).after(spacerAfter).add();
	}

	private static void footEdgeLine(Doc d, String text, int before) {
		d.para(text).noLabel().font("Arial", 16).before(before).markRPr(markFont("Arial", 16, null)).add();
	}

	private static Probe keepLinesFirstRowProbe(int mode) {
		return new Probe("keeplines-first-row-compat" + mode,
				"at mode " + mode + ", a table row of two cells, each a two-line paragraph, straddling the page's foot "
				+ "(room for one of its lines), every line an exact 14pt, a case a page: C1 4083's C.3 (a keepNext heading; "
				+ "the cells keepNext and keepLines; the lines by w:br); C2 the cells keepLines only; C3 keepNext only; "
				+ "C4 neither; C5 no keepNext on the heading; C6 the lines wrapped; C7 no heading, the first row keepLines, "
				+ "wrapped; C8 C7 by w:br; C9 C2 with a one-line first row before it.  Read the page of each heading and of "
				+ "each line of the rows", () -> {
			Doc d = Doc.create(mode);
			d.para("keeplines-first-row at mode " + mode + ". Nine cases follow, a page each.").add();
			// tag, heading, heading keepNext, cells keepNext, cells keepLines, lines by w:br, a one-line row first
			Object[][] cases = {
					{ "C1", true, true, true, true, true, false }, { "C2", true, true, false, true, true, false },
					{ "C3", true, true, true, false, true, false }, { "C4", true, true, false, false, true, false },
					{ "C5", true, false, true, true, true, false }, { "C6", true, true, true, true, false, false },
					{ "C7", false, false, false, true, false, false }, { "C8", false, false, false, true, true, false },
					{ "C9", true, true, false, true, true, true } };
			final int TAG = 4500, TEXT = 4500;
			for (Object[] c : cases) {
				String tag = (String) c[0];
				boolean heading = (Boolean) c[1], headingKeep = (Boolean) c[2], cellKeep = (Boolean) c[3],
						cellLines = (Boolean) c[4], br = (Boolean) c[5], rowFirst = (Boolean) c[6];
				// the straddling row's first line ends 686pt down the 697.9pt body: one 14pt line fits, two do not
				int above = (heading ? SPLIT_LINE_TW : 0) + (rowFirst ? SPLIT_LINE_TW : 0);
				fillTo(d, tag, 48 * SPLIT_LINE_TW - above);
				if (heading) {
					Doc.Para h = d.para(tag + " heading").noLabel().line(SPLIT_LINE_TW, STLineSpacingRule.EXACT).before(0).after(0);
					if (headingKeep) h.keepNext();
					h.add();
				}
				Doc.Table t = new Doc.Table(TAG, TEXT).fixedLayout();
				if (rowFirst) {
					t.rowOf(null, null, t.cellOf(TAG, null, cellPara(d, tag + " r1", cellKeep, cellLines, false, null)),
							t.cellOf(TEXT, null, cellPara(d, tag + " r1 one line", cellKeep, cellLines, false, null)));
				}
				String r = tag + (rowFirst ? " r2" : " r1");
				String narrow = br ? null : linesOf(r + " w", 2, tag.charAt(1) - '0', SERIF, 24, (TAG - 216) / 20.0);
				String two = br ? null : linesOf(r + " wrapped:", 2, tag.charAt(1) - '0' + 3, SERIF, 24, (TEXT - 216) / 20.0);
				t.rowOf(null, null, t.cellOf(TAG, null, cellPara(d, r + " tag", cellKeep, cellLines, br, narrow)),
						t.cellOf(TEXT, null, cellPara(d, r, cellKeep, cellLines, br, two)));
				String last = tag + (rowFirst ? " r3" : " r2");
				t.rowOf(null, null, t.cellOf(TAG, null, cellPara(d, last, false, false, false, null)),
						t.cellOf(TEXT, null, cellPara(d, last + " one line", false, false, false, null)));
				d.add(t.build());
				d.para(tag + " after the table").noLabel().line(SPLIT_LINE_TW, STLineSpacingRule.EXACT).before(0).after(0).add();
			}
			return d.pkg();
		});
	}

	/** keeplines-first-row's cell paragraph: one line of text, or two (by w:br, line a and line b; or wrapped, the given
	 *  text), exact 14pt, keepNext and keepLines as asked.  @since 17.3.6 */
	private static P cellPara(Doc d, String text, boolean keepNext, boolean keepLines, boolean br, String wrapped) {
		Doc.Para p = d.para(br ? text + " line a" : wrapped != null ? wrapped : text).noLabel()
				.line(SPLIT_LINE_TW, STLineSpacingRule.EXACT).before(0).after(0);
		if (br) p.softReturn().run(text + " line b", SERIF, 24, null);
		if (keepNext) p.keepNext();
		if (keepLines) p.keepLines();
		return p.build();
	}

	/** Exact 14pt filler lines from the top of a new page, then one spacer line of
	 *  whatever is left over (14pt to 28pt), so that what follows starts topTwips below
	 *  the body's top.  @since 17.3.1 (CR-001 batch 50) */
	private static void fillTo(Doc d, String tag, int topTwips) {
		int n = topTwips / SPLIT_LINE_TW - 1;
		int spacer = topTwips - n * SPLIT_LINE_TW;
		for (int i = 0; i <= n; i++) {
			Doc.Para p = i < n
					? d.para(tag + " filler " + (i + 1)).noLabel().line(SPLIT_LINE_TW, STLineSpacingRule.EXACT)
					: d.para(tag + " spacer, one exact line of " + spacer / 20.0 + "pt").noLabel()
							.line(spacer, STLineSpacingRule.EXACT);
			if (i == 0) p.pageBreakBefore();
			p.add();
		}
	}

	/** One of table-rowsplit-3's tables: five rows (after a one-line header row in F) of
	 *  a tag cell, a two-line and a three-line cell paragraph.  @since 17.3.1 */
	private static Tbl splitTable(String tag, String variant) {
		boolean f = "F".equals(variant);
		String vAlign = f ? "bottom" : null;
		Doc.Table t = new Doc.Table(1500, 3700, 3800).fixedLayout().noBorders().cellMargins(108, 0);
		if (f) {
			t.rowOf(null, null, t.cellOf(1500, vAlign, splitCellPara(tag + " head", variant)),
					t.cellOf(3700, vAlign, splitCellPara("two lines", variant)),
					t.cellOf(3800, vAlign, splitCellPara("three lines", variant)));
		}
		for (int r = 1; r <= 5; r++) {
			String rt = tag + " r" + r;
			P[] tagCell = f ? new P[] { splitCellPara(rt, variant), splitCellPara("code " + r, variant) }
					: new P[] { splitCellPara(rt, variant) };
			// cell measures: 3700 and 3800 twips less 2 x 108 of cell margin
			t.rowOf(null, null, t.cellOf(1500, vAlign, tagCell),
					t.cellOf(3700, vAlign, splitCellPara(linesOf(rt + " two:", 2, r, SERIF, 24, 174.2), variant)),
					t.cellOf(3800, vAlign, splitCellPara(linesOf(rt + " three:", 3, r + 3, SERIF, 24, 179.2), variant)));
		}
		Tbl tbl = t.build();
		if ("D".equals(variant)) cantSplitEveryRow(tbl);
		if (f) {
			org.docx4j.wml.Tr head = (org.docx4j.wml.Tr) tbl.getContent().get(0);
			if (head.getTrPr() == null) head.setTrPr(F.createTrPr());
			head.getTrPr().getCnfStyleOrDivIdOrGridBefore().add(
					F.createCTTrPrBaseTblHeader(new BooleanDefaultTrue()));
		}
		return tbl;
	}

	/** A table-rowsplit-3 cell paragraph: Liberation Serif 12pt on exact 14pt lines, with
	 *  what the variant states about widow control and keeping lines.  @since 17.3.1 */
	private static P splitCellPara(String text, String variant) {
		P p = Doc.plainParagraph(text, SERIF, 24);
		PPr ppr = p.getPPr();
		ppr.getSpacing().setLine(BigInteger.valueOf(SPLIT_LINE_TW));
		ppr.getSpacing().setLineRule(STLineSpacingRule.EXACT);
		if ("B".equals(variant)) {
			BooleanDefaultTrue off = new BooleanDefaultTrue();
			off.setVal(Boolean.FALSE);
			ppr.setWidowControl(off);
		} else if ("C".equals(variant)) {
			ppr.setWidowControl(new BooleanDefaultTrue());
		} else if ("E".equals(variant)) {
			ppr.setKeepLines(new BooleanDefaultTrue());
		}
		return p;
	}

	/**
	 * Text which Word's greedy line breaker sets in exactly {@code lines} lines of
	 * {@code measurePt}, in font at halfPts.  Every full line is at least 3pt short of the
	 * measure, and at least 3pt too long once the next word is added; a word that would
	 * bring its line within 3pt of the measure, either way, is passed over.  The last
	 * line is about half full.  The words are {@link Doc#prose}'s from offset on, after
	 * lead.  @since 17.3.1 (CR-001 batch 50)
	 */
	private static String linesOf(String lead, int lines, int offset, String font, int halfPts,
			double measurePt) {
		String[] words = prose(8, offset).split(" ");
		StringBuilder text = new StringBuilder(lead);
		String line = lead;
		int made = 1;
		for (int w = 0; w < 10 * words.length; w++) {
			String word = words[w % words.length];
			String trial = line + " " + word;
			double width = Doc.advancePoints(trial, font, halfPts);
			if (made == lines) {
				if (width > 0.55 * measurePt) return text.toString();
				text.append(' ').append(word);
				line = trial;
			} else if (width <= measurePt - 3) {
				text.append(' ').append(word);
				line = trial;
			} else if (width > measurePt + 3) {
				text.append(' ').append(word);
				line = word;
				made++;
			}
		}
		throw new IllegalStateException("cannot set \"" + lead + "\" in " + lines + " lines");
	}

	/** The VML text-box shape type, which Word writes once before the first box that
	 *  uses it.  @since 17.3.1 (CR-001 batch 50) */
	private static final String SHAPETYPE_202 = "<v:shapetype id=\"_x0000_t202\" coordsize=\"21600,21600\""
			+ " o:spt=\"202\" path=\"m,l,21600r21600,l21600,xe\"><v:stroke joinstyle=\"miter\"/>"
			+ "<v:path gradientshapeok=\"t\" o:connecttype=\"rect\"/></v:shapetype>";

	/** The namespaces a paragraph of textbox-inset-stroke-list's boxes needs.  @since 17.3.1 */
	private static final String BOX_NAMESPACES =
			"xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
			+ " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\""
			+ " xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\""
			+ " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
			+ " xmlns:wps=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\""
			+ " xmlns:v=\"urn:schemas-microsoft-com:vml\""
			+ " xmlns:o=\"urn:schemas-microsoft-com:office:office\""
			+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\"";

	/** textbox-inset-stroke-list's six paragraphs, as the content of a w:txbxContent.
	 *  @since 17.3.1 (CR-001 batch 50) */
	private static String insetBoxContent(Doc d, String tag, String what) throws Exception {
		List<P> ps = new ArrayList<>();
		ps.add(d.para(tag + ": " + what).noLabel().build());
		ps.add(d.para(tag + " justified. " + prose(2, 1)).noLabel().jc(JcEnumeration.BOTH).build());
		ps.add(d.para(tag + " list at w:ind left 360 hanging 360. " + prose(1, 3)).noLabel()
				.numPr(30, 0).build());
		ps.add(d.para(tag + " list at w:ind left 720 hanging 360. " + prose(1, 4)).noLabel()
				.numPr(31, 0).build());
		ps.add(d.para(tag + " plain at w:ind left 720. " + prose(1, 5)).noLabel().indent(720, 0, 0).build());
		ps.add(d.para(tag + "-right").noLabel().jc(JcEnumeration.RIGHT).build());
		return Doc.paragraphsXml(ps);
	}

	/** A 240 x 340pt unfilled VML text box (v:shape of type 202) at (leftPt, topPt) on
	 *  the page, with the given stroke attributes and v:textbox inset (null: none, the
	 *  default 7.2pt,3.6pt,7.2pt,3.6pt).  @since 17.3.1 (CR-001 batch 50) */
	private static String vmlInsetBox(int n, int leftPt, int topPt, String strokeAttrs, String inset,
			String content) {
		return "<v:shape id=\"Text Box " + n + "\" o:spid=\"_x0000_s" + (1025 + n) + "\" type=\"#_x0000_t202\""
				+ " style=\"position:absolute;margin-left:" + leftPt + "pt;margin-top:" + topPt
				+ "pt;width:240pt;height:340pt;z-index:" + n
				+ ";mso-position-horizontal-relative:page;mso-position-vertical-relative:page\""
				+ " filled=\"f\"" + (strokeAttrs.isEmpty() ? "" : " " + strokeAttrs) + ">"
				+ "<v:textbox" + (inset == null ? "" : " inset=\"" + inset + "\"") + ">"
				+ "<w:txbxContent>" + content + "</w:txbxContent></v:textbox></v:shape>";
	}

	/** The same box as DrawingML: an anchored wps text box, page-relative, no wrap, a:ln
	 *  of lineEmu (null: a:noFill), default body insets, in mc:AlternateContent with a VML
	 *  fallback of the same stroke, as Word writes it.  @since 17.3.1 (CR-001 batch 50) */
	private static String wpsInsetBox(int n, int leftPt, int topPt, String lineEmu, String content) {
		long cx = 240 * 12700L, cy = 340 * 12700L;
		String ln = lineEmu == null ? "<a:ln><a:noFill/></a:ln>"
				: "<a:ln w=\"" + lineEmu + "\"><a:solidFill><a:srgbClr val=\"000000\"/></a:solidFill></a:ln>";
		String fallbackStroke = lineEmu == null ? "stroked=\"f\""
				: "strokeweight=\"" + (Integer.parseInt(lineEmu) / 12700.0) + "pt\"";
		return "<w:r><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing>"
				+ "<wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\""
				+ " relativeHeight=\"" + (251659264 + n) + "\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\""
				+ " allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
				+ "<wp:positionH relativeFrom=\"page\"><wp:posOffset>" + leftPt * 12700L + "</wp:posOffset></wp:positionH>"
				+ "<wp:positionV relativeFrom=\"page\"><wp:posOffset>" + topPt * 12700L + "</wp:posOffset></wp:positionV>"
				+ "<wp:extent cx=\"" + cx + "\" cy=\"" + cy + "\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>"
				+ "<wp:wrapNone/><wp:docPr id=\"" + (200 + n) + "\" name=\"Text Box " + n + "\"/><wp:cNvGraphicFramePr/>"
				+ "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\">"
				+ "<wps:wsp><wps:cNvSpPr txBox=\"1\"/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/>"
				+ "<a:ext cx=\"" + cx + "\" cy=\"" + cy + "\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>"
				+ "<a:noFill/>" + ln + "</wps:spPr><wps:txbx><w:txbxContent>" + content + "</w:txbxContent></wps:txbx>"
				+ "<wps:bodyPr rot=\"0\" vert=\"horz\" wrap=\"square\" lIns=\"91440\" tIns=\"45720\" rIns=\"91440\""
				+ " bIns=\"45720\" anchor=\"t\" anchorCtr=\"0\"><a:noAutofit/></wps:bodyPr></wps:wsp>"
				+ "</a:graphicData></a:graphic></wp:anchor></w:drawing></mc:Choice>"
				+ "<mc:Fallback><w:pict>" + vmlInsetBox(n, leftPt, topPt, fallbackStroke, null, content)
				+ "</w:pict></mc:Fallback></mc:AlternateContent></w:r>";
	}

	/** Words with no f in them, so nothing ligates in any of the probe faces: from one
	 *  letter to twenty, for justified-compression-decision's first lines.
	 *  @since 17.3.1 (CR-001 batch 50) */
	private static final String[] PLAIN_WORDS = ("a to in it is on an at by as or we he be do go no so up us my me "
			+ "the and was not but can are has had his her one two way day may say new old man men see own our "
			+ "out all any how now who its yet set put run sat sun ten top use try win yes also back been both "
			+ "came come does done down each even ever give good have here into just keep kind last left like "
			+ "line long look made make many more most much must name near need next only open over part same "
			+ "seem show side some such sure take than that them then they this time turn very want well went "
			+ "were what when will with word work year about above again along among began being below bring "
			+ "built carry cause close could count early earth event every great green group heard house large "
			+ "later learn least light might money never north order other paper place plant point power press "
			+ "quite reach right round seven shall short since small sound south space stand start state still "
			+ "story study table taken their there these thing think those three today total under until upper "
			+ "using value water where which while white whole whose world would write young another because "
			+ "between brought company country current develop example general however include instead machine "
			+ "measure natural nothing number certain central morning outside picture present problem process "
			+ "program provide question several special student support through without accommodated "
			+ "consideration characteristically typographical internationalization responsibility "
			+ "administration organization representative").split(" ");

	/** Advances already measured, by face and size, since a case measures hundreds of
	 *  words.  @since 17.3.1 */
	private static final java.util.Map<String, Double> ADVANCES = new java.util.HashMap<>();

	private static double advance(String text, String font, int halfPts) {
		return ADVANCES.computeIfAbsent(font + "|" + halfPts + "|" + text,
				key -> Doc.advancePoints(text, font, halfPts));
	}

	/** The letters a built word is made of: five wide and five narrow, no f.  @since 17.3.1 */
	private static final String BUILD_WIDE = "moneu";
	private static final String BUILD_NARROW = "iltrs";

	/**
	 * A nonsense word whose advance in font at halfPts comes as near targetPt as letters
	 * can bring it.  The counts (0 to 5) of five wide and five narrow letters are searched
	 * meet-in-the-middle, the fewer letters winning a tie within 0.002pt; the letters are
	 * then dealt round-robin so the word reads as one.  The caller states the width the
	 * word actually has.  @since 17.3.1 (CR-001 batch 50)
	 */
	private static String builtWord(double targetPt, String font, int halfPts) {
		double[] wide = new double[5], narrow = new double[5];
		for (int i = 0; i < 5; i++) {
			wide[i] = advance(BUILD_WIDE.substring(i, i + 1), font, halfPts);
			narrow[i] = advance(BUILD_NARROW.substring(i, i + 1), font, halfPts);
		}
		int combos = 7776; // 6^5
		double[] narrowSum = new double[combos];
		Integer[] order = new Integer[combos];
		for (int code = 0; code < combos; code++) {
			narrowSum[code] = sumOf(code, narrow);
			order[code] = code;
		}
		java.util.Arrays.sort(order, (x, y) -> Double.compare(narrowSum[x], narrowSum[y]));
		double[] sorted = new double[combos];
		for (int i = 0; i < combos; i++) sorted[i] = narrowSum[order[i]];
		int bestWide = 0, bestNarrow = 0, bestLetters = Integer.MAX_VALUE;
		double bestErr = Double.MAX_VALUE;
		for (int wc = 0; wc < combos; wc++) {
			double need = targetPt - sumOf(wc, wide);
			if (need < -0.5) continue;
			int at = java.util.Arrays.binarySearch(sorted, need);
			if (at < 0) at = -at - 1;
			for (int i = Math.max(0, at - 2); i <= Math.min(combos - 1, at + 2); i++) {
				int nc = order[i];
				double err = Math.abs(need - narrowSum[nc]);
				int letters = letterCount(wc) + letterCount(nc);
				if (letters == 0) continue;
				if (err < bestErr - 0.002 || (err < bestErr + 0.002 && letters < bestLetters)) {
					bestErr = Math.min(err, bestErr);
					bestWide = wc;
					bestNarrow = nc;
					bestLetters = letters;
				}
			}
		}
		int[] count = new int[10];
		for (int i = 0, w = bestWide, n = bestNarrow; i < 5; i++, w /= 6, n /= 6) {
			count[i] = w % 6;
			count[5 + i] = n % 6;
		}
		String letters = BUILD_WIDE + BUILD_NARROW;
		StringBuilder word = new StringBuilder();
		for (boolean any = true; any;) {
			any = false;
			for (int i : new int[] { 0, 5, 1, 6, 2, 7, 3, 8, 4, 9 }) { // m i o l n t e r u s
				if (count[i] > 0) {
					word.append(letters.charAt(i));
					count[i]--;
					any = true;
				}
			}
		}
		return word.toString();
	}

	private static double sumOf(int code, double[] widths) {
		double sum = 0;
		for (int i = 0; i < 5; i++, code /= 6) sum += (code % 6) * widths[i];
		return sum;
	}

	private static int letterCount(int code) {
		int n = 0;
		for (int i = 0; i < 5; i++, code /= 6) n += code % 6;
		return n;
	}

	/** A case's per cent as its id gives it: two digits where it is whole (as before 17.3.9), else one decimal. */
	private static String pct(double v) {
		return v == Math.rint(v) ? String.format("%02d", (int) v) : String.format(java.util.Locale.ROOT, "%04.1f", v);
	}

	/**
	 * One justified-compression-decision case, added to d: a marker line stating it, and
	 * a two-line w:jc="both" paragraph in font at 12pt whose first line has k spaces and
	 * whose next word needs every one of k + 1 spaces compressed by c per cent of the
	 * face's own space to come up, where leaving it stretches the k spaces by s per cent.
	 *
	 * <p>c depends only on k, s and the next word's advance - c = 1 - (k(1 + s) x space -
	 * next) / ((k + 1) x space) - and Liberation Sans and Serif draw letters on a grid of
	 * 1/18 em, so a built word cannot land anywhere.  k is therefore chosen from a window
	 * round the value that makes the next word about three spaces wide (6 to 36), as the
	 * one whose buildable next word comes nearest; kGiven fixes it.  The first line is
	 * then built about a point short, and the paragraph's w:ind w:right (in twips) takes
	 * up the rest, so that s is what was asked to a twentieth of a point.  labelled puts
	 * the paragraph in list 40 (w:ind left 567 hanging 567), so its first line's measure
	 * is what is left after the tab: 468 - 28.35pt.  @since 17.3.1 (CR-001 batch 50)
	 */
	private static void compressionCase(Doc d, String series, String font, int cPct, int sPct, Integer kGiven,
			boolean labelled) throws Exception {
		compressionCase(d, d::add, series, font, cPct, sPct, kGiven, labelled);
	}

	/** As above, with the marker and the case's paragraph handed to sink (a table cell's content, say)
	 *  rather than added to the body.  @since 17.3.1 (CR-001 batch 52) */
	private static void compressionCase(Doc d, java.util.function.Consumer<P> sink, String series, String font,
			int cPct, int sPct, Integer kGiven, boolean labelled) throws Exception {
		compressionCase(d, sink, series, font, font, cPct, sPct, kGiven, labelled);
	}

	/** As above, measured in font and written in docxFont: a face this host lacks, with font's advances
	 *  (Courier New, built with Liberation Mono's).  @since 17.3.9 */
	private static void compressionCase(Doc d, java.util.function.Consumer<P> sink, String series, String font,
			String docxFont, int cPct, int sPct, Integer kGiven, boolean labelled) throws Exception {
		compressionCase(d, sink, series, font, docxFont, cPct, sPct, 24, kGiven, labelled);
	}

	/** As above, at halfPts and with c and s in fractions of a per cent: justified-compression-floor's cases
	 *  (24.25% in 11pt Times New Roman, say).  @since 17.3.9 */
	private static void compressionCase(Doc d, java.util.function.Consumer<P> sink, String series, String font,
			String docxFont, double cPct, double sPct, int halfPts, Integer kGiven, boolean labelled)
			throws Exception {
		double c = cPct / 100.0, s = sPct / 100.0;
		double measure = labelled ? 468.0 - 567 / 20.0 : 468.0;
		double space = advance(" ", font, halfPts);
		int k0 = Math.max(6, Math.min(36, (int) Math.round((3.5 + 1 - c) / (s + c))));
		int k = -1;
		String next = null;
		double bestErr = Double.MAX_VALUE;
		// the narrowest word a first line can be made of: a monospaced face's space is as wide as a letter,
		// so a line of many spaces cannot be built in it (17.3.9: Courier New)
		double narrowest = Double.MAX_VALUE;
		for (String w : PLAIN_WORDS) if (w.indexOf('f') < 0) narrowest = Math.min(narrowest, advance(w, font, halfPts));
		// the window round k0; where nothing in it can be built (a monospaced face), every k from 6 to 36
		for (int pass = 0; pass < 2 && k < 0; pass++) {
			boolean window = pass == 0;
			if (!window && kGiven != null) break;
			for (int kk = kGiven != null ? kGiven : (window ? Math.max(6, k0 - 4) : 6);
					kk <= (kGiven != null ? kGiven : (window ? Math.min(36, k0 + 4) : 36)); kk++) {
				double target = kk * space * (1 + s) - (kk + 1) * space * (1 - c);
				if (target < 1.6 * space) continue;
				if (measure - kk * space * (1 + s) - 1.0 < (kk + 1) * narrowest) continue;
				String word = builtWord(target, font, halfPts);
				// in c, plus a little for straying from k0, so a tie goes to the nearer k
				double err = Math.abs(advance(word, font, halfPts) - target) / ((kk + 1) * space)
						+ 0.0001 * Math.abs(kk - k0);
				if (err < bestErr) {
					bestErr = err;
					k = kk;
					next = word;
				}
			}
		}
		if (k < 0) {
			throw new IllegalStateException(series + " c" + cPct + " s" + sPct + ": no k gives a next word");
		}
		// the first line: k + 1 words, the last of them built, about a point short of the
		// glyph width that gives s; a word may repeat, the less used much preferred
		String line = null;
		double glyphs = 0;
		for (double shortBy = 1.0; line == null || measure - glyphs - k * space * (1 + s) < 0; shortBy += 1.0) {
			if (shortBy > 20) {
				throw new IllegalStateException(series + " c" + cPct + " s" + sPct + " k" + k
						+ ": no first line under " + (measure - k * space * (1 + s)) + "pt; last " + glyphs
						+ " \"" + line + "\"");
			}
			double g = measure - k * space * (1 + s) - shortBy;
			java.util.Map<String, Integer> uses = new java.util.HashMap<>();
			StringBuilder sb = new StringBuilder();
			double sum = 0;
			for (int i = 0; i < k; i++) {
				double ideal = (g - sum) / (k + 1 - i);
				String best = null;
				double bestScore = Double.MAX_VALUE;
				for (String w : PLAIN_WORDS) {
					if (w.indexOf('f') >= 0) continue;
					// a repeat costs 5% of the wanted width: variety among long words, while a line
				// of k = 36 still gets the two-letter words it needs
				double score = Math.abs(advance(w, font, halfPts) - ideal) + 0.05 * ideal * uses.getOrDefault(w, 0);
					if (score < bestScore) {
						bestScore = score;
						best = w;
					}
				}
				uses.merge(best, 1, Integer::sum);
				sum += advance(best, font, halfPts);
				sb.append(i == 0 ? "" : " ").append(best);
			}
			sb.append(' ').append(builtWord(g - sum, font, halfPts));
			line = sb.toString();
			glyphs = Doc.advancePoints(line, font, halfPts) - k * space;
		}
		int rightTw = (int) Math.round((measure - glyphs - k * space * (1 + s)) * 20);
		double m = measure - rightTw / 20.0;
		double nextWidth = Doc.advancePoints(next, font, halfPts);
		double sBuilt = (m - glyphs) / (k * space) - 1;
		double cBuilt = 1 - (m - glyphs - nextWidth) / ((k + 1) * space);
		String id = series + "-c" + pct(cPct) + "-s" + pct(sPct) + (kGiven != null ? "-k" + k : "")
				+ (halfPts != 24 ? "-" + (halfPts / 2.0 == halfPts / 2 ? String.valueOf(halfPts / 2) : String.valueOf(halfPts / 2.0)) + "pt" : "");
		P marker = d.para(String.format(java.util.Locale.ROOT, "case %s, %s%s: k %d, next \"%s\" %.2fpt, "
				+ "c %.1f%%, s %.1f%%, w:ind right %d", id, docxFont, labelled ? " numbered" : "", k, next,
				nextWidth, 100 * cBuilt, 100 * sBuilt, rightTw))
				.noLabel().font(SANS, 16).before(120).build();
		sink.accept(marker);
		Doc.Para p = d.para(line + " " + next + " " + JUST_TAIL).noLabel().font(docxFont, halfPts)
				.jc(JcEnumeration.BOTH).suppressAutoHyphens();
		if (labelled) p.numPr(40, 0).indent(567, 0, 567);
		P built = p.build();
		if (built.getPPr().getInd() == null) built.getPPr().setInd(F.createPPrBaseInd());
		built.getPPr().getInd().setRight(BigInteger.valueOf(rightTw));
		sink.accept(built);
	}

	// ---------------------------------------------------------------- CR-001 batch 51 helpers

	/** One table-keeps document, at one compatibility mode.  @since 17.3.1 (CR-001 batch 51) */
	private static Probe tableKeepsProbe(int mode) {
		return new Probe("table-keeps-compat" + mode,
				"w:keepNext in table cells at mode " + mode + ": table-row-keepnext's R1 (every "
				+ "paragraph of rows one and two), R2 (the first cell's only) and R5 (every row, a "
				+ "paragraph after) as K1, K2, K5; then 7396's P5a, 30 exact 30pt rows each "
				+ "w:cantSplit with the first cell keepNext, started two thirds down a page (K7), "
				+ "without cantSplit (K8) and without keepNext (K9).  Read which page each row's "
				+ "tag lands on", () -> {
			Doc d = Doc.create(mode);
			String[] ids = { "K1", "K2", "K5" };
			String[] what = { "K1: keepNext on every paragraph of rows one and two.",
					"K2: keepNext on the first cell's paragraph only, rows one and two.",
					"K5: keepNext on every paragraph of every row; a paragraph follows." };
			// as table-row-keepnext: 32 filler rows of 20pt leave room for one 30pt row (K5: 29
			// leave room for the three rows but not the line after them)
			int[] fillerRows = { 32, 32, 29 };
			for (int c = 0; c < ids.length; c++) {
				if (c > 0) d.pageBreak();
				d.para(what[c]).after(240).add();
				Doc.Table filler = new Doc.Table(4500, 4500);
				for (int i = 0; i < fillerRows[c]; i++) {
					filler.rowOf(400, org.docx4j.wml.STHeightRule.EXACT,
							filler.cell(ids[c] + " filler " + (i + 1), SERIF, 24, 1, 4500),
							filler.cell("value " + (i + 1), SERIF, 24, 1, 4500));
				}
				d.add(filler.build());
				Doc.Table t = new Doc.Table(4500, 4500);
				for (int r = 1; r <= 3; r++) {
					boolean keepRow = r < 3 || c == 2;
					boolean first = keepRow, last = keepRow && c != 1;
					t.rowOf(600, org.docx4j.wml.STHeightRule.EXACT,
							t.cellOf(4500, null, (first ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text(ids[c] + " row " + r + " cell one").build()),
							t.cellOf(4500, null, (last ? d.para().noLabel().keepNext() : d.para().noLabel())
									.text(ids[c] + " row " + r + " cell two").build()));
				}
				d.add(t.build());
				d.para(ids[c] + " after the table. " + prose(1, c + 1)).after(0).add();
			}
			// P5a: 20 exact 24pt fillers (480pt of the 697.9pt body), then 30 rows of 30pt
			for (String v : new String[] { "K7", "K8", "K9" }) {
				d.pageBreak();
				for (int i = 1; i <= 20; i++) {
					d.para(v + " filler " + i).noLabel().line(480, STLineSpacingRule.EXACT).add();
				}
				Doc.Table t = new Doc.Table(4500, 4500);
				for (int r = 1; r <= 30; r++) {
					String tag = v + " r" + String.format("%02d", r);
					Doc.Para first = d.para().noLabel().text(tag);
					if (!"K9".equals(v)) first.keepNext();
					t.rowOf(600, org.docx4j.wml.STHeightRule.EXACT, t.cellOf(4500, null, first.build()),
							t.cellOf(4500, null, d.para().noLabel().text(tag + " second cell").build()));
				}
				Tbl tbl = t.build();
				if (!"K8".equals(v)) cantSplitEveryRow(tbl);
				d.add(tbl);
				d.para(v + " after the table. " + prose(1, 3)).add();
			}
			return d.pkg();
		});
	}

	/** One keep-chain-overlong document, at one compatibility mode.  @since 17.3.1 */
	private static Probe keepChainProbe(int mode) {
		return new Probe("keep-chain-overlong-compat" + mode,
				"chains of w:keepNext paragraphs (three sentences each, the last without "
				+ "keepNext) of about half a page (C05), one and a half (C15) and two and a half "
				+ "(C25), started two thirds down a page; C15 with widow control off (C15W) and "
				+ "with the keepNext on a paragraph style (C15S); mode " + mode + ".  Read where "
				+ "each chain starts and where Word breaks inside it", () -> {
			Doc d = Doc.create(mode);
			d.addParagraphStyle("KeepStyle", null, ppr -> ppr.setKeepNext(new BooleanDefaultTrue()));
			Object[][] cases = { { "C05", 7, false, false }, { "C15", 21, false, false },
					{ "C25", 35, false, false }, { "C15W", 21, true, false }, { "C15S", 21, false, true } };
			for (Object[] c : cases) {
				String tag = (String) c[0];
				int n = (Integer) c[1];
				boolean widowOff = (Boolean) c[2], viaStyle = (Boolean) c[3];
				for (int i = 1; i <= 20; i++) {
					Doc.Para f = d.para(tag + " filler " + i).noLabel().line(480, STLineSpacingRule.EXACT);
					if (i == 1) f.pageBreakBefore();
					f.add();
				}
				for (int i = 1; i <= n; i++) {
					Doc.Para p = d.para(tag + " p" + String.format("%02d", i) + ". " + prose(3, i)).noLabel();
					if (i < n) {
						if (viaStyle) p.style("KeepStyle"); else p.keepNext();
					}
					if (widowOff) p.widowControl(false);
					p.add();
				}
				d.para(tag + " after the chain. " + prose(1, n)).noLabel().add();
			}
			return d.pkg();
		});
	}

	/** One table-cellspacing-pitch document, at one compatibility mode.  @since 17.3.1 */
	private static Probe cellSpacingPitchProbe(int mode) {
		return new Probe("table-cellspacing-pitch-compat" + mode,
				"six fixed 1500-twip columns whose cells hold a left-aligned and a right-aligned "
				+ "tag, with w:tblCellSpacing 28 and 72 twips on w:tblPr only (P28, P72), on every "
				+ "w:trPr only (R28, R72) and on both (B28, B72); mode " + mode + ".  Read each "
				+ "cell's content edges: Word's column pitch and cell width", () -> {
			Doc d = Doc.create(mode);
			for (String where : new String[] { "P", "R", "B" }) {
				for (int sp : new int[] { 28, 72 }) {
					String tag = where + sp;
					d.para(tag + ": w:tblCellSpacing " + sp + " twips "
							+ ("P".equals(where) ? "on w:tblPr" : "R".equals(where) ? "on every w:trPr" : "on both"))
							.before(240).after(120).add();
					Doc.Table t = new Doc.Table(1500, 1500, 1500, 1500, 1500, 1500).fixedLayout();
					if (!"R".equals(where)) t.cellSpacing(sp);
					for (int r = 1; r <= 2; r++) {
						org.docx4j.wml.Tc[] cells = new org.docx4j.wml.Tc[6];
						for (int c = 0; c < 6; c++) {
							String cell = tag + "r" + r + "c" + (c + 1);
							cells[c] = t.cellOf(1500, null,
									d.para(cell + "L").noLabel().build(),
									d.para(cell + "R").noLabel().jc(JcEnumeration.RIGHT).build());
						}
						t.rowOf(null, null, cells);
					}
					Tbl tbl = t.build();
					if (!"P".equals(where)) {
						for (Object o : tbl.getContent()) {
							if (!(o instanceof org.docx4j.wml.Tr)) continue;
							org.docx4j.wml.Tr tr = (org.docx4j.wml.Tr) o;
							if (tr.getTrPr() == null) tr.setTrPr(F.createTrPr());
							org.docx4j.wml.TblWidth w = F.createTblWidth();
							w.setW(BigInteger.valueOf(sp));
							w.setType("dxa");
							tr.getTrPr().getCnfStyleOrDivIdOrGridBefore().add(F.createCTTrPrBaseTblCellSpacing(w));
						}
					}
					d.add(tbl);
				}
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- CR-001 batch 52 (ledger8 §5)

	/** A paragraph holding nothing but a page break, with no properties of its own (Normal's).
	 *  @since 17.3.1 (CR-001 batch 52) */
	private static P breakOnlyParagraph() {
		P p = F.createP();
		R r = F.createR();
		Br br = F.createBr();
		br.setType(STBrType.PAGE);
		r.getContent().add(br);
		p.getContent().add(r);
		return p;
	}

	/**
	 * pagebreak-paragraph-compat&lt;mode&gt; (ledger8 item 19).  Where does a break-only paragraph's mark go, and
	 * what becomes of the paragraph after the break?  In mode 15 Word keeps the mark on the page before the
	 * break (13347, 2703, 4372, 1372: 11 of the 50 mode-15 class 2 documents with break-only paragraphs miss
	 * Word's page count, against 7% without); below 15 the mark's line is thought to go to the next page
	 * (ledger7 item 6, docx4j's parked pageBreakParagraphLine), except before a table (rules §3.3).  Each case
	 * opens a page (pageBreakBefore on its first paragraph):
	 * A a paragraph, the break-only paragraph, then a paragraph with 12pt before;
	 * B the same with a one-row table after the break;
	 * C with a 16pt heading carrying pageBreakBefore after it (13347: is there a blank page?);
	 * D the page filled by 29 exact 24pt lines (1.9pt left) before the break;
	 * E 28 exact 24pt lines (25.9pt left: room for the mark's line);
	 * F the break-only paragraph as the document's last.
	 * Read: the page count; the first baseline on each case's second page; any blank page.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe pagebreakParagraphProbe(int mode) {
		return new Probe("pagebreak-paragraph-compat" + mode,
				"break-only paragraphs (w:br type=page alone, Normal's properties) at mode " + mode + ": mid-page "
				+ "followed by a paragraph with 12pt before (A), a table (B) and a pageBreakBefore heading (C); at "
				+ "a page foot with 1.9pt left (D) and 25.9pt left (E); and as the document's last paragraph (F). "
				+ "Read the page count, the first baseline on each case's second page, and any blank page", () -> {
			Doc d = Doc.create(mode);
			String[] cases = { "A", "B", "C", "D", "E" };
			for (int i = 0; i < cases.length; i++) {
				String c = cases[i];
				if ("D".equals(c) || "E".equals(c)) {
					int lines = "D".equals(c) ? 29 : 28;
					for (int k = 1; k <= lines; k++) {
						Doc.Para f = d.para(k == 1 ? c + ". " + lines + " exact 24pt lines, then a break-only paragraph"
								: c + " line " + k + " of " + lines).noLabel().font(SERIF, 24)
								.before(0).after(0).line(480, STLineSpacingRule.EXACT);
						if (k == 1) f.pageBreakBefore();
						f.add();
					}
				} else {
					Doc.Para t = d.para(c + ". A paragraph, then a break-only paragraph, then "
							+ ("A".equals(c) ? "a paragraph with 12pt before" : "B".equals(c) ? "a table"
									: "a heading with pageBreakBefore") + ". " + prose(3, i)).noLabel();
					if (i > 0) t.pageBreakBefore();
					t.add();
				}
				d.add(breakOnlyParagraph());
				if ("B".equals(c)) {
					Doc.Table t = new Doc.Table(4513, 4513);
					t.rowOf(null, null, t.cell("B cell one", SERIF, 24, 1, 4513), t.cell("B cell two", SERIF, 24, 1, 4513));
					d.add(t.build());
					d.para("B after the table. " + prose(1, i)).noLabel().add();
				} else if ("C".equals(c)) {
					Doc.Para h = d.para("C heading with pageBreakBefore").noLabel().font(SERIF, 32);
					h.pageBreakBefore();
					h.add();
					d.para("C after the heading. " + prose(1, i)).noLabel().add();
				} else {
					d.para(c + " after: 12pt before. " + prose(1, i)).noLabel().before(240).add();
				}
			}
			Doc.Para last = d.para("F. The break-only paragraph after this one is the document's last paragraph. "
					+ prose(1, 7)).noLabel();
			last.pageBreakBefore();
			last.add();
			d.add(breakOnlyParagraph());
			return d.pkg();
		});
	}

	/** A footer paragraph: the label, then a PAGE field (cached "1").  @since 17.3.1 (CR-001 batch 52) */
	private static P folioParagraph(String label) {
		P p = Doc.plainParagraph(label + " ", SANS, 18);
		org.docx4j.wml.CTSimpleField f = F.createCTSimpleField();
		f.setInstr(" PAGE ");
		f.getContent().add(Doc.run("1", SANS, 18, null));
		p.getContent().add(F.createPFldSimple(f));
		return p;
	}

	/**
	 * page-number-restart-parity (ledger8 item 21; 9539, 8695).  Does Word insert a blank page so that a
	 * restarted folio does not repeat the parity of the one before it, and how does an oddPage or evenPage
	 * section read a restarted folio?  On 9539 (mode 14, evenAndOddHeaders) Word puts a wholly blank page
	 * before each of two sections restarting at 7 after an odd folio; docx4j none.  On 8695 an oddPage section
	 * restarting at 3 gets no blank page in Word, one in docx4j (end-on-even).  Eight sections of one page:
	 * S1 from 1; then nextPage at 7, nextPage at 7 again, nextPage at 8, oddPage at 3, oddPage at 4, evenPage
	 * at 5, evenPage at 6.  The footer prints the folio; the -eo variant has evenAndOddHeaders, with odd and
	 * even footers.  Read: the page count, each page's footer, and which pages are blank.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe folioParityProbe(boolean evenOdd) {
		return new Probe("page-number-restart-parity" + (evenOdd ? "-eo" : ""),
				"eight one-page sections, mode 14" + (evenOdd ? ", w:evenAndOddHeaders with odd and even footers" : "")
				+ ": S1 from folio 1, then nextPage sections restarting at 7, 7 and 8, oddPage at 3 and 4, evenPage "
				+ "at 5 and 6; the footer prints the folio.  Read the page count, the footers and the blank pages",
				() -> {
			Doc d = Doc.create(14);
			if (evenOdd) {
				d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph("odd footer, folio")));
				d.addFooter(org.docx4j.wml.HdrFtrRef.EVEN, java.util.List.of(folioParagraph("even footer, folio")));
			} else {
				d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph("footer, folio")));
			}
			String[] types = { null, "nextPage", "nextPage", "nextPage", "oddPage", "oddPage", "evenPage", "evenPage" };
			int[] starts = { 0, 7, 7, 8, 3, 4, 5, 6 };
			for (int i = 0; i < types.length; i++) {
				d.para("S" + (i + 1) + ": " + (types[i] == null ? "the first section, folios from 1"
						: "a " + types[i] + " section, w:pgNumType start " + starts[i]) + ". " + prose(2, i))
						.noLabel().add();
				if (i + 1 < types.length) {
					d.endSection(types[i + 1]);
					d.sectPr().setPgNumType(null);
					d.pageNumberStart(starts[i + 1]);
				}
			}
			return d.pkg();
		});
	}

	/**
	 * section-break-page-size-change (ledger8 item 21; 9539 p2).  A paragraph ending in a page break, an empty
	 * paragraph closing its section, and a continuous section of another page size after it: Word gives the
	 * size change its new page and the break none of its own; docx4j gives both (+1 page on 9539).  C1 that
	 * shape (A4 portrait, then continuous A4 landscape); C2 the control with no size change (continuous, A4
	 * portrait again); C3 a nextPage section of the other size.  Read: the page count and the page each case's
	 * "after" text is on.  @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe sizeChangeBreakProbe() {
		return new Probe("section-break-page-size-change",
				"a paragraph ending in a page break, then an empty paragraph closing its section, then: a continuous "
				+ "section of another page size (C1), a continuous section of the same size (C2), a nextPage section "
				+ "of another size (C3); mode 14.  Read the page count and where each case's after-text lands", () -> {
			Doc d = Doc.create(14);
			String[] cases = { "C1", "C2", "C3" };
			String[] next = { "continuous", "continuous", "nextPage" };
			boolean[] landscapeAfter = { true, false, true };
			boolean landscape = false;
			for (int i = 0; i < cases.length; i++) {
				P p = d.para(cases[i] + ": this paragraph ends in a page break; its section's last paragraph is empty, "
						+ "and the next section is " + next[i] + (landscapeAfter[i] != landscape ? ", of another page size"
								: ", of the same size") + ". " + prose(1, i)).noLabel().build();
				R r = F.createR();
				Br br = F.createBr();
				br.setType(STBrType.PAGE);
				r.getContent().add(br);
				p.getContent().add(r);
				d.add(p);
				d.endSection(next[i]);
				landscape = landscapeAfter[i];
				if (landscape) d.pageGeometry(16838, 11906, true, 1440, 1440, 1440, 1440);
				else d.pageGeometry(11906, 16838, false, 1440, 1440, 1440, 1440);
				d.para(cases[i] + " after: the first paragraph of the next section. " + prose(1, i + 3)).noLabel().add();
				if (i + 1 < cases.length) {
					d.endSection("nextPage");
					landscape = false;
					d.pageGeometry(11906, 16838, false, 1440, 1440, 1440, 1440);
				}
			}
			return d.pkg();
		});
	}

	/**
	 * sdt-appearance-tags (ledger8 item 2; 1277, 9775).  Word draws a content control whose w15:appearance is
	 * "tags" with its start and end tags in the page (Tahoma 8pt on 1277), and a block control's end tag takes
	 * a line of its own; docx4j draws nothing (1277: 7 pages short).  Block controls of two paragraphs with
	 * appearance tags (T1), boundingBox (T3), hidden (T4) and none (T5); inline controls in mid-line with
	 * tags and an alias (T2), tags and only a w:tag (T6), and boundingBox (T7).  A plain paragraph before and
	 * after each block.  Read: what is drawn for each tag (text, font, size, position) and the lines it takes.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe sdtTagsProbe() {
		return new Probe("sdt-appearance-tags",
				"content controls with w15:appearance tags, boundingBox, hidden and none: block controls of two "
				+ "paragraphs (T1 tags, T3 boundingBox, T4 hidden, T5 none) between plain paragraphs, and inline "
				+ "controls (T2 tags with an alias, T6 tags with only a tag, T7 boundingBox); mode 15.  Read what "
				+ "Word draws for each tag and the lines it takes", () -> {
			Doc d = Doc.create(15);
			String ns = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" "
					+ "xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\"";
			StringBuilder body = new StringBuilder();
			String[][] blocks = { { "T1", "tags", "Block control" }, { "T3", "boundingBox", "Bounding box" },
					{ "T4", "hidden", "Hidden control" }, { "T5", null, "No appearance" } };
			int id = 52001, k = 0;
			for (String[] b : blocks) {
				body.append(plainXml(b[0] + " before: a plain paragraph. " + prose(1, k++)));
				body.append("<w:sdt>").append(sdtPrXml(b[2], b[0], id++, b[1])).append("<w:sdtContent>")
						.append(plainXml(b[0] + " first paragraph inside the control. " + prose(1, k++)))
						.append(plainXml(b[0] + " second paragraph inside the control."))
						.append("</w:sdtContent></w:sdt>");
				body.append(plainXml(b[0] + " after: a plain paragraph. " + prose(1, k++)));
			}
			String[][] inlines = { { "T2", "tags", "Inline control" }, { "T6", "tags", null }, { "T7", "boundingBox", "Inline box" } };
			for (String[] b : inlines) {
				body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(b[0])
						.append(" text before an inline control </w:t></w:r><w:sdt>")
						.append(sdtPrXml(b[2], b[0], id++, b[1]))
						.append("<w:sdtContent><w:r><w:t>inline content</w:t></w:r></w:sdtContent></w:sdt>")
						.append("<w:r><w:t xml:space=\"preserve\"> and the text after it. ").append(prose(1, k++))
						.append("</w:t></w:r></w:p>");
			}
			org.docx4j.wml.Document doc = (org.docx4j.wml.Document) org.docx4j.XmlUtils.unmarshalString(
					"<w:document " + ns + "><w:body>" + body + "</w:body></w:document>");
			d.para("Content controls, w15:appearance. " + prose(1)).noLabel().add();
			d.mdp().getContent().addAll(doc.getBody().getContent());
			return d.pkg();
		});
	}

	private static String plainXml(String text) {
		String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		return "<w:p><w:r><w:t xml:space=\"preserve\">" + escaped + "</w:t></w:r></w:p>";
	}

	private static String sdtPrXml(String alias, String tag, int id, String appearance) {
		return "<w:sdtPr>" + (alias == null ? "" : "<w:alias w:val=\"" + alias + "\"/>")
				+ "<w:tag w:val=\"" + tag + "\"/><w:id w:val=\"" + id + "\"/>"
				+ (appearance == null ? "" : "<w15:appearance w15:val=\"" + appearance + "\"/>") + "</w:sdtPr>";
	}

	/**
	 * table-grid-pct-autofit-compat&lt;mode&gt; (ledger8 item 1).  How wide does Word draw an autofit table whose
	 * w:tblW is a percentage?  Below mode 15 the corpora's re-saved grids are the column plus 216tw - both
	 * outer cell margins - in 24 of 28 such tables (545, 3229, slice D), and the column itself in 11 of 12 at
	 * mode 15; docx4j draws the column.  G1 5000 pct, cells auto, Word's default margins; G2 cells 2500 pct
	 * each; G3 tblCellMar left/right 0; G4 200; G5 4000 pct; G6 no borders.  Each cell holds a left-aligned
	 * and a right-aligned tag.  Read: the tags' x (the content edges) and the drawn borders.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe pctAutofitGridProbe(int mode) {
		return new Probe("table-grid-pct-autofit-compat" + mode,
				"autofit tables with w:tblW in pct at mode " + mode + ": 5000 pct with auto cells (G1), 2500 pct "
				+ "cells (G2), tblCellMar left/right 0 (G3) and 200 (G4), 4000 pct (G5), no borders (G6); each cell "
				+ "a left- and a right-aligned tag.  Read the tags' x and the drawn borders", () -> {
			Doc d = Doc.create(mode);
			Object[][] cases = {
				{ "G1", 5000, null, null, false }, { "G2", 5000, 2500, null, false }, { "G3", 5000, null, 0, false },
				{ "G4", 5000, null, 200, false }, { "G5", 4000, null, null, false }, { "G6", 5000, null, null, true } };
			for (Object[] c : cases) {
				String tag = (String) c[0];
				int pct = (Integer) c[1];
				Integer tcPct = (Integer) c[2], mar = (Integer) c[3];
				boolean noBorders = (Boolean) c[4];
				d.para(tag + ": w:tblW " + pct + " pct, autofit, cells " + (tcPct == null ? "auto" : tcPct + " pct")
						+ ", cell margins " + (mar == null ? "Word's default" : mar + "tw") + (noBorders ? ", no borders"
								: ", 0.5pt borders") + ". " + prose(1)).noLabel().before(240).after(120).add();
				Doc.Table t = new Doc.Table(4513, 4513);
				t.tableWidth(pct, "pct");
				if (mar != null) t.cellMargins(mar, 0);
				if (noBorders) t.noBorders();
				org.docx4j.wml.Tc[] cells = new org.docx4j.wml.Tc[2];
				for (int k = 0; k < 2; k++) {
					String id = tag + "c" + (k + 1);
					P right = Doc.plainParagraph(id + "R", SERIF, 24);
					org.docx4j.wml.Jc jc = F.createJc();
					jc.setVal(JcEnumeration.RIGHT);
					right.getPPr().setJc(jc);
					org.docx4j.wml.Tc tc = t.cellOf(Doc.plainParagraph(id + "L", SERIF, 24), right);
					if (tcPct != null) {
						org.docx4j.wml.TblWidth w = F.createTblWidth();
						w.setW(BigInteger.valueOf(tcPct));
						w.setType("pct");
						tc.getTcPr().setTcW(w);
					}
					cells[k] = tc;
				}
				t.rowOf(null, null, cells);
				d.add(t.build());
			}
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		});
	}

	/** A table or cell border of the given style, eighthsOfPoint wide, or w:val="nil" where 0.  @since 17.3.3 */
	private static org.docx4j.wml.CTBorder tableBorder(org.docx4j.wml.STBorder val, int eighthsOfPoint) {
		org.docx4j.wml.CTBorder b = cellBorder(eighthsOfPoint);
		if (eighthsOfPoint > 0) b.setVal(val);
		return b;
	}

	/** A border for a w:tcBorders side: single, eighthsOfPoint wide, or w:val="nil" where 0. */
	private static org.docx4j.wml.CTBorder cellBorder(int eighthsOfPoint) {
		org.docx4j.wml.CTBorder b = F.createCTBorder();
		if (eighthsOfPoint <= 0) {
			b.setVal(org.docx4j.wml.STBorder.NIL);
		} else {
			b.setVal(org.docx4j.wml.STBorder.SINGLE);
			b.setSz(BigInteger.valueOf(eighthsOfPoint));
			b.setSpace(BigInteger.ZERO);
			b.setColor("000000");
		}
		return b;
	}

	/**
	 * table-cell-measure-neighbour (ledger8 §2, item 7; 13743).  What measure does Word give a cell's text when
	 * the border between it and its neighbour is collapsed?  docx4j gives back a cell's own borders; FOP also
	 * charges half of a neighbour's collapsed border, so 13743's cells are 0.48pt narrow (64 lines).  Two fixed
	 * 4513tw columns, Word's default margins: N1 the left cell has a 1pt right border, the right cell a nil left
	 * one; N2 the reverse (the right cell's own 1pt left border); N3 both 1pt; N4 no borders; N5 0.5pt all round
	 * (table borders).  In the right cell, six paragraphs whose first line's natural width is the nominal measure
	 * (225.65 - 10.8 = 214.85pt) plus 0.72, 0.48, 0.24 less and 0.24, 0.48, 0.72 more, the difference set by a
	 * right indent; each marker states it.  Read: which first lines keep their last word.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe cellNeighbourBorderProbe() {
		return new Probe("table-cell-measure-neighbour",
				"two fixed 4513tw columns with collapsed borders: the left cell's 1pt right border against a nil "
				+ "left one (N1), the reverse (N2), both 1pt (N3), none (N4), 0.5pt all round (N5); the right "
				+ "cell's lines are its nominal measure (214.85pt) +/- 0.24, 0.48, 0.72pt wide.  Read which lines "
				+ "keep their last word", () -> {
			Doc d = Doc.create(15);
			final String font = SERIF;
			final int halfPts = 24;
			final double nominal = 4513 / 20.0 - 2 * 5.4;
			double[] deltas = { -0.72, -0.48, -0.24, 0.24, 0.48, 0.72 };
			int[][] borders = { { 8, 0 }, { 0, 8 }, { 8, 8 }, { 0, 0 }, { -1, -1 } }; // left cell's right, right cell's left; -1: table 0.5pt
			String[] tags = { "N1", "N2", "N3", "N4", "N5" };
			String[] words = longProse(6, 3).split(" ");
			for (int t = 0; t < tags.length; t++) {
				d.para(tags[t] + ": " + (borders[t][0] < 0 ? "0.5pt table borders all round"
						: "left cell's right border " + (borders[t][0] / 8.0) + "pt, right cell's left border "
								+ (borders[t][1] / 8.0) + "pt") + ". " + prose(1, t)).noLabel().before(240).after(120).add();
				Doc.Table tb = new Doc.Table(4513, 4513).fixedLayout();
				if (borders[t][0] >= 0) tb.noBorders();
				java.util.List<P> right = new java.util.ArrayList<>();
				int w = t * 7;
				for (double delta : deltas) {
					StringBuilder line = new StringBuilder(tags[t] + (delta > 0 ? "+" : "") + delta);
					while (Doc.advancePoints(line + " " + words[w % words.length], font, halfPts) < nominal - 3.0) {
						line.append(' ').append(words[w++ % words.length]);
					}
					double natural = Doc.advancePoints(line.toString(), font, halfPts);
					int rightTw = (int) Math.round((nominal - (natural - delta)) * 20);
					right.add(Doc.plainParagraph(String.format(java.util.Locale.ROOT, "%s %+.2f: natural %.2f, ind right %d",
							tags[t], delta, natural, rightTw), SANS, 14));
					P p = Doc.plainParagraph(line + " " + words[w % words.length] + " " + words[(w + 1) % words.length]
							+ " " + words[(w + 2) % words.length], font, halfPts);
					w += 3;
					if (p.getPPr().getInd() == null) p.getPPr().setInd(F.createPPrBaseInd());
					p.getPPr().getInd().setRight(BigInteger.valueOf(rightTw));
					right.add(p);
				}
				org.docx4j.wml.Tc a = tb.cellOf(4513, null, Doc.plainParagraph(tags[t] + " left cell", SERIF, 24));
				org.docx4j.wml.Tc b = tb.cellOf(4513, null, right.toArray(new P[0]));
				if (borders[t][0] >= 0) {
					org.docx4j.wml.TcPrInner.TcBorders ab = F.createTcPrInnerTcBorders();
					ab.setRight(cellBorder(borders[t][0]));
					a.getTcPr().setTcBorders(ab);
					org.docx4j.wml.TcPrInner.TcBorders bb = F.createTcPrInnerTcBorders();
					bb.setLeft(cellBorder(borders[t][1]));
					b.getTcPr().setTcBorders(bb);
				}
				tb.rowOf(null, null, a, b);
				d.add(tb.build());
			}
			return d.pkg();
		});
	}

	/**
	 * justified-compression-cap (ledger8 §2, item 7; 11741, 1035, 3959).  Batch 50's rule is that Word
	 * compresses iff c &lt; s/2, capped at 24%.  Word took 24.4-25.0% (11741 p10 needs 24.5%), compressed on
	 * c = s/2 ties, and refused c = 16% against s = 75% in a table cell (3959).  Body cases at c 24, 25, 26%
	 * against s 80% in Liberation Serif and Sans; ties c = s/2 at (10, 20), (12, 24), (15, 30); and in a
	 * one-cell table whose measure is the page's 468pt, c 16 against s 75 and the controls c 10 against s 40
	 * and c 20 against s 80.  Each marker states the built c, s and k.  Read: did the next word come up?
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe compressionCapProbe() {
		return new Probe("justified-compression-cap",
				"justified lines built as in justified-compression-decision: c 24, 25, 26% against s 80% in "
				+ "Liberation Serif and Sans, the ties c = s/2 at 10/20, 12/24, 15/30, and in a one-cell table of "
				+ "the page's 468pt c 16/s 75, 10/40 and 20/80.  Read whether each next word came up", () -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SANS, 24);
			for (String font : new String[] { SERIF, SANS }) {
				for (int c : new int[] { 24, 25, 26 }) compressionCase(d, "cap", font, c, 80, null, false);
			}
			for (int[] cs : new int[][] { { 10, 20 }, { 12, 24 }, { 15, 30 } }) {
				compressionCase(d, "tie", SERIF, cs[0], cs[1], null, false);
			}
			d.para("In a table cell whose measure is the page's 468pt (no margins, no borders):").noLabel()
					.before(240).add();
			Doc.Table t = new Doc.Table(9360).fixedLayout().noBorders().cellMargins(0, 0);
			java.util.List<P> inCell = new java.util.ArrayList<>();
			for (int[] cs : new int[][] { { 16, 75 }, { 10, 40 }, { 20, 80 } }) {
				compressionCase(d, inCell::add, "cell", SERIF, cs[0], cs[1], null, false);
			}
			t.rowOf(null, null, t.cellOf(9360, null, inCell.toArray(new P[0])));
			d.add(t.build());
			d.para("after. " + prose(1)).before(240).add();
			return d.pkg();
		});
	}

	/**
	 * The w:compat flags of Word's WordPerfect 6.x layout options as the bench's Texas statutes carry them
	 * (041ec70002 and three more, mode 14, Courier New 12pt, justified): w:wpJustification among 36.
	 * @since 17.3.9
	 */
	private static final String[] WP_PRESET = { "useSingleBorderforContiguousCells", "wpJustification",
			"noTabHangInd", "subFontBySize", "suppressBottomSpacing", "truncateFontHeightsLikeWP6", "usePrinterMetrics",
			"wrapTrailSpaces", "footnoteLayoutLikeWW8", "shapeLayoutLikeWW8", "alignTablesRowByRow",
			"forgetLastTabAlignment", "doNotUseHTMLParagraphAutoSpacing", "layoutRawTableWidth",
			"layoutTableRowsApart", "useWord97LineBreakRules", "doNotSnapToGridInCell", "selectFldWithFirstOrLastChar",
			"doNotWrapTextWithPunct", "doNotUseEastAsianBreakRules", "useWord2002TableStyleRules",
			"useNormalStyleForList", "doNotUseIndentAsNumberingTabStop", "useAltKinsokuLineBreakRules",
			"allowSpaceOfSameStyleInTable", "doNotSuppressIndentation", "doNotAutofitConstrainedTables",
			"autofitToFirstFixedWidthCell", "underlineTabInNumList", "displayHangulFixedWidth",
			"splitPgBreakAndParaMark", "doNotVertAlignCellWithSp", "doNotBreakConstrainedForcedTable",
			"doNotVertAlignInTxbx", "useAnsiKerningPairs", "cachedColBalance" };

	/**
	 * wp-justification-&lt;variant&gt;-compat&lt;mode&gt; (17.3.9; the bench's convert_1000 cut, n623).  Four Texas
	 * statutes in Courier New 12pt at mode 14 carry Word's WordPerfect 6.x options ({@link #WP_PRESET}) and lose
	 * 1,449 lines between them, a fifth of the class 2 deficit: Word sets justified lines whose spaces must close
	 * to 0.917 of their width (041ec70002) where docx4j, which compresses no space below mode 15, leaves the last
	 * word down.  Which of the 36 flags does it - w:wpJustification is the suspect, and docx4j reads none of
	 * them - and how far does Word then go?  WordPerfect's own default limit is 60% of a space.
	 *
	 * <p>justified-compression-decision's cases (a two-line w:jc="both" paragraph whose next word needs every
	 * space compressed by c to come up, and stays down at a stretch of s) at c 3 to 50% against s 8, 16, 32 and
	 * 80%, in Courier New (built with Liberation Mono's advances, which are Courier New's: every glyph 0.6em) and
	 * Liberation Serif, US Letter with 1 inch margins (the statutes' Legal paper has the same 468pt measure),
	 * under:</p>
	 * <ul>
	 * <li>alone: w:wpJustification and no other flag;</li>
	 * <li>preset: the 36 flags, as the statutes carry them;</li>
	 * <li>preset-without: the 35 others;</li>
	 * <li>none: no flag, the control (mode 14 is taken never to compress).</li>
	 * </ul>
	 * <p>and alone at mode 15, where Word compresses anyway (c &lt; s/2, to 24.5%).  Read: did each next word
	 * come up, and at what space width?</p>
	 */
	private static Probe wpJustificationProbe(String variant, int mode) {
		String flags;
		switch (variant) {
		case "alone": flags = "w:wpJustification alone"; break;
		case "preset": flags = "the 36 w:compat flags of the WordPerfect statutes, w:wpJustification among them"; break;
		case "preset-without": flags = "the WordPerfect statutes' w:compat flags but w:wpJustification (35)"; break;
		case "none": flags = "no w:compat flag (the control)"; break;
		default: throw new IllegalArgumentException(variant);
		}
		return new Probe("wp-justification-" + variant + "-compat" + mode,
				"mode " + mode + ", " + flags + ": justified-compression-decision's two-line w:jc=\"both\" cases, "
				+ "c 3..50% against s 8, 16, 32 and 80%, in Courier New and Liberation Serif 12pt on a 468pt "
				+ "measure.  Read whether each next word came up, and the space width of its first line", () -> {
			Doc d = Doc.create(mode);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			for (String flag : WP_PRESET) {
				boolean wp = flag.equals("wpJustification");
				if (variant.equals("preset") || (variant.equals("preset-without") && !wp)
						|| (variant.equals("alone") && wp)) {
					d.compat(flag, true);
				}
			}
			d.para("wp-justification, mode " + mode + ": " + flags + ".").noLabel().font(SANS, 16).add();
			int[] cs = { 3, 6, 9, 12, 15, 18, 21, 24, 27, 30, 35, 40, 45, 50 };
			int[] ss = { 8, 16, 32, 80 };
			String[][] faces = { { "M", "Liberation Mono", "Courier New" }, { "T", SERIF, SERIF } };
			for (String[] face : faces) {
				for (int c : cs) {
					for (int s : ss) {
						compressionCase(d, d::add, face[0], face[1], face[2], c, s, null, false);
					}
				}
			}
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- ndb1 probes (17.3.9)

	/** The faces the compression floor and glyph fit run in: the name in the docx, then the face measured here
	 *  with the same nominal advances (Times New Roman and Arial carry device tables, their clones may not).
	 *  @since 17.3.9 */
	private static final String[][] FLOOR_FACES = { { "Times New Roman", SERIF }, { SERIF, SERIF },
			{ "Arial", SANS }, { SANS, SANS }, { "Calibri", CARLITO }, { CARLITO, CARLITO } };

	/**
	 * justified-compression-floor (17.3.9; ndb1 §2 #10).  How far Word compresses a justified line's spaces:
	 * the justification-crossover probes put the floor at (0.7500, 0.7586] of a space in Carlito 11pt
	 * ({@code WordLayoutCustomizer.MAX_SPACE_SHRINK}, 0.245), yet the bench cut has Word taking 24.6-25.1% in
	 * Times New Roman 12 (2ca2) and 24.5-25.2% (B r14), measured with exact advances.  Word's PDF there shows its
	 * own advances in whole 1/300-inch units (s 4.56 for 4.67, a 5.28 for 5.33): if it lays out with the face's
	 * device widths at the printer's 300 dpi, the line needs less than the exact advances say, and the floor
	 * itself may be unmoved.
	 *
	 * <p>Series F: the decision probe's cases at c 23.5 to 26.5% by 0.5 against s 80% (the ratio rule never
	 * binds), in Times New Roman, Arial and Calibri and in their clones (Liberation Serif, Liberation Sans,
	 * Carlito: the same nominal advances), at 11 and 12pt.  Series G: a paragraph of one glyph repeated, left
	 * aligned, so Word breaks it at the margin, and one of "a " repeated: how many fit on the first line reads
	 * Word's own advance for each face and size (10, 11, 12pt), against the count exact advances give, which
	 * each marker states.  Read: did each next word come up; how many glyphs on each G paragraph's first line.</p>
	 */
	private static Probe compressionFloorProbe() {
		return new Probe("justified-compression-floor",
				"justified-compression-decision's cases at c 23.5..26.5% by 0.5 against s 80%, in Times New Roman, "
				+ "Arial, Calibri and their clones at 11 and 12pt (did the next word come up?); and glyph-fit "
				+ "paragraphs (one glyph repeated, and \"a \" repeated) in the same faces at 10, 11 and 12pt: how "
				+ "many fit on the first line, against the exact-advance count each marker states", () -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			double[] cs = { 23.5, 24.0, 24.5, 25.0, 25.5, 26.0, 26.5 };
			for (int halfPts : new int[] { 22, 24 }) {
				for (String[] face : FLOOR_FACES) {
					for (double c : cs) {
						compressionCase(d, d::add, "F", face[1], face[0], c, 80, halfPts, null, false);
					}
				}
			}
			d.pageBreak();
			for (int halfPts : new int[] { 20, 22, 24 }) {
				for (String[] face : FLOOR_FACES) {
					for (String g : new String[] { "a", "e", "n", "s", "o", "a " }) {
						double adv = advance(g.trim(), face[1], halfPts);
						int fit;
						StringBuilder text = new StringBuilder();
						if (g.length() == 1) {
							fit = (int) Math.floor(468.0 / adv + 1e-9);
							for (int i = 0; i < 200; i++) text.append(g);
						} else {
							double sp = advance(" ", face[1], halfPts);
							fit = (int) Math.floor((468.0 + sp) / (adv + sp) + 1e-9);
							for (int i = 0; i < 160; i++) text.append(g);
						}
						d.para(String.format(java.util.Locale.ROOT, "case G %s %s %spt \"%s\": exact advance %.4fpt, "
								+ "exact fit %d", face[0], face[0].equals(face[1]) ? "" : "(as " + face[1] + ")",
								halfPts / 2.0 == halfPts / 2 ? String.valueOf(halfPts / 2) : String.valueOf(halfPts / 2.0),
								g, adv, fit)).noLabel().font(SANS, 16).before(120).add();
						d.para(text.toString()).noLabel().font(face[0], halfPts).add();
					}
				}
			}
			return d.pkg();
		});
	}

	/** A paragraph from its inner XML (w:pPr and runs).  @since 17.3.9 */
	private static P rawP(String inner) throws Exception {
		Object o = org.docx4j.XmlUtils.unmarshalString("<w:p " + W_NS + ">" + inner + "</w:p>",
				org.docx4j.jaxb.Context.jc, P.class);
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		return (P) o;
	}

	private static String esc(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** A run of text, with rPr's inner XML (or none). */
	private static String r(String rPr, String text) {
		return "<w:r>" + (rPr == null ? "" : "<w:rPr>" + rPr + "</w:rPr>") + "<w:t xml:space=\"preserve\">" + esc(text)
				+ "</w:t></w:r>";
	}

	/** A deleted run of text. */
	private static String rDel(String rPr, String text) {
		return "<w:r>" + (rPr == null ? "" : "<w:rPr>" + rPr + "</w:rPr>") + "<w:delText xml:space=\"preserve\">"
				+ esc(text) + "</w:delText></w:r>";
	}

	private static int revisionId = 900;

	private static String revAttrs() {
		return " w:id=\"" + (revisionId++) + "\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"";
	}

	private static String ins(String runs) {
		return "<w:ins" + revAttrs() + ">" + runs + "</w:ins>";
	}

	private static String del(String runs) {
		return "<w:del" + revAttrs() + ">" + runs + "</w:del>";
	}

	/** A complex field's five runs: begin, instruction, separate, the stored result, end; deleted, the
	 *  instruction is w:delInstrText and the result w:delText. */
	private static String field(String instr, String stored, boolean deleted) {
		String it = deleted ? "w:delInstrText" : "w:instrText";
		return fieldBegin(instr, deleted) + (deleted ? rDel(null, stored) : r(null, stored)) + fieldEnd();
	}

	private static String fieldBegin(String instr, boolean deleted) {
		String it = deleted ? "w:delInstrText" : "w:instrText";
		return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><" + it + " xml:space=\"preserve\"> " + esc(instr)
				+ " </" + it + "></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>";
	}

	private static String fieldEnd() {
		return "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>";
	}

	/** A style from its XML.  @since 17.3.9 */
	private static void rawStyle(Doc d, String xml) throws Exception {
		Object o = org.docx4j.XmlUtils.unmarshalString(xml.replaceFirst("<w:style ", "<w:style " + W_NS + " "));
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		d.pkg().getMainDocumentPart().getStyleDefinitionsPart().getJaxbElement().getStyle()
				.add((org.docx4j.wml.Style) o);
	}

	private static final String PROBE_HEAD = "<w:style w:type=\"paragraph\" w:styleId=\"ProbeHead\"><w:name w:val=\"Probe Head\"/>"
			+ "<w:pPr><w:keepNext/><w:spacing w:before=\"240\" w:after=\"120\"/></w:pPr><w:rPr><w:b/><w:sz w:val=\"28\"/></w:rPr></w:style>";

	/** A page of prose after a Probe Head heading, closing with a page break unless last. */
	private static void probePage(Doc d, String heading, String extra, boolean last) throws Exception {
		d.add(rawP("<w:pPr><w:pStyle w:val=\"ProbeHead\"/></w:pPr>" + r(null, heading)));
		if (extra != null) d.add(rawP(extra));
		for (int i = 0; i < 3; i++) d.para(prose(2, i + 1)).after(120).add();
		if (!last) d.pageBreak();
	}

	/**
	 * markup-field-in-revision (17.3.9; ndb1 §2 #1, A F1 and C 0.3).  docx4j does not find a field inside a
	 * revision, so it prints the stored result; on the bench cut Word printed the evaluated one (PAGE in w:ins
	 * on 9fb2, in w:del on ed54; PAGEREF, STYLEREF, DOCPROPERTY on rank 1).  Four pages, each opening with a
	 * Probe Head heading; every stored result is 99 or STORED, so an evaluated one shows.  Footer: PAGE plain (a),
	 * wholly in w:ins (b), wholly in w:del with w:delInstrText (c), its result run alone in w:ins (d), its begin
	 * and instruction in w:ins and the rest plain (e), NUMPAGES in w:ins (f).  Header: STYLEREF "Probe Head" plain
	 * and in w:ins.  Body page 1: PAGEREF to a bookmark on page 3 plain, in w:ins, in w:del; DOCPROPERTY of a
	 * custom property (stored STORED, value LIVE) plain, in w:ins, in w:del.  Cut with markup inline.  Read each
	 * value on each page, and whether a deleted field's stored result is drawn beside its value.
	 */
	private static Probe markupFieldProbe() {
		return new Probe("markup-field-in-revision",
				"fields inside revisions (cut with markup inline): footer PAGE plain / in w:ins / in w:del / result "
				+ "run in w:ins / begin in w:ins, NUMPAGES in w:ins; header STYLEREF plain and in w:ins; PAGEREF and "
				+ "DOCPROPERTY plain, in w:ins, in w:del.  Stored results 99 or STORED.  Read each value per page",
				() -> {
			Doc d = Doc.create(15);
			revisionId = 900; // the same ids whatever was built before
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			rawStyle(d, PROBE_HEAD);
			d.pkg().addDocPropsCustomPart();
			d.pkg().getDocPropsCustomPart().setProperty("ProbeProp", "LIVE");
			String f = "<w:pPr><w:spacing w:after=\"0\"/></w:pPr>";
			d.addFooter(HdrFtrRef.DEFAULT, java.util.Arrays.asList(
					rawP(f + r(null, "a plain: ") + field("PAGE", "99", false)),
					rawP(f + r(null, "b ins: ") + ins(field("PAGE", "99", false))),
					rawP(f + r(null, "c del: ") + del(field("PAGE", "99", true))),
					rawP(f + r(null, "d result ins: ") + fieldBegin("PAGE", false) + ins(r(null, "99")) + fieldEnd()),
					rawP(f + r(null, "e begin ins: ") + ins(fieldBegin("PAGE", false)) + r(null, "99") + fieldEnd()),
					rawP(f + r(null, "f numpages ins: ") + ins(field("NUMPAGES", "99", false)))));
			d.addHeader(HdrFtrRef.DEFAULT, java.util.Arrays.asList(
					rawP(f + r(null, "h1 plain: ") + field("STYLEREF \"Probe Head\"", "STORED", false)),
					rawP(f + r(null, "h2 ins: ") + ins(field("STYLEREF \"Probe Head\"", "STORED", false)))));
			d.add(rawP("<w:pPr><w:pStyle w:val=\"ProbeHead\"/></w:pPr>" + r(null, "Chapter One")));
			d.add(rawP(r(null, "p1 pageref plain: ") + field("PAGEREF target3 \\h", "99", false)));
			d.add(rawP(r(null, "p2 pageref ins: ") + ins(field("PAGEREF target3 \\h", "99", false))));
			d.add(rawP(r(null, "p3 pageref del: ") + del(field("PAGEREF target3 \\h", "99", true))));
			d.add(rawP(r(null, "q1 docproperty plain: ") + field("DOCPROPERTY ProbeProp", "STORED", false)));
			d.add(rawP(r(null, "q2 docproperty ins: ") + ins(field("DOCPROPERTY ProbeProp", "STORED", false))));
			d.add(rawP(r(null, "q3 docproperty del: ") + del(field("DOCPROPERTY ProbeProp", "STORED", true))));
			for (int i = 0; i < 2; i++) d.para(prose(2, i + 1)).after(120).add();
			d.pageBreak();
			probePage(d, "Chapter Two", null, false);
			probePage(d, "Chapter Three", "<w:bookmarkStart w:id=\"1\" w:name=\"target3\"/>"
					+ r(null, "The bookmark target3 is here.") + "<w:bookmarkEnd w:id=\"1\"/>", false);
			probePage(d, "Chapter Four", null, true);
			return d.pkg();
		});
	}

	/**
	 * markup-break-in-revision (17.3.9; ndb1 §2 #1, C 0.2 and A M2).  A page break inside w:ins or w:del: docx4j
	 * hoists a trailing w:br to break-before only outside a revision, and inside one FOP does not break (9fb2,
	 * ed54); a line break inside w:ins costs an extra line (e8e3, ranks 21 and 36).  Cases P (page breaks): the
	 * break alone in a paragraph, at the end of a text paragraph, at its start; each in w:ins and in w:del.
	 * Cases L (line breaks): mid-paragraph in w:ins and in w:del, and plain as the control.  Each case is
	 * followed by an "after" paragraph.  Cut with markup inline.  Read the page and y of each "after", and the
	 * pitch across each line break.
	 */
	/**
	 * markup-header-alone-reduction[-compat14] (17.3.9, after gold-w8; cut with markup inline).  5fbd8a7228 is
	 * mode 14, yet Word sets its heading alone on a page, its repeated header alone on the next and the rows after it:
	 * mode 15's rule where the header and the first row fit no page (gold-w6), where the mode-14 probes (gold-w6,
	 * gold-w8) keep the header after what precedes it.  This reduces its legislation-history table, its text replaced:
	 * a 40-line header row (560pt) over w:cantSplit rows of 12, 6, 6 and 6 lines, so the header and the first row fit
	 * no page (49 lines) while the heading and the header fit one.  Six cases, each opening a page: (1) all of its
	 * table's features: w:tblW 100%, its 11 grid columns, a w:tblPrChange, the header row w:cantSplit, w:tblHeader and a
	 * w:trPrChange, its cells spanning 2, 5, 2, 1, 1; the rows w:gridBefore 1, w:gridAfter 1, w:wAfter, w:cantSplit and
	 * deleted (w:del in w:trPr, their text w:delText), cells spanning 1, 2, 2, 3, 1; the heading w:pageBreakBefore, then
	 * an empty paragraph; (2) as 1, the rows not deleted; (3) as 1, no w:tblPrChange or w:trPrChange; (4) as 1, the rows
	 * without w:gridBefore, w:gridAfter and w:wAfter; (5) as 1, a page break before the heading instead of
	 * w:pageBreakBefore; (6) none of these: a two-column table, rows neither deleted nor changed.  Modes 14 and 15.  Its
	 * compat settings (overrideTableStyleFontSizeAndJustification, enableOpenTypeFeatures, doNotFlipMirrorIndents) are
	 * not varied: Doc.create writes them at mode 14, and gold-w8's mode-14 probe, which had them, kept the header after
	 * the heading.  Read where each case's heading, header and first row fall.
	 * @since 17.3.9
	 */
	private static Probe headerAloneReductionProbe(int mode) {
		String name = "markup-header-alone-reduction" + (mode == 15 ? "" : "-compat" + mode);
		return new Probe(name, "5fbd8a7228's legislation table reduced: a heading, then a 40-line repeated header over "
				+ "kept rows the header cannot share a page with, in six variants of its features (cut with markup inline).  "
				+ "Read where each case's heading, header and first row fall", () -> {
			Doc d = Doc.create(mode);
			revisionId = 900; // the same ids whatever was built before
			String sp = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>";
			String hdrBorders = "<w:tcBorders><w:top w:val=\"single\" w:sz=\"12\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:bottom w:val=\"single\" w:sz=\"12\" w:space=\"0\" w:color=\"auto\"/></w:tcBorders>";
			String tblBorders = "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:bottom w:val=\"single\" w:sz=\"2\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/></w:tblBorders>";
			String look = "<w:tblLook w:val=\"0000\" w:firstRow=\"0\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" "
					+ "w:noHBand=\"0\" w:noVBand=\"0\"/>";
			d.para("header alone reduction, mode " + mode).noLabel().font(SANS, 16).add();
			for (int c = 1; c <= 6; c++) {
				boolean plain = c == 6, deleted = c != 2 && !plain, changes = c != 3 && !plain, skips = c != 4 && !plain;
				boolean breakBefore = c != 5;
				if (!breakBefore) d.pageBreak();
				d.add(rawP("<w:pPr>" + (breakBefore ? "<w:pageBreakBefore/>" : "")
						+ "<w:spacing w:before=\"120\" w:after=\"120\"/></w:pPr>"
						+ "<w:r><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\"/><w:b/><w:sz w:val=\"32\"/></w:rPr><w:t>case "
						+ c + " heading</w:t></w:r>"));
				d.add(rawP(""));
				StringBuilder t = new StringBuilder();
				if (plain) {
					t.append("<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>").append(BORDERS)
							.append("</w:tblPr>").append(grid(4513, 4513));
				} else {
					t.append("<w:tblPr><w:tblW w:w=\"5000\" w:type=\"pct\"/>").append(tblBorders)
							.append("<w:tblLayout w:type=\"fixed\"/>").append(look);
					if (changes) {
						t.append("<w:tblPrChange").append(revAttrs()).append("><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/>")
								.append("<w:tblInd w:w=\"113\" w:type=\"dxa\"/>").append(tblBorders)
								.append("<w:tblLayout w:type=\"fixed\"/>").append(look).append("</w:tblPr></w:tblPrChange>");
					}
					t.append("</w:tblPr>").append(grid(3033, 2664, 316, 316, 316, 316, 316, 562, 218, 236, 236));
				}
				// the header row: 40 lines in its first cell
				StringBuilder h = new StringBuilder();
				for (int i = 1; i <= 40; i++) h.append("<w:p>").append(sp).append(txt("case " + c + " header line " + i)).append("</w:p>");
				t.append("<w:tr><w:trPr><w:cantSplit/><w:tblHeader/>");
				if (changes) {
					t.append("<w:trPrChange").append(revAttrs()).append("><w:trPr><w:gridBefore w:val=\"2\"/>")
							.append("<w:gridAfter w:val=\"0\"/><w:cantSplit/><w:tblHeader/></w:trPr></w:trPrChange>");
				}
				t.append("</w:trPr>");
				if (plain) {
					t.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>").append(h).append("</w:tc>")
							.append(tc(4513, null, txt("header B")));
				} else {
					int[][] cells = { { 1809, 2 }, { 1080, 5 }, { 1080, 2 }, { 989, 1 }, { 1122, 1 } };
					String[] words = { null, "B", "C", "D", "E" };
					for (int k = 0; k < cells.length; k++) {
						t.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(cells[k][0]).append("\" w:type=\"pct\"/>")
								.append(cells[k][1] > 1 ? "<w:gridSpan w:val=\"" + cells[k][1] + "\"/>" : "").append(hdrBorders)
								.append("</w:tcPr>");
						t.append(k == 0 ? h.toString() : "<w:p>" + sp + txt(words[k]) + "</w:p>").append("</w:tc>");
					}
				}
				t.append("</w:tr>");
				int[] lines = { 12, 6, 6, 6 };
				for (int r = 1; r <= lines.length; r++) {
					StringBuilder first = new StringBuilder();
					for (int i = 1; i <= lines[r - 1]; i++) {
						String text = "case " + c + " row " + r + " line " + i;
						first.append("<w:p>").append(sp).append(deleted ? del(rDel(null, text)) : r(null, text)).append("</w:p>");
					}
					t.append("<w:tr><w:trPr>");
					if (skips) t.append("<w:gridBefore w:val=\"1\"/><w:gridAfter w:val=\"1\"/><w:wAfter w:w=\"1331\" w:type=\"dxa\"/>");
					t.append("<w:cantSplit/>");
					if (deleted) t.append("<w:del").append(revAttrs()).append("/>");
					t.append("</w:trPr>");
					if (plain) {
						t.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>").append(first).append("</w:tc>")
								.append(tc(4513, null, txt("r" + r)));
					} else {
						int[][] cells = skips ? new int[][] { { 1838, 1 }, { 992, 2 }, { 993, 2 }, { 1845, 3 }, { 1417, 1 } }
								: new int[][] { { 2154, 2 }, { 992, 2 }, { 993, 2 }, { 1845, 3 }, { 2748, 2 } };
						for (int k = 0; k < cells.length; k++) {
							t.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(cells[k][0]).append("\" w:type=\"dxa\"/>")
									.append(cells[k][1] > 1 ? "<w:gridSpan w:val=\"" + cells[k][1] + "\"/>" : "").append("</w:tcPr>");
							if (k == 0) t.append(first);
							else t.append("<w:p>").append(sp).append(deleted ? del(rDel(null, "x" + k)) : r(null, "x" + k)).append("</w:p>");
							t.append("</w:tc>");
						}
					}
					t.append("</w:tr>");
				}
				d.add(rawTbl(t.toString()));
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	private static Probe markupBreakProbe() {
		return new Probe("markup-break-in-revision",
				"page breaks in w:ins and w:del (alone in a paragraph, ending one, opening one) and line breaks in "
				+ "w:ins, w:del and plain (cut with markup inline).  Read where each case's \"after\" paragraph "
				+ "lands and the pitch across each line break", () -> {
			Doc d = Doc.create(15);
			revisionId = 900; // the same ids whatever was built before
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			String pb = "<w:r><w:br w:type=\"page\"/></w:r>";
			String lb = "<w:r><w:br/></w:r>";
			String[] kinds = { "ins", "del" };
			for (String k : kinds) {
				boolean dl = k.equals("del");
				java.util.function.Function<String, String> rev = dl ? Corpus::del : Corpus::ins;
				d.para("case P-alone-" + k + ": the next paragraph holds only a page break in w:" + k + ".").add();
				d.add(rawP(rev.apply(pb)));
				d.para("after P-alone-" + k).add();
				d.para("case P-end-" + k + ": this paragraph ends in a page break in w:" + k + ".").add();
				d.add(rawP(r(null, "P-end-" + k + " text, then the break") + rev.apply(pb)));
				d.para("after P-end-" + k).add();
				d.para("case P-start-" + k + ": the next paragraph opens with a page break in w:" + k + ".").add();
				d.add(rawP(rev.apply(pb) + r(null, "P-start-" + k + " text after the break")));
				d.para("after P-start-" + k).add();
			}
			for (String k : new String[] { "plain", "ins", "del" }) {
				String br = k.equals("plain") ? lb : k.equals("ins") ? ins(lb) : del(lb);
				d.para("case L-" + k + ": a line break, " + k + ", between two short lines.").before(240).add();
				d.add(rawP(r(null, "L-" + k + " first line") + br + r(null, "L-" + k + " second line")));
				d.para("after L-" + k).add();
			}
			return d.pkg();
		});
	}

	/**
	 * markup-tab-leaf (17.3.9; ndb1 §2 #1, A T1).  A tab inside a revision is outside
	 * {@code XsltCommonFunctions.collectLeaves}, which descends runs, inline content controls and
	 * ContentAccessors and not w:ins/w:del (rank 1's contents: 101 lines).  A contents-shaped paragraph
	 * ({@code 1.2<tab>Title<tab>12}, a left tab at 720 and a right dot-leader tab at 9350, w:ind left 720
	 * hanging 720) with: no revision (T0); every run in w:ins (T1); the first tab alone in w:ins (T2); the second
	 * alone (T3); every run in w:del (T4); the number deleted and the rest plain (T5); every run moved to, from a
	 * moved-from paragraph above (T6).  Cut with markup inline.  Read the x of the title and of the page number,
	 * and where the leader runs.
	 */
	private static Probe markupTabProbe() {
		return new Probe("markup-tab-leaf",
				"a contents-shaped paragraph (left tab 720, right dot-leader tab 9350, hanging 720) plain, all in "
				+ "w:ins, one tab in w:ins, all in w:del, the number deleted, all moved (cut with markup inline).  "
				+ "Read the title's and the page number's x and the leader", () -> {
			Doc d = Doc.create(15);
			revisionId = 900; // the same ids whatever was built before
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			String pPr = "<w:pPr><w:tabs><w:tab w:val=\"left\" w:pos=\"720\"/><w:tab w:val=\"right\" w:leader=\"dot\" "
					+ "w:pos=\"9350\"/></w:tabs><w:ind w:left=\"720\" w:hanging=\"720\"/><w:spacing w:after=\"120\"/></w:pPr>";
			String tab = "<w:r><w:tab/></w:r>";
			String dtab = "<w:r><w:tab/></w:r>";
			d.para("T0: no revision").noLabel().font(SANS, 16).add();
			d.add(rawP(pPr + r(null, "1.2") + tab + r(null, "Title of the section") + tab + r(null, "12")));
			d.para("T1: every run in w:ins").noLabel().font(SANS, 16).add();
			d.add(rawP(pPr + ins(r(null, "1.2") + tab + r(null, "Title of the section") + tab + r(null, "12"))));
			d.para("T2: the first tab alone in w:ins").noLabel().font(SANS, 16).add();
			d.add(rawP(pPr + r(null, "1.2") + ins(tab) + r(null, "Title of the section") + tab + r(null, "12")));
			d.para("T3: the second tab alone in w:ins").noLabel().font(SANS, 16).add();
			d.add(rawP(pPr + r(null, "1.2") + tab + r(null, "Title of the section") + ins(tab) + r(null, "12")));
			d.para("T4: every run in w:del").noLabel().font(SANS, 16).add();
			d.add(rawP(pPr + del(rDel(null, "1.2") + dtab + rDel(null, "Title of the section") + dtab + rDel(null, "12"))));
			d.para("T5: the number deleted, the rest plain").noLabel().font(SANS, 16).add();
			d.add(rawP(pPr + del(rDel(null, "1.2")) + tab + r(null, "Title of the section") + tab + r(null, "12")));
			d.para("T6: moved here from the paragraph above").noLabel().font(SANS, 16).add();
			int from = revisionId++, to = revisionId++;
			d.add(rawP(pPr + "<w:moveFromRangeStart" + revAttrs().replaceFirst(" w:id=\"\\d+\"", " w:id=\"" + from + "\"")
					+ " w:name=\"move1\"/><w:moveFrom" + revAttrs() + ">" + r(null, "2.4") + tab + r(null, "Moved title")
					+ tab + r(null, "14") + "</w:moveFrom><w:moveFromRangeEnd w:id=\"" + from + "\"/>"));
			d.add(rawP(pPr + "<w:moveToRangeStart" + revAttrs().replaceFirst(" w:id=\"\\d+\"", " w:id=\"" + to + "\"")
					+ " w:name=\"move1\"/><w:moveTo" + revAttrs() + ">" + r(null, "2.4") + tab + r(null, "Moved title")
					+ tab + r(null, "14") + "</w:moveTo><w:moveToRangeEnd w:id=\"" + to + "\"/>"));
			return d.pkg();
		});
	}

	/**
	 * markup-numbering-revised-compat&lt;mode&gt; (17.3.9; ndb1 §2 #1, A N1 and C 9fb2).  A moved-from numbered
	 * paragraph is counted in ours and not in Word's (rank 12; 9fb2's moved-from marks).  A seven-item list
	 * (decimal, left 720 hanging 360): N1 plain; N2 its mark deleted, text plain; N3 its mark and text deleted;
	 * N4 inserted (mark and text); N5 moved from (mark and text), moved to after N7; N6 numbered now, w:pPrChange
	 * recording it unnumbered; N7 unnumbered now, w:pPrChange recording it numbered; then the moved-to N5.  Cut
	 * with markup inline.  Read every label.
	 */
	private static Probe markupNumberingProbe(int mode) {
		return new Probe("markup-numbering-revised-compat" + mode,
				"a decimal list with items whose marks are deleted, inserted, moved from and to, and numbered or "
				+ "unnumbered by w:pPrChange (cut with markup inline), mode " + mode + ".  Read every label", () -> {
			Doc d = Doc.create(mode);
			revisionId = 900; // the same ids whatever was built before
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			d.numberingXml("<w:abstractNum w:abstractNumId=\"41\"><w:multiLevelType w:val=\"hybridMultilevel\"/>"
					+ Doc.decimalLevel(0, null, 720, 360) + "</w:abstractNum>" + num(41, 41));
			String numPr = "<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"41\"/></w:numPr>";
			d.para("markup-numbering-revised, mode " + mode).noLabel().font(SANS, 16).add();
			d.add(rawP("<w:pPr>" + numPr + "</w:pPr>" + r(null, "N1 plain item")));
			d.add(rawP("<w:pPr>" + numPr + "<w:rPr><w:del" + revAttrs() + "/></w:rPr></w:pPr>" + r(null, "N2 mark deleted, text plain")));
			d.add(rawP("<w:pPr>" + numPr + "<w:rPr><w:del" + revAttrs() + "/></w:rPr></w:pPr>" + del(rDel(null, "N3 mark and text deleted"))));
			d.add(rawP("<w:pPr>" + numPr + "<w:rPr><w:ins" + revAttrs() + "/></w:rPr></w:pPr>" + ins(r(null, "N4 inserted"))));
			int from = revisionId++, to = revisionId++;
			d.add(rawP("<w:pPr>" + numPr + "<w:rPr><w:moveFrom" + revAttrs() + "/></w:rPr></w:pPr><w:moveFromRangeStart w:id=\""
					+ from + "\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\" w:name=\"move2\"/><w:moveFrom" + revAttrs() + ">"
					+ r(null, "N5 moved from here") + "</w:moveFrom><w:moveFromRangeEnd w:id=\"" + from + "\"/>"));
			d.add(rawP("<w:pPr>" + numPr + "<w:pPrChange" + revAttrs() + "><w:pPr/></w:pPrChange></w:pPr>"
					+ r(null, "N6 numbered now, unnumbered before")));
			d.add(rawP("<w:pPr><w:pPrChange" + revAttrs() + "><w:pPr>" + numPr + "</w:pPr></w:pPrChange></w:pPr>"
					+ r(null, "N7 unnumbered now, numbered before")));
			d.add(rawP("<w:pPr>" + numPr + "<w:rPr><w:moveTo" + revAttrs() + "/></w:rPr></w:pPr><w:moveToRangeStart w:id=\""
					+ to + "\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\" w:name=\"move2\"/><w:moveTo" + revAttrs() + ">"
					+ r(null, "N5 moved to here") + "</w:moveTo><w:moveToRangeEnd w:id=\"" + to + "\"/>"));
			d.add(rawP("<w:pPr>" + numPr + "</w:pPr>" + r(null, "N8 plain item")));
			return d.pkg();
		});
	}

	/**
	 * markup-deleted-run-props (17.3.9; ndb1 §2 #2, A M1 and C 0.1).  docx4j writes w:delText as a bare inline
	 * (colour and line-through only), so deleted text takes the paragraph's font and size, not its run's, and
	 * loses w:caps; Word sets it in the run's own properties.  In a Carlito 12pt paragraph, each run once plain
	 * and once deleted: Liberation Serif bold (D1), 16pt (D2), w:caps (D3), w:smallCaps (D4), "office final"
	 * for ligatures (D5); then a paragraph wholly deleted, mark and runs, the runs in Liberation Serif and the
	 * mark in Liberation Sans (D6), and the same with the mark in Liberation Serif (D7).  Cut with markup inline.
	 * Read the face, size, case and ligatures of each run, and the line pitch of D6 and D7.
	 */
	private static Probe markupDeletedPropsProbe() {
		return new Probe("markup-deleted-run-props",
				"runs with their own face, size, caps, small caps, plain and deleted, in a Carlito paragraph; "
				+ "paragraphs wholly deleted with the mark in another face (cut with markup inline).  Read the face, "
				+ "size and case of each deleted run", () -> {
			Doc d = Doc.create(15);
			revisionId = 900; // the same ids whatever was built before
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(CARLITO, 24);
			String serifB = "<w:rFonts w:ascii=\"" + SERIF + "\" w:hAnsi=\"" + SERIF + "\"/><w:b/>";
			String[][] cases = { { "D1", serifB, "Serif bold run" }, { "D2", "<w:sz w:val=\"32\"/>", "sixteen point run" },
					{ "D3", "<w:caps/>", "caps run" }, { "D4", "<w:smallCaps/>", "small caps run" },
					{ "D5", null, "office final fluffy" } };
			for (String[] c : cases) {
				d.add(rawP(r(null, c[0] + ": plain ") + r(c[1], c[2]) + r(null, " deleted ") + del(rDel(c[1], c[2]))
						+ r(null, " end.")));
			}
			String serif = "<w:rFonts w:ascii=\"" + SERIF + "\" w:hAnsi=\"" + SERIF + "\"/>";
			String sans = "<w:rFonts w:ascii=\"" + SANS + "\" w:hAnsi=\"" + SANS + "\"/>";
			d.para("D6: the next paragraph is wholly deleted, its runs in Liberation Serif, its mark in Liberation Sans 20pt")
					.noLabel().font(SANS, 16).before(240).add();
			d.add(rawP("<w:pPr><w:rPr>" + sans + "<w:sz w:val=\"40\"/><w:del" + revAttrs() + "/></w:rPr></w:pPr>"
					+ del(rDel(serif, "D6 deleted paragraph, runs in Liberation Serif twelve point, which wraps onto a "
							+ "second line so that its pitch can be read off the page as well as its face."))));
			d.para("D7: the same with the mark in Liberation Serif 12pt").noLabel().font(SANS, 16).before(240).add();
			d.add(rawP("<w:pPr><w:rPr>" + serif + "<w:del" + revAttrs() + "/></w:rPr></w:pPr>"
					+ del(rDel(serif, "D7 deleted paragraph, runs in Liberation Serif twelve point, which wraps onto a "
							+ "second line so that its pitch can be read off the page as well as its face."))));
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * styleref-character-style (17.3.9; ndb1 §2 #5, A S1 and D F).  STYLEREF naming a character style is never
	 * evaluated by docx4j (rank 1: 198 lines; 39d62be386: 41).  A character style Probe Mark; four pages, each
	 * opening with a Probe Head heading; Probe Mark runs: two on page 1 (MarkOneA early, MarkOneB late), one on
	 * page 2 (MarkTwo), none on page 3, one at the foot of page 4 (MarkFour).  Header: STYLEREF "Probe Mark"
	 * (h1), STYLEREF "Probe Mark" \l (h2), STYLEREF "Probe Head" (h3, the paragraph style, the control); stored
	 * results STORED.  Read the header on each page.
	 */
	private static Probe stylerefCharacterProbe() {
		return new Probe("styleref-character-style",
				"STYLEREF in the header naming a character style (first and \\l last) and a paragraph style, over four "
				+ "pages with the character style used twice, once, never and at a page foot.  Read the header per page",
				() -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			rawStyle(d, PROBE_HEAD);
			rawStyle(d, "<w:style w:type=\"character\" w:styleId=\"ProbeMark\"><w:name w:val=\"Probe Mark\"/>"
					+ "<w:rPr><w:i/></w:rPr></w:style>");
			String f = "<w:pPr><w:spacing w:after=\"0\"/></w:pPr>";
			d.addHeader(HdrFtrRef.DEFAULT, java.util.Arrays.asList(
					rawP(f + r(null, "h1 mark: ") + field("STYLEREF \"Probe Mark\"", "STORED", false)),
					rawP(f + r(null, "h2 mark last: ") + field("STYLEREF \"Probe Mark\" \\l", "STORED", false)),
					rawP(f + r(null, "h3 head: ") + field("STYLEREF \"Probe Head\"", "STORED", false))));
			String mark = "<w:rStyle w:val=\"ProbeMark\"/>";
			d.add(rawP("<w:pPr><w:pStyle w:val=\"ProbeHead\"/></w:pPr>" + r(null, "Chapter One")));
			d.add(rawP(r(null, "Early on page one: ") + r(mark, "MarkOneA") + r(null, " and some plain text after it.")));
			for (int i = 0; i < 2; i++) d.para(prose(2, i + 1)).after(120).add();
			d.add(rawP(r(null, "Late on page one: ") + r(mark, "MarkOneB") + r(null, ".")));
			d.pageBreak();
			d.add(rawP("<w:pPr><w:pStyle w:val=\"ProbeHead\"/></w:pPr>" + r(null, "Chapter Two")));
			d.add(rawP(r(null, "On page two: ") + r(mark, "MarkTwo") + r(null, ".")));
			d.para(prose(2, 3)).after(120).add();
			d.pageBreak();
			probePage(d, "Chapter Three", null, false);
			d.add(rawP("<w:pPr><w:pStyle w:val=\"ProbeHead\"/></w:pPr>" + r(null, "Chapter Four")));
			d.para(prose(2, 4)).after(120).add();
			d.add(rawP(r(null, "At the end of page four: ") + r(mark, "MarkFour") + r(null, ".")));
			return d.pkg();
		});
	}

	/**
	 * wp-justification-capacity-compat&lt;mode&gt; (17.3.9).  wp-justification-alone-compat14 says how Word
	 * justifies under w:wpJustification below mode 15: no ratio rule, and the letters give way as well as the
	 * spaces (Courier New 12pt drawn at 6.96pt a glyph where its advance is 7.2: one 1/300-inch dot).  Its 109
	 * cases are separated, all of them, by a capacity of about 0.24pt a letter plus 0.41 to 0.47pt a space - but
	 * only Courier New set the space term, Liberation Serif never refused, and every case was 12pt.  Here each
	 * justified paragraph's first line, the next word included, is built to overflow the 468pt measure by a set
	 * amount, 6 to 36pt by 2, with 6, 12 or 24 spaces; the line without the next word falls 6pt short, so it can
	 * always be stretched instead.  Faces and sizes: Liberation Serif 10, 12 and 14pt, Courier New 10 and 12pt
	 * (built with Liberation Mono's advances) and Arial 12pt (Liberation Sans').  Each marker states the letters,
	 * spaces and overflow as built.  Read: did each next word come up?
	 * @since 17.3.9
	 */
	private static Probe wpCapacityProbe(int mode) {
		return new Probe("wp-justification-capacity-compat" + mode,
				"w:wpJustification at mode " + mode + ": justified lines whose first line with its next word overflows "
				+ "the measure by 6..36pt (step 2) with 6, 12 or 24 spaces, in Liberation Serif 10/12/14, Courier New "
				+ "10/12 and Arial 12.  Read whether each next word came up", () -> {
			Doc d = Doc.create(mode);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			d.compat("wpJustification", true);
			String[][] faces = { { SERIF, SERIF, "20" }, { SERIF, SERIF, "24" }, { SERIF, SERIF, "28" },
					{ "Courier New", "Liberation Mono", "20" }, { "Courier New", "Liberation Mono", "24" },
					{ "Arial", SANS, "24" } };
			for (String[] f : faces) {
				for (int spaces : new int[] { 6, 12, 24 }) {
					for (int ov = 6; ov <= 36; ov += 2) {
						capacityCase(d, f[0], f[1], Integer.parseInt(f[2]), spaces, ov);
					}
				}
			}
			return d.pkg();
		});
	}

	/**
	 * wp-justification-measure-compat14 (17.3.9).  wp-justification-capacity put Word's allowance under
	 * w:wpJustification at a constant 18.22 to 19.57pt of overflow on the 468pt measure, whatever the face, size,
	 * letters or spaces: a fixed amount, or about 4% of the line (18.72pt)?  The same cases in Liberation Serif 12pt
	 * with 6 and 12 spaces, overflowing by 4 to 24pt by 1, on measures of 234 and 351pt (w:ind right 4680 and 2340)
	 * and 468pt.  4% would put the threshold near 9.4 and 14.0pt there; a fixed amount, near 19pt on all three.
	 * Then, marked "last", 12-space cases at 468pt overflowing by 4 to 24pt by 2 whose next word ends the
	 * paragraph: does a last line keep its word too?  Read: did each next word come up?
	 * @since 17.3.9
	 */
	private static Probe wpMeasureProbe() {
		return new Probe("wp-justification-measure-compat14",
				"w:wpJustification at mode 14: capacity cases in Liberation Serif 12pt, 6 and 12 spaces, overflowing "
				+ "4..24pt by 1, on measures of 234, 351 and 468pt.  Read whether each next word came up", () -> {
			Doc d = Doc.create(14);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.documentDefaultRun(SERIF, 24);
			d.compat("wpJustification", true);
			for (int right : new int[] { 4680, 2340, 0 }) {
				for (int spaces : new int[] { 6, 12 }) {
					for (int ov = 4; ov <= 24; ov++) capacityCase(d, SERIF, SERIF, 24, spaces, ov, right);
				}
			}
			// the paragraph's last line: the overflowing word ends the paragraph (fop/CR-071's question (c))
			for (int ov = 4; ov <= 24; ov += 2) capacityCase(d, SERIF, SERIF, 24, 12, ov, 0, false);
			return d.pkg();
		});
	}

	/**
	 * float-empty-anchor-&lt;variant&gt; (17.3.9; the fork's §6.6 item 105, from be1fd554f4).  A text-anchored floating
	 * table in a paragraph that holds nothing else, crossing the page's foot: the fork's split re-reads the anchor
	 * from its first content box, which an empty anchor lacks, and drops or misplaces the rest (its shapes A to C).
	 * What Word does with an empty anchor is not measured: float-foot-crossing's anchors hold text.  As in its case
	 * 3: 35 exact 14pt filler lines put the anchor 504pt down the body, and a full-width table of exactly-16pt rows,
	 * tblpY 0, crosses the foot.  Variants: last (15 rows, the anchor is the document's last paragraph), next (15 rows,
	 * a paragraph and more after the anchor), kept (15 rows, a w:keepNext heading before the table, the anchor last:
	 * be1fd554f4's shape), tall (60 rows, taller than a page, the anchor last).  Read which rows fall on which page,
	 * where the empty anchor paragraph and the text after it go, and the page count.
	 * @since 17.3.9
	 */
	private static Probe floatEmptyAnchorProbe(String variant) {
		return floatEmptyAnchorProbe(variant, false);
	}

	/**
	 * As above with the anchor truly empty (bare): the paragraph-label the harness gives every paragraph ("P37") made
	 * float-empty-anchor-*'s anchor hold text, so it is not the fork's shape (§6.6 item 105 needs an anchor holding
	 * nothing but the float).  Word, labelled (gold-w2): the table split at the foot, the anchor and what follows after
	 * its last rows on the next page, the kept heading left above it.  @since 17.3.9
	 */
	private static Probe floatEmptyAnchorProbe(String variant, boolean bare) {
		return new Probe((bare ? "float-bare-anchor-" : "float-empty-anchor-") + variant,
				"a full-width text-anchored floating table (tblpY 0, exact 16pt rows) in an empty anchor paragraph 504pt "
				+ "down the body, crossing the page's foot, mode 15: " + variant + ".  Read which rows fall on which page, "
				+ "where the anchor and what follows go, and the page count", () -> {
			Doc d = Doc.create(15);
			d.para("float-empty-anchor, " + variant).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
			for (int i = 1; i <= 35; i++) {
				d.para("filler " + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
			}
			if (variant.equals("kept")) {
				d.para("Heading kept with the next").keepNext().line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
			}
			int rows = variant.equals("tall") ? 60 : 15;
			Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			for (int r = 1; r <= rows; r++) {
				t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell("row " + r, SERIF, 20, 1, 4513),
						t.cell("r" + r, SERIF, 20, 1, 4513));
			}
			d.add(t.build());
			Doc.Para anchor = d.para().line(280, STLineSpacingRule.EXACT).before(0).after(0);
			(bare ? anchor.noLabel() : anchor).add(); // the empty anchor (labelled "Pnn" unless bare)
			if (variant.equals("next")) {
				for (int i = 1; i <= 6; i++) d.para("after " + i + " " + prose(2, i)).after(160).add();
			}
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- ndb1 item 8: compare-merged tables (17.3.9)

	private static final String BORDERS = "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:bottom w:val=\"single\" w:sz=\"4\" "
			+ "w:space=\"0\" w:color=\"000000\"/><w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>"
			+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/><w:insideV w:val=\"single\" w:sz=\"4\" "
			+ "w:space=\"0\" w:color=\"000000\"/></w:tblBorders>";

	/** A table from its inner XML (tblPr, tblGrid, rows).  @since 17.3.9 */
	private static Tbl rawTbl(String inner) throws Exception {
		Object o = org.docx4j.XmlUtils.unmarshalString("<w:tbl " + W_NS + ">" + inner + "</w:tbl>");
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		return (Tbl) o;
	}

	private static String grid(int... cols) {
		StringBuilder sb = new StringBuilder("<w:tblGrid>");
		for (int c : cols) sb.append("<w:gridCol w:w=\"").append(c).append("\"/>");
		return sb.append("</w:tblGrid>").toString();
	}

	/** A cell: its tcW (0: none), any further tcPr, and one paragraph of content (a w:p's inner XML). */
	private static String tc(int w, String tcPr, String pInner) {
		return "<w:tc><w:tcPr>" + (w > 0 ? "<w:tcW w:w=\"" + w + "\" w:type=\"dxa\"/>" : "") + (tcPr == null ? "" : tcPr)
				+ "</w:tcPr><w:p>" + pInner + "</w:p></w:tc>";
	}

	private static String txt(String t) {
		return r(null, t);
	}

	/**
	 * table-fixed-conflicting-grid (17.3.9; ndb1 §2 #4, B rank 5).  A Word compare merges two tables' grids, and its
	 * fixed tables then state widths that disagree: on rank 5 Word drew deleted rows at 165.6/26.4/25.6/27.4/25.2/
	 * 85.7pt where the grid and docx4j said 49.4/56.7/49.6/56.7/49.6/200.1, and no rule tried (grid scaled to tblW,
	 * the rows' tcW, w:tblGridChange) gave Word's edges.  Fixed tables, tblW 10116, borders on: (a) a grid of three
	 * equal columns summing to tblW, the rows' tcW 2000/5000/3116; (b) a grid summing to 1.6 x tblW, tcW 3372 each;
	 * (c) four grid columns of 2529, rows with gridBefore/wBefore, gridAfter/wAfter and a gridSpan.  Read every
	 * cell's left edge.
	 */
	private static Probe conflictingGridProbe() {
		return new Probe("table-fixed-conflicting-grid",
				"fixed tables (tblW 10116) whose grid, tcW and tblW disagree: (a) grid = tblW, tcW 2000/5000/3116; (b) grid "
				+ "1.6 x tblW; (c) gridBefore/gridAfter/gridSpan rows.  Read every cell's left edge", () -> {
			Doc d = Doc.create(15);
			String tblPr = "<w:tblPr><w:tblW w:w=\"10116\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>" + BORDERS + "</w:tblPr>";
			d.para("case a: grid 3372 x 3, tcW 2000, 5000, 3116").noLabel().font(SANS, 16).add();
			StringBuilder a = new StringBuilder(tblPr + grid(3372, 3372, 3372));
			for (int r = 1; r <= 2; r++) a.append("<w:tr>").append(tc(2000, null, txt("a" + r + "1"))).append(tc(5000, null, txt("a" + r + "2")))
					.append(tc(3116, null, txt("a" + r + "3"))).append("</w:tr>");
			d.add(rawTbl(a.toString()));
			d.para("case b: grid 5396 x 3 (1.6 x tblW), tcW 3372 each").noLabel().font(SANS, 16).before(240).add();
			StringBuilder b = new StringBuilder(tblPr + grid(5396, 5396, 5396));
			for (int r = 1; r <= 2; r++) b.append("<w:tr>").append(tc(3372, null, txt("b" + r + "1"))).append(tc(3372, null, txt("b" + r + "2")))
					.append(tc(3372, null, txt("b" + r + "3"))).append("</w:tr>");
			d.add(rawTbl(b.toString()));
			d.para("case c: grid 2529 x 4; row 2 gridBefore 1 (wBefore 1000) and gridAfter 1 (wAfter 2000); row 3 a gridSpan 3")
					.noLabel().font(SANS, 16).before(240).add();
			String c = tblPr + grid(2529, 2529, 2529, 2529)
					+ "<w:tr>" + tc(2529, null, txt("c11")) + tc(2529, null, txt("c12")) + tc(2529, null, txt("c13")) + tc(2529, null, txt("c14")) + "</w:tr>"
					+ "<w:tr><w:trPr><w:gridBefore w:val=\"1\"/><w:gridAfter w:val=\"1\"/><w:wBefore w:w=\"1000\" w:type=\"dxa\"/>"
					+ "<w:wAfter w:w=\"2000\" w:type=\"dxa\"/></w:trPr>" + tc(2529, null, txt("c22")) + tc(2529, null, txt("c23")) + "</w:tr>"
					+ "<w:tr>" + tc(7587, "<w:gridSpan w:val=\"3\"/>", txt("c31")) + tc(2529, null, txt("c34")) + "</w:tr>";
			d.add(rawTbl(c));
			d.para("after").add();
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- CR-098 phase 0: touching tables (17.3.9)

	/** The variants of touching-tables-&lt;variant&gt; (CR-098 §6 phase 0), each one change from two identical
	 *  tables.  @since 17.3.9 */
	private static String[] touchingVariants() {
		return new String[] { "same", "style", "style-same", "width", "width-pct", "jc", "ind",
			"layout", "borders", "cellmar", "look", "look-styled", "spacing", "shd", "bidi", "float", "float-same", "overlap",
			"caption", "grid-shift", "grid-cols", "header", "header-style", "bookmark", "sdt", "delmark", "cell",
			"header-part", "tracked-old", "tracked-deleted",
			// gold-w19b (CR-098 §2.2's open items)
			"layout-reversed", "jc-narrow", "bandsize", "description", "header-b", "ind-autofit", "both-changed",
			"layout-from-old", "changed-inserted", "split-inserted" };
	}

	/** The touching probes' own revision ids, from 9800 in each, so that they leave {@link #revisionId} (and so the
	 *  ids of the markup probes built after them) as it was. */
	private static int touchRevisionId;

	private static String touchRevAttrs() {
		return " w:id=\"" + (touchRevisionId++) + "\" w:author=\"Probe\" w:date=\"2026-12-08T00:00:00Z\"";
	}

	/** A w:tblPrChange whose old w:tblPr is the base's with an auto width and an indent of 113 (5fbd8a7228's shape). */
	private static String touchTblPrChange() {
		return "<w:tblPrChange" + touchRevAttrs() + "><w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/>"
				+ "<w:tblInd w:w=\"113\" w:type=\"dxa\"/>" + BORDERS + "<w:tblLayout w:type=\"fixed\"/>" + TOUCH_LOOK
				+ "</w:tblPr></w:tblPrChange>";
	}

	// ---------------------------------------------------------------- fixed-table-conflicting-grid: Word's rule (17.3.9)

	/** The groups of fixed-grid-&lt;group&gt; (register cause fixed-table-conflicting-grid; CR-098 left it open).  @since 17.3.9 */
	private static String[] fixedGridGroups() {
		return new String[] { "source", "union", "rowlen", "shrink", "pct" };
	}

	/** Each group's cases: id, tblW ("9026" twips, "5000%" fiftieths of a percent, "auto"), layout, the grid, the rows
	 *  (see {@link #fixedGridTable}) and what the case asks. */
	private static String[][] fixedGridCases(String group) {
		switch (group) {
		case "source": return new String[][] {
			{ "s1", "9026", "fixed", "3009,3009,3008", "2000 3000 2000;2000 3000 2000", "tcW sum 7000 < tblW, grid = tblW" },
			{ "s2", "9026", "fixed", "3009,3009,3008", "4000 4000 4000;4000 4000 4000", "tcW sum 12000 > tblW, grid = tblW" },
			{ "s3", "9026", "fixed", "2000,3000,2000", "2000 3000 2000;2000 3000 2000", "grid = tcW = 7000 < tblW" },
			{ "s4", "9026", "fixed", "4000,4000,4000", "4000 4000 4000;4000 4000 4000", "grid = tcW = 12000 > tblW" },
			{ "s5", "9026", "fixed", "2000,3000,2000", "x x x;x x x", "no tcW, grid 7000 < tblW" },
			{ "s6", "auto", "fixed", "4000,4000,4000", "4000 4000 4000;4000 4000 4000", "tblW auto, grid = tcW = 12000 > text width" },
			{ "s7", "9026", "fixed", "3009,3009,3008", "2000 5000 2026;5000 2000 2026", "rows of tblW, edges differ, grid neither" } };
		case "union": return new String[][] {
			{ "u1", "9026", "fixed", "3000,1513,4513", "4513*2 4513;3000 6026*2", "two rows' edges, grid their union" },
			{ "u2", "9026", "fixed", "4513,4513", "4513 4513;3000 6026", "the same rows, grid the first's only, no spans" },
			{ "u3", "9026", "fixed", "4507,6,4513", "4513*2 4513;4507 4519*2", "a 6-twip sliver, grid the union" },
			{ "u4", "9026", "fixed", "4493,20,4513", "4513*2 4513;4493 4533*2", "a 20-twip sliver" },
			{ "u5", "9026", "fixed", "4456,57,4513", "4513*2 4513;4456 4570*2", "a 57-twip sliver" },
			{ "u6", "9026", "fixed", "4400,113,4513", "4513*2 4513;4400 4626*2", "a 113-twip sliver" },
			{ "u7", "9026", "fixed", "4313,200,4513", "4513*2 4513;4313 4713*2", "a 200-twip sliver" },
			{ "u8", "9026", "fixed", "4513,4513", "4513 4513;4400 4626", "113 apart, grid the first's only, no spans" },
			{ "u9", "9026", "fixed", "4513,4513", "4513 4513;4493 4533", "20 apart, grid the first's only, no spans" } };
		case "rowlen": return new String[][] {
			{ "l1", "9026", "fixed", "4513,4513,1000", "4513 4513 a1/-;4513 5513*2", "second row 1000 over tblW, grid the union" },
			{ "l2", "9026", "fixed", "4513,4513", "4513 4513;4513 5513", "second row 1000 over, grid the first's" },
			{ "l3", "9026", "fixed", "4513,4513", "4513 4513;4513 3513", "second row 1000 short, no gridAfter" },
			{ "l4", "9026", "fixed", "720,3793,720,3793,720", "4513*2 4513*2 a1/720;b1/720 4513*2 4513*2", "a row 720 in (an indented second table, as one)" },
			{ "l5", "9746", "fixed", "720,3793,720,3793,720", "4513*2 4513*2 a1/720;b1/720 4513*2 4513*2", "l4 with tblW the rows' 9746" },
			{ "l6", "9026", "fixed", "113,4400,113,4400,113", "4513*2 4513*2 a1/113;b1/113 4513*2 4513*2", "l4 at 113" },
			{ "l7", "9026", "fixed", "2529,2529,2529,2529", "2529 2529 2529 2529;2529 2529 a2/-;2529 2529 a2/1000", "gridAfter 2 without wAfter, and with wAfter 1000" },
			{ "l8", "9026", "fixed", "2529,2529,2529,2529", "2529 2529 2529 2529;b1/- 2529 2529 2529;b1/500 2529 2529 2529", "gridBefore 1 without wBefore, and with 500" },
			{ "l9", "9026", "fixed", "6,4178,4178,664", "4513*2 4513 a1/720;b1/- 4513 4513*2", "Word's own re-save of touching-tables-ind" } };
		case "shrink": return new String[][] {
			{ "h1", "9026", "fixed", "3500,3500,3500", "3500 3500 3500", "one row 10500, grid = tcW" },
			{ "h2", "9026", "fixed", "5000,5000,5000", "5000 5000 5000", "one row 15000" },
			{ "h3", "9026", "fixed", "300,4513,4513,1000", "300 4513 4513 1000", "10326 with a 300 column" },
			{ "h4", "9026", "fixed", "100,4000,4000,2000", "100 4000 4000 2000", "10100 with a 100 column" },
			{ "h5", "9026", "fixed", "100,100,100,9026", "100 100 100 9026", "9326 with three 100 columns" },
			{ "h6", "9026", "fixed", "3000,2000,1000,4000", "3000 3000*2 4000;5000*2 5000*2", "two rows of 10000, edges differ" } };
		case "pct": return new String[][] {
			{ "p1", "5000%", "autofit", "2801,1754,1381,1461,1132", "1809% 1080% 1080% 989% 1122%", "percent cells summing 121.6%, autofit (5fbd8a7228's A)" },
			{ "p2", "5000%", "fixed", "2801,1754,1381,1461,1132", "1809% 1080% 1080% 989% 1122%", "p1 fixed" },
			{ "p3", "5000%", "fixed", "2801,1754,1381,1461,1132", "1809% 1080% 1080% 989% 1122%;1838 992 993 1845 1417", "a percent row and a twips row (A's and B's)" },
			{ "p4", "5000%", "fixed", "775,775,775,775,775,775,775,775,775,775,775", "1809%*2 1080%*5 1080%*2 989% 1122%;b1/- 1838 992*2 993*2 1845*3 1417 a1/1331", "Word's re-saved spans, the grid even" },
			{ "p5", "5000%", "fixed", "3033,2664,316,316,316,316,316,562,218,236,236", "1809%*2 1080%*5 1080%*2 989% 1122%;b1/- 1838 992*2 993*2 1845*3 1417 a1/1331", "Word's re-saved spans and grid" } };
		default: throw new IllegalArgumentException(group);
		}
	}

	/**
	 * fixed-grid-&lt;group&gt; (17.3.9; register cause fixed-table-conflicting-grid, which CR-098 left open: 5fbd8a7228's
	 * joined tables, 101 pages against Word's 132, and aeb0ace263's compare-merged grids).  How Word resolves a fixed
	 * table whose w:tblGrid, w:tcW and w:tblW disagree, one thing at a time: where the widths come from (source); rows
	 * whose edges differ, slivers from 6 to 200 twips (union); rows short, long or indented by wBefore/wAfter (rowlen);
	 * a row over tblW (shrink); percentage cells over 100% beside twips rows (pct, 5fbd8a7228's shape).  Each case a
	 * captioned table, borders on.  Read Word's re-save (its resolved w:tblGrid) and the PDF's cell edges.
	 */
	private static Probe fixedGridProbe(String group) {
		return new Probe("fixed-grid-" + group,
				"fixed tables whose grid, tcW and tblW disagree (" + group + "): read the re-saved w:tblGrid and the PDF's cell "
				+ "edges", () -> {
			Doc d = Doc.create(15);
			boolean first = true;
			for (String[] c : fixedGridCases(group)) {
				d.para("case " + c[0] + ": " + c[5] + " (tblW " + c[1] + ", " + c[2] + ", grid " + c[3] + ")").noLabel()
						.font(SANS, 16).before(first ? 0 : 240).add();
				first = false;
				d.add(rawTbl(fixedGridTable(c[0], c[1], c[2], c[3], c[4])));
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * A fixed-grid case's table (inner XML).  Rows are separated by ';', cells by spaces.  A cell is a width in twips
	 * ("4513"), in fiftieths of a percent ("1809%"), or none ("x"), with a span after '*' ("4513*2").  A row may start
	 * with "b&lt;n&gt;/&lt;w&gt;" (w:gridBefore n, w:wBefore w twips, '-' for none) and end with "a&lt;n&gt;/&lt;w&gt;" (w:gridAfter).
	 */
	private static String fixedGridTable(String id, String tblW, String layout, String gridCols, String rows) {
		String w = tblW.equals("auto") ? "<w:tblW w:w=\"0\" w:type=\"auto\"/>"
				: tblW.endsWith("%") ? "<w:tblW w:w=\"" + tblW.substring(0, tblW.length() - 1) + "\" w:type=\"pct\"/>"
				: "<w:tblW w:w=\"" + tblW + "\" w:type=\"dxa\"/>";
		StringBuilder sb = new StringBuilder("<w:tblPr>").append(w).append(BORDERS)
				.append(layout.equals("fixed") ? "<w:tblLayout w:type=\"fixed\"/>" : "").append("</w:tblPr>");
		String[] g = gridCols.split(",");
		int[] cols = new int[g.length];
		for (int i = 0; i < g.length; i++) cols[i] = Integer.parseInt(g[i].trim());
		sb.append(grid(cols));
		String[] rs = rows.split(";");
		for (int r = 0; r < rs.length; r++) {
			StringBuilder trPr = new StringBuilder(), cells = new StringBuilder();
			String before = null, after = null;
			int c = 0;
			for (String t : rs[r].trim().split("\\s+")) {
				if (t.matches("b\\d+/.*")) { before = t; continue; }
				if (t.matches("a\\d+/.*")) { after = t; continue; }
				int star = t.indexOf('*');
				String width = star < 0 ? t : t.substring(0, star);
				int span = star < 0 ? 1 : Integer.parseInt(t.substring(star + 1));
				String tcW = width.equals("x") ? ""
						: width.endsWith("%") ? "<w:tcW w:w=\"" + width.substring(0, width.length() - 1) + "\" w:type=\"pct\"/>"
						: "<w:tcW w:w=\"" + width + "\" w:type=\"dxa\"/>";
				c++;
				cells.append("<w:tc><w:tcPr>").append(tcW).append(span > 1 ? "<w:gridSpan w:val=\"" + span + "\"/>" : "")
						.append("</w:tcPr><w:p>").append(txt(id + " " + (r + 1) + "." + c)).append("</w:p></w:tc>");
			}
			if (before != null) trPr.append("<w:gridBefore w:val=\"").append(before.substring(1, before.indexOf('/'))).append("\"/>");
			if (after != null) trPr.append("<w:gridAfter w:val=\"").append(after.substring(1, after.indexOf('/'))).append("\"/>");
			if (before != null && !before.endsWith("/-"))
				trPr.append("<w:wBefore w:w=\"").append(before.substring(before.indexOf('/') + 1)).append("\" w:type=\"dxa\"/>");
			if (after != null && !after.endsWith("/-"))
				trPr.append("<w:wAfter w:w=\"").append(after.substring(after.indexOf('/') + 1)).append("\" w:type=\"dxa\"/>");
			sb.append("<w:tr>").append(trPr.length() > 0 ? "<w:trPr>" + trPr + "</w:trPr>" : "").append(cells).append("</w:tr>");
		}
		return sb.toString();
	}

	// ---------------------------------------------------------------- floating tables split and chained (17.3.9)

	/** The variants of float-page-&lt;variant&gt; (CR-032 phase 5; register cause floating-table-offset-and-sides, its
	 *  probes table-floating-page-chain and -page-above-flow; CR-098's floating splits).  @since 17.3.9 */
	private static String[] floatPageVariants() {
		return new String[] { "chain2-same", "chain2-apart", "chain4-apart", "above-flow", "above-flow-tall",
			"above-flow-two", "split-text", "split-page" };
	}

	/** ec4df76243's position: page-anchored, centred in the margins, 114pt down the page. */
	private static final String FLOAT_PAGE_TBLPPR = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" "
			+ "w:vertAnchor=\"page\" w:horzAnchor=\"margin\" w:tblpXSpec=\"center\" w:tblpY=\"2280\"/>";

	private static final String FLOAT_TEXT_TBLPPR = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" "
			+ "w:vertAnchor=\"text\" w:horzAnchor=\"margin\" w:tblpXSpec=\"center\" w:tblpY=\"1\"/>";

	private static int floatRevisionId;

	/** A floating table: its name, w:tblpPr, fixed or autofit (null: neither stated), rows, and from which row (1-based;
	 *  0 none) its rows are inserted by tracked change, with a w:tblPrChange whose old layout is fixed. */
	private static String floatTbl(String name, String tblpPr, String layout, int rows, int insFrom, String tblPrChange) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>").append(tblpPr)
				.append("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>").append(BORDERS)
				.append(layout == null ? "" : "<w:tblLayout w:type=\"" + layout + "\"/>").append(TOUCH_LOOK)
				.append(tblPrChange == null ? "" : tblPrChange).append("</w:tblPr>").append(grid(4513, 4513));
		for (int r = 1; r <= rows; r++) {
			boolean ins = insFrom > 0 && r >= insFrom;
			String rev = " w:id=\"" + (floatRevisionId++) + "\" w:author=\"Probe\" w:date=\"2026-12-10T00:00:00Z\"";
			sb.append("<w:tr>").append(ins ? "<w:trPr><w:ins" + rev + "/></w:trPr>" : "");
			for (int c = 1; c <= 2; c++) {
				String t = name + " r" + r + " c" + c;
				String run = ins ? "<w:ins w:id=\"" + (floatRevisionId++) + "\" w:author=\"Probe\" w:date=\"2026-12-10T00:00:00Z\">"
						+ txt(t) + "</w:ins>" : txt(t);
				sb.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr><w:p>").append(run).append("</w:p></w:tc>");
			}
			sb.append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	/**
	 * float-page-&lt;variant&gt; (17.3.9; CR-032 phase 5, register cause floating-table-offset-and-sides, CR-098's floating
	 * splits).  Where Word puts page-anchored tables that follow one another, and a split floating table's parts:
	 * chain2-same (two adjacent at one position, one layout: Word joins them), chain2-apart (the second autofit: apart;
	 * stacked or overlapped?), chain4-apart (four, alternating layouts, the third 60 rows), above-flow (25 paragraphs,
	 * then a table whose tblpY is above where the flow has reached: this page or the next?), above-flow-tall (the same,
	 * 60 rows), above-flow-two (two apart at one position), split-text and split-page (a table with no w:tblLayout, a
	 * w:tblPrChange whose old layout is fixed and its last rows inserted, which Word splits at the inserted rows: where it
	 * puts the second part; text- and page-anchored).  Read the page and top of each table's first row, the re-save's
	 * table count, and the following text's page.
	 */
	private static Probe floatPageProbe(String v) {
		return new Probe("float-page-" + v,
				"page-anchored floating tables in a chain, above the flow, or split at inserted rows (" + v + "): read each "
				+ "table's page and top", () -> {
			Doc d = Doc.create(15);
			floatRevisionId = 9900;
			int before = v.startsWith("above-flow") ? 25 : 10;
			for (int i = 1; i <= before; i++) d.para("Before " + i + ": a line of text before the floating tables, long enough to read.").add();
			java.util.List<String> t = new java.util.ArrayList<>();
			String old = "<w:tblPrChange w:id=\"9890\" w:author=\"Probe\" w:date=\"2026-12-10T00:00:00Z\"><w:tblPr>"
					+ "<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblInd w:w=\"113\" w:type=\"dxa\"/>" + BORDERS
					+ "<w:tblLayout w:type=\"fixed\"/>" + TOUCH_LOOK + "</w:tblPr></w:tblPrChange>";
			switch (v) {
			case "chain2-same": t.add(floatTbl("A", FLOAT_PAGE_TBLPPR, "fixed", 3, 0, null)); t.add(floatTbl("B", FLOAT_PAGE_TBLPPR, "fixed", 3, 0, null)); break;
			case "chain2-apart": t.add(floatTbl("A", FLOAT_PAGE_TBLPPR, "fixed", 3, 0, null)); t.add(floatTbl("B", FLOAT_PAGE_TBLPPR, null, 3, 0, null)); break;
			case "chain4-apart":
				t.add(floatTbl("A", FLOAT_PAGE_TBLPPR, "fixed", 3, 0, null)); t.add(floatTbl("B", FLOAT_PAGE_TBLPPR, null, 3, 0, null));
				t.add(floatTbl("C", FLOAT_PAGE_TBLPPR, "fixed", 60, 0, null)); t.add(floatTbl("D", FLOAT_PAGE_TBLPPR, null, 3, 0, null));
				break;
			case "above-flow": t.add(floatTbl("A", FLOAT_PAGE_TBLPPR.replace("2280", "1440"), "fixed", 5, 0, null)); break;
			case "above-flow-tall": t.add(floatTbl("A", FLOAT_PAGE_TBLPPR.replace("2280", "1440"), "fixed", 60, 0, null)); break;
			case "above-flow-two":
				t.add(floatTbl("A", FLOAT_PAGE_TBLPPR.replace("2280", "1440"), "fixed", 5, 0, null));
				t.add(floatTbl("B", FLOAT_PAGE_TBLPPR.replace("2280", "1440"), null, 5, 0, null));
				break;
			case "split-text": t.add(floatTbl("A", FLOAT_TEXT_TBLPPR, null, 8, 5, old)); break;
			case "split-page": t.add(floatTbl("A", FLOAT_PAGE_TBLPPR, null, 8, 5, old)); break;
			default: throw new IllegalArgumentException(v);
			}
			// one after another, nothing between: touching tables
			for (String x : t) d.add(rawTbl(x.substring("<w:tbl>".length(), x.length() - "</w:tbl>".length())));
			for (int i = 1; i <= 10; i++) d.para("After " + i + ": a line of text after the floating tables, long enough to read.").add();
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- floating tables split by a compare (17.3.9)

	/** The variants of float-split-&lt;variant&gt; (CR-032 phase 6 step 3; bridge round gold-w24).  @since 17.3.9 */
	private static String[] floatSplitVariants() {
		return new String[] { "compare", "no-gridchange", "no-trprchange", "no-tcprchange", "tblpr-only",
			"compare-text", "compare-flow", "compare-tall",
			"parts-fit", "parts-tall-third", "parts-tall-first", "parts-mid", "parts-text" };
	}

	/** A tracked change's attributes, each with its own id. */
	private static String rev() {
		return " w:id=\"" + (floatRevisionId++) + "\" w:author=\"Probe\" w:date=\"2026-12-11T00:00:00Z\"";
	}

	/**
	 * A two-column table in the markup a document compare writes (ndb ec4df76243's shape, its text and widths the
	 * probe's own): no w:tblLayout of its own, a w:tblPrChange whose old layout is fixed; the grid's w:tblGridChange;
	 * each row 'K' (kept: a w:trPrChange, its cells a w:tcPrChange) or 'I' (inserted: w:ins on the row, its runs and its
	 * paragraph marks).  {@code fixed} writes w:tblLayout fixed as Word's re-save does for a kept part; the flags leave
	 * one piece of the compare's markup out.  Each cell holds {@code paras[row]} paragraphs.
	 */
	private static String compareTbl(String name, String tblpPr, String kinds, int[] paras, boolean fixed,
			boolean tblPrChange, boolean gridChange, boolean trPrChange, boolean tcPrChange) {
		StringBuilder sb = new StringBuilder("<w:tbl><w:tblPr>").append(tblpPr == null ? "" : tblpPr)
				.append("<w:tblW w:w=\"9026\" w:type=\"dxa\"/>").append(BORDERS)
				.append(fixed ? "<w:tblLayout w:type=\"fixed\"/>" : "").append(TOUCH_LOOK);
		if (tblPrChange) {
			sb.append("<w:tblPrChange").append(rev()).append("><w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/>").append(BORDERS)
					.append("<w:tblLayout w:type=\"fixed\"/>").append(TOUCH_LOOK).append("</w:tblPr></w:tblPrChange>");
		}
		sb.append("</w:tblPr><w:tblGrid><w:gridCol w:w=\"4513\"/><w:gridCol w:w=\"4513\"/>");
		if (gridChange) {
			sb.append("<w:tblGridChange").append(" w:id=\"").append(floatRevisionId++).append("\">")
					.append("<w:tblGrid><w:gridCol w:w=\"4680\"/><w:gridCol w:w=\"4680\"/></w:tblGrid></w:tblGridChange>");
		}
		sb.append("</w:tblGrid>");
		for (int r = 0; r < kinds.length(); r++) {
			boolean ins = kinds.charAt(r) == 'I';
			sb.append("<w:tr><w:trPr><w:trHeight w:val=\"400\"/>");
			if (ins) sb.append("<w:ins").append(rev()).append("/>");
			else if (trPrChange) sb.append("<w:trPrChange").append(rev()).append("><w:trPr><w:trHeight w:val=\"300\"/></w:trPr></w:trPrChange>");
			sb.append("</w:trPr>");
			for (int c = 1; c <= 2; c++) {
				sb.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/>");
				if (!ins && tcPrChange) sb.append("<w:tcPrChange").append(rev()).append("><w:tcPr><w:tcW w:w=\"4680\" w:type=\"dxa\"/></w:tcPr></w:tcPrChange>");
				sb.append("</w:tcPr>");
				for (int k = 1; k <= paras[r]; k++) {
					String t = name + " r" + (r + 1) + " c" + c + (paras[r] > 1 ? " line " + k : "") + (ins ? " inserted" : " kept");
					if (ins) {
						sb.append("<w:p><w:pPr><w:rPr><w:ins").append(rev()).append("/></w:rPr></w:pPr><w:ins").append(rev())
								.append(">").append(txt(t)).append("</w:ins></w:p>");
					} else {
						sb.append("<w:p>").append(txt(t)).append("</w:p>");
					}
				}
				sb.append("</w:tc>");
			}
			sb.append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	/** {@code n} rows of {@code paras} paragraphs each. */
	private static int[] rowsOf(int n, int paras) {
		int[] a = new int[n];
		java.util.Arrays.fill(a, paras);
		return a;
	}

	/** A part as Word's re-save writes a compare's split table: a kept part with w:tblLayout fixed written in and the
	 *  tracked changes kept, or an inserted part with neither (R3 keeps the two apart: their layouts differ). */
	private static String part(String name, String tblpPr, boolean kept, int rows, int paras) {
		String kinds = (kept ? "K" : "I").repeat(rows);
		return compareTbl(name, tblpPr, kinds, rowsOf(rows, paras), kept, kept, kept, kept, kept);
	}

	/**
	 * float-split-&lt;variant&gt; (17.3.9; CR-032 phase 6 step 3, the floating splits; bridge round gold-w24).  ndb's
	 * compare outputs hold floating tables whose rows are part kept, part inserted; Word's re-save writes each run of
	 * them as a table of its own at the same position (R3 at row level) and places the parts as rules (a) and (b)
	 * place page-anchored tables (ec4df76243).  gold-w21's split probes carried only a w:tblPrChange, which Word's
	 * re-save dropped, unsplit.
	 * <ul>
	 * <li><b>Does Word split on open, and on what?</b> compare: the compare's whole markup (w:tblPrChange whose old layout
	 *   is fixed, w:tblGridChange, kept rows' w:trPrChange and cells' w:tcPrChange, inserted rows' w:ins), rows K I K K K
	 *   I I at ec4df76243's position; no-gridchange, no-trprchange, no-tcprchange: one piece left out; tblpr-only:
	 *   gold-w21's form, the control; compare-text (anchored to the text), compare-flow (not floating), compare-tall
	 *   (the three kept rows tall: ec4df76243's chain).  Read the re-save's table count and each part's page and top.</li>
	 * <li><b>Where Word places the parts</b>, written as its re-save writes them (touching tables at one position, kept
	 *   parts fixed, inserted parts autofit): parts-fit (four short parts), parts-tall-third (the third taller than the
	 *   room below its position: ec4df76243's), parts-tall-first, parts-mid (tblpY 360pt after three paragraphs, the flow
	 *   short of it), parts-text (anchored to the text).  Read each part's page and top, and the following text's.</li>
	 * </ul>
	 */
	private static Probe floatSplitProbe(String v) {
		return new Probe("float-split-" + v,
				"a floating table split by a compare's tracked rows, or its parts as Word's re-save writes them (" + v
				+ "): read the re-save's table count, each part's page and top", () -> {
			Doc d = Doc.create(15);
			floatRevisionId = 9500;
			int before = "parts-mid".equals(v) ? 3 : 10;
			for (int i = 1; i <= before; i++) d.para("Before " + i + ": a line of text before the floating tables, long enough to read.").add();
			java.util.List<String> t = new java.util.ArrayList<>();
			String P = FLOAT_PAGE_TBLPPR;
			int[] seven = rowsOf(7, 2);
			int[] tall = { 2, 2, 16, 16, 16, 2, 2 };
			switch (v) {
			case "compare": t.add(compareTbl("A", P, "KIKKKII", seven, false, true, true, true, true)); break;
			case "no-gridchange": t.add(compareTbl("A", P, "KIKKKII", seven, false, true, false, true, true)); break;
			case "no-trprchange": t.add(compareTbl("A", P, "KIKKKII", seven, false, true, true, false, true)); break;
			case "no-tcprchange": t.add(compareTbl("A", P, "KIKKKII", seven, false, true, true, true, false)); break;
			case "tblpr-only": t.add(compareTbl("A", P, "KIKKKII", seven, false, true, false, false, false)); break;
			case "compare-text": t.add(compareTbl("A", FLOAT_TEXT_TBLPPR, "KIKKKII", seven, false, true, true, true, true)); break;
			case "compare-flow": t.add(compareTbl("A", null, "KIKKKII", seven, false, true, true, true, true)); break;
			case "compare-tall": t.add(compareTbl("A", P, "KIKKKII", tall, false, true, true, true, true)); break;
			case "parts-fit":
				t.add(part("A", P, true, 1, 2)); t.add(part("B", P, false, 1, 2));
				t.add(part("C", P, true, 3, 2)); t.add(part("D", P, false, 2, 2));
				break;
			case "parts-tall-third":
				t.add(part("A", P, true, 1, 2)); t.add(part("B", P, false, 1, 2));
				t.add(part("C", P, true, 3, 16)); t.add(part("D", P, false, 2, 2));
				break;
			case "parts-tall-first": t.add(part("A", P, true, 3, 16)); t.add(part("B", P, false, 2, 2)); break;
			case "parts-mid":
				t.add(part("A", P.replace("2280", "7200"), true, 2, 2)); t.add(part("B", P.replace("2280", "7200"), false, 2, 2));
				break;
			case "parts-text": t.add(part("A", FLOAT_TEXT_TBLPPR, true, 2, 2)); t.add(part("B", FLOAT_TEXT_TBLPPR, false, 2, 2)); break;
			default: throw new IllegalArgumentException(v);
			}
			// one after another, nothing between: touching tables
			for (String x : t) d.add(rawTbl(x.substring("<w:tbl>".length(), x.length() - "</w:tbl>".length())));
			for (int i = 1; i <= 10; i++) d.para("After " + i + ": a line of text after the floating tables, long enough to read.").add();
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- a row split's space after (17.3.9)

	/** The variants of row-split-space-&lt;variant&gt; (CR-032 phase 6's leftover: gold-w24's tall parts continue one
	 *  25pt line short; bridge round gold-w25).  @since 17.3.9 */
	private static String[] rowSplitSpaceVariants() {
		return new String[] { "cell-s1", "cell-s4", "cell-s7", "cell-s9_5", "cell-s10_5", "cell-s13",
			"body-s4", "body-s9_5", "body-s13", "cell14-s4", "cell14-s9_5", "cell14-s13" };
	}

	/**
	 * row-split-space-&lt;variant&gt; (17.3.9; CR-032 phase 6's leftover, bridge round gold-w25).  gold-w24's tall parts
	 * split a row at the page's foot one line earlier in Word than in docx4j, where the line's box fits by 3pt but not
	 * with its paragraph's 10pt space after: does Word count the space after of the last paragraph before a row split
	 * (as it does at a cell's own foot), or was it a hair of metrics?  Letter, 1in margins (body 72 to 720pt), no
	 * header or footer.  An exact spacer paragraph, then 30 paragraphs of Liberation Serif 12pt, exact 15pt lines,
	 * 10pt after (a 25pt pitch), in one cell of a borderless one-column table (cell margins top and bottom 0) or, for
	 * the body-* controls, in the body; the spacer puts line 25's box s points above the body's foot (s in the name;
	 * cell14-*: mode 14).  Read the last line on page 1: 25 where it fits, 24 where it moved.
	 */
	private static Probe rowSplitSpaceProbe(String v) {
		return new Probe("row-split-space-" + v,
				"a row split at the page's foot with the last line's space after (" + v + "): read the last line on page 1",
				() -> {
			boolean cell = v.startsWith("cell");
			Doc d = Doc.create(v.startsWith("cell14") ? 14 : 15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			double slack = Double.parseDouble(v.substring(v.indexOf("-s") + 2).replace('_', '.'));
			// line 25's box bottom: 72 + spacer + 24 * 25 + 15 = 720 - slack
			int spacerTwips = (int) Math.round((33 - slack) * 20);
			d.para().noLabel().font(SERIF, 24).before(0).after(0).line(spacerTwips, STLineSpacingRule.EXACT).add();
			StringBuilder paras = new StringBuilder();
			for (int i = 1; i <= 30; i++) {
				paras.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"200\" w:line=\"300\" w:lineRule=\"exact\"/></w:pPr>")
						.append("<w:r><w:rPr><w:rFonts w:ascii=\"").append(SERIF).append("\" w:hAnsi=\"").append(SERIF)
						.append("\"/><w:sz w:val=\"24\"/></w:rPr><w:t>").append(String.format("L%02d row-split %s line", i, v))
						.append("</w:t></w:r></w:p>");
			}
			if (cell) {
				String tbl = "<w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/><w:tblBorders><w:top w:val=\"nil\"/><w:left w:val=\"nil\"/>"
						+ "<w:bottom w:val=\"nil\"/><w:right w:val=\"nil\"/><w:insideH w:val=\"nil\"/><w:insideV w:val=\"nil\"/></w:tblBorders>"
						+ "<w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:left w:w=\"108\" w:type=\"dxa\"/>"
						+ "<w:bottom w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>"
						+ "<w:tblGrid><w:gridCol w:w=\"9360\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w=\"9360\" w:type=\"dxa\"/></w:tcPr>"
						+ paras + "</w:tc></w:tr>";
				d.add(rawTbl(tbl));
				d.para("After the table.").noLabel().font(SERIF, 24).before(0).after(0).add();
			} else {
				for (Object o : rawBlocks(paras.toString())) d.mdp().getContent().add(o);
			}
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- comment balloons (17.3.9, CR-100 phase 1)

	/** The variants of comment-balloon-&lt;variant&gt; (docx4j CR-100 phase 1; bridge round gold-n2, markup inline).
	 *  @since 17.3.9 */
	private static String[] commentBalloonVariants() {
		return new String[] {
			// liveness (CR-100 §3.2)
			"live-text", "dead-body", "dead-first", "ref-only", "empty-range", "reply-live", "reply-dead-parent",
			// the page scale and the pane
			"scale-letter-r720", "scale-letter-r1800", "scale-a4", "scale-a4-landscape", "none",
			// placement and stacking
			"stack-line", "stack-lines", "stack-foot", "long", "multi-para",
			// threads, resolution, authors, the balloon's style
			"resolved", "authors", "thread-key-first", "thread-key-last", "balloontext-arial", "balloontext-unset",
			// tracked changes with no comment (D3's question)
			"cell-ins", "cell-del", "rows", "format-change" };
	}

	private static final String CB_RPR = "<w:rFonts w:ascii=\"" + Doc.SERIF + "\" w:hAnsi=\"" + Doc.SERIF + "\"/><w:sz w:val=\"24\"/>";
	private static final String CB_PPR = "<w:pPr><w:spacing w:before=\"0\" w:after=\"200\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>";
	private static final String CB_DATE = "2026-12-11T00:00:00Z";
	/** Word 365's comment styles as a new document writes them (the probe defines them; BalloonText per variant). */
	private static final String CB_STYLE_REF = "<w:style w:type=\"character\" w:styleId=\"CommentReference\"><w:name w:val=\"annotation reference\"/>"
			+ "<w:basedOn w:val=\"DefaultParagraphFont\"/><w:uiPriority w:val=\"99\"/><w:semiHidden/><w:unhideWhenUsed/><w:rPr><w:sz w:val=\"16\"/>"
			+ "<w:szCs w:val=\"16\"/></w:rPr></w:style>";
	private static final String CB_STYLE_TEXT = "<w:style w:type=\"paragraph\" w:styleId=\"CommentText\"><w:name w:val=\"annotation text\"/>"
			+ "<w:basedOn w:val=\"Normal\"/><w:uiPriority w:val=\"99\"/><w:unhideWhenUsed/><w:pPr><w:spacing w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
			+ "<w:rPr><w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/></w:rPr></w:style>";
	private static final String CB_STYLE_BALLOON = "<w:style w:type=\"paragraph\" w:styleId=\"BalloonText\"><w:name w:val=\"Balloon Text\"/>"
			+ "<w:basedOn w:val=\"Normal\"/><w:uiPriority w:val=\"99\"/><w:semiHidden/><w:unhideWhenUsed/><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" "
			+ "w:lineRule=\"auto\"/></w:pPr><w:rPr><w:rFonts w:ascii=\"Segoe UI\" w:hAnsi=\"Segoe UI\" w:cs=\"Segoe UI\"/><w:sz w:val=\"18\"/>"
			+ "<w:szCs w:val=\"18\"/></w:rPr></w:style>";

	/** One comment of a probe: its id, author, initials, paragraphs' texts, parent (index into the list, -1 none), done. */
	private static final class CbComment {
		final int id; final String author, initials; final String[] paras; final int parent; final boolean done;
		/** w:date, CB_DATE unless set; null leaves the attribute out (as w:initials null does).  @since 17.3.9 */
		String date = CB_DATE;
		CbComment(int id, String author, String initials, int parent, boolean done, String... paras) {
			this.id = id; this.author = author; this.initials = initials; this.paras = paras; this.parent = parent; this.done = done;
		}
		String paraId(int p) { return String.format("1A%02X%04X", id, p + 1); }
		String lastParaId() { return paraId(paras.length - 1); }
	}

	private static String cbRun(String t) { return r(CB_RPR, t); }
	private static String cbStart(int id) { return "<w:commentRangeStart w:id=\"" + id + "\"/>"; }
	private static String cbEnd(int id) { return "<w:commentRangeEnd w:id=\"" + id + "\"/>"; }
	private static String cbRef(int id) {
		return "<w:r><w:rPr><w:rStyle w:val=\"CommentReference\"/></w:rPr><w:commentReference w:id=\"" + id + "\"/></w:r>";
	}
	private static String cbP(String content) { return "<w:p>" + CB_PPR + content + "</w:p>"; }
	/** A live comment over the middle of a sentence: start, text, end, then the reference. */
	private static String cbLive(int id, String before, String over, String after) {
		return cbRun(before) + cbStart(id) + cbRun(over) + cbEnd(id) + cbRef(id) + cbRun(after);
	}
	private static final String CB_FILL = "The quick brown fox jumps over the lazy dog while the farmer watches from the gate, "
			+ "and the light falls slowly across the long field behind the barn.";

	/**
	 * comment-balloon-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 1, bridge round gold-n2 with markup inline).  What Word for
	 * Windows draws for comments when it prints with markup: which comments get a balloon (the bench's liveness rule,
	 * CR-100 §3.2), the page's scale and the markup pane over paper sizes and right margins, how balloons stack, run past
	 * the page's foot, carry long and multi-paragraph text, replies (labelled and keyed by the first or the last
	 * paragraph's w14:paraId), resolved comments, authors' colours and the BalloonText style; and whether inserted or
	 * deleted cells, tracked rows or a formatting change bring a balloon or the pane with no comment (D3).  Letter, 1in
	 * margins, Liberation Serif 12pt, unless the variant says otherwise.  Read: the balloons' labels and boxes, the
	 * pane's x and width, the content's scale (a line's width against docx4j's), page by page.
	 */
	private static Probe commentBalloonProbe(String v) {
		return new Probe("comment-balloon-" + v,
				"comment balloons with markup inline (" + v + "): read the balloons, the pane and the page's scale",
				() -> {
			Doc d = Doc.create(15);
			int w = 12240, h = 15840, right = 1440;
			boolean landscape = false;
			if (v.equals("scale-letter-r720")) right = 720;
			if (v.equals("scale-letter-r1800")) right = 1800;
			if (v.startsWith("scale-a4")) { w = 11906; h = 16838; }
			if (v.equals("scale-a4-landscape")) { int t = w; w = h; h = t; landscape = true; }
			d.pageGeometry(w, h, landscape, 1440, right, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			rawStyle(d, CB_STYLE_TEXT);
			if (v.equals("balloontext-arial")) {
				rawStyle(d, CB_STYLE_BALLOON.replace("Segoe UI", "Arial").replace("w:val=\"18\"", "w:val=\"22\""));
			} else if (!v.equals("balloontext-unset")) {
				rawStyle(d, CB_STYLE_BALLOON);
			}
			List<CbComment> cs = new ArrayList<>();
			StringBuilder body = new StringBuilder(cbP(cbRun("comment-balloon-" + v + ". " + CB_FILL)));
			String alice = "Alice Probe", ap = "AP";
			switch (v) {
			case "live-text": case "scale-letter-r720": case "scale-letter-r1800": case "scale-a4": case "scale-a4-landscape":
			case "balloontext-arial": case "balloontext-unset":
				body.append(cbP(cbLive(1, "One comment on ", "these four words", " in the middle of a line. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "A live comment."));
				break;
			case "dead-body":
				body.append(cbP(cbStart(1) + cbRun("A comment whose range ends between paragraphs. " + CB_FILL)));
				body.append(cbEnd(1));
				body.append(cbP(cbRef(1) + cbRun("The reference opens this paragraph. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "A range ending at body level."));
				break;
			case "dead-first":
				body.append(cbP(cbStart(1) + cbRun("A comment whose range ends first in the next paragraph. " + CB_FILL)));
				body.append(cbP(cbEnd(1) + cbRef(1) + cbRun("The range's end opens this paragraph. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "A range ending first in its paragraph."));
				break;
			case "ref-only":
				body.append(cbP(cbRun("A comment with a reference and no range") + cbRef(1) + cbRun(". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "No range, a reference only."));
				break;
			case "empty-range":
				body.append(cbP(cbRun("An empty range") + cbStart(1) + cbEnd(1) + cbRef(1) + cbRun(" in the middle. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "An empty range."));
				break;
			case "reply-live":
				body.append(cbP(cbRun("A thread on ") + cbStart(1) + cbStart(2) + cbRun("these words") + cbEnd(1) + cbRef(1) + cbEnd(2)
						+ cbRef(2) + cbRun(". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "The parent comment."));
				cs.add(new CbComment(2, "Bob Probe", "BP", 0, false, "A reply to it."));
				break;
			case "reply-dead-parent":
				body.append(cbP(cbStart(1) + cbStart(2) + cbRun("A thread whose parent's range ends between paragraphs. " + CB_FILL)));
				body.append(cbEnd(1));
				body.append(cbP(cbRef(1) + cbEnd(2) + cbRef(2) + cbRun("The references open this paragraph. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "A parent ending at body level."));
				cs.add(new CbComment(2, "Bob Probe", "BP", 0, false, "Its reply."));
				break;
			case "none":
				body.append(cbP(cbRun("No comment in this document. " + CB_FILL)));
				break;
			case "stack-line":
				body.append(cbP(cbLive(1, "Three ", "comments", " on ") + cbStart(2) + cbRun("one") + cbEnd(2) + cbRef(2) + cbRun(" short ")
						+ cbStart(3) + cbRun("line") + cbEnd(3) + cbRef(3) + cbRun(". " + CB_FILL)));
				for (int i = 1; i <= 3; i++) cs.add(new CbComment(i, alice, ap, -1, false, "Comment " + i + " of three on one line."));
				break;
			case "stack-lines":
				for (int i = 1; i <= 6; i++) {
					body.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>"
							+ cbLive(i, "Line " + i + " has ", "a comment", " on it.") + "</w:p>");
					cs.add(new CbComment(i, alice, ap, -1, false, "Comment " + i + " on consecutive lines, its text long enough to wrap onto a second line in its balloon."));
				}
				break;
			case "stack-foot":
				for (int i = 1; i <= 15; i++) body.append(cbP(cbRun("Filler paragraph " + i + ". " + CB_FILL + " " + CB_FILL)));
				for (int i = 1; i <= 8; i++) {
					body.append(cbP(cbLive(i, "Near the foot " + i + ": ", "commented", " words. " + CB_FILL)));
					cs.add(new CbComment(i, alice, ap, -1, false, "Comment " + i + " near the page's foot, where balloons run out of room."));
				}
				break;
			case "long": {
				body.append(cbP(cbLive(1, "A long comment on ", "these words", ". " + CB_FILL)));
				StringBuilder t = new StringBuilder();
				while (t.length() < 500) t.append(CB_FILL).append(' ');
				cs.add(new CbComment(1, alice, ap, -1, false, t.toString().trim()));
				break;
			}
			case "multi-para":
				body.append(cbP(cbLive(1, "A comment of three paragraphs on ", "these words", ". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "The first paragraph of the comment.", "The second paragraph.",
						"The third paragraph, a little longer than the others so that it wraps in the balloon."));
				break;
			case "resolved":
				body.append(cbP(cbLive(1, "An open comment on ", "these words", ". " + CB_FILL)));
				body.append(cbP(cbLive(2, "A resolved comment on ", "these words", ". " + CB_FILL)));
				body.append(cbP(cbRun("A resolved thread on ") + cbStart(3) + cbStart(4) + cbRun("these words") + cbEnd(3) + cbRef(3)
						+ cbEnd(4) + cbRef(4) + cbRun(". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "Open."));
				cs.add(new CbComment(2, alice, ap, -1, true, "Resolved."));
				cs.add(new CbComment(3, alice, ap, -1, true, "A resolved thread's parent."));
				cs.add(new CbComment(4, "Bob Probe", "BP", 2, true, "Its reply."));
				break;
			case "authors": {
				String[][] people = { { "Alice Probe", "AP" }, { "Bob Probe", "BP" }, { "Carol Probe", "CP" }, { "Dave Probe", "DP" } };
				for (int i = 1; i <= 4; i++) {
					body.append(cbP(cbLive(i, people[i - 1][0] + " comments on ", "these words", ". " + CB_FILL)));
					cs.add(new CbComment(i, people[i - 1][0], people[i - 1][1], -1, false, "A comment by " + people[i - 1][0] + "."));
				}
				break;
			}
			case "thread-key-first": case "thread-key-last":
				body.append(cbP(cbRun("A two-paragraph parent with a reply, on ") + cbStart(1) + cbStart(2) + cbRun("these words") + cbEnd(1)
						+ cbRef(1) + cbEnd(2) + cbRef(2) + cbRun(". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "The parent's first paragraph.", "Its second paragraph."));
				cs.add(new CbComment(2, "Bob Probe", "BP", 0, false, "The reply."));
				break;
			case "cell-ins": case "cell-del": {
				String mark = v.equals("cell-ins") ? "<w:cellIns w:id=\"901\" w:author=\"Probe\" w:date=\"" + CB_DATE + "\"/>"
						: "<w:cellDel w:id=\"901\" w:author=\"Probe\" w:date=\"" + CB_DATE + "\"/>";
				String tc = "<w:tc><w:tcPr><w:tcW w:w=\"3120\" w:type=\"dxa\"/></w:tcPr>" + cbP(cbRun("cell")) + "</w:tc>";
				String tcMarked = "<w:tc><w:tcPr><w:tcW w:w=\"3120\" w:type=\"dxa\"/>" + mark + "</w:tcPr>" + cbP(cbRun("marked cell")) + "</w:tc>";
				body.append("<w:tbl><w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/><w:tblBorders><w:top w:val=\"single\" w:sz=\"4\"/>"
						+ "<w:left w:val=\"single\" w:sz=\"4\"/><w:bottom w:val=\"single\" w:sz=\"4\"/><w:right w:val=\"single\" w:sz=\"4\"/>"
						+ "<w:insideH w:val=\"single\" w:sz=\"4\"/><w:insideV w:val=\"single\" w:sz=\"4\"/></w:tblBorders><w:tblLayout w:type=\"fixed\"/>"
						+ "</w:tblPr><w:tblGrid><w:gridCol w:w=\"3120\"/><w:gridCol w:w=\"3120\"/><w:gridCol w:w=\"3120\"/></w:tblGrid>"
						+ "<w:tr>" + tc + tcMarked + tc + "</w:tr><w:tr>" + tc + tc + tc + "</w:tr></w:tbl>");
				body.append(cbP(cbRun("After the table. " + CB_FILL)));
				break;
			}
			case "rows": {
				String trIns = "<w:tr><w:trPr><w:ins w:id=\"902\" w:author=\"Probe\" w:date=\"" + CB_DATE + "\"/></w:trPr>"
						+ "<w:tc><w:tcPr><w:tcW w:w=\"9360\" w:type=\"dxa\"/></w:tcPr><w:p>" + CB_PPR + "<w:ins w:id=\"903\" w:author=\"Probe\" w:date=\""
						+ CB_DATE + "\">" + cbRun("an inserted row") + "</w:ins></w:p></w:tc></w:tr>";
				String trDel = "<w:tr><w:trPr><w:del w:id=\"904\" w:author=\"Probe\" w:date=\"" + CB_DATE + "\"/></w:trPr>"
						+ "<w:tc><w:tcPr><w:tcW w:w=\"9360\" w:type=\"dxa\"/></w:tcPr><w:p>" + CB_PPR + "<w:del w:id=\"905\" w:author=\"Probe\" w:date=\""
						+ CB_DATE + "\">" + rDel(CB_RPR, "a deleted row") + "</w:del></w:p></w:tc></w:tr>";
				String tr = "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"9360\" w:type=\"dxa\"/></w:tcPr>" + cbP(cbRun("a row")) + "</w:tc></w:tr>";
				body.append("<w:tbl><w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid>"
						+ "<w:gridCol w:w=\"9360\"/></w:tblGrid>" + tr + trIns + tr + trDel + tr + "</w:tbl>");
				body.append(cbP(cbRun("After the table. " + CB_FILL)));
				break;
			}
			case "format-change":
				body.append(cbP(cbRun("A formatting change: ") + "<w:r><w:rPr>" + CB_RPR + "<w:b/><w:rPrChange w:id=\"906\" w:author=\"Probe\" w:date=\""
						+ CB_DATE + "\"><w:rPr>" + CB_RPR + "</w:rPr></w:rPrChange></w:rPr><w:t>now bold</w:t></w:r>" + cbRun(". " + CB_FILL)));
				break;
			default:
				throw new IllegalArgumentException(v);
			}
			for (int i = 0; i < 3; i++) body.append(cbP(cbRun(CB_FILL + " " + CB_FILL)));
			for (Object o : rawBlocks(body.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, v.equals("thread-key-first"));
			return d.pkg();
		});
	}

	/** Writes the comments part and its commentsExtended part (keyed by each comment's last paragraph's paraId, as
	 *  Word writes it, or by the first where keyFirst), where the probe has comments. */
	private static void cbFinish(Doc d, List<CbComment> cs, boolean keyFirst) throws Exception {
		cbFinish(d, cs, keyFirst, null);
	}

	/** As cbFinish, the comments' text runs carrying textRPr's inner XML (or none).  @since 17.3.9 */
	private static void cbFinish(Doc d, List<CbComment> cs, boolean keyFirst, String textRPr) throws Exception {
		if (cs.isEmpty()) return;
		StringBuilder cx = new StringBuilder("<w:comments " + W_NS
				+ " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\"" + ">");
		StringBuilder ex = new StringBuilder("<w15:commentsEx xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\">");
		for (CbComment c : cs) {
			cx.append("<w:comment w:id=\"").append(c.id).append("\" w:author=\"").append(esc(c.author)).append("\"");
			if (c.date != null) cx.append(" w:date=\"").append(c.date).append("\"");
			if (c.initials != null) cx.append(" w:initials=\"").append(esc(c.initials)).append("\"");
			cx.append(">");
			for (int p = 0; p < c.paras.length; p++) {
				cx.append("<w:p w14:paraId=\"").append(c.paraId(p)).append("\" w14:textId=\"77777777\"><w:pPr><w:pStyle w:val=\"CommentText\"/></w:pPr>");
				if (p == 0) cx.append("<w:r><w:rPr><w:rStyle w:val=\"CommentReference\"/></w:rPr><w:annotationRef/></w:r>");
				if (c.paras[p].startsWith("<w:r")) {
					// a paragraph given as its runs (comment-ink-resolved-mix's coloured runs)
					cx.append(c.paras[p]).append("</w:p>");
					continue;
				}
				cx.append("<w:r>").append(textRPr == null ? "" : "<w:rPr>" + textRPr + "</w:rPr>")
						.append("<w:t xml:space=\"preserve\">").append(esc(c.paras[p])).append("</w:t></w:r></w:p>");
			}
			cx.append("</w:comment>");
			// keyed by the comment's last paragraph's paraId, as Word writes it; thread-key-first keys parent and link by the first
			boolean first = keyFirst;
			String key = keyFirst ? c.paraId(0) : c.lastParaId();
			ex.append("<w15:commentEx w15:paraId=\"").append(key).append("\"");
			if (c.parent >= 0) {
				CbComment parent = cs.get(c.parent);
				ex.append(" w15:paraIdParent=\"").append(keyFirst ? parent.paraId(0) : parent.lastParaId()).append("\"");
			}
			ex.append(" w15:done=\"").append(c.done ? "1" : "0").append("\"/>");
		}
		cx.append("</w:comments>");
		ex.append("</w15:commentsEx>");
		org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart cp = new org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart();
		Object o = org.docx4j.XmlUtils.unmarshalString(cx.toString(), org.docx4j.jaxb.Context.jc, org.docx4j.wml.Comments.class);
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		cp.setJaxbElement((org.docx4j.wml.Comments) o);
		d.mdp().addTargetPart(cp);
		org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart cep = new org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart();
		Object e = org.docx4j.XmlUtils.unmarshalString(ex.toString(), org.docx4j.jaxb.Context.jc, org.docx4j.w15.CTCommentsEx.class);
		if (e instanceof jakarta.xml.bind.JAXBElement) e = ((jakarta.xml.bind.JAXBElement<?>) e).getValue();
		cep.setJaxbElement((org.docx4j.w15.CTCommentsEx) e);
		d.mdp().addTargetPart(cep);
	}

	/** The variants of comment-foot-&lt;variant&gt; (docx4j CR-100 phase 1, round gold-n4).  @since 17.3.9 */
	private static String[] commentFootVariants() {
		return new String[] { "fits", "foot-5x8", "foot-5x8-end", "foot-1x40", "huge-top", "line-30", "every-line-3",
			"foot-5x8-next-busy" };
	}

	/** A comment's text of n balloon lines or so: tokens "C&lt;id&gt;.&lt;nn&gt;", about 7 to a line, so that what is shown is legible. */
	private static String cfText(int id, int lines) {
		StringBuilder t = new StringBuilder();
		for (int i = 1; i <= lines * 7; i++) t.append(i > 1 ? " " : "").append(String.format("C%d.%02d", id, i));
		return t.toString();
	}

	/**
	 * comment-foot-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 1, bridge round gold-n4, markup inline; Jason: "test what happens
	 * to balloons that don't fit before the page foot").  What Word for Windows does with balloons that don't fit
	 * between their anchor and the page's foot: moves them up, carries them to the next page, truncates or shrinks them.
	 * Letter, 1in margins; every body paragraph one line of Liberation Serif 12pt at exactly 15pt (43 lines a page),
	 * "Lnnn" numbered through the document; a comment's range is the word "anchor" on its line; a comment's text is
	 * tokens C&lt;id&gt;.&lt;nn&gt;, about 7 to a balloon line.  fits: 3 one-line comments on lines 38, 40, 42 (the control).
	 * foot-5x8: comments of about 8 lines on lines 39 to 43, page 2 without comments; -end: the document ends at line 43;
	 * -next-busy: and lines 44 to 46 (page 2's first) carry one-line comments.  foot-1x40: one comment of about 40
	 * lines on line 41.  huge-top: one comment of about 120 lines, taller than a page, on line 1.  line-30: 30 one-line
	 * comments on line 22.  every-line-3: a comment of about 3 lines on each of page 1's 43 lines.
	 */
	private static Probe commentFootProbe(String v) {
		return new Probe("comment-foot-" + v,
				"balloons past the page's foot (" + v + "): read which comments' text shows, where, on which page",
				() -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			rawStyle(d, CB_STYLE_TEXT);
			rawStyle(d, CB_STYLE_BALLOON);
			int lines = v.equals("foot-5x8-end") ? 43 : v.equals("huge-top") ? 130 : 70;
			// line -> comments on it: {count, balloon lines each}
			java.util.Map<Integer, int[]> on = new java.util.HashMap<>();
			switch (v) {
			case "fits": for (int l : new int[] { 38, 40, 42 }) on.put(l, new int[] { 1, 1 }); break;
			case "foot-5x8": case "foot-5x8-end": for (int l = 39; l <= 43; l++) on.put(l, new int[] { 1, 8 }); break;
			case "foot-5x8-next-busy":
				for (int l = 39; l <= 43; l++) on.put(l, new int[] { 1, 8 });
				for (int l = 44; l <= 46; l++) on.put(l, new int[] { 1, 1 });
				break;
			case "foot-1x40": on.put(41, new int[] { 1, 40 }); break;
			case "huge-top": on.put(1, new int[] { 1, 120 }); break;
			case "line-30": on.put(22, new int[] { 30, 1 }); break;
			case "every-line-3": for (int l = 1; l <= 43; l++) on.put(l, new int[] { 1, 3 }); break;
			default: throw new IllegalArgumentException(v);
			}
			String ppr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"300\" w:lineRule=\"exact\"/></w:pPr>";
			List<CbComment> cs = new ArrayList<>();
			StringBuilder body = new StringBuilder();
			int id = 0;
			for (int l = 1; l <= lines; l++) {
				StringBuilder p = new StringBuilder("<w:p>" + ppr + cbRun(String.format("L%03d ", l)));
				int[] c = on.get(l);
				if (c == null) {
					p.append(cbRun("comment-foot-" + v + " line without a comment."));
				} else {
					p.append(cbRun("the "));
					int first = id + 1;
					for (int k = 0; k < c[0]; k++) p.append(cbStart(first + k));
					p.append(cbRun("anchor"));
					for (int k = 0; k < c[0]; k++) {
						id++;
						p.append(cbEnd(id)).append(cbRef(id));
						cs.add(new CbComment(id, "Alice Probe", "AP", -1, false, cfText(id, c[1])));
					}
					p.append(cbRun(" of " + c[0] + (c[0] == 1 ? " comment" : " comments") + " of about " + c[1] + " lines."));
				}
				body.append(p).append("</w:p>");
			}
			for (Object o : rawBlocks(body.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	/** The variants of comment-appendix-&lt;variant&gt; (docx4j CR-100 phase 5, Mac run cr100-mac-run6).  @since 17.3.9 */
	private static String[] commentAppendixVariants() {
		return new String[] { "pages", "threads", "dates", "a4", "landscape-margins", "styles", "long" };
	}

	/**
	 * comment-appendix-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 5, Word for Mac only; Jason: "Decision 1: (c)", build the
	 * pages Word for Mac appends for the balloons it cuts).  Word for Mac ends a cut balloon "... [n]" and, after the
	 * document's last page, lists each cut comment in full on pages of its own (A4 on the Mac measured), entry n headed
	 * "Page p: [n] Commented [label]", the author and the date (CR-100 &#xa7;3.6).  Each variant cuts balloons as
	 * comment-foot-line-30 does: 30 one-line comments on line 22 (Letter, 1in margins, Liberation Serif 12pt at exactly
	 * 15pt, 43 lines a page), whose last 19 or so are cut; the comments under test are ids 12 to 21 of the stack, the
	 * others fillers (Alice Probe, tokens C&lt;id&gt;.&lt;nn&gt;).  pages: two such stacks, on page 1's line 22 and page
	 * 2's, the second's comments by Bob and Carol in turn ("Page 2:", the numbering across pages, the inks).  threads: a
	 * parent with two replies, a resolved comment, a resolved thread with its reply, three paragraphs, formatted runs (bold,
	 * italic, underlined, red, 14pt, Courier New), an empty comment.  dates: times of day, no w:date, no w:initials, a long
	 * author's name, one with accents.  Each comment under test runs to a second balloon line (tokens after its text),
	 * since the Mac cuts only a balloon longer than a line; the empty comment is the control.  a4: the document on A4.  landscape-margins: Letter landscape, left 0.5in, right
	 * 1.5in, top 0.75in.  styles: CommentText 12pt Arial, BalloonText 10pt Arial.  long: two comments on line 1, of
	 * about 120 and 60 balloon lines, both cut (entries across pages).
	 */
	private static Probe commentAppendixProbe(String v) {
		return new Probe("comment-appendix-" + v,
				"Word for Mac's appended pages for cut balloons (" + v + "): read each entry's heading, text and box",
				() -> {
			Doc d = Doc.create(15);
			switch (v) {
			case "a4": d.pageGeometry(11906, 16838, false, 1440, 1440, 1440, 1440); break;
			case "landscape-margins": d.pageGeometry(15840, 12240, true, 1080, 2160, 1440, 720); break;
			default: d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			}
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			if (v.equals("styles")) {
				rawStyle(d, CB_STYLE_TEXT.replace("<w:rPr>", "<w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/>")
						.replace("w:val=\"20\"", "w:val=\"24\""));
				rawStyle(d, CB_STYLE_BALLOON.replace("Segoe UI", "Arial").replace("w:val=\"18\"", "w:val=\"20\""));
			} else {
				rawStyle(d, CB_STYLE_TEXT);
				rawStyle(d, CB_STYLE_BALLOON);
			}
			String alice = "Alice Probe", bob = "Bob Probe", carol = "Carol Probe";
			java.util.Map<Integer, List<CbComment>> on = new java.util.HashMap<>();
			List<CbComment> cs = new ArrayList<>();
			int lines = 70;
			if (v.equals("long")) {
				lines = 130;
				CbComment a = new CbComment(1, alice, "AP", -1, false, cfText(1, 120));
				CbComment b = new CbComment(2, bob, "BP", -1, false, cfText(2, 60));
				cs.add(a);
				cs.add(b);
				on.put(1, java.util.Arrays.asList(a, b));
			} else {
				int[] stackLines = v.equals("pages") ? new int[] { 22, 65 } : new int[] { 22 };
				int id = 0;
				for (int s = 0; s < stackLines.length; s++) {
					List<CbComment> stack = new ArrayList<>();
					List<CbComment> tested = new ArrayList<>();
					int base = id; // ids base+12 .. base+21 are the comments under test
					switch (v) {
					case "threads": {
						tested.add(new CbComment(base + 12, bob, "BP", -1, false, "A parent comment, cut."));
						tested.add(new CbComment(base + 13, carol, "CP", base + 11, false, "Its first reply."));
						tested.add(new CbComment(base + 14, alice, "AP", base + 11, false, "Its second reply."));
						tested.add(new CbComment(base + 15, bob, "BP", -1, true, "A resolved comment."));
						tested.add(new CbComment(base + 16, carol, "CP", -1, true, "A resolved parent."));
						tested.add(new CbComment(base + 17, alice, "AP", base + 15, false, "The resolved parent's reply."));
						tested.add(new CbComment(base + 18, alice, "AP", -1, false, "Paragraph one of three.", "Paragraph two of three.",
								"Paragraph three of three."));
						tested.add(new CbComment(base + 19, alice, "AP", -1, false,
								"<w:r><w:t xml:space=\"preserve\">Runs: </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t xml:space=\"preserve\">bold </w:t></w:r>"
								+ "<w:r><w:rPr><w:i/></w:rPr><w:t xml:space=\"preserve\">italic </w:t></w:r><w:r><w:rPr><w:u w:val=\"single\"/></w:rPr>"
								+ "<w:t xml:space=\"preserve\">underlined </w:t></w:r><w:r><w:rPr><w:color w:val=\"FF0000\"/></w:rPr><w:t xml:space=\"preserve\">red </w:t></w:r>"
								+ "<w:r><w:rPr><w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/></w:rPr><w:t xml:space=\"preserve\">14pt </w:t></w:r>"
								+ "<w:r><w:rPr><w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\" w:cs=\"Courier New\"/></w:rPr><w:t>Courier New</w:t></w:r>"));
						tested.add(new CbComment(base + 20, bob, "BP", -1, false, ""));
						tested.add(new CbComment(base + 21, carol, "CP", -1, false, "After the empty comment."));
						break;
					}
					case "dates": {
						String[][] dt = { { "2026-03-04T14:05:09Z", alice, "AP" }, { "2026-12-31T23:59:59Z", alice, "AP" },
							{ "2026-07-09T09:30:00Z", alice, "AP" }, { null, alice, "AP" }, { CB_DATE, "Dana Probe", null },
							{ CB_DATE, "Alexandra Wilhelmina Probe-Featherstonehaugh", "AW" }, { CB_DATE, "Zoë Próbé", "ZP" },
							{ "2026-12-11T12:00:00Z", alice, "AP" }, { "2026-12-11T00:00:00.123Z", alice, "AP" },
							{ "2026-12-11T10:15:00", alice, "AP" } };
						for (int k = 0; k < dt.length; k++) {
							CbComment c = new CbComment(base + 12 + k, dt[k][1], dt[k][2], -1, false,
									"Dated " + (dt[k][0] == null ? "(none)" : dt[k][0]) + ".");
							c.date = dt[k][0];
							tested.add(c);
						}
						break;
					}
					default:
						break;
					}
					// Word for Mac cuts only a balloon longer than a line: each comment under test gets a second line's
					// tokens after its text (the empty comment stays empty, the control)
					for (int k = 0; k < tested.size(); k++) {
						CbComment t = tested.get(k);
						String[] paras = t.paras.clone();
						int last = paras.length - 1;
						if (paras[last].isEmpty()) continue;
						if (paras[last].startsWith("<w:r")) paras[last] += "<w:r><w:t xml:space=\"preserve\"> " + cfText(t.id, 1) + "</w:t></w:r>";
						else paras[last] += " " + cfText(t.id, 1);
						CbComment c = new CbComment(t.id, t.author, t.initials, t.parent, t.done, paras);
						c.date = t.date;
						tested.set(k, c);
					}
					for (int k = 1; k <= 30; k++) {
						int cid = base + k;
						CbComment c = null;
						if (k >= 12 && k <= 21 && !tested.isEmpty()) c = tested.get(k - 12);
						else if (v.equals("pages") && s == 1) c = new CbComment(cid, k % 2 == 0 ? bob : carol, k % 2 == 0 ? "BP" : "CP", -1, false, cfText(cid, 1));
						else c = new CbComment(cid, alice, "AP", -1, false, cfText(cid, 1));
						stack.add(c);
						cs.add(c);
					}
					id = base + 30;
					on.put(stackLines[s], stack);
				}
			}
			// a reply's parent is an index into cs: the ids run 1.. in cs's order, so id - 1
			String ppr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"300\" w:lineRule=\"exact\"/></w:pPr>";
			StringBuilder body = new StringBuilder();
			for (int l = 1; l <= lines; l++) {
				StringBuilder p = new StringBuilder("<w:p>" + ppr + cbRun(String.format("L%03d ", l)));
				List<CbComment> c = on.get(l);
				if (c == null) {
					p.append(cbRun("comment-appendix-" + v + " line without a comment."));
				} else {
					p.append(cbRun("the "));
					for (CbComment k : c) p.append(cbStart(k.id));
					p.append(cbRun("anchor"));
					for (CbComment k : c) p.append(cbEnd(k.id)).append(cbRef(k.id));
					p.append(cbRun(" of " + c.size() + " comments."));
				}
				body.append(p).append("</w:p>");
			}
			for (Object o : rawBlocks(body.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	/** The variants of comment-stack-&lt;variant&gt; (docx4j CR-100 phase 2c, round gold-n8).  @since 17.3.9 */
	private static String[] commentStackVariants() {
		List<String> vs = new ArrayList<>();
		for (String face : new String[] { "aptos", "calibri", "tnr", "arial", "cambria" }) {
			vs.add(face + "-letter");
			vs.add(face + "-a4");
		}
		Collections.addAll(vs, "label-arial-aptos", "label-arial-calibri", "label-tnr-calibri", "label-tahoma-calibri",
				"from-normal", "from-commenttext", "from-run", "run-size");
		return vs.toArray(new String[0]);
	}

	private static String csFace(String key) {
		switch (key) {
		case "aptos": return "Aptos";
		case "calibri": return "Calibri";
		case "tnr": return "Times New Roman";
		case "arial": return "Arial";
		case "cambria": return "Cambria";
		case "tahoma": return "Tahoma";
		default: throw new IllegalArgumentException(key);
		}
	}

	/**
	 * comment-stack-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 2c, bridge round gold-n8, markup inline; Jason: "do the word
	 * probe").  The height of a balloon's lines in the face of its text and of its label: stacks of one-line balloons
	 * in Calibri averaged a box of 12.30 and a pitch of 13.40 in the 118, against Aptos's 12.367 and 13.489 in gold-n4.
	 * Three pages, each of 30 one-line body paragraphs of Liberation Serif 12pt at exactly 15pt with 1in margins, the
	 * comments' ranges on the word "anchor" of the page's first line: page 1, 24 one-line comments; page 2, 12 of about
	 * two lines; page 3, 6 of about five (tokens C&lt;id&gt;.&lt;nn&gt;).  &lt;face&gt;-letter and &lt;face&gt;-a4: the
	 * document defaults' face (Aptos, Calibri, Times New Roman, Arial, Cambria), BalloonText Segoe UI 9pt.
	 * label-&lt;face&gt;-&lt;text&gt;: BalloonText in the first face (Tahoma at 8pt, as Word 2007 and 2010 wrote it, the
	 * others at 9pt), the defaults in the second; Letter.  Where the text's face comes from, the defaults Aptos and
	 * Calibri on: from-normal, the Normal style; from-commenttext, the CommentText style; from-run, the comment's runs.
	 * run-size: the comment's runs at 16pt.
	 */
	private static Probe commentStackProbe(String v) {
		return new Probe("comment-stack-" + v,
				"stacked balloons (" + v + "): read each box's height and its lines' baselines",
				() -> {
			Doc d = Doc.create(15);
			boolean a4 = v.endsWith("-a4");
			d.pageGeometry(a4 ? 11906 : 12240, a4 ? 16838 : 15840, false, 1440, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			String text = "Aptos", label = "Segoe UI";
			int labelHalfPts = 18;
			String textStyle = CB_STYLE_TEXT, runRPr = null;
			String[] parts = v.split("-");
			if (v.startsWith("label-")) {
				label = csFace(parts[1]);
				text = csFace(parts[2]);
				if (parts[1].equals("tahoma")) labelHalfPts = 16;
			} else if (v.startsWith("from-") || v.equals("run-size")) {
				String calibri = "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/>";
				switch (v) {
				case "from-normal": {
					org.docx4j.wml.Style n = d.pkg().getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Normal");
					if (n.getRPr() == null) n.setRPr(new org.docx4j.wml.RPr());
					org.docx4j.wml.RFonts rf = new org.docx4j.wml.RFonts();
					rf.setAscii("Calibri");
					rf.setHAnsi("Calibri");
					rf.setCs("Calibri");
					n.getRPr().setRFonts(rf);
					break;
				}
				case "from-commenttext": textStyle = CB_STYLE_TEXT.replace("<w:rPr>", "<w:rPr>" + calibri); break;
				case "from-run": runRPr = calibri; break;
				case "run-size": runRPr = "<w:sz w:val=\"32\"/><w:szCs w:val=\"32\"/>"; break;
				default: throw new IllegalArgumentException(v);
				}
			} else {
				text = csFace(parts[0]);
			}
			d.documentDefaultRun(text, 22);
			rawStyle(d, textStyle);
			rawStyle(d, CB_STYLE_BALLOON.replace("Segoe UI", label).replace("w:val=\"18\"", "w:val=\"" + labelHalfPts + "\""));
			String ppr = "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"300\" w:lineRule=\"exact\"/>";
			int[][] pages = { { 24, 1 }, { 12, 2 }, { 6, 5 } }; // {comments, balloon lines each}
			List<CbComment> cs = new ArrayList<>();
			StringBuilder body = new StringBuilder();
			int id = 0, line = 0;
			for (int pg = 0; pg < pages.length; pg++) {
				for (int l = 1; l <= 30; l++) {
					line++;
					StringBuilder p = new StringBuilder("<w:p><w:pPr>" + (pg > 0 && l == 1 ? "<w:pageBreakBefore/>" : "") + ppr
							+ "</w:pPr>" + cbRun(String.format("L%03d ", line)));
					if (l > 1) {
						p.append(cbRun("comment-stack-" + v + " line without a comment."));
					} else {
						int n = pages[pg][0], lines = pages[pg][1];
						p.append(cbRun("the "));
						for (int k = 1; k <= n; k++) p.append(cbStart(id + k));
						p.append(cbRun("anchor"));
						for (int k = 0; k < n; k++) {
							id++;
							p.append(cbEnd(id)).append(cbRef(id));
							cs.add(new CbComment(id, "Alice Probe", "AP", -1, false, lines == 1
									? String.format("C%d.01 C%d.02 C%d.03", id, id, id) : cfText(id, lines)));
						}
						p.append(cbRun(" of " + n + " comments of about " + lines + (lines == 1 ? " line." : " lines.")));
					}
					body.append(p).append("</w:p>");
				}
			}
			for (Object o : rawBlocks(body.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, false, runRPr);
			return d.pkg();
		});
	}

	/** The variants of comment-mix-&lt;variant&gt; (docx4j CR-100, after Fable's code review; round gold-n9).  @since 17.3.9 */
	private static String[] commentMixVariants() {
		return new String[] { "line1", "line2", "line3", "all-verdana", "verdana-115", "mark", "br-tab", "field",
			"localised", "hebrew", "long-token", "rm-288", "rm-360" };
	}

	/** A run of a comment's text in a face (null: the style's) and a size in half-points (null: the style's). */
	private static String cmRun(String face, String halfPts, String t) {
		StringBuilder rpr = new StringBuilder();
		if (face != null) rpr.append("<w:rFonts w:ascii=\"").append(face).append("\" w:hAnsi=\"").append(face)
				.append("\" w:cs=\"").append(face).append("\"/>");
		if (halfPts != null) rpr.append("<w:sz w:val=\"").append(halfPts).append("\"/><w:szCs w:val=\"").append(halfPts).append("\"/>");
		return r(rpr.length() == 0 ? null : rpr.toString(), t);
	}

	/**
	 * comment-mix-&lt;variant&gt; (17.3.9; docx4j CR-100, after Fable's review of phases 2a to 2c; Jason: "Bugs + full run
	 * model"; bridge round gold-n9, markup inline).  How Word sets a balloon whose text is not in one face or not plain
	 * runs.  Letter, 1in margins (the right 4in and 5in in rm-288 and rm-360), document defaults Times New Roman,
	 * CommentText and BalloonText as Word 365 writes them (Segoe UI 9pt); body: 30 lines of Liberation Serif 12pt at
	 * exactly 15pt a page, the comments' ranges on the word "anchor" of each page's first line.  Page 1: 6 comments of
	 * three paragraphs each, "C&lt;id&gt;.&lt;p&gt;" and a few words; page 2: 12 of one paragraph.
	 * line1, line2, line3: one Verdana word in the first, second or last paragraph (on page 2, in the one).
	 * all-verdana: every run Verdana.  verdana-115: 115a9fa36c's shape, BalloonText Tahoma 8pt and every run Verdana
	 * at 12pt.  mark: Times New Roman text, each paragraph mark Verdana.  br-tab: a w:br and a w:tab inside the first
	 * paragraph.  field: a QUOTE field (instruction, separator, stored result) in the first paragraph.  localised:
	 * the comment styles under German ids (Kommentartext, Sprechblasentext, Kommentarzeichen) with Word's invariant
	 * names, Kommentartext Cambria and Sprechblasentext Tahoma 8pt.  hebrew: right-to-left Hebrew text in Arial.
	 * long-token: page 1 a one-line comment, one of a 150-character token without a space, one-line, one of 300.
	 * rm-288 and rm-360: right margins past the scale law's measured range (k would exceed 1 at about 264pt).
	 */
	private static Probe commentMixProbe(String v) {
		return new Probe("comment-mix-" + v,
				"balloon text in mixed faces and forms (" + v + "): read each box's height, its lines and what it draws",
				() -> {
			Doc d = Doc.create(15);
			int right = v.equals("rm-288") ? 5760 : v.equals("rm-360") ? 7200 : 1440;
			d.pageGeometry(12240, 15840, false, 1440, right, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			d.documentDefaultRun("Times New Roman", 22);
			boolean localised = v.equals("localised");
			String textId = localised ? "Kommentartext" : "CommentText", refId = localised ? "Kommentarzeichen" : "CommentReference";
			if (localised) {
				rawStyle(d, CB_STYLE_REF.replace("w:styleId=\"CommentReference\"", "w:styleId=\"Kommentarzeichen\""));
				rawStyle(d, CB_STYLE_TEXT.replace("w:styleId=\"CommentText\"", "w:styleId=\"Kommentartext\"")
						.replace("<w:rPr>", "<w:rPr><w:rFonts w:ascii=\"Cambria\" w:hAnsi=\"Cambria\" w:cs=\"Cambria\"/>"));
				rawStyle(d, CB_STYLE_BALLOON.replace("w:styleId=\"BalloonText\"", "w:styleId=\"Sprechblasentext\"")
						.replace("Segoe UI", "Tahoma").replace("w:val=\"18\"", "w:val=\"16\""));
			} else {
				rawStyle(d, CB_STYLE_REF);
				rawStyle(d, CB_STYLE_TEXT);
				rawStyle(d, v.equals("verdana-115")
						? CB_STYLE_BALLOON.replace("Segoe UI", "Tahoma").replace("w:val=\"18\"", "w:val=\"16\"") : CB_STYLE_BALLOON);
			}
			String ppr = "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"300\" w:lineRule=\"exact\"/>";
			// {comments, paragraphs each} per page
			int[][] pages = v.equals("long-token") ? new int[][] { { 4, 1 } } : new int[][] { { 6, 3 }, { 12, 1 } };
			StringBuilder body = new StringBuilder();
			StringBuilder comments = new StringBuilder();
			StringBuilder ex = new StringBuilder();
			int id = 0, line = 0;
			for (int pg = 0; pg < pages.length; pg++) {
				for (int l = 1; l <= 30; l++) {
					line++;
					StringBuilder p = new StringBuilder("<w:p><w:pPr>" + (pg > 0 && l == 1 ? "<w:pageBreakBefore/>" : "") + ppr
							+ "</w:pPr>" + cbRun(String.format("L%03d ", line)));
					if (l > 1) {
						p.append(cbRun("comment-mix-" + v + " line without a comment."));
					} else {
						int n = pages[pg][0], paras = pages[pg][1];
						p.append(cbRun("the "));
						for (int k = 1; k <= n; k++) p.append(cbStart(id + k));
						p.append(cbRun("anchor"));
						for (int k = 0; k < n; k++) {
							id++;
							p.append(cbEnd(id)).append(cbRef(id));
							comments.append("<w:comment w:id=\"").append(id).append("\" w:author=\"Alice Probe\" w:date=\"")
									.append(CB_DATE).append("\" w:initials=\"AP\">");
							String last = null;
							for (int q = 0; q < paras; q++) {
								last = String.format("1A%02X%04X", id, q + 1);
								comments.append("<w:p w14:paraId=\"").append(last).append("\" w14:textId=\"77777777\"><w:pPr>");
								if (v.equals("hebrew")) comments.append("<w:bidi/>");
								comments.append("<w:pStyle w:val=\"").append(textId).append("\"/>");
								if (v.equals("mark")) comments.append("<w:rPr><w:rFonts w:ascii=\"Verdana\" w:hAnsi=\"Verdana\" w:cs=\"Verdana\"/></w:rPr>");
								comments.append("</w:pPr>");
								if (q == 0) comments.append("<w:r><w:rPr><w:rStyle w:val=\"").append(refId).append("\"/></w:rPr><w:annotationRef/></w:r>");
								comments.append(cmParagraph(v, id, q, paras, k));
								comments.append("</w:p>");
							}
							comments.append("</w:comment>");
							ex.append("<w15:commentEx w15:paraId=\"").append(last).append("\" w15:done=\"0\"/>");
						}
						p.append(cbRun(" of " + n + " comments of " + paras + (paras == 1 ? " paragraph." : " paragraphs.")));
					}
					body.append(p).append("</w:p>");
				}
			}
			for (Object o : rawBlocks(body.toString())) d.mdp().getContent().add(o);
			String cx = "<w:comments " + W_NS + " xmlns:w14=\"http://schemas.microsoft.com/office/word/2010/wordml\">"
					+ comments + "</w:comments>";
			org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart cp = new org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart();
			Object o = org.docx4j.XmlUtils.unmarshalString(cx, org.docx4j.jaxb.Context.jc, org.docx4j.wml.Comments.class);
			if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
			cp.setJaxbElement((org.docx4j.wml.Comments) o);
			d.mdp().addTargetPart(cp);
			org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart cep = new org.docx4j.openpackaging.parts.WordprocessingML.CommentsExtendedPart();
			Object e = org.docx4j.XmlUtils.unmarshalString("<w15:commentsEx xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\">"
					+ ex + "</w15:commentsEx>", org.docx4j.jaxb.Context.jc, org.docx4j.w15.CTCommentsEx.class);
			if (e instanceof jakarta.xml.bind.JAXBElement) e = ((jakarta.xml.bind.JAXBElement<?>) e).getValue();
			cep.setJaxbElement((org.docx4j.w15.CTCommentsEx) e);
			d.mdp().addTargetPart(cep);
			return d.pkg();
		});
	}

	/** The runs of paragraph q (of paras) of comment id, the k'th on its line, in comment-mix-&lt;v&gt;. */
	private static String cmParagraph(String v, int id, int q, int paras, int k) {
		String tag = String.format("C%d.%d ", id, q + 1);
		switch (v) {
		case "line1": case "line2": case "line3": {
			int at = v.equals("line1") ? 0 : v.equals("line2") ? 1 : 2;
			if (paras == 1 || q == at) return cmRun(null, null, tag + "one ") + cmRun("Verdana", null, "Verdana") + cmRun(null, null, " word");
			return cmRun(null, null, tag + "plain words here");
		}
		case "all-verdana": return cmRun("Verdana", null, tag + "all in Verdana");
		case "verdana-115": return cmRun("Verdana", "24", tag + "Verdana at 12pt");
		case "br-tab":
			if (q > 0) return cmRun(null, null, tag + "plain words here");
			return cmRun(null, null, tag + "before") + "<w:r><w:br/></w:r>" + cmRun(null, null, "after the break")
					+ "<w:r><w:tab/></w:r>" + cmRun(null, null, "tabbed");
		case "field":
			if (q > 0) return cmRun(null, null, tag + "plain words here");
			return cmRun(null, null, tag) + "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>"
					+ "<w:r><w:instrText xml:space=\"preserve\"> QUOTE \"Quoted result\" </w:instrText></w:r>"
					+ "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + cmRun(null, null, "Quoted result")
					+ "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>" + cmRun(null, null, " after");
		case "localised": case "mark": case "rm-288": case "rm-360": return cmRun(null, null, tag + "plain words here");
		case "hebrew":
			return "<w:r><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/><w:rtl/></w:rPr><w:t xml:space=\"preserve\">"
					+ "הערה " + (id) + "." + (q + 1) + " של בדיקה</w:t></w:r>";
		case "long-token": {
			if (k == 1 || k == 3) {
				StringBuilder t = new StringBuilder(tag);
				int len = k == 1 ? 150 : 300;
				while (t.length() < len) t.append("abcdefghij");
				return cmRun(null, null, t.substring(0, len));
			}
			return cmRun(null, null, tag + "one line");
		}
		default: throw new IllegalArgumentException(v);
		}
	}

	/** The variants of comment-ink-&lt;variant&gt; (docx4j CR-100 phase 3, bridge round gold-n10, one job each).  @since 17.3.9 */
	private static String[] commentInkVariants() {
		return new String[] { "palette", "revisions", "part-order", "names", "names-people", "resolved-mix", "overlap" };
	}

	private static String ciP(String content) {
		return "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>" + content + "</w:p>";
	}

	private static String ciIns(int id, String author, String t) {
		return "<w:ins w:id=\"" + id + "\" w:author=\"" + author + "\" w:date=\"" + CB_DATE + "\">" + cbRun(t) + "</w:ins>";
	}

	private static String ciDel(int id, String author, String t) {
		return "<w:del w:id=\"" + id + "\" w:author=\"" + author + "\" w:date=\"" + CB_DATE + "\">" + rDel(CB_RPR, t) + "</w:del>";
	}

	/** A comment's run in rPr's inner XML (with CB_RPR's face). */
	private static String ciRun(String rPr, String t) {
		return "<w:r><w:rPr>" + (rPr == null ? "" : rPr) + "</w:rPr><w:t xml:space=\"preserve\">" + esc(t) + "</w:t></w:r>";
	}

	/**
	 * comment-ink-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 3, bridge round gold-n10, markup inline, each variant a job of
	 * its own so that each opens in a fresh Word; Jason: "Gaps + probe round (Recommended)").  Which ink Word gives each
	 * author, and how a resolved comment, its thread and its runs are drawn.  The 118 commented ndb documents showed
	 * revision authors taking ink slots in body order, the empty author a fixed grey (605E5C), and "Name [2]" Name's ink,
	 * all in Words that had opened other documents first.  Letter, 1in margins, Liberation Serif 12pt.
	 * palette: 30 authors, one comment each, one a line: a fresh Word's inks in slot order, and where they repeat.
	 * revisions: a body meeting an insertion's author, a comment's, a deletion's, a comment's, a formatting change's and
	 * a comment's in one line, a comment's then an insertion's in another, then a comment's: whether revision authors
	 * take slots, and in which order.  part-order: comments.xml lists Carol, Bob, Alice; the body meets Alice, Bob,
	 * Carol.  names: comments by "", Erin Probe, "Erin Probe [2]", "Finn Probe [3]", Finn Probe, "erin probe" and Gail
	 * Probe, in that order, no people part; names-people: the same with a people part giving each a different
	 * presenceInfo, as Word's own " [2]" authors have.  resolved-mix: a resolved parent with an open reply, an open
	 * parent with a resolved reply, an open parent whose middle reply is resolved, and one comment of coloured runs
	 * (FF0000, the Hyperlink style, 00B050 bold, auto, a yellow highlight) open and again resolved.  overlap: ranges
	 * nested, crossing, sharing a start with the later reference first, a reply's range wider than its parent's, a
	 * resolved range holding an open one, three deep: which range's tint Word draws where they overlap.
	 */
	private static Probe commentInkProbe(String v) {
		return new Probe("comment-ink-" + v,
				"comment inks, threads and resolved forms (" + v + "): read each balloon's colours, brackets and tints",
				() -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			rawStyle(d, CB_STYLE_TEXT);
			rawStyle(d, CB_STYLE_BALLOON);
			List<CbComment> cs = new ArrayList<>();
			StringBuilder body = new StringBuilder(cbP(cbRun("comment-ink-" + v + ". " + CB_FILL)));
			String alice = "Alice Probe", bob = "Bob Probe", carol = "Carol Probe";
			switch (v) {
			case "palette":
				for (int i = 1; i <= 30; i++) {
					String a = String.format("Ink Author %02d", i);
					body.append(ciP(cbLive(i, a + " comments on ", "these words", ".")));
					cs.add(new CbComment(i, a, String.format("I%02d-", i), -1, false, "Comment by " + a + "."));
				}
				break;
			case "revisions":
				body.append(ciP(cbRun("First ") + ciIns(901, "Rev One", "inserted words") + cbRun(", then ")
						+ cbStart(1) + cbRun("a comment") + cbEnd(1) + cbRef(1) + cbRun(", then ") + ciDel(902, "Rev Two", "deleted words")
						+ cbRun(", then ") + cbStart(2) + cbRun("a comment") + cbEnd(2) + cbRef(2) + cbRun(".")));
				body.append(ciP(cbRun("A formatting change: ") + "<w:r><w:rPr>" + CB_RPR + "<w:b/><w:rPrChange w:id=\"903\" w:author=\"Rev Three\" w:date=\""
						+ CB_DATE + "\"><w:rPr>" + CB_RPR + "</w:rPr></w:rPrChange></w:rPr><w:t>now bold</w:t></w:r>" + cbRun(", then ")
						+ cbStart(3) + cbRun("a comment") + cbEnd(3) + cbRef(3) + cbRun(".")));
				body.append(ciP(cbStart(4) + cbRun("A comment") + cbEnd(4) + cbRef(4) + cbRun(" before ") + ciIns(904, "Rev Four", "an insertion")
						+ cbRun(" in one line.")));
				body.append(ciP(cbRun("And ") + cbStart(5) + cbRun("a last comment") + cbEnd(5) + cbRef(5) + cbRun(".")));
				cs.add(new CbComment(1, "Com One", "C1-", -1, false, "Comment by Com One, after Rev One's insertion."));
				cs.add(new CbComment(2, "Com Two", "C2-", -1, false, "Comment by Com Two, after Rev Two's deletion."));
				cs.add(new CbComment(3, "Com Three", "C3-", -1, false, "Comment by Com Three, after Rev Three's formatting."));
				cs.add(new CbComment(4, "Com Four", "C4-", -1, false, "Comment by Com Four, before Rev Four's insertion."));
				cs.add(new CbComment(5, "Com Five", "C5-", -1, false, "Comment by Com Five, last."));
				break;
			case "part-order":
				body.append(ciP(cbLive(1, "Alice Probe comments on ", "these words", ".")));
				body.append(ciP(cbLive(2, "Bob Probe comments on ", "these words", ".")));
				body.append(ciP(cbLive(3, "Carol Probe comments on ", "these words", ".")));
				cs.add(new CbComment(3, carol, "CP", -1, false, "A comment by Carol Probe, first in comments.xml."));
				cs.add(new CbComment(2, bob, "BP", -1, false, "A comment by Bob Probe."));
				cs.add(new CbComment(1, alice, "AP", -1, false, "A comment by Alice Probe, last in comments.xml."));
				break;
			case "names": case "names-people": {
				String[][] people = { { "", "" }, { "Erin Probe", "EP" }, { "Erin Probe [2]", "EP" }, { "Finn Probe [3]", "FP" },
					{ "Finn Probe", "FP" }, { "erin probe", "ep" }, { "Gail Probe", "GP" } };
				for (int i = 1; i <= people.length; i++) {
					String a = people[i - 1][0];
					body.append(ciP(cbLive(i, "Author \"" + a + "\" comments on ", "these words", ".")));
					cs.add(new CbComment(i, a, people[i - 1][1], -1, false, "A comment by \"" + a + "\"."));
				}
				if (v.equals("names-people")) {
					StringBuilder px = new StringBuilder("<w15:people xmlns:w15=\"http://schemas.microsoft.com/office/word/2012/wordml\">");
					String[][] presence = { { "Erin Probe", "Windows Live", "0000000000000a10" }, { "Erin Probe [2]", "None", "Erin Probe" },
						{ "Finn Probe [3]", "AD", "S-1-5-21-1000000000-2000000000-3000000000-1001" }, { "Finn Probe", "None", "Finn Probe" },
						{ "erin probe", "None", "erin probe" }, { "Gail Probe", "None", "Gail Probe" } };
					for (String[] p : presence) {
						px.append("<w15:person w15:author=\"").append(p[0]).append("\"><w15:presenceInfo w15:providerId=\"").append(p[1])
								.append("\" w15:userId=\"").append(p[2]).append("\"/></w15:person>");
					}
					px.append("</w15:people>");
					org.docx4j.openpackaging.parts.WordprocessingML.PeoplePart pp = new org.docx4j.openpackaging.parts.WordprocessingML.PeoplePart(
							new org.docx4j.openpackaging.parts.PartName("/word/people.xml"));
					Object o = org.docx4j.XmlUtils.unmarshalString(px.toString(), org.docx4j.jaxb.Context.jc, org.docx4j.w15.CTPeople.class);
					if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
					pp.setJaxbElement((org.docx4j.w15.CTPeople) o);
					d.mdp().addTargetPart(pp);
				}
				break;
			}
			case "resolved-mix": {
				rawStyle(d, "<w:style w:type=\"character\" w:styleId=\"Hyperlink\"><w:name w:val=\"Hyperlink\"/><w:basedOn w:val=\"DefaultParagraphFont\"/>"
						+ "<w:uiPriority w:val=\"99\"/><w:unhideWhenUsed/><w:rPr><w:color w:val=\"0563C1\" w:themeColor=\"hyperlink\"/><w:u w:val=\"single\"/></w:rPr></w:style>");
				// threads: {parent done, reply done...}
				boolean[][] threads = { { true, false }, { false, true }, { false, true, false } };
				int id = 0;
				for (int t = 0; t < threads.length; t++) {
					int first = id + 1;
					StringBuilder p = new StringBuilder(cbRun("Thread " + (t + 1) + " on "));
					for (int k = 0; k < threads[t].length; k++) p.append(cbStart(first + k));
					p.append(cbRun("these words"));
					for (int k = 0; k < threads[t].length; k++) p.append(cbEnd(first + k)).append(cbRef(first + k));
					p.append(cbRun("."));
					body.append(ciP(p.toString()));
					int parent = cs.size();
					for (int k = 0; k < threads[t].length; k++) {
						id++;
						boolean done = threads[t][k];
						String who = k % 2 == 0 ? alice : bob, ini = k % 2 == 0 ? "AP" : "BP";
						cs.add(new CbComment(id, who, ini, k == 0 ? -1 : parent, done,
								(k == 0 ? "Thread " + (t + 1) + "'s parent" : "Reply " + k) + (done ? ", resolved." : ", open.")));
					}
				}
				String runs = ciRun(null, "Plain, ") + ciRun("<w:color w:val=\"FF0000\"/>", "red FF0000, ")
						+ ciRun("<w:rStyle w:val=\"Hyperlink\"/>", "Hyperlink style, ") + ciRun("<w:b/><w:color w:val=\"00B050\"/>", "bold green 00B050, ")
						+ ciRun("<w:color w:val=\"auto\"/>", "auto, ") + ciRun("<w:highlight w:val=\"yellow\"/>", "yellow highlight.");
				for (int k = 0; k < 2; k++) {
					id++;
					body.append(ciP(cbLive(id, (k == 0 ? "Open" : "Resolved") + " coloured runs on ", "these words", ".")));
					cs.add(new CbComment(id, k == 0 ? alice : bob, k == 0 ? "AP" : "BP", -1, k == 1, runs));
				}
				break;
			}
			case "overlap": {
				// a: nested; b: crossing; c: a shared start, the later reference's start first; d: a reply's range wider than
				// its parent's; e: a resolved range holding an open one; f: three deep
				body.append(ciP(cbRun("a: ") + cbStart(1) + cbRun("outer ") + cbStart(2) + cbRun("inner") + cbEnd(2) + cbRef(2)
						+ cbRun(" outer") + cbEnd(1) + cbRef(1) + cbRun(" after.")));
				body.append(ciP(cbRun("b: ") + cbStart(3) + cbRun("first ") + cbStart(4) + cbRun("both") + cbEnd(3) + cbRef(3)
						+ cbRun(" second") + cbEnd(4) + cbRef(4) + cbRun(" after.")));
				body.append(ciP(cbRun("c: ") + cbStart(6) + cbStart(5) + cbRun("shared start") + cbEnd(5) + cbRef(5) + cbRun(" longer")
						+ cbEnd(6) + cbRef(6) + cbRun(" after.")));
				body.append(ciP(cbRun("d: ") + cbStart(7) + cbStart(8) + cbRun("the parent's words") + cbEnd(7) + cbRef(7)
						+ cbRun(" and the reply's") + cbEnd(8) + cbRef(8) + cbRun(" after.")));
				body.append(ciP(cbRun("e: ") + cbStart(9) + cbRun("resolved ") + cbStart(10) + cbRun("open") + cbEnd(10) + cbRef(10)
						+ cbRun(" resolved") + cbEnd(9) + cbRef(9) + cbRun(" after.")));
				body.append(ciP(cbRun("f: ") + cbStart(11) + cbRun("one ") + cbStart(12) + cbRun("two ") + cbStart(13) + cbRun("three")
						+ cbEnd(13) + cbRef(13) + cbRun(" two") + cbEnd(12) + cbRef(12) + cbRun(" one") + cbEnd(11) + cbRef(11) + cbRun(" after.")));
				cs.add(new CbComment(1, alice, "AP", -1, false, "a: the outer range."));
				cs.add(new CbComment(2, bob, "BP", -1, false, "a: the inner range."));
				cs.add(new CbComment(3, alice, "AP", -1, false, "b: the first range."));
				cs.add(new CbComment(4, bob, "BP", -1, false, "b: the second range."));
				cs.add(new CbComment(5, alice, "AP", -1, false, "c: the shorter range, started second."));
				cs.add(new CbComment(6, bob, "BP", -1, false, "c: the longer range, started first."));
				cs.add(new CbComment(7, alice, "AP", -1, false, "d: the parent."));
				cs.add(new CbComment(8, bob, "BP", 6, false, "d: its reply, over more words."));
				cs.add(new CbComment(9, alice, "AP", -1, true, "e: the resolved outer range."));
				cs.add(new CbComment(10, bob, "BP", -1, false, "e: the open inner range."));
				cs.add(new CbComment(11, alice, "AP", -1, false, "f: one."));
				cs.add(new CbComment(12, bob, "BP", -1, false, "f: two."));
				cs.add(new CbComment(13, carol, "CP", -1, false, "f: three."));
				break;
			}
			default:
				throw new IllegalArgumentException(v);
			}
			for (int i = 0; i < 2; i++) body.append(cbP(cbRun(CB_FILL)));
			for (Object o : rawBlocks(body.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	/** The variants of revision-mark-&lt;variant&gt; (docx4j CR-100 phase 7's measurements, one job each).  @since 17.3.9 */
	private static String[] revisionMarkVariants() {
		return new String[] {
			// a lone author's slot
			"lone", "lone-del", "lone-format",
			// which marks take the ink
			"marks", "table",
			// the change bar
			"bars", "bars-page-break", "bars-mirror", "bars-facing", "bars-parts", "bars-columns", "bars-margins",
			// the slots
			"authors-two", "authors-three", "authors-parts", "with-comments", "empty-author" };
	}

	private static int rmId;

	private static String rmAttrs(String author) {
		return " w:id=\"" + (++rmId) + "\" w:author=\"" + esc(author) + "\" w:date=\"" + CB_DATE + "\"";
	}

	private static String rmIns(String author, String t) {
		return "<w:ins" + rmAttrs(author) + ">" + cbRun(t) + "</w:ins>";
	}

	private static String rmDel(String author, String t) {
		return "<w:del" + rmAttrs(author) + ">" + rDel(CB_RPR, t) + "</w:del>";
	}

	/** A run made bold as a tracked formatting change. */
	private static String rmFmt(String author, String t) {
		return "<w:r><w:rPr>" + CB_RPR + "<w:b/><w:rPrChange" + rmAttrs(author) + "><w:rPr>" + CB_RPR + "</w:rPr></w:rPrChange></w:rPr>"
				+ "<w:t xml:space=\"preserve\">" + esc(t) + "</w:t></w:r>";
	}

	/** Text moved from here (from) or to here, as a move named name. */
	private static String rmMove(boolean from, String author, String name, String t) {
		String e = from ? "moveFrom" : "moveTo";
		int range = ++rmId;
		return "<w:" + e + "RangeStart w:id=\"" + range + "\" w:author=\"" + esc(author) + "\" w:date=\"" + CB_DATE + "\" w:name=\"" + name + "\"/>"
				+ "<w:" + e + rmAttrs(author) + ">" + cbRun(t) + "</w:" + e + "><w:" + e + "RangeEnd w:id=\"" + range + "\"/>";
	}

	/** A paragraph mark's revision (ins, del, moveFrom, moveTo), as w:pPr's w:rPr. */
	private static String rmMark(String kind, String author) {
		return "<w:rPr><w:" + kind + rmAttrs(author) + "/>" + CB_RPR + "</w:rPr>";
	}

	/** A paragraph of single lines 1.15 apart with no space after, pPr's inner XML (or none) after its spacing. */
	private static String rmP(String pPr, String content) {
		return "<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/>" + (pPr == null ? "" : pPr)
				+ "</w:pPr>" + content + "</w:p>";
	}

	private static String rmTc(int w, String tcPr, String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"" + w + "\" w:type=\"dxa\"/>" + (tcPr == null ? "" : tcPr) + "</w:tcPr>" + content + "</w:tc>";
	}

	/** A bordered fixed table of n columns of w twips, indented ind, its rows as given. */
	private static String rmTbl(int n, int w, int ind, String rows) {
		StringBuilder grid = new StringBuilder();
		for (int i = 0; i < n; i++) grid.append("<w:gridCol w:w=\"").append(w).append("\"/>");
		return "<w:tbl><w:tblPr><w:tblW w:w=\"" + n * w + "\" w:type=\"dxa\"/>" + (ind == 0 ? "" : "<w:tblInd w:w=\"" + ind + "\" w:type=\"dxa\"/>")
				+ "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\"/><w:left w:val=\"single\" w:sz=\"4\"/><w:bottom w:val=\"single\" w:sz=\"4\"/>"
				+ "<w:right w:val=\"single\" w:sz=\"4\"/><w:insideH w:val=\"single\" w:sz=\"4\"/><w:insideV w:val=\"single\" w:sz=\"4\"/></w:tblBorders>"
				+ "<w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid>" + grid + "</w:tblGrid>" + rows + "</w:tbl>";
	}

	/**
	 * revision-mark-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 7's "to measure first", markup inline, each variant a job of
	 * its own so that each opens in a fresh Word; Jason: "start building CR-100 phase 7").  What Word prints for tracked
	 * changes with All Markup and the revisions inline: which marks are drawn in their author's ink, which slot an author
	 * takes, and the bar beside each changed line.  docx4j (17.3.9) draws insertions blue and underlined, deletions red
	 * and struck through, and no bars.  Letter, 1in margins, Liberation Serif 12pt, unless the variant says otherwise;
	 * every case is a labelled line, so that a mark or a bar is found by its line's text.
	 * <p>A lone author's slot.  lone: one author's insertion (L1), deletion (L2), an unchanged line (L3) and both in one
	 * line (L4): whether a lone author takes the first ink (D13438), and the bar of a one-line change.  lone-del: a
	 * document whose only revision is a deletion.  lone-format: one whose only revisions are a run made bold (L1) and a
	 * paragraph centred (L2): the slot where no ink is drawn in the text, and the bar beside a formatting-only change.
	 * <p>Which marks take the ink.  marks: Rev One inserts a word (M0, the first slot), then Rev Two makes every other
	 * change, so a mark in Rev Two's ink is the second slot's and no fixed colour: inserted (M1) and deleted (M2) text;
	 * text moved from (M3) and to (M4) within a line; a deleted (M5) and an inserted (M6) paragraph mark; an insertion in
	 * a red run and in an underlined run, a deletion in a struck run (M7); a run made bold (M8); a paragraph set right
	 * (M9); a paragraph deleted with its mark (M10) and inserted with its mark (M11); a paragraph moved from (M12) and to
	 * (M13) with its mark.  table: Rev One's insertion (T0), then Rev Two's: table A's inserted row, deleted row, and a
	 * row with an insertion in its first cell, a deletion in its second and a run made bold in its third; table B's
	 * inserted cell and table C's deleted cell (the middle one of three); table D, indented an inch, an insertion in its
	 * second column: the ink of rows and cells, their shading, and where the bar of a change inside a table is drawn.
	 * <p>The change bar, one author.  bars: a change in the second line only of a paragraph of five (B1); an insertion
	 * running from the second line to the fourth (B2); two changed paragraphs 10pt apart (B3, B4: one bar or two); a
	 * changed line indented an inch (B5), hanging half an inch into the margin (B6), in 24pt (B7), double spaced (B8); a
	 * deleted paragraph mark alone (B9); an inserted empty paragraph (B10); a run made bold (B11); a paragraph centred
	 * (B12); a changed line set right (B13) and one with 24pt before it (B14).  bars-page-break: an inserted paragraph of
	 * about nine lines over the foot of page 1 (PB1), then a deleted one on page 2 (PB2).  bars-mirror: w:mirrorMargins,
	 * inside 1.5in and outside 0.5in, a changed line and a changed second line on each of three pages: which side the bar
	 * takes on odd and even pages.  bars-facing: the same with w:evenAndOddHeaders and no mirrorMargins (left 1.5in,
	 * right 0.5in).  bars-parts: an insertion in the header (H1), the body (L1) and a footnote (N1), a
	 * deletion in the body (L3) and the footer (F1).  bars-columns: two columns, a changed line in each (C1,
	 * C2) and a changed second line in the second (C3).  bars-margins: three sections, each a page with a changed line
	 * and a changed second line: left margin 0.5in, left margin 2in, and Letter landscape with 1in: the bar's x against
	 * the margin.
	 * <p>The slots.  authors-two: Author A deletes (L1), Author B inserts (L2), B then A in one line (L3), A's insertion
	 * touching B's (L4).  authors-three: A inserts (L1), B deletes (L2), C makes a run bold (L3), C inserts (L4), B
	 * inserts (L5), A deletes (L6), all three in one line (L7): slots in body order, and the bar's colour beside a line
	 * two authors changed.  authors-parts: insertions by Head Author in the header, Body One in the body (L1), Note
	 * Author in a footnote referenced from L2, Body Two's deletion (L3), Foot Author in the footer: where the other
	 * parts' authors come in the order.  with-comments: Alice inserts (L1) and comments (L2); Bob only comments (L3);
	 * Carol comments (L4) before she inserts (L5); Dave deletes (L6); Alice deletes (L7); comments.xml lists Carol's,
	 * Bob's, Alice's: the slots revisions and comments share, a balloon against its author's marks, and the bar on a
	 * page scaled for the pane.  empty-author: an insertion (L1), a deletion (L2) and a run made bold (L3) by the author
	 * "", then Named One's insertion (L4) and deletion (L5): whether the empty author's marks are 605E5C and Named One
	 * still takes the first slot.
	 */
	private static Probe revisionMarkProbe(String v) {
		return new Probe("revision-mark-" + v,
				"tracked changes with markup inline (" + v + "): read each mark's colour and decoration and each change bar's "
				+ "x, width, colour and extent",
				() -> {
			Doc d = Doc.create(15);
			int left = 1440, right = 1440;
			if (v.equals("bars-mirror") || v.equals("bars-facing")) { left = 2160; right = 720; }
			if (v.equals("bars-margins")) left = 720;
			d.pageGeometry(12240, 15840, false, 1440, right, 1440, left);
			d.sectPr().getPgSz().setCode(null);
			rmId = 1000;
			List<CbComment> cs = new ArrayList<>();
			String one = "Rev One", two = "Rev Two";
			String fill = rmP(null, cbRun(CB_FILL));
			cbAdd(d, cbP(cbRun("revision-mark-" + v + ".")));
			StringBuilder body = new StringBuilder();
			switch (v) {
			case "lone": {
				String a = "Solo Reviser";
				body.append(rmP(null, cbRun("L1 a line with ") + rmIns(a, "inserted words") + cbRun(" in it.")));
				body.append(rmP(null, cbRun("L2 a line with ") + rmDel(a, "deleted words") + cbRun(" in it.")));
				body.append(rmP(null, cbRun("L3 an unchanged line.")));
				body.append(rmP(null, cbRun("L4 a line with ") + rmIns(a, "inserted") + cbRun(" and ") + rmDel(a, "deleted") + cbRun(" words.")));
				body.append(fill).append(fill);
				break;
			}
			case "lone-del":
				body.append(rmP(null, cbRun("L1 a line with ") + rmDel("Only Deleter", "deleted words") + cbRun(" in it.")));
				body.append(rmP(null, cbRun("L2 an unchanged line.")));
				body.append(fill).append(fill);
				break;
			case "lone-format": {
				String a = "Only Formatter";
				body.append(rmP(null, cbRun("L1 a line with a run ") + rmFmt(a, "made bold") + cbRun(" in it.")));
				body.append(rmP("<w:jc w:val=\"center\"/><w:pPrChange" + rmAttrs(a) + "><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" "
						+ "w:lineRule=\"auto\"/></w:pPr></w:pPrChange>", cbRun("L2 a paragraph centred.")));
				body.append(rmP(null, cbRun("L3 an unchanged line.")));
				body.append(fill).append(fill);
				break;
			}
			case "marks": {
				String oldPPr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>";
				body.append(rmP(null, cbRun("M0 Rev One's ") + rmIns(one, "inserted word") + cbRun(".")));
				body.append(rmP(null, cbRun("M1 text ") + rmIns(two, "inserted here") + cbRun(".")));
				body.append(rmP(null, cbRun("M2 text ") + rmDel(two, "deleted here") + cbRun(".")));
				body.append(rmP(null, cbRun("M3 text ") + rmMove(true, two, "moveA", "moved from here ") + cbRun("in this line.")));
				body.append(rmP(null, cbRun("M4 text ") + rmMove(false, two, "moveA", "moved to here ") + cbRun("in this line.")));
				body.append(rmP(rmMark("del", two), cbRun("M5 a paragraph whose mark is deleted,")));
				body.append(rmP(null, cbRun("M5b and the paragraph it joins.")));
				body.append(rmP(rmMark("ins", two), cbRun("M6 a paragraph whose mark is inserted,")));
				body.append(rmP(null, cbRun("M6b and the paragraph it was split from.")));
				body.append(rmP(null, cbRun("M7 ") + "<w:ins" + rmAttrs(two) + ">" + r(CB_RPR + "<w:color w:val=\"00B050\"/>", "inserted green")
						+ "</w:ins>" + cbRun(", ") + "<w:ins" + rmAttrs(two) + ">" + r(CB_RPR + "<w:u w:val=\"single\"/>", "inserted underlined")
						+ "</w:ins>" + cbRun(", ") + "<w:del" + rmAttrs(two) + ">" + rDel(CB_RPR + "<w:strike/>", "deleted struck") + "</w:del>"
						+ cbRun(", ") + "<w:del" + rmAttrs(two) + ">" + rDel(CB_RPR + "<w:color w:val=\"00B050\"/>", "deleted green") + "</w:del>"
						+ cbRun(".")));
				body.append(rmP(null, cbRun("M8 a run ") + rmFmt(two, "made bold") + cbRun(".")));
				body.append(rmP("<w:jc w:val=\"right\"/><w:pPrChange" + rmAttrs(two) + ">" + oldPPr + "</w:pPrChange>",
						cbRun("M9 a paragraph set right.")));
				body.append(rmP(rmMark("del", two), rmDel(two, "M10 a paragraph deleted with its mark.")));
				body.append(rmP(rmMark("ins", two), rmIns(two, "M11 a paragraph inserted with its mark.")));
				body.append(rmP(rmMark("moveFrom", two), rmMove(true, two, "moveB", "M12 a paragraph moved from here with its mark.")));
				body.append(rmP(null, cbRun("M12b an unchanged line between.")));
				body.append(rmP(rmMark("moveTo", two), rmMove(false, two, "moveB", "M13 a paragraph moved to here with its mark.")));
				body.append(rmP(null, cbRun("M14 an unchanged line.")));
				body.append(fill);
				break;
			}
			case "table": {
				body.append(rmP(null, cbRun("T0 Rev One's ") + rmIns(one, "inserted word") + cbRun(".")));
				body.append(rmP(null, cbRun("Table A: rows.")));
				String plain = "<w:tr>" + rmTc(3120, null, rmP(null, cbRun("A1 a row"))) + rmTc(3120, null, rmP(null, cbRun("cell")))
						+ rmTc(3120, null, rmP(null, cbRun("cell"))) + "</w:tr>";
				String trIns = "<w:tr><w:trPr><w:ins" + rmAttrs(two) + "/></w:trPr>"
						+ rmTc(3120, null, rmP(rmMark("ins", two), rmIns(two, "A2 an inserted row")))
						+ rmTc(3120, null, rmP(rmMark("ins", two), rmIns(two, "cell")))
						+ rmTc(3120, null, rmP(rmMark("ins", two), rmIns(two, "cell"))) + "</w:tr>";
				String trDel = "<w:tr><w:trPr><w:del" + rmAttrs(two) + "/></w:trPr>"
						+ rmTc(3120, null, rmP(rmMark("del", two), rmDel(two, "A3 a deleted row")))
						+ rmTc(3120, null, rmP(rmMark("del", two), rmDel(two, "cell")))
						+ rmTc(3120, null, rmP(rmMark("del", two), rmDel(two, "cell"))) + "</w:tr>";
				String trText = "<w:tr>" + rmTc(3120, null, rmP(null, cbRun("A4 ") + rmIns(two, "inserted")))
						+ rmTc(3120, null, rmP(null, cbRun("A4 ") + rmDel(two, "deleted")))
						+ rmTc(3120, null, rmP(null, cbRun("A4 ") + rmFmt(two, "made bold"))) + "</w:tr>";
				String last = "<w:tr>" + rmTc(3120, null, rmP(null, cbRun("A5 a row"))) + rmTc(3120, null, rmP(null, cbRun("cell")))
						+ rmTc(3120, null, rmP(null, cbRun("A5 ") + rmIns(two, "inserted"))) + "</w:tr>";
				body.append(rmTbl(3, 3120, 0, plain + trIns + trDel + trText + last));
				String[] marks = { "cellIns", "cellDel" };
				for (int k = 0; k < 2; k++) {
					String t = k == 0 ? "B" : "C";
					body.append(rmP(null, cbRun("Table " + t + ": " + (k == 0 ? "an inserted" : "a deleted") + " cell.")));
					String tc = rmTc(3120, null, rmP(null, cbRun(t + " cell")));
					body.append(rmTbl(3, 3120, 0, "<w:tr>" + tc + rmTc(3120, "<w:" + marks[k] + rmAttrs(two) + "/>",
							rmP(null, cbRun(t + " marked cell"))) + tc + "</w:tr><w:tr>" + tc + tc + tc + "</w:tr>"));
				}
				body.append(rmP(null, cbRun("Table D: indented an inch.")));
				body.append(rmTbl(2, 2880, 1440, "<w:tr>" + rmTc(2880, null, rmP(null, cbRun("D1 cell")))
						+ rmTc(2880, null, rmP(null, cbRun("D1 ") + rmIns(two, "inserted"))) + "</w:tr><w:tr>"
						+ rmTc(2880, null, rmP(null, cbRun("D2 cell"))) + rmTc(2880, null, rmP(null, cbRun("D2 cell"))) + "</w:tr>"));
				body.append(rmP(null, cbRun("After the tables, an unchanged line.")));
				break;
			}
			case "bars": {
				String oldPPr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>";
				body.append(rmP(null, cbRun("B1 " + CB_FILL + " ") + rmIns(one, "B1CHANGED") + cbRun(" " + CB_FILL + " " + CB_FILL)));
				body.append(rmP(null, cbRun("B2 " + CB_FILL + " ") + rmIns(one, "B2START " + CB_FILL + " B2END") + cbRun(" " + CB_FILL)));
				body.append(cbP(cbRun("B3 a changed paragraph, ") + rmIns(one, "10pt above the next") + cbRun(".")));
				body.append(cbP(cbRun("B4 a changed paragraph, ") + rmIns(one, "10pt below the last") + cbRun(".")));
				body.append(rmP("<w:ind w:left=\"1440\"/>", cbRun("B5 indented an inch, ") + rmIns(one, "changed") + cbRun(".")));
				body.append(rmP("<w:ind w:left=\"0\" w:hanging=\"720\"/>", cbRun("B6 hanging half an inch into the margin, ") + rmIns(one, "changed")
						+ cbRun(".")));
				String big = "<w:rFonts w:ascii=\"" + Doc.SERIF + "\" w:hAnsi=\"" + Doc.SERIF + "\"/><w:sz w:val=\"48\"/>";
				body.append(rmP(null, r(big, "B7 in 24pt, ") + "<w:ins" + rmAttrs(one) + ">" + r(big, "changed") + "</w:ins>" + r(big, ".")));
				body.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"480\" w:lineRule=\"auto\"/></w:pPr>"
						+ cbRun("B8 double spaced, ") + rmIns(one, "changed") + cbRun(".") + "</w:p>");
				body.append(rmP(rmMark("del", one), cbRun("B9 a paragraph whose mark alone is deleted,")));
				body.append(rmP(null, cbRun("B9b and the paragraph it joins.")));
				body.append(rmP(rmMark("ins", one), ""));
				body.append(rmP(null, cbRun("B10 the line above is an inserted empty paragraph.")));
				body.append(rmP(null, cbRun("B11 a run ") + rmFmt(one, "made bold") + cbRun(".")));
				body.append(rmP("<w:jc w:val=\"center\"/><w:pPrChange" + rmAttrs(one) + ">" + oldPPr + "</w:pPrChange>",
						cbRun("B12 a paragraph centred.")));
				body.append(rmP("<w:jc w:val=\"right\"/>", cbRun("B13 set right, ") + rmIns(one, "changed") + cbRun(".")));
				body.append("<w:p><w:pPr><w:spacing w:before=\"480\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>"
						+ cbRun("B14 with 24pt before it, ") + rmIns(one, "changed") + cbRun(".") + "</w:p>");
				body.append(rmP(null, cbRun("B15 an unchanged line.")));
				break;
			}
			case "bars-page-break":
				for (int i = 1; i <= 34; i++) body.append(rmP(null, cbRun(String.format("P%02d an unchanged line.", i))));
				body.append(rmP(rmMark("ins", one), rmIns(one, "PB1 an inserted paragraph over the foot of the page. " + CB_FILL + " " + CB_FILL
						+ " " + CB_FILL + " " + CB_FILL + " " + CB_FILL + " PB1END")));
				body.append(rmP(null, cbRun("P35 an unchanged line.")));
				body.append(rmP(rmMark("del", one), rmDel(one, "PB2 a deleted paragraph. " + CB_FILL + " PB2END")));
				body.append(rmP(null, cbRun("P36 an unchanged line.")));
				break;
			case "bars-mirror": case "bars-facing": {
				org.docx4j.wml.CTSettings settings = d.mdp().getDocumentSettingsPart().getContents();
				if (v.equals("bars-mirror")) settings.setMirrorMargins(new BooleanDefaultTrue());
				else settings.setEvenAndOddHeaders(new BooleanDefaultTrue());
				for (int pg = 1; pg <= 3; pg++) {
					body.append(rmP(null, cbRun("G" + pg + " page " + pg + ", a line ") + rmIns(one, "changed") + cbRun(".")));
					body.append(rmP(null, cbRun("G" + pg + "b an unchanged line.")));
					body.append(rmP(null, cbRun("G" + pg + "c " + CB_FILL + " ") + rmDel(one, "G" + pg + "DELETED") + cbRun(" " + CB_FILL)
							+ (pg < 3 ? CB_PAGE_BREAK : "")));
				}
				break;
			}
			case "bars-parts": case "authors-parts": {
				boolean authors = v.equals("authors-parts");
				String head = authors ? "Head Author" : one, b1 = authors ? "Body One" : one, note = authors ? "Note Author" : one,
						b2 = authors ? "Body Two" : one, foot = authors ? "Foot Author" : one;
				d.addHeader(HdrFtrRef.DEFAULT, List.of(rawP(CB_PPR + cbRun("H1 the header, ") + rmIns(head, "an insertion") + cbRun("."))));
				d.addFooter(HdrFtrRef.DEFAULT, List.of(rawP(CB_PPR + cbRun("F1 the footer, ")
						+ (authors ? rmIns(foot, "an insertion") : rmDel(foot, "a deletion")) + cbRun("."))));
				cbAdd(d, rmP(null, cbRun("L1 the body, ") + rmIns(b1, "an insertion") + cbRun(".")));
				P p = rawP("<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>"
						+ cbRun("L2 an unchanged line with a footnote"));
				p.getContent().add(d.footnoteRef(List.of(rawP("<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
						+ cbRun(" N1 the footnote, ") + rmIns(note, "an insertion") + cbRun(".")))));
				d.mdp().getContent().add(p);
				d.finishFootnotes();
				body.append(rmP(null, cbRun("L3 the body, ") + rmDel(b2, "a deletion") + cbRun(".")));
				body.append(rmP(null, cbRun("L4 an unchanged line.")));
				body.append(fill).append(fill);
				break;
			}
			case "bars-columns":
				d.equalColumns(2, 720);
				body.append(rmP(null, cbRun("C1 the first column, a line ") + rmIns(one, "changed") + cbRun(".")));
				body.append(rmP(null, cbRun("C1b " + CB_FILL)));
				body.append(rmP(null, cbRun("C1c an unchanged line.") + "<w:r><w:br w:type=\"column\"/></w:r>"));
				body.append(rmP(null, cbRun("C2 the second column, a line ") + rmIns(one, "changed") + cbRun(".")));
				body.append(rmP(null, cbRun("C2b an unchanged line.")));
				body.append(rmP(null, cbRun("C3 " + CB_FILL.substring(0, 60) + " ") + rmDel(one, "C3DELETED") + cbRun(" " + CB_FILL)));
				break;
			case "bars-margins": {
				String[] names = { "S1 left margin 0.5in", "S2 left margin 2in", "S3 landscape, left margin 1in" };
				for (int s = 0; s < 3; s++) {
					String id = "S" + (s + 1);
					StringBuilder sec = new StringBuilder();
					sec.append(rmP(null, cbRun(names[s] + ", a line ") + rmIns(one, "changed") + cbRun(".")));
					sec.append(rmP(null, cbRun(id + "b an unchanged line.")));
					sec.append(rmP(null, cbRun(id + "c " + CB_FILL + " ") + rmDel(one, id + "DELETED") + cbRun(" " + CB_FILL)));
					cbAdd(d, sec.toString());
					if (s == 2) break;
					d.endSection("nextPage", 0);
					if (s == 0) d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 2880);
					else d.pageGeometry(15840, 12240, true, 1440, 1440, 1440, 1440);
					d.sectPr().getPgSz().setCode(null);
				}
				break;
			}
			case "authors-two": {
				String a = "Author A", b = "Author B";
				body.append(rmP(null, cbRun("L1 Author A's ") + rmDel(a, "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L2 Author B's ") + rmIns(b, "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L3 Author B's ") + rmIns(b, "inserted") + cbRun(" then Author A's ") + rmIns(a, "inserted")
						+ cbRun(" words.")));
				body.append(rmP(null, cbRun("L4 touching: ") + rmIns(a, "Author A's") + rmIns(b, "Author B's") + cbRun(".")));
				body.append(rmP(null, cbRun("L5 an unchanged line.")));
				body.append(fill).append(fill);
				break;
			}
			case "authors-three": {
				String a = "Author A", b = "Author B", c = "Author C";
				body.append(rmP(null, cbRun("L1 Author A's ") + rmIns(a, "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L2 Author B's ") + rmDel(b, "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L3 Author C's run ") + rmFmt(c, "made bold") + cbRun(".")));
				body.append(rmP(null, cbRun("L4 Author C's ") + rmIns(c, "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L5 Author B's ") + rmIns(b, "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L6 Author A's ") + rmDel(a, "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L7 Author C's ") + rmIns(c, "inserted") + cbRun(", Author B's ") + rmDel(b, "deleted")
						+ cbRun(", Author A's ") + rmIns(a, "inserted") + cbRun(".")));
				body.append(rmP(null, cbRun("L8 an unchanged line.")));
				body.append(fill).append(fill);
				break;
			}
			case "with-comments": {
				String alice = "Alice Probe", bob = "Bob Probe", carol = "Carol Probe", dave = "Dave Probe";
				rawStyle(d, CB_STYLE_REF);
				rawStyle(d, CB_STYLE_TEXT);
				rawStyle(d, CB_STYLE_BALLOON);
				body.append(rmP(null, cbRun("L1 Alice Probe's ") + rmIns(alice, "inserted words") + cbRun(".")));
				body.append(rmP(null, cbLive(1, "L2 Alice Probe comments on ", "these words", ".")));
				body.append(rmP(null, cbLive(2, "L3 Bob Probe comments on ", "these words", ".")));
				body.append(rmP(null, cbLive(3, "L4 Carol Probe comments on ", "these words", ".")));
				body.append(rmP(null, cbRun("L5 Carol Probe's ") + rmIns(carol, "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L6 Dave Probe's ") + rmDel(dave, "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L7 Alice Probe's ") + rmDel(alice, "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L8 an unchanged line.")));
				body.append(fill).append(fill);
				cs.add(new CbComment(3, carol, "CP", -1, false, "A comment by Carol Probe, first in comments.xml."));
				cs.add(new CbComment(2, bob, "BP", -1, false, "A comment by Bob Probe, who revises nothing."));
				cs.add(new CbComment(1, alice, "AP", -1, false, "A comment by Alice Probe, last in comments.xml."));
				break;
			}
			case "empty-author":
				body.append(rmP(null, cbRun("L1 the empty author's ") + rmIns("", "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L2 the empty author's ") + rmDel("", "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L3 the empty author's run ") + rmFmt("", "made bold") + cbRun(".")));
				body.append(rmP(null, cbRun("L4 Named One's ") + rmIns("Named One", "inserted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L5 Named One's ") + rmDel("Named One", "deleted words") + cbRun(".")));
				body.append(rmP(null, cbRun("L6 an unchanged line.")));
				body.append(fill).append(fill);
				break;
			default:
				throw new IllegalArgumentException(v);
			}
			cbAdd(d, body.toString());
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	/** The variants of comment-table-&lt;variant&gt; (docx4j CR-100 phase 1, round gold-n5 and Mac run 2).  @since 17.3.9 */
	private static String[] commentTableVariants() {
		return new String[] { "cell-to-body", "cell-to-body-reply", "corpus-shape", "cell-to-next-text", "cell-to-next-first",
			"cell-to-next-after-bookmark", "before-to-cell", "before-to-cell-level", "before-to-body-after-table", "cell-to-cell",
			"body-control" };
	}

	private static String ctTc(String content) {
		return "<w:tc><w:tcPr><w:tcW w:w=\"4680\" w:type=\"dxa\"/></w:tcPr>" + content + "</w:tc>";
	}

	private static String ctTbl(String rows) {
		return "<w:tbl><w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/><w:tblBorders><w:top w:val=\"single\" w:sz=\"4\"/>"
				+ "<w:left w:val=\"single\" w:sz=\"4\"/><w:bottom w:val=\"single\" w:sz=\"4\"/><w:right w:val=\"single\" w:sz=\"4\"/>"
				+ "<w:insideH w:val=\"single\" w:sz=\"4\"/><w:insideV w:val=\"single\" w:sz=\"4\"/></w:tblBorders><w:tblLayout w:type=\"fixed\"/>"
				+ "</w:tblPr><w:tblGrid><w:gridCol w:w=\"4680\"/><w:gridCol w:w=\"4680\"/></w:tblGrid>" + rows + "</w:tbl>";
	}

	/**
	 * comment-table-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 1, bridge round gold-n5 and Word for Mac run 2; Jason: "do the
	 * follow-up tests for comment ranges that cross a table, run on Windows and the Mac").  Word for Mac 16.115.3 and
	 * Word for Windows drew every referenced comment in gold-n3's probes, while the bench's Mac PDFs leave out comments
	 * whose range starts in a table cell and ends at body level after the table (04a44a5b5d, df097720f7, with a reply on
	 * the dead parent).  Each variant puts one comment's range (two for the reply shapes) across a two-by-two table:
	 * cell-to-body (start in a cell, end at body level after the table, the reference opening the next paragraph);
	 * cell-to-body-reply (and a reply, its end after the parent's reference); corpus-shape (that, in a shaded first row,
	 * with a page break after the references, as the corpus documents have it); cell-to-next-text, cell-to-next-first,
	 * cell-to-next-after-bookmark (the end in the next paragraph after text, first in it, after a bookmark start only);
	 * before-to-cell (start before the table, end in a cell after text); before-to-cell-level (the end at cell level after
	 * the cell's paragraph); before-to-body-after-table; cell-to-cell (start in one cell, end in the next); body-control
	 * (gold-n3's dead-body shape, no table).  Letter, 1in margins, Liberation Serif 12pt.  Read: which comments get a
	 * balloon, and whether the pane is drawn.
	 */
	private static Probe commentTableProbe(String v) {
		return new Probe("comment-table-" + v,
				"a comment range across a table (" + v + "): read which comments get a balloon and whether the pane is drawn",
				() -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			rawStyle(d, CB_STYLE_TEXT);
			rawStyle(d, CB_STYLE_BALLOON);
			List<CbComment> cs = new ArrayList<>();
			cs.add(new CbComment(1, "Alice Probe", "AP", -1, false, "The comment across the table."));
			StringBuilder b = new StringBuilder(cbP(cbRun("comment-table-" + v + ". " + CB_FILL)));
			String plainRow = "<w:tr>" + ctTc(cbP(cbRun("Row two, cell one."))) + ctTc(cbP(cbRun("Row two, cell two."))) + "</w:tr>";
			String after = cbRun("The paragraph after the table. " + CB_FILL);
			switch (v) {
			case "cell-to-body":
				b.append(ctTbl("<w:tr>" + ctTc(cbP(cbStart(1) + cbRun("Cell text where the range starts."))) + ctTc(cbP(cbRun("Other cell.")))
						+ "</w:tr>" + plainRow));
				b.append(cbEnd(1)).append(cbP(cbRef(1) + after));
				break;
			case "cell-to-body-reply": case "corpus-shape": {
				cs.add(new CbComment(2, "Bob Probe", "BP", 0, false, "A reply to it."));
				boolean corpus = v.equals("corpus-shape");
				String tcpr = corpus ? "<w:tcPr><w:tcW w:w=\"4680\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"D9EAF7\"/>"
						+ "<w:vAlign w:val=\"center\"/></w:tcPr>" : "<w:tcPr><w:tcW w:w=\"4680\" w:type=\"dxa\"/></w:tcPr>";
				b.append(ctTbl("<w:tr><w:tc>" + tcpr + cbP(cbStart(1) + cbStart(2) + cbRun("Positioning thesis in the first cell.")) + "</w:tc><w:tc>"
						+ tcpr + cbP(cbRun("Draft for review.")) + "</w:tc></w:tr>" + plainRow));
				b.append(cbEnd(1)).append(cbP(cbRef(1) + cbEnd(2) + cbRef(2) + (corpus ? "<w:r><w:br w:type=\"page\"/></w:r>" : after)));
				if (corpus) b.append(cbP(cbRun("A heading on the next page. " + CB_FILL)));
				break;
			}
			case "cell-to-next-text": case "cell-to-next-first": case "cell-to-next-after-bookmark":
				b.append(ctTbl("<w:tr>" + ctTc(cbP(cbStart(1) + cbRun("Cell text where the range starts."))) + ctTc(cbP(cbRun("Other cell.")))
						+ "</w:tr>" + plainRow));
				if (v.equals("cell-to-next-text")) b.append(cbP(cbRun("Some words ") + cbEnd(1) + cbRef(1) + after));
				else if (v.equals("cell-to-next-first")) b.append(cbP(cbEnd(1) + cbRef(1) + after));
				else b.append(cbP("<w:bookmarkStart w:id=\"90\" w:name=\"matrix\"/>" + cbEnd(1) + cbRef(1) + after + "<w:bookmarkEnd w:id=\"90\"/>"));
				break;
			case "before-to-cell":
				b.append(cbP(cbRun("Words before the table ") + cbStart(1) + cbRun("where the range starts.")));
				b.append(ctTbl("<w:tr>" + ctTc(cbP(cbRun("Cell text ") + cbEnd(1) + cbRef(1) + cbRun("where it ends."))) + ctTc(cbP(cbRun("Other cell.")))
						+ "</w:tr>" + plainRow));
				b.append(cbP(after));
				break;
			case "before-to-cell-level":
				b.append(cbP(cbRun("Words before the table ") + cbStart(1) + cbRun("where the range starts.")));
				b.append(ctTbl("<w:tr>" + ctTc(cbP(cbRun("Cell text.")) + cbEnd(1)) + ctTc(cbP(cbRun("Other cell."))) + "</w:tr>" + plainRow));
				b.append(cbP(cbRef(1) + after));
				break;
			case "before-to-body-after-table":
				b.append(cbP(cbRun("Words before the table ") + cbStart(1) + cbRun("where the range starts.")));
				b.append(ctTbl("<w:tr>" + ctTc(cbP(cbRun("Cell text."))) + ctTc(cbP(cbRun("Other cell."))) + "</w:tr>" + plainRow));
				b.append(cbEnd(1)).append(cbP(cbRef(1) + after));
				break;
			case "cell-to-cell":
				b.append(ctTbl("<w:tr>" + ctTc(cbP(cbRun("Cell text ") + cbStart(1) + cbRun("where the range starts."))) + ctTc(cbP(cbRun("Other cell ")
						+ cbEnd(1) + cbRef(1) + cbRun("where it ends."))) + "</w:tr>" + plainRow));
				b.append(cbP(after));
				break;
			case "body-control":
				b.append(cbP(cbStart(1) + cbRun("A comment whose range ends between paragraphs. " + CB_FILL)));
				b.append(cbEnd(1)).append(cbP(cbRef(1) + cbRun("The reference opens this paragraph. " + CB_FILL)));
				break;
			default:
				throw new IllegalArgumentException(v);
			}
			for (int i = 0; i < 2; i++) b.append(cbP(cbRun(CB_FILL + " " + CB_FILL)));
			for (Object o : rawBlocks(b.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	/** The variants of comment-shape-&lt;variant&gt; (docx4j CR-100 phase 1, round gold-n6 and Mac run 3).  @since 17.3.9 */
	private static String[] commentShapeVariants() {
		return new String[] { "exact", "exact-no-reply", "exact-not-last", "plain-p1", "plain-ref", "whole-p1", "minimal-last",
			"body-control" };
	}

	private static final String CS_LISTBULLET = "<w:style w:type=\"paragraph\" w:styleId=\"ListBullet\"><w:name w:val=\"List Bullet\"/>"
			+ "<w:basedOn w:val=\"Normal\"/><w:uiPriority w:val=\"99\"/><w:unhideWhenUsed/><w:pPr><w:numPr><w:numId w:val=\"1\"/></w:numPr>"
			+ "<w:contextualSpacing/></w:pPr></w:style>";
	private static final String CS_HEADING1 = "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/>"
			+ "<w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:uiPriority w:val=\"9\"/><w:qFormat/><w:pPr><w:keepNext/><w:keepLines/>"
			+ "<w:spacing w:before=\"480\" w:after=\"0\"/><w:outlineLvl w:val=\"0\"/></w:pPr><w:rPr><w:rFonts w:ascii=\"" + Doc.SANS + "\" w:hAnsi=\""
			+ Doc.SANS + "\"/><w:b/><w:bCs/><w:color w:val=\"1F4E79\"/><w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/></w:rPr></w:style>";
	private static final String CS_NUMBERING = "<w:abstractNum w:abstractNumId=\"8\"><w:multiLevelType w:val=\"singleLevel\"/><w:lvl w:ilvl=\"0\">"
			+ "<w:start w:val=\"1\"/><w:numFmt w:val=\"bullet\"/><w:pStyle w:val=\"ListBullet\"/><w:lvlText w:val=\"•\"/><w:lvlJc w:val=\"left\"/>"
			+ "<w:pPr><w:tabs><w:tab w:val=\"num\" w:pos=\"360\"/></w:tabs><w:ind w:left=\"360\" w:hanging=\"360\"/></w:pPr></w:lvl></w:abstractNum>"
			+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"8\"/></w:num>";

	/**
	 * comment-shape-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 1, bridge round gold-n6 and Word for Mac run 3; Jason: "run the
	 * probe copying bf8e56b2fc's shape on both platforms").  bf8e56b2fc_r3_keep_4_5_296_297 is the one corpus document the
	 * after-a-table rule (CR-100 §3.7) misses: the bench's Mac drew no balloon for its comment 296 nor the reply 297,
	 * though no table precedes the range's end.  Its shape, copied with made-up words: a List Bullet paragraph (a bullet
	 * list, numId 1) in which both ranges start mid-paragraph; 296's end at body level after it; then the document's
	 * last paragraph, Heading 1, opening with 296's reference, 297's end and 297's reference, then text.  Variants change
	 * one thing each: exact; exact-no-reply (no 297); exact-not-last (a paragraph after the heading); plain-p1 (the first
	 * paragraph not a list item); plain-ref (the reference paragraph not a heading); whole-p1 (the ranges start at the
	 * list paragraph's start); minimal-last (gold-n5's body-control shape, but the reference paragraph last in the
	 * document); body-control (gold-n5's, paragraphs after).  Letter, 1in margins, Liberation Serif.  Read: which
	 * comments get a balloon, and whether the pane is drawn.
	 */
	private static Probe commentShapeProbe(String v) {
		return new Probe("comment-shape-" + v,
				"bf8e56b2fc's comment shape (" + v + "): read which comments get a balloon and whether the pane is drawn",
				() -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			rawStyle(d, CB_STYLE_REF);
			rawStyle(d, CB_STYLE_TEXT);
			rawStyle(d, CB_STYLE_BALLOON);
			rawStyle(d, CS_LISTBULLET);
			rawStyle(d, CS_HEADING1);
			d.numberingXml(CS_NUMBERING);
			List<CbComment> cs = new ArrayList<>();
			boolean reply = !v.equals("exact-no-reply") && !v.equals("minimal-last") && !v.equals("body-control");
			cs.add(new CbComment(1, "Alice Probe", "AP", -1, false, "Complex comment."));
			if (reply) cs.add(new CbComment(2, "Alice Probe", "AP", 0, false, "Threaded over complex comment."));
			StringBuilder b = new StringBuilder(cbP(cbRun("comment-shape-" + v + ". " + CB_FILL)));
			b.append(cbP(cbRun(CB_FILL)));
			String starts = cbStart(1) + (reply ? cbStart(2) : "");
			String listPPr = v.equals("plain-p1") || v.equals("minimal-last") || v.equals("body-control") ? "" : "<w:pPr><w:pStyle w:val=\"ListBullet\"/></w:pPr>";
			String head = "Probe advantage: tracked controls, combined drafts, merged letters, layered styles, captions, indexes, ";
			String tail = "custom slots, content boxes, small helpers, guarded drafts, labels and richer layout features.";
			if (v.equals("whole-p1") || v.equals("minimal-last") || v.equals("body-control")) {
				b.append("<w:p>" + listPPr + starts + cbRun(head + tail) + "</w:p>");
			} else {
				b.append("<w:p>" + listPPr + cbRun(head) + starts + cbRun(tail) + "</w:p>");
			}
			b.append(cbEnd(1));
			String refPPr = v.equals("plain-ref") || v.equals("minimal-last") || v.equals("body-control") ? "" : "<w:pPr><w:pStyle w:val=\"Heading1\"/></w:pPr>";
			String refs = cbRef(1) + (reply ? cbEnd(2) + cbRef(2) : "");
			b.append("<w:p>" + refPPr + refs + cbRun("3. Capability grid: the probe has the expected basics plus professional depth") + "</w:p>");
			if (v.equals("exact-not-last") || v.equals("body-control")) {
				for (int i = 0; i < 2; i++) b.append(cbP(cbRun(CB_FILL + " " + CB_FILL)));
			}
			for (Object o : rawBlocks(b.toString())) d.mdp().getContent().add(o);
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	/** The variants of comment-d13-&lt;variant&gt; (docx4j CR-100 phase 4, D13's probe round).  @since 17.3.9 */
	private static String[] commentD13Variants() {
		return new String[] {
			// the content's top on more geometries (the candidate law fails on Letter landscape, 36pt)
			"geo-legal", "geo-a5", "geo-a3", "geo-tabloid", "geo-letter-r360", "geo-letter-r2880", "geo-a4-r720",
			"geo-a4-r2160", "geo-letter-landscape", "geo-letter-landscape-r720", "geo-a4-landscape-r720",
			// sections: two on one page, and a paper change
			"sect-continuous-narrow", "sect-continuous-wide", "sect-nextpage-a4",
			// mirror margins and gutters, columns, right-to-left
			"mirror", "gutter", "mirror-gutter", "gutter-top", "cols-2", "rtl-section", "rtl-para",
			// anchors outside body text
			"anchor-textbox", "anchor-footnote", "anchor-header", "anchor-footer", "anchor-del", "anchor-ins",
			"anchor-ref-in-del",
			// more balloons than a page holds
			"many-60", "many-90",
			// the range's tint, the inks' order, the balloon text's size
			"tint-exact24", "tint-mixed-size", "tint-double", "ink-order", "size-balloontext-14", "size-balloontext-7",
			"size-commenttext-14", "size-docdefault-14",
			// "Deleted Cells": which cell changes bring a balloon (no comment)
			"cells-del-tcprchange", "cells-tcprchange", "cells-ins-tcprchange" };
	}

	/** A run of Hebrew in Arial, right to left. */
	private static String hebRun(String t) {
		return "<w:r><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/><w:rtl/><w:sz w:val=\"24\"/><w:szCs w:val=\"24\"/>"
				+ "</w:rPr><w:t xml:space=\"preserve\">" + esc(t) + "</w:t></w:r>";
	}

	private static final String HEB_FILL = "השועל החום המהיר קופץ מעל הכלב העצלן בזמן שהאיכר צופה מהשער, "
			+ "והאור נופל לאט על השדה הארוך שמאחורי האסם.";

	private static final String CB_PAGE_BREAK = "<w:r><w:br w:type=\"page\"/></w:r>";

	private static void cbAdd(Doc d, String xml) throws Exception {
		for (Object o : rawBlocks(xml)) d.mdp().getContent().add(o);
	}

	/** A table of one row of three cells, the middle cell's w:tcPr carrying {@code mark} (no comment), for the "Deleted
	 *  Cells" question. */
	private static String cbMarkedCellTable(String mark) {
		String tc = "<w:tc><w:tcPr><w:tcW w:w=\"3120\" w:type=\"dxa\"/></w:tcPr>" + cbP(cbRun("cell")) + "</w:tc>";
		String tcMarked = "<w:tc><w:tcPr><w:tcW w:w=\"3120\" w:type=\"dxa\"/>" + mark + "</w:tcPr>" + cbP(cbRun("marked cell")) + "</w:tc>";
		return "<w:tbl><w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/><w:tblBorders><w:top w:val=\"single\" w:sz=\"4\"/>"
				+ "<w:left w:val=\"single\" w:sz=\"4\"/><w:bottom w:val=\"single\" w:sz=\"4\"/><w:right w:val=\"single\" w:sz=\"4\"/>"
				+ "<w:insideH w:val=\"single\" w:sz=\"4\"/><w:insideV w:val=\"single\" w:sz=\"4\"/></w:tblBorders><w:tblLayout w:type=\"fixed\"/>"
				+ "</w:tblPr><w:tblGrid><w:gridCol w:w=\"3120\"/><w:gridCol w:w=\"3120\"/><w:gridCol w:w=\"3120\"/></w:tblGrid>"
				+ "<w:tr>" + tc + tcMarked + tc + "</w:tr><w:tr>" + tc + tc + tc + "</w:tr></w:tbl>";
	}

	/**
	 * comment-d13-&lt;variant&gt; (17.3.9; docx4j CR-100 phase 4, D13: "a probe round before unmeasured geometries and
	 * anchors", decided as recommended; Jason, 2026-12-11: "get started on the parts of  CR-100 which don't  depend on
	 * the fork in the order you recommend").  What Word for Windows does with markup inline where gold-n3 to gold-n6 and
	 * the 118 didn't reach.  geo-*: one comment, on more papers and right margins, for the content's top (the candidate
	 * law fails on Letter landscape with 36pt; geo-letter-landscape-r720 is that geometry, a control).  sect-continuous-*:
	 * a continuous section break on page 1 between right margins of 72 and 36pt (narrow) or 36 and 72pt (wide), a comment
	 * in each section on page 1 and one on page 2: which k does a page holding two sections take?  sect-nextpage-a4:
	 * Letter, then A4 from page 2.  mirror (inside 108pt, outside 36pt), gutter (36pt, 1in margins), mirror-gutter
	 * (inside 72pt, outside 36pt, gutter 36pt), gutter-top (w:gutterAtTop, 36pt): three or two pages, a comment on each:
	 * which margin is mr on an even page.  cols-2: two columns, a comment in each.  rtl-section (w:bidi on the section
	 * and every paragraph, Hebrew) and rtl-para (one right-to-left paragraph in a left-to-right section): which side the
	 * pane takes.  anchor-*: a comment in an inline text box, a footnote, the header, the footer (each with a comment in
	 * the body too), over deleted or inserted text, or with its reference deleted.  many-60, many-90: two or three one-line
	 * comments on each of a page's first 30 lines (comment-foot's 15pt lines, 43 to a page).  tint-*: the range's tint on
	 * a 24pt exact line, over a 24pt run among 12pt, on double-spaced lines: the line box or the font's height?
	 * ink-order: comments.xml lists Bob, Carol, Alice, Dave; the body meets Alice, Carol, Bob, Dave: which order do the
	 * inks follow?  size-*: BalloonText 14pt or 7pt, CommentText 14pt, the document default 14pt: what sets the drawn size
	 * (9pt Segoe UI is drawn at 6.936 at k 228/300).  cells-*: no comment; a cell's w:cellDel with a w:tcPrChange, a
	 * w:tcPrChange alone, a w:cellIns with one: which bring a "Deleted Cells" (or other) balloon and the pane.  Letter,
	 * 1in margins, Liberation Serif 12pt, unless the variant says otherwise.  Read with tools/markup_pane.py and the
	 * mutool trace reader: the pane, k and the top per page, each balloon's label, box and connector.
	 */
	private static Probe commentD13Probe(String v) {
		return new Probe("comment-d13-" + v,
				"D13's unmeasured comment shapes (" + v + "): read the pane, k and the top per page, and each balloon",
				() -> {
			Doc d = Doc.create(15);
			int w = 12240, h = 15840, right = 1440, left = 1440;
			boolean landscape = false;
			switch (v) {
			case "geo-legal": h = 20160; break;
			case "geo-a5": w = 8391; h = 11906; break;
			case "geo-a3": w = 16838; h = 23811; break;
			case "geo-tabloid": w = 15840; h = 24480; break;
			case "geo-letter-r360": right = 360; break;
			case "geo-letter-r2880": right = 2880; break;
			case "geo-a4-r720": w = 11906; h = 16838; right = 720; break;
			case "geo-a4-r2160": w = 11906; h = 16838; right = 2160; break;
			case "geo-letter-landscape": w = 15840; h = 12240; landscape = true; break;
			case "geo-letter-landscape-r720": w = 15840; h = 12240; landscape = true; right = 720; break;
			case "geo-a4-landscape-r720": w = 16838; h = 11906; landscape = true; right = 720; break;
			case "sect-continuous-wide": right = 720; break;
			case "mirror": left = 2160; right = 720; break;
			case "mirror-gutter": right = 720; break;
			default: break;
			}
			d.pageGeometry(w, h, landscape, 1440, right, 1440, left);
			d.sectPr().getPgSz().setCode(null);
			org.docx4j.wml.CTSettings settings = d.mdp().getDocumentSettingsPart().getContents();
			if (v.startsWith("mirror")) settings.setMirrorMargins(new BooleanDefaultTrue());
			if (v.equals("gutter-top")) settings.setGutterAtTop(new BooleanDefaultTrue());
			if (v.contains("gutter")) d.sectPr().getPgMar().setGutter(BigInteger.valueOf(720));
			if (v.equals("cols-2")) d.equalColumns(2, 720);
			if (v.equals("rtl-section")) d.sectPr().setBidi(new BooleanDefaultTrue());
			rawStyle(d, CB_STYLE_REF);
			rawStyle(d, v.equals("size-commenttext-14") ? CB_STYLE_TEXT.replace("w:val=\"20\"", "w:val=\"28\"") : CB_STYLE_TEXT);
			rawStyle(d, v.equals("size-balloontext-14") ? CB_STYLE_BALLOON.replace("w:val=\"18\"", "w:val=\"28\"")
					: v.equals("size-balloontext-7") ? CB_STYLE_BALLOON.replace("w:val=\"18\"", "w:val=\"14\"") : CB_STYLE_BALLOON);
			if (v.equals("size-docdefault-14")) {
				org.docx4j.wml.Styles styles = d.mdp().getStyleDefinitionsPart().getJaxbElement();
				if (styles.getDocDefaults() == null) styles.setDocDefaults(new org.docx4j.wml.ObjectFactory().createDocDefaults());
				org.docx4j.wml.DocDefaults dd = styles.getDocDefaults();
				if (dd.getRPrDefault() == null) dd.setRPrDefault(new org.docx4j.wml.ObjectFactory().createDocDefaultsRPrDefault());
				if (dd.getRPrDefault().getRPr() == null) dd.getRPrDefault().setRPr(new org.docx4j.wml.ObjectFactory().createRPr());
				org.docx4j.wml.HpsMeasure sz = new org.docx4j.wml.ObjectFactory().createHpsMeasure();
				sz.setVal(BigInteger.valueOf(28));
				dd.getRPrDefault().getRPr().setSz(sz);
			}
			List<CbComment> cs = new ArrayList<>();
			String alice = "Alice Probe", ap = "AP";
			String date = "w:author=\"Bob Probe\" w:date=\"" + CB_DATE + "\"";
			StringBuilder b = new StringBuilder(cbP(cbRun("comment-d13-" + v + ". " + CB_FILL)));
			if (v.startsWith("geo-") || v.startsWith("size-")) {
				b.append(cbP(cbLive(1, "One comment on ", "these four words", " in the middle of a line. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "A live comment."));
			} else switch (v) {
			case "sect-continuous-narrow": case "sect-continuous-wide": {
				int r2 = v.endsWith("narrow") ? 720 : 1440;
				b.append(cbP(cbLive(1, "Section one, right margin " + right / 20 + "pt: ", "a comment", ". " + CB_FILL)));
				b.append(cbP(cbRun(CB_FILL)));
				cbAdd(d, b.toString());
				b.setLength(0);
				d.endSection("continuous");
				d.sectPr().getPgMar().setRight(BigInteger.valueOf(r2));
				b.append(cbP(cbLive(2, "Section two, right margin " + r2 / 20 + "pt, on page one: ", "a comment", ". " + CB_FILL)));
				for (int i = 0; i < 12; i++) b.append(cbP(cbRun(CB_FILL + " " + CB_FILL)));
				b.append(cbP(cbLive(3, "Section two on page two: ", "a comment", ". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "In section one."));
				cs.add(new CbComment(2, alice, ap, -1, false, "In section two, page one."));
				cs.add(new CbComment(3, alice, ap, -1, false, "In section two, page two."));
				break;
			}
			case "sect-nextpage-a4":
				b.append(cbP(cbLive(1, "Letter: ", "a comment", ". " + CB_FILL)));
				cbAdd(d, b.toString());
				b.setLength(0);
				d.endSection("nextPage");
				d.pageGeometry(11906, 16838, false, 1440, 1440, 1440, 1440);
				b.append(cbP(cbLive(2, "A4: ", "a comment", ". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "On the Letter page."));
				cs.add(new CbComment(2, alice, ap, -1, false, "On the A4 page."));
				break;
			case "mirror": case "gutter": case "mirror-gutter": case "gutter-top": {
				int pages = v.startsWith("mirror") ? 3 : 2;
				for (int pg = 1; pg <= pages; pg++) {
					b.append(cbP(cbLive(pg, "Page " + pg + ": ", "a comment", ". " + CB_FILL)));
					for (int i = 0; i < 3; i++) b.append(cbP(cbRun(CB_FILL + " " + CB_FILL)));
					if (pg < pages) b.append(cbP(CB_PAGE_BREAK));
					cs.add(new CbComment(pg, alice, ap, -1, false, "A comment on page " + pg + "."));
				}
				break;
			}
			case "cols-2":
				b.append(cbP(cbLive(1, "Column one: ", "a comment", ". " + CB_FILL)));
				for (int i = 0; i < 3; i++) b.append(cbP(cbRun(CB_FILL)));
				b.append(cbP("<w:r><w:br w:type=\"column\"/></w:r>" + cbLive(2, "Column two: ", "a comment", ". " + CB_FILL)));
				for (int i = 0; i < 3; i++) b.append(cbP(cbRun(CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "In column one."));
				cs.add(new CbComment(2, alice, ap, -1, false, "In column two."));
				break;
			case "rtl-section": case "rtl-para": {
				String rtlPPr = "<w:pPr><w:bidi/><w:spacing w:before=\"0\" w:after=\"200\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr>";
				if (v.equals("rtl-section")) b.setLength(0);
				b.append("<w:p>" + rtlPPr + hebRun("הערה על ") + cbStart(1) + hebRun("המילים האלה") + cbEnd(1) + cbRef(1)
						+ hebRun(" באמצע השורה. " + HEB_FILL) + "</w:p>");
				cs.add(new CbComment(1, alice, ap, -1, false, "A comment on right-to-left text."));
				if (v.equals("rtl-para")) {
					b.append(cbP(cbLive(2, "And a left-to-right paragraph: ", "a comment", ". " + CB_FILL)));
					cs.add(new CbComment(2, alice, ap, -1, false, "On left-to-right text."));
				} else {
					for (int i = 0; i < 3; i++) b.append("<w:p>" + rtlPPr + hebRun(HEB_FILL + " " + HEB_FILL) + "</w:p>");
				}
				break;
			}
			case "anchor-textbox": {
				cbAdd(d, b.toString());
				b.setLength(0);
				String inBox = "<w:p>" + CB_PPR + cbLive(1, "In a text box: ", "commented words", ".") + "</w:p>";
				String inBoxPlain = "<w:p>" + CB_PPR + cbRun("In a text box: commented words.") + "</w:p>";
				P p = (P) rawBlocks(cbP(cbRun("Before an inline text box: "))).get(0);
				p.getContent().add(d.textBox(4320, 1080, inBox, inBoxPlain));
				p.getContent().add((R) ((P) rawBlocks(cbP(cbRun(" after it."))).get(0)).getContent().get(0));
				d.mdp().getContent().add(p);
				b.append(cbP(cbLive(2, "In the body: ", "a comment", ". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "In the text box."));
				cs.add(new CbComment(2, alice, ap, -1, false, "In the body."));
				break;
			}
			case "anchor-footnote": {
				cbAdd(d, b.toString());
				b.setLength(0);
				List<P> note = new ArrayList<>();
				for (Object o : rawBlocks("<w:p>" + cbLive(1, " A footnote with ", "a comment", " in it.") + "</w:p>")) note.add((P) o);
				P p = (P) rawBlocks(cbP(cbRun("A paragraph with a footnote."))).get(0);
				p.getContent().add(d.footnoteRef(note));
				d.mdp().getContent().add(p);
				b.append(cbP(cbLive(2, "In the body: ", "a comment", ". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "In the footnote."));
				cs.add(new CbComment(2, alice, ap, -1, false, "In the body."));
				break;
			}
			case "anchor-header": case "anchor-footer": {
				List<Object> hf = rawBlocks(cbP(cbLive(1, (v.endsWith("header") ? "Header" : "Footer") + " text with ", "a comment", ".")));
				if (v.endsWith("header")) d.addHeaderContent(HdrFtrRef.DEFAULT, hf);
				else d.addFooterContent(HdrFtrRef.DEFAULT, hf);
				b.append(cbP(cbLive(2, "In the body: ", "a comment", ". " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "In the " + (v.endsWith("header") ? "header." : "footer.")));
				cs.add(new CbComment(2, alice, ap, -1, false, "In the body."));
				break;
			}
			case "anchor-del":
				b.append(cbP(cbRun("A comment on ") + cbStart(1) + "<w:del w:id=\"801\" " + date + ">" + rDel(CB_RPR, "deleted words") + "</w:del>"
						+ cbEnd(1) + cbRef(1) + cbRun(" in a line. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "On deleted text."));
				break;
			case "anchor-ins":
				b.append(cbP(cbRun("A comment on ") + cbStart(1) + "<w:ins w:id=\"801\" " + date + ">" + cbRun("inserted words") + "</w:ins>"
						+ cbEnd(1) + cbRef(1) + cbRun(" in a line. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "On inserted text."));
				break;
			case "anchor-ref-in-del":
				b.append(cbP(cbRun("A comment on ") + cbStart(1) + cbRun("these words") + cbEnd(1) + "<w:del w:id=\"801\" " + date + ">"
						+ "<w:r><w:rPr><w:rStyle w:val=\"CommentReference\"/></w:rPr><w:commentReference w:id=\"1\"/></w:r></w:del>"
						+ cbRun(" whose reference is deleted. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "Its reference deleted."));
				break;
			case "many-60": case "many-90": {
				b.setLength(0);
				int per = v.equals("many-60") ? 2 : 3, id = 0;
				String ppr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"300\" w:lineRule=\"exact\"/></w:pPr>";
				for (int l = 1; l <= 50; l++) {
					StringBuilder p = new StringBuilder("<w:p>" + ppr + cbRun(String.format("L%03d ", l)));
					if (l <= 30) {
						p.append(cbRun("the "));
						int first = id + 1;
						for (int k = 0; k < per; k++) p.append(cbStart(first + k));
						p.append(cbRun("anchor"));
						for (int k = 0; k < per; k++) {
							id++;
							p.append(cbEnd(id)).append(cbRef(id));
							cs.add(new CbComment(id, alice, ap, -1, false, cfText(id, 1)));
						}
						p.append(cbRun(" of " + per + " one-line comments."));
					} else {
						p.append(cbRun("comment-d13-" + v + " line without a comment."));
					}
					b.append(p).append("</w:p>");
				}
				break;
			}
			case "tint-exact24": case "tint-double": {
				String ppr = v.equals("tint-exact24") ? "<w:pPr><w:spacing w:before=\"0\" w:after=\"200\" w:line=\"480\" w:lineRule=\"exact\"/></w:pPr>"
						: "<w:pPr><w:spacing w:before=\"0\" w:after=\"200\" w:line=\"480\" w:lineRule=\"auto\"/></w:pPr>";
				b.append("<w:p>" + ppr + cbLive(1, "A comment on ", "these words, its range running on across the line's end onto the next",
						" line. " + CB_FILL) + "</w:p>");
				cs.add(new CbComment(1, alice, ap, -1, false, "Over tall lines."));
				break;
			}
			case "tint-mixed-size":
				b.append(cbP(cbRun("A comment on ") + cbStart(1) + cbRun("small and ") + r("<w:rFonts w:ascii=\"" + Doc.SERIF + "\" w:hAnsi=\""
						+ Doc.SERIF + "\"/><w:sz w:val=\"48\"/>", "LARGE") + cbRun(" words") + cbEnd(1) + cbRef(1) + cbRun(" in one line. " + CB_FILL)));
				b.append(cbP(cbLive(2, "And on ", "plain words", " in a plain line. " + CB_FILL)));
				cs.add(new CbComment(1, alice, ap, -1, false, "Over mixed sizes."));
				cs.add(new CbComment(2, alice, ap, -1, false, "Over a plain line."));
				break;
			case "ink-order": {
				String[][] people = { { "Bob Probe", "BP" }, { "Carol Probe", "CP" }, { "Alice Probe", "AP" }, { "Dave Probe", "DP" } };
				// comments.xml: Bob 1, Carol 2, Alice 3, Dave 4; the body: Alice, Carol, Bob, Dave
				for (int i = 0; i < 4; i++) cs.add(new CbComment(i + 1, people[i][0], people[i][1], -1, false, "A comment by " + people[i][0] + "."));
				for (int id : new int[] { 3, 2, 1, 4 }) {
					b.append(cbP(cbLive(id, people[id - 1][0] + " comments on ", "these words", ". " + CB_FILL)));
				}
				break;
			}
			case "cells-del-tcprchange": case "cells-tcprchange": case "cells-ins-tcprchange": {
				String change = "<w:tcPrChange w:id=\"908\" " + date + "><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/></w:tcPr></w:tcPrChange>";
				String mark = v.equals("cells-del-tcprchange") ? "<w:cellDel w:id=\"907\" " + date + "/>" + change
						: v.equals("cells-ins-tcprchange") ? "<w:cellIns w:id=\"907\" " + date + "/>" + change : change;
				b.append(cbMarkedCellTable(mark));
				b.append(cbP(cbRun("After the table. " + CB_FILL)));
				break;
			}
			default:
				throw new IllegalArgumentException(v);
			}
			for (int i = 0; i < 2; i++) {
				b.append(v.equals("rtl-section") ? "<w:p><w:pPr><w:bidi/></w:pPr>" + hebRun(HEB_FILL) + "</w:p>" : cbP(cbRun(CB_FILL + " " + CB_FILL)));
			}
			cbAdd(d, b.toString());
			d.finishFootnotes();
			cbFinish(d, cs, false);
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- fields in footers (17.3.9)

	/** The variants of footer-field-&lt;variant&gt; (the maturity model's Footers × Fields cell; register causes
	 *  framed-footer-page, formula-field-numpages, H14 and J17; bridge round gold-w22).  @since 17.3.9 */
	private static String[] footerFieldVariants() {
		return new String[] { "frame-around-right", "frame-around-center", "frame-none-right-text",
			"frame-none-left-text", "frame-around-right-long", "frame-alone", "frame-page-x", "frame-sdt", "frame-header",
			"plain-right", "pxy-center", "pxy-tabs", "pxy-cell", "pxy-tabs-12", "pxy-stored", "pxy-sections",
			"calc-formula", "calc-if", "calc-format", "calc-pgnumtype", "docprop" };
	}

	/** Word's built-in Footer style for Letter with 1in margins. */
	private static final String FOOTER_STYLE = "<w:style w:type=\"paragraph\" w:styleId=\"Footer\"><w:name w:val=\"footer\"/>"
			+ "<w:basedOn w:val=\"Normal\"/><w:uiPriority w:val=\"99\"/><w:unhideWhenUsed/><w:pPr><w:tabs>"
			+ "<w:tab w:val=\"center\" w:pos=\"4680\"/><w:tab w:val=\"right\" w:pos=\"9360\"/></w:tabs>"
			+ "<w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr></w:style>";

	private static final String TAB_RUN = "<w:r><w:tab/></w:r>";

	/** A complex field: begin, the instruction, and (stored not null) separate and the stored result; then end.  The
	 *  instruction is given as runs, so that a field can nest inside it (see {@link #instr}). */
	private static String fld(String instrRuns, String stored) {
		return "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r>" + instrRuns
				+ (stored == null ? "" : "<w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + r(null, stored)) + fieldEnd();
	}

	/** An instruction text run. */
	private static String instr(String t) {
		return "<w:r><w:instrText xml:space=\"preserve\">" + esc(t) + "</w:instrText></w:r>";
	}

	/** A complex field of one instruction run, " instr ". */
	private static String fld1(String instruction, String stored) {
		return fld(instr(" " + instruction + " "), stored);
	}

	private static String fldSimple(String instruction, String stored) {
		return "<w:fldSimple w:instr=\" " + esc(instruction).replace("\"", "&quot;") + " \">" + r(null, stored) + "</w:fldSimple>";
	}

	/** A footer (or header) paragraph of the given style, with more w:pPr children (in schema order) and runs. */
	private static String hfP(String style, String pPrMore, String runs) {
		return "<w:p><w:pPr><w:pStyle w:val=\"" + style + "\"/>" + pPrMore + "</w:pPr>" + runs + "</w:p>";
	}

	/** n body lines, exact 14pt, so the last line on each page shows where the body ends. */
	private static void footerFieldBody(Doc d, String tag, int n) {
		for (int i = 1; i <= n; i++) {
			d.para(String.format("%s body line %03d: exact 14pt lines show the body's foot.", tag, i)).noLabel()
					.font(SERIF, 24).before(0).after(0).line(280, STLineSpacingRule.EXACT).add();
		}
	}

	/**
	 * footer-field-&lt;variant&gt; (17.3.9; the maturity model's Footers × Fields cell, Jason's "Both, footers first";
	 * register causes framed-footer-page (its proposed probe footer-framed-page), formula-field-numpages, and the ledger
	 * readings H14 (NUMPAGES measured as MMM) and J17 (IF PAGE = NUMPAGES)).  Letter, margins 1in and bottom 0.8in,
	 * footer distance 0.5in (3a0f2e4a57's), mode 15, Liberation Serif 12pt, Word's Footer style; three pages of exact
	 * 14pt body lines (twelve for pxy-tabs-12), so a footer taller than the bottom margin shows as a body line fewer.
	 * <ul>
	 * <li>frame-*: a PAGE paragraph in a w:framePr frame, Word's page-number forms: around/right then an empty
	 * paragraph with a right indent (3a0f2e4a57); around/center then an empty paragraph (e3d87c5d40); none/right y=1
	 * then a text paragraph (Insert Page Number's form, 5c1db01eb9); none/left then text (3faf9e000d); around/right then
	 * two lines of text (does the text wrap beside it?); the frame alone; hAnchor=page x=10599; the frame inside a
	 * Page Numbers (Bottom of Page) w:sdt; in the header (none/right then text).  plain-right: the control, PAGE in a
	 * right-justified paragraph, no frame.</li>
	 * <li>pxy-*: "Page X of Y": centred; after two tabs (Footer's centre and right stops); right-justified in a 1.1in
	 * table cell, where "Page 1 of MMM" would not fit (H14); after tabs over twelve pages; stored results 99 and 88 that
	 * Word recomputes (complex, w:fldSimple, and fields with no result); two sections, the second restarting at 1, with
	 * PAGE, SECTIONPAGES and NUMPAGES (a NUMPAGES in an early section).</li>
	 * <li>calc-*: = formulas over NUMPAGES, PAGE and a bookmark (9405's form); IF PAGE = NUMPAGES and IF with PAGE in
	 * its text (J17); PAGE's number formats; w:pgNumType upperRoman from 4 with \* Arabic and SECTION.</li>
	 * <li>docprop: DOCPROPERTY Title, Company, a custom property, and a missing one; TITLE.</li>
	 * </ul>
	 * Every stored result is wrong or a marker, so a computed one shows.  Read each page's footer (or header): its text,
	 * every line's baseline and x, and the body's last baseline on each page.
	 */
	private static Probe footerFieldProbe(String v) {
		return new Probe("footer-field-" + v,
				"fields in the footer (" + v + "): framed PAGE paragraphs, Page X of Y, formulas, IF, formats, "
				+ "DOCPROPERTY.  Read each footer's text, baselines and x, and the body's last baseline per page", () -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1152, 1440);
			d.sectPr().getPgSz().setCode(null); // Letter, not A4's paper code
			d.headerFooterDistance(720, 720);
			d.documentDefaultRun(SERIF, 24);
			rawStyle(d, FOOTER_STYLE);
			String tag = "footer-field-" + v;
			String pxy = r(null, "Page ") + fld1("PAGE", "1") + r(null, " of ") + fld1("NUMPAGES", "3");
			String around = "<w:framePr w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"%s\" w:y=\"1\"/>";
			String none = "<w:framePr w:wrap=\"none\" w:vAnchor=\"text\" w:hAnchor=\"margin\" w:xAlign=\"%s\" w:y=\"1\"/>";
			String emptyInd = hfP("Footer", "<w:ind w:right=\"360\"/>", "");
			String page = fld1("PAGE", "1");
			String f;
			int lines = 131; // three pages of 47
			switch (v) {
			case "frame-around-right": f = hfP("Footer", String.format(around, "right"), page) + emptyInd; break;
			case "frame-around-center": f = hfP("Footer", String.format(around, "center"), page) + hfP("Footer", "", ""); break;
			case "frame-none-right-text":
				f = hfP("Footer", String.format(none, "right"), page) + hfP("Footer", "", r(null, "FINAL March 27, 2020: the footer's text"));
				break;
			case "frame-none-left-text":
				f = hfP("Footer", String.format(none, "left"), page) + hfP("Footer", "", r(null, "Footer text after a frame at the left"));
				break;
			case "frame-around-right-long":
				f = hfP("Footer", String.format(around, "right"), page) + hfP("Footer", "", r(null, "Footer text two lines long "
						+ "beside a framed page number at the right: does its first line stop short of the frame, and does "
						+ "its second line run to the margin?"));
				break;
			case "frame-alone": f = hfP("Footer", String.format(around, "right"), page); break;
			case "frame-page-x":
				f = hfP("Footer", "<w:framePr w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"page\" w:x=\"10599\" w:y=\"1\"/>", page)
						+ emptyInd;
				break;
			case "frame-sdt":
				f = "<w:sdt><w:sdtPr><w:id w:val=\"-1182434317\"/><w:docPartObj><w:docPartGallery w:val=\"Page Numbers (Bottom of "
						+ "Page)\"/><w:docPartUnique/></w:docPartObj></w:sdtPr><w:sdtContent>"
						+ hfP("Footer", String.format(around, "right"), page) + "</w:sdtContent></w:sdt>" + emptyInd;
				break;
			case "frame-header":
				d.addHeaderContent(HdrFtrRef.DEFAULT, rawBlocks(hfP("Header", String.format(none, "right"), page)
						+ hfP("Header", "", r(null, "Header text, the page number framed at the right"))));
				f = null;
				break;
			case "plain-right": f = hfP("Footer", "<w:jc w:val=\"right\"/>", page) + emptyInd; break;
			case "pxy-center": f = hfP("Footer", "<w:jc w:val=\"center\"/>", pxy); break;
			case "pxy-tabs": case "pxy-tabs-12":
				f = hfP("Footer", "", r(null, "Probe Ltd") + TAB_RUN + r(null, "Confidential") + TAB_RUN + pxy);
				if (v.endsWith("12")) lines = 47 * 11 + 20;
				break;
			case "pxy-cell": {
				String cell = "<w:tc><w:tcPr><w:tcW w:w=\"%d\" w:type=\"dxa\"/></w:tcPr>%s</w:tc>";
				f = "<w:tbl><w:tblPr><w:tblW w:w=\"9360\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/><w:tblLook w:val=\"04A0\"/>"
						+ "</w:tblPr>" + grid(5040, 2736, 1584) + "<w:tr>"
						+ String.format(cell, 5040, hfP("Footer", "", r(null, "Probe Ltd, a footer table")))
						+ String.format(cell, 2736, hfP("Footer", "<w:jc w:val=\"center\"/>", r(null, "Confidential")))
						+ String.format(cell, 1584, hfP("Footer", "<w:jc w:val=\"right\"/>", pxy))
						+ "</w:tr></w:tbl>" + hfP("Footer", "", "");
				break;
			}
			case "pxy-stored":
				f = hfP("Footer", "", r(null, "a complex, stored 99: Page ") + fld1("PAGE", "99") + r(null, " of ") + fld1("NUMPAGES", "99"))
						+ hfP("Footer", "", r(null, "b simple, stored 88: Page ") + fldSimple("PAGE", "88") + r(null, " of ")
								+ fldSimple("NUMPAGES", "88"))
						+ hfP("Footer", "", r(null, "c no result: Page ") + fld1("PAGE", null) + r(null, " of ") + fld1("NUMPAGES", null));
				break;
			case "pxy-sections": {
				for (int s = 1; s <= 2; s++) {
					String label = "S" + s;
					d.addFooterContent(HdrFtrRef.DEFAULT, rawBlocks(hfP("Footer", "", r(null, label + ": page ") + fld1("PAGE", "1")
							+ r(null, " of ") + fld1("SECTIONPAGES", "9") + r(null, " in the section; ") + fld1("NUMPAGES", "9")
							+ r(null, " in the document"))));
					if (s == 2) d.pageNumberStart(1);
					footerFieldBody(d, tag + " " + label, s == 1 ? 84 : 131);
					if (s == 1) d.endSection("nextPage", 0);
				}
				return d.pkg();
			}
			case "calc-formula":
				d.add(rawP("<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>"
						+ r(null, "The bookmark Skip holds ") + "<w:bookmarkStart w:id=\"1\" w:name=\"Skip\"/>" + r(null, "1")
						+ "<w:bookmarkEnd w:id=\"1\"/>"));
				lines = 130;
				f = hfP("Footer", "", r(null, "a NUMPAGES - 1 = ") + fld(instr(" = ") + fld1("NUMPAGES", "3") + instr(" - 1 "), "?"))
						+ hfP("Footer", "", r(null, "b PAGE + 10 = ") + fld(instr(" = ") + fld1("PAGE", "1") + instr(" + 10 "), "?"))
						+ hfP("Footer", "", r(null, "c NUMPAGES - PAGE = ") + fld(instr(" = ") + fld1("NUMPAGES", "3") + instr(" - ")
								+ fld1("PAGE", "1") + instr(" "), "?"))
						+ hfP("Footer", "", r(null, "d NUMPAGES - Skip = ") + fld(instr(" = ") + fld1("NUMPAGES", "3") + instr(" - Skip "), "-10"));
				break;
			case "calc-if":
				f = hfP("Footer", "", r(null, "a ") + fld(instr(" IF ") + fld1("PAGE", "1") + instr(" = ") + fld1("NUMPAGES", "3")
						+ instr(" \"End of document\" \"Continued\" "), "Continued"))
						+ hfP("Footer", "", r(null, "b ") + fld(instr(" IF ") + fld1("PAGE", "1") + instr(" < ") + fld1("NUMPAGES", "3")
								+ instr(" \"Turn to page ") + fld(instr(" = ") + fld1("PAGE", "1") + instr(" + 1 "), "2")
								+ instr("\" \"Last page\" "), "STORED"))
						+ hfP("Footer", "", r(null, "c ") + fld(instr(" IF ") + fld1("NUMPAGES", "3") + instr(" > 1 \"Page ")
								+ fld1("PAGE", "1") + instr(" of ") + fld1("NUMPAGES", "3") + instr("\" \"\" "), "STORED"));
				break;
			case "calc-format":
				f = hfP("Footer", "", r(null, "roman ") + fld1("PAGE \\* roman", "S") + r(null, ", ROMAN ") + fld1("PAGE \\* ROMAN", "S")
						+ r(null, ", alphabetic ") + fld1("PAGE \\* alphabetic", "S") + r(null, ", ALPHABETIC ")
						+ fld1("PAGE \\* ALPHABETIC", "S"))
						+ hfP("Footer", "", r(null, "ArabicDash ") + fld1("PAGE \\* ArabicDash", "S") + r(null, ", Ordinal ")
								+ fld1("PAGE \\* Ordinal", "S") + r(null, ", CardText ") + fld1("PAGE \\* CardText", "S")
								+ r(null, ", total roman ") + fld1("NUMPAGES \\* roman", "S"))
						+ hfP("Footer", "", r(null, "MERGEFORMAT ") + fld1("PAGE  \\* MERGEFORMAT", "S") + r(null, ", Arabic ")
								+ fld1("PAGE \\* Arabic", "S") + r(null, ", padded ") + fld1("PAGE \\# \"00\"", "S"));
				break;
			case "calc-pgnumtype":
				d.pageNumberStart(4);
				d.sectPr().getPgNumType().setFmt(org.docx4j.wml.NumberFormat.UPPER_ROMAN);
				f = hfP("Footer", "", r(null, "Page ") + fld1("PAGE", "S") + r(null, " of ") + fld1("NUMPAGES", "S")
						+ r(null, "; Arabic ") + fld1("PAGE \\* Arabic", "S") + r(null, "; section ") + fld1("SECTION", "S"));
				break;
			case "docprop":
				d.pkg().setTitle("Probe Title");
				d.pkg().addDocPropsCustomPart();
				d.pkg().getDocPropsCustomPart().setProperty("ProbeProp", "LIVE");
				d.pkg().addDocPropsExtendedPart();
				d.pkg().getDocPropsExtendedPart().getContents().setCompany("Probe Company");
				f = hfP("Footer", "", r(null, "Title: ") + fld1("DOCPROPERTY  Title  \\* MERGEFORMAT", "STORED")
						+ r(null, "; TITLE: ") + fld1("TITLE", "STORED"))
						+ hfP("Footer", "", r(null, "Company: ") + fld1("DOCPROPERTY Company", "STORED")
								+ r(null, "; custom: ") + fld1("DOCPROPERTY ProbeProp", "STORED"))
						+ hfP("Footer", "", r(null, "Missing: ") + fld1("DOCPROPERTY NoSuchProperty", "STORED"));
				break;
			default: throw new IllegalArgumentException(v);
			}
			if (f != null) d.addFooterContent(HdrFtrRef.DEFAULT, rawBlocks(f));
			footerFieldBody(d, tag, lines);
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- tables in headers (17.3.9)

	/** The variants of header-table-&lt;variant&gt; (the maturity model's Headers × Tables cell; bridge round gold-w23).
	 *  @since 17.3.9 */
	private static String[] headerTableVariants() {
		return new String[] { "basic", "rows3", "rows3-last-empty", "trheight-atleast", "trheight-exact", "empty-fixed",
			"picture", "picture-vmerge", "tab-overflow-above", "tblind-neg", "pct", "autofit", "cellmar", "spacing-after",
			"no-p-after", "field-cell", "nested", "float", "valign", "borders-thick" };
	}

	/** A header-table cell paragraph: the Header style (none when plain), more w:pPr children, runs. */
	private static String htP(boolean plain, String pPrMore, String runs) {
		String ppr = (plain ? "" : "<w:pStyle w:val=\"Header\"/>") + pPrMore;
		return "<w:p>" + (ppr.isEmpty() ? "" : "<w:pPr>" + ppr + "</w:pPr>") + runs + "</w:p>";
	}

	private static String htC(int w, String tcPrMore, String paras) {
		return "<w:tc><w:tcPr>" + (w > 0 ? "<w:tcW w:w=\"" + w + "\" w:type=\"dxa\"/>" : "") + tcPrMore + "</w:tcPr>" + paras
				+ "</w:tc>";
	}

	private static String htR(String trPr, String... cells) {
		return "<w:tr>" + (trPr == null ? "" : "<w:trPr>" + trPr + "</w:trPr>") + String.join("", cells) + "</w:tr>";
	}

	/** The table of header-table-&lt;v&gt;, its cells labelled with tag (H in the header, B for the body twin); a run
	 *  @PIC@ stands for an 80pt by 40pt inline picture.  Inner XML: w:tblPr, w:tblGrid, rows. */
	private static String headerTableInner(String v, String tag) {
		String look = "<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"1\" w:lastColumn=\"0\" "
				+ "w:noHBand=\"0\" w:noVBand=\"1\"/>";
		String fixed = "<w:tblLayout w:type=\"fixed\"/>";
		String w9360 = "<w:tblW w:w=\"9360\" w:type=\"dxa\"/>", auto = "<w:tblW w:w=\"0\" w:type=\"auto\"/>";
		boolean plain = v.equals("spacing-after");
		java.util.function.BiFunction<Integer, Integer, String> text = (r, c) -> htP(plain, "",
				r(null, tag + " r" + r + " c" + c + (c == 1 ? ": header table cell" : "")));
		String tblPr = w9360 + BORDERS + fixed + look;
		String grid = grid(3120, 3120, 3120);
		StringBuilder rows = new StringBuilder();
		java.util.function.Function<Integer, String> textRow = r -> htR(null, htC(3120, "", text.apply(r, 1)),
				htC(3120, "", text.apply(r, 2)), htC(3120, "", text.apply(r, 3)));
		String empty = htP(plain, "", "");
		switch (v) {
		case "basic": case "no-p-after": case "spacing-after": rows.append(textRow.apply(1)); break;
		case "rows3": for (int r = 1; r <= 3; r++) rows.append(textRow.apply(r)); break;
		case "rows3-last-empty":
			rows.append(textRow.apply(1)).append(textRow.apply(2));
			rows.append(htR(null, htC(3120, "", empty), htC(3120, "", empty), htC(3120, "", empty)));
			break;
		case "trheight-atleast":
			rows.append(htR("<w:trHeight w:val=\"600\"/>", htC(3120, "", text.apply(1, 1)), htC(3120, "", text.apply(1, 2)),
					htC(3120, "", text.apply(1, 3))));
			break;
		case "trheight-exact":
			rows.append(htR("<w:trHeight w:val=\"360\" w:hRule=\"exact\"/>", htC(3120, "", text.apply(1, 1)
					+ htP(false, "", r(null, tag + " r1 c1 second line, past the exact height"))), htC(3120, "", text.apply(1, 2)),
					htC(3120, "", text.apply(1, 3))));
			break;
		case "empty-fixed": // 08074964d7: no borders, auto width, fixed, empty cells in a 15pt row
			tblPr = auto + fixed + "<w:tblLook w:val=\"06A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"1\" "
					+ "w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"1\"/>";
			rows.append(htR("<w:trHeight w:val=\"300\"/>", htC(3120, "", htP(false, "<w:ind w:left=\"-115\"/>", "")),
					htC(3120, "", htP(false, "<w:jc w:val=\"center\"/>", "")),
					htC(3120, "", htP(false, "<w:ind w:right=\"-115\"/><w:jc w:val=\"right\"/>", ""))));
			break;
		case "picture": // 545: a picture row at least 704 twips
			rows.append(htR("<w:trHeight w:val=\"704\"/>", htC(3120, "", htP(false, "", r(null, "@PIC@"))),
					htC(3120, "", text.apply(1, 2)), htC(3120, "", htP(false, "<w:jc w:val=\"right\"/>", r(null, tag + " r1 c3")))));
			rows.append(textRow.apply(2));
			break;
		case "picture-vmerge": { // 12591: no borders, auto width, negative indent, a picture in a merged cell
			tblPr = auto + "<w:tblInd w:w=\"-601\" w:type=\"dxa\"/>" + look;
			grid = grid(709, 3500, 2500, 2651);
			String span = "<w:gridSpan w:val=\"2\"/>";
			rows.append(htR(null, htC(4209, span + "<w:vMerge w:val=\"restart\"/>", htP(false, "", r(null, "@PIC@"))),
					htC(5151, span, htP(false, "", r(null, tag + " r1: the title beside the picture")))));
			rows.append(htR(null, htC(4209, span + "<w:vMerge/>", empty), htC(2500, "", empty), htC(2651, "", empty)));
			rows.append(htR(null, htC(4209, span + "<w:vMerge/>", empty), htC(2500, "", text.apply(3, 3)),
					htC(2651, "", text.apply(3, 4))));
			break;
		}
		case "tab-overflow-above": rows.append(textRow.apply(1)); break;
		case "tblind-neg":
			tblPr = auto + "<w:tblInd w:w=\"-601\" w:type=\"dxa\"/>" + BORDERS + look;
			rows.append(textRow.apply(1));
			break;
		case "pct":
			tblPr = "<w:tblW w:w=\"5200\" w:type=\"pct\"/><w:tblInd w:w=\"-340\" w:type=\"dxa\"/>" + BORDERS + look;
			rows.append(textRow.apply(1)).append(textRow.apply(2));
			break;
		case "autofit":
			tblPr = auto + BORDERS + look;
			rows.append(htR(null, htC(0, "", htP(false, "", r(null, tag + " a"))), htC(0, "", htP(false, "", r(null, tag
					+ " a middle cell with more words in it"))), htC(0, "", htP(false, "", r(null, tag + " right")))));
			break;
		case "cellmar":
			tblPr = w9360 + BORDERS + fixed + "<w:tblCellMar><w:top w:w=\"113\" w:type=\"dxa\"/><w:left w:w=\"108\" "
					+ "w:type=\"dxa\"/><w:bottom w:w=\"113\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar>" + look;
			rows.append(textRow.apply(1)).append(textRow.apply(2));
			break;
		case "field-cell":
			rows.append(htR(null, htC(3120, "", text.apply(1, 1)), htC(3120, "", text.apply(1, 2)),
					htC(3120, "", htP(false, "<w:jc w:val=\"right\"/>", r(null, "Page ") + fld1("PAGE", "1") + r(null, " of ")
							+ fld1("NUMPAGES", "9")))));
			break;
		case "nested": {
			String inner = "<w:tbl><w:tblPr><w:tblW w:w=\"2800\" w:type=\"dxa\"/>" + BORDERS + fixed + look + "</w:tblPr>"
					+ grid(1400, 1400) + htR(null, htC(1400, "", htP(false, "", r(null, tag + " n1"))), htC(1400, "", htP(false, "",
					r(null, tag + " n2")))) + htR(null, htC(1400, "", htP(false, "", r(null, tag + " n3"))), htC(1400, "",
					htP(false, "", r(null, tag + " n4")))) + "</w:tbl>";
			rows.append(htR(null, htC(3120, "", text.apply(1, 1)), htC(3120, "", inner + empty), htC(3120, "", text.apply(1, 3))));
			break;
		}
		case "float":
			tblPr = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"page\" w:horzAnchor=\"margin\" "
					+ "w:tblpY=\"360\"/>" + w9360 + BORDERS + fixed + look;
			rows.append(textRow.apply(1));
			break;
		case "valign":
			rows.append(htR("<w:trHeight w:val=\"900\"/>", htC(3120, "", text.apply(1, 1)),
					htC(3120, "<w:vAlign w:val=\"center\"/>", text.apply(1, 2)), htC(3120, "<w:vAlign w:val=\"bottom\"/>",
					text.apply(1, 3))));
			break;
		case "borders-thick":
			tblPr = w9360 + BORDERS.replace("w:sz=\"4\"", "w:sz=\"24\"") + fixed + look;
			rows.append(textRow.apply(1)).append(textRow.apply(2));
			break;
		default: throw new IllegalArgumentException(v);
		}
		return "<w:tblPr>" + tblPr + "</w:tblPr>" + grid + rows;
	}

	/** Replaces each run whose only text is @PIC@, in t and its nested tables, with an 80pt by 40pt inline picture. */
	private static void placePictures(Doc d, Tbl t) throws Exception {
		for (Object tr : t.getContent()) {
			Object trv = org.docx4j.XmlUtils.unwrap(tr);
			if (!(trv instanceof org.docx4j.wml.Tr)) continue;
			for (Object tc : ((org.docx4j.wml.Tr) trv).getContent()) {
				Object tcv = org.docx4j.XmlUtils.unwrap(tc);
				if (!(tcv instanceof Tc)) continue;
				for (Object b : ((Tc) tcv).getContent()) {
					Object bv = org.docx4j.XmlUtils.unwrap(b);
					if (bv instanceof Tbl) placePictures(d, (Tbl) bv);
					if (!(bv instanceof P)) continue;
					java.util.List<Object> pc = ((P) bv).getContent();
					for (int i = 0; i < pc.size(); i++) {
						Object rv = org.docx4j.XmlUtils.unwrap(pc.get(i));
						if (!(rv instanceof R)) continue;
						StringBuilder sb = new StringBuilder();
						for (Object rc : ((R) rv).getContent()) {
							Object x = org.docx4j.XmlUtils.unwrap(rc);
							if (x instanceof org.docx4j.wml.Text) sb.append(((org.docx4j.wml.Text) x).getValue());
						}
						if ("@PIC@".equals(sb.toString())) pc.set(i, d.inlineImage(200, 100, 1600));
					}
				}
			}
		}
	}

	/**
	 * header-table-&lt;variant&gt; (17.3.9; the maturity model's Headers × Tables cell, Jason's "Both, footers first";
	 * the ledger reading G3/J3 "a header table's last row measures short", and the corpus shapes of 545 (a picture row
	 * 2.3pt short), 08074964d7 (empty fixed cells, the body 9pt high), 12591 (a paragraph of tabs past the margin above
	 * the table)).  Letter, top margin 0.5in and header distance 0.25in, so every header here reaches below the top
	 * margin and its measured height shows in where the body starts; mode 15, Liberation Serif 12pt; the Header style
	 * as Word 2013 writes it (no space after, single lines).  The header: the variant's table, then an empty Header
	 * paragraph (none for no-p-after).  The body: three exact 14pt lines, the same table as the body twin (cells
	 * labelled B, the header's H; none for float), then lines to the end of page 2.  Variants, one thing each against basic (one row of
	 * three fixed 2.17in cells, single borders): rows3; rows3-last-empty; trheight-atleast (30pt); trheight-exact (18pt
	 * with two lines in a cell); empty-fixed; picture (an 80x40pt inline picture in a row at least 704 twips);
	 * picture-vmerge (12591's table: no borders, auto width, tblInd -601, the picture in a merged cell over three rows);
	 * tab-overflow-above (12591's paragraph of twenty tabs and spaces above basic's table); tblind-neg; pct (104%,
	 * tblInd -340: 545's); autofit; cellmar (5.65pt top and bottom); spacing-after (no style: 10pt after, 1.15 lines);
	 * no-p-after (the header ends with the table); field-cell (Page X of Y right-justified in a cell); nested (a 2x2
	 * table in the middle cell); float (page-anchored at 18pt); valign (a 45pt row, top/centre/bottom); borders-thick
	 * (3pt borders).  Read the header's lines and borders (y), the body's first baseline on pages 1 and 2, and the body
	 * twin's rows.
	 */
	private static Probe headerTableProbe(String v) {
		return new Probe("header-table-" + v,
				"a table in the header (" + v + ") reaching below the top margin, with its body twin.  Read the header's "
				+ "lines and borders, the body's first baseline on pages 1 and 2, and the twin's rows", () -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 720, 1440, 1440, 1440);
			d.sectPr().getPgSz().setCode(null);
			d.headerFooterDistance(360, 720);
			d.documentDefaultRun(SERIF, 24);
			org.docx4j.wml.Style hs = d.pkg().getMainDocumentPart().getStyleDefinitionsPart().getStyleById("Header");
			org.docx4j.wml.PPrBase.Spacing sp = F.createPPrBaseSpacing();
			sp.setAfter(BigInteger.ZERO);
			sp.setLine(BigInteger.valueOf(240));
			sp.setLineRule(STLineSpacingRule.AUTO);
			hs.getPPr().setSpacing(sp);
			String above = "";
			if (v.equals("tab-overflow-above")) {
				StringBuilder tabs = new StringBuilder();
				for (int i = 0; i < 20; i++) tabs.append(TAB_RUN);
				above = htP(false, "<w:ind w:left=\"-567\"/>", tabs + r(null, " ".repeat(124)));
			}
			String after = v.equals("no-p-after") ? "" : htP(v.equals("spacing-after"), "", "");
			java.util.List<Object> header = rawBlocks(above + "<w:tbl>" + headerTableInner(v, "H") + "</w:tbl>" + after);
			for (Object o : header) if (org.docx4j.XmlUtils.unwrap(o) instanceof Tbl) placePictures(d, (Tbl) org.docx4j.XmlUtils.unwrap(o));
			d.addHeaderContent(HdrFtrRef.DEFAULT, header);
			footerFieldBody(d, v, 3);
			if (!v.equals("float")) { // a page-anchored twin would float onto the header
				Tbl twin = d.add(rawTbl(headerTableInner(v, "B")));
				placePictures(d, twin);
			}
			footerFieldBody(d, v + " after twin", 84);
			return d.pkg();
		});
	}

	/** w:tblPr's children in their schema order (CT_TblPr), so a variant can replace or add one by name. */
	private static final String[] TBLPR_ORDER = { "tblStyle", "tblpPr", "tblOverlap", "bidiVisual", "tblStyleRowBandSize",
			"tblStyleColBandSize", "tblW", "jc", "tblCellSpacing", "tblInd", "tblBorders", "shd", "tblLayout", "tblCellMar",
			"tblLook", "tblCaption", "tblDescription", "tblPrChange" };

	private static final String TOUCH_LOOK = "<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"1\" "
			+ "w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"1\"/>";

	private static final String TOUCH_FLOAT = "<w:tblpPr w:leftFromText=\"180\" w:rightFromText=\"180\" w:vertAnchor=\"text\" "
			+ "w:tblpY=\"1\"/>";

	/** The two touching tables' shared w:tblPr: no style, 9026 twips fixed, single borders, look 04A0. */
	private static java.util.Map<String, String> touchingBase() {
		java.util.Map<String, String> m = new java.util.HashMap<>();
		m.put("tblW", "<w:tblW w:w=\"9026\" w:type=\"dxa\"/>");
		m.put("tblBorders", BORDERS);
		m.put("tblLayout", "<w:tblLayout w:type=\"fixed\"/>");
		m.put("tblLook", TOUCH_LOOK);
		return m;
	}

	private static String tblPrOf(java.util.Map<String, String> m) {
		StringBuilder sb = new StringBuilder("<w:tblPr>");
		for (String k : TBLPR_ORDER) if (m.get(k) != null) sb.append(m.get(k));
		return sb.append("</w:tblPr>").toString();
	}

	/** A table's XML (w:tbl itself): its tblPr, a grid, and rows labelled "&lt;name&gt; r&lt;i&gt; c&lt;j&gt;", each
	 *  cell as wide as its grid column; header: the first row is a w:tblHeader row; deleted: every row is a
	 *  tracked deletion; insFrom (1-based, 0 for none): that row and those after it are tracked insertions. */
	private static String touchingTbl(String name, java.util.Map<String, String> tblPr, int[] cols, int rows,
			boolean header, boolean deleted, int insFrom) {
		StringBuilder sb = new StringBuilder("<w:tbl>").append(tblPrOf(tblPr)).append(grid(cols));
		for (int i = 1; i <= rows; i++) {
			boolean inserted = insFrom > 0 && i >= insFrom;
			String trPr = (header && i == 1 ? "<w:tblHeader/>" : "") + (deleted ? "<w:del" + touchRevAttrs() + "/>" : "")
					+ (inserted ? "<w:ins" + touchRevAttrs() + "/>" : "");
			sb.append("<w:tr>").append(trPr.isEmpty() ? "" : "<w:trPr>" + trPr + "</w:trPr>");
			for (int j = 0; j < cols.length; j++) {
				String label = (header && i == 1 ? name + " header c" : name + " r" + i + " c") + (j + 1);
				String content = deleted ? "<w:del" + touchRevAttrs() + ">" + rDel(null, label) + "</w:del>"
						: inserted ? "<w:ins" + touchRevAttrs() + ">" + txt(label) + "</w:ins>" : txt(label);
				sb.append(tc(cols[j], null, content));
			}
			sb.append("</w:tr>");
		}
		return sb.append("</w:tbl>").toString();
	}

	/** Block-level content from XML (any number of w:p, w:tbl, w:sdt, w:bookmarkStart ...), via a w:body. */
	private static List<Object> rawBlocks(String xml) throws Exception {
		Object o = org.docx4j.XmlUtils.unmarshalString("<w:body " + W_NS + ">" + xml + "</w:body>");
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		return new ArrayList<>(((org.docx4j.wml.Body) o).getContent());
	}

	/**
	 * touching-tables-&lt;variant&gt; (17.3.9; CR-098 phase 0).  A table followed at once by another
	 * ({@code </w:tbl><w:tbl>}): which pairs does Word join into one table?  The ndb census (CR-098 §2.1): Word's
	 * re-saves joined 50 of 122 pairs and kept 72 apart; every pair kept apart differs in its tblStyle (46), floats
	 * (14), floated before a tracked change (5), differs in its tblLook (3) or has tracked rows (4); joined pairs
	 * differ only in properties a row's w:tblPrEx can carry, and Word's re-save writes them there.  Each variant is
	 * two tables A and B (2 rows, 2 columns: 9026 twips fixed, single borders, no style, look 04A0) touching, B (or
	 * the pair) changed in one thing: same (none); style (B TouchGrid); style-same (both TouchGrid); width (B 7000
	 * twips, grid 3500 x 2); width-pct (B 5000 pct); jc (B centred); ind (B indented 720); layout (B autofit);
	 * borders (B none); cellmar (B cell margins 0); look (B 0000); look-styled (both TouchGrid, B 06A0); spacing (B
	 * cell spacing 40); shd (B shaded); bidi (B bidiVisual); float (B floating); float-same (both, alike); overlap (B
	 * tblOverlap never, not floating); caption (B tblCaption); grid-shift (B grid 4400/4626); grid-cols (B three
	 * columns); header (A one w:tblHeader row, B 70 rows); header-style (the same, B TouchGrid); bookmark (a
	 * bookmark between); sdt (B in a block content control); delmark (an empty paragraph between whose mark is a
	 * tracked deletion); cell (the pair in a table cell); header-part (the pair in the page header); tracked-old (A
	 * with a w:tblPrChange, B none, current properties alike); tracked-deleted (5fbd8a7228's shape: B's rows all
	 * deleted, B's properties A's old ones).  gold-w19b (§2.2's open items): layout-reversed (A autofit, B fixed);
	 * jc-narrow (B 7000 wide, centred); bandsize (both TouchGrid, B tblStyleRowBandSize 2); description (B
	 * tblDescription); header-b (B's first row w:tblHeader, B 70 rows); ind-autofit (both autofit, B indented 720);
	 * both-changed (each with its own, alike, w:tblPrChange); layout-from-old (A no tblLayout but a w:tblPrChange whose
	 * old one is fixed); changed-inserted (A with a w:tblPrChange, B's rows all tracked insertions); split-inserted
	 * (one table, A with a w:tblPrChange, its rows 3 and 4 tracked insertions; no B).  Read from Word's re-save
	 * whether A and B are one w:tbl, and any w:tblPrEx; from the PDF the grid, the borders between, and (header) the
	 * header row on page 2.
	 * @since 17.3.9
	 */
	private static Probe touchingTablesProbe(String v) {
		return new Probe("touching-tables-" + v,
				"two touching tables, B (or the pair) changed by '" + v + "'.  Read from Word's re-save whether they are one "
				+ "w:tbl, and the PDF's grid and header rows", () -> {
			Doc d = Doc.create(15);
			touchRevisionId = 9800;
			String styleXml = "<w:style w:type=\"table\" w:styleId=\"%s\"><w:name w:val=\"%s\"/><w:basedOn w:val=\"TableNormal\"/>"
					+ "<w:uiPriority w:val=\"39\"/><w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
					+ "<w:tblPr>" + BORDERS + "</w:tblPr></w:style>";
			rawStyle(d, String.format(styleXml, "TouchGrid", "Touch Grid"));
			java.util.Map<String, String> a = touchingBase(), b = touchingBase();
			int[] gridA = { 4513, 4513 }, gridB = { 4513, 4513 };
			int rowsA = 2, rowsB = 2;
			boolean header = false, headerB = false, deletedB = false, noB = false;
			int insFromA = 0, insFromB = 0;
			String between = "", wrapB = null;
			switch (v) {
			case "same": break;
			case "style": b.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>"); break;
			case "style-same": a.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>"); b.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>"); break;
			case "width": b.put("tblW", "<w:tblW w:w=\"7000\" w:type=\"dxa\"/>"); gridB = new int[] { 3500, 3500 }; break;
			case "width-pct": b.put("tblW", "<w:tblW w:w=\"5000\" w:type=\"pct\"/>"); break;
			case "jc": b.put("jc", "<w:jc w:val=\"center\"/>"); break;
			case "ind": b.put("tblInd", "<w:tblInd w:w=\"720\" w:type=\"dxa\"/>"); break;
			case "layout": b.remove("tblLayout"); break;
			case "borders": b.remove("tblBorders"); break;
			case "cellmar": b.put("tblCellMar", "<w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar>"); break;
			case "look": b.put("tblLook", "<w:tblLook w:val=\"0000\" w:firstRow=\"0\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"0\"/>"); break;
			case "look-styled":
				a.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>"); b.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>");
				b.put("tblLook", "<w:tblLook w:val=\"06A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"1\" w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"1\"/>");
				break;
			case "spacing": b.put("tblCellSpacing", "<w:tblCellSpacing w:w=\"40\" w:type=\"dxa\"/>"); break;
			case "shd": b.put("shd", "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"D9D9D9\"/>"); break;
			case "bidi": b.put("bidiVisual", "<w:bidiVisual/>"); break;
			case "float": b.put("tblpPr", TOUCH_FLOAT); break;
			case "float-same": a.put("tblpPr", TOUCH_FLOAT); b.put("tblpPr", TOUCH_FLOAT); break;
			case "overlap": b.put("tblOverlap", "<w:tblOverlap w:val=\"never\"/>"); break;
			case "caption": b.put("tblCaption", "<w:tblCaption w:val=\"Table B\"/>"); break;
			case "grid-shift": gridB = new int[] { 4400, 4626 }; break;
			case "grid-cols": gridB = new int[] { 3000, 3000, 3026 }; break;
			case "header": header = true; rowsA = 1; rowsB = 70; break;
			case "header-style": header = true; rowsA = 1; rowsB = 70; b.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>"); break;
			case "bookmark": between = "<w:bookmarkStart w:id=\"7\" w:name=\"between\"/><w:bookmarkEnd w:id=\"7\"/>"; break;
			case "sdt": wrapB = "<w:sdt><w:sdtPr><w:id w:val=\"98001\"/></w:sdtPr><w:sdtContent>%s</w:sdtContent></w:sdt>"; break;
			case "delmark": between = "<w:p><w:pPr><w:rPr><w:del" + touchRevAttrs() + "/></w:rPr></w:pPr></w:p>"; break;
			case "cell": case "header-part": break;
			case "tracked-old": a.put("tblPrChange", touchTblPrChange()); break;
			case "tracked-deleted":
				a.put("tblPrChange", touchTblPrChange());
				b.put("tblW", "<w:tblW w:w=\"0\" w:type=\"auto\"/>"); b.put("tblInd", "<w:tblInd w:w=\"113\" w:type=\"dxa\"/>");
				deletedB = true; break;
			case "layout-reversed": a.remove("tblLayout"); break;
			case "jc-narrow": b.put("tblW", "<w:tblW w:w=\"7000\" w:type=\"dxa\"/>"); gridB = new int[] { 3500, 3500 };
				b.put("jc", "<w:jc w:val=\"center\"/>"); break;
			case "bandsize":
				a.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>"); b.put("tblStyle", "<w:tblStyle w:val=\"TouchGrid\"/>");
				b.put("tblStyleRowBandSize", "<w:tblStyleRowBandSize w:val=\"2\"/>"); break;
			case "description": b.put("tblDescription", "<w:tblDescription w:val=\"Table B described\"/>"); break;
			case "header-b": headerB = true; rowsB = 70; break;
			case "ind-autofit": a.remove("tblLayout"); b.remove("tblLayout"); b.put("tblInd", "<w:tblInd w:w=\"720\" w:type=\"dxa\"/>"); break;
			case "both-changed": a.put("tblPrChange", touchTblPrChange()); b.put("tblPrChange", touchTblPrChange()); break;
			case "layout-from-old": a.remove("tblLayout"); a.put("tblPrChange", touchTblPrChange()); break;
			case "changed-inserted": a.put("tblPrChange", touchTblPrChange()); insFromB = 1; break;
			case "split-inserted": a.put("tblPrChange", touchTblPrChange()); rowsA = 4; insFromA = 3; noB = true; break;
			default: throw new IllegalArgumentException(v);
			}
			String tA = touchingTbl("A", a, gridA, rowsA, header, false, insFromA);
			String tB = noB ? "" : touchingTbl("B", b, gridB, rowsB, headerB, deletedB, insFromB);
			if (wrapB != null) tB = String.format(wrapB, tB);
			String pair = tA + between + tB;
			d.para("touching-tables-" + v).noLabel().font(SANS, 16).add();
			if ("cell".equals(v)) {
				// the pair inside a one-cell table 9026 wide (tables 8000: the cell's margins), a paragraph last in the cell
				String inner = pair.replace("w:w=\"9026\" w:type=\"dxa\"/>", "w:w=\"8000\" w:type=\"dxa\"/>")
						.replace("w:w=\"4513\"", "w:w=\"4000\"");
				pair = "<w:tbl>" + tblPrOf(touchingBase()) + grid(9026) + "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"9026\" w:type=\"dxa\"/>"
						+ "</w:tcPr><w:p>" + txt("outer cell") + "</w:p>" + inner + "<w:p/></w:tc></w:tr></w:tbl>";
			}
			if ("header-part".equals(v)) {
				List<Object> hdr = rawBlocks(pair + "<w:p/>");
				d.addHeaderContent(HdrFtrRef.DEFAULT, hdr);
				d.para("the touching tables are in the page header").noLabel().font(SANS, 16).add();
			} else {
				for (Object o : rawBlocks(pair)) d.mdp().getContent().add(o);
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * cell-emergency-break-runs (17.3.9; ndb1 D rank 8 cause B).  In a column too narrow for a word, docx4j broke
	 * "Limitations" written as two runs ("L" + "imitations") nowhere at the run boundary, and its repeated header row
	 * came out 11.5pt short of Word's on 11 pages.  One-column fixed tables of 240 twips (the compare's narrow column;
	 * default cell margins) and of 720: the word as one run, as two runs, and as two runs the second inside w:ins
	 * (cut with markup off, so the insertion is plain); and "AB" as one and two runs.  Read where each word breaks and
	 * the row heights.
	 */
	private static Probe emergencyBreakRunsProbe() {
		return new Probe("cell-emergency-break-runs",
				"one-column fixed tables of 240 and 720 twips holding \"Limitations\" as one run, two runs, and two runs the "
				+ "second in w:ins, and \"AB\" as one and two runs.  Read where each word breaks and the row heights", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 20);
			for (int w : new int[] { 240, 720 }) {
				d.para("column " + w + " twips").noLabel().font(SANS, 16).before(240).add();
				String tblPr = "<w:tblPr><w:tblW w:w=\"" + w + "\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>" + BORDERS + "</w:tblPr>";
				String[] cases = { txt("Limitations"), txt("L") + txt("imitations"), txt("L") + ins(txt("imitations")),
						txt("AB"), txt("A") + txt("B") };
				StringBuilder t = new StringBuilder(tblPr + grid(w));
				for (String cnt : cases) t.append("<w:tr>").append(tc(w, null, cnt)).append("</w:tr>");
				d.add(rawTbl(t.toString()));
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * cell-indent-exceeds-width (17.3.9; ndb1 §2 #4, C 6fff).  A paragraph whose left indent is wider than its cell:
	 * Word sets one character a line, clipped by the cell, and the row grows (6fff: 3 pages); docx4j sets one
	 * overflowing line.  A one-column fixed table of 2800 twips (140pt), each row a paragraph with w:ind left 2000,
	 * 2700, 2800 and 5040, then left 3000 hanging 2800; then body paragraphs with left 9500 and 9026 (past and at the
	 * A4 measure).  Read characters per line, their x, each row's height and whether text is clipped.
	 */
	private static Probe cellIndentProbe() {
		return new Probe("cell-indent-exceeds-width",
				"a 140pt cell with paragraphs indented 100, 135, 140 and 252pt and 150 hanging 140; body paragraphs indented "
				+ "past and to the measure.  Read characters per line, x, row heights, clipping", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 20);
			String tblPr = "<w:tblPr><w:tblW w:w=\"2800\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>" + BORDERS + "</w:tblPr>";
			StringBuilder t = new StringBuilder(tblPr + grid(2800));
			String[][] inds = { { "2000", "0" }, { "2700", "0" }, { "2800", "0" }, { "5040", "0" }, { "3000", "2800" } };
			for (String[] ind : inds) {
				String pPr = "<w:pPr><w:ind w:left=\"" + ind[0] + "\"" + ("0".equals(ind[1]) ? "" : " w:hanging=\"" + ind[1] + "\"")
						+ "/></w:pPr>";
				t.append("<w:tr>").append(tc(2800, null, pPr + txt("left " + ind[0] + " hanging " + ind[1] + " text"))).append("</w:tr>");
			}
			d.add(rawTbl(t.toString()));
			d.add(rawP("<w:pPr><w:ind w:left=\"9500\"/></w:pPr>" + txt("body left 9500 text")));
			d.add(rawP("<w:pPr><w:ind w:left=\"9026\"/></w:pPr>" + txt("body left 9026 text")));
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-cellspacing-autofit-compat&lt;mode&gt; (17.3.9; ndb1 D rank 25 cause N).  Tables with cell spacing, an auto
	 * width and a grid over the measure: Word's edge sits on the margin and its columns are 1.2-1.4pt narrower than
	 * docx4j's (mode 12).  tblW auto, tblCellSpacing 50, cell margins 80, three equal grid columns summing to 95, 100
	 * and 104% of the A4 measure (9026 twips), each autofit and then fixed.  Read the first text x, each column's
	 * text x and the last column's right edge.
	 */
	private static Probe cellSpacingAutofitProbe(int mode) {
		return new Probe("table-cellspacing-autofit-compat" + mode,
				"tblW auto, cell spacing 50, margins 80, grids of 95/100/104% of the measure, autofit and fixed, mode " + mode
				+ ".  Read each column's text x and the last column's right edge", () -> {
			Doc d = Doc.create(mode);
			for (String layout : new String[] { "autofit", "fixed" }) {
				for (int pct : new int[] { 95, 100, 104 }) {
					int col = 9026 * pct / 300;
					d.para(layout + ", grid " + pct + "% (3 x " + col + ")").noLabel().font(SANS, 16).before(200).add();
					String tblPr = "<w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblCellSpacing w:w=\"50\" w:type=\"dxa\"/>"
							+ (layout.equals("fixed") ? "<w:tblLayout w:type=\"fixed\"/>" : "") + BORDERS
							+ "<w:tblCellMar><w:left w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"80\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>";
					StringBuilder t = new StringBuilder(tblPr + grid(col, col, col));
					for (int r = 1; r <= 2; r++) {
						t.append("<w:tr>");
						for (int k = 1; k <= 3; k++) t.append(tc(col, null, txt("r" + r + "c" + k + " " + prose(1, r + k).substring(0, 30))));
						t.append("</w:tr>");
					}
					d.add(rawTbl(t.toString()));
				}
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-cantsplit-tall-header (17.3.9; ndb1 §2 #4, A R1).  w:cantSplit rows under a repeated header row more than
	 * half a page tall: on rank 1 Word ran such rows off the page and docx4j divided them (35 extra pages).  A4, a
	 * header row (w:tblHeader) of exactly 8375 twips (0.6 of the body) and four rows of exactly 6979 (0.5): first with
	 * w:cantSplit on every row, then without.  Read where each row starts, whether it is divided, and the page count.
	 */
	private static Probe cantSplitTallHeaderProbe() {
		return new Probe("table-cantsplit-tall-header",
				"a repeated header row of 0.6 page over four rows of 0.5 page, with w:cantSplit and without.  Read where each "
				+ "row starts, whether it is divided, and the page count", () -> {
			Doc d = Doc.create(15);
			for (boolean cant : new boolean[] { true, false }) {
				d.para(cant ? "with w:cantSplit" : "without w:cantSplit").noLabel().font(SANS, 16).add();
				String tblPr = "<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>" + BORDERS + "</w:tblPr>";
				StringBuilder t = new StringBuilder(tblPr + grid(4513, 4513));
				t.append("<w:tr><w:trPr><w:tblHeader/><w:trHeight w:val=\"8375\" w:hRule=\"exact\"/></w:trPr>")
						.append(tc(4513, null, txt("header A"))).append(tc(4513, null, txt("header B"))).append("</w:tr>");
				for (int r = 1; r <= 4; r++) {
					t.append("<w:tr><w:trPr>").append(cant ? "<w:cantSplit/>" : "").append("<w:trHeight w:val=\"6979\" w:hRule=\"exact\"/></w:trPr>")
							.append(tc(4513, null, txt((cant ? "kept" : "split") + " row " + r))).append(tc(4513, null, txt("r" + r)))
							.append("</w:tr>");
				}
				d.add(rawTbl(t.toString()));
				d.pageBreak();
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * float-anchor-keeplines-&lt;variant&gt; (17.3.9; fork fop/CR-072 §6, be1fd554f4).  docx4j writes a floating table
	 * as an fo:float inside its anchor paragraph's block, so the anchor's w:keepLines (keep-together, inherited) holds
	 * every row together and the table cannot split; be1fd554f4's anchor is an empty Heading 1 with keepLines.  Does
	 * Word let a paragraph's keepLines (and keepNext, as a heading has) hold a table floating from it?  As
	 * float-empty-anchor-next (35 exact 14pt filler lines, a full-width text-anchored table of 15 exact 16pt rows at
	 * tblpY 0 crossing the foot), the anchor: (keeplines) w:keepLines and w:keepNext, holding the text "anchor"; (bare)
	 * the same with no runs.  Read which rows fall on which page and where the anchor goes.
	 * @since 17.3.9
	 */
	private static Probe floatAnchorKeepLinesProbe(String variant) {
		return new Probe("float-anchor-keeplines-" + variant,
				"a full-width text-anchored floating table crossing the page's foot, its anchor paragraph keepLines and "
				+ "keepNext (" + variant + "), paragraphs after.  Read which rows fall on which page and where the anchor goes",
				() -> {
			Doc d = Doc.create(15);
			d.para("float-anchor-keeplines, " + variant).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
			for (int i = 1; i <= 35; i++) {
				d.para("filler " + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
			}
			Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
			for (int r = 1; r <= 15; r++) {
				t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell("row " + r, SERIF, 20, 1, 4513),
						t.cell("r" + r, SERIF, 20, 1, 4513));
			}
			d.add(t.build());
			String run = variant.equals("bare") ? "" : r(null, "anchor");
			d.add(rawP("<w:pPr><w:keepNext/><w:keepLines/><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" "
					+ "w:lineRule=\"exact\"/></w:pPr>" + run));
			for (int i = 1; i <= 6; i++) d.para("after " + i + " " + prose(2, i)).after(160).add();
			return d.pkg();
		});
	}

	/**
	 * float-anchor-space-before (17.3.9; fork fop/CR-072 §6).  Where does a text-anchored table at tblpY 0 stand
	 * against its anchor paragraph's space-before: at the top of the space, or at the anchor's line below it?  The
	 * fork places it below and tests the fit from above, so a table that "fits" can end past the foot by up to the
	 * space.  Case 1 (page 1): 10 filler lines, then the table (6 exact 16pt rows, full width) in an anchor with
	 * w:spacing before 480 (24pt) and the text "anchor 1".  Case 2 (page 2): 35 filler lines, then the same with 15
	 * rows, crossing the page's foot.  Exact 14pt filler lines.  Read each table's top against the line before the
	 * anchor and the anchor's own line, and in case 2 which rows fall on which page.
	 * @since 17.3.9
	 */
	private static Probe floatAnchorSpaceBeforeProbe() {
		return new Probe("float-anchor-space-before",
				"text-anchored tables at tblpY 0 whose anchor has 24pt space-before: mid-page (6 rows) and crossing the "
				+ "page's foot (15 rows).  Read each table's top against the previous line and the anchor's line", () -> {
			Doc d = Doc.create(15);
			for (int c = 1; c <= 2; c++) {
				int fill = c == 1 ? 10 : 35, rows = c == 1 ? 6 : 15;
				d.para("float-anchor-space-before, case " + c).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				for (int i = 1; i < fill; i++) {
					d.para("filler " + c + "." + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				Doc.Table t = new Doc.Table(4513, 4513).fixedLayout().floating("text", "margin", 0, null, 0, null);
				for (int r = 1; r <= rows; r++) {
					t.rowOf(320, org.docx4j.wml.STHeightRule.EXACT, t.cell("case " + c + " row " + r, SERIF, 20, 1, 4513),
							t.cell("r" + r, SERIF, 20, 1, 4513));
				}
				d.add(t.build());
				d.add(rawP("<w:pPr><w:spacing w:before=\"480\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>"
						+ r(null, "anchor " + c)));
				for (int i = 1; i <= 3; i++) d.para("after " + c + "." + i + " " + prose(2, i)).after(160).add();
				if (c == 1) d.pageBreak();
			}
			return d.pkg();
		});
	}

	/** A fixed table from a compact geometry: grid columns; rows as "gridBefore|gridAfter|tcWxSpan,..." (17.3.9). */
	private static Tbl geometryTable(int tblW, String tblPrExtra, String grid, String[] rows, String label) throws Exception {
		String[] g = grid.split(",");
		int[] cols = new int[g.length];
		for (int i = 0; i < g.length; i++) cols[i] = Integer.parseInt(g[i]);
		StringBuilder t = new StringBuilder("<w:tblPr><w:tblW w:w=\"" + tblW + "\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>"
				+ BORDERS + (tblPrExtra == null ? "" : tblPrExtra) + "</w:tblPr>" + grid(cols));
		int n = 0;
		for (String row : rows) {
			String[] parts = row.split("\\|");
			int before = Integer.parseInt(parts[0]), after = Integer.parseInt(parts[1]);
			t.append("<w:tr>");
			if (before > 0 || after > 0) {
				t.append("<w:trPr>").append(before > 0 ? "<w:gridBefore w:val=\"" + before + "\"/>" : "")
						.append(after > 0 ? "<w:gridAfter w:val=\"" + after + "\"/>" : "").append("</w:trPr>");
			}
			for (String cell : parts[2].split(",")) {
				String[] ws = cell.split("x");
				int span = Integer.parseInt(ws[1]);
				t.append(tc(Integer.parseInt(ws[0]), span > 1 ? "<w:gridSpan w:val=\"" + span + "\"/>" : null, txt(label + (++n))));
			}
			t.append("</w:tr>");
		}
		return rawTbl(t.toString());
	}

	/**
	 * table-compare-merged-grid (17.3.9; ndb1 B rank 5, aeb0ace263).  Word's compare merges two tables' grids into one
	 * whose columns no row's cells follow - T1's grid sums to its tblW of 10116 but in the merged columns of both
	 * tables, T3's sums to 16181 (1.6 times), T5's to 9247 with columns of 5 twips - and Word drew one such table's
	 * deleted rows at 165.4 / 27.1 /
	 * 25.0 / 27.1 / 25.0 / 86.0pt, which neither the grid scaled to tblW, nor the rows' tcW, nor the old grid gives.
	 * Here are the geometries of aeb0ace263's T1, T3 and T5, exactly (grids, every row's tcW, spans, gridBefore and
	 * gridAfter; no revisions, placeholder text), fixed, borders on, A4.  Read every cell's left edge, row by row.
	 * @since 17.3.9
	 */
	private static Probe compareMergedGridProbe() {
		return new Probe("table-compare-merged-grid",
				"three fixed tables with a Word compare's merged grids (aeb0ace263's T1, T3 and T5 geometry, placeholder "
				+ "text).  Read every cell's left edge, row by row", () -> {
			Doc d = Doc.create(15);
			d.documentDefaultRun(SERIF, 16);
			d.para("T1: grid of 11 merged columns summing to the tblW, 10116").noLabel().font(SANS, 16).add();
			d.add(geometryTable(10116, null, "2127,758,1052,758,1052,751,752,739,739,739,649", new String[] {
					"0|0|2977x3,992x1,1418x1,982x1,984x1,964x1,964x1,835x1,835x1",
					"0|0|2977x1,992x1,1418x1,982x1,984x1,964x4,964x1,835x1" }, "a"));
			d.para("T3: grid of 20 columns summing to 16181 under tblW 10116").noLabel().font(SANS, 16).before(240).add();
			d.add(geometryTable(10116, null, "5,247,123,124,247,247,1134,992,850,284,708,284,708,1205,2089,2185,984,1966,964,835",
					new String[] { "0|0|2977x9,992x2,1418x2,982x1,984x2,964x1,964x2,835x1",
							"0|0|2977x11,992x2,1418x1,982x2,984x1,964x1,964x1,835x1",
							"1|5|988x5,1134x1,992x1,1134x2,992x2,4002x3",
							"1|5|2977x1,992x1,1418x1,982x1,984x1,964x1,964x1,835x2,835x2,835x3" }, "b"));
			d.para("T5: grid of 19 columns with 5-twip slivers, summing to 9247 under tblW 10116").noLabel().font(SANS, 16).before(240).add();
			d.add(geometryTable(10116, null, "5,489,5,489,5,1129,5,987,5,1129,5,987,5,2198,5,959,5,830,5",
					new String[] { "1|0|2977x2,992x2,1418x2,982x2,984x2,964x2,964x4,835x2",
							"1|0|2977x4,992x2,1418x2,982x2,984x2,964x2,964x2,835x2",
							"1|0|988x4,1134x2,992x2,1134x2,992x2,4002x6",
							"0|1|2977x2,992x2,1418x2,982x2,984x2,964x2,964x4,835x2",
							"0|1|2977x4,992x2,1418x2,982x2,984x2,964x2,964x2,835x2" }, "c"));
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-cellspacing-autofit-width-compat&lt;mode&gt; (17.3.9; ndb1 item 8).  An autofit table with cell spacing
	 * whose grid is wider than the measure: Word narrowed table-cellspacing-autofit's to 9017 twips of the 9026
	 * measure in mode 15 and to 9407 in modes 12 and 14, which no rule docx4j has gives.  tblW auto, three equal grid
	 * columns summing to 104, 120 and 150% of the A4 measure, spacing 0, 50, 100 and 200, cell margins 80, borders
	 * on.  Read each table's right edge and its columns' text x.
	 */
	private static Probe cellSpacingAutofitWidthProbe(int mode) {
		return new Probe("table-cellspacing-autofit-width-compat" + mode,
				"autofit tables, grids of 104/120/150% of the measure, cell spacing 0/50/100/200, mode " + mode
				+ ".  Read each table's right edge and column x", () -> {
			Doc d = Doc.create(mode);
			for (int spacing : new int[] { 0, 50, 100, 200 }) {
				for (int pct : new int[] { 104, 120, 150 }) {
					int col = 9026 * pct / 300;
					d.para("spacing " + spacing + ", grid " + pct + "% (3 x " + col + ")").noLabel().font(SANS, 16).before(160).add();
					String tblPr = "<w:tblPr><w:tblW w:w=\"0\" w:type=\"auto\"/>"
							+ (spacing > 0 ? "<w:tblCellSpacing w:w=\"" + spacing + "\" w:type=\"dxa\"/>" : "") + BORDERS
							+ "<w:tblCellMar><w:left w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"80\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>";
					StringBuilder t = new StringBuilder(tblPr + grid(col, col, col));
					t.append("<w:tr>");
					for (int k = 1; k <= 3; k++) t.append(tc(col, null, txt("s" + spacing + " p" + pct + " c" + k)));
					t.append("</w:tr>");
					d.add(rawTbl(t.toString()));
				}
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-cellspacing-borderless-compat12 (17.3.9; ndb1 D rank 25 cause N, 7546c69e4c).  The cell-spacing probes
	 * hang their mode-12 tables (text at 72.02), but 7546c69e4c's start further in (81.14); its tables have no
	 * borders, the probes always had.  Here 7546c69e4c's table geometry (A4, mode 12; autofit, spacing 50, cell
	 * margins 80 all round; T0 with tblInd 180, cells 3000 / 6000 over a grid of 1846 / 7359; T1 cells 2400, 3300
	 * spanning 3 and 3300 spanning 3 over 2456 / 1114 / 1168 / 1113 / 1158 / 1168 / 1208; T3 5000 and three of 1000
	 * over 5039 / 1074 / 1074 / 1074 / 1124), first without borders, then with.  Read each column's text x and the
	 * tables' edges.
	 */
	private static Probe cellSpacingBorderlessProbe() {
		return new Probe("table-cellspacing-borderless-compat12",
				"7546c69e4c's cell-spacing table geometry (autofit, spacing 50, margins 80), without borders and then with, "
				+ "mode 12.  Read each column's text x and the tables' edges", () -> {
			Doc d = Doc.create(12);
			for (boolean borders : new boolean[] { false, true }) {
				d.para(borders ? "with borders" : "without borders").noLabel().font(SANS, 16).before(200).add();
				String mar = "<w:tblCellMar><w:top w:w=\"80\" w:type=\"dxa\"/><w:left w:w=\"80\" w:type=\"dxa\"/>"
						+ "<w:bottom w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"80\" w:type=\"dxa\"/></w:tblCellMar>";
				String base = "<w:tblW w:w=\"0\" w:type=\"auto\"/><w:tblCellSpacing w:w=\"50\" w:type=\"dxa\"/>";
				String b = borders ? BORDERS : "";
				d.add(rawTbl("<w:tblPr>" + base + "<w:tblInd w:w=\"180\" w:type=\"dxa\"/>" + b + mar + "</w:tblPr>" + grid(1846, 7359)
						+ "<w:tr>" + tc(3000, null, txt("T0 left")) + tc(6000, null, txt("T0 right")) + "</w:tr>"));
				d.para("between").add();
				d.add(rawTbl("<w:tblPr>" + base + b + mar + "</w:tblPr>" + grid(2456, 1114, 1168, 1113, 1158, 1168, 1208)
						+ "<w:tr>" + tc(2400, null, txt("T1 a")) + tc(3300, "<w:gridSpan w:val=\"3\"/>", txt("T1 b"))
						+ tc(3300, "<w:gridSpan w:val=\"3\"/>", txt("T1 c")) + "</w:tr>"));
				d.para("between").add();
				d.add(rawTbl("<w:tblPr>" + base + b + mar + "</w:tblPr>" + grid(5039, 1074, 1074, 1074, 1124)
						+ "<w:tr>" + tc(5000, null, txt("T3 a")) + tc(1000, null, txt("b")) + tc(1000, null, txt("c"))
						+ tc(1000, null, txt("d")) + tc(1000, null, txt("e")) + "</w:tr>"));
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-cantsplit-auto-header (17.3.9; ndb1 A R1, after table-cantsplit-tall-header).  That probe's rows were of
	 * exact height, so they could not split either way: Word set its 0.6-page header alone on a page, then each half-page
	 * row alone with no repeated header, while ndb's 5fbd8a7228 repeats its header with a row running over the footer.
	 * Here the rows are of auto height: a repeated header (w:tblHeader) of 28 lines and four rows of 24 lines each (12pt
	 * on 14pt), first every row w:cantSplit, then none.  Read where each row starts and ends, whether it is divided,
	 * whether the header repeats, and the page count.
	 *
	 * <p>Word (gold-w5, mode 15): the header alone on page 2, then the kept rows whole, two a page, with no repeated
	 * header (11 pages); without w:cantSplit the header repeats on every page.  5fbd8a7228 is mode 14, hence the
	 * -compat14 and -compat12 variants (gold-w6): whether the old table layout repeats the header and runs the row
	 * past the foot instead.</p>
	 */
	private static Probe cantSplitAutoHeaderProbe(int mode) {
		return new Probe("table-cantsplit-auto-header" + (mode == 15 ? "" : "-compat" + mode),
				"a repeated header of 28 lines over four rows of 24 lines (auto height), with w:cantSplit and without.  Read "
				+ "where each row starts, whether it is divided, whether the header repeats, the page count", () -> {
			Doc d = Doc.create(mode);
			for (boolean cant : new boolean[] { true, false }) {
				d.para(cant ? "with w:cantSplit" : "without w:cantSplit").noLabel().font(SANS, 16).add();
				String tblPr = "<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>" + BORDERS + "</w:tblPr>";
				StringBuilder t = new StringBuilder(tblPr + grid(4513, 4513));
				StringBuilder h = new StringBuilder();
				String sp = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>";
				for (int i = 1; i <= 28; i++) h.append("<w:p>").append(sp).append(txt("header line " + i)).append("</w:p>");
				t.append("<w:tr><w:trPr><w:tblHeader/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>")
						.append(h).append("</w:tc>").append(tc(4513, null, txt("header B"))).append("</w:tr>");
				for (int r = 1; r <= 4; r++) {
					StringBuilder c = new StringBuilder();
					for (int i = 1; i <= 24; i++) c.append("<w:p>").append(sp).append(txt((cant ? "kept" : "split") + " row " + r + " line " + i)).append("</w:p>");
					t.append("<w:tr>").append(cant ? "<w:trPr><w:cantSplit/></w:trPr>" : "")
							.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>").append(c).append("</w:tc>")
							.append(tc(4513, null, txt("r" + r))).append("</w:tr>");
				}
				d.add(rawTbl(t.toString()));
				d.pageBreak();
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-heading-before-tall-table[-compat14] (17.3.9, ndb2; 5fbd8a7228's p93).  Word sets that document's heading
	 * "Endnote 3 - Legislation history" (w:pageBreakBefore, no w:keepNext) and an empty paragraph alone on a page and
	 * starts the table after it on the next: a repeated header row (w:tblHeader, w:cantSplit, about 470pt) over
	 * w:cantSplit rows.  In gold-w6 (mode 14) Word left a header with the title before it where the header and the
	 * first row fit no page together.  Here they fit a fresh page but not after the heading.  Five cases, each opening
	 * a page, 12pt on exact 14pt lines (49 a page): (1) the heading (16pt, 6pt before and after, no keeps), an empty
	 * paragraph, a table of a 28-line header (w:tblHeader, w:cantSplit) over w:cantSplit rows of 20, 10 and 10 lines;
	 * (2) as 1, the heading w:keepNext and w:keepLines; (3) as 1, the rows not w:cantSplit; (4) as 1, the header not
	 * w:cantSplit; (5) 20 filler lines, then as 1 with a 12-line header.  Read on which page each case's header and
	 * first row fall, whether the heading is alone, and whether any row is divided.
	 * @since 17.3.9
	 */
	private static Probe headingBeforeTallTableProbe(int mode) {
		return new Probe("table-heading-before-tall-table" + (mode == 15 ? "" : "-compat" + mode),
				"a heading, an empty paragraph, then a table whose repeated header and first kept row fit a fresh page but "
				+ "not after the heading (five cases).  Read where each header and first row fall and whether the heading is alone", () -> {
			Doc d = Doc.create(mode);
			String sp = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>";
			for (int c = 1; c <= 5; c++) {
				boolean keeps = c == 2, rowsKept = c != 3, headerKept = c != 4;
				int headerLines = c == 5 ? 12 : 28;
				if (c > 1) d.pageBreak();
				if (c == 5) {
					for (int i = 1; i <= 20; i++) d.para("filler 5." + i).line(280, STLineSpacingRule.EXACT).before(0).after(0).add();
				}
				d.add(rawP("<w:pPr>" + (keeps ? "<w:keepNext/><w:keepLines/>" : "")
						+ "<w:spacing w:before=\"120\" w:after=\"120\"/></w:pPr>"
						+ "<w:r><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\"/><w:b/><w:sz w:val=\"32\"/></w:rPr><w:t>case " + c
						+ " heading</w:t></w:r>"));
				d.add(rawP(""));
				StringBuilder t = new StringBuilder("<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>"
						+ BORDERS + "</w:tblPr>" + grid(4513, 4513));
				t.append("<w:tr><w:trPr>").append(headerKept ? "<w:cantSplit/>" : "").append("<w:tblHeader/></w:trPr>")
						.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>");
				for (int i = 1; i <= headerLines; i++) {
					t.append("<w:p>").append(sp).append(txt("case " + c + " header line " + i)).append("</w:p>");
				}
				t.append("</w:tc>").append(tc(4513, null, txt("header B"))).append("</w:tr>");
				int[] lines = { 20, 10, 10 };
				for (int r = 1; r <= lines.length; r++) {
					t.append("<w:tr>").append(rowsKept ? "<w:trPr><w:cantSplit/></w:trPr>" : "")
							.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>");
					for (int i = 1; i <= lines[r - 1]; i++) {
						t.append("<w:p>").append(sp).append(txt("case " + c + " row " + r + " line " + i)).append("</w:p>");
					}
					t.append("</w:tc>").append(tc(4513, null, txt("r" + r))).append("</w:tr>");
				}
				d.add(rawTbl(t.toString()));
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/** Liberation Serif 12pt's line pitch in Word, in twips, by line rule: single 13.8pt (276), 1.5 lines 20.7pt (414),
	 *  double 27.6pt (552); an exact rule is its own value */
	private static int serifPitchTwips(int line, boolean exact) {
		return exact ? line : line * 276 / 240;
	}

	/** An empty-looking spacer paragraph of an exact height, labelled in small type, opening a case (on a new page but
	 *  the first): the probes below step it across a line pitch so that the page foot falls at each point of a line */
	private static String spacerXml(int heightTwips, boolean newPage, String label) {
		return "<w:pPr>" + (newPage ? "<w:pageBreakBefore/>" : "") + "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + heightTwips
				+ "\" w:lineRule=\"exact\"/></w:pPr>" + r("<w:rFonts w:ascii=\"" + SANS + "\" w:hAnsi=\"" + SANS + "\"/><w:sz w:val=\"16\"/>", label);
	}

	/** One line of Liberation Serif 12pt in its own paragraph, at this line rule */
	private static String serifLineXml(String text, int line, boolean exact) {
		return "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + line + "\" w:lineRule=\"" + (exact ? "exact" : "auto")
				+ "\"/></w:pPr>" + r("<w:rFonts w:ascii=\"" + SERIF + "\" w:hAnsi=\"" + SERIF + "\"/><w:sz w:val=\"24\"/>", text);
	}

	/**
	 * footnote-fit-line-extent-{auto480,auto240,exact28} (17.3.9; ndb2 cause 6, register footnote-fit-line-extent,
	 * 689072d58f).  Above a footnote area, does Word fit the page's last body line by its text (the glyphs' descent)
	 * or by its whole line box (with the leading a double-spaced line carries below its baseline)?  689072d58f says
	 * the box, from one document.  Each case is a page: a spacer of 20pt plus k/8 of a line pitch (k = 0 to 8), then
	 * one-line paragraphs of Liberation Serif 12pt at the probe's line rule (double, single, or exact 28pt) running
	 * past the foot, the first carrying a footnote of one line or of two (Liberation Serif 10pt, single).  Stepping the
	 * spacer across a pitch puts the foot at every point of the last line once.  Read, per case, the last body line
	 * on the case's first page, its baseline, and the first footnote line's baseline.
	 * @since 17.3.9
	 */
	private static Probe footnoteFitLineExtentProbe(String spacing) {
		boolean exact = spacing.startsWith("exact");
		int line = "auto480".equals(spacing) ? 480 : "auto240".equals(spacing) ? 240 : 560;
		int pitch = serifPitchTwips(line, exact);
		int lines = 15840 / pitch + 2;
		return new Probe("footnote-fit-line-extent-" + spacing,
				"cases of one page: a spacer stepped across a line pitch, then " + spacing + " lines past the foot, the first with a "
				+ "footnote of one or two lines.  Read per case the last body line on the page, its baseline, and the first "
				+ "footnote baseline", () -> {
			Doc d = Doc.create(15);
			String twoLines = "This note runs to a second line, so that the footnote area is a line taller: it says nothing but "
					+ "what it needs to fill the width of the column and wrap once onto a second line of its own.";
			int c = 0;
			for (int noteLines = 1; noteLines <= 2; noteLines++) {
				for (int k = 0; k <= 8; k++, c++) {
					String id = String.format("C%02d", c + 1);
					d.add(rawP(spacerXml(400 + k * pitch / 8, c > 0, id + " " + spacing + " note " + noteLines + " k " + k)));
					for (int i = 1; i <= lines; i++) {
						P p = rawP(serifLineXml(id + " line " + i + " of the body", line, exact));
						if (i == 1) {
							p.getContent().add(d.footnoteRef("Note " + id + ". " + (noteLines == 1 ? "A one-line note." : twoLines), SERIF, 20));
						}
						d.add(p);
					}
				}
			}
			d.finishFootnotes();
			return d.pkg();
		});
	}

	/**
	 * footnote-fit-inside-{br,wrap}-auto{480,360} and footnote-fit-inside-lines-auto360 (17.3.9; CR-001 §6.6 item 111,
	 * the fork's fop/CR-078 §5).  gold-f4 measured a page's last body line above a footnote area where each line was
	 * its own paragraph: double-spaced, Word counts the line's whole height.  On the corpus the fork's fix moved lines
	 * where the break falls inside a paragraph, and at 1.5 spacing.  The same 18 one-page cases as
	 * footnote-fit-line-extent (a spacer of 20pt plus k/8 of a pitch, k = 0 to 8; a 10pt footnote of one line or two,
	 * cited on the first body line), the body Liberation Serif 12 past the foot, widow control off: "br", one
	 * paragraph whose lines are labelled segments ended by w:br; "wrap", one paragraph of prose wrapping; "lines",
	 * each line its own paragraph (the control, gold-f4 having the double-spaced one).  Read per case the last body
	 * line on the page, its text bottom, and the first footnote line's top.
	 * @since 17.3.9
	 */
	private static Probe footnoteFitInsideParagraphProbe(String shape) {
		String kind = shape.substring(0, shape.indexOf('-'));
		int line = shape.endsWith("480") ? 480 : 360;
		int pitch = serifPitchTwips(line, false);
		int lines = 15840 / pitch + 2;
		return new Probe("footnote-fit-inside-" + shape,
				"cases of one page: a spacer stepped across a line pitch, then " + shape + " past the foot, a footnote of one "
				+ "or two lines cited on the first line, widow control off.  Read per case the last body line on the page, "
				+ "its text bottom, and the first footnote line's top", () -> {
			Doc d = Doc.create(15);
			String twoLines = "This note runs to a second line, so that the footnote area is a line taller: it says nothing but "
					+ "what it needs to fill the width of the column and wrap once onto a second line of its own.";
			String rPr = "<w:rPr><w:rFonts w:ascii=\"" + SERIF + "\" w:hAnsi=\"" + SERIF + "\"/><w:sz w:val=\"24\"/></w:rPr>";
			String pPr = "<w:pPr><w:widowControl w:val=\"0\"/><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + line
					+ "\" w:lineRule=\"auto\"/></w:pPr>";
			int c = 0;
			for (int noteLines = 1; noteLines <= 2; noteLines++) {
				for (int k = 0; k <= 8; k++, c++) {
					String id = String.format("C%02d", c + 1);
					d.add(rawP(spacerXml(400 + k * pitch / 8, c > 0, id + " " + shape + " note " + noteLines + " k " + k)));
					R note = d.footnoteRef("Note " + id + ". " + (noteLines == 1 ? "A one-line note." : twoLines), SERIF, 20);
					if ("lines".equals(kind)) {
						for (int i = 1; i <= lines; i++) {
							P p = rawP(pPr + "<w:r>" + rPr + "<w:t xml:space=\"preserve\">" + id + " line " + i + " of the body</w:t></w:r>");
							if (i == 1) p.getContent().add(note);
							d.add(p);
						}
					} else if ("br".equals(kind)) {
						StringBuilder x = new StringBuilder(pPr);
						for (int i = 1; i <= lines; i++) {
							x.append("<w:r>").append(rPr).append(i > 1 ? "<w:br/>" : "").append("<w:t xml:space=\"preserve\">")
									.append(id).append(" line ").append(i).append(" of the paragraph</w:t></w:r>");
						}
						P p = rawP(x.toString());
						p.getContent().add(1, note); // after the first line's run
						d.add(p);
					} else {
						// the note cited on the first line: its first words a run of their own, the note, then the rest
						P p = rawP(pPr + "<w:r>" + rPr + "<w:t xml:space=\"preserve\">" + id + " The first words</w:t></w:r>"
								+ "<w:r>" + rPr + "<w:t xml:space=\"preserve\"> " + esc(prose(lines * 2, c)) + "</w:t></w:r>");
						p.getContent().add(1, note);
						d.add(p);
					}
				}
			}
			d.finishFootnotes();
			return d.pkg();
		});
	}

	/**
	 * wrap-square-pair-empty-anchor (17.3.9; the fork's fop/CR-079 §7, ndb a4a4ad540d).  Two square-wrapped pictures
	 * anchored at the page's top leave a 133pt gap between their sides; Word sets a4a4ad540d's following text below
	 * both, where gold-w12's anchor paragraphs, which held text, had their lines in the gap.  Is the difference the
	 * empty anchor paragraph?  A4, mode 15; the right picture 150 x 74.6pt at column x 301.3, offset 0, the left 150 x
	 * 62.2pt at x 0, offset 12.4pt, so both end 74.6pt below the paragraph's top; wrapSquare bothSides, distances
	 * 0 0 9 9.  Cases, each opening a page: E1 an empty centred 10pt anchor paragraph; E2 the same holding one word;
	 * E3 E1 then a one-line centred paragraph.  Then "Call for Applications" (centred 14pt, 12pt after) and a
	 * paragraph of prose.  Read where each line falls: in the gap or below the band.
	 * @since 17.3.9
	 */
	private static Probe wrapSquarePairEmptyAnchorProbe() {
		return new Probe("wrap-square-pair-empty-anchor",
				"two square-wrapped pictures leaving a 133pt gap, anchored in an empty paragraph (E1), one holding a word (E2), "
				+ "an empty one then a line (E3).  Read where the following lines fall: in the gap or below the band", () -> {
			Doc d = Doc.create(15);
			final long PT = 12700, DIST = 9 * PT;
			String[] cases = { "E1", "E2", "E3" };
			for (int c = 0; c < cases.length; c++) {
				String id = cases[c];
				R right = d.positionedImage(300, 149, 150 * PT, Math.round(74.6 * PT), "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, Math.round(301.3 * PT), "paragraph", null, 0, 2);
				R left = d.positionedImage(300, 124, 150 * PT, Math.round(62.2 * PT), "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, 0, "paragraph", null, Math.round(12.4 * PT), 1);
				Doc.Para p = d.para().noLabel().font(SANS, 20).jc(JcEnumeration.CENTER);
				if (c > 0) p.pageBreakBefore();
				p.run(right).run(left);
				if ("E2".equals(id)) p.text("Word");
				p.add();
				if ("E3".equals(id)) d.para("A one-line paragraph").noLabel().font(SANS, 20).jc(JcEnumeration.CENTER).add();
				d.para("Call for Applications").noLabel().font(SANS, 28).jc(JcEnumeration.CENTER).after(240).add();
				d.para(prose(4, c)).noLabel().font(SERIF, 24).add();
				d.para("case " + id).noLabel().font(SANS, 16).add();
			}
			return d.pkg();
		});
	}

	/**
	 * br-clear (17.3.9; ndb a4a4ad540d, whose anchor paragraph ends in {@code <w:br w:type="textWrapping"
	 * w:clear="all"/>}, and af540c50e4).  Where does Word set what follows a break that clears floating objects?
	 * A4, mode 15; two square-wrapped pictures at the page's top, the right 150 x 74.6pt at column x 301.3 (offset 0,
	 * its foot 146.6pt below the paragraph's top), the left 150 x 47.6pt at x 0 (offset 12.4pt, foot 60pt sooner),
	 * distances 0 0 9 9.  Cases, each opening a page, then "Call for Applications" and prose: K1 the pictures in an
	 * empty centred anchor paragraph ending in a clear="all" break (a4a4ad540d); K2 the same, clear="left"; K3
	 * clear="right"; K4 an anchor paragraph "Before the break" + clear="all" + "after the break" (mid-paragraph); K5
	 * the pictures in an empty paragraph, then a paragraph holding only a clear="all" break (af540c50e4).  Read where
	 * each line falls: beside the pictures, below the left one, or below both.
	 * @since 17.3.9
	 */
	private static Probe breakClearProbe() {
		return new Probe("br-clear",
				"two square-wrapped pictures ending at different heights, then a clear break: all, left, right, mid-paragraph, "
				+ "in a paragraph of its own.  Read where the following lines fall", () -> {
			Doc d = Doc.create(15);
			final long PT = 12700, DIST = 9 * PT;
			String[][] cases = { { "K1", "all" }, { "K2", "left" }, { "K3", "right" }, { "K4", "all" }, { "K5", "all" } };
			String rPr = "<w:rPr><w:rFonts w:ascii=\"" + SANS + "\" w:hAnsi=\"" + SANS + "\"/><w:sz w:val=\"20\"/></w:rPr>";
			for (int c = 0; c < cases.length; c++) {
				String id = cases[c][0], clear = cases[c][1];
				R right = d.positionedImage(300, 149, 150 * PT, Math.round(74.6 * PT), "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, Math.round(301.3 * PT), "paragraph", null, 0, 2);
				R left = d.positionedImage(300, 95, 150 * PT, Math.round(47.6 * PT), "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, 0, "paragraph", null, Math.round(12.4 * PT), 1);
				String brXml = "<w:r>" + rPr + "<w:br w:type=\"textWrapping\" w:clear=\"" + clear + "\"/></w:r>";
				String pPr = "<w:pPr>" + (c > 0 ? "<w:pageBreakBefore/>" : "") + "<w:jc w:val=\"center\"/></w:pPr>";
				if ("K5".equals(id)) {
					P anchor = rawP(pPr);
					anchor.getContent().add(right); anchor.getContent().add(left);
					d.add(anchor);
					d.add(rawP("<w:pPr><w:jc w:val=\"center\"/></w:pPr>" + brXml));
				} else {
					String text = "K4".equals(id) ? "<w:r>" + rPr + "<w:t>Before the break</w:t></w:r>" + brXml
							+ "<w:r>" + rPr + "<w:t>after the break</w:t></w:r>" : brXml;
					P anchor = rawP(pPr + text);
					anchor.getContent().add(0, left); anchor.getContent().add(0, right);
					d.add(anchor);
				}
				d.para("Call for Applications").noLabel().font(SANS, 28).jc(JcEnumeration.CENTER).after(240).add();
				d.para(prose(4, c)).noLabel().font(SERIF, 24).add();
				d.para("case " + id + ", clear " + clear).noLabel().font(SANS, 16).add();
			}
			return d.pkg();
		});
	}

	/**
	 * table-header-row-at-foot[-compat14] (17.3.9; gold-w13: Word kept 5fbd8a7228's w:tblHeader row whole without
	 * w:cantSplit when it was taller than the page; does it split one that fits?).  A4, every line exact 14pt, so 49
	 * to a page with 11.9pt over.  Each case opens a page with filler lines leaving room for k lines (k = 1, 2), then a
	 * table, no borders, cell margins 0: a first row of three lines, then three one-line rows.  H1/H2 the first row
	 * w:tblHeader (no w:cantSplit); R1/R2 the same row plain (the control, which Word may split).  Read on which page
	 * each line of the first row falls, and whether a repeated header follows on the next.
	 * @since 17.3.9
	 */
	private static Probe headerRowAtFootProbe(int mode) {
		return new Probe("table-header-row-at-foot" + (mode == 15 ? "" : "-compat" + mode),
				"a three-line first row, w:tblHeader without w:cantSplit (H) or plain (R), starting where only 1 or 2 of its "
				+ "lines fit.  Read on which page each of its lines falls", () -> {
			Doc d = Doc.create(mode);
			String sp = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>";
			String[][] cases = { { "H1", "1", "h" }, { "H2", "2", "h" }, { "R1", "1", "r" }, { "R2", "2", "r" } };
			for (int c = 0; c < cases.length; c++) {
				String id = cases[c][0]; int k = Integer.parseInt(cases[c][1]); boolean header = "h".equals(cases[c][2]);
				for (int i = 1; i <= 49 - k; i++) {
					Doc.Para p = d.para(id + " filler " + i).noLabel().font(SERIF, 24).line(280, STLineSpacingRule.EXACT);
					if (i == 1 && c > 0) p.pageBreakBefore();
					p.add();
				}
				StringBuilder t = new StringBuilder("<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>"
						+ "<w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:left w:w=\"108\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar>"
						+ "</w:tblPr>" + grid(4513, 4513));
				t.append("<w:tr>").append(header ? "<w:trPr><w:tblHeader/></w:trPr>" : "")
						.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>");
				for (int i = 1; i <= 3; i++) t.append("<w:p>").append(sp).append(txt(id + " first row line " + i)).append("</w:p>");
				t.append("</w:tc>").append(tc(4513, null, sp.replace("<w:pPr>", "<w:pPr>") + txt(id + (header ? " header" : " row 1")))).append("</w:tr>");
				for (int r = 2; r <= 4; r++) {
					t.append("<w:tr>").append(tc(4513, null, sp + txt(id + " row " + r))).append(tc(4513, null, sp + txt(id + " r" + r))).append("</w:tr>");
				}
				d.add(rawTbl(t.toString()));
				d.para("case " + id + ", mode " + mode).noLabel().font(SANS, 16).add();
			}
			return d.pkg();
		});
	}

	/**
	 * footnote-fit-tall-notes-auto480 (17.3.9; CR-001 §6.6 item 111, the fork's fop/CR-078 §5: real 2451 p15, a
	 * paragraph's last double-spaced line above 41 lines of notes, which Word keeps and the fork's r124 moved).
	 * gold-f4's cases under a tall note area: a spacer of 20pt plus k/8 of a pitch (k = 0 to 8), then double-spaced
	 * one-line paragraphs of Liberation Serif 12 past the foot, widow control off; the first three lines cite a note
	 * each, every note four lines (12 lines of notes, cases C01-C09) or ten (30 lines, C10-C18), Liberation Serif 10
	 * single.  Read per case the last body line on the page, its text bottom, and the first footnote line's top.
	 * @since 17.3.9
	 */
	private static Probe footnoteFitTallNotesProbe() {
		int line = 480, pitch = serifPitchTwips(line, false), lines = 15840 / pitch + 2;
		return new Probe("footnote-fit-tall-notes-auto480",
				"cases of one page: a spacer stepped across a line pitch, then double-spaced lines past the foot, three notes "
				+ "of 4 or 10 lines cited on the first three.  Read per case the last body line on the page, its text bottom, "
				+ "and the first footnote line's top", () -> {
			Doc d = Doc.create(15);
			String sentence = "This note goes on for as many lines as the case needs, saying nothing but what fills the width. ";
			int c = 0;
			for (int noteLines : new int[] { 4, 10 }) {
				StringBuilder text = new StringBuilder();
				// about 95 characters a 10pt line in a 451pt measure: one sentence a line, near enough
				for (int i = 0; i < noteLines; i++) text.append(sentence);
				for (int k = 0; k <= 8; k++, c++) {
					String id = String.format("C%02d", c + 1);
					d.add(rawP(spacerXml(400 + k * pitch / 8, c > 0, id + " auto480 notes 3 x " + noteLines + " k " + k)));
					for (int i = 1; i <= lines; i++) {
						P p = rawP("<w:pPr><w:widowControl w:val=\"0\"/><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + line
								+ "\" w:lineRule=\"auto\"/></w:pPr>" + r("<w:rFonts w:ascii=\"" + SERIF + "\" w:hAnsi=\"" + SERIF
								+ "\"/><w:sz w:val=\"24\"/>", id + " line " + i + " of the body"));
						if (i <= 3) p.getContent().add(d.footnoteRef("Note " + id + "." + i + ". " + text.toString().trim(), SERIF, 20));
						d.add(p);
					}
				}
			}
			d.finishFootnotes();
			return d.pkg();
		});
	}

	/**
	 * footnote-cited-later (17.3.9; the fork's fop/CR-078 §5, real 4899 p2: a page with no footnote drawn, which the
	 * fork's breaker measured with 36.6pt of notes pending).  Two cases, each opening a page: one-line paragraphs of
	 * Liberation Serif 12, double-spaced (A, 75 of them) and single (B, 140), the only footnote cited on line 60 (A) and
	 * 120 (B), so on the third page.  Read per page the last body line and its text bottom: Word's pages before the
	 * citation carry no note.
	 * @since 17.3.9
	 */
	private static Probe footnoteCitedLaterProbe() {
		return new Probe("footnote-cited-later",
				"one-line paragraphs over three pages, double (A) and single (B), the one footnote cited on the third page.  "
				+ "Read per page the last body line and its bottom", () -> {
			Doc d = Doc.create(15);
			String[][] cs = { { "A", "480", "75", "60" }, { "B", "240", "140", "120" } };
			for (int c = 0; c < cs.length; c++) {
				int line = Integer.parseInt(cs[c][1]), n = Integer.parseInt(cs[c][2]), cite = Integer.parseInt(cs[c][3]);
				for (int i = 1; i <= n; i++) {
					String pPr = "<w:pPr>" + (i == 1 && c > 0 ? "<w:pageBreakBefore/>" : "") + "<w:widowControl w:val=\"0\"/>"
							+ "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + line + "\" w:lineRule=\"auto\"/></w:pPr>";
					P p = rawP(pPr + r("<w:rFonts w:ascii=\"" + SERIF + "\" w:hAnsi=\"" + SERIF + "\"/><w:sz w:val=\"24\"/>",
							cs[c][0] + " line " + i + " of the body"));
					if (i == cite) p.getContent().add(d.footnoteRef("Note " + cs[c][0] + ", cited on line " + cite + ".", SERIF, 20));
					d.add(p);
				}
			}
			d.finishFootnotes();
			return d.pkg();
		});
	}

	/**
	 * row-split-leading[-compat14] (17.3.9; ndb2 cause 24, register row-split-keeps-leading, aeb0ace263).  Inside a
	 * table cell, when a row splits at the page foot, does Word fit the last line by its text box, as it does in the
	 * body (the leading dropped at the bottom of a page), or with its leading?  aeb0ace263 says with the leading, from
	 * one row.  Each case is a page: a spacer of 20pt plus k/8 of a line pitch (k = 0 to 8), then one-line paragraphs
	 * of Liberation Serif 12pt, double or 1.5-spaced, running past the foot: in one cell of a one-row table that may
	 * split (no borders, no cell margins top or bottom), or in the body as the control.  Read, per case, the last line
	 * on the case's first page and the first line of the next.
	 * @since 17.3.9
	 */
	private static Probe rowSplitLeadingProbe(int mode) {
		return new Probe("row-split-leading" + (mode == 15 ? "" : "-compat" + mode),
				"cases of one page: a spacer stepped across a line pitch, then double or 1.5-spaced lines past the foot, in a "
				+ "table cell that splits or in the body.  Read per case the last line on the page and the first of the next", () -> {
			Doc d = Doc.create(mode);
			int c = 0;
			for (int line : new int[] { 480, 360 }) {
				int pitch = serifPitchTwips(line, false);
				int lines = 15840 / pitch + 2;
				for (boolean inTable : new boolean[] { true, false }) {
					for (int k = 0; k <= 8; k++, c++) {
						String id = String.format("C%02d", c + 1);
						d.add(rawP(spacerXml(400 + k * pitch / 8, c > 0, id + " line " + line + (inTable ? " cell" : " body") + " k " + k + ", mode " + mode)));
						StringBuilder ps = new StringBuilder();
						for (int i = 1; i <= lines; i++) {
							ps.append("<w:p>").append(serifLineXml(id + " line " + i + (inTable ? " in the cell" : " in the body"), line, false)).append("</w:p>");
						}
						if (inTable) {
							d.add(rawTbl("<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>"
									+ "<w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:left w:w=\"0\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar>"
									+ "</w:tblPr>" + grid(9026) + "<w:tr><w:tc><w:tcPr><w:tcW w:w=\"9026\" w:type=\"dxa\"/></w:tcPr>" + ps + "</w:tc></w:tr>"));
						} else {
							for (int i = 1; i <= lines; i++) {
								d.add(rawP(serifLineXml(id + " line " + i + " in the body", line, false)));
							}
						}
					}
				}
			}
			d.para("end").noLabel().add();
			return d.pkg();
		});
	}

	/**
	 * linebreak-quote-bracket (17.3.9; ndb2 cause 17, the fork's item 109 and fop/CR-076).  UAX #14 before 15.1 held a
	 * quote, spaces and an opening bracket together (LB15, QU SP* x OP); 15.1 replaced that with LB15a/b, so a final
	 * quote (Pf) or a straight one breaks at the space and an initial quote (Pi) preceded by a space, bracket, quote or
	 * the start does not.  547e741fe3 shows Word breaking at `family” (p.`; the initial quote is unmeasured.  Each
	 * paragraph's first line ends at its right indent d points after the quote (d = 1 to 15, and 30 where all fits):
	 * the quote fits, the bracket does not.  Eight shapes: `family” (p.`, `family" (p.`, `family“ (p.`, `family “ (p.`,
	 * `family « (p.`, `family» (p.`, `family”(p.`, `family “(p.`.  Read per paragraph where the first line ends.
	 * @since 17.3.9
	 */
	private static Probe quoteBracketBreakProbe() {
		return new Probe("linebreak-quote-bracket",
				"paragraphs whose first line ends d points after a quote before an opening bracket, for final, straight and "
				+ "initial quotes, with and without the space.  Read per paragraph where the first line ends", () -> {
			Doc d = Doc.create(15);
			String[][] shapes = { { "Pf", "family”", " (p. 133)" }, { "straight", "family\"", " (p. 133)" },
					{ "Pi", "family“", " (p. 133)" }, { "Pi after space", "family “", " (p. 133)" },
					{ "Pi guillemet after space", "family «", " (p. 133)" }, { "Pf guillemet", "family»", " (p. 133)" },
					{ "Pf no space", "family”", "(p. 133)" }, { "Pi after space, no space", "family “", "(p. 133)" } };
			int[] ds = { 1, 3, 5, 7, 9, 11, 13, 15, 30 };
			for (int s = 0; s < shapes.length; s++) {
				d.para("Shape Q" + (s + 1) + ": " + shapes[s][0]).noLabel().font(SANS, 18).before(240).add();
				for (int dp : ds) {
					String head = String.format("Q%d-%02d Then he said this to the whole ", s + 1, dp) + shapes[s][1];
					double w = Doc.advancePoints(head, SERIF, 24);
					int right = 9026 - (int) Math.round((w + dp) * 20);
					d.para(head + shapes[s][2] + ". The moral model continues on the next line of the paragraph.").noLabel()
							.ind(0, right, null, null).add();
				}
			}
			return d.pkg();
		});
	}

	/**
	 * wrap-square-pair-paragraph (17.3.9; the fork's CR-001 §6.6 item 110, fault 1, and fop/CR-077 §3, §6; real2
	 * 5604's first paragraph).  Two square-wrapped pictures anchored in one paragraph: does Word wrap that
	 * paragraph's own lines around both, and how are two pictures leaving a segment between them laid on a page after
	 * the flow's first?  Letter, 1in margins, mode 15; every picture wrapSquare bothSides, distances 0 0 9 9, its
	 * horizontal position from the column and its vertical from the paragraph.
	 * A cases, each opening a page: a centred 18pt paragraph "Universidad Nacional Autónoma de México" holding two
	 * 100 x 120pt pictures, the right at x 386.4 anchored first, the left at x -19.6, both at -25pt (clamped to the
	 * page's body, as 5604's are); then three centred one-line paragraphs and a left-aligned one of prose.  A1 that;
	 * A2 the left anchored first; A3 at 0pt; A4 the right only; A5 the left only; A6 as A1 with the text left-aligned.
	 * B cases: the anchor paragraph, holding a 100 x 40pt picture at x 0 and a 222 x 40pt one at x 232.8, both at
	 * 13.25pt (a 114.8pt segment between their sides), then a long paragraph; B1 on page 2's 13th line after 58 exact
	 * 14pt lines that flow on from page 1, B2 on page 1's 13th line.  Each case ends with its label.  Read the
	 * pictures' rectangles, each line's x extent and y for the anchor paragraph and the next three, and for B how the
	 * band's lines lie between the pictures, word by word.
	 * @since 17.3.9
	 */
	private static Probe wrapSquarePairParagraphProbe() {
		return new Probe("wrap-square-pair-paragraph",
				"two square-wrapped pictures anchored in one paragraph: A1-A6 a centred heading between two logos at the page's "
				+ "top (real2 5604), B1/B2 a pair leaving a segment, on a later page and on the first.  Read the pictures, the "
				+ "lines' x and y, and the band's lines", () -> {
			Doc d = Doc.create(15);
			d.pageGeometry(12240, 15840, false, 1440, 1440, 1440, 1440);
			final long PT = 12700, DIST = 9 * PT;
			String heading = "Universidad Nacional Autónoma de México";
			String[] after = { "Facultad de Ingeniería", "Laboratorio de Principios de Mecatrónica", "Reporte de prácticas" };
			String[] cases = { "A1", "A2", "A3", "A4", "A5", "A6" };
			for (int c = 0; c < cases.length; c++) {
				String id = cases[c];
				long v = "A3".equals(id) ? 0 : -25 * PT;
				R right = "A5".equals(id) ? null : d.positionedImage(200, 240, 100 * PT, 120 * PT, "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, Math.round(386.4 * PT), "paragraph", null, v, 2);
				R left = "A4".equals(id) ? null : d.positionedImage(200, 240, 100 * PT, 120 * PT, "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, Math.round(-19.6 * PT), "paragraph", null, v, 1);
				Doc.Para p = d.para().noLabel().font(SANS, 36).jc("A6".equals(id) ? JcEnumeration.LEFT : JcEnumeration.CENTER);
				if (c > 0) p.pageBreakBefore();
				if ("A2".equals(id)) { p.run(left); p.run(right); }
				else { if (right != null) p.run(right); if (left != null) p.run(left); }
				p.text(heading).add();
				for (String a : after) d.para(a).noLabel().font(SANS, 28).jc("A6".equals(id) ? JcEnumeration.LEFT : JcEnumeration.CENTER).add();
				d.para(prose(3, c)).noLabel().font(SERIF, 24).after(120).add();
				d.para("case " + id).noLabel().font(SANS, 16).add();
			}
			for (String id : new String[] { "B1", "B2" }) {
				int before = "B1".equals(id) ? 58 : 12;
				for (int i = 1; i <= before; i++) {
					Doc.Para p = d.para(id + " line " + i).noLabel().font(SERIF, 24).line(280, STLineSpacingRule.EXACT);
					if (i == 1) p.pageBreakBefore();
					p.add();
				}
				R l = d.positionedImage(200, 80, 100 * PT, 40 * PT, "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, 0, "paragraph", null, Math.round(13.25 * PT), 1);
				R r = d.positionedImage(444, 80, 222 * PT, 40 * PT, "square", "bothSides", 0, 0, DIST, DIST,
						"column", null, Math.round(232.8 * PT), "paragraph", null, Math.round(13.25 * PT), 2);
				d.para().noLabel().font(SERIF, 24).run(l).run(r).text(id + " anchor paragraph").add();
				d.para(id + " follows: " + prose(8, before)).noLabel().font(SERIF, 24).add();
				d.para("case " + id).noLabel().font(SANS, 16).add();
			}
			return d.pkg();
		});
	}

	/**
	 * table-cantsplit-taller-than-page[-compat14] (17.3.9, after gold-w6; the fork's item 108 fix (a)).  Word sets a
	 * w:cantSplit row whole under a repeated header, past the foot where it must; but a kept row taller than the whole
	 * page body, with no header, cannot be set whole without running off the paper.  Does Word divide it, and where
	 * does it start: in the room left on the page, or at the top of the next?  Two tables, no w:tblHeader, every row
	 * w:cantSplit, 12pt on exact 14pt lines (about 49 a page): (A) rows of 10, 60 and 10 lines; after a page break, (B)
	 * rows of 60 and 10 lines, the tall row opening the table.  Read where each row starts and ends, on which pages,
	 * and whether any line runs past the foot.
	 * @since 17.3.9
	 */
	private static Probe cantSplitTallerThanPageProbe(int mode) {
		return new Probe("table-cantsplit-taller-than-page" + (mode == 15 ? "" : "-compat" + mode),
				"w:cantSplit rows, no header: a 60-line row (taller than the page) after a 10-line row, then opening a "
				+ "table.  Read where each row starts and ends and whether any line runs past the foot", () -> {
			Doc d = Doc.create(mode);
			String sp = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>";
			String[] names = { "A", "B" };
			int[][] tables = { { 10, 60, 10 }, { 60, 10 } };
			for (int t = 0; t < tables.length; t++) {
				d.para("table " + names[t] + ", mode " + mode).noLabel().font(SANS, 16).add();
				StringBuilder x = new StringBuilder("<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>"
						+ BORDERS + "</w:tblPr>" + grid(4513, 4513));
				for (int r = 1; r <= tables[t].length; r++) {
					int n = tables[t][r - 1];
					x.append("<w:tr><w:trPr><w:cantSplit/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>");
					for (int i = 1; i <= n; i++) {
						x.append("<w:p>").append(sp).append(txt(names[t] + " row " + r + " (" + n + ") line " + i)).append("</w:p>");
					}
					x.append("</w:tc>").append(tc(4513, null, txt(names[t] + "r" + r))).append("</w:tr>");
				}
				d.add(rawTbl(x.toString()));
				if (t == 0) d.pageBreak();
			}
			d.para("after").add();
			return d.pkg();
		});
	}

	/**
	 * table-cantsplit-header-mixed[-compat14] (17.3.9, after table-cantsplit-auto-header).  Is a repeated header
	 * dropped page by page, where it does not fit with the next row, or for the whole table once any row does not?
	 * One table: a header (w:tblHeader) of 28 lines and six w:cantSplit rows of 10, 24, 10, 10, 24 and 10 lines (12pt
	 * on exact 14pt lines, about 49 a page): the header fits with a 10-line row, not with a 24-line one.  Read on each
	 * page whether the header repeats, which rows it holds, and whether any is divided.
	 * @since 17.3.9
	 */
	private static Probe cantSplitMixedHeaderProbe(int mode) {
		return new Probe("table-cantsplit-header-mixed" + (mode == 15 ? "" : "-compat" + mode),
				"a repeated header of 28 lines over w:cantSplit rows of 10, 24, 10, 10, 24 and 10 lines.  Read on each page "
				+ "whether the header repeats, which rows it holds, and whether any is divided", () -> {
			Doc d = Doc.create(mode);
			d.para("mixed rows, mode " + mode).noLabel().font(SANS, 16).add();
			String sp = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"280\" w:lineRule=\"exact\"/></w:pPr>";
			StringBuilder t = new StringBuilder("<w:tblPr><w:tblW w:w=\"9026\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>"
					+ BORDERS + "</w:tblPr>" + grid(4513, 4513));
			t.append("<w:tr><w:trPr><w:tblHeader/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>");
			for (int i = 1; i <= 28; i++) t.append("<w:p>").append(sp).append(txt("header line " + i)).append("</w:p>");
			t.append("</w:tc>").append(tc(4513, null, txt("header B"))).append("</w:tr>");
			int[] lines = { 10, 24, 10, 10, 24, 10 };
			for (int r = 1; r <= lines.length; r++) {
				t.append("<w:tr><w:trPr><w:cantSplit/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr>");
				for (int i = 1; i <= lines[r - 1]; i++) {
					t.append("<w:p>").append(sp).append(txt("row " + r + " (" + lines[r - 1] + ") line " + i)).append("</w:p>");
				}
				t.append("</w:tc>").append(tc(4513, null, txt("r" + r))).append("</w:tr>");
			}
			d.add(rawTbl(t.toString()));
			d.para("after").add();
			return d.pkg();
		});
	}

	/** One wp-justification-capacity case: a marker, then a justified paragraph whose first line - spaces + 1 words,
	 *  the last of them the next word - is overflow points wider than the 468pt measure, and 6pt short of it without
	 *  the next word.  @since 17.3.9 */
	private static void capacityCase(Doc d, String docxFont, String font, int halfPts, int spaces, double overflow)
			throws Exception {
		capacityCase(d, docxFont, font, halfPts, spaces, overflow, 0);
	}

	/** As above on a measure narrowed by rightTwips of w:ind right.  @since 17.3.9 */
	private static void capacityCase(Doc d, String docxFont, String font, int halfPts, int spaces, double overflow,
			int rightTwips) throws Exception {
		capacityCase(d, docxFont, font, halfPts, spaces, overflow, rightTwips, true);
	}

	/** As above; without the tail, the next word is the paragraph's last, so the line in question is its last line.
	 *  @since 17.3.9 */
	private static void capacityCase(Doc d, String docxFont, String font, int halfPts, int spaces, double overflow,
			int rightTwips, boolean tail) throws Exception {
		final double measure = 468.0 - rightTwips / 20.0;
		double space = advance(" ", font, halfPts);
		String next = builtWord(overflow + 6.0 - space, font, halfPts);
		double nextW = advance(next, font, halfPts);
		double rest = measure + overflow - spaces * space - nextW; // the other words' glyphs
		java.util.Map<String, Integer> uses = new java.util.HashMap<>();
		StringBuilder sb = new StringBuilder();
		double sum = 0;
		int words = spaces; // the words before the next one
		for (int i = 0; i < words - 1; i++) {
			double ideal = (rest - sum) / (words - i);
			String best = null;
			double bestScore = Double.MAX_VALUE;
			for (String w : PLAIN_WORDS) {
				if (w.indexOf('f') >= 0) continue;
				double score = Math.abs(advance(w, font, halfPts) - ideal) + 0.05 * ideal * uses.getOrDefault(w, 0);
				if (score < bestScore) {
					bestScore = score;
					best = w;
				}
			}
			uses.merge(best, 1, Integer::sum);
			sum += advance(best, font, halfPts);
			sb.append(i == 0 ? "" : " ").append(best);
		}
		sb.append(' ').append(builtWord(rest - sum, font, halfPts));
		String line = sb.toString() + " " + next;
		double natural = Doc.advancePoints(line, font, halfPts);
		int letters = line.replace(" ", "").length();
		String size = halfPts % 2 == 0 ? String.valueOf(halfPts / 2) : String.valueOf(halfPts / 2.0);
		d.add(d.para(String.format(java.util.Locale.ROOT, "case W %s %spt sp %d ov %d%s%s: letters %d, spaces %d, next \"%s\", "
				+ "overflow %.2fpt, short without next %.2fpt", docxFont, size, spaces, (int) overflow,
				rightTwips == 0 ? "" : String.format(java.util.Locale.ROOT, " measure %.0f", measure),
				tail ? "" : " last", letters,
				spaces, next, natural - measure, measure - (natural - nextW - space)))
				.noLabel().font(SANS, 16).before(120).build());
		P p = d.para(tail ? line + " " + JUST_TAIL : line).noLabel().font(docxFont, halfPts).jc(JcEnumeration.BOTH)
				.suppressAutoHyphens().build();
		if (rightTwips != 0) {
			if (p.getPPr().getInd() == null) p.getPPr().setInd(F.createPPrBaseInd());
			p.getPPr().getInd().setRight(BigInteger.valueOf(rightTwips));
		}
		d.add(p);
	}

	/**
	 * keep-chain-room-compat&lt;mode&gt; (ledger8 item 9; 2514).  A keepNext chain a little taller than the room left
	 * (but shorter than a page): on 2514 (mode 14, two columns) Word moves the whole 587pt chain to the next
	 * column with 582pt free, because the chain's last paragraph would split 1+1, widow control forbids it, and
	 * keepNext cascades back; docx4j breaks it in place.  keep-chain-overlong's chains, longer than a page,
	 * break inside a paragraph instead.  Exact 24pt lines; each case opens a page with 10 filler lines,
	 * leaving 457.9pt: K1 18 one-line keepNext paragraphs then a two-line paragraph (the break would split it
	 * 1+1); K2 17 then a five-line paragraph (2+3, which widow control allows); K3 19 one-line keepNext
	 * paragraphs then a one-line paragraph (the break falls between two chain paragraphs); K4 K1 in the second
	 * section's two columns.  Read: where each chain starts, and where it breaks.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe keepChainRoomProbe(int mode) {
		return new Probe("keep-chain-room-compat" + mode,
				"keepNext chains of exact 24pt lines a little taller than the 457.9pt left after 10 filler lines, "
				+ "shorter than a page: ending in a two-line paragraph that would split 1+1 (K1), a five-line one "
				+ "(K2), a one-line one with the break between chain paragraphs (K3), and K1 in two columns (K4); "
				+ "mode " + mode + ".  Read where each chain starts and breaks", () -> {
			Doc d = Doc.create(mode);
			Object[][] cases = { { "K1", 18, 2 }, { "K2", 17, 5 }, { "K3", 19, 1 }, { "K4", 18, 2 } };
			for (int i = 0; i < cases.length; i++) {
				String tag = (String) cases[i][0];
				int chain = (Integer) cases[i][1], lastLines = (Integer) cases[i][2];
				if ("K4".equals(tag)) {
					d.endSection("nextPage");
					d.equalColumns(2, 708);
				}
				for (int k = 1; k <= 10; k++) {
					Doc.Para f = d.para(tag + " filler " + k).noLabel().before(0).after(0)
							.line(480, STLineSpacingRule.EXACT);
					if (k == 1 && i > 0 && !"K4".equals(tag)) f.pageBreakBefore();
					f.add();
				}
				for (int k = 1; k <= chain; k++) {
					d.para(tag + " chain " + String.format("%02d", k) + " (keepNext)").noLabel().before(0).after(0)
							.line(480, STLineSpacingRule.EXACT).keepNext().add();
				}
				Doc.Para last = d.para(tag + " last paragraph, " + lastLines + " line" + (lastLines > 1 ? "s" : "")
						+ ", line 1").noLabel().before(0).after(0).line(480, STLineSpacingRule.EXACT);
				for (int l = 2; l <= lastLines; l++) {
					last.softReturn();
					last.text(tag + " last paragraph, line " + l);
				}
				last.add();
				d.para(tag + " after the chain.").noLabel().before(0).after(0).line(480, STLineSpacingRule.EXACT).add();
			}
			return d.pkg();
		});
	}

	/**
	 * ccmp-text-layer (§6.6 item 42; fop/CR-016).  The text Word's PDF and docx4j's give for Cambria Regular
	 * letters that its GSUB ccmp decomposes (accented Latin and Greek), beside their plain forms; Cambria Bold,
	 * which has no such decompositions, as the control.  Read: the extracted text, against the source.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe ccmpTextLayerProbe() {
		return new Probe("ccmp-text-layer",
				"Cambria Regular and Bold lines mixing letters its ccmp decomposes with their plain forms "
				+ "(à a é e ü u ć c ά α ό ο Å A) and two sentences of Greek and of accented French; mode 15.  "
				+ "Read the extracted text against the source", () -> {
			Doc d = Doc.create(15);
			String[] lines = {
				"à a é e ü u ć c ά α ό ο έ ε ή η ί ι ύ υ ώ ω Å A",
				"Η παρούσα μεταπτυχιακή διατριβή υποβλήθηκε, ο κανόνας και η ομάδα, α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω.",
				"Le café et la naïveté, à côté de l'été : une forêt, un château et Ålesund, Øre, Ação." };
			for (boolean bold : new boolean[] { false, true }) {
				for (int i = 0; i < lines.length; i++) {
					d.para().noLabel().run((bold ? "B" : "R") + (i + 1) + " " + lines[i], "Cambria", 24,
							bold ? Doc::bold : null).add();
				}
			}
			return d.pkg();
		});
	}

	/**
	 * break-after-space-uax14 (ledger8 item 15).  Word breaks at a space before ',' '.' '?' and after a closing
	 * quote before '(' or '[' (69 lines over the 80 near misses), where FOP's UAX #14 pair table refuses (LB13:
	 * no break before IS/CL/EX even after spaces).  Each case is a ragged paragraph whose first line's measure,
	 * set by a right indent, holds "... WORD" with 1pt to spare but not "... WORD ," : if Word may break at the
	 * space the line ends with WORD; if not, WORD goes down with its punctuation.  Cases: ' ,' ' .' ' ?' ' :'
	 * ' ;' ' !' ' …', and '” (' and '» ['.  Read: the last word of each first line.
	 * @since 17.3.1 (CR-001 batch 52)
	 */
	private static Probe breakAtSpaceProbe() {
		return new Probe("break-after-space-uax14",
				"ragged paragraphs whose first line holds \"... WORD\" with 1pt to spare but not what follows: "
				+ "a space then , . ? : ; ! or an ellipsis, or a closing quote, a space and ( or [; mode 15.  Read "
				+ "whether Word breaks at the space", () -> {
			Doc d = Doc.create(15);
			final String font = SERIF;
			final int halfPts = 24;
			final double measure = 9026 / 20.0;
			String[][] cases = { { "S1", " ,", "comma" }, { "S2", " .", "period" }, { "S3", " ?", "question" },
					{ "S4", " :", "colon" }, { "S5", " ;", "semicolon" }, { "S6", " !", "exclamation" },
					{ "S7", " …", "ellipsis" }, { "S8", "” (", "quote then paren" },
					{ "S9", "» [", "guillemet then bracket" } };
			String[] words = longProse(8, 5).split(" ");
			int w = 0;
			for (String[] c : cases) {
				StringBuilder line = new StringBuilder(c[0]);
				while (Doc.advancePoints(line + " " + words[w % words.length], font, halfPts) < measure - 40) {
					line.append(' ').append(words[w++ % words.length]);
				}
				line.append(" WORD");
				double holds = Doc.advancePoints(line.toString(), font, halfPts);
				int rightTw = (int) Math.round((measure - holds - 1.0) * 20);
				d.para(String.format(java.util.Locale.ROOT, "%s (%s): the first line holds %.2fpt; ind right %d",
						c[0], c[2], holds, rightTw)).noLabel().font(SANS, 14).before(120).add();
				P p = Doc.plainParagraph(line + c[1] + " tail " + prose(1, w), font, halfPts);
				if (p.getPPr().getInd() == null) p.getPPr().setInd(F.createPPrBaseInd());
				p.getPPr().getInd().setRight(BigInteger.valueOf(rightTw));
				d.add(p);
			}
			return d.pkg();
		});
	}

	// ------------------------------------------------------------------ CR-035 phase 0

	/** Word's Insert Chart default, 6 x 3.5in, in EMU */
	private static final long CHART_CX = 5486400L, CHART_CY = 3200400L;

	/**
	 * chart-box-inline (CR-035 phase 0).  Inline charts (Word's default chart with its text
	 * deleted, see Doc.inlineChart) where docx4j until 17.3.3 wrote nothing: page 1, a 6 x 3.5in
	 * chart alone in its paragraph between two, then a 3 x 1.5in chart mid-line with text either
	 * side; page 2, two 6 x 2.5in charts with a paragraph between; page 3, 20 exact 24pt lines
	 * and then a 6 x 3.5in chart, which does not fit below them.  Read: the y of each paragraph
	 * after a chart, and the page the last chart and the text after it are on.
	 * @since 17.3.3 (CR-035 phase 0)
	 */
	private static Probe chartBoxInlineProbe() {
		return new Probe("chart-box-inline",
				"inline charts: a 6 x 3.5in chart alone in a paragraph, a 3 x 1.5in chart mid-line, two 6 x 2.5in "
				+ "charts with a paragraph between, and a 6 x 3.5in chart after 20 exact 24pt lines (it does not fit "
				+ "on the page); each chart Word's default with its title, axes and legend deleted; mode 15.  Read "
				+ "where the text after each chart is, and the page the last chart goes to", () -> {
			Doc d = Doc.create(15);
			d.para("before the chart. " + prose(2)).after(160).add();
			d.para().noLabel().run(d.inlineChart(CHART_CX, CHART_CY)).after(160).add();
			d.para("after the chart. " + prose(3, 1)).after(160).add();
			d.para("a chart mid-line: ").run(d.inlineChart(2743200L, 1371600L))
					.text(" and the text after it, on the same line and the next. " + prose(2, 2)).after(160).add();
			d.para(prose(3, 3)).after(160).add();
			d.pageBreak();
			d.para("two charts follow. " + prose(1, 4)).after(160).add();
			d.para().noLabel().run(d.inlineChart(CHART_CX, 2286000L)).add();
			d.para("between the two charts. " + prose(1, 5)).after(160).add();
			d.para().noLabel().run(d.inlineChart(CHART_CX, 2286000L)).add();
			d.para("after both charts. " + prose(2, 6)).after(160).add();
			d.pageBreak();
			for (int k = 1; k <= 20; k++) {
				d.para("exact line " + k + " of 20").noLabel().font(SERIF, 24).line(480, STLineSpacingRule.EXACT).add();
			}
			d.para().noLabel().run(d.inlineChart(CHART_CX, CHART_CY)).add();
			d.para("after the chart that did not fit. " + prose(2, 7)).after(160).add();
			return d.pkg();
		});
	}

	/**
	 * chart-box-floating (CR-035 phase 0).  Anchored charts, one a page: square wrap at the right
	 * margin (3 x 2in), top-and-bottom wrap centred (6 x 2.5in), behind text at a 1in offset
	 * (3 x 1.5in), and square wrap at a 1in offset half an inch below its paragraph (2.5 x 2in),
	 * each followed by paragraphs, as image-anchored places pictures.  Read: the lines beside and
	 * below each chart.  @since 17.3.3 (CR-035 phase 0)
	 */
	private static Probe chartBoxFloatingProbe() {
		return new Probe("chart-box-floating",
				"anchored charts, one a page: square wrap at the right margin (3 x 2in), top-and-bottom centred "
				+ "(6 x 2.5in), behind text at a 1in offset (3 x 1.5in), square wrap at a 1in offset 0.5in below its "
				+ "paragraph (2.5 x 2in); paragraphs after each; mode 15.  Read the lines beside and below each chart",
				() -> {
			Doc d = Doc.create(15);
			d.para("square wrap, right of the margin. " + prose(1)).after(160)
					.run(d.anchoredChart(2743200L, 1828800L, "square", "right", 0, 0)).add();
			for (int i = 0; i < 4; i++) d.para(prose(3, i + 1)).after(160).add();
			d.pageBreak();
			d.para("top and bottom wrap, centred. " + prose(1, 2)).after(160)
					.run(d.anchoredChart(CHART_CX, 2286000L, "topAndBottom", "center", 0, 0)).add();
			for (int i = 0; i < 3; i++) d.para(prose(3, i + 3)).after(160).add();
			d.pageBreak();
			d.para("behind text at a left offset. " + prose(1, 4)).after(160)
					.run(d.anchoredChart(2743200L, 1371600L, "none", null, 914400L, 0)).add();
			for (int i = 0; i < 3; i++) d.para(prose(3, i + 5)).after(160).add();
			d.pageBreak();
			d.para("square wrap at a left offset of 1in, 0.5in below the paragraph. " + prose(1, 6)).after(160)
					.run(d.anchoredChart(2286000L, 1828800L, "square", null, 914400L, 457200L)).add();
			for (int i = 0; i < 4; i++) d.para(prose(3, i + 6)).after(160).add();
			return d.pkg();
		});
	}

	/**
	 * chart-box-places (CR-035 phase 0).  A 2 x 0.75in chart in the default header (taller than
	 * the room above the top margin, so it pushes the body down), and a 2.5 x 1.5in chart in the
	 * first cell of a two-column table with text in the second; two pages of text.  Read: where
	 * the body starts on each page, and the table row's height.  @since 17.3.3 (CR-035 phase 0)
	 */
	private static Probe chartBoxPlacesProbe() {
		return new Probe("chart-box-places",
				"a 2 x 0.75in chart in the default header after a line of text, and a 2.5 x 1.5in chart in the "
				+ "first cell of a two-column table; two pages of text; mode 15.  Read where the body starts on each "
				+ "page and the height of the table's row", () -> {
			Doc d = Doc.create(15);
			P header = Doc.plainParagraph("header with a chart: ", SERIF, 20);
			header.getContent().add(d.inlineChart(1828800L, 685800L));
			d.addHeaderContent(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.<Object>of(header));
			d.para("before the table. " + prose(2)).after(160).add();
			Doc.Table t = new Doc.Table(4513, 4513).fixedLayout();
			Tc chartCell = t.cell("a chart in a cell: ", SERIF, 24, 1, 4513);
			((P) chartCell.getContent().get(0)).getContent().add(d.inlineChart(2286000L, 1371600L));
			t.rowOf(null, null, chartCell, t.cell(prose(2, 1), SERIF, 24, 1, 4513));
			t.row(SERIF, 24, false, "second row", prose(1, 2));
			d.add(t.build());
			d.para("after the table. " + prose(3, 3)).after(160).add();
			for (int i = 0; i < 12; i++) d.para(prose(3, i + 4)).after(160).add();
			return d.pkg();
		});
	}

	/** Writes every probe as {@code <id>.docx} into dir, plus corpus.txt and corpus-manifest.properties. */
	public static void generate(File dir) throws Exception {
		dir.mkdirs();
		try (PrintWriter idx = new PrintWriter(new FileWriter(new File(dir, "corpus.txt")))) {
			String only = System.getProperty("fidelity.generate.only"); // a prefix of the probes' ids, else every probe
			for (Probe p : PROBES) {
				if (only != null && !p.id.startsWith(only)) continue;
				WordprocessingMLPackage pkg = p.build();
				File out = new File(dir, p.id + ".docx");
				Docx4J.save(pkg, out);
				idx.println(p.id + "\t" + p.description);
				System.out.println("wrote " + out);
			}
		}
		try (PrintWriter m = new PrintWriter(new FileWriter(new File(dir, "corpus-manifest.properties")))) {
			m.println("generated=" + ZonedDateTime.now());
			m.println("docx4j.version=" + Docx4J.class.getPackage().getImplementationVersion());
			m.println("probes=" + PROBES.size());
			m.println("fonts=" + SERIF + ", " + SANS + ", " + CARLITO + ", " + DEJAVU);
		}
	}

	// ------------------------------------------------------------------ CR-031 phase 0

	/** The current section's vertical w:pgMar, in twips. */
	private static void verticalMargins(Doc d, int top, int bottom, int header, int footer) {
		org.docx4j.wml.SectPr.PgMar m = d.sectPr().getPgMar();
		m.setTop(BigInteger.valueOf(top));
		m.setBottom(BigInteger.valueOf(bottom));
		m.setHeader(BigInteger.valueOf(header));
		m.setFooter(BigInteger.valueOf(footer));
	}

	/** A header and a footer naming the section and printing the folio. */
	private static void sectionHeaderFooter(Doc d, String section) throws Exception {
		d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph(section + " header, folio")));
		d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph(section + " footer, folio")));
	}

	/** n exact 24pt lines labelled with the section; returns the last paragraph. */
	private static P exactLines(Doc d, String section, int n) {
		P last = null;
		for (int k = 1; k <= n; k++) {
			last = d.para(section + " line " + k + " of " + n).noLabel().font(SERIF, 24).before(0).after(0)
					.line(480, STLineSpacingRule.EXACT).add();
		}
		return last;
	}

	/**
	 * continuous-margins-vertical-compat&lt;mode&gt; (CR-031 D1).  Which top and bottom margins, and which header and
	 * footer distances, does a page take where continuous sections with different vertical margins share a run?
	 * S1: top/bottom 72/72pt, header/footer 36/36, 45 lines (a page and a half); S2 continuous: 144/36, distances
	 * 18/18, 70 lines (about three pages); S3 continuous: back to 72/72 and 36/36, 20 lines.  Exact 24pt lines;
	 * each section's own header and footer name it and print the folio.  The breaks sit on each section's last
	 * line, so no empty break paragraph is in the way.  Read: each page's first and last baselines, and its header
	 * and footer text and y.  @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe continuousMarginsProbe(int mode) {
		return new Probe("continuous-margins-vertical-compat" + mode,
				"three continuous sections in one run: S1 72/72pt margins and 36/36pt header/footer distances, "
				+ "S2 144/36 and 18/18, S3 72/72 and 36/36; exact 24pt lines; each section's header and footer "
				+ "name it; mode " + mode + ".  Read each page's first and last baselines and its header and footer",
				() -> {
			Doc d = Doc.create(mode);
			verticalMargins(d, 1440, 1440, 720, 720);
			sectionHeaderFooter(d, "S1");
			d.endSectionOn(exactLines(d, "S1", 45), "continuous");
			verticalMargins(d, 2880, 720, 360, 360);
			sectionHeaderFooter(d, "S2");
			d.endSectionOn(exactLines(d, "S2", 70), "continuous");
			verticalMargins(d, 1440, 1440, 720, 720);
			sectionHeaderFooter(d, "S3");
			exactLines(d, "S3", 20);
			return d.pkg();
		});
	}

	/**
	 * continuous-margins-at-top (CR-031 D1).  S1 (72/72pt) fills its page exactly with 29 exact 24pt lines, so the
	 * continuous S2 (144/36pt, distances 18/18) starts at the top of page 2.  Read: page 2's first baseline and
	 * header, and page 3's.  @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe continuousMarginsAtTopProbe() {
		return new Probe("continuous-margins-at-top",
				"S1 (72/72pt margins) fills page 1 with 29 exact 24pt lines; the continuous S2 (144/36, header and "
				+ "footer 18/18) begins at the top of page 2 and runs 40 lines; mode 15.  Read page 2's and page 3's "
				+ "first baselines and headers", () -> {
			Doc d = Doc.create(15);
			verticalMargins(d, 1440, 1440, 720, 720);
			sectionHeaderFooter(d, "S1");
			d.endSectionOn(exactLines(d, "S1", 29), "continuous");
			verticalMargins(d, 2880, 720, 360, 360);
			sectionHeaderFooter(d, "S2");
			exactLines(d, "S2", 40);
			return d.pkg();
		});
	}

	/**
	 * continuous-restart (CR-031 D3).  Where does a continuous section's w:pgNumType w:start take effect?  S1, 40
	 * exact 24pt lines (to mid page 2); S2 continuous, restarting at 1, 60 lines.  Each footer names its section
	 * and prints the folio.  Read: each page's folio and footer.  @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe continuousRestartProbe() {
		return new Probe("continuous-restart",
				"S1 runs 40 exact 24pt lines, to mid page 2; S2, continuous, w:pgNumType w:start=\"1\", 60 lines; "
				+ "each footer names its section and prints the folio; mode 15.  Read each page's folio and footer",
				() -> {
			Doc d = Doc.create(15);
			sectionHeaderFooter(d, "S1");
			d.endSectionOn(exactLines(d, "S1", 40), "continuous");
			sectionHeaderFooter(d, "S2");
			d.pageNumberStart(1);
			exactLines(d, "S2", 60);
			return d.pkg();
		});
	}

	/**
	 * continuous-titlepg (CR-031 D3).  S1, 40 exact 24pt lines with a default header; S2 continuous, w:titlePg, a
	 * first-page header and a default one, 70 lines.  Read: which header each page carries.
	 * @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe continuousTitlePgProbe() {
		return new Probe("continuous-titlepg",
				"S1 runs 40 exact 24pt lines under a default header; S2, continuous, has w:titlePg with a first-page "
				+ "header and a default header, 70 lines; mode 15.  Read which header each page carries", () -> {
			Doc d = Doc.create(15);
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph("S1 default header, folio")));
			d.endSectionOn(exactLines(d, "S1", 40), "continuous");
			d.addHeader(org.docx4j.wml.HdrFtrRef.FIRST, java.util.List.of(folioParagraph("S2 FIRST-page header, folio")));
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph("S2 default header, folio")));
			exactLines(d, "S2", 70);
			return d.pkg();
		});
	}

	/**
	 * section-break-paragraph-foot (CR-031 D2; 9539).  Does an empty paragraph carrying a section break, at the foot
	 * of a page with no room for its line, start a page of its own?  Three cases, each a page of 29 exact 24pt
	 * lines (1.95pt left at 72/72pt margins) and then an empty section-break paragraph (no spacing) whose next
	 * section is: A continuous, the same page size; B continuous, A4 landscape (a page size change, which starts a
	 * page: 9539's shape); C nextPage.  Each next section holds one line, "X after".  Headers name the case.  Read:
	 * the page count, and any page holding only a header.  @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe sectionBreakParagraphFootProbe() {
		return new Probe("section-break-paragraph-foot",
				"pages filled to 1.95pt above the foot, then an empty paragraph carrying a section break whose next "
				+ "section is continuous (A), continuous with a page size change (B) and nextPage (C); mode 15.  "
				+ "Read the page count and any page holding only a header", () -> {
			Doc d = Doc.create(15);
			String[][] cases = { { "A", "continuous" }, { "B", "continuous" }, { "C", "nextPage" } };
			for (int i = 0; i < cases.length; i++) {
				String c = cases[i][0];
				d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph("case " + c + " header, folio")));
				exactLines(d, c, 29);
				d.endSection(cases[i][1], 0);
				if ("B".equals(c)) d.pageGeometry(16839, 11907, true, 1440, 1440, 1440, 1440);
				d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph("case " + c + " after header, folio")));
				P after = d.para(c + " after the section break").noLabel().font(SERIF, 24).before(0).after(0)
						.line(480, STLineSpacingRule.EXACT).add();
				if (i + 1 < cases.length) {
					d.endSectionOn(after, "nextPage");
					if ("B".equals(c)) {
						d.pageGeometry(11907, 16839, false, 1440, 1440, 1440, 1440);
						d.sectPr().getPgSz().setOrient(null);   // pageGeometry leaves a landscape orientation set
					}
				}
			}
			return d.pkg();
		});
	}

	/**
	 * continuous-restart-evenodd / -mirror (CR-031 D3, probe P6; the review's finding 4).  P3's shape with
	 * w:evenAndOddHeaders: S1 runs 40 exact 24pt lines, to mid page 2; S2, continuous, w:pgNumType w:start="1",
	 * runs 80 lines, to page 5, so the folios Word prints are 1, 2, 2, 3, 4 (P3's rule) and two even folios meet
	 * at pages 2 and 3.  Each section has odd (default) and even headers and footers naming themselves and
	 * printing the folio.  The -mirror twin adds w:mirrorMargins, inside (w:left) 108pt and outside (w:right)
	 * 36pt.  Read: which header and footer, odd or even, each page carries, and on the twin the x of its lines -
	 * whether they follow the printed folio or the physical page.  @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe continuousRestartEvenOddProbe(boolean mirror) {
		return continuousRestartEvenOddProbe("continuous-restart-evenodd" + (mirror ? "-mirror" : ""), 40, 1, mirror);
	}

	/**
	 * P6's shape with S1's length and S2's restart number as given (CR-031 probe P7, after P6 showed that with
	 * w:evenAndOddHeaders the restart counts from the first page S2 owns - folios 1, 2, 1, 2, 3 - where P3, without
	 * them, counted from the page S2 starts on).  Two readings fit P6: (H1) with odd and even headers the count
	 * starts at the first page the section owns; (H2) Word puts the origin where the folio's parity matches the
	 * physical page's.  {@code -start2}: S2 restarts at 2 - H1 puts folio 2 (even) on physical page 3 (odd), H2
	 * counts from page 2 so page 3 prints 3; under H1 page 3's header says whether odd/even follows the folio or the
	 * page, and the {@code -mirror} twin's x says the same for the margins.  {@code -oddstart}: S1 runs 15 lines,
	 * so S2 (start 1) begins mid-page 1, a physical odd page - H1: page 2, the first S2 owns, prints 1 (odd folio,
	 * even page); H2: counting from page 1, page 2 prints 2.  @since 17.3.1 (CR-031 phase 0)
	 */
	private static Probe continuousRestartEvenOddProbe(String id, int s1Lines, int start, boolean mirror) {
		return new Probe(id,
				"S1 runs " + s1Lines + " exact 24pt lines; S2, continuous, w:pgNumType w:start=\"" + start + "\", 80 lines; "
				+ "w:evenAndOddHeaders, each section's odd and even headers and footers naming themselves and "
				+ "printing the folio" + (mirror ? "; w:mirrorMargins, inside 108pt, outside 36pt" : "")
				+ "; mode 15.  Read each page's folio and which header and footer, odd or even, it carries"
				+ (mirror ? ", and the x of its lines" : ""), () -> {
			Doc d = Doc.create(15);
			if (mirror) {
				d.pkg().getMainDocumentPart().getDocumentSettingsPart().getContents()
						.setMirrorMargins(new org.docx4j.wml.BooleanDefaultTrue());
				org.docx4j.wml.SectPr.PgMar m = d.sectPr().getPgMar();
				m.setLeft(BigInteger.valueOf(2160));   // inside
				m.setRight(BigInteger.valueOf(720));   // outside
			}
			evenOddHeaderFooter(d, "S1");
			d.endSectionOn(exactLines(d, "S1", s1Lines), "continuous");
			evenOddHeaderFooter(d, "S2");
			d.pageNumberStart(start);
			exactLines(d, "S2", 80);
			return d.pkg();
		});
	}

	/** Odd (default) and even headers and footers naming the section and printing the folio. */
	private static void evenOddHeaderFooter(Doc d, String section) throws Exception {
		d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph(section + " ODD header, folio")));
		d.addHeader(org.docx4j.wml.HdrFtrRef.EVEN, java.util.List.of(folioParagraph(section + " EVEN header, folio")));
		d.addFooter(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(folioParagraph(section + " ODD footer, folio")));
		d.addFooter(org.docx4j.wml.HdrFtrRef.EVEN, java.util.List.of(folioParagraph(section + " EVEN footer, folio")));
	}

	/**
	 * document-end-break-&lt;a..e&gt; (pagebreak-paragraph-compat's open case F, rules §3.3).  Does a break-only
	 * paragraph ending the document give Word a further page?  page-blank's does (its ninth page), the
	 * pagebreak-paragraph probes' F does not, and they differed in nothing measured.  Each document is one page of
	 * text and then a break-only paragraph as its last paragraph, varying what page-blank has and F has not:
	 * a: one paragraph, no space after; b: the same with 12pt after (page-blank's last paragraph); c: a's paragraph
	 * in a second, nextPage section (page-blank's last section is one); d: c with 12pt after; e: a single section
	 * with a break-only paragraph earlier in it and text after (page-blank's last section has one).  Read: the page
	 * count, and whether the last page holds anything.  @since 17.3.1
	 */
	private static Probe documentEndBreakProbe(char variant) {
		return new Probe("document-end-break-" + variant,
				"a document whose last paragraph holds nothing but a page break, variant " + variant
				+ "; mode 15.  Read the page count and whether its last page is empty", () -> {
			Doc d = Doc.create(15);
			boolean twelveAfter = variant == 'b' || variant == 'd';
			if (variant == 'c' || variant == 'd') {
				d.para("Section one, a paragraph of its own. " + prose(1, 1)).noLabel().after(0).add();
				d.endSection("nextPage", 0);
			}
			if (variant == 'e') {
				d.para("Before the earlier break-only paragraph. " + prose(1, 2)).noLabel().after(240).add();
				d.add(breakOnlyParagraph());
				d.para("After the earlier break-only paragraph. " + prose(1, 3)).noLabel().after(240).add();
			}
			d.para("The last paragraph with text on it, variant " + variant + ". " + prose(2, 4)).noLabel()
					.after(twelveAfter ? 240 : 0).add();
			d.add(breakOnlyParagraph());
			return d.pkg();
		});
	}

	// ---------------------------------------------------------------- CR-001 batch 53 probes (ledger9 §5)
	//
	// One Word run.  A4, 1 inch margins: the column is 9026 twips (451.3pt) wide and the body 13958
	// twips (697.9pt) tall.  Filler lines are exact 14pt (280 twips), so the room a probe leaves at a
	// page foot is known to the point.

	private static final String W_NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
	private static final String M_NS = "xmlns:m=\"http://schemas.openxmlformats.org/officeDocument/2006/math\"";
	private static final int COLUMN_TWIPS = 11906 - 2 * 1440;
	private static final int BODY_TWIPS = 16838 - 2 * 1440;

	/** A paragraph (or table) from its WordprocessingML; the namespace declarations are added. */
	private static P xmlP(String xml) throws Exception {
		String ns = W_NS + (xml.contains("<m:") ? " " + M_NS : "");
		xml = xml.replaceFirst("<w:p(?=[ >/])", "<w:p " + ns);
		Object o = org.docx4j.XmlUtils.unmarshalString(xml, org.docx4j.jaxb.Context.jc, P.class);
		if (o instanceof jakarta.xml.bind.JAXBElement) o = ((jakarta.xml.bind.JAXBElement<?>) o).getValue();
		return (P) o;
	}

	private static Tbl xmlTbl(String xml) throws Exception {
		xml = xml.replaceFirst("<w:tbl(?=[ >])", "<w:tbl " + W_NS);
		return (Tbl) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(xml));
	}

	private static String xmlEscape(String s) {
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static String rpr(String font, int halfPts, boolean bold) {
		return "<w:rPr><w:rFonts w:ascii=\"" + font + "\" w:hAnsi=\"" + font + "\" w:eastAsia=\"" + font
				+ "\" w:cs=\"" + font + "\"/>" + (bold ? "<w:b/><w:bCs/>" : "")
				+ "<w:sz w:val=\"" + halfPts + "\"/><w:szCs w:val=\"" + halfPts + "\"/></w:rPr>";
	}

	private static String xrun(String text, String font, int halfPts, boolean bold) {
		return "<w:r>" + rpr(font, halfPts, bold) + "<w:t xml:space=\"preserve\">" + xmlEscape(text) + "</w:t></w:r>";
	}

	/** A paragraph of one exact-height line (14pt unless given), the mark in Liberation Serif 12. */
	private static String exactP(String text, int lineTwips, String extraPPr) {
		return "<w:p><w:pPr>" + extraPPr + "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + lineTwips
				+ "\" w:lineRule=\"exact\"/>" + rpr(SERIF, 24, false) + "</w:pPr>"
				+ (text.isEmpty() ? "" : xrun(text, SERIF, 24, false)) + "</w:p>";
	}

	/** {@code n} exact 14pt filler lines, numbered so the reader can find a page's last one. */
	private static void fillerLines(Doc d, String tag, int n) throws Exception {
		for (int i = 1; i <= n; i++) d.add(xmlP(exactP(tag + " filler line " + i + " of " + n, 280, "")));
	}

	/** Words with no break opportunity but the spaces between them. */
	private static final String[] GRID_WORDS = ("Typesetting engines decide where each line ends and where each page ends "
			+ "while small differences in measurement accumulate quietly across every paragraph of a long document "
			+ "until whole pages move").split(" ");

	/** Whole plain words up to (not over) {@code targetPt} at this font and size. */
	private static String plainWordsUpTo(String font, int halfPts, double targetPt) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; ; i++) {
			String next = (sb.length() == 0 ? "" : sb + " ") + GRID_WORDS[i % GRID_WORDS.length];
			if (Doc.advancePoints(next, font, halfPts) > targetPt) return sb.toString();
			sb.setLength(0);
			sb.append(next);
		}
	}

	private static final int[] GRID_HALF_POINTS = { 14, 15, 16, 17, 18, 20, 21, 22, 23, 24, 26, 28, 30, 32 };
	private static final double[] GRID_LADDER = { -1.2, -0.9, -0.6, -0.4, -0.2, 0.0, 0.2, 0.4, 0.6, 0.9, 1.2 };

	/**
	 * font-size-grid-&lt;serif|sans|carlito&gt; (ledger9 §2, F1).  Does Word lay text out at the font size
	 * rounded to 1/300 inch (7.92, 9.12, 10.08, 11.04, 12, 12.96, 13.92...), and by how much does it scale the
	 * advances?  For each size a heading, then a ladder of left-aligned one-line paragraphs of the same text,
	 * each with a right indent making the measure the text's advance at the nominal size (the font's own
	 * metrics) times 1+k, k = -1.2% ... +1.2%.  The last word wraps where Word's width exceeds the measure,
	 * so the first rung that holds on one line is Word's width ratio at that size.  @since 17.3.1
	 */
	private static Probe fontSizeGridProbe(String tag, String font) {
		return new Probe("font-size-grid-" + tag,
				"F1: for sizes 7-16pt in " + font + ", a heading then 11 one-line left-aligned"
				+ " paragraphs of the same text with measures of its nominal advance x (1+k), k = -1.2, -0.9, -0.6,"
				+ " -0.4, -0.2, 0, +0.2, +0.4, +0.6, +0.9, +1.2%; mode 15.  Read per size: Word's font size in the PDF,"
				+ " and which rungs wrap their last word (the first that holds is Word's width ratio)", () -> {
			Doc d = Doc.create(15);
			for (int hp : GRID_HALF_POINTS) {
				String text = plainWordsUpTo(font, hp, COLUMN_TWIPS / 20.0 * 0.66);
				double w = Doc.advancePoints(text, font, hp);
				d.add(xmlP("<w:p><w:pPr><w:keepNext/><w:spacing w:before=\"160\" w:after=\"40\"/></w:pPr>"
						+ xrun("Size " + (hp / 2.0) + "pt: the text is " + String.format(java.util.Locale.ROOT, "%.3f", w)
								+ "pt at the nominal size", SANS, 16, true) + "</w:p>"));
				for (double k : GRID_LADDER) {
					int rightTwips = (int) Math.round(COLUMN_TWIPS - w * (1 + k / 100.0) * 20.0);
					d.add(xmlP("<w:p><w:pPr><w:keepLines/><w:spacing w:before=\"0\" w:after=\"0\"/><w:ind w:left=\"0\" w:right=\""
							+ rightTwips + "\"/><w:jc w:val=\"left\"/></w:pPr>" + xrun(text, font, hp, false) + "</w:p>"));
				}
			}
			return d.pkg();
		});
	}

	/**
	 * header-empty-paragraph-compat&lt;12|14|15&gt; (ledger9; 6131, 7061).  Does a header part holding one empty
	 * paragraph reserve its line?  Rules §7 measured "no" (mode unrecorded); 6131 and 7061 (mode 12) say yes.
	 * Top margin 45pt, header distance 36pt: reserving the 13.8pt line puts the body at 49.8.  @since 17.3.1
	 */
	private static Probe headerEmptyParagraphCompatProbe(int mode) {
		return new Probe("header-empty-paragraph-compat" + mode,
				"one empty header paragraph (Liberation Serif 12), w:top 45pt, w:header 36pt; mode " + mode
				+ ".  Read the first body baseline: about 45 + ascent if the header reserves nothing, 49.8 + ascent if"
				+ " its line counts", () -> {
			Doc d = Doc.create(mode);
			d.sectPr().getPgMar().setTop(BigInteger.valueOf(900));
			d.sectPr().getPgMar().setHeader(BigInteger.valueOf(720));
			d.addHeader(org.docx4j.wml.HdrFtrRef.DEFAULT, java.util.List.of(xmlP(
					"<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>" + rpr(SERIF, 24, false) + "</w:pPr></w:p>")));
			for (int i = 1; i <= 3; i++) d.para("Body paragraph " + i + ". " + prose(3, i)).noLabel().after(120).add();
			return d.pkg();
		});
	}

	/** A one-column table: a first row of {@code firstRowLines} exact 14pt lines (as header, can't-split or
	 *  plain), then {@code bodyRows} rows of one line; cell margins top and bottom 0. */
	private static String linesTable(String tag, int firstRowLines, String firstRowTrPr, int bodyRows, String styleId) {
		StringBuilder x = new StringBuilder("<w:tbl><w:tblPr>");
		if (styleId != null) x.append("<w:tblStyle w:val=\"").append(styleId).append("\"/>");
		x.append("<w:tblW w:w=\"").append(COLUMN_TWIPS).append("\" w:type=\"dxa\"/><w:tblBorders>");
		for (String side : new String[] { "top", "left", "bottom", "right", "insideH", "insideV" }) {
			x.append("<w:").append(side).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>");
		}
		x.append("</w:tblBorders><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/>"
				+ "<w:left w:w=\"108\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/>"
				+ "</w:tblCellMar><w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\""
				+ " w:noHBand=\"1\" w:noVBand=\"1\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"").append(COLUMN_TWIPS).append("\"/></w:tblGrid>");
		x.append("<w:tr>").append(firstRowTrPr == null ? "" : "<w:trPr>" + firstRowTrPr + "</w:trPr>")
				.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(COLUMN_TWIPS).append("\" w:type=\"dxa\"/></w:tcPr>");
		for (int i = 1; i <= firstRowLines; i++) x.append(exactP(tag + " first row line " + i + " of " + firstRowLines, 280, ""));
		x.append("</w:tc></w:tr>");
		for (int r = 1; r <= bodyRows; r++) {
			x.append("<w:tr><w:tc><w:tcPr><w:tcW w:w=\"").append(COLUMN_TWIPS).append("\" w:type=\"dxa\"/></w:tcPr>")
					.append(exactP(tag + " body row " + r, 280, "")).append("</w:tc></w:tr>");
		}
		return x.append("</w:tbl>").toString();
	}

	/** Adds (or replaces) a style given as XML. */
	private static void styleXml(Doc d, String xml) throws Exception {
		xml = xml.replaceFirst("<w:style(?=[ >])", "<w:style " + W_NS);
		org.docx4j.wml.Style style = (org.docx4j.wml.Style) org.docx4j.XmlUtils.unwrap(org.docx4j.XmlUtils.unmarshalString(xml));
		java.util.List<org.docx4j.wml.Style> styles = d.mdp().getStyleDefinitionsPart().getJaxbElement().getStyle();
		styles.removeIf(s -> style.getStyleId().equals(s.getStyleId()));
		styles.add(style);
	}

	/**
	 * table-header-overflow-&lt;tblheader|style&gt; (ledger9; 12301).  A keepNext heading, then a table whose
	 * repeating first row (by w:tblHeader, or by the table style's firstRow) is 168pt tall where 95.9pt are left
	 * on the page.  12301: Word takes the table to the next page and leaves the heading at the foot; FOP runs the
	 * header row off the page.  @since 17.3.1
	 */
	private static Probe tableHeaderOverflowProbe(boolean byStyle) {
		String id = "table-header-overflow-" + (byStyle ? "style" : "tblheader");
		return new Probe(id, "43 exact 14pt lines (95.9pt left), a keepNext heading, then a table whose repeating"
				+ " first row is 12 lines (168pt), by " + (byStyle ? "the table style's firstRow w:tblHeader" : "w:tblHeader")
				+ ", and 8 body rows; mode 15.  Read the page the heading and the table start on, and whether the header"
				+ " row repeats on the next page", () -> {
			Doc d = Doc.create(15);
			if (byStyle) {
				styleXml(d, "<w:style w:type=\"table\" w:styleId=\"ProbeHeaderTable\"><w:name w:val=\"Probe Header Table\"/>"
						+ "<w:tblPr><w:tblCellMar><w:left w:w=\"108\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>"
						+ "<w:tblStylePr w:type=\"firstRow\"><w:rPr><w:b/></w:rPr><w:trPr><w:tblHeader/></w:trPr></w:tblStylePr></w:style>");
			}
			fillerLines(d, "THO", 43);
			d.add(xmlP(exactP("THO heading kept with the table", 280, "<w:keepNext/>")));
			d.add(xmlTbl(linesTable("THO", 12, byStyle ? null : "<w:tblHeader/>", 8, byStyle ? "ProbeHeaderTable" : null)));
			d.add(xmlP(exactP("THO after the table", 280, "")));
			return d.pkg();
		});
	}

	/**
	 * table-nested-rowsplit-&lt;a|b|c|d&gt; (ledger9; 12301).  An outer row holding a nested table taller than the
	 * room left (151.9pt): (a) the nested table 280pt, shorter than a page; (b) 840pt, longer; (c) a with the
	 * outer row w:cantSplit; (d) a with keepNext on the row's first paragraph.  12301: Word moves such a row
	 * whole.  @since 17.3.1
	 */
	private static Probe tableNestedRowsplitProbe(char variant) {
		return new Probe("table-nested-rowsplit-" + variant, "39 exact 14pt lines (151.9pt left), then a one-column"
				+ " table: a one-line row, then a row holding a paragraph and a nested table of "
				+ (variant == 'b' ? 60 : 20) + " exact 14pt rows" + (variant == 'c' ? ", the row w:cantSplit" : "")
				+ (variant == 'd' ? ", the row's first paragraph keepNext" : "") + "; mode 15.  Read whether the row"
				+ " starts on page 1 (split) or page 2 (moved whole), and where it breaks", () -> {
			Doc d = Doc.create(15);
			fillerLines(d, "NRS", 39);
			int inner = COLUMN_TWIPS - 400;
			StringBuilder nested = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"").append(inner).append("\" w:type=\"dxa\"/>"
					+ "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/><w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/></w:tblBorders><w:tblLayout w:type=\"fixed\"/>"
					+ "<w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>"
					+ "<w:tblGrid><w:gridCol w:w=\"").append(inner).append("\"/></w:tblGrid>");
			int rows = variant == 'b' ? 60 : 20;
			for (int r = 1; r <= rows; r++) {
				nested.append("<w:tr><w:tc><w:tcPr><w:tcW w:w=\"").append(inner).append("\" w:type=\"dxa\"/></w:tcPr>")
						.append(exactP("NRS nested row " + r + " of " + rows, 280, "")).append("</w:tc></w:tr>");
			}
			nested.append("</w:tbl>");
			String cell = "<w:tc><w:tcPr><w:tcW w:w=\"" + COLUMN_TWIPS + "\" w:type=\"dxa\"/></w:tcPr>";
			String tbl = "<w:tbl><w:tblPr><w:tblW w:w=\"" + COLUMN_TWIPS + "\" w:type=\"dxa\"/><w:tblBorders>"
					+ "<w:top w:val=\"single\" w:sz=\"8\" w:space=\"0\" w:color=\"auto\"/><w:left w:val=\"single\" w:sz=\"8\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:bottom w:val=\"single\" w:sz=\"8\" w:space=\"0\" w:color=\"auto\"/><w:right w:val=\"single\" w:sz=\"8\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:insideH w:val=\"single\" w:sz=\"8\" w:space=\"0\" w:color=\"auto\"/></w:tblBorders><w:tblLayout w:type=\"fixed\"/>"
					+ "<w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr>"
					+ "<w:tblGrid><w:gridCol w:w=\"" + COLUMN_TWIPS + "\"/></w:tblGrid>"
					+ "<w:tr>" + cell + exactP("NRS outer row 1", 280, "") + "</w:tc></w:tr>"
					+ "<w:tr>" + (variant == 'c' ? "<w:trPr><w:cantSplit/></w:trPr>" : "") + cell
					+ exactP("NRS outer row 2, before its nested table", 280, variant == 'd' ? "<w:keepNext/>" : "")
					+ nested + exactP("", 280, "") + "</w:tc></w:tr></w:tbl>";
			d.add(xmlTbl(tbl));
			d.add(xmlP(exactP("NRS after the table", 280, "")));
			return d.pkg();
		});
	}

	/**
	 * omml-inline-line-box (ledger9; 7320).  docx4j's inline math (JEuclid) makes a 1.5-spaced 14pt line about
	 * 5pt taller than Word's.  Paragraphs at 14pt, line 360 auto: plain, then each with an inline n-ary with
	 * limits, a subscript, a fraction, wrapping to several lines.  @since 17.3.1
	 */
	private static Probe ommlInlineLineBoxProbe() {
		return new Probe("omml-inline-line-box", "14pt Liberation Serif, line 360 auto: a plain paragraph, then"
				+ " paragraphs holding an inline n-ary sum with limits, an msub, a fraction, each wrapping; mode 15."
				+ "  Read every line's baseline (the pitch where math sits against plain lines)", () -> {
			Doc d = Doc.create(15);
			String pPr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"240\" w:line=\"360\" w:lineRule=\"auto\"/></w:pPr>";
			String text = xrun("Plain text around the formula, set at fourteen points on one and a half lines, " + prose(2, 3) + " ", SERIF, 28, false);
			String tail = xrun(" and the paragraph goes on after it. " + prose(2, 5), SERIF, 28, false);
			String mr = "<m:r><w:rPr><w:rFonts w:ascii=\"Cambria Math\" w:hAnsi=\"Cambria Math\"/><w:sz w:val=\"28\"/></w:rPr><m:t>%s</m:t></m:r>";
			String nary = "<m:oMath><m:nary><m:naryPr><m:chr m:val=\"∑\"/><m:limLoc m:val=\"undOvr\"/></m:naryPr><m:sub>"
					+ String.format(mr, "i=1") + "</m:sub><m:sup>" + String.format(mr, "n") + "</m:sup><m:e><m:sSub><m:e>"
					+ String.format(mr, "x") + "</m:e><m:sub>" + String.format(mr, "i") + "</m:sub></m:sSub></m:e></m:nary></m:oMath>";
			String msub = "<m:oMath><m:sSub><m:e>" + String.format(mr, "x") + "</m:e><m:sub>" + String.format(mr, "i")
					+ "</m:sub></m:sSub></m:oMath>";
			String frac = "<m:oMath><m:f><m:num>" + String.format(mr, "a+b") + "</m:num><m:den>" + String.format(mr, "c")
					+ "</m:den></m:f></m:oMath>";
			d.add(xmlP("<w:p>" + pPr + text + tail + "</w:p>"));
			for (String math : new String[] { nary, msub, frac }) d.add(xmlP("<w:p>" + pPr + text + math + tail + "</w:p>"));
			return d.pkg();
		});
	}

	/**
	 * trailing-empties-overflow-&lt;2|6|20|heading|break&gt; (ledger9; 719).  Does a document's run of trailing
	 * empty paragraphs that overflows the last page give Word a further page?  719 (Word 29 pages, ours 28) says
	 * yes.  Five text lines and 44 empty paragraphs, all exact 14pt (686pt of the 697.9pt body), then a last
	 * empty paragraph sized to overflow by 2, 6 or 20pt; or an empty Heading1-like paragraph (keepNext, 12pt
	 * before, 3pt after); or a break-only paragraph.  @since 17.3.1
	 */
	private static Probe trailingEmptiesOverflowProbe(String variant) {
		return new Probe("trailing-empties-overflow-" + variant, "5 text lines and 44 empty paragraphs, exact 14pt"
				+ " (686pt of 697.9), then " + ("heading".equals(variant) ? "an empty keepNext paragraph with 12pt before"
				: "break".equals(variant) ? "a break-only paragraph" : "an empty paragraph overflowing the body by " + variant
				+ "pt") + "; mode 15.  Read the page count, and what the last page holds", () -> {
			Doc d = Doc.create(15);
			for (int i = 1; i <= 5; i++) d.add(xmlP(exactP("TEO text line " + i, 280, "")));
			for (int i = 1; i <= 44; i++) d.add(xmlP(exactP("", 280, "")));
			if ("heading".equals(variant)) {
				d.add(xmlP("<w:p><w:pPr><w:keepNext/><w:spacing w:before=\"240\" w:after=\"60\" w:line=\"280\" w:lineRule=\"exact\"/>"
						+ rpr(SERIF, 32, true) + "</w:pPr></w:p>"));
			} else if ("break".equals(variant)) {
				d.add(breakOnlyParagraph());
			} else {
				int over = Integer.parseInt(variant);
				int last = BODY_TWIPS - 49 * 280 + over * 20;
				d.add(xmlP(exactP("", last, "")));
			}
			return d.pkg();
		});
	}

	/**
	 * keep-next-table-first-row-&lt;2|4|6|4-cantsplit|4-header&gt; (ledger9; 2451).  A keepNext caption before a
	 * table whose first row is 2, 4 or 6 exact 14pt lines, with room for the caption and about half the row.
	 * 2451: Word moves caption and row to the next page; FOP splits the row.  @since 17.3.1
	 */
	private static Probe keepNextTableFirstRowProbe(String variant) {
		int lines = Integer.parseInt(variant.substring(0, 1));
		int fillers = (BODY_TWIPS - 280 - lines * 140) / 280;
		return new Probe("keep-next-table-first-row-" + variant, fillers + " exact 14pt lines (room for the caption"
				+ " and about half the row), a keepNext caption, then a table whose first row is " + lines + " lines"
				+ (variant.endsWith("cantsplit") ? ", w:cantSplit" : "") + (variant.endsWith("header") ? ", w:tblHeader" : "")
				+ ", and 3 one-line rows; mode 15.  Read the page the caption and the first row start on, and whether the"
				+ " row splits", () -> {
			Doc d = Doc.create(15);
			fillerLines(d, "KNT", fillers);
			d.add(xmlP(exactP("KNT caption kept with the table", 280, "<w:keepNext/>")));
			String trPr = variant.endsWith("cantsplit") ? "<w:cantSplit/>" : variant.endsWith("header") ? "<w:tblHeader/>" : null;
			d.add(xmlTbl(linesTable("KNT", lines, trPr, 3, null)));
			d.add(xmlP(exactP("KNT after the table", 280, "")));
			return d.pkg();
		});
	}

	/**
	 * table-normal-style-rpr&lt;12|15&gt; (ledger9; 1912).  docDefaults 11pt, Normal 12pt: a table's paragraphs
	 * with no pStyle are set at 11pt by Word in 1912 (mode 12), at Normal's 12pt by docx4j.  A TableGrid table and
	 * a table in a custom style without run properties, in modes 12 and 15.  @since 17.3.1
	 */
	private static Probe tableNormalStyleRprProbe(int mode) {
		return new Probe("table-normal-style-rpr" + mode, "docDefaults Liberation Serif 11pt, Normal 12pt; a body"
				+ " paragraph, a TableGrid table and a table in a custom style (no rPr), their paragraphs without pStyle;"
				+ " mode " + mode + ".  Read the size of each table's text in Word's PDF", () -> {
			Doc d = Doc.create(mode);
			d.documentDefaultRun(SERIF, 22);
			for (org.docx4j.wml.Style st : d.mdp().getStyleDefinitionsPart().getJaxbElement().getStyle()) {
				if ("Normal".equals(st.getStyleId())) {
					if (st.getRPr() == null) st.setRPr(new org.docx4j.wml.RPr());
					org.docx4j.wml.HpsMeasure sz = new org.docx4j.wml.HpsMeasure();
					sz.setVal(BigInteger.valueOf(24));
					st.getRPr().setSz(sz);
				}
			}
			styleXml(d, "<w:style w:type=\"table\" w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/><w:basedOn w:val=\"TableNormal\"/>"
					+ "<w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr><w:tblPr><w:tblBorders>"
					+ "<w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/><w:left w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/><w:right w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/><w:insideV w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "</w:tblBorders></w:tblPr></w:style>");
			styleXml(d, "<w:style w:type=\"table\" w:customStyle=\"1\" w:styleId=\"ProbePlainTable\"><w:name w:val=\"Probe Plain Table\"/>"
					+ "<w:basedOn w:val=\"TableNormal\"/><w:tblPr><w:tblBorders><w:top w:val=\"single\" w:sz=\"12\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:bottom w:val=\"single\" w:sz=\"12\" w:space=\"0\" w:color=\"auto\"/></w:tblBorders></w:tblPr></w:style>");
			d.add(xmlP("<w:p><w:r><w:t>Body text in Normal, which says 12pt over docDefaults' 11pt.</w:t></w:r></w:p>"));
			for (String style : new String[] { "TableGrid", "ProbePlainTable" }) {
				StringBuilder x = new StringBuilder("<w:tbl><w:tblPr><w:tblStyle w:val=\"" + style + "\"/><w:tblW w:w=\"0\" w:type=\"auto\"/>"
						+ "<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"1\" w:lastColumn=\"0\" w:noHBand=\"0\" w:noVBand=\"1\"/>"
						+ "</w:tblPr><w:tblGrid><w:gridCol w:w=\"4513\"/><w:gridCol w:w=\"4513\"/></w:tblGrid>");
				for (int r = 1; r <= 3; r++) {
					x.append("<w:tr>");
					for (int c = 1; c <= 2; c++) {
						x.append("<w:tc><w:tcPr><w:tcW w:w=\"4513\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>" + style + " row " + r
								+ " cell " + c + ": the quick brown fox jumps over the lazy dog</w:t></w:r></w:p></w:tc>");
					}
					x.append("</w:tr>");
				}
				d.add(xmlTbl(x.append("</w:tbl>").toString()));
				d.add(xmlP("<w:p/>"));
			}
			return d.pkg();
		});
	}

	/**
	 * table-style-size-trigger-&lt;a|b&gt; (ledger9 §9; 1912).  table-normal-style-rpr12 found, in mode 12, a
	 * TableGrid table's paragraphs set at docDefaults' 11pt and a custom style's (no pPr, no rPr) at Normal's 12pt.
	 * TableGrid differs from that custom style twice: it is built in, and it has a w:pPr.  These separate the two,
	 * and ask whether a w:rPr without a size, or a conditional format alone, does the same.  docDefaults Liberation
	 * Serif 11pt, Normal 12pt, mode 12, paragraphs without pStyle.  a: TableGrid with its usual w:pPr; b: TableGrid
	 * with none.  Both: a custom style with only a w:pPr (spacing); one with only a w:rPr stating a colour; one with
	 * only a firstRow conditional format (bold); one stating 9pt (the measured exception, a control); one with
	 * neither (12pt, the control).  @since 17.3.1
	 */
	private static Probe tableStyleSizeTriggerProbe(char variant) {
		boolean gridPPr = variant == 'a';
		return new Probe("table-style-size-trigger-" + variant, "docDefaults Liberation Serif 11pt, Normal 12pt, mode 12;"
				+ " tables without pStyle in: TableGrid " + (gridPPr ? "with" : "without") + " its w:pPr, custom styles with"
				+ " only a pPr, only an rPr colour, only a firstRow format, 9pt, nothing.  Read the size of each table's"
				+ " text (the label leads each cell)", () -> {
			Doc d = Doc.create(12);
			d.documentDefaultRun(SERIF, 22);
			for (org.docx4j.wml.Style st : d.mdp().getStyleDefinitionsPart().getJaxbElement().getStyle()) {
				if ("Normal".equals(st.getStyleId())) {
					if (st.getRPr() == null) st.setRPr(new org.docx4j.wml.RPr());
					org.docx4j.wml.HpsMeasure sz = new org.docx4j.wml.HpsMeasure();
					sz.setVal(BigInteger.valueOf(24));
					st.getRPr().setSz(sz);
				}
			}
			String borders = "<w:tblPr><w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/>"
					+ "<w:insideH w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"auto\"/></w:tblBorders></w:tblPr>";
			styleXml(d, "<w:style w:type=\"table\" w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/><w:basedOn w:val=\"TableNormal\"/>"
					+ (gridPPr ? "<w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>" : "") + borders + "</w:style>");
			String[][] custom = {
					{ "ProbePPrOnly", "<w:pPr><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>" },
					{ "ProbeRPrColour", "<w:rPr><w:color w:val=\"1F3864\"/></w:rPr>" },
					{ "ProbeFirstRowOnly", null },
					{ "ProbeNinePoint", "<w:rPr><w:sz w:val=\"18\"/><w:szCs w:val=\"18\"/></w:rPr>" },
					{ "ProbeNothing", "" } };
			for (String[] c : custom) {
				String inner = c[1] != null ? c[1] + borders
						: borders + "<w:tblStylePr w:type=\"firstRow\"><w:rPr><w:b/><w:bCs/></w:rPr></w:tblStylePr>";
				styleXml(d, "<w:style w:type=\"table\" w:customStyle=\"1\" w:styleId=\"" + c[0] + "\"><w:name w:val=\"" + c[0] + "\"/>"
						+ "<w:basedOn w:val=\"TableNormal\"/>" + inner + "</w:style>");
			}
			d.add(xmlP("<w:p><w:r><w:t>Body text in Normal, which says 12pt over docDefaults' 11pt.</w:t></w:r></w:p>"));
			java.util.List<String> styles = new java.util.ArrayList<String>();
			styles.add("TableGrid");
			for (String[] c : custom) styles.add(c[0]);
			for (String style : styles) {
				StringBuilder x = new StringBuilder("<w:tbl><w:tblPr><w:tblStyle w:val=\"" + style + "\"/><w:tblW w:w=\"0\" w:type=\"auto\"/>"
						+ "<w:tblLook w:val=\"04A0\" w:firstRow=\"1\" w:lastRow=\"0\" w:firstColumn=\"0\" w:lastColumn=\"0\" w:noHBand=\"1\" w:noVBand=\"1\"/>"
						+ "</w:tblPr><w:tblGrid><w:gridCol w:w=\"9026\"/></w:tblGrid>");
				for (int r = 1; r <= 2; r++) {
					x.append("<w:tr><w:tc><w:tcPr><w:tcW w:w=\"9026\" w:type=\"dxa\"/></w:tcPr><w:p><w:r><w:t>" + style + " row " + r
							+ ": the quick brown fox jumps over the lazy dog</w:t></w:r></w:p></w:tc></w:tr>");
				}
				d.add(xmlTbl(x.append("</w:tbl>").toString()));
				d.add(xmlP("<w:p/>"));
			}
			return d.pkg();
		});
	}

	/** A square-wrapped VML text box, 20pt tall, at a margin-relative x and width, its text "TAG box". */
	private static String vmlSquareBoxRun(String tag, double x, double w, int z) {
		String style = "position:absolute;margin-left:" + x + "pt;margin-top:0;width:" + w + "pt;height:20pt;z-index:" + z
				+ ";mso-wrap-style:square;mso-position-horizontal:absolute;mso-position-horizontal-relative:margin"
				+ ";mso-position-vertical:absolute;mso-position-vertical-relative:text";
		return "<w:r><w:pict xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\""
				+ " xmlns:w10=\"urn:schemas-microsoft-com:office:word\">"
				+ "<v:rect id=\"Box" + z + "\" style=\"" + style + "\" filled=\"f\" stroked=\"t\" strokeweight=\".5pt\">"
				+ "<v:textbox inset=\"0,0,0,0\"><w:txbxContent><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
				+ xrun(tag + " box", SERIF, 20, false) + "</w:p></w:txbxContent></v:textbox>"
				+ "<w10:wrap type=\"square\"/></v:rect></w:pict></w:r>";
	}

	/**
	 * actualtext-clusters (fop/CR-019, ActualText per cluster; the fork's §7 measurement and §9 reachability).
	 * Word's PDF gives the text a reader should get for each cluster; docx4j's, for the same lines, shows where
	 * FOP's mark-first order (fop/CR-016 §7) or a split cluster gives it something else.  One labelled paragraph
	 * per case, the label in Calibri and the case's text in its own font:
	 * L1-L3 Latin precomposed and decomposed in Cambria (whose ccmp decomposes every accented letter, docx4j
	 * 3e05db3af), L4-L5 the decomposed line in Calibri and Times New Roman, L6 stacked marks (Vietnamese),
	 * L7-L8 Greek precomposed and decomposed, L9 Cyrillic decomposed (corpus document 3489's й as и + U+0306),
	 * L10-L11 Devanagari in Nirmala UI (a pre-base vowel sign, a conjunct, virama, and "है," whose vowel sign
	 * docx4j's text layer put after the comma on corpus document 394), L12 Bengali (pre-base and two-part vowel
	 * signs), L13 Arabic with harakat and lam-alef, right to left, L14 Hebrew with niqqud, right to left.
	 * Read: each line's extracted text (pdftotext, mutool, PDFBox, a browser's PDF viewer) against the source.
	 * @since 17.3.1
	 */
	private static Probe actualTextClustersProbe() {
		return new Probe("actualtext-clusters", "one labelled line per cluster case: Latin precomposed and decomposed "
				+ "(Cambria, Calibri, Times New Roman), stacked Vietnamese marks, Greek and Cyrillic decomposed, "
				+ "Devanagari and Bengali in Nirmala UI, Arabic and Hebrew right to left.  Read the text each PDF "
				+ "reader extracts per line against the source text", () -> {
			Doc d = Doc.create(15);
			String ns = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
			String[][] cases = {
				{ "L1 Latin precomposed, Cambria", "Cambria", "", "café résumé naïve Ålborg ça ñandú őr" },
				{ "L2 Latin decomposed, Cambria", "Cambria", "", "café résumé naïve Ålborg ça ñandú őr" },
				{ "L3 Latin mixed, Cambria", "Cambria", "", "Médiafigyelés Mediafigyelés Médiafigyelés" },
				{ "L4 Latin decomposed, Calibri", "Calibri", "", "café résumé naïve Ålborg ça ñandú" },
				{ "L5 Latin decomposed, Times New Roman", "Times New Roman", "", "café résumé naïve Ålborg ça ñandú" },
				{ "L6 Vietnamese stacked marks, Times New Roman", "Times New Roman", "", "Việt Nam tiếng Việt người" },
				{ "L7 Greek precomposed, Cambria", "Cambria", "", "άέήίόύώ σήμερα ουσία" },
				{ "L8 Greek decomposed, Cambria", "Cambria", "", "άέή σήμερα ουσία" },
				{ "L9 Cyrillic decomposed, Times New Roman", "Times New Roman", "", "дальнейшую онлайн ёлка й ё" },
				{ "L10 Devanagari, Nirmala UI", "Nirmala UI", "cs", "नमस्ते हिन्दी क्षत्रिय किताब" },
				{ "L11 Devanagari before a comma, Nirmala UI", "Nirmala UI", "cs", "यह क्या है, कि वह है।" },
				{ "L12 Bengali, Nirmala UI", "Nirmala UI", "cs", "বাংলা রাখবেন কোথায় নেই বিদ্যা" },
				{ "L13 Arabic with harakat, Arial", "Arial", "rtl", "بِسْمِ اللَّهِ لا العَرَبِيَّة" },
				{ "L14 Hebrew with niqqud, Arial", "Arial", "rtl", "שָׁלוֹם עוֹלָם בְּרֵאשִׁית" },
			};
			StringBuilder body = new StringBuilder();
			for (String[] c : cases) {
				boolean rtl = c[2].equals("rtl"), cs = rtl || c[2].equals("cs");
				String fonts = "<w:rFonts w:ascii=\"" + c[1] + "\" w:hAnsi=\"" + c[1] + "\" w:cs=\"" + c[1] + "\"/>";
				String rPr = "<w:rPr>" + fonts + (rtl ? "<w:rtl/>" : "") + "<w:sz w:val=\"28\"/>" + (cs ? "<w:szCs w:val=\"28\"/>" : "") + "</w:rPr>";
				String label = "<w:r><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\"/><w:sz w:val=\"20\"/></w:rPr>"
						+ "<w:t xml:space=\"preserve\">" + c[0] + ": </w:t></w:r>";
				// the label first, then the case on a line of its own, so a reader's extraction of the case is not
				// mixed with the label's (and a right-to-left line is a paragraph of its own)
				body.append("<w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr>").append(label).append("</w:p>");
				body.append("<w:p><w:pPr>").append(rtl ? "<w:bidi/>" : "").append("<w:spacing w:after=\"240\"/></w:pPr>")
						.append("<w:r>").append(rPr).append("<w:t xml:space=\"preserve\">").append(c[3]).append("</w:t></w:r></w:p>");
			}
			org.docx4j.wml.Document doc = (org.docx4j.wml.Document) org.docx4j.XmlUtils.unmarshalString(
					"<w:document " + ns + "><w:body>" + body + "</w:body></w:document>");
			d.para("Clusters for ActualText (fop/CR-019): each case's text on the line after its label.").noLabel().add();
			d.mdp().getContent().addAll(doc.getBody().getContent());
			return d.pkg();
		});
	}

	/**
	 * vml-box-beside-&lt;portrait|landscape&gt; (ledger9 §9; 10855).  docx4j reserves the height of a square-wrapped
	 * text box at least 60% of the column wide (rules §9.2: nothing useful fits beside it), measured on boxes at a
	 * column edge.  10855's box is 68% of the column but offset: 222.75pt free on its left, where Word sets the
	 * anchor paragraph's heading beside it, and docx4j put the heading below.  Each case on a page of its own: an
	 * anchor paragraph (a short heading, then the box), a three-line paragraph, an ordinary last line.  Portrait
	 * (A4, 72pt margins, a 451pt column): (a) flush left 68%; (b) flush right 68%; (c) centred 50%; (d) 80% leaving
	 * 20% on the left; (e) 68% leaving 22% left and 10% right.  Landscape: 10855's own box, x 222.75, w 476.25 in a
	 * 698pt column.  Read: the y of the heading and of the lines after it against the box's top and bottom; whether
	 * they run beside it or below it.  @since 17.3.1
	 */
	private static Probe vmlBoxBesideProbe(boolean landscape) {
		return new Probe("vml-box-beside-" + (landscape ? "landscape" : "portrait"), "square-wrapped VML text boxes 20pt"
				+ " tall, at margin-relative offsets and widths, in a paragraph holding a short heading, then a three-line"
				+ " paragraph; one case a page; mode 15.  Read whether the heading and the lines run beside the box or below"
				+ " it", () -> {
			Doc d = Doc.create(15);
			double[][] cases;
			String[] tags;
			if (landscape) {
				d.pageGeometry(16838, 11906, true, 1440, 1440, 1440, 1440);
				cases = new double[][] { { 222.75, 476.25 } };
				tags = new String[] { "L10855" };
			} else {
				d.pageGeometry(11906, 16838, false, 1440, 1440, 1440, 1440);
				cases = new double[][] { { 0, 307 }, { 144, 307 }, { 113, 225 }, { 90, 361 }, { 99, 307 } };
				tags = new String[] { "Pa", "Pb", "Pc", "Pd", "Pe" };
			}
			for (int i = 0; i < cases.length; i++) {
				String br = i > 0 ? "<w:pageBreakBefore/>" : "";
				d.add(xmlP("<w:p><w:pPr>" + br + "<w:spacing w:before=\"0\" w:after=\"200\"/></w:pPr>"
						+ xrun(tags[i] + " heading text", SERIF, 24, false)
						+ vmlSquareBoxRun(tags[i], cases[i][0], cases[i][1], i + 1) + "</w:p>"));
				d.add(xmlP("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"200\"/></w:pPr>"
						+ xrun(tags[i] + " lines: " + prose(3, i), SERIF, 24, false) + "</w:p>"));
				d.add(xmlP(exactP(tags[i] + " last line", 280, "")));
			}
			return d.pkg();
		});
	}

	/**
	 * table-outer-border-stack (ledger9 part B §17; 9919).  docx4j's tables are 0.33-0.37pt short of Word's above
	 * and below where the outer border is sz 6 (0.75pt): FOP's collapsing model puts half of each outer border
	 * outside the table, where Word appears to stack the whole of it.  Exact 14pt lines, then a two-row one-column
	 * table bordered single at sz 4, 8, 12 and 24 (0.5, 1, 1.5, 3pt), its rows auto-height, each holding one exact
	 * 14pt line, then exact lines again; the same four with no inside border.  Read: the baseline of the line before
	 * each table to that of the line after it.  Word's reading (2026-10-07): the whole of the top, inside and bottom
	 * borders is added to the 42pt; docx4j adds half the top and half the bottom.  @since 17.3.1
	 */
	private static Probe tableOuterBorderStackProbe() {
		return new Probe("table-outer-border-stack", "exact 14pt lines around two-row one-column tables of auto-height"
				+ " rows of one exact 14pt line, single borders at sz 4, 8, 12 and 24, with and without inside borders; mode 15.  Read the"
				+ " distance from the line before each table to the line after it", () -> {
			Doc d = Doc.create(15);
			for (boolean inside : new boolean[] { true, false }) {
				for (int sz : new int[] { 4, 8, 12, 24 }) {
					String tag = "S" + sz + (inside ? "i" : "o");
					String b = "w:val=\"single\" w:sz=\"" + sz + "\" w:space=\"0\" w:color=\"000000\"";
					String borders = "<w:tblBorders><w:top " + b + "/><w:left " + b + "/><w:bottom " + b + "/><w:right " + b + "/>"
							+ (inside ? "<w:insideH " + b + "/><w:insideV " + b + "/>" : "") + "</w:tblBorders>";
					StringBuilder t = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"4000\" w:type=\"dxa\"/>" + borders
							+ "<w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/>"
							+ "</w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid>");
					for (int r = 1; r <= 2; r++) {
						t.append("<w:tr><w:tc><w:tcPr><w:tcW w:w=\"4000\" w:type=\"dxa\"/></w:tcPr>")
								.append(exactP(tag + " row " + r, 280, "")).append("</w:tc></w:tr>");
					}
					d.add(xmlP(exactP(tag + " before", 280, "")));
					d.add(xmlTbl(t.append("</w:tbl>").toString()));
					d.add(xmlP(exactP(tag + " after", 280, "")));
				}
			}
			return d.pkg();
		});
	}

	/**
	 * table-outer-border-atleast (11657; the table-outer-border-stack probe's open case).  Word adds the whole of
	 * a table's outer top and bottom borders outside auto-height rows (table-outer-border-stack) and keeps them
	 * inside an exact row's height; whether a row of at least a height keeps them inside where the minimum
	 * governs is not measured, and docx4j assumes it does (corpus 11657: 1372 rows at least 15pt, which padding
	 * made a row a page too sparse).  The stack probe's tables - two rows of one exact 14pt line, single borders
	 * at sz 8 and 24, inside borders too - with both rows at least 20pt (the minimum governs), at least 10pt
	 * (the line does), and the first at least 20pt over an auto-height second.  Read: the baseline of the line
	 * before each table to row 1, row 1 to row 2 and row 2 to the line after.  @since 17.3.1
	 */
	private static Probe tableOuterBorderAtLeastProbe() {
		return new Probe("table-outer-border-atleast", "exact 14pt lines around two-row one-column tables whose rows of"
				+ " one exact 14pt line are at least 20pt, at least 10pt, or at least 20pt over auto, single borders at sz 8"
				+ " and 24 with inside borders; mode 15.  Read the baselines before, of each row and after", () -> {
			Doc d = Doc.create(15);
			String[][] rows = { { "200", "200" }, { "400", "400" }, { "400", "" } };
			String[] names = { "A10", "A20", "A20x" };
			for (int sz : new int[] { 8, 24 }) {
				for (int c = 0; c < rows.length; c++) {
					String tag = names[c] + "s" + sz;
					String b = "w:val=\"single\" w:sz=\"" + sz + "\" w:space=\"0\" w:color=\"000000\"";
					String borders = "<w:tblBorders><w:top " + b + "/><w:left " + b + "/><w:bottom " + b + "/><w:right " + b + "/>"
							+ "<w:insideH " + b + "/><w:insideV " + b + "/></w:tblBorders>";
					StringBuilder t = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"4000\" w:type=\"dxa\"/>" + borders
							+ "<w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:bottom w:w=\"0\" w:type=\"dxa\"/>"
							+ "</w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid>");
					for (int r = 1; r <= 2; r++) {
						String h = rows[c][r - 1];
						t.append("<w:tr>").append(h.isEmpty() ? "" : "<w:trPr><w:trHeight w:val=\"" + h + "\" w:hRule=\"atLeast\"/></w:trPr>")
								.append("<w:tc><w:tcPr><w:tcW w:w=\"4000\" w:type=\"dxa\"/></w:tcPr>")
								.append(exactP(tag + " row " + r, 280, "")).append("</w:tc></w:tr>");
					}
					d.add(xmlP(exactP(tag + " before", 280, "")));
					d.add(xmlTbl(t.append("</w:tbl>").toString()));
					d.add(xmlP(exactP(tag + " after", 280, "")));
				}
			}
			return d.pkg();
		});
	}

	/**
	 * table-outer-border-cellmargin (11657; table-outer-border-half's open case).  Word's step from the line before
	 * a table to its first row is 0.54pt more than the row's content on 11657 (a 1.5pt top border over a 1.4pt cell
	 * top margin), where docx4j, adding the whole border outside the row and the margin inside it, steps 0.72 more;
	 * 0.18pt a table over 1372 rows is a row a page.  How the cell margin and the outer border combine is unmeasured.
	 * One-column two-row tables of exact 14pt lines, top border sz 12 and bottom sz 4 as 11657's, with cell top and
	 * bottom margins 0, 28, 57 and 113 twips; 11657's own shape (margins 28, rows at least 300, the top border on
	 * the cells too); and margins 28 with the border only on the cells.  Read: the baseline of the line before each
	 * table to row 1, row 1 to row 2 and row 2 to the line after.  @since 17.3.2
	 */
	private static Probe tableOuterBorderCellMarginProbe() {
		return new Probe("table-outer-border-cellmargin", "exact 14pt lines around two-row one-column tables of exact"
				+ " 14pt lines, top border sz 12, bottom and inside sz 4, cell top and bottom margins 0, 28, 57, 113 twips;"
				+ " 11657's shape (28, rows at least 300, top border on the cells too); margins 28 with the top border on"
				+ " the cells only; mode 15.  Read the baselines before, of each row and after", () -> {
			Doc d = Doc.create(15);
			String[] names = { "M0", "M28", "M57", "M113", "M28a", "M28c" };
			int[] mar = { 0, 28, 57, 113, 28, 28 };
			String top = "w:val=\"single\" w:sz=\"12\" w:space=\"0\" w:color=\"000000\"";
			String thin = "w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"404040\"";
			for (int c = 0; c < names.length; c++) {
				String tag = names[c];
				boolean cellTop = c >= 4, tblTop = c != 5, atLeast = c == 4;
				String borders = "<w:tblBorders>" + (tblTop ? "<w:top " + top + "/>" : "") + "<w:bottom " + thin + "/>"
						+ "<w:insideH " + thin + "/></w:tblBorders>";
				StringBuilder t = new StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"4000\" w:type=\"dxa\"/>" + borders
						+ "<w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:top w:w=\"" + mar[c] + "\" w:type=\"dxa\"/>"
						+ "<w:left w:w=\"0\" w:type=\"dxa\"/><w:bottom w:w=\"" + mar[c] + "\" w:type=\"dxa\"/>"
						+ "<w:right w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid>");
				for (int r = 1; r <= 2; r++) {
					t.append("<w:tr>").append(atLeast ? "<w:trPr><w:trHeight w:val=\"300\" w:hRule=\"atLeast\"/></w:trPr>" : "")
							.append("<w:tc><w:tcPr><w:tcW w:w=\"4000\" w:type=\"dxa\"/>")
							.append(cellTop && r == 1 ? "<w:tcBorders><w:top " + top + "/></w:tcBorders>" : "")
							.append("</w:tcPr>").append(exactP(tag + " row " + r, 280, "")).append("</w:tc></w:tr>");
				}
				d.add(xmlP(exactP(tag + " before", 280, "")));
				d.add(xmlTbl(t.append("</w:tbl>").toString()));
				d.add(xmlP(exactP(tag + " after", 280, "")));
			}
			return d.pkg();
		});
	}

	/**
	 * shaded-group-keeps-&lt;first|middle|none&gt; (ledger9; 1152).  docx4j wraps a run of shaded paragraphs in
	 * one block that takes the first paragraph's keeps, so a group taller than the room keeps together and opens
	 * the next page.  Ten shaded paragraphs of about three lines after 33 exact lines (235.9pt left), with
	 * keepNext and keepLines on the first, on the fifth, or on none.  @since 17.3.1
	 */
	private static Probe shadedGroupKeepsProbe(String variant) {
		return new Probe("shaded-group-keeps-" + variant, "33 exact 14pt lines (235.9pt left), then ten paragraphs"
				+ " shaded D9D9D9 of about three lines each, keepNext + keepLines on " + ("none".equals(variant) ? "none"
				: "the " + variant + " one") + "; mode 15.  Read where page 1 ends and where the group starts", () -> {
			Doc d = Doc.create(15);
			fillerLines(d, "SGK", 33);
			for (int i = 1; i <= 10; i++) {
				boolean keeps = ("first".equals(variant) && i == 1) || ("middle".equals(variant) && i == 5);
				d.add(xmlP("<w:p><w:pPr>" + (keeps ? "<w:keepNext/><w:keepLines/>" : "")
						+ "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"D9D9D9\"/><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
						+ xrun("SGK shaded paragraph " + i + ". " + prose(3, i), SERIF, 24, false) + "</w:p>"));
			}
			d.add(xmlP(exactP("SGK after the group", 280, "")));
			return d.pkg();
		});
	}

	/**
	 * list-label-line-multiplier (ledger9; 3493).  docx4j lays a list label out at its full line box, so an item
	 * on a line multiplier below 1 is as tall as a single line (3493: item pitch 23.5 against Word's 20.18).
	 * Numbered and bulleted items at line 180 auto (0.75), one and two lines, empty paragraphs between.
	 * @since 17.3.1
	 */
	private static Probe listLabelLineMultiplierProbe() {
		return new Probe("list-label-line-multiplier", "decimal and bullet items, Liberation Serif 11, line 180 auto"
				+ " (0.75), one- and two-line items with empty paragraphs between, and the same at 240 auto; mode 15."
				+ "  Read every baseline: the item pitch against plain paragraphs'", () -> {
			Doc d = Doc.create(15);
			String lvl = "<w:lvl w:ilvl=\"0\"><w:start w:val=\"1\"/><w:numFmt w:val=\"%s\"/><w:lvlText w:val=\"%s\"/><w:lvlJc w:val=\"left\"/>"
					+ "<w:pPr><w:ind w:left=\"720\" w:hanging=\"360\"/></w:pPr>" + rpr(SERIF, 22, false) + "</w:lvl>";
			d.numberingXml("<w:abstractNum w:abstractNumId=\"0\">" + String.format(lvl, "decimal", "%1.") + "</w:abstractNum>"
					+ "<w:abstractNum w:abstractNumId=\"1\">" + String.format(lvl, "bullet", "•") + "</w:abstractNum>"
					+ "<w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num><w:num w:numId=\"2\"><w:abstractNumId w:val=\"1\"/></w:num>");
			for (int line : new int[] { 180, 240 }) {
				String sp = "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"" + line + "\" w:lineRule=\"auto\"/>";
				d.add(xmlP("<w:p><w:pPr>" + sp + "</w:pPr>" + xrun("Plain paragraph at line " + line + ".", SERIF, 22, false) + "</w:p>"));
				for (int numId = 1; numId <= 2; numId++) {
					for (int i = 1; i <= 3; i++) {
						String text = i == 2 ? "Item " + i + ", two lines: " + prose(2, i) : "Item " + i + ", one line.";
						d.add(xmlP("<w:p><w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"" + numId + "\"/></w:numPr>" + sp
								+ "</w:pPr>" + xrun(text, SERIF, 22, false) + "</w:p>"));
						d.add(xmlP("<w:p><w:pPr>" + sp + rpr(SERIF, 22, false) + "</w:pPr></w:p>"));
					}
				}
			}
			return d.pkg();
		});
	}

	/**
	 * line-box-bold-run (ledger9; 4025, 13321).  Bold lines pitch short of Word's in docx4j (Tinos Bold 15.59
	 * against 15.84 at 1.15; a bold twin's box 11.30 against 11.52).  Liberation Serif 12 at single and 1.15:
	 * all regular, all bold, and mixed.  {@code line-box-bold} covers 9 and 11pt at single spacing (docx4j
	 * matches it); this adds 12pt and the 1.15 multiplier, where 4025's residue is.  @since 17.3.1
	 */
	private static Probe lineBoxBoldRunProbe() {
		return new Probe("line-box-bold-run", "Liberation Serif 12, line 240 and 276 auto: five-line paragraphs all"
				+ " regular, all bold, and mixed (alternate words bold); mode 15.  Read the line pitch of each", () -> {
			Doc d = Doc.create(15);
			for (int line : new int[] { 240, 276 }) {
				String pPr = "<w:pPr><w:spacing w:before=\"0\" w:after=\"240\" w:line=\"" + line + "\" w:lineRule=\"auto\"/></w:pPr>";
				String text = prose(5, line);
				d.add(xmlP("<w:p>" + pPr + xrun("Regular, line " + line + ". " + text, SERIF, 24, false) + "</w:p>"));
				d.add(xmlP("<w:p>" + pPr + xrun("Bold, line " + line + ". " + text, SERIF, 24, true) + "</w:p>"));
				StringBuilder mixed = new StringBuilder("<w:p>" + pPr);
				String[] words = ("Mixed, line " + line + ". " + text).split(" ");
				for (int i = 0; i < words.length; i++) mixed.append(xrun(words[i] + " ", SERIF, 24, i % 2 == 1));
				d.add(xmlP(mixed.append("</w:p>").toString()));
			}
			return d.pkg();
		});
	}

	/**
	 * section-final-empty-nextpage-&lt;a|b|c&gt; (ledger9; 12317).  A document whose last section holds only
	 * (a) one empty paragraph, nextPage; (b) the same, continuous; (c) a break-only paragraph, nextPage.  12317:
	 * Word gives (a) a page of its own.  @since 17.3.1
	 */
	private static Probe sectionFinalEmptyNextPageProbe(char variant) {
		return new Probe("section-final-empty-nextpage-" + variant, "a section of text, then a last section holding "
				+ (variant == 'c' ? "a break-only paragraph" : "one empty paragraph") + ", " + (variant == 'b' ? "continuous"
				: "nextPage") + "; mode 15.  Read the page count", () -> {
			Doc d = Doc.create(15);
			for (int i = 1; i <= 3; i++) d.para("SFE section one, paragraph " + i + ". " + prose(2, i)).noLabel().after(120).add();
			d.endSection(variant == 'b' ? "continuous" : "nextPage", 0);
			if (variant == 'c') d.add(breakOnlyParagraph());
			else d.add(xmlP("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>" + rpr(SERIF, 24, false) + "</w:pPr></w:p>"));
			return d.pkg();
		});
	}

	/**
	 * break-at-double-space (ledger9; 8814).  Word does not break a line at a double space where docx4j does
	 * (8814 p21).  Justified and left-aligned paragraphs whose words are separated by two spaces.  @since 17.3.1
	 */
	private static Probe breakAtDoubleSpaceProbe() {
		return new Probe("break-at-double-space", "Liberation Serif 12 paragraphs, justified and left-aligned, every"
				+ " word followed by two spaces; mode 15.  Read every line's first and last word", () -> {
			Doc d = Doc.create(15);
			for (String jc : new String[] { "both", "left" }) {
				for (int i = 1; i <= 3; i++) {
					String text = String.join("  ", (prose(4, i * 7)).split(" "));
					d.add(xmlP("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"240\"/><w:jc w:val=\"" + jc + "\"/></w:pPr>"
							+ xrun(text, SERIF, 24, false) + "</w:p>"));
				}
			}
			return d.pkg();
		});
	}
}
