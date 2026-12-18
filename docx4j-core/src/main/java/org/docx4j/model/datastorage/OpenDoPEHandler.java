/**
 *  Copyright 2010-2025, Plutext Pty Ltd.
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

 **/
package org.docx4j.model.datastorage;

import static org.docx4j.model.datastorage.XPathEnhancerParser.enhanceXPath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;

import org.apache.commons.lang3.StringUtils;
import org.docx4j.Docx4jProperties;
import org.docx4j.TraversalUtil;
import org.docx4j.jaxb.McMode;
import org.docx4j.jaxb.McSelection;
import org.docx4j.TraversalUtil.CallbackImpl;
import org.docx4j.XmlUtils;
import org.docx4j.jaxb.Context;
import org.docx4j.model.sdt.QueryString;
import org.docx4j.openpackaging.exceptions.Docx4JException;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.CustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.CustomXmlPart;
import org.docx4j.openpackaging.parts.JaxbXmlPart;
import org.docx4j.openpackaging.parts.WordprocessingML.FooterPart;
import org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart;
import org.docx4j.openpackaging.parts.WordprocessingML.SdtStAXHandler;
import org.docx4j.openpackaging.parts.opendope.JaxbCustomXmlDataStoragePart;
import org.docx4j.openpackaging.parts.relationships.Namespaces;
import org.docx4j.openpackaging.parts.relationships.RelationshipsPart;
import org.docx4j.relationships.Relationship;
import org.docx4j.w15.CTSdtRepeatedSection;
import org.docx4j.wml.CTDataBinding;
import org.docx4j.wml.CTLock;
import org.docx4j.wml.ContentAccessor;
import org.docx4j.wml.Id;
import org.docx4j.wml.P;
import org.docx4j.wml.SdtBlock;
import org.docx4j.wml.SdtContent;
import org.docx4j.wml.SdtElement;
import org.docx4j.wml.SdtPr;
import org.docx4j.wml.Tag;
import org.docx4j.wml.Tbl;
import org.docx4j.wml.Tc;
import org.docx4j.wml.Tr;
import org.opendope.conditions.And;
import org.opendope.conditions.Condition;
import org.opendope.conditions.Conditionref;
import org.opendope.conditions.Evaluable;
import org.opendope.conditions.Not;
import org.opendope.conditions.Or;
import org.opendope.xpaths.Xpaths;
import org.opendope.xpaths.Xpaths.Xpath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

public class OpenDoPEHandler {

	private static Logger log = LoggerFactory.getLogger(OpenDoPEHandler.class);
	
	public static boolean ENABLE_XPATH_CACHE = true;
	
	private Map<String, org.opendope.xpaths.Xpaths.Xpath> xpathsMap = null; 
	private Map<String, Condition> conditionsMap = null; 

	public OpenDoPEHandler(WordprocessingMLPackage wordMLPackage)
			throws Docx4JException {

		this.wordMLPackage = wordMLPackage;

		if (wordMLPackage.getMainDocumentPart().getXPathsPart() == null) {
			log.info("OpenDoPE XPaths part missing (ok if you are just processing w15 repeatingSection)");
//			xPaths = new org.opendope.xpaths.Xpaths();
			xpathsMap = new HashMap<String, org.opendope.xpaths.Xpaths.Xpath>();
		} else {
			org.opendope.xpaths.Xpaths xPaths = wordMLPackage.getMainDocumentPart().getXPathsPart()
					.getJaxbElement();
            if(log.isDebugEnabled()) {
                log.debug(XmlUtils.marshaltoString(xPaths, true, true));
            }
			
			xpathsMap = new HashMap<String, org.opendope.xpaths.Xpaths.Xpath>(2*xPaths.getXpath().size());
			
			for (Xpaths.Xpath xp : xPaths.getXpath() ) {
				
				if (xpathsMap.put(xp.getId(), xp)!=null) {
					log.error("Duplicates in XPaths part: " + xp.getId());
				}
				// TODO key should include storeItemID?
			}
			
		}
		
		if (wordMLPackage.getMainDocumentPart().getConditionsPart() != null) {
			org.opendope.conditions.Conditions conditions = wordMLPackage.getMainDocumentPart()
					.getConditionsPart().getJaxbElement();
            if(log.isDebugEnabled()) {
                log.debug(XmlUtils.marshaltoString(conditions, true, true));
            }
			
			conditionsMap = new HashMap<String, Condition>(2*conditions.getCondition().size());
			
			for (Condition c : conditions.getCondition()) {
				if (conditionsMap.put(c.getId(), c)!=null) {
					log.error("Duplicates in Conditions part: " + c.getId());
				}
			}

			// A <conditionref> is a plain attribute (not an IDREF), so JAXB does no
			// cycle resolution.  Two conditions referencing each other would drive
			// Condition/And/Or/Not/Conditionref.evaluate into unbounded recursion and
			// a StackOverflowError, killing the bind thread (GHSA-qw8x-rxfh-9qqq).
			// Reject a cyclic (or dangling) condition graph up front.
			checkConditionGraphAcyclic(conditionsMap);
		}
		
		if (wordMLPackage.getMainDocumentPart().getComponentsPart() != null) {
			components = wordMLPackage.getMainDocumentPart()
					.getComponentsPart().getJaxbElement();
            if(log.isDebugEnabled()) {
                log.debug(XmlUtils.marshaltoString(components, true, true));
            }
		}

		// Precalculate repeat counts, for approx 30% gain
		// @ since 3.3.6
		if (ENABLE_XPATH_CACHE) {
						
			// We're only caching the first one we encounter
			// (even though, in principle, there could be multiple, and ODH is set up for that)
			CustomXmlPart cxp =
					CustomXmlDataStoragePartSelector.getCustomXmlDataStoragePart(
							(WordprocessingMLPackage)wordMLPackage);
		
			if (cxp==null) {
				log.warn("No CustomXmlDataStoragePart found; can't cache.");
				/* TODO: would fail on StandardisedAnswersPart
				 * since that extends JaxbCustomXmlDataStoragePart<org.opendope.answers.Answers>
				 */
			} else if (cxp instanceof CustomXmlDataStoragePart) {
				
				CustomXmlDataStoragePart cdsp = (CustomXmlDataStoragePart)cxp;
				
				long start = System.currentTimeMillis();
			
				Document data = cdsp.getData().getDocument();
				
				domToXPathMap = new DomToXPathMap(data);
				domToXPathMap.map();
//				countMap = domToXPathMap.getCountMap();
				long end = System.currentTimeMillis();
				long time = end - start;
	
				log.debug("Mapped " + domToXPathMap.getCountMap().size() + " in " + time + "ms");
				
			} else if (cxp instanceof JaxbCustomXmlDataStoragePart) {
				
				Document data = XmlUtils.neww3cDomDocument();
				try {
					((JaxbCustomXmlDataStoragePart)cxp).marshal(data);
				} catch (JAXBException e) {
					throw new Docx4JException("Problem caching JaxbCustomXmlDataStoragePart", e);
				}
				domToXPathMap = new DomToXPathMap(data);
				domToXPathMap.map();
//				countMap = domToXPathMap.getCountMap();
				log.debug("Mapped " + domToXPathMap.getCountMap().size() );
				
			} else {
				log.warn("TODO: cache " + cxp.getClass().getName() );
			}
		}
				
		
		shallowTraversor = new ShallowTraversor();
		shallowTraversor.wordMLPackage = wordMLPackage;
		
		bookmarkRenumber = new BookmarkRenumber(wordMLPackage);
	}

	/**
	 * Verify the condition graph before anything walks it: that following <conditionref> edges never revisits a
	 * condition (a cycle), never dangles (a ref to an absent id), and never goes more than
	 * {@link Conditionref#MAX_CHAIN} refs deep; and that every condition, and, or and not has content.  Each would
	 * otherwise fail in the recursive evaluate/toString/listXPaths/repeat methods at bind time (a cycle: see
	 * GHSA-qw8x-rxfh-9qqq).
	 *
	 * <p>A depth-first walk with a stack of its own (it does not recurse, however long a chain is), in three
	 * colours: on the path (open), done (its longest chain known), not yet seen.</p>
	 *
	 * @throws Docx4JException for a cycle, a dangling ref, or a condition, and, or or not without content
	 * @throws org.docx4j.openpackaging.exceptions.LimitExceededException for a chain of refs longer than the limit
	 * @since 17.0.4 (iterative, and the chain limit, since 17.3.8)
	 */
	static void checkConditionGraphAcyclic(Map<String, Condition> conditionsMap)
			throws Docx4JException {
		// done: the number of refs on the longest chain from the condition
		Map<Condition, Integer> longest = new java.util.IdentityHashMap<Condition, Integer>();
		Set<Condition> open = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Condition, Boolean>());
		java.util.ArrayDeque<ConditionVisit> path = new java.util.ArrayDeque<ConditionVisit>();

		for (Condition root : conditionsMap.values()) {
			if (longest.containsKey(root)) continue;
			path.push(new ConditionVisit(root, referencedConditions(root, conditionsMap)));
			open.add(root);
			while (!path.isEmpty()) {
				ConditionVisit visit = path.peek();
				if (visit.next < visit.targets.size()) {
					Condition target = visit.targets.get(visit.next++);
					if (open.contains(target)) {
						throw new Docx4JException("Cyclic OpenDoPE condition detected: '" + target.getId()
								+ "' references itself directly or transitively; refusing to bind.");
					}
					Integer known = longest.get(target);
					if (known != null) {
						visit.longest = Math.max(visit.longest, known + 1); // proven earlier, by another path
					} else {
						path.push(new ConditionVisit(target, referencedConditions(target, conditionsMap)));
						open.add(target);
					}
				} else {
					path.pop();
					open.remove(visit.condition);
					longest.put(visit.condition, visit.longest);
					if (visit.longest > Conditionref.MAX_CHAIN) {
						throw new org.docx4j.openpackaging.exceptions.LimitExceededException(
								"the chain of OpenDoPE conditionrefs from condition '" + visit.condition.getId() + "'",
								Conditionref.MAX_CHAIN, "refusing to bind");
					}
					if (!path.isEmpty()) {
						path.peek().longest = Math.max(path.peek().longest, visit.longest + 1);
					}
				}
			}
		}
	}

	/** A condition on the walk's path: the conditions it refers to, and how far through them the walk is */
	private static final class ConditionVisit {
		final Condition condition;
		final List<Condition> targets;
		int next = 0;
		int longest = 0;

		ConditionVisit(Condition condition, List<Condition> targets) {
			this.condition = condition;
			this.targets = targets;
		}
	}

	/**
	 * The conditions this one's content refers to (each conditionref in its and, or and not, in document order),
	 * found without recursing.
	 */
	private static List<Condition> referencedConditions(Condition c, Map<String, Condition> conditionsMap)
			throws Docx4JException {
		if (c.getParticle() == null) {
			throw new Docx4JException(Condition.noContent(c.getId()) + "; refusing to bind.");
		}
		List<Condition> targets = new ArrayList<Condition>();
		java.util.ArrayDeque<Evaluable> todo = new java.util.ArrayDeque<Evaluable>();
		todo.push(c.getParticle());
		while (!todo.isEmpty()) {
			Evaluable particle = todo.pop();
			if (particle instanceof Conditionref) {
				String refId = ((Conditionref) particle).getId();
				Condition target = conditionsMap.get(refId);
				if (target == null) {
					throw new Docx4JException("OpenDoPE conditionref points to missing condition '"
							+ refId + "'.");
				}
				targets.add(target);
			} else if (particle instanceof Not) {
				if (((Not) particle).getParticle() == null) {
					throw new Docx4JException("OpenDoPE condition '" + c.getId() + "' has a not with no content"
							+ "; refusing to bind.");
				}
				todo.push(((Not) particle).getParticle());
			} else if (particle instanceof And || particle instanceof Or) {
				List<Evaluable> children = particle instanceof And ? ((And) particle).getXpathrefOrAndOrOr()
						: ((Or) particle).getXpathrefOrAndOrOr();
				if (children.isEmpty()) {
					throw new Docx4JException("OpenDoPE condition '" + c.getId() + "' has an "
							+ (particle instanceof And ? "and" : "or") + " with no content; refusing to bind.");
				}
				for (int i = children.size() - 1; i >= 0; i--) { // pushed last first: popped in document order
					if (children.get(i) != null) todo.push(children.get(i));
				}
			}
			// Xpathref is a leaf: nothing to follow
		}
		return targets;
	}

	private DomToXPathMap domToXPathMap = null;
	public DomToXPathMap getDomToXPathMap() {
		return domToXPathMap;
	}

	private WordprocessingMLPackage wordMLPackage;
	private ShallowTraversor shallowTraversor;
	
	private BookmarkRenumber bookmarkRenumber;
	
	/**
	 * Provide a way to for user to fetch the starting bookmark ID number
	 * for use in the next stage (ie Binding Traverse).
	 * 
	 * If it isn't fetched/set, the value will have to be recalculated (less efficient).
	 *  
	 * @since 3.2.1
	 */	
	public AtomicInteger getNextBookmarkId() {
		return bookmarkRenumber.getBookmarkId();
	}

	public final static String BINDING_ROLE_XPATH = "od:xpath";

	public final static String BINDING_ROLE_CONDITIONAL = "od:condition";
	public final static String BINDING_RESULT_CONDITION_FALSE = "od:resultConditionFalse";

	public final static String BINDING_ROLE_REPEAT = "od:repeat";
	public final static String BINDING_RESULT_RPTD_ZERO = "od:resultRepeatZero";
	public final static String BINDING_RESULT_RPTD_ZERO_W15 = "w15:resultRepeatZero";
	public final static String BINDING_RESULT_RPTD = "od:rptd";
	/**
	 * Distinguishes expansions of repeat content controls which have identical tags
	 * (eg a copy-pasted control), so od:RptPosCon can group instances per occurrence.
	 * See https://github.com/plutext/docx4j/issues/690 and bind.xslt.
	 * @since 17.0.4
	 */
	public final static String BINDING_RESULT_RPTD_OCCURRENCE = "od:RptOcc";

	// Repeat position condition (eg second last entry)
	public final static String BINDING_ROLE_RPT_POS_CON = "od:RptPosCon";  // see bind.xslt

	public final static String BINDING_ROLE_NARRATIVE = "od:narrative";

	public final static String BINDING_ROLE_COMPONENT = "od:component";
	public final static String BINDING_ROLE_COMPONENT_BEFORE = "od:continuousBefore";
	public final static String BINDING_ROLE_COMPONENT_AFTER = "od:continuousAfter";
	public final static String BINDING_ROLE_COMPONENT_CONTEXT = "od:context";

	public final static String BINDING_ROLE_FINISHER = "od:finish";	
	
	public final static String BINDING_CONTENTTYPE = "od:ContentType";
	public final static String BINDING_HANDLER = "od:Handler";
	public final static String BINDING_PROGID = "od:progid"; // eg =Word.Document
	/*
	 * --------------------------------------------------------------------------
	 * - Pre-processing of content controls which have a tag containing
	 * "bindingrole"
	 */

	private org.opendope.components.Components components;

// TODO consider whether to reinstate.  User would need to choose between 	
//  conditional SDT removal, and reverting functionality.
	
//	private boolean removeSdtCellsOnFailedCondition;
//
//	/**
//	 * Configure, how the preprocessor handles conditions on table cells.
//	 *
//	 * If set to <code>false</code>, conditional SDT cells are replaced by empty
//	 * cells. This is the default behavior.
//	 *
//	 * If set to <code>true</code>, conditional SDT cells are removed entirely.
//	 * Note that the table geometry is not changed; hence this works better
//	 * without dynamic table widths / no global width settings.
//	 *
//	 * This affects all future calls on the {@link #preprocess} method for this
//     * instance.
//	 *
//	 * @param removeSdtCellsOnFailedCondition
//	 *            The new value for the cell removal flag.
//	 */
//	public void setRemoveSdtCellsOnFailedCondition(
//			boolean removeSdtCellsOnFailedCondition) {
//		this.removeSdtCellsOnFailedCondition = removeSdtCellsOnFailedCondition;
//	}

	/**
	 * Preprocess content controls which have tag
	 * "od:condition|od:repeat|od:component".
	 *
	 * It is "preprocess" in the sense that it is "pre" opening in Word
	 *
	 * The algorithm is as follows:
	 *
	 * Inject components first.
	 *
	 * Look at each top level SDT (ShallowTraversor). If it does not have a real
	 * data binding, it might have a bindingrole tag we need to process
	 * (processBindingRoleIfAny).
	 *
	 * Conditionals are easy.
	 *
	 * processRepeat method:
	 *
	 * - clones the sdt n times
	 *
	 * - invokes DeepTraversor which changes xpath binding on descendant sdts
	 * (both sdts with real bindings and sdts with bindingrole tags).
	 *
	 * It is not the job of DeepTraversor to expand out any other repeats it
	 * might encounter, or to resolve conditionals.
	 *
	 * Those things are done by ShallowTraversor, to which control returns, as
	 * it continues its traverse.
	 *
	 * The implementation of 13 Sept 2010 replaced the previous XPath based
	 * implementation, which did not support nested repeats. I've chosen to
	 * build this around TraversalUtil, instead of using XSLT, and this seems to
	 * have worked out nicely.
	 *
	 * The implementation of 10 October 2010 replaced the v1 conventions
	 * implementation with a v2 implementation. The main method in this class
	 * can convert v1 documents to v2. 
	 *
	 * @param documentPart
	 * @throws Exception
	 */
	public WordprocessingMLPackage preprocess() throws Docx4JException {
		
		Set<ContentAccessor> partList = getParts(wordMLPackage);
			
		// Process repeats and conditionals.
		try {
			for (ContentAccessor part : partList) {
				if ( ((JaxbXmlPart)part).isUnmarshalled())  {
						
					log.debug( ((JaxbXmlPart)part).getPartName().getName() + " already unmarshalled.");
					// CR-021: ALL - conditions and repeats are processed in every branch (ShallowTraversor applies it in its own getChildren)
					new TraversalUtil(part, shallowTraversor, McMode.ALL);

				} else {
					
					log.debug( ((JaxbXmlPart)part).getPartName().getName() + " not yet unmarshalled.");
					
					if ( /* don't want to use StAX */ !Docx4jProperties.getProperty("docx4j.model.datastorage.BindingHandler.Implementation", "BindingTraverserXSLT").equals("BindingTraverserStAX"))  {

						log.debug( "Property setting forcing unmarshalling.");
						// CR-021: ALL - conditions and repeats are processed in every branch (ShallowTraversor applies it in its own getChildren)
					new TraversalUtil(part, shallowTraversor, McMode.ALL);
						
					} else {
					
						try {
							((JaxbXmlPart)part).pipe(new ShallowTraversorStAX(), null);
						} catch (Exception e) {
							throw new Docx4JException(e.getMessage(),e);
						}
					}
				}
			}
		} catch (InputIntegrityException iie) { // RuntimeException
			throw new Docx4JException(iie.getMessage(), iie);
		}
		
		// Write our maps back to their parts
		// XPaths
		if (wordMLPackage.getMainDocumentPart().getXPathsPart() == null) { 
			// OpenDoPE XPaths part missing is ok if you are just processing w15 repeatingSection)");
			log.info("No XPaths part; ok if you are just processing w15 repeatingSection");
		} else {
			wordMLPackage.getMainDocumentPart().getXPathsPart().getContents().getXpath().clear();
			wordMLPackage.getMainDocumentPart().getXPathsPart().getContents().getXpath().addAll(xpathsMap.values());
		}
		// Conditions
		if (wordMLPackage.getMainDocumentPart().getConditionsPart() != null) {
			wordMLPackage.getMainDocumentPart().getConditionsPart().getContents().getCondition().clear();
			wordMLPackage.getMainDocumentPart().getConditionsPart().getContents().getCondition().addAll(conditionsMap.values());
		}
		
		log.debug(this.conditionTiming.toString());
		log.debug("conditions in total: " + this.conditionTimingTotal/1000);  // in seconds

		return wordMLPackage;
	}

	protected static Set<ContentAccessor> getParts(WordprocessingMLPackage srcPackage) {

		Set<ContentAccessor> partList = new HashSet<ContentAccessor>();

		partList.add(srcPackage.getMainDocumentPart());

		// Add headers/footers
		RelationshipsPart rp = srcPackage.getMainDocumentPart()
				.getRelationshipsPart();
		for (Relationship r : rp.getRelationships().getRelationship()) {

			if (r.getType().equals(Namespaces.HEADER)) {
				partList.add((HeaderPart) rp.getPart(r));
			} else if (r.getType().equals(Namespaces.FOOTER)) {
				partList.add((FooterPart) rp.getPart(r));
			}
		}

		return partList;
	}



	// private static void preprocessRun(WordprocessingMLPackage wordMLPackage,
	// ContentAccessor content) throws Docx4JException {
	//
	// log.info("\n\n Preprocess run.. \n\n");
	//
	// MainDocumentPart documentPart = wordMLPackage.getMainDocumentPart();
	//
	// if (wordMLPackage.getMainDocumentPart().getXPathsPart()==null) {
	// throw new Docx4JException("OpenDoPE XPaths part missing");
	// } else {
	// xPaths =
	// wordMLPackage.getMainDocumentPart().getXPathsPart().getJaxbElement();
	// log.debug( XmlUtils.marshaltoString(xPaths, true, true));
	// }
	// if (wordMLPackage.getMainDocumentPart().getConditionsPart()!=null) {
	// conditions =
	// wordMLPackage.getMainDocumentPart().getConditionsPart().getJaxbElement();
	// log.debug( XmlUtils.marshaltoString(conditions, true, true));
	// }
	// if (wordMLPackage.getMainDocumentPart().getComponentsPart()!=null) {
	// components =
	// wordMLPackage.getMainDocumentPart().getComponentsPart().getJaxbElement();
	// log.debug( XmlUtils.marshaltoString(components, true, true));
	// }
	//
	// org.docx4j.wml.Document wmlDocumentEl =
	// (org.docx4j.wml.Document)documentPart.getJaxbElement();
	// Body body = wmlDocumentEl.getBody();
	//
	// shallowTraversor.wordMLPackage = wordMLPackage;
	//
	// new TraversalUtil(body, shallowTraversor);
	//
	// }

	// private static XPathsPart getXPathsPart(WordprocessingMLPackage
	// wordMLPackage) {
	// wordMLPackage.getParts().
	// }

	/**
	 * @author jharrop
	 * @since 11.5.3
	 */
	private class ShallowTraversorStAX extends SdtStAXHandler  {

		@Override
		protected List<Object> handleSdt(SdtElement sdt) throws Docx4JException {

			SdtPr sdtPr = sdt.getSdtPr();
			List<Object> results;
			if (sdtPr.getDataBinding() == null)  {
				// a real binding attribute trumps any tag
				results = processBindingRoleIfAny(wordMLPackage, sdt);
			} else if (getW15RepeatingSection(sdtPr)!=null) {
				results = processW15Repeat( sdt, wordMLPackage.getCustomXmlDataStorageParts());
			} else {
				if (log.isDebugEnabled()) {
					log.debug("Ignoring SDT " + XmlUtils.marshaltoString(sdtPr));
				}
				results = new ArrayList<Object>();
				results.add(sdt);
			}

			// In the JAXB path, ShallowTraversor recurses into replacement content
			// as it continues its traverse, expanding nested repeats and resolving
			// nested conditionals (see the preprocess() javadoc).  Here the results
			// are written straight to the output stream, so recurse now, or eg a
			// condition inside an expanded repeat would never be evaluated.
			Set<Object> holdingContent = controlsHoldingContent(results);
			for (Object result : results) {
				// CR-021: ALL - conditions and repeats are processed in every branch
				new TraversalUtil(result, shallowTraversor, McMode.ALL);
			}
			// the walk drops what it empties inside each result; a result it emptied goes here (issue 707)
			dropControlsEmptied(results, holdingContent);

			return results;
		}
	}
	
	/**
	 * This traversor duplicates the repeats, and removes false conditonals
	 */
	private class ShallowTraversor implements TraversalUtil.Callback {

		// private static Logger log = LoggerFactory.getLogger(ShallowTraversor.class);

		WordprocessingMLPackage wordMLPackage;

		@Override
		public List<Object> apply(Object wrapped) throws RuntimeException {

			// apply processSdt to any sdt
			// which might be a conditional|repeat
			Object o = XmlUtils.unwrap(wrapped);
			if (o instanceof org.docx4j.wml.SdtBlock
					|| o instanceof org.docx4j.wml.SdtRun
					|| o instanceof org.docx4j.wml.CTSdtRow
					|| o instanceof org.docx4j.wml.CTSdtCell) {

				SdtPr sdtPr = getSdtPr(o);
				if (sdtPr.getDataBinding() == null)  {
					// a real binding attribute trumps any tag
					return processBindingRoleIfAny(wordMLPackage, o);
				} else if (getW15RepeatingSection(sdtPr)!=null) {
					return  processW15Repeat( o, wordMLPackage.getCustomXmlDataStorageParts());					
				}

			} else {
				// log.warn("TODO: Handle " + o.getClass().getName() +
				// " (if that's an sdt)");
			}

			// Otherwise just preserve the content
			List<Object> newContent = new ArrayList<Object>();

			newContent.add(wrapped); // we want the JAXBElement (if any)
			return newContent;

		}

		@Override
		public boolean shouldTraverse(Object o) {

			// we want to traverse all sdts, since an sdt which
			// doesn't have a binding role might contain one
			// which does

			return true;
		}

		@Override
		public List<Object> getChildren(Object o) {
			// CR-021: ALL - ShallowTraversor implements Callback directly, so the mode is applied here
			return TraversalUtil.getChildrenImpl(o, McMode.ALL);
		}

		@Override
		public void walkJAXBElements(Object parent) {
			// Breadth first

			List<Object> newChildren = new ArrayList<Object>();

			Object parentUnwrapped = XmlUtils.unwrap(parent);
			List<Object> children = getChildren(parentUnwrapped);
			if (children == null) {
//				log.debug("no children: " + parentUnwrapped.getClass().getName());
				return;
			} else {
				for (Object o : children) {
					newChildren.addAll(this.apply(o));
				}
			}
			// Replace list, so we'll traverse all the new sdts we've just
			// created
			TraversalUtil.replaceChildren(parentUnwrapped, newChildren);

			children = getChildren(parentUnwrapped);
			if (children == null) {
				log.debug("no children: " + parentUnwrapped.getClass().getName());
			} else {
				Set<Object> holdingContent = controlsHoldingContent(children);
				for (Object o : children) {

					// *** this.apply(o);

					if (this.shouldTraverse(o)) {
						walkJAXBElements(o);
					}

				}
				// after the children are walked, so that what is dropped here can leave this parent empty
				// for its own parent's walk to drop in turn (issue 707)
				dropControlsEmptied(children, holdingContent);
			}
			
		}

	}

	/**
	 * The block-level content controls among these siblings which hold content, noted before the walk goes into
	 * them, for {@link #dropControlsEmptied} to compare with afterwards.  Null with the reverter, and where there
	 * is none.
	 */
	private Set<Object> controlsHoldingContent(List<Object> siblings) {
		if (reverterSupported) return null;
		Set<Object> holdingContent = null;
		for (Object o : siblings) {
			Object sdt = XmlUtils.unwrap(o);
			if (sdt instanceof SdtBlock && !hasNoContent((SdtBlock) sdt)) {
				if (holdingContent == null) holdingContent = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
				holdingContent.add(sdt);
			}
		}
		return holdingContent;
	}

	private static boolean hasNoContent(SdtBlock sdt) {
		return sdt.getSdtContent() == null || sdt.getSdtContent().getContent().isEmpty();
	}

	/**
	 * Without the reverter (docx4j.model.datastorage.OpenDoPEReverter.Supported=false), a false condition and a
	 * repeat of no items are deleted, where with it they stay as an od:resultConditionFalse or od:resultRepeatZero
	 * control, which RemovalHandler takes away with its content.  So a repeat's item which held only false
	 * conditions was left with nothing in it; OpenDoPEIntegrity gave it an empty paragraph, which was still there
	 * once the control was removed: an empty line in the document for each such item (issue 707).
	 *
	 * <p>Here a block-level repeat item (od:rptd) or condition (od:condition) which held content when the walk
	 * reached it and holds none now is dropped from its siblings.  The walk does this as it comes back up, so a
	 * control left empty by what was dropped from it is dropped by its parent's walk in turn.  The result is what
	 * the reverter's path gives once its controls are removed.  A cell left with nothing is given its paragraph by
	 * OpenDoPEIntegrity, as before.
	 *
	 * <p>What stays:
	 * <ul>
	 * <li>a control the template has empty (it is given its paragraph, as before);</li>
	 * <li>a control which is neither a repeat's item nor a condition, whatever is dropped from it;</li>
	 * <li>a run-level, row-level or cell-level control: empty, the first two add nothing to the document, and the
	 * third is given a cell by OpenDoPEIntegrity, which the table needs.</li>
	 * </ul>
	 *
	 * <p>The binding step keeps or drops an od:RptPosCon control by its item's position among the repeat's items,
	 * which it counts in the document.  So without the reverter, position() and last() count the items which
	 * remain once the emptied ones are dropped; with it, every item is still there to be counted.
	 *
	 * @param siblings the content the controls stand in
	 * @param heldContent from {@link #controlsHoldingContent}, called on these siblings before they were walked
	 * @since 17.3.8
	 */
	private void dropControlsEmptied(List<Object> siblings, Set<Object> heldContent) {

		if (heldContent == null) return;

		Set<Object> emptied = null;
		for (Object o : siblings) {
			Object sdt = XmlUtils.unwrap(o);
			if (heldContent.contains(sdt) && hasNoContent((SdtBlock) sdt) && isRepeatItemOrCondition((SdtBlock) sdt)) {
				if (emptied == null) emptied = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
				emptied.add(sdt);
			}
		}
		if (emptied == null) return;

		for (Iterator<Object> it = siblings.iterator(); it.hasNext();) {
			Object sdt = XmlUtils.unwrap(it.next());
			if (!emptied.contains(sdt)) continue;

			if (log.isDebugEnabled()) log.debug("dropping emptied " + ((SdtBlock) sdt).getSdtPr().getTag().getVal());
			it.remove();
		}
	}

	private static boolean isRepeatItemOrCondition(SdtBlock sdt) {
		SdtPr sdtPr = sdt.getSdtPr();
		if (sdtPr == null || sdtPr.getTag() == null || sdtPr.getTag().getVal() == null
				|| sdtPr.getDataBinding() != null /* a real binding trumps any tag */) {
			return false;
		}
		HashMap<String, String> map = QueryString.parseQueryString(sdtPr.getTag().getVal(), true);
		return map.containsKey(BINDING_RESULT_RPTD) || map.containsKey(BINDING_ROLE_CONDITIONAL);
	}
	
	private CTSdtRepeatedSection getW15RepeatingSection(SdtPr sdtPr) {
		
		return (CTSdtRepeatedSection)sdtPr.getByClass(CTSdtRepeatedSection.class);
	}

	private StringBuffer conditionTiming = new StringBuffer();
	
	private long conditionTimingTotal = 0;
	/**
	 * This applies to any sdt which might be a conditional|repeat
	 *
	 * @param wordMLPackage
	 * @param sdtParent
	 * @param sdt
	 * @param tag
	 * @param sdtContent
	 * @return
	 * @throws Exception
	 */
	private List<Object> processBindingRoleIfAny(
			WordprocessingMLPackage wordMLPackage, Object sdt) {
		
		Id id = getSdtPr(sdt).getId();
		if (id!=null) {
			log.debug("Processing " + id.getVal());
		}
		
		Tag tag = getSdtPr(sdt).getTag();

		if (tag == null) {
			List<Object> newContent = new ArrayList<Object>();
			newContent.add(sdt);
			return newContent;
		}

		log.info(tag.getVal());

		HashMap<String, String> map = QueryString.parseQueryString(tag.getVal(), true);

		String conditionId = map.get(BINDING_ROLE_CONDITIONAL);
		String repeatId = map.get(BINDING_ROLE_REPEAT);
		String xp = map.get(BINDING_ROLE_XPATH);
		
		if (conditionId == null && repeatId == null && xp == null) {
			List<Object> newContent = new ArrayList<Object>();
			newContent.add(sdt);
			return newContent;
		}

		Map<String, CustomXmlPart> customXmlDataStorageParts = wordMLPackage.getCustomXmlDataStorageParts();

		if (conditionId != null) {

			log.info("Processing Conditional: " + tag.getVal());

			// At present, this only handles simple conditions
			//Condition c = ConditionsPart.getConditionById(conditions, conditionId);
			Condition c = conditionsMap.get(conditionId);
			if (c == null) {
				// OpenDoPE v3 REQ-030: the condition a tag names must exist; until 17.3.4 this logged and
				// then failed with a NullPointerException (docx4j-portfolio's reading, 2026-10-22)
				throw new InputIntegrityException("Missing condition " + conditionId + ": the content control tagged '" + tag.getVal()
						+ "' names a condition the conditions part does not define (OpenDoPE REQ-030)"); // preprocess() rethrows it as a Docx4JException
			}

			long startTime = System.currentTimeMillis();
			c.setDomToXPathMap(domToXPathMap);
			boolean cResult = c.evaluate(wordMLPackage, customXmlDataStorageParts, conditionsMap, xpathsMap);
			
			long duration = System.currentTimeMillis() - startTime;
			conditionTimingTotal += duration;
			// on a big XML, these might take around 250ms
			if (log.isDebugEnabled() 
					&& duration>750) {
				conditionTiming.append(c.toString(conditionsMap, xpathsMap) + "," + duration + "\n");				
			}
			
			if ( cResult ) {
				log.debug("so keeping");

				List<Object> newContent = new ArrayList<Object>();
				newContent.add(sdt);
				return newContent;

			} else if (reverterSupported){
				log.debug("false");
				return conditionFalse(sdt);
			} else {
				log.debug("false");
				return deletedKeepingTheCells(sdt); // the control goes with its content, but for a cell-level control's cells
				// Potentially slightly faster processing, since
				// the conditionFalse sdt doesn't need to be created.
				// The document is only slightly smaller, since conditionFalse sdt doesn't have a lot of content.
				// A cell-level control leaves its cells, emptied (deletedKeepingTheCells); a block-level repeat
				// item or condition which this leaves empty is dropped in its turn (dropControlsEmptied)
			}

		} else if (repeatId != null) {

			log.info("Processing OpenDoPE Repeat: " + tag.getVal());

			return processOpenDopeRepeat(sdt, customXmlDataStorageParts);

		} else if (xp != null) {

			// Word can't handle an XPath that returns something
			// other than an element
			// eg string or boolean or number, so we'll need to work this out.
			// In principal, we could do this in this pre-processing step,
			// or via bind.xslt.

			// Doing it here means the bind.xslt step can be restricted to pure
			// Word-like processing.

			// Doing it there means we can take advantage of the multiline
			// processing we have there, and less code.
			// So as from 13 Sept 2011 (what will be 2.7.1), do it there.

			List<Object> newContent = new ArrayList<Object>();
			newContent.add(sdt);
			return newContent;
		}
		

		
		// shouldn't happen
		return null;
	}
	
	boolean reverterSupported = Docx4jProperties.getProperty("docx4j.model.datastorage.OpenDoPEReverter.Supported", true);
		
	/**
	 * Insert an empty placeholder SDT, to facilitate round-tripping
	 * (ie ability to convert instance docx back to original template),
	 * which you may wish to do if you want to insert updated data,
	 * but preserve certain manual edits.
	 * 
	 * @param sdt
	 * @return
	 */	
	private List<Object> conditionFalse(Object sdt) {

		List<Object> newContent = new ArrayList<Object>();
		
//		if (removeSdtCellsOnFailedCondition) {
//		// backward compatibility
//		// NB this is not compatible with reverting functionality, and
//		// will break if the result is an empty tc
//		return newContent;
//	}
		
		newContent.add(sdt);

		// Change the tag to od:resultConditionFalse
		SdtPr sdtPr = getSdtPr(sdt);

		CTDataBinding binding = sdtPr.getDataBinding();
		if (binding != null) {  // Shouldn't be a binding anyway
			sdtPr.getRPrOrAliasOrLock().remove(binding);
		}

		Tag tag = sdtPr.getTag(); 

		final String tagVal = tag.getVal();
		final Pattern stripConditionArgPattern = Pattern
				.compile("(.*od:condition=)([^&]*)(.*)");
		final Matcher stripPatternMatcher = stripConditionArgPattern
				.matcher(tagVal);
		if (!stripPatternMatcher.matches()) {
			log.error("Cannot find condition tag in sdtPr/tag while setting conditionFalse; something is wrong with " + tagVal);
			return newContent;
		}
		final String emptyConditionValue = BINDING_RESULT_CONDITION_FALSE + "=" + stripPatternMatcher.group(2) + stripPatternMatcher.group(3);
		tag.setVal(emptyConditionValue);	
		
		// Lock it
        CTLock lock = Context.getWmlObjectFactory().createCTLock(); 
        lock.setVal(org.docx4j.wml.STLock.SDT_CONTENT_LOCKED);		
        JAXBElement<org.docx4j.wml.CTLock> lockWrapped = Context.getWmlObjectFactory().createSdtPrLock(lock); 
        sdtPr.getRPrOrAliasOrLock().add( lockWrapped); // assumes no lock is there already

		// Empty the content
        // .. OpenDoPEIntegrity fixes this where it is not OK, but
        // where it needs to insert a tc, it has no way of adding original tcPr, so
        // we handle this here
        
        
        emptyKeepingTableShape((SdtElement) sdt);
		
		return newContent;		
	}

	/**
	 * Empties a control whose result is nothing (a repeat of zero items, a false condition), keeping
	 * the shape a table asks of it: nothing where the control holds blocks or rows (OpenDoPEIntegrity
	 * fixes a row with no cells), and its cells, emptied, where it holds cells, since OpenDoPEIntegrity
	 * could neither restore a cell's tcPr nor know how many cells there were (emptiedCells).
	 * A table in any branch of an mc:AlternateContent is found (CR-021, ALL).
	 */
	static void emptyKeepingTableShape(SdtElement sdt) {
		List<Object> content = sdt.getSdtContent().getContent();
		TableObjectFinder tableObjectFinder = new TableObjectFinder();
		// CR-021: ALL - a table in any branch of the control is handled
		new TraversalUtil(content, tableObjectFinder, McMode.ALL);

		if (/* not in table */ tableObjectFinder.result == null) {
			content.clear();

		} else if (/* contains block level stuff */ tableObjectFinder.result instanceof Tbl) {
			content.clear();

		} else if (/* contains row level stuff */ tableObjectFinder.result instanceof Tr) {
			content.clear();

		} else if (/* contains cell level stuff */ tableObjectFinder.result instanceof Tc) {
			List<Object> cells = emptiedCells(content);
			content.clear();
			content.addAll(cells);

		} else /* should not happen */ {
			log.error("unexpected encountered " + tableObjectFinder.result.getClass().getName());
		}
	}

	/**
	 * The cells in a cell-level control's content, each emptied (its tcPr kept), in their order: every cell,
	 * not only the first, so the row keeps a cell for each the template gives it (until 17.3.10 a control
	 * around two cells left one, and the row was a cell short).  A cell in a nested cell-level control or
	 * w:customXml is taken out of it, since the outer control's result is nothing and the nested one is not
	 * evaluated.  A cell-level mc:AlternateContent kept whole (CR-051 phase 2, preserve mode) stays, each
	 * branch holding its own cells, emptied, so a save still writes every branch.  Anything else at cell
	 * level (a bookmark, say) goes, as it did.
	 */
	private static List<Object> emptiedCells(List<Object> content) {
		List<Object> cells = new ArrayList<Object>();
		for (Object o : content) {
			Object unwrapped = XmlUtils.unwrap(o);
			if (unwrapped instanceof Tc) {
				emptied((Tc) unwrapped);
				cells.add(o);
			} else if (unwrapped instanceof org.docx4j.mce.AlternateContent) {
				for (Object branch : McSelection.branches((org.docx4j.mce.AlternateContent) unwrapped, McMode.ALL)) {
					List<Object> branchContent = org.docx4j.jaxb.McSplice.contentOf(branch);
					List<Object> branchCells = emptiedCells(branchContent);
					branchContent.clear();
					branchContent.addAll(branchCells);
				}
				cells.add(o);
			} else if (unwrapped instanceof SdtElement) {
				SdtContent nested = ((SdtElement) unwrapped).getSdtContent();
				if (nested != null) cells.addAll(emptiedCells(nested.getContent()));
			} else if (unwrapped instanceof org.docx4j.wml.CTCustomXmlCell) {
				cells.addAll(emptiedCells(((org.docx4j.wml.CTCustomXmlCell) unwrapped).getContent()));
			}
		}
		return cells;
	}

	/**
	 * Without the reverter, what a false condition or a repeat of no items leaves: nothing, but for a cell-level
	 * control (a w:sdt in a w:tr, around one or more w:tc), which leaves its cells, emptied, their tcPr kept.
	 * Deleted with the control, the cells left their row short, and the cells after them under the wrong columns;
	 * OpenDoPEIntegrity, which gives a cell to a row-level control left with none, never saw the control.  The row
	 * is the one the reverter's path gives once RemovalHandler has taken the od:resultConditionFalse
	 * (od:resultRepeatZero) control away.
	 */
	private static List<Object> deletedKeepingTheCells(Object sdt) {
		List<Object> newContent = new ArrayList<Object>();
		if (sdt instanceof org.docx4j.wml.CTSdtCell) {
			SdtElement control = (SdtElement) sdt;
			emptyKeepingTableShape(control);
			newContent.addAll(control.getSdtContent().getContent());
		}
		return newContent;
	}

	/** The cell with its content replaced by one empty paragraph; its tcPr kept. */
	private static Tc emptied(Tc tc) {
		tc.getContent().clear();
		tc.getContent().add(Context.getWmlObjectFactory().createP());
		return tc;
	}

	/**
	 * Determine the first tr, tc, tbl we encounter nested in here
	 * 
	 * @author jharrop
	 *
	 */
	private static class  TableObjectFinder extends CallbackImpl {
		

		public Object result;
				
		@Override
		public List<Object> apply(Object o) {
			
			if (o instanceof Tbl
					|| o instanceof Tr
					|| o instanceof Tc ) {
				result = o;
			}			
			return null; 
		}
		
		@Override
		public boolean shouldTraverse(Object o) {
			
			return (result==null);
		}
	}
	
	
//	private Object obtainParent(Object sdt) {
//		if (!(sdt instanceof Child))
//			throw new IllegalArgumentException("Object of class "
//					+ sdt.getClass().getName() + " is not a Child");
//
//		return ((Child) sdt).getParent();
//	}
//
//	private int countContentChildren(final Object tc) {
//		final List<Object> selfAndSiblings = obtainChildren(tc);
//		int contentChildCount = 0;
//		for (final Object child : selfAndSiblings)
//			if (!(child instanceof TcPr))
//				contentChildCount++;
//		return contentChildCount;
//	}
//
//	private List<Object> obtainChildren(Object element) {
//		Object unwrapped = XmlUtils.unwrap(element);
//		if (unwrapped instanceof ContentAccessor) {
//			return ((ContentAccessor) unwrapped).getContent();
//		} else if (unwrapped instanceof SdtElement) {
//			return ((SdtElement) unwrapped).getSdtContent().getContent();
//		}
//		log.warn("Don't know how to access the children of "
//				+ (unwrapped == null ? "null" : unwrapped.getClass().getName()));
//		return Collections.emptyList();
//	}
	 

	private List<Object> processOpenDopeRepeat(Object sdt,
			Map<String, CustomXmlPart> customXmlDataStorageParts) {

		Tag tag = getSdtPr(sdt).getTag();

		HashMap<String, String> map = QueryString.parseQueryString(
				tag.getVal(), true);

		String repeatId = map.get(BINDING_ROLE_REPEAT);

		// Check, whether we are in an old repeat case. These can be removed.
		if (StringUtils.isEmpty(repeatId))
			return new ArrayList<Object>();

		org.opendope.xpaths.Xpaths.Xpath xpathObj = xpathsMap.get(repeatId);

		if (xpathObj==null) {
			log.error("repeat " + repeatId + " is missing from xpaths");
			throw new RuntimeException("repeat " + repeatId + " is missing from xpaths");
		}
		
		String storeItemId = xpathObj.getDataBinding().getStoreItemID();
		String xpath = xpathObj.getDataBinding().getXpath();
		String prefixMappings = xpathObj.getDataBinding().getPrefixMappings();

		try {
			return processRepeat(sdt, customXmlDataStorageParts, storeItemId,
					xpath, prefixMappings, false);
		} catch (W15RepeatZeroException w15) {
			// won't happen in this case
			return null;
		}
	}

	/**
	 * @param repeatingSectionSdt
	 * @param customXmlDataStorageParts
	 * @return
	 * 
	 * @since 3.2.2.
	 */
	private List<Object> processW15Repeat(Object repeatingSectionSdt,
			Map<String, CustomXmlPart> customXmlDataStorageParts) {

		CTDataBinding w15Databinding = getSdtPr(repeatingSectionSdt).getDataBinding();

		String storeItemId = w15Databinding.getStoreItemID();
		String xpath = w15Databinding.getXpath();
		String prefixMappings = w15Databinding.getPrefixMappings();
		
		// for a w15 repeat, we clone the child repeatingSectionItem sdt
		// TODO: review
		SdtContent ca = ((SdtElement)repeatingSectionSdt).getSdtContent();
		
		// replace its content
		Object firstItem = ca.getContent().isEmpty() ? null : XmlUtils.unwrap(ca.getContent().get(0));
		if (firstItem instanceof org.docx4j.mce.AlternateContent) {
			// the item in the branch docx4j draws (CR-051 section 10.3, item 6)
			List<Object> drawn = McSelection.select((org.docx4j.mce.AlternateContent) firstItem);
			firstItem = drawn.isEmpty() ? null : XmlUtils.unwrap(drawn.get(0));
		}
		if (!(firstItem instanceof SdtElement)) {
			log.error("w15 repeating section's first item is not a repeating section item: "
					+ (firstItem == null ? "nothing" : firstItem.getClass().getName()) + "; left as it is");
			List<Object> asIs = new ArrayList<Object>();
			asIs.add(repeatingSectionSdt);
			return asIs;
		}
		SdtElement repeatingItem = (SdtElement) firstItem;
		
		try {
			List<Object> repeatingSectionItems = processRepeat(repeatingItem, customXmlDataStorageParts, storeItemId, xpath, prefixMappings, true);
			//that'll throw an exception for repeat zero
			
			ca.getContent().clear();
			ca.getContent().addAll(repeatingSectionItems);

		} catch (W15RepeatZeroException w15) {
			log.warn(w15.getMessage());
			// mimic w15 zero case (which is to leave the document surface unaltered!)
			// achieved by falling through to the below
			
			// If the binding step were to try binding the contents,
			// it'd insert empty placeholders (at least for anything repeated).
			// TODO: see what Word does with any content which is bound to outside the repeat. 
			// So we'll signal to the binding step that it should not process the contents
			// of the repeat.
			
			// The marker leads, the section's own tag (if any) follows it, so that
			// OpenDoPEIntegrityAfterBinding.xslt can put the tag back once binding has passed the
			// section by. OpenDoPEIntegrity.xslt keeps a section so marked whole (it unwraps every
			// other w15 repeating section before binding), bind.xslt copies it untouched, and the
			// non-XSLT traverser steps over it; until 17.3.4 the integrity step unwrapped it with the
			// rest, so the marker was lost and the template's controls were bound against nothing
			// (docx4j-portfolio's reading, 2026-10-22).
			SdtPr sdtPr = getSdtPr(repeatingSectionSdt);
			Tag existing = sdtPr.getTag();
			Tag tag = new Tag();
			tag.setVal(BINDING_RESULT_RPTD_ZERO_W15 + "=true"
					+ (existing == null || existing.getVal() == null || existing.getVal().isEmpty() ? "" : "&" + existing.getVal()));
			sdtPr.setTag(tag);
		}
		
		// retain/return the repeatingSection sdt
		List<Object> newContent = new ArrayList<Object>();
		newContent.add(repeatingSectionSdt);	
		return newContent;
	}
	
	public long cloneTime = 0;
	public long fixBTime = 0;
	
	/**
	 * Massage the xpath into an expected format, by dropping
	 * any trailing '/' or [1]
	 * 
	 * @param xpath
	 * @return
	 */
	protected static String getRepeatXpathBase(String xpath) {
		
		String xpathBase;
		
		// if (xpath.endsWith("/*")) {
		// xpathBase = xpath.substring(0, xpath.length()-2);
		// } else
		if (xpath.endsWith("/")) {
			xpathBase = xpath.substring(0, xpath.length() - 1);

		} else 
			// Check, whether the xpath ends with a [1]. If so, guess it comes
			// from a round-tripped path and strip it
			if (xpath.endsWith("[1]")) {

				xpathBase = xpath.substring(0, xpath.length() - 3);

		} else {
			xpathBase = xpath;
		}
		if (log.isDebugEnabled()) {
			log.debug("-> " + xpathBase);
		}

		// DON'T Drop any trailing position! That breaks nested repeats
		// if (xpathBase.endsWith("]"))
		// xpathBase = xpathBase.substring(0, xpathBase.lastIndexOf("["));
		
		return xpathBase;
	}
	
	/**
	 * Process a repeat, whether its an OpenDoPE repeat, or a w15:RepeatingSection
	 * @param sdt
	 * @param customXmlDataStorageParts
	 * @param storeItemId
	 * @param xpath
	 * @param prefixMappings
	 * @return
	 */
	private List<Object> processRepeat(Object sdt,
			Map<String, CustomXmlPart> customXmlDataStorageParts,
			String storeItemId,
			String xpath,
			String prefixMappings,
			boolean isW15RepeatingSection) throws W15RepeatZeroException {

		
		if (log.isDebugEnabled()) {
			log.debug("/n/n Repeat: " + xpath);
			log.debug("   " + xpath);
		}
		long startTime = System.currentTimeMillis();
		
		// Get the bound XML
		String xpathBase = getRepeatXpathBase(xpath);

//		log.info("/n/n Repeat: using xpath: " + xpathBase + " and prefix mapping " + prefixMappings);
		
		String countPath = null; // used for domToXPathMap
		
		Integer numRepeats = null;
		if (domToXPathMap!=null) {

			countPath = xpathBase.replace("][1]", "]"); // replace segment eg phase[1][1] to match map
			//countPath = countPath.replace("*[1]", "*");  // DO NOT do that; it would be wrong! See XPathEnhancerTest  

			if (log.isDebugEnabled()) {
				log.debug("-> " + countPath);
			}
			
			if (countPath.endsWith("*")) {				
				// experimental, 6.1.0
				log.debug("ends with * in " + countPath );
				String tmpPath2 = countPath.substring(0,countPath.lastIndexOf("/")); // parent
				log.debug("so lookup " + tmpPath2 );
				numRepeats = domToXPathMap.getCountMap().get(DomToXPathMap.PREFIX_ALL_NODES + tmpPath2);
				log.debug(" .. result " + numRepeats);
				
				/* TODO doesn't match, since we look up:
				 * 
				 *   /yaml/components[1]/schemas[1]
				 *   
				 * but map contains 
				 * 
				 *   /yaml[1]/components[1]/schemas[1]
				 */
			} else if (countPath.contains("*")) {
				log.debug("skipping domToXPathMap.getCountMap() for " + countPath);
			} else {
				// if animals/dog is repeating, we need to count dogs (this gives us the number of child nodes)
				// but what if there is a mix of dog and cat?
				// Well, if there is, the entry will be  under PREFIX_ALL_NODES, so this will return null, which is what
				// we want (it falls back to old processing below).
				//countPath = countPath.substring(0,countPath.lastIndexOf("/")); // parent
				//numRepeats = this.domToXPathMap.getCountMap().get(countPath); // @since 3.3.6	
				// BUT CONSIDER: is there a problem if the user wishes to repeat dog, but the all children are actually cat,
				// so that it is cat which is counted and stored under parent?! YES, TODO FIXME.  If the user wraps a 
				// repeat around dog, they are entitled to expect that it repeat (and not any cat)
				// So in 6.1.0, we fallback to evaluating the XPath properly to be sure we get this right. Correct but slower.
				// (this is better than saying: don't have mixed children if you want to repeat just one type) 
				// Alternatively, you could repeat * which would be handled above, then have a condition inside sensitive to child name.
				log.debug("skipping domToXPathMap.getCountMap() for " + countPath);
			}
		}
		
		if (numRepeats==null 
				|| log.isDebugEnabled() ) {
			
			// fallback to old way using xpathBase (ie original unchanged value)
			
			if (log.isDebugEnabled()) {
				log.debug("debug enabled, so instead of countMap for {}, query {} ",  countPath, xpathBase);
			} else {
				log.info("countMap null for {}, so query {} ",  countPath, xpathBase);				
			}
			List<Node> repeatedSiblings = xpathGetNodes(customXmlDataStorageParts, storeItemId, 
					xpathBase, prefixMappings);
			
			// Debug, check counts match
			if (numRepeats!=null
					&& numRepeats!=repeatedSiblings.size() ) {
				String message = "For " + xpathBase + ", " + numRepeats + "!=" + repeatedSiblings.size();
				log.error(message);
				throw new RuntimeException(message);
			}
			numRepeats = repeatedSiblings.size();
		}
		

		// Count siblings
		if (log.isDebugEnabled() ) {
			log.debug("yields REPEATS: "  + xpathBase + ":" + numRepeats);
		}
		
		if (numRepeats == 0) {
			
			if (isW15RepeatingSection) {
				throw new W15RepeatZeroException("Zero repeats found for " + xpathBase + "; leaving existing content (as Word does)!");
			} else if (reverterSupported){
				// Change tag to od:resultRepeatZero=id
				return repeatZero(sdt);
			} else {
				return deletedKeepingTheCells(sdt); // the control goes with its content, but for a cell-level control's cells
				// The document is only slightly smaller, since the repeatZero sdt doesn't have a lot of content.
				// A cell-level control leaves its cells, emptied (deletedKeepingTheCells)
			}
		}

		// duplicate content here ...
		List<Object> repeated = cloneRepeatSdt(sdt, xpathBase, numRepeats);

		cloneTime += (System.currentTimeMillis()-startTime);
		
		startTime = System.currentTimeMillis();
		
		// deep traverse to fix binding
		DeepTraversor dt = new DeepTraversor();
		dt.setXPathBase(xpathBase);
		for (int i = 0; i < repeated.size(); i++) {

			log.info("\n Traversing clone " + i);

			dt.setIndex(i);
			// CR-021: ALL - the repeat's copies are rewritten in every branch
			new TraversalUtil(repeated.get(i), (DeepTraversor)dt, McMode.ALL);
		}
		log.info(".. deep traversals done \n\n");
		
		fixBTime += (System.currentTimeMillis()-startTime);
		
		// make bookmarks (if any) unique
		for (int i = 0; i < repeated.size(); i++) {
			try {
				
				// Use the sdt id for uniqueness
				Id id = ((SdtElement)repeated.get(i)).getSdtPr().getId();
				if (id==null) {
					((SdtElement)repeated.get(i)).getSdtPr().setId();
					id = ((SdtElement)repeated.get(i)).getSdtPr().getId();
				}
				long global= id.getVal().longValue();
				
				bookmarkRenumber.fixRange(
						((SdtElement)repeated.get(i)).getSdtContent().getContent(), 
						"CTBookmark", "CTMarkupRange", null, global, i);
			} catch (Exception e) {
				// Shouldn't happen .. TODO remove reflection?
				log.error(e.getMessage(),e);
			}
		}

		return repeated;
	}

	/**
	 * Insert an empty placeholder SDT, to facilitate round-tripping
	 * (ie ability to convert instance docx back to original template),
	 * which you may wish to do if you want to insert updated data,
	 * but preserve certain manual edits.
	 * 
	 * @param sdt
	 * @return
	 */
	private List<Object> repeatZero(Object sdt) {

		List<Object> newContent = new ArrayList<Object>();
		
//		if (removeSdtCellsOnFailedCondition) {
//			// backward compatibility
//			// NB this is not compatible with reverting functionality, and
//			// will break if the result is an empty tc
//			return newContent;
//		}
		
		newContent.add(sdt);

		// Change the tag to od:resultRepeatZero
		SdtPr sdtPr = getSdtPr(sdt);

		CTDataBinding binding = sdtPr.getDataBinding();
		if (binding != null) {  // Shouldn't be a binding anyway
			sdtPr.getRPrOrAliasOrLock().remove(binding);
		}

		Tag tag = sdtPr.getTag(); 

		final String tagVal = tag.getVal();
		final Pattern stripRepeatArgPattern = Pattern
				.compile("(.*od:repeat=)([^&]*)(.*)");
		final Matcher stripPatternMatcher = stripRepeatArgPattern
				.matcher(tagVal);
		if (!stripPatternMatcher.matches()) {
			log.error("Cannot find repeat tag in sdtPr/tag while processing repeat; something is wrong with " + tagVal);
			return newContent;
		}
		final String emptyRepeatValue = BINDING_RESULT_RPTD_ZERO + "=" + stripPatternMatcher.group(2) + stripPatternMatcher.group(3);
		tag.setVal(emptyRepeatValue);	
		
		// Lock it
        CTLock lock = Context.getWmlObjectFactory().createCTLock(); 
        lock.setVal(org.docx4j.wml.STLock.SDT_CONTENT_LOCKED);		
        JAXBElement<org.docx4j.wml.CTLock> lockWrapped = Context.getWmlObjectFactory().createSdtPrLock(lock); 
        sdtPr.getRPrOrAliasOrLock().add( lockWrapped); // assumes no lock is there already

		// Empty the content
        // .. OpenDoPEIntegrity fixes this where it is not OK, but
        // where it needs to insert a tc, it has no way of adding original tcPr, so
        // we handle this here
        emptyKeepingTableShape((SdtElement) sdt);

		
		return newContent;
	}
	
	private int DEBUG_REPEAT_CAP = -1; // should be -1, except when developing!
	private int totalRepeated = 0;
	private int repeatOccurrenceNumber = 0;
	/** The w:id of each repeat instance made so far (see cloneRepeatSdt) */
	private Set<java.math.BigInteger> instanceIds = new HashSet<java.math.BigInteger>();
	
	private List<Object> cloneRepeatSdt(Object sdt, String xpathBase,
			int numRepeats) {

		List<Object> newContent = new ArrayList<Object>();

		SdtPr sdtPr = getSdtPr(sdt);

        if(log.isDebugEnabled()) {
            log.debug(XmlUtils.marshaltoString(sdtPr, true, true));
        }

		// CTDataBinding binding =
		// (CTDataBinding)XmlUtils.unwrap(sdtPr.getDataBinding());
		CTDataBinding binding = sdtPr.getDataBinding();
		if (binding != null) {  // Shouldn't be a binding anyway
			sdtPr.getRPrOrAliasOrLock().remove(binding);
		}

		emptyRepeatTagValue(sdtPr.getTag()); // 2012 07 15: do it to the first one
		
		if (DEBUG_REPEAT_CAP>0 && DEBUG_REPEAT_CAP<numRepeats) {
			log.warn("Capping repeats at " + DEBUG_REPEAT_CAP + "(down from " + numRepeats);
			numRepeats = DEBUG_REPEAT_CAP;
		}

		for (int i = 0; i < numRepeats; i++) {

			// 2012 07 13: for "od:RptPosCon" processing to
			// work (conditional inclusion dependant on position
			// in repeat), we need each entry (ie including the
			// original) to have the same tag (which I've changed
			// to od:rptd).

			// Each instance has an id no other instance has: an od:RptPosCon's instance is looked up by
			// its id, in bind.xslt and in BindingTraverserStAX (CR-097)
			if (i > 0) {
				// Change ID
				while (!instanceIds.add(sdtPr.setId())) { /* a random id an instance has already: another */ }
			} else {
				// preserve ID on index 0, important for OpenDoPEReverter!
				// .. unless it has none, or an earlier instance has it (two of the template's controls
				// with one id)
				Id id = sdtPr.getId();
				if (id == null || id.getVal() == null || !instanceIds.add(id.getVal())) {
					while (!instanceIds.add(sdtPr.setId())) { /* as above */ }
				}
			}
			
			// Clone
			newContent.add(XmlUtils.deepCopy(sdt));
			totalRepeated++;
		}
		
		if (log.isDebugEnabled()) {
			log.debug("Repeated in total so far: " + totalRepeated);
		}

		return newContent;
	}

	private void emptyRepeatTagValue(final Tag tag) {
		
		if (tag==null) {
			// TODO: this is ok for a w15 repeat
			log.warn("No tag");
			return;
		}

		final String tagVal = tag.getVal();
		final Pattern stripRepeatArgPattern = Pattern
				.compile("(.*od:repeat=)([^&]*)(.*)");
		final Matcher stripPatternMatcher = stripRepeatArgPattern
				.matcher(tagVal);
		if (!stripPatternMatcher.matches()) {
			log.error("Cannot find repeat tag in sdtPr/tag while processing repeat; something is wrong with " + tagVal);
			return;
		}
//		final String emptyRepeatValue = stripPatternMatcher.group(1)
//				+ stripPatternMatcher.group(3);
		// od:RptOcc uniquely identifies this expansion, so two occurrences of the
		// same repeat control (identical tags) don't share a tag once expanded;
		// od:RptPosCon processing in bind.xslt groups instances by exact tag match.
		// See https://github.com/plutext/docx4j/issues/690
		final String emptyRepeatValue = BINDING_RESULT_RPTD + "=" + stripPatternMatcher.group(2) + stripPatternMatcher.group(3)
				+ "&" + BINDING_RESULT_RPTD_OCCURRENCE + "=" + (++repeatOccurrenceNumber);
		tag.setVal(emptyRepeatValue);
	}
	

	class DeepTraversor extends CallbackImpl {

		int index = 0;
		public void setIndex(int index) {
			this.index = index;
		}
		String xpathBase = null;
		public void setXPathBase(String xpathBase) {
			this.xpathBase = xpathBase;
		}

		@Override
		public List<Object> apply(Object o) {

			// log.debug("apply for " + o.getClass().getName());

			if (o instanceof org.docx4j.wml.SdtBlock
					|| o instanceof org.docx4j.wml.SdtRun
					|| o instanceof org.docx4j.wml.CTSdtRow
					|| o instanceof org.docx4j.wml.CTSdtCell) { // SdtCell as
																// well, here

				processDescendantBindings(o, xpathBase, index);
				// whether it has a databinding or not

			} else {
				// log.warn("TODO: Handle " + o.getClass().getName()
				// + " (if that's an sdt)");
			}

			return null; // doesn't matter in this implementation
		}

	}
	
	private void processDescendantBindings(Object sdt, String xpathBase,
			int index) {

		SdtPr sdtPr = getSdtPr(sdt);

		// log.debug(XmlUtils.marshaltoString(sdtPr, true, true));

		// Give it a unique ID (supersedes above?)
		sdtPr.setId();

		// log.debug(XmlUtils.marshaltoString(sdtPr, true, true));
		
		CTDataBinding binding = sdtPr.getDataBinding(); // could be a w15 binding

		String thisXPath = null;

		// It'll have one of these three...
		String conditionId = null;
		String repeatId = null;
		String bindingId = null;

		org.opendope.xpaths.Xpaths.Xpath xpathObj = null;

		HashMap<String, String> map = null;
		
		Tag tag = sdtPr.getTag();
		if (tag == null) {
			
			map = new HashMap<String, String>();
//			return;
		} else {
			map = QueryString.parseQueryString(tag.getVal(), true);
		}

		if (binding == null) {

			conditionId = map.get(BINDING_ROLE_CONDITIONAL);
			repeatId = map.get(BINDING_ROLE_REPEAT);

			if (conditionId != null) {

//				c = ConditionsPart.getConditionById(conditions, conditionId);
//				if (c == null) {
//					log.error("Missing condition " + conditionId);
//					throw new InputIntegrityException("Required condition '" + conditionId + "' is missing");
//				}
//
//				// TODO: this code assumes the condition contains
//				// a simple xpath
//				log.debug("Using condition"
//						+ XmlUtils.marshaltoString(c, true, true));
//				xpathObj = getXPathFromCondition(c);
//				thisXPath = xpathObj.getDataBinding().getXpath();

				processDescendantCondition( sdt,  xpathBase,
						 index,  tag );
				return;

			} else if (repeatId != null) {

//				xpathObj = XPathsPart.getXPathById(xPaths, repeatId);
				xpathObj = xpathsMap.get(repeatId);
				
				if (xpathObj==null) {
					log.warn("couldn't find repeat " + repeatId);					
				}
				
				thisXPath = xpathObj.getDataBinding().getXpath();

			} else if (map.containsKey(BINDING_CONTENTTYPE)
					|| map.containsKey(BINDING_HANDLER)
					|| map.containsKey(BINDING_PROGID)) {

//				xpathObj = XPathsPart.getXPathById(xPaths, map.get(BINDING_ROLE_XPATH) );
				xpathObj = xpathsMap.get(map.get(BINDING_ROLE_XPATH));

				if (xpathObj==null) {
					log.warn("couldn't find xpath " + map.get(BINDING_ROLE_XPATH) );					
				}
				
				thisXPath = xpathObj.getDataBinding().getXpath();
				
			} else {

				log.warn("couldn't find binding or bindingrole!");
				// Not so useful until we fix https://github.com/plutext/docx4j/issues/351
				// (sdt ids change)
//				if (log.isDebugEnabled()) {
//					log.debug(XmlUtils.marshaltoString(sdtPr, true, true));							
//				}
//				System.err.println(XmlUtils.marshaltoString(sdt, true, true));
				
				// not all sdt's need have a binding;
				// they could be present in the docx for other purposes
				return;

				// NB an OpenDoPE xpath tag (with no w:binding element)
				// eg as created by authoring tool for a "count(" XPath
				// ends up here.
			}

		} else {
			thisXPath = binding.getXpath();

			// Set this stuff up now
			bindingId = map.get(BINDING_ROLE_XPATH);
			try {
				//xpathObj = XPathsPart.getXPathById(xPaths, bindingId);
				xpathObj = xpathsMap.get(bindingId);
			} catch (InputIntegrityException iie) {
				log.warn(iie.getMessage());
			}

			// Sanity test
			if (xpathObj==null) {
				// a normal binding might not have a 
				log.warn("No XPaths part object for " + binding.getXpath());
				
			} else if (!thisXPath.equals(xpathObj.getDataBinding().getXpath())) {
				log.error("XPaths didn't match for id " + bindingId + ": \n\r    " + thisXPath + "\n\rcf. "
						+ xpathObj.getDataBinding().getXpath());
			}

			// 2012 09 20 - when did this break?
			//thisXPath = xpathObj.getDataBinding().getXpath();
		}

//		System.out.println("xpathBase: " + xpathBase);
//		System.out.println("index: " + index);
//		System.out.println("thisXPath: " + thisXPath);


		final String newPath = enhanceXPath(xpathBase, index + 1, thisXPath);

//		System.out.println("newPath: " + newPath);

		if (log.isDebugEnabled() && !thisXPath.equals(newPath)) {
			log.debug("xpath prefix enhanced " + thisXPath + " to " + newPath);
		}

		if (binding == null) {

			if (repeatId != null) {

				// Create the new xpath object
				org.opendope.xpaths.Xpaths.Xpath newXPathObj = createNewXPathObject(
						newPath, xpathObj, index);

				// set sdt to use it
				map.put(BINDING_ROLE_REPEAT, newXPathObj.getId());
				tag.setVal(QueryString.create(map));

			} else if (map.containsKey(BINDING_CONTENTTYPE)
					|| map.containsKey(BINDING_HANDLER)
					|| map.containsKey(BINDING_PROGID)) {

				// Also need to create new xpath id, and add that
				org.opendope.xpaths.Xpaths.Xpath newXPathObj = createNewXPathObject(
						newPath, xpathObj, index);

				// set sdt to use it
				map.put(BINDING_ROLE_XPATH, newXPathObj.getId());
				tag.setVal(QueryString.create(map));

			}

		} else {
			binding.setXpath(newPath);

			// Also need to create new xpath id, and add that
			if (xpathObj==null) {
				// not required for w15 repeats, and why should it be required for a plain bind?
				log.debug("Not setting tag");
				
			} else {
				// Usual case (for OpenDoPE, anyway)
				
				org.opendope.xpaths.Xpaths.Xpath newXPathObj = createNewXPathObject(
						newPath, xpathObj, index);
	
				// set sdt to use it
				map.put(BINDING_ROLE_XPATH, newXPathObj.getId());
				tag.setVal(QueryString.create(map));
			}
		}

	}

	private void processDescendantCondition(Object sdt, String xpathBase,
			int index, Tag tag ) {

		Condition c = null;

		HashMap<String, String> map = QueryString.parseQueryString(
				tag.getVal(), true);


		String conditionId = map.get(BINDING_ROLE_CONDITIONAL);

		if (conditionId != null) {

			//c = ConditionsPart.getConditionById(conditions, conditionId);
			c = conditionsMap.get(conditionId);
			
			if (c == null) {
				log.error("Missing condition " + conditionId);
				throw new InputIntegrityException("Required condition '" + conditionId + "' is missing");
			}

			// TODO: this code assumes the condition contains
			// a simple xpath
            if(log.isDebugEnabled()) {
                log.debug("Using condition"
                        + XmlUtils.marshaltoString(c, true, true));
            }

			Condition newCondition = c.repeat(xpathBase, index, conditionsMap, xpathsMap);


			// set sdt to use it
			map.put(BINDING_ROLE_CONDITIONAL, newCondition.getId() );
			tag.setVal(QueryString.create(map));
		}

	}

	private org.opendope.xpaths.Xpaths.Xpath createNewXPathObject(
			String newPath, org.opendope.xpaths.Xpaths.Xpath xpathObj, int index) {

//		org.opendope.xpaths.Xpaths.Xpath newXPathObj = XmlUtils
//				.deepCopy(xpathObj);

		org.opendope.xpaths.Xpaths.Xpath newXPathObj = new org.opendope.xpaths.Xpaths.Xpath();

		// The id includes the repeat occurrence (the od:RptOcc counter, stamped
		// into the od:rptd tag by emptyRepeatTagValue): where the same repeat
		// control is used twice (identical tags), the two occurrences would
		// otherwise generate identical cloned ids, and the later occurrence's
		// entries would overwrite the earlier one's in xpathsMap - which the
		// binding traversers resolve from - so if the copies' bindings had been
		// edited to differ, the earlier occurrence bound using the later one's
		// xpaths.
		String newXPathId = xpathObj.getId() + "_" + repeatOccurrenceNumber + "_" + index;
		newXPathObj.setId(newXPathId);
		
		org.opendope.xpaths.Xpaths.Xpath.DataBinding dataBinding = new org.opendope.xpaths.Xpaths.Xpath.DataBinding();
		newXPathObj.setDataBinding(dataBinding);
		
		dataBinding.setXpath(newPath);
		dataBinding.setStoreItemID(
				xpathObj.getDataBinding().getStoreItemID());
		dataBinding.setPrefixMappings(
				xpathObj.getDataBinding().getPrefixMappings());
		
		Xpath oldKey = xpathsMap.put(newXPathId, newXPathObj);
		if (oldKey!=null) {
			if (oldKey.getDataBinding().getXpath().equals(newPath)) {
				// OK
				if (log.isDebugEnabled()) {
					log.debug("New xpath entry overwrites existing identical xpath " + newXPathId);
				}
			} else {
				// bad
				log.warn("New xpath entry overwrites existing different xpath " + newXPathId);					
				log.warn("Old: " + oldKey.getDataBinding().getXpath());					
				log.warn("New: " + newPath);					
			}
		}
		
		return newXPathObj;
	}

	// private static boolean removeSdt(Object sdtParent, Object sdt) {
	//
	// if (sdtParent instanceof org.docx4j.wml.Body) {
	// return
	// ((org.docx4j.wml.Body)sdtParent).getEGBlockLevelElts().remove(sdt);
	// } else if (sdtParent instanceof org.docx4j.wml.P) {
	// return ((org.docx4j.wml.P)sdtParent).getParagraphContent().remove(sdt);
	// } else if (sdtParent instanceof org.docx4j.wml.Tbl) {
	// return
	// ((org.docx4j.wml.Tbl)sdtParent).getEGContentRowContent().remove(sdt);
	// } else if (sdtParent instanceof org.docx4j.wml.Tr) {
	// return
	// ((org.docx4j.wml.Tr)sdtParent).getEGContentCellContent().remove(sdt);
	// } else if (sdtParent instanceof org.docx4j.wml.Tc) {
	// return ((org.docx4j.wml.Tc)sdtParent).getEGBlockLevelElts().remove(sdt);
	// } else {
	// log.error("TODO: handle removal from parent " +
	// sdtParent.getClass().getName() );
	// return false;
	// }
	// }

	public static SdtPr getSdtPr(Object o) {

		if (o instanceof org.docx4j.wml.SdtBlock) {
			return ((org.docx4j.wml.SdtBlock) o).getSdtPr();
		} else if (o instanceof org.docx4j.wml.SdtRun) { // sdt in paragraph
			return ((org.docx4j.wml.SdtRun) o).getSdtPr();
		} else if (o instanceof org.docx4j.wml.CTSdtRow) { // sdt wrapping row
			return ((org.docx4j.wml.CTSdtRow) o).getSdtPr();
		} else if (o instanceof org.docx4j.wml.CTSdtCell) { // sdt wrapping cell
			return ((org.docx4j.wml.CTSdtCell) o).getSdtPr();
		} else {
			log.warn("TODO: Handle " + o.getClass().getName());
		}
		return null;

		/*
		 * Or could have done:
		 *
		 * Object o = XmlUtils.unwrap(raw); Method m =
		 * o.getClass().getDeclaredMethod("getSdtPr"); SdtPr sdtPr =
		 * (SdtPr)m.invoke(o);
		 */
	}

	// public static List<Object> getSdtContent(Object o) {
	//
	// if (o instanceof org.docx4j.wml.SdtBlock) {
	// return ((org.docx4j.wml.SdtBlock)
	// o).getSdtContent().getEGContentBlockContent();
	// } else if (o instanceof org.docx4j.wml.SdtRun) { // sdt in paragraph
	// return ((org.docx4j.wml.SdtRun) o).getSdtContent().getParagraphContent();
	// } else if (o instanceof org.docx4j.wml.CTSdtRow) { // sdt wrapping row
	// return ((org.docx4j.wml.CTSdtRow)
	// o).getSdtContent().getEGContentRowContent();
	// } else if (o instanceof org.docx4j.wml.CTSdtCell) { // sdt wrapping cell
	// return
	// ((org.docx4j.wml.CTSdtCell)o).getSdtContent().getEGContentCellContent();
	// } else {
	// log.warn("TODO: Handle " + o.getClass().getName() +
	// " (if that's an sdt)");
	// }
	// return null;
	// }

	private List<Node> xpathGetNodes(
			Map<String, CustomXmlPart> customXmlDataStorageParts,
			String storeItemId, String xpath, String prefixMappings) {

		CustomXmlPart part = customXmlDataStorageParts
				.get(storeItemId.toLowerCase());
		if (part == null) {
			log.error("Couldn't locate part by storeItemId " + storeItemId);
			return null;
		}
		try {
			return part.xpathGetNodes(xpath, prefixMappings);
		} catch (Docx4JException e) {
			log.error(e.getMessage(), e);
			return null;
		}
	}

//	public static void main(String[] args) throws Exception {
//
//		String inputfilepath = System.getProperty("user.dir") + "/item.docx";
//
//		WordprocessingMLPackage wordMLPackage = WordprocessingMLPackage.load(new java.io.File(inputfilepath));
//
//		String filepathprefix = inputfilepath.substring(0, inputfilepath.lastIndexOf("."));
//		System.out.println(filepathprefix);
//
//		// Process conditionals and repeats
//		OpenDoPEHandler odh = new OpenDoPEHandler(wordMLPackage);
//		odh.preprocess();
//
//		System.out.println(
//				XmlUtils.marshaltoString(wordMLPackage.getMainDocumentPart().getJaxbElement(), true, true)
//				);
//	}

}
