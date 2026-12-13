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
package org.docx4j.convert.out.common.preprocess;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.StyleDefinitionsPart;
import org.docx4j.wml.CTCustomXmlCell;
import org.docx4j.wml.CTCustomXmlElement;
import org.docx4j.wml.CTCustomXmlRow;
import org.docx4j.wml.CTSdtCell;
import org.docx4j.wml.CTSdtRow;
import org.docx4j.wml.CTTblCellMar;
import org.docx4j.wml.CTTblLayoutType;
import org.docx4j.wml.CTTblPrBase;
import org.docx4j.wml.CTTblPrEx;
import org.docx4j.wml.CTTrPrBase;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.STTblLayoutType;
import org.docx4j.wml.SdtContent;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblGrid;
import org.docx4j.wml.TblGridCol;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.Tc;
import org.docx4j.wml.TcMar;
import org.docx4j.wml.TcPr;
import org.docx4j.wml.TcPrInner;
import org.docx4j.wml.Tr;
import org.docx4j.wml.TrPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A fixed-layout table's columns as Word resolves them: where a table's {@code w:tblGrid}, its cells' {@code w:tcW},
 * its rows' {@code w:wBefore} and {@code w:wAfter} and its {@code w:tblW} disagree, the export's working copy gets
 * the grid Word lays the table out on (the fidelity register's cause fixed-table-conflicting-grid).
 *
 * <p>Measured in Word 365 on Word's re-saves and PDFs of the probes table-fixed-conflicting-grid (bridge round
 * gold-w2), table-compare-merged-grid (gold-w5), the touching-tables probes ind, width, jc-narrow, grid-shift,
 * grid-cols and tracked-deleted (gold-w19, gold-w19b) and 6-one-width-scheme (gold-w13) and the fixed-grid probes source, union, rowlen and shrink (gold-w20), on Word's own grid for a table of
 * real3's 14_de-DE_num_tbl_299, and on Word's PDF of
 * aeb0ace263's compare-merged tables. Word does not draw such a table's grid. It lays the rows out on shared column
 * edges that it takes from the cells' widths:</p>
 * <ol>
 * <li>A grid column of {@value #SNAP_TWIPS} twips or less (the slivers a compare leaves between two tables' columns)
 *   is no column: what ends on it ends on the column before.</li>
 * <li>The edges, left to right: a column's right edge is as far right as the widest thing ending there needs it,
 *   where a cell needs its {@code w:tcW} from the edge it starts at (its grid columns' width where it states none),
 *   a {@code w:gridBefore} its {@code w:wBefore} and a {@code w:gridAfter} its {@code w:wAfter} (their grid columns'
 *   where not stated). The grid's own widths count for nothing else. A column nothing needs comes out empty and is
 *   dropped: table-compare-merged-grid's second table goes from 20 columns to 16.</li>
 * <li>A cell is never narrower than its left and right margins and {@value #MIN_CELL_CONTENT_TWIPS} twips: 236 with
 *   the default margins, and a narrower {@code w:tcW} counts as that (fixed-grid-shrink, gold-w20: cells of 100 drawn
 *   236; a real3 table's cells of 80 with margins of 75 and 120, 215).</li>
 * <li>Where the columns then sum to more than a {@code w:tblW} in twips, they are narrowed to it: each keeps a
 *   minimum and gives up the same share of what it has above it. The minimum is the cell's, for a column some cell
 *   occupies alone; a cell none of whose columns is some cell's alone shares its minimum among them by their widths
 *   (fixed-grid-shrink's last table); and {@value #MIN_BEFORE_AFTER_TWIPS} for a column only a {@code w:gridBefore},
 *   a {@code w:gridAfter} or other spanning cells cover. (Cells of 2977, 992, 1418, 982 and 984 twips are drawn
 *   1183, 497, 644, 493 and 495 in a table narrowed by 0.35; a column of 426 under spanning cells only, 151.)
 *   Where they sum to less, they are widened to it alike (fixed-grid-source: cells of 2000, 3000 and 2000 in a table
 *   of 9026 are 2579, 3868, 2579, whatever the grid). A table that states no width in twips keeps what its rows
 *   need.</li>
 * </ol>
 * <p>That gives Word's re-saved grid to 4 twips a column on every one of those probes, and aeb0ace263's deleted rows
 * as Word's PDF draws them to 1.3pt, where the grid as written was up to 116pt out. Word's re-save of a table is a
 * fixed point of the rule.</p>
 *
 * <p>The step rewrites {@code w:tblGrid}, the cells' {@code w:gridSpan} and the rows' {@code w:gridBefore} and
 * {@code w:gridAfter} (dropped, with their widths, where their columns are), so that the table model and both
 * writers see one grid; the cells' {@code w:tcW} stay as they are, as in Word's re-save. A table that needs nothing
 * is not touched: one whose cells agree with its grid (to {@value #AGREE_TWIPS} twips a column) and whose grid fits
 * its width, or one the rule gives its own grid back for (to the same tolerance). Left as written too, the cases
 * not measured: a table with a percentage anywhere in its widths ({@code w:tblW}, a {@code w:tcW}, a
 * {@code w:wBefore} or {@code w:wAfter}: Word's result there depended on the document around the table, 5fbd8a7228),
 * a floating table, a table with cell spacing, a table with no grid or with a row longer than its grid, a table whose
 * rows need more than Word's widest table (22 inches, where Word cuts the last columns short: 6fffde4ae2), and a
 * table the rule would leave a cell no column or narrow below its minimums. An autofit table is the content pass's.</p>
 *
 * <p>Runs right after {@link TouchingTables}, whose joined table (two tables' columns on one grid, B's from its
 * indentation, with {@code w:gridBefore} of no width and {@code w:gridAfter}) is resolved here as Word resolves it:
 * gold-w19's ind comes out 4181, 4181, 664 where Word wrote 6, 4178, 4178, 664. With
 * {@code docx4j.convert.out.resolveFixedGrids=false}, or the writers' {@code docx4j.convert.out.fo.tables.refitStaleGrid=false}
 * (the grid as written), nothing is resolved.</p>
 *
 * <p>For the export's copy only (the steps' {@code PP_COMMON_DEEP_COPY}): it rewrites the tables it resolves.</p>
 *
 * @since 17.3.9
 */
public class FixedTableGrids {

	private static final Logger log = LoggerFactory.getLogger(FixedTableGrids.class);

	/** The property that turns the step off: {@value}, default true. */
	public static final String PROPERTY = "docx4j.convert.out.resolveFixedGrids";

	/** A grid column this narrow or narrower, in twips, is no column of its own. Measured between 5 (a compare's
	 *  slivers: merged away in table-compare-merged-grid's third table) and 6 (kept in Word's re-save of
	 *  touching-tables-ind). */
	static final int SNAP_TWIPS = 5;

	/** What a cell is never narrower than, besides its left and right margins, in twips. Read off
	 *  table-compare-merged-grid's re-save (235.6 with margins of 108 and 108) and fixed-grid-shrink's (cells of 100
	 *  drawn 236), and off Word's own grid for a table of real3 whose cells of 80 twips have margins of 75 and 120:
	 *  215. Borders don't enter: the minimum is the same with single vertical borders and with none. */
	static final int MIN_CELL_CONTENT_TWIPS = 20;

	/** A cell's left or right margin where nothing states one, in twips. */
	static final int DEFAULT_CELL_MARGIN_TWIPS = 108;

	/** The widest Word makes a table, in twips (22 inches): where a table's rows need more, Word cuts its last
	 *  columns short (6fffde4ae2: four cells of 14142 re-saved 14142, 14142, 3263, 128), which is not done here. */
	static final int MAX_TABLE_TWIPS = 31680;

	/** What a column that only spanning cells, a w:gridBefore or a w:gridAfter cover keeps, in twips. */
	static final int MIN_BEFORE_AFTER_TWIPS = 0;

	/** How far, in twips a column, two statements of a width may differ and still agree. */
	static final int AGREE_TWIPS = 15;

	private static final ObjectFactory F = Context.getWmlObjectFactory();

	/** Resolves every fixed-layout table whose widths disagree, in the package's body, headers, footers, notes and
	 *  comments, their cells, content controls and text boxes.
	 *  @return how many tables were rewritten */
	public static int process(WordprocessingMLPackage wmlPackage) {
		if (wmlPackage == null || !enabled()) return 0;
		final FixedTableGrids f = new FixedTableGrids(wmlPackage);
		try {
			TouchingTables.forEachTable(wmlPackage, f::table);
		} catch (RuntimeException e) {
			log.warn("Fixed tables' grids not resolved: " + e.getMessage(), e);
		}
		if (f.resolved > 0 && log.isDebugEnabled()) log.debug("Resolved the grid of " + f.resolved + " fixed tables");
		return f.resolved;
	}

	/** Whether the step is on ({@link #PROPERTY}). */
	static boolean enabled() {
		// docx4j.convert.out.fo.tables.refitStaleGrid=false (17.3.9, the writers' refit) promises the grid as written:
		// that holds here too
		return Docx4jProperties.getProperty(PROPERTY, true)
				&& Docx4jProperties.getProperty(org.docx4j.convert.out.common.writer.AbstractTableWriter.REFIT_STALE_GRID, true);
	}

	private final Map<String, Style> styles = new HashMap<String, Style>();
	private final String defaultTableStyle;
	private int resolved;

	private FixedTableGrids(WordprocessingMLPackage wmlPackage) {
		// the styles the resolver is over: the package's, or docx4j's defaults held apart (CR-085 D3 (c))
		StyleDefinitionsPart sdp = wmlPackage.getMainDocumentPart() == null ? null
				: wmlPackage.getMainDocumentPart().getStylesForReading();
		String dflt = null;
		if (sdp != null && sdp.getJaxbElement() != null) {
			for (Style s : sdp.getJaxbElement().getStyle()) {
				if (s.getStyleId() != null) styles.put(s.getStyleId(), s);
			}
			try {
				Style d = sdp.getDefaultTableStyle();
				dflt = d == null ? null : d.getStyleId();
			} catch (RuntimeException e) {
				log.debug("No default table style: " + e.getMessage());
			}
		}
		defaultTableStyle = dflt;
	}

	private void table(Tbl t) {
		try {
			if (!fixed(t.getTblPr()) || !readable(t)) return;
			TblWidth w = t.getTblPr() == null ? null : t.getTblPr().getTblW();
			if (w == null) w = fromStyle(t.getTblPr()).getTblW();
			if (isPct(w)) return;
			if (resolve(t, isDxa(w) && w.getW() != null ? w.getW().longValue() : 0, fromStyle(t.getTblPr()).getTblCellMar())) {
				resolved++;
			}
		} catch (RuntimeException e) {
			log.warn("A fixed table's grid not resolved: " + e.getMessage(), e);
		}
	}

	// ---------------------------------------------------------------- which tables

	/** The table's effective layout: its own, else its tracked change's old one (as Word reads it: CR-098), else its
	 *  style's. */
	private boolean fixed(TblPr p) {
		if (p != null && (p.getTblLayout() != null || p.getTblPrChange() != null)) {
			return TouchingTables.layout(p) == STTblLayoutType.FIXED;
		}
		CTTblLayoutType l = fromStyle(p).getTblLayout();
		return l != null && l.getType() == STTblLayoutType.FIXED;
	}

	/** The width, layout, spacing and float a table's style (or the default table style) and those it is based on
	 *  state, the nearest first. */
	private CTTblPrBase fromStyle(TblPr p) {
		CTTblPrBase out = F.createCTTblPrBase();
		String id = p != null && p.getTblStyle() != null && p.getTblStyle().getVal() != null
				&& !p.getTblStyle().getVal().isEmpty() ? p.getTblStyle().getVal() : defaultTableStyle;
		Set<String> seen = new HashSet<String>();
		while (id != null && seen.add(id)) {
			Style s = styles.get(id);
			if (s == null) break;
			CTTblPrBase sp = s.getTblPr();
			if (sp != null) {
				if (out.getTblLayout() == null) out.setTblLayout(sp.getTblLayout());
				if (out.getTblW() == null) out.setTblW(sp.getTblW());
				if (out.getTblCellSpacing() == null) out.setTblCellSpacing(sp.getTblCellSpacing());
				if (out.getTblpPr() == null) out.setTblpPr(sp.getTblpPr());
				if (out.getTblCellMar() == null) out.setTblCellMar(sp.getTblCellMar());
			}
			id = s.getBasedOn() == null ? null : s.getBasedOn().getVal();
		}
		return out;
	}

	/** Whether the table is one the rule was measured on, its own markup alone considered: it has a grid, does not
	 *  float, has no cell spacing, and states no width as a percentage. */
	private boolean readable(Tbl t) {
		if (!readableAlone(t)) return false;
		CTTblPrBase s = fromStyle(t.getTblPr());
		if (s.getTblpPr() != null) return false;
		TblPr p = t.getTblPr();
		// the table's own spacing, where it states one, was read by readableAlone
		return (p != null && p.getTblCellSpacing() != null) || !spaced(s.getTblCellSpacing());
	}

	/** {@link #readable} without the table's style: what {@link TouchingTables} asks of two tables before it puts the
	 *  second on the joined grid at its indentation, for this step to resolve. */
	static boolean readableAlone(Tbl t) {
		if (t.getTblGrid() == null || t.getTblGrid().getGridCol().isEmpty()) return false;
		TblPr p = t.getTblPr();
		if (p != null) {
			if (p.getTblpPr() != null || spaced(p.getTblCellSpacing()) || isPct(p.getTblW())) return false;
		}
		for (Row r : rowsOf(t)) {
			CTTblPrEx ex = r.tr.getTblPrEx();
			if (ex != null && (spaced(ex.getTblCellSpacing()) || isPct(ex.getTblW()))) return false;
			if (isPct(r.wBefore) || isPct(r.wAfter)) return false;
			for (Tc tc : r.cells) {
				if (tc.getTcPr() != null && isPct(tc.getTcPr().getTcW())) return false;
			}
		}
		return true;
	}

	private static boolean spaced(TblWidth w) {
		return w != null && w.getW() != null && w.getW().signum() > 0;
	}

	private static boolean isPct(TblWidth w) {
		return w != null && "pct".equals(w.getType());
	}

	private static boolean isDxa(TblWidth w) {
		return w != null && (w.getType() == null || TblWidth.TYPE_DXA.equals(w.getType()));
	}

	/** A width stated in twips, or -1 where none is. */
	private static long stated(TblWidth w, boolean zeroCounts) {
		if (!isDxa(w) || w.getW() == null) return -1;
		long v = w.getW().longValue();
		return v > 0 || (v == 0 && zeroCounts) ? v : -1;
	}

	// ---------------------------------------------------------------- the rows

	/** A row: its cells, and what it leaves before and after them. */
	private static final class Row {
		final Tr tr;
		final List<Tc> cells = new ArrayList<Tc>();
		int gridBefore, gridAfter;
		TblWidth wBefore, wAfter;
		Row(Tr tr) { this.tr = tr; }
	}

	/** Something a row puts on the grid: a cell, or its space before or after. */
	private static final class Item {
		final Row row;
		final Tc cell; // null for the space before or after
		final boolean before;
		int from, to; // grid columns, to exclusive
		double width;
		double min; // a cell's: its margins and MIN_CELL_CONTENT_TWIPS
		Item(Row row, Tc cell, boolean before, int from, int to) {
			this.row = row;
			this.cell = cell;
			this.before = before;
			this.from = from;
			this.to = to;
		}
	}

	private static List<Row> rowsOf(Tbl t) {
		List<Row> rows = new ArrayList<Row>();
		collectRows(t.getContent(), rows);
		return rows;
	}

	private static void collectRows(List<Object> content, List<Row> rows) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tr) {
				Row r = new Row((Tr) u);
				TrPr p = r.tr.getTrPr();
				if (p != null) {
					for (JAXBElement<?> e : p.getCnfStyleOrDivIdOrGridBefore()) {
						Object v = e.getValue();
						String n = e.getName().getLocalPart();
						if (v instanceof CTTrPrBase.GridBefore) r.gridBefore = count(((CTTrPrBase.GridBefore) v).getVal());
						else if (v instanceof CTTrPrBase.GridAfter) r.gridAfter = count(((CTTrPrBase.GridAfter) v).getVal());
						else if ("wBefore".equals(n) && v instanceof TblWidth) r.wBefore = (TblWidth) v;
						else if ("wAfter".equals(n) && v instanceof TblWidth) r.wAfter = (TblWidth) v;
					}
				}
				collectCells(r.tr.getContent(), r.cells);
				rows.add(r);
			} else if (u instanceof CTSdtRow || u instanceof CTCustomXmlRow) {
				collectRows(contentOf(u), rows);
			}
		}
	}

	private static int count(BigInteger n) {
		return n == null ? 0 : Math.max(0, n.intValue());
	}

	private static void collectCells(List<Object> content, List<Tc> cells) {
		for (Object o : content) {
			Object u = XmlUtils.unwrap(o);
			if (u instanceof Tc) {
				cells.add((Tc) u);
			} else if (u instanceof CTSdtCell || u instanceof CTCustomXmlCell) {
				collectCells(contentOf(u), cells);
			}
		}
	}

	private static List<Object> contentOf(Object u) {
		if (u instanceof SdtElement) {
			SdtContent c = ((SdtElement) u).getSdtContent();
			return c == null ? new ArrayList<Object>() : c.getContent();
		}
		if (u instanceof CTCustomXmlElement) return ((CTCustomXmlElement) u).getContent();
		return new ArrayList<Object>();
	}

	private static int span(Tc tc) {
		TcPr p = tc.getTcPr();
		if (p == null || p.getGridSpan() == null || p.getGridSpan().getVal() == null) return 1;
		return Math.max(1, p.getGridSpan().getVal().intValue());
	}

	// ---------------------------------------------------------------- the rule

	/**
	 * The table's grid as Word resolves it, written into the table.
	 * @param target the table's width in twips, 0 where it states none in twips
	 * @param styleMar the cell margins of the table's style, or null
	 * @return whether the table was rewritten
	 */
	private static boolean resolve(Tbl t, long target, CTTblCellMar styleMar) {
		List<TblGridCol> cols = t.getTblGrid().getGridCol();
		int n = cols.size();
		long[] grid = new long[n];
		long gridSum = 0;
		for (int i = 0; i < n; i++) {
			BigInteger w = cols.get(i).getW();
			grid[i] = w == null ? 0 : Math.max(0, w.longValue());
			gridSum += grid[i];
		}
		List<Row> rows = rowsOf(t);
		List<Item> items = new ArrayList<Item>();
		boolean agree = target <= 0 || gridSum <= target + AGREE_TWIPS;
		for (Row r : rows) {
			if (r.cells.isEmpty()) continue;
			int c = 0;
			if (r.gridBefore > 0) {
				if (r.gridBefore > n) return false;
				Item it = new Item(r, null, true, 0, r.gridBefore);
				long own = sum(grid, 0, r.gridBefore), said = stated(r.wBefore, true);
				it.width = said >= 0 ? said : own;
				if (said > own + (long) AGREE_TWIPS * r.gridBefore) agree = false;
				items.add(it);
				c = r.gridBefore;
			}
			for (Tc tc : r.cells) {
				int s = span(tc);
				if (c + s > n) return false; // a row longer than its grid
				Item it = new Item(r, tc, false, c, c + s);
				long own = sum(grid, c, c + s), said = stated(tc.getTcPr() == null ? null : tc.getTcPr().getTcW(), false);
				it.min = cellMinimum(t, r.tr, tc, styleMar);
				// a cell narrower than its minimum is raised to it
				it.width = Math.max(said >= 0 ? said : own, it.min);
				if (said >= 0 && Math.abs(said - own) > (long) AGREE_TWIPS * s) agree = false;
				if (own + (long) AGREE_TWIPS * s < it.min) agree = false; // columns narrower than the cell can be
				items.add(it);
				c += s;
			}
			if (r.gridAfter > 0) {
				if (c + r.gridAfter > n) return false;
				Item it = new Item(r, null, false, c, c + r.gridAfter);
				long own = sum(grid, c, c + r.gridAfter), said = stated(r.wAfter, true);
				it.width = said >= 0 ? said : own;
				if (said > own + (long) AGREE_TWIPS * r.gridAfter) agree = false;
				items.add(it);
			}
		}
		if (agree || items.isEmpty()) return false; // nothing to resolve: not touched

		// 1. slivers are no columns: kept[j] is column j's index among those that stay, or -1
		int[] kept = new int[n];
		int m = 0;
		for (int j = 0; j < n; j++) kept[j] = grid[j] <= SNAP_TWIPS ? -1 : m++;
		if (m == 0) return false;
		for (Item it : items) {
			int from = -1, count = 0;
			for (int j = it.from; j < it.to; j++) {
				if (kept[j] < 0) continue;
				if (from < 0) from = kept[j];
				count++;
			}
			if (count == 0) {
				if (it.cell != null) return false; // a cell on slivers alone
				from = 0;
				it.width = 0;
			}
			it.from = from;
			it.to = from + count;
		}

		// 2. the edges, left to right
		double[] x = new double[m + 1];
		for (int j = 1; j <= m; j++) {
			x[j] = x[j - 1];
			for (Item it : items) {
				if (it.to == j && it.to > it.from) x[j] = Math.max(x[j], x[it.from] + it.width);
			}
		}
		double[] pref = new double[m];
		double total = 0;
		for (int j = 0; j < m; j++) {
			pref[j] = x[j + 1] - x[j];
			total += pref[j];
		}

		if (total > MAX_TABLE_TWIPS) return false; // wider than Word makes a table: not done

		// 3. narrowed to the table's width, each column keeping its minimum; or widened to it
		double[] w = pref;
		if (target > 0 && total > target + 0.5) {
			double[] min = new double[m];
			// a column one cell occupies alone keeps that cell's minimum
			for (Item it : items) {
				if (it.cell == null) continue;
				int only = only(it, pref);
				if (only >= 0) min[only] = Math.max(min[only], Math.min(it.min, pref[only]));
			}
			boolean[] owned = new boolean[m];
			for (int j = 0; j < m; j++) owned[j] = min[j] > 0;
			// a cell none of whose columns is some cell's alone shares its minimum among them, by their widths
			for (Item it : items) {
				if (it.cell == null || only(it, pref) >= 0) continue;
				double over = 0;
				boolean any = false;
				for (int j = it.from; j < it.to; j++) {
					any = any || owned[j];
					over += pref[j];
				}
				if (any || over <= 0) continue;
				for (int j = it.from; j < it.to; j++) min[j] = Math.max(min[j], Math.min(it.min, over) * pref[j] / over);
			}
			double mins = 0;
			for (int j = 0; j < m; j++) {
				if (min[j] <= 0) min[j] = Math.min(MIN_BEFORE_AFTER_TWIPS, pref[j]);
				mins += min[j];
			}
			if (mins >= target || total - mins <= 0) return false; // below its minimums: not measured
			double k = (target - mins) / (total - mins);
			w = new double[m];
			for (int j = 0; j < m; j++) w[j] = min[j] + (pref[j] - min[j]) * k;
		} else if (target > 0 && total > 0 && total < target - 0.5) {
			// short of its width: widened to it, every column alike
			w = new double[m];
			for (int j = 0; j < m; j++) w[j] = pref[j] * target / total;
		}

		// whole twips, the edges rounded; empty columns dropped
		long[] out = new long[m];
		int[] index = new int[m]; // column j's index in the new grid, or -1
		double cum = 0;
		long prev = 0;
		int count = 0;
		for (int j = 0; j < m; j++) {
			cum += w[j];
			long edge = Math.round(cum);
			out[j] = edge - prev;
			prev = edge;
			index[j] = out[j] > 0 ? count++ : -1;
		}
		if (count == 0) return false;

		// the grid the rule gives back is the table's own: not touched
		if (count == n) {
			boolean same = true;
			for (int j = 0; j < n && same; j++) same = Math.abs(out[j] - grid[j]) <= AGREE_TWIPS;
			if (same) return false;
		}

		// every cell needs a column
		int[] spans = new int[items.size()];
		for (int i = 0; i < spans.length; i++) {
			Item it = items.get(i);
			for (int j = it.from; j < it.to; j++) if (index[j] >= 0) spans[i]++;
			if (it.cell != null && spans[i] == 0) return false;
		}

		// written: the grid, the spans, the rows' gridBefore and gridAfter
		TblGrid g = t.getTblGrid();
		g.getGridCol().clear();
		for (int j = 0; j < m; j++) {
			if (index[j] < 0) continue;
			TblGridCol col = F.createTblGridCol();
			col.setW(BigInteger.valueOf(out[j]));
			g.getGridCol().add(col);
		}
		Map<Row, int[]> beforeAfter = new HashMap<Row, int[]>();
		for (int i = 0; i < spans.length; i++) {
			Item it = items.get(i);
			if (it.cell != null) {
				setSpan(it.cell, spans[i]);
			} else {
				int[] ba = beforeAfter.get(it.row);
				if (ba == null) beforeAfter.put(it.row, ba = new int[2]);
				ba[it.before ? 0 : 1] = spans[i];
			}
		}
		for (Row r : rows) {
			if (r.gridBefore == 0 && r.gridAfter == 0) continue;
			int[] ba = beforeAfter.get(r);
			if (ba == null) continue;
			setGrid(r.tr, ba[0], ba[1]);
		}
		return true;
	}

	/** The one column of a cell's that has any width, or -1 where several have (or none). */
	private static int only(Item it, double[] pref) {
		int only = -1;
		for (int j = it.from; j < it.to; j++) {
			if (pref[j] <= 0.5) continue;
			if (only >= 0) return -1;
			only = j;
		}
		return only;
	}

	/** The least width Word gives a cell: its left and right margins (its own w:tcMar, else its row's exception's,
	 *  the table's, the table style's, or 108) and {@value #MIN_CELL_CONTENT_TWIPS} twips. */
	private static double cellMinimum(Tbl t, Tr tr, Tc tc, CTTblCellMar styleMar) {
		TcMar own = tc.getTcPr() == null ? null : tc.getTcPr().getTcMar();
		CTTblCellMar ex = tr.getTblPrEx() == null ? null : tr.getTblPrEx().getTblCellMar();
		CTTblCellMar tbl = t.getTblPr() == null ? null : t.getTblPr().getTblCellMar();
		long left = margin(own == null ? null : own.getLeft(), ex == null ? null : ex.getLeft(),
				tbl == null ? null : tbl.getLeft(), styleMar == null ? null : styleMar.getLeft());
		long right = margin(own == null ? null : own.getRight(), ex == null ? null : ex.getRight(),
				tbl == null ? null : tbl.getRight(), styleMar == null ? null : styleMar.getRight());
		return left + right + MIN_CELL_CONTENT_TWIPS;
	}

	private static long margin(TblWidth... nearestFirst) {
		for (TblWidth w : nearestFirst) {
			if (isDxa(w) && w.getW() != null) return Math.max(0, w.getW().longValue());
		}
		return DEFAULT_CELL_MARGIN_TWIPS;
	}

	private static long sum(long[] a, int from, int to) {
		long s = 0;
		for (int i = from; i < to; i++) s += a[i];
		return s;
	}

	private static void setSpan(Tc tc, int span) {
		if (span <= 1) {
			if (tc.getTcPr() != null) tc.getTcPr().setGridSpan(null);
			return;
		}
		if (tc.getTcPr() == null) tc.setTcPr(F.createTcPr());
		TcPrInner.GridSpan gs = F.createTcPrInnerGridSpan();
		gs.setVal(BigInteger.valueOf(span));
		tc.getTcPr().setGridSpan(gs);
	}

	/** The row's gridBefore and gridAfter set to these counts; one that comes to nothing goes, and its width with
	 *  it. A width that stays is left as stated, as Word's re-save leaves it. */
	private static void setGrid(Tr tr, int gridBefore, int gridAfter) {
		TrPr p = tr.getTrPr();
		if (p == null) return;
		List<JAXBElement<?>> list = p.getCnfStyleOrDivIdOrGridBefore();
		for (int i = list.size() - 1; i >= 0; i--) {
			JAXBElement<?> e = list.get(i);
			String n = e.getName().getLocalPart();
			Object v = e.getValue();
			if (v instanceof CTTrPrBase.GridBefore) {
				if (gridBefore == 0) list.remove(i);
				else ((CTTrPrBase.GridBefore) v).setVal(BigInteger.valueOf(gridBefore));
			} else if (v instanceof CTTrPrBase.GridAfter) {
				if (gridAfter == 0) list.remove(i);
				else ((CTTrPrBase.GridAfter) v).setVal(BigInteger.valueOf(gridAfter));
			} else if ("wBefore".equals(n) && gridBefore == 0) {
				list.remove(i);
			} else if ("wAfter".equals(n) && gridAfter == 0) {
				list.remove(i);
			}
		}
	}
}
