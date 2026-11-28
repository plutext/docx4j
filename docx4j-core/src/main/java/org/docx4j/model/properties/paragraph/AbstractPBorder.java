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
import org.docx4j.model.properties.BorderLines;
import org.docx4j.wml.CTBorder;
import org.docx4j.wml.PPr;
import org.docx4j.wml.STBorder;
import org.w3c.dom.Element;
import org.w3c.dom.css.CSSValue;

public abstract class AbstractPBorder extends AbstractParagraphProperty {
	
	public String CSS_NAME_BASE;  
	public String CSS_NAME__STYLE; 
	public String CSS_NAME__WIDTH; 
	public String CSS_NAME__COLOR;
	
	// FO names are the same as the CSS ones.
	//public final static String FO_NAME  = "TODO"; 
	
	
	public AbstractPBorder(CTBorder val, String css_name) {
		init(css_name);
		this.setObject(val);
	}
	
	private void init(String css_name) {
		CSS_NAME_BASE = css_name;
		CSS_NAME__STYLE = CSS_NAME_BASE + "-style";
		CSS_NAME__WIDTH = CSS_NAME_BASE + "-width";
		CSS_NAME__COLOR = CSS_NAME_BASE + "-color";
		PADDING_NAME = "padding-" + CSS_NAME_BASE.substring(CSS_NAME_BASE.indexOf('-') + 1);
	}

	/** padding-top/-bottom/-left/-right: w:space, the gap Word leaves between the
	 *  text and a paragraph border (points).  Measured (CR-001, Title style: 4pt
	 *  space, 1pt border: the next paragraph starts 5pt lower).  @since 17.0.5 */
	protected String PADDING_NAME;

	private String paddingPt(CTBorder border) {
		if (border.getSpace()==null || border.getSpace().signum()<=0) return null;
		return border.getSpace().toString() + "pt";
	}
	
	public AbstractPBorder(CSSValue value, String css_name) {	
		init(css_name);
		
		// TODO
//		if (value.getCssText().toLowerCase().equals("bold")) {
//			this.setObject( Context.getWmlObjectFactory().createBooleanDefaultTrue()  );
//		} else {
//			BooleanDefaultTrue bdt = Context.getWmlObjectFactory().createBooleanDefaultTrue();
//			bdt.setVal(Boolean.FALSE);
//		}
	}

	@Override
	public String getCssProperty() {
		
		// <w:left w:val="single" w:sz="4" 
		//         w:space="0" w:color="000000" w:themeColor="text1"/>
		CTBorder border = (CTBorder)getObject();
		
		if (border==null) return "";
		
		String val = "";
		if (border.getVal()!=null) {
			val = composeCss(CSS_NAME__STYLE, style(border.getVal()));
		} 

		String sz = "";
		if (border.getSz()!=null) {
			// a border of several lines is as wide as all of them (BorderLines, 17.3.8)
			float mm = (float) (BorderLines.widthPt(border.getVal(), border.getSz().intValue()) / 72 / 0.0394);
			if (mm<0.262) {
				// At 96dpi, that's 1 pixel. Anything less WebKit won't display
				sz = composeCss(CSS_NAME__WIDTH, "1px" );
			} else {
				sz = composeCss(CSS_NAME__WIDTH,
						UnitsOfMeasurement.format2DP.format(mm) + "mm" );
			}
		} 
		
		String color = "";
		String themed = themedColour(border);
		// IE8 needs color to be specified.  Other browsers don't care.
		if (themed!=null) {
			color = composeCss(CSS_NAME__COLOR, themed);
		} else if (border.getColor()!=null) {
			color = composeCss(CSS_NAME__COLOR, borderColour(border.getColor()));
		}
		
		String padding = paddingPt(border)==null ? "" : composeCss(PADDING_NAME, paddingPt(border));
		return val + sz + color + padding; 
	}

	public float eighthsToMM(int eighths ) {
		// 72 points per inch
		float inches = eighths/(8*72.00f);
		return inches/0.0394f;
	}

		

	@Override
	public void setXslFO(Element foElement) {
		
		CTBorder border = (CTBorder)getObject();
		
		if (border==null) return;
		
		if (border.getVal()!=null) {
			foElement.setAttribute(CSS_NAME__STYLE, style(border.getVal()));
		} 

		if (border.getSz()!=null) {
			// a single line on Word's 1/300 inch grid; a border of several lines as wide as all of them (17.3.8)
			foElement.setAttribute(CSS_NAME__WIDTH, UnitsOfMeasurement.format2DP.format(
					BorderLines.foWidthPt(border.getVal(), border.getSz().intValue())) + "pt");
		}

		String themed = themedColour(border);
		if (themed!=null) {
			foElement.setAttribute(CSS_NAME__COLOR, themed);
		} else if (border.getColor()!=null) {
			foElement.setAttribute(CSS_NAME__COLOR, borderColour(border.getColor()));
		}
		
		if (paddingPt(border)!=null) {
			foElement.setAttribute(PADDING_NAME, paddingPt(border));
		}
	}

	/** The FO and CSS border-style drawing this line style most nearly ({@link BorderLines#style}), solid where
	 *  neither has one. */
	static String style(STBorder stBorder) {
		String style = BorderLines.style(stBorder);
		if (style == null) {
			log.warn("Falling back to solid for border " + stBorder);
			style = "solid";
		}
		return style;
	}

	public abstract void set(PPr pPr);
	
}
