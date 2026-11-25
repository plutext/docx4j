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
package org.docx4j.model.diagram;

import java.util.ServiceLoader;

/**
 * Writes what Word saves beside a SmartArt diagram once it has laid it out, for a diagram docx4j made
 * (CR-082 phase 5, D10): its presentation model in its data part, and its drawing cache
 * ({@code dsp:drawing}, a {@code DiagramDrawingPart} named by the data model's {@code dsp:dataModelExt}),
 * so that a reader that draws only the cache (LibreOffice, a viewer, an earlier docx4j) draws it too.
 * Word itself lays every diagram out again at open, and doesn't draw a cache it is given.
 *
 * <p>docx4j-chart-render provides it (its SmartArt layout engine), found through
 * {@link ServiceLoader}; {@link DiagramCache#write} finds it, and without it writes nothing and says
 * so.</p>
 *
 * @since 17.3.7
 */
public interface DiagramCacheWriter {

	/**
	 * Writes the diagram's presentation model and drawing cache.
	 *
	 * @param anyLayout whether to write a cache for a layout that isn't one the engine is known to
	 *            reproduce as Word does (phase 4's allow-list), or for a hand-edited diagram on a layout listed
	 *            only for one with no hand edit (CR-082 phase 8); else such a diagram is declined
	 * @param replacePresentation whether presentation points the data model holds (made by docx4j's
	 *            own earlier SmartArt code, {@code CreateDocxWithSmartArt}'s) are replaced; else such a
	 *            data model is declined, its presentation points being Word's or another producer's
	 * @return null where written, else why not
	 */
	String write(DiagramRef ref, boolean anyLayout, boolean replacePresentation);
}
