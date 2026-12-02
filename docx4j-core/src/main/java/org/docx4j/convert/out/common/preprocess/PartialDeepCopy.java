/*
   Licensed to Plutext Pty Ltd under one or more contributor license agreements.  
   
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
package org.docx4j.convert.out.common.preprocess;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.docx4j.XmlUtils;
import org.docx4j.model.datastorage.CustomXmlDataStorage;
import org.docx4j.openpackaging.Base;
import org.docx4j.openpackaging.contenttype.ContentType;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.OpcPackage;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.Part;
import org.docx4j.openpackaging.parts.PartName;
import org.docx4j.openpackaging.parts.XmlPart;
import org.docx4j.openpackaging.parts.WordprocessingML.BinaryPart;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.relationships.Relationships;
import org.w3c.dom.Document;

/** Create a partial deep copy of the document. All the parts are copied, 
 * as they may have some references to other parts. The data in the parts is 
 * only copied if the relationship type of the part is contained in the passed
 * relationshipTypes otherwise the new part contains a reference to the data 
 * of the old part.<br>
 * If the passed relationship types is null, then it will do a complete deep copy.
 * This is probably faster than storing and reading the document but it is restricted 
 * to Parts of the types: BinaryPart, JaxbXmlPart, CustomXmlDataStoragePart, XmlPart.<br>
 * If the passed relationship types is empty, then the passed Package is returned.  
 * 
 */
public class PartialDeepCopy {
	
	protected static Logger log = LoggerFactory.getLogger(PartialDeepCopy.class);
	
	
	public static OpcPackage process(OpcPackage opcPackage, Set<String> relationshipTypes) throws Docx4JException {
		return process(opcPackage, relationshipTypes, null);
	}

	/**
	 * What a copy does with a part it can't copy (CR-089 D4): its content can't be read (a part loaded lazily, whose
	 * unmarshal throws) or copied.  The part is then left out of the copy, its relationship kept, as a part the
	 * package doesn't hold; the hook reports it, or throws to stop the copy.
	 * @since 17.3.8
	 */
	public interface PartFailure {
		void failed(Part part, RuntimeException e);
	}

	/**
	 * As {@link #process(OpcPackage, Set)}; a part whose copy throws a {@code RuntimeException} is passed to
	 * {@code onPartFailure} and left out of the copy (with its own relationships' parts, unless reached otherwise).
	 * With a null hook the exception is thrown, as before 17.3.8 ({@code Docx4J.clone}).
	 * @since 17.3.8
	 */
	public static OpcPackage process(OpcPackage opcPackage, Set<String> relationshipTypes, PartFailure onPartFailure)
			throws Docx4JException {
		
		OpcPackage ret = null;
		RelationshipsPart relPart = null;
		if (opcPackage != null) {
			if ((relationshipTypes != null) && (relationshipTypes.isEmpty())) {
				ret = opcPackage;
			}
			else {
				ret = createPackage(opcPackage);
				
				if (ret==null) {
					log.error("createPackage returned null!");
				}
				
				
				deepCopyRelationships(ret, opcPackage, ret, relationshipTypes, onPartFailure);
				
				// Copy the font mappings
				if (opcPackage instanceof WordprocessingMLPackage) {
					
//					// First need shortcut to MDP
//					// .. get its name
//					PartName mdpName = ((WordprocessingMLPackage)opcPackage).getMainDocumentPart().getPartName();
//					// .. get the part
//					Part mdp = ((WordprocessingMLPackage)ret).getParts().get(mdpName);
//					// .. set the shortcut
//					ret.setPartShortcut(mdp, mdp.getRelationshipType());					
					
					try {
						((WordprocessingMLPackage)ret).setFontMapper(
								((WordprocessingMLPackage)opcPackage).getFontMapper(), false); //don't repopulate, since we want to preserve existing mappings
					} catch (Exception e) {
						// shouldn't happen
						log.error(e.getMessage(),e);
						throw new Docx4JException("Error setting font mapper on copy", e);
					}
				}
				
			}
		}
		return ret;
	}

	protected static OpcPackage createPackage(OpcPackage opcPackage) throws Docx4JException {
		
		OpcPackage ret = null;
		try {
			ret = opcPackage.getClass().newInstance();
		} catch (InstantiationException e) {
			throw new Docx4JException("InstantiationException duplicating package", e);
		} catch (IllegalAccessException e) {
			throw new Docx4JException("IllegalAccessException duplicating package", e);
		}
		
//		contentType
		ret.setContentType(new ContentType(opcPackage.getContentType()));
//		partName
		ret.setPartName(opcPackage.getPartName());
//		relationships
		//is done in an another method
//		userData
//		ret.setUserData(opcPackage.getUserData());
//		contentTypeManager
		ret.setContentTypeManager(opcPackage.getContentTypeManager());
//		customXmlDataStorageParts
		ret.getCustomXmlDataStorageParts().putAll(opcPackage.getCustomXmlDataStorageParts());
//		docPropsCorePart
		ret.setPartShortcut(opcPackage.getDocPropsCorePart(), Namespaces.PROPERTIES_CORE);
//		docPropsCustomPart
		ret.setPartShortcut(opcPackage.getDocPropsCustomPart(), Namespaces.PROPERTIES_CUSTOM);
//		docPropsExtendedPart
		ret.setPartShortcut(opcPackage.getDocPropsExtendedPart(), Namespaces.PROPERTIES_EXTENDED);
		
		
//		externalResources
		ret.getExternalResources().putAll(opcPackage.getExternalResources());
//		handled
		//isn't needed as it is already loaded
//		parts
		//is done in an another method
//		partStore
		ret.setSourcePartStore(opcPackage.getSourcePartStore());
				
		return ret;
	}

	protected static void deepCopyRelationships(OpcPackage opcPackage,
			Base sourcePart,
			Base targetPart,
			Set<String> relationshipTypes) throws Docx4JException {
		deepCopyRelationships(opcPackage, sourcePart, targetPart, relationshipTypes, null);
	}

	/** As {@link #deepCopyRelationships(OpcPackage, Base, Base, Set)}, a part that can't be copied passed to the
	 *  hook, where there is one, and left out (CR-089 D4).  @since 17.3.8 */
	protected static void deepCopyRelationships(OpcPackage opcPackage,
			Base sourcePart,
			Base targetPart,
			Set<String> relationshipTypes, PartFailure onPartFailure) throws Docx4JException {

		// The parts whose relationships are being copied, outermost first, each with the place reached in its
		// relationships: one loop for the whole walk, whatever the depth, in the order it always took (each
		// relationship in turn, and all that its target's own relationships reach before the next).  Until 17.3.8
		// this called itself once per part down a chain of relationships, and a long chain ran out of thread stack.
		java.util.ArrayDeque<Copying> path = new java.util.ArrayDeque<Copying>();
		Copying root = Copying.of(sourcePart, targetPart);
		if (root != null) path.push(root);

		while (!path.isEmpty()) {

			Copying at = path.peek();
			if (at.next >= at.sourceRelationshipList.size()) {
				path.pop();
				continue;
			}
			Relationship sourceRelationship = at.sourceRelationshipList.get(at.next++);
			//the Relationship doesn't have any references to parts, therefore it can be reused
			at.targetRelationships.getRelationship().add(sourceRelationship);

			if (sourceRelationship.getTargetMode()==null
					// per ECMA 376 4ed Part 2, capitalisation should be thus: "External"
					// but we can relax this..
					|| !"external".equals(sourceRelationship.getTargetMode().toLowerCase())) {

				Part sourceChild = at.sourceRelationshipsPart.getPart(sourceRelationship);
				if (sourceChild == null) {
					// an internal target that isn't in the package (its part missing, or not loaded): there is nothing to
					// copy, and the relationship is kept as it is in the source; until 17.3.7 an NPE that lost the whole
					// document (CR-089, class E)
					log.warn("Relationship " + sourceRelationship.getId() + " of " + at.sourcePart.getPartName()
							+ " names " + sourceRelationship.getTarget() + ", which isn't in the package; not copied");
					continue;
				}
				// a part already copied has its relationships copied (or being copied, further up this walk): once is
				// enough, and a cycle (a header whose relationships name itself) ends.  Until 17.3.8 each was walked
				// again, a cycle to a StackOverflowError that lost the whole document (CR-089 round 4, class AB), and a
				// part reached twice had its relationships copied twice
				boolean copiedAlready = opcPackage.getParts().get(sourceChild.getPartName()) != null;
				Part targetChild = deepCopyPart(opcPackage, at.targetPart, sourceChild, relationshipTypes, onPartFailure);
				if (targetChild == null) {
					continue; // left out, reported by the hook (CR-089 D4)
				}
				if (!copiedAlready && sourceChild != targetChild) {
					Copying child = Copying.of(sourceChild, targetChild);
					if (child != null) path.push(child); // its relationships next, before the rest of these
				}
			}
		}
	}

	/** A part whose relationships are being copied to its copy, and the place reached in them.  @since 17.3.8 */
	private static final class Copying {

		Base sourcePart;
		Base targetPart;
		RelationshipsPart sourceRelationshipsPart;
		List<Relationship> sourceRelationshipList;
		Relationships targetRelationships;
		int next = 0;

		/** Null where the source part has no relationships: nothing to copy, and none made on its copy */
		static Copying of(Base sourcePart, Base targetPart) {
			RelationshipsPart sourceRelationshipsPart = sourcePart.getRelationshipsPart(false);
			Relationships sourceRelationships = (sourceRelationshipsPart != null ?
					sourceRelationshipsPart.getRelationships() : null);
			List<Relationship> sourceRelationshipList = (sourceRelationships != null ?
					sourceRelationships.getRelationship() : null);
			if (sourceRelationshipList == null || sourceRelationshipList.isEmpty()) return null;
			Copying c = new Copying();
			c.sourcePart = sourcePart;
			c.targetPart = targetPart;
			c.sourceRelationshipsPart = sourceRelationshipsPart;
			c.sourceRelationshipList = sourceRelationshipList;
			c.targetRelationships = targetPart.getRelationshipsPart().getRelationships(); //create if needed
			return c;
		}
	}

	protected static Part deepCopyPart(OpcPackage opcPackage, Base targetParent, Part sourcePart, Set<String> relationshipTypes) throws Docx4JException {
		return deepCopyPart(opcPackage, targetParent, sourcePart, relationshipTypes, null);
	}

	/** As {@link #deepCopyPart(OpcPackage, Base, Part, Set)}: null where the part can't be copied and the hook
	 *  took it (CR-089 D4).  @since 17.3.8 */
	protected static Part deepCopyPart(OpcPackage opcPackage, Base targetParent, Part sourcePart, Set<String> relationshipTypes,
			PartFailure onPartFailure) throws Docx4JException {

		//check if already handled
		Part ret = opcPackage.getParts().get(sourcePart.getPartName());
		if (ret == null) {
			boolean deepCopy = (relationshipTypes == null) || relationshipTypes.contains(sourcePart.getRelationshipType());
			try {
				if (onPartFailure != null && deepCopy && sourcePart instanceof JaxbXmlPart) {
					// the conversion's copy of a part the steps change and the exporter converts (a story; CR-089, class R):
					// one with no content is, for the conversion, a part the package doesn't hold (class E), which the steps
					// and the exporters already pass over; one whose content couldn't be read (CR-065 D1) is that too, and
					// reported, its content missing from the output.  A part shared with the caller's package is shared as
					// it is, readable or not, as before 17.3.8
					Object content = ((JaxbXmlPart<?>) sourcePart).getReadableContents("copied for the conversion");
					if (content == null) {
						log.warn(sourcePart.getPartName() + " holds no content (not in the zip, or never given any); left out of the working copy");
						return null;
					}
				}
				ret = copyPart(sourcePart, opcPackage, deepCopy);
			} catch (Docx4JException e) {
				if (onPartFailure == null) throw e;
				onPartFailure.failed(sourcePart, new org.docx4j.openpackaging.exceptions.Docx4JRuntimeException(e.getMessage(), e));
				return null;
			} catch (RuntimeException e) {
				if (onPartFailure == null) throw e;
				onPartFailure.failed(sourcePart, e);
				return null;
			}
			opcPackage.getParts().put(ret);
			targetParent.setPartShortcut(ret, ret.getRelationshipType());
		}
		return ret;
	}


	protected static Part copyPart(Part part, OpcPackage targetPackage, boolean deepCopy) throws Docx4JException {
	Part ret = null;
		try {
			ret = part.getClass().getConstructor(PartName.class).newInstance(part.getPartName());
		} catch (Exception e) {
			throw new Docx4JException("Error cloning part of class " + part.getClass().getName(), e);
		}
		ret.setRelationshipType(part.getRelationshipType());
		ret.setContentType(new ContentType(part.getContentType()));
		if (targetPackage != null) {
			ret.setPackage(targetPackage);
		}
		if (deepCopy) {
			deepCopyContent(part, ret);
		}
		else {
			shallowCopyContent(part, ret);
		}
		return ret;
	}


	protected static void deepCopyContent(Part source, Part destination) throws Docx4JException {
		if (source instanceof BinaryPart) {
			byte[] byteData = new byte[((BinaryPart)source).getBuffer().limit()]; // = remaining() when current pos = 0
			((BinaryPart)source).getBuffer().get(byteData);
			((BinaryPart)destination).setBinaryData(ByteBuffer.wrap(byteData));
		}
		else if (source instanceof JaxbXmlPart) {
			// a part whose content is null (named but not in the zip, or not unmarshallable): copied as null, as the
			// source holds it; until 17.3.8 XmlUtils.deepCopy(null) threw and lost the document (CR-089, class R)
			Object content = ((JaxbXmlPart)source).getJaxbElement();
			((JaxbXmlPart)destination).setJaxbElement(content == null ? null : XmlUtils.deepCopy(content,
							((JaxbXmlPart)source).getJAXBContext()));
			((JaxbXmlPart)destination).setJAXBContext(((JaxbXmlPart)source).getJAXBContext());
			
			if (log.isDebugEnabled()
					&& (source instanceof MainDocumentPart)) {
				log.debug("source: " + ((JaxbXmlPart)source).getXML());
				log.debug("destination: " + ((JaxbXmlPart)destination).getXML());
			}
			
			
		}
		else if (source instanceof CustomXmlDataStoragePart) {
			CustomXmlDataStorage dataStorage = ((CustomXmlDataStoragePart)source).getData().factory();
			dataStorage.setDocument(
					(Document)((CustomXmlDataStoragePart)source).getData().getDocument().cloneNode(true));
			((CustomXmlDataStoragePart)destination).setData(dataStorage);
		}
		else if (source instanceof XmlPart) {
			((XmlPart)destination).setDocument((Document)((XmlPart)source).getDocument().cloneNode(true));
		}
		else {
			throw new IllegalArgumentException("Dont know how to handle a part of type " + source.getClass().getName());
		}
	}

	protected static void shallowCopyContent(Part source, Part destination) throws Docx4JException {
		if (source instanceof BinaryPart) {
			((BinaryPart)destination).setBinaryData(((BinaryPart)source).getBuffer());
		}
		else if (source instanceof JaxbXmlPart) {
			((JaxbXmlPart)destination).setJaxbElement(((JaxbXmlPart)source).getJaxbElement());
			((JaxbXmlPart)destination).setJAXBContext(((JaxbXmlPart)source).getJAXBContext());
		}
		else if (source instanceof CustomXmlDataStoragePart) {
			((CustomXmlDataStoragePart)destination).setData(((CustomXmlDataStoragePart)source).getData());
		}
		else if (source instanceof XmlPart) {
			((XmlPart)destination).setDocument(((XmlPart)source).getDocument());
		}
		else {
			throw new IllegalArgumentException("Dont know how to handle a part of type " + source.getClass().getName());
		}
	}
}
