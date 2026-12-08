/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.fidelity.extract;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.util.Matrix;
import org.junit.Test;

/**
 * Text drawn under a CTM that scales it down, as Word for Mac's PDFs draw every page (Quartz:
 * a 300 dpi device space, {@code 0.24 0 0 0.24 0 0 cm}, {@code 1 Tf}, a text matrix of 46 for
 * 11.04pt): each line is its own line, at its drawn size, as the same text drawn unscaled is.
 */
public class ScaledTextTest {

	private static final String[] LINES = { "The rating process is to occur on completion",
			"The Teacher Performance Evaluation Rubric", "evidence to address all indicators" };

	/** Three lines 13.44pt apart at 11.04pt, through a CTM of {@code scale}. */
	private static File pdf(Path dir, String name, float scale) throws Exception {
		File pdf = dir.resolve(name).toFile();
		try (PDDocument doc = new PDDocument()) {
			PDPage page = new PDPage();
			doc.addPage(page);
			try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
				cs.saveGraphicsState();
				cs.transform(new Matrix(scale, 0, 0, scale, 0, 0));
				float size = 11.04f / scale;
				for (int i = 0; i < LINES.length; i++) {
					cs.beginText();
					cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 1);
					cs.setTextMatrix(new Matrix(size, 0, 0, size, 72 / scale, (700 - i * 13.44f) / scale));
					cs.showText(LINES[i]);
					cs.endText();
				}
				cs.restoreGraphicsState();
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
	public void quartzScaledLinesAreReadOneByOneAtTheirDrawnSize() throws Exception {
		Path dir = Files.createTempDirectory("scaledtext");
		try {
			PdfLayout quartz = PdfLayoutExtractor.extract(pdf(dir, "quartz.pdf", 0.24f));
			PdfLayout plain = PdfLayoutExtractor.extract(pdf(dir, "plain.pdf", 1f));
			assertEquals(java.util.Arrays.asList(LINES), texts(plain));
			assertEquals(texts(plain), texts(quartz));
			for (int i = 0; i < LINES.length; i++) {
				assertEquals(plain.lines.get(i).y, quartz.lines.get(i).y, 0.01);
				assertEquals(11.04, quartz.lines.get(i).size, 0.01);
				assertEquals(plain.lines.get(i).size, quartz.lines.get(i).size, 0.01);
			}
		} finally {
			try (java.util.stream.Stream<Path> s = Files.walk(dir)) {
				s.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
			}
		}
	}
}
