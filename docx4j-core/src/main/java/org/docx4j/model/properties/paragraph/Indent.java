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
package org.docx4j.model.properties.paragraph;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.properties.CssLength;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.Ind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.css.CSSPrimitiveValue;
import org.w3c.dom.css.CSSValue;

import java.math.BigInteger;

public class Indent extends AbstractParagraphProperty {
	
	protected static Logger log = LoggerFactory.getLogger(Indent.class);		
		
	public final static String CSS_NAME = "margin-left";  // Use 'margin-left' instead of 'left' for CSS.
	// 'Left' pushes the box to the right, which results can result in a horizontal scroll bar in the web browser.
	/**
	 * @since 2.7.2
	 */
	public String getCssName() {
		return CSS_NAME;
	}

	/** w:ind/@w:right (or @w:end); the right hand side was ignored until 17.0.5, so a
	 *  paragraph indented from both sides was laid out at the full column width. */
	public final static String CSS_NAME_RIGHT = "margin-right";

	public final static String FO_NAME  = "start-indent";
	public final static String FO_NAME_END  = "end-indent";
	public final static String FO_NAME_TEXT_INDENT  = "text-indent";

	/** The end (right) indent in twips: w:right, else w:end; null when neither is set. */
	private BigInteger getEndIndent() {
		Ind ind = (Ind)this.getObject();
		return ind.getRight()!=null ? ind.getRight() : ind.getEnd();
	}

	
	public Indent(Ind val) {
		this.setObject(val);
	}

	/**
	 * Compose an effective indent value.
	 * 
	 * @param pPrDirectIndent
	 * @param numberingIndent
	 */
	public Indent(Ind pPrDirectIndent, Ind numberingIndent) {
		
		Ind val=Context.getWmlObjectFactory().createPPrBaseInd();
		if (pPrDirectIndent!=null) {
			StyleUtil.apply(pPrDirectIndent, val);
		}
		if (numberingIndent!=null) {
			// Use anything not specifically set already
			
			if (val.getHanging()==null 
					&& val.getFirstLine()==null // since these are mutually exclusive
					&& numberingIndent.getHanging()!=null) {
				val.setHanging(numberingIndent.getHanging());
			}
			if (val.getFirstLine()==null 
					&& numberingIndent.getFirstLine()!=null) {
				val.setFirstLine(numberingIndent.getFirstLine());
			}
			
			if (val.getLeft()==null 
					&& numberingIndent.getLeft()!=null) {
				val.setLeft(numberingIndent.getLeft());
			}
		}
		
		this.setObject(val);
		
	}
	
	/**
	 * CSS's margin-left: w:ind/@w:left, in twips (CR-102: every absolute unit exactly, em 12pt, ex 6pt, rem the
	 * document's default size).  A unit docx4j doesn't read writes nothing, so the style's indent holds.
	 */
	public Indent(CSSValue value) {	
		
		debug(CSS_NAME, value);
		
		CSSPrimitiveValue cssPrimitiveValue = (CSSPrimitiveValue)value;	
		Integer twip = CssLength.twips(cssPrimitiveValue, CSS_NAME);
		if (twip == null) {
			return; // nothing written (CR-102 D6); CssLength has warned
		}
		Ind ind = Context.getWmlObjectFactory().createPPrBaseInd();
		warnIfOutsideWordRange(CSS_NAME, value, twip, "twips", -32768, 32767, "w:ind/@w:left"); // CR-066 D5: int16
		ind.setLeft(BigInteger.valueOf(twip) );		
		this.setObject(ind);
	}
	
	/**
	 * A CSS length in twips, as the {@link #Indent(CSSValue)} reads it (CR-102); 0, after a WARN, for a unit
	 * docx4j doesn't read.  ImportXHTML sums paddings with it.
	 */
	public static int getTwip(CSSPrimitiveValue cssPrimitiveValue) {
		Integer twip = CssLength.twips(cssPrimitiveValue, CSS_NAME);
		return twip == null ? 0 : twip;
	}

	@Override
	public String getCssProperty() {
		
		// Note regarding numbering case; handling of tab after the number:-
		// We get this right in the PDF case, via setXslFOListBlock below.
		// We don't attempt to get the tab right in the HTML case,
		// since without some research, I don't know what markup would be required.
		
		if (this.getObject() == null) return CSS_NULL; // a CSS unit docx4j doesn't read (CR-102 D6)
		String prop = "position: relative; ";
		
		BigInteger left = ((Ind)this.getObject()).getLeft();
		if (left!=null) {
			prop  = prop  + composeCss(CSS_NAME, UnitsOfMeasurement.twipToBest(left.intValue()) );
		}

		BigInteger right = getEndIndent();
		if (right!=null) {
			prop  = prop  + composeCss(CSS_NAME_RIGHT, UnitsOfMeasurement.twipToBest(right.intValue()) );
		}

		// SPEC: The firstLine and hanging attributes are mutually exclusive, if both are specified, then
		// the firstLine value is ignored.		
		BigInteger firstline = ((Ind)this.getObject()).getFirstLine();		
		BigInteger hanging = ((Ind)this.getObject()).getHanging();		
		if (hanging!=null) {
			prop  = prop  + composeCss("text-indent", "-" + UnitsOfMeasurement.twipToBest(hanging.intValue()) );
		} 
		else if (firstline!=null) {
			prop  = prop  + composeCss("text-indent", UnitsOfMeasurement.twipToBest(firstline.intValue()) );
		} 

		
		if (left==null && right==null && firstline == null && hanging==null){
            if(log.isDebugEnabled()) {
                log.debug("What to do with " + XmlUtils.marshaltoString(this.getObject(), true, true));
            }
			prop =  CSS_NULL;
		} 
		return prop;
	}
	

	@Override
	public void setXslFO(Element foElement) {

		// <w:ind w:left="360" w:hanging="360"/>
		
		if (this.getObject() == null) return; // a CSS unit docx4j doesn't read (CR-102 D6)
		boolean updated = false;
		BigInteger left = ((Ind)this.getObject()).getLeft();
		if (left !=null) {
			foElement.setAttribute(FO_NAME, UnitsOfMeasurement.twipToBest(left.intValue()) );
			updated = true;
		}
		BigInteger right = getEndIndent();
		if (right !=null) {
			foElement.setAttribute(FO_NAME_END, UnitsOfMeasurement.twipToBest(right.intValue()) );
			updated = true;
		}
		BigInteger firstLine = ((Ind)this.getObject()).getFirstLine();
		BigInteger hanging = ((Ind)this.getObject()).getHanging();
		// SPEC: The firstLine and hanging attributes are mutually exclusive, if both are specified, then
		// the firstLine value is ignored.
		if (hanging != null) {
			foElement.setAttribute(FO_NAME_TEXT_INDENT, UnitsOfMeasurement.twipToBest(-hanging.intValue()) );
		} else if (firstLine != null) {
			foElement.setAttribute(FO_NAME_TEXT_INDENT, UnitsOfMeasurement.twipToBest(firstLine.intValue()) );
			updated = true;
		}
		
		if (!updated) {
			log.warn("Only left/first-line indentation is handled at present");
		}

	}
	
	public boolean isHanging() {
		
		return ((Ind)this.getObject()).getHanging()!=null;
	}
	
	public int getNumberPosition() {

		boolean updated = false;
		BigInteger left = ((Ind)this.getObject()).getLeft();
		int leftInt = 0;
		if (left!=null) {
			leftInt = left.intValue();
		}
		
		BigInteger firstLine = ((Ind)this.getObject()).getFirstLine();
		BigInteger hanging = ((Ind)this.getObject()).getHanging();
		
		// SPEC: The firstLine and hanging attributes are mutually exclusive, if both are specified, then
		// the firstLine value is ignored.
		if (hanging != null) {
			// <w:ind w:left="360" w:hanging="360"/>
			
			int hangingInt = hanging.intValue();
			
			return ( leftInt-hangingInt) ;

		} else { 
			
			int firstLineInt = 0;
			if (firstLine != null) {
				firstLineInt = firstLine.intValue();
			}
			return (leftInt + firstLineInt );
		} 
	}
	

	public void setXslFOListBlock(Element foElement, int pdbs) {
		// NB the calculations in this method are correct and tested
		// (at least for positive left values).
		// So if there are problems with indentation, they are more 
		// likely to be somewhere else, eg in how the Ind value
		// is being derived.

		// The pdbs value only affects the firstLine case.
		// It is not used in the hanging case.
				
		boolean updated = false;
		BigInteger left = ((Ind)this.getObject()).getLeft();
		int leftInt = 0;
		if (left!=null) {
			leftInt = left.intValue();
		}
		
		BigInteger firstLine = ((Ind)this.getObject()).getFirstLine();
		BigInteger hanging = ((Ind)this.getObject()).getHanging();

		BigInteger right = getEndIndent();
		if (right != null) {
			foElement.setAttribute(FO_NAME_END, UnitsOfMeasurement.twipToBest(right.intValue()) );
		}

		// SPEC: The firstLine and hanging attributes are mutually exclusive, if both are specified, then
		// the firstLine value is ignored.
		if (hanging != null) {

			int hangingInt = hanging.intValue();

			// start = left - hanging
			foElement.setAttribute(FO_NAME, UnitsOfMeasurement.twipToBest( leftInt-hangingInt) );

			/* pdbs = hanging, unless the caller measured the label as wider than the
			 * hanging indent: Word keeps the label's natural width and sends the text to
			 * the first tab stop past it rather than overprinting.  Measured on a
			 * document whose paragraphs are <w:ind w:left="40" w:hanging="6"/> with a
			 * <w:tab w:val="left" w:pos="358"/> and a "(%1)" label: Word draws "(" at
			 * x=56.66 and the text's "M" at 72.98 - the 358tw stop - where our 0.3pt
			 * label column gave "(M2i)tverpachtet".  A caller which has not measured
			 * passes -1.  @since 17.1.0 */
			int labelGap = pdbs > hangingInt ? pdbs : hangingInt;
			foElement.setAttribute("provisional-distance-between-starts",  UnitsOfMeasurement.twipToBest(labelGap));

			// text is always 0
			foElement.setAttribute(FO_NAME_TEXT_INDENT, UnitsOfMeasurement.twipToBest(0) );

		} else { 			
			
			int firstLineInt = 0;
			if (firstLine != null) {
				firstLineInt = firstLine.intValue();
			}
			
			foElement.setAttribute("provisional-distance-between-starts",  UnitsOfMeasurement.twipToBest(pdbs));
			log.debug("Using pdbs " + pdbs + "=" + UnitsOfMeasurement.twipToBest(pdbs));
			
			// start = left - pdbs
			foElement.setAttribute(FO_NAME, UnitsOfMeasurement.twipToBest( leftInt-pdbs) );	
			
			// text 
			foElement.setAttribute(FO_NAME_TEXT_INDENT, UnitsOfMeasurement.twipToBest( firstLineInt + pdbs ) );
						
		} 
		
		updated = true;
			
    
		if (!updated) {
			log.warn("Only left/first-line indentation is handled at present");
		}

	}
	
	@Override
	public void set(PPr pPr) {
		if (this.getObject() == null) {
			return; // a unit docx4j doesn't read: nothing written (CR-102 D6)
		}
		pPr.setInd( (Ind)this.getObject() );
	}
	
}
