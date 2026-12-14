/*
 * Copyright 2026, Plutext Pty Ltd.
 *
 * This file is part of docx4j.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.docx4j.convert.out;

import org.docx4j.Docx4jProperties;

/**
 * The resolution of the device Word is taken to draw on, {@code docx4j.convert.out.fo.deviceResolution}, in dots an
 * inch: what docx4j puts on a device grid for PDF output follows it.
 *
 * <p>Word for Windows draws a page in the dots of its default printer, and part of what it draws follows that
 * printer's resolution.  Measured (round dpiaudit, {@code docx4j-layout-fidelity/tools/word_dpi_audit_probes.py},
 * 2026-12-14: the same five documents on the 300 dpi FX DocuPrint C2255, on the 600 dpi Microsoft Print to PDF, and
 * on Word for Mac):</p>
 * <ul>
 * <li><b>the size text is drawn at</b> is the stated size to the nearest dot: 10pt is 10.08 at 300 dpi and 9.96 at
 * 600, 8 is 7.92 and 8.04, 9 is 9.12 and 9.00, 14 is 13.92 and 14.04, 16 is 16.08 and 15.96; Word for Mac as
 * 300;</li>
 * <li><b>a border's ink</b> is its width cut down to whole dots: {@code w:sz} 24 (3pt) is 2.88 at 300 dpi and 3.00
 * at 600; Word for Mac as 300.  What follows a border is placed by its exact width at any resolution;</li>
 * <li><b>a dot leader's pitch</b> is the dot's advance at the drawn size, to the nearest dot: Times New Roman 11 is
 * 2.881 at 300 dpi and 2.761 at 600; Word for Mac puts it on no grid (2.750);</li>
 * <li><b>where a line is drawn</b> is on the device's dots, so the distance between two baselines is a whole number
 * of them (8.40 then 8.64 for 7pt Aptos at 300 dpi, 8.52 and 8.52 at 600) - but <b>a line's height is not
 * rounded</b>: down a page of fifty lines in ten sizes Word's paragraphs stay within a dot of where the exact line
 * heights put them, on both printers and on the Mac, and are up to 1.0pt from where heights rounded to the dot would
 * (nearest; 5 to 6pt if rounded up or down).  The layout does not follow the printer; the painting does;</li>
 * <li><b>a table cell's margins</b> do not follow the printer.</li>
 * </ul>
 *
 * <p><b>300 is the default</b>: the printer Word's reference PDFs for docx4j's layout rules were made on.  Most
 * Windows machines draw at 600 (Microsoft Print to PDF does), so a caller matching the Word in front of them sets
 * 600.  Under the Mac target ({@code docx4j.convert.out.fo.target=mac}) the grid is Word for Mac's own, 300,
 * whatever this says.</p>
 *
 * <p>What follows it: the page's paint grid, where the FO renderer has one (text sizes, baselines, rules' and fills'
 * edges and the ink of borders; under the Windows target it is asked for only where this property is set, under the
 * Mac target always), the dots a tab leader steps on (always, where the renderer reads it:
 * {@code docx4j:leader-grid}), the size a numbering leader's label is written at, and
 * {@link org.docx4j.UnitsOfMeasurement#eighthsToGridPt(int)}.  Not line heights
 * ({@link org.docx4j.fonts.WordLineMetrics}), which Word does not round.</p>
 *
 * @since 17.3.9
 */
public final class DeviceResolution {

	private DeviceResolution() {
	}

	/** The docx4j property (and system property): dots an inch, 300 where unset. */
	public static final String PROPERTY = "docx4j.convert.out.fo.deviceResolution";

	/** The resolution of the printer Word's reference PDFs were made on, and Word for Mac's own. */
	public static final int DEFAULT_DPI = 300;

	private static final int MIN_DPI = 72, MAX_DPI = 2400;

	/** Whether the property is set to a usable value: a caller has said which device. */
	public static boolean isSet() {
		return stated() > 0;
	}

	/** The resolution in dots an inch: the property's value, or 300 where it is unset or unusable. */
	public static int dpi() {
		int stated = stated();
		return stated > 0 ? stated : DEFAULT_DPI;
	}

	/** One dot, in points: 0.24 at 300 dpi, 0.12 at 600. */
	public static double gridPt() {
		return gridPt(dpi());
	}

	/** One dot of a device of this resolution, in points. */
	public static double gridPt(int dpi) {
		return 72.0 / dpi;
	}

	/** A length to the nearest dot of a device of this resolution (a half goes up), as Word sizes what it draws;
	 *  the length itself where that would be nothing. */
	public static double nearestDot(double pt, int dpi) {
		if (pt <= 0) return pt;
		long dots = (long) Math.floor(pt * dpi / 72.0 + 0.5 + 1e-9);
		return dots > 0 ? dots * 72.0 / dpi : pt;
	}

	/** A length cut down to whole dots of a device of this resolution, as Word inks a border. */
	public static double wholeDots(double pt, int dpi) {
		if (pt <= 0) return 0;
		return Math.floor(pt * dpi / 72.0 + 1e-9) * 72.0 / dpi;
	}

	private static int stated() {
		String v = System.getProperty(PROPERTY);
		if (v == null) v = Docx4jProperties.getProperty(PROPERTY);
		if (v == null || v.trim().isEmpty()) return 0;
		try {
			int dpi = Integer.parseInt(v.trim());
			return dpi >= MIN_DPI && dpi <= MAX_DPI ? dpi : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}
}
