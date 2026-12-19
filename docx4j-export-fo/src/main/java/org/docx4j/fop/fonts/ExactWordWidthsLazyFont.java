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
package org.docx4j.fop.fonts;

import org.apache.fop.apps.io.InternalResourceResolver;
import org.apache.fop.fonts.EmbedFontInfo;

/**
 * A {@link WordWidthsLazyFont} that offers the docx4j FO renderer its glyphs' exact advances through the
 * renderer's {@code org.apache.fop.fonts.ExactAdvances} (fork capability {@code exact-advances}, fop/CR-090),
 * by {@link WordWidthsLazyFont#getExactWidth}.
 *
 * <p>Apache FOP has no such interface, so this class can be neither compiled nor loaded against it: the
 * apache-fop profile leaves it out of the build, and {@link WordWidthsLazyFont#create} loads it by name, only
 * where it links.  Nothing else names it.</p>
 *
 * @since 17.3.10
 */
public class ExactWordWidthsLazyFont extends WordWidthsLazyFont implements org.apache.fop.fonts.ExactAdvances {

	public ExactWordWidthsLazyFont(EmbedFontInfo fontInfo, InternalResourceResolver resourceResolver,
			boolean useComplexScripts) {
		super(fontInfo, resourceResolver, useComplexScripts);
	}

}
