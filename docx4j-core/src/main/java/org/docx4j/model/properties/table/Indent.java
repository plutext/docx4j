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
package org.docx4j.model.properties.table;

import java.math.BigInteger;

import org.docx4j.UnitsOfMeasurement;
import org.docx4j.jaxb.Context;
import org.docx4j.model.properties.CssLength;
import org.docx4j.wml.TblPr;
import org.docx4j.wml.TblWidth;
import org.w3c.dom.Element;
import org.w3c.dom.css.CSSPrimitiveValue;
import org.w3c.dom.css.CSSValue;

public class Indent extends AbstractTableProperty {
	
	// Just handles left for the moment
	
	public final static String CSS_NAME = "margin-left";  // Use 'margin-left' instead of 'left' for CSS.
	// 'Left' pushes the box to the right, which results can result in a horizontal scroll bar in the web browser.
	
	public final static String FO_NAME  = "start-indent"; 
	
	/**
	 * @since 2.7.2
	 */	
	public String getCssName() {
		return CSS_NAME;
	}
	
	public Indent(TblWidth val) {
		this.setObject(val);
	}
	
	public Indent(CSSValue value) {	
		
		debug(CSS_NAME, value);
		
		CSSPrimitiveValue cssPrimitiveValue = (CSSPrimitiveValue)value;	
		// CR-102: every absolute unit exactly, em 12pt, ex 6pt, rem the document's default size
		Integer twip = CssLength.twips(cssPrimitiveValue, CSS_NAME);
		if (twip == null) {
			return; // nothing written (CR-102 D6); CssLength has warned
		}
		TblWidth tblWidth = Context.getWmlObjectFactory().createTblWidth();
		warnIfOutsideWordRange(CSS_NAME, value, twip, "twips", -32768, 32767, "w:tblInd/@w:w"); // CR-066 D5: int16
		tblWidth.setW(BigInteger.valueOf(twip) );		
		tblWidth.setType("dxa");		
		this.setObject(tblWidth);
		
	}

	@Override
	public String getCssProperty() {
		
		if (this.getObject() == null) return CSS_NULL; // a CSS unit docx4j doesn't read (CR-102 D6)
		BigInteger left = ((TblWidth)this.getObject()).getW();		
		if (left==null) {
			log.warn("FIXME");
			return CSS_NULL;
		} else {
			return "position: relative; " + composeCss(CSS_NAME, UnitsOfMeasurement.twipToBest(left.intValue()) );
		} 
		
	}
	

	@Override
	public void setXslFO(Element foElement) {

		if (this.getObject() == null) return; // a CSS unit docx4j doesn't read (CR-102 D6)
		BigInteger left = ((TblWidth)this.getObject()).getW();		
		if (left==null) {
			log.warn("FIXME");
		} else {
			// assume dxa, which is twips
			foElement.setAttribute(FO_NAME, UnitsOfMeasurement.twipToBest(left.intValue()) );
		} 		
	}

	@Override
	public void set(TblPr tblPr) {
		if (this.getObject() == null) return; // a CSS unit docx4j doesn't read: nothing written (CR-102 D6)
		tblPr.setTblInd( (TblWidth)this.getObject() );
	}
	
}
