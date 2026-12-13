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
package org.docx4j.convert.out.fo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.docx4j.Docx4J;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.junit.Assume;
import org.junit.Test;

/**
 * A header's or footer's text frame ({@code w:framePr}) in the shapes of the round frshapes (fs01 to fs12, hs01,
 * hs02; {@code docx4j-layout-fidelity/tools/word_frame_shapes_probes.py}), as Word 365 for Windows drew them
 * (2026-12-13; Word for Mac within 0.24 pt): CR-099 phase 6, D1 (a).  Unless a probe says otherwise the frame is
 * {@code <w:framePr w:wrap="around" w:vAnchor="text" w:hAnchor="margin" w:xAlign="right"/>} holding "Footer: framed
 * text.", followed by a plain paragraph; A4, 72 pt margins, Normal Aptos 12.
 *
 * <p>A one-paragraph frame anchored to the text is set on the next paragraph's line, at its place across the
 * margins: with a width, a box that wide whose text wraps inside it (fs01, hs02), with a {@code w:y}, that far from
 * the line (fs02, fs03), whatever its text's size (fs04, fs05), alone (fs10), at an x from the page (fs11), centred
 * (fs12), in a header (hs01, hs02).  A frame of two paragraphs stays in the flow (fs09); one anchored to the margin
 * or the page is positioned there (fs07, fs08).  fs06, where Word narrows the next paragraph's lines beside the
 * frame, needs a renderer which does that (see {@link #besideALongNextParagraph}).</p>
 *
 * <p>The constants are Word's baselines and x positions, in points from the page's top left.  A baseline is held
 * within 0.35 pt; a line's start, middle or end (whichever the frame fixes: the faces differ between machines, and
 * with them a line's width) within 0.5 pt.  Both exporters.</p>
 */
public class FrameShapesPdfTest {

	private static final double TOLERANCE = 0.35, X_TOLERANCE = 0.5;

	/** which x of the line is compared: its start (the line's own first words), the start of the last such words on
	 *  the baseline, its middle or its end; or none, the words being anywhere on the line */
	private static final int START = 0, MIDDLE = 1, END = 2, START_LAST = 3, ANYWHERE = 4;

	/** Word's lines: { the line's first words, its baseline, which x is fixed, that x } */
	private static Object[] line(String text, double baseline, int which, double x) {
		return new Object[] { text, baseline, which, x };
	}

	/** { probe, Word's lines } */
	private static final Object[][] PROBES = {
		// a stated width: a box 72 pt wide at the right, on the next line, the text wrapped inside it
		{ "fs01-width", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer:", 792.96, START_LAST, 451.37),
			line("framed text.", 810.00, START, 451.37) } },
		// w:y: that far below, or above, the next paragraph's line
		{ "fs02-y-large", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 810.96, END, 523.3) } },
		{ "fs03-y-negative", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 774.96, END, 523.3) } },
		// the frame's text 16 pt and 8 pt: its line's top on the next line's
		{ "fs04-font-bigger", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 796.80, END, 523.3) } },
		{ "fs05-font-smaller", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 789.12, END, 523.3) } },
		// anchored to the margin and to the page: positioned there (WordLayoutFixups.positionFrame)
		{ "fs07-vanchor-margin", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 83.30, END, 523.3) } },
		{ "fs08-vanchor-page", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 811.44, END, 523.3) } },
		// a frame of two paragraphs: in the flow, at the left
		{ "fs09-two-paragraphs", new Object[][] {
			line("Footer: framed text.", 743.02, START, 72.02),
			line("Footer: second framed paragraph.", 768.00, START, 72.02),
			line("Footer: next paragraph.", 792.96, START, 72.02) } },
		// the frame alone: a line below where the footer's line is
		{ "fs10-alone", new Object[][] {
			line("Footer: framed text.", 817.92, END, 523.3) } },
		{ "fs11-hanchor-page-x", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 792.96, START_LAST, 448.73) } },
		{ "fs12-wrap-none-center", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 792.96, MIDDLE, 297.64) } },
		// in a header
		{ "hs01-header-right", new Object[][] {
			line("Header: next paragraph.", 46.58, START, 72.02),
			line("Header: framed text.", 46.58, END, 523.3),
			line("hs01: in a header", 83.30, START, 72.02) } },
		{ "hs02-header-width", new Object[][] {
			line("Header: next paragraph.", 46.58, START, 72.02),
			line("Header:", 46.58, START_LAST, 451.37),
			line("framed text.", 63.62, START, 451.37),
			line("hs02: in a header", 83.30, START, 72.02) } },
		/* round frshapes2 (word_frame_shapes2_probes.py, Word 365 for Windows 2026-12-14): fs06's shape with one
		 * change, here those which need nothing of the renderer */
		// the frame's paragraph w:before 240: its text 12 pt down in the frame, the next paragraph where it was
		{ "fb02-before-short", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 804.96, END, 523.3) } },
		// w:vSpace 360 beside a one-line paragraph: nothing moves
		{ "fv02-vspace-short", new Object[][] {
			line("Footer: next paragraph.", 792.96, START, 72.02),
			line("Footer: framed text.", 792.96, END, 523.3) } },
		// w:wrap notBeside: a band of its own (its line and its 8 pt after) above the paragraph, at the right
		{ "fn01-notbeside-long", new Object[][] {
			line("Footer: framed text.", 751.18, END, 523.3),
			line("Footer: a long next paragraph", 776.16, START, 72.02),
			line("run under it.", 792.96, ANYWHERE, 0) } },
	};

	/** Word narrows the long next paragraph's first line beside the frame, so the footer is three lines and the
	 *  frame is beside the first */
	private static final Object[][] BESIDE = {
		{ "fs06-around-long", new Object[][] {
			line("Footer: a long next paragraph", 759.10, START, 72.02),
			line("Footer: framed text.", 759.10, END, 523.3),
			// three lines, the second narrowed too (the frame's space after is part of its band); which words
			// end a line depends on the face, so words that are on these lines in any are looked for
			line("so that it shows", 776.16, ANYWHERE, 0),
			line("run under it.", 792.96, ANYWHERE, 0) } },
		/* round frshapes2: fs06's shape with one change */
		// the frame's paragraph w:before 240: its text 12 pt down, the paragraph's three lines as fs06's
		{ "fb01-before-long", new Object[][] {
			line("Footer: a long next paragraph", 759.10, START, 72.02),
			line("Footer: framed text.", 771.12, END, 523.3),
			line("so that it shows", 776.16, ANYWHERE, 0),
			line("run under it.", 792.96, ANYWHERE, 0) } },
		// w:hSpace 360 (the lines end 18 pt further from the frame) and w:vSpace 360: three lines
		{ "fh01-hspace-long", new Object[][] {
			line("Footer: a long next paragraph", 759.10, START, 72.02),
			line("Footer: framed text.", 759.10, END, 523.3),
			line("run under it.", 792.96, ANYWHERE, 0) } },
		{ "fv01-vspace-long", new Object[][] {
			line("Footer: a long next paragraph", 759.10, START, 72.02),
			line("Footer: framed text.", 759.10, END, 523.3),
			line("run under it.", 792.96, ANYWHERE, 0) } },
		// no w:wrap: around
		{ "fn02-nowrap-long", new Object[][] {
			line("Footer: a long next paragraph", 759.10, START, 72.02),
			line("Footer: framed text.", 759.10, END, 523.3),
			line("so that it shows", 776.16, ANYWHERE, 0),
			line("run under it.", 792.96, ANYWHERE, 0) } },
		// in a header: three lines, and the body below them
		{ "hs03-header-long", new Object[][] {
			line("Header: a long next paragraph", 46.58, START, 72.02),
			line("Header: framed text.", 46.58, END, 523.3),
			line("run under it.", 80.66, ANYWHERE, 0),
			line("hs03: in a header", 105.62, START, 72.02) } },
		{ "hs04-header-hspace-long", new Object[][] {
			line("Header: a long next paragraph", 46.58, START, 72.02),
			line("Header: framed text.", 46.58, END, 523.3),
			line("run under it.", 80.66, ANYWHERE, 0),
			line("hs04: in a header", 105.62, START, 72.02) } },
	};

	/** Page 1's glyphs by baseline, each line's in x order */
	private static TreeMap<Double, List<TextPosition>> lines(byte[] pdf) throws Exception {
		final TreeMap<Double, List<TextPosition>> lines = new TreeMap<Double, List<TextPosition>>();
		try (PDDocument doc = Loader.loadPDF(pdf)) {
			PDFTextStripper stripper = new PDFTextStripper() {
				@Override
				protected void writeString(String text, List<TextPosition> positions) throws IOException {
					for (TextPosition tp : positions) {
						Double key = null;
						for (Double k : lines.keySet()) {
							if (Math.abs(k - tp.getYDirAdj()) < 0.05) key = k;
						}
						if (key == null) {
							key = Double.valueOf(tp.getYDirAdj());
							lines.put(key, new ArrayList<TextPosition>());
						}
						lines.get(key).add(tp);
					}
				}
			};
			stripper.setStartPage(1);
			stripper.setEndPage(1);
			stripper.getText(doc);
		}
		for (List<TextPosition> glyphs : lines.values()) {
			Collections.sort(glyphs, new Comparator<TextPosition>() {
				public int compare(TextPosition a, TextPosition b) {
					return Float.compare(a.getXDirAdj(), b.getXDirAdj());
				}
			});
		}
		return lines;
	}

	@Test
	public void asWordDrawsThem() throws Exception {
		check(PROBES);
		assertEquals(16, PROBES.length);
	}

	/**
	 * fs06: a wrap-around frame beside a long next paragraph.  docx4j sets the frame on that paragraph's first line,
	 * as Word does, and marks it for the renderer to lay the paragraph's lines round (CR-099 phase 6, step 2), which
	 * a renderer with static-content-wrap does (fop/CR-087): the footer three lines, as Word's.  Without it the line
	 * is not narrowed and the footer is two lines (775.83, 792.80), the frame over the first; the test is skipped
	 * there (the released 2.12-docx4j.3 this module builds against, and Apache FOP).
	 */
	@Test
	public void besideALongNextParagraph() throws Exception {
		Assume.assumeTrue("the renderer lays static content's lines round a marked container (fop/CR-087)",
				FopCapabilities.has(FopCapabilities.Capability.STATIC_CONTENT_WRAP));
		check(BESIDE);
	}

	private static void check(Object[][] probes) throws Exception {
		StringBuilder wrong = new StringBuilder();
		for (int flags : new int[] { Docx4J.FLAG_NONE, Docx4J.FLAG_EXPORT_PREFER_XSL }) {
			String exporter = flags == Docx4J.FLAG_NONE ? "visitor" : "XSLT";
			for (Object[] probe : probes) {
				String file = (String) probe[0];
				WordprocessingMLPackage pkg = WordprocessingMLPackage.load(new File(FrameShapesPdfTest.class
						.getClassLoader().getResource("frame-shapes/" + file + ".docx").toURI()));
				FOSettings settings = Docx4J.createFOSettings();
				settings.setWmlPackage(pkg);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				Docx4J.toFO(settings, out, flags);
				TreeMap<Double, List<TextPosition>> lines = lines(out.toByteArray());

				StringBuilder ours = new StringBuilder();
				for (Object[] word : (Object[][]) probe[1]) {
					String text = (String) word[0];
					double baseline = (Double) word[1], x = (Double) word[3];
					int which = (Integer) word[2];
					Double y = null;
					double start = 0, end = 0;
					for (java.util.Map.Entry<Double, List<TextPosition>> line : lines.entrySet()) {
						StringBuilder sb = new StringBuilder();
						List<TextPosition> glyphs = new ArrayList<TextPosition>();
						for (TextPosition tp : line.getValue()) {
							for (int i = 0; i < tp.getUnicode().length(); i++) glyphs.add(tp);
							sb.append(tp.getUnicode());
						}
						int at = which == START ? sb.indexOf(text) : sb.lastIndexOf(text);
						if (at < 0) continue;
						// START: the line's own first words, not the same words further along another line
						if (which == START && at > 0) continue;
						// the nearest such line to Word's, where the words are on more than one
						if (y != null && Math.abs(y - baseline) <= Math.abs(line.getKey() - baseline)) continue;
						y = line.getKey();
						start = glyphs.get(at).getXDirAdj();
						int last = at + text.length() - 1;
						while (last > at && glyphs.get(last).getUnicode().trim().isEmpty()) last--;
						end = glyphs.get(last).getXDirAdj() + glyphs.get(last).getWidthDirAdj();
					}
					if (y == null) {
						wrong.append(file + " (" + exporter + "): no line \"" + text + "\"\n");
						continue;
					}
					double ourX = which == START || which == START_LAST ? start : which == END ? end : (start + end) / 2;
					ours.append(String.format(java.util.Locale.ROOT, " [%s] %.2f x %.2f;", text, y, ourX));
					if (Math.abs(y - baseline) > TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" at %.2f, Word %.2f\n",
								file, exporter, text, y, baseline));
					}
					if (which != ANYWHERE && Math.abs(ourX - x) > X_TOLERANCE) {
						wrong.append(String.format(java.util.Locale.ROOT, "%s (%s): \"%s\" %s at x %.2f, Word %.2f\n",
								file, exporter, text, which == END ? "ends" : which == MIDDLE ? "is centred" : "starts", ourX, x));
					}
				}
				System.out.println("FrameShapesPdfTest " + file + " (" + exporter + "):" + ours);
			}
		}
		assertTrue(wrong.toString(), wrong.length() == 0);
	}
}
