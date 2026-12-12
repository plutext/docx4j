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
 * <li><b>Whose rules</b> by {@link FOSettings#setCommentsTarget} or {@value #TARGET_PROPERTY}: {@code windows} (the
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
 * {@code docx4j:markup-pane="x y width height"} (page units, top-left origin), from {@link MarkupGeometry}. A geometry
 * outside the measured table takes the approximate top and a report entry ({@value #TOP_APPROXIMATE}).</p>
 *
 * @since 17.3.9
 */
public final class CommentMarkup {

	private static final Logger log = LoggerFactory.getLogger(CommentMarkup.class);

	/** {@code none} (the default) or {@code balloons}. */
	public static final String PROPERTY = "docx4j.convert.out.fo.comments";
	/** {@code windows} (the default) or {@code mac}. */
	public static final String TARGET_PROPERTY = "docx4j.convert.out.fo.comments.target";

	/** Balloons were asked for, and the FO renderer can't draw them. */
	public static final String NO_RENDERER = "render.comments.no_renderer";
	/** A section's paper and right margin are outside the measured table: the content's top is approximate. */
	public static final String TOP_APPROXIMATE = "render.comments.top_approximate";
	/**
	 * A section's right margin is past the scale law's range: the page is drawn at full size, as Word draws it (gold-n9's
	 * rm-288 and rm-360); Word's pane then fills the margin to the paper's edge and its boxes widen with it, which the
	 * boxes here don't.
	 */
	public static final String SCALE_CLAMPED = "render.comments.scale_clamped";
	/** The {@code mac} target was asked for, which isn't built yet (CR-100 phase 5): Word for Windows' rules. */
	public static final String TARGET_UNBUILT = "render.comments.target_unbuilt";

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
		String v = settings == null ? null : settings.getCommentsTarget();
		if (v == null) v = Docx4jProperties.getProperty(TARGET_PROPERTY, "windows");
		v = v.trim().toLowerCase(Locale.ROOT);
		if (v.equals("mac")) {
			// the Mac's scale and pane would come with Windows' boxes and placement: not until phase 5 is built
			ConversionReport.warn(log, TARGET_UNBUILT, TARGET_PROPERTY + "=mac isn't built yet (docx4j CR-100 phase 5); "
					+ "Word for Windows' rules are used");
			return Target.WINDOWS;
		}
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

	/** Whether this conversion draws the pane and the scale: asked, in the markup view, with a referenced comment. */
	static boolean applies(AbstractWmlConversionContext context) {
		if (!(context.getConversionSettings() instanceof FOSettings)) return false;
		FOSettings settings = (FOSettings) context.getConversionSettings();
		if (!asked(settings)) return false;
		if (settings.getView() != TextView.MARKUP) return false; // D11: balloons in the markup view only
		return !references(context.getWmlPackage()).isEmpty();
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
			PageDimensions page = sections.get(i).getPageDimensions();
			if (page.getPgSz() == null || page.getPgSz().getW() == null || page.getPgSz().getH() == null) continue;
			int right = page.getPgMar() == null || page.getPgMar().getRight() == null ? 1440
					: page.getPgMar().getRight().intValue();
			MarkupGeometry g = MarkupGeometry.of(target, page.getPgSz().getW().intValue(),
					page.getPgSz().getH().intValue(), right);
			if (g.scaleClamped) {
				ConversionReport.warn(log, SCALE_CLAMPED, "section " + (i + 1) + ": paper "
						+ page.getPgSz().getW() + " twips wide, right margin " + right
						+ ": past the scale law's range; the page is drawn at full size, as Word draws it, but the "
						+ "balloons at their usual width where Word widens them to the paper's edge");
			}
			if (!g.topMeasured) {
				ConversionReport.warn(log, TOP_APPROXIMATE, "section " + (i + 1) + ": paper "
						+ page.getPgSz().getW() + "x" + page.getPgSz().getH() + " twips, right margin " + right
						+ ": the content's top is approximate (to 1/300in)");
			}
			String transform = num(g.k) + " " + num(g.tx) + " " + num(g.pdfTy());
			String pane = num(g.paneXPage) + " " + num(g.paneYPage) + " " + num(g.paneWidthPage) + " "
					+ num(g.paneHeightPage);
			String sectionName = "s" + (i + 1);
			for (int m = 0; m < spms.getLength(); m++) {
				org.w3c.dom.Element spm = (org.w3c.dom.Element) spms.item(m);
				String name = spm.getAttribute("master-name");
				if (!name.equals(sectionName) && !name.startsWith(sectionName + "-")) continue;
				// declared on the master itself: a copy of the node into another document (the XSLT route) keeps only
				// what the element carries
				spm.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:docx4j", WORD_LAYOUT_NS);
				spm.setAttributeNS(WORD_LAYOUT_NS, "docx4j:paint-transform", transform);
				spm.setAttributeNS(WORD_LAYOUT_NS, "docx4j:markup-pane", pane);
			}
		}
	}

	/** A length or factor as the FO writes it: up to 8 decimals, no trailing zeros. */
	static String num(double v) {
		return new BigDecimal(v).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
	}
}
