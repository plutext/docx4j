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
package org.docx4j.convert.out.fo;

import java.util.List;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.convert.out.common.writer.AbstractTableWriter;
import org.docx4j.convert.out.common.writer.AbstractTableWriterModel;
import org.docx4j.convert.out.common.writer.AbstractTableWriterModelCell;
import org.docx4j.model.properties.Property;
import org.docx4j.model.properties.table.tc.TextDir;
import org.docx4j.model.table.TableModelCell;
import org.docx4j.wml.TcPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/*
 *  @author Alberto Zerolo, Adam Schmideg, Jason Harrop
 *  
*/
public class TableWriter extends AbstractTableWriter {
	protected final static Logger logger = LoggerFactory.getLogger(TableWriter.class);
	protected final static String TABLE_BORDER_MODEL = "border-collapse";
	
//	@Override
//	protected Logger getLog() {
//		return logger;
//	}
	
  	@Override
	protected Element createNode(Document doc, int nodeType) {
  	Element ret = null;
  		switch (nodeType) {
  			case NODE_TABLE:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table");
  				break;
  			case NODE_TABLE_COLUMN_GROUP:
  				break;
  			case NODE_TABLE_COLUMN:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-column");
  				break;
  			case NODE_TABLE_HEADER:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-header");
				break;
  			case NODE_TABLE_HEADER_ROW:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-row");
				break;
  			case NODE_TABLE_HEADER_CELL:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-cell");
				break;
  			case NODE_TABLE_BODY:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-body");
				break;
  			case NODE_TABLE_BODY_ROW:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-row");
				break;
  			case NODE_TABLE_BODY_CELL:
  				ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:table-cell");
				break;
  		}
  		return ret;
  	}

	@Override
	protected void applyAttributes(AbstractWmlConversionContext context, List<Property> properties, Element element) {
		XsltFOFunctions.applyFoAttributes(properties, element);
	}

	/** PDF paginates, so an over-wide table is scaled to the page as Word does. @since 17.0.5 */
	@Override
	protected boolean fitsTableToPage() {
		return true;
	}
	
	@Override
	protected void applyTableCustomAttributes(AbstractWmlConversionContext context, 
			AbstractTableWriterModel table, TransformState transformState, Element tableRoot) {
		
	int cellSpacing = table.getCellSpacingTwips();
		// border model
	    // borderConflictResolutionRequired in TableModel is correct, but xsl-fo only knows about a
	    // cellSpacing (border-separation) on the table level. For this reason, cellSpacings on row-level
	    // are ignored.
		// A w:tblCellSpacing of 0 (type dxa) separates the borders too: Word draws the table's border and every
		// cell's on their own wherever the table or its rows state one (17.3.8, Word rounds bdrml1, bdrcs1).
				if (cellSpacing >= 0) {
			tableRoot.setAttribute(TABLE_BORDER_MODEL, "separate"); // this is the default in CSS
			tableRoot.setAttribute("border-separation", 
					//WW seems only to store cellSpacing/2 but displays and applies cellSpacing * 2
					UnitsOfMeasurement.twipToBest(cellSpacing * 2));
			// Word puts a full gap (2 x tblCellSpacing) between the table border and the
			// outer cells, where the separate-border model puts half of one; the other
			// half comes as padding on the table (measured, CR-001 table-cellspacing:
			// Word's outer cell border sits 7.2pt inside the table border for 72 twips).
			// The columns give it back (see applyColumnCustomAttributes) so the table
			// keeps its grid width.  @since 17.0.5
			tableRoot.setAttribute("padding", UnitsOfMeasurement.twipToBest(cellSpacing));
		}
		else {
			tableRoot.setAttribute(TABLE_BORDER_MODEL, "collapse");
		}
		// table width
		if (table.getTableWidth() > 0) {
			tableRoot.setAttribute("width", UnitsOfMeasurement.twipToBest(table.getTableWidth()) );
		}

		// Word's content-based autofit sized these columns to hold their widest cell on
		// one line, so a line must not be re-broken by the width FOP charges for the
		// cell borders; WordLayoutFixups.cellLineWidth gives it back.  @since 17.1.0
		if (table.isContentSizedColumns() && WordLayoutFixups.isEnabled()) {
			tableRoot.setAttribute(WordLayoutFixups.HINT_CONTENT_SIZED, "1");
		}

		applyStartIndent(context, table, tableRoot);


		// Hebrew: columns appear in reverse order
		// see http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/bidiVisual.html
		// @since 3.0.2
		if ((table.getEffectiveTableStyle().getTblPr() != null) 
				&& (table.getEffectiveTableStyle().getTblPr().getBidiVisual()!=null) 
				&& (table.getEffectiveTableStyle().getTblPr().getBidiVisual().isVal()) ) {

			tableRoot.setAttribute("writing-mode", "rl-tb");
			
		}
				
	}

	/**
	 * Where the table's grid edge goes, as Word puts it.
	 *
	 * <p>Where the compatibility mode is below 15 (Word 2013), Word places the
	 * <em>text</em> of the first column at the text margin plus w:tblInd, so the
	 * grid edge itself sits one left cell margin further back: margin + tblInd -
	 * tblCellMar/left.  docx4j put the grid edge at margin + tblInd and then added
	 * the cell margin as padding, so such a table's content (and its overflow past
	 * the right margin) was one left cell margin - usually 108 twips = 5.4pt - too
	 * far right.  Measured against Word for tblInd 0 and 108 (CR-001, real
	 * documents and the table-indent-compat14 probe).</p>
	 *
	 * <p>Word 2013 changed this: in mode 15 the <em>grid edge</em> goes at margin +
	 * tblInd, and the text one cell margin further right again (measured, probe
	 * table-indent-compat15: first cell text at 77.8pt for tblInd 0 and 83.1pt for
	 * tblInd 108, against 72.0 and 77.3 in mode 14).  A document with no
	 * compatibilityMode setting is mode 12 - Word opens it in compatibility mode -
	 * and so takes the older rule.</p>
	 *
	 * <p><b>Modes 11 and 12 take it too</b>, measured on the table-grid-edge-compat12
	 * and -compat11 probes (w:tblInd 108, Word's default cell margins and the table's
	 * own w:tblCellMar 108): Word's first cell text is at 77.3pt in both, exactly as in
	 * mode 14, where the mode-15 geometry would put it at 83.1.  17.1.0 briefly
	 * restricted the shift to mode 14 alone, and then capped it at w:tblInd below mode
	 * 14, on the strength of one corpus document; the table-grid-edge-signed-compat12
	 * golden settled both.</p>
	 *
	 * <p><b>The shift is unconditional in every mode below 15</b>, whatever the sign of
	 * w:tblInd and whether or not the table has one.  Measured on
	 * table-grid-edge-signed-compat12: Word's first cell text is at 66.5pt for
	 * w:tblInd -108, at 54.0 for -360, and at 72.0 for no w:tblInd at all (fixed layout
	 * and autofit alike) on a 72pt margin - that is margin + tblInd exactly, so the grid
	 * edge is margin + tblInd - cellMargin throughout.  The cap min(shift, max(0, tblInd))
	 * 17.1.0 briefly took put them at 72.3 / 59.7 / 77.7.  Modes 14 and 15 of the same
	 * probe match the geometry already implemented.</p>
	 *
	 * <p>The corpus document behind that cap - mode 12, no w:tblInd, whose first row is a
	 * single w:gridSpan="3" cell holding a paragraph Word centres on 297.65pt, the exact
	 * centre of its 453.6pt text column - is a <em>content-autofit</em> table (w:tblW
	 * auto, every w:tcW auto), and what it really shows is where such a table's grid goes:
	 * Word's borders run 68.66..526.78 on a text column of 70.85..524.45, so the grid is
	 * one cell margin wider than the column at each end and it is the cell <em>content</em>
	 * that spans the column.  That is {@link #autofitGridAllowanceTwips}; with it the
	 * centre is the column's whatever the cell margin, and the shift needs no cap.</p>
	 *
	 * <p>A w:jc="center" table wider than the text column is a separate case: Word
	 * centres it, letting it overhang both margins, where we left-aligned it at the
	 * margin.  Then the grid edge is the negative half-overflow, and no cell margin
	 * is taken off (Word centres the grid, not the text).</p>
	 *
	 * <p><b>A right-aligned table</b> (w:jc right or end; start is left) puts its grid's end
	 * on the column's end, w:tblInd ignored, and below mode 15 one right cell margin past it,
	 * mirroring the left shift: measured (CR-041, probes table-align-survey and
	 * table-align-p0), a 4500-twip table's first cell text at 303.7pt in mode 15 and 309.2 in
	 * mode 14 on a 72..523.3 column, w:jc end and w:tblInd 1440 or -720 alike.  A table wider
	 * than the column keeps its end there and overhangs the left margin, off the page if need
	 * be.  docx4j drew every one of them at the left margin until 17.3.3.  Not a floating
	 * table, whose own position stands, nor a w:bidiVisual one, which Word places from the
	 * right (CR-041 phase 3).</p>
	 *
	 * <p>A centred or right-aligned table nested in a cell is placed against that cell's
	 * content, not the page's column ({@link WordLayoutFixups#nestedTableAlignment}): its
	 * alignment and width are stamped here for that pass.</p>
	 *
	 * <p><b>The borders</b>: the position is that of FOP's grid edge, on which FOP centres a
	 * collapsed border.  Word puts the left border's outer edge there in mode 15 (the right
	 * border's, right aligned), and the first column's text below 15, where the grid is the
	 * larger of the cell margin and half the border out from it (CR-044 phase 3).  Which edge
	 * is stamped here ({@link WordLayoutFixups#HINT_BORDER_EDGE}); the borders and the cells'
	 * margins are only resolved in the FO, so {@link WordLayoutFixups#tableBorderEdges} moves
	 * the table.</p>
	 *
	 * @since 17.0.5
	 */
	private void applyStartIndent(AbstractWmlConversionContext context, AbstractTableWriterModel table, Element tableRoot) {

		org.docx4j.wml.CTTblPrBase tblPr = table.getEffectiveTableStyle().getTblPr();

		org.docx4j.wml.JcEnumeration jc = tblPr == null || tblPr.getJc() == null ? null : tblPr.getJc().getVal();
		boolean centred = org.docx4j.wml.JcEnumeration.CENTER.equals(jc);
		boolean floating = tblPr != null && tblPr.getTblpPr() != null && floatingTablesEnabled();
		boolean bidiVisual = tblPr != null && tblPr.getBidiVisual() != null && tblPr.getBidiVisual().isVal();
		boolean rightAligned = !floating && !bidiVisual
				&& (org.docx4j.wml.JcEnumeration.RIGHT.equals(jc) || org.docx4j.wml.JcEnumeration.END.equals(jc));
		int width = table.getTableWidth();
		int available = writableWidthTwips(context);
		int indent;
		int gridShift = 0;
		/* A centred table is centred whether it is wider than the text column or
		 * narrower.  The test used to be width > available, so a table narrower than the
		 * column fell through to indent = 0 and sat at the left margin: measured on a
		 * corpus document whose one-column table carries w:tblPr/w:jc="center", Word puts
		 * the cell's "1" at x=174.3 and ours was at 75.7 - 99pt out, the whole table.
		 * (available - width) is negative for a wider table and positive for a narrower
		 * one, and half of it is the centring offset in both directions.  @since 17.1.0 */
		if (centred && width > 0 && available > 0) {
			indent = (available - width) / 2;
			stampAlignment(tableRoot, "center", width);
		} else if (rightAligned && width > 0 && available > 0) {
			indent = available - width;
			if (compatibilityMode(context) < 15) indent += rightCellMarginTwips(table, tblPr);
			stampAlignment(tableRoot, "right", width);
			if (WordLayoutFixups.isEnabled()) {
				tableRoot.setAttribute(WordLayoutFixups.HINT_BORDER_EDGE,
						compatibilityMode(context) < 15 ? "text-end" : "end");
			}
		} else {
			// Word ignores w:tblInd on a centred or right aligned table (as PropertyFactory does)
			indent = 0;
			if (!centred && !org.docx4j.wml.JcEnumeration.RIGHT.equals(jc)
					&& !org.docx4j.wml.JcEnumeration.END.equals(jc)) {
				org.docx4j.wml.TblWidth tblInd = tblPr == null ? null : tblPr.getTblInd();
				if (tblInd != null && tblInd.getW() != null
						&& (tblInd.getType() == null || "dxa".equals(tblInd.getType()))) {
					indent = tblInd.getW().intValue();
				}
				if (!bidiVisual && WordLayoutFixups.isEnabled()) {
					tableRoot.setAttribute(WordLayoutFixups.HINT_BORDER_EDGE,
							compatibilityMode(context) < 15 ? "text" : "start");
				}
			}
			int mode = compatibilityMode(context);
			if (mode < 15) {
				int shift = leftCellMarginTwips(table, tblPr) + cellSpacingIndentTwips(table, tblPr, mode);
				indent -= shift;
				// Word does not shift a table nested in a w:tc (see isNested); whether
				// this one is is not known until the FO is assembled, since in the XSLT
				// pathway the w:tbl reaching here was unmarshalled on its own.
				gridShift = shift;
				if (shift != 0) {
					tableRoot.setAttribute(WordLayoutFixups.HINT_GRID_SHIFT,
							UnitsOfMeasurement.twipToBest(shift));
				}
			} else {
				indent += cellSpacingIndentTwips(table, tblPr, mode);
			}
		}
		if (tblPr != null && tblPr.getTblpPr() != null && floatingTablesEnabled()) {
			indent = applyFloatingPosition(context, table, tableRoot, tblPr.getTblpPr(), indent, gridShift);
		}
		tableRoot.setAttribute("start-indent", UnitsOfMeasurement.twipToBest(indent));
	}

	/**
	 * Word puts a table nested in a {@code w:tc} on the containing cell's <em>content</em>
	 * edge and adds its own cell margin on top of that, so the mode-14 grid-edge shift
	 * must not be applied to it: measured on a mode-14 header (page margin 28.35pt, outer
	 * {@code w:tblInd} 108, cell margin 108), Word's clip for a nested table runs from
	 * 33.9 = 28.35 + 5.4 and its text lands at 39.1, where docx4j drew it at 34.0 - one
	 * cell margin left, on every cell of every nested table (45 of them in 11 corpus
	 * documents).  {@link WordLayoutFixups#nestedTableGridEdge} gives the shift back to
	 * the tables that turn out to be nested.
	 *
	 * <p>The shift is taken in every mode below 15 (measured: probes
	 * {@code table-grid-edge-compat11}, {@code -compat12} and {@code -compat14}), capped
	 * at {@code w:tblInd} below mode 14 - see {@link #applyStartIndent}.  Below mode 14
	 * that cap alone puts a nested table (which carries no {@code w:tblInd} of its own)
	 * on the containing cell's content edge, and this pass then has nothing to give
	 * back; in mode 14, where the shift is unconditional, it has.</p>
	 *
	 * @since 17.1.0
	 */
	/**
	 * What w:tblCellSpacing adds to a left-aligned table's indent.  The separate-border
	 * model's table border and padding (applyTableCustomAttributes) lie outside the content
	 * edge that start-indent places, so FOP hung them into the margin, where Word draws them
	 * inside the table.  From 15 Word's table edge is where the indent says, its first cell a
	 * whole gap (2 x the spacing) and the border's inner half further in, so the cells go in
	 * by the spacing (the padding) and half the table's left border: the value returned is
	 * added to the indent.  Below 15 Word sets the first cell's text on the margin plus the
	 * indent (&#xa7;6.1), so the table goes out by the spacing and the cell's border as well
	 * as by the cell margin: the value returned is added to that shift (which a table nested
	 * in a cell gives back, as Word shifts none).  Measured on table-cellspacing-pitch (28
	 * and 72 twips, 0.5pt borders, modes 14 and 15): docx4j's first text was 1.73 and 3.85pt
	 * left of Word's at 15, and 1.87 and 4.07pt right of it at 14.  @since 17.3.1
	 */
	private static int cellSpacingIndentTwips(AbstractTableWriterModel table, org.docx4j.wml.CTTblPrBase tblPr, int mode) {
		int spacing = table.getCellSpacingTwips();
		if (spacing < 0) return 0;
		int border = 0; // the table's left border in twips: all its lines, as Word lays them out (BorderLines, 17.3.8)
		org.docx4j.wml.TblBorders b = tblPr.getTblBorders();
		if (b != null && b.getLeft() != null && b.getLeft().getSz() != null
				&& b.getLeft().getVal() != null && b.getLeft().getVal() != org.docx4j.wml.STBorder.NONE
				&& b.getLeft().getVal() != org.docx4j.wml.STBorder.NIL) {
			border = (int) Math.round(org.docx4j.model.properties.BorderLines.widthPt(
					b.getLeft().getVal(), b.getLeft().getSz().intValue()) * 20);
		}
		return mode < 15 ? spacing + border : spacing + border / 2;
	}

	/** docx4j.convert.out.fo.tables.position (default true): whether a table's w:tblpPr
	 *  is honoured at all.  @since 17.1.0 */
	static boolean floatingTablesEnabled() {
		return WordLayoutFixups.isEnabled()
				&& org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.tables.position", true);
	}

	/** docx4j.convert.out.fo.tables.float (default true): whether a text-anchored floating
	 *  table becomes an fo:float with the text flowing beside it.  @since 17.1.0 */
	static boolean floatingTablesWrap() {
		return org.docx4j.Docx4jProperties.getProperty("docx4j.convert.out.fo.tables.float", true);
	}

	/** A table taking more than this share of the text column has no room for text beside
	 *  it, so it is left in the flow (where the text follows it, which is where Word's
	 *  wrapping puts it too).  Measured: a CV built out of twelve text-anchored tables,
	 *  one of which takes 73% of the column, has Word putting the next table below it,
	 *  never beside it - FOP will fit whatever it can in the rest of the band, which cost
	 *  that document a page and 0.03 of line parity. */
	private static final double FLOAT_MAX_SHARE = 0.6;

	/** On a renderer with sound float edges a wider table floats too, if at least this
	 *  much (twips: 2in) is left beside it.  Word puts single words in any sliver (probe
	 *  table-floating-offset-sides case 3: 41pt) and moves what does not fit below; FOP
	 *  overflows a word that does not fit its narrowed line instead, so with less room the
	 *  float costs lines (gate b182: 6705's 36pt and 54pt slivers -9, 1616's 22pt -11,
	 *  9832's 142pt -11, 8236's 1pt -2).  The 75% table of probe -wide-anchor-text (104pt
	 *  beside) is lost to this threshold until the fork can defer a line that does not fit
	 *  (CR-032 phase 2).  @since 17.3.2 */
	private static final int FLOAT_MIN_ROOM = 2880;

	/** On the docx4j renderer's Word layout with its rule for a wide block after a float
	 *  ({@link #floatsOnAnyRoom}) a wider table floats on this much (twips: 1pt) beside it.
	 *  Word sets nothing in less, and the renderer would set the anchor's first line there
	 *  (9832: two 518.75pt tables in a 518.8pt column, "August" in the 0.05pt beside them,
	 *  gate b313).  @since 17.3.6 */
	private static final int WORD_MIN_ROOM = 20;

	/** Whether a text-anchored table floats on any room beside it: the docx4j renderer's Word
	 *  layout (fork CR-031) sets in the room beside a float every word that fits, however
	 *  narrow the room, and takes the first that does not, with the rest of its paragraph,
	 *  below the float (probe float-gap-words, word-layout-rules &#xa7;6.8; the fork's r55), and
	 *  a block whose fixed width does not fit the room below it too (probe float-gap-tables:
	 *  Word's rule for a table, however its width is given; the fork's r57,
	 *  {@link FopCapabilities.Capability#WIDE_BLOCK_BELOW_FLOAT}).  The 2in bound
	 *  ({@link #FLOAT_MIN_ROOM}) is for a renderer that broke the word in the room instead, or
	 *  squeezed the table there.  @since 17.3.6 */
	static boolean floatsOnAnyRoom() {
		return WordLayoutFixups.extensionNamespace() != null
				&& FopCapabilities.has(FopCapabilities.Capability.WORD_LAYOUT)
				&& FopCapabilities.has(FopCapabilities.Capability.WIDE_BLOCK_BELOW_FLOAT);
	}

	/**
	 * A floating table (w:tblPr/w:tblpPr), as Word places it.
	 *
	 * <p><b>Horizontally</b> the frame is the page for {@code horzAnchor="page"} and the
	 * text column otherwise, and the table's <em>grid edge</em> goes at {@code tblpX}
	 * within it, or where {@code tblpXSpec} says (left / centre / right of the frame).
	 * Measured on the table-floating probe (mode 15, 72pt margins,
	 * {@code horzAnchor="margin" tblpX=4500}): Word's first cell text is at 302.7pt =
	 * 72 + 225 + one 5.4pt cell margin, so the grid edge is at the margin + tblpX with
	 * no compatibility-mode adjustment; and on a real cover page
	 * ({@code horzAnchor="margin" tblpXSpec="center"}, a 450.05pt table on a 594pt
	 * zero-margin page) Word's first cell text is at 77.8 = (594-450.05)/2 + 5.4.</p>
	 *
	 * <p><b>Vertically</b> only the positions Word measures from the page or the margin
	 * box are reproduced, since those are the ones XSL-FO can express: the table is then
	 * taken out of the flow into an absolutely positioned container (hints for
	 * {@link WordLayoutFixups#anchorFloatingTables}), which is what the cover pages and
	 * letterheads of the corpus need. {@code tblpY} against {@code vertAnchor="text"} -
	 * the common case, an offset from the paragraph the table is anchored to - leaves
	 * the table in the flow, because reserving its height there is what Word does only
	 * for a table too wide to have text beside it, and XSL-FO cannot wrap text around
	 * the rest.</p>
	 *
	 * @param indent the start-indent (twips, from the text margin) the non-floating
	 *        rules chose
	 * @return the start-indent to use
	 * @since 17.1.0
	 */
	private int applyFloatingPosition(AbstractWmlConversionContext context, AbstractTableWriterModel table,
			Element tableRoot, org.docx4j.wml.CTTblPPr tblpPr, int indent, int gridShift) {

		org.docx4j.model.structure.PageDimensions dims = pageDimensions(context);
		if (dims == null || dims.getPgSz() == null || dims.getPgSz().getW() == null
				|| dims.getPgSz().getH() == null || dims.getPgMar() == null) {
			return indent;
		}
		int pageW = dims.getPgSz().getW().intValue();
		int pageH = dims.getPgSz().getH().intValue();
		int marginLeft = intValue(dims.getPgMar().getLeft(), 0);
		int marginTop = intValue(dims.getPgMar().getTop(), 0);
		int marginBottom = intValue(dims.getPgMar().getBottom(), 0);
		int width = table.getTableWidth();

		// horizontal: the frame, then the grid edge within it
		boolean horzPage = org.docx4j.wml.STHAnchor.PAGE.equals(tblpPr.getHorzAnchor());
		int frameLeft = horzPage ? 0 : marginLeft;
		int frameWidth = horzPage ? pageW : dims.getWritableWidthTwips();
		Integer xInFrame = null;
		if (tblpPr.getTblpXSpec() != null) {
			switch (tblpPr.getTblpXSpec()) {
				case CENTER: xInFrame = width > 0 ? (frameWidth - width) / 2 : 0; break;
				case RIGHT: case OUTSIDE: xInFrame = width > 0 ? frameWidth - width : 0; break;
				default: xInFrame = 0; break; // left, inside
			}
		} else if (tblpPr.getTblpX() != null) {
			xInFrame = tblpPr.getTblpX().intValue();
		}
		org.docx4j.wml.CTTblPrBase tblPr = table.getEffectiveTableStyle().getTblPr();
		boolean bidiVisual = tblPr != null && tblPr.getBidiVisual() != null && tblPr.getBidiVisual().isVal();
		org.docx4j.wml.STXAlign xSpec = tblpPr.getTblpXSpec();
		org.docx4j.wml.JcEnumeration jc = tblPr == null || tblPr.getJc() == null ? null : tblPr.getJc().getVal();
		boolean textEdge = false;
		if (xInFrame != null || !horzPage) {
			/* Below mode 15 w:tblpX places the cell text, as the margin does in the flow: the
			 * grid edge is one cell margin left of it, and w:tblInd is added, where in mode 15
			 * the left border starts at w:tblpX and w:tblInd is ignored.  Measured on probe
			 * table-floating-x (Word's goldens of 5 November 2026, modes 12 and 14 alike): at
			 * tblpX 74.2 the text at 74.2 and the left rule at 68.4; with 10.8pt cell margins
			 * 74.2 and 63.1; with w:tblInd 566 102.5 and 96.8; the anchor's own indent changes
			 * nothing.  So what applyStartIndent worked out (w:tblInd less the shift) stands on
			 * the position; and the wrapper a float sits in is no cell, so the shift is not
			 * given back as a nested table's is (WordLayoutFixups.nestedTableGridEdge).  No
			 * w:tblpX is 0: Word's re-save drops a 0, and probe float-foot-edges' tables at the
			 * margin have their text on it at mode 12.  A w:jc or bidi table below mode 15 is
			 * not measured, nor one with no w:tblpX on the page.  @since 17.3.6
			 * w:tblpXSpec below mode 15, probe table-floating-xspec (Word's goldens of 5
			 * November 2026, mode 12 against 15): left is a w:tblpX of 0, the text on the frame's
			 * edge (72.0, the page's 0.0; 77.8 and 5.8 at mode 15).  Centre is the grid centred,
			 * as in mode 15 (text 228.1 at both, the frame the column or the page; 233.6 with
			 * 10.8pt cell margins), the shift not given back, and half a w:tblInd added, which
			 * mode 15 ignores (242.3 with 566, 228.1).  Right stands one cell margin further out
			 * than in mode 15 (384.4 against 378.6), which the give-back of the shift does.
			 * Inside and outside are not measured. */
			boolean below15 = compatibilityMode(context) < 15;
			textEdge = below15 && (xSpec == null || org.docx4j.wml.STXAlign.LEFT.equals(xSpec)) && !bidiVisual
					&& !org.docx4j.wml.JcEnumeration.CENTER.equals(jc) && !org.docx4j.wml.JcEnumeration.RIGHT.equals(jc)
					&& !org.docx4j.wml.JcEnumeration.END.equals(jc);
			// the frame's own position, with no grid-edge shift in it
			if (textEdge) {
				if (xInFrame != null) indent += frameLeft - marginLeft + xInFrame;
			} else if (xInFrame != null) {
				int halfTblInd = 0;
				if (below15 && org.docx4j.wml.STXAlign.CENTER.equals(xSpec) && !bidiVisual) {
					// the w:tblInd itself: a table of w:jc center has come here with its centring
					if (tblPr != null && tblPr.getTblInd() != null && tblPr.getTblInd().getW() != null
							&& (tblPr.getTblInd().getType() == null || "dxa".equals(tblPr.getTblInd().getType()))
							&& !org.docx4j.wml.JcEnumeration.CENTER.equals(jc)
							&& !org.docx4j.wml.JcEnumeration.RIGHT.equals(jc)
							&& !org.docx4j.wml.JcEnumeration.END.equals(jc)) {
						halfTblInd = tblPr.getTblInd().getW().intValue() / 2;
					}
					tableRoot.removeAttribute(WordLayoutFixups.HINT_GRID_SHIFT);
				}
				indent = frameLeft - marginLeft + xInFrame + halfTblInd;
				gridShift = 0;
			}
			/* and the edge of the table Word puts there (WordLayoutFixups.tableBorderEdges):
			 * in mode 15 the left border starts at w:tblpX (Word's goldens of probes
			 * table-floating and -negative: the left border from 297.0 and 72.0, FOP's half
			 * of it further left) and a centred table's grid is centred (-offset-sides, within
			 * 0.1pt); right is mirrored from the flow's rule.  @since 17.3.3 */
			if (xInFrame == null) {
				// no position stated: the table keeps the edge applyStartIndent gave it
			} else if (compatibilityMode(context) < 15 || bidiVisual || org.docx4j.wml.STXAlign.CENTER.equals(xSpec)
					|| !WordLayoutFixups.isEnabled()) {
				tableRoot.removeAttribute(WordLayoutFixups.HINT_BORDER_EDGE);
			} else {
				tableRoot.setAttribute(WordLayoutFixups.HINT_BORDER_EDGE,
						org.docx4j.wml.STXAlign.RIGHT.equals(xSpec) || org.docx4j.wml.STXAlign.OUTSIDE.equals(xSpec)
								? "end" : "start");
			}
		}

		/* as the docx states them, for a table that turns out to be nested in a cell (not known here, as for the grid
		 * shift), which Word places from the cell (WordLayoutFixups.inCellFloatingTables): "vertAnchor:tblpY:horzAnchor:
		 * tblpX:tblpXSpec", the offsets in twips.  @since 17.3.9 */
		tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_CELL,
				(tblpPr.getVertAnchor() == null ? "" : tblpPr.getVertAnchor().value()) + ":"
				+ (tblpPr.getTblpY() == null ? 0 : tblpPr.getTblpY().intValue()) + ":"
				+ (tblpPr.getHorzAnchor() == null ? "" : tblpPr.getHorzAnchor().value()) + ":"
				+ (tblpPr.getTblpX() == null ? 0 : tblpPr.getTblpX().intValue()) + ":"
				+ (tblpPr.getTblpXSpec() == null ? "" : tblpPr.getTblpXSpec().value()));

		// vertical: only a position measured from the page or the margin box takes the
		// table out of the flow
		boolean vertPage = org.docx4j.wml.STVAnchor.PAGE.equals(tblpPr.getVertAnchor());
		Integer topTwips = null;
		int[] frame = null;
		String align = null;
		if (tblpPr.getTblpYSpec() != null && !org.docx4j.wml.STYAlign.INLINE.equals(tblpPr.getTblpYSpec())) {
			// measured: a cover-page table with tblpYSpec="bottom" and no vertAnchor has
			// its last line at y=765.4 on an A4 page with a 70.9pt bottom margin, ie its
			// bottom edge on the bottom margin, so the frame is the margin box
			frame = vertPage ? new int[] { 0, pageH }
					: new int[] { marginTop, pageH - marginTop - marginBottom };
			switch (tblpPr.getTblpYSpec()) {
				case CENTER: align = "center"; break;
				case BOTTOM: case OUTSIDE: align = "after"; break;
				default: align = "before"; break; // top, inside
			}
		} else if (vertPage || org.docx4j.wml.STVAnchor.MARGIN.equals(tblpPr.getVertAnchor())) {
			/* No w:tblpY is 0: Word writes none for 0 (its re-save of probe
			 * table-floating-page-opener case 5, a page-anchored table it draws at the page's
			 * top edge), where docx4j took the table as text-anchored.  @since 17.3.3 */
			topTwips = (vertPage ? 0 : marginTop)
					+ (tblpPr.getTblpY() == null ? 0 : tblpPr.getTblpY().intValue());
		} else if (tblpPr.getTblpY() != null && tblpPr.getVertAnchor() == null
				&& marginTop + tblpPr.getTblpY().intValue() > pageH / 2) {
			/* No w:vertAnchor is the margin box, not the text: measured on
			 * table-floating-anchor case 5 (horzAnchor=margin tblpX=1000 tblpY=2000, no
			 * vertAnchor), where Word draws the table at y=173 = 72 (margin) + 100 (tblpY),
			 * below the whole of the paragraph after it.  But a positioned container reserves
			 * its band only in the lower half of the page (WordLayoutFixups.reservesItsBand),
			 * and in the upper half the text Word lays below the table ran over it: 3387
			 * (top 103pt) lost a page, 7490 (93pt) 26 lines (gate b182).  So the margin
			 * anchoring is taken only where the band is reserved; the rest keep the
			 * text-anchored treatment they had, until a float can start at an offset
			 * (CR-032 phase 1; the fork's float-offset). */
			topTwips = marginTop + tblpPr.getTblpY().intValue();
		}
		if (topTwips == null && frame == null) {
			// text-anchored: an fo:float at the anchor paragraph, text beside it; and its position, for touching
			// tables at one position, which Word draws over one another (WordLayoutFixups.overlapTouchingTextAnchored)
			tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_TEXT, (tblpPr.getHorzAnchor() == null ? "" : tblpPr.getHorzAnchor().value())
					+ ":" + tblpPr.getTblpX() + ":" + (tblpPr.getTblpXSpec() == null ? "" : tblpPr.getTblpXSpec().value())
					+ ":" + tblpPr.getTblpY() + ":" + (tblpPr.getVertAnchor() == null ? "" : tblpPr.getVertAnchor().value()));
			return floatBesideText(dims, tblpPr, tableRoot, indent, width, gridShift, textEdge);
		}
		if (width > 0 && dims.getWritableWidthTwips() > 0
				&& width <= FLOAT_MAX_SHARE * dims.getWritableWidthTwips()) {
			// text can fit beside it, which is what decides whether Word's wrapping is
			// worth reproducing where the table is mid-document (WordLayoutFixups)
			tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_NARROW, "true");
		}

		tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_LEFT,
				UnitsOfMeasurement.twipToBest(marginLeft + indent));
		// the distances Word keeps the text from it, for the fork's obstacles (CR-032 phase 5)
		tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_DIST,
				twips(tblpPr.getTopFromText()) + " " + twips(tblpPr.getBottomFromText()) + " "
				+ twips(tblpPr.getLeftFromText()) + " " + twips(tblpPr.getRightFromText()));
		if (topTwips != null) {
			tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_TOP, UnitsOfMeasurement.twipToBest(topTwips));
		} else {
			tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_FRAME,
					UnitsOfMeasurement.twipToBest(frame[0]) + " " + UnitsOfMeasurement.twipToBest(frame[1]));
			tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_ALIGN, align);
		}
		// the start-indent stands: the fixups zero it only where they do position the
		// table (which they decline to do for a table with text before it)
		return indent;
	}

	/** A twips value as a length, 0 where absent.  @since 17.3.3 */
	private static String twips(java.math.BigInteger v) {
		return UnitsOfMeasurement.twipToBest(v == null ? 0 : v.intValue());
	}

	/**
	 * A table anchored to the text (the default {@code w:vertAnchor="text"}, which is what
	 * 69 of the 74 {@code w:tblpPr} of the corpora say) sits beside the text: Word puts it
	 * {@code w:tblpY} below the top of the paragraph it is anchored to - the paragraph the
	 * {@code w:tbl} precedes - and flows that paragraph's text past it, narrowing only the
	 * lines the table's own band covers.
	 *
	 * <p>Measured on the table-floating probe (a 200pt table, {@code horzAnchor="margin"
	 * tblpX=4500 tblpY=1440}, in a 451.3pt column): Word's anchor paragraph starts at
	 * y=111.7 and the table's top edge is at 183.7 = 111.7 + 72, its first cell text at
	 * y=195.3 x=302.7 = 72 + 225 + 5.4; the anchor paragraph's own five lines run the full
	 * width above the table and the next paragraph's lines stop at 285.8, ie one
	 * {@code w:leftFromText} (9pt) short of the table.  docx4j laid the table out in the
	 * flow, which took the whole column width and pushed everything after it 102pt down
	 * the page.</p>
	 *
	 * <p>The FO is an {@code fo:float} at that point in the flow, at the edge the table is
	 * nearer, padded so the table sits where Word puts it and {@code w:leftFromText} /
	 * {@code w:rightFromText} away from the text ({@link WordLayoutFixups#anchorFloatingTables}
	 * builds it, the same machinery as an anchored picture, &#xa7;9.1).  FOP's floats are
	 * single-sided, so the text runs down one side only, where Word would run it down
	 * both; and a float begins at the line it is anchored at, so {@code tblpY} is padding
	 * above the table rather than a band the text flows past, which narrows the lines
	 * beside the padding too.</p>
	 *
	 * <p>Left in the flow, where the text follows the table instead of running beside it:
	 * a table which fills more than {@value #FLOAT_MAX_SHARE} of the column (nothing fits
	 * beside it, which is what Word's wrapping comes to as well), one whose horizontal
	 * position falls outside the text column (a page-anchored table in the margin), and a
	 * table in a section of more than one column, since FOP drops a float from a
	 * multi-column region silently.</p>
	 *
	 * @return the start-indent to use
	 * @since 17.1.0
	 */
	private int floatBesideText(org.docx4j.model.structure.PageDimensions dims,
			org.docx4j.wml.CTTblPPr tblpPr, Element tableRoot, int indent, int width, int gridShift, boolean textEdge) {

		int leftFromText = intValue(tblpPr.getLeftFromText(), 0);
		int rightFromText = intValue(tblpPr.getRightFromText(), 0);
		// a text-anchored table left in the flow keeps its w:tblpY (CR-032 phase 1): the
		// fixups lay it out as Word does, the lines that fit in the gap above the table
		if (tblpPr.getTblpY() != null && tblpPr.getTblpY().intValue() != 0) {
			tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_INFLOW_Y,
					UnitsOfMeasurement.twipToBest(tblpPr.getTblpY().intValue()));
		}
		if (!floatingTablesWrap()) return indent;
		int column = dims.getWritableWidthTwips();
		if (width <= 0 || column <= 0) return indent;
		if (dims.getColsNum() > 1) return indent;
		/* Which tables get text beside them.  On a renderer with sound float edges (the
		 * docx4j renderer from 2.11-docx4j.5, FopCapabilities.SIDE_FLOAT_EDGES) a table
		 * floats whenever any room is left beside it: Word puts single words in a 41pt
		 * sliver and the anchor's text beside a 75% table, and a full-width table (no room)
		 * is laid out in the flow exactly as Word lays it (probes table-floating-offset-sides
		 * case 3, -wide-anchor-text cases 1 and 3; CR-032 phase 1).  On Apache FOP the 60%
		 * rule stays, its float edges being what they are (§6.6 items 44, 45). */
		boolean edges = FopCapabilities.has(FopCapabilities.Capability.SIDE_FLOAT_EDGES);
		// fork CR-023: a line that does not fit beside the float is set at its foot, so any
		// room beside it will do, as in Word (CR-032 phase 2)
		/* Measured with the fork's float-overflow-below (gate b196 on r19): the rule leaves the
		 * sliver documents where the float left them (6705 240 lines against 249 in the flow,
		 * 1616 747 against 758, 9832 47 against 58, 8236 54 against 56), since the lines set at
		 * the float's foot re-flow with their paragraphs where Word's in-flow table simply
		 * precedes them; so the 2in bound stays, and the capability is not used here.  With
		 * the renderer's Word layout and its wide-block rule any room of 1pt will do
		 * (floatsOnAnyRoom; WordLayoutFixups still keeps in the flow a table that may cross a
		 * page break, or whose anchor falls beside an earlier float with no room for it). */
		int room = column - width - leftFromText - rightFromText;
		int minRoom = floatsOnAnyRoom() ? WORD_MIN_ROOM : FLOAT_MIN_ROOM;
		if (width > FLOAT_MAX_SHARE * column && !(edges && room >= minRoom)) {
			return indent;
		}
		/* Below mode 15 applyStartIndent has already moved the grid edge back by one cell
		 * margin (§6.1), which is about the grid and not about where Word puts the frame;
		 * a table with no w:tblpX therefore arrived here at -108 twips and was declined the
		 * float outright.  The band is measured from the unshifted position.  @since 17.1.0 */
		int bandStart = indent + gridShift;
		if (bandStart < 0 || bandStart + width > column) return indent;

		boolean right = bandStart + width / 2.0 > column / 2.0;
		int gridEdge = textEdge ? indent : bandStart; // where the grid stands; see applyFloatingPosition
		int padLeft = right ? leftFromText : gridEdge;
		int padRight = right ? column - gridEdge - width : rightFromText;
		int padTop = 0;
		if (tblpPr.getTblpY() != null && !org.docx4j.wml.STVAnchor.PAGE.equals(tblpPr.getVertAnchor())
				&& !org.docx4j.wml.STVAnchor.MARGIN.equals(tblpPr.getVertAnchor())) {
			padTop = Math.max(0, tblpPr.getTblpY().intValue());
		}
		tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_FLOAT, right ? "right" : "left");
		tableRoot.setAttribute(WordLayoutFixups.HINT_TBLP_PAD,
				UnitsOfMeasurement.twipToBest(textEdge ? padLeft : Math.max(0, padLeft)) + " "
				+ UnitsOfMeasurement.twipToBest(Math.max(0, padRight)) + " "
				+ UnitsOfMeasurement.twipToBest(padTop) + (textEdge ? " " + WordLayoutFixups.TBLP_TEXT_EDGE : ""));
		// the start-indent stands: the fixups zero it only where they do build the float
		return indent;
	}

	private static int intValue(java.math.BigInteger v, int fallback) {
		return v == null ? fallback : v.intValue();
	}

	private static org.docx4j.model.structure.PageDimensions pageDimensions(AbstractWmlConversionContext context) {
		try {
			return context.getSections().getCurrentSection().getPageDimensions();
		} catch (Exception e) {
			logger.debug("No section page dimensions: " + e.getMessage());
			return null;
		}
	}

	/** The document's w:compatSetting compatibilityMode (12 when it has none).
	 *  @since 17.0.5 */
	private static int compatibilityMode(AbstractWmlConversionContext context) {
		try {
			return org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart
					.getCompatibilityMode(context.getWmlPackage());
		} catch (Exception e) {
			logger.debug("No compatibility mode: " + e.getMessage());
			return 12;
		}
	}

	/**
	 * Below compatibility mode 15 the grid edge sits one left cell margin back from the
	 * text margin (see {@link #applyStartIndent}), and it is the cell <em>content</em>
	 * that spans the text column: measured on a mode-12 corpus table (w:tblW auto, every
	 * w:tcW auto, w:tcMar 41 twips) on a 70.85..524.45pt text column, Word's grid runs
	 * 68.66..526.78 - one cell margin outside the column at each end - so a paragraph its
	 * gridSpan row centres lands on 297.65pt, the column's own centre.  Sizing the grid to
	 * the column instead centred it on 292.25 and cost that document two of Word's fifteen
	 * pages, which is what the (now removed) cap on the shift was papering over.
	 *
	 * @since 17.1.0
	 */
	@Override
	protected int autofitGridAllowanceTwips(AbstractWmlConversionContext context,
			AbstractTableWriterModel table, org.docx4j.wml.CTTblPrBase tblPr) {
		if (compatibilityMode(context) >= 15) return 0;
		return 2 * leftCellMarginTwips(table, tblPr);
	}

	/**
	 * Below compatibility mode 15, the first cell's left margin and the last cell's right
	 * margin: the cell content spans the text column there, so a percentage width is of the
	 * column and those two (see {@link AbstractTableWriter#percentageBaseAllowanceTwips}).
	 *
	 * @since 17.3.3
	 */
	@Override
	protected int percentageBaseAllowanceTwips(AbstractWmlConversionContext context,
			AbstractTableWriterModel table, org.docx4j.wml.CTTblPrBase tblPr) {
		if (compatibilityMode(context) >= 15) return 0;
		return leftCellMarginTwips(table, tblPr) + rightCellMarginTwips(table, tblPr);
	}

	/**
	 * The left cell margin the grid edge is measured from, in twips: the <em>first
	 * cell's</em> own w:tcMar/w:left where it has one, else w:tblPr/w:tblCellMar/w:left
	 * (the table style's is already merged into the effective tblPr, and since 17.2.0
	 * that includes the built-in Normal Table's 108 wherever it applies), else none.
	 *
	 * <p>The first cell wins because it is that cell's text the shift puts on
	 * margin + w:tblInd: measured on a mode-12 corpus table whose cells carry
	 * w:tcMar w:left="41" while the table declares no w:tblCellMar, Word's grid runs
	 * 68.66..526.78 on a 70.85..524.45 text column - 2.19pt outside it at each end,
	 * which is the cell's 41 twips (2.05pt) and not the default 108 (5.4pt).</p>
	 */
	private static int leftCellMarginTwips(AbstractTableWriterModel table,
			org.docx4j.wml.CTTblPrBase tblPr) {
		Integer own = firstCellLeftMarginTwips(table);
		if (own != null) return own.intValue();
		return leftCellMarginTwips(tblPr);
	}

	/** w:tcMar/w:left (or w:start, which Word reads over it: CellMargins) on the table's very first cell, or null
	 *  where it declares none. */
	private static Integer firstCellLeftMarginTwips(AbstractTableWriterModel table) {
		try {
			if (table == null || table.getRows() == null || table.getRows().isEmpty()) return null;
			org.docx4j.model.table.TableModelRow row = table.getRows().get(0);
			if (row == null || row.size() == 0) return null;
			org.docx4j.model.table.TableModelCell cell = row.get(0);
			if (cell == null || cell.getTcPr() == null || cell.getTcPr().getTcMar() == null) return null;
			org.docx4j.wml.TblWidth left = org.docx4j.model.table.CellMargins.left(cell.getTcPr().getTcMar());
			if (left == null || left.getW() == null) return null;
			if (left.getType() != null && !"dxa".equals(left.getType())) return null;
			return Integer.valueOf(left.getW().intValue());
		} catch (Exception e) {
			logger.debug("No first-cell margin: " + e.getMessage());
			return null;
		}
	}

	private static int leftCellMarginTwips(org.docx4j.wml.CTTblPrBase tblPr) {
		if (tblPr != null && org.docx4j.model.table.CellMargins.left(tblPr.getTblCellMar()) != null) {
			org.docx4j.wml.TblWidth left = org.docx4j.model.table.CellMargins.left(tblPr.getTblCellMar());
			if (left.getW() != null && (left.getType() == null || "dxa".equals(left.getType()))) {
				return left.getW().intValue();
			}
		}
		// the built-in Normal Table's 108 is in the effective tblPr where it applies (17.2.0); none otherwise
		return 0;
	}

	/** The alignment and width {@link WordLayoutFixups#nestedTableAlignment} needs, should
	 *  this table turn out to be nested in a cell.  @since 17.3.3 */
	private static void stampAlignment(Element tableRoot, String align, int widthTwips) {
		tableRoot.setAttribute(WordLayoutFixups.HINT_TABLE_ALIGN, align);
		tableRoot.setAttribute(WordLayoutFixups.HINT_TABLE_WIDTH, UnitsOfMeasurement.twipToBest(widthTwips));
	}

	/**
	 * The right cell margin a right-aligned table overhangs the column's end by below mode
	 * 15: w:tcMar/w:right on the first row's last cell, else w:tblCellMar/w:right, as
	 * {@link #leftCellMarginTwips(AbstractTableWriterModel, org.docx4j.wml.CTTblPrBase)} is
	 * for the left.  @since 17.3.3
	 */
	private static int rightCellMarginTwips(AbstractTableWriterModel table,
			org.docx4j.wml.CTTblPrBase tblPr) {
		try {
			if (table != null && table.getRows() != null && !table.getRows().isEmpty()) {
				org.docx4j.model.table.TableModelRow row = table.getRows().get(0);
				for (int c = row == null ? -1 : row.size() - 1; c >= 0; c--) {
					org.docx4j.model.table.TableModelCell cell = row.get(c);
					if (cell == null || cell.isDummy()) continue;
					if (cell.getTcPr() != null && cell.getTcPr().getTcMar() != null) {
						org.docx4j.wml.TblWidth right = org.docx4j.model.table.CellMargins.right(cell.getTcPr().getTcMar());
						if (right != null && right.getW() != null
								&& (right.getType() == null || "dxa".equals(right.getType()))) {
							return right.getW().intValue();
						}
					}
					break;
				}
			}
		} catch (Exception e) {
			logger.debug("No last-cell margin: " + e.getMessage());
		}
		if (tblPr != null && org.docx4j.model.table.CellMargins.right(tblPr.getTblCellMar()) != null) {
			org.docx4j.wml.TblWidth right = org.docx4j.model.table.CellMargins.right(tblPr.getTblCellMar());
			if (right.getW() != null && (right.getType() == null || "dxa".equals(right.getType()))) {
				return right.getW().intValue();
			}
		}
		return 0;
	}

	private static int writableWidthTwips(AbstractWmlConversionContext context) {
		try {
			return context.getSections().getCurrentSection().getPageDimensions().getWritableWidthTwips();
		} catch (Exception e) {
			logger.debug("No section page dimensions: " + e.getMessage());
			return -1;
		}
	}

	/** docx4j.convert.out.fo.tables.minimumAtBreakOpportunities: whether the autofit
	 *  sizer takes a cell's minimum width to be its widest run between the line
	 *  manager's break opportunities ({@link BreakOpportunities})
	 *  - a URL measured to its {@code ?} and its hyphens, where it will be broken - or,
	 *  {@code false}, its widest white-space-delimited token, as 17.1.0 measured.
	 *  @since 17.2.0 */
	public static final String MINIMUM_AT_BREAK_OPPORTUNITIES = "docx4j.convert.out.fo.tables.minimumAtBreakOpportunities";

	private static boolean minimumAtBreakOpportunities() {
		return org.docx4j.Docx4jProperties.getProperty(MINIMUM_AT_BREAK_OPPORTUNITIES, true);
	}

	/**
	 * Measure the cell's converted FO content: every span carries the physical
	 * font-family and (via its ancestors) the font-size that FOP will use, so the
	 * widths are FOP's own.  The minimum is the widest run between the line manager's
	 * break opportunities - UAX #14 as FOP applies it, with Word's solidus rules
	 * ({@link BreakOpportunities}), so that the
	 * measurement agrees with the engine that lays the text out.  Until 17.2.0 it was
	 * the widest white-space-delimited token: a 117-character URL which Word and the
	 * line manager both break after its {@code ?} and its hyphens was measured whole,
	 * its column sized to it (286pt where Word gives 216) and the column beside it
	 * starved to 44pt (Word: 77), which then broke a word a letter to a line.  A unit
	 * may run across spans, since FOP's text managers cannot break at the seam of two
	 * fo:inlines; nested tables and leaders end one.
	 *
	 * @since 17.0.5
	 */
	@Override
	protected double[] measureCellContent(AbstractWmlConversionContext context, org.docx4j.convert.out.common.writer.AbstractTableWriterModelCell cell) {
		Node content = cell.getContent();
		if (content == null) return new double[] { 0, 0, 0 };
		double[] out = new double[3];   // {min, max, widest picture}
		org.docx4j.fonts.Mapper mapper = context.getWmlPackage() == null ? null
				: context.getWmlPackage().getFontMapper();
		boolean atBreaks = minimumAtBreakOpportunities();
		NodeList children = content.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			if (children.item(i) instanceof Element) measureBlockTree((Element) children.item(i), out, mapper, atBreaks);
		}
		return out;
	}

	/**
	 * One paragraph's measurement in progress: the widest unit so far, the whole
	 * content on one line, the unit being built, the ordinary spaces after it (dropped
	 * if a break comes next), and the widest picture, which cannot be squeezed.
	 * @since 17.2.0
	 */
	private static final class LineMeasure {
		double maxUnit, total, unit, pendingSpace, widestPicture;

		/** A break opportunity: the unit is complete, and the spaces after it fall at
		 *  the line end, where FOP drops them. */
		void endUnit() {
			maxUnit = Math.max(maxUnit, unit);
			unit = 0;
			pendingSpace = 0;
		}

		/** A character that stays with the unit - and so do the spaces before it that
		 *  no break separated from it (the space before a lone solidus, say). */
		void add(double w) {
			unit += pendingSpace + w;
			pendingSpace = 0;
		}

		double widest() {
			return Math.max(maxUnit, unit);
		}
	}

	private static void measureBlockTree(Element el, double[] out, org.docx4j.fonts.Mapper mapper, boolean atBreaks) {
		String ln = el.getLocalName();
		if ("table".equals(ln)) {
			// a nested table: treat as unbreakable at its own width if known, else ignore
			String w = el.getAttribute("width");
			double pt = org.docx4j.convert.out.fo.WordLayoutFixups.lengthPt(w);
			out[0] = Math.max(out[0], pt);
			out[1] = Math.max(out[1], pt);
			return;
		}
		if ("block".equals(ln) || "list-block".equals(ln) || "block-container".equals(ln)) {
			// a paragraph (or a container of them): measure its inline content as one line
			LineMeasure line = new LineMeasure();
			measureInline(el, line, true, mapper, atBreaks);
			out[0] = Math.max(out[0], line.widest());
			out[1] = Math.max(out[1], line.total);
			if (out.length > 2) out[2] = Math.max(out[2], line.widestPicture);
			return;
		}
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			if (children.item(i) instanceof Element) measureBlockTree((Element) children.item(i), out, mapper, atBreaks);
		}
	}

	/** Walk inline content; nested blocks (paragraphs inside a list item) each count as a line. */
	private static void measureInline(Element el, LineMeasure line, boolean top, org.docx4j.fonts.Mapper mapper, boolean atBreaks) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE) {
				// consecutive text nodes are one FOText to FOP (FObjMixed appends
				// characters until a child element flushes them), so one text here
				StringBuilder text = new StringBuilder(n.getNodeValue());
				while (i + 1 < children.getLength() && children.item(i + 1).getNodeType() == Node.TEXT_NODE) {
					text.append(children.item(++i).getNodeValue());
				}
				measureText(text, fontFor(el, mapper), sizeFor(el), line, atBreaks);
			} else if (n instanceof Element) {
				Element c = (Element) n;
				String ln = c.getLocalName();
				if ("external-graphic".equals(ln) || "instream-foreign-object".equals(ln)) {
					/* An image (or an equation) is a word of its own, and Word's autofit
					 * sizes the column to it: a cell holding nothing but a picture used to
					 * measure zero and collapse to its cell margins, which in a table where
					 * every w:tcW is auto left the text columns to take the whole width, one
					 * word per line.  An anchored picture is taken out of the flow (see
					 * WordLayoutFixups), so it does not widen anything. */
					line.endUnit();
					double gw = c.hasAttribute(org.docx4j.model.images.WordXmlPictureE20.HINT_ANCHOR) ? 0
							: graphicWidthPt(c);
					if (gw > 0) {
						line.maxUnit = Math.max(line.maxUnit, gw);
						line.total += gw;
						line.widestPicture = Math.max(line.widestPicture, gw);   // a picture cannot be squeezed
					}
				} else if ("leader".equals(ln) || "table".equals(ln)) {
					line.endUnit();
				} else if ("block".equals(ln) && !top) {
					LineMeasure inner = new LineMeasure();
					measureInline(c, inner, false, mapper, atBreaks);
					line.maxUnit = Math.max(line.maxUnit, inner.widest());
					line.total = Math.max(line.total, inner.total);
					line.widestPicture = Math.max(line.widestPicture, inner.widestPicture);
				} else {
					measureInline(c, line, false, mapper, atBreaks);
				}
			}
		}
	}

	/** The rendered width of an fo:external-graphic / fo:instream-foreign-object, in points. @since 17.0.5 */
	private static double graphicWidthPt(Element g) {
		String w = g.getAttribute("content-width");
		if (w.length() == 0) w = g.getAttribute("width");
		if (w.endsWith("px")) {
			// AbstractWordXmlPicture writes the picture's size in points but labels the
			// unit px, and FOP's default source resolution is 72dpi, so here a px is a point
			try {
				return Double.parseDouble(w.substring(0, w.length() - 2))
						+ WordLayoutFixups.lengthPt(g.getAttribute("padding-left"))
						+ WordLayoutFixups.lengthPt(g.getAttribute("padding-right"));
			} catch (NumberFormatException e) {
				return 0;
			}
		}
		// a picture drawn inset in its frame carries the rest as padding (CR-029)
		return WordLayoutFixups.lengthPt(w) + WordLayoutFixups.lengthPt(g.getAttribute("padding-left"))
				+ WordLayoutFixups.lengthPt(g.getAttribute("padding-right"));
	}

	/**
	 * Measure one text node's characters into the line.  With {@code atBreaks} the
	 * unit ends wherever {@link BreakOpportunities#breakBefore}
	 * says a line may break; a run of ordinary spaces is held back and dropped when a
	 * break follows it (FOP drops that glue at the line end, and with the default
	 * white-space-treatment the next line starts flush), or counted into the unit when
	 * none does - the space before a lone solidus, say.  A trailing run of spaces is a
	 * break: FOP's text manager gives the whitespace that ends an FOText a break
	 * opportunity unconditionally.  Without {@code atBreaks} any white space ends the
	 * unit, as 17.1.0 measured.  A zero-width space (U+200B, U+2060, U+FEFF) is zero
	 * wide in either mode, as FOP has it, rather than the half em a font without the
	 * glyph would otherwise be charged.
	 */
	private static void measureText(CharSequence text, org.docx4j.fonts.PhysicalFont pf, double sizePt,
			LineMeasure line, boolean atBreaks) {
		org.docx4j.fonts.fop.fonts.Typeface tf = org.docx4j.fonts.TextMeasurer.typeface(pf);
		boolean[] brk = atBreaks ? BreakOpportunities.breakBefore(text) : null;
		int n = text.length();
		for (int i = 0; i < n; ) {
			int cp = Character.codePointAt(text, i);
			int at = i;
			i += Character.charCount(cp);
			double w = org.apache.fop.util.CharUtilities.isZeroWidthSpace(cp) ? 0
					: org.docx4j.fonts.TextMeasurer.glyphWidthPt(tf, cp, sizePt);
			line.total += w;
			if (brk == null) {
				if (Character.isWhitespace(cp)) line.endUnit(); else line.add(w);
				continue;
			}
			if (brk[at]) line.endUnit();
			if (cp == ' ' || cp == '\t') {
				line.pendingSpace += w;
			} else if (org.apache.fop.util.CharUtilities.isExplicitBreak(cp)) {
				line.endUnit();
			} else {
				line.add(w);
			}
		}
		if (brk != null && line.pendingSpace > 0) line.endUnit();
	}

	/**
	 * The face FOP will set this element's text in: the nearest {@code font-family}
	 * names the family (RunFontSelector writes the regular face's name for all four
	 * faces), and the nearest {@code font-weight} and {@code font-style} pick the
	 * face, resolved as FOP's own configuration resolves them.  Until 17.2.0 only the
	 * family was consulted, so every bold cell was measured in the regular face -
	 * 79.6pt for a heading FOP then drew at 89.1 - and the columns of a table with bold
	 * headings were split some 11-13% narrow, with the difference handed to a
	 * neighbour whose text then stayed on one line where Word wraps it.  A family
	 * without the face is measured, as it is drawn, in the regular one.  The family is
	 * the document's where it embeds one of that name ({@link ConversionFonts}, 17.3.9);
	 * until then a column whose text was set in such a font was sized without it.
	 */
	/** Package-private since 17.2.0: XsltFOFunctions measures a numbering label with it. */
	static org.docx4j.fonts.PhysicalFont fontFor(Element el, org.docx4j.fonts.Mapper mapper) {
		org.docx4j.fonts.PhysicalFont regular = null;
		boolean familySeen = false, weightSeen = false, styleSeen = false;
		boolean bold = false, italic = false;
		for (Node n = el; n instanceof Element && !(familySeen && weightSeen && styleSeen); n = n.getParentNode()) {
			Element e = (Element) n;
			if (!familySeen) {
				String f = e.getAttribute("font-family");
				if (f != null && f.length() > 0) {
					familySeen = true;
					regular = ConversionFonts.physicalFontNamed(f, mapper);
				}
			}
			if (!weightSeen) {
				String w = e.getAttribute("font-weight");
				if (w != null && w.length() > 0) {
					weightSeen = true;
					bold = isBoldWeight(w);
				}
			}
			if (!styleSeen) {
				String s = e.getAttribute("font-style");
				if (s != null && s.length() > 0) {
					styleSeen = true;
					italic = "italic".equalsIgnoreCase(s) || "oblique".equalsIgnoreCase(s);
				}
			}
		}
		if (regular == null || (!bold && !italic)) return regular;
		org.docx4j.fonts.PhysicalFont face = org.docx4j.fonts.fop.util.FopConfigUtil.renderedFace(mapper, regular, bold, italic);
		return face == null ? regular : face;
	}

	/** "bold", "bolder", or a number FOP resolves to the bold face (it tries 700 and up before
	 *  400 for anything over 500). */
	static boolean isBoldWeight(String w) {
		w = w.trim();
		if ("bold".equalsIgnoreCase(w) || "bolder".equalsIgnoreCase(w)) return true;
		try {
			return Integer.parseInt(w) >= 600;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	static double sizeFor(Element el) {
		for (Node n = el; n instanceof Element; n = n.getParentNode()) {
			String f = ((Element) n).getAttribute("font-size");
			if (f != null && f.length() > 0) return org.docx4j.convert.out.fo.WordLayoutFixups.lengthPt(f);
		}
		return 11;
	}

	@Override
	protected void applyColumnCustomAttributes(AbstractWmlConversionContext context, AbstractTableWriterModel table, TransformState transformState, Element column, int columnIndex, int columnWidth) {
                column.setAttribute("column-number", Integer.toString(columnIndex + 1));
		if (columnWidth > -1) {
			int cellSpacing = table.getCellSpacingTwips(); // as the border model reads it (17.3.8)
			if (cellSpacing > 0 && !table.isContentSizedColumns()) {
				// Word: a cell is its grid column less a whole gap (2 x the spacing), and a
				// column on the table's edge also holds the outer gap's other half: an
				// interior cell is gridCol - 2 x spacing, an outer one gridCol - 3 x spacing.
				// FOP's separate model takes one gap per column and puts half a gap at each
				// edge, which the table's padding makes whole, so only a column on an edge
				// gives up the spacing, once for each edge it touches.  Measured on
				// table-cellspacing-pitch (six 1500-twip columns, 28 and 72 twips, modes 14
				// and 15): Word's re-saved grid is 1548/1476/1476/1476/1476/1548 for 72
				// twips, its cells' content edges keep that pitch (73.8pt), and the table
				// stays 9000 twips; taking the spacing off every column, as docx4j did from
				// 17.0.5 (measured then on two columns, both outer), drew every interior
				// column 3.6pt narrow, 14.4pt short by the sixth.  @since 17.3.1
				//
				// Only against a *grid* width, which is what includes the gaps.  A
				// content-autofit width is built from the measured content plus w:tblCellMar
				// and never had the gap in it, so taking it out here charged the spacing a
				// second time: measured on a w:tblW auto letterhead with
				// <w:tblCellSpacing w:w="15"/>, w:tblCellMar 15 and one 2799-twip grid
				// column, the autofit width 2736tw (136.8pt) became a 136.05pt column and,
				// less the cell's own 0.75pt of padding either side, a 134.57pt measure,
				// where the cell's one line needs 135.3 and is one line in Word.
				// 136.8 - the 1.5pt of border-separation is exactly Word's 135.3.
				// (@since 17.1.0)
				int edges = (columnIndex == 0 ? 1 : 0) + (columnIndex == table.getColCount() - 1 ? 1 : 0);
				columnWidth = Math.max(1, columnWidth - edges * cellSpacing);
			}
	        column.setAttribute("column-width", UnitsOfMeasurement.twipToBest(columnWidth) );
		}
	}
  	
  	@Override
	protected void applyTableCellCustomAttributes(AbstractWmlConversionContext context, AbstractTableWriterModel table, 
			TransformState transformState, 
			TableModelCell tableCell, Element cellNode, boolean isHeader, boolean isDummyCell) {
  		
  		if (isDummyCell) {
			cellNode.setAttribute("border-style", "none");
			cellNode.setAttribute("background-color", "transparent");
			cellNode.appendChild(cellNode.getOwnerDocument().createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block"));
			return;
			/* return prevents

				 org.apache.fop.fo.ValidationException: The column-number or number of cells in the row overflows the number of fo:table-columns specified for the table. 
					at org.apache.fop.events.ValidationExceptionFactory.createException(ValidationExceptionFactory.java:38)
					at org.apache.fop.events.EventExceptionManager.throwException(EventExceptionManager.java:58)
					at org.apache.fop.events.DefaultEventBroadcaster$1.invoke(DefaultEventBroadcaster.java:175)
					at $Proxy37.tooManyCells(Unknown Source)
					at org.apache.fop.fo.flow.table.TableCellContainer.addTableCellChild(TableCellContainer.java:75)
					
				review whether this is the correct fix.
					
			*/
  		}
  		
		if (tableCell.getExtraCols() > 0) {
			
			cellNode.setAttribute("number-columns-spanned", Integer.toString(tableCell.getExtraCols() + 1));
			
		}
		if (tableCell.getExtraRows() > 0) {
			cellNode.setAttribute("number-rows-spanned", Integer.toString(tableCell.getExtraRows() + 1));
		}
		hideMark(tableCell);
  	}

	/**
	 * {@code docx4j.convert.out.fo.tables.hideMark} (default {@code true}): a cell with
	 * {@code w:hideMark} whose last paragraph paints nothing takes no line for it, as
	 * Word sizes the row.  {@code false} gives the mark its line, as 17.1.0 did.
	 * @since 17.2.0
	 */
	public static final String HIDE_MARK = "docx4j.convert.out.fo.tables.hideMark";

	/**
	 * <b>{@code w:hideMark}: the cell mark's height is ignored when the row is sized</b>
	 * (ECMA-376 17.4.23).  Word writes it on every cell of a table it imports from HTML,
	 * and an empty row of such cells is then as tall as its margins and borders alone.
	 * Measured on the {@code table-hidemark} probe (cell margins 15 twips, 12pt marks):
	 * three empty rows with the flag are 8.4pt together, 2.8 each, and the same with 6pt
	 * marks is identical - the mark's size plays no part; with 15 twips of cell spacing
	 * 5pt each; without the flag a full 13.8pt line each; a cell with text and the flag
	 * is unchanged.  A corpus letter template's three empty rows are 25.9pt in Word (its
	 * own margins, spacing and borders) and were 41.4 in docx4j, at four places in each
	 * of two documents, each a page too long.  107 corpus documents carry the flag on
	 * 13,977 cells, 1,792 of them empty.
	 *
	 * <p>The cell's last paragraph is the one whose mark is the cell mark.  Where it
	 * paints nothing - white space only, no graphic, leader or field - its block is
	 * taken out of the cell's content before it is written, so the row is sized by the
	 * cell's padding and borders (and a cell left with no block gets FOP's empty one
	 * from {@code WordLayoutFixups.blockForEmptyCell}).  Earlier empty paragraphs of the
	 * cell keep their lines: only the mark is hidden.</p>
	 *
	 * @since 17.2.0
	 */
	private static void hideMark(TableModelCell tableCell) {
		if (tableCell.isDummy() || tableCell.getTcPr() == null) return;
		org.docx4j.wml.BooleanDefaultTrue flag = tableCell.getTcPr().getHideMark();
		if (flag == null || !flag.isVal()) return;
		if (!org.docx4j.Docx4jProperties.getProperty(HIDE_MARK, true)) return;
		Node content = ((AbstractTableWriterModelCell) tableCell).getContent();
		if (content == null) return;
		Element last = null;
		NodeList kids = content.getChildNodes();
		for (int i = 0; i < kids.getLength(); i++) {
			Node n = kids.item(i);
			if (n.getNodeType() != Node.ELEMENT_NODE) continue;
			String name = localName((Element) n);
			if ("block".equals(name) || "list-block".equals(name) || "table".equals(name) || "block-container".equals(name)) last = (Element) n;
		}
		if (last == null || !"block".equals(localName(last))) return;
		if (paintsAnything(last)) return;
		content.removeChild(last);
	}

	/** Whether anything in this block paints: text other than white space, or any
	 *  element which is not an inline wrapper. */
	private static boolean paintsAnything(Element el) {
		NodeList children = el.getChildNodes();
		for (int i = 0; i < children.getLength(); i++) {
			Node n = children.item(i);
			if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) {
				String t = n.getNodeValue();
				if (t == null) continue;
				for (int k = 0; k < t.length(); k++) {
					char c = t.charAt(k);
					if (!Character.isWhitespace(c) && c != '\u00a0' && c != '\u200b' && c != '\ufeff') return true;
				}
				continue;
			}
			if (n.getNodeType() != Node.ELEMENT_NODE) continue;
			String name = localName((Element) n);
			if ("inline".equals(name) || "basic-link".equals(name) || "wrapper".equals(name) || "bidi-override".equals(name)) {
				if (paintsAnything((Element) n)) return true;
				continue;
			}
			return true;
		}
		return false;
	}
	
  	@Override
  	protected void applyTableRowContainerCustomAttributes(AbstractWmlConversionContext context, AbstractTableWriterModel table, 
  			TransformState transformState, 
  			Element rowContainer, boolean isHeader) {
  		
  		// since start-indent is inherited, we need to counteract any setting on the table itself
  		// see http://stackoverflow.com/questions/12391778/shift-a-fop-table-to-the-right
  		rowContainer.setAttribute("start-indent", "0in");
  		// end-indent likewise: a table given a negative one (a merged continuous section
  		// carrying its own page margins, ConversionSectionWrapperFactory) passed it down to
  		// every paragraph in every cell, which then ran that far past the cell's edge.
  		// @since 17.1.0
  		rowContainer.setAttribute("end-indent", "0in");

  	}

	/**
	 * {@code docx4j.convert.out.fo.tables.rowKeepWithNext} (default {@code true}): a row
	 * whose first paragraph carries {@code w:keepNext} is kept with the next row, and
	 * the last such row keeps the table with the paragraph after it, as Word does.
	 * {@code false} restores 17.1.0, where the keep lived only on the cells' blocks and
	 * FOP dropped it at the table's last row.  See {@link #applyTableRowCustomAttributes}.
	 * @since 17.2.0
	 */
	public static final String ROW_KEEP_WITH_NEXT = "docx4j.convert.out.fo.tables.rowKeepWithNext";

	/**
	 * {@code docx4j.convert.out.fo.tables.headerRowKeptWhole} (default {@code true}): a repeated header row
	 * ({@code w:tblHeader}, among the table's first rows) is kept whole, {@code keep-together.within-page="always"},
	 * as {@code w:cantSplit} keeps a row, because Word never divides one.
	 * <ul>
	 * <li>gold-w16, table-header-row-at-foot (Word 16.0.20326.20440, modes 14 and 15): a three-line header row
	 * without {@code w:cantSplit}, starting where one or two of its lines fit, moved whole to the next page, where
	 * the same row plain split 1+2 and 2+1.</li>
	 * <li>gold-w13: 5fbd8a7228's header row, taller than the page and without {@code w:cantSplit}, was set whole on
	 * a fresh page as a kept row is; the renderer's rules for a kept row taller than the page then apply.</li>
	 * </ul>
	 * {@code false} leaves header rows unkept, as before 17.3.9.  See {@link #applyTableRowCustomAttributes}.
	 * @since 17.3.9
	 */
	public static final String HEADER_ROW_KEPT_WHOLE = "docx4j.convert.out.fo.tables.headerRowKeptWhole";

	/**
	 * <b>A row whose first paragraph keeps with the next keeps with the next row; the
	 * last such row keeps the table with what follows it.</b>  Word has no row-level keep:
	 * the paragraph's {@code w:keepNext} does the work.  Measured on the
	 * {@code table-row-keepnext} probe, Word consults the <b>first paragraph of the
	 * row's first cell</b> and nothing else: a row whose first cell's paragraph keeps and
	 * whose last cell's does not is kept (R2, the whole table moves to the next page);
	 * one whose last cell's paragraph keeps and whose first cell's does not is not (R3,
	 * its first row stays behind); nor is one whose first cell's <i>second</i> paragraph
	 * keeps while its first does not, though every other paragraph of the row keeps (R4).
	 * Applied to the last row it keeps the table with the paragraph after the table
	 * (R5), and a one-row table holding a kept table and a keeping paragraph moves
	 * whole (R6).
	 *
	 * <p>docx4j writes {@code w:keepNext} as {@code keep-with-next="always"} on each
	 * paragraph's {@code fo:block}.  Between two rows FOP honours that: the cell's last
	 * block's keep becomes the cell's ({@code TableCellLayoutManager}), the cells' the
	 * step's ({@code TableStepper}), so the penalty between the rows is infinite.  At the
	 * <b>last row</b> it is lost: {@code TableContentLayoutManager} removes the break
	 * element after the last row group ("the breaking after the table will be handled by
	 * TableLM"), and what the table's layout manager passes on is the last
	 * <i>row's</i> own {@code keep-with-next} ({@code RowGroupLayoutManager}), never its
	 * cells'.  So a table whose last row keeps with next could break from the paragraph
	 * after it, and a nested table from the rest of its cell.</p>
	 *
	 * <p>Measured on a 311-page report of 1,183 tables and 10,188 {@code w:keepNext}, most
	 * of them six-row tables every paragraph of which keeps with the next and the last row
	 * with an empty paragraph after the table.  docx4j gave the document 277 pages: our
	 * pages began with the invisible paragraph Word kept on the page before 22 times to
	 * Word's twice, and with the kept unit that much shorter it fit the remaining space
	 * where Word's did not - Word pushed a unit to the next page, leaving its space unused,
	 * some 170 times to our 59.  Word's kept units are the table <i>and</i> the paragraph
	 * after it.</p>
	 *
	 * <p>The rule marks the {@code fo:table-row} itself {@code keep-with-next="always"}
	 * where the first block of the row's first cell carries it - a paragraph by its block,
	 * a numbered paragraph by its list body's block, a nested table by its own first row
	 * (which this rule marked when that table was written, so the keep climbs through the
	 * cell of the table it sits in).  Header rows are not marked with next: a repeated header keeps
	 * with the row after it by construction.  They are kept whole instead, as Word never divides
	 * one ({@link #HEADER_ROW_KEPT_WHOLE}, 17.3.9).  The keep on the row is what FOP propagates
	 * out of the table.</p>
	 *
	 * <p><b>Such a row holding a nested table is kept whole</b>, as {@code w:cantSplit}
	 * keeps it (17.3.1).  Measured on the table-nested-rowsplit probes (CR-001 batch 53,
	 * corpus document 12301; mode 15): an outer row of a paragraph and a 20-row nested
	 * table, 280pt, starting with 152pt left on the page.  Without a keep Word splits the
	 * row there, as docx4j does (a); with {@code w:cantSplit} it moves the row whole (c); and
	 * with {@code w:keepNext} on the row's first paragraph it moves it whole too (d), where
	 * docx4j split it.  Only where the keep is a paragraph's, as measured: a row whose cell
	 * opens with the nested table, and keeps by that table's first row, is left alone.  Word
	 * moves such rows whole too (corpus document 12301's layout table, one section per row),
	 * but where a run of them cannot fit a page it breaks a keep between rows, while FOP,
	 * given each row kept whole, ran page 146 72pt past the body.</p>
	 *
	 * <p><b>And so is one without a nested table</b> (17.3.6).  Measured on keeplines-first-row
	 * (mode 12; corpus document 4083's C.3): rows of two cells, each a two-line paragraph,
	 * with room for one line at the page's foot.  Word divides them 1+1 where the cells'
	 * paragraphs do not keep with the next, w:keepLines or not (below mode 15 neither widow
	 * control nor w:keepLines holds a cell paragraph together, see
	 * WordLayoutFixups.splitCellParagraphsBelowMode15), and moves them whole where they do,
	 * with the heading before them where it keeps too, without it where it does not; their
	 * lines made by w:br or wrapped alike.  docx4j divided them all.  At mode 15 Word moved
	 * every such row, widow control holding the two-line paragraphs, as docx4j does.  The
	 * probe kept both cells' paragraphs; that the first cell's first paragraph decides, as it
	 * does the keep with the next row, is not measured.</p>
	 *
	 * @since 17.2.0
	 */
  	@Override
  	protected void applyTableRowCustomAttributes(AbstractWmlConversionContext context, AbstractTableWriterModel table,
  			TransformState transformState, Element row, int rowIndex, boolean isHeader) {

  		if (isHeader) {
  			// Word never divides a repeated header row (HEADER_ROW_KEPT_WHOLE)
  			if (org.docx4j.Docx4jProperties.getProperty(HEADER_ROW_KEPT_WHOLE, true)
  					&& !row.hasAttribute("keep-together.within-page")) {
  				row.setAttribute("keep-together.within-page", "always");
  			}
  			return;
  		}
  		if (!org.docx4j.Docx4jProperties.getProperty(ROW_KEEP_WITH_NEXT, true)) return;
  		if (rowIndex < 0 || rowIndex >= table.getRows().size()) return;
  		if (rowKeepsWithNext(table.getRows().get(rowIndex))) {
  			row.setAttribute("keep-with-next", "always");
  			if (rowKeepIsAParagraphs(table.getRows().get(rowIndex))
  					&& !row.hasAttribute("keep-together.within-page")) {
  				row.setAttribute("keep-together.within-page", "always");
  			}
  		}
  	}

  	/** Whether the row keeps with the next by its first cell's first paragraph, rather than
  	 *  by a nested table opening that cell.  @since 17.3.1 */
  	static boolean rowKeepIsAParagraphs(org.docx4j.model.table.TableModelRow rowModel) {
  		for (TableModelCell cell : rowModel.getRowContents()) {
  			if (cell.isDummy()) continue;
  			Node content = ((AbstractTableWriterModelCell) cell).getContent();
  			if (content == null) return false;
  			NodeList children = content.getChildNodes();
  			for (int i = 0; i < children.getLength(); i++) {
  				Node n = children.item(i);
  				if (n.getNodeType() != Node.ELEMENT_NODE) continue;
  				String name = localName((Element) n);
  				if ("block".equals(name) || "list-block".equals(name)) return true;
  				if ("table".equals(name)) return false;
  				if ("block-container".equals(name) || "wrapper".equals(name)) {
  					// look inside, as firstBlockKeepsWithNext does
  					NodeList inner = n.getChildNodes();
  					for (int k = 0; k < inner.getLength(); k++) {
  						Node m = inner.item(k);
  						if (m.getNodeType() != Node.ELEMENT_NODE) continue;
  						return !"table".equals(localName((Element) m));
  					}
  				}
  			}
  			return false;
  		}
  		return false;
  	}

  	/** The first paragraph of the row's first cell keeps with next (Word's rule). */
  	static boolean rowKeepsWithNext(org.docx4j.model.table.TableModelRow rowModel) {
  		for (TableModelCell cell : rowModel.getRowContents()) {
  			if (cell.isDummy()) continue;
  			Node content = ((AbstractTableWriterModelCell) cell).getContent();
  			return content != null && firstBlockKeepsWithNext(content.getChildNodes());
  		}
  		return false;
  	}

  	/** Whether the first block-level element among these children keeps with next. */
  	private static boolean firstBlockKeepsWithNext(NodeList children) {
  		for (int i = 0; i < children.getLength(); i++) {
  			Node n = children.item(i);
  			if (n.getNodeType() != Node.ELEMENT_NODE) continue;
  			Element e = (Element) n;
  			String name = localName(e);
  			if ("block".equals(name)) {
  				if ("always".equals(e.getAttribute("keep-with-next"))) return true;
  				/* A borders/shading container (Containerization) or a content control's block holds the
  				 * cell's first paragraph: a block whose first element is block-level, where a paragraph's
  				 * first is inline.  Corpus document 4083's question rows (w:pBdr with only a top of none,
  				 * which still makes a container) were not kept, and FOP divided its C.3 row's two lines
  				 * across the page under a keepNext heading, where Word moved both.  @since 17.3.6 */
  				Element first = firstElementChild(e);
  				return first != null && isBlockLevel(first) && firstBlockKeepsWithNext(e.getChildNodes());
  			} else if ("list-block".equals(name)) {
  				// the paragraph's keep is on the list-item-body's block
  				Element body = firstDescendant(e, "list-item-body");
  				return body != null && firstBlockKeepsWithNext(body.getChildNodes());
  			} else if ("table".equals(name)) {
  				// a nested table: its first row, marked by this rule when it was written
  				Element first = firstRow(e);
  				return first != null && "always".equals(first.getAttribute("keep-with-next"));
  			} else if ("block-container".equals(name) || "wrapper".equals(name)) {
  				return firstBlockKeepsWithNext(e.getChildNodes());
  			}
  			// not block-level content (a marker, a float): look on
  		}
  		return false;
  	}

  	private static Element firstElementChild(Element e) {
  		for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
  			if (n.getNodeType() == Node.ELEMENT_NODE) return (Element) n;
  		}
  		return null;
  	}

  	/** A block-level FO, which a paragraph's own block does not begin with.  @since 17.3.6 */
  	private static boolean isBlockLevel(Element e) {
  		String name = localName(e);
  		return "block".equals(name) || "list-block".equals(name) || "table".equals(name)
  				|| "block-container".equals(name) || "wrapper".equals(name);
  	}

  	private static Element firstDescendant(Element e, String localName) {
  		NodeList all = e.getElementsByTagNameNS("http://www.w3.org/1999/XSL/Format", localName);
  		return all.getLength() == 0 ? null : (Element) all.item(0);
  	}

  	/** The first fo:table-row of this table's first body (header rows are never marked). */
  	private static Element firstRow(Element tbl) {
  		NodeList kids = tbl.getChildNodes();
  		for (int i = 0; i < kids.getLength(); i++) {
  			Node n = kids.item(i);
  			if (n.getNodeType() != Node.ELEMENT_NODE || !"table-body".equals(localName((Element) n))) continue;
  			NodeList rows = n.getChildNodes();
  			for (int k = 0; k < rows.getLength(); k++) {
  				Node r = rows.item(k);
  				if (r.getNodeType() == Node.ELEMENT_NODE && "table-row".equals(localName((Element) r))) return (Element) r;
  			}
  		}
  		return null;
  	}

  	private static String localName(Element e) {
  		String name = e.getLocalName();
  		return name == null ? e.getNodeName().replaceFirst("^fo:", "") : name;
  	}

    /**
     * In the FO case, if we need to rotate the text, we do that
     * by inserting a block-container.
     * 
     * @param cellNode
     * @return
     */
  	@Override
    protected Element interposeBlockContainer(Document doc, Element cellNode, TcPr tcPr) {
    	
  		if (tcPr==null || tcPr.getTextDirection()==null) {
  			// usual case
  			return cellNode;
  		} else {

  			/* We need block-container, something like:
  			 *
	          <table-cell>
	            <block-container reference-orientation="90">
	              <block>Hello</block>
	            </block-container>
	          </table-cell>
            */

  			Element ret = doc.createElementNS("http://www.w3.org/1999/XSL/Format", "fo:block-container");

  			TextDir textDir = new TextDir(tcPr.getTextDirection());
  			textDir.setXslFO(ret);

  			cellNode.appendChild(ret);

  			if (cellNode.hasAttribute("reference-orientation")) {
  				// remove it, since it doesn't work at that level
  				cellNode.removeAttribute("reference-orientation");
  			}

  			return ret;

  		}
    }

	/**
	 * {@code w:textDirection}: a cell whose text Word turns on its side.  The container
	 * carrying {@code reference-orientation} is a <b>reference area</b>, and a reference
	 * area turned 90&#xb0; has to be given both of its dimensions: without them FOP gives
	 * the rotated area an inline-progression-dimension of 0 and the viewport a
	 * block-progression-dimension of 0 (measured on the area tree: {@code <block ipd="0"
	 * bpd="28800" is-reference-area="true">} inside {@code <block ipd="28800" bpd="0"
	 * is-viewport-area="true">}), so the text is laid out on a line of no measure, takes
	 * no width in the cell and is painted past the page edge - a corpus certificate whose
	 * table has {@code w:textDirection btLr} in its stub column had Word's first line at
	 * {@code y=53.5 x=99.9..494.8} and ours at {@code y=76.1 x=323.5..672.7} on a 595.3pt
	 * page.
	 *
	 * <p>The two properties are stated in the container's <em>own</em> (rotated) frame,
	 * and FOP swaps them onto the viewport: {@code inline-progression-dimension} becomes
	 * the viewport's height (how far the rotated line may run down the page) and
	 * {@code block-progression-dimension} its width in the cell.  So the
	 * block-progression-dimension is the cell's content width - its grid width less the
	 * cell margins - and the inline-progression-dimension is how tall the cell is: the
	 * row's {@code w:trHeight} where it states one, and otherwise the cell's minimum
	 * content width, the height the rotated text can always be wrapped into.</p>
	 *
	 * @since 17.1.0
	 */
	@Override
	protected Element interposeBlockContainer(AbstractWmlConversionContext context, Document doc,
			Element cellNode, AbstractTableWriterModel table, AbstractTableWriterModelCell cell,
			int cellWidthTwips) {

		TcPr tcPr = cell.getTcPr();
		Element ret = interposeBlockContainer(doc, cellNode, tcPr);
		if (ret == cellNode || !WordLayoutFixups.isEnabled()) return ret;

		double width = cellWidthTwips / 20d
				- WordLayoutFixups.lengthPt(cellNode.getAttribute("padding-left"))
				- WordLayoutFixups.lengthPt(cellNode.getAttribute("padding-right"));
		if (width > 0) {
			ret.setAttribute("block-progression-dimension", WordLayoutFixups.pt(width));
		}

		// how far down the page the rotated line may run
		Element row = (cellNode.getParentNode() instanceof Element) ? (Element)cellNode.getParentNode() : null;
		double height = row == null ? 0 : WordLayoutFixups.lengthPt(row.getAttribute("height"));
		double[] content = measureCellContent(context, cell);
		if (content != null && content[1] > 0) {
			// the text's widest paragraph on one line, which the fixups' measure for rows the cell spans
			// never exceeds (WordLayoutFixups.rotatedCellMeasures); a hint, stripped there.  @since 17.3.9
			ret.setAttribute(WordLayoutFixups.HINT_ROTATED_LENGTH, WordLayoutFixups.pt(content[1]));
		}
		if (height <= 0) {
			// no w:trHeight: the row is as tall as the rotated text needs, and how much
			// that is depends on how many rotated lines the cell's width takes - which is
			// not known here.  The cell's *minimum* content width (its longest unbreakable
			// unit) is the row height the text can always be wrapped into, and measures
			// better across the corpus than its whole content on one line, which inflates
			// every row whose text Word wraps.  Capped at the page's text height, which no
			// row can exceed.
			height = content == null ? 0 : content[0];
			org.docx4j.model.structure.PageDimensions dims = pageDimensions(context);
			if (dims != null && dims.getWritableHeightTwips() > 0) {
				height = Math.min(height, dims.getWritableHeightTwips() / 20d);
			}
		}
		if (height > 0) {
			ret.setAttribute("inline-progression-dimension", WordLayoutFixups.pt(height));
		}
		return ret;
	}
  	
	
}
