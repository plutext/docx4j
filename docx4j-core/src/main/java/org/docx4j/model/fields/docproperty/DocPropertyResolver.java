package org.docx4j.model.fields.docproperty;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

import javax.xml.datatype.XMLGregorianCalendar;

import jakarta.xml.bind.JAXBElement;

import org.docx4j.XmlUtils;
import org.docx4j.docProps.core.dc.elements.SimpleLiteral;
import org.docx4j.jaxb.Context;
import org.docx4j.model.fields.FieldFormattingException;
import org.docx4j.model.fields.FieldValueException;
import org.docx4j.model.fields.PropertyAbsentException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.DocPropsCustomPart;

public class DocPropertyResolver {
	
	private static Logger log = LoggerFactory.getLogger(DocPropertyResolver.class);		
	

	/* Needs access to the following parts:
		- core props
		- custom props
		- extended props
		
		But not CoverPageProps (if available), since those are
		accessible via content control data binding, but not
		DOCPROPERTY field (at least via Word 2010 UI).

		Notes:
		
			 DOCPROPERTY  Pages  \* MERGEFORMAT 
			--> 54
			 DOCPROPERTY  PAGES / NUMPAGES  \* MERGEFORMAT 
			!-> NOT FOUND! 
	
	
	*/	
	
	private DocPropsCustomPart docPropsCustomPart;	
	private org.docx4j.docProps.core.CoreProperties coreProperties;
	private org.docx4j.docProps.extended.Properties extendedProperties;
	
	// matched whole, so a custom property whose name is part of one of these (Page, Time) is still found
	private final static Set<String> BUILT_IN_FIELDS_CORE = new HashSet<String>(Arrays.asList(
			"Author", "Comments", "CreateTime", "Keywords", "LastPrinted", "LastSavedBy", "LastSavedTime", "RevisionNumber", "Subject",
			"Title")); // Keywords since 17.3.5 (#277)

	/** Word's result for a name it doesn't find, with a custom properties part or without one. */
	private final static String UNKNOWN_PROPERTY = "Error! Unknown document property name.";

	/**
	 * What Word gives DOCPROPERTY for a built-in property with no value, its part gone or holding nothing alike (the round
	 * absent-properties, CR-067 section 16). The rest are Word's own, whatever the file says: the clock (CreateTime), the
	 * document's counts, Template, NameofApplication, Security. They keep the cached result.
	 */
	private final static Map<String, String> WITHOUT_A_VALUE = new HashMap<String, String>();
	static {
		for (String name : Arrays.asList("Title", "Subject", "Author", "Keywords", "Comments", "LastSavedBy")) WITHOUT_A_VALUE.put(name, UNKNOWN_PROPERTY);
		for (String name : Arrays.asList("Company", "Manager", "HyperlinkBase", "LastSavedTime", "LastPrinted")) WITHOUT_A_VALUE.put(name, "");
		WITHOUT_A_VALUE.put("RevisionNumber", "1");
		WITHOUT_A_VALUE.put("TotalEditingTime", "0");
	}

	/** Word's built-in names docx4j reads no value for and hasn't measured: not an unknown name, so they keep the cached result. */
	private final static Set<String> BUILT_IN_NOT_MEASURED = new HashSet<String>(Arrays.asList("Category", "Format", "HiddenSlides", "MMClips", "Notes", "Slides"));

	private final static Set<String> BUILT_IN_FIELDS_EXTENDED = new HashSet<String>(Arrays.asList(
			"Characters", "CharactersWithSpaces", "Company", "HyperlinkBase", "Lines", "Manager", "NameofApplication", "Pages", "Paragraphs",
			"Security", "Template", "TotalEditingTime", "Words"));

	private final static Set<String> BUILT_IN_FIELDS_UNSUPPORTED = new HashSet<String>(Arrays.asList("Bytes"));
	
	public DocPropertyResolver(WordprocessingMLPackage wordMLPackage) {
		
		coreProperties = wordMLPackage.getDocPropsCorePart() == null ? null : wordMLPackage.getDocPropsCorePart().getJaxbElement(); 
		extendedProperties = wordMLPackage.getDocPropsExtendedPart() == null ? null : wordMLPackage.getDocPropsExtendedPart().getJaxbElement();

		docPropsCustomPart = wordMLPackage.getDocPropsCustomPart();
		if (docPropsCustomPart != null && docPropsCustomPart.getJaxbElement() == null) docPropsCustomPart = null; // one that can't be read reads as absent
		
	}
	
	/** {@link #dateKind}: a built-in property, whose time Word writes */
	public static final int DATE_AND_TIME = 2;

	/**
	 * Whether the property {@link #getValue} finds is a date: 0 if not, 1 for a custom property stored as one (Word writes
	 * its day alone), {@link #DATE_AND_TIME} for CreateTime, LastSavedTime and LastPrinted.
	 *
	 * @since 17.3.10
	 */
	public int dateKind(String key) {
		String core = builtIn(BUILT_IN_FIELDS_CORE, key);
		if (core != null) return "CreateTime".equals(core) || "LastSavedTime".equals(core) || "LastPrinted".equals(core) ? DATE_AND_TIME : 0;
		if (docPropsCustomPart == null || builtIn(BUILT_IN_FIELDS_EXTENDED, key) != null) return 0;
		org.docx4j.docProps.custom.Properties.Property property = (org.docx4j.docProps.custom.Properties.Property)customProperty(key);
		return property != null && property.getLpwstr() == null && (property.getFiletime() != null || property.getDate() != null) ? 1 : 0;
	}

	public String getValue(String key) throws FieldFormattingException, FieldValueException {
		
		Object value = null;
		
		// Most likely a custom value, so try this first
		if (docPropsCustomPart!=null) {
			value = customProperty(key);
		}
		
		// a name in any case, as Word reads it (#244, measured in Word 365; since 17.3.5)
		String core = builtIn(BUILT_IN_FIELDS_CORE, key);
		String extended = builtIn(BUILT_IN_FIELDS_EXTENDED, key);
		if (core != null) {
			value = getCoreValue(core);
		} else if (extended != null) {
			value = getExtendedValue(extended);
		} else if (builtIn(BUILT_IN_FIELDS_UNSUPPORTED, key) != null) {
			log.warn("No support for DOCPROPERTY field " + key);
			return null;
		} 
		
		if (value==null) {
			String builtIn = core != null ? core : extended;
			String word = builtIn != null ? WITHOUT_A_VALUE.get(builtIn)
					: builtIn(BUILT_IN_NOT_MEASURED, key) != null ? null : UNKNOWN_PROPERTY;
			if (word != null) throw new PropertyAbsentException("No value found for DOCPROPERTY " + key, word);
			throw new FieldValueException("No value found for DOCPROPERTY " + key);			
		} else {
			
			if (value instanceof String) {
				return (String)value;
			} else if (value instanceof Integer) {
				return ((Integer)value).toString();
			} else if (value instanceof XMLGregorianCalendar) {
				// LastPrinted; as a custom property's date below
				return ((XMLGregorianCalendar)value).toXMLFormat();
			} else if (value instanceof org.docx4j.docProps.custom.Properties.Property) {
				
				org.docx4j.docProps.custom.Properties.Property property = (org.docx4j.docProps.custom.Properties.Property)value;
				if (property.getLpwstr()!=null) {
					// eg <vt:lpwstr>Martin</vt:lpwstr>
					return property.getLpwstr();
				} else if (property.getFiletime()!=null) {
					// <vt:filetime>2020-01-01T10:00:00Z</vt:filetime>
					XMLGregorianCalendar date = property.getFiletime();
					// toString and toXMLFormat seem to be the same;
					return date.toXMLFormat();
					
				} else if ( property.getDate()!=null ) {
						return property.getDate().toXMLFormat();
				} else {
					throw new FieldFormattingException(" TODO: handle " + XmlUtils.marshaltoString(property, Context.jcDocPropsCustom));					
				}
				
			} else {
				throw new FieldFormattingException(key + " TODO: convert " + value.getClass().getName() + " to string");
			}
		}

	}

	/**
	 * The custom property: its name matched exactly, else in any case, as Word matches it. Word 365 finds a property
	 * named Client for DOCPROPERTY client, CLIENT and "cLiEnT" (#244). Since 17.3.5; until then only an exact match.
	 */
	private Object customProperty(String key) {
		Object value = docPropsCustomPart.getProperty(key);
		if (value == null && docPropsCustomPart.getJaxbElement() != null) {
			for (org.docx4j.docProps.custom.Properties.Property p : docPropsCustomPart.getJaxbElement().getProperty()) {
				if (p.getName() != null && p.getName().equalsIgnoreCase(key)) return p;
			}
		}
		return value;
	}

	/** The built-in property's name as the set spells it, the key matched in any case (#244); null if none */
	private static String builtIn(Set<String> names, String key) {
		for (String name : names) {
			if (name.equalsIgnoreCase(key)) return name;
		}
		return null;
	}

	private Object getCoreValue(String key) {
		
		if (coreProperties==null) return null;
				
		if ("Author".equals(key)) return getFirstValue(coreProperties.getCreator());
		else if ("Comments".equals(key)) return getFirstValue(coreProperties.getDescription());
		else if ("CreateTime".equals(key)) return getFirstValue(coreProperties.getCreated());
		else if ("Keywords".equals(key)) return coreProperties.getKeywords();
		else if ("LastPrinted".equals(key)) return coreProperties.getLastPrinted(); // XMLGregorianCalendar
		else if ("LastSavedBy".equals(key)) return coreProperties.getLastModifiedBy();
		else if ("LastSavedTime".equals(key)) return getFirstValue(coreProperties.getModified());
		else if ("RevisionNumber".equals(key)) return coreProperties.getRevision();
		else if ("Subject".equals(key)) return getFirstValue(coreProperties.getSubject());
		else if ("Title".equals(key)) return getFirstValue(coreProperties.getTitle());
		else {
			log.error("Handle " + key);
			return null;
		}
		
	}
	
	private Object getExtendedValue(String key) {
	
		if (extendedProperties==null) return null;
	
		if ("Characters".equals(key)) return extendedProperties.getCharacters();
		else if ("CharactersWithSpaces".equals(key)) return extendedProperties.getCharactersWithSpaces();
		else if ("Company".equals(key)) return extendedProperties.getCompany();
		else if ("HyperlinkBase".equals(key)) return extendedProperties.getHyperlinkBase();
		else if ("Lines".equals(key)) return extendedProperties.getLines();
		else if ("Manager".equals(key)) return extendedProperties.getManager();
		else if ("NameofApplication".equals(key)) return extendedProperties.getApplication();
		else if ("Pages".equals(key)) return extendedProperties.getPages();
		else if ("Paragraphs".equals(key)) return extendedProperties.getParagraphs();
		else if ("Security".equals(key)) return extendedProperties.getDocSecurity();
		else if ("Template".equals(key)) return extendedProperties.getTemplate();
		else if ("TotalEditingTime".equals(key)) return extendedProperties.getTotalTime();
		else if ("Words".equals(key)) return extendedProperties.getWords();
		else {
			log.error("Handle " + key);
			return null;
		}
		
	}
	
	private String getFirstValue(JAXBElement<SimpleLiteral> element) {
		
		return element==null ? null : getFirstValue(element.getValue());
	}
	
	private String getFirstValue(SimpleLiteral simpleLiteral) {
		
		if (simpleLiteral==null || simpleLiteral.getContent().size()==0) {
			return null;
		} else {
			return simpleLiteral.getContent().get(0);
		}
		
	}

}
