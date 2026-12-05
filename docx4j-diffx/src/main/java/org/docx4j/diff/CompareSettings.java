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

/**
 * What one comparison is set to do, as far as docx4j follows the settings of Word's Compare dialog (Review &gt;
 * Compare &gt; More; {@code Application.CompareDocuments}' parameters).  Immutable, and handed down the comparison
 * (on its {@link LegacyDiffOutput}): nothing of one comparison is kept where another, on another thread, could see it.
 * <p>
 * Now: Moves ({@code CompareMoves}, CR-096 phase 6).  Word's documented default is on, and so is docx4j's.
 *
 * @since 17.3.8
 */
final class CompareSettings {

	/** The docx4j.properties key for {@link #moves}; default true */
	static final String COMPARE_MOVES = "docx4j.diff.compareMoves";

	/**
	 * Whether text deleted in one place and inserted in another is written as a move (w:moveFrom, w:moveTo and their
	 * ranges), as Word's Compare writes it with Moves on.  False: a deletion and an insertion, as docx4j wrote until
	 * 17.3.8 and as Word writes with Moves off; the alignment of a container's paragraphs is then also as it was.
	 */
	final boolean moves;

	CompareSettings(boolean moves) {
		this.moves = moves;
	}

	/** The settings docx4j.properties gives, where it gives any; else the defaults */
	static CompareSettings fromProperties() {
		return new CompareSettings(Docx4jProperties.getProperty(COMPARE_MOVES, true));
	}

	CompareSettings withMoves(boolean on) {
		return new CompareSettings(on);
	}
}
