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

import java.util.function.Supplier;

import org.docx4j.fonts.Mapper;
import org.docx4j.fonts.PhysicalFont;
import org.docx4j.fonts.PhysicalFonts;

/**
 * The font behind a font-family the FO names, for the steps of a PDF conversion that have
 * the name and nothing else: the passes over the finished FO ({@link WordLayoutFixups}),
 * measuring done while it is written (TableWriter, XsltFOFunctions), and the renderer's
 * Word line (WordLayoutCustomizer).
 *
 * <p>A font embedded in the document lives on the document's {@link Mapper}, and is
 * deliberately never in {@link PhysicalFonts}, which every document shares. Until 17.3.9
 * these steps looked a family up in PhysicalFonts alone, so a font the document embeds and
 * the machine has not installed could not be measured. Each step then fell back:
 * <ul>
 * <li>a drop cap stayed in the flow, on a line of its own (issue 709: a document embedding
 *     Arial, converted where Arial is not installed);</li>
 * <li>a paragraph got no line-box hints from Word's line rule;</li>
 * <li>a table column was sized without its text.</li>
 * </ul>
 * Each step now looks the name up as RunFontSelector has since 17.2.0
 * ({@link Mapper#physicalFontNamed}): the document's mappings and embedded faces first, then
 * the installed fonts.</p>
 *
 * <p>The mapper is the one for the conversion running on this thread. AbstractFOExporter
 * binds it for the whole export, from writing the FO to rendering it. Outside an export (a
 * caller running WordLayoutFixups itself) there is none, and the lookup is PhysicalFonts',
 * as before.</p>
 *
 * @since 17.3.9
 */
public final class ConversionFonts {

	private ConversionFonts() {
	}

	private static final ThreadLocal<Supplier<Mapper>> CURRENT = new ThreadLocal<>();

	/**
	 * The font of this physical name (with or without the FO layer's twin suffixes): the
	 * document's own where the conversion running on this thread has a document, else the
	 * installed font.
	 *
	 * @param family a font-family the FO names; null is tolerated
	 * @return the font, or null where neither the document nor the machine has one of that name
	 */
	public static PhysicalFont physicalFontNamed(String family) {
		if (family == null) return null;
		Supplier<Mapper> s = CURRENT.get();
		Mapper mapper = s == null ? null : s.get();
		return mapper == null ? PhysicalFonts.get(family) : mapper.physicalFontNamed(family);
	}

	/**
	 * As {@link #physicalFontNamed(String)}, through the given mapper where there is one.
	 *
	 * @param mapper the document's mapper, or null for the one bound to this thread
	 */
	public static PhysicalFont physicalFontNamed(String family, Mapper mapper) {
		if (family == null) return null;
		return mapper == null ? physicalFontNamed(family) : mapper.physicalFontNamed(family);
	}

	/**
	 * For an exporter: lookups on this thread use this mapper until the binding closes. The
	 * supplier is read only when a lookup is made, so binding the mapper populates nothing.
	 *
	 * @param mapper the document's mapper, or null for none (the installed fonts alone)
	 */
	static Binding bind(Supplier<Mapper> mapper) {
		Binding b = new Binding(CURRENT.get());
		if (mapper == null) CURRENT.remove();
		else CURRENT.set(mapper);
		return b;
	}

	/** The binding of a document's mapper to the thread converting it; closing it restores the one before. */
	static final class Binding implements AutoCloseable {
		private final Supplier<Mapper> previous;

		private Binding(Supplier<Mapper> previous) {
			this.previous = previous;
		}

		@Override
		public void close() {
			if (previous == null) CURRENT.remove();
			else CURRENT.set(previous);
		}
	}
}
