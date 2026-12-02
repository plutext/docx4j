/*
 *  Copyright 2013-2016, Plutext Pty Ltd.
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
package org.docx4j.toc;

import java.util.ArrayList;
import java.util.List;

import org.docx4j.model.PropertyResolver;
import org.docx4j.model.styles.StyleUtil;
import org.docx4j.openpackaging.exceptions.CyclicStylesException;
import org.docx4j.wml.Style;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class StyleBasedOnHelper {
	
	private static Logger log = LoggerFactory.getLogger(StyleBasedOnHelper.class);				
	
	private PropertyResolver propertyResolver;
    private static final String HEADING_STYLE = "Heading";
	
	public StyleBasedOnHelper(PropertyResolver propertyResolver) {
		this.propertyResolver = propertyResolver;
	}
	
	private String normaliseHeadingName(String tocInstructionName) {
		
		/* In Word, if you create a style, you give it a w:name eg "my style 1";
		 * Word removes the spaces to create the styleID "mystyle1".
		 * 
		 * (Word can open a docx which has spaces in a styleID, but it removes
		 *  the spaces so they aren't present when saved)
		 * 
		 * Built-in headings are different, name "heading 1" is capitalized to Id "Heading1".
		 * Compare TOC \t "Heading 2,1,Heading 3,2"!
		 * 
		 * But "heading happy" or "heading 14" are unchanged; only "heading 1" to "heading 9"
		 * 
		 * Word's TOC options dialog shows style names (not IDs), but capitalizes H in heading.
		 * 
		 * TOC \t "my style 1,1,mystyle2,2"
		 */
		
		// TODO: does Word do similar weird stuff with eg DE language docx?
		
		if (!tocInstructionName.startsWith("Heading ") ) {
			return tocInstructionName;
			
			// Not sure what Word would do ingesting a docx with stylename hEADing 1 ?!
		}
		
		if (tocInstructionName.length()<8) {
			return tocInstructionName;			
		}
		
		String headingLevel = null;
		try{			
			headingLevel = tocInstructionName.substring(8);
//			log.debug("Parsing " + headingLevel);
            int level = Integer.parseInt(headingLevel);
            
            if (level >0 && level <=9) {
//    			log.debug("converted Heading to lower case");
            	return "heading " + level;
            }
			return tocInstructionName;			            
            
        } catch(NumberFormatException ex){
			log.info("Couldn't Parse " + headingLevel);
			return tocInstructionName;			        	
        }
		
	}

	public boolean isBasedOn(Style thisStyle, String baseStyleName ) throws CyclicStylesException {
		// wrapper that starts a fresh seen set for cycle detection
		List<String> seen = new ArrayList<String>();
		return isBasedOnInternal(thisStyle, baseStyleName, seen);
	}
	
	
	public boolean isBasedOnInternal(Style thisStyle, String baseStyleName, List<String> seen ) throws CyclicStylesException {
		
		String styleId = thisStyle.getStyleId();
		if (styleId==null) {
			log.error("Style with null styleId");
			return false;
		}
		
		
		
		// Detect cycles
		if (StyleUtil.isCyclic(styleId, seen, log)) {
			return false;
		}
		seen.add(styleId);
		
//		if (log.isDebugEnabled()) {
//			log.debug("Testing " + thisStyle.getName().getVal() + " against " + baseStyleName);
//		}
		
		if (thisStyle.getName().getVal().equals(
				normaliseHeadingName(baseStyleName))) {
			return true;
		}
		
        // the style it is in effect based on, as Word has the styles once loaded (a chain is followed 23 levels
        // from its root: PropertyResolver.getEffectiveBasedOn)
        String basedOn = propertyResolver.getEffectiveBasedOn(styleId);
        if (basedOn==null) {
        	if (thisStyle.getBasedOn()!=null && thisStyle.getBasedOn().getVal()!=null
        			&& propertyResolver.getStyle(thisStyle.getBasedOn().getVal())==null) {
        		log.error(thisStyle.getStyleId() + " is based on missing " + thisStyle.getBasedOn().getVal());
        	}
        	return false;
        } else {
        	return isBasedOnInternal(propertyResolver.getStyle(basedOn), baseStyleName, seen);
        }
		
	}

	/**
	 * returns heading level, or -1 if not based on a heading
	 * @param s
	 * @return
	 * @throws CyclicStylesException 
	 */
	public int getBasedOnHeading(Style s) throws CyclicStylesException {
		// wrapper that starts a fresh seen set for cycle detection
		List<String> seen = new ArrayList<String>();
		return getBasedOnHeadingInternal(s, seen);
	}
	
	/**
	 * returns heading level, or -1 if not based on a heading
	 * @param s
	 * @return
	 * @throws CyclicStylesException 
	 */
	public int getBasedOnHeadingInternal(Style s, List<String> seen ) throws CyclicStylesException {
		
		String styleId = s.getStyleId();
		if (styleId==null) {
			log.error("Style with null styleId");
			return -1;
		}
		
		// Detect cycles
		if (StyleUtil.isCyclic(styleId, seen, log)) {
			return -1;
		}
		seen.add(styleId);		
		
        int level = -1;
        if(s.getStyleId().startsWith(HEADING_STYLE)){
            level = getLvlFromHeadingStyle(s.getStyleId());
        } else if (s.getName()!=null
        		&& s.getName().getVal()!=null
        		&& s.getName().getVal().startsWith(HEADING_STYLE.toLowerCase()))
        {
        	// Contrary to the spec, http://webapp.docx4java.org/OnlineDemo/ecma376/WordML/TOC.html
        	// Word 2010 uses style name!
        	
            level = getLvlFromHeadingStyle(s.getName().getVal());
        }  
        
        if(level == -1){
            //Probably not built-in style starting with Heading
            // Maybe based on Heading
            // the style it is in effect based on, as Word has the styles once loaded
            String basedOn = propertyResolver.getEffectiveBasedOn(styleId);
            Style base = basedOn==null ? null : propertyResolver.getStyle(basedOn);
            if(base==null){
            	return -1;
            } else {
                return getBasedOnHeadingInternal(base, seen);
            }
        } else {
        	return level;
        }
		
		
	}
	
	
	
    private int getLvlFromHeadingStyle(String style){
    	// Note that this is done using the style ID, not its OutlineLevel,
    	// since Word does it purely on the name of the style!
        int level = -1;
        try {
            level = Integer.parseInt(style.substring(HEADING_STYLE.length(), style.length()).trim());
            if (level <1 || level >9) {
            	// there are only heading 1 to 9 in Word
            	level=-1;
            }
        } catch (NumberFormatException ex){
            //log.debug(style + " - what level is this? ");
        }
        

        return level;
    }
	
}
