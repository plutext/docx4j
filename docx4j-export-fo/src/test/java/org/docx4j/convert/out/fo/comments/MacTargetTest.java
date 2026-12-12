/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 */
package org.docx4j.convert.out.fo.comments;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import javax.xml.datatype.DatatypeFactory;

import org.docx4j.convert.out.fo.comments.BalloonOverlays.Decor;
import org.docx4j.convert.out.fo.comments.MarkupGeometry.Target;
import org.junit.Test;

/**
 * The {@code mac} target's drawing and appended pages (docx4j CR-100 phase 5, &#xa7;3.8): the constants read off Word
 * for Mac 16.115.3's PDFs of the 54 probes and the comment-appendix probes.
 */
public class MacTargetTest {

	private static final double U = 0.24;

	@Test
	public void decorByTarget() {
		assertTrue(Decor.of(Target.MAC).mac);
		Decor m = Decor.MAC, w = Decor.WINDOWS;
		// corners 25 units, stroke 2, connector 1 dashed 3 on 3 off (live-text)
		assertEquals(6.00, m.radius, 1e-9);
		assertEquals(0.48, m.stroke, 1e-9);
		assertEquals(0.24, m.connector, 1e-9);
		assertEquals(0.72, m.dash, 1e-9);
		// the box 24.00 to 257.04 into the pane; Windows' 24.04 to 256.94
		assertEquals(24.00, m.boxLeft, 1e-9);
		assertEquals(257.04, m.boxRight, 1e-9);
		assertEquals(BalloonOverlays.BOX_LEFT, w.boxLeft, 0);
		// the foot 4.50 below the lines, where Windows' is 4.03
		assertEquals(4.50, BalloonOverlays.PITCH_PAD - 1.12 / 0.76 + m.footExtra, 1e-9);
		assertEquals(0, w.footExtra, 0);
		assertEquals("Times New Roman", m.labelFallback);
		assertEquals("Segoe UI", w.labelFallback);
	}

	@Test
	public void theMacSnapsToItsGrid() {
		assertEquals(474 * U, Decor.MAC.snap(113.73), 1e-9);
		assertEquals(113.73, Decor.WINDOWS.snap(113.73), 0);
	}

	/** The Mac's "[": the bar half a unit outside the range, its serifs a unit in, one down at the foot, two at the head. */
	@Test
	public void macBracket() {
		String open = Decor.MAC.bracket(100, 50, 10, true, "#498205");
		assertTrue(open, open.startsWith("<polyline points=\"100.12,50.12 99.88,50.6 99.88,59.88 100.12,60.12\""));
		String close = Decor.MAC.bracket(200, 50, 10, false, "#498205");
		assertTrue(close, close.startsWith("<polyline points=\"200.12,50.12 200.36,50.6 200.36,59.88 200.12,60.12\""));
	}

	/** The Mac places as Windows does at Letter's k, whatever its own, and draws a balloon's text to the paper's foot. */
	@Test
	public void macPlacementGeometry() {
		BalloonPlacement.Geometry g = BalloonPlacement.Geometry.mac(792, 72, 72, 224 / 300.0, 99.84, 1.12 / 0.76);
		assertEquals(1.12 / 0.76, g.gap, 1e-12);
		assertEquals(g.paperBottom, g.paneBottom, 0);
		assertEquals((792 - 99.84) / (224 / 300.0), g.paperBottom, 1e-9);
	}

	/** The appended pages' date: the stored fields, no time-zone conversion, the seconds 00 (run 7's dates probe). */
	@Test
	public void appendixDate() throws Exception {
		DatatypeFactory f = DatatypeFactory.newInstance();
		String p = MacAppendix.DEFAULT_DATE;
		assertEquals("04/03/2026 14:05:00", MacAppendix.date(f.newXMLGregorianCalendar("2026-03-04T14:05:09Z"), p));
		assertEquals("31/12/2026 23:59:00", MacAppendix.date(f.newXMLGregorianCalendar("2026-12-31T23:59:59Z"), p));
		assertEquals("11/12/2026 10:15:00", MacAppendix.date(f.newXMLGregorianCalendar("2026-12-11T10:15:00"), p));
		assertEquals("11/12/2026 00:00:00", MacAppendix.date(f.newXMLGregorianCalendar("2026-12-11T00:00:00.123Z"), p));
		assertEquals("", MacAppendix.date(null, p));
		assertEquals("2026-12-11 10:15", MacAppendix.date(f.newXMLGregorianCalendar("2026-12-11T10:15:00"), "yyyy-MM-dd HH:mm"));
		// sizes on Word's 1/300in grid: 9pt 9.12, 10pt 10.08, 4.5pt 4.56
		assertEquals(9.12, MacAppendix.snap(9), 1e-9);
		assertEquals(10.08, MacAppendix.snap(10), 1e-9);
		assertEquals(4.56, MacAppendix.snap(4.5), 1e-9);
	}
}
