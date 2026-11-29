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
package org.docx4j.model.table;

import org.docx4j.wml.CTTblCellMar;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.TcMar;

/**
 * A table's or a cell's left and right margins as Word 365 reads them ({@code w:tblCellMar}, {@code w:tblPrEx}'s,
 * {@code w:tcMar}): {@code w:start} where it is given, else {@code w:left}; {@code w:end} where it is given, else
 * {@code w:right}.  Measured on round cr089-w2 (CR-089 section 8 U8; 11 probes, each run twice): with both given, in
 * either order, the start or end margin is the one Word lays out (left 280 and start 560 put the text 28.32 pt inside
 * the border), and Word's save writes it as {@code w:left} or {@code w:right}; alone, each is that side's margin.  In
 * a right-to-left table ({@code w:bidiVisual}) {@code w:start} is still the visual left, as {@code w:left} is (c05,
 * c06).  A start or end with no value ({@code w:w} absent or unreadable) leaves the other's; unmeasured.
 *
 * <p>Until 17.3.8 docx4j read {@code w:left} and {@code w:right} only, and a cell's {@code w:start} and {@code w:end}
 * were dropped at load (its schema had neither).</p>
 *
 * @since 17.3.8
 */
public final class CellMargins {

	private CellMargins() {}

	/** The table's left cell margin: {@code w:start}, else {@code w:left}; null for none */
	public static TblWidth left(CTTblCellMar m) {
		return m == null ? null : either(m.getStart(), m.getLeft());
	}

	/** The table's right cell margin: {@code w:end}, else {@code w:right}; null for none */
	public static TblWidth right(CTTblCellMar m) {
		return m == null ? null : either(m.getEnd(), m.getRight());
	}

	/** The cell's left margin: {@code w:start}, else {@code w:left}; null for none */
	public static TblWidth left(TcMar m) {
		return m == null ? null : either(m.getStart(), m.getLeft());
	}

	/** The cell's right margin: {@code w:end}, else {@code w:right}; null for none */
	public static TblWidth right(TcMar m) {
		return m == null ? null : either(m.getEnd(), m.getRight());
	}

	private static TblWidth either(TblWidth logical, TblWidth physical) {
		return logical != null && logical.getW() != null ? logical : physical;
	}
}
