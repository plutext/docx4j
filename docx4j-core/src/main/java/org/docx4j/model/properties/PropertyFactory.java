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
package org.docx4j.model.properties;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.model.properties.paragraph.Bidi;
import org.docx4j.model.properties.paragraph.Indent;
import org.docx4j.model.properties.paragraph.Justification;
import org.docx4j.model.properties.paragraph.KeepLines;
import org.docx4j.model.properties.paragraph.KeepNext;
import org.docx4j.model.properties.paragraph.LineSpacing;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.DocumentSettingsPart;
import org.docx4j.model.properties.paragraph.WidowControl;
import org.docx4j.model.properties.paragraph.NumberingProperty;
import org.docx4j.model.properties.paragraph.OutlineLevel;
import org.docx4j.model.properties.paragraph.PBorderBottom;
import org.docx4j.model.properties.paragraph.PBorderLeft;
import org.docx4j.model.properties.paragraph.PBorderRight;
import org.docx4j.model.properties.paragraph.PBorderTop;
import org.docx4j.model.properties.paragraph.PShading;
import org.docx4j.model.properties.paragraph.PageBreakBefore;
import org.docx4j.model.properties.paragraph.SpaceAfter;
import org.docx4j.model.properties.paragraph.SpaceBefore;
import org.docx4j.model.properties.paragraph.Tabs;
import org.docx4j.model.properties.paragraph.TextAlignmentVertical;
import org.docx4j.model.properties.run.ComplexScriptFormatting;
import org.docx4j.model.properties.run.Bold;
import org.docx4j.model.properties.run.Caps;
import org.docx4j.model.properties.run.Emphasis;
import org.docx4j.model.properties.run.FontColor;
import org.docx4j.model.properties.run.TextFill;
import org.docx4j.model.properties.run.TextOutline;
import org.docx4j.model.properties.run.TextShadow;
import org.docx4j.model.properties.run.TextThreeD;
import org.docx4j.model.properties.run.FontSize;
import org.docx4j.model.properties.run.HighlightColor;
import org.docx4j.model.properties.run.Italics;
import org.docx4j.model.properties.run.Lang;
import org.docx4j.model.properties.run.RBorder;
import org.docx4j.model.properties.run.RShading;
import org.docx4j.model.properties.run.SmallCaps;
import org.docx4j.model.properties.run.Strike;
import org.docx4j.model.properties.run.TextDecoration;
import org.docx4j.model.properties.run.TextDirection;
import org.docx4j.model.properties.run.Underline;
import org.docx4j.model.properties.run.VerticalAlignment;
import org.docx4j.model.properties.table.BorderBottom;
import org.docx4j.model.properties.table.BorderLeft;
import org.docx4j.model.properties.table.BorderRight;
import org.docx4j.model.properties.table.BorderTop;
import org.docx4j.model.properties.table.CellMarginBottom;
import org.docx4j.model.properties.table.CellMarginLeft;
import org.docx4j.model.properties.table.CellMarginRight;
import org.docx4j.model.properties.table.CellMarginTop;
import org.docx4j.model.properties.table.tc.Shading;
import org.docx4j.model.properties.table.tc.TextDir;
import org.docx4j.model.PropertyResolver;
import org.docx4j.model.color.ThemeColors;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.wml.CTTblPrBase;
import org.docx4j.wml.CTTblStylePr;
import org.docx4j.wml.Highlight;
import org.docx4j.wml.JcEnumeration;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.PBdr;
import org.docx4j.wml.PPrBase.Spacing;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RPr;
import org.docx4j.wml.TblBorders;
import org.docx4j.wml.TcMar;
import org.docx4j.wml.TcPr;
import org.docx4j.wml.TcPrInner;
import org.docx4j.wml.TrPr;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.css.CSSValue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

public class PropertyFactory {
	
	/* We could have separate factories for paragraph
	 * and run properties, but having a single factory
	 * is better, since it means we don't need to know
	 * whether the property for which we are creating
	 * a Property object is paragraph or run level.
	 */
	
	protected static Logger log = LoggerFactory.getLogger(PropertyFactory.class);

	/**
	 * The theme colours in which a package's content is drawn (CR-034): a
	 * WordprocessingMLPackage's, from its PropertyResolver (or read afresh where it has none
	 * yet); null for any other package, which leaves each property writing the value beside a
	 * theme reference.  The overloads which take a package set them on what they create; for the
	 * others (tables), see {@link #setThemeColors(List, ThemeColors)}.
	 *
	 * @since 17.3.3
	 */
	public static ThemeColors themeColors(OpcPackage pkg) {
		if (!(pkg instanceof WordprocessingMLPackage)) return null;
		try {
			PropertyResolver pr = ((WordprocessingMLPackage) pkg).getMainDocumentPart().getPropertyResolver(false);
			return pr != null ? pr.getThemeColors() : ThemeColors.of((WordprocessingMLPackage) pkg);
		} catch (Exception e) {
			log.warn("Couldn't read the theme colours: " + e.getMessage());
			return null;
		}
	}

	/**
	 * Sets the theme colours on each of the properties: a theme colour is then written as Word
	 * draws it ({@link Property#themeColour}).
	 *
	 * @return the list
	 * @since 17.3.3
	 */
	public static List<Property> setThemeColors(List<Property> properties, ThemeColors themeColors) {
		if (themeColors != null && properties != null) {
			for (Property p : properties) {
				if (p != null) p.setThemeColors(themeColors);
			}
		}
		return properties;
	}
	
	public static List<Property> createProperties(CTTblPrBase  tblPr) {
		
		List<Property> properties = new ArrayList<Property>();

		if (tblPr.getJc()!=null
				&&
				(JcEnumeration.CENTER.equals(tblPr.getJc().getVal())
						|| JcEnumeration.RIGHT.equals(tblPr.getJc().getVal())
						|| JcEnumeration.END.equals(tblPr.getJc().getVal())))
		{
			// ignore TblInd (since docx4j 3.0.1), as Word does; end too, which Word reads
			// as right (CR-041, probe table-align-p0 P3)
		} else {
			if (tblPr.getTblInd()!=null) 
				properties.add(new org.docx4j.model.properties.table.Indent(tblPr.getTblInd()) );
		}
		
		if (tblPr.getTblBorders()!=null) {
			TblBorders tblBorders = tblPr.getTblBorders();
			if (tblBorders.getTop()!=null) 
				properties.add(new BorderTop(tblBorders.getTop()) );				
			if (tblBorders.getBottom()!=null) 
				properties.add(new BorderBottom(tblBorders.getBottom()) );				
			if (tblBorders.getLeft()!=null) 
				properties.add(new BorderLeft(tblBorders.getLeft()) );				
			if (tblBorders.getRight()!=null) 
				properties.add(new BorderRight(tblBorders.getRight()) );	
			// TODO
//			if (tblBorders.getInsideH()!=null) 
//				properties.add(new BorderRight(tblBorders.getRight()) );				
//			if (tblBorders.getInsideV()!=null) 
//				properties.add(new BorderRight(tblBorders.getRight()) );				
		}
		
//		if (tblPr.getTblCellSpacing()==null) {
//			// If borderConflictResolutionRequired is required, we need
//			// to set this explicitly, because in CSS, 'separate' is
//			// the default.  The problem is that we need to avoid
//			// overruling an inherited value (ie where TblCellSpacing
//			// is set).
//			properties.add(new AdHocProperty("border-collapse", "collapse") );
//		} else {
//			properties.add(new AdHocProperty("border-collapse", "separate") ); // default 
//		}
		
		if (tblPr.getTblW()!=null ){
    		// @w:w
    		if (tblPr.getTblW().getW()!=null 
    				&& tblPr.getTblW().getW() != BigInteger.ZERO) {
    			properties.add(new AdHocProperty("table-layout", "fixed", "table-layout", "fixed") );
    		} else if (tblPr.getTblW().getType()!=null
    				&& tblPr.getTblW().getType().equals("auto") ) {
    			properties.add(new AdHocProperty("table-layout", "auto", "table-layout", "auto") );  
    				// FOP doesn't support auto, but it degrades gracefully
    		} // otherwise the default 'auto' is implied
		}
		
		if (tblPr.getShd() != null) {
			properties.add(new Shading(tblPr.getShd()));
		}
		
		return properties;		
	}

	/**
	 * A table style's conditional formatting ({@code w:tblStylePr}) is not a property of
	 * the table as a whole: which entries apply depends on the row and column a cell is in
	 * and on the table's {@code w:tblLook}, so nothing here can be expressed as a table-wide
	 * property (or a CSS class on the table).  It is resolved per row, cell and paragraph
	 * instead - see {@link org.docx4j.model.table.TableStyleConditions}, applied by
	 * {@code ParagraphStylesInTableFix} (the {@code w:pPr}/{@code w:rPr}) and by the table
	 * writers (the {@code w:trPr}/{@code w:tcPr}).  Deliberately empty (since 17.2.0; it
	 * used to warn "TODO").
	 */
	public static List<Property> createProperties(List<CTTblStylePr> tblStylePrList) {
		
		return new ArrayList<Property>();
	}

	public static List<Property> createProperties(TrPr trPr) {
		
		List<Property> properties = new ArrayList<Property>();
		log.warn("TODO - implement for TrPr!");
		return properties;		
	}

	public static List<Property> createProperties(TcPr tcPr) {
		
		List<Property> properties = new ArrayList<Property>();
		createProperties(properties, tcPr);
		return properties;		
	}
	
	/*
	 *  @since 3.0.0
	 */
	public static void createPropertiesTable(List<Property> properties, TcPr tcPr) {
		
		if (tcPr.getTcBorders()!=null) {
			TcPrInner.TcBorders tcBorders = tcPr.getTcBorders();
			if (tcBorders.getTop()!=null) 
				properties.add(new BorderTop(tcBorders.getTop()) );				
			if (tcBorders.getBottom()!=null) 
				properties.add(new BorderBottom(tcBorders.getBottom()) );				
			if (tcBorders.getLeft()!=null) 
				properties.add(new BorderLeft(tcBorders.getLeft()) );				
			if (tcBorders.getRight()!=null) 
				properties.add(new BorderRight(tcBorders.getRight()) );	
		}
		if (tcPr.getVAlign()!=null) {
			properties.add(new org.docx4j.model.properties.table.tc.TextAlignmentVertical(tcPr.getVAlign() ) );
		}
		if (tcPr.getShd()!=null) {
			properties.add(new Shading(tcPr.getShd())); 
		}
		if (tcPr.getTextDirection() != null ) {
			properties.add(new TextDir(tcPr.getTextDirection())); 			
		}
		
	}
	
	public static void createProperties(List<Property> properties, TcPr tcPr) {
		createPropertiesTable(properties, tcPr);

		// Why is this done here rather than in createPropertiesTable (or vice versa)?
		if (tcPr.getTcMar() != null) {
			TcMar tcMar = tcPr.getTcMar();
			if (tcMar.getTop() != null)
				properties.add(new CellMarginTop(tcMar.getTop()));
			if (tcMar.getBottom() != null)
				properties.add(new CellMarginBottom(tcMar.getBottom()));
			// w:start over w:left, w:end over w:right, as Word reads them (round cr089-w2; @since 17.3.8)
			if (org.docx4j.model.table.CellMargins.left(tcMar) != null)
				properties.add(new CellMarginLeft(org.docx4j.model.table.CellMargins.left(tcMar)));
			if (org.docx4j.model.table.CellMargins.right(tcMar) != null)
				properties.add(new CellMarginRight(org.docx4j.model.table.CellMargins.right(tcMar)));
		}
		
	}

	public static List<Property> createProperties(OpcPackage wmlPackage, RPr rPr) {
		
		List<Property> properties = new ArrayList<Property>();
		
		// a complex-script run (w:rtl or w:cs on) is drawn with w:bCs, w:iCs and w:szCs (17.3.9)
		if (ComplexScriptFormatting.bold(rPr) != null)
			properties.add(new Bold(ComplexScriptFormatting.bold(rPr)) );
		if (rPr.getBdr() != null)
			properties.add(new RBorder(rPr.getBdr()));
		// HTML gets text-transform/font-variant; for PDF, RunFontSelector transforms
		// the text itself (FO has no equivalent property).  @since 17.0.5
		if (rPr.getCaps() != null)
			properties.add(new Caps(rPr.getCaps()) );
		if (rPr.getSmallCaps() != null)
			properties.add(new SmallCaps(rPr.getSmallCaps()) );
		if (rPr.getColor() != null)
			properties.add(new FontColor(rPr.getColor()) );
//		if (rPr.getCs() != null)
//			dest.setCs(rPr.getCs());
//		if (rPr.getEastAsianLayout() != null)
//			dest.setEastAsianLayout(rPr.getEastAsianLayout());
//		if (rPr.getEffect() != null)
//			dest.setEffect(rPr.getEffect());
//		if (rPr.getEmboss() != null)
//			dest.setEmboss(rPr.getEmboss());
//		if (rPr.getFitText() != null)
//			dest.setFitText(rPr.getFitText());
		if (rPr.getHighlight() != null)
			properties.add(new HighlightColor(rPr.getHighlight()));
		if (ComplexScriptFormatting.italic(rPr) != null)
			properties.add(new Italics(ComplexScriptFormatting.italic(rPr)) );
//		if (rPr.getImprint() != null)
//			dest.setImprint(rPr.getImprint());
//		if (rPr.getKern() != null)
//			dest.setKern(rPr.getKern());
		if (rPr.getLang() != null)
			properties.add(new Lang(rPr.getLang()));
//		if (rPr.getNoProof() != null)
//			dest.setNoProof(rPr.getNoProof());
//		if (rPr.getOMath() != null)
//			dest.setOMath(rPr.getOMath());
//		if (rPr.getOutline() != null)
//			dest.setOutline(rPr.getOutline());
//		if (rPr.getPosition() != null)
//			dest.setPosition(rPr.getPosition());
		
		
		// RFonts is done at the w:t level, via RunFontSelector
//		if (rPr.getRFonts() != null)
//			properties.add(new Font(wmlPackage, rPr.getRFonts() ) );
		
		
//		if (rPr.getRPrChange() != null)
//			dest.setRPrChange(rPr.getRPrChange());
//		if (rPr.getRStyle() != null)
//			dest.setRStyle(rPr.getRStyle());
		
		if (rPr.getRtl() != null)
			properties.add(new TextDirection(rPr.getRtl() ));
		
//		if (rPr.getShadow() != null)
//			dest.setShadow(rPr.getShadow());
		if (rPr.getShd() != null)
			properties.add(new RShading(rPr.getShd()));
//		if (rPr.getSmallCaps() != null)
//			dest.setSmallCaps(rPr.getSmallCaps());
//		if (rPr.getSnapToGrid() != null)
//			dest.setSnapToGrid(rPr.getSnapToGrid());
		if (rPr.getSpacing() != null)
			properties.add(new org.docx4j.model.properties.run.Spacing(rPr.getSpacing()));
//		if (rPr.getSpecVanish() != null)
//			dest.setSpecVanish(rPr.getSpecVanish());
		if (ComplexScriptFormatting.size(rPr) != null)
			properties.add(new FontSize(ComplexScriptFormatting.size(rPr) ) );
		// underline, strike and double strike drawn together (CR-062)
		if (TextDecoration.stated(rPr.getU(), rPr.getStrike(), rPr.getDstrike()))
			properties.add(new TextDecoration(rPr.getU(), rPr.getStrike(), rPr.getDstrike()));
		if (rPr.getEm() != null)
			properties.add(new Emphasis(rPr.getEm()));
//		if (rPr.getVanish() != null)
//			dest.setVanish(rPr.getVanish());
		if (rPr.getVertAlign() != null)
			properties.add(new VerticalAlignment(rPr.getVertAlign()) );
//		if (rPr.getW() != null)
//			dest.setW(rPr.getW());
//		if (rPr.getWebHidden() != null)
//			dest.setWebHidden(rPr.getWebHidden());
		// a run's Word 2010 text effects (CR-083 phase 5), after FontColor: a solid w14:textFill is the run's colour
		// over w:color's; in HTML its outline, gradient, shadow and glow as CSS (D23)
		if (rPr.getTextFill() != null)
			properties.add(new TextFill(rPr.getTextFill()));
		if (rPr.getTextOutline() != null)
			properties.add(new TextOutline(rPr.getTextOutline()));
		if (rPr.getGlow() != null || rPr.getShadow14() != null || rPr.getReflection() != null)
			properties.add(new TextShadow(rPr));
		if (rPr.getProps3D() != null || rPr.getScene3D() != null)
			properties.add(new TextThreeD(rPr));
		
		return setThemeColors(properties, themeColors(wmlPackage));		
	}

	public static List<Property> createProperties(OpcPackage wmlPackage, ParaRPr rPr) {
		
		List<Property> properties = new ArrayList<Property>();
		
		// a complex-script run (w:rtl or w:cs on) is drawn with w:bCs, w:iCs and w:szCs (17.3.9)
		if (ComplexScriptFormatting.bold(rPr) != null)
			properties.add(new Bold(ComplexScriptFormatting.bold(rPr)) );
//		if (rPr.getBdr() != null)
//			properties.add(new RBorder(rPr.getBdr()));
		// HTML gets text-transform/font-variant; for PDF, RunFontSelector transforms
		// the text itself (FO has no equivalent property).  @since 17.0.5
		if (rPr.getCaps() != null)
			properties.add(new Caps(rPr.getCaps()) );
		if (rPr.getSmallCaps() != null)
			properties.add(new SmallCaps(rPr.getSmallCaps()) );
		if (rPr.getColor() != null)
			properties.add(new FontColor(rPr.getColor()) );
//		if (rPr.getCs() != null)
//			dest.setCs(rPr.getCs());
//		if (rPr.getEastAsianLayout() != null)
//			dest.setEastAsianLayout(rPr.getEastAsianLayout());
//		if (rPr.getEffect() != null)
//			dest.setEffect(rPr.getEffect());
//		if (rPr.getEmboss() != null)
//			dest.setEmboss(rPr.getEmboss());
//		if (rPr.getFitText() != null)
//			dest.setFitText(rPr.getFitText());
//		if (rPr.getHighlight() != null)
//			properties.add(new HighlightColor(rPr.getHighlight()));
		if (ComplexScriptFormatting.italic(rPr) != null)
			properties.add(new Italics(ComplexScriptFormatting.italic(rPr)) );
//		if (rPr.getImprint() != null)
//			dest.setImprint(rPr.getImprint());
//		if (rPr.getKern() != null)
//			dest.setKern(rPr.getKern());
//		if (rPr.getLang() != null)
//			dest.setLang(rPr.getLang());
//		if (rPr.getNoProof() != null)
//			dest.setNoProof(rPr.getNoProof());
//		if (rPr.getOMath() != null)
//			dest.setOMath(rPr.getOMath());
//		if (rPr.getOutline() != null)
//			dest.setOutline(rPr.getOutline());
//		if (rPr.getPosition() != null)
//			dest.setPosition(rPr.getPosition());
		
		// RFonts is done at the w:t level, via RunFontSelector
//		if (rPr.getRFonts() != null)
//			properties.add(new Font(wmlPackage, rPr.getRFonts() ) );
		
//		if (rPr.getRPrChange() != null)
//			dest.setRPrChange(rPr.getRPrChange());
//		if (rPr.getRStyle() != null)
//			dest.setRStyle(rPr.getRStyle());
//		if (rPr.getRtl() != null)
//			dest.setRtl(rPr.getRtl());
//		if (rPr.getShadow() != null)
//			dest.setShadow(rPr.getShadow());
//		if (rPr.getShd() != null)
//			properties.add(new RShading(rPr.getShd()));
//		if (rPr.getSmallCaps() != null)
//			dest.setSmallCaps(rPr.getSmallCaps());
//		if (rPr.getSnapToGrid() != null)
//			dest.setSnapToGrid(rPr.getSnapToGrid());
		if (rPr.getSpacing() != null)
			properties.add(new org.docx4j.model.properties.run.Spacing(rPr.getSpacing()));
		
//		if (rPr.getSpecVanish() != null)
//			dest.setSpecVanish(rPr.getSpecVanish());
		if (ComplexScriptFormatting.size(rPr) != null)
			properties.add(new FontSize(ComplexScriptFormatting.size(rPr) ) );
		// underline, strike and double strike drawn together (CR-062)
		if (TextDecoration.stated(rPr.getU(), rPr.getStrike(), rPr.getDstrike()))
			properties.add(new TextDecoration(rPr.getU(), rPr.getStrike(), rPr.getDstrike()));
		if (rPr.getEm() != null)
			properties.add(new Emphasis(rPr.getEm()));
//		if (rPr.getVanish() != null)
//			dest.setVanish(rPr.getVanish());
		if (rPr.getVertAlign() != null)
			properties.add(new VerticalAlignment(rPr.getVertAlign()) );
//		if (rPr.getW() != null)
//			dest.setW(rPr.getW());
//		if (rPr.getWebHidden() != null)
//			dest.setWebHidden(rPr.getWebHidden());
		
		// the mark's solid w14:textFill, the colour of the paragraph's number (CR-083 phase 5)
		if (rPr.getTextFill() != null)
			properties.add(new TextFill(rPr.getTextFill()));
		
		return setThemeColors(properties, themeColors(wmlPackage));		
	}
	

		/** Word's HTML auto paragraph spacing: 14pt. @since 17.0.5 */
	public static final BigInteger HTML_AUTO_SPACING_TWIPS = BigInteger.valueOf(280);

	public static List<Property> createProperties(OpcPackage wmlPackage, PPr pPr) {
		
		List<Property> properties = new ArrayList<Property>();
		
//		if (pPr.getAdjustRightInd() != null)
//			dest.setAdjustRightInd(pPr.getAdjustRightInd());
//		if (pPr.getAutoSpaceDE() != null)
//			dest.setAutoSpaceDE(pPr.getAutoSpaceDE());
//		if (pPr.getAutoSpaceDN() != null)
//			dest.setAutoSpaceDN(pPr.getAutoSpaceDN());
		if (pPr.getBidi() != null)
			properties.add(new Bidi(pPr.getBidi()));
//		if (pPr.getCnfStyle() != null)
//			dest.setCnfStyle(pPr.getCnfStyle());
//		if (pPr.getContextualSpacing() != null)
//			dest.setContextualSpacing(pPr.getContextualSpacing());
//		if (pPr.getDivId() != null)
//			dest.setDivId(pPr.getDivId());
//		if (pPr.getFramePr() != null)
//			dest.setFramePr(pPr.getFramePr());
		if (pPr.getJc() != null)
			properties.add(new Justification(pPr.getJc()));
		if (pPr.getKeepLines() != null)
			properties.add(new KeepLines(pPr.getKeepLines()));
		if (pPr.getKeepNext() != null)
			properties.add(new KeepNext(pPr.getKeepNext()));
//		if (pPr.getKinsoku() != null)
//			dest.setKinsoku(pPr.getKinsoku());
//		if (pPr.getMirrorIndents() != null)
//			dest.setMirrorIndents(pPr.getMirrorIndents());
		
		Indent indent = null; 
		if (pPr.getNumPr() == null) {
			log.debug("No numPr.. ") ; 									
		} else {
			// Numbering is mostly handled directly in the HTML & PDF stylesheets			
			properties.add(new NumberingProperty(pPr.getNumPr()));
		}
		
		if (pPr.getInd() != null) {
            if(log.isDebugEnabled()) {
                log.debug("Indent from ppr: " + XmlUtils.marshaltoString(pPr.getInd(), true, true));
            }
			properties.add(new Indent(pPr.getInd()));			
		}
		
		if (pPr.getOutlineLvl() != null)
			properties.add(new OutlineLevel(pPr.getOutlineLvl()));
		
//		if (pPr.getOverflowPunct() != null)
//			dest.setOverflowPunct(pPr.getOverflowPunct());
		if (pPr.getPageBreakBefore() != null)
			properties.add(new PageBreakBefore(pPr.getPageBreakBefore()));
		if (pPr.getPBdr() != null) {
			PBdr pBdr = pPr.getPBdr();
			if (pBdr.getTop()!=null) 
				properties.add(new PBorderTop(pBdr.getTop()) );				
			if (pBdr.getBottom()!=null) 
				properties.add(new PBorderBottom(pBdr.getBottom()) );				
			if (pBdr.getLeft()!=null) 
				properties.add(new PBorderLeft(pBdr.getLeft()) );				
			if (pBdr.getRight()!=null) 
				properties.add(new PBorderRight(pBdr.getRight()) );	
		}
//		if (pPr.getPPrChange() != null)
//			dest.setPPrChange(pPr.getPPrChange());
//		if (pPr.getPStyle() != null)
//			dest.setPStyle(pPr.getPStyle());
//		if (pPr.getSectPr() != null)
//			dest.setSectPr(pPr.getSectPr());
		if (pPr.getShd() != null)
			properties.add(new PShading(pPr.getShd()));
//		if (pPr.getSnapToGrid() != null)
//			dest.setSnapToGrid(pPr.getSnapToGrid());
				if (pPr.getSpacing() != null) {
			Spacing spacing = pPr.getSpacing();
			// HTML auto spacing (beforeAutospacing/afterAutospacing): Word uses 14pt,
			// combined with the neighbour by "larger of the two" like any other spacing
			// (measured, Word 365, CR-001 spacing-autospacing probe), unless the
			// compat setting doNotUseHTMLParagraphAutoSpacing says to use the explicit
			// values.  @since 17.0.5
			boolean autoSpacing = !(wmlPackage instanceof WordprocessingMLPackage)
					|| !DocumentSettingsPart.isDoNotUseHTMLParagraphAutoSpacing((WordprocessingMLPackage)wmlPackage);
			if (autoSpacing && Boolean.TRUE.equals(spacing.isBeforeAutospacing())) { // null when absent (CR-059)
				properties.add(new SpaceBefore(HTML_AUTO_SPACING_TWIPS));
			} else if (spacing.getBefore()!=null) {
				properties.add(new SpaceBefore(spacing.getBefore()));
			}
			if (autoSpacing && Boolean.TRUE.equals(spacing.isAfterAutospacing())) {
				properties.add(new SpaceAfter(HTML_AUTO_SPACING_TWIPS));
			} else if (spacing.getAfter()!=null) {
				properties.add(new SpaceAfter(spacing.getAfter()));				
			}
			if (spacing.getLine()!=null) {
				properties.add(new LineSpacing(spacing.getLine()));								
			}
			// Others not implemented:
			// "beforeLines" 
			// beforeAutospacing" 
			// afterLines" 
			// afterAutospacing" 
			// lineRule" 
		}
//		if (pPr.getSuppressAutoHyphens() != null)
//			dest.setSuppressAutoHyphens(pPr.getSuppressAutoHyphens());
//		if (pPr.getSuppressLineNumbers() != null)
//			dest.setSuppressLineNumbers(pPr.getSuppressLineNumbers());
//		if (pPr.getSuppressOverlap() != null)
//			dest.setSuppressOverlap(pPr.getSuppressOverlap());
		if (pPr.getTabs() != null)
			properties.add(new Tabs(pPr.getTabs()));
		if (pPr.getTextAlignment() != null)
			properties.add(new TextAlignmentVertical(pPr.getTextAlignment()));
//		if (pPr.getTextboxTightWrap() != null)
//			dest.setTextboxTightWrap(pPr.getTextboxTightWrap());
//		if (pPr.getTextDirection() != null)
//			dest.setTextDirection(pPr.getTextDirection());
//		if (pPr.getTopLinePunct() != null)
//			dest.setTopLinePunct(pPr.getTopLinePunct());
		if (pPr.getWidowControl() != null && !pPr.getWidowControl().isVal()) {
			// Word's default (and XSL FO's, widows/orphans 2) is on; only "off" needs saying
			properties.add(new WidowControl(pPr.getWidowControl()));
		}
//		if (pPr.getWordWrap() != null)
//			dest.setWordWrap(pPr.getWordWrap());
		return setThemeColors(properties, themeColors(wmlPackage));		
	}
	
	private static Boolean useHIghlightInRPr = null;
	private static boolean shouldUseHighlightInRPr() {
		
		if (useHIghlightInRPr==null) {
			useHIghlightInRPr = Docx4jProperties.getProperty("docx4j.model.properties.PropertyFactory.createPropertyFromCssName.background-color.useHighlightInRPr", 
					false);
		}
		return useHIghlightInRPr;
	}
	
	

	public static Property createPropertyFromCssName(String name, CSSValue value) {
		
		try {
			// Run properties
			if (name.equals(Bold.CSS_NAME )) {
				// font-weight
				return new Bold(value);
			} else if (name.equals(Italics.CSS_NAME )) {
				// font-style
				return new Italics(value);
			} else if (name.equals("text-decoration")) {
				if (value.getCssText().toLowerCase().equals("line-through")
				        || value.getCssText().toLowerCase().equals("[line-through]")) {
					return new Strike(value);
				} else if (value.getCssText().toLowerCase().equals("underline")
						|| value.getCssText().toLowerCase().equals("[underline]")) {
					return new Underline(value);
				} else if (value.getCssText().toLowerCase().equals("none")) {
					return null;
				} else {
					log.error("What to do for " + name + ":" + value.getCssText());
				}
			} else if (name.equals(FontColor.CSS_NAME )) {
				// color
				return new FontColor(value);
			} else if (name.equals(FontSize.CSS_NAME )) {
				// font-size
				return new FontSize(value);
			} else if (name.equals(RShading.CSS_NAME )) {
			    // background color
			    if(value==null 
			    		|| value.getCssText()==null
			    		|| value.getCssText().trim().length()==0
			    		) {
			    	log.warn("Ignoring CSS property " + name + " with null or empty value");
			        return null;			    	
			    } else if ( value.getCssText().toLowerCase().equals("transparent")){
			        return null;
			    }
			    double alpha = cssAlpha(value.getCssText());
			    if (alpha <= 0) {
			    	return null; // rgba(0,0,0,0) and the like: transparent, not black
			    } else if (alpha < 1) {
			    	String hex = overWhite(((org.docx4j.wml.CTShd)new RShading(value).getObject()).getFill(), alpha);
			    	if (shouldUseHighlightInRPr()) {
			    		Highlight highlight = org.docx4j.jaxb.Context.getWmlObjectFactory().createHighlight();
			    		highlight.setVal("#" + hex);
			    		return highlight.getVal()==null ? null : new HighlightColor(highlight);
			    	}
			    	org.docx4j.wml.CTShd shd = org.docx4j.jaxb.Context.getWmlObjectFactory().createCTShd();
			    	shd.setFill(hex);
			    	return new RShading(shd);
			    }
			    
			    if (shouldUseHighlightInRPr()) {
			    	// Highlight needs "red", not "#FF0000", but our code 
			    	// is ok with this as long as the color is in the enumeration from the spec
			    	HighlightColor highlightColor = new HighlightColor(value);
			    	
//			    	System.out.println(XmlUtils.marshaltoString((Highlight)highlightColor.getObject()));
			    	
			    	
			    	if ( ((Highlight)highlightColor.getObject()).getVal()==null) {
			    		return null; // Word 2010 x64 can't open the docx if it contains <w:highlight/>!
			    	} else {
			    		return highlightColor;
			    	}
			    } else {
			        return new RShading(value);
			    }
			} else if (name.equals(VerticalAlignment.CSS_NAME)) {
			    //default value
			    if(value.getCssText().equals("baseline")){
			        return null;
			    }
			    return new VerticalAlignment(value);
			} else if (name.equals(org.docx4j.model.properties.run.Spacing.CSS_NAME )) {
				return new org.docx4j.model.properties.run.Spacing(value);
			}			
			// Paragraph properties
			if (name.equals(Indent.CSS_NAME )) {
				// left
				return new Indent(value);
			} else if (name.equals(Justification.CSS_NAME )) {
				// text-align
				return new Justification(value);
			} else if (name.equals(KeepNext.CSS_NAME )) {
				// page-break-after
				return new KeepNext(value);
			} else if (name.equals(KeepLines.CSS_NAME )) {
				// page-break-inside
				return new KeepLines(value);
			} else if (name.equals(PageBreakBefore.CSS_NAME)) {
				// page-break-before
				return new PageBreakBefore(value);
			} else if (name.equals(TextAlignmentVertical.CSS_NAME )) {
				// vertical-align
				return new TextAlignmentVertical(value);
			} else if (name.equals(SpaceAfter.CSS_NAME )) {
				// space-after
				return new SpaceAfter(value);
			} else if (name.equals(SpaceBefore.CSS_NAME )) {
				// space-before
				return new SpaceBefore(value);
			} else if (name.equals(LineSpacing.CSS_NAME )) {
				// line-height
				return new LineSpacing(value);
			}
			
			// Note:  paragraph border
			// and padding -> pBorder/[side]/@space
			// are handled in XHTML Importer's ParagraphBorderHelper
			
		} catch (java.lang.UnsupportedOperationException uoe) {
			// TODO: consider whether it is right to catch this,
			// or whether calling code should handle a docx4j exception wrapping this
			log.error("Can't create property from: " + name + ":" + value.getCssText() );
			return null;
		}
		log.debug("How to handle: " + name + "?");
		return null;
	}
	
	/**
	 * Now used to create fill property for paragraph only
	 */
	public static Property createPropertyFromCssNameForPPr(String name, CSSValue value) {
	    try {
	        if (name.equals(PShading.CSS_NAME )) {
	            // background color
	            if(value.getCssText().toLowerCase().equals("transparent")){
	                return null;
	            }
	            double alpha = cssAlpha(value.getCssText());
	            if (alpha <= 0) {
	                return null; // rgba(0,0,0,0) and the like: transparent, not black
	            }
	            if(simpleRGBCheck(value.getCssText())){
	                PShading shading = new PShading(value);
	                if (alpha < 1) {
	                    org.docx4j.wml.CTShd shd = (org.docx4j.wml.CTShd)shading.getObject();
	                    shd.setFill(overWhite(shd.getFill(), alpha));
	                }
	                return shading;
	            }
	        }
	    } catch (java.lang.UnsupportedOperationException uoe) {
	        // TODO: consider whether it is right to catch this,
	        // or whether calling code should handle a docx4j exception wrapping this
	        log.error("Can't create property from: " + name + ":" + value.getCssText() );
	        return null;
	    }
	    log.debug("How to handle: " + name + "?");
	    return null;
	}
	
	/**
	 * The opacity a CSS colour states: the fourth value of rgba() or hsla(), the value after '/' in rgb() or hsl()
	 * (a number, or a percentage), or the last byte of an 8- or 4-digit hex colour; 1 where it states none.  A CSS
	 * parser that reads rgba() (openhtmltopdf from 1.1.100) hands docx4j the red, green and blue alone, so without
	 * this, rgba(0,0,0,0), which browsers write for transparent, became a black fill.
	 *
	 * @since 17.3.5
	 */
	static double cssAlpha(String cssText) {
		if (cssText == null) return 1;
		String v = cssText.trim().toLowerCase(java.util.Locale.ROOT);
		try {
			if (v.startsWith("#")) {
				String h = v.substring(1);
				if (h.length() == 8) return Integer.parseInt(h.substring(6), 16) / 255.0;
				if (h.length() == 4) return Integer.parseInt(h.substring(3), 16) / 15.0;
				return 1;
			}
			int open = v.indexOf('('), close = v.lastIndexOf(')');
			if (!(v.startsWith("rgb") || v.startsWith("hsl")) || open < 0 || close < open) return 1;
			String args = v.substring(open + 1, close);
			String a;
			if (args.contains("/")) {
				a = args.substring(args.indexOf('/') + 1);
			} else {
				String[] parts = args.split(",");
				if (parts.length != 4) return 1;
				a = parts[3];
			}
			a = a.trim();
			double alpha = a.endsWith("%") ? Double.parseDouble(a.substring(0, a.length() - 1)) / 100 : Double.parseDouble(a);
			return Math.max(0, Math.min(1, alpha));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	/** A colour (RRGGBB) at this opacity over white, as RRGGBB: Word has no transparent fill, a page is white */
	static String overWhite(String hex, double alpha) {
		int rgb = Integer.parseInt(hex, 16);
		int r = (int) Math.round(((rgb >> 16) & 0xFF) * alpha + 255 * (1 - alpha));
		int g = (int) Math.round(((rgb >> 8) & 0xFF) * alpha + 255 * (1 - alpha));
		int b = (int) Math.round((rgb & 0xFF) * alpha + 255 * (1 - alpha));
		return String.format("%02X%02X%02X", r, g, b);
	}

	private static boolean simpleRGBCheck(String cssText){
	    if(cssText.contains("#") || cssText.contains("rgb")){
	        return true;
	    }
	    return false;
	}

}
