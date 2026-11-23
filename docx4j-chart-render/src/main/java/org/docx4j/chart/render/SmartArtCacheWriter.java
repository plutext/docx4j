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
package org.docx4j.chart.render;

import org.docx4j.chart.render.api.SmartArt;
import org.docx4j.model.diagram.DiagramCacheWriter;
import org.docx4j.model.diagram.DiagramRef;

/**
 * docx4j-core's {@link DiagramCacheWriter}: a SmartArt diagram docx4j made given the presentation
 * model and drawing cache Word would save, by the layout engine ({@link SmartArt#writeCache}; CR-082
 * phase 5).
 */
public final class SmartArtCacheWriter implements DiagramCacheWriter {

	@Override
	public String write(DiagramRef ref, boolean anyLayout, boolean replacePresentation) {
		return SmartArt.writeCache(ref, anyLayout, replacePresentation);
	}
}
