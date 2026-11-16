/*
 *  Copyright 2010, Plutext Pty Ltd.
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
package org.docx4j.model.images;

import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;

import org.docx4j.XmlUtils;
import org.docx4j.convert.out.common.AbstractWmlConversionContext;
import org.docx4j.jaxb.Context;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.vml.CTImageData;
import org.docx4j.vml.CTShape;
import org.docx4j.wml.CTObject;
import org.docx4j.wml.CTPictureBase;
import org.docx4j.wml.Pict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Node;
import org.w3c.dom.traversal.NodeIterator;

/**
 * Generate HTML/XSLFO from 
 * 
 * Originally from OpenXmlView project.
 * TODO - add Microsoft Public Licence
 * 
 * TODO - integrate with our other image handling stuff
 * 
 * Amended .. can generate HTML element, or XSL FO.
 *
 * E10 example:
 * 
				<w:pict>
					<v:shapetype id="_x0000_t75" coordsize="21600,21600" 
					o:spt="75" o:preferrelative="t" 
					path="m@4@5l@4@11@9@11@9@5xe" filled="f" stroked="f">
						<v:stroke joinstyle="miter" />
						<v:formulas>
							:
						</v:formulas>
						<v:path o:extrusionok="f" gradientshapeok="t" o:connecttype="rect" />
						<o:lock v:ext="edit" aspectratio="t" />
					</v:shapetype>
					<v:shape id="_x0000_i1025" type="#_x0000_t75" 
						style="width:428.25pt;height:321pt">
						<v:imagedata r:id="rId4" o:title="" />
					</v:shape>
				</w:pict>
 * 
 * 
 *
 */
public class WordXmlPictureE10 extends AbstractWordXmlPicture {

	protected static Logger log = LoggerFactory.getLogger(WordXmlPictureE10.class);

	/** The w:pict or w:object holding the VML picture.  w:object was added here in
	 *  17.1.0; both are CT_PictureBase, so the VML children are found the same way.
	 *  Word draws an embedded object (an equation, an embedded workbook, an OLE
	 *  icon) as the preview picture its v:imagedata points at. */
	CTPictureBase pict;

    private WordXmlPictureE10(WordprocessingMLPackage wmlPackage,
    		Object wpict) {

    	this.wmlPackage = wmlPackage;

    	if (wpict!=null) {

			if (wpict instanceof CTPictureBase) {
				// w:pict (Pict) or w:object (CTObject)
				this.pict = (CTPictureBase)wpict;
			} else if (wpict instanceof NodeIterator) {
				Node n = ((NodeIterator)wpict).nextNode();
				if (n != null) {
					// w:object and w:pict share a content model, but not a class:
					// unmarshal each as itself
					Class<? extends CTPictureBase> declaredType
							= "object".equals(n.getLocalName()) ? CTObject.class : Pict.class;
					Object jaxb = null;
					try {
						jaxb = XmlUtils.unmarshal(n, Context.jc, declaredType);
					} catch (JAXBException e1) {
						log.error(e1.getMessage(), e1);
					}
					try {
						this.pict = (CTPictureBase) jaxb;
					} catch (ClassCastException e) {
						log.error("Couldn't cast " + jaxb.getClass().getName()
								+ " to " + declaredType.getName() + "!");
					}
				}
			} else {
				log.error("Unexpected " + wpict.getClass().getName());
			}
    	}

    }

	/** The picture's VML element: a v:shape, or (17.3.7, CR-086 findings 14.3) a v:rect, v:roundrect, v:oval or any
	 *  other holding the v:imagedata */
	org.docx4j.vml.VmlShapeElements shape=null;

	private void findShape() {
		if (pict==null) return;
    	if (pict.getAnyAndAny()!=null) {
    		for (Object o : pict.getAnyAndAny() ) {
    			if (o instanceof JAXBElement ) {
    				JAXBElement jb = (JAXBElement)o;
    				if (jb.getDeclaredType().getName().equals("org.docx4j.vml.CTShapetype")) {
//    					shapeType = (CTShapetype)jb.getValue();
    				} else if (jb.getValue() instanceof org.docx4j.vml.VmlShapeElements
    						&& jb.getValue() instanceof org.docx4j.vml.VmlAllCoreAttributes
    						&& !(jb.getValue() instanceof org.docx4j.vml.CTGroup)
    						&& holdsImageData((org.docx4j.vml.VmlShapeElements)jb.getValue())) {
    					// the element holding the picture: a v:shape, or (17.3.7) a preset element (a
    					// Publisher-made v:rect, say), whose picture Word draws in its box and which until
    					// then was lost
    					shape = (org.docx4j.vml.VmlShapeElements)jb.getValue();
    					break;
    				} else if (jb.getValue() instanceof CTShape) {
    					if (shape == null) shape = (CTShape)jb.getValue(); // as before 17.3.7: the first v:shape
    				} else {
	    				log.info("Skipping " +
	    						XmlUtils.JAXBElementDebug((JAXBElement)o)
	    						);
    				}
    			} else {
    				log.error( o.getClass().getName() );
    			}
    		}
    	}
		
	}

	private static boolean holdsImageData(org.docx4j.vml.VmlShapeElements e) {
		if (e.getEGShapeElements()==null) return false;
		for (Object o : e.getEGShapeElements()) {
			if (XmlUtils.unwrap(o) instanceof CTImageData) return true;
		}
		return false;
	}

	CTImageData imageData = null;
	
	private void findImageData() {
		
    	if (shape.getEGShapeElements()==null) {
            if(log.isDebugEnabled()) {
                log.debug("Shape had no any: " + XmlUtils.marshaltoString(shape, true));
            }
    	} else {
    		for (Object o : shape.getEGShapeElements() ) {
    			
    			Object o2 = XmlUtils.unwrap(o);
    			if (o2 instanceof org.docx4j.vml.CTImageData) {
					imageData = (CTImageData)o2;
					break;
    			} else {
    				log.debug("Not the picture: " + o2.getClass().getName()); // v:stroke, v:fill, v:path...
    			}
    		}
    	}
		
	}
	
    private static WordXmlPictureE10 createWordXmlPictureFromE10(
    		WordprocessingMLPackage wmlPackage,
    		ConversionImageHandler imageHandler,
    		Object wpict,
    		Part sourcePart) {
    	return createWordXmlPictureFromE10(wmlPackage, imageHandler, wpict, sourcePart, false);
    }

    /** @param forXslFo true for the XSL-FO exporters: a Windows metafile picture is
     *  represented differently in FO than in HTML (CR-011).  @since 17.1.0 */
    private static WordXmlPictureE10 createWordXmlPictureFromE10(
    		WordprocessingMLPackage wmlPackage,
    		ConversionImageHandler imageHandler,
    		Object wpict,
    		Part sourcePart,
    		boolean forXslFo) {

    	WordXmlPictureE10 converter = new WordXmlPictureE10(wmlPackage, wpict);
    	converter.forXslFo = forXslFo;

//	  	<xsl:variable name="shape" select="./v:shape"/>
//	  	<xsl:variable name="imageData" select="./v:shape/v:imagedata"/>
    	
    	converter.findShape();    	
    	if (converter.shape==null) {
    		log.error("Couldn't find shape!");
    		return null;
    	}
    	converter.readStandardAttributes( converter.shape );
    	converter.readDimensions(converter.style);
    	
    	converter.findImageData();
    	if (converter.imageData==null) {
    		log.error("Couldn't find imageData!");
    		return null;
    	}
    	
//        String imgRelId = converter.imageData.getOtherAttributes().get(
//        		new QName("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id"));   
    	
    	converter.crop = PictureCrop.ofVml(converter.imageData.getCropleft(), converter.imageData.getCroptop(),
    			converter.imageData.getCropright(), converter.imageData.getCropbottom()); // CR-029
    	converter.recolour = PictureRecolour.ofVml(converter.imageData); // CR-084 phase 3

    	String imgRelId = converter.imageData.getId();
        if (imgRelId!=null && !imgRelId.equals("")) {
        	log.debug("Handling " + imgRelId);
        	converter.handleImageRel(imageHandler, imgRelId, sourcePart);
        	// what of the adjustments isn't drawn (CR-084): all of them where the image handler didn't apply them
        	if (!converter.isRecolourApplied() && !converter.recolour.isNone()) {
        		PictureEffects.report(PictureEffects.BLIP_RECOLOUR, "v:imagedata");
        	} else {
        		converter.recolour.report();
        	}
        } else {
        	log.error("No relId?!");
        }
        return converter;
    }  
    
    
    /** Extension function to create an <img> element
     * from "E1.0 images" //w:pict
     */
    public static DocumentFragment createHtmlImgE10(
    		AbstractWmlConversionContext context,
    		Object wpict) {
    	
    	return createHtmlImgE10(context, wpict, null);
    }

    /** Extension function to create an <img> element
     * from "E1.0 images" ie //w:pict
     * with a custom ID
     */
    public static DocumentFragment createHtmlImgE10(
    		AbstractWmlConversionContext context,
    		Object wpict, String id) {
    	
    	Part sourcePart = context.getCurrentPart();

    	WordXmlPictureE10 converter = createWordXmlPictureFromE10(context.getWmlPackage(),
        		 context.getImageHandler(),
        		 wpict, sourcePart);
    	
    	if (id!=null) {
    		converter.setID(id);
    	}
    	
    	return getHtmlDocumentFragment(converter);
    }
    
    /** Extension function to create an <img> element
     * from "E1.0 images"
     *  
     *      //w:pict
     * @param wmlPackage
     * @param imageDirPath
     * @param shape
     * @param imageData
     * @return
     */
    public static DocumentFragment createXslFoImgE10(
    		AbstractWmlConversionContext context,
    		NodeIterator wpict) {
    	

    	Part sourcePart = context.getCurrentPart();
    	
    	WordXmlPictureE10 converter = createWordXmlPictureFromE10(context.getWmlPackage(),
        		 context.getImageHandler(),
        		 wpict, sourcePart, true);
    	
    	//log.debug("imageDirPath: " + imageDirPath);
    	
    	if (converter==null) {
    		
    		log.error("WordXmlPictureE10 object was null!");
    		
            Document d = XmlUtils.getNewDocumentBuilder().newDocument();
	    	return d.createDocumentFragment();
			
    	} else {
    	
	        Document d = converter.createXslFoImageElement();
	
			DocumentFragment docfrag = d.createDocumentFragment();
			docfrag.appendChild(d.getDocumentElement());
	
			return docfrag;
    	}
    }
    
    
    /**
     * For XSLFOExporterNonXSLT
     * @since 3.0
     * 
     */
    public static DocumentFragment createXslFoImgE10(
    		AbstractWmlConversionContext context,
    		Object wpict) {
    	
    	Part sourcePart = context.getCurrentPart();
    	
    	WordXmlPictureE10 converter = createWordXmlPictureFromE10(
    			 context.getWmlPackage(),
        		 context.getImageHandler(),
        		 wpict, sourcePart, true);
    	
    	//log.debug("imageDirPath: " + imageDirPath);
    	
    	if (converter==null) {
    		
    		log.error("WordXmlPictureE10 object was null!");
    		
            Document d= XmlUtils.getNewDocumentBuilder().newDocument();
	    	return d.createDocumentFragment();
			
    	} else {
    	
	        Document d = converter.createXslFoImageElement();
	
			DocumentFragment docfrag = d.createDocumentFragment();
			docfrag.appendChild(d.getDocumentElement());
	
			return docfrag;
    	}
    }
    
    // -----------------------------------------------------------------
    

//    private byte[] data;
//    // / <summary>
//    // / The decoded data from the corresponding 'w:bindata'
//    /// node of the Word Document.
//    /// </summary>
//    /// <remarks>
//    /// This property is set by the conversion process.
//    /// </remarks>
//    /// <value>
//    /// </value>
//    /// <id guid="130108bf-d980-4753-b674-4d489acf485c" />
//    /// <owner alias="ROrleth" />
//    public byte[] getData() {
//		return this.data;
//	}
//
//	public void setData(byte[] value) {
//		this.data = value;
//	}
	
	
    private void readStandardAttributes(org.docx4j.vml.VmlShapeElements e) {
    	if (e instanceof CTShape) {
    		CTShape shape = (CTShape) e;
	        this.id = shape.getVmlId();
	        this.pType = shape.getType();
    	}
    	if (e instanceof org.docx4j.vml.VmlAllCoreAttributes) {
    		org.docx4j.vml.VmlAllCoreAttributes a = (org.docx4j.vml.VmlAllCoreAttributes) e;
	        this.alt = a.getAlt();
	        this.style = a.getStyle();
    	}
    }
    
    /** The VML properties an img in its line keeps (17.3.7, CR-086 findings 14.3) */
    private static final java.util.Set<String> HTML_STYLE = new java.util.HashSet<String>(
    		java.util.Arrays.asList("width", "height", "visibility"));

    /**
     * The shape's style as CSS for an img in its line: its width, height and visibility. HTML writes a VML picture in its
     * line, as it writes every drawing; until 17.3.7 the img took the whole of the VML style, so a positioned picture
     * ({@code position:absolute;margin-left:180pt;margin-top:252pt}) stood at those offsets from whatever box held it,
     * pictures on different pages piling up at one place, and its {@code mso-*} and {@code z-index} went with it.
     * @since 17.3.7
     */
    @Override
    protected String htmlStyle() {
    	String style = getStyle();
    	if (style == null) return null;
    	StringBuilder out = new StringBuilder();
    	for (String decl : style.split(";")) {
    		int colon = decl.indexOf(':');
    		if (colon <= 0) continue;
    		String name = decl.substring(0, colon).trim().toLowerCase(java.util.Locale.ROOT);
    		if (!HTML_STYLE.contains(name)) continue;
    		if (out.length() > 0) out.append(';');
    		out.append(name).append(':').append(decl.substring(colon + 1).trim());
    	}
    	return out.toString();
    }

    private void readDimensions(String style) {
        // E10: <v:shape style="width:428.25pt;height:321pt"
        // hmm, don't want a whole CSS parser just for this..
        // But if we did, it would be something like
		// CSSStyleDeclaration cssStyleDeclaration = = cssOMParser.parseStyleDeclaration(
		//			new org.w3c.css.sac.InputSource(new StringReader(styleVal)) );
    	
    	if (style==null) {
    		log.warn("can't read dimensions from null shape style");
       		return;
    	}
    	dimensions = new Dimensions();

        if (style.lastIndexOf("width")>=0) {
        	getStyleVal("width");
        }
        if (style.lastIndexOf("height")>=0) {
        	getStyleVal("height");
        }
    	
    }

    private void getStyleVal(String name) {
    	
    	// Assumptions: 1, the named attribute is present
    	//if (style.lastIndexOf(name)<0) return 0;
    	
    	// Assumptions: 2, the dimension is given in pt 
    	
        // E10: <v:shape style="width:428.25pt;height:321pt"
    	log.info("Looking for '" + name + "' in " + style);
    	//System.out.println("Looking for '" + name + "' in " + style);
    	// eg position:absolute;left:0;text-align:left;margin-left:320pt;
    	// margin-top:11.8pt;width:104.85pt;height:2in;z-index:251658240

    	int beginIndex = style.indexOf(name) + name.length()+1; // +1 for the ':'

//    	int oendIndex = style.indexOf("pt", beginIndex);
//    	String oval = style.substring(beginIndex, oendIndex);
//    	System.out.println("old:" + oval);
    	
    	if (beginIndex<0) {
    		// Not found
    		log.debug("No value for '" + name);
    		return;
    		// TODO
    	}
    	String val;
    	int endIndex = style.indexOf(";", beginIndex);
    	if (endIndex<0) {
    		// Last entry
    		val = style.substring(beginIndex);
    	} else {
    		val = style.substring(beginIndex, endIndex);
    	}
    	log.debug("val: " + val);
    	
    	String unit;
    	float f=0;
    	
    	if (val.endsWith("pt") ) {
    		f = Float.parseFloat(val.substring(0, val.length()-2));
    		unit="pt";
    		log.debug(f +"pt");    		
    	} else if (val.endsWith("in") ) {
    		f = Float.parseFloat(val.substring(0, val.length()-2));
    		unit="in";
    		log.debug(f + "in");    		

    	} else {
    		// Unknown units
    		unit="??";
    	}
    	//int endIndex = style.indexOf("pt", beginIndex);
    	
    	if (name.equals("height")) {
    		dimensions.height = f; // fractional: rounding a VML shape's height moved the lines below it (@since 17.1.0)
    		dimensions.heightUnit = unit;
    	} else if (name.equals("width")) {
    		dimensions.width = f;
    		dimensions.widthUnit = unit;
    	}
    	
    	// 72 points per inch
    	// so, assuming 72 dpi, there is 1 point per pixel
    	// so no further conversion is necessary
    	// All we need to do is set the units for XSL FO
    	// (HTML converts them to CSS pixels, 96 an inch, since 17.3.7: AbstractWordXmlPicture.cssPixels)
    	
    	
    }
    
//    WordXmlPictureE10() {}
//    
//	public static void main(String[] args) throws Exception {
//		
//		WordXmlPictureE10 p = new WordXmlPictureE10(); 
//		p.style = "position:absolute;left:0;text-align:left;margin-left:320pt;margin-top:11.8pt;width:104.85pt;height:2in;z-index:251658240";
//		p.readDimensions(p.style);
//	}    
	
	
}

