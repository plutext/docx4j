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

    Translated into Java from ChristopherVR/ooxml (https://github.com/ChristopherVR/ooxml),
    src/core/diagram/engine/engine-context.ts at commit 9ff78cf6a7c65dbeabb84a89a1099af4258decc7,
    Copyright 2025-present pptx-viewer contributors, licensed under the Apache License,
    Version 2.0. Changed by Plutext: the context is a field of the tree's root.

 */
package org.docx4j.chart.render.smartart.layout;

/**
 * What a layout needs to size by text: the text a node shows and how to measure it. Only the
 * text-driven sizing (FontSearch, TextGrow) reads it; a tree laid out without one isn't sized by
 * its text.
 */
final class LayoutContext {

	final SmartArtLayout.TextMeasure measure;
	/** Running font searches, nested (only the outermost searches). */
	int searchDepth;

	LayoutContext(SmartArtLayout.TextMeasure measure) {
		this.measure = measure;
	}

	/** The text {@code node} shows, or null. */
	NodeText textOf(LayoutNode node) {
		return NodeText.of(node, MoveWithMerge.sources(node), node);
	}

	static LayoutContext of(LayoutNode node) {
		return node.root().context;
	}
}
