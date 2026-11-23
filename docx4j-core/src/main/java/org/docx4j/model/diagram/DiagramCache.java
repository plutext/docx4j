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

import java.util.List;
import java.util.ServiceLoader;
import java.util.stream.Collectors;

import org.docx4j.openpackaging.parts.Part;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A SmartArt diagram docx4j made given the presentation model and drawing cache Word would save, by
 * the {@link DiagramCacheWriter} on the classpath (docx4j-chart-render's; CR-082 phase 5).
 *
 * @since 17.3.7
 */
public final class DiagramCache {

	private DiagramCache() {
	}

	/**
	 * The diagram a {@code wp:inline} or {@code wp:anchor} places, given its presentation model and
	 * drawing cache by the provider, where there is one. A diagram that has a cache already is left as
	 * it is.
	 *
	 * @param host the part whose relationships hold the diagram (a docx's main document part)
	 * @param anyLayout as {@link DiagramCacheWriter#write}
	 * @param replacePresentation as {@link DiagramCacheWriter#write}
	 * @return null where written, else why not (logged at info)
	 */
	public static String write(Part host, Object anchorOrInline, boolean anyLayout, boolean replacePresentation) {
		Logger log = LoggerFactory.getLogger(DiagramCache.class);
		DiagramRef ref = DiagramRef.of(host, anchorOrInline);
		String why;
		if (ref == null) {
			why = "it places no diagram";
		} else if (ref.getMissing() == null) {
			why = "it has a drawing cache already";
		} else if (!DiagramRef.NO_CACHE.equals(ref.getMissing())) {
			why = "its data part " + (DiagramRef.NO_DATA.equals(ref.getMissing()) ? "isn't there" : "names a drawing cache the package lacks");
		} else {
			DiagramCacheWriter writer = provider(log);
			why = writer == null ? "no DiagramCacheWriter (docx4j-chart-render) on the classpath"
					: writer.write(ref, anyLayout, replacePresentation);
		}
		if (why != null) {
			log.info("No drawing cache written for a SmartArt diagram: " + why + " (CR-082 phase 5)");
		}
		return why;
	}

	/** The first provider: the thread's context class loader's, else docx4j-core's; null where there is none. */
	private static DiagramCacheWriter provider(Logger log) {
		try {
			DiagramCacheWriter found = first(ServiceLoader.load(DiagramCacheWriter.class), log);
			return found != null ? found : first(ServiceLoader.load(DiagramCacheWriter.class, DiagramCacheWriter.class.getClassLoader()), log);
		} catch (Throwable t) {
			log.warn("No DiagramCacheWriter: " + t);
			return null;
		}
	}

	private static DiagramCacheWriter first(ServiceLoader<DiagramCacheWriter> loader, Logger log) {
		List<ServiceLoader.Provider<DiagramCacheWriter>> providers = loader.stream().collect(Collectors.toList());
		if (providers.isEmpty()) return null;
		if (providers.size() > 1) {
			log.warn("More than one DiagramCacheWriter on the classpath: "
					+ providers.stream().map(p -> p.type().getName()).collect(Collectors.joining(", ")) + "; using the first");
		}
		return providers.get(0).get();
	}
}
