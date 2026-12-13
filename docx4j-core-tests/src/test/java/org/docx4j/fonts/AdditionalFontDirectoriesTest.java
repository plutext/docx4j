/*
 *  Copyright 2026, Plutext Pty Ltd.
 *
 *  This file is part of docx4j.
 *
 *  docx4j is licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.docx4j.fonts;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.docx4j.Docx4jProperties;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * docx4j.fonts.PhysicalFonts.additionalDirectories (17.3.9): a directory it names is searched for fonts after the
 * platform's own, such as Word for Mac's DFonts; unset, nothing beyond the platform's directories is found.
 */
public class AdditionalFontDirectoriesTest {

	private static final String FAMILY = "Inspect Probe Word";

	@Rule
	public TemporaryFolder tmp = new TemporaryFolder();

	@After
	public void unset() {
		Docx4jProperties.getProperties().remove(PhysicalFonts.ADDITIONAL_DIRECTORIES);
	}

	private File dirWithTheProbeFont() throws Exception {
		File dir = tmp.newFolder("DFonts");
		try (InputStream is = getClass().getClassLoader()
				.getResourceAsStream("text-extraction/support/inspect-fonts/inspect-probe-word.ttf")) {
			Files.copy(is, new File(dir, "inspect-probe-word.ttf").toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		return dir;
	}

	@Test
	public void aNamedDirectoryIsSearched() throws Exception {
		File dir = dirWithTheProbeFont();
		PhysicalFonts.getPhysicalFonts().remove(FAMILY.toLowerCase());
		Docx4jProperties.setProperty(PhysicalFonts.ADDITIONAL_DIRECTORIES,
				new File(tmp.getRoot(), "missing").getPath() + File.pathSeparator + dir.getPath());
		PhysicalFonts.discoverPhysicalFonts();
		assertNotNull("the font in the named directory is discovered (a missing one skipped)", PhysicalFonts.get(FAMILY));
	}

	@Test
	public void offByDefault() throws Exception {
		dirWithTheProbeFont();
		PhysicalFonts.getPhysicalFonts().remove(FAMILY.toLowerCase());
		PhysicalFonts.discoverPhysicalFonts();
		assertNull("unset, only the platform's directories are searched", PhysicalFonts.get(FAMILY));
	}
}
