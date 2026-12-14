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

import org.docx4j.Docx4jProperties;
import org.docx4j.convert.out.common.RendererHints;

/**
 * Word's underline and strikethrough rules, asked of the renderer (fork fop/CR-088, capability
 * {@code decoration-rules}; docx4j CR-100 phase 7).
 *
 * <p>Word draws an underline with its top at the font's underline position (the post table's) and a strikethrough
 * at the font's strikeout position (OS/2's), each as thick as the font says. Measured on Word for Windows
 * 16.0.20326.20440 in 12pt Liberation Serif (bridge round gold-n11's marks probe): an insertion's underline from
 * 0.72pt under the baseline and a deletion's strike from 2.40 above it, each 0.48 thick, where FOP's own rules were
 * 0.3pt thick and higher. With {@code docx4j:decoration-rules="font"} on the FO's root the renderer draws them so;
 * with {@code docx4j:text-decoration-style="double"} on an inline it draws two (a {@code w:dstrike} run's, a
 * double underline's, and so moved text's where tracked changes are drawn by author:
 * {@code org.docx4j.model.properties.run.TextDecoration} writes that one).</p>
 *
 * <p>{@code docx4j.convert.out.fo.decorationRules}: {@code font} (the default) or {@code renderer}, the renderer's
 * own rules as before. On a renderer without the capability nothing is written.</p>
 *
 * @since 17.3.9
 */
public final class DecorationRules {

	/** {@code font} (the default) or {@code renderer}. */
	public static final String PROPERTY = "docx4j.convert.out.fo.decorationRules";

	private static final String WORD_LAYOUT_NS = org.docx4j.convert.out.fo.renderers.FopFactoryCustomizer.WORD_LAYOUT_NAMESPACE;

	private DecorationRules() {
	}

	/** Whether this conversion asks the renderer for the font's rules: it can draw them, and the property says so. */
	public static boolean fromFont() {
		if (!RendererHints.has(FopCapabilities.Capability.DECORATION_RULES.key())) return false;
		return !"renderer".equalsIgnoreCase(Docx4jProperties.getProperty(PROPERTY, "font").trim());
	}

	/** The FO with {@code docx4j:decoration-rules="font"} on its root where {@link #fromFont}; else as it was. */
	public static String apply(String fo) {
		if (fo == null || !fromFont()) return fo;
		int root = fo.indexOf("<fo:root");
		if (root < 0) root = fo.indexOf("<root");
		if (root < 0) return fo;
		int end = fo.indexOf('>', root);
		if (end < 0) return fo;
		String tag = fo.substring(root, end);
		if (tag.contains("docx4j:decoration-rules=")) return fo;
		int at = tag.endsWith("/") ? end - 1 : end;
		String add = (tag.contains("xmlns:docx4j=") ? "" : " xmlns:docx4j=\"" + WORD_LAYOUT_NS + "\"")
				+ " docx4j:decoration-rules=\"font\"";
		return fo.substring(0, at) + add + fo.substring(at);
	}
}
