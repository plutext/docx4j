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
package org.docx4j.convert.out.fo;

import org.docx4j.convert.out.DeviceResolution;
import org.docx4j.convert.out.FOSettings;
import org.docx4j.convert.out.common.RendererHints;
import org.docx4j.convert.out.fo.comments.CommentMarkup;
import org.docx4j.convert.out.fo.comments.MarkupGeometry;
import org.docx4j.fonts.WordLineMetrics;

/**
 * The grid a tab leader's characters step on, said to the renderer as {@code docx4j:leader-grid} on the FO's root
 * (fork fop/CR-089, its capability {@code leader-grid}).
 *
 * <p>Word for Windows draws a leader's character at its size to the nearest dot of the device and steps it by its
 * advance there, to the nearest dot (a half up), the run opening on a whole multiple of the step from the page's
 * left edge; Word for Mac steps the advance at the stated size on no grid.  Measured (round dpiaudit, da02: a dot
 * leader to a right tab), the pitch on a 300 dpi printer, a 600 dpi one and Word for Mac: Times New Roman 11 2.88 /
 * 2.76 / 2.750 and 12 3.12 / 3.00 / 3.000; Aptos 10 2.88 / 2.88 / 2.857, 11 3.12 / 3.12 / 3.142, 12 3.36 / 3.48 /
 * 3.427.  Without the attribute the renderer steps the stated size's advance on a 1/300 inch grid (Times New Roman
 * 11: 2.64).</p>
 *
 * <p>So: under the Windows target the device's dot ({@link DeviceResolution}: 0.24pt unless
 * {@code docx4j.convert.out.fo.deviceResolution} says otherwise, 0.12pt at 600), whether or not that property is
 * set - where a leader's dots fall is layout, and 300 is what Word's reference PDFs are; under the Mac target
 * {@code none}.  On a renderer without the capability nothing is written.</p>
 *
 * @since 17.3.9
 */
public final class LeaderGrid {

	private static final String WORD_LAYOUT_NS = org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.WORD_LAYOUT_NAMESPACE;

	private LeaderGrid() {
	}

	/** The attribute's value for this conversion, or null where the renderer does not read it. */
	public static String value(FOSettings settings) {
		if (!RendererHints.has(FopCapabilities.Capability.LEADER_GRID.key())) return null;
		if (CommentMarkup.target(settings) == MarkupGeometry.Target.MAC) return "none";
		return WordLineMetrics.format(DeviceResolution.gridPt());
	}

	/** The FO with {@code docx4j:leader-grid} on its root where the renderer reads it; else as it was. */
	public static String apply(String fo, FOSettings settings) {
		String value = fo == null ? null : value(settings);
		if (value == null) return fo;
		int root = fo.indexOf("<fo:root");
		if (root < 0) root = fo.indexOf("<root");
		if (root < 0) return fo;
		int end = fo.indexOf('>', root);
		if (end < 0) return fo;
		String tag = fo.substring(root, end);
		if (tag.contains("docx4j:leader-grid=")) return fo;
		int at = tag.endsWith("/") ? end - 1 : end;
		String add = (tag.contains("xmlns:docx4j=") ? "" : " xmlns:docx4j=\"" + WORD_LAYOUT_NS + "\"")
				+ " docx4j:leader-grid=\"" + value + "\"";
		return fo.substring(0, at) + add + fo.substring(at);
	}
}
