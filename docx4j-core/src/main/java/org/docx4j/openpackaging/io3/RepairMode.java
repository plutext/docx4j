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
package org.docx4j.openpackaging.io3;

import org.docx4j.Docx4jProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a load does with a package Word opens only after its repair prompt (CR-075 section 4; the repair
 * policy's P4, the WD's {@code repair: word} when an engine builds it).
 *
 * <ul>
 * <li>{@link #NONE} (the default): such a package is refused, naming what is wrong.</li>
 * <li>{@link #WORD}: Word's prompt answered in advance. The package reads as Word's repair gives it, and
 * what was repaired is recorded ({@link org.docx4j.openpackaging.packages.OpcPackage#getLoadFindings()}).
 * See below for bound content controls.</li>
 * <li>{@link #ALL}: as {@link #WORD}, and docx4j's own repairs too, of shapes Word won't open (the WD's
 * {@code repair: all}, REQ-207). A file docx4j has no repair for is still refused.</li>
 * </ul>
 *
 * <p>docx4j's own repairs, each recorded as its load finding, which the text model raises as a warning:
 * <ul>
 * <li>An {@code External} {@code officeDocument} relationship beside an internal one, which Word refuses even
 * through its repair: the internal target is read, the {@code External} relationship dropped, so a save writes
 * none, and its URL never fetched; {@code package.external_main_part}, selector the part read, detail the URL
 * as written.</li>
 * </ul>
 *
 * <p>A content control linked to one value but round more than one value's place (a table row, several cells, a larger
 * table, a cell holding a table, other controls) is one Word reads only through a repair, which writes the value and deletes
 * the rest (since 17.3.10; CR-072, CR-106):
 * <ul>
 * <li>Under {@link #NONE} the control and its content are read, and left by binding, as they are.</li>
 * <li>Under {@link #WORD} it is read, and bound by {@code Docx4J.bind}, as Word's repair leaves it; and <b>a save writes that
 * repair</b>, the value included, so the other content is gone from the saved file.</li>
 * <li>Under {@link #ALL} it is read, and left by binding, as under {@link #NONE}; and <b>a save takes the link to the data and the
 * control's type off</b>, and keeps all its content. The control is then an ordinary one, which can't be filled from the data
 * again.</li>
 * </ul>
 * Word opens a file saved so without asking. The save does this only where the caller gave the mode when opening the file, with
 * {@link LoadOptions} or {@code Load3}: not where the mode is the property's, nor where {@code setRepairMode} was called on the
 * package afterwards. It changes the package in memory too, says in the log what it changed, and never touches the file that was
 * opened. If the package is signed, its signatures no longer verify. Under {@link #WORD} a control whose content Word's repair would keep
 * is saved as it came (its text is the value already, or it shows its placeholder for an empty value), and Word will still ask; so is one of
 * several paragraphs, in both modes.
 *
 * @since 17.3.6 (CR-075 phase 1; {@link #ALL} CR-075 phase 5)
 */
public enum RepairMode {

	NONE,

	WORD,

	/** @since 17.3.6 (CR-075 phase 5) */
	ALL;

	/** Whether a load follows Word's repairs: {@link #WORD}, and {@link #ALL}, which includes them. */
	public boolean followsWord() {
		return this != NONE;
	}

	/** Whether a load makes docx4j's own repairs too: {@link #ALL}. */
	public boolean makesOwnRepairs() {
		return this == ALL;
	}

	private static final Logger log = LoggerFactory.getLogger(RepairMode.class);

	/** The property: {@code none} (the default), {@code word} or {@code all}. */
	public static final String PROPERTY = "docx4j.openpackaging.load.repair";

	private static volatile String warnedAbout;

	/** The mode a value names ({@code none}, {@code word}, {@code all}; case-insensitive, trimmed), or null for any other value. */
	public static RepairMode parse(String value) {
		if (value == null) return null;
		String v = value.trim();
		if (v.equalsIgnoreCase("none")) return NONE;
		if (v.equalsIgnoreCase("word")) return WORD;
		if (v.equalsIgnoreCase("all")) return ALL;
		return null;
	}

	/** The mode {@value #PROPERTY} names; {@link #NONE} where it is unset or names neither mode (logged once). */
	public static RepairMode fromProperty() {
		String value = Docx4jProperties.getProperty(PROPERTY);
		if (value == null || value.trim().isEmpty()) return NONE;
		RepairMode mode = parse(value);
		if (mode == null) {
			if (!value.equals(warnedAbout)) {
				warnedAbout = value;
				log.warn(PROPERTY + "=" + value + " names none of 'none', 'word' and 'all'; using none");
			}
			return NONE;
		}
		return mode;
	}
}
