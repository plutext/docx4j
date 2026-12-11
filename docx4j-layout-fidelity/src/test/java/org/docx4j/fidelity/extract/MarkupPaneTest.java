/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.fidelity.extract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.util.Matrix;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * A page as Word for Windows prints it with comment balloons (docx4j CR-100 &#xa7;3.5): the content drawn already
 * scaled by k = 228/300 with its top at 398/300in, the grey pane down the right, a balloon in it, and on the text a
 * range's tint, its brackets and the connector's first leg. Read back, the page's lines are the same lines, at the
 * same places and sizes, as the page drawn plainly, and nothing of the markup is left among its boxes.
 */
public class MarkupPaneTest {

	private static final String[] LINES = { "The quick brown fox jumps over the lazy dog while the farmer",
			"Alice comments on these words, and the light falls slowly across", "the long field behind the barn." };

	private static final double K = 228 / 300.0, TY = 398 * 72 / 300.0, H = 792;

	private Path dir;

	@Before
	public void dir() throws Exception {
		dir = Files.createTempDirectory("markuppane");
	}

	@After
	public void clean() throws Exception {
		try (java.util.stream.Stream<Path> s = Files.walk(dir)) {
			s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		}
	}

	/** Paper x of a page-unit x. */
	private static float px(double x) {
		return (float) (K * x);
	}

	/** Paper y, PDF bottom-up, of a page-unit y from the top. */
	private static float py(double y) {
		return (float) (H - (K * y + TY));
	}

	private static void text(PDPageContentStream cs, String s, double x, double baseline, double size)
			throws Exception {
		cs.beginText();
		cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), (float) size);
		cs.newLineAtOffset((float) x, (float) baseline);
		cs.showText(s);
		cs.endText();
	}

	/** A bracket as Word draws one: a vertical a line tall and a small serif at each end, 0.192 wide. */
	private static void bracket(PDPageContentStream cs, float x, float top, float bottom, float r, float g, float b)
			throws Exception {
		cs.setStrokingColor(r, g, b);
		cs.setLineWidth(0.192f);
		cs.moveTo(x, top);
		cs.lineTo(x + 0.36f, top);
		cs.stroke();
		cs.moveTo(x, top);
		cs.lineTo(x, bottom);
		cs.stroke();
		cs.moveTo(x, bottom);
		cs.lineTo(x + 0.36f, bottom);
		cs.stroke();
	}

	private File pdf(String name, boolean markup, boolean sidebar) throws Exception {
		File pdf = dir.resolve(name).toFile();
		try (PDDocument doc = new PDDocument()) {
			PDPage page = new PDPage(); // Letter
			doc.addPage(page);
			try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
				if (!markup) {
					for (int i = 0; i < LINES.length; i++) text(cs, LINES[i], 72, H - (83.34 + i * 15.84), 12);
					if (sidebar) { // a document's own grey band, the paper's full height: not a pane
						cs.setNonStrokingColor(0.949f);
						cs.addRect(500, 0, 112, 792);
						cs.fill();
					}
				} else {
					double lineTop = 83.34 + 15.84 - 11; // the second line's top, roughly
					// the range's tint, under "comments on these words,"
					cs.setNonStrokingColor(0.973f, 0.863f, 0.867f);
					cs.addRect(px(110), py(lineTop + 14), px(140) - px(0), (float) (K * 14));
					cs.fill();
					for (int i = 0; i < LINES.length; i++) text(cs, LINES[i], px(72), py(83.34 + i * 15.84), 12 * K);
					// the brackets: one in the balloon's ink, one in an ink no balloon has (a resolved comment's)
					bracket(cs, px(108), py(lineTop), py(lineTop + 14), 0.82f, 0.204f, 0.22f);
					bracket(cs, px(250), py(lineTop), py(lineTop + 14), 0f, 0.471f, 0.831f);
					// the connector's first leg, dotted, along the line to 1.83 left of the pane
					cs.setStrokingColor(0.82f, 0.204f, 0.22f);
					cs.setLineDashPattern(new float[] { 0.192f, 0.192f }, 0);
					cs.moveTo(px(250), py(lineTop + 14));
					cs.lineTo(414.02f, py(lineTop + 14));
					cs.lineTo(434.11f, 600);
					cs.stroke();
					cs.setLineDashPattern(new float[0], 0);
					// the pane: grey 0.949, the scaled page's height plus 0.19, from 95.55 on the paper
					cs.setNonStrokingColor(0.949f);
					cs.addRect(415.85f, 94.34f, 197.26f, 602.11f);
					cs.fill();
					// the balloon: tint, ink outline 0.36, label and text
					cs.setNonStrokingColor(0.973f, 0.863f, 0.867f);
					cs.addRect(434.11f, 597.55f, 176.98f, 12.41f);
					cs.fill();
					cs.setStrokingColor(0.82f, 0.204f, 0.22f);
					cs.setLineWidth(0.36f);
					cs.addRect(434.11f, 597.55f, 176.98f, 12.41f);
					cs.stroke();
					cs.setNonStrokingColor(0f);
					text(cs, "Commented [AP1]: A comment by Alice.", 437.4, 600.9, 6.936);
				}
			}
			doc.save(pdf);
		}
		return pdf;
	}

	private static List<String> texts(PdfLayout layout) {
		List<String> out = new ArrayList<>();
		for (PdfLayout.Line l : layout.lines) out.add(l.text);
		return out;
	}

	@Test
	public void aMarkupPageReadsAsThePlainPage() throws Exception {
		PdfLayout plain = PdfLayoutExtractor.extract(pdf("plain.pdf", false, false));
		PdfLayout markup = PdfLayoutExtractor.extract(pdf("markup.pdf", true, false));
		assertEquals(Arrays.asList(LINES), texts(plain));
		assertEquals(texts(plain), texts(markup));
		for (int i = 0; i < LINES.length; i++) {
			PdfLayout.Line p = plain.lines.get(i), m = markup.lines.get(i);
			assertEquals(p.y, m.y, 0.01);
			assertEquals(p.x0, m.x0, 0.01);
			assertEquals(p.x1, m.x1, 0.01);
			assertEquals(12, m.size, 0.01);
		}
		assertTrue("markup left among the boxes: " + markup.boxes, markup.boxes.isEmpty());
		double[] m = markup.pageMarkup.get(0);
		assertNotNull(m);
		assertEquals(K, m[0], 1e-9);
		assertEquals(TY, m[2], 1e-9);
		assertNull(plain.pageMarkup.get(0));
	}

	@Test
	public void aFullHeightGreyBandIsNotAPane() throws Exception {
		PdfLayout band = PdfLayoutExtractor.extract(pdf("band.pdf", false, true));
		assertNull(band.pageMarkup.get(0));
		assertEquals(Arrays.asList(LINES), texts(band));
		assertEquals(1, band.boxes.size());
	}
}
