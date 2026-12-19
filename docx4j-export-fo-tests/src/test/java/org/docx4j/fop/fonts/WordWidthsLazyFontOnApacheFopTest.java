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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.fop.apps.io.InternalResourceResolver;
import org.apache.fop.fonts.EmbedFontInfo;
import org.apache.fop.fonts.FontInfo;
import org.apache.fop.fonts.FontTriplet;
import org.apache.fop.fonts.FontUris;
import org.apache.fop.fonts.Typeface;
import org.junit.Test;

/**
 * docx4j's fonts on Apache FOP, which has no {@code org.apache.fop.fonts.ExactAdvances} (the docx4j FO
 * renderer's interface, from 2.12-docx4j.5).  17.3.9's WordWidthsLazyFont implemented it, so on Apache FOP the
 * class failed to load and every PDF conversion threw NoClassDefFoundError: org/apache/fop/fonts/ExactAdvances.
 *
 * <p>Apache FOP is simulated with a class loader which defines docx4j's font classes itself and has no such
 * interface; the rest of FOP comes from the test's own classpath.  The interface is named by string throughout,
 * so this compiles against either FOP.</p>
 */
public class WordWidthsLazyFontOnApacheFopTest {

	private static final String EXACT_ADVANCES = "org.apache.fop.fonts.ExactAdvances";

	private static EmbedFontInfo fontInfo() {
		return new EmbedFontInfo(new FontUris(URI.create("file:/no-such-font.ttf"), null), false, false,
				new ArrayList<FontTriplet>(), null);
	}

	@Test
	public void onApacheFopTheFontLoadsWithoutExactAdvances() throws Exception {
		ClassLoader apacheFop = new WithoutExactAdvances(getClass().getClassLoader());

		// 17.3.9: NoClassDefFoundError here, loading the class
		Class<?> font = Class.forName(WordWidthsLazyFont.class.getName(), true, apacheFop);
		assertSame(apacheFop, font.getClassLoader());

		Object made = font.getMethod("create", EmbedFontInfo.class, InternalResourceResolver.class, boolean.class)
				.invoke(null, fontInfo(), null, false);
		assertEquals(font, made.getClass());
		assertFalse((Boolean) font.getMethod("exactAdvancesFont").invoke(null));
	}

	@Test
	public void onApacheFopTheFontCollectionRegistersAPlainFont() throws Exception {
		ClassLoader apacheFop = new WithoutExactAdvances(getClass().getClassLoader());
		Class<?> collection = Class.forName(WordWidthsFontCollection.class.getName(), true, apacheFop);
		Object fonts = collection.getConstructor(InternalResourceResolver.class, List.class, boolean.class)
				.newInstance(null, Collections.singletonList(fontInfo()), false);

		FontInfo fontInfo = new FontInfo();
		int next = (Integer) collection.getMethod("setup", int.class, FontInfo.class).invoke(fonts, 1, fontInfo);
		assertEquals(2, next);
		Typeface registered = fontInfo.getFonts().get("F1");
		assertNotNull(registered);
		if (WordGlyphWidths.isEnabled()) {
			assertEquals(WordWidthsLazyFont.class.getName(), registered.getClass().getName());
			assertSame(apacheFop, registered.getClass().getClassLoader());
		}
	}

	@Test
	public void onTheDocx4jRendererTheFontGivesExactAdvances() throws Exception {
		Class<?> exactAdvances;
		try {
			exactAdvances = Class.forName(EXACT_ADVANCES);
		} catch (ClassNotFoundException e) {
			exactAdvances = null;
		}
		assumeTrue("the docx4j FO renderer is not on the classpath", exactAdvances != null);

		WordWidthsLazyFont made = WordWidthsLazyFont.create(fontInfo(), null, false);
		assertTrue(WordWidthsLazyFont.exactAdvancesFont());
		assertTrue(exactAdvances.isInstance(made));
		assertEquals(WordWidthsLazyFont.EXACT_ADVANCES_FONT, made.getClass().getName());
		// the interface is on the subclass only, so the base class links on Apache FOP
		assertFalse(exactAdvances.isAssignableFrom(WordWidthsLazyFont.class));
	}

	/**
	 * Defines {@code org.docx4j.fop.fonts.*} itself, from the parent's class files, and has no
	 * {@value #EXACT_ADVANCES}: as on Apache FOP.  Everything else is the parent's.
	 */
	private static final class WithoutExactAdvances extends ClassLoader {

		WithoutExactAdvances(ClassLoader parent) {
			super(parent);
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			if (name.equals(EXACT_ADVANCES)) throw new ClassNotFoundException(name);
			if (!name.startsWith("org.docx4j.fop.fonts.")) return super.loadClass(name, resolve);
			synchronized (getClassLoadingLock(name)) {
				Class<?> c = findLoadedClass(name);
				if (c == null) {
					try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
						if (in == null) throw new ClassNotFoundException(name);
						byte[] b = in.readAllBytes();
						c = defineClass(name, b, 0, b.length);
					} catch (IOException e) {
						throw new ClassNotFoundException(name, e);
					}
				}
				if (resolve) resolveClass(c);
				return c;
			}
		}
	}
}
