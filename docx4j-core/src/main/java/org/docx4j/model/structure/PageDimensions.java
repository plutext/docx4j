/*
 *  Copyright 2009, Plutext Pty Ltd.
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

package org.docx4j.model.structure;

import java.math.BigInteger;

import org.docx4j.Docx4jProperties;
import org.docx4j.jaxb.Context;
import org.docx4j.XmlUtils;
import org.docx4j.wml.CTColumns;
import org.docx4j.wml.STPageOrientation;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.SectPr.PgMar;
import org.docx4j.wml.SectPr.PgSz;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wraps PgSz (Page size) and PgMar (margin settings).
 * - gives you an easy way to set these;
 * - performs a few useful calculations
 * 
 * Used in SectionWrapper, to store the dimensions
 * of a page for a section; can also be used to
 * store a set of page dimensions which aren't
 * associated with any section. 
 * 
 * @author jharrop
 *
 */
public class PageDimensions {

	protected static Logger log = LoggerFactory.getLogger(PageDimensions.class);


	/**
	 * A new page: its size from the docx4j.PageSize and docx4j.PageOrientationLandscape properties, its margins from
	 * docx4j.PageMargins; also the page of a body with no w:sectPr at all.  A w:sectPr read with no w:pgSz is a Letter
	 * page, and with no w:pgMar has margins of 1440 twips, as Word reads them, whatever the properties
	 * ({@link #PageDimensions(SectPr)}, since 17.3.8).
	 */
	public PageDimensions() {

		pgSz = Context.getWmlObjectFactory().createSectPrPgSz();
		setPgSize();

		pgMar = Context.getWmlObjectFactory().createSectPrPgMar();
		setMargins();
	}

	/**
	 * @since 2.7
	 */
	public PageDimensions(PgSz pgSz, PgMar pgMar) {
		init(pgSz, pgMar, null);
	}

	/**
	 * The page a w:sectPr describes.  Where it has no w:pgSz, a Letter page, and no w:pgMar, margins of 1440 twips, as
	 * Word reads them (since 17.3.8).  With no w:sectPr at all (null), a new page from docx4j.properties, as
	 * {@link #PageDimensions()}: Word, given a body with no w:sectPr, lays it out on its own new document's page, from
	 * the machine's defaults (round cr089-p7c, j09: A4 there), whose like in docx4j is its properties.
	 * @since 2.7
	 */
	public PageDimensions(SectPr sectPr) {
		if (sectPr==null) {
			// no w:sectPr at all: the machine's new page, not the Letter and 1440 of a w:sectPr lacking them (round
			// cr089-p7c: j09 A4, margins 1440, header and footer 708 on the VM; j10, an empty <w:sectPr/>, Letter, 1440
			// and 720).  docx4j's like of the machine's defaults is its properties, as before 17.3.8.
			log.info("No sectPr; a new page, from docx4j.properties.");
			pgSz = Context.getWmlObjectFactory().createSectPrPgSz();
			setPgSize();
			pgMar = Context.getWmlObjectFactory().createSectPrPgMar();
			setMargins();
			init(pgSz, pgMar, null);
		} else {
			init(sectPr.getPgSz(), sectPr.getPgMar(), sectPr.getCols());
			if (sectPr.getVAlign()!=null && sectPr.getVAlign().getVal()!=null) {
				this.verticalAlign = sectPr.getVAlign().getVal().value();
			}
		}
	}

	private String verticalAlign;

	/**
	 * The section's w:sectPr/w:vAlign ("top", "center", "both" or "bottom"), or null
	 * where it has none.  Word aligns the section's content vertically within the text
	 * area; the FO exporter renders "center" and "bottom" as display-align on the
	 * region body.
	 *
	 * @since 17.1.0
	 */
	public String getVerticalAlign() {
		return verticalAlign;
	}

	/** @since 17.1.0 */
	public void setVerticalAlign(String verticalAlign) {
		this.verticalAlign = verticalAlign;
	}

	private void init(PgSz pgSz, PgMar pgMar, CTColumns cols) {

		if (pgSz == null) {
			// no w:pgSz: Word draws a portrait Letter page, and its save writes <w:pgSz w:w="12240" w:h="15840"/> (round
			// cr089-p7, j07; cr089-p7c, j10, an empty w:sectPr; Jason, 2026-11-30: "draw a Letter page, like Word").
			// Until 17.3.8 the docx4j.PageSize and docx4j.PageOrientationLandscape properties (A4 by default), which now
			// size a new page only (PageDimensions(), and a body with no w:sectPr at all).  The w:sectPr is left as it
			// was.  @since 17.3.8
			log.info("No pgSz in this section; a Letter page, as Word reads it.");
			this.pgSz = Context.getWmlObjectFactory().createSectPrPgSz();
			this.pgSz.setW(BigInteger.valueOf(ABSENT_PAGE_WIDTH_TWIPS));
			this.pgSz.setH(BigInteger.valueOf(ABSENT_PAGE_HEIGHT_TWIPS));
		} else if (pgSz.getW() == null || pgSz.getH() == null) {
			// a page dimension absent: Word reads w:w as 12240 twips and w:h as 15840, each on its own, whatever w:code
			// or w:orient say, and its save writes them (CR-089 round 5's class J3, <w:pgSz w:code="0"/>; round
			// cr089-p7, j01 to j06 and j08).  Until 17.3.8 an NPE wherever the dimension was read, which lost the whole
			// PDF.  Filled in on this one's own copy, so that the document is as it was.  @since 17.3.8
			this.pgSz = XmlUtils.deepCopy(pgSz);
			if (this.pgSz.getW() == null) this.pgSz.setW(BigInteger.valueOf(ABSENT_PAGE_WIDTH_TWIPS));
			if (this.pgSz.getH() == null) this.pgSz.setH(BigInteger.valueOf(ABSENT_PAGE_HEIGHT_TWIPS));
			log.info("A page dimension absent from w:pgSz; read as " + ABSENT_PAGE_WIDTH_TWIPS + " by "
					+ ABSENT_PAGE_HEIGHT_TWIPS + " twips where absent, as Word reads it");
		} else {
			this.pgSz = pgSz;
		}

		if (pgMar ==null) {
			// no w:pgMar: Word reads each margin as 1440 twips, the header and footer distances as 720, and its save
			// writes them (round cr089-p5, m04; cr089-p7c, j10; Jason, 2026-11-30: "No w:pgMar: 1440 twips, like
			// Word").  Until 17.3.8 the docx4j.PageMargins property (NORMAL, 1440, by default), which now sets a new
			// page's only (PageDimensions(), and a body with no w:sectPr at all).  The header and footer distances are getHeaderMargin()'s and getFooterMargin()'s 720,
			// as before; the w:sectPr is left as it was.  @since 17.3.8
			log.info("No pgMar in this section; margins of " + ABSENT_MARGIN_TWIPS + " twips, as Word reads it.");
			this.pgMar = Context.getWmlObjectFactory().createSectPrPgMar();
			BigInteger absent = BigInteger.valueOf(ABSENT_MARGIN_TWIPS);
			this.pgMar.setTop(absent);
			this.pgMar.setBottom(absent);
			this.pgMar.setLeft(absent);
			this.pgMar.setRight(absent);
		} else if (pgMar.getTop() == null || pgMar.getBottom() == null || pgMar.getLeft() == null || pgMar.getRight() == null) {
			// a margin absent: Word reads it as 1440 twips, side by side, and its save writes 1440 (CR-089 round 3's
			// class J2, <w:pgMar w:header="720" w:footer="720"/>; round cr089-p5, m01 to m03).  Until 17.3.8 an NPE
			// wherever the margin was read, which lost the whole PDF.  Filled in on this one's own copy, so that the
			// document is as it was.  @since 17.3.8
			this.pgMar = XmlUtils.deepCopy(pgMar);
			BigInteger absent = BigInteger.valueOf(ABSENT_MARGIN_TWIPS);
			if (this.pgMar.getTop() == null) this.pgMar.setTop(absent);
			if (this.pgMar.getBottom() == null) this.pgMar.setBottom(absent);
			if (this.pgMar.getLeft() == null) this.pgMar.setLeft(absent);
			if (this.pgMar.getRight() == null) this.pgMar.setRight(absent);
			log.info("A page margin absent from w:pgMar; read as " + ABSENT_MARGIN_TWIPS + " twips, as Word reads it");
		} else {
			this.pgMar = pgMar;
		}

		if (cols == null) {
			log.info("No cols in this section; defaulting.");
			this.cols = Context.getWmlObjectFactory().createCTColumns();
		} else {
			this.cols = cols;
		}

		this.singleColumnNarrowing = computeSingleColumnNarrowing();
	}

	private CTColumns cols;

	/**
	 * A page margin (w:top, w:bottom, w:left or w:right) absent from a w:pgMar, as Word reads it: 1440 twips, whichever
	 * are absent, and with no w:pgMar at all (round cr089-p5), where until 17.3.8 docx4j took the docx4j.PageMargins
	 * property.  That property now sets a new page's margins only ({@link #PageDimensions()}).  An absent w:header or
	 * w:footer distance is 720 ({@link #getHeaderMargin()}).
	 * @since 17.3.8
	 */
	public static final int ABSENT_MARGIN_TWIPS = 1440;

	/**
	 * A page width (w:w) absent from a w:pgSz, as Word reads it: 12240 twips (Letter's), whatever the w:code or w:orient
	 * (round cr089-p7), and with no w:pgSz at all (j07; an empty w:sectPr, cr089-p7c j10), where until 17.3.8 docx4j
	 * took the docx4j.PageSize property.  That property now sizes a new page only ({@link #PageDimensions()}), and the
	 * page of a body with no w:sectPr at all, which Word takes from the machine's defaults (j09).
	 * @since 17.3.8
	 */
	public static final int ABSENT_PAGE_WIDTH_TWIPS = 12240;

	/**
	 * A page height (w:h) absent from a w:pgSz, as Word reads it: 15840 twips (Letter's); see
	 * {@link #ABSENT_PAGE_WIDTH_TWIPS}.
	 * @since 17.3.8
	 */
	public static final int ABSENT_PAGE_HEIGHT_TWIPS = 15840;

	private PgSz pgSz;
	/**
	 * @since 2.7
	 */
	public PgSz getPgSz() {
		return pgSz;
	}
	/**
	 * @since 2.7
	 */
	public void setPgSz(PgSz pgSz) {
		this.pgSz = pgSz;
	}
	@Deprecated
	public PgSz createPgSize() {
		return pgSz;
	}

	private PgMar pgMar;
	/**
	 * @since 2.7
	 */
	public PgMar getPgMar() {
		return pgMar;
	}
	/**
	 * @since 2.7
	 */
	public void setPgMar(PgMar pgMar) {
		this.pgMar = pgMar;
	}
	@Deprecated
	public PgMar createPgMar() {
		return pgMar;
	}

	/**
	 * set Margins from docx4j.properties
	 *
	 * @since 2.8
	 */
	public void setMargins() {

		String margin= Docx4jProperties.getProperties().getProperty("docx4j.PageMargins", "NORMAL");

		setMargins(MarginsWellKnown.valueOf(margin));

//		if (margin.equals("normal")) {
//			setMargins(MarginsWellKnown.NORMAL);
//		} else if (margin.equals("narrow")) {
//			setMargins(MarginsWellKnown.NARROW);
//		} else if (margin.equals("moderate")) {
//			setMargins(MarginsWellKnown.MODERATE);
//		} else if (margin.equals("wide")) {
//			setMargins(MarginsWellKnown.WIDE);
//		} else {
//			log.warn("Unknown margin setting " + margin + "in docx4j.properties");
//			setMargins(MarginsWellKnown.NORMAL);			
//		}
	}

	/**
	 * @since 2.7
	 */
	public void setMargins(MarginsWellKnown m ) {

//	    NORMAL("normal"),     // <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="708" w:footer="708" w:gutter="0"/>
		if (m.equals(MarginsWellKnown.NORMAL)) {
			pgMar.setTop( BigInteger.valueOf(1440));
			pgMar.setBottom( BigInteger.valueOf(1440));
			pgMar.setLeft( BigInteger.valueOf(1440));
			pgMar.setRight( BigInteger.valueOf(1440));
			return;
		}

//	    NARROW("narrow"),     // <w:pgMar w:top="720"  w:right="720"  w:bottom="720"  w:left="720" w:header="708" w:footer="708" w:gutter="0"/>
		if (m.equals(MarginsWellKnown.NARROW)) {
			pgMar.setTop( BigInteger.valueOf(720));
			pgMar.setBottom( BigInteger.valueOf(720));
			pgMar.setLeft( BigInteger.valueOf(720));
			pgMar.setRight( BigInteger.valueOf(720));
			return;
		}

//	    MODERATE("moderate"), // <w:pgMar w:top="1440" w:right="1080" w:bottom="1440" w:left="1080" w:header="708" w:footer="708" w:gutter="0"/>
		if (m.equals(MarginsWellKnown.MODERATE)) {
			pgMar.setTop( BigInteger.valueOf(1440));
			pgMar.setBottom( BigInteger.valueOf(1440));
			pgMar.setLeft( BigInteger.valueOf(1080));
			pgMar.setRight( BigInteger.valueOf(1080));
			return;
		}

//	    WIDE("wide");         // <w:pgMar w:top="1440" w:right="2880" w:bottom="1440" w:left="2880" w:header="708" w:footer="708" w:gutter="0"/>
		if (m.equals(MarginsWellKnown.WIDE)) {
			pgMar.setTop( BigInteger.valueOf(1440));
			pgMar.setBottom( BigInteger.valueOf(1440));
			pgMar.setLeft( BigInteger.valueOf(2880));
			pgMar.setRight( BigInteger.valueOf(2880));
			return;
		}

	}

	/**
	 * set page size/orientation from docx4j.properties
	 * @since 2.8
	 */
	public void setPgSize() {

		String papersize= Docx4jProperties.getProperties().getProperty("docx4j.PageSize", "A4");
		log.debug("Using paper size: " + papersize);

		String landscapeString = Docx4jProperties.getProperties().getProperty("docx4j.PageOrientationLandscape", "false");
		boolean landscape= Boolean.parseBoolean(landscapeString);
		log.debug("Landscape orientation: " + landscape);

		setPgSize(PageSizePaper.valueOf(papersize), landscape);
	}
	/**
	 * @since 2.7
	 */
	public void setPgSize(PageSizePaper sz, boolean landscape ) {

		if (sz.equals(PageSizePaper.LETTER)) {
			pgSz.setCode(BigInteger.valueOf(1));
			if (landscape) {
				pgSz.setOrient(STPageOrientation.LANDSCAPE);
				pgSz.setW(BigInteger.valueOf(15840));
				pgSz.setH(BigInteger.valueOf(12240));
			} else {
				pgSz.setW(BigInteger.valueOf(12240));
				pgSz.setH(BigInteger.valueOf(15840));

			}
		}

		else if (sz.equals(PageSizePaper.LEGAL)) {
			pgSz.setCode(BigInteger.valueOf(5));
			if (landscape) {
				pgSz.setOrient(STPageOrientation.LANDSCAPE);
				pgSz.setW(BigInteger.valueOf(20160));
				pgSz.setH(BigInteger.valueOf(12240));
			} else {
				pgSz.setW(BigInteger.valueOf(12240));
				pgSz.setH(BigInteger.valueOf(20160));

			}
		}

		else if (sz.equals(PageSizePaper.A3)) {
			pgSz.setCode(BigInteger.valueOf(8));
			if (landscape) {
				pgSz.setOrient(STPageOrientation.LANDSCAPE);
				pgSz.setW(BigInteger.valueOf(23814));
				pgSz.setH(BigInteger.valueOf(16839));
			} else {
				pgSz.setW(BigInteger.valueOf(16839));
				pgSz.setH(BigInteger.valueOf(23814));

			}
		}

		else if (sz.equals(PageSizePaper.A4)) {
			pgSz.setCode(BigInteger.valueOf(9));
			if (landscape) {
				pgSz.setOrient(STPageOrientation.LANDSCAPE);
				pgSz.setW(BigInteger.valueOf(16839));
				pgSz.setH(BigInteger.valueOf(11907));
			} else {
				pgSz.setW(BigInteger.valueOf(11907));
				pgSz.setH(BigInteger.valueOf(16839));

			}
		}

		else if (sz.equals(PageSizePaper.A5)) {
			pgSz.setCode(BigInteger.valueOf(11));
			if (landscape) {
				pgSz.setOrient(STPageOrientation.LANDSCAPE);
				pgSz.setW(BigInteger.valueOf(11907));
				pgSz.setH(BigInteger.valueOf(8391));
			} else {
				pgSz.setW(BigInteger.valueOf(8391));
				pgSz.setH(BigInteger.valueOf(11907));

			}
		}

		else if (sz.equals(PageSizePaper.B4JIS)) {
			pgSz.setCode(BigInteger.valueOf(12));
			if (landscape) {
				pgSz.setOrient(STPageOrientation.LANDSCAPE);
				pgSz.setW(BigInteger.valueOf(20639));
				pgSz.setH(BigInteger.valueOf(14572));
			} else {
				pgSz.setW(BigInteger.valueOf(14572));
				pgSz.setH(BigInteger.valueOf(20639));

			}
		}
	}


	public int getWritableWidthTwips() {

		return pgSz.getW().intValue() - (getGutter() + pgMar.getLeft().intValue() + pgMar.getRight().intValue());
	}

	/**headers/footers into account!
	 * Doesn't take
	 *
	 * @since 3.0.1
	 */
	@Deprecated
	public int getWritableHeightTwips() {
		return pgSz.getH().intValue() - (pgMar.getTop().intValue() + pgMar.getBottom().intValue());
	}
	
	/* From http://msdn.microsoft.com/en-us/library/aa537167(office.11).aspx 
	 * 
	 * In Word, the size of header and footer areas can change dynamically. 
	 * The central region of the page increases or decreases when the contents of a side region changes. 
	 * The XSL-FO format has no means to express dynamically changing header and footer areas. 
	 * In the XSL-FO format, side regions must have fixed dimensions, regardless of their actual contents. 
	 * 
	 * That article goes on to say:
	 * 
	 *    Consequently, you must reserve the space for headers and footers manually by adjusting page margins.
	 *    
	 * (that is, in the Word document).  We don't require that.
	 * 
	 * Instead, this class allows headerExtent and footerExtent to be
	 * set as required (in TWIPS).  In due course (when we have an algorithm for amount of 
	 * space occupied), it may be possible to do this automatically.   
	 * 
	 * ------------------
	 * 
	 * pgMar.header  is the distance from the top edge of the paper to the top edge of the header
	 * 
	 * in XSL FO, extent is  the inline-progression-dimension of the region-start or region-end 
	 * or the block-progression-dimension of the region-before or region-after.
	 */

	/**
	 * Get the distance from the top edge of the paper to the top edge of the header
	 */
	public int getHeaderMargin() {
		if (pgMar.getHeader()==null
//				|| pgMar.getHeader().intValue() ==0 
				) {
			return 720; //default in Word 2010 is 1/2 inch
		} else {
			return pgMar.getHeader().intValue();
		}
	}

	/**
	 * Get the distance from the bottom edge of the paper to the bottom edge of the footer
	 */
	public int getFooterMargin() {
		if (pgMar.getFooter()==null
//				|| pgMar.getFooter().intValue() ==0 
				) {
			return 720; //default in Word 2010 is 1/2 inch
		} else {
			return pgMar.getFooter().intValue();
		}
	}

	public int getColsNum() {
		if (cols.getNum() != null) {
			return cols.getNum().intValue();
		} else {
			return 1;
		}
	}

	/**
	 * Override the column count (on a copy of w:cols, the section's own is not
	 * touched): a page-sequence made of several continuous sections takes the
	 * largest of their counts, the narrower parts spanning all columns.
	 *
	 * @since 17.0.5
	 */
	public void setColsNum(int num) {
		cols = (cols == null) ? Context.getWmlObjectFactory().createCTColumns() : XmlUtils.deepCopy(cols);
		cols.setNum(java.math.BigInteger.valueOf(num));
	}

	/**
	 * Use these column properties (count, gap and w:col children) instead of the
	 * section's own.  Where continuous sections are merged into one page-sequence,
	 * the count and the gap have to come from the same one of them.  A copy is
	 * taken, so the section's own w:cols is not touched.
	 *
	 * @since 17.0.5
	 */
	/** The section's column properties as this object holds them (a copy where
	 *  {@link #setCols} or {@link #setColsNum} was used); never null.  @since 17.3.2 */
	public CTColumns getCols() {
		return cols;
	}

	public void setCols(CTColumns cols) {
		this.cols = (cols == null) ? Context.getWmlObjectFactory().createCTColumns() : XmlUtils.deepCopy(cols);
	}

	/**
	 * The space between columns, in twips.
	 *
	 * <p>Where w:cols has w:col children, each column carries its own w:space
	 * (the space between it and the next one) and w:cols/@w:space is only the
	 * value Word's dialog was last given: with columns of different widths it
	 * is commonly nothing like the real gap.  XSL-FO has a single column-gap,
	 * so we take the first column's.  Equal columns (no children) use
	 * w:cols/@w:space, as before.</p>
	 *
	 * @since 17.0.5 the w:col/@w:space case (previously always w:cols/@w:space)
	 */
	public int getColsSpacing() {
		if (cols.getCol() != null && cols.getCol().size() > 1) {
			// the last column has no space to a next one, so any but the last will do
			for (org.docx4j.wml.CTColumn col : cols.getCol().subList(0, cols.getCol().size()-1)) {
				if (col.getSpace() != null) {
					return col.getSpace().intValue();
				}
			}
		}
		if (cols.getSpace() != null) {
			return cols.getSpace().intValue();
		} else {
			return 720; //default in Word 2010 is 1/2 inch
		}
	}

	/**
	 * {@code w:pgMar/@w:gutter}: the binding margin, in twips.  Word adds it to the
	 * left margin (or to the top where {@code w:gutterAtTop} is set, and to the right
	 * of an even page where the margins are mirrored); it is <em>not</em> part of the
	 * writable width, which {@link #getWritableWidthTwips()} already subtracts it from.
	 *
	 * <p><b>A landscape section takes no gutter.</b>  Measured on the one corpus document
	 * which has both orientations and a gutter ({@code w:gutter="567"} on each of its two
	 * {@code w:sectPr}): in the portrait section, whose {@code w:left} is 851 twips, Word
	 * puts every line at x=70.9 = (851 + 567)/20, while in the landscape section, whose
	 * {@code w:left} is 680, Word puts the running head at 49.7 and the table grid edge at
	 * 28.55 = 34.0 - one 5.4pt cell margin - i.e. on {@code w:left} itself, with the
	 * gutter nowhere: adding it put all 222 landscape pages 28.35pt right of Word's (our
	 * text ran 62.4..843.2 against Word's 34.1..804.2, past the 841.9pt page edge) and
	 * narrowed the writable width, so the document's 100%-wide tables came out 737pt
	 * against Word's 765.35pt (the full {@code w:tblGrid}).  It is not moved to the top
	 * either: Word's table on that page begins at y=52.85, above the 70.9pt a top gutter
	 * would give.</p>
	 *
	 * @since 17.1.0
	 */
	public int getGutter() {
		if (pgMar == null || pgMar.getGutter() == null) return 0;
		if (isLandscape()) return 0;
		return pgMar.getGutter().intValue();
	}

	/**
	 * How far the running header and footer must be indented, in twips, to sit where
	 * Word draws them, when the page masters were built on a <em>different</em> part of a
	 * merged run of continuous sections from the one the page starts with.
	 *
	 * <p>Word draws each page's header and footer at the margins of the section which
	 * owns that page - measured on a corpus document of five continuous sections whose
	 * right margins are 476, 386 and 1134 twips: its page number's right edge is at
	 * x=571.93 on the pages the first two sections own (595.3 - 23.8), 576.49 on the two
	 * the 386-twip section owns (595.3 - 19.3) and 539.05 on the last (595.3 - 56.7).
	 * A page-sequence has one page master and one set of static content, so only one of
	 * those can be had; the first part's is the one Word starts the page with and the one
	 * that owns most of the pages, so the header and footer take the first part's margins
	 * however the masters were built.  The body needs no such indent: every part already
	 * carries its own difference on its blocks (ConversionSectionWrapperFactory's
	 * XSLT_Ind containers), which is what lets the masters be built on whichever part the
	 * columns need.
	 *
	 * <p>Zero wherever the masters are the first part's, which is every document that
	 * does not merge continuous sections of differing margins.
	 *
	 * @since 17.2.0
	 */
	public int getHeaderFooterIndentStart() {
		return headerFooterIndentStart;
	}

	/** @see #getHeaderFooterIndentStart() @since 17.2.0 */
	public int getHeaderFooterIndentEnd() {
		return headerFooterIndentEnd;
	}

	/** @see #getHeaderFooterIndentStart() @since 17.2.0 */
	public void setHeaderFooterIndent(int startTwips, int endTwips) {
		this.headerFooterIndentStart = startTwips;
		this.headerFooterIndentEnd = endTwips;
	}

	private int headerFooterIndentStart;
	private int headerFooterIndentEnd;

	/**
	 * These dimensions with another section's top and bottom margins and header and footer
	 * distances, wherever that section states them: the page masters of a part of a merged
	 * run of continuous sections, which keep this page-sequence's page size, width, columns
	 * and header and footer indent, and take the part's own vertical margins (CR-031 phase 2).
	 * The copy's w:pgMar is its own; the rest is shared with this one, as nothing changes it
	 * once the page masters are built.
	 *
	 * @param part the part's w:pgMar, or null for an unchanged copy
	 * @since 17.3.1
	 */
	public PageDimensions withVerticalMargins(PgMar part) {
		PgMar mar = XmlUtils.deepCopy(pgMar);
		if (part != null) {
			if (part.getTop() != null) mar.setTop(part.getTop());
			if (part.getBottom() != null) mar.setBottom(part.getBottom());
			if (part.getHeader() != null) mar.setHeader(part.getHeader());
			if (part.getFooter() != null) mar.setFooter(part.getFooter());
		}
		PageDimensions copy = new PageDimensions(pgSz, mar);
		copy.cols = cols;
		copy.verticalAlign = verticalAlign;
		copy.headerFooterIndentStart = headerFooterIndentStart;
		copy.headerFooterIndentEnd = headerFooterIndentEnd;
		copy.singleColumnNarrowing = singleColumnNarrowing;
		copy.singleColumnWritableWidth = singleColumnWritableWidth;
		return copy;
	}

	/** Whether this section's page is landscape: w:pgSz/@w:orient, else w &gt; h.
	 *  @since 17.1.0 */
	public boolean isLandscape() {
		if (pgSz == null) return false;
		if (pgSz.getOrient() != null) return STPageOrientation.LANDSCAPE.equals(pgSz.getOrient());
		return pgSz.getW() != null && pgSz.getH() != null
				&& pgSz.getW().intValue() > pgSz.getH().intValue();
	}

	/**
	 * Where {@code w:cols} declares exactly one {@code w:col}, Word uses that column's
	 * width for the text whether it is narrower or <em>wider</em> than the margin box:
	 * the twips by which the text column is narrower than the margin box, negative
	 * where it is wider, and 0 where there is no such column.
	 *
	 * <p>Word's own rounding of an equal single column is common, so a difference of
	 * less than 1% of the margin box is ignored, as {@link #hasUnequalCols()} ignores
	 * a 5% difference between columns.</p>
	 *
	 * @since 17.1.0
	 */
	public int getSingleColumnNarrowing() {
		if (singleColumnNarrowing == 0) return 0;
		// the margins may since have been rewritten for a merged run of continuous
		// sections (CR-001 section 7); the column width was stated against the section's own, so
		// apply it only where the two still agree
		return getWritableWidthTwips() == singleColumnWritableWidth ? singleColumnNarrowing : 0;
	}

	/** Computed once, from the section's <em>own</em> w:pgSz and w:pgMar.  A merged run of
	 *  continuous sections has the first section's w:pgMar written over this one's,
	 *  which would otherwise measure a column stated for quite different margins against
	 *  quite different ones: on a document whose sections alternate w:left="760" and
	 *  w:left="9560", each with a w:col of exactly its own writable width, that made the
	 *  text column 80pt wide and 24 Word pages came out as 89.  @since 17.1.0 */
	private int singleColumnNarrowing = 0;
	private int singleColumnWritableWidth = 0;

	private int computeSingleColumnNarrowing() {
		singleColumnWritableWidth = getWritableWidthTwips();
		if (cols == null || cols.getCol() == null || cols.getCol().size() != 1) return 0;
		org.docx4j.wml.CTColumn col = cols.getCol().get(0);
		if (col.getW() == null) return 0;
		int width = singleColumnWritableWidth;
		int declared = col.getW().intValue();
		if (declared <= 0) return 0;
		if (Math.abs(width - declared) < width / 100) return 0; // Word's rounding of the full width
		return width - declared;
	}

	/**
	 * True where the section's columns are of different widths (w:cols with
	 * w:col children of differing w:w).  XSL-FO's region-body columns are all
	 * the same width, so such a section is rendered as equal columns; see the
	 * limitation noted in the CHANGELOG for 17.0.5.
	 *
	 * @since 17.0.5
	 */
	public boolean hasUnequalCols() {
		if (cols == null || cols.getCol() == null || cols.getCol().size() < 2) return false;
		java.math.BigInteger w = null;
		for (org.docx4j.wml.CTColumn col : cols.getCol()) {
			if (col.getW() == null) return false;
			if (w == null) {
				w = col.getW();
			} else if (w.compareTo(col.getW()) != 0) {
				return true;
			}
		}
		return false;
	}
}
