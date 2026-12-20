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

import java.math.BigInteger;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.jaxb.Context;
import org.docx4j.model.properties.CssLength;
import org.docx4j.wml.PPr;
import org.docx4j.wml.PPrBase.Spacing;
import org.docx4j.wml.STLineSpacingRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.css.CSSPrimitiveValue;
import org.w3c.dom.css.CSSValue;

public class LineSpacing extends AbstractParagraphProperty {
	
	protected static Logger log = LoggerFactory.getLogger(LineSpacing.class);		
	
	public final static String CSS_NAME = "line-height"; //??  	
	public final static String FO_NAME  = "line-height"; 
	
	/**
	 * @since 2.7.2
	 */	
	public String getCssName() {
		return CSS_NAME;
	}	
	
	/*
	 *       <w:spacing w:line="276" />  // twips
	 */
	
	public LineSpacing(BigInteger val) {
		this.setObject(val);
	}
	
	/** w:lineRule: auto for a multiple, at-least for a length (CR-102); null from the WordprocessingML
	 *  constructor, which leaves the rule as it is */
	private STLineSpacingRule lineRule;

	/**
	 * @return the w:lineRule this writes: auto for a multiple, at-least for a length; null where it leaves the
	 * rule as it is
	 * @since 17.3.10
	 */
	public STLineSpacingRule getLineRule() {
		return lineRule;
	}

	/**
	 * CSS's line-height, as Word's own HTML import writes it (CR-102 phase 0): a % or a unitless number is a
	 * multiple of the line, 240 to 1, with w:lineRule auto; a length (every absolute unit, em and ex as 12pt and
	 * 6pt, rem as the document's default size) is a height in twips with w:lineRule at-least.  Any other unit
	 * writes nothing.
	 */
	public LineSpacing(CSSValue value) {	
		
		debug(CSS_NAME, value);
		
		CSSPrimitiveValue cssPrimitiveValue = (CSSPrimitiveValue)value;	
		short type = cssPrimitiveValue.getPrimitiveType();

		int twip;
		if (CSSPrimitiveValue.CSS_IDENT == type) {
			if (value.getCssText().equals("normal")) {
				// no need to set LineSpacing
				return;
			} else {
				log.error("TODO: handle value: " + value.getCssText());
				return;
			}
		} else if (CSSPrimitiveValue.CSS_PERCENTAGE == type) {
			twip = twipFromPercentage(CssLength.number(cssPrimitiveValue));
			lineRule = STLineSpacingRule.AUTO;
		} else if (CSSPrimitiveValue.CSS_NUMBER == type) {
			// CSS's unitless line-height: a multiple of the font size
			twip = Math.round(MAGIC_NUMBER * CssLength.number(cssPrimitiveValue));
			lineRule = STLineSpacingRule.AUTO;
		} else {
			Integer length = CssLength.twips(cssPrimitiveValue, CSS_NAME);
			if (length == null) {
				return; // nothing written; CssLength has warned (CR-102 D6)
			}
			twip = length;
			lineRule = STLineSpacingRule.AT_LEAST;
		}
		warnIfOutsideWordRange(CSS_NAME, value, twip, "twips", -32768, 32767, "w:spacing/@w:line"); // CR-066 D5: int16
		this.setObject(BigInteger.valueOf(twip) );
		
	}

	int MAGIC_NUMBER = 240;
	
	private int twipFromPercentage(float fVal) {		
		return Math.round(MAGIC_NUMBER*fVal/100);		
	}
	private int twipToPercentage(int val) {		
		return Math.round(100*val/MAGIC_NUMBER);		
	}
	
	/** The value as CSS: a height for a length (CR-102), else a percentage */
	private String cssValue() {
		int line = ((BigInteger)this.getObject()).intValue();
		if (lineRule == STLineSpacingRule.AT_LEAST || lineRule == STLineSpacingRule.EXACT) {
			return UnitsOfMeasurement.twipToBest(line);
		}
		return twipToPercentage(line) + "%";
	}

	@Override
	public String getCssProperty() {
		if (this.getObject() == null) return CSS_NULL;
		return composeCss(CSS_NAME, cssValue());
	}
	

	@Override
	public void setXslFO(Element foElement) {
		if (this.getObject() == null) return;
		foElement.setAttribute(FO_NAME, cssValue());
	}

	@Override
	public void set(PPr pPr) {
		if (this.getObject() == null) {
			return; // a unit docx4j doesn't read: nothing written (CR-102 D6)
		}
		if (pPr.getSpacing()==  null) {
			Spacing spacing = Context.getWmlObjectFactory().createPPrBaseSpacing();
			pPr.setSpacing(spacing);
		}
		pPr.getSpacing().setLine((BigInteger)this.getObject() );
		if (lineRule != null) {
			pPr.getSpacing().setLineRule(lineRule);
		}
	}
	
}
