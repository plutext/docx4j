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
package org.docx4j.model.styles;

import org.docx4j.Docx4jProperties;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.color.WordColors;
import org.docx4j.model.properties.paragraph.Indent;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.openpackaging.parts.WordprocessingML.NumberingDefinitionsPart;
import org.docx4j.sharedtypes.STOnOff;
import org.docx4j.wml.BooleanDefaultTrue;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.CTCnf;
import org.docx4j.wml.CTEm;
import org.docx4j.wml.CTFramePr;
import org.docx4j.wml.CTHeight;
import org.docx4j.wml.CTLanguage;
import org.docx4j.wml.CTShd;
import org.docx4j.wml.CTShortHexNumber;
import org.docx4j.wml.CTSignedHpsMeasure;
import org.docx4j.wml.CTSignedTwipsMeasure;
import org.docx4j.wml.CTTabStop;
import org.docx4j.model.table.CellMargins;
import org.docx4j.wml.CTTblCellMar;
import org.docx4j.wml.CTTblLayoutType;
import org.docx4j.wml.CTTblLook;
import org.docx4j.wml.CTTblOverlap;
import org.docx4j.wml.CTTblPPr;
import org.docx4j.wml.CTTblPrBase;
import org.docx4j.wml.CTTblPrBase.TblStyle;
import org.docx4j.wml.CTTblPrBase.TblStyleColBandSize;
import org.docx4j.wml.CTTblPrBase.TblStyleRowBandSize;
import org.docx4j.wml.CTTblStylePr;
import org.docx4j.wml.CTTextEffect;
import org.docx4j.wml.CTTextScale;
import org.docx4j.wml.CTTextboxTightWrap;
import org.docx4j.wml.CTTrPrBase.GridAfter;
import org.docx4j.wml.CTTrPrBase.GridBefore;
import org.docx4j.wml.CTVerticalAlignRun;
import org.docx4j.wml.CTVerticalJc;
import org.docx4j.wml.Color;
import org.docx4j.wml.Highlight;
import org.docx4j.wml.HpsMeasure;
import org.docx4j.wml.Jc;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase;
import org.docx4j.wml.PPrBase.Ind;
import org.docx4j.wml.PPrBase.NumPr;
import org.docx4j.wml.PPrBase.OutlineLvl;
import org.docx4j.wml.PPrBase.PBdr;
import org.docx4j.wml.PPrBase.PStyle;
import org.docx4j.wml.PPrBase.Spacing;
import org.docx4j.wml.PPrBase.TextAlignment;
import org.docx4j.wml.ParaRPr;
import org.docx4j.wml.RFonts;
import org.docx4j.wml.RPr;
import org.docx4j.wml.RStyle;
import org.docx4j.wml.STBorder;
import org.docx4j.wml.STDropCap;
import org.docx4j.wml.STEm;
import org.docx4j.wml.STHAnchor;
import org.docx4j.wml.STHeightRule;
import org.docx4j.wml.STHint;
import org.docx4j.wml.STLineSpacingRule;
import org.docx4j.wml.STTabJc;
import org.docx4j.wml.STShd;
import org.docx4j.wml.STTblLayoutType;
import org.docx4j.wml.STTblOverlap;
import org.docx4j.wml.STTblStyleOverrideType;
import org.docx4j.wml.STTextEffect;
import org.docx4j.wml.STTheme;
import org.docx4j.wml.STThemeColor;
import org.docx4j.wml.STVAnchor;
import org.docx4j.wml.STVerticalAlignRun;
import org.docx4j.wml.STVerticalJc;
import org.docx4j.wml.STWrap;
import org.docx4j.wml.STXAlign;
import org.docx4j.wml.STYAlign;
import org.docx4j.wml.SectPr;
import org.docx4j.wml.Style;
import org.docx4j.wml.Style.BasedOn;
import org.docx4j.wml.Tabs;
import org.docx4j.wml.TblBorders;
import org.docx4j.wml.TblWidth;
import org.docx4j.wml.TcMar;
import org.docx4j.wml.TcPr;
import org.docx4j.wml.TcPrInner.GridSpan;
import org.docx4j.wml.TcPrInner.HMerge;
import org.docx4j.wml.TcPrInner.TcBorders;
import org.docx4j.wml.TcPrInner.VMerge;
import org.docx4j.wml.TextDirection;
import org.docx4j.wml.TrPr;
import org.docx4j.wml.U;
import org.docx4j.wml.UnderlineEnumeration;
import org.docx4j.wml.WordRepairs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.xml.bind.JAXBElement;
import javax.xml.namespace.QName;
import java.math.BigInteger;
import java.util.List;

/*
 *  @author Alberto Zerolo
 *  @since 3.0.0
 *  
*/
public class StyleUtil {
	
	protected static Logger log = LoggerFactory.getLogger(StyleUtil.class);	
	
	
	public static final String CHARACTER_STYLE = "character";
	public static final String PARAGRAPH_STYLE = "paragraph";
	public static final String TABLE_STYLE = "table";
	public static final String NUMBERING_STYLE = "numbering";

/////////////////////////////////////////////
// areEqual-Methods
/////////////////////////////////////////////
	public static boolean areEqual(Style style1, Style style2, boolean compareIDs) {
		if (style1 == style2) 
			return true;
		if (((style1 != null) && (style2 == null)) || ((style1 == null) && (style2 != null)))
			return false;
		
		if ((compareIDs && (!areEqual(style1.getStyleId(), style2.getStyleId()))) ||
			(!areEqual(style1.getType(), style2.getType()))) {
			return false;
		}
		if (CHARACTER_STYLE.equals(style1.getType())) {
			return areEqual(style1.getBasedOn(), style2.getBasedOn()) && 
			       areEqual(style1.getRPr(), style2.getRPr());
		}
		else if (PARAGRAPH_STYLE.equals(style1.getType()) || 
				 NUMBERING_STYLE.equals(style1.getType())) {
			return areEqual(style1.getBasedOn(), style2.getBasedOn()) &&
				   areEqual(style1.getRPr(), style2.getRPr()) &&
			       areEqual(style1.getPPr(), style2.getPPr());
		}
		else if (TABLE_STYLE.equals(style1.getType())) {
			return areEqual(style1.getBasedOn(), style2.getBasedOn()) &&
			       areEqual(style1.getTblPr(), style2.getTblPr()) &&
				   areEqual(style1.getTcPr(), style2.getTcPr()) &&
				   areEqual(style1.getTblStylePr(), style2.getTblStylePr());
			
		}
		throw new IllegalArgumentException("Invalid style type: " + style1.getType());
	}

	public static boolean areEqual(PPr pPr1, PPr pPr2) {
		return (pPr1 == pPr2) ||
			((pPr1 != null) && (pPr2 != null) &&
			  areEqual((PPrBase)pPr1, (PPrBase)pPr2) &&
			  areEqual(pPr1.getRPr(), pPr2.getRPr()) &&
			  areEqual(pPr1.getSectPr(), pPr2.getSectPr())			  
			);
	}
	
	/**
	 * @param sectPr1
	 * @param sectPr2
	 * @return
	 * @since 3.2
	 */
	public static boolean areEqual(SectPr sectPr1, SectPr sectPr2) {

		log.warn("TODO: implementation for SectPr is incomplete; contributions welcome");						
		
		return (sectPr1 == sectPr2) ||
				((sectPr1 != null) && (sectPr2 != null) &&	
						areEqual(sectPr1.getFormProt() , sectPr2.getFormProt()) &&
						areEqual(sectPr1.getVAlign() , sectPr2.getVAlign()) &&
						areEqual(sectPr1.getNoEndnote(), sectPr2.getNoEndnote()) &&
						areEqual(sectPr1.getTitlePg() , sectPr2.getTitlePg()) &&
						areEqual(sectPr1.getTextDirection(), sectPr2.getTextDirection()) &&
						areEqual(sectPr1.getBidi(), sectPr2.getBidi()) &&
						areEqual(sectPr1.getRtlGutter(), sectPr2.getRtlGutter()) 
						
// TODO						
//						areEqual(sectPr1.getDocGrid() , sectPr2.getDocGrid()) &&
//						areEqual(sectPr1.getEGHdrFtrReferences(), sectPr2.getEGHdrFtrReferences()) &&
//						areEqual(sectPr1.getFootnotePr(), sectPr2.getFootnotePr()) &&
//						areEqual(sectPr1.getEndnotePr(), sectPr2.getEndnotePr()) &&
//						areEqual(sectPr1.getType() , sectPr2.getType()) &&
//						areEqual(sectPr1.getPgSz() , sectPr2.getPgSz()) &&
//						areEqual(sectPr1.getPgMar(), sectPr2.getPgMar()) &&
//						areEqual(sectPr1.getPaperSrc(), sectPr2.getPaperSrc()) &&
//						areEqual(sectPr1.getPgBorders() , sectPr2.getPgBorders()) &&
//						areEqual(sectPr1.getLnNumType(), sectPr2.getLnNumType()) &&
//						areEqual(sectPr1.getPgNumType(), sectPr2.getPgNumType()) &&
//						areEqual(sectPr1.getCols() , sectPr2.getCols()) &&
//						areEqual(sectPr1.getPrinterSettings(), sectPr2.getPrinterSettings()) &&
//						areEqual(sectPr1.getFootnoteColumns(), sectPr2.getFootnoteColumns()) 
					  
					);
												
	}

	public static boolean areEqual(PPrBase pPrBase1, PPrBase pPrBase2) {
		return (pPrBase1 == pPrBase2) ||
			(   (pPrBase1 != null) && (pPrBase2 != null) &&
				areEqual(pPrBase1.getPStyle(), pPrBase2.getPStyle()) &&	
				areEqual(pPrBase1.getKeepNext(), pPrBase2.getKeepNext()) &&	
				areEqual(pPrBase1.getKeepLines(), pPrBase2.getKeepLines()) &&	
				areEqual(pPrBase1.getPageBreakBefore(), pPrBase2.getPageBreakBefore()) &&	
				areEqual(pPrBase1.getFramePr(), pPrBase2.getFramePr()) &&	
				areEqual(pPrBase1.getWidowControl(), pPrBase2.getWidowControl()) &&	
				areEqual(pPrBase1.getNumPr(), pPrBase2.getNumPr()) &&	
				areEqual(pPrBase1.getSuppressLineNumbers(), pPrBase2.getSuppressLineNumbers()) &&	
				areEqual(pPrBase1.getPBdr(), pPrBase2.getPBdr()) &&	
				areEqual(pPrBase1.getShd(), pPrBase2.getShd()) &&	
				areEqual(pPrBase1.getTabs(), pPrBase2.getTabs()) &&	
				areEqual(pPrBase1.getSuppressAutoHyphens(), pPrBase2.getSuppressAutoHyphens()) &&	
				areEqual(pPrBase1.getKinsoku(), pPrBase2.getKinsoku()) &&	
				areEqual(pPrBase1.getWordWrap(), pPrBase2.getWordWrap()) &&	
				areEqual(pPrBase1.getOverflowPunct(), pPrBase2.getOverflowPunct()) &&	
				areEqual(pPrBase1.getTopLinePunct(), pPrBase2.getTopLinePunct()) &&	
				areEqual(pPrBase1.getAutoSpaceDE(), pPrBase2.getAutoSpaceDE()) &&	
				areEqual(pPrBase1.getAutoSpaceDN(), pPrBase2.getAutoSpaceDN()) &&	
				areEqual(pPrBase1.getBidi(), pPrBase2.getBidi()) &&	
				areEqual(pPrBase1.getAdjustRightInd(), pPrBase2.getAdjustRightInd()) &&	
				areEqual(pPrBase1.getSnapToGrid(), pPrBase2.getSnapToGrid()) &&	
				areEqual(pPrBase1.getSpacing(), pPrBase2.getSpacing()) &&	
				areEqual(pPrBase1.getInd(), pPrBase2.getInd()) &&	
				areEqual(pPrBase1.getContextualSpacing(), pPrBase2.getContextualSpacing()) &&	
				areEqual(pPrBase1.getMirrorIndents(), pPrBase2.getMirrorIndents()) &&	
				areEqual(pPrBase1.getSuppressOverlap(), pPrBase2.getSuppressOverlap()) &&	
				areEqual(pPrBase1.getJc(), pPrBase2.getJc()) &&	
				areEqual(pPrBase1.getTextDirection(), pPrBase2.getTextDirection()) &&	
				areEqual(pPrBase1.getTextAlignment(), pPrBase2.getTextAlignment()) &&	
				areEqual(pPrBase1.getTextboxTightWrap(), pPrBase2.getTextboxTightWrap()) &&	
				areEqual(pPrBase1.getOutlineLvl(), pPrBase2.getOutlineLvl()) &&
				areEqual(pPrBase1.getCnfStyle(), pPrBase2.getCnfStyle())	
			);
	}

	public static boolean areEqual(RPr rPr1, RPr rPr2) {
		return ((rPr1 == rPr2) ||
				((rPr1 != null) && (rPr2 != null) &&
				 areEqual(rPr1.getRStyle(), rPr2.getRStyle()) &&
				 areEqual(rPr1.getRFonts(), rPr2.getRFonts()) &&
				 areEqual(rPr1.getB(), rPr2.getB()) &&
				 areEqual(rPr1.getBCs(), rPr2.getBCs()) &&
				 areEqual(rPr1.getI(), rPr2.getI()) &&
				 areEqual(rPr1.getICs(), rPr2.getICs()) &&
				 areEqual(rPr1.getCaps(), rPr2.getCaps()) &&
				 areEqual(rPr1.getSmallCaps(), rPr2.getSmallCaps()) &&
				 areEqual(rPr1.getStrike(), rPr2.getStrike()) &&
				 areEqual(rPr1.getDstrike(), rPr2.getDstrike()) &&
				 areEqual(rPr1.getOutline(), rPr2.getOutline()) &&
				 areEqual(rPr1.getShadow(), rPr2.getShadow()) &&
				 areEqual(rPr1.getEmboss(), rPr2.getEmboss()) &&
				 areEqual(rPr1.getImprint(), rPr2.getImprint()) &&
				 areEqual(rPr1.getSnapToGrid(), rPr2.getSnapToGrid()) &&
				 areEqual(rPr1.getVanish(), rPr2.getVanish()) &&
				 areEqual(rPr1.getColor(), rPr2.getColor()) &&
			 	 areEqual(rPr1.getSpacing(), rPr2.getSpacing()) &&
				 areEqual(rPr1.getW(), rPr2.getW()) &&
				 areEqual(rPr1.getKern(), rPr2.getKern()) &&
				 areEqual(rPr1.getPosition(), rPr2.getPosition()) &&
				 areEqual(rPr1.getSz(), rPr2.getSz()) &&
				 areEqual(rPr1.getSzCs(), rPr2.getSzCs()) &&
				 areEqual(rPr1.getHighlight(), rPr2.getHighlight()) &&
				 areEqual(rPr1.getU(), rPr2.getU()) &&
				 areEqual(rPr1.getEffect(), rPr2.getEffect()) &&
				 areEqual(rPr1.getBdr(), rPr2.getBdr()) &&
				 areEqual(rPr1.getShd(), rPr2.getShd()) &&
				 areEqual(rPr1.getVertAlign(), rPr2.getVertAlign()) &&
				 areEqual(rPr1.getRtl(), rPr2.getRtl()) &&
				 areEqual(rPr1.getCs(), rPr2.getCs()) &&
				 areEqual(rPr1.getEm(), rPr2.getEm()) &&
				 areEqual(rPr1.getSpecVanish(), rPr2.getSpecVanish()) &&
				 areEqual(rPr1.getOMath(), rPr2.getOMath())
				 
				 // rPr1.getLang()  ??
				 )
			    );
	}

	public static boolean areEqual(ParaRPr rPr1, ParaRPr rPr2) {
		return ((rPr1 == rPr2) ||
				((rPr1 != null) && (rPr2 != null) &&
				 areEqual(rPr1.getRStyle(), rPr2.getRStyle()) &&
				 areEqual(rPr1.getRFonts(), rPr2.getRFonts()) &&
				 areEqual(rPr1.getB(), rPr2.getB()) &&
				 areEqual(rPr1.getBCs(), rPr2.getBCs()) &&
				 areEqual(rPr1.getI(), rPr2.getI()) &&
				 areEqual(rPr1.getICs(), rPr2.getICs()) &&
				 areEqual(rPr1.getCaps(), rPr2.getCaps()) &&
				 areEqual(rPr1.getSmallCaps(), rPr2.getSmallCaps()) &&
				 areEqual(rPr1.getStrike(), rPr2.getStrike()) &&
				 areEqual(rPr1.getDstrike(), rPr2.getDstrike()) &&
				 areEqual(rPr1.getOutline(), rPr2.getOutline()) &&
				 areEqual(rPr1.getShadow(), rPr2.getShadow()) &&
				 areEqual(rPr1.getEmboss(), rPr2.getEmboss()) &&
				 areEqual(rPr1.getImprint(), rPr2.getImprint()) &&
				 areEqual(rPr1.getSnapToGrid(), rPr2.getSnapToGrid()) &&
				 areEqual(rPr1.getVanish(), rPr2.getVanish()) &&
				 areEqual(rPr1.getColor(), rPr2.getColor()) &&
			 	 areEqual(rPr1.getSpacing(), rPr2.getSpacing()) &&
				 areEqual(rPr1.getW(), rPr2.getW()) &&
				 areEqual(rPr1.getKern(), rPr2.getKern()) &&
				 areEqual(rPr1.getPosition(), rPr2.getPosition()) &&
				 areEqual(rPr1.getSz(), rPr2.getSz()) &&
				 areEqual(rPr1.getSzCs(), rPr2.getSzCs()) &&
				 areEqual(rPr1.getHighlight(), rPr2.getHighlight()) &&
				 areEqual(rPr1.getU(), rPr2.getU()) &&
				 areEqual(rPr1.getEffect(), rPr2.getEffect()) &&
				 areEqual(rPr1.getBdr(), rPr2.getBdr()) &&
				 areEqual(rPr1.getShd(), rPr2.getShd()) &&
				 areEqual(rPr1.getVertAlign(), rPr2.getVertAlign()) &&
				 areEqual(rPr1.getRtl(), rPr2.getRtl()) &&
				 areEqual(rPr1.getCs(), rPr2.getCs()) &&
				 areEqual(rPr1.getEm(), rPr2.getEm()) &&
				 areEqual(rPr1.getSpecVanish(), rPr2.getSpecVanish()) &&
				 areEqual(rPr1.getOMath(), rPr2.getOMath())
				 )
			    );
	}

	public static boolean areEqual(CTTblPrBase tblPr1, CTTblPrBase tblPr2) {
		return ((tblPr1 == tblPr2) ||
				((tblPr1 != null) && (tblPr2 != null) &&
				 areEqual(tblPr1.getTblStyle(), tblPr2.getTblStyle()) &&
				 areEqual(tblPr1.getTblpPr(), tblPr2.getTblpPr()) &&
				 areEqual(tblPr1.getTblOverlap(), tblPr2.getTblOverlap()) &&
				 areEqual(tblPr1.getTblStyleRowBandSize(), tblPr2.getTblStyleRowBandSize()) &&
				 areEqual(tblPr1.getTblStyleColBandSize(), tblPr2.getTblStyleColBandSize()) &&
				 areEqual(tblPr1.getTblW(), tblPr2.getTblW()) &&
				 areEqual(tblPr1.getJc(), tblPr2.getJc()) &&
				 areEqual(tblPr1.getTblCellSpacing(), tblPr2.getTblCellSpacing()) &&
				 areEqual(tblPr1.getTblInd(), tblPr2.getTblInd()) &&
				 areEqual(tblPr1.getTblBorders(), tblPr2.getTblBorders()) &&
				 areEqual(tblPr1.getShd(), tblPr2.getShd()) &&
				 areEqual(tblPr1.getTblLayout(), tblPr2.getTblLayout()) &&
				 areEqual(tblPr1.getTblCellMar(), tblPr2.getTblCellMar()) &&
				 areEqual(tblPr1.getTblLook(), tblPr2.getTblLook())
				)
			   );
	}

	public static boolean areEqual(CTTblLook tblLook1, CTTblLook tblLook2) {
		return ((tblLook1 == tblLook2) || 
				((tblLook1 !=null) && (tblLook2 !=null) &&
						areEqual(tblLook1.getVal(), tblLook2.getVal()) &&
						areEqual(tblLook1.getFirstColumn(), tblLook2.getFirstColumn()) &&
						areEqual(tblLook1.getFirstRow(), tblLook2.getFirstRow()) &&
						areEqual(tblLook1.getLastColumn(), tblLook2.getLastColumn()) &&
						areEqual(tblLook1.getLastRow(), tblLook2.getLastRow()) &&
						areEqual(tblLook1.getNoHBand(), tblLook2.getNoHBand()) &&
						areEqual(tblLook1.getNoVBand(), tblLook2.getNoVBand())
						)
						);
	}
						
	
	private static boolean areEqual(STOnOff oo1, STOnOff oo2) {
		return (oo1 == oo2);
	}

	public static boolean areEqual(TcPr tcPr1, TcPr tcPr2) {
		return ((tcPr1 == tcPr2) ||
				((tcPr1 != null) && (tcPr2 != null) &&
				 areEqual(tcPr1.getCnfStyle(), tcPr2.getCnfStyle()) &&
				 areEqual(tcPr1.getTcW(), tcPr2.getTcW()) &&
				 areEqual(tcPr1.getGridSpan(), tcPr2.getGridSpan()) &&
				 areEqual(tcPr1.getHMerge(), tcPr2.getHMerge()) &&
				 areEqual(tcPr1.getVMerge(), tcPr2.getVMerge()) &&
				 areEqual(tcPr1.getTcBorders(), tcPr2.getTcBorders()) &&
				 areEqual(tcPr1.getShd(), tcPr2.getShd()) &&
				 areEqual(tcPr1.getNoWrap(), tcPr2.getNoWrap()) &&
				 areEqual(tcPr1.getTcMar(), tcPr2.getTcMar()) &&
				 areEqual(tcPr1.getTextDirection(), tcPr2.getTextDirection()) &&
				 areEqual(tcPr1.getTcFitText(), tcPr2.getTcFitText()) &&
				 areEqual(tcPr1.getVAlign(), tcPr2.getVAlign()) &&
				 areEqual(tcPr1.getHideMark(), tcPr2.getHideMark())
				)
			   );
	}

	public static boolean areEqual(List<CTTblStylePr> tblStylePrList1, List<CTTblStylePr> tblStylePrList2) {
		if (tblStylePrList1 == tblStylePrList2)
			return true;
		if (((tblStylePrList1 == null) && (tblStylePrList2 != null)) || ((tblStylePrList1 != null) && (tblStylePrList2 == null)))
			return false;
		if (tblStylePrList1.size() != tblStylePrList2.size())
			return false;
		
		for (int i=0; i<tblStylePrList1.size(); i++)
			if (!areEqual(tblStylePrList1.get(i), tblStylePrList2.get(i)))
				return false;
		return true;
	}

	public static boolean areEqual(CTTblStylePr ctTblStylePr1, CTTblStylePr ctTblStylePr2) {
		return ((ctTblStylePr1 == ctTblStylePr2) ||
				((ctTblStylePr1 != null) && (ctTblStylePr2 != null) &&
				 areEqual(ctTblStylePr1.getPPr(), ctTblStylePr2.getPPr()) &&
				 areEqual(ctTblStylePr1.getRPr(), ctTblStylePr2.getRPr()) &&
				 areEqual(ctTblStylePr1.getTblPr(), ctTblStylePr2.getTblPr()) &&
				 areEqual(ctTblStylePr1.getTrPr(), ctTblStylePr2.getTrPr()) &&
				 areEqual(ctTblStylePr1.getType(), ctTblStylePr2.getType())
			)
		   );
	}

	public static boolean areEqual(OutlineLvl outlineLvl1, OutlineLvl outlineLvl2) {
		return (outlineLvl1 == outlineLvl2) ||
		       ((outlineLvl1 != null) && (outlineLvl2 != null) &&
		        areEqual(outlineLvl1.getVal(), outlineLvl2.getVal()));
	}

	public static boolean areEqual(CTTextboxTightWrap textboxTightWrap1, CTTextboxTightWrap textboxTightWrap2) {
		return (textboxTightWrap1 == textboxTightWrap2) ||
	       ((textboxTightWrap1 != null) && (textboxTightWrap2 != null) &&
	    	((textboxTightWrap1.getVal() == textboxTightWrap2.getVal()) ||
	    	 ((textboxTightWrap1.getVal() != null) &&
	    	   (textboxTightWrap1.getVal().equals(textboxTightWrap2.getVal()))
	    	 ) 		
	    	)
	       );
	}

	public static boolean areEqual(TextAlignment textAlignment1, TextAlignment textAlignment2) {
		return (textAlignment1 == textAlignment2) ||
	       ((textAlignment1 != null) && (textAlignment2 != null) &&
	    	((textAlignment1.getVal() == textAlignment2.getVal()) ||
	    	 ((textAlignment1.getVal() != null) &&
	    	   (textAlignment1.getVal().equals(textAlignment2.getVal()))
	    	 ) 		
	    	)
	       );
	}

	public static boolean areEqual(TextDirection textDirection1, TextDirection textDirection2) {
		return (textDirection1 == textDirection2) ||
	       ((textDirection1 != null) && (textDirection2 != null) &&
	        areEqual(textDirection1.getVal(), textDirection2.getVal()));
	}

	public static boolean areEqual(Jc jc1, Jc jc2) {
		return (jc1 == jc2) ||
	       ((jc1 != null) && (jc2 != null) &&
	    	((jc1.getVal() == jc2.getVal()) ||
	    	 ((jc1.getVal() != null) &&
	    	   (jc1.getVal().equals(jc2.getVal()))
	    	 ) 		
	    	)
	       );
	}

	public static boolean areEqual(Ind ind1, Ind ind2) {
		return ((ind1 == ind2) ||
			((ind1 != null) && (ind2 != null) &&
			 areEqual(ind1.getFirstLine(), ind2.getFirstLine()) &&
			 areEqual(ind1.getFirstLineChars(), ind2.getFirstLineChars()) &&
			 areEqual(ind1.getHanging(), ind2.getHanging()) &&
			 areEqual(ind1.getHangingChars(), ind2.getHangingChars()) &&
			 areEqual(ind1.getLeft(), ind2.getLeft()) &&
			 areEqual(ind1.getLeftChars(), ind2.getLeftChars()) &&
			 areEqual(ind1.getRight(), ind2.getRight()) &&
			 areEqual(ind1.getRightChars(), ind2.getRightChars())
			)
		);
	}

	public static boolean areEqual(Spacing spacing1, Spacing spacing2) {
		return ((spacing1 == spacing2) ||
				((spacing1 != null) && (spacing2 != null) &&
				 areEqual(spacing1.getAfter(), spacing2.getAfter()) &&
				 areEqual(spacing1.getAfterLines(), spacing2.getAfterLines()) &&
				 areEqual(spacing1.getBefore(), spacing2.getBefore()) &&
				 areEqual(spacing1.getBeforeLines(), spacing2.getBeforeLines()) &&
				 areEqual(spacing1.getLine(), spacing2.getLine()) &&
				 ((spacing1.getLineRule() == spacing2.getLineRule()) ||
				  ((spacing1.getLineRule() != null) && 
				   (spacing1.getLineRule().equals(spacing2.getLineRule()))))
				 )
				);
	}

	public static boolean areEqual(Tabs tabs1, Tabs tabs2) {
		if (tabs1 == tabs2)
			return true;
		if (((tabs1 != null) && (tabs2 == null)) || ((tabs1 == null) && (tabs2 != null)))
			return false;
		if (tabs1.getTab() == tabs2.getTab())
			return true;
		if (tabs1.getTab().size() != tabs2.getTab().size())
			return false;
		for (int i=0; i<tabs1.getTab().size(); i++)
			if (!areEqual(tabs1.getTab().get(i), tabs2.getTab().get(i)))
				return false;
		return true;
	}

	public static boolean areEqual(CTTabStop ctTabStop1, CTTabStop ctTabStop2) {
		return ((ctTabStop1 == ctTabStop2) ||
				((ctTabStop1 != null) && (ctTabStop2 != null) &&
				  areEqual(ctTabStop1.getPos(), ctTabStop2.getPos()) &&
						
				 ((ctTabStop1.getVal() == ctTabStop2.getVal()) ||
				  ((ctTabStop1.getVal() != null) && 
				   (ctTabStop1.getVal().equals(ctTabStop2.getVal())))) &&
				   
				 ((ctTabStop1.getLeader() == ctTabStop2.getLeader()) ||
				  ((ctTabStop1.getLeader() != null) && 
				   (ctTabStop1.getLeader().equals(ctTabStop2.getLeader()))))
				 )
			   );
	}

	public static boolean areEqual(CTShd shd1, CTShd shd2) {
		return ((shd1 == shd2) ||
				((shd1 != null) && (shd2 != null) &&
				 areEqual(shd1.getColor(), shd2.getColor()) &&
				 areEqual(shd1.getThemeTint(), shd2.getThemeTint()) &&
				 areEqual(shd1.getThemeShade(), shd2.getThemeShade()) &&
				 areEqual(shd1.getFill(), shd2.getFill()) &&
				 areEqual(shd1.getThemeFillTint(), shd2.getThemeFillTint()) &&
				 areEqual(shd1.getThemeFillShade(), shd2.getThemeFillShade()) &&
				 areEqual(shd1.getThemeColor(), shd2.getThemeColor()) &&
				 areEqual(shd1.getThemeFill(), shd2.getThemeFill()) &&
						
				 ((shd1.getVal() == shd2.getVal()) ||
				  ((shd1.getVal() != null) && 
				   (shd1.getVal().equals(shd2.getVal()))))
				 )
			   );
	}

	public static boolean areEqual(PBdr pBdr1, PBdr pBdr2) {
		return ((pBdr1 == pBdr2) ||
				((pBdr1 != null) && (pBdr2 != null) &&
				 areEqual(pBdr1.getTop(), pBdr2.getTop()) && 
				 areEqual(pBdr1.getLeft(), pBdr2.getLeft()) &&
				 areEqual(pBdr1.getBottom(), pBdr2.getBottom()) &&
				 areEqual(pBdr1.getRight(), pBdr2.getRight()) &&
				 areEqual(pBdr1.getBetween(), pBdr2.getBetween()) &&
				 areEqual(pBdr1.getBar(), pBdr2.getBar())
				)
			   );
	}

	public static boolean areEqual(CTBorder border1, CTBorder border2) {
		return ((border1 == border2) ||
				((border1 != null) && (border2 != null) &&
				 areEqual(border1.getColor(), border2.getColor()) &&
				 areEqual(border1.getSpace(), border2.getSpace()) && 
				 areEqual(border1.getSz(), border2.getSz()) && 
				 areEqual(border1.getThemeColor(), border2.getThemeColor()) && 
				 areEqual(border1.getThemeShade(), border2.getThemeShade()) && 
				 areEqual(border1.getThemeTint(), border2.getThemeTint()) &&
				 
				 ((border1.getVal() == border2.getVal()) ||
						  ((border1.getVal() != null) && 
						   (border1.getVal().equals(border2.getVal()))))
				 
				)
			   );
	}

	public static boolean areEqual(NumPr numPr1, NumPr numPr2) {
		// Comparing the numbering format would require looking into the 
		// numbering definitions part, for this reason only the id is 
		// checked
		return ((numPr1 == numPr2) ||
				((numPr1 != null) && (numPr2 != null) &&
				 ((numPr1.getNumId() == numPr2.getNumId()) ||
				  ((numPr1.getNumId() != null) && (numPr2.getNumId() != null) &&
				  areEqual(numPr1.getNumId().getVal(), numPr2.getNumId().getVal()))
				 )
				)
			   );
	}

	public static boolean areEqual(CTFramePr framePr1, CTFramePr framePr2) {
		return ((framePr1 == framePr2) ||
				((framePr1 != null) && (framePr2 != null) &&
				 areEqual(framePr1.getDropCap(), framePr2.getDropCap()) &&
				 areEqual(framePr1.getLines(), framePr2.getLines()) &&
				 areEqual(framePr1.getW(), framePr2.getW()) &&
				 areEqual(framePr1.getH(), framePr2.getH()) &&
				 areEqual(framePr1.getVSpace(), framePr2.getVSpace()) && 
				 areEqual(framePr1.getHSpace(), framePr2.getHSpace()) &&
				 areEqual(framePr1.getWrap(), framePr2.getWrap()) &&
				 areEqual(framePr1.getHAnchor(), framePr2.getHAnchor()) &&
				 areEqual(framePr1.getVAnchor(), framePr2.getVAnchor()) &&
				 areEqual(framePr1.getX(), framePr2.getX()) &&
				 areEqual(framePr1.getXAlign(), framePr2.getXAlign()) && 
				 areEqual(framePr1.getY(), framePr2.getY()) &&
				 areEqual(framePr1.getYAlign(), framePr2.getYAlign()) &&
				 areEqual(framePr1.getHRule(), framePr2.getHRule()) &&
				 (framePr1.isAnchorLock() == framePr2.isAnchorLock())
				 )
			    );
	}

	public static boolean areEqual(CTCnf cnfStyle1, CTCnf cnfStyle2) {
		return (cnfStyle1 == cnfStyle2) ||
			   ((cnfStyle1 != null) && (cnfStyle2 != null) &&
		       areEqual(cnfStyle1.getVal(), cnfStyle2.getVal()) &&
		       areEqual(cnfStyle1.getFirstRow(), cnfStyle2.getFirstRow()) &&
		       areEqual(cnfStyle1.getLastRow(), cnfStyle2.getLastRow()) &&
		       areEqual(cnfStyle1.getFirstColumn(), cnfStyle2.getFirstColumn()) &&
		       areEqual(cnfStyle1.getLastColumn(), cnfStyle2.getLastColumn()) &&
		       areEqual(cnfStyle1.getOddVBand(), cnfStyle2.getOddVBand()) &&
		       areEqual(cnfStyle1.getEvenVBand(), cnfStyle2.getEvenVBand()) &&
		       areEqual(cnfStyle1.getOddHBand(), cnfStyle2.getOddHBand()) &&
		       areEqual(cnfStyle1.getEvenHBand(), cnfStyle2.getEvenHBand()) &&
		       areEqual(cnfStyle1.getFirstRowFirstColumn(), cnfStyle2.getFirstRowFirstColumn()) &&
		       areEqual(cnfStyle1.getFirstRowLastColumn(), cnfStyle2.getFirstRowLastColumn()) &&
		       areEqual(cnfStyle1.getLastRowFirstColumn(), cnfStyle2.getLastRowFirstColumn()) &&
		       areEqual(cnfStyle1.getLastRowLastColumn(), cnfStyle2.getLastRowLastColumn())
		       );
	}

	public static boolean areEqual(STHeightRule hRule1, STHeightRule hRule2) {
		return (hRule1 == hRule2) ||
		   ((hRule1 != null) && 
		    (hRule1.equals(hRule2)));
	}

	public static boolean areEqual(STYAlign yAlign1, STYAlign yAlign2) {
		return (yAlign1 == yAlign2) ||
		   ((yAlign1 != null) && 
		    (yAlign1.equals(yAlign2)));
	}

	public static boolean areEqual(STXAlign xAlign1, STXAlign xAlign2) {
		return (xAlign1 == xAlign2) ||
		   ((xAlign1 != null) && 
		    (xAlign1.equals(xAlign2)));
	}

	public static boolean areEqual(STVAnchor vAnchor1, STVAnchor vAnchor2) {
		return (vAnchor1 == vAnchor2) ||
		   ((vAnchor1 != null) && 
		    (vAnchor1.equals(vAnchor2)));
	}

	public static boolean areEqual(STHAnchor hAnchor1, STHAnchor hAnchor2) {
		return (hAnchor1 == hAnchor2) ||
		   ((hAnchor1 != null) && 
		    (hAnchor1.equals(hAnchor2)));
	}

	public static boolean areEqual(STWrap wrap1, STWrap wrap2) {
		return (wrap1 == wrap2) ||
		   ((wrap1 != null) && 
		    (wrap1.equals(wrap2)));
	}

	public static boolean areEqual(STDropCap dropCap1, STDropCap dropCap2) {
		return (dropCap1 == dropCap2) ||
		   ((dropCap1 != null) && 
		    (dropCap1.equals(dropCap2)));
	}

	public static boolean areEqual(PStyle pStyle1, PStyle pStyle2) {
		return (pStyle1 == pStyle2) ||
	       ((pStyle1 != null) && (pStyle2 != null) &&
	        areEqual(pStyle1.getVal(), pStyle2.getVal()));
	}

	public static boolean areEqual(BasedOn basedOn1, BasedOn basedOn2) {
		return (basedOn1 == basedOn2) ||
	       ((basedOn1 != null) && (basedOn2 != null) &&
	        areEqual(basedOn1.getVal(), basedOn2.getVal()));
	}

	public static boolean areEqual(RFonts rFonts1, RFonts rFonts2) {
		//Comparing the ascii version should be enough in most cases 
		return (rFonts1 == rFonts2) ||
		       ((rFonts1 != null) && (rFonts2 != null) &&
			   (areEqual(rFonts1.getAscii(), rFonts2.getAscii()))
			    );
	}

	public static boolean areEqual(RStyle rStyle1, RStyle rStyle2) {
		return (rStyle1 == rStyle2) ||
	       ((rStyle1 != null) && (rStyle2 != null) &&
		   (areEqual(rStyle1.getVal(), rStyle2.getVal()))
		    );
	}

	public static boolean areEqual(CTEm em1, CTEm em2) {
		return (em1 == em2) ||
	       ((em1 != null) && (em2 != null) &&
		   (areEqual(em1.getVal(), em2.getVal()))
		    );
	}

	public static boolean areEqual(CTVerticalAlignRun vertAlign1, CTVerticalAlignRun vertAlign2) {
		return (vertAlign1 == vertAlign2) ||
	       ((vertAlign1 != null) && (vertAlign2 != null) &&
		   (areEqual(vertAlign1.getVal(), vertAlign2.getVal()))
		    );
	}

	public static boolean areEqual(CTTextEffect effect1, CTTextEffect effect2) {
		return (effect1 == effect2) ||
	       ((effect1 != null) && (effect2 != null) &&
		   (areEqual(effect1.getVal(), effect2.getVal()))
		    );
	}

	/** The underline's colour attributes count, the theme ones too (since 17.3.3, CR-034). */
	public static boolean areEqual(U u1, U u2) {
		return (u1 == u2) ||
	       ((u1 != null) && (u2 != null) &&
		    areEqual(u1.getVal(), u2.getVal()) &&
		    areEqual(u1.getColor(), u2.getColor()) &&
		    areEqual(u1.getThemeColor(), u2.getThemeColor()) &&
		    areEqual(u1.getThemeTint(), u2.getThemeTint()) &&
		    areEqual(u1.getThemeShade(), u2.getThemeShade())
		    );
	}

	public static boolean areEqual(Highlight highlight1, Highlight highlight2) {
		return (highlight1 == highlight2) ||
	       ((highlight1 != null) && (highlight2 != null) &&
		   (areEqual(highlight1.getVal(), highlight2.getVal()))
		    );
	}

	public static boolean areEqual(CTSignedHpsMeasure measure1, CTSignedHpsMeasure measure2) {
		return (measure1 == measure2) ||
	       ((measure1 != null) && (measure2 != null) &&
		   (areEqual(measure1.getVal(), measure2.getVal()))
		    );
	}

	public static boolean areEqual(HpsMeasure measure1, HpsMeasure measure2) {
		return (measure1 == measure2) ||
	       ((measure1 != null) && (measure2 != null) &&
		   (areEqual(measure1.getVal(), measure2.getVal()))
		    );
	}

	public static boolean areEqual(CTTextScale scale1, CTTextScale scale2) {
		return (scale1 == scale2) ||
	       ((scale1 != null) && (scale2 != null) &&
		   (areEqual(scale1.getVal(), scale2.getVal()))
		    );
	}

	public static boolean areEqual(CTSignedTwipsMeasure measure1, CTSignedTwipsMeasure measure2) {
		return (measure1 == measure2) ||
	       ((measure1 != null) && (measure2 != null) &&
		   (areEqual(measure1.getVal(), measure2.getVal()))
		    );
	}

	/** The theme attributes count, as they do for CTShd and CTBorder (since 17.3.3, CR-034). */
	public static boolean areEqual(Color color1, Color color2) {
		return (color1 == color2) ||
	       ((color1 != null) && (color2 != null) &&
		   areEqual(color1.getVal(), color2.getVal()) &&
		   areEqual(color1.getThemeColor(), color2.getThemeColor()) &&
		   areEqual(color1.getThemeTint(), color2.getThemeTint()) &&
		   areEqual(color1.getThemeShade(), color2.getThemeShade())
		    );
	}

	public static boolean areEqual(CTTblLayoutType tblLayout1, CTTblLayoutType tblLayout2) {
		return (tblLayout1 == tblLayout2) ||
	       ((tblLayout1 != null) && (tblLayout2 != null) &&
		   (areEqual(tblLayout1.getType(), tblLayout2.getType()))
		    );
	}

	public static boolean areEqual(CTTblCellMar margin1, CTTblCellMar margin2) {
		// the sides as Word reads them: w:start over w:left, w:end over w:right (CellMargins; @since 17.3.8)
		return (margin1 == margin2) ||
	       ((margin1 != null) && (margin2 != null) &&
		    areEqual(margin1.getBottom(), margin2.getBottom()) &&
		    areEqual(CellMargins.left(margin1), CellMargins.left(margin2)) &&
		    areEqual(CellMargins.right(margin1), CellMargins.right(margin2)) &&
		    areEqual(margin1.getTop(), margin2.getTop())
		    );
	}

	public static boolean areEqual(TblBorders borders1, TblBorders borders2) {
		return (borders1 == borders2) ||
	       ((borders1 != null) && (borders2 != null) &&
		    areEqual(borders1.getBottom(), borders2.getBottom()) &&
		    areEqual(borders1.getLeft(), borders2.getLeft()) &&
		    areEqual(borders1.getRight(), borders2.getRight()) &&
		    areEqual(borders1.getTop(), borders2.getTop()) &&
		    areEqual(borders1.getInsideH(), borders2.getInsideH()) &&
		    areEqual(borders1.getInsideV(), borders2.getInsideV())
		    );
	}

	public static boolean areEqual(TblStyleColBandSize bandSize1, TblStyleColBandSize bandSize2) {
		return (bandSize1 == bandSize2) ||
	       ((bandSize1 != null) && (bandSize2 != null) &&
		    areEqual(bandSize1.getVal(), bandSize2.getVal())
		    );
	}

	public static boolean areEqual(TblStyleRowBandSize bandSize1, TblStyleRowBandSize bandSize2) {
		return (bandSize1 == bandSize2) ||
	       ((bandSize1 != null) && (bandSize2 != null) &&
		    areEqual(bandSize1.getVal(), bandSize2.getVal())
		    );
	}

	public static boolean areEqual(CTTblOverlap overlap1, CTTblOverlap overlap2) {
		return (overlap1 == overlap2) ||
	       ((overlap1 != null) && (overlap2 != null) &&
		    areEqual(overlap1.getVal(), overlap2.getVal())
		    );
	}

	public static boolean areEqual(CTTblPPr tblpPr1, CTTblPPr tblpPr2) {
		return (tblpPr1 == tblpPr2) ||
	       ((tblpPr1 != null) && (tblpPr2 != null) &&
			areEqual(tblpPr1.getLeftFromText(), tblpPr2.getLeftFromText()) &&
			areEqual(tblpPr1.getRightFromText(), tblpPr2.getRightFromText()) &&
			areEqual(tblpPr1.getTopFromText(), tblpPr2.getTopFromText()) &&
			areEqual(tblpPr1.getBottomFromText(), tblpPr2.getBottomFromText()) &&
			areEqual(tblpPr1.getVertAnchor(), tblpPr2.getVertAnchor()) &&
			areEqual(tblpPr1.getHorzAnchor(), tblpPr2.getHorzAnchor()) &&
			areEqual(tblpPr1.getTblpXSpec(), tblpPr2.getTblpXSpec()) &&
			areEqual(tblpPr1.getTblpX(), tblpPr2.getTblpX()) &&
			areEqual(tblpPr1.getTblpYSpec(), tblpPr2.getTblpYSpec()) &&
			areEqual(tblpPr1.getTblpY(), tblpPr2.getTblpY())		
		    );
	}

	public static boolean areEqual(TblStyle style1, TblStyle style2) {
		return (style1 == style2) ||
	       ((style1 != null) && (style2 != null) &&
		    areEqual(style1.getVal(), style2.getVal())
		    );
	}

	public static boolean areEqual(CTVerticalJc vAlign1, CTVerticalJc vAlign2) {
		return (vAlign1 == vAlign2) ||
	       ((vAlign1 != null) && (vAlign2 != null) &&
		    areEqual(vAlign1.getVal(), vAlign2.getVal())
		    );
	}

	public static boolean areEqual(TcMar margin1, TcMar margin2) {
		// the sides as Word reads them: w:start over w:left, w:end over w:right (CellMargins; @since 17.3.8)
		return (margin1 == margin2) ||
	       ((margin1 != null) && (margin2 != null) &&
		    areEqual(margin1.getBottom(), margin2.getBottom()) &&
		    areEqual(CellMargins.left(margin1), CellMargins.left(margin2)) &&
		    areEqual(CellMargins.right(margin1), CellMargins.right(margin2)) &&
		    areEqual(margin1.getTop(), margin2.getTop())
		    );
	}

	public static boolean areEqual(TcBorders borders1, TcBorders borders2) {
		return (borders1 == borders2) ||
	       ((borders1 != null) && (borders2 != null) &&
		    areEqual(borders1.getBottom(), borders2.getBottom()) &&
		    areEqual(borders1.getLeft(), borders2.getLeft()) &&
		    areEqual(borders1.getRight(), borders2.getRight()) &&
		    areEqual(borders1.getTop(), borders2.getTop()) &&
		    areEqual(borders1.getInsideH(), borders2.getInsideH()) &&
		    areEqual(borders1.getInsideV(), borders2.getInsideV()) &&
		    areEqual(borders1.getTl2Br(), borders2.getTl2Br()) &&
		    areEqual(borders1.getTr2Bl(), borders2.getTr2Bl())
		    );
	}

	public static boolean areEqual(VMerge merge1, VMerge merge2) {
		return (merge1 == merge2) ||
	       ((merge1 != null) && (merge2 != null) &&
		    areEqual(merge1.getVal(), merge2.getVal())
		    );
	}

	public static boolean areEqual(HMerge merge1, HMerge merge2) {
		return (merge1 == merge2) ||
	       ((merge1 != null) && (merge2 != null) &&
		    areEqual(merge1.getVal(), merge2.getVal())
		    );
	}

	public static boolean areEqual(GridSpan gridSpan1, GridSpan gridSpan2) {
		return (gridSpan1 == gridSpan2) ||
	       ((gridSpan1 != null) && (gridSpan2 != null) &&
		    areEqual(gridSpan1.getVal(), gridSpan2.getVal())
		    );
	}

	public static boolean areEqual(TrPr trPr1, TrPr trPr2) {
	List<JAXBElement<?>> defs1 = null;
	List<JAXBElement<?>> defs2 = null;
	JAXBElement<?> defs1element = null;
	Object defs2value = null;
	QName qName = null;
	String qNameLocal = null;
		if (trPr1 == trPr2)
			return true;
		if (((trPr1 != null) && (trPr2 == null)) || ((trPr1 == null) && (trPr2 != null)))
			return false;
		defs1 = trPr1.getCnfStyleOrDivIdOrGridBefore();
		defs2 = trPr2.getCnfStyleOrDivIdOrGridBefore();
		if (defs1 == defs2) 
			return true;
		//getCnfStyleOrDivIdOrGridBefore() is allways != null
		if (defs1.size() != defs2.size())
			return false;
		if (defs1.isEmpty())
			return true;

		for (int i=0; i<defs1.size(); i++) {
			defs1element = defs1.get(i);
			qName = defs1element.getName();
			defs2value = findTrValue(defs2, qName);
			if (defs2value == null)
				return false;
			qNameLocal = qName.getLocalPart();
			if ("gridAfter".equals(qNameLocal)) {
				if (!areEqual((GridAfter)defs1element.getValue(), (GridAfter)defs2value))
					return false;
			}
			else if ("cantSplit".equals(qNameLocal)) {
				if (!areEqual((BooleanDefaultTrue)defs1element.getValue(), (BooleanDefaultTrue)defs2value))
					return false;
			}
			else if ("wBefore".equals(qNameLocal)) {
				if (!areEqual((TblWidth)defs1element.getValue(), (TblWidth)defs2value))
					return false;
			}
			else if ("jc".equals(qNameLocal)) {
				if (!areEqual((Jc)defs1element.getValue(), (Jc)defs2value))
					return false;
			}
			else if ("cnfStyle".equals(qNameLocal)) {
				if (!areEqual((CTCnf)defs1element.getValue(), (CTCnf)defs2value))
					return false;
			}
			else if ("gridBefore".equals(qNameLocal)) {
				if (!areEqual((GridBefore)defs1element.getValue(), (GridBefore)defs2value))
					return false;
			}
			else if ("hidden".equals(qNameLocal)) {
				if (!areEqual((BooleanDefaultTrue)defs1element.getValue(), (BooleanDefaultTrue)defs2value))
					return false;
			}
			else if ("trHeight".equals(qNameLocal)) {
				if (!areEqual((CTHeight)defs1element.getValue(), (CTHeight)defs2value))
					return false;
			}
			else if ("wAfter".equals(qNameLocal)) {
				if (!areEqual((TblWidth)defs1element.getValue(), (TblWidth)defs2value))
					return false;
			}
			else if ("tblHeader".equals(qNameLocal)) {
				if (!areEqual((BooleanDefaultTrue)defs1element.getValue(), (BooleanDefaultTrue)defs2value))
					return false;
			}
			else if ("tblCellSpacing".equals(qNameLocal)) {
				if (!areEqual((TblWidth)defs1element.getValue(), (TblWidth)defs2value))
					return false;
			}
		}
		return true;
	}

	private static Object findTrValue(List<JAXBElement<?>> defs, QName qName) {
		for (int i=0; i<defs.size(); i++)
			if (qName.equals(defs.get(i).getName())) 
				return defs.get(i).getValue();
		return null;
	}

	public static boolean areEqual(GridBefore value1, GridBefore value2) {
		return (value1 == value2) ||
	       ((value1 != null) && (value2 != null) &&
		   (areEqual(value1.getVal(), value2.getVal()))
		    );
	}

	public static boolean areEqual(GridAfter value1, GridAfter value2) {
		return (value1 == value2) ||
	       ((value1 != null) && (value2 != null) &&
		   (areEqual(value1.getVal(), value2.getVal()))
		    );
	}

	public static boolean areEqual(CTHeight height1, CTHeight height2) {
		return (height1 == height2) ||
	       ((height1 != null) && (height2 != null) &&
		    areEqual(height1.getVal(), height2.getVal()) &&
		    areEqual(height1.getHRule(), height2.getHRule())
		    );
	}

	public static boolean areEqual(TblWidth width1, TblWidth width2) {
		return (width1 == width2) ||
	       ((width1 != null) && (width2 != null) &&
		    areEqual(width1.getW(), width2.getW()) &&
		    areEqual(width1.getType(), width2.getType())
		    );
	}

	public static boolean areEqual(CTShortHexNumber number1, CTShortHexNumber number2) {
		return (number1 == number2) ||
	       ((number1 != null) && (number2 != null) &&
		   (areEqual(number1.getVal(), number2.getVal()))
		    );
	}

	public static boolean areEqual(STTblOverlap val1, STTblOverlap val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STTblStyleOverrideType val1, STTblStyleOverrideType val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STTblLayoutType val1, STTblLayoutType val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(UnderlineEnumeration val1, UnderlineEnumeration val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STTextEffect val1, STTextEffect val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STEm val1, STEm val2) {
		return (val1 == val2) ||
		       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STVerticalAlignRun val1, STVerticalAlignRun val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STVerticalJc val1, STVerticalJc val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	public static boolean areEqual(STThemeColor themeColor1, STThemeColor themeColor2) {
		return (themeColor1 == themeColor2) ||
			   ((themeColor1 != null) && 
			    (themeColor1.equals(themeColor2)));
	}

	public static boolean areEqual(BooleanDefaultTrue booleanDefaultTrue1, BooleanDefaultTrue booleanDefaultTrue2) {
		return (booleanDefaultTrue1 != null ? booleanDefaultTrue1.isVal() : false) ==
			   (booleanDefaultTrue2 != null ? booleanDefaultTrue2.isVal() : false);
	}

	public static boolean areEqual(Boolean bool1, Boolean bool2) {
		return (bool1 != null ? bool1.booleanValue() : false) ==
			   (bool2 != null ? bool2.booleanValue() : false);
	}

	public static boolean areEqual(BigInteger val1, BigInteger val2) {
		return (val1 == val2) ||
		       ((val1 != null) && (val1.equals(val2)));
	}

	protected static boolean areEqual(Integer val1, Integer val2) {
		return (val1 == val2) ||
	       ((val1 != null) && (val1.equals(val2)));
	}

	protected static boolean areEqual(String val1, String val2) {
		return (val1 == val2) ||
		       ((val1 != null) && (val1.equals(val2)));
	}
	


/////////////////////////////////////////////
//isEmpty-Methods
/////////////////////////////////////////////
	
	
	public static boolean isEmpty(Style style) {
		if (style == null) 
			return true;

		if (isEmpty(style.getStyleId())) {
			log.warn("style currently has no id");
		}
		
		if (CHARACTER_STYLE.equals(style.getType())) {
			return isEmpty(style.getRPr());
		}
		else if (PARAGRAPH_STYLE.equals(style.getType()) || 
				 NUMBERING_STYLE.equals(style.getType())) {
			return isEmpty(style.getPPr()) &&
				   isEmpty(style.getRPr());
		}
		else if (TABLE_STYLE.equals(style.getType())) {
			return isEmpty(style.getPPr()) &&
				   isEmpty(style.getRPr()) &&
				   isEmpty(style.getTblPr()) &&
				   isEmpty(style.getTcPr()) &&
				   isEmpty(style.getTblStylePr());
			
		}
		//throw new IllegalArgumentException("Invalid style type: " + style.getType());
		else {

			log.warn("style type is currently unknown or null");
            if(log.isDebugEnabled()) {
                log.debug(XmlUtils.marshaltoString(style));
            }
			
			return isEmpty(style.getPPr()) &&
					   isEmpty(style.getRPr()) &&
					   isEmpty(style.getTblPr()) &&
					   isEmpty(style.getTcPr()) &&
					   isEmpty(style.getTblStylePr());
		}
	}

	public static boolean isEmpty(PPr pPr) {
		return (pPr == null) ||
			(isEmpty((PPrBase)pPr) &&
			 isEmpty(pPr.getRPr()) &&
			 isEmpty(pPr.getSectPr() )
			);
	}

	public static boolean isEmpty(PPrBase pPrBase) {
		return PropertyCatalogue.isEmpty(PropertyCatalogue.PARAGRAPH, pPrBase);
	}

	/**
	 * isEmpty returns true if rPr is null, or each of its properties is in turn empty.
	 * Every member of {@link PropertyCatalogue#RUN} counts (until 17.2.0 {@code w:lang} and
	 * the w14 members did not, so a style stating only a language was never applied).
	 *
	 * @param rPr
	 * @return
	 */
	public static boolean isEmpty(RPr rPr) {
		return PropertyCatalogue.isEmpty(PropertyCatalogue.RUN, rPr);
	}

	public static boolean isEmpty(ParaRPr rPr) {
		return PropertyCatalogue.isEmpty(PropertyCatalogue.RUN, rPr);
	}

	/**
	 * Whether a run's {@code w:rPr} states any formatting of its own - any member of
	 * {@link PropertyCatalogue#RUN} other than the style reference is present (an element
	 * with no attributes counts: it was stated).  The test PropertyResolver used until
	 * 17.2.0 listed 19 of the 40 members, so a run whose only direct formatting was
	 * {@code w:rtl} or {@code w:position} resolved as having none.
	 *
	 * @since 17.2.0
	 */
	public static boolean hasDirectFormatting(RPr rPr) {
		return PropertyCatalogue.hasDirectFormatting(PropertyCatalogue.RUN, rPr);
	}

	/** The paragraph mark's {@code w:rPr}: as {@link #hasDirectFormatting(RPr)}.  @since 17.2.0 */
	public static boolean hasDirectFormatting(ParaRPr rPr) {
		return PropertyCatalogue.hasDirectFormatting(PropertyCatalogue.RUN, rPr);
	}

	/**
	 * Whether a paragraph's {@code w:pPr} states any formatting of its own - any member of
	 * {@link PropertyCatalogue#PARAGRAPH} other than {@code w:pStyle}, {@code w:divId},
	 * {@code w:cnfStyle} and {@code w14:collapsed} is present.  The paragraph mark's
	 * {@code w:rPr} and a {@code w:sectPr} are not formatting of the paragraph.
	 *
	 * @since 17.2.0
	 */
	public static boolean hasDirectFormatting(PPrBase pPr) {
		return PropertyCatalogue.hasDirectFormatting(PropertyCatalogue.PARAGRAPH, pPr);
	}

	public static boolean isEmpty(CTTblPrBase tblPr) {
		return ((tblPr == null) ||
				(isEmpty(tblPr.getTblStyle()) &&
				 isEmpty(tblPr.getTblpPr()) &&
				 isEmpty(tblPr.getTblOverlap()) &&
				 isEmpty(tblPr.getTblStyleRowBandSize()) &&
				 isEmpty(tblPr.getTblStyleColBandSize()) &&
				 isEmpty(tblPr.getTblW()) &&
				 isEmpty(tblPr.getJc()) &&
				 isEmpty(tblPr.getTblCellSpacing()) &&
				 isEmpty(tblPr.getTblInd()) &&
				 isEmpty(tblPr.getTblBorders()) &&
				 isEmpty(tblPr.getShd()) &&
				 isEmpty(tblPr.getTblLayout()) &&
				 isEmpty(tblPr.getTblCellMar()) &&
				 isEmpty(tblPr.getTblLook())
				)
			   );
	}

	public static boolean isEmpty(TcPr tcPr) {
		return ((tcPr == null) ||
				(isEmpty(tcPr.getCnfStyle()) &&
				 isEmpty(tcPr.getTcW()) &&
				 isEmpty(tcPr.getGridSpan()) &&
				 isEmpty(tcPr.getHMerge()) &&
				 isEmpty(tcPr.getVMerge()) &&
				 isEmpty(tcPr.getTcBorders()) &&
				 isEmpty(tcPr.getShd()) &&
				 isEmpty(tcPr.getNoWrap()) &&
				 isEmpty(tcPr.getTcMar()) &&
				 isEmpty(tcPr.getTextDirection()) &&
				 isEmpty(tcPr.getTcFitText()) &&
				 isEmpty(tcPr.getVAlign()) &&
				 isEmpty(tcPr.getHideMark())
				)
			   );
	}

	public static boolean isEmpty(List<CTTblStylePr> tblStylePrList) {
		if ((tblStylePrList == null) || (tblStylePrList.isEmpty()))
			return true;
		
		for (int i=0; i<tblStylePrList.size(); i++)
			if (!isEmpty(tblStylePrList.get(i)))
				return false;
		return true;
	}

	public static boolean isEmpty(CTTblStylePr ctTblStylePr) {
		return ((ctTblStylePr == null) ||
				(isEmpty(ctTblStylePr.getPPr()) &&
				 isEmpty(ctTblStylePr.getRPr()) &&
				 isEmpty(ctTblStylePr.getTblPr()) &&
				 isEmpty(ctTblStylePr.getTrPr()) &&
				 isEmpty(ctTblStylePr.getTcPr()) &&
				 (ctTblStylePr.getType() == null)
			)
		   );
	}

	public static boolean isEmpty(OutlineLvl outlineLvl) {
		return (outlineLvl == null) || (outlineLvl.getVal() == null);
	}

	public static boolean isEmpty(CTTextboxTightWrap textboxTightWrap) {
		return (textboxTightWrap == null) || (textboxTightWrap.getVal() == null);
	}

	public static boolean isEmpty(TextAlignment textAlignment) {
		return (textAlignment == null) || (textAlignment.getVal() == null);
	}

	public static boolean isEmpty(TextDirection textDirection) {
		return (textDirection == null) || (textDirection.getVal() == null);
	}

	public static boolean isEmpty(Jc jc) {
		return (jc == null) || (jc.getVal() == null);
	}

	public static boolean isEmpty(Ind ind) {
		return ((ind == null) ||
			(isEmpty(ind.getFirstLine()) &&
			 isEmpty(ind.getFirstLineChars()) &&
			 isEmpty(ind.getHanging()) &&
			 isEmpty(ind.getHangingChars()) &&
			 isEmpty(ind.getLeft()) &&
			 isEmpty(ind.getLeftChars()) &&
			 isEmpty(ind.getRight()) &&
			 isEmpty(ind.getRightChars()) &&
			 // w:start/w:end are the strict-conformance spellings of w:left/w:right;
			 // dropping them here lost them in style resolution.  @since 17.0.5
			 isEmpty(ind.getStart()) &&
			 isEmpty(ind.getStartChars()) &&
			 isEmpty(ind.getEnd()) &&
			 isEmpty(ind.getEndChars())
			)
		);
	}

	public static boolean isEmpty(Spacing spacing) {
		return ((spacing == null) ||
				(isEmpty(spacing.getAfter()) &&
				 isEmpty(spacing.getAfterLines()) &&
				 isEmpty(spacing.getBefore()) &&
				 isEmpty(spacing.getBeforeLines()) &&
				 isEmpty(spacing.getLine()) &&
				 (spacing.getLineRule() == null) &&
				 // an explicit w:beforeAutospacing/w:afterAutospacing (either value) is a statement too (@since 17.2.0)
				 org.docx4j.wml.AutospacingAccess.getBeforeAutospacing(spacing) == null &&
				 org.docx4j.wml.AutospacingAccess.getAfterAutospacing(spacing) == null
				 )
				);
	}

	public static boolean isEmpty(Tabs tabs) {
		if ((tabs == null) || (tabs.getTab() == null) || (tabs.getTab().isEmpty()))
			return true;
		
		for (int i=0; i<tabs.getTab().size(); i++)
			if (!isEmpty(tabs.getTab().get(i)))
				return false;
		return true;
	}

	public static boolean isEmpty(CTTabStop ctTabStop) {
		return ((ctTabStop == null) ||
				(isEmpty(ctTabStop.getPos()) &&
				 (ctTabStop.getVal() == null) &&
				 (ctTabStop.getLeader() == null)
				 )
			   );
	}

	public static boolean isEmpty(CTShd shd) {
		return ((shd == null) ||
				(isEmpty(shd.getColor()) &&
				 isEmpty(shd.getThemeTint()) &&
				 isEmpty(shd.getThemeShade()) &&
				 isEmpty(shd.getFill()) &&
				 isEmpty(shd.getThemeFillTint()) &&
				 isEmpty(shd.getThemeFillShade()) &&
				 (shd.getThemeColor() == null) &&
				 (shd.getThemeFill() == null) &&
				 (shd.getVal() == null)
				 )
			   );
	}

	public static boolean isEmpty(PBdr pBdr) {
		return ((pBdr == null) ||
				(isEmpty(pBdr.getTop()) && 
				 isEmpty(pBdr.getLeft()) &&
				 isEmpty(pBdr.getBottom()) &&
				 isEmpty(pBdr.getRight()) &&
				 isEmpty(pBdr.getBetween()) &&
				 isEmpty(pBdr.getBar())
				)
			   );
	}

	public static boolean isEmpty(CTBorder border) {
		return ((border == null) ||
				(isEmpty(border.getColor()) &&
				 isEmpty(border.getSpace()) && 
				 isEmpty(border.getSz()) && 
				 (border.getThemeColor() == null) && 
				 isEmpty(border.getThemeShade()) && 
				 isEmpty(border.getThemeTint()) &&
				 (border.getVal() == null)				 
				)
			   );
	}

	/**
	 * A {@code w:numPr} is empty only when it states neither {@code w:numId} nor
	 * {@code w:ilvl}: each inherits on its own (ECMA-376 17.9.3, 17.9.18; measured, CR-015
	 * probe styles-numpr-ilvl-only: a direct {@code w:numPr} of {@code w:ilvl 1} alone puts
	 * the paragraph at level 1 of its style's list).  Until 17.2.0 only the id was checked,
	 * so an {@code ilvl}-only {@code w:numPr} was dropped.
	 */
	public static boolean isEmpty(NumPr numPr) {
		return (numPr == null) ||
			   ((numPr.getNumId() == null || isEmpty(numPr.getNumId().getVal()))
			    && (numPr.getIlvl() == null || isEmpty(numPr.getIlvl().getVal())));
	}

	public static boolean isEmpty(CTFramePr framePr) {
		return ((framePr == null) ||
				((framePr.getDropCap() == null) &&
				 isEmpty(framePr.getLines()) &&
				 isEmpty(framePr.getW()) &&
				 isEmpty(framePr.getH()) &&
				 isEmpty(framePr.getVSpace()) && 
				 isEmpty(framePr.getHSpace()) &&
				 (framePr.getWrap() == null) &&
				 (framePr.getHAnchor() == null) &&
				 (framePr.getVAnchor() == null) &&
				 isEmpty(framePr.getX()) &&
				 (framePr.getXAlign() == null) && 
				 isEmpty(framePr.getY()) &&
				 (framePr.getYAlign() == null) &&
				 (framePr.getHRule() == null) &&
				 // absent, not false: until 17.3.5 this read isAnchorLock(), which the schema's old default made
				 // true for an absent attribute; with CR-059's default="false" it would make every framePr non-empty
				 // (docx4j-python's reading, 2026-10-24)
				 (org.docx4j.wml.FramePrAccess.getAnchorLock(framePr) == null)
				 )
			    );
	}

	public static boolean isEmpty(CTCnf cnfStyle) {
		return (cnfStyle == null) ||
		       (isEmpty(cnfStyle.getVal()) &&
		       cnfStyle.getFirstRow() == null &&
		       cnfStyle.getLastRow() == null &&
		       cnfStyle.getFirstColumn() == null &&
		       cnfStyle.getLastColumn() == null &&
		       cnfStyle.getOddVBand() == null &&
		       cnfStyle.getEvenVBand() == null &&
		       cnfStyle.getOddHBand() == null &&
		       cnfStyle.getEvenHBand() == null &&
		       cnfStyle.getFirstRowFirstColumn() == null &&
		       cnfStyle.getFirstRowLastColumn() == null &&
		       cnfStyle.getLastRowFirstColumn() == null &&
		       cnfStyle.getLastRowLastColumn() == null
		       );
	}

	public static boolean isEmpty(PStyle pStyle) {
		return (pStyle == null) ||
	       isEmpty(pStyle.getVal());
	}

	/**
	 * isEmpty (non sensitive to presence of possible hint ie
	 * would still return true)
	 * 
	 * @param rFonts
	 * @return
	 */
	public static boolean isEmpty(RFonts rFonts) {
				
		return (rFonts == null) ||
				(isEmpty(rFonts.getAscii())
						&& isEmpty(rFonts.getAsciiTheme())
						&& isEmpty(rFonts.getCs())
						&& isEmpty(rFonts.getCstheme())
						&& isEmpty(rFonts.getEastAsia())
						&& isEmpty(rFonts.getEastAsiaTheme())
						&& isEmpty(rFonts.getHAnsi())
						&& isEmpty(rFonts.getHAnsiTheme())
						);
	}

	public static boolean isEmpty(STHint stHint) {
		return (stHint == null) ;
	}

	public static boolean isEmpty(STTheme stTheme) {
		return (stTheme == null) ;
	}
	
	public static boolean isEmpty(RStyle rStyle) {
		return (rStyle == null) ||
	       isEmpty(rStyle.getVal());
	}

	public static boolean isEmpty(CTEm em) {
		return (em == null) || (em.getVal() == null);
	}

	public static boolean isEmpty(CTVerticalAlignRun vertAlign) {
		return (vertAlign == null) || (vertAlign.getVal() == null);
	}

	public static boolean isEmpty(CTTextEffect effect) {
		return (effect == null) || (effect.getVal() == null);
	}

	/** The theme attributes count (since 17.3.3, CR-034); a colour Word reads as absent doesn't (since 17.3.5,
	 *  CR-060: {@link WordColors#stated}). */
	public static boolean isEmpty(U u) {
		return (u == null) ||
	       ((u.getVal() == null) &&
		    !WordColors.stated(u.getColor()) &&
		    (u.getThemeColor() == null) &&
		    isEmpty(u.getThemeTint()) &&
		    isEmpty(u.getThemeShade())
		    );
	}

	/** A value outside ST_HighlightColor (YELLOW, bogus) is empty: Word's repair drops it, so a style's highlight
	 *  beneath still shows (since 17.3.5, CR-060). */
	public static boolean isEmpty(Highlight highlight) {
		return (highlight == null) || !WordRepairs.isHighlightColor(highlight.getVal());
	}

	/** @since 17.2.0 */
	public static boolean isEmpty(CTLanguage lang) {
		return (lang == null) ||
				(isEmpty(lang.getVal()) && isEmpty(lang.getEastAsia()) && isEmpty(lang.getBidi()));
	}

	public static boolean isEmpty(CTSignedHpsMeasure measure) {
		return (measure == null) || isEmpty(measure.getVal());
	}

	public static boolean isEmpty(HpsMeasure measure) {
		return (measure == null) || isEmpty(measure.getVal());
	}

	public static boolean isEmpty(CTTextScale scale) {
		return (scale == null) || isEmpty(scale.getVal());
	}

	public static boolean isEmpty(CTSignedTwipsMeasure measure) {
		return (measure == null) || isEmpty(measure.getVal());
	}

	/** A {@code w:color} stating only a theme colour is not empty (since 17.3.3, CR-034): it is
	 *  inherited, where it used to be dropped.  A value Word reads as absent ("F00", "bogus", "Auto") is empty, so a
	 *  style's colour beneath still shows (since 17.3.5, CR-060: {@link WordColors#stated}). */
	public static boolean isEmpty(Color color) {
		return (color == null) ||
				(!WordColors.stated(color.getVal()) &&
				 (color.getThemeColor() == null) &&
				 isEmpty(color.getThemeTint()) &&
				 isEmpty(color.getThemeShade()));
	}

	public static boolean isEmpty(CTTblLook tblLook) {
		return (tblLook == null) || 
				(tblLook.getFirstColumn()==null &&
				tblLook.getFirstRow()==null && 
				tblLook.getLastColumn()==null && 
				tblLook.getLastRow()==null && 
				tblLook.getNoHBand()==null && 
				tblLook.getNoVBand()==null &&
				tblLook.getVal()==null
				);
	}
	
	public static boolean isEmpty(CTTblLayoutType tblLayout) {
		return (tblLayout == null) || (tblLayout.getType() == null);
	}

	public static boolean isEmpty(CTTblCellMar margin) {
		return (margin == null) ||
	       (isEmpty(margin.getBottom()) &&
		    isEmpty(margin.getLeft()) &&
		    isEmpty(margin.getStart()) &&
		    isEmpty(margin.getRight()) &&
		    isEmpty(margin.getEnd()) &&
		    isEmpty(margin.getTop())
		    );
	}

	public static boolean isEmpty(TblBorders borders) {
		return (borders == null) ||
	       (isEmpty(borders.getBottom()) &&
		    isEmpty(borders.getLeft()) &&
		    isEmpty(borders.getRight()) &&
		    isEmpty(borders.getTop()) &&
		    isEmpty(borders.getInsideH()) &&
		    isEmpty(borders.getInsideV())
		    );
	}

	public static boolean isEmpty(TblStyleColBandSize bandSize) {
		return (bandSize == null) || isEmpty(bandSize.getVal());
	}

	public static boolean isEmpty(TblStyleRowBandSize bandSize) {
		return (bandSize == null) || isEmpty(bandSize.getVal());
	}

	public static boolean isEmpty(CTTblOverlap overlap) {
		return (overlap == null) || (overlap.getVal() == null);
	}

	public static boolean isEmpty(CTTblPPr tblpPr) {
		return (tblpPr == null) ||
	       (isEmpty(tblpPr.getLeftFromText()) &&
			isEmpty(tblpPr.getRightFromText()) &&
			isEmpty(tblpPr.getTopFromText()) &&
			isEmpty(tblpPr.getBottomFromText()) &&
			// (isEmpty(x==null) reads as "empty when x is set": inverted, so a floating
			// table whose only properties were an anchor or a *Spec lost its w:tblpPr
			// when the effective table style was built.  @since 17.1.0)
			(tblpPr.getVertAnchor() == null) &&
			(tblpPr.getHorzAnchor() == null) &&
			(tblpPr.getTblpXSpec() == null) &&
			isEmpty(tblpPr.getTblpX()) &&
			(tblpPr.getTblpYSpec() == null) &&
			isEmpty(tblpPr.getTblpY())
		    );
	}

	public static boolean isEmpty(TblStyle style) {
		return (style == null) || isEmpty(style.getVal());
	}

	public static boolean isEmpty(CTVerticalJc vAlign) {
		return (vAlign == null) || (vAlign.getVal() == null);
	}

	public static boolean isEmpty(TcMar margin) {
		return (margin == null) ||
	       (isEmpty(margin.getBottom()) &&
		    isEmpty(margin.getLeft()) &&
		    isEmpty(margin.getStart()) &&
		    isEmpty(margin.getRight()) &&
		    isEmpty(margin.getEnd()) &&
		    isEmpty(margin.getTop())
		    );
	}

	public static boolean isEmpty(TcBorders borders) {
		return (borders == null) ||
	       (isEmpty(borders.getBottom()) &&
		    isEmpty(borders.getLeft()) &&
		    isEmpty(borders.getRight()) &&
		    isEmpty(borders.getTop()) &&
		    isEmpty(borders.getInsideH()) &&
		    isEmpty(borders.getInsideV()) &&
		    isEmpty(borders.getTl2Br()) &&
		    isEmpty(borders.getTr2Bl())
		    );
	}

	public static boolean isEmpty(VMerge merge) {
		return (merge == null) || isEmpty(merge.getVal());
	}

	public static boolean isEmpty(HMerge merge) {
		return (merge == null) || isEmpty(merge.getVal());
	}

	public static boolean isEmpty(GridSpan gridSpan) {
		return (gridSpan == null) || isEmpty(gridSpan.getVal());
	}

	public static boolean isEmpty(TrPr trPr) {
		return (trPr == null) || 
			(trPr.getCnfStyleOrDivIdOrGridBefore() == null) || 
			(trPr.getCnfStyleOrDivIdOrGridBefore().isEmpty());
	}

	public static boolean isEmpty(CTHeight height) {
		//HRule is ignored
		return (height == null) || isEmpty(height.getVal());
	}

	public static boolean isEmpty(TblWidth width) {
		//type is ignored
		return (width == null) || isEmpty(width.getW());
	}

	public static boolean isEmpty(CTShortHexNumber number) {
		return (number == null) || isEmpty(number.getVal());
	}

	public static boolean isEmpty(BooleanDefaultTrue booleanDefaultTrue) {
		return (booleanDefaultTrue == null);  // we want to apply eg <w:i w:val="0"/>
		//|| (!booleanDefaultTrue.isVal());
	}

	public static boolean isEmpty(Boolean bool) {
		return (bool == null) || (!bool.booleanValue());
	}

	protected static boolean isEmpty(BigInteger val) {
		return (val == null); // want to apply 0 value!
		//|| (val.equals(BigInteger.ZERO));
	}

	protected static boolean isEmpty(Integer val) {
		return (val == null); // want to apply 0 value!
		//|| (val.intValue() == 0);
	}

	protected static boolean isEmpty(String val) {
		return (val == null) || (val.length() == 0);
	}

	protected static boolean isEmpty(STThemeColor val) {
		return (val == null) || (val.equals(STThemeColor.NONE));
	}
	
	protected static boolean isEmpty(SectPr val) {
		
		if (val==null) return true;
		
		log.debug("TODO: isEmpty(SectPr) implementation is quite basic");
		
		return false;
	}
	
/////////////////////////////////////////////
//apply-Methods
//
// A more specific value over an inherited one: per member, and per attribute where
// Word does so.  Which members an element has, and how each merges, is
// PropertyCatalogue (@since 17.2.0); the methods here are the leaves it calls.
// (ImmutablePropertyResolver keeps its own copy of the rPr/pPr lists; deprecated 17.2.0.)
/////////////////////////////////////////////

	
	/**
	 * @param source
	 * @param destination
	 * @return
	 * @since 3.3.0
	 */
	public static Style apply(PPr source, Style destination) {

		if (!isEmpty(source)) {
			
			if (destination == null) {
				destination = Context.getWmlObjectFactory().createStyle();
				// what style type, though?
			} 
		
			if (CHARACTER_STYLE.equals(destination.getType())) {
				
				log.warn("Can't apply PPr to a character style!");
				
			}
			else  {
				
				destination.setPPr(apply(source, destination.getPPr()));
			}
		}
		return destination;
	}

	/**
	 * @param source
	 * @param destination
	 * @return
	 * @since 3.3.0
	 */
	public static Style apply(RPr source, Style destination) {

		if (!isEmpty(source)) {
			
			if (destination == null) {
				destination = Context.getWmlObjectFactory().createStyle();
				// what style type, though?
			} 
			destination.setRPr(apply(source, destination.getRPr()));
		}
		return destination;
	}
	
	
	/**
	 * Note that this method does not climb the hierarchy
	 * to take any account of what these styles are basedOn
	 * (other than to set the basedOn value)
	 * 
	 * @param source
	 * @param destination
	 */
	public static Style apply(Style source, Style destination) {

		if (isEmpty(source)) {
			
			log.debug("empty source style");
			
		} else {
			
			if (destination == null) {
				log.debug("new destination style");
				destination = Context.getWmlObjectFactory().createStyle();
				if (source.getType()!=null) {
					destination.setType(source.getType());
				}
			} else {
				if (areEqual(source.getType(), destination.getType())) {
					// good, as expected
				} else if (destination.getType()==null) {
					log.warn("Setting destination style type from source type " + source.getType());
					destination.setType(source.getType());
				} else {
					throw new RuntimeException("Source style type " + source.getType()
							+ " does not match destination type " + destination.getType());
					// Maybe there are some scenarios where you want to apply
					// say the rpr component of a p style to a run level style
					// but wait until need is proven.
					// You could still do that, by using apply(RPr, RPr).
					// Better to do type like checking here, and force explicit intention
				}
			}
		
			if (CHARACTER_STYLE.equals(source.getType())) {
				
				destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			}
			else if (PARAGRAPH_STYLE.equals(source.getType()) || 
					 NUMBERING_STYLE.equals(source.getType())) {
				
				destination.setPPr(apply(source.getPPr(), destination.getPPr()));
				destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			}
			else if (TABLE_STYLE.equals(source.getType())) {
				
				destination.setTblPr(apply(source.getTblPr(), destination.getTblPr()));
				destination.setTrPr(apply(source.getTrPr(), destination.getTrPr())); // @since 17.2.0: was never carried
				destination.setTcPr(apply(source.getTcPr(), destination.getTcPr()));
				
				apply(source.getTblStylePr(), destination.getTblStylePr());
				
				destination.setPPr(apply(source.getPPr(), destination.getPPr()));
				destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			}
			else {

				log.warn("source style type is currently unknown or null");
				
				destination.setTblPr(apply(source.getTblPr(), destination.getTblPr()));
				destination.setTrPr(apply(source.getTrPr(), destination.getTrPr())); // @since 17.2.0: was never carried
				destination.setTcPr(apply(source.getTcPr(), destination.getTcPr()));
				
				apply(source.getTblStylePr(), destination.getTblStylePr());
				
				destination.setPPr(apply(source.getPPr(), destination.getPPr()));
				destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			}
		}
		return destination;
	}

	public static PPr apply(PPr source, PPr destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createPPr();
			apply((PPrBase)source, (PPrBase)destination);
			destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			// w:sectPr is not a paragraph property and is not merged (since 17.2.0; it was
			// half-copied, with a WARN per section, and read by nothing)
		}
		return destination;
	}

	/**
	 * @param source
	 * @param destination
	 * @param numberingDefinitionsPart
	 * @return
	 * @since 11.5.1
	 */
	public static PPr apply(PPr source, PPr destination, NumberingDefinitionsPart numberingDefinitionsPart) {
		
		/*
		 * source numId might define indentation or tabs that we need
		 * 
		 * at concrete: 
			  <w:num w:numId="2" w16cid:durableId="1712267544">
			    <w:abstractNumId w:val="8"/>
			    <w:lvlOverride w:ilvl="0">
			      <w:lvl w:ilvl="0">
			        <w:start w:val="1"/>
			        <w:numFmt w:val="decimal"/>
			        <w:pStyle w:val="Level1Heading"/>
			        <w:lvlText w:val="%1"/>
			        <w:lvlJc w:val="left"/>
			        <w:pPr>
			          <w:ind w:left="720" w:hanging="720"/>
			        </w:pPr>
			        
			or abstract level:

          <w:abstractNum w:abstractNumId="0" w15:restartNumberingAfterBreak="0">
			    <w:nsid w:val="FFFFFF88"/>
			    <w:multiLevelType w:val="singleLevel"/>
			    <w:tmpl w:val="507AE76C"/>
			    <w:lvl w:ilvl="0">
			      <w:start w:val="1"/>
			      <w:numFmt w:val="decimal"/>
			      <w:lvlText w:val="%1."/>
			      <w:lvlJc w:val="left"/>
			      <w:pPr>
			        <w:tabs>
			          <w:tab w:val="num" w:pos="360"/>
			        </w:tabs>
			        <w:ind w:left="360" w:hanging="360"/>
			      </w:pPr>
			    </w:lvl>
			  </w:abstractNum>
			  
			  Better to handle this here than to require user to have taken this into account by 
			  pre-applying it themselves.
			  
        		 */
		
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createPPr();
			apply((PPrBase)source, (PPrBase)destination, numberingDefinitionsPart);
			destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			// w:sectPr is not merged; see apply(PPr, PPr)
		}
		return destination;
	}

	public static void apply(PPrBase source, PPrBase destination) {
		apply(source, destination, null);
	}

	/** Whether this w:numPr says "not numbered" - w:numId w:val="0".  @since 17.1.0 */
	public static boolean numberingOff(NumPr numPr) {
		return numPr != null && numPr.getNumId() != null && numPr.getNumId().getVal() != null
				&& numPr.getNumId().getVal().signum() == 0;
	}

	/** What w:numId 0 leaves of the indent it inherits: the right one. @since 17.3.6 */
	private static void dropLeftAndFirstLine(Ind ind) {
		ind.setLeft(null);
		ind.setLeftChars(null);
		ind.setStart(null);
		ind.setStartChars(null);
		ind.setHanging(null);
		ind.setHangingChars(null);
		ind.setFirstLine(null);
		ind.setFirstLineChars(null);
	}
	
	/**
	 * @param source
	 * @param destination
	 * @param numberingDefinitionsPart
	 * @since 11.5.1
	 */
	public static void apply(PPrBase source, PPrBase destination, NumberingDefinitionsPart numberingDefinitionsPart) {

	//PPrBase as a Base class isn't instantiated
		if (!isEmpty((PPrBase)source)) {

			/* A snapshot: apply(NumPr, NumPr) writes into the destination object, so
			 * holding a reference to it here would hand the numbering-off rule below
			 * the w:numId 0 it is looking past.  @since 17.1.0 */
			NumPr inheritedNumPr = null;
			if (destination.getNumPr() != null) {
				inheritedNumPr = Context.getWmlObjectFactory().createPPrBaseNumPr();
				inheritedNumPr.setNumId(destination.getNumPr().getNumId());
				inheritedNumPr.setIlvl(destination.getNumPr().getIlvl());
			}

			// every member but w:ind, which goes last, after the numbering level's (@since 17.2.0 catalogue-driven)
			PropertyCatalogue.apply(PropertyCatalogue.PARAGRAPH, source, destination,
					java.util.Collections.singleton(PropertyCatalogue.IND));

			/* ECMA-376 17.9.18: w:numId w:val="0" takes the paragraph out of the list, so
			 * neither the level's label nor its w:ind applies - only the paragraph's own.
			 * Measured on a heading styled with a style whose numbering (numId 2, ilvl 5)
			 * carries a 57.6pt hanging indent and which is overridden with
			 * <w:numPr><w:ilvl w:val="0"/><w:numId w:val="0"/></w:numPr> and
			 * <w:ind w:left="720"/>: Word draws it at x=78.5..541.2 and we drew the same
			 * 462pt of text at 20.9..483.1, exactly 57.6pt left, on ten paragraphs.
			 * @since 17.1.0
			 * And it clears every left, hanging and first-line indent inherited so far,
			 * wherever stated, the right indent staying; only a w:ind stated with the
			 * w:numId 0, or below it, counts.  Measured on probe numbering-off-style-ind
			 * (Word's goldens of 5 November 2026, modes 12 and 15 alike): a numbered style's
			 * own w:ind, left 454 hanging 454 right 57, drawn at the margin and 2.85pt
			 * short of the right one; the same for a w:ind on the style it is based on, and
			 * on a style based on the numbered one; a direct left alone drops the hanging, a
			 * direct hanging alone the left.  Until 17.3.6 only what equalled the level's
			 * went, on a reading no probe had tried: corpus document 4083's header row
			 * wrapped short and stood 10pt taller.  @since 17.3.6 */
			if (numberingDefinitionsPart != null && numberingOff(source.getNumPr())
					&& inheritedNumPr != null && inheritedNumPr.getNumId() != null
					&& !numberingOff(inheritedNumPr) && destination.getInd() != null
					&& numberingDefinitionsPart.getInstanceListDefinitions().get(
							inheritedNumPr.getNumId().getVal().toString()) != null) {
				Ind own = XmlUtils.deepCopy(destination.getInd());
				dropLeftAndFirstLine(own);
				destination.setInd(own);
			}

			/* comment copied from org.docx4j.convert.out.fo.XsltFOFunctions

				 Indent (setting provisional-distance-between-starts)
				 Indent on direct pPr (trumps indent specified in
				 direct numbering??) which trumps indent in pPr in style, 
				 which trumps indent specified in a style's numbering.  
				 Well, not exactly, components which aren't set in
				 the direct formatting will be contributed by the numbering's indent settings
				 
				Indent indent = new Indent(pPrDirect.getInd(), triple.getIndent());
			*/
			
			// Apply indent from the numbering this layer brings in: the level of the MERGED
			// w:numPr, since a layer may state only w:ilvl (the list from the style) or only
			// w:numId (the level from the style) - measured, CR-015 probe styles-numpr-ilvl-only:
			// a direct w:ilvl 1 alone sits at level 1's indent.  Until 17.2.0 the source's own
			// w:numPr was looked up, which without a w:numId gave no indent at all.
			if (numberingDefinitionsPart !=null
					&& source.getNumPr()!=null
					&& destination.getNumPr()!=null && !numberingOff(destination.getNumPr())) {
				Ind numInd = numberingDefinitionsPart.getInd(destination.getNumPr());
				if (numInd!=null) {
					destination.setInd(apply(numInd, destination.getInd()));	
					// TODO: make apply more sophisticated; see code in Indent.
				}
			}
			// Indent in style overrides any set in numPr
			destination.setInd(apply(source.getInd(), destination.getInd()));
		}
	}
	
	/**
	 * @param source
	 * @param destination
	 * @return
	 * @since 3.2
	 * @deprecated since 17.2.0: incomplete (seven of the section properties), and no longer
	 * called by the pPr merge - a w:sectPr is not a paragraph property
	 */
	@Deprecated
	public static SectPr apply(SectPr source, SectPr destination) {
		
		if (!isEmpty(source)) {
			
			if (destination == null) {
				destination = Context.getWmlObjectFactory().createSectPr();
			}
			
			destination.setFormProt(apply(source.getFormProt() , destination.getFormProt()));
			destination.setVAlign(apply(source.getVAlign() , destination.getVAlign()) );
			destination.setNoEndnote(apply(source.getNoEndnote(), destination.getNoEndnote()) );
			destination.setTitlePg(apply(source.getTitlePg() , destination.getTitlePg()) );
			destination.setTextDirection(apply(source.getTextDirection(), destination.getTextDirection()) );
			destination.setBidi(apply(source.getBidi(), destination.getBidi()) );
			destination.setRtlGutter(apply(source.getRtlGutter(), destination.getRtlGutter() ));
					
			log.debug("apply(SectPr) is incomplete (deprecated)");
					
// TODO						
//						destination.setDocGrid(apply(source.getDocGrid() , destination.getDocGrid()) );
//						destination.setEGHdrFtrReferences(apply(source.getEGHdrFtrReferences(), destination.getEGHdrFtrReferences()) );
//						destination.setFootnotePr(apply(source.getFootnotePr(), destination.getFootnotePr()) );
//						destination.setEndnotePr(apply(source.getEndnotePr(), destination.getEndnotePr()) );
//						destination.setType(apply(source.getType() , destination.getType()) );
//						destination.setPgSz(apply(source.getPgSz() , destination.getPgSz()) );
//						destination.setPgMar(apply(source.getPgMar(), destination.getPgMar()) );
//						destination.setPaperSrc(apply(source.getPaperSrc(), destination.getPaperSrc()) );
//						destination.setPgBorders(apply(source.getPgBorders() , destination.getPgBorders()) );
//						destination.setLnNumType(apply(source.getLnNumType(), destination.getLnNumType()) );
//						destination.setPgNumType(apply(source.getPgNumType(), destination.getPgNumType()) );
//						destination.setCols(apply(source.getCols() , destination.getCols()) );
//						destination.setPrinterSettings(apply(source.getPrinterSettings(), destination.getPrinterSettings()) );
//						destination.setFootnoteColumns(apply(source.getFootnoteColumns(), destination.getFootnoteColumns()) 
					  
		}
		return destination;												
	}	

	/**
	 * Apply one <b>level</b> of the style hierarchy over the levels beneath it, combining
	 * the <b>toggle properties</b> as ECMA-376-1 &#xa7;17.7.3 requires instead of
	 * overriding them.
	 *
	 * <p>&#xa7;17.7.3: "If the property is not a toggle property, then its values shall be
	 * applied in the order described in &#xa7;17.7.1 and &#xa7;17.7.2, and only its last
	 * value in that order shall be used.  If the property is a toggle property, then its
	 * values, which are limited to true and false ... shall be combined as follows: If a
	 * toggle property is explicitly set in direct formatting applied to a given piece of
	 * content, then its value in the direct formatting shall be used.  Otherwise ... If
	 * the value of the toggle property appears at multiple levels of the style hierarchy
	 * (&#xa7;17.7.2), their effective values shall be combined as follows: If the value
	 * specified by the document defaults is true, the effective value is true.  Otherwise,
	 * the values are combined by a Boolean XOR as follows: value(effective) = val(table)
	 * XOR val(paragraph) XOR val(character), i.e., the effective value to be applied to
	 * the content shall be true if its effective value is true for an odd number of levels
	 * of the style hierarchy."</p>
	 *
	 * <p>So this is for a level boundary only - the table style's contribution against the
	 * paragraph style's, and the paragraph's against the character style's.  Within one
	 * level a style's {@code w:basedOn} chain is <em>not</em> XORed: &#xa7;17.7.3 says the
	 * first value encountered walking up that chain is the level's value, which is what
	 * merging the chain root-first with {@link #apply(RPr, RPr)} gives.  Direct formatting
	 * is not a level either: an explicit value there is used as it stands, so it is applied
	 * with {@link #apply(RPr, RPr)} too.</p>
	 *
	 * <p>{@link #toggle} records the one place where this is narrower than the letter of
	 * &#xa7;17.7.3 - a level which says nothing about a toggle is no boundary for it, so
	 * the document defaults' true is not forced back on there - and the reading Word's
	 * {@code toggle-levels} golden refuted: a level which states a toggle <em>false</em>
	 * contributes false to the XOR like any other value and leaves a lower true standing,
	 * rather than being applied as it stands.</p>
	 *
	 * @param source the level being applied (the more specific)
	 * @param destination the levels beneath it, written in place
	 * @param documentDefaults the {@code w:docDefaults} run properties, for the
	 *        "if the value specified by the document defaults is true" rule; may be null
	 * @since 17.2.0
	 */
	public static void applyStyleLevel(RPr source, RPr destination, RPr documentDefaults) {
		if (source == null || destination == null) return;
		PropertyCatalogue.apply(PropertyCatalogue.RUN, source, destination,
				PropertyCatalogue.TOGGLE_NAMES);
		applyToggles(source, destination, documentDefaults, destination);
	}

	/**
	 * Combine the twelve toggle properties of two levels of the style hierarchy
	 * (ECMA-376-1 &#xa7;17.7.3, quoted in {@link #applyStyleLevel}) and write the result
	 * into a third {@code w:rPr}.  Nothing else of either is touched.
	 *
	 * @param upper the more specific level's run properties, or null for a level which
	 *        states nothing
	 * @param lower what the levels beneath it resolve to, or null
	 * @param documentDefaults the {@code w:docDefaults} run properties, or null
	 * @param destination where the twelve results are written (may be {@code lower})
	 * @since 17.2.0
	 */
	public static void applyToggles(RPr upper, RPr lower, RPr documentDefaults, RPr destination) {
		if (destination == null) return;
		for (PropertyCatalogue.Property<Object, BooleanDefaultTrue> p : PropertyCatalogue.TOGGLES) {
			BooleanDefaultTrue value = toggle(
					upper == null ? null : p.get(upper),
					lower == null ? null : p.get(lower),
					documentDefaults == null ? null : p.get(documentDefaults));
			p.set(destination, value);
		}
	}

	/**
	 * One toggle property at one level boundary: an upper level which says nothing leaves
	 * the lower value alone, the document defaults win where they say true, and two levels
	 * which both say true cancel (ECMA-376-1 &#xa7;17.7.3).
	 *
	 * <p>17.2.0 shipped this with <b>two deliberate narrowings</b> of the letter of
	 * &#xa7;17.7.3, to be settled by a probe.  The {@code toggle-levels} golden - Word's own
	 * PDF of nine cases over two documents - settled them, and they did not settle the same
	 * way: <b>the first is refuted and is gone</b>, the second is confirmed and stands.</p>
	 *
	 * <p><b>One, refuted: an explicit false at a level XORs like any other value.</b>  The
	 * narrowing read that a level stating the property <em>false</em> is applied as it
	 * stands rather than contributing false to the XOR, on the argument that a character
	 * style saying {@code <w:b w:val="0"/>} must be able to unbold a bold paragraph style.
	 * Word does not do that: over a paragraph style which states {@code <w:b/>}, a run in a
	 * character style which states {@code <w:b w:val="0"/>} is drawn in
	 * {@code TimesNewRomanPS-BoldMT} - <b>bold</b>.  So false XOR lower = lower: the upper
	 * level's false leaves what is beneath it standing, and only a stated <em>true</em>
	 * inverts it.  Where no level beneath it states the property at all, that one level's
	 * value <em>is</em> the effective value (&#xa7;17.7.3's "true for an odd number of
	 * levels" over a single false level), so the false stands rather than the property
	 * going absent - an absent property is not the same thing downstream, since the
	 * exporters then write no {@code font-weight} and an HTML span inherits whatever its
	 * cell or paragraph carries.  (Direct formatting is untouched by this and still wins outright, by
	 * &#xa7;17.7.3's first sentence - it goes through {@link #apply(RPr, RPr)}, not through
	 * here - and so does a style's own {@code w:basedOn} chain, which is one level.)</p>
	 *
	 * <p><b>Two, confirmed: a silent upper level is no boundary at all.</b>  &#xa7;17.7.3's
	 * "if the value specified by the document defaults is true, the effective value is
	 * true" sits under "if the value of the toggle property appears at multiple levels of
	 * the style hierarchy", so a boundary whose upper level says nothing about the property
	 * adds no level and the rule does not arise.  The golden's pair of cases says the same:
	 * with bold {@code w:docDefaults} and a paragraph style stating
	 * {@code <w:b w:val="0"/>}, Word draws the run regular, and it draws it regular still
	 * when the run names a character style which sets only {@code w:color} - where the
	 * letter would have made that silent style a level, fired the document-defaults rule
	 * and come out bold.  So {@code upper == null} is answered first.</p>
	 *
	 * <p>The same golden also shows that {@code w:docDefaults} is a <b>base value and never
	 * a term of the XOR</b>: defaults true with a paragraph style which also states true is
	 * bold (a literal XOR would give regular), and defaults true with a paragraph style
	 * stating false is regular (a literal XOR would give bold).  That is what the
	 * {@code documentDefault} branch here does at a boundary whose upper level states the
	 * property, and docx4j does not treat the defaults-to-paragraph-style transition as a
	 * boundary at all ({@link org.docx4j.model.PropertyResolver} applies the defaults with
	 * {@code applyRPr}), so those three cases come out right.</p>
	 *
	 * <p>Still open, because no case in the golden puts one under the other: bold
	 * {@code w:docDefaults} with an explicit false at a <b>character</b> style level, where
	 * the {@code documentDefault} branch below returns true (CR-001 batch 47 item 0b).</p>
	 */
	static BooleanDefaultTrue toggle(BooleanDefaultTrue upper, BooleanDefaultTrue lower,
			BooleanDefaultTrue documentDefault) {
		if (upper == null) return lower;
		if (documentDefault != null && documentDefault.isVal()) {
			return apply(documentDefault, lower);
		}
		// false XOR lower = lower; with no level beneath it, the level's own false stands
		if (!upper.isVal()) return lower != null ? lower : upper;
		BooleanDefaultTrue out = Context.getWmlObjectFactory().createBooleanDefaultTrue();
		out.setVal(Boolean.valueOf(!(lower != null && lower.isVal())));
		return out;
	}

	public static RPr apply(RPr source, RPr destination) {
		if (skipRun(source)) return destination;
		if (destination == null)
			destination = Context.getWmlObjectFactory().createRPr();
		PropertyCatalogue.apply(PropertyCatalogue.RUN, source, destination);
		return destination;
	}

	public static RPr apply(ParaRPr source, RPr destination) {
		if (skipRun(source)) return destination;
		if (destination == null)
			destination = Context.getWmlObjectFactory().createRPr();
		PropertyCatalogue.apply(PropertyCatalogue.RUN, source, destination);
		return destination;
	}

	public static ParaRPr apply(RPr source, ParaRPr destination) {
		if (skipRun(source)) return destination;
		if (destination == null)
			destination = Context.getWmlObjectFactory().createParaRPr();
		PropertyCatalogue.apply(PropertyCatalogue.RUN, source, destination);
		return destination;
	}

	public static ParaRPr apply(ParaRPr source, ParaRPr destination) {
		if (skipRun(source)) return destination;
		if (destination == null)
			destination = Context.getWmlObjectFactory().createParaRPr();
		PropertyCatalogue.apply(PropertyCatalogue.RUN, source, destination);
		return destination;
	}

	/** A run properties source with nothing to say - except that a w:rFonts carrying only
	 *  a w:hint still says something (apply(RFonts, RFonts) carries the hint). */
	private static boolean skipRun(Object source) {
		if (source == null) return true;
		RFonts rFonts = source instanceof RPr ? ((RPr) source).getRFonts() : ((ParaRPr) source).getRFonts();
		boolean hint = rFonts != null && !isEmpty(rFonts.getHint());
		if (hint) log.debug("source rPr contains rFonts with hint");
		return PropertyCatalogue.isEmpty(PropertyCatalogue.RUN, source) && !hint;
	}

	/**
	 * {@code w:val}, {@code w:eastAsia} and {@code w:bidi} each inherit on their own
	 * (ECMA-376 17.3.2.20: each names the language of one script range).  Until 17.2.0 the
	 * element was replaced whole, so a style stating only {@code w:bidi} wiped an inherited
	 * {@code w:val}.
	 */
	public static CTLanguage apply(CTLanguage source, CTLanguage destination) {
		if (isEmpty(source)) return destination;
		if (destination == null)
			destination = Context.getWmlObjectFactory().createCTLanguage();
		destination.setVal(apply(source.getVal(), destination.getVal()));
		destination.setEastAsia(apply(source.getEastAsia(), destination.getEastAsia()));
		destination.setBidi(apply(source.getBidi(), destination.getBidi()));
		return destination;
	}

	public static CTTblPrBase apply(CTTblPrBase source, CTTblPrBase destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createTblPr();
			
			destination.setBidiVisual(apply(source.getBidiVisual(), destination.getBidiVisual()));
			
			destination.setTblStyle(apply(source.getTblStyle(), destination.getTblStyle()));
			destination.setTblpPr(apply(source.getTblpPr(), destination.getTblpPr()));
			destination.setTblOverlap(apply(source.getTblOverlap(), destination.getTblOverlap()));
			destination.setTblStyleRowBandSize(apply(source.getTblStyleRowBandSize(), destination.getTblStyleRowBandSize()));
			destination.setTblStyleColBandSize(apply(source.getTblStyleColBandSize(), destination.getTblStyleColBandSize()));
			destination.setTblW(apply(source.getTblW(), destination.getTblW()));
			destination.setJc(apply(source.getJc(), destination.getJc()));
			destination.setTblCellSpacing(apply(source.getTblCellSpacing(), destination.getTblCellSpacing()));
			destination.setTblInd(apply(source.getTblInd(), destination.getTblInd()));
			destination.setTblBorders(apply(source.getTblBorders(), destination.getTblBorders()));
			destination.setShd(apply(source.getShd(), destination.getShd()));
			destination.setTblLayout(apply(source.getTblLayout(), destination.getTblLayout()));
			destination.setTblCellMar(apply(source.getTblCellMar(), destination.getTblCellMar()));
			destination.setTblLook(apply(source.getTblLook(), destination.getTblLook()));
		}
		return destination;
	}

	public static TcPr apply(TcPr source, TcPr destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createTcPr();
			
			destination.setCnfStyle(apply(source.getCnfStyle(), destination.getCnfStyle()));
			destination.setTcW(apply(source.getTcW(), destination.getTcW()));
			destination.setGridSpan(apply(source.getGridSpan(), destination.getGridSpan()));
			destination.setHMerge(apply(source.getHMerge(), destination.getHMerge()));
			destination.setVMerge(apply(source.getVMerge(), destination.getVMerge()));
			destination.setTcBorders(apply(source.getTcBorders(), destination.getTcBorders()));
			destination.setShd(apply(source.getShd(), destination.getShd()));
			destination.setNoWrap(apply(source.getNoWrap(), destination.getNoWrap()));
			destination.setTcMar(apply(source.getTcMar(), destination.getTcMar()));
			destination.setTextDirection(apply(source.getTextDirection(), destination.getTextDirection()));
			destination.setTcFitText(apply(source.getTcFitText(), destination.getTcFitText()));
			destination.setVAlign(apply(source.getVAlign(), destination.getVAlign()));
			destination.setHideMark(apply(source.getHideMark(), destination.getHideMark()));
		}
		return destination;
	}

	/**
	 * Merge a table style's conditional formatting ({@code w:tblStylePr}) into another's,
	 * <em>per condition</em>: an entry for a condition the destination already has is
	 * applied on top of it, and one it lacks is added.  So a style {@code w:basedOn}
	 * another inherits the conditions it does not restate, and restating a condition
	 * overrides only the properties it names - which is how Word resolves it (one corpus
	 * style based on PlainTable1 restates {@code firstRow} as {@code <w:b w:val="0"/>} and
	 * keeps its parent's {@code w:tblHeader}).  Until 17.2.0 a source with any entries
	 * replaced the destination's list wholesale, so a child style that restated one
	 * condition lost every other one its parent defined.
	 *
	 * @since 17.2.0 merges per type
	 */
	public static void apply(List<CTTblStylePr> source, List<CTTblStylePr> destination) {
		if (isEmpty(source) || destination == null) return;
		for (CTTblStylePr sourcePr : source) {
			if (sourcePr == null) continue;
			CTTblStylePr existing = null;
			if (sourcePr.getType() != null) {
				for (CTTblStylePr d : destination) {
					if (d != null && d.getType() == sourcePr.getType()) {
						existing = d;
						break;
					}
				}
			}
			if (existing == null) {
				CTTblStylePr copy = apply(sourcePr, null);
				if (copy != null) destination.add(copy);
			} else {
				apply(sourcePr, existing);
			}
		}
	}

	public static CTTblLook apply(CTTblLook source, CTTblLook destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblLook();
			destination.setFirstColumn(apply(source.getFirstColumn(), destination.getFirstColumn()));
			destination.setFirstRow(apply(source.getFirstRow(), destination.getFirstRow()));
			destination.setLastColumn(apply(source.getLastColumn(), destination.getLastColumn()));
			destination.setLastRow(apply(source.getLastRow(), destination.getLastRow()));
			destination.setNoHBand(apply(source.getNoHBand(), destination.getNoHBand()));
			destination.setNoVBand(apply(source.getNoVBand(), destination.getNoVBand()));
			destination.setVal(apply(source.getVal(), destination.getVal()));
		}
		return destination;
	}
	
	private static STOnOff apply(STOnOff source, STOnOff destination) {
		return (source == null ? destination : source);
	}

	public static CTTblStylePr apply(CTTblStylePr source, CTTblStylePr destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblStylePr();
			destination.setPPr(apply(source.getPPr(), destination.getPPr()));
			destination.setRPr(apply(source.getRPr(), destination.getRPr()));
			destination.setTblPr(apply(source.getTblPr(), destination.getTblPr()));
			destination.setTcPr(apply(source.getTcPr(), destination.getTcPr()));
			destination.setTrPr(apply(source.getTrPr(), destination.getTrPr()));
			destination.setType(source.getType()); //enum
		}
		return destination;
	}

	public static OutlineLvl apply(OutlineLvl source, OutlineLvl destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createPPrBaseOutlineLvl();
			destination.setVal(source.getVal()); //atomic
		}
		return destination;
	}

	public static CTTextboxTightWrap apply(CTTextboxTightWrap source, CTTextboxTightWrap destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createCTTextboxTightWrap();
			destination.setVal(source.getVal()); //enum
		}
		return destination;
	}

	public static TextAlignment apply(TextAlignment source, TextAlignment destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createPPrBaseTextAlignment();
			destination.setVal(source.getVal()); //atomic
		}
		return destination;
	}

	public static TextDirection apply(TextDirection source, TextDirection destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createTextDirection();
			destination.setVal(source.getVal()); //atomic
		}
		return destination;
	}

	public static Jc apply(Jc source, Jc destination) {
		if (!isEmpty(source)) {
			if (destination == null) 
				destination = Context.getWmlObjectFactory().createJc();
			destination.setVal(source.getVal()); //enum
		}
		return destination;
	}

	public static Ind apply(Ind source, Ind destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createPPrBaseInd();

			/* w:firstLine and w:hanging are two spellings of one property - Word's
			 * Paragraph dialog offers "Special: (none) / First line / Hanging", not two
			 * boxes - and ECMA-376 17.3.1.12 says w:firstLine "is ignored if the hanging
			 * attribute is also specified".  Merged attribute by attribute, an inherited
			 * hanging therefore survived a direct firstLine and won, because hanging is
			 * the one that is honoured when both are present.
			 *
			 * Measured against Word 365 on a paragraph whose direct formatting is
			 * <w:ind w:left="0" w:firstLine="709"/> over a style stating
			 * <w:ind w:left="283" w:hanging="283"/>: Word starts the first line at
			 * x=120.6 (85.05pt margin + 35.45pt = 709 twips) and the FO said
			 * start-indent="0in" text-indent="-14.15pt", putting it at 70.9 - 49.7pt
			 * left, on every such paragraph of the document.
			 *
			 * Whichever of the two the higher-priority w:ind states replaces both.
			 * @since 17.1.0 */
			boolean sourceFirstLine = source.getFirstLine() != null || source.getFirstLineChars() != null;
			boolean sourceHanging = source.getHanging() != null || source.getHangingChars() != null;
			if (sourceFirstLine && !sourceHanging) {
				destination.setHanging(null);
				destination.setHangingChars(null);
			} else if (sourceHanging && !sourceFirstLine) {
				destination.setFirstLine(null);
				destination.setFirstLineChars(null);
			}

			destination.setFirstLine(apply(source.getFirstLine(), destination.getFirstLine()));
			destination.setFirstLineChars(apply(source.getFirstLineChars(), destination.getFirstLineChars()));
			destination.setHanging(apply(source.getHanging(), destination.getHanging()));
			destination.setHangingChars(apply(source.getHangingChars(), destination.getHangingChars()));
			destination.setLeft(apply(source.getLeft(), destination.getLeft()));
			destination.setLeftChars(apply(source.getLeftChars(), destination.getLeftChars()));
			destination.setRight(apply(source.getRight(), destination.getRight()));
			destination.setRightChars(apply(source.getRightChars(), destination.getRightChars()));
			destination.setStart(apply(source.getStart(), destination.getStart()));
			destination.setStartChars(apply(source.getStartChars(), destination.getStartChars()));
			destination.setEnd(apply(source.getEnd(), destination.getEnd()));
			destination.setEndChars(apply(source.getEndChars(), destination.getEndChars()));
		}
		return destination;
	}

		public static Spacing apply(Spacing source, Spacing destination) {
		/* beforeAutospacing/afterAutospacing (HTML auto spacing) are attributes in their
		 * own right and must survive the merge.  XJC's getters report an absent attribute
		 * and an explicit w:beforeAutospacing="0" alike as false, so until 17.1.0 only
		 * true was carried - and a paragraph whose direct formatting says
		 * <w:spacing w:before="0" w:beforeAutospacing="0" w:after="0"/> could not switch
		 * off the w:beforeAutospacing="1" of the style it uses: PropertyFactory then gave
		 * it HTML_AUTO_SPACING_TWIPS = 14pt.  Measured on a document whose NormalWeb
		 * style carries it and which overrides it on 20 paragraphs: 17 of them came out
		 * 14pt low and the drift compounded (Word's first divergence y=171.4, docx4j's
		 * 186.2; the next gap 30.7pt against 58.9).  AutospacingAccess reports the
		 * attribute as the docx states it.  @since 17.1.0 */
		Boolean before = org.docx4j.wml.AutospacingAccess.getBeforeAutospacing(source);
		Boolean after = org.docx4j.wml.AutospacingAccess.getAfterAutospacing(source);
		if (before != null || after != null) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createPPrBaseSpacing();
			if (before != null) destination.setBeforeAutospacing(before);
			if (after != null) destination.setAfterAutospacing(after);
		}
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createPPrBaseSpacing();
			destination.setAfter(apply(source.getAfter(), destination.getAfter()));
			destination.setAfterLines(apply(source.getAfterLines(), destination.getAfterLines()));
			destination.setBefore(apply(source.getBefore(), destination.getBefore()));
			destination.setBeforeLines(apply(source.getBeforeLines(), destination.getBeforeLines()));
			/* w:lineRule qualifies w:line: ECMA-376 17.3.1.33 makes auto its default only
			 * "if a line attribute value is present".  So a source stating w:line states a
			 * rule too (auto when it names none), and a source stating no w:line leaves
			 * both inherited.  Until 17.2.0 a missing rule became auto whatever the source
			 * said, so a style's <w:spacing w:line="480" w:lineRule="exact"/> under a direct
			 * <w:spacing w:after="0"/> came out double-spaced (measured, CR-015 probe
			 * styles-linerule: Word keeps the 24pt pitch). */
			if (source.getLine() != null) {
				destination.setLine(source.getLine());
				destination.setLineRule(source.getLineRule() == null ? STLineSpacingRule.AUTO : source.getLineRule());
			} else if (source.getLineRule() != null) {
				destination.setLineRule(source.getLineRule());
			}
		}
		return destination;
	}

	/** The source's rule where it states one, else the inherited.  (Until 17.2.0 a null
	 *  source meant auto, which is only right beside a w:line the source states; see
	 *  {@link #apply(Spacing, Spacing)}.) */
	public static STLineSpacingRule apply(STLineSpacingRule source, STLineSpacingRule destination) {
		return (source == null ? destination : source);
	}
	
	/**
	 * Merge a tab stop set into the one inherited from the style hierarchy.
	 *
	 * <p>ECMA-376 &#xa7;17.3.1.38 (<code>w:tabs</code>): the custom tab stops of a
	 * paragraph are the union of those it declares and those it inherits, and a stop
	 * with <code>w:val="clear"</code> removes the inherited stop at that
	 * <code>w:pos</code> (17.3.1.37).  Until 17.1.0 the source set simply replaced the
	 * destination, on the reasoning that "tabs are relative to each other" - which also
	 * left every <code>clear</code> in the result as an ordinary stop.</p>
	 *
	 * <p>Measured against Word 365.  A paragraph declaring
	 * <code>&lt;w:tab w:val="clear" w:pos="6804"/&gt;&lt;w:tab w:val="left"
	 * w:pos="6379"/&gt;</code> on a style which declares <code>clear 284</code> and
	 * <code>left 6804, 7938, 9072</code> and <code>right 10348</code>: Word puts the
	 * text after the third tab at x=466.65 (stop 9072), where dropping the style's set
	 * fell through to <code>w:defaultTabStop</code> 709 and put it at 403.0 - on 30
	 * blocks of that document.  A second document, whose style declares left stops at
	 * 284 and 8930 and whose paragraph adds 5103 and 7655, has Word painting
	 * "1.&lt;tab&gt;Artikelbezogene ..." as one line with the text at x=42.5 (stop
	 * 284), where we jumped to 283.5.</p>
	 *
	 * @since 17.1.0 merges rather than replaces
	 */
	public static Tabs apply(Tabs source, Tabs destination) {
		if (isEmpty(source)) return destination;
		if (destination == null)
			destination = Context.getWmlObjectFactory().createTabs();

		for (CTTabStop sourceTabStop : source.getTab()) {
			BigInteger pos = sourceTabStop.getPos();
			// a stop at the same position replaces the inherited one, whatever it was
			if (pos != null) {
				for (java.util.Iterator<CTTabStop> it = destination.getTab().iterator(); it.hasNext(); ) {
					BigInteger existing = it.next().getPos();
					if (existing != null && existing.compareTo(pos) == 0) it.remove();
				}
			}
			// ... and w:val="clear" says only "remove it"
			if (STTabJc.CLEAR.equals(sourceTabStop.getVal())) continue;

			CTTabStop destinationTabStop = Context.getWmlObjectFactory().createCTTabStop();
			destinationTabStop.setLeader(sourceTabStop.getLeader()); //enum
			destinationTabStop.setPos(pos); //atomic
			destinationTabStop.setVal(sourceTabStop.getVal()); //enum
			destination.getTab().add(destinationTabStop);
		}
		// Word holds the stops in ascending position order, and so do the consumers
		java.util.Collections.sort(destination.getTab(), TAB_STOP_ORDER);
		return destination;
	}

	private static final java.util.Comparator<CTTabStop> TAB_STOP_ORDER = new java.util.Comparator<CTTabStop>() {
		public int compare(CTTabStop a, CTTabStop b) {
			BigInteger pa = a==null ? null : a.getPos();
			BigInteger pb = b==null ? null : b.getPos();
			if (pa == null) return pb == null ? 0 : -1;
			if (pb == null) return 1;
			return pa.compareTo(pb);
		}
	};

	public static CTShd apply(CTShd source, CTShd destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTShd();
			
			destination.setVal(apply(source.getVal(), destination.getVal()));

			// the pattern colour and the fill each inherit as one (see apply(Color, Color))
			if (statesColour(source.getColor(), source.getThemeColor())) {
				destination.setColor(source.getColor());
				destination.setThemeColor(source.getThemeColor());
				destination.setThemeTint(source.getThemeTint());
				destination.setThemeShade(source.getThemeShade());
			} else {
				destination.setThemeTint(apply(source.getThemeTint(), destination.getThemeTint()));
				destination.setThemeShade(apply(source.getThemeShade(), destination.getThemeShade()));
			}
			if (statesColour(source.getFill(), source.getThemeFill())) {
				destination.setFill(source.getFill());
				destination.setThemeFill(source.getThemeFill());
				destination.setThemeFillTint(source.getThemeFillTint());
				destination.setThemeFillShade(source.getThemeFillShade());
			} else {
				destination.setThemeFillTint(apply(source.getThemeFillTint(), destination.getThemeFillTint()));
				destination.setThemeFillShade(apply(source.getThemeFillShade(), destination.getThemeFillShade()));
			}
		}
		return destination;
	}

	public static PBdr apply(PBdr source, PBdr destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createPPrBasePBdr();
			
			destination.setTop(apply(source.getTop(), destination.getTop())); 
			destination.setLeft(apply(source.getLeft(), destination.getLeft()));
			destination.setBottom(apply(source.getBottom(), destination.getBottom()));
			destination.setRight(apply(source.getRight(), destination.getRight()));
			destination.setBetween(apply(source.getBetween(), destination.getBetween()));
			destination.setBar(apply(source.getBar(), destination.getBar()));
		}
		return destination;
	}

	public static CTBorder apply(CTBorder source, CTBorder destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTBorder();
			
			destination.setSpace(apply(source.getSpace(), destination.getSpace())); 
			destination.setSz(apply(source.getSz(), destination.getSz())); 
			destination.setVal(apply(source.getVal(), destination.getVal()));
			// the colour inherits as one (see apply(Color, Color))
			if (statesColour(source.getColor(), source.getThemeColor())) {
				destination.setColor(source.getColor());
				destination.setThemeColor(source.getThemeColor());
				destination.setThemeTint(source.getThemeTint());
				destination.setThemeShade(source.getThemeShade());
			} else {
				destination.setThemeShade(apply(source.getThemeShade(), destination.getThemeShade())); 
				destination.setThemeTint(apply(source.getThemeTint(), destination.getThemeTint()));
			}
		}
		return destination;
	}

	/** {@code w:numId} and {@code w:ilvl} each inherit on their own; see {@link #isEmpty(NumPr)}. */
	public static NumPr apply(NumPr source, NumPr destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createPPrBaseNumPr();
			if (source.getNumId() != null && !isEmpty(source.getNumId().getVal())) {
				destination.setNumId(XmlUtils.deepCopy(source.getNumId()));
			}
			if (source.getIlvl() != null && !isEmpty(source.getIlvl().getVal())) {
				destination.setIlvl(XmlUtils.deepCopy(source.getIlvl()));
			}
		}
		return destination;
	}

	public static CTFramePr apply(CTFramePr source, CTFramePr destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTFramePr();
			
			/* w:framePr's attributes each inherit on their own: a paragraph whose direct
			 * w:framePr gives only w:x/w:y keeps the anchors its style states.  Measured
			 * on a Word letterhead whose "Adresse" style carries
			 * w:framePr w:w=3629 w:vAnchor=page w:hAnchor=page w:x=1362 w:y=2042 and
			 * whose paragraphs carry only w:framePr w:w=3600: Word draws them at
			 * (68.1, 102.1) - the style's x/y, the paragraph's width.  Taking each of
			 * these unconditionally from the source cleared the inherited value whenever
			 * the more specific w:framePr omitted it.  @since 17.1.0 */
			destination.setDropCap(source.getDropCap()==null ? destination.getDropCap() : source.getDropCap());
			destination.setLines(apply(source.getLines(), destination.getLines()));
			destination.setW(apply(source.getW(), destination.getW()));
			destination.setH(apply(source.getH(), destination.getH()));
			destination.setVSpace(apply(source.getVSpace(), destination.getVSpace()));
			destination.setHSpace(apply(source.getHSpace(), destination.getHSpace()));
			destination.setWrap(source.getWrap()==null ? destination.getWrap() : source.getWrap());
			destination.setHAnchor(source.getHAnchor()==null ? destination.getHAnchor() : source.getHAnchor());
			destination.setVAnchor(source.getVAnchor()==null ? destination.getVAnchor() : source.getVAnchor());
			destination.setX(apply(source.getX(), destination.getX()));
			destination.setXAlign(source.getXAlign()==null ? destination.getXAlign() : source.getXAlign());
			destination.setY(apply(source.getY(), destination.getY()));
			destination.setYAlign(source.getYAlign()==null ? destination.getYAlign() : source.getYAlign());
			destination.setHRule(source.getHRule()==null ? destination.getHRule() : source.getHRule());
			// as stated, so a framePr that omits anchorLock keeps the style's (CR-059; isAnchorLock() can't tell absent from false)
			destination.setAnchorLock(apply(org.docx4j.wml.FramePrAccess.getAnchorLock(source), org.docx4j.wml.FramePrAccess.getAnchorLock(destination)));
		}
		return destination;
	}

	/**
	 * The source's, whole, where it states anything: w:val and the twelve attributes are two
	 * forms of one value, so neither is merged with the destination's.
	 */
	public static CTCnf apply(CTCnf source, CTCnf destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTCnf();
			destination.setVal(source.getVal());
			destination.setFirstRow(source.getFirstRow());
			destination.setLastRow(source.getLastRow());
			destination.setFirstColumn(source.getFirstColumn());
			destination.setLastColumn(source.getLastColumn());
			destination.setOddVBand(source.getOddVBand());
			destination.setEvenVBand(source.getEvenVBand());
			destination.setOddHBand(source.getOddHBand());
			destination.setEvenHBand(source.getEvenHBand());
			destination.setFirstRowFirstColumn(source.getFirstRowFirstColumn());
			destination.setFirstRowLastColumn(source.getFirstRowLastColumn());
			destination.setLastRowFirstColumn(source.getLastRowFirstColumn());
			destination.setLastRowLastColumn(source.getLastRowLastColumn());
		}
		return destination;
	}

	public static PStyle apply(PStyle source, PStyle destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createPPrBasePStyle();
			log.debug("Applying " + source.getVal());
			destination.setVal(apply(source.getVal(), destination.getVal()));
		}
		return destination;
	}

	public static RFonts apply(RFonts source, RFonts destination) {

		// nothing at all to apply leaves the destination as it is (until 17.2.0 it was given
		// an empty w:rFonts, so every merged w:rPr carried one and read as directly formatted)
		if (source == null) return destination;

		if (destination == null)
			destination = Context.getWmlObjectFactory().createRFonts();
		
		if (isEmpty(source) ) {
			
			if (source!=null && source.getHint()!=null) {
				destination.setHint(source.getHint());
			} else {
				//return null; // causes RunFontSelectorChinese2Test to fail
				// if we don't return null, it creates empty rFonts element
				// see comment at line 401 of RunFontSelector
			}
			
		} else {
			
			if (source.getAscii() != null) {
				destination.setAscii(source.getAscii());
				destination.setAsciiTheme(null); 
				// theme trumps non theme, but here destination is "lower" than source
				// see http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/rFonts.html 
			}
			if (source.getCs() != null) {
				destination.setCs(source.getCs());
				destination.setCstheme(null);
			}
			if (source.getEastAsia() != null) {
				destination.setEastAsia(source.getEastAsia());
				destination.setEastAsiaTheme(null);				
			}
			if (source.getHAnsi() != null) {
				destination.setHAnsi(source.getHAnsi());
				destination.setHAnsiTheme(null);				
			}
			

			if (source.getAsciiTheme() != null) {
				destination.setAsciiTheme(source.getAsciiTheme());
				destination.setAscii(null);  // do this, since theme trumps non theme
			}
			if (source.getCstheme() != null) {
				destination.setCstheme(source.getCstheme());
				destination.setCs(null);				
			}
			if (source.getEastAsiaTheme() != null) {
				destination.setEastAsiaTheme(source.getEastAsiaTheme());
				destination.setEastAsia(null);				
			}
			if (source.getHAnsiTheme() != null) {
				destination.setHAnsiTheme(source.getHAnsiTheme());
				destination.setHAnsi(null);				
			}

			if (source.getHint() != null) {
				destination.setHint(source.getHint());
			}
		}
		return destination;
	}

	public static RStyle apply(RStyle source, RStyle destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createRStyle();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTEm apply(CTEm source, CTEm destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTEm();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTVerticalAlignRun apply(CTVerticalAlignRun source, CTVerticalAlignRun destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTVerticalAlignRun();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTTextEffect apply(CTTextEffect source, CTTextEffect destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTextEffect();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	/** {@code w:val} and the colour inherit on their own (17.2.0; was the value alone, replaced
	 *  whole), the colour as one (17.3.3, see {@link #apply(Color, Color)}). */
	public static U apply(U source, U destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createU();
			destination.setVal(apply(source.getVal(), destination.getVal()));
			if (statesWordColour(source.getColor(), source.getThemeColor())) {
				destination.setColor(source.getColor());
				destination.setThemeColor(source.getThemeColor());
				destination.setThemeTint(source.getThemeTint());
				destination.setThemeShade(source.getThemeShade());
			} else {
				destination.setThemeTint(apply(source.getThemeTint(), destination.getThemeTint()));
				destination.setThemeShade(apply(source.getThemeShade(), destination.getThemeShade()));
			}
		}
		return destination;
	}

	public static Highlight apply(Highlight source, Highlight destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createHighlight();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTSignedHpsMeasure apply(CTSignedHpsMeasure source, CTSignedHpsMeasure destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTSignedHpsMeasure();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static HpsMeasure apply(HpsMeasure source, HpsMeasure destination) {
		if (!isEmpty(source) && source.getVal().signum() < 0) {
			// a negative size (w:sz w:val="-24", or a universal "-12pt"): the size beneath it stands, the run's
			// inherited size (Jason 2026-11-29: "Use the run's inherited size instead, record Word's behaviour as a
			// defect").  Word reads it in 16 unsigned bits, 65512, and draws the run at its largest size, 1638 pt
			// (round cr043-c, p14; a Word defect in the portfolio's word_defects.md); FOP refused the negative
			// font-size and the whole PDF was lost (CR-089).  @since 17.3.8
			return destination;
		}
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createHpsMeasure();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTTextScale apply(CTTextScale source, CTTextScale destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTextScale();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTSignedTwipsMeasure apply(CTSignedTwipsMeasure source, CTSignedTwipsMeasure destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTSignedTwipsMeasure();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	/**
	 * A colour inherits as one (since 17.3.3, CR-034): where the source states a value or a theme
	 * reference, its value, theme colour, tint and shade replace the destination's together.  Word
	 * draws a theme reference over the value written beside it, so taken one by one, a run's
	 * {@code w:val="FF0000"} under a style's {@code w:themeColor="accent1"} would keep the style's
	 * reference and draw accent1, where Word draws red.  A tint or shade stated alone still
	 * inherits on its own.  The same holds for the colours of {@code w:u}, {@code w:shd} (its
	 * pattern colour and its fill) and the borders.
	 */
	public static Color apply(Color source, Color destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createColor();

			if (statesWordColour(source.getVal(), source.getThemeColor())) {
				destination.setVal(source.getVal());
				destination.setThemeColor(source.getThemeColor());
				destination.setThemeTint(source.getThemeTint());
				destination.setThemeShade(source.getThemeShade());
			} else {
				destination.setThemeShade(apply(source.getThemeShade(), destination.getThemeShade()));
				destination.setThemeTint(apply(source.getThemeTint(), destination.getThemeTint()));
			}
		}
		return destination;
	}

	/** Whether a colour's value or theme reference is stated: then the colour inherits as one.  A fill's or a
	 *  border's: any value, since Word reads one it rejects as automatic (CR-060 section 13). */
	private static boolean statesColour(String val, STThemeColor themeColor) {
		return !isEmpty(val) || !isEmpty(themeColor);
	}

	/** As {@link #statesColour}, for a text or underline colour, whose value Word reads as absent where it
	 *  rejects it ({@link WordColors#stated}; since 17.3.5, CR-060). */
	private static boolean statesWordColour(String val, STThemeColor themeColor) {
		return WordColors.stated(val) || !isEmpty(themeColor);
	}

	private static STThemeColor apply(STThemeColor source, STThemeColor destination) {
		return (isEmpty(source) ? destination : source);
	}

	public static CTTblLayoutType apply(CTTblLayoutType source, CTTblLayoutType destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblLayoutType();
			
			destination.setType(source.getType());
		}
		return destination;
	}

	public static CTTblCellMar apply(CTTblCellMar source, CTTblCellMar destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblCellMar();
			
			destination.setBottom(apply(source.getBottom(), destination.getBottom()));
			// each level's w:start over its w:left, w:end over its w:right, as Word reads them; the result held as
			// w:left and w:right, as Word saves it (CellMargins, round cr089-w2; @since 17.3.8)
			destination.setLeft(apply(CellMargins.left(source), CellMargins.left(destination)));
			destination.setStart(null);
			destination.setRight(apply(CellMargins.right(source), CellMargins.right(destination)));
			destination.setEnd(null);
			destination.setTop(apply(source.getTop(), destination.getTop()));
		}
		return destination;
	}

	public static TblBorders apply(TblBorders source, TblBorders destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createTblBorders();
			
			destination.setBottom(apply(source.getBottom(), destination.getBottom()));
			destination.setLeft(apply(source.getLeft(), destination.getLeft()));
			destination.setRight(apply(source.getRight(), destination.getRight()));
			destination.setTop(apply(source.getTop(), destination.getTop()));
			destination.setInsideH(apply(source.getInsideH(), destination.getInsideH()));
			destination.setInsideV(apply(source.getInsideV(), destination.getInsideV()));
		}
		return destination;
	}

	public static TblStyleColBandSize apply(TblStyleColBandSize source, TblStyleColBandSize destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblPrBaseTblStyleColBandSize();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static TblStyleRowBandSize apply(TblStyleRowBandSize source, TblStyleRowBandSize destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblPrBaseTblStyleRowBandSize();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTTblOverlap apply(CTTblOverlap source, CTTblOverlap destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblOverlap();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTTblPPr apply(CTTblPPr source, CTTblPPr destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblPPr();
			
			destination.setLeftFromText(apply(source.getLeftFromText(), destination.getLeftFromText()));
			destination.setRightFromText(apply(source.getRightFromText(), destination.getRightFromText()));
			destination.setTopFromText(apply(source.getTopFromText(), destination.getTopFromText()));
			destination.setBottomFromText(apply(source.getBottomFromText(), destination.getBottomFromText()));
			// the anchors and specs only when the source states them: a w:tblpPr stating only
			// w:tblpX kept its inherited anchors in Word (until 17.2.0 they were nulled; the
			// 17.0.5 fix d5f067249 repaired isEmpty(CTTblPPr), not this)
			if (source.getVertAnchor() != null) destination.setVertAnchor(source.getVertAnchor());
			if (source.getHorzAnchor() != null) destination.setHorzAnchor(source.getHorzAnchor());
			if (source.getTblpXSpec() != null) destination.setTblpXSpec(source.getTblpXSpec());
			destination.setTblpX(apply(source.getTblpX(), destination.getTblpX()));
			if (source.getTblpYSpec() != null) destination.setTblpYSpec(source.getTblpYSpec());
			destination.setTblpY(apply(source.getTblpY(), destination.getTblpY()));		
		}
		return destination;
	}

	public static TblStyle apply(TblStyle source, TblStyle destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTTblPrBaseTblStyle();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static CTVerticalJc apply(CTVerticalJc source, CTVerticalJc destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTVerticalJc();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static TcMar apply(TcMar source, TcMar destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createTcMar();
			
			destination.setBottom(apply(source.getBottom(), destination.getBottom()));
			// each level's w:start over its w:left, w:end over its w:right, as Word reads them; the result held as
			// w:left and w:right, as Word saves it (CellMargins, round cr089-w2; @since 17.3.8)
			destination.setLeft(apply(CellMargins.left(source), CellMargins.left(destination)));
			destination.setStart(null);
			destination.setRight(apply(CellMargins.right(source), CellMargins.right(destination)));
			destination.setEnd(null);
			destination.setTop(apply(source.getTop(), destination.getTop()));
		}
		return destination;
	}

	public static TcBorders apply(TcBorders source, TcBorders destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createTcPrInnerTcBorders();
				
			destination.setBottom(apply(source.getBottom(), destination.getBottom()));
			destination.setLeft(apply(source.getLeft(), destination.getLeft()));
			destination.setRight(apply(source.getRight(), destination.getRight()));
			destination.setTop(apply(source.getTop(), destination.getTop()));
			destination.setInsideH(apply(source.getInsideH(), destination.getInsideH()));
			destination.setInsideV(apply(source.getInsideV(), destination.getInsideV()));
			destination.setTl2Br(apply(source.getTl2Br(), destination.getTl2Br()));
			destination.setTr2Bl(apply(source.getTr2Bl(), destination.getTr2Bl()));
		}
		return destination;
	}

	public static VMerge apply(VMerge source, VMerge destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createTcPrInnerVMerge();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static HMerge apply(HMerge source, HMerge destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createTcPrInnerHMerge();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static GridSpan apply(GridSpan source, GridSpan destination) {
		if (!isEmpty(source)) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createTcPrInnerGridSpan();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	public static TrPr apply(TrPr source, TrPr destination) {
	List<JAXBElement<?>> defsSource = null;
	List<JAXBElement<?>> defsDestination = null;
	JAXBElement<?> defsSourceElement = null;
		if (isEmpty(source))
			return destination;
		/* Until 17.2.0 a null or empty destination was returned untouched, so nothing was
		 * ever applied into a fresh TrPr - and a table style's w:trPr (its own, or a
		 * w:tblStylePr's, with the w:tblHeader that makes a first row repeat) never reached
		 * the effective style.  A copy is made into a new one as the other apply methods do. */
		if (destination == null) {
			destination = Context.getWmlObjectFactory().createTrPr();
		}
		defsSource = source.getCnfStyleOrDivIdOrGridBefore();
		defsDestination = destination.getCnfStyleOrDivIdOrGridBefore();

		for (int i=0; i<defsSource.size(); i++) {
			defsSourceElement = defsSource.get(i);
			// If there's an element with this name already, remove it
			for (int j=0; j<defsDestination.size(); j++) {
				if (defsSourceElement.getName().equals(defsDestination.get(j).getName())) {
					defsDestination.remove(j);
					break;
				}
			}
			// Now add the element
			defsDestination.add(XmlUtils.deepCopy(defsSourceElement));
		}
		
		return destination;
	}

	public static TblWidth apply(TblWidth source, TblWidth destination) {
		
		if ((source != null) && (!isEmpty(source.getW()))) {
			if (destination == null) 	
				destination = Context.getWmlObjectFactory().createTblWidth();
			
			destination.setW(source.getW());
			
			// If @w:type is omitted, then its value shall be assumed to be dxa (twentieths of a point)
			// http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/tblW_2.html
			destination.setType(source.getType());
			
		}
		return destination;
	}

	public static CTShortHexNumber apply(CTShortHexNumber source, CTShortHexNumber destination) {
		if ((source != null) && (!isEmpty(source.getVal()))) {
			if (destination == null)
				destination = Context.getWmlObjectFactory().createCTShortHexNumber();
			
			destination.setVal(source.getVal());
		}
		return destination;
	}

	/**
	 * Tbl, Tc borders; PBdr, and RPr border.
	 * http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/ST_Border.html
	 *  
	 * @param source
	 * @param destination
	 * @return
	 */
	private static STBorder apply(STBorder source, STBorder destination) {
		return (source == null  ? destination : source);
	}

	/**
	 * http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/ST_Shd.html
	 * 
	 * @param source
	 * @param destination
	 * @return
	 */
	public static STShd apply(STShd source, STShd destination) {
		return (source == null  ? destination : source);
	}
	
	/**
	 * http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/ST_TblOverlap.html
	 * 
	 * @param source
	 * @param destination
	 * @return
	 */
	public static STTblOverlap apply(STTblOverlap source, STTblOverlap destination) {
		return (source == null  ? destination : source);
	}

	public static STTblLayoutType apply(STTblLayoutType source, STTblLayoutType destination) {
		return (source == null ? destination : source);
	}

	public static UnderlineEnumeration apply(UnderlineEnumeration source, UnderlineEnumeration destination) {
		return (source == null  ? destination : source);
	}

	public static STTextEffect apply(STTextEffect source, STTextEffect destination) {
		return (source == null  ? destination : source);
	}

	public static STEm apply(STEm source, STEm destination) {
		return (source == null  ? destination : source);
	}

	public static STVerticalAlignRun apply(STVerticalAlignRun source, STVerticalAlignRun destination) {
		return (source == null  ? destination : source);
	}

	public static STVerticalJc apply(STVerticalJc source, STVerticalJc destination) {
		return (source == null  ? destination : source);
	}
	
	/** A copy of the source where it states one, else the inherited (17.2.0: was the source
	 *  object itself, so an effective rPr's w:b WAS the style's w:b, and a caller editing
	 *  the effective object edited the styles part). */
	public static BooleanDefaultTrue apply(BooleanDefaultTrue source, BooleanDefaultTrue destination) {
		return (source == null ? destination : XmlUtils.deepCopy(source));
	}

	public static Boolean apply(Boolean source, Boolean destination) {
		return (source == null ? destination : source);
	}

	// Need to honour eg <w:ind w:firstLine="0"/>
	protected static BigInteger apply(BigInteger source, BigInteger destination) {
		return (source == null  ? destination : source);
	}

//	protected static Integer apply(Integer source, Integer destination) {
//		return (source == null || source.intValue() == 0 ? destination : source);
//	}

	protected static String apply(String source, String destination) {
		return (source == null  ? destination : source);
	}
	
	/**
	 * Unset any property in destination which is in source
	 * @param source
	 * @param destination
	 * @since 11.5.12
	 */
	public static void unset(RPr source, RPr destination) {
		PropertyCatalogue.unset(PropertyCatalogue.RUN, source, destination);
	}

	/**
	 * Unset any property in destination which is in source
	 * @param source
	 * @param destination
	 * @since 11.5.12
	 */	
	public static void unset(PPrBase source, PPrBase destination) {
		PropertyCatalogue.unset(PropertyCatalogue.PARAGRAPH, source, destination);
	}

	/**
	 * The most levels of a w:basedOn chain, its root the first: Word follows a chain no deeper, and bases a style
	 * which would be a level deeper on the default style of its type instead ({@link BasedOnChains}, which has the
	 * rule as measured, and gives each style's effective base).  So a style's properties come from at most this
	 * many styles, itself among them (PropertyResolver.ancestry; the HTML export's classes).  The document
	 * defaults apply whatever the chain's length.
	 *
	 * @since 17.3.8 (33 before, counted from the style and not from the root, and reported as a cycle)
	 */
	public static final int BASED_ON_CHAIN_LIMIT = BasedOnChains.MAX_LEVEL;

	/**
	 * Whether a walk up a w:basedOn chain stops at styleId: if it is already in seen (a cycle: reported, and thrown
	 * as a CyclicStylesException where docx4j.openpackaging.exceptions.CyclicStylesException.throw is true), or if
	 * seen holds {@link #BASED_ON_CHAIN_LIMIT} styles already (not an error, nothing thrown: a walk of effective
	 * bases, {@link BasedOnChains}, is never that long; a walk of the raw w:basedOn values can be).
	 *
	 * @param seen the styles of the walk so far, from the one it started at
	 */
	public static boolean isCyclic(String styleId, List<String> seen, Logger logger) throws CyclicStylesException  {
		
		if (!seen.contains(styleId)
				&& seen.size() >= BASED_ON_CHAIN_LIMIT) {
			logger.info("w:basedOn chain longer than " + BASED_ON_CHAIN_LIMIT + " styles: " + styleId
					+ " and the styles it is based on are not applied to " + (seen.isEmpty() ? styleId : seen.get(0)));
			return true;
		}
		if (seen.contains(styleId)) {
			
			logger.warn("Cycle detected in style basedOn hierarchy for: " + styleId + " - stopping");
			
			// The caller should try to degrade gracefully, by using as much of the style hierarchy as possible.
			
			// Consider remediating the docx by correcting the style's basedOn value?
			
			if (logger.isDebugEnabled()) {
				for (String id: seen) {
					if (id.equals(styleId)) {
						logger.debug(id + " <--- cycle starts here");
					} else {
						logger.debug(id);
					}
		        }				
				logger.debug(styleId);
			}
			if (Docx4jProperties.getProperty("docx4j.openpackaging.exceptions.CyclicStylesException.throw", false) ) {
				throw new CyclicStylesException("Cycle detected in style basedOn hierarchy for: " + styleId);
			} else {
				return true;
			}
		} else {
			return false;
		}
	}	
	
	
}
