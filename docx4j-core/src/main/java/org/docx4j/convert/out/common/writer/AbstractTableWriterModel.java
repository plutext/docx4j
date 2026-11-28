/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.  
   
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

package org.docx4j.convert.out.common.writer;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import jakarta.xml.bind.JAXBElement;
import javax.xml.transform.TransformerException;

import org.docx4j.TraversalUtil;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.finders.TcFinder;
import org.docx4j.jaxb.Context;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.table.TableContext;
import org.docx4j.model.table.TableModelCell;
import org.docx4j.model.table.TableModelRow;
import org.docx4j.model.table.TableStyleConditions;
import org.docx4j.model.table.TableStyleConditions.Look;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.model.table.TableModel;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTTblPrBase;
import org.docx4j.wml.CTTblStylePr;
import org.docx4j.wml.STTblStyleOverrideType;
import org.docx4j.wml.CTTrPrBase;
import org.docx4j.wml.Style;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.TblGrid;
import org.docx4j.wml.TblGridCol;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.docx4j.wml.TrPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * There are different ways to represent a table with possibly merged
 * cells. <ul>
 * <li>In html, both vertically and horizontally merged cells are
 * represented by one cell only that has a colspan and rowspan
 * attribute.  No dummy cells are used.
 * <li>In docx, horizontally merged cells are represented by one cell
 * with a gridSpan attribute; while vertically merged cells are
 * represented as a top cell containing the actual content and a series
 * of dummy cells having a vMerge tag with "continue" attribute.
 * <li>This table is a regular matrix, dummy cells are added for both
 * merge directions.
 * </ul>
 * The algorithm is as follows,<ul>
 * <li>When a cell is added, its colspan is set.  Even a dummy cell can have
 * a colspan, the same value as its upper has.
 * <li>When a new cell has a colspan greater than 1, the required extra
 * dummy cells are also added
 * <li>When a docx dummy cell is encountered (one with a vMerge
 * continue attribute), the rowspan is incremented in its upper
 * neighbors until a real cell is found.
 * </ul>
 * 
 * This model captures:
 * - whether the table layout is fixed or auto (Word usually does auto)
 * - whether conflict resolution is required on cell borders (Word usually 
 *   does conflict resolution)
 * 
 *  @author Adam Schmideg
 *  @author Alberto Zerolo
 *  @author Jason Harrop
 * 
 */
public class AbstractTableWriterModel extends TableModel {

	/**
	 * The {@code w:tbl} this model was built from, so that a writer can ask where in the
	 * document the table sits - in particular which cell a nested table is in
	 * (AbstractTableWriter.containingCellWidthTwips).
	 *
	 * <p>Its parent pointers ({@code org.jvnet.jaxb.lang.Child}) are set only where the
	 * table was reached through the document's own object tree, which is the visitor
	 * pathway; in the XSLT pathway the {@code w:tbl} was unmarshalled on its own from the
	 * DOM and has none.</p>
	 *
	 * @since 17.2.0
	 */
	private Tbl tbl;

	/** @since 17.2.0 */
	public Tbl getTbl() {
		return tbl;
	}

	/**
	 * The table's cell spacing in twips as Word reads it, or -1 where it has none, so that the PDF and HTML writers
	 * draw its borders separately or collapsed as Word does: the table's own {@code w:tblCellSpacing}, else its rows'
	 * where every row states one (a row's {@code w:trPr} or {@code w:tblPrEx}; the first row's value).
	 *
	 * <p>Measured on Word round bdrml1 (ml03) and bdrcs1 (2026-11-28: two-row tables at each way of stating a
	 * spacing, with table and cell borders, cell borders alone and table borders alone): a spacing of {@code w:type}
	 * dxa, or of no type, separates the borders <em>even at 0</em> (the form HTML-made tables carry), each table and
	 * cell border then drawn and taking its space on its own; a spacing of type auto, nil or pct is none, at 0 and
	 * at 15 alike, the borders collapsed; a dxa 0 on the rows only separates as one on the table does.</p>
	 *
	 * @since 17.3.8
	 */
	public int getCellSpacingTwips() {
		CTTblPrBase tblPr = effectiveTableStyle == null ? null : effectiveTableStyle.getTblPr();
		int spacing = cellSpacingTwips(tblPr == null ? null : tblPr.getTblCellSpacing());
		if (spacing >= 0 || tbl == null) return spacing;
		Integer first = null;
		for (Object o : tbl.getContent()) {
			Object row = XmlUtils.unwrap(o);
			if (!(row instanceof Tr)) continue;
			int s = rowCellSpacingTwips((Tr) row);
			if (s < 0) return -1;
			if (first == null) first = s;
		}
		return first == null ? -1 : first;
	}

	/** A w:tblCellSpacing's twips, or -1 where it is none: one of w:type auto, nil or pct (see getCellSpacingTwips). */
	public static int cellSpacingTwips(org.docx4j.wml.TblWidth spacing) {
		if (spacing == null || spacing.getW() == null) return -1;
		String type = spacing.getType();
		if (type != null && !"dxa".equals(type)) return -1;
		return Math.max(0, spacing.getW().intValue());
	}

	private static int rowCellSpacingTwips(Tr tr) {
		if (tr.getTrPr() != null) {
			for (JAXBElement<?> e : tr.getTrPr().getCnfStyleOrDivIdOrGridBefore()) {
				if ("tblCellSpacing".equals(e.getName().getLocalPart()) && e.getValue() instanceof org.docx4j.wml.TblWidth) {
					int s = cellSpacingTwips((org.docx4j.wml.TblWidth) e.getValue());
					if (s >= 0) return s;
				}
			}
		}
		if (tr.getTblPrEx() != null) return cellSpacingTwips(tr.getTblPrEx().getTblCellSpacing());
		return -1;
	}

	/** Column widths in twips decided by autofit (see AbstractTableWriter.computeAutofitColumnWidths),
	 *  or null to use the grid.  @since 17.0.5 */
	private int[] autofitColumnWidths;

	public int[] getAutofitColumnWidths() {
		return autofitColumnWidths;
	}

	public void setAutofitColumnWidths(int[] widths) {
		this.autofitColumnWidths = widths;
	}

	/** Whether the column widths came from Word's content-based autofit pass, as opposed
	 *  to the w:tblGrid (scaled to the page or not).  @since 17.1.0 */
	private boolean contentSizedColumns;

	public boolean isContentSizedColumns() {
		return contentSizedColumns;
	}

	public void setContentSizedColumns(boolean contentSized) {
		this.contentSizedColumns = contentSized;
	}

	/**
	 * What the content-based autofit pass worked from: the per-column minimum and maximum
	 * content widths and preferred widths it measured, in twips, and the width it fitted
	 * them into.  Kept so that the page fit can share a shortfall by the columns' content
	 * rather than by proportion ({@code AbstractTableWriter.fitToAvailableWidth}) and so
	 * that the diagnostic dump can record them.  All arrays are one entry per column.
	 *
	 * @since 17.2.0
	 */
	public static final class AutofitInputs {
		/** Widest unbreakable content plus cell margins, per column. */
		public final int[] min;
		/** Content unwrapped plus cell margins, per column. */
		public final int[] max;
		/** w:tcW per column, or -1 for an auto column. */
		public final int[] preferred;
		/** The incompressible part of each column: its cell margins plus the widest picture
		 *  it holds - what a shortfall cannot take. */
		public final int[] floor;
		/** The width the pass fitted the columns into. */
		public final int available;

		public AutofitInputs(int[] min, int[] max, int[] preferred, int[] floor, int available) {
			this.min = min;
			this.max = max;
			this.preferred = preferred;
			this.floor = floor;
			this.available = available;
		}
	}

	/** Null where the content pass did not measure the table (a fixed layout, or content this
	 *  output format cannot measure).  Set whether or not the pass went on to size the columns:
	 *  {@link #isContentSizedColumns()} says whether it did.  @since 17.2.0 */
	private AutofitInputs autofitInputs;

	public AutofitInputs getAutofitInputs() {
		return autofitInputs;
	}

	public void setAutofitInputs(AutofitInputs inputs) {
		this.autofitInputs = inputs;
	}

	/* The table style's conditional formatting (w:tblStylePr), resolved for this table:
	 * which style applies, the look its w:tblLook asks for, its band sizes, and where each
	 * w:tr and w:tc sits.  Read through the resolver's TableContext, which is what the
	 * paragraphs in the table are resolved with too, so a cell's borders and shading and its
	 * text are under the same conditions (CR-030 phase 4; until 17.3.1 the writers computed
	 * their own).  The table's w:tblPr-level properties (borders, margins, widths) still come
	 * from getEffectiveTableStyle(), which merges the table's w:tblPr over the style's. */
	private TableContext tableContext;
	/** whether the header rows come from a conditional w:tblHeader rather than the rows' own */
	private boolean headerFromStyle;

	/** The context the table's conditional formatting is read from: the resolver's reading
	 *  of the table, as its paragraphs get it.  Null until {@link #build}.  @since 17.3.1 */
	public TableContext getTableContext() {
		return tableContext;
	}

	/** The conditional formats the table's w:tblLook asks for.  @since 17.2.0 */
	public Look getLook() {
		return tableContext == null ? Look.DEFAULT : tableContext.getLook();
	}

	/** Whether the table style has any conditional formatting at all. */
	private boolean hasConditionalFormatting() {
		Style tableStyle = tableContext == null ? null : tableContext.getTableStyle();
		return tableStyle != null && tableStyle.getTblStylePr() != null
				&& !tableStyle.getTblStylePr().isEmpty();
	}

	/**
	 * The conditions the row at this index is under (first row, last row, a band), for its
	 * row properties: {@link TableContext#rowConditions} for its w:tr, which goes by the
	 * row's place among the table's w:tr (a row the model drops still counts, as it does for
	 * the paragraphs).
	 * @param rowIndex the row's index in this model
	 * @since 17.3.1
	 */
	public EnumSet<STTblStyleOverrideType> rowConditions(int rowIndex) {
		if (tableContext == null) return EnumSet.noneOf(STTblStyleOverrideType.class);
		return tableContext.rowConditions(rows.get(rowIndex).getTr());
	}

	/** @deprecated since 17.3.1: the row's w:cnfStyle is read from its w:tr; use
	 *  {@link #rowConditions(int)}.  @since 17.2.0 */
	@Deprecated
	public EnumSet<STTblStyleOverrideType> rowConditions(int rowIndex, TrPr trPr) {
		return rowConditions(rowIndex);
	}

	/**
	 * The conditions the cell is under, from the row's and the cell's w:cnfStyle caches
	 * where they have them and from the position where they do not:
	 * {@link TableContext#forCell}'s.  A placeholder cell is under none.
	 * @param rowIndex the cell's row's index in this model
	 * @since 17.3.1
	 */
	public EnumSet<STTblStyleOverrideType> cellConditions(int rowIndex, TableModelCell cell) {
		EnumSet<STTblStyleOverrideType> out = EnumSet.noneOf(STTblStyleOverrideType.class);
		if (tableContext != null && cell.getTc() != null) {
			out.addAll(tableContext.forCell(rows.get(rowIndex).getTr(), cell.getTc()).getConditions());
		}
		return out;
	}

	/** @deprecated since 17.3.1: the row's w:cnfStyle is read from its w:tr; use
	 *  {@link #cellConditions(int, TableModelCell)}.  @since 17.2.0 */
	@Deprecated
	public EnumSet<STTblStyleOverrideType> cellConditions(int rowIndex, TableModelCell cell, TrPr trPr) {
		return cellConditions(rowIndex, cell);
	}

	/**
	 * The table style's w:tblStylePr entries which apply under these conditions, in the
	 * order they are to be applied; empty where the style has none.
	 * @since 17.2.0
	 */
	public List<CTTblStylePr> applicable(Set<STTblStyleOverrideType> conditions) {
		if (!hasConditionalFormatting()) return new ArrayList<CTTblStylePr>();
		return tableContext.applicable(conditions);
	}

	/**
	 * The rows of the horizontal band containing the row, or null; the columns of the
	 * vertical band containing the column, or null (TableStyleConditions).  The look and band
	 * sizes are the table context's; the extent is in this model's rows and columns, the
	 * table as written, since it decides which of a band's borders a written cell gets.
	 * @since 17.2.0
	 */
	public int[] bandRows(int rowIndex) {
		if (tableContext == null) return null;
		return TableStyleConditions.hBandRows(tableContext.getLook(), tableContext.getRowBandSize(),
				rowIndex, rows.size());
	}

	public int[] bandCols(int col) {
		if (tableContext == null) return null;
		return TableStyleConditions.vBandCols(tableContext.getLook(), tableContext.getColBandSize(),
				col, getColCount());
	}

	/**
	 * A row is a header row if its own w:trPr says w:tblHeader, or - since 17.2.0 - if the
	 * table style's conditional formatting for its position does: Word's built-in styles
	 * give the first row {@code <w:trPr><w:tblHeader/></w:trPr>} under {@code firstRow}, so
	 * the header of every table using them repeats across pages, where docx4j repeated
	 * none.  The last row is never a conditional header (fo:table-body needs a row, see
	 * ensureFoTableBody), nor is any row where the style's w:tblLook has the condition off (Word repeats no row, and
	 * applies none of firstRow's formatting, with tblLook's firstRow off: cr089-u1c, u10).
	 */
	@Override
	protected boolean isHeaderRow(Tr tr) {
		if (super.isHeaderRow(tr)) return true;
		if (tableContext == null || !hasConditionalFormatting()) return false;
		int r = tableContext.rowIndexOf(tr);
		if (r < 0 || r >= tableContext.getRowCount() - 1) return false;
		TrPr conditional = TableStyleConditions.conditionalTrPr(
				tableContext.applicable(tableContext.rowConditions(tr)));
		if (TableStyleConditions.hasTblHeader(conditional)) {
			headerFromStyle = true;
			return true;
		}
		return false;
	}

	/**
	 * The header's rows fitted to its merges, as Word repeats them (CR-089 U1, measured on the Word probes cr089-u1,
	 * 2026-11-27).  FOP rejects a fo:table-cell whose number-rows-spanned runs past the end of the fo:table-header, and
	 * until 17.3.7 a header row's merge into the body lost the whole PDF (CR-089, class A: four documents); a header taken
	 * from the table style alone had been given up instead.
	 * <ul>
	 * <li>A merge begun in a header row takes the rows it reaches into the header: Word repeats them with it on every
	 *   page (probe u03: row 0 the header, its merge to row 3, rows 0 to 3 repeated; u05: rows 0 and 1, row 1's merge to
	 *   row 3, rows 0 to 3 repeated).</li>
	 * <li>Where that would take the last row too (every row a header row, a merge reaching the last: ensureFoTableBody
	 *   has taken the last row out of the header, as fo:table-body needs a row), the header ends at the last row boundary
	 *   no merge crosses, the rows after it the body.  FOP keeps the header with the body's first rows, so the table is
	 *   kept together, as Word keeps an all-header table, merged or not (u01, u02: moved whole to the next page).  Where
	 *   no boundary is free (a merge from the first row to the last), there is no header.</li>
	 * <li>A header the table style made (w:tblHeader under firstRow, no row's own) is fitted the same way: Word repeats
	 *   it with the rows its merge reaches, as for a row's own w:tblHeader (cr089-u1c, 2026-11-27: u08, u03's table with
	 *   the header the style's; CR-089 U1a).</li>
	 * </ul>
	 * A header taller than a page Word doesn't repeat (u06, u07); FOP repeats it on every page, with a row or two
	 * under it (CR-089 U5, for the FOP fork), so extending a header over a long merge can make one.
	 */
	private void fitHeaderToSpans() {
		if (headerMaxRow < 0) return;
		int last = rows.size() - 1;
		int end = Math.min(headerMaxRow, last);
		for (int r = 0; r <= end; r++) { // end grows as a merge reaches further
			for (TableModelCell cell : rows.get(r).getRowContents()) {
				if (!cell.isDummy() && r + cell.getExtraRows() > end) end = r + cell.getExtraRows();
			}
		}
		if (end < last) {
			if (end > headerMaxRow) {
				log.debug("header rows 0-" + headerMaxRow + " extended to row " + end + " over their merges"
						+ (headerFromStyle ? " (from the table style)" : ""));
			}
			headerMaxRow = end;
			return;
		}
		for (int body = last; body > 0; body--) {
			if (noMergeCrosses(body)) {
				log.debug("header rows end at row " + (body - 1) + ", the last boundary no merge crosses");
				headerMaxRow = body - 1;
				return;
			}
		}
		log.debug("a merge runs from the first row to the last; no header");
		headerMaxRow = -1;
	}

	/** Whether no cell of the rows before this one spans into it or past it */
	private boolean noMergeCrosses(int boundary) {
		for (int r = 0; r < boundary; r++) {
			for (TableModelCell cell : rows.get(r).getRowContents()) {
				if (!cell.isDummy() && r + cell.getExtraRows() >= boundary) return false;
			}
		}
		return true;
	}

	/** The table width in twips: the sum of the autofit widths when set, else the grid's. */
	@Override
	public int getTableWidth() {
		if (autofitColumnWidths != null) {
			int sum = 0;
			for (int w : autofitColumnWidths) sum += w;
			return sum;
		}
		return super.getTableWidth();
	}
	
	private final static Logger log = LoggerFactory.getLogger(AbstractTableWriterModel.class);

	// We don't need this in our table model,
	// at least for HTML. (PropertyFactory takes care of it)
	
//	boolean tableLayoutFixed = false; // default to auto
//	/**
//	 * @return isTableLayoutFixed
//	 */
//	public boolean isTableLayoutFixed() {
//		return tableLayoutFixed;
//	}

	/**
	 * Add a new cell to this table and copy processed content of
	 * <var>tc</var> to it.
	 */
	public void addCell(Tc tc, Node content) {
		log.debug("Add tc row " + row + " col 1+" + col);
		addRow(new AbstractTableWriterModelCell(this, row, ++col, tc, content));
		
		// add dummy cells
		if (tc.getTcPr()!=null 
				&& tc.getTcPr().getGridSpan()!=null 
				&& tc.getTcPr().getGridSpan().getVal() !=null) {
			
			int gridSpan = tc.getTcPr().getGridSpan().getVal().intValue();
			addDummyCell(gridSpan, false, false);
		}
		
	}

	protected void addRow(AbstractTableWriterModelCell cell) {
		rows.get(row).add(cell);
	}
    
	/**
	 * Build a table representation from a <var>tbl</var> instance.
	 * Remember to set wordMLPackage before using this method!
	 * @throws CyclicStylesException 
	 */
	public void build(AbstractWmlConversionContext conversionContext, Object node, Node content) throws TransformerException {
		Tbl tbl = null;
		try {
			tbl = (Tbl)node;
		} catch (ClassCastException e) {
			throw new TransformerException("Node is not of the type Tbl it is " + node.getClass().getName());
		}

		this.tbl = tbl;

		if (tbl.getTblPr()!=null
				&& tbl.getTblPr().getTblStyle()!=null) {
			styleId = tbl.getTblPr().getTblStyle().getVal();
		}


		this.tblGrid = tbl.getTblGrid();
		
		this.tblPr = tbl.getTblPr();
		
		PropertyResolver pr;			
		try {
			pr = conversionContext.getPropertyResolver();
			effectiveTableStyle = pr.getEffectiveTableStyle(tbl.getTblPr() );
			// the conditional formatting's reading of the table: before the rows are
			// added, since isHeaderRow asks it
			tableContext = pr.tableContext(tbl);
		} catch (Docx4JException e) {
			throw new TransformerException(e);
		}
//	    if (tblPr!=null
//	    		&& tblPr.getTblW()!=null) {
//	    	if (tblPr.getTblW().getType()!=null 
//	    			&& (tblPr.getTblW().getType().equals("auto")
//	    					|| tblPr.getTblW().getType().equals("nil") )) {
//	    		// @w:type
//	    					// nil, per Word 2007 implementation note
//	    		tableLayoutFixed = false;
//	    	} else if (tblPr.getTblW().getW()!=null ){
//	    		// @w:w
//	    		if (tblPr.getTblW().getW() == BigInteger.ZERO) {
//	    			// Word 2007 implementation note
//	    			tableLayoutFixed = false;
//	    		} else {
//	    			tableLayoutFixed = true;
//	    		}
//	    	} else {
//	    		// no attributes!!
//	    		tableLayoutFixed = false;
//	    	}
//	    } else {
//	    	// element omitted, so type is auto (2.4.61)
//	    	tableLayoutFixed = false;
//	    }
		
		
		NodeList cellContents = content.getChildNodes(); // the w:tr
		
		TrFinder trFinder = new TrFinder();
		new TraversalUtil(tbl, trFinder, org.docx4j.jaxb.McMode.DRAW); // what is drawn (CR-046 phase 3)

		ensureFoTableBody(trFinder.getTrList()); // this is currently applied to HTML etc as well
		
		int r = 0;      // index of the w:tr in the converted content
		for (Tr tr : trFinder.getTrList()) {
				startRow(tr);
				handleRow(cellContents, tr, r);
				r++;
				if (rows.get(row).getRowContents().isEmpty()) {
					// a w:tr with no w:tc (Word renders nothing for it); r is not
					// decremented, since it indexes the converted content, in which
					// this row is still present
					rows.remove(row);
					row--;
				}
		}

		// rows which are wholly covered by merges from elsewhere can't be written
		dropFullySpannedRows();

		// and the header's rows fitted to its merges, as Word repeats them
		fitHeaderToSpans();

		// and where the rows are wider than w:tblGrid, the grid follows the rows
		extendGridToWidestRow();

		CTTblPrBase tblPr = effectiveTableStyle.getTblPr();
		if (tblPr != null) {
			if (tblPr.getTblCellSpacing()!=null) {
				setBorderConflictResolutionRequired( false);							
			}
		}
		
		width = calcTableWidth();
	}
	
	/**
	 * "fo:table" content model is: (marker*,table-column*,table-header?,table-footer?,table-body+)
	 * ie table-header (if any) must precede table-body
	 * 
	 * The first requirement is that there is a table-body. Since the docx format doesn't
	 * have any equivalent to table-footer, we can always treat the last row as table-body.
	 * 
	 * The second requirement is that there is no table-header after table-body.
	 * We could either treat each t-h after a t-b as t-b,
	 * or we could treat all t-b before t-h as t-h.  
	 * 
	 * If the docx has normal rows before the a t-h row, the user should split the table into 
	 * two.  Since they can do that, we'll treat all rows before last t-h row as t-h rows
	 * 
	 */
	private void ensureFoTableBody(List<Tr> rows) {
		
		int numRows = rows.size();
		
		if (numRows==0) {
			log.warn("Encountered table with no rows");
			return;
		}
		
		// Req 1: Make sure the last row is not a header row
		Tr lastRow = rows.get(numRows-1);
		if (isHeaderRow(lastRow) && lastRow.getTrPr() != null) {
			List<JAXBElement<?>> cnfStyleOrDivIdOrGridBefore = lastRow.getTrPr().getCnfStyleOrDivIdOrGridBefore();
			JAXBElement tblHeader = getElement(cnfStyleOrDivIdOrGridBefore, "tblHeader");
			cnfStyleOrDivIdOrGridBefore.remove(tblHeader);
		}
		
		// Req 2: All rows before last header row become header rows
		// .. find last header row
		int indexOfLastHeaderRow=-1;
		for (int i = rows.size(); i>0; i--) {
			Tr tr = rows.get(i-1);
			if (isHeaderRow(tr)) {
				indexOfLastHeaderRow = i-1;
				break;
			}
		}
		// .. now convert all rows up to that one
		for (int i = 0; i<indexOfLastHeaderRow; i++) {
			Tr tr = rows.get(i);
			if (!isHeaderRow(tr)) {
				// make it so...
				TrPr trpr = tr.getTrPr();
				if (trpr == null) {
					trpr = Context.getWmlObjectFactory().createTrPr(); 
				    tr.setTrPr(trpr); 
				}
		        // Create object for tblHeader (wrapped in JAXBElement) 
		        BooleanDefaultTrue booleandefaulttrue = Context.getWmlObjectFactory().createBooleanDefaultTrue(); 
		        JAXBElement<org.docx4j.wml.BooleanDefaultTrue> booleandefaulttrueWrapped 
		        	= Context.getWmlObjectFactory().createCTTrPrBaseTblHeader(booleandefaulttrue); 
		        trpr.getCnfStyleOrDivIdOrGridBefore().add( booleandefaulttrueWrapped); 					
			}
		}
	}
	

	protected void handleRow(NodeList cellContents, Tr tr, int r) {
		int gridAfter = getGridAfter(tr);
		int gridBefore = getGridBefore(tr);
		boolean headerRow = isHeaderRow(tr);

		log.debug("Processing r " + r);
		
		if (isBorderConflictResolutionRequired() && tr.getTblPrEx() != null
				&& tr.getTblPrEx().getTblCellSpacing() != null) {
			setBorderConflictResolutionRequired(false);
		}
				
		if (headerRow && (headerMaxRow < r)) {
			headerMaxRow = r;
		}
		
		if (drawTableBorder) {
			drawTableBorder = (gridBefore == 0) && (gridAfter == 0);
		}
		
		TcFinder tcFinder = new TcFinder();
		new TraversalUtil(tr, tcFinder, org.docx4j.jaxb.McMode.DRAW);
		
		//add dummy cell for gridBefore
		if (gridBefore > 0) {
			addDummyCell(gridBefore, true, false);
		}
		
		//List<Object> cells = tr.getEGContentCellContent();
		int c = 0;
		log.debug("Processing c " + c);
		for (Tc tc : tcFinder.tcList) {

			Node wtrNode = cellContents.item(r); // w:tr
			if (wtrNode==null ) {
				log.warn("Couldn't find item " + r);
			}
			addCell(tc, getTc(wtrNode, c, new IntRef(0))); // the cell content
			// addCell(tc, cellContents.item(i));
			// i++;
			c++;
		}

		//add dummy cell for gridAfter
		if (gridAfter > 0) {
			addDummyCell(gridAfter, false, true);
		}
	}
	

	/**
	 * The tc could be inside something else, so find it recursively.
	 * @param wtrNode
	 * @param wanted
	 * @param current
	 * @return
	 */
	private Node getTc(Node wtrNode, int wanted, IntRef current) {
				
		for (int i=0; i<wtrNode.getChildNodes().getLength(); i++ ) {
			
			Node thisChild = wtrNode.getChildNodes().item(i);
			
			if (thisChild.getNodeType()!= 1){
				continue;  
			}
			
			log.debug("Looking at " + thisChild.getLocalName() + "; have encountered " + current.i);
			
			if (thisChild.getLocalName().equals("tc") ) {
				if (current.i==wanted) return thisChild;
				current.increment();
			} else {
				// could be inside
				Node n = getTc(thisChild, wanted, current);
				if (n!=null) return n;
			}
		}
		log.error("Couldn't find tc in: " + XmlUtils.w3CDomNodeToString(wtrNode));
		
		return null;
	}
	
	static class IntRef {
		
		IntRef(int i) {
			this.i = i;
		}
		
		int i;
		
		void increment() {
			i++;
		}
		
	}

}
