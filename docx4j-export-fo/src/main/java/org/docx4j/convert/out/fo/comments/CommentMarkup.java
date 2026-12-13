/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.docx4j.Docx4jProperties;
import org.docx4j.TraversalUtil;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.ConversionReport;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.convert.out.fo.FopCapabilities;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.docx4j.model.structure.PageDimensions;
import org.docx4j.model.text.TextView;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.CommentsPart;
import org.docx4j.wml.Comments;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether a conversion draws comments as Word prints them with markup, and the page-level half of it: every page
 * master of a document with a referenced comment gets the scale and the pane (docx4j CR-100 &#xa7;4, phase 2a; fork
 * fop/CR-082 drop 1, capability {@code page-paint-transform}).
 *
 * <ul>
 * <li><b>Asked for</b> by {@link FOSettings#setComments} or the property {@value #PROPERTY}: {@code none} (the default)
 * or {@code balloons}. Anything else is warned about and taken as {@code none}.</li>
 * <li><b>Whose rules</b> by {@link FOSettings#setTarget} or {@value #TARGET_PROPERTY}: {@code windows} (the
 * default) or {@code mac}; anything else is warned about and taken as {@code windows}.</li>
 * <li><b>Only in the markup view</b> (D11): {@link FOSettings#setView} ACCEPTED or ORIGINAL draws none.</li>
 * <li><b>Only where the main story references a comment</b> the comments part has; a comment in a header, footer,
 * footnote or text box gets no balloon, as Word draws none (CR-100 &#xa7;3.5, gold-n7).</li>
 * <li><b>Only on the docx4j FO renderer</b> (D12): without {@code page-paint-transform} nothing is drawn and the
 * conversion's report says so ({@value #NO_RENDERER}).</li>
 * </ul>
 *
 * <p>Where it applies, each section's page masters ({@code s<n>}, {@code s<n>-...}) carry, in the word-layout
 * namespace, {@code docx4j:paint-transform="k tx ty"} (Word's PDF matrix, lower-left origin) and
 * {@code docx4j:markup-pane="x y width height"} (page units, top-left origin), from {@link MarkupGeometry}, and
 * {@code docx4j:markup-right-margin}, the right margin they were taken from, for the balloons. A geometry outside the
 * measured table takes the approximate top and a report entry ({@value #TOP_APPROXIMATE}).</p>
 *
 * <p>Word scales a page by the section owning its first line: a page holding two sections takes the first's, and a
 * page starting in a later one of a run of continuous sections takes that one's (gold-n7's sect-continuous-narrow and
 * -wide, on Windows and the Mac). docx4j lays such a run out as one page-sequence, so where the scale applies a part of
 * the run whose right margin differs has page masters of its own ({@code s<n>-p<m>-...},
 * {@link #scalesPages}), chosen by the content a page starts with, and they take that part's right margin; the
 * sequence's own masters take its first part's.</p>
 *
 * @since 17.3.9
 */
public final class CommentMarkup {

	private static final Logger log = LoggerFactory.getLogger(CommentMarkup.class);

	/** {@code none} (the default) or {@code balloons}. */
	public static final String PROPERTY = "docx4j.convert.out.fo.comments";
	/** {@code windows} (the default) or {@code mac}: which Word the PDF follows where the two print differently,
	 *  comment balloons and the paint grid included (named {@code docx4j.convert.out.fo.comments.target} before
	 *  17.3.9 was released; renamed 2026-12-13, Jason). */
	public static final String TARGET_PROPERTY = "docx4j.convert.out.fo.target";

	/** Balloons were asked for, and the FO renderer can't draw them. */
	public static final String NO_RENDERER = "render.comments.no_renderer";
	/** A section's paper and right margin are outside the measured table: the content's top is approximate. */
	public static final String TOP_APPROXIMATE = "render.comments.top_approximate";
	/**
	 * A section's right margin is past the scale law's range: the scale is held, as Word holds it (gold-n9's rm-288 and
	 * rm-360: Windows draws the page at full size, the Mac at 296/300 on Letter), the pane fills the margin to the page's
	 * edge and the boxes widen with it to 2.64 short of that edge. A balloon's text is laid out at its usual width: the
	 * probes' lines are too short to show whether Word's widens too.
	 */
	public static final String SCALE_CLAMPED = "render.comments.scale_clamped";

	private static final String WORD_LAYOUT_NS = org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.WORD_LAYOUT_NAMESPACE;
	private static final String FO_NS = "http://www.w3.org/1999/XSL/Format";

	private CommentMarkup() {
	}

	/** Whether this conversion asks for balloons. */
	public static boolean asked(FOSettings settings) {
		String v = settings == null ? null : settings.getComments();
		if (v == null) v = Docx4jProperties.getProperty(PROPERTY, "none");
		v = v.trim().toLowerCase(Locale.ROOT);
		if (v.equals("balloons")) return true;
		if (!v.equals("none") && !v.isEmpty()) log.warn(PROPERTY + "=" + v + ": not none or balloons; taken as none");
		return false;
	}

	/** Whose rules this conversion's balloons follow. */
	public static Target target(FOSettings settings) {
		String v = settings == null ? null : settings.getTarget();
		if (v == null) v = Docx4jProperties.getProperty(TARGET_PROPERTY, "windows");
		v = v.trim().toLowerCase(Locale.ROOT);
		if (v.equals("mac")) return Target.MAC;
		if (!v.equals("windows") && !v.isEmpty()) log.warn(TARGET_PROPERTY + "=" + v + ": not windows or mac; taken as windows");
		return Target.WINDOWS;
	}

	/**
	 * The ids of the comments the main story references, in document order, each once, that the comments part has.
	 * References in text boxes are left out: Word drops a comment there (CR-100 &#xa7;3.5).
	 */
	public static List<Integer> references(WordprocessingMLPackage pkg) {
		Set<Integer> known = new HashSet<>();
		CommentsPart cp = pkg.getMainDocumentPart().getCommentsPart();
		if (cp != null) {
			try {
				for (Comments.Comment c : cp.getContents().getComment()) {
					if (c.getId() != null) known.add(c.getId().intValue());
				}
			} catch (Exception e) {
				log.warn("Couldn't read the comments part: " + e.getMessage());
			}
		}
		if (known.isEmpty()) return new ArrayList<>();
		Set<Integer> ids = new LinkedHashSet<>();
		TraversalUtil.CallbackImpl finder = new TraversalUtil.CallbackImpl() {
			@Override
			public List<Object> apply(Object o) {
				if (o instanceof org.docx4j.wml.R.CommentReference) {
					java.math.BigInteger id = ((org.docx4j.wml.R.CommentReference) o).getId();
					if (id != null && known.contains(id.intValue())) ids.add(id.intValue());
				}
				return null;
			}

			@Override
			public boolean shouldTraverse(Object o) {
				return !(XmlUtils.unwrap(o) instanceof org.docx4j.wml.CTTxbxContent);
			}
		};
		new TraversalUtil(pkg.getMainDocumentPart().getContent(), finder, org.docx4j.jaxb.McMode.DRAW);
		return new ArrayList<>(ids);
	}

	/**
	 * Whether this conversion scales its pages for the markup pane, so that a run of continuous sections whose right
	 * margins differ needs page masters for each (the section wrappers, before the conversion's context): asked, in the
	 * markup view, on the docx4j FO renderer, with a referenced comment.
	 */
	public static boolean scalesPages(FOSettings settings, WordprocessingMLPackage pkg) {
		if (!asked(settings) || settings.getView() != TextView.MARKUP || pkg == null) return false;
		if (!RendererHints.has(FopCapabilities.Capability.PAGE_PAINT_TRANSFORM.key())) return false;
		return !references(pkg).isEmpty();
	}

	/** Whether this conversion draws the pane and the scale: asked, in the markup view, with a referenced comment. */
	static boolean applies(AbstractWmlConversionContext context) {
		if (!(context.getConversionSettings() instanceof FOSettings)) return false;
		FOSettings settings = (FOSettings) context.getConversionSettings();
		if (!asked(settings)) return false;
		if (settings.getView() != TextView.MARKUP) return false; // D11: balloons in the markup view only
		return !references(context.getWmlPackage()).isEmpty();
	}

	/**
	 * Word for Mac paints every page on its 1/300in grid: a run's size rounded to 0.24pt, each baseline and each rule's
	 * and fill's edges on the grid, the glyphs where layout put them (its PDFs: {@code 0.24 0 0 0.24 0 0 cm}, sizes 46
	 * units for 11pt). Measured on the neurotic bench's oracle: f0070fef24, its text where Word's to 0.02pt, scored 86.9
	 * painted at layout precision and 96.9 painted on the grid. Under the mac target, with or without comments, every
	 * page master says so to the renderer ({@code docx4j:paint-grid="0.24pt"}, fork fop/CR-085), where it has the
	 * capability; elsewhere nothing is written and nothing changes.
	 *
	 * @since 17.3.9
	 */
	public static void markPaintGrid(org.w3c.dom.Document document, AbstractWmlConversionContext context) {
		if (!(context.getConversionSettings() instanceof FOSettings)) return;
		if (!RendererHints.has(FopCapabilities.Capability.PAINT_GRID.key())) return;
		// Mac only. Word for Windows rounds sizes to the grid too but not baselines; painting sizes alone under the
		// windows target (the fork's "0.24pt sizes") was measured on 340 well-matched pages of the real corpora at
		// +0.004 pixel overlap with Word for Windows' goldens, and not taken (Jason 2026-12-13).
		// Since the round dpiaudit (2026-12-14) the windows target takes the grid where the caller names the device
		// (docx4j.convert.out.fo.deviceResolution, DeviceResolution): Word for Windows draws sizes to the nearest dot
		// and inks borders in whole dots of its printer, 0.24pt at 300 dpi and 0.12 at 600.  Unset, as before.
		boolean mac = target((FOSettings) context.getConversionSettings()) == Target.MAC;
		if (!mac && !org.docx4j.convert.out.DeviceResolution.isSet()) return;
		// Word for Mac's grid is its own, 300 dpi, whatever the property says
		String value = mac ? "0.24pt" : org.docx4j.fonts.WordLineMetrics.format(org.docx4j.convert.out.DeviceResolution.gridPt());
		org.w3c.dom.NodeList spms = document.getElementsByTagNameNS(FO_NS, "simple-page-master");
		for (int m = 0; m < spms.getLength(); m++) {
			org.w3c.dom.Element spm = (org.w3c.dom.Element) spms.item(m);
			spm.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:docx4j", WORD_LAYOUT_NS);
			spm.setAttributeNS(WORD_LAYOUT_NS, "docx4j:paint-grid", value);
		}
	}

	/**
	 * Writes the paint transform and the pane on the page masters of the marshalled layout-master-set, where this
	 * conversion draws balloons; reports why where it was asked and can't.
	 */
	public static void markPageMasters(org.w3c.dom.Document document, AbstractWmlConversionContext context) {
		if (!applies(context)) return;
		if (!RendererHints.has(FopCapabilities.Capability.PAGE_PAINT_TRANSFORM.key())) {
			ConversionReport.warn(log, NO_RENDERER, "comment balloons need the docx4j FO renderer's "
					+ FopCapabilities.Capability.PAGE_PAINT_TRANSFORM.key() + "; none drawn");
			return;
		}
		Target target = target((FOSettings) context.getConversionSettings());
		org.w3c.dom.NodeList spms = document.getElementsByTagNameNS(FO_NS, "simple-page-master");
		List<org.docx4j.convert.out.common.ConversionSectionWrapper> sections = context.getSections().getList();
		for (int i = 0; i < sections.size(); i++) {
			org.docx4j.convert.out.common.ConversionSectionWrapper section = sections.get(i);
			PageDimensions page = section.getPageDimensions();
			if (page.getPgSz() == null || page.getPgSz().getW() == null || page.getPgSz().getH() == null) continue;
			int right = page.getPgMar() == null || page.getPgMar().getRight() == null ? 1440
					: page.getPgMar().getRight().intValue();
			// the masters carry a merged run's reference part's margins (a multi-column part's, where there is one);
			// the first part's are those less the header and footer's indent, 0 where nothing is merged
			int first = right + page.getHeaderFooterIndentEnd();
			java.util.Map<Integer, String[]> byRight = new java.util.HashMap<>();
			String sectionName = "s" + (i + 1);
			java.util.regex.Pattern partMaster = java.util.regex.Pattern.compile(
					java.util.regex.Pattern.quote(sectionName) + "-p(\\d+)(-.*)?");
			for (int m = 0; m < spms.getLength(); m++) {
				org.w3c.dom.Element spm = (org.w3c.dom.Element) spms.item(m);
				String name = spm.getAttribute("master-name");
				if (!name.equals(sectionName) && !name.startsWith(sectionName + "-")) continue;
				int mr = first;
				java.util.regex.Matcher part = partMaster.matcher(name);
				if (part.matches()) {
					org.docx4j.wml.SectPr.PgMar pm = section.getPartVerticalMargins().get(Integer.valueOf(part.group(1)));
					if (pm != null && pm.getRight() != null) mr = pm.getRight().intValue();
				}
				final int mrTwips = mr;
				String[] g = byRight.computeIfAbsent(mrTwips,
						r -> geometry(target, page, r, sectionName.substring(1)));
				// declared on the master itself: a copy of the node into another document (the XSLT route) keeps only
				// what the element carries
				spm.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:docx4j", WORD_LAYOUT_NS);
				spm.setAttributeNS(WORD_LAYOUT_NS, "docx4j:paint-transform", g[0]);
				spm.setAttributeNS(WORD_LAYOUT_NS, "docx4j:markup-pane", g[1]);
				spm.setAttributeNS(WORD_LAYOUT_NS, "docx4j:markup-right-margin", num(mrTwips / 20.0) + "pt");
			}
		}
	}

	/** A section's paint transform and pane, with its right margin {@code right} twips; reported once each. */
	private static String[] geometry(Target target, PageDimensions page, int right, String section) {
		MarkupGeometry g = MarkupGeometry.of(target, page.getPgSz().getW().intValue(), page.getPgSz().getH().intValue(),
				right);
		if (g.scaleClamped) {
			ConversionReport.warn(log, SCALE_CLAMPED, "section " + section + ": paper " + page.getPgSz().getW()
					+ " twips wide, right margin " + right
					+ ": past the scale law's range; the scale is held and the boxes widened, as Word draws them, "
					+ "the balloons' text laid out at its usual width");
		}
		if (!g.topMeasured) {
			ConversionReport.warn(log, TOP_APPROXIMATE, "section " + section + ": paper " + page.getPgSz().getW() + "x"
					+ page.getPgSz().getH() + " twips, right margin " + right
					+ ": the content's top is approximate (to 1/300in)");
		}
		return new String[] { num(g.k) + " " + num(g.tx) + " " + num(g.pdfTy()),
				num(g.paneXPage) + " " + num(g.paneYPage) + " " + num(g.paneWidthPage) + " " + num(g.paneHeightPage) };
	}

	/** A length or factor as the FO writes it: up to 8 decimals, no trailing zeros. */
	static String num(double v) {
		return new BigDecimal(v).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}
}
