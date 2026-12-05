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

/**
 * Which Word's Compare a {@link Differencer} writes its redline as (CR-096 phase 7, D9 and D10).  Word for Windows
 * and Word for Mac pair the same paragraphs by the same measure and split words alike, but write some things
 * differently; each rule is one measured in that Word's redlines of purpose-built pairs.
 * <p>
 * Set on a Differencer ({@link Differencer#setCompareTarget}), or for all of them by docx4j.properties'
 * {@code docx4j.diff.target} ({@code windows}, the default, or {@code mac}).
 *
 * @since 17.3.8
 */
public enum CompareTarget {

	/** Word for Windows (Word 365), the default: what is deleted is written before what replaces it */
	WINDOWS,

	/**
	 * Word for Mac (16.115).  To what was measured (CR-096 sections 3.7 and 3.18), its redline of a pair is for the
	 * most part Word for Windows' redline of the pair the other way round, read backwards: an insertion is written
	 * before the deletion it replaces, at every level (words, whole paragraphs, a paragraph mark against the text
	 * beside it); where two equal things swap, the newer document's first stays in place; and an empty paragraph given
	 * text keeps its mark, as on Windows a paragraph emptied does.  Beside that, rules of Mac's own: which text is a
	 * move ({@code MoveMarkup}).
	 * <p>
	 * Accepting all of the redline's changes gives the newer document and rejecting them the older, as under
	 * {@link #WINDOWS}.  Where Word for Mac's own redline doesn't, docx4j's form is kept, not Mac's (D13, D14):
	 * content controls (each Word loses one on one side), and the cells of a column inserted or deleted, which Mac
	 * doesn't mark as cells, so that its rejected or accepted table keeps them, emptied.
	 */
	MAC
}
