
package org.opendope.conditions;

import java.util.List;
import java.util.Map;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlAttribute;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlSchemaType;
import jakarta.xml.bind.annotation.XmlType;
import jakarta.xml.bind.annotation.adapters.CollapsedStringAdapter;
import jakarta.xml.bind.annotation.adapters.XmlJavaTypeAdapter;

import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlPart;
import org.docx4j.openpackaging.parts.opendope.ConditionsPart;


/**
 * <p>Java class for anonymous complex type.
 * 
 * <p>The following schema fragment specifies the expected content contained within this class.
 * 
 * <pre>
 * &lt;complexType>
 *   &lt;complexContent>
 *     &lt;restriction base="{http://www.w3.org/2001/XMLSchema}anyType">
 *       &lt;attribute name="id" use="required" type="{http://www.w3.org/2001/XMLSchema}NCName" />
 *     &lt;/restriction>
 *   &lt;/complexContent>
 * &lt;/complexType>
 * </pre>
 * 
 * 
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "")
@XmlRootElement(name = "conditionref")
public class Conditionref implements Evaluable {

    @XmlAttribute(required = true)
    @XmlJavaTypeAdapter(CollapsedStringAdapter.class)
    @XmlSchemaType(name = "NCName")
    protected String id;

    /**
     * Gets the value of the id property.
     * 
     * @return
     *     possible object is
     *     {@link String }
     *     
     */
    public String getId() {
        return id;
    }

    /**
     * Sets the value of the id property.
     * 
     * @param value
     *     allowed object is
     *     {@link String }
     *     
     */
    public void setId(String value) {
        this.id = value;
    }

	/**
	 * The most conditionrefs followed one from another: a condition's ref to a condition whose content refers to
	 * a third, and so on.  A longer chain is refused with a
	 * {@link org.docx4j.openpackaging.exceptions.LimitExceededException}, by OpenDoPEHandler before it binds, and
	 * by {@link #evaluate}, {@link #listXPaths}, {@link #toString(Map, Map)} and {@link #repeat} themselves, each
	 * of which calls itself once per ref along the chain (so a cycle is refused by them too, as a chain without
	 * end).
	 *
	 * @since 17.3.8
	 */
	public static final int MAX_CHAIN = 64;

	/** How many conditionrefs deep this thread's walk is */
	private static final ThreadLocal<int[]> CHAIN = new ThreadLocal<int[]>() {
		@Override
		protected int[] initialValue() {
			return new int[1];
		}
	};

	/** Steps into this ref: the condition it names.  The caller steps out with {@link #left()} in a finally. */
	private Condition entered(Map<String, Condition> conditionsMap) {
		//Condition particle = ConditionsPart.getConditionById(conditions, id);
		Condition particle = conditionsMap.get(id);
		if (particle == null) {
			throw new org.docx4j.model.datastorage.InputIntegrityException(
					"OpenDoPE conditionref points to missing condition '" + id + "'.");
		}
		int[] depth = CHAIN.get();
		if (depth[0] >= MAX_CHAIN) {
			throw new org.docx4j.openpackaging.exceptions.LimitExceededException(
					"the chain of OpenDoPE conditionrefs at the ref to condition '" + id + "'", MAX_CHAIN);
		}
		depth[0]++;
		return particle;
	}

	private static void left() {
		CHAIN.get()[0]--;
	}

	public boolean evaluate(WordprocessingMLPackage pkg,
			Map<String, CustomXmlPart> customXmlDataStorageParts,
			Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		Condition particle = entered(conditionsMap);
		try {
			return particle.evaluate(pkg, customXmlDataStorageParts, conditionsMap, xpathsMap);
		} finally {
			left();
		}
    }

	public void listXPaths( List<org.opendope.xpaths.Xpaths.Xpath> theList,
			Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		Condition particle = entered(conditionsMap);
		try {
			particle.listXPaths(theList, conditionsMap, xpathsMap);
		} finally {
			left();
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
		
		if (conditionIdMap==null) return;
		
		String newId = conditionIdMap.get(getId());
		if (newId!=null) {
			setId(newId);
		}
	}
	
	
	public String toString(Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap) {

		Condition particle = entered(conditionsMap);
		try {
			return particle.toString(conditionsMap, xpathsMap);
		} finally {
			left();
		}
	}

	public Condition repeat(String xpathBase,
			int index,
			Map<String, Condition> conditionsMap,
			Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap)	{

		Condition particle = entered(conditionsMap);
		try {
			Condition newCondition = particle.repeat(xpathBase, index, conditionsMap, xpathsMap);
			this.id = newCondition.getId();
		} finally {
			left();
		}
    	return null;
	}

}
