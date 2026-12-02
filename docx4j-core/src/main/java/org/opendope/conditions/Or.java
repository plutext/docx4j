
package org.opendope.conditions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElementRef;
import jakarta.xml.bind.annotation.XmlElementRefs;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlPart;


/**
 * <p>Java class for anonymous complex type.
 * 
 * <p>The following schema fragment specifies the expected content contained within this class.
 * 
 * <pre>
 * &lt;complexType>
 *   &lt;complexContent>
 *     &lt;restriction base="{http://www.w3.org/2001/XMLSchema}anyType">
 *       &lt;sequence>
 *         &lt;choice maxOccurs="unbounded">
 *           &lt;element ref="{http://opendope.org/conditions}xpathref" minOccurs="0"/>
 *           &lt;element ref="{http://opendope.org/conditions}and" minOccurs="0"/>
 *           &lt;element ref="{http://opendope.org/conditions}or" minOccurs="0"/>
 *           &lt;element ref="{http://opendope.org/conditions}not" minOccurs="0"/>
 *           &lt;element ref="{http://opendope.org/conditions}conditionref" minOccurs="0"/>
 *           &lt;element ref="{http://opendope.org/conditions}true" minOccurs="0"/>
 *           &lt;element ref="{http://opendope.org/conditions}false" minOccurs="0"/>
 *         &lt;/choice>
 *       &lt;/sequence>
 *     &lt;/restriction>
 *   &lt;/complexContent>
 * &lt;/complexType>
 * </pre>
 * 
 * 
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "", propOrder = {
    "xpathrefOrAndOrOr"
})
@XmlRootElement(name = "or")
public class Or implements Evaluable {

    @XmlElementRefs({
        @XmlElementRef(name = "and", namespace = "http://opendope.org/conditions", type = And.class),
        @XmlElementRef(name = "xpathref", namespace = "http://opendope.org/conditions", type = Xpathref.class),
        @XmlElementRef(name = "not", namespace = "http://opendope.org/conditions", type = Not.class),
        @XmlElementRef(name = "or", namespace = "http://opendope.org/conditions", type = Or.class),
        @XmlElementRef(name = "conditionref", namespace = "http://opendope.org/conditions", type = Conditionref.class)
    })
    protected List<Evaluable> xpathrefOrAndOrOr;

    /**
     * Gets the value of the xpathrefOrAndOrOr property.
     * 
     * <p>
     * This accessor method returns a reference to the live list,
     * not a snapshot. Therefore any modification you make to the
     * returned list will be present inside the JAXB object.
     * This is why there is not a <CODE>set</CODE> method for the xpathrefOrAndOrOr property.
     * 
     * <p>
     * For example, to add a new item, do as follows:
     * <pre>
     *    getXpathrefOrAndOrOr().add(newItem);
     * </pre>
     * 
     * 
     * <p>
     * Objects of the following type(s) are allowed in the list
     * {@link And }
     * {@link Xpathref }
     * {@link JAXBElement }{@code <}{@link Object }{@code >}
     * {@link Not }
     * {@link Or }
     * {@link JAXBElement }{@code <}{@link Object }{@code >}
     * {@link Conditionref }
     * 
     * 
     */
    public List<Evaluable> getXpathrefOrAndOrOr() {
        if (xpathrefOrAndOrOr == null) {
            xpathrefOrAndOrOr = new ArrayList<Evaluable>();
        }
        return this.xpathrefOrAndOrOr;
    }
    
	/**
	 * What it holds, or the named error where it holds nothing (an empty or has no answer; until 17.3.8, a
	 * NullPointerException).  @since 17.3.8
	 */
	private List<Evaluable> content() {
		if (xpathrefOrAndOrOr == null || xpathrefOrAndOrOr.isEmpty()) {
			throw new org.docx4j.model.datastorage.InputIntegrityException(NO_CONTENT);
		}
		return xpathrefOrAndOrOr;
	}

	/** What an empty or says of itself.  @since 17.3.8 */
	public static final String NO_CONTENT = "An OpenDoPE condition has an 'or' with no content: it must hold "
			+ "at least one xpathref, conditionref, and, or or not";

	public boolean evaluate(WordprocessingMLPackage pkg, 
			Map<String, CustomXmlPart> customXmlDataStorageParts,
			Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {
    	
    	for (Evaluable particle : content()) {
    		
        	boolean result = particle.evaluate(pkg, customXmlDataStorageParts, conditionsMap, xpathsMap);
        	if (result==true) {
        		return true;
        	}    		
    	}
    	return false;
    }
    
	public void listXPaths( List<org.opendope.xpaths.Xpaths.Xpath> theList, 
			Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {
		
    	for (Evaluable particle : content()) {
    		particle.listXPaths(theList, conditionsMap, xpathsMap);
    	}
		
	}
	
	/**
	 * Map the IDs used in this condition to new values; useful for merging ConditionParts.
	 * 
	 * @param xpathIdMap
	 * @param conditionIdMap
	 * @since 3.0.0
	 */
	public void mapIds(Map<String, String> xpathIdMap, Map<String, String> conditionIdMap) {
    	for (Evaluable particle : getXpathrefOrAndOrOr()) {
    		particle.mapIds(xpathIdMap, conditionIdMap);
    	}
	}
	

	public String toString(Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {
		
		StringBuilder sb = new StringBuilder();
		
		int i = 0;
		int total = content().size();
    	for (Evaluable particle : content()) {
    		sb.append(particle.toString(conditionsMap, xpathsMap));
    		i++;
    		if (i<total) {
    			sb.append(" or ");
    		}
    	}
		
		return "(" + sb.toString() + ")";
	}
	
	public Condition repeat(String xpathBase,
			int index,
			Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap)	{

    	for (Evaluable particle : content()) {
    		particle.repeat(xpathBase, index, conditionsMap, xpathsMap);
    	}
		return null;
	}	
	
}
