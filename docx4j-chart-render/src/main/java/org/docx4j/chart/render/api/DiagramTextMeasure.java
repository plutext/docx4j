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
package org.docx4j.chart.render.api;

import org.docx4j.chart.render.smartart.layout.SmartArtLayout;
import org.docx4j.dml.CTTextBody;
import org.docx4j.model.chart.ChartFonts;
import org.docx4j.model.color.ThemeColors;

/**
 * A SmartArt layout's text measured as a diagram's text is drawn ({@link TextBody}), in the
 * host's theme fonts (CR-082 phase 4).
 */
final class DiagramTextMeasure implements SmartArtLayout.TextMeasure {

	private final ChartFonts fonts;
	private final ThemeColors theme;

	private DiagramTextMeasure(ChartFonts fonts, ThemeColors theme) {
		this.fonts = fonts;
		this.theme = theme;
	}

	/** Measured as Word measures a diagram's text: kerned by the face's legacy kern table where its file has one (CR-082) */
	static SmartArtLayout.TextMeasure of(ChartFonts fonts, ThemeColors theme) {
		return new DiagramTextMeasure(fonts == null ? null : fonts.withFontKernTables(), theme);
	}

	@Override
	public double[] measure(CTTextBody body, double w, double h) {
		return TextBody.measure(body, null, fonts, theme, w, h);
	}
}
