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


package org.docx4j.diff;

import org.docx4j.Docx4jProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What one comparison is set to do, as far as docx4j follows the settings of Word's Compare dialog (Review &gt;
 * Compare &gt; More; {@code Application.CompareDocuments}' parameters), and which Word it follows.  Immutable, and
 * handed down the comparison (on its {@link LegacyDiffOutput}, and as an argument through the static plan code of
 * {@link Docx4jDriver}): nothing of one comparison is kept where another, on another thread, could see it.
 * <p>
 * Now: Moves ({@code CompareMoves}, CR-096 phase 6; Word's documented default is on, and so is docx4j's); the
 * target ({@link CompareTarget}, CR-096 phase 7; Word for Windows unless set); and which of two equal words is kept
 * ({@link #tiesLate}), a rule both targets share.
 *
 * @since 17.3.8
 */
final class CompareSettings {

	private static final Logger log = LoggerFactory.getLogger(CompareSettings.class);

	/** The docx4j.properties key for {@link #moves}; default true */
	static final String COMPARE_MOVES = "docx4j.diff.compareMoves";

	/** The docx4j.properties key for {@link #target}: {@code windows} (the default) or {@code mac} */
	static final String TARGET = "docx4j.diff.target";

	/**
	 * Whether text deleted in one place and inserted in another is written as a move (w:moveFrom, w:moveTo and their
	 * ranges), as Word's Compare writes it with Moves on.  False: a deletion and an insertion, as docx4j wrote until
	 * 17.3.8 and as Word writes with Moves off; the alignment of a container's paragraphs is then also as it was.
	 */
	final boolean moves;

	/** Which Word's redline is written (CR-096 phase 7, D10); never null */
	final CompareTarget target;

	/**
	 * Which of two equal words is kept where either could be: the earlier (true), so that the change goes as late as
	 * it can.  Word's round on ties measured that in two shapes (a doubled word losing its second; the middle of
	 * three replaced, CR-096 section 3.10), and Word for Mac's redline of that round's pair is the same (section
	 * 3.18), so it is true for both targets.  PROVISIONAL in its generality: another shape (a list whose items end
	 * alike) may go the other way; false keeps the later.  ({@code RunBoundaries.tiesLate}, static, until phase 7.)
	 */
	final boolean tiesLate;

	CompareSettings(boolean moves) {
		this(moves, CompareTarget.WINDOWS, true);
	}

	CompareSettings(boolean moves, CompareTarget target, boolean tiesLate) {
		this.moves = moves;
		this.target = target == null ? CompareTarget.WINDOWS : target;
		this.tiesLate = tiesLate;
	}

	/** The settings docx4j.properties gives, where it gives any; else the defaults */
	static CompareSettings fromProperties() {
		return new CompareSettings(Docx4jProperties.getProperty(COMPARE_MOVES, true),
				target(Docx4jProperties.getProperty(TARGET)), true);
	}

	/** The target a property's value names, whatever its case; Word for Windows for none, or for one not known (logged) */
	static CompareTarget target(String value) {
		if (value == null || value.trim().isEmpty()) return CompareTarget.WINDOWS;
		String name = value.trim();
		if ("mac".equalsIgnoreCase(name)) return CompareTarget.MAC;
		if (!"windows".equalsIgnoreCase(name)) {
			log.warn(TARGET + "=" + value + " is neither windows nor mac; comparing as Word for Windows does");
		}
		return CompareTarget.WINDOWS;
	}

	CompareSettings withMoves(boolean on) {
		return new CompareSettings(on, target, tiesLate);
	}

	CompareSettings withTarget(CompareTarget which) {
		return new CompareSettings(moves, which, tiesLate);
	}

	CompareSettings withTiesLate(boolean late) {
		return new CompareSettings(moves, target, late);
	}

	/**
	 * Whether the comparison is made of the two documents swapped and read backwards (CR-096 phase 7): Word for
	 * Mac's redline of a pair is, to what was measured, Word for Windows' redline of the pair the other way round
	 * with every insertion read as a deletion and every deletion as an insertion ({@link CompareTarget#MAC}).
	 */
	boolean mirrored() {
		return target == CompareTarget.MAC;
	}

	/**
	 * Which is written first where content is replaced whole, outside any script (a paragraph's content in parts, a
	 * stretch too large to diff): Word for Windows the deletion, Word for Mac the insertion (CR-096 sections 3.7 and
	 * 3.18).  ({@code EditScript.order}, static, until phase 7.)
	 */
	EditScript.ChangeOrder order() {
		return target == CompareTarget.MAC ? EditScript.ChangeOrder.INSERTION_FIRST : EditScript.ChangeOrder.DELETION_FIRST;
	}
}
