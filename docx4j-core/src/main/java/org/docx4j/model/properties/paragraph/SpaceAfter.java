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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Element;
import org.w3c.dom.css.CSSPrimitiveValue;
import org.w3c.dom.css.CSSValue;

public class SpaceAfter extends AbstractParagraphProperty {
	
	protected static Logger log = LoggerFactory.getLogger(SpaceAfter.class);		
	
	public final static String CSS_NAME = "margin-bottom"; 
	public final static String FO_NAME  = "space-after"; 
	
	/**
	 * @since 2.7.2
	 */	
	public String getCssName() {
		return CSS_NAME;
	}
	
	
	/*
	 *       <w:spacing w:before="480" />  // twips
	 */
	
	public SpaceAfter(BigInteger val) {
		this.setObject(val);
	}
	
	public SpaceAfter(CSSValue value) {	
		
		debug(CSS_NAME, value);
		
		CSSPrimitiveValue cssPrimitiveValue = (CSSPrimitiveValue)value;	
		// CR-102: every absolute unit exactly, em 12pt, ex 6pt, rem the document's default size
		Integer twip = CssLength.twips(cssPrimitiveValue, CSS_NAME);
		if (twip == null) {
			return; // nothing written, so the style's spacing holds (CR-102 D6); CssLength has warned
		}
		warnIfOutsideWordRange(CSS_NAME, value, twip, "twips", 0, 65535, "w:spacing/@w:after"); // CR-066 D5: uint16
		this.setObject(BigInteger.valueOf(twip) );
		
	}

	@Override
	public String getCssProperty() {
		if (this.getObject() == null) return CSS_NULL;
		return  composeCss(CSS_NAME, UnitsOfMeasurement.twipToBest(
				((BigInteger)this.getObject()).intValue()) );		
	}
	

	@Override
	public void setXslFO(Element foElement) {
		if (this.getObject() == null) return;

		foElement.setAttribute(FO_NAME, UnitsOfMeasurement.twipToBest(
				((BigInteger)this.getObject()).intValue()) );		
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
		pPr.getSpacing().setAfter((BigInteger)this.getObject() );
	}
	
}
